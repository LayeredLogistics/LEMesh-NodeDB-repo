package us.lemesh.nodedb.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.DeviceThermostat
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.MeshGeoUtils
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.MetricSummary
import us.lemesh.nodedb.data.NodeMultiSampleAverages
import us.lemesh.nodedb.data.NodeTelemetryUiState
import us.lemesh.nodedb.data.NodeWeatherOverviewRow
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
import us.lemesh.nodedb.ui.theme.NodeFavoritePurple
import us.lemesh.nodedb.ui.theme.formatMetricAnnotatedString
import us.lemesh.nodedb.ui.theme.tnum
import java.time.Instant
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Pinned Node Identity Header for the Telemetry screen, matching [NodeRfInspectorSheet]'s
 * top identity layout with a 52.dp short-name badge, status/role pills, favorite star toggle,
 * and Switch Node control.
 */
@Composable
internal fun TelemetryPinnedNodeHeader(
    activeNode: TelemetryNodeOption?,
    activeMeshNode: MeshNode?,
    nodeOptions: List<TelemetryNodeOption>,
    headerHeardMs: Long,
    headerFreshnessColor: Color,
    liveNowMs: Long,
    onSelectNodeNum: (Int) -> Unit,
    onToggleNodeFavorite: (Int) -> Unit,
    onSwitchNodeClick: (() -> Unit)?,
    onOpenNodeDirectory: (() -> Unit)?,
    allowNodeSwitch: Boolean = true,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    var nodeDropdownExpanded by remember { mutableStateOf(false) }

    val classification = activeMeshNode?.linkClassification
    val badgeAccentColor = activeMeshNode?.effectiveColor
        ?: if (activeNode != null) HorizonColors.accent else palette.textMuted
    val activeNodeNum = activeNode?.nodeNum
    val isFavorite = activeMeshNode?.isFavorite ?: activeNode?.isFavorite ?: false

    Row(
        modifier = modifier
            .fillMaxWidth()
            .testTag("telemetry_selected_node_bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(badgeAccentColor.copy(alpha = 0.16f))
                    .border(1.5.dp, badgeAccentColor, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = activeNode?.shortName?.take(4)?.ifBlank { "----" } ?: "----",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = badgeAccentColor,
                    maxLines = 1
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    if (classification != null) {
                        StatusBadge(text = classification.label.uppercase(Locale.US), color = badgeAccentColor)
                    } else if (activeNode != null) {
                        StatusBadge(text = "TELEMETRY", color = badgeAccentColor)
                    }
                    activeMeshNode?.role?.takeIf { it.isNotBlank() }?.let { role ->
                        StatusBadge(text = role.uppercase(Locale.US), color = HorizonColors.accent)
                    }
                    if (activeMeshNode?.isConfigLocked == true) {
                        StatusBadge(text = "LOCKED", color = HorizonColors.snrMarginal)
                    }
                    if (activeNode != null && headerHeardMs > 0L) {
                        StatusBadge(
                            text = TimeUtils.formatLastHeard(
                                lastHeardMs = headerHeardMs,
                                nowMs = liveNowMs,
                                compact = true
                            ),
                            color = headerFreshnessColor
                        )
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = activeNode?.displayName ?: "No Recorded Nodes",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = activeNode?.nodeIdHex?.takeIf { it.isNotBlank() }
                        ?: activeMeshNode?.id?.takeIf { it.isNotBlank() }
                        ?: "Select a node to inspect",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (activeNodeNum != null) {
                IconButton(
                    onClick = { onToggleNodeFavorite(activeNodeNum) },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("telemetry_header_favorite_toggle")
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                        contentDescription = stringResource(
                            if (isFavorite) R.string.favorite_remove_cd else R.string.favorite_add_cd
                        ),
                        tint = if (isFavorite) HorizonColors.snrMarginal else palette.textSecondary
                    )
                }
            }

            if (allowNodeSwitch) Box {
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
                    border = BorderStroke(1.dp, HorizonColors.snrStrong.copy(alpha = 0.7f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = HorizonColors.snrStrong.copy(alpha = 0.12f),
                        contentColor = HorizonColors.snrStrong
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
}

@Composable
internal fun noiseFloorAccentColor(noiseFloorDbm: Float?): Color = when {
    noiseFloorDbm == null -> HorizonColors.accent
    noiseFloorDbm <= -105f -> HorizonColors.snrStrong
    noiseFloorDbm <= -95f -> HorizonColors.snrMarginal
    else -> HorizonColors.snrWeak
}

/**
 * Tab 1 — Live Telemetry Pane matching the Node Inspector's clickable card layout:
 * RF Link & Noise Floor (with Noise & Trace pills), Device Telemetry (with Poll pill),
 * Environment Telemetry (with Poll pill), Received Records bar, and Network Weather Overview.
 * Sensor categories without readings yet collapse into a clean 1-row card with inline Poll/Noise pills.
 */
@Composable
internal fun TelemetryLivePane(
    samples: List<TelemetrySampleEntity>,
    allNodeSamples: List<TelemetrySampleEntity>,
    aggregateStats: TelemetryAggregateStats?,
    timeframe: TelemetryTimeframe,
    activeMeshNode: MeshNode?,
    telemetryUiState: NodeTelemetryUiState?,
    liveNowMs: Long,
    weatherOverviewRows: List<NodeWeatherOverviewRow>,
    selectedNodeNum: Int?,
    onSelectNodeNum: (Int) -> Unit,
    onToggleNodeFavorite: (Int) -> Unit,
    powerMetrics: PowerMetricsSnapshot?,
    telemetryPollState: TelemetryPollUiState,
    isBleConnected: Boolean,
    onPollTelemetryNow: ((Int, TelemetryPollType) -> Unit)?,
    onProbeSignalNoiseFloor: ((Int) -> Unit)?,
    onSendTraceroute: ((Int) -> Unit)?,
    tracerouteCooldownSec: Int,
    pendingTracerouteTargetNum: Long?,
    bleNoiseFloorDbm: Int?,
    bleConnectedNodeNum: Long?,
    nodeMultiSampleAverages: NodeMultiSampleAverages?,
    onOpenRecordsSheet: () -> Unit,
    meshHealth: us.lemesh.nodedb.data.MeshHealthSnapshot? = null,
    neighborSnrValues: List<Float> = emptyList(),
    neighborRssiValues: List<Int> = emptyList(),
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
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
        formatBound: (Float) -> String,
        rangeSuffix: String = ""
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
            "Avg ${formatAvg(avg)} • ${formatBound(min)}–${formatBound(max)}$rangeSuffix"
        } else {
            "Avg ${formatAvg(avg)}"
        }
    }

    val unsignedNodeNum = selectedNodeNum?.let { it.toLong() and 0xFFFFFFFFL }
    val isConnectedBleNode = unsignedNodeNum != null &&
        bleConnectedNodeNum != null &&
        unsignedNodeNum == (bleConnectedNodeNum and 0xFFFFFFFFL)
    val canProbeNode = isBleConnected && selectedNodeNum != null && unsignedNodeNum != null && unsignedNodeNum > 0L

    val isPollingDevice = telemetryPollState.isDevicePendingFor(unsignedNodeNum)
    val isPollingEnvironment = telemetryPollState.isEnvironmentPendingFor(unsignedNodeNum)
    val isProbingNoise = telemetryPollState.isNoiseFloorPendingFor(unsignedNodeNum)
    val isTraceroutePending = unsignedNodeNum != null && pendingTracerouteTargetNum == unsignedNodeNum
    val deviceCooldownSec = telemetryPollState.deviceCooldownRemainingSec
    val envCooldownSec = telemetryPollState.environmentCooldownRemainingSec
    val noiseCooldownSec = telemetryPollState.noiseFloorCooldownRemainingSec

    // Resolve RF Link & Noise Floor values (live BLE / remote LocalStats / persisted history)
    val effectiveNoiseFloorVal: Float? = resolvedUiState.noiseFloorDbm.latestValue?.takeIf { it != 0f }
        ?: activeMeshNode?.latestNoiseFloorDbm?.takeIf { it != 0f }
        ?: (if (isConnectedBleNode) bleNoiseFloorDbm?.toFloat()?.takeIf { it != 0f } else null)
    val effectiveNoiseFloorAvg: Float? = resolvedUiState.noiseFloorDbm.windowAvg?.takeIf { it != 0f }
        ?: activeMeshNode?.avgNoiseFloorDbm?.takeIf { it != 0f }
        ?: nodeMultiSampleAverages?.avgNoiseFloorDbm?.toFloat()?.takeIf { it != 0f }
    val noiseFloorSummaryForSub = resolvedUiState.noiseFloorDbm.copy(
        latestValue = effectiveNoiseFloorVal,
        windowAvg = effectiveNoiseFloorAvg
    )
    val noiseFloorText = effectiveNoiseFloorVal?.let { "${it.roundToInt()} dBm" } ?: "--"
    val noiseFloorAccent = noiseFloorAccentColor(effectiveNoiseFloorVal)
    val noiseFloorSubText = if (effectiveNoiseFloorVal != null) {
        if (noiseFloorSummaryForSub.windowAvg != null) {
            formatWindowSubText(
                summary = noiseFloorSummaryForSub,
                formatAvg = { "${it.roundToInt()} dBm" },
                formatBound = { "${it.roundToInt()}" },
                rangeSuffix = " dBm"
            )
        } else {
            "Latest RF floor"
        }
    } else {
        stringResource(R.string.probe_noise_tap_to_poll)
    }
    val noiseFloorFreshness = TimeUtils.formatMetricFreshness(
        maxOf(resolvedUiState.noiseFloorDbm.latestTimestampMs, activeMeshNode?.lastLocalStatsTimestampMs ?: 0L),
        liveNowMs
    )

    val snrLatestVal = resolvedUiState.snrDb.latestValue
    val snrLatestText = snrLatestVal?.let { String.format(Locale.US, "%+.1f dB", it) } ?: "--"
    val snrColor = when {
        snrLatestVal == null -> null
        snrLatestVal >= 0f -> HorizonColors.snrStrong
        snrLatestVal >= -8f -> HorizonColors.snrMarginal
        else -> HorizonColors.snrWeak
    }
    val snrSubText = formatWindowSubText(
        summary = resolvedUiState.snrDb,
        formatAvg = { String.format(Locale.US, "%+.1f dB", it) },
        formatBound = { String.format(Locale.US, "%+.1f", it) }
    )
    val snrFreshness = TimeUtils.formatMetricFreshness(resolvedUiState.snrDb.latestTimestampMs, liveNowMs)

    val rssiVal = resolvedUiState.rssiDbm.latestValue?.roundToInt() ?: activeMeshNode?.rssi
    val linkMarginDb: Int? = if (rssiVal != null && effectiveNoiseFloorVal != null) {
        rssiVal - effectiveNoiseFloorVal.roundToInt()
    } else {
        resolvedUiState.linkMarginDb
    }
    val rssiSubText = when {
        linkMarginDb != null -> stringResource(R.string.telemetry_kpi_link_margin_fmt, linkMarginDb)
        resolvedUiState.rssiDbm.windowAvg != null ->
            String.format(Locale.US, "Avg %d dBm", resolvedUiState.rssiDbm.windowAvg.roundToInt())
        rssiVal != null -> "Live radio link"
        else -> "--"
    }
    val hopsVal = activeMeshNode?.hopsAway
    val hasRfLinkData = effectiveNoiseFloorVal != null || snrLatestVal != null || rssiVal != null || hopsVal != null

    // Device & Power values
    val battLatestVal = resolvedUiState.batteryPct.latestValue?.roundToInt()
    val battLatestText = when {
        battLatestVal == null -> "--"
        battLatestVal > 100 -> "USB"
        else -> "${battLatestVal}%"
    }
    val battColor = when {
        battLatestVal == null -> null
        battLatestVal > 100 -> HorizonColors.accent
        battLatestVal < 25 -> HorizonColors.snrWeak
        battLatestVal < 50 -> HorizonColors.snrMarginal
        else -> HorizonColors.snrStrong
    }
    val battSubText = formatWindowSubText(
        summary = resolvedUiState.batteryPct,
        formatAvg = { String.format(Locale.US, "%.0f%%", it) },
        formatBound = { String.format(Locale.US, "%.0f", it) },
        rangeSuffix = "%"
    )
    val battFreshness = TimeUtils.formatMetricFreshness(resolvedUiState.batteryPct.latestTimestampMs, liveNowMs)

    val voltLatestVal = resolvedUiState.voltageV.latestValue
    val voltLatestText = voltLatestVal?.let { String.format(Locale.US, "%.2f V", it) } ?: "--"
    val voltSubText = formatWindowSubText(
        summary = resolvedUiState.voltageV,
        formatAvg = { String.format(Locale.US, "%.2f V", it) },
        formatBound = { String.format(Locale.US, "%.2f", it) },
        rangeSuffix = " V"
    )
    val voltFreshness = TimeUtils.formatMetricFreshness(resolvedUiState.voltageV.latestTimestampMs, liveNowMs)

    val chUtilLatestVal = resolvedUiState.chUtilPct.latestValue
    val chUtilLatestText = chUtilLatestVal?.let { String.format(Locale.US, "%.1f%%", it) } ?: "--"
    val chUtilAccent = chUtilLatestVal?.let { ChUtilHeatmapMath.badgeColorForChUtil(it.toDouble()) }
        ?: HorizonColors.snrMarginal
    val chUtilSubText = formatWindowSubText(
        summary = resolvedUiState.chUtilPct,
        formatAvg = { String.format(Locale.US, "%.1f%%", it) },
        formatBound = { String.format(Locale.US, "%.1f", it) },
        rangeSuffix = "%"
    )
    val chUtilFreshness = TimeUtils.formatMetricFreshness(resolvedUiState.chUtilPct.latestTimestampMs, liveNowMs)

    val airUtilLatestVal = resolvedUiState.airUtilTxPct.latestValue
    val airUtilLatestText = airUtilLatestVal?.let { String.format(Locale.US, "%.1f%%", it) } ?: "--"
    val airUtilSubText = formatWindowSubText(
        summary = resolvedUiState.airUtilTxPct,
        formatAvg = { String.format(Locale.US, "%.1f%%", it) },
        formatBound = { String.format(Locale.US, "%.1f", it) },
        rangeSuffix = "%"
    )
    val airUtilFreshness = TimeUtils.formatMetricFreshness(resolvedUiState.airUtilTxPct.latestTimestampMs, liveNowMs)

    val uptimeSeconds = activeMeshNode?.deviceMetrics?.uptimeSeconds
        ?: samples.lastOrNull { it.uptimeSeconds != null }?.uptimeSeconds
    val inaVLatest = resolvedUiState.ina219VoltageV.latestValue
    val inaCLatest = resolvedUiState.ina219CurrentMa.latestValue
    val inaLatestText = when {
        inaVLatest != null && inaCLatest != null ->
            String.format(Locale.US, "%.2f V / %.0f mA", inaVLatest, inaCLatest)
        inaVLatest != null -> String.format(Locale.US, "%.2f V", inaVLatest)
        inaCLatest != null -> String.format(Locale.US, "%.0f mA", inaCLatest)
        else -> "--"
    }
    val inaSubText = when {
        resolvedUiState.ina219VoltageV.windowAvg != null && resolvedUiState.ina219CurrentMa.windowAvg != null ->
            String.format(
                Locale.US,
                "Avg %.2f V • Avg %.0f mA",
                resolvedUiState.ina219VoltageV.windowAvg,
                resolvedUiState.ina219CurrentMa.windowAvg
            )
        resolvedUiState.ina219VoltageV.windowAvg != null ->
            String.format(Locale.US, "Avg %.2f V", resolvedUiState.ina219VoltageV.windowAvg)
        resolvedUiState.ina219CurrentMa.windowAvg != null ->
            String.format(Locale.US, "Avg %.0f mA", resolvedUiState.ina219CurrentMa.windowAvg)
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
    val hasDeviceData = battLatestVal != null ||
        voltLatestVal != null ||
        chUtilLatestVal != null ||
        airUtilLatestVal != null ||
        uptimeSeconds != null ||
        inaVLatest != null ||
        inaCLatest != null ||
        (powerMetrics?.hasAnyChannel == true)

    // Environment & Weather values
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
        formatBound = { String.format(Locale.US, "%.0f", it) },
        rangeSuffix = "%"
    )
    val humFreshness = TimeUtils.formatMetricFreshness(resolvedUiState.humidityPct.latestTimestampMs, liveNowMs)

    val pressureLatestVal = resolvedUiState.pressureHpa.latestValue
    val pressureLatestText = pressureLatestVal?.let { String.format(Locale.US, "%.1f hPa", it) } ?: "--"
    val pressureSubText = formatWindowSubText(
        summary = resolvedUiState.pressureHpa,
        formatAvg = { String.format(Locale.US, "%.1f hPa", it) },
        formatBound = { String.format(Locale.US, "%.0f", it) }
    )
    val pressureFreshness = TimeUtils.formatMetricFreshness(resolvedUiState.pressureHpa.latestTimestampMs, liveNowMs)

    val luxLatestVal = resolvedUiState.lux.latestValue
    val luxLatestText = luxLatestVal?.let { String.format(Locale.US, "%.0f lx", it) } ?: "--"
    val luxSubText = formatWindowSubText(
        summary = resolvedUiState.lux,
        formatAvg = { String.format(Locale.US, "%.0f lx", it) },
        formatBound = { String.format(Locale.US, "%.0f", it) }
    )
    val luxFreshness = TimeUtils.formatMetricFreshness(resolvedUiState.lux.latestTimestampMs, liveNowMs)

    val iaqVal = activeMeshNode?.environmentMetrics?.iaq
        ?: samples.lastOrNull { it.iaq != null }?.iaq
    val windSpeedVal = activeMeshNode?.environmentMetrics?.windSpeed?.toFloat()
        ?: samples.lastOrNull { it.windSpeed != null }?.windSpeed
    val windDirVal = activeMeshNode?.environmentMetrics?.windDirection
        ?: samples.lastOrNull { it.windDirection != null }?.windDirection
    val hasEnvironmentData = tempLatestVal != null ||
        humLatestVal != null ||
        pressureLatestVal != null ||
        luxLatestVal != null ||
        iaqVal != null ||
        windSpeedVal != null

    val effectiveNoiseProbeAction: ((Int) -> Unit)? = onProbeSignalNoiseFloor
        ?: onPollTelemetryNow?.let { poll -> { target -> poll(target, TelemetryPollType.LOCAL_STATS) } }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. RF Link & Noise Floor Card (collapses to 1 clickable header row when empty)
        val rfSampleTs = remember(samples) {
            samples.lastOrNull { it.noiseFloorDbm != null || it.rxSnr != null || it.rxRssi != null }?.timestampMs ?: 0L
        }
        val rfUpdateKey = listOf(
            effectiveNoiseFloorVal,
            snrLatestVal,
            rssiVal,
            hopsVal,
            activeMeshNode?.lastLocalStatsTimestampMs,
            rfSampleTs
        )
        val showTracePill = selectedNodeNum != null && onSendTraceroute != null && activeMeshNode?.isSelf != true
        val showNoisePill = selectedNodeNum != null && effectiveNoiseProbeAction != null

        InspectorSectionCard(
            title = stringResource(R.string.telemetry_card_rf_link_title),
            icon = Icons.Default.Radar,
            accentColor = HorizonColors.accent,
            updateAccentColor = HorizonColors.accent,
            updateKey = rfUpdateKey,
            identityKey = selectedNodeNum,
            showBody = hasRfLinkData || isProbingNoise || isTraceroutePending,
            updatedBadgeTestTag = "telemetry_group_rf_link_card_updated_pill",
            modifier = Modifier.testTag("telemetry_group_rf_link_card"),
            headerActions = if (showTracePill || showNoisePill) {
                {
                    if (showTracePill && selectedNodeNum != null && onSendTraceroute != null) {
                        val traceEnabled = canProbeNode && tracerouteCooldownSec <= 0 && !isTraceroutePending
                        val traceLabel = when {
                            isTraceroutePending -> stringResource(R.string.probe_polling_short)
                            tracerouteCooldownSec > 0 -> stringResource(R.string.traceroute_trace_cooldown_fmt, tracerouteCooldownSec)
                            else -> stringResource(R.string.probe_trace_short)
                        }
                        InspectorCardHeaderPillButton(
                            label = traceLabel,
                            icon = Icons.Rounded.Timeline,
                            accentColor = HorizonColors.snrStrong,
                            enabled = traceEnabled,
                            isCooldown = tracerouteCooldownSec > 0 && !isTraceroutePending,
                            isSpinning = isTraceroutePending,
                            contentDescription = stringResource(R.string.probe_traceroute),
                            testTag = "telemetry_trace_pill_button",
                            enforceMinTouchTarget = true,
                            onClick = { onSendTraceroute(selectedNodeNum) }
                        )
                    }
                    if (showNoisePill && selectedNodeNum != null && effectiveNoiseProbeAction != null) {
                        val nfEnabled = canProbeNode && !isProbingNoise && noiseCooldownSec <= 0
                        val nfLabel = when {
                            isProbingNoise -> stringResource(R.string.probe_polling_short)
                            noiseCooldownSec > 0 -> stringResource(R.string.probe_noise_cooldown_fmt, noiseCooldownSec)
                            else -> stringResource(R.string.probe_noise_short)
                        }
                        InspectorCardHeaderPillButton(
                            label = nfLabel,
                            icon = Icons.Default.Radar,
                            accentColor = HorizonColors.accent,
                            enabled = nfEnabled,
                            isCooldown = noiseCooldownSec > 0 && !isProbingNoise,
                            isSpinning = isProbingNoise,
                            contentDescription = stringResource(R.string.probe_signal_nf_cd),
                            testTag = "telemetry_noise_probe_pill_button",
                            enforceMinTouchTarget = true,
                            onClick = { effectiveNoiseProbeAction(selectedNodeNum) }
                        )
                    }
                }
            } else null
        ) {
            if (hasRfLinkData) {
                val rfItems = buildList<@Composable (Modifier) -> Unit> {
                    add { m ->
                        TelemetryKpiCard(
                            label = stringResource(R.string.telemetry_kpi_noise_floor_label),
                            value = noiseFloorText,
                            subValue = noiseFloorSubText,
                            freshnessText = noiseFloorFreshness,
                            icon = Icons.Default.Radar,
                            accentColor = noiseFloorAccent,
                            valueColor = if (effectiveNoiseFloorVal != null) noiseFloorAccent else null,
                            testTag = "kpi_noise_floor_card",
                            containerColor = palette.level2MetricWell,
                            changeTrigger = effectiveNoiseFloorVal to resolvedUiState.noiseFloorDbm.latestTimestampMs,
                            identityKey = "${selectedNodeNum}_kpi_noise_floor_card",
                            modifier = m
                        )
                    }
                    if (snrLatestVal != null) {
                        add { m ->
                            TelemetryKpiCard(
                                label = "SNR",
                                value = snrLatestText,
                                subValue = snrSubText,
                                freshnessText = snrFreshness,
                                icon = Icons.Default.Sensors,
                                accentColor = snrColor ?: HorizonColors.accent,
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
                                subValue = rssiSubText,
                                freshnessText = TimeUtils.formatMetricFreshness(
                                    resolvedUiState.rssiDbm.latestTimestampMs,
                                    liveNowMs
                                ),
                                icon = Icons.Rounded.Router,
                                accentColor = HorizonColors.accent,
                                testTag = "kpi_rssi_card",
                                containerColor = palette.level2MetricWell,
                                changeTrigger = Triple(rssiVal, linkMarginDb, resolvedUiState.rssiDbm.latestTimestampMs),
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
                                accentColor = if (hopsVal == 0) HorizonColors.snrStrong else HorizonColors.snrMarginal,
                                testTag = "kpi_hops_card",
                                containerColor = palette.level2MetricWell,
                                changeTrigger = hopsVal to activeMeshNode?.viaMqtt,
                                identityKey = "${selectedNodeNum}_kpi_hops_card",
                                modifier = m
                            )
                        }
                    }
                }
                TelemetryTwoColumnWellGrid(items = rfItems)
                activeMeshNode?.lastHeard?.takeIf { it > 0L }?.let { lh ->
                    Spacer(modifier = Modifier.height(8.dp))
                    TacticalCardFooter(
                        text = "Last Heard: ${MeshGeoUtils.formatRelativeTime(lh)} (${MeshGeoUtils.formatAbsoluteTime(lh)})"
                    )
                }
            }
            if (isTraceroutePending) {
                if (hasRfLinkData) Spacer(modifier = Modifier.height(8.dp))
                InspectorPendingBanner(
                    text = stringResource(R.string.traceroute_awaiting_reply),
                    accentColor = HorizonColors.snrMarginal,
                    testTag = "telemetry_traceroute_pending_badge"
                )
            }
            if (isProbingNoise) {
                if (hasRfLinkData || isTraceroutePending) Spacer(modifier = Modifier.height(8.dp))
                InspectorPendingBanner(
                    text = stringResource(R.string.probe_probing_signal_nf),
                    accentColor = HorizonColors.accent,
                    testTag = "telemetry_signal_nf_pending_badge"
                )
            }
        }

        // 2. Device Telemetry Card (Power, Battery, ChUtil, AirUtilTX, Uptime, INA219)
        val deviceSampleTs = remember(samples) {
            samples.lastOrNull {
                it.batteryLevel != null ||
                    it.voltage != null ||
                    it.channelUtilization != null ||
                    it.airUtilTx != null ||
                    it.envVoltage != null ||
                    it.envCurrent != null
            }?.timestampMs ?: 0L
        }
        val deviceUpdateKey = listOf(
            battLatestVal,
            voltLatestVal,
            chUtilLatestVal,
            airUtilLatestVal,
            inaVLatest,
            inaCLatest,
            powerMetrics,
            deviceSampleTs
        )
        InspectorSectionCard(
            title = stringResource(R.string.telemetry_card_device_title),
            icon = Icons.Default.BatteryChargingFull,
            accentColor = battColor ?: HorizonColors.snrStrong,
            updateAccentColor = HorizonColors.snrStrong,
            updateKey = deviceUpdateKey,
            identityKey = selectedNodeNum,
            showBody = hasDeviceData || isPollingDevice,
            updatedBadgeTestTag = "telemetry_group_power_card_updated_pill",
            modifier = Modifier.testTag("telemetry_group_power_card"),
            headerActions = if (selectedNodeNum != null && onPollTelemetryNow != null) {
                {
                    val pollEnabled = canProbeNode && !isPollingDevice && deviceCooldownSec <= 0
                    val pollLabel = when {
                        isPollingDevice -> stringResource(R.string.probe_polling_short)
                        deviceCooldownSec > 0 -> stringResource(R.string.probe_poll_cooldown_fmt, deviceCooldownSec)
                        else -> stringResource(R.string.probe_poll_short)
                    }
                    InspectorCardHeaderPillButton(
                        label = pollLabel,
                        icon = Icons.Rounded.Sync,
                        accentColor = HorizonColors.snrStrong,
                        enabled = pollEnabled,
                        isCooldown = deviceCooldownSec > 0 && !isPollingDevice,
                        isSpinning = isPollingDevice,
                        contentDescription = stringResource(R.string.probe_polling_device_cd),
                        testTag = "telemetry_poll_device_pill_button",
                        enforceMinTouchTarget = true,
                        onClick = { onPollTelemetryNow(selectedNodeNum, TelemetryPollType.DEVICE) }
                    )
                }
            } else null
        ) {
            if (hasDeviceData) {
                val deviceItems = buildList<@Composable (Modifier) -> Unit> {
                    if (battLatestVal != null) {
                        add { m ->
                            TelemetryKpiCard(
                                label = "Battery",
                                value = battLatestText,
                                subValue = battSubText,
                                freshnessText = battFreshness,
                                icon = Icons.Default.BatteryChargingFull,
                                accentColor = battColor ?: HorizonColors.snrStrong,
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
                                accentColor = HorizonColors.snrStrong,
                                testTag = "kpi_voltage_card",
                                containerColor = palette.level2MetricWell,
                                changeTrigger = voltLatestVal to resolvedUiState.voltageV.latestTimestampMs,
                                identityKey = "${selectedNodeNum}_kpi_voltage_card",
                                modifier = m
                            )
                        }
                    }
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
                                accentColor = HorizonColors.accent,
                                testTag = "kpi_airutil_tx_card",
                                containerColor = palette.level2MetricWell,
                                changeTrigger = airUtilLatestVal to resolvedUiState.airUtilTxPct.latestTimestampMs,
                                identityKey = "${selectedNodeNum}_kpi_airutil_tx_card",
                                modifier = m
                            )
                        }
                    }
                    if (uptimeSeconds != null && uptimeSeconds > 0L) {
                        add { m ->
                            TelemetryKpiCard(
                                label = "Uptime",
                                value = formatTelemetryUptime(uptimeSeconds),
                                subValue = "Device runtime",
                                freshnessText = "",
                                icon = Icons.Rounded.History,
                                accentColor = HorizonColors.snrStrong,
                                testTag = "kpi_uptime_card",
                                containerColor = palette.level2MetricWell,
                                changeTrigger = uptimeSeconds,
                                identityKey = "${selectedNodeNum}_kpi_uptime_card",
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
                                accentColor = HorizonColors.accent,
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
                if (deviceItems.isNotEmpty()) {
                    TelemetryTwoColumnWellGrid(items = deviceItems)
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
                    if (rails.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("telemetry_power_metrics_card"),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "INA219 Power Rails",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = HorizonColors.accent
                            )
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
                                            accentColor = HorizonColors.accent,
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
            }
            if (isPollingDevice) {
                if (hasDeviceData) Spacer(modifier = Modifier.height(8.dp))
                InspectorPendingBanner(
                    text = "${stringResource(R.string.probe_polling_sensors)} (${telemetryPollState.pollType.shortLabel})",
                    accentColor = HorizonColors.accent,
                    testTag = "telemetry_poll_pending_badge"
                )
            }
        }

        // 3. Environment Telemetry Card (collapses to 1 clickable header row when empty)
        val envSampleTs = remember(samples) {
            samples.lastOrNull {
                it.temperatureCelsius != null ||
                    it.relativeHumidity != null ||
                    it.barometricPressure != null ||
                    it.lux != null ||
                    it.iaq != null ||
                    it.windSpeed != null
            }?.timestampMs ?: 0L
        }
        val envUpdateKey = listOf(
            tempLatestVal,
            humLatestVal,
            pressureLatestVal,
            luxLatestVal,
            iaqVal,
            windSpeedVal,
            envSampleTs
        )
        InspectorSectionCard(
            title = stringResource(R.string.telemetry_card_environment_title),
            icon = Icons.Default.DeviceThermostat,
            accentColor = HorizonColors.snrMarginal,
            updateAccentColor = HorizonColors.snrMarginal,
            updateKey = envUpdateKey,
            identityKey = selectedNodeNum,
            showBody = hasEnvironmentData || isPollingEnvironment,
            updatedBadgeTestTag = "telemetry_group_environment_card_updated_pill",
            modifier = Modifier.testTag("telemetry_group_environment_card"),
            headerActions = if (selectedNodeNum != null && onPollTelemetryNow != null) {
                {
                    val pollEnabled = canProbeNode && !isPollingEnvironment && envCooldownSec <= 0
                    val pollLabel = when {
                        isPollingEnvironment -> stringResource(R.string.probe_polling_short)
                        envCooldownSec > 0 -> stringResource(R.string.probe_poll_cooldown_fmt, envCooldownSec)
                        else -> stringResource(R.string.probe_poll_short)
                    }
                    InspectorCardHeaderPillButton(
                        label = pollLabel,
                        icon = Icons.Rounded.Sync,
                        accentColor = HorizonColors.snrMarginal,
                        enabled = pollEnabled,
                        isCooldown = envCooldownSec > 0 && !isPollingEnvironment,
                        isSpinning = isPollingEnvironment,
                        contentDescription = stringResource(R.string.probe_polling_env_cd),
                        testTag = "telemetry_poll_env_pill_button",
                        enforceMinTouchTarget = true,
                        onClick = { onPollTelemetryNow(selectedNodeNum, TelemetryPollType.ENVIRONMENT) }
                    )
                }
            } else null
        ) {
            if (hasEnvironmentData) {
                val envItems = buildList<@Composable (Modifier) -> Unit> {
                    if (tempLatestVal != null) {
                        add { m ->
                            TelemetryKpiCard(
                                label = "Temperature",
                                value = tempLatestText,
                                subValue = tempSubText,
                                freshnessText = tempFreshness,
                                icon = Icons.Default.DeviceThermostat,
                                accentColor = HorizonColors.snrMarginal,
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
                                accentColor = HorizonColors.accent,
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
                                accentColor = HorizonColors.snrMarginal,
                                testTag = "kpi_lux_card",
                                containerColor = palette.level2MetricWell,
                                changeTrigger = luxLatestVal to resolvedUiState.lux.latestTimestampMs,
                                identityKey = "${selectedNodeNum}_kpi_lux_card",
                                modifier = m
                            )
                        }
                    }
                    if (iaqVal != null) {
                        add { m ->
                            TelemetryKpiCard(
                                label = "Air Quality (IAQ)",
                                value = "$iaqVal",
                                subValue = iaqDescriptor(iaqVal),
                                freshnessText = "",
                                icon = Icons.Rounded.Air,
                                accentColor = HorizonColors.snrStrong,
                                testTag = "kpi_iaq_card",
                                containerColor = palette.level2MetricWell,
                                changeTrigger = iaqVal,
                                identityKey = "${selectedNodeNum}_kpi_iaq_card",
                                modifier = m
                            )
                        }
                    }
                    if (windSpeedVal != null) {
                        val windMph = windSpeedVal * 2.23694f
                        add { m ->
                            TelemetryKpiCard(
                                label = "Wind",
                                value = String.format(Locale.US, "%.1f mph", windMph),
                                subValue = windDirVal?.let { "Dir ${it}°" } ?: String.format(Locale.US, "%.1f m/s", windSpeedVal),
                                freshnessText = "",
                                icon = Icons.Rounded.Air,
                                accentColor = HorizonColors.accent,
                                testTag = "kpi_wind_card",
                                containerColor = palette.level2MetricWell,
                                changeTrigger = windSpeedVal to windDirVal,
                                identityKey = "${selectedNodeNum}_kpi_wind_card",
                                modifier = m
                            )
                        }
                    }
                }
                TelemetryTwoColumnWellGrid(items = envItems)
            }
            if (isPollingEnvironment) {
                if (hasEnvironmentData) Spacer(modifier = Modifier.height(8.dp))
                InspectorPendingBanner(
                    text = "${stringResource(R.string.probe_polling_sensors)} (${telemetryPollState.pollType.shortLabel})",
                    accentColor = HorizonColors.snrMarginal,
                    testTag = "telemetry_poll_pending_badge"
                )
            }
        }

        // BLE disconnected guidance chip when interactive pills are muted
        if (!isBleConnected && selectedNodeNum != null &&
            (onPollTelemetryNow != null || effectiveNoiseProbeAction != null || onSendTraceroute != null)
        ) {
            Surface(
                color = palette.level1CardSurface,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, palette.wellBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("telemetry_ble_disconnected_hint")
            ) {
                Text(
                    text = stringResource(R.string.telemetry_connect_ble_to_poll),
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 12.sp,
                    color = palette.textMuted,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        // Clickable Received Telemetry Records summary bar -> TelemetryRecordsSheet
        TacticalStatusCard(
            statusBarColor = HorizonColors.accent,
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
                        tint = HorizonColors.accent,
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
                    tint = HorizonColors.accent,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        meshHealth?.let { health ->
            MeshHealthOverviewCard(
                health = health,
                neighborSnrValues = neighborSnrValues,
                neighborRssiValues = neighborRssiValues
            )
        }
        val batteryTrend = samples.mapNotNull { it.batteryLevel?.toFloat() }
        if (batteryTrend.size >= 2) {
            Text(
                text = "Battery trend",
                style = MaterialTheme.typography.labelMedium,
                color = palette.textSecondary
            )
            TelemetrySparkline(values = batteryTrend.takeLast(48))
        }

        // Preserved Network Weather Overview Card
        WeatherNetworkOverviewCard(
            rows = weatherOverviewRows,
            selectedNodeNum = selectedNodeNum,
            onSelectNodeNum = onSelectNodeNum,
            onToggleNodeFavorite = onToggleNodeFavorite,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/**
 * Tab 2 — Historical Charts & Export Pane:
 * Timeframe selector (24H / 7D / 30D / All), CSV/JSON exports, dedicated scrubbable
 * Noise Floor History chart, plus SNR, Channel/Air Utilization, Power/Battery, and Environment charts.
 */
@Composable
internal fun TelemetryChartsPane(
    samples: List<TelemetrySampleEntity>,
    gpsPointsEmpty: Boolean,
    timeframe: TelemetryTimeframe,
    selectedNodeNum: Int?,
    telemetryPollState: TelemetryPollUiState,
    isBleConnected: Boolean,
    onSelectTimeframe: (TelemetryTimeframe) -> Unit,
    onExportCsv: () -> Unit,
    onExportJson: () -> Unit,
    onProbeSignalNoiseFloor: ((Int) -> Unit)?,
    compareSamples: List<TelemetrySampleEntity> = emptyList(),
    nodeOptions: List<TelemetryNodeOption> = emptyList(),
    onSelectCompareNodeNum: (Int?) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current

    val noiseFloorPoints = remember(samples) {
        samples.mapNotNull { s ->
            s.noiseFloorDbm?.takeIf { it.isFinite() && it != 0f }?.let { nf ->
                ChartDataPoint(timestampMs = s.timestampMs, value = nf)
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

    val hasAnyNonNfSeries = snrPoints.isNotEmpty() ||
        chUtilPoints.isNotEmpty() ||
        airUtilTxPoints.isNotEmpty() ||
        voltPoints.isNotEmpty() ||
        batteryPoints.isNotEmpty() ||
        tempPoints.isNotEmpty() ||
        humPoints.isNotEmpty() ||
        pressurePoints.isNotEmpty() ||
        luxPoints.isNotEmpty()

    val unsignedNodeNum = selectedNodeNum?.let { it.toLong() and 0xFFFFFFFFL }
    val isProbingNoise = telemetryPollState.isNoiseFloorPendingFor(unsignedNodeNum)
    val noiseCooldownSec = telemetryPollState.noiseFloorCooldownRemainingSec
    val canProbeNoise = isBleConnected && selectedNodeNum != null && unsignedNodeNum != null && unsignedNodeNum > 0L

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (nodeOptions.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = compareSamples.isEmpty(),
                    onClick = { onSelectCompareNodeNum(null) },
                    label = { Text("No compare") },
                    modifier = Modifier.testTag("telemetry_compare_none")
                )
                nodeOptions.filter { it.nodeNum != selectedNodeNum }.take(8).forEach { option ->
                    FilterChip(
                        selected = false,
                        onClick = { onSelectCompareNodeNum(option.nodeNum) },
                        label = { Text(option.shortName.ifBlank { option.displayName }) },
                        modifier = Modifier.testTag("telemetry_compare_${option.nodeNum}")
                    )
                }
            }
        }

        // Timeframe filter pills + CSV / JSON export buttons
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
                        .testTag("telemetry_timeframe_${tf.label.lowercase(Locale.US)}")
                )
            }

            Spacer(modifier = Modifier.width(4.dp))

            OutlinedButton(
                onClick = onExportCsv,
                enabled = selectedNodeNum != null && (samples.isNotEmpty() || !gpsPointsEmpty),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                border = BorderStroke(1.dp, HorizonColors.accent.copy(alpha = 0.65f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = HorizonColors.accent),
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
                enabled = selectedNodeNum != null && (samples.isNotEmpty() || !gpsPointsEmpty),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                border = BorderStroke(1.dp, HorizonColors.snrMarginal.copy(alpha = 0.65f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = HorizonColors.snrMarginal),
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

        // Dedicated Scrubbable Noise Floor History Trend Chart
        NoiseFloorHistoryChartCard(
            points = noiseFloorPoints,
            canProbeNoise = canProbeNoise && onProbeSignalNoiseFloor != null,
            isProbingNoise = isProbingNoise,
            noiseCooldownSec = noiseCooldownSec,
            onProbeNoise = if (selectedNodeNum != null && onProbeSignalNoiseFloor != null) {
                { onProbeSignalNoiseFloor(selectedNodeNum) }
            } else null
        )

        if (snrPoints.isNotEmpty()) {
            val latestSnrColor = when {
                snrPoints.last().value >= 0f -> HorizonColors.snrStrong
                snrPoints.last().value >= -8f -> HorizonColors.snrMarginal
                else -> HorizonColors.snrWeak
            }
            ScrubbableTelemetryChartCard(
                title = "SNR Signal Stability (dB)",
                points = snrPoints,
                lineColor = latestSnrColor,
                unitSuffix = " dB",
                decimals = 1,
                emptyLabel = "No SNR readings in timeframe",
                testTag = "chart_rf_snr"
            )
        }

        if (chUtilPoints.isNotEmpty() || airUtilTxPoints.isNotEmpty()) {
            ChannelUtilizationChartCard(
                chUtilPoints = chUtilPoints,
                airUtilTxPoints = airUtilTxPoints
            )
        }

        if (voltPoints.isNotEmpty() || batteryPoints.isNotEmpty()) {
            CombinedDualSeriesChartCard(
                title = "Voltage (V) & Battery (%) History",
                primarySeries = voltPoints,
                primaryLabel = "V",
                primaryColor = HorizonColors.snrStrong,
                primaryDecimals = 2,
                primaryUnit = "V",
                secondarySeries = batteryPoints,
                secondaryLabel = "Batt",
                secondaryColor = HorizonColors.accent,
                secondaryDecimals = 0,
                secondaryUnit = "%",
                testTag = "chart_power_voltage_battery"
            )
        }

        if (tempPoints.isNotEmpty() || humPoints.isNotEmpty() || pressurePoints.isNotEmpty()) {
            CombinedEnvironmentChartCard(
                tempPoints = tempPoints,
                humPoints = humPoints,
                pressurePoints = pressurePoints
            )
        }

        val iaqPoints = remember(samples) {
            samples.mapNotNull { s ->
                s.iaq?.let { ChartDataPoint(timestampMs = s.timestampMs, value = it.toFloat()) }
            }
        }
        if (iaqPoints.isNotEmpty()) {
            ScrubbableTelemetryChartCard(
                title = "Air Quality (IAQ)",
                points = iaqPoints,
                lineColor = HorizonColors.accent,
                unitSuffix = "",
                decimals = 0,
                emptyLabel = "No IAQ readings",
                testTag = "chart_iaq"
            )
        }
        val powerCh1Points = remember(samples) {
            samples.mapNotNull { s ->
                s.powerCh1Voltage?.let { ChartDataPoint(timestampMs = s.timestampMs, value = it) }
            }
        }
        if (powerCh1Points.isNotEmpty()) {
            ScrubbableTelemetryChartCard(
                title = "Power Channel 1 Voltage",
                points = powerCh1Points,
                lineColor = HorizonColors.snrStrong,
                unitSuffix = " V",
                decimals = 2,
                emptyLabel = "No power-channel readings",
                testTag = "chart_power_ch1"
            )
        }
        val compareSnr = remember(compareSamples) {
            compareSamples.mapNotNull { s ->
                s.rxSnr?.takeIf { it.isFinite() }?.let { ChartDataPoint(timestampMs = s.timestampMs, value = it) }
            }
        }
        if (snrPoints.isNotEmpty() && compareSnr.isNotEmpty()) {
            CombinedDualSeriesChartCard(
                title = "SNR comparison",
                primarySeries = snrPoints,
                primaryLabel = "This node",
                primaryColor = HorizonColors.accent,
                primaryDecimals = 1,
                primaryUnit = "dB",
                secondarySeries = compareSnr,
                secondaryLabel = "Compare",
                secondaryColor = HorizonColors.snrMarginal,
                secondaryDecimals = 1,
                secondaryUnit = "dB",
                testTag = "chart_snr_comparison"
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

        if (!hasAnyNonNfSeries && noiseFloorPoints.isEmpty()) {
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
                        text = stringResource(R.string.telemetry_charts_empty_hint),
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.textSecondary
                    )
                }
            }
        }
    }
}

/**
 * Dedicated scrubbable RF Noise Floor History chart with clean (-105 dBm) and noisy (-95 dBm)
 * threshold reference bands, window Avg/Min/Max badge, and one-tap Noise probe CTA when < 2 points exist.
 */
@Composable
internal fun NoiseFloorHistoryChartCard(
    points: List<ChartDataPoint>,
    canProbeNoise: Boolean,
    isProbingNoise: Boolean,
    noiseCooldownSec: Int,
    onProbeNoise: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    var scrubbedIndex by remember(points) { mutableIntStateOf(-1) }
    val activePoint = points.getOrNull(scrubbedIndex) ?: points.lastOrNull()
    val lineColor = noiseFloorAccentColor(activePoint?.value)

    val avgNf = remember(points) {
        points.takeIf { it.isNotEmpty() }?.map { it.value.toDouble() }?.average()?.roundToInt()
    }
    val minNf = remember(points) { points.minOfOrNull { it.value }?.roundToInt() }
    val maxNf = remember(points) { points.maxOfOrNull { it.value }?.roundToInt() }

    TacticalStatusCard(
        statusBarColor = lineColor,
        modifier = modifier
            .fillMaxWidth()
            .testTag("chart_rf_noise_floor")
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Radar,
                        contentDescription = null,
                        tint = lineColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.telemetry_chart_noise_floor_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (activePoint != null) {
                    val timeStr = chartTimeFormatter.format(Instant.ofEpochMilli(activePoint.timestampMs))
                    Text(
                        text = formatMetricAnnotatedString(
                            "${activePoint.value.roundToInt()} dBm • $timeStr",
                            palette.textUnitSuffix,
                            12.sp
                        ),
                        style = MaterialTheme.typography.labelSmall.tnum(),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = lineColor,
                        maxLines = 1
                    )
                }
            }

            if (avgNf != null && minNf != null && maxNf != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Avg $avgNf dBm • Min $minNf • Max $maxNf dBm",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        style = MaterialTheme.typography.labelSmall.tnum(),
                        color = palette.textSecondary,
                        modifier = Modifier.testTag("chart_noise_floor_summary")
                    )
                    Text(
                        text = "${points.size} pts",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        style = MaterialTheme.typography.labelSmall.tnum(),
                        color = palette.textMuted
                    )
                }
            }

            if (points.isEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.level0Backdrop)
                        .border(1.dp, palette.wellBorder, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.telemetry_chart_noise_floor_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textMuted,
                        modifier = Modifier.weight(1f)
                    )
                    if (onProbeNoise != null) {
                        Spacer(modifier = Modifier.width(8.dp))
                        val nfLabel = when {
                            isProbingNoise -> stringResource(R.string.probe_polling_short)
                            noiseCooldownSec > 0 -> stringResource(R.string.probe_noise_cooldown_fmt, noiseCooldownSec)
                            else -> stringResource(R.string.probe_noise_short)
                        }
                        InspectorCardHeaderPillButton(
                            label = nfLabel,
                            icon = Icons.Default.Radar,
                            accentColor = HorizonColors.accent,
                            enabled = canProbeNoise && !isProbingNoise && noiseCooldownSec <= 0,
                            isCooldown = noiseCooldownSec > 0 && !isProbingNoise,
                            isSpinning = isProbingNoise,
                            contentDescription = stringResource(R.string.probe_signal_nf_cd),
                            testTag = "chart_noise_floor_probe_button",
                            enforceMinTouchTarget = true,
                            onClick = onProbeNoise
                        )
                    }
                }
            } else {
                val rawMin = minOf(points.minOf { it.value }, -115f)
                val rawMax = maxOf(points.maxOf { it.value }, -90f)
                val paddedMin = (rawMin - 3f).coerceAtMost(-120f)
                val paddedMax = (rawMax + 3f).coerceAtLeast(-85f)
                val paddedSpan = (paddedMax - paddedMin).coerceAtLeast(10f)
                val strongThresholdColor = HorizonColors.snrStrong
                val weakThresholdColor = HorizonColors.snrWeak
                val dotCenterColor = palette.level1CardSurface

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .width(44.dp)
                            .fillMaxHeight()
                            .padding(vertical = 10.dp)
                            .testTag("chart_noise_floor_y_axis"),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            text = "${paddedMax.roundToInt()}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            color = palette.textMuted
                        )
                        Text(
                            text = "dBm",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            color = palette.textMuted
                        )
                        Text(
                            text = "${paddedMin.roundToInt()}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            color = palette.textMuted
                        )
                    }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.level2MetricWell)
                        .border(1.dp, palette.wellBorder, RoundedCornerShape(10.dp))
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp, vertical = 12.dp)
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
                                detectHorizontalDragGestures { change, _ ->
                                    change.consume()
                                    if (points.size > 1 && size.width > 0) {
                                        val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                        scrubbedIndex = (frac * (points.size - 1)).roundToInt()
                                    }
                                }
                            }
                    ) {
                        val w = size.width
                        val h = size.height
                        if (w <= 0f || h <= 0f) return@Canvas

                        fun yForDbm(dbm: Float): Float {
                            val norm = ((dbm - paddedMin) / paddedSpan).coerceIn(0f, 1f)
                            return h - (norm * h)
                        }

                        // Reference threshold dashed lines: -105 dBm (Clean) & -95 dBm (Noisy)
                        val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                        drawLine(
                            color = strongThresholdColor.copy(alpha = 0.45f),
                            start = Offset(0f, yForDbm(-105f)),
                            end = Offset(w, yForDbm(-105f)),
                            strokeWidth = 1.5f,
                            pathEffect = dashEffect
                        )
                        drawLine(
                            color = weakThresholdColor.copy(alpha = 0.45f),
                            start = Offset(0f, yForDbm(-95f)),
                            end = Offset(w, yForDbm(-95f)),
                            strokeWidth = 1.5f,
                            pathEffect = dashEffect
                        )

                        val coords = points.mapIndexed { idx, pt ->
                            val x = if (points.size == 1) w * 0.5f else w * (idx.toFloat() / (points.size - 1))
                            Offset(x, yForDbm(pt.value))
                        }

                        if (coords.size >= 2) {
                            val linePath = Path().apply {
                                moveTo(coords.first().x, coords.first().y)
                                for (i in 1 until coords.size) lineTo(coords[i].x, coords[i].y)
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
                                    colors = listOf(lineColor.copy(alpha = 0.25f), lineColor.copy(alpha = 0.02f))
                                )
                            )
                            drawPath(
                                path = linePath,
                                color = lineColor,
                                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        } else {
                            drawCircle(
                                color = lineColor,
                                radius = 5.dp.toPx(),
                                center = coords.first()
                            )
                        }

                        val highlightIdx = if (scrubbedIndex in coords.indices) scrubbedIndex else coords.lastIndex
                        val pt = coords[highlightIdx]
                        drawLine(
                            color = lineColor.copy(alpha = 0.6f),
                            start = Offset(pt.x, 0f),
                            end = Offset(pt.x, h),
                            strokeWidth = 1.5f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                        )
                        drawCircle(color = lineColor, radius = 5.dp.toPx(), center = pt)
                        drawCircle(color = dotCenterColor, radius = 2.2.dp.toPx(), center = pt)
                    }

                    // Reference guide legend
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "≤ -105 Clean",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = HorizonColors.snrStrong.copy(alpha = 0.85f)
                        )
                        Text(
                            text = "≥ -95 Noisy",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = HorizonColors.snrWeak.copy(alpha = 0.85f)
                        )
                    }
                }
                }

                if (points.size == 1 && onProbeNoise != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.telemetry_chart_noise_floor_single_hint),
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 12.sp,
                            color = palette.textMuted,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        val nfLabel = when {
                            isProbingNoise -> stringResource(R.string.probe_polling_short)
                            noiseCooldownSec > 0 -> stringResource(R.string.probe_noise_cooldown_fmt, noiseCooldownSec)
                            else -> stringResource(R.string.probe_noise_short)
                        }
                        InspectorCardHeaderPillButton(
                            label = nfLabel,
                            icon = Icons.Default.Radar,
                            accentColor = HorizonColors.accent,
                            enabled = canProbeNoise && !isProbingNoise && noiseCooldownSec <= 0,
                            isCooldown = noiseCooldownSec > 0 && !isProbingNoise,
                            isSpinning = isProbingNoise,
                            contentDescription = stringResource(R.string.probe_signal_nf_cd),
                            testTag = "chart_noise_floor_probe_button",
                            enforceMinTouchTarget = true,
                            onClick = onProbeNoise
                        )
                    }
                }
            }
        }
    }
}

private fun formatTelemetryUptime(uptimeSeconds: Long): String {
    val days = uptimeSeconds / 86_400L
    val hours = (uptimeSeconds % 86_400L) / 3_600L
    val minutes = (uptimeSeconds % 3_600L) / 60L
    return when {
        days > 0L -> "${days}d ${hours}h"
        hours > 0L -> "${hours}h ${minutes}m"
        else -> "${minutes}m"
    }
}

private fun iaqDescriptor(iaq: Int): String = when {
    iaq <= 50 -> "Excellent"
    iaq <= 100 -> "Good"
    iaq <= 150 -> "Lightly Polluted"
    iaq <= 200 -> "Moderate"
    iaq <= 300 -> "Heavily Polluted"
    else -> "Severe"
}
