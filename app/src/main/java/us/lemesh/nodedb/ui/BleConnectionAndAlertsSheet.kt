package us.lemesh.nodedb.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.BleAlertPreferences
import us.lemesh.nodedb.data.BleConnectionStatus
import us.lemesh.nodedb.data.BleReconnectPhase
import us.lemesh.nodedb.data.BleSyncUiState
import us.lemesh.nodedb.data.DiscoveredMeshtasticDevice
import us.lemesh.nodedb.data.FavoriteWatchdogConfig
import us.lemesh.nodedb.data.LiveTelemetryUpdate
import us.lemesh.nodedb.data.MeshGeoUtils
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.MeshtasticBleRepository
import us.lemesh.nodedb.data.PersistentNotificationConfig
import us.lemesh.nodedb.data.SurveyTrailState
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.tnum
import java.util.Locale

data class FavoriteWatchdogActions(
    val onSetEnabled: (Boolean) -> Unit = {},
    val onSetOverdueMinutes: (Int) -> Unit = {},
    val onSetLowVoltageEnabled: (Boolean) -> Unit = {},
    val onSetLowPackVoltageVolts: (Float) -> Unit = {},
    val onSetHighChUtilEnabled: (Boolean) -> Unit = {},
    val onSetLowBatteryEnabled: (Boolean) -> Unit = {},
    val onSetLowBatteryPercent: (Int) -> Unit = {},
    val onSetTemperatureEnabled: (Boolean) -> Unit = {}
)

private sealed interface BleActionPendingPermission {
    data object Scan : BleActionPendingPermission
    data object ReconnectSaved : BleActionPendingPermission
    data class Connect(val device: DiscoveredMeshtasticDevice) : BleActionPendingPermission
}

/**
 * Isolated two-section BLE Radio Link & Notifications sheet content opened from the
 * top-bar `BLE: <node>` status badge:
 * - Section 1: Radio Link & BLE Scanner (callsign, !hex, FW, battery, RSSI, Auto-Reconnect, Disconnect, scan)
 * - Section 2: BLE Notifications & Priority Alerts (Mute Alerts, lock-screen banner, disconnect presets, watchdog)
 */
@Composable
internal fun BleConnectionAndAlertsContent(
    bleState: BleSyncUiState,
    myRadioNode: MeshNode?,
    actions: BleSyncActions,
    onCenterDone: () -> Unit,
    notificationConfig: PersistentNotificationConfig = PersistentNotificationConfig(),
    notificationActions: NotificationSettingsActions = NotificationSettingsActions(),
    surveyTrailState: SurveyTrailState = SurveyTrailState(),
    bleAlertPrefs: BleAlertPreferences = BleAlertPreferences(),
    bleAlertActions: BleAlertSettingsActions = BleAlertSettingsActions(),
    favoriteWatchdogConfig: FavoriteWatchdogConfig = FavoriteWatchdogConfig(),
    favoriteWatchdogActions: FavoriteWatchdogActions = FavoriteWatchdogActions(),
    onOpenPacketFirehose: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val palette = LocalTacticalPalette.current
    var pendingAction by remember { mutableStateOf<BleActionPendingPermission?>(null) }
    var permissionDeniedNote by remember { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val bleGranted = MeshtasticBleRepository.hasBlePermissions(context) ||
            (grants.isNotEmpty() && MeshtasticBleRepository.requiredBlePermissions().all { grants[it] == true })
        val queued = pendingAction
        pendingAction = null
        if (bleGranted) {
            permissionDeniedNote = null
            when (queued) {
                BleActionPendingPermission.Scan -> actions.onStartScan()
                BleActionPendingPermission.ReconnectSaved -> actions.onReconnectSaved()
                is BleActionPendingPermission.Connect -> actions.onConnectDevice(queued.device)
                null -> Unit
            }
        } else {
            permissionDeniedNote = "Bluetooth permissions were denied. Allow Nearby Devices in Android Settings to connect to Meshtastic radios."
        }
    }

    fun runWithBlePermission(action: BleActionPendingPermission) {
        val bleOk = MeshtasticBleRepository.hasBlePermissions(context)
        val needNotificationPrompt = notificationConfig.enabled &&
            !MeshtasticBleRepository.hasNotificationPermission(context)
        if (bleOk && !needNotificationPrompt) {
            permissionDeniedNote = null
            when (action) {
                BleActionPendingPermission.Scan -> actions.onStartScan()
                BleActionPendingPermission.ReconnectSaved -> actions.onReconnectSaved()
                is BleActionPendingPermission.Connect -> actions.onConnectDevice(action.device)
            }
        } else {
            pendingAction = action
            permissionLauncher.launch(
                MeshtasticBleRepository.requiredBleAndNotificationPermissions(
                    includeNotifications = notificationConfig.enabled
                )
            )
        }
    }

    val statusAccent = when (bleState.status) {
        BleConnectionStatus.CONNECTED -> HorizonColors.snrStrong
        BleConnectionStatus.SYNCING, BleConnectionStatus.CONNECTING, BleConnectionStatus.SCANNING -> HorizonColors.accent
        BleConnectionStatus.RECONNECTING -> HorizonColors.snrMarginal
        BleConnectionStatus.OFFLINE -> palette.textSecondary
    }
    val statusIcon = when (bleState.status) {
        BleConnectionStatus.CONNECTED -> Icons.Default.BluetoothConnected
        BleConnectionStatus.SYNCING,
        BleConnectionStatus.CONNECTING,
        BleConnectionStatus.RECONNECTING,
        BleConnectionStatus.SCANNING -> Icons.Default.BluetoothSearching
        BleConnectionStatus.OFFLINE -> Icons.Default.Bluetooth
    }
    val activeShortName = bleState.connectedShortName
        ?.takeIf { it.isNotBlank() }
        ?: myRadioNode?.displayShortName?.takeIf { bleState.isActiveOrConnected && it.isNotBlank() }
    val statusHeadline = when (bleState.status) {
        BleConnectionStatus.CONNECTED -> if (!activeShortName.isNullOrBlank()) {
            "BLE: $activeShortName"
        } else {
            bleState.connectedDeviceName ?: "Connected"
        }
        BleConnectionStatus.SYNCING -> "Syncing NodeDB…"
        BleConnectionStatus.CONNECTING -> if (bleState.isPairing) {
            "Pairing with ${bleState.connectedDeviceName ?: "radio"} (confirm PIN)…"
        } else {
            "Connecting to ${bleState.connectedDeviceName ?: "radio"}…"
        }
        BleConnectionStatus.RECONNECTING -> when {
            !bleState.isBluetoothEnabled -> "Waiting for Bluetooth…"
            bleState.retryCountdownSeconds != null -> "Retrying in ${bleState.retryCountdownSeconds}s..."
            bleState.reconnectAttempt > 0 ->
                "Reconnecting (Attempt #${bleState.reconnectAttempt})…"
            else -> "Reconnecting to ${bleState.connectedDeviceName ?: bleState.savedRadio?.name ?: "saved radio"}…"
        }
        BleConnectionStatus.SCANNING -> "Scanning for Meshtastic radios…"
        BleConnectionStatus.OFFLINE -> "No Bluetooth radio connected"
    }
    val hexNodeId = bleState.myNodeNum?.let { LiveTelemetryUpdate.formatNodeNumAsHex(it) }
        ?: myRadioNode?.id?.takeIf { it.isNotBlank() }
    val statusSubtitle = when {
        bleState.status == BleConnectionStatus.RECONNECTING && !bleState.isBluetoothEnabled ->
            "Bluetooth disabled • Auto-resumes on enable"
        bleState.status == BleConnectionStatus.RECONNECTING &&
            bleState.retryCountdownSeconds != null &&
            bleState.reconnectAttempt > 0 -> {
            val phaseLabel = if (bleState.reconnectPhase != BleReconnectPhase.NONE) {
                bleState.reconnectPhase.label
            } else {
                "Auto-Reconnect"
            }
            "Attempt #${bleState.reconnectAttempt} • $phaseLabel • ${bleState.connectedDeviceName ?: bleState.savedRadio?.name ?: "Meshtastic"}"
        }
        bleState.status == BleConnectionStatus.RECONNECTING && !bleState.connectionReason.isNullOrBlank() ->
            bleState.connectionReason
        bleState.status == BleConnectionStatus.RECONNECTING && bleState.reconnectPhase != BleReconnectPhase.NONE ->
            "${bleState.reconnectPhase.label} • ${bleState.connectedDeviceName ?: bleState.savedRadio?.name ?: "Meshtastic"}"
        bleState.connectedAddress != null ->
            listOfNotNull(
                bleState.connectedDeviceName ?: "Meshtastic",
                hexNodeId,
                bleState.connectedAddress
            ).joinToString(" • ")
        else -> "Direct PhoneAPI GATT (MTU 512)"
    }

    val batteryPct = bleState.localBatteryPercent ?: myRadioNode?.deviceMetrics?.batteryLevel
    val fwText = bleState.firmwareVersion?.takeIf { it.isNotBlank() } ?: "—"
    val rssiValue = bleState.connectedRssiDbm ?: bleState.discoveredDevices
        .firstOrNull { it.address == bleState.connectedAddress }?.rssiDbm
    val rssiText = rssiValue?.let { "$it dBm" } ?: "—"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ble_sync_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // ═══════════════════════════════════════════════════════════════════════
        // SECTION 1: Radio Link & BLE Scanner
        // ═══════════════════════════════════════════════════════════════════════
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ble_section_radio_link"),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.ble_section_radio_link),
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.7.sp,
                color = palette.textSecondary
            )

            TacticalStatusCard(
                statusBarColor = statusAccent,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(statusAccent.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = statusIcon,
                                    contentDescription = null,
                                    tint = statusAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = statusHeadline,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = if (bleState.status == BleConnectionStatus.OFFLINE) {
                                        palette.textPrimary
                                    } else {
                                        statusAccent
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag(
                                        if (bleState.retryCountdownSeconds != null) {
                                            "ble_retry_countdown_text"
                                        } else {
                                            "ble_status_headline"
                                        }
                                    )
                                )
                                Text(
                                    text = statusSubtitle,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    color = palette.textSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (bleState.isActiveOrConnected && bleState.status != BleConnectionStatus.RECONNECTING) {
                            Spacer(modifier = Modifier.width(8.dp))
                            val isConnected = bleState.status == BleConnectionStatus.CONNECTED
                            Button(
                                onClick = actions.onDisconnect,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = HorizonColors.snrWeak,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("ble_disconnect_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.LinkOff,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(
                                        if (isConnected) R.string.live_sync_disconnect else R.string.action_cancel
                                    ),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }

                    // Live Radio Health Strip: Firmware / Battery / BLE RSSI
                    if (bleState.isActiveOrConnected || hexNodeId != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.level2MetricWell)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("ble_radio_vitals_strip"),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BleVitalsCell(
                                label = "ID",
                                value = hexNodeId ?: "—",
                                accent = HorizonColors.accent,
                                modifier = Modifier.weight(1f)
                            )
                            BleVitalsCell(
                                label = "Firmware",
                                value = fwText,
                                accent = palette.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            BleVitalsCell(
                                label = "Battery",
                                value = batteryPct?.let { "$it%" } ?: "—",
                                accent = when {
                                    batteryPct == null -> palette.textSecondary
                                    batteryPct > 35 -> HorizonColors.snrStrong
                                    batteryPct > 15 -> HorizonColors.snrMarginal
                                    else -> HorizonColors.snrWeak
                                },
                                modifier = Modifier.weight(0.85f)
                            )
                            BleVitalsCell(
                                label = "BLE RSSI",
                                value = rssiText,
                                accent = when {
                                    rssiValue == null -> palette.textSecondary
                                    rssiValue >= -70 -> HorizonColors.snrStrong
                                    rssiValue >= -85 -> HorizonColors.snrMarginal
                                    else -> HorizonColors.snrWeak
                                },
                                modifier = Modifier.weight(0.95f)
                            )
                        }
                        Text(
                            text = us.lemesh.nodedb.data.FirmwareUpdateGuidance.guidance(bleState.firmwareVersion),
                            color = palette.textSecondary,
                            modifier = Modifier.testTag("firmware_update_guidance")
                        )
                    }

                    // Auto-Reconnect switch row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.level2MetricWell)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.ble_auto_reconnect_label),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textPrimary
                            )
                            Text(
                                text = stringResource(R.string.ble_auto_reconnect_sub),
                                fontSize = 12.sp,
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Switch(
                            checked = bleState.shouldAutoReconnect,
                            onCheckedChange = actions.onSetAutoReconnectEnabled,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = HorizonColors.onAccent,
                                checkedTrackColor = HorizonColors.snrStrong,
                                uncheckedThumbColor = palette.textSecondary,
                                uncheckedTrackColor = palette.level1CardSurface
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("ble_auto_reconnect_switch")
                        )
                    }

                    if (onOpenPacketFirehose != null) {
                        OutlinedButton(
                            onClick = onOpenPacketFirehose,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, HorizonColors.accent.copy(alpha = 0.75f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = palette.level2MetricWell,
                                contentColor = HorizonColors.accent
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("ble_open_packet_firehose_button")
                        ) {
                            Text(
                                text = stringResource(R.string.ble_open_packet_firehose),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Sync & Packet Telemetry Counters
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.level2MetricWell)
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("ble_telemetry_counters"),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        BleVitalsCell(
                            label = "Nodes synced",
                            value = bleState.nodesSyncedCount.toString(),
                            accent = HorizonColors.snrStrong,
                            modifier = Modifier.weight(1f)
                        )
                        BleVitalsCell(
                            label = "Packets received",
                            value = bleState.packetsReceivedCount.toString(),
                            accent = HorizonColors.accent,
                            modifier = Modifier.weight(1f)
                        )
                        val ageText = bleState.lastPacketEpochSeconds?.let {
                            MeshGeoUtils.formatRelativeTime(it)
                        } ?: "—"
                        BleVitalsCell(
                            label = "Last packet age",
                            value = ageText,
                            accent = palette.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (bleState.status == BleConnectionStatus.RECONNECTING) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = actions.onRetryNow,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = HorizonColors.snrMarginal,
                                    contentColor = HorizonColors.onAccent
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("ble_retry_now_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.notif_action_retry_now),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    maxLines = 1
                                )
                            }
                            Button(
                                onClick = actions.onDisconnect,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = HorizonColors.snrWeak,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("ble_disconnect_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.LinkOff,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.action_cancel),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    if (bleState.status == BleConnectionStatus.CONNECTED || bleState.status == BleConnectionStatus.SYNCING) {
                        val hasGps = myRadioNode?.hasValidGps == true
                        OutlinedButton(
                            onClick = {
                                actions.onCenterOnMyRadio()
                                onCenterDone()
                            },
                            enabled = hasGps,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                1.dp,
                                if (hasGps) HorizonColors.snrStrong.copy(alpha = 0.75f) else palette.cardBorder
                            ),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (hasGps) HorizonColors.snrStrong.copy(alpha = 0.12f) else palette.level1CardSurface,
                                contentColor = if (hasGps) HorizonColors.snrStrong else palette.textMuted,
                                disabledContentColor = palette.textMuted
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("ble_center_my_radio_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.MyLocation,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (hasGps) {
                                    stringResource(R.string.ble_center_on_my_radio)
                                } else {
                                    "Center on My Radio (awaiting GPS fix)"
                                },
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            val activeError = permissionDeniedNote ?: bleState.lastError
            if (activeError != null) {
                RfFloatingErrorBanner(
                    message = activeError,
                    onDismiss = {
                        permissionDeniedNote = null
                        actions.onDismissError()
                    }
                )
            }

            bleState.connectionReason?.takeIf { it.isNotBlank() }?.let { reason ->
                Text(
                    text = reason,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    color = palette.textSecondary,
                    modifier = Modifier.testTag("ble_connection_reason")
                )
            }

            if (bleState.bleEventLog.isNotEmpty()) {
                var showBleLog by remember { mutableStateOf(false) }
                TextButton(
                    onClick = { showBleLog = !showBleLog },
                    modifier = Modifier.testTag("ble_event_log_toggle")
                ) {
                    Text(if (showBleLog) "Hide BLE event log" else "Show BLE event log")
                }
                if (showBleLog) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ble_event_log"),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        bleState.bleEventLog.takeLast(24).forEach { line ->
                            Text(
                                text = line,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = palette.textSecondary
                            )
                        }
                    }
                }
            }

            val savedRadio = bleState.savedRadio
            if (savedRadio != null && !bleState.isActiveOrConnected) {
                Surface(
                    color = palette.level1CardSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        palette.cardBorderWidth,
                        if (bleState.autoConnectTimedOut) HorizonColors.snrMarginal.copy(alpha = 0.65f) else palette.cardBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ble_saved_radio_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "REMEMBERED RADIO",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = HorizonColors.accent
                                )
                                Text(
                                    text = buildString {
                                        append(savedRadio.name)
                                        savedRadio.shortName?.takeIf { it.isNotBlank() }?.let {
                                            append(" ($it)")
                                        }
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = savedRadio.address,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    color = palette.textSecondary
                                )
                            }
                            IconButton(
                                onClick = actions.onForgetSaved,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("ble_forget_saved_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = stringResource(R.string.ble_forget_saved),
                                    tint = palette.textSecondary
                                )
                            }
                        }

                        if (bleState.autoConnectTimedOut) {
                            Text(
                                text = "Radio wasn't in range during launch auto-connect. Tap Reconnect once powered on nearby.",
                                style = MaterialTheme.typography.bodySmall,
                                fontSize = 12.sp,
                                color = HorizonColors.snrMarginal
                            )
                        }

                        Button(
                            onClick = { runWithBlePermission(BleActionPendingPermission.ReconnectSaved) },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = HorizonColors.snrStrong,
                                contentColor = HorizonColors.onAccent
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("ble_reconnect_saved_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.ble_reconnect_saved),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Button(
                onClick = {
                    if (bleState.isScanning) {
                        actions.onStopScan()
                    } else {
                        runWithBlePermission(BleActionPendingPermission.Scan)
                    }
                },
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (bleState.isScanning) palette.level2MetricWell else HorizonColors.accent,
                    contentColor = if (bleState.isScanning) HorizonColors.accent else HorizonColors.onAccent
                ),
                border = if (bleState.isScanning) BorderStroke(1.dp, HorizonColors.accent.copy(alpha = 0.7f)) else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("ble_scan_button")
            ) {
                if (bleState.isScanning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = HorizonColors.accent
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.ble_stop_scan),
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.BluetoothSearching,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.ble_scan_nodes),
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (bleState.discoveredDevices.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ble_discovered_list"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "NEARBY MESHTASTIC RADIOS (${bleState.discoveredDevices.size})",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textSecondary
                    )
                    bleState.discoveredDevices.forEach { device ->
                        val isThisConnected = bleState.isActiveOrConnected && bleState.connectedAddress == device.address
                        BleDiscoveredDeviceCard(
                            device = device,
                            isConnected = isThisConnected,
                            onConnectClick = {
                                if (isThisConnected) {
                                    actions.onDisconnect()
                                } else {
                                    runWithBlePermission(BleActionPendingPermission.Connect(device))
                                }
                            }
                        )
                    }
                }
            } else if (!bleState.isScanning && !bleState.isActiveOrConnected) {
                Text(
                    text = "Tap \"Scan for Nodes\" to discover nearby Meshtastic radios advertising BLE service 6ba1b218.",
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 12.sp,
                    color = palette.textMuted
                )
            }
        }

        HorizontalDivider(color = palette.cardBorder.copy(alpha = 0.7f))

        // ═══════════════════════════════════════════════════════════════════════
        // SECTION 2: BLE Notifications & Priority Alerts
        // ═══════════════════════════════════════════════════════════════════════
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ble_section_alerts"),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.ble_section_alerts),
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.7.sp,
                color = palette.textSecondary
            )

            // 1-Tap Global Mute Alerts Card
            TacticalStatusCard(
                statusBarColor = if (bleAlertPrefs.muteAllAlerts) HorizonColors.snrWeak else HorizonColors.snrStrong,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ble_mute_all_alerts_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.NotificationsOff,
                        contentDescription = null,
                        tint = if (bleAlertPrefs.muteAllAlerts) HorizonColors.snrWeak else palette.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.ble_mute_alerts_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary
                        )
                        Text(
                            text = stringResource(R.string.ble_mute_alerts_sub),
                            fontSize = 12.sp,
                            color = palette.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Switch(
                        checked = bleAlertPrefs.muteAllAlerts,
                        onCheckedChange = bleAlertActions.onSetMuteAllAlerts,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = HorizonColors.snrWeak,
                            uncheckedThumbColor = palette.textSecondary,
                            uncheckedTrackColor = palette.level2MetricWell
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("ble_mute_all_alerts_switch")
                    )
                }
            }

            Surface(
                color = palette.level1CardSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(
                    width = palette.cardBorderWidth,
                    color = if (bleAlertPrefs.messageNotificationsEnabled && !bleAlertPrefs.muteAllAlerts) {
                        HorizonColors.accent.copy(alpha = 0.55f)
                    } else {
                        palette.cardBorder
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ble_message_notifs_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.NotificationsActive,
                        contentDescription = null,
                        tint = if (bleAlertPrefs.messageNotificationsEnabled && !bleAlertPrefs.muteAllAlerts) {
                            HorizonColors.accent
                        } else {
                            palette.textSecondary
                        },
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.ble_message_notifs_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary
                        )
                        Text(
                            text = stringResource(R.string.ble_message_notifs_sub),
                            fontSize = 12.sp,
                            color = palette.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Switch(
                        checked = bleAlertPrefs.messageNotificationsEnabled,
                        enabled = !bleAlertPrefs.muteAllAlerts,
                        onCheckedChange = bleAlertActions.onSetMessageNotificationsEnabled,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = HorizonColors.onAccent,
                            checkedTrackColor = HorizonColors.accent,
                            uncheckedThumbColor = palette.textSecondary,
                            uncheckedTrackColor = palette.level2MetricWell
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("ble_message_notifs_switch")
                    )
                }
            }

            StatusBarNotificationSettingsCard(
                config = notificationConfig,
                actions = notificationActions,
                surveyTrailState = surveyTrailState
            )

            BleDisconnectAlertsCard(
                prefs = bleAlertPrefs,
                actions = bleAlertActions
            )

            FavoriteWatchdogSettingsCard(
                config = favoriteWatchdogConfig,
                actions = favoriteWatchdogActions
            )
        }

        Text(
            text = "Non-destructive BLE sync: downloads your radio's NodeDB and streams live positions, SNR/RSSI, battery, and environment metrics while preserving custom site names, notes, AGL overrides, and manual sites.",
            style = MaterialTheme.typography.bodySmall,
            fontSize = 12.sp,
            color = palette.textMuted
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FavoriteWatchdogSettingsCard(
    config: FavoriteWatchdogConfig,
    actions: FavoriteWatchdogActions,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    TacticalStatusCard(
        statusBarColor = if (config.enabled) HorizonColors.snrMarginal else palette.textMuted,
        modifier = modifier
            .fillMaxWidth()
            .testTag("favorite_watchdog_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(
                            if (config.enabled) HorizonColors.snrMarginal.copy(alpha = 0.18f) else palette.level2MetricWell
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = if (config.enabled) HorizonColors.snrMarginal else palette.textMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.watchdog_card_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary
                    )
                    Text(
                        text = stringResource(R.string.watchdog_card_sub),
                        fontSize = 12.sp,
                        color = palette.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Switch(
                    checked = config.enabled,
                    onCheckedChange = actions.onSetEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = HorizonColors.onAccent,
                        checkedTrackColor = HorizonColors.snrMarginal,
                        uncheckedThumbColor = palette.textSecondary,
                        uncheckedTrackColor = palette.level2MetricWell
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("watchdog_enabled_switch")
                )
            }

            AnimatedVisibility(visible = config.enabled) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.watchdog_overdue_label),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FavoriteWatchdogConfig.OVERDUE_PRESETS_MINUTES.forEach { mins ->
                            val selected = config.overdueCheckInMinutes == mins
                            val chipLabel = if (mins >= 60) "${mins / 60}h" else "${mins}m"
                            FilterChip(
                                selected = selected,
                                onClick = { actions.onSetOverdueMinutes(mins) },
                                label = {
                                    Text(
                                        text = chipLabel,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = palette.level2MetricWell,
                                    labelColor = palette.textSecondary,
                                    selectedContainerColor = HorizonColors.snrMarginal.copy(alpha = 0.22f),
                                    selectedLabelColor = HorizonColors.snrMarginal
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("watchdog_overdue_$chipLabel")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.level2MetricWell)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.watchdog_low_voltage_label),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = config.lowVoltageAlertEnabled,
                            onCheckedChange = actions.onSetLowVoltageEnabled,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = HorizonColors.onAccent,
                                checkedTrackColor = HorizonColors.snrMarginal,
                                uncheckedThumbColor = palette.textSecondary,
                                uncheckedTrackColor = palette.level1CardSurface
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("watchdog_low_voltage_switch")
                        )
                    }

                    if (config.lowVoltageAlertEnabled) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            FavoriteWatchdogConfig.LOW_VOLTAGE_PRESETS.forEach { volts ->
                                val selected = kotlin.math.abs(config.lowPackVoltageVolts - volts) < 0.02f
                                val voltsText = String.format(Locale.US, "%.2fV", volts)
                                val tagSuffix = (volts * 100f).toInt()
                                FilterChip(
                                    selected = selected,
                                    onClick = { actions.onSetLowPackVoltageVolts(volts) },
                                    label = {
                                        Text(
                                            text = voltsText,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 12.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = palette.level2MetricWell,
                                        labelColor = palette.textSecondary,
                                        selectedContainerColor = HorizonColors.snrMarginal.copy(alpha = 0.22f),
                                        selectedLabelColor = HorizonColors.snrMarginal
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("watchdog_voltage_$tagSuffix")
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.level2MetricWell)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.watchdog_high_chutil_label),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = config.highChUtilAlertEnabled,
                            onCheckedChange = actions.onSetHighChUtilEnabled,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = HorizonColors.snrWeak,
                                uncheckedThumbColor = palette.textSecondary,
                                uncheckedTrackColor = palette.level1CardSurface
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("watchdog_high_chutil_switch")
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.level2MetricWell)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Low battery alert (${config.lowBatteryPercent}%)",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = config.lowBatteryAlertEnabled,
                            onCheckedChange = actions.onSetLowBatteryEnabled,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("watchdog_low_battery_switch")
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FavoriteWatchdogConfig.LOW_BATTERY_PRESETS.forEach { pct ->
                            FilterChip(
                                selected = config.lowBatteryPercent == pct,
                                onClick = { actions.onSetLowBatteryPercent(pct) },
                                label = { Text("$pct%") },
                                modifier = Modifier.testTag("watchdog_battery_$pct")
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.level2MetricWell)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Temperature alerts (${config.lowTempCelsius.toInt()}°C to ${config.highTempCelsius.toInt()}°C)",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = config.temperatureAlertEnabled,
                            onCheckedChange = actions.onSetTemperatureEnabled,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("watchdog_temp_switch")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BleVitalsCell(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = value,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            style = MaterialTheme.typography.labelMedium.tnum(),
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 12.sp,
            color = palette.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun BleDiscoveredDeviceCard(
    device: DiscoveredMeshtasticDevice,
    isConnected: Boolean,
    onConnectClick: () -> Unit
) {
    val palette = LocalTacticalPalette.current
    Surface(
        color = palette.level1CardSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            palette.cardBorderWidth,
            if (isConnected) HorizonColors.snrStrong.copy(alpha = 0.7f) else palette.cardBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ble_device_row_${device.address}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BleSignalBarsIndicator(
                    bars = device.signalBars,
                    rssiDbm = device.rssiDbm
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = device.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${device.address} • ${device.rssiDbm} dBm",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = onConnectClick,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isConnected) HorizonColors.snrWeak else HorizonColors.snrStrong,
                    contentColor = if (isConnected) Color.White else HorizonColors.onAccent
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("ble_connect_${device.address}")
            ) {
                Text(
                    text = if (isConnected) {
                        stringResource(R.string.live_sync_disconnect)
                    } else {
                        stringResource(R.string.live_sync_connect)
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
            }
        }
    }
}
