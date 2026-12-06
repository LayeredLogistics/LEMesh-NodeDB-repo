package us.lemesh.nodedb.ui

import android.graphics.Bitmap
import android.os.Build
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
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.withTimeoutOrNull
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.DecodedTraceroute
import us.lemesh.nodedb.data.MeshGeoUtils
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.MeshtasticBleParser
import us.lemesh.nodedb.data.TracerouteHopLeg
import us.lemesh.nodedb.data.TracerouteRecordEntity
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.HorizonTheme
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.tnum
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

private const val MINI_MAP_TILE_TIMEOUT_MS = 4_000L
private const val MINI_MAP_PADDING_FRACTION = 0.22f
private const val MINI_MAP_MIN_SPAN_DEG = 0.015

enum class TracerouteLinkGrade(
    val label: String,
    val color: Color
) {
    STRONG("STRONG", Color(0xFF00E676)),
    SOLID("SOLID", Color(0xFF00E5FF)),
    MARGINAL("MARGINAL", Color(0xFFFFB300));

    @Composable
    fun themeColor(): Color = when (this) {
        STRONG -> HorizonColors.snrStrong
        SOLID -> HorizonColors.accent
        MARGINAL -> HorizonColors.snrMarginal
    }
}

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
        get() = MeshGeoUtils.isValidGps(latitude, longitude)
}

data class TraceroutePopupBreakdown(
    val outboundHops: List<ResolvedTraceHop>,
    val returnHops: List<ResolvedTraceHop>,
    val allMiniMapHops: List<ResolvedTraceHop>,
    val weakestSnrDb: Float?,
    val isCompleteRoundTrip: Boolean,
    val validGpsHops: List<ResolvedTraceHop> = emptyList(),
    val unlocatedRelayIds: List<String> = emptyList(),
    val totalDistanceKm: Double? = null,
    val totalDistanceMiles: Double? = null,
    val outboundWeakestSnrDb: Float? = null,
    val returnWeakestSnrDb: Float? = null,
    val linkGrade: TracerouteLinkGrade = computeTracerouteLinkGrade(isCompleteRoundTrip, weakestSnrDb),
    val isAsymmetric: Boolean = outboundWeakestSnrDb != null &&
        returnWeakestSnrDb != null &&
        abs(outboundWeakestSnrDb - returnWeakestSnrDb) >= 4.0f
)

internal fun computeTracerouteLinkGrade(
    isCompleteRoundTrip: Boolean,
    weakestSnrDb: Float?
): TracerouteLinkGrade {
    if (!isCompleteRoundTrip) return TracerouteLinkGrade.MARGINAL
    val snr = weakestSnrDb ?: return TracerouteLinkGrade.SOLID
    return when {
        snr > 2.0f -> TracerouteLinkGrade.STRONG
        snr >= -5.0f -> TracerouteLinkGrade.SOLID
        else -> TracerouteLinkGrade.MARGINAL
    }
}

internal fun tracerouteSnrSemanticColor(
    snrDb: Float?,
    neutralColor: Color = Color(0xFF00E5FF),
    strongColor: Color = Color(0xFF00E676),
    marginalColor: Color = Color(0xFFFFB300),
    weakColor: Color = Color(0xFFFF3D5A)
): Color = when {
    snrDb == null || !snrDb.isFinite() -> neutralColor
    snrDb > 2.0f -> strongColor
    snrDb >= -8.0f -> marginalColor
    else -> weakColor
}

@Composable
internal fun rememberTracerouteSnrThemeColor(snrDb: Float?): Color = tracerouteSnrSemanticColor(
    snrDb = snrDb,
    neutralColor = HorizonColors.accent,
    strongColor = HorizonColors.snrStrong,
    marginalColor = HorizonColors.snrMarginal,
    weakColor = HorizonColors.snrWeak
)

internal fun resolveTraceroutePopupHops(
    record: TracerouteRecordEntity,
    decoded: DecodedTraceroute?,
    allNodes: List<MeshNode>,
    selfNode: MeshNode? = null,
    fallbackOriginGps: Pair<Double, Double>? = null,
    connectedRadioNodeNum: Long? = null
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

    val requesterUnsigned = MeshtasticBleParser.unsignedNodeNum(record.requesterNodeNum)
    val localOriginUnsigned = selfNode?.num?.takeIf { it > 0L }
        ?: connectedRadioNodeNum?.takeIf { it > 0L }
    val validPhoneGps = fallbackOriginGps?.takeIf {
        MeshGeoUtils.isValidGps(it.first, it.second)
    }

    fun isLocalOrigin(nodeNum: Int, isOriginRole: Boolean): Boolean {
        if (nodeNum == 0) return true
        val uNum = MeshtasticBleParser.unsignedNodeNum(nodeNum)
        if (localOriginUnsigned != null) return uNum == localOriginUnsigned
        return isOriginRole && requesterUnsigned > 0L && uNum == requesterUnsigned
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

            val matchedValidLat = matched?.latitude?.takeIf { matched.hasValidGps }
            val matchedValidLon = matched?.longitude?.takeIf { matched.hasValidGps }
            val resolvedLat = matchedValidLat
                ?: if (isLocalOrigin(num, isOrigin)) validPhoneGps?.first else null
            val resolvedLon = matchedValidLon
                ?: if (isLocalOrigin(num, isOrigin)) validPhoneGps?.second else null

            ResolvedTraceHop(
                nodeNum = num,
                shortName = defaultShort.take(4),
                longName = defaultLong,
                latitude = resolvedLat,
                longitude = resolvedLon,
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

    val combinedHops = outboundHops + returnHops
    val validGpsHops = combinedHops.filter { it.hasValidGps }

    // Intermediate relays missing valid GPS (in order, deduplicated)
    val unlocatedRelayIds = LinkedHashSet<String>()
    fun collectUnlocatedRelays(chain: List<ResolvedTraceHop>) {
        if (chain.size <= 2) return
        for (i in 1 until chain.lastIndex) {
            val relay = chain[i]
            if (!relay.hasValidGps && relay.nodeNum != 0) {
                unlocatedRelayIds.add(tracerouteNodeHex(relay.nodeNum))
            }
        }
    }
    collectUnlocatedRelays(outboundHops)
    collectUnlocatedRelays(returnHops)

    // Geodesic Haversine route distance across valid GPS hops
    fun chainDistanceKm(chain: List<ResolvedTraceHop>): Double? {
        val valid = chain.filter { it.hasValidGps }
        if (valid.size < 2) return null
        var sumKm = 0.0
        for (i in 1 until valid.size) {
            val prev = valid[i - 1]
            val curr = valid[i]
            sumKm += MeshGeoUtils.haversineKm(
                prev.latitude!!,
                prev.longitude!!,
                curr.latitude!!,
                curr.longitude!!
            )
        }
        return if (sumKm > 0.0) sumKm else null
    }

    val totalDistanceKm = chainDistanceKm(outboundHops) ?: chainDistanceKm(returnHops)
    val totalDistanceMiles = totalDistanceKm?.let { MeshGeoUtils.kmToMiles(it) }

    val outboundSnrs = forwardLegs.mapNotNull { it.snrDb?.takeIf { s -> s.isFinite() } }
    val returnSnrs = returnLegs.mapNotNull { it.snrDb?.takeIf { s -> s.isFinite() } }
    val outboundWeakest = outboundSnrs.minOrNull()
    val returnWeakest = returnSnrs.minOrNull()
    val weakestSnrDb = (outboundSnrs + returnSnrs).minOrNull()
    val isCompleteRoundTrip = record.isComplete && (record.hasReturnPath || returnLegs.isNotEmpty())
    val linkGrade = computeTracerouteLinkGrade(isCompleteRoundTrip, weakestSnrDb)
    val isAsymmetric = outboundWeakest != null &&
        returnWeakest != null &&
        abs(outboundWeakest - returnWeakest) >= 4.0f

    return TraceroutePopupBreakdown(
        outboundHops = outboundHops,
        returnHops = returnHops,
        allMiniMapHops = combinedHops,
        weakestSnrDb = weakestSnrDb,
        isCompleteRoundTrip = isCompleteRoundTrip,
        validGpsHops = validGpsHops,
        unlocatedRelayIds = unlocatedRelayIds.toList(),
        totalDistanceKm = totalDistanceKm,
        totalDistanceMiles = totalDistanceMiles,
        outboundWeakestSnrDb = outboundWeakest,
        returnWeakestSnrDb = returnWeakest,
        linkGrade = linkGrade,
        isAsymmetric = isAsymmetric
    )
}

internal fun formatUnlocatedRelayPillText(unlocatedRelayIds: List<String>): String {
    if (unlocatedRelayIds.isEmpty()) return ""
    return if (unlocatedRelayIds.size == 1) {
        "via ${unlocatedRelayIds.first()} (No GPS)"
    } else {
        "via ${unlocatedRelayIds.first()} +${unlocatedRelayIds.size - 1} (No GPS)"
    }
}

@Composable
fun TracerouteMiniMapTile(
    hops: List<ResolvedTraceHop>,
    modifier: Modifier = Modifier,
    isCompleteRoundTrip: Boolean = true,
    mapStyle: MapBaseStyle = MapBaseStyle.DARK_TACTICAL,
    unlocatedRelayIds: List<String> = emptyList(),
    enableLiveBasemapTiles: Boolean = true
) {
    val textMeasurer = rememberTextMeasurer()
    val fallbackLabel = stringResource(R.string.traceroute_minimap_gps_fallback)
    var tileSize by remember { mutableStateOf(IntSize.Zero) }
    var basemapBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val stops = remember(hops) {
        TracerouteCardPngExporter.extractMapStops(hops)
    }
    val segments = remember(hops) {
        TracerouteCardPngExporter.extractMapSegments(hops)
    }
    val hasProjectedRoute = stops.size >= 2

    val viewport = remember(stops, tileSize) {
        if (hasProjectedRoute && tileSize.width > 8 && tileSize.height > 8) {
            TracerouteCardPngExporter.computeFittedViewport(
                stops = stops,
                widthPx = tileSize.width,
                heightPx = tileSize.height,
                paddingFraction = MINI_MAP_PADDING_FRACTION,
                minSpanDeg = MINI_MAP_MIN_SPAN_DEG
            )
        } else {
            null
        }
    }

    val isRobolectricEnv = remember {
        Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
    }
    val shouldFetchLiveTiles = enableLiveBasemapTiles &&
        (!isRobolectricEnv || TracerouteCardPngExporter.hasCustomTileFetcher)

    LaunchedEffect(viewport, mapStyle, shouldFetchLiveTiles) {
        val prev = basemapBitmap
        if (!shouldFetchLiveTiles || viewport == null) {
            basemapBitmap = null
            if (prev != null && !prev.isRecycled) prev.recycle()
            return@LaunchedEffect
        }
        val result = withTimeoutOrNull(MINI_MAP_TILE_TIMEOUT_MS) {
            TracerouteCardPngExporter.fetchBasemapSnapshot(
                viewport = viewport,
                mapStyle = mapStyle
            )
        }
        val next = result?.takeIf { it.usedLiveTiles }?.bitmap
        basemapBitmap = next
        if (prev != null && prev !== next && !prev.isRecycled) {
            prev.recycle()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            basemapBitmap?.let { bmp ->
                if (!bmp.isRecycled) bmp.recycle()
            }
            basemapBitmap = null
        }
    }

    val tileDescription = if (hasProjectedRoute) {
        "Traceroute mini map with ${stops.size} stops and ${segments.size} segments"
    } else {
        fallbackLabel
    }

    val isDark = HorizonColors.isDark
    val tileSurfaceColor = HorizonColors.surfaceWell
    val tileBgColor = if (isDark) HorizonColors.backdrop else HorizonColors.surfaceWell
    val tileBorderColor = HorizonColors.borderWell
    val tileGridColor = if (isDark) HorizonColors.borderWell.copy(alpha = 0.55f) else HorizonColors.borderCard
    val tileGlazeColor = if (isDark) Color(0x38070B10) else Color(0x14FFFFFF)
    val scaleTextColor = HorizonColors.textMain
    val scaleBgColor = HorizonColors.hudScrim
    val haloColor = if (isDark) Color(0xCC070B10) else Color(0xCCFFFFFF)
    val accentThemeColor = HorizonColors.accent
    val onAccentColor = HorizonColors.onAccent
    val snrStrongColor = HorizonColors.snrStrong
    val snrMarginalColor = HorizonColors.snrMarginal
    val snrWeakColor = HorizonColors.snrWeak
    val textPrimaryColor = HorizonColors.textMain
    val textSecondaryColor = HorizonColors.textSub
    val cardFillColor = HorizonColors.surfaceCard
    val pillFillColor = HorizonColors.hudScrim

    Surface(
        color = tileSurfaceColor,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, tileBorderColor),
        modifier = modifier
            .fillMaxWidth()
            .height(188.dp)
            .semantics { contentDescription = tileDescription }
            .testTag("traceroute_mini_map_tile")
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(12.dp))
                .background(tileBgColor)
                .onSizeChanged { tileSize = it }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                if (w <= 4f || h <= 4f) return@Canvas

                val liveBmp = basemapBitmap
                if (liveBmp != null && !liveBmp.isRecycled) {
                    drawImage(
                        image = liveBmp.asImageBitmap(),
                        dstOffset = IntOffset.Zero,
                        dstSize = IntSize(w.roundToInt(), h.roundToInt())
                    )
                    drawRect(color = tileGlazeColor)
                } else {
                    val gridStroke = 1.dp.toPx()
                    for (i in 1..4) {
                        val x = w * (i / 5f)
                        drawLine(tileGridColor, Offset(x, 0f), Offset(x, h), strokeWidth = gridStroke)
                    }
                    for (j in 1..3) {
                        val y = h * (j / 4f)
                        drawLine(tileGridColor, Offset(0f, y), Offset(w, y), strokeWidth = gridStroke)
                    }
                }

                if (stops.isEmpty()) return@Canvas

                val activeViewport = viewport ?: TracerouteCardPngExporter.computeFittedViewport(
                    stops = stops,
                    widthPx = w.roundToInt().coerceAtLeast(16),
                    heightPx = h.roundToInt().coerceAtLeast(16),
                    paddingFraction = MINI_MAP_PADDING_FRACTION,
                    minSpanDeg = MINI_MAP_MIN_SPAN_DEG
                )

                fun project(lat: Double, lon: Double): Offset {
                    val (px, py) = activeViewport.pixelForLatLng(lat, lon)
                    return Offset(
                        x = px.coerceIn(14.dp.toPx(), w - 14.dp.toPx()),
                        y = py.coerceIn(14.dp.toPx(), h - 14.dp.toPx())
                    )
                }

                // Draw scale bar (km • mi) when >= 2 GPS points exist.
                if (hasProjectedRoute) {
                    val midLat = stops.map { it.lat }.average()
                    val metersPerPx = ((156_543.03392 * cos(Math.toRadians(midLat))) /
                        2.0.pow(activeViewport.zoom.toDouble())).coerceAtLeast(0.5)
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
                    val scaleStyle = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        color = scaleTextColor
                    ).tnum()
                    val scaleLayout = textMeasurer.measure(scaleLabel, style = scaleStyle)
                    val blockW = maxOf(barPx, scaleLayout.size.width.toFloat())
                    val barY = h - 10.dp.toPx()
                    val barX = if (unlocatedRelayIds.isNotEmpty()) {
                        (w - blockW - 10.dp.toPx()).coerceAtLeast(10.dp.toPx())
                    } else {
                        10.dp.toPx()
                    }
                    val tickH = 4.dp.toPx()
                    val pillTop = (barY - scaleLayout.size.height - 6.dp.toPx()).coerceAtLeast(4.dp.toPx())
                    drawRoundRect(
                        color = scaleBgColor,
                        topLeft = Offset(barX - 4.dp.toPx(), pillTop),
                        size = Size(blockW + 8.dp.toPx(), barY - pillTop + 4.dp.toPx()),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                    drawLine(scaleTextColor, Offset(barX, barY), Offset(barX + barPx, barY), strokeWidth = 1.5.dp.toPx())
                    drawLine(scaleTextColor, Offset(barX, barY - tickH), Offset(barX, barY + 1.dp.toPx()), strokeWidth = 1.5.dp.toPx())
                    drawLine(scaleTextColor, Offset(barX + barPx, barY - tickH), Offset(barX + barPx, barY + 1.dp.toPx()), strokeWidth = 1.5.dp.toPx())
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

                val returnDashEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 5.dp.toPx()), 0f)
                val bridgedDashEffect = PathEffect.dashPathEffect(floatArrayOf(11.dp.toPx(), 6.dp.toPx()), 0f)

                fun drawDirectionalSegment(
                    seg: TracerouteCardPngExporter.ExportMapSegment,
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
                    val linkColor = if (seg.isBridged && seg.snrDb == null) {
                        snrMarginalColor
                    } else {
                        tracerouteSnrSemanticColor(
                            snrDb = seg.snrDb,
                            neutralColor = accentThemeColor,
                            strongColor = snrStrongColor,
                            marginalColor = snrMarginalColor,
                            weakColor = snrWeakColor
                        )
                    }

                    // Contrast halo underneath line
                    drawLine(
                        color = haloColor,
                        start = start,
                        end = end,
                        strokeWidth = if (seg.isReturnLeg) 4.5.dp.toPx() else 5.dp.toPx(),
                        cap = StrokeCap.Round
                    )

                    val activeDash = when {
                        seg.isBridged -> bridgedDashEffect
                        seg.isReturnLeg -> returnDashEffect
                        else -> null
                    }
                    drawLine(
                        color = linkColor,
                        start = start,
                        end = end,
                        strokeWidth = if (seg.isReturnLeg) 2.5.dp.toPx() else 3.dp.toPx(),
                        cap = StrokeCap.Round,
                        pathEffect = activeDash
                    )

                    drawMiniMapArrow(
                        start = start,
                        end = end,
                        t = 0.64f,
                        sizePx = 7.dp.toPx(),
                        color = linkColor
                    )

                    val snrText = when {
                        seg.isBridged && seg.snrDb == null -> "BRIDGE"
                        seg.snrDb != null -> String.format(Locale.US, "%+.1f dB", seg.snrDb)
                        else -> "? dB"
                    }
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
                        fillColor = pillFillColor,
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
                        stop.isOrigin -> accentThemeColor
                        stop.isTarget -> if (isCompleteRoundTrip) snrStrongColor else snrMarginalColor
                        else -> textSecondaryColor
                    }
                    val fillColor = when {
                        stop.isOrigin || stop.isTarget -> accent
                        else -> cardFillColor
                    }
                    val numColor = when {
                        stop.isOrigin || stop.isTarget -> onAccentColor
                        else -> textPrimaryColor
                    }

                    drawCircle(
                        color = tileBgColor,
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
                        textColor = textPrimaryColor,
                        borderColor = accent.copy(alpha = 0.85f),
                        fillColor = pillFillColor,
                        canvasWidth = w,
                        canvasHeight = h
                    )
                }
            }

            // Unlocated relay warning pill at bottom-left when intermediate relays lack valid GPS
            if (unlocatedRelayIds.isNotEmpty() && hasProjectedRoute) {
                Surface(
                    color = pillFillColor,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, snrMarginalColor),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 8.dp, bottom = 8.dp)
                        .testTag("traceroute_minimap_unlocated_relay_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = snrMarginalColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = formatUnlocatedRelayPillText(unlocatedRelayIds),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = snrMarginalColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (!hasProjectedRoute) {
                Surface(
                    color = pillFillColor,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, HorizonColors.borderCard),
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
                            tint = snrMarginalColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = fallbackLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = textSecondaryColor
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
    fillColor: Color,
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
        color = fillColor,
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
