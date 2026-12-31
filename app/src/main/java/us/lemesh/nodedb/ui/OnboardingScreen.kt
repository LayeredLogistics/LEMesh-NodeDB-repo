package us.lemesh.nodedb.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import us.lemesh.nodedb.data.BleConnectionStatus
import us.lemesh.nodedb.data.BleSyncUiState
import us.lemesh.nodedb.data.DiscoveredMeshtasticDevice
import us.lemesh.nodedb.data.MeshtasticBleRepository
import us.lemesh.nodedb.ui.theme.HorizonColors

@Composable
fun OnboardingScreen(
    bleSyncState: BleSyncUiState,
    onStartScan: () -> Unit,
    onConnectDevice: (DiscoveredMeshtasticDevice) -> Unit,
    onFinished: (
        ownerLongName: String,
        ownerShortName: String,
        locationSharingOptIn: Boolean,
        networkUplinkOptIn: Boolean,
        applyEriePreset: Boolean
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var step by remember { mutableIntStateOf(0) }
    var ownerLong by remember { mutableStateOf("") }
    var ownerShort by remember { mutableStateOf("") }
    var locationSharing by remember { mutableStateOf(false) }
    var networkUplink by remember { mutableStateOf(false) }
    var permissionNote by remember { mutableStateOf<String?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = MeshtasticBleRepository.requiredBlePermissions().all { grants[it] == true } ||
            MeshtasticBleRepository.hasBlePermissions(context)
        if (granted) {
            permissionNote = null
            onStartScan()
        } else {
            permissionNote = "Bluetooth permission was not granted. Mesh Horizon uses it only to find and talk to your radio."
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(20.dp)
            .testTag("onboarding_screen")
    ) {
        Text("Mesh Horizon", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = HorizonColors.textMain)
        Text("by Lake Effect Mesh", color = HorizonColors.textSub)
        Spacer(Modifier.height(16.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (step) {
                0 -> {
                    Text("Welcome", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = HorizonColors.textMain)
                    Text(
                        "Mesh Horizon is the Lake Effect Mesh app for Erie and nearby communities. A mesh node is a small radio that passes messages and location hops from radio to radio, even when cell service is weak.",
                        color = HorizonColors.textSub
                    )
                    Text(
                        "You can look around first. Pairing a radio comes next, and nothing is uploaded unless you opt in.",
                        color = HorizonColors.textSub
                    )
                }
                1 -> {
                    Text("Pair your radio", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = HorizonColors.textMain)
                    Text(
                        "Mesh Horizon talks to one carry radio over Bluetooth. Android asks for Nearby Devices so the app can find that radio. On older phones it may ask for Location, because Android used that permission for Bluetooth scans. The app does not upload your phone location from this step.",
                        color = HorizonColors.textSub
                    )
                    Button(
                        onClick = {
                            if (MeshtasticBleRepository.hasBlePermissions(context)) {
                                onStartScan()
                            } else {
                                permissionLauncher.launch(MeshtasticBleRepository.requiredBlePermissions())
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("onboarding_scan")
                    ) { Text("Find nearby radios") }
                    permissionNote?.let { Text(it, color = HorizonColors.snrMarginal) }
                    Text(
                        text = when (bleSyncState.status) {
                            BleConnectionStatus.CONNECTED -> "Connected to ${bleSyncState.connectedShortName ?: "your radio"}."
                            BleConnectionStatus.SCANNING -> "Looking for radios…"
                            BleConnectionStatus.CONNECTING, BleConnectionStatus.SYNCING -> "Connecting…"
                            else -> "No radio connected yet."
                        },
                        color = HorizonColors.textMain
                    )
                    bleSyncState.discoveredDevices.take(6).forEach { device ->
                        OutlinedButton(
                            onClick = { onConnectDevice(device) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("onboarding_device_${device.address}")
                        ) {
                            Text(device.name.ifBlank { device.address })
                        }
                    }
                    TextButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://lemesh.us/devices")))
                            }
                        },
                        modifier = Modifier.testTag("onboarding_no_radio")
                    ) { Text("Don't have a radio yet?") }
                }
                2 -> {
                    Text("Erie radio settings", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = HorizonColors.textMain)
                    Text(
                        "When a radio is connected, Mesh Horizon can apply the local recommended settings: United States region and the LongFast channel. Shared position stays coarse unless you later choose exact GPS.",
                        color = HorizonColors.textSub
                    )
                    OutlinedTextField(
                        value = ownerLong,
                        onValueChange = { ownerLong = it.take(39) },
                        label = { Text("Radio name") },
                        modifier = Modifier.fillMaxWidth().testTag("onboarding_owner_long")
                    )
                    OutlinedTextField(
                        value = ownerShort,
                        onValueChange = { ownerShort = it.take(4) },
                        label = { Text("Short name") },
                        modifier = Modifier.fillMaxWidth().testTag("onboarding_owner_short")
                    )
                }
                else -> {
                    Text("Privacy choices", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = HorizonColors.textMain)
                    Text(
                        "Location sharing and the Lake Effect network uplink stay off until you turn them on. If you opt in to the network, the community map can show node names, coarse positions, and signal reports. Exact GPS is not shared by default. Nothing is uploaded without this consent.",
                        color = HorizonColors.textSub
                    )
                    PrivacyToggle(
                        label = "Share this phone's location with my radio",
                        checked = locationSharing,
                        onCheckedChange = { locationSharing = it },
                        tag = "onboarding_location_opt_in"
                    )
                    PrivacyToggle(
                        label = "Join the Lake Effect network uplink",
                        checked = networkUplink,
                        onCheckedChange = { networkUplink = it },
                        tag = "onboarding_uplink_opt_in"
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (step > 0) {
                OutlinedButton(
                    onClick = { step -= 1 },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("onboarding_back")
                ) { Text("Back") }
            }
            Spacer(Modifier.weight(1f))
            Button(
                onClick = {
                    if (step < 3) {
                        step += 1
                    } else {
                        onFinished(ownerLong, ownerShort, locationSharing, networkUplink, true)
                    }
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = if (step < 3) "Continue onboarding" else "Finish onboarding" }
                    .testTag("onboarding_next")
            ) { Text(if (step < 3) "Continue" else "Start using Mesh Horizon") }
        }
    }
}

@Composable
private fun PrivacyToggle(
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
        Text(label, color = HorizonColors.textMain, modifier = Modifier.weight(1f).padding(end = 12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
