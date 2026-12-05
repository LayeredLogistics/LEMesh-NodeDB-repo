package us.lemesh.nodedb.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GpsOff
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.CellTower
import androidx.compose.material.icons.outlined.Engineering
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.ContactMail
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Engineering
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.Vibration
import us.lemesh.nodedb.data.MeshGeoUtils
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import org.meshtastic.proto.Config
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.ActiveStudySessionState
import us.lemesh.nodedb.data.AlignmentTarget
import us.lemesh.nodedb.data.BleAlertPreferences
import us.lemesh.nodedb.data.BleConnectionStatus
import us.lemesh.nodedb.data.BleSyncUiState
import us.lemesh.nodedb.data.ConnectedRadioRfProfile
import us.lemesh.nodedb.data.DecodedChannelSetUrl
import us.lemesh.nodedb.data.DecodedTraceroute
import us.lemesh.nodedb.data.DirectedNeighborEdgeUi
import us.lemesh.nodedb.data.FadeMarginPreset
import us.lemesh.nodedb.data.FavoriteWatchdogConfig
import us.lemesh.nodedb.data.FirehoseFilterState
import us.lemesh.nodedb.data.FirmwareLogLine
import us.lemesh.nodedb.data.GpsTrackPointEntity
import us.lemesh.nodedb.data.LayerRenderMode
import us.lemesh.nodedb.data.LinkDiagnosticTier
import us.lemesh.nodedb.data.LiveFresnelRibbonData
import us.lemesh.nodedb.data.LivePacketEvent
import us.lemesh.nodedb.data.LiveSyncConfig
import us.lemesh.nodedb.data.LiveSyncUiState
import us.lemesh.nodedb.data.LiveTravelTelemetry
import us.lemesh.nodedb.data.LiveTravelTracker
import us.lemesh.nodedb.data.LocationTrackingMode
import us.lemesh.nodedb.data.LoraBenchConfig
import us.lemesh.nodedb.data.LosStatus
import us.lemesh.nodedb.data.MapExportEngine
import us.lemesh.nodedb.data.MeasuredOverAirLink
import us.lemesh.nodedb.data.MeshChannelConfig
import us.lemesh.nodedb.data.MeshConversationSummary
import us.lemesh.nodedb.data.MeshMessageEntity
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.MeshUnreadBadgeState
import us.lemesh.nodedb.data.MeshtasticWireInspector
import us.lemesh.nodedb.data.NodeMultiSampleAverages
import us.lemesh.nodedb.data.NodeTemplateEntity
import us.lemesh.nodedb.data.NodeTelemetryUiState
import us.lemesh.nodedb.data.OfflineDemPreset
import us.lemesh.nodedb.data.OfflineDemUiState
import us.lemesh.nodedb.data.OutreachContactConfig
import us.lemesh.nodedb.data.PersistentNotificationConfig
import us.lemesh.nodedb.data.ProfileDiffItem
import us.lemesh.nodedb.data.RadioProfileEntity
import us.lemesh.nodedb.data.RadioProfileSnapshot
import us.lemesh.nodedb.data.RangeTestConfig
import us.lemesh.nodedb.data.RangeTestState
import us.lemesh.nodedb.data.RelayBridgeEngine
import us.lemesh.nodedb.data.RelayCandidate
import us.lemesh.nodedb.data.RemoteAdminUiState
import us.lemesh.nodedb.data.RfViabilityTier
import us.lemesh.nodedb.data.SolarHardwareConfig
import us.lemesh.nodedb.data.SurveyTrailPoint
import us.lemesh.nodedb.data.SurveyTrailState
import us.lemesh.nodedb.data.TelemetryHistoryRepository
import us.lemesh.nodedb.data.TelemetryPollType
import us.lemesh.nodedb.data.TelemetryPollUiState
import us.lemesh.nodedb.data.TelemetrySampleEntity
import us.lemesh.nodedb.data.TelemetryTimeframe
import us.lemesh.nodedb.data.TraceroutePathFilter
import us.lemesh.nodedb.data.TracerouteRecordEntity
import us.lemesh.nodedb.data.ViewshedPointStatus
import us.lemesh.nodedb.ui.state.MapPinFilterMode
import us.lemesh.nodedb.ui.state.MapViewportState
import us.lemesh.nodedb.ui.state.OverlayContinuityMode
import us.lemesh.nodedb.ui.state.TechSubTab
import us.lemesh.nodedb.ui.state.ViewshedRangePreset
import us.lemesh.nodedb.ui.state.WorkspaceMode
import kotlin.math.roundToInt
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.HorizonDimens
import us.lemesh.nodedb.ui.theme.HorizonShapes
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.NodeDirectGreen
import us.lemesh.nodedb.ui.theme.NodeMultiHopSky
import us.lemesh.nodedb.ui.theme.NodeSelfAmber
import us.lemesh.nodedb.ui.theme.TacticalCanvas
import us.lemesh.nodedb.ui.theme.TacticalOutline
import us.lemesh.nodedb.ui.theme.TacticalSurface
import us.lemesh.nodedb.ui.theme.TacticalSurfaceElevated
import us.lemesh.nodedb.ui.theme.TextMuted
import us.lemesh.nodedb.ui.theme.TextPrimary
import us.lemesh.nodedb.ui.theme.TextSecondary
import us.lemesh.nodedb.ui.theme.formatMetricAnnotatedString
import us.lemesh.nodedb.ui.theme.tnum

data class MeshModeActions(
    val onLoadJsonClick: () -> Unit = {},
    val onClearJsonClick: () -> Unit = {},
    val onClearAllWithManualClick: (() -> Unit)? = null,
    val onSearchQueryChange: (String) -> Unit = {},
    val onToggleShowMqtt: () -> Unit = {},
    val onToggleRfSightlines: () -> Unit = {},
    val onToggleFavoritesOnly: () -> Unit = {},
    val onToggleRoleFilter: (String) -> Unit = {},
    val onResetAllFilters: () -> Unit = {},
    val onSelectBaseLayer: (MapBaseLayer) -> Unit = {},
    val onSelectOverlayContinuityMode: (OverlayContinuityMode) -> Unit = {},
    val onOpenNoGpsSheet: () -> Unit = {},
    val onCloseNoGpsSheet: () -> Unit = {},
    val onNoGpsSearchQueryChange: (String) -> Unit = {},
    val onSelectNode: (MeshNode?) -> Unit = {},
    val onMapNodeClick: (MeshNode) -> Unit = {},
    val onSightlineClick: (MeshNode) -> Unit = onMapNodeClick,
    val onToggleMeasureMode: () -> Unit = {},
    val onClearMeasureAnchors: () -> Unit = {},
    val onUseSelfAsAnchorA: () -> Unit = {},
    val onOpenDirectLinksSheet: () -> Unit = {},
    val onCloseDirectLinksSheet: () -> Unit = {},
    val onToggleDirectLinksSort: () -> Unit = {},
    val onMeasureDirectLinkFromSelf: (MeshNode) -> Unit = {},
    val onToggleLosMode: () -> Unit = {},
    val onMapCoordinateTap: (Double, Double) -> Unit = { _, _ -> },
    val onToggleLosDrawerExpanded: () -> Unit = {},
    val onLosTxHeightChange: (String) -> Unit = {},
    val onLosRxHeightChange: (String) -> Unit = {},
    val onLosFrequencyChange: (String) -> Unit = {},
    val onLosTxPowerChange: (String) -> Unit = {},
    val onLosTxGainChange: (String) -> Unit = {},
    val onLosRxGainChange: (String) -> Unit = {},
    val onLosSensitivityChange: (String) -> Unit = {},
    val onApplyLosMastFix: () -> Unit = {},
    val onUseSelfAsLosPointA: () -> Unit = {},
    val onSwapLosEndpoints: () -> Unit = {},
    val onClearLosEndpoints: () -> Unit = {},
    val onRetryLosElevation: () -> Unit = {},
    val onUseFlatTerrainFallback: () -> Unit = {},
    val onAnalyzeLosBetweenNodes: (MeshNode, MeshNode) -> Unit = { _, _ -> },
    val onInspectFresnelSightline: (MeshNode) -> Unit = {},
    val onFitBounds: () -> Unit = {},
    val onDismissError: () -> Unit = {},
    val onStartupZoomStarted: () -> Unit = {},
    val onSaveCameraState: (Double, Double, Double, Float) -> Unit = { _, _, _, _ -> },
    val onToggleAggregateCoverage: () -> Unit = {},
    val onUpdateAggregateRadiusKm: (Int) -> Unit = {},
    val onUpdateAggregateMastMeters: (Double) -> Unit = {},
    val onRefreshAggregateCoverage: () -> Unit = {},
    val onCancelAggregateCoverageCompute: () -> Unit = {},
    val onDismissAggregateCoverageError: () -> Unit = {},
    val onToggleAddNodeMode: () -> Unit = {},
    val onOpenNewNodeEditor: (Double?, Double?) -> Unit = { _, _ -> },
    val onOpenNewNodeEditorForCandidate: (RelayCandidate, Float) -> Unit = { cand, _ ->
        onOpenNewNodeEditor(cand.latitude, cand.longitude)
    },
    val onOpenEditNodeEditor: (MeshNode) -> Unit = {},
    val onStartCoordinatePickForEditor: (NodeEditorDraft) -> Unit = {},
    val onDismissNodeEditor: () -> Unit = {},
    val onSaveNodeEditorDraft: (NodeEditorDraft) -> String? = { null },
    val onDeleteManualNode: (MeshNode) -> Unit = {},
    val onRevertNodeEdits: (MeshNode) -> Unit = {},
    val onBuildNodeDbBackupJson: (() -> String)? = null,
    val onConfirmPendingImportMerge: () -> Unit = {},
    val onConfirmPendingImportReplace: () -> Unit = {},
    val onDismissPendingImport: () -> Unit = {},
    val onAssignViewshedFromNode: (MeshNode) -> Unit = {},
    val onAssignViewshedRx: (MeshNode) -> Unit = {},
    val onAssignBridgeA: (MeshNode) -> Unit = {},
    val onAssignBridgeB: (MeshNode) -> Unit = {},
    val onAssignLidarFromNode: (MeshNode) -> Unit = {},
    val onToggleNodeConfigLock: (MeshNode, Boolean) -> Unit = { _, _ -> },
    val onToggleNodeFavorite: (MeshNode, Boolean) -> Unit = { _, _ -> },
    val onToggleNodeFavoriteByNum: (Int) -> Unit = {},
    val onUpdateNodeSolarConfig: (MeshNode, SolarHardwareConfig) -> Unit = { _, _ -> },
    val onToggleChUtilHeatmap: () -> Unit = {},
    val onSelectChUtilHeatmapMetric: (ChUtilHeatmapMetric) -> Unit = {},
    val onSelectChUtilHeatmapTimeMode: (ChUtilHeatmapTimeMode) -> Unit = {},
    val onCenterOnNode: (MeshNode) -> Unit = {},
    val onToggleNeighborLinks: () -> Unit = {},
    val onSetMapPinFilterMode: (MapPinFilterMode) -> Unit = {},
    val onToggleTerrainGrid: () -> Unit = {},
    val onUpdateNodeRfConfig: (MeshNode, UnifiedNodeConfigValues) -> Unit = { _, _ -> },
    val onSaveNodeTemplate: (NodeTemplateEntity) -> Unit = {},
    val onDeleteNodeTemplate: (Long) -> Unit = {}
)

data class ViewshedModeActions(
    val onTogglePlacementMode: (PinPlacementMode) -> Unit = {},
    val onDisarmPlacementMode: () -> Unit = {},
    val onPlacePinFromMapTap: (Double, Double) -> Unit = { _, _ -> },
    val onPlacePinFromNodeTap: (MeshNode) -> Unit = {},
    val onMapOrNodeTapped: ((Double, Double, MeshNode?) -> Unit)? = null,
    val onTxDragEnd: (Double, Double) -> Unit = { _, _ -> },
    val onRxDragEnd: (Double, Double) -> Unit = { _, _ -> },
    val onSelectExistingNode: (MeshNode) -> Unit = {},
    val onSelectRxNode: (MeshNode) -> Unit = {},
    val onSwapTxRx: () -> Unit = {},
    val onAntennaHeightChange: (Float) -> Unit = {},
    val onRxAntennaHeightChange: (Float) -> Unit = {},
    val onRadiusKmChange: (Int) -> Unit = {},
    val onFrequencyChange: (String) -> Unit = {},
    val onTxPowerChange: (Float) -> Unit = {},
    val onAntennaGainChange: (Float) -> Unit = {},
    val onSensitivityChange: (Float) -> Unit = {},
    val onRxPowerChange: (Float) -> Unit = {},
    val onRxAntennaGainChange: (Float) -> Unit = {},
    val onRxSensitivityChange: (Float) -> Unit = {},
    val onOpacityChange: (Float) -> Unit = {},
    val onCalculateCoverage: () -> Unit = {},
    val onTogglePinSnapshot: () -> Unit = {},
    val onToggleShowSnapshotOnMap: () -> Unit = {},
    val suggestedLayerName: String = "Viewshed Layer",
    val suggestedLayerTint: Int = us.lemesh.nodedb.data.LAYER_TINT_PALETTE.first(),
    val onSaveLayer: (String, Int, LayerRenderMode) -> Unit = { _, _, _ -> },
    val onToggleSavedLayerEnabled: (String) -> Unit = {},
    val onToggleSavedLayerRenderMode: (String) -> Unit = {},
    val onDeleteSavedLayer: (String) -> Unit = {},
    val onClearCurrentViewshed: () -> Unit = {},
    val onClearAllAndStartFresh: () -> Unit = {},
    val onSendToBridge: () -> Unit = {},
    val onApplyMastFix: (Float, Float) -> Unit = { _, _ -> },
    val onInspectObstructedNode: (MeshNode) -> Unit = {},
    val onDismissError: () -> Unit = {},
    val onToggleTxConfigLock: () -> Unit = {},
    val onToggleRxConfigLock: () -> Unit = {},
    val onToggleTxFollowMe: () -> Unit = {},
    val onToggleRxFollowMe: () -> Unit = {},
    val onToggleRibbonPreview: () -> Unit = {}
)

data class BridgeModeActions(
    val onTogglePlacementMode: (PinPlacementMode) -> Unit = {},
    val onDisarmPlacementMode: () -> Unit = {},
    val onMapTap: (Double, Double) -> Unit = { _, _ -> },
    val onPlacePinFromNodeTap: (MeshNode) -> Unit = {},
    val onMapOrNodeTapped: ((Double, Double, MeshNode?) -> Unit)? = null,
    val onTxDragEnd: (Double, Double) -> Unit = { _, _ -> },
    val onRxDragEnd: (Double, Double) -> Unit = { _, _ -> },
    val onSelectTxNode: (MeshNode) -> Unit = {},
    val onSelectRxNode: (MeshNode) -> Unit = {},
    val onSwapTxRx: () -> Unit = {},
    val onClearOverlay: () -> Unit = {},
    val onResetAll: () -> Unit = {},
    val onTxHeightChange: (Float) -> Unit = {},
    val onRxHeightChange: (Float) -> Unit = {},
    val onRelayHeightChange: (Float) -> Unit = {},
    val onRadiusKmChange: (Int) -> Unit = {},
    val onFrequencyChange: (String) -> Unit = {},
    val onTxPowerChange: (Float) -> Unit = {},
    val onTxAntennaGainChange: (Float) -> Unit = {},
    val onTxSensitivityChange: (Float) -> Unit = {},
    val onRxPowerChange: (Float) -> Unit = {},
    val onRxAntennaGainChange: (Float) -> Unit = {},
    val onRxSensitivityChange: (Float) -> Unit = {},
    val onRelayPowerChange: (Float) -> Unit = {},
    val onRelayAntennaGainChange: (Float) -> Unit = {},
    val onRelaySensitivityChange: (Float) -> Unit = {},
    val onOpacityChange: (Float) -> Unit = {},
    val onCalculateBridge: () -> Unit = {},
    val onSelectCandidate: (Int) -> Unit = {},
    val onSelectDrawerTab: (BridgeDrawerTab) -> Unit = {},
    val onSelectObstruction: (String?) -> Unit = {},
    val onDismissError: () -> Unit = {},
    val onSelectProfileMode: (us.lemesh.nodedb.data.BridgeProfileMode) -> Unit = {},
    val onScrubProfileSample: (us.lemesh.nodedb.data.BridgeProfileSample?) -> Unit = {},
    val onRetryLiveProfile: () -> Unit = {},
    val onToggleTxConfigLock: () -> Unit = {},
    val onToggleRxConfigLock: () -> Unit = {},
    val onToggleFixSelection: (String) -> Unit = {},
    val onApplySingleFix: (String) -> Unit = {},
    val onApplySelectedFixes: () -> Unit = {},
    val onUndoLastFix: () -> Unit = {},
    val onToggleTxFollowMe: () -> Unit = {},
    val onToggleRxFollowMe: () -> Unit = {},
    val onToggleRibbonPreview: () -> Unit = {}
)

data class OfflineMapsActions(
    val onToggleOfflineOnly: (Boolean) -> Unit = {},
    val onDownloadPreset: (OfflineDemPreset) -> Unit = {},
    val onDownloadViewport: (Double, Double, Double, Double) -> Unit = { _, _, _, _ -> },
    val onCancelDownload: () -> Unit = {},
    val onClearCache: () -> Unit = {},
    val onDismissMessages: () -> Unit = {}
)

data class LiveSyncActions(
    val onUpdateConfig: (LiveSyncConfig) -> Unit = {},
    val onConnect: (LiveSyncConfig) -> Unit = {},
    val onDisconnect: () -> Unit = {},
    val onDismissError: () -> Unit = {},
    val onClearLocalDatabase: () -> Unit = {}
)

data class LidarStreetModeActions(
    val onTogglePlacementMode: (PinPlacementMode) -> Unit = {},
    val onDisarmPlacementMode: () -> Unit = {},
    val onMapTap: (Double, Double) -> Unit = { _, _ -> },
    val onPlacePinFromNodeTap: (MeshNode) -> Unit = {},
    val onMapOrNodeTapped: ((Double, Double, MeshNode?) -> Unit)? = null,
    val onTxDragEnd: (Double, Double) -> Unit = { _, _ -> },
    val onSelectTxNode: (MeshNode) -> Unit = {},
    val onTxHeightSliderChange: (Float) -> Unit = {},
    val onTxHeightTextChange: (String) -> Unit = {},
    val onRxHeightSliderChange: (Float) -> Unit = {},
    val onRxHeightTextChange: (String) -> Unit = {},
    val onRadiusSliderChange: (Int) -> Unit = {},
    val onRadiusTextChange: (String) -> Unit = {},
    val onFrequencyChange: (String) -> Unit = {},
    val onTxPowerChange: (Float) -> Unit = {},
    val onAntennaGainChange: (Float) -> Unit = {},
    val onCableLossChange: (Float) -> Unit = {},
    val onOpacityChange: (Float) -> Unit = {},
    val onCalculateViewshed: () -> Unit = {},
    val onImportLocalLidar: () -> Unit = {},
    val onExportGeoTiff: () -> Unit = {},
    val onClearImportedLidar: () -> Unit = {},
    val onClearOverlay: () -> Unit = {},
    val onResetPins: () -> Unit = {},
    val onDismissExportStatus: () -> Unit = {},
    val onDismissError: () -> Unit = {}
)

data class MeshCommsActions(
    val observeMessages: (String) -> Flow<List<MeshMessageEntity>> = { flowOf(emptyList()) },
    val onActiveConversationChange: (String?) -> Unit = {},
    val onClearConversation: (String) -> Unit = {},
    val onSendMessage: suspend (text: String, recipientNodeNum: Long, channelIndex: Int) -> Result<Long> = { _, _, _ -> Result.success(0L) },
    val onRetryMessage: suspend (MeshMessageEntity) -> Result<Long> = { Result.success(0L) }
)

@Composable
fun MeshRfWorkspaceScreen(
    activeMode: WorkspaceMode,
    viewportState: MapViewportState = MapViewportState(),
    meshState: NodeMapUiState = NodeMapUiState(),
    viewshedState: ViewshedUiState = ViewshedUiState(),
    bridgeState: BridgeUiState = BridgeUiState(),
    lidarState: LidarStreetUiState = LidarStreetUiState(),
    viewshedRangePreset: ViewshedRangePreset = ViewshedRangePreset.DEM_10KM,
    onSelectViewshedRangePreset: (ViewshedRangePreset) -> Unit = {},
    onSwitchMode: (WorkspaceMode) -> Unit = {},
    onPinDragStart: (WorkspaceMode) -> Unit = {},
    meshActions: MeshModeActions = MeshModeActions(),
    viewshedActions: ViewshedModeActions = ViewshedModeActions(),
    bridgeActions: BridgeModeActions = BridgeModeActions(),
    lidarActions: LidarStreetModeActions = LidarStreetModeActions(),
    offlineDemState: OfflineDemUiState = OfflineDemUiState(),
    offlineActions: OfflineMapsActions = OfflineMapsActions(),
    liveSyncState: LiveSyncUiState = LiveSyncUiState(),
    liveSyncActions: LiveSyncActions = LiveSyncActions(),
    bleSyncState: BleSyncUiState = BleSyncUiState(),
    bleSyncActions: BleSyncActions = BleSyncActions(),
    notificationConfig: PersistentNotificationConfig = PersistentNotificationConfig(),
    notificationActions: NotificationSettingsActions = NotificationSettingsActions(),
    bleAlertPrefs: BleAlertPreferences = BleAlertPreferences(),
    bleAlertActions: BleAlertSettingsActions = BleAlertSettingsActions(),
    surveyTrailState: SurveyTrailState = SurveyTrailState(),
    packetFirehose: List<LivePacketEvent> = emptyList(),
    firmwareLogs: List<FirmwareLogLine> = emptyList(),
    lastPacketTimestampMs: Long? = null,
    bleLiveNodeLastHeardMs: Map<Int, Long> = emptyMap(),
    firehoseFilterState: FirehoseFilterState = FirehoseFilterState(),
    onUpdateFirehoseFilterState: (FirehoseFilterState) -> Unit = {},
    onClearPacketFirehose: () -> Unit = {},
    onClearFirmwareLogs: () -> Unit = {},
    onSelectFadeMarginPreset: (FadeMarginPreset) -> Unit = {},
    telemetryHistoryRepository: TelemetryHistoryRepository? = null,
    pinnedGpsTrackPoints: List<GpsTrackPointEntity> = emptyList(),
    pinnedTrackNodeNum: Int? = null,
    onTogglePinTrackToMainMap: (Int) -> Unit = {},
    telemetryTimeframe: TelemetryTimeframe = TelemetryTimeframe.D7,
    onSelectTelemetryTimeframe: (TelemetryTimeframe) -> Unit = {},
    nodeTelemetryUiState: NodeTelemetryUiState? = null,
    onSelectTelemetryNodeNum: (Int?) -> Unit = {},
    nodeMultiSampleAverages: Map<Int, NodeMultiSampleAverages> = emptyMap(),
    nodeChUtilAveragesLastHour: Map<Int, NodeMultiSampleAverages> = emptyMap(),
    traceroutes: List<DecodedTraceroute> = emptyList(),
    activeTraceroute: DecodedTraceroute? = null,
    pendingTracerouteTargetNum: Int? = null,
    onSelectTraceroute: (DecodedTraceroute?) -> Unit = {},
    onClearActiveTraceroute: () -> Unit = {},
    onSendTraceroute: (Int) -> Unit = {},
    connectedRadioNodeNum: Long? = null,
    selectedMapStyle: MapBaseStyle = MapBaseStyle.fromBaseLayer(viewportState.baseLayer),
    previousMapStyle: MapBaseStyle = MapBaseStyle.HYBRID,
    onSelectMapStyle: (MapBaseStyle) -> Unit = { meshActions.onSelectBaseLayer(it.toBaseLayer()) },
    onFlipToPreviousMapStyle: () -> Unit = {},
    showZoomButtons: Boolean = true,
    onToggleShowZoomButtons: () -> Unit = {},
    favoriteWatchdogConfig: FavoriteWatchdogConfig = FavoriteWatchdogConfig(),
    favoriteWatchdogActions: FavoriteWatchdogActions = FavoriteWatchdogActions(),
    spiderfiedState: SpiderfiedCluster? = null,
    onTriggerSpiderfy: (GeoPoint, List<MeshNode>, List<SpiderfySpoke>) -> Unit = { _, _, _ -> },
    onUpdateSpiderfySpokes: (List<SpiderfySpoke>) -> Unit = {},
    onClearSpiderfy: () -> Unit = {},
    liveTravelTelemetry: LiveTravelTelemetry = LiveTravelTelemetry(),
    locationTrackingMode: LocationTrackingMode = LocationTrackingMode.AUTO_MOTION,
    onSelectLocationTrackingMode: (LocationTrackingMode) -> Unit = {},
    onClearDriveTestTrail: () -> Unit = {},
    liveFresnelRibbonData: LiveFresnelRibbonData? = null,
    commsChannels: List<MeshChannelConfig> = listOf(MeshChannelConfig.DEFAULT_PRIMARY),
    commsSummaries: List<MeshConversationSummary> = emptyList(),
    commsUnreadBadge: MeshUnreadBadgeState = MeshUnreadBadgeState(),
    commsActions: MeshCommsActions = MeshCommsActions(),
    selectedTechSubTab: TechSubTab? = null,
    onSelectTechSubTab: ((TechSubTab) -> Unit)? = null,
    initialTopCardExpanded: Boolean = false,
    directedNeighborEdges: List<DirectedNeighborEdgeUi> = emptyList(),
    telemetryPollState: TelemetryPollUiState = TelemetryPollUiState(),
    onPollNodeTelemetry: ((Long, TelemetryPollType) -> Unit)? = null,
    onProbeNodeSignalNoiseFloor: ((Long) -> Unit)? = null,
    rangeTestState: RangeTestState = RangeTestState(),
    onStartRangeTest: ((RangeTestConfig, Boolean) -> Boolean)? = null,
    onStopRangeTest: (() -> Unit)? = null,
    localProfileSnapshot: RadioProfileSnapshot = RadioProfileSnapshot(),
    remoteAdminState: RemoteAdminUiState = RemoteAdminUiState(),
    savedRadioProfiles: List<RadioProfileEntity> = emptyList(),
    onOpenRemoteAdmin: ((MeshNode) -> Unit)? = null,
    onUpdateRemoteAdminDraft: (Config.DeviceConfig.Role?, Int?, Int?, Int?, Int?) -> Unit = { _, _, _, _, _ -> },
    onApplyRemoteAdminConfig: ((String?) -> Unit)? = null,
    onRebootRemoteAdminNode: ((String?, Int) -> Unit)? = null,
    onSaveRadioProfile: ((String) -> Unit)? = null,
    onDeleteRadioProfile: ((Long) -> Unit)? = null,
    computeProfileDiff: ((RadioProfileEntity) -> List<ProfileDiffItem>)? = null,
    onCloneRadioProfile: ((RadioProfileEntity, Boolean, (Boolean) -> Unit) -> Unit)? = null,
    onImportChannelUrl: ((DecodedChannelSetUrl, Boolean, (Boolean) -> Unit) -> Unit)? = null,
    onRequestTracerouteProbe: ((MeshNode) -> Unit)? = null,
    onCompareTracerouteInRfBench: ((DecodedTraceroute) -> Unit)? = null,
    loraBenchConfig: LoraBenchConfig? = null,
    onUpdateLoraBenchConfig: ((LoraBenchConfig) -> Unit)? = null,
    measuredOverAirLink: MeasuredOverAirLink? = null,
    onClearMeasuredOverAirLink: (() -> Unit)? = null,
    highContrastCabMode: Boolean = false,
    onToggleHighContrastCabMode: () -> Unit = {},
    autoShowTraceroutePopup: Boolean = true,
    onToggleAutoShowTraceroutePopup: () -> Unit = {},
    vibrateOnTraceroute: Boolean = true,
    onToggleVibrateOnTraceroute: () -> Unit = {},
    fullMapTracerouteNonce: Long = 0L,
    fallbackOriginGps: Pair<Double, Double>? = null,
    outreachContactConfig: OutreachContactConfig = OutreachContactConfig(),
    onUpdateOutreachContactConfig: (OutreachContactConfig) -> Unit = {},
    tracerouteHistoryRecords: List<TracerouteRecordEntity> = emptyList(),
    tracerouteCooldownSec: Int = 0,
    activeTraceroutePopup: TracerouteRecordEntity? = null,
    onDismissTraceroutePopup: () -> Unit = {},
    onViewTracerouteOnFullMap: (TracerouteRecordEntity) -> Unit = {},
    allTelemetrySamplesForSelectedNode: List<TelemetrySampleEntity> = emptyList(),
    onShowHistoricalTracerouteOnMap: (TracerouteRecordEntity) -> Unit = {},
    onDeleteTracerouteRecord: (Long) -> Unit = {},
    onClearAllTracerouteHistory: () -> Unit = {},
    nodeTemplates: List<NodeTemplateEntity> = emptyList(),
    connectedRadioRfProfile: ConnectedRadioRfProfile = ConnectedRadioRfProfile.DEFAULT,
    activeStudySession: ActiveStudySessionState = ActiveStudySessionState(),
    onUpdateStudyTxConfig: (NodeSiteConfigState) -> Unit = {},
    onUpdateStudyRxConfig: (NodeSiteConfigState) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showSavedLayersSheet by remember { mutableStateOf(false) }
    var showFiltersSheet by remember { mutableStateOf(false) }
    var showMapToolsSheet by remember { mutableStateOf(false) }
    var showSaveLayerDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showOfflineMapsDialog by remember { mutableStateOf(false) }
    var showLiveSyncSheet by remember { mutableStateOf(false) }
    var showPacketFirehoseSheet by remember { mutableStateOf(false) }
    var showNodeDirectorySheet by rememberSaveable { mutableStateOf(false) }
    var directorySelectionForTelemetry by rememberSaveable { mutableStateOf(false) }
    var showTracerouteHistorySheet by rememberSaveable { mutableStateOf(false) }
    var showMeshCommsSheet by remember { mutableStateOf(false) }
    var showConfirmRangeTestDialog by remember { mutableStateOf(false) }
    var showRemoteAdminSheet by remember { mutableStateOf(false) }
    var showOutreachSettingsSheet by remember { mutableStateOf(false) }
    var showOutreachExportSheet by remember { mutableStateOf(false) }
    var showBridgeExportSheet by rememberSaveable { mutableStateOf(false) }
    var exportingTracerouteRecord by remember { mutableStateOf<TracerouteRecordEntity?>(null) }
    var editingStudyEndpointRole by rememberSaveable { mutableStateOf<String?>(null) }
    var outreachTargetNode by remember { mutableStateOf<MeshNode?>(null) }
    var remoteAdminInitialTab by remember { mutableIntStateOf(0) }
    var remoteAdminTargetNode by remember { mutableStateOf<MeshNode?>(null) }
    var commsInitialTab by remember { mutableStateOf(CommsThreadTab.CHANNELS) }
    var commsInitialChannelIndex by remember { mutableIntStateOf(0) }
    var commsInitialDmPeerNodeNum by remember { mutableStateOf<Long?>(null) }
    var telemetryStatsNodeNum by rememberSaveable { mutableStateOf<Int?>(null) }
    var localTechSubTab by rememberSaveable { mutableStateOf(TechSubTab.POWER) }
    val effectiveTechSubTab = selectedTechSubTab ?: localTechSubTab
    var techSelectedNodeKey by rememberSaveable { mutableStateOf<String?>(null) }
    var techSandboxConfig by remember { mutableStateOf(SolarHardwareConfig.DEFAULT_SANDBOX) }
    var localTechLoraBenchConfig by remember { mutableStateOf(LoraBenchConfig()) }
    val effectiveLoraBenchConfig = loraBenchConfig ?: localTechLoraBenchConfig
    val handleUpdateLoraBenchConfig: (LoraBenchConfig) -> Unit = { updated ->
        localTechLoraBenchConfig = updated
        onUpdateLoraBenchConfig?.invoke(updated)
    }
    var showAlignmentHud by remember { mutableStateOf(false) }
    var alignmentTarget by remember { mutableStateOf<AlignmentTarget?>(null) }
    var inspectedRfNode by remember { mutableStateOf<MeshNode?>(null) }
    var isNodeInspectorOpen by rememberSaveable { mutableStateOf(false) }
    var inspectorFallbackNode by remember { mutableStateOf<MeshNode?>(null) }
    var isContextMenuExpanded by remember { mutableStateOf(false) }
    var showMapStyleGridPopover by remember { mutableStateOf(false) }
    var showMapLayersPopover by remember { mutableStateOf(false) }
    var drawerDetent by rememberSaveable { mutableStateOf(TacticalDrawerDetent.PEEK) }
    var drawerVisibleHeightDp by remember { mutableStateOf(0.dp) }
    var fitTracerouteRequestId by remember { mutableLongStateOf(0L) }
    var traceroutePathFilter by rememberSaveable { mutableStateOf(TraceroutePathFilter.BOTH) }
    var activeMapView by remember { mutableStateOf<MapView?>(null) }

    LaunchedEffect(
        activeMode,
        meshState.isAddNodeMode,
        meshState.isLosMode,
        meshState.isMeasureMode
    ) {
        if (activeMode == WorkspaceMode.MESH &&
            (meshState.isAddNodeMode || meshState.isLosMode || meshState.isMeasureMode) &&
            drawerDetent == TacticalDrawerDetent.PEEK
        ) {
            drawerDetent = TacticalDrawerDetent.HALF
        }
        if (activeMode == WorkspaceMode.TELEMETRY || activeMode == WorkspaceMode.TECH) {
            drawerVisibleHeightDp = 0.dp
        }
    }
    var liveCanvasZoom by remember { mutableDoubleStateOf(viewportState.cameraZoom ?: 13.0) }
    var liveCanvasBearingDeg by remember { mutableFloatStateOf(viewportState.cameraBearingDeg) }
    var pendingCsvExportText by remember { mutableStateOf<String?>(null) }
    var pendingJsonExportText by remember { mutableStateOf<String?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val localDbClearedMessage = stringResource(R.string.clear_local_db_snackbar)
    val bridgeUndoActionLabel = stringResource(R.string.bridge_undo_action)
    val followMeClearedFormat = stringResource(R.string.follow_me_link_cleared_snackbar)
    val trailClearedMessage = stringResource(R.string.clear_trail_snackbar)
    var cameraFollowMode by rememberSaveable { mutableStateOf(CameraFollowMode.FREE_PAN) }
    var selectedDriveTestPoint by remember { mutableStateOf<SurveyTrailPoint?>(null) }
    var wasRangeTestActive by remember { mutableStateOf(rangeTestState.isActive) }

    LaunchedEffect(rangeTestState.isActive, rangeTestState.lastStopReason) {
        val reason = rangeTestState.lastStopReason
        if (wasRangeTestActive && !rangeTestState.isActive && reason != null) {
            snackbarHostState.showSnackbar(reason.message)
        }
        wasRangeTestActive = rangeTestState.isActive
    }

    LaunchedEffect(surveyTrailState.points.size) {
        if (surveyTrailState.points.isEmpty()) {
            selectedDriveTestPoint = null
        }
    }

    LaunchedEffect(viewshedState.followMePassEventNonce) {
        val summary = viewshedState.followMePassSummary
        if (viewshedState.followMePassEventNonce > 0L && !summary.isNullOrBlank()) {
            snackbarHostState.showSnackbar(
                message = String.format(java.util.Locale.US, followMeClearedFormat, summary),
                duration = SnackbarDuration.Short
            )
        }
    }

    LaunchedEffect(bridgeState.followMePassEventNonce) {
        val summary = bridgeState.followMePassSummary
        if (bridgeState.followMePassEventNonce > 0L && !summary.isNullOrBlank()) {
            snackbarHostState.showSnackbar(
                message = String.format(java.util.Locale.US, followMeClearedFormat, summary),
                duration = SnackbarDuration.Short
            )
        }
    }

    LaunchedEffect(bridgeState.appliedFixEventNonce) {
        val summary = bridgeState.appliedFixSummary
        if (bridgeState.appliedFixEventNonce > 0L && !summary.isNullOrBlank()) {
            val result = snackbarHostState.showSnackbar(
                message = summary,
                actionLabel = bridgeUndoActionLabel,
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                bridgeActions.onUndoLastFix()
            }
        }
    }

    val csvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        val content = pendingCsvExportText
        pendingCsvExportText = null
        if (uri != null && content != null) {
            coroutineScope.launch {
                val res = MapExportEngine.writeBytesToUri(context, uri, content.toByteArray(Charsets.UTF_8))
                snackbarHostState.showSnackbar(
                    if (res.isSuccess) "Telemetry CSV exported" else "Failed to export CSV"
                )
            }
        }
    }

    val jsonExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val content = pendingJsonExportText
        pendingJsonExportText = null
        if (uri != null && content != null) {
            coroutineScope.launch {
                val res = MapExportEngine.writeBytesToUri(context, uri, content.toByteArray(Charsets.UTF_8))
                snackbarHostState.showSnackbar(
                    if (res.isSuccess) "Telemetry JSON exported" else "Failed to export JSON"
                )
            }
        }
    }

    val displayAllNodes = remember(meshState.allNodes, liveTravelTelemetry) {
        LiveTravelTracker.applyLiveTravelToDisplayNodes(meshState.allNodes, liveTravelTelemetry)
    }
    val displayFilteredNodes = remember(meshState.filteredMapNodes, liveTravelTelemetry) {
        LiveTravelTracker.applyLiveTravelToDisplayNodes(meshState.filteredMapNodes, liveTravelTelemetry)
    }
    val plottedGpsNodes = remember(displayFilteredNodes) {
        displayFilteredNodes.filter { it.hasValidGps }.sortedBy { it.displayLongName.lowercase() }
    }
    val allPlottedGpsNodes = remember(displayAllNodes) {
        displayAllNodes.filter { it.hasValidGps }.sortedBy { it.displayLongName.lowercase() }
    }
    val bridgeObstructions = remember(bridgeState.currentResult, bridgeState.selectedCandidateIndex, bridgeState.liveDirectHop) {
        val solved = bridgeState.currentResult
        if (solved != null) {
            RelayBridgeEngine.buildObstructionList(solved, bridgeState.selectedCandidateIndex)
        } else {
            RelayBridgeEngine.buildDirectObstructionList(bridgeState.liveDirectHop)
        }
    }
    val selectedBridgeObstruction = remember(bridgeObstructions, bridgeState.selectedObstructionId) {
        bridgeObstructions.firstOrNull { it.id == bridgeState.selectedObstructionId }
    }
    val activeBridgeCandidateRank = remember(bridgeState.currentResult, bridgeState.selectedCandidateIndex) {
        val result = bridgeState.currentResult ?: return@remember null
        (result.topCandidates.getOrNull(bridgeState.selectedCandidateIndex) ?: result.topCandidates.firstOrNull())?.rank
    }

    val activeFilterCount = (if (!meshState.showMqtt) 1 else 0) +
        (if (!meshState.showRfSightlines) 1 else 0) +
        (if (meshState.favoritesOnly) 1 else 0) +
        meshState.selectedRoles.size +
        (if (meshState.isLosMode) 1 else 0) +
        (if (meshState.isMeasureMode) 1 else 0) +
        (if (meshState.isAddNodeMode) 1 else 0)
    val savedLayersActiveCount = viewshedState.savedLayers.count { it.isEnabled }
    val layersBadgeCount = savedLayersActiveCount + (if (meshState.isAggregateCoverageEnabled) 1 else 0)
    val hasFilteredSubset = meshState.hasDatasetOrCustomNodes && (
        meshState.searchQuery.isNotBlank() ||
            !meshState.showMqtt ||
            meshState.favoritesOnly ||
            meshState.selectedRoles.isNotEmpty()
        )

    val availableAlignmentTargets = remember(
        allPlottedGpsNodes,
        bridgeState.currentResult,
        viewshedState.txLat,
        viewshedState.txLon,
        viewshedState.rxLat,
        viewshedState.rxLon,
        lidarState.txLat,
        lidarState.txLon,
        lidarState.siteLabel,
        lidarState.groundElevationMeters,
        lidarState.txHeightFt
    ) {
        buildList {
            val lTxLat = lidarState.txLat
            val lTxLon = lidarState.txLon
            if (lTxLat != null && lTxLon != null) {
                add(
                    AlignmentTarget(
                        id = "lidar_tx",
                        label = "TX: ${lidarState.siteLabel}",
                        subtitle = "LiDAR TX Site",
                        latitude = lTxLat,
                        longitude = lTxLon,
                        elevationMeters = lidarState.groundElevationMeters
                            ?.plus(lidarState.txHeightFt * us.lemesh.nodedb.data.LidarViewshedEngine.FEET_TO_METERS)
                    )
                )
            }
            bridgeState.currentResult?.topCandidates?.forEach { cand ->
                add(
                    AlignmentTarget(
                        id = "relay_${cand.rank}",
                        label = "Relay #${cand.rank}",
                        subtitle = String.format(java.util.Locale.US, "%.0fm ASL • %+.1f dB", cand.groundElevationMeters, cand.worstLinkMarginDb),
                        latitude = cand.latitude,
                        longitude = cand.longitude,
                        elevationMeters = cand.groundElevationMeters + bridgeState.relayAntennaHeightMeters
                    )
                )
            }
            val vRxLat = viewshedState.rxLat
            val vRxLon = viewshedState.rxLon
            if (vRxLat != null && vRxLon != null) {
                add(
                    AlignmentTarget(
                        id = "viewshed_rx",
                        label = "RX: ${viewshedState.rxLabel}",
                        subtitle = "Viewshed RX Probe",
                        latitude = vRxLat,
                        longitude = vRxLon,
                        elevationMeters = viewshedState.rxGroundElevationMeters?.plus(viewshedState.rxAntennaHeightMeters)
                    )
                )
            }
            val vTxLat = viewshedState.txLat
            val vTxLon = viewshedState.txLon
            if (vTxLat != null && vTxLon != null) {
                add(
                    AlignmentTarget(
                        id = "viewshed_tx",
                        label = "TX: ${viewshedState.siteLabel}",
                        subtitle = "Viewshed TX Site",
                        latitude = vTxLat,
                        longitude = vTxLon,
                        elevationMeters = viewshedState.groundElevationMeters?.plus(viewshedState.antennaHeightMeters)
                    )
                )
            }
            allPlottedGpsNodes.filter { !it.isSelf && it.hasValidGps }.take(24).forEach { node ->
                add(
                    AlignmentTarget(
                        id = "node_${node.stableKey}",
                        label = node.displayShortName,
                        subtitle = node.displayLongName,
                        latitude = node.latitude!!,
                        longitude = node.longitude!!,
                        elevationMeters = node.altitude?.toDouble()
                    )
                )
            }
        }
    }

    val openAlignForNode: (MeshNode) -> Unit = { node ->
        if (node.hasValidGps) {
            meshActions.onSelectNode(null)
            inspectedRfNode = null
            alignmentTarget = AlignmentTarget(
                id = "node_${node.stableKey}",
                label = node.displayShortName,
                subtitle = node.displayLongName,
                latitude = node.latitude!!,
                longitude = node.longitude!!,
                elevationMeters = node.altitude?.toDouble()
            )
            showAlignmentHud = true
        }
    }

    val openAlignForCandidate: (RelayCandidate) -> Unit = { cand ->
        alignmentTarget = AlignmentTarget(
            id = "relay_${cand.rank}",
            label = "Relay #${cand.rank}",
            subtitle = String.format(java.util.Locale.US, "%.0fm ASL • %+.1f dB", cand.groundElevationMeters, cand.worstLinkMarginDb),
            latitude = cand.latitude,
            longitude = cand.longitude,
            elevationMeters = cand.groundElevationMeters + bridgeState.relayAntennaHeightMeters
        )
        showAlignmentHud = true
    }

    val openInspectorForNode: (MeshNode) -> Unit = { node ->
        inspectorFallbackNode = node
        meshActions.onSelectNode(node)
        isNodeInspectorOpen = true
    }

    val dismissNodeInspector: () -> Unit = {
        isNodeInspectorOpen = false
        inspectorFallbackNode = null
        meshActions.onSelectNode(null)
    }

    val effectiveFallbackOriginGps = remember(fallbackOriginGps, liveTravelTelemetry) {
        fallbackOriginGps?.takeIf { (lat, lon) -> MeshGeoUtils.isValidGps(lat, lon) }
            ?: liveTravelTelemetry
                .takeIf { it.hasValidPosition && MeshGeoUtils.isValidGps(it.latitude, it.longitude) }
                ?.let { it.latitude!! to it.longitude!! }
    }

    val collapseAllForFullMapTrace: () -> Unit = {
        isNodeInspectorOpen = false
        inspectedRfNode = null
        inspectorFallbackNode = null
        meshActions.onSelectNode(null)
        meshActions.onCloseDirectLinksSheet()
        meshActions.onCloseNoGpsSheet()
        meshActions.onDismissNodeEditor()
        showNodeDirectorySheet = false
        directorySelectionForTelemetry = false
        showMeshCommsSheet = false
        showTracerouteHistorySheet = false
        isContextMenuExpanded = false
        showLiveSyncSheet = false
        showPacketFirehoseSheet = false
        showRemoteAdminSheet = false
        showExportDialog = false
        showOutreachExportSheet = false
        showOutreachSettingsSheet = false
        showOfflineMapsDialog = false
        showBridgeExportSheet = false
        showMapToolsSheet = false
        showFiltersSheet = false
        showSavedLayersSheet = false
        showSaveLayerDialog = false
        showConfirmRangeTestDialog = false
        showAlignmentHud = false
        showMapStyleGridPopover = false
        showMapLayersPopover = false
        editingStudyEndpointRole = null
        exportingTracerouteRecord = null
        drawerDetent = TacticalDrawerDetent.PEEK
    }

    LaunchedEffect(fullMapTracerouteNonce) {
        if (fullMapTracerouteNonce > 0L) {
            collapseAllForFullMapTrace()
            fitTracerouteRequestId++
        }
    }

    val openRemoteAdminSheetForNode: (MeshNode?) -> Unit = { node ->
        remoteAdminTargetNode = node
        if (node != null) {
            onOpenRemoteAdmin?.invoke(node)
            remoteAdminInitialTab = 0
        } else {
            remoteAdminInitialTab = 1
        }
        showRemoteAdminSheet = true
    }

    val selectedContextNode: MeshNode? = remember(
        meshState.selectedNode,
        inspectedRfNode,
        meshState.measureAnchorB,
        meshState.measureAnchorA,
        meshState.losPointB,
        meshState.losPointA,
        activeMode,
        viewshedRangePreset,
        viewshedState.rxNode,
        viewshedState.sourceNode,
        bridgeState.rxNode,
        bridgeState.txNode,
        lidarState.sourceNode
    ) {
        meshState.selectedNode
            ?: inspectedRfNode
            ?: meshState.measureAnchorB
            ?: meshState.losPointB?.node
            ?: meshState.measureAnchorA
            ?: meshState.losPointA?.node
            ?: when (activeMode) {
                WorkspaceMode.VIEWSHED -> if (viewshedRangePreset.isLidar) {
                    lidarState.sourceNode
                } else {
                    viewshedState.rxNode ?: viewshedState.sourceNode
                }
                WorkspaceMode.BRIDGE -> bridgeState.rxNode ?: bridgeState.txNode
                WorkspaceMode.MESH, WorkspaceMode.TELEMETRY, WorkspaceMode.TECH -> null
            }
    }

    val hasActiveLink = (meshState.measureAnchorA != null && meshState.measureAnchorB != null) ||
        (meshState.losPointA != null && meshState.losPointB != null) ||
        (activeMode == WorkspaceMode.VIEWSHED && !viewshedRangePreset.isLidar &&
            ((viewshedState.sourceNode != null && viewshedState.rxNode != null) || viewshedState.rxLinkResult != null)) ||
        (activeMode == WorkspaceMode.BRIDGE &&
            ((bridgeState.txNode != null && bridgeState.rxNode != null) ||
                (bridgeState.liveDirectHop != null && (bridgeState.hasUserPositionedTx || bridgeState.hasUserPositionedRx))))

    val hasSelectedContext = selectedContextNode != null || hasActiveLink

    val isSelectedLinkMarginalOrFailed = remember(
        hasSelectedContext,
        meshState.losResult,
        meshState.losObservedDiagnostic,
        meshState.sightlineFresnelResults,
        meshState.sightlineDiagnostics,
        selectedContextNode,
        viewshedState.rxLinkResult,
        bridgeState.liveDirectHop,
        activeMode
    ) {
        if (!hasSelectedContext) {
            false
        } else {
            val losMarginal = meshState.losResult?.let { los ->
                los.status != LosStatus.CLEAR_LOS ||
                    los.viabilityTier != RfViabilityTier.VIABLE_CLEAR ||
                    los.linkMarginDb < 6.0
            } == true
            val losDiagBad = meshState.losObservedDiagnostic?.let {
                it.tier != LinkDiagnosticTier.NOMINAL
            } == true
            val nodeKey = selectedContextNode?.stableKey
            val sightlineMarginal = nodeKey != null && meshState.sightlineFresnelResults[nodeKey]?.let { res ->
                res.status != LosStatus.CLEAR_LOS ||
                    res.viabilityTier != RfViabilityTier.VIABLE_CLEAR ||
                    res.linkMarginDb < 6.0
            } == true
            val sightlineDiagBad = nodeKey != null && meshState.sightlineDiagnostics[nodeKey]?.let { diag ->
                diag.tier != LinkDiagnosticTier.NOMINAL
            } == true
            val telemetryWeak = selectedContextNode?.let { node ->
                (node.snr != null && node.snr < 0.0) || (node.rssi != null && node.rssi <= -105)
            } == true
            val viewshedRxMarginal = (activeMode == WorkspaceMode.VIEWSHED || viewshedState.rxLinkResult != null) &&
                viewshedState.rxLinkResult?.hop?.let { hop ->
                    hop.status != ViewshedPointStatus.CLEAR ||
                        !hop.isBidirectionalViable ||
                        hop.linkMarginDb < 6.0
                } == true
            val bridgeDirectMarginal = (activeMode == WorkspaceMode.BRIDGE || bridgeState.liveDirectHop != null) &&
                bridgeState.liveDirectHop?.let { hop ->
                    hop.status != ViewshedPointStatus.CLEAR ||
                        !hop.isBidirectionalViable ||
                        hop.linkMarginDb < 6.0
                } == true
            losMarginal || losDiagBad || sightlineMarginal || sightlineDiagBad ||
                telemetryWeak || viewshedRxMarginal || bridgeDirectMarginal
        }
    }

    val canHandleCustomBack = isContextMenuExpanded ||
        showMapStyleGridPopover ||
        showMapLayersPopover ||
        selectedDriveTestPoint != null ||
        isNodeInspectorOpen ||
        showAlignmentHud ||
        meshState.editingDraft != null ||
        (activeMode == WorkspaceMode.MESH && (
            spiderfiedState != null ||
                meshState.selectedNode != null ||
                meshState.isAddNodeMode ||
                meshState.isLosMode ||
                meshState.isMeasureMode
            )) ||
        activeMode != WorkspaceMode.MESH

    BackHandler(enabled = canHandleCustomBack) {
        when {
            isContextMenuExpanded -> isContextMenuExpanded = false
            showMapStyleGridPopover -> showMapStyleGridPopover = false
            showMapLayersPopover -> showMapLayersPopover = false
            selectedDriveTestPoint != null -> selectedDriveTestPoint = null
            isNodeInspectorOpen -> dismissNodeInspector()
            showAlignmentHud -> showAlignmentHud = false
            meshState.editingDraft != null -> meshActions.onDismissNodeEditor()
            activeMode == WorkspaceMode.MESH && spiderfiedState != null -> onClearSpiderfy()
            activeMode == WorkspaceMode.MESH && meshState.selectedNode != null -> meshActions.onSelectNode(null)
            activeMode == WorkspaceMode.MESH && meshState.isAddNodeMode -> meshActions.onToggleAddNodeMode()
            activeMode == WorkspaceMode.MESH && meshState.isLosMode -> meshActions.onToggleLosMode()
            activeMode == WorkspaceMode.MESH && meshState.isMeasureMode -> meshActions.onToggleMeasureMode()
            activeMode != WorkspaceMode.MESH -> onSwitchMode(WorkspaceMode.MESH)
        }
    }

    val persistentMapCanvas = remember {
        movableContentOf<PersistentMapCanvasProps> { props ->
            val mode = props.mode
            val continuity = props.continuity
            val rangePreset = props.viewshedRangePreset
            val mState = props.meshState
            val vState = props.viewshedState
            val bState = props.bridgeState
            val lState = props.lidarState
            val vpState = props.viewportState
            val curMeshActions = props.meshActions
            val curViewshedActions = props.viewshedActions
            val curBridgeActions = props.bridgeActions
            val curLidarActions = props.lidarActions
            val nodesForCanvas = if (mode == WorkspaceMode.MESH) {
                LiveTravelTracker.applyLiveTravelToDisplayNodes(mState.filteredMapNodes, props.liveTravelTelemetry)
            } else {
                props.allPlottedGpsNodes
            }
            val activePlacementMode = when (mode) {
                WorkspaceMode.MESH -> vState.placementMode
                WorkspaceMode.VIEWSHED -> if (rangePreset.isLidar) lState.placementMode else vState.placementMode
                WorkspaceMode.BRIDGE -> bState.placementMode
                WorkspaceMode.TELEMETRY, WorkspaceMode.TECH -> PinPlacementMode.NONE
            }
            val isRfPlacementArmed = activePlacementMode != PinPlacementMode.NONE
            val unifiedMapOrNodeTapped: (Double, Double, MeshNode?) -> Unit = { lat, lon, tappedNode ->
                val gpsNode = tappedNode?.takeIf { it.hasValidGps }
                if (isRfPlacementArmed) {
                    when (mode) {
                        WorkspaceMode.MESH -> {
                            val handler = curViewshedActions.onMapOrNodeTapped
                            if (handler != null) {
                                handler(lat, lon, gpsNode)
                            } else if (gpsNode != null) {
                                curViewshedActions.onPlacePinFromNodeTap(gpsNode)
                            } else {
                                curViewshedActions.onPlacePinFromMapTap(lat, lon)
                            }
                        }
                        WorkspaceMode.VIEWSHED -> {
                            if (rangePreset.isLidar) {
                                val handler = curLidarActions.onMapOrNodeTapped
                                if (handler != null) {
                                    handler(lat, lon, gpsNode)
                                } else if (gpsNode != null) {
                                    curLidarActions.onPlacePinFromNodeTap(gpsNode)
                                } else {
                                    curLidarActions.onMapTap(lat, lon)
                                }
                            } else {
                                val handler = curViewshedActions.onMapOrNodeTapped
                                if (handler != null) {
                                    handler(lat, lon, gpsNode)
                                } else if (gpsNode != null) {
                                    curViewshedActions.onPlacePinFromNodeTap(gpsNode)
                                } else {
                                    curViewshedActions.onPlacePinFromMapTap(lat, lon)
                                }
                            }
                        }
                        WorkspaceMode.BRIDGE -> {
                            val handler = curBridgeActions.onMapOrNodeTapped
                            if (handler != null) {
                                handler(lat, lon, gpsNode)
                            } else if (gpsNode != null) {
                                curBridgeActions.onPlacePinFromNodeTap(gpsNode)
                            } else {
                                curBridgeActions.onMapTap(lat, lon)
                            }
                        }
                        WorkspaceMode.TELEMETRY, WorkspaceMode.TECH -> Unit
                    }
                } else {
                    if (gpsNode != null) {
                        if (mode == WorkspaceMode.MESH) {
                            if (!mState.isLosMode && !mState.isMeasureMode) {
                                inspectorFallbackNode = gpsNode
                                isNodeInspectorOpen = true
                            }
                            curMeshActions.onMapNodeClick(gpsNode)
                        } else {
                            inspectedRfNode = gpsNode
                        }
                    } else if (mode == WorkspaceMode.MESH) {
                        curMeshActions.onMapCoordinateTap(lat, lon)
                    }
                }
            }
            MeshRfMapCanvas(
                mode = mode,
                baseLayer = vpState.baseLayer,
                overlayContinuityMode = continuity,
                viewshedRangePreset = rangePreset,
                nodes = nodesForCanvas,
                selfNode = mState.selfNode,
                showRfSightlines = mState.showRfSightlines,
                isMeasureMode = mState.isMeasureMode,
                measureAnchorA = mState.measureAnchorA,
                measureAnchorB = mState.measureAnchorB,
                isLosMode = mState.isLosMode,
                isAddNodeMode = mState.isAddNodeMode,
                losPointA = mState.losPointA,
                losPointB = mState.losPointB,
                losResult = mState.losResult,
                sightlineFresnelResults = mState.sightlineFresnelResults,
                sightlineDiagnostics = mState.sightlineDiagnostics,
                aggregateCoverageResult = mState.aggregateCoverageResult,
                isAggregateCoverageEnabled = mState.isAggregateCoverageEnabled,
                isChUtilHeatmapEnabled = mState.isChUtilHeatmapEnabled,
                chUtilHeatmapMetric = mState.chUtilHeatmapMetric,
                chUtilHeatmapTimeMode = mState.chUtilHeatmapTimeMode,
                chUtilPeak1hByNodeNum = mState.chUtilPeak1hByNodeNum,
                savedViewshedLayers = vState.savedLayers,
                overlayOpacity = when (mode) {
                    WorkspaceMode.MESH, WorkspaceMode.TELEMETRY, WorkspaceMode.TECH -> vState.overlayOpacity
                    WorkspaceMode.VIEWSHED -> if (rangePreset.isLidar) lState.overlayOpacity else vState.overlayOpacity
                    WorkspaceMode.BRIDGE -> bState.overlayOpacity
                },
                viewshedTxLat = vState.txLat,
                viewshedTxLon = vState.txLon,
                viewshedRxLat = vState.rxLat,
                viewshedRxLon = vState.rxLon,
                viewshedRadiusKm = vState.radiusKm,
                viewshedResult = vState.currentResult,
                viewshedRxLinkResult = vState.rxLinkResult,
                viewshedPinnedSnapshot = vState.pinnedSnapshot,
                viewshedShowSnapshotOnMap = vState.showSnapshotOnMap,
                bridgeTxLat = bState.txLat,
                bridgeTxLon = bState.txLon,
                bridgeRxLat = bState.rxLat,
                bridgeRxLon = bState.rxLon,
                bridgeRadiusKm = bState.radiusKm,
                bridgeResult = bState.currentResult,
                bridgeSelectedCandidateIndex = bState.selectedCandidateIndex,
                bridgePreviewCandidateIndex = bState.previewCandidateIndex,
                bridgeObstructions = props.bridgeObstructions,
                bridgeSelectedObstructionId = bState.selectedObstructionId,
                bridgeObstructionFocusNonce = bState.obstructionFocusNonce,
                bridgeLiveDirectHop = bState.liveDirectHop,
                bridgeScrubbedProfileSample = bState.scrubbedProfileSample,
                isTxLocked = when (mode) {
                    WorkspaceMode.VIEWSHED -> if (rangePreset.isLidar) false else vState.txConfigLocked
                    WorkspaceMode.BRIDGE -> bState.txConfigLocked
                    WorkspaceMode.MESH, WorkspaceMode.TELEMETRY, WorkspaceMode.TECH -> false
                },
                isRxLocked = when (mode) {
                    WorkspaceMode.VIEWSHED -> if (rangePreset.isLidar) false else vState.rxConfigLocked
                    WorkspaceMode.BRIDGE -> bState.rxConfigLocked
                    WorkspaceMode.MESH, WorkspaceMode.TELEMETRY, WorkspaceMode.TECH -> false
                },
                lidarTxLat = lState.txLat,
                lidarTxLon = lState.txLon,
                lidarRadiusMeters = lState.radiusMeters,
                lidarResult = lState.currentResult,
                surveyTrailPoints = props.surveyTrailPoints,
                pinnedGpsTrackPoints = props.pinnedGpsTrackPoints,
                activeTraceroute = props.activeTraceroute,
                traceroutePathFilter = props.traceroutePathFilter,
                fitTracerouteRequestId = props.fitTracerouteRequestId,
                allNodesForTraceroute = mState.allNodes,
                connectedRadioNodeNum = props.connectedRadioNodeNum,
                fallbackOriginGps = props.fallbackOriginGps,
                isNeighborLinksEnabled = mState.isNeighborLinksEnabled,
                directedNeighborEdges = props.directedNeighborEdges,
                isTerrainGridEnabled = mState.isTerrainGridEnabled,
                spiderfiedCluster = props.spiderfiedCluster,
                isRfPlacementArmed = isRfPlacementArmed,
                fitBoundsRequestId = vpState.fitBoundsRequestId,
                centerFocusRequestId = vpState.centerFocusRequestId,
                centerFocusLat = vpState.centerFocusLat,
                centerFocusLon = vpState.centerFocusLon,
                centerFocusMinZoom = vpState.centerFocusMinZoom,
                startupTargetLat = vpState.startupTargetLat,
                startupTargetLon = vpState.startupTargetLon,
                hasStartedStartupZoom = vpState.hasStartedStartupZoom,
                savedCameraLat = vpState.cameraLat,
                savedCameraLon = vpState.cameraLon,
                savedCameraZoom = vpState.cameraZoom,
                savedCameraBearingDeg = vpState.cameraBearingDeg,
                onMeshNodeClick = { node ->
                    if (isRfPlacementArmed && node.hasValidGps) {
                        unifiedMapOrNodeTapped(node.latitude!!, node.longitude!!, node)
                    } else {
                        if (!mState.isLosMode && !mState.isMeasureMode) {
                            inspectorFallbackNode = node
                            isNodeInspectorOpen = true
                        }
                        curMeshActions.onMapNodeClick(node)
                    }
                },
                onSightlineClick = { node ->
                    if (isRfPlacementArmed && node.hasValidGps) {
                        unifiedMapOrNodeTapped(node.latitude!!, node.longitude!!, node)
                    } else {
                        if (!mState.isLosMode && !mState.isMeasureMode) {
                            inspectorFallbackNode = node
                            isNodeInspectorOpen = true
                        }
                        curMeshActions.onSightlineClick(node)
                    }
                },
                onRfNodeTap = { node ->
                    if (isRfPlacementArmed && node.hasValidGps) {
                        unifiedMapOrNodeTapped(node.latitude!!, node.longitude!!, node)
                    } else {
                        inspectedRfNode = node
                    }
                },
                onTriggerSpiderfy = props.onTriggerSpiderfy,
                onUpdateSpiderfySpokes = props.onUpdateSpiderfySpokes,
                onDismissSpiderfy = props.onClearSpiderfy,
                onMapCoordinateTap = { lat, lon ->
                    if (isRfPlacementArmed) {
                        unifiedMapOrNodeTapped(lat, lon, null)
                    } else if (mode == WorkspaceMode.MESH) {
                        curMeshActions.onMapCoordinateTap(lat, lon)
                    }
                },
                onMapOrNodeTapped = unifiedMapOrNodeTapped,
                onPinDragStart = props.onPinDragStart,
                onTxDragEnd = { lat, lon ->
                    when (mode) {
                        WorkspaceMode.VIEWSHED -> if (rangePreset.isLidar) {
                            curLidarActions.onTxDragEnd(lat, lon)
                        } else {
                            curViewshedActions.onTxDragEnd(lat, lon)
                        }
                        WorkspaceMode.BRIDGE -> curBridgeActions.onTxDragEnd(lat, lon)
                        WorkspaceMode.MESH, WorkspaceMode.TELEMETRY, WorkspaceMode.TECH -> Unit
                    }
                },
                onRxDragEnd = { lat, lon ->
                    when (mode) {
                        WorkspaceMode.VIEWSHED -> if (!rangePreset.isLidar) {
                            curViewshedActions.onRxDragEnd(lat, lon)
                        }
                        WorkspaceMode.BRIDGE -> curBridgeActions.onRxDragEnd(lat, lon)
                        WorkspaceMode.MESH, WorkspaceMode.TELEMETRY, WorkspaceMode.TECH -> Unit
                    }
                },
                onEndpointPinTap = { endpoint ->
                    if (isRfPlacementArmed) {
                        val targetTriple: Triple<Double, Double, MeshNode?>? = when (mode) {
                            WorkspaceMode.MESH -> when (endpoint) {
                                RfPinEndpoint.TX -> vState.txLat?.let { lat ->
                                    vState.txLon?.let { lon -> Triple(lat, lon, vState.sourceNode) }
                                }
                                RfPinEndpoint.RX -> vState.rxLat?.let { lat ->
                                    vState.rxLon?.let { lon -> Triple(lat, lon, vState.rxNode) }
                                }
                            }
                            WorkspaceMode.VIEWSHED -> if (rangePreset.isLidar) {
                                lState.txLat?.let { lat ->
                                    lState.txLon?.let { lon -> Triple(lat, lon, lState.sourceNode) }
                                }
                            } else {
                                when (endpoint) {
                                    RfPinEndpoint.TX -> vState.txLat?.let { lat ->
                                        vState.txLon?.let { lon -> Triple(lat, lon, vState.sourceNode) }
                                    }
                                    RfPinEndpoint.RX -> vState.rxLat?.let { lat ->
                                        vState.rxLon?.let { lon -> Triple(lat, lon, vState.rxNode) }
                                    }
                                }
                            }
                            WorkspaceMode.BRIDGE -> when (endpoint) {
                                RfPinEndpoint.TX -> bState.txLat?.let { lat ->
                                    bState.txLon?.let { lon -> Triple(lat, lon, bState.txNode) }
                                }
                                RfPinEndpoint.RX -> bState.rxLat?.let { lat ->
                                    bState.rxLon?.let { lon -> Triple(lat, lon, bState.rxNode) }
                                }
                            }
                            WorkspaceMode.TELEMETRY, WorkspaceMode.TECH -> null
                        }
                        if (targetTriple != null) {
                            unifiedMapOrNodeTapped(targetTriple.first, targetTriple.second, targetTriple.third)
                        }
                    }
                },
                onCandidatePinTap = curBridgeActions.onSelectCandidate,
                onObstructionPinTap = { obsId ->
                    curBridgeActions.onSelectObstruction(obsId)
                    curBridgeActions.onSelectDrawerTab(BridgeDrawerTab.OBSTRUCTIONS)
                    drawerDetent = TacticalDrawerDetent.FULL
                },
                onStartupZoomStarted = curMeshActions.onStartupZoomStarted,
                onSaveCameraState = curMeshActions.onSaveCameraState,
                onLiveCameraMetricsChange = props.onLiveCameraMetricsChange,
                onMapViewReady = { activeMapView = it },
                liveTravelTelemetry = props.liveTravelTelemetry,
                cameraFollowMode = props.cameraFollowMode,
                onUserPanGesture = props.onUserPanGesture,
                onDriveTestSegmentTap = props.onDriveTestSegmentTap,
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(0f)
            )
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(HorizonColors.Canvas)
    ) {
        val isWideScreen = maxWidth >= 600.dp
        val adaptiveWideRailWidth = (maxWidth * 0.42f).coerceIn(320.dp, 360.dp)
        val rootMaxHeight = maxHeight

        val hasMeshActiveBanners = activeMode == WorkspaceMode.MESH && (
            rangeTestState.isActive ||
                (spiderfiedState?.nodes?.isNotEmpty() == true) ||
                liveFresnelRibbonData != null ||
                surveyTrailState.isRecording
            )

        val renderActiveTracerouteExport: () -> Unit = {
            activeTraceroute?.let { trace ->
                val matching = tracerouteHistoryRecords.firstOrNull {
                    it.packetId == trace.packetId &&
                        it.timestampMs == trace.timestampMs
                }
                if (matching != null) {
                    exportingTracerouteRecord = matching
                } else {
                    val targetNum = trace.responderNodeNum
                    val uTarget = us.lemesh.nodedb.data.MeshtasticBleParser.unsignedNodeNum(targetNum)
                    val hexTarget = us.lemesh.nodedb.data.MeshtasticBleParser.formatNodeId(uTarget)
                    val matchedNode = displayAllNodes.firstOrNull {
                        (uTarget > 0L && it.num == uTarget) || it.id.equals(hexTarget, ignoreCase = true)
                    }
                    exportingTracerouteRecord = TracerouteRecordEntity.fromDecodedTraceroute(
                        trace = trace,
                        targetNodeName = matchedNode?.displayLongName ?: "",
                        targetShortName = matchedNode?.displayShortName ?: ""
                    )
                }
            }
        }

        val renderWorkspaceTopOverlay: @Composable (Boolean, Boolean, Modifier) -> Unit = { renderHeader, renderFloating, overlayModifier ->
            WorkspaceTopFloatingOverlay(
                activeMode = activeMode,
                meshState = meshState,
                viewshedState = viewshedState,
                bridgeState = bridgeState,
                lidarState = lidarState,
                viewshedRangePreset = viewshedRangePreset,
                onSelectViewshedRangePreset = onSelectViewshedRangePreset,
                activeFilterCount = activeFilterCount,
                layersBadgeCount = layersBadgeCount,
                hasFilteredSubset = hasFilteredSubset,
                selectedBridgeObstruction = selectedBridgeObstruction,
                activeBridgeCandidateRank = activeBridgeCandidateRank,
                onSearchQueryChange = meshActions.onSearchQueryChange,
                onOpenFilters = { showFiltersSheet = true },
                onOpenLayers = { showSavedLayersSheet = true },
                onLoadJsonClick = meshActions.onLoadJsonClick,
                onToggleAddNodeMode = meshActions.onToggleAddNodeMode,
                onResetAllFilters = meshActions.onResetAllFilters,
                onCancelAggregateCompute = meshActions.onCancelAggregateCoverageCompute,
                onDismissMeshError = meshActions.onDismissError,
                onDismissAggregateError = meshActions.onDismissAggregateCoverageError,
                onToggleViewshedPlacementMode = viewshedActions.onTogglePlacementMode,
                onDisarmViewshedPlacementMode = viewshedActions.onDisarmPlacementMode,
                onSwapViewshedTxRx = viewshedActions.onSwapTxRx,
                onClearViewshedPins = viewshedActions.onClearAllAndStartFresh,
                onDismissViewshedError = viewshedActions.onDismissError,
                onToggleBridgePlacementMode = bridgeActions.onTogglePlacementMode,
                onDisarmBridgePlacementMode = bridgeActions.onDisarmPlacementMode,
                onSwapBridgeTxRx = bridgeActions.onSwapTxRx,
                onClearBridgePins = bridgeActions.onResetAll,
                onDismissBridgeError = bridgeActions.onDismissError,
                onDismissBridgeObstructionCallout = { bridgeActions.onSelectObstruction(null) },
                onToggleLidarPlacementMode = lidarActions.onTogglePlacementMode,
                onDisarmLidarPlacementMode = lidarActions.onDisarmPlacementMode,
                onClearLidarPins = lidarActions.onResetPins,
                onDismissLidarError = lidarActions.onDismissError,
                offlineDemState = offlineDemState,
                onOpenOfflineMaps = { showOfflineMapsDialog = true },
                liveSyncStatus = liveSyncState.status,
                liveSyncTransport = liveSyncState.config.transport,
                bleSyncState = bleSyncState,
                onOpenLiveSync = { showLiveSyncSheet = true },
                onRetryBleNow = bleSyncActions.onRetryNow,
                totalNodeCount = meshState.totalCount,
                isContextMenuExpanded = isContextMenuExpanded,
                hasSelectedContext = hasSelectedContext,
                onToggleContextMenu = { isContextMenuExpanded = !isContextMenuExpanded },
                commsUnreadBadge = commsUnreadBadge,
                onOpenComms = {
                    commsInitialTab = if (commsUnreadBadge.hasUnreadDm) CommsThreadTab.DIRECT else CommsThreadTab.CHANNELS
                    commsInitialChannelIndex = 0
                    commsInitialDmPeerNodeNum = commsSummaries.firstOrNull { it.isDm && it.unreadCount > 0 }?.peerNodeNum
                    showMeshCommsSheet = true
                },
                onOpenNodeDirectory = {
                    directorySelectionForTelemetry = false
                    showNodeDirectorySheet = true
                },
                activeStudySession = activeStudySession,
                onEditStudyTx = { editingStudyEndpointRole = "TX" },
                onEditStudyRx = { editingStudyEndpointRole = "RX" },
                contextMenuContent = {
                    ContextMenuPopupCard(
                        totalNodeCount = meshState.totalCount,
                        hasSelectedContext = hasSelectedContext,
                        selectedNodeLabel = selectedContextNode?.displayShortName,
                        isSelectedLinkMarginalOrFailed = isSelectedLinkMarginalOrFailed,
                        highContrastCabMode = highContrastCabMode,
                        onToggleHighContrastCabMode = onToggleHighContrastCabMode,
                        autoShowTraceroutePopup = autoShowTraceroutePopup,
                        onToggleAutoShowTraceroutePopup = onToggleAutoShowTraceroutePopup,
                        vibrateOnTraceroute = vibrateOnTraceroute,
                        onToggleVibrateOnTraceroute = onToggleVibrateOnTraceroute,
                        tracerouteHistoryCount = tracerouteHistoryRecords.size,
                        packetFirehoseCount = packetFirehose.size,
                        onOpenTracerouteHistory = {
                            isContextMenuExpanded = false
                            showTracerouteHistorySheet = true
                        },
                        onOpenPacketFirehose = {
                            isContextMenuExpanded = false
                            showPacketFirehoseSheet = true
                        },
                        onOpenRadioProfilesQr = {
                            isContextMenuExpanded = false
                            openRemoteAdminSheetForNode(null)
                        },
                        onInspectSelected = {
                            isContextMenuExpanded = false
                            val target = selectedContextNode
                            if (target != null) {
                                openInspectorForNode(target)
                            } else if (activeMode == WorkspaceMode.BRIDGE || activeMode == WorkspaceMode.VIEWSHED) {
                                drawerDetent = TacticalDrawerDetent.HALF
                            } else if (meshState.isLosMode && !meshState.isLosDrawerExpanded) {
                                meshActions.onToggleLosDrawerExpanded()
                            }
                        },
                        onRunViewshed = {
                            isContextMenuExpanded = false
                            val target = selectedContextNode
                            if (target != null && target.hasValidGps) {
                                if (viewshedRangePreset.isLidar) {
                                    meshActions.onAssignLidarFromNode(target)
                                } else {
                                    meshActions.onAssignViewshedFromNode(target)
                                }
                                onSwitchMode(WorkspaceMode.VIEWSHED)
                            } else {
                                onSwitchMode(WorkspaceMode.VIEWSHED)
                                if (viewshedRangePreset.isLidar) {
                                    lidarActions.onCalculateViewshed()
                                } else {
                                    viewshedActions.onCalculateCoverage()
                                }
                            }
                        },
                        onOpenFieldCheckHud = {
                            isContextMenuExpanded = false
                            val target = selectedContextNode
                            if (target != null && target.hasValidGps) {
                                openAlignForNode(target)
                            } else {
                                if (alignmentTarget == null) {
                                    alignmentTarget = availableAlignmentTargets.firstOrNull()
                                }
                                showAlignmentHud = true
                            }
                        },
                        onFindBridge = {
                            isContextMenuExpanded = false
                            val losA = meshState.losPointA?.node
                            val losB = meshState.losPointB?.node
                            val measA = meshState.measureAnchorA
                            val measB = meshState.measureAnchorB
                            val self = meshState.selfNode
                            val target = selectedContextNode
                            when {
                                losA != null && losB != null -> {
                                    meshActions.onAssignBridgeA(losA)
                                    meshActions.onAssignBridgeB(losB)
                                    onSwitchMode(WorkspaceMode.BRIDGE)
                                }
                                measA != null && measB != null -> {
                                    meshActions.onAssignBridgeA(measA)
                                    meshActions.onAssignBridgeB(measB)
                                    onSwitchMode(WorkspaceMode.BRIDGE)
                                }
                                activeMode == WorkspaceMode.VIEWSHED && viewshedState.areBothEndpointsSet -> {
                                    viewshedActions.onSendToBridge()
                                }
                                self != null && target != null && !target.isSelf && self.hasValidGps && target.hasValidGps -> {
                                    meshActions.onAssignBridgeA(self)
                                    meshActions.onAssignBridgeB(target)
                                    onSwitchMode(WorkspaceMode.BRIDGE)
                                }
                                else -> {
                                    target?.takeIf { it.hasValidGps }?.let { meshActions.onAssignBridgeA(it) }
                                    onSwitchMode(WorkspaceMode.BRIDGE)
                                }
                            }
                        },
                        onOpenNodesAndSync = {
                            isContextMenuExpanded = false
                            showLiveSyncSheet = true
                        },
                        onOpenNodeDirectory = {
                            isContextMenuExpanded = false
                            directorySelectionForTelemetry = false
                            showNodeDirectorySheet = true
                        },
                        onOpenTelemetryTracks = {
                            isContextMenuExpanded = false
                            val preferredNode = selectedContextNode
                                ?: meshState.selfNode
                                ?: meshState.allNodes.firstOrNull { it.num != null }
                            telemetryStatsNodeNum = (preferredNode?.num
                                ?: preferredNode?.id?.removePrefix("!")?.toLongOrNull(16))?.toInt()
                            onSwitchMode(WorkspaceMode.TELEMETRY)
                        },
                        onAddVirtualNode = {
                            isContextMenuExpanded = false
                            if (activeMode != WorkspaceMode.MESH) {
                                onSwitchMode(WorkspaceMode.MESH)
                            }
                            if (!meshState.isAddNodeMode) {
                                meshActions.onToggleAddNodeMode()
                            }
                        },
                        onPlaceTxRxSite = {
                            isContextMenuExpanded = false
                            if (activeMode != WorkspaceMode.VIEWSHED) {
                                onSwitchMode(WorkspaceMode.VIEWSHED)
                            }
                            if (viewshedRangePreset.isLidar) {
                                if (lidarState.placementMode != PinPlacementMode.PLACE_TX) {
                                    lidarActions.onTogglePlacementMode(PinPlacementMode.PLACE_TX)
                                }
                            } else {
                                if (viewshedState.placementMode != PinPlacementMode.PLACE_TX) {
                                    viewshedActions.onTogglePlacementMode(PinPlacementMode.PLACE_TX)
                                }
                            }
                        },
                        onOpenBridgeFinder = {
                            isContextMenuExpanded = false
                            onSwitchMode(WorkspaceMode.BRIDGE)
                        },
                        onExportPlan = {
                            isContextMenuExpanded = false
                            showExportDialog = true
                        },
                        onOpenOutreachCard = {
                            isContextMenuExpanded = false
                            outreachTargetNode = selectedContextNode
                            showOutreachExportSheet = true
                        },
                        onOpenOutreachSettings = {
                            isContextMenuExpanded = false
                            showOutreachSettingsSheet = true
                        },
                        onOpenMapTools = {
                            isContextMenuExpanded = false
                            showMapToolsSheet = true
                        }
                    )
                },
                isWideScreen = isWideScreen,
                initialTopCardExpanded = initialTopCardExpanded,
                packetFirehose = packetFirehose,
                lastPacketTimestampMs = lastPacketTimestampMs,
                onOpenPacketFirehose = {
                    isContextMenuExpanded = false
                    showPacketFirehoseSheet = true
                },
                tracerouteHudStripContent = if (activeMode == WorkspaceMode.MESH && activeTraceroute != null) {
                    {
                        ActiveTracerouteHudStrip(
                            traceroute = activeTraceroute,
                            allNodes = displayAllNodes,
                            selfNode = meshState.selfNode,
                            pathFilter = traceroutePathFilter,
                            onSelectPathFilter = { traceroutePathFilter = it },
                            onClear = onClearActiveTraceroute,
                            onExportCard = renderActiveTracerouteExport,
                            onOpenHistory = { showTracerouteHistorySheet = true },
                            fallbackOriginGps = effectiveFallbackOriginGps,
                            connectedRadioNodeNum = bleSyncState.myNodeNum
                        )
                    }
                } else null,
                renderHeaderChrome = renderHeader,
                renderFloatingContent = renderFloating,
                modifier = overlayModifier
            )
        }

        val mainContentArea: @Composable (Modifier) -> Unit = { areaModifier ->
            BoxWithConstraints(modifier = areaModifier) {
                val density = LocalDensity.current
                var topHudHeightPx by remember { mutableIntStateOf(0) }
                var bannersHeightPx by remember { mutableIntStateOf(0) }
                val topHudHeightDp = with(density) { topHudHeightPx.toDp() }
                val bannersHeightDp = with(density) { bannersHeightPx.toDp() }
                val activeDrawerHeightDp = if (!isWideScreen &&
                    activeMode in setOf(WorkspaceMode.MESH, WorkspaceMode.VIEWSHED, WorkspaceMode.BRIDGE)
                ) {
                    drawerVisibleHeightDp
                } else {
                    0.dp
                }
                val occupiedBottomDp = activeDrawerHeightDp + (if (hasMeshActiveBanners) bannersHeightDp + HorizonDimens.HudGap else 0.dp)
                val availableMapHeightDp = (this.maxHeight - topHudHeightDp - occupiedBottomDp - 24.dp)
                    .coerceAtLeast(0.dp)
                val animatedControlsBottomPadding by animateDpAsState(
                    targetValue = occupiedBottomDp + 12.dp,
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                    label = "mapControlsBottomPadding"
                )
                if (activeMode == WorkspaceMode.TELEMETRY) {
                    val recordedNodeNumsFlow = remember(telemetryHistoryRepository) {
                        telemetryHistoryRepository?.observeRecordedNodeNums() ?: flowOf(emptyList())
                    }
                    val recordedNodeNums by recordedNodeNumsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
                    val weatherOverviewFlow = remember(telemetryHistoryRepository) {
                        telemetryHistoryRepository?.observeWeatherNetworkOverview() ?: flowOf(emptyList())
                    }
                    val persistedWeatherOverviewRows by weatherOverviewFlow.collectAsStateWithLifecycle(initialValue = emptyList())
                    val mergedWeatherOverviewRows = remember(
                        persistedWeatherOverviewRows,
                        meshState.allNodes,
                        bleSyncState
                    ) {
                        TelemetryHistoryRepository.mergeWeatherOverviewWithLiveSeed(
                            persistedRows = persistedWeatherOverviewRows,
                            allNodes = meshState.allNodes,
                            bleState = bleSyncState
                        )
                    }
                    val roomFavoriteNodeNums = remember(persistedWeatherOverviewRows) {
                        persistedWeatherOverviewRows.filter { it.isFavorite }.mapTo(HashSet()) { it.nodeNum }
                    }
                    val latestHeardFlow = remember(telemetryHistoryRepository) {
                        telemetryHistoryRepository?.observeLatestHeardTimestampsMs() ?: flowOf(emptyMap())
                    }
                    val persistedLastHeardByNodeNum by latestHeardFlow.collectAsStateWithLifecycle(initialValue = emptyMap())
                    val effectiveLastHeardByNodeNum = remember(
                        persistedLastHeardByNodeNum,
                        meshState.allNodes,
                        bleSyncState,
                        bleLiveNodeLastHeardMs,
                        packetFirehose
                    ) {
                        TelemetryHistoryRepository.resolveEffectiveLastHeardMap(
                            persistedMaxByNodeNum = persistedLastHeardByNodeNum,
                            allNodes = meshState.allNodes,
                            bleState = bleSyncState,
                            bleLiveLastHeardMs = bleLiveNodeLastHeardMs,
                            packetFirehose = packetFirehose
                        )
                    }
                    val telemetryNodeOptions = remember(
                        meshState.allNodes,
                        recordedNodeNums,
                        roomFavoriteNodeNums,
                        effectiveLastHeardByNodeNum
                    ) {
                        buildTelemetryNodeOptions(
                            nodes = meshState.allNodes,
                            recordedNodeNums = recordedNodeNums,
                            favoriteNodeNums = roomFavoriteNodeNums,
                            effectiveLastHeardByNodeNum = effectiveLastHeardByNodeNum
                        )
                    }
                    val activeStatsNodeNum = telemetryStatsNodeNum ?: telemetryNodeOptions.firstOrNull()?.nodeNum
                    val activeOption = telemetryNodeOptions.firstOrNull { it.nodeNum == activeStatsNodeNum }
                    val samplesFlow = remember(telemetryHistoryRepository, activeStatsNodeNum, telemetryTimeframe) {
                        if (telemetryHistoryRepository != null && activeStatsNodeNum != null) {
                            telemetryHistoryRepository.observeTelemetrySamples(activeStatsNodeNum, telemetryTimeframe)
                        } else {
                            flowOf(emptyList())
                        }
                    }
                    val gpsPointsFlow = remember(telemetryHistoryRepository, activeStatsNodeNum, telemetryTimeframe) {
                        if (telemetryHistoryRepository != null && activeStatsNodeNum != null) {
                            telemetryHistoryRepository.observeGpsTrackPoints(activeStatsNodeNum, telemetryTimeframe)
                        } else {
                            flowOf(emptyList())
                        }
                    }
                    val aggregateFlow = remember(telemetryHistoryRepository, activeStatsNodeNum, telemetryTimeframe) {
                        if (telemetryHistoryRepository != null && activeStatsNodeNum != null) {
                            telemetryHistoryRepository.observeAggregateStats(activeStatsNodeNum, telemetryTimeframe)
                        } else {
                            flowOf(null)
                        }
                    }
                    val statsSamples by samplesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
                    val statsGpsPoints by gpsPointsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
                    val statsAggregate by aggregateFlow.collectAsStateWithLifecycle(initialValue = null)
                    val liveFallbackSample = remember(activeStatsNodeNum, meshState.allNodes, bleSyncState, statsSamples) {
                        if (statsSamples.isEmpty() && activeStatsNodeNum != null) {
                            TelemetryHistoryRepository.buildLiveFallbackSample(
                                nodeNum = activeStatsNodeNum,
                                allNodes = meshState.allNodes,
                                bleState = bleSyncState
                            )
                        } else null
                    }
                    val effectiveSamples = remember(statsSamples, liveFallbackSample) {
                        if (statsSamples.isNotEmpty()) statsSamples else listOfNotNull(liveFallbackSample)
                    }
                    val effectiveAggregate = remember(statsAggregate, liveFallbackSample) {
                        if (statsAggregate != null && (statsAggregate?.sampleCount ?: 0) > 0) {
                            statsAggregate
                        } else {
                            liveFallbackSample?.let(TelemetryHistoryRepository::aggregateFromSingleSample)
                        }
                    }

                    val activeStatsMeshNode = remember(activeStatsNodeNum, meshState.allNodes, meshState.selfNode) {
                        if (activeStatsNodeNum == null) null
                        else {
                            val uNum = activeStatsNodeNum.toLong() and 0xFFFFFFFFL
                            meshState.selfNode?.takeIf { it.num == uNum }
                                ?: meshState.allNodes.firstOrNull {
                                    (it.num ?: it.id.removePrefix("!").toLongOrNull(16)) == uNum
                                }
                        }
                    }

                    LaunchedEffect(activeStatsNodeNum) {
                        onSelectTelemetryNodeNum(activeStatsNodeNum)
                    }

                    NodeTelemetryStatsScreen(
                        nodeOptions = telemetryNodeOptions,
                        selectedNodeNum = activeStatsNodeNum,
                        timeframe = telemetryTimeframe,
                        samples = effectiveSamples,
                        allNodeSamples = if (allTelemetrySamplesForSelectedNode.isNotEmpty()) {
                            allTelemetrySamplesForSelectedNode
                        } else {
                            effectiveSamples
                        },
                        gpsPoints = statsGpsPoints,
                        aggregateStats = effectiveAggregate,
                        telemetryUiState = nodeTelemetryUiState?.takeIf { it.nodeNum == activeStatsNodeNum },
                        isPinnedOnMainMap = activeStatsNodeNum != null && pinnedTrackNodeNum == activeStatsNodeNum,
                        baseLayer = viewportState.baseLayer,
                        onSelectNodeNum = { nodeNum ->
                            telemetryStatsNodeNum = nodeNum
                            onSelectTelemetryNodeNum(nodeNum)
                        },
                        onSwitchNodeClick = {
                            directorySelectionForTelemetry = true
                            showNodeDirectorySheet = true
                        },
                        onSelectTimeframe = onSelectTelemetryTimeframe,
                        onTogglePinToMainMap = onTogglePinTrackToMainMap,
                        weatherOverviewRows = mergedWeatherOverviewRows,
                        onToggleNodeFavorite = meshActions.onToggleNodeFavoriteByNum,
                        commsUnreadBadge = commsUnreadBadge,
                        activeMeshNode = activeStatsMeshNode,
                        telemetryPollState = telemetryPollState,
                        isBleConnected = bleSyncState.status == BleConnectionStatus.CONNECTED,
                        onPollTelemetryNow = if (onPollNodeTelemetry != null) {
                            { nodeNum, pollType ->
                                onPollNodeTelemetry(nodeNum.toLong() and 0xFFFFFFFFL, pollType)
                            }
                        } else null,
                        onProbeSignalNoiseFloor = if (onProbeNodeSignalNoiseFloor != null) {
                            { nodeNum ->
                                onProbeNodeSignalNoiseFloor(nodeNum.toLong() and 0xFFFFFFFFL)
                            }
                        } else null,
                        onSendTraceroute = onSendTraceroute,
                        tracerouteCooldownSec = tracerouteCooldownSec,
                        pendingTracerouteTargetNum = pendingTracerouteTargetNum?.let { it.toLong() and 0xFFFFFFFFL },
                        bleNoiseFloorDbm = bleSyncState.currentNoiseFloorDbm,
                        bleConnectedNodeNum = bleSyncState.myNodeNum,
                        nodeMultiSampleAverages = activeStatsNodeNum?.let { nodeMultiSampleAverages[it] },
                        onOpenComms = {
                            commsInitialTab = if (commsUnreadBadge.hasUnreadDm) CommsThreadTab.DIRECT else CommsThreadTab.CHANNELS
                            commsInitialChannelIndex = 0
                            commsInitialDmPeerNodeNum = commsSummaries.firstOrNull { it.isDm && it.unreadCount > 0 }?.peerNodeNum
                            showMeshCommsSheet = true
                        },
                        totalNodeCount = meshState.totalCount,
                        onOpenNodeDirectory = {
                            directorySelectionForTelemetry = false
                            showNodeDirectorySheet = true
                        },
                        applySystemBarPadding = isWideScreen,
                        applyTopSystemBarPadding = !isWideScreen,
                        applyLeftDisplayCutoutPadding = !isWideScreen,
                        enableBackHandler = false,
                        onExportCsv = {
                            val label = activeOption?.displayName ?: "Node"
                            val hex = activeOption?.nodeIdHex ?: "!unknown"
                            val csvText = TelemetryHistoryRepository.buildCsvExport(
                                nodeLabel = label,
                                nodeIdHex = hex,
                                samples = effectiveSamples,
                                gpsPoints = statsGpsPoints
                            )
                            val safeFileSuffix = hex.removePrefix("!").ifBlank { "node" }
                            val fileName = "lemesh_telemetry_${safeFileSuffix}_${telemetryTimeframe.label}.csv"
                            pendingCsvExportText = csvText
                            runCatching {
                                csvExportLauncher.launch(fileName)
                            }.onFailure {
                                coroutineScope.launch {
                                    MapExportEngine.writeShareCacheFile(context, fileName, csvText.toByteArray(Charsets.UTF_8))
                                        .onSuccess { uri ->
                                            MapExportEngine.launchShareChooser(context, uri, "text/csv", "Export Telemetry CSV")
                                        }
                                        .onFailure {
                                            snackbarHostState.showSnackbar("Unable to open export chooser")
                                        }
                                }
                            }
                        },
                        onExportJson = {
                            val label = activeOption?.displayName ?: "Node"
                            val hex = activeOption?.nodeIdHex ?: "!unknown"
                            val jsonText = TelemetryHistoryRepository.buildJsonExport(
                                nodeLabel = label,
                                nodeIdHex = hex,
                                timeframe = telemetryTimeframe,
                                samples = effectiveSamples,
                                gpsPoints = statsGpsPoints
                            )
                            val safeFileSuffix = hex.removePrefix("!").ifBlank { "node" }
                            val fileName = "lemesh_telemetry_${safeFileSuffix}_${telemetryTimeframe.label}.json"
                            pendingJsonExportText = jsonText
                            runCatching {
                                jsonExportLauncher.launch(fileName)
                            }.onFailure {
                                coroutineScope.launch {
                                    MapExportEngine.writeShareCacheFile(context, fileName, jsonText.toByteArray(Charsets.UTF_8))
                                        .onSuccess { uri ->
                                            MapExportEngine.launchShareChooser(context, uri, "application/json", "Export Telemetry JSON")
                                        }
                                        .onFailure {
                                            snackbarHostState.showSnackbar("Unable to open export chooser")
                                        }
                                }
                            }
                        },
                        onDeleteNodeHistory = { nodeNum ->
                            coroutineScope.launch {
                                telemetryHistoryRepository?.deleteHistoryForNode(nodeNum)
                                snackbarHostState.showSnackbar("Deleted node telemetry history")
                            }
                        },
                        onClose = { onSwitchMode(WorkspaceMode.MESH) }
                    )
                } else {
                    if (activeMode == WorkspaceMode.TECH) {
                        val techSelectedNode = remember(techSelectedNodeKey, meshState.allNodes) {
                            techSelectedNodeKey?.let { key ->
                                meshState.allNodes.firstOrNull { it.stableKey == key }
                            }
                        }
                        val techNodeIntNum = remember(techSelectedNode) {
                            (techSelectedNode?.num ?: techSelectedNode?.id?.removePrefix("!")?.toLongOrNull(16))?.toInt()
                        }
                        val techSamplesFlow = remember(telemetryHistoryRepository, techNodeIntNum) {
                            if (telemetryHistoryRepository != null && techNodeIntNum != null) {
                                telemetryHistoryRepository.observeTelemetrySamples(techNodeIntNum, TelemetryTimeframe.ALL)
                            } else {
                                flowOf(emptyList())
                            }
                        }
                        val techSamples by techSamplesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
                        val techLatestSample: TelemetrySampleEntity? = remember(
                            techSamples,
                            techNodeIntNum,
                            meshState.allNodes,
                            bleSyncState
                        ) {
                            techSamples.lastOrNull() ?: techNodeIntNum?.let { num ->
                                TelemetryHistoryRepository.buildLiveFallbackSample(
                                    nodeNum = num,
                                    allNodes = meshState.allNodes,
                                    bleState = bleSyncState
                                )
                            }
                        }
                        val tech24hAveragesFlow = remember(telemetryHistoryRepository, techNodeIntNum) {
                            if (telemetryHistoryRepository != null && techNodeIntNum != null) {
                                telemetryHistoryRepository.observeNode24hAverages(techNodeIntNum)
                            } else {
                                flowOf(null)
                            }
                        }
                        val tech24hAverages by tech24hAveragesFlow.collectAsStateWithLifecycle(initialValue = null)
                        TechToolsScreen(
                            allNodes = meshState.allNodes,
                            selfNode = meshState.selfNode,
                            selectedNodeKey = techSelectedNodeKey,
                            onSelectNodeKey = { techSelectedNodeKey = it },
                            sandboxConfig = techSandboxConfig,
                            onUpdateSandboxConfig = { techSandboxConfig = it },
                            onUpdateNodeSolarConfig = meshActions.onUpdateNodeSolarConfig,
                            latestMeasuredSample = techLatestSample,
                            measured24hAverages = tech24hAverages,
                            node1hAveragesByNum = nodeChUtilAveragesLastHour,
                            viewshedState = viewshedState,
                            bridgeState = bridgeState,
                            bleSyncState = bleSyncState,
                            packetFirehose = packetFirehose,
                            topContentPadding = topHudHeightDp,
                            loraBenchConfig = effectiveLoraBenchConfig,
                            onUpdateLoraBenchConfig = handleUpdateLoraBenchConfig,
                            measuredOverAirLink = measuredOverAirLink,
                            onClearMeasuredOverAirLink = onClearMeasuredOverAirLink ?: {},
                            selectedSubTab = effectiveTechSubTab,
                            onSelectSubTab = { subTab ->
                                localTechSubTab = subTab
                                onSelectTechSubTab?.invoke(subTab)
                            },
                            isTechTabActive = activeMode == WorkspaceMode.TECH,
                            outreachContactConfig = outreachContactConfig,
                            onUpdateOutreachContactConfig = onUpdateOutreachContactConfig,
                            onShowMessage = { msg ->
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar(msg)
                                }
                            },
                            connectedRfProfile = connectedRadioRfProfile,
                            nodeTemplates = nodeTemplates,
                            onUpdateNodeRfConfig = meshActions.onUpdateNodeRfConfig,
                            onSaveNodeTemplate = meshActions.onSaveNodeTemplate,
                            onDeleteNodeTemplate = meshActions.onDeleteNodeTemplate,
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(0f)
                        )
                    } else {
                        persistentMapCanvas(
                            PersistentMapCanvasProps(
                                mode = activeMode,
                                continuity = viewportState.overlayContinuityMode,
                                viewshedRangePreset = viewshedRangePreset,
                                meshState = meshState,
                                viewshedState = viewshedState,
                                bridgeState = bridgeState,
                                lidarState = lidarState,
                                viewportState = viewportState,
                                allPlottedGpsNodes = allPlottedGpsNodes,
                                bridgeObstructions = bridgeObstructions,
                                meshActions = meshActions,
                                viewshedActions = viewshedActions,
                                bridgeActions = bridgeActions,
                                lidarActions = lidarActions,
                                onPinDragStart = onPinDragStart,
                                surveyTrailPoints = surveyTrailState.points,
                                pinnedGpsTrackPoints = pinnedGpsTrackPoints,
                                activeTraceroute = activeTraceroute,
                                traceroutePathFilter = traceroutePathFilter,
                                fitTracerouteRequestId = fitTracerouteRequestId + viewportState.fitTracerouteRequestId,
                                connectedRadioNodeNum = bleSyncState.myNodeNum,
                                fallbackOriginGps = effectiveFallbackOriginGps,
                                directedNeighborEdges = directedNeighborEdges,
                                spiderfiedCluster = spiderfiedState,
                                onTriggerSpiderfy = onTriggerSpiderfy,
                                onUpdateSpiderfySpokes = onUpdateSpiderfySpokes,
                                onClearSpiderfy = onClearSpiderfy,
                                onLiveCameraMetricsChange = { zoom, bearing ->
                                    liveCanvasZoom = zoom
                                    liveCanvasBearingDeg = bearing
                                },
                                liveTravelTelemetry = liveTravelTelemetry,
                                cameraFollowMode = cameraFollowMode,
                                onUserPanGesture = {
                                    if (cameraFollowMode != CameraFollowMode.FREE_PAN) {
                                        cameraFollowMode = CameraFollowMode.FREE_PAN
                                    }
                                },
                                onDriveTestSegmentTap = { tappedPoint ->
                                    selectedDriveTestPoint = tappedPoint
                                }
                            )
                        )

                        if (showMapStyleGridPopover || showMapLayersPopover) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .zIndex(14f)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = {
                                            showMapStyleGridPopover = false
                                            showMapLayersPopover = false
                                        }
                                    )
                                    .testTag("map_popover_dismiss_scrim")
                            )
                        }

                        val hasActiveMapOverlays = meshState.isChUtilHeatmapEnabled ||
                            meshState.isNeighborLinksEnabled ||
                            meshState.isTerrainGridEnabled ||
                            surveyTrailState.points.isNotEmpty() ||
                            rangeTestState.isActive

                        // Cluster 1 — Top-Right GIS Cluster (8.dp below top HUD card, 12.dp from right edge)
                        TopRightGisCluster(
                            selectedMapStyle = selectedMapStyle,
                            onStylePreviewClick = {
                                showMapLayersPopover = false
                                showMapStyleGridPopover = !showMapStyleGridPopover
                            },
                            onStylePreviewLongClick = {
                                showMapStyleGridPopover = false
                                showMapLayersPopover = false
                                onFlipToPreviousMapStyle()
                            },
                            isStyleGridExpanded = showMapStyleGridPopover,
                            onOpenLayers = {
                                showMapStyleGridPopover = false
                                showMapLayersPopover = !showMapLayersPopover
                            },
                            isLayersExpanded = showMapLayersPopover,
                            hasActiveOverlays = hasActiveMapOverlays,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.End))
                                .padding(top = topHudHeightDp + 8.dp, end = 12.dp)
                                .zIndex(15f)
                        )

                        // Cluster 2 — Bottom-Right Thumb-Zone Camera Cluster
                        BottomRightCameraCluster(
                            currentZoom = liveCanvasZoom,
                            cameraBearingDeg = liveCanvasBearingDeg,
                            cameraFollowMode = cameraFollowMode,
                            showZoomButtons = showZoomButtons,
                            onCenterGps = {
                                val prevFollowMode = cameraFollowMode
                                val nextFollowMode = prevFollowMode.nextMode()
                                if (nextFollowMode == CameraFollowMode.FREE_PAN) {
                                    cameraFollowMode = CameraFollowMode.FREE_PAN
                                    if (prevFollowMode == CameraFollowMode.DRIVE_COURSE_UP) {
                                        val mv = activeMapView
                                        if (mv != null) {
                                            mv.mapOrientation = 0f
                                            mv.invalidate()
                                        }
                                        liveCanvasBearingDeg = 0f
                                    }
                                } else {
                                    coroutineScope.launch {
                                        val deviceFix = if (liveTravelTelemetry.hasValidPosition) {
                                            liveTravelTelemetry.latitude!! to liveTravelTelemetry.longitude!!
                                        } else {
                                            us.lemesh.nodedb.data.DeviceLocationResolver
                                                .fetchQuickDeviceLocation(context)
                                        }
                                        val target = resolveCenterOnNodeOrGpsTarget(
                                            allNodes = displayAllNodes,
                                            selfNode = meshState.selfNode,
                                            connectedRadioNodeNum = connectedRadioNodeNum,
                                            deviceLocation = deviceFix,
                                            activeMode = activeMode,
                                            viewshedRangePreset = viewshedRangePreset,
                                            viewshedTxLat = viewshedState.txLat,
                                            viewshedTxLon = viewshedState.txLon,
                                            bridgeTxLat = bridgeState.txLat,
                                            bridgeTxLon = bridgeState.txLon,
                                            lidarTxLat = lidarState.txLat,
                                            lidarTxLon = lidarState.txLon,
                                            liveTravelTelemetry = liveTravelTelemetry
                                        )
                                        if (target != null) {
                                            cameraFollowMode = nextFollowMode
                                            if (!liveTravelTelemetry.hasValidPosition) {
                                                val mv = activeMapView
                                                val targetZoom = if (nextFollowMode == CameraFollowMode.DRIVE_COURSE_UP) {
                                                    kotlin.math.max(mv?.zoomLevelDouble ?: 16.5, 16.5)
                                                } else {
                                                    14.5
                                                }
                                                if (mv != null) {
                                                    mv.controller.animateTo(target.point, targetZoom, 500L)
                                                } else {
                                                    meshActions.onSaveCameraState(
                                                        target.point.latitude,
                                                        target.point.longitude,
                                                        targetZoom,
                                                        liveCanvasBearingDeg
                                                    )
                                                }
                                            }
                                        } else {
                                            cameraFollowMode = CameraFollowMode.FREE_PAN
                                            snackbarHostState.showSnackbar("No radio GPS, device GPS, or active TX site available")
                                        }
                                    }
                                }
                            },
                            onResetNorth = {
                                cameraFollowMode = CameraFollowMode.FREE_PAN
                                val mv = activeMapView
                                if (mv != null) {
                                    val startBearing = ((mv.mapOrientation % 360f) + 540f) % 360f - 180f
                                    if (kotlin.math.abs(startBearing) > 0.5f) {
                                        coroutineScope.launch {
                                            val steps = 6
                                            for (step in 1..steps) {
                                                val fraction = step.toFloat() / steps.toFloat()
                                                val eased = 1f - (1f - fraction) * (1f - fraction)
                                                val nextDeg = startBearing * (1f - eased)
                                                mv.mapOrientation = nextDeg
                                                mv.invalidate()
                                                liveCanvasBearingDeg = nextDeg
                                                if (step < steps) delay(28L)
                                            }
                                            mv.mapOrientation = 0f
                                            mv.invalidate()
                                            liveCanvasBearingDeg = 0f
                                            val center = mv.mapCenter
                                            meshActions.onSaveCameraState(
                                                center.latitude,
                                                center.longitude,
                                                mv.zoomLevelDouble,
                                                0f
                                            )
                                        }
                                    } else {
                                        mv.mapOrientation = 0f
                                        mv.invalidate()
                                        liveCanvasBearingDeg = 0f
                                        val center = mv.mapCenter
                                        meshActions.onSaveCameraState(
                                            center.latitude,
                                            center.longitude,
                                            mv.zoomLevelDouble,
                                            0f
                                        )
                                    }
                                } else {
                                    liveCanvasBearingDeg = 0f
                                }
                            },
                            onZoomIn = {
                                activeMapView?.controller?.zoomIn(200L)
                            },
                            onZoomOut = {
                                activeMapView?.controller?.zoomOut(200L)
                            },
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .then(if (isWideScreen) Modifier.navigationBarsPadding() else Modifier)
                                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.End))
                                .padding(end = 12.dp, bottom = animatedControlsBottomPadding)
                                .zIndex(15f)
                        )

                        if (showMapStyleGridPopover) {
                            MapStyleGridPopover(
                                selectedStyle = selectedMapStyle,
                                previousStyle = previousMapStyle,
                                onSelectStyle = { style ->
                                    onSelectMapStyle(style)
                                    showMapStyleGridPopover = false
                                },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.End))
                                    .padding(top = topHudHeightDp + 8.dp, end = 64.dp)
                                    .zIndex(16f)
                            )
                        }

                        if (showMapLayersPopover) {
                            MapLayersPopover(
                                isChUtilHeatmapEnabled = meshState.isChUtilHeatmapEnabled,
                                onToggleChUtilHeatmap = meshActions.onToggleChUtilHeatmap,
                                isNeighborLinksEnabled = meshState.isNeighborLinksEnabled,
                                onToggleNeighborLinks = meshActions.onToggleNeighborLinks,
                                surveyTrailPointCount = surveyTrailState.points.size,
                                onClearDriveTestTrail = {
                                    selectedDriveTestPoint = null
                                    onClearDriveTestTrail()
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar(trailClearedMessage)
                                    }
                                },
                                isRangeTestActive = rangeTestState.isActive,
                                onTriggerRangeTestTx = {
                                    showMapLayersPopover = false
                                    if (rangeTestState.isActive) {
                                        onStopRangeTest?.invoke()
                                    } else {
                                        showConfirmRangeTestDialog = true
                                    }
                                },
                                isTerrainGridEnabled = meshState.isTerrainGridEnabled,
                                onToggleTerrainGrid = meshActions.onToggleTerrainGrid,
                                locationTrackingMode = locationTrackingMode,
                                onSelectLocationTrackingMode = onSelectLocationTrackingMode,
                                showZoomButtons = showZoomButtons,
                                onToggleShowZoomButtons = onToggleShowZoomButtons,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.End))
                                    .padding(top = topHudHeightDp + 8.dp, end = 64.dp)
                                    .zIndex(16f)
                            )
                        }

                        if (activeMode == WorkspaceMode.MESH &&
                            meshState.isChUtilHeatmapEnabled &&
                            availableMapHeightDp > 120.dp
                        ) {
                            ChUtilHeatmapLegendPill(
                                metric = meshState.chUtilHeatmapMetric,
                                timeMode = meshState.chUtilHeatmapTimeMode,
                                onSelectMetric = meshActions.onSelectChUtilHeatmapMetric,
                                onSelectTimeMode = meshActions.onSelectChUtilHeatmapTimeMode,
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .then(
                                        if (isWideScreen) Modifier.navigationBarsPadding()
                                        else Modifier.windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Start))
                                    )
                                    .padding(
                                        start = 12.dp,
                                        end = 62.dp,
                                        bottom = animatedControlsBottomPadding
                                    )
                                    .zIndex(15f)
                            )
                        }

                        selectedDriveTestPoint?.let { tappedSegment ->
                            DriveTestSegmentInspectorCard(
                                point = tappedSegment,
                                onDismiss = { selectedDriveTestPoint = null },
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .widthIn(max = 360.dp)
                                    .then(
                                        if (isWideScreen) Modifier.navigationBarsPadding()
                                        else Modifier.windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Start))
                                    )
                                    .padding(
                                        start = 12.dp,
                                        end = 62.dp,
                                        bottom = animatedControlsBottomPadding
                                    )
                                    .zIndex(17f)
                            )
                        }
                    }

                    if (isContextMenuExpanded) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(18f)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { isContextMenuExpanded = false }
                                )
                                .testTag("context_menu_scrim")
                        )
                    }

                    renderWorkspaceTopOverlay(
                        !isWideScreen,
                        true,
                        Modifier
                            .align(Alignment.TopCenter)
                            .zIndex(20f)
                            .onSizeChanged { topHudHeightPx = it.height }
                    )

                    if (activeMode == WorkspaceMode.MESH && meshState.isLoading) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .zIndex(16f),
                            color = HorizonColors.surfaceHud,
                            shape = HorizonShapes.CardShape,
                            border = BorderStroke(HorizonColors.borderWidthHud, HorizonColors.borderHud),
                            tonalElevation = 8.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(Modifier.size(22.dp), color = HorizonColors.Emerald, strokeWidth = 2.5.dp)
                                Spacer(Modifier.width(12.dp))
                                Text("Parsing NodeDB JSON…", style = MaterialTheme.typography.titleSmall, color = HorizonColors.textMain)
                            }
                        }
                    } else if (activeMode == WorkspaceMode.VIEWSHED && !viewshedRangePreset.isLidar && viewshedState.isCalculating) {
                        RfPlannerProgressOverlay(
                            note = viewshedState.statusNote ?: "Computing viewshed…",
                            borderColor = HorizonColors.Cyan,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .zIndex(16f)
                        )
                    } else if (activeMode == WorkspaceMode.VIEWSHED && viewshedRangePreset.isLidar && (lidarState.isCalculating || lidarState.isExportingGeoTiff)) {
                        RfPlannerProgressOverlay(
                            note = lidarState.statusNote ?: "Computing 1 m street viewshed…",
                            borderColor = HorizonColors.Emerald,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .zIndex(16f)
                        )
                    } else if (activeMode == WorkspaceMode.BRIDGE && bridgeState.isCalculating) {
                        RfPlannerProgressOverlay(
                            note = bridgeState.statusNote ?: "Solving TX–RX bridge…",
                            borderColor = HorizonColors.Emerald,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .zIndex(16f)
                        )
                    }

                    if (activeMode in setOf(WorkspaceMode.MESH, WorkspaceMode.VIEWSHED, WorkspaceMode.BRIDGE)) {
                        val isTravelTelemetryPillVisible = activeMode == WorkspaceMode.MESH &&
                            (surveyTrailState.isRecording || rangeTestState.isActive)

                        LaunchedEffect(hasMeshActiveBanners) {
                            if (!hasMeshActiveBanners) {
                                bannersHeightPx = 0
                            }
                        }

                        if (hasMeshActiveBanners) {
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .zIndex(14f)
                                    .onSizeChanged { bannersHeightPx = it.height }
                                    .then(if (isWideScreen) Modifier.navigationBarsPadding() else Modifier)
                                    .padding(
                                        start = HorizonDimens.ScreenMargin,
                                        end = HorizonDimens.ScreenMargin,
                                        bottom = activeDrawerHeightDp + HorizonDimens.HudGap
                                    ),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(HorizonDimens.HudGap)
                            ) {
                                if (activeMode == WorkspaceMode.MESH && rangeTestState.isActive) {
                                    ActiveRangeTestBanner(
                                        state = rangeTestState,
                                        onStop = { onStopRangeTest?.invoke() },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                val activeSpiderfyCluster = spiderfiedState
                                if (activeMode == WorkspaceMode.MESH &&
                                    activeSpiderfyCluster != null &&
                                    activeSpiderfyCluster.nodes.isNotEmpty()
                                ) {
                                    OverlappingNodesQuickSelectStrip(
                                        nodes = activeSpiderfyCluster.nodes,
                                        onSelectNode = { chosen ->
                                            onClearSpiderfy()
                                            openInspectorForNode(chosen)
                                            meshActions.onMapNodeClick(chosen)
                                        },
                                        onDismiss = onClearSpiderfy,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                if (liveFresnelRibbonData != null) {
                                    LiveFresnelMiniRibbon(
                                        ribbonData = liveFresnelRibbonData,
                                        onOpenFullProfile = {
                                            onSwitchMode(WorkspaceMode.BRIDGE)
                                            bridgeActions.onSelectDrawerTab(BridgeDrawerTab.OBSTRUCTIONS)
                                            if (bridgeState.liveDirectHop == null && !bridgeState.isLiveProfileLoading) {
                                                bridgeActions.onRetryLiveProfile()
                                            }
                                            drawerDetent = TacticalDrawerDetent.FULL
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                if (isTravelTelemetryPillVisible) {
                                    MeshTravelTelemetryPill(
                                        liveTravelTelemetry = liveTravelTelemetry,
                                        isRangeTestActive = rangeTestState.isActive
                                    )
                                }
                            }
                        }

                        if (!isWideScreen) {
                            TacticalWorkspaceDrawerHost(
                                activeMode = activeMode,
                                detent = drawerDetent,
                                onDetentChange = { drawerDetent = it },
                                availableHeight = this.maxHeight,
                                isWideScreen = false,
                                onVisibleHeightChanged = { drawerVisibleHeightDp = it },
                                meshState = meshState,
                                viewshedState = viewshedState,
                                bridgeState = bridgeState,
                                lidarState = lidarState,
                                viewshedRangePreset = viewshedRangePreset,
                                onSelectViewshedRangePreset = onSelectViewshedRangePreset,
                                activeFilterCount = activeFilterCount,
                                layersBadgeCount = layersBadgeCount,
                                hasFilteredSubset = hasFilteredSubset,
                                plottedGpsNodes = plottedGpsNodes,
                                offlineDemState = offlineDemState,
                                connectedRadioRfProfile = connectedRadioRfProfile,
                                activeStudySession = activeStudySession,
                                activeMapView = activeMapView,
                                meshActions = meshActions,
                                viewshedActions = viewshedActions,
                                bridgeActions = bridgeActions,
                                lidarActions = lidarActions,
                                onOpenFilters = { showFiltersSheet = true },
                                onOpenLayers = { showSavedLayersSheet = true },
                                onOpenOfflineMaps = { showOfflineMapsDialog = true },
                                onOpenSaveLayerDialog = { showSaveLayerDialog = true },
                                onOpenBridgeExport = { showBridgeExportSheet = true },
                                onEditStudyTx = { editingStudyEndpointRole = "TX" },
                                onEditStudyRx = { editingStudyEndpointRole = "RX" },
                                onSelectFadeMarginPreset = onSelectFadeMarginPreset,
                                onAlignCandidate = openAlignForCandidate,
                                onOpenInspector = openInspectorForNode,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .zIndex(15f)
                            )
                        }
                    }

                    WorkspaceModalsHost(
                        activeMode = activeMode,
                        overlayContinuityMode = viewportState.overlayContinuityMode,
                        meshState = meshState,
                        viewshedState = viewshedState,
                        bridgeState = bridgeState,
                        lidarState = lidarState,
                        viewshedRangePreset = viewshedRangePreset,
                        activeMapView = activeMapView,
                        showFiltersSheet = showFiltersSheet,
                        showSavedLayersSheet = showSavedLayersSheet,
                        showMapToolsSheet = showMapToolsSheet,
                        showSaveLayerDialog = showSaveLayerDialog,
                        showExportDialog = showExportDialog,
                        showNodeInspector = isNodeInspectorOpen,
                        inspectorFallbackNode = inspectorFallbackNode,
                        inspectedRfNode = inspectedRfNode,
                        onOpenNodeInspector = openInspectorForNode,
                        onDismissNodeInspector = dismissNodeInspector,
                        onDismissFilters = { showFiltersSheet = false },
                        onDismissSavedLayers = { showSavedLayersSheet = false },
                        onOpenSavedLayers = { showSavedLayersSheet = true },
                        onDismissMapTools = { showMapToolsSheet = false },
                        onDismissSaveLayerDialog = { showSaveLayerDialog = false },
                        onOpenExportDialog = { showExportDialog = true },
                        onDismissExportDialog = { showExportDialog = false },
                        onDismissRfNodeSheet = { inspectedRfNode = null },
                        onLoadJsonClick = meshActions.onLoadJsonClick,
                        onClearJsonClick = meshActions.onClearJsonClick,
                        onClearAllWithManualClick = meshActions.onClearAllWithManualClick,
                        onToggleShowMqtt = meshActions.onToggleShowMqtt,
                        onToggleRfSightlines = meshActions.onToggleRfSightlines,
                        onToggleFavoritesOnly = meshActions.onToggleFavoritesOnly,
                        onToggleRoleFilter = meshActions.onToggleRoleFilter,
                        onResetAllFilters = meshActions.onResetAllFilters,
                        onToggleLosMode = meshActions.onToggleLosMode,
                        onToggleMeasureMode = meshActions.onToggleMeasureMode,
                        onToggleAddNodeMode = meshActions.onToggleAddNodeMode,
                        onOpenDirectLinksSheet = meshActions.onOpenDirectLinksSheet,
                        onCloseDirectLinksSheet = meshActions.onCloseDirectLinksSheet,
                        onToggleDirectLinksSort = meshActions.onToggleDirectLinksSort,
                        onMeasureDirectLinkFromSelf = meshActions.onMeasureDirectLinkFromSelf,
                        onAnalyzeLosBetweenNodes = meshActions.onAnalyzeLosBetweenNodes,
                        onOpenNoGpsSheet = meshActions.onOpenNoGpsSheet,
                        onCloseNoGpsSheet = meshActions.onCloseNoGpsSheet,
                        onNoGpsSearchQueryChange = meshActions.onNoGpsSearchQueryChange,
                        onSelectNode = meshActions.onSelectNode,
                        onOpenEditNodeEditor = meshActions.onOpenEditNodeEditor,
                        onStartCoordinatePickForEditor = meshActions.onStartCoordinatePickForEditor,
                        onDismissNodeEditor = meshActions.onDismissNodeEditor,
                        onSaveNodeEditorDraft = meshActions.onSaveNodeEditorDraft,
                        onDeleteManualNode = meshActions.onDeleteManualNode,
                        onRevertNodeEdits = meshActions.onRevertNodeEdits,
                        onBuildNodeDbBackupJson = meshActions.onBuildNodeDbBackupJson,
                        onConfirmPendingImportMerge = meshActions.onConfirmPendingImportMerge,
                        onConfirmPendingImportReplace = meshActions.onConfirmPendingImportReplace,
                        onDismissPendingImport = meshActions.onDismissPendingImport,
                        onSelectBaseLayer = meshActions.onSelectBaseLayer,
                        onFitBounds = meshActions.onFitBounds,
                        onSelectOverlayContinuityMode = meshActions.onSelectOverlayContinuityMode,
                        onToggleAggregateCoverage = meshActions.onToggleAggregateCoverage,
                        onUpdateAggregateRadiusKm = meshActions.onUpdateAggregateRadiusKm,
                        onUpdateAggregateMastMeters = meshActions.onUpdateAggregateMastMeters,
                        onRefreshAggregateCoverage = meshActions.onRefreshAggregateCoverage,
                        onCancelAggregateCoverageCompute = meshActions.onCancelAggregateCoverageCompute,
                        onDismissAggregateCoverageError = meshActions.onDismissAggregateCoverageError,
                        onViewshedOpacityChange = viewshedActions.onOpacityChange,
                        onToggleSavedLayerEnabled = viewshedActions.onToggleSavedLayerEnabled,
                        onToggleSavedLayerRenderMode = viewshedActions.onToggleSavedLayerRenderMode,
                        onDeleteSavedLayer = viewshedActions.onDeleteSavedLayer,
                        suggestedLayerName = viewshedActions.suggestedLayerName,
                        suggestedLayerTint = viewshedActions.suggestedLayerTint,
                        onSaveLayer = viewshedActions.onSaveLayer,
                        onClearCurrentViewshed = viewshedActions.onClearCurrentViewshed,
                        onClearAllViewshed = viewshedActions.onClearAllAndStartFresh,
                        onClearBridgeOverlay = bridgeActions.onClearOverlay,
                        onResetBridgeAll = bridgeActions.onResetAll,
                        onAssignViewshedTx = if (activeMode == WorkspaceMode.MESH) meshActions.onAssignViewshedFromNode else viewshedActions.onSelectExistingNode,
                        onAssignViewshedRx = if (activeMode == WorkspaceMode.MESH) meshActions.onAssignViewshedRx else viewshedActions.onSelectRxNode,
                        onAssignBridgeTx = if (activeMode == WorkspaceMode.MESH) meshActions.onAssignBridgeA else bridgeActions.onSelectTxNode,
                        onAssignBridgeRx = if (activeMode == WorkspaceMode.MESH) meshActions.onAssignBridgeB else bridgeActions.onSelectRxNode,
                        onAssignLidarStreet = if (activeMode == WorkspaceMode.MESH) meshActions.onAssignLidarFromNode else lidarActions.onSelectTxNode,
                        onClearLidarOverlay = lidarActions.onClearOverlay,
                        onResetLidarPins = lidarActions.onResetPins,
                        onInspectFresnelSightline = meshActions.onInspectFresnelSightline,
                        showOfflineMapsDialog = showOfflineMapsDialog,
                        offlineDemState = offlineDemState,
                        viewportState = viewportState,
                        onDismissOfflineMaps = {
                            showOfflineMapsDialog = false
                            offlineActions.onDismissMessages()
                        },
                        onToggleOfflineOnly = offlineActions.onToggleOfflineOnly,
                        onDownloadPreset = offlineActions.onDownloadPreset,
                        onDownloadViewport = offlineActions.onDownloadViewport,
                        onCancelOfflineDownload = offlineActions.onCancelDownload,
                        onClearOfflineCache = offlineActions.onClearCache,
                        onAlignNode = openAlignForNode,
                        onOpenTelemetryHistory = { node ->
                            dismissNodeInspector()
                            telemetryStatsNodeNum = (node.num ?: node.id.removePrefix("!").toLongOrNull(16))?.toInt()
                            onSwitchMode(WorkspaceMode.TELEMETRY)
                        },
                        isBleConnected = bleSyncState.status == BleConnectionStatus.CONNECTED,
                        pendingTracerouteTargetNum = pendingTracerouteTargetNum,
                        onSendTraceroute = { node ->
                            val probe = onRequestTracerouteProbe
                            if (probe != null) {
                                probe(node)
                            } else {
                                val targetNum = (node.num ?: node.id.removePrefix("!").toLongOrNull(16))?.toInt()
                                if (targetNum != null && targetNum != 0) {
                                    onSendTraceroute(targetNum)
                                }
                            }
                        },
                        onToggleNodeConfigLock = meshActions.onToggleNodeConfigLock,
                        onToggleNodeFavorite = meshActions.onToggleNodeFavorite,
                        onEditInTech = { node ->
                            dismissNodeInspector()
                            techSelectedNodeKey = node.stableKey
                            onSwitchMode(WorkspaceMode.TECH)
                        },
                        onMessageNode = { node ->
                            val peerNum = node.num ?: node.id.removePrefix("!").toLongOrNull(16)
                            if (peerNum != null && peerNum > 0L) {
                                dismissNodeInspector()
                                commsInitialTab = CommsThreadTab.DIRECT
                                commsInitialDmPeerNodeNum = peerNum
                                showMeshCommsSheet = true
                            }
                        },
                        onToggleNeighborLinks = meshActions.onToggleNeighborLinks,
                        telemetryPollState = telemetryPollState,
                        onPollTelemetryNow = if (onPollNodeTelemetry != null) {
                            { node, pollType ->
                                val targetNum = node.num ?: node.id.removePrefix("!").toLongOrNull(16)
                                if (targetNum != null && targetNum > 0L) {
                                    onPollNodeTelemetry(targetNum, pollType)
                                }
                            }
                        } else null,
                        onProbeSignalNoiseFloor = if (onProbeNodeSignalNoiseFloor != null) {
                            { node ->
                                val targetNum = node.num ?: node.id.removePrefix("!").toLongOrNull(16)
                                if (targetNum != null && targetNum > 0L) {
                                    onProbeNodeSignalNoiseFloor(targetNum)
                                }
                            }
                        } else null,
                        noiseFloorDbm = bleSyncState.currentNoiseFloorDbm,
                        isNoiseFloorEstimated = bleSyncState.isNoiseFloorEstimated,
                        onOpenRemoteAdmin = { node ->
                            dismissNodeInspector()
                            openRemoteAdminSheetForNode(node)
                        },
                        onShareOutreachCard = { node ->
                            dismissNodeInspector()
                            outreachTargetNode = node
                            showOutreachExportSheet = true
                        },
                        nodeMultiSampleAverages = nodeMultiSampleAverages,
                        tracerouteCooldownSec = tracerouteCooldownSec,
                        tracerouteHistoryCount = tracerouteHistoryRecords.size,
                        onOpenTracerouteHistory = {
                            dismissNodeInspector()
                            showTracerouteHistorySheet = true
                        },
                        templates = nodeTemplates,
                        onSaveTemplate = meshActions.onSaveNodeTemplate,
                        onDeleteTemplate = meshActions.onDeleteNodeTemplate,
                        onUpdateNodeRfConfig = meshActions.onUpdateNodeRfConfig,
                        remoteAdminState = remoteAdminState,
                        onRequestRemoteAdminSync = onOpenRemoteAdmin,
                        onUpdateRemoteAdminDraft = onUpdateRemoteAdminDraft,
                        onApplyRemoteAdminConfig = onApplyRemoteAdminConfig,
                        onRebootRemoteAdminNode = onRebootRemoteAdminNode,
                        onOpenRemoteAdminProfilesQr = {
                            dismissNodeInspector()
                            openRemoteAdminSheetForNode(null)
                        },
                        connectedRfProfile = connectedRadioRfProfile
                    )

                    if (activeMode != WorkspaceMode.TECH && showAlignmentHud) {
                        AntennaAlignmentHudOverlay(
                            target = alignmentTarget ?: availableAlignmentTargets.firstOrNull(),
                            availableTargets = availableAlignmentTargets,
                            fallbackOriginNode = meshState.selfNode,
                            onSelectTarget = { alignmentTarget = it },
                            onClose = { showAlignmentHud = false },
                            modifier = Modifier
                                .align(Alignment.Center)
                                .statusBarsPadding()
                                .navigationBarsPadding()
                                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                                .padding(horizontal = 14.dp, vertical = 72.dp)
                                .widthIn(max = 420.dp)
                        )
                    }
                } // end else (non-TELEMETRY map modes)

                if (showLiveSyncSheet) {
                    val myRadioNode = remember(bleSyncState.myNodeNum, meshState.allNodes, meshState.selfNode) {
                        bleSyncState.myNodeNum?.let { num ->
                            meshState.allNodes.firstOrNull { it.num == num }
                        } ?: meshState.selfNode
                    }
                    LiveSyncBottomSheet(
                        uiState = liveSyncState,
                        onUpdateConfig = liveSyncActions.onUpdateConfig,
                        onConnect = liveSyncActions.onConnect,
                        onDisconnect = liveSyncActions.onDisconnect,
                        onDismissError = liveSyncActions.onDismissError,
                        onDismiss = { showLiveSyncSheet = false },
                        bleState = bleSyncState,
                        bleActions = bleSyncActions,
                        myRadioNode = myRadioNode,
                        notificationConfig = notificationConfig,
                        notificationActions = notificationActions,
                        surveyTrailState = surveyTrailState,
                        bleAlertPrefs = bleAlertPrefs,
                        bleAlertActions = bleAlertActions,
                        favoriteWatchdogConfig = favoriteWatchdogConfig,
                        favoriteWatchdogActions = favoriteWatchdogActions,
                        persistedNodeCount = meshState.totalCount,
                        onOpenPacketFirehose = {
                            showLiveSyncSheet = false
                            showPacketFirehoseSheet = true
                        },
                        onClearLocalDatabase = {
                            showLiveSyncSheet = false
                            liveSyncActions.onClearLocalDatabase()
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar(localDbClearedMessage)
                            }
                        }
                    )
                }

                if (showPacketFirehoseSheet) {
                    PacketFirehoseSheet(
                        packetFirehose = packetFirehose,
                        firmwareLogs = firmwareLogs,
                        allNodes = meshState.allNodes,
                        onClearPackets = onClearPacketFirehose,
                        onClearFirmwareLogs = onClearFirmwareLogs,
                        onDismiss = { showPacketFirehoseSheet = false },
                        filterState = firehoseFilterState,
                        onFilterStateChange = onUpdateFirehoseFilterState,
                        onPlotTraceroute = { trace ->
                            collapseAllForFullMapTrace()
                            onSelectTraceroute(trace)
                            fitTracerouteRequestId++
                            onSwitchMode(WorkspaceMode.MESH)
                        },
                        onInspectNode = { node ->
                            showPacketFirehoseSheet = false
                            openInspectorForNode(node)
                        }
                    )
                }

                if (showMeshCommsSheet) {
                    MeshCommsSheet(
                        allNodes = displayAllNodes,
                        selfNode = meshState.selfNode,
                        bleSyncState = bleSyncState,
                        channels = commsChannels,
                        summaries = commsSummaries,
                        observeMessages = commsActions.observeMessages,
                        liveTravelTelemetry = liveTravelTelemetry,
                        initialTab = commsInitialTab,
                        initialChannelIndex = commsInitialChannelIndex,
                        initialDmPeerNodeNum = commsInitialDmPeerNodeNum,
                        onActiveConversationChange = commsActions.onActiveConversationChange,
                        onClearConversation = commsActions.onClearConversation,
                        onSendMessage = commsActions.onSendMessage,
                        onRetryMessage = commsActions.onRetryMessage,
                        onDismiss = { showMeshCommsSheet = false }
                    )
                }

                if (showNodeDirectorySheet) {
                    NodeDirectorySheet(
                        allNodes = displayAllNodes,
                        selfNode = meshState.selfNode,
                        bleSyncState = bleSyncState,
                        bleLiveNodeLastHeardMs = bleLiveNodeLastHeardMs,
                        liveTravelTelemetry = liveTravelTelemetry,
                        viewshedState = viewshedState,
                        bridgeState = bridgeState,
                        nodeMultiSampleAverages = nodeMultiSampleAverages,
                        tracerouteCooldownSec = tracerouteCooldownSec,
                        selectionMode = directorySelectionForTelemetry,
                        onSelectNodeForTelemetry = { node ->
                            val targetNum = resolveDirectoryNumericId(node)?.toInt()
                            if (targetNum != null && targetNum != 0) {
                                telemetryStatsNodeNum = targetNum
                                onSelectTelemetryNodeNum(targetNum)
                            }
                            directorySelectionForTelemetry = false
                            showNodeDirectorySheet = false
                        },
                        onToggleFavorite = meshActions.onToggleNodeFavorite,
                        onMapAction = { node ->
                            directorySelectionForTelemetry = false
                            showNodeDirectorySheet = false
                            if (activeMode != WorkspaceMode.MESH) {
                                onSwitchMode(WorkspaceMode.MESH)
                            }
                            meshActions.onCenterOnNode(node)
                            openInspectorForNode(node)
                        },
                        onSetTxAction = { node ->
                            if (node.isConfigLocked || !node.hasValidGps) {
                                false
                            } else {
                                meshActions.onAssignViewshedFromNode(node)
                                meshActions.onAssignBridgeA(node)
                                true
                            }
                        },
                        onSetRxAction = { node ->
                            if (node.isConfigLocked || !node.hasValidGps) {
                                false
                            } else {
                                meshActions.onAssignViewshedRx(node)
                                meshActions.onAssignBridgeB(node)
                                true
                            }
                        },
                        onDmAction = { node ->
                            val peerNum = resolveDirectoryNumericId(node)
                            if (peerNum != null && peerNum > 0L) {
                                directorySelectionForTelemetry = false
                                showNodeDirectorySheet = false
                                commsInitialTab = CommsThreadTab.DIRECT
                                commsInitialDmPeerNodeNum = peerNum
                                showMeshCommsSheet = true
                            }
                        },
                        onStatsAction = { node ->
                            val targetNum = resolveDirectoryNumericId(node)?.toInt()
                            if (targetNum != null && targetNum != 0) {
                                directorySelectionForTelemetry = false
                                showNodeDirectorySheet = false
                                telemetryStatsNodeNum = targetNum
                                onSelectTelemetryNodeNum(targetNum)
                                onSwitchMode(WorkspaceMode.TELEMETRY)
                            }
                        },
                        onTracerouteAction = { node ->
                            val probe = onRequestTracerouteProbe
                            if (probe != null) {
                                probe(node)
                            } else {
                                val targetNum = resolveDirectoryNumericId(node)?.toInt()
                                if (targetNum != null && targetNum != 0) {
                                    onSendTraceroute(targetNum)
                                }
                            }
                        },
                        onPollTelemetryAction = if (onPollNodeTelemetry != null) {
                            { node, pollType ->
                                val targetNum = resolveDirectoryNumericId(node)
                                if (targetNum != null && targetNum > 0L) {
                                    onPollNodeTelemetry(targetNum, pollType)
                                }
                            }
                        } else null,
                        onRemoteAdminAction = { node ->
                            directorySelectionForTelemetry = false
                            showNodeDirectorySheet = false
                            openRemoteAdminSheetForNode(node)
                        },
                        onDismiss = {
                            directorySelectionForTelemetry = false
                            showNodeDirectorySheet = false
                        }
                    )
                }

                if (showConfirmRangeTestDialog) {
                    ConfirmRangeTestTxDialog(
                        initialConfig = rangeTestState.config,
                        isBleConnected = bleSyncState.status == BleConnectionStatus.CONNECTED,
                        onConfirmStart = { cfg ->
                            val started = onStartRangeTest?.invoke(cfg, true) == true
                            showConfirmRangeTestDialog = false
                            if (started) {
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar("Range Test TX active (${cfg.intervalSec}s • max ${cfg.packetCap} pkts)")
                                }
                            } else {
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar("Connect BLE radio to start Range Test TX")
                                }
                            }
                        },
                        onDismiss = { showConfirmRangeTestDialog = false }
                    )
                }

                if (showRemoteAdminSheet) {
                    RemoteAdminSheet(
                        initialTabIndex = remoteAdminInitialTab,
                        targetNode = remoteAdminTargetNode,
                        remoteAdminState = remoteAdminState,
                        localProfileSnapshot = localProfileSnapshot,
                        savedProfiles = savedRadioProfiles,
                        isBleConnected = bleSyncState.status == BleConnectionStatus.CONNECTED,
                        computeProfileDiff = computeProfileDiff ?: { emptyList() },
                        onUpdateRemoteDraft = onUpdateRemoteAdminDraft,
                        onApplyRemoteConfig = { keyB64 ->
                            onApplyRemoteAdminConfig?.invoke(keyB64)
                        },
                        onRebootRemoteNode = { keyB64 ->
                            onRebootRemoteAdminNode?.invoke(keyB64, 5)
                        },
                        onSaveProfile = { name ->
                            onSaveRadioProfile?.invoke(name)
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("Saved radio profile: $name")
                            }
                        },
                        onDeleteProfile = { id ->
                            onDeleteRadioProfile?.invoke(id)
                        },
                        onCloneProfile = { profile, confirmed ->
                            onCloneRadioProfile?.invoke(profile, confirmed) { ok ->
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar(
                                        if (ok) "Cloned profile '${profile.name}' to connected radio"
                                        else "Failed to clone profile — check BLE connection"
                                    )
                                }
                            }
                        },
                        onImportChannelUrl = { decoded, confirmed ->
                            onImportChannelUrl?.invoke(decoded, confirmed) { ok ->
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar(
                                        if (ok) "Imported channel config (${decoded.channels.size} channels)"
                                        else "Failed to import channel QR/URL — check BLE connection"
                                    )
                                }
                            }
                        },
                        onDismiss = { showRemoteAdminSheet = false }
                    )
                }

                if (showOutreachSettingsSheet) {
                    OutreachSettingsSheet(
                        initialConfig = outreachContactConfig,
                        onSave = { updated ->
                            onUpdateOutreachContactConfig(updated)
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("Outreach contact info saved")
                            }
                        },
                        onDismiss = { showOutreachSettingsSheet = false }
                    )
                }

                editingStudyEndpointRole?.let { role ->
                    val isTx = role.equals("TX", ignoreCase = true)
                    val resolvedConfig = if (isTx) {
                        when {
                            activeMode == WorkspaceMode.BRIDGE -> bridgeState.txSiteConfig
                                ?: activeStudySession.txSiteConfig
                                ?: bridgeState.txNode?.let { NodeSiteConfigState.fromMeshNode(it, connectedRadioRfProfile) }
                                ?: NodeSiteConfigState(
                                    mastHeightFeet = (bridgeState.txAntennaHeightMeters / 0.3048).coerceIn(0.0, 200.0),
                                    txPowerDbm = bridgeState.txPowerDbm.toDouble(),
                                    antennaGainDbi = bridgeState.txAntennaGainDbi.toDouble(),
                                    isConfigLocked = bridgeState.txConfigLocked,
                                    connectedRfProfile = connectedRadioRfProfile,
                                    latitude = bridgeState.txLat,
                                    longitude = bridgeState.txLon,
                                    siteLabel = bridgeState.txLabel,
                                    shortName = bridgeState.txNode?.displayShortName ?: "TX",
                                    groundElevationMeters = bridgeState.txGroundElevationMeters
                                )
                            viewshedRangePreset.isLidar -> lidarState.txSiteConfig
                                ?: viewshedState.txSiteConfig
                                ?: activeStudySession.txSiteConfig
                                ?: lidarState.sourceNode?.let { NodeSiteConfigState.fromMeshNode(it, connectedRadioRfProfile) }
                                ?: NodeSiteConfigState(
                                    mastHeightFeet = lidarState.txHeightFt.toDouble(),
                                    txPowerDbm = lidarState.txPowerDbm.toDouble(),
                                    antennaGainDbi = lidarState.antennaGainDbi.toDouble(),
                                    cableLossDb = lidarState.cableLossDb.toDouble(),
                                    connectedRfProfile = connectedRadioRfProfile,
                                    latitude = lidarState.txLat,
                                    longitude = lidarState.txLon,
                                    siteLabel = lidarState.siteLabel,
                                    shortName = lidarState.sourceNode?.displayShortName ?: "TX",
                                    groundElevationMeters = lidarState.groundElevationMeters
                                )
                            else -> viewshedState.txSiteConfig
                                ?: activeStudySession.txSiteConfig
                                ?: viewshedState.sourceNode?.let { NodeSiteConfigState.fromMeshNode(it, connectedRadioRfProfile) }
                                ?: NodeSiteConfigState(
                                    mastHeightFeet = (viewshedState.antennaHeightMeters / 0.3048).coerceIn(0.0, 200.0),
                                    txPowerDbm = viewshedState.txPowerDbm.toDouble(),
                                    antennaGainDbi = viewshedState.antennaGainDbi.toDouble(),
                                    isConfigLocked = viewshedState.txConfigLocked,
                                    connectedRfProfile = connectedRadioRfProfile,
                                    latitude = viewshedState.txLat,
                                    longitude = viewshedState.txLon,
                                    siteLabel = viewshedState.siteLabel,
                                    shortName = viewshedState.sourceNode?.displayShortName ?: "TX",
                                    groundElevationMeters = viewshedState.groundElevationMeters
                                )
                        }
                    } else {
                        when (activeMode) {
                            WorkspaceMode.BRIDGE -> bridgeState.rxSiteConfig
                                ?: activeStudySession.rxSiteConfig
                                ?: bridgeState.rxNode?.let { NodeSiteConfigState.fromMeshNode(it, connectedRadioRfProfile) }
                                ?: NodeSiteConfigState(
                                    mastHeightFeet = (bridgeState.rxAntennaHeightMeters / 0.3048).coerceIn(0.0, 200.0),
                                    txPowerDbm = bridgeState.rxPowerDbm.toDouble(),
                                    antennaGainDbi = bridgeState.rxAntennaGainDbi.toDouble(),
                                    isConfigLocked = bridgeState.rxConfigLocked,
                                    connectedRfProfile = connectedRadioRfProfile,
                                    latitude = bridgeState.rxLat,
                                    longitude = bridgeState.rxLon,
                                    siteLabel = bridgeState.rxLabel,
                                    shortName = bridgeState.rxNode?.displayShortName ?: "RX",
                                    groundElevationMeters = bridgeState.rxGroundElevationMeters
                                )
                            else -> viewshedState.rxSiteConfig
                                ?: activeStudySession.rxSiteConfig
                                ?: viewshedState.rxNode?.let { NodeSiteConfigState.fromMeshNode(it, connectedRadioRfProfile) }
                                ?: NodeSiteConfigState(
                                    mastHeightFeet = (viewshedState.rxAntennaHeightMeters / 0.3048).coerceIn(0.0, 200.0),
                                    txPowerDbm = viewshedState.rxPowerDbm.toDouble(),
                                    antennaGainDbi = viewshedState.rxAntennaGainDbi.toDouble(),
                                    isConfigLocked = viewshedState.rxConfigLocked,
                                    connectedRfProfile = connectedRadioRfProfile,
                                    latitude = viewshedState.rxLat,
                                    longitude = viewshedState.rxLon,
                                    siteLabel = viewshedState.rxLabel,
                                    shortName = viewshedState.rxNode?.displayShortName ?: "RX",
                                    groundElevationMeters = viewshedState.rxGroundElevationMeters
                                )
                        }
                    }
                    StudyEndpointConfigSheet(
                        roleLabel = role,
                        siteConfig = resolvedConfig,
                        templates = nodeTemplates,
                        connectedRfProfile = connectedRadioRfProfile,
                        onUpdateConfig = { updated ->
                            if (isTx) {
                                onUpdateStudyTxConfig(updated)
                            } else {
                                onUpdateStudyRxConfig(updated)
                            }
                        },
                        onSaveTemplate = meshActions.onSaveNodeTemplate,
                        onDeleteTemplate = meshActions.onDeleteNodeTemplate,
                        onDismiss = { editingStudyEndpointRole = null }
                    )
                }

                if (showBridgeExportSheet) {
                    BridgeExportSheet(
                        bridgeState = bridgeState,
                        contactConfig = outreachContactConfig,
                        onShowMessage = { msg ->
                            coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                        },
                        onDismiss = { showBridgeExportSheet = false }
                    )
                }

                if (showOutreachExportSheet) {
                    SiteSpecExportSheet(
                        contactConfig = outreachContactConfig,
                        onSaveContactConfig = onUpdateOutreachContactConfig,
                        selectedNode = outreachTargetNode ?: selectedContextNode,
                        viewshedState = viewshedState,
                        bridgeState = bridgeState,
                        loraBenchConfig = effectiveLoraBenchConfig,
                        sandboxConfig = techSandboxConfig,
                        onShowMessage = { msg ->
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar(msg)
                            }
                        },
                        onDismiss = { showOutreachExportSheet = false }
                    )
                }

                if (showTracerouteHistorySheet) {
                    TracerouteHistorySheet(
                        records = tracerouteHistoryRecords,
                        allNodes = displayAllNodes,
                        selfNode = meshState.selfNode,
                        onShowOnMap = { record ->
                            collapseAllForFullMapTrace()
                            onShowHistoricalTracerouteOnMap(record)
                            fitTracerouteRequestId++
                            if (activeMode != WorkspaceMode.MESH) {
                                onSwitchMode(WorkspaceMode.MESH)
                            }
                        },
                        onDeleteRecord = onDeleteTracerouteRecord,
                        onClearAll = onClearAllTracerouteHistory,
                        onExportCard = { record ->
                            showTracerouteHistorySheet = false
                            exportingTracerouteRecord = record
                        },
                        onDismiss = { showTracerouteHistorySheet = false }
                    )
                }

                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .zIndex(25f)
                        .navigationBarsPadding()
                        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                        .padding(start = 16.dp, end = 16.dp, bottom = 76.dp)
                )
            }
        }

        if (isWideScreen) {
            Column(modifier = Modifier.fillMaxSize()) {
                renderWorkspaceTopOverlay(
                    true,
                    false,
                    Modifier
                        .fillMaxWidth()
                        .zIndex(22f)
                )
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    WorkspaceNavigationRail(
                        activeMode = activeMode,
                        onSelectMode = { target ->
                            inspectedRfNode = null
                            onSwitchMode(target)
                        },
                        modifier = Modifier.zIndex(20f)
                    )
                    VerticalDivider(
                        thickness = HorizonDimens.BorderWidth,
                        color = HorizonColors.BorderHairline,
                        modifier = Modifier.zIndex(20f)
                    )
                    if (activeMode in setOf(WorkspaceMode.MESH, WorkspaceMode.VIEWSHED, WorkspaceMode.BRIDGE)) {
                        TacticalWorkspaceDrawerHost(
                            activeMode = activeMode,
                            detent = TacticalDrawerDetent.FULL,
                            onDetentChange = { drawerDetent = it },
                            availableHeight = rootMaxHeight,
                            isWideScreen = true,
                            wideRailWidth = adaptiveWideRailWidth,
                            onVisibleHeightChanged = {},
                            meshState = meshState,
                            viewshedState = viewshedState,
                            bridgeState = bridgeState,
                            lidarState = lidarState,
                            viewshedRangePreset = viewshedRangePreset,
                            onSelectViewshedRangePreset = onSelectViewshedRangePreset,
                            activeFilterCount = activeFilterCount,
                            layersBadgeCount = layersBadgeCount,
                            hasFilteredSubset = hasFilteredSubset,
                            plottedGpsNodes = plottedGpsNodes,
                            displayAllNodes = displayAllNodes,
                            displayFilteredNodes = displayFilteredNodes,
                            bleSyncState = bleSyncState,
                            bleLiveNodeLastHeardMs = bleLiveNodeLastHeardMs,
                            liveTravelTelemetry = liveTravelTelemetry,
                            surveyTrailState = surveyTrailState,
                            rangeTestState = rangeTestState,
                            activeTraceroute = activeTraceroute,
                            tracerouteHistoryCount = tracerouteHistoryRecords.size,
                            offlineDemState = offlineDemState,
                            connectedRadioRfProfile = connectedRadioRfProfile,
                            activeStudySession = activeStudySession,
                            activeMapView = activeMapView,
                            meshActions = meshActions,
                            viewshedActions = viewshedActions,
                            bridgeActions = bridgeActions,
                            lidarActions = lidarActions,
                            onOpenFilters = { showFiltersSheet = true },
                            onOpenLayers = { showSavedLayersSheet = true },
                            onOpenOfflineMaps = { showOfflineMapsDialog = true },
                            onOpenSaveLayerDialog = { showSaveLayerDialog = true },
                            onOpenBridgeExport = { showBridgeExportSheet = true },
                            onEditStudyTx = { editingStudyEndpointRole = "TX" },
                            onEditStudyRx = { editingStudyEndpointRole = "RX" },
                            onSelectFadeMarginPreset = onSelectFadeMarginPreset,
                            onAlignCandidate = openAlignForCandidate,
                            onOpenInspector = openInspectorForNode,
                            onClearActiveTraceroute = onClearActiveTraceroute,
                            onFitTracerouteOnMap = { fitTracerouteRequestId++ },
                            onExportActiveTraceroute = renderActiveTracerouteExport,
                            onOpenTracerouteHistory = { showTracerouteHistorySheet = true },
                            onClearDriveTestTrail = {
                                selectedDriveTestPoint = null
                                onClearDriveTestTrail()
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar(trailClearedMessage)
                                }
                            },
                            modifier = Modifier
                                .navigationBarsPadding()
                                .zIndex(18f)
                        )
                    }
                    mainContentArea(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clipToBounds()
                            .zIndex(0f)
                    )
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                mainContentArea(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clipToBounds()
                        .zIndex(0f)
                )
                WorkspaceBottomNavigationBar(
                    activeMode = activeMode,
                    onSelectMode = { target ->
                        inspectedRfNode = null
                        onSwitchMode(target)
                    },
                    modifier = Modifier.zIndex(20f)
                )
            }
        }

        if (activeTraceroutePopup != null) {
            TracerouteResultPopupDialog(
                record = activeTraceroutePopup,
                allNodes = displayAllNodes,
                selfNode = meshState.selfNode,
                onDismiss = onDismissTraceroutePopup,
                onExportCard = { record ->
                    onDismissTraceroutePopup()
                    exportingTracerouteRecord = record
                },
                onShowOnFullMap = { record ->
                    collapseAllForFullMapTrace()
                    onViewTracerouteOnFullMap(record)
                    onSwitchMode(WorkspaceMode.MESH)
                    fitTracerouteRequestId++
                },
                mapStyle = selectedMapStyle,
                fallbackOriginGps = effectiveFallbackOriginGps,
                connectedRadioNodeNum = bleSyncState.myNodeNum
            )
        }

        val pendingExportRecord = exportingTracerouteRecord
        if (pendingExportRecord != null) {
            TracerouteExportPreviewSheet(
                record = pendingExportRecord,
                allNodes = displayAllNodes,
                selfNode = meshState.selfNode,
                rfProfile = connectedRadioRfProfile,
                mapStyle = selectedMapStyle,
                onShowMessage = { msg ->
                    coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                },
                onDismiss = { exportingTracerouteRecord = null },
                fallbackOriginGps = effectiveFallbackOriginGps,
                connectedRadioNodeNum = bleSyncState.myNodeNum
            )
        }
    }
}

@Composable
private fun MeshTravelTelemetryPill(
    liveTravelTelemetry: LiveTravelTelemetry,
    isRangeTestActive: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    val pillCd = stringResource(R.string.travel_telemetry_pill_cd)
    val summaryText = if (liveTravelTelemetry.hasValidPosition) {
        val speedKmh = liveTravelTelemetry.speedMps * 3.6f
        val headingDeg = ((liveTravelTelemetry.bearingDeg % 360f) + 360f).mod(360f).roundToInt()
        val altText = liveTravelTelemetry.altitudeMeters?.roundToInt()?.let { "${it}m" } ?: "--m"
        String.format(
            java.util.Locale.US,
            "%.0f km/h • %d°T • %s",
            speedKmh,
            headingDeg,
            altText
        )
    } else {
        "-- km/h • --°T • --m"
    }
    val indicatorColor = if (isRangeTestActive) HorizonColors.Crimson else HorizonColors.Emerald
    val pillFlash = rememberLiveUpdateFlashState(
        updateKey = listOf(
            liveTravelTelemetry.hasValidPosition,
            liveTravelTelemetry.speedMps,
            liveTravelTelemetry.bearingDeg,
            liveTravelTelemetry.altitudeMeters
        ),
        identityKey = "mesh_travel_telemetry_pill",
        accentColor = indicatorColor,
        peakScale = 1.015f
    )
    val pillColor = if (pillFlash.isFlashing) {
        indicatorColor.copy(alpha = 0.16f * pillFlash.progress)
            .compositeOver(palette.level3FloatingHud.copy(alpha = 0.94f))
    } else {
        palette.level3FloatingHud.copy(alpha = 0.94f)
    }

    Surface(
        color = pillColor,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(
            width = pillFlash.borderWidth(1.dp, 2.5.dp),
            color = pillFlash.borderColor(Color(0xFF334155))
        ),
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        modifier = modifier
            .graphicsLayer {
                scaleX = pillFlash.scale
                scaleY = pillFlash.scale
            }
            .semantics {
                contentDescription = pillCd
                liveFlashProgress = pillFlash.progress
            }
            .testTag("mesh_travel_telemetry_pill")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(indicatorColor)
            )
            Text(
                text = formatMetricAnnotatedString(summaryText, unitColor = palette.textUnitSuffix),
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                fontWeight = if (pillFlash.isFlashing) FontWeight.Black else FontWeight.SemiBold,
                style = MaterialTheme.typography.labelSmall.tnum(),
                color = lerp(palette.textPrimary, indicatorColor, 0.7f * pillFlash.progress),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DriveTestSegmentInspectorCard(
    point: SurveyTrailPoint,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tierColor = when (point.tier) {
        us.lemesh.nodedb.data.DriveTestSegmentTier.EMERALD -> HorizonColors.Emerald
        us.lemesh.nodedb.data.DriveTestSegmentTier.AMBER -> HorizonColors.Amber
        us.lemesh.nodedb.data.DriveTestSegmentTier.CRIMSON -> HorizonColors.Crimson
        us.lemesh.nodedb.data.DriveTestSegmentTier.DEAD_ZONE -> TextSecondary
    }
    val tierBadge = when (point.tier) {
        us.lemesh.nodedb.data.DriveTestSegmentTier.EMERALD -> "STRONG"
        us.lemesh.nodedb.data.DriveTestSegmentTier.AMBER -> "FAIR"
        us.lemesh.nodedb.data.DriveTestSegmentTier.CRIMSON -> "WEAK"
        us.lemesh.nodedb.data.DriveTestSegmentTier.DEAD_ZONE -> "DEAD ZONE"
    }
    val timeText = remember(point.timestampMs) {
        java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault())
            .format(java.util.Date(point.timestampMs))
    }
    val rfReadout = when {
        point.tier == us.lemesh.nodedb.data.DriveTestSegmentTier.DEAD_ZONE ->
            stringResource(R.string.drive_test_dead_zone)
        point.snrDb != null && point.rssiDbm != null ->
            String.format(java.util.Locale.US, "SNR %+.1f dB • RSSI %d dBm", point.snrDb, point.rssiDbm)
        point.snrDb != null ->
            String.format(java.util.Locale.US, "SNR %+.1f dB", point.snrDb)
        else -> stringResource(R.string.drive_test_dead_zone)
    }
    val elevText = point.altitudeMeters?.let { "$it m ASL" } ?: "Elev N/A"
    val repeaterName = point.fromNodeName ?: "No remote RF packet"

    val palette = LocalTacticalPalette.current
    Surface(
        color = palette.level3FloatingHud,
        shape = HorizonShapes.CardShape,
        border = BorderStroke(palette.hudBorderWidth, tierColor.copy(alpha = 0.78f)),
        tonalElevation = 8.dp,
        shadowElevation = 10.dp,
        modifier = modifier.testTag("drive_test_inspector_card")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .background(tierColor, CircleShape)
                )
                Text(
                    text = stringResource(R.string.drive_test_inspector_title),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    color = tierColor.copy(alpha = 0.16f),
                    shape = HorizonShapes.ControlShape,
                    border = BorderStroke(1.dp, tierColor.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = tierBadge,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = tierColor,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                point.rangeTestPdrPct?.let { pdr ->
                    val pdrColor = when {
                        pdr >= 85f -> HorizonColors.Emerald
                        pdr >= 50f -> HorizonColors.Amber
                        else -> HorizonColors.Crimson
                    }
                    Surface(
                        color = pdrColor.copy(alpha = 0.16f),
                        shape = HorizonShapes.ControlShape,
                        border = BorderStroke(1.dp, pdrColor.copy(alpha = 0.55f)),
                        modifier = Modifier.testTag("drive_test_pdr_badge")
                    ) {
                        Text(
                            text = String.format(java.util.Locale.US, "PDR %d%%", pdr.roundToInt()),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = pdrColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("drive_test_inspector_close")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.drive_test_inspector_close_cd),
                        tint = palette.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Text(
                text = "${stringResource(R.string.drive_test_packet_label)}: $repeaterName",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = HorizonColors.Cyan,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = formatMetricAnnotatedString(rfReadout, unitColor = palette.textUnitSuffix),
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.labelMedium.tnum(),
                color = tierColor
            )
            Text(
                text = "$elevText • $timeText • ${String.format(java.util.Locale.US, "%.4f, %.4f", point.latitude, point.longitude)}",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                style = MaterialTheme.typography.labelSmall.tnum(),
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ContextMenuPopupCard(
    totalNodeCount: Int,
    hasSelectedContext: Boolean,
    selectedNodeLabel: String?,
    isSelectedLinkMarginalOrFailed: Boolean,
    highContrastCabMode: Boolean = false,
    onToggleHighContrastCabMode: () -> Unit = {},
    autoShowTraceroutePopup: Boolean = true,
    onToggleAutoShowTraceroutePopup: () -> Unit = {},
    vibrateOnTraceroute: Boolean = true,
    onToggleVibrateOnTraceroute: () -> Unit = {},
    tracerouteHistoryCount: Int = 0,
    packetFirehoseCount: Int = 0,
    onOpenTracerouteHistory: () -> Unit = {},
    onOpenPacketFirehose: () -> Unit = {},
    onOpenRadioProfilesQr: () -> Unit = {},
    onInspectSelected: () -> Unit,
    onRunViewshed: () -> Unit,
    onOpenFieldCheckHud: () -> Unit,
    onFindBridge: () -> Unit,
    onOpenNodesAndSync: () -> Unit,
    onOpenNodeDirectory: () -> Unit = {},
    onOpenTelemetryTracks: () -> Unit = {},
    onAddVirtualNode: () -> Unit,
    onPlaceTxRxSite: () -> Unit = {},
    onOpenBridgeFinder: () -> Unit,
    onExportPlan: () -> Unit,
    onOpenOutreachCard: () -> Unit = {},
    onOpenOutreachSettings: () -> Unit = {},
    onOpenMapTools: () -> Unit
) {
    val palette = LocalTacticalPalette.current
    Surface(
        color = palette.level3FloatingHud,
        contentColor = palette.textPrimary,
        shape = HorizonShapes.CardShape,
        border = BorderStroke(palette.hudBorderWidth, palette.hudBorder),
        shadowElevation = 12.dp,
        tonalElevation = 8.dp,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 560.dp)
            .testTag("context_menu_card")
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(vertical = 8.dp)
        ) {
            if (hasSelectedContext) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.context_menu_section_selected),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            letterSpacing = 0.7.sp
                        ),
                        color = HorizonColors.Emerald,
                        fontWeight = FontWeight.Bold
                    )
                    if (!selectedNodeLabel.isNullOrBlank()) {
                        Surface(
                            color = HorizonColors.Emerald.copy(alpha = 0.16f),
                            shape = HorizonShapes.ControlShape,
                            border = BorderStroke(1.dp, HorizonColors.Emerald.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = selectedNodeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = HorizonColors.Emerald,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                ContextMenuActionRow(
                    icon = Icons.Filled.Info,
                    label = stringResource(R.string.context_menu_inspect_node),
                    accentColor = HorizonColors.Cyan,
                    onClick = onInspectSelected,
                    testTag = "context_menu_inspect_node"
                )
                ContextMenuActionRow(
                    icon = Icons.Filled.CellTower,
                    label = stringResource(R.string.context_menu_run_viewshed),
                    accentColor = HorizonColors.Emerald,
                    onClick = onRunViewshed,
                    testTag = "context_menu_run_viewshed"
                )
                ContextMenuActionRow(
                    icon = Icons.Filled.Explore,
                    label = stringResource(R.string.context_menu_field_check_hud),
                    accentColor = HorizonColors.Cyan,
                    onClick = onOpenFieldCheckHud,
                    testTag = "context_menu_field_check_hud"
                )
                if (isSelectedLinkMarginalOrFailed) {
                    ContextMenuActionRow(
                        icon = Icons.Filled.Hub,
                        label = stringResource(R.string.context_menu_find_bridge),
                        accentColor = HorizonColors.Amber,
                        onClick = onFindBridge,
                        testTag = "context_menu_find_bridge"
                    )
                }

                HorizontalDivider(
                    color = HorizonColors.BorderHairline,
                    modifier = Modifier.padding(vertical = 6.dp)
                )
            }

            Text(
                text = stringResource(R.string.context_menu_section_site_tools),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    letterSpacing = 0.7.sp
                ),
                color = TextMuted,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
            )

            ContextMenuActionRow(
                icon = Icons.Filled.Sync,
                label = stringResource(R.string.context_menu_nodes_sync),
                accentColor = HorizonColors.Emerald,
                badgeText = totalNodeCount.toString(),
                onClick = onOpenNodesAndSync,
                testTag = "context_menu_nodes_sync"
            )
            ContextMenuActionRow(
                icon = Icons.Rounded.Hub,
                label = stringResource(R.string.directory_menu_label),
                accentColor = HorizonColors.Cyan,
                badgeText = totalNodeCount.toString(),
                onClick = onOpenNodeDirectory,
                testTag = "context_menu_node_directory"
            )
            ContextMenuActionRow(
                icon = Icons.Filled.Timeline,
                label = stringResource(R.string.context_menu_telemetry_tracks),
                accentColor = HorizonColors.Cyan,
                onClick = onOpenTelemetryTracks,
                testTag = "context_menu_telemetry_tracks"
            )
            ContextMenuActionRow(
                icon = Icons.Rounded.History,
                label = stringResource(R.string.context_menu_traceroute_history),
                accentColor = HorizonColors.Cyan,
                badgeText = tracerouteHistoryCount.takeIf { it > 0 }?.toString(),
                onClick = onOpenTracerouteHistory,
                testTag = "context_menu_traceroute_history"
            )
            ContextMenuActionRow(
                icon = Icons.Rounded.GraphicEq,
                label = stringResource(R.string.context_menu_packet_firehose),
                accentColor = HorizonColors.Cyan,
                badgeText = packetFirehoseCount.takeIf { it > 0 }?.toString(),
                onClick = onOpenPacketFirehose,
                testTag = "context_menu_packet_firehose"
            )
            ContextMenuActionRow(
                icon = Icons.Filled.AddLocationAlt,
                label = stringResource(R.string.context_menu_add_virtual_node),
                accentColor = HorizonColors.Cyan,
                onClick = onAddVirtualNode,
                testTag = "context_menu_add_virtual_node"
            )
            ContextMenuActionRow(
                icon = Icons.Rounded.Radar,
                label = stringResource(R.string.context_menu_place_tx_rx_site),
                accentColor = HorizonColors.Amber,
                onClick = onPlaceTxRxSite,
                testTag = "context_menu_place_tx_rx_site"
            )
            ContextMenuActionRow(
                icon = Icons.Filled.Hub,
                label = stringResource(R.string.context_menu_bridge_finder),
                accentColor = HorizonColors.Emerald,
                onClick = onOpenBridgeFinder,
                testTag = "context_menu_bridge_finder"
            )
            ContextMenuActionRow(
                icon = Icons.Filled.Share,
                label = stringResource(R.string.context_menu_export_plan),
                accentColor = TextPrimary,
                onClick = onExportPlan,
                testTag = "context_menu_export_plan"
            )
            ContextMenuActionRow(
                icon = Icons.Rounded.Share,
                label = stringResource(R.string.context_menu_export_outreach_card),
                accentColor = HorizonColors.Amber,
                onClick = onOpenOutreachCard,
                testTag = "context_menu_export_outreach_card"
            )
            ContextMenuActionRow(
                icon = Icons.Rounded.ContactMail,
                label = stringResource(R.string.context_menu_outreach_settings),
                accentColor = HorizonColors.Cyan,
                onClick = onOpenOutreachSettings,
                testTag = "context_menu_outreach_settings"
            )
            ContextMenuActionRow(
                icon = Icons.Rounded.QrCode2,
                label = stringResource(R.string.profiles_menu_label),
                accentColor = HorizonColors.Cyan,
                onClick = onOpenRadioProfilesQr,
                testTag = "context_menu_radio_profiles_qr"
            )
            ContextMenuActionRow(
                icon = Icons.Filled.Layers,
                label = stringResource(R.string.context_menu_map_tools),
                accentColor = TextSecondary,
                onClick = onOpenMapTools,
                testTag = "context_menu_map_tools"
            )

            HorizontalDivider(
                color = palette.hudBorder,
                modifier = Modifier.padding(vertical = 6.dp)
            )
            // High-Contrast Cab Mode Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(onClick = onToggleHighContrastCabMode)
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .testTag("context_menu_cab_mode_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Brightness6,
                    contentDescription = null,
                    tint = if (highContrastCabMode) HorizonColors.Amber else palette.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.context_menu_cab_mode),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.context_menu_cab_mode_sub),
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Switch(
                    checked = highContrastCabMode,
                    onCheckedChange = { onToggleHighContrastCabMode() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = palette.level0Backdrop,
                        checkedTrackColor = HorizonColors.Amber,
                        uncheckedThumbColor = palette.textSecondary,
                        uncheckedTrackColor = palette.level2MetricWell
                    ),
                    modifier = Modifier.testTag("context_menu_cab_mode_toggle")
                )
            }

            // Auto-Popup Traceroute Results Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(onClick = onToggleAutoShowTraceroutePopup)
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .testTag("context_menu_auto_popup_traceroute_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Timeline,
                    contentDescription = null,
                    tint = if (autoShowTraceroutePopup) HorizonColors.Cyan else palette.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.context_menu_auto_popup_traceroute),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.context_menu_auto_popup_traceroute_sub),
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Switch(
                    checked = autoShowTraceroutePopup,
                    onCheckedChange = { onToggleAutoShowTraceroutePopup() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = palette.level0Backdrop,
                        checkedTrackColor = HorizonColors.Cyan,
                        uncheckedThumbColor = palette.textSecondary,
                        uncheckedTrackColor = palette.level2MetricWell
                    ),
                    modifier = Modifier.testTag("context_menu_auto_popup_traceroute_toggle")
                )
            }

            // Vibrate on Traceroute Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(onClick = onToggleVibrateOnTraceroute)
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .testTag("context_menu_vibrate_traceroute_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Vibration,
                    contentDescription = null,
                    tint = if (vibrateOnTraceroute) HorizonColors.Emerald else palette.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.context_menu_vibrate_traceroute),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.context_menu_vibrate_traceroute_sub),
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Switch(
                    checked = vibrateOnTraceroute,
                    onCheckedChange = { onToggleVibrateOnTraceroute() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = palette.level0Backdrop,
                        checkedTrackColor = HorizonColors.Emerald,
                        uncheckedThumbColor = palette.textSecondary,
                        uncheckedTrackColor = palette.level2MetricWell
                    ),
                    modifier = Modifier.testTag("context_menu_vibrate_traceroute_toggle")
                )
            }
        }
    }
}

@Composable
private fun ContextMenuActionRow(
    icon: ImageVector,
    label: String,
    accentColor: Color,
    badgeText: String? = null,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (!badgeText.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = HorizonColors.SurfaceElevated,
                border = BorderStroke(HorizonDimens.BorderWidth, HorizonColors.BorderHairline)
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall.tnum(),
                    fontFamily = JetBrainsMonoFontFamily,
                    color = accentColor,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun WorkspaceNavigationRail(
    activeMode: WorkspaceMode,
    onSelectMode: (WorkspaceMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = HorizonColors.NavChrome,
        contentColor = TextPrimary,
        modifier = modifier
            .widthIn(min = HorizonDimens.NavRailWidth)
            .fillMaxHeight()
    ) {
        NavigationRail(
            containerColor = HorizonColors.NavChrome,
            contentColor = TextPrimary,
            windowInsets = WindowInsets(0, 0, 0, 0),
            modifier = Modifier
                .fillMaxHeight()
                .navigationBarsPadding()
                .windowInsetsPadding(
                    WindowInsets.displayCutout.only(
                        WindowInsetsSides.Start + WindowInsetsSides.Bottom
                    )
                )
                .width(HorizonDimens.NavRailWidth)
                .testTag("workspace_nav_rail")
        ) {
            val railColors = NavigationRailItemDefaults.colors(
                selectedIconColor = HorizonColors.Emerald,
                selectedTextColor = HorizonColors.Emerald,
                indicatorColor = HorizonColors.SurfaceElevated,
                unselectedIconColor = TextSecondary,
                unselectedTextColor = TextSecondary
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                NavigationRailItem(
                    selected = activeMode == WorkspaceMode.MESH,
                    onClick = { onSelectMode(WorkspaceMode.MESH) },
                    icon = {
                        Icon(
                            imageVector = if (activeMode == WorkspaceMode.MESH) Icons.Filled.Map else Icons.Outlined.Map,
                            contentDescription = stringResource(R.string.nav_mesh_map)
                        )
                    },
                    label = {
                        Text(
                            text = "Map",
                            fontSize = 12.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = railColors,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("nav_tab_map")
                )
                NavigationRailItem(
                    selected = activeMode == WorkspaceMode.VIEWSHED,
                    onClick = { onSelectMode(WorkspaceMode.VIEWSHED) },
                    icon = {
                        Icon(
                            imageVector = if (activeMode == WorkspaceMode.VIEWSHED) Icons.Filled.CellTower else Icons.Outlined.CellTower,
                            contentDescription = stringResource(R.string.nav_viewshed)
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.nav_viewshed),
                            fontSize = 12.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = railColors,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("nav_tab_viewshed")
                )
                NavigationRailItem(
                    selected = activeMode == WorkspaceMode.BRIDGE,
                    onClick = { onSelectMode(WorkspaceMode.BRIDGE) },
                    icon = {
                        Icon(
                            imageVector = if (activeMode == WorkspaceMode.BRIDGE) Icons.Filled.Hub else Icons.Outlined.Hub,
                            contentDescription = stringResource(R.string.nav_bridge_finder)
                        )
                    },
                    label = {
                        Text(
                            text = "Bridge",
                            fontSize = 12.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = railColors,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("nav_tab_bridge")
                )
                NavigationRailItem(
                    selected = activeMode == WorkspaceMode.TELEMETRY,
                    onClick = { onSelectMode(WorkspaceMode.TELEMETRY) },
                    icon = {
                        Icon(
                            imageVector = if (activeMode == WorkspaceMode.TELEMETRY) Icons.Rounded.Thermostat else Icons.Outlined.Thermostat,
                            contentDescription = stringResource(R.string.nav_telemetry)
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.nav_telemetry),
                            fontSize = 12.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = railColors,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("nav_tab_telemetry")
                )
                NavigationRailItem(
                    selected = activeMode == WorkspaceMode.TECH,
                    onClick = { onSelectMode(WorkspaceMode.TECH) },
                    icon = {
                        Icon(
                            imageVector = if (activeMode == WorkspaceMode.TECH) Icons.Rounded.Engineering else Icons.Outlined.Engineering,
                            contentDescription = stringResource(R.string.nav_tech)
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.nav_tech),
                            fontSize = 12.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = railColors,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("nav_tab_tech")
                )
            }
        }
    }
}

@Composable
private fun WorkspaceBottomNavigationBar(
    activeMode: WorkspaceMode,
    onSelectMode: (WorkspaceMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = HorizonColors.NavChrome,
        contentColor = HorizonColors.textMain,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(
                thickness = HorizonColors.borderWidthHud,
                color = HorizonColors.borderHud
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .windowInsetsPadding(
                        WindowInsets.displayCutout.only(
                            WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
                        )
                    )
                    .height(HorizonDimens.BottomNavHeight)
                    .testTag("workspace_bottom_nav"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val navColors = NavigationBarItemDefaults.colors(
                    selectedIconColor = HorizonColors.Emerald,
                    selectedTextColor = HorizonColors.Emerald,
                    indicatorColor = HorizonColors.surfaceWell,
                    unselectedIconColor = HorizonColors.textSub,
                    unselectedTextColor = HorizonColors.textSub
                )
                NavigationBarItem(
                    selected = activeMode == WorkspaceMode.MESH,
                    onClick = { onSelectMode(WorkspaceMode.MESH) },
                    icon = {
                        Icon(
                            imageVector = if (activeMode == WorkspaceMode.MESH) Icons.Filled.Map else Icons.Outlined.Map,
                            contentDescription = stringResource(R.string.nav_mesh_map)
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.nav_mesh_map),
                            fontSize = 12.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = navColors,
                    modifier = Modifier.testTag("nav_tab_map")
                )
                NavigationBarItem(
                    selected = activeMode == WorkspaceMode.VIEWSHED,
                    onClick = { onSelectMode(WorkspaceMode.VIEWSHED) },
                    icon = {
                        Icon(
                            imageVector = if (activeMode == WorkspaceMode.VIEWSHED) Icons.Filled.CellTower else Icons.Outlined.CellTower,
                            contentDescription = stringResource(R.string.nav_viewshed)
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.nav_viewshed),
                            fontSize = 12.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = navColors,
                    modifier = Modifier.testTag("nav_tab_viewshed")
                )
                NavigationBarItem(
                    selected = activeMode == WorkspaceMode.BRIDGE,
                    onClick = { onSelectMode(WorkspaceMode.BRIDGE) },
                    icon = {
                        Icon(
                            imageVector = if (activeMode == WorkspaceMode.BRIDGE) Icons.Filled.Hub else Icons.Outlined.Hub,
                            contentDescription = stringResource(R.string.nav_bridge_finder)
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.nav_bridge_finder),
                            fontSize = 12.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = navColors,
                    modifier = Modifier.testTag("nav_tab_bridge")
                )
                NavigationBarItem(
                    selected = activeMode == WorkspaceMode.TELEMETRY,
                    onClick = { onSelectMode(WorkspaceMode.TELEMETRY) },
                    icon = {
                        Icon(
                            imageVector = if (activeMode == WorkspaceMode.TELEMETRY) Icons.Rounded.Thermostat else Icons.Outlined.Thermostat,
                            contentDescription = stringResource(R.string.nav_telemetry)
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.nav_telemetry),
                            fontSize = 12.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = navColors,
                    modifier = Modifier.testTag("nav_tab_telemetry")
                )
                NavigationBarItem(
                    selected = activeMode == WorkspaceMode.TECH,
                    onClick = { onSelectMode(WorkspaceMode.TECH) },
                    icon = {
                        Icon(
                            imageVector = if (activeMode == WorkspaceMode.TECH) Icons.Rounded.Engineering else Icons.Outlined.Engineering,
                            contentDescription = stringResource(R.string.nav_tech)
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.nav_tech),
                            fontSize = 12.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = navColors,
                    modifier = Modifier.testTag("nav_tab_tech")
                )
            }
        }
    }
}

@Composable
internal fun ActiveTracerouteBanner(
    traceroute: DecodedTraceroute,
    recentTraceroutes: List<DecodedTraceroute>,
    allNodes: List<MeshNode>,
    selfNode: MeshNode? = null,
    missingGpsRelayIds: List<String> = emptyList(),
    pathFilter: TraceroutePathFilter,
    tracerouteCooldownSec: Int = 0,
    tracerouteHistoryCount: Int = 0,
    onSelectPathFilter: (TraceroutePathFilter) -> Unit,
    onSelectTraceroute: (DecodedTraceroute) -> Unit,
    onOpenTracerouteHistory: (() -> Unit)? = null,
    onExportCard: (() -> Unit)? = null,
    onCompareInRfBench: (() -> Unit)? = null,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    var historyMenuExpanded by remember { mutableStateOf(false) }
    val chainSummary = remember(traceroute, allNodes, selfNode, pathFilter) {
        formatTracerouteBannerChain(
            traceroute = traceroute,
            allNodes = allNodes,
            pathFilter = pathFilter,
            selfNode = selfNode
        )
    }

    val traceFlash = rememberLiveUpdateFlashState(
        updateKey = listOf(
            traceroute.packetId,
            traceroute.timestampMs,
            traceroute.forwardHops.size,
            traceroute.returnHops.size,
            traceroute.hasReturnPath
        ),
        identityKey = "active_traceroute_banner",
        accentColor = HorizonColors.Cyan
    )
    val traceP = traceFlash.progress.coerceIn(0f, 1f)

    Surface(
        color = HorizonColors.surfaceHud,
        contentColor = HorizonColors.textMain,
        shape = HorizonShapes.CardShape,
        border = BorderStroke(
            width = traceFlash.borderWidth(HorizonColors.borderWidthHud.coerceAtLeast(1.5.dp), 3.0.dp),
            color = traceFlash.borderColor(HorizonColors.borderHud)
        ),
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        modifier = modifier
            .graphicsLayer {
                scaleX = traceFlash.scale
                scaleY = traceFlash.scale
            }
            .drawBehind {
                if (traceP > 0.005f) {
                    val rPx = 12.dp.toPx()
                    val padPx = 3.dp.toPx()
                    drawRoundRect(
                        color = HorizonColors.Cyan.copy(alpha = 0.28f * traceP),
                        topLeft = Offset(-padPx, -padPx),
                        size = Size(size.width + padPx * 2f, size.height + padPx * 2f),
                        cornerRadius = CornerRadius(rPx + padPx, rPx + padPx),
                        style = Stroke(width = 4.dp.toPx())
                    )
                }
            }
            .semantics { liveFlashProgress = traceP }
            .testTag("active_traceroute_banner")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    if (traceP > 0.005f) {
                        drawRect(color = HorizonColors.Cyan.copy(alpha = 0.14f * traceP))
                    }
                }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Route,
                        contentDescription = null,
                        tint = HorizonColors.Cyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.traceroute_banner_title),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = HorizonColors.textMain,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        color = HorizonColors.Cyan.copy(alpha = 0.14f + 0.14f * traceP),
                        shape = HorizonShapes.ControlShape,
                        border = BorderStroke(1.dp, HorizonColors.Cyan.copy(alpha = 0.4f + 0.6f * traceP))
                    ) {
                        val hopsLabel = buildString {
                            append("${traceroute.forwardHops.size} fwd")
                            if (traceroute.hasReturnPath) {
                                append(" / ${traceroute.returnHops.size} back")
                            }
                        }
                        Text(
                            text = hopsLabel,
                            style = MaterialTheme.typography.labelSmall.tnum(),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = if (traceFlash.isFlashing) FontWeight.Black else FontWeight.SemiBold,
                            color = HorizonColors.Cyan,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    LiveUpdateBadgePill(
                        visible = traceFlash.showBadge,
                        accentColor = HorizonColors.Cyan,
                        testTag = "traceroute_banner_updated_pill"
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    OutlinedButton(
                        onClick = onClear,
                        shape = HorizonShapes.ControlShape,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        border = BorderStroke(1.dp, HorizonColors.borderCard),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = HorizonColors.surfaceWell,
                            contentColor = HorizonColors.textMain
                        ),
                        modifier = Modifier
                            .heightIn(min = 36.dp)
                            .testTag("banner_clear_trace_pill")
                    ) {
                        Text(
                            text = stringResource(R.string.traceroute_clear_trace_pill),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                    IconButton(
                        onClick = onClear,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("clear_traceroute_banner_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.traceroute_clear_cd),
                            tint = HorizonColors.textSub,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (tracerouteCooldownSec > 0 || onOpenTracerouteHistory != null || recentTraceroutes.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (tracerouteCooldownSec > 0) {
                        Surface(
                            color = HorizonColors.surfaceWell,
                            shape = HorizonShapes.ControlShape,
                            border = BorderStroke(1.dp, HorizonColors.borderCard),
                            modifier = Modifier
                                .alpha(0.45f)
                                .testTag("banner_traceroute_cooldown_pill")
                        ) {
                            Text(
                                text = stringResource(R.string.traceroute_trace_cooldown_fmt, tracerouteCooldownSec),
                                style = MaterialTheme.typography.labelMedium.tnum(),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = HorizonColors.textSub,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        }
                    }
                    if (onOpenTracerouteHistory != null) {
                        OutlinedButton(
                            onClick = onOpenTracerouteHistory,
                            shape = HorizonShapes.ControlShape,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            border = BorderStroke(1.dp, HorizonColors.Cyan.copy(alpha = 0.55f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = HorizonColors.surfaceWell,
                                contentColor = HorizonColors.Cyan
                            ),
                            modifier = Modifier
                                .heightIn(min = 36.dp)
                                .testTag("banner_traceroute_history_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.traceroute_history_button_fmt, tracerouteHistoryCount),
                                style = MaterialTheme.typography.labelSmall.tnum(),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                    if (recentTraceroutes.isNotEmpty()) {
                        Box {
                            OutlinedButton(
                                onClick = { historyMenuExpanded = true },
                                shape = HorizonShapes.ControlShape,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                border = BorderStroke(1.dp, HorizonColors.borderCard),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = HorizonColors.surfaceWell,
                                    contentColor = HorizonColors.textMain
                                ),
                                modifier = Modifier
                                    .heightIn(min = 36.dp)
                                    .testTag("traceroute_history_dropdown")
                            ) {
                                Text(
                                    text = "Recent (${recentTraceroutes.size})",
                                    style = MaterialTheme.typography.labelSmall.tnum(),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    maxLines = 1
                                )
                                Icon(
                                    imageVector = Icons.Filled.ArrowDropDown,
                                    contentDescription = "Switch traceroute",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = historyMenuExpanded,
                                onDismissRequest = { historyMenuExpanded = false }
                            ) {
                                recentTraceroutes.forEach { item ->
                                    val fromName = formatTracerouteNodeShortName(item.requesterNodeNum, allNodes, selfNode)
                                    val toName = formatTracerouteNodeShortName(item.responderNodeNum, allNodes, selfNode)
                                    val timeLabel = MeshtasticWireInspector.formatTimestampSeconds(item.timestampMs)
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "[$timeLabel] $fromName \u2192 $toName (${item.forwardHops.size}h)",
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        onClick = {
                                            historyMenuExpanded = false
                                            onSelectTraceroute(item)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Text(
                text = chainSummary,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                color = HorizonColors.textMain,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("active_traceroute_chain_text")
            )

            if (missingGpsRelayIds.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.testTag("traceroute_missing_gps_warning")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = null,
                        tint = HorizonColors.Amber,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Missing GPS on relay ${missingGpsRelayIds.joinToString(", ")}",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        color = HorizonColors.Amber,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(
                    TraceroutePathFilter.FORWARD_ONLY to "traceroute_filter_forward",
                    TraceroutePathFilter.RETURN_ONLY to "traceroute_filter_return",
                    TraceroutePathFilter.BOTH to "traceroute_filter_both"
                ).forEach { (option, tag) ->
                    val selected = pathFilter == option
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectPathFilter(option) },
                        label = {
                            Text(
                                text = option.label,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = if (option == TraceroutePathFilter.RETURN_ONLY) {
                                HorizonColors.Amber.copy(alpha = 0.22f)
                            } else {
                                HorizonColors.Cyan.copy(alpha = 0.20f)
                            },
                            selectedLabelColor = if (option == TraceroutePathFilter.RETURN_ONLY) {
                                HorizonColors.Amber
                            } else {
                                HorizonColors.Cyan
                            },
                            containerColor = HorizonColors.surfaceWell,
                            labelColor = HorizonColors.textSub
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = HorizonColors.borderCard,
                            selectedBorderColor = if (option == TraceroutePathFilter.RETURN_ONLY) {
                                HorizonColors.Amber
                            } else {
                                HorizonColors.Cyan
                            }
                        ),
                        modifier = Modifier.testTag(tag)
                    )
                }
            }
            if (onExportCard != null || onCompareInRfBench != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onExportCard != null) {
                        OutlinedButton(
                            onClick = onExportCard,
                            shape = HorizonShapes.ControlShape,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            border = BorderStroke(1.5.dp, HorizonColors.Emerald),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = HorizonColors.surfaceWell,
                                contentColor = HorizonColors.Emerald
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("banner_export_traceroute_card_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.traceroute_export_card_label),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (onCompareInRfBench != null) {
                        OutlinedButton(
                            onClick = onCompareInRfBench,
                            shape = HorizonShapes.ControlShape,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            border = BorderStroke(1.dp, HorizonColors.Cyan.copy(alpha = 0.65f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = HorizonColors.Cyan.copy(alpha = 0.14f),
                                contentColor = HorizonColors.Cyan
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("traceroute_compare_rf_bench")
                        ) {
                            Text(
                                text = stringResource(R.string.traceroute_compare_rf_bench),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun OverlappingNodesQuickSelectStrip(
    nodes: List<MeshNode>,
    onSelectNode: (MeshNode) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = HorizonColors.surfaceHud,
        shape = HorizonShapes.CardShape,
        border = BorderStroke(HorizonColors.borderWidthHud, HorizonColors.borderHud),
        tonalElevation = 6.dp,
        shadowElevation = 6.dp,
        modifier = modifier.testTag("overlapping_nodes_strip")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Hub,
                        contentDescription = null,
                        tint = HorizonColors.Cyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "${stringResource(R.string.overlapping_nodes_strip_title)} (${nodes.size})",
                        style = MaterialTheme.typography.labelLarge.tnum(),
                        fontWeight = FontWeight.Bold,
                        color = HorizonColors.textMain
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("close_spiderfy_strip_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.overlapping_nodes_strip_close_cd),
                        tint = HorizonColors.textSub,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = nodes,
                    key = { it.stableKey }
                ) { node ->
                    val nodeAccent = Color(node.effectiveColorInt)
                    val isVirtual = node.isManual
                    val badgeLabel = if (isVirtual) "Virtual" else "Live"
                    val badgeColor = if (isVirtual) HorizonColors.Cyan else HorizonColors.Emerald
                    val ageText = SpiderfyController.formatLastHeardAgeShort(node.lastHeard)
                    val snrText = node.snr?.let {
                        String.format(java.util.Locale.US, " • %+.1fdB", it)
                    }.orEmpty()
                    val callsign = node.displayShortName.take(4)

                    Surface(
                        onClick = { onSelectNode(node) },
                        color = HorizonColors.surfaceWell,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, nodeAccent.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .widthIn(min = 128.dp, max = 188.dp)
                            .heightIn(min = 52.dp)
                            .testTag("spiderfy_node_chip_${node.stableKey}")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .background(nodeAccent, CircleShape)
                                )
                                Text(
                                    text = callsign,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = HorizonColors.textMain,
                                    maxLines = 1
                                )
                                Surface(
                                    color = badgeColor.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(4.dp),
                                    border = BorderStroke(0.8.dp, badgeColor.copy(alpha = 0.5f))
                                ) {
                                    Text(
                                        text = badgeLabel,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = badgeColor,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            Text(
                                text = node.displayLongName,
                                style = MaterialTheme.typography.bodySmall,
                                color = HorizonColors.textSub,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = formatMetricAnnotatedString("$ageText$snrText", unitColor = HorizonColors.textUnit),
                                style = MaterialTheme.typography.labelSmall.tnum(),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                color = HorizonColors.textDim,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class PersistentMapCanvasProps(
    val mode: WorkspaceMode,
    val continuity: OverlayContinuityMode,
    val viewshedRangePreset: ViewshedRangePreset = ViewshedRangePreset.DEM_10KM,
    val meshState: NodeMapUiState,
    val viewshedState: ViewshedUiState,
    val bridgeState: BridgeUiState,
    val lidarState: LidarStreetUiState,
    val viewportState: MapViewportState,
    val allPlottedGpsNodes: List<MeshNode>,
    val bridgeObstructions: List<us.lemesh.nodedb.data.BridgeObstructionItem>,
    val meshActions: MeshModeActions = MeshModeActions(),
    val viewshedActions: ViewshedModeActions = ViewshedModeActions(),
    val bridgeActions: BridgeModeActions = BridgeModeActions(),
    val lidarActions: LidarStreetModeActions = LidarStreetModeActions(),
    val onPinDragStart: (WorkspaceMode) -> Unit = {},
    val surveyTrailPoints: List<us.lemesh.nodedb.data.SurveyTrailPoint> = emptyList(),
    val pinnedGpsTrackPoints: List<GpsTrackPointEntity> = emptyList(),
    val activeTraceroute: DecodedTraceroute? = null,
    val traceroutePathFilter: TraceroutePathFilter = TraceroutePathFilter.BOTH,
    val fitTracerouteRequestId: Long = 0L,
    val connectedRadioNodeNum: Long? = null,
    val fallbackOriginGps: Pair<Double, Double>? = null,
    val directedNeighborEdges: List<DirectedNeighborEdgeUi> = emptyList(),
    val spiderfiedCluster: SpiderfiedCluster? = null,
    val onTriggerSpiderfy: (GeoPoint, List<MeshNode>, List<SpiderfySpoke>) -> Unit = { _, _, _ -> },
    val onUpdateSpiderfySpokes: (List<SpiderfySpoke>) -> Unit = {},
    val onClearSpiderfy: () -> Unit = {},
    val onLiveCameraMetricsChange: (Double, Float) -> Unit = { _, _ -> },
    val liveTravelTelemetry: LiveTravelTelemetry = LiveTravelTelemetry(),
    val cameraFollowMode: CameraFollowMode = CameraFollowMode.FREE_PAN,
    val onUserPanGesture: () -> Unit = {},
    val onDriveTestSegmentTap: (SurveyTrailPoint) -> Unit = {}
)

@Composable
private fun TacticalWorkspaceDrawerHost(
    activeMode: WorkspaceMode,
    detent: TacticalDrawerDetent,
    onDetentChange: (TacticalDrawerDetent) -> Unit,
    availableHeight: Dp,
    isWideScreen: Boolean,
    wideRailWidth: Dp = 360.dp,
    onVisibleHeightChanged: (Dp) -> Unit,
    meshState: NodeMapUiState,
    viewshedState: ViewshedUiState,
    bridgeState: BridgeUiState,
    lidarState: LidarStreetUiState,
    viewshedRangePreset: ViewshedRangePreset,
    onSelectViewshedRangePreset: (ViewshedRangePreset) -> Unit,
    activeFilterCount: Int,
    layersBadgeCount: Int,
    hasFilteredSubset: Boolean,
    plottedGpsNodes: List<MeshNode>,
    displayAllNodes: List<MeshNode> = meshState.allNodes,
    displayFilteredNodes: List<MeshNode> = meshState.filteredMapNodes,
    bleSyncState: BleSyncUiState = BleSyncUiState(),
    bleLiveNodeLastHeardMs: Map<Int, Long> = emptyMap(),
    liveTravelTelemetry: LiveTravelTelemetry = LiveTravelTelemetry(),
    surveyTrailState: SurveyTrailState = SurveyTrailState(),
    rangeTestState: RangeTestState = RangeTestState(),
    activeTraceroute: DecodedTraceroute? = null,
    tracerouteHistoryCount: Int = 0,
    offlineDemState: OfflineDemUiState,
    connectedRadioRfProfile: ConnectedRadioRfProfile,
    activeStudySession: ActiveStudySessionState,
    activeMapView: MapView?,
    meshActions: MeshModeActions,
    viewshedActions: ViewshedModeActions,
    bridgeActions: BridgeModeActions,
    lidarActions: LidarStreetModeActions,
    onOpenFilters: () -> Unit,
    onOpenLayers: () -> Unit,
    onOpenOfflineMaps: () -> Unit,
    onOpenSaveLayerDialog: () -> Unit,
    onOpenBridgeExport: () -> Unit,
    onEditStudyTx: () -> Unit,
    onEditStudyRx: () -> Unit,
    onSelectFadeMarginPreset: ((FadeMarginPreset) -> Unit)?,
    onAlignCandidate: (RelayCandidate) -> Unit,
    onOpenInspector: (MeshNode) -> Unit,
    onClearActiveTraceroute: () -> Unit = {},
    onFitTracerouteOnMap: () -> Unit = {},
    onExportActiveTraceroute: () -> Unit = {},
    onOpenTracerouteHistory: () -> Unit = {},
    onClearDriveTestTrail: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    val coroutineScope = rememberCoroutineScope()
    val isExpanded = isWideScreen || detent != TacticalDrawerDetent.PEEK
    val bridgeObstructions = remember(bridgeState.currentResult, bridgeState.selectedCandidateIndex, bridgeState.liveDirectHop) {
        val solved = bridgeState.currentResult
        if (solved != null) {
            RelayBridgeEngine.buildObstructionList(solved, bridgeState.selectedCandidateIndex)
        } else {
            RelayBridgeEngine.buildDirectObstructionList(bridgeState.liveDirectHop)
        }
    }

    TacticalBottomDrawer(
        detent = detent,
        onDetentChange = onDetentChange,
        availableHeight = availableHeight,
        isWideScreen = isWideScreen,
        wideRailWidth = wideRailWidth,
        onVisibleHeightChanged = onVisibleHeightChanged,
        modifier = modifier,
        peekHeader = {
            when (activeMode) {
                WorkspaceMode.MESH -> {
                    val meshTitle = when {
                        meshState.isAddNodeMode -> "Add Node Mode"
                        meshState.isLosMode -> "LoS & Fresnel Tool"
                        meshState.isMeasureMode -> "RF Link Ruler"
                        else -> "Mesh Controls & Search"
                    }
                    val meshSummary = when {
                        meshState.isAddNodeMode -> "Tap map or pick center coordinate"
                        meshState.isLosMode -> "${meshState.losPointA?.label ?: "Point A"} → ${meshState.losPointB?.label ?: "Point B"}"
                        meshState.isMeasureMode -> "${meshState.measureAnchorA?.displayShortName ?: "Anchor A"} ↔ ${meshState.measureAnchorB?.displayShortName ?: "Anchor B"}"
                        meshState.totalCount > 0 -> "${meshState.plottedGpsCount} GPS • ${meshState.rfCount} RF • ${meshState.totalCount} nodes"
                        else -> "Standby • Tap handle for search & tools"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable(enabled = !isWideScreen) {
                                    onDetentChange(
                                        if (detent == TacticalDrawerDetent.PEEK) TacticalDrawerDetent.HALF
                                        else TacticalDrawerDetent.PEEK
                                    )
                                }
                                .padding(vertical = 2.dp)
                        ) {
                            Text(
                                text = meshTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = formatMetricAnnotatedString(meshSummary, unitColor = palette.textUnitSuffix),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                style = MaterialTheme.typography.labelSmall.tnum(),
                                color = if (meshState.isAddNodeMode || meshState.isLosMode || meshState.isMeasureMode) {
                                    HorizonColors.Cyan
                                } else {
                                    palette.textSecondary
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (!isWideScreen) {
                            IconButton(
                                onClick = {
                                    onDetentChange(
                                        if (detent == TacticalDrawerDetent.PEEK) TacticalDrawerDetent.HALF
                                        else TacticalDrawerDetent.PEEK
                                    )
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("mesh_drawer_toggle")
                            ) {
                                Icon(
                                    imageVector = if (isExpanded) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                                    contentDescription = "Toggle mesh controls",
                                    tint = palette.textSecondary
                                )
                            }
                        }
                    }
                }
                WorkspaceMode.VIEWSHED -> {
                    if (viewshedRangePreset.isLidar) {
                        LidarDrawerHeader(
                            uiState = lidarState,
                            controlsExpanded = isExpanded,
                            onCalculateViewshed = lidarActions.onCalculateViewshed,
                            onToggleExpanded = {
                                onDetentChange(
                                    if (detent == TacticalDrawerDetent.PEEK) TacticalDrawerDetent.HALF
                                    else TacticalDrawerDetent.PEEK
                                )
                            },
                            showExpandToggle = !isWideScreen
                        )
                    } else {
                        ViewshedDrawerHeader(
                            uiState = viewshedState,
                            controlsExpanded = isExpanded,
                            onCalculateCoverage = viewshedActions.onCalculateCoverage,
                            onToggleExpanded = {
                                onDetentChange(
                                    if (detent == TacticalDrawerDetent.PEEK) TacticalDrawerDetent.HALF
                                    else TacticalDrawerDetent.PEEK
                                )
                            },
                            showExpandToggle = !isWideScreen
                        )
                    }
                }
                WorkspaceMode.BRIDGE -> {
                    BridgeFinderHeaderCard(
                        uiState = bridgeState,
                        controlsExpanded = isExpanded,
                        onCalculateBridge = {
                            if (!isWideScreen && detent == TacticalDrawerDetent.PEEK) {
                                onDetentChange(TacticalDrawerDetent.HALF)
                            }
                            bridgeActions.onCalculateBridge()
                        },
                        onOpenExport = onOpenBridgeExport,
                        onToggleExpanded = {
                            onDetentChange(
                                if (detent == TacticalDrawerDetent.PEEK) TacticalDrawerDetent.HALF
                                else TacticalDrawerDetent.PEEK
                            )
                        },
                        showExpandToggle = !isWideScreen
                    )
                }
                WorkspaceMode.TELEMETRY, WorkspaceMode.TECH -> Unit
            }
        },
        drawerBody = { _ ->
            var draggingSliders by remember { mutableStateOf(emptySet<String>()) }
            when (activeMode) {
                WorkspaceMode.MESH -> {
                    val meshListState = rememberLazyListState()
                    val nowMs = remember(bleLiveNodeLastHeardMs, displayFilteredNodes) {
                        System.currentTimeMillis()
                    }
                    val referenceOrigin = remember(
                        displayAllNodes,
                        meshState.selfNode,
                        bleSyncState,
                        liveTravelTelemetry,
                        viewshedState,
                        bridgeState
                    ) {
                        resolveDirectoryReferenceOrigin(
                            allNodes = displayAllNodes,
                            selfNode = meshState.selfNode,
                            bleSyncState = bleSyncState,
                            liveTravelTelemetry = liveTravelTelemetry,
                            viewshedState = viewshedState,
                            bridgeState = bridgeState
                        )
                    }
                    val dockNodes = remember(
                        displayFilteredNodes,
                        meshState.selectedNode,
                        bleLiveNodeLastHeardMs
                    ) {
                        displayFilteredNodes.sortedWith(
                            compareByDescending<MeshNode> { it.isSelf }
                                .thenByDescending { meshState.selectedNode?.stableKey == it.stableKey }
                                .thenByDescending { it.hasValidGps }
                                .thenByDescending { resolveEffectiveLastHeardMs(it, bleLiveNodeLastHeardMs) }
                                .thenBy { it.displayLongName.lowercase() }
                        )
                    }
                    LazyColumn(
                        state = meshListState,
                        userScrollEnabled = draggingSliders.isEmpty(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = true)
                            .testTag("mesh_drawer_scroll_list")
                    ) {
                        if (meshState.isAddNodeMode || meshState.isLosMode || meshState.isMeasureMode) {
                            item(key = "mesh_active_tool_banner") {
                                when {
                                    meshState.isAddNodeMode -> AddNodeModeBanner(
                                        isPickingForExistingDraft = meshState.editingDraft?.isPickingCoordinateOnMap == true,
                                        onUseMapCenter = {
                                            val center = activeMapView?.mapCenter
                                            meshActions.onOpenNewNodeEditor(center?.latitude, center?.longitude)
                                        },
                                        onOpenManualForm = { meshActions.onOpenNewNodeEditor(null, null) },
                                        onDone = meshActions.onToggleAddNodeMode,
                                        modifier = Modifier.fillMaxWidth(),
                                        showCardChrome = false
                                    )
                                    meshState.isLosMode -> LosProfileDrawer(
                                        pointA = meshState.losPointA,
                                        pointB = meshState.losPointB,
                                        selfNode = meshState.selfNode,
                                        txHeightText = meshState.losTxHeightText,
                                        rxHeightText = meshState.losRxHeightText,
                                        frequencyText = meshState.losFrequencyText,
                                        result = meshState.losResult,
                                        isLoading = meshState.isLosLoading,
                                        errorMessage = meshState.losErrorMessage,
                                        isExpanded = meshState.isLosDrawerExpanded,
                                        onToggleExpanded = meshActions.onToggleLosDrawerExpanded,
                                        onTxHeightChange = meshActions.onLosTxHeightChange,
                                        onRxHeightChange = meshActions.onLosRxHeightChange,
                                        onFrequencyChange = meshActions.onLosFrequencyChange,
                                        onUseSelfAsPointA = meshActions.onUseSelfAsLosPointA,
                                        onSwapEndpoints = meshActions.onSwapLosEndpoints,
                                        onClearEndpoints = meshActions.onClearLosEndpoints,
                                        onRetryElevation = meshActions.onRetryLosElevation,
                                        onUseFlatFallback = meshActions.onUseFlatTerrainFallback,
                                        onDone = meshActions.onToggleLosMode,
                                        modifier = Modifier.fillMaxWidth(),
                                        txPowerText = meshState.losTxPowerText,
                                        txGainText = meshState.losTxGainText,
                                        rxGainText = meshState.losRxGainText,
                                        sensitivityText = meshState.losSensitivityText,
                                        onTxPowerChange = meshActions.onLosTxPowerChange,
                                        onTxGainChange = meshActions.onLosTxGainChange,
                                        onRxGainChange = meshActions.onLosRxGainChange,
                                        onSensitivityChange = meshActions.onLosSensitivityChange,
                                        onApplyMastFix = meshActions.onApplyLosMastFix,
                                        isOfflineTileMissing = meshState.isLosOfflineTileMissing,
                                        onOpenOfflineMaps = onOpenOfflineMaps,
                                        observedDiagnostic = meshState.losObservedDiagnostic,
                                        fadeMarginPreset = meshState.fadeMarginPreset,
                                        onSelectFadeMarginPreset = onSelectFadeMarginPreset,
                                        showCardChrome = false,
                                        connectedRfProfile = connectedRadioRfProfile
                                    )
                                    meshState.isMeasureMode -> RfLinkRulerBar(
                                        anchorA = meshState.measureAnchorA,
                                        anchorB = meshState.measureAnchorB,
                                        selfNode = meshState.selfNode,
                                        onUseSelfAsAnchorA = meshActions.onUseSelfAsAnchorA,
                                        onInspectAnchorB = onOpenInspector,
                                        onAnalyzeLos = {
                                            val a = meshState.measureAnchorA
                                            val b = meshState.measureAnchorB
                                            if (a != null && b != null) meshActions.onAnalyzeLosBetweenNodes(a, b)
                                        },
                                        onOpenDirectLinksSheet = meshActions.onOpenDirectLinksSheet,
                                        onClear = meshActions.onClearMeasureAnchors,
                                        onDone = meshActions.onToggleMeasureMode,
                                        modifier = Modifier.fillMaxWidth(),
                                        showCardChrome = false
                                    )
                                }
                            }
                        }

                        item(key = "mesh_search_status_card") {
                            TacticalStatusCard(
                                statusBarColor = HorizonColors.Emerald,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    UnifiedMeshTopCardBody(
                                        searchQuery = meshState.searchQuery,
                                        activeFilterCount = activeFilterCount,
                                        onSearchQueryChange = meshActions.onSearchQueryChange,
                                        onOpenFilters = onOpenFilters,
                                        showStandbyActions = !meshState.hasDatasetOrCustomNodes,
                                        showAddNodeButton = true,
                                        onLoadJsonClick = meshActions.onLoadJsonClick,
                                        onToggleAddNodeMode = meshActions.onToggleAddNodeMode,
                                        hasFilteredSubset = hasFilteredSubset,
                                        filteredCount = meshState.filteredMapNodes.size,
                                        plottedGpsCount = meshState.plottedGpsCount,
                                        onResetFilters = meshActions.onResetAllFilters,
                                        savedLayersActiveCount = layersBadgeCount,
                                        onOpenLayers = onOpenLayers,
                                        isOfflineOnlyMode = offlineDemState.isOfflineOnlyMode,
                                        isOfflineDownloading = offlineDemState.activeDownload != null,
                                        onOpenOfflineMaps = onOpenOfflineMaps
                                    )
                                }
                            }
                        }

                        item(key = "mesh_quick_actions_row_1") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                DrawerQuickActionButton(
                                    icon = Icons.Default.Terrain,
                                    label = "LoS",
                                    active = meshState.isLosMode,
                                    accentColor = HorizonColors.Cyan,
                                    onClick = meshActions.onToggleLosMode,
                                    testTag = "mesh_drawer_los_button",
                                    modifier = Modifier.weight(1f)
                                )
                                DrawerQuickActionButton(
                                    icon = Icons.Default.Straighten,
                                    label = "Ruler",
                                    active = meshState.isMeasureMode,
                                    accentColor = HorizonColors.Amber,
                                    onClick = meshActions.onToggleMeasureMode,
                                    testTag = "mesh_drawer_measure_button",
                                    modifier = Modifier.weight(1f)
                                )
                                DrawerQuickActionButton(
                                    icon = Icons.Default.AddLocationAlt,
                                    label = "Add",
                                    active = meshState.isAddNodeMode,
                                    accentColor = HorizonColors.Emerald,
                                    onClick = meshActions.onToggleAddNodeMode,
                                    testTag = "mesh_drawer_add_node_button",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        item(key = "mesh_quick_actions_row_2") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                DrawerQuickActionButton(
                                    icon = Icons.Default.Hub,
                                    label = "Links (${meshState.directRfLinksWithGps.size})",
                                    active = false,
                                    accentColor = HorizonColors.Emerald,
                                    onClick = meshActions.onOpenDirectLinksSheet,
                                    testTag = "mesh_drawer_direct_links_button",
                                    modifier = Modifier.weight(1f)
                                )
                                DrawerQuickActionButton(
                                    icon = Icons.Default.GpsOff,
                                    label = "No-GPS (${meshState.noGpsCount})",
                                    active = false,
                                    accentColor = HorizonColors.Amber,
                                    onClick = meshActions.onOpenNoGpsSheet,
                                    testTag = "mesh_drawer_no_gps_button",
                                    modifier = Modifier.weight(1f)
                                )
                                if (meshState.plottedGpsCount > 0) {
                                    DrawerQuickActionButton(
                                        icon = Icons.Default.FitScreen,
                                        label = "Fit",
                                        active = false,
                                        accentColor = HorizonColors.Cyan,
                                        onClick = meshActions.onFitBounds,
                                        testTag = "mesh_drawer_fit_bounds_button",
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        if (isWideScreen) {
                            item(key = "mesh_trace_and_breadcrumb_summary") {
                                MeshTraceAndBreadcrumbSummaryCard(
                                    activeTraceroute = activeTraceroute,
                                    tracerouteHistoryCount = tracerouteHistoryCount,
                                    allNodes = displayAllNodes,
                                    selfNode = meshState.selfNode,
                                    surveyTrailState = surveyTrailState,
                                    rangeTestState = rangeTestState,
                                    onFitTracerouteOnMap = onFitTracerouteOnMap,
                                    onExportTracerouteCard = onExportActiveTraceroute,
                                    onClearActiveTraceroute = onClearActiveTraceroute,
                                    onOpenTracerouteHistory = onOpenTracerouteHistory,
                                    onClearDriveTestTrail = onClearDriveTestTrail
                                )
                            }

                            item(key = "mesh_live_nodes_header") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 2.dp)
                                        .testTag("mesh_dock_nodes_header"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = stringResource(R.string.mesh_dock_nodes_header_fmt, dockNodes.size),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.labelMedium.tnum(),
                                        color = palette.textSecondary
                                    )
                                    Text(
                                        text = if (hasFilteredSubset) "Filtered" else "Monotonic",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 12.sp,
                                        color = HorizonColors.Cyan
                                    )
                                }
                            }

                            if (dockNodes.isEmpty()) {
                                item(key = "mesh_dock_empty_hint") {
                                    Surface(
                                        color = palette.level1CardSurface,
                                        shape = HorizonShapes.CardShape,
                                        border = BorderStroke(palette.cardBorderWidth, palette.cardBorder),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("mesh_dock_empty_nodes")
                                    ) {
                                        Text(
                                            text = stringResource(R.string.mesh_dock_empty_nodes),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.textSecondary,
                                            modifier = Modifier.padding(12.dp)
                                        )
                                    }
                                }
                            } else {
                                items(
                                    items = dockNodes,
                                    key = { it.stableKey }
                                ) { node ->
                                    val isNodeViewshedTx = viewshedState.sourceNode?.stableKey == node.stableKey
                                    val isNodeViewshedRx = viewshedState.rxNode?.stableKey == node.stableKey
                                    UnfoldedMeshDockNodeCard(
                                        node = node,
                                        referenceOrigin = referenceOrigin,
                                        effectiveLastHeardMs = resolveEffectiveLastHeardMs(node, bleLiveNodeLastHeardMs),
                                        nowMs = nowMs,
                                        isSelected = meshState.selectedNode?.stableKey == node.stableKey,
                                        isViewshedTx = isNodeViewshedTx,
                                        isViewshedRx = isNodeViewshedRx,
                                        onSetTx = {
                                            meshActions.onAssignViewshedFromNode(node)
                                            meshActions.onAssignBridgeA(node)
                                        },
                                        onSetRx = {
                                            meshActions.onAssignViewshedRx(node)
                                            meshActions.onAssignBridgeB(node)
                                        },
                                        onInspect = { onOpenInspector(node) }
                                    )
                                }
                            }
                        }
                    }
                }
                WorkspaceMode.VIEWSHED -> {
                    val viewshedListState = rememberLazyListState()
                    val drawerScrollState = rememberScrollState()
                    var rxLinkCardOffsetY by remember { mutableIntStateOf(0) }
                    LazyColumn(
                        state = viewshedListState,
                        userScrollEnabled = draggingSliders.isEmpty(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = true)
                            .testTag("viewshed_drawer_scroll_list")
                    ) {
                        item(key = "viewshed_controls_content") {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ViewshedRangePresetStrip(
                                    selectedPreset = viewshedRangePreset,
                                    onSelectPreset = onSelectViewshedRangePreset
                                )
                                if (viewshedRangePreset.isLidar) {
                                    PinPlacementControlCluster(
                                        placementMode = lidarState.placementMode,
                                        hasTxSet = lidarState.hasTxSet,
                                        hasRxSet = false,
                                        testTagPrefix = "lidar",
                                        showRxControls = false,
                                        txSiteConfig = lidarState.txSiteConfig,
                                        syncTriggerKey = activeStudySession.updatedAtMs,
                                        onTogglePlaceTx = { lidarActions.onTogglePlacementMode(PinPlacementMode.PLACE_TX) },
                                        onClearPins = lidarActions.onResetPins
                                    )
                                    SyncedStudyHeaderBadgeStrip(
                                        hasTxSet = lidarState.hasTxSet,
                                        hasRxSet = false,
                                        showRxControls = false,
                                        isViewshedStale = false,
                                        syncTriggerKey = activeStudySession.updatedAtMs,
                                        txSiteConfig = lidarState.txSiteConfig,
                                        onEditTx = onEditStudyTx
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        HeaderSavedLayersButton(
                                            savedLayersActiveCount = viewshedState.savedLayers.count { it.isEnabled },
                                            layersTestTag = "viewshed_layers_button",
                                            layersIconTintActive = true,
                                            onOpenLayers = onOpenLayers
                                        )
                                        HeaderOfflineDemButton(
                                            isOfflineOnlyMode = offlineDemState.isOfflineOnlyMode,
                                            isOfflineDownloading = offlineDemState.activeDownload != null,
                                            onOpenOfflineMaps = onOpenOfflineMaps
                                        )
                                    }
                                    LidarStreetControlsContent(
                                        uiState = lidarState,
                                        plottedNodes = plottedGpsNodes,
                                        onSelectTxNode = lidarActions.onSelectTxNode,
                                        onTxHeightSliderChange = lidarActions.onTxHeightSliderChange,
                                        onTxHeightTextChange = lidarActions.onTxHeightTextChange,
                                        onRxHeightSliderChange = lidarActions.onRxHeightSliderChange,
                                        onRxHeightTextChange = lidarActions.onRxHeightTextChange,
                                        onRadiusSliderChange = lidarActions.onRadiusSliderChange,
                                        onRadiusTextChange = lidarActions.onRadiusTextChange,
                                        onFrequencyChange = lidarActions.onFrequencyChange,
                                        onTxPowerChange = lidarActions.onTxPowerChange,
                                        onAntennaGainChange = lidarActions.onAntennaGainChange,
                                        onCableLossChange = lidarActions.onCableLossChange,
                                        onOpacityChange = lidarActions.onOpacityChange,
                                        onCalculateViewshed = lidarActions.onCalculateViewshed,
                                        onImportLocalLidar = lidarActions.onImportLocalLidar,
                                        onExportGeoTiff = lidarActions.onExportGeoTiff,
                                        onClearImportedLidar = lidarActions.onClearImportedLidar,
                                        onDismissExportStatus = lidarActions.onDismissExportStatus,
                                        onDismissError = lidarActions.onDismissError,
                                        onSelectFadeMarginPreset = onSelectFadeMarginPreset,
                                        onPlaceTxClick = { lidarActions.onTogglePlacementMode(PinPlacementMode.PLACE_TX) },
                                        connectedRfProfile = connectedRadioRfProfile,
                                        onSliderDragChange = { key, isDragging ->
                                            draggingSliders = updateDraggingSliders(draggingSliders, key, isDragging)
                                        },
                                        expandRadioAccordionByDefault = isWideScreen
                                    )
                                } else {
                                    PinPlacementControlCluster(
                                        placementMode = viewshedState.placementMode,
                                        hasTxSet = viewshedState.hasTxSet,
                                        hasRxSet = viewshedState.hasRxSet,
                                        testTagPrefix = "viewshed",
                                        txSiteConfig = viewshedState.txSiteConfig,
                                        rxSiteConfig = viewshedState.rxSiteConfig,
                                        isTxLocked = viewshedState.txConfigLocked,
                                        isRxLocked = viewshedState.rxConfigLocked,
                                        syncTriggerKey = activeStudySession.updatedAtMs,
                                        onTogglePlaceTx = { viewshedActions.onTogglePlacementMode(PinPlacementMode.PLACE_TX) },
                                        onTogglePlaceRx = { viewshedActions.onTogglePlacementMode(PinPlacementMode.PLACE_RX) },
                                        onSwapTxRx = viewshedActions.onSwapTxRx,
                                        onClearPins = viewshedActions.onClearAllAndStartFresh
                                    )
                                    SyncedStudyHeaderBadgeStrip(
                                        hasTxSet = viewshedState.hasTxSet,
                                        hasRxSet = viewshedState.hasRxSet,
                                        showRxControls = true,
                                        isViewshedStale = viewshedState.isCoverageStale,
                                        syncTriggerKey = activeStudySession.updatedAtMs,
                                        txSiteConfig = viewshedState.txSiteConfig,
                                        rxSiteConfig = viewshedState.rxSiteConfig,
                                        onEditTx = onEditStudyTx,
                                        onEditRx = onEditStudyRx
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        HeaderSavedLayersButton(
                                            savedLayersActiveCount = viewshedState.savedLayers.count { it.isEnabled },
                                            layersTestTag = "viewshed_layers_button",
                                            layersIconTintActive = true,
                                            onOpenLayers = onOpenLayers
                                        )
                                        HeaderOfflineDemButton(
                                            isOfflineOnlyMode = offlineDemState.isOfflineOnlyMode,
                                            isOfflineDownloading = offlineDemState.activeDownload != null,
                                            onOpenOfflineMaps = onOpenOfflineMaps
                                        )
                                    }
                                    ViewshedControlsContent(
                                        uiState = viewshedState,
                                        plottedNodes = plottedGpsNodes,
                                        onSelectTxNode = viewshedActions.onSelectExistingNode,
                                        onSelectRxNode = viewshedActions.onSelectRxNode,
                                        onAntennaHeightChange = viewshedActions.onAntennaHeightChange,
                                        onRxAntennaHeightChange = viewshedActions.onRxAntennaHeightChange,
                                        onRadiusKmChange = viewshedActions.onRadiusKmChange,
                                        onFrequencyChange = viewshedActions.onFrequencyChange,
                                        onTxPowerChange = viewshedActions.onTxPowerChange,
                                        onAntennaGainChange = viewshedActions.onAntennaGainChange,
                                        onSensitivityChange = viewshedActions.onSensitivityChange,
                                        onRxPowerChange = viewshedActions.onRxPowerChange,
                                        onRxAntennaGainChange = viewshedActions.onRxAntennaGainChange,
                                        onRxSensitivityChange = viewshedActions.onRxSensitivityChange,
                                        onOpacityChange = viewshedActions.onOpacityChange,
                                        onCalculateCoverage = viewshedActions.onCalculateCoverage,
                                        onOpenSaveLayerDialog = onOpenSaveLayerDialog,
                                        onTogglePinSnapshot = viewshedActions.onTogglePinSnapshot,
                                        onToggleShowSnapshotOnMap = viewshedActions.onToggleShowSnapshotOnMap,
                                        onSendToBridge = viewshedActions.onSendToBridge,
                                        onDismissError = viewshedActions.onDismissError,
                                        onSelectFadeMarginPreset = onSelectFadeMarginPreset,
                                        onToggleTxConfigLock = viewshedActions.onToggleTxConfigLock,
                                        onToggleRxConfigLock = viewshedActions.onToggleRxConfigLock,
                                        onToggleTxFollowMe = viewshedActions.onToggleTxFollowMe,
                                        onToggleRxFollowMe = viewshedActions.onToggleRxFollowMe,
                                        onToggleRibbonPreview = viewshedActions.onToggleRibbonPreview,
                                        onPlaceTxClick = { viewshedActions.onTogglePlacementMode(PinPlacementMode.PLACE_TX) },
                                        onPlaceRxClick = { viewshedActions.onTogglePlacementMode(PinPlacementMode.PLACE_RX) },
                                        connectedRfProfile = connectedRadioRfProfile,
                                        onSliderDragChange = { key, isDragging ->
                                            draggingSliders = updateDraggingSliders(draggingSliders, key, isDragging)
                                        },
                                        expandRadioCardsByDefault = isWideScreen
                                    )
                                    if (viewshedState.areBothEndpointsSet) {
                                        RxLinkCheckCard(
                                            rxLink = viewshedState.rxLinkResult,
                                            rxLabel = viewshedState.rxLabel,
                                            isRxLinkLoading = viewshedState.isRxLinkLoading,
                                            isRefreshingCoverage = viewshedState.isCalculating,
                                            txHeightMeters = viewshedState.antennaHeightMeters,
                                            rxHeightMeters = viewshedState.rxAntennaHeightMeters,
                                            onAcceptMastFix = { option ->
                                                viewshedActions.onApplyMastFix(
                                                    option.targetTxHeightMeters.toFloat(),
                                                    option.targetRxHeightMeters.toFloat()
                                                )
                                            },
                                            onSendToBridge = viewshedActions.onSendToBridge,
                                            modifier = Modifier.onGloballyPositioned { coords ->
                                                rxLinkCardOffsetY = coords.positionInParent().y.roundToInt()
                                            }
                                        )
                                    }
                                    viewshedState.currentResult?.let { result ->
                                        ViewshedScorecardSection(
                                            result = result,
                                            pinnedSnapshot = viewshedState.pinnedSnapshot,
                                            onInspectObstructedNode = { obstructed ->
                                                viewshedActions.onInspectObstructedNode(obstructed.node)
                                                coroutineScope.launch {
                                                    drawerScrollState.animateScrollTo(rxLinkCardOffsetY)
                                                    viewshedListState.animateScrollToItem(0)
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                WorkspaceMode.BRIDGE -> {
                    val bridgeListState = rememberLazyListState()
                    BridgeViewSwitcher(
                        activeTab = bridgeState.activeDrawerTab,
                        directVerdict = resolveDirectVerdict(bridgeState),
                        candidateCount = bridgeState.currentResult?.topCandidates?.size ?: 0,
                        onSelectTab = bridgeActions.onSelectDrawerTab
                    )
                    LazyColumn(
                        state = bridgeListState,
                        userScrollEnabled = draggingSliders.isEmpty(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = true)
                            .testTag("bridge_drawer_scroll_list")
                    ) {
                        item(key = "bridge_controls_and_results") {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                PinPlacementControlCluster(
                                    placementMode = bridgeState.placementMode,
                                    hasTxSet = bridgeState.hasTxSet,
                                    hasRxSet = bridgeState.hasRxSet,
                                    testTagPrefix = "bridge",
                                    txSiteConfig = bridgeState.txSiteConfig,
                                    rxSiteConfig = bridgeState.rxSiteConfig,
                                    isTxLocked = bridgeState.txConfigLocked,
                                    isRxLocked = bridgeState.rxConfigLocked,
                                    syncTriggerKey = activeStudySession.updatedAtMs,
                                    onTogglePlaceTx = { bridgeActions.onTogglePlacementMode(PinPlacementMode.PLACE_TX) },
                                    onTogglePlaceRx = { bridgeActions.onTogglePlacementMode(PinPlacementMode.PLACE_RX) },
                                    onSwapTxRx = bridgeActions.onSwapTxRx,
                                    onClearPins = bridgeActions.onResetAll
                                )
                                SyncedStudyHeaderBadgeStrip(
                                    hasTxSet = bridgeState.hasTxSet,
                                    hasRxSet = bridgeState.hasRxSet,
                                    showRxControls = true,
                                    isViewshedStale = false,
                                    syncTriggerKey = activeStudySession.updatedAtMs,
                                    txSiteConfig = bridgeState.txSiteConfig,
                                    rxSiteConfig = bridgeState.rxSiteConfig,
                                    onEditTx = onEditStudyTx,
                                    onEditRx = onEditStudyRx
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    HeaderSavedLayersButton(
                                        savedLayersActiveCount = viewshedState.savedLayers.count { it.isEnabled },
                                        layersTestTag = "chip_saved_layers",
                                        layersIconTintActive = viewshedState.savedLayers.any { it.isEnabled },
                                        onOpenLayers = onOpenLayers
                                    )
                                    HeaderOfflineDemButton(
                                        isOfflineOnlyMode = offlineDemState.isOfflineOnlyMode,
                                        isOfflineDownloading = offlineDemState.activeDownload != null,
                                        onOpenOfflineMaps = onOpenOfflineMaps
                                    )
                                }
                                when (bridgeState.activeDrawerTab) {
                                    BridgeDrawerTab.RESULTS -> {
                                        BridgeControlsContent(
                                            uiState = bridgeState,
                                            plottedNodes = plottedGpsNodes,
                                            onSelectTxNode = bridgeActions.onSelectTxNode,
                                            onSelectRxNode = bridgeActions.onSelectRxNode,
                                            onTxHeightChange = bridgeActions.onTxHeightChange,
                                            onRxHeightChange = bridgeActions.onRxHeightChange,
                                            onRelayHeightChange = bridgeActions.onRelayHeightChange,
                                            onRadiusKmChange = bridgeActions.onRadiusKmChange,
                                            onFrequencyChange = bridgeActions.onFrequencyChange,
                                            onTxPowerChange = bridgeActions.onTxPowerChange,
                                            onTxAntennaGainChange = bridgeActions.onTxAntennaGainChange,
                                            onTxSensitivityChange = bridgeActions.onTxSensitivityChange,
                                            onRxPowerChange = bridgeActions.onRxPowerChange,
                                            onRxAntennaGainChange = bridgeActions.onRxAntennaGainChange,
                                            onRxSensitivityChange = bridgeActions.onRxSensitivityChange,
                                            onRelayPowerChange = bridgeActions.onRelayPowerChange,
                                            onRelayAntennaGainChange = bridgeActions.onRelayAntennaGainChange,
                                            onRelaySensitivityChange = bridgeActions.onRelaySensitivityChange,
                                            onOpacityChange = bridgeActions.onOpacityChange,
                                            onCalculateBridge = bridgeActions.onCalculateBridge,
                                            onDismissError = bridgeActions.onDismissError,
                                            onSelectFadeMarginPreset = onSelectFadeMarginPreset,
                                            onToggleTxConfigLock = bridgeActions.onToggleTxConfigLock,
                                            onToggleRxConfigLock = bridgeActions.onToggleRxConfigLock,
                                            onToggleTxFollowMe = bridgeActions.onToggleTxFollowMe,
                                            onToggleRxFollowMe = bridgeActions.onToggleRxFollowMe,
                                            onToggleRibbonPreview = bridgeActions.onToggleRibbonPreview,
                                            onPlaceTxClick = { bridgeActions.onTogglePlacementMode(PinPlacementMode.PLACE_TX) },
                                            onPlaceRxClick = { bridgeActions.onTogglePlacementMode(PinPlacementMode.PLACE_RX) },
                                            connectedRfProfile = connectedRadioRfProfile,
                                            onSliderDragChange = { key, isDragging ->
                                                draggingSliders = updateDraggingSliders(draggingSliders, key, isDragging)
                                            },
                                            expandRadioCardsByDefault = isWideScreen
                                        )
                                        if (bridgeState.currentResult != null) {
                                            BridgeScorecardSection(
                                                result = bridgeState.currentResult,
                                                selectedCandidateIndex = bridgeState.selectedCandidateIndex,
                                                onSelectCandidate = bridgeActions.onSelectCandidate,
                                                isViewshedStale = bridgeState.isViewshedStale,
                                                onAlignCandidate = onAlignCandidate,
                                                onFocusCandidate = { idx, cand ->
                                                    bridgeActions.onSelectCandidate(idx)
                                                    activeMapView?.controller?.animateTo(
                                                        GeoPoint(cand.latitude, cand.longitude),
                                                        13.5,
                                                        450L
                                                    )
                                                },
                                                onSaveCandidateAsNode = { cand ->
                                                    meshActions.onOpenNewNodeEditorForCandidate(
                                                        cand,
                                                        bridgeState.relayAntennaHeightMeters
                                                    )
                                                },
                                                txConfigLocked = bridgeState.txConfigLocked,
                                                rxConfigLocked = bridgeState.rxConfigLocked,
                                                suggestedFixes = bridgeState.suggestedFixes,
                                                selectedFixIds = bridgeState.selectedFixIds,
                                                onToggleFixSelection = bridgeActions.onToggleFixSelection,
                                                onApplySingleFix = bridgeActions.onApplySingleFix,
                                                onApplySelectedFixes = bridgeActions.onApplySelectedFixes
                                            )
                                        } else {
                                            BridgeEmptyPrompt()
                                        }
                                    }
                                    BridgeDrawerTab.OBSTRUCTIONS -> {
                                        val hasProfile = bridgeState.currentResult != null ||
                                            bridgeState.liveDirectHop != null ||
                                            bridgeState.isLiveProfileLoading ||
                                            bridgeState.liveProfileError != null
                                        if (hasProfile) {
                                            BridgeObstructionsSection(
                                                result = bridgeState.currentResult,
                                                selectedCandidateIndex = bridgeState.selectedCandidateIndex,
                                                selectedObstructionId = bridgeState.selectedObstructionId,
                                                txHeightMeters = bridgeState.txAntennaHeightMeters,
                                                rxHeightMeters = bridgeState.rxAntennaHeightMeters,
                                                relayHeightMeters = bridgeState.relayAntennaHeightMeters,
                                                onTxHeightChange = bridgeActions.onTxHeightChange,
                                                onRxHeightChange = bridgeActions.onRxHeightChange,
                                                onRelayHeightChange = bridgeActions.onRelayHeightChange,
                                                onSelectCandidate = bridgeActions.onSelectCandidate,
                                                onSelectObstruction = bridgeActions.onSelectObstruction,
                                                liveDirectHop = bridgeState.liveDirectHop,
                                                isLiveProfileLoading = bridgeState.isLiveProfileLoading,
                                                liveProfileError = bridgeState.liveProfileError,
                                                profileMode = bridgeState.profileMode,
                                                scrubbedProfileSample = bridgeState.scrubbedProfileSample,
                                                onSelectProfileMode = bridgeActions.onSelectProfileMode,
                                                onScrubProfileSample = bridgeActions.onScrubProfileSample,
                                                onRetryLiveProfile = bridgeActions.onRetryLiveProfile,
                                                relayPowerDbm = bridgeState.relayPowerDbm,
                                                relayAntennaGainDbi = bridgeState.relayAntennaGainDbi,
                                                relaySensitivityDbm = bridgeState.relaySensitivityDbm,
                                                onRelayPowerChange = bridgeActions.onRelayPowerChange,
                                                onRelayAntennaGainChange = bridgeActions.onRelayAntennaGainChange,
                                                onRelaySensitivityChange = bridgeActions.onRelaySensitivityChange,
                                                isLiveProfileOfflineMissing = bridgeState.isLiveProfileOfflineMissingError,
                                                onOpenOfflineMaps = onOpenOfflineMaps,
                                                onSliderDragChange = { key, isDragging ->
                                                    draggingSliders = updateDraggingSliders(draggingSliders, key, isDragging)
                                                }
                                            )
                                        } else {
                                            BridgeObstructionsEmptyPrompt(
                                                onSwitchToResults = { bridgeActions.onSelectDrawerTab(BridgeDrawerTab.RESULTS) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                WorkspaceMode.TELEMETRY, WorkspaceMode.TECH -> Unit
            }
        }
    )
}

@Composable
private fun DrawerQuickActionButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    Surface(
        onClick = onClick,
        color = if (active) accentColor.copy(alpha = 0.18f) else palette.level2MetricWell,
        shape = HorizonShapes.ControlShape,
        border = BorderStroke(
            width = if (active) 1.5.dp else 1.dp,
            color = if (active) accentColor else palette.wellBorder
        ),
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) accentColor else palette.textSecondary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                style = MaterialTheme.typography.labelSmall.tnum(),
                color = if (active) accentColor else palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
