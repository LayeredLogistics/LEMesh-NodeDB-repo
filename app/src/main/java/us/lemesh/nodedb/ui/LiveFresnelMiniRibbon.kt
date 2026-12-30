package us.lemesh.nodedb.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.LiveFresnelLinkTier
import us.lemesh.nodedb.data.LiveFresnelRibbonData
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.HorizonDimens
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.formatMetricAnnotatedString
import us.lemesh.nodedb.ui.theme.tnum
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

private const val METERS_TO_FEET = 3.28084

data class RibbonMarginBadge(
    val text: String,
    val isPass: Boolean,
    val isMarginal: Boolean,
    val isBlocked: Boolean
)

fun formatRibbonMarginBadge(data: LiveFresnelRibbonData): RibbonMarginBadge {
    val margin = data.linkMarginDb
    return when {
        margin < 0.0 -> RibbonMarginBadge(
            text = String.format(Locale.US, "%+.1f dB BLOCK", margin),
            isPass = false,
            isMarginal = false,
            isBlocked = true
        )
        margin < 5.0 || data.tier != LiveFresnelLinkTier.CLEAR -> RibbonMarginBadge(
            text = String.format(Locale.US, "%+.1f dB MARG", margin),
            isPass = false,
            isMarginal = true,
            isBlocked = false
        )
        else -> RibbonMarginBadge(
            text = String.format(Locale.US, "%+.1f dB PASS", margin),
            isPass = true,
            isMarginal = false,
            isBlocked = false
        )
    }
}

fun formatRibbonClearanceReadout(data: LiveFresnelRibbonData): String {
    return if (data.worstClearanceM < 0.0) {
        val lossFeet = (data.worstClearanceM * METERS_TO_FEET).roundToInt()
        String.format(Locale.US, "%d ft @ %.1f km", lossFeet, data.bottleneckDistanceKm)
    } else {
        val pct = data.minFresnel60ClearancePct.roundToInt().coerceAtLeast(0)
        String.format(Locale.US, "%d%% F1 CLR", pct)
    }
}

fun formatRibbonDistanceLabel(distanceKm: Double): String =
    String.format(Locale.US, "%.1f km", distanceKm)

private class LiveFresnelCanvasGeometryCache {
    var cachedSize: Size = Size.Zero
    var cachedTopPadPx: Float = -1f
    var cachedBottomPadPx: Float = -1f
    val terrainFillPath = Path()
    val terrainRidgePath = Path()
    val fresnelLowerPath = Path()
    var rayStart = Offset.Zero
    var rayEnd = Offset.Zero
    var txGround = Offset.Zero
    var rxGround = Offset.Zero
    var bottleneckCenter = Offset.Zero

    fun ensureBuilt(
        data: LiveFresnelRibbonData,
        size: Size,
        topPadPx: Float,
        bottomPadPx: Float
    ) {
        if (cachedSize == size &&
            cachedTopPadPx == topPadPx &&
            cachedBottomPadPx == bottomPadPx &&
            data.samples.size >= 2
        ) {
            return
        }
        cachedSize = size
        cachedTopPadPx = topPadPx
        cachedBottomPadPx = bottomPadPx

        terrainFillPath.reset()
        terrainRidgePath.reset()
        fresnelLowerPath.reset()

        val samples = data.samples
        if (samples.size < 2 || size.width <= 1f || size.height <= 1f) return

        val plotTop = topPadPx
        val plotBottom = (size.height - bottomPadPx).coerceAtLeast(plotTop + 4f)
        val plotHeight = (plotBottom - plotTop).coerceAtLeast(4f)

        val minElev = data.minTerrainElevationM
        val maxElev = max(data.maxTerrainElevationM, data.maxEnvelopeElevationM)
        val spanElev = (maxElev - minElev).coerceAtLeast(6.0)

        fun yFor(elevM: Double): Float {
            val norm = ((elevM - minElev) / spanElev).toFloat().coerceIn(0f, 1.05f)
            return plotBottom - norm * plotHeight
        }

        val lastIdx = samples.lastIndex
        for (i in samples.indices) {
            val pt = samples[i]
            val x = (i.toFloat() / lastIdx.toFloat()) * size.width
            val yTerrain = yFor(pt.effectiveTerrainM)
            val yF60Low = yFor(pt.fresnel60LowerM)

            if (i == 0) {
                terrainRidgePath.moveTo(x, yTerrain)
                terrainFillPath.moveTo(x, plotBottom)
                terrainFillPath.lineTo(x, yTerrain)
                fresnelLowerPath.moveTo(x, yF60Low)
            } else {
                terrainRidgePath.lineTo(x, yTerrain)
                terrainFillPath.lineTo(x, yTerrain)
                fresnelLowerPath.lineTo(x, yF60Low)
            }
            if (i == lastIdx) {
                terrainFillPath.lineTo(x, plotBottom)
                terrainFillPath.close()
            }
        }

        val first = samples.first()
        val last = samples.last()
        rayStart = Offset(0f, yFor(first.losRayElevationM))
        rayEnd = Offset(size.width, yFor(last.losRayElevationM))
        txGround = Offset(0f, yFor(first.effectiveTerrainM))
        rxGround = Offset(size.width, yFor(last.effectiveTerrainM))

        val bIdx = data.bottleneckIndex.coerceIn(0, lastIdx)
        val bSample = samples[bIdx]
        val bx = (bIdx.toFloat() / lastIdx.toFloat()) * size.width
        val by = yFor(bSample.effectiveTerrainM)
        bottleneckCenter = Offset(bx, by)
    }
}

@Composable
fun LiveFresnelMiniRibbon(
    ribbonData: LiveFresnelRibbonData?,
    onOpenFullProfile: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isExpanded by rememberSaveable { mutableStateOf(false) }
    val animatedHeight by animateDpAsState(
        targetValue = if (isExpanded) 196.dp else 84.dp,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "liveFresnelRibbonHeight"
    )

    AnimatedVisibility(
        visible = ribbonData != null,
        enter = slideInVertically(
            initialOffsetY = { it },
            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
        ) + fadeIn(animationSpec = tween(durationMillis = 180)),
        exit = slideOutVertically(
            targetOffsetY = { it },
            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
        ) + fadeOut(animationSpec = tween(durationMillis = 150)),
        modifier = modifier
    ) {
        val palette = LocalTacticalPalette.current
        val data = ribbonData ?: return@AnimatedVisibility
        val marginBadge = remember(data) { formatRibbonMarginBadge(data) }
        val clearanceReadout = remember(data) { formatRibbonClearanceReadout(data) }
        val distanceText = remember(data.totalDistanceKm) { formatRibbonDistanceLabel(data.totalDistanceKm) }
        val pathCache = remember(data) { LiveFresnelCanvasGeometryCache() }

        val tierColor = when (data.tier) {
            LiveFresnelLinkTier.CLEAR -> HorizonColors.snrStrong
            LiveFresnelLinkTier.GRAZING -> HorizonColors.snrMarginal
            LiveFresnelLinkTier.BLOCKED -> HorizonColors.snrWeak
        }
        val marginColor = when {
            marginBadge.isBlocked -> HorizonColors.snrWeak
            marginBadge.isMarginal -> HorizonColors.snrMarginal
            else -> HorizonColors.snrStrong
        }
        val ribbonUpdateKey = remember(data) {
            listOf(
                data.linkMarginDb,
                data.worstClearanceM,
                data.totalDistanceKm,
                data.activeFollowLabel,
                data.tier
            )
        }
        val ribbonFlash = rememberLiveUpdateFlashState(
            updateKey = ribbonUpdateKey,
            identityKey = "live_fresnel_mini_ribbon",
            accentColor = marginColor,
            peakScale = 1.015f
        )
        val flashProgress = ribbonFlash.progress.coerceIn(0f, 1f)
        val toggleCd = stringResource(
            if (isExpanded) R.string.live_fresnel_collapse_cd else R.string.live_fresnel_expand_cd
        )

        Surface(
            color = palette.level3FloatingHud,
            shape = us.lemesh.nodedb.ui.theme.HorizonShapes.CardShape,
            border = BorderStroke(
                width = ribbonFlash.borderWidth(
                    baseWidth = palette.hudBorderWidth.coerceAtLeast(1.5.dp),
                    peakWidth = 3.0.dp
                ),
                color = ribbonFlash.borderColor(palette.hudBorder)
            ),
            tonalElevation = 6.dp,
            shadowElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(animatedHeight)
                .graphicsLayer {
                    scaleX = ribbonFlash.scale
                    scaleY = ribbonFlash.scale
                }
                .drawBehind {
                    if (flashProgress > 0.005f) {
                        val rPx = 10.dp.toPx()
                        val padPx = 3.dp.toPx()
                        drawRoundRect(
                            color = marginColor.copy(alpha = 0.28f * flashProgress),
                            topLeft = Offset(-padPx, -padPx),
                            size = Size(size.width + padPx * 2f, size.height + padPx * 2f),
                            cornerRadius = CornerRadius(rPx + padPx, rPx + padPx),
                            style = Stroke(width = 4.dp.toPx())
                        )
                    }
                }
                .semantics {
                    contentDescription = toggleCd
                    liveFlashProgress = flashProgress
                }
                .clickable { isExpanded = !isExpanded }
                .testTag("live_fresnel_mini_ribbon")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        if (flashProgress > 0.005f) {
                            drawRect(color = marginColor.copy(alpha = 0.14f * flashProgress))
                        }
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top compact strip: 62% spark-profile + 38% tabular link readout
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(74.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(0.62f)
                            .fillMaxHeight()
                            .testTag("live_fresnel_spark_canvas")
                    ) {
                        val terrainFill = HorizonColors.terrainFill
                        val ridgeStroke = HorizonColors.textDim
                        val rayColor = HorizonColors.rayLight
                        val txColor = HorizonColors.snrMarginal
                        val rxColor = HorizonColors.accent

                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val padPx = 4.dp.toPx()
                            pathCache.ensureBuilt(
                                data = data,
                                size = size,
                                topPadPx = padPx,
                                bottomPadPx = padPx
                            )
                            drawPath(
                                path = pathCache.terrainFillPath,
                                color = terrainFill
                            )
                            drawPath(
                                path = pathCache.terrainRidgePath,
                                color = ridgeStroke,
                                style = Stroke(
                                    width = 1.5.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                            drawPath(
                                path = pathCache.fresnelLowerPath,
                                color = tierColor,
                                style = Stroke(
                                    width = 1.4.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round,
                                    pathEffect = if (data.tier == LiveFresnelLinkTier.BLOCKED) {
                                        PathEffect.dashPathEffect(floatArrayOf(6f, 4f))
                                    } else null
                                )
                            )
                            drawLine(
                                color = rayColor,
                                start = pathCache.rayStart,
                                end = pathCache.rayEnd,
                                strokeWidth = 1.dp.toPx()
                            )
                            // TX (Amber) & RX (Cyan) vertical mast ticks
                            drawLine(
                                color = txColor,
                                start = pathCache.txGround,
                                end = pathCache.rayStart,
                                strokeWidth = 2.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                            drawLine(
                                color = rxColor,
                                start = pathCache.rxGround,
                                end = pathCache.rayEnd,
                                strokeWidth = 2.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                            // Glowing 3dp bottleneck dot
                            val dotRadius = 3.dp.toPx()
                            drawCircle(
                                color = tierColor.copy(alpha = 0.32f),
                                radius = dotRadius * 1.9f,
                                center = pathCache.bottleneckCenter
                            )
                            drawCircle(
                                color = tierColor,
                                radius = dotRadius,
                                center = pathCache.bottleneckCenter
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(0.38f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.End
                    ) {
                        val unitColor = palette.textUnitSuffix
                        Text(
                            text = formatMetricAnnotatedString(marginBadge.text, unitColor = unitColor),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            lineHeight = 13.sp,
                            fontWeight = if (ribbonFlash.isFlashing) FontWeight.Black else FontWeight.Bold,
                            style = MaterialTheme.typography.labelSmall.tnum(),
                            color = lerp(marginColor, palette.textPrimary, 0.45f * flashProgress),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("live_fresnel_margin_badge")
                        )
                        Text(
                            text = formatMetricAnnotatedString(clearanceReadout, unitColor = unitColor),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            lineHeight = 13.sp,
                            fontWeight = if (ribbonFlash.isFlashing) FontWeight.Black else FontWeight.SemiBold,
                            style = MaterialTheme.typography.labelSmall.tnum(),
                            color = lerp(tierColor, palette.textPrimary, 0.35f * flashProgress),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("live_fresnel_clearance_text")
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "$distanceText • ${data.activeFollowLabel}",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                lineHeight = 13.sp,
                                style = MaterialTheme.typography.labelSmall.tnum(),
                                color = HorizonColors.accent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("live_fresnel_distance_tag")
                            )
                            Icon(
                                imageVector = if (isExpanded) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess,
                                contentDescription = null,
                                tint = palette.textSecondary,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }

                // Expanded inspection strip
                if (isExpanded) {
                    HorizontalDivider(
                        thickness = palette.hudBorderWidth,
                        color = palette.hudBorder
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 64.dp)
                            .testTag("live_fresnel_expanded_details"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            // Distance axis ticks under spark
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "0 km",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    color = palette.textSecondary,
                                    style = MaterialTheme.typography.labelSmall.tnum()
                                )
                                Text(
                                    text = String.format(Locale.US, "%.1f km", data.totalDistanceKm * 0.5),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    color = palette.textSecondary,
                                    style = MaterialTheme.typography.labelSmall.tnum()
                                )
                                Text(
                                    text = formatRibbonDistanceLabel(data.totalDistanceKm),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    color = palette.textSecondary,
                                    style = MaterialTheme.typography.labelSmall.tnum()
                                )
                            }
                            Text(
                                text = formatMetricAnnotatedString(
                                    String.format(
                                        Locale.US,
                                        "TX %dm • RX %dm ASL",
                                        data.txGroundElevationM.roundToInt(),
                                        data.rxGroundElevationM.roundToInt()
                                    ),
                                    unitColor = palette.textUnitSuffix
                                ),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                color = palette.textSecondary,
                                style = MaterialTheme.typography.labelSmall.tnum(),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = formatMetricAnnotatedString(
                                    String.format(
                                        Locale.US,
                                        "Peak %dm ASL • Loss %.1f dB",
                                        data.peakObstacleElevationM.roundToInt(),
                                        data.diffractionLossDb
                                    ),
                                    unitColor = palette.textUnitSuffix
                                ),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                color = if (data.diffractionLossDb > 0.1) tierColor else palette.textPrimary,
                                style = MaterialTheme.typography.labelSmall.tnum(),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = onOpenFullProfile,
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            border = BorderStroke(1.dp, HorizonColors.accent.copy(alpha = 0.7f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = HorizonColors.accent.copy(alpha = 0.14f),
                                contentColor = HorizonColors.accent
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("live_fresnel_full_profile_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Timeline,
                                contentDescription = null,
                                tint = HorizonColors.accent,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.size(4.dp))
                            Text(
                                text = stringResource(R.string.live_fresnel_full_profile),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = HorizonColors.accent,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
