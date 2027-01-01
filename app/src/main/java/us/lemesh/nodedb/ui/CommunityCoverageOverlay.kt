package us.lemesh.nodedb.ui

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import us.lemesh.nodedb.network.LemCoverageCell
import us.lemesh.nodedb.network.LemCoverageGeometry

class CommunityCoverageOverlay(
    private val cells: List<LemCoverageCell>
) : Overlay() {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = Color.argb(160, 56, 189, 248)
    }

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow || cells.isEmpty()) return
        runCatching {
            val projection = mapView.projection ?: return
            val maxCount = cells.maxOf { it.count }.coerceAtLeast(1)
            cells.forEach { cell ->
                val boundary = LemCoverageGeometry.cellBoundary(cell.h3)
                if (boundary.size < 3) return@forEach
                val path = Path()
                boundary.forEachIndexed { index, pt ->
                    val pixel = projection.toPixels(GeoPoint(pt.lat, pt.lon), null)
                    if (index == 0) path.moveTo(pixel.x.toFloat(), pixel.y.toFloat())
                    else path.lineTo(pixel.x.toFloat(), pixel.y.toFloat())
                }
                path.close()
                val intensity = (cell.count.toFloat() / maxCount).coerceIn(0.15f, 1f)
                fill.color = Color.argb((70 + 120 * intensity).toInt(), 14, 165, 233)
                canvas.drawPath(path, fill)
                canvas.drawPath(path, stroke)
            }
        }
    }
}
