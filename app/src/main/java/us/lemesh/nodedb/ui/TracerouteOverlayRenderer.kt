package us.lemesh.nodedb.ui

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Point
import android.graphics.RectF
import android.graphics.Typeface
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import us.lemesh.nodedb.data.DecodedTraceroute
import us.lemesh.nodedb.data.MeshGeoUtils
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.MeshtasticBleParser
import us.lemesh.nodedb.data.TracerouteHopLeg
import us.lemesh.nodedb.data.TraceroutePathFilter
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

internal data class ResolvedTracerouteSegment(
    val fromPoint: GeoPoint,
    val toPoint: GeoPoint,
    val fromNodeNum: Int,
    val toNodeNum: Int,
    val snrDb: Float?,
    val isReturnLeg: Boolean,
    val hopNumber: Int,
    val isBridged: Boolean
)

internal data class ResolvedRelayBadge(
    val point: GeoPoint,
    val nodeNum: Int,
    val hopNumber: Int
)

internal data class ResolvedStopBadge(
    val point: GeoPoint,
    val nodeNum: Int,
    val stopNumber: Int,
    val callsign: String,
    val isEndpoint: Boolean
)

internal data class ResolvedUnplacedHop(
    val estimatedPoint: GeoPoint,
    val nodeNum: Int,
    val hopNumber: Int,
    val callsign: String,
    val isReturnLeg: Boolean
)

internal data class TracerouteRenderGeometry(
    val traceroute: DecodedTraceroute,
    val forwardSegments: List<ResolvedTracerouteSegment>,
    val returnSegments: List<ResolvedTracerouteSegment>,
    val relayBadges: List<ResolvedRelayBadge>,
    val stopBadges: List<ResolvedStopBadge> = emptyList(),
    val missingGpsRelayIds: List<String>,
    val allGpsPoints: List<GeoPoint>,
    val unplacedHops: List<ResolvedUnplacedHop> = emptyList()
)

internal fun tracerouteNodeHex(nodeNum: Int): String =
    MeshtasticBleParser.formatNodeId(MeshtasticBleParser.unsignedNodeNum(nodeNum))

internal data class TracerouteNodeDisplay(
    val longName: String,
    val shortName: String,
    val hexId: String,
    val known: Boolean
) {
    val hexDigits: String get() = hexId.removePrefix("!").lowercase()
    val primaryLabel: String
        get() = if (known) "$longName ($shortName)" else hexDigits
}

internal fun resolveTracerouteNodeDisplay(
    nodeNum: Int,
    allNodes: List<MeshNode>,
    selfNode: MeshNode? = null
): TracerouteNodeDisplay {
    val uNum = MeshtasticBleParser.unsignedNodeNum(nodeNum)
    val hex = MeshtasticBleParser.formatNodeId(uNum)
    val hexDigits = hex.removePrefix("!").lowercase()
    if (MeshtasticBleParser.isUnknownTracerouteNodeNum(nodeNum)) {
        return TracerouteNodeDisplay("UNK", "UNK", hex, known = false)
    }
    val match = selfNode?.takeIf {
        (uNum > 0L && it.num == uNum) || it.id.equals(hex, ignoreCase = true)
    } ?: allNodes.firstOrNull {
        (uNum > 0L && it.num == uNum) || it.id.equals(hex, ignoreCase = true)
    }
    val longName = match?.longName?.trim().orEmpty()
    val shortName = match?.shortName?.trim().orEmpty()
    val known = longName.isNotBlank() || shortName.isNotBlank()
    return TracerouteNodeDisplay(
        longName = longName.ifBlank { shortName }.ifBlank { hexDigits },
        shortName = shortName.ifBlank { longName.take(4) }.ifBlank { hexDigits },
        hexId = hex,
        known = known
    )
}

internal fun formatTracerouteNodeShortName(
    nodeNum: Int,
    allNodes: List<MeshNode>,
    selfNode: MeshNode? = null
): String {
    val display = resolveTracerouteNodeDisplay(nodeNum, allNodes, selfNode)
    return if (display.known) display.shortName else display.hexDigits
}

internal fun formatTracerouteSnrText(snrDb: Float?): String =
    snrDb?.let { String.format(Locale.US, "%+.1f dB", it) }.orEmpty()

internal fun formatTracerouteSnrValueOnly(snrDb: Float?): String =
    snrDb?.let { String.format(Locale.US, "%+.1f", it) } ?: "?"

internal fun formatTracerouteBannerChain(
    traceroute: DecodedTraceroute,
    allNodes: List<MeshNode>,
    pathFilter: TraceroutePathFilter,
    selfNode: MeshNode? = null
): String {
    val hops = when (pathFilter) {
        TraceroutePathFilter.FORWARD_ONLY -> traceroute.forwardHops
        TraceroutePathFilter.RETURN_ONLY -> traceroute.returnHops
        TraceroutePathFilter.BOTH -> traceroute.forwardHops
    }
    if (hops.isEmpty()) {
        return "${formatTracerouteNodeShortName(traceroute.requesterNodeNum, allNodes, selfNode)} \u2192 " +
            formatTracerouteNodeShortName(traceroute.responderNodeNum, allNodes, selfNode)
    }
    val sb = StringBuilder()
    sb.append(formatTracerouteNodeShortName(hops.first().fromNodeNum, allNodes, selfNode))
    hops.forEach { hop ->
        sb.append(" \u2192 ")
        sb.append(formatTracerouteNodeShortName(hop.toNodeNum, allNodes, selfNode))
        hop.snrDb?.let { snr ->
            sb.append(String.format(Locale.US, " (%+.1f dB)", snr))
        }
    }
    return sb.toString()
}

internal const val TRACEROUTE_COLOR_GOOD = 0xFF2EE59A.toInt()
internal const val TRACEROUTE_COLOR_MARGINAL = 0xFFF5B942.toInt()
internal const val TRACEROUTE_COLOR_WEAK = 0xFFFF5A6E.toInt()
internal const val TRACEROUTE_COLOR_UNKNOWN = 0xFF38BDF8.toInt()

internal fun colorForTracerouteSnr(snrDb: Float?): Int = when {
    snrDb == null || !snrDb.isFinite() -> TRACEROUTE_COLOR_UNKNOWN
    snrDb > 2.0f -> TRACEROUTE_COLOR_GOOD
    snrDb >= -8.0f -> TRACEROUTE_COLOR_MARGINAL
    else -> TRACEROUTE_COLOR_WEAK
}

internal fun colorForForwardTracerouteSnr(snrDb: Float?): Int = colorForTracerouteSnr(snrDb)

internal fun resolveTracerouteGeometry(
    traceroute: DecodedTraceroute,
    allNodes: List<MeshNode>,
    selfNode: MeshNode? = null,
    fallbackOriginGps: Pair<Double, Double>? = null,
    connectedRadioNodeNum: Long? = null
): TracerouteRenderGeometry {
    val gpsByUnsignedNum = LinkedHashMap<Long, GeoPoint>()
    val gpsByHexLower = LinkedHashMap<String, GeoPoint>()

    fun registerNodeGps(node: MeshNode) {
        val lat = node.latitude
        val lon = node.longitude
        if (!MeshGeoUtils.isValidGps(lat, lon) || lat == null || lon == null) return
        val point = GeoPoint(lat, lon)
        node.num?.let { gpsByUnsignedNum.putIfAbsent(it, point) }
        val normalizedId = node.id.trim().lowercase(Locale.US)
        if (normalizedId.isNotEmpty()) {
            gpsByHexLower.putIfAbsent(normalizedId, point)
        }
    }

    selfNode?.let(::registerNodeGps)
    allNodes.forEach(::registerNodeGps)

    val requesterUnsigned = MeshtasticBleParser.unsignedNodeNum(traceroute.requesterNodeNum)
    val localOriginUnsigned = selfNode?.num?.takeIf { it > 0L }
        ?: connectedRadioNodeNum?.takeIf { it > 0L }
    val validFallbackPoint = fallbackOriginGps
        ?.takeIf { us.lemesh.nodedb.data.MeshGeoUtils.isValidGps(it.first, it.second) }
        ?.let { GeoPoint(it.first, it.second) }

    fun isLocalOriginNode(nodeNum: Int): Boolean {
        if (nodeNum == 0) return true
        val uNum = MeshtasticBleParser.unsignedNodeNum(nodeNum)
        if (localOriginUnsigned != null) return uNum == localOriginUnsigned
        return requesterUnsigned > 0L && uNum == requesterUnsigned
    }

    fun findGps(nodeNum: Int): GeoPoint? {
        val uNum = MeshtasticBleParser.unsignedNodeNum(nodeNum)
        val hex = MeshtasticBleParser.formatNodeId(uNum).lowercase(Locale.US)
        val nodePoint = gpsByUnsignedNum[uNum] ?: gpsByHexLower[hex]
        if (nodePoint != null) return nodePoint
        return if (isLocalOriginNode(nodeNum)) validFallbackPoint else null
    }

    val missingGpsIds = LinkedHashSet<String>()
    val collectedPoints = ArrayList<GeoPoint>()

    fun buildSegments(
        hops: List<TracerouteHopLeg>,
        fallbackStart: Int,
        fallbackEnd: Int,
        isReturnLeg: Boolean
    ): Pair<List<ResolvedTracerouteSegment>, List<Int>> {
        val chain: List<Int> = if (hops.isNotEmpty()) {
            buildList {
                add(hops.first().fromNodeNum)
                hops.forEach { add(it.toNodeNum) }
            }
        } else if (fallbackStart != 0 && fallbackEnd != 0 && fallbackStart != fallbackEnd) {
            listOf(fallbackStart, fallbackEnd)
        } else {
            emptyList()
        }
        if (chain.size < 2) return emptyList<ResolvedTracerouteSegment>() to chain

        val segments = ArrayList<ResolvedTracerouteSegment>()
        var lastValidIdx = -1
        var lastValidPoint: GeoPoint? = null
        var skippedIntermediate = false
        var segmentNumber = 1

        chain.forEachIndexed { idx, nodeNum ->
            val point = findGps(nodeNum)
            if (point == null) {
                if (nodeNum != 0) {
                    missingGpsIds.add(tracerouteNodeHex(nodeNum))
                }
                if (lastValidIdx >= 0) {
                    skippedIntermediate = true
                }
            } else {
                collectedPoints.add(point)
                if (lastValidIdx >= 0 && lastValidPoint != null) {
                    val directSingleStep = !skippedIntermediate && idx == lastValidIdx + 1
                    val snrDb = if (directSingleStep) hops.getOrNull(lastValidIdx)?.snrDb else null
                    segments.add(
                        ResolvedTracerouteSegment(
                            fromPoint = lastValidPoint!!,
                            toPoint = point,
                            fromNodeNum = chain[lastValidIdx],
                            toNodeNum = nodeNum,
                            snrDb = snrDb,
                            isReturnLeg = isReturnLeg,
                            hopNumber = segmentNumber++,
                            isBridged = !directSingleStep
                        )
                    )
                }
                lastValidIdx = idx
                lastValidPoint = point
                skippedIntermediate = false
            }
        }
        return segments to chain
    }

    val (forwardSegments, forwardChain) = buildSegments(
        hops = traceroute.forwardHops,
        fallbackStart = traceroute.requesterNodeNum,
        fallbackEnd = traceroute.responderNodeNum,
        isReturnLeg = false
    )
    val (returnSegments, returnChain) = if (traceroute.hasReturnPath) {
        buildSegments(
            hops = traceroute.returnHops,
            fallbackStart = traceroute.responderNodeNum,
            fallbackEnd = traceroute.requesterNodeNum,
            isReturnLeg = true
        )
    } else {
        emptyList<ResolvedTracerouteSegment>() to emptyList()
    }

    val badges = ArrayList<ResolvedRelayBadge>()
    val seenRelayNodeNums = HashSet<Int>()
    var relayCounter = 1

    if (forwardChain.size > 2) {
        for (i in 1 until forwardChain.lastIndex) {
            val relayNum = forwardChain[i]
            val point = findGps(relayNum)
            if (point != null && seenRelayNodeNums.add(relayNum)) {
                badges.add(ResolvedRelayBadge(point = point, nodeNum = relayNum, hopNumber = relayCounter))
            }
            relayCounter++
        }
    }
    if (returnChain.size > 2 && forwardChain.size <= 2) {
        var retRelayCounter = 1
        for (i in 1 until returnChain.lastIndex) {
            val relayNum = returnChain[i]
            val point = findGps(relayNum)
            if (point != null && seenRelayNodeNums.add(relayNum)) {
                badges.add(ResolvedRelayBadge(point = point, nodeNum = relayNum, hopNumber = retRelayCounter))
            }
            retRelayCounter++
        }
    }

    // Ordered stop badges (1, 2, 3...) for every resolved stop along the active route (source + relays + dest)
    val stopBadges = ArrayList<ResolvedStopBadge>()
    val stopSourceChain = when {
        forwardChain.size >= 2 -> forwardChain
        returnChain.size >= 2 -> returnChain
        else -> emptyList()
    }
    val seenStopNums = HashSet<Int>()
    var stopNumber = 1
    stopSourceChain.forEachIndexed { idx, nodeNum ->
        val point = findGps(nodeNum)
        if (point != null && seenStopNums.add(nodeNum)) {
            val display = resolveTracerouteNodeDisplay(nodeNum, allNodes, selfNode)
            val callsign = if (display.known) {
                "${display.shortName} ${display.longName} ${display.hexDigits}"
            } else {
                display.hexDigits
            }
            stopBadges.add(
                ResolvedStopBadge(
                    point = point,
                    nodeNum = nodeNum,
                    stopNumber = stopNumber++,
                    callsign = callsign,
                    isEndpoint = idx == 0 || idx == stopSourceChain.lastIndex
                )
            )
        }
    }

        val unplacedHops = ArrayList<ResolvedUnplacedHop>()
        fun collectUnplaced(chain: List<Int>, isReturnLeg: Boolean) {
            if (chain.size < 2) return
            chain.forEachIndexed { idx, nodeNum ->
                if (nodeNum == 0 || findGps(nodeNum) != null) return@forEachIndexed
                val prev = (idx - 1 downTo 0).firstNotNullOfOrNull { findGps(chain[it]) }
                val next = (idx + 1 until chain.size).firstNotNullOfOrNull { findGps(chain[it]) }
                val estimated = when {
                    prev != null && next != null -> GeoPoint(
                        (prev.latitude + next.latitude) / 2.0,
                        (prev.longitude + next.longitude) / 2.0
                    )
                    prev != null -> prev
                    next != null -> next
                    else -> return@forEachIndexed
                }
                unplacedHops.add(
                    ResolvedUnplacedHop(
                        estimatedPoint = estimated,
                        nodeNum = nodeNum,
                        hopNumber = idx,
                        callsign = formatTracerouteNodeShortName(nodeNum, allNodes, selfNode),
                        isReturnLeg = isReturnLeg
                    )
                )
            }
        }
        collectUnplaced(forwardChain, isReturnLeg = false)
        collectUnplaced(returnChain, isReturnLeg = true)

        return TracerouteRenderGeometry(
        traceroute = traceroute,
        forwardSegments = forwardSegments,
        returnSegments = returnSegments,
        relayBadges = badges,
        stopBadges = stopBadges,
        missingGpsRelayIds = missingGpsIds.toList(),
        allGpsPoints = collectedPoints,
        unplacedHops = unplacedHops
    )
}

internal class TracerouteMapOverlay(
    private val geometry: TracerouteRenderGeometry,
    private val pathFilter: TraceroutePathFilter
) : Overlay() {

    private val pA = Point()
    private val pB = Point()
    private val arrowPath = Path()

    private data class UnorderedPairKey(val low: Long, val high: Long)

    private fun pairKey(a: Int, b: Int): UnorderedPairKey {
        val ua = MeshtasticBleParser.unsignedNodeNum(a)
        val ub = MeshtasticBleParser.unsignedNodeNum(b)
        return if (ua <= ub) UnorderedPairKey(ua, ub) else UnorderedPairKey(ub, ua)
    }

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow) return
        val projection = mapView.projection ?: return
        val density = mapView.context.resources.displayMetrics.density.coerceAtLeast(1f)

        val drawForward = pathFilter == TraceroutePathFilter.BOTH || pathFilter == TraceroutePathFilter.FORWARD_ONLY
        val drawReturn = (pathFilter == TraceroutePathFilter.BOTH || pathFilter == TraceroutePathFilter.RETURN_ONLY) &&
            geometry.returnSegments.isNotEmpty()

        val forwardByPair = HashMap<UnorderedPairKey, ResolvedTracerouteSegment>()
        if (drawForward) {
            geometry.forwardSegments.forEach { seg ->
                forwardByPair.putIfAbsent(pairKey(seg.fromNodeNum, seg.toNodeNum), seg)
            }
        }
        val returnByPair = HashMap<UnorderedPairKey, ResolvedTracerouteSegment>()
        if (drawReturn) {
            geometry.returnSegments.forEach { seg ->
                returnByPair.putIfAbsent(pairKey(seg.fromNodeNum, seg.toNodeNum), seg)
            }
        }

        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        val bridgedDash = DashPathEffect(floatArrayOf(12f * density, 6f * density), 0f)
        val returnDash = DashPathEffect(floatArrayOf(8f * density, 6f * density), 0f)

        val pillFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = 0xF0151F2B.toInt()
        }
        val pillBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.2f * density
            color = 0xFF243242.toInt()
        }
        val pillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF8FAFC.toInt()
            textSize = 11f * density
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }

        val combinedPairsDrawn = HashSet<UnorderedPairKey>()
        val occupied = ArrayList<RectF>()
        val zoom = mapView.zoomLevelDouble
        val showSecondaryLabels = zoom >= 12.0

        if (drawForward) {
            geometry.forwardSegments.forEach { seg ->
                projection.toPixels(seg.fromPoint, pA)
                projection.toPixels(seg.toPoint, pB)
                val x1 = pA.x.toFloat()
                val y1 = pA.y.toFloat()
                val x2 = pB.x.toFloat()
                val y2 = pB.y.toFloat()
                val segLen = hypot(x2 - x1, y2 - y1)
                if (segLen < 2f) return@forEach

                val colorInt = colorForTracerouteSnr(seg.snrDb)
                linePaint.color = colorInt
                linePaint.strokeWidth = 3.5f * density
                linePaint.pathEffect = if (seg.isBridged) bridgedDash else null
                canvas.drawLine(x1, y1, x2, y2, linePaint)

                drawDirectionArrow(
                    canvas = canvas,
                    x1 = x1,
                    y1 = y1,
                    x2 = x2,
                    y2 = y2,
                    t = 0.66f,
                    sizePx = 7.5f * density,
                    colorInt = colorInt,
                    paint = arrowPaint
                )

                val key = pairKey(seg.fromNodeNum, seg.toNodeNum)
                val matchingReturn = if (drawReturn) returnByPair[key] else null
                val pillLabel = if (matchingReturn != null && combinedPairsDrawn.add(key)) {
                    listOfNotNull(
                        seg.snrDb?.let { formatTracerouteSnrValueOnly(it) },
                        matchingReturn.snrDb?.let { formatTracerouteSnrText(it) }
                    ).joinToString(" / ")
                } else {
                    formatTracerouteSnrText(seg.snrDb)
                }
                if (pillLabel.isNotBlank() && showSecondaryLabels) {
                    pillBorderPaint.color = colorInt
                    pillTextPaint.color = colorInt
                    drawSnrPill(
                        canvas = canvas,
                        cx = (x1 + x2) * 0.5f,
                        cy = (y1 + y2) * 0.5f - if (matchingReturn != null) 8f * density else 0f,
                        label = pillLabel,
                        density = density,
                        fillPaint = pillFillPaint,
                        borderPaint = pillBorderPaint,
                        textPaint = pillTextPaint,
                        occupied = occupied
                    )
                }
            }
        }

        if (drawReturn) {
            geometry.returnSegments.forEach { seg ->
                projection.toPixels(seg.fromPoint, pA)
                projection.toPixels(seg.toPoint, pB)
                var x1 = pA.x.toFloat()
                var y1 = pA.y.toFloat()
                var x2 = pB.x.toFloat()
                var y2 = pB.y.toFloat()
                val dx = x2 - x1
                val dy = y2 - y1
                val segLen = hypot(dx, dy)
                if (segLen < 2f) return@forEach

                val key = pairKey(seg.fromNodeNum, seg.toNodeNum)
                val overlapsForward = drawForward && forwardByPair.containsKey(key)
                if (overlapsForward) {
                    val offsetPx = 6f * density
                    val nx = -dy / segLen
                    val ny = dx / segLen
                    x1 += nx * offsetPx
                    y1 += ny * offsetPx
                    x2 += nx * offsetPx
                    y2 += ny * offsetPx
                }

                val returnColor = colorForTracerouteSnr(seg.snrDb)
                linePaint.color = returnColor
                linePaint.strokeWidth = 2.5f * density
                linePaint.pathEffect = returnDash
                canvas.drawLine(x1, y1, x2, y2, linePaint)

                drawDirectionArrow(
                    canvas = canvas,
                    x1 = x1,
                    y1 = y1,
                    x2 = x2,
                    y2 = y2,
                    t = 0.66f,
                    sizePx = 6.5f * density,
                    colorInt = returnColor,
                    paint = arrowPaint
                )

                val returnLabel = formatTracerouteSnrText(seg.snrDb)
                if (returnLabel.isNotBlank() && showSecondaryLabels &&
                    (!overlapsForward || !combinedPairsDrawn.contains(key))
                ) {
                    pillBorderPaint.color = returnColor
                    pillTextPaint.color = returnColor
                    drawSnrPill(
                        canvas = canvas,
                        cx = (x1 + x2) * 0.5f,
                        cy = (y1 + y2) * 0.5f + 12f * density,
                        label = "RET $returnLabel",
                        density = density,
                        fillPaint = pillFillPaint,
                        borderPaint = pillBorderPaint,
                        textPaint = pillTextPaint,
                        occupied = occupied
                    )
                }
            }
        }

        // Ordered stop markers (1 • BASE, 2 • REL2, 3 • DEST...) for every resolved stop along the path
        if (geometry.stopBadges.isNotEmpty()) {
            val stopFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = 0xF2151F2B.toInt()
            }
            val stopBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.5f * density
            }
            val stopText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFF8FAFC.toInt()
                textSize = 11f * density
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val badgeOffsetY = -18f * density
            geometry.stopBadges.forEach { stop ->
                projection.toPixels(stop.point, pA)
                val cx = pA.x.toFloat()
                val cy = pA.y.toFloat() + badgeOffsetY
                stopBorder.color = if (stop.isEndpoint) TRACEROUTE_COLOR_GOOD else TRACEROUTE_COLOR_UNKNOWN
                val label = "${stop.stopNumber} \u2022 ${stop.callsign}"
                drawSnrPill(
                    canvas = canvas,
                    cx = cx,
                    cy = cy,
                    label = label,
                    density = density,
                    fillPaint = stopFill,
                    borderPaint = stopBorder,
                    textPaint = stopText,
                    occupied = occupied,
                    force = true
                )
            }
        }

        if (geometry.unplacedHops.isNotEmpty()) {
            val unplacedFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = 0xF23A2A12.toInt()
            }
            val unplacedBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.6f * density
                color = TRACEROUTE_COLOR_MARGINAL
            }
            val unplacedText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = TRACEROUTE_COLOR_MARGINAL
                textSize = 10f * density
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                textAlign = Paint.Align.LEFT
            }
            val lines = geometry.unplacedHops.map { hop ->
                val leg = if (hop.isReturnLeg) "R" else "F"
                "$leg${hop.hopNumber} ${hop.callsign}"
            }
            val pad = 8f * density
            val lineH = 14f * density
            val width = (lines.maxOf { unplacedText.measureText(it) } + pad * 2f).coerceAtLeast(96f * density)
            val height = pad * 2f + lineH * (lines.size + 1)
            val left = 12f * density
            val top = canvas.height - height - 72f * density
            val rect = RectF(left, top, left + width, top + height)
            canvas.drawRoundRect(rect, 6f * density, 6f * density, unplacedFill)
            canvas.drawRoundRect(rect, 6f * density, 6f * density, unplacedBorder)
            canvas.drawText("Unplaced hops", left + pad, top + pad + 10f * density, unplacedText)
            lines.forEachIndexed { index, line ->
                canvas.drawText(line, left + pad, top + pad + lineH * (index + 2), unplacedText)
            }
        }
    }

    private fun drawDirectionArrow(
        canvas: Canvas,
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        t: Float,
        sizePx: Float,
        colorInt: Int,
        paint: Paint
    ) {
        val tipX = x1 + (x2 - x1) * t
        val tipY = y1 + (y2 - y1) * t
        val angle = atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())
        val spread = 0.55
        val leftX = tipX - (sizePx * cos(angle - spread)).toFloat()
        val leftY = tipY - (sizePx * sin(angle - spread)).toFloat()
        val rightX = tipX - (sizePx * cos(angle + spread)).toFloat()
        val rightY = tipY - (sizePx * sin(angle + spread)).toFloat()

        arrowPath.reset()
        arrowPath.moveTo(tipX, tipY)
        arrowPath.lineTo(leftX, leftY)
        arrowPath.lineTo(rightX, rightY)
        arrowPath.close()

        paint.color = colorInt
        canvas.drawPath(arrowPath, paint)
    }

    private fun drawSnrPill(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        label: String,
        density: Float,
        fillPaint: Paint,
        borderPaint: Paint,
        textPaint: Paint,
        occupied: MutableList<RectF>? = null,
        force: Boolean = false
    ) {
        if (label.isBlank()) return
        val padH = 6f * density
        val textW = textPaint.measureText(label)
        val pillW = max(textW + padH * 2f, 36f * density)
        val pillH = 18f * density
        var rect = RectF(
            cx - pillW / 2f,
            cy - pillH / 2f,
            cx + pillW / 2f,
            cy + pillH / 2f
        )
        if (occupied != null && !force) {
            var attempts = 0
            while (attempts < 4 && occupied.any { RectF.intersects(it, rect) }) {
                rect = RectF(rect.left, rect.top - pillH - 2f * density, rect.right, rect.bottom - pillH - 2f * density)
                attempts++
            }
            if (occupied.any { RectF.intersects(it, rect) }) return
        }
        occupied?.add(RectF(rect))
        val corner = 5f * density
        canvas.drawRoundRect(rect, corner, corner, fillPaint)
        canvas.drawRoundRect(rect, corner, corner, borderPaint)
        val textY = rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(label, rect.centerX(), textY, textPaint)
    }
}

internal fun addTracerouteOverlays(
    mapView: MapView,
    traceroute: DecodedTraceroute,
    allNodes: List<MeshNode>,
    selfNode: MeshNode? = null,
    pathFilter: TraceroutePathFilter = TraceroutePathFilter.BOTH,
    fallbackOriginGps: Pair<Double, Double>? = null,
    connectedRadioNodeNum: Long? = null
): TracerouteRenderGeometry {
    val geometry = resolveTracerouteGeometry(
        traceroute = traceroute,
        allNodes = allNodes,
        selfNode = selfNode,
        fallbackOriginGps = fallbackOriginGps,
        connectedRadioNodeNum = connectedRadioNodeNum
    )
    if (geometry.forwardSegments.isNotEmpty() || geometry.returnSegments.isNotEmpty()) {
        mapView.overlays.add(TracerouteMapOverlay(geometry = geometry, pathFilter = pathFilter))
    }
    return geometry
}
