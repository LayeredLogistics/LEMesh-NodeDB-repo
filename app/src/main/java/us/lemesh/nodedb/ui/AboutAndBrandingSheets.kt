package us.lemesh.nodedb.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import us.lemesh.nodedb.BuildConfig
import us.lemesh.nodedb.data.BrandingBackdrop
import us.lemesh.nodedb.data.BrandingConfig
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutSheet(
    developerModeEnabled: Boolean,
    onEnableDeveloperMode: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalTacticalPalette.current
    var taps by remember { mutableIntStateOf(0) }
    HorizonModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = palette.level0Backdrop,
        modifier = Modifier
            .statusBarsPadding()
            .testTag("about_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("About Mesh Horizon", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("by Lake Effect Mesh", style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
            Text(
                text = "MeshHorizon works with Meshtastic radios and is not affiliated with or endorsed by Meshtastic LLC.",
                color = palette.textSecondary
            )
            Text(
                text = "Meshtastic® is a registered trademark of Meshtastic LLC. Meshtastic software components are released under various licenses, see GitHub for details. No warranty is provided - use at your own risk.",
                color = palette.textSecondary,
                modifier = Modifier.testTag("about_meshtastic_trademark_notice")
            )
            var showLicenses by remember { mutableStateOf(false) }
            TextButton(
                onClick = { showLicenses = true },
                modifier = Modifier.testTag("about_open_source_licenses")
            ) { Text("Open-source licenses") }
            if (showLicenses) {
                OpenSourceLicensesSheet(onDismiss = { showLicenses = false })
            }
            Text(
                text = "Version ${BuildConfig.VERSION_NAME}",
                color = palette.textSecondary,
                modifier = Modifier
                    .clickable {
                        taps += 1
                        if (taps >= 7) onEnableDeveloperMode()
                    }
                    .testTag("about_version_tap_target")
            )
            if (developerModeEnabled) {
                Text(
                    text = "Developer mode is on. Lake Effect Mesh branding is available as a default.",
                    color = HorizonColors.snrStrong,
                    modifier = Modifier.testTag("about_developer_mode_on")
                )
            } else if (taps in 1..6) {
                Text(
                    text = "${7 - taps} taps left to enable Developer mode",
                    color = palette.textMuted
                )
            }
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrandingSettingsSheet(
    initialConfig: BrandingConfig,
    onSave: (BrandingConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalTacticalPalette.current
    val context = LocalContext.current
    var enabled by remember(initialConfig) { mutableStateOf(initialConfig.brandingEnabled) }
    var networkName by remember(initialConfig) { mutableStateOf(initialConfig.networkName) }
    var websiteUrl by remember(initialConfig) { mutableStateOf(initialConfig.websiteUrl) }
    var backdrop by remember(initialConfig) { mutableStateOf(initialConfig.backdrop) }
    var customPath by remember(initialConfig) { mutableStateOf(initialConfig.customBackdropPath) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val dest = File(context.filesDir, "branding_backdrop.jpg")
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            }
            customPath = dest.absolutePath
            backdrop = BrandingBackdrop.CUSTOM
        }
    }

    HorizonModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = palette.level0Backdrop,
        modifier = Modifier.testTag("branding_settings_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Branding", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                text = "Exports stay unbranded unless you turn this on and set your own network identity.",
                color = palette.textSecondary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Show branding on exports")
                Switch(
                    checked = enabled,
                    onCheckedChange = { enabled = it },
                    modifier = Modifier.testTag("branding_enabled_switch")
                )
            }
            OutlinedTextField(
                value = networkName,
                onValueChange = { networkName = it },
                label = { Text("Network name") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("branding_network_name")
            )
            OutlinedTextField(
                value = websiteUrl,
                onValueChange = { websiteUrl = it },
                label = { Text("Website") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("branding_website")
            )
            Text("Backdrop", fontWeight = FontWeight.SemiBold)
            val choices = buildList {
                add(BrandingBackdrop.NONE)
                add(BrandingBackdrop.SLATE)
                add(BrandingBackdrop.PAPER)
                add(BrandingBackdrop.FOREST)
                add(BrandingBackdrop.CUSTOM)
                if (initialConfig.developerModeEnabled) add(BrandingBackdrop.DEVELOPER_LEMESH)
            }
            choices.forEach { option ->
                FilterChip(
                    selected = backdrop == option,
                    onClick = {
                        if (option == BrandingBackdrop.CUSTOM) picker.launch("image/*")
                        else backdrop = option
                    },
                    label = { Text(option.label) },
                    border = BorderStroke(1.dp, palette.cardBorder),
                    modifier = Modifier.testTag("branding_backdrop_${option.id}")
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = {
                        onSave(
                            initialConfig.copy(
                                brandingEnabled = enabled,
                                networkName = networkName,
                                websiteUrl = websiteUrl,
                                backdrop = backdrop,
                                customBackdropPath = customPath
                            )
                        )
                        onDismiss()
                    },
                    modifier = Modifier.testTag("branding_save_button")
                ) { Text("Save") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    }
}
