package us.lemesh.nodedb.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.map
import us.lemesh.nodedb.data.BleSyncUiState
import us.lemesh.nodedb.data.AggregateCoverageEngine
import us.lemesh.nodedb.data.AggregateCoverageParams
import us.lemesh.nodedb.data.AggregateCoverageResult
import us.lemesh.nodedb.data.BatteryChemistry
import us.lemesh.nodedb.data.ConnectedRadioRfProfile
import us.lemesh.nodedb.data.CustomNodeStore
import us.lemesh.nodedb.data.CustomNodeStoreData
import us.lemesh.nodedb.data.DecodedChannelSetUrl
import us.lemesh.nodedb.data.DecodedTraceroute
import us.lemesh.nodedb.data.DeviceLocationResolver
import us.lemesh.nodedb.data.DirectRfLink
import us.lemesh.nodedb.data.DirectedNeighborEdgeUi
import us.lemesh.nodedb.data.DriveTestPingInterval
import us.lemesh.nodedb.data.ElevationRepository
import us.lemesh.nodedb.data.FadeMarginPreset
import us.lemesh.nodedb.data.FavoriteWatchdogConfig
import us.lemesh.nodedb.data.FirehoseCategory
import us.lemesh.nodedb.data.FirehoseFilterState
import us.lemesh.nodedb.data.FirmwareLogLine
import us.lemesh.nodedb.data.HardwarePowerDefaults
import us.lemesh.nodedb.data.HopFilter
import us.lemesh.nodedb.data.LinkDiagnosticSummary
import us.lemesh.nodedb.data.LiveMeshSyncRepository
import us.lemesh.nodedb.data.LivePacketEvent
import us.lemesh.nodedb.data.LiveTelemetryUpdate
import us.lemesh.nodedb.data.LiveTravelTelemetry
import us.lemesh.nodedb.data.LocationTrackingMode
import us.lemesh.nodedb.data.LoraBenchConfig
import us.lemesh.nodedb.data.LosAnalysisResult
import us.lemesh.nodedb.data.LosAnalyzer
import us.lemesh.nodedb.data.LosElevationSource
import us.lemesh.nodedb.data.LosEndpoint
import us.lemesh.nodedb.data.MapStylePrefsRepository
import us.lemesh.nodedb.data.MeasuredOverAirLink
import us.lemesh.nodedb.data.MeshAppRuntime
import us.lemesh.nodedb.data.MeshGeoUtils
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.MeshtasticBleParser
import us.lemesh.nodedb.data.MeshtasticBleRepository
import us.lemesh.nodedb.data.MeshtasticWireInspector
import us.lemesh.nodedb.ui.state.MapPinFilterMode
import us.lemesh.nodedb.data.NeighborLinkAsymmetry
import us.lemesh.nodedb.data.NodeChUtilPeakRow
import us.lemesh.nodedb.data.NodeColorPalette
import us.lemesh.nodedb.data.NodeDbParseResult
import us.lemesh.nodedb.data.NodeDbParser
import us.lemesh.nodedb.data.NodeMultiSampleAverages
import us.lemesh.nodedb.data.NodeOverride
import us.lemesh.nodedb.data.NodePersistenceRepository
import us.lemesh.nodedb.data.NodeTemplateEntity
import us.lemesh.nodedb.data.NodeTelemetryUiState
import us.lemesh.nodedb.data.NodeVoltageSampleRow
import us.lemesh.nodedb.data.OfflineDemPackManager
import us.lemesh.nodedb.data.OfflineTileMissingException
import us.lemesh.nodedb.data.OutreachContactConfig
import us.lemesh.nodedb.data.PersistedDatasetMeta
import us.lemesh.nodedb.data.ProfileDiffItem
import us.lemesh.nodedb.data.RadioProfileEntity
import us.lemesh.nodedb.data.RadioProfileSnapshot
import us.lemesh.nodedb.data.RangeTestConfig
import us.lemesh.nodedb.data.RangeTestState
import us.lemesh.nodedb.data.RelayBridgeEngine
import us.lemesh.nodedb.data.RemoteAdminUiState
import us.lemesh.nodedb.data.RfBenchStressState
import us.lemesh.nodedb.data.RfBenchStressTester
import us.lemesh.nodedb.data.RfEnvironmentStateHolder
import us.lemesh.nodedb.data.SignalFilter
import us.lemesh.nodedb.data.SolarHardwareConfig
import us.lemesh.nodedb.data.TelemetryHistoryRepository
import us.lemesh.nodedb.data.TelemetryPollType
import us.lemesh.nodedb.data.TelemetryPollUiState
import us.lemesh.nodedb.data.TelemetrySampleEntity
import us.lemesh.nodedb.data.TelemetryTimeframe
import us.lemesh.nodedb.data.TerrariumDemRepository
import us.lemesh.nodedb.data.TerrariumTileGrid
import us.lemesh.nodedb.data.TracerouteHaptics
import us.lemesh.nodedb.data.TracerouteRecordEntity
import us.lemesh.nodedb.ui.state.MapViewportStateHolder
import us.lemesh.nodedb.ui.state.NodeInventoryState
import us.lemesh.nodedb.ui.state.NodeInventoryStateHolder
import us.lemesh.nodedb.ui.state.OverlayContinuityMode
import us.lemesh.nodedb.ui.state.RfWorkspaceCoordinator
import us.lemesh.nodedb.ui.state.WorkspaceMode
import us.lemesh.nodedb.ui.theme.AccentPreset
import us.lemesh.nodedb.ui.theme.FlashIntensity
import us.lemesh.nodedb.ui.theme.ThemeMode
import org.meshtastic.proto.Config
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.osmdroid.util.GeoPoint
import java.io.File
import java.time.Instant
import java.util.Locale
import kotlin.math.abs

enum class MapBaseLayer(
    val displayName: String,
    val cartoStyleSlug: String? = null
) {
    DARK_MATTER("CARTO Dark Matter", "dark_all"),
    DARK_NO_LABELS("Dark (No Labels)", "dark_nolabels"),
    POSITRON("CARTO Positron", "light_all"),
    POSITRON_NO_LABELS("Positron (No Labels)", "light_nolabels"),
    VOYAGER("CARTO Voyager", "voyager"),
    VOYAGER_NO_LABELS("Voyager (No Labels)", "voyager_nolabels"),
    OSM_STANDARD("OSM Standard", null),
    OPEN_TOPO("OpenTopoMap", null),
    USGS_TOPO("USGS Topo", null),
    ESRI_SATELLITE("Esri Satellite", null),
    ESRI_HYBRID("Esri Hybrid", null),
    ESRI_TERRAIN_RELIEF("Esri Terrain Relief", null);

    val requiresCartoKey: Boolean
        get() = cartoStyleSlug != null
}

enum class MapBaseStyle(
    val label: String,
    val badgeCode: String
) {
    DARK_TACTICAL("Dark / Night", "DARK"),
    CLEAN_LIGHT("Clean Light", "LIGHT"),
    TOPO("Topo", "TOPO"),
    SATELLITE("Satellite", "SAT"),
    HYBRID("Hybrid", "HYBRID"),
    TERRAIN_RELIEF("Terrain Relief", "RELIEF"),
    DAYLIGHT_CRISP("Daylight Crisp", "DAY"),
    HIGH_CONTRAST("High Contrast", "OUTDR"),
    TACTICAL_MONO("Tactical Mono", "MONO");

    val isDarkStyle: Boolean
        get() = this == DARK_TACTICAL || this == TACTICAL_MONO

    val isDaylightStyle: Boolean
        get() = this == TOPO || this == DAYLIGHT_CRISP || this == CLEAN_LIGHT || this == HIGH_CONTRAST

    fun toBaseLayer(): MapBaseLayer = when (this) {
        DARK_TACTICAL -> MapBaseLayer.DARK_MATTER
        CLEAN_LIGHT -> MapBaseLayer.POSITRON
        TOPO -> MapBaseLayer.OPEN_TOPO
        SATELLITE -> MapBaseLayer.ESRI_SATELLITE
        HYBRID -> MapBaseLayer.ESRI_HYBRID
        TERRAIN_RELIEF -> MapBaseLayer.ESRI_TERRAIN_RELIEF
        DAYLIGHT_CRISP -> MapBaseLayer.VOYAGER
        HIGH_CONTRAST -> MapBaseLayer.USGS_TOPO
        TACTICAL_MONO -> MapBaseLayer.DARK_NO_LABELS
    }

    companion object {
        fun fromBaseLayer(layer: MapBaseLayer): MapBaseStyle = when (layer) {
            MapBaseLayer.OPEN_TOPO -> TOPO
            MapBaseLayer.USGS_TOPO -> HIGH_CONTRAST
            MapBaseLayer.ESRI_SATELLITE -> SATELLITE
            MapBaseLayer.ESRI_HYBRID -> HYBRID
            MapBaseLayer.ESRI_TERRAIN_RELIEF -> TERRAIN_RELIEF
            MapBaseLayer.POSITRON,
            MapBaseLayer.POSITRON_NO_LABELS -> CLEAN_LIGHT
            MapBaseLayer.VOYAGER,
            MapBaseLayer.VOYAGER_NO_LABELS,
            MapBaseLayer.OSM_STANDARD -> DAYLIGHT_CRISP
            MapBaseLayer.DARK_NO_LABELS -> TACTICAL_MONO
            MapBaseLayer.DARK_MATTER -> DARK_TACTICAL
        }
    }
}

data class NodeEditorDraft(
    val originalKey: String?,
    val isCreatingNew: Boolean,
    val isManual: Boolean,
    val isEdited: Boolean,
    val id: String,
    val num: Long?,
    val longName: String,
    val shortName: String,
    val latitudeText: String,
    val longitudeText: String,
    val altitudeText: String,
    val hwModelText: String,
    val roleText: String,
    val hopsAwayText: String,
    val viaMqtt: Boolean,
    val isFavorite: Boolean,
    val isSelf: Boolean,
    val snrText: String,
    val rssiText: String,
    val notesText: String,
    val customColorArgb: Int?,
    val maskLocationOnExport: Boolean = false,
    val isPickingCoordinateOnMap: Boolean = false,
    val groundElevationMeters: Double? = null,
    val antennaHeightFeetText: String = "",
    val txPowerDbmText: String = "",
    val antennaGainDbiText: String = "",
    val cableLossDbText: String = "",
    val modemPresetText: String = "",
    val isConfigLocked: Boolean = false,
    val avgCurrentDrawMa: Float = SolarHardwareConfig.DEFAULT_SANDBOX.avgCurrentDrawMa,
    val batteryCapacityMah: Int = SolarHardwareConfig.DEFAULT_SANDBOX.batteryCapacityMah,
    val solarPanelWatts: Float = SolarHardwareConfig.DEFAULT_SANDBOX.solarPanelWatts,
    val batteryChemistry: String = SolarHardwareConfig.DEFAULT_SANDBOX.batteryChemistry,
    val batteryNominalVoltage: Float = SolarHardwareConfig.DEFAULT_SANDBOX.batteryNominalVoltage,
    val panelTiltDegrees: Int = SolarHardwareConfig.DEFAULT_SANDBOX.panelTiltDegrees,
    val hasScreen: Boolean = false,
    val hasGps: Boolean = false
)

data class PendingNodeDbImport(
    val fileName: String,
    val jsonText: String,
    val incomingResult: NodeDbParseResult,
    val matchedExistingCount: Int,
    val newNodesCount: Int,
    val incomingRegularCount: Int,
    val incomingManualCount: Int
)

data class NodeMapUiState(
    val isLoading: Boolean = false,
    val hasLoadedFile: Boolean = false,
    val loadedFileName: String? = null,
    val errorMessage: String? = null,
    val allNodes: List<MeshNode> = emptyList(),
    val selfNode: MeshNode? = null,
    val totalCount: Int = 0,
    val plottedGpsCount: Int = 0,
    val rfCount: Int = 0,
    val mqttCount: Int = 0,
    val noGpsCount: Int = 0,
    val manualNodeCount: Int = 0,
    val editedNodeCount: Int = 0,
    val searchQuery: String = "",
    val showMqtt: Boolean = true,
    val showRfSightlines: Boolean = false,
    val favoritesOnly: Boolean = false,
    val active24hOnly: Boolean = false,
    val pinFilterMode: MapPinFilterMode = MapPinFilterMode.ALL,
    val selectedRoles: Set<String> = emptySet(),
    val baseLayer: MapBaseLayer = MapBaseLayer.DARK_MATTER,
    val selectedNode: MeshNode? = null,
    val showNoGpsSheet: Boolean = false,
    val noGpsSearchQuery: String = "",
    val fitBoundsRequestId: Long = 0L,
    val isAddNodeMode: Boolean = false,
    val editingDraft: NodeEditorDraft? = null,
    val isMeasureMode: Boolean = false,
    val measureAnchorA: MeshNode? = null,
    val measureAnchorB: MeshNode? = null,
    val showDirectLinksSheet: Boolean = false,
    val directLinksSortDescending: Boolean = true,
    val isLosMode: Boolean = false,
    val losPointA: LosEndpoint? = null,
    val losPointB: LosEndpoint? = null,
    val losTxHeightText: String = "2.0",
    val losRxHeightText: String = "2.0",
    val losFrequencyText: String = LosAnalyzer.DEFAULT_LORA_US_FREQ_MHZ.toString(),
    val losTxPowerText: String = "22",
    val losTxGainText: String = "3.0",
    val losRxGainText: String = "3.0",
    val losSensitivityText: String = "-130",
    val losCoordinates: List<Pair<Double, Double>> = emptyList(),
    val losElevations: List<Double> = emptyList(),
    val losElevationSource: LosElevationSource? = null,
    val losResult: LosAnalysisResult? = null,
    val losObservedDiagnostic: LinkDiagnosticSummary? = null,
    val isLosLoading: Boolean = false,
    val losErrorMessage: String? = null,
    val isLosOfflineTileMissing: Boolean = false,
    val isLosDrawerExpanded: Boolean = true,
    val sightlineFresnelResults: Map<String, LosAnalysisResult> = emptyMap(),
    val sightlineDiagnostics: Map<String, LinkDiagnosticSummary> = emptyMap(),
    val isSightlinesSolving: Boolean = false,
    val sightlinesSolvedCount: Int = 0,
    val sightlinesTotalCount: Int = 0,
    val isTopHeaderDismissed: Boolean = false,
    val isHudMinimized: Boolean = false,
    val isInitialCacheRestored: Boolean = false,
    val startupTargetLat: Double? = null,
    val startupTargetLon: Double? = null,
    val hasStartedStartupZoom: Boolean = false,
    val savedCameraLat: Double? = null,
    val savedCameraLon: Double? = null,
    val savedCameraZoom: Double? = null,
    val savedCameraBearingDeg: Float = 0f,
    val overlayContinuityMode: OverlayContinuityMode = OverlayContinuityMode.KEEP_NODEDB_WITH_RF,
    val fadeMarginPreset: FadeMarginPreset = FadeMarginPreset.WINTER_CLEAR,
    val isAggregateCoverageEnabled: Boolean = false,
    val aggregateCoverageRadiusKm: Int = 10,
    val aggregateCoverageMastMeters: Double = 10.0,
    val isAggregateCoverageLoading: Boolean = false,
    val aggregateCoverageProgressDone: Int = 0,
    val aggregateCoverageProgressTotal: Int = 0,
    val aggregateCoverageError: String? = null,
    val isAggregateOfflineTileMissing: Boolean = false,
    val aggregateCoverageResult: AggregateCoverageResult? = null,
    val isChUtilHeatmapEnabled: Boolean = false,
    val chUtilHeatmapMetric: ChUtilHeatmapMetric = ChUtilHeatmapMetric.CH_UTIL,
    val chUtilHeatmapTimeMode: ChUtilHeatmapTimeMode = ChUtilHeatmapTimeMode.LIVE,
    val chUtilPeak1hByNodeNum: Map<Int, NodeChUtilPeakRow> = emptyMap(),
    val isNeighborLinksEnabled: Boolean = false,
    val isTerrainGridEnabled: Boolean = false,
    val pendingImport: PendingNodeDbImport? = null
) {
    val hasDatasetOrCustomNodes: Boolean
        get() = hasLoadedFile || allNodes.isNotEmpty()
    val currentAggregateParams: AggregateCoverageParams
        get() = AggregateCoverageParams(
            radiusKm = aggregateCoverageRadiusKm,
            antennaHeightMeters = aggregateCoverageMastMeters,
            fadeMarginDb = fadeMarginPreset.fadeMarginDb
        )

    val availableRoles: List<String>
        get() = allNodes
            .mapNotNull { it.role?.trim()?.takeIf { role -> role.isNotEmpty() } }
            .distinct()
            .sorted()

    val filteredMapNodes: List<MeshNode>
        get() = NodeInventoryState.filterNodesForMap(
            allNodes = allNodes,
            showMqtt = showMqtt,
            favoritesOnly = favoritesOnly,
            active24hOnly = active24hOnly,
            searchQuery = searchQuery,
            selectedRoles = selectedRoles,
            pinFilterMode = pinFilterMode
        )

    val eligibleAggregateRfNodeCount: Int
        get() = filteredMapNodes.count { !it.viaMqtt }

    val isAggregateCoverageStale: Boolean
        get() {
            val result = aggregateCoverageResult ?: return false
            return result.signature != AggregateCoverageEngine.buildSignature(
                nodes = filteredMapNodes,
                params = currentAggregateParams
            )
        }

    val allNoGpsNodes: List<MeshNode>
        get() = allNodes.filter { !it.hasValidGps }

    val filteredNoGpsNodes: List<MeshNode>
        get() = NodeInventoryState.filterNodesWithoutGps(
            allNodes = allNodes,
            showMqtt = showMqtt,
            favoritesOnly = favoritesOnly,
            active24hOnly = active24hOnly,
            noGpsSearchQuery = noGpsSearchQuery,
            selectedRoles = selectedRoles,
            pinFilterMode = pinFilterMode
        )

    val directRfLinksWithGps: List<DirectRfLink>
        get() = NodeInventoryState.computeDirectRfLinks(
            allNodes = allNodes,
            selfNode = selfNode,
            sortDescending = directLinksSortDescending,
            sightlineFresnelResults = sightlineFresnelResults,
            sightlineDiagnostics = sightlineDiagnostics
        )
}

class NodeMapViewModel @JvmOverloads constructor(
    application: Application,
    val viewportHolder: MapViewportStateHolder = MapViewportStateHolder(),
    val inventoryHolder: NodeInventoryStateHolder = NodeInventoryStateHolder(),
    val coordinator: RfWorkspaceCoordinator = RfWorkspaceCoordinator(),
    val environmentHolder: RfEnvironmentStateHolder = RfEnvironmentStateHolder(),
    private val liveSyncRepository: LiveMeshSyncRepository? = null,
    private val bleRepository: MeshtasticBleRepository? = null,
    private val nodeRepository: NodePersistenceRepository = MeshAppRuntime.get(application).nodePersistenceRepository,
    private val mapStylePrefsRepository: MapStylePrefsRepository = MeshAppRuntime.get(application).mapStylePrefsRepository,
    private val notificationPrefsRepo: us.lemesh.nodedb.data.NotificationPrefsRepository? = runCatching {
        MeshAppRuntime.get(application).notificationPrefsRepository
    }.getOrNull()
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(NodeMapUiState())
    val uiState: StateFlow<NodeMapUiState> = _uiState.asStateFlow()

    private val _selectedMapStyle = MutableStateFlow(
        MapBaseStyle.fromBaseLayer(viewportHolder.state.value.baseLayer)
    )
    val selectedMapStyle: StateFlow<MapBaseStyle> = _selectedMapStyle.asStateFlow()

    val previousMapStyle: StateFlow<MapBaseStyle> = mapStylePrefsRepository.previousStyle

    val showZoomButtons: StateFlow<Boolean> = mapStylePrefsRepository.showZoomButtons

    fun setShowZoomButtons(enabled: Boolean) {
        mapStylePrefsRepository.setShowZoomButtons(enabled)
    }

    fun toggleShowZoomButtons() {
        mapStylePrefsRepository.setShowZoomButtons(!mapStylePrefsRepository.showZoomButtons.value)
    }

    private val emptyWatchdogConfig = MutableStateFlow(FavoriteWatchdogConfig())

    val favoriteWatchdogConfig: StateFlow<FavoriteWatchdogConfig> =
        notificationPrefsRepo?.favoriteWatchdogConfig ?: emptyWatchdogConfig.asStateFlow()

    fun setWatchdogEnabled(enabled: Boolean) {
        notificationPrefsRepo?.setWatchdogEnabled(enabled)
    }

    fun setWatchdogOverdueMinutes(minutes: Int) {
        notificationPrefsRepo?.setWatchdogOverdueMinutes(minutes)
    }

    fun setWatchdogLowVoltageEnabled(enabled: Boolean) {
        notificationPrefsRepo?.setWatchdogLowVoltageEnabled(enabled)
    }

    fun setWatchdogLowPackVoltageVolts(volts: Float) {
        notificationPrefsRepo?.setWatchdogLowPackVoltageVolts(volts)
    }

    fun setWatchdogHighChUtilEnabled(enabled: Boolean) {
        notificationPrefsRepo?.setWatchdogHighChUtilEnabled(enabled)
    }

    fun setWatchdogLowBatteryEnabled(enabled: Boolean) {
        notificationPrefsRepo?.setWatchdogLowBatteryEnabled(enabled)
    }

    fun setWatchdogLowBatteryPercent(percent: Int) {
        notificationPrefsRepo?.setWatchdogLowBatteryPercent(percent)
    }

    fun setWatchdogTemperatureEnabled(enabled: Boolean) {
        notificationPrefsRepo?.setWatchdogTemperatureEnabled(enabled)
    }

    @Volatile
    private var hasUserChangedBaseLayer: Boolean = false

    @Volatile
    private var hasUserChangedRfOnlyFilter: Boolean = false

    @Volatile
    private var hasUserChangedFavoritesFilter: Boolean = false

    @Volatile
    private var hasUserChangedActive24hFilter: Boolean = false

    private val emptyFirehose = MutableStateFlow<List<LivePacketEvent>>(emptyList())
    private val emptyFirmwareLogs = MutableStateFlow<List<FirmwareLogLine>>(emptyList())
    private val emptyTimestamp = MutableStateFlow<Long?>(null)
    private val emptyLiveNodeLastHeard = MutableStateFlow<Map<Int, Long>>(emptyMap())
    private val emptyTraceroutes = MutableStateFlow<List<DecodedTraceroute>>(emptyList())
    private val emptyActiveTraceroute = MutableStateFlow<DecodedTraceroute?>(null)
    private val emptyPendingTracerouteTarget = MutableStateFlow<Int?>(null)
    private val emptyTelemetryPollState = MutableStateFlow(TelemetryPollUiState())
    private val emptyRangeTestState = MutableStateFlow(RangeTestState())
    private val emptyProfileSnapshot = MutableStateFlow(RadioProfileSnapshot())
    private val emptyRemoteAdminState = MutableStateFlow(RemoteAdminUiState())
    private val emptyDirectedNeighborEdges = MutableStateFlow<List<DirectedNeighborEdgeUi>>(emptyList())
    private val emptySavedRadioProfiles = MutableStateFlow<List<RadioProfileEntity>>(emptyList())

    val packetFirehose: StateFlow<List<LivePacketEvent>> =
        bleRepository?.packetFirehose ?: emptyFirehose.asStateFlow()

    private val _firehoseFilterState = MutableStateFlow(FirehoseFilterState())
    val firehoseFilterState: StateFlow<FirehoseFilterState> = _firehoseFilterState.asStateFlow()

    val filteredPacketFirehose: StateFlow<List<LivePacketEvent>> = combine(
        packetFirehose,
        _uiState,
        _firehoseFilterState
    ) { packets, mapState, filter ->
        MeshtasticWireInspector.filterPackets(
            packets = packets,
            filter = filter,
            allNodes = mapState.allNodes
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = emptyList()
    )

    val firmwareLogs: StateFlow<List<FirmwareLogLine>> =
        bleRepository?.firmwareLogs ?: emptyFirmwareLogs.asStateFlow()

    val lastPacketTimestampMs: StateFlow<Long?> =
        bleRepository?.lastPacketTimestampMs ?: emptyTimestamp.asStateFlow()

    val bleLiveNodeLastHeardMs: StateFlow<Map<Int, Long>> =
        bleRepository?.liveNodeLastHeardMs ?: emptyLiveNodeLastHeard.asStateFlow()

    val directedNeighborEdges: StateFlow<List<DirectedNeighborEdgeUi>> = runCatching {
        MeshAppRuntime.get(application).rfPlannerDatabase.neighborEdgeDao()
            .observeAllEdges()
            .map { NeighborLinkAsymmetry.evaluate(it) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = emptyList()
            )
    }.getOrElse { emptyDirectedNeighborEdges.asStateFlow() }

    private val emptyTracerouteRecords = MutableStateFlow<List<TracerouteRecordEntity>>(emptyList())

    val tracerouteHistoryRecords: StateFlow<List<TracerouteRecordEntity>> = runCatching {
        MeshAppRuntime.get(application).rfPlannerDatabase.tracerouteRecordDao()
            .observeRecentRecords(limit = 100)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = emptyList()
            )
    }.getOrElse { emptyTracerouteRecords.asStateFlow() }

    private val persistedTraceroutes: StateFlow<List<DecodedTraceroute>> =
        tracerouteHistoryRecords
            .map { rows -> rows.filter { it.isComplete }.mapNotNull { it.toDecodedTraceroute() } }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = emptyList()
            )

    val traceroutes: StateFlow<List<DecodedTraceroute>> = combine(
        bleRepository?.traceroutes ?: emptyTraceroutes.asStateFlow(),
        persistedTraceroutes
    ) { liveList, dbList ->
        if (dbList.isEmpty()) liveList
        else (liveList + dbList)
            .distinctBy { Triple(it.packetId, it.requesterNodeNum, it.responderNodeNum) }
            .sortedByDescending { it.timestampMs }
            .take(50)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = emptyList()
    )

    val activeTraceroute: StateFlow<DecodedTraceroute?> =
        bleRepository?.activeTraceroute ?: emptyActiveTraceroute.asStateFlow()

    val pendingTracerouteTargetNum: StateFlow<Int?> =
        bleRepository?.pendingTracerouteTargetNum ?: emptyPendingTracerouteTarget.asStateFlow()

    private val _tracerouteCooldownRemainingSec = MutableStateFlow(0)
    val tracerouteCooldownRemainingSec: StateFlow<Int> = _tracerouteCooldownRemainingSec.asStateFlow()
    private var tracerouteCooldownJob: Job? = null
    @Volatile
    internal var tracerouteCooldownTickMs: Long = 1_000L

    private val _activeTraceroutePopup = MutableStateFlow<TracerouteRecordEntity?>(null)
    val activeTraceroutePopup: StateFlow<TracerouteRecordEntity?> = _activeTraceroutePopup.asStateFlow()

    val telemetryPollState: StateFlow<TelemetryPollUiState> =
        bleRepository?.telemetryPollState ?: emptyTelemetryPollState.asStateFlow()

    val isPollingDevice: StateFlow<Boolean> = telemetryPollState
        .map { it.isPollingDevice }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = false
        )

    val isPollingEnvironment: StateFlow<Boolean> = telemetryPollState
        .map { it.isPollingEnvironment }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = false
        )

    val isPollingNoiseFloor: StateFlow<Boolean> = telemetryPollState
        .map { it.isPollingNoiseFloor }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = false
        )

    val rangeTestState: StateFlow<RangeTestState> =
        bleRepository?.rangeTestState ?: emptyRangeTestState.asStateFlow()

    val localProfileSnapshot: StateFlow<RadioProfileSnapshot> =
        bleRepository?.localProfileSnapshot ?: emptyProfileSnapshot.asStateFlow()

    val meshWaypoints: StateFlow<List<us.lemesh.nodedb.data.MeshWaypoint>> =
        MeshAppRuntime.get(application).waypointRepository.waypoints

    val remoteAdminState: StateFlow<RemoteAdminUiState> =
        bleRepository?.remoteAdminState ?: emptyRemoteAdminState.asStateFlow()

    val savedRadioProfiles: StateFlow<List<RadioProfileEntity>> = runCatching {
        MeshAppRuntime.get(application).rfPlannerDatabase.radioProfileDao()
            .observeAllProfiles()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = emptyList()
            )
    }.getOrElse { emptySavedRadioProfiles.asStateFlow() }

    private val emptyNodeTemplates = MutableStateFlow<List<NodeTemplateEntity>>(emptyList())

    val nodeTemplates: StateFlow<List<NodeTemplateEntity>> = runCatching {
        MeshAppRuntime.get(application).rfPlannerDatabase.nodeTemplateDao()
            .observeAllTemplates()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = emptyList()
            )
    }.getOrElse { emptyNodeTemplates.asStateFlow() }

    fun saveNodeTemplate(template: NodeTemplateEntity, onSaved: (Long) -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            val insertedId = runCatching {
                MeshAppRuntime.get(getApplication()).rfPlannerDatabase.nodeTemplateDao().insertTemplate(
                    template.copy(
                        name = template.name.trim().ifEmpty { "Site Preset" },
                        txPowerDbm = template.txPowerDbm.coerceIn(
                            HardwarePowerDefaults.MIN_TX_POWER_DBM.toDouble(),
                            HardwarePowerDefaults.MAX_TX_POWER_DBM.toDouble()
                        ),
                        mastHeightFeet = template.mastHeightFeet.coerceIn(
                            HardwarePowerDefaults.MIN_MAST_HEIGHT_FT.toDouble(),
                            HardwarePowerDefaults.MAX_MAST_HEIGHT_FT.toDouble()
                        ),
                        antennaGainDbi = template.antennaGainDbi.coerceIn(
                            HardwarePowerDefaults.MIN_ANTENNA_GAIN_DBI.toDouble(),
                            HardwarePowerDefaults.MAX_ANTENNA_GAIN_DBI.toDouble()
                        ),
                        cableLossDb = template.cableLossDb.coerceIn(
                            HardwarePowerDefaults.MIN_CABLE_LOSS_DB.toDouble(),
                            HardwarePowerDefaults.MAX_CABLE_LOSS_DB.toDouble()
                        ),
                        createdAtMs = System.currentTimeMillis()
                    )
                )
            }.getOrDefault(0L)
            withContext(Dispatchers.Main) { onSaved(insertedId) }
        }
    }

    fun deleteNodeTemplate(templateId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                MeshAppRuntime.get(getApplication()).rfPlannerDatabase.nodeTemplateDao().deleteTemplateById(templateId)
            }
        }
    }

    private val telemetryHistoryRepo: TelemetryHistoryRepository? = runCatching {
        MeshAppRuntime.get(application).telemetryHistoryRepository
    }.getOrNull()

    private val _selectedTelemetryNodeNum = MutableStateFlow<Int?>(null)
    val selectedTelemetryNodeNum: StateFlow<Int?> = _selectedTelemetryNodeNum.asStateFlow()

    private val _selectedTelemetryTimeframe = MutableStateFlow(TelemetryTimeframe.D7)
    val selectedTelemetryTimeframe: StateFlow<TelemetryTimeframe> = _selectedTelemetryTimeframe.asStateFlow()

    private val emptyNodeAverages = MutableStateFlow<Map<Int, NodeMultiSampleAverages>>(emptyMap())
    private val emptyBleSyncState = MutableStateFlow(BleSyncUiState())

    val nodeMultiSampleAverages: StateFlow<Map<Int, NodeMultiSampleAverages>> =
        telemetryHistoryRepo?.observeAllNodeAverages(sinceMs = 0L)
            ?.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = emptyMap()
            ) ?: emptyNodeAverages.asStateFlow()

    val nodeChUtilAveragesLastHour: StateFlow<Map<Int, NodeMultiSampleAverages>> =
        telemetryHistoryRepo?.observeNodeChUtilAveragesLastHour()
            ?.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = emptyMap()
            ) ?: emptyNodeAverages.asStateFlow()

    private val emptyVoltageHistory6h = MutableStateFlow<Map<Int, List<NodeVoltageSampleRow>>>(emptyMap())

    val voltageHistory6hByNodeNum: StateFlow<Map<Int, List<NodeVoltageSampleRow>>> =
        telemetryHistoryRepo?.observeVoltageHistoryLast6h()
            ?.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = emptyMap()
            ) ?: emptyVoltageHistory6h.asStateFlow()

    private val _driveTestPingInterval = MutableStateFlow(DriveTestPingInterval.PASSIVE)
    val driveTestPingInterval: StateFlow<DriveTestPingInterval> = _driveTestPingInterval.asStateFlow()
    private var driveTestPingJob: Job? = null

    fun setDriveTestPingInterval(interval: DriveTestPingInterval) {
        _driveTestPingInterval.value = interval
    }

    fun setDriveTestTargetNodeNum(targetNodeNum: Long?) {
        runCatching {
            MeshAppRuntime.get(getApplication()).surveyTrailRecorder.setTargetNodeFilter(targetNodeNum)
        }
    }

    fun setDriveTestPlotOnMap(enabled: Boolean) {
        runCatching {
            MeshAppRuntime.get(getApplication()).surveyTrailRecorder.setPlotOnMap(enabled)
        }
    }

    fun toggleDriveTestRecording(): Boolean {
        return runCatching {
            MeshAppRuntime.get(getApplication()).surveyTrailRecorder.toggleSurvey()
        }.getOrDefault(false)
    }

    private val rfBenchTester: RfBenchStressTester = RfBenchStressTester(
        scope = viewModelScope,
        probeReplies = bleRepository?.probeReplies ?: flowOf(),
        sendProbe = { targetNodeNum, packetId ->
            bleRepository?.sendOpsProbePacket(
                targetNodeNum = targetNodeNum,
                packetId = packetId
            ) == true
        }
    )

    val rfBenchStressState: StateFlow<RfBenchStressState> = rfBenchTester.state

    fun selectRfBenchTargetNode(nodeNum: Long?) {
        rfBenchTester.selectTargetNode(nodeNum)
    }

    fun selectRfBenchBurstCount(count: Int) {
        rfBenchTester.selectBurstCount(count)
    }

    fun startRfBenchBurstTest(): Boolean = rfBenchTester.startBurst()

    fun abortRfBenchBurstTest() {
        rfBenchTester.abortBurst()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val nodeTelemetryUiState: StateFlow<NodeTelemetryUiState> = combine(
        _selectedTelemetryNodeNum,
        _selectedTelemetryTimeframe,
        _uiState,
        bleRepository?.uiState ?: emptyBleSyncState
    ) { selectedNum, timeframe, mapState, bleState ->
        Triple(selectedNum, timeframe, mapState to bleState)
    }.flatMapLatest { (selectedNum, timeframe, statePair) ->
        val (mapState, bleState) = statePair
        val resolvedNode = if (selectedNum != null) {
            val uNum = selectedNum.toLong() and 0xFFFFFFFFL
            mapState.selfNode?.takeIf { it.num == uNum }
                ?: mapState.allNodes.firstOrNull {
                    (it.num ?: it.id.removePrefix("!").toLongOrNull(16)) == uNum
                }
        } else null
        val repo = telemetryHistoryRepo
        if (repo == null || selectedNum == null) {
            flowOf(
                TelemetryHistoryRepository.resolveNodeTelemetryUiState(
                    nodeNum = selectedNum,
                    timeframe = timeframe,
                    activeMeshNode = resolvedNode,
                    bleState = bleState
                )
            )
        } else {
            combine(
                repo.observeTelemetrySamples(selectedNum, timeframe),
                repo.observeAggregateStats(selectedNum, timeframe),
                repo.observeLatestTelemetrySample(selectedNum)
            ) { samples, stats, latestSample ->
                TelemetryHistoryRepository.resolveNodeTelemetryUiState(
                    nodeNum = selectedNum,
                    timeframe = timeframe,
                    activeMeshNode = resolvedNode,
                    bleState = bleState,
                    samples = samples,
                    aggregateStats = stats,
                    latestAllTimeSample = latestSample
                )
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = NodeTelemetryUiState()
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    val allTelemetrySamplesForSelectedNode: StateFlow<List<TelemetrySampleEntity>> =
        _selectedTelemetryNodeNum.flatMapLatest { selectedNum ->
            val repo = telemetryHistoryRepo
            if (repo == null || selectedNum == null) {
                flowOf(emptyList())
            } else {
                repo.observeAllTelemetrySamplesDesc(selectedNum)
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    fun selectTelemetryNode(nodeNum: Int?) {
        _selectedTelemetryNodeNum.value = nodeNum
    }

    fun setTelemetryTimeframe(timeframe: TelemetryTimeframe) {
        _selectedTelemetryTimeframe.value = timeframe
    }

    private var lastAppliedRfProfile: ConnectedRadioRfProfile = environmentHolder.currentRfProfile

    private val _loraBenchConfig = MutableStateFlow(
        environmentHolder.currentRfProfile.let { rf ->
            LoraBenchConfig(
                activePhyProfile = rf.phyProfile,
                spreadingFactor = rf.spreadFactor,
                bandwidthHz = rf.bandwidthHz,
                codingRateDenom = rf.codingRateDenom,
                frequencyMhz = rf.frequencyMhz.toFloat(),
                noiseFigureDb = ConnectedRadioRfProfile.DEFAULT_NOISE_FIGURE_DB.toFloat()
            ).normalized()
        }
    )
    val loraBenchConfig: StateFlow<LoraBenchConfig> = _loraBenchConfig.asStateFlow()

    private val _measuredOverAirLink = MutableStateFlow<MeasuredOverAirLink?>(null)
    val measuredOverAirLink: StateFlow<MeasuredOverAirLink?> = _measuredOverAirLink.asStateFlow()

    private val emptyLiveTravel = MutableStateFlow(LiveTravelTelemetry())
    private val emptyTrackingMode = MutableStateFlow(LocationTrackingMode.AUTO_MOTION)
    private val emptyHighContrastCabMode = MutableStateFlow(false)
    private val emptyThemeMode = MutableStateFlow(ThemeMode.SYSTEM)
    private val emptySunlightMode = MutableStateFlow(false)
    private val emptyAccentPreset = MutableStateFlow(AccentPreset.CYAN)
    private val emptyOledBlack = MutableStateFlow(false)
    private val emptyAutoPairMapWithTheme = MutableStateFlow(true)
    private val emptyFlashIntensity = MutableStateFlow(FlashIntensity.FULL)
    private var lastPreferredDarkMapStyle: MapBaseStyle = MapBaseStyle.DARK_TACTICAL
    private var lastPreferredLightMapStyle: MapBaseStyle = MapBaseStyle.DAYLIGHT_CRISP
    private var lastObservedEffectiveDarkTheme: Boolean? = null
    private val emptyAutoShowTraceroutePopup = MutableStateFlow(true)
    private val emptyVibrateOnTraceroute = MutableStateFlow(true)
    private val emptyOutreachContactConfig = MutableStateFlow(OutreachContactConfig())
    private val _lastResolvedDeviceOriginGps = MutableStateFlow<Pair<Double, Double>?>(null)
    private val _fullMapTracerouteNonce = MutableStateFlow(0L)
    val fullMapTracerouteNonce: StateFlow<Long> = _fullMapTracerouteNonce.asStateFlow()

    val liveTravelTelemetry: StateFlow<LiveTravelTelemetry> = runCatching {
        MeshAppRuntime.get(application).liveTravelTracker.telemetry
    }.getOrElse { emptyLiveTravel.asStateFlow() }

    val fallbackOriginGps: StateFlow<Pair<Double, Double>?> = combine(
        liveTravelTelemetry,
        _lastResolvedDeviceOriginGps
    ) { live, cached ->
        if (live.hasValidPosition) {
            live.latitude!! to live.longitude!!
        } else {
            cached
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = null
    )

    val locationTrackingMode: StateFlow<LocationTrackingMode> = runCatching {
        MeshAppRuntime.get(application).notificationPrefsRepository.locationTrackingMode
    }.getOrElse { emptyTrackingMode.asStateFlow() }

    fun setLocationTrackingMode(mode: LocationTrackingMode) {
        runCatching {
            MeshAppRuntime.get(getApplication()).notificationPrefsRepository.setLocationTrackingMode(mode)
        }
    }

    val highContrastCabMode: StateFlow<Boolean> = runCatching {
        MeshAppRuntime.get(application).notificationPrefsRepository.highContrastCabMode
    }.getOrElse { emptyHighContrastCabMode.asStateFlow() }

    fun setHighContrastCabMode(enabled: Boolean) {
        runCatching {
            MeshAppRuntime.get(getApplication()).notificationPrefsRepository.setHighContrastCabMode(enabled)
        }.onFailure {
            emptyHighContrastCabMode.value = enabled
        }
    }

    val sunlightMode: StateFlow<Boolean> = runCatching {
        MeshAppRuntime.get(application).notificationPrefsRepository.sunlightMode
    }.getOrElse { emptySunlightMode.asStateFlow() }

    fun setSunlightMode(enabled: Boolean) {
        runCatching {
            MeshAppRuntime.get(getApplication()).notificationPrefsRepository.setSunlightMode(enabled)
        }.onFailure {
            emptySunlightMode.value = enabled
        }
    }

    val themeMode: StateFlow<ThemeMode> = runCatching {
        MeshAppRuntime.get(application).notificationPrefsRepository.themeMode
    }.getOrElse { emptyThemeMode.asStateFlow() }

    fun setThemeMode(mode: ThemeMode) {
        runCatching {
            MeshAppRuntime.get(getApplication()).notificationPrefsRepository.setThemeMode(mode)
        }.onFailure {
            emptyThemeMode.value = mode
        }
    }

    val accentPreset: StateFlow<AccentPreset> = runCatching {
        MeshAppRuntime.get(application).notificationPrefsRepository.accentPreset
    }.getOrElse { emptyAccentPreset.asStateFlow() }

    fun setAccentPreset(preset: AccentPreset) {
        runCatching {
            MeshAppRuntime.get(getApplication()).notificationPrefsRepository.setAccentPreset(preset)
        }.onFailure {
            emptyAccentPreset.value = preset
        }
    }

    val oledBlack: StateFlow<Boolean> = runCatching {
        MeshAppRuntime.get(application).notificationPrefsRepository.oledBlack
    }.getOrElse { emptyOledBlack.asStateFlow() }

    fun setOledBlack(enabled: Boolean) {
        runCatching {
            MeshAppRuntime.get(getApplication()).notificationPrefsRepository.setOledBlack(enabled)
        }.onFailure {
            emptyOledBlack.value = enabled
        }
    }

    val autoPairMapWithTheme: StateFlow<Boolean> = runCatching {
        MeshAppRuntime.get(application).notificationPrefsRepository.autoPairMapWithTheme
    }.getOrElse { emptyAutoPairMapWithTheme.asStateFlow() }

    fun setAutoPairMapWithTheme(enabled: Boolean) {
        runCatching {
            MeshAppRuntime.get(getApplication()).notificationPrefsRepository.setAutoPairMapWithTheme(enabled)
        }.onFailure {
            emptyAutoPairMapWithTheme.value = enabled
        }
        if (enabled) {
            lastObservedEffectiveDarkTheme?.let { isDark ->
                syncMapStyleWithTheme(isDark)
            }
        }
    }

    val flashIntensity: StateFlow<FlashIntensity> = runCatching {
        MeshAppRuntime.get(application).notificationPrefsRepository.flashIntensity
    }.getOrElse { emptyFlashIntensity.asStateFlow() }

    fun setFlashIntensity(intensity: FlashIntensity) {
        runCatching {
            MeshAppRuntime.get(getApplication()).notificationPrefsRepository.setFlashIntensity(intensity)
        }.onFailure {
            emptyFlashIntensity.value = intensity
        }
    }

    fun onEffectiveDarkThemeChanged(isDark: Boolean) {
        val previous = lastObservedEffectiveDarkTheme
        lastObservedEffectiveDarkTheme = isDark
        if (previous == isDark) return
        if (!autoPairMapWithTheme.value) return
        syncMapStyleWithTheme(isDark)
    }

    fun syncMapStyleWithTheme(isDark: Boolean) {
        val current = _selectedMapStyle.value
        if (!isDark && current.isDarkStyle) {
            lastPreferredDarkMapStyle = current
            val target = if (lastPreferredLightMapStyle.isDaylightStyle) {
                lastPreferredLightMapStyle
            } else {
                MapBaseStyle.DAYLIGHT_CRISP
            }
            applyThemePairedMapStyle(target)
        } else if (isDark && current.isDaylightStyle) {
            lastPreferredLightMapStyle = current
            val target = if (lastPreferredDarkMapStyle.isDarkStyle) {
                lastPreferredDarkMapStyle
            } else {
                MapBaseStyle.DARK_TACTICAL
            }
            applyThemePairedMapStyle(target)
        }
    }

    private fun applyThemePairedMapStyle(style: MapBaseStyle) {
        val layer = style.toBaseLayer()
        viewportHolder.selectBaseLayer(layer)
        _uiState.update { it.copy(baseLayer = layer) }
        _selectedMapStyle.value = style
        mapStylePrefsRepository.setMapStyle(style)
    }

    val autoShowTraceroutePopup: StateFlow<Boolean> = runCatching {
        MeshAppRuntime.get(application).notificationPrefsRepository.autoShowTraceroutePopup
    }.getOrElse { emptyAutoShowTraceroutePopup.asStateFlow() }

    fun setAutoShowTraceroutePopup(enabled: Boolean) {
        runCatching {
            MeshAppRuntime.get(getApplication()).notificationPrefsRepository.setAutoShowTraceroutePopup(enabled)
        }.onFailure {
            emptyAutoShowTraceroutePopup.value = enabled
        }
    }

    val vibrateOnTraceroute: StateFlow<Boolean> = runCatching {
        MeshAppRuntime.get(application).notificationPrefsRepository.vibrateOnTraceroute
    }.getOrElse { emptyVibrateOnTraceroute.asStateFlow() }

    fun setVibrateOnTraceroute(enabled: Boolean) {
        runCatching {
            MeshAppRuntime.get(getApplication()).notificationPrefsRepository.setVibrateOnTraceroute(enabled)
        }.onFailure {
            emptyVibrateOnTraceroute.value = enabled
        }
    }

    val outreachContactConfig: StateFlow<OutreachContactConfig> = runCatching {
        MeshAppRuntime.get(application).notificationPrefsRepository.outreachContactConfig
    }.getOrElse { emptyOutreachContactConfig.asStateFlow() }

    fun updateOutreachContactConfig(config: OutreachContactConfig) {
        runCatching {
            MeshAppRuntime.get(getApplication()).notificationPrefsRepository.setOutreachContactConfig(config)
        }.onFailure {
            emptyOutreachContactConfig.value = config
        }
    }

    private val emptyBrandingConfig = MutableStateFlow(us.lemesh.nodedb.data.BrandingConfig())
    val brandingConfig: StateFlow<us.lemesh.nodedb.data.BrandingConfig> = runCatching {
        MeshAppRuntime.get(application).notificationPrefsRepository.brandingConfig
    }.getOrElse { emptyBrandingConfig.asStateFlow() }

    fun updateBrandingConfig(config: us.lemesh.nodedb.data.BrandingConfig) {
        runCatching {
            MeshAppRuntime.get(getApplication()).notificationPrefsRepository.setBrandingConfig(config)
        }.onFailure {
            emptyBrandingConfig.value = config
            us.lemesh.nodedb.data.BrandingRuntime.update(config)
        }
    }

    fun enableDeveloperMode() {
        runCatching {
            MeshAppRuntime.get(getApplication()).notificationPrefsRepository.requestEnableDeveloperMode()
        }
    }

    fun clearDriveTestTrail() {
        runCatching {
            val runtime = MeshAppRuntime.get(getApplication())
            runtime.surveyTrailRecorder.clearTrail()
            val myNum = bleRepository?.uiState?.value?.myNodeNum?.toInt()
            viewModelScope.launch(Dispatchers.IO) {
                runtime.telemetryHistoryRepository.clearDriveTestTrack(myNum)
            }
        }
    }

    private val _spiderfiedState = MutableStateFlow<SpiderfiedCluster?>(null)
    val spiderfiedState: StateFlow<SpiderfiedCluster?> = _spiderfiedState.asStateFlow()

    fun triggerSpiderfy(
        anchor: GeoPoint,
        nodes: List<MeshNode>,
        spokes: List<SpiderfySpoke>
    ) {
        if (nodes.isEmpty()) {
            _spiderfiedState.value = null
            return
        }
        _spiderfiedState.value = SpiderfiedCluster(
            anchorLatLng = anchor,
            nodes = nodes,
            spokes = spokes
        )
    }

    fun updateSpiderfySpokes(spokes: List<SpiderfySpoke>) {
        val current = _spiderfiedState.value ?: return
        _spiderfiedState.value = current.copy(spokes = spokes)
    }

    fun clearSpiderfy() {
        _spiderfiedState.value = null
    }

    fun selectActiveTraceroute(traceroute: DecodedTraceroute?) {
        bleRepository?.setActiveTraceroute(traceroute)
    }

    fun clearActiveTraceroute() {
        bleRepository?.clearActiveTraceroute()
    }

    private fun startTracerouteCooldown() {
        tracerouteCooldownJob?.cancel()
        _tracerouteCooldownRemainingSec.value = TRACEROUTE_COOLDOWN_SECONDS
        tracerouteCooldownJob = viewModelScope.launch {
            var remaining = TRACEROUTE_COOLDOWN_SECONDS
            while (remaining > 0) {
                kotlinx.coroutines.delay(tracerouteCooldownTickMs)
                remaining--
                _tracerouteCooldownRemainingSec.value = remaining
            }
        }
    }

    suspend fun refreshLocalRadioConfigs(): Boolean =
        bleRepository?.refreshLocalRadioConfigs() == true

    suspend fun applyLocalRadioConfig(config: org.meshtastic.proto.Config): Boolean =
        bleRepository?.applyLocalRadioConfig(config) == true

    suspend fun applyLocalModuleConfig(moduleConfig: org.meshtastic.proto.ModuleConfig): Boolean =
        bleRepository?.applyLocalModuleConfig(moduleConfig) == true

    suspend fun setLocalOwner(longName: String, shortName: String): Boolean =
        bleRepository?.setLocalOwner(longName, shortName) == true

    suspend fun runLocalAdminAction(action: us.lemesh.nodedb.data.LocalRadioAdminAction): Boolean =
        bleRepository?.runLocalAdminAction(action) == true

    suspend fun sharePhoneLocationWithRadio(): Boolean {
        val fix = us.lemesh.nodedb.data.DeviceLocationResolver.fetchDeviceLocationWithAltitude(getApplication())
            ?: return false
        return bleRepository?.sharePhonePositionWithRadio(
            latitude = fix.latitude,
            longitude = fix.longitude,
            altitudeMeters = fix.altitudeMeters?.toInt()
        ) == true
    }

    suspend fun setLocalFixedPosition(latitude: Double, longitude: Double): Boolean =
        bleRepository?.setLocalFixedPosition(latitude, longitude) == true

    suspend fun removeLocalFixedPosition(): Boolean =
        bleRepository?.removeLocalFixedPosition() == true

    suspend fun sendWaypoint(
        name: String,
        description: String,
        latitude: Double,
        longitude: Double,
        expireMinutes: Int
    ): Boolean {
        val id = (System.currentTimeMillis() and 0x7FFFFFFF).toInt().coerceAtLeast(1)
        val expire = if (expireMinutes > 0) {
            ((System.currentTimeMillis() / 1000L) + expireMinutes * 60L).toInt()
        } else {
            0
        }
        val waypoint = org.meshtastic.proto.Waypoint(
            id = id,
            latitude_i = (latitude * 1e7).toInt(),
            longitude_i = (longitude * 1e7).toInt(),
            expire = expire,
            name = name,
            description = description
        )
        val sent = bleRepository?.sendWaypoint(waypoint) == true
        if (sent) {
            MeshAppRuntime.get(getApplication()).waypointRepository.upsert(
                us.lemesh.nodedb.data.MeshWaypoint(
                    id = id,
                    name = name,
                    description = description,
                    latitude = latitude,
                    longitude = longitude,
                    expireEpochSec = expire,
                    lockedTo = 0,
                    icon = 0,
                    fromNodeNum = bleRepository?.uiState?.value?.myNodeNum ?: 0L,
                    updatedAtMs = System.currentTimeMillis()
                )
            )
        }
        return sent
    }

    fun deleteWaypoint(id: Int) {
        MeshAppRuntime.get(getApplication()).waypointRepository.remove(id)
    }

    suspend fun connectUsbSerial(): String {
        val runtime = MeshAppRuntime.get(getApplication())
        val device = runtime.usbSerialTransport.listCandidateDevices().firstOrNull()
            ?: return "No USB serial radio found."
        if (!runtime.usbSerialTransport.hasPermission(device)) {
            runtime.usbSerialTransport.requestPermission(device)
            return "USB permission requested. Tap Connect USB serial again after allowing access."
        }
        val connected = runtime.usbSerialTransport.connect(device)
        if (!connected) return "Could not open the USB serial radio."
        runtime.bleRepository.usbSerialSender = { payload -> runtime.usbSerialTransport.writeToRadio(payload) }
        runtime.bleRepository.markUsbSerialConnected()
        val wrote = runtime.bleRepository.transmitToRadioPayload(
            us.lemesh.nodedb.data.MeshtasticBleParser.buildWantConfigPacket(
                (System.currentTimeMillis() and 0x7FFFFFFF).toInt().coerceAtLeast(1)
            )
        )
        return if (wrote) "USB serial connected." else "USB serial opened, but the config request failed."
    }

    fun sendTraceroute(targetNodeNum: Int) {
        if (_tracerouteCooldownRemainingSec.value > 0) return
        startTracerouteCooldown()
        viewModelScope.launch {
            bleRepository?.sendTraceroute(targetNodeNum)
        }
    }

    fun requestTracerouteProbe(node: MeshNode) {
        if (_tracerouteCooldownRemainingSec.value > 0) return
        val nodeNum = node.num ?: node.id.removePrefix("!").toLongOrNull(16) ?: return
        startTracerouteCooldown()
        bleRepository?.requestTraceroute(nodeNum)
    }

    fun showHistoricalTracerouteOnMap(record: TracerouteRecordEntity) {
        val decoded = record.toDecodedTraceroute() ?: return
        bleRepository?.setActiveTraceroute(decoded)
        coordinator.switchMode(WorkspaceMode.MESH)
        viewportHolder.requestFitTraceroute()
    }

    fun dismissTraceroutePopup() {
        _activeTraceroutePopup.value = null
    }

    fun viewTracerouteOnFullMap(record: TracerouteRecordEntity) {
        _activeTraceroutePopup.value = null
        val decoded = record.toDecodedTraceroute() ?: return
        _fullMapTracerouteNonce.update { it + 1L }
        bleRepository?.setActiveTraceroute(decoded)
        coordinator.switchMode(WorkspaceMode.MESH)
        viewportHolder.requestFitTraceroute()
    }

    fun deleteTracerouteRecord(recordId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                MeshAppRuntime.get(getApplication()).rfPlannerDatabase.tracerouteRecordDao()
                    .deleteRecordById(recordId)
            }
        }
    }

    fun clearAllTracerouteHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                MeshAppRuntime.get(getApplication()).rfPlannerDatabase.tracerouteRecordDao()
                    .deleteAllRecords()
            }
        }
    }

    fun pollNodeTelemetry(nodeNum: Long, pollType: TelemetryPollType = TelemetryPollType.DEVICE) {
        if (nodeNum <= 0L || nodeNum == 0xFFFFFFFFL) return
        val includePower = if (pollType == TelemetryPollType.DEVICE) {
            val state = _uiState.value
            val matchingNode = state.selfNode?.takeIf { it.num == nodeNum }
                ?: state.allNodes.firstOrNull { it.num == nodeNum }
            matchingNode?.powerMetrics?.hasAnyChannel == true
        } else {
            false
        }
        bleRepository?.requestNodeTelemetry(
            targetNodeNum = nodeNum,
            type = pollType,
            includePower = includePower
        )
    }

    fun pollNodeNoiseFloor(targetNodeNum: Long): Long {
        if (targetNodeNum <= 0L || targetNodeNum == 0xFFFFFFFFL) return 0L
        return bleRepository?.requestSignalAndNoiseFloor(targetNodeNum = targetNodeNum) ?: 0L
    }

    fun probeNodeSignalAndNoiseFloor(nodeNum: Long) {
        pollNodeNoiseFloor(targetNodeNum = nodeNum)
    }

    fun startRangeTest(config: RangeTestConfig, confirmed: Boolean): Boolean {
        return bleRepository?.startRangeTest(config = config, confirmed = confirmed) == true
    }

    fun stopRangeTest() {
        bleRepository?.stopRangeTest()
    }

    fun updateLoraBenchConfig(config: LoraBenchConfig) {
        _loraBenchConfig.value = config.normalized()
    }

    fun clearMeasuredOverAirLink() {
        _measuredOverAirLink.value = null
    }

    fun compareTracerouteInRfBench(traceroute: DecodedTraceroute) {
        val state = _uiState.value
        val allNodes = state.allNodes
        val selfNode = state.selfNode
        fun findNode(num: Int): MeshNode? {
            val uNum = MeshtasticBleParser.unsignedNodeNum(num)
            val hex = MeshtasticBleParser.formatNodeId(uNum)
            return selfNode?.takeIf {
                (uNum > 0L && it.num == uNum) || it.id.equals(hex, ignoreCase = true)
            } ?: allNodes.firstOrNull {
                (uNum > 0L && it.num == uNum) || it.id.equals(hex, ignoreCase = true)
            }
        }

        val reqNode = findNode(traceroute.requesterNodeNum)
        val respNode = findNode(traceroute.responderNodeNum)
        val firstValidHop = traceroute.forwardHops.firstOrNull { hop ->
            findNode(hop.fromNodeNum)?.hasValidGps == true && findNode(hop.toNodeNum)?.hasValidGps == true
        }
        val aNode = firstValidHop?.let { findNode(it.fromNodeNum) } ?: reqNode
        val bNode = firstValidHop?.let { findNode(it.toNodeNum) } ?: respNode

        val distanceKm = if (aNode?.hasValidGps == true && bNode?.hasValidGps == true) {
            MeshGeoUtils.haversineKm(aNode.latitude!!, aNode.longitude!!, bNode.latitude!!, bNode.longitude!!)
                .coerceIn(0.1, 150.0)
        } else {
            _loraBenchConfig.value.distanceKm.toDouble()
        }
        val observedSnr = firstValidHop?.snrDb?.toDouble()
            ?: traceroute.forwardHops.lastOrNull { it.snrDb != null }?.snrDb?.toDouble()
        val returnSnr = traceroute.returnHops.lastOrNull { it.snrDb != null }?.snrDb?.toDouble()
        val freqMhz = environmentHolder.currentRfProfile.frequencyMhz.toFloat()

        _loraBenchConfig.update {
            it.copy(
                distanceKm = distanceKm.toFloat(),
                frequencyMhz = freqMhz
            ).normalized()
        }
        _measuredOverAirLink.value = MeasuredOverAirLink(
            fromLabel = aNode?.displayShortName ?: MeshtasticBleParser.formatNodeId(
                MeshtasticBleParser.unsignedNodeNum(traceroute.requesterNodeNum)
            ),
            toLabel = bNode?.displayShortName ?: MeshtasticBleParser.formatNodeId(
                MeshtasticBleParser.unsignedNodeNum(traceroute.responderNodeNum)
            ),
            distanceKm = distanceKm,
            observedSnrDb = observedSnr,
            frequencyMhz = freqMhz.toDouble(),
            hopCount = maxOf(traceroute.forwardHops.size, 1),
            returnSnrDb = returnSnr
        )
        val targetNum = MeshtasticBleParser.unsignedNodeNum(traceroute.responderNodeNum)
        if (targetNum > 0L) {
            rfBenchTester.selectTargetNode(targetNum)
        }
        coordinator.switchMode(WorkspaceMode.OPS)
    }

    fun saveCurrentRadioProfile(name: String) {
        val repo = bleRepository ?: return
        val entity = repo.captureCurrentProfileEntity(name)
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                MeshAppRuntime.get(getApplication()).rfPlannerDatabase.radioProfileDao().insertProfile(entity)
            }
        }
    }

    fun deleteRadioProfile(profileId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                MeshAppRuntime.get(getApplication()).rfPlannerDatabase.radioProfileDao().deleteProfileById(profileId)
            }
        }
    }

    fun computeProfileDiff(target: RadioProfileEntity): List<ProfileDiffItem> {
        return bleRepository?.computeProfileDiff(target) ?: emptyList()
    }

    fun cloneRadioProfile(
        profile: RadioProfileEntity,
        confirmed: Boolean,
        onComplete: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            val ok = bleRepository?.cloneProfileToConnectedRadio(profile = profile, confirmed = confirmed) == true
            onComplete(ok)
        }
    }

    fun importChannelUrl(
        decoded: DecodedChannelSetUrl,
        confirmed: Boolean,
        onComplete: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            val ok = bleRepository?.importChannelSetToConnectedRadio(decodedSet = decoded, confirmed = confirmed) == true
            onComplete(ok)
        }
    }

    fun openRemoteAdminForNode(node: MeshNode) {
        bleRepository?.prepareRemoteAdminSession(node)
    }

    fun updateRemoteAdminDraft(
        role: Config.DeviceConfig.Role? = null,
        hopLimit: Int? = null,
        txPowerDbm: Int? = null,
        deviceIntervalSec: Int? = null,
        envIntervalSec: Int? = null
    ) {
        bleRepository?.updateRemoteAdminDraft(
            role = role,
            hopLimit = hopLimit,
            txPowerDbm = txPowerDbm?.coerceIn(
                HardwarePowerDefaults.MIN_TX_POWER_DBM_INT,
                HardwarePowerDefaults.MAX_TX_POWER_DBM_INT
            ),
            deviceIntervalSec = deviceIntervalSec,
            envIntervalSec = envIntervalSec
        )
    }

    fun applyRemoteAdminConfig(publicKeyBase64: String?) {
        viewModelScope.launch {
            bleRepository?.applyRemoteAdminConfig(publicKeyBase64 = publicKeyBase64)
        }
    }

    fun rebootRemoteAdminNode(publicKeyBase64: String?, seconds: Int = 5) {
        viewModelScope.launch {
            bleRepository?.rebootRemoteAdminNode(publicKeyBase64 = publicKeyBase64, seconds = seconds)
        }
    }

    fun refreshRemoteAdminSession() {
        viewModelScope.launch {
            bleRepository?.refreshRemoteAdminSession()
        }
    }

    fun setRemoteAdminOwner(longName: String, shortName: String) {
        viewModelScope.launch {
            bleRepository?.setRemoteAdminOwner(longName, shortName)
        }
    }

    fun requestRemoteAdminPosition() {
        viewModelScope.launch {
            bleRepository?.requestRemoteAdminPosition()
        }
    }

    fun requestRemoteAdminTraceroute() {
        bleRepository?.requestRemoteAdminTraceroute()
    }

    fun setFirehoseFilterState(newState: FirehoseFilterState) {
        _firehoseFilterState.value = newState
    }

    fun updateFirehoseSearchQuery(query: String) {
        _firehoseFilterState.update { it.copy(searchQuery = query) }
    }

    fun selectFirehoseNodeFilter(nodeNum: Int?) {
        _firehoseFilterState.update { it.copy(selectedNodeNum = nodeNum) }
    }

    fun toggleFirehoseCategory(category: FirehoseCategory) {
        _firehoseFilterState.update { cur ->
            val next = if (category in cur.selectedCategories) {
                cur.selectedCategories - category
            } else {
                cur.selectedCategories + category
            }
            cur.copy(selectedCategories = next)
        }
    }

    fun selectFirehoseHopFilter(hopFilter: HopFilter) {
        _firehoseFilterState.update { cur ->
            cur.copy(hopFilter = if (cur.hopFilter == hopFilter) HopFilter.ALL else hopFilter)
        }
    }

    fun selectFirehoseSignalFilter(signalFilter: SignalFilter) {
        _firehoseFilterState.update { cur ->
            cur.copy(signalFilter = if (cur.signalFilter == signalFilter) SignalFilter.ALL else signalFilter)
        }
    }

    fun toggleFirehoseErrorsOnly() {
        _firehoseFilterState.update { it.copy(errorsOnly = !it.errorsOnly) }
    }

    fun resetFirehoseFilters() {
        _firehoseFilterState.value = FirehoseFilterState()
    }

    fun clearPacketFirehose() {
        bleRepository?.clearPacketFirehose()
    }

    fun clearFirmwareLogs() {
        bleRepository?.clearFirmwareLogs()
    }

    private var losFetchJob: Job? = null
    private var sightlineSolveJob: Job? = null
    private var sightlineSearchDebounceJob: Job? = null
    private var aggregateCoverageJob: Job? = null
    private var aggregateSearchDebounceJob: Job? = null
    private var initialCacheRestoreJob: Job? = null
    private var startupResolutionJob: Job? = null
    private var activePersistenceJob: Job? = null
    private var activeImportMutationJob: Job? = null
    private var roomObserverJob: Job? = null
    private var datasetMutationEpoch: Long = 0L
    private var lastRoomAppliedEpoch: Long = -1L

    private data class CachedSightlineTerrain(
        val selfLat: Double,
        val selfLon: Double,
        val targetLat: Double,
        val targetLon: Double,
        val coordinates: List<Pair<Double, Double>>,
        val elevations: List<Double>,
        val elevationSource: LosElevationSource
    )

    private data class LosParamsSnapshot(
        val txH: Double,
        val rxH: Double,
        val freq: Double,
        val txPower: Double,
        val txGain: Double,
        val rxGain: Double,
        val sens: Double,
        val fadeMarginDb: Double
    )

    private val sightlineTerrainCache = mutableMapOf<String, CachedSightlineTerrain>()

    internal var aggregateTileGridProvider: (suspend (
        northLat: Double,
        southLat: Double,
        westLon: Double,
        eastLon: Double,
        zoom: Int
    ) -> Result<TerrariumTileGrid>)? = null

    internal var sightlineTileGridProvider: (suspend (
        northLat: Double,
        southLat: Double,
        westLon: Double,
        eastLon: Double,
        zoom: Int
    ) -> Result<TerrariumTileGrid>)? = null

    internal var losOpenMeteoProvider: suspend (
        coordinates: List<Pair<Double, Double>>
    ) -> Result<List<Double>> = { coords ->
        ElevationRepository.fetchElevations(coords, getApplication())
    }

    private var importedBaseNodes: List<MeshNode> = emptyList()
    private var customStoreData: CustomNodeStoreData = CustomNodeStoreData()
    private var activeCustomStoreJob: Job? = null

    private val cacheJsonFile: File
        get() = File(getApplication<Application>().filesDir, CACHED_JSON_FILE)

    private val cacheMetaFile: File
        get() = File(getApplication<Application>().filesDir, CACHED_META_FILE)

    private val customStoreFile: File
        get() = File(getApplication<Application>().filesDir, CUSTOM_NODES_FILE)

    init {
        OfflineDemPackManager.initialize(getApplication())
        runCatching { MeshAppRuntime.get(getApplication()).surveyTrailRecorder }.getOrNull()?.let { trailRecorder ->
            driveTestPingJob = viewModelScope.launch {
                combine(trailRecorder.state, _driveTestPingInterval) { trailState, pingInterval ->
                    Triple(trailState.isRecording, trailState.targetNodeNumFilter, pingInterval)
                }.collectLatest { (isRecording, targetNodeNum, pingInterval) ->
                    val intervalMs = pingInterval.intervalMs
                    if (!isRecording || intervalMs == null) return@collectLatest
                    while (true) {
                        val repo = bleRepository
                        if (repo != null && repo.uiState.value.status == us.lemesh.nodedb.data.BleConnectionStatus.CONNECTED) {
                            repo.sendDriveTestPing(targetNodeNum)
                        }
                        delay(intervalMs)
                    }
                }
            }
        }
        viewModelScope.launch {
            viewportHolder.state.collectLatest { vp ->
                _uiState.update { state ->
                    if (state.baseLayer == vp.baseLayer &&
                        state.savedCameraLat == vp.cameraLat &&
                        state.savedCameraLon == vp.cameraLon &&
                        state.savedCameraZoom == vp.cameraZoom &&
                        state.savedCameraBearingDeg == vp.cameraBearingDeg &&
                        state.overlayContinuityMode == vp.overlayContinuityMode &&
                        state.startupTargetLat == vp.startupTargetLat &&
                        state.startupTargetLon == vp.startupTargetLon &&
                        state.hasStartedStartupZoom == vp.hasStartedStartupZoom &&
                        state.fitBoundsRequestId == vp.fitBoundsRequestId
                    ) {
                        state
                    } else {
                        state.copy(
                            baseLayer = vp.baseLayer,
                            savedCameraLat = vp.cameraLat,
                            savedCameraLon = vp.cameraLon,
                            savedCameraZoom = vp.cameraZoom,
                            savedCameraBearingDeg = vp.cameraBearingDeg,
                            overlayContinuityMode = vp.overlayContinuityMode,
                            startupTargetLat = vp.startupTargetLat,
                            startupTargetLon = vp.startupTargetLon,
                            hasStartedStartupZoom = vp.hasStartedStartupZoom,
                            fitBoundsRequestId = vp.fitBoundsRequestId
                        )
                    }
                }
                _selectedMapStyle.value = MapBaseStyle.fromBaseLayer(vp.baseLayer)
            }
        }
        viewModelScope.launch {
            val initialPersistedLayer = mapStylePrefsRepository.readInitialBaseLayer()
            if (!hasUserChangedBaseLayer && viewportHolder.state.value.baseLayer != initialPersistedLayer) {
                viewportHolder.selectBaseLayer(initialPersistedLayer)
                _uiState.update { it.copy(baseLayer = initialPersistedLayer) }
                _selectedMapStyle.value = MapBaseStyle.fromBaseLayer(initialPersistedLayer)
            }
        }
        notificationPrefsRepo?.let { prefsRepo ->
            viewModelScope.launch {
                val rfOnly = prefsRepo.mapFilterRfOnlyFlow.first()
                if (!hasUserChangedRfOnlyFilter) {
                    val showMqtt = !rfOnly
                    inventoryHolder.setShowMqtt(showMqtt)
                    _uiState.update { it.copy(showMqtt = showMqtt) }
                }
            }
            viewModelScope.launch {
                val favOnly = prefsRepo.mapFilterFavoritesOnlyFlow.first()
                if (!hasUserChangedFavoritesFilter) {
                    inventoryHolder.setFavoritesOnly(favOnly)
                    _uiState.update { it.copy(favoritesOnly = favOnly) }
                }
            }
            viewModelScope.launch {
                val active24h = prefsRepo.mapFilterActive24hOnlyFlow.first()
                if (!hasUserChangedActive24hFilter) {
                    inventoryHolder.setActive24hOnly(active24h)
                    _uiState.update { it.copy(active24hOnly = active24h) }
                }
            }
        }
        viewModelScope.launch {
            environmentHolder.fadeMarginPreset.collectLatest { preset ->
                val changed = _uiState.value.fadeMarginPreset != preset
                if (changed) {
                    _uiState.update { it.copy(fadeMarginPreset = preset) }
                    recomputeLosWithCachedElevation()
                    recomputeSolvedSightlinesFromCache()
                    if (_uiState.value.isAggregateCoverageEnabled) {
                        refreshAggregateCoverage()
                    }
                }
            }
        }
        val initialRf = environmentHolder.currentRfProfile
        _uiState.update {
            it.copy(
                losFrequencyText = ConnectedRadioRfProfile.formatFrequencyMhz(initialRf.frequencyMhz),
                losSensitivityText = String.format(Locale.US, "%.1f", initialRf.rxSensitivityDbm)
            )
        }
        viewModelScope.launch {
            environmentHolder.connectedRadioRfProfile.collectLatest { rf ->
                if (rf == lastAppliedRfProfile) return@collectLatest
                lastAppliedRfProfile = rf
                _loraBenchConfig.update { bench ->
                    bench.copy(
                        activePhyProfile = rf.phyProfile,
                        spreadingFactor = rf.spreadFactor,
                        bandwidthHz = rf.bandwidthHz,
                        codingRateDenom = rf.codingRateDenom,
                        frequencyMhz = rf.frequencyMhz.toFloat(),
                        noiseFigureDb = ConnectedRadioRfProfile.DEFAULT_NOISE_FIGURE_DB.toFloat()
                    ).normalized()
                }
                    val nextFreqText = ConnectedRadioRfProfile.formatFrequencyMhz(rf.frequencyMhz)
                    val nextSensText = String.format(Locale.US, "%.1f", rf.rxSensitivityDbm)
                    val prev = _uiState.value
                    if (prev.losFrequencyText != nextFreqText || prev.losSensitivityText != nextSensText) {
                        _uiState.update {
                            it.copy(
                                losFrequencyText = nextFreqText,
                                losSensitivityText = nextSensText
                            )
                        }
                        recomputeLosWithCachedElevation()
                        recomputeSolvedSightlinesFromCache()
                        if (prev.isAggregateCoverageEnabled) {
                            refreshAggregateCoverage()
                        }
                    }
                }
        }
        liveSyncRepository?.let { repo ->
            viewModelScope.launch {
                val historyRepo = MeshAppRuntime.get(getApplication()).telemetryHistoryRepository
                repo.incomingUpdates.collect { batch ->
                    applyLiveTelemetryUpdates(batch)
                    historyRepo.recordTelemetryUpdates(batch)
                }
            }
            viewModelScope.launch {
                val ble = MeshAppRuntime.get(getApplication()).bleRepository
                repo.incomingTextMessages.collect { event ->
                    ble.ingestExternalTextMessage(event)
                }
            }
            viewModelScope.launch {
                val ble = MeshAppRuntime.get(getApplication()).bleRepository
                repo.decodedTracerouteEvents.collect { trace ->
                    ble.ingestExternalTraceroute(trace)
                }
            }
            viewModelScope.launch {
                repo.uiState.collect { state ->
                    val lemConnected = runCatching {
                        MeshAppRuntime.get(getApplication()).lemNetworkRepository.uiState.value.status ==
                            us.lemesh.nodedb.network.LemConnectionStatus.CONNECTED
                    }.getOrDefault(false)
                    MeshAppRuntime.get(getApplication()).setMqttConnected(
                        state.status == us.lemesh.nodedb.data.LiveSyncStatus.CONNECTED || lemConnected
                    )
                }
            }
        }
        runCatching { MeshAppRuntime.get(getApplication()).lemNetworkRepository }.getOrNull()?.let { repo ->
            viewModelScope.launch {
                repo.incomingUpdates.collect { batch ->
                    runCatching { applyLiveTelemetryUpdates(batch) }
                }
            }
            viewModelScope.launch {
                repo.uiState.collect { state ->
                    val liveConnected = liveSyncRepository?.uiState?.value?.status ==
                        us.lemesh.nodedb.data.LiveSyncStatus.CONNECTED
                    MeshAppRuntime.get(getApplication()).setMqttConnected(
                        liveConnected || state.status == us.lemesh.nodedb.network.LemConnectionStatus.CONNECTED
                    )
                }
            }
        }
        val runtime = runCatching { MeshAppRuntime.get(getApplication()) }.getOrNull()
        val runtimeBleRepo = runtime?.bleRepository
        bleRepository?.let { repo ->
            if (repo !== runtimeBleRepo) {
                viewModelScope.launch {
                    repo.incomingUpdates.collect { batch ->
                        applyLiveTelemetryUpdates(batch)
                    }
                }
                viewModelScope.launch {
                    repo.decodedTracerouteEvents.collect { trace ->
                        val uTarget = MeshtasticBleParser.unsignedNodeNum(trace.responderNodeNum)
                        val hexTarget = MeshtasticBleParser.formatNodeId(uTarget)
                        val state = _uiState.value
                        val matched = state.selfNode?.takeIf {
                            (uTarget > 0L && it.num == uTarget) || it.id.equals(hexTarget, ignoreCase = true)
                        } ?: state.allNodes.firstOrNull {
                            (uTarget > 0L && it.num == uTarget) || it.id.equals(hexTarget, ignoreCase = true)
                        }
                        val record = TracerouteRecordEntity.fromDecodedTraceroute(
                            trace = trace,
                            targetNodeName = matched?.displayLongName ?: "",
                            targetShortName = matched?.displayShortName ?: ""
                        )
                        val savedRecord = runCatching {
                            val dao = runtime?.rfPlannerDatabase?.tracerouteRecordDao()
                            val id = dao?.insertRecord(record) ?: 0L
                            record.copy(id = id)
                        }.getOrDefault(record)
                        if (vibrateOnTraceroute.value) {
                            TracerouteHaptics.trigger(
                                getApplication(),
                                TracerouteHaptics.resolveOutcome(savedRecord)
                            )
                        }
                        if (autoShowTraceroutePopup.value) {
                            _activeTraceroutePopup.value = savedRecord
                        }
                    }
                }
                viewModelScope.launch {
                    repo.timedOutTracerouteEvents.collect { timeout ->
                        val uTarget = MeshtasticBleParser.unsignedNodeNum(timeout.targetNodeNum)
                        val hexTarget = MeshtasticBleParser.formatNodeId(uTarget)
                        val state = _uiState.value
                        val matched = state.selfNode?.takeIf {
                            (uTarget > 0L && it.num == uTarget) || it.id.equals(hexTarget, ignoreCase = true)
                        } ?: state.allNodes.firstOrNull {
                            (uTarget > 0L && it.num == uTarget) || it.id.equals(hexTarget, ignoreCase = true)
                        }
                        val record = TracerouteRecordEntity.fromTimedOutTraceroute(
                            requesterNodeNum = timeout.requesterNodeNum,
                            targetNodeNum = timeout.targetNodeNum,
                            targetNodeName = matched?.displayLongName ?: "",
                            targetShortName = matched?.displayShortName ?: "",
                            timestampMs = timeout.timestampMs,
                            roundTripMs = timeout.elapsedMs,
                            packetId = timeout.packetId
                        )
                        val savedRecord = runCatching {
                            val dao = runtime?.rfPlannerDatabase?.tracerouteRecordDao()
                            val id = dao?.insertRecord(record) ?: 0L
                            record.copy(id = id)
                        }.getOrDefault(record)
                        if (vibrateOnTraceroute.value) {
                            TracerouteHaptics.trigger(
                                getApplication(),
                                TracerouteHaptics.resolveOutcome(savedRecord)
                            )
                        }
                        if (autoShowTraceroutePopup.value) {
                            _activeTraceroutePopup.value = savedRecord
                        }
                    }
                }
            } else {
                viewModelScope.launch {
                    runtime.savedTracerouteRecords.collect { savedRecord ->
                        if (vibrateOnTraceroute.value) {
                            TracerouteHaptics.trigger(
                                getApplication(),
                                TracerouteHaptics.resolveOutcome(savedRecord)
                            )
                        }
                        if (autoShowTraceroutePopup.value) {
                            _activeTraceroutePopup.value = savedRecord
                        }
                    }
                }
            }
        }
        viewModelScope.launch {
            liveTravelTelemetry.collect { telemetry ->
                if (telemetry.hasValidPosition) {
                    _lastResolvedDeviceOriginGps.value = telemetry.latitude!! to telemetry.longitude!!
                }
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            val cachedFix = DeviceLocationResolver.fetchQuickDeviceLocation(getApplication(), timeoutMs = 1_000L)
            if (cachedFix != null && MeshGeoUtils.isValidGps(cachedFix.first, cachedFix.second)) {
                _lastResolvedDeviceOriginGps.compareAndSet(null, cachedFix)
            }
        }
        viewModelScope.launch {
            runCatching {
                MeshAppRuntime.get(getApplication()).telemetryHistoryRepository
                    .observeNodeChUtilPeaksLastHour()
                    .collectLatest { peaks ->
                        _uiState.update { state ->
                            if (state.chUtilPeak1hByNodeNum == peaks) state
                            else state.copy(chUtilPeak1hByNodeNum = peaks)
                        }
                    }
            }
        }
        initialCacheRestoreJob = restoreCachedNodeDb()
    }

    fun centerOnMyRadio(myNodeNum: Long? = null): Boolean {
        val state = _uiState.value
        val target = (if (myNodeNum != null) {
            state.allNodes.firstOrNull { it.num == myNodeNum && it.hasValidGps }
        } else {
            null
        }) ?: state.selfNode?.takeIf { it.hasValidGps } ?: return false
        viewportHolder.requestCenterFocus(
            lat = target.latitude!!,
            lon = target.longitude!!,
            minZoom = 15.0
        )
        return true
    }

    fun centerOnNode(node: MeshNode): Boolean {
        if (!node.hasValidGps) return false
        val lat = node.latitude ?: return false
        val lon = node.longitude ?: return false
        viewportHolder.requestCenterFocus(
            lat = lat,
            lon = lon,
            minZoom = 15.0
        )
        return true
    }

    fun setFadeMarginPreset(preset: FadeMarginPreset) {
        environmentHolder.setFadeMarginPreset(preset)
    }

    fun applyLiveTelemetryUpdates(updates: List<LiveTelemetryUpdate>) {
        if (updates.isEmpty()) return
        datasetMutationEpoch++
        importedBaseNodes = NodeInventoryState.mergeLiveTelemetryUpdates(importedBaseNodes, updates)
        val merged = CustomNodeStore.mergeNodes(importedBaseNodes, customStoreData)
        val currentState = _uiState.value
        val updatedSelected = currentState.selectedNode?.let { sel ->
            merged.nodes.firstOrNull { it.stableKey == sel.stableKey }
        }
        inventoryHolder.applyDataset(
            result = merged,
            fileName = currentState.loadedFileName,
            hasImportedFile = currentState.hasLoadedFile,
            selectedNode = updatedSelected
        )
        val recomputedDiagnostics = buildSightlineDiagnostics(
            selfNode = merged.selfNode,
            allNodes = merged.nodes,
            results = currentState.sightlineFresnelResults
        )
        bleRepository?.seedKnownNodeNames(merged.nodes)
        _uiState.update { state ->
            state.copy(
                allNodes = merged.nodes,
                selfNode = merged.selfNode,
                totalCount = merged.totalCount,
                plottedGpsCount = merged.plottedGpsCount,
                rfCount = merged.rfCount,
                mqttCount = merged.mqttCount,
                noGpsCount = merged.noGpsCount,
                manualNodeCount = merged.nodes.count { it.isManual },
                editedNodeCount = merged.nodes.count { it.isEdited },
                selectedNode = updatedSelected,
                sightlineDiagnostics = recomputedDiagnostics
            )
        }
        val prevPersist = activePersistenceJob
        activePersistenceJob = viewModelScope.launch {
            prevPersist?.join()
            nodeRepository.upsertLiveUpdates(updates)
        }
        if (currentState.losPointA != null && currentState.losPointB != null && currentState.losResult != null) {
            recomputeLosWithCachedElevation()
        }
        if (currentState.showRfSightlines && merged.selfNode?.hasValidGps == true) {
            refreshSightlineFresnelCalculations()
        }
    }

    private fun buildParseResult(nodes: List<MeshNode>): NodeDbParseResult {
        return NodeDbParseResult(
            nodes = nodes,
            selfNode = nodes.firstOrNull { it.isSelf },
            totalCount = nodes.size,
            plottedGpsCount = nodes.count { it.hasValidGps },
            rfCount = nodes.count { !it.viaMqtt },
            mqttCount = nodes.count { it.viaMqtt },
            noGpsCount = nodes.count { !it.hasValidGps }
        )
    }

    private fun startRoomObserver() {
        if (roomObserverJob != null) return
        roomObserverJob = viewModelScope.launch {
            combine(
                nodeRepository.observeAllNodes,
                nodeRepository.datasetMeta
            ) { nodes, meta ->
                nodes to meta
            }.collectLatest { (nodes, meta) ->
                while (true) {
                    val pendingPersist = activePersistenceJob
                    val pendingImport = activeImportMutationJob
                    var joinedAny = false
                    if (pendingPersist != null && pendingPersist.isActive) {
                        pendingPersist.join()
                        joinedAny = true
                    }
                    if (pendingImport != null && pendingImport.isActive) {
                        pendingImport.join()
                        joinedAny = true
                    }
                    if (!joinedAny) break
                }
                val currentEpoch = datasetMutationEpoch
                val needsFreshRead = lastRoomAppliedEpoch < currentEpoch
                val resolvedNodes = if (needsFreshRead) {
                    nodeRepository.getAllNodesOnce()
                } else {
                    nodes
                }
                val resolvedMeta = nodeRepository.datasetMeta.value
                if (activePersistenceJob?.isActive == true || activeImportMutationJob?.isActive == true) {
                    return@collectLatest
                }
                lastRoomAppliedEpoch = maxOf(lastRoomAppliedEpoch, datasetMutationEpoch)
                applyRoomSnapshot(resolvedNodes, resolvedMeta)
            }
        }
    }

    private fun applyRoomSnapshot(nodes: List<MeshNode>, meta: PersistedDatasetMeta) {
        val current = _uiState.value
        if (nodes == current.allNodes &&
            meta.hasLoadedFile == current.hasLoadedFile &&
            meta.loadedFileName == current.loadedFileName
        ) {
            return
        }
        importedBaseNodes = nodes.filterNot { it.isManual }
        val result = buildParseResult(nodes)
        val updatedSelected = current.selectedNode?.let { sel ->
            result.nodes.firstOrNull { it.stableKey == sel.stableKey }
        }
        inventoryHolder.applyDataset(
            result = result,
            fileName = meta.loadedFileName,
            hasImportedFile = meta.hasLoadedFile,
            selectedNode = updatedSelected
        )
        val recomputedDiagnostics = buildSightlineDiagnostics(
            selfNode = result.selfNode,
            allNodes = result.nodes,
            results = current.sightlineFresnelResults
        )
        bleRepository?.seedKnownNodeNames(result.nodes)
        _uiState.update { state ->
            state.copy(
                hasLoadedFile = meta.hasLoadedFile,
                loadedFileName = meta.loadedFileName,
                allNodes = result.nodes,
                selfNode = result.selfNode,
                totalCount = result.totalCount,
                plottedGpsCount = result.plottedGpsCount,
                rfCount = result.rfCount,
                mqttCount = result.mqttCount,
                noGpsCount = result.noGpsCount,
                manualNodeCount = result.nodes.count { it.isManual },
                editedNodeCount = result.nodes.count { it.isEdited },
                selectedNode = updatedSelected,
                sightlineDiagnostics = recomputedDiagnostics,
                isInitialCacheRestored = true
            )
        }
        if (current.losPointA != null && current.losPointB != null && current.losResult != null) {
            recomputeLosWithCachedElevation()
        }
        if (current.showRfSightlines && result.selfNode?.hasValidGps == true && result.nodes.isNotEmpty()) {
            refreshSightlineFresnelCalculations()
        }
    }

    private fun restoreCachedNodeDb(): Job {
        return viewModelScope.launch {
            val epochAtStart = datasetMutationEpoch
            val (loadedStore, migratedOrPersistedNodes, meta) = withContext(Dispatchers.IO) {
                nodeRepository.migrateLegacyFilesIfRoomEmpty(
                    cacheJsonFile = cacheJsonFile,
                    cacheMetaFile = cacheMetaFile,
                    customStoreFile = customStoreFile
                )
                nodeRepository.pruneStaleNodes()
                val loadedStore = CustomNodeStore.loadFromFile(customStoreFile)
                val persisted = nodeRepository.getAllNodesOnce()
                val datasetMeta = nodeRepository.datasetMeta.value
                Triple(loadedStore, persisted, datasetMeta)
            }

            if (datasetMutationEpoch != epochAtStart) {
                _uiState.update { it.copy(isInitialCacheRestored = true) }
                startRoomObserver()
                return@launch
            }

            customStoreData = loadedStore
            importedBaseNodes = migratedOrPersistedNodes.filterNot { it.isManual }
            if (migratedOrPersistedNodes.isNotEmpty() || meta.hasLoadedFile) {
                val parsed = buildParseResult(migratedOrPersistedNodes)
                applyParsedResult(
                    result = parsed,
                    fileName = meta.loadedFileName,
                    hasImportedFile = meta.hasLoadedFile,
                    triggerFitBounds = false
                )
            } else {
                _uiState.update { it.copy(isInitialCacheRestored = true) }
            }
            startRoomObserver()
        }
    }

    fun resolveStartupZoomTarget(permissionGranted: Boolean) {
        val snapshot = _uiState.value
        if (snapshot.hasStartedStartupZoom || snapshot.startupTargetLat != null || startupResolutionJob != null) {
            return
        }
        startupResolutionJob = viewModelScope.launch {
            val deviceLocation = if (permissionGranted) {
                DeviceLocationResolver.fetchQuickDeviceLocation(getApplication())
            } else {
                null
            }
            initialCacheRestoreJob?.join()
            val current = _uiState.value
            val (targetLat, targetLon) = DeviceLocationResolver.resolveStartupTarget(
                deviceLocation = deviceLocation,
                selfNode = current.selfNode,
                allNodes = current.allNodes
            )
            viewportHolder.setStartupTarget(targetLat, targetLon)
            _uiState.update {
                it.copy(
                    startupTargetLat = targetLat,
                    startupTargetLon = targetLon
                )
            }
        }
    }

    fun markStartupZoomStarted() {
        viewportHolder.markStartupZoomStarted()
        _uiState.update { it.copy(hasStartedStartupZoom = true) }
    }

    @JvmOverloads
    fun saveMapCameraState(
        lat: Double,
        lon: Double,
        zoom: Double,
        bearingDeg: Float = _uiState.value.savedCameraBearingDeg
    ) {
        viewportHolder.saveCameraState(lat, lon, zoom, bearingDeg)
        _uiState.update {
            it.copy(
                savedCameraLat = lat,
                savedCameraLon = lon,
                savedCameraZoom = zoom,
                savedCameraBearingDeg = bearingDeg
            )
        }
    }

    fun setOverlayContinuityMode(mode: OverlayContinuityMode) {
        viewportHolder.setOverlayContinuityMode(mode)
        _uiState.update { it.copy(overlayContinuityMode = mode) }
    }

    fun loadFromUri(uri: Uri) {
        val prevImport = activeImportMutationJob
        activeImportMutationJob = viewModelScope.launch {
            prevImport?.join()
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }

            val appContext = getApplication<Application>()
            val readResult = withContext(Dispatchers.IO) {
                runCatching {
                    runCatching {
                        appContext.contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    }

                    val fileName = resolveDisplayName(uri) ?: "nodedb.json"
                    val jsonText = appContext.contentResolver.openInputStream(uri)?.use { stream ->
                        stream.bufferedReader(Charsets.UTF_8).readText()
                    } ?: throw IllegalStateException("Unable to open selected file stream.")

                    fileName to jsonText
                }
            }

            readResult.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = err.message ?: "Failed to read file."
                    )
                }
                return@launch
            }

            val (fileName, jsonText) = readResult.getOrThrow()
            processIncomingJsonText(fileName, jsonText)
        }
    }

    fun importJsonText(fileName: String, jsonText: String) {
        val prevImport = activeImportMutationJob
        activeImportMutationJob = viewModelScope.launch {
            prevImport?.join()
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            processIncomingJsonText(fileName, jsonText)
        }
    }

    private suspend fun processIncomingJsonText(fileName: String, jsonText: String) {
        initialCacheRestoreJob?.join()
        val parseResult = withContext(Dispatchers.Default) {
            NodeDbParser.parse(jsonText)
        }

        parseResult.onSuccess { result ->
            val currentNodes = _uiState.value.allNodes
            if (currentNodes.isNotEmpty()) {
                val existingKeys = buildSet {
                    importedBaseNodes.forEach { add(it.stableKey) }
                    customStoreData.manualNodes.forEach { add(it.stableKey) }
                    currentNodes.forEach { add(it.stableKey) }
                }
                val matchedExistingCount = result.nodes.count { it.stableKey in existingKeys }
                val newNodesCount = (result.nodes.size - matchedExistingCount).coerceAtLeast(0)
                val incomingManualCount = result.nodes.count { it.isManual }
                val incomingRegularCount = result.nodes.size - incomingManualCount
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = null,
                        pendingImport = PendingNodeDbImport(
                            fileName = fileName,
                            jsonText = jsonText,
                            incomingResult = result,
                            matchedExistingCount = matchedExistingCount,
                            newNodesCount = newNodesCount,
                            incomingRegularCount = incomingRegularCount,
                            incomingManualCount = incomingManualCount
                        )
                    )
                }
            } else {
                applyImportReplace(fileName, jsonText, result)
            }
        }.onFailure { err ->
            _uiState.update {
                it.copy(
                    isLoading = false,
                    errorMessage = err.message ?: "Invalid Meshtastic NodeDB JSON."
                )
            }
        }
    }

    fun confirmPendingImportMerge() {
        val pending = _uiState.value.pendingImport ?: return
        val prevImport = activeImportMutationJob
        activeImportMutationJob = viewModelScope.launch {
            prevImport?.join()
            datasetMutationEpoch++
            activePersistenceJob?.join()
            val outcome = CustomNodeStore.mergeImportedNodeDb(
                existingBaseNodes = importedBaseNodes,
                incomingNodes = pending.incomingResult.nodes,
                storeData = customStoreData
            )
            importedBaseNodes = outcome.mergedBaseNodes
            customStoreData = outcome.updatedStoreData

            val persistedNodes = nodeRepository.mergeImportedNodes(
                incomingNodes = pending.incomingResult.nodes,
                fileName = pending.fileName
            )

            val backupJson = withContext(Dispatchers.Default) {
                CustomNodeStore.buildNodeDbBackupJson(
                    nodes = persistedNodes,
                    selfNode = persistedNodes.firstOrNull { it.isSelf },
                    sourceFileName = pending.fileName
                )
            }
            withContext(Dispatchers.IO) {
                runCatching {
                    CustomNodeStore.saveToFile(customStoreFile, customStoreData)
                    cacheJsonFile.writeText(backupJson, Charsets.UTF_8)
                    val meta = JSONObject().put("fileName", pending.fileName)
                    cacheMetaFile.writeText(meta.toString(), Charsets.UTF_8)
                }
            }
            val shouldFitBounds = _uiState.value.plottedGpsCount == 0
            _uiState.update { it.copy(pendingImport = null) }
            applyParsedResult(
                result = buildParseResult(persistedNodes),
                fileName = pending.fileName,
                hasImportedFile = true,
                triggerFitBounds = shouldFitBounds
            )
        }
    }

    fun confirmPendingImportReplace() {
        val pending = _uiState.value.pendingImport ?: return
        val prevImport = activeImportMutationJob
        activeImportMutationJob = viewModelScope.launch {
            prevImport?.join()
            _uiState.update { it.copy(pendingImport = null) }
            applyImportReplace(pending.fileName, pending.jsonText, pending.incomingResult)
        }
    }

    fun dismissPendingImport() {
        _uiState.update { it.copy(pendingImport = null, isLoading = false) }
    }

    private suspend fun applyImportReplace(
        fileName: String,
        jsonText: String,
        result: NodeDbParseResult
    ) {
        datasetMutationEpoch++
        activePersistenceJob?.join()
        val importedManual = result.nodes.filter { it.isManual }
        val importedRegular = result.nodes.filterNot { it.isManual }
        if (importedManual.isNotEmpty()) {
            val existingManualKeys = customStoreData.manualNodes.mapTo(HashSet()) { it.stableKey }
            val newManual = importedManual.filter { it.stableKey !in existingManualKeys }
            if (newManual.isNotEmpty()) {
                customStoreData = customStoreData.copy(
                    manualNodes = customStoreData.manualNodes + newManual
                )
                withContext(Dispatchers.IO) {
                    runCatching { CustomNodeStore.saveToFile(customStoreFile, customStoreData) }
                }
            }
        }
        val persistedNodes = nodeRepository.replaceNonVirtualNodes(
            incomingNodes = result.nodes,
            fileName = fileName
        )
        importedBaseNodes = persistedNodes.filterNot { it.isManual }
        withContext(Dispatchers.IO) {
            runCatching {
                cacheJsonFile.writeText(jsonText, Charsets.UTF_8)
                val meta = JSONObject().put("fileName", fileName)
                cacheMetaFile.writeText(meta.toString(), Charsets.UTF_8)
            }
        }
        applyParsedResult(buildParseResult(persistedNodes), fileName, hasImportedFile = true, triggerFitBounds = true)
    }

    private fun applyParsedResult(
        result: NodeDbParseResult,
        fileName: String?,
        hasImportedFile: Boolean = true,
        triggerFitBounds: Boolean
    ) {
        sightlineSolveJob?.cancel()
        sightlineSearchDebounceJob?.cancel()
        sightlineTerrainCache.clear()
        aggregateCoverageJob?.cancel()
        aggregateSearchDebounceJob?.cancel()
        inventoryHolder.applyDataset(
            result = result,
            fileName = fileName,
            hasImportedFile = hasImportedFile,
            selectedNode = null
        )
        bleRepository?.seedKnownNodeNames(result.nodes)
        val nextFitId = if (triggerFitBounds) viewportHolder.requestFitBounds() else viewportHolder.state.value.fitBoundsRequestId
        _uiState.update { state ->
            state.copy(
                isLoading = false,
                hasLoadedFile = hasImportedFile,
                loadedFileName = fileName,
                errorMessage = null,
                allNodes = result.nodes,
                selfNode = result.selfNode,
                totalCount = result.totalCount,
                plottedGpsCount = result.plottedGpsCount,
                rfCount = result.rfCount,
                mqttCount = result.mqttCount,
                noGpsCount = result.noGpsCount,
                manualNodeCount = result.nodes.count { it.isManual },
                editedNodeCount = result.nodes.count { it.isEdited },
                selectedNode = null,
                showNoGpsSheet = false,
                showDirectLinksSheet = false,
                measureAnchorA = result.selfNode?.takeIf { it.hasValidGps },
                measureAnchorB = null,
                losPointA = null,
                losPointB = null,
                losCoordinates = emptyList(),
                losElevations = emptyList(),
                losElevationSource = null,
                losResult = null,
                losObservedDiagnostic = null,
                losErrorMessage = null,
                sightlineFresnelResults = emptyMap(),
                sightlineDiagnostics = emptyMap(),
                isSightlinesSolving = false,
                sightlinesSolvedCount = 0,
                sightlinesTotalCount = 0,
                isAggregateCoverageEnabled = false,
                isAggregateCoverageLoading = false,
                aggregateCoverageProgressDone = 0,
                aggregateCoverageProgressTotal = 0,
                aggregateCoverageError = null,
                aggregateCoverageResult = null,
                isInitialCacheRestored = true,
                fitBoundsRequestId = nextFitId
            )
        }
        lastRoomAppliedEpoch = maxOf(lastRoomAppliedEpoch, datasetMutationEpoch)
        if (_uiState.value.showRfSightlines) {
            refreshSightlineFresnelCalculations()
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        val resolver = getApplication<Application>().contentResolver
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    fun updateSearchQuery(query: String) {
        inventoryHolder.updateSearchQuery(query)
        _uiState.update { it.copy(searchQuery = query) }
        scheduleDebouncedFilterRecalc()
    }

    fun toggleShowMqtt() {
        hasUserChangedRfOnlyFilter = true
        inventoryHolder.toggleShowMqtt()
        val nextShowMqtt = !_uiState.value.showMqtt
        _uiState.update { it.copy(showMqtt = nextShowMqtt) }
        notificationPrefsRepo?.setMapFilterRfOnly(!nextShowMqtt)
        if (_uiState.value.showRfSightlines) {
            refreshSightlineFresnelCalculations()
        }
        if (_uiState.value.isAggregateCoverageEnabled) {
            refreshAggregateCoverage()
        }
    }

    fun toggleRfSightlines() {
        inventoryHolder.toggleRfSightlines()
        _uiState.update { it.copy(showRfSightlines = !it.showRfSightlines) }
        refreshSightlineFresnelCalculations()
    }

    fun toggleFavoritesOnly() {
        hasUserChangedFavoritesFilter = true
        inventoryHolder.toggleFavoritesOnly()
        val nextFavOnly = !_uiState.value.favoritesOnly
        _uiState.update { it.copy(favoritesOnly = nextFavOnly) }
        notificationPrefsRepo?.setMapFilterFavoritesOnly(nextFavOnly)
        refreshPostFilterCalculations()
    }

    fun toggleActive24hOnly() {
        hasUserChangedActive24hFilter = true
        inventoryHolder.toggleActive24hOnly()
        val nextActive24h = !_uiState.value.active24hOnly
        _uiState.update { it.copy(active24hOnly = nextActive24h) }
        notificationPrefsRepo?.setMapFilterActive24hOnly(nextActive24h)
        refreshPostFilterCalculations()
    }

    fun setMapPinFilterMode(mode: MapPinFilterMode) {
        inventoryHolder.setPinFilterMode(mode)
        _uiState.update { it.copy(pinFilterMode = mode) }
        refreshPostFilterCalculations()
    }

    fun toggleRoleFilter(role: String) {
        val clean = role.trim()
        if (clean.isEmpty()) return
        inventoryHolder.toggleRoleFilter(clean)
        _uiState.update { state ->
            val next = if (clean in state.selectedRoles) {
                state.selectedRoles - clean
            } else {
                state.selectedRoles + clean
            }
            state.copy(selectedRoles = next)
        }
        refreshPostFilterCalculations()
    }

    fun resetAllFilters() {
        hasUserChangedRfOnlyFilter = true
        hasUserChangedFavoritesFilter = true
        hasUserChangedActive24hFilter = true
        inventoryHolder.resetFilters()
        _uiState.update {
            it.copy(
                searchQuery = "",
                showMqtt = true,
                showRfSightlines = false,
                favoritesOnly = false,
                active24hOnly = false,
                pinFilterMode = MapPinFilterMode.ALL,
                selectedRoles = emptySet()
            )
        }
        notificationPrefsRepo?.setMapFilterRfOnly(false)
        notificationPrefsRepo?.setMapFilterFavoritesOnly(false)
        notificationPrefsRepo?.setMapFilterActive24hOnly(false)
        refreshPostFilterCalculations()
    }

    private fun refreshPostFilterCalculations() {
        if (_uiState.value.showRfSightlines) {
            refreshSightlineFresnelCalculations()
        }
        if (_uiState.value.isAggregateCoverageEnabled) {
            refreshAggregateCoverage()
        }
    }

    private fun scheduleDebouncedFilterRecalc() {
        if (_uiState.value.showRfSightlines && _uiState.value.selfNode?.hasValidGps == true) {
            sightlineSearchDebounceJob?.cancel()
            val job = viewModelScope.launch {
                delay(400L)
                if (_uiState.value.showRfSightlines) {
                    refreshSightlineFresnelCalculations()
                }
            }
            sightlineSearchDebounceJob = job
            coordinator.registerJob("mesh_transient_sightline_debounce", job)
        }
        if (_uiState.value.isAggregateCoverageEnabled) {
            aggregateSearchDebounceJob?.cancel()
            val job = viewModelScope.launch {
                delay(450L)
                if (_uiState.value.isAggregateCoverageEnabled) {
                    refreshAggregateCoverage()
                }
            }
            aggregateSearchDebounceJob = job
            coordinator.registerJob("mesh_transient_agg_debounce", job)
        }
    }

    fun cycleBaseLayer() {
        hasUserChangedBaseLayer = true
        val next = viewportHolder.cycleBaseLayer()
        _uiState.update { it.copy(baseLayer = next) }
        val style = MapBaseStyle.fromBaseLayer(next)
        recordPreferredStyleForThemePairing(style)
        _selectedMapStyle.value = style
        mapStylePrefsRepository.setBaseLayer(next)
    }

    fun selectBaseLayer(layer: MapBaseLayer) {
        hasUserChangedBaseLayer = true
        viewportHolder.selectBaseLayer(layer)
        _uiState.update { it.copy(baseLayer = layer) }
        val style = MapBaseStyle.fromBaseLayer(layer)
        recordPreferredStyleForThemePairing(style)
        _selectedMapStyle.value = style
        mapStylePrefsRepository.setBaseLayer(layer)
    }

    fun selectMapStyle(style: MapBaseStyle) {
        hasUserChangedBaseLayer = true
        recordPreferredStyleForThemePairing(style)
        val layer = style.toBaseLayer()
        viewportHolder.selectBaseLayer(layer)
        _uiState.update { it.copy(baseLayer = layer) }
        _selectedMapStyle.value = style
        mapStylePrefsRepository.setMapStyle(style)
    }

    fun flipToPreviousMapStyle(): MapBaseStyle {
        hasUserChangedBaseLayer = true
        val target = mapStylePrefsRepository.flipToPreviousStyle()
        recordPreferredStyleForThemePairing(target)
        val layer = target.toBaseLayer()
        viewportHolder.selectBaseLayer(layer)
        _uiState.update { it.copy(baseLayer = layer) }
        _selectedMapStyle.value = target
        return target
    }

    private fun recordPreferredStyleForThemePairing(style: MapBaseStyle) {
        if (style.isDarkStyle) {
            lastPreferredDarkMapStyle = style
        } else if (style.isDaylightStyle) {
            lastPreferredLightMapStyle = style
        }
    }

    fun selectNode(node: MeshNode?) {
        if (node != null) {
            _spiderfiedState.value = null
        }
        inventoryHolder.selectNode(node)
        _uiState.update { it.copy(selectedNode = node) }
    }

    fun setNoGpsSheetVisible(visible: Boolean) {
        inventoryHolder.setNoGpsSheetVisible(visible)
        _uiState.update {
            it.copy(
                showNoGpsSheet = visible,
                noGpsSearchQuery = if (visible) it.noGpsSearchQuery else ""
            )
        }
    }

    fun updateNoGpsSearchQuery(query: String) {
        inventoryHolder.updateNoGpsSearchQuery(query)
        _uiState.update { it.copy(noGpsSearchQuery = query) }
    }

    fun requestFitBounds() {
        val nextId = viewportHolder.requestFitBounds()
        _uiState.update { it.copy(fitBoundsRequestId = nextId) }
    }

    fun setTopHeaderDismissed(dismissed: Boolean) {
        _uiState.update { it.copy(isTopHeaderDismissed = dismissed) }
    }

    fun toggleHudMinimized() {
        _uiState.update { it.copy(isHudMinimized = !it.isHudMinimized) }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun toggleChUtilHeatmap() {
        _uiState.update { it.copy(isChUtilHeatmapEnabled = !it.isChUtilHeatmapEnabled) }
    }

    fun setChUtilHeatmapEnabled(enabled: Boolean) {
        _uiState.update { it.copy(isChUtilHeatmapEnabled = enabled) }
    }

    fun setChUtilHeatmapMetric(metric: ChUtilHeatmapMetric) {
        _uiState.update { it.copy(chUtilHeatmapMetric = metric) }
    }

    fun setChUtilHeatmapTimeMode(mode: ChUtilHeatmapTimeMode) {
        _uiState.update { it.copy(chUtilHeatmapTimeMode = mode) }
    }

    fun toggleNeighborLinks() {
        _uiState.update { it.copy(isNeighborLinksEnabled = !it.isNeighborLinksEnabled) }
    }

    fun toggleTerrainGrid() {
        _uiState.update { it.copy(isTerrainGridEnabled = !it.isTerrainGridEnabled) }
    }

    fun toggleAddNodeMode() {
        _uiState.update { state ->
            val entering = !state.isAddNodeMode
            if (entering) {
                losFetchJob?.cancel()
            }
            state.copy(
                isAddNodeMode = entering,
                isLosMode = if (entering) false else state.isLosMode,
                isLosLoading = if (entering) false else state.isLosLoading,
                isMeasureMode = if (entering) false else state.isMeasureMode,
                editingDraft = if (!entering && state.editingDraft?.isPickingCoordinateOnMap == true) {
                    null
                } else {
                    state.editingDraft
                }
            )
        }
    }

    fun openNewNodeEditor(
        lat: Double? = null,
        lon: Double? = null,
        defaultLongName: String? = null,
        defaultShortName: String? = null,
        defaultAltitudeMeters: Int? = null,
        defaultRole: String? = null,
        defaultNotes: String? = null
    ) {
        val existingNodes = _uiState.value.allNodes
        val (genNum, genId) = CustomNodeStore.generateUniqueManualId(existingNodes)
        val suffix = genId.removePrefix("!").takeLast(4).uppercase(Locale.US)
        val draft = NodeEditorDraft(
            originalKey = null,
            isCreatingNew = true,
            isManual = true,
            isEdited = false,
            id = genId,
            num = genNum,
            longName = defaultLongName?.takeIf { it.isNotBlank() } ?: "Node $suffix",
            shortName = defaultShortName?.takeIf { it.isNotBlank() }?.take(4) ?: suffix,
            latitudeText = lat?.let { String.format(Locale.US, "%.6f", it) } ?: "",
            longitudeText = lon?.let { String.format(Locale.US, "%.6f", it) } ?: "",
            altitudeText = defaultAltitudeMeters?.toString() ?: "",
            hwModelText = "HELTEC_V3",
            roleText = defaultRole?.takeIf { it.isNotBlank() } ?: "CLIENT",
            hopsAwayText = "0",
            viaMqtt = false,
            isFavorite = false,
            isSelf = existingNodes.none { it.isSelf },
            snrText = "",
            rssiText = "",
            notesText = defaultNotes.orEmpty(),
            customColorArgb = null,
            maskLocationOnExport = false,
            isPickingCoordinateOnMap = false
        )
        _uiState.update {
            it.copy(
                editingDraft = draft,
                selectedNode = null
            )
        }
    }

    fun openEditNodeEditor(node: MeshNode) {
        if (node.isConfigLocked) return
        val draft = NodeEditorDraft(
            originalKey = node.stableKey,
            isCreatingNew = false,
            isManual = node.isManual,
            isEdited = node.isEdited,
            id = node.id,
            num = node.num,
            longName = node.longName,
            shortName = node.shortName,
            latitudeText = node.latitude?.let { String.format(Locale.US, "%.6f", it) } ?: "",
            longitudeText = node.longitude?.let { String.format(Locale.US, "%.6f", it) } ?: "",
            altitudeText = node.altitude?.toString() ?: "",
            hwModelText = node.hwModel.orEmpty(),
            roleText = node.role.orEmpty(),
            hopsAwayText = node.hopsAway?.toString() ?: "",
            viaMqtt = node.viaMqtt,
            isFavorite = node.isFavorite,
            isSelf = node.isSelf,
            snrText = node.snr?.let { String.format(Locale.US, "%.1f", it) } ?: "",
            rssiText = node.rssi?.toString() ?: "",
            notesText = node.notes.orEmpty(),
            customColorArgb = node.customColorArgb,
            maskLocationOnExport = node.isManual && node.maskLocationOnExport,
            isPickingCoordinateOnMap = false,
            groundElevationMeters = node.groundElevationMeters,
            antennaHeightFeetText = node.antennaHeightFeet?.let { String.format(Locale.US, "%.1f", it).trimEnd('0').trimEnd('.') } ?: "",
            txPowerDbmText = node.txPowerDbm?.let { String.format(Locale.US, "%.1f", it).trimEnd('0').trimEnd('.') } ?: "",
            antennaGainDbiText = node.antennaGainDbi?.let { String.format(Locale.US, "%.1f", it).trimEnd('0').trimEnd('.') } ?: "",
            cableLossDbText = node.cableLossDb?.let { String.format(Locale.US, "%.1f", it).trimEnd('0').trimEnd('.') } ?: "",
            modemPresetText = node.modemPreset.orEmpty(),
            isConfigLocked = node.isConfigLocked,
            avgCurrentDrawMa = node.avgCurrentDrawMa,
            batteryCapacityMah = node.batteryCapacityMah,
            solarPanelWatts = node.solarPanelWatts,
            batteryChemistry = node.batteryChemistry,
            batteryNominalVoltage = node.batteryNominalVoltage,
            panelTiltDegrees = node.panelTiltDegrees
        )
        _uiState.update { it.copy(editingDraft = draft) }
    }

    fun startCoordinatePickForEditor(currentDraft: NodeEditorDraft) {
        _uiState.update {
            it.copy(
                isAddNodeMode = true,
                isLosMode = false,
                isMeasureMode = false,
                editingDraft = currentDraft.copy(isPickingCoordinateOnMap = true)
            )
        }
    }

    fun dismissNodeEditor() {
        _uiState.update {
            it.copy(editingDraft = null)
        }
    }

    fun saveNodeEditorDraft(draft: NodeEditorDraft): String? {
        val targetNode = if (!draft.isCreatingNew && draft.originalKey != null) {
            _uiState.value.allNodes.firstOrNull { it.stableKey == draft.originalKey }
        } else null
        if (draft.isConfigLocked || targetNode?.isConfigLocked == true) {
            return "Site configuration is locked for this deployed node."
        }
        val cleanLongName = draft.longName.trim()
        val cleanShortName = draft.shortName.trim()
        var cleanId = draft.id.trim()
        if (cleanLongName.isEmpty() && cleanShortName.isEmpty() && cleanId.isEmpty()) {
            return "Enter at least a node name or ID."
        }
        if (cleanId.isEmpty()) {
            val (_, generatedId) = CustomNodeStore.generateUniqueManualId(_uiState.value.allNodes)
            cleanId = generatedId
        } else if (!cleanId.startsWith("!") && cleanId.toLongOrNull() != null) {
            cleanId = "!%08x".format(Locale.US, cleanId.toLong() and 0xFFFFFFFFL)
        }

        val parsedNum = draft.num ?: cleanId.removePrefix("!").toLongOrNull(16)
        val latRaw = draft.latitudeText.trim()
        val lonRaw = draft.longitudeText.trim()
        val (latVal, lonVal) = when {
            latRaw.isEmpty() && lonRaw.isEmpty() -> null to null
            latRaw.isEmpty() || lonRaw.isEmpty() -> {
                return "Enter both Latitude and Longitude, or leave both blank for No-GPS."
            }
            else -> {
                val lat = latRaw.toDoubleOrNull()
                val lon = lonRaw.toDoubleOrNull()
                if (lat == null || lon == null || !lat.isFinite() || !lon.isFinite()) {
                    return "Invalid latitude or longitude number."
                }
                if (lat !in -90.0..90.0 || lon !in -180.0..180.0) {
                    return "Latitude must be -90..90 and Longitude -180..180."
                }
                if (abs(lat) < 1e-7 && abs(lon) < 1e-7) {
                    return "Coordinates 0, 0 are treated as invalid GPS by Meshtastic."
                }
                lat to lon
            }
        }

        val altRaw = draft.altitudeText.trim()
        val altVal = if (altRaw.isEmpty()) null else altRaw.toIntOrNull()
            ?: return "Altitude must be a whole number in meters."

        val hopsRaw = draft.hopsAwayText.trim()
        val hopsVal = if (hopsRaw.isEmpty()) null else {
            val parsed = hopsRaw.toIntOrNull()
            if (parsed == null || parsed < 0) return "Hops Away must be 0 or greater."
            parsed
        }

        val snrRaw = draft.snrText.trim()
        val snrVal = if (snrRaw.isEmpty()) null else snrRaw.toDoubleOrNull()?.takeIf { it.isFinite() }
            ?: return "SNR must be a valid number."

        val rssiRaw = draft.rssiText.trim()
        val rssiVal = if (rssiRaw.isEmpty()) null else rssiRaw.toIntOrNull()
            ?: return "RSSI must be a whole integer (e.g. -85)."

        val antennaHeightRaw = draft.antennaHeightFeetText.trim()
        val antennaHeightVal = if (antennaHeightRaw.isEmpty()) null else {
            antennaHeightRaw.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
                ?: return "Mast height must be 0 or greater (feet)."
        }

        val txPowerRaw = draft.txPowerDbmText.trim()
        val txPowerVal = if (txPowerRaw.isEmpty()) null else {
            txPowerRaw.toDoubleOrNull()?.takeIf { it.isFinite() }?.coerceIn(
                HardwarePowerDefaults.MIN_TX_POWER_DBM.toDouble(),
                HardwarePowerDefaults.MAX_TX_POWER_DBM.toDouble()
            ) ?: return "TX power must be a valid number (dBm)."
        }

        val antennaGainRaw = draft.antennaGainDbiText.trim()
        val antennaGainVal = if (antennaGainRaw.isEmpty()) null else {
            antennaGainRaw.toDoubleOrNull()?.takeIf { it.isFinite() }
                ?: return "Antenna gain must be a valid number (dBi)."
        }

        val cableLossRaw = draft.cableLossDbText.trim()
        val cableLossVal = if (cableLossRaw.isEmpty()) null else {
            cableLossRaw.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
                ?: return "Cable loss must be 0 or greater (dB)."
        }

        val modemPresetVal = draft.modemPresetText.trim().ifEmpty { null }
        val hwVal = draft.hwModelText.trim().ifEmpty { null }
        val roleVal = draft.roleText.trim().ifEmpty { null }
        val notesVal = draft.notesText.trim().ifEmpty { null }
        val finalShortName = cleanShortName.ifEmpty {
            cleanLongName.take(4).uppercase(Locale.US).ifEmpty {
                cleanId.removePrefix("!").takeLast(4).uppercase(Locale.US)
            }
        }
        val finalLongName = cleanLongName.ifEmpty { finalShortName }

        datasetMutationEpoch++

        // Clear any competing self override if the user explicitly marks this node as Self
        var updatedStore = customStoreData
        if (draft.isSelf) {
            updatedStore = updatedStore.copy(
                manualNodes = updatedStore.manualNodes.map {
                    if (it.isSelf) it.copy(isSelf = false) else it
                },
                overrides = updatedStore.overrides.mapValues { (_, ov) ->
                    if (ov.isSelf) ov.copy(isSelf = false) else ov
                }
            )
            importedBaseNodes = importedBaseNodes.map {
                if (it.isSelf) it.copy(isSelf = false) else it
            }
        }

        val savedTargetKey: String
        val savedRoomNode: MeshNode
        val roomOverrideLocation: Boolean
        val roomOverrideTelemetry: Boolean
        val roomOverrideName: Boolean
        var previousIdToRemove: String? = null

        if (draft.isCreatingNew || draft.isManual) {
            val existingIdx = if (!draft.isCreatingNew && draft.originalKey != null) {
                updatedStore.manualNodes.indexOfFirst { it.stableKey == draft.originalKey }
            } else -1

            val existingBase = existingIdx.takeIf { it >= 0 }?.let { updatedStore.manualNodes[it] }
                ?: draft.originalKey?.let { key -> _uiState.value.allNodes.firstOrNull { it.stableKey == key } }

            val coordsChanged = existingBase != null && (
                (existingBase.latitude == null) != (latVal == null) ||
                    (existingBase.longitude == null) != (lonVal == null) ||
                    (existingBase.latitude != null && latVal != null && abs(existingBase.latitude - latVal) > 1e-6) ||
                    (existingBase.longitude != null && lonVal != null && abs(existingBase.longitude - lonVal) > 1e-6)
                )
            val resolvedGroundElev = if (coordsChanged) null else (draft.groundElevationMeters ?: existingBase?.groundElevationMeters)

            val newNodeBase = MeshNode(
                num = parsedNum,
                id = cleanId,
                longName = finalLongName,
                shortName = finalShortName,
                hwModel = hwVal,
                role = roleVal,
                latitude = latVal,
                longitude = lonVal,
                altitude = altVal,
                hopsAway = hopsVal,
                viaMqtt = draft.viaMqtt,
                isFavorite = draft.isFavorite,
                isSelf = draft.isSelf,
                snr = snrVal,
                rssi = rssiVal,
                lastHeard = existingBase?.lastHeard ?: Instant.now().epochSecond,
                deviceMetrics = existingBase?.deviceMetrics,
                environmentMetrics = existingBase?.environmentMetrics,
                rawJson = "",
                customColorArgb = draft.customColorArgb,
                isManual = true,
                notes = notesVal,
                isEdited = existingBase != null,
                maskLocationOnExport = draft.maskLocationOnExport,
                neighborLinks = existingBase?.neighborLinks ?: emptyList(),
                groundElevationMeters = resolvedGroundElev,
                antennaHeightFeet = antennaHeightVal,
                txPowerDbm = txPowerVal,
                antennaGainDbi = antennaGainVal,
                cableLossDb = cableLossVal,
                modemPreset = modemPresetVal,
                batteryChemistry = BatteryChemistry.fromId(draft.batteryChemistry).id,
                batteryNominalVoltage = draft.batteryNominalVoltage.coerceIn(3.0f, 24.0f),
                batteryCapacityMah = draft.batteryCapacityMah.coerceIn(500, 50_000),
                avgCurrentDrawMa = draft.avgCurrentDrawMa.coerceIn(1.0f, 250.0f),
                solarPanelWatts = draft.solarPanelWatts.coerceIn(0.0f, 100.0f),
                panelTiltDegrees = draft.panelTiltDegrees.coerceIn(0, 90),
                chargeControllerType = existingBase?.chargeControllerType ?: SolarHardwareConfig.DEFAULT_SANDBOX.chargeControllerType,
                controllerEfficiencyPct = existingBase?.controllerEfficiencyPct ?: SolarHardwareConfig.DEFAULT_SANDBOX.controllerEfficiencyPct,
                winterHeaterWatts = existingBase?.winterHeaterWatts ?: SolarHardwareConfig.DEFAULT_SANDBOX.winterHeaterWatts,
                heaterDutyCyclePct = existingBase?.heaterDutyCyclePct ?: SolarHardwareConfig.DEFAULT_SANDBOX.heaterDutyCyclePct,
                winterDeratingPct = existingBase?.winterDeratingPct ?: SolarHardwareConfig.DEFAULT_SANDBOX.winterDeratingPct
            )
            val newNode = newNodeBase.copy(
                rawJson = CustomNodeStore.serializeNodeToJsonObject(newNodeBase).toString(2)
            )
            savedTargetKey = newNode.stableKey
            if (draft.originalKey != null && draft.originalKey != savedTargetKey) {
                previousIdToRemove = draft.originalKey
            }
            val nextManualList = updatedStore.manualNodes.toMutableList()
            if (existingIdx >= 0) {
                nextManualList[existingIdx] = newNode
            } else {
                nextManualList += newNode
            }
            updatedStore = updatedStore.copy(manualNodes = nextManualList)
            savedRoomNode = newNode
            roomOverrideLocation = true
            roomOverrideTelemetry = false
            roomOverrideName = true
        } else {
            val originalKey = draft.originalKey ?: cleanId.lowercase(Locale.US)
            val prevOv = updatedStore.overrides[originalKey]
            val baseNode = importedBaseNodes.firstOrNull { it.stableKey == originalKey }
            val currentUiNode = _uiState.value.allNodes.firstOrNull { it.stableKey == originalKey }

            fun coordsMatch(a: Double?, b: Double?): Boolean =
                (a == null && b == null) || (a != null && b != null && abs(a - b) <= 1e-5)

            fun snrMatch(a: Double?, b: Double?): Boolean =
                (a == null && b == null) || (a != null && b != null && abs(a - b) <= 0.06)

            val refLat = prevOv?.latitude ?: baseNode?.latitude ?: currentUiNode?.latitude
            val refLon = prevOv?.longitude ?: baseNode?.longitude ?: currentUiNode?.longitude
            val refAlt = prevOv?.altitude ?: baseNode?.altitude ?: currentUiNode?.altitude
            val coordsChanged = !coordsMatch(latVal, refLat) || !coordsMatch(lonVal, refLon)
            val overrideLocation = (prevOv?.overrideLocation == true) ||
                coordsChanged ||
                altVal != refAlt

            val refHops = prevOv?.hopsAway ?: baseNode?.hopsAway ?: currentUiNode?.hopsAway
            val refSnr = prevOv?.snr ?: baseNode?.snr ?: currentUiNode?.snr
            val refRssi = prevOv?.rssi ?: baseNode?.rssi ?: currentUiNode?.rssi
            val refMqtt = prevOv?.viaMqtt ?: baseNode?.viaMqtt ?: currentUiNode?.viaMqtt ?: draft.viaMqtt
            val overrideTelemetry = (prevOv?.overrideTelemetry == true) ||
                hopsVal != refHops ||
                !snrMatch(snrVal, refSnr) ||
                rssiVal != refRssi ||
                draft.viaMqtt != refMqtt

            val refLongName = prevOv?.longName ?: baseNode?.longName ?: currentUiNode?.longName
            val refShortName = prevOv?.shortName ?: baseNode?.shortName ?: currentUiNode?.shortName
            val overrideName = (prevOv?.overrideName == true) ||
                finalLongName != refLongName ||
                finalShortName != refShortName

            val resolvedGroundElev = if (coordsChanged) {
                null
            } else {
                draft.groundElevationMeters ?: prevOv?.groundElevationMeters ?: currentUiNode?.groundElevationMeters
            }

            val override = NodeOverride(
                targetKey = originalKey,
                id = cleanId,
                num = parsedNum,
                longName = finalLongName,
                shortName = finalShortName,
                hwModel = hwVal,
                role = roleVal,
                latitude = latVal,
                longitude = lonVal,
                altitude = altVal,
                hopsAway = hopsVal,
                viaMqtt = draft.viaMqtt,
                isFavorite = draft.isFavorite,
                isSelf = draft.isSelf,
                snr = snrVal,
                rssi = rssiVal,
                notes = notesVal,
                customColorArgb = draft.customColorArgb,
                overrideLocation = overrideLocation,
                overrideTelemetry = overrideTelemetry,
                overrideName = overrideName,
                groundElevationMeters = resolvedGroundElev,
                antennaHeightFeet = antennaHeightVal,
                txPowerDbm = txPowerVal,
                antennaGainDbi = antennaGainVal,
                cableLossDb = cableLossVal,
                modemPreset = modemPresetVal,
                batteryChemistry = BatteryChemistry.fromId(draft.batteryChemistry).id,
                batteryNominalVoltage = draft.batteryNominalVoltage.coerceIn(3.0f, 24.0f),
                batteryCapacityMah = draft.batteryCapacityMah.coerceIn(500, 50_000),
                avgCurrentDrawMa = draft.avgCurrentDrawMa.coerceIn(1.0f, 250.0f),
                solarPanelWatts = draft.solarPanelWatts.coerceIn(0.0f, 100.0f),
                panelTiltDegrees = draft.panelTiltDegrees.coerceIn(0, 90),
                chargeControllerType = prevOv?.chargeControllerType ?: currentUiNode?.chargeControllerType,
                controllerEfficiencyPct = prevOv?.controllerEfficiencyPct ?: currentUiNode?.controllerEfficiencyPct,
                winterHeaterWatts = prevOv?.winterHeaterWatts ?: currentUiNode?.winterHeaterWatts,
                heaterDutyCyclePct = prevOv?.heaterDutyCyclePct ?: currentUiNode?.heaterDutyCyclePct,
                winterDeratingPct = prevOv?.winterDeratingPct ?: currentUiNode?.winterDeratingPct
            )
            savedTargetKey = cleanId.lowercase(Locale.US).ifBlank { originalKey }
            if (originalKey != savedTargetKey) {
                previousIdToRemove = originalKey
            }
            val nextOverrides = updatedStore.overrides.toMutableMap().apply {
                this[originalKey] = override
            }
            updatedStore = updatedStore.copy(overrides = nextOverrides)

            val seedNode = baseNode ?: currentUiNode
            savedRoomNode = if (seedNode != null) {
                override.applyTo(seedNode)
            } else {
                MeshNode(
                    num = parsedNum,
                    id = cleanId,
                    longName = finalLongName,
                    shortName = finalShortName,
                    hwModel = hwVal,
                    role = roleVal,
                    latitude = latVal,
                    longitude = lonVal,
                    altitude = altVal,
                    hopsAway = hopsVal,
                    viaMqtt = draft.viaMqtt,
                    isFavorite = draft.isFavorite,
                    isSelf = draft.isSelf,
                    snr = snrVal,
                    rssi = rssiVal,
                    lastHeard = currentUiNode?.lastHeard,
                    deviceMetrics = currentUiNode?.deviceMetrics,
                    environmentMetrics = currentUiNode?.environmentMetrics,
                    rawJson = "{}",
                    customColorArgb = draft.customColorArgb,
                    isManual = false,
                    notes = notesVal,
                    isEdited = true,
                    groundElevationMeters = resolvedGroundElev,
                    antennaHeightFeet = antennaHeightVal,
                    txPowerDbm = txPowerVal,
                    antennaGainDbi = antennaGainVal,
                    cableLossDb = cableLossVal,
                    modemPreset = modemPresetVal
                )
            }
            roomOverrideLocation = overrideLocation
            roomOverrideTelemetry = overrideTelemetry
            roomOverrideName = overrideName
        }

        customStoreData = updatedStore
        persistCustomStoreAsync(updatedStore)
        val prevPersist = activePersistenceJob
        activePersistenceJob = viewModelScope.launch {
            prevPersist?.join()
            nodeRepository.saveNode(
                node = savedRoomNode,
                overrideLocation = roomOverrideLocation,
                overrideTelemetry = roomOverrideTelemetry,
                overrideName = roomOverrideName,
                previousIdToRemove = previousIdToRemove
            )
        }
        recomputeMergedNodesAfterEdit(
            focusKey = savedTargetKey,
            keepInspectorOpen = !draft.isCreatingNew && _uiState.value.selectedNode != null
        )
        _uiState.update {
            it.copy(
                isAddNodeMode = false,
                editingDraft = null
            )
        }
        return null
    }

    fun deleteManualNode(node: MeshNode) {
        if (!node.isManual) return
        datasetMutationEpoch++
        val key = node.stableKey
        val nextManual = customStoreData.manualNodes.filterNot { it.stableKey == key }
        val nextOverrides = customStoreData.overrides.filterKeys { it != key }
        val updatedStore = customStoreData.copy(manualNodes = nextManual, overrides = nextOverrides)
        customStoreData = updatedStore
        persistCustomStoreAsync(updatedStore)
        val prevPersist = activePersistenceJob
        activePersistenceJob = viewModelScope.launch {
            prevPersist?.join()
            nodeRepository.deleteNodeById(key)
        }
        recomputeMergedNodesAfterEdit(focusKey = null, keepInspectorOpen = false)
    }

    fun revertNodeEdits(node: MeshNode) {
        if (node.isManual || node.isConfigLocked) return
        datasetMutationEpoch++
        val matchKey = importedBaseNodes.firstOrNull { base ->
            val ov = customStoreData.overrides[base.stableKey]
            base.stableKey == node.stableKey ||
                (ov != null && ov.id.equals(node.id, ignoreCase = true) && ov.num == node.num)
        }?.stableKey ?: node.stableKey

        val baseNode = importedBaseNodes.firstOrNull { it.stableKey == matchKey }?.copy(isEdited = false)
        if (customStoreData.overrides.containsKey(matchKey)) {
            val updatedStore = customStoreData.copy(
                overrides = customStoreData.overrides - matchKey
            )
            customStoreData = updatedStore
            persistCustomStoreAsync(updatedStore)
        }
        val prevPersist = activePersistenceJob
        activePersistenceJob = viewModelScope.launch {
            prevPersist?.join()
            nodeRepository.revertNodeEdits(matchKey, baseNode)
        }
        recomputeMergedNodesAfterEdit(focusKey = matchKey, keepInspectorOpen = true)
    }

    fun setNodeConfigLocked(node: MeshNode, locked: Boolean) {
        datasetMutationEpoch++
        val matchKey = importedBaseNodes.firstOrNull { base ->
            val ov = customStoreData.overrides[base.stableKey]
            base.stableKey == node.stableKey ||
                (ov != null && ov.id.equals(node.id, ignoreCase = true) && ov.num == node.num)
        }?.stableKey ?: node.stableKey

        var updatedStore = customStoreData
        if (node.isManual) {
            val nextManual = updatedStore.manualNodes.map { existing ->
                if (existing.stableKey == node.stableKey || existing.stableKey == matchKey) {
                    val updatedNode = existing.copy(isConfigLocked = locked)
                    updatedNode.copy(rawJson = CustomNodeStore.serializeNodeToJsonObject(updatedNode).toString(2))
                } else {
                    existing
                }
            }
            updatedStore = updatedStore.copy(manualNodes = nextManual)
        } else {
            importedBaseNodes = importedBaseNodes.map { base ->
                if (base.stableKey == matchKey) base.copy(isConfigLocked = locked) else base
            }
            val prevOv = updatedStore.overrides[matchKey]
            val nextOv = if (prevOv != null) {
                prevOv.copy(isConfigLocked = locked)
            } else {
                NodeOverride.fromNode(
                    targetKey = matchKey,
                    node = node.copy(isConfigLocked = locked),
                    overrideLocation = false,
                    overrideTelemetry = false,
                    overrideName = false
                )
            }
            updatedStore = updatedStore.copy(
                overrides = updatedStore.overrides.toMutableMap().apply {
                    this[matchKey] = nextOv
                }
            )
        }
        customStoreData = updatedStore
        persistCustomStoreAsync(updatedStore)
        val prevPersist = activePersistenceJob
        activePersistenceJob = viewModelScope.launch {
            prevPersist?.join()
            nodeRepository.setNodeConfigLocked(matchKey, locked)
        }
        val keepInspector = _uiState.value.selectedNode?.let {
            it.stableKey == node.stableKey || it.stableKey == matchKey
        } == true
        recomputeMergedNodesAfterEdit(focusKey = matchKey, keepInspectorOpen = keepInspector)
    }

    fun setNodeFavorite(node: MeshNode, isFavorite: Boolean) {
        datasetMutationEpoch++
        val matchKey = importedBaseNodes.firstOrNull { base ->
            val ov = customStoreData.overrides[base.stableKey]
            base.stableKey == node.stableKey ||
                (ov != null && ov.id.equals(node.id, ignoreCase = true) && ov.num == node.num)
        }?.stableKey ?: node.stableKey

        var updatedStore = customStoreData
        if (node.isManual) {
            val nextManual = updatedStore.manualNodes.map { existing ->
                if (existing.stableKey == node.stableKey || existing.stableKey == matchKey) {
                    val updatedNode = existing.copy(isFavorite = isFavorite)
                    updatedNode.copy(rawJson = CustomNodeStore.serializeNodeToJsonObject(updatedNode).toString(2))
                } else {
                    existing
                }
            }
            updatedStore = updatedStore.copy(manualNodes = nextManual)
        } else {
            importedBaseNodes = importedBaseNodes.map { base ->
                if (base.stableKey == matchKey) base.copy(isFavorite = isFavorite) else base
            }
            val prevOv = updatedStore.overrides[matchKey]
            val nextOv = if (prevOv != null) {
                prevOv.copy(isFavorite = isFavorite)
            } else {
                NodeOverride.fromNode(
                    targetKey = matchKey,
                    node = node.copy(isFavorite = isFavorite),
                    overrideLocation = false,
                    overrideTelemetry = false,
                    overrideName = false
                )
            }
            updatedStore = updatedStore.copy(
                overrides = updatedStore.overrides.toMutableMap().apply {
                    this[matchKey] = nextOv
                }
            )
        }
        customStoreData = updatedStore
        persistCustomStoreAsync(updatedStore)
        val prevPersist = activePersistenceJob
        activePersistenceJob = viewModelScope.launch {
            prevPersist?.join()
            nodeRepository.setNodeFavorite(matchKey, isFavorite)
        }
        val keepInspector = _uiState.value.selectedNode?.let {
            it.stableKey == node.stableKey || it.stableKey == matchKey
        } == true
        recomputeMergedNodesAfterEdit(focusKey = matchKey, keepInspectorOpen = keepInspector)
    }

    fun toggleNodeFavoriteByNum(nodeNum: Int) {
        val matchingNode = _uiState.value.allNodes.firstOrNull { n ->
            (n.num ?: n.id.trim().removePrefix("!").toLongOrNull(16))?.toInt() == nodeNum
        }
        if (matchingNode != null) {
            setNodeFavorite(matchingNode, !matchingNode.isFavorite)
            return
        }
        val prevPersist = activePersistenceJob
        activePersistenceJob = viewModelScope.launch {
            prevPersist?.join()
            nodeRepository.toggleNodeFavoriteByNum(nodeNum)
        }
    }

    fun updateNodeSolarConfig(node: MeshNode, rawConfig: SolarHardwareConfig) {
        if (node.isConfigLocked) return
        val config = rawConfig.normalized()
        datasetMutationEpoch++
        val matchKey = importedBaseNodes.firstOrNull { base ->
            val ov = customStoreData.overrides[base.stableKey]
            base.stableKey == node.stableKey ||
                (ov != null && ov.id.equals(node.id, ignoreCase = true) && ov.num == node.num)
        }?.stableKey ?: node.stableKey

        var updatedStore = customStoreData
        if (node.isManual) {
            val nextManual = updatedStore.manualNodes.map { existing ->
                if (existing.stableKey == node.stableKey || existing.stableKey == matchKey) {
                    val updatedNode = existing.copy(
                        batteryChemistry = config.batteryChemistry,
                        batteryNominalVoltage = config.batteryNominalVoltage,
                        batteryCapacityMah = config.batteryCapacityMah,
                        avgCurrentDrawMa = config.avgCurrentDrawMa,
                        solarPanelWatts = config.solarPanelWatts,
                        panelTiltDegrees = config.panelTiltDegrees,
                        chargeControllerType = config.chargeControllerType,
                        controllerEfficiencyPct = config.controllerEfficiencyPct,
                        winterHeaterWatts = config.winterHeaterWatts,
                        heaterDutyCyclePct = config.heaterDutyCyclePct,
                        winterDeratingPct = config.winterDeratingPct
                    )
                    updatedNode.copy(rawJson = CustomNodeStore.serializeNodeToJsonObject(updatedNode).toString(2))
                } else {
                    existing
                }
            }
            updatedStore = updatedStore.copy(manualNodes = nextManual)
        } else {
            importedBaseNodes = importedBaseNodes.map { base ->
                if (base.stableKey == matchKey) {
                    base.copy(
                        batteryChemistry = config.batteryChemistry,
                        batteryNominalVoltage = config.batteryNominalVoltage,
                        batteryCapacityMah = config.batteryCapacityMah,
                        avgCurrentDrawMa = config.avgCurrentDrawMa,
                        solarPanelWatts = config.solarPanelWatts,
                        panelTiltDegrees = config.panelTiltDegrees,
                        chargeControllerType = config.chargeControllerType,
                        controllerEfficiencyPct = config.controllerEfficiencyPct,
                        winterHeaterWatts = config.winterHeaterWatts,
                        heaterDutyCyclePct = config.heaterDutyCyclePct,
                        winterDeratingPct = config.winterDeratingPct
                    )
                } else base
            }
            val prevOv = updatedStore.overrides[matchKey]
            val nextOv = (prevOv ?: NodeOverride.fromNode(
                targetKey = matchKey,
                node = node,
                overrideLocation = false,
                overrideTelemetry = false,
                overrideName = false
            )).copy(
                batteryChemistry = config.batteryChemistry,
                batteryNominalVoltage = config.batteryNominalVoltage,
                batteryCapacityMah = config.batteryCapacityMah,
                avgCurrentDrawMa = config.avgCurrentDrawMa,
                solarPanelWatts = config.solarPanelWatts,
                panelTiltDegrees = config.panelTiltDegrees,
                chargeControllerType = config.chargeControllerType,
                controllerEfficiencyPct = config.controllerEfficiencyPct,
                winterHeaterWatts = config.winterHeaterWatts,
                heaterDutyCyclePct = config.heaterDutyCyclePct,
                winterDeratingPct = config.winterDeratingPct
            )
            updatedStore = updatedStore.copy(
                overrides = updatedStore.overrides.toMutableMap().apply {
                    this[matchKey] = nextOv
                }
            )
        }
        customStoreData = updatedStore
        persistCustomStoreAsync(updatedStore)
        val prevPersist = activePersistenceJob
        activePersistenceJob = viewModelScope.launch {
            prevPersist?.join()
            nodeRepository.updateNodeSolarHardware(matchKey, config)
        }
        val keepInspector = _uiState.value.selectedNode?.let {
            it.stableKey == node.stableKey || it.stableKey == matchKey
        } == true
        recomputeMergedNodesAfterEdit(focusKey = matchKey, keepInspectorOpen = keepInspector)
    }

    fun updateNodeRfConfig(
        node: MeshNode,
        antennaHeightFeet: Double?,
        txPowerDbm: Double?,
        antennaGainDbi: Double?,
        cableLossDb: Double?,
        hwModel: String?,
        avgCurrentDrawMa: Float = node.avgCurrentDrawMa,
        batteryCapacityMah: Int = node.batteryCapacityMah,
        solarPanelWatts: Float = node.solarPanelWatts,
        batteryChemistry: String = node.batteryChemistry,
        batteryNominalVoltage: Float = node.batteryNominalVoltage,
        panelTiltDegrees: Int = node.panelTiltDegrees
    ) {
        if (node.isConfigLocked) return
        val clampedMastFt = antennaHeightFeet?.coerceIn(
            HardwarePowerDefaults.MIN_MAST_HEIGHT_FT.toDouble(),
            HardwarePowerDefaults.MAX_MAST_HEIGHT_FT.toDouble()
        )
        val clampedTxDbm = txPowerDbm?.coerceIn(
            HardwarePowerDefaults.MIN_TX_POWER_DBM.toDouble(),
            HardwarePowerDefaults.MAX_TX_POWER_DBM.toDouble()
        )
        val clampedGainDbi = antennaGainDbi?.coerceIn(
            HardwarePowerDefaults.MIN_ANTENNA_GAIN_DBI.toDouble(),
            HardwarePowerDefaults.MAX_ANTENNA_GAIN_DBI.toDouble()
        )
        val clampedLossDb = cableLossDb?.coerceIn(
            HardwarePowerDefaults.MIN_CABLE_LOSS_DB.toDouble(),
            HardwarePowerDefaults.MAX_CABLE_LOSS_DB.toDouble()
        )
        val normalizedHw = hwModel?.trim()?.ifEmpty { null }
        val normalizedChem = BatteryChemistry.fromId(batteryChemistry).id
        val clampedVolt = batteryNominalVoltage.coerceIn(3.0f, 24.0f)
        val clampedMah = batteryCapacityMah.coerceIn(500, 50_000)
        val clampedDrawMa = avgCurrentDrawMa.coerceIn(1.0f, 250.0f)
        val clampedSolarW = solarPanelWatts.coerceIn(0.0f, 100.0f)
        val clampedTiltDeg = panelTiltDegrees.coerceIn(0, 90)

        datasetMutationEpoch++
        val matchKey = importedBaseNodes.firstOrNull { base ->
            val ov = customStoreData.overrides[base.stableKey]
            base.stableKey == node.stableKey ||
                (ov != null && ov.id.equals(node.id, ignoreCase = true) && ov.num == node.num)
        }?.stableKey ?: node.stableKey

        var updatedStore = customStoreData
        if (node.isManual) {
            val nextManual = updatedStore.manualNodes.map { existing ->
                if (existing.stableKey == node.stableKey || existing.stableKey == matchKey) {
                    val updatedNode = existing.copy(
                        antennaHeightFeet = clampedMastFt,
                        txPowerDbm = clampedTxDbm,
                        antennaGainDbi = clampedGainDbi,
                        cableLossDb = clampedLossDb,
                        hwModel = normalizedHw ?: existing.hwModel,
                        batteryChemistry = normalizedChem,
                        batteryNominalVoltage = clampedVolt,
                        batteryCapacityMah = clampedMah,
                        avgCurrentDrawMa = clampedDrawMa,
                        solarPanelWatts = clampedSolarW,
                        panelTiltDegrees = clampedTiltDeg,
                        isEdited = true
                    )
                    updatedNode.copy(rawJson = CustomNodeStore.serializeNodeToJsonObject(updatedNode).toString(2))
                } else existing
            }
            updatedStore = updatedStore.copy(manualNodes = nextManual)
        } else {
            importedBaseNodes = importedBaseNodes.map { base ->
                if (base.stableKey == matchKey) {
                    base.copy(
                        antennaHeightFeet = clampedMastFt,
                        txPowerDbm = clampedTxDbm,
                        antennaGainDbi = clampedGainDbi,
                        cableLossDb = clampedLossDb,
                        hwModel = normalizedHw ?: base.hwModel,
                        batteryChemistry = normalizedChem,
                        batteryNominalVoltage = clampedVolt,
                        batteryCapacityMah = clampedMah,
                        avgCurrentDrawMa = clampedDrawMa,
                        solarPanelWatts = clampedSolarW,
                        panelTiltDegrees = clampedTiltDeg,
                        isEdited = true
                    )
                } else base
            }
            val prevOv = updatedStore.overrides[matchKey]
            val nextOv = (prevOv ?: NodeOverride.fromNode(
                targetKey = matchKey,
                node = node,
                overrideLocation = false,
                overrideTelemetry = false,
                overrideName = false
            )).copy(
                antennaHeightFeet = clampedMastFt,
                txPowerDbm = clampedTxDbm,
                antennaGainDbi = clampedGainDbi,
                cableLossDb = clampedLossDb,
                hwModel = normalizedHw ?: prevOv?.hwModel ?: node.hwModel,
                batteryChemistry = normalizedChem,
                batteryNominalVoltage = clampedVolt,
                batteryCapacityMah = clampedMah,
                avgCurrentDrawMa = clampedDrawMa,
                solarPanelWatts = clampedSolarW,
                panelTiltDegrees = clampedTiltDeg
            )
            updatedStore = updatedStore.copy(
                overrides = updatedStore.overrides.toMutableMap().apply {
                    this[matchKey] = nextOv
                }
            )
        }
        customStoreData = updatedStore
        persistCustomStoreAsync(updatedStore)
        val prevPersist = activePersistenceJob
        activePersistenceJob = viewModelScope.launch {
            prevPersist?.join()
            nodeRepository.updateNodeRfConfig(
                nodeId = matchKey,
                antennaHeightFeet = clampedMastFt,
                txPowerDbm = clampedTxDbm,
                antennaGainDbi = clampedGainDbi,
                cableLossDb = clampedLossDb,
                hwModel = normalizedHw ?: node.hwModel,
                batteryChemistry = normalizedChem,
                batteryNominalVoltage = clampedVolt,
                batteryCapacityMah = clampedMah,
                avgCurrentDrawMa = clampedDrawMa,
                solarPanelWatts = clampedSolarW,
                panelTiltDegrees = clampedTiltDeg
            )
        }
        val keepInspector = _uiState.value.selectedNode?.let {
            it.stableKey == node.stableKey || it.stableKey == matchKey
        } == true
        recomputeMergedNodesAfterEdit(focusKey = matchKey, keepInspectorOpen = keepInspector)
    }

    fun buildNodeDbBackupJson(): String {
        val state = _uiState.value
        return CustomNodeStore.buildNodeDbBackupJson(
            nodes = state.allNodes,
            selfNode = state.selfNode,
            sourceFileName = state.loadedFileName
        )
    }

    private fun persistCustomStoreAsync(data: CustomNodeStoreData) {
        val prevJob = activeCustomStoreJob
        activeCustomStoreJob = viewModelScope.launch(Dispatchers.IO) {
            prevJob?.join()
            runCatching { CustomNodeStore.saveToFile(customStoreFile, data) }
        }
    }

    private fun recomputeMergedNodesAfterEdit(focusKey: String?, keepInspectorOpen: Boolean) {
        sightlineTerrainCache.clear()
        val merged = CustomNodeStore.mergeNodes(importedBaseNodes, customStoreData)
        val updatedSelected = if (keepInspectorOpen && focusKey != null) {
            merged.nodes.firstOrNull { it.stableKey == focusKey }
        } else null
        inventoryHolder.applyDataset(
            result = merged,
            fileName = _uiState.value.loadedFileName,
            hasImportedFile = _uiState.value.hasLoadedFile,
            selectedNode = updatedSelected
        )
        _uiState.update { state ->
            state.copy(
                allNodes = merged.nodes,
                selfNode = merged.selfNode,
                totalCount = merged.totalCount,
                plottedGpsCount = merged.plottedGpsCount,
                rfCount = merged.rfCount,
                mqttCount = merged.mqttCount,
                noGpsCount = merged.noGpsCount,
                manualNodeCount = merged.nodes.count { it.isManual },
                editedNodeCount = merged.nodes.count { it.isEdited },
                selectedNode = updatedSelected,
                sightlineFresnelResults = emptyMap(),
                sightlineDiagnostics = emptyMap()
            )
        }
        if (_uiState.value.showRfSightlines) {
            refreshSightlineFresnelCalculations()
        }
    }

    fun toggleMeasureMode() {
        _uiState.update { state ->
            val entering = !state.isMeasureMode
            state.copy(
                isMeasureMode = entering,
                isAddNodeMode = if (entering) false else state.isAddNodeMode,
                isLosMode = if (entering) false else state.isLosMode,
                showRfSightlines = if (entering) true else state.showRfSightlines,
                measureAnchorA = if (entering) {
                    state.measureAnchorA ?: state.selfNode?.takeIf { it.hasValidGps }
                } else null,
                measureAnchorB = if (entering) state.measureAnchorB else null
            )
        }
    }

    fun onMapNodeClick(node: MeshNode) {
        _spiderfiedState.value = null
        if (_uiState.value.isLosMode) {
            if (!node.hasValidGps) return
            val endpoint = LosEndpoint(
                latitude = node.latitude!!,
                longitude = node.longitude!!,
                label = node.displayLongName,
                shortLabel = node.displayShortName,
                node = node
            )
            assignLosEndpoint(endpoint)
            return
        }

        _uiState.update { state ->
            if (!state.isMeasureMode) {
                state.copy(selectedNode = node)
            } else {
                when {
                    state.measureAnchorA == null -> state.copy(measureAnchorA = node)
                    state.measureAnchorB == null -> {
                        if (node.id == state.measureAnchorA.id && node.num == state.measureAnchorA.num) {
                            state
                        } else {
                            state.copy(measureAnchorB = node)
                        }
                    }
                    else -> state.copy(measureAnchorA = node, measureAnchorB = null)
                }
            }
        }
    }

    fun toggleLosMode() {
        val current = _uiState.value
        val entering = !current.isLosMode
        if (!entering) {
            losFetchJob?.cancel()
            _uiState.update { it.copy(isLosMode = false, isLosLoading = false) }
            return
        }
        val prefillA = current.losPointA ?: current.selfNode?.takeIf { it.hasValidGps }?.let { self ->
            LosEndpoint(
                latitude = self.latitude!!,
                longitude = self.longitude!!,
                label = self.displayLongName,
                shortLabel = self.displayShortName,
                node = self
            )
        }
        _uiState.update {
            it.copy(
                isLosMode = true,
                isAddNodeMode = false,
                isMeasureMode = false,
                isLosDrawerExpanded = true,
                losPointA = prefillA
            )
        }
        val updated = _uiState.value
        if (updated.losPointA != null && updated.losPointB != null && updated.losResult == null) {
            fetchAndAnalyzeLos(updated.losPointA, updated.losPointB)
        }
    }

    fun onMapCoordinateTap(latitude: Double, longitude: Double) {
        val current = _uiState.value
        if (current.isAddNodeMode) {
            val activeDraft = current.editingDraft
            if (activeDraft != null && activeDraft.isPickingCoordinateOnMap) {
                _uiState.update {
                    it.copy(
                        editingDraft = activeDraft.copy(
                            latitudeText = String.format(Locale.US, "%.6f", latitude),
                            longitudeText = String.format(Locale.US, "%.6f", longitude),
                            isPickingCoordinateOnMap = false
                        )
                    )
                }
            } else {
                openNewNodeEditor(lat = latitude, lon = longitude)
            }
            return
        }
        if (!current.isLosMode) return
        val nextTag = if (current.losPointA == null || current.losPointB != null) "PT-A" else "PT-B"
        val endpoint = LosEndpoint(
            latitude = latitude,
            longitude = longitude,
            label = String.format(Locale.US, "%.4f, %.4f", latitude, longitude),
            shortLabel = nextTag,
            node = null
        )
        assignLosEndpoint(endpoint)
    }

    private fun assignLosEndpoint(endpoint: LosEndpoint) {
        val current = _uiState.value
        val newA: LosEndpoint
        val newB: LosEndpoint?

        when {
            current.losPointA == null -> {
                newA = endpoint
                newB = null
            }
            current.losPointB == null -> {
                newA = current.losPointA
                newB = endpoint
            }
            else -> {
                newA = endpoint
                newB = null
            }
        }

        _uiState.update {
            it.copy(
                losPointA = newA,
                losPointB = newB,
                losCoordinates = emptyList(),
                losElevations = emptyList(),
                losResult = null,
                losObservedDiagnostic = null,
                losErrorMessage = null,
                isLosDrawerExpanded = true
            )
        }

        if (newB != null) {
            fetchAndAnalyzeLos(newA, newB)
        }
    }

    fun useSelfAsLosPointA() {
        val self = _uiState.value.selfNode?.takeIf { it.hasValidGps } ?: return
        val selfEndpoint = LosEndpoint(
            latitude = self.latitude!!,
            longitude = self.longitude!!,
            label = self.displayLongName,
            shortLabel = self.displayShortName,
            node = self
        )
        val currentB = _uiState.value.losPointB
        _uiState.update {
            it.copy(
                losPointA = selfEndpoint,
                losCoordinates = emptyList(),
                losElevations = emptyList(),
                losResult = null,
                losErrorMessage = null
            )
        }
        if (currentB != null) {
            fetchAndAnalyzeLos(selfEndpoint, currentB)
        }
    }

    fun swapLosEndpoints() {
        val current = _uiState.value
        val a = current.losPointA ?: return
        val b = current.losPointB ?: return
        val reversedCoords = current.losCoordinates.reversed()
        val reversedElevs = current.losElevations.reversed()

        _uiState.update {
            it.copy(
                losPointA = b,
                losPointB = a,
                losCoordinates = reversedCoords,
                losElevations = reversedElevs,
                losErrorMessage = null
            )
        }
        if (reversedCoords.size >= 2 && reversedElevs.size == reversedCoords.size) {
            recomputeLosWithCachedElevation()
        } else {
            fetchAndAnalyzeLos(b, a)
        }
    }

    fun clearLosEndpoints() {
        losFetchJob?.cancel()
        _uiState.update {
            it.copy(
                losPointA = null,
                losPointB = null,
                losCoordinates = emptyList(),
                losElevations = emptyList(),
                losElevationSource = null,
                losResult = null,
                losObservedDiagnostic = null,
                isLosLoading = false,
                losErrorMessage = null
            )
        }
    }

    fun toggleLosDrawerExpanded() {
        _uiState.update { it.copy(isLosDrawerExpanded = !it.isLosDrawerExpanded) }
    }

    fun updateLosTxHeight(text: String) {
        _uiState.update { it.copy(losTxHeightText = text) }
        recomputeLosWithCachedElevation()
        recomputeSolvedSightlinesFromCache()
    }

    fun updateLosRxHeight(text: String) {
        _uiState.update { it.copy(losRxHeightText = text) }
        recomputeLosWithCachedElevation()
        recomputeSolvedSightlinesFromCache()
    }

    fun updateLosFrequency(text: String) {
        _uiState.update { it.copy(losFrequencyText = text) }
        recomputeLosWithCachedElevation()
        recomputeSolvedSightlinesFromCache()
    }

    fun updateLosTxPower(text: String) {
        _uiState.update { it.copy(losTxPowerText = text) }
        recomputeLosWithCachedElevation()
        recomputeSolvedSightlinesFromCache()
    }

    fun updateLosTxGain(text: String) {
        _uiState.update { it.copy(losTxGainText = text) }
        recomputeLosWithCachedElevation()
        recomputeSolvedSightlinesFromCache()
    }

    fun updateLosRxGain(text: String) {
        _uiState.update { it.copy(losRxGainText = text) }
        recomputeLosWithCachedElevation()
        recomputeSolvedSightlinesFromCache()
    }

    fun updateLosSensitivity(text: String) {
        _uiState.update { it.copy(losSensitivityText = text) }
        recomputeLosWithCachedElevation()
        recomputeSolvedSightlinesFromCache()
    }

    fun applyLosMastFix() {
        val state = _uiState.value
        val result = state.losResult ?: return
        val equalDelta = result.requiredEqualMastDeltaMeters
        if (equalDelta <= 0.05) return

        val curTx = state.losTxHeightText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        val curRx = state.losRxHeightText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        val newTx = String.format(Locale.US, "%.1f", curTx + equalDelta)
        val newRx = String.format(Locale.US, "%.1f", curRx + equalDelta)

        _uiState.update {
            it.copy(
                losTxHeightText = newTx,
                losRxHeightText = newRx
            )
        }
        recomputeLosWithCachedElevation()
        recomputeSolvedSightlinesFromCache()
    }

    fun retryLosElevation() {
        val state = _uiState.value
        val a = state.losPointA ?: return
        val b = state.losPointB ?: return
        fetchAndAnalyzeLos(a, b)
    }

    fun applyFlatTerrainFallback() {
        val state = _uiState.value
        val a = state.losPointA ?: return
        val b = state.losPointB ?: return
        val coords = state.losCoordinates.ifEmpty {
            val distKm = MeshGeoUtils.haversineKm(a.latitude, a.longitude, b.latitude, b.longitude)
            LosAnalyzer.sampleGreatCirclePath(a, b, LosAnalyzer.sampleCountForDistanceKm(distKm))
        }
        val baseA = a.node?.altitude?.toDouble() ?: 0.0
        val baseB = b.node?.altitude?.toDouble() ?: baseA
        val elevs = List(coords.size) { idx ->
            val t = idx.toDouble() / (coords.size - 1).toDouble()
            baseA + t * (baseB - baseA)
        }
        _uiState.update {
            it.copy(
                losCoordinates = coords,
                losElevations = elevs,
                losElevationSource = LosElevationSource.FLAT_FALLBACK,
                losErrorMessage = null
            )
        }
        recomputeLosWithCachedElevation()
    }

    fun inspectSightlineFresnel(targetNode: MeshNode) {
        val state = _uiState.value
        val self = state.selfNode?.takeIf { it.hasValidGps }
        if (self == null || !targetNode.hasValidGps) return
        val key = LosAnalyzer.nodeSightlineKey(targetNode)
        val cached = sightlineTerrainCache[key]
        val selfLat = self.latitude!!
        val selfLon = self.longitude!!
        val tLat = targetNode.latitude!!
        val tLon = targetNode.longitude!!

        if (cached != null &&
            cached.selfLat == selfLat &&
            cached.selfLon == selfLon &&
            cached.targetLat == tLat &&
            cached.targetLon == tLon
        ) {
            losFetchJob?.cancel()
            val endpointA = LosEndpoint(selfLat, selfLon, self.displayLongName, self.displayShortName, self)
            val endpointB = LosEndpoint(tLat, tLon, targetNode.displayLongName, targetNode.displayShortName, targetNode)
            _uiState.update {
                it.copy(
                    isLosMode = true,
                    isMeasureMode = false,
                    showDirectLinksSheet = false,
                    selectedNode = null,
                    isLosDrawerExpanded = true,
                    isLosLoading = false,
                    losPointA = endpointA,
                    losPointB = endpointB,
                    losCoordinates = cached.coordinates,
                    losElevations = cached.elevations,
                    losElevationSource = cached.elevationSource,
                    losErrorMessage = null
                )
            }
            recomputeLosWithCachedElevation()
        } else {
            analyzeLosBetweenNodes(self, targetNode)
        }
    }

    fun rerunLos() {
        val state = _uiState.value
        val pointA = state.losPointA ?: return
        val pointB = state.losPointB ?: return
        fetchAndAnalyzeLos(pointA, pointB)
    }

    fun moveLosEndpoint(isTx: Boolean, latitude: Double, longitude: Double) {
        val current = _uiState.value
        if (!current.isLosMode) return
        val existing = if (isTx) current.losPointA else current.losPointB
        val moved = (existing ?: LosEndpoint(
            latitude = latitude,
            longitude = longitude,
            label = String.format(Locale.US, "%.4f, %.4f", latitude, longitude),
            shortLabel = if (isTx) "PT-A" else "PT-B",
            node = null
        )).copy(
            latitude = latitude,
            longitude = longitude,
            label = String.format(Locale.US, "%.4f, %.4f", latitude, longitude),
            node = null
        )
        _uiState.update {
            if (isTx) {
                it.copy(
                    losPointA = moved,
                    losCoordinates = emptyList(),
                    losElevations = emptyList(),
                    losResult = null,
                    losObservedDiagnostic = null,
                    losErrorMessage = null
                )
            } else {
                it.copy(
                    losPointB = moved,
                    losCoordinates = emptyList(),
                    losElevations = emptyList(),
                    losResult = null,
                    losObservedDiagnostic = null,
                    losErrorMessage = null
                )
            }
        }
        val updated = _uiState.value
        val pointA = updated.losPointA
        val pointB = updated.losPointB
        if (pointA != null && pointB != null) {
            fetchAndAnalyzeLos(pointA, pointB)
        }
    }

    fun analyzeLosBetweenNodes(nodeA: MeshNode, nodeB: MeshNode) {
        if (!nodeA.hasValidGps || !nodeB.hasValidGps) return
        val endpointA = LosEndpoint(
            latitude = nodeA.latitude!!,
            longitude = nodeA.longitude!!,
            label = nodeA.displayLongName,
            shortLabel = nodeA.displayShortName,
            node = nodeA
        )
        val endpointB = LosEndpoint(
            latitude = nodeB.latitude!!,
            longitude = nodeB.longitude!!,
            label = nodeB.displayLongName,
            shortLabel = nodeB.displayShortName,
            node = nodeB
        )
        _uiState.update {
            it.copy(
                isLosMode = true,
                isMeasureMode = false,
                showDirectLinksSheet = false,
                selectedNode = null,
                isLosDrawerExpanded = true,
                losPointA = endpointA,
                losPointB = endpointB,
                losCoordinates = emptyList(),
                losElevations = emptyList(),
                losElevationSource = null,
                losResult = null,
                losErrorMessage = null
            )
        }
        fetchAndAnalyzeLos(endpointA, endpointB)
    }

    fun refreshSightlineFresnelCalculations() {
        val state = _uiState.value
        val self = state.selfNode?.takeIf { it.hasValidGps }
        if (!state.showRfSightlines || self == null) {
            sightlineSolveJob?.cancel()
            _uiState.update {
                it.copy(
                    isSightlinesSolving = false,
                    sightlinesSolvedCount = 0,
                    sightlinesTotalCount = 0
                )
            }
            return
        }

        val selfLat = self.latitude!!
        val selfLon = self.longitude!!
        val targets = state.filteredMapNodes
            .asSequence()
            .filter { !it.isSelf && !it.viaMqtt && it.hasValidGps }
            .filter { target ->
                MeshGeoUtils.haversineKm(selfLat, selfLon, target.latitude!!, target.longitude!!) >= 0.005
            }
            .sortedWith(
                compareBy<MeshNode> { if (it.hopsAway == 0) 0 else 1 }
                    .thenBy { MeshGeoUtils.haversineKm(selfLat, selfLon, it.latitude!!, it.longitude!!) }
            )
            .take(MAX_AUTO_SIGHTLINES)
            .toList()

        if (targets.isEmpty()) {
            sightlineSolveJob?.cancel()
            _uiState.update {
                it.copy(
                    sightlineFresnelResults = emptyMap(),
                    isSightlinesSolving = false,
                    sightlinesSolvedCount = 0,
                    sightlinesTotalCount = 0
                )
            }
            return
        }

        sightlineSolveJob?.cancel()
        val solveJob = viewModelScope.launch {
            val params = parseLosParams(_uiState.value)
            val selfEndpoint = LosEndpoint(
                latitude = selfLat,
                longitude = selfLon,
                label = self.displayLongName,
                shortLabel = self.displayShortName,
                node = self
            )

            val results = mutableMapOf<String, LosAnalysisResult>()
            val pendingTargets = mutableListOf<MeshNode>()

            targets.forEach { target ->
                val key = LosAnalyzer.nodeSightlineKey(target)
                val tLat = target.latitude!!
                val tLon = target.longitude!!
                val cached = sightlineTerrainCache[key]
                if (cached != null &&
                    cached.selfLat == selfLat &&
                    cached.selfLon == selfLon &&
                    cached.targetLat == tLat &&
                    cached.targetLon == tLon
                ) {
                    val targetEndpoint = LosEndpoint(tLat, tLon, target.displayLongName, target.displayShortName, target)
                    results[key] = LosAnalyzer.analyze(
                        pointA = selfEndpoint,
                        pointB = targetEndpoint,
                        coordinates = cached.coordinates,
                        elevationsMeters = cached.elevations,
                        txHeightMeters = params.txH,
                        rxHeightMeters = params.rxH,
                        frequencyMhz = params.freq,
                        txPowerDbm = params.txPower,
                        txGainDbi = params.txGain,
                        rxGainDbi = params.rxGain,
                        sensitivityDbm = params.sens,
                        elevationSource = cached.elevationSource,
                        fadeMarginDb = params.fadeMarginDb
                    )
                } else {
                    pendingTargets += target
                }
            }

            if (pendingTargets.isEmpty()) {
                val diagnostics = buildSightlineDiagnostics(self, _uiState.value.allNodes, results)
                _uiState.update {
                    it.copy(
                        sightlineFresnelResults = results,
                        sightlineDiagnostics = diagnostics,
                        isSightlinesSolving = false,
                        sightlinesSolvedCount = targets.size,
                        sightlinesTotalCount = targets.size
                    )
                }
                return@launch
            }

            _uiState.update {
                it.copy(
                    sightlineFresnelResults = results.toMap(),
                    sightlineDiagnostics = buildSightlineDiagnostics(self, it.allNodes, results),
                    isSightlinesSolving = true,
                    sightlinesSolvedCount = results.size,
                    sightlinesTotalCount = targets.size
                )
            }

            val regionalTargets = pendingTargets.filter {
                MeshGeoUtils.haversineKm(selfLat, selfLon, it.latitude!!, it.longitude!!) <= 120.0
            }
            val batchGrid: TerrariumTileGrid? = if (regionalTargets.isNotEmpty()) {
                val lats = listOf(selfLat) + regionalTargets.mapNotNull { it.latitude }
                val lons = listOf(selfLon) + regionalTargets.mapNotNull { it.longitude }
                val nLat = (lats.max() + 0.02).coerceAtMost(85.0)
                val sLat = (lats.min() - 0.02).coerceAtLeast(-85.0)
                val eLon = (lons.max() + 0.02).coerceAtMost(180.0)
                val wLon = (lons.min() - 0.02).coerceAtLeast(-180.0)
                val zoom = TerrariumDemRepository.recommendedZoomForBounds(nLat, sLat, wLon, eLon, 25)
                val gridProvider = sightlineTileGridProvider ?: { n, s, w, e, z ->
                    TerrariumDemRepository.loadTileGridForBounds(getApplication(), n, s, w, e, z)
                }
                gridProvider(nLat, sLat, wLon, eLon, zoom).getOrNull()
            } else {
                null
            }

            var solvedCount = results.size
            for (target in pendingTargets) {
                val key = LosAnalyzer.nodeSightlineKey(target)
                val tLat = target.latitude!!
                val tLon = target.longitude!!
                val targetEndpoint = LosEndpoint(tLat, tLon, target.displayLongName, target.displayShortName, target)
                val coords = withContext(Dispatchers.Default) {
                    val sightlineKm = MeshGeoUtils.haversineKm(selfLat, selfLon, tLat, tLon)
                    LosAnalyzer.sampleGreatCirclePath(
                        selfEndpoint,
                        targetEndpoint,
                        LosAnalyzer.sampleCountForDistanceKm(sightlineKm)
                    )
                }
                val elevRes = fetchPathElevationsTerrariumFirst(coords, preferredGrid = batchGrid)
                elevRes.onSuccess { (elevations, source) ->
                    sightlineTerrainCache[key] = CachedSightlineTerrain(
                        selfLat = selfLat,
                        selfLon = selfLon,
                        targetLat = tLat,
                        targetLon = tLon,
                        coordinates = coords,
                        elevations = elevations,
                        elevationSource = source
                    )
                    val latestParams = parseLosParams(_uiState.value)
                    val analyzed = withContext(Dispatchers.Default) {
                        LosAnalyzer.analyze(
                            pointA = selfEndpoint,
                            pointB = targetEndpoint,
                            coordinates = coords,
                            elevationsMeters = elevations,
                            txHeightMeters = latestParams.txH,
                            rxHeightMeters = latestParams.rxH,
                            frequencyMhz = latestParams.freq,
                            txPowerDbm = latestParams.txPower,
                            txGainDbi = latestParams.txGain,
                            rxGainDbi = latestParams.rxGain,
                            sensitivityDbm = latestParams.sens,
                            elevationSource = source,
                            fadeMarginDb = latestParams.fadeMarginDb
                        )
                    }
                    results[key] = analyzed
                }
                solvedCount++
                _uiState.update {
                    it.copy(
                        sightlineFresnelResults = results.toMap(),
                        sightlineDiagnostics = buildSightlineDiagnostics(self, it.allNodes, results),
                        sightlinesSolvedCount = solvedCount
                    )
                }
            }

            _uiState.update {
                it.copy(
                    sightlineFresnelResults = results.toMap(),
                    sightlineDiagnostics = buildSightlineDiagnostics(self, it.allNodes, results),
                    isSightlinesSolving = false,
                    sightlinesSolvedCount = targets.size,
                    sightlinesTotalCount = targets.size
                )
            }
        }
        sightlineSolveJob = solveJob
        coordinator.registerJob("mesh_sightlines", solveJob)
    }

    private suspend fun fetchPathElevationsTerrariumFirst(
        coords: List<Pair<Double, Double>>,
        preferredGrid: TerrariumTileGrid? = null
    ): Result<Pair<List<Double>, LosElevationSource>> {
        if (preferredGrid != null) {
            val sampled = ArrayList<Double>(coords.size)
            var allValid = true
            for ((lat, lon) in coords) {
                val e = preferredGrid.sampleElevation(lat, lon)
                if (e == null) {
                    allValid = false
                    break
                }
                sampled.add(e)
            }
            if (allValid && sampled.size == coords.size) {
                return Result.success(sampled to LosElevationSource.TERRARIUM_DEM)
            }
        }

        val spanKm = MeshGeoUtils.haversineKm(
            coords.first().first,
            coords.first().second,
            coords.last().first,
            coords.last().second
        )
        if (sightlineTileGridProvider != null || spanKm <= 250.0) {
            val lats = coords.map { it.first }
            val lons = coords.map { it.second }
            val nLat = (lats.max() + 0.015).coerceAtMost(85.0)
            val sLat = (lats.min() - 0.015).coerceAtLeast(-85.0)
            val eLon = (lons.max() + 0.015).coerceAtMost(180.0)
            val wLon = (lons.min() - 0.015).coerceAtLeast(-180.0)
            val zoom = TerrariumDemRepository.recommendedZoomForBounds(nLat, sLat, wLon, eLon, 25)
            val gridProvider = sightlineTileGridProvider ?: { n, s, w, e, z ->
                TerrariumDemRepository.loadTileGridForBounds(getApplication(), n, s, w, e, z)
            }
            val gridResult = gridProvider(nLat, sLat, wLon, eLon, zoom)
            val failure = gridResult.exceptionOrNull()
            if (failure is OfflineTileMissingException) {
                return Result.failure(failure)
            }
            val grid = gridResult.getOrNull()
            if (grid != null) {
                OfflineDemPackManager.refreshCacheStats(getApplication())
                val sampled = ArrayList<Double>(coords.size)
                var allValid = true
                for ((lat, lon) in coords) {
                    val e = grid.sampleElevation(lat, lon)
                    if (e == null) {
                        allValid = false
                        break
                    }
                    sampled.add(e)
                }
                if (allValid && sampled.size == coords.size) {
                    return Result.success(sampled to LosElevationSource.TERRARIUM_DEM)
                }
            }
        }

        return losOpenMeteoProvider(coords).map { elevs ->
            elevs to LosElevationSource.OPEN_METEO
        }
    }

    private fun fetchAndAnalyzeLos(pointA: LosEndpoint, pointB: LosEndpoint) {
        losFetchJob?.cancel()
        val distanceKm = MeshGeoUtils.haversineKm(
            pointA.latitude,
            pointA.longitude,
            pointB.latitude,
            pointB.longitude
        )
        if (distanceKm < 0.005) {
            _uiState.update {
                it.copy(
                    isLosLoading = false,
                    losErrorMessage = "Select two distinct points at least 5 meters apart."
                )
            }
            return
        }

        val fetchJob = viewModelScope.launch {
            _uiState.update { it.copy(isLosLoading = true, losErrorMessage = null) }
            val coords = withContext(Dispatchers.Default) {
                LosAnalyzer.sampleGreatCirclePath(pointA, pointB, LosAnalyzer.sampleCountForDistanceKm(distanceKm))
            }
            val elevationResult = fetchPathElevationsTerrariumFirst(coords)
            elevationResult.onSuccess { (elevations, source) ->
                val nodeA = pointA.node
                val nodeB = pointB.node
                if (nodeA != null && nodeA.isSelf && nodeB != null && !nodeB.viaMqtt && nodeB.hasValidGps) {
                    sightlineTerrainCache[LosAnalyzer.nodeSightlineKey(nodeB)] = CachedSightlineTerrain(
                        selfLat = pointA.latitude,
                        selfLon = pointA.longitude,
                        targetLat = pointB.latitude,
                        targetLon = pointB.longitude,
                        coordinates = coords,
                        elevations = elevations,
                        elevationSource = source
                    )
                }
                _uiState.update {
                    it.copy(
                        isLosLoading = false,
                        losCoordinates = coords,
                        losElevations = elevations,
                        losElevationSource = source,
                        losErrorMessage = null,
                        isLosOfflineTileMissing = false
                    )
                }
                recomputeLosWithCachedElevation()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLosLoading = false,
                        losCoordinates = coords,
                        losElevations = emptyList(),
                        losElevationSource = null,
                        losResult = null,
                        losErrorMessage = err.message ?: "Failed to fetch terrain elevation (Terrarium DEM & Open-Meteo unavailable).",
                        isLosOfflineTileMissing = err is OfflineTileMissingException
                    )
                }
            }
        }
        losFetchJob = fetchJob
        coordinator.registerJob("mesh_los_fetch", fetchJob)
    }

    private fun parseLosParams(state: NodeMapUiState): LosParamsSnapshot {
        val txH = state.losTxHeightText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        val rxH = state.losRxHeightText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        val freq = state.losFrequencyText.toDoubleOrNull()?.takeIf { it > 0.0 }
            ?: LosAnalyzer.DEFAULT_LORA_US_FREQ_MHZ
        val txPower = state.losTxPowerText.toDoubleOrNull() ?: RelayBridgeEngine.DEFAULT_TX_POWER_DBM
        val txGain = state.losTxGainText.toDoubleOrNull() ?: RelayBridgeEngine.DEFAULT_ANTENNA_GAIN_DBI
        val rxGain = state.losRxGainText.toDoubleOrNull() ?: RelayBridgeEngine.DEFAULT_ANTENNA_GAIN_DBI
        val sens = state.losSensitivityText.toDoubleOrNull() ?: RelayBridgeEngine.DEFAULT_SENSITIVITY_DBM
        return LosParamsSnapshot(
            txH = txH,
            rxH = rxH,
            freq = freq,
            txPower = txPower,
            txGain = txGain,
            rxGain = rxGain,
            sens = sens,
            fadeMarginDb = state.fadeMarginPreset.fadeMarginDb
        )
    }

    private fun buildSightlineDiagnostics(
        selfNode: MeshNode?,
        allNodes: List<MeshNode>,
        results: Map<String, LosAnalysisResult>
    ): Map<String, LinkDiagnosticSummary> {
        if (results.isEmpty()) return emptyMap()
        val nodesByKey = allNodes.associateBy { LosAnalyzer.nodeSightlineKey(it) }
        val map = LinkedHashMap<String, LinkDiagnosticSummary>(results.size)
        for ((key, predicted) in results) {
            val peer = nodesByKey[key] ?: predicted.pointB.node ?: continue
            val observedSnr = LosAnalyzer.resolveObservedSnr(selfNode, peer)
            val diagnostic = LosAnalyzer.evaluateObservedVsPredicted(
                observedSnrDb = observedSnr,
                observedRssiDbm = peer.rssi,
                predicted = predicted
            )
            if (diagnostic != null) {
                map[key] = diagnostic
            }
        }
        return map
    }

    private fun resolveLosObservedDiagnostic(
        state: NodeMapUiState,
        pointA: LosEndpoint,
        pointB: LosEndpoint,
        predicted: LosAnalysisResult
    ): LinkDiagnosticSummary? {
        val nodeA = pointA.node?.let { n -> state.allNodes.firstOrNull { it.stableKey == n.stableKey } ?: n }
        val nodeB = pointB.node?.let { n -> state.allNodes.firstOrNull { it.stableKey == n.stableKey } ?: n }
        if (nodeA == null || nodeB == null) return null
        val observedSnr = LosAnalyzer.resolveObservedSnr(nodeA, nodeB)
            ?: LosAnalyzer.resolveObservedSnr(nodeB, nodeA)
        val observedRssi = when {
            nodeA.isSelf && !nodeB.isSelf -> nodeB.rssi
            nodeB.isSelf && !nodeA.isSelf -> nodeA.rssi
            else -> nodeB.rssi ?: nodeA.rssi
        }
        return LosAnalyzer.evaluateObservedVsPredicted(
            observedSnrDb = observedSnr,
            observedRssiDbm = observedRssi,
            predicted = predicted
        )
    }

    private fun recomputeLosWithCachedElevation() {
        val state = _uiState.value
        val a = state.losPointA ?: return
        val b = state.losPointB ?: return
        if (state.losCoordinates.size < 2 || state.losElevations.size != state.losCoordinates.size) {
            return
        }
        val params = parseLosParams(state)
        val source = state.losElevationSource ?: LosElevationSource.OPEN_METEO

        val result = LosAnalyzer.analyze(
            pointA = a,
            pointB = b,
            coordinates = state.losCoordinates,
            elevationsMeters = state.losElevations,
            txHeightMeters = params.txH,
            rxHeightMeters = params.rxH,
            frequencyMhz = params.freq,
            txPowerDbm = params.txPower,
            txGainDbi = params.txGain,
            rxGainDbi = params.rxGain,
            sensitivityDbm = params.sens,
            elevationSource = source,
            fadeMarginDb = params.fadeMarginDb
        )
        val observedDiagnostic = resolveLosObservedDiagnostic(state, a, b, result)
        _uiState.update { it.copy(losResult = result, losObservedDiagnostic = observedDiagnostic) }
    }

    private fun recomputeSolvedSightlinesFromCache() {
        val state = _uiState.value
        val self = state.selfNode?.takeIf { it.hasValidGps } ?: return
        if (state.sightlineFresnelResults.isEmpty()) return
        val params = parseLosParams(state)
        val selfLat = self.latitude!!
        val selfLon = self.longitude!!
        val selfEndpoint = LosEndpoint(selfLat, selfLon, self.displayLongName, self.displayShortName, self)

        val updated = state.sightlineFresnelResults.mapValues { (key, existing) ->
            val cached = sightlineTerrainCache[key]
            if (cached != null) {
                LosAnalyzer.analyze(
                    pointA = selfEndpoint,
                    pointB = existing.pointB,
                    coordinates = cached.coordinates,
                    elevationsMeters = cached.elevations,
                    txHeightMeters = params.txH,
                    rxHeightMeters = params.rxH,
                    frequencyMhz = params.freq,
                    txPowerDbm = params.txPower,
                    txGainDbi = params.txGain,
                    rxGainDbi = params.rxGain,
                    sensitivityDbm = params.sens,
                    elevationSource = cached.elevationSource,
                    fadeMarginDb = params.fadeMarginDb
                )
            } else {
                existing
            }
        }
        val diagnostics = buildSightlineDiagnostics(self, state.allNodes, updated)
        _uiState.update {
            it.copy(
                sightlineFresnelResults = updated,
                sightlineDiagnostics = diagnostics
            )
        }
    }

    fun clearMeasureAnchors() {
        _uiState.update { it.copy(measureAnchorA = null, measureAnchorB = null) }
    }

    fun useSelfAsMeasureAnchorA() {
        _uiState.update { state ->
            val self = state.selfNode?.takeIf { it.hasValidGps } ?: return@update state
            val anchorB = state.measureAnchorB?.takeUnless { it.id == self.id && it.num == self.num }
            state.copy(measureAnchorA = self, measureAnchorB = anchorB)
        }
    }

    fun setDirectLinksSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showDirectLinksSheet = visible) }
    }

    fun toggleDirectLinksSort() {
        _uiState.update { it.copy(directLinksSortDescending = !it.directLinksSortDescending) }
    }

    fun measureDirectLinkFromSelf(targetNode: MeshNode) {
        _uiState.update { state ->
            val self = state.selfNode?.takeIf { it.hasValidGps }
            state.copy(
                showDirectLinksSheet = false,
                isMeasureMode = true,
                showRfSightlines = true,
                measureAnchorA = self ?: targetNode,
                measureAnchorB = if (self != null) targetNode else null
            )
        }
    }

    fun toggleAggregateCoverage() {
        val current = _uiState.value
        if (current.isAggregateCoverageEnabled) {
            aggregateCoverageJob?.cancel()
            aggregateSearchDebounceJob?.cancel()
            _uiState.update {
                it.copy(
                    isAggregateCoverageEnabled = false,
                    isAggregateCoverageLoading = false,
                    aggregateCoverageError = null
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    isAggregateCoverageEnabled = true,
                    aggregateCoverageError = null
                )
            }
            if (current.aggregateCoverageResult == null || _uiState.value.isAggregateCoverageStale) {
                refreshAggregateCoverage()
            }
        }
    }

    fun updateAggregateRadiusKm(radiusKm: Int) {
        val clamped = radiusKm.coerceIn(1, 50)
        if (_uiState.value.aggregateCoverageRadiusKm == clamped) return
        _uiState.update { it.copy(aggregateCoverageRadiusKm = clamped) }
        if (_uiState.value.isAggregateCoverageEnabled) {
            refreshAggregateCoverage()
        }
    }

    fun updateAggregateMastMeters(mastMeters: Double) {
        val clamped = mastMeters.coerceIn(1.0, 100.0)
        if (_uiState.value.aggregateCoverageMastMeters == clamped) return
        _uiState.update { it.copy(aggregateCoverageMastMeters = clamped) }
        if (_uiState.value.isAggregateCoverageEnabled) {
            refreshAggregateCoverage()
        }
    }

    fun refreshAggregateCoverage() {
        val snapshot = _uiState.value
        val filteredNodes = snapshot.filteredMapNodes
        val eligible = AggregateCoverageEngine.filterEligibleRfNodes(filteredNodes)
        if (eligible.selectedNodes.isEmpty()) {
            aggregateCoverageJob?.cancel()
            _uiState.update {
                it.copy(
                    isAggregateCoverageLoading = false,
                    aggregateCoverageProgressDone = 0,
                    aggregateCoverageProgressTotal = 0,
                    aggregateCoverageResult = null,
                    aggregateCoverageError = "No eligible non-MQTT RF nodes with GPS coordinates in the active map view."
                )
            }
            return
        }

        aggregateCoverageJob?.cancel()
        val params = snapshot.currentAggregateParams
        val totalToCompute = eligible.selectedNodes.size

        val aggJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isAggregateCoverageLoading = true,
                    aggregateCoverageProgressDone = 0,
                    aggregateCoverageProgressTotal = totalToCompute,
                    aggregateCoverageError = null
                )
            }
            val result = AggregateCoverageEngine.computeAggregateCoverage(
                context = getApplication(),
                nodes = filteredNodes,
                params = params,
                onProgress = { done, total ->
                    _uiState.update { st ->
                        st.copy(
                            aggregateCoverageProgressDone = done,
                            aggregateCoverageProgressTotal = total
                        )
                    }
                },
                tileGridProvider = aggregateTileGridProvider
            )
            result.onSuccess { coverage ->
                OfflineDemPackManager.refreshCacheStats(getApplication())
                _uiState.update {
                    it.copy(
                        isAggregateCoverageLoading = false,
                        aggregateCoverageProgressDone = coverage.contributingNodeCount,
                        aggregateCoverageProgressTotal = coverage.contributingNodeCount,
                        aggregateCoverageResult = coverage,
                        aggregateCoverageError = null,
                        isAggregateOfflineTileMissing = false
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isAggregateCoverageLoading = false,
                        aggregateCoverageError = err.message ?: "Failed to compute aggregate RF coverage.",
                        isAggregateOfflineTileMissing = err is OfflineTileMissingException
                    )
                }
            }
        }
        aggregateCoverageJob = aggJob
        coordinator.registerJob("mesh_aggregate", aggJob)
    }

    fun cancelAggregateCoverageCompute() {
        aggregateCoverageJob?.cancel()
        aggregateSearchDebounceJob?.cancel()
        _uiState.update { state ->
            state.copy(
                isAggregateCoverageLoading = false,
                isAggregateCoverageEnabled = if (state.aggregateCoverageResult == null) false else state.isAggregateCoverageEnabled
            )
        }
    }

    fun dismissAggregateCoverageError() {
        _uiState.update { it.copy(aggregateCoverageError = null, isAggregateOfflineTileMissing = false) }
    }

    fun clearLoadedJson(clearManualNodesToo: Boolean = false) {
        _spiderfiedState.value = null
        datasetMutationEpoch++
        coordinator.cancelJobsWithPrefix("mesh_")
        losFetchJob?.cancel()
        sightlineSolveJob?.cancel()
        sightlineSearchDebounceJob?.cancel()
        sightlineTerrainCache.clear()
        aggregateCoverageJob?.cancel()
        aggregateSearchDebounceJob?.cancel()

        importedBaseNodes = emptyList()
        if (clearManualNodesToo) {
            customStoreData = CustomNodeStoreData()
        } else {
            // Drop overrides on imported nodes while preserving user's manual nodes
            customStoreData = customStoreData.copy(overrides = emptyMap())
        }
        val merged = CustomNodeStore.mergeNodes(emptyList(), customStoreData)
        inventoryHolder.applyDataset(
            result = merged,
            fileName = null,
            hasImportedFile = false,
            selectedNode = null
        )

        _uiState.update { state ->
            NodeMapUiState(
                baseLayer = state.baseLayer,
                isHudMinimized = state.isHudMinimized,
                isInitialCacheRestored = true,
                allNodes = merged.nodes,
                selfNode = merged.selfNode,
                totalCount = merged.totalCount,
                plottedGpsCount = merged.plottedGpsCount,
                rfCount = merged.rfCount,
                mqttCount = merged.mqttCount,
                noGpsCount = merged.noGpsCount,
                manualNodeCount = merged.nodes.count { it.isManual },
                editedNodeCount = merged.nodes.count { it.isEdited },
                startupTargetLat = state.startupTargetLat,
                startupTargetLon = state.startupTargetLon,
                hasStartedStartupZoom = state.hasStartedStartupZoom,
                savedCameraLat = state.savedCameraLat,
                savedCameraLon = state.savedCameraLon,
                savedCameraZoom = state.savedCameraZoom,
                savedCameraBearingDeg = state.savedCameraBearingDeg,
                overlayContinuityMode = state.overlayContinuityMode,
                fadeMarginPreset = state.fadeMarginPreset,
                isChUtilHeatmapEnabled = state.isChUtilHeatmapEnabled,
                chUtilHeatmapMetric = state.chUtilHeatmapMetric,
                chUtilHeatmapTimeMode = state.chUtilHeatmapTimeMode,
                chUtilPeak1hByNodeNum = state.chUtilPeak1hByNodeNum,
                isNeighborLinksEnabled = state.isNeighborLinksEnabled
            )
        }
        val prevPersist = activePersistenceJob
        val prevCustomStore = activeCustomStoreJob
        activePersistenceJob = viewModelScope.launch(Dispatchers.IO) {
            prevPersist?.join()
            prevCustomStore?.join()
            if (clearManualNodesToo) {
                runCatching {
                    if (cacheJsonFile.exists()) cacheJsonFile.delete()
                    if (cacheMetaFile.exists()) cacheMetaFile.delete()
                    if (customStoreFile.exists()) customStoreFile.delete()
                }
                nodeRepository.clearAllNodes()
            } else {
                runCatching {
                    if (cacheJsonFile.exists()) cacheJsonFile.delete()
                    if (cacheMetaFile.exists()) cacheMetaFile.delete()
                    CustomNodeStore.saveToFile(customStoreFile, customStoreData)
                }
                nodeRepository.clearNonVirtualNodes()
            }
        }
    }

    /**
     * Explicit user-confirmed full local SQLite wipe ("Clear Local Database" -> "Delete All Nodes").
     */
    fun clearLocalDatabase() {
        clearLoadedJson(clearManualNodesToo = true)
    }

    override fun onCleared() {
        tracerouteCooldownJob?.cancel()
        driveTestPingJob?.cancel()
        rfBenchTester.dispose()
        super.onCleared()
    }

    companion object {
        const val TRACEROUTE_COOLDOWN_SECONDS = 30
        private const val CACHED_JSON_FILE = "cached_nodedb.json"
        private const val CACHED_META_FILE = "cached_nodedb_meta.json"
        private const val CUSTOM_NODES_FILE = "custom_nodes_store.json"
        private const val MAX_AUTO_SIGHTLINES = 40
        private const val SIGHTLINE_SAMPLE_COUNT = 64
    }
}
