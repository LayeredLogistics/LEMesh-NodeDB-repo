package us.lemesh.nodedb.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.MeshtasticBleParser
import us.lemesh.nodedb.data.TracerouteRecordEntity
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.HorizonShapes
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.SpaceGroteskFontFamily
import us.lemesh.nodedb.ui.theme.tnum
import java.text.NumberFormat
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TracerouteResultPopupDialog(
    record: TracerouteRecordEntity,
    allNodes: List<MeshNode>,
    selfNode: MeshNode? = null,
    onDismiss: () -> Unit,
    onShowOnFullMap: (TracerouteRecordEntity) -> Unit,
    onExportCard: ((TracerouteRecordEntity) -> Unit)? = null,
    modifier: Modifier = Modifier,
    mapStyle: MapBaseStyle = MapBaseStyle.DARK_TACTICAL,
    fallbackOriginGps: Pair<Double, Double>? = null,
    connectedRadioNodeNum: Long? = null,
    enableLiveBasemapTiles: Boolean = true
) {
    val palette = LocalTacticalPalette.current
    val decoded = remember(record.id, record.packetId, record.hopsJson) {
        record.toDecodedTraceroute()
    }
    val breakdown = remember(
        record,
        decoded,
        allNodes,
        selfNode,
        fallbackOriginGps,
        connectedRadioNodeNum
    ) {
        resolveTraceroutePopupHops(
            record = record,
            decoded = decoded,
            allNodes = allNodes,
            selfNode = selfNode,
            fallbackOriginGps = fallbackOriginGps,
            connectedRadioNodeNum = connectedRadioNodeNum
        )
    }

    val targetNode = remember(record.targetNodeNum, allNodes, selfNode) {
        val uNum = MeshtasticBleParser.unsignedNodeNum(record.targetNodeNum)
        val hex = MeshtasticBleParser.formatNodeId(uNum)
        selfNode?.takeIf {
            (uNum > 0L && it.num == uNum) || it.id.equals(hex, ignoreCase = true)
        } ?: allNodes.firstOrNull {
            (uNum > 0L && it.num == uNum) || it.id.equals(hex, ignoreCase = true)
        }
    }

    val originShort = remember(breakdown.outboundHops, record.requesterNodeNum, allNodes, selfNode) {
        breakdown.outboundHops.firstOrNull()?.shortName?.ifBlank { null }
            ?: formatTracerouteNodeShortName(record.requesterNodeNum, allNodes, selfNode).take(4)
    }
    val targetShort = remember(record.targetShortName, targetNode, record.targetNodeNum) {
        val uNum = MeshtasticBleParser.unsignedNodeNum(record.targetNodeNum)
        record.targetShortName.ifBlank {
            targetNode?.displayShortName ?: MeshtasticBleParser.formatNodeId(uNum).takeLast(4)
        }.take(4)
    }
    val targetLong = remember(record.targetNodeName, targetNode, record.targetNodeNum) {
        val uNum = MeshtasticBleParser.unsignedNodeNum(record.targetNodeNum)
        record.targetNodeName.ifBlank {
            targetNode?.displayLongName ?: MeshtasticBleParser.formatNodeId(uNum)
        }
    }

    val isCompleteRoundTrip = breakdown.isCompleteRoundTrip
    val accentColor = if (isCompleteRoundTrip) HorizonColors.snrStrong else HorizonColors.snrMarginal
    val fwdHopCount = decoded?.forwardHops?.size ?: 0
    val retHopCount = decoded?.returnHops?.size ?: 0
    val hopsMetricText = "$fwdHopCount Out • $retHopCount Back"
    val rttMetricText = record.roundTripMs?.let { ms ->
        "${NumberFormat.getIntegerInstance(Locale.US).format(ms)} ms"
    } ?: "--"
    val weakestSnrText = breakdown.weakestSnrDb?.let { snr ->
        String.format(Locale.US, "%+.1f dB", snr)
    } ?: "--"
    val weakestSnrColor = if (breakdown.weakestSnrDb != null) {
        rememberTracerouteSnrThemeColor(breakdown.weakestSnrDb)
    } else {
        palette.textSecondary
    }

    val distanceLabel = remember(breakdown.totalDistanceMiles, breakdown.totalDistanceKm) {
        val mi = breakdown.totalDistanceMiles
        val km = breakdown.totalDistanceKm
        if (mi != null && km != null) {
            String.format(Locale.US, "%.1f mi • %.1f km", mi, km)
        } else {
            null
        }
    }

    val asymmetricText = remember(
        breakdown.isAsymmetric,
        breakdown.outboundWeakestSnrDb,
        breakdown.returnWeakestSnrDb
    ) {
        if (breakdown.isAsymmetric) {
            val out = breakdown.outboundWeakestSnrDb?.let { String.format(Locale.US, "%+.1f dB", it) } ?: "--"
            val back = breakdown.returnWeakestSnrDb?.let { String.format(Locale.US, "%+.1f dB", it) } ?: "--"
            "$out Out vs $back Back"
        } else {
            null
        }
    }

    // 1,400 ms Signal-Lock Entrance Border-Pop & Halo Animation
    val entranceGlow = remember(record.id, record.packetId, record.timestampMs) { Animatable(1f) }
    val entranceScale = remember(record.id, record.packetId, record.timestampMs) { Animatable(1f) }
    LaunchedEffect(record.id, record.packetId, record.timestampMs) {
        launch {
            entranceGlow.snapTo(1f)
            entranceGlow.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 1400, easing = FastOutSlowInEasing)
            )
        }
        launch {
            entranceScale.snapTo(1f)
            entranceScale.animateTo(
                targetValue = 1.016f,
                animationSpec = tween(durationMillis = 130, easing = FastOutSlowInEasing)
            )
            entranceScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
    }

    val glowProgress = entranceGlow.value.coerceIn(0f, 1f)
    val animatedBorderWidth = lerp(1.5.dp, 3.0.dp, glowProgress)
    val animatedBorderColor = lerp(palette.cardBorder, accentColor, glowProgress)

    HorizonDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        TacticalStatusCard(
            statusBarColor = accentColor,
            shape = HorizonShapes.CardShape,
            borderColor = animatedBorderColor,
            borderWidth = animatedBorderWidth,
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .widthIn(max = 460.dp)
                .semantics { liveFlashProgress = glowProgress }
                .graphicsLayer {
                    scaleX = entranceScale.value
                    scaleY = entranceScale.value
                }
                .drawBehind {
                    if (glowProgress > 0.005f) {
                        val cornerPx = 14.dp.toPx()
                        val pad = 4.dp.toPx()
                        drawRoundRect(
                            color = accentColor.copy(alpha = 0.30f * glowProgress),
                            topLeft = Offset(-pad, -pad),
                            size = Size(size.width + pad * 2f, size.height + pad * 2f),
                            cornerRadius = CornerRadius(cornerPx + pad, cornerPx + pad),
                            style = Stroke(width = 4.dp.toPx())
                        )
                    }
                }
                .testTag("traceroute_result_popup_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Hero Signal-Lock Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PulsingSignalLockBeaconBadge(
                        shortName = targetShort,
                        accentColor = accentColor
                    )

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "$originShort \u21C4 $targetShort",
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Black,
                                fontSize = 18.sp,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            val gradeColor = breakdown.linkGrade.themeColor()
                            Surface(
                                color = gradeColor.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, gradeColor.copy(alpha = 0.78f)),
                                modifier = Modifier.testTag("traceroute_popup_link_grade_pill")
                            ) {
                                Text(
                                    text = breakdown.linkGrade.label,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = gradeColor,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (isCompleteRoundTrip) {
                                    stringResource(R.string.traceroute_popup_title_complete)
                                } else {
                                    stringResource(R.string.traceroute_popup_title_partial)
                                },
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = accentColor,
                                maxLines = 1
                            )
                            Text(
                                text = "\u2022",
                                fontSize = 12.sp,
                                color = palette.textMuted
                            )
                            Text(
                                text = targetLong,
                                style = MaterialTheme.typography.bodyMedium,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (distanceLabel != null || asymmetricText != null) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (distanceLabel != null) {
                                    Text(
                                        text = distanceLabel,
                                        style = MaterialTheme.typography.labelMedium.tnum(),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = HorizonColors.accent,
                                        maxLines = 1,
                                        modifier = Modifier.testTag("traceroute_popup_distance_text")
                                    )
                                }
                                if (asymmetricText != null) {
                                    Surface(
                                        color = HorizonColors.snrMarginal.copy(alpha = 0.16f),
                                        shape = RoundedCornerShape(6.dp),
                                        border = BorderStroke(1.dp, HorizonColors.snrMarginal.copy(alpha = 0.78f)),
                                        modifier = Modifier.testTag("traceroute_popup_asymmetric_badge")
                                    ) {
                                        Text(
                                            text = "${stringResource(R.string.traceroute_popup_asymmetric_badge)} \u2022 $asymmetricText",
                                            style = MaterialTheme.typography.labelSmall.tnum(),
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = HorizonColors.snrMarginal,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("traceroute_popup_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.traceroute_popup_close_cd),
                            tint = palette.textSecondary
                        )
                    }
                }

                // 3-Metric Summary Row
                TacticalMetricRow(spacing = 8.dp) {
                    TracerouteSummaryMetricWell(
                        label = stringResource(R.string.traceroute_popup_metric_total_hops),
                        value = hopsMetricText,
                        valueColor = palette.textPrimary,
                        modifier = Modifier.weight(1.1f)
                    )
                    TracerouteSummaryMetricWell(
                        label = stringResource(R.string.traceroute_popup_metric_round_trip),
                        value = rttMetricText,
                        valueColor = HorizonColors.accent,
                        modifier = Modifier.weight(0.95f)
                    )
                    TracerouteSummaryMetricWell(
                        label = stringResource(R.string.traceroute_popup_metric_weakest_link),
                        value = weakestSnrText,
                        valueColor = weakestSnrColor,
                        modifier = Modifier.weight(0.95f)
                    )
                }

                // 188.dp Live Basemap Snapshot Mini-Map Tile
                TracerouteMiniMapTile(
                    hops = breakdown.allMiniMapHops,
                    isCompleteRoundTrip = isCompleteRoundTrip,
                    mapStyle = mapStyle,
                    unlocatedRelayIds = breakdown.unlocatedRelayIds,
                    enableLiveBasemapTiles = enableLiveBasemapTiles,
                    modifier = Modifier.fillMaxWidth()
                )

                // Scrollable Hop-by-Hop Breakdown with Horizontal SNR Strength Bars
                Surface(
                    color = palette.level2MetricWell,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, palette.wellBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .testTag("traceroute_popup_hop_breakdown"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (breakdown.outboundHops.isNotEmpty()) {
                            Text(
                                text = stringResource(R.string.traceroute_popup_outbound_path),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.6.sp,
                                color = HorizonColors.accent
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                breakdown.outboundHops.forEachIndexed { idx, hop ->
                                    TraceroutePopupHopRow(
                                        hop = hop,
                                        isChainStart = idx == 0,
                                        accentColor = HorizonColors.accent
                                    )
                                }
                            }
                        }

                        if (!record.isComplete &&
                            decoded?.forwardHops.isNullOrEmpty() &&
                            decoded?.returnHops.isNullOrEmpty()
                        ) {
                            Text(
                                text = stringResource(R.string.traceroute_history_no_reply_note),
                                style = MaterialTheme.typography.bodySmall,
                                fontSize = 12.sp,
                                color = HorizonColors.snrMarginal
                            )
                        }

                        if (breakdown.returnHops.isNotEmpty()) {
                            if (breakdown.outboundHops.isNotEmpty()) {
                                HorizontalDivider(color = palette.wellBorder)
                            }
                            Text(
                                text = stringResource(R.string.traceroute_popup_return_path),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.6.sp,
                                color = HorizonColors.snrStrong
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                breakdown.returnHops.forEachIndexed { idx, hop ->
                                    TraceroutePopupHopRow(
                                        hop = hop,
                                        isChainStart = idx == 0,
                                        accentColor = HorizonColors.snrStrong
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom Action Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, palette.wellBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = palette.level2MetricWell,
                            contentColor = palette.textPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(0.9f)
                            .heightIn(min = 48.dp)
                            .testTag("traceroute_popup_dismiss_button")
                    ) {
                        Text(
                            text = stringResource(R.string.traceroute_popup_dismiss),
                            fontFamily = SpaceGroteskFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (onExportCard != null) {
                        OutlinedButton(
                            onClick = { onExportCard(record) },
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.5.dp, HorizonColors.snrStrong),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = palette.level2MetricWell,
                                contentColor = HorizonColors.snrStrong
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1.05f)
                                .heightIn(min = 48.dp)
                                .testTag("traceroute_popup_export_card_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.size(4.dp))
                            Text(
                                text = stringResource(R.string.traceroute_popup_export_card),
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Button(
                        onClick = { onShowOnFullMap(record) },
                        enabled = decoded != null,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HorizonColors.accent,
                            contentColor = HorizonColors.onAccent,
                            disabledContainerColor = palette.level2MetricWell,
                            disabledContentColor = palette.textMuted
                        ),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(if (onExportCard != null) 1.15f else 1.35f)
                            .heightIn(min = 48.dp)
                            .testTag("traceroute_popup_show_on_map_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Map,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(4.dp))
                        Text(
                            text = stringResource(
                                if (onExportCard != null) {
                                    R.string.traceroute_popup_full_map
                                } else {
                                    R.string.traceroute_popup_show_on_full_map
                                }
                            ),
                            fontFamily = SpaceGroteskFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PulsingSignalLockBeaconBadge(
    shortName: String,
    accentColor: Color
) {
    val infiniteTransition = rememberInfiniteTransition(label = "signal_lock_beacon")
    val pulseFraction by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "beacon_pulse_fraction"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(52.dp)
            .testTag("traceroute_popup_radar_beacon")
    ) {
        Canvas(modifier = Modifier.size(52.dp)) {
            val maxR = size.minDimension * 0.5f
            val baseR = 19.dp.toPx()
            val expandingR = baseR + (maxR - baseR) * pulseFraction
            drawCircle(
                color = accentColor.copy(alpha = (1f - pulseFraction) * 0.65f),
                radius = expandingR,
                style = Stroke(width = 2.dp.toPx())
            )
            drawCircle(
                color = accentColor.copy(alpha = 0.20f),
                radius = baseR + 2.dp.toPx(),
                style = Stroke(width = 1.dp.toPx())
            )
        }
        Surface(
            color = accentColor.copy(alpha = 0.22f),
            shape = CircleShape,
            border = BorderStroke(1.5.dp, accentColor),
            modifier = Modifier.size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = shortName.take(4),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = accentColor,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun TracerouteSummaryMetricWell(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    MetricWell(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                fontFamily = SpaceGroteskFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            MetricFormattedText(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                color = valueColor,
                unitColor = palette.textUnitSuffix,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun TraceroutePopupHopRow(
    hop: ResolvedTraceHop,
    isChainStart: Boolean,
    accentColor: Color
) {
    val palette = LocalTacticalPalette.current
    val badgeColor = when {
        hop.isOrigin -> HorizonColors.accent
        hop.isTarget -> HorizonColors.snrStrong
        else -> accentColor
    }
    val snrLabel: String
    val snrColor: Color
    when {
        isChainStart -> {
            snrLabel = if (hop.isTarget) {
                hop.shortName
            } else {
                stringResource(R.string.traceroute_popup_origin_badge)
            }
            snrColor = badgeColor
        }
        hop.snrDb != null -> {
            snrLabel = String.format(Locale.US, "%+.1f dB", hop.snrDb)
            snrColor = rememberTracerouteSnrThemeColor(hop.snrDb)
        }
        else -> {
            snrLabel = ""
            snrColor = palette.textSecondary
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            color = badgeColor.copy(alpha = 0.14f),
            shape = RoundedCornerShape(6.dp),
            border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.55f))
        ) {
            Text(
                text = hop.shortName,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = badgeColor,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = hop.longName,
                style = MaterialTheme.typography.bodySmall,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val hex = MeshtasticBleParser.formatNodeId(
                MeshtasticBleParser.unsignedNodeNum(hop.nodeNum)
            ).removePrefix("!").lowercase()
            if (hop.longName.isNotBlank() && !hop.longName.equals(hex, ignoreCase = true) &&
                !hop.longName.equals("!$hex", ignoreCase = true)
            ) {
                Text(
                    text = hex,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    color = palette.textMuted,
                    maxLines = 1
                )
            }
        }

        if (!isChainStart && hop.snrDb != null && hop.snrDb.isFinite()) {
            val snrFraction = ((hop.snrDb + 20f) / 35f).coerceIn(0.06f, 1f)
            Box(
                modifier = Modifier
                    .width(34.dp)
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(palette.level0Backdrop)
                    .testTag("traceroute_hop_snr_bar")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(snrFraction)
                        .fillMaxHeight()
                        .background(snrColor)
                )
            }
        }

        if (snrLabel.isNotBlank()) Surface(
            color = snrColor.copy(alpha = 0.14f),
            shape = RoundedCornerShape(6.dp),
            border = BorderStroke(1.dp, snrColor.copy(alpha = 0.55f))
        ) {
            Text(
                text = snrLabel,
                style = MaterialTheme.typography.labelSmall.tnum(),
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = snrColor,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}
