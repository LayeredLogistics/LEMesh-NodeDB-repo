package us.lemesh.nodedb.data

import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos

data class GeoPolygon(
    val name: String,
    val ring: List<Pair<Double, Double>>
) {
    /** Ring vertices are latitude to longitude. */
    fun contains(lat: Double, lon: Double): Boolean {
        if (ring.size < 3) return false
        var inside = false
        var j = ring.lastIndex
        for (i in ring.indices) {
            val (latI, lonI) = ring[i]
            val (latJ, lonJ) = ring[j]
            val intersects = ((latI > lat) != (latJ > lat)) &&
                (lon < (lonJ - lonI) * (lat - latI) / ((latJ - latI).takeIf { abs(it) > 1e-15 } ?: 1e-15) + lonI)
            if (intersects) inside = !inside
            j = i
        }
        return inside
    }
}

data class BridgeSiteConstraints(
    val landOnly: Boolean = true,
    val minElevationMeters: Double? = null,
    val maxDistanceFromRoadKm: Double? = null,
    val excludeAreas: List<BridgeExcludeArea> = emptyList()
)

data class BridgeExcludeArea(
    val latitude: Double,
    val longitude: Double,
    val radiusKm: Double,
    val label: String = "Excluded area"
)

data class RoadPolyline(
    val points: List<Pair<Double, Double>>
)

/**
 * Offline-friendly land/water mask.
 *
 * Terrarium encodes Lake Erie as a nearly constant ~173.8–174.0 m surface, not sea level,
 * so a 0 m ocean test alone cannot keep relays off the lake. This mask combines:
 * - ocean / sea-level DEM cells
 * - a bundled Lake Erie shoreline polygon
 * - Lake Erie surface elevation plus local flatness
 * - optional OSM water polygons when a network lookup succeeded
 */
class LandWaterMask(
    private val grid: TerrariumTileGrid?,
    private val extraWaterPolygons: List<GeoPolygon> = emptyList(),
    private val roads: List<RoadPolyline> = emptyList()
) {
    fun isWater(lat: Double, lon: Double): Boolean {
        if (LAKE_ERIE.contains(lat, lon)) return true
        if (extraWaterPolygons.any { it.contains(lat, lon) }) return true
        val elevation = grid?.sampleElevation(lat, lon) ?: return false
        if (elevation <= OCEAN_MAX_ELEVATION_M) return true
        if (elevation in LAKE_ERIE_SURFACE_MIN_M..LAKE_ERIE_SURFACE_MAX_M && isLocallyFlat(lat, lon, elevation)) {
            return true
        }
        return false
    }

    fun isLand(lat: Double, lon: Double): Boolean = !isWater(lat, lon)

    fun elevationMeters(lat: Double, lon: Double): Double? = grid?.sampleElevation(lat, lon)

    fun distanceToNearestRoadKm(lat: Double, lon: Double): Double? {
        if (roads.isEmpty()) return null
        var best = Double.POSITIVE_INFINITY
        for (road in roads) {
            val pts = road.points
            if (pts.isEmpty()) continue
            if (pts.size == 1) {
                best = minOf(best, MeshGeoUtils.haversineKm(lat, lon, pts[0].first, pts[0].second))
                continue
            }
            for (i in 0 until pts.lastIndex) {
                val d = distancePointToSegmentKm(lat, lon, pts[i], pts[i + 1])
                if (d < best) best = d
            }
        }
        return best.takeIf { it.isFinite() }
    }

    fun rejectionReason(
        lat: Double,
        lon: Double,
        constraints: BridgeSiteConstraints
    ): String? {
        if (constraints.landOnly && isWater(lat, lon)) {
            return "Water / lake surface"
        }
        val elev = elevationMeters(lat, lon)
        val minElev = constraints.minElevationMeters
        if (minElev != null && elev != null && elev < minElev) {
            return "Below minimum elevation ${String.format(Locale.US, "%.0f", minElev)} m"
        }
        val maxRoadKm = constraints.maxDistanceFromRoadKm
        if (maxRoadKm != null && maxRoadKm > 0.0) {
            val roadKm = distanceToNearestRoadKm(lat, lon)
            if (roadKm != null && roadKm > maxRoadKm) {
                return "Farther than ${String.format(Locale.US, "%.1f", maxRoadKm)} km from a mapped road"
            }
        }
        for (area in constraints.excludeAreas) {
            if (area.radiusKm <= 0.0) continue
            val d = MeshGeoUtils.haversineKm(lat, lon, area.latitude, area.longitude)
            if (d <= area.radiusKm) {
                return area.label.ifBlank { "Inside excluded area" }
            }
        }
        return null
    }

    fun localProminenceMeters(lat: Double, lon: Double, radiusKm: Double = 0.35): Double {
        val center = elevationMeters(lat, lon) ?: return 0.0
        val dLat = radiusKm / 111.132
        val dLon = radiusKm / (111.320 * cos(Math.toRadians(lat)).coerceAtLeast(0.15))
        val neighbors = listOf(
            lat + dLat to lon,
            lat - dLat to lon,
            lat to lon + dLon,
            lat to lon - dLon
        ).mapNotNull { (nLat, nLon) -> elevationMeters(nLat, nLon) }
        if (neighbors.isEmpty()) return 0.0
        return center - neighbors.average()
    }

    private fun isLocallyFlat(lat: Double, lon: Double, centerElev: Double): Boolean {
        val grid = grid ?: return true
        val dLat = 0.18 / 111.132
        val dLon = 0.18 / (111.320 * cos(Math.toRadians(lat)).coerceAtLeast(0.15))
        val samples = listOf(
            centerElev,
            grid.sampleElevation(lat + dLat, lon),
            grid.sampleElevation(lat - dLat, lon),
            grid.sampleElevation(lat, lon + dLon),
            grid.sampleElevation(lat, lon - dLon)
        )
        val valid = samples.filterNotNull()
        if (valid.size < 3) return true
        val relief = (valid.maxOrNull() ?: centerElev) - (valid.minOrNull() ?: centerElev)
        return relief <= LAKE_FLATNESS_MAX_RELIEF_M
    }

    companion object {
        const val OCEAN_MAX_ELEVATION_M = 1.0
        const val LAKE_ERIE_SURFACE_MIN_M = 172.6
        const val LAKE_ERIE_SURFACE_MAX_M = 175.4
        const val LAKE_ERIE_FLATNESS_MAX_RELIEF_M = 1.1
        private const val LAKE_FLATNESS_MAX_RELIEF_M = LAKE_ERIE_FLATNESS_MAX_RELIEF_M

        /**
         * Simplified Lake Erie shoreline, latitude to longitude, sufficient to exclude open-water
         * relay picks while leaving the Pennsylvania / Ohio / New York / Ontario shore available.
         */
        val LAKE_ERIE = GeoPolygon(
            name = "Lake Erie",
            ring = listOf(
                41.96 to -83.12,
                41.74 to -83.45,
                41.50 to -83.10,
                41.40 to -82.55,
                41.38 to -82.10,
                41.48 to -81.70,
                41.52 to -81.28,
                41.74 to -81.00,
                41.90 to -80.55,
                42.10 to -80.40,
                42.155 to -80.22,
                42.168 to -80.10,
                42.175 to -79.98,
                42.32 to -79.60,
                42.53 to -79.28,
                42.69 to -79.06,
                42.88 to -78.90,
                42.87 to -78.92,
                42.78 to -79.10,
                42.67 to -79.35,
                42.58 to -79.58,
                42.54 to -79.85,
                42.50 to -80.10,
                42.46 to -80.35,
                42.32 to -80.85,
                42.25 to -81.25,
                42.15 to -81.55,
                42.05 to -81.95,
                41.98 to -82.40,
                41.96 to -82.80,
                41.96 to -83.12
            )
        )

        fun distancePointToSegmentKm(
            lat: Double,
            lon: Double,
            a: Pair<Double, Double>,
            b: Pair<Double, Double>
        ): Double {
            val ax = a.second
            val ay = a.first
            val bx = b.second
            val by = b.first
            val px = lon
            val py = lat
            val dx = bx - ax
            val dy = by - ay
            val len2 = dx * dx + dy * dy
            val t = if (len2 <= 1e-18) 0.0 else (((px - ax) * dx + (py - ay) * dy) / len2).coerceIn(0.0, 1.0)
            val projLat = ay + t * dy
            val projLon = ax + t * dx
            return MeshGeoUtils.haversineKm(lat, lon, projLat, projLon)
        }
    }
}
