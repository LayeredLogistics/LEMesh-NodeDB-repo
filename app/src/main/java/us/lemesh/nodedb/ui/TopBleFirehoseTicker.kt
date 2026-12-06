package us.lemesh.nodedb.ui

import androidx.compose.animation.animateColor
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.meshtastic.proto.PortNum
import us.lemesh.nodedb.data.BleConnectionStatus
import us.lemesh.nodedb.data.BleSyncUiState
import us.lemesh.nodedb.data.LivePacketEvent
import us.lemesh.nodedb.data.LiveSyncStatus
import us.lemesh.nodedb.data.LiveSyncUiState
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.MeshtasticBleParser
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.HorizonDimens
import us.lemesh.nodedb.ui.theme.HorizonTheme
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.tnum

private val TickerReconnectCrimson = Color(0xFFB91C1C)

internal fun resolveTickerNodeShortLabel(
    nodeNum: Int,
    fallbackDisplayName: String?,
    allNodes: List<MeshNode>
): String {
    val unsigned = MeshtasticBleParser.unsignedNodeNum(nodeNum)
    if (nodeNum == -1 || nodeNum == 0 || unsigned == 0xFFFFFFFFL) {
        return "ALL"
    }
    val hex = MeshtasticBleParser.formatNodeId(unsigned)
    val match = allNodes.firstOrNull { node ->
        (unsigned > 0L && node.num == unsigned) || node.id.equals(hex, ignoreCase = true)
    }
    val nodeShort = match?.displayShortName?.trim()?.takeIf { it.isNotEmpty() && !it.startsWith("!") }
    if (nodeShort != null) return nodeShort

    val cleanDisplay = fallbackDisplayName?.trim()?.takeIf {
        it.isNotEmpty() && !it.startsWith("!") && !it.equals("Unknown", ignoreCase = true)
    }
    if (cleanDisplay != null) return cleanDisplay

    return hex.removePrefix("!").takeLast(4).ifEmpty { "NODE" }
}

internal fun formatTopTickerPacketLine(
    event: LivePacketEvent,
    allNodes: List<MeshNode>
): String {
    if (event.isSystemAlert) {
        return "[BLE] ${event.decodedSummary}"
    }
    val src = resolveTickerNodeShortLabel(event.fromNodeNum, event.fromDisplayName, allNodes)
    val dst = resolveTickerNodeShortLabel(event.toNodeNum, null, allNodes)
    val summary = event.decodedSummary.trim()

    val body = when {
        event.isRoutingError -> {
            "ERR:${event.routingErrorName ?: "ROUTING"} ${summary.removePrefix("Routing Error:").trim()}"
        }
        event.portNum == PortNum.TELEMETRY_APP.value -> {
            val clean = summary.removePrefix("Telem:").trim()
            val hasBatteryOrEnv = clean.contains("%") && (
                clean.contains("V") || clean.contains("°") || clean.contains("RH") || clean.contains("hPa")
                )
            val isLocalStats = clean.contains("NF ") || clean.contains("Noise ") ||
                (clean.contains("online") && !hasBatteryOrEnv)
            if (isLocalStats) {
                val normalized = clean.replace(Regex("\\bNF\\s+"), "Noise ")
                "LOCAL_STATS $normalized"
            } else {
                val normalized = clean.replaceFirst(
                    Regex("^(\\d{1,3}%)"),
                    "Batt $1"
                )
                "TELEM $normalized"
            }
        }
        event.portNum == PortNum.POSITION_APP.value -> {
            val clean = summary.removePrefix("Pos:").trim()
            "POS $clean"
        }
        event.portNum == PortNum.NODEINFO_APP.value -> {
            val clean = summary.removePrefix("NodeInfo:").trim()
            "NODEINFO $clean"
        }
        event.portNum == PortNum.TRACEROUTE_APP.value -> {
            val clean = summary.removePrefix("Traceroute:").trim()
            "TRACEROUTE $clean"
        }
        event.portNum == PortNum.TEXT_MESSAGE_APP.value -> {
            val clean = summary.removePrefix("Msg:").trim().removeSurrounding("\"").trim()
            "MSG $clean"
        }
        event.portNum == PortNum.ROUTING_APP.value -> {
            "ROUTE $summary"
        }
        event.portNum == PortNum.NEIGHBORINFO_APP.value -> {
            val clean = summary.removePrefix("NeighborInfo:").trim()
            "NEIGHBOR $clean"
        }
        event.portNum == PortNum.ADMIN_APP.value -> {
            val clean = summary.removePrefix("Admin:").trim()
            "ADMIN $clean"
        }
        else -> {
            val tag = event.portName.removeSuffix("_APP").ifBlank { "PKT" }
            "$tag $summary"
        }
    }

    return "[$src → $dst] ${body.trim()}"
}

internal fun buildTopBleTickerDisplayText(
    packetFirehose: List<LivePacketEvent>,
    allNodes: List<MeshNode>,
    bleSyncState: BleSyncUiState,
    liveSyncState: LiveSyncUiState
): String {
    val bleStatus = bleSyncState.status
    val isConnected = bleStatus == BleConnectionStatus.CONNECTED ||
        bleStatus == BleConnectionStatus.SYNCING ||
        bleStatus == BleConnectionStatus.CONNECTING ||
        liveSyncState.status == LiveSyncStatus.CONNECTED
    val isReconnecting = bleStatus == BleConnectionStatus.RECONNECTING

    if (!isConnected && !isReconnecting) {
        val cachedCount = if (packetFirehose.isEmpty()) 100 else packetFirehose.size
        return "BLE Offline • Tap to inspect last $cachedCount cached packets"
    }

    if (isReconnecting) {
        val alert = packetFirehose.lastOrNull { it.isSystemAlert }
        return if (alert != null) {
            "BLE Retry #${bleSyncState.reconnectAttempt.coerceAtLeast(1)} • ${alert.decodedSummary}"
        } else {
            val cachedSuffix = if (packetFirehose.isNotEmpty()) {
                " • Tap to inspect ${packetFirehose.size} cached pkts"
            } else {
                " • Tap to inspect firehose"
            }
            "BLE Reconnecting #${bleSyncState.reconnectAttempt.coerceAtLeast(1)}$cachedSuffix"
        }
    }

    val latest = packetFirehose.lastOrNull { !it.isSystemAlert } ?: packetFirehose.lastOrNull()
    if (latest == null) {
        return "BLE Live • Awaiting incoming mesh packets…"
    }
    return formatTopTickerPacketLine(latest, allNodes)
}

/**
 * Compact 26.dp live BLE firehose ticker strip pinned directly above the 52.dp top command bar.
 * Displays pulsing live status indicator + tabular elapsed timer, real-time single-line packet
 * stream (or offline cached prompt), and right packet count + expand chevron. Tapping opens the
 * full [PacketFirehoseSheet].
 */
@Composable
internal fun TopBleFirehoseTicker(
    packetFirehose: List<LivePacketEvent>,
    allNodes: List<MeshNode>,
    lastPacketTimestampMs: Long?,
    bleSyncState: BleSyncUiState,
    liveSyncState: LiveSyncUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    val horizonColors = HorizonTheme.colors
    val tickerSurfaceColor = when {
        horizonColors.oledBlack -> Color(0xFF000000)
        horizonColors.isDark -> Color(0xFF090E14)
        else -> palette.level2MetricWell
    }
    val tickerDividerColor = palette.wellBorder
    val tickerIdleDotColor = palette.mutedBar
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    val latestPacket = packetFirehose.lastOrNull()
    val latestSequenceId = latestPacket?.id
    var hasSeenInitialPacket by remember { mutableStateOf(false) }
    var lastObservedSeqId by remember { mutableStateOf<Long?>(null) }
    val flashProgress = remember { Animatable(0f) }

    LaunchedEffect(latestSequenceId) {
        nowMs = System.currentTimeMillis()
        val shouldFlash = if (!hasSeenInitialPacket) {
            hasSeenInitialPacket = true
            lastObservedSeqId = latestSequenceId
            latestPacket != null && (nowMs - latestPacket.timestampMs) in 0L..2_500L
        } else {
            val changed = latestSequenceId != null && latestSequenceId != lastObservedSeqId
            lastObservedSeqId = latestSequenceId
            changed
        }
        if (shouldFlash) {
            flashProgress.snapTo(1f)
            flashProgress.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing)
            )
        }
    }

    val dotPulseScale = remember { Animatable(1f) }
    LaunchedEffect(latestSequenceId) {
        if (latestSequenceId != null && flashProgress.value > 0.05f) {
            dotPulseScale.snapTo(1f)
            dotPulseScale.animateTo(1.55f, tween(220, easing = FastOutSlowInEasing))
            dotPulseScale.animateTo(1.0f, tween(340, easing = FastOutSlowInEasing))
        }
    }

    val isConnected = bleSyncState.status == BleConnectionStatus.CONNECTED ||
        bleSyncState.status == BleConnectionStatus.SYNCING ||
        bleSyncState.status == BleConnectionStatus.CONNECTING ||
        liveSyncState.status == LiveSyncStatus.CONNECTED
    val isReconnecting = bleSyncState.status == BleConnectionStatus.RECONNECTING

    val reconnectingDotColor = if (isReconnecting) {
        val transition = rememberInfiniteTransition(label = "top_ticker_reconnect_pulse")
        val animated by transition.animateColor(
            initialValue = TickerReconnectCrimson,
            targetValue = horizonColors.snrMarginal,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 700),
                repeatMode = RepeatMode.Reverse
            ),
            label = "top_ticker_reconnect_dot"
        )
        animated
    } else {
        horizonColors.snrMarginal
    }

    val liveDotPulseAlpha = if (isConnected) {
        val transition = rememberInfiniteTransition(label = "top_ticker_live_pulse")
        val animated by transition.animateColor(
            initialValue = horizonColors.snrStrong,
            targetValue = horizonColors.snrStrong.copy(alpha = 0.45f),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1_100),
                repeatMode = RepeatMode.Reverse
            ),
            label = "top_ticker_live_alpha"
        )
        animated
    } else {
        tickerIdleDotColor
    }

    val burstAlpha = flashProgress.value
    val isFreshBurst = burstAlpha > 0.08f
    val elapsedSinceLastMs = lastPacketTimestampMs?.let { (nowMs - it).coerceAtLeast(0L) }

    val dotColor = when {
        isFreshBurst -> lerp(horizonColors.snrStrong, horizonColors.accent, burstAlpha)
        isReconnecting -> reconnectingDotColor
        isConnected && elapsedSinceLastMs != null && elapsedSinceLastMs > 60_000L -> horizonColors.snrMarginal
        isConnected -> liveDotPulseAlpha
        else -> tickerIdleDotColor
    }

    val timerLabel = when {
        isReconnecting -> "Retry #${bleSyncState.reconnectAttempt.coerceAtLeast(1)}"
        !isConnected -> "Offline"
        elapsedSinceLastMs == null -> "LIVE"
        elapsedSinceLastMs < 2_000L -> "LIVE"
        else -> formatRelativeAgeShort(elapsedSinceLastMs)
    }

    val streamText = remember(packetFirehose, allNodes, bleSyncState, liveSyncState) {
        buildTopBleTickerDisplayText(
            packetFirehose = packetFirehose,
            allNodes = allNodes,
            bleSyncState = bleSyncState,
            liveSyncState = liveSyncState
        )
    }

    val bottomBorderWidth = (1f + burstAlpha).dp
    val bottomBorderColor = lerp(tickerDividerColor, horizonColors.accent, burstAlpha)
    val streamTextColor = when {
        isFreshBurst -> lerp(palette.textSecondary, palette.textPrimary, burstAlpha)
        isReconnecting -> horizonColors.snrMarginal
        !isConnected -> palette.textSecondary
        else -> palette.textSecondary
    }
    val streamFontWeight = if (burstAlpha > 0.25f) FontWeight.ExtraBold else FontWeight.Medium
    val packetCountLabel = "${packetFirehose.size} pkts"

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(tickerSurfaceColor)
            .clickable(
                role = Role.Button,
                onClickLabel = "Open Live BLE Packet Firehose",
                onClick = onClick
            )
            .semantics {
                contentDescription = "BLE Firehose Ticker: $timerLabel, $streamText, $packetCountLabel. Tap to expand."
            }
            .testTag("top_ble_firehose_ticker")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(HorizonDimens.TickerHeight)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier.size(11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (isFreshBurst) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .scale(dotPulseScale.value)
                                .clip(CircleShape)
                                .background(horizonColors.accent.copy(alpha = 0.35f * burstAlpha))
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                            .testTag("top_ticker_status_dot")
                    )
                }

                Text(
                    text = timerLabel,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelSmall.tnum(),
                    color = when {
                        isFreshBurst -> horizonColors.accent
                        isReconnecting -> horizonColors.snrMarginal
                        isConnected && timerLabel == "LIVE" -> horizonColors.snrStrong
                        else -> palette.textPrimary
                    },
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.testTag("top_ticker_timer_text")
                )
            }

            Box(
                modifier = Modifier
                    .size(width = 1.dp, height = 12.dp)
                    .background(tickerDividerColor)
            )

            Text(
                text = streamText,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                fontWeight = streamFontWeight,
                style = MaterialTheme.typography.labelSmall.tnum(),
                color = streamTextColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .testTag("top_ticker_packet_stream")
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Surface(
                    color = if (isFreshBurst) {
                        horizonColors.accent.copy(alpha = 0.22f)
                    } else {
                        palette.level1CardSurface
                    },
                    shape = RoundedCornerShape(5.dp),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isFreshBurst) horizonColors.accent else tickerDividerColor
                    ),
                    modifier = Modifier.testTag("top_ticker_count_badge")
                ) {
                    Text(
                        text = packetCountLabel,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.labelSmall.tnum(),
                        color = if (isFreshBurst) palette.textPrimary else palette.textSecondary,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }

                Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = "Expand Live BLE Packet Firehose",
                    tint = if (isFreshBurst) horizonColors.accent else palette.textSecondary,
                    modifier = Modifier
                        .size(16.dp)
                        .testTag("top_ticker_expand_chevron")
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(bottomBorderWidth)
                .background(bottomBorderColor)
                .testTag("top_ticker_bottom_divider")
        )
    }
}
