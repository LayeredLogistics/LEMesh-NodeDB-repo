package us.lemesh.nodedb.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.data.MetricHealth
import us.lemesh.nodedb.data.NodeMetricGroup
import us.lemesh.nodedb.data.NodeMetricSnapshots
import us.lemesh.nodedb.data.NodeMetricTileSnapshot
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.TelemetrySampleEntity
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette

val LocalOpenNodeMetricDeepDive = compositionLocalOf<((NodeMetricGroup) -> Unit)?> { null }

@Composable
fun NodeDetailMetricTiles(
    node: MeshNode,
    samples: List<TelemetrySampleEntity>,
    showAdvancedDetails: Boolean,
    onOpenGroup: (NodeMetricGroup) -> Unit,
    modifier: Modifier = Modifier
) {
    val tiles = NodeMetricSnapshots.tiles(node, samples, showAdvancedDetails)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("node_detail_metric_tiles"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        tiles.chunked(2).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                row.forEach { tile ->
                    NodeMetricTile(
                        snapshot = tile,
                        showAdvancedDetails = showAdvancedDetails,
                        onClick = { onOpenGroup(tile.group) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun NodeMetricTile(
    snapshot: NodeMetricTileSnapshot,
    showAdvancedDetails: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    val accent = metricHealthColor(snapshot.status)
    Surface(
        color = palette.level1CardSurface,
        contentColor = palette.textPrimary,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, palette.cardBorder),
        modifier = modifier
            .heightIn(min = 132.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("node_metric_tile_${snapshot.group.id}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = snapshot.group.title,
                style = MaterialTheme.typography.labelMedium,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = snapshot.headline,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            MetricSparkline(
                values = snapshot.sparkline,
                color = accent,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .testTag("node_metric_sparkline_${snapshot.group.id}")
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = snapshot.status.shapeCue,
                    color = accent,
                    fontSize = 13.sp,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = snapshot.status.label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = accent
                )
            }
            if (showAdvancedDetails && !snapshot.advancedDetail.isNullOrBlank()) {
                Text(
                    text = snapshot.advancedDetail,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun MetricSparkline(
    values: List<Float>,
    color: Color,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    Canvas(modifier = modifier) {
        if (values.size < 2) {
            drawLine(
                color = palette.wellBorder,
                start = Offset(0f, size.height / 2f),
                end = Offset(size.width, size.height / 2f),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
            return@Canvas
        }
        val min = values.minOrNull() ?: 0f
        val max = values.maxOrNull() ?: 1f
        val span = (max - min).takeIf { it > 0.0001f } ?: 1f
        val path = Path()
        values.forEachIndexed { index, value ->
            val x = size.width * index / (values.lastIndex.coerceAtLeast(1))
            val y = size.height - ((value - min) / span) * size.height
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
fun metricHealthColor(status: MetricHealth): Color = when (status) {
    MetricHealth.GOOD -> HorizonColors.snrStrong
    MetricHealth.FAIR -> HorizonColors.snrMarginal
    MetricHealth.WEAK -> HorizonColors.snrWeak
    MetricHealth.UNKNOWN -> HorizonColors.accent
}
