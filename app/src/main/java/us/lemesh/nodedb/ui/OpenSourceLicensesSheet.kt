package us.lemesh.nodedb.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette

private data class OssLicenseEntry(
    val name: String,
    val license: String,
    val notes: String
)

private val OSS_LICENSE_ENTRIES = listOf(
    OssLicenseEntry(
        name = "Meshtastic protobufs (org.meshtastic:protobufs-jvm)",
        license = "GPL-3.0",
        notes = "Meshtastic protocol buffers used to decode radio and MQTT packets."
    ),
    OssLicenseEntry(
        name = "MapLibre GL JS",
        license = "BSD-3-Clause",
        notes = "Bundled in the 3D topology view."
    ),
    OssLicenseEntry(
        name = "three.js",
        license = "MIT",
        notes = "Bundled in the 3D topology view."
    ),
    OssLicenseEntry(
        name = "AndroidX / Jetpack Compose / Kotlin",
        license = "Apache-2.0",
        notes = "Android UI, lifecycle, Room, and Kotlin runtime libraries."
    ),
    OssLicenseEntry(
        name = "osmdroid",
        license = "Apache-2.0",
        notes = "2D map rendering."
    ),
    OssLicenseEntry(
        name = "OpenStreetMap contributors",
        license = "ODbL",
        notes = "Map data © OpenStreetMap contributors."
    ),
    OssLicenseEntry(
        name = "CARTO",
        license = "CARTO basemap attribution",
        notes = "Basemap tiles © CARTO, © OpenStreetMap contributors."
    ),
    OssLicenseEntry(
        name = "Mapzen / AWS Terrarium",
        license = "Public elevation tiles",
        notes = "Terrain elevation tiles used for viewsheds and the 3D view."
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OpenSourceLicensesSheet(onDismiss: () -> Unit) {
    val palette = LocalTacticalPalette.current
    HorizonModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = palette.level0Backdrop,
        modifier = Modifier
            .statusBarsPadding()
            .testTag("open_source_licenses_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Open-source licenses", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                text = "MeshHorizon works with Meshtastic radios and is not affiliated with or endorsed by Meshtastic LLC.",
                color = palette.textSecondary
            )
            OSS_LICENSE_ENTRIES.forEach { entry ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(entry.name, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                    Text(entry.license, color = palette.textSecondary)
                    Text(entry.notes, color = palette.textMuted)
                }
            }
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    }
}
