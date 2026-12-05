package us.lemesh.nodedb.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.DecodedTraceroute
import us.lemesh.nodedb.data.MeshGeoUtils
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.RangeTestState
import us.lemesh.nodedb.data.SurveyTrailPoint
import us.lemesh.nodedb.data.SurveyTrailState
import us.lemesh.nodedb.data.TimeUtils
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.NodeMultiHopSky
import us.lemesh.nodedb.ui.theme.NodeSelfAmber
import us.lemesh.nodedb.ui.theme.formatMetricAnnotatedString
import us.lemesh.nodedb.ui.theme.tnum
import java.util.Locale

internal fun computeSurveyTrailDistanceKm(points: List<SurveyTrailPoint>): Double {
    if (points.size < 2) return 0.0
    var sum = 0.0
    for (i in 1 until points.size) {
        sum += MeshGeoUtils.haversineKm(
            points[i - 1].latitude,
            points[i - 1].longitude,
            points[i].latitude,
            points[i].longitude
        )
    }
    return sum
}

@Composable
internal fun MeshTraceAndBreadcrumbSummaryCard(
    activeTraceroute: DecodedTraceroute?,
    tracerouteHistoryCount: Int,
    allNodes: List<MeshNode>,
    selfNode: MeshNode?,
    surveyTrailState: SurveyTrailState,
    rangeTestState: RangeTestState,
    onFitTracerouteOnMap: () -> Unit,
    onExportTracerouteCard: () -> Unit,
    onClearActiveTraceroute: () -> Unit,
    onOpenTracerouteHistory: () -> Unit,
    onClearDriveTestTrail: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    val trailPoints = surveyTrailState.points
    val trailDistanceKm = remember(trailPoints) { computeSurveyTrailDistanceKm(trailPoints) }
    val statusStripeColor = when {
        rangeTestState.isActive -> HorizonColors.Crimson
        activeTraceroute != null -> if (activeTraceroute.hasReturnPath) HorizonColors.Emerald else HorizonColors.Amber
        surveyTrailState.isRecording -> HorizonColors.Emerald
        else -> HorizonColors.Cyan
    }

    TacticalStatusCard(
        statusBarColor = statusStripeColor,
        updateKey = Triple(
            activeTraceroute?.packetId,
            trailPoints.size,
            rangeTestState.isActive
        ),
        identityKey = "mesh_dock_trace_gps_summary",
        updateAccentColor = statusStripeColor,
        modifier = modifier
            .fillMaxWidth()
            .testTag("mesh_dock_trace_gps_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Route,
                        contentDescription = null,
                        tint = statusStripeColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.mesh_dock_trace_gps_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val stateLabel = when {
                    rangeTestState.isActive -> "RANGE TX"
                    surveyTrailState.isRecording -> "REC"
                    activeTraceroute != null -> if (activeTraceroute.hasReturnPath) "2-WAY" else "PARTIAL"
                    else -> "READY"
                }
                Surface(
                    color = statusStripeColor.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, statusStripeColor.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = stateLabel,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = statusStripeColor,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            if (activeTraceroute != null) {
                val targetLabel = remember(activeTraceroute.responderNodeNum, allNodes, selfNode) {
                    formatTracerouteNodeShortName(activeTraceroute.responderNodeNum, allNodes, selfNode)
                }
                val originLabel = remember(activeTraceroute.requesterNodeNum, allNodes, selfNode) {
                    formatTracerouteNodeShortName(activeTraceroute.requesterNodeNum, allNodes, selfNode)
                }
                val fwdHops = activeTraceroute.forwardHops.size
                val retHops = activeTraceroute.returnHops.size
                Surface(
                    color = palette.level2MetricWell,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, palette.wellBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = formatMetricAnnotatedString(
                                "$originLabel ↔ $targetLabel • $fwdHops Fwd / $retHops Ret",
                                unitColor = palette.textUnitSuffix
                            ),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.labelMedium.tnum(),
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onFitTracerouteOnMap,
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                border = BorderStroke(1.dp, HorizonColors.Cyan.copy(alpha = 0.7f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = HorizonColors.Cyan),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("mesh_dock_trace_full_map_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Map,
                                    contentDescription = stringResource(R.string.mesh_dock_action_full_map),
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.mesh_dock_action_full_map),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    maxLines = 1
                                )
                            }
                            OutlinedButton(
                                onClick = onExportTracerouteCard,
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                border = BorderStroke(1.dp, HorizonColors.Emerald.copy(alpha = 0.7f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = HorizonColors.Emerald),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("mesh_dock_trace_export_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = stringResource(R.string.traceroute_export_card_cd),
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            OutlinedButton(
                                onClick = onClearActiveTraceroute,
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                border = BorderStroke(1.dp, palette.wellBorder),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.textSecondary),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("mesh_dock_trace_clear_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.traceroute_clear_cd),
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AnimatedMetricWell(
                        label = stringResource(R.string.mesh_dock_trace_standby),
                        value = stringResource(R.string.traceroute_history_button_fmt, tracerouteHistoryCount),
                        identityKey = "dock_trace_history_well",
                        accentColor = HorizonColors.Cyan,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = onOpenTracerouteHistory,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        border = BorderStroke(1.dp, HorizonColors.Cyan.copy(alpha = 0.65f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = HorizonColors.Cyan),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("mesh_dock_trace_history_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = stringResource(R.string.traceroute_hud_history_cd),
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "History",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = palette.wellBorder.copy(alpha = 0.6f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AnimatedMetricWell(
                    label = stringResource(R.string.layers_drive_test_trail),
                    value = stringResource(R.string.mesh_dock_gps_trail_pts_fmt, trailPoints.size, trailDistanceKm),
                    changeTrigger = trailPoints.size,
                    identityKey = "dock_gps_trail_well",
                    accentColor = if (surveyTrailState.isRecording) HorizonColors.Emerald else HorizonColors.Cyan,
                    icon = Icons.Rounded.MyLocation,
                    modifier = Modifier.weight(1f)
                )
                if (trailPoints.isNotEmpty()) {
                    OutlinedButton(
                        onClick = onClearDriveTestTrail,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        border = BorderStroke(1.dp, HorizonColors.Amber.copy(alpha = 0.65f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = HorizonColors.Amber),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("mesh_dock_clear_trail_button")
                    ) {
                        Text(
                            text = stringResource(R.string.layers_clear_short),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun UnfoldedMeshDockNodeCard(
    node: MeshNode,
    referenceOrigin: DirectoryReferenceOrigin?,
    effectiveLastHeardMs: Long,
    nowMs: Long,
    isSelected: Boolean,
    isViewshedTx: Boolean,
    isViewshedRx: Boolean,
    onSetTx: () -> Unit,
    onSetRx: () -> Unit,
    onInspect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    val statusColor = when {
        isSelected -> HorizonColors.Cyan
        node.isSelf -> NodeSelfAmber
        effectiveLastHeardMs > 0L -> TimeUtils.lastHeardStatusColor(effectiveLastHeardMs, nowMs)
        else -> NodeMultiHopSky
    }
    val distanceBearing = remember(node.latitude, node.longitude, referenceOrigin) {
        computeNodeDistanceAndBearing(node, referenceOrigin)
    }
    val distSummary = if (node.hasValidGps) {
        formatDirectoryDistanceBearing(distanceBearing)
    } else {
        stringResource(R.string.dock_telemetry_no_fix)
    }
    val hopsLabel = when {
        node.isSelf -> "SELF"
        node.hopsAway == 0 -> "DIRECT"
        node.hopsAway != null -> "${node.hopsAway} HOPS"
        node.viaMqtt -> "MQTT"
        else -> "RF"
    }
    val rfSummary = buildString {
        append(node.snr?.let { String.format(Locale.US, "%+.1f dB", it) } ?: "— dB")
        append(" • ")
        append(node.rssi?.let { "${it} dBm" } ?: "— dBm")
    }
    val canAssignSite = node.hasValidGps && !node.isConfigLocked
    val safeTagId = node.id.ifBlank { node.stableKey }

    TacticalStatusCard(
        statusBarColor = statusColor,
        borderColor = if (isSelected) HorizonColors.Cyan else palette.cardBorder,
        borderWidth = if (isSelected) 2.dp else palette.cardBorderWidth,
        updateKey = listOf(effectiveLastHeardMs, node.snr, node.rssi, node.hopsAway, node.latitude, node.longitude),
        identityKey = node.stableKey,
        updateAccentColor = HorizonColors.Cyan,
        onClick = onInspect,
        modifier = modifier
            .fillMaxWidth()
            .testTag("mesh_dock_node_card_$safeTagId")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = statusColor.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = node.displayShortName,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = statusColor,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = node.displayLongName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = formatMetricAnnotatedString(
                            "$distSummary • $hopsLabel",
                            unitColor = palette.textUnitSuffix
                        ),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        style = MaterialTheme.typography.labelSmall.tnum(),
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = TimeUtils.formatMetricFreshness(effectiveLastHeardMs, nowMs),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    style = MaterialTheme.typography.labelSmall.tnum(),
                    color = statusColor,
                    maxLines = 1
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AnimatedMetricWell(
                    label = "SNR / RSSI",
                    value = rfSummary,
                    changeTrigger = Pair(node.snr, node.rssi),
                    identityKey = "dock_node_rf_${node.stableKey}",
                    accentColor = HorizonColors.Cyan,
                    icon = Icons.Rounded.Sensors,
                    padding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onSetTx,
                    enabled = canAssignSite,
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (isViewshedTx) NodeSelfAmber.copy(alpha = 0.2f) else Color.Transparent,
                        contentColor = NodeSelfAmber
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (canAssignSite) NodeSelfAmber.copy(alpha = if (isViewshedTx) 1f else 0.7f) else palette.wellBorder
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("mesh_dock_set_tx_$safeTagId")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CellTower,
                        contentDescription = stringResource(R.string.mesh_dock_action_set_tx),
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.mesh_dock_action_set_tx),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        maxLines = 1
                    )
                }

                OutlinedButton(
                    onClick = onSetRx,
                    enabled = canAssignSite,
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (isViewshedRx) NodeMultiHopSky.copy(alpha = 0.2f) else Color.Transparent,
                        contentColor = NodeMultiHopSky
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (canAssignSite) NodeMultiHopSky.copy(alpha = if (isViewshedRx) 1f else 0.7f) else palette.wellBorder
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("mesh_dock_set_rx_$safeTagId")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Sensors,
                        contentDescription = stringResource(R.string.mesh_dock_action_set_rx),
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.mesh_dock_action_set_rx),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        maxLines = 1
                    )
                }

                OutlinedButton(
                    onClick = onInspect,
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = HorizonColors.Cyan),
                    border = BorderStroke(1.dp, HorizonColors.Cyan.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("mesh_dock_inspect_$safeTagId")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = stringResource(R.string.mesh_dock_action_inspect),
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.mesh_dock_action_inspect),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
