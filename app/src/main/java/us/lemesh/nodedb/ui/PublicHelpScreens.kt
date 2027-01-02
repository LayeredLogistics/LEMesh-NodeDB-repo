package us.lemesh.nodedb.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import us.lemesh.nodedb.BuildConfig
import us.lemesh.nodedb.data.AppUpdateChecker
import us.lemesh.nodedb.data.CrashReportStore
import us.lemesh.nodedb.data.FriendlyErrors
import us.lemesh.nodedb.data.ProblemReport
import us.lemesh.nodedb.data.PublicExperienceState
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutHelpSheet(
    developerModeEnabled: Boolean,
    publicState: PublicExperienceState,
    onEnableDeveloperMode: () -> Unit,
    onShowAdvancedDetailsChange: (Boolean) -> Unit,
    onLocationSharingChange: (Boolean) -> Unit,
    onNetworkUplinkChange: (Boolean) -> Unit,
    onReducedPositionChange: (Boolean) -> Unit,
    onUpdateCheckChange: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalTacticalPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var taps by remember { mutableIntStateOf(0) }
    var showLicenses by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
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
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("About Mesh Horizon", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("by Lake Effect Mesh", style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
            Text(
                "Lake Effect Mesh is a community Meshtastic network around Erie, Pennsylvania. Mesh Horizon is the companion app for people who carry one radio and want a simple map, chats, and node list.",
                color = palette.textSecondary
            )
            Text(
                text = "Mesh Horizon works with Meshtastic radios and is not affiliated with or endorsed by Meshtastic LLC.",
                color = palette.textSecondary
            )
            Text(
                text = "Meshtastic® is a registered trademark of Meshtastic LLC. Meshtastic software components are released under various licenses, see GitHub for details. No warranty is provided - use at your own risk.",
                color = palette.textSecondary,
                modifier = Modifier.testTag("about_meshtastic_trademark_notice")
            )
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
            }
            TextButton(
                onClick = {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://lemesh.us"))) }
                },
                modifier = Modifier.testTag("about_open_lemesh")
            ) { Text("Open lemesh.us") }
            TextButton(
                onClick = {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://lemesh.us/app"))) }
                },
                modifier = Modifier.testTag("about_open_app_page")
            ) { Text("App download page") }
            TextButton(
                onClick = {
                    val share = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, "Mesh Horizon by Lake Effect Mesh: https://lemesh.us/app")
                    }
                    runCatching { context.startActivity(Intent.createChooser(share, "Share app")) }
                },
                modifier = Modifier.testTag("about_share_app")
            ) { Text("Share app") }
            Text("Community rules", fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
            Text(
                "Be kind on the shared channels. Do not share someone else's exact home location. Keep emergency traffic clear. Ask before adding a high site that affects neighbors.",
                color = palette.textSecondary
            )
            PublicToggle("Show advanced details", publicState.showAdvancedDetails, onShowAdvancedDetailsChange, "toggle_advanced_details")
            PublicToggle("Share phone location with my radio", publicState.locationSharingOptIn, onLocationSharingChange, "toggle_location_sharing")
            PublicToggle("Allow Lake Effect network uplink", publicState.networkUplinkOptIn, onNetworkUplinkChange, "toggle_network_uplink")
            PublicToggle("Share coarse position only", publicState.reducedPositionPrecision, onReducedPositionChange, "toggle_reduced_position")
            PublicToggle("Check for updates", publicState.updateCheckEnabled, onUpdateCheckChange, "toggle_update_check")
            TextButton(
                onClick = {
                    scope.launch {
                        status = "Checking for an update…"
                        val result = withContext(Dispatchers.IO) { AppUpdateChecker.fetchLatest() }
                        status = result.fold(
                            onSuccess = { info ->
                                if (info.apkUrl.isBlank()) {
                                    "No downloadable update is published yet."
                                } else if (!info.isNewer) {
                                    "Mesh Horizon is up to date."
                                } else {
                                    val apk = withContext(Dispatchers.IO) {
                                        runCatching { AppUpdateChecker.downloadApk(context, info.apkUrl) }
                                    }
                                    apk.fold(
                                        onSuccess = {
                                            AppUpdateChecker.installApk(context, it)
                                            "Update downloaded. Follow the Android installer."
                                        },
                                        onFailure = { FriendlyErrors.fromThrowable(it) }
                                    )
                                }
                            },
                            onFailure = { FriendlyErrors.fromThrowable(it) }
                        )
                    }
                },
                modifier = Modifier.testTag("about_check_update")
            ) { Text("Check for updates") }
            TextButton(
                onClick = {
                    val crashStore = CrashReportStore.from(context)
                    val crashNotes = crashStore.listReports().joinToString("\n\n") { it.body }
                    val body = ProblemReport.redactedDiagnostics(
                        context = context,
                        extraNotes = if (crashNotes.isBlank()) "" else "Recent crash reports:\n$crashNotes"
                    )
                    if (!ProblemReport.composeEmail(context, body)) {
                        ProblemReport.openIssueLink(context, body)
                    }
                },
                modifier = Modifier.testTag("about_report_problem")
            ) { Text("Report a problem") }
            val recentCrashes = remember { CrashReportStore.from(context).listReports() }
            if (recentCrashes.isNotEmpty()) {
                Text(
                    text = "Recent crash reports",
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                    modifier = Modifier.testTag("about_recent_crash_reports")
                )
                recentCrashes.forEach { report ->
                    TextButton(
                        onClick = { shareCrashReport(context, report.body) },
                        modifier = Modifier.testTag("about_share_crash_${report.fileName}")
                    ) {
                        Text("Share ${report.fileName}")
                    }
                }
            }
            if (developerModeEnabled) {
                Text(
                    text = "Developer mode keeps crash reports on this phone only. BLE drops are listed in the radio sheet event log.",
                    color = palette.textSecondary,
                    modifier = Modifier.testTag("about_developer_crash_hint")
                )
            }
            TextButton(onClick = { showLicenses = true }, modifier = Modifier.testTag("about_open_source_licenses")) {
                Text("Open-source licenses")
            }
            status?.let { Text(it, color = palette.textSecondary) }
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    }
    if (showLicenses) {
        OpenSourceLicensesSheet(onDismiss = { showLicenses = false })
    }
}

@Composable
private fun PublicToggle(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, modifier = Modifier.weight(1f).padding(end = 12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

fun toolHelpText(toolId: String): String = when (toolId) {
    "los" -> "Line of Sight checks whether two places can see each other over hills, and how much clearance the radio beam needs."
    "viewshed" -> "Viewshed paints where a radio on a hill or roof could be heard, using elevation maps."
    "heatmap" -> "Coverage heatmap colors the map by how strong recent radio reports were."
    "bridge" -> "Bridge finder suggests land sites that could relay between two areas."
    "antenna" -> "Antenna alignment uses the compass to point a directional antenna toward another node."
    "range" -> "Range test sends a short burst so you can see how far the radio is heard."
    "survey" -> "Survey logging records a passive drive or walk for later review."
    "breadcrumbs" -> "Breadcrumbs shows the trail you already logged and lets you export it."
    "field" -> "Field logging records a drive, survey walk, or breadcrumb trail for later review."
    "traceroute" -> "Traceroute asks the mesh which radios a message hopped through."
    "firehose" -> "Packet firehose shows live radio traffic for troubleshooting."
    "admin" -> "Remote admin changes settings on a radio you are allowed to manage."
    "lidar" -> "LiDAR planner uses street-level elevation for a closer coverage estimate."
    "exports" -> "Exports saves maps, trails, and node lists to share or archive."
    "telemetry" -> "Node telemetry opens history charts for battery, signal, and sensors."
    "waypoints" -> "Waypoints drops a named pin on the mesh map."
    "topology" -> "3D topology shows the live mesh over terrain."
    else -> "This tool is part of the Mesh Horizon workbench."
}
