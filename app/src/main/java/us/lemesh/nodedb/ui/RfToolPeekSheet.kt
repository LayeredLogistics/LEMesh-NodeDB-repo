package us.lemesh.nodedb.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import java.util.UUID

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
    var advancedOpen by rememberSaveable(key = "rfToolAdvancedOpen") { mutableStateOf(false) }
    var renameId by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("rf_tool_peek_sheet"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title, color = HorizonColors.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text("Tap the map to drop TX, then RX. Drag a pin to move it.", color = HorizonColors.textSub, fontSize = 12.sp)

        Text("Saved sites", color = HorizonColors.textMain, fontWeight = FontWeight.SemiBold)
        profiles.forEach { profile ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = {
                        onHeightFeetChange(profile.heightFeet)
                        onPowerChange(profile.powerDbm)
                        onGainChange(profile.gainDbi)
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag("rf_site_profile_${profile.id}")
                ) { Text(profile.name) }
                TextButton(onClick = {
                    store.rename(profile.id, profile.name + " *")
                    profiles = store.load()
                }) { Text("Rename") }
                TextButton(onClick = {
                    store.delete(profile.id)
                    profiles = store.load()
                    renameId = null
                }) { Text("Delete") }
            }
        }
        OutlinedButton(
            onClick = {
                val profile = RfSiteProfile(
                    id = UUID.randomUUID().toString().take(8),
                    name = "Site ${profiles.size + 1} ${gainDbi.toInt()}dBi ${heightFeet.toInt()}ft",
                    heightFeet = heightFeet,
                    powerDbm = powerDbm,
                    gainDbi = gainDbi
                )
                store.save(profile)
                profiles = store.load()
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).testTag("rf_site_profile_save")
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
            BoardPowerPreset.entries.take(3).forEach { preset ->
                OutlinedButton(
                    onClick = { onPowerChange(preset.txPowerDbm) },
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag("rf_preset_${preset.id}")
                ) { Text(preset.label, maxLines = 1) }
            }
        }

        TextButton(
            onClick = { advancedOpen = !advancedOpen },
            modifier = Modifier.testTag("rf_tool_advanced_toggle")
        ) { Text(if (advancedOpen) "Hide advanced" else "Advanced") }

        if (advancedOpen) {
            Text("Cable loss ${"%.1f".format(cableLossDb)} dB", color = HorizonColors.textSub)
            Slider(value = cableLossDb.coerceIn(0f, 10f), onValueChange = onCableLossChange, valueRange = 0f..10f)
            Text("RX gain ${"%.1f".format(rxGainDbi)} dBi", color = HorizonColors.textSub)
            Slider(value = rxGainDbi.coerceIn(0f, 15f), onValueChange = onRxGainChange, valueRange = 0f..15f)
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
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(runTestTag)
        ) { Text(runLabel) }
        OutlinedButton(
            onClick = onClear,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("rf_tool_clear")
        ) { Text("Clear pins") }

        if (!resultText.isNullOrBlank()) {
            Text(resultText, color = HorizonColors.textMain, modifier = Modifier.testTag("rf_tool_result"))
        }
    }
}
