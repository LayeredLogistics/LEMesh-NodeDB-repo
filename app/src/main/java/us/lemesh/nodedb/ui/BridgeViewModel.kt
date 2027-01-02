package us.lemesh.nodedb.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import us.lemesh.nodedb.data.ActiveStudySessionRepository
import us.lemesh.nodedb.data.ActiveStudySessionState
import us.lemesh.nodedb.data.BridgeExcludeArea
import us.lemesh.nodedb.data.BridgeFixOption
import us.lemesh.nodedb.data.BridgeHopEvaluation
import us.lemesh.nodedb.data.BridgeParams
import us.lemesh.nodedb.data.BridgeSiteConstraints
import us.lemesh.nodedb.data.LandWaterMask
import us.lemesh.nodedb.data.OsmRfFeatures
import us.lemesh.nodedb.data.BridgeProfileMode
import us.lemesh.nodedb.data.BridgeProfileSample
import us.lemesh.nodedb.data.BridgeResult
import us.lemesh.nodedb.data.ConnectedRadioRfProfile
import us.lemesh.nodedb.data.FadeMarginPreset
import us.lemesh.nodedb.data.FixAction
import us.lemesh.nodedb.data.HardwarePowerDefaults
import us.lemesh.nodedb.data.LidarDemRepository
import us.lemesh.nodedb.data.LiveFresnelRibbonData
import us.lemesh.nodedb.data.LosAnalyzer
import us.lemesh.nodedb.data.MeshAppRuntime
import us.lemesh.nodedb.data.MeshGeoUtils
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.OfflineDemPackManager
import us.lemesh.nodedb.data.OfflineTileMissingException
import us.lemesh.nodedb.data.RelayBridgeEngine
import us.lemesh.nodedb.data.RelayCandidate
import us.lemesh.nodedb.data.RfEnvironmentStateHolder
import us.lemesh.nodedb.data.TerrariumDemRepository
import us.lemesh.nodedb.data.TerrariumTileGrid
import us.lemesh.nodedb.data.ViewshedEngine
import us.lemesh.nodedb.data.ViewshedPointStatus
import us.lemesh.nodedb.ui.state.MapViewportStateHolder
import us.lemesh.nodedb.ui.state.RfWorkspaceCoordinator
import us.lemesh.nodedb.ui.state.WorkspaceMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

enum class BridgePlacementTarget(val label: String) {
    TX("TX Site"),
    RX("RX Site")
}

enum class BridgeDrawerTab(val label: String) {
    RESULTS("Results"),
    OBSTRUCTIONS("Obstructions")
}

data class BridgeUiState(
    val txLat: Double? = null,
    val txLon: Double? = null,
    val txLabel: String = "Unset",
    val txNode: MeshNode? = null,
    val txGroundElevationMeters: Double? = null,
    val isTxElevLoading: Boolean = false,
    val rxLat: Double? = null,
    val rxLon: Double? = null,
    val rxLabel: String = "Unset",
    val rxNode: MeshNode? = null,
    val rxGroundElevationMeters: Double? = null,
    val isRxElevLoading: Boolean = false,
    val placementMode: PinPlacementMode = PinPlacementMode.NONE,
    val txAntennaHeightMeters: Float = 10f,
    val rxAntennaHeightMeters: Float = 10f,
    val relayAntennaHeightMeters: Float = 15f,
    val radiusKm: Int = 25,
    val frequencyText: String = LosAnalyzer.DEFAULT_LORA_US_FREQ_MHZ.toString(),
    val txPowerDbm: Float = RelayBridgeEngine.DEFAULT_TX_POWER_DBM.toFloat(),
    val txAntennaGainDbi: Float = RelayBridgeEngine.DEFAULT_ANTENNA_GAIN_DBI.toFloat(),
    val txSensitivityDbm: Float = RelayBridgeEngine.DEFAULT_SENSITIVITY_DBM.toFloat(),
    val rxPowerDbm: Float = RelayBridgeEngine.DEFAULT_TX_POWER_DBM.toFloat(),
    val rxAntennaGainDbi: Float = RelayBridgeEngine.DEFAULT_ANTENNA_GAIN_DBI.toFloat(),
    val rxSensitivityDbm: Float = RelayBridgeEngine.DEFAULT_SENSITIVITY_DBM.toFloat(),
    val relayPowerDbm: Float = RelayBridgeEngine.DEFAULT_TX_POWER_DBM.toFloat(),
    val relayAntennaGainDbi: Float = RelayBridgeEngine.DEFAULT_ANTENNA_GAIN_DBI.toFloat(),
    val relaySensitivityDbm: Float = RelayBridgeEngine.DEFAULT_SENSITIVITY_DBM.toFloat(),
    val fadeMarginPreset: FadeMarginPreset = FadeMarginPreset.WINTER_CLEAR,
    val overlayOpacity: Float = 0.72f,
    val isCalculating: Boolean = false,
    val statusNote: String? = null,
    val errorMessage: String? = null,
    val isOfflineTileMissingError: Boolean = false,
    val currentResult: BridgeResult? = null,
    val isViewshedStale: Boolean = false,
    val selectedCandidateIndex: Int = 0,
    val activeDrawerTab: BridgeDrawerTab = BridgeDrawerTab.RESULTS,
    val selectedObstructionId: String? = null,
    val obstructionFocusNonce: Long = 0L,
    val liveDirectHop: BridgeHopEvaluation? = null,
    val isLiveProfileLoading: Boolean = false,
    val liveProfileError: String? = null,
    val isLiveProfileOfflineMissingError: Boolean = false,
    val profileMode: BridgeProfileMode = BridgeProfileMode.DIRECT,
    val scrubbedProfileSample: BridgeProfileSample? = null,
    val hasUserPositionedTx: Boolean = false,
    val hasUserPositionedRx: Boolean = false,
    val isTopBarExpanded: Boolean = true,
    val txConfigLocked: Boolean = false,
    val rxConfigLocked: Boolean = false,
    val landOnlySites: Boolean = true,
    val minRelayElevationMeters: Float = 0f,
    val maxDistanceFromRoadKm: Float = 0f,
    val excludeRadiusKm: Float = 0f,
    val excludeLat: Double? = null,
    val excludeLon: Double? = null,
    val modemPreset: String = "LONG_FAST",
    val suggestedFixes: List<BridgeFixOption> = emptyList(),
    val selectedFixIds: Set<String> = emptySet(),
    val previewCandidateIndex: Int? = null,
    val deployedRelayCandidate: RelayCandidate? = null,
    val canUndoLastFix: Boolean = false,
    val appliedFixEventNonce: Long = 0L,
    val appliedFixSummary: String? = null,
    val isTxFollowMeEnabled: Boolean = false,
    val isRxFollowMeEnabled: Boolean = false,
    val isRibbonPreviewEnabled: Boolean = false,
    val followMePassEventNonce: Long = 0L,
    val followMePassSummary: String? = null,
    val txSiteConfig: NodeSiteConfigState? = null,
    val rxSiteConfig: NodeSiteConfigState? = null
) {
    val antennaGainDbi: Float
        get() = txAntennaGainDbi

    val sensitivityDbm: Float
        get() = txSensitivityDbm

    val hasTxSet: Boolean
        get() = txLat != null && txLon != null

    val hasRxSet: Boolean
        get() = rxLat != null && rxLon != null

    val areBothEndpointsSet: Boolean
        get() = hasTxSet && hasRxSet

    val hasAnyOverlayOrPins: Boolean
        get() = currentResult != null || hasTxSet || hasRxSet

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
}

class BridgeViewModel @JvmOverloads constructor(
    application: Application,
    val viewportHolder: MapViewportStateHolder = MapViewportStateHolder(),
    val coordinator: RfWorkspaceCoordinator = RfWorkspaceCoordinator(),
    val environmentHolder: RfEnvironmentStateHolder = RfEnvironmentStateHolder(),
    private val studySessionRepository: ActiveStudySessionRepository = MeshAppRuntime.get(application).activeStudySessionRepository
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(BridgeUiState())
    val uiState: StateFlow<BridgeUiState> = _uiState.asStateFlow()

    private val _liveFresnelRibbonState = MutableStateFlow<LiveFresnelRibbonData?>(null)
    val liveFresnelRibbonState: StateFlow<LiveFresnelRibbonData?> = _liveFresnelRibbonState.asStateFlow()

    val suggestedFixes: StateFlow<List<BridgeFixOption>> = _uiState
        .map { it.suggestedFixes }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val selectedFixIds: StateFlow<Set<String>> = _uiState
        .map { it.selectedFixIds }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    private data class PreApplyBridgeSnapshot(
        val txAntennaHeightMeters: Float,
        val rxAntennaHeightMeters: Float,
        val relayAntennaHeightMeters: Float,
        val txPowerDbm: Float,
        val txAntennaGainDbi: Float,
        val txSensitivityDbm: Float,
        val rxPowerDbm: Float,
        val rxAntennaGainDbi: Float,
        val rxSensitivityDbm: Float,
        val relayPowerDbm: Float,
        val relayAntennaGainDbi: Float,
        val relaySensitivityDbm: Float,
        val modemPreset: String,
        val selectedCandidateIndex: Int,
        val previewCandidateIndex: Int?,
        val deployedRelayCandidate: RelayCandidate?,
        val profileMode: BridgeProfileMode,
        val currentResult: BridgeResult?,
        val liveDirectHop: BridgeHopEvaluation?,
        val isViewshedStale: Boolean,
        val suggestedFixes: List<BridgeFixOption>,
        val selectedFixIds: Set<String>
    )

    private var lastSnapshot: PreApplyBridgeSnapshot? = null
    private var txElevJob: Job? = null
    private var rxElevJob: Job? = null
    private var calculateJob: Job? = null
    private var liveResampleJob: Job? = null
    private var liveDirectProfileJob: Job? = null
    private var ribbonJob: Job? = null
    private var cachedGrid: TerrariumTileGrid? = null
    private var cachedCorridorGrid: TerrariumTileGrid? = null
    private var lastFollowMeLat: Double? = null
    private var lastFollowMeLon: Double? = null
    private var lastFollowMeAppliedAtMs: Long = 0L
    private var hadBlockedFollowMeLink: Boolean = false
    private var isBleLiveTrackingActive: Boolean = false
    private var lastRibbonTxLat: Double? = null
    private var lastRibbonTxLon: Double? = null
    private var lastRibbonRxLat: Double? = null
    private var lastRibbonRxLon: Double? = null
    private var lastRibbonSampledAtMs: Long = 0L

    internal var corridorTileGridProvider: (suspend (Double, Double, Double, Double, Int) -> Result<TerrariumTileGrid>)? = null
    internal var ribbonGridProvider: (suspend (Double, Double, Double, Double, Int) -> TerrariumTileGrid?)? = null
    private var lastAppliedRfProfile: ConnectedRadioRfProfile = environmentHolder.currentRfProfile

    init {
        OfflineDemPackManager.initialize(getApplication())
        val initialRf = environmentHolder.currentRfProfile
        _uiState.update { state ->
            val sens = initialRf.rxSensitivityDbm.toFloat().coerceIn(-140f, -100f)
            state.copy(
                frequencyText = ConnectedRadioRfProfile.formatFrequencyMhz(initialRf.frequencyMhz),
                txSensitivityDbm = sens,
                rxSensitivityDbm = sens,
                relaySensitivityDbm = sens,
                modemPreset = initialRf.modemPresetLabel
            )
        }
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
                    _uiState.update {
                        it.copy(
                            fadeMarginPreset = preset,
                            isViewshedStale = it.currentResult != null
                        )
                    }
                    scheduleLiveHopResample()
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
                        prev.txSensitivityDbm != nextSens ||
                        prev.rxSensitivityDbm != nextSens ||
                        prev.relaySensitivityDbm != nextSens ||
                        prev.modemPreset != rf.modemPresetLabel
                    if (changed) {
                        _uiState.update { state ->
                            state.copy(
                                frequencyText = nextFreqText,
                                txSensitivityDbm = nextSens,
                                rxSensitivityDbm = nextSens,
                                relaySensitivityDbm = nextSens,
                                modemPreset = rf.modemPresetLabel,
                                isViewshedStale = state.currentResult != null
                            )
                        }
                        scheduleLiveHopResample()
                    }
                }
        }
        viewModelScope.launch {
            studySessionRepository.session.collectLatest { session ->
                applyStudySession(session)
            }
        }
    }

    private fun buildTxSiteConfigFromState(state: BridgeUiState): NodeSiteConfigState? {
        val lat = state.txLat ?: return null
        val lon = state.txLon ?: return null
        val rf = environmentHolder.currentRfProfile
        val base = state.txSiteConfig
            ?: state.txNode?.let { NodeSiteConfigState.fromMeshNode(it, rf) }
            ?: NodeSiteConfigState(connectedRfProfile = rf)
        val node = state.txNode
        val resolvedShort = when {
            node != null -> node.displayShortName
            base.shortName.isNotBlank() && state.txLabel != "TX Site" -> base.shortName
            state.txLabel.isNotBlank() && state.txLabel != "Unset" -> state.txLabel.take(8)
            else -> "TX"
        }
        return base.copy(
            latitude = lat,
            longitude = lon,
            siteLabel = state.txLabel.takeUnless { it == "Unset" } ?: "TX Site",
            shortName = resolvedShort,
            sourceNodeKey = node?.stableKey ?: base.sourceNodeKey,
            sourceNodeNum = node?.num ?: base.sourceNodeNum,
            groundElevationMeters = state.txGroundElevationMeters,
            mastHeightFeet = (state.txAntennaHeightMeters / 0.3048).coerceIn(0.0, 200.0),
            txPowerDbm = state.txPowerDbm.toDouble().coerceIn(
                HardwarePowerDefaults.MIN_TX_POWER_DBM.toDouble(),
                HardwarePowerDefaults.MAX_TX_POWER_DBM.toDouble()
            ),
            antennaGainDbi = state.txAntennaGainDbi.toDouble(),
            rxSensitivityDbm = state.txSensitivityDbm.toDouble(),
            isConfigLocked = state.txConfigLocked,
            isFollowMeEnabled = state.isTxFollowMeEnabled,
            connectedRfProfile = rf
        )
    }

    private fun buildRxSiteConfigFromState(state: BridgeUiState): NodeSiteConfigState? {
        val lat = state.rxLat ?: return null
        val lon = state.rxLon ?: return null
        val rf = environmentHolder.currentRfProfile
        val base = state.rxSiteConfig
            ?: state.rxNode?.let { NodeSiteConfigState.fromMeshNode(it, rf) }
            ?: NodeSiteConfigState(connectedRfProfile = rf)
        val node = state.rxNode
        val resolvedShort = when {
            node != null -> node.displayShortName
            base.shortName.isNotBlank() && state.rxLabel != "RX Site" -> base.shortName
            state.rxLabel.isNotBlank() && state.rxLabel != "Unset" -> state.rxLabel.take(8)
            else -> "RX"
        }
        return base.copy(
            latitude = lat,
            longitude = lon,
            siteLabel = state.rxLabel.takeUnless { it == "Unset" } ?: "RX Site",
            shortName = resolvedShort,
            sourceNodeKey = node?.stableKey ?: base.sourceNodeKey,
            sourceNodeNum = node?.num ?: base.sourceNodeNum,
            groundElevationMeters = state.rxGroundElevationMeters,
            mastHeightFeet = (state.rxAntennaHeightMeters / 0.3048).coerceIn(0.0, 200.0),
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
            sourceTab = WorkspaceMode.BRIDGE
        )
    }

    fun updateTxCableLossDb(cableLossDb: Float) {
        if (_uiState.value.txConfigLocked) return
        val state = _uiState.value
        val base = state.txSiteConfig ?: NodeSiteConfigState(
            mastHeightFeet = state.txAntennaHeightMeters / 0.3048,
            txPowerDbm = state.txPowerDbm.toDouble(),
            antennaGainDbi = state.txAntennaGainDbi.toDouble()
        )
        updateTxSiteConfig(base.copy(cableLossDb = cableLossDb.toDouble().coerceIn(0.0, 10.0)))
    }

    fun updateTxSiteConfig(config: NodeSiteConfigState) {
        val state = _uiState.value
        val norm = config.copy(
            latitude = state.txLat ?: config.latitude,
            longitude = state.txLon ?: config.longitude,
            siteLabel = state.txLabel.takeUnless { it == "Unset" } ?: config.siteLabel,
            shortName = config.shortName.ifBlank { state.txNode?.displayShortName ?: "TX" },
            sourceNodeKey = state.txNode?.stableKey ?: config.sourceNodeKey,
            sourceNodeNum = state.txNode?.num ?: config.sourceNodeNum,
            groundElevationMeters = state.txGroundElevationMeters ?: config.groundElevationMeters
        )
        _uiState.update { cur ->
            val unlockedChange = !norm.isConfigLocked || cur.txConfigLocked != norm.isConfigLocked
            if (!unlockedChange) {
                cur
            } else {
                val updated = cur.copy(
                    txAntennaHeightMeters = norm.mastHeightMeters,
                    txPowerDbm = norm.txPowerDbm.toFloat().coerceIn(
                        HardwarePowerDefaults.MIN_TX_POWER_DBM,
                        HardwarePowerDefaults.MAX_TX_POWER_DBM
                    ),
                    txAntennaGainDbi = norm.antennaGainDbi.toFloat().coerceIn(0f, 15f),
                    txSensitivityDbm = norm.rxSensitivityDbm.toFloat().coerceIn(-140f, -100f),
                    txConfigLocked = norm.isConfigLocked,
                    txNode = cur.txNode?.copy(isConfigLocked = norm.isConfigLocked),
                    txSiteConfig = norm,
                    isViewshedStale = cur.currentResult != null
                )
                syncSuggestedFixes(updated, resetSelectionToTop = false)
            }
        }
        scheduleLiveHopResample()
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
            if (!unlockedChange) {
                cur
            } else {
                val updated = cur.copy(
                    rxAntennaHeightMeters = norm.mastHeightMeters,
                    rxPowerDbm = norm.txPowerDbm.toFloat().coerceIn(
                        HardwarePowerDefaults.MIN_TX_POWER_DBM,
                        HardwarePowerDefaults.MAX_TX_POWER_DBM
                    ),
                    rxAntennaGainDbi = norm.antennaGainDbi.toFloat().coerceIn(0f, 15f),
                    rxSensitivityDbm = norm.rxSensitivityDbm.toFloat().coerceIn(-140f, -100f),
                    rxConfigLocked = norm.isConfigLocked,
                    rxNode = cur.rxNode?.copy(isConfigLocked = norm.isConfigLocked),
                    rxSiteConfig = norm,
                    isViewshedStale = cur.currentResult != null
                )
                syncSuggestedFixes(updated, resetSelectionToTop = false)
            }
        }
        scheduleLiveHopResample()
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
            current.txNode?.stableKey != nextTx?.sourceNodeKey
        val rxCoordOrNodeChanged = current.rxLat != nextRx?.latitude ||
            current.rxLon != nextRx?.longitude ||
            current.rxNode?.stableKey != nextRx?.sourceNodeKey
        val coordsMoved = txCoordOrNodeChanged || rxCoordOrNodeChanged
        val paramsChanged = !ActiveStudySessionRepository.configsEquivalent(curTx, nextTx) ||
            !ActiveStudySessionRepository.configsEquivalent(curRx, nextRx)
        if (coordsMoved) {
            lastSnapshot = null
            if (nextTx == null || nextRx == null) {
                liveDirectProfileJob?.cancel()
                calculateJob?.cancel()
            }
        }

        val resolvedTxNode = nextTx?.let { cfg ->
            if (cfg.sourceNodeKey != null && cfg.latitude != null && cfg.longitude != null) {
                current.txNode?.takeIf { it.stableKey == cfg.sourceNodeKey }?.copy(isConfigLocked = cfg.isConfigLocked)
                    ?: MeshNode(
                        id = cfg.sourceNodeKey,
                        num = cfg.sourceNodeNum,
                        longName = cfg.siteLabel.ifBlank { "TX Site" },
                        shortName = cfg.shortName.ifBlank { "TX" },
                        latitude = cfg.latitude,
                        longitude = cfg.longitude,
                        altitude = cfg.groundElevationMeters?.roundToInt(),
                        groundElevationMeters = cfg.groundElevationMeters,
                        hwModel = cfg.hwModel,
                        antennaHeightFeet = cfg.mastHeightFeet,
                        txPowerDbm = cfg.txPowerDbm,
                        antennaGainDbi = cfg.antennaGainDbi,
                        cableLossDb = cfg.cableLossDb,
                        isConfigLocked = cfg.isConfigLocked
                    )
            } else null
        }
        val resolvedRxNode = nextRx?.let { cfg ->
            if (cfg.sourceNodeKey != null && cfg.latitude != null && cfg.longitude != null) {
                current.rxNode?.takeIf { it.stableKey == cfg.sourceNodeKey }?.copy(isConfigLocked = cfg.isConfigLocked)
                    ?: MeshNode(
                        id = cfg.sourceNodeKey,
                        num = cfg.sourceNodeNum,
                        longName = cfg.siteLabel.ifBlank { "RX Site" },
                        shortName = cfg.shortName.ifBlank { "RX" },
                        latitude = cfg.latitude,
                        longitude = cfg.longitude,
                        altitude = cfg.groundElevationMeters?.roundToInt(),
                        groundElevationMeters = cfg.groundElevationMeters,
                        hwModel = cfg.hwModel,
                        antennaHeightFeet = cfg.mastHeightFeet,
                        txPowerDbm = cfg.txPowerDbm,
                        antennaGainDbi = cfg.antennaGainDbi,
                        cableLossDb = cfg.cableLossDb,
                        isConfigLocked = cfg.isConfigLocked
                    )
            } else null
        }

        _uiState.update { state ->
            val hadSolved = state.currentResult != null
            val clearedForEmpty = nextTx == null && nextRx == null
            val updated = state.copy(
                txLat = nextTx?.latitude,
                txLon = nextTx?.longitude,
                txLabel = nextTx?.siteLabel?.takeIf { it.isNotBlank() } ?: if (nextTx != null) "TX Site" else "Unset",
                txNode = resolvedTxNode,
                txConfigLocked = nextTx?.isConfigLocked == true,
                txGroundElevationMeters = nextTx?.groundElevationMeters
                    ?: if (txCoordOrNodeChanged) null else state.txGroundElevationMeters,
                txAntennaHeightMeters = nextTx?.mastHeightMeters ?: state.txAntennaHeightMeters,
                txPowerDbm = nextTx?.txPowerDbm?.toFloat()?.coerceIn(
                    HardwarePowerDefaults.MIN_TX_POWER_DBM,
                    HardwarePowerDefaults.MAX_TX_POWER_DBM
                ) ?: state.txPowerDbm,
                txAntennaGainDbi = nextTx?.antennaGainDbi?.toFloat() ?: state.txAntennaGainDbi,
                txSensitivityDbm = nextTx?.rxSensitivityDbm?.toFloat()?.coerceIn(-140f, -100f) ?: state.txSensitivityDbm,
                rxLat = nextRx?.latitude,
                rxLon = nextRx?.longitude,
                rxLabel = nextRx?.siteLabel?.takeIf { it.isNotBlank() } ?: if (nextRx != null) "RX Site" else "Unset",
                rxNode = resolvedRxNode,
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
                isRibbonPreviewEnabled = if (nextTx?.isFollowMeEnabled == true || nextRx?.isFollowMeEnabled == true) {
                    state.isRibbonPreviewEnabled
                } else {
                    false
                },
                currentResult = if (coordsMoved) null else state.currentResult,
                isViewshedStale = if (coordsMoved) false else (hadSolved && paramsChanged && session.lastModifiedInTab != WorkspaceMode.BRIDGE),
                liveDirectHop = if (nextTx == null || nextRx == null || coordsMoved) null else state.liveDirectHop,
                scrubbedProfileSample = if (coordsMoved) null else state.scrubbedProfileSample,
                hasUserPositionedTx = nextTx != null,
                hasUserPositionedRx = nextRx != null,
                canUndoLastFix = if (coordsMoved) false else state.canUndoLastFix,
                appliedFixSummary = if (coordsMoved) null else state.appliedFixSummary,
                isCalculating = if (clearedForEmpty) false else state.isCalculating,
                isLiveProfileLoading = if (nextTx == null || nextRx == null) false else state.isLiveProfileLoading,
                txSiteConfig = nextTx,
                rxSiteConfig = nextRx
            )
            syncSuggestedFixes(updated, resetSelectionToTop = coordsMoved)
        }

        if (txCoordOrNodeChanged && nextTx?.latitude != null && nextTx.longitude != null && nextTx.groundElevationMeters == null) {
            sampleTxElevation(nextTx.latitude, nextTx.longitude)
        }
        if (rxCoordOrNodeChanged && nextRx?.latitude != null && nextRx.longitude != null && nextRx.groundElevationMeters == null) {
            sampleRxElevation(nextRx.latitude, nextRx.longitude)
        }
        if (nextTx != null && nextRx != null && (coordsMoved || paramsChanged)) {
            scheduleLiveDirectProfile(delayMs = 0L)
            if (current.currentResult != null && !coordsMoved) {
                scheduleLiveHopResample()
            }
        }
        if (coordsMoved || paramsChanged) {
            refreshLiveFresnelRibbonIfNeeded(forceImmediate = true)
        }
    }

    fun setFadeMarginPreset(preset: FadeMarginPreset) {
        environmentHolder.setFadeMarginPreset(preset)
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
     * Centralized map & pin tap handler that inspects [BridgeUiState.placementMode] FIRST,
     * independent of the active workspace tab:
     * - [PinPlacementMode.PLACE_TX]: moves/sets TX to [tappedNode] or ([lat], [lon]), preserves RX untouched,
     *   immediately disarms to [PinPlacementMode.NONE], triggers live hop profile & bridge recalculation if previously solved.
     * - [PinPlacementMode.PLACE_RX]: moves/sets RX to [tappedNode] or ([lat], [lon]), preserves TX untouched,
     *   immediately disarms to [PinPlacementMode.NONE], triggers live hop profile & bridge recalculation if previously solved.
     * - [PinPlacementMode.NONE]: no-op, returns false so callers can run normal node inspection.
     */
    fun onMapOrNodeTapped(
        lat: Double,
        lon: Double,
        tappedNode: MeshNode? = null
    ): Boolean {
        val mode = _uiState.value.placementMode
        if (mode == PinPlacementMode.NONE) return false
        val validNode = tappedNode?.takeIf { it.hasValidGps }
        val hadSolvedBridge = _uiState.value.currentResult != null
        when (mode) {
            PinPlacementMode.PLACE_TX -> {
                if (validNode != null) {
                    selectTxNode(validNode)
                } else {
                    setTxCustomCoordinate(lat, lon)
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
        if (hadSolvedBridge && _uiState.value.areBothEndpointsSet) {
            calculateBridge()
        }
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

    fun syncEndpointsFromViewshed(viewshedState: ViewshedUiState) {
        val current = _uiState.value
        val txCoordOrNodeChanged = current.txLat != viewshedState.txLat ||
            current.txLon != viewshedState.txLon ||
            current.txNode?.stableKey != viewshedState.sourceNode?.stableKey
        val rxCoordOrNodeChanged = current.rxLat != viewshedState.rxLat ||
            current.rxLon != viewshedState.rxLon ||
            current.rxNode?.stableKey != viewshedState.rxNode?.stableKey
        val txLockChanged = current.txConfigLocked != viewshedState.txConfigLocked
        val rxLockChanged = current.rxConfigLocked != viewshedState.rxConfigLocked
        val modeChanged = current.placementMode != viewshedState.placementMode
        val followMeChanged = current.isTxFollowMeEnabled != viewshedState.isTxFollowMeEnabled ||
            current.isRxFollowMeEnabled != viewshedState.isRxFollowMeEnabled ||
            current.isRibbonPreviewEnabled != viewshedState.isRibbonPreviewEnabled
        if (!txCoordOrNodeChanged && !rxCoordOrNodeChanged && !txLockChanged && !rxLockChanged && !modeChanged && !followMeChanged) return

        val coordsMoved = txCoordOrNodeChanged || rxCoordOrNodeChanged
        if (coordsMoved) {
            lastSnapshot = null
        }

        val nextTxLabel = if (viewshedState.txLat != null && viewshedState.txLon != null) {
            viewshedState.siteLabel.takeUnless { it == "Unset" || it.startsWith("Tap or drop") } ?: "TX Site"
        } else {
            "Unset"
        }
        val nextRxLabel = if (viewshedState.rxLat != null && viewshedState.rxLon != null) {
            viewshedState.rxLabel.takeUnless { it == "Unset" || it.startsWith("Tap or drop") } ?: "RX Site"
        } else {
            "Unset"
        }

        _uiState.update { state ->
            state.copy(
                txLat = viewshedState.txLat,
                txLon = viewshedState.txLon,
                txLabel = nextTxLabel,
                txNode = viewshedState.sourceNode,
                txConfigLocked = viewshedState.txConfigLocked,
                txGroundElevationMeters = if (txCoordOrNodeChanged) viewshedState.groundElevationMeters else state.txGroundElevationMeters,
                txAntennaHeightMeters = if (txCoordOrNodeChanged) viewshedState.antennaHeightMeters.coerceIn(1f, 60f) else state.txAntennaHeightMeters,
                txPowerDbm = if (txCoordOrNodeChanged) viewshedState.txPowerDbm.coerceIn(
                    us.lemesh.nodedb.data.HardwarePowerDefaults.MIN_TX_POWER_DBM,
                    us.lemesh.nodedb.data.HardwarePowerDefaults.MAX_TX_POWER_DBM
                ) else state.txPowerDbm,
                txAntennaGainDbi = if (txCoordOrNodeChanged) viewshedState.antennaGainDbi.coerceIn(0f, 15f) else state.txAntennaGainDbi,
                txSensitivityDbm = if (txCoordOrNodeChanged) viewshedState.sensitivityDbm.coerceIn(-140f, -100f) else state.txSensitivityDbm,
                rxLat = viewshedState.rxLat,
                rxLon = viewshedState.rxLon,
                rxLabel = nextRxLabel,
                rxNode = viewshedState.rxNode,
                rxConfigLocked = viewshedState.rxConfigLocked,
                rxGroundElevationMeters = if (rxCoordOrNodeChanged) viewshedState.rxGroundElevationMeters else state.rxGroundElevationMeters,
                rxAntennaHeightMeters = if (rxCoordOrNodeChanged) viewshedState.rxAntennaHeightMeters.coerceIn(1f, 60f) else state.rxAntennaHeightMeters,
                rxPowerDbm = if (rxCoordOrNodeChanged) viewshedState.rxPowerDbm.coerceIn(
                    us.lemesh.nodedb.data.HardwarePowerDefaults.MIN_TX_POWER_DBM,
                    us.lemesh.nodedb.data.HardwarePowerDefaults.MAX_TX_POWER_DBM
                ) else state.rxPowerDbm,
                rxAntennaGainDbi = if (rxCoordOrNodeChanged) viewshedState.rxAntennaGainDbi.coerceIn(0f, 15f) else state.rxAntennaGainDbi,
                rxSensitivityDbm = if (rxCoordOrNodeChanged) viewshedState.rxSensitivityDbm.coerceIn(-140f, -100f) else state.rxSensitivityDbm,
                isTxFollowMeEnabled = viewshedState.isTxFollowMeEnabled,
                isRxFollowMeEnabled = viewshedState.isRxFollowMeEnabled,
                isRibbonPreviewEnabled = viewshedState.isRibbonPreviewEnabled,
                placementMode = viewshedState.placementMode,
                currentResult = if (coordsMoved) null else state.currentResult,
                isViewshedStale = false,
                scrubbedProfileSample = if (coordsMoved) null else state.scrubbedProfileSample,
                hasUserPositionedTx = viewshedState.txLat != null && viewshedState.txLon != null,
                hasUserPositionedRx = viewshedState.rxLat != null && viewshedState.rxLon != null,
                canUndoLastFix = if (coordsMoved) false else state.canUndoLastFix,
                appliedFixSummary = if (coordsMoved) null else state.appliedFixSummary
            )
        }
        if (txCoordOrNodeChanged) {
            val tLat = viewshedState.txLat
            val tLon = viewshedState.txLon
            if (tLat != null && tLon != null && viewshedState.groundElevationMeters == null) {
                sampleTxElevation(tLat, tLon)
            }
        }
        if (rxCoordOrNodeChanged) {
            val rLat = viewshedState.rxLat
            val rLon = viewshedState.rxLon
            if (rLat != null && rLon != null && viewshedState.rxGroundElevationMeters == null) {
                sampleRxElevation(rLat, rLon)
            }
        }
        if (coordsMoved) {
            scheduleLiveDirectProfile(delayMs = 0L)
        }
        if (coordsMoved || followMeChanged) {
            refreshLiveFresnelRibbonIfNeeded(forceImmediate = true)
        }
    }

    fun setTxConfigLocked(locked: Boolean) {
        _uiState.update { state ->
            val nextTxFollowMe = if (locked) false else state.isTxFollowMeEnabled
            val updated = state.copy(
                txConfigLocked = locked,
                isTxFollowMeEnabled = nextTxFollowMe,
                isRibbonPreviewEnabled = if (nextTxFollowMe || state.isRxFollowMeEnabled) state.isRibbonPreviewEnabled else false,
                txNode = state.txNode?.copy(isConfigLocked = locked)
            )
            syncSuggestedFixes(updated, resetSelectionToTop = false)
        }
        refreshLiveFresnelRibbonIfNeeded(forceImmediate = true)
        publishStudySession()
    }

    fun setRxConfigLocked(locked: Boolean) {
        _uiState.update { state ->
            val nextRxFollowMe = if (locked) false else state.isRxFollowMeEnabled
            val updated = state.copy(
                rxConfigLocked = locked,
                isRxFollowMeEnabled = nextRxFollowMe,
                isRibbonPreviewEnabled = if (state.isTxFollowMeEnabled || nextRxFollowMe) state.isRibbonPreviewEnabled else false,
                rxNode = state.rxNode?.copy(isConfigLocked = locked)
            )
            syncSuggestedFixes(updated, resetSelectionToTop = false)
        }
        refreshLiveFresnelRibbonIfNeeded(forceImmediate = true)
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
                    isRibbonPreviewEnabled = if (next || state.isRxFollowMeEnabled) state.isRibbonPreviewEnabled else false
                )
            }
        }
        refreshLiveFresnelRibbonIfNeeded(forceImmediate = true)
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
                    isRibbonPreviewEnabled = if (state.isTxFollowMeEnabled || next) state.isRibbonPreviewEnabled else false
                )
            }
        }
        refreshLiveFresnelRibbonIfNeeded(forceImmediate = true)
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
        refreshLiveFresnelRibbonIfNeeded(forceImmediate = true)
    }

    fun setBleLiveTrackingActive(active: Boolean) {
        if (isBleLiveTrackingActive == active) return
        isBleLiveTrackingActive = active
        refreshLiveFresnelRibbonIfNeeded(forceImmediate = true)
    }

    fun refreshLiveFresnelRibbonIfNeeded(
        forceImmediate: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val state = _uiState.value
        val followTx = state.isTxFollowMeEnabled && !state.txConfigLocked
        val followRx = state.isRxFollowMeEnabled && !state.rxConfigLocked
        val tLat = state.txLat
        val tLon = state.txLon
        val rLat = state.rxLat
        val rLon = state.rxLon
        val canActivate = tLat != null && tLon != null &&
            rLat != null && rLon != null &&
            (followTx || followRx) &&
            (isBleLiveTrackingActive || state.isRibbonPreviewEnabled)

        if (!canActivate) {
            ribbonJob?.cancel()
            ribbonJob = null
            _liveFresnelRibbonState.value = null
            lastRibbonSampledAtMs = 0L
            lastRibbonTxLat = null
            lastRibbonTxLon = null
            lastRibbonRxLat = null
            lastRibbonRxLon = null
            return
        }

        val prevTxLat = lastRibbonTxLat
        val prevTxLon = lastRibbonTxLon
        val prevRxLat = lastRibbonRxLat
        val prevRxLon = lastRibbonRxLon
        if (!forceImmediate &&
            lastRibbonSampledAtMs > 0L &&
            prevTxLat != null && prevTxLon != null &&
            prevRxLat != null && prevRxLon != null
        ) {
            val txMovedM = MeshGeoUtils.haversineKm(prevTxLat, prevTxLon, tLat!!, tLon!!) * 1000.0
            val rxMovedM = MeshGeoUtils.haversineKm(prevRxLat, prevRxLon, rLat!!, rLon!!) * 1000.0
            val elapsedMs = nowMs - lastRibbonSampledAtMs
            if (max(txMovedM, rxMovedM) < LIVE_RIBBON_MIN_DISTANCE_METERS &&
                elapsedMs < LIVE_RIBBON_MIN_INTERVAL_MS
            ) {
                return
            }
        }

        lastRibbonSampledAtMs = nowMs
        lastRibbonTxLat = tLat
        lastRibbonTxLon = tLon
        lastRibbonRxLat = rLat
        lastRibbonRxLon = rLon

        val freqMhz = state.frequencyText.toDoubleOrNull()?.takeIf { it > 0.0 }
            ?: LosAnalyzer.DEFAULT_LORA_US_FREQ_MHZ
        val fwdEirp = (state.txPowerDbm + state.txAntennaGainDbi + state.rxAntennaGainDbi).toDouble()
        val revEirp = (state.rxPowerDbm + state.rxAntennaGainDbi + state.txAntennaGainDbi).toDouble()
        val txH = state.txAntennaHeightMeters.toDouble()
        val rxH = state.rxAntennaHeightMeters.toDouble()
        val rxSens = state.rxSensitivityDbm.toDouble()
        val txSens = state.txSensitivityDbm.toDouble()
        val fadeMarginDb = state.fadeMarginPreset.fadeMarginDb
        val txFallbackElev = state.txGroundElevationMeters ?: 0.0
        val rxFallbackElev = state.rxGroundElevationMeters ?: txFallbackElev
        val isPreviewOnly = !isBleLiveTrackingActive && state.isRibbonPreviewEnabled
        val activeFollowLabel = when {
            isPreviewOnly -> "PREVIEW"
            followTx && followRx -> "TX+RX LIVE"
            followTx -> "TX LIVE"
            else -> "RX LIVE"
        }

        ribbonJob?.cancel()
        val job = viewModelScope.launch {
            val existingGrid = cachedGrid?.takeIf {
                gridCoversCorridor(it, tLat!!, tLon!!, rLat!!, rLon!!)
            } ?: cachedCorridorGrid?.takeIf {
                gridCoversCorridor(it, tLat!!, tLon!!, rLat!!, rLon!!)
            }
            val grid = if (existingGrid != null) {
                existingGrid
            } else {
                val pad = 0.015
                val north = (max(tLat!!, rLat!!) + pad).coerceAtMost(85.0)
                val south = (kotlin.math.min(tLat, rLat) - pad).coerceAtLeast(-85.0)
                val west = kotlin.math.min(tLon!!, rLon!!) - pad
                val east = max(tLon, rLon) + pad
                val zoom = TerrariumDemRepository.recommendedZoomForBounds(
                    northLat = north,
                    southLat = south,
                    westLon = west,
                    eastLon = east,
                    preferredRadiusKm = 12
                )
                val fetched = ribbonGridProvider?.invoke(north, south, west, east, zoom)
                    ?: corridorTileGridProvider?.invoke(north, south, west, east, zoom)?.getOrNull()
                    ?: TerrariumDemRepository.loadCorridorGridBestEffort(
                        context = getApplication(),
                        northLat = north,
                        southLat = south,
                        westLon = west,
                        eastLon = east,
                        zoom = zoom
                    )
                if (fetched != null) {
                    cachedCorridorGrid = fetched
                }
                fetched
            }

            val computed = withContext(Dispatchers.Default) {
                RelayBridgeEngine.computeLiveFresnelRibbon(
                    txLat = tLat!!,
                    txLon = tLon!!,
                    txAntennaHeightMeters = txH,
                    rxLat = rLat!!,
                    rxLon = rLon!!,
                    rxAntennaHeightMeters = rxH,
                    freqMhz = freqMhz,
                    eirpDbm = fwdEirp,
                    sensitivityDbm = rxSens,
                    reverseEirpDbm = revEirp,
                    reverseSensitivityDbm = txSens,
                    fadeMarginDb = fadeMarginDb,
                    txFallbackElevM = txFallbackElev,
                    rxFallbackElevM = rxFallbackElev,
                    activeFollowLabel = activeFollowLabel,
                    isPreviewMode = isPreviewOnly,
                    nowMs = nowMs
                ) { lat, lon ->
                    LidarDemRepository.sampleCachedPatchElevation(lat, lon)
                        ?: grid?.sampleElevation(lat, lon)
                }
            }

            val latest = _uiState.value
            val stillFollowing = (latest.isTxFollowMeEnabled && !latest.txConfigLocked) ||
                (latest.isRxFollowMeEnabled && !latest.rxConfigLocked)
            if (latest.txLat == tLat &&
                latest.txLon == tLon &&
                latest.rxLat == rLat &&
                latest.rxLon == rLon &&
                stillFollowing &&
                (isBleLiveTrackingActive || latest.isRibbonPreviewEnabled)
            ) {
                _liveFresnelRibbonState.value = computed
            }
        }
        ribbonJob = job
        coordinator.registerJob(JOB_LIVE_RIBBON, job)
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
        lastSnapshot = null

        _uiState.update { cur ->
            var next = cur
            if (followTx && !cur.txConfigLocked) {
                next = next.copy(
                    txLat = lat,
                    txLon = lon,
                    txLabel = "MY (GPS Link)",
                    txNode = null,
                    txGroundElevationMeters = altitudeMeters ?: cur.txGroundElevationMeters,
                    hasUserPositionedTx = true,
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
                    hasUserPositionedRx = true,
                    currentResult = null
                )
            }
            next.copy(
                scrubbedProfileSample = null,
                canUndoLastFix = false,
                appliedFixSummary = null
            )
        }
        scheduleLiveDirectProfile(delayMs = 0L)
        refreshLiveFresnelRibbonIfNeeded(forceImmediate = forceImmediate, nowMs = nowMs)
        publishStudySession()
        return true
    }

    fun syncNodeLocksFromInventory(allNodes: List<MeshNode>) {
        val byKey = allNodes.associateBy { it.stableKey }
        var changed = false
        _uiState.update { state ->
            val updatedTxNode = state.txNode?.let { byKey[it.stableKey] ?: it }
            val updatedRxNode = state.rxNode?.let { byKey[it.stableKey] ?: it }
            val nextTxLock = if (updatedTxNode != null) updatedTxNode.isConfigLocked else state.txConfigLocked
            val nextRxLock = if (updatedRxNode != null) updatedRxNode.isConfigLocked else state.rxConfigLocked
            val nextTxFollowMe = if (nextTxLock) false else state.isTxFollowMeEnabled
            val nextRxFollowMe = if (nextRxLock) false else state.isRxFollowMeEnabled
            val nextPreview = if (nextTxFollowMe || nextRxFollowMe) state.isRibbonPreviewEnabled else false
            if (updatedTxNode == state.txNode &&
                updatedRxNode == state.rxNode &&
                nextTxLock == state.txConfigLocked &&
                nextRxLock == state.rxConfigLocked &&
                nextTxFollowMe == state.isTxFollowMeEnabled &&
                nextRxFollowMe == state.isRxFollowMeEnabled &&
                nextPreview == state.isRibbonPreviewEnabled
            ) {
                state
            } else {
                changed = true
                val updated = state.copy(
                    txNode = updatedTxNode,
                    rxNode = updatedRxNode,
                    txConfigLocked = nextTxLock,
                    rxConfigLocked = nextRxLock,
                    isTxFollowMeEnabled = nextTxFollowMe,
                    isRxFollowMeEnabled = nextRxFollowMe,
                    isRibbonPreviewEnabled = nextPreview
                )
                syncSuggestedFixes(updated, resetSelectionToTop = false)
            }
        }
        if (changed) {
            refreshLiveFresnelRibbonIfNeeded(forceImmediate = true)
        }
    }

    fun selectTxNode(node: MeshNode) {
        if (!node.hasValidGps) return
        val preset = RfWorkspaceCoordinator.deriveNodeRfPreset(node)
        _uiState.update {
            it.copy(
                txAntennaHeightMeters = preset.mastHeightMeters,
                txPowerDbm = preset.txPowerDbm,
                txAntennaGainDbi = preset.antennaGainDbi,
                txSensitivityDbm = preset.sensitivityDbm,
                modemPreset = node.modemPreset?.trim()?.takeIf { p -> p.isNotEmpty() } ?: it.modemPreset
            )
        }
        setTxSite(
            lat = node.latitude!!,
            lon = node.longitude!!,
            label = "${node.displayShortName} (${node.displayLongName})",
            node = node,
            markUserPositioned = true
        )
    }

    fun selectRxNode(node: MeshNode) {
        if (!node.hasValidGps) return
        val preset = RfWorkspaceCoordinator.deriveNodeRfPreset(node)
        _uiState.update {
            it.copy(
                rxAntennaHeightMeters = preset.mastHeightMeters,
                rxPowerDbm = preset.txPowerDbm,
                rxAntennaGainDbi = preset.antennaGainDbi,
                rxSensitivityDbm = preset.sensitivityDbm,
                modemPreset = node.modemPreset?.trim()?.takeIf { p -> p.isNotEmpty() } ?: it.modemPreset
            )
        }
        setRxSite(
            lat = node.latitude!!,
            lon = node.longitude!!,
            label = "${node.displayShortName} (${node.displayLongName})",
            node = node,
            markUserPositioned = true
        )
    }

    fun setTxCustomCoordinate(lat: Double, lon: Double) {
        setTxSite(lat, lon, "TX Pin", null, markUserPositioned = true)
    }

    fun setRxCustomCoordinate(lat: Double, lon: Double) {
        setRxSite(lat, lon, "RX Pin", null, markUserPositioned = true)
    }

    fun onTxDragEnd(lat: Double, lon: Double) {
        if (_uiState.value.txConfigLocked) return
        setTxCustomCoordinate(lat, lon)
    }

    fun onRxDragEnd(lat: Double, lon: Double) {
        if (_uiState.value.rxConfigLocked) return
        setRxCustomCoordinate(lat, lon)
    }

    fun swapTxAndRx() {
        val s = _uiState.value
        if (!s.hasTxSet && !s.hasRxSet) return
        val swappedTxPresent = s.hasRxSet
        val swappedRxPresent = s.hasTxSet
        val bothPresent = swappedTxPresent && swappedRxPresent
        _uiState.update {
            it.copy(
                txLat = s.rxLat,
                txLon = s.rxLon,
                txLabel = if (swappedTxPresent) s.rxLabel else "Unset",
                txNode = s.rxNode,
                txGroundElevationMeters = s.rxGroundElevationMeters,
                txAntennaHeightMeters = s.rxAntennaHeightMeters,
                txPowerDbm = s.rxPowerDbm,
                txAntennaGainDbi = s.rxAntennaGainDbi,
                txSensitivityDbm = s.rxSensitivityDbm,
                txConfigLocked = if (swappedTxPresent) s.rxConfigLocked else false,
                rxLat = s.txLat,
                rxLon = s.txLon,
                rxLabel = if (swappedRxPresent) s.txLabel else "Unset",
                rxNode = s.txNode,
                rxGroundElevationMeters = s.txGroundElevationMeters,
                rxAntennaHeightMeters = s.txAntennaHeightMeters,
                rxPowerDbm = s.txPowerDbm,
                rxAntennaGainDbi = s.txAntennaGainDbi,
                rxSensitivityDbm = s.txSensitivityDbm,
                rxConfigLocked = if (swappedRxPresent) s.txConfigLocked else false,
                isTxFollowMeEnabled = if (swappedTxPresent) s.isRxFollowMeEnabled else false,
                isRxFollowMeEnabled = if (swappedRxPresent) s.isTxFollowMeEnabled else false,
                placementMode = PinPlacementMode.NONE,
                currentResult = if (bothPresent) s.currentResult else null,
                isViewshedStale = s.currentResult != null && bothPresent,
                hasUserPositionedTx = swappedTxPresent,
                hasUserPositionedRx = swappedRxPresent,
                canUndoLastFix = if (bothPresent) s.canUndoLastFix else false,
                txSiteConfig = s.rxSiteConfig,
                rxSiteConfig = s.txSiteConfig,
                errorMessage = null
            )
        }
        scheduleLiveDirectProfile(delayMs = 0L)
        if (bothPresent && s.currentResult != null) {
            scheduleLiveHopResample()
        }
        refreshLiveFresnelRibbonIfNeeded(forceImmediate = true)
        publishStudySession()
    }

    fun importFromViewshed(
        viewshedState: ViewshedUiState,
        autoSolve: Boolean = true
    ): Boolean {
        val tLat = viewshedState.txLat
        val tLon = viewshedState.txLon
        val rLat = viewshedState.rxLat
        val rLon = viewshedState.rxLon
        if (tLat == null || tLon == null || rLat == null || rLon == null) {
            return false
        }

        calculateJob?.cancel()
        liveResampleJob?.cancel()
        liveDirectProfileJob?.cancel()
        txElevJob?.cancel()
        rxElevJob?.cancel()
        cachedGrid = null
        cachedCorridorGrid = null
        lastSnapshot = null

        val txLabel = viewshedState.siteLabel.takeUnless { it == "Unset" || it.startsWith("Tap or drop") } ?: "TX Site"
        val rxLabel = viewshedState.rxLabel.takeUnless { it == "Unset" || it.startsWith("Tap or drop") } ?: "RX Site"

        _uiState.update { state ->
            state.copy(
                txLat = tLat,
                txLon = tLon,
                txLabel = txLabel,
                txNode = viewshedState.sourceNode,
                txConfigLocked = viewshedState.txConfigLocked,
                isTxFollowMeEnabled = viewshedState.isTxFollowMeEnabled,
                txGroundElevationMeters = viewshedState.groundElevationMeters,
                isTxElevLoading = false,
                rxLat = rLat,
                rxLon = rLon,
                rxLabel = rxLabel,
                rxNode = viewshedState.rxNode,
                rxConfigLocked = viewshedState.rxConfigLocked,
                isRxFollowMeEnabled = viewshedState.isRxFollowMeEnabled,
                isRibbonPreviewEnabled = viewshedState.isRibbonPreviewEnabled,
                rxGroundElevationMeters = viewshedState.rxGroundElevationMeters,
                isRxElevLoading = false,
                placementMode = PinPlacementMode.NONE,
                txAntennaHeightMeters = viewshedState.antennaHeightMeters.coerceIn(1f, 60f),
                rxAntennaHeightMeters = viewshedState.rxAntennaHeightMeters.coerceIn(1f, 60f),
                radiusKm = viewshedState.radiusKm.coerceIn(1, ViewshedEngine.MAX_SUPPORTED_RADIUS_KM),
                frequencyText = viewshedState.frequencyText,
                txPowerDbm = viewshedState.txPowerDbm.coerceIn(
                    us.lemesh.nodedb.data.HardwarePowerDefaults.MIN_TX_POWER_DBM,
                    us.lemesh.nodedb.data.HardwarePowerDefaults.MAX_TX_POWER_DBM
                ),
                txAntennaGainDbi = viewshedState.antennaGainDbi.coerceIn(0f, 15f),
                txSensitivityDbm = viewshedState.sensitivityDbm.coerceIn(-140f, -100f),
                rxPowerDbm = viewshedState.rxPowerDbm.coerceIn(
                    us.lemesh.nodedb.data.HardwarePowerDefaults.MIN_TX_POWER_DBM,
                    us.lemesh.nodedb.data.HardwarePowerDefaults.MAX_TX_POWER_DBM
                ),
                rxAntennaGainDbi = viewshedState.rxAntennaGainDbi.coerceIn(0f, 15f),
                rxSensitivityDbm = viewshedState.rxSensitivityDbm.coerceIn(-140f, -100f),
                overlayOpacity = viewshedState.overlayOpacity.coerceIn(0.05f, 1.0f),
                isCalculating = false,
                statusNote = null,
                errorMessage = null,
                currentResult = null,
                isViewshedStale = false,
                selectedCandidateIndex = 0,
                activeDrawerTab = BridgeDrawerTab.RESULTS,
                selectedObstructionId = null,
                liveDirectHop = null,
                isLiveProfileLoading = false,
                liveProfileError = null,
                profileMode = BridgeProfileMode.DIRECT,
                scrubbedProfileSample = null,
                hasUserPositionedTx = true,
                hasUserPositionedRx = true,
                suggestedFixes = emptyList(),
                selectedFixIds = emptySet(),
                previewCandidateIndex = null,
                deployedRelayCandidate = null,
                canUndoLastFix = false,
                appliedFixSummary = null
            )
        }

        if (viewshedState.groundElevationMeters == null) {
            sampleTxElevation(tLat, tLon)
        }
        if (viewshedState.rxGroundElevationMeters == null) {
            sampleRxElevation(rLat, rLon)
        }

        if (autoSolve) {
            calculateBridge()
        } else {
            scheduleLiveDirectProfile(delayMs = 0L)
        }
        refreshLiveFresnelRibbonIfNeeded(forceImmediate = true)
        publishStudySession()
        return true
    }

    fun clearBridgeOverlay() {
        calculateJob?.cancel()
        liveResampleJob?.cancel()
        cachedGrid = null
        lastSnapshot = null
        _uiState.update {
            it.copy(
                isCalculating = false,
                statusNote = null,
                errorMessage = null,
                currentResult = null,
                isViewshedStale = false,
                selectedCandidateIndex = 0,
                selectedObstructionId = null,
                profileMode = BridgeProfileMode.DIRECT,
                scrubbedProfileSample = null,
                suggestedFixes = emptyList(),
                selectedFixIds = emptySet(),
                previewCandidateIndex = null,
                deployedRelayCandidate = null,
                canUndoLastFix = false,
                appliedFixSummary = null
            )
        }
        if (_uiState.value.areBothEndpointsSet && _uiState.value.liveDirectHop == null) {
            scheduleLiveDirectProfile(delayMs = 0L)
        }
    }

    fun clearPins() = resetBridgeAll()

    fun resetBridgeAll() {
        calculateJob?.cancel()
        liveResampleJob?.cancel()
        liveDirectProfileJob?.cancel()
        ribbonJob?.cancel()
        ribbonJob = null
        _liveFresnelRibbonState.value = null
        lastRibbonSampledAtMs = 0L
        lastRibbonTxLat = null
        lastRibbonTxLon = null
        lastRibbonRxLat = null
        lastRibbonRxLon = null
        txElevJob?.cancel()
        rxElevJob?.cancel()
        cachedGrid = null
        cachedCorridorGrid = null
        lastSnapshot = null
        hadBlockedFollowMeLink = false
        lastFollowMeAppliedAtMs = 0L
        _uiState.update {
            it.copy(
                txLat = null,
                txLon = null,
                txLabel = "Unset",
                txNode = null,
                txConfigLocked = false,
                isTxFollowMeEnabled = false,
                txGroundElevationMeters = null,
                isTxElevLoading = false,
                rxLat = null,
                rxLon = null,
                rxLabel = "Unset",
                rxNode = null,
                rxConfigLocked = false,
                isRxFollowMeEnabled = false,
                isRibbonPreviewEnabled = false,
                rxGroundElevationMeters = null,
                isRxElevLoading = false,
                placementMode = PinPlacementMode.NONE,
                isCalculating = false,
                statusNote = null,
                errorMessage = null,
                currentResult = null,
                isViewshedStale = false,
                selectedCandidateIndex = 0,
                activeDrawerTab = BridgeDrawerTab.RESULTS,
                selectedObstructionId = null,
                liveDirectHop = null,
                isLiveProfileLoading = false,
                liveProfileError = null,
                profileMode = BridgeProfileMode.DIRECT,
                scrubbedProfileSample = null,
                hasUserPositionedTx = false,
                hasUserPositionedRx = false,
                suggestedFixes = emptyList(),
                selectedFixIds = emptySet(),
                previewCandidateIndex = null,
                deployedRelayCandidate = null,
                canUndoLastFix = false,
                appliedFixSummary = null,
                txSiteConfig = null,
                rxSiteConfig = null
            )
        }
        studySessionRepository.clearSession(sourceTab = WorkspaceMode.BRIDGE)
    }

    fun resetForFreshNodeDb() {
        resetBridgeAll()
    }

    private fun setTxSite(
        lat: Double,
        lon: Double,
        label: String,
        node: MeshNode?,
        markUserPositioned: Boolean
    ) {
        lastSnapshot = null
        val rf = environmentHolder.currentRfProfile
        _uiState.update {
            val baseConfig = node?.let { n -> NodeSiteConfigState.fromMeshNode(n, rf) }
            val nextTxConfig = (baseConfig ?: NodeSiteConfigState(connectedRfProfile = rf)).copy(
                latitude = lat,
                longitude = lon,
                siteLabel = label,
                shortName = node?.displayShortName ?: "TX",
                sourceNodeKey = node?.stableKey,
                sourceNodeNum = node?.num,
                groundElevationMeters = null,
                mastHeightFeet = (it.txAntennaHeightMeters / 0.3048).coerceIn(0.0, 200.0),
                txPowerDbm = it.txPowerDbm.toDouble(),
                antennaGainDbi = it.txAntennaGainDbi.toDouble(),
                rxSensitivityDbm = it.txSensitivityDbm.toDouble(),
                isConfigLocked = node?.isConfigLocked == true,
                isFollowMeEnabled = false,
                connectedRfProfile = rf
            )
            it.copy(
                txLat = lat,
                txLon = lon,
                txLabel = label,
                txNode = node,
                txConfigLocked = node?.isConfigLocked == true,
                isTxFollowMeEnabled = false,
                isRibbonPreviewEnabled = if (it.isRxFollowMeEnabled) it.isRibbonPreviewEnabled else false,
                txGroundElevationMeters = null,
                placementMode = PinPlacementMode.NONE,
                scrubbedProfileSample = null,
                errorMessage = null,
                hasUserPositionedTx = it.hasUserPositionedTx || markUserPositioned,
                canUndoLastFix = false,
                appliedFixSummary = null,
                txSiteConfig = nextTxConfig
            )
        }
        sampleTxElevation(lat, lon)
        scheduleLiveDirectProfile()
        refreshLiveFresnelRibbonIfNeeded(forceImmediate = true)
        publishStudySession()
    }

    private fun setRxSite(
        lat: Double,
        lon: Double,
        label: String,
        node: MeshNode?,
        markUserPositioned: Boolean
    ) {
        lastSnapshot = null
        val rf = environmentHolder.currentRfProfile
        _uiState.update {
            val baseConfig = node?.let { n -> NodeSiteConfigState.fromMeshNode(n, rf) }
            val nextRxConfig = (baseConfig ?: NodeSiteConfigState(connectedRfProfile = rf)).copy(
                latitude = lat,
                longitude = lon,
                siteLabel = label,
                shortName = node?.displayShortName ?: "RX",
                sourceNodeKey = node?.stableKey,
                sourceNodeNum = node?.num,
                groundElevationMeters = null,
                mastHeightFeet = (it.rxAntennaHeightMeters / 0.3048).coerceIn(0.0, 200.0),
                txPowerDbm = it.rxPowerDbm.toDouble(),
                antennaGainDbi = it.rxAntennaGainDbi.toDouble(),
                rxSensitivityDbm = it.rxSensitivityDbm.toDouble(),
                isConfigLocked = node?.isConfigLocked == true,
                isFollowMeEnabled = false,
                connectedRfProfile = rf
            )
            it.copy(
                rxLat = lat,
                rxLon = lon,
                rxLabel = label,
                rxNode = node,
                rxConfigLocked = node?.isConfigLocked == true,
                isRxFollowMeEnabled = false,
                isRibbonPreviewEnabled = if (it.isTxFollowMeEnabled) it.isRibbonPreviewEnabled else false,
                rxGroundElevationMeters = null,
                placementMode = PinPlacementMode.NONE,
                scrubbedProfileSample = null,
                errorMessage = null,
                hasUserPositionedRx = it.hasUserPositionedRx || markUserPositioned,
                canUndoLastFix = false,
                appliedFixSummary = null,
                rxSiteConfig = nextRxConfig
            )
        }
        sampleRxElevation(lat, lon)
        scheduleLiveDirectProfile()
        refreshLiveFresnelRibbonIfNeeded(forceImmediate = true)
        publishStudySession()
    }

    private fun sampleTxElevation(lat: Double, lon: Double) {
        txElevJob?.cancel()
        val job = viewModelScope.launch {
            try {
                _uiState.update { it.copy(isTxElevLoading = true) }
                TerrariumDemRepository.samplePointElevation(getApplication(), lat, lon, zoom = 12)
                    .onSuccess { elev ->
                        _uiState.update { it.copy(txGroundElevationMeters = elev, isTxElevLoading = false) }
                    }
                    .onFailure {
                        _uiState.update { it.copy(isTxElevLoading = false) }
                    }
            } catch (ce: CancellationException) {
                _uiState.update { it.copy(isTxElevLoading = false) }
                throw ce
            }
        }
        txElevJob = job
        coordinator.registerJob(JOB_TX_ELEV, job)
    }

    private fun sampleRxElevation(lat: Double, lon: Double) {
        rxElevJob?.cancel()
        val job = viewModelScope.launch {
            try {
                _uiState.update { it.copy(isRxElevLoading = true) }
                TerrariumDemRepository.samplePointElevation(getApplication(), lat, lon, zoom = 12)
                    .onSuccess { elev ->
                        _uiState.update { it.copy(rxGroundElevationMeters = elev, isRxElevLoading = false) }
                    }
                    .onFailure {
                        _uiState.update { it.copy(isRxElevLoading = false) }
                    }
            } catch (ce: CancellationException) {
                _uiState.update { it.copy(isRxElevLoading = false) }
                throw ce
            }
        }
        rxElevJob = job
        coordinator.registerJob(JOB_RX_ELEV, job)
    }

    fun updateTxAntennaHeight(heightM: Float) {
        if (_uiState.value.txConfigLocked) return
        val clamped = heightM.coerceIn(1f, 60f)
        if (_uiState.value.txAntennaHeightMeters == clamped) return
        _uiState.update { it.copy(txAntennaHeightMeters = clamped, isViewshedStale = it.currentResult != null) }
        scheduleLiveHopResample()
        publishStudySession()
    }

    fun updateRxAntennaHeight(heightM: Float) {
        if (_uiState.value.rxConfigLocked) return
        val clamped = heightM.coerceIn(1f, 60f)
        if (_uiState.value.rxAntennaHeightMeters == clamped) return
        _uiState.update { it.copy(rxAntennaHeightMeters = clamped, isViewshedStale = it.currentResult != null) }
        scheduleLiveHopResample()
        publishStudySession()
    }

    fun updateRelayAntennaHeight(heightM: Float) {
        val clamped = heightM.coerceIn(1f, 60f)
        if (_uiState.value.relayAntennaHeightMeters == clamped) return
        _uiState.update { it.copy(relayAntennaHeightMeters = clamped, isViewshedStale = it.currentResult != null) }
        scheduleLiveHopResample()
    }

    fun updateLandOnlySites(enabled: Boolean) {
        if (_uiState.value.landOnlySites == enabled) return
        _uiState.update { it.copy(landOnlySites = enabled, isViewshedStale = it.currentResult != null) }
    }

    fun updateMinRelayElevationMeters(meters: Float) {
        val clamped = meters.coerceIn(0f, 600f)
        if (_uiState.value.minRelayElevationMeters == clamped) return
        _uiState.update { it.copy(minRelayElevationMeters = clamped, isViewshedStale = it.currentResult != null) }
    }

    fun updateMaxDistanceFromRoadKm(km: Float) {
        val clamped = km.coerceIn(0f, 15f)
        if (_uiState.value.maxDistanceFromRoadKm == clamped) return
        _uiState.update { it.copy(maxDistanceFromRoadKm = clamped, isViewshedStale = it.currentResult != null) }
    }

    fun updateExcludeRadiusKm(km: Float) {
        val clamped = km.coerceIn(0f, 10f)
        if (_uiState.value.excludeRadiusKm == clamped) return
        _uiState.update { it.copy(excludeRadiusKm = clamped, isViewshedStale = it.currentResult != null) }
    }

    fun setExcludeCenter(lat: Double?, lon: Double?) {
        _uiState.update { it.copy(excludeLat = lat, excludeLon = lon, isViewshedStale = it.currentResult != null) }
    }

    fun updateRadiusKm(radiusKm: Int) {
        val clamped = radiusKm.coerceIn(1, ViewshedEngine.MAX_SUPPORTED_RADIUS_KM)
        val previous = _uiState.value
        if (previous.radiusKm == clamped) return
        _uiState.update { it.copy(radiusKm = clamped) }
        if (previous.currentResult != null && previous.areBothEndpointsSet) {
            calculateBridge()
        }
    }

    fun updateFrequencyText(text: String) {
        if (_uiState.value.frequencyText == text) return
        _uiState.update { it.copy(frequencyText = text, isViewshedStale = it.currentResult != null) }
        scheduleLiveHopResample()
    }

    fun updateTxPowerDbm(powerDbm: Float) {
        if (_uiState.value.txConfigLocked) return
        val clamped = powerDbm.coerceIn(
            us.lemesh.nodedb.data.HardwarePowerDefaults.MIN_TX_POWER_DBM,
            us.lemesh.nodedb.data.HardwarePowerDefaults.MAX_TX_POWER_DBM
        )
        if (_uiState.value.txPowerDbm == clamped) return
        _uiState.update { it.copy(txPowerDbm = clamped, isViewshedStale = it.currentResult != null) }
        scheduleLiveHopResample()
        publishStudySession()
    }

    fun updateTxAntennaGainDbi(gainDbi: Float) {
        if (_uiState.value.txConfigLocked) return
        val clamped = gainDbi.coerceIn(0f, 15f)
        if (_uiState.value.txAntennaGainDbi == clamped) return
        _uiState.update { it.copy(txAntennaGainDbi = clamped, isViewshedStale = it.currentResult != null) }
        scheduleLiveHopResample()
        publishStudySession()
    }

    fun updateTxSensitivityDbm(sensitivityDbm: Float) {
        if (_uiState.value.txConfigLocked) return
        val clamped = sensitivityDbm.coerceIn(-140f, -100f)
        if (_uiState.value.txSensitivityDbm == clamped) return
        _uiState.update { it.copy(txSensitivityDbm = clamped, isViewshedStale = it.currentResult != null) }
        scheduleLiveHopResample()
        publishStudySession()
    }

    fun updateRxPowerDbm(powerDbm: Float) {
        if (_uiState.value.rxConfigLocked) return
        val clamped = powerDbm.coerceIn(
            us.lemesh.nodedb.data.HardwarePowerDefaults.MIN_TX_POWER_DBM,
            us.lemesh.nodedb.data.HardwarePowerDefaults.MAX_TX_POWER_DBM
        )
        if (_uiState.value.rxPowerDbm == clamped) return
        _uiState.update { it.copy(rxPowerDbm = clamped, isViewshedStale = it.currentResult != null) }
        scheduleLiveHopResample()
        publishStudySession()
    }

    fun updateRxAntennaGainDbi(gainDbi: Float) {
        if (_uiState.value.rxConfigLocked) return
        val clamped = gainDbi.coerceIn(0f, 15f)
        if (_uiState.value.rxAntennaGainDbi == clamped) return
        _uiState.update { it.copy(rxAntennaGainDbi = clamped, isViewshedStale = it.currentResult != null) }
        scheduleLiveHopResample()
        publishStudySession()
    }

    fun updateRxSensitivityDbm(sensitivityDbm: Float) {
        if (_uiState.value.rxConfigLocked) return
        val clamped = sensitivityDbm.coerceIn(-140f, -100f)
        if (_uiState.value.rxSensitivityDbm == clamped) return
        _uiState.update { it.copy(rxSensitivityDbm = clamped, isViewshedStale = it.currentResult != null) }
        scheduleLiveHopResample()
        publishStudySession()
    }

    fun updateRelayPowerDbm(powerDbm: Float) {
        val clamped = powerDbm.coerceIn(
            us.lemesh.nodedb.data.HardwarePowerDefaults.MIN_TX_POWER_DBM,
            us.lemesh.nodedb.data.HardwarePowerDefaults.MAX_TX_POWER_DBM
        )
        if (_uiState.value.relayPowerDbm == clamped) return
        _uiState.update { it.copy(relayPowerDbm = clamped, isViewshedStale = it.currentResult != null) }
        scheduleLiveHopResample()
    }

    fun updateRelayAntennaGainDbi(gainDbi: Float) {
        val clamped = gainDbi.coerceIn(0f, 15f)
        if (_uiState.value.relayAntennaGainDbi == clamped) return
        _uiState.update { it.copy(relayAntennaGainDbi = clamped, isViewshedStale = it.currentResult != null) }
        scheduleLiveHopResample()
    }

    fun updateRelaySensitivityDbm(sensitivityDbm: Float) {
        val clamped = sensitivityDbm.coerceIn(-140f, -100f)
        if (_uiState.value.relaySensitivityDbm == clamped) return
        _uiState.update { it.copy(relaySensitivityDbm = clamped, isViewshedStale = it.currentResult != null) }
        scheduleLiveHopResample()
    }

    fun updateAntennaGainDbi(gainDbi: Float) = updateTxAntennaGainDbi(gainDbi)

    fun updateSensitivityDbm(sensitivityDbm: Float) = updateTxSensitivityDbm(sensitivityDbm)

    internal fun setCachedGridForTest(grid: TerrariumTileGrid) {
        cachedGrid = grid
    }

    internal fun setCorridorGridForTest(grid: TerrariumTileGrid) {
        cachedCorridorGrid = grid
    }

    fun retryLiveProfile() {
        scheduleLiveDirectProfile(delayMs = 0L)
    }

    private fun gridCoversCorridor(
        grid: TerrariumTileGrid,
        txLat: Double,
        txLon: Double,
        rxLat: Double,
        rxLon: Double
    ): Boolean {
        val midLat = (txLat + rxLat) * 0.5
        val midLon = (txLon + rxLon) * 0.5
        return grid.sampleElevation(txLat, txLon) != null &&
            grid.sampleElevation(rxLat, rxLon) != null &&
            grid.sampleElevation(midLat, midLon) != null
    }

    private fun scheduleLiveDirectProfile(delayMs: Long = 260L) {
        liveDirectProfileJob?.cancel()
        val snapshot = _uiState.value
        val tLat = snapshot.txLat
        val tLon = snapshot.txLon
        val rLat = snapshot.rxLat
        val rLon = snapshot.rxLon
        if (tLat == null || tLon == null || rLat == null || rLon == null) {
            _uiState.update {
                it.copy(
                    liveDirectHop = null,
                    isLiveProfileLoading = false,
                    liveProfileError = null,
                    scrubbedProfileSample = null
                )
            }
            return
        }

        val job = viewModelScope.launch {
            try {
                if (delayMs > 0L) delay(delayMs)
                val current = _uiState.value
                val curTxLat = current.txLat ?: return@launch
                val curTxLon = current.txLon ?: return@launch
                val curRxLat = current.rxLat ?: return@launch
                val curRxLon = current.rxLon ?: return@launch

                val existingGrid = cachedGrid?.takeIf {
                    gridCoversCorridor(it, curTxLat, curTxLon, curRxLat, curRxLon)
                } ?: cachedCorridorGrid?.takeIf {
                    gridCoversCorridor(it, curTxLat, curTxLon, curRxLat, curRxLon)
                }

                val gridToUse = if (existingGrid != null) {
                    existingGrid
                } else {
                    val pad = 0.015
                    val north = (kotlin.math.max(curTxLat, curRxLat) + pad).coerceAtMost(85.0)
                    val south = (kotlin.math.min(curTxLat, curRxLat) - pad).coerceAtLeast(-85.0)
                    val west = kotlin.math.min(curTxLon, curRxLon) - pad
                    val east = kotlin.math.max(curTxLon, curRxLon) + pad
                    val zoom = TerrariumDemRepository.recommendedZoomForBounds(
                        northLat = north,
                        southLat = south,
                        westLon = west,
                        eastLon = east,
                        preferredRadiusKm = 12
                    )
                    _uiState.update {
                        it.copy(
                            isLiveProfileLoading = true,
                            liveProfileError = null,
                            isLiveProfileOfflineMissingError = false
                        )
                    }
                    val fetchResult = corridorTileGridProvider?.invoke(north, south, west, east, zoom)
                        ?: TerrariumDemRepository.loadTileGridForBounds(
                            context = getApplication(),
                            northLat = north,
                            southLat = south,
                            westLon = west,
                            eastLon = east,
                            zoom = zoom
                        )
                    val loaded = fetchResult.getOrElse { err ->
                        _uiState.update {
                            it.copy(
                                isLiveProfileLoading = false,
                                liveProfileError = err.message ?: "Unable to fetch corridor elevation profile.",
                                isLiveProfileOfflineMissingError = err is OfflineTileMissingException
                            )
                        }
                        return@launch
                    }
                    OfflineDemPackManager.refreshCacheStats(getApplication())
                    cachedCorridorGrid = loaded
                    loaded
                }

                val paramsSnapshot = _uiState.value
                val freqMhz = (paramsSnapshot.frequencyText.toDoubleOrNull()?.takeIf { it > 0.0 }
                    ?: LosAnalyzer.DEFAULT_LORA_US_FREQ_MHZ)
                val freqGhz = freqMhz / 1000.0
                val fwdEirpDbm = (paramsSnapshot.txPowerDbm + paramsSnapshot.txAntennaGainDbi + paramsSnapshot.rxAntennaGainDbi).toDouble()
                val revEirpDbm = (paramsSnapshot.rxPowerDbm + paramsSnapshot.rxAntennaGainDbi + paramsSnapshot.txAntennaGainDbi).toDouble()
                val txH = paramsSnapshot.txAntennaHeightMeters.toDouble()
                val rxH = paramsSnapshot.rxAntennaHeightMeters.toDouble()
                val rxSens = paramsSnapshot.rxSensitivityDbm.toDouble()
                val txSens = paramsSnapshot.txSensitivityDbm.toDouble()

                val fadeMarginDb = paramsSnapshot.fadeMarginPreset.fadeMarginDb

                val hop = withContext(Dispatchers.Default) {
                    RelayBridgeEngine.evaluateHop(
                        latA = curTxLat,
                        lonA = curTxLon,
                        heightAMeters = txH,
                        latB = curRxLat,
                        lonB = curRxLon,
                        heightBMeters = rxH,
                        freqMhz = freqMhz,
                        freqGhz = freqGhz,
                        eirpDbm = fwdEirpDbm,
                        sensitivityDbm = rxSens,
                        grid = gridToUse,
                        collectObstructionPeaks = true,
                        reverseEirpDbm = revEirpDbm,
                        reverseSensitivityDbm = txSens,
                        fadeMarginDb = fadeMarginDb
                    )
                }

                _uiState.update { latest ->
                    if (latest.txLat != curTxLat || latest.txLon != curTxLon ||
                        latest.rxLat != curRxLat || latest.rxLon != curRxLon
                    ) {
                        return@update latest
                    }
                    val directObs = RelayBridgeEngine.buildDirectObstructionList(hop)
                    val keepObsId = latest.selectedObstructionId?.takeIf { selId ->
                        val solvedIds = latest.currentResult?.let {
                            RelayBridgeEngine.buildObstructionList(it, latest.selectedCandidateIndex).map { o -> o.id }
                        }.orEmpty()
                        selId in solvedIds || directObs.any { it.id == selId }
                    }
                    var nextNonce = latest.followMePassEventNonce
                    var nextSummary = latest.followMePassSummary
                    if (latest.isTxFollowMeEnabled || latest.isRxFollowMeEnabled) {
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
                    latest.copy(
                        liveDirectHop = hop,
                        isLiveProfileLoading = false,
                        liveProfileError = null,
                        txGroundElevationMeters = latest.txGroundElevationMeters ?: hop.profileSamples.firstOrNull()?.terrainElevationMeters,
                        rxGroundElevationMeters = latest.rxGroundElevationMeters ?: hop.profileSamples.lastOrNull()?.terrainElevationMeters,
                        selectedObstructionId = keepObsId,
                        followMePassEventNonce = nextNonce,
                        followMePassSummary = nextSummary
                    )
                }
            } catch (ce: CancellationException) {
                _uiState.update { it.copy(isLiveProfileLoading = false) }
                throw ce
            }
        }
        liveDirectProfileJob = job
        coordinator.registerJob(JOB_LIVE_PROFILE, job)
    }

    private fun scheduleLiveHopResample() {
        val state = _uiState.value
        val existing = state.currentResult
        val tLat = state.txLat
        val tLon = state.txLon
        val rLat = state.rxLat
        val rLon = state.rxLon
        if (tLat == null || tLon == null || rLat == null || rLon == null) return
        refreshLiveFresnelRibbonIfNeeded(forceImmediate = true)
        if (state.isCalculating) return

        val freq = state.frequencyText.toDoubleOrNull()?.takeIf { it > 0.0 }
            ?: LosAnalyzer.DEFAULT_LORA_US_FREQ_MHZ

        val matchingSolvedResult = existing?.takeIf {
            it.params.txLat == tLat &&
                it.params.txLon == tLon &&
                it.params.rxLat == rLat &&
                it.params.rxLon == rLon
        }

        if (matchingSolvedResult != null) {
            val grid = cachedGrid ?: cachedCorridorGrid ?: return
            val updatedParams = matchingSolvedResult.params.copy(
                txAntennaHeightMeters = state.txAntennaHeightMeters.toDouble(),
                rxAntennaHeightMeters = state.rxAntennaHeightMeters.toDouble(),
                relayAntennaHeightMeters = state.relayAntennaHeightMeters.toDouble(),
                frequencyMhz = freq,
                txPowerDbm = state.txPowerDbm.toDouble(),
                antennaGainDbi = state.txAntennaGainDbi.toDouble(),
                sensitivityDbm = state.txSensitivityDbm.toDouble(),
                rxPowerDbm = state.rxPowerDbm.toDouble(),
                rxAntennaGainDbi = state.rxAntennaGainDbi.toDouble(),
                rxSensitivityDbm = state.rxSensitivityDbm.toDouble(),
                relayPowerDbm = state.relayPowerDbm.toDouble(),
                relayAntennaGainDbi = state.relayAntennaGainDbi.toDouble(),
                relaySensitivityDbm = state.relaySensitivityDbm.toDouble(),
                fadeMarginDb = state.fadeMarginPreset.fadeMarginDb,
                txConfigLocked = state.txConfigLocked,
                rxConfigLocked = state.rxConfigLocked
            )

            liveResampleJob?.cancel()
            val job = viewModelScope.launch {
                val updatedResult = withContext(Dispatchers.Default) {
                    RelayBridgeEngine.recalculateHopsOnGrid(matchingSolvedResult, updatedParams, grid)
                }
                _uiState.update { latest ->
                    if (latest.currentResult == null || latest.isCalculating) return@update latest
                    val stillSelectedObsId = latest.selectedObstructionId?.takeIf { selId ->
                        RelayBridgeEngine.buildObstructionList(
                            updatedResult,
                            latest.selectedCandidateIndex
                        ).any { it.id == selId }
                    }
                    val updated = latest.copy(
                        currentResult = updatedResult,
                        liveDirectHop = updatedResult.directBaseline,
                        selectedObstructionId = stillSelectedObsId,
                        scrubbedProfileSample = null
                    )
                    syncSuggestedFixes(updated, resetSelectionToTop = false)
                }
            }
            liveResampleJob = job
            coordinator.registerJob(JOB_RESAMPLE, job)
            return
        }

        val grid = (cachedCorridorGrid ?: cachedGrid)?.takeIf {
            gridCoversCorridor(it, tLat, tLon, rLat, rLon)
        } ?: return
        val txH = state.txAntennaHeightMeters.toDouble()
        val rxH = state.rxAntennaHeightMeters.toDouble()
        val fwdEirp = (state.txPowerDbm + state.txAntennaGainDbi + state.rxAntennaGainDbi).toDouble()
        val revEirp = (state.rxPowerDbm + state.rxAntennaGainDbi + state.txAntennaGainDbi).toDouble()
        val rxSens = state.rxSensitivityDbm.toDouble()
        val txSens = state.txSensitivityDbm.toDouble()

        liveResampleJob?.cancel()
        val directJob = viewModelScope.launch {
            val updatedDirect = withContext(Dispatchers.Default) {
                RelayBridgeEngine.evaluateHop(
                    latA = tLat,
                    lonA = tLon,
                    heightAMeters = txH,
                    latB = rLat,
                    lonB = rLon,
                    heightBMeters = rxH,
                    freqMhz = freq,
                    freqGhz = freq / 1000.0,
                    eirpDbm = fwdEirp,
                    sensitivityDbm = rxSens,
                    grid = grid,
                    collectObstructionPeaks = true,
                    reverseEirpDbm = revEirp,
                    reverseSensitivityDbm = txSens,
                    fadeMarginDb = state.fadeMarginPreset.fadeMarginDb
                )
            }
            _uiState.update { latest ->
                if (latest.txLat != tLat || latest.txLon != tLon ||
                    latest.rxLat != rLat || latest.rxLon != rLon
                ) {
                    return@update latest
                }
                val stillSelectedObsId = latest.selectedObstructionId?.takeIf { selId ->
                    RelayBridgeEngine.buildDirectObstructionList(updatedDirect).any { it.id == selId }
                }
                latest.copy(
                    liveDirectHop = updatedDirect,
                    selectedObstructionId = stillSelectedObsId,
                    scrubbedProfileSample = null
                )
            }
        }
        liveResampleJob = directJob
        coordinator.registerJob(JOB_RESAMPLE, directJob)
    }

    fun updateOverlayOpacity(opacity: Float) {
        val clamped = opacity.coerceIn(0.05f, 1.0f)
        viewportHolder.updateOverlayOpacity(clamped)
        _uiState.update { it.copy(overlayOpacity = clamped) }
    }

    fun selectCandidateIndex(index: Int) {
        _uiState.update {
            it.copy(
                selectedCandidateIndex = index.coerceAtLeast(0),
                selectedObstructionId = null,
                scrubbedProfileSample = null
            )
        }
    }

    fun selectDrawerTab(tab: BridgeDrawerTab) {
        _uiState.update { it.copy(activeDrawerTab = tab) }
    }

    fun selectProfileMode(mode: BridgeProfileMode) {
        _uiState.update { state ->
            val effectiveMode = if (mode == BridgeProfileMode.RELAY &&
                state.currentResult?.topCandidates?.isNotEmpty() != true
            ) {
                BridgeProfileMode.DIRECT
            } else {
                mode
            }
            state.copy(
                profileMode = effectiveMode,
                scrubbedProfileSample = null
            )
        }
    }

    fun updateScrubbedProfileSample(sample: BridgeProfileSample?) {
        _uiState.update { it.copy(scrubbedProfileSample = sample) }
    }

    fun selectObstruction(obstructionId: String?) {
        _uiState.update { state ->
            val autoMode = when {
                obstructionId == null -> state.profileMode
                obstructionId.startsWith("DIRECT_") -> BridgeProfileMode.DIRECT
                (obstructionId.startsWith("TX_TO_RELAY_") || obstructionId.startsWith("RELAY_TO_RX_")) &&
                    state.currentResult?.topCandidates?.isNotEmpty() == true -> BridgeProfileMode.RELAY
                else -> state.profileMode
            }
            state.copy(
                selectedObstructionId = obstructionId,
                profileMode = autoMode,
                obstructionFocusNonce = if (obstructionId != null) state.obstructionFocusNonce + 1L else state.obstructionFocusNonce
            )
        }
    }

    fun calculateBridge() {
        val state = _uiState.value
        val tLat = state.txLat
        val tLon = state.txLon
        val rLat = state.rxLat
        val rLon = state.rxLon
        if (tLat == null || tLon == null || rLat == null || rLon == null) {
            _uiState.update {
                it.copy(errorMessage = "Place both TX and RX sites on the map before solving a bridge.")
            }
            return
        }
        val distKm = state.directDistanceKm ?: 0.0
        if (distKm < 0.25) {
            _uiState.update {
                it.copy(errorMessage = "TX and RX must be separated by at least 250 m to solve a relay bridge.")
            }
            return
        }

        val freq = state.frequencyText.toDoubleOrNull()?.takeIf { it > 0.0 }
            ?: LosAnalyzer.DEFAULT_LORA_US_FREQ_MHZ

        val params = BridgeParams(
            txLat = tLat,
            txLon = tLon,
            txLabel = state.txLabel,
            txNode = state.txNode,
            rxLat = rLat,
            rxLon = rLon,
            rxLabel = state.rxLabel,
            rxNode = state.rxNode,
            txAntennaHeightMeters = state.txAntennaHeightMeters.toDouble(),
            rxAntennaHeightMeters = state.rxAntennaHeightMeters.toDouble(),
            relayAntennaHeightMeters = state.relayAntennaHeightMeters.toDouble(),
            radiusKm = state.radiusKm.coerceIn(1, ViewshedEngine.MAX_SUPPORTED_RADIUS_KM),
            frequencyMhz = freq,
            txPowerDbm = state.txPowerDbm.toDouble(),
            antennaGainDbi = state.txAntennaGainDbi.toDouble(),
            sensitivityDbm = state.txSensitivityDbm.toDouble(),
            rxPowerDbm = state.rxPowerDbm.toDouble(),
            rxAntennaGainDbi = state.rxAntennaGainDbi.toDouble(),
            rxSensitivityDbm = state.rxSensitivityDbm.toDouble(),
            relayPowerDbm = state.relayPowerDbm.toDouble(),
            relayAntennaGainDbi = state.relayAntennaGainDbi.toDouble(),
            relaySensitivityDbm = state.relaySensitivityDbm.toDouble(),
            fadeMarginDb = state.fadeMarginPreset.fadeMarginDb,
            txConfigLocked = state.txConfigLocked,
            rxConfigLocked = state.rxConfigLocked,
            txCableLossDb = state.txNode?.cableLossDb ?: 0.0,
            rxCableLossDb = state.rxNode?.cableLossDb ?: 0.0,
            siteConstraints = BridgeSiteConstraints(
                landOnly = state.landOnlySites,
                minElevationMeters = state.minRelayElevationMeters.takeIf { it > 0.5f }?.toDouble(),
                maxDistanceFromRoadKm = state.maxDistanceFromRoadKm.takeIf { it > 0.05f }?.toDouble(),
                excludeAreas = listOfNotNull(
                    state.excludeLat?.let { lat ->
                        state.excludeLon?.let { lon ->
                            state.excludeRadiusKm.takeIf { it > 0.05f }?.let { radius ->
                                BridgeExcludeArea(lat, lon, radius.toDouble(), "Excluded area")
                            }
                        }
                    }
                )
            )
        )

        calculateJob?.cancel()
        val job = viewModelScope.launch {
            try {
                val bounds = RelayBridgeEngine.computeBridgeBounds(params)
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
                cachedGrid = grid
                liveResampleJob?.cancel()
                _uiState.update {
                    it.copy(statusNote = "Computing bidirectional TX/RX viewsheds & ranking bridge sites (${grid.tileCount} tiles)…")
                }

                val osm = OsmRfFeatures.fetchForBounds(
                    northLat = bounds[0],
                    southLat = bounds[1],
                    westLon = bounds[2],
                    eastLon = bounds[3]
                )
                val mask = LandWaterMask(
                    grid = grid,
                    extraWaterPolygons = osm.waterPolygons,
                    roads = osm.roads
                )
                val result = withContext(Dispatchers.Default) {
                    RelayBridgeEngine.computeBridgeAnalysisSuspend(params, grid, mask)
                }.let { computed ->
                    computed.copy(
                        siteFilterNote = listOf(computed.siteFilterNote, osm.sourceNote)
                            .filter { it.isNotBlank() }
                            .joinToString(" • ")
                    )
                }

                _uiState.update { current ->
                    val base = current.copy(
                        isCalculating = false,
                        statusNote = null,
                        errorMessage = null,
                        txGroundElevationMeters = result.txGroundElevationMeters,
                        rxGroundElevationMeters = result.rxGroundElevationMeters,
                        currentResult = result,
                        isViewshedStale = false,
                        liveDirectHop = result.directBaseline,
                        isLiveProfileLoading = false,
                        liveProfileError = null,
                        activeDrawerTab = if (result.topCandidates.isNotEmpty()) {
                            BridgeDrawerTab.RESULTS
                        } else {
                            current.activeDrawerTab
                        },
                        profileMode = if (result.topCandidates.isNotEmpty()) {
                            BridgeProfileMode.RELAY
                        } else {
                            BridgeProfileMode.DIRECT
                        },
                        scrubbedProfileSample = null,
                        selectedCandidateIndex = 0,
                        selectedObstructionId = null
                    )
                    syncSuggestedFixes(base, resetSelectionToTop = true)
                }
            } catch (ce: CancellationException) {
                _uiState.update { it.copy(isCalculating = false, statusNote = null) }
                throw ce
            }
        }
        calculateJob = job
        coordinator.registerJob(JOB_CALCULATE, job)
    }

    fun applyNodeHandoffForEndpoint(
        target: BridgePlacementTarget,
        node: MeshNode,
        autoSolveIfReady: Boolean = true
    ): Boolean {
        val lat = node.latitude ?: return false
        val lon = node.longitude ?: return false
        if (!node.hasValidGps) return false

        val preset = RfWorkspaceCoordinator.deriveNodeRfPreset(node)
        val label = "${node.displayShortName} (${node.displayLongName})"

        calculateJob?.cancel()
        liveResampleJob?.cancel()
        liveDirectProfileJob?.cancel()

        _uiState.update { state ->
            when (target) {
                BridgePlacementTarget.TX -> {
                    val keepRx = (state.hasUserPositionedRx || state.rxNode != null) &&
                        state.rxNode?.stableKey != node.stableKey
                    val nextRxFollowMe = if (keepRx) state.isRxFollowMeEnabled else false
                    state.copy(
                        txLat = lat,
                        txLon = lon,
                        txLabel = label,
                        txNode = node,
                        txConfigLocked = node.isConfigLocked,
                        isTxFollowMeEnabled = false,
                        txGroundElevationMeters = null,
                        txAntennaHeightMeters = preset.mastHeightMeters,
                        txPowerDbm = preset.txPowerDbm,
                        txAntennaGainDbi = preset.antennaGainDbi,
                        txSensitivityDbm = preset.sensitivityDbm,
                        modemPreset = node.modemPreset?.trim()?.takeIf { p -> p.isNotEmpty() } ?: state.modemPreset,
                        hasUserPositionedTx = true,
                        rxLat = if (keepRx) state.rxLat else null,
                        rxLon = if (keepRx) state.rxLon else null,
                        rxLabel = if (keepRx) state.rxLabel else "Unset",
                        rxNode = if (keepRx) state.rxNode else null,
                        rxConfigLocked = if (keepRx) state.rxConfigLocked else false,
                        isRxFollowMeEnabled = nextRxFollowMe,
                        isRibbonPreviewEnabled = if (nextRxFollowMe) state.isRibbonPreviewEnabled else false,
                        rxGroundElevationMeters = if (keepRx) state.rxGroundElevationMeters else null,
                        hasUserPositionedRx = if (keepRx) state.hasUserPositionedRx else false,
                        placementMode = PinPlacementMode.NONE,
                        currentResult = null,
                        isViewshedStale = false,
                        liveDirectHop = null,
                        selectedObstructionId = null,
                        scrubbedProfileSample = null,
                        errorMessage = null
                    )
                }
                BridgePlacementTarget.RX -> {
                    val keepTx = (state.hasUserPositionedTx || state.txNode != null) &&
                        state.txNode?.stableKey != node.stableKey
                    val nextTxFollowMe = if (keepTx) state.isTxFollowMeEnabled else false
                    state.copy(
                        rxLat = lat,
                        rxLon = lon,
                        rxLabel = label,
                        rxNode = node,
                        rxConfigLocked = node.isConfigLocked,
                        isRxFollowMeEnabled = false,
                        rxGroundElevationMeters = null,
                        rxAntennaHeightMeters = preset.mastHeightMeters,
                        rxPowerDbm = preset.txPowerDbm,
                        rxAntennaGainDbi = preset.antennaGainDbi,
                        rxSensitivityDbm = preset.sensitivityDbm,
                        modemPreset = node.modemPreset?.trim()?.takeIf { p -> p.isNotEmpty() } ?: state.modemPreset,
                        hasUserPositionedRx = true,
                        txLat = if (keepTx) state.txLat else null,
                        txLon = if (keepTx) state.txLon else null,
                        txLabel = if (keepTx) state.txLabel else "Unset",
                        txNode = if (keepTx) state.txNode else null,
                        txConfigLocked = if (keepTx) state.txConfigLocked else false,
                        isTxFollowMeEnabled = nextTxFollowMe,
                        isRibbonPreviewEnabled = if (nextTxFollowMe) state.isRibbonPreviewEnabled else false,
                        txGroundElevationMeters = if (keepTx) state.txGroundElevationMeters else null,
                        hasUserPositionedTx = if (keepTx) state.hasUserPositionedTx else false,
                        placementMode = PinPlacementMode.NONE,
                        currentResult = null,
                        isViewshedStale = false,
                        liveDirectHop = null,
                        selectedObstructionId = null,
                        scrubbedProfileSample = null,
                        errorMessage = null
                    )
                }
            }
        }

        coordinator.recordHandoff(node, WorkspaceMode.BRIDGE)
        when (target) {
            BridgePlacementTarget.TX -> sampleTxElevation(lat, lon)
            BridgePlacementTarget.RX -> sampleRxElevation(lat, lon)
        }

        val updated = _uiState.value
        val shouldSolve = autoSolveIfReady &&
            updated.areBothEndpointsSet &&
            (updated.directDistanceKm ?: 0.0) >= 0.25

        if (shouldSolve) {
            calculateBridge()
        } else {
            viewportHolder.requestCenterFocus(lat, lon, minZoom = 11.0)
            if (updated.areBothEndpointsSet) {
                scheduleLiveDirectProfile(delayMs = 0L)
            }
        }
        refreshLiveFresnelRibbonIfNeeded(forceImmediate = true)
        publishStudySession()
        return true
    }

    fun cancelActiveCalculations() {
        calculateJob?.cancel()
        liveResampleJob?.cancel()
        liveDirectProfileJob?.cancel()
        ribbonJob?.cancel()
        txElevJob?.cancel()
        rxElevJob?.cancel()
        coordinator.cancelJobsWithPrefix("bridge_")
        _uiState.update {
            it.copy(
                isCalculating = false,
                isLiveProfileLoading = false,
                isTxElevLoading = false,
                isRxElevLoading = false,
                statusNote = null
            )
        }
    }

    fun toggleTopBarExpanded() {
        _uiState.update { it.copy(isTopBarExpanded = !it.isTopBarExpanded) }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null, isOfflineTileMissingError = false) }
    }

    fun toggleFixSelection(fixId: String) {
        _uiState.update { state ->
            val fix = state.suggestedFixes.firstOrNull { it.id == fixId } ?: return@update state
            val nextSelection = if (fixId in state.selectedFixIds) {
                state.selectedFixIds - fixId
            } else {
                val filtered = when (fix.action) {
                    is FixAction.ChangeModemPreset -> state.selectedFixIds.filterNot { id ->
                        state.suggestedFixes.firstOrNull { it.id == id }?.action is FixAction.ChangeModemPreset
                    }.toSet()
                    is FixAction.DeployRelayCandidate -> state.selectedFixIds.filterNot { id ->
                        state.suggestedFixes.firstOrNull { it.id == id }?.action is FixAction.DeployRelayCandidate
                    }.toSet()
                    else -> state.selectedFixIds
                }
                filtered + fixId
            }
            val selectedRelayFix = state.suggestedFixes.firstOrNull {
                it.id in nextSelection && it.action is FixAction.DeployRelayCandidate
            }?.action as? FixAction.DeployRelayCandidate
            state.copy(
                selectedFixIds = nextSelection,
                previewCandidateIndex = selectedRelayFix?.candidateIndex,
                selectedCandidateIndex = selectedRelayFix?.candidateIndex ?: state.selectedCandidateIndex
            )
        }
    }

    fun applySingleFix(fixId: String) {
        val state = _uiState.value
        if (state.suggestedFixes.none { it.id == fixId }) return
        applyFixesInternal(setOf(fixId))
    }

    fun applySelectedFixes() {
        val state = _uiState.value
        if (state.selectedFixIds.isEmpty()) return
        applyFixesInternal(state.selectedFixIds)
    }

    fun undoLastAppliedFix() {
        val snap = lastSnapshot ?: return
        lastSnapshot = null
        liveResampleJob?.cancel()
        _uiState.update { state ->
            state.copy(
                txAntennaHeightMeters = snap.txAntennaHeightMeters,
                rxAntennaHeightMeters = snap.rxAntennaHeightMeters,
                relayAntennaHeightMeters = snap.relayAntennaHeightMeters,
                txPowerDbm = snap.txPowerDbm,
                txAntennaGainDbi = snap.txAntennaGainDbi,
                txSensitivityDbm = snap.txSensitivityDbm,
                rxPowerDbm = snap.rxPowerDbm,
                rxAntennaGainDbi = snap.rxAntennaGainDbi,
                rxSensitivityDbm = snap.rxSensitivityDbm,
                relayPowerDbm = snap.relayPowerDbm,
                relayAntennaGainDbi = snap.relayAntennaGainDbi,
                relaySensitivityDbm = snap.relaySensitivityDbm,
                modemPreset = snap.modemPreset,
                selectedCandidateIndex = snap.selectedCandidateIndex,
                previewCandidateIndex = snap.previewCandidateIndex,
                deployedRelayCandidate = snap.deployedRelayCandidate,
                profileMode = snap.profileMode,
                currentResult = snap.currentResult,
                liveDirectHop = snap.liveDirectHop,
                isViewshedStale = snap.isViewshedStale,
                suggestedFixes = snap.suggestedFixes,
                selectedFixIds = snap.selectedFixIds,
                canUndoLastFix = false,
                appliedFixSummary = null
            )
        }
        publishStudySession()
    }

    internal fun setBridgeResultForTest(
        result: BridgeResult,
        txLocked: Boolean = _uiState.value.txConfigLocked,
        rxLocked: Boolean = _uiState.value.rxConfigLocked,
        modemPreset: String = _uiState.value.modemPreset
    ) {
        val params = result.params.copy(
            txConfigLocked = txLocked,
            rxConfigLocked = rxLocked
        )
        val syncedResult = result.copy(params = params)
        _uiState.update { state ->
            val base = state.copy(
                txLat = params.txLat,
                txLon = params.txLon,
                txLabel = params.txLabel,
                txNode = params.txNode,
                rxLat = params.rxLat,
                rxLon = params.rxLon,
                rxLabel = params.rxLabel,
                rxNode = params.rxNode,
                txAntennaHeightMeters = params.txAntennaHeightMeters.toFloat(),
                rxAntennaHeightMeters = params.rxAntennaHeightMeters.toFloat(),
                relayAntennaHeightMeters = params.relayAntennaHeightMeters.toFloat(),
                txPowerDbm = params.txPowerDbm.toFloat(),
                txAntennaGainDbi = params.antennaGainDbi.toFloat(),
                txSensitivityDbm = params.sensitivityDbm.toFloat(),
                rxPowerDbm = params.rxPowerDbm.toFloat(),
                rxAntennaGainDbi = params.rxAntennaGainDbi.toFloat(),
                rxSensitivityDbm = params.rxSensitivityDbm.toFloat(),
                relayPowerDbm = params.relayPowerDbm.toFloat(),
                relayAntennaGainDbi = params.relayAntennaGainDbi.toFloat(),
                relaySensitivityDbm = params.relaySensitivityDbm.toFloat(),
                txConfigLocked = txLocked,
                rxConfigLocked = rxLocked,
                modemPreset = modemPreset,
                currentResult = syncedResult,
                liveDirectHop = syncedResult.directBaseline,
                isViewshedStale = false,
                hasUserPositionedTx = true,
                hasUserPositionedRx = true
            )
            syncSuggestedFixes(base, resetSelectionToTop = true)
        }
    }

    private fun applyFixesInternal(fixIdsToApply: Set<String>) {
        val current = _uiState.value
        val toApply = current.suggestedFixes.filter { it.id in fixIdsToApply }
        if (toApply.isEmpty()) return

        lastSnapshot = PreApplyBridgeSnapshot(
            txAntennaHeightMeters = current.txAntennaHeightMeters,
            rxAntennaHeightMeters = current.rxAntennaHeightMeters,
            relayAntennaHeightMeters = current.relayAntennaHeightMeters,
            txPowerDbm = current.txPowerDbm,
            txAntennaGainDbi = current.txAntennaGainDbi,
            txSensitivityDbm = current.txSensitivityDbm,
            rxPowerDbm = current.rxPowerDbm,
            rxAntennaGainDbi = current.rxAntennaGainDbi,
            rxSensitivityDbm = current.rxSensitivityDbm,
            relayPowerDbm = current.relayPowerDbm,
            relayAntennaGainDbi = current.relayAntennaGainDbi,
            relaySensitivityDbm = current.relaySensitivityDbm,
            modemPreset = current.modemPreset,
            selectedCandidateIndex = current.selectedCandidateIndex,
            previewCandidateIndex = current.previewCandidateIndex,
            deployedRelayCandidate = current.deployedRelayCandidate,
            profileMode = current.profileMode,
            currentResult = current.currentResult,
            liveDirectHop = current.liveDirectHop,
            isViewshedStale = current.isViewshedStale,
            suggestedFixes = current.suggestedFixes,
            selectedFixIds = current.selectedFixIds
        )

        var nextTxH = current.txAntennaHeightMeters
        var nextRxH = current.rxAntennaHeightMeters
        var nextTxPower = current.txPowerDbm
        var nextTxGain = current.txAntennaGainDbi
        var nextTxSens = current.txSensitivityDbm
        var nextRxPower = current.rxPowerDbm
        var nextRxGain = current.rxAntennaGainDbi
        var nextRxSens = current.rxSensitivityDbm
        var nextRelaySens = current.relaySensitivityDbm
        var nextModemPreset = current.modemPreset
        var nextCandidateIdx = current.selectedCandidateIndex
        var nextDeployedRelay = current.deployedRelayCandidate
        var nextProfileMode = current.profileMode

        toApply.forEach { fix ->
            when (val action = fix.action) {
                is FixAction.UpdateTxMastAgl -> if (!current.txConfigLocked) {
                    nextTxH = action.newHeightMeters.toFloat().coerceIn(1f, 60f)
                }
                is FixAction.UpdateRxMastAgl -> if (!current.rxConfigLocked) {
                    nextRxH = action.newHeightMeters.toFloat().coerceIn(1f, 60f)
                }
                is FixAction.UpdateTxRf -> if (!current.txConfigLocked) {
                    action.txPowerDbm?.let {
                        nextTxPower = it.toFloat().coerceIn(
                            us.lemesh.nodedb.data.HardwarePowerDefaults.MIN_TX_POWER_DBM,
                            us.lemesh.nodedb.data.HardwarePowerDefaults.MAX_TX_POWER_DBM
                        )
                    }
                    action.antennaGainDbi?.let { nextTxGain = it.toFloat().coerceIn(0f, 15f) }
                    action.sensitivityDbm?.let { nextTxSens = it.toFloat().coerceIn(-140f, -100f) }
                }
                is FixAction.UpdateRxRf -> if (!current.rxConfigLocked) {
                    action.txPowerDbm?.let {
                        nextRxPower = it.toFloat().coerceIn(
                            us.lemesh.nodedb.data.HardwarePowerDefaults.MIN_TX_POWER_DBM,
                            us.lemesh.nodedb.data.HardwarePowerDefaults.MAX_TX_POWER_DBM
                        )
                    }
                    action.antennaGainDbi?.let { nextRxGain = it.toFloat().coerceIn(0f, 15f) }
                    action.sensitivityDbm?.let { nextRxSens = it.toFloat().coerceIn(-140f, -100f) }
                }
                is FixAction.DeployRelayCandidate -> {
                    nextCandidateIdx = action.candidateIndex.coerceAtLeast(0)
                    nextDeployedRelay = action.candidate
                    nextProfileMode = BridgeProfileMode.RELAY
                }
                is FixAction.ChangeModemPreset -> {
                    nextModemPreset = action.presetName
                    val sensF = action.sensitivityDbm.toFloat().coerceIn(-140f, -100f)
                    nextTxSens = sensF
                    nextRxSens = sensF
                    nextRelaySens = sensF
                }
            }
        }

        val projection = current.currentResult?.let {
            RelayBridgeEngine.computeCombinedProjection(it, toApply)
        }
        val summary = if (toApply.size == 1) {
            "Applied ${toApply.first().title}" +
                (projection?.let { String.format(Locale.US, " (%+.1f dB)", it.totalGainDb) }.orEmpty())
        } else {
            "Applied ${toApply.size} fixes" +
                (projection?.let { String.format(Locale.US, " (%+.1f dB)", it.totalGainDb) }.orEmpty())
        }

        val updatedResult = current.currentResult?.let { res ->
            res.copy(
                params = res.params.copy(
                    txAntennaHeightMeters = nextTxH.toDouble(),
                    rxAntennaHeightMeters = nextRxH.toDouble(),
                    txPowerDbm = nextTxPower.toDouble(),
                    antennaGainDbi = nextTxGain.toDouble(),
                    sensitivityDbm = nextTxSens.toDouble(),
                    rxPowerDbm = nextRxPower.toDouble(),
                    rxAntennaGainDbi = nextRxGain.toDouble(),
                    rxSensitivityDbm = nextRxSens.toDouble(),
                    relaySensitivityDbm = nextRelaySens.toDouble(),
                    txConfigLocked = current.txConfigLocked,
                    rxConfigLocked = current.rxConfigLocked
                )
            )
        }

        _uiState.update { state ->
            val next = state.copy(
                txAntennaHeightMeters = nextTxH,
                rxAntennaHeightMeters = nextRxH,
                txPowerDbm = nextTxPower,
                txAntennaGainDbi = nextTxGain,
                txSensitivityDbm = nextTxSens,
                rxPowerDbm = nextRxPower,
                rxAntennaGainDbi = nextRxGain,
                rxSensitivityDbm = nextRxSens,
                relaySensitivityDbm = nextRelaySens,
                modemPreset = nextModemPreset,
                selectedCandidateIndex = nextCandidateIdx,
                previewCandidateIndex = null,
                deployedRelayCandidate = nextDeployedRelay,
                profileMode = nextProfileMode,
                currentResult = updatedResult,
                isViewshedStale = updatedResult != null && (cachedGrid ?: cachedCorridorGrid) == null,
                selectedFixIds = emptySet(),
                canUndoLastFix = true,
                appliedFixEventNonce = state.appliedFixEventNonce + 1L,
                appliedFixSummary = summary
            )
            syncSuggestedFixes(next, resetSelectionToTop = false)
        }
        if ((cachedGrid ?: cachedCorridorGrid) != null) {
            scheduleLiveHopResample()
        }
        publishStudySession()
    }

    private fun syncSuggestedFixes(state: BridgeUiState, resetSelectionToTop: Boolean): BridgeUiState {
        val result = state.currentResult ?: return state.copy(
            suggestedFixes = emptyList(),
            selectedFixIds = emptySet(),
            previewCandidateIndex = null
        )
        val syncedResult = result.copy(
            params = result.params.copy(
                txConfigLocked = state.txConfigLocked,
                rxConfigLocked = state.rxConfigLocked
            )
        )
        val fixes = RelayBridgeEngine.generateFixOptions(
            result = syncedResult,
            currentModemPreset = state.modemPreset
        )
        val validIds = fixes.map { it.id }.toSet()
        val nextSelection = if (resetSelectionToTop) {
            fixes.firstOrNull()?.let { setOf(it.id) } ?: emptySet()
        } else {
            state.selectedFixIds.filterTo(mutableSetOf()) { it in validIds }
        }
        val selectedRelayFix = fixes.firstOrNull {
            it.id in nextSelection && it.action is FixAction.DeployRelayCandidate
        }?.action as? FixAction.DeployRelayCandidate
        return state.copy(
            currentResult = syncedResult,
            suggestedFixes = fixes,
            selectedFixIds = nextSelection,
            previewCandidateIndex = selectedRelayFix?.candidateIndex,
            selectedCandidateIndex = selectedRelayFix?.candidateIndex ?: state.selectedCandidateIndex
        )
    }

    private companion object {
        const val JOB_TX_ELEV = "bridge_transient_tx_elev"
        const val JOB_RX_ELEV = "bridge_transient_rx_elev"
        const val JOB_LIVE_PROFILE = "bridge_transient_live_profile"
        const val JOB_LIVE_RIBBON = "bridge_transient_live_ribbon"
        const val JOB_RESAMPLE = "bridge_transient_resample"
        const val JOB_CALCULATE = "bridge_calculate"
        const val FOLLOW_ME_MIN_DISTANCE_METERS = 50.0
        const val FOLLOW_ME_MIN_INTERVAL_MS = 5_000L
        const val LIVE_RIBBON_MIN_DISTANCE_METERS = 35.0
        const val LIVE_RIBBON_MIN_INTERVAL_MS = 4_000L
    }
}
