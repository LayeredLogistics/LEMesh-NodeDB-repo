package us.lemesh.nodedb.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.BoardPowerPreset
import us.lemesh.nodedb.data.ConnectedRadioRfProfile
import us.lemesh.nodedb.data.HardwarePowerDefaults
import us.lemesh.nodedb.data.NodeColorPalette
import us.lemesh.nodedb.data.NodeTemplateEntity
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.NodeFavoritePurple
import us.lemesh.nodedb.ui.theme.NodeMqttSlate
import java.util.Locale
import kotlin.math.roundToInt

private val HW_PRESETS = listOf("HELTEC_V3", "TBEAM", "RAK4631", "STATION_G2", "T_ECHO")
private val ROLE_PRESETS = listOf("CLIENT", "ROUTER", "REPEATER", "TRACKER")

@Composable
fun AddNodeModeBanner(
    isPickingForExistingDraft: Boolean,
    onUseMapCenter: () -> Unit,
    onOpenManualForm: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    showCardChrome: Boolean = true
) {
    val bannerContent: @Composable () -> Unit = {
        Column(
            modifier = Modifier.then(
                if (showCardChrome) Modifier.padding(horizontal = 14.dp, vertical = 10.dp) else Modifier
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.AddLocationAlt,
                        contentDescription = null,
                        tint = HorizonColors.snrStrong,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.add_node_banner_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = HorizonColors.snrStrong
                        )
                        Text(
                            text = if (isPickingForExistingDraft) {
                                stringResource(R.string.add_node_pick_hint)
                            } else {
                                stringResource(R.string.add_node_banner_hint)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = HorizonColors.textSub
                        )
                    }
                }
                OutlinedButton(
                    onClick = onDone,
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    border = BorderStroke(1.dp, HorizonColors.borderCard),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("add_node_done_button")
                ) {
                    Text(
                        text = "Done",
                        style = MaterialTheme.typography.labelMedium,
                        color = HorizonColors.textMain
                    )
                }
            }

            if (!isPickingForExistingDraft) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onUseMapCenter,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HorizonColors.snrStrong,
                            contentColor = HorizonColors.onAccent
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("add_node_use_center_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.MyLocation,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.add_node_use_center),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenManualForm,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        border = BorderStroke(1.dp, HorizonColors.accent.copy(alpha = 0.7f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = HorizonColors.accent
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("add_node_manual_form_button")
                    ) {
                        Text(
                            text = stringResource(R.string.add_node_enter_manual),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }

    if (showCardChrome) {
        Surface(
            color = HorizonColors.hudScrim,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, HorizonColors.snrStrong.copy(alpha = 0.75f)),
            tonalElevation = 6.dp,
            shadowElevation = 6.dp,
            modifier = modifier
                .fillMaxWidth()
                .testTag("add_node_mode_banner")
        ) {
            bannerContent()
        }
    } else {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .testTag("add_node_mode_banner")
        ) {
            bannerContent()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NodeEditorBottomSheet(
    initialDraft: NodeEditorDraft,
    onSave: (NodeEditorDraft) -> String?,
    onPickOnMap: (NodeEditorDraft) -> Unit,
    onDeleteManual: (() -> Unit)? = null,
    onRevertEdits: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    templates: List<NodeTemplateEntity> = emptyList(),
    onSaveTemplate: (NodeTemplateEntity) -> Unit = {},
    onDeleteTemplate: (Long) -> Unit = {},
    connectedRfProfile: ConnectedRadioRfProfile = ConnectedRadioRfProfile.DEFAULT
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draft by remember(initialDraft.originalKey, initialDraft.isCreatingNew, initialDraft.latitudeText, initialDraft.longitudeText) {
        mutableStateOf(initialDraft)
    }
    var validationError by remember(initialDraft.originalKey, initialDraft.isCreatingNew) {
        mutableStateOf<String?>(null)
    }
    var showAdvancedMetadata by remember(initialDraft.originalKey, initialDraft.isCreatingNew) {
        mutableStateOf(false)
    }
    var draggingSliders by remember { mutableStateOf(emptySet<String>()) }
    val fieldsEnabled = !draft.isConfigLocked

    val matchedPreset = remember(draft.hwModelText) {
        BoardPowerPreset.fromHwModel(draft.hwModelText)
    }
    val configValues = remember(
        draft.hwModelText,
        draft.antennaHeightFeetText,
        draft.txPowerDbmText,
        draft.antennaGainDbiText,
        draft.cableLossDbText,
        draft.hasScreen,
        draft.hasGps,
        draft.avgCurrentDrawMa,
        draft.batteryCapacityMah,
        draft.solarPanelWatts,
        draft.batteryChemistry,
        draft.batteryNominalVoltage,
        draft.panelTiltDegrees,
        matchedPreset
    ) {
        UnifiedNodeConfigValues(
            hwModel = draft.hwModelText.trim().ifEmpty {
                matchedPreset?.hwModelId ?: BoardPowerPreset.RAK4631.hwModelId
            },
            mastHeightFeet = draft.antennaHeightFeetText.toDoubleOrNull() ?: 30.0,
            txPowerDbm = draft.txPowerDbmText.toDoubleOrNull()
                ?: matchedPreset?.txPowerDbm?.toDouble()
                ?: 22.0,
            antennaGainDbi = draft.antennaGainDbiText.toDoubleOrNull() ?: 3.0,
            cableLossDb = draft.cableLossDbText.toDoubleOrNull() ?: 0.5,
            hasScreen = draft.hasScreen,
            hasGps = draft.hasGps,
            avgCurrentDrawMa = draft.avgCurrentDrawMa,
            batteryCapacityMah = draft.batteryCapacityMah,
            solarPanelWatts = draft.solarPanelWatts,
            batteryChemistry = draft.batteryChemistry,
            batteryNominalVoltage = draft.batteryNominalVoltage,
            panelTiltDegrees = draft.panelTiltDegrees
        ).normalized()
    }

    val applyConfigValuesToDraft: (NodeEditorDraft, UnifiedNodeConfigValues) -> NodeEditorDraft =
        { current, next ->
            val norm = next.normalized()
            current.copy(
                hwModelText = norm.hwModel,
                antennaHeightFeetText = norm.mastHeightFeet.roundToInt().toString(),
                txPowerDbmText = norm.txPowerDbm.roundToInt().toString(),
                antennaGainDbiText = String.format(Locale.US, "%.1f", norm.antennaGainDbi),
                cableLossDbText = String.format(Locale.US, "%.1f", norm.cableLossDb),
                hasScreen = norm.hasScreen,
                hasGps = norm.hasGps,
                avgCurrentDrawMa = norm.avgCurrentDrawMa,
                batteryCapacityMah = norm.batteryCapacityMah,
                solarPanelWatts = norm.solarPanelWatts,
                batteryChemistry = norm.batteryChemistry,
                batteryNominalVoltage = norm.batteryNominalVoltage,
                panelTiltDegrees = norm.panelTiltDegrees
            )
        }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = HorizonColors.backdrop,
        contentColor = HorizonColors.textMain,
        modifier = Modifier
            .statusBarsPadding()
            .displayCutoutPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState(), enabled = draggingSliders.isEmpty())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AddLocationAlt,
                        contentDescription = null,
                        tint = HorizonColors.snrStrong,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = if (draft.isCreatingNew) {
                            stringResource(R.string.node_editor_add_title)
                        } else {
                            stringResource(R.string.node_editor_edit_title)
                        },
                        style = MaterialTheme.typography.titleLarge,
                        color = HorizonColors.textMain
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("node_editor_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.action_cancel),
                        tint = HorizonColors.textSub
                    )
                }
            }

            if (draft.isConfigLocked) {
                Surface(
                    color = HorizonColors.snrMarginal.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, HorizonColors.snrMarginal.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("node_editor_locked_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = HorizonColors.snrMarginal,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.node_editor_locked_banner),
                            style = MaterialTheme.typography.bodySmall,
                            color = HorizonColors.snrMarginal
                        )
                    }
                }
            }

            // Primary Identity & Coordinates
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EditorTextField(
                    value = draft.longName,
                    onValueChange = { draft = draft.copy(longName = it) },
                    label = "Long Name",
                    enabled = fieldsEnabled,
                    modifier = Modifier
                        .weight(1.5f)
                        .testTag("editor_long_name_input")
                )
                EditorTextField(
                    value = draft.shortName,
                    onValueChange = { draft = draft.copy(shortName = it.take(5)) },
                    label = "Short",
                    enabled = fieldsEnabled,
                    modifier = Modifier
                        .weight(0.75f)
                        .testTag("editor_short_name_input")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                EditorTextField(
                    value = draft.latitudeText,
                    onValueChange = { draft = draft.copy(latitudeText = it) },
                    label = "Latitude",
                    keyboardType = KeyboardType.Decimal,
                    enabled = fieldsEnabled,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("editor_lat_input")
                )
                EditorTextField(
                    value = draft.longitudeText,
                    onValueChange = { draft = draft.copy(longitudeText = it) },
                    label = "Longitude",
                    keyboardType = KeyboardType.Decimal,
                    enabled = fieldsEnabled,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("editor_lon_input")
                )
                OutlinedButton(
                    onClick = { onPickOnMap(draft) },
                    enabled = fieldsEnabled,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    border = BorderStroke(1.dp, HorizonColors.accent.copy(alpha = 0.7f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = HorizonColors.accent),
                    modifier = Modifier
                        .heightIn(min = 52.dp)
                        .testTag("editor_pick_map_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.AddLocationAlt,
                        contentDescription = stringResource(R.string.node_editor_pick_on_map),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Pin Color Swatches
            Surface(
                color = HorizonColors.surfaceCard,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(HorizonColors.borderWidthCard, HorizonColors.borderCard, RoundedCornerShape(12.dp))
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Palette,
                                contentDescription = null,
                                tint = draft.customColorArgb?.let { Color(it) } ?: HorizonColors.accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.node_editor_color_label),
                                style = MaterialTheme.typography.titleSmall,
                                color = HorizonColors.textMain
                            )
                        }
                        Text(
                            text = NodeColorPalette.colorName(draft.customColorArgb) ?: "Auto (By Link Type)",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = draft.customColorArgb?.let { Color(it) } ?: HorizonColors.textSub
                        )
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = draft.customColorArgb == null,
                            enabled = fieldsEnabled,
                            onClick = { draft = draft.copy(customColorArgb = null) },
                            label = {
                                Text(
                                    text = stringResource(R.string.node_editor_color_auto),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = HorizonColors.surfaceWell,
                                labelColor = HorizonColors.textSub,
                                selectedContainerColor = HorizonColors.accent.copy(alpha = 0.22f),
                                selectedLabelColor = HorizonColors.accent
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("color_swatch_auto")
                        )

                        NodeColorPalette.PRESETS.forEach { option ->
                            val isSelected = draft.customColorArgb != null &&
                                (draft.customColorArgb!! and 0xFFFFFF) == (option.argb and 0xFFFFFF)
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = fieldsEnabled) {
                                        draft = draft.copy(customColorArgb = option.argb)
                                    }
                                    .testTag("color_swatch_${option.name.lowercase(Locale.US)}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(option.color)
                                        .border(
                                            width = if (isSelected) 2.5.dp else 1.dp,
                                            color = if (isSelected) HorizonColors.textMain else HorizonColors.borderCard,
                                            shape = CircleShape
                                        )
                                ) {
                                    if (isSelected) {
                                        val checkTint = if (
                                            (option.color.red * 0.299f + option.color.green * 0.587f + option.color.blue * 0.114f) > 0.5f
                                        ) {
                                            Color(0xFF070B10)
                                        } else {
                                            Color.White
                                        }
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = option.name,
                                            tint = checkTint,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Streamlined Single-View Unified RF & Hardware Presets Block
            UnifiedNodeConfigBlock(
                values = configValues,
                templates = templates,
                enabled = fieldsEnabled,
                mode = UnifiedConfigBlockMode.PLACEMENT,
                connectedRfProfile = connectedRfProfile,
                isLocked = draft.isConfigLocked,
                groundElevationMeters = draft.groundElevationMeters,
                gpsAltitudeMeters = draft.altitudeText.trim().toIntOrNull(),
                latitudeDeg = draft.latitudeText.trim().toDoubleOrNull(),
                mastHeightSliderTag = "editor_antenna_height_ft_slider",
                mastHeightInputTag = "editor_antenna_height_ft_input",
                txPowerSliderTag = "editor_tx_power_dbm_slider",
                txPowerInputTag = "editor_tx_power_dbm_input",
                antennaGainSliderTag = "editor_antenna_gain_dbi_slider",
                antennaGainInputTag = "editor_antenna_gain_dbi_input",
                cableLossSliderTag = "editor_cable_loss_db_slider",
                cableLossInputTag = "editor_cable_loss_db_input",
                onValuesChange = { nextValues ->
                    draft = applyConfigValuesToDraft(draft, nextValues)
                },
                onSaveTemplate = onSaveTemplate,
                onDeleteTemplate = onDeleteTemplate,
                onSliderDragChange = { key, dragging ->
                    draggingSliders = updateDraggingSliders(draggingSliders, key, dragging)
                }
            )

            if (draft.isCreatingNew || draft.isManual) {
                Surface(
                    color = HorizonColors.surfaceCard,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        HorizonColors.borderWidthCard,
                        if (draft.maskLocationOnExport) HorizonColors.snrMarginal.copy(alpha = 0.65f) else HorizonColors.borderCard
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.node_editor_mask_location_title),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = HorizonColors.textMain
                            )
                            Text(
                                text = stringResource(R.string.node_editor_mask_location_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = HorizonColors.textSub
                            )
                        }
                        Switch(
                            checked = draft.maskLocationOnExport,
                            enabled = fieldsEnabled,
                            onCheckedChange = { draft = draft.copy(maskLocationOnExport = it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = HorizonColors.onAccent,
                                checkedTrackColor = HorizonColors.snrMarginal,
                                uncheckedThumbColor = HorizonColors.textSub,
                                uncheckedTrackColor = HorizonColors.surfaceWell
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("node_editor_mask_location_switch")
                        )
                    }
                }
            }

            EditorTextField(
                value = draft.notesText,
                onValueChange = { draft = draft.copy(notesText = it) },
                label = stringResource(R.string.node_editor_notes_label),
                singleLine = false,
                enabled = fieldsEnabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("editor_notes_input")
            )

            // Secondary Metadata & Signal collapsed accordion
            Surface(
                color = HorizonColors.surfaceCard,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(HorizonColors.borderWidthCard, HorizonColors.borderCard),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAdvancedMetadata = !showAdvancedMetadata }
                            .padding(horizontal = 12.dp, vertical = 12.dp)
                            .testTag("editor_advanced_metadata_toggle"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = null,
                                tint = HorizonColors.accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.node_editor_advanced_metadata),
                                style = MaterialTheme.typography.titleSmall,
                                color = HorizonColors.textMain
                            )
                        }
                        Icon(
                            imageVector = if (showAdvancedMetadata) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (showAdvancedMetadata) "Collapse" else "Expand",
                            tint = HorizonColors.textSub
                        )
                    }

                    AnimatedVisibility(visible = showAdvancedMetadata) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                EditorTextField(
                                    value = draft.id,
                                    onValueChange = { draft = draft.copy(id = it) },
                                    label = "Node ID (!hex)",
                                    enabled = fieldsEnabled,
                                    modifier = Modifier
                                        .weight(1.2f)
                                        .testTag("editor_id_input")
                                )
                                EditorTextField(
                                    value = draft.altitudeText,
                                    onValueChange = { draft = draft.copy(altitudeText = it) },
                                    label = "Alt (m)",
                                    keyboardType = KeyboardType.Number,
                                    enabled = fieldsEnabled,
                                    modifier = Modifier
                                        .weight(0.8f)
                                        .testTag("editor_altitude_input")
                                )
                            }

                            EditorTextField(
                                value = draft.hwModelText,
                                onValueChange = { draft = draft.copy(hwModelText = it) },
                                label = "Hardware Model",
                                enabled = fieldsEnabled,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("editor_hw_model_input")
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                HW_PRESETS.forEach { preset ->
                                    FilterChip(
                                        selected = draft.hwModelText.equals(preset, ignoreCase = true),
                                        enabled = fieldsEnabled,
                                        onClick = { draft = draft.copy(hwModelText = preset) },
                                        label = {
                                            Text(
                                                text = preset,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 12.sp
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = HorizonColors.surfaceWell,
                                            labelColor = HorizonColors.textSub,
                                            selectedContainerColor = HorizonColors.snrStrong.copy(alpha = 0.2f),
                                            selectedLabelColor = HorizonColors.snrStrong
                                        ),
                                        modifier = Modifier.heightIn(min = 36.dp)
                                    )
                                }
                            }

                            EditorTextField(
                                value = draft.roleText,
                                onValueChange = { draft = draft.copy(roleText = it) },
                                label = "Node Role",
                                enabled = fieldsEnabled,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("editor_role_input")
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ROLE_PRESETS.forEach { role ->
                                    FilterChip(
                                        selected = draft.roleText.equals(role, ignoreCase = true),
                                        enabled = fieldsEnabled,
                                        onClick = { draft = draft.copy(roleText = role) },
                                        label = {
                                            Text(
                                                text = role,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 12.sp
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = HorizonColors.surfaceWell,
                                            labelColor = HorizonColors.textSub,
                                            selectedContainerColor = HorizonColors.accent.copy(alpha = 0.2f),
                                            selectedLabelColor = HorizonColors.accent
                                        ),
                                        modifier = Modifier.heightIn(min = 36.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                EditorTextField(
                                    value = draft.hopsAwayText,
                                    onValueChange = { draft = draft.copy(hopsAwayText = it) },
                                    label = "Hops",
                                    keyboardType = KeyboardType.Number,
                                    enabled = fieldsEnabled,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("editor_hops_input")
                                )
                                EditorTextField(
                                    value = draft.snrText,
                                    onValueChange = { draft = draft.copy(snrText = it) },
                                    label = "SNR (dB)",
                                    keyboardType = KeyboardType.Decimal,
                                    enabled = fieldsEnabled,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("editor_snr_input")
                                )
                                EditorTextField(
                                    value = draft.rssiText,
                                    onValueChange = { draft = draft.copy(rssiText = it) },
                                    label = "RSSI (dBm)",
                                    keyboardType = KeyboardType.Number,
                                    enabled = fieldsEnabled,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("editor_rssi_input")
                                )
                            }

                            LiveRadioRfTelemetryPill(
                                profile = connectedRfProfile,
                                compact = true,
                                testTag = "editor_live_rf_telemetry_pill"
                            )

                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = draft.isSelf,
                                    enabled = fieldsEnabled,
                                    onClick = { draft = draft.copy(isSelf = !draft.isSelf) },
                                    label = { Text("Self Node") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = HorizonColors.surfaceWell,
                                        labelColor = HorizonColors.textSub,
                                        selectedContainerColor = HorizonColors.snrMarginal.copy(alpha = 0.24f),
                                        selectedLabelColor = HorizonColors.snrMarginal
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("editor_toggle_self")
                                )
                                FilterChip(
                                    selected = draft.isFavorite,
                                    enabled = fieldsEnabled,
                                    onClick = { draft = draft.copy(isFavorite = !draft.isFavorite) },
                                    label = { Text("Favorite") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = HorizonColors.surfaceWell,
                                        labelColor = HorizonColors.textSub,
                                        selectedContainerColor = NodeFavoritePurple.copy(alpha = 0.24f),
                                        selectedLabelColor = NodeFavoritePurple
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("editor_toggle_favorite")
                                )
                                FilterChip(
                                    selected = draft.viaMqtt,
                                    enabled = fieldsEnabled,
                                    onClick = { draft = draft.copy(viaMqtt = !draft.viaMqtt) },
                                    label = { Text("Via MQTT") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = HorizonColors.surfaceWell,
                                        labelColor = HorizonColors.textSub,
                                        selectedContainerColor = NodeMqttSlate.copy(alpha = 0.28f),
                                        selectedLabelColor = HorizonColors.textMain
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("editor_toggle_mqtt")
                                )
                            }
                        }
                    }
                }
            }

            validationError?.let { err ->
                Surface(
                    color = HorizonColors.snrWeak.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, HorizonColors.snrWeak.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = HorizonColors.snrWeak,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (onDeleteManual != null) {
                    OutlinedButton(
                        onClick = onDeleteManual,
                        enabled = fieldsEnabled,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, HorizonColors.snrWeak.copy(alpha = 0.7f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = HorizonColors.snrWeak),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("delete_manual_node_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.node_editor_delete))
                    }
                } else if (onRevertEdits != null) {
                    OutlinedButton(
                        onClick = onRevertEdits,
                        enabled = fieldsEnabled,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, HorizonColors.snrMarginal.copy(alpha = 0.7f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = HorizonColors.snrMarginal),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("revert_node_edits_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Restore,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.node_editor_revert))
                    }
                }

                if (draft.isCreatingNew) {
                    OutlinedButton(
                        onClick = {
                            val suffix = draft.id.removePrefix("!").takeLast(4).uppercase(Locale.US).ifEmpty { "SITE" }
                            val withConfig = applyConfigValuesToDraft(draft, configValues)
                            val quickDraft = withConfig.copy(
                                longName = withConfig.longName.trim().ifEmpty { "Site $suffix" },
                                shortName = withConfig.shortName.trim().ifEmpty { suffix.take(4) }
                            )
                            validationError = onSave(quickDraft)
                        },
                        enabled = fieldsEnabled,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, HorizonColors.accent.copy(alpha = 0.8f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = HorizonColors.accent),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("quick_drop_node_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bolt,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.node_editor_quick_drop),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Button(
                    onClick = {
                        val withConfig = applyConfigValuesToDraft(draft, configValues)
                        val err = onSave(withConfig)
                        validationError = err
                    },
                    enabled = fieldsEnabled,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HorizonColors.snrStrong,
                        contentColor = HorizonColors.onAccent
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("save_node_button")
                ) {
                    Text(
                        text = stringResource(R.string.node_editor_save),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun EditorTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    enabled: Boolean = true
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = HorizonColors.textDim
            )
        },
        enabled = enabled,
        singleLine = singleLine,
        maxLines = if (singleLine) 1 else 3,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        textStyle = MaterialTheme.typography.bodyMedium.copy(
            fontFamily = JetBrainsMonoFontFamily,
            color = if (enabled) HorizonColors.textMain else HorizonColors.textDim
        ),
        shape = RoundedCornerShape(10.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = HorizonColors.surfaceWell,
            unfocusedContainerColor = HorizonColors.surfaceWell,
            disabledContainerColor = HorizonColors.surfaceWell.copy(alpha = 0.55f),
            focusedBorderColor = HorizonColors.snrStrong,
            unfocusedBorderColor = HorizonColors.borderCard,
            disabledBorderColor = HorizonColors.borderCard.copy(alpha = 0.5f),
            focusedTextColor = HorizonColors.textMain,
            unfocusedTextColor = HorizonColors.textMain,
            disabledTextColor = HorizonColors.textDim
        ),
        modifier = modifier
    )
}
