package us.lemesh.nodedb.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.R
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette

/**
 * Miniature visual-preview basemap selector tile anchored in the top-right GIS cluster.
 * Single tap opens the 3×2 + 1 [MapStyleGridPopover]; long press triggers haptic feedback and
 * quick-flips between the active style and the previously used distinct style.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MapStylePreviewButton(
    currentStyle: MapBaseStyle,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    isGridExpanded: Boolean = false,
    previewWidth: Dp = 48.dp,
    previewHeight: Dp = 48.dp,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    val haptic = LocalHapticFeedback.current
    val previewCd = stringResource(R.string.map_style_preview_cd, currentStyle.label)
    val previewShape = RoundedCornerShape(10.dp)
    val borderColor = if (isGridExpanded) HorizonColors.accent else palette.cardBorder

    Surface(
        color = palette.level1CardSurface,
        shape = previewShape,
        border = BorderStroke(palette.cardBorderWidth, borderColor),
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        modifier = modifier
            .size(width = previewWidth, height = previewHeight)
            .clip(previewShape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                }
            )
            .semantics { contentDescription = previewCd }
            .testTag("map_style_preview_button")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            MapStylePreviewCanvas(
                style = currentStyle,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(17.dp)
                    .background(HorizonColors.hudScrim)
                    .padding(horizontal = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = currentStyle.badgeCode,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
