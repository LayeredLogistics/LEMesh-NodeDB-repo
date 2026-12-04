package us.lemesh.nodedb.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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

@Composable
fun TracerouteResultPopupDialog(
    record: TracerouteRecordEntity,
    allNodes: List<MeshNode>,
    selfNode: MeshNode? = null,
    onDismiss: () -> Unit,
    onShowOnFullMap: (TracerouteRecordEntity) -> Unit,
    onExportCard: ((TracerouteRecordEntity) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    val decoded = remember(record.id, record.packetId, record.hopsJson) {
        record.toDecodedTraceroute()
    }
    val breakdown = remember(record, decoded, allNodes, selfNode) {
        resolveTraceroutePopupHops(
            record = record,
            decoded = decoded,
            allNodes = allNodes,
            selfNode = selfNode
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
    val accentColor = if (isCompleteRoundTrip) HorizonColors.Emerald else HorizonColors.Amber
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
        tracerouteSnrSemanticColor(breakdown.weakestSnrDb)
    } else {
        palette.textSecondary
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        TacticalStatusCard(
            statusBarColor = accentColor,
            shape = HorizonShapes.CardShape,
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .widthIn(max = 460.dp)
                .testTag("traceroute_result_popup_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Timeline,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = if (isCompleteRoundTrip) {
                                stringResource(R.string.traceroute_popup_title_complete)
                            } else {
                                stringResource(R.string.traceroute_popup_title_partial)
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                color = accentColor.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.72f))
                            ) {
                                Text(
                                    text = targetShort,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accentColor,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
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
                        valueColor = HorizonColors.Cyan,
                        modifier = Modifier.weight(0.95f)
                    )
                    TracerouteSummaryMetricWell(
                        label = stringResource(R.string.traceroute_popup_metric_weakest_link),
                        value = weakestSnrText,
                        valueColor = weakestSnrColor,
                        modifier = Modifier.weight(0.95f)
                    )
                }

                // Mini Map Tile
                TracerouteMiniMapTile(
                    hops = breakdown.allMiniMapHops,
                    isCompleteRoundTrip = isCompleteRoundTrip,
                    modifier = Modifier.fillMaxWidth()
                )

                // Scrollable Hop-by-Hop Breakdown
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
                                color = HorizonColors.Cyan
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                breakdown.outboundHops.forEachIndexed { idx, hop ->
                                    TraceroutePopupHopRow(
                                        hop = hop,
                                        isChainStart = idx == 0,
                                        accentColor = HorizonColors.Cyan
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
                                color = HorizonColors.Amber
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
                                color = HorizonColors.Emerald
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                breakdown.returnHops.forEachIndexed { idx, hop ->
                                    TraceroutePopupHopRow(
                                        hop = hop,
                                        isChainStart = idx == 0,
                                        accentColor = HorizonColors.Emerald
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
                            border = BorderStroke(1.5.dp, HorizonColors.Emerald),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = palette.level2MetricWell,
                                contentColor = HorizonColors.Emerald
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
                            containerColor = HorizonColors.Cyan,
                            contentColor = Color(0xFF070B10),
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
        hop.isOrigin -> HorizonColors.Cyan
        hop.isTarget -> HorizonColors.Emerald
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
            snrColor = tracerouteSnrSemanticColor(hop.snrDb)
        }
        else -> {
            snrLabel = "? dB"
            snrColor = palette.textSecondary
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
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

        Text(
            text = hop.longName,
            style = MaterialTheme.typography.bodySmall,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        Surface(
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
