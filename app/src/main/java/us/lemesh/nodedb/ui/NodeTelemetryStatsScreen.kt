package us.lemesh.nodedb.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.DeviceThermostat
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.PinDrop
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.SwapHoriz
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import org.osmdroid.config.Configuration
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.GpsTrackPointEntity
import us.lemesh.nodedb.data.MeshGeoUtils
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.MeshUnreadBadgeState
import us.lemesh.nodedb.data.MeshtasticBleParser
import us.lemesh.nodedb.data.MetricSummary
import us.lemesh.nodedb.data.NodeTelemetryUiState
import us.lemesh.nodedb.data.NodeWeatherOverviewRow
import us.lemesh.nodedb.data.PlannedNodeEntity
import us.lemesh.nodedb.data.PowerMetricsSnapshot
import us.lemesh.nodedb.data.TelemetryAggregateStats
import us.lemesh.nodedb.data.TelemetryHistoryRepository
import us.lemesh.nodedb.data.TelemetryPollType
import us.lemesh.nodedb.data.TelemetryPollUiState
import us.lemesh.nodedb.data.TelemetrySampleEntity
import us.lemesh.nodedb.data.TelemetryTimeframe
import us.lemesh.nodedb.data.TemperatureUtils
import us.lemesh.nodedb.data.TimeUtils
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.NodeDirectGreen
import us.lemesh.nodedb.ui.theme.NodeFavoritePurple
import us.lemesh.nodedb.ui.theme.NodeMultiHopSky
import us.lemesh.nodedb.ui.theme.NodeSelfAmber
import us.lemesh.nodedb.ui.theme.TacticalCanvas
import us.lemesh.nodedb.ui.theme.formatMetricAnnotatedString
import us.lemesh.nodedb.ui.theme.tnum
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

data class TelemetryNodeOption(
    val nodeNum: Int,
    val displayName: String,
    val shortName: String,
    val nodeIdHex: String,
    val fallbackLat: Double? = null,
    val fallbackLon: Double? = null,
    val isFavorite: Boolean = false,
    val latestTempCelsius: Float? = null,
    val latestBatteryPercent: Int? = null,
    val effectiveLastHeardMs: Long = 0L
)

private enum class CompactStatsTab {
    STATS,
    MAP
}

@Composable
fun NodeTelemetryStatsScreen(
    nodeOptions: List<TelemetryNodeOption>,
    selectedNodeNum: Int?,
    timeframe: TelemetryTimeframe,
    samples: List<TelemetrySampleEntity>,
    gpsPoints: List<GpsTrackPointEntity>,
    aggregateStats: TelemetryAggregateStats?,
    isPinnedOnMainMap: Boolean,
    baseLayer: MapBaseLayer = MapBaseLayer.DARK_MATTER,
    onSelectNodeNum: (Int) -> Unit,
    onSelectTimeframe: (TelemetryTimeframe) -> Unit,
    onTogglePinToMainMap: (Int) -> Unit,
    onExportCsv: () -> Unit,
    onExportJson: () -> Unit,
    onDeleteNodeHistory: (Int) -> Unit = {},
    onClose: () -> Unit = {},
    weatherOverviewRows: List<NodeWeatherOverviewRow> = emptyList(),
    onToggleNodeFavorite: (Int) -> Unit = {},
    commsUnreadBadge: MeshUnreadBadgeState = MeshUnreadBadgeState(),
    onOpenComms: (() -> Unit)? = null,
    totalNodeCount: Int = 0,
    onOpenNodeDirectory: (() -> Unit)? = null,
    applySystemBarPadding: Boolean = true,
    applyTopSystemBarPadding: Boolean = applySystemBarPadding,
    applyLeftDisplayCutoutPadding: Boolean = true,
    enableBackHandler: Boolean = true,
    nowProvider: () -> Long = System::currentTimeMillis,
    activeMeshNode: MeshNode? = null,
    telemetryPollState: TelemetryPollUiState = TelemetryPollUiState(),
    isBleConnected: Boolean = false,
    onPollTelemetryNow: ((Int, TelemetryPollType) -> Unit)? = null,
    telemetryUiState: NodeTelemetryUiState? = null,
    allNodeSamples: List<TelemetrySampleEntity> = samples,
    onSwitchNodeClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    @Suppress("UNUSED_VARIABLE")
    val unusedDelete = onDeleteNodeHistory
    @Suppress("UNUSED_VARIABLE")
    val unusedCommsBadge = commsUnreadBadge
    @Suppress("UNUSED_VARIABLE")
    val unusedOpenComms = onOpenComms
    @Suppress("UNUSED_VARIABLE")
    val unusedTotalCount = totalNodeCount

    if (enableBackHandler) {
        BackHandler(onBack = onClose)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    val liveNowMs by produceState(
        initialValue = nowProvider(),
        key1 = lifecycleOwner,
        key2 = nowProvider
    ) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = nowProvider()
                delay(15_000L)
            }
        }
    }

    var compactTab by rememberSaveable { mutableStateOf(CompactStatsTab.STATS) }
    var showHeatmap by rememberSaveable { mutableStateOf(true) }
    var nodeDropdownExpanded by remember { mutableStateOf(false) }
    var showTelemetryRecordsSheet by rememberSaveable { mutableStateOf(false) }

    val activeNode = remember(nodeOptions, selectedNodeNum) {
        nodeOptions.firstOrNull { it.nodeNum == selectedNodeNum } ?: nodeOptions.firstOrNull()
    }
    val activeNodeNum = activeNode?.nodeNum
    val totalDistanceKm = remember(gpsPoints) { computeTrackTotalDistanceKm(gpsPoints) }

    val headerHeardMs = remember(activeNode, samples, gpsPoints) {
        maxOf(
            activeNode?.effectiveLastHeardMs ?: 0L,
            samples.maxOfOrNull { it.timestampMs } ?: 0L,
            gpsPoints.maxOfOrNull { it.timestampMs } ?: 0L
        )
    }
    val headerFreshnessColor = if (activeNode != null && headerHeardMs > 0L) {
        TimeUtils.lastHeardStatusColor(headerHeardMs, liveNowMs)
    } else {
        LocalTacticalPalette.current.textMuted
    }

    val palette = LocalTacticalPalette.current

    Surface(
        color = palette.level0Backdrop,
        contentColor = palette.textPrimary,
        modifier = modifier
            .fillMaxSize()
            .testTag("telemetry_stats_screen")
    ) {
        val topCutoutSides = if (applyLeftDisplayCutoutPadding) {
            WindowInsetsSides.Top + WindowInsetsSides.Horizontal
        } else {
            WindowInsetsSides.Top + WindowInsetsSides.End
        }
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // Decluttered Header: Slim 48.dp Selected Node Bar + Timeframe Pills
            Surface(
                color = palette.level3FloatingHud,
                contentColor = palette.textPrimary,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (applyTopSystemBarPadding) {
                                Modifier
                                    .statusBarsPadding()
                                    .windowInsetsPadding(WindowInsets.displayCutout.only(topCutoutSides))
                            } else {
                                Modifier
                            }
                        )
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Slim 48.dp Selected Node Bar
                    Surface(
                        color = palette.level1CardSurface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(palette.cardBorderWidth, palette.cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("telemetry_selected_node_bar")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(headerFreshnessColor)
                            )
                            Surface(
                                color = NodeMultiHopSky.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, NodeMultiHopSky.copy(alpha = 0.55f))
                            ) {
                                Text(
                                    text = activeNode?.shortName?.take(4) ?: "----",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = NodeMultiHopSky,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = activeNode?.displayName ?: "No Recorded Nodes",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (activeNode != null && headerHeardMs > 0L) {
                                    Text(
                                        text = TimeUtils.formatLastHeard(
                                            lastHeardMs = headerHeardMs,
                                            nowMs = liveNowMs,
                                            compact = true
                                        ),
                                        style = MaterialTheme.typography.labelSmall.tnum(),
                                        fontSize = 12.sp,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        color = headerFreshnessColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            if (activeNodeNum != null && onPollTelemetryNow != null) {
                                var pollMenuExpanded by remember { mutableStateOf(false) }
                                Box {
                                    OutlinedButton(
                                        onClick = { pollMenuExpanded = true },
                                        enabled = isBleConnected,
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            if (isBleConnected) HorizonColors.Cyan.copy(alpha = 0.7f) else palette.wellBorder
                                        ),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = palette.level2MetricWell,
                                            contentColor = HorizonColors.Cyan,
                                            disabledContentColor = palette.textMuted
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("telemetry_poll_now_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Sensors,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = stringResource(R.string.probe_poll_now),
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = pollMenuExpanded,
                                        onDismissRequest = { pollMenuExpanded = false },
                                        modifier = Modifier.background(palette.level3FloatingHud)
                                    ) {
                                        TelemetryPollType.entries.forEach { pollType ->
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = pollType.label,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = palette.textPrimary
                                                    )
                                                },
                                                onClick = {
                                                    pollMenuExpanded = false
                                                    onPollTelemetryNow(activeNodeNum, pollType)
                                                },
                                                modifier = Modifier.testTag("telemetry_poll_type_${pollType.name.lowercase()}")
                                            )
                                        }
                                    }
                                }
                            }

                            Box {
                                OutlinedButton(
                                    onClick = {
                                        when {
                                            onSwitchNodeClick != null -> onSwitchNodeClick()
                                            onOpenNodeDirectory != null -> onOpenNodeDirectory()
                                            nodeOptions.isNotEmpty() -> nodeDropdownExpanded = true
                                        }
                                    },
                                    enabled = onSwitchNodeClick != null || onOpenNodeDirectory != null || nodeOptions.isNotEmpty(),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    border = BorderStroke(1.dp, HorizonColors.Emerald.copy(alpha = 0.7f)),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = HorizonColors.Emerald.copy(alpha = 0.12f),
                                        contentColor = HorizonColors.Emerald
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("telemetry_switch_node_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SwapHoriz,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = stringResource(R.string.telemetry_switch_node),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }

                                DropdownMenu(
                                    expanded = nodeDropdownExpanded,
                                    onDismissRequest = { nodeDropdownExpanded = false },
                                    modifier = Modifier
                                        .background(palette.level3FloatingHud)
                                        .widthIn(min = 240.dp, max = 340.dp)
                                        .heightIn(max = 300.dp)
                                ) {
                                    nodeOptions.forEach { option ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = "${option.displayName} (${option.shortName})",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = if (option.nodeNum == activeNodeNum) FontWeight.Bold else FontWeight.Normal,
                                                    color = palette.textPrimary
                                                )
                                            },
                                            onClick = {
                                                nodeDropdownExpanded = false
                                                onSelectNodeNum(option.nodeNum)
                                            },
                                            modifier = Modifier.testTag("telemetry_switch_dropdown_item_${option.nodeNum}")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (activeNodeNum != null &&
                        telemetryPollState.isPending &&
                        telemetryPollState.targetNodeNum == (activeNodeNum.toLong() and 0xFFFFFFFFL)
                    ) {
                        Surface(
                            color = HorizonColors.Cyan.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, HorizonColors.Cyan.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("telemetry_poll_pending_badge")
                        ) {
                            Text(
                                text = "${stringResource(R.string.probe_polling_sensors)} (${telemetryPollState.pollType.shortLabel})",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = HorizonColors.Cyan,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // Timeframe filter chips + Export pills
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TelemetryTimeframe.entries.forEach { tf ->
                            val selected = tf == timeframe
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectTimeframe(tf) },
                                label = {
                                    Text(
                                        text = tf.label,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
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
                                    selected = selected,
                                    borderColor = palette.wellBorder,
                                    selectedBorderColor = NodeDirectGreen.copy(alpha = 0.7f)
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("telemetry_timeframe_${tf.label.lowercase(Locale.US)}")
                            )
                        }

                        Spacer(modifier = Modifier.width(4.dp))

                        OutlinedButton(
                            onClick = onExportCsv,
                            enabled = activeNodeNum != null && (samples.isNotEmpty() || gpsPoints.isNotEmpty()),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            border = BorderStroke(1.dp, NodeMultiHopSky.copy(alpha = 0.65f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = NodeMultiHopSky),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("telemetry_export_csv_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.FileDownload,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("CSV", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = onExportJson,
                            enabled = activeNodeNum != null && (samples.isNotEmpty() || gpsPoints.isNotEmpty()),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            border = BorderStroke(1.dp, NodeSelfAmber.copy(alpha = 0.65f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = NodeSelfAmber),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("telemetry_export_json_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.FileDownload,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("JSON", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            HorizontalDivider(thickness = palette.hudBorderWidth, color = palette.hudBorder)

            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val isWideUnfolded = maxWidth >= 600.dp

                if (isWideUnfolded) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (applySystemBarPadding) Modifier.navigationBarsPadding() else Modifier)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .testTag("telemetry_wide_two_pane"),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            TelemetryStatsAndChartsPane(
                                samples = samples,
                                allNodeSamples = allNodeSamples,
                                aggregateStats = aggregateStats,
                                timeframe = timeframe,
                                activeMeshNode = activeMeshNode,
                                telemetryUiState = telemetryUiState,
                                liveNowMs = liveNowMs,
                                weatherOverviewRows = weatherOverviewRows,
                                selectedNodeNum = activeNodeNum,
                                onSelectNodeNum = onSelectNodeNum,
                                onToggleNodeFavorite = onToggleNodeFavorite,
                                showWeatherOverview = true,
                                powerMetrics = activeMeshNode?.powerMetrics,
                                onOpenRecordsSheet = { showTelemetryRecordsSheet = true },
                                modifier = Modifier
                                    .weight(0.45f)
                                    .fillMaxHeight()
                            )
                            GpsTrackHeatmapPane(
                                activeNode = activeNode,
                                gpsPoints = gpsPoints,
                                totalDistanceKm = totalDistanceKm,
                                baseLayer = baseLayer,
                                showHeatmap = showHeatmap,
                                onToggleHeatmap = { showHeatmap = it },
                                isPinnedOnMainMap = isPinnedOnMainMap,
                                onTogglePinToMainMap = {
                                    activeNodeNum?.let(onTogglePinToMainMap)
                                },
                                modifier = Modifier
                                    .weight(0.55f)
                                    .fillMaxHeight()
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (applySystemBarPadding) Modifier.navigationBarsPadding() else Modifier)
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .testTag("telemetry_compact_pane"),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Segmented 2-tab switch
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.level2MetricWell)
                                .border(1.dp, palette.wellBorder, RoundedCornerShape(12.dp))
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CompactSegmentButton(
                                label = stringResource(R.string.telemetry_tab_stats),
                                icon = Icons.AutoMirrored.Filled.ShowChart,
                                selected = compactTab == CompactStatsTab.STATS,
                                onClick = { compactTab = CompactStatsTab.STATS },
                                testTag = "telemetry_tab_stats",
                                modifier = Modifier.weight(1f)
                            )
                            CompactSegmentButton(
                                label = stringResource(R.string.telemetry_tab_map),
                                icon = Icons.Default.Map,
                                selected = compactTab == CompactStatsTab.MAP,
                                onClick = { compactTab = CompactStatsTab.MAP },
                                testTag = "telemetry_tab_map",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            when (compactTab) {
                                CompactStatsTab.STATS -> TelemetryStatsAndChartsPane(
                                    samples = samples,
                                    allNodeSamples = allNodeSamples,
                                    aggregateStats = aggregateStats,
                                    timeframe = timeframe,
                                    activeMeshNode = activeMeshNode,
                                    telemetryUiState = telemetryUiState,
                                    liveNowMs = liveNowMs,
                                    weatherOverviewRows = weatherOverviewRows,
                                    selectedNodeNum = activeNodeNum,
                                    onSelectNodeNum = onSelectNodeNum,
                                    onToggleNodeFavorite = onToggleNodeFavorite,
                                    showWeatherOverview = true,
                                    powerMetrics = activeMeshNode?.powerMetrics,
                                    onOpenRecordsSheet = { showTelemetryRecordsSheet = true },
                                    modifier = Modifier.fillMaxSize()
                                )
                                CompactStatsTab.MAP -> GpsTrackHeatmapPane(
                                    activeNode = activeNode,
                                    gpsPoints = gpsPoints,
                                    totalDistanceKm = totalDistanceKm,
                                    baseLayer = baseLayer,
                                    showHeatmap = showHeatmap,
                                    onToggleHeatmap = { showHeatmap = it },
                                    isPinnedOnMainMap = isPinnedOnMainMap,
                                    onTogglePinToMainMap = {
                                        activeNodeNum?.let(onTogglePinToMainMap)
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTelemetryRecordsSheet) {
        val formattedTitle = buildString {
            append(activeNode?.displayName ?: "Node Telemetry")
            activeNode?.nodeIdHex?.takeIf { it.isNotBlank() }?.let { hex ->
                append(" • ")
                append(hex)
            }
        }
        TelemetryRecordsSheet(
            nodeTitle = formattedTitle,
            samples = allNodeSamples,
            onDismiss = { showTelemetryRecordsSheet = false }
        )
    }
}

@Composable
private fun CompactSegmentButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    Surface(
        onClick = onClick,
        color = if (selected) NodeDirectGreen.copy(alpha = 0.2f) else Color.Transparent,
        shape = RoundedCornerShape(9.dp),
        border = if (selected) BorderStroke(1.dp, NodeDirectGreen.copy(alpha = 0.65f)) else null,
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) NodeDirectGreen else palette.textSecondary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) NodeDirectGreen else palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TelemetryStatsAndChartsPane(
    samples: List<TelemetrySampleEntity>,
    allNodeSamples: List<TelemetrySampleEntity> = samples,
    aggregateStats: TelemetryAggregateStats?,
    timeframe: TelemetryTimeframe = TelemetryTimeframe.D7,
    activeMeshNode: MeshNode? = null,
    telemetryUiState: NodeTelemetryUiState? = null,
    liveNowMs: Long = System.currentTimeMillis(),
    weatherOverviewRows: List<NodeWeatherOverviewRow> = emptyList(),
    selectedNodeNum: Int? = null,
    onSelectNodeNum: (Int) -> Unit = {},
    onToggleNodeFavorite: (Int) -> Unit = {},
    showWeatherOverview: Boolean = false,
    powerMetrics: PowerMetricsSnapshot? = null,
    onOpenRecordsSheet: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val resolvedUiState = telemetryUiState ?: remember(
        selectedNodeNum,
        timeframe,
        activeMeshNode,
        samples,
        aggregateStats
    ) {
        TelemetryHistoryRepository.resolveNodeTelemetryUiState(
            nodeNum = selectedNodeNum,
            timeframe = timeframe,
            activeMeshNode = activeMeshNode,
            samples = samples,
            aggregateStats = aggregateStats
        )
    }

    fun formatWindowSubText(
        summary: MetricSummary,
        formatAvg: (Float) -> String,
        formatBound: (Float) -> String
    ): String {
        val avg = summary.windowAvg
        if (avg == null) {
            return if (summary.latestValue != null) {
                "No samples in ${timeframe.label}"
            } else {
                "--"
            }
        }
        val min = summary.windowMin
        val max = summary.windowMax
        return if (min != null && max != null) {
            "Avg ${formatAvg(avg)} • ${formatBound(min)}–${formatBound(max)}"
        } else {
            "Avg ${formatAvg(avg)}"
        }
    }

    val tempLatestVal = resolvedUiState.temperatureF.latestValue
    val tempLatestText = tempLatestVal?.let { String.format(Locale.US, "%.1f°F", it) } ?: "--"
    val tempSubText = formatWindowSubText(
        summary = resolvedUiState.temperatureF,
        formatAvg = { String.format(Locale.US, "%.1f°F", it) },
        formatBound = { String.format(Locale.US, "%.1f°", it) }
    )
    val tempFreshness = TimeUtils.formatMetricFreshness(resolvedUiState.temperatureF.latestTimestampMs, liveNowMs)

    val humLatestVal = resolvedUiState.humidityPct.latestValue
    val humLatestText = humLatestVal?.let { String.format(Locale.US, "%.1f%%", it) } ?: "--"
    val humSubText = formatWindowSubText(
        summary = resolvedUiState.humidityPct,
        formatAvg = { String.format(Locale.US, "%.1f%%", it) },
        formatBound = { String.format(Locale.US, "%.0f", it) }
    ).let { sub ->
        if (resolvedUiState.humidityPct.windowAvg != null &&
            resolvedUiState.humidityPct.windowMin != null &&
            resolvedUiState.humidityPct.windowMax != null
        ) "$sub%" else sub
    }
    val humFreshness = TimeUtils.formatMetricFreshness(resolvedUiState.humidityPct.latestTimestampMs, liveNowMs)

    val battLatestVal = resolvedUiState.batteryPct.latestValue?.roundToInt()
    val battLatestText = when {
        battLatestVal == null -> "--"
        battLatestVal > 100 -> "USB"
        else -> "${battLatestVal}%"
    }
    val battColor = when {
        battLatestVal == null -> null
        battLatestVal > 100 -> HorizonColors.Cyan
        battLatestVal < 25 -> HorizonColors.Crimson
        battLatestVal < 50 -> HorizonColors.Amber
        else -> HorizonColors.Emerald
    }
    val battSubText = formatWindowSubText(
        summary = resolvedUiState.batteryPct,
        formatAvg = { String.format(Locale.US, "%.0f%%", it) },
        formatBound = { String.format(Locale.US, "%.0f", it) }
    ).let { sub ->
        if (resolvedUiState.batteryPct.windowAvg != null &&
            resolvedUiState.batteryPct.windowMin != null &&
            resolvedUiState.batteryPct.windowMax != null
        ) "$sub%" else sub
    }
    val battFreshness = TimeUtils.formatMetricFreshness(resolvedUiState.batteryPct.latestTimestampMs, liveNowMs)

    val voltLatestVal = resolvedUiState.voltageV.latestValue
    val voltLatestText = voltLatestVal?.let { String.format(Locale.US, "%.2f V", it) } ?: "--"
    val voltSubText = formatWindowSubText(
        summary = resolvedUiState.voltageV,
        formatAvg = { String.format(Locale.US, "%.2f V", it) },
        formatBound = { String.format(Locale.US, "%.2f", it) }
    ).let { sub ->
        if (resolvedUiState.voltageV.windowAvg != null &&
            resolvedUiState.voltageV.windowMin != null &&
            resolvedUiState.voltageV.windowMax != null
        ) "$sub V" else sub
    }
    val voltFreshness = TimeUtils.formatMetricFreshness(resolvedUiState.voltageV.latestTimestampMs, liveNowMs)

    val snrLatestVal = resolvedUiState.snrDb.latestValue
    val snrLatestText = snrLatestVal?.let { String.format(Locale.US, "%+.1f dB", it) } ?: "--"
    val snrColor = when {
        snrLatestVal == null -> null
        snrLatestVal >= 0f -> HorizonColors.Emerald
        snrLatestVal >= -8f -> HorizonColors.Amber
        else -> HorizonColors.Crimson
    }
    val snrSubText = formatWindowSubText(
        summary = resolvedUiState.snrDb,
        formatAvg = { String.format(Locale.US, "%+.1f dB", it) },
        formatBound = { String.format(Locale.US, "%+.1f", it) }
    )
    val snrFreshness = TimeUtils.formatMetricFreshness(resolvedUiState.snrDb.latestTimestampMs, liveNowMs)

    val pressureLatestVal = resolvedUiState.pressureHpa.latestValue
    val pressureLatestText = pressureLatestVal?.let { String.format(Locale.US, "%.1f hPa", it) } ?: "--"
    val pressureSubText = formatWindowSubText(
        summary = resolvedUiState.pressureHpa,
        formatAvg = { String.format(Locale.US, "%.1f hPa", it) },
        formatBound = { String.format(Locale.US, "%.0f", it) }
    )
    val pressureFreshness = TimeUtils.formatMetricFreshness(resolvedUiState.pressureHpa.latestTimestampMs, liveNowMs)

    val chUtilLatestVal = resolvedUiState.chUtilPct.latestValue
    val chUtilLatestText = chUtilLatestVal?.let { String.format(Locale.US, "%.1f%%", it) } ?: "--"
    val chUtilAccent = chUtilLatestVal?.let { ChUtilHeatmapMath.badgeColorForChUtil(it.toDouble()) }
        ?: HorizonColors.Amber
    val chUtilSubText = formatWindowSubText(
        summary = resolvedUiState.chUtilPct,
        formatAvg = { String.format(Locale.US, "%.1f%%", it) },
        formatBound = { String.format(Locale.US, "%.1f", it) }
    ).let { sub ->
        if (resolvedUiState.chUtilPct.windowAvg != null &&
            resolvedUiState.chUtilPct.windowMin != null &&
            resolvedUiState.chUtilPct.windowMax != null
        ) "$sub%" else sub
    }
    val chUtilFreshness = TimeUtils.formatMetricFreshness(resolvedUiState.chUtilPct.latestTimestampMs, liveNowMs)

    val airUtilLatestVal = resolvedUiState.airUtilTxPct.latestValue
    val airUtilLatestText = airUtilLatestVal?.let { String.format(Locale.US, "%.1f%%", it) } ?: "--"
    val airUtilSubText = formatWindowSubText(
        summary = resolvedUiState.airUtilTxPct,
        formatAvg = { String.format(Locale.US, "%.1f%%", it) },
        formatBound = { String.format(Locale.US, "%.1f", it) }
    ).let { sub ->
        if (resolvedUiState.airUtilTxPct.windowAvg != null &&
            resolvedUiState.airUtilTxPct.windowMin != null &&
            resolvedUiState.airUtilTxPct.windowMax != null
        ) "$sub%" else sub
    }
    val airUtilFreshness = TimeUtils.formatMetricFreshness(resolvedUiState.airUtilTxPct.latestTimestampMs, liveNowMs)

    val inaVLatest = resolvedUiState.ina219VoltageV.latestValue
    val inaCLatest = resolvedUiState.ina219CurrentMa.latestValue
    val inaLatestText = when {
        inaVLatest != null && inaCLatest != null ->
            String.format(Locale.US, "%.2f V / %.0f mA", inaVLatest, inaCLatest)
        inaVLatest != null -> String.format(Locale.US, "%.2f V", inaVLatest)
        inaCLatest != null -> String.format(Locale.US, "%.0f mA", inaCLatest)
        else -> "--"
    }
    val inaVAvg = resolvedUiState.ina219VoltageV.windowAvg
    val inaCAvg = resolvedUiState.ina219CurrentMa.windowAvg
    val inaSubText = when {
        inaVAvg != null && inaCAvg != null ->
            String.format(Locale.US, "Avg %.2f V • Avg %.0f mA", inaVAvg, inaCAvg)
        inaVAvg != null -> String.format(Locale.US, "Avg %.2f V", inaVAvg)
        inaCAvg != null -> String.format(Locale.US, "Avg %.0f mA", inaCAvg)
        inaVLatest != null || inaCLatest != null -> "No samples in ${timeframe.label}"
        else -> "--"
    }
    val inaFreshness = TimeUtils.formatMetricFreshness(
        maxOf(
            resolvedUiState.ina219VoltageV.latestTimestampMs,
            resolvedUiState.ina219CurrentMa.latestTimestampMs
        ),
        liveNowMs
    )

    val luxLatestVal = resolvedUiState.lux.latestValue
    val luxLatestText = luxLatestVal?.let { String.format(Locale.US, "%.0f lx", it) } ?: "--"
    val luxSubText = formatWindowSubText(
        summary = resolvedUiState.lux,
        formatAvg = { String.format(Locale.US, "%.0f lx", it) },
        formatBound = { String.format(Locale.US, "%.0f", it) }
    )
    val luxFreshness = TimeUtils.formatMetricFreshness(resolvedUiState.lux.latestTimestampMs, liveNowMs)

    val rssiVal = activeMeshNode?.rssi
    val hopsVal = activeMeshNode?.hopsAway

    // Strict empty-state flags
    val hasPowerData = battLatestVal != null ||
        voltLatestVal != null ||
        inaVLatest != null ||
        inaCLatest != null ||
        (powerMetrics?.hasAnyChannel == true)
    val hasAirtimeData = chUtilLatestVal != null || airUtilLatestVal != null
    val hasEnvironmentData = tempLatestVal != null ||
        humLatestVal != null ||
        pressureLatestVal != null ||
        luxLatestVal != null
    val hasRfLinkData = snrLatestVal != null || rssiVal != null
    val hasAnyCategory = hasPowerData || hasAirtimeData || hasEnvironmentData || hasRfLinkData

    val tempPoints = remember(samples) {
        samples.mapNotNull { s ->
            s.temperatureCelsius?.let { c ->
                ChartDataPoint(timestampMs = s.timestampMs, value = TemperatureUtils.celsiusToFahrenheit(c))
            }
        }
    }
    val humPoints = remember(samples) {
        samples.mapNotNull { s ->
            s.relativeHumidity?.let { h -> ChartDataPoint(timestampMs = s.timestampMs, value = h) }
        }
    }
    val pressurePoints = remember(samples) {
        samples.mapNotNull { s ->
            s.barometricPressure?.let { p -> ChartDataPoint(timestampMs = s.timestampMs, value = p) }
        }
    }
    val luxPoints = remember(samples) {
        samples.mapNotNull { s ->
            s.lux?.let { lx -> ChartDataPoint(timestampMs = s.timestampMs, value = lx) }
        }
    }
    val voltPoints = remember(samples) {
        samples.mapNotNull { s ->
            s.voltage?.let { v -> ChartDataPoint(timestampMs = s.timestampMs, value = v) }
        }
    }
    val batteryPoints = remember(samples) {
        samples.mapNotNull { s ->
            s.batteryLevel?.takeIf { it in 0..100 }?.let { b ->
                ChartDataPoint(timestampMs = s.timestampMs, value = b.toFloat())
            }
        }
    }
    val chUtilPoints = remember(samples) {
        samples.mapNotNull { s ->
            s.channelUtilization?.takeIf { it.isFinite() && it >= 0f }?.let { c ->
                ChartDataPoint(timestampMs = s.timestampMs, value = c.coerceIn(0f, 100f))
            }
        }
    }
    val airUtilTxPoints = remember(samples) {
        samples.mapNotNull { s ->
            s.airUtilTx?.takeIf { it.isFinite() && it >= 0f }?.let { a ->
                ChartDataPoint(timestampMs = s.timestampMs, value = a.coerceIn(0f, 100f))
            }
        }
    }
    val snrPoints = remember(samples) {
        samples.mapNotNull { s ->
            s.rxSnr?.takeIf { it.isFinite() }?.let { snr ->
                ChartDataPoint(timestampMs = s.timestampMs, value = snr)
            }
        }
    }

    val palette = LocalTacticalPalette.current

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!hasAnyCategory && samples.isEmpty()) {
            Surface(
                color = palette.level1CardSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(palette.cardBorderWidth, palette.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("telemetry_empty_state")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ShowChart,
                        contentDescription = null,
                        tint = palette.textMuted,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = stringResource(R.string.telemetry_no_samples_hint),
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.textSecondary
                    )
                    Text(
                        text = "Incoming BLE and live telemetry samples are throttled at 30s intervals per node.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textMuted
                    )
                }
            }
        }

        // 1. Power & Battery Group Card + Combined Voltage/Battery Chart
        if (hasPowerData) {
            val powerSampleTs = remember(samples) {
                samples.lastOrNull {
                    it.batteryLevel != null || it.voltage != null || it.envVoltage != null || it.envCurrent != null
                }?.timestampMs ?: 0L
            }
            val powerUpdateKey = listOf(
                battLatestVal,
                voltLatestVal,
                inaVLatest,
                inaCLatest,
                powerMetrics,
                powerSampleTs
            )
            val powerItems = buildList<@Composable (Modifier) -> Unit> {
                if (battLatestVal != null) {
                    add { m ->
                        TelemetryKpiCard(
                            label = "Battery",
                            value = battLatestText,
                            subValue = battSubText,
                            freshnessText = battFreshness,
                            icon = Icons.Default.BatteryChargingFull,
                            accentColor = battColor ?: NodeDirectGreen,
                            valueColor = battColor,
                            testTag = "kpi_battery_card",
                            containerColor = palette.level2MetricWell,
                            changeTrigger = battLatestVal to resolvedUiState.batteryPct.latestTimestampMs,
                            identityKey = "${selectedNodeNum}_kpi_battery_card",
                            modifier = m
                        )
                    }
                }
                if (voltLatestVal != null) {
                    add { m ->
                        TelemetryKpiCard(
                            label = "Pack Voltage",
                            value = voltLatestText,
                            subValue = voltSubText,
                            freshnessText = voltFreshness,
                            icon = Icons.Default.Speed,
                            accentColor = NodeDirectGreen,
                            testTag = "kpi_voltage_card",
                            containerColor = palette.level2MetricWell,
                            changeTrigger = voltLatestVal to resolvedUiState.voltageV.latestTimestampMs,
                            identityKey = "${selectedNodeNum}_kpi_voltage_card",
                            modifier = m
                        )
                    }
                }
                if (inaVLatest != null || inaCLatest != null) {
                    add { m ->
                        TelemetryKpiCard(
                            label = "INA219 Power",
                            value = inaLatestText,
                            subValue = inaSubText,
                            freshnessText = inaFreshness,
                            icon = Icons.Default.BatteryChargingFull,
                            accentColor = HorizonColors.Cyan,
                            testTag = "kpi_ina219_power_card",
                            containerColor = palette.level2MetricWell,
                            changeTrigger = Triple(
                                inaVLatest,
                                inaCLatest,
                                resolvedUiState.ina219VoltageV.latestTimestampMs
                            ),
                            identityKey = "${selectedNodeNum}_kpi_ina219_power_card",
                            modifier = m
                        )
                    }
                }
            }
            if (powerItems.isNotEmpty()) {
                TelemetryGroupedSectionCard(
                    title = "POWER & BATTERY",
                    accentColor = battColor ?: NodeDirectGreen,
                    updateAccentColor = HorizonColors.Emerald,
                    icon = Icons.Default.BatteryChargingFull,
                    testTag = "telemetry_group_power_card",
                    updateKey = powerUpdateKey,
                    identityKey = selectedNodeNum
                ) {
                    TelemetryTwoColumnWellGrid(items = powerItems)
                }
            }
            if (powerMetrics != null && powerMetrics.hasAnyChannel) {
                val rails = listOf(
                    Triple(1, powerMetrics.ch1Voltage, powerMetrics.ch1CurrentMa),
                    Triple(2, powerMetrics.ch2Voltage, powerMetrics.ch2CurrentMa),
                    Triple(3, powerMetrics.ch3Voltage, powerMetrics.ch3CurrentMa),
                    Triple(4, powerMetrics.ch4Voltage, powerMetrics.ch4CurrentMa),
                    Triple(5, powerMetrics.ch5Voltage, powerMetrics.ch5CurrentMa),
                    Triple(6, powerMetrics.ch6Voltage, powerMetrics.ch6CurrentMa),
                    Triple(7, powerMetrics.ch7Voltage, powerMetrics.ch7CurrentMa),
                    Triple(8, powerMetrics.ch8Voltage, powerMetrics.ch8CurrentMa)
                ).filter { (_, v, i) -> v != null || i != null }
                TacticalStatusCard(
                    statusBarColor = HorizonColors.Cyan,
                    borderColor = HorizonColors.Cyan.copy(alpha = 0.45f),
                    updateKey = powerMetrics,
                    identityKey = selectedNodeNum,
                    updateAccentColor = HorizonColors.Emerald,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("telemetry_power_metrics_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val railsFlash = LocalCardLiveUpdateFlashState.current
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "INA219 Power Rails",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = HorizonColors.Cyan
                            )
                            LiveUpdateBadgePill(
                                visible = railsFlash?.showBadge == true,
                                accentColor = HorizonColors.Emerald,
                                testTag = "telemetry_power_metrics_updated_pill"
                            )
                        }
                        rails.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                pair.forEach { (ch, v, i) ->
                                    val valText = v?.let { String.format(Locale.US, "%.2f V", it) } ?: "--"
                                    val subText = i?.let { String.format(Locale.US, "%.0f mA", it) } ?: "Current --"
                                    TelemetryKpiCard(
                                        label = "INA219 Ch$ch",
                                        value = valText,
                                        subValue = subText,
                                        freshnessText = "",
                                        icon = Icons.Default.BatteryChargingFull,
                                        accentColor = HorizonColors.Cyan,
                                        testTag = "kpi_ina219_ch$ch",
                                        containerColor = palette.level2MetricWell,
                                        changeTrigger = v to i,
                                        identityKey = "${selectedNodeNum}_kpi_ina219_ch$ch",
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
            if (voltPoints.isNotEmpty() || batteryPoints.isNotEmpty()) {
                CombinedDualSeriesChartCard(
                    title = "Voltage (V) & Battery (%) History",
                    primarySeries = voltPoints,
                    primaryLabel = "V",
                    primaryColor = NodeDirectGreen,
                    primaryDecimals = 2,
                    primaryUnit = "V",
                    secondarySeries = batteryPoints,
                    secondaryLabel = "Batt",
                    secondaryColor = HorizonColors.Cyan,
                    secondaryDecimals = 0,
                    secondaryUnit = "%",
                    testTag = "chart_power_voltage_battery"
                )
            }
        }

        // 2. Airtime & Channel Load Group Card + Combined Chart
        if (hasAirtimeData) {
            val airtimeSampleTs = remember(samples) {
                samples.lastOrNull {
                    it.channelUtilization != null || it.airUtilTx != null
                }?.timestampMs ?: 0L
            }
            val airtimeUpdateKey = listOf(
                chUtilLatestVal,
                airUtilLatestVal,
                activeMeshNode?.lastChUtilTimestampMs,
                airtimeSampleTs
            )
            val airtimeItems = buildList<@Composable (Modifier) -> Unit> {
                if (chUtilLatestVal != null) {
                    add { m ->
                        TelemetryKpiCard(
                            label = stringResource(R.string.telemetry_kpi_chutil_title),
                            value = chUtilLatestText,
                            subValue = chUtilSubText,
                            freshnessText = chUtilFreshness,
                            icon = Icons.Rounded.GraphicEq,
                            accentColor = chUtilAccent,
                            valueColor = chUtilAccent,
                            testTag = "kpi_chutil_card",
                            containerColor = palette.level2MetricWell,
                            changeTrigger = chUtilLatestVal to resolvedUiState.chUtilPct.latestTimestampMs,
                            identityKey = "${selectedNodeNum}_kpi_chutil_card",
                            modifier = m
                        )
                    }
                }
                if (airUtilLatestVal != null) {
                    add { m ->
                        TelemetryKpiCard(
                            label = stringResource(R.string.telemetry_kpi_airutil_title),
                            value = airUtilLatestText,
                            subValue = airUtilSubText,
                            freshnessText = airUtilFreshness,
                            icon = Icons.Default.Sensors,
                            accentColor = HorizonColors.Cyan,
                            testTag = "kpi_airutil_tx_card",
                            containerColor = palette.level2MetricWell,
                            changeTrigger = airUtilLatestVal to resolvedUiState.airUtilTxPct.latestTimestampMs,
                            identityKey = "${selectedNodeNum}_kpi_airutil_tx_card",
                            modifier = m
                        )
                    }
                }
            }
            if (airtimeItems.isNotEmpty()) {
                TelemetryGroupedSectionCard(
                    title = "AIRTIME & CHANNEL LOAD",
                    accentColor = chUtilAccent,
                    updateAccentColor = chUtilAccent,
                    icon = Icons.Rounded.GraphicEq,
                    testTag = "telemetry_group_airtime_card",
                    updateKey = airtimeUpdateKey,
                    identityKey = selectedNodeNum
                ) {
                    TelemetryTwoColumnWellGrid(items = airtimeItems)
                }
            }
            if (chUtilPoints.isNotEmpty() || airUtilTxPoints.isNotEmpty()) {
                ChannelUtilizationChartCard(
                    chUtilPoints = chUtilPoints,
                    airUtilTxPoints = airUtilTxPoints
                )
            }
        }

        // 3. Environment & Weather Group Card + Combined Temp/Humidity/Pressure Chart
        if (hasEnvironmentData) {
            val envSampleTs = remember(samples) {
                samples.lastOrNull {
                    it.temperatureCelsius != null ||
                        it.relativeHumidity != null ||
                        it.barometricPressure != null ||
                        it.lux != null
                }?.timestampMs ?: 0L
            }
            val envUpdateKey = listOf(
                tempLatestVal,
                humLatestVal,
                pressureLatestVal,
                luxLatestVal,
                envSampleTs
            )
            val envItems = buildList<@Composable (Modifier) -> Unit> {
                if (tempLatestVal != null) {
                    add { m ->
                        TelemetryKpiCard(
                            label = "Temperature",
                            value = tempLatestText,
                            subValue = tempSubText,
                            freshnessText = tempFreshness,
                            icon = Icons.Default.DeviceThermostat,
                            accentColor = NodeSelfAmber,
                            testTag = "kpi_temp_card",
                            containerColor = palette.level2MetricWell,
                            changeTrigger = tempLatestVal to resolvedUiState.temperatureF.latestTimestampMs,
                            identityKey = "${selectedNodeNum}_kpi_temp_card",
                            modifier = m
                        )
                    }
                }
                if (humLatestVal != null) {
                    add { m ->
                        TelemetryKpiCard(
                            label = "Humidity",
                            value = humLatestText,
                            subValue = humSubText,
                            freshnessText = humFreshness,
                            icon = Icons.Default.WaterDrop,
                            accentColor = NodeMultiHopSky,
                            testTag = "kpi_humidity_card",
                            containerColor = palette.level2MetricWell,
                            changeTrigger = humLatestVal to resolvedUiState.humidityPct.latestTimestampMs,
                            identityKey = "${selectedNodeNum}_kpi_humidity_card",
                            modifier = m
                        )
                    }
                }
                if (pressureLatestVal != null) {
                    add { m ->
                        TelemetryKpiCard(
                            label = "Pressure",
                            value = pressureLatestText,
                            subValue = pressureSubText,
                            freshnessText = pressureFreshness,
                            icon = Icons.Default.Sensors,
                            accentColor = NodeFavoritePurple,
                            testTag = "kpi_pressure_card",
                            containerColor = palette.level2MetricWell,
                            changeTrigger = pressureLatestVal to resolvedUiState.pressureHpa.latestTimestampMs,
                            identityKey = "${selectedNodeNum}_kpi_pressure_card",
                            modifier = m
                        )
                    }
                }
                if (luxLatestVal != null) {
                    add { m ->
                        TelemetryKpiCard(
                            label = "Illuminance",
                            value = luxLatestText,
                            subValue = luxSubText,
                            freshnessText = luxFreshness,
                            icon = Icons.Default.LightMode,
                            accentColor = NodeSelfAmber,
                            testTag = "kpi_lux_card",
                            containerColor = palette.level2MetricWell,
                            changeTrigger = luxLatestVal to resolvedUiState.lux.latestTimestampMs,
                            identityKey = "${selectedNodeNum}_kpi_lux_card",
                            modifier = m
                        )
                    }
                }
            }
            if (envItems.isNotEmpty()) {
                TelemetryGroupedSectionCard(
                    title = "ENVIRONMENT & WEATHER",
                    accentColor = NodeSelfAmber,
                    updateAccentColor = HorizonColors.Amber,
                    icon = Icons.Default.DeviceThermostat,
                    testTag = "telemetry_group_environment_card",
                    updateKey = envUpdateKey,
                    identityKey = selectedNodeNum
                ) {
                    TelemetryTwoColumnWellGrid(items = envItems)
                }
            }
            if (tempPoints.isNotEmpty() || humPoints.isNotEmpty() || pressurePoints.isNotEmpty()) {
                CombinedEnvironmentChartCard(
                    tempPoints = tempPoints,
                    humPoints = humPoints,
                    pressurePoints = pressurePoints
                )
            }
            if (luxPoints.isNotEmpty()) {
                ScrubbableTelemetryChartCard(
                    title = "Illuminance (Lux)",
                    points = luxPoints,
                    lineColor = NodeFavoritePurple,
                    unitSuffix = " lx",
                    decimals = 0,
                    emptyLabel = "No lux readings",
                    testTag = "chart_lux"
                )
            }
        }

        // 4. RF Link Quality Group Card + SNR Stability Chart
        if (hasRfLinkData) {
            val rfSampleTs = remember(samples) {
                samples.lastOrNull { it.rxSnr != null }?.timestampMs ?: 0L
            }
            val rfLinkUpdateKey = listOf(
                snrLatestVal,
                rssiVal,
                hopsVal,
                activeMeshNode?.viaMqtt,
                activeMeshNode?.lastHeard,
                rfSampleTs
            )
            val rfItems = buildList<@Composable (Modifier) -> Unit> {
                if (snrLatestVal != null) {
                    add { m ->
                        TelemetryKpiCard(
                            label = "SNR",
                            value = snrLatestText,
                            subValue = snrSubText,
                            freshnessText = snrFreshness,
                            icon = Icons.Default.Sensors,
                            accentColor = snrColor ?: NodeMultiHopSky,
                            valueColor = snrColor,
                            testTag = "kpi_snr_card",
                            containerColor = palette.level2MetricWell,
                            changeTrigger = snrLatestVal to resolvedUiState.snrDb.latestTimestampMs,
                            identityKey = "${selectedNodeNum}_kpi_snr_card",
                            modifier = m
                        )
                    }
                }
                if (rssiVal != null) {
                    add { m ->
                        TelemetryKpiCard(
                            label = "RSSI",
                            value = "$rssiVal dBm",
                            subValue = "Live radio link",
                            freshnessText = "",
                            icon = Icons.Rounded.Router,
                            accentColor = HorizonColors.Cyan,
                            testTag = "kpi_rssi_card",
                            containerColor = palette.level2MetricWell,
                            changeTrigger = rssiVal to activeMeshNode?.lastHeard,
                            identityKey = "${selectedNodeNum}_kpi_rssi_card",
                            modifier = m
                        )
                    }
                }
                if (hopsVal != null) {
                    val hopsText = when (hopsVal) {
                        0 -> "Direct (0)"
                        1 -> "1 hop"
                        else -> "$hopsVal hops"
                    }
                    add { m ->
                        TelemetryKpiCard(
                            label = "Hop Count",
                            value = hopsText,
                            subValue = if (activeMeshNode?.viaMqtt == true) "Via MQTT" else "Over RF",
                            freshnessText = "",
                            icon = Icons.Default.Timeline,
                            accentColor = if (hopsVal == 0) HorizonColors.Emerald else HorizonColors.Amber,
                            testTag = "kpi_hops_card",
                            containerColor = palette.level2MetricWell,
                            changeTrigger = hopsVal to activeMeshNode?.viaMqtt,
                            identityKey = "${selectedNodeNum}_kpi_hops_card",
                            modifier = m
                        )
                    }
                }
            }
            if (rfItems.isNotEmpty()) {
                TelemetryGroupedSectionCard(
                    title = "RF LINK QUALITY",
                    accentColor = snrColor ?: HorizonColors.Cyan,
                    updateAccentColor = HorizonColors.Cyan,
                    icon = Icons.Default.Sensors,
                    testTag = "telemetry_group_rf_link_card",
                    updateKey = rfLinkUpdateKey,
                    identityKey = selectedNodeNum
                ) {
                    TelemetryTwoColumnWellGrid(items = rfItems)
                }
            }
            if (snrPoints.isNotEmpty()) {
                ScrubbableTelemetryChartCard(
                    title = "SNR Signal Stability (dB)",
                    points = snrPoints,
                    lineColor = snrColor ?: HorizonColors.Cyan,
                    unitSuffix = " dB",
                    decimals = 1,
                    emptyLabel = "No SNR readings in timeframe",
                    testTag = "chart_rf_snr"
                )
            }
        }

        // Clickable Received Telemetry Records summary bar -> TelemetryRecordsSheet
        TacticalStatusCard(
            statusBarColor = HorizonColors.Cyan,
            onClick = onOpenRecordsSheet,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("telemetry_received_records_bar")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        tint = HorizonColors.Cyan,
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = stringResource(R.string.telemetry_received_records_fmt, allNodeSamples.size),
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp).tnum(),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = "Open raw telemetry records",
                    tint = HorizonColors.Cyan,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        if (showWeatherOverview) {
            WeatherNetworkOverviewCard(
                rows = weatherOverviewRows,
                selectedNodeNum = selectedNodeNum,
                onSelectNodeNum = onSelectNodeNum,
                onToggleNodeFavorite = onToggleNodeFavorite,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun TelemetryGroupedSectionCard(
    title: String,
    accentColor: Color,
    icon: ImageVector,
    testTag: String,
    updateKey: Any? = null,
    identityKey: Any? = Unit,
    updateAccentColor: Color = accentColor,
    content: @Composable () -> Unit
) {
    TacticalStatusCard(
        statusBarColor = accentColor,
        updateKey = updateKey,
        identityKey = identityKey,
        updateAccentColor = updateAccentColor,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        val cardFlash = LocalCardLiveUpdateFlashState.current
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
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = title,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.7.sp,
                        color = accentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                LiveUpdateBadgePill(
                    visible = cardFlash?.showBadge == true,
                    accentColor = cardFlash?.accentColor ?: updateAccentColor,
                    testTag = "${testTag}_updated_pill"
                )
            }
            content()
        }
    }
}

@Composable
private fun TelemetryTwoColumnWellGrid(
    items: List<@Composable (Modifier) -> Unit>
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(2).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowItems.forEach { cell ->
                    cell(Modifier.weight(1f))
                }
                if (rowItems.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun TelemetryKpiCard(
    label: String,
    value: String,
    subValue: String,
    freshnessText: String,
    icon: ImageVector,
    accentColor: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    valueColor: Color? = null,
    containerColor: Color? = null,
    changeTrigger: Any? = value,
    identityKey: Any? = testTag
) {
    AnimatedMetricWell(
        label = label,
        value = value,
        subValue = subValue,
        freshnessText = freshnessText,
        icon = icon,
        accentColor = accentColor,
        valueColor = valueColor,
        containerColor = containerColor,
        changeTrigger = changeTrigger,
        identityKey = identityKey,
        shape = RoundedCornerShape(12.dp),
        valueFontSize = 22.sp,
        unitFontSize = 14.sp,
        subMaxLines = 1,
        padding = PaddingValues(horizontal = 10.dp, vertical = 9.dp),
        leadingAccentBar = true,
        modifier = modifier.testTag(testTag)
    )
}

private data class ChartDataPoint(
    val timestampMs: Long,
    val value: Float
)

private val chartTimeFormatter = DateTimeFormatter.ofPattern("MM/dd HH:mm", Locale.US)
    .withZone(ZoneId.systemDefault())

@Composable
private fun ScrubbableTelemetryChartCard(
    title: String,
    points: List<ChartDataPoint>,
    lineColor: Color,
    unitSuffix: String,
    decimals: Int,
    emptyLabel: String,
    testTag: String
) {
    val palette = LocalTacticalPalette.current
    var scrubbedIndex by remember(points) { mutableIntStateOf(-1) }
    val activePoint = points.getOrNull(scrubbedIndex) ?: points.lastOrNull()

    TacticalStatusCard(
        statusBarColor = lineColor,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary
                )
                if (activePoint != null) {
                    val valueStr = String.format(Locale.US, "%.${decimals}f%s", activePoint.value, unitSuffix)
                    val timeStr = chartTimeFormatter.format(Instant.ofEpochMilli(activePoint.timestampMs))
                    Text(
                        text = formatMetricAnnotatedString("$valueStr • $timeStr", palette.textUnitSuffix, 12.sp),
                        style = MaterialTheme.typography.labelSmall.tnum(),
                        fontFamily = JetBrainsMonoFontFamily,
                        color = lineColor
                    )
                }
            }

            if (points.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(84.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.level0Backdrop),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = emptyLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textMuted
                    )
                }
            } else {
                val minVal = remember(points) { points.minOf { it.value } }
                val maxVal = remember(points) { points.maxOf { it.value } }
                val span = (maxVal - minVal).takeIf { it > 1e-4f } ?: 1f
                val paddedMin = minVal - span * 0.1f
                val paddedMax = maxVal + span * 0.1f
                val paddedSpan = (paddedMax - paddedMin).coerceAtLeast(1e-4f)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(132.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.level0Backdrop)
                        .border(1.dp, palette.wellBorder, RoundedCornerShape(10.dp))
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp, vertical = 10.dp)
                            .pointerInput(points) {
                                detectTapGestures { offset ->
                                    if (points.size > 1 && size.width > 0) {
                                        val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                        scrubbedIndex = (frac * (points.size - 1)).roundToInt()
                                    } else {
                                        scrubbedIndex = 0
                                    }
                                }
                            }
                            .pointerInput(points) {
                                detectHorizontalDragGestures(
                                    onHorizontalDrag = { change, _ ->
                                        change.consume()
                                        if (points.size > 1 && size.width > 0) {
                                            val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                            scrubbedIndex = (frac * (points.size - 1)).roundToInt()
                                        }
                                    }
                                )
                            }
                    ) {
                        val w = size.width
                        val h = size.height
                        if (w <= 0f || h <= 0f) return@Canvas

                        // Horizontal tactical grid lines
                        val gridColor = Color(0xFF1E293B)
                        for (g in 0..3) {
                            val gy = h * (g / 3f)
                            drawLine(
                                color = gridColor,
                                start = Offset(0f, gy),
                                end = Offset(w, gy),
                                strokeWidth = 1f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                            )
                        }

                        val coords = points.mapIndexed { idx, pt ->
                            val x = if (points.size == 1) w * 0.5f else w * (idx.toFloat() / (points.size - 1))
                            val yNorm = ((pt.value - paddedMin) / paddedSpan).coerceIn(0f, 1f)
                            val y = h - yNorm * h
                            Offset(x, y)
                        }

                        if (coords.size >= 2) {
                            val linePath = Path().apply {
                                moveTo(coords.first().x, coords.first().y)
                                for (i in 1 until coords.size) {
                                    lineTo(coords[i].x, coords[i].y)
                                }
                            }
                            val fillPath = Path().apply {
                                addPath(linePath)
                                lineTo(coords.last().x, h)
                                lineTo(coords.first().x, h)
                                close()
                            }
                            drawPath(
                                path = fillPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        lineColor.copy(alpha = 0.28f),
                                        lineColor.copy(alpha = 0.02f)
                                    )
                                )
                            )
                            drawPath(
                                path = linePath,
                                color = lineColor,
                                style = Stroke(
                                    width = 2.6.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        } else {
                            drawCircle(
                                color = lineColor,
                                radius = 5.dp.toPx(),
                                center = coords.first()
                            )
                        }

                        val highlightIdx = scrubbedIndex.takeIf { it in coords.indices } ?: coords.lastIndex
                        val focusOffset = coords[highlightIdx]
                        drawLine(
                            color = palette.textPrimary.copy(alpha = 0.45f),
                            start = Offset(focusOffset.x, 0f),
                            end = Offset(focusOffset.x, h),
                            strokeWidth = 1.5f
                        )
                        drawCircle(
                            color = palette.level0Backdrop,
                            radius = 6.dp.toPx(),
                            center = focusOffset
                        )
                        drawCircle(
                            color = lineColor,
                            radius = 4.dp.toPx(),
                            center = focusOffset
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopStart)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = formatMetricAnnotatedString(
                                String.format(Locale.US, "Max %.${decimals}f%s", maxVal, unitSuffix),
                                palette.textUnitSuffix,
                                12.sp
                            ),
                            style = MaterialTheme.typography.labelSmall.tnum(),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = palette.textMuted
                        )
                        Text(
                            text = formatMetricAnnotatedString(
                                String.format(Locale.US, "Min %.${decimals}f%s", minVal, unitSuffix),
                                palette.textUnitSuffix,
                                12.sp
                            ),
                            style = MaterialTheme.typography.labelSmall.tnum(),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = palette.textMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelUtilizationChartCard(
    chUtilPoints: List<ChartDataPoint>,
    airUtilTxPoints: List<ChartDataPoint>
) {
    val palette = LocalTacticalPalette.current
    val primaryPoints = chUtilPoints.ifEmpty { airUtilTxPoints }
    var scrubbedIndex by remember(primaryPoints) { mutableIntStateOf(-1) }
    var showAirTxOverlay by rememberSaveable { mutableStateOf(true) }
    val activePrimary = primaryPoints.getOrNull(scrubbedIndex) ?: primaryPoints.lastOrNull()
    val activeAirTx = remember(activePrimary, airUtilTxPoints) {
        if (activePrimary == null || airUtilTxPoints.isEmpty()) null
        else airUtilTxPoints.minByOrNull { kotlin.math.abs(it.timestampMs - activePrimary.timestampMs) }
    }

    TacticalStatusCard(
        statusBarColor = HorizonColors.Amber,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("chart_ch_util_pct")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Channel Utilization History (%)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (activePrimary != null) {
                    val primaryStr = if (chUtilPoints.isNotEmpty()) {
                        String.format(Locale.US, "%.1f%%", activePrimary.value)
                    } else {
                        String.format(Locale.US, "Tx %.1f%%", activePrimary.value)
                    }
                    val timeStr = chartTimeFormatter.format(Instant.ofEpochMilli(activePrimary.timestampMs))
                    Text(
                        text = formatMetricAnnotatedString("$primaryStr • $timeStr", palette.textUnitSuffix, 12.sp),
                        style = MaterialTheme.typography.labelSmall.tnum(),
                        fontFamily = JetBrainsMonoFontFamily,
                        color = HorizonColors.Amber
                    )
                }
            }

            if (airUtilTxPoints.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "15% Warn • 25% Congested",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = palette.textMuted
                        )
                        if (showAirTxOverlay && activeAirTx != null) {
                            Text(
                                text = formatMetricAnnotatedString(
                                    String.format(Locale.US, "AirTX %.1f%%", activeAirTx.value),
                                    palette.textUnitSuffix,
                                    12.sp
                                ),
                                style = MaterialTheme.typography.labelSmall.tnum(),
                                fontFamily = JetBrainsMonoFontFamily,
                                color = HorizonColors.Cyan
                            )
                        }
                    }
                    Surface(
                        color = if (showAirTxOverlay) HorizonColors.Cyan.copy(alpha = 0.16f) else palette.level2MetricWell,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (showAirTxOverlay) HorizonColors.Cyan else palette.wellBorder
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showAirTxOverlay = !showAirTxOverlay }
                            .testTag("chart_ch_util_airtx_toggle")
                    ) {
                        Text(
                            text = if (showAirTxOverlay) "AirUtilTX ON" else "AirUtilTX OFF",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (showAirTxOverlay) HorizonColors.Cyan else palette.textMuted,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            val rawMax = remember(chUtilPoints, airUtilTxPoints, showAirTxOverlay) {
                val cMax = chUtilPoints.maxOfOrNull { it.value } ?: 0f
                val aMax = if (showAirTxOverlay) airUtilTxPoints.maxOfOrNull { it.value } ?: 0f else 0f
                maxOf(cMax, aMax)
            }
            val scaleMax = remember(rawMax) { maxOf(28f, rawMax * 1.15f).coerceAtMost(100f) }
            val scaleMin = 0f
            val scaleSpan = (scaleMax - scaleMin).coerceAtLeast(1f)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.level0Backdrop)
                    .border(1.dp, palette.wellBorder, RoundedCornerShape(10.dp))
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp, vertical = 10.dp)
                        .pointerInput(primaryPoints) {
                            detectTapGestures { offset ->
                                if (primaryPoints.size > 1 && size.width > 0) {
                                    val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    scrubbedIndex = (frac * (primaryPoints.size - 1)).roundToInt()
                                } else {
                                    scrubbedIndex = 0
                                }
                            }
                        }
                        .pointerInput(primaryPoints) {
                            detectHorizontalDragGestures(
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    if (primaryPoints.size > 1 && size.width > 0) {
                                        val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                        scrubbedIndex = (frac * (primaryPoints.size - 1)).roundToInt()
                                    }
                                }
                            )
                        }
                ) {
                    val w = size.width
                    val h = size.height
                    if (w <= 0f || h <= 0f) return@Canvas

                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                    val warnY = h - ((15f - scaleMin) / scaleSpan).coerceIn(0f, 1f) * h
                    val critY = h - ((25f - scaleMin) / scaleSpan).coerceIn(0f, 1f) * h

                    drawLine(
                        color = HorizonColors.Amber.copy(alpha = 0.65f),
                        start = Offset(0f, warnY),
                        end = Offset(w, warnY),
                        strokeWidth = 1.3.dp.toPx(),
                        pathEffect = dashEffect
                    )
                    drawLine(
                        color = HorizonColors.Crimson.copy(alpha = 0.72f),
                        start = Offset(0f, critY),
                        end = Offset(w, critY),
                        strokeWidth = 1.3.dp.toPx(),
                        pathEffect = dashEffect
                    )

                    fun plotSeries(series: List<ChartDataPoint>, color: Color, fillArea: Boolean) {
                        if (series.isEmpty()) return
                        val coords = series.mapIndexed { idx, pt ->
                            val x = if (series.size == 1) w * 0.5f else w * (idx.toFloat() / (series.size - 1))
                            val yNorm = ((pt.value - scaleMin) / scaleSpan).coerceIn(0f, 1f)
                            Offset(x, h - yNorm * h)
                        }
                        if (coords.size >= 2) {
                            val linePath = Path().apply {
                                moveTo(coords.first().x, coords.first().y)
                                for (i in 1 until coords.size) {
                                    lineTo(coords[i].x, coords[i].y)
                                }
                            }
                            if (fillArea) {
                                val fillPath = Path().apply {
                                    addPath(linePath)
                                    lineTo(coords.last().x, h)
                                    lineTo(coords.first().x, h)
                                    close()
                                }
                                drawPath(
                                    path = fillPath,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(color.copy(alpha = 0.25f), color.copy(alpha = 0.02f))
                                    )
                                )
                            }
                            drawPath(
                                path = linePath,
                                color = color,
                                style = Stroke(
                                    width = 2.4.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        } else {
                            drawCircle(color = color, radius = 4.5.dp.toPx(), center = coords.first())
                        }
                    }

                    if (chUtilPoints.isNotEmpty()) {
                        plotSeries(chUtilPoints, HorizonColors.Amber, fillArea = true)
                    }
                    if (showAirTxOverlay && airUtilTxPoints.isNotEmpty()) {
                        plotSeries(airUtilTxPoints, HorizonColors.Cyan, fillArea = chUtilPoints.isEmpty())
                    }

                    val highlightIdx = scrubbedIndex.takeIf { it in primaryPoints.indices } ?: primaryPoints.lastIndex
                    val pt = primaryPoints[highlightIdx]
                    val fx = if (primaryPoints.size == 1) w * 0.5f else w * (highlightIdx.toFloat() / (primaryPoints.size - 1))
                    val fy = h - ((pt.value - scaleMin) / scaleSpan).coerceIn(0f, 1f) * h
                    drawLine(
                        color = palette.textPrimary.copy(alpha = 0.45f),
                        start = Offset(fx, 0f),
                        end = Offset(fx, h),
                        strokeWidth = 1.5f
                    )
                    drawCircle(color = palette.level0Backdrop, radius = 5.5.dp.toPx(), center = Offset(fx, fy))
                    drawCircle(color = HorizonColors.Amber, radius = 3.8.dp.toPx(), center = Offset(fx, fy))
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopStart)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatMetricAnnotatedString(
                            String.format(Locale.US, "Peak %.1f%%", rawMax),
                            palette.textUnitSuffix,
                            12.sp
                        ),
                        style = MaterialTheme.typography.labelSmall.tnum(),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        color = palette.textMuted
                    )
                    Text(
                        text = "25% • 15% ref",
                        style = MaterialTheme.typography.labelSmall.tnum(),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        color = HorizonColors.Amber
                    )
                }
            }
        }
    }
}

@Composable
private fun CombinedDualSeriesChartCard(
    title: String,
    primarySeries: List<ChartDataPoint>,
    primaryLabel: String,
    primaryColor: Color,
    primaryDecimals: Int,
    primaryUnit: String,
    secondarySeries: List<ChartDataPoint>,
    secondaryLabel: String,
    secondaryColor: Color,
    secondaryDecimals: Int,
    secondaryUnit: String,
    testTag: String
) {
    val palette = LocalTacticalPalette.current
    val scrubSource = primarySeries.ifEmpty { secondarySeries }
    if (scrubSource.isEmpty()) return
    var scrubbedIndex by remember(scrubSource) { mutableIntStateOf(-1) }
    val activePrimary = scrubSource.getOrNull(scrubbedIndex) ?: scrubSource.lastOrNull()
    val activeSecondary = remember(activePrimary, primarySeries, secondarySeries) {
        if (activePrimary == null) null
        else if (primarySeries.isNotEmpty() && secondarySeries.isNotEmpty()) {
            secondarySeries.minByOrNull { kotlin.math.abs(it.timestampMs - activePrimary.timestampMs) }
        } else null
    }

    TacticalStatusCard(
        statusBarColor = primaryColor,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (activePrimary != null) {
                    val pFmt = if (primarySeries.isNotEmpty()) {
                        String.format(Locale.US, "%s %.${primaryDecimals}f%s", primaryLabel, activePrimary.value, primaryUnit)
                    } else {
                        String.format(Locale.US, "%s %.${secondaryDecimals}f%s", secondaryLabel, activePrimary.value, secondaryUnit)
                    }
                    val sFmt = activeSecondary?.let {
                        String.format(Locale.US, " • %s %.${secondaryDecimals}f%s", secondaryLabel, it.value, secondaryUnit)
                    }.orEmpty()
                    Text(
                        text = formatMetricAnnotatedString("$pFmt$sFmt", palette.textUnitSuffix, 12.sp),
                        style = MaterialTheme.typography.labelSmall.tnum(),
                        fontFamily = JetBrainsMonoFontFamily,
                        color = primaryColor,
                        maxLines = 1
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.level0Backdrop)
                    .border(1.dp, palette.wellBorder, RoundedCornerShape(10.dp))
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp, vertical = 10.dp)
                        .pointerInput(scrubSource) {
                            detectTapGestures { offset ->
                                if (scrubSource.size > 1 && size.width > 0) {
                                    val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    scrubbedIndex = (frac * (scrubSource.size - 1)).roundToInt()
                                } else {
                                    scrubbedIndex = 0
                                }
                            }
                        }
                        .pointerInput(scrubSource) {
                            detectHorizontalDragGestures { change, _ ->
                                change.consume()
                                if (scrubSource.size > 1 && size.width > 0) {
                                    val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    scrubbedIndex = (frac * (scrubSource.size - 1)).roundToInt()
                                }
                            }
                        }
                ) {
                    val w = size.width
                    val h = size.height
                    if (w <= 0f || h <= 0f) return@Canvas

                    val gridColor = Color(0xFF1E293B)
                    for (g in 0..3) {
                        val gy = h * (g / 3f)
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, gy),
                            end = Offset(w, gy),
                            strokeWidth = 1f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                        )
                    }

                    fun drawNormalizedSeries(series: List<ChartDataPoint>, color: Color, fillArea: Boolean) {
                        if (series.isEmpty()) return
                        val minV = series.minOf { it.value }
                        val maxV = series.maxOf { it.value }
                        val span = (maxV - minV).takeIf { it > 1e-4f } ?: 1f
                        val pMin = minV - span * 0.1f
                        val pSpan = (span * 1.2f).coerceAtLeast(1e-4f)
                        val coords = series.mapIndexed { idx, pt ->
                            val x = if (series.size == 1) w * 0.5f else w * (idx.toFloat() / (series.size - 1))
                            val yNorm = ((pt.value - pMin) / pSpan).coerceIn(0f, 1f)
                            Offset(x, h - yNorm * h)
                        }
                        if (coords.size >= 2) {
                            val linePath = Path().apply {
                                moveTo(coords.first().x, coords.first().y)
                                for (i in 1 until coords.size) lineTo(coords[i].x, coords[i].y)
                            }
                            if (fillArea) {
                                val fillPath = Path().apply {
                                    addPath(linePath)
                                    lineTo(coords.last().x, h)
                                    lineTo(coords.first().x, h)
                                    close()
                                }
                                drawPath(
                                    path = fillPath,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(color.copy(alpha = 0.22f), color.copy(alpha = 0.02f))
                                    )
                                )
                            }
                            drawPath(
                                path = linePath,
                                color = color,
                                style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        } else {
                            drawCircle(color = color, radius = 4.5.dp.toPx(), center = coords.first())
                        }
                    }

                    if (primarySeries.isNotEmpty()) {
                        drawNormalizedSeries(primarySeries, primaryColor, fillArea = true)
                    }
                    if (secondarySeries.isNotEmpty()) {
                        drawNormalizedSeries(secondarySeries, secondaryColor, fillArea = primarySeries.isEmpty())
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (primarySeries.isNotEmpty()) {
                        HeatLegendDot(primaryColor, primaryLabel)
                    }
                    if (secondarySeries.isNotEmpty()) {
                        HeatLegendDot(secondaryColor, secondaryLabel)
                    }
                }
            }
        }
    }
}

@Composable
private fun CombinedEnvironmentChartCard(
    tempPoints: List<ChartDataPoint>,
    humPoints: List<ChartDataPoint>,
    pressurePoints: List<ChartDataPoint>
) {
    val palette = LocalTacticalPalette.current
    var showPressureOverlay by rememberSaveable { mutableStateOf(false) }
    val primarySeries = tempPoints.ifEmpty { if (humPoints.isNotEmpty()) humPoints else pressurePoints }
    if (primarySeries.isEmpty()) return
    var scrubbedIndex by remember(primarySeries) { mutableIntStateOf(-1) }
    val activePoint = primarySeries.getOrNull(scrubbedIndex) ?: primarySeries.lastOrNull()

    TacticalStatusCard(
        statusBarColor = NodeSelfAmber,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("chart_env_temp_humidity")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Temperature (°F) & Humidity (%)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (activePoint != null) {
                    val timeStr = chartTimeFormatter.format(Instant.ofEpochMilli(activePoint.timestampMs))
                    val tMatch = tempPoints.minByOrNull { kotlin.math.abs(it.timestampMs - activePoint.timestampMs) }
                    val hMatch = humPoints.minByOrNull { kotlin.math.abs(it.timestampMs - activePoint.timestampMs) }
                    val pMatch = if (showPressureOverlay) {
                        pressurePoints.minByOrNull { kotlin.math.abs(it.timestampMs - activePoint.timestampMs) }
                    } else null
                    val summary = buildList {
                        tMatch?.let { add(String.format(Locale.US, "%.1f°F", it.value)) }
                        hMatch?.let { add(String.format(Locale.US, "%.0f%%", it.value)) }
                        pMatch?.let { add(String.format(Locale.US, "%.0f hPa", it.value)) }
                        add(timeStr)
                    }.joinToString(" • ")
                    Text(
                        text = formatMetricAnnotatedString(summary, palette.textUnitSuffix, 12.sp),
                        style = MaterialTheme.typography.labelSmall.tnum(),
                        fontFamily = JetBrainsMonoFontFamily,
                        color = NodeSelfAmber,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (pressurePoints.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Surface(
                        color = if (showPressureOverlay) NodeFavoritePurple.copy(alpha = 0.16f) else palette.level2MetricWell,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(
                            1.dp,
                            if (showPressureOverlay) NodeFavoritePurple else palette.wellBorder
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showPressureOverlay = !showPressureOverlay }
                            .testTag("chart_env_pressure_toggle")
                    ) {
                        Text(
                            text = if (showPressureOverlay) "Pressure ON" else "Pressure OFF",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (showPressureOverlay) NodeFavoritePurple else palette.textMuted,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(136.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.level0Backdrop)
                    .border(1.dp, palette.wellBorder, RoundedCornerShape(10.dp))
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp, vertical = 10.dp)
                        .pointerInput(primarySeries) {
                            detectTapGestures { offset ->
                                if (primarySeries.size > 1 && size.width > 0) {
                                    val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    scrubbedIndex = (frac * (primarySeries.size - 1)).roundToInt()
                                } else {
                                    scrubbedIndex = 0
                                }
                            }
                        }
                        .pointerInput(primarySeries) {
                            detectHorizontalDragGestures { change, _ ->
                                change.consume()
                                if (primarySeries.size > 1 && size.width > 0) {
                                    val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    scrubbedIndex = (frac * (primarySeries.size - 1)).roundToInt()
                                }
                            }
                        }
                ) {
                    val w = size.width
                    val h = size.height
                    if (w <= 0f || h <= 0f) return@Canvas

                    val gridColor = Color(0xFF1E293B)
                    for (g in 0..3) {
                        val gy = h * (g / 3f)
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, gy),
                            end = Offset(w, gy),
                            strokeWidth = 1f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                        )
                    }

                    fun drawNormalized(series: List<ChartDataPoint>, color: Color, fillArea: Boolean) {
                        if (series.isEmpty()) return
                        val minV = series.minOf { it.value }
                        val maxV = series.maxOf { it.value }
                        val span = (maxV - minV).takeIf { it > 1e-4f } ?: 1f
                        val pMin = minV - span * 0.1f
                        val pSpan = (span * 1.2f).coerceAtLeast(1e-4f)
                        val coords = series.mapIndexed { idx, pt ->
                            val x = if (series.size == 1) w * 0.5f else w * (idx.toFloat() / (series.size - 1))
                            val yNorm = ((pt.value - pMin) / pSpan).coerceIn(0f, 1f)
                            Offset(x, h - yNorm * h)
                        }
                        if (coords.size >= 2) {
                            val linePath = Path().apply {
                                moveTo(coords.first().x, coords.first().y)
                                for (i in 1 until coords.size) lineTo(coords[i].x, coords[i].y)
                            }
                            if (fillArea) {
                                val fillPath = Path().apply {
                                    addPath(linePath)
                                    lineTo(coords.last().x, h)
                                    lineTo(coords.first().x, h)
                                    close()
                                }
                                drawPath(
                                    path = fillPath,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(color.copy(alpha = 0.22f), color.copy(alpha = 0.02f))
                                    )
                                )
                            }
                            drawPath(
                                path = linePath,
                                color = color,
                                style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        } else {
                            drawCircle(color = color, radius = 4.5.dp.toPx(), center = coords.first())
                        }
                    }

                    if (tempPoints.isNotEmpty()) drawNormalized(tempPoints, NodeSelfAmber, fillArea = true)
                    if (humPoints.isNotEmpty()) drawNormalized(humPoints, NodeMultiHopSky, fillArea = tempPoints.isEmpty())
                    if (showPressureOverlay && pressurePoints.isNotEmpty()) {
                        drawNormalized(pressurePoints, NodeFavoritePurple, fillArea = false)
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (tempPoints.isNotEmpty()) HeatLegendDot(NodeSelfAmber, "Temp °F")
                    if (humPoints.isNotEmpty()) HeatLegendDot(NodeMultiHopSky, "Hum %")
                    if (showPressureOverlay && pressurePoints.isNotEmpty()) HeatLegendDot(NodeFavoritePurple, "hPa")
                }
            }
        }
    }
}

@Composable
private fun GpsTrackHeatmapPane(
    activeNode: TelemetryNodeOption?,
    gpsPoints: List<GpsTrackPointEntity>,
    totalDistanceKm: Double,
    baseLayer: MapBaseLayer,
    showHeatmap: Boolean,
    onToggleHeatmap: (Boolean) -> Unit,
    isPinnedOnMainMap: Boolean,
    onTogglePinToMainMap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val statsContext = androidx.compose.ui.platform.LocalContext.current
    var mapViewRef by remember { mutableStateOf<MapView?>(null) }
    var lastFittedKey by remember { mutableStateOf<String?>(null) }
    var lastAppliedLayer by remember { mutableStateOf<MapBaseLayer?>(null) }
    val hybridOverlayHolder = remember(statsContext) {
        HybridOverlayHolder(statsContext.applicationContext)
    }

    androidx.compose.runtime.DisposableEffect(hybridOverlayHolder) {
        onDispose {
            hybridOverlayHolder.dispose()
        }
    }

    RfMapLifecycleEffect(lifecycleOwner = lifecycleOwner, mapView = mapViewRef)

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Controls header
        Surface(
            color = palette.level1CardSurface,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(palette.cardBorderWidth, palette.cardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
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
                            imageVector = Icons.Default.LocationOn,
                            contentDescription = null,
                            tint = NodeMultiHopSky,
                            modifier = Modifier.size(18.dp)
                        )
                        val distanceMiles = MeshGeoUtils.kmToMiles(totalDistanceKm)
                        Text(
                            text = formatMetricAnnotatedString(
                                if (gpsPoints.isNotEmpty()) {
                                    String.format(
                                        Locale.US,
                                        "%.2f mi (%.2f km) • %d pts",
                                        distanceMiles,
                                        totalDistanceKm,
                                        gpsPoints.size
                                    )
                                } else {
                                    "0.00 mi (0.00 km) • 0 pts"
                                },
                                palette.textUnitSuffix,
                                12.sp
                            ),
                            style = MaterialTheme.typography.labelLarge.tnum(),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clickable { onToggleHeatmap(!showHeatmap) }
                            .testTag("telemetry_heatmap_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Layers,
                            contentDescription = null,
                            tint = if (showHeatmap) NodeSelfAmber else palette.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.telemetry_heatmap_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = showHeatmap,
                            onCheckedChange = onToggleHeatmap,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = TacticalCanvas,
                                checkedTrackColor = NodeSelfAmber
                            )
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clickable(enabled = activeNode != null) { onTogglePinToMainMap() }
                            .testTag("telemetry_show_on_main_map_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Default.PinDrop,
                            contentDescription = null,
                            tint = if (isPinnedOnMainMap) NodeDirectGreen else palette.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.telemetry_show_on_main_map),
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = isPinnedOnMainMap,
                            onCheckedChange = { if (activeNode != null) onTogglePinToMainMap() },
                            enabled = activeNode != null,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = TacticalCanvas,
                                checkedTrackColor = NodeDirectGreen
                            )
                        )
                    }
                }
            }
        }

        // OSMDroid Track & Heatmap Canvas
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .border(palette.cardBorderWidth, palette.cardBorder, RoundedCornerShape(12.dp))
                .background(palette.level1CardSurface)
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    Configuration.getInstance().userAgentValue = context.packageName
                    MapView(context).apply {
                        setTileSource(rfMapTileSource(baseLayer))
                        lastAppliedLayer = baseLayer
                        setMultiTouchControls(true)
                        zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
                        isTilesScaledToDpi = true
                        minZoomLevel = 3.0
                        maxZoomLevel = 19.0
                        val startPoint = gpsPoints.lastOrNull()?.let { GeoPoint(it.latitude, it.longitude) }
                            ?: activeNode?.let { node ->
                                if (node.fallbackLat != null && node.fallbackLon != null) {
                                    GeoPoint(node.fallbackLat, node.fallbackLon)
                                } else null
                            }
                            ?: GeoPoint(42.1292, -80.0851)
                        controller.setZoom(14.0)
                        controller.setCenter(startPoint)
                        mapViewRef = this
                    }
                },
                update = { mapView ->
                    if (lastAppliedLayer != baseLayer) {
                        mapView.setTileSource(rfMapTileSource(baseLayer))
                        lastAppliedLayer = baseLayer
                    }
                    mapView.overlays.clear()
                    if (baseLayer == MapBaseLayer.ESRI_HYBRID) {
                        mapView.overlays.addAll(hybridOverlayHolder.getOverlays())
                    }
                    addGpsTrackAndHeatmapOverlays(
                        context = mapView.context,
                        mapView = mapView,
                        points = gpsPoints,
                        showHeatmap = showHeatmap
                    )
                    mapView.invalidate()

                    val fitKey = "${activeNode?.nodeNum}_${gpsPoints.size}_${gpsPoints.firstOrNull()?.id}_${gpsPoints.lastOrNull()?.id}"
                    if (fitKey != lastFittedKey) {
                        lastFittedKey = fitKey
                        val geoPts = gpsPoints.map { GeoPoint(it.latitude, it.longitude) }
                        if (geoPts.isNotEmpty()) {
                            mapView.post {
                                fitMapToPoints(mapView, geoPts)
                            }
                        } else if (activeNode?.fallbackLat != null && activeNode.fallbackLon != null) {
                            mapView.controller.animateTo(
                                GeoPoint(activeNode.fallbackLat, activeNode.fallbackLon),
                                14.0,
                                350L
                            )
                        }
                    }
                }
            )

            // Heatmap color legend overlay
            if (showHeatmap && gpsPoints.isNotEmpty()) {
                Surface(
                    color = palette.level3FloatingHud,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(palette.hudBorderWidth, palette.hudBorder),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Visit Dwell:",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary
                        )
                        HeatLegendDot(Color(0xFF00E5FF), "Low")
                        HeatLegendDot(Color(0xFF10B981), "Med")
                        HeatLegendDot(Color(0xFFFACC15), "High")
                        HeatLegendDot(Color(0xFFEF4444), "Peak")
                    }
                }
            }

            if (gpsPoints.isEmpty()) {
                Surface(
                    color = palette.level3FloatingHud,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(palette.hudBorderWidth, palette.hudBorder),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(16.dp)
                        .testTag("telemetry_empty_gps_banner")
                ) {
                    Text(
                        text = stringResource(R.string.telemetry_no_gps_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HeatLegendDot(color: Color, label: String) {
    val palette = LocalTacticalPalette.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 12.sp,
            color = palette.textPrimary
        )
    }
}

internal fun buildTelemetryNodeOptions(
    nodes: List<MeshNode>,
    recordedNodeNums: List<Int>,
    favoriteNodeNums: Set<Int> = emptySet(),
    effectiveLastHeardByNodeNum: Map<Int, Long> = emptyMap()
): List<TelemetryNodeOption> {
    val byNum = LinkedHashMap<Int, TelemetryNodeOption>()
    nodes.forEach { node ->
        val resolvedNum = (node.num ?: node.id.removePrefix("!").toLongOrNull(16))?.toInt()
            ?: return@forEach
        if (resolvedNum == 0) return@forEach
        val unsigned = MeshtasticBleParser.unsignedNodeNum(resolvedNum)
        val hex = node.id.takeIf { it.isNotBlank() } ?: MeshtasticBleParser.formatNodeId(unsigned)
        val nodeHeardMs = PlannedNodeEntity.normalizeTimestampMs(node.lastHeard) ?: 0L
        val effectiveHeardMs = maxOf(effectiveLastHeardByNodeNum[resolvedNum] ?: 0L, nodeHeardMs)
        byNum[resolvedNum] = TelemetryNodeOption(
            nodeNum = resolvedNum,
            displayName = node.displayLongName,
            shortName = node.displayShortName,
            nodeIdHex = hex,
            fallbackLat = node.latitude,
            fallbackLon = node.longitude,
            isFavorite = node.isFavorite || favoriteNodeNums.contains(resolvedNum),
            latestTempCelsius = node.environmentMetrics?.temperature?.toFloat(),
            latestBatteryPercent = node.deviceMetrics?.batteryLevel,
            effectiveLastHeardMs = effectiveHeardMs
        )
    }
    recordedNodeNums.forEach { numInt ->
        if (numInt != 0 && !byNum.containsKey(numInt)) {
            val unsigned = MeshtasticBleParser.unsignedNodeNum(numInt)
            val hex = MeshtasticBleParser.formatNodeId(unsigned)
            val suffix = hex.removePrefix("!").takeLast(4).uppercase(Locale.US)
            byNum[numInt] = TelemetryNodeOption(
                nodeNum = numInt,
                displayName = "Node $suffix",
                shortName = suffix,
                nodeIdHex = hex,
                isFavorite = favoriteNodeNums.contains(numInt),
                effectiveLastHeardMs = effectiveLastHeardByNodeNum[numInt] ?: 0L
            )
        }
    }
    return byNum.values.sortedWith(
        compareByDescending<TelemetryNodeOption> { it.isFavorite }
            .thenBy { it.displayName.lowercase(Locale.US) }
    )
}
