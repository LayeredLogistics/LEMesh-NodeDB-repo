package us.lemesh.nodedb.ui

import android.content.Intent
import android.net.Uri
import android.util.Base64
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ConnectedRadioSettingsSheet(
    snapshot: RadioProfileSnapshot,
    onRefresh: suspend () -> Boolean = { false },
    onApplyConfig: suspend (Config) -> Boolean,
    onApplyModuleConfig: suspend (ModuleConfig) -> Boolean,
    onSetOwner: suspend (String, String) -> Boolean,
    onAdminAction: suspend (LocalRadioAdminAction) -> Boolean,
    onSharePhoneLocation: suspend () -> Boolean,
    onSetFixedPosition: suspend (Double, Double) -> Boolean,
    onRemoveFixedPosition: suspend () -> Boolean,
    onConnectUsb: () -> Unit,
    onDismiss: () -> Unit,
    locationSharingOptIn: Boolean = true
) {
    val palette = LocalTacticalPalette.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var status by remember { mutableStateOf<String?>(null) }
    var pendingReset by remember { mutableStateOf<LocalRadioAdminAction?>(null) }
    var revealPrivateKey by remember { mutableStateOf(false) }

    var ownerLong by remember(snapshot.ownerLongName) { mutableStateOf(snapshot.ownerLongName.orEmpty()) }
    var ownerShort by remember(snapshot.ownerShortName) { mutableStateOf(snapshot.ownerShortName.orEmpty()) }
    var role by remember(snapshot) { mutableStateOf(snapshot.deviceConfig?.role ?: Config.DeviceConfig.Role.CLIENT) }
    var rebroadcast by remember(snapshot) {
        mutableStateOf(snapshot.deviceConfig?.rebroadcast_mode ?: Config.DeviceConfig.RebroadcastMode.ALL)
    }
    var nodeInfoSecs by remember(snapshot) {
        mutableStateOf((snapshot.deviceConfig?.node_info_broadcast_secs ?: 10800).toString())
    }
    var region by remember(snapshot) { mutableStateOf(snapshot.loraConfig?.region ?: Config.LoRaConfig.RegionCode.UNSET) }
    var preset by remember(snapshot) { mutableStateOf(snapshot.loraConfig?.modem_preset ?: Config.LoRaConfig.ModemPreset.LONG_FAST) }
    var hopLimit by remember(snapshot) { mutableStateOf((snapshot.loraConfig?.hop_limit ?: 3).toString()) }
    var txPower by remember(snapshot) { mutableStateOf((snapshot.loraConfig?.tx_power ?: 0).toString()) }
    var txEnabled by remember(snapshot) { mutableStateOf(snapshot.loraConfig?.tx_enabled != false) }
    var gpsMode by remember(snapshot) { mutableStateOf(snapshot.positionConfig?.gps_mode ?: Config.PositionConfig.GpsMode.ENABLED) }
    var positionBroadcast by remember(snapshot) {
        mutableStateOf((snapshot.positionConfig?.position_broadcast_secs ?: 900).toString())
    }
    var smartPosition by remember(snapshot) {
        mutableStateOf(snapshot.positionConfig?.position_broadcast_smart_enabled != false)
    }
    var powerSaving by remember(snapshot) { mutableStateOf(snapshot.powerConfig?.is_power_saving == true) }
    var shutdownAfter by remember(snapshot) {
        mutableStateOf((snapshot.powerConfig?.on_battery_shutdown_after_secs ?: 0).toString())
    }
    var wifiEnabled by remember(snapshot) { mutableStateOf(snapshot.networkConfig?.wifi_enabled == true) }
    var wifiSsid by remember(snapshot) { mutableStateOf(snapshot.networkConfig?.wifi_ssid.orEmpty()) }
    var wifiPsk by remember(snapshot) { mutableStateOf(snapshot.networkConfig?.wifi_psk.orEmpty()) }
    var ntpServer by remember(snapshot) { mutableStateOf(snapshot.networkConfig?.ntp_server.orEmpty()) }
    var screenOn by remember(snapshot) { mutableStateOf((snapshot.displayConfig?.screen_on_secs ?: 60).toString()) }
    var flipScreen by remember(snapshot) { mutableStateOf(snapshot.displayConfig?.flip_screen == true) }
    var units by remember(snapshot) { mutableStateOf(snapshot.displayConfig?.units ?: Config.DisplayConfig.DisplayUnits.METRIC) }
    var bluetoothEnabled by remember(snapshot) { mutableStateOf(snapshot.bluetoothConfig?.enabled != false) }
    var pairingMode by remember(snapshot) {
        mutableStateOf(snapshot.bluetoothConfig?.mode ?: Config.BluetoothConfig.PairingMode.RANDOM_PIN)
    }
    var fixedPin by remember(snapshot) { mutableStateOf((snapshot.bluetoothConfig?.fixed_pin ?: 123456).toString()) }
    var adminChannel by remember(snapshot) { mutableStateOf(snapshot.securityConfig?.admin_channel_enabled == true) }
    var managed by remember(snapshot) { mutableStateOf(snapshot.securityConfig?.is_managed == true) }
    var adminKeyDraft by remember { mutableStateOf("") }
    var deviceInterval by remember(snapshot) {
        mutableStateOf((snapshot.telemetryConfig?.device_update_interval ?: 900).toString())
    }
    var envInterval by remember(snapshot) {
        mutableStateOf((snapshot.telemetryConfig?.environment_update_interval ?: 900).toString())
    }
    var mqttEnabled by remember(snapshot) { mutableStateOf(snapshot.mqttConfig?.enabled == true) }
    var mqttAddress by remember(snapshot) { mutableStateOf(snapshot.mqttConfig?.address.orEmpty()) }
    var mqttUser by remember(snapshot) { mutableStateOf(snapshot.mqttConfig?.username.orEmpty()) }
    var mqttPassword by remember(snapshot) { mutableStateOf(snapshot.mqttConfig?.password.orEmpty()) }
    var mqttRoot by remember(snapshot) { mutableStateOf(snapshot.mqttConfig?.root.orEmpty()) }
    var fixedLat by remember { mutableStateOf("") }
    var fixedLon by remember { mutableStateOf("") }

    fun report(ok: Boolean, success: String) {
        status = if (ok) success else "The radio did not accept that change."
    }

    LaunchedEffect(Unit) {
        status = "Reading radio settings…"
        val ok = onRefresh()
        status = if (ok) "Radio settings refreshed." else "Connect the radio to refresh every config section."
    }

    HorizonModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = palette.level0Backdrop,
        modifier = Modifier
            .statusBarsPadding()
            .testTag("connected_radio_settings_sheet")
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
            OutlinedButton(onClick = {
                scope.launch {
                    status = "Reading radio settings…"
                    report(onRefresh(), "Radio settings refreshed.")
                }
            }) { Text("Refresh settings") }

            SectionTitle("Owner")
            OutlinedTextField(ownerLong, { ownerLong = it.take(39) }, label = { Text("Long name") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(ownerShort, { ownerShort = it.take(4) }, label = { Text("Short name") }, modifier = Modifier.fillMaxWidth())
            Button(onClick = {
                scope.launch { report(onSetOwner(ownerLong, ownerShort), "Owner name sent.") }
            }) { Text("Save owner") }

            SectionTitle("Device")
            EnumChips("Role", Config.DeviceConfig.Role.entries.filter { it.name != "UNRECOGNIZED" }, role) { role = it }
            EnumChips("Rebroadcast", Config.DeviceConfig.RebroadcastMode.entries.filter { it.name != "UNRECOGNIZED" }, rebroadcast) { rebroadcast = it }
            OutlinedTextField(nodeInfoSecs, { nodeInfoSecs = it.filter(Char::isDigit) }, label = { Text("Node info broadcast seconds") })
            Button(onClick = {
                val device = (snapshot.deviceConfig ?: Config.DeviceConfig()).copy(
                    role = role,
                    rebroadcast_mode = rebroadcast,
                    node_info_broadcast_secs = nodeInfoSecs.toIntOrNull() ?: 10800
                )
                scope.launch { report(onApplyConfig(Config(device = device)), "Device settings sent.") }
            }) { Text("Save device") }

            SectionTitle("LoRa")
            EnumChips("Region", Config.LoRaConfig.RegionCode.entries.filter { it.name != "UNRECOGNIZED" }, region) { region = it }
            EnumChips("Preset", Config.LoRaConfig.ModemPreset.entries.filter { it.name != "UNRECOGNIZED" }, preset) { preset = it }
            OutlinedTextField(hopLimit, { hopLimit = it.filter(Char::isDigit).take(1) }, label = { Text("Hop limit") })
            OutlinedTextField(txPower, { txPower = it.filter { ch -> ch.isDigit() || ch == '-' }.take(3) }, label = { Text("TX power dBm") })
            ToggleRow("Transmit enabled", txEnabled) { txEnabled = it }
            Button(onClick = {
                val lora = (snapshot.loraConfig ?: Config.LoRaConfig()).copy(
                    region = region,
                    modem_preset = preset,
                    use_preset = true,
                    hop_limit = hopLimit.toIntOrNull()?.coerceIn(1, 7) ?: 3,
                    tx_power = txPower.toIntOrNull() ?: 0,
                    tx_enabled = txEnabled
                )
                scope.launch { report(onApplyConfig(Config(lora = lora)), "LoRa settings sent.") }
            }) { Text("Save LoRa") }

            SectionTitle("Position")
            EnumChips("GPS", Config.PositionConfig.GpsMode.entries.filter { it.name != "UNRECOGNIZED" }, gpsMode) { gpsMode = it }
            OutlinedTextField(positionBroadcast, { positionBroadcast = it.filter(Char::isDigit) }, label = { Text("Position broadcast seconds") })
            ToggleRow("Smart position", smartPosition) { smartPosition = it }
            Text("Fixed position: ${if (snapshot.positionConfig?.fixed_position == true) "on" else "off"}")
            Button(onClick = {
                val position = (snapshot.positionConfig ?: Config.PositionConfig()).copy(
                    gps_mode = gpsMode,
                    position_broadcast_secs = positionBroadcast.toIntOrNull() ?: 900,
                    position_broadcast_smart_enabled = smartPosition
                )
                scope.launch { report(onApplyConfig(Config(position = position)), "Position settings sent.") }
            }) { Text("Save position") }
            Button(
                onClick = {
                    scope.launch {
                        if (!locationSharingOptIn) {
                            status = "Location sharing is off. Turn it on in About before sending this phone's position."
                        } else {
                            report(onSharePhoneLocation(), "Phone location sent to the radio.")
                        }
                    }
                },
                modifier = Modifier.testTag("share_phone_location")
            ) {
                Text("Share phone location")
            }
            if (!locationSharingOptIn) {
                Text("Shared position stays off until you opt in. Default shared precision is coarse, not exact GPS.")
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
            ToggleRow("Power saving", powerSaving) { powerSaving = it }
            OutlinedTextField(shutdownAfter, { shutdownAfter = it.filter(Char::isDigit) }, label = { Text("Battery shutdown seconds") })
            Button(onClick = {
                val power = (snapshot.powerConfig ?: Config.PowerConfig()).copy(
                    is_power_saving = powerSaving,
                    on_battery_shutdown_after_secs = shutdownAfter.toIntOrNull() ?: 0
                )
                scope.launch { report(onApplyConfig(Config(power = power)), "Power settings sent.") }
            }) { Text("Save power") }

            SectionTitle("Network")
            ToggleRow("Wi-Fi enabled", wifiEnabled) { wifiEnabled = it }
            OutlinedTextField(wifiSsid, { wifiSsid = it }, label = { Text("Wi-Fi SSID") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(wifiPsk, { wifiPsk = it }, label = { Text("Wi-Fi password") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(ntpServer, { ntpServer = it }, label = { Text("NTP server") }, modifier = Modifier.fillMaxWidth())
            Button(onClick = {
                val network = (snapshot.networkConfig ?: Config.NetworkConfig()).copy(
                    wifi_enabled = wifiEnabled,
                    wifi_ssid = wifiSsid,
                    wifi_psk = wifiPsk,
                    ntp_server = ntpServer
                )
                scope.launch { report(onApplyConfig(Config(network = network)), "Network settings sent.") }
            }) { Text("Save network") }

            SectionTitle("Display")
            OutlinedTextField(screenOn, { screenOn = it.filter(Char::isDigit) }, label = { Text("Screen on seconds") })
            EnumChips("Units", Config.DisplayConfig.DisplayUnits.entries.filter { it.name != "UNRECOGNIZED" }, units) { units = it }
            ToggleRow("Flip screen", flipScreen) { flipScreen = it }
            Button(onClick = {
                val display = (snapshot.displayConfig ?: Config.DisplayConfig()).copy(
                    screen_on_secs = screenOn.toIntOrNull() ?: 60,
                    flip_screen = flipScreen,
                    units = units
                )
                scope.launch { report(onApplyConfig(Config(display = display)), "Display settings sent.") }
            }) { Text("Save display") }

            SectionTitle("Bluetooth")
            ToggleRow("Bluetooth enabled", bluetoothEnabled) { bluetoothEnabled = it }
            EnumChips("Pairing", Config.BluetoothConfig.PairingMode.entries.filter { it.name != "UNRECOGNIZED" }, pairingMode) { pairingMode = it }
            OutlinedTextField(fixedPin, { fixedPin = it.filter(Char::isDigit).take(6) }, label = { Text("Fixed PIN") })
            Button(onClick = {
                val bluetooth = (snapshot.bluetoothConfig ?: Config.BluetoothConfig()).copy(
                    enabled = bluetoothEnabled,
                    mode = pairingMode,
                    fixed_pin = fixedPin.toIntOrNull() ?: 123456
                )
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
            ToggleRow("Managed mode", managed) { managed = it }
            ToggleRow("Admin channel", adminChannel) { adminChannel = it }
            snapshot.securityConfig?.admin_key.orEmpty().forEachIndexed { index, key ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Admin key ${index + 1}: ${Base64.encodeToString(key.toByteArray(), Base64.NO_WRAP)}", modifier = Modifier.weight(1f))
                    TextButton(onClick = {
                        val remaining = snapshot.securityConfig?.admin_key.orEmpty().filterIndexed { i, _ -> i != index }
                        val security = (snapshot.securityConfig ?: Config.SecurityConfig()).copy(admin_key = remaining)
                        scope.launch { report(onApplyConfig(Config(security = security)), "Admin key removed.") }
                    }) { Text("Remove") }
                }
            }
            OutlinedTextField(adminKeyDraft, { adminKeyDraft = it }, label = { Text("Add admin key (Base64)") }, modifier = Modifier.fillMaxWidth())
            Button(onClick = {
                val decoded = runCatching { Base64.decode(adminKeyDraft.trim(), Base64.DEFAULT) }.getOrNull()
                if (decoded != null && decoded.isNotEmpty()) {
                    val security = (snapshot.securityConfig ?: Config.SecurityConfig()).copy(
                        admin_key = snapshot.securityConfig?.admin_key.orEmpty() + okio.ByteString.of(*decoded),
                        is_managed = managed,
                        admin_channel_enabled = adminChannel
                    )
                    scope.launch { report(onApplyConfig(Config(security = security)), "Admin key added.") }
                }
            }) { Text("Add admin key") }
            Button(onClick = {
                val security = (snapshot.securityConfig ?: Config.SecurityConfig()).copy(
                    is_managed = managed,
                    admin_channel_enabled = adminChannel
                )
                scope.launch { report(onApplyConfig(Config(security = security)), "Security settings sent.") }
            }) { Text("Save security") }

            SectionTitle("Modules")
            OutlinedTextField(deviceInterval, { deviceInterval = it.filter(Char::isDigit) }, label = { Text("Device telemetry seconds") })
            OutlinedTextField(envInterval, { envInterval = it.filter(Char::isDigit) }, label = { Text("Environment telemetry seconds") })
            Button(onClick = {
                val telemetry = (snapshot.telemetryConfig ?: ModuleConfig.TelemetryConfig()).copy(
                    device_update_interval = deviceInterval.toIntOrNull() ?: 900,
                    environment_update_interval = envInterval.toIntOrNull() ?: 900
                )
                scope.launch { report(onApplyModuleConfig(ModuleConfig(telemetry = telemetry)), "Telemetry settings sent.") }
            }) { Text("Save telemetry") }
            ToggleRow("MQTT enabled", mqttEnabled) { mqttEnabled = it }
            OutlinedTextField(mqttAddress, { mqttAddress = it }, label = { Text("MQTT address") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(mqttUser, { mqttUser = it }, label = { Text("MQTT username") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(mqttPassword, { mqttPassword = it }, label = { Text("MQTT password") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(mqttRoot, { mqttRoot = it }, label = { Text("MQTT root topic") }, modifier = Modifier.fillMaxWidth())
            Button(onClick = {
                val mqtt = (snapshot.mqttConfig ?: ModuleConfig.MQTTConfig()).copy(
                    enabled = mqttEnabled,
                    address = mqttAddress,
                    username = mqttUser,
                    password = mqttPassword,
                    root = mqttRoot
                )
                scope.launch { report(onApplyModuleConfig(ModuleConfig(mqtt = mqtt)), "MQTT settings sent.") }
            }) { Text("Save MQTT") }
            ModuleToggle("Neighbor info", snapshot.neighborInfoConfig?.enabled == true) { enabled ->
                onApplyModuleConfig(ModuleConfig(neighbor_info = (snapshot.neighborInfoConfig ?: ModuleConfig.NeighborInfoConfig()).copy(enabled = enabled)))
            }
            ModuleToggle("Canned messages", snapshot.cannedMessageConfig?.enabled == true) { enabled ->
                onApplyModuleConfig(ModuleConfig(canned_message = (snapshot.cannedMessageConfig ?: ModuleConfig.CannedMessageConfig()).copy(enabled = enabled)))
            }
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
        HorizonAlertDialog(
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> EnumChips(label: String, values: List<T>, selected: T, onSelect: (T) -> Unit) {
    Text(label)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        values.forEach { value ->
            FilterChip(
                selected = value == selected,
                onClick = { onSelect(value) },
                label = { Text(value.toString()) }
            )
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ModuleToggle(
    label: String,
    checked: Boolean,
    onSave: suspend (Boolean) -> Boolean
) {
    val scope = rememberCoroutineScope()
    var enabled by remember(checked) { mutableStateOf(checked) }
    ToggleRow(label, enabled) { next ->
        enabled = next
        scope.launch { onSave(next) }
    }
}
