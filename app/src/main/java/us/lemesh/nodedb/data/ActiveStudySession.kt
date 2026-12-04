package us.lemesh.nodedb.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import us.lemesh.nodedb.ui.NodeSiteConfigState
import us.lemesh.nodedb.ui.state.WorkspaceMode
import java.io.IOException

private val Context.activeStudySessionDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "lemesh_active_study_session_prefs"
)

data class ActiveStudySessionState(
    val txSiteConfig: NodeSiteConfigState? = null,
    val rxSiteConfig: NodeSiteConfigState? = null,
    val lastModifiedInTab: WorkspaceMode? = null,
    val updatedAtMs: Long = 0L
) {
    val hasAnyEndpoint: Boolean
        get() = txSiteConfig != null || rxSiteConfig != null

    val hasBothEndpoints: Boolean
        get() = txSiteConfig != null && rxSiteConfig != null

    val hasLockedEndpoint: Boolean
        get() = txSiteConfig?.isConfigLocked == true || rxSiteConfig?.isConfigLocked == true
}

/**
 * Process-wide shared TX / RX study session repository backed by DataStore Preferences.
 * Keeps full [NodeSiteConfigState] endpoint configs synchronized bidirectionally across
 * Viewshed, Bridge Finder, LiDAR, Node Inspector, and Node Directory.
 */
class ActiveStudySessionRepository(
    context: Context,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val dataStoreOverride: DataStore<Preferences>? = null
) {
    private val appContext = context.applicationContext
    private val dataStore: DataStore<Preferences>
        get() = dataStoreOverride ?: appContext.activeStudySessionDataStore

    private object PrefKeys {
        val TX_SITE_JSON = stringPreferencesKey("study_tx_site_json")
        val RX_SITE_JSON = stringPreferencesKey("study_rx_site_json")
        val LAST_MODIFIED_TAB = stringPreferencesKey("study_last_modified_tab")
        val UPDATED_AT_MS = longPreferencesKey("study_updated_at_ms")
    }

    private val _session = MutableStateFlow(ActiveStudySessionState())
    val session: StateFlow<ActiveStudySessionState> = _session.asStateFlow()

    val txSiteConfig: StateFlow<NodeSiteConfigState?> = _session
        .map { it.txSiteConfig }
        .stateIn(scope, SharingStarted.Eagerly, null)

    val rxSiteConfig: StateFlow<NodeSiteConfigState?> = _session
        .map { it.rxSiteConfig }
        .stateIn(scope, SharingStarted.Eagerly, null)

    val lastModifiedInTab: StateFlow<WorkspaceMode?> = _session
        .map { it.lastModifiedInTab }
        .stateIn(scope, SharingStarted.Eagerly, null)

    @Volatile
    private var hasLocalMutation: Boolean = false

    init {
        scope.launch {
            val loaded = readFromDataStore()
            if (!hasLocalMutation && loaded.hasAnyEndpoint) {
                _session.value = loaded
            }
        }
    }

    suspend fun reloadFromDiskForTest(): ActiveStudySessionState {
        val loaded = readFromDataStore()
        _session.value = loaded
        return loaded
    }

    suspend fun persistNow(state: ActiveStudySessionState = _session.value) {
        writeToDataStore(state)
    }

    fun updateSession(
        txSiteConfig: NodeSiteConfigState?,
        rxSiteConfig: NodeSiteConfigState?,
        sourceTab: WorkspaceMode?
    ) {
        val normalizedTx = txSiteConfig?.takeIf { it.hasValidCoordinates() }
        val normalizedRx = rxSiteConfig?.takeIf { it.hasValidCoordinates() }
        var changed = false
        var snapshot = _session.value
        _session.update { current ->
            val txUnchanged = configsEquivalent(current.txSiteConfig, normalizedTx)
            val rxUnchanged = configsEquivalent(current.rxSiteConfig, normalizedRx)
            if (txUnchanged && rxUnchanged) {
                current
            } else {
                changed = true
                hasLocalMutation = true
                snapshot = ActiveStudySessionState(
                    txSiteConfig = normalizedTx,
                    rxSiteConfig = normalizedRx,
                    lastModifiedInTab = sourceTab ?: current.lastModifiedInTab,
                    updatedAtMs = System.currentTimeMillis()
                )
                snapshot
            }
        }
        if (changed) {
            scope.launch { writeToDataStore(snapshot) }
        }
    }

    fun assignTx(
        txSiteConfig: NodeSiteConfigState?,
        sourceTab: WorkspaceMode?
    ) {
        updateSession(
            txSiteConfig = txSiteConfig,
            rxSiteConfig = _session.value.rxSiteConfig,
            sourceTab = sourceTab
        )
    }

    fun assignRx(
        rxSiteConfig: NodeSiteConfigState?,
        sourceTab: WorkspaceMode?
    ) {
        updateSession(
            txSiteConfig = _session.value.txSiteConfig,
            rxSiteConfig = rxSiteConfig,
            sourceTab = sourceTab
        )
    }

    fun swapEndpoints(sourceTab: WorkspaceMode? = null) {
        val current = _session.value
        if (!current.hasAnyEndpoint) return
        updateSession(
            txSiteConfig = current.rxSiteConfig,
            rxSiteConfig = current.txSiteConfig,
            sourceTab = sourceTab ?: current.lastModifiedInTab
        )
    }

    fun clearSession(sourceTab: WorkspaceMode? = null) {
        hasLocalMutation = true
        val current = _session.value
        val cleared = ActiveStudySessionState(
            txSiteConfig = null,
            rxSiteConfig = null,
            lastModifiedInTab = sourceTab,
            updatedAtMs = System.currentTimeMillis()
        )
        _session.value = cleared
        val toPersist = if (current.hasAnyEndpoint || current.lastModifiedInTab != null || sourceTab != null) {
            cleared
        } else {
            ActiveStudySessionState()
        }
        scope.launch { writeToDataStore(toPersist) }
    }

    fun updateFromNodeConfig(
        node: MeshNode,
        config: NodeSiteConfigState,
        sourceTab: WorkspaceMode? = WorkspaceMode.MESH
    ) {
        val current = _session.value
        val key = node.stableKey
        val txMatches = current.txSiteConfig?.sourceNodeKey == key
        val rxMatches = current.rxSiteConfig?.sourceNodeKey == key
        if (!txMatches && !rxMatches) return

        val nextTx = if (txMatches && current.txSiteConfig != null) {
            val base = current.txSiteConfig
            if (base.isConfigLocked && config.isConfigLocked) {
                base
            } else {
                config.copy(
                    latitude = base.latitude ?: node.latitude,
                    longitude = base.longitude ?: node.longitude,
                    siteLabel = base.siteLabel.ifBlank { node.displayLongName },
                    shortName = base.shortName.ifBlank { node.displayShortName },
                    sourceNodeKey = key,
                    sourceNodeNum = node.num ?: base.sourceNodeNum,
                    groundElevationMeters = base.groundElevationMeters ?: node.groundElevationMeters ?: node.altitude?.toDouble(),
                    rxSensitivityDbm = base.rxSensitivityDbm,
                    isFollowMeEnabled = base.isFollowMeEnabled
                )
            }
        } else {
            current.txSiteConfig
        }

        val nextRx = if (rxMatches && current.rxSiteConfig != null) {
            val base = current.rxSiteConfig
            if (base.isConfigLocked && config.isConfigLocked) {
                base
            } else {
                config.copy(
                    latitude = base.latitude ?: node.latitude,
                    longitude = base.longitude ?: node.longitude,
                    siteLabel = base.siteLabel.ifBlank { node.displayLongName },
                    shortName = base.shortName.ifBlank { node.displayShortName },
                    sourceNodeKey = key,
                    sourceNodeNum = node.num ?: base.sourceNodeNum,
                    groundElevationMeters = base.groundElevationMeters ?: node.groundElevationMeters ?: node.altitude?.toDouble(),
                    rxSensitivityDbm = base.rxSensitivityDbm,
                    isFollowMeEnabled = base.isFollowMeEnabled
                )
            }
        } else {
            current.rxSiteConfig
        }

        updateSession(
            txSiteConfig = nextTx,
            rxSiteConfig = nextRx,
            sourceTab = sourceTab
        )
    }

    fun syncNodeLockStatus(nodes: List<MeshNode>) {
        if (nodes.isEmpty()) return
        val current = _session.value
        val byKey = nodes.associateBy { it.stableKey }
        val nextTx = current.txSiteConfig?.let { tx ->
            val matched = tx.sourceNodeKey?.let { byKey[it] }
            if (matched != null && matched.isConfigLocked != tx.isConfigLocked) {
                tx.copy(isConfigLocked = matched.isConfigLocked)
            } else tx
        }
        val nextRx = current.rxSiteConfig?.let { rx ->
            val matched = rx.sourceNodeKey?.let { byKey[it] }
            if (matched != null && matched.isConfigLocked != rx.isConfigLocked) {
                rx.copy(isConfigLocked = matched.isConfigLocked)
            } else rx
        }
        if (!configsEquivalent(current.txSiteConfig, nextTx) ||
            !configsEquivalent(current.rxSiteConfig, nextRx)
        ) {
            updateSession(nextTx, nextRx, current.lastModifiedInTab)
        }
    }

    private suspend fun readFromDataStore(): ActiveStudySessionState {
        val prefs = dataStore.data
            .catch { ex ->
                if (ex is IOException) emit(emptyPreferences()) else throw ex
            }
            .first()
        val txConfig = prefs[PrefKeys.TX_SITE_JSON]?.let(::decodeSiteConfig)
        val rxConfig = prefs[PrefKeys.RX_SITE_JSON]?.let(::decodeSiteConfig)
        val tabName = prefs[PrefKeys.LAST_MODIFIED_TAB]
        val tab = tabName?.let { name -> WorkspaceMode.entries.firstOrNull { it.name == name } }
        val updatedAtMs = prefs[PrefKeys.UPDATED_AT_MS] ?: 0L
        return ActiveStudySessionState(
            txSiteConfig = txConfig,
            rxSiteConfig = rxConfig,
            lastModifiedInTab = tab,
            updatedAtMs = updatedAtMs
        )
    }

    private suspend fun writeToDataStore(state: ActiveStudySessionState) {
        dataStore.edit { prefs ->
            val txJson = state.txSiteConfig?.let(::encodeSiteConfig)
            if (txJson != null) prefs[PrefKeys.TX_SITE_JSON] = txJson else prefs.remove(PrefKeys.TX_SITE_JSON)

            val rxJson = state.rxSiteConfig?.let(::encodeSiteConfig)
            if (rxJson != null) prefs[PrefKeys.RX_SITE_JSON] = rxJson else prefs.remove(PrefKeys.RX_SITE_JSON)

            val tab = state.lastModifiedInTab?.name
            if (tab != null) prefs[PrefKeys.LAST_MODIFIED_TAB] = tab else prefs.remove(PrefKeys.LAST_MODIFIED_TAB)

            prefs[PrefKeys.UPDATED_AT_MS] = state.updatedAtMs
        }
    }

    companion object {
        fun configsEquivalent(a: NodeSiteConfigState?, b: NodeSiteConfigState?): Boolean {
            if (a == null && b == null) return true
            if (a == null || b == null) return false
            return a.sameStudyContent(b)
        }

        internal fun encodeSiteConfig(config: NodeSiteConfigState): String {
            return JSONObject().apply {
                put("hwModel", config.hwModel)
                put("mastHeightFeet", config.mastHeightFeet)
                put("txPowerDbm", config.txPowerDbm)
                put("antennaGainDbi", config.antennaGainDbi)
                put("cableLossDb", config.cableLossDb)
                put("hasScreen", config.hasScreen)
                put("hasGps", config.hasGps)
                put("avgCurrentDrawMa", config.avgCurrentDrawMa.toDouble())
                put("batteryCapacityMah", config.batteryCapacityMah)
                put("solarPanelWatts", config.solarPanelWatts.toDouble())
                put("batteryChemistry", config.batteryChemistry)
                put("batteryNominalVoltage", config.batteryNominalVoltage.toDouble())
                put("panelTiltDegrees", config.panelTiltDegrees)
                put("isConfigLocked", config.isConfigLocked)
                if (config.latitude != null) put("latitude", config.latitude)
                if (config.longitude != null) put("longitude", config.longitude)
                put("siteLabel", config.siteLabel)
                put("shortName", config.shortName)
                if (config.sourceNodeKey != null) put("sourceNodeKey", config.sourceNodeKey)
                if (config.sourceNodeNum != null) put("sourceNodeNum", config.sourceNodeNum)
                if (config.groundElevationMeters != null) put("groundElevationMeters", config.groundElevationMeters)
                put("rxSensitivityDbm", config.rxSensitivityDbm)
                put("isFollowMeEnabled", config.isFollowMeEnabled)
            }.toString()
        }

        internal fun decodeSiteConfig(raw: String): NodeSiteConfigState? {
            if (raw.isBlank()) return null
            return runCatching {
                val obj = JSONObject(raw)
                val lat = if (obj.has("latitude") && !obj.isNull("latitude")) obj.getDouble("latitude") else null
                val lon = if (obj.has("longitude") && !obj.isNull("longitude")) obj.getDouble("longitude") else null
                val groundElev = if (obj.has("groundElevationMeters") && !obj.isNull("groundElevationMeters")) {
                    obj.getDouble("groundElevationMeters")
                } else null
                val sourceNodeNum = if (obj.has("sourceNodeNum") && !obj.isNull("sourceNodeNum")) {
                    obj.getLong("sourceNodeNum")
                } else null
                val sourceNodeKey = if (obj.has("sourceNodeKey") && !obj.isNull("sourceNodeKey")) {
                    obj.getString("sourceNodeKey").takeIf { it.isNotBlank() }
                } else null

                val fallbackPreset = BoardPowerPreset.RAK4631
                NodeSiteConfigState(
                    hwModel = obj.optString("hwModel", fallbackPreset.hwModelId),
                    mastHeightFeet = obj.optDouble("mastHeightFeet", 30.0),
                    txPowerDbm = obj.optDouble("txPowerDbm", 22.0),
                    antennaGainDbi = obj.optDouble("antennaGainDbi", 3.0),
                    cableLossDb = obj.optDouble("cableLossDb", 0.5),
                    hasScreen = obj.optBoolean("hasScreen", false),
                    hasGps = obj.optBoolean("hasGps", false),
                    avgCurrentDrawMa = obj.optDouble("avgCurrentDrawMa", fallbackPreset.baseAvgDrawMa.toDouble()).toFloat(),
                    batteryCapacityMah = obj.optInt("batteryCapacityMah", fallbackPreset.defaultBatteryMah),
                    solarPanelWatts = obj.optDouble("solarPanelWatts", fallbackPreset.defaultSolarWatts.toDouble()).toFloat(),
                    batteryChemistry = obj.optString("batteryChemistry", fallbackPreset.defaultChemistry.id),
                    batteryNominalVoltage = obj.optDouble("batteryNominalVoltage", fallbackPreset.defaultNominalVoltage.toDouble()).toFloat(),
                    panelTiltDegrees = obj.optInt("panelTiltDegrees", SolarHardwareConfig.DEFAULT_SANDBOX.panelTiltDegrees),
                    isConfigLocked = obj.optBoolean("isConfigLocked", false),
                    latitude = lat,
                    longitude = lon,
                    siteLabel = obj.optString("siteLabel", ""),
                    shortName = obj.optString("shortName", ""),
                    sourceNodeKey = sourceNodeKey,
                    sourceNodeNum = sourceNodeNum,
                    groundElevationMeters = groundElev,
                    rxSensitivityDbm = obj.optDouble("rxSensitivityDbm", -130.0),
                    isFollowMeEnabled = obj.optBoolean("isFollowMeEnabled", false)
                ).takeIf { it.hasValidCoordinates() }
            }.getOrNull()
        }
    }
}
