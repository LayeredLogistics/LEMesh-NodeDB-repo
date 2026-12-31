package us.lemesh.nodedb.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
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
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.MeshtasticBleParser
import us.lemesh.nodedb.data.TracerouteHopLeg
import us.lemesh.nodedb.data.TracerouteRecordEntity
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.HorizonShapes
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.tnum
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val tracerouteHistoryTimeFmt: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MM/dd HH:mm:ss", Locale.US).withZone(ZoneId.systemDefault())

internal fun tracerouteRecordStatusColor(record: TracerouteRecordEntity, decoded: DecodedTraceroute?): Color {
    if (!record.isComplete) return HorizonColors.Crimson
    val allSnrs = buildList {
        decoded?.forwardHops?.mapNotNull { it.snrDb }?.let(::addAll)
        decoded?.returnHops?.mapNotNull { it.snrDb }?.let(::addAll)
    }
    val minSnr = allSnrs.minOrNull()
    return when {
        minSnr == null -> if (record.hasReturnPath) HorizonColors.Emerald else HorizonColors.Amber
        minSnr < -8.0f -> HorizonColors.Crimson
        minSnr <= 2.0f -> HorizonColors.Amber
        else -> HorizonColors.Emerald
    }
}

@Composable
internal fun tracerouteRecordStatusThemeColor(record: TracerouteRecordEntity, decoded: DecodedTraceroute?): Color {
    if (!record.isComplete) return HorizonColors.snrWeak
    val allSnrs = buildList {
        decoded?.forwardHops?.mapNotNull { it.snrDb }?.let(::addAll)
        decoded?.returnHops?.mapNotNull { it.snrDb }?.let(::addAll)
    }
    val minSnr = allSnrs.minOrNull()
    return when {
        minSnr == null -> if (record.hasReturnPath) HorizonColors.snrStrong else HorizonColors.snrMarginal
        minSnr < -8.0f -> HorizonColors.snrWeak
        minSnr <= 2.0f -> HorizonColors.snrMarginal
        else -> HorizonColors.snrStrong
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TracerouteHistorySheet(
    records: List<TracerouteRecordEntity>,
    allNodes: List<MeshNode>,
    selfNode: MeshNode? = null,
    onShowOnMap: (TracerouteRecordEntity) -> Unit,
    onDeleteRecord: (Long) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit,
    onExportCard: ((TracerouteRecordEntity) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    HorizonModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.level0Backdrop,
        contentColor = palette.textPrimary,
        dragHandle = null,
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .displayCutoutPadding()
            .testTag("traceroute_history_modal")
    ) {
        TracerouteHistorySheetContent(
            records = records,
            allNodes = allNodes,
            selfNode = selfNode,
            onShowOnMap = onShowOnMap,
            onDeleteRecord = onDeleteRecord,
            onClearAll = onClearAll,
            onDismiss = onDismiss,
            onExportCard = onExportCard
        )
    }
}

@Composable
internal fun TracerouteHistorySheetContent(
    records: List<TracerouteRecordEntity>,
    allNodes: List<MeshNode>,
    selfNode: MeshNode? = null,
    onShowOnMap: (TracerouteRecordEntity) -> Unit,
    onDeleteRecord: (Long) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit,
    onExportCard: ((TracerouteRecordEntity) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .testTag("traceroute_history_content")
    ) {
        Surface(
            color = palette.level3FloatingHud,
            contentColor = palette.textPrimary,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Route,
                    contentDescription = null,
                    tint = HorizonColors.accent,
                    modifier = Modifier.size(20.dp)
                )
                us.lemesh.nodedb.ui.theme.HorizonSectionHeader(
                    title = stringResource(R.string.traceroute_history_title),
                    subtitle = "Saved paths, hop counts, and weakest SNR",
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    color = palette.level2MetricWell,
                    shape = HorizonShapes.ControlShape,
                    border = BorderStroke(1.dp, palette.wellBorder)
                ) {
                    Text(
                        text = records.size.toString(),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelSmall.tnum(),
                        color = HorizonColors.accent,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                if (records.isNotEmpty()) {
                    OutlinedButton(
                        onClick = onClearAll,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        border = BorderStroke(1.dp, HorizonColors.snrWeak.copy(alpha = 0.65f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = HorizonColors.snrWeak.copy(alpha = 0.10f),
                            contentColor = HorizonColors.snrWeak
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("traceroute_history_clear_all")
                    ) {
                        Text(
                            text = stringResource(R.string.traceroute_history_clear_all),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("traceroute_history_close")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.traceroute_history_close_cd),
                        tint = palette.textSecondary
                    )
                }
            }
        }

        HorizontalDivider(thickness = palette.hudBorderWidth, color = palette.hudBorder)

        if (records.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp)
                    .testTag("traceroute_history_empty"),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Route,
                        contentDescription = null,
                        tint = palette.textMuted,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = stringResource(R.string.traceroute_history_empty_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary
                    )
                    Text(
                        text = stringResource(R.string.traceroute_history_empty_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("traceroute_history_list"),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(
                    items = records,
                    key = { if (it.id != 0L) "tr_${it.id}" else "tr_${it.packetId}_${it.timestampMs}" }
                ) { record ->
                    TracerouteHistoryRowCard(
                        record = record,
                        allNodes = allNodes,
                        selfNode = selfNode,
                        onShowOnMap = { onShowOnMap(record) },
                        onExportCard = onExportCard?.let { cb -> { cb(record) } },
                        onDelete = { onDeleteRecord(record.id) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TracerouteHistoryRowCard(
    record: TracerouteRecordEntity,
    allNodes: List<MeshNode>,
    selfNode: MeshNode?,
    onShowOnMap: () -> Unit,
    onExportCard: (() -> Unit)? = null,
    onDelete: () -> Unit
) {
    val palette = LocalTacticalPalette.current
    val decoded = remember(record.id, record.hopsJson) { record.toDecodedTraceroute() }
    val statusColor = tracerouteRecordStatusThemeColor(record, decoded)

    val resolvedTargetNode = remember(record.targetNodeNum, allNodes, selfNode) {
        val uNum = MeshtasticBleParser.unsignedNodeNum(record.targetNodeNum)
        val hex = MeshtasticBleParser.formatNodeId(uNum)
        selfNode?.takeIf {
            (uNum > 0L && it.num == uNum) || it.id.equals(hex, ignoreCase = true)
        } ?: allNodes.firstOrNull {
            (uNum > 0L && it.num == uNum) || it.id.equals(hex, ignoreCase = true)
        }
    }

    val targetShort = record.targetShortName.ifBlank {
        resolvedTargetNode?.displayShortName
            ?: formatTracerouteNodeShortName(record.targetNodeNum, allNodes, selfNode)
    }
    val targetLong = record.targetNodeName.ifBlank {
        resolvedTargetNode?.displayLongName ?: tracerouteNodeHex(record.targetNodeNum)
    }
    val formattedTime = remember(record.timestampMs) {
        tracerouteHistoryTimeFmt.format(Instant.ofEpochMilli(record.timestampMs))
    }
    val rttText = record.roundTripMs?.let { ms ->
        String.format(Locale.US, "%.1fs RTT", ms / 1000.0)
    }

    TacticalStatusCard(
        statusBarColor = statusColor,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("traceroute_history_row_${record.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = statusColor.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(7.dp),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.7f))
                ) {
                    Text(
                        text = targetShort.take(4),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = statusColor,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = targetLong,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = formattedTime,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            style = MaterialTheme.typography.labelSmall.tnum(),
                            color = palette.textSecondary,
                            maxLines = 1
                        )
                        if (rttText != null) {
                            Text(
                                text = "• $rttText",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                style = MaterialTheme.typography.labelSmall.tnum(),
                                color = palette.textSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }

                Surface(
                    color = statusColor.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = if (record.isComplete) {
                            stringResource(R.string.traceroute_status_complete)
                        } else {
                            stringResource(R.string.traceroute_status_timed_out)
                        },
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = statusColor,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            if (decoded != null && (decoded.forwardHops.isNotEmpty() || decoded.returnHops.isNotEmpty())) {
                MetricWell(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 9.dp, vertical = 7.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (decoded.forwardHops.isNotEmpty()) {
                            HopSequenceSection(
                                prefix = "FWD",
                                hops = decoded.forwardHops,
                                allNodes = allNodes,
                                selfNode = selfNode
                            )
                        }
                        if (decoded.returnHops.isNotEmpty()) {
                            HopSequenceSection(
                                prefix = "RET",
                                hops = decoded.returnHops,
                                allNodes = allNodes,
                                selfNode = selfNode
                            )
                        }
                    }
                }
            } else {
                MetricWell(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.traceroute_history_no_reply_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textMuted,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 8.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val canShowOnMap = record.isComplete && decoded != null
                OutlinedButton(
                    onClick = onShowOnMap,
                    enabled = canShowOnMap,
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    border = BorderStroke(
                        1.dp,
                        if (canShowOnMap) HorizonColors.accent.copy(alpha = 0.75f) else palette.wellBorder
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = HorizonColors.accent.copy(alpha = 0.12f),
                        contentColor = HorizonColors.accent,
                        disabledContainerColor = palette.level2MetricWell,
                        disabledContentColor = palette.textMuted
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("traceroute_history_show_on_map_${record.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Map,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.traceroute_history_show_on_map),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }

                if (onExportCard != null) {
                    IconButton(
                        onClick = onExportCard,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("traceroute_history_export_${record.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = stringResource(R.string.traceroute_export_card_cd),
                            tint = HorizonColors.snrStrong
                        )
                    }
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("traceroute_history_delete_${record.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = stringResource(R.string.traceroute_history_delete_cd),
                        tint = HorizonColors.snrWeak
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HopSequenceSection(
    prefix: String,
    hops: List<TracerouteHopLeg>,
    allNodes: List<MeshNode>,
    selfNode: MeshNode?
) {
    val palette = LocalTacticalPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = prefix,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = palette.textSecondary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            val firstDisplay = resolveTracerouteNodeDisplay(hops.first().fromNodeNum, allNodes, selfNode)
            val firstStop = if (firstDisplay.known) {
                "${firstDisplay.longName} (${firstDisplay.shortName})"
            } else {
                firstDisplay.hexDigits
            }
            Surface(
                color = palette.level1CardSurface,
                shape = RoundedCornerShape(5.dp),
                border = BorderStroke(1.dp, palette.wellBorder)
            ) {
                Text(
                    text = firstStop,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            hops.forEach { hop ->
                val snrColor = rememberTracerouteSnrThemeColor(hop.snrDb)
                val nextDisplay = resolveTracerouteNodeDisplay(hop.toNodeNum, allNodes, selfNode)
                val nextStop = if (nextDisplay.known) {
                    "${nextDisplay.longName} (${nextDisplay.shortName}) ${nextDisplay.hexDigits}"
                } else {
                    nextDisplay.hexDigits
                }
                Surface(
                    color = snrColor.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(5.dp),
                    border = BorderStroke(1.dp, snrColor.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = buildString {
                            append("\u2192 $nextStop")
                            val snr = formatTracerouteSnrText(hop.snrDb)
                            if (snr.isNotBlank()) append(" ($snr)")
                        },
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.labelSmall.tnum(),
                        color = snrColor,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}
