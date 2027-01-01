package us.lemesh.nodedb.network

import kotlin.math.cos
import kotlin.math.sin

/**
 * Client-side geometry for Lake Effect coverage cells.
 * Live API cells use `hex:{res}:{lonIndex}:{latIndex}` where lon = lonIndex/100
 * and lat = latIndex * cos(30°) / 100. Contract H3 indexes still decode through [H3CellGeometry].
 */
object LemCoverageGeometry {
    private val LAT_SCALE = 100.0 / cos(Math.toRadians(30.0))

    fun cellBoundary(id: String): List<H3CellGeometry.LatLon> {
        parseLiveHex(id)?.let { (lat, lon) -> return hexAround(lat, lon) }
        return H3CellGeometry.cellBoundary(id)
    }

    fun parseLiveHex(id: String): Pair<Double, Double>? {
        val parts = id.trim().split(':')
        if (parts.size != 4 || !parts[0].equals("hex", ignoreCase = true)) return null
        val lonIndex = parts[2].toDoubleOrNull() ?: return null
        val latIndex = parts[3].toDoubleOrNull() ?: return null
        val lon = lonIndex / 100.0
        val lat = latIndex / LAT_SCALE
        if (!lat.isFinite() || !lon.isFinite()) return null
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        return lat to lon
    }

    private fun hexAround(lat: Double, lon: Double): List<H3CellGeometry.LatLon> {
        val dLon = 0.005
        val dLat = 0.00433
        return (0 until 6).map { i ->
            val angle = Math.toRadians(60.0 * i - 30.0)
            H3CellGeometry.LatLon(lat + dLat * sin(angle), lon + dLon * cos(angle))
        }
    }
}
