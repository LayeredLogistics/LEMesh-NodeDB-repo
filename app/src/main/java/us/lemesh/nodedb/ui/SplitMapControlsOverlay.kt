package us.lemesh.nodedb.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.R
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.tnum
import kotlin.math.abs
import kotlin.math.roundToInt

private val SplitClusterBorder = Color(0xFF334155)
private val SplitActiveCyan = Color(0xFF06B6D4)

/**
 * Top-Right GIS Cluster (`44.dp × 44.dp` Visual Map Style Tile + `44.dp × 44.dp` Layers Tile
 * with `6.dp` Cyan active-overlay indicator dot). Anchored `8.dp` below the top HUD card,
 * keeping the middle-right edge of the map canvas unobstructed.
 */
@Composable
fun TopRightGisCluster(
    selectedMapStyle: MapBaseStyle,
    onStylePreviewClick: () -> Unit,
    onStylePreviewLongClick: () -> Unit,
    isStyleGridExpanded: Boolean,
    onOpenLayers: () -> Unit,
    isLayersExpanded: Boolean,
    hasActiveOverlays: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    val layersCd = stringResource(R.string.map_control_layers_cd)
    val tileShape = RoundedCornerShape(10.dp)
    val accent = HorizonColors.accent
    val layersBorderColor = if (isLayersExpanded) accent else palette.cardBorder
    val layersIconTint = if (isLayersExpanded || hasActiveOverlays) accent else palette.textPrimary

    Column(
        modifier = modifier.testTag("map_top_right_gis_cluster"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        MapStylePreviewButton(
            currentStyle = selectedMapStyle,
            onClick = onStylePreviewClick,
            onLongClick = onStylePreviewLongClick,
            isGridExpanded = isStyleGridExpanded,
            previewWidth = 48.dp,
            previewHeight = 48.dp
        )

        Surface(
            color = palette.level1CardSurface,
            shape = tileShape,
            border = BorderStroke(palette.cardBorderWidth, layersBorderColor),
            tonalElevation = 6.dp,
            shadowElevation = 8.dp,
            modifier = Modifier
                .size(48.dp)
                .clip(tileShape)
                .clickable(onClick = onOpenLayers)
                .semantics { contentDescription = layersCd }
                .testTag("map_control_layers")
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Icon(
                    imageVector = Icons.Rounded.Layers,
                    contentDescription = layersCd,
                    tint = layersIconTint,
                    modifier = Modifier
                        .size(22.dp)
                        .align(Alignment.Center)
                )
                if (hasActiveOverlays) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(5.dp)
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(accent)
                            .testTag("map_layers_active_dot")
                    )
                }
            }
        }
    }
}

/**
 * Bottom-Right Thumb-Zone Camera Cluster (`48.dp` width):
 * 1) 3-State Camera Follow / Center-on-Me (`48.dp × 48.dp`)
 * 2) Auto-Hiding Compass (`°T`, `48.dp × 48.dp` when bearing != 0°)
 * 3) Toggleable Compact `+` / `Z#` / `−` Zoom Rocker (`48.dp × 48.dp` buttons)
 */
@Composable
fun BottomRightCameraCluster(
    currentZoom: Double,
    cameraBearingDeg: Float,
    cameraFollowMode: CameraFollowMode,
    showZoomButtons: Boolean,
    onCenterGps: () -> Unit,
    onResetNorth: () -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    val clusterShape = RoundedCornerShape(12.dp)
    val isRotatedOffNorth = abs(cameraBearingDeg % 360f) > 1.5f
    val normalizedBearingDeg = (((-cameraBearingDeg % 360f) + 360f) % 360f).roundToInt() % 360
    val animatedCompassRotation by animateFloatAsState(
        targetValue = -cameraBearingDeg,
        animationSpec = tween(durationMillis = 160),
        label = "split_compass_bearing"
    )
    val zoomLevelInt = currentZoom.toInt().coerceIn(1, 22)
    val isHighDetailLidarZoom = zoomLevelInt >= 15

    Surface(
        color = palette.level1CardSurface,
        shape = clusterShape,
        border = BorderStroke(palette.cardBorderWidth, palette.cardBorder),
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        modifier = modifier
            .width(48.dp)
            .clip(clusterShape)
            .testTag("map_bottom_right_camera_cluster")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 1. 3-State Camera Follow / Center-on-Me (48.dp x 48.dp)
            val centerCd = when (cameraFollowMode) {
                CameraFollowMode.FREE_PAN -> stringResource(R.string.camera_follow_free_cd)
                CameraFollowMode.FOLLOW_NORTH_UP -> stringResource(R.string.camera_follow_north_cd)
                CameraFollowMode.DRIVE_COURSE_UP -> stringResource(R.string.camera_follow_course_cd)
            }
            val isFollowing = cameraFollowMode != CameraFollowMode.FREE_PAN
            val accent = HorizonColors.accent
            val centerBg = if (isFollowing) accent.copy(alpha = 0.22f) else Color.Transparent
            val centerIcon = if (cameraFollowMode == CameraFollowMode.DRIVE_COURSE_UP) {
                Icons.Rounded.Navigation
            } else {
                Icons.Rounded.MyLocation
            }
            val centerTint = if (isFollowing) accent else palette.textPrimary

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .background(centerBg)
                    .clickable(onClick = onCenterGps)
                    .semantics { contentDescription = centerCd }
                    .testTag("map_control_center_gps"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = centerIcon,
                    contentDescription = centerCd,
                    tint = centerTint,
                    modifier = Modifier.size(20.dp)
                )
            }

            // 2. Auto-Hiding Compass (visible only when rotated > 1.5° off North)
            AnimatedVisibility(
                visible = isRotatedOffNorth,
                enter = fadeIn(tween(160)) + expandVertically(tween(180)),
                exit = fadeOut(tween(160)) + shrinkVertically(tween(180))
            ) {
                val compassCd = stringResource(R.string.map_control_compass_cd)
                Column(modifier = Modifier.fillMaxWidth()) {
                    SplitClusterDivider()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clickable(onClick = onResetNorth)
                            .semantics { contentDescription = compassCd }
                            .testTag("map_control_compass_reset"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Navigation,
                            contentDescription = compassCd,
                            tint = HorizonColors.snrMarginal,
                            modifier = Modifier
                                .size(16.dp)
                                .graphicsLayer { rotationZ = animatedCompassRotation }
                        )
                        Text(
                            text = stringResource(R.string.map_control_compass_bearing_fmt, normalizedBearingDeg),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelSmall.tnum(),
                            color = HorizonColors.snrMarginal,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // 3. Toggleable Compact +/- Zoom Rocker
            AnimatedVisibility(
                visible = showZoomButtons,
                enter = fadeIn(tween(160)) + expandVertically(tween(180)),
                exit = fadeOut(tween(160)) + shrinkVertically(tween(180))
            ) {
                val zoomInCd = stringResource(R.string.map_control_zoom_in_cd)
                val zoomOutCd = stringResource(R.string.map_control_zoom_out_cd)
                Column(modifier = Modifier.fillMaxWidth()) {
                    SplitClusterDivider()

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clickable(onClick = onZoomIn)
                            .semantics { contentDescription = zoomInCd }
                            .testTag("map_control_zoom_in"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = zoomInCd,
                            tint = palette.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    SplitClusterDivider()

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.level2MetricWell)
                            .padding(vertical = 4.dp)
                            .testTag("map_control_zoom_readout"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Z$zoomLevelInt",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelSmall.tnum(),
                            color = if (isHighDetailLidarZoom) HorizonColors.snrStrong else palette.textSecondary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    SplitClusterDivider()

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clickable(onClick = onZoomOut)
                            .semantics { contentDescription = zoomOutCd }
                            .testTag("map_control_zoom_out"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Remove,
                            contentDescription = zoomOutCd,
                            tint = palette.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SplitClusterDivider() {
    val palette = LocalTacticalPalette.current
    HorizontalDivider(
        thickness = 1.dp,
        color = palette.cardBorder.copy(alpha = 0.85f)
    )
}
