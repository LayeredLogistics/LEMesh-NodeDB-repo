package us.lemesh.nodedb.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.SolarPower
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.AutonomyTier
import us.lemesh.nodedb.data.BatteryChemistry
import us.lemesh.nodedb.data.ChargeControllerType
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.NodeMultiSampleAverages
import us.lemesh.nodedb.data.PlannedNodeEntity
import us.lemesh.nodedb.data.SolarAutonomyResult
import us.lemesh.nodedb.data.SolarHardwareConfig
import us.lemesh.nodedb.data.TelemetrySampleEntity
import us.lemesh.nodedb.data.TimeUtils
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.formatMetricAnnotatedString
import us.lemesh.nodedb.ui.theme.tnum
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun TechPowerSubView(
    config: SolarHardwareConfig,
    result: SolarAutonomyResult,
    selectedNode: MeshNode?,
    latestMeasuredSample: TelemetrySampleEntity?,
    isLocked: Boolean,
    isWide: Boolean,
    drawerExpanded: Boolean,
    onToggleDrawerExpanded: () -> Unit,
    onConfigChange: (SolarHardwareConfig) -> Unit,
    modifier: Modifier = Modifier,
    measured24hAverages: NodeMultiSampleAverages? = null,
    nowProvider: () -> Long = System::currentTimeMillis
) {
    val summaryText = remember(config) {
        val wattsLabel = if (config.solarPanelWatts % 1.0f == 0.0f) {
            "${config.solarPanelWatts.roundToInt()}W"
        } else {
            String.format(Locale.US, "%.1fW", config.solarPanelWatts)
        }
        String.format(
            Locale.US,
            "%s • %.1fV • %dmAh • %s @ %d°",
            config.chemistryEnum.label,
            config.batteryNominalVoltage,
            config.batteryCapacityMah,
            wattsLabel,
            config.panelTiltDegrees
        )
    }

    var draggingSliders by remember { mutableStateOf(emptySet<String>()) }

    if (isWide) {
        Row(
            modifier = modifier
                .fillMaxSize()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(0.95f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState(), enabled = draggingSliders.isEmpty()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TechPowerSummaryCard(
                    config = config,
                    result = result,
                    selectedNode = selectedNode,
                    latestMeasuredSample = latestMeasuredSample,
                    measured24hAverages = measured24hAverages,
                    nowMs = nowProvider()
                )
                if (isLocked) {
                    TechLockedNoticeBanner()
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            Column(
                modifier = Modifier
                    .weight(1.05f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState(), enabled = draggingSliders.isEmpty()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CollapsibleParametersDrawer(
                    summaryText = summaryText,
                    expanded = drawerExpanded,
                    onToggleExpanded = onToggleDrawerExpanded,
                    isSiteLocked = isLocked,
                    accentColor = HorizonColors.snrStrong,
                    headerTestTag = "tech_power_drawer_header",
                    lockedPillTestTag = "tech_power_drawer_site_locked_pill"
                ) {
                    TechSolarParametersForm(
                        config = config,
                        result = result,
                        controlsEnabled = !isLocked,
                        onConfigChange = onConfigChange,
                        onSliderDragChange = { key, dragging ->
                            draggingSliders = updateDraggingSliders(draggingSliders, key, dragging)
                        }
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    } else {
        Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState(), enabled = draggingSliders.isEmpty())
                .testTag("tech_power_scroll"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TechPowerSummaryCard(
                config = config,
                result = result,
                selectedNode = selectedNode,
                latestMeasuredSample = latestMeasuredSample,
                measured24hAverages = measured24hAverages,
                nowMs = nowProvider()
            )
            if (isLocked) {
                TechLockedNoticeBanner()
            }
            CollapsibleParametersDrawer(
                summaryText = summaryText,
                expanded = drawerExpanded,
                onToggleExpanded = onToggleDrawerExpanded,
                isSiteLocked = isLocked,
                accentColor = HorizonColors.snrStrong,
                headerTestTag = "tech_power_drawer_header",
                lockedPillTestTag = "tech_power_drawer_site_locked_pill"
            ) {
                TechSolarParametersForm(
                    config = config,
                    result = result,
                    controlsEnabled = !isLocked,
                    onConfigChange = onConfigChange,
                    onSliderDragChange = { key, dragging ->
                        draggingSliders = updateDraggingSliders(draggingSliders, key, dragging)
                    }
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun TechLockedNoticeBanner() {
    Surface(
        color = HorizonColors.snrMarginal.copy(alpha = 0.12f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, HorizonColors.snrMarginal.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tech_locked_notice_banner")
    ) {
        Text(
            text = stringResource(R.string.tech_locked_notice),
            style = MaterialTheme.typography.bodySmall,
            color = HorizonColors.snrMarginal,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun TechPowerSummaryCard(
    config: SolarHardwareConfig,
    result: SolarAutonomyResult,
    selectedNode: MeshNode?,
    latestMeasuredSample: TelemetrySampleEntity?,
    measured24hAverages: NodeMultiSampleAverages? = null,
    nowMs: Long = System.currentTimeMillis()
) {
    val palette = LocalTacticalPalette.current
    val tierColor = when (result.tier) {
        AutonomyTier.WINTER_PROOF -> HorizonColors.snrStrong
        AutonomyTier.MARGINAL -> HorizonColors.snrMarginal
        AutonomyTier.DEFICIT -> HorizonColors.snrWeak
    }

    TacticalStatusCard(
        statusBarColor = tierColor,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tech_solar_autonomy_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Card Header + Optimal Tilt Pill + Status Badge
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
                        .padding(end = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SolarPower,
                        contentDescription = null,
                        tint = HorizonColors.snrStrong,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.tech_solar_section_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = HorizonColors.snrMarginal.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, HorizonColors.snrMarginal.copy(alpha = 0.6f)),
                        modifier = Modifier.testTag("tech_optimal_tilt_pill")
                    ) {
                        Text(
                            text = stringResource(R.string.tech_optimal_tilt_pill, result.optimalWinterTiltDeg),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelSmall.tnum(),
                            color = HorizonColors.snrMarginal,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                        )
                    }

                    Surface(
                        color = tierColor.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, tierColor.copy(alpha = 0.7f)),
                        modifier = Modifier.testTag("tech_autonomy_tier_badge")
                    ) {
                        Text(
                            text = result.tier.label,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = tierColor,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // 4-Metric Tabular KPI Grid
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tech_solar_kpi_grid"),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SolarKpiTile(
                        label = "ZERO-SUN SURVIVAL",
                        value = String.format(Locale.US, "%.1f d", result.zeroSunSurvivalDays),
                        detail = String.format(Locale.US, "%.1f Wh usable", result.usablePackWh),
                        accentColor = tierColor,
                        modifier = Modifier.weight(1f),
                        testTag = "tech_kpi_survival"
                    )
                    SolarKpiTile(
                        label = "DAILY LOAD",
                        value = String.format(Locale.US, "%.2f Wh/d", result.totalDailyLoadWh),
                        detail = if (result.dailyHeaterLoadWh > 0.0) {
                            String.format(Locale.US, "%.1f radio + %.1f heat", result.dailyRadioLoadWh, result.dailyHeaterLoadWh)
                        } else {
                            String.format(Locale.US, "%.1f mA @ %.1fV", config.avgCurrentDrawMa, config.batteryNominalVoltage)
                        },
                        accentColor = HorizonColors.accent,
                        modifier = Modifier.weight(1f),
                        testTag = "tech_kpi_load"
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SolarKpiTile(
                        label = "WINTER HARVEST",
                        value = String.format(Locale.US, "%.2f Wh/d", result.winterHarvestWhPerDay),
                        detail = String.format(Locale.US, "%.2f PSH (Dec 21)", result.winterSolsticePeakSunHours),
                        accentColor = HorizonColors.snrMarginal,
                        modifier = Modifier.weight(1f),
                        testTag = "tech_kpi_harvest"
                    )
                    val marginSign = if (result.netDailyWinterMarginWh >= 0) "+" else ""
                    val rechargeLabel = if (result.clearSunRechargeHours.isFinite()) {
                        String.format(Locale.US, "%.1fh clear sun", result.clearSunRechargeHours)
                    } else {
                        "No solar input"
                    }
                    SolarKpiTile(
                        label = "NET WINTER MARGIN",
                        value = String.format(Locale.US, "%s%.2f Wh/d", marginSign, result.netDailyWinterMarginWh),
                        detail = rechargeLabel,
                        accentColor = if (result.netDailyWinterMarginWh >= 0.0) HorizonColors.snrStrong else HorizonColors.snrWeak,
                        modifier = Modifier.weight(1f),
                        testTag = "tech_kpi_margin"
                    )
                }
            }

            // Measured Telemetry Comparison Row (Latest primary + 24h Avg secondary)
            val measuredVoltage = selectedNode?.powerMetrics?.ch1Voltage
                ?: selectedNode?.environmentMetrics?.voltage?.toFloat()
                ?: selectedNode?.deviceMetrics?.voltage?.toFloat()
                ?: latestMeasuredSample?.envVoltage
                ?: latestMeasuredSample?.voltage
            val measuredCurrentMa = selectedNode?.powerMetrics?.ch1CurrentMa
                ?: selectedNode?.environmentMetrics?.current?.toFloat()
                ?: latestMeasuredSample?.envCurrent
            val measuredBattPct = selectedNode?.deviceMetrics?.batteryLevel ?: latestMeasuredSample?.batteryLevel
            val measuredTimestampMs = maxOf(
                latestMeasuredSample?.timestampMs ?: 0L,
                PlannedNodeEntity.normalizeTimestampMs(selectedNode?.lastHeard) ?: 0L
            )
            if (selectedNode != null && (measuredVoltage != null || measuredCurrentMa != null || measuredBattPct != null)) {
                val freshnessLabel = TimeUtils.formatMetricFreshness(measuredTimestampMs, nowMs)
                val primaryReadings = buildList {
                    measuredBattPct?.let { add(if (it > 100) "USB" else "$it%") }
                    measuredVoltage?.let { add(String.format(Locale.US, "%.2f V", it)) }
                    measuredCurrentMa?.let { add(String.format(Locale.US, "%.1f mA", it)) }
                }.joinToString(" • ")

                val avgVolt24h = measured24hAverages?.avgEnvVoltage ?: measured24hAverages?.avgVoltage
                val avgCurr24h = measured24hAverages?.avgEnvCurrentMa
                val secondaryText = buildList {
                    val avgParts = buildList {
                        avgVolt24h?.let { add(String.format(Locale.US, "%.2f V", it)) }
                        avgCurr24h?.let { add(String.format(Locale.US, "%.1f mA", it)) }
                    }
                    if (avgParts.isNotEmpty()) {
                        add("24h Avg ${avgParts.joinToString(" • Avg ")}")
                    }
                    add(String.format(Locale.US, "Modeled %.1fV / %.1fmA", config.batteryNominalVoltage, config.avgCurrentDrawMa))
                }.joinToString(" • ")

                MetricWell(
                    borderColor = HorizonColors.accent.copy(alpha = 0.45f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tech_measured_telemetry_row")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.BatteryChargingFull,
                                    contentDescription = null,
                                    tint = HorizonColors.accent,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "Measured Telemetry",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = HorizonColors.accent
                                )
                            }
                            Text(
                                text = freshnessLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp).tnum(),
                                fontFamily = JetBrainsMonoFontFamily,
                                color = palette.textSecondary,
                                maxLines = 1,
                                modifier = Modifier.testTag("tech_measured_freshness_badge")
                            )
                        }
                        Text(
                            text = formatMetricAnnotatedString(
                                text = primaryReadings,
                                unitColor = palette.textUnitSuffix,
                                unitFontSize = 12.sp
                            ),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleSmall.tnum(),
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = formatMetricAnnotatedString(
                                text = secondaryText,
                                unitColor = palette.textUnitSuffix
                            ),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp).tnum(),
                            color = palette.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TechSolarParametersForm(
    config: SolarHardwareConfig,
    result: SolarAutonomyResult,
    controlsEnabled: Boolean,
    onConfigChange: (SolarHardwareConfig) -> Unit,
    onSliderDragChange: (String, Boolean) -> Unit = { _, _ -> }
) {
    val palette = LocalTacticalPalette.current
    // 1. Battery Chemistry Selector (electrochemical DoD & cold derate only — zero hardware presets)
    Text(
        text = "1. Battery Chemistry (DoD & Sub-Freezing Derate)",
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = palette.textPrimary
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        BatteryChemistry.entries.forEach { chem ->
            val selected = config.chemistryEnum == chem
            Surface(
                color = if (selected) HorizonColors.snrStrong.copy(alpha = 0.16f) else palette.level2MetricWell,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(
                    1.dp,
                    if (selected) HorizonColors.snrStrong else palette.wellBorder
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = controlsEnabled) {
                        onConfigChange(config.copy(batteryChemistry = chem.id))
                    }
                    .testTag("tech_chem_${chem.id.lowercase(Locale.US)}")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = chem.label,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            !controlsEnabled -> palette.textMuted
                            selected -> HorizonColors.snrStrong
                            else -> palette.textPrimary
                        },
                        maxLines = 1
                    )
                    Text(
                        text = "${(chem.depthOfDischargeFraction * 100).roundToInt()}% / -${(chem.coldDerateFraction * 100).roundToInt()}%",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        color = palette.textSecondary,
                        maxLines = 1
                    )
                }
            }
        }
    }

    // 2. Nominal Pack Voltage
    HybridNumericSliderRow(
        label = "2. Nominal Pack Voltage",
        value = config.batteryNominalVoltage,
        valueRange = 3.0f..24.0f,
        step = 0.1f,
        unitSuffix = "V",
        isDecimal = true,
        accentColor = HorizonColors.snrStrong,
        sliderTestTag = "tech_slider_voltage",
        inputTestTag = "tech_input_voltage",
        enabled = controlsEnabled,
        tickValues = listOf(3.7f, 12.8f, 18.0f),
        onDragStateChange = { onSliderDragChange("tech_voltage", it) },
        onValueChange = { onConfigChange(config.copy(batteryNominalVoltage = it)) }
    )

    // 3. Battery Pack Capacity
    HybridNumericSliderRow(
        label = "3. Battery Pack Capacity",
        value = config.batteryCapacityMah.toFloat(),
        valueRange = 500f..50_000f,
        step = 100f,
        unitSuffix = "mAh",
        isDecimal = false,
        accentColor = HorizonColors.snrStrong,
        sliderTestTag = "tech_slider_capacity",
        inputTestTag = "tech_input_capacity",
        enabled = controlsEnabled,
        tickValues = listOf(5000f, 10000f, 20000f, 35000f),
        onDragStateChange = { onSliderDragChange("tech_capacity", it) },
        onValueChange = { onConfigChange(config.copy(batteryCapacityMah = it.roundToInt())) }
    )

    // 4. Average Continuous Node Draw
    HybridNumericSliderRow(
        label = "4. Avg Continuous Node Draw",
        value = config.avgCurrentDrawMa,
        valueRange = 1.0f..250.0f,
        step = 1.0f,
        unitSuffix = "mA",
        isDecimal = false,
        accentColor = HorizonColors.accent,
        sliderTestTag = "tech_slider_draw",
        inputTestTag = "tech_input_draw",
        enabled = controlsEnabled,
        tickValues = listOf(15f, 30f, 60f, 120f, 180f),
        onDragStateChange = { onSliderDragChange("tech_draw", it) },
        onValueChange = { onConfigChange(config.copy(avgCurrentDrawMa = it)) }
    )

    // 5. Solar Panel Rated Output
    HybridNumericSliderRow(
        label = "5. Solar Panel Rated Output",
        value = config.solarPanelWatts,
        valueRange = 0.0f..100.0f,
        step = 1.0f,
        unitSuffix = "W",
        isDecimal = false,
        accentColor = HorizonColors.snrMarginal,
        sliderTestTag = "tech_slider_panel_watts",
        inputTestTag = "tech_input_panel_watts",
        enabled = controlsEnabled,
        tickValues = listOf(5f, 10f, 20f, 50f),
        onDragStateChange = { onSliderDragChange("tech_panel", it) },
        onValueChange = { onConfigChange(config.copy(solarPanelWatts = it)) }
    )

    // 6. Panel Tilt Angle + Snap to Optimal Winter Tilt
    HybridNumericSliderRow(
        label = "6. Panel Tilt Angle",
        value = config.panelTiltDegrees.toFloat(),
        valueRange = 0f..90f,
        step = 5f,
        unitSuffix = "°",
        isDecimal = false,
        accentColor = HorizonColors.snrMarginal,
        sliderTestTag = "tech_slider_tilt",
        inputTestTag = "tech_input_tilt",
        enabled = controlsEnabled,
        tickValues = listOf(15f, 30f, 45f, 60f, 75f),
        onDragStateChange = { onSliderDragChange("tech_tilt", it) },
        onValueChange = { onConfigChange(config.copy(panelTiltDegrees = it.roundToInt())) }
    )
    OutlinedButton(
        onClick = {
            onConfigChange(config.copy(panelTiltDegrees = result.optimalWinterTiltDeg))
        },
        enabled = controlsEnabled && config.panelTiltDegrees != result.optimalWinterTiltDeg,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, HorizonColors.snrMarginal.copy(alpha = 0.7f)),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = HorizonColors.snrMarginal,
            disabledContentColor = palette.textMuted
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("tech_snap_optimal_tilt_button")
    ) {
        Icon(
            imageVector = Icons.Rounded.WbSunny,
            contentDescription = null,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.tech_snap_optimal_tilt, result.optimalWinterTiltDeg),
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }

    // 7. Charge Controller Type + Explicit Efficiency (%)
    Text(
        text = "7. Charge Controller & Efficiency",
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = palette.textPrimary
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ChargeControllerType.entries.forEach { ctrl ->
            val selected = config.controllerEnum == ctrl
            Surface(
                color = if (selected) HorizonColors.accent.copy(alpha = 0.16f) else palette.level2MetricWell,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, if (selected) HorizonColors.accent else palette.wellBorder),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = controlsEnabled) {
                        onConfigChange(
                            config.copy(
                                chargeControllerType = ctrl.id,
                                controllerEfficiencyPct = ctrl.defaultEfficiencyPct
                            )
                        )
                    }
                    .testTag("tech_ctrl_${ctrl.id.lowercase(Locale.US)}")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "${ctrl.label} (${ctrl.defaultEfficiencyPct}%)",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            !controlsEnabled -> palette.textMuted
                            selected -> HorizonColors.accent
                            else -> palette.textPrimary
                        }
                    )
                }
            }
        }
    }
    HybridNumericSliderRow(
        label = "Controller Conversion Efficiency",
        value = config.controllerEfficiencyPct.toFloat(),
        valueRange = 60f..98f,
        step = 1f,
        unitSuffix = "%",
        isDecimal = false,
        accentColor = HorizonColors.accent,
        sliderTestTag = "tech_slider_controller_eff",
        inputTestTag = "tech_input_controller_eff",
        enabled = controlsEnabled,
        tickValues = listOf(75f, 85f, 94f),
        onDragStateChange = { onSliderDragChange("tech_ctrl_eff", it) },
        onValueChange = { onConfigChange(config.copy(controllerEfficiencyPct = it.roundToInt())) }
    )

    // 8. Thermostatic Winter Heater & Nightly Duty Cycle
    HybridNumericSliderRow(
        label = "8. Thermostatic Winter Heater (0 = Off)",
        value = config.winterHeaterWatts,
        valueRange = 0.0f..20.0f,
        step = 0.5f,
        unitSuffix = "W",
        isDecimal = true,
        accentColor = HorizonColors.snrMarginal,
        sliderTestTag = "tech_slider_heater_watts",
        inputTestTag = "tech_input_heater_watts",
        enabled = controlsEnabled,
        tickValues = listOf(5f, 10f, 15f),
        onDragStateChange = { onSliderDragChange("tech_heater_watts", it) },
        onValueChange = { onConfigChange(config.copy(winterHeaterWatts = it)) }
    )
    HybridNumericSliderRow(
        label = "Nightly Heater Duty Cycle (8h window)",
        value = config.heaterDutyCyclePct.toFloat(),
        valueRange = 0f..100f,
        step = 5f,
        unitSuffix = "%",
        isDecimal = false,
        accentColor = HorizonColors.snrMarginal,
        sliderTestTag = "tech_slider_heater_duty",
        inputTestTag = "tech_input_heater_duty",
        enabled = controlsEnabled && config.winterHeaterWatts > 0.0f,
        tickValues = listOf(25f, 50f, 75f),
        onDragStateChange = { onSliderDragChange("tech_heater_duty", it) },
        onValueChange = { onConfigChange(config.copy(heaterDutyCyclePct = it.roundToInt())) }
    )

    // 9. Winter Overcast / Snow Derating
    HybridNumericSliderRow(
        label = "9. Winter Overcast / Snow Derating",
        value = config.winterDeratingPct.toFloat(),
        valueRange = 0f..75f,
        step = 5f,
        unitSuffix = "%",
        isDecimal = false,
        accentColor = HorizonColors.snrMarginal,
        sliderTestTag = "tech_slider_winter_derate",
        inputTestTag = "tech_input_winter_derate",
        enabled = controlsEnabled,
        tickValues = listOf(20f, 40f, 60f),
        onDragStateChange = { onSliderDragChange("tech_derate", it) },
        onValueChange = { onConfigChange(config.copy(winterDeratingPct = it.roundToInt())) }
    )
}

@Composable
private fun SolarKpiTile(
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
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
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
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleSmall.tnum(),
                color = accentColor,
                maxLines = 1
            )
            Text(
                text = formatMetricAnnotatedString(
                    text = detail,
                    unitColor = palette.textUnitSuffix
                ),
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                style = MaterialTheme.typography.labelSmall.tnum(),
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
