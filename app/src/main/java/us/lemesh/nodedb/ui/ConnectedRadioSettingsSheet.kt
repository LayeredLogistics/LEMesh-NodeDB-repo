package us.lemesh.nodedb.ui

import android.content.Intent
import android.net.Uri
import android.util.Base64
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import kotlinx.coroutines.launch
import org.meshtastic.proto.Config
import org.meshtastic.proto.ModuleConfig
import us.lemesh.nodedb.data.FirmwareUpdateGuidance
import us.lemesh.nodedb.data.LocalRadioAdminAction
import us.lemesh.nodedb.data.RadioProfileSnapshot
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectedRadioSettingsSheet(
    snapshot: RadioProfileSnapshot,
    onApplyConfig: suspend (Config) -> Boolean,
    onApplyModuleConfig: suspend (ModuleConfig) -> Boolean,
    onSetOwner: suspend (String, String) -> Boolean,
    onAdminAction: suspend (LocalRadioAdminAction) -> Boolean,
    onSharePhoneLocation: suspend () -> Boolean,
    onSetFixedPosition: suspend (Double, Double) -> Boolean,
    onRemoveFixedPosition: suspend () -> Boolean,
    onConnectUsb: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalTacticalPalette.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var status by remember { mutableStateOf<String?>(null) }
    var pendingReset by remember { mutableStateOf<LocalRadioAdminAction?>(null) }
    var revealPrivateKey by remember { mutableStateOf(false) }

    var ownerLong by remember(snapshot) { mutableStateOf("") }
    var ownerShort by remember(snapshot) { mutableStateOf("") }
    var hopLimit by remember(snapshot) { mutableStateOf((snapshot.loraConfig?.hop_limit ?: 3).toString()) }
    var txPower by remember(snapshot) { mutableStateOf((snapshot.loraConfig?.tx_power ?: 0).toString()) }
    var wifiSsid by remember(snapshot) { mutableStateOf(snapshot.networkConfig?.wifi_ssid.orEmpty()) }
    var mqttAddress by remember(snapshot) { mutableStateOf(snapshot.mqttConfig?.address.orEmpty()) }
    var adminKeyDraft by remember { mutableStateOf("") }
    var fixedLat by remember { mutableStateOf("") }
    var fixedLon by remember { mutableStateOf("") }

    fun report(ok: Boolean, success: String) {
        status = if (ok) success else "The radio did not accept that change."
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = palette.level0Backdrop,
        modifier = Modifier.testTag("connected_radio_settings_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Connected radio", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                FirmwareUpdateGuidance.guidance(snapshot.firmwareVersion ?: snapshot.metadata?.firmwareVersion),
                color = palette.textSecondary
            )
            OutlinedButton(
                onClick = {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(FirmwareUpdateGuidance.WEB_FLASHER_URL)))
                },
                modifier = Modifier.testTag("open_web_flasher")
            ) { Text("Open Meshtastic web flasher") }
            OutlinedButton(onClick = onConnectUsb, modifier = Modifier.testTag("connect_usb_serial")) {
                Text("Connect USB serial")
            }

            SectionTitle("Owner")
            OutlinedTextField(ownerLong, { ownerLong = it.take(39) }, label = { Text("Long name") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(ownerShort, { ownerShort = it.take(4) }, label = { Text("Short name") }, modifier = Modifier.fillMaxWidth())
            Button(onClick = {
                scope.launch { report(onSetOwner(ownerLong, ownerShort), "Owner name sent.") }
            }) { Text("Save owner") }

            SectionTitle("Device")
            Text("Role: ${snapshot.deviceConfig?.role?.name ?: "—"}")
            Text("Rebroadcast: ${snapshot.deviceConfig?.rebroadcast_mode?.name ?: "—"}")
            Text("Node info interval: ${snapshot.deviceConfig?.node_info_broadcast_secs ?: "—"} s")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Managed mode")
                Switch(
                    checked = snapshot.securityConfig?.is_managed == true,
                    onCheckedChange = { enabled ->
                        val security = (snapshot.securityConfig ?: Config.SecurityConfig()).copy(is_managed = enabled)
                        scope.launch { report(onApplyConfig(Config(security = security)), "Managed mode updated.") }
                    }
                )
            }

            SectionTitle("LoRa")
            Text("Region: ${snapshot.loraConfig?.region?.name ?: "—"}  Preset: ${snapshot.loraConfig?.modem_preset?.name ?: "—"}")
            OutlinedTextField(hopLimit, { hopLimit = it.filter(Char::isDigit).take(1) }, label = { Text("Hop limit") })
            OutlinedTextField(txPower, { txPower = it.filter { ch -> ch.isDigit() || ch == '-' }.take(3) }, label = { Text("TX power dBm") })
            Button(onClick = {
                val lora = (snapshot.loraConfig ?: Config.LoRaConfig()).copy(
                    hop_limit = hopLimit.toIntOrNull()?.coerceIn(1, 7) ?: 3,
                    tx_power = txPower.toIntOrNull() ?: 0
                )
                scope.launch { report(onApplyConfig(Config(lora = lora)), "LoRa settings sent.") }
            }) { Text("Save LoRa") }

            SectionTitle("Position")
            Text("GPS: ${snapshot.positionConfig?.gps_mode?.name ?: "—"}")
            Text("Fixed position: ${if (snapshot.positionConfig?.fixed_position == true) "on" else "off"}")
            var positionBroadcast by remember(snapshot) {
                mutableStateOf((snapshot.positionConfig?.position_broadcast_secs ?: 900).toString())
            }
            OutlinedTextField(positionBroadcast, { positionBroadcast = it.filter(Char::isDigit) }, label = { Text("Position broadcast seconds") })
            Button(onClick = {
                val position = (snapshot.positionConfig ?: Config.PositionConfig()).copy(
                    position_broadcast_secs = positionBroadcast.toIntOrNull() ?: 900,
                    position_broadcast_smart_enabled = true
                )
                scope.launch { report(onApplyConfig(Config(position = position)), "Position settings sent.") }
            }) { Text("Save position") }
            Button(onClick = { scope.launch { report(onSharePhoneLocation(), "Phone location sent to the radio.") } }) {
                Text("Share phone location")
            }
            OutlinedTextField(fixedLat, { fixedLat = it }, label = { Text("Fixed latitude") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(fixedLon, { fixedLon = it }, label = { Text("Fixed longitude") }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    val lat = fixedLat.toDoubleOrNull()
                    val lon = fixedLon.toDoubleOrNull()
                    if (lat != null && lon != null) {
                        scope.launch { report(onSetFixedPosition(lat, lon), "Fixed position set.") }
                    }
                }) { Text("Set fixed position") }
                OutlinedButton(onClick = {
                    scope.launch { report(onRemoveFixedPosition(), "Fixed position removed.") }
                }) { Text("Clear fixed position") }
            }

            SectionTitle("Power")
            var powerSaving by remember(snapshot) { mutableStateOf(snapshot.powerConfig?.is_power_saving == true) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Power saving")
                Switch(checked = powerSaving, onCheckedChange = { powerSaving = it })
            }
            Text("Shutdown after: ${snapshot.powerConfig?.on_battery_shutdown_after_secs ?: "—"} s")
            Text("Wait Bluetooth: ${snapshot.powerConfig?.wait_bluetooth_secs ?: "—"} s")
            Button(onClick = {
                val power = (snapshot.powerConfig ?: Config.PowerConfig()).copy(is_power_saving = powerSaving)
                scope.launch { report(onApplyConfig(Config(power = power)), "Power settings sent.") }
            }) { Text("Save power") }

            SectionTitle("Network")
            OutlinedTextField(wifiSsid, { wifiSsid = it }, label = { Text("Wi-Fi SSID") }, modifier = Modifier.fillMaxWidth())
            Text("Wi-Fi enabled: ${snapshot.networkConfig?.wifi_enabled == true}")
            Text("NTP: ${snapshot.networkConfig?.ntp_server?.ifBlank { "—" } ?: "—"}")
            Button(onClick = {
                val network = (snapshot.networkConfig ?: Config.NetworkConfig()).copy(
                    wifi_enabled = wifiSsid.isNotBlank(),
                    wifi_ssid = wifiSsid
                )
                scope.launch { report(onApplyConfig(Config(network = network)), "Network settings sent.") }
            }) { Text("Save network") }

            SectionTitle("Display")
            var screenOn by remember(snapshot) { mutableStateOf((snapshot.displayConfig?.screen_on_secs ?: 60).toString()) }
            var flipScreen by remember(snapshot) { mutableStateOf(snapshot.displayConfig?.flip_screen == true) }
            OutlinedTextField(screenOn, { screenOn = it.filter(Char::isDigit) }, label = { Text("Screen on seconds") })
            Text("Units: ${snapshot.displayConfig?.units?.name ?: "—"}")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Flip screen")
                Switch(checked = flipScreen, onCheckedChange = { flipScreen = it })
            }
            Button(onClick = {
                val display = (snapshot.displayConfig ?: Config.DisplayConfig()).copy(
                    screen_on_secs = screenOn.toIntOrNull() ?: 60,
                    flip_screen = flipScreen
                )
                scope.launch { report(onApplyConfig(Config(display = display)), "Display settings sent.") }
            }) { Text("Save display") }

            SectionTitle("Bluetooth")
            var bluetoothEnabled by remember(snapshot) { mutableStateOf(snapshot.bluetoothConfig?.enabled != false) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Bluetooth enabled")
                Switch(checked = bluetoothEnabled, onCheckedChange = { bluetoothEnabled = it })
            }
            Text("Pairing: ${snapshot.bluetoothConfig?.mode?.name ?: "—"}")
            Button(onClick = {
                val bluetooth = (snapshot.bluetoothConfig ?: Config.BluetoothConfig()).copy(enabled = bluetoothEnabled)
                scope.launch { report(onApplyConfig(Config(bluetooth = bluetooth)), "Bluetooth settings sent.") }
            }) { Text("Save Bluetooth") }

            SectionTitle("Security")
            val publicKey = snapshot.securityConfig?.public_key?.toByteArray()?.let { Base64.encodeToString(it, Base64.NO_WRAP) }
            val privateKey = snapshot.securityConfig?.private_key?.toByteArray()?.let { Base64.encodeToString(it, Base64.NO_WRAP) }
            Text("Public key: ${publicKey ?: "—"}", modifier = Modifier.testTag("security_public_key"))
            Text(
                if (revealPrivateKey) "Private key: ${privateKey ?: "—"}" else "Private key: hidden",
                modifier = Modifier.testTag("security_private_key")
            )
            TextButton(onClick = { revealPrivateKey = !revealPrivateKey }) {
                Text(if (revealPrivateKey) "Hide private key" else "Reveal private key")
            }
            Text("Admin channel: ${snapshot.securityConfig?.admin_channel_enabled == true}")
            snapshot.securityConfig?.admin_key.orEmpty().forEachIndexed { index, key ->
                Text("Admin key ${index + 1}: ${Base64.encodeToString(key.toByteArray(), Base64.NO_WRAP)}")
            }
            OutlinedTextField(adminKeyDraft, { adminKeyDraft = it }, label = { Text("Add admin key (Base64)") }, modifier = Modifier.fillMaxWidth())
            Button(onClick = {
                val decoded = runCatching { Base64.decode(adminKeyDraft.trim(), Base64.DEFAULT) }.getOrNull()
                if (decoded != null && decoded.isNotEmpty()) {
                    val security = (snapshot.securityConfig ?: Config.SecurityConfig()).copy(
                        admin_key = snapshot.securityConfig?.admin_key.orEmpty() + okio.ByteString.of(*decoded)
                    )
                    scope.launch { report(onApplyConfig(Config(security = security)), "Admin key added.") }
                }
            }) { Text("Add admin key") }

            SectionTitle("Modules")
            ModuleLine("Telemetry device interval", snapshot.telemetryConfig?.device_update_interval)
            ModuleLine("Telemetry environment interval", snapshot.telemetryConfig?.environment_update_interval)
            OutlinedTextField(mqttAddress, { mqttAddress = it }, label = { Text("MQTT address") }, modifier = Modifier.fillMaxWidth())
            Text("MQTT enabled: ${snapshot.mqttConfig?.enabled == true}")
            Button(onClick = {
                val mqtt = (snapshot.mqttConfig ?: ModuleConfig.MQTTConfig()).copy(
                    enabled = mqttAddress.isNotBlank(),
                    address = mqttAddress
                )
                scope.launch { report(onApplyModuleConfig(ModuleConfig(mqtt = mqtt)), "MQTT settings sent.") }
            }) { Text("Save MQTT") }
            ModuleToggle("Neighbor info", snapshot.neighborInfoConfig?.enabled == true) { enabled ->
                onApplyModuleConfig(ModuleConfig(neighbor_info = (snapshot.neighborInfoConfig ?: ModuleConfig.NeighborInfoConfig()).copy(enabled = enabled)))
            }
            ModuleLine("Canned messages configured", snapshot.cannedMessageConfig != null)
            ModuleToggle("Range test", snapshot.rangeTestConfig?.enabled == true) { enabled ->
                onApplyModuleConfig(ModuleConfig(range_test = (snapshot.rangeTestConfig ?: ModuleConfig.RangeTestConfig()).copy(enabled = enabled)))
            }
            ModuleToggle("Store and forward", snapshot.storeForwardConfig?.enabled == true) { enabled ->
                onApplyModuleConfig(ModuleConfig(store_forward = (snapshot.storeForwardConfig ?: ModuleConfig.StoreForwardConfig()).copy(enabled = enabled)))
            }
            ModuleToggle("Serial module", snapshot.serialConfig?.enabled == true) { enabled ->
                onApplyModuleConfig(ModuleConfig(serial = (snapshot.serialConfig ?: ModuleConfig.SerialConfig()).copy(enabled = enabled)))
            }
            ModuleToggle("External notification", snapshot.externalNotificationConfig?.enabled == true) { enabled ->
                onApplyModuleConfig(ModuleConfig(external_notification = (snapshot.externalNotificationConfig ?: ModuleConfig.ExternalNotificationConfig()).copy(enabled = enabled)))
            }
            ModuleToggle("Detection sensor", snapshot.detectionSensorConfig?.enabled == true) { enabled ->
                onApplyModuleConfig(ModuleConfig(detection_sensor = (snapshot.detectionSensorConfig ?: ModuleConfig.DetectionSensorConfig()).copy(enabled = enabled)))
            }
            ModuleToggle("Paxcounter", snapshot.paxcounterConfig?.enabled == true) { enabled ->
                onApplyModuleConfig(ModuleConfig(paxcounter = (snapshot.paxcounterConfig ?: ModuleConfig.PaxcounterConfig()).copy(enabled = enabled)))
            }

            SectionTitle("Maintenance")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { scope.launch { report(onAdminAction(LocalRadioAdminAction.REBOOT), "Reboot sent.") } }) { Text("Reboot") }
                OutlinedButton(onClick = { pendingReset = LocalRadioAdminAction.SHUTDOWN }) { Text("Shutdown") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { pendingReset = LocalRadioAdminAction.NODEDB_RESET }) { Text("Reset NodeDB") }
                OutlinedButton(onClick = { pendingReset = LocalRadioAdminAction.FACTORY_RESET_CONFIG }) { Text("Reset config") }
            }
            OutlinedButton(onClick = { pendingReset = LocalRadioAdminAction.FACTORY_RESET_DEVICE }) { Text("Factory reset device") }

            status?.let { Text(it, color = HorizonColors.accent) }
        }
    }

    pendingReset?.let { action ->
        AlertDialog(
            onDismissRequest = { pendingReset = null },
            title = { Text("Confirm ${action.name.lowercase().replace('_', ' ')}") },
            text = { Text("This changes the connected radio immediately.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingReset = null
                    scope.launch { report(onAdminAction(action), "Command sent.") }
                }) { Text("Confirm") }
            },
            dismissButton = { TextButton(onClick = { pendingReset = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun ModuleLine(label: String, value: Any?) {
    Text("$label: ${value ?: "—"}")
}

@Composable
private fun ModuleToggle(
    label: String,
    checked: Boolean,
    onSave: suspend (Boolean) -> Boolean
) {
    val scope = rememberCoroutineScope()
    var enabled by remember(checked) { mutableStateOf(checked) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label)
        Switch(
            checked = enabled,
            onCheckedChange = { next ->
                enabled = next
                scope.launch { onSave(next) }
            }
        )
    }
}
