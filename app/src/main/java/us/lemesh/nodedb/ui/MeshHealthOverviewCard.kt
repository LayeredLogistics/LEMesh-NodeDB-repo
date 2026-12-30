package us.lemesh.nodedb.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import us.lemesh.nodedb.data.MeshHealthSnapshot
import us.lemesh.nodedb.data.NeighborSignalDistribution
import us.lemesh.nodedb.data.SignalDistributionBin
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.HorizonStatTile
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import java.util.Locale

@Composable
internal fun MeshHealthOverviewCard(
    health: MeshHealthSnapshot,
    neighborSnrValues: List<Float>,
    neighborRssiValues: List<Int>,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    TacticalStatusCard(
        statusBarColor = HorizonColors.accent,
        modifier = modifier
            .fillMaxWidth()
            .testTag("mesh_health_overview_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Mesh health",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                HorizonStatTile(label = "Online", value = health.onlineCount.toString(), modifier = Modifier.weight(1f), supporting = "${health.offlineCount} offline")
                HorizonStatTile(label = "Favorites", value = health.favoriteCount.toString(), modifier = Modifier.weight(1f))
                HorizonStatTile(label = "Alerts", value = health.alertCount.toString(), modifier = Modifier.weight(1f), accent = if (health.alertCount > 0) HorizonColors.Amber else HorizonColors.accent)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                HorizonStatTile(
                    label = "Median batt",
                    value = health.medianBatteryPct?.toString() ?: "--",
                    unit = if (health.medianBatteryPct != null) "%" else "",
                    modifier = Modifier.weight(1f),
                    supporting = "${health.lowBatteryCount} low"
                )
                HorizonStatTile(
                    label = "Median SNR",
                    value = health.medianSnrDb?.let { String.format(Locale.US, "%+.1f", it) } ?: "--",
                    unit = if (health.medianSnrDb != null) "dB" else "",
                    modifier = Modifier.weight(1f)
                )
                HorizonStatTile(
                    label = "Peak ChUtil",
                    value = health.peakChannelUtilPct?.let { String.format(Locale.US, "%.1f", it) } ?: "--",
                    unit = if (health.peakChannelUtilPct != null) "%" else "",
                    modifier = Modifier.weight(1f)
                )
            }
            if (neighborSnrValues.isNotEmpty()) {
                Text("Neighbor SNR distribution", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                SignalHistogram(NeighborSignalDistribution.snrBins(neighborSnrValues))
            }
            if (neighborRssiValues.isNotEmpty()) {
                Text("Neighbor RSSI distribution", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                SignalHistogram(NeighborSignalDistribution.rssiBins(neighborRssiValues))
            }
        }
    }
}

@Composable
internal fun TelemetrySparkline(
    values: List<Float>,
    modifier: Modifier = Modifier,
    lineColor: androidx.compose.ui.graphics.Color = HorizonColors.accent
) {
    Canvas(modifier = modifier.height(28.dp).fillMaxWidth()) {
        if (values.size < 2) return@Canvas
        val min = values.minOrNull() ?: return@Canvas
        val max = values.maxOrNull() ?: return@Canvas
        val span = (max - min).takeIf { it > 0.01f } ?: 1f
        val path = Path()
        values.forEachIndexed { index, value ->
            val x = size.width * index / (values.lastIndex.coerceAtLeast(1))
            val y = size.height - ((value - min) / span) * size.height
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color = lineColor, style = Stroke(width = 3f, cap = StrokeCap.Round))
        val last = values.last()
        val lastX = size.width
        val lastY = size.height - ((last - min) / span) * size.height
        drawCircle(lineColor, radius = 3.5f, center = Offset(lastX, lastY))
    }
}

@Composable
private fun SignalHistogram(bins: List<SignalDistributionBin>) {
    val palette = LocalTacticalPalette.current
    val max = bins.maxOfOrNull { it.count }?.coerceAtLeast(1) ?: 1
    val barColor = HorizonColors.accent
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        bins.forEach { bin ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(bin.label, color = palette.textMuted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(0.35f))
                Canvas(modifier = Modifier.weight(0.65f).height(10.dp)) {
                    val w = size.width * (bin.count.toFloat() / max)
                    drawRect(barColor, size = androidx.compose.ui.geometry.Size(w, size.height))
                }
                Text(bin.count.toString(), color = palette.textSecondary, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
