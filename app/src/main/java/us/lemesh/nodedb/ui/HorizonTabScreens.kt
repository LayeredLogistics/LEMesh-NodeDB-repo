package us.lemesh.nodedb.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.Terrain
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.data.BleSyncUiState
import us.lemesh.nodedb.data.LiveSyncStatus
import us.lemesh.nodedb.data.LiveSyncUiState
import us.lemesh.nodedb.data.LiveTravelTelemetry
import us.lemesh.nodedb.data.MeshChannelConfig
import us.lemesh.nodedb.data.MeshConversationSummary
import us.lemesh.nodedb.data.MeshMessageEntity
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.NodeMultiSampleAverages
import us.lemesh.nodedb.data.NodeTriageAlert
import us.lemesh.nodedb.data.TelemetryPollType
import us.lemesh.nodedb.data.TriageSeverity
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.HorizonShapes
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.flow.Flow

@Composable
fun HorizonChatsTab(
    allNodes: List<MeshNode>,
    selfNode: MeshNode?,
    bleSyncState: BleSyncUiState,
    channels: List<MeshChannelConfig>,
    summaries: List<MeshConversationSummary>,
    observeMessages: (String) -> Flow<List<MeshMessageEntity>>,
    liveTravelTelemetry: LiveTravelTelemetry,
    initialTab: CommsThreadTab,
    initialChannelIndex: Int,
    initialDmPeerNodeNum: Long?,
    onActiveConversationChange: (String?) -> Unit,
    onClearConversation: (String) -> Unit,
    onSendMessage: suspend (text: String, recipientNodeNum: Long, channelIndex: Int) -> Result<Long>,
    onRetryMessage: suspend (MeshMessageEntity) -> Result<Long>,
    tapbacks: Map<Long, List<us.lemesh.nodedb.data.MessageTapback>> = emptyMap(),
    onTapback: (MeshMessageEntity, String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
    useTwoPane: Boolean = false
) {
    MeshCommsSheetContent(
        allNodes = allNodes,
        selfNode = selfNode,
        bleSyncState = bleSyncState,
        channels = channels,
        summaries = summaries,
        observeMessages = observeMessages,
        liveTravelTelemetry = liveTravelTelemetry,
        initialTab = initialTab,
        initialChannelIndex = initialChannelIndex,
        initialDmPeerNodeNum = initialDmPeerNodeNum,
        onActiveConversationChange = onActiveConversationChange,
        onClearConversation = onClearConversation,
        onSendMessage = onSendMessage,
        onRetryMessage = onRetryMessage,
        tapbacks = tapbacks,
        onTapback = onTapback,
        onDismiss = {},
        embedded = true,
        useTwoPane = useTwoPane,
        modifier = modifier
            .fillMaxSize()
            .testTag("horizon_chats_tab")
    )
}

@Composable
fun HorizonNodesTab(
    allNodes: List<MeshNode>,
    selfNode: MeshNode?,
    bleSyncState: BleSyncUiState,
    bleLiveNodeLastHeardMs: Map<Int, Long>,
    liveTravelTelemetry: LiveTravelTelemetry,
    viewshedState: ViewshedUiState,
    bridgeState: BridgeUiState,
    nodeMultiSampleAverages: Map<Int, NodeMultiSampleAverages>,
    tracerouteCooldownSec: Int,
    onToggleFavorite: (MeshNode, Boolean) -> Unit,
    onMapAction: (MeshNode) -> Unit,
    onSetTxAction: (MeshNode) -> Boolean,
    onSetRxAction: (MeshNode) -> Boolean,
    onDmAction: (MeshNode) -> Unit,
    onStatsAction: (MeshNode) -> Unit,
    onTracerouteAction: ((MeshNode) -> Unit)?,
    onPollTelemetryAction: ((MeshNode, TelemetryPollType) -> Unit)?,
    onRemoteAdminAction: ((MeshNode) -> Unit)?,
    modifier: Modifier = Modifier,
    showAdvancedDetails: Boolean = true,
    useTwoPane: Boolean = false
) {
    NodeDirectorySheetContent(
        allNodes = allNodes,
        selfNode = selfNode,
        bleSyncState = bleSyncState,
        bleLiveNodeLastHeardMs = bleLiveNodeLastHeardMs,
        liveTravelTelemetry = liveTravelTelemetry,
        viewshedState = viewshedState,
        bridgeState = bridgeState,
        onToggleFavorite = onToggleFavorite,
        onMapAction = onMapAction,
        onSetTxAction = onSetTxAction,
        onSetRxAction = onSetRxAction,
        onDmAction = onDmAction,
        onStatsAction = onStatsAction,
        onDismiss = {},
        onTracerouteAction = onTracerouteAction,
        onPollTelemetryAction = onPollTelemetryAction,
        onRemoteAdminAction = onRemoteAdminAction,
        nodeMultiSampleAverages = nodeMultiSampleAverages,
        tracerouteCooldownSec = tracerouteCooldownSec,
        showCloseButton = false,
        showAdvancedDetails = showAdvancedDetails,
        enableListDetail = useTwoPane,
        modifier = modifier
            .fillMaxSize()
            .testTag("horizon_nodes_tab")
    )
}

@Composable
fun HorizonNetworkTab(
    nodeCount: Int,
    liveSyncState: LiveSyncUiState,
    mqttSynced: Boolean,
    onOpenLiveSync: () -> Unit,
    modifier: Modifier = Modifier,
    networkState: us.lemesh.nodedb.network.LemNetworkUiState = us.lemesh.nodedb.network.LemNetworkUiState(),
    onOpenNetworkSettings: () -> Unit = {},
    networkUplinkOptIn: Boolean = true,
    packetTickerEnabled: Boolean = false,
    onPacketTickerEnabledChange: (Boolean) -> Unit = {},
    radioLabel: String = "Radio offline",
    neighborLinkCount: Int = 0,
    useTwoPane: Boolean = false
) {
    val context = LocalContext.current
    val networkBody: @Composable () -> Unit = {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Network",
            style = MaterialTheme.typography.headlineSmall,
            color = HorizonColors.textMain,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = radioLabel,
            style = MaterialTheme.typography.bodyMedium,
            color = HorizonColors.textSub,
            modifier = Modifier.testTag("horizon_network_radio_status")
        )
        Text(
            text = "Live sync ${liveSyncState.status.name.lowercase()} via ${liveSyncState.config.transport.name}",
            style = MaterialTheme.typography.bodySmall,
            color = HorizonColors.textSub
        )
        Surface(
            color = if (mqttSynced) HorizonColors.snrStrong.copy(alpha = 0.16f) else HorizonColors.surfaceWell,
            shape = HorizonShapes.ChipShape,
            border = BorderStroke(1.dp, if (mqttSynced) HorizonColors.snrStrong else HorizonColors.borderCard),
            modifier = Modifier.testTag("horizon_network_mqtt_status")
        ) {
            Text(
                text = if (mqttSynced) "MQTT Synced" else "MQTT idle",
                color = if (mqttSynced) HorizonColors.snrStrong else HorizonColors.textSub,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
        Surface(
            onClick = onOpenNetworkSettings,
            color = HorizonColors.surfaceCard,
            shape = HorizonShapes.CardShape,
            border = BorderStroke(HorizonColors.borderWidthCard, HorizonColors.borderCard),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .testTag("horizon_network_lem_settings")
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Lake Effect account", color = HorizonColors.textMain, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = when (networkState.status) {
                            us.lemesh.nodedb.network.LemConnectionStatus.CONNECTED -> "Lake Effect Mesh is connected"
                            us.lemesh.nodedb.network.LemConnectionStatus.CONNECTING -> "Connecting to Lake Effect Mesh"
                            us.lemesh.nodedb.network.LemConnectionStatus.ERROR -> "Lake Effect Mesh needs attention"
                            us.lemesh.nodedb.network.LemConnectionStatus.SIGNED_OUT -> "Lake Effect Mesh is signed out"
                        },
                        color = HorizonColors.textSub,
                        fontSize = 12.sp
                    )
                }
                Icon(Icons.Rounded.ChevronRight, contentDescription = "Open Lake Effect network settings", tint = HorizonColors.textSub)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            NetworkStatCard("Heard", nodeCount.toString(), "nodes nearby", Modifier.weight(1f))
            NetworkStatCard("Links", neighborLinkCount.toString(), "neighbor links", Modifier.weight(1f))
        }
        Surface(
            color = HorizonColors.surfaceCard,
            shape = HorizonShapes.CardShape,
            border = BorderStroke(HorizonColors.borderWidthCard, HorizonColors.borderCard),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Community coverage", color = HorizonColors.textMain, fontWeight = FontWeight.SemiBold)
                Text(
                    text = networkState.health?.let { "Network health is available from the Lake Effect read API." }
                        ?: "Community coverage and health appear here after the Lake Effect network connects. Local NodeDB stays available either way.",
                    color = HorizonColors.textSub,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
        Surface(
            onClick = onOpenLiveSync,
            color = HorizonColors.surfaceCard,
            shape = HorizonShapes.CardShape,
            border = BorderStroke(HorizonColors.borderWidthCard, HorizonColors.borderCard),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .testTag("horizon_network_mqtt_login")
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("MQTT login", color = HorizonColors.textMain, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (networkUplinkOptIn) {
                            "Use your own broker credentials. The ingest token never ships in the app."
                        } else {
                            "Network uplink is off. Turn it on in About if you want community map updates. Nothing is uploaded without consent."
                        },
                        color = HorizonColors.textSub,
                        fontSize = 12.sp
                    )
                }
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = HorizonColors.textSub)
            }
        }
        Surface(
            color = HorizonColors.surfaceCard,
            shape = HorizonShapes.CardShape,
            border = BorderStroke(HorizonColors.borderWidthCard, HorizonColors.borderCard),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .testTag("horizon_network_packet_ticker_toggle")
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Packet ticker", color = HorizonColors.textMain, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Off by default. Turn on to show the live packet bar on the map.",
                        color = HorizonColors.textSub,
                        fontSize = 12.sp
                    )
                }
                Switch(
                    checked = packetTickerEnabled,
                    onCheckedChange = onPacketTickerEnabledChange
                )
            }
        }
        Surface(
            onClick = {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://lemesh.us")))
                }
            },
            color = HorizonColors.accent,
            shape = HorizonShapes.CardShape,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .testTag("horizon_network_open_site")
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text("Open lemesh.us", color = HorizonColors.onAccent, fontWeight = FontWeight.Bold)
                Spacer(Modifier.size(8.dp))
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = HorizonColors.onAccent)
            }
        }
    }
    }
    if (useTwoPane) {
        Row(
            modifier = modifier
                .fillMaxSize()
                .background(HorizonColors.backdrop)
                .testTag("horizon_network_tab")
        ) {
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) { networkBody() }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(16.dp)
                    .testTag("horizon_network_detail_pane"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Connection detail", color = HorizonColors.textMain, fontWeight = FontWeight.Bold)
                Text(radioLabel, color = HorizonColors.textSub)
                Text(
                    if (mqttSynced) "MQTT and Lake Effect Mesh are connected." else "MQTT is idle. Local NodeDB stays available.",
                    color = HorizonColors.textSub
                )
                Text("$neighborLinkCount neighbor links", color = HorizonColors.textMain)
                OutlinedLikeNetworkAction("MQTT login", onOpenLiveSync)
                OutlinedLikeNetworkAction("Lake Effect account", onOpenNetworkSettings)
            }
        }
    } else {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(HorizonColors.backdrop)
                .testTag("horizon_network_tab")
        ) { networkBody() }
    }
}

@Composable
private fun OutlinedLikeNetworkAction(label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        color = HorizonColors.surfaceCard,
        shape = HorizonShapes.CardShape,
        border = BorderStroke(HorizonColors.borderWidthCard, HorizonColors.borderCard),
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
    ) {
        Text(label, modifier = Modifier.padding(14.dp), color = HorizonColors.textMain, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun NetworkStatCard(label: String, value: String, subtitle: String, modifier: Modifier = Modifier) {
    Surface(
        color = HorizonColors.surfaceCard,
        shape = HorizonShapes.CardShape,
        border = BorderStroke(HorizonColors.borderWidthCard, HorizonColors.borderCard),
        modifier = modifier.heightIn(min = 88.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label.uppercase(), color = HorizonColors.textDim, fontSize = 11.sp, fontFamily = JetBrainsMonoFontFamily)
            Text(value, color = HorizonColors.accent, fontWeight = FontWeight.Bold, fontSize = 22.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = HorizonColors.textSub, fontSize = 12.sp)
        }
    }
}

data class HorizonToolTile(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector
)

val HorizonToolsCatalog = listOf(
    HorizonToolTile("los", "Line of Sight", "Check a path between two points", Icons.Rounded.Straighten),
    HorizonToolTile("viewshed", "Viewshed", "See what a site can reach", Icons.Rounded.CellTower),
    HorizonToolTile("bridge", "Bridge finder", "Find a relay between two sites", Icons.Rounded.Hub),
    HorizonToolTile("antenna", "Antenna alignment", "Aim with the compass", Icons.Rounded.Explore),
    HorizonToolTile("range", "Range test", "Send a short test burst", Icons.Rounded.Radar),
    HorizonToolTile("survey", "Survey logging", "Passive drive and survey log", Icons.Rounded.Timeline),
    HorizonToolTile("breadcrumbs", "Breadcrumbs", "Review and export the trail", Icons.Rounded.Map),
    HorizonToolTile("exports", "Exports", "KML, PNG, NodeDB, GPX", Icons.Rounded.Share),
    HorizonToolTile("settings", "Settings", "Map, radio, and about", Icons.Rounded.Tune)
)

private val DEVELOPER_TOOL_IDS = listOf(
    HorizonToolTile("lidar", "LIDAR planner", "Street-level viewshed", Icons.Rounded.Terrain),
    HorizonToolTile("firehose", "Packet firehose", "Live wire inspector", Icons.Rounded.GraphicEq),
    HorizonToolTile("admin", "Remote admin", "PKI config and reboot", Icons.Rounded.Tune),
    HorizonToolTile("topology", "3D topology", "Live mesh terrain view", Icons.Rounded.Hub),
    HorizonToolTile("heatmap", "Coverage heatmap", "Aggregate RSSI overlay", Icons.Rounded.Map),
    HorizonToolTile("traceroute", "Traceroute", "Hop path and SNR", Icons.Rounded.Route),
    HorizonToolTile("telemetry", "Node telemetry", "History charts and tracks", Icons.Rounded.Radar),
    HorizonToolTile("waypoints", "Waypoints", "Drop, share, and expire pins", Icons.Rounded.Map),
    HorizonToolTile("field", "Field logging", "Drive, survey, breadcrumbs", Icons.Rounded.Timeline)
)

fun horizonToolsFor(developerModeEnabled: Boolean): List<HorizonToolTile> =
    if (developerModeEnabled) HorizonToolsCatalog + DEVELOPER_TOOL_IDS else HorizonToolsCatalog

@Composable
fun HorizonToolsHub(
    onOpenTool: (String) -> Unit,
    modifier: Modifier = Modifier,
    showAdvancedDetails: Boolean = true,
    useTwoPane: Boolean = false
) {
    var helpToolId by remember { mutableStateOf<String?>(null) }
    var selectedToolId by rememberSaveableString("horizonSelectedToolId", "")
    val tiles = horizonToolsFor(showAdvancedDetails)
    if (useTwoPane) {
        Row(
            modifier = modifier
                .fillMaxSize()
                .background(HorizonColors.backdrop)
                .testTag("horizon_tools_hub")
        ) {
            Column(
                modifier = Modifier
                    .width(320.dp)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp)
                    .testTag("horizon_tools_list"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                tiles.forEach { tile ->
                    Surface(
                        onClick = {
                            selectedToolId = tile.id
                            onOpenTool(tile.id)
                        },
                        color = HorizonColors.surfaceCard,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(HorizonColors.borderWidthCard, HorizonColors.borderCard),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 64.dp)
                            .testTag("tools_tile_${tile.id}")
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(tile.title, color = HorizonColors.textMain, fontWeight = FontWeight.SemiBold)
                            Text(tile.subtitle, color = HorizonColors.textSub, fontSize = 12.sp)
                        }
                    }
                }
            }
            val selected = tiles.firstOrNull { it.id == selectedToolId } ?: tiles.firstOrNull()
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(20.dp)
                    .testTag("horizon_tools_detail_pane"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(selected?.title ?: "Select a tool", color = HorizonColors.textMain, fontWeight = FontWeight.Bold)
                Text(selected?.let { toolHelpText(it.id) } ?: "Pick a tool from the list.", color = HorizonColors.textSub)
                if (selected != null) {
                    Surface(
                        onClick = { onOpenTool(selected.id) },
                        color = HorizonColors.accent,
                        shape = HorizonShapes.CardShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("horizon_tools_open_selected")
                    ) {
                        Text(
                            "Open ${selected.title}",
                            color = HorizonColors.onAccent,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }
        }
        return
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(HorizonColors.backdrop)
            .testTag("horizon_tools_hub")
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text("Tools", style = MaterialTheme.typography.headlineSmall, color = HorizonColors.textMain, fontWeight = FontWeight.Bold)
            Text(
                if (showAdvancedDetails) "RF and field workbench" else "Everyday field tools. Developer tools stay hidden until developer mode is on.",
                color = HorizonColors.textSub,
                style = MaterialTheme.typography.bodyMedium
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            tiles.chunked(2).forEach { rowTiles ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowTiles.forEach { tile ->
                        Surface(
                            onClick = { onOpenTool(tile.id) },
                            color = HorizonColors.surfaceCard,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(HorizonColors.borderWidthCard, HorizonColors.borderCard),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 112.dp)
                                .testTag("tools_tile_${tile.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(tile.icon, contentDescription = tile.title, tint = HorizonColors.accent, modifier = Modifier.size(22.dp))
                                    Spacer(modifier = Modifier.weight(1f))
                                    IconButton(
                                        onClick = { helpToolId = tile.id },
                                        modifier = Modifier.testTag("tools_help_${tile.id}")
                                    ) {
                                        Icon(Icons.Rounded.HelpOutline, contentDescription = "What is ${tile.title}?", tint = HorizonColors.textSub)
                                    }
                                }
                                Text(tile.title, color = HorizonColors.textMain, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(tile.subtitle, color = HorizonColors.textSub, fontSize = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    if (rowTiles.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
    helpToolId?.let { id ->
        val tile = HorizonToolsCatalog.firstOrNull { it.id == id }
        AlertDialog(
            onDismissRequest = { helpToolId = null },
            title = { Text(tile?.title ?: "What is this?") },
            text = { Text(toolHelpText(id)) },
            confirmButton = { TextButton(onClick = { helpToolId = null }) { Text("Close") } }
        )
    }
}

@Composable
fun HorizonNotificationsInbox(
    alerts: List<NodeTriageAlert>,
    onInspectNode: (MeshNode) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(HorizonColors.backdrop)
            .testTag("horizon_notifications_inbox")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Notifications", style = MaterialTheme.typography.headlineSmall, color = HorizonColors.textMain, fontWeight = FontWeight.Bold)
                Text("Per-node power, solar, silent, and weak-RF alerts", color = HorizonColors.textSub, fontSize = 13.sp)
            }
            Text(
                text = "Close",
                color = HorizonColors.accent,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clickable(onClick = onDismiss)
                    .padding(12.dp)
                    .testTag("horizon_notifications_close")
            )
        }
        if (alerts.isEmpty()) {
            Text(
                text = "No node alerts right now.",
                color = HorizonColors.textSub,
                modifier = Modifier.padding(16.dp)
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(alerts, key = { it.stableKey }) { alert ->
                    val tint = when (alert.severity) {
                        TriageSeverity.CRITICAL -> HorizonColors.snrWeak
                        TriageSeverity.WARNING -> HorizonColors.snrMarginal
                    }
                    Surface(
                        onClick = { onInspectNode(alert.node) },
                        color = HorizonColors.surfaceCard,
                        shape = HorizonShapes.CardShape,
                        border = BorderStroke(1.dp, tint.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 64.dp)
                            .testTag("horizon_alert_${alert.node.id}")
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(alert.node.displayLongName, color = HorizonColors.textMain, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = alert.reasons.joinToString(" • ").ifBlank { alert.primaryCategory.name },
                                color = tint,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}
