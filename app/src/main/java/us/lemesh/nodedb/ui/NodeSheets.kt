package us.lemesh.nodedb.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeviceThermostat
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.GpsOff
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SolarPower
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.meshtastic.proto.Config
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.AutonomyTier
import us.lemesh.nodedb.data.ConnectedRadioRfProfile
import us.lemesh.nodedb.data.HardwarePowerDefaults
import us.lemesh.nodedb.data.MeshGeoUtils
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.NodeMultiSampleAverages
import us.lemesh.nodedb.data.NodeTemplateEntity
import us.lemesh.nodedb.data.PowerMetricsSnapshot
import us.lemesh.nodedb.data.RemoteAdminAuthMode
import us.lemesh.nodedb.data.RemoteAdminUiState
import us.lemesh.nodedb.data.SolarAutonomyEngine
import us.lemesh.nodedb.data.SolarHardwareConfig
import us.lemesh.nodedb.data.TelemetryPollType
import us.lemesh.nodedb.data.TelemetryPollUiState
import us.lemesh.nodedb.data.TemperatureUtils
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.HorizonShapes
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.NodeMqttSlate
import us.lemesh.nodedb.ui.theme.formatMetricAnnotatedString
import us.lemesh.nodedb.ui.theme.tnum
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoGpsNodesBottomSheet(
    nodes: List<MeshNode>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onNodeClick: (MeshNode) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalTacticalPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    HorizonModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.level0Backdrop,
        contentColor = palette.textPrimary,
        modifier = Modifier
            .statusBarsPadding()
            .displayCutoutPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.GpsOff,
                        contentDescription = null,
                        tint = HorizonColors.accent,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "No-GPS Nodes (${nodes.size})",
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.textPrimary
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_no_gps_sheet_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close No-GPS list",
                        tint = palette.textSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("no_gps_search_input"),
                placeholder = {
                    Text(
                        text = stringResource(R.string.no_gps_search_placeholder),
                        color = palette.textMuted
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = palette.textSecondary
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.action_clear_search),
                                tint = palette.textSecondary
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = palette.level2MetricWell,
                    unfocusedContainerColor = palette.level2MetricWell,
                    focusedBorderColor = HorizonColors.accent,
                    unfocusedBorderColor = palette.wellBorder,
                    focusedTextColor = palette.textPrimary,
                    unfocusedTextColor = palette.textPrimary
                )
            )

            Spacer(modifier = Modifier.height(12.dp))

            if (nodes.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No matching nodes without GPS coordinates.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 12.dp)
                ) {
                    items(nodes, key = { "${it.id}_${it.num}" }) { node ->
                        NoGpsNodeRow(
                            node = node,
                            onClick = { onNodeClick(node) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NoGpsNodeRow(
    node: MeshNode,
    onClick: () -> Unit
) {
    val palette = LocalTacticalPalette.current
    val classification = node.linkClassification
    val accentColor = node.effectiveColor
    TacticalStatusCard(
        statusBarColor = accentColor,
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("no_gps_node_${node.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accentColor.copy(alpha = 0.16f))
                    .border(1.dp, accentColor.copy(alpha = 0.7f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = node.displayShortName.take(4),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = accentColor,
                    maxLines = 1
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = node.displayLongName,
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = buildString {
                        append(node.id.ifBlank { "No ID" })
                        if (!node.hwModel.isNullOrBlank()) {
                            append(" • ")
                            append(node.hwModel)
                        }
                    },
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val statusText = when {
                        node.isSelf -> "SELF"
                        node.viaMqtt -> "MQTT"
                        node.hopsAway != null -> "${node.hopsAway} hop${if (node.hopsAway == 1) "" else "s"} RF"
                        else -> "RF"
                    }
                    StatusBadge(
                        text = statusText,
                        color = if (node.viaMqtt) NodeMqttSlate else classification.color
                    )
                    Text(
                        text = "Heard ${MeshGeoUtils.formatRelativeTime(node.lastHeard)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textMuted
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NodeInspectorBottomSheet(
    node: MeshNode,
    selfNode: MeshNode?,
    onDismiss: () -> Unit,
    onAssignViewshedTx: (MeshNode) -> Unit = {},
    onAssignViewshedRx: (MeshNode) -> Unit = {},
    onAssignBridgeTx: (MeshNode) -> Unit = {},
    onAssignBridgeRx: (MeshNode) -> Unit = {},
    onAssignLidarStreet: ((MeshNode) -> Unit)? = null,
    onInspectFresnelSightline: ((MeshNode) -> Unit)? = null,
    onEditNode: ((MeshNode) -> Unit)? = null,
    onAlignAntenna: ((MeshNode) -> Unit)? = null,
    onOpenTelemetryHistory: ((MeshNode) -> Unit)? = null,
    isBleConnected: Boolean = false,
    isTraceroutePending: Boolean = false,
    onSendTraceroute: ((MeshNode) -> Unit)? = null,
    onToggleNodeConfigLock: ((MeshNode, Boolean) -> Unit)? = null,
    onToggleNodeFavorite: ((MeshNode, Boolean) -> Unit)? = null,
    onEditInTech: ((MeshNode) -> Unit)? = null,
    onMessageNode: ((MeshNode) -> Unit)? = null,
    telemetryPollState: TelemetryPollUiState = TelemetryPollUiState(),
    onPollTelemetryNow: ((MeshNode, TelemetryPollType) -> Unit)? = null,
    onProbeSignalNoiseFloor: ((MeshNode) -> Unit)? = null,
    noiseFloorDbm: Int? = null,
    isNoiseFloorEstimated: Boolean = false,
    onOpenRemoteAdmin: ((MeshNode) -> Unit)? = null,
    onShareOutreachCard: ((MeshNode) -> Unit)? = null,
    multiSampleAverages: NodeMultiSampleAverages? = null,
    tracerouteCooldownSec: Int = 0,
    tracerouteHistoryCount: Int = 0,
    onOpenTracerouteHistory: (() -> Unit)? = null,
    templates: List<NodeTemplateEntity> = emptyList(),
    onSaveTemplate: (NodeTemplateEntity) -> Unit = {},
    onDeleteTemplate: (Long) -> Unit = {},
    onUpdateNodeRfConfig: ((MeshNode, UnifiedNodeConfigValues) -> Unit)? = null,
    remoteAdminState: RemoteAdminUiState = RemoteAdminUiState(),
    onRequestRemoteAdminSync: ((MeshNode) -> Unit)? = null,
    onUpdateRemoteAdminDraft: ((Config.DeviceConfig.Role?, Int?, Int?, Int?, Int?) -> Unit)? = null,
    onApplyRemoteAdminConfig: ((String?) -> Unit)? = null,
    onRebootRemoteAdminNode: ((String?, Int) -> Unit)? = null,
    onOpenRemoteAdminProfilesQr: (() -> Unit)? = null,
    connectedRfProfile: ConnectedRadioRfProfile = ConnectedRadioRfProfile.DEFAULT,
    expanded: Boolean = true,
    onExpand: () -> Unit = {}
) {
    val palette = LocalTacticalPalette.current
    var draggingSliders by remember { mutableStateOf(emptySet<String>()) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 600.dp

        if (!expanded) {
            val peek: @Composable () -> Unit = {
                NodeQuickPeekContent(
                    node = node,
                    onMessage = onMessageNode?.let { action -> { action(node) } },
                    onTraceroute = onSendTraceroute?.let { action -> { action(node) } },
                    onToggleFavorite = onToggleNodeFavorite?.let { action -> { action(node, !node.isFavorite) } },
                    onOpenDetails = onExpand
                )
            }
            if (isWide) {
                ImeAwareBackHandler(onBack = onDismiss)
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.28f))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onDismiss
                            )
                            .testTag("node_inspector_scrim")
                    )
                    Surface(
                        color = palette.level3FloatingHud,
                        shape = HorizonShapes.CardShape,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .navigationBarsPadding()
                            .displayCutoutPadding()
                            .padding(12.dp)
                            .width(380.dp)
                            .testTag("node_quick_sheet_card")
                    ) { peek() }
                }
            } else {
                val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                HorizonModalBottomSheet(
                    onDismissRequest = onDismiss,
                    sheetState = sheetState,
                    containerColor = palette.level0Backdrop,
                    modifier = Modifier
                        .navigationBarsPadding()
                        .displayCutoutPadding()
                        .testTag("node_quick_sheet_modal")
                ) { peek() }
            }
            return@BoxWithConstraints
        }

        if (isWide) {
            ImeAwareBackHandler(onBack = onDismiss)
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.42f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onDismiss
                        )
                        .testTag("node_inspector_scrim")
                )
                Surface(
                    color = palette.level3FloatingHud,
                    contentColor = palette.textPrimary,
                    shape = HorizonShapes.CardShape,
                    border = BorderStroke(palette.hudBorderWidth, palette.hudBorder),
                    tonalElevation = 8.dp,
                    shadowElevation = 14.dp,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .displayCutoutPadding()
                        .padding(top = 12.dp, bottom = 12.dp, end = 16.dp)
                        .width(380.dp)
                        .fillMaxHeight()
                        .testTag("node_inspector_side_card")
                ) {
                    NodeInspectorContent(
                        node = node,
                        selfNode = selfNode,
                        onDismiss = onDismiss,
                        onAssignViewshedTx = onAssignViewshedTx,
                        onAssignViewshedRx = onAssignViewshedRx,
                        onAssignBridgeTx = onAssignBridgeTx,
                        onAssignBridgeRx = onAssignBridgeRx,
                        onAssignLidarStreet = onAssignLidarStreet,
                        onInspectFresnelSightline = onInspectFresnelSightline,
                        onEditNode = onEditNode,
                        onAlignAntenna = onAlignAntenna,
                        onOpenTelemetryHistory = onOpenTelemetryHistory,
                        isBleConnected = isBleConnected,
                        isTraceroutePending = isTraceroutePending,
                        onSendTraceroute = onSendTraceroute,
                        onToggleNodeConfigLock = onToggleNodeConfigLock,
                        onToggleNodeFavorite = onToggleNodeFavorite,
                        onEditInTech = onEditInTech,
                        onMessageNode = onMessageNode,
                        telemetryPollState = telemetryPollState,
                        onPollTelemetryNow = onPollTelemetryNow,
                        onProbeSignalNoiseFloor = onProbeSignalNoiseFloor,
                        noiseFloorDbm = noiseFloorDbm,
                        isNoiseFloorEstimated = isNoiseFloorEstimated,
                        onOpenRemoteAdmin = onOpenRemoteAdmin,
                        onShareOutreachCard = onShareOutreachCard,
                        multiSampleAverages = multiSampleAverages,
                        tracerouteCooldownSec = tracerouteCooldownSec,
                        tracerouteHistoryCount = tracerouteHistoryCount,
                        onOpenTracerouteHistory = onOpenTracerouteHistory,
                        templates = templates,
                        onSaveTemplate = onSaveTemplate,
                        onDeleteTemplate = onDeleteTemplate,
                        onUpdateNodeRfConfig = onUpdateNodeRfConfig,
                        remoteAdminState = remoteAdminState,
                        onRequestRemoteAdminSync = onRequestRemoteAdminSync,
                        onUpdateRemoteAdminDraft = onUpdateRemoteAdminDraft,
                        onApplyRemoteAdminConfig = onApplyRemoteAdminConfig,
                        onRebootRemoteAdminNode = onRebootRemoteAdminNode,
                        onOpenRemoteAdminProfilesQr = onOpenRemoteAdminProfilesQr,
                        connectedRfProfile = connectedRfProfile,
                        onSliderDragChange = { key, dragging ->
                            draggingSliders = updateDraggingSliders(draggingSliders, key, dragging)
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState(), enabled = draggingSliders.isEmpty())
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    )
                }
            }
        } else {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            HorizonModalBottomSheet(
                onDismissRequest = onDismiss,
                sheetState = sheetState,
                containerColor = palette.level0Backdrop,
                contentColor = palette.textPrimary,
                modifier = Modifier
                    .statusBarsPadding()
                    .displayCutoutPadding()
                    .testTag("node_inspector_modal")
            ) {
                NodeInspectorContent(
                    node = node,
                    selfNode = selfNode,
                    onDismiss = onDismiss,
                    onAssignViewshedTx = onAssignViewshedTx,
                    onAssignViewshedRx = onAssignViewshedRx,
                    onAssignBridgeTx = onAssignBridgeTx,
                    onAssignBridgeRx = onAssignBridgeRx,
                    onAssignLidarStreet = onAssignLidarStreet,
                    onInspectFresnelSightline = onInspectFresnelSightline,
                    onEditNode = onEditNode,
                    onAlignAntenna = onAlignAntenna,
                    onOpenTelemetryHistory = onOpenTelemetryHistory,
                    isBleConnected = isBleConnected,
                    isTraceroutePending = isTraceroutePending,
                    onSendTraceroute = onSendTraceroute,
                    onToggleNodeConfigLock = onToggleNodeConfigLock,
                    onToggleNodeFavorite = onToggleNodeFavorite,
                    onEditInTech = onEditInTech,
                    onMessageNode = onMessageNode,
                    telemetryPollState = telemetryPollState,
                    onPollTelemetryNow = onPollTelemetryNow,
                    onProbeSignalNoiseFloor = onProbeSignalNoiseFloor,
                    noiseFloorDbm = noiseFloorDbm,
                    isNoiseFloorEstimated = isNoiseFloorEstimated,
                    onOpenRemoteAdmin = onOpenRemoteAdmin,
                    onShareOutreachCard = onShareOutreachCard,
                    multiSampleAverages = multiSampleAverages,
                    tracerouteCooldownSec = tracerouteCooldownSec,
                    tracerouteHistoryCount = tracerouteHistoryCount,
                    onOpenTracerouteHistory = onOpenTracerouteHistory,
                    templates = templates,
                    onSaveTemplate = onSaveTemplate,
                    onDeleteTemplate = onDeleteTemplate,
                    onUpdateNodeRfConfig = onUpdateNodeRfConfig,
                    remoteAdminState = remoteAdminState,
                    onRequestRemoteAdminSync = onRequestRemoteAdminSync,
                    onUpdateRemoteAdminDraft = onUpdateRemoteAdminDraft,
                    onApplyRemoteAdminConfig = onApplyRemoteAdminConfig,
                    onRebootRemoteAdminNode = onRebootRemoteAdminNode,
                    onOpenRemoteAdminProfilesQr = onOpenRemoteAdminProfilesQr,
                    connectedRfProfile = connectedRfProfile,
                    onSliderDragChange = { key, dragging ->
                        draggingSliders = updateDraggingSliders(draggingSliders, key, dragging)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState(), enabled = draggingSliders.isEmpty())
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 24.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NodeInspectorContent(
    node: MeshNode,
    selfNode: MeshNode?,
    onDismiss: (() -> Unit)? = null,
    onAssignViewshedTx: (MeshNode) -> Unit = {},
    onAssignViewshedRx: (MeshNode) -> Unit = {},
    onAssignBridgeTx: (MeshNode) -> Unit = {},
    onAssignBridgeRx: (MeshNode) -> Unit = {},
    onAssignLidarStreet: ((MeshNode) -> Unit)? = null,
    onInspectFresnelSightline: ((MeshNode) -> Unit)? = null,
    onEditNode: ((MeshNode) -> Unit)? = null,
    onAlignAntenna: ((MeshNode) -> Unit)? = null,
    onOpenTelemetryHistory: ((MeshNode) -> Unit)? = null,
    isBleConnected: Boolean = false,
    isTraceroutePending: Boolean = false,
    onSendTraceroute: ((MeshNode) -> Unit)? = null,
    onToggleNodeConfigLock: ((MeshNode, Boolean) -> Unit)? = null,
    onToggleNodeFavorite: ((MeshNode, Boolean) -> Unit)? = null,
    onEditInTech: ((MeshNode) -> Unit)? = null,
    onMessageNode: ((MeshNode) -> Unit)? = null,
    telemetryPollState: TelemetryPollUiState = TelemetryPollUiState(),
    onPollTelemetryNow: ((MeshNode, TelemetryPollType) -> Unit)? = null,
    onProbeSignalNoiseFloor: ((MeshNode) -> Unit)? = null,
    noiseFloorDbm: Int? = null,
    isNoiseFloorEstimated: Boolean = false,
    onOpenRemoteAdmin: ((MeshNode) -> Unit)? = null,
    onShareOutreachCard: ((MeshNode) -> Unit)? = null,
    multiSampleAverages: NodeMultiSampleAverages? = null,
    tracerouteCooldownSec: Int = 0,
    tracerouteHistoryCount: Int = 0,
    onOpenTracerouteHistory: (() -> Unit)? = null,
    templates: List<NodeTemplateEntity> = emptyList(),
    onSaveTemplate: (NodeTemplateEntity) -> Unit = {},
    onDeleteTemplate: (Long) -> Unit = {},
    onUpdateNodeRfConfig: ((MeshNode, UnifiedNodeConfigValues) -> Unit)? = null,
    remoteAdminState: RemoteAdminUiState = RemoteAdminUiState(),
    onRequestRemoteAdminSync: ((MeshNode) -> Unit)? = null,
    onUpdateRemoteAdminDraft: ((Config.DeviceConfig.Role?, Int?, Int?, Int?, Int?) -> Unit)? = null,
    onApplyRemoteAdminConfig: ((String?) -> Unit)? = null,
    onRebootRemoteAdminNode: ((String?, Int) -> Unit)? = null,
    onOpenRemoteAdminProfilesQr: (() -> Unit)? = null,
    connectedRfProfile: ConnectedRadioRfProfile = ConnectedRadioRfProfile.DEFAULT,
    onSliderDragChange: (String, Boolean) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    val clipboardManager = LocalClipboardManager.current
    val showAdvancedDetails = rememberPublicExperienceController().state.showAdvancedDetails
    val historySamples = rememberMergedNodeTelemetryHistory(node, us.lemesh.nodedb.data.TelemetryTimeframe.H24)
    val openMetricDeepDive = LocalOpenNodeMetricDeepDive.current
    var rawJsonExpanded by remember(node.id, node.num) { mutableStateOf(false) }
    var otaAdminExpanded by remember(node.stableKey) { mutableStateOf(false) }
    var confirmRebootPending by remember(node.stableKey) { mutableStateOf(false) }
    var copiedFeedback by remember(node.id, node.num) { mutableStateOf(false) }
    var localRfValues by remember(
        node.stableKey,
        node.hwModel,
        node.antennaHeightFeet,
        node.txPowerDbm,
        node.antennaGainDbi,
        node.cableLossDb,
        node.avgCurrentDrawMa,
        node.batteryCapacityMah,
        node.solarPanelWatts,
        node.batteryChemistry,
        node.batteryNominalVoltage,
        node.panelTiltDegrees
    ) {
        mutableStateOf(UnifiedNodeConfigValues.fromMeshNode(node))
    }

    val classification = node.linkClassification
    val accentColor = node.effectiveColor
    val distanceKm: Double? = remember(node, selfNode) {
        if (selfNode != null &&
            !node.isSelf &&
            selfNode.latitude != null && selfNode.longitude != null &&
            node.latitude != null && node.longitude != null
        ) {
            MeshGeoUtils.haversineKm(
                selfNode.latitude,
                selfNode.longitude,
                node.latitude,
                node.longitude
            )
        } else null
    }

    val hasMultiAvg = (multiSampleAverages?.sampleCount ?: 0) > 1
    val dm = node.deviceMetrics
    val pm = node.powerMetrics
    val hasDeviceMetricFields = dm != null && (
        dm.batteryLevel != null ||
            dm.voltage != null ||
            dm.channelUtilization != null ||
            dm.airUtilTx != null
        )
    val hasDeviceTelemetry = hasDeviceMetricFields || pm?.hasAnyChannel == true
    val em = node.environmentMetrics
    val hasEnvironmentTelemetry = em != null && (
        em.temperature != null ||
            em.relativeHumidity != null ||
            em.barometricPressure != null ||
            em.lux != null ||
            em.iaq != null ||
            em.windSpeed != null ||
            em.voltage != null ||
            em.current != null
        )
    val resolvedNum = node.num ?: node.id.removePrefix("!").toLongOrNull(16)
    val canProbeNode = isBleConnected && resolvedNum != null && resolvedNum > 0L
    val isPollingDevice = telemetryPollState.isDevicePendingFor(resolvedNum)
    val isPollingEnvironment = telemetryPollState.isEnvironmentPendingFor(resolvedNum)
    val isProbingSignalNf = telemetryPollState.isNoiseFloorPendingFor(resolvedNum)
    val deviceCooldownSec = telemetryPollState.deviceCooldownRemainingSec
    val envCooldownSec = telemetryPollState.environmentCooldownRemainingSec
    val noiseCooldownSec = telemetryPollState.noiseFloorCooldownRemainingSec
    val isRefreshingAny = isPollingDevice || isPollingEnvironment || isProbingSignalNf
    val refreshCooldownSec = maxOf(deviceCooldownSec, envCooldownSec, noiseCooldownSec)
    val signalNfAction: ((MeshNode) -> Unit)? = onProbeSignalNoiseFloor ?: onPollTelemetryNow?.let { poll ->
        { target -> poll(target, TelemetryPollType.LOCAL_STATS) }
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Pinned Identity Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(accentColor.copy(alpha = 0.16f))
                        .border(1.5.dp, accentColor, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = node.displayShortName.take(4),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = accentColor
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusBadge(text = classification.label.uppercase(), color = accentColor)
                        if (node.isConfigLocked) {
                            Box(modifier = Modifier.testTag("inspector_locked_badge")) {
                                StatusBadge(text = "LOCKED", color = HorizonColors.snrMarginal)
                            }
                        }
                        if (node.isManual) {
                            StatusBadge(text = "MANUAL", color = HorizonColors.snrStrong)
                        } else if (node.isEdited) {
                            StatusBadge(text = "EDITED", color = HorizonColors.accent)
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = node.displayLongName,
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = node.id.ifBlank { "ID Unknown" },
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 13.sp,
                        color = palette.textSecondary
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (onToggleNodeFavorite != null) {
                    IconButton(
                        onClick = { onToggleNodeFavorite(node, !node.isFavorite) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("inspector_favorite_toggle")
                    ) {
                        Icon(
                            imageVector = if (node.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                            contentDescription = stringResource(
                                if (node.isFavorite) R.string.favorite_remove_cd else R.string.favorite_add_cd
                            ),
                            tint = if (node.isFavorite) HorizonColors.snrMarginal else palette.textSecondary
                        )
                    }
                }
                if (onDismiss != null) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("close_inspector_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close inspector",
                            tint = palette.textSecondary
                        )
                    }
                }
            }
        }

        NodeDetailMetricTiles(
            node = node,
            samples = historySamples,
            showAdvancedDetails = showAdvancedDetails,
            onOpenGroup = { group ->
                openMetricDeepDive?.invoke(group) ?: onOpenTelemetryHistory?.invoke(node)
            }
        )

        if (showAdvancedDetails) {
            // ================================================================
            // ADVANCED: LIVE TELEMETRY & RF LINK METRICS
            // ================================================================
                val hasDeviceBody = hasDeviceTelemetry || isPollingDevice
                val deviceUpdateKey = listOf(
                    dm?.batteryLevel,
                    dm?.voltage,
                    dm?.channelUtilization,
                    dm?.airUtilTx,
                    dm?.uptimeSeconds,
                    pm,
                    node.lastChUtilTimestampMs,
                    multiSampleAverages?.sampleCount
                )
                // 1. Device Telemetry Card (collapsed 1-row header with Poll button when empty & not polling)
                InspectorSectionCard(
                    title = "Device Telemetry",
                    icon = Icons.Default.BatteryChargingFull,
                    accentColor = HorizonColors.snrStrong,
                    updateAccentColor = HorizonColors.snrStrong,
                    updateKey = deviceUpdateKey,
                    identityKey = node.stableKey,
                    updatedBadgeTestTag = "inspector_device_updated_pill",
                    showBody = hasDeviceBody,
                    modifier = Modifier.testTag("inspector_device_telemetry_card"),
                    headerActions = if (onPollTelemetryNow != null) {
                        {
                            val devPollEnabled = canProbeNode && !isPollingDevice && deviceCooldownSec <= 0
                            val devPollLabel = when {
                                isPollingDevice -> stringResource(R.string.probe_polling_short)
                                deviceCooldownSec > 0 -> stringResource(R.string.probe_poll_cooldown_fmt, deviceCooldownSec)
                                else -> stringResource(R.string.probe_poll_short)
                            }
                            InspectorCardHeaderPillButton(
                                label = devPollLabel,
                                icon = Icons.Rounded.Sync,
                                accentColor = HorizonColors.snrStrong,
                                enabled = devPollEnabled,
                                isCooldown = deviceCooldownSec > 0 && !isPollingDevice,
                                isSpinning = isPollingDevice,
                                contentDescription = stringResource(R.string.probe_polling_device_cd),
                                testTag = "inspector_refresh_device_telemetry_button",
                                onClick = { onPollTelemetryNow(node, TelemetryPollType.DEVICE) }
                            )
                        }
                    } else null
                ) {
                    if (hasDeviceMetricFields && dm != null) {
                        TacticalMetricRow(spacing = 8.dp) {
                            MetricTile(
                                label = "Battery",
                                value = dm.batteryLevel?.let { "$it%" } ?: "--",
                                subValue = if (hasMultiAvg) {
                                    multiSampleAverages?.avgBattery?.let { String.format(Locale.US, "Avg %.0f%%", it) }
                                } else null,
                                changeTrigger = dm.batteryLevel,
                                identityKey = "${node.stableKey}_dev_battery",
                                accentColor = HorizonColors.snrStrong,
                                modifier = Modifier.weight(1f)
                            )
                            MetricTile(
                                label = "Voltage",
                                value = dm.voltage?.let { String.format(Locale.US, "%.2f V", it) } ?: "--",
                                subValue = if (hasMultiAvg) {
                                    multiSampleAverages?.avgVoltage?.let { String.format(Locale.US, "Avg %.2f V", it) }
                                } else null,
                                changeTrigger = dm.voltage,
                                identityKey = "${node.stableKey}_dev_voltage",
                                accentColor = HorizonColors.snrStrong,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        TacticalMetricRow(spacing = 8.dp) {
                            MetricTile(
                                label = "ChUtil",
                                value = dm.channelUtilization?.let { String.format(Locale.US, "%.1f%%", it) } ?: "--",
                                subValue = if (hasMultiAvg) {
                                    multiSampleAverages?.avgChannelUtilPct?.let { String.format(Locale.US, "Avg %.1f%%", it) }
                                } else null,
                                changeTrigger = dm.channelUtilization to node.lastChUtilTimestampMs,
                                identityKey = "${node.stableKey}_dev_chutil",
                                accentColor = HorizonColors.snrStrong,
                                modifier = Modifier.weight(1f)
                            )
                            MetricTile(
                                label = "AirUtilTX",
                                value = dm.airUtilTx?.let { String.format(Locale.US, "%.1f%%", it) } ?: "--",
                                subValue = if (hasMultiAvg) {
                                    multiSampleAverages?.avgAirUtilTxPct?.let { String.format(Locale.US, "Avg %.1f%%", it) }
                                } else null,
                                changeTrigger = dm.airUtilTx,
                                identityKey = "${node.stableKey}_dev_airutil",
                                accentColor = HorizonColors.snrStrong,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    if (pm != null && pm.hasAnyChannel) {
                        if (hasDeviceMetricFields) Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "INA219 Power Rails",
                            style = MaterialTheme.typography.labelMedium,
                            fontSize = 12.sp,
                            color = HorizonColors.accent
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        val channels = listOf(
                            Triple(1, pm.ch1Voltage, pm.ch1CurrentMa),
                            Triple(2, pm.ch2Voltage, pm.ch2CurrentMa),
                            Triple(3, pm.ch3Voltage, pm.ch3CurrentMa),
                            Triple(4, pm.ch4Voltage, pm.ch4CurrentMa),
                            Triple(5, pm.ch5Voltage, pm.ch5CurrentMa),
                            Triple(6, pm.ch6Voltage, pm.ch6CurrentMa),
                            Triple(7, pm.ch7Voltage, pm.ch7CurrentMa),
                            Triple(8, pm.ch8Voltage, pm.ch8CurrentMa)
                        ).filter { (_, v, i) -> v != null || i != null }
                        channels.chunked(2).forEach { pair ->
                            TacticalMetricRow(
                                spacing = 8.dp,
                                modifier = Modifier.padding(bottom = 8.dp)
                            ) {
                                pair.forEach { (ch, v, i) ->
                                    val txt = buildString {
                                        v?.let { append(String.format(Locale.US, "%.2fV", it)) }
                                        if (v != null && i != null) append(" / ")
                                        i?.let { append(String.format(Locale.US, "%.0fmA", it)) }
                                    }
                                    MetricTile(
                                        label = "INA219 Ch$ch",
                                        value = txt.ifBlank { "N/A" },
                                        changeTrigger = v to i,
                                        identityKey = "${node.stableKey}_dev_ina_$ch",
                                        accentColor = HorizonColors.snrStrong,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (pair.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                    if (isPollingDevice) {
                        if (hasDeviceTelemetry) Spacer(modifier = Modifier.height(8.dp))
                        InspectorPendingBanner(
                            text = "${stringResource(R.string.probe_polling_sensors)} (${telemetryPollState.pollType.shortLabel})",
                            accentColor = HorizonColors.accent,
                            testTag = "inspector_poll_pending_badge"
                        )
                    }
                }

                // 2. Environment Telemetry Card (collapsed 1-row header with Poll button when empty & not polling)
                val hasEnvBody = hasEnvironmentTelemetry || isPollingEnvironment
                val envUpdateKey = listOf(
                    em?.temperature,
                    em?.relativeHumidity,
                    em?.barometricPressure,
                    em?.lux,
                    em?.iaq,
                    em?.windSpeed,
                    em?.windDirection,
                    em?.voltage,
                    em?.current,
                    multiSampleAverages?.sampleCount
                )
                InspectorSectionCard(
                    title = "Environment Telemetry",
                    icon = Icons.Default.DeviceThermostat,
                    accentColor = classification.color,
                    updateAccentColor = HorizonColors.snrStrong,
                    updateKey = envUpdateKey,
                    identityKey = node.stableKey,
                    updatedBadgeTestTag = "inspector_env_updated_pill",
                    showBody = hasEnvBody,
                    modifier = Modifier.testTag("inspector_environment_telemetry_card"),
                    headerActions = if (onPollTelemetryNow != null) {
                        {
                            val envPollEnabled = canProbeNode && !isPollingEnvironment && envCooldownSec <= 0
                            val envPollLabel = when {
                                isPollingEnvironment -> stringResource(R.string.probe_polling_short)
                                envCooldownSec > 0 -> stringResource(R.string.probe_poll_cooldown_fmt, envCooldownSec)
                                else -> stringResource(R.string.probe_poll_short)
                            }
                            InspectorCardHeaderPillButton(
                                label = envPollLabel,
                                icon = Icons.Rounded.Sync,
                                accentColor = classification.color,
                                enabled = envPollEnabled,
                                isCooldown = envCooldownSec > 0 && !isPollingEnvironment,
                                isSpinning = isPollingEnvironment,
                                contentDescription = stringResource(R.string.probe_polling_env_cd),
                                testTag = "inspector_refresh_env_telemetry_button",
                                onClick = { onPollTelemetryNow(node, TelemetryPollType.ENVIRONMENT) }
                            )
                        }
                    } else null
                ) {
                    if (hasEnvironmentTelemetry && em != null) {
                        val tempValue = em.temperature?.let { c ->
                            TemperatureUtils.formatFahrenheit(c)
                        } ?: "--"
                        TacticalMetricRow(spacing = 8.dp) {
                            MetricTile(
                                label = "Temperature",
                                value = tempValue,
                                subValue = if (hasMultiAvg) {
                                    multiSampleAverages?.avgTempC?.let { "Avg ${TemperatureUtils.formatFahrenheit(it)}" }
                                } else null,
                                changeTrigger = em.temperature,
                                identityKey = "${node.stableKey}_env_temp",
                                accentColor = HorizonColors.snrStrong,
                                modifier = Modifier.weight(1.1f)
                            )
                            MetricTile(
                                label = "Humidity",
                                value = em.relativeHumidity?.let { String.format(Locale.US, "%.1f%%", it) } ?: "--",
                                subValue = if (hasMultiAvg) {
                                    multiSampleAverages?.avgHumidity?.let { String.format(Locale.US, "Avg %.1f%%", it) }
                                } else null,
                                changeTrigger = em.relativeHumidity,
                                identityKey = "${node.stableKey}_env_humidity",
                                accentColor = HorizonColors.snrStrong,
                                modifier = Modifier.weight(0.95f)
                            )
                            MetricTile(
                                label = "Pressure",
                                value = em.barometricPressure?.let { String.format(Locale.US, "%.1f hPa", it) } ?: "--",
                                subValue = if (hasMultiAvg) {
                                    multiSampleAverages?.avgPressure?.let { String.format(Locale.US, "Avg %.1f hPa", it) }
                                } else null,
                                changeTrigger = em.barometricPressure,
                                identityKey = "${node.stableKey}_env_pressure",
                                accentColor = HorizonColors.snrStrong,
                                modifier = Modifier.weight(1.05f)
                            )
                        }
                        val hasExtendedEnv = em.lux != null || em.iaq != null || em.windSpeed != null || em.voltage != null || em.current != null
                        if (hasExtendedEnv) {
                            Spacer(modifier = Modifier.height(8.dp))
                            TacticalMetricRow(spacing = 8.dp) {
                                MetricTile(
                                    label = "Lux",
                                    value = em.lux?.let { String.format(Locale.US, "%.0f lx", it) } ?: "--",
                                    changeTrigger = em.lux,
                                    identityKey = "${node.stableKey}_env_lux",
                                    accentColor = HorizonColors.snrStrong,
                                    modifier = Modifier.weight(1f)
                                )
                                MetricTile(
                                    label = "IAQ",
                                    value = em.iaq?.toString() ?: "--",
                                    changeTrigger = em.iaq,
                                    identityKey = "${node.stableKey}_env_iaq",
                                    accentColor = HorizonColors.snrStrong,
                                    modifier = Modifier.weight(0.85f)
                                )
                                MetricTile(
                                    label = "Wind",
                                    value = em.windSpeed?.let { ws ->
                                        val dir = em.windDirection?.let { deg ->
                                            " " + MeshGeoUtils.formatCardinalDirection(deg.toDouble())
                                        }.orEmpty()
                                        String.format(Locale.US, "%.1f m/s%s", ws, dir)
                                    } ?: "--",
                                    changeTrigger = em.windSpeed to em.windDirection,
                                    identityKey = "${node.stableKey}_env_wind",
                                    accentColor = HorizonColors.snrStrong,
                                    modifier = Modifier.weight(1.15f)
                                )
                            }
                            if (em.voltage != null || em.current != null) {
                                Spacer(modifier = Modifier.height(8.dp))
                                TacticalMetricRow(spacing = 8.dp) {
                                    MetricTile(
                                        label = "Sensor Voltage",
                                        value = em.voltage?.let { String.format(Locale.US, "%.2f V", it) } ?: "--",
                                        subValue = if (hasMultiAvg) {
                                            multiSampleAverages?.avgEnvVoltage?.let { String.format(Locale.US, "Avg %.2f V", it) }
                                        } else null,
                                        changeTrigger = em.voltage,
                                        identityKey = "${node.stableKey}_env_svolt",
                                        accentColor = HorizonColors.snrStrong,
                                        modifier = Modifier.weight(1f)
                                    )
                                    MetricTile(
                                        label = "Sensor Current",
                                        value = em.current?.let { String.format(Locale.US, "%.1f mA", it) } ?: "--",
                                        subValue = if (hasMultiAvg) {
                                            multiSampleAverages?.avgEnvCurrentMa?.let { String.format(Locale.US, "Avg %.1f mA", it) }
                                        } else null,
                                        changeTrigger = em.current,
                                        identityKey = "${node.stableKey}_env_scurr",
                                        accentColor = HorizonColors.snrStrong,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                    if (isPollingEnvironment) {
                        if (hasEnvironmentTelemetry && em != null) Spacer(modifier = Modifier.height(8.dp))
                        InspectorPendingBanner(
                            text = "${stringResource(R.string.probe_polling_sensors)} (${telemetryPollState.pollType.shortLabel})",
                            accentColor = HorizonColors.accent,
                            testTag = "inspector_poll_pending_badge"
                        )
                    }
                }

                // 3. RF Link Metrics Card (always last of the telemetry boxes)
                val effectiveLatestNf: Float? = node.latestNoiseFloorDbm?.takeIf { it != 0f }
                val effectiveAvgNf: Float? = if (effectiveLatestNf != null) {
                    node.avgNoiseFloorDbm?.takeIf { it != 0f }
                        ?: multiSampleAverages?.avgNoiseFloorDbm?.toFloat()?.takeIf { it != 0f }
                } else null
                val linkMarginDb: Int? = if (node.rssi != null && effectiveLatestNf != null) {
                    node.rssi - effectiveLatestNf.roundToInt()
                } else null
                val rfLinkUpdateKey = listOf(
                    node.lastHeard,
                    node.lastLocalStatsTimestampMs,
                    node.snr,
                    node.rssi,
                    node.latestNoiseFloorDbm,
                    node.avgNoiseFloorDbm,
                    node.hopsAway,
                    node.viaMqtt
                )

                InspectorSectionCard(
                    title = "RF Link Metrics",
                    icon = Icons.Default.Radar,
                    accentColor = HorizonColors.accent,
                    updateAccentColor = HorizonColors.accent,
                    updateKey = rfLinkUpdateKey,
                    identityKey = node.stableKey,
                    updatedBadgeTestTag = "inspector_rf_updated_pill",
                    modifier = Modifier.testTag("inspector_rf_link_metrics_card"),
                    headerActions = if (signalNfAction != null) {
                        {
                            if (signalNfAction != null) {
                                val nfEnabled = canProbeNode && !isProbingSignalNf && noiseCooldownSec <= 0
                                val nfLabel = when {
                                    isProbingSignalNf -> stringResource(R.string.probe_polling_short)
                                    noiseCooldownSec > 0 -> stringResource(R.string.probe_noise_cooldown_fmt, noiseCooldownSec)
                                    else -> stringResource(R.string.probe_noise_short)
                                }
                                InspectorCardHeaderPillButton(
                                    label = nfLabel,
                                    icon = Icons.Default.Radar,
                                    accentColor = HorizonColors.accent,
                                    enabled = nfEnabled,
                                    isCooldown = noiseCooldownSec > 0 && !isProbingSignalNf,
                                    isSpinning = isProbingSignalNf,
                                    contentDescription = stringResource(R.string.probe_signal_nf_cd),
                                    testTag = "inspector_refresh_signal_nf_button",
                                    onClick = { signalNfAction(node) }
                                )
                            }
                        }
                    } else null
                ) {
                    TacticalMetricRow(spacing = 8.dp) {
                        MetricTile(
                            label = "Noise Floor",
                            value = effectiveLatestNf?.let { "${it.toInt()} dBm" } ?: "--",
                            subValue = if (effectiveLatestNf != null) {
                                val avgVal = (effectiveAvgNf ?: effectiveLatestNf).roundToInt()
                                String.format(Locale.US, "Avg %d dBm", avgVal)
                            } else {
                                stringResource(R.string.probe_noise_tap_to_poll)
                            },
                            changeTrigger = effectiveLatestNf to node.lastLocalStatsTimestampMs,
                            identityKey = "${node.stableKey}_rf_noise_floor",
                            accentColor = HorizonColors.accent,
                            modifier = Modifier
                                .weight(1.25f)
                                .testTag("inspector_noise_floor_tile")
                        )
                        MetricTile(
                            label = "SNR",
                            value = node.snr?.let { String.format(Locale.US, "%.1f dB", it) } ?: "--",
                            subValue = if (hasMultiAvg) {
                                multiSampleAverages?.avgSnr?.let { String.format(Locale.US, "Avg %+.1f dB", it) }
                            } else null,
                            changeTrigger = node.snr to node.lastHeard,
                            identityKey = "${node.stableKey}_rf_snr",
                            accentColor = HorizonColors.accent,
                            modifier = Modifier.weight(0.95f)
                        )
                        MetricTile(
                            label = "RSSI",
                            value = node.rssi?.let { "$it dBm" } ?: "--",
                            subValue = linkMarginDb?.let { String.format(Locale.US, "Margin %+d dB", it) },
                            changeTrigger = node.rssi to node.lastHeard,
                            identityKey = "${node.stableKey}_rf_rssi",
                            accentColor = HorizonColors.accent,
                            modifier = Modifier.weight(0.95f)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    TacticalMetricRow(spacing = 8.dp) {
                        MetricTile(
                            label = "Hops Away",
                            value = node.hopsAway?.toString() ?: "--",
                            changeTrigger = node.hopsAway,
                            identityKey = "${node.stableKey}_rf_hops",
                            accentColor = HorizonColors.accent,
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "Via MQTT",
                            value = if (node.viaMqtt) "Yes" else "No",
                            changeTrigger = node.viaMqtt,
                            identityKey = "${node.stableKey}_rf_mqtt",
                            accentColor = HorizonColors.accent,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    TacticalCardFooter(
                        text = "Last Heard: ${MeshGeoUtils.formatRelativeTime(node.lastHeard)} (${MeshGeoUtils.formatAbsoluteTime(node.lastHeard)})"
                    )
                    if (isProbingSignalNf) {
                        Spacer(modifier = Modifier.height(8.dp))
                        InspectorPendingBanner(
                            text = stringResource(R.string.probe_probing_signal_nf),
                            accentColor = HorizonColors.accent,
                            testTag = "inspector_signal_nf_pending_badge"
                        )
                    }
                }

                // 4. Compact Node Info Card
                TacticalStatusCard(
                    statusBarColor = accentColor,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TacticalMetricRow(spacing = 8.dp) {
                            MetricTile(
                                label = "Hardware",
                                value = node.hwModel ?: "N/A",
                                modifier = Modifier.weight(1f)
                            )
                            MetricTile(
                                label = "Role",
                                value = node.role ?: "N/A",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (distanceKm != null) {
                            val miles = MeshGeoUtils.kmToMiles(distanceKm)
                            HorizontalDivider(color = palette.cardBorder.copy(alpha = 0.6f))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Straighten,
                                    contentDescription = null,
                                    tint = HorizonColors.snrStrong,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Distance: ",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontSize = 12.sp,
                                    color = palette.textSecondary
                                )
                                Text(
                                    text = formatMetricAnnotatedString(
                                        text = String.format(
                                            Locale.US,
                                            "%.2f mi (%.2f km)",
                                            miles,
                                            distanceKm
                                        ),
                                        unitColor = palette.textUnitSuffix
                                    ),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    style = MaterialTheme.typography.bodySmall.tnum(),
                                    color = palette.textPrimary
                                )
                            }
                        }

                        if (node.hasValidGps) {
                            HorizontalDivider(color = palette.cardBorder.copy(alpha = 0.6f))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.LocationOn,
                                    contentDescription = null,
                                    tint = HorizonColors.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = formatMetricAnnotatedString(
                                        text = buildString {
                                            append(String.format(Locale.US, "%.5f, %.5f", node.latitude, node.longitude))
                                            if (node.altitude != null) {
                                                append("  •  ${node.altitude} m")
                                            }
                                        },
                                        unitColor = palette.textUnitSuffix
                                    ),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    style = MaterialTheme.typography.bodySmall.tnum(),
                                    color = palette.textSecondary
                                )
                            }
                        }

                    }
                }

                // 5. Operator Notes Card (when present)
                node.notes?.takeIf { it.isNotBlank() }?.let { note ->
                    TacticalStatusCard(
                        statusBarColor = accentColor,
                        borderColor = accentColor.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "Operator Notes",
                                style = MaterialTheme.typography.labelMedium,
                                fontSize = 12.sp,
                                color = accentColor
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = note,
                                style = MaterialTheme.typography.bodySmall,
                                fontSize = 13.sp,
                                color = palette.textPrimary
                            )
                        }
                    }
                }
            }

        if (showAdvancedDetails) {
            // ================================================================
            // ADVANCED: RF & ADMIN
            // ================================================================
                // Directly visible RF & Site Config Card (no nested collapsed accordion)
                if (onUpdateNodeRfConfig != null) {
                    TacticalStatusCard(
                        statusBarColor = HorizonColors.accent,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            TacticalCardHeader(
                                icon = Icons.Rounded.Tune,
                                iconTint = HorizonColors.accent,
                                title = stringResource(R.string.inspector_rf_config_title)
                            )

                            if (node.isConfigLocked) {
                                Surface(
                                    color = HorizonColors.snrMarginal.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, HorizonColors.snrMarginal.copy(alpha = 0.65f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("inspector_rf_locked_banner")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Lock,
                                                contentDescription = null,
                                                tint = HorizonColors.snrMarginal,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = stringResource(R.string.inspector_unlock_to_edit_banner),
                                                style = MaterialTheme.typography.bodySmall,
                                                fontSize = 12.sp,
                                                color = HorizonColors.snrMarginal
                                            )
                                        }
                                        if (onToggleNodeConfigLock != null) {
                                            OutlinedButton(
                                                onClick = { onToggleNodeConfigLock(node, false) },
                                                shape = RoundedCornerShape(8.dp),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                border = BorderStroke(1.dp, HorizonColors.snrMarginal),
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = HorizonColors.snrMarginal),
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("inspector_unlock_inline_button")
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.inspector_unlock_inline),
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            UnifiedNodeConfigBlock(
                                values = localRfValues,
                                templates = templates,
                                enabled = !node.isConfigLocked,
                                mode = UnifiedConfigBlockMode.INSPECTOR,
                                connectedRfProfile = connectedRfProfile,
                                isLocked = node.isConfigLocked,
                                onToggleLock = onToggleNodeConfigLock?.let { toggle ->
                                    { nextLocked -> toggle(node, nextLocked) }
                                },
                                groundElevationMeters = node.groundElevationMeters,
                                gpsAltitudeMeters = node.altitude,
                                latitudeDeg = node.latitude,
                                mastHeightSliderTag = "inspector_antenna_height_ft_slider",
                                mastHeightInputTag = "inspector_antenna_height_ft_input",
                                txPowerSliderTag = "inspector_tx_power_dbm_slider",
                                txPowerInputTag = "inspector_tx_power_dbm_input",
                                antennaGainSliderTag = "inspector_antenna_gain_dbi_slider",
                                antennaGainInputTag = "inspector_antenna_gain_dbi_input",
                                cableLossSliderTag = "inspector_cable_loss_db_slider",
                                cableLossInputTag = "inspector_cable_loss_db_input",
                                onValuesChange = { next ->
                                    localRfValues = next
                                    onUpdateNodeRfConfig(node, next)
                                },
                                onSaveTemplate = onSaveTemplate,
                                onDeleteTemplate = onDeleteTemplate,
                                onSliderDragChange = onSliderDragChange
                            )
                        }
                    }
                }

                // Inline OTA Radio Admin for non-manual remote nodes
                if (!node.isManual && !node.isSelf && (onUpdateRemoteAdminDraft != null || onApplyRemoteAdminConfig != null || onOpenRemoteAdminProfilesQr != null)) {
                    val isTargetSynced = resolvedNum != null && remoteAdminState.targetNodeNum == resolvedNum
                    val authBadgeColor = when {
                        !isBleConnected -> palette.textMuted
                        !isTargetSynced -> HorizonColors.accent
                        remoteAdminState.authMode == RemoteAdminAuthMode.PKI_DM -> HorizonColors.snrStrong
                        remoteAdminState.authMode == RemoteAdminAuthMode.ADMIN_CHANNEL -> HorizonColors.accent
                        else -> HorizonColors.snrWeak
                    }
                    val authBadgeText = when {
                        !isBleConnected -> "BLE Offline"
                        !isTargetSynced -> "Tap to Sync"
                        remoteAdminState.authMode == RemoteAdminAuthMode.PKI_DM -> "PKI DM"
                        remoteAdminState.authMode == RemoteAdminAuthMode.ADMIN_CHANNEL -> "Admin Ch #${remoteAdminState.adminChannelIndex ?: 0}"
                        else -> "Unavailable"
                    }

                    TacticalStatusCard(
                        statusBarColor = HorizonColors.snrMarginal,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable {
                                        val nextExpanded = !otaAdminExpanded
                                        otaAdminExpanded = nextExpanded
                                        confirmRebootPending = false
                                        if (nextExpanded && isBleConnected && !isTargetSynced) {
                                            onRequestRemoteAdminSync?.invoke(node)
                                        }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                                    .testTag("inspector_ota_admin_accordion"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AdminPanelSettings,
                                        contentDescription = null,
                                        tint = HorizonColors.snrMarginal,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.inspector_ota_admin_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = palette.textPrimary
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    StatusBadge(text = authBadgeText, color = authBadgeColor)
                                    Icon(
                                        imageVector = if (otaAdminExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                        contentDescription = if (otaAdminExpanded) "Collapse OTA Admin" else "Expand OTA Admin",
                                        tint = palette.textSecondary
                                    )
                                }
                            }

                            AnimatedVisibility(visible = otaAdminExpanded) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (remoteAdminState.isFetching && isTargetSynced) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                            Text(
                                                text = remoteAdminState.statusMessage ?: "Reading OTA config…",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontSize = 12.sp,
                                                color = HorizonColors.accent
                                            )
                                        }
                                    } else if (isTargetSynced) {
                                        remoteAdminState.statusMessage?.let { msg ->
                                            Text(
                                                text = msg,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontSize = 12.sp,
                                                color = HorizonColors.snrStrong
                                            )
                                        }
                                        remoteAdminState.errorMessage?.let { err ->
                                            Text(
                                                text = err,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontSize = 12.sp,
                                                color = HorizonColors.snrWeak
                                            )
                                        }
                                    }

                                    Text(
                                        text = "Device Role",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontSize = 12.sp,
                                        color = palette.textSecondary
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        listOf(
                                            Config.DeviceConfig.Role.CLIENT,
                                            Config.DeviceConfig.Role.CLIENT_MUTE,
                                            Config.DeviceConfig.Role.CLIENT_BASE,
                                            Config.DeviceConfig.Role.ROUTER
                                        ).forEach { roleOption ->
                                            FilterChip(
                                                selected = remoteAdminState.role == roleOption,
                                                enabled = onUpdateRemoteAdminDraft != null,
                                                onClick = {
                                                    onUpdateRemoteAdminDraft?.invoke(roleOption, null, null, null, null)
                                                },
                                                label = {
                                                    Text(
                                                        text = roleOption.name,
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                        fontSize = 12.sp
                                                    )
                                                },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = HorizonColors.accent.copy(alpha = 0.2f),
                                                    selectedLabelColor = HorizonColors.accent
                                                ),
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("inspector_ota_role_${roleOption.name.lowercase(Locale.US)}")
                                            )
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        IconButton(
                                            onClick = {
                                                val nextHop = (remoteAdminState.hopLimit - 1).coerceIn(1, 7)
                                                onUpdateRemoteAdminDraft?.invoke(null, nextHop, null, null, null)
                                            },
                                            enabled = onUpdateRemoteAdminDraft != null && remoteAdminState.hopLimit > 1,
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("inspector_ota_hop_minus")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Remove,
                                                contentDescription = stringResource(R.string.hop_limit_decrease_cd),
                                                tint = HorizonColors.accent
                                            )
                                        }
                                        Box(modifier = Modifier.weight(1f)) {
                                            HybridNumericSliderRow(
                                                label = "Hop Limit (1..7)",
                                                value = remoteAdminState.hopLimit.toFloat().coerceIn(
                                                    HardwarePowerDefaults.MIN_HOP_LIMIT,
                                                    HardwarePowerDefaults.MAX_HOP_LIMIT
                                                ),
                                                valueRange = HardwarePowerDefaults.MIN_HOP_LIMIT..HardwarePowerDefaults.MAX_HOP_LIMIT,
                                                step = HardwarePowerDefaults.HOP_LIMIT_STEP,
                                                unitSuffix = "hops",
                                                isDecimal = false,
                                                accentColor = HorizonColors.accent,
                                                sliderTestTag = "inspector_ota_hop_slider",
                                                inputTestTag = "inspector_ota_hop_input",
                                                enabled = onUpdateRemoteAdminDraft != null,
                                                tickValues = HardwarePowerDefaults.HOP_LIMIT_NOTCHES,
                                                inputWidth = 76.dp,
                                                onDragStateChange = { dragging ->
                                                    onSliderDragChange("inspector_ota_hop", dragging)
                                                },
                                                onValueChange = { nextHop ->
                                                    onUpdateRemoteAdminDraft?.invoke(null, nextHop.roundToInt().coerceIn(1, 7), null, null, null)
                                                }
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                val nextHop = (remoteAdminState.hopLimit + 1).coerceIn(1, 7)
                                                onUpdateRemoteAdminDraft?.invoke(null, nextHop, null, null, null)
                                            },
                                            enabled = onUpdateRemoteAdminDraft != null && remoteAdminState.hopLimit < 7,
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("inspector_ota_hop_plus")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Add,
                                                contentDescription = stringResource(R.string.hop_limit_increase_cd),
                                                tint = HorizonColors.accent
                                            )
                                        }
                                    }

                                    val otaActionEnabled = isBleConnected &&
                                        isTargetSynced &&
                                        remoteAdminState.authMode != RemoteAdminAuthMode.UNAVAILABLE &&
                                        !remoteAdminState.isApplying
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Button(
                                            onClick = {
                                                onApplyRemoteAdminConfig?.invoke(node.publicKeyBase64)
                                            },
                                            enabled = otaActionEnabled && onApplyRemoteAdminConfig != null,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = HorizonColors.snrStrong,
                                                contentColor = HorizonColors.onAccent
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("inspector_apply_ota_button")
                                        ) {
                                            Text(
                                                text = stringResource(R.string.inspector_ota_apply),
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }

                                        if (confirmRebootPending) {
                                            Button(
                                                onClick = {
                                                    confirmRebootPending = false
                                                    onRebootRemoteAdminNode?.invoke(node.publicKeyBase64, 5)
                                                },
                                                enabled = otaActionEnabled && onRebootRemoteAdminNode != null,
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = HorizonColors.snrWeak,
                                                    contentColor = Color.White
                                                ),
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("inspector_confirm_reboot_button")
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.inspector_ota_reboot_confirm),
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            TextButton(
                                                onClick = { confirmRebootPending = false },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.action_cancel),
                                                    fontSize = 12.sp,
                                                    color = palette.textSecondary
                                                )
                                            }
                                        } else {
                                            OutlinedButton(
                                                onClick = { confirmRebootPending = true },
                                                enabled = otaActionEnabled && onRebootRemoteAdminNode != null,
                                                border = BorderStroke(1.dp, HorizonColors.snrWeak.copy(alpha = 0.65f)),
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = HorizonColors.snrWeak),
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("inspector_reboot_node_button")
                                            ) {
                                                Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = stringResource(R.string.inspector_ota_reboot),
                                                    fontSize = 12.sp
                                                )
                                            }
                                        }
                                    }

                                    if (onOpenRemoteAdminProfilesQr != null) {
                                        OutlinedButton(
                                            onClick = onOpenRemoteAdminProfilesQr,
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, HorizonColors.accent.copy(alpha = 0.65f)),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = HorizonColors.accent),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("inspector_open_profiles_qr_button")
                                        ) {
                                            Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "${stringResource(R.string.inspector_ota_profiles_qr)} \u203A",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Solar Autonomy Summary Pill + Edit in Tech
                val solarAutonomy = remember(
                    node.batteryChemistry,
                    node.batteryNominalVoltage,
                    node.batteryCapacityMah,
                    node.avgCurrentDrawMa,
                    node.solarPanelWatts,
                    node.panelTiltDegrees,
                    node.chargeControllerType,
                    node.controllerEfficiencyPct,
                    node.winterHeaterWatts,
                    node.heaterDutyCyclePct,
                    node.winterDeratingPct,
                    node.latitude
                ) {
                    SolarAutonomyEngine.evaluate(
                        rawConfig = SolarHardwareConfig.fromMeshNode(node),
                        latitudeDeg = node.latitude ?: SolarAutonomyEngine.DEFAULT_SANDBOX_LATITUDE
                    )
                }
                val autonomyTierColor = when (solarAutonomy.tier) {
                    AutonomyTier.WINTER_PROOF -> HorizonColors.snrStrong
                    AutonomyTier.MARGINAL -> HorizonColors.snrMarginal
                    AutonomyTier.DEFICIT -> HorizonColors.snrWeak
                }
                TacticalStatusCard(
                    statusBarColor = autonomyTierColor,
                    borderColor = autonomyTierColor.copy(alpha = 0.55f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("inspector_solar_autonomy_pill")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SolarPower,
                                contentDescription = null,
                                tint = autonomyTierColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = formatMetricAnnotatedString(
                                    text = String.format(
                                        Locale.US,
                                        "%s • %.1fd",
                                        solarAutonomy.tier.label,
                                        solarAutonomy.zeroSunSurvivalDays
                                    ),
                                    unitColor = palette.textUnitSuffix
                                ),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = autonomyTierColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (onEditInTech != null) {
                            OutlinedButton(
                                onClick = { onEditInTech(node) },
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                border = BorderStroke(1.dp, HorizonColors.accent.copy(alpha = 0.7f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = HorizonColors.accent),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("inspector_edit_in_tech_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.inspector_edit_in_tech),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // View Raw JSON Expandable Card
                TacticalStatusCard(
                    statusBarColor = HorizonColors.accent,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable { rawJsonExpanded = !rawJsonExpanded }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .testTag("view_raw_json_toggle"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Code,
                                    contentDescription = null,
                                    tint = HorizonColors.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.raw_json_toggle),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = palette.textPrimary
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (rawJsonExpanded) {
                                    IconButton(
                                        onClick = {
                                            clipboardManager.setText(AnnotatedString(node.rawJson))
                                            copiedFeedback = true
                                        },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ContentCopy,
                                            contentDescription = stringResource(R.string.copy_json),
                                            tint = if (copiedFeedback) HorizonColors.snrStrong else palette.textSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = if (rawJsonExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = null,
                                    tint = palette.textSecondary
                                )
                            }
                        }

                        AnimatedVisibility(visible = rawJsonExpanded) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(palette.level0Backdrop)
                                    .border(1.dp, palette.wellBorder, RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp))
                                    .padding(14.dp)
                                    .horizontalScroll(rememberScrollState())
                            ) {
                                Text(
                                    text = node.rawJson,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp,
                                    color = palette.textSecondary,
                                    modifier = Modifier.testTag("raw_json_content")
                                )
                            }
                        }
                    }
                }
            }

            // ================================================================
            // ACTIONS (always reachable, stock-parity)
            // ================================================================
                if (onToggleNodeConfigLock != null) {
                    val lockColor = if (node.isConfigLocked) HorizonColors.snrMarginal else palette.textSecondary
                    OutlinedButton(
                        onClick = { onToggleNodeConfigLock(node, !node.isConfigLocked) },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        border = BorderStroke(
                            palette.cardBorderWidth,
                            if (node.isConfigLocked) HorizonColors.snrMarginal.copy(alpha = 0.8f) else palette.cardBorder
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (node.isConfigLocked) HorizonColors.snrMarginal.copy(alpha = 0.14f) else palette.level1CardSurface,
                            contentColor = lockColor
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("inspector_config_lock_toggle")
                    ) {
                        Icon(
                            imageVector = if (node.isConfigLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(
                                if (node.isConfigLocked) R.string.inspector_unlock_site_config else R.string.inspector_lock_site_config
                            ),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (node.hasValidGps) {
                    InspectorSectionCard(
                        title = stringResource(R.string.rf_assign_sites_title),
                        icon = Icons.Default.CellTower,
                        accentColor = HorizonColors.snrMarginal
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = { onAssignViewshedTx(node) },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = HorizonColors.snrMarginal,
                                        contentColor = HorizonColors.onAccent
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("inspector_viewshed_tx_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CellTower,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.node_inspector_action_set_tx),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Button(
                                    onClick = { onAssignViewshedRx(node) },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = HorizonColors.accent,
                                        contentColor = HorizonColors.onAccent
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("inspector_viewshed_rx_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Radar,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.node_inspector_action_set_rx),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onAssignBridgeTx(node) },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                    border = BorderStroke(1.dp, HorizonColors.snrMarginal.copy(alpha = 0.7f)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = HorizonColors.snrMarginal),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("inspector_bridge_tx_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Hub,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.inspector_set_bridge_a),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                OutlinedButton(
                                    onClick = { onAssignBridgeRx(node) },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                    border = BorderStroke(1.dp, HorizonColors.accent.copy(alpha = 0.7f)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = HorizonColors.accent),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("inspector_bridge_rx_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Hub,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.inspector_set_bridge_b),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            if (onAssignLidarStreet != null || onAlignAntenna != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (onAssignLidarStreet != null) {
                                        OutlinedButton(
                                            onClick = { onAssignLidarStreet(node) },
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                            border = BorderStroke(1.dp, HorizonColors.snrStrong.copy(alpha = 0.75f)),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = HorizonColors.snrStrong.copy(alpha = 0.12f),
                                                contentColor = HorizonColors.snrStrong
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("inspector_lidar_street_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Terrain,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = stringResource(R.string.nav_lidar_street),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    if (onAlignAntenna != null) {
                                        OutlinedButton(
                                            onClick = { onAlignAntenna(node) },
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                            border = BorderStroke(1.dp, HorizonColors.snrStrong.copy(alpha = 0.75f)),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = HorizonColors.snrStrong),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("inspector_align_antenna_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Explore,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "${stringResource(R.string.align_antenna_action)} ${node.displayShortName}",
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

                // Mesh Probes, Comms & Site Actions (2-Column 48.dp Grid)
                val showSendDm = !node.isSelf && onMessageNode != null && resolvedNum != null && resolvedNum > 0L
                val showHistory = !node.isSelf && onOpenTracerouteHistory != null
                val showAdmin = !node.isSelf && onOpenRemoteAdmin != null
                val showFresnel = node.hasValidGps && !node.isSelf && selfNode?.hasValidGps == true && onInspectFresnelSightline != null

                InspectorSectionCard(
                    title = stringResource(R.string.node_inspector_tab_actions),
                    icon = Icons.Rounded.Sensors,
                    accentColor = HorizonColors.accent
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (!node.isSelf && onSendTraceroute != null) {
                            val traceEnabled = canProbeNode && tracerouteCooldownSec <= 0
                            OutlinedButton(
                                onClick = { onSendTraceroute(node) },
                                enabled = traceEnabled,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                border = BorderStroke(1.dp, HorizonColors.snrStrong.copy(alpha = 0.8f)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = HorizonColors.snrStrong.copy(alpha = 0.12f),
                                    contentColor = HorizonColors.snrStrong
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("inspector_send_traceroute_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Timeline,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (tracerouteCooldownSec > 0) {
                                        stringResource(R.string.traceroute_trace_cooldown_fmt, tracerouteCooldownSec)
                                    } else {
                                        stringResource(R.string.probe_traceroute)
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        if (isTraceroutePending) {
                            InspectorPendingBanner(
                                text = stringResource(R.string.traceroute_awaiting_reply),
                                accentColor = HorizonColors.snrMarginal,
                                testTag = "inspector_traceroute_pending_badge"
                            )
                        }
                        if (onPollTelemetryNow != null) {
                            val pollEnabled = canProbeNode && !isPollingDevice && deviceCooldownSec <= 0
                            OutlinedButton(
                                onClick = { onPollTelemetryNow(node, TelemetryPollType.DEVICE) },
                                enabled = pollEnabled,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("inspector_actions_poll_telemetry_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.probe_poll_short),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        if (showSendDm) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("inspector_lower_action_row"),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (onMessageNode != null) {
                                    OutlinedButton(
                                        onClick = { onMessageNode(node) },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                        border = BorderStroke(1.dp, HorizonColors.snrMarginal.copy(alpha = 0.8f)),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = HorizonColors.snrMarginal.copy(alpha = 0.12f),
                                            contentColor = HorizonColors.snrMarginal
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("inspector_send_dm_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Forum,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.comms_send_dm),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        if (showHistory || onShareOutreachCard != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (showHistory && onOpenTracerouteHistory != null) {
                                    OutlinedButton(
                                        onClick = onOpenTracerouteHistory,
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                        border = BorderStroke(1.dp, HorizonColors.accent.copy(alpha = 0.65f)),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = palette.level2MetricWell,
                                            contentColor = HorizonColors.accent
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("inspector_traceroute_history_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.History,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.traceroute_history_button_fmt, tracerouteHistoryCount),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            style = MaterialTheme.typography.labelMedium.tnum(),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (onShareOutreachCard != null) {
                                    OutlinedButton(
                                        onClick = { onShareOutreachCard(node) },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                        border = BorderStroke(1.dp, HorizonColors.snrStrong.copy(alpha = 0.78f)),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = HorizonColors.snrStrong.copy(alpha = 0.10f),
                                            contentColor = HorizonColors.snrStrong
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("inspector_share_card_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Share,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.inspector_share_card),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        if (showFresnel || onEditNode != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (showFresnel && onInspectFresnelSightline != null) {
                                    OutlinedButton(
                                        onClick = { onInspectFresnelSightline(node) },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                        border = BorderStroke(1.dp, HorizonColors.snrStrong.copy(alpha = 0.75f)),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = HorizonColors.snrStrong),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("inspector_fresnel_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Terrain,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.fresnel_inspect_from_self),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (onEditNode != null) {
                                    val editEnabled = !node.isConfigLocked
                                    OutlinedButton(
                                        onClick = { onEditNode(node) },
                                        enabled = editEnabled,
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            if (editEnabled) accentColor.copy(alpha = 0.75f) else palette.cardBorder
                                        ),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = accentColor.copy(alpha = 0.10f),
                                            contentColor = accentColor,
                                            disabledContainerColor = palette.level2MetricWell,
                                            disabledContentColor = palette.textMuted
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("inspector_edit_node_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.node_inspector_edit),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        if (showAdmin || onOpenTelemetryHistory != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (showAdmin && onOpenRemoteAdmin != null) {
                                    OutlinedButton(
                                        onClick = { onOpenRemoteAdmin(node) },
                                        enabled = canProbeNode,
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            if (canProbeNode) HorizonColors.snrMarginal.copy(alpha = 0.8f) else palette.cardBorder
                                        ),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = HorizonColors.snrMarginal.copy(alpha = 0.12f),
                                            contentColor = HorizonColors.snrMarginal,
                                            disabledContainerColor = palette.level2MetricWell,
                                            disabledContentColor = palette.textMuted
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("inspector_remote_admin_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AdminPanelSettings,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.probe_admin),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (onOpenTelemetryHistory != null) {
                                    OutlinedButton(
                                        onClick = { onOpenTelemetryHistory(node) },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                        border = BorderStroke(1.dp, HorizonColors.accent.copy(alpha = 0.75f)),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = HorizonColors.accent.copy(alpha = 0.10f),
                                            contentColor = HorizonColors.accent
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("inspector_telemetry_history_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Timeline,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.inspector_telemetry_history),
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
}

@Composable
internal fun InspectorPendingBanner(
    text: String,
    accentColor: Color,
    testTag: String
) {
    Surface(
        color = accentColor.copy(alpha = 0.14f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.6f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Text(
            text = text,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = accentColor,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

@Composable
internal fun InspectorCardHeaderPillButton(
    label: String,
    icon: ImageVector,
    accentColor: Color,
    enabled: Boolean,
    isCooldown: Boolean,
    isSpinning: Boolean,
    contentDescription: String,
    testTag: String,
    enforceMinTouchTarget: Boolean = false,
    onClick: () -> Unit
) {
    val palette = LocalTacticalPalette.current
    val spinAngle = if (isSpinning) {
        val transition = rememberInfiniteTransition(label = "card_header_spin_$testTag")
        val angle by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "card_header_angle_$testTag"
        )
        angle
    } else 0f

    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(8.dp),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
        border = BorderStroke(
            1.dp,
            if (enabled || isSpinning) accentColor.copy(alpha = 0.8f) else palette.wellBorder
        ),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = palette.level2MetricWell,
            contentColor = accentColor,
            disabledContainerColor = palette.level2MetricWell.copy(alpha = 0.7f),
            disabledContentColor = if (isSpinning) accentColor else palette.textMuted
        ),
        modifier = Modifier
            .then(
                if (enforceMinTouchTarget) {
                    Modifier.heightIn(min = 48.dp)
                } else {
                    Modifier.height(30.dp)
                }
            )
            .alpha(if (isCooldown) 0.6f else 1f)
            .semantics { this.contentDescription = contentDescription }
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier
                .size(14.dp)
                .graphicsLayer { rotationZ = spinAngle }
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.labelSmall.tnum(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun InspectorSectionCard(
    title: String,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier,
    showBody: Boolean = true,
    updateKey: Any? = null,
    identityKey: Any? = Unit,
    updateAccentColor: Color = accentColor,
    updatedBadgeTestTag: String = "live_update_badge_pill",
    headerActions: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    TacticalStatusCard(
        statusBarColor = accentColor,
        updateKey = updateKey,
        identityKey = identityKey,
        updateAccentColor = updateAccentColor,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            TacticalCardHeader(
                icon = icon,
                iconTint = accentColor,
                title = title,
                updatedBadgeTestTag = updatedBadgeTestTag,
                trailingAction = if (headerActions != null) {
                    {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            content = headerActions
                        )
                    }
                } else null
            )
            if (showBody) {
                Spacer(modifier = Modifier.height(10.dp))
                content()
            }
        }
    }
}

@Composable
internal fun MetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    subValue: String? = null,
    changeTrigger: Any? = value,
    identityKey: Any? = label,
    accentColor: Color = Color.Unspecified
) {
    val resolvedAccent = if (accentColor == Color.Unspecified) HorizonColors.accent else accentColor
    AnimatedMetricWell(
        label = label,
        value = value,
        subValue = subValue,
        changeTrigger = changeTrigger,
        identityKey = identityKey,
        accentColor = resolvedAccent,
        modifier = modifier
    )
}

@Composable
fun StatusBadge(
    text: String,
    color: Color
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = text,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            color = color
        )
    }
}
