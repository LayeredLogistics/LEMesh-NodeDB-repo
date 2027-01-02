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
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.platform.LocalView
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
import us.lemesh.nodedb.data.PublicExperienceStore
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
import us.lemesh.nodedb.data.LiveSyncStatus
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
import us.lemesh.nodedb.data.NodeMetricGroup
import us.lemesh.nodedb.data.TelemetryHistoryMerger
import us.lemesh.nodedb.data.MeshUnreadBadgeState
import us.lemesh.nodedb.data.MeshtasticWireInspector
import us.lemesh.nodedb.data.DriveTestPingInterval
import us.lemesh.nodedb.data.NodeMultiSampleAverages
import us.lemesh.nodedb.data.NodeTemplateEntity
import us.lemesh.nodedb.data.NodeTelemetryUiState
import us.lemesh.nodedb.data.NodeTriageEvaluator
import us.lemesh.nodedb.data.NodeVoltageSampleRow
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
import us.lemesh.nodedb.data.PacketTickerStore
import us.lemesh.nodedb.data.RfBenchStressState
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
import us.lemesh.nodedb.ui.state.ViewshedRangePreset
import us.lemesh.nodedb.feature.topology3d.Topology3DScreen
import us.lemesh.nodedb.ui.state.WorkspaceMode
import kotlin.math.roundToInt
import us.lemesh.nodedb.ui.theme.AccentPreset
import us.lemesh.nodedb.ui.theme.FlashIntensity
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.HorizonDimens
import us.lemesh.nodedb.ui.theme.HorizonShapes
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.ThemeMode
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
    val onRerunLos: () -> Unit = {},
    val onLosTxDragEnd: (Double, Double) -> Unit = { _, _ -> },
    val onLosRxDragEnd: (Double, Double) -> Unit = { _, _ -> },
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
    val onTxCableLossChange: (Float) -> Unit = {},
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
    val onTxCableLossChange: (Float) -> Unit = {},
    val onTxSensitivityChange: (Float) -> Unit = {},
    val onRxPowerChange: (Float) -> Unit = {},
    val onRxAntennaGainChange: (Float) -> Unit = {},
    val onRxSensitivityChange: (Float) -> Unit = {},
    val onRelayPowerChange: (Float) -> Unit = {},
    val onRelayAntennaGainChange: (Float) -> Unit = {},
    val onRelaySensitivityChange: (Float) -> Unit = {},
    val onOpacityChange: (Float) -> Unit = {},
    val onCalculateBridge: () -> Unit = {},
    val onLandOnlyChange: (Boolean) -> Unit = {},
    val onMinRelayElevationChange: (Float) -> Unit = {},
    val onMaxRoadDistanceChange: (Float) -> Unit = {},
    val onExcludeRadiusChange: (Float) -> Unit = {},
    val onExcludeCenterChange: (Double?, Double?) -> Unit = { _, _ -> },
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
    val onRetryMessage: suspend (MeshMessageEntity) -> Result<Long> = { Result.success(0L) },
    val tapbacks: Map<Long, List<us.lemesh.nodedb.data.MessageTapback>> = emptyMap(),
    val onTapback: (MeshMessageEntity, String) -> Unit = { _, _ -> }
)

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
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
    pendingOpenCommsConversationKey: String? = null,
    onConsumePendingOpenCommsConversation: (String) -> Unit = {},
    initialTopCardExpanded: Boolean = false,
    directedNeighborEdges: List<DirectedNeighborEdgeUi> = emptyList(),
    telemetryPollState: TelemetryPollUiState = TelemetryPollUiState(),
    onPollNodeTelemetry: ((Long, TelemetryPollType) -> Unit)? = null,
    onProbeNodeSignalNoiseFloor: ((Long) -> Unit)? = null,
    rangeTestState: RangeTestState = RangeTestState(),
    onStartRangeTest: ((RangeTestConfig, Boolean) -> Boolean)? = null,
    onStopRangeTest: (() -> Unit)? = null,
    localProfileSnapshot: RadioProfileSnapshot = RadioProfileSnapshot(),
    meshWaypoints: List<us.lemesh.nodedb.data.MeshWaypoint> = emptyList(),
    onRefreshLocalRadioConfigs: (suspend () -> Boolean)? = null,
    onApplyLocalRadioConfig: (suspend (org.meshtastic.proto.Config) -> Boolean)? = null,
    onApplyLocalModuleConfig: (suspend (org.meshtastic.proto.ModuleConfig) -> Boolean)? = null,
    onSetLocalOwner: (suspend (String, String) -> Boolean)? = null,
    onLocalAdminAction: (suspend (us.lemesh.nodedb.data.LocalRadioAdminAction) -> Boolean)? = null,
    onSharePhoneLocation: (suspend () -> Boolean)? = null,
    onSetLocalFixedPosition: (suspend (Double, Double) -> Boolean)? = null,
    onRemoveLocalFixedPosition: (suspend () -> Boolean)? = null,
    onConnectUsbSerial: (suspend () -> String)? = null,
    onSendWaypoint: (suspend (String, String, Double, Double, Int) -> Boolean)? = null,
    onDeleteWaypoint: ((Int) -> Unit)? = null,
    remoteAdminState: RemoteAdminUiState = RemoteAdminUiState(),
    savedRadioProfiles: List<RadioProfileEntity> = emptyList(),
    onOpenRemoteAdmin: ((MeshNode) -> Unit)? = null,
    onUpdateRemoteAdminDraft: (Config.DeviceConfig.Role?, Int?, Int?, Int?, Int?) -> Unit = { _, _, _, _, _ -> },
    onApplyRemoteAdminConfig: ((String?) -> Unit)? = null,
    onRebootRemoteAdminNode: ((String?, Int) -> Unit)? = null,
    onRefreshRemoteAdmin: (() -> Unit)? = null,
    onSetRemoteAdminOwner: ((String, String) -> Unit)? = null,
    onRequestRemoteAdminPosition: (() -> Unit)? = null,
    onRequestRemoteAdminTraceroute: (() -> Unit)? = null,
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
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    sunlightMode: Boolean = false,
    onToggleSunlightMode: () -> Unit = {},
    onSelectThemeMode: (ThemeMode) -> Unit = {},
    accentPreset: AccentPreset = AccentPreset.CYAN,
    onSelectAccentPreset: (AccentPreset) -> Unit = {},
    oledBlack: Boolean = false,
    onToggleOledBlack: () -> Unit = {},
    autoPairMapWithTheme: Boolean = true,
    onToggleAutoPairMapWithTheme: () -> Unit = {},
    flashIntensity: FlashIntensity = FlashIntensity.FULL,
    onSelectFlashIntensity: (FlashIntensity) -> Unit = {},
    autoShowTraceroutePopup: Boolean = true,
    onToggleAutoShowTraceroutePopup: () -> Unit = {},
    vibrateOnTraceroute: Boolean = true,
    onToggleVibrateOnTraceroute: () -> Unit = {},
    fullMapTracerouteNonce: Long = 0L,
    fallbackOriginGps: Pair<Double, Double>? = null,
    outreachContactConfig: OutreachContactConfig = OutreachContactConfig(),
    onUpdateOutreachContactConfig: (OutreachContactConfig) -> Unit = {},
    brandingConfig: us.lemesh.nodedb.data.BrandingConfig = us.lemesh.nodedb.data.BrandingConfig(),
    onUpdateBrandingConfig: (us.lemesh.nodedb.data.BrandingConfig) -> Unit = {},
    onEnableDeveloperMode: () -> Unit = {},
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
    onToggleActive24hOnly: () -> Unit = {},
    onToggleSurveyTrailRecording: () -> Unit = {},
    voltageHistory6hByNodeNum: Map<Int, List<NodeVoltageSampleRow>> = emptyMap(),
    driveTestPingInterval: DriveTestPingInterval = DriveTestPingInterval.PASSIVE,
    onSelectDriveTestPingInterval: (DriveTestPingInterval) -> Unit = {},
    onSelectDriveTestTargetNode: (Long?) -> Unit = {},
    onToggleDriveTestPlotOnMap: (Boolean) -> Unit = {},
    rfBenchStressState: RfBenchStressState = RfBenchStressState(),
    onSelectRfBenchTargetNode: (Long?) -> Unit = {},
    onSelectRfBenchBurstCount: (Int) -> Unit = {},
    onStartRfBenchBurstTest: () -> Unit = {},
    onAbortRfBenchBurstTest: () -> Unit = {},
    networkState: us.lemesh.nodedb.network.LemNetworkUiState = us.lemesh.nodedb.network.LemNetworkUiState(),
    onSaveNetworkCredentials: (String, String) -> Unit = { _, _ -> },
    onTestNetworkConnection: (String, String) -> Unit = { _, _ -> },
    onSignOutNetwork: () -> Unit = {},
    onDismissNetworkPrompt: () -> Unit = {},
    onUpdateNetworkPrefs: ((us.lemesh.nodedb.network.LemNetworkPrefsState) -> us.lemesh.nodedb.network.LemNetworkPrefsState) -> Unit = {},
    onCoverageBoundsChange: (Double, Double, Double, Double) -> Unit = { _, _, _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val sheets = remember { WorkspaceSheetFlags() }
    val packetTickerStore = remember { PacketTickerStore(context) }
    var packetTickerEnabled by remember { mutableStateOf(packetTickerStore.isEnabled()) }
    var showNodeDirectorySheet by rememberSaveableBoolean("showNodeDirectorySheet", false)
    var directorySelectionForTelemetry by rememberSaveableBoolean("directorySelectionForTelemetry", false)
    var directoryInitialQuickFilter by rememberSaveableEnum("directoryInitialQuickFilter", DirectoryQuickFilter.ALL)
    var showTracerouteHistorySheet by rememberSaveableBoolean("showTracerouteHistorySheet", false)
    var showTopology3d by rememberSaveableBoolean("showTopology3d", false)
    var showTraceroutesLayer by rememberSaveableBoolean("showTraceroutesLayer", false)
    var nodeSheetExpanded by rememberSaveableBoolean("nodeSheetExpanded", false)
    var appTabId by rememberSaveableString("appTabId", HorizonAppTab.MAP.id)
    val appTab = HorizonAppTab.fromId(appTabId)
    var showNotificationsInbox by rememberSaveableBoolean("showNotificationsInbox", false)
    var showBridgeExportSheet by rememberSaveableBoolean("showBridgeExportSheet", false)
    var exportingTracerouteRecord by remember { mutableStateOf<TracerouteRecordEntity?>(null) }
    var editingStudyEndpointRole by rememberSaveableNullableString("editingStudyEndpointRole", null)
    var outreachTargetNode by remember { mutableStateOf<MeshNode?>(null) }
    var remoteAdminInitialTab by remember { mutableIntStateOf(0) }
    var remoteAdminTargetNode by remember { mutableStateOf<MeshNode?>(null) }
    var commsInitialTab by remember { mutableStateOf(CommsThreadTab.CHANNELS) }
    var commsInitialChannelIndex by remember { mutableIntStateOf(0) }
    var commsInitialDmPeerNodeNum by remember { mutableStateOf<Long?>(null) }
    var telemetryStatsNodeNum by rememberSaveableNullableInt("telemetryStatsNodeNum", null)
    val nodeDetailNav = remember { NodeDetailNavState() }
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
    var isNodeInspectorOpen by rememberSaveableBoolean("isNodeInspectorOpen", false)
    var inspectorFallbackNode by remember { mutableStateOf<MeshNode?>(null) }
    var isContextMenuExpanded by remember { mutableStateOf(false) }
    var showMapStyleGridPopover by remember { mutableStateOf(false) }
    var showMapLayersPopover by remember { mutableStateOf(false) }
    var drawerDetent by rememberSaveableEnum("drawerDetent", TacticalDrawerDetent.PEEK)
    var drawerVisibleHeightDp by remember { mutableStateOf(0.dp) }
    var fitTracerouteRequestId by remember { mutableLongStateOf(0L) }
    var traceroutePathFilter by rememberSaveableEnum("traceroutePathFilter", TraceroutePathFilter.BOTH)
    var activeMapView by remember { mutableStateOf<MapView?>(null) }

    LaunchedEffect(activeMode) {
        if (activeMode !in setOf(WorkspaceMode.VIEWSHED, WorkspaceMode.BRIDGE)) {
            drawerVisibleHeightDp = 0.dp
        }
    }
    var rfPlacementPaused by remember { mutableStateOf(false) }
    LaunchedEffect(activeMode, meshState.isLosMode) {
        rfPlacementPaused = false
    }
    LaunchedEffect(
        activeMode,
        rfPlacementPaused,
        viewshedRangePreset,
        viewshedState.hasTxSet,
        viewshedState.hasRxSet,
        viewshedState.placementMode,
        bridgeState.hasTxSet,
        bridgeState.hasRxSet,
        bridgeState.placementMode,
        lidarState.hasTxSet,
        lidarState.placementMode
    ) {
        if (rfPlacementPaused) return@LaunchedEffect
        when (activeMode) {
            WorkspaceMode.VIEWSHED -> {
                if (viewshedRangePreset.isLidar) {
                    if (!lidarState.hasTxSet && lidarState.placementMode == PinPlacementMode.NONE) {
                        lidarActions.onTogglePlacementMode(PinPlacementMode.PLACE_TX)
                    }
                } else if (viewshedState.placementMode == PinPlacementMode.NONE) {
                    when {
                        !viewshedState.hasTxSet -> viewshedActions.onTogglePlacementMode(PinPlacementMode.PLACE_TX)
                        !viewshedState.hasRxSet -> viewshedActions.onTogglePlacementMode(PinPlacementMode.PLACE_RX)
                    }
                }
            }
            WorkspaceMode.BRIDGE -> if (bridgeState.placementMode == PinPlacementMode.NONE) {
                when {
                    !bridgeState.hasTxSet -> bridgeActions.onTogglePlacementMode(PinPlacementMode.PLACE_TX)
                    !bridgeState.hasRxSet -> bridgeActions.onTogglePlacementMode(PinPlacementMode.PLACE_RX)
                }
            }
            else -> Unit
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
    var cameraFollowMode by rememberSaveableEnum("cameraFollowMode", CameraFollowMode.FREE_PAN)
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

    var pendingGpxExportText by remember { mutableStateOf<String?>(null) }
    val breadcrumbsExportEmptyMsg = stringResource(R.string.menu_breadcrumbs_export_empty)
    val breadcrumbsExportSavedMsg = stringResource(R.string.menu_breadcrumbs_export_saved)
    val gpxExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/gpx+xml")
    ) { uri ->
        val content = pendingGpxExportText
        pendingGpxExportText = null
        if (uri != null && content != null) {
            coroutineScope.launch {
                val res = MapExportEngine.writeBytesToUri(context, uri, content.toByteArray(Charsets.UTF_8))
                snackbarHostState.showSnackbar(
                    if (res.isSuccess) breadcrumbsExportSavedMsg else "Failed to export GPX"
                )
            }
        }
    }

    val displayAllNodes = remember(meshState.allNodes, liveTravelTelemetry) {
        LiveTravelTracker.applyLiveTravelToDisplayNodes(meshState.allNodes, liveTravelTelemetry)
    }
    val nodeAlertInbox = remember(displayAllNodes, voltageHistory6hByNodeNum, bleLiveNodeLastHeardMs) {
        NodeTriageEvaluator.evaluate(
            nodes = displayAllNodes,
            voltageHistory6hByNodeNum = voltageHistory6hByNodeNum,
            liveHeardMsByNodeNum = bleLiveNodeLastHeardMs
        )
    }
    val selectedNavTab = when {
        activeMode == WorkspaceMode.TELEMETRY -> HorizonAppTab.NODES
        activeMode == WorkspaceMode.OPS -> HorizonAppTab.TOOLS
        activeMode == WorkspaceMode.VIEWSHED || activeMode == WorkspaceMode.BRIDGE -> HorizonAppTab.MAP
        else -> appTab
    }
    val selectAppTab: (HorizonAppTab) -> Unit = { tab ->
        inspectedRfNode = null
        showNotificationsInbox = false
        appTabId = tab.id
        if (tab == HorizonAppTab.MAP && (activeMode == WorkspaceMode.TELEMETRY || activeMode == WorkspaceMode.OPS)) {
            onSwitchMode(WorkspaceMode.MESH)
        } else if (tab != HorizonAppTab.MAP && tab != HorizonAppTab.TOOLS &&
            (activeMode == WorkspaceMode.TELEMETRY || activeMode == WorkspaceMode.OPS ||
                activeMode == WorkspaceMode.VIEWSHED || activeMode == WorkspaceMode.BRIDGE)
        ) {
            onSwitchMode(WorkspaceMode.MESH)
        } else if (tab == HorizonAppTab.TOOLS) {
            if (activeMode != WorkspaceMode.MESH) onSwitchMode(WorkspaceMode.MESH)
        }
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
        (if (meshState.active24hOnly) 1 else 0) +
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
            meshState.active24hOnly ||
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
        appTabId = HorizonAppTab.MAP.id
        inspectorFallbackNode = node
        meshActions.onSelectNode(node)
        nodeSheetExpanded = true
        isNodeInspectorOpen = true
    }

    val dismissNodeInspector: () -> Unit = {
        isNodeInspectorOpen = false
        nodeSheetExpanded = false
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
        directoryInitialQuickFilter = DirectoryQuickFilter.ALL
        sheets.showMeshCommsSheet = false
        appTabId = HorizonAppTab.MAP.id
        showNotificationsInbox = false
        showTracerouteHistorySheet = false
        isContextMenuExpanded = false
        sheets.showLiveSyncSheet = false
        sheets.showPacketFirehoseSheet = false
        sheets.showRemoteAdminSheet = false
        sheets.showExportDialog = false
        sheets.showOutreachExportSheet = false
        sheets.showOutreachSettingsSheet = false
        sheets.showOfflineMapsDialog = false
        showBridgeExportSheet = false
        sheets.showMapToolsSheet = false
        sheets.showFiltersSheet = false
        sheets.showSavedLayersSheet = false
        sheets.showSaveLayerDialog = false
        sheets.showConfirmRangeTestDialog = false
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

    LaunchedEffect(pendingOpenCommsConversationKey) {
        val convKey = pendingOpenCommsConversationKey ?: return@LaunchedEffect
        val dmPeer = MeshMessageEntity.parseDmPeerNodeNum(convKey)
        if (dmPeer != null) {
            commsInitialTab = CommsThreadTab.DIRECT
            commsInitialDmPeerNodeNum = dmPeer
        } else {
            commsInitialTab = CommsThreadTab.CHANNELS
            commsInitialChannelIndex = MeshMessageEntity.parseChannelIndex(convKey) ?: 0
        }
        isContextMenuExpanded = false
        showNodeDirectorySheet = false
        sheets.showPacketFirehoseSheet = false
        sheets.showLiveSyncSheet = false
        showTracerouteHistorySheet = false
        sheets.showMeshCommsSheet = false
        appTabId = HorizonAppTab.CHATS.id
        onConsumePendingOpenCommsConversation(convKey)
    }

    val openRemoteAdminSheetForNode: (MeshNode?) -> Unit = { node ->
        remoteAdminTargetNode = node
        if (node != null) {
            onOpenRemoteAdmin?.invoke(node)
            remoteAdminInitialTab = 0
        } else {
            remoteAdminInitialTab = 1
        }
        sheets.showRemoteAdminSheet = true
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
                WorkspaceMode.MESH, WorkspaceMode.TELEMETRY, WorkspaceMode.OPS -> null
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
        nodeDetailNav.deepDiveGroupId != null ||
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
        activeMode != WorkspaceMode.MESH ||
        showTopology3d ||
        appTab != HorizonAppTab.MAP ||
        showNotificationsInbox

    val imeBackView = LocalView.current
    val hideImeForBack = rememberHideImeAction()
    HideImeOnBackHandler()
    BackHandler(enabled = canHandleCustomBack) {
        if (imeBackView.isImeVisibleNow()) {
            hideImeForBack()
            return@BackHandler
        }
        when {
            nodeDetailNav.deepDiveGroupId != null -> nodeDetailNav.closeDeepDive()
            showTopology3d -> showTopology3d = false
            isContextMenuExpanded -> isContextMenuExpanded = false
            showMapStyleGridPopover -> showMapStyleGridPopover = false
            showMapLayersPopover -> showMapLayersPopover = false
            selectedDriveTestPoint != null -> selectedDriveTestPoint = null
            isNodeInspectorOpen -> dismissNodeInspector()
            showNotificationsInbox -> showNotificationsInbox = false
            showAlignmentHud -> showAlignmentHud = false
            meshState.editingDraft != null -> meshActions.onDismissNodeEditor()
            activeMode == WorkspaceMode.MESH && spiderfiedState != null -> onClearSpiderfy()
            activeMode == WorkspaceMode.MESH && meshState.selectedNode != null -> meshActions.onSelectNode(null)
            activeMode == WorkspaceMode.MESH && meshState.isAddNodeMode -> meshActions.onToggleAddNodeMode()
            activeMode == WorkspaceMode.MESH && meshState.isLosMode -> meshActions.onToggleLosMode()
            activeMode == WorkspaceMode.MESH && meshState.isMeasureMode -> meshActions.onToggleMeasureMode()
            activeMode == WorkspaceMode.TELEMETRY -> {
                onSwitchMode(WorkspaceMode.MESH)
                appTabId = HorizonAppTab.NODES.id
            }
            activeMode == WorkspaceMode.OPS -> {
                onSwitchMode(WorkspaceMode.MESH)
                appTabId = HorizonAppTab.TOOLS.id
            }
            activeMode != WorkspaceMode.MESH -> onSwitchMode(WorkspaceMode.MESH)
            appTab != HorizonAppTab.MAP -> appTabId = HorizonAppTab.MAP.id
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
                WorkspaceMode.TELEMETRY, WorkspaceMode.OPS -> PinPlacementMode.NONE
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
                        WorkspaceMode.TELEMETRY, WorkspaceMode.OPS -> Unit
                    }
                } else {
                    if (gpsNode != null) {
                        if (mode == WorkspaceMode.MESH) {
                            if (!mState.isLosMode && !mState.isMeasureMode) {
                                inspectorFallbackNode = gpsNode
                                nodeSheetExpanded = false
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
                meshWaypoints = meshWaypoints,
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
                    WorkspaceMode.MESH, WorkspaceMode.TELEMETRY, WorkspaceMode.OPS -> vState.overlayOpacity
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
                    WorkspaceMode.MESH, WorkspaceMode.TELEMETRY, WorkspaceMode.OPS -> false
                },
                isRxLocked = when (mode) {
                    WorkspaceMode.VIEWSHED -> if (rangePreset.isLidar) false else vState.rxConfigLocked
                    WorkspaceMode.BRIDGE -> bState.rxConfigLocked
                    WorkspaceMode.MESH, WorkspaceMode.TELEMETRY, WorkspaceMode.OPS -> false
                },
                lidarTxLat = lState.txLat,
                lidarTxLon = lState.txLon,
                lidarRadiusMeters = lState.radiusMeters,
                lidarResult = lState.currentResult,
                surveyTrailPoints = props.surveyTrailPoints,
                communityCoverageCells = props.communityCoverageCells,
                showCommunityCoverage = props.showCommunityCoverage,
                plotDriveTestOnMap = props.plotDriveTestOnMap,
                pinnedGpsTrackPoints = props.pinnedGpsTrackPoints,
                activeTraceroute = props.activeTraceroute,
                showTracerouteOverlays = props.showTracerouteOverlays,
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
                            nodeSheetExpanded = false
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
                            nodeSheetExpanded = false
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
                        WorkspaceMode.MESH -> if (mState.isLosMode) curMeshActions.onLosTxDragEnd(lat, lon)
                        WorkspaceMode.TELEMETRY, WorkspaceMode.OPS -> Unit
                    }
                },
                onRxDragEnd = { lat, lon ->
                    when (mode) {
                        WorkspaceMode.VIEWSHED -> if (!rangePreset.isLidar) {
                            curViewshedActions.onRxDragEnd(lat, lon)
                        }
                        WorkspaceMode.BRIDGE -> curBridgeActions.onRxDragEnd(lat, lon)
                        WorkspaceMode.MESH -> if (mState.isLosMode) curMeshActions.onLosRxDragEnd(lat, lon)
                        WorkspaceMode.TELEMETRY, WorkspaceMode.OPS -> Unit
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
                            WorkspaceMode.TELEMETRY, WorkspaceMode.OPS -> null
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
                onVisibleBoundsChange = props.onVisibleBoundsChange,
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
            .background(HorizonColors.backdrop)
    ) {
        val adaptive = rememberHorizonAdaptiveInfo(maxWidth = maxWidth, maxHeight = maxHeight)
        val isWideScreen = adaptive.useNavRail
        val useTwoPane = adaptive.useTwoPane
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
                onOpenFilters = { sheets.showFiltersSheet = true },
                onOpenLayers = { sheets.showSavedLayersSheet = true },
                onLoadJsonClick = meshActions.onLoadJsonClick,
                onToggleAddNodeMode = meshActions.onToggleAddNodeMode,
                onResetAllFilters = meshActions.onResetAllFilters,
                onCancelAggregateCompute = meshActions.onCancelAggregateCoverageCompute,
                onDismissMeshError = meshActions.onDismissError,
                onDismissAggregateError = meshActions.onDismissAggregateCoverageError,
                onToggleViewshedPlacementMode = viewshedActions.onTogglePlacementMode,
                onDisarmViewshedPlacementMode = {
                    rfPlacementPaused = true
                    viewshedActions.onDisarmPlacementMode()
                    bridgeActions.onDisarmPlacementMode()
                    lidarActions.onDisarmPlacementMode()
                },
                onSwapViewshedTxRx = viewshedActions.onSwapTxRx,
                onClearViewshedPins = viewshedActions.onClearAllAndStartFresh,
                onDismissViewshedError = viewshedActions.onDismissError,
                onToggleBridgePlacementMode = bridgeActions.onTogglePlacementMode,
                onDisarmBridgePlacementMode = {
                    rfPlacementPaused = true
                    viewshedActions.onDisarmPlacementMode()
                    bridgeActions.onDisarmPlacementMode()
                    lidarActions.onDisarmPlacementMode()
                },
                onSwapBridgeTxRx = bridgeActions.onSwapTxRx,
                onClearBridgePins = bridgeActions.onResetAll,
                onDismissBridgeError = bridgeActions.onDismissError,
                onDismissBridgeObstructionCallout = { bridgeActions.onSelectObstruction(null) },
                onToggleLidarPlacementMode = lidarActions.onTogglePlacementMode,
                onDisarmLidarPlacementMode = {
                    rfPlacementPaused = true
                    lidarActions.onDisarmPlacementMode()
                },
                onClearLidarPins = lidarActions.onResetPins,
                onDismissLidarError = lidarActions.onDismissError,
                offlineDemState = offlineDemState,
                onOpenOfflineMaps = { sheets.showOfflineMapsDialog = true },
                liveSyncStatus = liveSyncState.status,
                liveSyncTransport = liveSyncState.config.transport,
                bleSyncState = bleSyncState,
                onOpenLiveSync = { sheets.showLiveSyncSheet = true },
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
                    sheets.showMeshCommsSheet = false
                    appTabId = HorizonAppTab.CHATS.id
                },
                onOpenNodeDirectory = {
                    directorySelectionForTelemetry = false
                    directoryInitialQuickFilter = DirectoryQuickFilter.ALL
                    showNodeDirectorySheet = false
                    appTabId = HorizonAppTab.NODES.id
                },
                activeStudySession = activeStudySession,
                onEditStudyTx = { editingStudyEndpointRole = "TX" },
                onEditStudyRx = { editingStudyEndpointRole = "RX" },
                contextMenuContent = null,
                isWideScreen = isWideScreen,
                initialTopCardExpanded = initialTopCardExpanded,
                packetFirehose = packetFirehose,
                lastPacketTimestampMs = lastPacketTimestampMs,
                onOpenPacketFirehose = {
                    isContextMenuExpanded = false
                    sheets.showPacketFirehoseSheet = true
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
                renderHeaderChrome = renderHeader && (activeMode != WorkspaceMode.MESH || packetTickerEnabled),
                renderFloatingContent = renderFloating,
                showPacketTicker = packetTickerEnabled,
                showCommandBar = activeMode != WorkspaceMode.MESH,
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
                    activeMode in setOf(WorkspaceMode.VIEWSHED, WorkspaceMode.BRIDGE)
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
                if (showNotificationsInbox) {
                    HorizonNotificationsInbox(
                        alerts = nodeAlertInbox,
                        onInspectNode = { node ->
                            showNotificationsInbox = false
                            openInspectorForNode(node)
                        },
                        onDismiss = { showNotificationsInbox = false }
                    )
                } else if (activeMode != WorkspaceMode.TELEMETRY &&
                    activeMode != WorkspaceMode.OPS &&
                    appTab != HorizonAppTab.MAP
                ) {
                    when (appTab) {
                        HorizonAppTab.CHATS -> HorizonChatsTab(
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
                            tapbacks = commsActions.tapbacks,
                            onTapback = commsActions.onTapback,
                            useTwoPane = useTwoPane
                        )
                        HorizonAppTab.NODES -> HorizonNodesTab(
                            allNodes = displayAllNodes,
                            selfNode = meshState.selfNode,
                            bleSyncState = bleSyncState,
                            bleLiveNodeLastHeardMs = bleLiveNodeLastHeardMs,
                            liveTravelTelemetry = liveTravelTelemetry,
                            viewshedState = viewshedState,
                            bridgeState = bridgeState,
                            nodeMultiSampleAverages = nodeMultiSampleAverages,
                            tracerouteCooldownSec = tracerouteCooldownSec,
                            onToggleFavorite = meshActions.onToggleNodeFavorite,
                            onMapAction = { node ->
                                appTabId = HorizonAppTab.MAP.id
                                if (activeMode != WorkspaceMode.MESH) onSwitchMode(WorkspaceMode.MESH)
                                if (node.hasValidGps) meshActions.onCenterOnNode(node)
                                openInspectorForNode(node)
                            },
                            onSetTxAction = { node ->
                                if (node.isConfigLocked || !node.hasValidGps) false
                                else {
                                    meshActions.onAssignViewshedFromNode(node)
                                    meshActions.onAssignBridgeA(node)
                                    true
                                }
                            },
                            onSetRxAction = { node ->
                                if (node.isConfigLocked || !node.hasValidGps) false
                                else {
                                    meshActions.onAssignViewshedRx(node)
                                    meshActions.onAssignBridgeB(node)
                                    true
                                }
                            },
                            onDmAction = { node ->
                                val peerNum = resolveDirectoryNumericId(node)
                                if (peerNum != null && peerNum > 0L) {
                                    commsInitialTab = CommsThreadTab.DIRECT
                                    commsInitialDmPeerNodeNum = peerNum
                                    appTabId = HorizonAppTab.CHATS.id
                                }
                            },
                            onStatsAction = { node ->
                                val targetNum = resolveDirectoryNumericId(node)?.toInt()
                                if (targetNum != null && targetNum != 0) {
                                    telemetryStatsNodeNum = targetNum
                                    nodeDetailNav.telemetryAllowNodeSwitch = false
                                    onSelectTelemetryNodeNum(targetNum)
                                    onSwitchMode(WorkspaceMode.TELEMETRY)
                                }
                            },
                            onTracerouteAction = { node ->
                                val probe = onRequestTracerouteProbe
                                if (probe != null) probe(node) else {
                                    val targetNum = resolveDirectoryNumericId(node)?.toInt()
                                    if (targetNum != null && targetNum != 0) onSendTraceroute(targetNum)
                                }
                            },
                            onPollTelemetryAction = if (onPollNodeTelemetry != null) {
                                { node: MeshNode, pollType: TelemetryPollType ->
                                    val targetNum = resolveDirectoryNumericId(node)
                                    if (targetNum != null && targetNum > 0L) onPollNodeTelemetry(targetNum, pollType)
                                }
                            } else null,
                            onRemoteAdminAction = { node -> openRemoteAdminSheetForNode(node) },
                            showAdvancedDetails = rememberPublicExperienceController().state.showAdvancedDetails,
                            useTwoPane = useTwoPane
                        )
                        HorizonAppTab.NETWORK -> HorizonNetworkTab(
                            nodeCount = meshState.totalCount,
                            liveSyncState = liveSyncState,
                            mqttSynced = liveSyncState.status == LiveSyncStatus.CONNECTED ||
                                networkState.status == us.lemesh.nodedb.network.LemConnectionStatus.CONNECTED,
                            onOpenLiveSync = { sheets.showLiveSyncSheet = true },
                            networkState = networkState,
                            onOpenNetworkSettings = { sheets.showNetworkSettings = true },
                            networkUplinkOptIn = rememberPublicExperienceController().state.networkUplinkOptIn,
                            packetTickerEnabled = packetTickerEnabled,
                            onPacketTickerEnabledChange = { enabled ->
                                packetTickerStore.setEnabled(enabled)
                                packetTickerEnabled = enabled
                            },
                            radioLabel = bleSyncState.connectedShortName?.let { "Radio $it connected" }
                                ?: if (bleSyncState.status == BleConnectionStatus.CONNECTED) "Radio connected" else "Radio offline",
                            neighborLinkCount = directedNeighborEdges.size,
                            useTwoPane = useTwoPane
                        )
                        HorizonAppTab.TOOLS -> HorizonToolsHub(
                            showAdvancedDetails = brandingConfig.developerModeEnabled,
                            useTwoPane = useTwoPane,
                            onOpenTool = { toolId ->
                                when (toolId) {
                                    "los" -> {
                                        appTabId = HorizonAppTab.MAP.id
                                        if (activeMode != WorkspaceMode.MESH) onSwitchMode(WorkspaceMode.MESH)
                                        if (!meshState.isLosMode) meshActions.onToggleLosMode()
                                    }
                                    "viewshed", "heatmap" -> {
                                        appTabId = HorizonAppTab.MAP.id
                                        onSwitchMode(WorkspaceMode.VIEWSHED)
                                    }
                                    "bridge" -> {
                                        appTabId = HorizonAppTab.MAP.id
                                        onSwitchMode(WorkspaceMode.BRIDGE)
                                    }
                                    "antenna" -> {
                                        appTabId = HorizonAppTab.MAP.id
                                        if (activeMode != WorkspaceMode.MESH) onSwitchMode(WorkspaceMode.MESH)
                                        showAlignmentHud = true
                                    }
                                    "field", "survey", "breadcrumbs" -> onSwitchMode(WorkspaceMode.OPS)
                                    "range" -> sheets.showConfirmRangeTestDialog = true
                                    "traceroute" -> {
                                        appTabId = HorizonAppTab.MAP.id
                                        if (activeMode != WorkspaceMode.MESH) onSwitchMode(WorkspaceMode.MESH)
                                        showTracerouteHistorySheet = true
                                    }
                                    "firehose" -> sheets.showPacketFirehoseSheet = true
                                    "admin" -> openRemoteAdminSheetForNode(null)
                                    "lidar" -> {
                                        appTabId = HorizonAppTab.MAP.id
                                        onSelectViewshedRangePreset(ViewshedRangePreset.LIDAR_2KM)
                                        onSwitchMode(WorkspaceMode.VIEWSHED)
                                    }
                                    "exports" -> sheets.showExportDialog = true
                                    "telemetry" -> {
                                        nodeDetailNav.telemetryAllowNodeSwitch = true
                                        onSwitchMode(WorkspaceMode.TELEMETRY)
                                    }
                                    "waypoints" -> sheets.showWaypointSheet = true
                                    "settings" -> isContextMenuExpanded = true
                                    "topology" -> {
                                        appTabId = HorizonAppTab.MAP.id
                                        if (activeMode != WorkspaceMode.MESH) onSwitchMode(WorkspaceMode.MESH)
                                        showTopology3d = true
                                    }
                                }
                            }
                        )
                        HorizonAppTab.MAP -> Unit
                    }
                } else if (activeMode == WorkspaceMode.TELEMETRY) {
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
                    var compareTelemetryNodeNum by remember { mutableStateOf<Int?>(null) }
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
                    val compareSamplesFlow = remember(telemetryHistoryRepository, compareTelemetryNodeNum, telemetryTimeframe) {
                        if (telemetryHistoryRepository != null && compareTelemetryNodeNum != null) {
                            telemetryHistoryRepository.observeTelemetrySamples(compareTelemetryNodeNum!!, telemetryTimeframe)
                        } else {
                            flowOf(emptyList())
                        }
                    }
                    val statsSamples by samplesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
                    val compareSamples by compareSamplesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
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

                    val mergedStatsHistory = rememberMergedNodeTelemetryHistory(
                        activeStatsMeshNode,
                        telemetryTimeframe
                    )
                    val chartSamples = remember(effectiveSamples, mergedStatsHistory) {
                        if (mergedStatsHistory.isNotEmpty()) {
                            TelemetryHistoryMerger.merge(effectiveSamples, mergedStatsHistory)
                        } else {
                            effectiveSamples
                        }
                    }

                    NodeTelemetryStatsScreen(
                        nodeOptions = telemetryNodeOptions,
                        selectedNodeNum = activeStatsNodeNum,
                        timeframe = telemetryTimeframe,
                        samples = chartSamples,
                        compareSamples = compareSamples,
                        onSelectCompareNodeNum = { compareTelemetryNodeNum = it },
                        allNodeSamples = if (allTelemetrySamplesForSelectedNode.isNotEmpty()) {
                            TelemetryHistoryMerger.merge(allTelemetrySamplesForSelectedNode, chartSamples)
                        } else {
                            chartSamples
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
                        onSwitchNodeClick = if (nodeDetailNav.telemetryAllowNodeSwitch) {
                            {
                                directorySelectionForTelemetry = true
                                directoryInitialQuickFilter = DirectoryQuickFilter.ALL
                                showNodeDirectorySheet = true
                            }
                        } else null,
                        allowNodeSwitch = nodeDetailNav.telemetryAllowNodeSwitch,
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
                            sheets.showMeshCommsSheet = false
                            appTabId = HorizonAppTab.CHATS.id
                        },
                        totalNodeCount = meshState.totalCount,
                        onOpenNodeDirectory = {
                            directorySelectionForTelemetry = false
                            directoryInitialQuickFilter = DirectoryQuickFilter.ALL
                            showNodeDirectorySheet = false
                            onSwitchMode(WorkspaceMode.MESH)
                            appTabId = HorizonAppTab.NODES.id
                        },
                        applySystemBarPadding = isWideScreen,
                        applyTopSystemBarPadding = true,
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
                    if (activeMode == WorkspaceMode.OPS) {
                        val preselectedBenchNodeNum = (meshState.selectedNode ?: inspectorFallbackNode)?.let { n ->
                            n.num ?: n.id.removePrefix("!").toLongOrNull(16)
                        }
                        OpsTabScreen(
                            allNodes = displayAllNodes,
                            bleSyncState = bleSyncState,
                            voltageHistory6hByNodeNum = voltageHistory6hByNodeNum,
                            bleLiveNodeLastHeardMs = bleLiveNodeLastHeardMs,
                            surveyTrailState = surveyTrailState,
                            liveTravelTelemetry = liveTravelTelemetry,
                            packetFirehose = packetFirehose,
                            driveTestPingInterval = driveTestPingInterval,
                            onToggleDriveTest = onToggleSurveyTrailRecording,
                            onSelectDriveTestTargetNodeNum = onSelectDriveTestTargetNode,
                            onToggleDriveTestPlotOnMap = onToggleDriveTestPlotOnMap,
                            onSelectDriveTestPingInterval = onSelectDriveTestPingInterval,
                            onClearDriveTestTrail = onClearDriveTestTrail,
                            rfBenchStressState = rfBenchStressState,
                            preselectedBenchTargetNodeNum = preselectedBenchNodeNum,
                            onSelectRfBenchTargetNode = onSelectRfBenchTargetNode,
                            onSelectRfBenchBurstCount = onSelectRfBenchBurstCount,
                            onStartRfBenchBurstTest = { onStartRfBenchBurstTest() },
                            onAbortRfBenchBurstTest = onAbortRfBenchBurstTest,
                            onInspectNode = openInspectorForNode,
                            onShowMessage = { msg ->
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar(msg)
                                }
                            },
                            topContentPadding = topHudHeightDp,
                            applyTopSystemBarPadding = isWideScreen,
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
                                communityCoverageCells = networkState.coverageCells,
                                showCommunityCoverage = networkState.prefs.showCommunityCoverage,
                                plotDriveTestOnMap = surveyTrailState.plotOnMap,
                                pinnedGpsTrackPoints = pinnedGpsTrackPoints,
                                activeTraceroute = activeTraceroute,
                                showTracerouteOverlays = activeTraceroute != null,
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
                                onVisibleBoundsChange = onCoverageBoundsChange,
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

                        if (showTopology3d) {
                            Topology3DScreen(
                                nodes = displayAllNodes,
                                neighborEdges = directedNeighborEdges,
                                tracerouteHistory = tracerouteHistoryRecords,
                                viewportState = viewportState,
                                modemPreset = connectedRadioRfProfile.modemPreset,
                                viewshed = viewshedState.currentResult,
                                onClose = { showTopology3d = false },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .zIndex(30f)
                            )
                        }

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

                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .then(if (isWideScreen) Modifier.navigationBarsPadding() else Modifier)
                                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.End))
                                .padding(end = 12.dp, bottom = animatedControlsBottomPadding)
                                .zIndex(15f)
                                .testTag("map_right_control_stack"),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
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
                        )
                        }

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

                        if (showMapLayersPopover && useTwoPane) {
                            Surface(
                                color = LocalTacticalPalette.current.level0Backdrop,
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .width(360.dp)
                                    .fillMaxHeight()
                                    .zIndex(18f)
                                    .testTag("map_layers_side_panel")
                            ) {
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
                                            sheets.showConfirmRangeTestDialog = true
                                        }
                                    },
                                    isTerrainGridEnabled = meshState.isTerrainGridEnabled,
                                    onToggleTerrainGrid = meshActions.onToggleTerrainGrid,
                                    isCommunityCoverageEnabled = networkState.prefs.showCommunityCoverage,
                                    onToggleCommunityCoverage = {
                                        onUpdateNetworkPrefs { it.copy(showCommunityCoverage = !it.showCommunityCoverage) }
                                    },
                                    locationTrackingMode = locationTrackingMode,
                                    onSelectLocationTrackingMode = onSelectLocationTrackingMode,
                                    showZoomButtons = showZoomButtons,
                                    onToggleShowZoomButtons = onToggleShowZoomButtons,
                                    showRfSightlines = meshState.showRfSightlines,
                                    onToggleRfSightlines = meshActions.onToggleRfSightlines,
                                    showTraceroutesLayer = showTraceroutesLayer,
                                    onToggleTraceroutesLayer = { showTraceroutesLayer = !showTraceroutesLayer },
                                    onOpenMapStyle = {
                                        showMapLayersPopover = false
                                        showMapStyleGridPopover = true
                                    },
                                    onOpenTopology3d = {
                                        showMapLayersPopover = false
                                        showTopology3d = true
                                    },
                                    onOpenSavedRfLayers = {
                                        showMapLayersPopover = false
                                        sheets.showSavedLayersSheet = true
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        } else if (showMapLayersPopover) {
                            HorizonModalBottomSheet(
                                onDismissRequest = { showMapLayersPopover = false },
                                sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
                                containerColor = LocalTacticalPalette.current.level0Backdrop,
                                modifier = Modifier.testTag("map_layers_bottom_sheet")
                            ) {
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
                                            sheets.showConfirmRangeTestDialog = true
                                        }
                                    },
                                    isTerrainGridEnabled = meshState.isTerrainGridEnabled,
                                    onToggleTerrainGrid = meshActions.onToggleTerrainGrid,
                                    isCommunityCoverageEnabled = networkState.prefs.showCommunityCoverage,
                                    onToggleCommunityCoverage = {
                                        onUpdateNetworkPrefs { it.copy(showCommunityCoverage = !it.showCommunityCoverage) }
                                    },
                                    locationTrackingMode = locationTrackingMode,
                                    onSelectLocationTrackingMode = onSelectLocationTrackingMode,
                                    showZoomButtons = showZoomButtons,
                                    onToggleShowZoomButtons = onToggleShowZoomButtons,
                                    showRfSightlines = meshState.showRfSightlines,
                                    onToggleRfSightlines = meshActions.onToggleRfSightlines,
                                    showTraceroutesLayer = showTraceroutesLayer,
                                    onToggleTraceroutesLayer = { showTraceroutesLayer = !showTraceroutesLayer },
                                    onOpenMapStyle = {
                                        showMapLayersPopover = false
                                        showMapStyleGridPopover = true
                                    },
                                    onOpenTopology3d = {
                                        showMapLayersPopover = false
                                        showTopology3d = true
                                    },
                                    onOpenSavedRfLayers = {
                                        showMapLayersPopover = false
                                        sheets.showSavedLayersSheet = true
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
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
                                CircularProgressIndicator(Modifier.size(22.dp), color = HorizonColors.snrStrong, strokeWidth = 2.5.dp)
                                Spacer(Modifier.width(12.dp))
                                Text("Parsing NodeDB JSON…", style = MaterialTheme.typography.titleSmall, color = HorizonColors.textMain)
                            }
                        }
                    } else if (activeMode == WorkspaceMode.VIEWSHED && !viewshedRangePreset.isLidar && viewshedState.isCalculating) {
                        RfPlannerProgressOverlay(
                            note = viewshedState.statusNote ?: "Computing viewshed…",
                            borderColor = HorizonColors.accent,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .zIndex(16f)
                        )
                    } else if (activeMode == WorkspaceMode.VIEWSHED && viewshedRangePreset.isLidar && (lidarState.isCalculating || lidarState.isExportingGeoTiff)) {
                        RfPlannerProgressOverlay(
                            note = lidarState.statusNote ?: "Computing 1 m street viewshed…",
                            borderColor = HorizonColors.snrStrong,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .zIndex(16f)
                        )
                    } else if (activeMode == WorkspaceMode.BRIDGE && bridgeState.isCalculating) {
                        RfPlannerProgressOverlay(
                            note = bridgeState.statusNote ?: "Solving TX–RX bridge…",
                            borderColor = HorizonColors.snrStrong,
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

                        if (activeMode == WorkspaceMode.MESH &&
                            (meshState.isAddNodeMode || meshState.isLosMode || meshState.isMeasureMode)
                        ) {
                            val maxToolHeight = (this.maxHeight - topHudHeightDp - animatedControlsBottomPadding - 16.dp)
                                .coerceAtLeast(160.dp)
                            Box(
                                modifier = Modifier
                                    .align(if (useTwoPane) Alignment.CenterEnd else if (isWideScreen) Alignment.BottomStart else Alignment.BottomCenter)
                                    .widthIn(max = if (useTwoPane || isWideScreen) 420.dp else 560.dp)
                                    .heightIn(max = maxToolHeight)
                                    .then(if (isWideScreen) Modifier.navigationBarsPadding() else Modifier)
                                    .padding(
                                        start = 12.dp,
                                        end = if (isWideScreen) 12.dp else 68.dp,
                                        bottom = animatedControlsBottomPadding
                                    )
                                    .verticalScroll(rememberScrollState())
                                    .zIndex(16f)
                                    .testTag("mesh_active_tool_floating_panel")
                            ) {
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
                                        showCardChrome = true
                                    )
                                    meshState.isLosMode -> RfToolPeekSheet(
                                        title = "Line of sight",
                                        heightFeet = ((meshState.losTxHeightText.toFloatOrNull() ?: 2f) / 0.3048f),
                                        powerDbm = meshState.losTxPowerText.toFloatOrNull() ?: 22f,
                                        gainDbi = meshState.losTxGainText.toFloatOrNull() ?: 3f,
                                        frequencyText = meshState.losFrequencyText,
                                        cableLossDb = 0f,
                                        rxGainDbi = meshState.losRxGainText.toFloatOrNull() ?: 3f,
                                        fadeMarginPreset = meshState.fadeMarginPreset,
                                        resultText = meshState.losResult?.let {
                                            "${it.viabilityTier.name.lowercase().replace('_', ' ')} · ${"%.1f".format(it.totalDistanceKm)} km"
                                        } ?: meshState.losErrorMessage,
                                        runLabel = "Run line of sight",
                                        runTestTag = "los_run_button",
                                        placementHint = when {
                                            meshState.losPointA == null -> "Tap the map to drop TX, then RX. Drag a pin to move it."
                                            meshState.losPointB == null -> "TX is set. Tap the map to drop RX, or drag a pin to move it."
                                            else -> "Drag a pin to move it, then run line of sight."
                                        },
                                        onHeightFeetChange = { feet ->
                                            val meters = (feet * 0.3048f).toString()
                                            meshActions.onLosTxHeightChange(meters)
                                            meshActions.onLosRxHeightChange(meters)
                                        },
                                        onPowerChange = { meshActions.onLosTxPowerChange(it.toString()) },
                                        onGainChange = { meshActions.onLosTxGainChange(it.toString()) },
                                        onFrequencyChange = meshActions.onLosFrequencyChange,
                                        onCableLossChange = {},
                                        onRxGainChange = { meshActions.onLosRxGainChange(it.toString()) },
                                        onFadeMarginChange = { preset -> onSelectFadeMarginPreset?.invoke(preset) },
                                        onRun = meshActions.onRerunLos,
                                        onClear = meshActions.onClearLosEndpoints,
                                        showCableLoss = false,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    meshState.isMeasureMode -> RfLinkRulerBar(
                                        anchorA = meshState.measureAnchorA,
                                        anchorB = meshState.measureAnchorB,
                                        selfNode = meshState.selfNode,
                                        onUseSelfAsAnchorA = meshActions.onUseSelfAsAnchorA,
                                        onInspectAnchorB = openInspectorForNode,
                                        onAnalyzeLos = {
                                            val a = meshState.measureAnchorA
                                            val b = meshState.measureAnchorB
                                            if (a != null && b != null) meshActions.onAnalyzeLosBetweenNodes(a, b)
                                        },
                                        onOpenDirectLinksSheet = meshActions.onOpenDirectLinksSheet,
                                        onClear = meshActions.onClearMeasureAnchors,
                                        onDone = meshActions.onToggleMeasureMode,
                                        modifier = Modifier.fillMaxWidth(),
                                        showCardChrome = true
                                    )
                                }
                            }
                        }

                        val rfPinsActive = meshState.isLosMode ||
                            activeMode == WorkspaceMode.VIEWSHED ||
                            activeMode == WorkspaceMode.BRIDGE
                        if (rfPinsActive && appTab == HorizonAppTab.MAP) {
                            OutlinedButton(
                                onClick = {
                                    when {
                                        meshState.isLosMode -> meshActions.onClearLosEndpoints()
                                        activeMode == WorkspaceMode.BRIDGE -> bridgeActions.onResetAll()
                                        viewshedRangePreset.isLidar -> lidarActions.onResetPins()
                                        else -> viewshedActions.onClearAllAndStartFresh()
                                    }
                                },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = topHudHeightDp + 8.dp, end = 12.dp)
                                    .testTag("rf_clear_pins")
                            ) {
                                Text("Clear pins")
                            }
                        }

                        if (!isWideScreen && activeMode in setOf(WorkspaceMode.VIEWSHED, WorkspaceMode.BRIDGE)) {
                            TacticalWorkspaceDrawerHost(
                                activeMode = activeMode,
                                detent = drawerDetent,
                                onDetentChange = { drawerDetent = it },
                                availableHeight = this.maxHeight,
                                isWideScreen = false,
                                onVisibleHeightChanged = { drawerVisibleHeightDp = it },
                                viewshedState = viewshedState,
                                bridgeState = bridgeState,
                                lidarState = lidarState,
                                viewshedRangePreset = viewshedRangePreset,
                                onSelectViewshedRangePreset = onSelectViewshedRangePreset,
                                plottedGpsNodes = plottedGpsNodes,
                                offlineDemState = offlineDemState,
                                connectedRadioRfProfile = connectedRadioRfProfile,
                                activeStudySession = activeStudySession,
                                activeMapView = activeMapView,
                                meshActions = meshActions,
                                viewshedActions = viewshedActions,
                                bridgeActions = bridgeActions,
                                lidarActions = lidarActions,
                                onOpenOfflineMaps = { sheets.showOfflineMapsDialog = true },
                                onOpenSaveLayerDialog = { sheets.showSaveLayerDialog = true },
                                onOpenBridgeExport = { showBridgeExportSheet = true },
                                onEditStudyTx = { editingStudyEndpointRole = "TX" },
                                onEditStudyRx = { editingStudyEndpointRole = "RX" },
                                onSelectFadeMarginPreset = onSelectFadeMarginPreset,
                                onAlignCandidate = openAlignForCandidate,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .zIndex(15f)
                            )
                        } else if (isWideScreen && activeMode in setOf(WorkspaceMode.VIEWSHED, WorkspaceMode.BRIDGE)) {
                            TacticalWorkspaceDrawerHost(
                                activeMode = activeMode,
                                detent = TacticalDrawerDetent.FULL,
                                onDetentChange = { drawerDetent = it },
                                availableHeight = this.maxHeight,
                                isWideScreen = true,
                                wideRailWidth = adaptiveWideRailWidth,
                                onVisibleHeightChanged = {},
                                viewshedState = viewshedState,
                                bridgeState = bridgeState,
                                lidarState = lidarState,
                                viewshedRangePreset = viewshedRangePreset,
                                onSelectViewshedRangePreset = onSelectViewshedRangePreset,
                                plottedGpsNodes = plottedGpsNodes,
                                offlineDemState = offlineDemState,
                                connectedRadioRfProfile = connectedRadioRfProfile,
                                activeStudySession = activeStudySession,
                                activeMapView = activeMapView,
                                meshActions = meshActions,
                                viewshedActions = viewshedActions,
                                bridgeActions = bridgeActions,
                                lidarActions = lidarActions,
                                onOpenOfflineMaps = { sheets.showOfflineMapsDialog = true },
                                onOpenSaveLayerDialog = { sheets.showSaveLayerDialog = true },
                                onOpenBridgeExport = { showBridgeExportSheet = true },
                                onEditStudyTx = { editingStudyEndpointRole = "TX" },
                                onEditStudyRx = { editingStudyEndpointRole = "RX" },
                                onSelectFadeMarginPreset = onSelectFadeMarginPreset,
                                onAlignCandidate = openAlignForCandidate,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .navigationBarsPadding()
                                    .padding(
                                        start = 12.dp,
                                        top = if (topHudHeightDp > 0.dp) topHudHeightDp + 8.dp else 12.dp,
                                        bottom = 12.dp
                                    )
                                    .zIndex(15f)
                            )
                        }
                    }

                    CompositionLocalProvider(
                        LocalOpenNodeMetricDeepDive provides { group ->
                            val target = meshState.selectedNode ?: inspectorFallbackNode
                            if (target != null) {
                                nodeDetailNav.openDeepDive(target, group)
                            }
                        }
                    ) {
                    WorkspaceModalsHost(
                        activeMode = activeMode,
                        overlayContinuityMode = viewportState.overlayContinuityMode,
                        meshState = meshState,
                        viewshedState = viewshedState,
                        bridgeState = bridgeState,
                        lidarState = lidarState,
                        viewshedRangePreset = viewshedRangePreset,
                        activeMapView = activeMapView,
                        showFiltersSheet = sheets.showFiltersSheet,
                        showSavedLayersSheet = sheets.showSavedLayersSheet,
                        showMapToolsSheet = sheets.showMapToolsSheet,
                        showSaveLayerDialog = sheets.showSaveLayerDialog,
                        showExportDialog = sheets.showExportDialog,
                        showNodeInspector = isNodeInspectorOpen,
                        nodeInspectorExpanded = nodeSheetExpanded,
                        onExpandNodeInspector = { nodeSheetExpanded = true },
                        inspectorFallbackNode = inspectorFallbackNode,
                        inspectedRfNode = inspectedRfNode,
                        onOpenNodeInspector = openInspectorForNode,
                        onDismissNodeInspector = dismissNodeInspector,
                        onDismissFilters = { sheets.showFiltersSheet = false },
                        onDismissSavedLayers = { sheets.showSavedLayersSheet = false },
                        onOpenSavedLayers = { sheets.showSavedLayersSheet = true },
                        onDismissMapTools = { sheets.showMapToolsSheet = false },
                        onDismissSaveLayerDialog = { sheets.showSaveLayerDialog = false },
                        onOpenExportDialog = { sheets.showExportDialog = true },
                        onDismissExportDialog = { sheets.showExportDialog = false },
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
                        onOpenNoGpsSheet = {
                            sheets.showFiltersSheet = false
                            directorySelectionForTelemetry = false
                            directoryInitialQuickFilter = DirectoryQuickFilter.NO_GPS
                            showNodeDirectorySheet = true
                        },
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
                        showOfflineMapsDialog = sheets.showOfflineMapsDialog,
                        offlineDemState = offlineDemState,
                        viewportState = viewportState,
                        onDismissOfflineMaps = {
                            sheets.showOfflineMapsDialog = false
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
                            nodeDetailNav.telemetryAllowNodeSwitch = false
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
                            val targetNum = node.num ?: node.id.removePrefix("!").toLongOrNull(16)
                            if (targetNum != null && targetNum > 0L) {
                                onSelectRfBenchTargetNode(targetNum)
                            }
                            onSwitchMode(WorkspaceMode.OPS)
                        },
                        onMessageNode = { node ->
                            val peerNum = node.num ?: node.id.removePrefix("!").toLongOrNull(16)
                            if (peerNum != null && peerNum > 0L) {
                                dismissNodeInspector()
                                commsInitialTab = CommsThreadTab.DIRECT
                                commsInitialDmPeerNodeNum = peerNum
                                sheets.showMeshCommsSheet = false
                                appTabId = HorizonAppTab.CHATS.id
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
                            sheets.showOutreachExportSheet = true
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
                    }

                    if (activeMode != WorkspaceMode.OPS && showAlignmentHud) {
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

                if (networkState.showCredentialPrompt) {
                    NetworkCredentialPrompt(
                        onSave = onSaveNetworkCredentials,
                        onSkip = onDismissNetworkPrompt
                    )
                }
                if (sheets.showNetworkSettings) {
                    NetworkSettingsSheet(
                        state = networkState,
                        onDismiss = { sheets.showNetworkSettings = false },
                        onSaveCredentials = onSaveNetworkCredentials,
                        onTestConnection = onTestNetworkConnection,
                        onSignOut = onSignOutNetwork,
                        onToggleMeshUplink = { enabled -> onUpdateNetworkPrefs { it.copy(meshUplinkEnabled = enabled) } },
                        onToggleCoverage = { enabled -> onUpdateNetworkPrefs { it.copy(coverageUploadEnabled = enabled) } },
                        onToggleTraceroute = { enabled -> onUpdateNetworkPrefs { it.copy(tracerouteUploadEnabled = enabled) } },
                        onToggleNeighbors = { enabled -> onUpdateNetworkPrefs { it.copy(neighborsUploadEnabled = enabled) } },
                        onToggleStatus = { enabled -> onUpdateNetworkPrefs { it.copy(statusUploadEnabled = enabled) } },
                        onToggleSubscribe = { enabled -> onUpdateNetworkPrefs { it.copy(subscribeNetworkEnabled = enabled) } },
                        onSelectTransport = { transport -> onUpdateNetworkPrefs { it.copy(transport = transport) } },
                        onUpdateCustomNetwork = { host, root, api, label ->
                            onUpdateNetworkPrefs {
                                it.copy(
                                    mqttHost = host.trim().ifBlank { it.mqttHost },
                                    topicRoot = root.trim().ifBlank { it.topicRoot },
                                    apiBaseUrl = api.trim().ifBlank { it.apiBaseUrl },
                                    customNetworkLabel = label.trim().ifBlank { it.customNetworkLabel }
                                )
                            }
                        }
                    )
                }

                if (sheets.showLiveSyncSheet) {
                    val myRadioNode = remember(bleSyncState.myNodeNum, meshState.allNodes, meshState.selfNode) {
                        bleSyncState.myNodeNum?.let { num ->
                            meshState.allNodes.firstOrNull { it.num == num }
                        } ?: meshState.selfNode
                    }
                    LiveSyncBottomSheet(
                        uiState = liveSyncState,
                        onUpdateConfig = liveSyncActions.onUpdateConfig,
                        onConnect = { cfg ->
                            val uplinkOk = PublicExperienceStore(context).also { it.initialize() }
                                .snapshot().networkUplinkOptIn
                            if (uplinkOk) {
                                liveSyncActions.onConnect(cfg)
                            }
                        },
                        onDisconnect = liveSyncActions.onDisconnect,
                        onDismissError = liveSyncActions.onDismissError,
                        onDismiss = { sheets.showLiveSyncSheet = false },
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
                            sheets.showLiveSyncSheet = false
                            sheets.showPacketFirehoseSheet = true
                        },
                        sunlightMode = sunlightMode,
                        onToggleSunlightMode = onToggleSunlightMode,
                        onClearLocalDatabase = {
                            sheets.showLiveSyncSheet = false
                            liveSyncActions.onClearLocalDatabase()
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar(localDbClearedMessage)
                            }
                        }
                    )
                }

                if (sheets.showPacketFirehoseSheet) {
                    PacketFirehoseSheet(
                        packetFirehose = packetFirehose,
                        firmwareLogs = firmwareLogs,
                        allNodes = meshState.allNodes,
                        onClearPackets = onClearPacketFirehose,
                        onClearFirmwareLogs = onClearFirmwareLogs,
                        onDismiss = { sheets.showPacketFirehoseSheet = false },
                        filterState = firehoseFilterState,
                        onFilterStateChange = onUpdateFirehoseFilterState,
                        onPlotTraceroute = { trace ->
                            collapseAllForFullMapTrace()
                            onSelectTraceroute(trace)
                            fitTracerouteRequestId++
                            onSwitchMode(WorkspaceMode.MESH)
                        },
                        onInspectNode = { node ->
                            sheets.showPacketFirehoseSheet = false
                            openInspectorForNode(node)
                        }
                    )
                }

                if (sheets.showMeshCommsSheet) {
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
                        tapbacks = commsActions.tapbacks,
                        onTapback = commsActions.onTapback,
                        onDismiss = { sheets.showMeshCommsSheet = false }
                    )
                }

                if (showNodeDirectorySheet) {
                    NodeDirectorySheet(
                        modifier = Modifier.fillMaxSize(),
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
                        initialQuickFilter = directoryInitialQuickFilter,
                        showAdvancedDetails = rememberPublicExperienceController().state.showAdvancedDetails,
                        onSelectNodeForTelemetry = { node ->
                            val targetNum = resolveDirectoryNumericId(node)?.toInt()
                            if (targetNum != null && targetNum != 0) {
                                telemetryStatsNodeNum = targetNum
                                onSelectTelemetryNodeNum(targetNum)
                            }
                            directorySelectionForTelemetry = false
                            directoryInitialQuickFilter = DirectoryQuickFilter.ALL
                            showNodeDirectorySheet = false
                        },
                        onToggleFavorite = meshActions.onToggleNodeFavorite,
                        onMapAction = { node ->
                            directorySelectionForTelemetry = false
                            directoryInitialQuickFilter = DirectoryQuickFilter.ALL
                            showNodeDirectorySheet = false
                            if (activeMode != WorkspaceMode.MESH) {
                                onSwitchMode(WorkspaceMode.MESH)
                            }
                            if (node.hasValidGps) {
                                meshActions.onCenterOnNode(node)
                            }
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
                                directoryInitialQuickFilter = DirectoryQuickFilter.ALL
                                showNodeDirectorySheet = false
                                commsInitialTab = CommsThreadTab.DIRECT
                                commsInitialDmPeerNodeNum = peerNum
                                sheets.showMeshCommsSheet = false
                                showNodeDirectorySheet = false
                                appTabId = HorizonAppTab.CHATS.id
                            }
                        },
                        onStatsAction = { node ->
                            val targetNum = resolveDirectoryNumericId(node)?.toInt()
                            if (targetNum != null && targetNum != 0) {
                                directorySelectionForTelemetry = false
                                directoryInitialQuickFilter = DirectoryQuickFilter.ALL
                                showNodeDirectorySheet = false
                                telemetryStatsNodeNum = targetNum
                                nodeDetailNav.telemetryAllowNodeSwitch = false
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
                            directoryInitialQuickFilter = DirectoryQuickFilter.ALL
                            showNodeDirectorySheet = false
                            openRemoteAdminSheetForNode(node)
                        },
                        onDismiss = {
                            directorySelectionForTelemetry = false
                            directoryInitialQuickFilter = DirectoryQuickFilter.ALL
                            showNodeDirectorySheet = false
                        }
                    )
                }

                if (sheets.showConfirmRangeTestDialog) {
                    ConfirmRangeTestTxDialog(
                        initialConfig = rangeTestState.config,
                        isBleConnected = bleSyncState.status == BleConnectionStatus.CONNECTED,
                        onConfirmStart = { cfg ->
                            val started = onStartRangeTest?.invoke(cfg, true) == true
                            sheets.showConfirmRangeTestDialog = false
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
                        onDismiss = { sheets.showConfirmRangeTestDialog = false }
                    )
                }

                if (sheets.showRemoteAdminSheet) {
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
                        onRefreshRemoteAdmin = onRefreshRemoteAdmin,
                        onSetRemoteOwner = onSetRemoteAdminOwner,
                        onRequestRemotePosition = onRequestRemoteAdminPosition,
                        onRequestRemoteTraceroute = onRequestRemoteAdminTraceroute,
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
                        onDismiss = { sheets.showRemoteAdminSheet = false }
                    )
                }

                if (sheets.showOutreachSettingsSheet) {
                    OutreachSettingsSheet(
                        initialConfig = outreachContactConfig,
                        onSave = { updated ->
                            onUpdateOutreachContactConfig(updated)
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("Outreach contact info saved")
                            }
                        },
                        onDismiss = { sheets.showOutreachSettingsSheet = false }
                    )
                }

                if (sheets.showBrandingSettingsSheet) {
                    BrandingSettingsSheet(
                        initialConfig = brandingConfig,
                        onSave = onUpdateBrandingConfig,
                        onDismiss = { sheets.showBrandingSettingsSheet = false }
                    )
                }

                if (sheets.showConnectedRadioSettings) {
                    ConnectedRadioSettingsSheet(
                        snapshot = localProfileSnapshot,
                        onRefresh = { onRefreshLocalRadioConfigs?.invoke() == true },
                        onApplyConfig = { onApplyLocalRadioConfig?.invoke(it) == true },
                        onApplyModuleConfig = { onApplyLocalModuleConfig?.invoke(it) == true },
                        onSetOwner = { longName, shortName -> onSetLocalOwner?.invoke(longName, shortName) == true },
                        onAdminAction = { onLocalAdminAction?.invoke(it) == true },
                        onSharePhoneLocation = {
                            val allowed = PublicExperienceStore(context).also { it.initialize() }
                                .snapshot().locationSharingOptIn
                            if (!allowed) {
                                false
                            } else {
                                onSharePhoneLocation?.invoke() == true
                            }
                        },
                        locationSharingOptIn = rememberPublicExperienceController().state.locationSharingOptIn,
                        onSetFixedPosition = { lat, lon -> onSetLocalFixedPosition?.invoke(lat, lon) == true },
                        onRemoveFixedPosition = { onRemoveLocalFixedPosition?.invoke() == true },
                        onConnectUsb = {
                            coroutineScope.launch {
                                val message = onConnectUsbSerial?.invoke() ?: "USB serial is unavailable."
                                snackbarHostState.showSnackbar(message)
                            }
                        },
                        onDismiss = { sheets.showConnectedRadioSettings = false }
                    )
                }

                if (sheets.showWaypointSheet) {
                    WaypointSheet(
                        waypoints = meshWaypoints,
                        onSendWaypoint = { name, description, lat, lon, expire ->
                            onSendWaypoint?.invoke(name, description, lat, lon, expire) == true
                        },
                        onDeleteWaypoint = { onDeleteWaypoint?.invoke(it) },
                        onDismiss = { sheets.showWaypointSheet = false }
                    )
                }

                if (sheets.showAboutSheet) {
                    val publicExperience = rememberPublicExperienceController()
                    AboutHelpSheet(
                        developerModeEnabled = brandingConfig.developerModeEnabled,
                        publicState = publicExperience.state,
                        onEnableDeveloperMode = onEnableDeveloperMode,
                        onShowAdvancedDetailsChange = {
                            publicExperience.update(publicExperience.state.copy(showAdvancedDetails = it))
                        },
                        onLocationSharingChange = {
                            publicExperience.update(publicExperience.state.copy(locationSharingOptIn = it))
                        },
                        onNetworkUplinkChange = {
                            publicExperience.update(publicExperience.state.copy(networkUplinkOptIn = it))
                        },
                        onReducedPositionChange = {
                            publicExperience.update(publicExperience.state.copy(reducedPositionPrecision = it))
                        },
                        onUpdateCheckChange = {
                            publicExperience.update(publicExperience.state.copy(updateCheckEnabled = it))
                        },
                        onDismiss = { sheets.showAboutSheet = false }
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

                if (sheets.showOutreachExportSheet) {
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
                        onDismiss = { sheets.showOutreachExportSheet = false }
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

                val deepDiveNode = nodeDetailNav.deepDiveNode
                val deepDiveGroup = nodeDetailNav.deepDiveGroupId?.let { NodeMetricGroup.fromId(it) }
                if (deepDiveNode != null && deepDiveGroup != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(30f)
                    ) {
                        TelemetryDeepDiveHost(
                            node = deepDiveNode,
                            group = deepDiveGroup,
                            onClose = { nodeDetailNav.closeDeepDive() }
                        )
                    }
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

        if (adaptive.isTabletop) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("workspace_tabletop_layout")
            ) {
                HorizonRadioStatusBar(
                    bleSyncState = bleSyncState,
                    unreadAlertCount = nodeAlertInbox.size,
                    onOpenRadioSheet = { sheets.showLiveSyncSheet = true },
                    onOpenNotifications = { showNotificationsInbox = true },
                    networkConnected = networkState.status == us.lemesh.nodedb.network.LemConnectionStatus.CONNECTED,
                    onOpenSearch = {
                        directorySelectionForTelemetry = false
                        directoryInitialQuickFilter = DirectoryQuickFilter.ALL
                        appTabId = HorizonAppTab.NODES.id
                    }
                )
                mainContentArea(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clipToBounds()
                        .zIndex(0f)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .background(HorizonColors.borderCard.copy(alpha = 0.55f))
                        .testTag("workspace_tabletop_hinge")
                )
                HorizonBottomNavigationBar(
                    selectedTab = selectedNavTab,
                    onSelectTab = selectAppTab,
                    unreadChatCount = commsUnreadBadge.totalUnread,
                    modifier = Modifier.zIndex(20f)
                )
            }
        } else if (isWideScreen) {
            Column(modifier = Modifier.fillMaxSize()) {
                HorizonRadioStatusBar(
                    bleSyncState = bleSyncState,
                    unreadAlertCount = nodeAlertInbox.size,
                    onOpenRadioSheet = { sheets.showLiveSyncSheet = true },
                    onOpenNotifications = { showNotificationsInbox = true },
                    networkConnected = networkState.status == us.lemesh.nodedb.network.LemConnectionStatus.CONNECTED,
                    onOpenSearch = {
                        directorySelectionForTelemetry = false
                        directoryInitialQuickFilter = DirectoryQuickFilter.ALL
                        appTabId = HorizonAppTab.NODES.id
                    }
                )
                if (activeMode != WorkspaceMode.TELEMETRY &&
                    activeMode != WorkspaceMode.OPS &&
                    appTab == HorizonAppTab.MAP &&
                    !showNotificationsInbox
                ) {
                    renderWorkspaceTopOverlay(
                        true,
                        false,
                        Modifier
                            .fillMaxWidth()
                            .zIndex(22f)
                    )
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    HorizonNavigationRail(
                        selectedTab = selectedNavTab,
                        onSelectTab = selectAppTab,
                        unreadChatCount = commsUnreadBadge.totalUnread,
                        modifier = Modifier.zIndex(20f)
                    )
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
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("workspace_cover_layout")
            ) {
                HorizonRadioStatusBar(
                    bleSyncState = bleSyncState,
                    unreadAlertCount = nodeAlertInbox.size,
                    onOpenRadioSheet = { sheets.showLiveSyncSheet = true },
                    onOpenNotifications = { showNotificationsInbox = true },
                    networkConnected = networkState.status == us.lemesh.nodedb.network.LemConnectionStatus.CONNECTED,
                    onOpenSearch = {
                        directorySelectionForTelemetry = false
                        directoryInitialQuickFilter = DirectoryQuickFilter.ALL
                        appTabId = HorizonAppTab.NODES.id
                    }
                )
                mainContentArea(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clipToBounds()
                        .zIndex(0f)
                )
                HorizonBottomNavigationBar(
                    selectedTab = selectedNavTab,
                    onSelectTab = selectAppTab,
                    unreadChatCount = commsUnreadBadge.totalUnread,
                    modifier = Modifier.zIndex(20f)
                )
            }
        }

        if (isContextMenuExpanded) {
            TopMenuSheet(
                onDismiss = { isContextMenuExpanded = false },
                isLosMode = meshState.isLosMode,
                isMeasureMode = meshState.isMeasureMode,
                isAddNodeMode = meshState.isAddNodeMode,
                onToggleLosMode = {
                    if (activeMode != WorkspaceMode.MESH) {
                        onSwitchMode(WorkspaceMode.MESH)
                    }
                    meshActions.onToggleLosMode()
                },
                onToggleMeasureMode = {
                    if (activeMode != WorkspaceMode.MESH) {
                        onSwitchMode(WorkspaceMode.MESH)
                    }
                    meshActions.onToggleMeasureMode()
                },
                onToggleAddNodeMode = {
                    if (activeMode != WorkspaceMode.MESH) {
                        onSwitchMode(WorkspaceMode.MESH)
                    }
                    meshActions.onToggleAddNodeMode()
                },
                onFitLocalMesh = {
                    if (activeMode != WorkspaceMode.MESH) {
                        onSwitchMode(WorkspaceMode.MESH)
                    }
                    meshActions.onFitBounds()
                },
                surveyTrailState = surveyTrailState,
                onToggleSurveyTrailRecording = onToggleSurveyTrailRecording,
                onClearDriveTestTrail = {
                    selectedDriveTestPoint = null
                    onClearDriveTestTrail()
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar(trailClearedMessage)
                    }
                },
                onExportBreadcrumbsGpx = {
                    if (surveyTrailState.points.isEmpty()) {
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar(breadcrumbsExportEmptyMsg)
                        }
                    } else {
                        val gpxText = MapExportEngine.buildSurveyTrailGpx(surveyTrailState.points)
                        val fileName = MapExportEngine.suggestedGpxFilename()
                        pendingGpxExportText = gpxText
                        runCatching {
                            gpxExportLauncher.launch(fileName)
                        }.onFailure {
                            coroutineScope.launch {
                                MapExportEngine.writeShareCacheFile(context, fileName, gpxText.toByteArray(Charsets.UTF_8))
                                    .onSuccess { shareUri ->
                                        MapExportEngine.launchShareChooser(
                                            context,
                                            shareUri,
                                            "application/gpx+xml",
                                            "Export Drive-Test GPX"
                                        )
                                    }
                                    .onFailure {
                                        snackbarHostState.showSnackbar("Unable to export GPX trail")
                                    }
                            }
                        }
                    }
                },
                rfOnlyHideMqtt = !meshState.showMqtt,
                favoritesOnly = meshState.favoritesOnly,
                active24hOnly = meshState.active24hOnly,
                onToggleRfOnly = meshActions.onToggleShowMqtt,
                onToggleFavoritesOnly = meshActions.onToggleFavoritesOnly,
                onToggleActive24hOnly = onToggleActive24hOnly,
                isOfflineOnlyMode = offlineDemState.isOfflineOnlyMode,
                isOfflineDownloading = offlineDemState.activeDownload != null,
                onOpenOfflineMaps = { sheets.showOfflineMapsDialog = true },
                tracerouteHistoryCount = tracerouteHistoryRecords.size,
                packetFirehoseCount = packetFirehose.size,
                onOpenTracerouteHistory = { showTracerouteHistorySheet = true },
                onOpenPacketFirehose = { sheets.showPacketFirehoseSheet = true },
                highContrastCabMode = highContrastCabMode,
                sunlightMode = sunlightMode,
                onToggleSunlightMode = onToggleSunlightMode,
                autoShowTraceroutePopup = autoShowTraceroutePopup,
                vibrateOnTraceroute = vibrateOnTraceroute,
                onToggleHighContrastCabMode = onToggleHighContrastCabMode,
                onToggleAutoShowTraceroutePopup = onToggleAutoShowTraceroutePopup,
                onToggleVibrateOnTraceroute = onToggleVibrateOnTraceroute,
                onOpenOutreachSettings = { sheets.showOutreachSettingsSheet = true },
                onOpenBrandingSettings = { sheets.showBrandingSettingsSheet = true },
                onOpenAbout = { sheets.showAboutSheet = true },
                onOpenConnectedRadioSettings = { sheets.showConnectedRadioSettings = true },
                onOpenWaypoints = { sheets.showWaypointSheet = true },
                onExportOutreachCard = {
                    outreachTargetNode = selectedContextNode
                    sheets.showOutreachExportSheet = true
                },
                onOpenTelemetryTracks = { onSwitchMode(WorkspaceMode.TELEMETRY) },
                onInspectSelectedNode = selectedContextNode?.let { node ->
                    {
                        openInspectorForNode(node)
                    }
                },
                onPlaceTxRxSite = {
                    appTabId = HorizonAppTab.MAP.id
                    onSwitchMode(WorkspaceMode.VIEWSHED)
                    if (viewshedState.placementMode != PinPlacementMode.PLACE_TX) {
                        viewshedActions.onTogglePlacementMode(PinPlacementMode.PLACE_TX)
                    }
                },
                onOpenFieldLogging = {
                    appTabId = HorizonAppTab.TOOLS.id
                    onSwitchMode(WorkspaceMode.OPS)
                },
                onOpenNotificationsInbox = { showNotificationsInbox = true },
                themeMode = themeMode,
                onSelectThemeMode = onSelectThemeMode,
                accentPreset = accentPreset,
                onSelectAccentPreset = onSelectAccentPreset,
                oledBlack = oledBlack,
                onToggleOledBlack = onToggleOledBlack,
                autoPairMapWithTheme = autoPairMapWithTheme,
                onToggleAutoPairMapWithTheme = onToggleAutoPairMapWithTheme,
                flashIntensity = flashIntensity,
                onSelectFlashIntensity = onSelectFlashIntensity,
                modifier = Modifier.zIndex(28f)
            )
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
    val indicatorColor = if (isRangeTestActive) HorizonColors.snrWeak else HorizonColors.snrStrong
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
            color = pillFlash.borderColor(palette.hudBorder)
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
    val palette = LocalTacticalPalette.current
    val tierColor = when (point.tier) {
        us.lemesh.nodedb.data.DriveTestSegmentTier.EMERALD -> HorizonColors.snrStrong
        us.lemesh.nodedb.data.DriveTestSegmentTier.AMBER -> HorizonColors.snrMarginal
        us.lemesh.nodedb.data.DriveTestSegmentTier.CRIMSON -> HorizonColors.snrWeak
        us.lemesh.nodedb.data.DriveTestSegmentTier.DEAD_ZONE -> palette.textSecondary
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
                        pdr >= 85f -> HorizonColors.snrStrong
                        pdr >= 50f -> HorizonColors.snrMarginal
                        else -> HorizonColors.snrWeak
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
                color = HorizonColors.accent,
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
private fun WorkspaceNavigationRail(
    activeMode: WorkspaceMode,
    onSelectMode: (WorkspaceMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = HorizonColors.navChrome,
        contentColor = HorizonColors.textMain,
        modifier = modifier
            .widthIn(min = HorizonDimens.NavRailWidth)
            .fillMaxHeight()
    ) {
        NavigationRail(
            containerColor = HorizonColors.navChrome,
            contentColor = HorizonColors.textMain,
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
                selectedIconColor = HorizonColors.accent,
                selectedTextColor = HorizonColors.accent,
                indicatorColor = HorizonColors.surfaceWell,
                unselectedIconColor = HorizonColors.textSub,
                unselectedTextColor = HorizonColors.textSub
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
                    selected = activeMode == WorkspaceMode.OPS,
                    onClick = { onSelectMode(WorkspaceMode.OPS) },
                    icon = {
                        Icon(
                            imageVector = if (activeMode == WorkspaceMode.OPS) Icons.Rounded.Engineering else Icons.Outlined.Engineering,
                            contentDescription = stringResource(R.string.nav_ops)
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.nav_ops),
                            fontSize = 12.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = railColors,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("nav_tab_ops")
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
        color = HorizonColors.navChrome,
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
                    selectedIconColor = HorizonColors.accent,
                    selectedTextColor = HorizonColors.accent,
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
                    selected = activeMode == WorkspaceMode.OPS,
                    onClick = { onSelectMode(WorkspaceMode.OPS) },
                    icon = {
                        Icon(
                            imageVector = if (activeMode == WorkspaceMode.OPS) Icons.Rounded.Engineering else Icons.Outlined.Engineering,
                            contentDescription = stringResource(R.string.nav_ops)
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.nav_ops),
                            fontSize = 12.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = navColors,
                    modifier = Modifier.testTag("nav_tab_ops")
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

    val traceAccent = HorizonColors.accent
    val traceFlash = rememberLiveUpdateFlashState(
        updateKey = listOf(
            traceroute.packetId,
            traceroute.timestampMs,
            traceroute.forwardHops.size,
            traceroute.returnHops.size,
            traceroute.hasReturnPath
        ),
        identityKey = "active_traceroute_banner",
        accentColor = traceAccent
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
                        color = traceAccent.copy(alpha = 0.28f * traceP),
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
                        drawRect(color = traceAccent.copy(alpha = 0.14f * traceP))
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
                        tint = HorizonColors.accent,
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
                        color = HorizonColors.accent.copy(alpha = 0.14f + 0.14f * traceP),
                        shape = HorizonShapes.ControlShape,
                        border = BorderStroke(1.dp, HorizonColors.accent.copy(alpha = 0.4f + 0.6f * traceP))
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
                            color = HorizonColors.accent,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    LiveUpdateBadgePill(
                        visible = traceFlash.showBadge,
                        accentColor = HorizonColors.accent,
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
                            border = BorderStroke(1.dp, HorizonColors.accent.copy(alpha = 0.55f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = HorizonColors.surfaceWell,
                                contentColor = HorizonColors.accent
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
                        tint = HorizonColors.snrMarginal,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Missing GPS on relay ${missingGpsRelayIds.joinToString(", ")}",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        color = HorizonColors.snrMarginal,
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
                                HorizonColors.snrMarginal.copy(alpha = 0.22f)
                            } else {
                                HorizonColors.accent.copy(alpha = 0.20f)
                            },
                            selectedLabelColor = if (option == TraceroutePathFilter.RETURN_ONLY) {
                                HorizonColors.snrMarginal
                            } else {
                                HorizonColors.accent
                            },
                            containerColor = HorizonColors.surfaceWell,
                            labelColor = HorizonColors.textSub
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = HorizonColors.borderCard,
                            selectedBorderColor = if (option == TraceroutePathFilter.RETURN_ONLY) {
                                HorizonColors.snrMarginal
                            } else {
                                HorizonColors.accent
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
                            border = BorderStroke(1.5.dp, HorizonColors.snrStrong),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = HorizonColors.surfaceWell,
                                contentColor = HorizonColors.snrStrong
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
                            border = BorderStroke(1.dp, HorizonColors.accent.copy(alpha = 0.65f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = HorizonColors.accent.copy(alpha = 0.14f),
                                contentColor = HorizonColors.accent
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
                        tint = HorizonColors.accent,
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
                itemsIndexed(
                    items = nodes,
                    key = { index, node -> "${node.stableKey}#$index" }
                ) { _, node ->
                    val nodeAccent = Color(node.effectiveColorInt)
                    val isVirtual = node.isManual
                    val badgeLabel = if (isVirtual) "Virtual" else "Live"
                    val badgeColor = if (isVirtual) HorizonColors.accent else HorizonColors.snrStrong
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
    val communityCoverageCells: List<us.lemesh.nodedb.network.LemCoverageCell> = emptyList(),
    val showCommunityCoverage: Boolean = false,
    val plotDriveTestOnMap: Boolean = true,
    val pinnedGpsTrackPoints: List<GpsTrackPointEntity> = emptyList(),
    val activeTraceroute: DecodedTraceroute? = null,
    val showTracerouteOverlays: Boolean = true,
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
    val onVisibleBoundsChange: (Double, Double, Double, Double) -> Unit = { _, _, _, _ -> },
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
    wideRailWidth: Dp = 340.dp,
    onVisibleHeightChanged: (Dp) -> Unit,
    viewshedState: ViewshedUiState,
    bridgeState: BridgeUiState,
    lidarState: LidarStreetUiState,
    viewshedRangePreset: ViewshedRangePreset,
    onSelectViewshedRangePreset: (ViewshedRangePreset) -> Unit,
    plottedGpsNodes: List<MeshNode>,
    offlineDemState: OfflineDemUiState,
    connectedRadioRfProfile: ConnectedRadioRfProfile,
    activeStudySession: ActiveStudySessionState,
    activeMapView: MapView?,
    meshActions: MeshModeActions,
    viewshedActions: ViewshedModeActions,
    bridgeActions: BridgeModeActions,
    lidarActions: LidarStreetModeActions,
    onOpenOfflineMaps: () -> Unit,
    onOpenSaveLayerDialog: () -> Unit,
    onOpenBridgeExport: () -> Unit,
    onEditStudyTx: () -> Unit,
    onEditStudyRx: () -> Unit,
    onSelectFadeMarginPreset: ((FadeMarginPreset) -> Unit)?,
    onAlignCandidate: (RelayCandidate) -> Unit,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()
    val isExpanded = isWideScreen || detent != TacticalDrawerDetent.PEEK
    @Suppress("UNUSED_VARIABLE")
    val unusedOfflineState = offlineDemState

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
                WorkspaceMode.MESH, WorkspaceMode.TELEMETRY, WorkspaceMode.OPS -> Unit
            }
        },
        drawerBody = { _ ->
            var draggingSliders by remember { mutableStateOf(emptySet<String>()) }
            when (activeMode) {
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
                                    RfToolPeekSheet(
                                        title = "Viewshed",
                                        heightFeet = viewshedState.antennaHeightMeters / 0.3048f,
                                        powerDbm = viewshedState.txPowerDbm,
                                        gainDbi = viewshedState.antennaGainDbi,
                                        frequencyText = viewshedState.frequencyText,
                                        cableLossDb = viewshedState.txSiteConfig?.cableLossDb?.toFloat() ?: 0f,
                                        rxGainDbi = viewshedState.rxAntennaGainDbi,
                                        fadeMarginPreset = viewshedState.fadeMarginPreset,
                                        resultText = viewshedState.currentResult?.let {
                                            "${"%.1f".format(it.coveredAreaKm2)} km² covered"
                                        } ?: viewshedState.errorMessage,
                                        runLabel = "Run viewshed",
                                        runTestTag = "calculate_coverage_button",
                                        placementHint = when (viewshedState.placementMode) {
                                            PinPlacementMode.PLACE_TX -> "Tap the map to drop TX. Drag a pin to move it."
                                            PinPlacementMode.PLACE_RX -> "TX is set. Tap the map to drop RX, or drag a pin to move it."
                                            PinPlacementMode.NONE -> "Tap the map to drop TX, then RX. Drag a pin to move it."
                                        },
                                        placementTagPrefix = "viewshed",
                                        hasTxSet = viewshedState.hasTxSet,
                                        hasRxSet = viewshedState.hasRxSet,
                                        placementMode = viewshedState.placementMode,
                                        onPlaceTx = { viewshedActions.onTogglePlacementMode(PinPlacementMode.PLACE_TX) },
                                        onPlaceRx = { viewshedActions.onTogglePlacementMode(PinPlacementMode.PLACE_RX) },
                                        onSwap = viewshedActions.onSwapTxRx,
                                        heightSliderTag = "viewshed_tx_mast_slider",
                                        controlsEnabled = !viewshedState.txConfigLocked,
                                        isTxLocked = viewshedState.txConfigLocked,
                                        isRxLocked = viewshedState.rxConfigLocked,
                                        onHeightFeetChange = { feet -> viewshedActions.onAntennaHeightChange(feet * 0.3048f) },
                                        onPowerChange = viewshedActions.onTxPowerChange,
                                        onGainChange = viewshedActions.onAntennaGainChange,
                                        onFrequencyChange = viewshedActions.onFrequencyChange,
                                        onCableLossChange = viewshedActions.onTxCableLossChange,
                                        onRxGainChange = viewshedActions.onRxAntennaGainChange,
                                        onFadeMarginChange = { preset -> onSelectFadeMarginPreset?.invoke(preset) },
                                        onRun = viewshedActions.onCalculateCoverage,
                                        onClear = viewshedActions.onClearAllAndStartFresh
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
                                when (bridgeState.activeDrawerTab) {
                                    BridgeDrawerTab.RESULTS -> {
                                        RfToolPeekSheet(
                                            title = "Bridge finder",
                                            heightFeet = bridgeState.txAntennaHeightMeters / 0.3048f,
                                            powerDbm = bridgeState.txPowerDbm,
                                            gainDbi = bridgeState.txAntennaGainDbi,
                                            frequencyText = bridgeState.frequencyText,
                                            cableLossDb = bridgeState.txSiteConfig?.cableLossDb?.toFloat() ?: 0f,
                                            rxGainDbi = bridgeState.rxAntennaGainDbi,
                                            fadeMarginPreset = bridgeState.fadeMarginPreset,
                                            resultText = bridgeState.currentResult?.let {
                                                "Direct path ${"%.1f".format(it.directDistanceKm)} km"
                                            } ?: bridgeState.errorMessage,
                                            runLabel = "Run bridge finder",
                                            runTestTag = "find_best_bridge_button",
                                            placementHint = when (bridgeState.placementMode) {
                                                PinPlacementMode.PLACE_TX -> "Tap the map to drop TX. Drag a pin to move it."
                                                PinPlacementMode.PLACE_RX -> "TX is set. Tap the map to drop RX, or drag a pin to move it."
                                                PinPlacementMode.NONE -> "Tap the map to drop TX, then RX. Drag a pin to move it."
                                            },
                                            placementTagPrefix = "bridge",
                                            hasTxSet = bridgeState.hasTxSet,
                                            hasRxSet = bridgeState.hasRxSet,
                                            placementMode = bridgeState.placementMode,
                                            onPlaceTx = { bridgeActions.onTogglePlacementMode(PinPlacementMode.PLACE_TX) },
                                            onPlaceRx = { bridgeActions.onTogglePlacementMode(PinPlacementMode.PLACE_RX) },
                                            onSwap = bridgeActions.onSwapTxRx,
                                            heightSliderTag = "bridge_tx_mast_slider",
                                            controlsEnabled = !bridgeState.txConfigLocked,
                                            isTxLocked = bridgeState.txConfigLocked,
                                            isRxLocked = bridgeState.rxConfigLocked,
                                            onHeightFeetChange = { feet -> bridgeActions.onTxHeightChange(feet * 0.3048f) },
                                            onPowerChange = bridgeActions.onTxPowerChange,
                                            onGainChange = bridgeActions.onTxAntennaGainChange,
                                            onFrequencyChange = bridgeActions.onFrequencyChange,
                                            onCableLossChange = bridgeActions.onTxCableLossChange,
                                            onRxGainChange = bridgeActions.onRxAntennaGainChange,
                                            onFadeMarginChange = { preset -> onSelectFadeMarginPreset?.invoke(preset) },
                                            onRun = bridgeActions.onCalculateBridge,
                                            onClear = bridgeActions.onResetAll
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
                WorkspaceMode.MESH, WorkspaceMode.TELEMETRY, WorkspaceMode.OPS -> Unit
            }
        }
    )
}
