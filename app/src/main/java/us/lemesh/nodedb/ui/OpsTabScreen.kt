package us.lemesh.nodedb.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.SignalCellularConnectedNoInternet0Bar
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WifiTetheringError
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.BleSyncUiState
import us.lemesh.nodedb.data.DriveTestPingInterval
import us.lemesh.nodedb.data.LivePacketEvent
import us.lemesh.nodedb.data.LiveTravelTelemetry
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.NodeTriageAlert
import us.lemesh.nodedb.data.NodeTriageEvaluator
import us.lemesh.nodedb.data.NodeVoltageSampleRow
import us.lemesh.nodedb.data.RfBenchStressState
import us.lemesh.nodedb.data.SurveyTrailPoint
import us.lemesh.nodedb.data.SurveyTrailState
import us.lemesh.nodedb.data.TriageCategory
import us.lemesh.nodedb.data.TriageFilter
import us.lemesh.nodedb.data.TriageSeverity
import us.lemesh.nodedb.ui.theme.HorizonDimens
import us.lemesh.nodedb.ui.theme.HorizonTheme
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.tnum

/**
 * Dedicated 5th Navigation Tab ("Ops"):
 * 1) Node Triage & Solar Watch
 * 2) Drive-Test Range Logger
 * 3) RF Bench Ping Stress Test
 */
@Composable
fun OpsTabScreen(
    allNodes: List<MeshNode>,
    bleSyncState: BleSyncUiState,
    voltageHistory6hByNodeNum: Map<Int, List<NodeVoltageSampleRow>> = emptyMap(),
    bleLiveNodeLastHeardMs: Map<Int, Long> = emptyMap(),
    surveyTrailState: SurveyTrailState = SurveyTrailState(),
    liveTravelTelemetry: LiveTravelTelemetry = LiveTravelTelemetry(),
    packetFirehose: List<LivePacketEvent> = emptyList(),
    driveTestPingInterval: DriveTestPingInterval = DriveTestPingInterval.PASSIVE,
    onToggleDriveTest: () -> Unit = {},
    onSelectDriveTestTargetNodeNum: (Long?) -> Unit = {},
    onToggleDriveTestPlotOnMap: (Boolean) -> Unit = {},
    onSelectDriveTestPingInterval: (DriveTestPingInterval) -> Unit = {},
    onClearDriveTestTrail: () -> Unit = {},
    onExportDriveTestCsvOverride: ((String, List<SurveyTrailPoint>) -> Unit)? = null,
    rfBenchStressState: RfBenchStressState = RfBenchStressState(),
    preselectedBenchTargetNodeNum: Long? = null,
    onSelectRfBenchTargetNode: (Long?) -> Unit = {},
    onSelectRfBenchBurstCount: (Int) -> Unit = {},
    onStartRfBenchBurstTest: () -> Unit = {},
    onAbortRfBenchBurstTest: () -> Unit = {},
    onInspectNode: (MeshNode) -> Unit = {},
    onShowMessage: (String) -> Unit = {},
    topContentPadding: Dp = 0.dp,
    bottomNavInsetPadding: Dp = 0.dp,
    applyTopSystemBarPadding: Boolean = false,
    modifier: Modifier = Modifier
) {
    val horizonColors = HorizonTheme.colors
    var selectedTriageFilter by rememberSaveable { mutableStateOf(TriageFilter.ALL) }

    val allAlerts = remember(allNodes, voltageHistory6hByNodeNum, bleLiveNodeLastHeardMs) {
        NodeTriageEvaluator.evaluate(
            nodes = allNodes,
            voltageHistory6hByNodeNum = voltageHistory6hByNodeNum,
            liveHeardMsByNodeNum = bleLiveNodeLastHeardMs
        )
    }
    val filteredAlerts = remember(allAlerts, selectedTriageFilter) {
        NodeTriageEvaluator.filterAlerts(allAlerts, selectedTriageFilter)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(horizonColors.backdrop)
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .then(
                if (applyTopSystemBarPadding) {
                    Modifier
                        .statusBarsPadding()
                        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Top))
                } else {
                    Modifier
                }
            )
            .testTag("ops_tab_screen")
    ) {
        val isWide = maxWidth >= 600.dp
        val effectiveTopPad = topContentPadding + 12.dp
        val effectiveBottomPad = bottomNavInsetPadding + 16.dp

        if (isWide) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .padding(
                        start = 16.dp,
                        end = 16.dp,
                        top = effectiveTopPad,
                        bottom = effectiveBottomPad
                    )
                    .testTag("ops_wide_two_column_grid"),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .testTag("ops_wide_left_column"),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    NodeTriageSection(
                        allAlerts = allAlerts,
                        filteredAlerts = filteredAlerts,
                        selectedFilter = selectedTriageFilter,
                        onSelectFilter = { selectedTriageFilter = it },
                        onInspectNode = onInspectNode
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .testTag("ops_wide_right_column"),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    DriveTestRangeSection(
                        allNodes = allNodes,
                        bleSyncState = bleSyncState,
                        surveyTrailState = surveyTrailState,
                        liveTravelTelemetry = liveTravelTelemetry,
                        packetFirehose = packetFirehose,
                        pingInterval = driveTestPingInterval,
                        onToggleDriveTest = onToggleDriveTest,
                        onSelectTargetNodeNum = onSelectDriveTestTargetNodeNum,
                        onTogglePlotOnMap = onToggleDriveTestPlotOnMap,
                        onSelectPingInterval = onSelectDriveTestPingInterval,
                        onClearTrail = onClearDriveTestTrail,
                        onExportCsvOverride = onExportDriveTestCsvOverride,
                        onShowMessage = onShowMessage
                    )
                    RfBenchStressTestSection(
                        allNodes = allNodes,
                        bleSyncState = bleSyncState,
                        stressState = rfBenchStressState,
                        preselectedTargetNodeNum = preselectedBenchTargetNodeNum,
                        onSelectTargetNode = onSelectRfBenchTargetNode,
                        onSelectBurstCount = onSelectRfBenchBurstCount,
                        onStartBurstTest = onStartRfBenchBurstTest,
                        onAbortBurstTest = onAbortRfBenchBurstTest
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("ops_compact_list"),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = effectiveTopPad,
                    bottom = effectiveBottomPad
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "ops_triage") {
                    NodeTriageSection(
                        allAlerts = allAlerts,
                        filteredAlerts = filteredAlerts,
                        selectedFilter = selectedTriageFilter,
                        onSelectFilter = { selectedTriageFilter = it },
                        onInspectNode = onInspectNode
                    )
                }
                item(key = "ops_drivetest") {
                    DriveTestRangeSection(
                        allNodes = allNodes,
                        bleSyncState = bleSyncState,
                        surveyTrailState = surveyTrailState,
                        liveTravelTelemetry = liveTravelTelemetry,
                        packetFirehose = packetFirehose,
                        pingInterval = driveTestPingInterval,
                        onToggleDriveTest = onToggleDriveTest,
                        onSelectTargetNodeNum = onSelectDriveTestTargetNodeNum,
                        onTogglePlotOnMap = onToggleDriveTestPlotOnMap,
                        onSelectPingInterval = onSelectDriveTestPingInterval,
                        onClearTrail = onClearDriveTestTrail,
                        onExportCsvOverride = onExportDriveTestCsvOverride,
                        onShowMessage = onShowMessage
                    )
                }
                item(key = "ops_bench") {
                    RfBenchStressTestSection(
                        allNodes = allNodes,
                        bleSyncState = bleSyncState,
                        stressState = rfBenchStressState,
                        preselectedTargetNodeNum = preselectedBenchTargetNodeNum,
                        onSelectTargetNode = onSelectRfBenchTargetNode,
                        onSelectBurstCount = onSelectRfBenchBurstCount,
                        onStartBurstTest = onStartRfBenchBurstTest,
                        onAbortBurstTest = onAbortRfBenchBurstTest
                    )
                }
            }
        }
    }
}

@Composable
internal fun NodeTriageSection(
    allAlerts: List<NodeTriageAlert>,
    filteredAlerts: List<NodeTriageAlert>,
    selectedFilter: TriageFilter,
    onSelectFilter: (TriageFilter) -> Unit,
    onInspectNode: (MeshNode) -> Unit,
    modifier: Modifier = Modifier
) {
    val horizonColors = HorizonTheme.colors
    val palette = LocalTacticalPalette.current
    val minFont = HorizonTheme.minFontSp
    val minTouch = HorizonTheme.minTouchTarget

    val criticalCount = remember(allAlerts) { allAlerts.count { it.severity == TriageSeverity.CRITICAL } }
    val statusBadgeColor = when {
        criticalCount > 0 -> horizonColors.snrWeak
        allAlerts.isNotEmpty() -> horizonColors.snrMarginal
        else -> horizonColors.snrStrong
    }

    Surface(
        color = horizonColors.cardSurface,
        contentColor = palette.textPrimary,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, horizonColors.border),
        modifier = modifier
            .fillMaxWidth()
            .testTag("ops_triage_section")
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
                        imageVector = if (allAlerts.isEmpty()) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = statusBadgeColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.ops_triage_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    color = statusBadgeColor.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, statusBadgeColor.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = if (allAlerts.isEmpty()) "NOMINAL" else "${allAlerts.size} ALERTS",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = minFont.sp,
                        fontWeight = FontWeight.Bold,
                        color = statusBadgeColor,
                        style = MaterialTheme.typography.labelSmall.tnum(),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Filter Pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TriageFilter.entries.forEach { filter ->
                    val countForFilter = remember(allAlerts, filter) {
                        NodeTriageEvaluator.filterAlerts(allAlerts, filter).size
                    }
                    val selected = selectedFilter == filter
                    val tag = when (filter) {
                        TriageFilter.ALL -> "triage_filter_all"
                        TriageFilter.POWER_SOLAR -> "triage_filter_power_solar"
                        TriageFilter.SILENT_OFFLINE -> "triage_filter_silent_offline"
                        TriageFilter.WEAK_RF -> "triage_filter_weak_rf"
                    }
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectFilter(filter) },
                        label = {
                            Text(
                                text = if (countForFilter > 0 || filter == TriageFilter.ALL) {
                                    "${filter.label} ($countForFilter)"
                                } else {
                                    filter.label
                                },
                                fontSize = minFont.sp,
                                style = MaterialTheme.typography.labelSmall.tnum(),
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

            when {
                allAlerts.isEmpty() -> {
                    Surface(
                        color = horizonColors.snrStrong.copy(alpha = 0.11f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.5.dp, horizonColors.snrStrong.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("triage_nominal_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = horizonColors.snrStrong,
                                modifier = Modifier.size(24.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = stringResource(R.string.ops_triage_nominal_title),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.textPrimary
                                )
                                Text(
                                    text = stringResource(R.string.ops_triage_nominal_sub),
                                    fontSize = minFont.sp,
                                    color = palette.textSecondary
                                )
                            }
                        }
                    }
                }
                filteredAlerts.isEmpty() -> {
                    Surface(
                        color = horizonColors.recessedWell,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, horizonColors.wellBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("triage_filter_empty_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.ops_triage_filter_empty),
                                fontSize = minFont.sp,
                                color = palette.textSecondary,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = { onSelectFilter(TriageFilter.ALL) },
                                modifier = Modifier.heightIn(min = minTouch)
                            ) {
                                Text(
                                    text = stringResource(R.string.ops_triage_show_all),
                                    fontSize = minFont.sp,
                                    color = horizonColors.accent
                                )
                            }
                        }
                    }
                }
                else -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        filteredAlerts.forEach { alert ->
                            TriageAlertRowCard(
                                alert = alert,
                                onClick = { onInspectNode(alert.node) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TriageAlertRowCard(
    alert: NodeTriageAlert,
    onClick: () -> Unit
) {
    val horizonColors = HorizonTheme.colors
    val palette = LocalTacticalPalette.current
    val minFont = HorizonTheme.minFontSp
    val minTouch = HorizonTheme.minTouchTarget

    val severityColor = if (alert.severity == TriageSeverity.CRITICAL) {
        horizonColors.snrWeak
    } else {
        horizonColors.snrMarginal
    }
    val categoryIcon = when (alert.primaryCategory) {
        TriageCategory.POWER_SOLAR -> Icons.Rounded.BatteryAlert
        TriageCategory.SILENT_OFFLINE -> Icons.Rounded.SignalCellularConnectedNoInternet0Bar
        TriageCategory.WEAK_RF -> Icons.Rounded.WifiTetheringError
    }

    Surface(
        color = horizonColors.recessedWell,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.5.dp, severityColor.copy(alpha = 0.72f)),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = minTouch)
            .liveUpdateFlash(
                updateKey = "${alert.reasons.joinToString("|")}_${alert.voltageV}_${alert.snrDb}_${alert.chUtilPct}",
                accentColor = severityColor,
                cornerRadius = 12.dp,
                identityKey = alert.stableKey,
                baseBorderColor = severityColor.copy(alpha = 0.72f),
                drawBorderStroke = false
            )
            .clickable(onClick = onClick)
            .testTag("triage_alert_row_${alert.node.stableKey}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(34.dp)
                    .background(severityColor, RoundedCornerShape(2.dp))
            )
            Icon(
                imageVector = categoryIcon,
                contentDescription = alert.primaryCategory.label,
                tint = severityColor,
                modifier = Modifier.size(20.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = alert.node.displayShortName,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary
                    )
                    Text(
                        text = alert.node.displayLongName,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                Text(
                    text = alert.reasons.joinToString(" • "),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = minFont.sp,
                    style = MaterialTheme.typography.labelSmall.tnum(),
                    color = severityColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "Inspect node",
                tint = palette.textSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
