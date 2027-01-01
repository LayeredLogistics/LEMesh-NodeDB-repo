package us.lemesh.nodedb.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.NodeDetailTimeframes
import us.lemesh.nodedb.data.NodeMetricGroup
import us.lemesh.nodedb.data.SeriesStats
import us.lemesh.nodedb.data.TelemetrySampleEntity
import us.lemesh.nodedb.data.TelemetryTimeframe
import us.lemesh.nodedb.data.TemperatureUtils
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import java.util.Locale

private data class DeepDiveSeries(
    val title: String,
    val unitSuffix: String,
    val decimals: Int,
    val points: List<ChartDataPoint>,
    val testTag: String
)

@Composable
fun TelemetryDeepDiveScreen(
    node: MeshNode,
    group: NodeMetricGroup,
    samples: List<TelemetrySampleEntity>,
    timeframe: TelemetryTimeframe,
    onSelectTimeframe: (TelemetryTimeframe) -> Unit,
    onClose: () -> Unit,
    showAdvancedDetails: Boolean = false,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    ImeAwareBackHandler(onBack = onClose)
    val series = remember(group, samples) { deepDiveSeries(group, samples) }

    Surface(
        color = palette.level0Backdrop,
        contentColor = palette.textPrimary,
        modifier = modifier
            .fillMaxSize()
            .testTag("telemetry_deep_dive_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("telemetry_deep_dive_back")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = palette.textPrimary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = group.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary
                    )
                    Text(
                        text = node.displayLongName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NodeDetailTimeframes.forEach { option ->
                    val selected = option == timeframe
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectTimeframe(option) },
                        label = {
                            Text(
                                text = option.label.lowercase(Locale.US),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = palette.level2MetricWell,
                            labelColor = palette.textSecondary,
                            selectedContainerColor = HorizonColors.snrStrong.copy(alpha = 0.22f),
                            selectedLabelColor = HorizonColors.snrStrong
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = palette.wellBorder,
                            selectedBorderColor = HorizonColors.snrStrong.copy(alpha = 0.7f)
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("telemetry_deep_dive_range_${option.label.lowercase(Locale.US)}")
                    )
                }
            }

            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                val twoPane = maxWidth >= 600.dp
                if (twoPane) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1.2f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            series.forEach { item ->
                                ScrubbableTelemetryChartCard(
                                    title = item.title,
                                    points = item.points,
                                    lineColor = HorizonColors.accent,
                                    unitSuffix = item.unitSuffix,
                                    decimals = item.decimals,
                                    emptyLabel = "No history in this range yet.",
                                    testTag = item.testTag
                                )
                            }
                        }
                        Column(
                            modifier = Modifier
                                .weight(0.8f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            series.forEach { item ->
                                DeepDiveStatsCard(item, showAdvancedDetails)
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        series.forEach { item ->
                            ScrubbableTelemetryChartCard(
                                title = item.title,
                                points = item.points,
                                lineColor = HorizonColors.accent,
                                unitSuffix = item.unitSuffix,
                                decimals = item.decimals,
                                emptyLabel = "No history in this range yet.",
                                testTag = item.testTag
                            )
                            DeepDiveStatsCard(item, showAdvancedDetails)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeepDiveStatsCard(
    series: DeepDiveSeries,
    showAdvancedDetails: Boolean
) {
    val palette = LocalTacticalPalette.current
    val stats = SeriesStats.from(series.points.map { it.value })
    Surface(
        color = palette.level1CardSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, palette.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("${series.testTag}_stats")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "${series.title} summary",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary
            )
            Text(
                text = "Min ${formatStat(stats.min, series)}   Avg ${formatStat(stats.avg, series)}   Max ${formatStat(stats.max, series)}",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary
            )
            if (showAdvancedDetails) {
                Text(
                    text = "Samples ${stats.count}",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted
                )
            }
        }
    }
}

class NodeDetailNavState {
    var telemetryAllowNodeSwitch by mutableStateOf(true)
    var deepDiveNode by mutableStateOf<MeshNode?>(null)
    var deepDiveGroupId by mutableStateOf<String?>(null)

    fun openDeepDive(node: MeshNode, group: NodeMetricGroup) {
        deepDiveNode = node
        deepDiveGroupId = group.id
    }

    fun closeDeepDive() {
        deepDiveNode = null
        deepDiveGroupId = null
    }
}

@Composable
fun TelemetryDeepDiveHost(
    node: MeshNode,
    group: NodeMetricGroup,
    onClose: () -> Unit
) {
    var timeframe by rememberSaveable(node.stableKey, group.id) {
        mutableStateOf(TelemetryTimeframe.H24)
    }
    val samples = rememberMergedNodeTelemetryHistory(node, timeframe)
    val showAdvanced = rememberPublicExperienceController().state.showAdvancedDetails
    TelemetryDeepDiveScreen(
        node = node,
        group = group,
        samples = samples,
        timeframe = timeframe,
        onSelectTimeframe = { timeframe = it },
        onClose = onClose,
        showAdvancedDetails = showAdvanced
    )
}

private fun formatStat(value: Float?, series: DeepDiveSeries): String {
    if (value == null) return "—"
    return String.format(Locale.US, "%.${series.decimals}f%s", value, series.unitSuffix)
}

private fun deepDiveSeries(
    group: NodeMetricGroup,
    samples: List<TelemetrySampleEntity>
): List<DeepDiveSeries> = when (group) {
    NodeMetricGroup.RF_LINK -> listOf(
        DeepDiveSeries(
            title = "Signal quality",
            unitSuffix = " dB",
            decimals = 1,
            points = samples.mapNotNull { sample ->
                sample.rxSnr?.let { ChartDataPoint(sample.timestampMs, it) }
            },
            testTag = "deep_dive_chart_snr"
        ),
        DeepDiveSeries(
            title = "Received strength",
            unitSuffix = " dBm",
            decimals = 0,
            points = samples.mapNotNull { sample ->
                sample.rxRssi?.let { ChartDataPoint(sample.timestampMs, it.toFloat()) }
            },
            testTag = "deep_dive_chart_rssi"
        )
    )
    NodeMetricGroup.POWER -> listOf(
        DeepDiveSeries(
            title = "Battery",
            unitSuffix = "%",
            decimals = 0,
            points = samples.mapNotNull { sample ->
                sample.batteryLevel?.takeIf { it in 0..100 }?.let {
                    ChartDataPoint(sample.timestampMs, it.toFloat())
                }
            },
            testTag = "deep_dive_chart_battery"
        ),
        DeepDiveSeries(
            title = "Voltage",
            unitSuffix = " V",
            decimals = 2,
            points = samples.mapNotNull { sample ->
                sample.voltage?.let { ChartDataPoint(sample.timestampMs, it) }
            },
            testTag = "deep_dive_chart_voltage"
        )
    )
    NodeMetricGroup.ENVIRONMENT -> listOf(
        DeepDiveSeries(
            title = "Temperature",
            unitSuffix = "°F",
            decimals = 1,
            points = samples.mapNotNull { sample ->
                sample.temperatureCelsius?.let {
                    ChartDataPoint(sample.timestampMs, TemperatureUtils.celsiusToFahrenheit(it))
                }
            },
            testTag = "deep_dive_chart_temp"
        ),
        DeepDiveSeries(
            title = "Humidity",
            unitSuffix = "%",
            decimals = 0,
            points = samples.mapNotNull { sample ->
                sample.relativeHumidity?.let { ChartDataPoint(sample.timestampMs, it) }
            },
            testTag = "deep_dive_chart_humidity"
        ),
        DeepDiveSeries(
            title = "Pressure",
            unitSuffix = " hPa",
            decimals = 1,
            points = samples.mapNotNull { sample ->
                sample.barometricPressure?.let { ChartDataPoint(sample.timestampMs, it) }
            },
            testTag = "deep_dive_chart_pressure"
        )
    )
    NodeMetricGroup.AIRTIME -> listOf(
        DeepDiveSeries(
            title = "Channel use",
            unitSuffix = "%",
            decimals = 1,
            points = samples.mapNotNull { sample ->
                sample.channelUtilization?.let { ChartDataPoint(sample.timestampMs, it) }
            },
            testTag = "deep_dive_chart_chutil"
        ),
        DeepDiveSeries(
            title = "Transmit airtime",
            unitSuffix = "%",
            decimals = 1,
            points = samples.mapNotNull { sample ->
                sample.airUtilTx?.let { ChartDataPoint(sample.timestampMs, it) }
            },
            testTag = "deep_dive_chart_airutil"
        )
    )
}
