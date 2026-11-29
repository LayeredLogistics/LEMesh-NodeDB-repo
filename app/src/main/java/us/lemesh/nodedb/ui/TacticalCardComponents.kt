package us.lemesh.nodedb.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.formatMetricAnnotatedString
import us.lemesh.nodedb.ui.theme.tnum

/**
 * Level 1 Tactical Status Card:
 * Elevated Level 1 container surface (`level1CardSurface`) with crisp `cardBorder`
 * and a flush `3.dp` vertical semantic status bar along the left edge.
 */
@Composable
fun TacticalStatusCard(
    statusBarColor: Color,
    modifier: Modifier = Modifier,
    containerColor: Color? = null,
    borderColor: Color? = null,
    borderWidth: Dp? = null,
    shape: Shape = RoundedCornerShape(12.dp),
    statusBarWidth: Dp = 3.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalTacticalPalette.current
    val resolvedContainer = containerColor ?: palette.level1CardSurface
    val resolvedBorder = borderColor ?: palette.cardBorder
    val resolvedBorderWidth = borderWidth ?: palette.cardBorderWidth

    val cardBody: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .drawWithContent {
                    drawContent()
                    if (statusBarWidth > 0.dp && statusBarColor.alpha > 0f) {
                        val barPx = statusBarWidth.toPx()
                        drawRect(
                            color = statusBarColor,
                            topLeft = Offset.Zero,
                            size = Size(width = barPx, height = size.height)
                        )
                    }
                }
                .padding(start = statusBarWidth),
            content = content
        )
    }

    if (onClick != null) {
        Surface(
            onClick = onClick,
            color = resolvedContainer,
            contentColor = palette.textPrimary,
            shape = shape,
            border = BorderStroke(resolvedBorderWidth, resolvedBorder),
            modifier = modifier
        ) {
            cardBody()
        }
    } else {
        Surface(
            color = resolvedContainer,
            contentColor = palette.textPrimary,
            shape = shape,
            border = BorderStroke(resolvedBorderWidth, resolvedBorder),
            modifier = modifier
        ) {
            cardBody()
        }
    }
}

/**
 * Level 2 Metric Well:
 * Recessed sub-container (`level2MetricWell`, `8.dp` radius, subtle `1.dp` border)
 * for grouping RF, power, and environmental telemetry stats inside cards.
 */
@Composable
fun MetricWell(
    modifier: Modifier = Modifier,
    containerColor: Color? = null,
    borderColor: Color? = null,
    shape: Shape = RoundedCornerShape(8.dp),
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalTacticalPalette.current
    Surface(
        color = containerColor ?: palette.level2MetricWell,
        contentColor = palette.textPrimary,
        shape = shape,
        border = BorderStroke(1.dp, borderColor ?: palette.wellBorder),
        modifier = modifier
    ) {
        Box(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

/**
 * Renders numerical RF/power/sensor telemetry with tabular numerals and dimmed unit suffixes
 * (`dB`, `dBm`, `V`, `mA`, `°F`, `%`, `km`, `mAh`, `hPa`, `ASL`, `Wh/d`, etc.).
 */
@Composable
fun MetricFormattedText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = LocalTacticalPalette.current.textPrimary,
    unitColor: Color = LocalTacticalPalette.current.textUnitSuffix,
    fontFamily: FontFamily? = JetBrainsMonoFontFamily,
    fontWeight: FontWeight? = null,
    fontSize: TextUnit = TextUnit.Unspecified,
    unitFontSize: TextUnit = if (fontSize != TextUnit.Unspecified) {
        (fontSize.value * 0.78f).coerceAtLeast(11f).sp
    } else {
        TextUnit.Unspecified
    },
    maxLines: Int = 1,
    overflow: TextOverflow = TextOverflow.Ellipsis
) {
    val annotated = remember(text, unitColor, unitFontSize) {
        formatMetricAnnotatedString(
            text = text,
            unitColor = unitColor,
            unitFontSize = unitFontSize
        )
    }
    Text(
        text = annotated,
        style = style.tnum(),
        fontFamily = fontFamily,
        fontWeight = fontWeight,
        fontSize = fontSize,
        color = color,
        maxLines = maxLines,
        overflow = overflow,
        modifier = modifier
    )
}
