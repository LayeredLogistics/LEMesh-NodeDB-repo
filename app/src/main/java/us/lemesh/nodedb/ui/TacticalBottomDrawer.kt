package us.lemesh.nodedb.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import us.lemesh.nodedb.R
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.HorizonShapes
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette

enum class TacticalDrawerDetent {
    PEEK,
    HALF,
    FULL
}

fun TacticalDrawerDetent.nextCycleDetent(): TacticalDrawerDetent = when (this) {
    TacticalDrawerDetent.PEEK -> TacticalDrawerDetent.HALF
    TacticalDrawerDetent.HALF -> TacticalDrawerDetent.FULL
    TacticalDrawerDetent.FULL -> TacticalDrawerDetent.PEEK
}

/**
 * Unified 3-state snapping tactical drawer for compact screens (`PEEK` 96.dp, `HALF` ~45%,
 * `FULL` ~85% height) and collapsible `340.dp` floating left overlay card for wide/foldable
 * layouts (`>= 600.dp`).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TacticalBottomDrawer(
    detent: TacticalDrawerDetent,
    onDetentChange: (TacticalDrawerDetent) -> Unit,
    availableHeight: Dp,
    isWideScreen: Boolean,
    modifier: Modifier = Modifier,
    wideRailWidth: Dp = 340.dp,
    onVisibleHeightChanged: (Dp) -> Unit = {},
    dragEnabled: Boolean = true,
    peekHeader: @Composable () -> Unit,
    drawerBody: @Composable ColumnScope.(isFullDetent: Boolean) -> Unit
) {
    val palette = LocalTacticalPalette.current

    if (isWideScreen) {
        SideEffect { onVisibleHeightChanged(0.dp) }
        var isPanelCollapsed by rememberSaveable { mutableStateOf(false) }

        Row(
            modifier = modifier.fillMaxHeight(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (!isPanelCollapsed) {
                Surface(
                    color = palette.level3FloatingHud,
                    contentColor = palette.textPrimary,
                    shape = HorizonShapes.CardShape,
                    border = BorderStroke(palette.hudBorderWidth, palette.hudBorder),
                    tonalElevation = 6.dp,
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .width(wideRailWidth)
                        .fillMaxHeight()
                        .testTag("tactical_wide_side_rail")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        peekHeader()
                        HorizontalDivider(thickness = 1.dp, color = palette.hudBorder.copy(alpha = 0.7f))
                        drawerBody(true)
                    }
                }
            }

            val toggleCd = stringResource(
                if (isPanelCollapsed) R.string.wide_panel_expand_cd else R.string.wide_panel_collapse_cd
            )
            Surface(
                onClick = { isPanelCollapsed = !isPanelCollapsed },
                color = palette.level3FloatingHud,
                contentColor = HorizonColors.accent,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(palette.hudBorderWidth, palette.hudBorder),
                tonalElevation = 6.dp,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .size(48.dp)
                    .semantics { contentDescription = toggleCd }
                    .testTag("tactical_wide_collapse_tab")
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPanelCollapsed) {
                            Icons.Rounded.ChevronRight
                        } else {
                            Icons.Rounded.ChevronLeft
                        },
                        contentDescription = null,
                        tint = HorizonColors.accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
        return
    }

    val density = LocalDensity.current
    val safeAvailableHeight = availableHeight.coerceAtLeast(300.dp)
    val peekHeight = 96.dp
    val halfHeight = (safeAvailableHeight * 0.45f).coerceIn(220.dp, 400.dp)
    val fullHeight = (safeAvailableHeight * 0.85f).coerceAtLeast(halfHeight + 72.dp)

    val peekPx = with(density) { peekHeight.toPx() }
    val halfPx = with(density) { halfHeight.toPx() }
    val fullPx = with(density) { fullHeight.toPx() }

    val decaySpec = rememberSplineBasedDecay<Float>()
    val snapSpec = remember { tween<Float>(durationMillis = 240, easing = FastOutSlowInEasing) }
    val anchoredState = remember(snapSpec, decaySpec) {
        AnchoredDraggableState(
            initialValue = detent,
            positionalThreshold = { distance: Float -> distance * 0.4f },
            velocityThreshold = { with(density) { 125.dp.toPx() } },
            snapAnimationSpec = snapSpec,
            decayAnimationSpec = decaySpec
        )
    }

    val anchors = remember(fullPx, halfPx, peekPx) {
        DraggableAnchors {
            TacticalDrawerDetent.FULL at 0f
            TacticalDrawerDetent.HALF at (fullPx - halfPx).coerceAtLeast(0f)
            TacticalDrawerDetent.PEEK at (fullPx - peekPx).coerceAtLeast(0f)
        }
    }
    LaunchedEffect(anchors) {
        anchoredState.updateAnchors(anchors, newTarget = detent)
    }

    LaunchedEffect(detent) {
        if (anchoredState.targetValue != detent) {
            anchoredState.animateTo(detent)
        }
    }

    LaunchedEffect(anchoredState.settledValue) {
        if (anchoredState.settledValue != detent) {
            onDetentChange(anchoredState.settledValue)
        }
    }

    val currentOffsetPx = anchoredState.offset.takeIf { !it.isNaN() } ?: when (detent) {
        TacticalDrawerDetent.FULL -> 0f
        TacticalDrawerDetent.HALF -> (fullPx - halfPx).coerceAtLeast(0f)
        TacticalDrawerDetent.PEEK -> (fullPx - peekPx).coerceAtLeast(0f)
    }
    val renderedHeightDp = with(density) {
        (fullPx - currentOffsetPx).coerceIn(peekPx, fullPx).toDp()
    }
    val visibleHeightDp = renderedHeightDp.coerceAtMost(halfHeight)
    LaunchedEffect(visibleHeightDp) {
        onVisibleHeightChanged(visibleHeightDp)
    }

    val drawerShape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
    Surface(
        color = palette.level3FloatingHud,
        contentColor = palette.textPrimary,
        shape = drawerShape,
        border = BorderStroke(palette.hudBorderWidth, palette.hudBorder),
        tonalElevation = 8.dp,
        shadowElevation = 12.dp,
        modifier = modifier
            .fillMaxWidth()
            .height(renderedHeightDp)
            .testTag("tactical_bottom_drawer")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp)
                .padding(bottom = 8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 24.dp)
                    .anchoredDraggable(
                        state = anchoredState,
                        orientation = Orientation.Vertical,
                        enabled = dragEnabled
                    )
                    .clickable {
                        onDetentChange(detent.nextCycleDetent())
                    }
                    .semantics {
                        contentDescription = "Resize bottom drawer"
                    }
                    .testTag("tactical_drawer_drag_handle"),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 8.dp, bottom = 4.dp)
                        .size(width = 38.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(palette.hudBorder)
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .anchoredDraggable(
                        state = anchoredState,
                        orientation = Orientation.Vertical,
                        enabled = dragEnabled
                    )
            ) {
                peekHeader()
            }

            if (renderedHeightDp > peekHeight + 24.dp) {
                HorizontalDivider(
                    thickness = 1.dp,
                    color = palette.hudBorder.copy(alpha = 0.7f),
                    modifier = Modifier.padding(top = 6.dp, bottom = 8.dp)
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = true),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    drawerBody(detent == TacticalDrawerDetent.FULL)
                }
            }
        }
    }
}
