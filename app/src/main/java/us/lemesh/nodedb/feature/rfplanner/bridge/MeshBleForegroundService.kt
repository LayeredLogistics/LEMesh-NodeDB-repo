package us.lemesh.nodedb.feature.rfplanner.bridge

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.launch
import us.lemesh.nodedb.MainActivity
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.BleAlertPreferences
import us.lemesh.nodedb.data.BleConnectionStatus
import us.lemesh.nodedb.data.BleSyncUiState
import us.lemesh.nodedb.data.DeviceLocationResolver
import us.lemesh.nodedb.data.LivePacketEvent
import us.lemesh.nodedb.data.MeshAppRuntime
import us.lemesh.nodedb.data.MeshtasticBleParser
import us.lemesh.nodedb.data.PersistentNotificationConfig
import us.lemesh.nodedb.data.SurveyTrailState
import us.lemesh.nodedb.data.TemperatureUtils
import java.util.Locale

data class RollingMeshMetrics(
    val activeNodesInWindowCount: Int,
    val packetsInWindowCount: Int,
    val lastHeardSummary: String?
)

data class MeshNotificationSnapshot(
    val title: String,
    val collapsedText: String,
    val inboxLines: List<String>,
    val surveyActionLabel: String,
    val isReconnecting: Boolean
)

/**
 * Pure formatting & rolling-window computation helpers for [MeshBleForegroundService].
 */
object MeshBleNotificationContentBuilder {

    fun computeRollingMetrics(
        packetFirehose: List<LivePacketEvent>,
        myNodeNum: Long?,
        activeWindowMinutes: Int,
        nowMs: Long = System.currentTimeMillis()
    ): RollingMeshMetrics {
        val windowMs = activeWindowMinutes.coerceAtLeast(1) * 60_000L
        val cutoffMs = nowMs - windowMs
        val inWindow = packetFirehose.filter { evt ->
            evt.timestampMs >= cutoffMs &&
                !(evt.fromNodeNum == 0 && evt.portName == "MALFORMED") &&
                !evt.isSystemAlert
        }
        val activeNodesCount = inWindow
            .asSequence()
            .filter { it.fromNodeNum != 0 }
            .map { it.fromNodeNum }
            .distinct()
            .count()

        val myNumInt = myNodeNum?.toInt()
        val lastRemote = packetFirehose.lastOrNull { evt ->
            evt.fromNodeNum != 0 &&
                evt.portName != "MALFORMED" &&
                !evt.isSystemAlert &&
                (myNumInt == null || evt.fromNodeNum != myNumInt)
        }
        val lastHeardSummary = lastRemote?.let { evt ->
            val shortCall = evt.fromDisplayName.trim()
                .takeIf { it.isNotEmpty() }
                ?: MeshtasticBleParser.formatNodeId(MeshtasticBleParser.unsignedNodeNum(evt.fromNodeNum))
            val ageText = formatCompactAge((nowMs - evt.timestampMs).coerceAtLeast(0L))
            val snrPart = evt.rxSnr?.let { String.format(Locale.US, "%+.1f dB", it) }
            if (snrPart != null) {
                "$shortCall ($snrPart • $ageText)"
            } else {
                "$shortCall ($ageText)"
            }
        }

        return RollingMeshMetrics(
            activeNodesInWindowCount = activeNodesCount,
            packetsInWindowCount = inWindow.size,
            lastHeardSummary = lastHeardSummary
        )
    }

    fun buildContentSnapshot(
        bleState: BleSyncUiState,
        packetFirehose: List<LivePacketEvent>,
        config: PersistentNotificationConfig,
        surveyState: SurveyTrailState,
        nowMs: Long = System.currentTimeMillis()
    ): MeshNotificationSnapshot {
        val radioName = resolveRadioDisplayName(bleState)

        val metrics = computeRollingMetrics(
            packetFirehose = packetFirehose,
            myNodeNum = bleState.myNodeNum,
            activeWindowMinutes = config.activeWindowMinutes,
            nowMs = nowMs
        )

        val isReconnecting = bleState.status == BleConnectionStatus.RECONNECTING
        val title = when {
            isReconnecting -> "BLE Reconnecting..."
            config.showNoiseFloor -> {
                val nfTitleSegment = when (val nf = bleState.currentNoiseFloorDbm) {
                    null -> "NF -- dBm"
                    else -> if (bleState.isNoiseFloorEstimated) "NF ~${nf} dBm" else "NF ${nf} dBm"
                }
                "LEMesh Live • $nfTitleSegment • ${metrics.activeNodesInWindowCount} nodes (${config.activeWindowMinutes}m)"
            }
            else -> "LEMesh Live • $radioName • ${metrics.activeNodesInWindowCount} nodes (${config.activeWindowMinutes}m)"
        }

        val noiseFloorLine = if (config.showNoiseFloor) {
            formatNoiseFloorLine(
                noiseFloorDbm = bleState.currentNoiseFloorDbm,
                isEstimated = bleState.isNoiseFloorEstimated,
                channelUtilPercent = bleState.localChannelUtilPercent
            )
        } else {
            null
        }
        val batteryLine = if (config.showLocalBattery) {
            formatBatteryLine(bleState.localBatteryPercent, bleState.localVoltage)
        } else {
            null
        }
        val envLine = if (config.showLocalEnvironment) {
            formatEnvironmentLine(
                tempC = bleState.localTempCelsius,
                pressureHpa = bleState.localPressureHpa,
                humidityPct = bleState.localHumidityPercent
            )
        } else {
            null
        }
        val packetRateLine = if (config.showPacketRate) {
            "Packets (${formatWindowBadge(config.activeWindowMinutes)}): ${metrics.packetsInWindowCount} rx • ${metrics.activeNodesInWindowCount} active nodes"
        } else {
            null
        }
        val lastHeardLine = if (config.showLastHeardNode && metrics.lastHeardSummary != null) {
            "Last Heard: ${metrics.lastHeardSummary}"
        } else {
            null
        }
        val surveyLine = if (surveyState.isRecording) {
            "Survey Trail: Recording (${surveyState.points.size} pts)"
        } else {
            null
        }

        val inboxLines = listOfNotNull(
            noiseFloorLine,
            batteryLine,
            envLine,
            packetRateLine,
            lastHeardLine,
            surveyLine
        ).ifEmpty {
            listOf(
                when (bleState.status) {
                    BleConnectionStatus.CONNECTING -> "Connecting to $radioName GATT PhoneAPI…"
                    BleConnectionStatus.SYNCING -> "Downloading NodeDB from $radioName…"
                    BleConnectionStatus.RECONNECTING -> "Reconnecting to $radioName…"
                    else -> "Live BLE telemetry stream active ($radioName)"
                }
            )
        }

        val connectedInlineSummary = if (bleState.status == BleConnectionStatus.CONNECTED) {
            val tempText = bleState.localTempCelsius?.takeIf { it.isFinite() }?.let {
                TemperatureUtils.formatFahrenheit(it)
            }
            val voltText = bleState.localVoltage?.takeIf { it.isFinite() && it > 0f }?.let {
                String.format(Locale.US, "%.2fV", it)
            }
            val noiseText = bleState.currentNoiseFloorDbm?.let { "Noise ${it} dBm" }
            if (tempText != null || voltText != null || noiseText != null) {
                listOfNotNull("BLE: $radioName", tempText, voltText, noiseText).joinToString(" • ")
            } else {
                null
            }
        } else {
            null
        }

        val collapsedSummary = connectedInlineSummary
            ?: listOfNotNull(
                batteryLine?.removePrefix("Local Radio: "),
                if (config.showPacketRate) "${metrics.packetsInWindowCount} pkts/${config.activeWindowMinutes}m" else null,
                if (config.showLastHeardNode) metrics.lastHeardSummary else null
            ).joinToString(" • ").ifBlank {
                inboxLines.first()
            }

        return MeshNotificationSnapshot(
            title = title,
            collapsedText = collapsedSummary,
            inboxLines = inboxLines,
            surveyActionLabel = if (surveyState.isRecording) "Survey Off" else "Survey On",
            isReconnecting = isReconnecting
        )
    }

    fun resolveRadioDisplayName(bleState: BleSyncUiState): String {
        return bleState.connectedShortName
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: bleState.connectedDeviceName?.trim()?.takeIf { it.isNotEmpty() }
            ?: bleState.savedRadio?.shortName?.trim()?.takeIf { it.isNotEmpty() }
            ?: bleState.savedRadio?.name?.trim()?.takeIf { it.isNotEmpty() }
            ?: "Meshtastic Radio"
    }

    fun formatDisconnectedLayerAText(bleState: BleSyncUiState): String {
        val radioName = resolveRadioDisplayName(bleState)
        val attempt = bleState.reconnectAttempt.coerceAtLeast(1)
        val timingPart = when {
            !bleState.isBluetoothEnabled -> "waiting for Bluetooth"
            bleState.retryCountdownSeconds != null -> "retrying in ${bleState.retryCountdownSeconds}s"
            else -> bleState.reconnectPhase.label.lowercase(Locale.US)
        }
        return "Lost link to $radioName • Attempt #$attempt ($timingPart)..."
    }

    internal fun formatNoiseFloorLine(
        noiseFloorDbm: Int?,
        isEstimated: Boolean,
        channelUtilPercent: Float?
    ): String {
        val nfDisplay = if (noiseFloorDbm != null) {
            "${noiseFloorDbm} dBm (${if (isEstimated) "Packet Est." else "Hardware"})"
        } else {
            "-- dBm (Awaiting)"
        }
        val chUtilDisplay = channelUtilPercent?.takeIf { it.isFinite() && it >= 0f }
            ?.let { String.format(Locale.US, "%.1f%%", it) }
            ?: "--%"
        return "Noise Floor: $nfDisplay • ChUtil: $chUtilDisplay"
    }

    internal fun formatBatteryLine(batteryPercent: Int?, voltage: Float?): String? {
        if (batteryPercent == null && voltage == null) return null
        val battPart = when {
            batteryPercent == null -> null
            batteryPercent > 100 -> "USB Powered"
            else -> "${batteryPercent}%"
        }
        val voltPart = voltage?.takeIf { it.isFinite() && it > 0f }
            ?.let { String.format(Locale.US, "%.2fV", it) }
        val combined = listOfNotNull(battPart, voltPart).joinToString(" (")
            .let { if (battPart != null && voltPart != null) "$it)" else it }
        return "Local Radio: $combined"
    }

    internal fun formatEnvironmentLine(
        tempC: Float?,
        pressureHpa: Float?,
        humidityPct: Float?
    ): String? {
        val parts = buildList {
            tempC?.takeIf { it.isFinite() }?.let {
                add(TemperatureUtils.formatFahrenheit(it))
            }
            pressureHpa?.takeIf { it.isFinite() && it > 0f }?.let {
                add(String.format(Locale.US, "%.0f hPa", it))
            }
            humidityPct?.takeIf { it.isFinite() && it >= 0f }?.let {
                add(String.format(Locale.US, "%.0f%% RH", it))
            }
        }
        if (parts.isEmpty()) return null
        return "Sensors: ${parts.joinToString(" • ")}"
    }

    internal fun formatWindowBadge(minutes: Int): String = when (minutes) {
        60 -> "1h"
        240 -> "4h"
        else -> "${minutes}m"
    }

    private fun formatCompactAge(ageMs: Long): String {
        val sec = (ageMs / 1_000L).coerceAtLeast(0L)
        return when {
            sec < 60L -> "${sec}s ago"
            sec < 3_600L -> "${sec / 60L}m ago"
            else -> "${sec / 3_600L}h ago"
        }
    }
}

/**
 * `connectedDevice` Foreground Service keeping the BLE PhoneAPI link alive in the background
 * with Layer A ongoing status/crimson-reconnect notification and Layer B configurable heads-up
 * disconnect alert channels.
 */
class MeshBleForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observationJob: Job? = null
    private var disconnectWatchJob: Job? = null
    private var lifecycleWatchJob: Job? = null

    private lateinit var notificationManager: NotificationManager
    private lateinit var runtime: MeshAppRuntime

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(NotificationManager::class.java)
        runtime = MeshAppRuntime.get(applicationContext)
        ensureNotificationChannels(this, notificationManager)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureNotificationChannels(this, notificationManager)

        when (intent?.action) {
            ACTION_DISCONNECT, ACTION_STOP -> {
                runtime.bleRepository.disconnect()
                cancelDisconnectBanner(notificationManager)
                stopForegroundAndSelf()
                return START_NOT_STICKY
            }
            ACTION_RETRY_NOW -> {
                runtime.bleRepository.retryConnectionNow()
            }
            ACTION_SYNC_NOW -> {
                runtime.bleRepository.requestNodeDbSync()
            }
            ACTION_TOGGLE_SURVEY -> {
                runtime.surveyTrailRecorder.toggleSurvey()
            }
        }

        val bleState = runtime.bleRepository.uiState.value
        val config = runtime.notificationPrefsRepository.config.value

        // Always promote to foreground promptly on startForegroundService() before stopping if disabled
        val initialNotification = buildNotificationForCurrentState()
        promoteToForeground(initialNotification)

        if (!config.enabled || !MeshAppRuntime.isBackgroundStreamStatus(bleState.status)) {
            stopForegroundAndSelf()
            return START_NOT_STICKY
        }

        startObservingIfNeeded()
        return START_STICKY
    }

    @OptIn(FlowPreview::class)
    private fun startObservingIfNeeded() {
        if (lifecycleWatchJob == null) {
            lifecycleWatchJob = serviceScope.launch {
                combine(
                    runtime.bleRepository.uiState,
                    runtime.notificationPrefsRepository.config
                ) { bleState, config ->
                    config.enabled && MeshAppRuntime.isBackgroundStreamStatus(bleState.status)
                }
                    .distinctUntilChanged()
                    .collectLatest { shouldKeepAlive ->
                        if (!shouldKeepAlive) {
                            stopForegroundAndSelf()
                        }
                    }
            }
        }

        if (disconnectWatchJob == null) {
            disconnectWatchJob = serviceScope.launch {
                combine(
                    runtime.bleRepository.uiState.map {
                        LayerAImmediateKey(
                            status = it.status,
                            reconnectAttempt = it.reconnectAttempt,
                            retryCountdownSeconds = it.retryCountdownSeconds,
                            reconnectPhase = it.reconnectPhase,
                            disconnectDetectedAtMs = it.disconnectDetectedAtMs,
                            isBluetoothEnabled = it.isBluetoothEnabled,
                            connectedDeviceName = it.connectedDeviceName
                        )
                    }.distinctUntilChanged(),
                    runtime.notificationPrefsRepository.config,
                    runtime.notificationPrefsRepository.bleAlertPreferences
                ) { _, cfg, alertPrefs ->
                    Triple(runtime.bleRepository.uiState.value, cfg, alertPrefs)
                }.collect { (ble, cfg, alertPrefs) ->
                    evaluateAndDispatchDisconnectBanner(
                        context = this@MeshBleForegroundService,
                        notificationManager = notificationManager,
                        bleState = ble,
                        alertPrefs = alertPrefs
                    )
                    if (cfg.enabled && MeshAppRuntime.isBackgroundStreamStatus(ble.status)) {
                        val notification = buildNotification(
                            context = this@MeshBleForegroundService,
                            bleState = ble,
                            packetFirehose = runtime.bleRepository.packetFirehose.value,
                            config = cfg,
                            surveyState = runtime.surveyTrailRecorder.state.value
                        )
                        runCatching {
                            notificationManager.notify(NOTIFICATION_ID, notification)
                        }
                    }
                }
            }
        }

        if (observationJob == null) {
            observationJob = serviceScope.launch {
                combine(
                    runtime.bleRepository.uiState,
                    runtime.bleRepository.packetFirehose,
                    runtime.notificationPrefsRepository.config,
                    runtime.surveyTrailRecorder.state
                ) { ble, firehose, cfg, survey ->
                    NotificationRenderInputs(ble, firehose, cfg, survey)
                }
                    .sample(NOTIFICATION_THROTTLE_MS)
                    .collect { inputs ->
                        if (inputs.config.enabled && MeshAppRuntime.isBackgroundStreamStatus(inputs.ble.status)) {
                            val notification = buildNotification(
                                context = this@MeshBleForegroundService,
                                bleState = inputs.ble,
                                packetFirehose = inputs.firehose,
                                config = inputs.config,
                                surveyState = inputs.survey
                            )
                            runCatching {
                                notificationManager.notify(NOTIFICATION_ID, notification)
                            }
                        }
                    }
            }
        }
    }

    private fun promoteToForeground(notification: Notification) {
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                DeviceLocationResolver.hasAnyLocationPermission(this)
            ) {
                type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            }
            type
        } else {
            0
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    notification,
                    serviceType
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }.onFailure {
            runCatching { startForeground(NOTIFICATION_ID, notification) }
        }
    }

    private fun stopForegroundAndSelf() {
        observationJob?.cancel()
        observationJob = null
        disconnectWatchJob?.cancel()
        disconnectWatchJob = null
        lifecycleWatchJob?.cancel()
        lifecycleWatchJob = null
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        stopSelf()
    }

    private fun buildNotificationForCurrentState(): Notification {
        return buildNotification(
            context = this,
            bleState = runtime.bleRepository.uiState.value,
            packetFirehose = runtime.bleRepository.packetFirehose.value,
            config = runtime.notificationPrefsRepository.config.value,
            surveyState = runtime.surveyTrailRecorder.state.value
        )
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        observationJob?.cancel()
        disconnectWatchJob?.cancel()
        lifecycleWatchJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    private data class LayerAImmediateKey(
        val status: BleConnectionStatus,
        val reconnectAttempt: Int,
        val retryCountdownSeconds: Int?,
        val reconnectPhase: us.lemesh.nodedb.data.BleReconnectPhase,
        val disconnectDetectedAtMs: Long?,
        val isBluetoothEnabled: Boolean,
        val connectedDeviceName: String?
    )

    private data class NotificationRenderInputs(
        val ble: BleSyncUiState,
        val firehose: List<LivePacketEvent>,
        val config: PersistentNotificationConfig,
        val survey: SurveyTrailState
    )

    companion object {
        const val CHANNEL_ID = "lemesh_live_telemetry"
        const val CHANNEL_DISCONNECT_SOUND_VIB = "ble_disconnect_sound_vib"
        const val CHANNEL_DISCONNECT_SOUND_ONLY = "ble_disconnect_sound_only"
        const val CHANNEL_DISCONNECT_VIB_ONLY = "ble_disconnect_vib_only"
        const val CHANNEL_DISCONNECT_SILENT = "ble_disconnect_silent"
        const val CHANNEL_FAVORITE_WATCHDOG = "favorite_watchdog_alerts"

        const val NOTIFICATION_ID = 4107
        const val DISCONNECT_ALERT_ID = 4108
        const val WATCHDOG_ALERT_ID_BASE = 4200
        const val WATCHDOG_ALERT_COOLDOWN_MS = 15 * 60_000L
        const val NOTIFICATION_THROTTLE_MS = 2_000L
        const val DISCONNECT_ALERT_COOLDOWN_MS = 45_000L
        const val CRIMSON_ALERT_COLOR = 0xFFB91C1C.toInt()
        const val AMBER_WATCHDOG_COLOR = 0xFFF59E0B.toInt()
        const val DISCONNECTED_LAYER_A_TITLE = "⚠️ MESH RADIO DISCONNECTED"

        const val ACTION_START_OR_SYNC = "us.lemesh.nodedb.action.BLE_FGS_START"
        const val ACTION_SYNC_NOW = "us.lemesh.nodedb.action.BLE_SYNC_NOW"
        const val ACTION_TOGGLE_SURVEY = "us.lemesh.nodedb.action.BLE_TOGGLE_SURVEY"
        const val ACTION_DISCONNECT = "us.lemesh.nodedb.action.BLE_DISCONNECT"
        const val ACTION_RETRY_NOW = "us.lemesh.nodedb.action.BLE_RETRY_NOW"
        const val ACTION_STOP = "us.lemesh.nodedb.action.BLE_STOP_RECONNECT"

        private val disconnectBannerLock = Any()
        @Volatile
        private var lastDisconnectBannerPostedMs: Long = 0L

        private val watchdogLock = Any()
        private val lastWatchdogPostedByKey = HashMap<String, Long>()

        internal fun resetDisconnectCooldownForTest() {
            synchronized(disconnectBannerLock) {
                lastDisconnectBannerPostedMs = 0L
            }
            synchronized(watchdogLock) {
                lastWatchdogPostedByKey.clear()
            }
        }

        fun selectDisconnectChannelId(prefs: BleAlertPreferences): String? {
            if (prefs.muteAllAlerts || !prefs.disconnectBannerEnabled) return null
            return when {
                prefs.disconnectSoundEnabled && prefs.disconnectVibrationEnabled -> CHANNEL_DISCONNECT_SOUND_VIB
                prefs.disconnectSoundEnabled && !prefs.disconnectVibrationEnabled -> CHANNEL_DISCONNECT_SOUND_ONLY
                !prefs.disconnectSoundEnabled && prefs.disconnectVibrationEnabled -> CHANNEL_DISCONNECT_VIB_ONLY
                else -> CHANNEL_DISCONNECT_SILENT
            }
        }

        fun ensureNotificationChannels(context: Context, notificationManager: NotificationManager) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

            val liveChannel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notif_channel_live_telemetry_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.notif_channel_live_telemetry_desc)
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            }

            val defaultSoundUri = Settings.System.DEFAULT_NOTIFICATION_URI
            val audioAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val desc = context.getString(R.string.notif_channel_disconnect_desc)
            val vibPattern = BleAlertPreferences.DISCONNECT_VIBRATION_PATTERN

            val chSoundVib = NotificationChannel(
                CHANNEL_DISCONNECT_SOUND_VIB,
                context.getString(R.string.notif_channel_disconnect_sound_vib_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = desc
                setSound(defaultSoundUri, audioAttrs)
                enableVibration(true)
                vibrationPattern = vibPattern
            }

            val chSoundOnly = NotificationChannel(
                CHANNEL_DISCONNECT_SOUND_ONLY,
                context.getString(R.string.notif_channel_disconnect_sound_only_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = desc
                setSound(defaultSoundUri, audioAttrs)
                enableVibration(false)
            }

            val chVibOnly = NotificationChannel(
                CHANNEL_DISCONNECT_VIB_ONLY,
                context.getString(R.string.notif_channel_disconnect_vib_only_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = desc
                setSound(null, null)
                enableVibration(true)
                vibrationPattern = vibPattern
            }

            val chSilent = NotificationChannel(
                CHANNEL_DISCONNECT_SILENT,
                context.getString(R.string.notif_channel_disconnect_silent_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = desc
                setSound(null, null)
                enableVibration(false)
            }

            val chWatchdog = NotificationChannel(
                CHANNEL_FAVORITE_WATCHDOG,
                context.getString(R.string.notif_channel_favorite_watchdog_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notif_channel_favorite_watchdog_desc)
                setSound(defaultSoundUri, audioAttrs)
                enableVibration(true)
            }

            notificationManager.createNotificationChannels(
                listOf(liveChannel, chSoundVib, chSoundOnly, chVibOnly, chSilent, chWatchdog)
            )
            MeshMessageNotificationManager.ensureNotificationChannel(context, notificationManager)
        }

        fun evaluateAndDispatchDisconnectBanner(
            context: Context,
            notificationManager: NotificationManager,
            bleState: BleSyncUiState,
            alertPrefs: BleAlertPreferences,
            nowMs: Long = System.currentTimeMillis()
        ): Boolean {
            if (alertPrefs.muteAllAlerts) {
                cancelDisconnectBanner(notificationManager)
                return false
            }

            if (bleState.status == BleConnectionStatus.CONNECTED ||
                bleState.status == BleConnectionStatus.OFFLINE
            ) {
                cancelDisconnectBanner(notificationManager)
                return false
            }

            if (bleState.status != BleConnectionStatus.RECONNECTING ||
                bleState.disconnectDetectedAtMs == null
            ) {
                return false
            }

            val channelId = selectDisconnectChannelId(alertPrefs) ?: return false

            val shouldPost = synchronized(disconnectBannerLock) {
                val elapsed = nowMs - lastDisconnectBannerPostedMs
                if (lastDisconnectBannerPostedMs == 0L || elapsed >= DISCONNECT_ALERT_COOLDOWN_MS) {
                    lastDisconnectBannerPostedMs = nowMs
                    true
                } else {
                    false
                }
            }
            if (!shouldPost) return false

            ensureNotificationChannels(context, notificationManager)
            val banner = buildDisconnectBannerNotification(
                context = context,
                bleState = bleState,
                alertPrefs = alertPrefs,
                channelId = channelId
            )
            runCatching {
                notificationManager.notify(DISCONNECT_ALERT_ID, banner)
            }
            return true
        }

        fun cancelDisconnectBanner(notificationManager: NotificationManager) {
            synchronized(disconnectBannerLock) {
                lastDisconnectBannerPostedMs = 0L
            }
            runCatching {
                notificationManager.cancel(DISCONNECT_ALERT_ID)
            }
        }

        fun evaluateAndDispatchFavoriteWatchdogs(
            context: Context,
            notificationManager: NotificationManager,
            nodes: List<us.lemesh.nodedb.data.MeshNode>,
            watchdogConfig: us.lemesh.nodedb.data.FavoriteWatchdogConfig,
            alertPrefs: BleAlertPreferences,
            nowMs: Long = System.currentTimeMillis()
        ): Int {
            if (alertPrefs.muteAllAlerts || !watchdogConfig.enabled) {
                return 0
            }
            val candidateAlerts = us.lemesh.nodedb.data.FavoriteWatchdogEvaluator.evaluate(
                nodes = nodes,
                config = watchdogConfig,
                muteAllAlerts = false,
                nowMs = nowMs
            )
            if (candidateAlerts.isEmpty()) return 0

            val toDispatch = synchronized(watchdogLock) {
                candidateAlerts.filter { alert ->
                    val prev = lastWatchdogPostedByKey[alert.dedupKey]
                    val due = prev == null || (nowMs - prev) >= WATCHDOG_ALERT_COOLDOWN_MS
                    if (due) {
                        lastWatchdogPostedByKey[alert.dedupKey] = nowMs
                    }
                    due
                }
            }
            if (toDispatch.isEmpty()) return 0

            ensureNotificationChannels(context, notificationManager)
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val contentPendingIntent = PendingIntent.getActivity(
                context,
                107,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            var dispatchedCount = 0
            toDispatch.forEach { alert ->
                val notifId = WATCHDOG_ALERT_ID_BASE + (alert.dedupKey.hashCode() and 0x7FFF) % 500
                val notif = NotificationCompat.Builder(context, CHANNEL_FAVORITE_WATCHDOG)
                    .setSmallIcon(R.drawable.ic_notification_warning)
                    .setContentTitle(context.getString(R.string.watchdog_alert_notif_title, alert.nodeLabel))
                    .setContentText(alert.summary)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(alert.summary))
                    .setColor(AMBER_WATCHDOG_COLOR)
                    .setCategory(NotificationCompat.CATEGORY_STATUS)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                    .setAutoCancel(true)
                    .setContentIntent(contentPendingIntent)
                    .build()
                runCatching {
                    notificationManager.notify(notifId, notif)
                    dispatchedCount++
                }
            }
            return dispatchedCount
        }

        fun buildDisconnectBannerNotification(
            context: Context,
            bleState: BleSyncUiState,
            alertPrefs: BleAlertPreferences,
            channelId: String = selectDisconnectChannelId(alertPrefs) ?: CHANNEL_DISCONNECT_SILENT
        ): Notification {
            val radioName = MeshBleNotificationContentBuilder.resolveRadioDisplayName(bleState)
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val contentPendingIntent = PendingIntent.getActivity(
                context,
                104,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val bodyText = "Lost BLE link to $radioName. Auto-reconnecting..."

            val builder = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_notification_warning)
                .setContentTitle(context.getString(R.string.ble_alert_banner_title))
                .setContentText(bodyText)
                .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
                .setColor(CRIMSON_ALERT_COLOR)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .setContentIntent(contentPendingIntent)

            if (!alertPrefs.disconnectSoundEnabled && !alertPrefs.disconnectVibrationEnabled) {
                builder.setSilent(true)
            } else if (alertPrefs.disconnectVibrationEnabled) {
                builder.setVibrate(BleAlertPreferences.DISCONNECT_VIBRATION_PATTERN)
            }
            return builder.build()
        }

        fun startOrSync(context: Context) {
            val intent = Intent(context, MeshBleForegroundService::class.java).apply {
                action = ACTION_START_OR_SYNC
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, MeshBleForegroundService::class.java)
            runCatching {
                context.stopService(intent)
            }
        }

        fun buildNotification(
            context: Context,
            bleState: BleSyncUiState,
            packetFirehose: List<LivePacketEvent>,
            config: PersistentNotificationConfig,
            surveyState: SurveyTrailState,
            nowMs: Long = System.currentTimeMillis()
        ): Notification {
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val contentPendingIntent = PendingIntent.getActivity(
                context,
                100,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            if (bleState.status == BleConnectionStatus.RECONNECTING) {
                val statusText = MeshBleNotificationContentBuilder.formatDisconnectedLayerAText(bleState)
                val retryNowIntent = buildServiceActionPendingIntent(
                    context = context,
                    requestCode = 105,
                    action = ACTION_RETRY_NOW
                )
                val stopIntent = buildServiceActionPendingIntent(
                    context = context,
                    requestCode = 106,
                    action = ACTION_STOP
                )
                return NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_notification_warning)
                    .setContentTitle(DISCONNECTED_LAYER_A_TITLE)
                    .setContentText(statusText)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(statusText))
                    .setColor(CRIMSON_ALERT_COLOR)
                    .setColorized(true)
                    .setOngoing(true)
                    .setOnlyAlertOnce(true)
                    .setSilent(true)
                    .setCategory(NotificationCompat.CATEGORY_SERVICE)
                    .setPriority(NotificationCompat.PRIORITY_LOW)
                    .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                    .setContentIntent(contentPendingIntent)
                    .addAction(0, context.getString(R.string.notif_action_retry_now), retryNowIntent)
                    .addAction(0, context.getString(R.string.notif_action_stop), stopIntent)
                    .build()
            }

            val snapshot = MeshBleNotificationContentBuilder.buildContentSnapshot(
                bleState = bleState,
                packetFirehose = packetFirehose,
                config = config,
                surveyState = surveyState,
                nowMs = nowMs
            )

            val syncPendingIntent = buildServiceActionPendingIntent(
                context = context,
                requestCode = 101,
                action = ACTION_SYNC_NOW
            )
            val surveyPendingIntent = buildServiceActionPendingIntent(
                context = context,
                requestCode = 102,
                action = ACTION_TOGGLE_SURVEY
            )
            val disconnectPendingIntent = buildServiceActionPendingIntent(
                context = context,
                requestCode = 103,
                action = ACTION_DISCONNECT
            )

            val inboxStyle = NotificationCompat.InboxStyle()
                .setBigContentTitle(snapshot.title)
            snapshot.inboxLines.forEach { line ->
                inboxStyle.addLine(line)
            }

            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification_mesh)
                .setContentTitle(snapshot.title)
                .setContentText(snapshot.collapsedText)
                .setStyle(inboxStyle)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setContentIntent(contentPendingIntent)
                .addAction(0, context.getString(R.string.notif_action_sync_now), syncPendingIntent)
                .addAction(0, snapshot.surveyActionLabel, surveyPendingIntent)
                .addAction(0, context.getString(R.string.notif_action_disconnect), disconnectPendingIntent)
                .build()
        }

        private fun buildServiceActionPendingIntent(
            context: Context,
            requestCode: Int,
            action: String
        ): PendingIntent {
            val intent = Intent(context, MeshBleForegroundService::class.java).apply {
                this.action = action
            }
            return PendingIntent.getService(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
