package us.lemesh.nodedb.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import us.lemesh.nodedb.data.ActiveStudySessionRepository
import us.lemesh.nodedb.data.ActiveStudySessionState
import us.lemesh.nodedb.data.BridgeHopEvaluation
import us.lemesh.nodedb.data.ConnectedRadioRfProfile
import us.lemesh.nodedb.data.FadeMarginPreset
import us.lemesh.nodedb.data.HardwarePowerDefaults
import us.lemesh.nodedb.data.LAYER_TINT_PALETTE
import us.lemesh.nodedb.data.LayerRenderMode
import us.lemesh.nodedb.data.LosAnalyzer
import us.lemesh.nodedb.data.MeshAppRuntime
import us.lemesh.nodedb.data.MeshGeoUtils
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.OfflineDemPackManager
import us.lemesh.nodedb.data.OfflineTileMissingException
import us.lemesh.nodedb.data.RelayBridgeEngine
import us.lemesh.nodedb.data.RfEnvironmentStateHolder
import us.lemesh.nodedb.data.SavedViewshedLayer
import us.lemesh.nodedb.data.TerrariumDemRepository
import us.lemesh.nodedb.data.TerrariumTileGrid
import us.lemesh.nodedb.data.ViewshedEngine
import us.lemesh.nodedb.data.ViewshedFixAdvisor
import us.lemesh.nodedb.data.ViewshedFixPlan
import us.lemesh.nodedb.data.ViewshedLayerRepository
import us.lemesh.nodedb.data.ViewshedParams
import us.lemesh.nodedb.data.ViewshedPointStatus
import us.lemesh.nodedb.data.ViewshedResult
import us.lemesh.nodedb.data.createTintedLayerBitmap
import us.lemesh.nodedb.ui.state.MapViewportStateHolder
import us.lemesh.nodedb.ui.state.RfWorkspaceCoordinator
import us.lemesh.nodedb.ui.state.ViewshedRangePreset
import us.lemesh.nodedb.ui.state.WorkspaceMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import java.util.Locale

data class ViewshedRxLinkResult(
    val txLat: Double,
    val txLon: Double,
    val rxLat: Double,
    val rxLon: Double,
    val bearingDegrees: Double,
    val hop: BridgeHopEvaluation,
    val txGroundElevationMeters: Double,
    val rxGroundElevationMeters: Double,
    val fixPlan: ViewshedFixPlan
)

data class ViewshedUiState(
    val txLat: Double? = null,
    val txLon: Double? = null,
    val siteLabel: String = "Unset",
    val sourceNode: MeshNode? = null,
    val groundElevationMeters: Double? = null,
    val isGroundElevLoading: Boolean = false,
    val rxLat: Double? = null,
    val rxLon: Double? = null,
    val rxLabel: String = "Unset",
    val rxNode: MeshNode? = null,
    val rxGroundElevationMeters: Double? = null,
    val isRxElevLoading: Boolean = false,
    val placementMode: PinPlacementMode = PinPlacementMode.NONE,
    val antennaHeightMeters: Float = 10f,
    val rxAntennaHeightMeters: Float = 10f,
    val radiusKm: Int = 25,
    val frequencyText: String = LosAnalyzer.DEFAULT_LORA_US_FREQ_MHZ.toString(),
    val txPowerDbm: Float = 22f,
    val antennaGainDbi: Float = 3.0f,
    val sensitivityDbm: Float = -130f,
    val rxPowerDbm: Float = 22f,
    val rxAntennaGainDbi: Float = 3.0f,
    val rxSensitivityDbm: Float = -130f,
    val fadeMarginPreset: FadeMarginPreset = FadeMarginPreset.WINTER_CLEAR,
    val overlayOpacity: Float = 0.68f,
    val isCalculating: Boolean = false,
    val isRxLinkLoading: Boolean = false,
    val statusNote: String? = null,
    val errorMessage: String? = null,
    val isOfflineTileMissingError: Boolean = false,
    val currentResult: ViewshedResult? = null,
    val rxLinkResult: ViewshedRxLinkResult? = null,
    val pinnedSnapshot: ViewshedResult? = null,
    val isSnapshotPinned: Boolean = false,
    val showSnapshotOnMap: Boolean = false,
    val hasUserPositionedSite: Boolean = false,
    val hasUserPositionedRx: Boolean = false,
    val savedLayers: List<SavedViewshedLayer> = emptyList(),
    val isTopBarExpanded: Boolean = true,
    val txConfigLocked: Boolean = false,
    val rxConfigLocked: Boolean = false,
    val isTxFollowMeEnabled: Boolean = false,
    val isRxFollowMeEnabled: Boolean = false,
    val isRibbonPreviewEnabled: Boolean = false,
    val followMePassEventNonce: Long = 0L,
    val followMePassSummary: String? = null,
    val txSiteConfig: NodeSiteConfigState? = null,
    val rxSiteConfig: NodeSiteConfigState? = null,
    val isCoverageStale: Boolean = false
) {
    val hasTxSet: Boolean
        get() = txLat != null && txLon != null

    val hasRxSet: Boolean
        get() = rxLat != null && rxLon != null

    val areBothEndpointsSet: Boolean
        get() = hasTxSet && hasRxSet

    val directDistanceKm: Double?
        get() {
            val tLat = txLat ?: return null
            val tLon = txLon ?: return null
            val rLat = rxLat ?: return null
            val rLon = rxLon ?: return null
            return MeshGeoUtils.haversineKm(tLat, tLon, rLat, rLon)
        }

    val directBearingDeg: Double?
        get() {
            val tLat = txLat ?: return null
            val tLon = txLon ?: return null
            val rLat = rxLat ?: return null
            val rLon = rxLon ?: return null
            return MeshGeoUtils.bearingDegrees(tLat, tLon, rLat, rLon)
        }

    val hasAnyVisibleMapOverlay: Boolean
        get() = currentResult != null ||
            pinnedSnapshot != null ||
            rxLinkResult != null ||
            savedLayers.any { it.isEnabled }

    val hasAnyOverlayOrPins: Boolean
        get() = hasAnyVisibleMapOverlay || hasTxSet || hasRxSet
}

class ViewshedViewModel @JvmOverloads constructor(
    application: Application,
    val viewportHolder: MapViewportStateHolder = MapViewportStateHolder(),
    val coordinator: RfWorkspaceCoordinator = RfWorkspaceCoordinator(),
    val environmentHolder: RfEnvironmentStateHolder = RfEnvironmentStateHolder(),
    val studySessionRepository: ActiveStudySessionRepository =
        MeshAppRuntime.get(application).activeStudySessionRepository
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(ViewshedUiState())
    val uiState: StateFlow<ViewshedUiState> = _uiState.asStateFlow()

    private var groundSampleJob: Job? = null
    private var rxGroundSampleJob: Job? = null
    private var rxLinkJob: Job? = null
    private var calculateJob: Job? = null
    private var latestExistingNodes: List<MeshNode> = emptyList()
    private var lastFollowMeLat: Double? = null
    private var lastFollowMeLon: Double? = null
    private var lastFollowMeAppliedAtMs: Long = 0L
    private var hadBlockedFollowMeLink: Boolean = false
    private var lastAppliedRfProfile: ConnectedRadioRfProfile = environmentHolder.currentRfProfile

    init {
        OfflineDemPackManager.initialize(getApplication())
        val initialRf = environmentHolder.currentRfProfile
        _uiState.update { state ->
            state.copy(
                frequencyText = ConnectedRadioRfProfile.formatFrequencyMhz(initialRf.frequencyMhz),
                sensitivityDbm = initialRf.rxSensitivityDbm.toFloat().coerceIn(-140f, -100f),
                rxSensitivityDbm = initialRf.rxSensitivityDbm.toFloat().coerceIn(-140f, -100f)
            )
        }
        loadPersistedLayers()
        viewModelScope.launch {
            viewportHolder.state
                .map { it.overlayOpacity }
                .distinctUntilChanged()
                .collectLatest { opacity ->
                    _uiState.update { state ->
                        if (state.overlayOpacity == opacity) state else state.copy(overlayOpacity = opacity)
                    }
                }
        }
        viewModelScope.launch {
            environmentHolder.fadeMarginPreset.collectLatest { preset ->
                val prev = _uiState.value
                if (prev.fadeMarginPreset != preset) {
                    _uiState.update { it.copy(fadeMarginPreset = preset) }
                    refreshRxLinkCheck(debounceMs = 0L)
                    if (prev.currentResult != null && prev.hasTxSet && !prev.isCalculating) {
                        calculateCoverage(latestExistingNodes)
                    }
                }
            }
        }
        viewModelScope.launch {
            environmentHolder.connectedRadioRfProfile.collectLatest { rf ->
                    if (rf == lastAppliedRfProfile) return@collectLatest
                    lastAppliedRfProfile = rf
                    val nextFreqText = ConnectedRadioRfProfile.formatFrequencyMhz(rf.frequencyMhz)
                    val nextSens = rf.rxSensitivityDbm.toFloat().coerceIn(-140f, -100f)
                    val prev = _uiState.value
                    val changed = prev.frequencyText != nextFreqText ||
                        prev.sensitivityDbm != nextSens ||
                        prev.rxSensitivityDbm != nextSens
                    if (changed) {
                        _uiState.update { state ->
                            state.copy(
                                frequencyText = nextFreqText,
                                sensitivityDbm = nextSens,
                                rxSensitivityDbm = nextSens
                            )
                        }
                        refreshRxLinkCheck(debounceMs = 0L)
                        if (prev.currentResult != null && prev.hasTxSet && !prev.isCalculating) {
                            calculateCoverage(latestExistingNodes)
                        }
                    }
                }
        }
        viewModelScope.launch {
            studySessionRepository.session.collectLatest { session ->
                applyStudySession(session)
            }
        }
    }

    private fun buildTxSiteConfigFromState(
        state: ViewshedUiState,
        exactMastFeet: Double? = null
    ): NodeSiteConfigState? {
        val lat = state.txLat ?: return null
        val lon = state.txLon ?: return null
        val rf = environmentHolder.currentRfProfile
        val base = state.txSiteConfig
            ?: state.sourceNode?.let { NodeSiteConfigState.fromMeshNode(it, rf) }
            ?: NodeSiteConfigState(connectedRfProfile = rf)
        val node = state.sourceNode
        val resolvedShort = when {
            node != null -> node.displayShortName
            base.shortName.isNotBlank() && state.siteLabel != "TX Site" -> base.shortName
            state.siteLabel.isNotBlank() && state.siteLabel != "Unset" -> state.siteLabel.take(8)
            else -> "TX"
        }
        return base.copy(
            latitude = lat,
            longitude = lon,
            siteLabel = state.siteLabel.takeUnless { it == "Unset" } ?: "TX Site",
            shortName = resolvedShort,
            sourceNodeKey = node?.stableKey ?: base.sourceNodeKey,
            sourceNodeNum = node?.num ?: base.sourceNodeNum,
            groundElevationMeters = state.groundElevationMeters,
            mastHeightFeet = (exactMastFeet ?: (state.antennaHeightMeters / 0.3048)).coerceIn(0.0, 200.0),
            txPowerDbm = state.txPowerDbm.toDouble().coerceIn(
                HardwarePowerDefaults.MIN_TX_POWER_DBM.toDouble(),
                HardwarePowerDefaults.MAX_TX_POWER_DBM.toDouble()
            ),
            antennaGainDbi = state.antennaGainDbi.toDouble(),
            rxSensitivityDbm = state.sensitivityDbm.toDouble(),
            isConfigLocked = state.txConfigLocked,
            isFollowMeEnabled = state.isTxFollowMeEnabled,
            connectedRfProfile = rf
        )
    }

    private fun buildRxSiteConfigFromState(
        state: ViewshedUiState,
        exactMastFeet: Double? = null
    ): NodeSiteConfigState? {
        val lat = state.rxLat ?: return null
        val lon = state.rxLon ?: return null
        val rf = environmentHolder.currentRfProfile
        val base = state.rxSiteConfig
            ?: state.rxNode?.let { NodeSiteConfigState.fromMeshNode(it, rf) }
            ?: NodeSiteConfigState(connectedRfProfile = rf)
        val node = state.rxNode
        val resolvedShort = when {
            node != null -> node.displayShortName
            base.shortName.isNotBlank() && state.rxLabel != "RX Test Pin" -> base.shortName
            state.rxLabel.isNotBlank() && state.rxLabel != "Unset" -> state.rxLabel.take(8)
            else -> "RX"
        }
        return base.copy(
            latitude = lat,
            longitude = lon,
            siteLabel = state.rxLabel.takeUnless { it == "Unset" } ?: "RX Test Pin",
            shortName = resolvedShort,
            sourceNodeKey = node?.stableKey ?: base.sourceNodeKey,
            sourceNodeNum = node?.num ?: base.sourceNodeNum,
            groundElevationMeters = state.rxGroundElevationMeters,
            mastHeightFeet = (exactMastFeet ?: (state.rxAntennaHeightMeters / 0.3048)).coerceIn(0.0, 200.0),
            txPowerDbm = state.rxPowerDbm.toDouble().coerceIn(
                HardwarePowerDefaults.MIN_TX_POWER_DBM.toDouble(),
                HardwarePowerDefaults.MAX_TX_POWER_DBM.toDouble()
            ),
            antennaGainDbi = state.rxAntennaGainDbi.toDouble(),
            rxSensitivityDbm = state.rxSensitivityDbm.toDouble(),
            isConfigLocked = state.rxConfigLocked,
            isFollowMeEnabled = state.isRxFollowMeEnabled,
            connectedRfProfile = rf
        )
    }

    private fun publishStudySession(
        explicitTxConfig: NodeSiteConfigState? = null,
        explicitRxConfig: NodeSiteConfigState? = null
    ) {
        val snapshot = _uiState.value
        val nextTx = explicitTxConfig ?: buildTxSiteConfigFromState(snapshot)
        val nextRx = explicitRxConfig ?: buildRxSiteConfigFromState(snapshot)
        _uiState.update { state ->
            if (ActiveStudySessionRepository.configsEquivalent(state.txSiteConfig, nextTx) &&
                ActiveStudySessionRepository.configsEquivalent(state.rxSiteConfig, nextRx)
            ) {
                state
            } else {
                state.copy(txSiteConfig = nextTx, rxSiteConfig = nextRx)
            }
        }
        studySessionRepository.updateSession(
            txSiteConfig = nextTx,
            rxSiteConfig = nextRx,
            sourceTab = WorkspaceMode.VIEWSHED
        )
    }

    fun updateTxCableLossDb(cableLossDb: Float) {
        if (_uiState.value.txConfigLocked) return
        val state = _uiState.value
        val base = state.txSiteConfig ?: NodeSiteConfigState(
            mastHeightFeet = state.antennaHeightMeters / 0.3048,
            txPowerDbm = state.txPowerDbm.toDouble(),
            antennaGainDbi = state.antennaGainDbi.toDouble()
        )
        updateTxSiteConfig(base.copy(cableLossDb = cableLossDb.toDouble().coerceIn(0.0, 10.0)))
    }

    fun updateTxSiteConfig(config: NodeSiteConfigState) {
        val state = _uiState.value
        val norm = config.copy(
            latitude = state.txLat ?: config.latitude,
            longitude = state.txLon ?: config.longitude,
            siteLabel = state.siteLabel.takeUnless { it == "Unset" } ?: config.siteLabel,
            shortName = config.shortName.ifBlank { state.sourceNode?.displayShortName ?: "TX" },
            sourceNodeKey = state.sourceNode?.stableKey ?: config.sourceNodeKey,
            sourceNodeNum = state.sourceNode?.num ?: config.sourceNodeNum,
            groundElevationMeters = state.groundElevationMeters ?: config.groundElevationMeters
        )
        _uiState.update { cur ->
            val unlockedChange = !norm.isConfigLocked || cur.txConfigLocked != norm.isConfigLocked
            if (!unlockedChange) cur
            else cur.copy(
                antennaHeightMeters = norm.mastHeightMeters,
                txPowerDbm = norm.txPowerDbm.toFloat().coerceIn(
                    HardwarePowerDefaults.MIN_TX_POWER_DBM,
                    HardwarePowerDefaults.MAX_TX_POWER_DBM
                ),
                antennaGainDbi = norm.antennaGainDbi.toFloat().coerceIn(0f, 15f),
                sensitivityDbm = norm.rxSensitivityDbm.toFloat().coerceIn(-140f, -100f),
                txConfigLocked = norm.isConfigLocked,
                sourceNode = cur.sourceNode?.copy(isConfigLocked = norm.isConfigLocked),
                txSiteConfig = norm,
                isCoverageStale = cur.currentResult != null
            )
        }
        refreshRxLinkCheck(debounceMs = 150L)
        publishStudySession(explicitTxConfig = norm)
    }

    fun updateRxSiteConfig(config: NodeSiteConfigState) {
        val state = _uiState.value
        val norm = config.copy(
            latitude = state.rxLat ?: config.latitude,
            longitude = state.rxLon ?: config.longitude,
            siteLabel = state.rxLabel.takeUnless { it == "Unset" } ?: config.siteLabel,
            shortName = config.shortName.ifBlank { state.rxNode?.displayShortName ?: "RX" },
            sourceNodeKey = state.rxNode?.stableKey ?: config.sourceNodeKey,
            sourceNodeNum = state.rxNode?.num ?: config.sourceNodeNum,
            groundElevationMeters = state.rxGroundElevationMeters ?: config.groundElevationMeters
        )
        _uiState.update { cur ->
            val unlockedChange = !norm.isConfigLocked || cur.rxConfigLocked != norm.isConfigLocked
            if (!unlockedChange) cur
            else cur.copy(
                rxAntennaHeightMeters = norm.mastHeightMeters,
                rxPowerDbm = norm.txPowerDbm.toFloat().coerceIn(
                    HardwarePowerDefaults.MIN_TX_POWER_DBM,
                    HardwarePowerDefaults.MAX_TX_POWER_DBM
                ),
                rxAntennaGainDbi = norm.antennaGainDbi.toFloat().coerceIn(0f, 15f),
                rxSensitivityDbm = norm.rxSensitivityDbm.toFloat().coerceIn(-140f, -100f),
                rxConfigLocked = norm.isConfigLocked,
                rxNode = cur.rxNode?.copy(isConfigLocked = norm.isConfigLocked),
                rxSiteConfig = norm
            )
        }
        refreshRxLinkCheck(debounceMs = 150L)
        publishStudySession(explicitRxConfig = norm)
    }

    fun applyStudySession(session: ActiveStudySessionState) {
        val current = _uiState.value
        val curTx = current.txSiteConfig ?: buildTxSiteConfigFromState(current)
        val curRx = current.rxSiteConfig ?: buildRxSiteConfigFromState(current)
        if (ActiveStudySessionRepository.configsEquivalent(curTx, session.txSiteConfig) &&
            ActiveStudySessionRepository.configsEquivalent(curRx, session.rxSiteConfig)
        ) {
            return
        }

        val nextTx = session.txSiteConfig
        val nextRx = session.rxSiteConfig
        val txCoordOrNodeChanged = current.txLat != nextTx?.latitude ||
            current.txLon != nextTx?.longitude ||
            current.sourceNode?.stableKey != nextTx?.sourceNodeKey
        val rxCoordOrNodeChanged = current.rxLat != nextRx?.latitude ||
            current.rxLon != nextRx?.longitude ||
            current.rxNode?.stableKey != nextRx?.sourceNodeKey
        val txParamsChanged = !ActiveStudySessionRepository.configsEquivalent(curTx, nextTx)
        val coordsMoved = txCoordOrNodeChanged || rxCoordOrNodeChanged

        val matchedTxNode = nextTx?.sourceNodeKey?.let { key ->
            latestExistingNodes.firstOrNull { it.stableKey == key } ?: current.sourceNode?.takeIf { it.stableKey == key }
        }
        val matchedRxNode = nextRx?.sourceNodeKey?.let { key ->
            latestExistingNodes.firstOrNull { it.stableKey == key } ?: current.rxNode?.takeIf { it.stableKey == key }
        }

        val resolvedTxNode = matchedTxNode ?: if (nextTx?.sourceNodeKey != null) {
            current.sourceNode?.takeIf { it.stableKey == nextTx.sourceNodeKey }
        } else null
        val resolvedRxNode = matchedRxNode ?: if (nextRx?.sourceNodeKey != null) {
            current.rxNode?.takeIf { it.stableKey == nextRx.sourceNodeKey }
        } else null

        _uiState.update { state ->
            val hadViewshed = state.currentResult != null
            state.copy(
                txLat = nextTx?.latitude,
                txLon = nextTx?.longitude,
                siteLabel = nextTx?.siteLabel?.takeIf { it.isNotBlank() } ?: if (nextTx != null) "TX Site" else "Unset",
                sourceNode = resolvedTxNode?.copy(isConfigLocked = nextTx?.isConfigLocked == true)
                    ?: if (nextTx?.sourceNodeKey != null && nextTx.latitude != null && nextTx.longitude != null) {
                        MeshNode(
                            id = nextTx.sourceNodeKey,
                            num = nextTx.sourceNodeNum,
                            longName = nextTx.siteLabel.ifBlank { "TX Site" },
                            shortName = nextTx.shortName.ifBlank { "TX" },
                            latitude = nextTx.latitude,
                            longitude = nextTx.longitude,
                            altitude = nextTx.groundElevationMeters?.roundToInt(),
                            groundElevationMeters = nextTx.groundElevationMeters,
                            hwModel = nextTx.hwModel,
                            antennaHeightFeet = nextTx.mastHeightFeet,
                            txPowerDbm = nextTx.txPowerDbm,
                            antennaGainDbi = nextTx.antennaGainDbi,
                            cableLossDb = nextTx.cableLossDb,
                            isConfigLocked = nextTx.isConfigLocked
                        )
                    } else null,
                txConfigLocked = nextTx?.isConfigLocked == true,
                groundElevationMeters = nextTx?.groundElevationMeters
                    ?: if (txCoordOrNodeChanged) null else state.groundElevationMeters,
                antennaHeightMeters = nextTx?.mastHeightMeters ?: state.antennaHeightMeters,
                txPowerDbm = nextTx?.txPowerDbm?.toFloat()?.coerceIn(
                    HardwarePowerDefaults.MIN_TX_POWER_DBM,
                    HardwarePowerDefaults.MAX_TX_POWER_DBM
                ) ?: state.txPowerDbm,
                antennaGainDbi = nextTx?.antennaGainDbi?.toFloat() ?: state.antennaGainDbi,
                sensitivityDbm = nextTx?.rxSensitivityDbm?.toFloat()?.coerceIn(-140f, -100f) ?: state.sensitivityDbm,
                rxLat = nextRx?.latitude,
                rxLon = nextRx?.longitude,
                rxLabel = nextRx?.siteLabel?.takeIf { it.isNotBlank() } ?: if (nextRx != null) "RX Test Pin" else "Unset",
                rxNode = resolvedRxNode?.copy(isConfigLocked = nextRx?.isConfigLocked == true)
                    ?: if (nextRx?.sourceNodeKey != null && nextRx.latitude != null && nextRx.longitude != null) {
                        MeshNode(
                            id = nextRx.sourceNodeKey,
                            num = nextRx.sourceNodeNum,
                            longName = nextRx.siteLabel.ifBlank { "RX Site" },
                            shortName = nextRx.shortName.ifBlank { "RX" },
                            latitude = nextRx.latitude,
                            longitude = nextRx.longitude,
                            altitude = nextRx.groundElevationMeters?.roundToInt(),
                            groundElevationMeters = nextRx.groundElevationMeters,
                            hwModel = nextRx.hwModel,
                            antennaHeightFeet = nextRx.mastHeightFeet,
                            txPowerDbm = nextRx.txPowerDbm,
                            antennaGainDbi = nextRx.antennaGainDbi,
                            cableLossDb = nextRx.cableLossDb,
                            isConfigLocked = nextRx.isConfigLocked
                        )
                    } else null,
                rxConfigLocked = nextRx?.isConfigLocked == true,
                rxGroundElevationMeters = nextRx?.groundElevationMeters
                    ?: if (rxCoordOrNodeChanged) null else state.rxGroundElevationMeters,
                rxAntennaHeightMeters = nextRx?.mastHeightMeters ?: state.rxAntennaHeightMeters,
                rxPowerDbm = nextRx?.txPowerDbm?.toFloat()?.coerceIn(
                    HardwarePowerDefaults.MIN_TX_POWER_DBM,
                    HardwarePowerDefaults.MAX_TX_POWER_DBM
                ) ?: state.rxPowerDbm,
                rxAntennaGainDbi = nextRx?.antennaGainDbi?.toFloat() ?: state.rxAntennaGainDbi,
                rxSensitivityDbm = nextRx?.rxSensitivityDbm?.toFloat()?.coerceIn(-140f, -100f) ?: state.rxSensitivityDbm,
                isTxFollowMeEnabled = nextTx?.isFollowMeEnabled == true,
                isRxFollowMeEnabled = nextRx?.isFollowMeEnabled == true,
                currentResult = if (nextTx == null || txCoordOrNodeChanged) null else state.currentResult,
                isCoverageStale = when {
                    nextTx == null -> false
                    txCoordOrNodeChanged -> hadViewshed
                    txParamsChanged && hadViewshed && session.lastModifiedInTab != WorkspaceMode.VIEWSHED -> true
                    else -> state.isCoverageStale
                },
                rxLinkResult = if (nextTx == null || nextRx == null) null else state.rxLinkResult,
                hasUserPositionedSite = nextTx != null,
                hasUserPositionedRx = nextRx != null,
                txSiteConfig = nextTx,
                rxSiteConfig = nextRx
            )
        }

        if (txCoordOrNodeChanged && nextTx?.latitude != null && nextTx.longitude != null && nextTx.groundElevationMeters == null) {
            sampleGroundElevation(nextTx.latitude, nextTx.longitude)
        }
        if (rxCoordOrNodeChanged && nextRx?.latitude != null && nextRx.longitude != null && nextRx.groundElevationMeters == null) {
            sampleRxGroundElevation(nextRx.latitude, nextRx.longitude)
        }
        if (nextTx != null && nextRx != null && (coordsMoved || txParamsChanged)) {
            refreshRxLinkCheck(debounceMs = 0L)
        }
    }

    fun setFadeMarginPreset(preset: FadeMarginPreset) {
        environmentHolder.setFadeMarginPreset(preset)
    }

    private fun loadPersistedLayers() {
        viewModelScope.launch {
            val loaded = ViewshedLayerRepository.loadAllLayers(getApplication())
            _uiState.update { it.copy(savedLayers = loaded) }
        }
    }

    fun togglePlacementMode(mode: PinPlacementMode) {
        _uiState.update { state ->
            val next = if (mode == PinPlacementMode.NONE || state.placementMode == mode) {
                PinPlacementMode.NONE
            } else {
                mode
            }
            state.copy(placementMode = next)
        }
    }

    fun setPlacementModeExternal(mode: PinPlacementMode) {
        _uiState.update { state ->
            if (state.placementMode == mode) state else state.copy(placementMode = mode)
        }
    }

    fun disarmPlacementMode() {
        _uiState.update { it.copy(placementMode = PinPlacementMode.NONE) }
    }

    /**
     * Centralized map & pin tap handler that inspects [ViewshedUiState.placementMode] FIRST,
     * independent of the active workspace tab:
     * - [PinPlacementMode.PLACE_TX]: moves/sets TX to [tappedNode] or ([lat], [lon]), preserves RX untouched,
     *   immediately disarms to [PinPlacementMode.NONE], refreshes RX link check, and updates active viewshed preview.
     * - [PinPlacementMode.PLACE_RX]: moves/sets RX to [tappedNode] or ([lat], [lon]), preserves TX untouched,
     *   immediately disarms to [PinPlacementMode.NONE], and refreshes RX link check.
     * - [PinPlacementMode.NONE]: no-op, returns false so callers can run normal node inspection.
     */
    fun onMapOrNodeTapped(
        lat: Double,
        lon: Double,
        tappedNode: MeshNode? = null
    ): Boolean {
        val currentMode = _uiState.value.placementMode
        if (currentMode == PinPlacementMode.NONE) return false
        val validNode = tappedNode?.takeIf { it.hasValidGps }
        when (currentMode) {
            PinPlacementMode.PLACE_TX -> {
                if (validNode != null) {
                    selectExistingNode(validNode)
                } else {
                    setCustomSiteCoordinate(lat, lon)
                }
                if (_uiState.value.currentResult != null) {
                    calculateCoverage(latestExistingNodes)
                }
            }
            PinPlacementMode.PLACE_RX -> {
                if (validNode != null) {
                    selectRxNode(validNode)
                } else {
                    setRxCustomCoordinate(lat, lon)
                }
            }
            PinPlacementMode.NONE -> return false
        }
        disarmPlacementMode()
        return true
    }

    fun placePinFromMapTap(lat: Double, lon: Double) {
        onMapOrNodeTapped(lat = lat, lon = lon, tappedNode = null)
    }

    fun placePinFromNodeTap(node: MeshNode) {
        val lat = node.latitude ?: return
        val lon = node.longitude ?: return
        if (!node.hasValidGps) return
        onMapOrNodeTapped(lat = lat, lon = lon, tappedNode = node)
    }

    fun syncEndpointsFromBridge(bridgeState: BridgeUiState) {
        val current = _uiState.value
        val txCoordOrNodeChanged = current.txLat != bridgeState.txLat ||
            current.txLon != bridgeState.txLon ||
            current.sourceNode?.stableKey != bridgeState.txNode?.stableKey
        val rxCoordOrNodeChanged = current.rxLat != bridgeState.rxLat ||
            current.rxLon != bridgeState.rxLon ||
            current.rxNode?.stableKey != bridgeState.rxNode?.stableKey
        val txLockChanged = current.txConfigLocked != bridgeState.txConfigLocked
        val rxLockChanged = current.rxConfigLocked != bridgeState.rxConfigLocked
        val modeChanged = current.placementMode != bridgeState.placementMode
        val followMeChanged = current.isTxFollowMeEnabled != bridgeState.isTxFollowMeEnabled ||
            current.isRxFollowMeEnabled != bridgeState.isRxFollowMeEnabled ||
            current.isRibbonPreviewEnabled != bridgeState.isRibbonPreviewEnabled
        if (!txCoordOrNodeChanged && !rxCoordOrNodeChanged && !txLockChanged && !rxLockChanged && !modeChanged && !followMeChanged) return

        val coordsMoved = txCoordOrNodeChanged || rxCoordOrNodeChanged
        val nextTxLabel = if (bridgeState.txLat != null && bridgeState.txLon != null) {
            bridgeState.txLabel.takeUnless { it == "Unset" } ?: "TX Site"
        } else {
            "Unset"
        }
        val nextRxLabel = if (bridgeState.rxLat != null && bridgeState.rxLon != null) {
            bridgeState.rxLabel.takeUnless { it == "Unset" } ?: "RX Test Pin"
        } else {
            "Unset"
        }

        _uiState.update { state ->
            state.copy(
                txLat = bridgeState.txLat,
                txLon = bridgeState.txLon,
                siteLabel = nextTxLabel,
                sourceNode = bridgeState.txNode,
                txConfigLocked = bridgeState.txConfigLocked,
                groundElevationMeters = if (txCoordOrNodeChanged) bridgeState.txGroundElevationMeters else state.groundElevationMeters,
                antennaHeightMeters = if (txCoordOrNodeChanged) bridgeState.txAntennaHeightMeters else state.antennaHeightMeters,
                txPowerDbm = if (txCoordOrNodeChanged) bridgeState.txPowerDbm.coerceIn(
                    us.lemesh.nodedb.data.HardwarePowerDefaults.MIN_TX_POWER_DBM,
                    us.lemesh.nodedb.data.HardwarePowerDefaults.MAX_TX_POWER_DBM
                ) else state.txPowerDbm,
                antennaGainDbi = if (txCoordOrNodeChanged) bridgeState.txAntennaGainDbi else state.antennaGainDbi,
                sensitivityDbm = if (txCoordOrNodeChanged) bridgeState.txSensitivityDbm else state.sensitivityDbm,
                rxLat = bridgeState.rxLat,
                rxLon = bridgeState.rxLon,
                rxLabel = nextRxLabel,
                rxNode = bridgeState.rxNode,
                rxConfigLocked = bridgeState.rxConfigLocked,
                rxGroundElevationMeters = if (rxCoordOrNodeChanged) bridgeState.rxGroundElevationMeters else state.rxGroundElevationMeters,
                rxAntennaHeightMeters = if (rxCoordOrNodeChanged) bridgeState.rxAntennaHeightMeters else state.rxAntennaHeightMeters,
                rxPowerDbm = if (rxCoordOrNodeChanged) bridgeState.rxPowerDbm.coerceIn(
                    us.lemesh.nodedb.data.HardwarePowerDefaults.MIN_TX_POWER_DBM,
                    us.lemesh.nodedb.data.HardwarePowerDefaults.MAX_TX_POWER_DBM
                ) else state.rxPowerDbm,
                rxAntennaGainDbi = if (rxCoordOrNodeChanged) bridgeState.rxAntennaGainDbi else state.rxAntennaGainDbi,
                rxSensitivityDbm = if (rxCoordOrNodeChanged) bridgeState.rxSensitivityDbm else state.rxSensitivityDbm,
                isTxFollowMeEnabled = bridgeState.isTxFollowMeEnabled,
                isRxFollowMeEnabled = bridgeState.isRxFollowMeEnabled,
                isRibbonPreviewEnabled = bridgeState.isRibbonPreviewEnabled,
                placementMode = bridgeState.placementMode,
                currentResult = if (txCoordOrNodeChanged) null else state.currentResult,
                hasUserPositionedSite = bridgeState.txLat != null && bridgeState.txLon != null,
                hasUserPositionedRx = bridgeState.rxLat != null && bridgeState.rxLon != null
            )
        }
        if (txCoordOrNodeChanged) {
            val tLat = bridgeState.txLat
            val tLon = bridgeState.txLon
            if (tLat != null && tLon != null && bridgeState.txGroundElevationMeters == null) {
                sampleGroundElevation(tLat, tLon)
            }
        }
        if (rxCoordOrNodeChanged) {
            val rLat = bridgeState.rxLat
            val rLon = bridgeState.rxLon
            if (rLat != null && rLon != null && bridgeState.rxGroundElevationMeters == null) {
                sampleRxGroundElevation(rLat, rLon)
            }
        }
        if (coordsMoved) {
            refreshRxLinkCheck(debounceMs = 0L)
        }
    }

    fun setTxConfigLocked(locked: Boolean) {
        _uiState.update { state ->
            val nextTxFollowMe = if (locked) false else state.isTxFollowMeEnabled
            state.copy(
                txConfigLocked = locked,
                isTxFollowMeEnabled = nextTxFollowMe,
                isRibbonPreviewEnabled = if (nextTxFollowMe || state.isRxFollowMeEnabled) state.isRibbonPreviewEnabled else false,
                sourceNode = state.sourceNode?.copy(isConfigLocked = locked),
                txSiteConfig = state.txSiteConfig?.copy(isConfigLocked = locked, isFollowMeEnabled = nextTxFollowMe)
            )
        }
        publishStudySession()
    }

    fun setRxConfigLocked(locked: Boolean) {
        _uiState.update { state ->
            val nextRxFollowMe = if (locked) false else state.isRxFollowMeEnabled
            state.copy(
                rxConfigLocked = locked,
                isRxFollowMeEnabled = nextRxFollowMe,
                isRibbonPreviewEnabled = if (state.isTxFollowMeEnabled || nextRxFollowMe) state.isRibbonPreviewEnabled else false,
                rxNode = state.rxNode?.copy(isConfigLocked = locked),
                rxSiteConfig = state.rxSiteConfig?.copy(isConfigLocked = locked, isFollowMeEnabled = nextRxFollowMe)
            )
        }
        publishStudySession()
    }

    fun toggleTxFollowMe() {
        _uiState.update { state ->
            if (state.txConfigLocked) {
                state.copy(
                    isTxFollowMeEnabled = false,
                    isRibbonPreviewEnabled = if (state.isRxFollowMeEnabled) state.isRibbonPreviewEnabled else false
                )
            } else {
                val next = !state.isTxFollowMeEnabled
                if (!next && !state.isRxFollowMeEnabled) {
                    hadBlockedFollowMeLink = false
                }
                lastFollowMeAppliedAtMs = 0L
                state.copy(
                    isTxFollowMeEnabled = next,
                    isRibbonPreviewEnabled = if (next || state.isRxFollowMeEnabled) state.isRibbonPreviewEnabled else false,
                    txSiteConfig = state.txSiteConfig?.copy(isFollowMeEnabled = next)
                )
            }
        }
        publishStudySession()
    }

    fun toggleRxFollowMe() {
        _uiState.update { state ->
            if (state.rxConfigLocked) {
                state.copy(
                    isRxFollowMeEnabled = false,
                    isRibbonPreviewEnabled = if (state.isTxFollowMeEnabled) state.isRibbonPreviewEnabled else false
                )
            } else {
                val next = !state.isRxFollowMeEnabled
                if (!next && !state.isTxFollowMeEnabled) {
                    hadBlockedFollowMeLink = false
                }
                lastFollowMeAppliedAtMs = 0L
                state.copy(
                    isRxFollowMeEnabled = next,
                    isRibbonPreviewEnabled = if (state.isTxFollowMeEnabled || next) state.isRibbonPreviewEnabled else false,
                    rxSiteConfig = state.rxSiteConfig?.copy(isFollowMeEnabled = next)
                )
            }
        }
        publishStudySession()
    }

    fun toggleRibbonPreview() {
        _uiState.update { state ->
            val anyFollow = (state.isTxFollowMeEnabled && !state.txConfigLocked) ||
                (state.isRxFollowMeEnabled && !state.rxConfigLocked)
            state.copy(
                isRibbonPreviewEnabled = if (anyFollow) !state.isRibbonPreviewEnabled else false
            )
        }
    }

    fun onLiveConnectedPositionUpdated(
        lat: Double,
        lon: Double,
        altitudeMeters: Double?,
        nowMs: Long = System.currentTimeMillis(),
        forceImmediate: Boolean = false
    ): Boolean {
        if (!lat.isFinite() || !lon.isFinite()) return false
        val state = _uiState.value
        val followTx = state.isTxFollowMeEnabled && !state.txConfigLocked
        val followRx = state.isRxFollowMeEnabled && !state.rxConfigLocked
        if (!followTx && !followRx) return false

        val prevLat = lastFollowMeLat
        val prevLon = lastFollowMeLon
        val shouldApply = if (forceImmediate || prevLat == null || prevLon == null || lastFollowMeAppliedAtMs == 0L) {
            true
        } else {
            val movedMeters = MeshGeoUtils.haversineKm(prevLat, prevLon, lat, lon) * 1000.0
            val elapsedMs = nowMs - lastFollowMeAppliedAtMs
            movedMeters >= FOLLOW_ME_MIN_DISTANCE_METERS || elapsedMs >= FOLLOW_ME_MIN_INTERVAL_MS
        }
        if (!shouldApply) return false

        lastFollowMeLat = lat
        lastFollowMeLon = lon
        lastFollowMeAppliedAtMs = nowMs

        _uiState.update { cur ->
            var next = cur
            if (followTx && !cur.txConfigLocked) {
                next = next.copy(
                    txLat = lat,
                    txLon = lon,
                    siteLabel = "MY (GPS Link)",
                    sourceNode = null,
                    groundElevationMeters = altitudeMeters ?: cur.groundElevationMeters,
                    hasUserPositionedSite = true,
                    currentResult = null
                )
            }
            if (followRx && !cur.rxConfigLocked) {
                next = next.copy(
                    rxLat = lat,
                    rxLon = lon,
                    rxLabel = "MY (GPS Link)",
                    rxNode = null,
                    rxGroundElevationMeters = altitudeMeters ?: cur.rxGroundElevationMeters,
                    hasUserPositionedRx = true
                )
            }
            next
        }
        refreshRxLinkCheck(debounceMs = 0L)
        publishStudySession()
        return true
    }

    fun syncNodeLocksFromInventory(allNodes: List<MeshNode>) {
        val byKey = allNodes.associateBy { it.stableKey }
        _uiState.update { state ->
            val updatedTxNode = state.sourceNode?.let { byKey[it.stableKey] ?: it }
            val updatedRxNode = state.rxNode?.let { byKey[it.stableKey] ?: it }
            val nextTxLock = if (updatedTxNode != null) updatedTxNode.isConfigLocked else state.txConfigLocked
            val nextRxLock = if (updatedRxNode != null) updatedRxNode.isConfigLocked else state.rxConfigLocked
            val nextTxFollowMe = if (nextTxLock) false else state.isTxFollowMeEnabled
            val nextRxFollowMe = if (nextRxLock) false else state.isRxFollowMeEnabled
            if (updatedTxNode == state.sourceNode &&
                updatedRxNode == state.rxNode &&
                nextTxLock == state.txConfigLocked &&
                nextRxLock == state.rxConfigLocked &&
                nextTxFollowMe == state.isTxFollowMeEnabled &&
                nextRxFollowMe == state.isRxFollowMeEnabled
            ) {
                state
            } else {
                state.copy(
                    sourceNode = updatedTxNode,
                    rxNode = updatedRxNode,
                    txConfigLocked = nextTxLock,
                    rxConfigLocked = nextRxLock,
                    isTxFollowMeEnabled = nextTxFollowMe,
                    isRxFollowMeEnabled = nextRxFollowMe
                )
            }
        }
    }

    fun selectExistingNode(node: MeshNode) {
        if (!node.hasValidGps) return
        val preset = RfWorkspaceCoordinator.deriveNodeRfPreset(node)
        val siteConfig = NodeSiteConfigState.fromMeshNode(node, environmentHolder.currentRfProfile)
        _uiState.update {
            it.copy(
                antennaHeightMeters = preset.mastHeightMeters,
                txPowerDbm = preset.txPowerDbm,
                antennaGainDbi = preset.antennaGainDbi,
                sensitivityDbm = preset.sensitivityDbm,
                txSiteConfig = siteConfig
            )
        }
        setProposedSite(
            lat = node.latitude!!,
            lon = node.longitude!!,
            label = "${node.displayLongName} (${node.displayShortName})",
            sourceNode = node,
            markUserPositioned = true
        )
    }

    fun selectRxNode(node: MeshNode) {
        if (!node.hasValidGps) return
        val preset = RfWorkspaceCoordinator.deriveNodeRfPreset(node)
        val siteConfig = NodeSiteConfigState.fromMeshNode(node, environmentHolder.currentRfProfile)
        _uiState.update {
            it.copy(
                rxAntennaHeightMeters = preset.mastHeightMeters,
                rxPowerDbm = preset.txPowerDbm,
                rxAntennaGainDbi = preset.antennaGainDbi,
                rxSensitivityDbm = preset.sensitivityDbm,
                rxSiteConfig = siteConfig
            )
        }
        setRxSite(
            lat = node.latitude!!,
            lon = node.longitude!!,
            label = "${node.displayShortName} (${node.displayLongName})",
            rxNode = node,
            markUserPositioned = true
        )
    }

    fun inspectObstructedNodeForFix(node: MeshNode) {
        if (!node.hasValidGps) return
        selectRxNode(node)
    }

    fun setCustomSiteCoordinate(lat: Double, lon: Double) {
        _uiState.update { cur ->
            cur.copy(
                txSiteConfig = cur.txSiteConfig?.copy(
                    latitude = lat,
                    longitude = lon,
                    siteLabel = "TX Site",
                    shortName = "TX",
                    sourceNodeKey = null,
                    sourceNodeNum = null,
                    groundElevationMeters = null,
                    isConfigLocked = false
                )
            )
        }
        setProposedSite(
            lat = lat,
            lon = lon,
            label = "TX Site",
            sourceNode = null,
            markUserPositioned = true
        )
    }

    fun setRxCustomCoordinate(lat: Double, lon: Double) {
        _uiState.update { cur ->
            cur.copy(
                rxSiteConfig = cur.rxSiteConfig?.copy(
                    latitude = lat,
                    longitude = lon,
                    siteLabel = "RX Test Pin",
                    shortName = "RX",
                    sourceNodeKey = null,
                    sourceNodeNum = null,
                    groundElevationMeters = null,
                    isConfigLocked = false
                )
            )
        }
        setRxSite(
            lat = lat,
            lon = lon,
            label = "RX Test Pin",
            rxNode = null,
            markUserPositioned = true
        )
    }

    fun onTxDragEnd(lat: Double, lon: Double) {
        if (_uiState.value.txConfigLocked) return
        setCustomSiteCoordinate(lat, lon)
    }

    fun onRxDragEnd(lat: Double, lon: Double) {
        if (_uiState.value.rxConfigLocked) return
        setRxCustomCoordinate(lat, lon)
    }

    fun swapTxAndRx() {
        val s = _uiState.value
        if (!s.hasTxSet && !s.hasRxSet) return
        val hadActiveCoverage = s.currentResult != null
        val swappedTxPresent = s.hasRxSet
        val swappedRxPresent = s.hasTxSet
        _uiState.update {
            it.copy(
                txLat = s.rxLat,
                txLon = s.rxLon,
                siteLabel = if (swappedTxPresent) s.rxLabel else "Unset",
                sourceNode = s.rxNode,
                groundElevationMeters = s.rxGroundElevationMeters,
                antennaHeightMeters = s.rxAntennaHeightMeters,
                txPowerDbm = s.rxPowerDbm,
                antennaGainDbi = s.rxAntennaGainDbi,
                sensitivityDbm = s.rxSensitivityDbm,
                txConfigLocked = if (swappedTxPresent) s.rxConfigLocked else false,
                rxLat = s.txLat,
                rxLon = s.txLon,
                rxLabel = if (swappedRxPresent) s.siteLabel else "Unset",
                rxNode = s.sourceNode,
                rxGroundElevationMeters = s.groundElevationMeters,
                rxAntennaHeightMeters = s.antennaHeightMeters,
                rxPowerDbm = s.txPowerDbm,
                rxAntennaGainDbi = s.antennaGainDbi,
                rxSensitivityDbm = s.sensitivityDbm,
                rxConfigLocked = if (swappedRxPresent) s.txConfigLocked else false,
                isTxFollowMeEnabled = if (swappedTxPresent) s.isRxFollowMeEnabled else false,
                isRxFollowMeEnabled = if (swappedRxPresent) s.isTxFollowMeEnabled else false,
                placementMode = PinPlacementMode.NONE,
                currentResult = if (swappedTxPresent) it.currentResult else null,
                hasUserPositionedSite = swappedTxPresent,
                hasUserPositionedRx = swappedRxPresent,
                errorMessage = null,
                txSiteConfig = s.rxSiteConfig,
                rxSiteConfig = s.txSiteConfig
            )
        }
        publishStudySession()
        refreshRxLinkCheck(debounceMs = 0L)
        if (hadActiveCoverage && swappedTxPresent) {
            calculateCoverage(latestExistingNodes)
        }
    }

    private fun setProposedSite(
        lat: Double,
        lon: Double,
        label: String,
        sourceNode: MeshNode?,
        markUserPositioned: Boolean
    ) {
        _uiState.update {
            it.copy(
                txLat = lat,
                txLon = lon,
                siteLabel = label,
                sourceNode = sourceNode,
                txConfigLocked = sourceNode?.isConfigLocked == true,
                isTxFollowMeEnabled = false,
                isRibbonPreviewEnabled = if (it.isRxFollowMeEnabled) it.isRibbonPreviewEnabled else false,
                groundElevationMeters = null,
                placementMode = PinPlacementMode.NONE,
                errorMessage = null,
                isOfflineTileMissingError = false,
                hasUserPositionedSite = it.hasUserPositionedSite || markUserPositioned
            )
        }
        publishStudySession()
        sampleGroundElevation(lat, lon)
        refreshRxLinkCheck(debounceMs = 0L)
    }

    private fun setRxSite(
        lat: Double,
        lon: Double,
        label: String,
        rxNode: MeshNode?,
        markUserPositioned: Boolean
    ) {
        _uiState.update {
            it.copy(
                rxLat = lat,
                rxLon = lon,
                rxLabel = label,
                rxNode = rxNode,
                rxConfigLocked = rxNode?.isConfigLocked == true,
                isRxFollowMeEnabled = false,
                isRibbonPreviewEnabled = if (it.isTxFollowMeEnabled) it.isRibbonPreviewEnabled else false,
                rxGroundElevationMeters = null,
                placementMode = PinPlacementMode.NONE,
                errorMessage = null,
                isOfflineTileMissingError = false,
                hasUserPositionedRx = it.hasUserPositionedRx || markUserPositioned
            )
        }
        publishStudySession()
        sampleRxGroundElevation(lat, lon)
        refreshRxLinkCheck(debounceMs = 0L)
    }

    private fun sampleGroundElevation(lat: Double, lon: Double) {
        groundSampleJob?.cancel()
        val job = viewModelScope.launch {
            try {
                _uiState.update { it.copy(isGroundElevLoading = true) }
                val result = TerrariumDemRepository.samplePointElevation(
                    context = getApplication(),
                    lat = lat,
                    lon = lon,
                    zoom = 12
                )
                result.onSuccess { elev ->
                    _uiState.update {
                        it.copy(
                            groundElevationMeters = elev,
                            isGroundElevLoading = false
                        )
                    }
                }.onFailure {
                    _uiState.update { it.copy(isGroundElevLoading = false) }
                }
            } catch (ce: CancellationException) {
                _uiState.update { it.copy(isGroundElevLoading = false) }
                throw ce
            }
        }
        groundSampleJob = job
        coordinator.registerJob(JOB_TX_ELEV, job)
    }

    private fun sampleRxGroundElevation(lat: Double, lon: Double) {
        rxGroundSampleJob?.cancel()
        val job = viewModelScope.launch {
            try {
                _uiState.update { it.copy(isRxElevLoading = true) }
                val result = TerrariumDemRepository.samplePointElevation(
                    context = getApplication(),
                    lat = lat,
                    lon = lon,
                    zoom = 12
                )
                result.onSuccess { elev ->
                    _uiState.update {
                        it.copy(
                            rxGroundElevationMeters = elev,
                            isRxElevLoading = false
                        )
                    }
                }.onFailure {
                    _uiState.update { it.copy(isRxElevLoading = false) }
                }
            } catch (ce: CancellationException) {
                _uiState.update { it.copy(isRxElevLoading = false) }
                throw ce
            }
        }
        rxGroundSampleJob = job
        coordinator.registerJob(JOB_RX_ELEV, job)
    }

    fun updateAntennaHeight(heightM: Float) {
        if (_uiState.value.txConfigLocked) return
        val clamped = heightM.coerceIn(1f, 60f)
        _uiState.update { it.copy(antennaHeightMeters = clamped) }
        publishStudySession()
        refreshRxLinkCheck(debounceMs = 150L)
    }

    fun updateRxAntennaHeight(heightM: Float) {
        if (_uiState.value.rxConfigLocked) return
        val clamped = heightM.coerceIn(1f, 60f)
        _uiState.update { it.copy(rxAntennaHeightMeters = clamped) }
        publishStudySession()
        refreshRxLinkCheck(debounceMs = 150L)
    }

    fun applyMastFix(targetTxMeters: Float, targetRxMeters: Float) {
        val current = _uiState.value
        if (current.txConfigLocked && current.rxConfigLocked) return
        val clampedTx = if (current.txConfigLocked) {
            current.antennaHeightMeters
        } else {
            targetTxMeters.coerceIn(
                ViewshedFixAdvisor.MIN_MAST_HEIGHT_METERS.toFloat(),
                ViewshedFixAdvisor.MAX_MAST_HEIGHT_METERS.toFloat()
            )
        }
        val clampedRx = if (current.rxConfigLocked) {
            current.rxAntennaHeightMeters
        } else {
            targetRxMeters.coerceIn(
                ViewshedFixAdvisor.MIN_MAST_HEIGHT_METERS.toFloat(),
                ViewshedFixAdvisor.MAX_MAST_HEIGHT_METERS.toFloat()
            )
        }
        val hadActiveViewshed = current.currentResult != null && current.hasTxSet
        _uiState.update {
            it.copy(
                antennaHeightMeters = clampedTx,
                rxAntennaHeightMeters = clampedRx,
                errorMessage = null
            )
        }
        publishStudySession()
        refreshRxLinkCheck(debounceMs = 0L)
        if (hadActiveViewshed) {
            calculateCoverage(latestExistingNodes)
        }
    }

    fun updateRadiusKm(radiusKm: Int) {
        val clamped = radiusKm.coerceIn(1, ViewshedEngine.MAX_SUPPORTED_RADIUS_KM)
        val previous = _uiState.value
        if (previous.radiusKm == clamped) return
        _uiState.update { it.copy(radiusKm = clamped) }
        if (previous.currentResult != null && previous.hasTxSet) {
            calculateCoverage(latestExistingNodes)
        }
    }

    fun updateFrequencyText(text: String) {
        _uiState.update { it.copy(frequencyText = text) }
        refreshRxLinkCheck(debounceMs = 200L)
    }

    fun updateTxPowerDbm(powerDbm: Float) {
        if (_uiState.value.txConfigLocked) return
        _uiState.update {
            it.copy(
                txPowerDbm = powerDbm.coerceIn(
                    us.lemesh.nodedb.data.HardwarePowerDefaults.MIN_TX_POWER_DBM,
                    us.lemesh.nodedb.data.HardwarePowerDefaults.MAX_TX_POWER_DBM
                )
            )
        }
        publishStudySession()
        refreshRxLinkCheck(debounceMs = 150L)
    }

    fun updateAntennaGainDbi(gainDbi: Float) {
        if (_uiState.value.txConfigLocked) return
        _uiState.update { it.copy(antennaGainDbi = gainDbi) }
        publishStudySession()
        refreshRxLinkCheck(debounceMs = 150L)
    }

    fun updateSensitivityDbm(sensitivityDbm: Float) {
        if (_uiState.value.txConfigLocked) return
        _uiState.update { it.copy(sensitivityDbm = sensitivityDbm) }
        publishStudySession()
        refreshRxLinkCheck(debounceMs = 150L)
    }

    fun updateRxPowerDbm(powerDbm: Float) {
        if (_uiState.value.rxConfigLocked) return
        _uiState.update {
            it.copy(
                rxPowerDbm = powerDbm.coerceIn(
                    us.lemesh.nodedb.data.HardwarePowerDefaults.MIN_TX_POWER_DBM,
                    us.lemesh.nodedb.data.HardwarePowerDefaults.MAX_TX_POWER_DBM
                )
            )
        }
        publishStudySession()
        refreshRxLinkCheck(debounceMs = 150L)
    }

    fun updateRxAntennaGainDbi(gainDbi: Float) {
        if (_uiState.value.rxConfigLocked) return
        _uiState.update { it.copy(rxAntennaGainDbi = gainDbi.coerceIn(0f, 15f)) }
        publishStudySession()
        refreshRxLinkCheck(debounceMs = 150L)
    }

    fun updateRxSensitivityDbm(sensitivityDbm: Float) {
        if (_uiState.value.rxConfigLocked) return
        _uiState.update { it.copy(rxSensitivityDbm = sensitivityDbm.coerceIn(-140f, -100f)) }
        publishStudySession()
        refreshRxLinkCheck(debounceMs = 150L)
    }

    fun updateOverlayOpacity(opacity: Float) {
        val clamped = opacity.coerceIn(0.05f, 1.0f)
        viewportHolder.updateOverlayOpacity(clamped)
        _uiState.update { it.copy(overlayOpacity = clamped) }
    }

    fun togglePinSnapshot() {
        _uiState.update { state ->
            if (!state.isSnapshotPinned) {
                val active = state.currentResult ?: return@update state
                state.copy(
                    isSnapshotPinned = true,
                    pinnedSnapshot = active
                )
            } else {
                state.copy(
                    isSnapshotPinned = false,
                    pinnedSnapshot = null,
                    showSnapshotOnMap = false
                )
            }
        }
    }

    fun toggleShowSnapshotOnMap() {
        _uiState.update { state ->
            if (state.pinnedSnapshot == null) state
            else state.copy(showSnapshotOnMap = !state.showSnapshotOnMap)
        }
    }

    private fun refreshRxLinkCheck(debounceMs: Long) {
        rxLinkJob?.cancel()
        val snapshot = _uiState.value
        val tLat = snapshot.txLat
        val tLon = snapshot.txLon
        val rLat = snapshot.rxLat
        val rLon = snapshot.rxLon
        if (tLat == null || tLon == null || rLat == null || rLon == null) {
            _uiState.update { it.copy(rxLinkResult = null, isRxLinkLoading = false) }
            return
        }

        val job = viewModelScope.launch {
            try {
                if (debounceMs > 0L) delay(debounceMs)
                val state = _uiState.value
                val curTLat = state.txLat ?: return@launch
                val curTLon = state.txLon ?: return@launch
                val curRLat = state.rxLat ?: return@launch
                val curRLon = state.rxLon ?: return@launch

                _uiState.update { it.copy(isRxLinkLoading = true) }

                val north = max(curTLat, curRLat) + 0.01
                val south = min(curTLat, curRLat) - 0.01
                val west = min(curTLon, curRLon) - 0.01
                val east = max(curTLon, curRLon) + 0.01
                val zoom = TerrariumDemRepository.recommendedZoomForBounds(
                    northLat = north,
                    southLat = south,
                    westLon = west,
                    eastLon = east,
                    preferredRadiusKm = state.radiusKm
                )

                val gridResult = TerrariumDemRepository.loadTileGridForBounds(
                    context = getApplication(),
                    northLat = north,
                    southLat = south,
                    westLon = west,
                    eastLon = east,
                    zoom = zoom
                )

                gridResult.onSuccess { grid ->
                    OfflineDemPackManager.refreshCacheStats(getApplication())
                    val link = withContext(Dispatchers.Default) {
                        evaluateRxLinkOnGrid(state, grid)
                    }
                    _uiState.update { cur ->
                        var nextNonce = cur.followMePassEventNonce
                        var nextSummary = cur.followMePassSummary
                        val hop = link?.hop
                        if (hop != null && (cur.isTxFollowMeEnabled || cur.isRxFollowMeEnabled)) {
                            val isClearPass = hop.status == ViewshedPointStatus.CLEAR && hop.isBidirectionalViable
                            val isBlockedOrFail = hop.status == ViewshedPointStatus.OBSTRUCTED || !hop.isBidirectionalViable
                            if (hadBlockedFollowMeLink && isClearPass) {
                                nextNonce += 1L
                                nextSummary = String.format(
                                    Locale.US,
                                    "%+.1f dB margin • %.2f km",
                                    hop.bottleneckLinkMarginDb,
                                    hop.distanceKm
                                )
                                hadBlockedFollowMeLink = false
                            } else if (isBlockedOrFail) {
                                hadBlockedFollowMeLink = true
                            }
                        }
                        cur.copy(
                            isRxLinkLoading = false,
                            rxLinkResult = link,
                            groundElevationMeters = link?.txGroundElevationMeters ?: cur.groundElevationMeters,
                            rxGroundElevationMeters = link?.rxGroundElevationMeters ?: cur.rxGroundElevationMeters,
                            isOfflineTileMissingError = false,
                            followMePassEventNonce = nextNonce,
                            followMePassSummary = nextSummary
                        )
                    }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isRxLinkLoading = false,
                            errorMessage = if (err is OfflineTileMissingException) err.message else it.errorMessage,
                            isOfflineTileMissingError = it.isOfflineTileMissingError || err is OfflineTileMissingException
                        )
                    }
                }
            } catch (ce: CancellationException) {
                _uiState.update { it.copy(isRxLinkLoading = false) }
                throw ce
            }
        }
        rxLinkJob = job
        coordinator.registerJob(JOB_RX_LINK, job)
    }

    internal fun evaluateRxLinkOnGrid(
        state: ViewshedUiState,
        grid: TerrariumTileGrid
    ): ViewshedRxLinkResult? {
        val tLat = state.txLat ?: return null
        val tLon = state.txLon ?: return null
        val rLat = state.rxLat ?: return null
        val rLon = state.rxLon ?: return null

        val freqMhz = state.frequencyText.toDoubleOrNull()?.takeIf { it > 0.0 }
            ?: LosAnalyzer.DEFAULT_LORA_US_FREQ_MHZ
        val freqGhz = freqMhz / 1000.0
        val eirpDbm = state.txPowerDbm.toDouble() + state.antennaGainDbi.toDouble()
        val sensitivity = state.sensitivityDbm.toDouble()
        val reverseEirpDbm = state.rxPowerDbm.toDouble() + state.rxAntennaGainDbi.toDouble()
        val reverseSensitivity = state.rxSensitivityDbm.toDouble()

        val fadeMarginDb = state.fadeMarginPreset.fadeMarginDb
        val hop = RelayBridgeEngine.evaluateHop(
            latA = tLat,
            lonA = tLon,
            heightAMeters = state.antennaHeightMeters.toDouble(),
            latB = rLat,
            lonB = rLon,
            heightBMeters = state.rxAntennaHeightMeters.toDouble(),
            freqMhz = freqMhz,
            freqGhz = freqGhz,
            eirpDbm = eirpDbm,
            sensitivityDbm = sensitivity,
            grid = grid,
            reverseEirpDbm = reverseEirpDbm,
            reverseSensitivityDbm = reverseSensitivity,
            fadeMarginDb = fadeMarginDb
        )
        val txElev = grid.sampleElevation(tLat, tLon) ?: 0.0
        val rxElev = grid.sampleElevation(rLat, rLon) ?: 0.0
        val bearing = MeshGeoUtils.bearingDegrees(tLat, tLon, rLat, rLon)
        val fixPlan = ViewshedFixAdvisor.analyzeHopFixes(
            txLat = tLat,
            txLon = tLon,
            currentTxMeters = state.antennaHeightMeters.toDouble(),
            rxLat = rLat,
            rxLon = rLon,
            currentRxMeters = state.rxAntennaHeightMeters.toDouble(),
            freqMhz = freqMhz,
            eirpDbm = eirpDbm - fadeMarginDb,
            sensitivityDbm = sensitivity,
            grid = grid,
            currentHop = hop
        )

        return ViewshedRxLinkResult(
            txLat = tLat,
            txLon = tLon,
            rxLat = rLat,
            rxLon = rLon,
            bearingDegrees = bearing,
            hop = hop,
            txGroundElevationMeters = txElev,
            rxGroundElevationMeters = rxElev,
            fixPlan = fixPlan
        )
    }

    fun calculateCoverage(existingNodes: List<MeshNode>) {
        latestExistingNodes = existingNodes
        val state = _uiState.value
        val tLat = state.txLat
        val tLon = state.txLon
        if (tLat == null || tLon == null) {
            _uiState.update {
                it.copy(errorMessage = "Place a TX site on the map before calculating coverage.")
            }
            return
        }

        val freq = state.frequencyText.toDoubleOrNull()?.takeIf { it > 0.0 }
            ?: LosAnalyzer.DEFAULT_LORA_US_FREQ_MHZ

        val params = ViewshedParams(
            originLat = tLat,
            originLon = tLon,
            originLabel = state.siteLabel,
            sourceNode = state.sourceNode,
            antennaHeightMeters = state.antennaHeightMeters.toDouble(),
            radiusKm = state.radiusKm.coerceIn(1, ViewshedEngine.MAX_SUPPORTED_RADIUS_KM),
            frequencyMhz = freq,
            txPowerDbm = state.txPowerDbm.toDouble(),
            antennaGainDbi = state.antennaGainDbi.toDouble(),
            sensitivityDbm = state.sensitivityDbm.toDouble(),
            fadeMarginDb = state.fadeMarginPreset.fadeMarginDb
        )

        calculateJob?.cancel()
        val job = viewModelScope.launch {
            try {
                val bounds = TerrariumDemRepository.paddedBoundsForRadius(
                    originLat = params.originLat,
                    originLon = params.originLon,
                    radiusKm = params.radiusKm.toDouble()
                )
                val zoom = TerrariumDemRepository.recommendedZoomForBounds(
                    northLat = bounds[0],
                    southLat = bounds[1],
                    westLon = bounds[2],
                    eastLon = bounds[3],
                    preferredRadiusKm = params.radiusKm
                )
                _uiState.update {
                    it.copy(
                        isCalculating = true,
                        errorMessage = null,
                        isOfflineTileMissingError = false,
                        statusNote = "Fetching AWS Terrarium DEM tiles (z$zoom)…"
                    )
                }

                val gridResult = TerrariumDemRepository.loadTileGridForBounds(
                    context = getApplication(),
                    northLat = bounds[0],
                    southLat = bounds[1],
                    westLon = bounds[2],
                    eastLon = bounds[3],
                    zoom = zoom
                )

                gridResult.onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isCalculating = false,
                            statusNote = null,
                            errorMessage = err.message ?: "Failed to fetch Terrarium DEM tiles.",
                            isOfflineTileMissingError = err is OfflineTileMissingException
                        )
                    }
                    return@launch
                }

                val grid = gridResult.getOrThrow()
                OfflineDemPackManager.refreshCacheStats(getApplication())
                _uiState.update {
                    it.copy(statusNote = "Raycasting 720 radials across ${grid.tileCount} DEM tiles…")
                }

                val result = withContext(Dispatchers.Default) {
                    ViewshedEngine.computeViewshed(
                        params = params,
                        grid = grid,
                        existingNodes = existingNodes
                    )
                }

                // Compute TX->RX link check using the loaded grid when RX falls inside radius, or fetch path bounds otherwise
                val rxLat = state.rxLat
                val rxLon = state.rxLon
                val linkResult: ViewshedRxLinkResult? = if (rxLat != null && rxLon != null) {
                    val distKm = MeshGeoUtils.haversineKm(tLat, tLon, rxLat, rxLon)
                    val linkGrid = if (distKm <= state.radiusKm) {
                        grid
                    } else {
                        val bZoom = TerrariumDemRepository.recommendedZoomForBounds(
                            northLat = max(tLat, rxLat) + 0.01,
                            southLat = min(tLat, rxLat) - 0.01,
                            westLon = min(tLon, rxLon) - 0.01,
                            eastLon = max(tLon, rxLon) + 0.01,
                            preferredRadiusKm = state.radiusKm
                        )
                        TerrariumDemRepository.loadTileGridForBounds(
                            context = getApplication(),
                            northLat = max(tLat, rxLat) + 0.01,
                            southLat = min(tLat, rxLat) - 0.01,
                            westLon = min(tLon, rxLon) - 0.01,
                            eastLon = max(tLon, rxLon) + 0.01,
                            zoom = bZoom
                        ).getOrNull() ?: grid
                    }
                    withContext(Dispatchers.Default) {
                        evaluateRxLinkOnGrid(state, linkGrid)
                    }
                } else {
                    null
                }

                _uiState.update {
                    it.copy(
                        isCalculating = false,
                        statusNote = null,
                        errorMessage = null,
                        groundElevationMeters = result.groundElevationMeters,
                        currentResult = result,
                        isCoverageStale = false,
                        rxLinkResult = linkResult ?: it.rxLinkResult,
                        rxGroundElevationMeters = linkResult?.rxGroundElevationMeters ?: it.rxGroundElevationMeters
                    )
                }
            } catch (ce: CancellationException) {
                _uiState.update { it.copy(isCalculating = false, statusNote = null) }
                throw ce
            }
        }
        calculateJob = job
        coordinator.registerJob(JOB_CALCULATE, job)
    }

    fun applyNodeHandoffAndCalculate(
        node: MeshNode,
        existingNodes: List<MeshNode>
    ): Boolean {
        val lat = node.latitude ?: return false
        val lon = node.longitude ?: return false
        if (!node.hasValidGps) return false

        latestExistingNodes = existingNodes
        val preset = RfWorkspaceCoordinator.deriveNodeRfPreset(node)
        val siteConfig = NodeSiteConfigState.fromMeshNode(node, environmentHolder.currentRfProfile)
        val label = "${node.displayLongName} (${node.displayShortName})"

        calculateJob?.cancel()
        rxLinkJob?.cancel()

        _uiState.update { state ->
            val clearRxIfSame = state.rxNode?.stableKey == node.stableKey
            state.copy(
                txLat = lat,
                txLon = lon,
                siteLabel = label,
                sourceNode = node,
                txConfigLocked = node.isConfigLocked,
                groundElevationMeters = null,
                antennaHeightMeters = preset.mastHeightMeters,
                txPowerDbm = preset.txPowerDbm,
                antennaGainDbi = preset.antennaGainDbi,
                sensitivityDbm = preset.sensitivityDbm,
                rxLat = if (clearRxIfSame) null else state.rxLat,
                rxLon = if (clearRxIfSame) null else state.rxLon,
                rxLabel = if (clearRxIfSame) "Unset" else state.rxLabel,
                rxNode = if (clearRxIfSame) null else state.rxNode,
                rxConfigLocked = if (clearRxIfSame) false else state.rxConfigLocked,
                rxGroundElevationMeters = if (clearRxIfSame) null else state.rxGroundElevationMeters,
                rxLinkResult = if (clearRxIfSame) null else state.rxLinkResult,
                placementMode = PinPlacementMode.NONE,
                hasUserPositionedSite = true,
                errorMessage = null,
                txSiteConfig = siteConfig,
                rxSiteConfig = if (clearRxIfSame) null else state.rxSiteConfig,
                isCoverageStale = false
            )
        }

        if (coordinator.state.value.viewshedRangePreset.isLidar) {
            coordinator.selectViewshedRangePreset(ViewshedRangePreset.DEM_10KM)
            _uiState.update { it.copy(radiusKm = ViewshedRangePreset.DEM_10KM.radiusKm) }
        }
        coordinator.recordHandoff(node, WorkspaceMode.VIEWSHED)
        publishStudySession()
        sampleGroundElevation(lat, lon)
        viewportHolder.requestCenterFocus(lat, lon, minZoom = 11.5)
        calculateCoverage(existingNodes)
        return true
    }

    fun applyRangePresetRadiusKm(radiusKm: Int) {
        val clamped = radiusKm.coerceIn(1, ViewshedEngine.MAX_SUPPORTED_RADIUS_KM)
        _uiState.update { it.copy(radiusKm = clamped) }
    }

    fun syncTxSiteIfMoved(lat: Double, lon: Double, label: String, sourceNode: MeshNode?) {
        val current = _uiState.value
        if (current.txLat == lat && current.txLon == lon) return
        setProposedSite(
            lat = lat,
            lon = lon,
            label = label,
            sourceNode = sourceNode,
            markUserPositioned = true
        )
    }

    fun cancelActiveCalculations() {
        calculateJob?.cancel()
        rxLinkJob?.cancel()
        groundSampleJob?.cancel()
        rxGroundSampleJob?.cancel()
        coordinator.cancelJobsWithPrefix("viewshed_")
        _uiState.update {
            it.copy(
                isCalculating = false,
                isRxLinkLoading = false,
                isGroundElevLoading = false,
                isRxElevLoading = false,
                statusNote = null
            )
        }
    }

    fun suggestDefaultLayerName(): String {
        val state = _uiState.value
        val result = state.currentResult
        val label = (result?.params?.originLabel ?: state.siteLabel).take(22)
        val heightM = (result?.params?.antennaHeightMeters ?: state.antennaHeightMeters.toDouble()).roundToInt()
        val radiusKm = result?.params?.radiusKm ?: state.radiusKm
        return "$label • ${heightM}m • ${radiusKm}km"
    }

    fun suggestNextLayerTint(): Int {
        val used = _uiState.value.savedLayers.map { it.tintColorArgb }.toSet()
        return LAYER_TINT_PALETTE.firstOrNull { it !in used }
            ?: LAYER_TINT_PALETTE[_uiState.value.savedLayers.size % LAYER_TINT_PALETTE.size]
    }

    fun saveCurrentViewshedAsLayer(
        name: String,
        tintColorArgb: Int,
        renderMode: LayerRenderMode
    ) {
        val result = _uiState.value.currentResult ?: return
        viewModelScope.launch {
            val saved = ViewshedLayerRepository.saveNewLayer(
                context = getApplication(),
                name = name,
                result = result,
                tintColorArgb = tintColorArgb,
                renderMode = renderMode,
                existingLayers = _uiState.value.savedLayers
            )
            _uiState.update { state ->
                state.copy(savedLayers = listOf(saved) + state.savedLayers)
            }
        }
    }

    fun toggleSavedLayerEnabled(layerId: String) {
        val updated = _uiState.value.savedLayers.map { layer ->
            if (layer.id == layerId) layer.copy(isEnabled = !layer.isEnabled) else layer
        }
        _uiState.update { it.copy(savedLayers = updated) }
        viewModelScope.launch {
            ViewshedLayerRepository.persistMetadata(getApplication(), updated)
        }
    }

    fun toggleSavedLayerRenderMode(layerId: String) {
        val current = _uiState.value.savedLayers
        val target = current.firstOrNull { it.id == layerId } ?: return
        val nextMode = if (target.renderMode == LayerRenderMode.TINT) {
            LayerRenderMode.RSSI
        } else {
            LayerRenderMode.TINT
        }

        viewModelScope.launch {
            val tinted = if (nextMode == LayerRenderMode.TINT && target.tintedBitmap == null) {
                withContext(Dispatchers.Default) {
                    createTintedLayerBitmap(target.rssiBitmap, target.tintColorArgb)
                }
            } else {
                target.tintedBitmap
            }
            val updated = _uiState.value.savedLayers.map { layer ->
                if (layer.id == layerId) {
                    layer.copy(renderMode = nextMode, tintedBitmap = tinted)
                } else {
                    layer
                }
            }
            _uiState.update { it.copy(savedLayers = updated) }
            ViewshedLayerRepository.persistMetadata(getApplication(), updated)
        }
    }

    fun deleteSavedLayer(layerId: String) {
        val remaining = _uiState.value.savedLayers.filterNot { it.id == layerId }
        _uiState.update { it.copy(savedLayers = remaining) }
        viewModelScope.launch {
            ViewshedLayerRepository.deleteLayer(getApplication(), layerId, remaining)
        }
    }

    fun clearCurrentViewshed() {
        calculateJob?.cancel()
        rxLinkJob?.cancel()
        _uiState.update {
            it.copy(
                isCalculating = false,
                isRxLinkLoading = false,
                statusNote = null,
                errorMessage = null,
                currentResult = null,
                rxLinkResult = null
            )
        }
    }

    fun clearPins() = clearAllAndStartFresh()

    fun clearAllAndStartFresh() {
        calculateJob?.cancel()
        rxLinkJob?.cancel()
        groundSampleJob?.cancel()
        rxGroundSampleJob?.cancel()
        val hiddenLayers = _uiState.value.savedLayers.map { layer ->
            if (layer.isEnabled) layer.copy(isEnabled = false) else layer
        }
        _uiState.update {
            it.copy(
                txLat = null,
                txLon = null,
                siteLabel = "Unset",
                sourceNode = null,
                groundElevationMeters = null,
                isGroundElevLoading = false,
                rxLat = null,
                rxLon = null,
                rxLabel = "Unset",
                rxNode = null,
                rxGroundElevationMeters = null,
                isRxElevLoading = false,
                placementMode = PinPlacementMode.NONE,
                isCalculating = false,
                isRxLinkLoading = false,
                statusNote = null,
                errorMessage = null,
                currentResult = null,
                rxLinkResult = null,
                pinnedSnapshot = null,
                isSnapshotPinned = false,
                showSnapshotOnMap = false,
                hasUserPositionedSite = false,
                hasUserPositionedRx = false,
                txConfigLocked = false,
                rxConfigLocked = false,
                isTxFollowMeEnabled = false,
                isRxFollowMeEnabled = false,
                isRibbonPreviewEnabled = false,
                savedLayers = hiddenLayers,
                txSiteConfig = null,
                rxSiteConfig = null,
                isCoverageStale = false
            )
        }
        hadBlockedFollowMeLink = false
        lastFollowMeAppliedAtMs = 0L
        studySessionRepository.clearSession(WorkspaceMode.VIEWSHED)
        viewModelScope.launch {
            ViewshedLayerRepository.persistMetadata(getApplication(), hiddenLayers)
        }
    }

    fun resetForFreshNodeDb() {
        clearAllAndStartFresh()
    }

    fun toggleTopBarExpanded() {
        _uiState.update { it.copy(isTopBarExpanded = !it.isTopBarExpanded) }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null, isOfflineTileMissingError = false) }
    }

    private companion object {
        const val JOB_TX_ELEV = "viewshed_transient_tx_elev"
        const val JOB_RX_ELEV = "viewshed_transient_rx_elev"
        const val JOB_RX_LINK = "viewshed_transient_rx_link"
        const val JOB_CALCULATE = "viewshed_calculate"
        const val FOLLOW_ME_MIN_DISTANCE_METERS = 50.0
        const val FOLLOW_ME_MIN_INTERVAL_MS = 5_000L
    }
}
