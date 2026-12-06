package us.lemesh.nodedb.ui

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.meshtastic.proto.PortNum
import us.lemesh.nodedb.data.BleConnectionStatus
import us.lemesh.nodedb.data.BleSyncUiState
import us.lemesh.nodedb.data.DecodedTraceroute
import us.lemesh.nodedb.data.FirehoseCategory
import us.lemesh.nodedb.data.FirehoseFilterState
import us.lemesh.nodedb.data.FirmwareLogLevel
import us.lemesh.nodedb.data.FirmwareLogLine
import us.lemesh.nodedb.data.HopFilter
import us.lemesh.nodedb.data.LivePacketEvent
import us.lemesh.nodedb.data.LiveSyncStatus
import us.lemesh.nodedb.data.LiveSyncUiState
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.MeshtasticBleParser
import us.lemesh.nodedb.data.MeshtasticBleRepository
import us.lemesh.nodedb.data.MeshtasticWireInspector
import us.lemesh.nodedb.data.SignalFilter
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.HorizonDimens
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.NodeMqttSlate
import us.lemesh.nodedb.ui.theme.formatMetricAnnotatedString
import us.lemesh.nodedb.ui.theme.tnum
import java.util.Locale

private data class FirehoseNodeFilterOption(
    val nodeNum: Int,
    val label: String,
    val hexId: String
)

internal enum class DiagnosticsSheetTab(val title: String) {
    FIREHOSE("Packet Firehose"),
    FIRMWARE_LOGS("Firmware Logs")
}

internal fun formatRelativeAgeShort(ageMs: Long): String {
    val secs = (ageMs / 1_000L).coerceAtLeast(0L)
    return when {
        secs < 60L -> "${secs}s ago"
        secs < 3_600L -> "${secs / 60L}m ${secs % 60L}s ago"
        else -> "${secs / 3_600L}h ${(secs % 3_600L) / 60L}m ago"
    }
}

internal fun resolvePacketSenderName(
    event: LivePacketEvent,
    allNodes: List<MeshNode>
): String {
    val current = event.fromDisplayName.trim()
    if (current.isNotEmpty() && !current.startsWith("!") && current != "Unknown") {
        return current
    }
    val unsignedNum = MeshtasticBleParser.unsignedNodeNum(event.fromNodeNum)
    val match = allNodes.firstOrNull { node ->
        (unsignedNum > 0L && node.num == unsignedNum) ||
            node.id.equals(event.fromNodeIdHex, ignoreCase = true)
    }
    return match?.displayShortName?.takeIf { it.isNotBlank() }
        ?: match?.displayLongName?.takeIf { it.isNotBlank() }
        ?: current.ifEmpty { event.fromNodeIdHex }
}

internal fun buildTickerMarqueeText(
    events: List<LivePacketEvent>,
    allNodes: List<MeshNode>,
    nowMs: Long,
    isConnected: Boolean,
    isReconnecting: Boolean = false
): String {
    val latestSystemAlert = if (isReconnecting || events.lastOrNull()?.isSystemAlert == true) {
        events.lastOrNull { it.isSystemAlert }
    } else {
        null
    }
    val alertPrefix = latestSystemAlert?.let { alert ->
        val ts = MeshtasticWireInspector.formatTimestampSeconds(alert.timestampMs)
        "[$ts] ${alert.decodedSummary}"
    } ?: if (isReconnecting && events.isEmpty()) {
        "[DISCONNECTED — Auto-reconnecting...]"
    } else {
        null
    }

    if (events.isEmpty()) {
        return alertPrefix ?: if (isConnected) {
            "Connected — awaiting incoming packets  •  Tap to open Packet Firehose & Raw Logs"
        } else {
            "Tap to open Packet Firehose & Raw Logs"
        }
    }

    val latestBySender = LinkedHashMap<Int, LivePacketEvent>()
    for (i in events.lastIndex downTo 0) {
        val evt = events[i]
        if (evt.isSystemAlert) continue
        if (evt.fromNodeNum == 0 && evt.portName == "MALFORMED") continue
        if (!latestBySender.containsKey(evt.fromNodeNum)) {
            latestBySender[evt.fromNodeNum] = evt
            if (latestBySender.size >= 12) break
        }
    }
    if (latestBySender.isEmpty()) {
        return alertPrefix ?: "Tap to inspect ${events.size} captured frame(s) in Packet Firehose"
    }

    val senderSummary = latestBySender.values.joinToString("  •  ") { evt ->
        val name = resolvePacketSenderName(evt, allNodes)
        val age = formatRelativeAgeShort((nowMs - evt.timestampMs).coerceAtLeast(0L))
        if (evt.portNum == PortNum.TEXT_MESSAGE_APP.value && !evt.isRoutingError) {
            val rawSummary = evt.decodedSummary.trim()
                .removePrefix("Msg:")
                .trim()
                .removeSurrounding("\"")
                .trim()
            val preview = if (rawSummary.length > 36) "${rawSummary.take(33)}…" else rawSummary
            val snrPart = evt.rxSnr?.let { String.format(Locale.US, " (%+.1fdB)", it) }.orEmpty()
            if (preview.isNotEmpty()) {
                "[MSG] $name: $preview$snrPart $age"
            } else {
                "[MSG] $name$snrPart $age"
            }
        } else {
            val shortPort = when {
                evt.isRoutingError -> "ERR:${evt.routingErrorName ?: "ROUTING"}"
                evt.portNum == PortNum.POSITION_APP.value -> "POS"
                evt.portNum == PortNum.NODEINFO_APP.value -> "NODEINFO"
                evt.portNum == PortNum.TELEMETRY_APP.value -> "TELEM"
                evt.portNum == PortNum.TEXT_MESSAGE_APP.value -> "MSG"
                evt.portNum == PortNum.ROUTING_APP.value -> "ROUTE"
                evt.portNum == PortNum.TRACEROUTE_APP.value -> "TRACE"
                evt.portNum == PortNum.NEIGHBORINFO_APP.value -> "NEIGHBOR"
                evt.portNum == PortNum.ADMIN_APP.value -> "ADMIN"
                else -> evt.portName.removeSuffix("_APP")
            }
            val metric = when {
                evt.isRoutingError -> null
                evt.portNum == PortNum.TELEMETRY_APP.value -> {
                    Regex("(\\d+%)").find(evt.decodedSummary)?.groupValues?.getOrNull(1)
                        ?: evt.rxSnr?.let { String.format(Locale.US, "%+.1fdB", it) }
                }
                evt.rxSnr != null -> String.format(Locale.US, "%+.1fdB", evt.rxSnr)
                else -> null
            }
            val tagBody = listOfNotNull(shortPort, metric, age).joinToString(" ")
            "$name [$tagBody]"
        }
    }
    return if (alertPrefix != null) "$alertPrefix  •  $senderSummary" else senderSummary
}

/**
 * Full-width pinned top ticker bar displaying live connection pulse dot, 1s ticking relative timer,
 * and horizontally scrolling marquee of recent radio packet activity.
 */
@Composable
internal fun LiveNodeTickerBar(
    packetFirehose: List<LivePacketEvent>,
    allNodes: List<MeshNode>,
    lastPacketTimestampMs: Long?,
    bleSyncState: BleSyncUiState,
    liveSyncState: LiveSyncUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    applyStatusBarPadding: Boolean = true,
    onOpenComms: (() -> Unit)? = null
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var isPulsing by remember { mutableStateOf(false) }
    val pulseScale = remember { Animatable(1f) }

    LaunchedEffect(lastPacketTimestampMs) {
        nowMs = System.currentTimeMillis()
        if (lastPacketTimestampMs != null) {
            isPulsing = true
            repeat(2) {
                pulseScale.animateTo(1.55f, tween(375, easing = FastOutSlowInEasing))
                pulseScale.animateTo(1.0f, tween(375, easing = FastOutSlowInEasing))
            }
            isPulsing = false
        } else {
            isPulsing = false
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    val isConnected = bleSyncState.status == BleConnectionStatus.CONNECTED ||
        bleSyncState.status == BleConnectionStatus.SYNCING ||
        liveSyncState.status == LiveSyncStatus.CONNECTED
    val isReconnecting = bleSyncState.status == BleConnectionStatus.RECONNECTING
    val reconnectingDotColor = if (isReconnecting) {
        val transition = rememberInfiniteTransition(label = "ticker_reconnect_pulse")
        val animated by transition.animateColor(
            initialValue = HorizonColors.snrWeak,
            targetValue = HorizonColors.snrMarginal,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 700),
                repeatMode = RepeatMode.Reverse
            ),
            label = "ticker_reconnect_dot_color"
        )
        animated
    } else {
        HorizonColors.snrMarginal
    }

    val elapsedSinceLastMs = lastPacketTimestampMs?.let { (nowMs - it).coerceAtLeast(0L) }
    val dotColor = when {
        isReconnecting -> reconnectingDotColor
        isPulsing -> HorizonColors.snrStrong
        !isConnected -> NodeMqttSlate
        elapsedSinceLastMs != null && elapsedSinceLastMs > 60_000L -> HorizonColors.snrMarginal
        else -> HorizonColors.snrStrong
    }
    val relativeTimerText = when {
        isReconnecting -> "Reconnecting #${bleSyncState.reconnectAttempt.coerceAtLeast(1)}"
        elapsedSinceLastMs != null -> "Last update: ${formatRelativeAgeShort(elapsedSinceLastMs)}"
        else -> "BLE Ready"
    }
    val marqueeText = remember(packetFirehose, allNodes, nowMs / 1_000L, isConnected, isReconnecting) {
        buildTickerMarqueeText(
            events = packetFirehose,
            allNodes = allNodes,
            nowMs = nowMs,
            isConnected = isConnected,
            isReconnecting = isReconnecting
        )
    }
    val errorCount = remember(packetFirehose) {
        packetFirehose.count { it.isRoutingError }
    }
    val latestPacketIsText = remember(packetFirehose) {
        packetFirehose.lastOrNull { !it.isSystemAlert }?.portNum == PortNum.TEXT_MESSAGE_APP.value
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(HorizonColors.backdrop)
            .then(if (applyStatusBarPadding) Modifier.statusBarsPadding() else Modifier)
            .testTag("status_bar_backing_container")
    ) {
        Surface(
            color = HorizonColors.navChrome,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .semantics {
                    contentDescription = "Live Node Ticker, $relativeTimerText. Tap to open Packet Firehose."
                }
                .testTag("live_node_ticker_bar")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(HorizonDimens.TickerHeight)
                        .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier.size(12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (isPulsing) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .scale(pulseScale.value)
                                .clip(CircleShape)
                                .background(HorizonColors.snrStrong.copy(alpha = 0.36f))
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                            .semantics(mergeDescendants = true) {}
                            .testTag("live_ticker_status_dot")
                    )
                }

                Text(
                    text = relativeTimerText,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.labelSmall.tnum(),
                    color = when {
                        isReconnecting -> HorizonColors.snrMarginal
                        isPulsing -> HorizonColors.snrStrong
                        else -> HorizonColors.textMain
                    },
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .semantics(mergeDescendants = true) {}
                        .testTag("live_ticker_timer_text")
                )

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(12.dp)
                        .background(HorizonColors.borderCard)
                )

                Text(
                    text = marqueeText,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    color = if (isReconnecting) HorizonColors.snrMarginal else HorizonColors.textSub,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier
                        .weight(1f)
                        .basicMarquee(iterations = Int.MAX_VALUE)
                        .semantics(mergeDescendants = true) {}
                        .testTag("live_ticker_marquee_text")
                )

                if (errorCount > 0) {
                    Surface(
                        color = HorizonColors.snrWeak.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, HorizonColors.snrWeak.copy(alpha = 0.65f))
                    ) {
                        Text(
                            text = "${errorCount} ERR",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelSmall.tnum(),
                            color = HorizonColors.snrWeak,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                } else if (latestPacketIsText && onOpenComms != null) {
                    Surface(
                        onClick = onOpenComms,
                        color = HorizonColors.snrStrong.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, HorizonColors.snrStrong.copy(alpha = 0.75f)),
                        modifier = Modifier.testTag("ticker_msg_open_comms")
                    ) {
                        Text(
                            text = "MSG",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = HorizonColors.snrStrong,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                } else {
                    Icon(
                        imageVector = Icons.Default.Terminal,
                        contentDescription = null,
                        tint = HorizonColors.textDim,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
            HorizontalDivider(thickness = 1.dp, color = HorizonColors.borderCard)
            }
        }
    }
}

internal fun resolvePacketDestinationName(
    event: LivePacketEvent,
    allNodes: List<MeshNode>
): String {
    val unsigned = MeshtasticBleParser.unsignedNodeNum(event.toNodeNum)
    if (event.toNodeNum == -1 || event.toNodeNum == 0 || unsigned == 0xFFFFFFFFL) {
        return "ALL"
    }
    val hex = event.toNodeIdHex
    val match = allNodes.firstOrNull { node ->
        (unsigned > 0L && node.num == unsigned) || node.id.equals(hex, ignoreCase = true)
    }
    val short = match?.displayShortName?.takeIf { it.isNotBlank() && !it.startsWith("!") }
    return if (short != null) "$short ($hex)" else hex
}

internal fun resolveOrStubInspectableNode(
    event: LivePacketEvent,
    allNodes: List<MeshNode>
): MeshNode? {
    if (event.isSystemAlert || event.fromNodeNum == 0 || event.fromNodeNum == -1) return null
    val unsigned = MeshtasticBleParser.unsignedNodeNum(event.fromNodeNum)
    if (unsigned == 0L || unsigned == 0xFFFFFFFFL) return null
    val hex = event.fromNodeIdHex
    val existing = allNodes.firstOrNull { node ->
        (node.num == unsigned) || node.id.equals(hex, ignoreCase = true)
    }
    if (existing != null) return existing
    val label = event.fromDisplayName.trim().takeIf { it.isNotEmpty() && !it.equals("Unknown", ignoreCase = true) }
        ?: hex.removePrefix("!").takeLast(4)
    return MeshNode(
        num = unsigned,
        id = hex,
        longName = label,
        shortName = label.take(4),
        hwModel = "UNKNOWN",
        role = "CLIENT",
        latitude = null,
        longitude = null,
        altitude = null,
        hopsAway = event.hopsUsed,
        viaMqtt = false,
        isFavorite = false,
        isSelf = false,
        snr = event.rxSnr?.toDouble(),
        rssi = event.rxRssi,
        lastHeard = event.timestampMs / 1000L,
        deviceMetrics = null,
        environmentMetrics = null,
        rawJson = "{}"
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PacketFirehoseSheet(
    packetFirehose: List<LivePacketEvent>,
    firmwareLogs: List<FirmwareLogLine>,
    allNodes: List<MeshNode>,
    onClearPackets: () -> Unit,
    onClearFirmwareLogs: () -> Unit,
    onDismiss: () -> Unit,
    filterState: FirehoseFilterState? = null,
    onFilterStateChange: ((FirehoseFilterState) -> Unit)? = null,
    onPlotTraceroute: ((DecodedTraceroute) -> Unit)? = null,
    onInspectNode: ((MeshNode) -> Unit)? = null
) {
    val palette = LocalTacticalPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var selectedTab by rememberSaveable { mutableStateOf(DiagnosticsSheetTab.FIREHOSE) }
    var localFilterState by remember { mutableStateOf(FirehoseFilterState()) }
    val activeFilter = filterState ?: localFilterState
    val updateFilter: (FirehoseFilterState) -> Unit = { next ->
        if (onFilterStateChange != null) {
            onFilterStateChange(next)
        } else {
            localFilterState = next
        }
    }

    var isPaused by rememberSaveable { mutableStateOf(false) }
    var pausedPacketsSnapshot by remember { mutableStateOf<List<LivePacketEvent>>(emptyList()) }
    var pausedLogsSnapshot by remember { mutableStateOf<List<FirmwareLogLine>>(emptyList()) }
    var inspectedPacket by remember { mutableStateOf<LivePacketEvent?>(null) }
    var logSearchQuery by rememberSaveable { mutableStateOf("") }
    var copiedLogsFeedback by remember { mutableStateOf(false) }

    LaunchedEffect(copiedLogsFeedback) {
        if (copiedLogsFeedback) {
            delay(1_800L)
            copiedLogsFeedback = false
        }
    }

    val displayedSourcePackets = if (isPaused) pausedPacketsSnapshot else packetFirehose
    val displayedSourceLogs = if (isPaused) pausedLogsSnapshot else firmwareLogs
    val queuedWhilePaused = if (isPaused) {
        (packetFirehose.size - pausedPacketsSnapshot.size).coerceAtLeast(0) +
            (firmwareLogs.size - pausedLogsSnapshot.size).coerceAtLeast(0)
    } else {
        0
    }

    val filteredPacketsChronological = remember(displayedSourcePackets, activeFilter, allNodes) {
        MeshtasticWireInspector.filterPackets(
            packets = displayedSourcePackets,
            filter = activeFilter,
            allNodes = allNodes
        )
    }
    val filteredPackets = remember(filteredPacketsChronological) {
        filteredPacketsChronological.asReversed()
    }

    val filteredLogs = remember(displayedSourceLogs, logSearchQuery) {
        val q = logSearchQuery.trim().lowercase(Locale.US)
        if (q.isEmpty()) {
            displayedSourceLogs
        } else {
            displayedSourceLogs.filter { line ->
                line.message.lowercase(Locale.US).contains(q) ||
                    line.source.lowercase(Locale.US).contains(q) ||
                    line.level.label.lowercase(Locale.US).contains(q)
            }
        }
    }

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000L)
            nowMs = System.currentTimeMillis()
        }
    }
    LaunchedEffect(packetFirehose.lastOrNull()?.id) {
        nowMs = System.currentTimeMillis()
    }

    val packetsPerMinute = remember(packetFirehose, nowMs / 1_000L) {
        val cutoff = nowMs - 60_000L
        packetFirehose.count { !it.isSystemAlert && it.timestampMs >= cutoff }
    }

    val routingErrorCount = remember(displayedSourcePackets) {
        displayedSourcePackets.count { it.isRoutingError }
    }

    ModalBottomSheet(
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
                .fillMaxHeight(0.95f)
                .navigationBarsPadding()
                .testTag("packet_firehose_sheet")
        ) {
            // Compact Sheet Header + Live Rate + Stream Controls
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 0.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Live BLE Packet Firehose",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("firehose_sheet_title")
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        IconButton(
                            onClick = {
                                val activeCriteria = activeFilter.activeCriteriaDescriptions(allNodes)
                                val dump = MeshtasticWireInspector.buildDiagnosticShareDump(
                                    packets = filteredPacketsChronological,
                                    logs = filteredLogs,
                                    activeFilters = activeCriteria
                                )
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "LEMesh Horizon Radio Diagnostics")
                                    putExtra(Intent.EXTRA_TEXT, dump)
                                }
                                runCatching {
                                    context.startActivity(
                                        Intent.createChooser(sendIntent, "Share / Export Logs")
                                    )
                                }
                            },
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("firehose_share_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "Share or export logs",
                                tint = HorizonColors.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("firehose_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close Packet Firehose",
                                tint = palette.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (isPaused && queuedWhilePaused > 0) {
                            "Paused (+$queuedWhilePaused queued) • $packetsPerMinute pkts/min"
                        } else if (isPaused) {
                            "Stream paused • $packetsPerMinute pkts/min"
                        } else {
                            "$packetsPerMinute pkts/min • ${packetFirehose.size}/${MeshtasticBleRepository.MAX_FIREHOSE_EVENTS} buffered • ${firmwareLogs.size} logs"
                        },
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        style = MaterialTheme.typography.labelSmall.tnum(),
                        color = if (isPaused) HorizonColors.snrMarginal else HorizonColors.accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("firehose_rate_subtitle")
                    )

                    Surface(
                        onClick = {
                            if (!isPaused) {
                                pausedPacketsSnapshot = packetFirehose
                                pausedLogsSnapshot = firmwareLogs
                                isPaused = true
                            } else {
                                isPaused = false
                            }
                        },
                        shape = RoundedCornerShape(7.dp),
                        color = if (isPaused) HorizonColors.snrStrong.copy(alpha = 0.16f) else palette.level1CardSurface,
                        border = BorderStroke(
                            1.dp,
                            if (isPaused) HorizonColors.snrStrong.copy(alpha = 0.75f) else palette.cardBorder
                        ),
                        modifier = Modifier.testTag("firehose_pause_toggle")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                contentDescription = if (isPaused) "Resume stream" else "Pause stream",
                                tint = if (isPaused) HorizonColors.snrStrong else palette.textPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (isPaused) "Resume" else "Pause",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isPaused) HorizonColors.snrStrong else palette.textPrimary,
                                maxLines = 1
                            )
                        }
                    }

                    Surface(
                        onClick = {
                            if (selectedTab == DiagnosticsSheetTab.FIREHOSE) {
                                pausedPacketsSnapshot = emptyList()
                                onClearPackets()
                            } else {
                                pausedLogsSnapshot = emptyList()
                                onClearFirmwareLogs()
                            }
                        },
                        shape = RoundedCornerShape(7.dp),
                        color = palette.level1CardSurface,
                        border = BorderStroke(1.dp, palette.cardBorder),
                        modifier = Modifier.testTag("firehose_clear_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteSweep,
                                contentDescription = "Clear",
                                tint = palette.textSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Clear",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.textSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Two Top Tabs
            TabRow(
                selectedTabIndex = selectedTab.ordinal,
                containerColor = palette.level1CardSurface,
                contentColor = HorizonColors.accent,
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab.ordinal]),
                        color = HorizonColors.accent
                    )
                },
                divider = { HorizontalDivider(color = palette.cardBorder) }
            ) {
                Tab(
                    selected = selectedTab == DiagnosticsSheetTab.FIREHOSE,
                    onClick = { selectedTab = DiagnosticsSheetTab.FIREHOSE },
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(DiagnosticsSheetTab.FIREHOSE.title, maxLines = 1)
                            if (routingErrorCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(HorizonColors.snrWeak)
                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                ) {
                                    Text(
                                        text = routingErrorCount.toString(),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = HorizonColors.onAccent
                                    )
                                }
                            }
                        }
                    },
                    selectedContentColor = HorizonColors.accent,
                    unselectedContentColor = palette.textSecondary,
                    modifier = Modifier.testTag("firehose_tab_packets")
                )
                Tab(
                    selected = selectedTab == DiagnosticsSheetTab.FIRMWARE_LOGS,
                    onClick = { selectedTab = DiagnosticsSheetTab.FIRMWARE_LOGS },
                    text = {
                        Text(
                            text = "${DiagnosticsSheetTab.FIRMWARE_LOGS.title} (${displayedSourceLogs.size})",
                            maxLines = 1
                        )
                    },
                    selectedContentColor = HorizonColors.accent,
                    unselectedContentColor = palette.textSecondary,
                    modifier = Modifier.testTag("firehose_tab_logs")
                )
            }

            when (selectedTab) {
                DiagnosticsSheetTab.FIREHOSE -> {
                    PacketFirehoseTabContent(
                        filteredPackets = filteredPackets,
                        totalPacketCount = displayedSourcePackets.size,
                        sourcePackets = displayedSourcePackets,
                        filterState = activeFilter,
                        allNodes = allNodes,
                        isPaused = isPaused,
                        onFilterStateChange = updateFilter,
                        onInspectPacket = { inspectedPacket = it },
                        onPlotTraceroute = onPlotTraceroute,
                        onInspectNode = onInspectNode
                    )
                }

                DiagnosticsSheetTab.FIRMWARE_LOGS -> {
                    FirmwareLogsTabContent(
                        logs = filteredLogs,
                        searchQuery = logSearchQuery,
                        isPaused = isPaused,
                        copiedFeedback = copiedLogsFeedback,
                        onSearchQueryChange = { logSearchQuery = it },
                        onCopyLogs = {
                            val text = filteredLogs.joinToString("\n") { line ->
                                val ts = MeshtasticWireInspector.formatTimestampSeconds(line.timestampMs)
                                val src = line.source.ifBlank { "firmware" }
                                "[$ts] ${line.level.label.padEnd(5)} [$src] ${line.message}"
                            }
                            clipboard.setText(AnnotatedString(text))
                            copiedLogsFeedback = true
                        }
                    )
                }
            }
        }
    }

    inspectedPacket?.let { packet ->
        RawPacketInspectorDialog(
            packet = packet,
            allNodes = allNodes,
            onDismiss = { inspectedPacket = null }
        )
    }
}

@Composable
private fun PacketFirehoseTabContent(
    filteredPackets: List<LivePacketEvent>,
    totalPacketCount: Int,
    sourcePackets: List<LivePacketEvent>,
    filterState: FirehoseFilterState,
    allNodes: List<MeshNode>,
    isPaused: Boolean,
    onFilterStateChange: (FirehoseFilterState) -> Unit,
    onInspectPacket: (LivePacketEvent) -> Unit,
    onPlotTraceroute: ((DecodedTraceroute) -> Unit)? = null,
    onInspectNode: ((MeshNode) -> Unit)? = null
) {
    val listState = rememberLazyListState()
    var isFilterBarExpanded by rememberSaveable { mutableStateOf(true) }
    var nodeDropdownExpanded by remember { mutableStateOf(false) }

    val availableNodeOptions = remember(sourcePackets, allNodes) {
        val seenByNum = LinkedHashMap<Int, FirehoseNodeFilterOption>()
        for (i in sourcePackets.lastIndex downTo 0) {
            val pkt = sourcePackets[i]
            val num = pkt.fromNodeNum
            if (num != 0 && num != -1 && !seenByNum.containsKey(num)) {
                val label = resolvePacketSenderName(pkt, allNodes)
                seenByNum[num] = FirehoseNodeFilterOption(
                    nodeNum = num,
                    label = label,
                    hexId = pkt.fromNodeIdHex
                )
            }
        }
        seenByNum.values.sortedBy { it.label.lowercase(Locale.US) }
    }

    val selectedNodeLabel = remember(filterState.selectedNodeNum, availableNodeOptions, allNodes) {
        val num = filterState.selectedNodeNum ?: return@remember "Node"
        availableNodeOptions.firstOrNull { it.nodeNum == num }?.let { "${it.label} (${it.hexId})" }
            ?: run {
                val uNum = MeshtasticBleParser.unsignedNodeNum(num)
                val hex = MeshtasticBleParser.formatNodeId(uNum)
                val match = allNodes.firstOrNull {
                    (uNum > 0L && it.num == uNum) || it.id.equals(hex, ignoreCase = true)
                }
                match?.displayShortName?.takeIf { it.isNotBlank() }?.let { "$it ($hex)" } ?: hex
            }
    }

    LaunchedEffect(filteredPackets.firstOrNull()?.id, isPaused) {
        if (!isPaused && filteredPackets.isNotEmpty() && listState.firstVisibleItemIndex <= 1) {
            listState.scrollToItem(0)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Collapsible Multi-Axis Filter Bar
        AnimatedVisibility(visible = isFilterBarExpanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(HorizonColors.surfaceCard)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = filterState.searchQuery,
                        onValueChange = { onFilterStateChange(filterState.copy(searchQuery = it)) },
                        placeholder = {
                            Text(
                                text = "Search node, !hex, payload...",
                                style = MaterialTheme.typography.bodySmall,
                                color = HorizonColors.textDim,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "Search packets",
                                tint = HorizonColors.textDim,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        trailingIcon = {
                            if (filterState.searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { onFilterStateChange(filterState.copy(searchQuery = "")) },
                                    modifier = Modifier.testTag("firehose_search_clear")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Clear search",
                                        tint = HorizonColors.textSub,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(
                            color = HorizonColors.textMain,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = HorizonColors.accent,
                            unfocusedBorderColor = HorizonColors.borderCard,
                            focusedContainerColor = HorizonColors.surfaceWell,
                            unfocusedContainerColor = HorizonColors.surfaceWell,
                            cursorColor = HorizonColors.accent
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("firehose_search_input")
                    )

                    Box {
                        val nodeSelected = filterState.selectedNodeNum != null
                        FilterChip(
                            selected = nodeSelected,
                            onClick = { nodeDropdownExpanded = true },
                            label = {
                                Text(
                                    text = selectedNodeLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Default.ArrowDropDown,
                                    contentDescription = "Select node filter",
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = HorizonColors.snrMarginal.copy(alpha = 0.2f),
                                selectedLabelColor = HorizonColors.snrMarginal,
                                containerColor = HorizonColors.surfaceWell,
                                labelColor = HorizonColors.textSub
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = nodeSelected,
                                borderColor = HorizonColors.borderCard,
                                selectedBorderColor = HorizonColors.snrMarginal
                            ),
                            modifier = Modifier.testTag("firehose_node_filter_chip")
                        )

                        DropdownMenu(
                            expanded = nodeDropdownExpanded,
                            onDismissRequest = { nodeDropdownExpanded = false },
                            modifier = Modifier
                                .background(HorizonColors.surfaceCard)
                                .testTag("firehose_node_dropdown_menu")
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "All Nodes",
                                        color = if (filterState.selectedNodeNum == null) HorizonColors.snrStrong else HorizonColors.textMain,
                                        fontWeight = if (filterState.selectedNodeNum == null) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                onClick = {
                                    onFilterStateChange(filterState.copy(selectedNodeNum = null))
                                    nodeDropdownExpanded = false
                                },
                                modifier = Modifier.testTag("firehose_node_option_all")
                            )
                            availableNodeOptions.forEach { option ->
                                val isChosen = filterState.selectedNodeNum == option.nodeNum
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "${option.label} (${option.hexId})",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 12.sp,
                                            color = if (isChosen) HorizonColors.snrMarginal else HorizonColors.textMain
                                        )
                                    },
                                    onClick = {
                                        onFilterStateChange(filterState.copy(selectedNodeNum = option.nodeNum))
                                        nodeDropdownExpanded = false
                                    },
                                    modifier = Modifier.testTag("firehose_node_option_${option.hexId}")
                                )
                            }
                        }
                    }
                }

                // Packet Type chips: All | Telemetry | Position | NodeInfo | RF / Trace | Text / Admin | Errors Only
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val isAllSelected = filterState.selectedCategories.isEmpty() && !filterState.errorsOnly
                    FilterChip(
                        selected = isAllSelected,
                        onClick = {
                            onFilterStateChange(
                                filterState.copy(
                                    selectedCategories = emptySet(),
                                    errorsOnly = false
                                )
                            )
                        },
                        label = {
                            Text(
                                text = "All",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = HorizonColors.snrStrong.copy(alpha = 0.2f),
                            selectedLabelColor = HorizonColors.snrStrong,
                            containerColor = HorizonColors.surfaceWell,
                            labelColor = HorizonColors.textSub
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isAllSelected,
                            borderColor = HorizonColors.borderCard,
                            selectedBorderColor = HorizonColors.snrStrong
                        ),
                        modifier = Modifier.testTag("firehose_filter_all")
                    )

                    FilterChip(
                        selected = filterState.errorsOnly,
                        onClick = {
                            onFilterStateChange(filterState.copy(errorsOnly = !filterState.errorsOnly))
                        },
                        label = {
                            Text(
                                text = "Errors Only",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = HorizonColors.snrWeak.copy(alpha = 0.2f),
                            selectedLabelColor = HorizonColors.snrWeak,
                            containerColor = HorizonColors.surfaceWell,
                            labelColor = HorizonColors.textSub
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = filterState.errorsOnly,
                            borderColor = HorizonColors.borderCard,
                            selectedBorderColor = HorizonColors.snrWeak
                        ),
                        modifier = Modifier.testTag("firehose_filter_errors")
                    )

                    listOf(
                        FirehoseCategory.TELEMETRY,
                        FirehoseCategory.POSITION,
                        FirehoseCategory.NODEINFO
                    ).forEach { category ->
                        val isSelected = category in filterState.selectedCategories
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                val nextCats = if (isSelected) {
                                    filterState.selectedCategories - category
                                } else {
                                    filterState.selectedCategories + category
                                }
                                onFilterStateChange(filterState.copy(selectedCategories = nextCats))
                            },
                            label = {
                                Text(
                                    text = category.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = HorizonColors.accent.copy(alpha = 0.2f),
                                selectedLabelColor = HorizonColors.accent,
                                containerColor = HorizonColors.surfaceWell,
                                labelColor = HorizonColors.textSub
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = HorizonColors.borderCard,
                                selectedBorderColor = HorizonColors.accent
                            ),
                            modifier = Modifier.testTag(category.tag)
                        )
                    }

                    val rfTraceCategories = setOf(FirehoseCategory.ROUTING, FirehoseCategory.TRACEROUTE)
                    val isRfTraceSelected = rfTraceCategories.any { it in filterState.selectedCategories }
                    FilterChip(
                        selected = isRfTraceSelected,
                        onClick = {
                            val nextCats = if (isRfTraceSelected) {
                                filterState.selectedCategories - rfTraceCategories
                            } else {
                                filterState.selectedCategories + rfTraceCategories
                            }
                            onFilterStateChange(filterState.copy(selectedCategories = nextCats))
                        },
                        label = {
                            Text(
                                text = "RF / Trace",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = HorizonColors.accent.copy(alpha = 0.2f),
                            selectedLabelColor = HorizonColors.accent,
                            containerColor = HorizonColors.surfaceWell,
                            labelColor = HorizonColors.textSub
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isRfTraceSelected,
                            borderColor = HorizonColors.borderCard,
                            selectedBorderColor = HorizonColors.accent
                        ),
                        modifier = Modifier.testTag("firehose_filter_rf_trace")
                    )

                    val textAdminCategories = setOf(FirehoseCategory.TEXT, FirehoseCategory.ADMIN)
                    val isTextAdminSelected = textAdminCategories.any { it in filterState.selectedCategories }
                    FilterChip(
                        selected = isTextAdminSelected,
                        onClick = {
                            val nextCats = if (isTextAdminSelected) {
                                filterState.selectedCategories - textAdminCategories
                            } else {
                                filterState.selectedCategories + textAdminCategories
                            }
                            onFilterStateChange(filterState.copy(selectedCategories = nextCats))
                        },
                        label = {
                            Text(
                                text = "Text / Admin",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = HorizonColors.accent.copy(alpha = 0.2f),
                            selectedLabelColor = HorizonColors.accent,
                            containerColor = HorizonColors.surfaceWell,
                            labelColor = HorizonColors.textSub
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isTextAdminSelected,
                            borderColor = HorizonColors.borderCard,
                            selectedBorderColor = HorizonColors.accent
                        ),
                        modifier = Modifier.testTag("firehose_filter_text_admin")
                    )
                }

                // Hops + Signal chips in horizontally scrollable rows
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(
                        HopFilter.DIRECT_ZERO_HOP,
                        HopFilter.RELAYED_ONLY,
                        HopFilter.MULTI_HOP_3_PLUS
                    ).forEach { hop ->
                        val isSelected = filterState.hopFilter == hop
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                val nextHop = if (isSelected) HopFilter.ALL else hop
                                onFilterStateChange(filterState.copy(hopFilter = nextHop))
                            },
                            label = {
                                Text(
                                    text = hop.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = HorizonColors.snrStrong.copy(alpha = 0.2f),
                                selectedLabelColor = HorizonColors.snrStrong,
                                containerColor = HorizonColors.surfaceWell,
                                labelColor = HorizonColors.textSub
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = HorizonColors.borderCard,
                                selectedBorderColor = HorizonColors.snrStrong
                            ),
                            modifier = Modifier.testTag(hop.tag)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(20.dp)
                            .background(HorizonColors.borderCard)
                    )

                    listOf(
                        SignalFilter.SUB_NOISE,
                        SignalFilter.FRINGE,
                        SignalFilter.STRONG
                    ).forEach { signal ->
                        val isSelected = filterState.signalFilter == signal
                        val sigAccent = if (signal == SignalFilter.STRONG) HorizonColors.snrStrong else HorizonColors.snrMarginal
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                val nextSignal = if (isSelected) SignalFilter.ALL else signal
                                onFilterStateChange(filterState.copy(signalFilter = nextSignal))
                            },
                            label = {
                                Text(
                                    text = signal.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = sigAccent.copy(alpha = 0.2f),
                                selectedLabelColor = sigAccent,
                                containerColor = HorizonColors.surfaceWell,
                                labelColor = HorizonColors.textSub
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = HorizonColors.borderCard,
                                selectedBorderColor = sigAccent
                            ),
                            modifier = Modifier.testTag(signal.tag)
                        )
                    }
                }
            }
        }

        // Compact status & collapse strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(HorizonColors.backdrop.copy(alpha = 0.65f))
                .padding(horizontal = 12.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .weight(1f, fill = false)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { isFilterBarExpanded = !isFilterBarExpanded }
                    .padding(horizontal = 4.dp, vertical = 4.dp)
                    .testTag("firehose_filter_collapse_toggle")
            ) {
                Icon(
                    imageVector = Icons.Default.FilterList,
                    contentDescription = if (isFilterBarExpanded) "Collapse filters" else "Expand filters",
                    tint = if (filterState.isAnyActive) HorizonColors.accent else HorizonColors.textDim,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "Showing ${filteredPackets.size} of $totalPacketCount packets",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (filterState.isAnyActive) HorizonColors.accent else HorizonColors.textSub,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .semantics(mergeDescendants = true) {}
                        .testTag("firehose_filter_status_text")
                )
                Icon(
                    imageVector = if (isFilterBarExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = HorizonColors.textDim,
                    modifier = Modifier.size(16.dp)
                )
            }

            if (filterState.isAnyActive) {
                TextButton(
                    onClick = { onFilterStateChange(FirehoseFilterState()) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier
                        .heightIn(min = 28.dp)
                        .testTag("firehose_reset_filters_button")
                ) {
                    Text(
                        text = "Reset Filters",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = HorizonColors.snrMarginal
                    )
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = HorizonColors.borderCard)

        if (filteredPackets.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (filterState.errorsOnly) {
                            Icons.Default.ErrorOutline
                        } else {
                            Icons.Default.Terminal
                        },
                        contentDescription = null,
                        tint = HorizonColors.textDim,
                        modifier = Modifier.size(32.dp)
                    )
                    Text(
                        text = if (!filterState.isAnyActive) {
                            "No mesh packets captured yet. Connect to a Meshtastic BLE radio to stream live packets and wire frames."
                        } else {
                            "No packets match active filters."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = HorizonColors.textSub
                    )
                    if (filterState.isAnyActive) {
                        OutlinedButton(
                            onClick = { onFilterStateChange(FirehoseFilterState()) },
                            border = BorderStroke(1.dp, HorizonColors.borderCard)
                        ) {
                            Text("Reset Filters", color = HorizonColors.accent)
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("firehose_packet_list"),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = filteredPackets,
                    key = { it.id }
                ) { event ->
                    val targetNodeForInspection = remember(event, allNodes) {
                        resolveOrStubInspectableNode(event, allNodes)
                    }
                    PacketEventCard(
                        event = event,
                        senderDisplay = resolvePacketSenderName(event, allNodes),
                        destinationDisplay = resolvePacketDestinationName(event, allNodes),
                        onClick = { onInspectPacket(event) },
                        onPlotTraceroute = onPlotTraceroute,
                        onInspectSourceNode = if (onInspectNode != null && targetNodeForInspection != null) {
                            { onInspectNode(targetNodeForInspection) }
                        } else null
                    )
                }
            }
        }
    }
}

@Composable
private fun PacketEventCard(
    event: LivePacketEvent,
    senderDisplay: String,
    destinationDisplay: String,
    onClick: () -> Unit,
    onPlotTraceroute: ((DecodedTraceroute) -> Unit)? = null,
    onInspectSourceNode: (() -> Unit)? = null
) {
    val palette = LocalTacticalPalette.current
    var isRawExpanded by rememberSaveable(event.id) { mutableStateOf(false) }
    val isAlertOrError = event.isRoutingError || event.isSystemAlert
    val borderColor = when {
        event.isSystemAlert -> HorizonColors.snrWeak.copy(alpha = 0.85f)
        event.isRoutingError -> HorizonColors.snrWeak.copy(alpha = 0.75f)
        else -> palette.cardBorder
    }
    val containerColor = when {
        event.isSystemAlert -> HorizonColors.snrWeak.copy(alpha = 0.16f)
        event.isRoutingError -> HorizonColors.snrWeak.copy(alpha = 0.12f)
        else -> palette.level1CardSurface
    }
    val portBadgeColor = when {
        event.isSystemAlert -> HorizonColors.snrWeak
        event.isRoutingError -> HorizonColors.snrWeak
        event.portNum == PortNum.POSITION_APP.value -> HorizonColors.snrStrong
        event.portNum == PortNum.TELEMETRY_APP.value -> HorizonColors.accent
        event.portNum == PortNum.NODEINFO_APP.value -> HorizonColors.snrMarginal
        event.portNum == PortNum.TRACEROUTE_APP.value -> Color(0xFFA855F7)
        event.portNum == PortNum.TEXT_MESSAGE_APP.value -> HorizonColors.snrStrong
        event.portNum == PortNum.ADMIN_APP.value -> HorizonColors.snrMarginal
        else -> palette.textSecondary
    }
    val portBadgeLabel = if (event.isSystemAlert) {
        "ALERT"
    } else {
        event.portName.removeSuffix("_APP")
    }

    Surface(
        onClick = onClick,
        color = containerColor,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("firehose_packet_card_${event.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(portBadgeColor)
                    .testTag("firehose_packet_stripe_${event.id}")
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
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
                        Text(
                            text = MeshtasticWireInspector.formatTimestampMillis(event.timestampMs),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            style = MaterialTheme.typography.labelSmall.tnum(),
                            color = palette.textMuted,
                            maxLines = 1
                        )

                        val senderLabelText = if (!event.isSystemAlert || event.fromNodeNum != 0) {
                            "$senderDisplay (${event.fromNodeIdHex})"
                        } else {
                            senderDisplay
                        }

                        if (onInspectSourceNode != null) {
                            Surface(
                                onClick = onInspectSourceNode,
                                color = palette.level2MetricWell,
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, portBadgeColor.copy(alpha = 0.45f)),
                                modifier = Modifier.testTag("firehose_inspect_node_${event.id}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = senderLabelText,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = HorizonColors.accent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = senderLabelText,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (!event.isSystemAlert) {
                            Text(
                                text = "→ $destinationDisplay",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Surface(
                        color = portBadgeColor.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, portBadgeColor.copy(alpha = 0.55f))
                    ) {
                        Text(
                            text = portBadgeLabel,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = portBadgeColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    event.hopsUsed?.let { used ->
                        val hopLabel = if (used == 0) {
                            "0-hop direct"
                        } else {
                            "$used/${event.hopStart} hops"
                        }
                        DiagnosticMetricPill(
                            text = hopLabel,
                            color = if (used == 0) HorizonColors.snrStrong else HorizonColors.accent
                        )
                    }
                    event.rxSnr?.let { snr ->
                        DiagnosticMetricPill(
                            text = String.format(Locale.US, "SNR %+.1f dB", snr),
                            color = if (snr >= 0f) HorizonColors.snrStrong else HorizonColors.snrMarginal
                        )
                    }
                    event.rxRssi?.let { rssi ->
                        DiagnosticMetricPill(
                            text = "RSSI $rssi dBm",
                            color = HorizonColors.textSub
                        )
                    }
                    if (event.isRoutingError && event.routingErrorName != null) {
                        DiagnosticMetricPill(
                            text = event.routingErrorName,
                            color = HorizonColors.snrWeak
                        )
                    }
                }

                Text(
                    text = event.decodedSummary,
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 12.sp,
                    color = when {
                        event.isSystemAlert -> HorizonColors.snrMarginal
                        event.isRoutingError -> HorizonColors.snrWeak
                        else -> HorizonColors.textMain
                    },
                    fontWeight = if (isAlertOrError) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )

                val hasRawWire = event.rawHex.isNotBlank() || event.wireFieldBreakdown.isNotEmpty()
                if (hasRawWire) {
                    Surface(
                        onClick = { isRawExpanded = !isRawExpanded },
                        color = palette.level2MetricWell,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, palette.wellBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("firehose_raw_toggle_${event.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Raw Protobuf / Hex",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = HorizonColors.accent
                            )
                            Icon(
                                imageVector = if (isRawExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = if (isRawExpanded) "Hide Raw Protobuf / Hex" else "Show Raw Protobuf / Hex",
                                tint = HorizonColors.accent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    AnimatedVisibility(visible = isRawExpanded) {
                        Surface(
                            color = palette.level0Backdrop,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, palette.wellBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("firehose_inline_raw_${event.id}")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(8.dp)
                                    .horizontalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (event.rawHex.isNotBlank()) {
                                    Text(
                                        text = "HEX: ${event.rawHex}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
                                        color = HorizonColors.snrStrong
                                    )
                                }
                                if (event.wireFieldBreakdown.isNotEmpty()) {
                                    Text(
                                        text = event.wireFieldBreakdown.joinToString("\n"),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
                                        color = palette.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }

                val trace = event.decodedTraceroute
                if (event.portNum == PortNum.TRACEROUTE_APP.value && trace != null && onPlotTraceroute != null) {
                    OutlinedButton(
                        onClick = { onPlotTraceroute(trace) },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        border = BorderStroke(1.dp, HorizonColors.accent.copy(alpha = 0.7f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = HorizonColors.accent.copy(alpha = 0.12f),
                            contentColor = HorizonColors.accent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("firehose_plot_traceroute_${event.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Route,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Plot on Map",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosticMetricPill(text: String, color: Color) {
    val palette = LocalTacticalPalette.current
    Surface(
        color = palette.level2MetricWell,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, palette.wellBorder)
    ) {
        Text(
            text = formatMetricAnnotatedString(
                text = text,
                unitColor = palette.textUnitSuffix,
                unitFontSize = 12.sp
            ),
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.labelSmall.tnum(),
            color = color,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
internal fun RawPacketInspectorDialog(
    packet: LivePacketEvent,
    allNodes: List<MeshNode>,
    onDismiss: () -> Unit
) {
    val palette = LocalTacticalPalette.current
    val clipboard = LocalClipboardManager.current
    var copiedRawFeedback by remember { mutableStateOf(false) }

    LaunchedEffect(copiedRawFeedback) {
        if (copiedRawFeedback) {
            delay(1_800L)
            copiedRawFeedback = false
        }
    }

    val hexDump = remember(packet.rawHex) {
        val rawBytes = packet.rawHex.split(' ')
            .mapNotNull { token -> token.toIntOrNull(16)?.toByte() }
            .toByteArray()
        if (rawBytes.isNotEmpty()) {
            MeshtasticWireInspector.toFormattedHexDump(rawBytes)
        } else {
            packet.rawHex
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.level3FloatingHud,
        titleContentColor = palette.textPrimary,
        textContentColor = palette.textSecondary,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "${resolvePacketSenderName(packet, allNodes)} (${packet.fromNodeIdHex})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = HorizonColors.textMain
                )
                Text(
                    text = "${packet.portName} • ${MeshtasticWireInspector.formatTimestampMillis(packet.timestampMs)}",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    color = if (packet.isRoutingError) HorizonColors.snrWeak else HorizonColors.accent
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = packet.decodedSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (packet.isRoutingError) HorizonColors.snrWeak else HorizonColors.textMain,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Raw Hex & Base64",
                        style = MaterialTheme.typography.labelLarge,
                        color = HorizonColors.textMain,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(
                                AnnotatedString("HEX:\n${packet.rawHex}\n\nBASE64:\n${packet.rawBase64}")
                            )
                            copiedRawFeedback = true
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        border = BorderStroke(1.dp, HorizonColors.accent.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("copy_raw_bytes_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = null,
                            tint = HorizonColors.accent,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = if (copiedRawFeedback) "Copied!" else "Copy Raw Bytes",
                            style = MaterialTheme.typography.labelSmall,
                            color = HorizonColors.accent
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 84.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(HorizonColors.backdrop)
                        .border(1.dp, HorizonColors.borderCard, RoundedCornerShape(8.dp))
                        .verticalScroll(rememberScrollState())
                        .horizontalScroll(rememberScrollState())
                        .padding(8.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = hexDump,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                            color = HorizonColors.snrStrong
                        )
                        Text(
                            text = "Base64: ${packet.rawBase64}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                            color = palette.textSecondary
                        )
                    }
                }

                Text(
                    text = "Protobuf Wire Field Tree",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.level0Backdrop)
                        .border(1.dp, palette.cardBorder, RoundedCornerShape(8.dp))
                        .horizontalScroll(rememberScrollState())
                        .padding(10.dp)
                        .testTag("wire_field_tree")
                ) {
                    val treeText = if (packet.wireFieldBreakdown.isNotEmpty()) {
                        packet.wireFieldBreakdown.joinToString("\n")
                    } else {
                        "(No wire fields decoded)"
                    }
                    Text(
                        text = treeText,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
                        color = palette.textPrimary
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text("Close", color = HorizonColors.accent, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun FirmwareLogsTabContent(
    logs: List<FirmwareLogLine>,
    searchQuery: String,
    isPaused: Boolean,
    copiedFeedback: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onCopyLogs: () -> Unit
) {
    val listState = rememberLazyListState()
    LaunchedEffect(logs.size, isPaused) {
        if (!isPaused && logs.isNotEmpty()) {
            listState.scrollToItem(logs.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                color = HorizonColors.surfaceWell,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, HorizonColors.borderCard),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 42.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = HorizonColors.textSub,
                        modifier = Modifier.size(16.dp)
                    )
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Filter logs by source, level, or text…",
                                style = MaterialTheme.typography.bodySmall,
                                color = HorizonColors.textDim,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                color = HorizonColors.textMain
                            ),
                            cursorBrush = SolidColor(HorizonColors.accent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("firmware_logs_search_input")
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { onSearchQueryChange("") },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Clear search",
                                tint = HorizonColors.textSub,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onCopyLogs,
                enabled = logs.isNotEmpty(),
                border = BorderStroke(1.dp, HorizonColors.accent.copy(alpha = 0.7f)),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("copy_firmware_logs_button")
            ) {
                Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = null,
                    tint = HorizonColors.accent,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = if (copiedFeedback) "Copied!" else "Copy",
                    style = MaterialTheme.typography.labelMedium,
                    color = HorizonColors.accent
                )
            }
        }

        Surface(
            color = HorizonColors.backdrop,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, HorizonColors.borderCard),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            if (logs.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (searchQuery.isNotBlank()) {
                            "No firmware logs match \"$searchQuery\"."
                        } else {
                            "No firmware logs captured yet.\nConnect to a Meshtastic BLE radio streaming LogRecord or logradio notifications."
                        },
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        color = HorizonColors.textDim
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp)
                        .testTag("firmware_logs_list"),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(
                        items = logs,
                        key = { it.id }
                    ) { line ->
                        val levelColor = when (line.level) {
                            FirmwareLogLevel.DEBUG -> HorizonColors.textSub
                            FirmwareLogLevel.INFO -> HorizonColors.accent
                            FirmwareLogLevel.WARN -> HorizonColors.snrMarginal
                            FirmwareLogLevel.ERROR -> HorizonColors.snrWeak
                        }
                        val ts = MeshtasticWireInspector.formatTimestampSeconds(line.timestampMs)
                        val srcTag = if (line.source.isNotBlank()) "[${line.source}] " else ""
                        Text(
                            text = "[$ts] ${line.level.label.padEnd(5)} $srcTag${line.message}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                            color = levelColor
                        )
                    }
                }
            }
        }
    }
}
