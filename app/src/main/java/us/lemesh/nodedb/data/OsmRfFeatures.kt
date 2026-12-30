package us.lemesh.nodedb.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

data class OsmRfFeatureSet(
    val waterPolygons: List<GeoPolygon> = emptyList(),
    val roads: List<RoadPolyline> = emptyList(),
    val sourceNote: String = "No OSM features loaded"
)

/**
 * Best-effort Overpass lookup for water polygons and roads. Failures are non-fatal:
 * the bridge finder still has the Terrarium / Lake Erie mask.
 */
object OsmRfFeatures {
    private const val OVERPASS_URL = "https://overpass-api.de/api/interpreter"
    private const val CONNECT_TIMEOUT_MS = 6_000
    private const val READ_TIMEOUT_MS = 10_000

    suspend fun fetchForBounds(
        northLat: Double,
        southLat: Double,
        westLon: Double,
        eastLon: Double
    ): OsmRfFeatureSet = withContext(Dispatchers.IO) {
        runCatching {
            val bbox = "$southLat,$westLon,$northLat,$eastLon"
            val query = """
                [out:json][timeout:10];
                (
                  way["natural"="water"]($bbox);
                  way["waterway"="riverbank"]($bbox);
                  way["highway"~"motorway|trunk|primary|secondary|tertiary|unclassified|residential|service|track"]($bbox);
                );
                out geom;
            """.trimIndent()
            val body = "data=${URLEncoder.encode(query, StandardCharsets.UTF_8.name())}"
            val connection = (URL(OVERPASS_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                doOutput = true
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                setRequestProperty("Accept", "application/json")
            }
            try {
                connection.outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) }
                val code = connection.responseCode
                if (code !in 200..299) {
                    return@runCatching OsmRfFeatureSet(sourceNote = "OSM lookup HTTP $code")
                }
                val text = connection.inputStream.bufferedReader().use { it.readText() }
                parseOverpass(text)
            } finally {
                connection.disconnect()
            }
        }.getOrElse { err ->
            OsmRfFeatureSet(sourceNote = "OSM lookup unavailable (${err.message ?: "offline"})")
        }
    }

    internal fun parseOverpass(jsonText: String): OsmRfFeatureSet {
        val root = JSONObject(jsonText)
        val elements = root.optJSONArray("elements") ?: return OsmRfFeatureSet(sourceNote = "OSM response had no elements")
        val water = mutableListOf<GeoPolygon>()
        val roads = mutableListOf<RoadPolyline>()
        for (i in 0 until elements.length()) {
            val el = elements.optJSONObject(i) ?: continue
            val tags = el.optJSONObject("tags") ?: JSONObject()
            val geom = el.optJSONArray("geometry") ?: continue
            val pts = ArrayList<Pair<Double, Double>>(geom.length())
            for (g in 0 until geom.length()) {
                val p = geom.optJSONObject(g) ?: continue
                val lat = p.optDouble("lat", Double.NaN)
                val lon = p.optDouble("lon", Double.NaN)
                if (lat.isFinite() && lon.isFinite()) pts.add(lat to lon)
            }
            if (pts.size < 2) continue
            val isWater = tags.optString("natural") == "water" || tags.optString("waterway") == "riverbank"
            if (isWater && pts.size >= 3) {
                water.add(GeoPolygon(name = tags.optString("name", "OSM water"), ring = pts))
            } else if (tags.has("highway")) {
                roads.add(RoadPolyline(pts))
            }
        }
        return OsmRfFeatureSet(
            waterPolygons = water,
            roads = roads,
            sourceNote = "OSM water ${water.size} • roads ${roads.size}"
        )
    }
}
