package us.lemesh.nodedb.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.SpaceGroteskFontFamily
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
 * Consistent Rule-of-3 card header: 1 icon + 1 title + optional badge on the left,
 * max 1 optional action slot on the right.
 */
@Composable
fun TacticalCardHeader(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    modifier: Modifier = Modifier,
    badge: (@Composable () -> Unit)? = null,
    trailingAction: (@Composable () -> Unit)? = null
) {
    val palette = LocalTacticalPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 32.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (badge != null) {
                badge()
            }
        }
        if (trailingAction != null) {
            trailingAction()
        }
    }
}

/**
 * Rule-of-3 metric row: distributes up to 3 equal-width wells cleanly across a row.
 */
@Composable
fun TacticalMetricRow(
    modifier: Modifier = Modifier,
    spacing: Dp = 8.dp,
    content: @Composable RowScope.() -> Unit
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

/**
 * Consistent card footer for single-line timestamp or summary metadata (`12.sp`).
 */
@Composable
fun TacticalCardFooter(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = LocalTacticalPalette.current.textSecondary
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.tnum(),
        fontFamily = JetBrainsMonoFontFamily,
        fontSize = 12.sp,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

/**
 * Full-width `48.dp` segmented tab switcher enforcing `>= 48.dp` touch target height.
 */
@Composable
fun TacticalSegmentedBar(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = HorizonColors.Cyan,
    testTagPrefix: String = "segmented_tab"
) {
    val palette = LocalTacticalPalette.current
    Surface(
        color = palette.level2MetricWell,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, palette.wellBorder),
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            options.forEachIndexed { index, label ->
                val isSelected = index == selectedIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (isSelected) accentColor.copy(alpha = 0.22f) else Color.Transparent
                        )
                        .clickable(
                            role = Role.Tab,
                            onClick = { onSelect(index) }
                        )
                        .semantics { selected = isSelected }
                        .testTag("${testTagPrefix}_$index"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge.tnum(),
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 13.sp,
                        color = if (isSelected) accentColor else palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Renders numerical RF/power/sensor telemetry with tabular numerals and unit suffixes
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
        (fontSize.value * 0.78f).coerceAtLeast(12f).sp
    } else {
        TextUnit.Unspecified
    },
    maxLines: Int = 1,
    overflow: TextOverflow = TextOverflow.Ellipsis
) {
    val safeUnitSize = if (unitFontSize != TextUnit.Unspecified) {
        unitFontSize.value.coerceAtLeast(12f).sp
    } else {
        TextUnit.Unspecified
    }
    val safeFontSize = if (fontSize != TextUnit.Unspecified) {
        fontSize.value.coerceAtLeast(12f).sp
    } else {
        TextUnit.Unspecified
    }
    val annotated = remember(text, unitColor, safeUnitSize) {
        formatMetricAnnotatedString(
            text = text,
            unitColor = unitColor,
            unitFontSize = safeUnitSize
        )
    }
    Text(
        text = annotated,
        style = style.tnum(),
        fontFamily = fontFamily,
        fontWeight = fontWeight,
        fontSize = safeFontSize,
        color = color,
        maxLines = maxLines,
        overflow = overflow,
        modifier = modifier
    )
}
