package us.lemesh.nodedb.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import us.lemesh.nodedb.ui.theme.FlashIntensity
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.HorizonTheme
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalFlashIntensity
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.tnum

/**
 * Exposes live flash progress (`0f..1f`) to Compose UI semantics for verification without affecting visuals.
 */
val LiveFlashProgressSemanticsKey = SemanticsPropertyKey<Float>("LiveFlashProgress")
var SemanticsPropertyReceiver.liveFlashProgress by LiveFlashProgressSemanticsKey

const val LIVE_FLASH_DURATION_MS = 1800
const val LIVE_FLASH_BADGE_DURATION_MS = 2200
const val LIVE_METRIC_WELL_FLASH_DURATION_MS = 1600

@Stable
class LiveUpdateFlashState internal constructor(
    val progress: Float,
    val scale: Float,
    val showBadge: Boolean,
    val accentColor: Color
) {
    val isFlashing: Boolean get() = progress > 0.005f

    fun borderWidth(baseWidth: Dp = 1.5.dp, peakWidth: Dp = 3.0.dp): Dp =
        lerp(baseWidth, peakWidth, progress.coerceIn(0f, 1f))

    fun borderColor(baseColor: Color): Color =
        lerp(baseColor, accentColor, progress.coerceIn(0f, 1f))

    fun statusBarWidth(baseWidth: Dp = 3.dp, peakWidth: Dp = 5.dp): Dp =
        lerp(baseWidth, peakWidth, progress.coerceIn(0f, 1f))
}

/**
 * Tracks incoming updates for [updateKey] safely:
 * - Never triggers on initial composition.
 * - Resets cleanly without flashing when [identityKey] changes (e.g. LazyColumn recycling or node switching).
 * - Respects [LocalFlashIntensity] (`FULL`, `SUBTLE`, `OFF`).
 */
@Composable
fun rememberLiveUpdateFlashState(
    updateKey: Any?,
    identityKey: Any? = Unit,
    accentColor: Color = HorizonColors.accent,
    durationMs: Int = LIVE_FLASH_DURATION_MS,
    badgeDurationMs: Int = LIVE_FLASH_BADGE_DURATION_MS,
    peakScale: Float = 1.018f
): LiveUpdateFlashState {
    val flashIntensity = LocalFlashIntensity.current
    val flashAnim = remember(identityKey) { Animatable(0f) }
    val scaleAnim = remember(identityKey) { Animatable(1f) }
    var lastObservedKey by remember(identityKey) { mutableStateOf(updateKey) }
    var showBadge by remember(identityKey) { mutableStateOf(false) }

    LaunchedEffect(identityKey, updateKey, flashIntensity) {
        if (flashIntensity == FlashIntensity.OFF) {
            lastObservedKey = updateKey
            showBadge = false
            flashAnim.snapTo(0f)
            scaleAnim.snapTo(1f)
        } else if (updateKey != null && updateKey != lastObservedKey) {
            lastObservedKey = updateKey
            val targetPeak = if (flashIntensity == FlashIntensity.SUBTLE) 0.4f else 1f
            val effectiveScale = if (flashIntensity == FlashIntensity.SUBTLE) 1f else peakScale
            showBadge = true
            val decayJob = launch {
                flashAnim.snapTo(targetPeak)
                flashAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(
                        durationMillis = durationMs,
                        easing = FastOutSlowInEasing
                    )
                )
            }
            val scaleJob = launch {
                if (effectiveScale > 1.0001f) {
                    scaleAnim.snapTo(1f)
                    scaleAnim.animateTo(
                        targetValue = effectiveScale,
                        animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing)
                    )
                    scaleAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    )
                }
            }
            val badgeJob = launch {
                delay(badgeDurationMs.toLong())
                showBadge = false
            }
            decayJob.join()
            scaleJob.join()
            badgeJob.join()
        } else if (updateKey != lastObservedKey) {
            lastObservedKey = updateKey
        }
    }

    return LiveUpdateFlashState(
        progress = flashAnim.value,
        scale = scaleAnim.value,
        showBadge = showBadge && flashIntensity != FlashIntensity.OFF,
        accentColor = accentColor
    )
}

/**
 * Applies a synchronized border-pop, outer neon halo, inner illumination, and tactile scale pop
 * whenever [updateKey] changes after initial mount.
 */
fun Modifier.liveUpdateFlash(
    updateKey: Any?,
    accentColor: Color? = null,
    cornerRadius: Dp = 14.dp,
    identityKey: Any? = Unit,
    baseBorderColor: Color? = null,
    baseBorderWidth: Dp = 1.5.dp,
    peakBorderWidth: Dp = 3.0.dp,
    peakScale: Float = 1.018f,
    drawBorderStroke: Boolean = true
): Modifier = composed {
    val palette = LocalTacticalPalette.current
    val resolvedAccent = accentColor ?: HorizonTheme.colors.accent
    val resolvedBaseBorder = baseBorderColor ?: palette.cardBorder
    val flashState = rememberLiveUpdateFlashState(
        updateKey = updateKey,
        identityKey = identityKey,
        accentColor = resolvedAccent,
        peakScale = peakScale
    )
    this.liveUpdateFlashDecoration(
        flashState = flashState,
        cornerRadius = cornerRadius,
        baseBorderColor = resolvedBaseBorder,
        baseBorderWidth = baseBorderWidth,
        peakBorderWidth = peakBorderWidth,
        drawBorderStroke = drawBorderStroke
    )
}

internal fun Modifier.liveUpdateFlashDecoration(
    flashState: LiveUpdateFlashState,
    cornerRadius: Dp = 14.dp,
    baseBorderColor: Color,
    baseBorderWidth: Dp = 1.5.dp,
    peakBorderWidth: Dp = 3.0.dp,
    drawBorderStroke: Boolean = false
): Modifier {
    val p = flashState.progress.coerceIn(0f, 1f)
    return this
        .semantics {
            liveFlashProgress = p
        }
        .graphicsLayer {
            scaleX = flashState.scale
            scaleY = flashState.scale
        }
        .drawBehind {
            if (p > 0.005f) {
                val radiusPx = cornerRadius.toPx()
                val accent = flashState.accentColor

                // Outer ambient neon halo
                val outerPad = 3.dp.toPx()
                drawRoundRect(
                    color = accent.copy(alpha = 0.28f * p),
                    topLeft = Offset(-outerPad, -outerPad),
                    size = Size(size.width + outerPad * 2f, size.height + outerPad * 2f),
                    cornerRadius = CornerRadius(radiusPx + outerPad, radiusPx + outerPad),
                    style = Stroke(width = 4.dp.toPx())
                )

                // Subtle inner surface illumination
                drawRoundRect(
                    color = accent.copy(alpha = 0.14f * p),
                    topLeft = Offset.Zero,
                    size = size,
                    cornerRadius = CornerRadius(radiusPx, radiusPx)
                )

                if (drawBorderStroke) {
                    val strokeW = lerp(baseBorderWidth, peakBorderWidth, p).toPx()
                    val strokeC = lerp(baseBorderColor, accent, p)
                    drawRoundRect(
                        color = strokeC,
                        topLeft = Offset.Zero,
                        size = size,
                        cornerRadius = CornerRadius(radiusPx, radiusPx),
                        style = Stroke(width = strokeW)
                    )
                }
            }
        }
}

/**
 * High-contrast `12.sp` ExtraBold `"UPDATED"` / `"LIVE RX"` pill shown in card headers during a live update.
 */
@Composable
fun LiveUpdateBadgePill(
    visible: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
    label: String = "UPDATED",
    testTag: String = "live_update_badge_pill"
) {
    val onAccentColor = HorizonTheme.colors.onAccent
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(durationMillis = 150)) + scaleIn(
            initialScale = 0.88f,
            animationSpec = tween(durationMillis = 150)
        ),
        exit = fadeOut(tween(durationMillis = 320)),
        modifier = modifier
    ) {
        Surface(
            color = accentColor,
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier.testTag(testTag)
        ) {
            Text(
                text = label,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                style = MaterialTheme.typography.labelSmall.tnum(),
                color = onAccentColor,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
            )
        }
    }
}
