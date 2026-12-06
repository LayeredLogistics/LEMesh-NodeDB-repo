package us.lemesh.nodedb.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import us.lemesh.nodedb.data.TelemetrySampleEntity
import us.lemesh.nodedb.data.TemperatureUtils
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.HorizonShapes
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.formatMetricAnnotatedString
import us.lemesh.nodedb.ui.theme.tnum
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

enum class TelemetryRecordCategory(val label: String) {
    ALL("All"),
    DEVICE("Device"),
    WEATHER("Weather"),
    POWER("Power"),
    RF("RF")
}

internal fun classifySampleCategories(sample: TelemetrySampleEntity): Set<TelemetryRecordCategory> {
    val out = LinkedHashSet<TelemetryRecordCategory>(3)
    if (sample.batteryLevel != null ||
        sample.voltage != null ||
        sample.channelUtilization != null ||
        sample.airUtilTx != null ||
        sample.uptimeSeconds != null
    ) {
        out += TelemetryRecordCategory.DEVICE
    }
    if (sample.temperatureCelsius != null ||
        sample.relativeHumidity != null ||
        sample.barometricPressure != null ||
        sample.lux != null ||
        sample.iaq != null
    ) {
        out += TelemetryRecordCategory.WEATHER
    }
    if (sample.envVoltage != null ||
        sample.envCurrent != null ||
        sample.batteryLevel != null ||
        sample.voltage != null
    ) {
        out += TelemetryRecordCategory.POWER
    }
    if (sample.noiseFloorDbm?.takeIf { it != 0f } != null ||
        sample.rxSnr != null ||
        sample.rxRssi != null
    ) {
        out += TelemetryRecordCategory.RF
    }
    return out
}

internal fun matchesTelemetryRecordCategory(
    sample: TelemetrySampleEntity,
    category: TelemetryRecordCategory
): Boolean {
    if (category == TelemetryRecordCategory.ALL) return true
    return category in classifySampleCategories(sample)
}

private val recordTimestampFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MM/dd HH:mm:ss", Locale.US).withZone(ZoneId.systemDefault())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelemetryRecordsSheet(
    nodeTitle: String,
    samples: List<TelemetrySampleEntity>,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.level0Backdrop,
        contentColor = palette.textPrimary,
        dragHandle = null,
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .displayCutoutPadding()
            .testTag("telemetry_records_modal")
    ) {
        TelemetryRecordsSheetContent(
            nodeTitle = nodeTitle,
            samples = samples,
            onDismiss = onDismiss
        )
    }
}

@Composable
internal fun TelemetryRecordsSheetContent(
    nodeTitle: String,
    samples: List<TelemetrySampleEntity>,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    var selectedCategoryName by rememberSaveable { mutableStateOf(TelemetryRecordCategory.ALL.name) }
    val selectedCategory = remember(selectedCategoryName) {
        TelemetryRecordCategory.entries.firstOrNull { it.name == selectedCategoryName }
            ?: TelemetryRecordCategory.ALL
    }

    val sortedSamples = remember(samples) {
        samples.sortedByDescending { it.timestampMs }
    }
    val categoryCounts = remember(sortedSamples) {
        TelemetryRecordCategory.entries.associateWith { cat ->
            sortedSamples.count { matchesTelemetryRecordCategory(it, cat) }
        }
    }
    val filteredSamples = remember(sortedSamples, selectedCategory) {
        if (selectedCategory == TelemetryRecordCategory.ALL) {
            sortedSamples
        } else {
            sortedSamples.filter { matchesTelemetryRecordCategory(it, selectedCategory) }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .testTag("telemetry_records_content")
    ) {
        Surface(
            color = palette.level3FloatingHud,
            contentColor = palette.textPrimary,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Timeline,
                        contentDescription = null,
                        tint = HorizonColors.snrStrong,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.telemetry_records_sheet_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = nodeTitle,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        color = palette.level2MetricWell,
                        shape = HorizonShapes.ControlShape,
                        border = BorderStroke(1.dp, palette.wellBorder)
                    ) {
                        Text(
                            text = "${filteredSamples.size} / ${sortedSamples.size}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelSmall.tnum(),
                            color = HorizonColors.snrStrong,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("telemetry_records_close")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.telemetry_records_close_cd),
                            tint = palette.textSecondary
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TelemetryRecordCategory.entries.forEach { cat ->
                        val selected = cat == selectedCategory
                        val count = categoryCounts[cat] ?: 0
                        val accent = when (cat) {
                            TelemetryRecordCategory.ALL -> HorizonColors.snrStrong
                            TelemetryRecordCategory.DEVICE -> HorizonColors.accent
                            TelemetryRecordCategory.WEATHER -> HorizonColors.snrMarginal
                            TelemetryRecordCategory.POWER -> HorizonColors.snrStrong
                            TelemetryRecordCategory.RF -> HorizonColors.accent
                        }
                        FilterChip(
                            selected = selected,
                            onClick = { selectedCategoryName = cat.name },
                            label = {
                                Text(
                                    text = "${cat.label} ($count)",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    style = MaterialTheme.typography.labelSmall.tnum(),
                                    maxLines = 1
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accent.copy(alpha = 0.20f),
                                selectedLabelColor = accent,
                                containerColor = palette.level2MetricWell,
                                labelColor = palette.textSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = palette.wellBorder,
                                selectedBorderColor = accent.copy(alpha = 0.75f)
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("telemetry_records_filter_${cat.name.lowercase(Locale.US)}")
                        )
                    }
                }
            }
        }

        HorizontalDivider(thickness = palette.hudBorderWidth, color = palette.hudBorder)

        if (filteredSamples.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp)
                    .testTag("telemetry_records_empty"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.telemetry_records_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("telemetry_records_list"),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = filteredSamples,
                    key = { if (it.id != 0L) "sample_${it.id}" else "sample_${it.nodeNum}_${it.timestampMs}" }
                ) { sample ->
                    TelemetryRecordRowCard(sample = sample)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TelemetryRecordRowCard(sample: TelemetrySampleEntity) {
    val palette = LocalTacticalPalette.current
    val categories = remember(sample) { classifySampleCategories(sample) }
    val primaryCat = when {
        TelemetryRecordCategory.WEATHER in categories -> TelemetryRecordCategory.WEATHER
        TelemetryRecordCategory.POWER in categories -> TelemetryRecordCategory.POWER
        TelemetryRecordCategory.RF in categories -> TelemetryRecordCategory.RF
        else -> TelemetryRecordCategory.DEVICE
    }
    val statusColor = when (primaryCat) {
        TelemetryRecordCategory.WEATHER -> HorizonColors.snrMarginal
        TelemetryRecordCategory.POWER -> HorizonColors.snrStrong
        else -> HorizonColors.accent
    }
    val timeText = remember(sample.timestampMs) {
        recordTimestampFormatter.format(Instant.ofEpochMilli(sample.timestampMs))
    }

    val metricEntries = remember(sample) {
        buildList {
            sample.temperatureCelsius?.let { add(TemperatureUtils.formatFahrenheit(it)) }
            sample.relativeHumidity?.let { add(String.format(Locale.US, "RH %.1f%%", it)) }
            sample.barometricPressure?.let { add(String.format(Locale.US, "%.1f hPa", it)) }
            sample.batteryLevel?.let { lvl ->
                add(if (lvl > 100) "USB" else "$lvl% Batt")
            }
            sample.voltage?.let { add(String.format(Locale.US, "%.2f V", it)) }
            sample.envVoltage?.let { add(String.format(Locale.US, "INA %.2f V", it)) }
            sample.envCurrent?.let { add(String.format(Locale.US, "%.0f mA", it)) }
            sample.channelUtilization?.let { add(String.format(Locale.US, "ChUtil %.1f%%", it)) }
            sample.airUtilTx?.let { add(String.format(Locale.US, "AirTX %.1f%%", it)) }
            sample.lux?.let { add(String.format(Locale.US, "%.0f lx", it)) }
            sample.noiseFloorDbm?.takeIf { it != 0f }?.let { nf ->
                add(String.format(Locale.US, "NF %d dBm", nf.roundToInt()))
            }
        }
    }

    val rfReceiptText = remember(sample.rxSnr, sample.rxRssi, sample.noiseFloorDbm) {
        buildList {
            sample.noiseFloorDbm?.takeIf { it != 0f }?.let { nf ->
                add(String.format(Locale.US, "NF %d dBm", nf.roundToInt()))
            }
            sample.rxSnr?.let { add(String.format(Locale.US, "SNR %+.1f dB", it)) }
            sample.rxRssi?.let { rssi ->
                add("$rssi dBm")
                sample.noiseFloorDbm?.takeIf { it != 0f }?.let { nf ->
                    val margin = rssi - nf.roundToInt()
                    add(String.format(Locale.US, "Margin %+d dB", margin))
                }
            }
        }.takeIf { it.isNotEmpty() }?.joinToString(" • ")
    }

    TacticalStatusCard(
        statusBarColor = statusColor,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("telemetry_record_row_${sample.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 11.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = timeText,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelSmall.tnum(),
                    color = palette.textPrimary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    categories.forEach { cat ->
                        val catColor = when (cat) {
                            TelemetryRecordCategory.WEATHER -> HorizonColors.snrMarginal
                            TelemetryRecordCategory.POWER -> HorizonColors.snrStrong
                            else -> HorizonColors.accent
                        }
                        Surface(
                            color = catColor.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(5.dp),
                            border = BorderStroke(1.dp, catColor.copy(alpha = 0.55f))
                        ) {
                            Text(
                                text = cat.label.uppercase(Locale.US),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = catColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            if (metricEntries.isNotEmpty()) {
                MetricWell(modifier = Modifier.fillMaxWidth()) {
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 9.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        metricEntries.forEach { metric ->
                            Text(
                                text = formatMetricAnnotatedString(metric, palette.textUnitSuffix, 12.sp),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.bodySmall.tnum(),
                                color = palette.textPrimary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            if (rfReceiptText != null) {
                Text(
                    text = formatMetricAnnotatedString(rfReceiptText, palette.textUnitSuffix, 12.sp),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    style = MaterialTheme.typography.labelSmall.tnum(),
                    color = palette.textSecondary
                )
            }
        }
    }
}
