package us.lemesh.nodedb.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Point
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import us.lemesh.nodedb.data.MeshGeoUtils
import us.lemesh.nodedb.data.MeshNode
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.tan

data class SpiderfySpoke(
    val node: MeshNode,
    val position: GeoPoint,
    val ringIndex: Int,
    val angleRad: Double
)

data class SpiderfiedCluster(
    val anchorLatLng: GeoPoint,
    val nodes: List<MeshNode>,
    val spokes: List<SpiderfySpoke>
)

data class NodeClusterGroup(
    val id: String,
    val center: GeoPoint,
    val nodes: List<MeshNode>,
    val containsConnectedRadio: Boolean,
    val maxSpreadMeters: Double
)

data class NodeClusteringResult(
    val clusters: List<NodeClusterGroup>,
    val unclusteredNodes: List<MeshNode>
)

sealed interface ClusterTapAction {
    data class ZoomToCluster(val center: GeoPoint, val zoom: Double) : ClusterTapAction
    data class SpiderfyCluster(val anchor: GeoPoint, val nodes: List<MeshNode>) : ClusterTapAction
}

object SpiderfyController {
    const val CLUSTER_RADIUS_DP = 44.0
    const val CLUSTER_MAX_ZOOM = 15.0
    const val PIN_TOUCH_RADIUS_DP = 28.0
    const val SINGLE_RING_RADIUS_DP = 48f
    const val INNER_RING_RADIUS_DP = 42f
    const val OUTER_RING_RADIUS_DP = 76f
    const val MAX_SINGLE_RING_NODES = 8
    const val CO_LOCATED_SPREAD_THRESHOLD_METERS = 15.0
    const val MAX_EXPANSION_ZOOM = 16.0

    fun isConnectedRadio(node: MeshNode, connectedRadioNodeNum: Long?): Boolean {
        return node.isSelf || (connectedRadioNodeNum != null && node.num == connectedRadioNodeNum)
    }

    fun nodeSortPriority(
        node: MeshNode,
        connectedRadioNodeNum: Long?,
        priorityKeys: Set<String> = emptySet()
    ): Float = when {
        isConnectedRadio(node, connectedRadioNodeNum) -> 100f
        node.stableKey in priorityKeys -> 90f
        node.isManual -> 70f
        else -> 50f
    }

    fun latLonToMercatorDp(lat: Double, lon: Double, zoom: Double): Pair<Double, Double> {
        val worldDp = 256.0 * 2.0.pow(zoom)
        val x = ((lon + 180.0) / 360.0) * worldDp
        val clampedLat = lat.coerceIn(-85.05112878, 85.05112878)
        val latRad = Math.toRadians(clampedLat)
        val y = (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * worldDp
        return x to y
    }

    fun mercatorDpToLatLon(x: Double, y: Double, zoom: Double): GeoPoint {
        val worldDp = 256.0 * 2.0.pow(zoom)
        val lon = (x / worldDp) * 360.0 - 180.0
        val n = PI - (2.0 * PI * y) / worldDp
        val lat = Math.toDegrees(atan(sinh(n)))
        return GeoPoint(lat.coerceIn(-85.05112878, 85.05112878), ((lon + 540.0) % 360.0) - 180.0)
    }

    fun clusterNodesForZoom(
        nodes: List<MeshNode>,
        zoomLevel: Double,
        connectedRadioNodeNum: Long? = null,
        priorityKeys: Set<String> = emptySet(),
        excludedKeys: Set<String> = emptySet(),
        maxClusterZoom: Double = CLUSTER_MAX_ZOOM,
        clusterRadiusDp: Double = CLUSTER_RADIUS_DP
    ): NodeClusteringResult {
        val eligible = nodes
            .asSequence()
            .filter { it.hasValidGps && it.stableKey !in excludedKeys }
            .sortedWith(
                compareByDescending<MeshNode> { nodeSortPriority(it, connectedRadioNodeNum, priorityKeys) }
                    .thenBy { it.stableKey }
            )
            .toList()

        if (eligible.isEmpty()) {
            return NodeClusteringResult(clusters = emptyList(), unclusteredNodes = emptyList())
        }

        if (zoomLevel > maxClusterZoom) {
            return NodeClusteringResult(clusters = emptyList(), unclusteredNodes = eligible)
        }

        data class Bucket(
            val members: MutableList<MeshNode>,
            var sumLat: Double,
            var sumLon: Double,
            var centroidX: Double,
            var centroidY: Double
        )

        val buckets = mutableListOf<Bucket>()
        for (node in eligible) {
            val lat = node.latitude!!
            val lon = node.longitude!!
            val (px, py) = latLonToMercatorDp(lat, lon, zoomLevel)

            var bestBucket: Bucket? = null
            var bestDist = Double.MAX_VALUE
            for (bucket in buckets) {
                val dist = hypot(px - bucket.centroidX, py - bucket.centroidY)
                if (dist <= clusterRadiusDp && dist < bestDist) {
                    bestDist = dist
                    bestBucket = bucket
                }
            }

            if (bestBucket == null) {
                buckets.add(
                    Bucket(
                        members = mutableListOf(node),
                        sumLat = lat,
                        sumLon = lon,
                        centroidX = px,
                        centroidY = py
                    )
                )
            } else {
                bestBucket.members.add(node)
                bestBucket.sumLat += lat
                bestBucket.sumLon += lon
                val count = bestBucket.members.size.toDouble()
                val avgLat = bestBucket.sumLat / count
                val avgLon = bestBucket.sumLon / count
                val (cx, cy) = latLonToMercatorDp(avgLat, avgLon, zoomLevel)
                bestBucket.centroidX = cx
                bestBucket.centroidY = cy
            }
        }

        val clusters = mutableListOf<NodeClusterGroup>()
        val unclustered = mutableListOf<MeshNode>()

        for (bucket in buckets) {
            if (bucket.members.size == 1) {
                unclustered.add(bucket.members.first())
            } else {
                val count = bucket.members.size.toDouble()
                val centerLat = bucket.sumLat / count
                val centerLon = bucket.sumLon / count
                val spreadMeters = computeMaxSpreadMeters(bucket.members)
                val hasSelf = bucket.members.any { isConnectedRadio(it, connectedRadioNodeNum) }
                val id = bucket.members.first().stableKey + "_c${bucket.members.size}"
                clusters.add(
                    NodeClusterGroup(
                        id = id,
                        center = GeoPoint(centerLat, centerLon),
                        nodes = bucket.members.toList(),
                        containsConnectedRadio = hasSelf,
                        maxSpreadMeters = spreadMeters
                    )
                )
            }
        }

        return NodeClusteringResult(clusters = clusters, unclusteredNodes = unclustered)
    }

    fun computeMaxSpreadMeters(nodes: List<MeshNode>): Double {
        if (nodes.size < 2) return 0.0
        val gpsNodes = nodes.filter { it.hasValidGps }
        if (gpsNodes.size < 2) return 0.0
        if (gpsNodes.size <= 150) {
            var maxKm = 0.0
            for (i in 0 until gpsNodes.size - 1) {
                val aLat = gpsNodes[i].latitude!!
                val aLon = gpsNodes[i].longitude!!
                for (j in i + 1 until gpsNodes.size) {
                    val dKm = MeshGeoUtils.haversineKm(aLat, aLon, gpsNodes[j].latitude!!, gpsNodes[j].longitude!!)
                    if (dKm > maxKm) maxKm = dKm
                }
            }
            return maxKm * 1000.0
        }
        val minLat = gpsNodes.minOf { it.latitude!! }
        val maxLat = gpsNodes.maxOf { it.latitude!! }
        val minLon = gpsNodes.minOf { it.longitude!! }
        val maxLon = gpsNodes.maxOf { it.longitude!! }
        return MeshGeoUtils.haversineKm(minLat, minLon, maxLat, maxLon) * 1000.0
    }

    fun computeExpansionZoom(
        maxSpreadMeters: Double,
        clusterRadiusDp: Double = CLUSTER_RADIUS_DP,
        centerLat: Double = 42.0
    ): Double {
        if (maxSpreadMeters <= 0.05) return 22.0
        val cosLat = cos(Math.toRadians(centerLat.coerceIn(-85.0, 85.0))).coerceAtLeast(0.05)
        val ratio = (clusterRadiusDp * 156543.03392 * cosLat) / maxSpreadMeters
        if (ratio <= 1.0) return 1.0
        return ceil(log2(ratio))
    }

    fun decideClusterTapAction(
        cluster: NodeClusterGroup,
        currentZoom: Double
    ): ClusterTapAction {
        val expansionZoom = computeExpansionZoom(
            maxSpreadMeters = cluster.maxSpreadMeters,
            clusterRadiusDp = CLUSTER_RADIUS_DP,
            centerLat = cluster.center.latitude
        )
        return if (expansionZoom <= MAX_EXPANSION_ZOOM &&
            cluster.maxSpreadMeters > CO_LOCATED_SPREAD_THRESHOLD_METERS &&
            currentZoom < CLUSTER_MAX_ZOOM
        ) {
            ClusterTapAction.ZoomToCluster(
                center = cluster.center,
                zoom = expansionZoom.coerceIn(currentZoom + 1.0, MAX_EXPANSION_ZOOM)
            )
        } else {
            ClusterTapAction.SpiderfyCluster(
                anchor = cluster.center,
                nodes = cluster.nodes
            )
        }
    }

    fun findOverlappingNodesWithinTouchRadius(
        anchorGeo: GeoPoint,
        nodes: List<MeshNode>,
        zoomLevel: Double,
        connectedRadioNodeNum: Long? = null,
        priorityKeys: Set<String> = emptySet(),
        touchRadiusDp: Double = PIN_TOUCH_RADIUS_DP
    ): List<MeshNode> {
        val (ax, ay) = latLonToMercatorDp(anchorGeo.latitude, anchorGeo.longitude, zoomLevel)
        return nodes
            .asSequence()
            .filter { it.hasValidGps }
            .filter { node ->
                val (nx, ny) = latLonToMercatorDp(node.latitude!!, node.longitude!!, zoomLevel)
                hypot(nx - ax, ny - ay) <= touchRadiusDp
            }
            .sortedWith(
                compareByDescending<MeshNode> { nodeSortPriority(it, connectedRadioNodeNum, priorityKeys) }
                    .thenBy { it.stableKey }
            )
            .toList()
    }

    fun computeScreenSpaceSpiderfySpokes(
        anchor: GeoPoint,
        nodes: List<MeshNode>,
        toScreen: (GeoPoint) -> Pair<Float, Float>,
        toGeo: (Float, Float) -> GeoPoint,
        density: Float,
        connectedRadioNodeNum: Long? = null,
        priorityKeys: Set<String> = emptySet()
    ): List<SpiderfySpoke> {
        if (nodes.isEmpty()) return emptyList()
        val sortedNodes = nodes.sortedWith(
            compareByDescending<MeshNode> { nodeSortPriority(it, connectedRadioNodeNum, priorityKeys) }
                .thenBy { it.stableKey }
        )
        val (anchorX, anchorY) = toScreen(anchor)
        val safeDensity = max(density, 1f)
        val spokes = ArrayList<SpiderfySpoke>(sortedNodes.size)

        if (sortedNodes.size <= MAX_SINGLE_RING_NODES) {
            val radiusPx = SINGLE_RING_RADIUS_DP * safeDensity
            val step = (2.0 * PI) / sortedNodes.size
            sortedNodes.forEachIndexed { idx, node ->
                val angle = -PI / 2.0 + idx * step
                val sx = anchorX + (radiusPx * cos(angle)).toFloat()
                val sy = anchorY + (radiusPx * sin(angle)).toFloat()
                spokes.add(
                    SpiderfySpoke(
                        node = node,
                        position = toGeo(sx, sy),
                        ringIndex = 0,
                        angleRad = angle
                    )
                )
            }
        } else {
            val innerCount = MAX_SINGLE_RING_NODES
            val outerCount = sortedNodes.size - innerCount
            val innerRadiusPx = INNER_RING_RADIUS_DP * safeDensity
            val outerRadiusPx = OUTER_RING_RADIUS_DP * safeDensity
            val innerStep = (2.0 * PI) / innerCount
            val outerStep = (2.0 * PI) / outerCount
            val outerPhase = PI / max(outerCount, 8)

            sortedNodes.forEachIndexed { idx, node ->
                if (idx < innerCount) {
                    val angle = -PI / 2.0 + idx * innerStep
                    val sx = anchorX + (innerRadiusPx * cos(angle)).toFloat()
                    val sy = anchorY + (innerRadiusPx * sin(angle)).toFloat()
                    spokes.add(
                        SpiderfySpoke(
                            node = node,
                            position = toGeo(sx, sy),
                            ringIndex = 0,
                            angleRad = angle
                        )
                    )
                } else {
                    val outerIdx = idx - innerCount
                    val angle = -PI / 2.0 + outerPhase + outerIdx * outerStep
                    val sx = anchorX + (outerRadiusPx * cos(angle)).toFloat()
                    val sy = anchorY + (outerRadiusPx * sin(angle)).toFloat()
                    spokes.add(
                        SpiderfySpoke(
                            node = node,
                            position = toGeo(sx, sy),
                            ringIndex = 1,
                            angleRad = angle
                        )
                    )
                }
            }
        }
        return spokes
    }

    fun computeSpokesForMapView(
        mapView: MapView,
        anchor: GeoPoint,
        nodes: List<MeshNode>,
        connectedRadioNodeNum: Long? = null,
        priorityKeys: Set<String> = emptySet()
    ): List<SpiderfySpoke> {
        val density = mapView.context.resources.displayMetrics.density
        val projection = mapView.projection
        val zoom = mapView.zoomLevelDouble
        val canUseProjection = projection != null && mapView.width > 0 && mapView.height > 0
        return if (canUseProjection) {
            val screenPoint = Point()
            computeScreenSpaceSpiderfySpokes(
                anchor = anchor,
                nodes = nodes,
                toScreen = { geo ->
                    projection.toPixels(geo, screenPoint)
                    screenPoint.x.toFloat() to screenPoint.y.toFloat()
                },
                toGeo = { sx, sy ->
                    val geo = projection.fromPixels(sx.toInt(), sy.toInt())
                    GeoPoint(geo.latitude, geo.longitude)
                },
                density = density,
                connectedRadioNodeNum = connectedRadioNodeNum,
                priorityKeys = priorityKeys
            )
        } else {
            computeScreenSpaceSpiderfySpokes(
                anchor = anchor,
                nodes = nodes,
                toScreen = { geo ->
                    val (mx, my) = latLonToMercatorDp(geo.latitude, geo.longitude, zoom)
                    (mx * density).toFloat() to (my * density).toFloat()
                },
                toGeo = { sx, sy ->
                    mercatorDpToLatLon(sx / density.toDouble(), sy / density.toDouble(), zoom)
                },
                density = density,
                connectedRadioNodeNum = connectedRadioNodeNum,
                priorityKeys = priorityKeys
            )
        }
    }

    fun formatLastHeardAgeShort(
        lastHeardEpochSec: Long?,
        nowMs: Long = System.currentTimeMillis()
    ): String {
        if (lastHeardEpochSec == null || lastHeardEpochSec <= 0L) return "—"
        val normalizedSec = if (lastHeardEpochSec > 10_000_000_000L) lastHeardEpochSec / 1000L else lastHeardEpochSec
        val diffSec = (nowMs / 1000L) - normalizedSec
        return when {
            diffSec < 60L -> "now"
            diffSec < 3600L -> "${diffSec / 60L}m ago"
            diffSec < 86400L -> "${diffSec / 3600L}h ago"
            else -> "${diffSec / 86400L}d ago"
        }
    }
}

class SpiderfyMapOverlay(
    private val anchor: GeoPoint,
    private val spokes: List<SpiderfySpoke>
) : Overlay() {

    private val screenAnchor = Point()
    private val screenSpoke = Point()

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow || spokes.isEmpty()) return
        val projection = mapView.projection ?: return
        val density = mapView.context.resources.displayMetrics.density

        projection.toPixels(anchor, screenAnchor)

        val spokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xA606B6D4.toInt() // #06B6D4 at ~65% alpha
            style = Paint.Style.STROKE
            strokeWidth = 1.5f * density
            strokeCap = Paint.Cap.ROUND
        }

        for (spoke in spokes) {
            projection.toPixels(spoke.position, screenSpoke)
            canvas.drawLine(
                screenAnchor.x.toFloat(),
                screenAnchor.y.toFloat(),
                screenSpoke.x.toFloat(),
                screenSpoke.y.toFloat(),
                spokePaint
            )
        }

        val anchorFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF06B6D4.toInt()
            style = Paint.Style.FILL
        }
        val anchorStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF131C26.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 1.5f * density
        }
        val dotRadius = 4f * density
        canvas.drawCircle(screenAnchor.x.toFloat(), screenAnchor.y.toFloat(), dotRadius, anchorFillPaint)
        canvas.drawCircle(screenAnchor.x.toFloat(), screenAnchor.y.toFloat(), dotRadius, anchorStrokePaint)
    }
}
