package us.lemesh.nodedb.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.osmdroid.util.GeoPoint
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.ActiveLocationSource
import us.lemesh.nodedb.data.LiveTravelTelemetry
import us.lemesh.nodedb.data.LocationTrackingMode
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.ui.state.ViewshedRangePreset
import us.lemesh.nodedb.ui.state.WorkspaceMode
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.HorizonDimens
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.TextPrimary
import us.lemesh.nodedb.ui.theme.TextSecondary
import us.lemesh.nodedb.ui.theme.tnum
import kotlin.math.abs

enum class CameraFollowMode {
    FREE_PAN,
    FOLLOW_NORTH_UP,
    DRIVE_COURSE_UP;

    fun nextMode(): CameraFollowMode = when (this) {
        FREE_PAN -> FOLLOW_NORTH_UP
        FOLLOW_NORTH_UP -> DRIVE_COURSE_UP
        DRIVE_COURSE_UP -> FREE_PAN
    }
}

enum class CenterTargetSource {
    CONNECTED_RADIO,
    DEVICE_GPS,
    ACTIVE_TX_SITE
}

data class ResolvedCenterTarget(
    val point: GeoPoint,
    val source: CenterTargetSource
)

/**
 * Resolves the Center-on-Node/GPS action priority:
 * 1) Connected local radio GPS
 * 2) Device GPS fix
 * 3) Active TX site (LiDAR, Viewshed, or Bridge)
 */
fun resolveCenterOnNodeOrGpsTarget(
    allNodes: List<MeshNode>,
    selfNode: MeshNode?,
    connectedRadioNodeNum: Long?,
    deviceLocation: Pair<Double, Double>?,
    activeMode: WorkspaceMode,
    viewshedRangePreset: ViewshedRangePreset,
    viewshedTxLat: Double?,
    viewshedTxLon: Double?,
    bridgeTxLat: Double?,
    bridgeTxLon: Double?,
    lidarTxLat: Double?,
    lidarTxLon: Double?,
    liveTravelTelemetry: LiveTravelTelemetry? = null
): ResolvedCenterTarget? {
    val radioNode = (if (connectedRadioNodeNum != null) {
        allNodes.firstOrNull { it.num == connectedRadioNodeNum && it.hasValidGps }
    } else null) ?: selfNode?.takeIf { it.hasValidGps }

    if (liveTravelTelemetry?.hasValidPosition == true &&
        liveTravelTelemetry.trackingMode != LocationTrackingMode.RADIO_GPS_ONLY
    ) {
        val lat = liveTravelTelemetry.latitude!!
        val lon = liveTravelTelemetry.longitude!!
        val src = if (liveTravelTelemetry.activeSource == ActiveLocationSource.RADIO_POSITION_APP) {
            CenterTargetSource.CONNECTED_RADIO
        } else {
            CenterTargetSource.DEVICE_GPS
        }
        return ResolvedCenterTarget(point = GeoPoint(lat, lon), source = src)
    }

    if (radioNode != null) {
        return ResolvedCenterTarget(
            point = GeoPoint(radioNode.latitude!!, radioNode.longitude!!),
            source = CenterTargetSource.CONNECTED_RADIO
        )
    }

    if (liveTravelTelemetry?.hasValidPosition == true) {
        return ResolvedCenterTarget(
            point = GeoPoint(liveTravelTelemetry.latitude!!, liveTravelTelemetry.longitude!!),
            source = CenterTargetSource.CONNECTED_RADIO
        )
    }

    if (deviceLocation != null &&
        deviceLocation.first.isFinite() &&
        deviceLocation.second.isFinite() &&
        (abs(deviceLocation.first) > 1e-4 || abs(deviceLocation.second) > 1e-4)
    ) {
        return ResolvedCenterTarget(
            point = GeoPoint(deviceLocation.first, deviceLocation.second),
            source = CenterTargetSource.DEVICE_GPS
        )
    }

    val txCandidates: List<Pair<Double?, Double?>> = when (activeMode) {
        WorkspaceMode.VIEWSHED -> if (viewshedRangePreset.isLidar) {
            listOf(lidarTxLat to lidarTxLon, viewshedTxLat to viewshedTxLon, bridgeTxLat to bridgeTxLon)
        } else {
            listOf(viewshedTxLat to viewshedTxLon, lidarTxLat to lidarTxLon, bridgeTxLat to bridgeTxLon)
        }
        WorkspaceMode.BRIDGE -> listOf(bridgeTxLat to bridgeTxLon, viewshedTxLat to viewshedTxLon, lidarTxLat to lidarTxLon)
        WorkspaceMode.MESH, WorkspaceMode.TELEMETRY, WorkspaceMode.TECH ->
            listOf(viewshedTxLat to viewshedTxLon, bridgeTxLat to bridgeTxLon, lidarTxLat to lidarTxLon)
    }

    val activeTx = txCandidates.firstOrNull { (lat, lon) ->
        lat != null && lon != null && lat.isFinite() && lon.isFinite()
    }
    if (activeTx != null) {
        return ResolvedCenterTarget(
            point = GeoPoint(activeTx.first!!, activeTx.second!!),
            source = CenterTargetSource.ACTIVE_TX_SITE
        )
    }

    return null
}

/**
 * Compact translucent right-edge Zoom, Compass & GPS Center control cluster.
 */
@Composable
fun MapControlPill(
    currentZoom: Double,
    cameraBearingDeg: Float,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onResetNorth: () -> Unit,
    onCenterGps: () -> Unit,
    cameraFollowMode: CameraFollowMode = CameraFollowMode.FREE_PAN,
    availableMapHeightDp: Dp = Dp.Unspecified,
    selectedMapStyle: MapBaseStyle = MapBaseStyle.DARK_TACTICAL,
    onStylePreviewClick: (() -> Unit)? = null,
    onStylePreviewLongClick: (() -> Unit)? = null,
    isStyleGridExpanded: Boolean = false,
    onOpenLayers: (() -> Unit)? = null,
    isLayersExpanded: Boolean = false,
    hasActiveOverlays: Boolean = false,
    modifier: Modifier = Modifier
) {
    val isCompactCorridor = availableMapHeightDp != Dp.Unspecified && availableMapHeightDp < 240.dp
    val buttonHeight = if (isCompactCorridor) 34.dp else 40.dp
    val iconSize = if (isCompactCorridor) 16.dp else 18.dp
    val showExpandedHeaderControls = onStylePreviewClick != null || onOpenLayers != null
    val pillWidth = if (showExpandedHeaderControls) 52.dp else 40.dp
    val pillBackground = HorizonColors.surfaceHud
    val pillShape = RoundedCornerShape(10.dp)
    val animatedCompassRotation by animateFloatAsState(
        targetValue = -cameraBearingDeg,
        animationSpec = tween(durationMillis = 160),
        label = "compass_bearing"
    )
    val isRotatedOffNorth = abs(cameraBearingDeg % 360f) > 1.5f
    val zoomLevelInt = currentZoom.toInt().coerceIn(1, 22)
    val isHighDetailLidarZoom = zoomLevelInt >= 15

    Surface(
        color = pillBackground,
        shape = pillShape,
        border = BorderStroke(HorizonColors.borderWidthHud, HorizonColors.borderHud),
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        modifier = modifier
            .width(pillWidth)
            .clip(pillShape)
            .testTag("map_control_pill")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (onStylePreviewClick != null) {
                MapStylePreviewButton(
                    currentStyle = selectedMapStyle,
                    onClick = onStylePreviewClick,
                    onLongClick = { onStylePreviewLongClick?.invoke() },
                    isGridExpanded = isStyleGridExpanded,
                    previewWidth = pillWidth,
                    previewHeight = if (isCompactCorridor) 40.dp else 44.dp,
                    modifier = Modifier.fillMaxWidth()
                )
                PillDivider()
            }

            if (onOpenLayers != null) {
                val layersCd = stringResource(R.string.map_control_layers_cd)
                val layersBg = when {
                    isLayersExpanded -> HorizonColors.Cyan.copy(alpha = 0.22f)
                    hasActiveOverlays -> HorizonColors.Emerald.copy(alpha = 0.16f)
                    else -> androidx.compose.ui.graphics.Color.Transparent
                }
                val layersTint = when {
                    isLayersExpanded -> HorizonColors.Cyan
                    hasActiveOverlays -> HorizonColors.Emerald
                    else -> HorizonColors.textMain
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(buttonHeight)
                        .background(layersBg)
                        .clickable(onClick = onOpenLayers)
                        .semantics { contentDescription = layersCd }
                        .testTag("map_control_layers"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Layers,
                        contentDescription = layersCd,
                        tint = layersTint,
                        modifier = Modifier.size(iconSize)
                    )
                }
                PillDivider()
            }

            // 1. Zoom In (+)
            val zoomInCd = stringResource(R.string.map_control_zoom_in_cd)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(buttonHeight)
                    .clickable(onClick = onZoomIn)
                    .semantics { contentDescription = zoomInCd }
                    .testTag("map_control_zoom_in"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = zoomInCd,
                    tint = HorizonColors.textMain,
                    modifier = Modifier.size(iconSize)
                )
            }

            PillDivider()

            // 2. Live Zoom Level Readout
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(HorizonColors.surfaceWell)
                    .padding(vertical = if (isCompactCorridor) 3.dp else 4.dp)
                    .testTag("map_control_zoom_readout"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Z$zoomLevelInt",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelSmall.tnum(),
                    color = if (isHighDetailLidarZoom) HorizonColors.Emerald else HorizonColors.textSub,
                    maxLines = 1
                )
            }

            PillDivider()

            // 3. Zoom Out (-)
            val zoomOutCd = stringResource(R.string.map_control_zoom_out_cd)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(buttonHeight)
                    .clickable(onClick = onZoomOut)
                    .semantics { contentDescription = zoomOutCd }
                    .testTag("map_control_zoom_out"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Remove,
                    contentDescription = zoomOutCd,
                    tint = TextPrimary,
                    modifier = Modifier.size(iconSize)
                )
            }

            PillDivider()

            // 4. Dynamic Compass / Reset North
            val compassCd = stringResource(R.string.map_control_compass_cd)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(buttonHeight)
                    .clickable(onClick = onResetNorth)
                    .semantics { contentDescription = compassCd }
                    .testTag("map_control_compass_reset"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Navigation,
                    contentDescription = compassCd,
                    tint = if (isRotatedOffNorth) HorizonColors.Amber else HorizonColors.Cyan,
                    modifier = Modifier
                        .size(if (isCompactCorridor) 15.dp else 16.dp)
                        .graphicsLayer { rotationZ = animatedCompassRotation }
                )
            }

            PillDivider()

            // 5. Center on Node / GPS (3-state tactical follow)
            val centerCd = when (cameraFollowMode) {
                CameraFollowMode.FREE_PAN -> stringResource(R.string.camera_follow_free_cd)
                CameraFollowMode.FOLLOW_NORTH_UP -> stringResource(R.string.camera_follow_north_cd)
                CameraFollowMode.DRIVE_COURSE_UP -> stringResource(R.string.camera_follow_course_cd)
            }
            val centerBgColor = when (cameraFollowMode) {
                CameraFollowMode.FREE_PAN -> androidx.compose.ui.graphics.Color.Transparent
                CameraFollowMode.FOLLOW_NORTH_UP -> HorizonColors.Cyan.copy(alpha = 0.22f)
                CameraFollowMode.DRIVE_COURSE_UP -> HorizonColors.Emerald.copy(alpha = 0.24f)
            }
            val centerIcon = if (cameraFollowMode == CameraFollowMode.DRIVE_COURSE_UP) {
                Icons.Rounded.Navigation
            } else {
                Icons.Rounded.MyLocation
            }
            val centerTint = when (cameraFollowMode) {
                CameraFollowMode.FREE_PAN -> HorizonColors.Emerald
                CameraFollowMode.FOLLOW_NORTH_UP -> HorizonColors.Cyan
                CameraFollowMode.DRIVE_COURSE_UP -> HorizonColors.Emerald
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(buttonHeight)
                    .background(centerBgColor)
                    .clickable(onClick = onCenterGps)
                    .semantics { contentDescription = centerCd }
                    .testTag("map_control_center_gps"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = centerIcon,
                    contentDescription = centerCd,
                    tint = centerTint,
                    modifier = Modifier.size(if (isCompactCorridor) 15.dp else 17.dp)
                )
            }
        }
    }
}

@Composable
private fun PillDivider() {
    HorizontalDivider(
        thickness = 1.dp,
        color = HorizonColors.BorderHairline.copy(alpha = 0.85f)
    )
}
