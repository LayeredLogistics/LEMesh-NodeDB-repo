package us.lemesh.nodedb.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.Locale
import kotlin.math.abs

data class PersistedDatasetMeta(
    val hasLoadedFile: Boolean = false,
    val loadedFileName: String? = null
)

/**
 * Disk-backed Room persistence repository for all synced live radio nodes,
 * imported NodeDB JSON nodes, and user-created virtual RF planning nodes.
 *
 * Never clears persisted rows on startup, disconnect, or BLE reconnect;
 * rows are only wiped when the user explicitly confirms [clearAllNodes]
 * (or replaces/clears non-virtual imported nodes on explicit request).
 */
class NodePersistenceRepository(
    private val dao: PlannedNodeDao,
    context: Context? = null
) {
    private val appContext = context?.applicationContext
    private val metaPrefs = appContext?.getSharedPreferences(META_PREFS_NAME, Context.MODE_PRIVATE)
    private val writeMutex = Mutex()

    private val _datasetMeta = MutableStateFlow(loadMeta())
    val datasetMeta: StateFlow<PersistedDatasetMeta> = _datasetMeta.asStateFlow()

    val observeAllNodes: Flow<List<MeshNode>> = dao.observeAllNodes().map { entities ->
        entities.map { it.toMeshNode() }
    }

    suspend fun getAllNodesOnce(): List<MeshNode> = withContext(Dispatchers.IO) {
        dao.getAllNodesOnce().map { it.toMeshNode() }
    }

    suspend fun countNodes(): Int = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            dao.countNodes()
        }
    }

    /**
     * Drops unfavorited, unedited, non-self, non-virtual nodes that have not been
     * heard for [staleAfterMs]. Favorites, manual planning nodes, and edited sites stay.
     */
    suspend fun pruneStaleNodes(
        nowMs: Long = System.currentTimeMillis(),
        staleAfterMs: Long = 30L * 24L * 60L * 60L * 1000L
    ): Int = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            dao.pruneStaleNodes(nowMs - staleAfterMs)
        }
    }

    /**
     * One-time non-destructive migration from legacy JSON cache files into Room SQLite
     * when the Room database has 0 rows on initial launch after upgrade.
     */
    suspend fun migrateLegacyFilesIfRoomEmpty(
        cacheJsonFile: File,
        cacheMetaFile: File,
        customStoreFile: File
    ): Boolean = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            if (dao.countNodes() > 0) return@withLock false

            val legacyStore = CustomNodeStore.loadFromFile(customStoreFile)
            val legacyJsonText = if (cacheJsonFile.exists()) {
                runCatching { cacheJsonFile.readText(Charsets.UTF_8) }.getOrNull()
            } else null

            val legacyParsed = legacyJsonText?.let { NodeDbParser.parse(it).getOrNull() }
            val legacyBaseNodes = legacyParsed?.nodes?.filterNot { it.isManual }.orEmpty()
            val merged = CustomNodeStore.mergeNodes(legacyBaseNodes, legacyStore)
            if (merged.nodes.isEmpty()) return@withLock false

            val fileName = if (legacyParsed != null) {
                runCatching {
                    if (cacheMetaFile.exists()) {
                        JSONObject(cacheMetaFile.readText(Charsets.UTF_8))
                            .optString("fileName", "cached_nodedb.json")
                    } else {
                        "cached_nodedb.json"
                    }
                }.getOrDefault("cached_nodedb.json")
            } else null

            val entities = merged.nodes.map { node ->
                val ov = legacyStore.overrides[node.stableKey]
                PlannedNodeEntity.fromMeshNode(
                    node = node,
                    overrideLocation = ov?.overrideLocation ?: false,
                    overrideTelemetry = ov?.overrideTelemetry ?: false,
                    overrideName = ov?.overrideName ?: false
                )
            }
            dao.upsertEntities(entities)
            if (fileName != null) {
                saveMeta(hasLoadedFile = true, loadedFileName = fileName)
            }
            true
        }
    }

    suspend fun upsertLiveUpdates(updates: List<LiveTelemetryUpdate>) {
        if (updates.isEmpty()) return
        withContext(Dispatchers.IO) {
            writeMutex.withLock {
                dao.upsertLiveNodes(updates)
            }
        }
    }

    suspend fun saveNode(
        node: MeshNode,
        overrideLocation: Boolean = false,
        overrideTelemetry: Boolean = false,
        overrideName: Boolean = false,
        previousIdToRemove: String? = null
    ) {
        withContext(Dispatchers.IO) {
            writeMutex.withLock {
                val targetKey = node.stableKey
                if (previousIdToRemove != null && previousIdToRemove != targetKey) {
                    dao.deleteById(previousIdToRemove)
                }
                if (node.isSelf) {
                    dao.clearOtherSelfFlags(targetKey)
                }
                val existing = node.num?.let { dao.getByNodeNum(it) } ?: dao.getById(targetKey)
                val coordsMoved = existing != null && coordsDiffer(
                    existing.latitude,
                    existing.longitude,
                    node.latitude,
                    node.longitude
                )
                val resolvedGroundElev = if (coordsMoved) {
                    node.groundElevationMeters
                } else {
                    node.groundElevationMeters ?: existing?.groundElevationMeters
                }
                val entity = PlannedNodeEntity.fromMeshNode(
                    node = node.copy(
                        groundElevationMeters = resolvedGroundElev,
                        antennaHeightFeet = node.antennaHeightFeet ?: existing?.antennaHeightFeet,
                        txPowerDbm = node.txPowerDbm ?: existing?.txPowerDbm,
                        antennaGainDbi = node.antennaGainDbi ?: existing?.antennaGainDbi,
                        cableLossDb = node.cableLossDb ?: existing?.cableLossDb,
                        modemPreset = node.modemPreset ?: existing?.modemPreset,
                        isConfigLocked = node.isConfigLocked || (existing?.isConfigLocked == true),
                        lastChUtilTimestampMs = node.lastChUtilTimestampMs
                            ?: existing?.lastChUtilTimestampMs?.takeIf { it > 0L },
                        latestNoiseFloorDbm = node.latestNoiseFloorDbm ?: existing?.latestNoiseFloorDbm,
                        avgNoiseFloorDbm = node.avgNoiseFloorDbm ?: existing?.avgNoiseFloorDbm,
                        lastLocalStatsTimestampMs = node.lastLocalStatsTimestampMs
                            ?: existing?.lastLocalStatsTimestampMs?.takeIf { it > 0L }
                    ),
                    overrideLocation = overrideLocation || (existing?.overrideLocation == true),
                    overrideTelemetry = overrideTelemetry || (existing?.overrideTelemetry == true),
                    overrideName = overrideName || (existing?.overrideName == true)
                )
                dao.upsertEntity(entity)
            }
        }
    }

    suspend fun setNodeConfigLocked(nodeId: String, locked: Boolean) {
        withContext(Dispatchers.IO) {
            writeMutex.withLock {
                val canonicalId = nodeId.trim().lowercase(Locale.US)
                if (canonicalId.isEmpty()) return@withLock
                val resolvedEntity = dao.getById(canonicalId)
                    ?: canonicalId.removePrefix("!").toLongOrNull(16)?.let { dao.getByNodeNum(it) }
                if (resolvedEntity != null) {
                    dao.setNodeConfigLocked(resolvedEntity.id, locked)
                } else {
                    dao.setNodeConfigLocked(canonicalId, locked)
                }
            }
        }
    }

    suspend fun setNodeFavorite(nodeId: String, isFavorite: Boolean) {
        withContext(Dispatchers.IO) {
            writeMutex.withLock {
                val canonicalId = nodeId.trim().lowercase(Locale.US)
                if (canonicalId.isEmpty()) return@withLock
                val resolvedEntity = dao.getById(canonicalId)
                    ?: canonicalId.removePrefix("!").toLongOrNull(16)?.let {
                        dao.getByNodeNum(it) ?: dao.getByMaskedNodeNum(it)
                    }
                if (resolvedEntity != null) {
                    dao.setNodeFavorite(resolvedEntity.id, isFavorite)
                } else {
                    dao.setNodeFavorite(canonicalId, isFavorite)
                }
            }
        }
    }

    suspend fun toggleNodeFavoriteByNum(nodeNum: Int): Boolean = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            dao.toggleNodeFavoriteByNum(nodeNum)
        }
    }

    suspend fun updateNodeSolarHardware(nodeId: String, config: SolarHardwareConfig) {
        val normalized = config.normalized()
        withContext(Dispatchers.IO) {
            writeMutex.withLock {
                val canonicalId = nodeId.trim().lowercase(Locale.US)
                if (canonicalId.isEmpty()) return@withLock
                val resolvedEntity = dao.getById(canonicalId)
                    ?: canonicalId.removePrefix("!").toLongOrNull(16)?.let {
                        dao.getByNodeNum(it) ?: dao.getByMaskedNodeNum(it)
                    }
                val targetId = resolvedEntity?.id ?: canonicalId
                if (resolvedEntity?.isConfigLocked == true) return@withLock
                dao.updateNodeSolarHardware(
                    nodeId = targetId,
                    batteryChemistry = normalized.batteryChemistry,
                    batteryNominalVoltage = normalized.batteryNominalVoltage,
                    batteryCapacityMah = normalized.batteryCapacityMah,
                    avgCurrentDrawMa = normalized.avgCurrentDrawMa,
                    solarPanelWatts = normalized.solarPanelWatts,
                    panelTiltDegrees = normalized.panelTiltDegrees,
                    chargeControllerType = normalized.chargeControllerType,
                    controllerEfficiencyPct = normalized.controllerEfficiencyPct,
                    winterHeaterWatts = normalized.winterHeaterWatts,
                    heaterDutyCyclePct = normalized.heaterDutyCyclePct,
                    winterDeratingPct = normalized.winterDeratingPct
                )
            }
        }
    }

    suspend fun updateNodeRfConfig(
        nodeId: String,
        antennaHeightFeet: Double?,
        txPowerDbm: Double?,
        antennaGainDbi: Double?,
        cableLossDb: Double?,
        hwModel: String?,
        batteryChemistry: String,
        batteryNominalVoltage: Float,
        batteryCapacityMah: Int,
        avgCurrentDrawMa: Float,
        solarPanelWatts: Float,
        panelTiltDegrees: Int = SolarHardwareConfig.DEFAULT_SANDBOX.panelTiltDegrees
    ) {
        withContext(Dispatchers.IO) {
            writeMutex.withLock {
                val canonicalId = nodeId.trim().lowercase(Locale.US)
                if (canonicalId.isEmpty()) return@withLock
                val resolvedEntity = dao.getById(canonicalId)
                    ?: canonicalId.removePrefix("!").toLongOrNull(16)?.let {
                        dao.getByNodeNum(it) ?: dao.getByMaskedNodeNum(it)
                    }
                val targetId = resolvedEntity?.id ?: canonicalId
                if (resolvedEntity?.isConfigLocked == true) return@withLock
                dao.updateNodeRfConfig(
                    nodeId = targetId,
                    antennaHeightFeet = antennaHeightFeet?.coerceIn(
                        HardwarePowerDefaults.MIN_MAST_HEIGHT_FT.toDouble(),
                        HardwarePowerDefaults.MAX_MAST_HEIGHT_FT.toDouble()
                    ),
                    txPowerDbm = txPowerDbm?.coerceIn(
                        HardwarePowerDefaults.MIN_TX_POWER_DBM.toDouble(),
                        HardwarePowerDefaults.MAX_TX_POWER_DBM.toDouble()
                    ),
                    antennaGainDbi = antennaGainDbi?.coerceIn(
                        HardwarePowerDefaults.MIN_ANTENNA_GAIN_DBI.toDouble(),
                        HardwarePowerDefaults.MAX_ANTENNA_GAIN_DBI.toDouble()
                    ),
                    cableLossDb = cableLossDb?.coerceIn(
                        HardwarePowerDefaults.MIN_CABLE_LOSS_DB.toDouble(),
                        HardwarePowerDefaults.MAX_CABLE_LOSS_DB.toDouble()
                    ),
                    hwModel = hwModel?.trim()?.ifEmpty { null },
                    batteryChemistry = BatteryChemistry.fromId(batteryChemistry).id,
                    batteryNominalVoltage = batteryNominalVoltage.coerceIn(3.0f, 24.0f),
                    batteryCapacityMah = batteryCapacityMah.coerceIn(500, 50_000),
                    avgCurrentDrawMa = avgCurrentDrawMa.coerceIn(1.0f, 250.0f),
                    solarPanelWatts = solarPanelWatts.coerceIn(0.0f, 100.0f),
                    panelTiltDegrees = panelTiltDegrees.coerceIn(0, 90)
                )
            }
        }
    }

    suspend fun deleteNodeById(id: String) {
        withContext(Dispatchers.IO) {
            writeMutex.withLock {
                dao.deleteById(id.trim().lowercase(Locale.US))
            }
        }
    }

    suspend fun revertNodeEdits(id: String, baseNode: MeshNode?) {
        withContext(Dispatchers.IO) {
            writeMutex.withLock {
                val key = id.trim().lowercase(Locale.US)
                if (baseNode != null) {
                    dao.upsertEntity(
                        PlannedNodeEntity.fromMeshNode(
                            node = baseNode.copy(isEdited = false, isManual = false),
                            overrideLocation = false,
                            overrideTelemetry = false,
                            overrideName = false
                        )
                    )
                } else {
                    val existing = dao.getById(key) ?: return@withLock
                    dao.upsertEntity(
                        existing.copy(
                            isEdited = false,
                            overrideLocation = false,
                            overrideTelemetry = false,
                            overrideName = false,
                            customColorArgb = null,
                            notes = null,
                            antennaHeightFeet = null,
                            txPowerDbm = null,
                            antennaGainDbi = null,
                            cableLossDb = null,
                            modemPreset = null
                        )
                    )
                }
            }
        }
    }

    suspend fun mergeImportedNodes(
        incomingNodes: List<MeshNode>,
        fileName: String?
    ): List<MeshNode> = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val existingNodes = dao.getAllNodesOnce()
            val byNum = existingNodes.mapNotNull { entity -> entity.nodeNum?.let { it to entity } }.toMap().toMutableMap()
            val byId = existingNodes.associateBy { it.id }.toMutableMap()
            incomingNodes.forEach { incoming ->
                val existing = incoming.num?.let { byNum[it] } ?: byId[incoming.stableKey]
                if (incoming.isManual) {
                    if (existing == null) {
                        val created = PlannedNodeEntity.fromMeshNode(
                            node = incoming,
                            overrideLocation = true,
                            overrideTelemetry = false,
                            overrideName = true
                        )
                        dao.upsertEntity(created)
                        byId[created.id] = created
                        created.nodeNum?.let { byNum[it] = created }
                    }
                } else {
                    if (existing == null) {
                        if (incoming.isSelf) {
                            dao.clearOtherSelfFlags(incoming.stableKey)
                        }
                        val created = PlannedNodeEntity.fromMeshNode(incoming)
                        dao.upsertEntity(created)
                        byId[created.id] = created
                        created.nodeNum?.let { byNum[it] = created }
                    } else {
                        val update = meshNodeToLiveUpdate(incoming)
                        dao.upsertLiveNode(update)
                        val refreshed = dao.getById(existing.id)
                        if (refreshed != null) {
                            byId[refreshed.id] = refreshed
                            refreshed.nodeNum?.let { byNum[it] = refreshed }
                            if (!refreshed.isEdited && !refreshed.isConfigLocked && incoming.isFavorite != refreshed.isFavorite) {
                                val favorited = refreshed.copy(isFavorite = incoming.isFavorite)
                                dao.upsertEntity(favorited)
                                byId[favorited.id] = favorited
                                favorited.nodeNum?.let { byNum[it] = favorited }
                            }
                        }
                    }
                }
            }
            if (!fileName.isNullOrBlank()) {
                saveMeta(hasLoadedFile = true, loadedFileName = fileName)
            }
            dao.getAllNodesOnce().map { it.toMeshNode() }
        }
    }

    suspend fun replaceNonVirtualNodes(
        incomingNodes: List<MeshNode>,
        fileName: String?
    ): List<MeshNode> = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            dao.deleteAllNonVirtualNodes()
            val existingVirtualKeys = dao.getAllNodesOnce().mapTo(HashSet()) { it.id }
            val toInsert = incomingNodes.mapNotNull { node ->
                if (node.isManual && node.stableKey in existingVirtualKeys) {
                    null
                } else {
                    PlannedNodeEntity.fromMeshNode(
                        node = node,
                        overrideLocation = node.isManual,
                        overrideTelemetry = false,
                        overrideName = node.isManual
                    )
                }
            }
            if (toInsert.isNotEmpty()) {
                dao.upsertEntities(toInsert)
            }
            saveMeta(
                hasLoadedFile = !fileName.isNullOrBlank(),
                loadedFileName = fileName
            )
            dao.getAllNodesOnce().map { it.toMeshNode() }
        }
    }

    suspend fun clearNonVirtualNodes() {
        withContext(Dispatchers.IO) {
            writeMutex.withLock {
                dao.deleteAllNonVirtualNodes()
                saveMeta(hasLoadedFile = false, loadedFileName = null)
            }
        }
    }

    /**
     * Explicit user-confirmed full local database wipe ("Delete All Nodes").
     */
    suspend fun clearAllNodes() {
        withContext(Dispatchers.IO) {
            writeMutex.withLock {
                appContext?.let { ctx ->
                    listOf("cached_nodedb.json", "cached_nodedb_meta.json", "custom_nodes_store.json").forEach { name ->
                        runCatching {
                            val file = File(ctx.filesDir, name)
                            if (file.exists()) file.delete()
                        }
                    }
                }
                dao.deleteAllNodes()
                saveMeta(hasLoadedFile = false, loadedFileName = null)
            }
        }
    }

    private fun meshNodeToLiveUpdate(node: MeshNode): LiveTelemetryUpdate {
        return LiveTelemetryUpdate(
            nodeNum = node.num,
            nodeId = node.id,
            longName = node.longName.takeIf { it.isNotBlank() },
            shortName = node.shortName.takeIf { it.isNotBlank() },
            hwModel = node.hwModel,
            role = node.role,
            latitude = node.latitude,
            longitude = node.longitude,
            altitude = node.altitude,
            snr = node.snr,
            rssi = node.rssi,
            hopsAway = node.hopsAway,
            viaMqtt = node.viaMqtt,
            lastHeard = node.lastHeard,
            batteryLevel = node.deviceMetrics?.batteryLevel,
            voltage = node.deviceMetrics?.voltage,
            channelUtilization = node.deviceMetrics?.channelUtilization,
            airUtilTx = node.deviceMetrics?.airUtilTx,
            uptimeSeconds = node.deviceMetrics?.uptimeSeconds,
            temperature = node.environmentMetrics?.temperature,
            relativeHumidity = node.environmentMetrics?.relativeHumidity,
            barometricPressure = node.environmentMetrics?.barometricPressure,
            envVoltage = node.environmentMetrics?.voltage,
            envCurrent = node.environmentMetrics?.current,
            iaq = node.environmentMetrics?.iaq,
            lux = node.environmentMetrics?.lux,
            windDirection = node.environmentMetrics?.windDirection,
            windSpeed = node.environmentMetrics?.windSpeed,
            isSelf = node.isSelf.takeIf { it },
            neighborLinks = node.neighborLinks.takeIf { it.isNotEmpty() },
            rawJson = node.rawJson
        )
    }

    private fun saveMeta(hasLoadedFile: Boolean, loadedFileName: String?) {
        _datasetMeta.value = PersistedDatasetMeta(
            hasLoadedFile = hasLoadedFile,
            loadedFileName = loadedFileName
        )
        metaPrefs?.edit()?.apply {
            putBoolean(KEY_HAS_LOADED_FILE, hasLoadedFile)
            putString(KEY_LOADED_FILE_NAME, loadedFileName)
            apply()
        }
    }

    private fun loadMeta(): PersistedDatasetMeta {
        val p = metaPrefs ?: return PersistedDatasetMeta()
        return PersistedDatasetMeta(
            hasLoadedFile = p.getBoolean(KEY_HAS_LOADED_FILE, false),
            loadedFileName = p.getString(KEY_LOADED_FILE_NAME, null)
        )
    }

    companion object {
        private const val META_PREFS_NAME = "lemesh_room_dataset_meta"
        private const val KEY_HAS_LOADED_FILE = "has_loaded_file"
        private const val KEY_LOADED_FILE_NAME = "loaded_file_name"

        fun coordsDiffer(aLat: Double?, aLon: Double?, bLat: Double?, bLon: Double?): Boolean {
            if (aLat == null || aLon == null || bLat == null || bLon == null) {
                return (aLat != bLat) || (aLon != bLon)
            }
            return abs(aLat - bLat) > 1e-6 || abs(aLon - bLon) > 1e-6
        }
    }
}
