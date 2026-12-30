package us.lemesh.nodedb.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Point
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import us.lemesh.nodedb.data.MeshWaypoint

internal fun addWaypointOverlays(mapView: MapView, waypoints: List<MeshWaypoint>) {
    val live = waypoints.filter { it.hasPosition() && !it.isExpired() }
    if (live.isEmpty()) return
    mapView.overlays.add(WaypointOverlay(live))
}

private class WaypointOverlay(
    private val waypoints: List<MeshWaypoint>
) : Overlay() {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFC857.toInt()
        style = Paint.Style.FILL
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        textSize = 28f
    }

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow) return
        val projection = mapView.projection
        val point = Point()
        waypoints.forEach { waypoint ->
            projection.toPixels(GeoPoint(waypoint.latitude!!, waypoint.longitude!!), point)
            canvas.drawCircle(point.x.toFloat(), point.y.toFloat(), 12f, fill)
            canvas.drawText(waypoint.name.take(12), point.x + 16f, point.y.toFloat(), text)
        }
    }
}
