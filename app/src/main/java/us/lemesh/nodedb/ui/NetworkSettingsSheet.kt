package us.lemesh.nodedb.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import us.lemesh.nodedb.network.LemMqttTransportKind
import us.lemesh.nodedb.network.LemNetworkDefaults
import us.lemesh.nodedb.network.LemNetworkUiState
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NetworkSettingsSheet(
    state: LemNetworkUiState,
    onDismiss: () -> Unit,
    onSaveCredentials: (String, String) -> Unit,
    onTestConnection: (String, String) -> Unit,
    onSignOut: () -> Unit,
    onToggleMeshUplink: (Boolean) -> Unit,
    onToggleCoverage: (Boolean) -> Unit,
    onToggleTraceroute: (Boolean) -> Unit,
    onToggleNeighbors: (Boolean) -> Unit,
    onToggleStatus: (Boolean) -> Unit,
    onToggleSubscribe: (Boolean) -> Unit,
    onSelectTransport: (LemMqttTransportKind) -> Unit,
    onUpdateCustomNetwork: (host: String, topicRoot: String, apiBase: String, label: String) -> Unit
) {
    val palette = LocalTacticalPalette.current
    var username by remember { mutableStateOf(state.username) }
    var password by remember { mutableStateOf("") }
    var host by remember { mutableStateOf(state.prefs.mqttHost) }
    var topicRoot by remember { mutableStateOf(state.prefs.topicRoot) }
    var apiBase by remember { mutableStateOf(state.prefs.apiBaseUrl) }
    var label by remember { mutableStateOf(state.prefs.customNetworkLabel) }

    HorizonModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier
            .statusBarsPadding()
            .testTag("network_settings_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Lake Effect Mesh network", fontWeight = FontWeight.Bold, color = palette.textPrimary)
            Text(
                "Sign in with the MQTT username and password issued for you. Credentials stay encrypted on this phone.",
                color = palette.textSecondary
            )
            Text("Status: ${state.status.label}", modifier = Modifier.testTag("network_status_label"))
            state.lastError?.let { Text(it, color = palette.textSecondary, modifier = Modifier.testTag("network_error")) }
            state.lastTestResult?.let { Text(it, color = palette.textSecondary, modifier = Modifier.testTag("network_test_result")) }

            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("MQTT username") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("network_username")
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("MQTT password") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth().testTag("network_password")
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onSaveCredentials(username, password) },
                    modifier = Modifier.testTag("network_save_credentials")
                ) { Text(if (state.hasCredentials) "Update login" else "Save login") }
                OutlinedButton(
                    onClick = { onTestConnection(username, password) },
                    modifier = Modifier.testTag("network_test_connection")
                ) { Text("Test connection") }
            }
            if (state.hasCredentials) {
                TextButton(onClick = onSignOut, modifier = Modifier.testTag("network_sign_out")) {
                    Text("Sign out")
                }
            }

            Text("Connection", fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = state.prefs.transport == LemMqttTransportKind.TLS_8883,
                    onClick = { onSelectTransport(LemMqttTransportKind.TLS_8883) },
                    label = { Text("TLS 8883") }
                )
                FilterChip(
                    selected = state.prefs.transport == LemMqttTransportKind.WSS_8084,
                    onClick = { onSelectTransport(LemMqttTransportKind.WSS_8084) },
                    label = { Text("WSS 8084") }
                )
            }
            Text("Broker ${state.prefs.mqttHost} · CA ${LemNetworkDefaults.CA_NAME}", color = palette.textSecondary)

            Text("Share with the network (off until you opt in)", fontWeight = FontWeight.SemiBold)
            ToggleRow("Uplink mesh packets heard over BLE", state.prefs.meshUplinkEnabled, onToggleMeshUplink, "toggle_mesh_uplink")
            ToggleRow("Coverage points from drive tests / listening", state.prefs.coverageUploadEnabled, onToggleCoverage, "toggle_coverage_upload")
            ToggleRow("Traceroute results", state.prefs.tracerouteUploadEnabled, onToggleTraceroute, "toggle_traceroute_upload")
            ToggleRow("Neighbor info", state.prefs.neighborsUploadEnabled, onToggleNeighbors, "toggle_neighbors_upload")
            ToggleRow("Radio status", state.prefs.statusUploadEnabled, onToggleStatus, "toggle_status_upload")
            ToggleRow("Subscribe to live Erie mesh traffic", state.prefs.subscribeNetworkEnabled, onToggleSubscribe, "toggle_subscribe_network")

            Text("Other networks", fontWeight = FontWeight.SemiBold)
            OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Network name") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("MQTT host") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = topicRoot, onValueChange = { topicRoot = it }, label = { Text("MQTT topic root") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = apiBase, onValueChange = { apiBase = it }, label = { Text("API base URL") }, modifier = Modifier.fillMaxWidth())
            OutlinedButton(
                onClick = { onUpdateCustomNetwork(host, topicRoot, apiBase, label) },
                modifier = Modifier.testTag("network_save_custom")
            ) { Text("Save network endpoints") }
            Text(
                "Queue ${state.queueSize} · cadence ${state.cadenceReason} · API ${state.apiSource}",
                color = palette.textSecondary
            )
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onToggle: (Boolean) -> Unit, tag: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, modifier = Modifier.weight(1f).padding(end = 8.dp))
        Switch(checked = checked, onCheckedChange = onToggle, modifier = Modifier.testTag(tag))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NetworkCredentialPrompt(
    onSave: (String, String) -> Unit,
    onSkip: () -> Unit
) {
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    HorizonModalBottomSheet(onDismissRequest = onSkip, modifier = Modifier.testTag("network_credential_prompt")) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Lake Effect Mesh account", fontWeight = FontWeight.Bold)
            Text("Enter the MQTT username and password issued for you. You can skip and add them later in Network settings.")
            OutlinedTextField(username, { username = it }, label = { Text("MQTT username") }, modifier = Modifier.fillMaxWidth().testTag("prompt_username"))
            OutlinedTextField(
                password,
                { password = it },
                label = { Text("MQTT password") },
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth().testTag("prompt_password")
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onSave(username, password) }, modifier = Modifier.testTag("prompt_save")) { Text("Save") }
                TextButton(onClick = onSkip, modifier = Modifier.testTag("prompt_skip")) { Text("Not now") }
            }
        }
    }
}
