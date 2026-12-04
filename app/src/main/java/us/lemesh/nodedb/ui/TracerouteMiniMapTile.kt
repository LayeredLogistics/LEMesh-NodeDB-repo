package us.lemesh.nodedb.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.DecodedTraceroute
import us.lemesh.nodedb.data.MeshGeoUtils
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.MeshtasticBleParser
import us.lemesh.nodedb.data.TracerouteHopLeg
import us.lemesh.nodedb.data.TracerouteRecordEntity
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.tnum
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

data class ResolvedTraceHop(
    val nodeNum: Int,
    val shortName: String,
    val longName: String,
    val latitude: Double?,
    val longitude: Double?,
    val snrDb: Float?,
    val isReturnLeg: Boolean = false,
    val isOrigin: Boolean = false,
    val isTarget: Boolean = false,
    val hopOrder: Int = 0
) {
    val hasValidGps: Boolean
        get() = latitude != null && longitude != null &&
            latitude.isFinite() && longitude.isFinite() &&
            (latitude != 0.0 || longitude != 0.0) &&
            latitude in -85.0..85.0 && longitude in -180.0..180.0
}

data class TraceroutePopupBreakdown(
    val outboundHops: List<ResolvedTraceHop>,
    val returnHops: List<ResolvedTraceHop>,
    val allMiniMapHops: List<ResolvedTraceHop>,
    val weakestSnrDb: Float?,
    val isCompleteRoundTrip: Boolean
)

internal fun tracerouteSnrSemanticColor(snrDb: Float?): Color = when {
    snrDb == null || !snrDb.isFinite() -> Color(0xFF00E5FF)
    snrDb > 2.0f -> Color(0xFF00E676)
    snrDb >= -8.0f -> Color(0xFFFFB300)
    else -> Color(0xFFFF3D5A)
}

internal fun resolveTraceroutePopupHops(
    record: TracerouteRecordEntity,
    decoded: DecodedTraceroute?,
    allNodes: List<MeshNode>,
    selfNode: MeshNode? = null
): TraceroutePopupBreakdown {
    fun findNode(nodeNum: Int): MeshNode? {
        val uNum = MeshtasticBleParser.unsignedNodeNum(nodeNum)
        val hex = MeshtasticBleParser.formatNodeId(uNum)
        return selfNode?.takeIf {
            (uNum > 0L && it.num == uNum) || it.id.equals(hex, ignoreCase = true)
        } ?: allNodes.firstOrNull {
            (uNum > 0L && it.num == uNum) || it.id.equals(hex, ignoreCase = true)
        }
    }

    fun buildChainHops(
        legs: List<TracerouteHopLeg>,
        startNodeNum: Int,
        endNodeNum: Int,
        isReturn: Boolean,
        overrideTargetLong: String = "",
        overrideTargetShort: String = ""
    ): List<ResolvedTraceHop> {
        val nodeNums: List<Int> = if (legs.isNotEmpty()) {
            buildList {
                add(legs.first().fromNodeNum)
                legs.forEach { add(it.toNodeNum) }
            }
        } else if (!isReturn && startNodeNum != 0 && endNodeNum != 0 && startNodeNum != endNodeNum) {
            listOf(startNodeNum, endNodeNum)
        } else {
            emptyList()
        }
        return nodeNums.mapIndexed { idx, num ->
            val matched = findNode(num)
            val uNum = MeshtasticBleParser.unsignedNodeNum(num)
            val hex = MeshtasticBleParser.formatNodeId(uNum)
            val isOrigin = if (!isReturn) idx == 0 else idx == nodeNums.lastIndex
            val isTarget = if (!isReturn) idx == nodeNums.lastIndex else idx == 0
            val defaultShort = matched?.displayShortName?.takeIf { it.isNotBlank() }
                ?: if (isTarget && overrideTargetShort.isNotBlank()) overrideTargetShort else hex.takeLast(4)
            val defaultLong = matched?.displayLongName?.takeIf { it.isNotBlank() }
                ?: if (isTarget && overrideTargetLong.isNotBlank()) overrideTargetLong else hex
            val arrivingSnr = if (idx > 0) legs.getOrNull(idx - 1)?.snrDb else null
            ResolvedTraceHop(
                nodeNum = num,
                shortName = defaultShort.take(4),
                longName = defaultLong,
                latitude = matched?.latitude?.takeIf { matched.hasValidGps },
                longitude = matched?.longitude?.takeIf { matched.hasValidGps },
                snrDb = arrivingSnr,
                isReturnLeg = isReturn,
                isOrigin = isOrigin,
                isTarget = isTarget,
                hopOrder = idx + 1
            )
        }
    }

    val forwardLegs = decoded?.forwardHops.orEmpty()
    val returnLegs = decoded?.returnHops.orEmpty()
    val outboundHops = buildChainHops(
        legs = forwardLegs,
        startNodeNum = record.requesterNodeNum,
        endNodeNum = record.responderNodeNum,
        isReturn = false,
        overrideTargetLong = record.targetNodeName,
        overrideTargetShort = record.targetShortName
    )
    val returnHops = if (record.hasReturnPath || returnLegs.isNotEmpty()) {
        buildChainHops(
            legs = returnLegs,
            startNodeNum = record.responderNodeNum,
            endNodeNum = record.requesterNodeNum,
            isReturn = true,
            overrideTargetLong = record.targetNodeName,
            overrideTargetShort = record.targetShortName
        )
    } else {
        emptyList()
    }

    val allSnrs = buildList {
        forwardLegs.mapNotNullTo(this) { it.snrDb?.takeIf { s -> s.isFinite() } }
        returnLegs.mapNotNullTo(this) { it.snrDb?.takeIf { s -> s.isFinite() } }
    }
    val isCompleteRoundTrip = record.isComplete && (record.hasReturnPath || returnLegs.isNotEmpty())
    return TraceroutePopupBreakdown(
        outboundHops = outboundHops,
        returnHops = returnHops,
        allMiniMapHops = outboundHops + returnHops,
        weakestSnrDb = allSnrs.minOrNull(),
        isCompleteRoundTrip = isCompleteRoundTrip
    )
}

private data class MiniMapStopMarker(
    val nodeNum: Int,
    val shortName: String,
    val lat: Double,
    val lon: Double,
    val stopNumber: Int,
    val isOrigin: Boolean,
    val isTarget: Boolean
)

private data class MiniMapLinkSegment(
    val fromLat: Double,
    val fromLon: Double,
    val toLat: Double,
    val toLon: Double,
    val fromNodeNum: Int,
    val toNodeNum: Int,
    val snrDb: Float?,
    val isReturnLeg: Boolean
)

@Composable
fun TracerouteMiniMapTile(
    hops: List<ResolvedTraceHop>,
    modifier: Modifier = Modifier,
    isCompleteRoundTrip: Boolean = true
) {
    val textMeasurer = rememberTextMeasurer()
    val fallbackLabel = stringResource(R.string.traceroute_minimap_gps_fallback)

    val uniqueGpsCount = remember(hops) {
        hops.filter { it.hasValidGps }.distinctBy { MeshtasticBleParser.unsignedNodeNum(it.nodeNum) }.size
    }
    val hasProjectedRoute = uniqueGpsCount >= 2

    val stops = remember(hops) {
        val seen = LinkedHashSet<Long>()
        val result = ArrayList<MiniMapStopMarker>()
        val ordered = hops.filter { !it.isReturnLeg } + hops.filter { it.isReturnLeg }
        ordered.forEach { hop ->
            if (!hop.hasValidGps) return@forEach
            val uNum = MeshtasticBleParser.unsignedNodeNum(hop.nodeNum)
            if (seen.add(uNum)) {
                result += MiniMapStopMarker(
                    nodeNum = hop.nodeNum,
                    shortName = hop.shortName.ifBlank {
                        MeshtasticBleParser.formatNodeId(uNum).takeLast(4)
                    }.take(4),
                    lat = hop.latitude!!,
                    lon = hop.longitude!!,
                    stopNumber = result.size + 1,
                    isOrigin = hop.isOrigin,
                    isTarget = hop.isTarget
                )
            }
        }
        result
    }

    val segments = remember(hops) {
        fun buildSegments(chain: List<ResolvedTraceHop>, isReturn: Boolean): List<MiniMapLinkSegment> {
            val out = ArrayList<MiniMapLinkSegment>()
            var lastValid: ResolvedTraceHop? = null
            var skippedIntermediate = false
            chain.forEach { hop ->
                if (!hop.hasValidGps) {
                    if (lastValid != null) skippedIntermediate = true
                    return@forEach
                }
                val lat = hop.latitude ?: return@forEach
                val lon = hop.longitude ?: return@forEach
                val prev = lastValid
                if (prev != null) {
                    val prevLat = prev.latitude
                    val prevLon = prev.longitude
                    if (prevLat != null && prevLon != null) {
                        val samePoint = abs(prevLat - lat) < 1e-6 &&
                            abs(prevLon - lon) < 1e-6
                        if (!samePoint) {
                            out += MiniMapLinkSegment(
                                fromLat = prevLat,
                                fromLon = prevLon,
                                toLat = lat,
                                toLon = lon,
                                fromNodeNum = prev.nodeNum,
                                toNodeNum = hop.nodeNum,
                                snrDb = if (!skippedIntermediate) hop.snrDb else null,
                                isReturnLeg = isReturn
                            )
                        }
                    }
                }
                lastValid = hop
                skippedIntermediate = false
            }
            return out
        }

        val outbound = hops.filter { !it.isReturnLeg }
        val ret = hops.filter { it.isReturnLeg }
        buildSegments(outbound, isReturn = false) + buildSegments(ret, isReturn = true)
    }

    val tileDescription = if (hasProjectedRoute) {
        "Traceroute mini map with ${stops.size} stops and ${segments.size} segments"
    } else {
        fallbackLabel
    }

    Surface(
        color = Color(0xFF0D141D),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, Color(0xFF263547)),
        modifier = modifier
            .fillMaxWidth()
            .height(168.dp)
            .semantics { contentDescription = tileDescription }
            .testTag("traceroute_mini_map_tile")
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF090E14))
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                if (w <= 4f || h <= 4f) return@Canvas

                // Subtle lat/lon tactical coordinate grid
                val gridColor = Color(0xFF16212E)
                val gridStroke = 1.dp.toPx()
                for (i in 1..4) {
                    val x = w * (i / 5f)
                    drawLine(gridColor, Offset(x, 0f), Offset(x, h), strokeWidth = gridStroke)
                }
                for (j in 1..3) {
                    val y = h * (j / 4f)
                    drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = gridStroke)
                }

                if (stops.isEmpty()) return@Canvas

                val minLat = stops.minOf { it.lat }
                val maxLat = stops.maxOf { it.lat }
                val minLon = stops.minOf { it.lon }
                val maxLon = stops.maxOf { it.lon }
                val midLat = (minLat + maxLat) * 0.5
                val cosMidLat = cos(Math.toRadians(midLat)).coerceAtLeast(0.25)

                val spanLat = max(maxLat - minLat, 0.004)
                val spanLonGeo = max((maxLon - minLon) * cosMidLat, 0.004)

                // Reserve 18% edge margin around all sides
                val usableW = w * 0.64f
                val usableH = h * 0.64f
                val pxPerUnit = minOf(usableW / spanLonGeo.toFloat(), usableH / spanLat.toFloat())
                val drawnW = spanLonGeo.toFloat() * pxPerUnit
                val drawnH = spanLat.toFloat() * pxPerUnit
                val originX = (w - drawnW) * 0.5f
                val originY = (h - drawnH) * 0.5f
                val centerLat = (minLat + maxLat) * 0.5
                val centerLon = (minLon + maxLon) * 0.5

                fun project(lat: Double, lon: Double): Offset {
                    val dx = ((lon - centerLon) * cosMidLat).toFloat() * pxPerUnit
                    val dy = ((centerLat - lat)).toFloat() * pxPerUnit
                    return Offset(
                        x = (originX + drawnW * 0.5f + dx).coerceIn(14.dp.toPx(), w - 14.dp.toPx()),
                        y = (originY + drawnH * 0.5f + dy).coerceIn(14.dp.toPx(), h - 14.dp.toPx())
                    )
                }

                // Draw scale bar (km / mi) at bottom-left when >= 2 GPS points exist
                if (hasProjectedRoute) {
                    val spanMeters = MeshGeoUtils.haversineKm(midLat, minLon, midLat, maxLon) * 1000.0
                    val metersPerPx = (spanMeters / max(drawnW, 1f)).coerceAtLeast(0.5)
                    val targetBarPx = 68.dp.toPx()
                    val desiredMeters = metersPerPx * targetBarPx
                    val candidates = doubleArrayOf(
                        50.0, 100.0, 250.0, 500.0, 1000.0, 2000.0,
                        5000.0, 10000.0, 20000.0, 50000.0, 100000.0, 200000.0
                    )
                    val chosenMeters = candidates.minByOrNull { abs(it - desiredMeters) } ?: 1000.0
                    val barPx = (chosenMeters / metersPerPx).toFloat().coerceIn(32.dp.toPx(), 108.dp.toPx())
                    val scaleLabel = if (chosenMeters >= 1000.0) {
                        val km = chosenMeters / 1000.0
                        val mi = km * 0.621371
                        String.format(Locale.US, "%.0f km • %.1f mi", km, mi)
                    } else {
                        val mi = (chosenMeters / 1000.0) * 0.621371
                        String.format(Locale.US, "%.0f m • %.2f mi", chosenMeters, mi)
                    }
                    val barY = h - 10.dp.toPx()
                    val barX = 10.dp.toPx()
                    val tickH = 4.dp.toPx()
                    val barColor = Color(0xFFD8E2EE)
                    drawLine(barColor, Offset(barX, barY), Offset(barX + barPx, barY), strokeWidth = 1.5.dp.toPx())
                    drawLine(barColor, Offset(barX, barY - tickH), Offset(barX, barY + 1.dp.toPx()), strokeWidth = 1.5.dp.toPx())
                    drawLine(barColor, Offset(barX + barPx, barY - tickH), Offset(barX + barPx, barY + 1.dp.toPx()), strokeWidth = 1.5.dp.toPx())

                    val scaleStyle = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        color = barColor
                    ).tnum()
                    val scaleLayout = textMeasurer.measure(scaleLabel, style = scaleStyle)
                    drawText(
                        textLayoutResult = scaleLayout,
                        topLeft = Offset(
                            x = barX,
                            y = (barY - scaleLayout.size.height - 3.dp.toPx()).coerceAtLeast(4.dp.toPx())
                        )
                    )
                }

                // Pair tracking to offset return dashed path cleanly from outbound solid line
                fun pairKey(a: Int, b: Int): Pair<Long, Long> {
                    val ua = MeshtasticBleParser.unsignedNodeNum(a)
                    val ub = MeshtasticBleParser.unsignedNodeNum(b)
                    return if (ua <= ub) ua to ub else ub to ua
                }

                val outboundSegments = segments.filter { !it.isReturnLeg }
                val returnSegments = segments.filter { it.isReturnLeg }
                val outboundPairs = outboundSegments.map { pairKey(it.fromNodeNum, it.toNodeNum) }.toSet()
                val returnPairs = returnSegments.map { pairKey(it.fromNodeNum, it.toNodeNum) }.toSet()

                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 5.dp.toPx()), 0f)

                fun drawDirectionalSegment(
                    seg: MiniMapLinkSegment,
                    overlapsOpposite: Boolean,
                    offsetSign: Float
                ) {
                    val p1 = project(seg.fromLat, seg.fromLon)
                    val p2 = project(seg.toLat, seg.toLon)
                    val dx = p2.x - p1.x
                    val dy = p2.y - p1.y
                    val len = hypot(dx, dy)
                    if (len < 4f) return

                    val offsetPx = if (overlapsOpposite) 5.dp.toPx() * offsetSign else 0f
                    val nx = -dy / len
                    val ny = dx / len
                    val start = Offset(p1.x + nx * offsetPx, p1.y + ny * offsetPx)
                    val end = Offset(p2.x + nx * offsetPx, p2.y + ny * offsetPx)
                    val linkColor = tracerouteSnrSemanticColor(seg.snrDb)

                    drawLine(
                        color = linkColor,
                        start = start,
                        end = end,
                        strokeWidth = if (seg.isReturnLeg) 2.5.dp.toPx() else 3.dp.toPx(),
                        cap = StrokeCap.Round,
                        pathEffect = if (seg.isReturnLeg) dashEffect else null
                    )

                    drawMiniMapArrow(
                        start = start,
                        end = end,
                        t = 0.64f,
                        sizePx = 7.dp.toPx(),
                        color = linkColor
                    )

                    val snrText = seg.snrDb?.let { String.format(Locale.US, "%+.1f dB", it) } ?: "? dB"
                    val pillCenter = Offset(
                        x = (start.x + end.x) * 0.5f + nx * (if (overlapsOpposite) 11.dp.toPx() * offsetSign else 0f),
                        y = (start.y + end.y) * 0.5f + ny * (if (overlapsOpposite) 11.dp.toPx() * offsetSign else -10.dp.toPx())
                    )
                    drawMiniMapPill(
                        textMeasurer = textMeasurer,
                        label = snrText,
                        center = pillCenter,
                        textColor = linkColor,
                        borderColor = linkColor.copy(alpha = 0.78f),
                        canvasWidth = w,
                        canvasHeight = h
                    )
                }

                outboundSegments.forEach { seg ->
                    val overlaps = pairKey(seg.fromNodeNum, seg.toNodeNum) in returnPairs
                    drawDirectionalSegment(seg, overlapsOpposite = overlaps, offsetSign = -1f)
                }
                returnSegments.forEach { seg ->
                    val overlaps = pairKey(seg.fromNodeNum, seg.toNodeNum) in outboundPairs
                    drawDirectionalSegment(seg, overlapsOpposite = overlaps, offsetSign = 1f)
                }

                // Draw numbered waypoint markers + 4-char short callsigns
                val nodeRadius = 11.dp.toPx()
                stops.forEach { stop ->
                    val center = project(stop.lat, stop.lon)
                    val accent = when {
                        stop.isOrigin -> Color(0xFF00E5FF)
                        stop.isTarget -> if (isCompleteRoundTrip) Color(0xFF00E676) else Color(0xFFFFB300)
                        else -> Color(0xFFD8E2EE)
                    }
                    val fillColor = when {
                        stop.isOrigin || stop.isTarget -> accent
                        else -> Color(0xFF151E29)
                    }
                    val numColor = when {
                        stop.isOrigin || stop.isTarget -> Color(0xFF070B10)
                        else -> Color(0xFFFFFFFF)
                    }

                    drawCircle(
                        color = Color(0xFF090E14),
                        radius = nodeRadius + 2.dp.toPx(),
                        center = center
                    )
                    drawCircle(
                        color = fillColor,
                        radius = nodeRadius,
                        center = center
                    )
                    drawCircle(
                        color = accent,
                        radius = nodeRadius,
                        center = center,
                        style = Stroke(width = 1.5.dp.toPx())
                    )

                    val numStyle = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = numColor
                    ).tnum()
                    val numLayout = textMeasurer.measure(stop.stopNumber.toString(), style = numStyle)
                    drawText(
                        textLayoutResult = numLayout,
                        topLeft = Offset(
                            x = center.x - numLayout.size.width * 0.5f,
                            y = center.y - numLayout.size.height * 0.5f
                        )
                    )

                    // 4-char short callsign pill placed cleanly above/below stop
                    val placeAbove = center.y > h * 0.36f
                    val callsignCenter = Offset(
                        x = center.x,
                        y = if (placeAbove) center.y - nodeRadius - 11.dp.toPx() else center.y + nodeRadius + 11.dp.toPx()
                    )
                    drawMiniMapPill(
                        textMeasurer = textMeasurer,
                        label = stop.shortName,
                        center = callsignCenter,
                        textColor = Color(0xFFFFFFFF),
                        borderColor = accent.copy(alpha = 0.85f),
                        canvasWidth = w,
                        canvasHeight = h
                    )
                }
            }

            if (!hasProjectedRoute) {
                Surface(
                    color = Color(0xEB151E29),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, Color(0xFF334458)),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 10.dp, vertical = 10.dp)
                        .testTag("traceroute_minimap_gps_fallback")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Verified,
                            contentDescription = null,
                            tint = Color(0xFFFFB300),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = fallbackLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFD8E2EE)
                        )
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawMiniMapArrow(
    start: Offset,
    end: Offset,
    t: Float,
    sizePx: Float,
    color: Color
) {
    val tipX = start.x + (end.x - start.x) * t
    val tipY = start.y + (end.y - start.y) * t
    val angle = atan2((end.y - start.y).toDouble(), (end.x - start.x).toDouble())
    val spread = 0.55
    val leftX = tipX - (sizePx * cos(angle - spread)).toFloat()
    val leftY = tipY - (sizePx * sin(angle - spread)).toFloat()
    val rightX = tipX - (sizePx * cos(angle + spread)).toFloat()
    val rightY = tipY - (sizePx * sin(angle + spread)).toFloat()

    val arrow = Path().apply {
        moveTo(tipX, tipY)
        lineTo(leftX, leftY)
        lineTo(rightX, rightY)
        close()
    }
    drawPath(path = arrow, color = color)
}

private fun DrawScope.drawMiniMapPill(
    textMeasurer: TextMeasurer,
    label: String,
    center: Offset,
    textColor: Color,
    borderColor: Color,
    canvasWidth: Float,
    canvasHeight: Float
) {
    val style = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        color = textColor
    ).tnum()
    val layout = textMeasurer.measure(label, style = style)
    val padH = 5.dp.toPx()
    val padV = 2.dp.toPx()
    val pillW = layout.size.width + padH * 2f
    val pillH = layout.size.height + padV * 2f
    val left = (center.x - pillW * 0.5f).coerceIn(4.dp.toPx(), (canvasWidth - pillW - 4.dp.toPx()).coerceAtLeast(4.dp.toPx()))
    val top = (center.y - pillH * 0.5f).coerceIn(4.dp.toPx(), (canvasHeight - pillH - 4.dp.toPx()).coerceAtLeast(4.dp.toPx()))
    val radius = CornerRadius(5.dp.toPx(), 5.dp.toPx())

    drawRoundRect(
        color = Color(0xEB090E14),
        topLeft = Offset(left, top),
        size = Size(pillW, pillH),
        cornerRadius = radius
    )
    drawRoundRect(
        color = borderColor,
        topLeft = Offset(left, top),
        size = Size(pillW, pillH),
        cornerRadius = radius,
        style = Stroke(width = 1.dp.toPx())
    )
    drawText(
        textLayoutResult = layout,
        topLeft = Offset(left + padH, top + padV)
    )
}
