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
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.BleAlertPreferences
import us.lemesh.nodedb.data.BleAlertPreset
import us.lemesh.nodedb.data.BleConnectionStatus
import us.lemesh.nodedb.data.BleReconnectPhase
import us.lemesh.nodedb.data.BleSyncUiState
import us.lemesh.nodedb.data.DiscoveredMeshtasticDevice
import us.lemesh.nodedb.data.FavoriteWatchdogConfig
import us.lemesh.nodedb.data.MeshGeoUtils
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.MeshtasticBleRepository
import us.lemesh.nodedb.data.PersistentNotificationConfig
import us.lemesh.nodedb.data.SurveyTrailState
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette

private val DisconnectCrimson = androidx.compose.ui.graphics.Color(0xFFB91C1C)

data class BleSyncActions(
    val onStartScan: () -> Unit = {},
    val onStopScan: () -> Unit = {},
    val onConnectDevice: (DiscoveredMeshtasticDevice) -> Unit = {},
    val onReconnectSaved: () -> Unit = {},
    val onRetryNow: () -> Unit = {},
    val onDisconnect: () -> Unit = {},
    val onForgetSaved: () -> Unit = {},
    val onDismissError: () -> Unit = {},
    val onCenterOnMyRadio: () -> Unit = {},
    val onSetAutoReconnectEnabled: (Boolean) -> Unit = {}
)

data class BleAlertSettingsActions(
    val onApplyPreset: (BleAlertPreset) -> Unit = {},
    val onSetBannerEnabled: (Boolean) -> Unit = {},
    val onSetSoundEnabled: (Boolean) -> Unit = {},
    val onSetVibrationEnabled: (Boolean) -> Unit = {},
    val onSetMuteAllAlerts: (Boolean) -> Unit = {},
    val onSetMessageNotificationsEnabled: (Boolean) -> Unit = {}
)

data class NotificationSettingsActions(
    val onSetEnabled: (Boolean) -> Unit = {},
    val onSetActiveWindowMinutes: (Int) -> Unit = {},
    val onSetShowLocalBattery: (Boolean) -> Unit = {},
    val onSetShowLocalEnvironment: (Boolean) -> Unit = {},
    val onSetShowPacketRate: (Boolean) -> Unit = {},
    val onSetShowLastHeardNode: (Boolean) -> Unit = {},
    val onSetShowNoiseFloor: (Boolean) -> Unit = {},
    val onToggleSurveyTrail: () -> Unit = {},
    val onClearSurveyTrail: () -> Unit = {}
)

private sealed interface PendingBlePermissionAction {
    data object Scan : PendingBlePermissionAction
    data object ReconnectSaved : PendingBlePermissionAction
    data class Connect(val device: DiscoveredMeshtasticDevice) : PendingBlePermissionAction
}

@Composable
internal fun BleRadioSyncSection(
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
    BleConnectionAndAlertsContent(
        bleState = bleState,
        myRadioNode = myRadioNode,
        actions = actions,
        onCenterDone = onCenterDone,
        notificationConfig = notificationConfig,
        notificationActions = notificationActions,
        surveyTrailState = surveyTrailState,
        bleAlertPrefs = bleAlertPrefs,
        bleAlertActions = bleAlertActions,
        favoriteWatchdogConfig = favoriteWatchdogConfig,
        favoriteWatchdogActions = favoriteWatchdogActions,
        onOpenPacketFirehose = onOpenPacketFirehose
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BleDisconnectAlertsCard(
    prefs: BleAlertPreferences,
    actions: BleAlertSettingsActions,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    val activePreset = prefs.activePreset
    val cardAccent = if (prefs.disconnectBannerEnabled) HorizonColors.snrMarginal else palette.textMuted

    Surface(
        color = palette.level1CardSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = palette.cardBorderWidth,
            color = if (prefs.disconnectBannerEnabled) HorizonColors.snrWeak.copy(alpha = 0.55f) else palette.cardBorder
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("ble_disconnect_alerts_card")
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
                            if (prefs.disconnectBannerEnabled) {
                                HorizonColors.snrWeak.copy(alpha = 0.2f)
                            } else {
                                palette.level2MetricWell
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.NotificationsActive,
                        contentDescription = null,
                        tint = cardAccent,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.ble_disconnect_alerts_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary
                        )
                        if (prefs.muteAllAlerts) {
                            Surface(
                                color = HorizonColors.snrWeak.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(4.dp),
                                border = BorderStroke(
                                    1.dp,
                                    HorizonColors.snrWeak.copy(alpha = 0.6f)
                                )
                            ) {
                                Text(
                                    text = "MUTED",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = HorizonColors.snrWeak,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = stringResource(R.string.ble_disconnect_alerts_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 12.sp,
                        color = palette.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                BleAlertPreset.entries.forEach { preset ->
                    val selected = activePreset == preset
                    val labelRes = when (preset) {
                        BleAlertPreset.FULL_ALERT -> R.string.ble_alert_preset_full
                        BleAlertPreset.VIBRATE_ONLY -> R.string.ble_alert_preset_vibrate
                        BleAlertPreset.SILENT_BANNER -> R.string.ble_alert_preset_silent
                        BleAlertPreset.OFF -> R.string.ble_alert_preset_off
                    }
                    FilterChip(
                        selected = selected,
                        onClick = { actions.onApplyPreset(preset) },
                        label = {
                            Text(
                                text = stringResource(labelRes),
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = palette.level2MetricWell,
                            labelColor = palette.textSecondary,
                            selectedContainerColor = if (preset == BleAlertPreset.OFF) {
                                palette.textMuted.copy(alpha = 0.2f)
                            } else {
                                HorizonColors.snrMarginal.copy(alpha = 0.22f)
                            },
                            selectedLabelColor = if (preset == BleAlertPreset.OFF) palette.textPrimary else HorizonColors.snrMarginal
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag(preset.tag)
                    )
                }
            }

            BleAlertToggleRow(
                label = stringResource(R.string.ble_alert_switch_banner),
                checked = prefs.disconnectBannerEnabled,
                enabled = true,
                onCheckedChange = actions.onSetBannerEnabled,
                testTag = "ble_alert_switch_banner"
            )
            BleAlertToggleRow(
                label = stringResource(R.string.ble_alert_switch_sound),
                checked = prefs.disconnectSoundEnabled,
                enabled = prefs.disconnectBannerEnabled,
                onCheckedChange = actions.onSetSoundEnabled,
                testTag = "ble_alert_switch_sound"
            )
            BleAlertToggleRow(
                label = stringResource(R.string.ble_alert_switch_vibration),
                checked = prefs.disconnectVibrationEnabled,
                enabled = prefs.disconnectBannerEnabled,
                onCheckedChange = actions.onSetVibrationEnabled,
                testTag = "ble_alert_switch_vibration"
            )
        }
    }
}

@Composable
private fun BleAlertToggleRow(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    val palette = LocalTacticalPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(palette.level2MetricWell)
            .padding(horizontal = 10.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) palette.textPrimary else palette.textMuted,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = HorizonColors.onAccent,
                checkedTrackColor = HorizonColors.snrMarginal,
                uncheckedThumbColor = palette.textSecondary,
                uncheckedTrackColor = palette.level1CardSurface,
                disabledCheckedThumbColor = palette.textMuted,
                disabledCheckedTrackColor = palette.wellBorder,
                disabledUncheckedThumbColor = palette.textMuted,
                disabledUncheckedTrackColor = palette.level1CardSurface
            ),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag(testTag)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StatusBarNotificationSettingsCard(
    config: PersistentNotificationConfig,
    actions: NotificationSettingsActions,
    surveyTrailState: SurveyTrailState = SurveyTrailState(),
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    Surface(
        color = palette.level1CardSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = palette.cardBorderWidth,
            color = if (config.enabled) HorizonColors.snrStrong.copy(alpha = 0.45f) else palette.cardBorder
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("status_bar_notification_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(
                                if (config.enabled) HorizonColors.snrStrong.copy(alpha = 0.16f)
                                else palette.level2MetricWell
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.NotificationsActive,
                            contentDescription = null,
                            tint = if (config.enabled) HorizonColors.snrStrong else palette.textMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = stringResource(R.string.notif_settings_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary
                        )
                        Text(
                            text = stringResource(R.string.notif_settings_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 12.sp,
                            color = palette.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = config.enabled,
                    onCheckedChange = actions.onSetEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = HorizonColors.onAccent,
                        checkedTrackColor = HorizonColors.snrStrong,
                        uncheckedThumbColor = palette.textSecondary,
                        uncheckedTrackColor = palette.level2MetricWell
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("notif_enabled_switch")
                )
            }

            AnimatedVisibility(visible = config.enabled) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.notif_settings_window_label),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PersistentNotificationConfig.WINDOW_PRESETS_MINUTES.forEach { minutes ->
                            val selected = config.activeWindowMinutes == minutes
                            val chipLabel = when (minutes) {
                                60 -> "1h"
                                240 -> "4h"
                                else -> "${minutes}m"
                            }
                            FilterChip(
                                selected = selected,
                                onClick = { actions.onSetActiveWindowMinutes(minutes) },
                                label = {
                                    Text(
                                        text = chipLabel,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 12.sp,
                                        maxLines = 1
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = palette.level2MetricWell,
                                    labelColor = palette.textSecondary,
                                    selectedContainerColor = HorizonColors.accent.copy(alpha = 0.22f),
                                    selectedLabelColor = HorizonColors.accent
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("notif_window_${minutes}m")
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.notif_settings_lines_label),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textSecondary
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        NotifMetricToggleChip(
                            label = stringResource(R.string.notif_toggle_noise_floor),
                            checked = config.showNoiseFloor,
                            onToggle = { actions.onSetShowNoiseFloor(!config.showNoiseFloor) },
                            tag = "notif_toggle_noise_floor"
                        )
                        NotifMetricToggleChip(
                            label = stringResource(R.string.notif_toggle_battery),
                            checked = config.showLocalBattery,
                            onToggle = { actions.onSetShowLocalBattery(!config.showLocalBattery) },
                            tag = "notif_toggle_battery"
                        )
                        NotifMetricToggleChip(
                            label = stringResource(R.string.notif_toggle_environment),
                            checked = config.showLocalEnvironment,
                            onToggle = { actions.onSetShowLocalEnvironment(!config.showLocalEnvironment) },
                            tag = "notif_toggle_environment"
                        )
                        NotifMetricToggleChip(
                            label = stringResource(R.string.notif_toggle_packet_rate),
                            checked = config.showPacketRate,
                            onToggle = { actions.onSetShowPacketRate(!config.showPacketRate) },
                            tag = "notif_toggle_packet_rate"
                        )
                        NotifMetricToggleChip(
                            label = stringResource(R.string.notif_toggle_last_heard),
                            checked = config.showLastHeardNode,
                            onToggle = { actions.onSetShowLastHeardNode(!config.showLastHeardNode) },
                            tag = "notif_toggle_last_heard"
                        )
                    }

                    if (surveyTrailState.isRecording || surveyTrailState.points.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.level2MetricWell)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (surveyTrailState.isRecording) {
                                    "Live Survey Trail: ON (${surveyTrailState.points.size} pts)"
                                } else {
                                    "Survey Trail: ${surveyTrailState.points.size} pts saved"
                                },
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                color = if (surveyTrailState.isRecording) HorizonColors.snrStrong else palette.textSecondary,
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = surveyTrailState.isRecording,
                                onClick = actions.onToggleSurveyTrail,
                                label = {
                                    Text(
                                        text = if (surveyTrailState.isRecording) "Stop" else "Resume",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                },
                                modifier = Modifier.testTag("notif_survey_toggle_chip")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NotifMetricToggleChip(
    label: String,
    checked: Boolean,
    onToggle: () -> Unit,
    tag: String
) {
    val palette = LocalTacticalPalette.current
    FilterChip(
        selected = checked,
        onClick = onToggle,
        leadingIcon = if (checked) {
            {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp)
                )
            }
        } else null,
        label = {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = palette.level2MetricWell,
            labelColor = palette.textSecondary,
            selectedContainerColor = HorizonColors.snrStrong.copy(alpha = 0.2f),
            selectedLabelColor = HorizonColors.snrStrong,
            selectedLeadingIconColor = HorizonColors.snrStrong
        ),
        modifier = Modifier.testTag(tag)
    )
}

@Composable
private fun BleTelemetryCounterCell(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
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
            fontSize = 13.sp,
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
private fun BleDiscoveredRadioRow(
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
                    contentColor = HorizonColors.onAccent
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

@Composable
internal fun BleSignalBarsIndicator(
    bars: Int,
    rssiDbm: Int,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    val activeColor = when {
        bars >= 3 -> HorizonColors.snrStrong
        bars == 2 -> HorizonColors.snrMarginal
        else -> HorizonColors.snrWeak
    }
    Row(
        modifier = modifier
            .semantics { contentDescription = "Bluetooth signal $bars of 4 bars, $rssiDbm dBm" },
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        for (level in 1..4) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height((5 + level * 4).dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(
                        if (level <= bars) activeColor else palette.wellBorder.copy(alpha = 0.6f)
                    )
            )
        }
    }
}
