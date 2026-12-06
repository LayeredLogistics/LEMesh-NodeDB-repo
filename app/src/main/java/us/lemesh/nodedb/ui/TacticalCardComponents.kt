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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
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
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.HorizonTheme
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.SpaceGroteskFontFamily
import us.lemesh.nodedb.ui.theme.formatMetricAnnotatedString
import us.lemesh.nodedb.ui.theme.tnum

/**
 * Provides the enclosing [TacticalStatusCard]'s live-update flash state to nested headers/badges.
 */
val LocalCardLiveUpdateFlashState = staticCompositionLocalOf<LiveUpdateFlashState?> { null }

/**
 * Level 1 Tactical Status Card:
 * Elevated Level 1 container surface (`level1CardSurface`) with crisp `cardBorder`
 * and a flush `3.dp` vertical semantic status bar along the left edge.
 *
 * When [updateKey] changes after initial composition (for the same [identityKey]),
 * pops the card border `1.5.dp -> 3.0.dp` in [updateAccentColor], illuminates the inner & outer
 * perimeter with an ambient neon halo, flares the left status stripe `3.dp -> 5.dp`, pulses
 * scale gently (`1.0f -> 1.018f -> 1.0f`), and exposes `showBadge = true` for `2,200 ms`
 * via [LocalCardLiveUpdateFlashState].
 */
@Composable
fun TacticalStatusCard(
    statusBarColor: Color,
    modifier: Modifier = Modifier,
    containerColor: Color? = null,
    borderColor: Color? = null,
    borderWidth: Dp? = null,
    shape: Shape = RoundedCornerShape(12.dp),
    cornerRadius: Dp = 12.dp,
    statusBarWidth: Dp = 3.dp,
    updateKey: Any? = null,
    identityKey: Any? = Unit,
    updateAccentColor: Color = statusBarColor,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalTacticalPalette.current
    val resolvedContainer = containerColor ?: palette.level1CardSurface
    val baseBorder = borderColor ?: palette.cardBorder
    val baseBorderWidth = borderWidth ?: palette.cardBorderWidth

    val flashState = rememberLiveUpdateFlashState(
        updateKey = updateKey,
        identityKey = identityKey,
        accentColor = updateAccentColor
    )
    val flashProgress = flashState.progress.coerceIn(0f, 1f)
    val resolvedBorder = flashState.borderColor(baseBorder)
    val resolvedBorderWidth = if (flashProgress > 0.005f) {
        flashState.borderWidth(
            baseWidth = baseBorderWidth.coerceAtLeast(1.5.dp),
            peakWidth = 3.0.dp
        )
    } else {
        baseBorderWidth
    }
    val resolvedStatusBarWidth = if (statusBarWidth > 0.dp && flashProgress > 0.005f) {
        flashState.statusBarWidth(baseWidth = statusBarWidth, peakWidth = (statusBarWidth + 2.dp).coerceAtLeast(5.dp))
    } else {
        statusBarWidth
    }

    val outerFlashModifier = modifier
        .semantics {
            liveFlashProgress = flashProgress
        }
        .graphicsLayer {
            scaleX = flashState.scale
            scaleY = flashState.scale
        }
        .drawBehind {
            if (flashProgress > 0.005f) {
                val rPx = cornerRadius.toPx()
                val padPx = 3.dp.toPx()
                drawRoundRect(
                    color = updateAccentColor.copy(alpha = 0.28f * flashProgress),
                    topLeft = Offset(-padPx, -padPx),
                    size = Size(size.width + padPx * 2f, size.height + padPx * 2f),
                    cornerRadius = CornerRadius(rPx + padPx, rPx + padPx),
                    style = Stroke(width = 4.dp.toPx())
                )
            }
        }

    val cardBody: @Composable () -> Unit = {
        CompositionLocalProvider(LocalCardLiveUpdateFlashState provides flashState) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        if (flashProgress > 0.005f) {
                            drawRect(color = updateAccentColor.copy(alpha = 0.14f * flashProgress))
                        }
                    }
                    .drawWithContent {
                        drawContent()
                        if (resolvedStatusBarWidth > 0.dp && statusBarColor.alpha > 0f) {
                            val barPx = resolvedStatusBarWidth.toPx()
                            drawRect(
                                color = if (flashProgress > 0.005f) {
                                    lerp(statusBarColor, updateAccentColor, 0.35f * flashProgress)
                                } else {
                                    statusBarColor
                                },
                                topLeft = Offset.Zero,
                                size = Size(width = barPx, height = size.height)
                            )
                        }
                    }
                    .padding(start = resolvedStatusBarWidth),
                content = content
            )
        }
    }

    if (onClick != null) {
        Surface(
            onClick = onClick,
            color = resolvedContainer,
            contentColor = palette.textPrimary,
            shape = shape,
            border = BorderStroke(resolvedBorderWidth, resolvedBorder),
            modifier = outerFlashModifier
        ) {
            cardBody()
        }
    } else {
        Surface(
            color = resolvedContainer,
            contentColor = palette.textPrimary,
            shape = shape,
            border = BorderStroke(resolvedBorderWidth, resolvedBorder),
            modifier = outerFlashModifier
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
    updateKey: Any? = null,
    identityKey: Any? = Unit,
    updateAccentColor: Color = HorizonColors.accent,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalTacticalPalette.current
    val flashState = rememberLiveUpdateFlashState(
        updateKey = updateKey,
        identityKey = identityKey,
        accentColor = updateAccentColor,
        durationMs = LIVE_METRIC_WELL_FLASH_DURATION_MS,
        peakScale = 1.0f
    )
    val p = flashState.progress.coerceIn(0f, 1f)
    val baseContainer = containerColor ?: palette.level2MetricWell
    val resolvedContainer = if (p > 0.005f) {
        updateAccentColor.copy(alpha = 0.16f * p).compositeOver(baseContainer)
    } else {
        baseContainer
    }
    val baseBorder = borderColor ?: palette.wellBorder
    val resolvedBorderColor = lerp(baseBorder, updateAccentColor, p)
    val resolvedBorderWidth = lerp(1.dp, 2.dp, p)

    Surface(
        color = resolvedContainer,
        contentColor = palette.textPrimary,
        shape = shape,
        border = BorderStroke(resolvedBorderWidth, resolvedBorderColor),
        modifier = modifier.semantics {
            liveFlashProgress = p
        }
    ) {
        Box(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

/**
 * Consistent Rule-of-3 card header: 1 icon + 1 title + optional badge/UPDATED pill on the left,
 * max 1 optional action slot on the right.
 */
@Composable
fun TacticalCardHeader(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    modifier: Modifier = Modifier,
    badge: (@Composable () -> Unit)? = null,
    showUpdatedBadge: Boolean = true,
    updatedBadgeLabel: String = "UPDATED",
    updatedBadgeTestTag: String = "live_update_badge_pill",
    trailingAction: (@Composable () -> Unit)? = null
) {
    val palette = LocalTacticalPalette.current
    val cardFlash = LocalCardLiveUpdateFlashState.current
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
            if (showUpdatedBadge && cardFlash != null) {
                LiveUpdateBadgePill(
                    visible = cardFlash.showBadge,
                    accentColor = cardFlash.accentColor,
                    label = updatedBadgeLabel,
                    testTag = updatedBadgeTestTag
                )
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
    accentColor: Color = HorizonColors.accent,
    testTagPrefix: String = "segmented_tab",
    testTags: List<String>? = null
) {
    val palette = LocalTacticalPalette.current
    val touchHeight = HorizonTheme.minTouchTarget
    val minFont = HorizonTheme.minFontSp
    Surface(
        color = palette.level2MetricWell,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, palette.wellBorder),
        modifier = modifier
            .fillMaxWidth()
            .height(touchHeight)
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
                val resolvedTag = testTags?.getOrNull(index) ?: "${testTagPrefix}_$index"
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (isSelected) {
                                accentColor.copy(alpha = if (palette.isDark) 0.22f else 0.16f)
                            } else {
                                Color.Transparent
                            }
                        )
                        .clickable(
                            role = Role.Tab,
                            onClick = { onSelect(index) }
                        )
                        .semantics { selected = isSelected }
                        .testTag(resolvedTag),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge.tnum(),
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 13f.coerceAtLeast(minFont).sp,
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
