package us.lemesh.nodedb

import android.Manifest
import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.osmdroid.config.Configuration
import us.lemesh.nodedb.data.ActiveStudySessionRepository
import us.lemesh.nodedb.data.ActiveStudySessionState
import us.lemesh.nodedb.data.ConnectedRadioRfProfile
import us.lemesh.nodedb.data.DeviceLocationResolver
import us.lemesh.nodedb.data.GpsTrackPointEntity
import us.lemesh.nodedb.data.LiveMeshSyncRepository
import us.lemesh.nodedb.data.MeshAppRuntime
import us.lemesh.nodedb.data.MeshChannelConfig
import us.lemesh.nodedb.data.MeshCommsRepository
import us.lemesh.nodedb.data.MeshConversationSummary
import us.lemesh.nodedb.data.MeshMessageEntity
import us.lemesh.nodedb.data.MeshUnreadBadgeState
import us.lemesh.nodedb.data.MeshtasticBleRepository
import us.lemesh.nodedb.data.NotificationPrefsRepository
import us.lemesh.nodedb.data.OfflineDemPackManager
import us.lemesh.nodedb.data.RfEnvironmentStateHolder
import us.lemesh.nodedb.data.SurveyTrailRecorder
import us.lemesh.nodedb.data.TelemetryHistoryRepository
import us.lemesh.nodedb.data.TelemetryTimeframe
import us.lemesh.nodedb.ui.BleAlertSettingsActions
import us.lemesh.nodedb.ui.BleSyncActions
import us.lemesh.nodedb.ui.BridgeModeActions
import us.lemesh.nodedb.ui.BridgePlacementTarget
import us.lemesh.nodedb.ui.BridgeViewModel
import us.lemesh.nodedb.ui.FavoriteWatchdogActions
import us.lemesh.nodedb.ui.LidarStreetModeActions
import us.lemesh.nodedb.ui.LidarStreetViewModel
import us.lemesh.nodedb.ui.LiveSyncActions
import us.lemesh.nodedb.ui.MeshCommsActions
import us.lemesh.nodedb.ui.MeshModeActions
import us.lemesh.nodedb.ui.MeshRfWorkspaceScreen
import us.lemesh.nodedb.ui.NodeMapViewModel
import us.lemesh.nodedb.ui.NodeSiteConfigState
import us.lemesh.nodedb.ui.NotificationSettingsActions
import us.lemesh.nodedb.ui.OfflineMapsActions
import us.lemesh.nodedb.ui.ViewshedModeActions
import us.lemesh.nodedb.ui.ViewshedViewModel
import us.lemesh.nodedb.ui.state.MapViewportStateHolder
import us.lemesh.nodedb.ui.state.NodeInventoryStateHolder
import us.lemesh.nodedb.ui.state.RfWorkspaceCoordinator
import us.lemesh.nodedb.ui.state.ViewshedRangePreset
import us.lemesh.nodedb.ui.state.WorkspaceMode
import us.lemesh.nodedb.ui.theme.HorizonTheme
import java.io.File

class WorkspaceStateViewModel(application: Application) : AndroidViewModel(application) {
    private val runtime = MeshAppRuntime.get(application)
    val viewportHolder = MapViewportStateHolder()
    val inventoryHolder = NodeInventoryStateHolder()
    val coordinator = RfWorkspaceCoordinator()
    val environmentHolder = RfEnvironmentStateHolder()
    val liveSyncRepository = LiveMeshSyncRepository(application)
    val bleRepository: MeshtasticBleRepository = runtime.bleRepository
    val notificationPrefsRepository: NotificationPrefsRepository = runtime.notificationPrefsRepository
    val surveyTrailRecorder: SurveyTrailRecorder = runtime.surveyTrailRecorder
    val telemetryHistoryRepository: TelemetryHistoryRepository = runtime.telemetryHistoryRepository
    val commsRepository: MeshCommsRepository = runtime.commsRepository
    val commsChannels: StateFlow<List<MeshChannelConfig>> = bleRepository.channels
    val commsSummaries: StateFlow<List<MeshConversationSummary>> = commsRepository.conversationSummaries
    val commsUnreadBadge: StateFlow<MeshUnreadBadgeState> = commsRepository.unreadBadgeState
    val connectedRadioRfProfile: StateFlow<ConnectedRadioRfProfile> = runtime.connectedRadioRfProfileRepository.profile
    val activeStudySessionRepository: ActiveStudySessionRepository = runtime.activeStudySessionRepository
    val activeStudySession: StateFlow<ActiveStudySessionState> = activeStudySessionRepository.session

    init {
        viewModelScope.launch {
            connectedRadioRfProfile.collectLatest { profile ->
                environmentHolder.updateConnectedRadioRfProfile(profile)
            }
        }
    }

    private val _pinnedTrackNodeNum = MutableStateFlow<Int?>(null)
    val pinnedTrackNodeNum: StateFlow<Int?> = _pinnedTrackNodeNum.asStateFlow()

    private val _telemetryTimeframe = MutableStateFlow(TelemetryTimeframe.D7)
    val telemetryTimeframe: StateFlow<TelemetryTimeframe> = _telemetryTimeframe.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val pinnedGpsTrackPoints: StateFlow<List<GpsTrackPointEntity>> =
        combine(_pinnedTrackNodeNum, _telemetryTimeframe) { nodeNum, timeframe ->
            nodeNum to timeframe
        }.flatMapLatest { (nodeNum, timeframe) ->
            if (nodeNum == null) {
                flowOf(emptyList())
            } else {
                telemetryHistoryRepository.observeGpsTrackPoints(nodeNum, timeframe)
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    fun togglePinTrackToMainMap(nodeNum: Int) {
        _pinnedTrackNodeNum.value = if (_pinnedTrackNodeNum.value == nodeNum) null else nodeNum
    }

    fun setTelemetryTimeframe(timeframe: TelemetryTimeframe) {
        _telemetryTimeframe.value = timeframe
    }

    fun observeCommsMessages(conversationKey: String): Flow<List<MeshMessageEntity>> =
        commsRepository.observeMessages(conversationKey)

    fun setActiveOpenCommsConversation(conversationKey: String?) {
        commsRepository.setActiveOpenConversation(conversationKey)
    }

    fun clearCommsConversation(conversationKey: String) {
        viewModelScope.launch {
            commsRepository.clearConversation(conversationKey)
        }
    }

    suspend fun sendMeshTextMessage(
        text: String,
        recipientNodeNum: Long,
        channelIndex: Int
    ): Result<Long> = runCatching {
        commsRepository.sendTextMessage(
            text = text,
            recipientNodeNum = recipientNodeNum,
            channelIndex = channelIndex
        )
    }

    suspend fun retryMeshMessage(message: MeshMessageEntity): Result<Long> = runCatching {
        commsRepository.retryMessage(message)
    }

    override fun onCleared() {
        super.onCleared()
        liveSyncRepository.disconnect()
        if (!bleRepository.uiState.value.isActiveOrConnected ||
            !notificationPrefsRepository.config.value.enabled
        ) {
            bleRepository.disconnect()
        }
    }
}

class MainActivity : ComponentActivity() {

    private val workspaceStateViewModel: WorkspaceStateViewModel by viewModels()

    private val viewModel: NodeMapViewModel by viewModels {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return NodeMapViewModel(
                    application = application,
                    viewportHolder = workspaceStateViewModel.viewportHolder,
                    inventoryHolder = workspaceStateViewModel.inventoryHolder,
                    coordinator = workspaceStateViewModel.coordinator,
                    environmentHolder = workspaceStateViewModel.environmentHolder,
                    liveSyncRepository = workspaceStateViewModel.liveSyncRepository,
                    bleRepository = workspaceStateViewModel.bleRepository
                ) as T
            }
        }
    }

    private val viewshedViewModel: ViewshedViewModel by viewModels {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return ViewshedViewModel(
                    application = application,
                    viewportHolder = workspaceStateViewModel.viewportHolder,
                    coordinator = workspaceStateViewModel.coordinator,
                    environmentHolder = workspaceStateViewModel.environmentHolder,
                    studySessionRepository = workspaceStateViewModel.activeStudySessionRepository
                ) as T
            }
        }
    }

    private val bridgeViewModel: BridgeViewModel by viewModels {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return BridgeViewModel(
                    application = application,
                    viewportHolder = workspaceStateViewModel.viewportHolder,
                    coordinator = workspaceStateViewModel.coordinator,
                    environmentHolder = workspaceStateViewModel.environmentHolder,
                    studySessionRepository = workspaceStateViewModel.activeStudySessionRepository
                ) as T
            }
        }
    }

    private val lidarViewModel: LidarStreetViewModel by viewModels {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return LidarStreetViewModel(
                    application = application,
                    viewportHolder = workspaceStateViewModel.viewportHolder,
                    coordinator = workspaceStateViewModel.coordinator,
                    environmentHolder = workspaceStateViewModel.environmentHolder,
                    studySessionRepository = workspaceStateViewModel.activeStudySessionRepository
                ) as T
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        WindowCompat.setDecorFitsSystemWindows(window, false)
        enforceVisibleSystemStatusBar()

        Configuration.getInstance().apply {
            userAgentValue = packageName
            osmdroidBasePath = File(cacheDir, "osmdroid")
            osmdroidTileCache = File(cacheDir, "osmdroid/tiles")
        }

        OfflineDemPackManager.initialize(applicationContext)
        handleIncomingIntent(intent)

        setContent {
            val highContrastCabMode by viewModel.highContrastCabMode.collectAsStateWithLifecycle()
            val outreachContactConfig by viewModel.outreachContactConfig.collectAsStateWithLifecycle()
            HorizonTheme(highContrastCabMode = highContrastCabMode) {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val viewshedState by viewshedViewModel.uiState.collectAsStateWithLifecycle()
                val bridgeState by bridgeViewModel.uiState.collectAsStateWithLifecycle()
                val liveFresnelRibbonData by bridgeViewModel.liveFresnelRibbonState.collectAsStateWithLifecycle()
                val lidarState by lidarViewModel.uiState.collectAsStateWithLifecycle()
                val viewportState by workspaceStateViewModel.viewportHolder.state.collectAsStateWithLifecycle()
                val coordinatorState by workspaceStateViewModel.coordinator.state.collectAsStateWithLifecycle()
                val offlineDemState by OfflineDemPackManager.uiState.collectAsStateWithLifecycle()
                val liveSyncState by workspaceStateViewModel.liveSyncRepository.uiState.collectAsStateWithLifecycle()
                val bleSyncState by workspaceStateViewModel.bleRepository.uiState.collectAsStateWithLifecycle()
                val notificationConfig by workspaceStateViewModel.notificationPrefsRepository.config.collectAsStateWithLifecycle()
                val bleAlertPrefs by workspaceStateViewModel.notificationPrefsRepository.bleAlertPreferences.collectAsStateWithLifecycle()
                val surveyTrailState by workspaceStateViewModel.surveyTrailRecorder.state.collectAsStateWithLifecycle()
                val packetFirehose by viewModel.packetFirehose.collectAsStateWithLifecycle()
                val firehoseFilterState by viewModel.firehoseFilterState.collectAsStateWithLifecycle()
                val firmwareLogs by viewModel.firmwareLogs.collectAsStateWithLifecycle()
                val lastPacketTimestampMs by viewModel.lastPacketTimestampMs.collectAsStateWithLifecycle()
                val bleLiveNodeLastHeardMs by viewModel.bleLiveNodeLastHeardMs.collectAsStateWithLifecycle()
                val traceroutes by viewModel.traceroutes.collectAsStateWithLifecycle()
                val activeTraceroute by viewModel.activeTraceroute.collectAsStateWithLifecycle()
                val pendingTracerouteTargetNum by viewModel.pendingTracerouteTargetNum.collectAsStateWithLifecycle()
                val tracerouteHistoryRecords by viewModel.tracerouteHistoryRecords.collectAsStateWithLifecycle()
                val tracerouteCooldownRemainingSec by viewModel.tracerouteCooldownRemainingSec.collectAsStateWithLifecycle()
                val activeTraceroutePopup by viewModel.activeTraceroutePopup.collectAsStateWithLifecycle()
                val autoShowTraceroutePopup by viewModel.autoShowTraceroutePopup.collectAsStateWithLifecycle()
                val vibrateOnTraceroute by viewModel.vibrateOnTraceroute.collectAsStateWithLifecycle()
                val fullMapTracerouteNonce by viewModel.fullMapTracerouteNonce.collectAsStateWithLifecycle()
                val fallbackOriginGps by viewModel.fallbackOriginGps.collectAsStateWithLifecycle()
                val spiderfiedState by viewModel.spiderfiedState.collectAsStateWithLifecycle()
                val selectedMapStyle by viewModel.selectedMapStyle.collectAsStateWithLifecycle()
                val previousMapStyle by viewModel.previousMapStyle.collectAsStateWithLifecycle()
                val showZoomButtons by viewModel.showZoomButtons.collectAsStateWithLifecycle()
                val favoriteWatchdogConfig by viewModel.favoriteWatchdogConfig.collectAsStateWithLifecycle()
                val pinnedGpsTrackPoints by workspaceStateViewModel.pinnedGpsTrackPoints.collectAsStateWithLifecycle()
                val pinnedTrackNodeNum by workspaceStateViewModel.pinnedTrackNodeNum.collectAsStateWithLifecycle()
                val telemetryTimeframe by workspaceStateViewModel.telemetryTimeframe.collectAsStateWithLifecycle()
                val liveTravelTelemetry by viewModel.liveTravelTelemetry.collectAsStateWithLifecycle()
                val locationTrackingMode by viewModel.locationTrackingMode.collectAsStateWithLifecycle()
                val commsChannels by workspaceStateViewModel.commsChannels.collectAsStateWithLifecycle()
                val commsSummaries by workspaceStateViewModel.commsSummaries.collectAsStateWithLifecycle()
                val commsUnreadBadge by workspaceStateViewModel.commsUnreadBadge.collectAsStateWithLifecycle()
                val directedNeighborEdges by viewModel.directedNeighborEdges.collectAsStateWithLifecycle()
                val telemetryPollState by viewModel.telemetryPollState.collectAsStateWithLifecycle()
                val rangeTestState by viewModel.rangeTestState.collectAsStateWithLifecycle()
                val localProfileSnapshot by viewModel.localProfileSnapshot.collectAsStateWithLifecycle()
                val remoteAdminState by viewModel.remoteAdminState.collectAsStateWithLifecycle()
                val savedRadioProfiles by viewModel.savedRadioProfiles.collectAsStateWithLifecycle()
                val loraBenchConfig by viewModel.loraBenchConfig.collectAsStateWithLifecycle()
                val measuredOverAirLink by viewModel.measuredOverAirLink.collectAsStateWithLifecycle()
                val nodeTelemetryUiState by viewModel.nodeTelemetryUiState.collectAsStateWithLifecycle()
                val allTelemetrySamplesForSelectedNode by viewModel.allTelemetrySamplesForSelectedNode.collectAsStateWithLifecycle()
                val nodeMultiSampleAverages by viewModel.nodeMultiSampleAverages.collectAsStateWithLifecycle()
                val nodeChUtilAveragesLastHour by viewModel.nodeChUtilAveragesLastHour.collectAsStateWithLifecycle()
                val nodeTemplates by viewModel.nodeTemplates.collectAsStateWithLifecycle()
                val connectedRadioRfProfile by workspaceStateViewModel.connectedRadioRfProfile.collectAsStateWithLifecycle()
                val activeStudySession by workspaceStateViewModel.activeStudySession.collectAsStateWithLifecycle()

                val context = LocalContext.current
                val lifecycleOwner = LocalLifecycleOwner.current
                var hasRequestedLocationOnLaunch by rememberSaveable { mutableStateOf(false) }

                val locationPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) { grants ->
                    val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                        grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
                    MeshAppRuntime.get(context.applicationContext).liveTravelTracker.refreshLocationPermissionState()
                    if (granted && bleSyncState.isActiveOrConnected) {
                        us.lemesh.nodedb.feature.rfplanner.bridge.MeshBleForegroundService.startOrSync(context)
                    }
                    viewModel.resolveStartupZoomTarget(permissionGranted = granted)
                }

                DisposableEffect(lifecycleOwner) {
                    val tracker = MeshAppRuntime.get(context.applicationContext).liveTravelTracker
                    tracker.setAppForegroundActive(true)
                    onDispose {
                        tracker.setAppForegroundActive(false)
                    }
                }

                LaunchedEffect(Unit) {
                    workspaceStateViewModel.bleRepository.attemptLaunchAutoConnectIfPermitted()
                    if (DeviceLocationResolver.hasAnyLocationPermission(context)) {
                        MeshAppRuntime.get(context.applicationContext).liveTravelTracker.refreshLocationPermissionState()
                        viewModel.resolveStartupZoomTarget(permissionGranted = true)
                    } else if (!hasRequestedLocationOnLaunch) {
                        hasRequestedLocationOnLaunch = true
                        locationPermissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                                Manifest.permission.ACCESS_FINE_LOCATION
                            )
                        )
                    } else {
                        viewModel.resolveStartupZoomTarget(permissionGranted = false)
                    }
                }

                LaunchedEffect(
                    liveTravelTelemetry.latitude,
                    liveTravelTelemetry.longitude,
                    liveTravelTelemetry.altitudeMeters,
                    liveTravelTelemetry.phoneUpdatedAtMs,
                    liveTravelTelemetry.radioPositionUpdatedAtMs
                ) {
                    val lat = liveTravelTelemetry.latitude
                    val lon = liveTravelTelemetry.longitude
                    if (lat != null && lon != null && liveTravelTelemetry.hasValidPosition) {
                        val alt = liveTravelTelemetry.altitudeMeters
                        viewshedViewModel.onLiveConnectedPositionUpdated(
                            lat = lat,
                            lon = lon,
                            altitudeMeters = alt
                        )
                        bridgeViewModel.onLiveConnectedPositionUpdated(
                            lat = lat,
                            lon = lon,
                            altitudeMeters = alt
                        )
                    }
                }

                LaunchedEffect(bleSyncState.isActiveOrConnected, liveTravelTelemetry.hasValidPosition) {
                    bridgeViewModel.setBleLiveTrackingActive(
                        bleSyncState.isActiveOrConnected && liveTravelTelemetry.hasValidPosition
                    )
                }

                LaunchedEffect(uiState.allNodes) {
                    workspaceStateViewModel.activeStudySessionRepository.syncNodeLockStatus(uiState.allNodes)
                    viewshedViewModel.syncNodeLocksFromInventory(uiState.allNodes)
                    bridgeViewModel.syncNodeLocksFromInventory(uiState.allNodes)
                }

                val openDocumentLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri: Uri? ->
                    if (uri != null) {
                        viewModel.loadFromUri(uri)
                    }
                }

                val openLidarGridLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri: Uri? ->
                    if (uri != null) {
                        lidarViewModel.importLocalLidarUri(uri)
                    }
                }

                val exportLidarGeoTiffLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("image/tiff")
                ) { uri: Uri? ->
                    if (uri != null) {
                        lidarViewModel.exportActivePatchToGeoTiff(uri)
                    }
                }

                val triggerFilePicker = {
                    openDocumentLauncher.launch(
                        arrayOf(
                            "application/json",
                            "application/geo+json",
                            "text/plain",
                            "application/octet-stream"
                        )
                    )
                }

                val triggerLidarGridPicker = {
                    openLidarGridLauncher.launch(
                        arrayOf(
                            "image/tiff",
                            "image/x-tiff",
                            "text/plain",
                            "application/octet-stream",
                            "*/*"
                        )
                    )
                }

                val triggerLidarGeoTiffExport = {
                    exportLidarGeoTiffLauncher.launch(lidarViewModel.suggestedGeoTiffFileName())
                }

                val syncViewshedToBridge = {
                    val vState = viewshedViewModel.uiState.value
                    bridgeViewModel.setPlacementModeExternal(vState.placementMode)
                    lidarViewModel.setPlacementModeExternal(vState.placementMode)
                }

                val syncBridgeToViewshed = {
                    val bState = bridgeViewModel.uiState.value
                    viewshedViewModel.setPlacementModeExternal(bState.placementMode)
                    lidarViewModel.setPlacementModeExternal(bState.placementMode)
                }

                val syncLidarTxToDemAndBridge = {
                    val lState = lidarViewModel.uiState.value
                    viewshedViewModel.setPlacementModeExternal(lState.placementMode)
                    bridgeViewModel.setPlacementModeExternal(lState.placementMode)
                }

                val disarmAllPlacementModes = {
                    viewshedViewModel.disarmPlacementMode()
                    bridgeViewModel.disarmPlacementMode()
                    lidarViewModel.disarmPlacementMode()
                }

                MeshRfWorkspaceScreen(
                    activeMode = coordinatorState.activeMode,
                    viewportState = viewportState,
                    meshState = uiState,
                    viewshedState = viewshedState,
                    bridgeState = bridgeState,
                    lidarState = lidarState,
                    viewshedRangePreset = coordinatorState.viewshedRangePreset,
                    onSelectViewshedRangePreset = { preset ->
                        val previousPreset = workspaceStateViewModel.coordinator.state.value.viewshedRangePreset
                        if (preset.isLidar && !previousPreset.isLidar) {
                            val vState = viewshedViewModel.uiState.value
                            val vLat = vState.txLat
                            val vLon = vState.txLon
                            if (vLat != null && vLon != null) {
                                lidarViewModel.syncTxSiteIfMoved(
                                    lat = vLat,
                                    lon = vLon,
                                    label = vState.siteLabel,
                                    sourceNode = vState.sourceNode
                                )
                            }
                        } else if (!preset.isLidar && previousPreset.isLidar) {
                            val lState = lidarViewModel.uiState.value
                            val lLat = lState.txLat
                            val lLon = lState.txLon
                            if (lLat != null && lLon != null) {
                                viewshedViewModel.syncTxSiteIfMoved(
                                    lat = lLat,
                                    lon = lLon,
                                    label = lState.siteLabel,
                                    sourceNode = lState.sourceNode
                                )
                                bridgeViewModel.syncEndpointsFromViewshed(viewshedViewModel.uiState.value)
                            }
                        }
                        if (preset.isLidar) {
                            lidarViewModel.applyRangePresetRadius(preset.radiusMeters)
                        } else {
                            viewshedViewModel.applyRangePresetRadiusKm(preset.radiusKm)
                        }
                        workspaceStateViewModel.coordinator.selectViewshedRangePreset(preset)
                    },
                    onSwitchMode = workspaceStateViewModel.coordinator::switchMode,
                    selectedTechSubTab = coordinatorState.selectedTechSubTab,
                    onSelectTechSubTab = workspaceStateViewModel.coordinator::selectTechSubTab,
                    onPinDragStart = workspaceStateViewModel.coordinator::onPinDragStarted,
                    meshActions = MeshModeActions(
                        onLoadJsonClick = triggerFilePicker,
                        onClearJsonClick = {
                            viewModel.clearLoadedJson()
                            viewshedViewModel.resetForFreshNodeDb()
                            bridgeViewModel.resetForFreshNodeDb()
                            lidarViewModel.resetPinsAndOverlay()
                            workspaceStateViewModel.activeStudySessionRepository.clearSession(WorkspaceMode.MESH)
                        },
                        onClearAllWithManualClick = {
                            viewModel.clearLoadedJson(clearManualNodesToo = true)
                            viewshedViewModel.resetForFreshNodeDb()
                            bridgeViewModel.resetForFreshNodeDb()
                            lidarViewModel.resetPinsAndOverlay()
                            workspaceStateViewModel.activeStudySessionRepository.clearSession(WorkspaceMode.MESH)
                        },
                        onSearchQueryChange = viewModel::updateSearchQuery,
                        onToggleShowMqtt = viewModel::toggleShowMqtt,
                        onToggleRfSightlines = viewModel::toggleRfSightlines,
                        onToggleFavoritesOnly = viewModel::toggleFavoritesOnly,
                        onToggleRoleFilter = viewModel::toggleRoleFilter,
                        onResetAllFilters = viewModel::resetAllFilters,
                        onSelectBaseLayer = viewModel::selectBaseLayer,
                        onSelectOverlayContinuityMode = viewModel::setOverlayContinuityMode,
                        onOpenNoGpsSheet = { viewModel.setNoGpsSheetVisible(true) },
                        onCloseNoGpsSheet = { viewModel.setNoGpsSheetVisible(false) },
                        onNoGpsSearchQueryChange = viewModel::updateNoGpsSearchQuery,
                        onSelectNode = viewModel::selectNode,
                        onMapNodeClick = viewModel::onMapNodeClick,
                        onSightlineClick = viewModel::inspectSightlineFresnel,
                        onToggleMeasureMode = viewModel::toggleMeasureMode,
                        onClearMeasureAnchors = viewModel::clearMeasureAnchors,
                        onUseSelfAsAnchorA = viewModel::useSelfAsMeasureAnchorA,
                        onOpenDirectLinksSheet = { viewModel.setDirectLinksSheetVisible(true) },
                        onCloseDirectLinksSheet = { viewModel.setDirectLinksSheetVisible(false) },
                        onToggleDirectLinksSort = viewModel::toggleDirectLinksSort,
                        onMeasureDirectLinkFromSelf = viewModel::measureDirectLinkFromSelf,
                        onToggleLosMode = viewModel::toggleLosMode,
                        onMapCoordinateTap = viewModel::onMapCoordinateTap,
                        onToggleLosDrawerExpanded = viewModel::toggleLosDrawerExpanded,
                        onLosTxHeightChange = viewModel::updateLosTxHeight,
                        onLosRxHeightChange = viewModel::updateLosRxHeight,
                        onLosFrequencyChange = viewModel::updateLosFrequency,
                        onLosTxPowerChange = viewModel::updateLosTxPower,
                        onLosTxGainChange = viewModel::updateLosTxGain,
                        onLosRxGainChange = viewModel::updateLosRxGain,
                        onLosSensitivityChange = viewModel::updateLosSensitivity,
                        onApplyLosMastFix = viewModel::applyLosMastFix,
                        onUseSelfAsLosPointA = viewModel::useSelfAsLosPointA,
                        onSwapLosEndpoints = viewModel::swapLosEndpoints,
                        onClearLosEndpoints = viewModel::clearLosEndpoints,
                        onRetryLosElevation = viewModel::retryLosElevation,
                        onUseFlatTerrainFallback = viewModel::applyFlatTerrainFallback,
                        onAnalyzeLosBetweenNodes = viewModel::analyzeLosBetweenNodes,
                        onInspectFresnelSightline = viewModel::inspectSightlineFresnel,
                        onFitBounds = viewModel::requestFitBounds,
                        onDismissError = viewModel::dismissError,
                        onStartupZoomStarted = viewModel::markStartupZoomStarted,
                        onSaveCameraState = viewModel::saveMapCameraState,
                        onToggleAggregateCoverage = viewModel::toggleAggregateCoverage,
                        onUpdateAggregateRadiusKm = viewModel::updateAggregateRadiusKm,
                        onUpdateAggregateMastMeters = viewModel::updateAggregateMastMeters,
                        onRefreshAggregateCoverage = viewModel::refreshAggregateCoverage,
                        onCancelAggregateCoverageCompute = viewModel::cancelAggregateCoverageCompute,
                        onDismissAggregateCoverageError = viewModel::dismissAggregateCoverageError,
                        onToggleAddNodeMode = viewModel::toggleAddNodeMode,
                        onOpenNewNodeEditor = { lat, lon -> viewModel.openNewNodeEditor(lat = lat, lon = lon) },
                        onOpenNewNodeEditorForCandidate = { cand, mastMeters ->
                            viewModel.openNewNodeEditor(
                                lat = cand.latitude,
                                lon = cand.longitude,
                                defaultLongName = "Bridge Relay #${cand.rank}",
                                defaultShortName = "BR${cand.rank}",
                                defaultAltitudeMeters = kotlin.math.round(cand.groundElevationMeters).toInt(),
                                defaultRole = "ROUTER",
                                defaultNotes = String.format(
                                    java.util.Locale.US,
                                    "Bridge #%d • Bottleneck %+.1f dB • Mast %.0f m AGL",
                                    cand.rank,
                                    cand.worstLinkMarginDb,
                                    mastMeters
                                )
                            )
                        },
                        onOpenEditNodeEditor = viewModel::openEditNodeEditor,
                        onStartCoordinatePickForEditor = viewModel::startCoordinatePickForEditor,
                        onDismissNodeEditor = viewModel::dismissNodeEditor,
                        onSaveNodeEditorDraft = viewModel::saveNodeEditorDraft,
                        onDeleteManualNode = viewModel::deleteManualNode,
                        onRevertNodeEdits = viewModel::revertNodeEdits,
                        onBuildNodeDbBackupJson = viewModel::buildNodeDbBackupJson,
                        onConfirmPendingImportMerge = viewModel::confirmPendingImportMerge,
                        onConfirmPendingImportReplace = viewModel::confirmPendingImportReplace,
                        onDismissPendingImport = viewModel::dismissPendingImport,
                        onAssignViewshedFromNode = { node ->
                            viewshedViewModel.applyNodeHandoffAndCalculate(node, uiState.allNodes)
                            viewModel.selectNode(null)
                        },
                        onAssignViewshedRx = { node ->
                            if (workspaceStateViewModel.coordinator.state.value.viewshedRangePreset.isLidar) {
                                workspaceStateViewModel.coordinator.selectViewshedRangePreset(ViewshedRangePreset.DEM_10KM)
                            }
                            viewshedViewModel.selectRxNode(node)
                            viewModel.selectNode(null)
                            workspaceStateViewModel.coordinator.recordHandoff(node, WorkspaceMode.VIEWSHED)
                        },
                        onAssignBridgeA = { node ->
                            bridgeViewModel.applyNodeHandoffForEndpoint(
                                target = BridgePlacementTarget.TX,
                                node = node,
                                autoSolveIfReady = true
                            )
                            viewModel.selectNode(null)
                        },
                        onAssignBridgeB = { node ->
                            bridgeViewModel.applyNodeHandoffForEndpoint(
                                target = BridgePlacementTarget.RX,
                                node = node,
                                autoSolveIfReady = true
                            )
                            viewModel.selectNode(null)
                        },
                        onAssignLidarFromNode = { node ->
                            lidarViewModel.applyNodeHandoffAndCalculate(node)
                            viewModel.selectNode(null)
                        },
                        onToggleNodeConfigLock = viewModel::setNodeConfigLocked,
                        onToggleNodeFavorite = viewModel::setNodeFavorite,
                        onToggleNodeFavoriteByNum = viewModel::toggleNodeFavoriteByNum,
                        onUpdateNodeSolarConfig = viewModel::updateNodeSolarConfig,
                        onToggleChUtilHeatmap = viewModel::toggleChUtilHeatmap,
                        onSelectChUtilHeatmapMetric = viewModel::setChUtilHeatmapMetric,
                        onSelectChUtilHeatmapTimeMode = viewModel::setChUtilHeatmapTimeMode,
                        onCenterOnNode = { viewModel.centerOnNode(it) },
                        onToggleNeighborLinks = viewModel::toggleNeighborLinks,
                        onSetMapPinFilterMode = viewModel::setMapPinFilterMode,
                        onToggleTerrainGrid = viewModel::toggleTerrainGrid,
                        onUpdateNodeRfConfig = { node, cfg ->
                            val normalized = cfg.normalized()
                            viewModel.updateNodeRfConfig(
                                node = node,
                                antennaHeightFeet = normalized.mastHeightFeet,
                                txPowerDbm = normalized.txPowerDbm,
                                antennaGainDbi = normalized.antennaGainDbi,
                                cableLossDb = normalized.cableLossDb,
                                hwModel = normalized.hwModel,
                                avgCurrentDrawMa = normalized.avgCurrentDrawMa,
                                batteryCapacityMah = normalized.batteryCapacityMah,
                                solarPanelWatts = normalized.solarPanelWatts,
                                batteryChemistry = normalized.batteryChemistry,
                                batteryNominalVoltage = normalized.batteryNominalVoltage,
                                panelTiltDegrees = normalized.panelTiltDegrees
                            )
                            if (!node.isConfigLocked) {
                                val updatedNode = node.copy(
                                    antennaHeightFeet = normalized.mastHeightFeet,
                                    txPowerDbm = normalized.txPowerDbm,
                                    antennaGainDbi = normalized.antennaGainDbi,
                                    cableLossDb = normalized.cableLossDb,
                                    hwModel = normalized.hwModel,
                                    avgCurrentDrawMa = normalized.avgCurrentDrawMa,
                                    batteryCapacityMah = normalized.batteryCapacityMah,
                                    solarPanelWatts = normalized.solarPanelWatts,
                                    batteryChemistry = normalized.batteryChemistry,
                                    batteryNominalVoltage = normalized.batteryNominalVoltage,
                                    panelTiltDegrees = normalized.panelTiltDegrees
                                )
                                workspaceStateViewModel.activeStudySessionRepository.updateFromNodeConfig(
                                    node = updatedNode,
                                    config = NodeSiteConfigState.fromMeshNode(updatedNode, connectedRadioRfProfile)
                                )
                            }
                        },
                        onSaveNodeTemplate = { template -> viewModel.saveNodeTemplate(template) },
                        onDeleteNodeTemplate = viewModel::deleteNodeTemplate
                    ),
                    viewshedActions = ViewshedModeActions(
                        onTogglePlacementMode = { mode ->
                            viewshedViewModel.togglePlacementMode(mode)
                            val nextMode = viewshedViewModel.uiState.value.placementMode
                            bridgeViewModel.setPlacementModeExternal(nextMode)
                            lidarViewModel.setPlacementModeExternal(nextMode)
                        },
                        onDisarmPlacementMode = disarmAllPlacementModes,
                        onPlacePinFromMapTap = { lat, lon ->
                            viewshedViewModel.placePinFromMapTap(lat, lon)
                            syncViewshedToBridge()
                        },
                        onPlacePinFromNodeTap = { node ->
                            viewshedViewModel.placePinFromNodeTap(node)
                            syncViewshedToBridge()
                        },
                        onMapOrNodeTapped = { lat, lon, node ->
                            if (viewshedViewModel.onMapOrNodeTapped(lat, lon, node)) {
                                syncViewshedToBridge()
                            }
                        },
                        onTxDragEnd = { lat, lon ->
                            viewshedViewModel.onTxDragEnd(lat, lon)
                            syncViewshedToBridge()
                        },
                        onRxDragEnd = { lat, lon ->
                            viewshedViewModel.onRxDragEnd(lat, lon)
                            syncViewshedToBridge()
                        },
                        onSelectExistingNode = { node ->
                            viewshedViewModel.selectExistingNode(node)
                            syncViewshedToBridge()
                        },
                        onSelectRxNode = { node ->
                            viewshedViewModel.selectRxNode(node)
                            syncViewshedToBridge()
                        },
                        onSwapTxRx = {
                            viewshedViewModel.swapTxAndRx()
                            syncViewshedToBridge()
                        },
                        onAntennaHeightChange = viewshedViewModel::updateAntennaHeight,
                        onRxAntennaHeightChange = viewshedViewModel::updateRxAntennaHeight,
                        onRadiusKmChange = viewshedViewModel::updateRadiusKm,
                        onFrequencyChange = viewshedViewModel::updateFrequencyText,
                        onTxPowerChange = viewshedViewModel::updateTxPowerDbm,
                        onAntennaGainChange = viewshedViewModel::updateAntennaGainDbi,
                        onSensitivityChange = viewshedViewModel::updateSensitivityDbm,
                        onRxPowerChange = viewshedViewModel::updateRxPowerDbm,
                        onRxAntennaGainChange = viewshedViewModel::updateRxAntennaGainDbi,
                        onRxSensitivityChange = viewshedViewModel::updateRxSensitivityDbm,
                        onOpacityChange = viewshedViewModel::updateOverlayOpacity,
                        onCalculateCoverage = { viewshedViewModel.calculateCoverage(uiState.allNodes) },
                        onTogglePinSnapshot = viewshedViewModel::togglePinSnapshot,
                        onToggleShowSnapshotOnMap = viewshedViewModel::toggleShowSnapshotOnMap,
                        suggestedLayerName = viewshedViewModel.suggestDefaultLayerName(),
                        suggestedLayerTint = viewshedViewModel.suggestNextLayerTint(),
                        onSaveLayer = viewshedViewModel::saveCurrentViewshedAsLayer,
                        onToggleSavedLayerEnabled = viewshedViewModel::toggleSavedLayerEnabled,
                        onToggleSavedLayerRenderMode = viewshedViewModel::toggleSavedLayerRenderMode,
                        onDeleteSavedLayer = viewshedViewModel::deleteSavedLayer,
                        onClearCurrentViewshed = viewshedViewModel::clearCurrentViewshed,
                        onClearAllAndStartFresh = {
                            viewshedViewModel.clearAllAndStartFresh()
                            syncViewshedToBridge()
                        },
                        onSendToBridge = {
                            val latestViewshed = viewshedViewModel.uiState.value
                            if (bridgeViewModel.importFromViewshed(latestViewshed, autoSolve = true)) {
                                workspaceStateViewModel.coordinator.switchMode(WorkspaceMode.BRIDGE)
                            }
                        },
                        onApplyMastFix = viewshedViewModel::applyMastFix,
                        onInspectObstructedNode = viewshedViewModel::inspectObstructedNodeForFix,
                        onDismissError = viewshedViewModel::dismissError,
                        onToggleTxConfigLock = {
                            val next = !viewshedViewModel.uiState.value.txConfigLocked
                            viewshedViewModel.setTxConfigLocked(next)
                            viewshedViewModel.uiState.value.sourceNode?.let { viewModel.setNodeConfigLocked(it, next) }
                            syncViewshedToBridge()
                        },
                        onToggleRxConfigLock = {
                            val next = !viewshedViewModel.uiState.value.rxConfigLocked
                            viewshedViewModel.setRxConfigLocked(next)
                            viewshedViewModel.uiState.value.rxNode?.let { viewModel.setNodeConfigLocked(it, next) }
                            syncViewshedToBridge()
                        },
                        onToggleTxFollowMe = {
                            viewshedViewModel.toggleTxFollowMe()
                            val lat = liveTravelTelemetry.latitude
                            val lon = liveTravelTelemetry.longitude
                            if (lat != null && lon != null && liveTravelTelemetry.hasValidPosition) {
                                viewshedViewModel.onLiveConnectedPositionUpdated(lat, lon, liveTravelTelemetry.altitudeMeters, forceImmediate = true)
                            }
                            syncViewshedToBridge()
                        },
                        onToggleRxFollowMe = {
                            viewshedViewModel.toggleRxFollowMe()
                            val lat = liveTravelTelemetry.latitude
                            val lon = liveTravelTelemetry.longitude
                            if (lat != null && lon != null && liveTravelTelemetry.hasValidPosition) {
                                viewshedViewModel.onLiveConnectedPositionUpdated(lat, lon, liveTravelTelemetry.altitudeMeters, forceImmediate = true)
                            }
                            syncViewshedToBridge()
                        },
                        onToggleRibbonPreview = {
                            viewshedViewModel.toggleRibbonPreview()
                            syncViewshedToBridge()
                        }
                    ),
                    bridgeActions = BridgeModeActions(
                        onTogglePlacementMode = { mode ->
                            bridgeViewModel.togglePlacementMode(mode)
                            val nextMode = bridgeViewModel.uiState.value.placementMode
                            viewshedViewModel.setPlacementModeExternal(nextMode)
                            lidarViewModel.setPlacementModeExternal(nextMode)
                        },
                        onDisarmPlacementMode = disarmAllPlacementModes,
                        onMapTap = { lat, lon ->
                            bridgeViewModel.placePinFromMapTap(lat, lon)
                            syncBridgeToViewshed()
                        },
                        onPlacePinFromNodeTap = { node ->
                            bridgeViewModel.placePinFromNodeTap(node)
                            syncBridgeToViewshed()
                        },
                        onMapOrNodeTapped = { lat, lon, node ->
                            if (bridgeViewModel.onMapOrNodeTapped(lat, lon, node)) {
                                syncBridgeToViewshed()
                            }
                        },
                        onTxDragEnd = { lat, lon ->
                            bridgeViewModel.onTxDragEnd(lat, lon)
                            syncBridgeToViewshed()
                        },
                        onRxDragEnd = { lat, lon ->
                            bridgeViewModel.onRxDragEnd(lat, lon)
                            syncBridgeToViewshed()
                        },
                        onSelectTxNode = { node ->
                            bridgeViewModel.selectTxNode(node)
                            syncBridgeToViewshed()
                        },
                        onSelectRxNode = { node ->
                            bridgeViewModel.selectRxNode(node)
                            syncBridgeToViewshed()
                        },
                        onSwapTxRx = {
                            bridgeViewModel.swapTxAndRx()
                            syncBridgeToViewshed()
                        },
                        onClearOverlay = bridgeViewModel::clearBridgeOverlay,
                        onResetAll = {
                            bridgeViewModel.resetBridgeAll()
                            syncBridgeToViewshed()
                        },
                        onTxHeightChange = bridgeViewModel::updateTxAntennaHeight,
                        onRxHeightChange = bridgeViewModel::updateRxAntennaHeight,
                        onRelayHeightChange = bridgeViewModel::updateRelayAntennaHeight,
                        onRadiusKmChange = bridgeViewModel::updateRadiusKm,
                        onFrequencyChange = bridgeViewModel::updateFrequencyText,
                        onTxPowerChange = bridgeViewModel::updateTxPowerDbm,
                        onTxAntennaGainChange = bridgeViewModel::updateTxAntennaGainDbi,
                        onTxSensitivityChange = bridgeViewModel::updateTxSensitivityDbm,
                        onRxPowerChange = bridgeViewModel::updateRxPowerDbm,
                        onRxAntennaGainChange = bridgeViewModel::updateRxAntennaGainDbi,
                        onRxSensitivityChange = bridgeViewModel::updateRxSensitivityDbm,
                        onRelayPowerChange = bridgeViewModel::updateRelayPowerDbm,
                        onRelayAntennaGainChange = bridgeViewModel::updateRelayAntennaGainDbi,
                        onRelaySensitivityChange = bridgeViewModel::updateRelaySensitivityDbm,
                        onOpacityChange = bridgeViewModel::updateOverlayOpacity,
                        onCalculateBridge = bridgeViewModel::calculateBridge,
                        onSelectCandidate = bridgeViewModel::selectCandidateIndex,
                        onSelectDrawerTab = bridgeViewModel::selectDrawerTab,
                        onSelectObstruction = bridgeViewModel::selectObstruction,
                        onDismissError = bridgeViewModel::dismissError,
                        onSelectProfileMode = bridgeViewModel::selectProfileMode,
                        onScrubProfileSample = bridgeViewModel::updateScrubbedProfileSample,
                        onRetryLiveProfile = bridgeViewModel::retryLiveProfile,
                        onToggleTxConfigLock = {
                            val next = !bridgeViewModel.uiState.value.txConfigLocked
                            bridgeViewModel.setTxConfigLocked(next)
                            bridgeViewModel.uiState.value.txNode?.let { viewModel.setNodeConfigLocked(it, next) }
                            syncBridgeToViewshed()
                        },
                        onToggleRxConfigLock = {
                            val next = !bridgeViewModel.uiState.value.rxConfigLocked
                            bridgeViewModel.setRxConfigLocked(next)
                            bridgeViewModel.uiState.value.rxNode?.let { viewModel.setNodeConfigLocked(it, next) }
                            syncBridgeToViewshed()
                        },
                        onToggleFixSelection = bridgeViewModel::toggleFixSelection,
                        onApplySingleFix = bridgeViewModel::applySingleFix,
                        onApplySelectedFixes = bridgeViewModel::applySelectedFixes,
                        onUndoLastFix = bridgeViewModel::undoLastAppliedFix,
                        onToggleTxFollowMe = {
                            bridgeViewModel.toggleTxFollowMe()
                            val lat = liveTravelTelemetry.latitude
                            val lon = liveTravelTelemetry.longitude
                            if (lat != null && lon != null && liveTravelTelemetry.hasValidPosition) {
                                bridgeViewModel.onLiveConnectedPositionUpdated(lat, lon, liveTravelTelemetry.altitudeMeters, forceImmediate = true)
                            }
                            syncBridgeToViewshed()
                        },
                        onToggleRxFollowMe = {
                            bridgeViewModel.toggleRxFollowMe()
                            val lat = liveTravelTelemetry.latitude
                            val lon = liveTravelTelemetry.longitude
                            if (lat != null && lon != null && liveTravelTelemetry.hasValidPosition) {
                                bridgeViewModel.onLiveConnectedPositionUpdated(lat, lon, liveTravelTelemetry.altitudeMeters, forceImmediate = true)
                            }
                            syncBridgeToViewshed()
                        },
                        onToggleRibbonPreview = {
                            bridgeViewModel.toggleRibbonPreview()
                            syncBridgeToViewshed()
                        }
                    ),
                    lidarActions = LidarStreetModeActions(
                        onTogglePlacementMode = { mode ->
                            lidarViewModel.togglePlacementMode(mode)
                            val nextMode = lidarViewModel.uiState.value.placementMode
                            viewshedViewModel.setPlacementModeExternal(nextMode)
                            bridgeViewModel.setPlacementModeExternal(nextMode)
                        },
                        onDisarmPlacementMode = disarmAllPlacementModes,
                        onMapTap = { lat, lon ->
                            lidarViewModel.placePinFromMapTap(lat, lon)
                            syncLidarTxToDemAndBridge()
                        },
                        onPlacePinFromNodeTap = { node ->
                            lidarViewModel.placePinFromNodeTap(node)
                            syncLidarTxToDemAndBridge()
                        },
                        onMapOrNodeTapped = { lat, lon, node ->
                            if (lidarViewModel.onMapOrNodeTapped(lat, lon, node)) {
                                syncLidarTxToDemAndBridge()
                            }
                        },
                        onTxDragEnd = { lat, lon ->
                            lidarViewModel.setTxDragCoordinate(lat, lon)
                            syncLidarTxToDemAndBridge()
                        },
                        onSelectTxNode = { node ->
                            lidarViewModel.selectTxNode(node)
                            syncLidarTxToDemAndBridge()
                        },
                        onTxHeightSliderChange = lidarViewModel::updateTxHeightFromSlider,
                        onTxHeightTextChange = lidarViewModel::updateTxHeightFromText,
                        onRxHeightSliderChange = lidarViewModel::updateRxHeightFromSlider,
                        onRxHeightTextChange = lidarViewModel::updateRxHeightFromText,
                        onRadiusSliderChange = lidarViewModel::updateRadiusFromSlider,
                        onRadiusTextChange = lidarViewModel::updateRadiusFromText,
                        onFrequencyChange = lidarViewModel::updateFrequencyText,
                        onTxPowerChange = lidarViewModel::updateTxPowerDbm,
                        onAntennaGainChange = lidarViewModel::updateAntennaGainDbi,
                        onCableLossChange = lidarViewModel::updateCableLossDb,
                        onOpacityChange = lidarViewModel::updateOverlayOpacity,
                        onCalculateViewshed = lidarViewModel::calculateViewshed,
                        onImportLocalLidar = triggerLidarGridPicker,
                        onExportGeoTiff = triggerLidarGeoTiffExport,
                        onClearImportedLidar = lidarViewModel::clearImportedLocalPatch,
                        onClearOverlay = lidarViewModel::clearOverlayOnly,
                        onResetPins = {
                            lidarViewModel.resetPinsAndOverlay()
                            viewshedViewModel.clearAllAndStartFresh()
                            bridgeViewModel.resetBridgeAll()
                            workspaceStateViewModel.activeStudySessionRepository.clearSession(WorkspaceMode.VIEWSHED)
                        },
                        onDismissExportStatus = lidarViewModel::dismissExportStatus,
                        onDismissError = lidarViewModel::dismissError
                    ),
                    offlineDemState = offlineDemState,
                    offlineActions = OfflineMapsActions(
                        onToggleOfflineOnly = { enabled ->
                            OfflineDemPackManager.setOfflineOnlyMode(applicationContext, enabled)
                        },
                        onDownloadPreset = { preset ->
                            OfflineDemPackManager.startPresetDownload(applicationContext, preset)
                        },
                        onDownloadViewport = { north, south, west, east ->
                            OfflineDemPackManager.startViewportDownload(
                                context = applicationContext,
                                northLat = north,
                                southLat = south,
                                westLon = west,
                                eastLon = east
                            )
                        },
                        onCancelDownload = OfflineDemPackManager::cancelDownload,
                        onClearCache = {
                            OfflineDemPackManager.clearDemCache(applicationContext)
                        },
                        onDismissMessages = OfflineDemPackManager::dismissMessages
                    ),
                    liveSyncState = liveSyncState,
                    liveSyncActions = LiveSyncActions(
                        onUpdateConfig = workspaceStateViewModel.liveSyncRepository::updateConfig,
                        onConnect = { cfg -> workspaceStateViewModel.liveSyncRepository.connect(cfg) },
                        onDisconnect = workspaceStateViewModel.liveSyncRepository::disconnect,
                        onDismissError = workspaceStateViewModel.liveSyncRepository::dismissError,
                        onClearLocalDatabase = {
                            viewModel.clearLocalDatabase()
                            viewshedViewModel.resetForFreshNodeDb()
                            bridgeViewModel.resetForFreshNodeDb()
                            lidarViewModel.resetPinsAndOverlay()
                            workspaceStateViewModel.activeStudySessionRepository.clearSession(WorkspaceMode.MESH)
                        }
                    ),
                    bleSyncState = bleSyncState,
                    bleSyncActions = BleSyncActions(
                        onStartScan = workspaceStateViewModel.bleRepository::startScan,
                        onStopScan = workspaceStateViewModel.bleRepository::stopScan,
                        onConnectDevice = workspaceStateViewModel.bleRepository::connectToDevice,
                        onReconnectSaved = workspaceStateViewModel.bleRepository::reconnectSavedRadio,
                        onRetryNow = workspaceStateViewModel.bleRepository::retryConnectionNow,
                        onDisconnect = workspaceStateViewModel.bleRepository::disconnect,
                        onForgetSaved = workspaceStateViewModel.bleRepository::forgetSavedRadio,
                        onDismissError = workspaceStateViewModel.bleRepository::dismissError,
                        onCenterOnMyRadio = {
                            viewModel.centerOnMyRadio(bleSyncState.myNodeNum)
                        },
                        onSetAutoReconnectEnabled = workspaceStateViewModel.bleRepository::setAutoReconnectEnabled
                    ),
                    notificationConfig = notificationConfig,
                    notificationActions = NotificationSettingsActions(
                        onSetEnabled = workspaceStateViewModel.notificationPrefsRepository::setEnabled,
                        onSetActiveWindowMinutes = workspaceStateViewModel.notificationPrefsRepository::setActiveWindowMinutes,
                        onSetShowLocalBattery = workspaceStateViewModel.notificationPrefsRepository::setShowLocalBattery,
                        onSetShowLocalEnvironment = workspaceStateViewModel.notificationPrefsRepository::setShowLocalEnvironment,
                        onSetShowPacketRate = workspaceStateViewModel.notificationPrefsRepository::setShowPacketRate,
                        onSetShowLastHeardNode = workspaceStateViewModel.notificationPrefsRepository::setShowLastHeardNode,
                        onSetShowNoiseFloor = workspaceStateViewModel.notificationPrefsRepository::setShowNoiseFloor,
                        onToggleSurveyTrail = { workspaceStateViewModel.surveyTrailRecorder.toggleSurvey() },
                        onClearSurveyTrail = workspaceStateViewModel.surveyTrailRecorder::clearTrail
                    ),
                    bleAlertPrefs = bleAlertPrefs,
                    bleAlertActions = BleAlertSettingsActions(
                        onApplyPreset = workspaceStateViewModel.notificationPrefsRepository::applyBleAlertPreset,
                        onSetBannerEnabled = workspaceStateViewModel.notificationPrefsRepository::setDisconnectBannerEnabled,
                        onSetSoundEnabled = workspaceStateViewModel.notificationPrefsRepository::setDisconnectSoundEnabled,
                        onSetVibrationEnabled = workspaceStateViewModel.notificationPrefsRepository::setDisconnectVibrationEnabled,
                        onSetMuteAllAlerts = workspaceStateViewModel.notificationPrefsRepository::setMuteAllAlerts
                    ),
                    surveyTrailState = surveyTrailState,
                    packetFirehose = packetFirehose,
                    firmwareLogs = firmwareLogs,
                    lastPacketTimestampMs = lastPacketTimestampMs,
                    bleLiveNodeLastHeardMs = bleLiveNodeLastHeardMs,
                    firehoseFilterState = firehoseFilterState,
                    onUpdateFirehoseFilterState = viewModel::setFirehoseFilterState,
                    onClearPacketFirehose = viewModel::clearPacketFirehose,
                    onClearFirmwareLogs = viewModel::clearFirmwareLogs,
                    onSelectFadeMarginPreset = workspaceStateViewModel.environmentHolder::setFadeMarginPreset,
                    telemetryHistoryRepository = workspaceStateViewModel.telemetryHistoryRepository,
                    pinnedGpsTrackPoints = pinnedGpsTrackPoints,
                    pinnedTrackNodeNum = pinnedTrackNodeNum,
                    onTogglePinTrackToMainMap = workspaceStateViewModel::togglePinTrackToMainMap,
                    telemetryTimeframe = telemetryTimeframe,
                    onSelectTelemetryTimeframe = { tf ->
                        workspaceStateViewModel.setTelemetryTimeframe(tf)
                        viewModel.setTelemetryTimeframe(tf)
                    },
                    nodeTelemetryUiState = nodeTelemetryUiState,
                    onSelectTelemetryNodeNum = viewModel::selectTelemetryNode,
                    nodeMultiSampleAverages = nodeMultiSampleAverages,
                    nodeChUtilAveragesLastHour = nodeChUtilAveragesLastHour,
                    traceroutes = traceroutes,
                    activeTraceroute = activeTraceroute,
                    pendingTracerouteTargetNum = pendingTracerouteTargetNum,
                    onSelectTraceroute = viewModel::selectActiveTraceroute,
                    onClearActiveTraceroute = viewModel::clearActiveTraceroute,
                    onSendTraceroute = viewModel::sendTraceroute,
                    connectedRadioNodeNum = bleSyncState.myNodeNum,
                    selectedMapStyle = selectedMapStyle,
                    previousMapStyle = previousMapStyle,
                    onSelectMapStyle = viewModel::selectMapStyle,
                    onFlipToPreviousMapStyle = { viewModel.flipToPreviousMapStyle() },
                    showZoomButtons = showZoomButtons,
                    onToggleShowZoomButtons = viewModel::toggleShowZoomButtons,
                    favoriteWatchdogConfig = favoriteWatchdogConfig,
                    favoriteWatchdogActions = FavoriteWatchdogActions(
                        onSetEnabled = viewModel::setWatchdogEnabled,
                        onSetOverdueMinutes = viewModel::setWatchdogOverdueMinutes,
                        onSetLowVoltageEnabled = viewModel::setWatchdogLowVoltageEnabled,
                        onSetLowPackVoltageVolts = viewModel::setWatchdogLowPackVoltageVolts,
                        onSetHighChUtilEnabled = viewModel::setWatchdogHighChUtilEnabled
                    ),
                    spiderfiedState = spiderfiedState,
                    onTriggerSpiderfy = viewModel::triggerSpiderfy,
                    onUpdateSpiderfySpokes = viewModel::updateSpiderfySpokes,
                    onClearSpiderfy = viewModel::clearSpiderfy,
                    liveTravelTelemetry = liveTravelTelemetry,
                    locationTrackingMode = locationTrackingMode,
                    onSelectLocationTrackingMode = viewModel::setLocationTrackingMode,
                    onClearDriveTestTrail = viewModel::clearDriveTestTrail,
                    liveFresnelRibbonData = liveFresnelRibbonData,
                    commsChannels = commsChannels,
                    commsSummaries = commsSummaries,
                    commsUnreadBadge = commsUnreadBadge,
                    commsActions = MeshCommsActions(
                        observeMessages = workspaceStateViewModel::observeCommsMessages,
                        onActiveConversationChange = workspaceStateViewModel::setActiveOpenCommsConversation,
                        onClearConversation = workspaceStateViewModel::clearCommsConversation,
                        onSendMessage = workspaceStateViewModel::sendMeshTextMessage,
                        onRetryMessage = workspaceStateViewModel::retryMeshMessage
                    ),
                    directedNeighborEdges = directedNeighborEdges,
                    telemetryPollState = telemetryPollState,
                    onPollNodeTelemetry = viewModel::pollNodeTelemetry,
                    onProbeNodeSignalNoiseFloor = viewModel::probeNodeSignalAndNoiseFloor,
                    rangeTestState = rangeTestState,
                    onStartRangeTest = viewModel::startRangeTest,
                    onStopRangeTest = viewModel::stopRangeTest,
                    localProfileSnapshot = localProfileSnapshot,
                    remoteAdminState = remoteAdminState,
                    savedRadioProfiles = savedRadioProfiles,
                    onOpenRemoteAdmin = viewModel::openRemoteAdminForNode,
                    onUpdateRemoteAdminDraft = viewModel::updateRemoteAdminDraft,
                    onApplyRemoteAdminConfig = viewModel::applyRemoteAdminConfig,
                    onRebootRemoteAdminNode = viewModel::rebootRemoteAdminNode,
                    onSaveRadioProfile = viewModel::saveCurrentRadioProfile,
                    onDeleteRadioProfile = viewModel::deleteRadioProfile,
                    computeProfileDiff = viewModel::computeProfileDiff,
                    onCloneRadioProfile = viewModel::cloneRadioProfile,
                    onImportChannelUrl = viewModel::importChannelUrl,
                    onRequestTracerouteProbe = viewModel::requestTracerouteProbe,
                    onCompareTracerouteInRfBench = viewModel::compareTracerouteInRfBench,
                    loraBenchConfig = loraBenchConfig,
                    onUpdateLoraBenchConfig = viewModel::updateLoraBenchConfig,
                    measuredOverAirLink = measuredOverAirLink,
                    onClearMeasuredOverAirLink = viewModel::clearMeasuredOverAirLink,
                    highContrastCabMode = highContrastCabMode,
                    onToggleHighContrastCabMode = {
                        viewModel.setHighContrastCabMode(!highContrastCabMode)
                    },
                    autoShowTraceroutePopup = autoShowTraceroutePopup,
                    onToggleAutoShowTraceroutePopup = {
                        viewModel.setAutoShowTraceroutePopup(!autoShowTraceroutePopup)
                    },
                    vibrateOnTraceroute = vibrateOnTraceroute,
                    onToggleVibrateOnTraceroute = {
                        viewModel.setVibrateOnTraceroute(!vibrateOnTraceroute)
                    },
                    fullMapTracerouteNonce = fullMapTracerouteNonce,
                    fallbackOriginGps = fallbackOriginGps,
                    outreachContactConfig = outreachContactConfig,
                    onUpdateOutreachContactConfig = viewModel::updateOutreachContactConfig,
                    tracerouteHistoryRecords = tracerouteHistoryRecords,
                    tracerouteCooldownSec = tracerouteCooldownRemainingSec,
                    activeTraceroutePopup = activeTraceroutePopup,
                    onDismissTraceroutePopup = viewModel::dismissTraceroutePopup,
                    onViewTracerouteOnFullMap = viewModel::viewTracerouteOnFullMap,
                    allTelemetrySamplesForSelectedNode = allTelemetrySamplesForSelectedNode,
                    onShowHistoricalTracerouteOnMap = viewModel::showHistoricalTracerouteOnMap,
                    onDeleteTracerouteRecord = viewModel::deleteTracerouteRecord,
                    onClearAllTracerouteHistory = viewModel::clearAllTracerouteHistory,
                    nodeTemplates = nodeTemplates,
                    connectedRadioRfProfile = connectedRadioRfProfile,
                    activeStudySession = activeStudySession,
                    onUpdateStudyTxConfig = { cfg ->
                        if (coordinatorState.activeMode == WorkspaceMode.BRIDGE) {
                            bridgeViewModel.updateTxSiteConfig(cfg)
                        } else {
                            viewshedViewModel.updateTxSiteConfig(cfg)
                        }
                    },
                    onUpdateStudyRxConfig = { cfg ->
                        if (coordinatorState.activeMode == WorkspaceMode.BRIDGE) {
                            bridgeViewModel.updateRxSiteConfig(cfg)
                        } else {
                            viewshedViewModel.updateRxSiteConfig(cfg)
                        }
                    }
                )
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            enforceVisibleSystemStatusBar()
        }
    }

    private fun enforceVisibleSystemStatusBar() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
            show(WindowInsetsCompat.Type.statusBars())
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val clipUri = intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
        val uri: Uri? = when (intent.action) {
            Intent.ACTION_VIEW -> intent.data ?: clipUri
            Intent.ACTION_SEND -> {
                val streamUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                streamUri ?: clipUri ?: intent.data
            }
            else -> null
        }
        if (uri != null) {
            viewModel.loadFromUri(uri)
        }
    }

    companion object {
        const val ROUTE_MAP = "map"
        const val ROUTE_VIEWSHED = "viewshed"
        const val ROUTE_BRIDGE = "bridge"
        const val ROUTE_TELEMETRY = "telemetry"
    }
}
