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
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily

private val PreviewBorderSlate = Color(0xFF334155)
private val PreviewActiveCyan = Color(0xFF06B6D4)
private val PreviewScrimBackdrop = Color(0xD9090E14)
private val PreviewLabelText = Color(0xFFF8FAFC)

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
    previewWidth: Dp = 44.dp,
    previewHeight: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val previewCd = stringResource(R.string.map_style_preview_cd, currentStyle.label)
    val previewShape = RoundedCornerShape(10.dp)
    val borderColor = if (isGridExpanded) PreviewActiveCyan else PreviewBorderSlate

    Surface(
        color = Color(0xFF090E14),
        shape = previewShape,
        border = BorderStroke(1.5.dp, borderColor),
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
                    .height(15.dp)
                    .background(PreviewScrimBackdrop)
                    .padding(horizontal = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = currentStyle.badgeCode,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    lineHeight = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = PreviewLabelText,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
