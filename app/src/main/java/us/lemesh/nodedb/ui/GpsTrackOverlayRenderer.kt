package us.lemesh.nodedb.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Point
import android.graphics.RadialGradient
import android.graphics.Shader
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import us.lemesh.nodedb.data.GpsTrackPointEntity
import us.lemesh.nodedb.data.MeshGeoUtils
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Computes total path length across chronological [GpsTrackPointEntity] entries in kilometers.
 */
internal fun computeTrackTotalDistanceKm(points: List<GpsTrackPointEntity>): Double {
    if (points.size < 2) return 0.0
    var totalKm = 0.0
    for (i in 1 until points.size) {
        val prev = points[i - 1]
        val curr = points[i]
        totalKm += MeshGeoUtils.haversineKm(
            prev.latitude,
            prev.longitude,
            curr.latitude,
            curr.longitude
        )
    }
    return totalKm
}

/**
 * OSMDroid custom [Overlay] rendering a translucent dwell-time & visit-density heatmap
 * (`cyan -> emerald -> yellow -> crimson`) directly onto the map canvas from recorded GPS points.
 */
internal class GpsVisitHeatmapOverlay(
    private val points: List<GpsTrackPointEntity>
) : Overlay() {

    private val screenPoint = Point()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private data class ScreenCluster(
        var sumX: Float,
        var sumY: Float,
        var weight: Float
    )

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow || points.isEmpty()) return
        val projection = mapView.projection ?: return
        val density = mapView.context.resources.displayMetrics.density.coerceAtLeast(1f)
        val cellPx = 24f * density

        // Aggregate dwell density into screen-space spatial buckets for crisp performance
        val buckets = HashMap<Long, ScreenCluster>(points.size.coerceAtMost(512))
        var maxWeight = 1f
        for (i in points.indices) {
            val pt = points[i]
            projection.toPixels(GeoPoint(pt.latitude, pt.longitude), screenPoint)
            val px = screenPoint.x.toFloat()
            val py = screenPoint.y.toFloat()
            if (px < -120f || py < -120f || px > canvas.width + 120f || py > canvas.height + 120f) {
                continue
            }
            val gx = (px / cellPx).roundToInt()
            val gy = (py / cellPx).roundToInt()
            val key = (gx.toLong() shl 32) or (gy.toLong() and 0xFFFFFFFFL)
            val existing = buckets[key]
            if (existing == null) {
                buckets[key] = ScreenCluster(sumX = px, sumY = py, weight = 1f)
            } else {
                existing.sumX += px
                existing.sumY += py
                existing.weight += 1f
                if (existing.weight > maxWeight) maxWeight = existing.weight
            }
        }

        if (buckets.isEmpty()) return
        val baseRadius = 28f * density

        buckets.values.forEach { cluster ->
            val cx = cluster.sumX / cluster.weight
            val cy = cluster.sumY / cluster.weight
            val norm = (cluster.weight / maxWeight).coerceIn(0f, 1f)
            val radius = baseRadius * (0.9f + norm * 0.55f)
            val centerColor = heatColorForNormalizedDensity(norm)
            val midColor = (centerColor and 0x00FFFFFF) or (((centerColor ushr 24) / 2) shl 24)
            paint.shader = RadialGradient(
                cx,
                cy,
                radius,
                intArrayOf(centerColor, midColor, 0x00000000),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, radius, paint)
        }
        paint.shader = null
    }

    companion object {
        internal fun heatColorForNormalizedDensity(norm: Float): Int {
            return when {
                norm >= 0.72f -> 0xDDEF4444.toInt() // High dwell: crimson
                norm >= 0.45f -> 0xBBFACC15.toInt() // Medium-high: yellow
                norm >= 0.22f -> 0x8810B981.toInt() // Medium-low: emerald
                else -> 0x5500E5FF.toInt()          // Low density: translucent cyan
            }
        }
    }
}

internal fun addGpsTrackAndHeatmapOverlays(
    context: Context,
    mapView: MapView,
    points: List<GpsTrackPointEntity>,
    showHeatmap: Boolean = true,
    trackColorInt: Int = 0xFF38BDF8.toInt()
) {
    if (points.isEmpty()) return

    if (showHeatmap) {
        mapView.overlays.add(GpsVisitHeatmapOverlay(points))
    }

    if (points.size >= 2) {
        val geoPoints = points.map { GeoPoint(it.latitude, it.longitude) }
        mapView.overlays.add(
            PassivePolyline(mapView).apply {
                setPoints(geoPoints)
                outlinePaint.color = trackColorInt
                outlinePaint.strokeWidth = 6f
                outlinePaint.strokeCap = Paint.Cap.ROUND
                outlinePaint.strokeJoin = Paint.Join.ROUND
                outlinePaint.isAntiAlias = true
            }
        )
    }

    val start = points.first()
    mapView.overlays.add(
        CanvasBitmapOverlay(
            position = GeoPoint(start.latitude, start.longitude),
            bitmap = createDistancePillBitmap(
                context = context,
                text = "START",
                borderColorInt = 0xFF22C55E.toInt()
            )
        )
    )

    if (points.size >= 2) {
        val end = points.last()
        mapView.overlays.add(
            CanvasBitmapOverlay(
                position = GeoPoint(end.latitude, end.longitude),
                bitmap = createDistancePillBitmap(
                    context = context,
                    text = String.format(Locale.US, "END (%d pts)", points.size),
                    borderColorInt = trackColorInt
                )
            )
        )
    }
}
