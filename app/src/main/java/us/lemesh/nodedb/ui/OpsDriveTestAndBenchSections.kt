package us.lemesh.nodedb.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.BleConnectionStatus
import us.lemesh.nodedb.data.BleSyncUiState
import us.lemesh.nodedb.data.DriveTestLiveMetrics
import us.lemesh.nodedb.data.DriveTestLoggerEngine
import us.lemesh.nodedb.data.DriveTestPingInterval
import us.lemesh.nodedb.data.LivePacketEvent
import us.lemesh.nodedb.data.LiveTravelTelemetry
import us.lemesh.nodedb.data.MapExportEngine
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.MeshtasticBleParser
import us.lemesh.nodedb.data.RfBenchProbeSample
import us.lemesh.nodedb.data.RfBenchProbeStatus
import us.lemesh.nodedb.data.RfBenchStressState
import us.lemesh.nodedb.data.RfBenchStressTester
import us.lemesh.nodedb.data.SurveyTrailPoint
import us.lemesh.nodedb.data.SurveyTrailState
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.HorizonTheme
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.tnum
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun DriveTestRangeSection(
    allNodes: List<MeshNode>,
    bleSyncState: BleSyncUiState,
    surveyTrailState: SurveyTrailState,
    liveTravelTelemetry: LiveTravelTelemetry,
    packetFirehose: List<LivePacketEvent>,
    pingInterval: DriveTestPingInterval,
    onToggleDriveTest: () -> Unit,
    onSelectTargetNodeNum: (Long?) -> Unit,
    onTogglePlotOnMap: (Boolean) -> Unit,
    onSelectPingInterval: (DriveTestPingInterval) -> Unit,
    onClearTrail: () -> Unit,
    onExportCsvOverride: ((String, List<SurveyTrailPoint>) -> Unit)? = null,
    onShowMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    val horizonColors = HorizonTheme.colors
    val minFont = HorizonTheme.minFontSp
    val minTouch = HorizonTheme.minTouchTarget
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var showTargetMenu by remember { mutableStateOf(false) }
    var tickMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(surveyTrailState.isRecording, packetFirehose.size) {
        while (true) {
            tickMs = System.currentTimeMillis()
            delay(1_000L)
        }
    }

    val targetCandidates = remember(allNodes, bleSyncState.myNodeNum) {
        val myNum = bleSyncState.myNodeNum
        allNodes
            .filter { node ->
                val nNum = node.resolvedNodeNum()
                !node.isSelf && nNum != null && nNum != myNum && nNum > 0L
            }
            .sortedWith(
                compareByDescending<MeshNode> {
                    val r = it.role?.uppercase(Locale.US).orEmpty()
                    r.contains("ROUTER") || r.contains("REPEATER")
                }.thenByDescending { it.isFavorite }
                    .thenBy { it.displayShortName }
            )
    }

    val selectedTargetNode = remember(targetCandidates, surveyTrailState.targetNodeNumFilter) {
        val target = surveyTrailState.targetNodeNumFilter ?: return@remember null
        targetCandidates.firstOrNull { it.resolvedNodeNum() == target }
    }

    val selectedTargetLabel = remember(selectedTargetNode, surveyTrailState.targetNodeNumFilter) {
        when {
            selectedTargetNode != null -> "${selectedTargetNode.displayShortName} • ${selectedTargetNode.displayLongName}"
            surveyTrailState.targetNodeNumFilter != null -> MeshtasticBleParser.formatNodeId(surveyTrailState.targetNodeNumFilter)
            else -> null
        }
    }

    val metrics: DriveTestLiveMetrics = remember(
        surveyTrailState.points,
        packetFirehose,
        bleSyncState.myNodeNum,
        surveyTrailState.targetNodeNumFilter,
        tickMs
    ) {
        DriveTestLoggerEngine.computeMetrics(
            points = surveyTrailState.points,
            packetFirehose = packetFirehose,
            myNodeNum = bleSyncState.myNodeNum,
            targetNodeNum = surveyTrailState.targetNodeNumFilter,
            nowMs = tickMs
        )
    }

    val gpsStatusText = remember(liveTravelTelemetry) {
        when {
            liveTravelTelemetry.hasValidPosition && liveTravelTelemetry.horizontalAccuracyMeters != null ->
                String.format(Locale.US, "GPS ±%.0fm", liveTravelTelemetry.horizontalAccuracyMeters)
            liveTravelTelemetry.hasValidPosition -> "GPS Fix Ready"
            liveTravelTelemetry.hasLocationPermission -> "Acquiring GPS (<=30m)"
            else -> "GPS Standby"
        }
    }

    Surface(
        color = horizonColors.cardSurface,
        contentColor = palette.textPrimary,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = if (surveyTrailState.isRecording) 1.5.dp else 1.dp,
            color = if (surveyTrailState.isRecording) horizonColors.snrStrong.copy(alpha = 0.75f) else horizonColors.border
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("ops_drivetest_section")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            us.lemesh.nodedb.ui.theme.HorizonSectionHeader(
                title = "Drive test",
                subtitle = if (surveyTrailState.isRecording) "Recording live breadcrumbs" else "Session standby"
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Route,
                        contentDescription = null,
                        tint = if (surveyTrailState.isRecording) horizonColors.snrStrong else horizonColors.accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.ops_drivetest_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    color = horizonColors.recessedWell,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, horizonColors.wellBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GpsFixed,
                            contentDescription = null,
                            tint = if (liveTravelTelemetry.hasValidPosition) horizonColors.snrStrong else palette.textSecondary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = gpsStatusText,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = minFont.sp,
                            style = MaterialTheme.typography.labelSmall.tnum(),
                            color = palette.textSecondary
                        )
                    }
                }
            }

            // Primary Start/Stop + Clear Trail + Target Selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onToggleDriveTest,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (surveyTrailState.isRecording) horizonColors.snrWeak else horizonColors.accent,
                        contentColor = if (surveyTrailState.isRecording) androidx.compose.ui.graphics.Color.White else horizonColors.onAccent
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = minTouch)
                        .testTag("ops_drivetest_toggle_button")
                ) {
                    Icon(
                        imageVector = if (surveyTrailState.isRecording) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(
                            if (surveyTrailState.isRecording) R.string.ops_drivetest_stop else R.string.ops_drivetest_start
                        ),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (surveyTrailState.points.isNotEmpty()) {
                    IconButton(
                        onClick = onClearTrail,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("ops_drivetest_clear_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.ops_drivetest_clear),
                            tint = palette.textSecondary
                        )
                    }
                }
            }

            // Target Beacon/Router Dropdown + Plot on Map + Export CSV
            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { showTargetMenu = true },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, horizonColors.wellBorder),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = minTouch)
                        .testTag("ops_drivetest_target_selector")
                ) {
                    Text(
                        text = "Target: ${selectedTargetLabel ?: stringResource(R.string.ops_drivetest_any_node)}",
                        fontSize = 13.sp,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Rounded.ArrowDropDown,
                        contentDescription = null,
                        tint = palette.textSecondary
                    )
                }
                DropdownMenu(
                    expanded = showTargetMenu,
                    onDismissRequest = { showTargetMenu = false }
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.ops_drivetest_any_node),
                                fontSize = 13.sp,
                                fontWeight = if (surveyTrailState.targetNodeNumFilter == null) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        onClick = {
                            onSelectTargetNodeNum(null)
                            showTargetMenu = false
                        },
                        modifier = Modifier.testTag("ops_drivetest_target_any")
                    )
                    targetCandidates.forEach { candidate ->
                        val cNum = candidate.resolvedNodeNum()
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "${candidate.displayShortName} • ${candidate.displayLongName}",
                                    fontSize = 13.sp
                                )
                            },
                            onClick = {
                                onSelectTargetNodeNum(cNum)
                                showTargetMenu = false
                            },
                            modifier = Modifier.testTag("ops_drivetest_target_option_${candidate.stableKey}")
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = surveyTrailState.plotOnMap,
                    onClick = { onTogglePlotOnMap(!surveyTrailState.plotOnMap) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Layers,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.ops_drivetest_plot_on_map),
                            fontSize = minFont.sp
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = horizonColors.accent.copy(alpha = 0.2f),
                        selectedLabelColor = horizonColors.accent,
                        selectedLeadingIconColor = horizonColors.accent
                    ),
                    modifier = Modifier
                        .heightIn(min = minTouch)
                        .testTag("ops_drivetest_plot_toggle")
                )

                OutlinedButton(
                    onClick = {
                        val targetName = selectedTargetLabel ?: "Any Direct Node"
                        val csvText = DriveTestLoggerEngine.buildCsv(
                            points = surveyTrailState.points,
                            targetLabel = targetName
                        )
                        if (onExportCsvOverride != null) {
                            onExportCsvOverride(csvText, surveyTrailState.points)
                        } else {
                            val fileName = "lemesh_drivetest_${System.currentTimeMillis()}.csv"
                            coroutineScope.launch {
                                MapExportEngine.writeShareCacheFile(
                                    context = context,
                                    fileName = fileName,
                                    bytes = csvText.toByteArray(Charsets.UTF_8)
                                ).onSuccess { uri ->
                                    MapExportEngine.launchShareChooser(
                                        context = context,
                                        uri = uri,
                                        mimeType = "text/csv",
                                        title = "Export Drive-Test CSV"
                                    )
                                }.onFailure {
                                    onShowMessage("Unable to export Drive-Test CSV")
                                }
                            }
                        }
                    },
                    enabled = surveyTrailState.points.isNotEmpty(),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, horizonColors.wellBorder),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .heightIn(min = minTouch)
                        .testTag("ops_drivetest_export_csv_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FileDownload,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.ops_drivetest_export_csv),
                        fontSize = minFont.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Periodic ping selector
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.ops_drivetest_ping_label),
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = minFont.sp,
                    color = palette.textSecondary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DriveTestPingInterval.entries.forEach { option ->
                        val selected = pingInterval == option
                        val tag = when (option) {
                            DriveTestPingInterval.PASSIVE -> "ops_drivetest_ping_passive"
                            DriveTestPingInterval.EVERY_30S -> "ops_drivetest_ping_every_30s"
                            DriveTestPingInterval.EVERY_60S -> "ops_drivetest_ping_every_60s"
                        }
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectPingInterval(option) },
                            label = {
                                Text(
                                    text = option.label,
                                    fontSize = minFont.sp,
                                    maxLines = 1
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = horizonColors.accent.copy(alpha = 0.2f),
                                selectedLabelColor = horizonColors.accent
                            ),
                            modifier = Modifier
                                .heightIn(min = minTouch)
                                .testTag(tag)
                        )
                    }
                }
            }

            // 3-metric live AnimatedMetricWell strip
            val lastRxValue = when {
                metrics.lastRxSnrDb != null && metrics.lastRxRssiDbm != null ->
                    String.format(Locale.US, "%+.1f dB • %d dBm", metrics.lastRxSnrDb, metrics.lastRxRssiDbm)
                metrics.lastRxSnrDb != null ->
                    String.format(Locale.US, "%+.1f dB", metrics.lastRxSnrDb)
                metrics.lastRxRssiDbm != null ->
                    "${metrics.lastRxRssiDbm} dBm"
                else -> "--"
            }
            val lastRxSub = buildString {
                append(metrics.lastRxFromLabel ?: "No packets")
                metrics.lastRxAgeSeconds?.let { age ->
                    append(" • ")
                    append(formatElapsedSeconds(age))
                }
            }
            val bestWorstValue = when {
                metrics.bestSnrDb != null && metrics.worstSnrDb != null ->
                    String.format(Locale.US, "%+.1f / %+.1f dB", metrics.bestSnrDb, metrics.worstSnrDb)
                metrics.bestSnrDb != null ->
                    String.format(Locale.US, "%+.1f dB", metrics.bestSnrDb)
                else -> "--"
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AnimatedMetricWell(
                    label = "Logged",
                    value = "${metrics.loggedPoints} pts",
                    subValue = String.format(Locale.US, "%.2f mi", metrics.distanceMiles),
                    identityKey = "ops_dt_logged",
                    accentColor = horizonColors.accent,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ops_drivetest_metric_logged")
                )
                AnimatedMetricWell(
                    label = "Live Rx",
                    value = lastRxValue,
                    subValue = lastRxSub,
                    changeTrigger = "${metrics.lastRxSnrDb}_${metrics.lastRxRssiDbm}_${metrics.lastRxFromLabel}",
                    identityKey = "ops_dt_live_rx",
                    accentColor = snrColorFor(metrics.lastRxSnrDb),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ops_drivetest_metric_rx")
                )
            }
            AnimatedMetricWell(
                label = "Best / Worst Rx Along Route",
                value = bestWorstValue,
                subValue = if (surveyTrailState.isRecording) "Recording active" else "Session standby",
                identityKey = "ops_dt_best_worst",
                accentColor = snrColorFor(metrics.bestSnrDb),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ops_drivetest_metric_best_worst")
            )
            if (!surveyTrailState.isRecording && metrics.loggedPoints > 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ops_drivetest_session_summary"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    us.lemesh.nodedb.ui.theme.HorizonStatTile(
                        label = "Distance",
                        value = String.format(Locale.US, "%.2f", metrics.distanceMiles),
                        unit = "mi",
                        supporting = String.format(Locale.US, "%.2f km", metrics.distanceKm),
                        modifier = Modifier.weight(1f)
                    )
                    us.lemesh.nodedb.ui.theme.HorizonStatTile(
                        label = "Points",
                        value = metrics.loggedPoints.toString(),
                        supporting = gpsStatusText,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
internal fun RfBenchStressTestSection(
    allNodes: List<MeshNode>,
    bleSyncState: BleSyncUiState,
    stressState: RfBenchStressState,
    preselectedTargetNodeNum: Long? = null,
    onSelectTargetNode: (Long?) -> Unit,
    onSelectBurstCount: (Int) -> Unit,
    onStartBurstTest: () -> Unit,
    onAbortBurstTest: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    val horizonColors = HorizonTheme.colors
    val minFont = HorizonTheme.minFontSp
    val minTouch = HorizonTheme.minTouchTarget
    var showTargetMenu by remember { mutableStateOf(false) }

    val targetCandidates = remember(allNodes, bleSyncState.myNodeNum) {
        val myNum = bleSyncState.myNodeNum
        allNodes
            .filter { node ->
                val nNum = node.resolvedNodeNum()
                !node.isSelf && nNum != null && nNum != myNum && nNum > 0L
            }
            .sortedWith(
                compareByDescending<MeshNode> { it.isFavorite }
                    .thenBy { it.hopsAway ?: Int.MAX_VALUE }
                    .thenBy { it.displayShortName }
            )
    }

    LaunchedEffect(preselectedTargetNodeNum, targetCandidates) {
        if (stressState.targetNodeNum == null) {
            val candidateNum = preselectedTargetNodeNum?.takeIf { it > 0L && it != bleSyncState.myNodeNum }
                ?: targetCandidates.firstOrNull()?.resolvedNodeNum()
            if (candidateNum != null) {
                onSelectTargetNode(candidateNum)
            }
        }
    }

    val effectiveTargetNum = stressState.targetNodeNum
    val selectedTargetNode = remember(targetCandidates, effectiveTargetNum) {
        effectiveTargetNum?.let { t -> targetCandidates.firstOrNull { it.resolvedNodeNum() == t } }
    }
    val selectedTargetLabel = remember(selectedTargetNode, effectiveTargetNum) {
        when {
            selectedTargetNode != null -> "${selectedTargetNode.displayShortName} • ${selectedTargetNode.displayLongName}"
            effectiveTargetNum != null -> MeshtasticBleParser.formatNodeId(effectiveTargetNum)
            else -> null
        }
    }

    Surface(
        color = horizonColors.cardSurface,
        contentColor = palette.textPrimary,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = if (stressState.isRunning) 1.5.dp else 1.dp,
            color = if (stressState.isRunning) horizonColors.accent.copy(alpha = 0.8f) else horizonColors.border
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("ops_bench_section")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NetworkCheck,
                        contentDescription = null,
                        tint = horizonColors.accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.ops_bench_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val bleChipColor = if (bleSyncState.status == BleConnectionStatus.CONNECTED) {
                    horizonColors.snrStrong
                } else {
                    palette.textSecondary
                }
                Text(
                    text = if (bleSyncState.status == BleConnectionStatus.CONNECTED) "BLE READY" else "BLE OFFLINE",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = minFont.sp,
                    fontWeight = FontWeight.Bold,
                    color = bleChipColor
                )
            }

            // Target selector
            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { showTargetMenu = true },
                    enabled = !stressState.isRunning,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, horizonColors.wellBorder),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = minTouch)
                        .testTag("ops_bench_target_selector")
                ) {
                    Text(
                        text = selectedTargetLabel ?: stringResource(R.string.ops_bench_select_target),
                        fontSize = 13.sp,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Rounded.ArrowDropDown,
                        contentDescription = null,
                        tint = palette.textSecondary
                    )
                }
                DropdownMenu(
                    expanded = showTargetMenu,
                    onDismissRequest = { showTargetMenu = false }
                ) {
                    targetCandidates.forEach { candidate ->
                        val cNum = candidate.resolvedNodeNum()
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "${candidate.displayShortName} • ${candidate.displayLongName}",
                                    fontSize = 13.sp
                                )
                            },
                            onClick = {
                                onSelectTargetNode(cNum)
                                showTargetMenu = false
                            },
                            modifier = Modifier.testTag("ops_bench_target_option_${candidate.stableKey}")
                        )
                    }
                }
            }

            // Burst count segmented selector (5, 10, 20)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RfBenchStressTester.ALLOWED_BURST_COUNTS.forEach { count ->
                    val selected = stressState.burstCount == count
                    FilterChip(
                        selected = selected,
                        enabled = !stressState.isRunning,
                        onClick = { onSelectBurstCount(count) },
                        label = {
                            Text(
                                text = "$count probes • 4s",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = minFont.sp,
                                style = MaterialTheme.typography.labelSmall.tnum()
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = horizonColors.accent.copy(alpha = 0.2f),
                            selectedLabelColor = horizonColors.accent
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = minTouch)
                            .testTag("ops_bench_burst_$count")
                    )
                }
            }

            // Run Burst Test + Abort row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onStartBurstTest,
                    enabled = !stressState.isRunning && effectiveTargetNum != null,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = horizonColors.accent,
                        contentColor = horizonColors.onAccent
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = minTouch)
                        .testTag("ops_bench_run_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.ops_bench_run_burst),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = onAbortBurstTest,
                    enabled = stressState.isRunning,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(
                        1.dp,
                        if (stressState.isRunning) horizonColors.snrWeak else horizonColors.wellBorder
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = if (stressState.isRunning) horizonColors.snrWeak else palette.textSecondary
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .heightIn(min = minTouch)
                        .testTag("ops_bench_abort_button")
                ) {
                    Text(
                        text = stringResource(R.string.ops_bench_abort),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            stressState.statusMessage?.let { status ->
                Text(
                    text = status,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = minFont.sp,
                    style = MaterialTheme.typography.labelSmall.tnum(),
                    color = if (stressState.aborted) horizonColors.snrWeak else palette.textSecondary,
                    modifier = Modifier.testTag("ops_bench_status_text")
                )
            }

            // 4-Metric AnimatedMetricWell Grid (2x2)
            val pdrPct = stressState.pdrPct
            val pdrColor = when {
                pdrPct == null -> horizonColors.accent
                pdrPct >= 80f -> horizonColors.snrStrong
                pdrPct >= 50f -> horizonColors.snrMarginal
                else -> horizonColors.snrWeak
            }
            val pdrValue = pdrPct?.let { "${it.roundToInt()}%" } ?: "--"
            val pdrSub = if (stressState.sentCount > 0) {
                "${stressState.ackedCount}/${stressState.completedCount} ACK • ${stressState.droppedCount} drop"
            } else {
                "Ready (${stressState.burstCount} probes)"
            }

            val avgSnrValue = stressState.avgSnrDb?.let {
                String.format(Locale.US, "%+.1f dB", it)
            } ?: "--"
            val snrRangeSub = if (stressState.minSnrDb != null && stressState.maxSnrDb != null) {
                String.format(Locale.US, "Min %+.1f / Max %+.1f", stressState.minSnrDb, stressState.maxSnrDb)
            } else {
                "Awaiting ACKed probes"
            }

            val rttValue = stressState.avgRttMs?.let { "${it} ms" } ?: "--"
            val rttSub = stressState.jitterMs?.let { "Jitter ±${it} ms" } ?: "Round-trip latency"

            val noiseFloorValue = bleSyncState.currentNoiseFloorDbm?.let { "$it dBm" } ?: "--"
            val noiseSub = when {
                bleSyncState.currentNoiseFloorDbm == null -> "Connect radio / LocalStats"
                bleSyncState.isNoiseFloorEstimated -> "Estimated baseline"
                else -> "LocalStats RX floor"
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AnimatedMetricWell(
                        label = "Delivery (PDR)",
                        value = pdrValue,
                        subValue = pdrSub,
                        changeTrigger = "${stressState.ackedCount}_${stressState.droppedCount}",
                        identityKey = "ops_bench_pdr",
                        accentColor = pdrColor,
                        valueColor = pdrColor,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ops_bench_kpi_pdr")
                    )
                    AnimatedMetricWell(
                        label = "SNR Avg",
                        value = avgSnrValue,
                        subValue = snrRangeSub,
                        changeTrigger = stressState.ackedCount,
                        identityKey = "ops_bench_snr",
                        accentColor = snrColorFor(stressState.avgSnrDb),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ops_bench_kpi_snr")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AnimatedMetricWell(
                        label = "RTT Latency",
                        value = rttValue,
                        subValue = rttSub,
                        changeTrigger = stressState.avgRttMs,
                        identityKey = "ops_bench_rtt",
                        accentColor = horizonColors.accent,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ops_bench_kpi_rtt")
                    )
                    AnimatedMetricWell(
                        label = "Noise Floor",
                        value = noiseFloorValue,
                        subValue = noiseSub,
                        identityKey = "ops_bench_noise",
                        accentColor = horizonColors.accent,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ops_bench_kpi_noise")
                    )
                }
            }

            // Rolling 64.dp Canvas Sparkline Bar Chart
            HorizontalDivider(thickness = 1.dp, color = horizonColors.wellBorder)
            RfBenchSparklineBarChart(
                probes = stressState.probes,
                totalSlots = stressState.burstCount,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .testTag("ops_bench_sparkline_canvas")
            )
        }
    }
}

@Composable
internal fun RfBenchSparklineBarChart(
    probes: List<RfBenchProbeSample>,
    totalSlots: Int,
    modifier: Modifier = Modifier
) {
    val horizonColors = HorizonTheme.colors
    val palette = LocalTacticalPalette.current
    val desc = stringResource(R.string.ops_bench_sparkline_desc)
    Surface(
        color = horizonColors.recessedWell,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, horizonColors.wellBorder),
        modifier = modifier.semantics { contentDescription = desc }
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            val slotCount = maxOf(totalSlots, probes.size, 5)
            val gapPx = 6.dp.toPx()
            val barWidth = ((size.width - gapPx * (slotCount - 1)) / slotCount.toFloat()).coerceAtLeast(4f)
            val baselineY = size.height

            // Subtle baseline rule
            drawLine(
                color = palette.wellBorder,
                start = Offset(0f, baselineY - 1f),
                end = Offset(size.width, baselineY - 1f),
                strokeWidth = 1.dp.toPx()
            )

            for (idx in 0 until slotCount) {
                val left = idx * (barWidth + gapPx)
                val probe = probes.getOrNull(idx)
                when {
                    probe == null -> {
                        drawRoundRect(
                            color = palette.wellBorder.copy(alpha = 0.55f),
                            topLeft = Offset(left, baselineY - 4.dp.toPx()),
                            size = Size(barWidth, 4.dp.toPx()),
                            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                        )
                    }
                    probe.status == RfBenchProbeStatus.ACKED -> {
                        val snr = probe.snrDb ?: 0.0
                        val normalized = ((snr + 20.0) / 35.0).toFloat().coerceIn(0.18f, 1f)
                        val barH = (size.height * normalized).coerceAtLeast(8.dp.toPx())
                        val barColor = when {
                            snr > 0.0 -> horizonColors.snrStrong
                            snr >= -10.0 -> horizonColors.snrMarginal
                            else -> horizonColors.snrWeak
                        }
                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset(left, baselineY - barH),
                            size = Size(barWidth, barH),
                            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                        )
                    }
                    probe.status == RfBenchProbeStatus.DROPPED -> {
                        val markerH = (size.height * 0.45f).coerceAtLeast(12.dp.toPx())
                        drawRoundRect(
                            color = horizonColors.snrWeak,
                            topLeft = Offset(left, baselineY - markerH),
                            size = Size(barWidth, markerH),
                            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }
                    else -> {
                        val markerH = (size.height * 0.30f).coerceAtLeast(10.dp.toPx())
                        drawRoundRect(
                            color = horizonColors.accent,
                            topLeft = Offset(left, baselineY - markerH),
                            size = Size(barWidth, markerH),
                            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                            style = Stroke(width = 1.5.dp.toPx())
                        )
                    }
                }
            }
        }
    }
}

private fun MeshNode.resolvedNodeNum(): Long? {
    return num ?: id.trim().removePrefix("!").toLongOrNull(16)
}

@Composable
private fun snrColorFor(snrDb: Double?): androidx.compose.ui.graphics.Color {
    val horizonColors = HorizonTheme.colors
    if (snrDb == null || !snrDb.isFinite()) return horizonColors.accent
    return when {
        snrDb > 0.0 -> horizonColors.snrStrong
        snrDb >= -10.0 -> horizonColors.snrMarginal
        else -> horizonColors.snrWeak
    }
}

private fun formatElapsedSeconds(seconds: Long): String {
    return when {
        seconds < 60L -> "${seconds}s ago"
        seconds < 3600L -> "${seconds / 60L}m ago"
        else -> "${seconds / 3600L}h ago"
    }
}
