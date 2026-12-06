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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import us.lemesh.nodedb.data.BleSyncUiState
import us.lemesh.nodedb.data.CongestionTier
import us.lemesh.nodedb.data.LoraBenchConfig
import us.lemesh.nodedb.data.LoraBenchEngine
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.NodeMultiSampleAverages
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.formatMetricAnnotatedString
import us.lemesh.nodedb.ui.theme.tnum
import java.util.Locale

@Composable
fun TechRegionalChannelAdvisorCard(
    allNodes: List<MeshNode>,
    loraBenchConfig: LoraBenchConfig,
    packVoltage: Double,
    bleSyncState: BleSyncUiState?,
    @Suppress("UNUSED_PARAMETER")
    onApplyMediumFastProfile: () -> Unit = {},
    nowProvider: () -> Long = System::currentTimeMillis,
    node1hAveragesByNum: Map<Int, NodeMultiSampleAverages> = emptyMap(),
    modifier: Modifier = Modifier
) {
    val benchResult = remember(loraBenchConfig, packVoltage) {
        LoraBenchEngine.evaluate(loraBenchConfig, packVoltage = packVoltage)
    }
    val summary = remember(allNodes, benchResult, bleSyncState, node1hAveragesByNum) {
        LoraBenchEngine.evaluateRegionalChannelLoad(
            allNodes = allNodes,
            benchResult = benchResult,
            bleSyncState = bleSyncState,
            nowMs = nowProvider(),
            node1hAveragesByNum = node1hAveragesByNum
        )
    }

    val palette = LocalTacticalPalette.current
    val tierColor = when (summary.congestionTier) {
        CongestionTier.OPTIMAL -> HorizonColors.snrStrong
        CongestionTier.ELEVATED -> HorizonColors.snrMarginal
        CongestionTier.SATURATED -> HorizonColors.snrWeak
    }

    TacticalStatusCard(
        statusBarColor = tierColor,
        modifier = modifier
            .fillMaxWidth()
            .testTag("tech_regional_channel_advisor_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = HorizonColors.snrMarginal,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.tech_chutil_advisor_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    color = tierColor.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, tierColor.copy(alpha = 0.7f)),
                    modifier = Modifier.testTag("tech_chutil_tier_badge")
                ) {
                    Text(
                        text = summary.congestionTier.label,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = tierColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // 4-metric Regional Spectrum Summary Strip (2x2 grid for clean narrow phone wrap)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val latestNetChUtil = summary.latestActiveChUtilPct ?: summary.networkAvgChUtilPct
                    val rollingAvgChUtil = summary.rolling1hAvgChUtilPct ?: summary.networkAvgChUtilPct
                    val latestAirTx = summary.latestActiveAirUtilTxPct ?: summary.networkAvgAirUtilTxPct
                    val netAvgSub = buildString {
                        if (rollingAvgChUtil != null) {
                            append(String.format(Locale.US, "1h Avg %.1f%%", rollingAvgChUtil))
                            if (latestAirTx != null) {
                                append(String.format(Locale.US, " • AirTX %.1f%%", latestAirTx))
                            }
                        } else if (latestAirTx != null) {
                            append(String.format(Locale.US, "AirTX %.1f%%", latestAirTx))
                        } else {
                            append("No 1h ChUtil telemetry")
                        }
                    }
                    ChannelAdvisorKpiTile(
                        label = "LATEST NETWORK CHUTIL",
                        value = latestNetChUtil?.let {
                            String.format(Locale.US, "%.1f%%", it)
                        } ?: "--",
                        detail = netAvgSub,
                        accentColor = tierColor,
                        testTag = "tech_chutil_kpi_avg",
                        modifier = Modifier.weight(1f)
                    )
                    val peakAvg1h = summary.rolling1hPeakNodeAvgChUtilPct
                    val peakSub = summary.peakNodeName?.let { name ->
                        val avgStr = peakAvg1h?.let { String.format(Locale.US, " • 1h Avg %.1f%%", it) } ?: ""
                        val airStr = summary.peakNodeAirUtilTxPct?.let {
                            String.format(Locale.US, " • Tx %.1f%%", it)
                        } ?: ""
                        "$name$avgStr$airStr"
                    } ?: "No 60m reports"
                    ChannelAdvisorKpiTile(
                        label = "PEAK NODE CHUTIL",
                        value = summary.peakNodeChUtilPct?.let {
                            String.format(Locale.US, "%.1f%%", it)
                        } ?: "--",
                        detail = peakSub,
                        accentColor = HorizonColors.snrMarginal,
                        testTag = "tech_chutil_kpi_peak",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ChannelAdvisorKpiTile(
                        label = "REPORTING NODES (60M)",
                        value = summary.reportingNodeCountLastHour.toString(),
                        detail = "${summary.highLoadRouterCount} routers > 25%",
                        accentColor = HorizonColors.accent,
                        testTag = "tech_chutil_kpi_nodes",
                        modifier = Modifier.weight(1f)
                    )
                    ChannelAdvisorKpiTile(
                        label = "PROJECTED OCCUPANCY",
                        value = String.format(Locale.US, "%.1f%%", summary.projectedOccupancyPct),
                        detail = String.format(
                            Locale.US,
                            "Live + %.2f%% bench duty",
                            summary.modeledNodeDutyPct
                        ),
                        accentColor = tierColor,
                        testTag = "tech_chutil_kpi_projected",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Surface(
                color = tierColor.copy(alpha = 0.12f),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, tierColor.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tech_chutil_diagnostic_banner")
            ) {
                Text(
                    text = summary.diagnosticMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textPrimary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }

            if (summary.shouldSuggestMediumFast) {
                Surface(
                    color = HorizonColors.snrMarginal.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, HorizonColors.snrMarginal.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tech_chutil_advisory_note")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = HorizonColors.snrMarginal,
                            modifier = Modifier.size(16.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(R.string.tech_chutil_advisory_note_title),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = HorizonColors.snrMarginal
                            )
                            Text(
                                text = stringResource(R.string.tech_chutil_advisory_note_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelAdvisorKpiTile(
    label: String,
    value: String,
    detail: String,
    accentColor: Color,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    MetricWell(
        modifier = modifier.testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 9.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = formatMetricAnnotatedString(
                    text = value,
                    unitColor = palette.textUnitSuffix,
                    unitFontSize = 12.sp
                ),
                style = MaterialTheme.typography.titleMedium.tnum(),
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = formatMetricAnnotatedString(
                    text = detail,
                    unitColor = palette.textUnitSuffix
                ),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp).tnum(),
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
