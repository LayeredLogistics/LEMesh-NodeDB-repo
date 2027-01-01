package us.lemesh.nodedb.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs

@Entity(
    tableName = "planned_nodes",
    indices = [Index(value = ["nodeNum"], unique = true)]
)
data class PlannedNodeEntity(
    @PrimaryKey
    val id: String,
    val nodeNum: Long? = null,
    val longName: String,
    val shortName: String,
    val role: String? = null,
    val hwModel: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val groundElevationMeters: Double? = null,
    val antennaHeightFeet: Double? = null,
    val txPowerDbm: Double? = null,
    val antennaGainDbi: Double? = null,
    val cableLossDb: Double? = null,
    val modemPreset: String? = null,
    val isVirtual: Boolean = false,
    val lastHeardTimestampMs: Long? = null,
    val lastRxSnr: Double? = null,
    val lastRxRssi: Int? = null,
    val batteryLevel: Int? = null,
    val notes: String? = null,
    val altitude: Int? = null,
    val hopsAway: Int? = null,
    val viaMqtt: Boolean = false,
    val isFavorite: Boolean = false,
    val isSelf: Boolean = false,
    val isEdited: Boolean = false,
    val customColorArgb: Int? = null,
    val maskLocationOnExport: Boolean = false,
    val overrideLocation: Boolean = false,
    val overrideTelemetry: Boolean = false,
    val overrideName: Boolean = false,
    val voltage: Double? = null,
    val channelUtilization: Double? = null,
    val airUtilTx: Double? = null,
    val uptimeSeconds: Long? = null,
    val temperature: Double? = null,
    val relativeHumidity: Double? = null,
    val barometricPressure: Double? = null,
    val envVoltage: Double? = null,
    val envCurrent: Double? = null,
    val iaq: Int? = null,
    val lux: Double? = null,
    val windDirection: Int? = null,
    val windSpeed: Double? = null,
    val neighborLinksJson: String? = null,
    val rawJson: String = "{}",
    val isConfigLocked: Boolean = false,
    val batteryChemistry: String = "LI_ION",
    val batteryNominalVoltage: Float = 3.7f,
    val batteryCapacityMah: Int = 9600,
    val avgCurrentDrawMa: Float = 14.0f,
    val solarPanelWatts: Float = 6.0f,
    val panelTiltDegrees: Int = 60,
    val chargeControllerType: String = "MPPT",
    val controllerEfficiencyPct: Int = 92,
    val winterHeaterWatts: Float = 0.0f,
    val heaterDutyCyclePct: Int = 35,
    val winterDeratingPct: Int = 45,
    val lastChUtilTimestampMs: Long = 0L,
    val latestNoiseFloorDbm: Float? = null,
    val avgNoiseFloorDbm: Float? = null,
    val lastLocalStatsTimestampMs: Long = 0L
) {
    fun toMeshNode(): MeshNode {
        val deviceMetrics = if (
            batteryLevel != null ||
            voltage != null ||
            channelUtilization != null ||
            airUtilTx != null ||
            uptimeSeconds != null
        ) {
            DeviceMetrics(
                batteryLevel = batteryLevel,
                voltage = voltage,
                channelUtilization = channelUtilization,
                airUtilTx = airUtilTx,
                uptimeSeconds = uptimeSeconds
            )
        } else null

        val envMetrics = if (
            temperature != null ||
            relativeHumidity != null ||
            barometricPressure != null ||
            envVoltage != null ||
            envCurrent != null ||
            iaq != null ||
            lux != null ||
            windDirection != null ||
            windSpeed != null
        ) {
            EnvironmentMetrics(
                temperature = temperature,
                relativeHumidity = relativeHumidity,
                barometricPressure = barometricPressure,
                voltage = envVoltage,
                current = envCurrent,
                iaq = iaq,
                lux = lux,
                windDirection = windDirection,
                windSpeed = windSpeed
            )
        } else null

        val lastHeardSeconds = lastHeardTimestampMs?.let { ms ->
            if (ms > 10_000_000_000L) ms / 1000L else ms
        }

        return MeshNode(
            num = nodeNum,
            id = id,
            longName = longName,
            shortName = shortName,
            hwModel = hwModel,
            role = role,
            latitude = latitude,
            longitude = longitude,
            altitude = altitude,
            hopsAway = hopsAway,
            viaMqtt = viaMqtt,
            isFavorite = isFavorite,
            isSelf = isSelf,
            snr = lastRxSnr,
            rssi = lastRxRssi,
            lastHeard = lastHeardSeconds,
            deviceMetrics = deviceMetrics,
            environmentMetrics = envMetrics,
            rawJson = rawJson,
            customColorArgb = customColorArgb,
            isManual = isVirtual,
            notes = notes,
            isEdited = isEdited,
            maskLocationOnExport = maskLocationOnExport,
            neighborLinks = decodeNeighborLinksJson(neighborLinksJson),
            groundElevationMeters = groundElevationMeters,
            antennaHeightFeet = antennaHeightFeet,
            txPowerDbm = txPowerDbm,
            antennaGainDbi = antennaGainDbi,
            cableLossDb = cableLossDb,
            modemPreset = modemPreset,
            isConfigLocked = isConfigLocked,
            batteryChemistry = batteryChemistry,
            batteryNominalVoltage = batteryNominalVoltage,
            batteryCapacityMah = batteryCapacityMah,
            avgCurrentDrawMa = avgCurrentDrawMa,
            solarPanelWatts = solarPanelWatts,
            panelTiltDegrees = panelTiltDegrees,
            chargeControllerType = chargeControllerType,
            controllerEfficiencyPct = controllerEfficiencyPct,
            winterHeaterWatts = winterHeaterWatts,
            heaterDutyCyclePct = heaterDutyCyclePct,
            winterDeratingPct = winterDeratingPct,
            lastChUtilTimestampMs = lastChUtilTimestampMs.takeIf { it > 0L }
                ?: if (channelUtilization != null || airUtilTx != null) normalizeTimestampMs(lastHeardTimestampMs) else null,
            latestNoiseFloorDbm = latestNoiseFloorDbm,
            avgNoiseFloorDbm = avgNoiseFloorDbm,
            lastLocalStatsTimestampMs = lastLocalStatsTimestampMs.takeIf { it > 0L }
        )
    }

    companion object {
        fun normalizeTimestampMs(raw: Long?): Long? {
            if (raw == null || raw <= 0L) return null
            return if (raw < 10_000_000_000L) raw * 1000L else raw
        }

        fun encodeNeighborLinksJson(links: List<NeighborLinkTelemetry>): String? {
            if (links.isEmpty()) return null
            val arr = JSONArray()
            links.forEach { link ->
                arr.put(
                    JSONObject().apply {
                        putOpt("neighborNum", link.neighborNum)
                        put("neighborId", link.neighborId)
                        put("snrDb", link.snrDb)
                        putOpt("lastRxTime", link.lastRxTime)
                    }
                )
            }
            return arr.toString()
        }

        fun decodeNeighborLinksJson(json: String?): List<NeighborLinkTelemetry> {
            if (json.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(json)
                buildList(arr.length()) {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val neighborId = obj.optString("neighborId", "")
                        if (neighborId.isBlank()) continue
                        val snrDb = obj.optDouble("snrDb", Double.NaN)
                        if (!snrDb.isFinite()) continue
                        add(
                            NeighborLinkTelemetry(
                                neighborNum = if (obj.has("neighborNum") && !obj.isNull("neighborNum")) obj.optLong("neighborNum") else null,
                                neighborId = neighborId,
                                snrDb = snrDb,
                                lastRxTime = if (obj.has("lastRxTime") && !obj.isNull("lastRxTime")) obj.optLong("lastRxTime") else null
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }

        fun mergeNeighborLists(
            existingJson: String?,
            incoming: List<NeighborLinkTelemetry>?
        ): String? {
            if (incoming.isNullOrEmpty()) return existingJson
            val existing = decodeNeighborLinksJson(existingJson)
            val byKey = LinkedHashMap<String, NeighborLinkTelemetry>(existing.size + incoming.size)
            existing.forEach { n ->
                val nk = n.neighborId.ifBlank { n.neighborNum?.toString().orEmpty() }.lowercase(Locale.US)
                if (nk.isNotEmpty()) byKey[nk] = n
            }
            incoming.forEach { n ->
                val nk = n.neighborId.ifBlank { n.neighborNum?.toString().orEmpty() }.lowercase(Locale.US)
                if (nk.isNotEmpty()) byKey[nk] = n
            }
            return encodeNeighborLinksJson(byKey.values.toList())
        }

        fun fromMeshNode(
            node: MeshNode,
            overrideLocation: Boolean = false,
            overrideTelemetry: Boolean = false,
            overrideName: Boolean = false
        ): PlannedNodeEntity {
            val canonicalId = node.stableKey
            val resolvedNum = node.num ?: canonicalId.removePrefix("!").toLongOrNull(16)
            return PlannedNodeEntity(
                id = canonicalId,
                nodeNum = resolvedNum,
                longName = node.longName,
                shortName = node.shortName,
                role = node.role,
                hwModel = node.hwModel,
                latitude = node.latitude,
                longitude = node.longitude,
                groundElevationMeters = node.groundElevationMeters,
                antennaHeightFeet = node.antennaHeightFeet,
                txPowerDbm = node.txPowerDbm,
                antennaGainDbi = node.antennaGainDbi,
                cableLossDb = node.cableLossDb,
                modemPreset = node.modemPreset,
                isVirtual = node.isManual,
                lastHeardTimestampMs = normalizeTimestampMs(node.lastHeard),
                lastRxSnr = node.snr,
                lastRxRssi = node.rssi,
                batteryLevel = node.deviceMetrics?.batteryLevel,
                notes = node.notes,
                altitude = node.altitude,
                hopsAway = node.hopsAway,
                viaMqtt = node.viaMqtt,
                isFavorite = node.isFavorite,
                isSelf = node.isSelf,
                isEdited = node.isEdited,
                customColorArgb = node.customColorArgb,
                maskLocationOnExport = node.maskLocationOnExport,
                overrideLocation = overrideLocation,
                overrideTelemetry = overrideTelemetry,
                overrideName = overrideName,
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
                neighborLinksJson = encodeNeighborLinksJson(node.neighborLinks),
                rawJson = node.rawJson.ifBlank {
                    CustomNodeStore.serializeNodeToJsonObject(node).toString(2)
                },
                isConfigLocked = node.isConfigLocked,
                batteryChemistry = node.batteryChemistry,
                batteryNominalVoltage = node.batteryNominalVoltage,
                batteryCapacityMah = node.batteryCapacityMah,
                avgCurrentDrawMa = node.avgCurrentDrawMa,
                solarPanelWatts = node.solarPanelWatts,
                panelTiltDegrees = node.panelTiltDegrees,
                chargeControllerType = node.chargeControllerType,
                controllerEfficiencyPct = node.controllerEfficiencyPct,
                winterHeaterWatts = node.winterHeaterWatts,
                heaterDutyCyclePct = node.heaterDutyCyclePct,
                winterDeratingPct = node.winterDeratingPct,
                lastChUtilTimestampMs = node.lastChUtilTimestampMs?.takeIf { it > 0L }
                    ?: if (node.deviceMetrics?.channelUtilization != null || node.deviceMetrics?.airUtilTx != null) {
                        normalizeTimestampMs(node.lastHeard) ?: 0L
                    } else {
                        0L
                    },
                latestNoiseFloorDbm = node.latestNoiseFloorDbm,
                avgNoiseFloorDbm = node.avgNoiseFloorDbm,
                lastLocalStatsTimestampMs = node.lastLocalStatsTimestampMs?.takeIf { it > 0L } ?: 0L
            )
        }
    }
}

@Dao
interface PlannedNodeDao {

    @Query("SELECT * FROM planned_nodes ORDER BY isSelf DESC, lastHeardTimestampMs DESC, longName ASC")
    fun observeAllNodes(): Flow<List<PlannedNodeEntity>>

    @Query("SELECT * FROM planned_nodes ORDER BY isSelf DESC, lastHeardTimestampMs DESC, longName ASC")
    suspend fun getAllNodesOnce(): List<PlannedNodeEntity>

    @Query("SELECT COUNT(*) FROM planned_nodes")
    suspend fun countNodes(): Int

    @Query("SELECT * FROM planned_nodes WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): PlannedNodeEntity?

    @Query("SELECT * FROM planned_nodes WHERE nodeNum = :nodeNum LIMIT 1")
    suspend fun getByNodeNum(nodeNum: Long): PlannedNodeEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEntity(entity: PlannedNodeEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEntities(entities: List<PlannedNodeEntity>)

    @Query("UPDATE planned_nodes SET isSelf = 0 WHERE isSelf = 1 AND id != :keepId")
    suspend fun clearOtherSelfFlags(keepId: String)

    @Query("DELETE FROM planned_nodes WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM planned_nodes WHERE isVirtual = 0")
    suspend fun deleteAllNonVirtualNodes()

    @Query(
        """
        DELETE FROM planned_nodes
        WHERE isFavorite = 0
          AND isVirtual = 0
          AND isSelf = 0
          AND isEdited = 0
          AND lastHeardTimestampMs IS NOT NULL
          AND lastHeardTimestampMs < :cutoffMs
        """
    )
    suspend fun pruneStaleNodes(cutoffMs: Long): Int

    @Query("DELETE FROM planned_nodes")
    suspend fun deleteAllNodes()

    @Query("UPDATE planned_nodes SET isConfigLocked = :locked WHERE id = :nodeId")
    suspend fun setNodeConfigLocked(nodeId: String, locked: Boolean)

    @Query("SELECT * FROM planned_nodes WHERE nodeNum IS NOT NULL AND (nodeNum & 4294967295) = (:nodeNum & 4294967295) LIMIT 1")
    suspend fun getByMaskedNodeNum(nodeNum: Long): PlannedNodeEntity?

    @Query("UPDATE planned_nodes SET isFavorite = :isFavorite WHERE id = :nodeId")
    suspend fun setNodeFavorite(nodeId: String, isFavorite: Boolean)

    @Query(
        """
        UPDATE planned_nodes SET
            batteryChemistry = :batteryChemistry,
            batteryNominalVoltage = :batteryNominalVoltage,
            batteryCapacityMah = :batteryCapacityMah,
            avgCurrentDrawMa = :avgCurrentDrawMa,
            solarPanelWatts = :solarPanelWatts,
            panelTiltDegrees = :panelTiltDegrees,
            chargeControllerType = :chargeControllerType,
            controllerEfficiencyPct = :controllerEfficiencyPct,
            winterHeaterWatts = :winterHeaterWatts,
            heaterDutyCyclePct = :heaterDutyCyclePct,
            winterDeratingPct = :winterDeratingPct
        WHERE id = :nodeId
        """
    )
    suspend fun updateNodeSolarHardware(
        nodeId: String,
        batteryChemistry: String,
        batteryNominalVoltage: Float,
        batteryCapacityMah: Int,
        avgCurrentDrawMa: Float,
        solarPanelWatts: Float,
        panelTiltDegrees: Int,
        chargeControllerType: String,
        controllerEfficiencyPct: Int,
        winterHeaterWatts: Float,
        heaterDutyCyclePct: Int,
        winterDeratingPct: Int
    )

    @Query(
        """
        UPDATE planned_nodes SET
            antennaHeightFeet = :antennaHeightFeet,
            txPowerDbm = :txPowerDbm,
            antennaGainDbi = :antennaGainDbi,
            cableLossDb = :cableLossDb,
            hwModel = :hwModel,
            batteryChemistry = :batteryChemistry,
            batteryNominalVoltage = :batteryNominalVoltage,
            batteryCapacityMah = :batteryCapacityMah,
            avgCurrentDrawMa = :avgCurrentDrawMa,
            solarPanelWatts = :solarPanelWatts,
            panelTiltDegrees = :panelTiltDegrees
        WHERE id = :nodeId AND isConfigLocked = 0
        """
    )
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
        panelTiltDegrees: Int
    )

    @Transaction
    suspend fun toggleNodeFavoriteByNum(nodeNum: Int): Boolean {
        val unsignedNum = nodeNum.toLong() and 0xFFFFFFFFL
        val hexId = String.format(Locale.US, "!%08x", unsignedNum)
        val existing = getByNodeNum(unsignedNum)
            ?: getByMaskedNodeNum(unsignedNum)
            ?: getById(hexId)
        if (existing != null) {
            val next = !existing.isFavorite
            setNodeFavorite(existing.id, next)
            return next
        }
        val suffix = hexId.removePrefix("!").takeLast(4).uppercase(Locale.US)
        upsertEntity(
            PlannedNodeEntity(
                id = hexId,
                nodeNum = unsignedNum,
                longName = "Node $suffix",
                shortName = suffix,
                isFavorite = true
            )
        )
        return true
    }

    @Transaction
    suspend fun upsertLiveNode(update: LiveTelemetryUpdate) {
        val resolvedNum = update.nodeNum ?: update.nodeId.trim().removePrefix("!").toLongOrNull(16)
        val rawKey = update.stableKey
            ?: resolvedNum?.let { LiveTelemetryUpdate.formatNodeNumAsHex(it) }
            ?: return
        val canonicalKey = rawKey.trim().lowercase(Locale.US)
        if (canonicalKey.isEmpty()) return

        val existing = resolvedNum?.let { getByNodeNum(it) } ?: getById(canonicalKey)
        val targetId = existing?.id ?: canonicalKey
        if (update.isSelf == true) {
            clearOtherSelfFlags(targetId)
        }

        val incomingLastHeardMs = PlannedNodeEntity.normalizeTimestampMs(update.lastHeard)

        val clampedChUtil = update.channelUtilization?.takeIf { it.isFinite() && it >= 0.0 }?.coerceIn(0.0, 100.0)
        val clampedAirTx = update.airUtilTx?.takeIf { it.isFinite() && it >= 0.0 }?.coerceIn(0.0, 100.0)
        val chUtilTimestampMs = if (clampedChUtil != null || clampedAirTx != null) {
            incomingLastHeardMs ?: System.currentTimeMillis()
        } else {
            0L
        }
        val incomingNoiseFloorDbm = update.noiseFloorDbm?.takeIf { it != 0 }?.toFloat()
        val localStatsTimestampMs = if (incomingNoiseFloorDbm != null) {
            incomingLastHeardMs ?: System.currentTimeMillis()
        } else {
            0L
        }

        if (existing == null) {
            val suffix = canonicalKey.removePrefix("!").takeLast(4).uppercase(Locale.US)
            val created = PlannedNodeEntity(
                id = canonicalKey,
                nodeNum = resolvedNum,
                longName = update.longName?.takeIf { it.isNotBlank() } ?: "Node $suffix",
                shortName = update.shortName?.takeIf { it.isNotBlank() } ?: suffix,
                role = update.role?.takeIf { it.isNotBlank() },
                hwModel = update.hwModel?.takeIf { it.isNotBlank() },
                latitude = update.latitude,
                longitude = update.longitude,
                groundElevationMeters = null,
                antennaHeightFeet = null,
                txPowerDbm = null,
                antennaGainDbi = null,
                cableLossDb = null,
                modemPreset = null,
                isVirtual = false,
                lastHeardTimestampMs = incomingLastHeardMs,
                lastRxSnr = update.snr,
                lastRxRssi = update.rssi,
                batteryLevel = update.batteryLevel,
                notes = null,
                altitude = update.altitude,
                hopsAway = update.hopsAway,
                viaMqtt = update.viaMqtt ?: true,
                isFavorite = false,
                isSelf = update.isSelf ?: false,
                isEdited = false,
                customColorArgb = null,
                maskLocationOnExport = false,
                overrideLocation = false,
                overrideTelemetry = false,
                overrideName = false,
                voltage = update.voltage,
                channelUtilization = clampedChUtil,
                airUtilTx = clampedAirTx,
                uptimeSeconds = update.uptimeSeconds,
                temperature = update.temperature,
                relativeHumidity = update.relativeHumidity,
                barometricPressure = update.barometricPressure,
                envVoltage = update.envVoltage,
                envCurrent = update.envCurrent,
                iaq = update.iaq,
                lux = update.lux,
                windDirection = update.windDirection,
                windSpeed = update.windSpeed,
                neighborLinksJson = update.neighborLinks?.let { PlannedNodeEntity.encodeNeighborLinksJson(it) },
                rawJson = update.rawJson ?: "{}",
                lastChUtilTimestampMs = chUtilTimestampMs,
                latestNoiseFloorDbm = incomingNoiseFloorDbm,
                avgNoiseFloorDbm = incomingNoiseFloorDbm,
                lastLocalStatsTimestampMs = localStatsTimestampMs
            )
            upsertEntity(created)
            return
        }

        val lockCoords = existing.overrideLocation || existing.isConfigLocked
        val coordsMoved = !lockCoords &&
            update.latitude != null &&
            update.longitude != null &&
            (existing.latitude == null ||
                existing.longitude == null ||
                abs(existing.latitude - update.latitude) > 1e-6 ||
                abs(existing.longitude - update.longitude) > 1e-6)

        val nextLat = if (lockCoords) {
            existing.latitude
        } else {
            update.latitude ?: existing.latitude
        }
        val nextLon = if (lockCoords) {
            existing.longitude
        } else {
            update.longitude ?: existing.longitude
        }
        val nextAlt = if (lockCoords) {
            existing.altitude
        } else {
            update.altitude ?: existing.altitude
        }
        val nextGroundElevation = if (coordsMoved) null else existing.groundElevationMeters

        val preserveName = existing.overrideName || existing.isConfigLocked
        val nextLongName = if (preserveName) {
            existing.longName
        } else {
            update.longName?.takeIf { it.isNotBlank() } ?: existing.longName
        }
        val nextShortName = if (preserveName) {
            existing.shortName
        } else {
            update.shortName?.takeIf { it.isNotBlank() } ?: existing.shortName
        }

        val nextLastHeardMs = listOfNotNull(existing.lastHeardTimestampMs, incomingLastHeardMs).maxOrNull()

        val updated = existing.copy(
            nodeNum = existing.nodeNum ?: resolvedNum,
            longName = nextLongName,
            shortName = nextShortName,
            role = if ((existing.isEdited || existing.isConfigLocked) && !existing.role.isNullOrBlank()) {
                existing.role
            } else {
                update.role?.takeIf { it.isNotBlank() } ?: existing.role
            },
            hwModel = if ((existing.isEdited || existing.isConfigLocked) && !existing.hwModel.isNullOrBlank()) {
                existing.hwModel
            } else {
                update.hwModel?.takeIf { it.isNotBlank() } ?: existing.hwModel
            },
            latitude = nextLat,
            longitude = nextLon,
            altitude = nextAlt,
            groundElevationMeters = nextGroundElevation,
            // Always preserve user-configured RF site overrides & notes
            antennaHeightFeet = existing.antennaHeightFeet,
            txPowerDbm = existing.txPowerDbm,
            antennaGainDbi = existing.antennaGainDbi,
            cableLossDb = existing.cableLossDb,
            modemPreset = existing.modemPreset,
            notes = existing.notes,
            customColorArgb = existing.customColorArgb,
            isVirtual = existing.isVirtual,
            isEdited = existing.isEdited,
            isFavorite = existing.isFavorite,
            isConfigLocked = existing.isConfigLocked,
            maskLocationOnExport = existing.maskLocationOnExport,
            overrideLocation = existing.overrideLocation,
            overrideTelemetry = existing.overrideTelemetry,
            overrideName = existing.overrideName,
            // Refresh live telemetry unless user overrode telemetry
            lastHeardTimestampMs = nextLastHeardMs,
            lastRxSnr = if (existing.overrideTelemetry) existing.lastRxSnr else (update.snr ?: existing.lastRxSnr),
            lastRxRssi = if (existing.overrideTelemetry) existing.lastRxRssi else (update.rssi ?: existing.lastRxRssi),
            hopsAway = if (existing.overrideTelemetry) existing.hopsAway else (update.hopsAway ?: existing.hopsAway),
            viaMqtt = when {
                existing.overrideTelemetry -> existing.viaMqtt
                existing.viaMqtt == false &&
                    (existing.lastHeardTimestampMs ?: 0L) >= (incomingLastHeardMs ?: 0L) -> false
                else -> update.viaMqtt ?: existing.viaMqtt
            },
            isSelf = if (update.isSelf == true) true else existing.isSelf,
            batteryLevel = update.batteryLevel ?: existing.batteryLevel,
            voltage = update.voltage ?: existing.voltage,
            channelUtilization = clampedChUtil ?: existing.channelUtilization,
            airUtilTx = clampedAirTx ?: existing.airUtilTx,
            uptimeSeconds = update.uptimeSeconds ?: existing.uptimeSeconds,
            temperature = update.temperature ?: existing.temperature,
            relativeHumidity = update.relativeHumidity ?: existing.relativeHumidity,
            barometricPressure = update.barometricPressure ?: existing.barometricPressure,
            envVoltage = update.envVoltage ?: existing.envVoltage,
            envCurrent = update.envCurrent ?: existing.envCurrent,
            iaq = update.iaq ?: existing.iaq,
            lux = update.lux ?: existing.lux,
            windDirection = update.windDirection ?: existing.windDirection,
            windSpeed = update.windSpeed ?: existing.windSpeed,
            neighborLinksJson = PlannedNodeEntity.mergeNeighborLists(existing.neighborLinksJson, update.neighborLinks),
            rawJson = update.rawJson ?: existing.rawJson,
            batteryChemistry = existing.batteryChemistry,
            batteryNominalVoltage = existing.batteryNominalVoltage,
            batteryCapacityMah = existing.batteryCapacityMah,
            avgCurrentDrawMa = existing.avgCurrentDrawMa,
            solarPanelWatts = existing.solarPanelWatts,
            panelTiltDegrees = existing.panelTiltDegrees,
            chargeControllerType = existing.chargeControllerType,
            controllerEfficiencyPct = existing.controllerEfficiencyPct,
            winterHeaterWatts = existing.winterHeaterWatts,
            heaterDutyCyclePct = existing.heaterDutyCyclePct,
            winterDeratingPct = existing.winterDeratingPct,
            lastChUtilTimestampMs = maxOf(existing.lastChUtilTimestampMs, chUtilTimestampMs),
            latestNoiseFloorDbm = incomingNoiseFloorDbm ?: existing.latestNoiseFloorDbm,
            avgNoiseFloorDbm = when {
                incomingNoiseFloorDbm == null -> existing.avgNoiseFloorDbm
                existing.avgNoiseFloorDbm == null -> incomingNoiseFloorDbm
                else -> (existing.avgNoiseFloorDbm * 0.7f) + (incomingNoiseFloorDbm * 0.3f)
            },
            lastLocalStatsTimestampMs = maxOf(existing.lastLocalStatsTimestampMs, localStatsTimestampMs)
        )
        upsertEntity(updated)
    }

    @Transaction
    suspend fun upsertLiveNodes(updates: List<LiveTelemetryUpdate>) {
        updates.forEach { upsertLiveNode(it) }
    }
}

@Database(
    entities = [
        PlannedNodeEntity::class,
        TelemetrySampleEntity::class,
        NeighborLinkSampleEntity::class,
        GpsTrackPointEntity::class,
        MeshMessageEntity::class,
        NeighborEdgeEntity::class,
        TracerouteRecordEntity::class,
        RadioProfileEntity::class,
        NodeTemplateEntity::class,
        us.lemesh.nodedb.feature.topology3d.TopologyLinkObservationEntity::class
    ],
    version = 15,
    exportSchema = false
)
abstract class RfPlannerDatabase : RoomDatabase() {
    abstract fun plannedNodeDao(): PlannedNodeDao
    abstract fun telemetryHistoryDao(): TelemetryHistoryDao
    abstract fun meshMessageDao(): MeshMessageDao
    abstract fun neighborEdgeDao(): NeighborEdgeDao
    abstract fun tracerouteRecordDao(): TracerouteRecordDao
    abstract fun radioProfileDao(): RadioProfileDao
    abstract fun nodeTemplateDao(): NodeTemplateDao
    abstract fun topologyLinkObservationDao(): us.lemesh.nodedb.feature.topology3d.TopologyLinkObservationDao

    companion object {
        const val DATABASE_NAME = "lemesh_horizon_nodes.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE planned_nodes ADD COLUMN envVoltage REAL")
                db.execSQL("ALTER TABLE planned_nodes ADD COLUMN envCurrent REAL")
                db.execSQL("ALTER TABLE planned_nodes ADD COLUMN iaq INTEGER")
                db.execSQL("ALTER TABLE planned_nodes ADD COLUMN lux REAL")
                db.execSQL("ALTER TABLE planned_nodes ADD COLUMN windDirection INTEGER")
                db.execSQL("ALTER TABLE planned_nodes ADD COLUMN windSpeed REAL")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS telemetry_samples (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        nodeNum INTEGER NOT NULL,
                        timestampMs INTEGER NOT NULL,
                        batteryLevel INTEGER,
                        voltage REAL,
                        channelUtilization REAL,
                        airUtilTx REAL,
                        uptimeSeconds INTEGER,
                        temperatureCelsius REAL,
                        relativeHumidity REAL,
                        barometricPressure REAL,
                        envVoltage REAL,
                        envCurrent REAL,
                        iaq INTEGER,
                        lux REAL,
                        windDirection INTEGER,
                        windSpeed REAL,
                        rxSnr REAL,
                        rxRssi INTEGER
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_telemetry_samples_nodeNum_timestampMs ON telemetry_samples (nodeNum, timestampMs)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS gps_track_points (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        nodeNum INTEGER NOT NULL,
                        timestampMs INTEGER NOT NULL,
                        latitude REAL NOT NULL,
                        longitude REAL NOT NULL,
                        altitudeMeters INTEGER,
                        rxSnr REAL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_gps_track_points_nodeNum_timestampMs ON gps_track_points (nodeNum, timestampMs)"
                )
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE planned_nodes ADD COLUMN isConfigLocked INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                var hasIsFavorite = false
                db.query("PRAGMA table_info(planned_nodes)").use { cursor ->
                    val nameIdx = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) {
                        if (nameIdx >= 0 && cursor.getString(nameIdx) == "isFavorite") {
                            hasIsFavorite = true
                            break
                        }
                    }
                }
                if (!hasIsFavorite) {
                    db.execSQL(
                        "ALTER TABLE planned_nodes ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0"
                    )
                }
            }
        }

        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val existingColumns = HashSet<String>()
                db.query("PRAGMA table_info(planned_nodes)").use { cursor ->
                    val nameIdx = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) {
                        if (nameIdx >= 0) {
                            existingColumns += cursor.getString(nameIdx)
                        }
                    }
                }
                val columnsToAdd = listOf(
                    "batteryChemistry" to "ALTER TABLE planned_nodes ADD COLUMN batteryChemistry TEXT NOT NULL DEFAULT 'LI_ION'",
                    "batteryNominalVoltage" to "ALTER TABLE planned_nodes ADD COLUMN batteryNominalVoltage REAL NOT NULL DEFAULT 3.7",
                    "batteryCapacityMah" to "ALTER TABLE planned_nodes ADD COLUMN batteryCapacityMah INTEGER NOT NULL DEFAULT 9600",
                    "avgCurrentDrawMa" to "ALTER TABLE planned_nodes ADD COLUMN avgCurrentDrawMa REAL NOT NULL DEFAULT 14.0",
                    "solarPanelWatts" to "ALTER TABLE planned_nodes ADD COLUMN solarPanelWatts REAL NOT NULL DEFAULT 6.0",
                    "panelTiltDegrees" to "ALTER TABLE planned_nodes ADD COLUMN panelTiltDegrees INTEGER NOT NULL DEFAULT 60",
                    "chargeControllerType" to "ALTER TABLE planned_nodes ADD COLUMN chargeControllerType TEXT NOT NULL DEFAULT 'MPPT'",
                    "controllerEfficiencyPct" to "ALTER TABLE planned_nodes ADD COLUMN controllerEfficiencyPct INTEGER NOT NULL DEFAULT 92",
                    "winterHeaterWatts" to "ALTER TABLE planned_nodes ADD COLUMN winterHeaterWatts REAL NOT NULL DEFAULT 0.0",
                    "heaterDutyCyclePct" to "ALTER TABLE planned_nodes ADD COLUMN heaterDutyCyclePct INTEGER NOT NULL DEFAULT 35",
                    "winterDeratingPct" to "ALTER TABLE planned_nodes ADD COLUMN winterDeratingPct INTEGER NOT NULL DEFAULT 45"
                )
                columnsToAdd.forEach { (colName, sql) ->
                    if (colName !in existingColumns) {
                        db.execSQL(sql)
                    }
                }
            }
        }

        val MIGRATION_5_6: Migration = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val plannedColumns = HashSet<String>()
                db.query("PRAGMA table_info(planned_nodes)").use { cursor ->
                    val nameIdx = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) {
                        if (nameIdx >= 0) {
                            plannedColumns += cursor.getString(nameIdx)
                        }
                    }
                }
                if ("lastChUtilTimestampMs" !in plannedColumns) {
                    db.execSQL(
                        "ALTER TABLE planned_nodes ADD COLUMN lastChUtilTimestampMs INTEGER NOT NULL DEFAULT 0"
                    )
                }

                val sampleColumns = HashSet<String>()
                db.query("PRAGMA table_info(telemetry_samples)").use { cursor ->
                    val nameIdx = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) {
                        if (nameIdx >= 0) {
                            sampleColumns += cursor.getString(nameIdx)
                        }
                    }
                }
                if ("channelUtilization" !in sampleColumns) {
                    db.execSQL("ALTER TABLE telemetry_samples ADD COLUMN channelUtilization REAL")
                }
                if ("airUtilTx" !in sampleColumns) {
                    db.execSQL("ALTER TABLE telemetry_samples ADD COLUMN airUtilTx REAL")
                }
            }
        }

        val MIGRATION_6_7: Migration = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val trackColumns = HashSet<String>()
                db.query("PRAGMA table_info(gps_track_points)").use { cursor ->
                    val nameIdx = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) {
                        if (nameIdx >= 0) {
                            trackColumns += cursor.getString(nameIdx)
                        }
                    }
                }
                if ("rxRssi" !in trackColumns) {
                    db.execSQL("ALTER TABLE gps_track_points ADD COLUMN rxRssi INTEGER")
                }
                if ("fromNodeName" !in trackColumns) {
                    db.execSQL("ALTER TABLE gps_track_points ADD COLUMN fromNodeName TEXT")
                }
                if ("elapsedSinceLastPacketMs" !in trackColumns) {
                    db.execSQL("ALTER TABLE gps_track_points ADD COLUMN elapsedSinceLastPacketMs INTEGER")
                }
            }
        }

        val MIGRATION_7_8: Migration = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS mesh_messages (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        packetId INTEGER NOT NULL,
                        conversationKey TEXT NOT NULL,
                        channelIndex INTEGER NOT NULL,
                        senderNodeNum INTEGER NOT NULL,
                        recipientNodeNum INTEGER NOT NULL,
                        isOutgoing INTEGER NOT NULL,
                        body TEXT NOT NULL,
                        timestampMs INTEGER NOT NULL,
                        deliveryStatus TEXT NOT NULL,
                        routingError TEXT,
                        rxSnr REAL,
                        rxRssi INTEGER,
                        hopsUsed INTEGER,
                        isRead INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_mesh_messages_packetId ON mesh_messages (packetId)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_mesh_messages_conversationKey ON mesh_messages (conversationKey)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_mesh_messages_timestampMs ON mesh_messages (timestampMs)"
                )
            }
        }

        val MIGRATION_8_9: Migration = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS neighbor_edges (
                        fromNodeNum INTEGER NOT NULL,
                        toNodeNum INTEGER NOT NULL,
                        snrDb REAL NOT NULL,
                        lastObservedMs INTEGER NOT NULL,
                        PRIMARY KEY(fromNodeNum, toNodeNum)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_neighbor_edges_fromNodeNum ON neighbor_edges (fromNodeNum)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_neighbor_edges_toNodeNum ON neighbor_edges (toNodeNum)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_neighbor_edges_lastObservedMs ON neighbor_edges (lastObservedMs)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS traceroute_records (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        packetId INTEGER NOT NULL,
                        timestampMs INTEGER NOT NULL,
                        requesterNodeNum INTEGER NOT NULL,
                        responderNodeNum INTEGER NOT NULL,
                        hasReturnPath INTEGER NOT NULL,
                        hopsJson TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_traceroute_records_timestampMs ON traceroute_records (timestampMs)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_traceroute_records_responderNodeNum ON traceroute_records (responderNodeNum)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS radio_profiles (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        createdAtMs INTEGER NOT NULL,
                        firmwareVersion TEXT,
                        hwModel TEXT,
                        role TEXT,
                        modemPreset TEXT,
                        hopLimit INTEGER,
                        txPowerDbm INTEGER,
                        region TEXT,
                        telemetryDeviceIntervalSec INTEGER,
                        telemetryEnvIntervalSec INTEGER,
                        channelsJson TEXT NOT NULL DEFAULT '[]',
                        configBlobBase64 TEXT NOT NULL DEFAULT '',
                        moduleConfigBlobBase64 TEXT NOT NULL DEFAULT '',
                        meshtasticUrl TEXT NOT NULL DEFAULT ''
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_radio_profiles_createdAtMs ON radio_profiles (createdAtMs)"
                )

                val trackColumns = HashSet<String>()
                db.query("PRAGMA table_info(gps_track_points)").use { cursor ->
                    val nameIdx = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) {
                        if (nameIdx >= 0) {
                            trackColumns += cursor.getString(nameIdx)
                        }
                    }
                }
                if ("rangeTestPdrPct" !in trackColumns) {
                    db.execSQL("ALTER TABLE gps_track_points ADD COLUMN rangeTestPdrPct REAL")
                }
            }
        }

        val MIGRATION_9_10: Migration = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val existingColumns = HashSet<String>()
                db.query("PRAGMA table_info(traceroute_records)").use { cursor ->
                    val nameIdx = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) {
                        if (nameIdx >= 0) {
                            existingColumns += cursor.getString(nameIdx)
                        }
                    }
                }
                if ("sourceNodeNum" !in existingColumns) {
                    db.execSQL("ALTER TABLE traceroute_records ADD COLUMN sourceNodeNum INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("UPDATE traceroute_records SET sourceNodeNum = requesterNodeNum")
                }
                if ("targetNodeNum" !in existingColumns) {
                    db.execSQL("ALTER TABLE traceroute_records ADD COLUMN targetNodeNum INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("UPDATE traceroute_records SET targetNodeNum = responderNodeNum")
                }
                if ("targetNodeName" !in existingColumns) {
                    db.execSQL("ALTER TABLE traceroute_records ADD COLUMN targetNodeName TEXT NOT NULL DEFAULT ''")
                }
                if ("targetShortName" !in existingColumns) {
                    db.execSQL("ALTER TABLE traceroute_records ADD COLUMN targetShortName TEXT NOT NULL DEFAULT ''")
                }
                if ("forwardHopNodeNumsJson" !in existingColumns) {
                    db.execSQL("ALTER TABLE traceroute_records ADD COLUMN forwardHopNodeNumsJson TEXT NOT NULL DEFAULT '[]'")
                }
                if ("forwardHopSnrsJson" !in existingColumns) {
                    db.execSQL("ALTER TABLE traceroute_records ADD COLUMN forwardHopSnrsJson TEXT NOT NULL DEFAULT '[]'")
                }
                if ("returnHopNodeNumsJson" !in existingColumns) {
                    db.execSQL("ALTER TABLE traceroute_records ADD COLUMN returnHopNodeNumsJson TEXT NOT NULL DEFAULT '[]'")
                }
                if ("returnHopSnrsJson" !in existingColumns) {
                    db.execSQL("ALTER TABLE traceroute_records ADD COLUMN returnHopSnrsJson TEXT NOT NULL DEFAULT '[]'")
                }
                if ("roundTripMs" !in existingColumns) {
                    db.execSQL("ALTER TABLE traceroute_records ADD COLUMN roundTripMs INTEGER")
                }
                if ("isComplete" !in existingColumns) {
                    db.execSQL("ALTER TABLE traceroute_records ADD COLUMN isComplete INTEGER NOT NULL DEFAULT 1")
                }
            }
        }

        val MIGRATION_10_11: Migration = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS node_templates (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        hwModel TEXT NOT NULL DEFAULT 'RAK4631',
                        mastHeightFeet REAL NOT NULL DEFAULT 30.0,
                        txPowerDbm REAL NOT NULL DEFAULT 22.0,
                        antennaGainDbi REAL NOT NULL DEFAULT 3.0,
                        cableLossDb REAL NOT NULL DEFAULT 0.5,
                        hasScreen INTEGER NOT NULL DEFAULT 0,
                        hasGps INTEGER NOT NULL DEFAULT 0,
                        batteryCapacityMah INTEGER NOT NULL DEFAULT 9600,
                        avgCurrentDrawMa REAL NOT NULL DEFAULT 14.0,
                        solarPanelWatts REAL NOT NULL DEFAULT 6.0,
                        createdAtMs INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_node_templates_createdAtMs ON node_templates (createdAtMs)"
                )
            }
        }

        val MIGRATION_11_12: Migration = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val plannedColumns = HashSet<String>()
                db.query("PRAGMA table_info(planned_nodes)").use { cursor ->
                    val nameIdx = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) {
                        if (nameIdx >= 0) {
                            plannedColumns += cursor.getString(nameIdx)
                        }
                    }
                }
                if (plannedColumns.isNotEmpty()) {
                    if ("latestNoiseFloorDbm" !in plannedColumns) {
                        db.execSQL("ALTER TABLE planned_nodes ADD COLUMN latestNoiseFloorDbm REAL")
                    }
                    if ("avgNoiseFloorDbm" !in plannedColumns) {
                        db.execSQL("ALTER TABLE planned_nodes ADD COLUMN avgNoiseFloorDbm REAL")
                    }
                    if ("lastLocalStatsTimestampMs" !in plannedColumns) {
                        db.execSQL(
                            "ALTER TABLE planned_nodes ADD COLUMN lastLocalStatsTimestampMs INTEGER NOT NULL DEFAULT 0"
                        )
                    }
                }

                val sampleColumns = HashSet<String>()
                db.query("PRAGMA table_info(telemetry_samples)").use { cursor ->
                    val nameIdx = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) {
                        if (nameIdx >= 0) {
                            sampleColumns += cursor.getString(nameIdx)
                        }
                    }
                }
                if (sampleColumns.isNotEmpty() && "noiseFloorDbm" !in sampleColumns) {
                    db.execSQL("ALTER TABLE telemetry_samples ADD COLUMN noiseFloorDbm REAL")
                }
            }
        }

        val MIGRATION_13_14: Migration = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val sampleColumns = HashSet<String>()
                db.query("PRAGMA table_info(telemetry_samples)").use { cursor ->
                    val nameIdx = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) {
                        if (nameIdx >= 0) sampleColumns += cursor.getString(nameIdx)
                    }
                }
                listOf(
                    "powerCh1Voltage",
                    "powerCh1CurrentMa",
                    "powerCh2Voltage",
                    "powerCh2CurrentMa",
                    "powerCh3Voltage",
                    "powerCh3CurrentMa"
                ).forEach { column ->
                    if (sampleColumns.isEmpty() || column !in sampleColumns) {
                        db.execSQL("ALTER TABLE telemetry_samples ADD COLUMN $column REAL")
                    }
                }
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS neighbor_link_samples (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        fromNodeNum INTEGER NOT NULL,
                        toNodeNum INTEGER NOT NULL,
                        snrDb REAL NOT NULL,
                        rssiDbm INTEGER,
                        timestampMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_neighbor_link_samples_fromNodeNum_toNodeNum_timestampMs ON neighbor_link_samples (fromNodeNum, toNodeNum, timestampMs)"
                )
            }
        }

        val MIGRATION_12_13: Migration = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val trackColumns = HashSet<String>()
                db.query("PRAGMA table_info(gps_track_points)").use { cursor ->
                    val nameIdx = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) {
                        if (nameIdx >= 0) {
                            trackColumns += cursor.getString(nameIdx)
                        }
                    }
                }
                if (trackColumns.isNotEmpty()) {
                    if ("fixTimestampSec" !in trackColumns) {
                        db.execSQL("ALTER TABLE gps_track_points ADD COLUMN fixTimestampSec INTEGER NOT NULL DEFAULT 0")
                    }
                    if ("receivedAtMs" !in trackColumns) {
                        db.execSQL("ALTER TABLE gps_track_points ADD COLUMN receivedAtMs INTEGER NOT NULL DEFAULT 0")
                    }
                    if ("sourceType" !in trackColumns) {
                        db.execSQL("ALTER TABLE gps_track_points ADD COLUMN sourceType TEXT NOT NULL DEFAULT 'NODE_RF'")
                    }
                    if ("accuracyMeters" !in trackColumns) {
                        db.execSQL("ALTER TABLE gps_track_points ADD COLUMN accuracyMeters REAL")
                    }
                    if ("satsInView" !in trackColumns) {
                        db.execSQL("ALTER TABLE gps_track_points ADD COLUMN satsInView INTEGER")
                    }
                    if ("pdop" !in trackColumns) {
                        db.execSQL("ALTER TABLE gps_track_points ADD COLUMN pdop INTEGER")
                    }
                    if ("precisionBits" !in trackColumns) {
                        db.execSQL("ALTER TABLE gps_track_points ADD COLUMN precisionBits INTEGER")
                    }
                    db.execSQL(
                        """
                        UPDATE gps_track_points
                        SET
                            fixTimestampSec = CASE
                                WHEN fixTimestampSec > 0 THEN fixTimestampSec
                                WHEN timestampMs > 10000000000 THEN (timestampMs / 1000)
                                ELSE timestampMs
                            END,
                            receivedAtMs = CASE
                                WHEN receivedAtMs > 0 THEN receivedAtMs
                                ELSE timestampMs
                            END
                        """.trimIndent()
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS index_gps_track_points_nodeNum_sourceType_fixTimestampSec_receivedAtMs ON gps_track_points (nodeNum, sourceType, fixTimestampSec, receivedAtMs)"
                    )
                }
            }
        }

        val ALL_MIGRATIONS: Array<Migration> by lazy {
            arrayOf(
                MIGRATION_1_2,
                MIGRATION_2_3,
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6,
                MIGRATION_6_7,
                MIGRATION_7_8,
                MIGRATION_8_9,
                MIGRATION_9_10,
                MIGRATION_10_11,
                MIGRATION_11_12,
                MIGRATION_12_13,
                MIGRATION_13_14,
                MIGRATION_14_15
            )
        }

        val MIGRATION_14_15: Migration = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS topology_link_observations (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        fromNodeNum INTEGER NOT NULL,
                        toNodeNum INTEGER NOT NULL,
                        snrDb REAL NOT NULL,
                        source TEXT NOT NULL,
                        observedAtMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_topology_link_observations_fromNodeNum_toNodeNum_observedAtMs ON topology_link_observations (fromNodeNum, toNodeNum, observedAtMs)"
                )
            }
        }

        @Volatile
        private var instance: RfPlannerDatabase? = null
        @Volatile
        private var instanceAppContext: Context? = null

        fun getInstance(context: Context): RfPlannerDatabase {
            val appCtx = context.applicationContext
            val current = instance
            if (current != null && instanceAppContext === appCtx) {
                return current
            }
            return synchronized(this) {
                val synced = instance
                if (synced != null && instanceAppContext === appCtx) {
                    synced
                } else {
                    if (synced != null && instanceAppContext !== appCtx) {
                        runCatching { synced.close() }
                    }
                    Room.databaseBuilder(
                        appCtx,
                        RfPlannerDatabase::class.java,
                        DATABASE_NAME
                    )
                        .addMigrations(*ALL_MIGRATIONS)
                        .build()
                        .also {
                            instance = it
                            instanceAppContext = appCtx
                        }
                }
            }
        }
    }
}
