package us.lemesh.nodedb.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.SyncAlt
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.BenchMarginTier
import us.lemesh.nodedb.data.ConnectedRadioRfProfile
import us.lemesh.nodedb.data.HardwarePowerDefaults
import us.lemesh.nodedb.data.LoraBenchResult
import us.lemesh.nodedb.data.LoraBenchConfig
import us.lemesh.nodedb.data.LoraBenchEngine
import us.lemesh.nodedb.data.LoraCodingRate
import us.lemesh.nodedb.data.LowDataRateMode
import us.lemesh.nodedb.data.MeasuredOverAirLink
import us.lemesh.nodedb.data.MeshGeoUtils
import us.lemesh.nodedb.data.MeshtasticPhyProfile
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.formatMetricAnnotatedString
import us.lemesh.nodedb.ui.theme.tnum
import java.util.Locale

internal fun buildLoraBenchSummaryText(config: LoraBenchConfig): String {
    val bwKhz = config.bandwidthHz / 1000.0
    val bwLabel = if (bwKhz % 1.0 == 0.0) "${bwKhz.toInt()}kHz" else String.format(Locale.US, "%.2fkHz", bwKhz)
    val txDbm = if (config.txPowerDbm % 1f == 0f) "${config.txPowerDbm.toInt()}dBm" else String.format(Locale.US, "%.1fdBm", config.txPowerDbm)
    return String.format(
        Locale.US,
        "SF%d • %s • CR 4/%d • %s • %.1fkm",
        config.spreadingFactor,
        bwLabel,
        config.codingRateDenom,
        txDbm,
        config.distanceKm
    )
}

@Composable
fun TechLoraBenchCard(
    config: LoraBenchConfig,
    packVoltage: Double,
    viewshedState: ViewshedUiState,
    bridgeState: BridgeUiState,
    onConfigChange: (LoraBenchConfig) -> Unit,
    onShowMessage: (String) -> Unit,
    measuredOverAirLink: MeasuredOverAirLink? = null,
    onClearMeasuredOverAirLink: () -> Unit = {},
    connectedRfProfile: ConnectedRadioRfProfile = ConnectedRadioRfProfile.DEFAULT
) {
    val palette = LocalTacticalPalette.current
    val result = remember(config, packVoltage) {
        LoraBenchEngine.evaluate(config, packVoltage = packVoltage)
    }
    val sfMatrixRows = remember(config, packVoltage) {
        LoraBenchEngine.evaluateSfSweep(config, packVoltage = packVoltage)
    }
    val marginColor = when (result.marginTier) {
        BenchMarginTier.STRONG -> HorizonColors.snrStrong
        BenchMarginTier.MARGINAL -> HorizonColors.snrMarginal
        BenchMarginTier.DEFICIT -> HorizonColors.snrWeak
    }

    TacticalStatusCard(
        statusBarColor = marginColor,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tech_lora_bench_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TechLoraBenchSummaryBody(
                config = config,
                result = result,
                viewshedState = viewshedState,
                bridgeState = bridgeState,
                onConfigChange = onConfigChange,
                onShowMessage = onShowMessage,
                measuredOverAirLink = measuredOverAirLink,
                onClearMeasuredOverAirLink = onClearMeasuredOverAirLink
            )

            HorizontalDivider(color = palette.cardBorder)

            TechLoraBenchParametersContent(
                config = config,
                result = result,
                packVoltage = packVoltage,
                onConfigChange = onConfigChange,
                connectedRfProfile = connectedRfProfile
            )

            HorizontalDivider(color = palette.cardBorder)

            TechLoraBenchSfMatrixBody(
                config = config,
                sfMatrixRows = sfMatrixRows,
                onConfigChange = onConfigChange
            )
        }
    }
}

@Composable
fun TechLoraBenchSummaryCard(
    config: LoraBenchConfig,
    result: LoraBenchResult,
    viewshedState: ViewshedUiState,
    bridgeState: BridgeUiState,
    onConfigChange: (LoraBenchConfig) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    measuredOverAirLink: MeasuredOverAirLink? = null,
    onClearMeasuredOverAirLink: () -> Unit = {}
) {
    val marginColor = when (result.marginTier) {
        BenchMarginTier.STRONG -> HorizonColors.snrStrong
        BenchMarginTier.MARGINAL -> HorizonColors.snrMarginal
        BenchMarginTier.DEFICIT -> HorizonColors.snrWeak
    }
    TacticalStatusCard(
        statusBarColor = marginColor,
        modifier = modifier
            .fillMaxWidth()
            .testTag("tech_lora_bench_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TechLoraBenchSummaryBody(
                config = config,
                result = result,
                viewshedState = viewshedState,
                bridgeState = bridgeState,
                onConfigChange = onConfigChange,
                onShowMessage = onShowMessage,
                measuredOverAirLink = measuredOverAirLink,
                onClearMeasuredOverAirLink = onClearMeasuredOverAirLink
            )
        }
    }
}

@Composable
private fun TechLoraBenchSummaryBody(
    config: LoraBenchConfig,
    result: LoraBenchResult,
    viewshedState: ViewshedUiState,
    bridgeState: BridgeUiState,
    onConfigChange: (LoraBenchConfig) -> Unit,
    onShowMessage: (String) -> Unit,
    measuredOverAirLink: MeasuredOverAirLink? = null,
    onClearMeasuredOverAirLink: () -> Unit = {}
) {
    val palette = LocalTacticalPalette.current
    val hasActiveMapLink = bridgeState.areBothEndpointsSet || viewshedState.areBothEndpointsSet
    val marginColor = when (result.marginTier) {
        BenchMarginTier.STRONG -> HorizonColors.snrStrong
        BenchMarginTier.MARGINAL -> HorizonColors.snrMarginal
        BenchMarginTier.DEFICIT -> HorizonColors.snrWeak
    }
            // Card Header + Pull Map Link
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
                        tint = HorizonColors.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.tech_lora_section_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = {
                        val pulled = pullActiveMapLinkIntoBench(
                            current = config,
                            viewshedState = viewshedState,
                            bridgeState = bridgeState
                        )
                        if (pulled != null) {
                            onConfigChange(pulled)
                            onShowMessage(
                                String.format(
                                    Locale.US,
                                    "Pulled map link: %.1f km @ %.3f MHz",
                                    pulled.distanceKm,
                                    pulled.frequencyMhz
                                )
                            )
                        } else {
                            onShowMessage("Place TX & RX on Map to pull link")
                        }
                    },
                    enabled = hasActiveMapLink,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(
                        1.dp,
                        if (hasActiveMapLink) HorizonColors.accent.copy(alpha = 0.75f)
                        else palette.cardBorder
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = HorizonColors.accent,
                        disabledContentColor = palette.textSecondary
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("tech_lora_pull_map_link_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SyncAlt,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.tech_lora_pull_map_link),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }

            if (measuredOverAirLink != null) {
                Surface(
                    color = HorizonColors.accent.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, HorizonColors.accent.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tech_lora_measured_link_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Measured Over-the-Air Link",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = HorizonColors.accent
                            )
                            Text(
                                text = formatMetricAnnotatedString(
                                    text = String.format(
                                        Locale.US,
                                        "%s -> %s • %.1f km @ %.3f MHz (%d hop%s)",
                                        measuredOverAirLink.fromLabel,
                                        measuredOverAirLink.toLabel,
                                        measuredOverAirLink.distanceKm,
                                        measuredOverAirLink.frequencyMhz,
                                        measuredOverAirLink.hopCount,
                                        if (measuredOverAirLink.hopCount == 1) "" else "s"
                                    ),
                                    unitColor = palette.textUnitSuffix
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            val obsText = measuredOverAirLink.observedSnrDb?.let {
                                String.format(Locale.US, "%+.1f dB", it)
                            } ?: "N/A"
                            val retText = measuredOverAirLink.returnSnrDb?.let {
                                String.format(Locale.US, " (Ret %+.1f dB)", it)
                            }.orEmpty()
                            Text(
                                text = formatMetricAnnotatedString(
                                    text = String.format(
                                        Locale.US,
                                        "Obs SNR %s%s vs FSPL Margin %+.1f dB",
                                        obsText,
                                        retText,
                                        result.benchLinkMarginDb
                                    ),
                                    unitColor = palette.textUnitSuffix
                                ),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                color = marginColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = onClearMeasuredOverAirLink,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("tech_lora_clear_measured_link_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Clear measured link banner",
                                tint = palette.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // 4-Metric Primary KPI Grid (tnum)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tech_lora_kpi_grid"),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LoraKpiTile(
                        label = "TIME ON AIR",
                        value = String.format(Locale.US, "%.1f ms", result.totalAirtimeMs),
                        detail = String.format(
                            Locale.US,
                            "Pre %.1f + Pay %.1f ms",
                            result.tPreambleMs,
                            result.tPayloadMs
                        ),
                        accentColor = HorizonColors.accent,
                        testTag = "tech_lora_kpi_toa",
                        modifier = Modifier.weight(1f)
                    )
                    LoraKpiTile(
                        label = "RX SENSITIVITY",
                        value = String.format(Locale.US, "%.1f dBm", result.rxSensitivityDbm),
                        detail = String.format(
                            Locale.US,
                            "SNR %.1f dB | NF %.1f dB",
                            result.requiredSnrDb,
                            config.noiseFigureDb
                        ),
                        accentColor = HorizonColors.snrMarginal,
                        testTag = "tech_lora_kpi_sensitivity",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LoraKpiTile(
                        label = "SYSTEM GAIN / MAPL",
                        value = String.format(Locale.US, "%.1f dB", result.maplDb),
                        detail = String.format(
                            Locale.US,
                            "%.0fdBm %+.1fdBi -%.1fdB",
                            config.txPowerDbm,
                            config.txAntennaGainDbi + config.rxAntennaGainDbi,
                            config.txCableLossDb + config.rxCableLossDb
                        ),
                        accentColor = HorizonColors.snrStrong,
                        testTag = "tech_lora_kpi_mapl",
                        modifier = Modifier.weight(1f)
                    )
                    LoraKpiTile(
                        label = "FSPL LINK MARGIN",
                        value = String.format(Locale.US, "%+.1f dB", result.benchLinkMarginDb),
                        detail = String.format(
                            Locale.US,
                            "FSPL %.1f dB @ %.1f km",
                            result.fsplDb,
                            config.distanceKm
                        ),
                        accentColor = marginColor,
                        testTag = "tech_lora_kpi_margin",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Secondary Operational Telemetry Strip (2x2 Rule-of-3 compliant grid)
            MetricWell(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tech_lora_ops_strip")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LoraOpsMetricCell(
                            label = "BITRATE",
                            value = String.format(Locale.US, "%.0f bps", result.effectiveBitrateBps),
                            accent = HorizonColors.accent,
                            modifier = Modifier.weight(1f),
                            testTag = "tech_lora_ops_bitrate"
                        )
                        LoraOpsMetricCell(
                            label = "MAX LOS",
                            value = String.format(Locale.US, "%.1f km", result.maxTheoreticalLosKm),
                            accent = HorizonColors.snrStrong,
                            modifier = Modifier.weight(1f),
                            testTag = "tech_lora_ops_los"
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LoraOpsMetricCell(
                            label = "ENERGY / TX",
                            value = String.format(
                                Locale.US,
                                "%.1fµAh • %.3fmWh",
                                result.txChargeMicroAh,
                                result.txEnergyMwh
                            ),
                            accent = HorizonColors.snrMarginal,
                            modifier = Modifier.weight(1f),
                            testTag = "tech_lora_ops_energy"
                        )
                        LoraOpsMetricCell(
                            label = "10% DUTY",
                            value = String.format(Locale.US, "%.1f pkt/m", result.maxPacketsPerMinAt10PctDuty),
                            accent = palette.textPrimary,
                            modifier = Modifier.weight(1f),
                            testTag = "tech_lora_ops_duty"
                        )
                    }
                }
            }
        }

@Composable
fun TechLoraBenchParametersContent(
    config: LoraBenchConfig,
    result: LoraBenchResult,
    packVoltage: Double,
    onConfigChange: (LoraBenchConfig) -> Unit,
    onSliderDragChange: (String, Boolean) -> Unit = { _, _ -> },
    connectedRfProfile: ConnectedRadioRfProfile = ConnectedRadioRfProfile.DEFAULT,
    showLiveRfPill: Boolean = true
) {
            val palette = LocalTacticalPalette.current
            if (showLiveRfPill) {
                LiveRadioRfTelemetryPill(
                    profile = connectedRfProfile,
                    compact = false,
                    testTag = "live_radio_rf_telemetry_pill"
                )
            }

            // 1. Coding Rate (CR)
            Text(
                text = "1. Coding Rate (CR)",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LoraCodingRate.entries.forEach { crOpt ->
                    val selected = config.codingRateDenom == crOpt.denom
                    LoraSegmentedChip(
                        label = crOpt.label,
                        selected = selected,
                        accentColor = HorizonColors.snrMarginal,
                        modifier = Modifier.weight(1f),
                        testTag = "tech_lora_cr_${crOpt.denom}",
                        onClick = {
                            onConfigChange(
                                config.copy(
                                    codingRateDenom = crOpt.denom,
                                    activePhyProfile = MeshtasticPhyProfile.CUSTOM
                                )
                            )
                        }
                    )
                }
            }

            // 2. Payload Size (Bytes)
            HybridNumericSliderRow(
                label = "2. Payload Size",
                value = config.payloadBytes.toFloat(),
                valueRange = 1f..255f,
                step = 1f,
                unitSuffix = "B",
                isDecimal = false,
                accentColor = HorizonColors.accent,
                sliderTestTag = "tech_lora_slider_payload",
                inputTestTag = "tech_lora_input_payload",
                tickValues = listOf(64f, 128f, 192f),
                onDragStateChange = { onSliderDragChange("lora_payload", it) },
                onValueChange = { onConfigChange(config.copy(payloadBytes = it.toInt())) }
            )

            // 3. Preamble Length (Symbols: 6..64 slider, up to 65535 editable box)
            HybridNumericSliderRow(
                label = "3. Preamble Length",
                value = config.preambleSymbols.toFloat(),
                valueRange = 6f..64f,
                inputRange = 6f..65_535f,
                step = 1f,
                unitSuffix = "sym",
                isDecimal = false,
                accentColor = HorizonColors.accent,
                sliderTestTag = "tech_lora_slider_preamble",
                inputTestTag = "tech_lora_input_preamble",
                tickValues = listOf(16f, 32f, 48f),
                onDragStateChange = { onSliderDragChange("lora_preamble", it) },
                onValueChange = { onConfigChange(config.copy(preambleSymbols = it.toInt())) }
            )

            // 4. Framing Toggles Row
            Text(
                text = "4. Packet Framing & LDRO (${if (result.lowDataRateOptEnabled) "DE=1 Active" else "DE=0 Off"})",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tech_lora_framing_row"),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LoraSegmentedChip(
                        label = if (config.crcEnabled) "CRC: On" else "CRC: Off",
                        selected = config.crcEnabled,
                        accentColor = HorizonColors.snrStrong,
                        modifier = Modifier.weight(1f),
                        testTag = "tech_lora_toggle_crc",
                        onClick = { onConfigChange(config.copy(crcEnabled = !config.crcEnabled)) }
                    )
                    LoraSegmentedChip(
                        label = if (config.implicitHeader) "Header: Implicit" else "Header: Explicit",
                        selected = !config.implicitHeader,
                        accentColor = HorizonColors.accent,
                        modifier = Modifier.weight(1f),
                        testTag = "tech_lora_toggle_header",
                        onClick = { onConfigChange(config.copy(implicitHeader = !config.implicitHeader)) }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LowDataRateMode.entries.forEach { mode ->
                        val selected = config.lowDataRateMode == mode
                        LoraSegmentedChip(
                            label = "LDRO: ${mode.label}",
                            selected = selected,
                            accentColor = HorizonColors.snrMarginal,
                            modifier = Modifier.weight(1f),
                            testTag = "tech_lora_ldro_${mode.name.lowercase(Locale.US)}",
                            onClick = { onConfigChange(config.copy(lowDataRateMode = mode)) }
                        )
                    }
                }
            }

            HorizontalDivider(color = palette.cardBorder)

            // 8. TX Power (dBm)
            HybridNumericSliderRow(
                label = "8. TX Power",
                value = config.txPowerDbm,
                valueRange = HardwarePowerDefaults.MIN_TX_POWER_DBM..HardwarePowerDefaults.MAX_TX_POWER_DBM,
                step = HardwarePowerDefaults.TX_POWER_STEP_DBM,
                unitSuffix = "dBm",
                isDecimal = false,
                accentColor = HorizonColors.snrStrong,
                sliderTestTag = "tech_lora_slider_tx_power",
                inputTestTag = "tech_lora_input_tx_power",
                tickValues = HardwarePowerDefaults.TX_POWER_NOTCHES_DBM,
                secondaryValueText = HardwarePowerDefaults.formatTxPowerWithWatts(config.txPowerDbm),
                onDragStateChange = { onSliderDragChange("lora_tx_power", it) },
                onValueChange = { onConfigChange(config.copy(txPowerDbm = it)) }
            )

            // 9. TX Antenna Gain (dBi)
            HybridNumericSliderRow(
                label = "9. TX Antenna Gain",
                value = config.txAntennaGainDbi,
                valueRange = -3.0f..15.0f,
                step = 0.1f,
                unitSuffix = "dBi",
                isDecimal = true,
                accentColor = HorizonColors.snrStrong,
                sliderTestTag = "tech_lora_slider_tx_gain",
                inputTestTag = "tech_lora_input_tx_gain",
                tickValues = listOf(0f) + HardwarePowerDefaults.ANTENNA_GAIN_NOTCHES_DBI,
                onDragStateChange = { onSliderDragChange("lora_tx_gain", it) },
                onValueChange = { onConfigChange(config.copy(txAntennaGainDbi = it)) }
            )

            // 10. TX Cable / Connector Loss (dB)
            HybridNumericSliderRow(
                label = "10. TX Cable / Connector Loss",
                value = config.txCableLossDb,
                valueRange = 0.0f..6.0f,
                step = 0.1f,
                unitSuffix = "dB",
                isDecimal = true,
                accentColor = HorizonColors.snrMarginal,
                sliderTestTag = "tech_lora_slider_tx_loss",
                inputTestTag = "tech_lora_input_tx_loss",
                tickValues = HardwarePowerDefaults.CABLE_LOSS_NOTCHES_DB,
                onDragStateChange = { onSliderDragChange("lora_tx_loss", it) },
                onValueChange = { onConfigChange(config.copy(txCableLossDb = it)) }
            )

            // 11. RX Antenna Gain (dBi)
            HybridNumericSliderRow(
                label = "11. RX Antenna Gain",
                value = config.rxAntennaGainDbi,
                valueRange = -3.0f..15.0f,
                step = 0.1f,
                unitSuffix = "dBi",
                isDecimal = true,
                accentColor = HorizonColors.snrStrong,
                sliderTestTag = "tech_lora_slider_rx_gain",
                inputTestTag = "tech_lora_input_rx_gain",
                tickValues = listOf(0f) + HardwarePowerDefaults.ANTENNA_GAIN_NOTCHES_DBI,
                onDragStateChange = { onSliderDragChange("lora_rx_gain", it) },
                onValueChange = { onConfigChange(config.copy(rxAntennaGainDbi = it)) }
            )

            // 12. RX Cable / Connector Loss (dB)
            HybridNumericSliderRow(
                label = "12. RX Cable / Connector Loss",
                value = config.rxCableLossDb,
                valueRange = 0.0f..6.0f,
                step = 0.1f,
                unitSuffix = "dB",
                isDecimal = true,
                accentColor = HorizonColors.snrMarginal,
                sliderTestTag = "tech_lora_slider_rx_loss",
                inputTestTag = "tech_lora_input_rx_loss",
                tickValues = HardwarePowerDefaults.CABLE_LOSS_NOTCHES_DB,
                onDragStateChange = { onSliderDragChange("lora_rx_loss", it) },
                onValueChange = { onConfigChange(config.copy(rxCableLossDb = it)) }
            )

            // 13. Receiver Noise Figure (dB)
            HybridNumericSliderRow(
                label = "13. Receiver Noise Figure",
                value = config.noiseFigureDb,
                valueRange = 2.0f..12.0f,
                step = 0.5f,
                unitSuffix = "dB",
                isDecimal = true,
                accentColor = HorizonColors.accent,
                sliderTestTag = "tech_lora_slider_nf",
                inputTestTag = "tech_lora_input_nf",
                tickValues = listOf(4f, 6f, 8f, 10f),
                onDragStateChange = { onSliderDragChange("lora_nf", it) },
                onValueChange = { onConfigChange(config.copy(noiseFigureDb = it)) }
            )

            // 14. Test Link Distance (km)
            HybridNumericSliderRow(
                label = "14. Test Link Distance",
                value = config.distanceKm,
                valueRange = 0.1f..150.0f,
                step = 0.1f,
                unitSuffix = "km",
                isDecimal = true,
                accentColor = HorizonColors.accent,
                sliderTestTag = "tech_lora_slider_distance",
                inputTestTag = "tech_lora_input_distance",
                tickValues = listOf(10f, 25f, 50f, 100f),
                onDragStateChange = { onSliderDragChange("lora_distance", it) },
                onValueChange = { onConfigChange(config.copy(distanceKm = it)) }
            )

            // 15. TX Burst Current (mA)
            HybridNumericSliderRow(
                label = "15. TX Burst Current (@ ${String.format(Locale.US, "%.1fV", packVoltage)})",
                value = config.txCurrentMa,
                valueRange = 20f..1200f,
                step = 5f,
                unitSuffix = "mA",
                isDecimal = false,
                accentColor = HorizonColors.snrMarginal,
                sliderTestTag = "tech_lora_slider_tx_current",
                inputTestTag = "tech_lora_input_tx_current",
                tickValues = listOf(140f, 350f, 600f, 900f),
                onDragStateChange = { onSliderDragChange("lora_tx_current", it) },
                onValueChange = { onConfigChange(config.copy(txCurrentMa = it)) }
            )
}

@Composable
fun TechLoraBenchSfMatrixCard(
    config: LoraBenchConfig,
    sfMatrixRows: List<LoraBenchResult>,
    onConfigChange: (LoraBenchConfig) -> Unit = {},
    modifier: Modifier = Modifier
) {
    TacticalStatusCard(
        statusBarColor = HorizonColors.accent,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TechLoraBenchSfMatrixBody(
                config = config,
                sfMatrixRows = sfMatrixRows,
                onConfigChange = onConfigChange
            )
        }
    }
}

@Composable
private fun TechLoraBenchSfMatrixBody(
    config: LoraBenchConfig,
    sfMatrixRows: List<LoraBenchResult>,
    @Suppress("UNUSED_PARAMETER")
    onConfigChange: (LoraBenchConfig) -> Unit = {}
) {
            val palette = LocalTacticalPalette.current
            // Read-only SF7-SF12 Comparison Matrix
            Text(
                text = "SF7–SF12 Trade-Off Matrix (Read-only comparison)",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tech_lora_sf_matrix"),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "SF",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textSecondary,
                        modifier = Modifier.weight(0.7f)
                    )
                    Text(
                        text = "ToA ms",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textSecondary,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1.1f)
                    )
                    Text(
                        text = "Sens dBm",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textSecondary,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1.15f)
                    )
                    Text(
                        text = "Margin dB",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textSecondary,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1.15f)
                    )
                    Text(
                        text = "TX µAh",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textSecondary,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f)
                    )
                }

                sfMatrixRows.forEach { row ->
                    val isSelected = row.spreadingFactor == config.spreadingFactor
                    val rowMarginColor = when (row.marginTier) {
                        BenchMarginTier.STRONG -> HorizonColors.snrStrong
                        BenchMarginTier.MARGINAL -> HorizonColors.snrMarginal
                        BenchMarginTier.DEFICIT -> HorizonColors.snrWeak
                    }
                    Surface(
                        color = if (isSelected) HorizonColors.snrStrong.copy(alpha = 0.14f) else palette.level2MetricWell,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) HorizonColors.snrStrong else palette.wellBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .testTag("tech_lora_matrix_row_sf${row.spreadingFactor}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "SF${row.spreadingFactor}",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) HorizonColors.snrStrong else palette.textPrimary,
                                modifier = Modifier.weight(0.7f)
                            )
                            Text(
                                text = String.format(Locale.US, "%.1f", row.totalAirtimeMs),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                style = MaterialTheme.typography.labelSmall.tnum(),
                                color = palette.textPrimary,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(1.1f)
                            )
                            Text(
                                text = String.format(Locale.US, "%.1f", row.rxSensitivityDbm),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                style = MaterialTheme.typography.labelSmall.tnum(),
                                color = palette.textPrimary,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(1.15f)
                            )
                            Text(
                                text = String.format(Locale.US, "%+.1f", row.benchLinkMarginDb),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.labelSmall.tnum(),
                                color = rowMarginColor,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(1.15f)
                            )
                            Text(
                                text = String.format(Locale.US, "%.1f", row.txChargeMicroAh),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                style = MaterialTheme.typography.labelSmall.tnum(),
                                color = palette.textSecondary,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
}

internal fun pullActiveMapLinkIntoBench(
    current: LoraBenchConfig,
    viewshedState: ViewshedUiState,
    bridgeState: BridgeUiState
): LoraBenchConfig? {
    if (bridgeState.areBothEndpointsSet) {
        val distKm = MeshGeoUtils.haversineKm(
            bridgeState.txLat!!,
            bridgeState.txLon!!,
            bridgeState.rxLat!!,
            bridgeState.rxLon!!
        ).toFloat()
        val freqMhz = bridgeState.frequencyText.toFloatOrNull() ?: current.frequencyMhz
        val txLoss = bridgeState.txNode?.cableLossDb?.toFloat() ?: current.txCableLossDb
        val rxLoss = bridgeState.rxNode?.cableLossDb?.toFloat() ?: current.rxCableLossDb
        return current.copy(
            distanceKm = distKm,
            frequencyMhz = freqMhz,
            txPowerDbm = bridgeState.txPowerDbm,
            txAntennaGainDbi = bridgeState.txAntennaGainDbi,
            rxAntennaGainDbi = bridgeState.rxAntennaGainDbi,
            txCableLossDb = txLoss,
            rxCableLossDb = rxLoss
        ).normalized()
    }
    if (viewshedState.areBothEndpointsSet) {
        val distKm = (viewshedState.directDistanceKm ?: return null).toFloat()
        val freqMhz = viewshedState.frequencyText.toFloatOrNull() ?: current.frequencyMhz
        val txLoss = viewshedState.sourceNode?.cableLossDb?.toFloat() ?: current.txCableLossDb
        val rxLoss = viewshedState.rxNode?.cableLossDb?.toFloat() ?: current.rxCableLossDb
        return current.copy(
            distanceKm = distKm,
            frequencyMhz = freqMhz,
            txPowerDbm = viewshedState.txPowerDbm,
            txAntennaGainDbi = viewshedState.antennaGainDbi,
            rxAntennaGainDbi = viewshedState.rxAntennaGainDbi,
            txCableLossDb = txLoss,
            rxCableLossDb = rxLoss
        ).normalized()
    }
    return null
}

@Composable
private fun LoraSegmentedChip(
    label: String,
    selected: Boolean,
    accentColor: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    Surface(
        color = if (selected) accentColor.copy(alpha = 0.16f) else palette.level2MetricWell,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, if (selected) accentColor else palette.wellBorder),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = label,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = if (selected) accentColor else palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LoraKpiTile(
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

@Composable
private fun LoraOpsMetricCell(
    label: String,
    value: String,
    accent: Color,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    Column(
        modifier = modifier.testTag(testTag),
        horizontalAlignment = Alignment.Start,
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
            fontSize = 12.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.labelSmall.tnum(),
            color = accent
        )
    }
}
