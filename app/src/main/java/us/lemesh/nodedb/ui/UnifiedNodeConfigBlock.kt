package us.lemesh.nodedb.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.SolarPower
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.AutonomyTier
import us.lemesh.nodedb.data.BatteryChemistry
import us.lemesh.nodedb.data.BoardPowerPreset
import us.lemesh.nodedb.data.ConnectedRadioRfProfile
import us.lemesh.nodedb.data.HardwarePowerDefaults
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.NodeTemplateEntity
import us.lemesh.nodedb.data.SolarAutonomyEngine
import us.lemesh.nodedb.data.SolarHardwareConfig
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.formatMetricAnnotatedString
import us.lemesh.nodedb.ui.theme.tnum
import java.util.Locale
import kotlin.math.roundToInt

private val UNIFIED_BOARD_PRESETS = listOf(
    BoardPowerPreset.RAK4631,
    BoardPowerPreset.RAK_1W,
    BoardPowerPreset.HELTEC_T096,
    BoardPowerPreset.HELTEC_V3,
    BoardPowerPreset.HELTEC_V4
)

data class UnifiedNodeConfigValues(
    val hwModel: String = BoardPowerPreset.RAK4631.hwModelId,
    val mastHeightFeet: Double = 30.0,
    val txPowerDbm: Double = 22.0,
    val antennaGainDbi: Double = 3.0,
    val cableLossDb: Double = 0.5,
    val hasScreen: Boolean = false,
    val hasGps: Boolean = false,
    val avgCurrentDrawMa: Float = BoardPowerPreset.RAK4631.baseAvgDrawMa,
    val batteryCapacityMah: Int = BoardPowerPreset.RAK4631.defaultBatteryMah,
    val solarPanelWatts: Float = BoardPowerPreset.RAK4631.defaultSolarWatts,
    val batteryChemistry: String = BoardPowerPreset.RAK4631.defaultChemistry.id,
    val batteryNominalVoltage: Float = BoardPowerPreset.RAK4631.defaultNominalVoltage,
    val panelTiltDegrees: Int = SolarHardwareConfig.DEFAULT_SANDBOX.panelTiltDegrees
) {
    fun normalized(): UnifiedNodeConfigValues = copy(
        mastHeightFeet = mastHeightFeet.coerceIn(
            HardwarePowerDefaults.MIN_MAST_HEIGHT_FT.toDouble(),
            HardwarePowerDefaults.MAX_MAST_HEIGHT_FT.toDouble()
        ),
        txPowerDbm = txPowerDbm.coerceIn(
            HardwarePowerDefaults.MIN_TX_POWER_DBM.toDouble(),
            HardwarePowerDefaults.MAX_TX_POWER_DBM.toDouble()
        ),
        antennaGainDbi = antennaGainDbi.coerceIn(
            HardwarePowerDefaults.MIN_ANTENNA_GAIN_DBI.toDouble(),
            HardwarePowerDefaults.MAX_ANTENNA_GAIN_DBI.toDouble()
        ),
        cableLossDb = cableLossDb.coerceIn(
            HardwarePowerDefaults.MIN_CABLE_LOSS_DB.toDouble(),
            HardwarePowerDefaults.MAX_CABLE_LOSS_DB.toDouble()
        ),
        avgCurrentDrawMa = avgCurrentDrawMa.coerceIn(1.0f, 250.0f),
        batteryCapacityMah = batteryCapacityMah.coerceIn(500, 50_000),
        solarPanelWatts = solarPanelWatts.coerceIn(0.0f, 100.0f),
        batteryChemistry = BatteryChemistry.fromId(batteryChemistry).id,
        batteryNominalVoltage = batteryNominalVoltage.coerceIn(3.0f, 24.0f),
        panelTiltDegrees = panelTiltDegrees.coerceIn(0, 90)
    )

    companion object {
        fun fromMeshNode(node: MeshNode): UnifiedNodeConfigValues {
            val matchedPreset = BoardPowerPreset.fromHwModel(node.hwModel)
            return UnifiedNodeConfigValues(
                hwModel = node.hwModel?.trim()?.takeIf { it.isNotEmpty() }
                    ?: matchedPreset?.hwModelId
                    ?: BoardPowerPreset.RAK4631.hwModelId,
                mastHeightFeet = (node.antennaHeightFeet ?: 30.0).coerceIn(
                    HardwarePowerDefaults.MIN_MAST_HEIGHT_FT.toDouble(),
                    HardwarePowerDefaults.MAX_MAST_HEIGHT_FT.toDouble()
                ),
                txPowerDbm = (node.txPowerDbm ?: matchedPreset?.txPowerDbm?.toDouble() ?: 22.0).coerceIn(
                    HardwarePowerDefaults.MIN_TX_POWER_DBM.toDouble(),
                    HardwarePowerDefaults.MAX_TX_POWER_DBM.toDouble()
                ),
                antennaGainDbi = (node.antennaGainDbi ?: 3.0).coerceIn(
                    HardwarePowerDefaults.MIN_ANTENNA_GAIN_DBI.toDouble(),
                    HardwarePowerDefaults.MAX_ANTENNA_GAIN_DBI.toDouble()
                ),
                cableLossDb = (node.cableLossDb ?: 0.5).coerceIn(
                    HardwarePowerDefaults.MIN_CABLE_LOSS_DB.toDouble(),
                    HardwarePowerDefaults.MAX_CABLE_LOSS_DB.toDouble()
                ),
                hasScreen = false,
                hasGps = false,
                avgCurrentDrawMa = node.avgCurrentDrawMa.coerceIn(1.0f, 250.0f),
                batteryCapacityMah = node.batteryCapacityMah.coerceIn(500, 50_000),
                solarPanelWatts = node.solarPanelWatts.coerceIn(0.0f, 100.0f),
                batteryChemistry = node.batteryChemistry,
                batteryNominalVoltage = node.batteryNominalVoltage.coerceIn(3.0f, 24.0f),
                panelTiltDegrees = node.panelTiltDegrees.coerceIn(0, 90)
            )
        }
    }
}

@Composable
internal fun UnifiedNodeConfigBlock(
    values: UnifiedNodeConfigValues,
    templates: List<NodeTemplateEntity>,
    enabled: Boolean = true,
    mode: UnifiedConfigBlockMode = UnifiedConfigBlockMode.INSPECTOR,
    connectedRfProfile: ConnectedRadioRfProfile = ConnectedRadioRfProfile.DEFAULT,
    isLocked: Boolean = !enabled,
    onToggleLock: ((Boolean) -> Unit)? = null,
    groundElevationMeters: Double? = null,
    gpsAltitudeMeters: Int? = null,
    latitudeDeg: Double? = null,
    mastHeightSliderTag: String = "unified_mast_height_slider",
    mastHeightInputTag: String = "editor_antenna_height_ft_input",
    txPowerSliderTag: String = "unified_tx_power_slider",
    txPowerInputTag: String = "editor_tx_power_dbm_input",
    antennaGainSliderTag: String = "unified_antenna_gain_slider",
    antennaGainInputTag: String = "editor_antenna_gain_dbi_input",
    cableLossSliderTag: String = "unified_cable_loss_slider",
    cableLossInputTag: String = "editor_cable_loss_db_input",
    onValuesChange: (UnifiedNodeConfigValues) -> Unit,
    onSaveTemplate: (NodeTemplateEntity) -> Unit,
    onDeleteTemplate: (Long) -> Unit,
    onSliderDragChange: (String, Boolean) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    val normalized = remember(values) { values.normalized() }
    val matchedPreset = remember(normalized.hwModel) {
        BoardPowerPreset.fromHwModel(normalized.hwModel)
    }

    var showSaveDialog by remember { mutableStateOf(false) }
    var templateNameDraft by remember { mutableStateOf("") }
    val presetStripState = rememberLazyListState()
    var lastTemplateCount by remember { mutableIntStateOf(templates.size) }
    LaunchedEffect(templates.size) {
        if (templates.size > lastTemplateCount) {
            presetStripState.scrollToItem(0)
        }
        lastTemplateCount = templates.size
    }
    var powerSolarExpanded by rememberSaveable(mode) {
        mutableStateOf(mode == UnifiedConfigBlockMode.FULL_BENCH)
    }

    val baseGroundMeters = groundElevationMeters ?: gpsAltitudeMeters?.toDouble()
    val mastMeters = normalized.mastHeightFeet * 0.3048
    val tipMeters = baseGroundMeters?.plus(mastMeters)
    val tipReadoutText = remember(groundElevationMeters, gpsAltitudeMeters, normalized.mastHeightFeet) {
        if (tipMeters != null) {
            val tipFt = (tipMeters * 3.28084).roundToInt()
            val srcSuffix = if (groundElevationMeters != null) "" else " (GPS)"
            "Tip: ${tipMeters.roundToInt()} m ASL ($tipFt ft)$srcSuffix"
        } else {
            "Tip: +${String.format(Locale.US, "%.1f", mastMeters)} m AGL"
        }
    }

    val eirpDbm = remember(normalized.txPowerDbm, normalized.antennaGainDbi, normalized.cableLossDb) {
        normalized.txPowerDbm + normalized.antennaGainDbi - normalized.cableLossDb
    }
    val rfOutputCompact = remember(normalized.txPowerDbm) {
        HardwarePowerDefaults.formatWattsCompact(normalized.txPowerDbm)
    }
    val autonomyEval = remember(
        normalized.batteryChemistry,
        normalized.batteryNominalVoltage,
        normalized.batteryCapacityMah,
        normalized.avgCurrentDrawMa,
        normalized.solarPanelWatts,
        normalized.panelTiltDegrees,
        latitudeDeg
    ) {
        SolarAutonomyEngine.evaluate(
            rawConfig = SolarHardwareConfig(
                batteryChemistry = normalized.batteryChemistry,
                batteryNominalVoltage = normalized.batteryNominalVoltage,
                batteryCapacityMah = normalized.batteryCapacityMah,
                avgCurrentDrawMa = normalized.avgCurrentDrawMa,
                solarPanelWatts = normalized.solarPanelWatts,
                panelTiltDegrees = normalized.panelTiltDegrees
            ),
            latitudeDeg = latitudeDeg ?: SolarAutonomyEngine.DEFAULT_SANDBOX_LATITUDE
        )
    }
    val autonomyColor = when (autonomyEval.tier) {
        AutonomyTier.WINTER_PROOF -> HorizonColors.snrStrong
        AutonomyTier.MARGINAL -> HorizonColors.snrMarginal
        AutonomyTier.DEFICIT -> HorizonColors.snrWeak
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Band 1: Header, Active Hardware Badge, Site Lock toggle, Save Preset, and Live Radio RF Telemetry Pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.unified_config_presets_label),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textSecondary
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = matchedPreset?.label ?: normalized.hwModel,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = HorizonColors.accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (normalized.hasScreen) {
                        Text(
                            text = "OLED",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = HorizonColors.snrMarginal
                        )
                    }
                    if (normalized.hasGps) {
                        Text(
                            text = "GPS",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = HorizonColors.snrMarginal
                        )
                    }
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onToggleLock != null) {
                    Surface(
                        color = if (isLocked) HorizonColors.snrMarginal.copy(alpha = 0.16f) else palette.level1CardSurface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(
                            1.dp,
                            if (isLocked) HorizonColors.snrMarginal else palette.cardBorder
                        )
                    ) {
                        IconButton(
                            onClick = { onToggleLock(!isLocked) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("unified_config_lock_button")
                        ) {
                            Icon(
                                imageVector = if (isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                contentDescription = stringResource(R.string.unified_config_lock_cd),
                                tint = if (isLocked) HorizonColors.snrMarginal else palette.textSecondary
                            )
                        }
                    }
                }
                Surface(
                    color = palette.level1CardSurface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, HorizonColors.accent.copy(alpha = 0.55f))
                ) {
                    IconButton(
                        onClick = {
                            templateNameDraft = matchedPreset?.label ?: normalized.hwModel.ifBlank { "Custom Site" }
                            showSaveDialog = true
                        },
                        enabled = enabled,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("save_node_template_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BookmarkAdd,
                            contentDescription = stringResource(R.string.unified_config_save_template_cd),
                            tint = if (enabled) HorizonColors.accent else palette.textMuted
                        )
                    }
                }
            }
        }

        LiveRadioRfTelemetryPill(
            profile = connectedRfProfile,
            compact = false
        )

        // Band 2: Saved Templates + Board Presets + Peripherals
        LazyRow(
            state = presetStripState,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("unified_preset_strip"),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(end = 4.dp)
        ) {
            items(templates, key = { "tpl_${it.id}" }) { template ->
                val isTemplateSelected = normalized.hwModel.equals(template.hwModel, ignoreCase = true) &&
                    kotlin.math.abs(normalized.mastHeightFeet - template.mastHeightFeet) < 0.25 &&
                    kotlin.math.abs(normalized.txPowerDbm - template.txPowerDbm) < 0.25 &&
                    kotlin.math.abs(normalized.antennaGainDbi - template.antennaGainDbi) < 0.2 &&
                    kotlin.math.abs(normalized.cableLossDb - template.cableLossDb) < 0.2 &&
                    normalized.hasScreen == template.hasScreen &&
                    normalized.hasGps == template.hasGps
                Surface(
                    color = if (isTemplateSelected) HorizonColors.accent.copy(alpha = 0.20f) else palette.level1CardSurface,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isTemplateSelected) HorizonColors.accent else HorizonColors.accent.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .testTag("template_chip_${template.id}")
                                .heightIn(min = 48.dp)
                                .clickable(enabled = enabled) {
                                    val tplPreset = BoardPowerPreset.fromHwModel(template.hwModel)
                                    onValuesChange(
                                        normalized.copy(
                                            hwModel = template.hwModel,
                                            mastHeightFeet = template.mastHeightFeet,
                                            txPowerDbm = template.txPowerDbm,
                                            antennaGainDbi = template.antennaGainDbi,
                                            cableLossDb = template.cableLossDb,
                                            hasScreen = template.hasScreen,
                                            hasGps = template.hasGps,
                                            avgCurrentDrawMa = template.avgCurrentDrawMa,
                                            batteryCapacityMah = template.batteryCapacityMah,
                                            solarPanelWatts = template.solarPanelWatts,
                                            batteryChemistry = tplPreset?.defaultChemistry?.id ?: normalized.batteryChemistry,
                                            batteryNominalVoltage = tplPreset?.defaultNominalVoltage ?: normalized.batteryNominalVoltage
                                        ).normalized()
                                    )
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = template.name,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = if (isTemplateSelected) FontWeight.Bold else FontWeight.Medium,
                                color = HorizonColors.accent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (enabled) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                    .clickable { onDeleteTemplate(template.id) }
                                    .testTag("delete_template_${template.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Delete ${template.name}",
                                    tint = palette.textMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            items(UNIFIED_BOARD_PRESETS, key = { "board_${it.id}" }) { preset ->
                val isSelected = matchedPreset == preset
                FilterChip(
                    selected = isSelected,
                    enabled = enabled,
                    onClick = {
                        onValuesChange(
                            normalized.copy(
                                hwModel = preset.hwModelId,
                                txPowerDbm = preset.txPowerDbm.toDouble(),
                                avgCurrentDrawMa = preset.computeAvgDrawMa(
                                    hasScreen = normalized.hasScreen,
                                    hasGps = normalized.hasGps
                                ),
                                batteryCapacityMah = preset.defaultBatteryMah,
                                solarPanelWatts = preset.defaultSolarWatts,
                                batteryChemistry = preset.defaultChemistry.id,
                                batteryNominalVoltage = preset.defaultNominalVoltage
                            ).normalized()
                        )
                    },
                    label = {
                        Text(
                            text = preset.label,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = palette.level1CardSurface,
                        labelColor = palette.textSecondary,
                        selectedContainerColor = HorizonColors.snrStrong.copy(alpha = 0.22f),
                        selectedLabelColor = HorizonColors.snrStrong
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("board_preset_${preset.id.lowercase(Locale.US)}")
                )
            }

            item(key = "peripheral_screen") {
                FilterChip(
                    selected = normalized.hasScreen,
                    enabled = enabled,
                    onClick = {
                        val nextHasScreen = !normalized.hasScreen
                        val nextDraw = if (matchedPreset != null) {
                            matchedPreset.computeAvgDrawMa(
                                hasScreen = nextHasScreen,
                                hasGps = normalized.hasGps
                            )
                        } else {
                            val delta = if (nextHasScreen) HardwarePowerDefaults.SCREEN_OLED_DRAW_MA
                            else -HardwarePowerDefaults.SCREEN_OLED_DRAW_MA
                            (normalized.avgCurrentDrawMa + delta).coerceIn(1f, 250f)
                        }
                        onValuesChange(
                            normalized.copy(
                                hasScreen = nextHasScreen,
                                avgCurrentDrawMa = nextDraw
                            )
                        )
                    },
                    leadingIcon = if (normalized.hasScreen) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    } else null,
                    label = {
                        Text(
                            text = stringResource(R.string.unified_config_peripheral_screen),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = palette.level1CardSurface,
                        labelColor = palette.textSecondary,
                        selectedContainerColor = HorizonColors.snrMarginal.copy(alpha = 0.22f),
                        selectedLabelColor = HorizonColors.snrMarginal
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("toggle_peripheral_screen")
                )
            }

            item(key = "peripheral_gps") {
                FilterChip(
                    selected = normalized.hasGps,
                    enabled = enabled,
                    onClick = {
                        val nextHasGps = !normalized.hasGps
                        val nextDraw = if (matchedPreset != null) {
                            matchedPreset.computeAvgDrawMa(
                                hasScreen = normalized.hasScreen,
                                hasGps = nextHasGps
                            )
                        } else {
                            val delta = if (nextHasGps) HardwarePowerDefaults.GPS_ACTIVE_DRAW_MA
                            else -HardwarePowerDefaults.GPS_ACTIVE_DRAW_MA
                            (normalized.avgCurrentDrawMa + delta).coerceIn(1f, 250f)
                        }
                        onValuesChange(
                            normalized.copy(
                                hasGps = nextHasGps,
                                avgCurrentDrawMa = nextDraw
                            )
                        )
                    },
                    leadingIcon = if (normalized.hasGps) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    } else null,
                    label = {
                        Text(
                            text = stringResource(R.string.unified_config_peripheral_gps),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = palette.level1CardSurface,
                        labelColor = palette.textSecondary,
                        selectedContainerColor = HorizonColors.snrMarginal.copy(alpha = 0.22f),
                        selectedLabelColor = HorizonColors.snrMarginal
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("toggle_peripheral_gps")
                )
            }
        }

        // Band 3: RF & Mast Sliders (Mast Height AGL + Tip ASL, TX Power + Wattage, 2-col Gain & Loss)
        MetricWell(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HybridNumericSliderRow(
                    label = stringResource(R.string.unified_config_mast_agl_label),
                    value = normalized.mastHeightFeet.toFloat(),
                    valueRange = HardwarePowerDefaults.MIN_MAST_HEIGHT_FT..HardwarePowerDefaults.MAX_MAST_HEIGHT_FT,
                    step = HardwarePowerDefaults.MAST_HEIGHT_STEP_FT,
                    unitSuffix = "ft",
                    isDecimal = false,
                    accentColor = HorizonColors.accent,
                    sliderTestTag = mastHeightSliderTag,
                    inputTestTag = mastHeightInputTag,
                    enabled = enabled,
                    tickValues = HardwarePowerDefaults.MAST_HEIGHT_NOTCHES_FT,
                    secondaryValueText = tipReadoutText,
                    onDragStateChange = { onSliderDragChange(mastHeightSliderTag, it) },
                    onValueChange = { nextFt ->
                        onValuesChange(normalized.copy(mastHeightFeet = nextFt.toDouble()))
                    }
                )

                HybridNumericSliderRow(
                    label = stringResource(R.string.unified_config_tx_power_label),
                    value = normalized.txPowerDbm.toFloat(),
                    valueRange = HardwarePowerDefaults.MIN_TX_POWER_DBM..HardwarePowerDefaults.MAX_TX_POWER_DBM,
                    step = HardwarePowerDefaults.TX_POWER_STEP_DBM,
                    unitSuffix = "dBm",
                    isDecimal = false,
                    accentColor = HorizonColors.snrMarginal,
                    sliderTestTag = txPowerSliderTag,
                    inputTestTag = txPowerInputTag,
                    enabled = enabled,
                    tickValues = HardwarePowerDefaults.TX_POWER_NOTCHES_DBM,
                    secondaryValueText = rfOutputCompact,
                    onDragStateChange = { onSliderDragChange(txPowerSliderTag, it) },
                    onValueChange = { nextDbm ->
                        onValuesChange(normalized.copy(txPowerDbm = nextDbm.toDouble()))
                    }
                )

                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val useTwoColumns = maxWidth >= 280.dp
                    if (useTwoColumns) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                HybridNumericSliderRow(
                                    label = stringResource(R.string.unified_config_antenna_gain_label),
                                    value = normalized.antennaGainDbi.toFloat(),
                                    valueRange = HardwarePowerDefaults.MIN_ANTENNA_GAIN_DBI..HardwarePowerDefaults.MAX_ANTENNA_GAIN_DBI,
                                    step = HardwarePowerDefaults.ANTENNA_GAIN_STEP_DBI,
                                    unitSuffix = "dBi",
                                    isDecimal = true,
                                    decimalPlaces = 1,
                                    accentColor = HorizonColors.snrStrong,
                                    sliderTestTag = antennaGainSliderTag,
                                    inputTestTag = antennaGainInputTag,
                                    enabled = enabled,
                                    tickValues = HardwarePowerDefaults.ANTENNA_GAIN_NOTCHES_DBI,
                                    inputWidth = 82.dp,
                                    onDragStateChange = { onSliderDragChange(antennaGainSliderTag, it) },
                                    onValueChange = { nextGain ->
                                        onValuesChange(normalized.copy(antennaGainDbi = nextGain.toDouble()))
                                    }
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                HybridNumericSliderRow(
                                    label = stringResource(R.string.unified_config_cable_loss_label),
                                    value = normalized.cableLossDb.toFloat(),
                                    valueRange = HardwarePowerDefaults.MIN_CABLE_LOSS_DB..HardwarePowerDefaults.MAX_CABLE_LOSS_DB,
                                    step = HardwarePowerDefaults.CABLE_LOSS_STEP_DB,
                                    unitSuffix = "dB",
                                    isDecimal = true,
                                    decimalPlaces = 1,
                                    accentColor = HorizonColors.snrWeak,
                                    sliderTestTag = cableLossSliderTag,
                                    inputTestTag = cableLossInputTag,
                                    enabled = enabled,
                                    tickValues = HardwarePowerDefaults.CABLE_LOSS_NOTCHES_DB,
                                    inputWidth = 82.dp,
                                    onDragStateChange = { onSliderDragChange(cableLossSliderTag, it) },
                                    onValueChange = { nextLoss ->
                                        onValuesChange(normalized.copy(cableLossDb = nextLoss.toDouble()))
                                    }
                                )
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            HybridNumericSliderRow(
                                label = stringResource(R.string.unified_config_antenna_gain_label),
                                value = normalized.antennaGainDbi.toFloat(),
                                valueRange = HardwarePowerDefaults.MIN_ANTENNA_GAIN_DBI..HardwarePowerDefaults.MAX_ANTENNA_GAIN_DBI,
                                step = HardwarePowerDefaults.ANTENNA_GAIN_STEP_DBI,
                                unitSuffix = "dBi",
                                isDecimal = true,
                                decimalPlaces = 1,
                                accentColor = HorizonColors.snrStrong,
                                sliderTestTag = antennaGainSliderTag,
                                inputTestTag = antennaGainInputTag,
                                enabled = enabled,
                                tickValues = HardwarePowerDefaults.ANTENNA_GAIN_NOTCHES_DBI,
                                onDragStateChange = { onSliderDragChange(antennaGainSliderTag, it) },
                                onValueChange = { nextGain ->
                                    onValuesChange(normalized.copy(antennaGainDbi = nextGain.toDouble()))
                                }
                            )
                            HybridNumericSliderRow(
                                label = stringResource(R.string.unified_config_cable_loss_label),
                                value = normalized.cableLossDb.toFloat(),
                                valueRange = HardwarePowerDefaults.MIN_CABLE_LOSS_DB..HardwarePowerDefaults.MAX_CABLE_LOSS_DB,
                                step = HardwarePowerDefaults.CABLE_LOSS_STEP_DB,
                                unitSuffix = "dB",
                                isDecimal = true,
                                decimalPlaces = 1,
                                accentColor = HorizonColors.snrWeak,
                                sliderTestTag = cableLossSliderTag,
                                inputTestTag = cableLossInputTag,
                                enabled = enabled,
                                tickValues = HardwarePowerDefaults.CABLE_LOSS_NOTCHES_DB,
                                onDragStateChange = { onSliderDragChange(cableLossSliderTag, it) },
                                onValueChange = { nextLoss ->
                                    onValuesChange(normalized.copy(cableLossDb = nextLoss.toDouble()))
                                }
                            )
                        }
                    }
                }
            }
        }

        // Band 4: Collapsible Power & Solar Hardware Drawer
        MetricWell(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { powerSolarExpanded = !powerSolarExpanded }
                        .testTag("unified_power_solar_header"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SolarPower,
                            contentDescription = stringResource(R.string.unified_config_power_solar_title),
                            tint = HorizonColors.snrMarginal,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(R.string.unified_config_power_solar_title),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary
                            )
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "%.0f mA • %d mAh • %.0fW @ %d°",
                                    normalized.avgCurrentDrawMa,
                                    normalized.batteryCapacityMah,
                                    normalized.solarPanelWatts,
                                    normalized.panelTiltDegrees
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
                    Icon(
                        imageVector = if (powerSolarExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (powerSolarExpanded) "Collapse Power & Solar" else "Expand Power & Solar",
                        tint = palette.textSecondary
                    )
                }

                AnimatedVisibility(visible = powerSolarExpanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        HybridNumericSliderRow(
                            label = stringResource(R.string.unified_config_avg_draw_label),
                            value = normalized.avgCurrentDrawMa,
                            valueRange = HardwarePowerDefaults.MIN_AVG_DRAW_MA..HardwarePowerDefaults.MAX_AVG_DRAW_MA,
                            step = HardwarePowerDefaults.AVG_DRAW_STEP_MA,
                            unitSuffix = "mA",
                            isDecimal = false,
                            accentColor = HorizonColors.snrMarginal,
                            sliderTestTag = "unified_avg_draw_slider",
                            inputTestTag = "unified_avg_draw_input",
                            enabled = enabled,
                            tickValues = HardwarePowerDefaults.AVG_DRAW_NOTCHES_MA,
                            onDragStateChange = { onSliderDragChange("unified_avg_draw_slider", it) },
                            onValueChange = { nextDraw ->
                                onValuesChange(normalized.copy(avgCurrentDrawMa = nextDraw))
                            }
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = stringResource(R.string.unified_config_battery_chemistry_label),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = if (enabled) palette.textPrimary else palette.textMuted
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(BatteryChemistry.LIFEPO4, BatteryChemistry.LI_ION).forEach { chem ->
                                    val selected = BatteryChemistry.fromId(normalized.batteryChemistry) == chem
                                    FilterChip(
                                        selected = selected,
                                        enabled = enabled,
                                        onClick = {
                                            val defaultVoltage = if (chem == BatteryChemistry.LIFEPO4) 12.8f else 3.7f
                                            onValuesChange(
                                                normalized.copy(
                                                    batteryChemistry = chem.id,
                                                    batteryNominalVoltage = defaultVoltage
                                                )
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = chem.shortLabel,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 12.sp,
                                                maxLines = 1
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = palette.level1CardSurface,
                                            labelColor = palette.textSecondary,
                                            selectedContainerColor = HorizonColors.snrStrong.copy(alpha = 0.20f),
                                            selectedLabelColor = HorizonColors.snrStrong
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("unified_chemistry_${chem.id.lowercase(Locale.US)}")
                                    )
                                }
                            }
                        }

                        HybridNumericSliderRow(
                            label = stringResource(R.string.unified_config_battery_mah_label),
                            value = normalized.batteryCapacityMah.toFloat(),
                            valueRange = HardwarePowerDefaults.MIN_BATTERY_MAH..HardwarePowerDefaults.MAX_BATTERY_MAH,
                            step = HardwarePowerDefaults.BATTERY_MAH_STEP,
                            unitSuffix = "mAh",
                            isDecimal = false,
                            accentColor = HorizonColors.snrStrong,
                            sliderTestTag = "unified_battery_mah_slider",
                            inputTestTag = "unified_battery_mah_input",
                            enabled = enabled,
                            tickValues = HardwarePowerDefaults.BATTERY_MAH_NOTCHES,
                            onDragStateChange = { onSliderDragChange("unified_battery_mah_slider", it) },
                            onValueChange = { nextMah ->
                                onValuesChange(normalized.copy(batteryCapacityMah = nextMah.roundToInt()))
                            }
                        )

                        HybridNumericSliderRow(
                            label = stringResource(R.string.unified_config_solar_watts_label),
                            value = normalized.solarPanelWatts,
                            valueRange = HardwarePowerDefaults.MIN_SOLAR_WATTS..HardwarePowerDefaults.MAX_SOLAR_WATTS,
                            step = HardwarePowerDefaults.SOLAR_WATTS_STEP,
                            unitSuffix = "W",
                            isDecimal = false,
                            accentColor = HorizonColors.accent,
                            sliderTestTag = "unified_solar_watts_slider",
                            inputTestTag = "unified_solar_watts_input",
                            enabled = enabled,
                            tickValues = HardwarePowerDefaults.SOLAR_WATTS_NOTCHES,
                            onDragStateChange = { onSliderDragChange("unified_solar_watts_slider", it) },
                            onValueChange = { nextWatts ->
                                onValuesChange(normalized.copy(solarPanelWatts = nextWatts))
                            }
                        )

                        HybridNumericSliderRow(
                            label = stringResource(R.string.unified_config_panel_tilt_label),
                            value = normalized.panelTiltDegrees.toFloat(),
                            valueRange = HardwarePowerDefaults.MIN_PANEL_TILT_DEG..HardwarePowerDefaults.MAX_PANEL_TILT_DEG,
                            step = HardwarePowerDefaults.PANEL_TILT_STEP_DEG,
                            unitSuffix = "°",
                            isDecimal = false,
                            accentColor = HorizonColors.snrMarginal,
                            sliderTestTag = "unified_panel_tilt_slider",
                            inputTestTag = "unified_panel_tilt_input",
                            enabled = enabled,
                            tickValues = HardwarePowerDefaults.PANEL_TILT_NOTCHES_DEG,
                            onDragStateChange = { onSliderDragChange("unified_panel_tilt_slider", it) },
                            onValueChange = { nextTilt ->
                                onValuesChange(normalized.copy(panelTiltDegrees = nextTilt.roundToInt()))
                            }
                        )
                    }
                }
            }
        }

        // Band 5: Live 4-KPI Readout Strip (2x2 Rule-of-3 compliant grid)
        Surface(
            color = palette.level1CardSurface,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(palette.cardBorderWidth, palette.cardBorder),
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    UnifiedKpiReadoutItem(
                        label = "EIRP",
                        value = String.format(Locale.US, "%.1f dBm", eirpDbm),
                        valueColor = HorizonColors.accent,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("unified_config_eirp_readout")
                    )
                    UnifiedKpiReadoutItem(
                        label = stringResource(R.string.unified_config_rf_output_label),
                        value = rfOutputCompact,
                        valueColor = HorizonColors.snrStrong,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("unified_config_rf_output_readout")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    UnifiedKpiReadoutItem(
                        label = "Draw",
                        value = String.format(Locale.US, "%.0f mA", normalized.avgCurrentDrawMa),
                        valueColor = HorizonColors.snrMarginal,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("unified_config_draw_readout")
                    )
                    UnifiedKpiReadoutItem(
                        label = "Autonomy",
                        value = String.format(Locale.US, "%.1fd", autonomyEval.zeroSunSurvivalDays),
                        valueColor = autonomyColor,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("unified_config_autonomy_readout")
                    )
                }
            }
        }
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
            containerColor = palette.level3FloatingHud,
            titleContentColor = palette.textPrimary,
            textContentColor = palette.textSecondary,
            modifier = Modifier
                .widthIn(min = 280.dp, max = 380.dp)
                .padding(horizontal = 16.dp)
                .testTag("save_node_template_dialog"),
            title = {
                Text(
                    text = stringResource(R.string.unified_config_save_template_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = templateNameDraft,
                        onValueChange = { templateNameDraft = it },
                        label = {
                            Text(
                                text = stringResource(R.string.unified_config_save_template_name_label),
                                style = MaterialTheme.typography.labelSmall
                            )
                        },
                        singleLine = true,
                        maxLines = 1,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            color = palette.textPrimary
                        ),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = HorizonColors.accent,
                            unfocusedBorderColor = palette.cardBorder,
                            focusedTextColor = palette.textPrimary,
                            unfocusedTextColor = palette.textPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_node_template_name_input")
                    )
                    Text(
                        text = String.format(
                            Locale.US,
                            "%s • %.0f ft • %.0f dBm • %.1f dBi • %.0f mA",
                            normalized.hwModel,
                            normalized.mastHeightFeet,
                            normalized.txPowerDbm,
                            normalized.antennaGainDbi,
                            normalized.avgCurrentDrawMa
                        ),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        style = MaterialTheme.typography.labelSmall.tnum(),
                        color = palette.textSecondary
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val finalName = templateNameDraft.trim().ifEmpty { "Site Preset" }
                        onSaveTemplate(
                            NodeTemplateEntity(
                                name = finalName,
                                hwModel = normalized.hwModel,
                                mastHeightFeet = normalized.mastHeightFeet,
                                txPowerDbm = normalized.txPowerDbm,
                                antennaGainDbi = normalized.antennaGainDbi,
                                cableLossDb = normalized.cableLossDb,
                                hasScreen = normalized.hasScreen,
                                hasGps = normalized.hasGps,
                                batteryCapacityMah = normalized.batteryCapacityMah,
                                avgCurrentDrawMa = normalized.avgCurrentDrawMa,
                                solarPanelWatts = normalized.solarPanelWatts
                            )
                        )
                        showSaveDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HorizonColors.accent,
                        contentColor = HorizonColors.onAccent
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("confirm_save_node_template_button")
                ) {
                    Text(
                        text = stringResource(R.string.unified_config_save_template_confirm),
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showSaveDialog = false },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text(stringResource(R.string.action_cancel), color = palette.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun UnifiedKpiReadoutItem(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label.uppercase(Locale.US),
            style = MaterialTheme.typography.labelSmall,
            fontSize = 12.sp,
            color = palette.textMuted,
            maxLines = 1
        )
        Text(
            text = formatMetricAnnotatedString(
                text = value,
                unitColor = palette.textUnitSuffix,
                unitFontSize = 12.sp
            ),
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            style = MaterialTheme.typography.labelMedium.tnum(),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
