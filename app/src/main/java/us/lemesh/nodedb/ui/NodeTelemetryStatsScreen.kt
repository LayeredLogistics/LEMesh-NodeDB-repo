package us.lemesh.nodedb.ui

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
import us.lemesh.nodedb.data.NodeMultiSampleAverages
import us.lemesh.nodedb.data.NodeTelemetryUiState
import us.lemesh.nodedb.data.NodeWeatherOverviewRow
import us.lemesh.nodedb.data.PlannedNodeEntity
import us.lemesh.nodedb.data.TelemetryAggregateStats
import us.lemesh.nodedb.data.TelemetryPollType
import us.lemesh.nodedb.data.TelemetryPollUiState
import us.lemesh.nodedb.data.TelemetrySampleEntity
import us.lemesh.nodedb.data.TelemetryTimeframe
import us.lemesh.nodedb.data.TimeUtils
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.NodeFavoritePurple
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

private enum class TelemetryWorkspaceTab {
    LIVE,
    CHARTS,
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
    allowNodeSwitch: Boolean = true,
    onProbeSignalNoiseFloor: ((Int) -> Unit)? = null,
    onSendTraceroute: ((Int) -> Unit)? = null,
    tracerouteCooldownSec: Int = 0,
    pendingTracerouteTargetNum: Long? = null,
    bleNoiseFloorDbm: Int? = null,
    bleConnectedNodeNum: Long? = null,
    nodeMultiSampleAverages: NodeMultiSampleAverages? = null,
    compareSamples: List<TelemetrySampleEntity> = emptyList(),
    onSelectCompareNodeNum: (Int?) -> Unit = {},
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
        ImeAwareBackHandler(onBack = onClose)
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

    val meshHealthSnapshot = remember(nodeOptions, weatherOverviewRows, liveNowMs) {
        val now = liveNowMs
        val onlineCutoff = now - 60L * 60_000L
        val batteries = nodeOptions.mapNotNull { it.latestBatteryPercent }
        val online = nodeOptions.count { it.effectiveLastHeardMs >= onlineCutoff }
        us.lemesh.nodedb.data.MeshHealthSnapshot(
            nodeCount = nodeOptions.size,
            onlineCount = online,
            offlineCount = (nodeOptions.size - online).coerceAtLeast(0),
            favoriteCount = nodeOptions.count { it.isFavorite },
            lowBatteryCount = batteries.count { it <= 20 },
            medianBatteryPct = batteries.sorted().let { if (it.isEmpty()) null else it[it.size / 2] },
            medianSnrDb = null,
            peakChannelUtilPct = weatherOverviewRows.mapNotNull { it.latestChannelUtilPct }.maxOrNull(),
            alertCount = nodeOptions.count { option ->
                val overdue = option.effectiveLastHeardMs > 0L && now - option.effectiveLastHeardMs >= 30L * 60_000L && option.isFavorite
                val lowBatt = (option.latestBatteryPercent ?: 100) <= 20 && option.isFavorite
                overdue || lowBatt
            }
        )
    }
    val neighborSnrValues = remember(samples, activeMeshNode) {
        samples.mapNotNull { it.rxSnr } + activeMeshNode?.neighborLinks.orEmpty().map { it.snrDb.toFloat() }
    }
    val neighborRssiValues = remember(samples, activeMeshNode) {
        samples.mapNotNull { it.rxRssi } + listOfNotNull(activeMeshNode?.rssi)
    }

    var activeTab by rememberSaveableEnum("telemetryWorkspaceTab", TelemetryWorkspaceTab.LIVE)
    var showHeatmap by rememberSaveableBoolean("telemetryShowHeatmap", true)
    var showTelemetryRecordsSheet by rememberSaveableBoolean("telemetryShowRecordsSheet", false)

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

    val effectiveNoiseProbeAction: ((Int) -> Unit)? = onProbeSignalNoiseFloor
        ?: onPollTelemetryNow?.let { poll -> { target -> poll(target, TelemetryPollType.LOCAL_STATS) } }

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
            // Pinned Node-Inspector-Style Identity Header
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
                    TelemetryPinnedNodeHeader(
                        activeNode = activeNode,
                        activeMeshNode = activeMeshNode,
                        nodeOptions = nodeOptions,
                        headerHeardMs = headerHeardMs,
                        headerFreshnessColor = headerFreshnessColor,
                        liveNowMs = liveNowMs,
                        onSelectNodeNum = onSelectNodeNum,
                        onToggleNodeFavorite = onToggleNodeFavorite,
                        onSwitchNodeClick = onSwitchNodeClick,
                        onOpenNodeDirectory = onOpenNodeDirectory,
                        allowNodeSwitch = allowNodeSwitch
                    )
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
                    val wideLeftTab = if (activeTab == TelemetryWorkspaceTab.CHARTS) {
                        TelemetryWorkspaceTab.CHARTS
                    } else {
                        TelemetryWorkspaceTab.LIVE
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (applySystemBarPadding) Modifier.navigationBarsPadding() else Modifier)
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .testTag("telemetry_wide_two_pane"),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(0.50f)
                                .fillMaxHeight(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            TacticalSegmentedBar(
                                options = listOf(
                                    stringResource(R.string.telemetry_tab_live),
                                    stringResource(R.string.telemetry_tab_charts)
                                ),
                                selectedIndex = if (wideLeftTab == TelemetryWorkspaceTab.CHARTS) 1 else 0,
                                onSelect = { idx ->
                                    activeTab = if (idx == 1) TelemetryWorkspaceTab.CHARTS else TelemetryWorkspaceTab.LIVE
                                },
                                accentColor = HorizonColors.accent,
                                testTagPrefix = "telemetry_tab",
                                testTags = listOf("telemetry_tab_live", "telemetry_tab_charts")
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                            ) {
                                if (wideLeftTab == TelemetryWorkspaceTab.CHARTS) {
                                    TelemetryChartsPane(
                                        samples = samples,
                                        gpsPointsEmpty = gpsPoints.isEmpty(),
                                        timeframe = timeframe,
                                        selectedNodeNum = activeNodeNum,
                                        telemetryPollState = telemetryPollState,
                                        isBleConnected = isBleConnected,
                                        onSelectTimeframe = onSelectTimeframe,
                                        onExportCsv = onExportCsv,
                                        onExportJson = onExportJson,
                                        onProbeSignalNoiseFloor = effectiveNoiseProbeAction,
                                        compareSamples = compareSamples,
                                        nodeOptions = nodeOptions,
                                        onSelectCompareNodeNum = onSelectCompareNodeNum,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    TelemetryLivePane(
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
                                        powerMetrics = activeMeshNode?.powerMetrics,
                                        telemetryPollState = telemetryPollState,
                                        isBleConnected = isBleConnected,
                                        onPollTelemetryNow = onPollTelemetryNow,
                                        onProbeSignalNoiseFloor = effectiveNoiseProbeAction,
                                        onSendTraceroute = onSendTraceroute,
                                        tracerouteCooldownSec = tracerouteCooldownSec,
                                        pendingTracerouteTargetNum = pendingTracerouteTargetNum,
                                        bleNoiseFloorDbm = bleNoiseFloorDbm,
                                        bleConnectedNodeNum = bleConnectedNodeNum,
                                        nodeMultiSampleAverages = nodeMultiSampleAverages,
                                        onOpenRecordsSheet = { showTelemetryRecordsSheet = true },
                                        meshHealth = meshHealthSnapshot,
                                        neighborSnrValues = neighborSnrValues,
                                        neighborRssiValues = neighborRssiValues,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }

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
                                .weight(0.50f)
                                .fillMaxHeight()
                        )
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
                        TacticalSegmentedBar(
                            options = listOf(
                                stringResource(R.string.telemetry_tab_live),
                                stringResource(R.string.telemetry_tab_charts),
                                stringResource(R.string.telemetry_tab_map_short)
                            ),
                            selectedIndex = activeTab.ordinal,
                            onSelect = { idx ->
                                activeTab = TelemetryWorkspaceTab.entries.getOrElse(idx) { TelemetryWorkspaceTab.LIVE }
                            },
                            accentColor = HorizonColors.accent,
                            testTagPrefix = "telemetry_tab",
                            testTags = listOf("telemetry_tab_live", "telemetry_tab_charts", "telemetry_tab_map")
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            when (activeTab) {
                                TelemetryWorkspaceTab.LIVE -> TelemetryLivePane(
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
                                    powerMetrics = activeMeshNode?.powerMetrics,
                                    telemetryPollState = telemetryPollState,
                                    isBleConnected = isBleConnected,
                                    onPollTelemetryNow = onPollTelemetryNow,
                                    onProbeSignalNoiseFloor = effectiveNoiseProbeAction,
                                    onSendTraceroute = onSendTraceroute,
                                    tracerouteCooldownSec = tracerouteCooldownSec,
                                    pendingTracerouteTargetNum = pendingTracerouteTargetNum,
                                    bleNoiseFloorDbm = bleNoiseFloorDbm,
                                    bleConnectedNodeNum = bleConnectedNodeNum,
                                    nodeMultiSampleAverages = nodeMultiSampleAverages,
                                    onOpenRecordsSheet = { showTelemetryRecordsSheet = true },
                                    meshHealth = meshHealthSnapshot,
                                    neighborSnrValues = neighborSnrValues,
                                    neighborRssiValues = neighborRssiValues,
                                    modifier = Modifier.fillMaxSize()
                                )
                                TelemetryWorkspaceTab.CHARTS -> TelemetryChartsPane(
                                    samples = samples,
                                    gpsPointsEmpty = gpsPoints.isEmpty(),
                                    timeframe = timeframe,
                                    selectedNodeNum = activeNodeNum,
                                    telemetryPollState = telemetryPollState,
                                    isBleConnected = isBleConnected,
                                    onSelectTimeframe = onSelectTimeframe,
                                    onExportCsv = onExportCsv,
                                    onExportJson = onExportJson,
                                    onProbeSignalNoiseFloor = effectiveNoiseProbeAction,
                                    compareSamples = compareSamples,
                                    nodeOptions = nodeOptions,
                                    onSelectCompareNodeNum = onSelectCompareNodeNum,
                                    modifier = Modifier.fillMaxSize()
                                )
                                TelemetryWorkspaceTab.MAP -> GpsTrackHeatmapPane(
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
internal fun TelemetryTwoColumnWellGrid(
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
internal fun TelemetryKpiCard(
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

internal data class ChartDataPoint(
    val timestampMs: Long,
    val value: Float
)

internal val chartTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MM/dd HH:mm", Locale.US)
    .withZone(ZoneId.systemDefault())

@Composable
internal fun ScrubbableTelemetryChartCard(
    title: String,
    points: List<ChartDataPoint>,
    lineColor: Color,
    unitSuffix: String,
    decimals: Int,
    emptyLabel: String,
    testTag: String
) {
    val palette = LocalTacticalPalette.current
    val chartPoints = remember(points) {
        us.lemesh.nodedb.data.TelemetrySeriesDownsampler.downsample(
            points.map { us.lemesh.nodedb.data.TimedTelemetryPoint(it.timestampMs, it.value) }
        ).map { ChartDataPoint(it.timestampMs, it.value) }
    }
    var scrubbedIndex by remember(chartPoints) { mutableIntStateOf(-1) }
    val activePoint = chartPoints.getOrNull(scrubbedIndex) ?: chartPoints.lastOrNull()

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

            if (chartPoints.isEmpty()) {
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
                val minVal = remember(chartPoints) { chartPoints.minOf { it.value } }
                val maxVal = remember(chartPoints) { chartPoints.maxOf { it.value } }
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
                            .pointerInput(chartPoints) {
                                detectTapGestures { offset ->
                                    if (chartPoints.size > 1 && size.width > 0) {
                                        val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                        scrubbedIndex = (frac * (chartPoints.size - 1)).roundToInt()
                                    } else {
                                        scrubbedIndex = 0
                                    }
                                }
                            }
                            .pointerInput(chartPoints) {
                                detectHorizontalDragGestures(
                                    onHorizontalDrag = { change, _ ->
                                        change.consume()
                                        if (chartPoints.size > 1 && size.width > 0) {
                                            val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                            scrubbedIndex = (frac * (chartPoints.size - 1)).roundToInt()
                                        }
                                    }
                                )
                            }
                    ) {
                        val w = size.width
                        val h = size.height
                        if (w <= 0f || h <= 0f) return@Canvas

                        // Horizontal tactical grid lines
                        val gridColor = palette.wellBorder.copy(alpha = 0.45f)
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

                        val coords = chartPoints.mapIndexed { idx, pt ->
                            val x = if (chartPoints.size == 1) w * 0.5f else w * (idx.toFloat() / (chartPoints.size - 1))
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
internal fun ChannelUtilizationChartCard(
    chUtilPoints: List<ChartDataPoint>,
    airUtilTxPoints: List<ChartDataPoint>
) {
    val palette = LocalTacticalPalette.current
    val primaryPoints = chUtilPoints.ifEmpty { airUtilTxPoints }
    var scrubbedIndex by remember(primaryPoints) { mutableIntStateOf(-1) }
    var showAirTxOverlay by rememberSaveableBoolean("telemetryShowAirTxOverlay", true)
    val activePrimary = primaryPoints.getOrNull(scrubbedIndex) ?: primaryPoints.lastOrNull()
    val activeAirTx = remember(activePrimary, airUtilTxPoints) {
        if (activePrimary == null || airUtilTxPoints.isEmpty()) null
        else airUtilTxPoints.minByOrNull { kotlin.math.abs(it.timestampMs - activePrimary.timestampMs) }
    }

    TacticalStatusCard(
        statusBarColor = HorizonColors.snrMarginal,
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
                        color = HorizonColors.snrMarginal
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
                                color = HorizonColors.accent
                            )
                        }
                    }
                    Surface(
                        color = if (showAirTxOverlay) HorizonColors.accent.copy(alpha = 0.16f) else palette.level2MetricWell,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (showAirTxOverlay) HorizonColors.accent else palette.wellBorder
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
                            color = if (showAirTxOverlay) HorizonColors.accent else palette.textMuted,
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
                val warnColor = HorizonColors.snrMarginal
                val critColor = HorizonColors.snrWeak
                val airTxColor = HorizonColors.accent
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
                        color = warnColor.copy(alpha = 0.65f),
                        start = Offset(0f, warnY),
                        end = Offset(w, warnY),
                        strokeWidth = 1.3.dp.toPx(),
                        pathEffect = dashEffect
                    )
                    drawLine(
                        color = critColor.copy(alpha = 0.72f),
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
                        plotSeries(chUtilPoints, warnColor, fillArea = true)
                    }
                    if (showAirTxOverlay && airUtilTxPoints.isNotEmpty()) {
                        plotSeries(airUtilTxPoints, airTxColor, fillArea = chUtilPoints.isEmpty())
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
                    drawCircle(color = warnColor, radius = 3.8.dp.toPx(), center = Offset(fx, fy))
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
                        color = HorizonColors.snrMarginal
                    )
                }
            }
        }
    }
}

@Composable
internal fun CombinedDualSeriesChartCard(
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

                    val gridColor = palette.wellBorder.copy(alpha = 0.45f)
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
internal fun CombinedEnvironmentChartCard(
    tempPoints: List<ChartDataPoint>,
    humPoints: List<ChartDataPoint>,
    pressurePoints: List<ChartDataPoint>
) {
    val palette = LocalTacticalPalette.current
    var showPressureOverlay by rememberSaveableBoolean("telemetryShowPressureOverlay", false)
    val primarySeries = tempPoints.ifEmpty { if (humPoints.isNotEmpty()) humPoints else pressurePoints }
    if (primarySeries.isEmpty()) return
    var scrubbedIndex by remember(primarySeries) { mutableIntStateOf(-1) }
    val activePoint = primarySeries.getOrNull(scrubbedIndex) ?: primarySeries.lastOrNull()

    TacticalStatusCard(
        statusBarColor = HorizonColors.snrMarginal,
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
                        color = HorizonColors.snrMarginal,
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
                val tempColor = HorizonColors.snrMarginal
                val humColor = HorizonColors.accent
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

                    val gridColor = palette.wellBorder.copy(alpha = 0.45f)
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

                    if (tempPoints.isNotEmpty()) drawNormalized(tempPoints, tempColor, fillArea = true)
                    if (humPoints.isNotEmpty()) drawNormalized(humPoints, humColor, fillArea = tempPoints.isEmpty())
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
                    if (tempPoints.isNotEmpty()) HeatLegendDot(HorizonColors.snrMarginal, "Temp °F")
                    if (humPoints.isNotEmpty()) HeatLegendDot(HorizonColors.accent, "Hum %")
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
                            tint = HorizonColors.accent,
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
                            tint = if (showHeatmap) HorizonColors.snrMarginal else palette.textSecondary,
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
                                checkedThumbColor = HorizonColors.onAccent,
                                checkedTrackColor = HorizonColors.snrMarginal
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
                            tint = if (isPinnedOnMainMap) HorizonColors.snrStrong else palette.textSecondary,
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
                                checkedThumbColor = HorizonColors.onAccent,
                                checkedTrackColor = HorizonColors.snrStrong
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
                            ?: us.lemesh.nodedb.data.BrandingRuntime.defaultMapCenter().let { GeoPoint(it.first, it.second) }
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
                        HeatLegendDot(HorizonColors.accent, "Low")
                        HeatLegendDot(HorizonColors.snrStrong, "Med")
                        HeatLegendDot(HorizonColors.snrMarginal, "High")
                        HeatLegendDot(HorizonColors.snrWeak, "Peak")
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
