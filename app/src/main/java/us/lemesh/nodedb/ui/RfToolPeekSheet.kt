package us.lemesh.nodedb.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.data.BoardPowerPreset
import us.lemesh.nodedb.data.FadeMarginPreset
import us.lemesh.nodedb.data.RfSiteProfile
import us.lemesh.nodedb.data.RfSiteProfileStore
import us.lemesh.nodedb.ui.theme.HorizonColors
import java.util.Locale
import java.util.UUID

private val ANTENNA_GAIN_PRESETS = listOf(2f, 3f, 5f, 8f)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RfToolPeekSheet(
    title: String,
    heightFeet: Float,
    powerDbm: Float,
    gainDbi: Float,
    frequencyText: String,
    cableLossDb: Float,
    rxGainDbi: Float,
    fadeMarginPreset: FadeMarginPreset,
    resultText: String?,
    runLabel: String,
    runTestTag: String,
    onHeightFeetChange: (Float) -> Unit,
    onPowerChange: (Float) -> Unit,
    onGainChange: (Float) -> Unit,
    onFrequencyChange: (String) -> Unit,
    onCableLossChange: (Float) -> Unit,
    onRxGainChange: (Float) -> Unit,
    onFadeMarginChange: (FadeMarginPreset) -> Unit,
    onRun: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    placementHint: String = "Tap the map to drop TX, then RX. Drag a pin to move it.",
    placementTagPrefix: String? = null,
    hasTxSet: Boolean = false,
    hasRxSet: Boolean = false,
    placementMode: PinPlacementMode = PinPlacementMode.NONE,
    onPlaceTx: () -> Unit = {},
    onPlaceRx: () -> Unit = {},
    onSwap: () -> Unit = {},
    heightSliderTag: String = "rf_tool_height_slider",
    controlsEnabled: Boolean = true,
    showCableLoss: Boolean = true,
    showRxControls: Boolean = true,
    isTxLocked: Boolean = false,
    isRxLocked: Boolean = false
) {
    val context = LocalContext.current
    val store = remember { RfSiteProfileStore(context) }
    var profiles by remember { mutableStateOf(store.load()) }
    var advancedOpen by rememberSaveableBoolean("rfToolAdvancedOpen", false)
    var renameId by remember { mutableStateOf<String?>(null) }
    var renameText by remember { mutableStateOf("") }
    var showLockedResetDialog by remember { mutableStateOf(false) }
    val clearPins = {
        if (isTxLocked || (showRxControls && isRxLocked)) {
            showLockedResetDialog = true
        } else {
            onClear()
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("rf_tool_peek_sheet"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title, color = HorizonColors.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text(placementHint, color = HorizonColors.textSub, fontSize = 12.sp)

        if (placementTagPrefix != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onPlaceTx,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .testTag("${placementTagPrefix}_place_tx_button")
                ) { Text(if (placementMode == PinPlacementMode.PLACE_TX) "Tap TX" else if (hasTxSet) "Move TX" else "Place TX") }
                if (showRxControls) {
                    OutlinedButton(
                        onClick = onPlaceRx,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .testTag("${placementTagPrefix}_place_rx_button")
                    ) { Text(if (placementMode == PinPlacementMode.PLACE_RX) "Tap RX" else if (hasRxSet) "Move RX" else "Place RX") }
                }
            }
            if (showRxControls) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onSwap,
                        enabled = hasTxSet,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .testTag("${placementTagPrefix}_swap_tx_rx_button")
                    ) { Text("Swap") }
                    OutlinedButton(
                        onClick = clearPins,
                        enabled = hasTxSet || hasRxSet,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .testTag("${placementTagPrefix}_clear_pins_button")
                    ) { Text("Clear") }
                }
            }
        }

        Text("Saved sites", color = HorizonColors.textMain, fontWeight = FontWeight.SemiBold)
        profiles.forEach { profile ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = {
                        onHeightFeetChange(profile.heightFeet)
                        onPowerChange(profile.powerDbm)
                        onGainChange(profile.gainDbi)
                    },
                    enabled = controlsEnabled,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .testTag("rf_site_profile_${profile.id}")
                ) { Text(profile.name) }
                TextButton(
                    onClick = {
                        renameId = profile.id
                        renameText = profile.name
                    },
                    modifier = Modifier.testTag("rf_site_profile_rename_${profile.id}")
                ) { Text("Rename") }
                TextButton(
                    onClick = {
                        store.delete(profile.id)
                        profiles = store.load()
                        if (renameId == profile.id) renameId = null
                    },
                    modifier = Modifier.testTag("rf_site_profile_delete_${profile.id}")
                ) { Text("Delete") }
            }
        }
        OutlinedButton(
            onClick = {
                val profile = RfSiteProfile(
                    id = UUID.randomUUID().toString().take(8),
                    name = "Rooftop ${gainDbi.toInt()}dBi ${heightFeet.toInt()}ft",
                    heightFeet = heightFeet,
                    powerDbm = powerDbm,
                    gainDbi = gainDbi
                )
                store.save(profile)
                profiles = store.load()
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .testTag("rf_site_profile_save")
        ) { Text("Save site") }

        Text("Height ${heightFeet.toInt()} ft", color = HorizonColors.textMain)
        Slider(
            value = heightFeet.coerceIn(1f, 200f),
            onValueChange = onHeightFeetChange,
            enabled = controlsEnabled,
            valueRange = 1f..200f,
            modifier = Modifier.testTag(heightSliderTag)
        )

        Text("Antenna and power", color = HorizonColors.textMain, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            ANTENNA_GAIN_PRESETS.forEach { gain ->
                OutlinedButton(
                    onClick = { onGainChange(gain) },
                    enabled = controlsEnabled,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .testTag("rf_gain_preset_${gain.toInt()}")
                ) { Text("${gain.toInt()} dBi", maxLines = 1) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            BoardPowerPreset.entries.take(3).forEach { preset ->
                OutlinedButton(
                    onClick = { onPowerChange(preset.txPowerDbm) },
                    enabled = controlsEnabled,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .testTag("rf_preset_${preset.id}")
                ) { Text(preset.label, maxLines = 1) }
            }
        }

        TextButton(
            onClick = { advancedOpen = !advancedOpen },
            modifier = Modifier.testTag("rf_tool_advanced_toggle")
        ) { Text(if (advancedOpen) "Hide advanced" else "Advanced") }

        if (advancedOpen) {
            if (showCableLoss) {
                Text(
                    "Cable loss ${"%.1f".format(Locale.US, cableLossDb)} dB",
                    color = HorizonColors.textSub
                )
                Slider(
                    value = cableLossDb.coerceIn(0f, 10f),
                    onValueChange = onCableLossChange,
                    enabled = controlsEnabled,
                    valueRange = 0f..10f,
                    modifier = Modifier.testTag("rf_tool_cable_loss")
                )
            }
            Text("RX gain ${"%.1f".format(Locale.US, rxGainDbi)} dBi", color = HorizonColors.textSub)
            Slider(
                value = rxGainDbi.coerceIn(0f, 15f),
                onValueChange = onRxGainChange,
                enabled = controlsEnabled,
                valueRange = 0f..15f,
                modifier = Modifier.testTag("rf_tool_rx_gain")
            )
            Text("Frequency $frequencyText MHz", color = HorizonColors.textSub)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("906.875", "915.0").forEach { freq ->
                    OutlinedButton(onClick = { onFrequencyChange(freq) }) { Text(freq) }
                }
            }
            Text("Clutter", color = HorizonColors.textSub)
            FadeMarginPreset.entries.forEach { preset ->
                TextButton(onClick = { onFadeMarginChange(preset) }) {
                    Text(if (preset == fadeMarginPreset) "• ${preset.shortLabel}" else preset.shortLabel)
                }
            }
        }

        Button(
            onClick = onRun,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag(runTestTag)
        ) { Text(runLabel) }
        OutlinedButton(
            onClick = clearPins,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("rf_tool_clear")
        ) { Text("Clear pins") }

        if (!resultText.isNullOrBlank()) {
            Text(resultText, color = HorizonColors.textMain, modifier = Modifier.testTag("rf_tool_result"))
        }
    }

    if (showLockedResetDialog) {
        HorizonAlertDialog(
            onDismissRequest = { showLockedResetDialog = false },
            title = { Text("Reset locked sites?") },
            text = { Text("TX or RX is locked. Clear the pins anyway?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLockedResetDialog = false
                        onClear()
                    },
                    modifier = Modifier.testTag("locked_site_reset_confirm")
                ) { Text("Clear") }
            },
            dismissButton = {
                TextButton(
                    onClick = { showLockedResetDialog = false },
                    modifier = Modifier.testTag("locked_site_reset_cancel")
                ) { Text("Cancel") }
            },
            modifier = Modifier.testTag("locked_site_reset_dialog")
        )
    }

    val editingId = renameId
    if (editingId != null) {
        HorizonModalBottomSheet(
            onDismissRequest = { renameId = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .testTag("rf_site_profile_rename_sheet"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Rename site", color = HorizonColors.textMain, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rf_site_profile_rename_field")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = { renameId = null }, modifier = Modifier.weight(1f)) { Text("Cancel") }
                    Button(
                        onClick = {
                            val trimmed = renameText.trim()
                            if (trimmed.isNotEmpty()) {
                                store.rename(editingId, trimmed)
                                profiles = store.load()
                            }
                            renameId = null
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Save") }
                }
            }
        }
    }
}
