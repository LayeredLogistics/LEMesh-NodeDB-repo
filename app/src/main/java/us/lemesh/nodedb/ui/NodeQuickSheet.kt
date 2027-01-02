package us.lemesh.nodedb.ui

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.data.MeshGeoUtils
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.NodeMetricSnapshots
import us.lemesh.nodedb.data.SignalQuality
import us.lemesh.nodedb.data.TelemetryTimeframe
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily

@Composable
fun NodeQuickPeekContent(
    node: MeshNode,
    onMessage: (() -> Unit)?,
    onTraceroute: (() -> Unit)?,
    onToggleFavorite: (() -> Unit)?,
    onOpenDetails: () -> Unit,
    modifier: Modifier = Modifier
) {
    val samples = rememberMergedNodeTelemetryHistory(node, TelemetryTimeframe.H24)
    val rf = runCatching {
        NodeMetricSnapshots.rfLink(node, samples, showAdvancedDetails = false)
    }.getOrNull()
    val quality = SignalQuality.fromSnr(node.snr)
    val roleOrHardware = node.role?.takeIf { it.isNotBlank() }
        ?: node.hwModel?.takeIf { it.isNotBlank() }
        ?: "Radio"
    val hops = when (val hopCount = node.hopsAway) {
        null -> "Hops unknown"
        0 -> "Direct"
        1 -> "1 hop"
        else -> "$hopCount hops"
    }
    val battery = node.deviceMetrics?.batteryLevel
    val heard = MeshGeoUtils.formatRelativeTime(node.lastHeard)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(node.stableKey) {
                detectVerticalDragGestures { _, dragAmount ->
                    if (dragAmount < -24f) onOpenDetails()
                }
            }
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("node_quick_sheet"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = node.displayLongName,
            color = HorizonColors.textMain,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = node.displayShortName,
            color = HorizonColors.textSub,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 13.sp
        )
        Text(
            text = "$roleOrHardware · Heard $heard · $hops",
            color = HorizonColors.textSub,
            fontSize = 13.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Signal ${quality.label}",
                    color = HorizonColors.textMain,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = battery?.let { "Battery $it%" } ?: "Battery unknown",
                    color = HorizonColors.textSub,
                    fontSize = 13.sp
                )
            }
            MetricSparkline(
                values = rf?.sparkline.orEmpty(),
                color = HorizonColors.accent,
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .testTag("node_quick_sparkline")
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (onMessage != null) {
                OutlinedButton(
                    onClick = onMessage,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("node_quick_dm")
                ) { Text("DM") }
            }
            if (onTraceroute != null) {
                OutlinedButton(
                    onClick = onTraceroute,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("node_quick_traceroute")
                ) { Text("Trace") }
            }
            if (onToggleFavorite != null) {
                OutlinedButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("node_quick_favorite")
                ) { Text(if (node.isFavorite) "Saved" else "Favorite") }
            }
        }
        Button(
            onClick = onOpenDetails,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("node_quick_open_details")
        ) {
            Text("Open details")
        }
    }
}
