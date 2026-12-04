package us.lemesh.nodedb.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowDropUp
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.NodeWeatherOverviewRow
import us.lemesh.nodedb.data.TemperatureUtils
import us.lemesh.nodedb.ui.theme.AlertErrorRed
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.NodeDirectGreen
import us.lemesh.nodedb.ui.theme.NodeMultiHopSky
import us.lemesh.nodedb.ui.theme.NodeSelfAmber
import us.lemesh.nodedb.ui.theme.TextMuted
import us.lemesh.nodedb.ui.theme.TextPrimary
import us.lemesh.nodedb.ui.theme.TextSecondary
import us.lemesh.nodedb.ui.theme.formatMetricAnnotatedString
import us.lemesh.nodedb.ui.theme.tnum
import java.util.Locale
import kotlin.math.abs

private enum class WeatherOverviewFilter {
    WEATHER_STATIONS,
    ALL_TELEMETRY
}

internal enum class WeatherSortColumn {
    UPDATED,
    TEMP,
    HUMIDITY,
    PRESSURE,
    BATTERY,
    CH_UTIL
}

private val IceCyan = Color(0xFF67E8F9)
private val PINNED_NODE_COL_WIDTH = 152.dp
private val TEMP_COL_WIDTH = 86.dp
private val HUMIDITY_COL_WIDTH = 78.dp
private val PRESSURE_COL_WIDTH = 104.dp
private val BATTERY_COL_WIDTH = 88.dp
private val CH_UTIL_COL_WIDTH = 88.dp
private val HEADER_ROW_HEIGHT = 48.dp
private val DATA_ROW_HEIGHT = 56.dp

@Composable
internal fun WeatherNetworkOverviewCard(
    rows: List<NodeWeatherOverviewRow>,
    selectedNodeNum: Int?,
    onSelectNodeNum: (Int) -> Unit,
    onToggleNodeFavorite: (Int) -> Unit = {},
    nowProvider: () -> Long = System::currentTimeMillis,
    modifier: Modifier = Modifier
) {
    var isWeatherOverviewExpanded by rememberSaveable { mutableStateOf(false) }
    var filterMode by rememberSaveable { mutableStateOf(WeatherOverviewFilter.WEATHER_STATIONS) }
    var sortColumn by rememberSaveable { mutableStateOf(WeatherSortColumn.UPDATED) }
    var sortAscending by rememberSaveable { mutableStateOf(false) }

    val filteredRows = remember(rows, filterMode) {
        if (filterMode == WeatherOverviewFilter.WEATHER_STATIONS) {
            rows.filter { it.hasWeatherMetrics }
        } else {
            rows
        }
    }
    val sortedRows = remember(filteredRows, sortColumn, sortAscending) {
        sortWeatherOverviewRows(filteredRows, sortColumn, sortAscending)
    }

    val onSortHeaderClick: (WeatherSortColumn) -> Unit = { col ->
        if (sortColumn == col) {
            sortAscending = !sortAscending
        } else {
            sortColumn = col
            sortAscending = false
        }
    }

    val palette = LocalTacticalPalette.current

    TacticalStatusCard(
        statusBarColor = NodeMultiHopSky,
        modifier = modifier
            .fillMaxWidth()
            .testTag("weather_network_overview_card")
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isWideCard = maxWidth >= 600.dp
            val nowMs = nowProvider()

            Column(modifier = Modifier.fillMaxWidth()) {
                // Compact header row (only element rendered when collapsed)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { isWeatherOverviewExpanded = !isWeatherOverviewExpanded }
                        .padding(start = 11.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                        .testTag("weather_overview_header_row"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WeatherOverviewTitleGroup(
                        stationCount = filteredRows.size,
                        modifier = Modifier.weight(1f)
                    )
                    if (isWideCard && isWeatherOverviewExpanded) {
                        WeatherFilterChipPair(
                            filterMode = filterMode,
                            onSelectFilter = { filterMode = it }
                        )
                    }
                    IconButton(
                        onClick = { isWeatherOverviewExpanded = !isWeatherOverviewExpanded },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("weather_overview_expand_toggle")
                    ) {
                        Icon(
                            imageVector = if (isWeatherOverviewExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (isWeatherOverviewExpanded) "Collapse Weather Network Overview" else "Expand Weather Network Overview",
                            tint = palette.textSecondary
                        )
                    }
                }

                AnimatedVisibility(visible = isWeatherOverviewExpanded) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (!isWideCard) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                                    .padding(bottom = 6.dp)
                            ) {
                                WeatherFilterChipPair(
                                    filterMode = filterMode,
                                    onSelectFilter = { filterMode = it }
                                )
                            }
                        }
                        HorizontalDivider(color = palette.cardBorder)

                        when {
                            rows.isEmpty() -> {
                                Text(
                                    text = stringResource(R.string.weather_overview_empty),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textMuted,
                                    modifier = Modifier
                                        .padding(14.dp)
                                        .testTag("weather_overview_empty")
                                )
                            }
                            sortedRows.isEmpty() -> {
                                Text(
                                    text = stringResource(R.string.weather_overview_no_stations),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary,
                                    modifier = Modifier
                                        .padding(14.dp)
                                        .testTag("weather_overview_no_stations")
                                )
                            }
                            isWideCard -> {
                                WideWeatherComparisonTable(
                                    sortedRows = sortedRows,
                                    allRows = rows,
                                    selectedNodeNum = selectedNodeNum,
                                    sortColumn = sortColumn,
                                    sortAscending = sortAscending,
                                    nowMs = nowMs,
                                    onSortHeaderClick = onSortHeaderClick,
                                    onSelectNodeNum = onSelectNodeNum,
                                    onToggleNodeFavorite = onToggleNodeFavorite
                                )
                            }
                            else -> {
                                CompactWeatherComparisonTable(
                                    sortedRows = sortedRows,
                                    selectedNodeNum = selectedNodeNum,
                                    sortColumn = sortColumn,
                                    sortAscending = sortAscending,
                                    nowMs = nowMs,
                                    onSortHeaderClick = onSortHeaderClick,
                                    onSelectNodeNum = onSelectNodeNum,
                                    onToggleNodeFavorite = onToggleNodeFavorite
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WeatherOverviewTitleGroup(
    stationCount: Int,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Sensors,
            contentDescription = null,
            tint = NodeMultiHopSky,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = stringResource(R.string.weather_overview_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Surface(
            color = palette.level2MetricWell,
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, palette.wellBorder)
        ) {
            Text(
                text = stationCount.toString(),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                color = NodeMultiHopSky,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun WeatherFilterChipPair(
    filterMode: WeatherOverviewFilter,
    onSelectFilter: (WeatherOverviewFilter) -> Unit
) {
    val palette = LocalTacticalPalette.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val stationsSelected = filterMode == WeatherOverviewFilter.WEATHER_STATIONS
        FilterChip(
            selected = stationsSelected,
            onClick = { onSelectFilter(WeatherOverviewFilter.WEATHER_STATIONS) },
            label = {
                Text(
                    text = stringResource(R.string.weather_overview_filter_stations),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (stationsSelected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1
                )
            },
            colors = FilterChipDefaults.filterChipColors(
                containerColor = palette.level2MetricWell,
                labelColor = palette.textSecondary,
                selectedContainerColor = NodeMultiHopSky.copy(alpha = 0.22f),
                selectedLabelColor = NodeMultiHopSky
            ),
            border = FilterChipDefaults.filterChipBorder(
                enabled = true,
                selected = stationsSelected,
                borderColor = palette.wellBorder,
                selectedBorderColor = NodeMultiHopSky.copy(alpha = 0.7f)
            ),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("weather_filter_stations")
        )

        val allSelected = filterMode == WeatherOverviewFilter.ALL_TELEMETRY
        FilterChip(
            selected = allSelected,
            onClick = { onSelectFilter(WeatherOverviewFilter.ALL_TELEMETRY) },
            label = {
                Text(
                    text = stringResource(R.string.weather_overview_filter_all),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (allSelected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1
                )
            },
            colors = FilterChipDefaults.filterChipColors(
                containerColor = palette.level2MetricWell,
                labelColor = palette.textSecondary,
                selectedContainerColor = NodeDirectGreen.copy(alpha = 0.22f),
                selectedLabelColor = NodeDirectGreen
            ),
            border = FilterChipDefaults.filterChipBorder(
                enabled = true,
                selected = allSelected,
                borderColor = palette.wellBorder,
                selectedBorderColor = NodeDirectGreen.copy(alpha = 0.7f)
            ),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("weather_filter_all")
        )
    }
}

@Composable
private fun CompactWeatherComparisonTable(
    sortedRows: List<NodeWeatherOverviewRow>,
    selectedNodeNum: Int?,
    sortColumn: WeatherSortColumn,
    sortAscending: Boolean,
    nowMs: Long,
    onSortHeaderClick: (WeatherSortColumn) -> Unit,
    onSelectNodeNum: (Int) -> Unit,
    onToggleNodeFavorite: (Int) -> Unit
) {
    val palette = LocalTacticalPalette.current
    val hScroll = rememberScrollState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("weather_overview_compact_table")
    ) {
        // Pinned Left Node Column
        Column(
            modifier = Modifier
                .width(PINNED_NODE_COL_WIDTH)
                .testTag("weather_overview_pinned_node_col")
        ) {
            WeatherSortHeaderCell(
                label = "Updated",
                column = WeatherSortColumn.UPDATED,
                activeSortColumn = sortColumn,
                sortAscending = sortAscending,
                onClick = { onSortHeaderClick(WeatherSortColumn.UPDATED) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(HEADER_ROW_HEIGHT)
                    .background(palette.level2MetricWell.copy(alpha = 0.6f))
                    .testTag("weather_sort_updated")
            )
            HorizontalDivider(color = palette.cardBorder)

            sortedRows.forEach { row ->
                val isSelected = row.nodeNum == selectedNodeNum
                WeatherNodeCell(
                    row = row,
                    isSelected = isSelected,
                    nowMs = nowMs,
                    onToggleFavorite = { onToggleNodeFavorite(row.nodeNum) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(DATA_ROW_HEIGHT)
                        .background(
                            if (isSelected) NodeDirectGreen.copy(alpha = 0.14f) else Color.Transparent
                        )
                        .clickable { onSelectNodeNum(row.nodeNum) }
                        .testTag("weather_overview_row_${row.nodeNum}")
                )
                HorizontalDivider(color = palette.cardBorder.copy(alpha = 0.55f))
            }
        }

        // Divider between pinned Node column and scrollable metric columns
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(HEADER_ROW_HEIGHT + (DATA_ROW_HEIGHT + 1.dp) * sortedRows.size)
                .background(palette.cardBorder)
        )

        // Synchronized horizontal scroll container for header + all metric rows
        Box(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(hScroll)
                .testTag("weather_overview_metric_scroll")
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .height(HEADER_ROW_HEIGHT)
                        .background(palette.level2MetricWell.copy(alpha = 0.6f)),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    WeatherSortHeaderCell(
                        label = "Temp (°F)",
                        column = WeatherSortColumn.TEMP,
                        activeSortColumn = sortColumn,
                        sortAscending = sortAscending,
                        onClick = { onSortHeaderClick(WeatherSortColumn.TEMP) },
                        modifier = Modifier
                            .width(TEMP_COL_WIDTH)
                            .fillMaxHeight()
                            .testTag("weather_sort_temp")
                    )
                    WeatherSortHeaderCell(
                        label = "Humidity",
                        column = WeatherSortColumn.HUMIDITY,
                        activeSortColumn = sortColumn,
                        sortAscending = sortAscending,
                        onClick = { onSortHeaderClick(WeatherSortColumn.HUMIDITY) },
                        modifier = Modifier
                            .width(HUMIDITY_COL_WIDTH)
                            .fillMaxHeight()
                            .testTag("weather_sort_humidity")
                    )
                    WeatherSortHeaderCell(
                        label = "Pressure",
                        column = WeatherSortColumn.PRESSURE,
                        activeSortColumn = sortColumn,
                        sortAscending = sortAscending,
                        onClick = { onSortHeaderClick(WeatherSortColumn.PRESSURE) },
                        modifier = Modifier
                            .width(PRESSURE_COL_WIDTH)
                            .fillMaxHeight()
                            .testTag("weather_sort_pressure")
                    )
                    WeatherSortHeaderCell(
                        label = "Battery",
                        column = WeatherSortColumn.BATTERY,
                        activeSortColumn = sortColumn,
                        sortAscending = sortAscending,
                        onClick = { onSortHeaderClick(WeatherSortColumn.BATTERY) },
                        modifier = Modifier
                            .width(BATTERY_COL_WIDTH)
                            .fillMaxHeight()
                            .testTag("weather_sort_battery")
                    )
                    WeatherSortHeaderCell(
                        label = "ChUtil",
                        column = WeatherSortColumn.CH_UTIL,
                        activeSortColumn = sortColumn,
                        sortAscending = sortAscending,
                        onClick = { onSortHeaderClick(WeatherSortColumn.CH_UTIL) },
                        modifier = Modifier
                            .width(CH_UTIL_COL_WIDTH)
                            .fillMaxHeight()
                            .testTag("weather_sort_chutil")
                    )
                }
                HorizontalDivider(color = palette.cardBorder)

                sortedRows.forEach { row ->
                    val isSelected = row.nodeNum == selectedNodeNum
                    Row(
                        modifier = Modifier
                            .height(DATA_ROW_HEIGHT)
                            .background(
                                if (isSelected) NodeDirectGreen.copy(alpha = 0.14f) else Color.Transparent
                            )
                            .clickable { onSelectNodeNum(row.nodeNum) }
                            .testTag("weather_overview_metrics_row_${row.nodeNum}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        WeatherTempCell(row.latestTempCelsius, Modifier.width(TEMP_COL_WIDTH))
                        WeatherHumidityCell(row.latestHumidityPercent, Modifier.width(HUMIDITY_COL_WIDTH))
                        WeatherPressureCell(row.latestPressureHpa, row.pressureTrendDeltaHpa, Modifier.width(PRESSURE_COL_WIDTH))
                        WeatherBatteryCell(row.latestVoltage, row.latestBatteryPercent, Modifier.width(BATTERY_COL_WIDTH))
                        WeatherChUtilCell(row.latestChannelUtilPct, row.latestAirUtilTxPct, Modifier.width(CH_UTIL_COL_WIDTH))
                    }
                    HorizontalDivider(color = palette.cardBorder.copy(alpha = 0.55f))
                }
            }
        }
    }
}

@Composable
private fun WideWeatherComparisonTable(
    sortedRows: List<NodeWeatherOverviewRow>,
    allRows: List<NodeWeatherOverviewRow>,
    selectedNodeNum: Int?,
    sortColumn: WeatherSortColumn,
    sortAscending: Boolean,
    nowMs: Long,
    onSortHeaderClick: (WeatherSortColumn) -> Unit,
    onSelectNodeNum: (Int) -> Unit,
    onToggleNodeFavorite: (Int) -> Unit
) {
    val palette = LocalTacticalPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("weather_overview_wide_table")
    ) {
        // Proportional header row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(HEADER_ROW_HEIGHT)
                .background(palette.level2MetricWell.copy(alpha = 0.72f)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WeatherSortHeaderCell(
                label = "Updated",
                column = WeatherSortColumn.UPDATED,
                activeSortColumn = sortColumn,
                sortAscending = sortAscending,
                onClick = { onSortHeaderClick(WeatherSortColumn.UPDATED) },
                modifier = Modifier
                    .weight(1.65f)
                    .fillMaxHeight()
                    .testTag("weather_sort_updated")
            )
            WeatherSortHeaderCell(
                label = "Temp (°F)",
                column = WeatherSortColumn.TEMP,
                activeSortColumn = sortColumn,
                sortAscending = sortAscending,
                onClick = { onSortHeaderClick(WeatherSortColumn.TEMP) },
                modifier = Modifier
                    .weight(0.95f)
                    .fillMaxHeight()
                    .testTag("weather_sort_temp")
            )
            WeatherSortHeaderCell(
                label = "Humidity",
                column = WeatherSortColumn.HUMIDITY,
                activeSortColumn = sortColumn,
                sortAscending = sortAscending,
                onClick = { onSortHeaderClick(WeatherSortColumn.HUMIDITY) },
                modifier = Modifier
                    .weight(0.85f)
                    .fillMaxHeight()
                    .testTag("weather_sort_humidity")
            )
            WeatherSortHeaderCell(
                label = "Pressure",
                column = WeatherSortColumn.PRESSURE,
                activeSortColumn = sortColumn,
                sortAscending = sortAscending,
                onClick = { onSortHeaderClick(WeatherSortColumn.PRESSURE) },
                modifier = Modifier
                    .weight(1.05f)
                    .fillMaxHeight()
                    .testTag("weather_sort_pressure")
            )
            WeatherSortHeaderCell(
                label = "Battery",
                column = WeatherSortColumn.BATTERY,
                activeSortColumn = sortColumn,
                sortAscending = sortAscending,
                onClick = { onSortHeaderClick(WeatherSortColumn.BATTERY) },
                modifier = Modifier
                    .weight(0.95f)
                    .fillMaxHeight()
                    .testTag("weather_sort_battery")
            )
            WeatherSortHeaderCell(
                label = "ChUtil",
                column = WeatherSortColumn.CH_UTIL,
                activeSortColumn = sortColumn,
                sortAscending = sortAscending,
                onClick = { onSortHeaderClick(WeatherSortColumn.CH_UTIL) },
                modifier = Modifier
                    .weight(0.90f)
                    .fillMaxHeight()
                    .testTag("weather_sort_chutil")
            )
        }
        HorizontalDivider(color = palette.cardBorder)

        // Scrollable station rows
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 172.dp)
                .verticalScroll(rememberScrollState())
        ) {
            sortedRows.forEach { row ->
                val isSelected = row.nodeNum == selectedNodeNum
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .background(
                            if (isSelected) NodeDirectGreen.copy(alpha = 0.14f) else Color.Transparent
                        )
                        .then(
                            if (isSelected) {
                                Modifier.border(1.dp, NodeDirectGreen.copy(alpha = 0.5f))
                            } else Modifier
                        )
                        .clickable { onSelectNodeNum(row.nodeNum) }
                        .testTag("weather_overview_row_${row.nodeNum}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    WeatherNodeCell(
                        row = row,
                        isSelected = isSelected,
                        nowMs = nowMs,
                        onToggleFavorite = { onToggleNodeFavorite(row.nodeNum) },
                        modifier = Modifier.weight(1.65f)
                    )
                    WeatherTempCell(row.latestTempCelsius, Modifier.weight(0.95f))
                    WeatherHumidityCell(row.latestHumidityPercent, Modifier.weight(0.85f))
                    WeatherPressureCell(row.latestPressureHpa, row.pressureTrendDeltaHpa, Modifier.weight(1.05f))
                    WeatherBatteryCell(row.latestVoltage, row.latestBatteryPercent, Modifier.weight(0.95f))
                    WeatherChUtilCell(row.latestChannelUtilPct, row.latestAirUtilTxPct, Modifier.weight(0.90f))
                }
                HorizontalDivider(color = palette.cardBorder.copy(alpha = 0.55f))
            }
        }

        // Network Summary Footer Row (Min / Avg / Max across active weather stations)
        val summaryStations = remember(allRows, sortedRows) {
            allRows.filter { it.hasWeatherMetrics }.ifEmpty { sortedRows }
        }
        WeatherNetworkSummaryFooter(
            stations = summaryStations,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("weather_network_summary_footer")
        )
    }
}

@Composable
private fun WeatherSortHeaderCell(
    label: String,
    column: WeatherSortColumn,
    activeSortColumn: WeatherSortColumn,
    sortAscending: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    val isActive = column == activeSortColumn
    Row(
        modifier = modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
            color = if (isActive) NodeMultiHopSky else palette.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (isActive) {
            Icon(
                imageVector = if (sortAscending) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                contentDescription = if (sortAscending) "Sorted ascending" else "Sorted descending",
                tint = NodeMultiHopSky,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun WeatherNodeCell(
    row: NodeWeatherOverviewRow,
    isSelected: Boolean,
    nowMs: Long,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    Row(
        modifier = modifier.padding(start = 2.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        IconButton(
            onClick = onToggleFavorite,
            modifier = Modifier
                .size(38.dp)
                .minimumInteractiveComponentSize()
                .testTag("weather_overview_star_${row.nodeNum}")
        ) {
            Icon(
                imageVector = if (row.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                contentDescription = stringResource(
                    if (row.isFavorite) R.string.favorite_remove_cd else R.string.favorite_add_cd
                ),
                tint = if (row.isFavorite) NodeSelfAmber else palette.textMuted,
                modifier = Modifier.size(16.dp)
            )
        }
        Surface(
            color = if (isSelected) NodeDirectGreen.copy(alpha = 0.22f) else palette.level2MetricWell,
            shape = RoundedCornerShape(6.dp),
            border = BorderStroke(
                width = 1.dp,
                color = if (isSelected) NodeDirectGreen else palette.wellBorder
            )
        ) {
            Text(
                text = row.shortName.take(4),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = if (isSelected) NodeDirectGreen else NodeMultiHopSky,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = row.longName,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = formatRelativeUpdateAge(row.lastTelemetryTimestampMs, nowMs),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                color = palette.textMuted,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun WeatherTempCell(
    tempCelsius: Float?,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    val text = tempCelsius?.let { TemperatureUtils.formatFahrenheit(it) } ?: "--"
    val color = when {
        tempCelsius == null -> palette.textMuted
        TemperatureUtils.celsiusToFahrenheit(tempCelsius) <= 32.0f -> IceCyan
        TemperatureUtils.celsiusToFahrenheit(tempCelsius) >= 90.0f -> NodeSelfAmber
        else -> palette.textPrimary
    }
    Box(
        modifier = modifier.padding(horizontal = 8.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = formatMetricAnnotatedString(text, palette.textUnitSuffix, 12.sp),
            style = MaterialTheme.typography.bodySmall.tnum(),
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1
        )
    }
}

@Composable
private fun WeatherHumidityCell(
    humidityPercent: Float?,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    val text = humidityPercent?.let { String.format(Locale.US, "%.0f%%", it) } ?: "--"
    Box(
        modifier = modifier.padding(horizontal = 8.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = formatMetricAnnotatedString(text, palette.textUnitSuffix, 12.sp),
            style = MaterialTheme.typography.bodySmall.tnum(),
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.SemiBold,
            color = if (humidityPercent != null) palette.textPrimary else palette.textMuted,
            maxLines = 1
        )
    }
}

@Composable
private fun WeatherPressureCell(
    pressureHpa: Float?,
    trendDeltaHpa: Float?,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    Box(
        modifier = modifier.padding(horizontal = 8.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        if (pressureHpa == null) {
            Text(
                text = "--",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = JetBrainsMonoFontFamily,
                color = palette.textMuted
            )
        } else {
            val (arrow, arrowColor) = when {
                trendDeltaHpa == null || abs(trendDeltaHpa) < 0.3f -> "→" to palette.textSecondary
                trendDeltaHpa > 0f -> "↑" to NodeDirectGreen
                else -> "↓" to NodeSelfAmber
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = String.format(Locale.US, "%.1f", pressureHpa),
                    style = MaterialTheme.typography.bodySmall.tnum(),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                    maxLines = 1
                )
                Text(
                    text = arrow,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = arrowColor,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun WeatherBatteryCell(
    voltage: Float?,
    batteryPercent: Int?,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    val tintColor = when {
        voltage == null && batteryPercent == null -> palette.textMuted
        voltage != null && voltage < 3.25f -> AlertErrorRed
        voltage != null && voltage < 3.45f -> NodeSelfAmber
        else -> NodeDirectGreen
    }
    Column(
        modifier = modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.Center
    ) {
        if (voltage == null && batteryPercent == null) {
            Text(
                text = "--",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = JetBrainsMonoFontFamily,
                color = palette.textMuted
            )
        } else {
            voltage?.let { v ->
                Text(
                    text = formatMetricAnnotatedString(
                        String.format(Locale.US, "%.2fV", v),
                        palette.textUnitSuffix,
                        12.sp
                    ),
                    style = MaterialTheme.typography.bodySmall.tnum(),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = tintColor,
                    maxLines = 1
                )
            }
            batteryPercent?.let { pct ->
                Text(
                    text = formatMetricAnnotatedString("$pct%", palette.textUnitSuffix, 12.sp),
                    style = MaterialTheme.typography.labelSmall.tnum(),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    color = if (voltage != null && voltage < 3.45f) tintColor else palette.textSecondary,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun WeatherChUtilCell(
    channelUtilPct: Float?,
    airUtilTxPct: Float?,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    val chColor = channelUtilPct?.let {
        ChUtilHeatmapMath.badgeColorForChUtil(it.toDouble())
    } ?: palette.textMuted
    Column(
        modifier = modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.Center
    ) {
        if (channelUtilPct == null && airUtilTxPct == null) {
            Text(
                text = "--",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = JetBrainsMonoFontFamily,
                color = palette.textMuted
            )
        } else {
            Text(
                text = channelUtilPct?.let {
                    formatMetricAnnotatedString(
                        String.format(Locale.US, "%.1f%%", it),
                        palette.textUnitSuffix,
                        12.sp
                    )
                } ?: androidx.compose.ui.text.AnnotatedString("--"),
                style = MaterialTheme.typography.bodySmall.tnum(),
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                color = chColor,
                maxLines = 1
            )
            airUtilTxPct?.let { air ->
                Text(
                    text = formatMetricAnnotatedString(
                        String.format(Locale.US, "Air %.1f%%", air),
                        palette.textUnitSuffix,
                        12.sp
                    ),
                    style = MaterialTheme.typography.labelSmall.tnum(),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    color = HorizonColors.Cyan,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun WeatherNetworkSummaryFooter(
    stations: List<NodeWeatherOverviewRow>,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    val tempsF = stations.mapNotNull { it.latestTempCelsius?.let(TemperatureUtils::celsiusToFahrenheit) }
    val hums = stations.mapNotNull { it.latestHumidityPercent }
    val presses = stations.mapNotNull { it.latestPressureHpa }
    val volts = stations.mapNotNull { it.latestVoltage }
    val chUtils = stations.mapNotNull { it.latestChannelUtilPct }

    val tempAvg = tempsF.takeIf { it.isNotEmpty() }?.let { String.format(Locale.US, "Avg %.1f°F", it.average()) } ?: "Avg --"
    val tempRange = tempsF.takeIf { it.isNotEmpty() }?.let {
        String.format(Locale.US, "%.1f° / %.1f°F", it.min(), it.max())
    } ?: "-- / --"

    val humAvg = hums.takeIf { it.isNotEmpty() }?.let { String.format(Locale.US, "Avg %.0f%%", it.average()) } ?: "Avg --"
    val humRange = hums.takeIf { it.isNotEmpty() }?.let {
        String.format(Locale.US, "%.0f%% / %.0f%%", it.min(), it.max())
    } ?: "-- / --"

    val pressAvg = presses.takeIf { it.isNotEmpty() }?.let { String.format(Locale.US, "Avg %.1f", it.average()) } ?: "Avg --"
    val pressRange = presses.takeIf { it.isNotEmpty() }?.let {
        String.format(Locale.US, "%.1f / %.1f", it.min(), it.max())
    } ?: "-- / --"

    val voltAvg = volts.takeIf { it.isNotEmpty() }?.let { String.format(Locale.US, "Avg %.2fV", it.average()) } ?: "Avg --"
    val voltRange = volts.takeIf { it.isNotEmpty() }?.let {
        String.format(Locale.US, "%.2f / %.2fV", it.min(), it.max())
    } ?: "-- / --"

    val chAvg = chUtils.takeIf { it.isNotEmpty() }?.let { String.format(Locale.US, "Avg %.1f%%", it.average()) } ?: "Avg --"
    val chRange = chUtils.takeIf { it.isNotEmpty() }?.let {
        String.format(Locale.US, "%.1f / %.1f%%", it.min(), it.max())
    } ?: "-- / --"

    Row(
        modifier = modifier
            .background(palette.level2MetricWell)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1.65f)
                .padding(horizontal = 8.dp)
        ) {
            Text(
                text = stringResource(R.string.weather_overview_summary_title),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = NodeMultiHopSky,
                maxLines = 1
            )
            Text(
                text = "${stations.size} active • Min / Max",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                color = palette.textMuted,
                maxLines = 1
            )
        }
        SummaryMetricCell(avgText = tempAvg, rangeText = tempRange, modifier = Modifier.weight(0.95f))
        SummaryMetricCell(avgText = humAvg, rangeText = humRange, modifier = Modifier.weight(0.85f))
        SummaryMetricCell(avgText = pressAvg, rangeText = pressRange, modifier = Modifier.weight(1.05f))
        SummaryMetricCell(avgText = voltAvg, rangeText = voltRange, modifier = Modifier.weight(0.95f))
        SummaryMetricCell(avgText = chAvg, rangeText = chRange, modifier = Modifier.weight(0.90f))
    }
}

@Composable
private fun SummaryMetricCell(
    avgText: String,
    rangeText: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    Column(
        modifier = modifier.padding(horizontal = 8.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = formatMetricAnnotatedString(avgText, palette.textUnitSuffix, 12.sp),
            style = MaterialTheme.typography.labelSmall.tnum(),
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = formatMetricAnnotatedString(rangeText, palette.textUnitSuffix, 12.sp),
            style = MaterialTheme.typography.labelSmall.tnum(),
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 12.sp,
            color = palette.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

internal fun sortWeatherOverviewRows(
    rows: List<NodeWeatherOverviewRow>,
    sortColumn: WeatherSortColumn,
    ascending: Boolean
): List<NodeWeatherOverviewRow> {
    return rows.sortedWith { a, b ->
        val favCmp = b.isFavorite.compareTo(a.isFavorite)
        if (favCmp != 0) return@sortedWith favCmp
        when (sortColumn) {
            WeatherSortColumn.UPDATED -> {
                if (ascending) {
                    a.lastTelemetryTimestampMs.compareTo(b.lastTelemetryTimestampMs)
                } else {
                    b.lastTelemetryTimestampMs.compareTo(a.lastTelemetryTimestampMs)
                }
            }
            WeatherSortColumn.TEMP -> compareNullableMetric(a.latestTempCelsius, b.latestTempCelsius, ascending)
            WeatherSortColumn.HUMIDITY -> compareNullableMetric(a.latestHumidityPercent, b.latestHumidityPercent, ascending)
            WeatherSortColumn.PRESSURE -> compareNullableMetric(a.latestPressureHpa, b.latestPressureHpa, ascending)
            WeatherSortColumn.BATTERY -> {
                val aVal = a.latestVoltage ?: a.latestBatteryPercent?.div(100f)
                val bVal = b.latestVoltage ?: b.latestBatteryPercent?.div(100f)
                compareNullableMetric(aVal, bVal, ascending)
            }
            WeatherSortColumn.CH_UTIL -> compareNullableMetric(a.latestChannelUtilPct, b.latestChannelUtilPct, ascending)
        }
    }
}

private fun compareNullableMetric(a: Float?, b: Float?, ascending: Boolean): Int {
    if (a == null && b == null) return 0
    if (a == null) return 1
    if (b == null) return -1
    return if (ascending) a.compareTo(b) else b.compareTo(a)
}

internal fun formatRelativeUpdateAge(timestampMs: Long, nowMs: Long = System.currentTimeMillis()): String {
    val diffMs = (nowMs - timestampMs).coerceAtLeast(0L)
    return when {
        diffMs < 60_000L -> "Just now"
        diffMs < 3_600_000L -> "${diffMs / 60_000L}m ago"
        diffMs < 86_400_000L -> "${diffMs / 3_600_000L}h ago"
        else -> "${diffMs / 86_400_000L}d ago"
    }
}
