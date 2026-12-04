package us.lemesh.nodedb.ui

import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Point
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.NodeChUtilPeakRow
import us.lemesh.nodedb.data.PlannedNodeEntity
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.HorizonDimens
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.TextMuted
import us.lemesh.nodedb.ui.theme.TextPrimary
import us.lemesh.nodedb.ui.theme.TextSecondary
import us.lemesh.nodedb.ui.theme.tnum
import java.util.Locale
import kotlin.math.roundToInt

enum class ChUtilHeatmapMetric(val label: String) {
    CH_UTIL("ChUtil %"),
    AIR_UTIL_TX("AirUtilTX %")
}

enum class ChUtilHeatmapTimeMode(val label: String) {
    LIVE("Live"),
    PEAK_1H("1h Peak")
}

object ChUtilHeatmapMath {
    const val FRESH_FULL_WEIGHT_MS = 15L * 60_000L
    const val DECAY_FLOOR_AT_MS = 2L * 3_600_000L
    const val STALE_OMIT_AFTER_MS = 6L * 3_600_000L
    const val MIN_FLOOR_WEIGHT = 0.20f

    fun computeFreshnessWeight(ageMs: Long): Float {
        if (ageMs <= FRESH_FULL_WEIGHT_MS) return 1.0f
        if (ageMs > STALE_OMIT_AFTER_MS) return 0.0f
        if (ageMs >= DECAY_FLOOR_AT_MS) return MIN_FLOOR_WEIGHT
        val fraction = (ageMs - FRESH_FULL_WEIGHT_MS).toFloat() /
            (DECAY_FLOOR_AT_MS - FRESH_FULL_WEIGHT_MS).toFloat()
        return (1.0f - fraction * (1.0f - MIN_FLOOR_WEIGHT)).coerceIn(MIN_FLOOR_WEIGHT, 1.0f)
    }

    fun resolveNodeMetricValueAndTimestamp(
        node: MeshNode,
        metric: ChUtilHeatmapMetric,
        timeMode: ChUtilHeatmapTimeMode,
        peaksLastHour: Map<Int, NodeChUtilPeakRow>,
        nowMs: Long
    ): Pair<Double, Long>? {
        val liveRaw = when (metric) {
            ChUtilHeatmapMetric.CH_UTIL -> node.deviceMetrics?.channelUtilization
            ChUtilHeatmapMetric.AIR_UTIL_TX -> node.deviceMetrics?.airUtilTx
        }?.takeIf { it.isFinite() && it >= 0.0 }?.coerceIn(0.0, 100.0)

        val liveTs = node.effectiveChUtilTimestampMs
            ?: PlannedNodeEntity.normalizeTimestampMs(node.lastHeard)

        val nodeNumInt = (node.num ?: node.id.trim().removePrefix("!").toLongOrNull(16))?.toInt()
        val peakRow = if (timeMode == ChUtilHeatmapTimeMode.PEAK_1H && nodeNumInt != null) {
            peaksLastHour[nodeNumInt]
        } else {
            null
        }
        val peakRaw = when (metric) {
            ChUtilHeatmapMetric.CH_UTIL -> peakRow?.maxChannelUtilPct?.toDouble()
            ChUtilHeatmapMetric.AIR_UTIL_TX -> peakRow?.maxAirUtilTxPct?.toDouble()
        }?.takeIf { it.isFinite() && it >= 0.0 }?.coerceIn(0.0, 100.0)

        val effectiveValue: Double
        val effectiveTs: Long
        if (timeMode == ChUtilHeatmapTimeMode.PEAK_1H) {
            val recentLive = if (liveRaw != null && liveTs != null && (nowMs - liveTs) <= 3_600_000L) {
                liveRaw
            } else {
                null
            }
            val candidate = when {
                peakRaw != null && recentLive != null -> maxOf(peakRaw, recentLive)
                peakRaw != null -> peakRaw
                recentLive != null -> recentLive
                else -> return null
            }
            val peakTs = peakRow?.latestTimestampMs ?: 0L
            effectiveValue = candidate
            effectiveTs = maxOf(peakTs, liveTs ?: 0L).takeIf { it > 0L } ?: nowMs
        } else {
            effectiveValue = liveRaw ?: return null
            effectiveTs = liveTs ?: return null
        }

        val ageMs = (nowMs - effectiveTs).coerceAtLeast(0L)
        if (computeFreshnessWeight(ageMs) <= 0f) return null
        return effectiveValue to effectiveTs
    }

    fun colorForPercent(pct: Double, metric: ChUtilHeatmapMetric): Int {
        val p = pct.coerceIn(0.0, 100.0)
        return when (metric) {
            ChUtilHeatmapMetric.CH_UTIL -> {
                when {
                    p <= 12.0 -> 0xFF10B981.toInt() // Emerald
                    p < 20.0 -> lerpRgb(
                        0xFF10B981.toInt(),
                        0xFFF59E0B.toInt(),
                        ((p - 12.0) / 8.0).toFloat()
                    )
                    p < 25.0 -> lerpRgb(
                        0xFFF59E0B.toInt(),
                        0xFFF97316.toInt(),
                        ((p - 20.0) / 5.0).toFloat()
                    )
                    p < 45.0 -> lerpRgb(
                        0xFFF97316.toInt(),
                        0xFFEF4444.toInt(),
                        ((p - 25.0) / 20.0).toFloat()
                    )
                    else -> 0xFFEF4444.toInt()
                }
            }
            ChUtilHeatmapMetric.AIR_UTIL_TX -> {
                when {
                    p <= 3.0 -> 0xFF10B981.toInt()
                    p < 6.0 -> lerpRgb(
                        0xFF10B981.toInt(),
                        0xFFF59E0B.toInt(),
                        ((p - 3.0) / 3.0).toFloat()
                    )
                    p < 10.0 -> lerpRgb(
                        0xFFF59E0B.toInt(),
                        0xFFF97316.toInt(),
                        ((p - 6.0) / 4.0).toFloat()
                    )
                    p < 18.0 -> lerpRgb(
                        0xFFF97316.toInt(),
                        0xFFEF4444.toInt(),
                        ((p - 10.0) / 8.0).toFloat()
                    )
                    else -> 0xFFEF4444.toInt()
                }
            }
        }
    }

    fun badgeColorIntForChUtil(pct: Double): Int = when {
        pct < 15.0 -> 0xFF10B981.toInt()
        pct <= 25.0 -> 0xFFF59E0B.toInt()
        else -> 0xFFEF4444.toInt()
    }

    fun badgeColorForChUtil(pct: Double): Color = when {
        pct < 15.0 -> HorizonColors.Emerald
        pct <= 25.0 -> HorizonColors.Amber
        else -> HorizonColors.Crimson
    }

    fun zoomAlphaMultiplier(zoom: Double): Float {
        if (!zoom.isFinite()) return 0.55f
        val z = zoom.coerceIn(10.0, 16.0)
        val frac = ((z - 10.0) / 6.0).toFloat()
        return (0.78f - frac * (0.78f - 0.25f)).coerceIn(0.25f, 0.78f)
    }

    fun zoomRadiusPx(
        density: Float,
        zoom: Double,
        metricValue: Double,
        metric: ChUtilHeatmapMetric
    ): Float {
        val normLoad = when (metric) {
            ChUtilHeatmapMetric.CH_UTIL -> (metricValue / 45.0).coerceIn(0.0, 1.0)
            ChUtilHeatmapMetric.AIR_UTIL_TX -> (metricValue / 15.0).coerceIn(0.0, 1.0)
        }.toFloat()
        val zoomFactor = ((zoom.coerceIn(7.0, 17.0) - 7.0) / 10.0).toFloat()
        val baseDp = 32f + zoomFactor * 26f + normLoad * 18f
        return baseDp * density.coerceAtLeast(1f)
    }

    fun formatNodeChUtilSubLabel(
        node: MeshNode,
        metric: ChUtilHeatmapMetric,
        timeMode: ChUtilHeatmapTimeMode,
        peaksLastHour: Map<Int, NodeChUtilPeakRow>,
        nowMs: Long
    ): Pair<String, Int>? {
        val resolved = resolveNodeMetricValueAndTimestamp(
            node = node,
            metric = metric,
            timeMode = timeMode,
            peaksLastHour = peaksLastHour,
            nowMs = nowMs
        ) ?: return null
        val pct = resolved.first
        val label = when (metric) {
            ChUtilHeatmapMetric.CH_UTIL -> String.format(Locale.US, "Ch %.0f%%", pct)
            ChUtilHeatmapMetric.AIR_UTIL_TX -> String.format(Locale.US, "Tx %.1f%%", pct)
        }
        val color = colorForPercent(pct, metric)
        return label to color
    }

    private fun lerpRgb(startArgb: Int, endArgb: Int, tRaw: Float): Int {
        val t = tRaw.coerceIn(0f, 1f)
        val r = (AndroidColor.red(startArgb) + (AndroidColor.red(endArgb) - AndroidColor.red(startArgb)) * t).roundToInt()
        val g = (AndroidColor.green(startArgb) + (AndroidColor.green(endArgb) - AndroidColor.green(startArgb)) * t).roundToInt()
        val b = (AndroidColor.blue(startArgb) + (AndroidColor.blue(endArgb) - AndroidColor.blue(startArgb)) * t).roundToInt()
        return AndroidColor.rgb(r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255))
    }
}

/**
 * OSMDroid [Overlay] drawing radial thermal hotspots for node Channel Utilization (`ChUtil %`)
 * or Transmit Airtime (`AirUtilTX %`), weighted by telemetry freshness and zoom-responsive alpha.
 */
internal class ChUtilHeatmapOverlay(
    private val nodes: List<MeshNode>,
    private val metric: ChUtilHeatmapMetric,
    private val timeMode: ChUtilHeatmapTimeMode,
    private val peaksLastHour: Map<Int, NodeChUtilPeakRow>,
    private val nowMs: Long = System.currentTimeMillis()
) : Overlay() {

    private val screenPoint = Point()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow || nodes.isEmpty()) return
        val projection = mapView.projection ?: return
        val density = mapView.context.resources.displayMetrics.density.coerceAtLeast(1f)
        val zoom = mapView.zoomLevelDouble
        val zoomAlpha = ChUtilHeatmapMath.zoomAlphaMultiplier(zoom)

        for (i in nodes.indices) {
            val node = nodes[i]
            val lat = node.latitude ?: continue
            val lon = node.longitude ?: continue
            val resolved = ChUtilHeatmapMath.resolveNodeMetricValueAndTimestamp(
                node = node,
                metric = metric,
                timeMode = timeMode,
                peaksLastHour = peaksLastHour,
                nowMs = nowMs
            ) ?: continue

            val (pct, tsMs) = resolved
            val ageMs = (nowMs - tsMs).coerceAtLeast(0L)
            val freshness = ChUtilHeatmapMath.computeFreshnessWeight(ageMs)
            if (freshness <= 0f) continue

            projection.toPixels(GeoPoint(lat, lon), screenPoint)
            val cx = screenPoint.x.toFloat()
            val cy = screenPoint.y.toFloat()
            val radius = ChUtilHeatmapMath.zoomRadiusPx(density, zoom, pct, metric)
            if (cx < -radius || cy < -radius || cx > canvas.width + radius || cy > canvas.height + radius) {
                continue
            }

            val baseRgb = ChUtilHeatmapMath.colorForPercent(pct, metric)
            val centerAlpha = (255f * zoomAlpha * freshness).roundToInt().coerceIn(18, 220)
            val midAlpha = (centerAlpha * 0.48f).roundToInt().coerceIn(8, 130)
            val centerColor = (baseRgb and 0x00FFFFFF) or (centerAlpha shl 24)
            val midColor = (baseRgb and 0x00FFFFFF) or (midAlpha shl 24)

            paint.shader = RadialGradient(
                cx,
                cy,
                radius,
                intArrayOf(centerColor, midColor, 0x00000000),
                floatArrayOf(0f, 0.54f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, radius, paint)
        }
        paint.shader = null
    }
}

@Composable
fun ChUtilHeatmapLegendPill(
    metric: ChUtilHeatmapMetric,
    timeMode: ChUtilHeatmapTimeMode,
    onSelectMetric: (ChUtilHeatmapMetric) -> Unit,
    onSelectTimeMode: (ChUtilHeatmapTimeMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = HorizonColors.surfaceHud,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(HorizonColors.borderWidthHud, HorizonColors.borderHud),
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        modifier = modifier
            .widthIn(min = 216.dp, max = 290.dp)
            .testTag("chutil_heatmap_legend_pill")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (metric == ChUtilHeatmapMetric.CH_UTIL) "CHANNEL UTIL" else "TX AIRTIME",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = HorizonColors.Cyan,
                    maxLines = 1
                )
                Text(
                    text = if (metric == ChUtilHeatmapMetric.CH_UTIL) "0% → 15% → 25%+" else "0% → 5% → 10%+",
                    style = MaterialTheme.typography.labelSmall.tnum(),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    color = HorizonColors.textSub,
                    maxLines = 1
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xFF10B981),
                                Color(0xFFF59E0B),
                                Color(0xFFF97316),
                                Color(0xFFEF4444)
                            )
                        )
                    )
                    .testTag("chutil_legend_gradient_bar")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ChUtilMiniSegmentToggle(
                    label = ChUtilHeatmapMetric.CH_UTIL.label,
                    selected = metric == ChUtilHeatmapMetric.CH_UTIL,
                    onClick = { onSelectMetric(ChUtilHeatmapMetric.CH_UTIL) },
                    accentColor = HorizonColors.Amber,
                    testTag = "chutil_legend_metric_chutil",
                    modifier = Modifier.weight(1f)
                )
                ChUtilMiniSegmentToggle(
                    label = ChUtilHeatmapMetric.AIR_UTIL_TX.label,
                    selected = metric == ChUtilHeatmapMetric.AIR_UTIL_TX,
                    onClick = { onSelectMetric(ChUtilHeatmapMetric.AIR_UTIL_TX) },
                    accentColor = HorizonColors.Cyan,
                    testTag = "chutil_legend_metric_airutil",
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ChUtilMiniSegmentToggle(
                    label = ChUtilHeatmapTimeMode.LIVE.label,
                    selected = timeMode == ChUtilHeatmapTimeMode.LIVE,
                    onClick = { onSelectTimeMode(ChUtilHeatmapTimeMode.LIVE) },
                    accentColor = HorizonColors.Emerald,
                    testTag = "chutil_legend_time_live",
                    modifier = Modifier.weight(1f)
                )
                ChUtilMiniSegmentToggle(
                    label = ChUtilHeatmapTimeMode.PEAK_1H.label,
                    selected = timeMode == ChUtilHeatmapTimeMode.PEAK_1H,
                    onClick = { onSelectTimeMode(ChUtilHeatmapTimeMode.PEAK_1H) },
                    accentColor = HorizonColors.Amber,
                    testTag = "chutil_legend_time_peak1h",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun ChUtilMiniSegmentToggle(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    accentColor: Color,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (selected) accentColor.copy(alpha = 0.20f) else HorizonColors.surfaceWell,
        shape = RoundedCornerShape(7.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) accentColor.copy(alpha = 0.78f) else HorizonColors.borderCard
        ),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) accentColor else HorizonColors.textSub,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
