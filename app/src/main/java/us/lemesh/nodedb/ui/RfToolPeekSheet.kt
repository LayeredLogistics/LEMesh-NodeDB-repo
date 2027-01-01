package us.lemesh.nodedb.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val store = remember { RfSiteProfileStore(context) }
    var profiles by remember { mutableStateOf(store.load()) }
    var advancedOpen by rememberSaveableBoolean("rfToolAdvancedOpen", false)
    var renameId by remember { mutableStateOf<String?>(null) }
    var renameText by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("rf_tool_peek_sheet"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title, color = HorizonColors.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text(
            "Tap the map to drop TX, then RX. Drag a pin to move it.",
            color = HorizonColors.textSub,
            fontSize = 12.sp
        )

        Text("Saved sites", color = HorizonColors.textMain, fontWeight = FontWeight.SemiBold)
        profiles.forEach { profile ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = {
                        onHeightFeetChange(profile.heightFeet)
                        onPowerChange(profile.powerDbm)
                        onGainChange(profile.gainDbi)
                    },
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
            valueRange = 1f..200f,
            modifier = Modifier.testTag("rf_tool_height_slider")
        )

        Text("Antenna and power", color = HorizonColors.textMain, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            ANTENNA_GAIN_PRESETS.forEach { gain ->
                OutlinedButton(
                    onClick = { onGainChange(gain) },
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
            Text(
                "Cable loss ${"%.1f".format(Locale.US, cableLossDb)} dB",
                color = HorizonColors.textSub
            )
            Slider(
                value = cableLossDb.coerceIn(0f, 10f),
                onValueChange = onCableLossChange,
                valueRange = 0f..10f,
                modifier = Modifier.testTag("rf_tool_cable_loss")
            )
            Text("RX gain ${"%.1f".format(Locale.US, rxGainDbi)} dBi", color = HorizonColors.textSub)
            Slider(
                value = rxGainDbi.coerceIn(0f, 15f),
                onValueChange = onRxGainChange,
                valueRange = 0f..15f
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
            onClick = onClear,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("rf_tool_clear")
        ) { Text("Clear pins") }

        if (!resultText.isNullOrBlank()) {
            Text(resultText, color = HorizonColors.textMain, modifier = Modifier.testTag("rf_tool_result"))
        }
    }

    val editingId = renameId
    if (editingId != null) {
        AlertDialog(
            onDismissRequest = { renameId = null },
            title = { Text("Rename site") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    modifier = Modifier.testTag("rf_site_profile_rename_field")
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = renameText.trim()
                        if (trimmed.isNotEmpty()) {
                            store.rename(editingId, trimmed)
                            profiles = store.load()
                        }
                        renameId = null
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameId = null }) { Text("Cancel") }
            }
        )
    }
}
