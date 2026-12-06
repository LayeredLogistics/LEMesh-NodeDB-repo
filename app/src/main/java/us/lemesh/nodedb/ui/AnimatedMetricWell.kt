package us.lemesh.nodedb.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import us.lemesh.nodedb.ui.theme.FlashIntensity
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.HorizonTheme
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalFlashIntensity
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.formatMetricAnnotatedString
import us.lemesh.nodedb.ui.theme.tnum

/**
 * Level 2 Metric Well with built-in value-change flash illumination:
 * - Guards against initial composition & item identity switches via [identityKey].
 * - Respects [LocalFlashIntensity] (`FULL`, `SUBTLE`, `OFF`) and dual-theme palette tokens.
 */
@Composable
fun AnimatedMetricWell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    subValue: String? = null,
    changeTrigger: Any? = value,
    identityKey: Any? = label,
    accentColor: Color = HorizonColors.accent,
    valueColor: Color? = null,
    subColor: Color? = null,
    freshnessText: String = "",
    icon: ImageVector? = null,
    containerColor: Color? = null,
    shape: Shape = RoundedCornerShape(8.dp),
    valueFontSize: TextUnit = 13.sp,
    unitFontSize: TextUnit = 12.sp,
    subMaxLines: Int = 2,
    padding: PaddingValues = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
    leadingAccentBar: Boolean = false
) {
    val palette = LocalTacticalPalette.current
    val flashIntensity = LocalFlashIntensity.current
    val minFont = HorizonTheme.minFontSp
    val flashAnim = remember(identityKey) { Animatable(0f) }
    val textScaleAnim = remember(identityKey) { Animatable(1f) }
    var lastValue by remember(identityKey) { mutableStateOf(value) }
    var lastTrigger by remember(identityKey) { mutableStateOf(changeTrigger) }

    LaunchedEffect(identityKey, value, changeTrigger, flashIntensity) {
        if (flashIntensity == FlashIntensity.OFF) {
            lastValue = value
            lastTrigger = changeTrigger
            flashAnim.snapTo(0f)
            textScaleAnim.snapTo(1f)
        } else {
            val valueChanged = value != lastValue
            val triggerChanged = changeTrigger != null && changeTrigger != lastTrigger
            if (valueChanged || triggerChanged) {
                lastValue = value
                lastTrigger = changeTrigger
                val targetPeak = if (flashIntensity == FlashIntensity.SUBTLE) 0.4f else 1f
                val decayJob = launch {
                    flashAnim.snapTo(targetPeak)
                    flashAnim.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(
                            durationMillis = LIVE_METRIC_WELL_FLASH_DURATION_MS,
                            easing = FastOutSlowInEasing
                        )
                    )
                }
                val scaleJob = launch {
                    if (flashIntensity == FlashIntensity.FULL) {
                        textScaleAnim.snapTo(1f)
                        textScaleAnim.animateTo(
                            targetValue = 1.06f,
                            animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing)
                        )
                        textScaleAnim.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
                        )
                    } else {
                        textScaleAnim.snapTo(1f)
                    }
                }
                decayJob.join()
                scaleJob.join()
            } else {
                lastValue = value
                lastTrigger = changeTrigger
            }
        }
    }

    val p = flashAnim.value.coerceIn(0f, 1f)
    val baseContainer = containerColor ?: palette.level2MetricWell
    val animatedContainer = if (p > 0.005f) {
        accentColor.copy(alpha = 0.16f * p).compositeOver(baseContainer)
    } else {
        baseContainer
    }
    val animatedBorderWidth = lerp(1.dp, 2.dp, p)
    val animatedBorderColor = lerp(palette.wellBorder, accentColor, p)

    val resolvedBaseValueColor = if (value == "--") {
        palette.textMuted
    } else {
        valueColor ?: palette.textPrimary
    }
    val animatedValueColor = lerp(resolvedBaseValueColor, accentColor, 0.75f * p)
    val animatedValueWeight = if (p > 0.08f) FontWeight.Black else FontWeight.Bold
    val baseSubColor = subColor ?: palette.textSecondary
    val animatedSubColor = lerp(baseSubColor, palette.textPrimary, p)

    val safeValueFontSize = valueFontSize.value.coerceAtLeast(minFont).sp
    val safeUnitFontSize = unitFontSize.value.coerceAtLeast(minFont).sp

    Surface(
        color = animatedContainer,
        contentColor = palette.textPrimary,
        shape = shape,
        border = BorderStroke(animatedBorderWidth, animatedBorderColor),
        modifier = modifier.semantics {
            liveFlashProgress = p
        }
    ) {
        val barWidth: Dp = if (leadingAccentBar) lerp(3.dp, 4.5.dp, p) else 0.dp
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (leadingAccentBar) {
                        Modifier
                            .drawWithContent {
                                drawContent()
                                val barPx = barWidth.toPx()
                                if (barPx > 0f) {
                                    drawRect(
                                        color = accentColor,
                                        topLeft = Offset.Zero,
                                        size = Size(width = barPx, height = size.height)
                                    )
                                }
                            }
                            .padding(start = barWidth)
                    } else {
                        Modifier
                    }
                )
                .padding(padding)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (icon != null) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontSize = minFont.sp,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (freshnessText.isNotEmpty()) {
                    Text(
                        text = freshnessText,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = minFont.sp).tnum(),
                        fontFamily = JetBrainsMonoFontFamily,
                        color = lerp(palette.textSecondary, palette.textPrimary, p * 0.6f),
                        maxLines = 1
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = formatMetricAnnotatedString(
                    text = value,
                    unitColor = palette.textUnitSuffix,
                    unitFontSize = safeUnitFontSize
                ),
                style = MaterialTheme.typography.labelMedium.copy(fontSize = safeValueFontSize).tnum(),
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = animatedValueWeight,
                color = animatedValueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.graphicsLayer {
                    val s = textScaleAnim.value
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin(0f, 0.5f)
                }
            )
            if (!subValue.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = formatMetricAnnotatedString(
                        text = subValue,
                        unitColor = palette.textUnitSuffix,
                        unitFontSize = 12.sp
                    ),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp).tnum(),
                    fontFamily = JetBrainsMonoFontFamily,
                    color = animatedSubColor,
                    maxLines = subMaxLines,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
