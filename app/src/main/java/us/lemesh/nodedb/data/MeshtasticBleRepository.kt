package us.lemesh.nodedb.data

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okio.ByteString.Companion.toByteString
import org.meshtastic.proto.AdminMessage
import org.meshtastic.proto.Channel as ProtoChannel
import org.meshtastic.proto.ChannelSettings
import org.meshtastic.proto.Config as ProtoConfig
import org.meshtastic.proto.ModuleConfig
import org.meshtastic.proto.ModuleSettings
import java.util.Base64
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt
import kotlin.random.Random

enum class BleConnectionStatus(val label: String) {
    OFFLINE("Offline"),
    SCANNING("Scanning"),
    CONNECTING("Connecting"),
    SYNCING("Syncing"),
    CONNECTED("Connected"),
    RECONNECTING("Reconnecting")
}

enum class BleReconnectPhase(val label: String) {
    NONE("Idle"),
    FAST_RECOVERY("Fast Recovery"),
    ACTIVE_SCAN("Active Scan + Connect"),
    FIELD_PATROL("Sustained Field Patrol")
}

data class BleReconnectStep(
    val phase: BleReconnectPhase,
    val delayMs: Long,
    val requiresTargetedScanPulse: Boolean
)

data class DiscoveredMeshtasticDevice(
    val address: String,
    val name: String,
    val rssiDbm: Int,
    val lastSeenEpochMs: Long = System.currentTimeMillis()
) {
    val signalBars: Int
        get() = when {
            rssiDbm >= -60 -> 4
            rssiDbm >= -72 -> 3
            rssiDbm >= -85 -> 2
            else -> 1
        }
}

data class SavedBleRadio(
    val address: String,
    val name: String,
    val shortName: String? = null
)

data class BleSyncUiState(
    val status: BleConnectionStatus = BleConnectionStatus.OFFLINE,
    val isScanning: Boolean = false,
    val discoveredDevices: List<DiscoveredMeshtasticDevice> = emptyList(),
    val connectedAddress: String? = null,
    val connectedDeviceName: String? = null,
    val connectedShortName: String? = null,
    val myNodeNum: Long? = null,
    val savedRadio: SavedBleRadio? = null,
    val nodesSyncedCount: Int = 0,
    val packetsReceivedCount: Int = 0,
    val lastPacketEpochSeconds: Long? = null,
    val isAutoConnecting: Boolean = false,
    val autoConnectTimedOut: Boolean = false,
    val shouldAutoReconnect: Boolean = false,
    val reconnectPhase: BleReconnectPhase = BleReconnectPhase.NONE,
    val disconnectDetectedAtMs: Long? = null,
    val isBluetoothEnabled: Boolean = true,
    val reconnectAttempt: Int = 0,
    val retryCountdownSeconds: Int? = null,
    val negotiatedMtu: Int? = null,
    val isPairing: Boolean = false,
    val lastGattStatus: Int? = null,
    val lastError: String? = null,
    val connectionReason: String? = null,
    val bleEventLog: List<String> = emptyList(),
    val localBatteryPercent: Int? = null,
    val localVoltage: Float? = null,
    val localTempCelsius: Float? = null,
    val localPressureHpa: Float? = null,
    val localHumidityPercent: Float? = null,
    val currentNoiseFloorDbm: Int? = null,
    val isNoiseFloorEstimated: Boolean = false,
    val localChannelUtilPercent: Float? = null,
    val localAirUtilTxPercent: Float? = null,
    val lastLocalChUtilTimestampMs: Long? = null,
    val firmwareVersion: String? = null,
    val connectedRssiDbm: Int? = null
) {
    val isActiveOrConnected: Boolean
        get() = status == BleConnectionStatus.CONNECTED ||
            status == BleConnectionStatus.SYNCING ||
            status == BleConnectionStatus.CONNECTING ||
            status == BleConnectionStatus.RECONNECTING

    val lastConnectedDeviceAddress: String?
        get() = savedRadio?.address ?: connectedAddress

    val lastConnectedDeviceName: String?
        get() = savedRadio?.name ?: connectedDeviceName
}

/**
 * Direct Bluetooth Low Energy (BLE) Meshtastic PhoneAPI client.
 * Handles BLE scanning, serialized GATT handshake (discoverServices -> MTU -> OS bond ->
 * FromNum CCCD -> want_config_id), sequential FromRadio draining, indefinite 3-phase
 * auto-reconnect with Bluetooth adapter recovery, and session radio persistence.
 */
class MeshtasticBleRepository(
    context: Context? = null,
    private val scope: CoroutineScope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, error ->
            android.util.Log.w("MeshtasticBleRepository", "Uncaught BLE coroutine exception", error)
            context?.applicationContext?.let { ctx ->
                runCatching { CrashReportStore.from(ctx).writeCoroutineException("ble-repository", error) }
            }
        }
    )
) {
    private val appContext = context?.applicationContext
    private val prefs = appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _uiState = MutableStateFlow(
        BleSyncUiState(
            savedRadio = loadSavedRadio(),
            shouldAutoReconnect = loadPersistedShouldAutoReconnect(),
            isBluetoothEnabled = runCatching {
                (appContext?.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)
                    ?.adapter?.isEnabled
            }.getOrNull() ?: true
        )
    )
    val uiState: StateFlow<BleSyncUiState> = _uiState.asStateFlow()

    private val _retryCountdownSeconds = MutableStateFlow<Int?>(null)
    val retryCountdownSeconds: StateFlow<Int?> = _retryCountdownSeconds.asStateFlow()

    private val _packetFirehose = MutableStateFlow<List<LivePacketEvent>>(emptyList())
    val packetFirehose: StateFlow<List<LivePacketEvent>> = _packetFirehose.asStateFlow()

    private val _firmwareLogs = MutableStateFlow<List<FirmwareLogLine>>(emptyList())
    val firmwareLogs: StateFlow<List<FirmwareLogLine>> = _firmwareLogs.asStateFlow()

    private val _lastPacketTimestampMs = MutableStateFlow<Long?>(null)
    val lastPacketTimestampMs: StateFlow<Long?> = _lastPacketTimestampMs.asStateFlow()

    private val _liveNodeLastHeardMs = MutableStateFlow<Map<Int, Long>>(emptyMap())
    val liveNodeLastHeardMs: StateFlow<Map<Int, Long>> = _liveNodeLastHeardMs.asStateFlow()

    private val _currentNoiseFloorDbm = MutableStateFlow<Int?>(null)
    val currentNoiseFloorDbm: StateFlow<Int?> = _currentNoiseFloorDbm.asStateFlow()

    private val _isNoiseFloorEstimated = MutableStateFlow(false)
    val isNoiseFloorEstimated: StateFlow<Boolean> = _isNoiseFloorEstimated.asStateFlow()

    private val _localChannelUtilPercent = MutableStateFlow<Float?>(null)
    val localChannelUtilPercent: StateFlow<Float?> = _localChannelUtilPercent.asStateFlow()

    private val _localAirUtilTxPercent = MutableStateFlow<Float?>(null)
    val localAirUtilTxPercent: StateFlow<Float?> = _localAirUtilTxPercent.asStateFlow()

    private val _incomingUpdates = MutableSharedFlow<List<LiveTelemetryUpdate>>(extraBufferCapacity = 64)
    val incomingUpdates: SharedFlow<List<LiveTelemetryUpdate>> = _incomingUpdates.asSharedFlow()

    private val _traceroutes = MutableStateFlow<List<DecodedTraceroute>>(emptyList())
    val traceroutes: StateFlow<List<DecodedTraceroute>> = _traceroutes.asStateFlow()

    private val _activeTraceroute = MutableStateFlow<DecodedTraceroute?>(null)
    val activeTraceroute: StateFlow<DecodedTraceroute?> = _activeTraceroute.asStateFlow()

    private val _pendingTracerouteTargetNum = MutableStateFlow<Int?>(null)
    val pendingTracerouteTargetNum: StateFlow<Int?> = _pendingTracerouteTargetNum.asStateFlow()

    private val _channels = MutableStateFlow<List<MeshChannelConfig>>(listOf(MeshChannelConfig.DEFAULT_PRIMARY))
    val channels: StateFlow<List<MeshChannelConfig>> = _channels.asStateFlow()

    private val _incomingTextMessages = MutableSharedFlow<IncomingTextMessageEvent>(extraBufferCapacity = 64)
    val incomingTextMessages: SharedFlow<IncomingTextMessageEvent> = _incomingTextMessages.asSharedFlow()

    private val _incomingWaypoints = MutableSharedFlow<DecodedWaypoint>(extraBufferCapacity = 32)
    val incomingWaypoints: SharedFlow<DecodedWaypoint> = _incomingWaypoints.asSharedFlow()

    private val _routingReceipts = MutableSharedFlow<RoutingReceiptEvent>(extraBufferCapacity = 64)
    val routingReceipts: SharedFlow<RoutingReceiptEvent> = _routingReceipts.asSharedFlow()

    private val _probeReplies = MutableSharedFlow<MeshProbeReplyEvent>(extraBufferCapacity = 64)
    val probeReplies: SharedFlow<MeshProbeReplyEvent> = _probeReplies.asSharedFlow()

    private val _outgoingSendFailures = MutableSharedFlow<Long>(extraBufferCapacity = 32)
    val outgoingSendFailures: SharedFlow<Long> = _outgoingSendFailures.asSharedFlow()

    private val _decodedTracerouteEvents = MutableSharedFlow<DecodedTraceroute>(extraBufferCapacity = 32)
    val decodedTracerouteEvents: SharedFlow<DecodedTraceroute> = _decodedTracerouteEvents.asSharedFlow()

    private val _timedOutTracerouteEvents = MutableSharedFlow<TracerouteTimeoutEvent>(extraBufferCapacity = 16)
    val timedOutTracerouteEvents: SharedFlow<TracerouteTimeoutEvent> = _timedOutTracerouteEvents.asSharedFlow()

    private val _telemetryPollState = MutableStateFlow(TelemetryPollUiState())
    val telemetryPollState: StateFlow<TelemetryPollUiState> = _telemetryPollState.asStateFlow()

    private val _rangeTestState = MutableStateFlow(RangeTestState())
    val rangeTestState: StateFlow<RangeTestState> = _rangeTestState.asStateFlow()

    private val _localProfileSnapshot = MutableStateFlow(RadioProfileSnapshot())
    val localProfileSnapshot: StateFlow<RadioProfileSnapshot> = _localProfileSnapshot.asStateFlow()

    private val _remoteAdminState = MutableStateFlow(RemoteAdminUiState())
    val remoteAdminState: StateFlow<RemoteAdminUiState> = _remoteAdminState.asStateFlow()

    private val channelSlotsLock = Any()
    private val channelSlots = HashMap<Int, Pair<MeshChannelConfig, Boolean>>()
    private val capturedChannelSlots = HashMap<Int, RadioChannelProfileItem>()
    @Volatile
    private var activeModemPresetLabel: String = "LongFast"
    @Volatile
    private var activeDefaultHopLimit: Int = 3

    private val hasAttemptedLaunchAutoConnect = AtomicBoolean(false)
    private val connectionAttemptSeq = AtomicLong(0L)
    private val packetSequence = AtomicLong(0L)
    private val logSequence = AtomicLong(0L)
    private val driveTestPingSeq = AtomicLong(0L)
    private val knownNodeNames = ConcurrentHashMap<Long, String>()
    private val noiseFloorLock = Any()
    @Volatile
    private var hardwareNoiseFloorDbm: Int? = null
    private val recentImpliedNoiseFloors = ArrayDeque<Int>(NOISE_FLOOR_WINDOW_SIZE)

    @Volatile
    private var activeGatt: BluetoothGatt? = null

    @Volatile
    private var activeGattQueue: BleGattOperationQueue? = null

    @Volatile
    private var activeToRadioChar: BluetoothGattCharacteristic? = null

    @Volatile
    private var shouldStayConnected: Boolean = false

    @Volatile
    private var shouldAutoReconnectFlag: Boolean = loadPersistedShouldAutoReconnect()

    @Volatile
    private var phaseEpisodeStartMs: Long? = null

    @Volatile
    private var phaseEpisodeAttemptIndex: Int = 0

    @Volatile
    private var reconnectWaitSignal: CompletableDeferred<Boolean>? = null

    @Volatile
    private var btTurnedOnSignal: CompletableDeferred<Unit>? = null

    @Volatile
    private var activeScanCallback: ScanCallback? = null

    private var scanTimeoutJob: Job? = null
    private var connectionJob: Job? = null
    private var retryCountdownJob: Job? = null
    private var mtuFallbackJob: Job? = null
    private var pendingTracerouteTimeoutJob: Job? = null
    @Volatile
    private var pendingTracerouteStartedMs: Long = 0L
    @Volatile
    private var pendingTraceroutePacketId: Int = 0
    private var devicePollTimeoutJob: Job? = null
    private var envPollTimeoutJob: Job? = null
    private var noiseFloorPollTimeoutJob: Job? = null
    private var devicePollCooldownJob: Job? = null
    private var envPollCooldownJob: Job? = null
    private var noiseFloorPollCooldownJob: Job? = null
    @Volatile
    private var deviceActivePacketId: Long? = null
    @Volatile
    private var envActivePacketId: Long? = null
    @Volatile
    private var noiseFloorActivePacketId: Long? = null
    private var rangeTestJob: Job? = null
    private var bluetoothStateReceiver: BroadcastReceiver? = null

    @Volatile
    internal var testToRadioSender: (suspend (ByteArray) -> Boolean)? = null
    internal var usbSerialSender: (suspend (ByteArray) -> Boolean)? = null

    @Volatile
    internal var radioLoraConfigHandler: ((org.meshtastic.proto.Config.LoRaConfig) -> Unit)? = null

    @Volatile
    internal var radioPrimaryChannelHandler: ((String?) -> Unit)? = null

    @Volatile
    var meshPacketHeardHandler: ((org.meshtastic.proto.MeshPacket, Int) -> Unit)? = null

    private val _localMqttEnabled = MutableStateFlow(false)
    val localMqttEnabled: StateFlow<Boolean> = _localMqttEnabled.asStateFlow()
    private val _localMqttProxyToClient = MutableStateFlow(false)
    val localMqttProxyToClient: StateFlow<Boolean> = _localMqttProxyToClient.asStateFlow()
    private val _localMqttAddress = MutableStateFlow<String?>(null)
    val localMqttAddress: StateFlow<String?> = _localMqttAddress.asStateFlow()

    @Volatile
    internal var clockMs: () -> Long = { System.currentTimeMillis() }

    @Volatile
    internal var delayProvider: suspend (Long) -> Unit = { ms -> delay(ms) }

    @Volatile
    internal var targetedScanPulseHandler: (suspend (String, Long) -> Boolean)? = null

    @Volatile
    internal var sessionRunnerOverride:
        (suspend (Long, String, String, Long, Boolean, () -> Unit) -> GattSessionOutcome)? = null

    @Volatile
    private var lastSessionGattStatus: Int = BluetoothGatt.GATT_SUCCESS

    @Volatile
    private var connectDeferred: CompletableDeferred<Boolean>? = null

    @Volatile
    private var disconnectSignal: CompletableDeferred<Unit>? = null

    @Volatile
    private var mtuDeferred: CompletableDeferred<Int>? = null

    @Volatile
    private var bondDeferred: CompletableDeferred<Boolean>? = null

    @Volatile
    private var initialDiscoverStarted = AtomicBoolean(false)

    private var discoveryEventsChannel = Channel<ServiceDiscoveryOutcome>(Channel.UNLIMITED)

    @Volatile
    private var descriptorWriteDeferred: CompletableDeferred<Boolean>? = null

    @Volatile
    private var characteristicWriteDeferred: CompletableDeferred<Boolean>? = null

    @Volatile
    private var characteristicReadDeferred: CompletableDeferred<ByteArray?>? = null

    @Volatile
    private var rssiReadDeferred: CompletableDeferred<Boolean>? = null

    @Volatile
    private var cacheRefreshAttempted = false

    private val bleEventLog = BleEventLog()
    private val scanThrottle = BleScanThrottle()

    private var fromNumChannel = Channel<Unit>(Channel.CONFLATED)
    private var syncRequestChannel = Channel<Unit>(Channel.CONFLATED)

    @Volatile
    internal var foregroundServiceSyncHandler: ((Context, BleConnectionStatus) -> Unit)? = null

    private val discoveredMap = LinkedHashMap<String, DiscoveredMeshtasticDevice>()

    init {
        registerBluetoothAdapterStateReceiver()
    }

    fun ingestExternalTextMessage(event: IncomingTextMessageEvent) {
        _incomingTextMessages.tryEmit(event)
    }

    fun ingestExternalTraceroute(trace: DecodedTraceroute) {
        recordDecodedTraceroute(trace)
    }

    fun ingestNetworkTraceroute(trace: DecodedTraceroute) {
        _traceroutes.update { current ->
            if (current.any { it.packetId == trace.packetId && it.requesterNodeNum == trace.requesterNodeNum && it.responderNodeNum == trace.responderNodeNum }) {
                current
            } else {
                (listOf(trace) + current).take(MAX_TRACEROUTE_HISTORY)
            }
        }
    }

    private fun registerBluetoothAdapterStateReceiver() {
        val ctx = appContext ?: return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action != BluetoothAdapter.ACTION_STATE_CHANGED) return
                val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                handleBluetoothAdapterStateChanged(state)
            }
        }
        bluetoothStateReceiver = receiver
        runCatching {
            ContextCompat.registerReceiver(
                ctx,
                receiver,
                IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED),
                ContextCompat.RECEIVER_EXPORTED
            )
        }
    }

    fun close() {
        val ctx = appContext
        val receiver = bluetoothStateReceiver
        bluetoothStateReceiver = null
        if (ctx != null && receiver != null) {
            runCatching { ctx.unregisterReceiver(receiver) }
        }
        disconnect()
    }

    internal fun handleBluetoothAdapterStateChangedForTest(state: Int) {
        handleBluetoothAdapterStateChanged(state)
    }

    private fun handleBluetoothAdapterStateChanged(state: Int) {
        when (state) {
            BluetoothAdapter.STATE_OFF, BluetoothAdapter.STATE_TURNING_OFF -> {
                _uiState.update { it.copy(isBluetoothEnabled = false) }
                if (shouldStayConnected && shouldAutoReconnectFlag) {
                    closeActiveGatt()
                    _uiState.update { stateObj ->
                        stateObj.copy(
                            status = BleConnectionStatus.RECONNECTING,
                            reconnectPhase = BleReconnectPhase.FAST_RECOVERY,
                            lastError = "Bluetooth is turned off. Waiting for Bluetooth to resume auto-reconnect…"
                        )
                    }
                    notifyForegroundServiceStatus(BleConnectionStatus.RECONNECTING)
                }
            }
            BluetoothAdapter.STATE_ON -> {
                _uiState.update { it.copy(isBluetoothEnabled = true, lastError = null) }
                btTurnedOnSignal?.complete(Unit)
                if (shouldAutoReconnectFlag && _uiState.value.status != BleConnectionStatus.CONNECTED) {
                    // Reset backoff timer cleanly to Phase 1 (1s) when Bluetooth turns back on
                    phaseEpisodeStartMs = clockMs()
                    phaseEpisodeAttemptIndex = 0
                    val activeWait = reconnectWaitSignal
                    if (activeWait != null && !activeWait.isCompleted) {
                        activeWait.complete(true)
                    } else if (connectionJob?.isActive != true && _uiState.value.savedRadio != null) {
                        reconnectSavedRadio()
                    }
                }
            }
        }
    }

    private fun bluetoothAdapter(): BluetoothAdapter? {
        val ctx = appContext ?: return null
        val manager = ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return manager?.adapter
    }

    @SuppressLint("MissingPermission")
    fun startScan() {
        val ctx = appContext
        if (ctx == null || !hasBlePermissions(ctx)) {
            _uiState.update { it.copy(lastError = "Bluetooth permissions are required to scan for Meshtastic radios.") }
            return
        }
        val adapter = bluetoothAdapter()
        if (adapter == null || !adapter.isEnabled) {
            _uiState.update { it.copy(lastError = "Turn on Bluetooth to scan for nearby Meshtastic radios.") }
            return
        }
        val scanner = adapter.bluetoothLeScanner
        if (scanner == null) {
            _uiState.update { it.copy(lastError = "BLE scanner is unavailable on this device.") }
            return
        }

        stopScanInternal()
        synchronized(discoveredMap) {
            discoveredMap.clear()
        }

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                recordScanResult(result)
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>) {
                results.forEach(::recordScanResult)
            }

            override fun onScanFailed(errorCode: Int) {
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        status = if (it.status == BleConnectionStatus.SCANNING) BleConnectionStatus.OFFLINE else it.status,
                        lastError = "BLE scan failed (code $errorCode)."
                    )
                }
            }
        }
        activeScanCallback = callback

        val filter = ScanFilter.Builder()
            .setServiceUuid(ParcelUuid(MESHTASTIC_SERVICE_UUID))
            .build()
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        if (!scanThrottle.tryAcquire(clockMs())) {
            _uiState.update {
                it.copy(lastError = "BLE scan paused briefly to avoid Android scan throttling. Try again in a few seconds.")
            }
            recordBleEvent("scan skipped: throttle window full")
            return
        }
        runCatching {
            scanner.startScan(listOf(filter), settings, callback)
        }.onFailure { err ->
            activeScanCallback = null
            _uiState.update {
                it.copy(
                    isScanning = false,
                    lastError = err.message ?: "Unable to start BLE scan."
                )
            }
            return
        }

        _uiState.update { state ->
            state.copy(
                isScanning = true,
                discoveredDevices = emptyList(),
                status = if (state.status == BleConnectionStatus.OFFLINE) BleConnectionStatus.SCANNING else state.status,
                lastError = null
            )
        }

        scanTimeoutJob = scope.launch {
            delay(SCAN_DURATION_MS)
            stopScan()
        }
    }

    fun stopScan() {
        stopScanInternal()
        _uiState.update { state ->
            state.copy(
                isScanning = false,
                status = if (state.status == BleConnectionStatus.SCANNING) BleConnectionStatus.OFFLINE else state.status
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun stopScanInternal() {
        scanTimeoutJob?.cancel()
        scanTimeoutJob = null
        val cb = activeScanCallback
        activeScanCallback = null
        if (cb != null) {
            runCatching { bluetoothAdapter()?.bluetoothLeScanner?.stopScan(cb) }
        }
    }

    @SuppressLint("MissingPermission")
    private fun recordScanResult(result: ScanResult) {
        val device = result.device ?: return
        val address = device.address ?: return
        val advertisedName = result.scanRecord?.deviceName?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: runCatching { device.name?.trim()?.takeIf { it.isNotEmpty() } }.getOrNull()
            ?: "Meshtastic ${address.takeLast(5)}"

        val entry = DiscoveredMeshtasticDevice(
            address = address,
            name = advertisedName,
            rssiDbm = result.rssi,
            lastSeenEpochMs = System.currentTimeMillis()
        )
        val sorted = synchronized(discoveredMap) {
            discoveredMap[address] = entry
            discoveredMap.values.sortedByDescending { it.rssiDbm }
        }
        _uiState.update { it.copy(discoveredDevices = sorted) }
    }

    /**
     * Attempts auto-connect to the remembered radio on app startup when BLE permissions
     * are granted and [BleSyncUiState.shouldAutoReconnect] is active.
     */
    fun attemptLaunchAutoConnectIfPermitted() {
        if (!hasAttemptedLaunchAutoConnect.compareAndSet(false, true)) return
        val ctx = appContext ?: return
        val saved = _uiState.value.savedRadio ?: return
        if (!_uiState.value.shouldAutoReconnect) return
        if (_uiState.value.isActiveOrConnected) return
        if (!hasBlePermissions(ctx)) return
        val adapter = bluetoothAdapter() ?: return
        if (!adapter.isEnabled) return

        connectInternal(
            address = saved.address,
            deviceName = saved.name,
            isLaunchAutoConnect = true,
            useAutoConnect = true
        )
    }

    fun connect(
        deviceAddress: String,
        deviceName: String? = null,
        useAutoConnect: Boolean = false
    ) {
        val resolvedName = deviceName?.trim()?.takeIf { it.isNotEmpty() }
            ?: synchronized(discoveredMap) { discoveredMap[deviceAddress]?.name }
            ?: _uiState.value.savedRadio?.takeIf { it.address == deviceAddress }?.name
            ?: "Meshtastic Radio"
        connectInternal(
            address = deviceAddress,
            deviceName = resolvedName,
            isLaunchAutoConnect = false,
            useAutoConnect = useAutoConnect
        )
    }

    fun connectToDevice(device: DiscoveredMeshtasticDevice) {
        connect(
            deviceAddress = device.address,
            deviceName = device.name,
            useAutoConnect = false
        )
    }

    fun reconnectSavedRadio() {
        val saved = _uiState.value.savedRadio ?: return
        connect(
            deviceAddress = saved.address,
            deviceName = saved.name,
            useAutoConnect = true
        )
    }

    /**
     * Immediately cancels any pending reconnect delay timer, resets the tiered backoff
     * schedule back to Phase 1, and triggers an immediate connection attempt.
     */
    fun retryConnectionNow() {
        val currentStatus = _uiState.value.status
        if (currentStatus == BleConnectionStatus.CONNECTED || currentStatus == BleConnectionStatus.SYNCING) {
            return
        }
        val saved = _uiState.value.savedRadio
        shouldAutoReconnectFlag = true
        persistShouldAutoReconnect(true)
        phaseEpisodeStartMs = clockMs()
        phaseEpisodeAttemptIndex = 0
        cancelRetryCountdown()

        val activeWait = reconnectWaitSignal
        if (connectionJob?.isActive == true && activeWait != null && !activeWait.isCompleted) {
            shouldStayConnected = true
            _uiState.update {
                it.copy(
                    shouldAutoReconnect = true,
                    reconnectPhase = BleReconnectPhase.FAST_RECOVERY,
                    retryCountdownSeconds = null
                )
            }
            activeWait.complete(true)
            return
        }

        if (saved != null) {
            connectInternal(
                address = saved.address,
                deviceName = saved.name,
                isLaunchAutoConnect = false,
                useAutoConnect = true,
                initialReconnectPhase = BleReconnectPhase.FAST_RECOVERY
            )
        }
    }

    fun stopAutoReconnect() {
        disconnect()
    }

    fun setAutoReconnectEnabled(enabled: Boolean) {
        shouldAutoReconnectFlag = enabled
        persistShouldAutoReconnect(enabled)
        if (!enabled && _uiState.value.status == BleConnectionStatus.RECONNECTING) {
            connectionAttemptSeq.incrementAndGet()
            shouldStayConnected = false
            phaseEpisodeStartMs = null
            phaseEpisodeAttemptIndex = 0
            reconnectWaitSignal?.complete(false)
            reconnectWaitSignal = null
            btTurnedOnSignal?.complete(Unit)
            btTurnedOnSignal = null
            cancelRetryCountdown()
            connectionJob?.cancel()
            connectionJob = null
            closeActiveGatt()
            _uiState.update { state ->
                state.copy(
                    status = BleConnectionStatus.OFFLINE,
                    shouldAutoReconnect = false,
                    isAutoConnecting = false,
                    reconnectPhase = BleReconnectPhase.NONE,
                    retryCountdownSeconds = null,
                    reconnectAttempt = 0
                )
            }
            notifyForegroundServiceStatus(BleConnectionStatus.OFFLINE)
        } else {
            _uiState.update { it.copy(shouldAutoReconnect = enabled) }
        }
    }

    fun requestNodeDbSync() {
        val st = _uiState.value.status
        if (st == BleConnectionStatus.CONNECTED || st == BleConnectionStatus.SYNCING) {
            syncRequestChannel.trySend(Unit)
        } else if ((st == BleConnectionStatus.OFFLINE || st == BleConnectionStatus.RECONNECTING) &&
            _uiState.value.savedRadio != null
        ) {
            retryConnectionNow()
        }
    }

    fun disconnect() {
        connectionAttemptSeq.incrementAndGet()
        shouldStayConnected = false
        shouldAutoReconnectFlag = false
        persistShouldAutoReconnect(false)
        phaseEpisodeStartMs = null
        phaseEpisodeAttemptIndex = 0
        reconnectWaitSignal?.complete(false)
        reconnectWaitSignal = null
        btTurnedOnSignal?.complete(Unit)
        btTurnedOnSignal = null
        stopScanInternal()
        cancelRetryCountdown()
        connectionJob?.cancel()
        connectionJob = null
        closeActiveGatt()
        clearLocalRfMetricsState()
        if (_rangeTestState.value.isActive) {
            stopRangeTest(RangeTestAutoStopReason.BLE_DISCONNECTED)
        }
        _uiState.update { state ->
            state.copy(
                status = BleConnectionStatus.OFFLINE,
                isScanning = false,
                connectedAddress = null,
                connectedDeviceName = null,
                connectedShortName = null,
                myNodeNum = null,
                isAutoConnecting = false,
                autoConnectTimedOut = false,
                shouldAutoReconnect = false,
                reconnectPhase = BleReconnectPhase.NONE,
                disconnectDetectedAtMs = null,
                reconnectAttempt = 0,
                retryCountdownSeconds = null,
                isPairing = false,
                lastGattStatus = null,
                lastError = null,
                localBatteryPercent = null,
                localVoltage = null,
                localTempCelsius = null,
                localPressureHpa = null,
                localHumidityPercent = null,
                currentNoiseFloorDbm = null,
                isNoiseFloorEstimated = false,
                localChannelUtilPercent = null,
                localAirUtilTxPercent = null,
                lastLocalChUtilTimestampMs = null,
                firmwareVersion = null,
                connectedRssiDbm = null
            )
        }
        notifyForegroundServiceStatus(BleConnectionStatus.OFFLINE)
    }

    fun forgetSavedRadio() {
        val savedAddr = _uiState.value.savedRadio?.address
        if (savedAddr != null && (_uiState.value.connectedAddress == savedAddr || _uiState.value.isActiveOrConnected)) {
            disconnect()
        } else {
            shouldAutoReconnectFlag = false
            persistShouldAutoReconnect(false)
        }
        prefs?.edit()?.clear()?.apply()
        _uiState.update {
            it.copy(
                savedRadio = null,
                autoConnectTimedOut = false,
                shouldAutoReconnect = false
            )
        }
    }

    fun dismissError() {
        _uiState.update { it.copy(lastError = null, lastGattStatus = null) }
    }

    fun clearPacketFirehose() {
        _packetFirehose.value = emptyList()
    }

    fun clearFirmwareLogs() {
        _firmwareLogs.value = emptyList()
    }

    fun seedKnownNodeNames(nodes: List<MeshNode>) {
        nodes.forEach { node ->
            val uNum = node.num ?: node.id.removePrefix("!").toLongOrNull(16)
            val label = node.displayShortName.trim().takeIf { it.isNotEmpty() }
                ?: node.displayLongName.trim().takeIf { it.isNotEmpty() }
            if (uNum != null && uNum > 0L && label != null) {
                knownNodeNames.putIfAbsent(uNum, label)
            }
        }
    }

    fun setActiveTraceroute(traceroute: DecodedTraceroute?) {
        _activeTraceroute.value = traceroute
    }

    fun clearActiveTraceroute() {
        _activeTraceroute.value = null
    }

    fun requestTraceroute(targetNodeNum: Long): Long {
        val rawPacketId = Random.nextInt(1, Int.MAX_VALUE)
        val unsignedPacketId = MeshtasticBleParser.unsignedNodeNum(rawPacketId)
        val targetInt = targetNodeNum.toInt()
        val payload = MeshtasticBleParser.buildTracerouteRequestPacket(
            targetNodeNum = targetInt,
            packetId = rawPacketId
        )
        markTraceroutePending(targetInt, rawPacketId)
        scope.launch {
            val wrote = transmitToRadioPayload(payload)
            if (!wrote && _pendingTracerouteTargetNum.value == targetInt) {
                pendingTracerouteTimeoutJob?.cancel()
                pendingTracerouteTimeoutJob = null
                _pendingTracerouteTargetNum.value = null
            }
        }
        return unsignedPacketId
    }

    suspend fun sendTraceroute(targetNodeNum: Int): Boolean {
        val packetId = Random.nextInt(1, Int.MAX_VALUE)
        val payload = MeshtasticBleParser.buildTracerouteRequestPacket(
            targetNodeNum = targetNodeNum,
            packetId = packetId
        )

        testToRadioSender?.let { customSender ->
            val ok = runCatching { customSender(payload) }.getOrDefault(false)
            if (ok) {
                markTraceroutePending(targetNodeNum, packetId)
            }
            return ok
        }

        if (_uiState.value.status != BleConnectionStatus.CONNECTED || !shouldStayConnected) {
            return false
        }
        val gatt = activeGatt ?: return false
        val queue = activeGattQueue ?: return false
        val toRadioChar = activeToRadioChar ?: return false

        val wrote = runCatching {
            queue.execute {
                writeCharacteristicBytesLocked(gatt, toRadioChar, payload)
            }
        }.getOrDefault(false)

        if (wrote) {
            markTraceroutePending(targetNodeNum, packetId)
            fromNumChannel.trySend(Unit)
        }
        return wrote
    }

    private fun markTraceroutePending(targetNodeNum: Int, packetId: Int = 0) {
        val startedMs = clockMs()
        pendingTracerouteStartedMs = startedMs
        pendingTraceroutePacketId = packetId
        _pendingTracerouteTargetNum.value = targetNodeNum
        pendingTracerouteTimeoutJob?.cancel()
        pendingTracerouteTimeoutJob = scope.launch {
            delayProvider(TRACEROUTE_REPLY_TIMEOUT_MS)
            if (_pendingTracerouteTargetNum.value == targetNodeNum) {
                val endMs = clockMs()
                _pendingTracerouteTargetNum.value = null
                _timedOutTracerouteEvents.tryEmit(
                    TracerouteTimeoutEvent(
                        requesterNodeNum = _uiState.value.myNodeNum?.toInt() ?: 0,
                        targetNodeNum = targetNodeNum,
                        packetId = packetId,
                        timestampMs = endMs,
                        elapsedMs = (endMs - startedMs).coerceAtLeast(TRACEROUTE_REPLY_TIMEOUT_MS)
                    )
                )
            }
        }
    }

    private fun startCategoryPollCooldown(category: TelemetryPollType) {
        when (category) {
            TelemetryPollType.DEVICE, TelemetryPollType.POWER -> {
                devicePollCooldownJob?.cancel()
                _telemetryPollState.update { it.copy(deviceCooldownRemainingSec = TELEMETRY_POLL_COOLDOWN_SEC) }
                devicePollCooldownJob = scope.launch {
                    for (rem in (TELEMETRY_POLL_COOLDOWN_SEC - 1) downTo 0) {
                        delayProvider(1_000L)
                        _telemetryPollState.update { it.copy(deviceCooldownRemainingSec = rem) }
                    }
                }
            }
            TelemetryPollType.ENVIRONMENT -> {
                envPollCooldownJob?.cancel()
                _telemetryPollState.update { it.copy(environmentCooldownRemainingSec = TELEMETRY_POLL_COOLDOWN_SEC) }
                envPollCooldownJob = scope.launch {
                    for (rem in (TELEMETRY_POLL_COOLDOWN_SEC - 1) downTo 0) {
                        delayProvider(1_000L)
                        _telemetryPollState.update { it.copy(environmentCooldownRemainingSec = rem) }
                    }
                }
            }
            TelemetryPollType.LOCAL_STATS -> {
                noiseFloorPollCooldownJob?.cancel()
                _telemetryPollState.update { it.copy(noiseFloorCooldownRemainingSec = TELEMETRY_POLL_COOLDOWN_SEC) }
                noiseFloorPollCooldownJob = scope.launch {
                    for (rem in (TELEMETRY_POLL_COOLDOWN_SEC - 1) downTo 0) {
                        delayProvider(1_000L)
                        _telemetryPollState.update { it.copy(noiseFloorCooldownRemainingSec = rem) }
                    }
                }
            }
        }
    }

    private fun TelemetryPollUiState.withNormalizedPending(): TelemetryPollUiState {
        val anyPending = isPollingDevice || isPollingEnvironment || isPollingNoiseFloor
        val nextSignalNf = isSignalNfProbe && isPollingNoiseFloor
        return copy(isPending = anyPending, isSignalNfProbe = nextSignalNf)
    }

    private fun clearCategoryOnIncomingTelemetry(
        resolvedNum: Long?,
        upd: LiveTelemetryUpdate,
        nowMs: Long
    ) {
        if (resolvedNum == null) return
        val current = _telemetryPollState.value
        if (!current.isPending && !current.isPollingDevice && !current.isPollingEnvironment && !current.isPollingNoiseFloor) {
            return
        }
        val hasDeviceFields = upd.batteryLevel != null ||
            upd.voltage != null ||
            upd.channelUtilization != null ||
            upd.airUtilTx != null ||
            upd.uptimeSeconds != null ||
            upd.powerMetrics?.hasAnyChannel == true
        val hasEnvFields = upd.temperature != null ||
            upd.relativeHumidity != null ||
            upd.barometricPressure != null ||
            upd.envVoltage != null ||
            upd.envCurrent != null ||
            upd.iaq != null ||
            upd.lux != null ||
            upd.windDirection != null ||
            upd.windSpeed != null
        val hasNoiseFloor = upd.noiseFloorDbm?.takeIf { it != 0 } != null

        val matchDevice = current.isPollingDevice &&
            current.deviceTargetNodeNum == resolvedNum &&
            (hasDeviceFields || (!hasEnvFields && !hasNoiseFloor))
        val matchEnv = current.isPollingEnvironment &&
            current.environmentTargetNodeNum == resolvedNum &&
            (hasEnvFields || (!hasDeviceFields && !hasNoiseFloor))
        val matchNoiseFloor = current.isPollingNoiseFloor &&
            current.noiseFloorTargetNodeNum == resolvedNum &&
            hasNoiseFloor

        if (!matchDevice && !matchEnv && !matchNoiseFloor) return

        if (matchDevice) {
            devicePollTimeoutJob?.cancel()
            devicePollTimeoutJob = null
        }
        if (matchEnv) {
            envPollTimeoutJob?.cancel()
            envPollTimeoutJob = null
        }
        if (matchNoiseFloor) {
            noiseFloorPollTimeoutJob?.cancel()
            noiseFloorPollTimeoutJob = null
        }

        _telemetryPollState.update { state ->
            val nextDevice = if (matchDevice) false else state.isPollingDevice
            val nextEnv = if (matchEnv) false else state.isPollingEnvironment
            val nextNoise = if (matchNoiseFloor) false else state.isPollingNoiseFloor
            val note = when {
                matchNoiseFloor -> "Noise floor updated"
                matchEnv -> "Environment telemetry updated"
                else -> "Sensor telemetry updated"
            }
            state.copy(
                isPollingDevice = nextDevice,
                isPollingEnvironment = nextEnv,
                isPollingNoiseFloor = nextNoise,
                deviceTargetNodeNum = if (nextDevice) state.deviceTargetNodeNum else null,
                environmentTargetNodeNum = if (nextEnv) state.environmentTargetNodeNum else null,
                noiseFloorTargetNodeNum = if (nextNoise) state.noiseFloorTargetNodeNum else null,
                lastCompletedAtMs = nowMs,
                statusNote = note
            ).withNormalizedPending()
        }
    }

    fun requestNodeTelemetry(
        targetNodeNum: Long,
        type: TelemetryPollType = TelemetryPollType.DEVICE,
        includePower: Boolean = false
    ): Long {
        if (targetNodeNum <= 0L || targetNodeNum == 0xFFFFFFFFL) return 0L
        val current = _telemetryPollState.value
        when (type) {
            TelemetryPollType.DEVICE, TelemetryPollType.POWER -> {
                if (current.isPollingDevice || current.deviceCooldownRemainingSec > 0) return 0L
            }
            TelemetryPollType.ENVIRONMENT -> {
                if (current.isPollingEnvironment || current.environmentCooldownRemainingSec > 0) return 0L
            }
            TelemetryPollType.LOCAL_STATS -> {
                if (current.isPollingNoiseFloor || current.noiseFloorCooldownRemainingSec > 0) return 0L
            }
        }

        val rawPacketId = Random.nextInt(1, Int.MAX_VALUE)
        val unsignedPacketId = MeshtasticBleParser.unsignedNodeNum(rawPacketId)
        val nowMs = clockMs()

        when (type) {
            TelemetryPollType.DEVICE, TelemetryPollType.POWER -> {
                devicePollTimeoutJob?.cancel()
                deviceActivePacketId = unsignedPacketId
                startCategoryPollCooldown(type)
                _telemetryPollState.update {
                    it.copy(
                        isPending = true,
                        targetNodeNum = targetNodeNum,
                        pollType = type,
                        isPollingDevice = true,
                        deviceTargetNodeNum = targetNodeNum,
                        activePacketId = unsignedPacketId,
                        startedAtMs = nowMs,
                        statusNote = "Polling ${type.shortLabel}…"
                    )
                }
            }
            TelemetryPollType.ENVIRONMENT -> {
                envPollTimeoutJob?.cancel()
                envActivePacketId = unsignedPacketId
                startCategoryPollCooldown(type)
                _telemetryPollState.update {
                    it.copy(
                        isPending = true,
                        targetNodeNum = targetNodeNum,
                        pollType = type,
                        isPollingEnvironment = true,
                        environmentTargetNodeNum = targetNodeNum,
                        activePacketId = unsignedPacketId,
                        startedAtMs = nowMs,
                        statusNote = "Polling ${type.shortLabel}…"
                    )
                }
            }
            TelemetryPollType.LOCAL_STATS -> {
                noiseFloorPollTimeoutJob?.cancel()
                noiseFloorActivePacketId = unsignedPacketId
                startCategoryPollCooldown(type)
                _telemetryPollState.update {
                    it.copy(
                        isPending = true,
                        targetNodeNum = targetNodeNum,
                        pollType = type,
                        isSignalNfProbe = false,
                        isPollingNoiseFloor = true,
                        noiseFloorTargetNodeNum = targetNodeNum,
                        activePacketId = unsignedPacketId,
                        startedAtMs = nowMs,
                        statusNote = "Polling ${type.shortLabel}…"
                    )
                }
            }
        }

        val payload = MeshtasticBleParser.buildTelemetryRequestPacket(
            targetNodeNum = targetNodeNum,
            packetId = rawPacketId,
            type = type
        )
        val extraPowerPayload = if (type == TelemetryPollType.DEVICE && includePower) {
            MeshtasticBleParser.buildTelemetryRequestPacket(
                targetNodeNum = targetNodeNum,
                packetId = Random.nextInt(1, Int.MAX_VALUE),
                type = TelemetryPollType.POWER
            )
        } else null

        scope.launch {
            val wrotePrimary = transmitToRadioPayload(payload)
            val wroteExtraPower = if (wrotePrimary && extraPowerPayload != null) {
                transmitToRadioPayload(extraPowerPayload)
            } else false
            if (!wrotePrimary && !wroteExtraPower) {
                when (type) {
                    TelemetryPollType.DEVICE, TelemetryPollType.POWER -> {
                        devicePollTimeoutJob?.cancel()
                        devicePollCooldownJob?.cancel()
                        _telemetryPollState.update {
                            if (deviceActivePacketId == unsignedPacketId) {
                                it.copy(
                                    isPollingDevice = false,
                                    deviceTargetNodeNum = null,
                                    deviceCooldownRemainingSec = 0,
                                    statusNote = "Poll failed — BLE not connected"
                                ).withNormalizedPending()
                            } else it
                        }
                    }
                    TelemetryPollType.ENVIRONMENT -> {
                        envPollTimeoutJob?.cancel()
                        envPollCooldownJob?.cancel()
                        _telemetryPollState.update {
                            if (envActivePacketId == unsignedPacketId) {
                                it.copy(
                                    isPollingEnvironment = false,
                                    environmentTargetNodeNum = null,
                                    environmentCooldownRemainingSec = 0,
                                    statusNote = "Poll failed — BLE not connected"
                                ).withNormalizedPending()
                            } else it
                        }
                    }
                    TelemetryPollType.LOCAL_STATS -> {
                        noiseFloorPollTimeoutJob?.cancel()
                        noiseFloorPollCooldownJob?.cancel()
                        _telemetryPollState.update {
                            if (noiseFloorActivePacketId == unsignedPacketId) {
                                it.copy(
                                    isPollingNoiseFloor = false,
                                    noiseFloorTargetNodeNum = null,
                                    noiseFloorCooldownRemainingSec = 0,
                                    statusNote = "Poll failed — BLE not connected"
                                ).withNormalizedPending()
                            } else it
                        }
                    }
                }
            }
        }

        val timeoutJob = scope.launch {
            delayProvider(TELEMETRY_POLL_TIMEOUT_MS)
            when (type) {
                TelemetryPollType.DEVICE, TelemetryPollType.POWER -> {
                    _telemetryPollState.update {
                        if (it.isPollingDevice && deviceActivePacketId == unsignedPacketId) {
                            it.copy(
                                isPollingDevice = false,
                                deviceTargetNodeNum = null,
                                statusNote = "No sensor reply within 12s"
                            ).withNormalizedPending()
                        } else it
                    }
                }
                TelemetryPollType.ENVIRONMENT -> {
                    _telemetryPollState.update {
                        if (it.isPollingEnvironment && envActivePacketId == unsignedPacketId) {
                            it.copy(
                                isPollingEnvironment = false,
                                environmentTargetNodeNum = null,
                                statusNote = "No sensor reply within 12s"
                            ).withNormalizedPending()
                        } else it
                    }
                }
                TelemetryPollType.LOCAL_STATS -> {
                    _telemetryPollState.update {
                        if (it.isPollingNoiseFloor && noiseFloorActivePacketId == unsignedPacketId) {
                            it.copy(
                                isPollingNoiseFloor = false,
                                noiseFloorTargetNodeNum = null,
                                statusNote = "No LocalStats reply within 12s"
                            ).withNormalizedPending()
                        } else it
                    }
                }
            }
        }
        when (type) {
            TelemetryPollType.DEVICE, TelemetryPollType.POWER -> devicePollTimeoutJob = timeoutJob
            TelemetryPollType.ENVIRONMENT -> envPollTimeoutJob = timeoutJob
            TelemetryPollType.LOCAL_STATS -> noiseFloorPollTimeoutJob = timeoutJob
        }
        return unsignedPacketId
    }

    fun requestSignalAndNoiseFloor(targetNodeNum: Long): Long {
        if (targetNodeNum <= 0L || targetNodeNum == 0xFFFFFFFFL) return 0L
        val current = _telemetryPollState.value
        if (current.isPollingNoiseFloor || current.noiseFloorCooldownRemainingSec > 0) return 0L

        val rawPacketId = Random.nextInt(1, Int.MAX_VALUE)
        val unsignedPacketId = MeshtasticBleParser.unsignedNodeNum(rawPacketId)
        val nowMs = clockMs()
        noiseFloorPollTimeoutJob?.cancel()
        noiseFloorActivePacketId = unsignedPacketId
        startCategoryPollCooldown(TelemetryPollType.LOCAL_STATS)
        _telemetryPollState.update {
            it.copy(
                isPending = true,
                targetNodeNum = targetNodeNum,
                pollType = TelemetryPollType.LOCAL_STATS,
                isSignalNfProbe = true,
                isPollingNoiseFloor = true,
                noiseFloorTargetNodeNum = targetNodeNum,
                activePacketId = unsignedPacketId,
                startedAtMs = nowMs,
                statusNote = "Polling Noise Floor…"
            )
        }
        val localStatsPayload = MeshtasticBleParser.buildTelemetryRequestPacket(
            targetNodeNum = targetNodeNum,
            packetId = rawPacketId,
            type = TelemetryPollType.LOCAL_STATS
        )
        scope.launch {
            val wroteStats = transmitToRadioPayload(localStatsPayload)
            if (!wroteStats) {
                noiseFloorPollTimeoutJob?.cancel()
                noiseFloorPollCooldownJob?.cancel()
                _telemetryPollState.update {
                    if (noiseFloorActivePacketId == unsignedPacketId) {
                        it.copy(
                            isPollingNoiseFloor = false,
                            noiseFloorTargetNodeNum = null,
                            noiseFloorCooldownRemainingSec = 0,
                            statusNote = "Noise floor poll failed — BLE not connected"
                        ).withNormalizedPending()
                    } else it
                }
            }
        }
        noiseFloorPollTimeoutJob = scope.launch {
            delayProvider(TELEMETRY_POLL_TIMEOUT_MS)
            _telemetryPollState.update {
                if (it.isPollingNoiseFloor && noiseFloorActivePacketId == unsignedPacketId) {
                    it.copy(
                        isPollingNoiseFloor = false,
                        noiseFloorTargetNodeNum = null,
                        statusNote = "No LocalStats reply within 12s"
                    ).withNormalizedPending()
                } else it
            }
        }
        return unsignedPacketId
    }

    suspend fun sendOpsProbePacket(
        targetNodeNum: Long,
        packetId: Int = Random.nextInt(1, Int.MAX_VALUE),
        hopLimit: Int = 3
    ): Boolean {
        if (targetNodeNum <= 0L || targetNodeNum == 0xFFFFFFFFL) return false
        val payload = MeshtasticBleParser.buildTelemetryRequestPacket(
            targetNodeNum = targetNodeNum,
            packetId = packetId,
            type = TelemetryPollType.DEVICE,
            hopLimit = hopLimit
        )
        return transmitToRadioPayload(payload)
    }

    suspend fun sendDriveTestPing(targetNodeNum: Long?): Boolean {
        val resolvedTarget = targetNodeNum?.takeIf { it > 0L && it != 0xFFFFFFFFL }
        val payload = if (resolvedTarget != null) {
            MeshtasticBleParser.buildTelemetryRequestPacket(
                targetNodeNum = resolvedTarget,
                type = TelemetryPollType.DEVICE,
                hopLimit = 1
            )
        } else {
            val seq = driveTestPingSeq.incrementAndGet().toInt().coerceAtLeast(1)
            MeshtasticBleParser.buildRangeTestPacket(
                sequenceNumber = seq,
                hopLimit = 1
            )
        }
        return transmitToRadioPayload(payload)
    }

    fun startRangeTest(
        config: RangeTestConfig,
        confirmed: Boolean
    ): Boolean {
        if (!confirmed) return false
        val isReady = _uiState.value.status == BleConnectionStatus.CONNECTED || testToRadioSender != null
        if (!isReady) return false

        val normalized = config.normalized()
        rangeTestJob?.cancel()
        val nowMs = clockMs()
        _rangeTestState.update {
            it.copy(
                isActive = true,
                config = normalized,
                sentCount = 0,
                startedAtMs = nowMs,
                nextTxAtMs = nowMs,
                lastStopReason = null,
                anchorLat = null,
                anchorLon = null,
                stationarySinceMs = nowMs
            )
        }
        rangeTestJob = scope.launch {
            var seq = 1
            while (isActive && _rangeTestState.value.isActive) {
                val txReady = _uiState.value.status == BleConnectionStatus.CONNECTED || testToRadioSender != null
                if (!txReady) {
                    stopRangeTest(RangeTestAutoStopReason.BLE_DISCONNECTED)
                    break
                }
                val payload = MeshtasticBleParser.buildRangeTestPacket(
                    sequenceNumber = seq,
                    hopLimit = normalized.maxHopLimit
                )
                val wrote = transmitToRadioPayload(payload)
                val txTimeMs = clockMs()
                if (!wrote && testToRadioSender == null && _uiState.value.status != BleConnectionStatus.CONNECTED) {
                    stopRangeTest(RangeTestAutoStopReason.BLE_DISCONNECTED)
                    break
                }
                val currentSent = seq
                _rangeTestState.update { cur ->
                    if (!cur.isActive) cur
                    else cur.copy(
                        sentCount = currentSent,
                        nextTxAtMs = if (currentSent < normalized.packetCap) {
                            txTimeMs + normalized.intervalSec * 1000L
                        } else null
                    )
                }
                if (currentSent >= normalized.packetCap) {
                    stopRangeTest(RangeTestAutoStopReason.PACKET_CAP_REACHED)
                    break
                }
                seq++
                delayProvider(normalized.intervalSec * 1000L)
                evaluateStationaryAutoStop(clockMs())
            }
        }
        return true
    }

    fun stopRangeTest(reason: RangeTestAutoStopReason = RangeTestAutoStopReason.MANUAL_STOP) {
        rangeTestJob?.cancel()
        rangeTestJob = null
        _rangeTestState.update { cur ->
            if (!cur.isActive && cur.lastStopReason != null) cur
            else cur.copy(
                isActive = false,
                nextTxAtMs = null,
                lastStopReason = reason
            )
        }
    }

    fun clearRangeTestStats() {
        _rangeTestState.update { cur ->
            cur.copy(
                senderStatsByNode = emptyMap(),
                lastStopReason = if (cur.isActive) null else cur.lastStopReason
            )
        }
    }

    fun recordRangeTestMovementFix(
        latitude: Double,
        longitude: Double,
        nowMs: Long = clockMs()
    ) {
        if (!latitude.isFinite() || !longitude.isFinite()) return
        val cur = _rangeTestState.value
        if (!cur.isActive) return
        val anchorLat = cur.anchorLat
        val anchorLon = cur.anchorLon
        if (anchorLat == null || anchorLon == null) {
            _rangeTestState.update {
                if (!it.isActive) it
                else it.copy(anchorLat = latitude, anchorLon = longitude, stationarySinceMs = nowMs)
            }
            return
        }
        val movedM = MeshGeoUtils.haversineKm(anchorLat, anchorLon, latitude, longitude) * 1000.0
        if (movedM >= RangeTestState.STATIONARY_DISPLACEMENT_METERS) {
            _rangeTestState.update {
                if (!it.isActive) it
                else it.copy(anchorLat = latitude, anchorLon = longitude, stationarySinceMs = nowMs)
            }
        } else {
            val sinceMs = cur.stationarySinceMs ?: nowMs
            if (cur.stationarySinceMs == null) {
                _rangeTestState.update {
                    if (!it.isActive) it else it.copy(stationarySinceMs = sinceMs)
                }
            }
            if ((nowMs - sinceMs) >= RangeTestState.STATIONARY_TIMEOUT_MS) {
                stopRangeTest(RangeTestAutoStopReason.STATIONARY_TIMEOUT)
            }
        }
    }

    internal fun evaluateStationaryAutoStop(nowMs: Long = clockMs()): Boolean {
        val cur = _rangeTestState.value
        if (!cur.isActive) return false
        val since = cur.stationarySinceMs ?: return false
        if ((nowMs - since) >= RangeTestState.STATIONARY_TIMEOUT_MS) {
            stopRangeTest(RangeTestAutoStopReason.STATIONARY_TIMEOUT)
            return true
        }
        return false
    }

    private fun recordRangeTestRxEvent(event: RangeTestRxEvent) {
        _rangeTestState.update { cur ->
            val prev = cur.senderStatsByNode[event.senderNodeNum]
                ?: RangeTestSenderStats(
                    senderNodeNum = event.senderNodeNum,
                    highestSeq = event.sequenceNumber,
                    receivedCount = 0,
                    missedSeqs = emptyList(),
                    lastSnrDb = event.rxSnr,
                    lastRssiDbm = event.rxRssi,
                    lastReceivedAtMs = event.timestampMs
                )
            val updated = prev.recordSequence(
                seq = event.sequenceNumber,
                rxSnr = event.rxSnr,
                rxRssi = event.rxRssi,
                timestampMs = event.timestampMs
            )
            cur.copy(senderStatsByNode = cur.senderStatsByNode + (event.senderNodeNum to updated))
        }
    }

    fun captureCurrentProfileEntity(name: String): RadioProfileEntity =
        _localProfileSnapshot.value.toEntity(name)

    fun computeProfileDiff(target: RadioProfileEntity): List<ProfileDiffItem> {
        val cur = _localProfileSnapshot.value
        val curRole = cur.deviceConfig?.role?.name ?: cur.metadata?.role ?: "UNSET"
        val curPreset = cur.loraConfig?.let {
            if (it.use_preset) MeshtasticBleParser.formatModemPresetName(it.modem_preset) else "Custom"
        } ?: "UNSET"
        val curHop = cur.loraConfig?.hop_limit?.toString() ?: "UNSET"
        val curPower = cur.loraConfig?.tx_power?.let { "${it} dBm" } ?: "UNSET"
        val curRegion = cur.loraConfig?.region?.name ?: "UNSET"
        val curDevTelem = cur.telemetryConfig?.device_update_interval?.let { "${it}s" } ?: "UNSET"
        val curChNames = cur.channels.filter { !it.role.equals("DISABLED", true) }
            .joinToString(", ") { "${it.index}:${it.name}" }.ifBlank { "Default" }
        val targetChannels = target.decodeChannels()
        val tgtChNames = targetChannels.filter { !it.role.equals("DISABLED", true) }
            .joinToString(", ") { "${it.index}:${it.name}" }.ifBlank { "Unchanged" }

        return listOf(
            ProfileDiffItem("Device Role", curRole, target.role ?: "UNSET"),
            ProfileDiffItem("Modem Preset", curPreset, target.modemPreset ?: "UNSET"),
            ProfileDiffItem("Region", curRegion, target.region ?: "UNSET"),
            ProfileDiffItem("Hop Limit", curHop, target.hopLimit?.toString() ?: "UNSET"),
            ProfileDiffItem("TX Power", curPower, target.txPowerDbm?.let { "${it} dBm" } ?: "UNSET"),
            ProfileDiffItem("Telemetry Interval", curDevTelem, target.telemetryDeviceIntervalSec?.let { "${it}s" } ?: "UNSET"),
            ProfileDiffItem("Channels", curChNames, tgtChNames)
        )
    }

    suspend fun cloneProfileToConnectedRadio(
        profile: RadioProfileEntity,
        confirmed: Boolean
    ): Boolean {
        if (!confirmed) return false
        val myNum = _uiState.value.myNodeNum ?: return false
        if (_uiState.value.status != BleConnectionStatus.CONNECTED && testToRadioSender == null) {
            return false
        }
        val decodedCfg = profile.configBlobBase64.takeIf { it.isNotBlank() }?.let { b64 ->
            runCatching { ProtoConfig.ADAPTER.decode(Base64.getDecoder().decode(b64)) }.getOrNull()
        }
        val decodedModCfg = profile.moduleConfigBlobBase64.takeIf { it.isNotBlank() }?.let { b64 ->
            runCatching { ModuleConfig.ADAPTER.decode(Base64.getDecoder().decode(b64)) }.getOrNull()
        }
        val channels = profile.decodeChannels()
        if (!transmitToRadioPayload(MeshtasticBleParser.buildAdminBeginEditPacket(myNum))) {
            return false
        }
        decodedCfg?.device?.let { dev ->
            transmitToRadioPayload(
                MeshtasticBleParser.buildAdminSetConfigPacket(
                    targetNodeNum = myNum,
                    config = ProtoConfig(device = dev)
                )
            )
        }
        decodedCfg?.lora?.let { lora ->
            transmitToRadioPayload(
                MeshtasticBleParser.buildAdminSetConfigPacket(
                    targetNodeNum = myNum,
                    config = ProtoConfig(lora = lora)
                )
            )
        }
        decodedModCfg?.telemetry?.let { telem ->
            transmitToRadioPayload(
                MeshtasticBleParser.buildAdminSetModuleConfigPacket(
                    targetNodeNum = myNum,
                    moduleConfig = ModuleConfig(telemetry = telem)
                )
            )
        }
        channels.forEach { ch ->
            val pskBytes = runCatching {
                if (ch.pskBase64.isBlank()) ByteArray(0) else Base64.getDecoder().decode(ch.pskBase64)
            }.getOrDefault(ByteArray(0))
            val roleEnum = runCatching { ProtoChannel.Role.valueOf(ch.role) }
                .getOrDefault(if (ch.index == 0) ProtoChannel.Role.PRIMARY else ProtoChannel.Role.SECONDARY)
            transmitToRadioPayload(
                MeshtasticBleParser.buildAdminSetChannelPacket(
                    targetNodeNum = myNum,
                    channel = ProtoChannel(
                        index = ch.index.coerceIn(0, 7),
                        settings = ChannelSettings(
                            channel_num = ch.index.coerceIn(0, 7),
                            psk = pskBytes.toByteString(),
                            name = ch.name,
                            uplink_enabled = ch.uplinkEnabled,
                            downlink_enabled = ch.downlinkEnabled
                        ),
                        role = roleEnum
                    )
                )
            )
        }
        return transmitToRadioPayload(MeshtasticBleParser.buildAdminCommitEditPacket(myNum))
    }

    suspend fun importChannelSetToConnectedRadio(
        decodedSet: DecodedChannelSetUrl,
        confirmed: Boolean
    ): Boolean {
        if (!confirmed) return false
        val myNum = _uiState.value.myNodeNum ?: return false
        if (_uiState.value.status != BleConnectionStatus.CONNECTED && testToRadioSender == null) {
            return false
        }
        if (!transmitToRadioPayload(MeshtasticBleParser.buildAdminBeginEditPacket(myNum))) {
            return false
        }
        decodedSet.loraConfig?.let { lora ->
            transmitToRadioPayload(
                MeshtasticBleParser.buildAdminSetConfigPacket(
                    targetNodeNum = myNum,
                    config = ProtoConfig(lora = lora)
                )
            )
        }
        decodedSet.channels.forEach { ch ->
            val pskBytes = runCatching {
                if (ch.pskBase64.isBlank()) ByteArray(0) else Base64.getDecoder().decode(ch.pskBase64)
            }.getOrDefault(ByteArray(0))
            val roleEnum = if (ch.index == 0) ProtoChannel.Role.PRIMARY else ProtoChannel.Role.SECONDARY
            transmitToRadioPayload(
                MeshtasticBleParser.buildAdminSetChannelPacket(
                    targetNodeNum = myNum,
                    channel = ProtoChannel(
                        index = ch.index.coerceIn(0, 7),
                        settings = ChannelSettings(
                            channel_num = ch.index.coerceIn(0, 7),
                            psk = pskBytes.toByteString(),
                            name = ch.name,
                            uplink_enabled = ch.uplinkEnabled,
                            downlink_enabled = ch.downlinkEnabled
                        ),
                        role = roleEnum
                    )
                )
            )
        }
        return transmitToRadioPayload(MeshtasticBleParser.buildAdminCommitEditPacket(myNum))
    }

    private data class RemoteAdminAuth(
        val mode: RemoteAdminAuthMode,
        val publicKeyBytes: ByteArray?,
        val channelIndex: Int,
        val pkiEncrypted: Boolean
    )

    private val pendingAdminWaiters = ConcurrentHashMap<Long, CompletableDeferred<AdminCommandWaitResult>>()
    @Volatile
    private var remoteAdminSessionPasskey: ByteArray? = null
    @Volatile
    private var remoteAdminSessionIssuedAtMs: Long = 0L
    internal var adminReplyTimeoutMs: Long = RemoteAdminSupport.DEFAULT_REPLY_TIMEOUT_MS

    private fun resolveRemoteAdminAuth(
        targetNodeNum: Long,
        publicKeyBase64: String?
    ): RemoteAdminAuth {
        val myNum = _uiState.value.myNodeNum
        val adminChIdx = _channels.value.firstOrNull { it.name.equals("admin", ignoreCase = true) }?.index
        val pkBytes = publicKeyBase64?.takeIf { it.isNotBlank() }?.let { b64 ->
            runCatching { Base64.getDecoder().decode(b64) }.getOrNull()?.takeIf { it.isNotEmpty() }
        }
        val connected = _uiState.value.status == BleConnectionStatus.CONNECTED || testToRadioSender != null
        return when {
            !connected || targetNodeNum <= 0L -> RemoteAdminAuth(RemoteAdminAuthMode.UNAVAILABLE, null, 0, false)
            myNum != null && myNum == targetNodeNum -> RemoteAdminAuth(RemoteAdminAuthMode.LOCAL, null, 0, false)
            pkBytes != null -> RemoteAdminAuth(RemoteAdminAuthMode.PKI_DM, pkBytes, 0, true)
            adminChIdx != null -> RemoteAdminAuth(RemoteAdminAuthMode.ADMIN_CHANNEL, null, adminChIdx, false)
            else -> RemoteAdminAuth(RemoteAdminAuthMode.PKI_DM, null, 0, true)
        }
    }

    private fun currentRemoteAdminAuth(): RemoteAdminAuth {
        val st = _remoteAdminState.value
        val target = st.targetNodeNum ?: return RemoteAdminAuth(RemoteAdminAuthMode.UNAVAILABLE, null, 0, false)
        return resolveRemoteAdminAuth(target, st.targetPublicKeyBase64)
    }

    private fun sessionPasskeyOrNull(): ByteArray? {
        val key = remoteAdminSessionPasskey ?: return null
        if (clockMs() - remoteAdminSessionIssuedAtMs > RemoteAdminSupport.SESSION_TTL_MS) return null
        return key
    }

    private fun rememberSessionPasskey(passkey: ByteArray?) {
        val key = passkey?.takeIf { it.isNotEmpty() } ?: return
        remoteAdminSessionPasskey = key
        remoteAdminSessionIssuedAtMs = clockMs()
        _remoteAdminState.update { it.copy(sessionReady = true) }
    }

    fun prepareRemoteAdminSession(node: MeshNode) {
        val targetNum = node.num ?: node.id.removePrefix("!").toLongOrNull(16) ?: 0L
        val auth = resolveRemoteAdminAuth(targetNum, node.publicKeyBase64)
        val initialRole = node.role?.let { r ->
            runCatching { ProtoConfig.DeviceConfig.Role.valueOf(r.uppercase(Locale.US)) }.getOrNull()
        } ?: ProtoConfig.DeviceConfig.Role.CLIENT
        remoteAdminSessionPasskey = null
        remoteAdminSessionIssuedAtMs = 0L
        pendingAdminWaiters.values.forEach { it.cancel() }
        pendingAdminWaiters.clear()
        _remoteAdminState.value = RemoteAdminUiState(
            targetNodeNum = targetNum.takeIf { it > 0L },
            targetNodeName = node.displayLongName,
            authMode = auth.mode,
            adminChannelIndex = auth.channelIndex.takeIf { auth.mode == RemoteAdminAuthMode.ADMIN_CHANNEL },
            isFetching = auth.mode != RemoteAdminAuthMode.UNAVAILABLE && targetNum > 0L,
            hwModel = node.hwModel,
            hasPkc = auth.pkiEncrypted,
            role = initialRole,
            txPowerDbm = (node.txPowerDbm?.toInt() ?: _localProfileSnapshot.value.loraConfig?.tx_power ?: 30)
                .coerceIn(HardwarePowerDefaults.MIN_TX_POWER_DBM_INT, HardwarePowerDefaults.MAX_TX_POWER_DBM_INT),
            hopLimit = _localProfileSnapshot.value.loraConfig?.hop_limit?.takeIf { it in 1..7 } ?: 3,
            ownerLongName = node.longName,
            ownerShortName = node.shortName,
            targetPublicKeyBase64 = node.publicKeyBase64,
            statusMessage = when (auth.mode) {
                RemoteAdminAuthMode.LOCAL -> "Querying the connected radio…"
                RemoteAdminAuthMode.PKI_DM -> "Opening a PKI admin session with the remote node…"
                RemoteAdminAuthMode.ADMIN_CHANNEL -> "Querying remote node via 'admin' channel (#${auth.channelIndex})…"
                RemoteAdminAuthMode.UNAVAILABLE -> "Connect the radio before using remote admin."
            }
        )
        if (targetNum > 0L && auth.mode != RemoteAdminAuthMode.UNAVAILABLE) {
            scope.launch { refreshRemoteAdminSession() }
        }
    }

    suspend fun refreshRemoteAdminSession(): Boolean {
        val st = _remoteAdminState.value
        val targetNum = st.targetNodeNum ?: return false
        val auth = currentRemoteAdminAuth()
        if (auth.mode == RemoteAdminAuthMode.UNAVAILABLE) {
            _remoteAdminState.update {
                it.copy(isFetching = false, errorMessage = "Connect the radio before using remote admin.")
            }
            return false
        }
        _remoteAdminState.update {
            it.copy(isFetching = true, errorMessage = null, statusMessage = "Requesting metadata and session passkey…")
        }
        val metadata = sendAdminAndWait(
            packetIdHint = null
        ) { packetId, passkey ->
            MeshtasticBleParser.buildAdminGetMetadataPacket(
                targetNodeNum = targetNum,
                packetId = packetId,
                channelIndex = auth.channelIndex,
                publicKeyBytes = auth.publicKeyBytes,
                sessionPasskey = passkey,
                pkiEncrypted = auth.pkiEncrypted
            )
        }
        if (!metadata.ok) {
            _remoteAdminState.update {
                it.copy(isFetching = false, errorMessage = metadata.errorMessage, statusMessage = null)
            }
            return false
        }
        sendAdminAndWait { packetId, passkey ->
            MeshtasticBleParser.buildAdminGetOwnerPacket(
                targetNodeNum = targetNum,
                packetId = packetId,
                channelIndex = auth.channelIndex,
                publicKeyBytes = auth.publicKeyBytes,
                sessionPasskey = passkey,
                pkiEncrypted = auth.pkiEncrypted
            )
        }
        sendAdminAndWait { packetId, passkey ->
            MeshtasticBleParser.buildAdminGetConfigPacket(
                targetNodeNum = targetNum,
                configType = AdminMessage.ConfigType.DEVICE_CONFIG,
                packetId = packetId,
                channelIndex = auth.channelIndex,
                publicKeyBytes = auth.publicKeyBytes,
                sessionPasskey = passkey,
                pkiEncrypted = auth.pkiEncrypted
            )
        }
        sendAdminAndWait { packetId, passkey ->
            MeshtasticBleParser.buildAdminGetConfigPacket(
                targetNodeNum = targetNum,
                configType = AdminMessage.ConfigType.LORA_CONFIG,
                packetId = packetId,
                channelIndex = auth.channelIndex,
                publicKeyBytes = auth.publicKeyBytes,
                sessionPasskey = passkey,
                pkiEncrypted = auth.pkiEncrypted
            )
        }
        sendAdminAndWait { packetId, passkey ->
            MeshtasticBleParser.buildAdminGetConfigPacket(
                targetNodeNum = targetNum,
                configType = AdminMessage.ConfigType.POSITION_CONFIG,
                packetId = packetId,
                channelIndex = auth.channelIndex,
                publicKeyBytes = auth.publicKeyBytes,
                sessionPasskey = passkey,
                pkiEncrypted = auth.pkiEncrypted
            )
        }
        sendAdminAndWait { packetId, passkey ->
            MeshtasticBleParser.buildAdminGetModuleConfigPacket(
                targetNodeNum = targetNum,
                moduleType = AdminMessage.ModuleConfigType.TELEMETRY_CONFIG,
                packetId = packetId,
                channelIndex = auth.channelIndex,
                publicKeyBytes = auth.publicKeyBytes,
                sessionPasskey = passkey,
                pkiEncrypted = auth.pkiEncrypted
            )
        }
        sendAdminAndWait { packetId, passkey ->
            MeshtasticBleParser.buildAdminGetModuleConfigPacket(
                targetNodeNum = targetNum,
                moduleType = AdminMessage.ModuleConfigType.MQTT_CONFIG,
                packetId = packetId,
                channelIndex = auth.channelIndex,
                publicKeyBytes = auth.publicKeyBytes,
                sessionPasskey = passkey,
                pkiEncrypted = auth.pkiEncrypted
            )
        }
        val ready = _remoteAdminState.value.remoteDeviceConfig != null ||
            _remoteAdminState.value.firmwareVersion != null ||
            sessionPasskeyOrNull() != null ||
            auth.mode == RemoteAdminAuthMode.LOCAL
        _remoteAdminState.update {
            it.copy(
                isFetching = false,
                sessionReady = sessionPasskeyOrNull() != null || auth.mode == RemoteAdminAuthMode.LOCAL,
                statusMessage = if (ready) "Remote config synchronized." else it.statusMessage,
                errorMessage = if (ready) null else (it.errorMessage ?: RemoteAdminSupport.explainTimeout(auth.mode))
            )
        }
        return ready
    }

    private data class AdminCommandWaitResult(
        val ok: Boolean,
        val errorMessage: String? = null,
        val adminResponse: AdminResponseEvent? = null
    )

    private suspend fun sendAdminAndWait(
        packetIdHint: Int? = null,
        requireRemoteSession: Boolean = false,
        build: (packetId: Int, sessionPasskey: ByteArray?) -> ByteArray
    ): AdminCommandWaitResult {
        val auth = currentRemoteAdminAuth()
        if (requireRemoteSession && auth.mode != RemoteAdminAuthMode.LOCAL && sessionPasskeyOrNull() == null) {
            val opened = refreshRemoteAdminSession()
            if (!opened && sessionPasskeyOrNull() == null && auth.mode != RemoteAdminAuthMode.LOCAL) {
                return AdminCommandWaitResult(false, _remoteAdminState.value.errorMessage ?: RemoteAdminSupport.explainTimeout(auth.mode))
            }
        }
        val packetId = packetIdHint?.takeIf { it > 0 } ?: Random.nextInt(1, Int.MAX_VALUE)
        val unsignedId = MeshtasticBleParser.unsignedNodeNum(packetId)
        val deferred = CompletableDeferred<AdminCommandWaitResult>()
        pendingAdminWaiters[unsignedId] = deferred
        val wrote = transmitToRadioPayload(build(packetId, sessionPasskeyOrNull()))
        if (!wrote) {
            pendingAdminWaiters.remove(unsignedId)
            return AdminCommandWaitResult(false, "Failed to transmit the admin packet over BLE.")
        }
        val result = withTimeoutOrNull(adminReplyTimeoutMs) { deferred.await() }
        pendingAdminWaiters.remove(unsignedId)
        return result ?: AdminCommandWaitResult(false, RemoteAdminSupport.explainTimeout(auth.mode))
    }

    private fun completeAdminWaiter(requestId: Long, result: AdminCommandWaitResult) {
        if (requestId == 0L) return
        pendingAdminWaiters.remove(requestId)?.complete(result)
    }

    fun updateRemoteAdminDraft(
        role: ProtoConfig.DeviceConfig.Role? = null,
        hopLimit: Int? = null,
        txPowerDbm: Int? = null,
        deviceIntervalSec: Int? = null,
        envIntervalSec: Int? = null
    ) {
        _remoteAdminState.update { cur ->
            cur.copy(
                role = role ?: cur.role,
                hopLimit = hopLimit?.coerceIn(1, 7) ?: cur.hopLimit,
                txPowerDbm = txPowerDbm?.coerceIn(
                    HardwarePowerDefaults.MIN_TX_POWER_DBM_INT,
                    HardwarePowerDefaults.MAX_TX_POWER_DBM_INT
                ) ?: cur.txPowerDbm,
                deviceTelemetryIntervalSec = deviceIntervalSec?.coerceIn(30, 86_400) ?: cur.deviceTelemetryIntervalSec,
                envTelemetryIntervalSec = envIntervalSec?.coerceIn(30, 86_400) ?: cur.envTelemetryIntervalSec
            )
        }
    }

    fun updateRemoteAdminOwnerDraft(longName: String? = null, shortName: String? = null) {
        _remoteAdminState.update { cur ->
            cur.copy(
                ownerLongName = longName?.take(39) ?: cur.ownerLongName,
                ownerShortName = shortName?.take(4) ?: cur.ownerShortName
            )
        }
    }

    suspend fun applyRemoteAdminConfig(publicKeyBase64: String? = null): Boolean {
        val st = _remoteAdminState.value
        val targetNum = st.targetNodeNum ?: return false
        if (!publicKeyBase64.isNullOrBlank() && st.targetPublicKeyBase64.isNullOrBlank()) {
            _remoteAdminState.update { it.copy(targetPublicKeyBase64 = publicKeyBase64) }
        }
        val auth = currentRemoteAdminAuth()
        if (auth.mode == RemoteAdminAuthMode.UNAVAILABLE) {
            _remoteAdminState.update { it.copy(errorMessage = "Connect the radio before applying remote config.") }
            return false
        }
        _remoteAdminState.update { it.copy(isApplying = true, errorMessage = null, statusMessage = "Applying remote config with session passkey…") }
        val baseDev = st.remoteDeviceConfig ?: ProtoConfig.DeviceConfig()
        val nextDev = baseDev.copy(role = st.role)
        val baseLora = st.remoteLoraConfig ?: _localProfileSnapshot.value.loraConfig ?: ProtoConfig.LoRaConfig()
        val nextLora = baseLora.copy(
            hop_limit = st.hopLimit.coerceIn(1, 7),
            tx_power = st.txPowerDbm.coerceIn(
                HardwarePowerDefaults.MIN_TX_POWER_DBM_INT,
                HardwarePowerDefaults.MAX_TX_POWER_DBM_INT
            )
        )
        val baseTelem = st.remoteTelemetryConfig ?: ModuleConfig.TelemetryConfig()
        val nextTelem = baseTelem.copy(
            device_update_interval = st.deviceTelemetryIntervalSec,
            environment_update_interval = st.envTelemetryIntervalSec
        )

        val steps = listOf(
            sendAdminAndWait(requireRemoteSession = true) { packetId, passkey ->
                MeshtasticBleParser.buildAdminBeginEditPacket(
                    targetNum, packetId, auth.channelIndex, auth.publicKeyBytes, passkey, auth.pkiEncrypted
                )
            },
            sendAdminAndWait(requireRemoteSession = true) { packetId, passkey ->
                MeshtasticBleParser.buildAdminSetConfigPacket(
                    targetNum, ProtoConfig(device = nextDev), packetId, auth.channelIndex, auth.publicKeyBytes, passkey, auth.pkiEncrypted
                )
            },
            sendAdminAndWait(requireRemoteSession = true) { packetId, passkey ->
                MeshtasticBleParser.buildAdminSetConfigPacket(
                    targetNum, ProtoConfig(lora = nextLora), packetId, auth.channelIndex, auth.publicKeyBytes, passkey, auth.pkiEncrypted
                )
            },
            sendAdminAndWait(requireRemoteSession = true) { packetId, passkey ->
                MeshtasticBleParser.buildAdminSetModuleConfigPacket(
                    targetNum, ModuleConfig(telemetry = nextTelem), packetId, auth.channelIndex, auth.publicKeyBytes, passkey, auth.pkiEncrypted
                )
            },
            sendAdminAndWait(requireRemoteSession = true) { packetId, passkey ->
                MeshtasticBleParser.buildAdminCommitEditPacket(
                    targetNum, packetId, auth.channelIndex, auth.publicKeyBytes, passkey, auth.pkiEncrypted
                )
            }
        )
        val failed = steps.firstOrNull { !it.ok }
        _remoteAdminState.update {
            it.copy(
                isApplying = false,
                statusMessage = if (failed == null) "Remote config committed." else null,
                errorMessage = failed?.errorMessage
            )
        }
        return failed == null
    }

    suspend fun setRemoteAdminOwner(longName: String, shortName: String): Boolean {
        val targetNum = _remoteAdminState.value.targetNodeNum ?: return false
        val auth = currentRemoteAdminAuth()
        if (auth.mode == RemoteAdminAuthMode.UNAVAILABLE) return false
        _remoteAdminState.update {
            it.copy(
                isApplying = true,
                ownerLongName = longName.take(39),
                ownerShortName = shortName.take(4),
                errorMessage = null,
                statusMessage = "Setting owner name…"
            )
        }
        val result = sendAdminAndWait(requireRemoteSession = true) { packetId, passkey ->
            MeshtasticBleParser.buildAdminSetOwnerPacket(
                targetNodeNum = targetNum,
                longName = longName,
                shortName = shortName,
                packetId = packetId,
                channelIndex = auth.channelIndex,
                publicKeyBytes = auth.publicKeyBytes,
                sessionPasskey = passkey,
                pkiEncrypted = auth.pkiEncrypted
            )
        }
        _remoteAdminState.update {
            it.copy(
                isApplying = false,
                statusMessage = if (result.ok) "Owner name updated." else null,
                errorMessage = result.errorMessage
            )
        }
        return result.ok
    }

    suspend fun rebootRemoteAdminNode(publicKeyBase64: String? = null, seconds: Int = 5): Boolean {
        val st = _remoteAdminState.value
        val targetNum = st.targetNodeNum ?: return false
        if (!publicKeyBase64.isNullOrBlank() && st.targetPublicKeyBase64.isNullOrBlank()) {
            _remoteAdminState.update { it.copy(targetPublicKeyBase64 = publicKeyBase64) }
        }
        val auth = currentRemoteAdminAuth()
        if (auth.mode == RemoteAdminAuthMode.UNAVAILABLE) {
            _remoteAdminState.update { it.copy(errorMessage = "Connect the radio before rebooting.") }
            return false
        }
        _remoteAdminState.update { it.copy(isApplying = true, errorMessage = null, statusMessage = "Sending reboot…") }
        val result = sendAdminAndWait(requireRemoteSession = true) { packetId, passkey ->
            MeshtasticBleParser.buildAdminRebootPacket(
                targetNodeNum = targetNum,
                seconds = seconds,
                packetId = packetId,
                channelIndex = auth.channelIndex,
                publicKeyBytes = auth.publicKeyBytes,
                sessionPasskey = passkey,
                pkiEncrypted = auth.pkiEncrypted
            )
        }
        _remoteAdminState.update {
            it.copy(
                isApplying = false,
                statusMessage = if (result.ok) "Reboot accepted (${seconds}s delay)." else null,
                errorMessage = result.errorMessage
            )
        }
        return result.ok
    }

    private fun localRadioTarget(): Long? = _uiState.value.myNodeNum

    fun markUsbSerialConnected() {
        _uiState.update {
            it.copy(
                status = BleConnectionStatus.CONNECTED,
                connectedDeviceName = it.connectedDeviceName ?: "USB serial radio"
            )
        }
    }

    suspend fun refreshLocalRadioConfigs(): Boolean {
        val target = localRadioTarget() ?: return false
        val configTypes = listOf(
            org.meshtastic.proto.AdminMessage.ConfigType.DEVICE_CONFIG,
            org.meshtastic.proto.AdminMessage.ConfigType.POSITION_CONFIG,
            org.meshtastic.proto.AdminMessage.ConfigType.POWER_CONFIG,
            org.meshtastic.proto.AdminMessage.ConfigType.NETWORK_CONFIG,
            org.meshtastic.proto.AdminMessage.ConfigType.DISPLAY_CONFIG,
            org.meshtastic.proto.AdminMessage.ConfigType.LORA_CONFIG,
            org.meshtastic.proto.AdminMessage.ConfigType.BLUETOOTH_CONFIG,
            org.meshtastic.proto.AdminMessage.ConfigType.SECURITY_CONFIG
        )
        val moduleTypes = listOf(
            org.meshtastic.proto.AdminMessage.ModuleConfigType.MQTT_CONFIG,
            org.meshtastic.proto.AdminMessage.ModuleConfigType.SERIAL_CONFIG,
            org.meshtastic.proto.AdminMessage.ModuleConfigType.EXTNOTIF_CONFIG,
            org.meshtastic.proto.AdminMessage.ModuleConfigType.STOREFORWARD_CONFIG,
            org.meshtastic.proto.AdminMessage.ModuleConfigType.RANGETEST_CONFIG,
            org.meshtastic.proto.AdminMessage.ModuleConfigType.TELEMETRY_CONFIG,
            org.meshtastic.proto.AdminMessage.ModuleConfigType.CANNEDMSG_CONFIG,
            org.meshtastic.proto.AdminMessage.ModuleConfigType.NEIGHBORINFO_CONFIG,
            org.meshtastic.proto.AdminMessage.ModuleConfigType.DETECTIONSENSOR_CONFIG,
            org.meshtastic.proto.AdminMessage.ModuleConfigType.PAXCOUNTER_CONFIG
        )
        var anyOk = sendAdminAndWait { packetId, passkey ->
            MeshtasticBleParser.buildAdminGetOwnerPacket(
                targetNodeNum = target,
                packetId = packetId,
                sessionPasskey = passkey,
                pkiEncrypted = false
            )
        }.ok
        configTypes.forEach { type ->
            val ok = sendAdminAndWait { packetId, passkey ->
                MeshtasticBleParser.buildAdminGetConfigPacket(
                    targetNodeNum = target,
                    configType = type,
                    packetId = packetId,
                    sessionPasskey = passkey,
                    pkiEncrypted = false
                )
            }.ok
            anyOk = anyOk || ok
        }
        moduleTypes.forEach { type ->
            val ok = sendAdminAndWait { packetId, passkey ->
                MeshtasticBleParser.buildAdminGetModuleConfigPacket(
                    targetNodeNum = target,
                    moduleType = type,
                    packetId = packetId,
                    sessionPasskey = passkey,
                    pkiEncrypted = false
                )
            }.ok
            anyOk = anyOk || ok
        }
        return anyOk
    }

    suspend fun applyLocalRadioConfig(config: ProtoConfig): Boolean {
        val target = localRadioTarget() ?: return false
        val result = sendAdminAndWait { packetId, passkey ->
            MeshtasticBleParser.buildAdminSetConfigPacket(
                targetNodeNum = target,
                config = config,
                packetId = packetId,
                sessionPasskey = passkey,
                pkiEncrypted = false
            )
        }
        if (result.ok) {
            _localProfileSnapshot.update { snap ->
                snap.copy(
                    deviceConfig = config.device ?: snap.deviceConfig,
                    loraConfig = config.lora ?: snap.loraConfig,
                    positionConfig = config.position ?: snap.positionConfig,
                    powerConfig = config.power ?: snap.powerConfig,
                    networkConfig = config.network ?: snap.networkConfig,
                    displayConfig = config.display ?: snap.displayConfig,
                    bluetoothConfig = config.bluetooth ?: snap.bluetoothConfig,
                    securityConfig = config.security ?: snap.securityConfig,
                    capturedAtMs = clockMs()
                )
            }
        }
        return result.ok
    }

    suspend fun applyReducedPrimaryChannelPrecision(
        precisionBits: Int = PublicExperienceStore.REDUCED_POSITION_PRECISION_BITS
    ): Boolean {
        val target = localRadioTarget() ?: return false
        val primary = _localProfileSnapshot.value.channels.firstOrNull { it.index == 0 } ?: return false
        val pskBytes = runCatching {
            if (primary.pskBase64.isBlank()) ByteArray(0) else Base64.getDecoder().decode(primary.pskBase64)
        }.getOrDefault(ByteArray(0))
        val result = sendAdminAndWait { packetId, passkey ->
            MeshtasticBleParser.buildAdminSetChannelPacket(
                targetNodeNum = target,
                channel = ProtoChannel(
                    index = 0,
                    settings = ChannelSettings(
                        psk = pskBytes.toByteString(),
                        name = primary.name,
                        uplink_enabled = primary.uplinkEnabled,
                        downlink_enabled = primary.downlinkEnabled,
                        module_settings = ModuleSettings(position_precision = precisionBits.coerceIn(12, 32))
                    ),
                    role = ProtoChannel.Role.PRIMARY
                ),
                packetId = packetId,
                sessionPasskey = passkey,
                pkiEncrypted = false
            )
        }
        return result.ok
    }

    suspend fun applyLocalModuleConfig(moduleConfig: ModuleConfig): Boolean {
        val target = localRadioTarget() ?: return false
        val result = sendAdminAndWait { packetId, passkey ->
            MeshtasticBleParser.buildAdminSetModuleConfigPacket(
                targetNodeNum = target,
                moduleConfig = moduleConfig,
                packetId = packetId,
                sessionPasskey = passkey,
                pkiEncrypted = false
            )
        }
        if (result.ok) {
            _localProfileSnapshot.update { snap ->
                snap.copy(
                    telemetryConfig = moduleConfig.telemetry ?: snap.telemetryConfig,
                    mqttConfig = moduleConfig.mqtt ?: snap.mqttConfig,
                    serialConfig = moduleConfig.serial ?: snap.serialConfig,
                    externalNotificationConfig = moduleConfig.external_notification ?: snap.externalNotificationConfig,
                    storeForwardConfig = moduleConfig.store_forward ?: snap.storeForwardConfig,
                    rangeTestConfig = moduleConfig.range_test ?: snap.rangeTestConfig,
                    cannedMessageConfig = moduleConfig.canned_message ?: snap.cannedMessageConfig,
                    neighborInfoConfig = moduleConfig.neighbor_info ?: snap.neighborInfoConfig,
                    detectionSensorConfig = moduleConfig.detection_sensor ?: snap.detectionSensorConfig,
                    paxcounterConfig = moduleConfig.paxcounter ?: snap.paxcounterConfig,
                    capturedAtMs = clockMs()
                )
            }
        }
        return result.ok
    }

    suspend fun setLocalOwner(longName: String, shortName: String): Boolean {
        val target = localRadioTarget() ?: return false
        val result = sendAdminAndWait { packetId, passkey ->
            MeshtasticBleParser.buildAdminSetOwnerPacket(
                targetNodeNum = target,
                longName = longName,
                shortName = shortName,
                packetId = packetId,
                sessionPasskey = passkey,
                pkiEncrypted = false
            )
        }
        if (result.ok) {
            _localProfileSnapshot.update {
                it.copy(ownerLongName = longName, ownerShortName = shortName, capturedAtMs = clockMs())
            }
        }
        return result.ok
    }

    suspend fun runLocalAdminAction(action: LocalRadioAdminAction): Boolean {
        val target = localRadioTarget() ?: return false
        return sendAdminAndWait { packetId, passkey ->
            when (action) {
                LocalRadioAdminAction.REBOOT -> MeshtasticBleParser.buildAdminRebootPacket(target, packetId = packetId, sessionPasskey = passkey, pkiEncrypted = false)
                LocalRadioAdminAction.SHUTDOWN -> MeshtasticBleParser.buildAdminShutdownPacket(target, packetId = packetId, sessionPasskey = passkey, pkiEncrypted = false)
                LocalRadioAdminAction.FACTORY_RESET_CONFIG -> MeshtasticBleParser.buildAdminFactoryResetConfigPacket(target, packetId = packetId, sessionPasskey = passkey, pkiEncrypted = false)
                LocalRadioAdminAction.FACTORY_RESET_DEVICE -> MeshtasticBleParser.buildAdminFactoryResetDevicePacket(target, packetId = packetId, sessionPasskey = passkey, pkiEncrypted = false)
                LocalRadioAdminAction.NODEDB_RESET -> MeshtasticBleParser.buildAdminNodeDbResetPacket(target, packetId = packetId, sessionPasskey = passkey, pkiEncrypted = false)
            }
        }.ok
    }

    suspend fun setLocalFixedPosition(latitude: Double, longitude: Double, altitudeMeters: Int? = null): Boolean {
        val target = localRadioTarget() ?: return false
        return sendAdminAndWait { packetId, passkey ->
            MeshtasticBleParser.buildAdminSetFixedPositionPacket(
                targetNodeNum = target,
                latitude = latitude,
                longitude = longitude,
                altitudeMeters = altitudeMeters,
                packetId = packetId,
                sessionPasskey = passkey,
                pkiEncrypted = false
            )
        }.ok
    }

    suspend fun removeLocalFixedPosition(): Boolean {
        val target = localRadioTarget() ?: return false
        return sendAdminAndWait { packetId, passkey ->
            MeshtasticBleParser.buildAdminRemoveFixedPositionPacket(
                targetNodeNum = target,
                packetId = packetId,
                sessionPasskey = passkey,
                pkiEncrypted = false
            )
        }.ok
    }

    suspend fun sharePhonePositionWithRadio(latitude: Double, longitude: Double, altitudeMeters: Int? = null): Boolean {
        val target = localRadioTarget()?.toInt() ?: return false
        return transmitToRadioPayload(
            MeshtasticBleParser.buildPhonePositionPacket(target, latitude, longitude, altitudeMeters)
        )
    }

    suspend fun sendWaypoint(waypoint: org.meshtastic.proto.Waypoint, channelIndex: Int = 0): Boolean {
        return transmitToRadioPayload(MeshtasticBleParser.buildWaypointPacket(waypoint, channelIndex))
    }

    fun sendTapback(emoji: String, replyToPacketId: Long, recipientNodeNum: Long, channelIndex: Int): Long {
        val packetId = Random.nextInt(1, Int.MAX_VALUE)
        val payload = MeshtasticBleParser.buildTapbackPacket(
            emoji = emoji,
            replyToPacketId = replyToPacketId.toInt(),
            recipientNodeNum = recipientNodeNum,
            channelIndex = channelIndex,
            packetId = packetId
        )
        scope.launch { transmitToRadioPayload(payload) }
        return MeshtasticBleParser.unsignedNodeNum(packetId)
    }

    suspend fun requestRemoteAdminPosition(): Boolean {
        val targetNum = _remoteAdminState.value.targetNodeNum ?: return false
        _remoteAdminState.update { it.copy(errorMessage = null, statusMessage = "Requesting position…") }
        val packetId = Random.nextInt(1, Int.MAX_VALUE)
        val unsignedId = MeshtasticBleParser.unsignedNodeNum(packetId)
        val deferred = CompletableDeferred<AdminCommandWaitResult>()
        pendingAdminWaiters[unsignedId] = deferred
        val wrote = transmitToRadioPayload(
            MeshtasticBleParser.buildPositionRequestPacket(targetNum.toInt(), packetId)
        )
        if (!wrote) {
            pendingAdminWaiters.remove(unsignedId)
            _remoteAdminState.update { it.copy(errorMessage = "Failed to transmit the position request.", statusMessage = null) }
            return false
        }
        val result = withTimeoutOrNull(adminReplyTimeoutMs) { deferred.await() }
            ?: AdminCommandWaitResult(false, "Timed out waiting for a position reply from the remote node.")
        pendingAdminWaiters.remove(unsignedId)
        _remoteAdminState.update {
            it.copy(
                statusMessage = if (result.ok) "Position request acknowledged." else null,
                errorMessage = result.errorMessage
            )
        }
        return result.ok
    }

    fun requestRemoteAdminTraceroute(): Boolean {
        val targetNum = _remoteAdminState.value.targetNodeNum ?: return false
        val packetId = requestTraceroute(targetNum)
        val ok = packetId != 0L
        _remoteAdminState.update {
            it.copy(
                statusMessage = if (ok) "Traceroute sent. Watch the map for the reply." else null,
                errorMessage = if (!ok) "Could not send traceroute. Check BLE connection and cooldown." else null
            )
        }
        return ok
    }

    private fun handleHandshakeAndAdminDiagnostics(diagnostic: FromRadioDiagnosticResult) {
        diagnostic.rangeTestRx?.let(::recordRangeTestRxEvent)

        diagnostic.fromRadioConfig?.let { cfg ->
            _localProfileSnapshot.update { snap ->
                snap.copy(
                    deviceConfig = cfg.device ?: snap.deviceConfig,
                    loraConfig = cfg.lora ?: snap.loraConfig,
                    positionConfig = cfg.position ?: snap.positionConfig,
                    powerConfig = cfg.power ?: snap.powerConfig,
                    networkConfig = cfg.network ?: snap.networkConfig,
                    displayConfig = cfg.display ?: snap.displayConfig,
                    bluetoothConfig = cfg.bluetooth ?: snap.bluetoothConfig,
                    securityConfig = cfg.security ?: snap.securityConfig,
                    capturedAtMs = clockMs()
                )
            }
            cfg.lora?.let { lora ->
                radioLoraConfigHandler?.invoke(lora)
            }
        }
        diagnostic.fromRadioModuleConfig?.let { modCfg ->
            _localProfileSnapshot.update { snap ->
                snap.copy(
                    telemetryConfig = modCfg.telemetry ?: snap.telemetryConfig,
                    mqttConfig = modCfg.mqtt ?: snap.mqttConfig,
                    serialConfig = modCfg.serial ?: snap.serialConfig,
                    externalNotificationConfig = modCfg.external_notification ?: snap.externalNotificationConfig,
                    storeForwardConfig = modCfg.store_forward ?: snap.storeForwardConfig,
                    rangeTestConfig = modCfg.range_test ?: snap.rangeTestConfig,
                    cannedMessageConfig = modCfg.canned_message ?: snap.cannedMessageConfig,
                    neighborInfoConfig = modCfg.neighbor_info ?: snap.neighborInfoConfig,
                    detectionSensorConfig = modCfg.detection_sensor ?: snap.detectionSensorConfig,
                    paxcounterConfig = modCfg.paxcounter ?: snap.paxcounterConfig,
                    capturedAtMs = clockMs()
                )
            }
            modCfg.mqtt?.let { mqtt ->
                _localMqttEnabled.value = mqtt.enabled
                _localMqttProxyToClient.value = mqtt.proxy_to_client_enabled
                _localMqttAddress.value = mqtt.address.takeIf { it.isNotBlank() }
            }
        }
        diagnostic.fromRadioMetadata?.let { meta ->
            _localProfileSnapshot.update { snap ->
                snap.copy(
                    firmwareVersion = meta.firmwareVersion ?: snap.firmwareVersion,
                    hwModel = meta.hwModel ?: snap.hwModel,
                    metadata = meta,
                    capturedAtMs = clockMs()
                )
            }
            meta.firmwareVersion?.takeIf { it.isNotBlank() }?.let { fw ->
                _uiState.update { it.copy(firmwareVersion = fw) }
            }
        }
        diagnostic.fromRadioChannel?.let { ch ->
            val pskB64 = Base64.getEncoder().encodeToString(ch.pskBytes)
            val item = RadioChannelProfileItem(
                index = ch.index,
                name = ch.name,
                role = ch.role,
                pskBase64 = pskB64,
                uplinkEnabled = ch.uplinkEnabled,
                downlinkEnabled = ch.downlinkEnabled
            )
            synchronized(channelSlotsLock) {
                capturedChannelSlots[ch.index] = item
                val sorted = capturedChannelSlots.entries.sortedBy { it.key }.map { it.value }
                _localProfileSnapshot.update { it.copy(channels = sorted, capturedAtMs = clockMs()) }
            }
            if (ch.index == 0) {
                val rawBlank = (diagnostic.event as? ParsedFromRadioEvent.ChannelConfigEvent)?.rawNameBlank == true
                radioPrimaryChannelHandler?.invoke(if (rawBlank) null else ch.name)
            }
        }
        diagnostic.adminResponse?.let { admin ->
            rememberSessionPasskey(admin.sessionPasskey)
            val myNum = _uiState.value.myNodeNum
            if (myNum != null && (admin.fromNodeNum == myNum || admin.fromNodeNum == 0L)) {
                admin.config?.let { cfg ->
                    _localProfileSnapshot.update { snap ->
                        snap.copy(
                            deviceConfig = cfg.device ?: snap.deviceConfig,
                            loraConfig = cfg.lora ?: snap.loraConfig,
                            positionConfig = cfg.position ?: snap.positionConfig,
                            powerConfig = cfg.power ?: snap.powerConfig,
                            networkConfig = cfg.network ?: snap.networkConfig,
                            displayConfig = cfg.display ?: snap.displayConfig,
                            bluetoothConfig = cfg.bluetooth ?: snap.bluetoothConfig,
                            securityConfig = cfg.security ?: snap.securityConfig,
                            capturedAtMs = clockMs()
                        )
                    }
                }
                if (!admin.ownerLongName.isNullOrBlank() || !admin.ownerShortName.isNullOrBlank()) {
                    _localProfileSnapshot.update { snap ->
                        snap.copy(
                            ownerLongName = admin.ownerLongName ?: snap.ownerLongName,
                            ownerShortName = admin.ownerShortName ?: snap.ownerShortName,
                            capturedAtMs = clockMs()
                        )
                    }
                }
                admin.moduleConfig?.let { modCfg ->
                    _localProfileSnapshot.update { snap ->
                        snap.copy(
                            telemetryConfig = modCfg.telemetry ?: snap.telemetryConfig,
                            mqttConfig = modCfg.mqtt ?: snap.mqttConfig,
                            serialConfig = modCfg.serial ?: snap.serialConfig,
                            externalNotificationConfig = modCfg.external_notification ?: snap.externalNotificationConfig,
                            storeForwardConfig = modCfg.store_forward ?: snap.storeForwardConfig,
                            rangeTestConfig = modCfg.range_test ?: snap.rangeTestConfig,
                            cannedMessageConfig = modCfg.canned_message ?: snap.cannedMessageConfig,
                            neighborInfoConfig = modCfg.neighbor_info ?: snap.neighborInfoConfig,
                            detectionSensorConfig = modCfg.detection_sensor ?: snap.detectionSensorConfig,
                            paxcounterConfig = modCfg.paxcounter ?: snap.paxcounterConfig,
                            capturedAtMs = clockMs()
                        )
                    }
                }
            }
            val activeTarget = _remoteAdminState.value.targetNodeNum
            val fromMatchesTarget = activeTarget != null && (
                admin.fromNodeNum == activeTarget ||
                    admin.fromNodeNum == 0L ||
                    (myNum != null && activeTarget == myNum && admin.fromNodeNum == myNum)
                )
            if (fromMatchesTarget) {
                _remoteAdminState.update { cur ->
                    val devCfg = admin.config?.device ?: cur.remoteDeviceConfig
                    val loraCfg = admin.config?.lora ?: cur.remoteLoraConfig
                    val posCfg = admin.config?.position ?: cur.remotePositionConfig
                    val telemCfg = admin.moduleConfig?.telemetry ?: cur.remoteTelemetryConfig
                    val mqttCfg = admin.moduleConfig?.mqtt ?: cur.remoteMqttConfig
                    cur.copy(
                        firmwareVersion = admin.deviceMetadata?.firmwareVersion ?: cur.firmwareVersion,
                        hwModel = admin.deviceMetadata?.hwModel ?: cur.hwModel,
                        hasPkc = admin.deviceMetadata?.hasPkc ?: cur.hasPkc,
                        remoteDeviceConfig = devCfg,
                        remoteLoraConfig = loraCfg,
                        remotePositionConfig = posCfg,
                        remoteTelemetryConfig = telemCfg,
                        remoteMqttConfig = mqttCfg,
                        role = devCfg?.role ?: cur.role,
                        hopLimit = loraCfg?.hop_limit?.takeIf { it in 1..7 } ?: cur.hopLimit,
                        txPowerDbm = loraCfg?.tx_power?.takeIf { it > 0 } ?: cur.txPowerDbm,
                        deviceTelemetryIntervalSec = telemCfg?.device_update_interval?.takeIf { it > 0 } ?: cur.deviceTelemetryIntervalSec,
                        envTelemetryIntervalSec = telemCfg?.environment_update_interval?.takeIf { it > 0 } ?: cur.envTelemetryIntervalSec,
                        ownerLongName = admin.ownerLongName ?: cur.ownerLongName,
                        ownerShortName = admin.ownerShortName ?: cur.ownerShortName,
                        sessionReady = sessionPasskeyOrNull() != null || cur.authMode == RemoteAdminAuthMode.LOCAL,
                        statusMessage = "Remote config synchronized."
                    )
                }
            }
            completeAdminWaiter(
                requestId = admin.requestId.takeIf { it != 0L } ?: admin.packetId,
                result = AdminCommandWaitResult(ok = true, adminResponse = admin)
            )
        }
        diagnostic.routingReceipt?.let { receipt ->
            if (!receipt.isNoneError) {
                completeAdminWaiter(
                    requestId = receipt.requestId,
                    result = AdminCommandWaitResult(
                        ok = false,
                        errorMessage = RemoteAdminSupport.explainRoutingError(receipt.errorReason)
                    )
                )
                val activeTarget = _remoteAdminState.value.targetNodeNum
                if (activeTarget != null) {
                    _remoteAdminState.update {
                        it.copy(
                            isFetching = false,
                            isApplying = false,
                            errorMessage = RemoteAdminSupport.explainRoutingError(receipt.errorReason),
                            statusMessage = null
                        )
                    }
                }
            } else {
                completeAdminWaiter(
                    requestId = receipt.requestId,
                    result = AdminCommandWaitResult(ok = true)
                )
            }
        }
        diagnostic.packetEvent?.takeIf { it.portNum == org.meshtastic.proto.PortNum.POSITION_APP.value }?.let { pkt ->
            completeAdminWaiter(
                requestId = 0L,
                result = AdminCommandWaitResult(ok = true)
            )
            val pendingPos = pendingAdminWaiters.entries.firstOrNull()
            if (pendingPos != null && MeshtasticBleParser.unsignedNodeNum(pkt.fromNodeNum) == (_remoteAdminState.value.targetNodeNum ?: -1L)) {
                pendingAdminWaiters.remove(pendingPos.key)?.complete(AdminCommandWaitResult(ok = true))
                _remoteAdminState.update { it.copy(statusMessage = "Position reply received.", errorMessage = null) }
            }
        }
    }

    /**
     * Queues a UTF-8 `TEXT_MESSAGE_APP` packet (`want_ack = true`) for BLE `ToRadio` transmission
     * and synchronously returns the non-zero unsigned 32-bit `packetId` so the caller can persist
     * and track `ROUTING_APP` receipts immediately.
     */
    fun sendMeshTextMessage(
        text: String,
        recipientNodeNum: Long = MeshMessageEntity.BROADCAST_NODE_NUM,
        channelIndex: Int = 0,
        hopLimit: Int? = null,
        explicitPacketId: Int? = null
    ): Long {
        val rawPacketId = explicitPacketId?.takeIf { it != 0 } ?: Random.nextInt(1, Int.MAX_VALUE)
        val unsignedPacketId = MeshtasticBleParser.unsignedNodeNum(rawPacketId)
        val resolvedHopLimit = (hopLimit ?: activeDefaultHopLimit).coerceIn(1, 7)
        val payload = MeshtasticBleParser.buildTextMessagePacket(
            text = text,
            recipientNodeNum = recipientNodeNum,
            channelIndex = channelIndex,
            packetId = rawPacketId,
            hopLimit = resolvedHopLimit
        )
        scope.launch {
            val wrote = transmitToRadioPayload(payload)
            if (!wrote) {
                _outgoingSendFailures.tryEmit(unsignedPacketId)
            }
        }
        return unsignedPacketId
    }

    internal suspend fun transmitToRadioPayload(payload: ByteArray): Boolean {
        testToRadioSender?.let { customSender ->
            return runCatching { customSender(payload) }.getOrDefault(false)
        }
        usbSerialSender?.let { usbSender ->
            return runCatching { usbSender(payload) }.getOrDefault(false)
        }
        if (_uiState.value.status != BleConnectionStatus.CONNECTED || !shouldStayConnected) {
            return false
        }
        val gatt = activeGatt ?: return false
        val queue = activeGattQueue ?: return false
        val toRadioChar = activeToRadioChar ?: return false

        val wrote = runCatching {
            queue.execute {
                writeCharacteristicBytesLocked(gatt, toRadioChar, payload)
            }
        }.getOrDefault(false)
        if (wrote) {
            fromNumChannel.trySend(Unit)
        }
        return wrote
    }

    private fun updateChannelFromConfig(
        channel: MeshChannelConfig,
        rawNameBlank: Boolean
    ) {
        val resolvedName = if (channel.index == 0 && rawNameBlank) {
            activeModemPresetLabel
        } else {
            channel.name
        }
        synchronized(channelSlotsLock) {
            channelSlots[channel.index] = channel.copy(name = resolvedName) to rawNameBlank
            rebuildPublishedChannelsLocked()
        }
    }

    private fun updateLoraConfigPreset(presetLabel: String, defaultHopLimit: Int) {
        activeModemPresetLabel = presetLabel
        activeDefaultHopLimit = defaultHopLimit.coerceIn(1, 7)
        synchronized(channelSlotsLock) {
            val existingZero = channelSlots[0]
            if (existingZero != null && existingZero.second) {
                channelSlots[0] = existingZero.first.copy(name = presetLabel) to true
            }
            rebuildPublishedChannelsLocked()
        }
    }

    private fun rebuildPublishedChannelsLocked() {
        val active = channelSlots.entries
            .sortedBy { it.key }
            .map { it.value.first }
            .filter { !it.isDisabled }
        _channels.value = if (active.isNotEmpty()) {
            active
        } else {
            listOf(MeshChannelConfig(index = 0, name = activeModemPresetLabel, role = "PRIMARY"))
        }
    }

    internal fun setConnectionStatusForTest(status: BleConnectionStatus, myNodeNum: Long? = null) {
        _uiState.update { state ->
            state.copy(
                status = status,
                myNodeNum = myNodeNum ?: state.myNodeNum
            )
        }
    }

    private fun setRetryCountdown(seconds: Int?) {
        _retryCountdownSeconds.value = seconds
        _uiState.update { it.copy(retryCountdownSeconds = seconds) }
    }

    private fun cancelRetryCountdown() {
        retryCountdownJob?.cancel()
        retryCountdownJob = null
        setRetryCountdown(null)
    }

    private fun connectInternal(
        address: String,
        deviceName: String,
        isLaunchAutoConnect: Boolean,
        useAutoConnect: Boolean,
        initialReconnectPhase: BleReconnectPhase = if (isLaunchAutoConnect) BleReconnectPhase.FAST_RECOVERY else BleReconnectPhase.NONE
    ) {
        val current = _uiState.value
        val alreadyHoldingSameRadio = current.connectedAddress.equals(address, ignoreCase = true) &&
            shouldStayConnected &&
            activeGatt != null &&
            (
                current.status == BleConnectionStatus.CONNECTED ||
                    current.status == BleConnectionStatus.SYNCING
                )
        if (alreadyHoldingSameRadio) {
            recordBleEvent("skip second connectGatt to $address; already holding this radio")
            return
        }

        val attemptId = connectionAttemptSeq.incrementAndGet()
        stopScanInternal()
        cancelRetryCountdown()
        reconnectWaitSignal?.complete(false)
        reconnectWaitSignal = null
        val previousJob = connectionJob
        connectionJob = null
        previousJob?.cancel()
        closeActiveGatt()

        val hasOverrides = sessionRunnerOverride != null
        if (!hasOverrides) {
            val ctx = appContext
            if (ctx == null || !hasBlePermissions(ctx)) {
                shouldStayConnected = false
                _uiState.update {
                    it.copy(
                        status = BleConnectionStatus.OFFLINE,
                        isScanning = false,
                        isAutoConnecting = false,
                        retryCountdownSeconds = null,
                        isPairing = false,
                        lastError = "Grant Bluetooth permissions to connect to your Meshtastic radio."
                    )
                }
                return
            }
            val adapter = bluetoothAdapter()
            if (adapter == null || !adapter.isEnabled) {
                shouldStayConnected = false
                _uiState.update {
                    it.copy(
                        status = BleConnectionStatus.OFFLINE,
                        isScanning = false,
                        isAutoConnecting = false,
                        isBluetoothEnabled = adapter?.isEnabled == true,
                        retryCountdownSeconds = null,
                        isPairing = false,
                        lastError = "Bluetooth is turned off."
                    )
                }
                return
            }
        }

        val existingSaved = _uiState.value.savedRadio
        val updatedSaved = SavedBleRadio(
            address = address,
            name = deviceName,
            shortName = if (existingSaved?.address == address) existingSaved.shortName else null
        )
        persistSavedRadio(updatedSaved)
        persistShouldAutoReconnect(true)

        shouldStayConnected = true
        shouldAutoReconnectFlag = true
        phaseEpisodeStartMs = if (initialReconnectPhase == BleReconnectPhase.FAST_RECOVERY) clockMs() else null
        phaseEpisodeAttemptIndex = 0
        lastSessionGattStatus = BluetoothGatt.GATT_SUCCESS
        clearLocalRfMetricsState()
        val nextStatus = if (isLaunchAutoConnect) BleConnectionStatus.RECONNECTING else BleConnectionStatus.CONNECTING
        _uiState.update { state ->
            state.copy(
                status = nextStatus,
                isScanning = false,
                connectedAddress = address,
                connectedDeviceName = deviceName,
                connectedShortName = updatedSaved.shortName,
                savedRadio = updatedSaved,
                isAutoConnecting = isLaunchAutoConnect,
                autoConnectTimedOut = false,
                shouldAutoReconnect = true,
                reconnectPhase = initialReconnectPhase,
                disconnectDetectedAtMs = null,
                isBluetoothEnabled = true,
                reconnectAttempt = 0,
                retryCountdownSeconds = null,
                negotiatedMtu = null,
                isPairing = false,
                lastGattStatus = null,
                lastError = null,
                localBatteryPercent = null,
                localVoltage = null,
                localTempCelsius = null,
                localPressureHpa = null,
                localHumidityPercent = null,
                currentNoiseFloorDbm = null,
                isNoiseFloorEstimated = false,
                localChannelUtilPercent = null,
                localAirUtilTxPercent = null,
                lastLocalChUtilTimestampMs = null,
                firmwareVersion = null,
                connectedRssiDbm = synchronized(discoveredMap) { discoveredMap[address]?.rssiDbm }
            )
        }
        notifyForegroundServiceStatus(nextStatus)
        recordBleEvent("connect start $address autoConnect=$useAutoConnect launch=$isLaunchAutoConnect")
        publishConnectionReason()

        connectionJob = scope.launch {
            previousJob?.join()
            closeActiveGatt()
            // Allow BLE controller stack 150ms to settle after cancelling scan before connectGatt()
            delayProvider(SCAN_STOP_SETTLE_MS)
            if (!isActive || !shouldStayConnected || connectionAttemptSeq.get() != attemptId) {
                return@launch
            }
            runConnectionLifecycle(
                attemptId = attemptId,
                address = address,
                deviceName = deviceName,
                isLaunchAutoConnect = isLaunchAutoConnect,
                useAutoConnect = useAutoConnect
            )
        }
    }

    private suspend fun runConnectionLifecycle(
        attemptId: Long,
        address: String,
        deviceName: String,
        isLaunchAutoConnect: Boolean,
        useAutoConnect: Boolean
    ) {
        var totalRetryAttempts = 0
        var everConnected = false
        var activeLinkEstablishedInEpisode = false
        var forceImmediateRetry = false

        try {
            while (
                scope.isActive &&
                shouldStayConnected &&
                shouldAutoReconnectFlag &&
                connectionAttemptSeq.get() == attemptId
            ) {
                // Wait cleanly if Bluetooth is turned off until STATE_ON fires
                if (sessionRunnerOverride == null && bluetoothAdapter()?.isEnabled == false) {
                    _uiState.update { state ->
                        state.copy(
                            status = BleConnectionStatus.RECONNECTING,
                            isBluetoothEnabled = false,
                            reconnectPhase = BleReconnectPhase.FAST_RECOVERY,
                            retryCountdownSeconds = null,
                            lastError = "Bluetooth is turned off. Auto-reconnect paused until Bluetooth turns back on."
                        )
                    }
                    notifyForegroundServiceStatus(BleConnectionStatus.RECONNECTING)
                    val waitForBt = CompletableDeferred<Unit>().also { btTurnedOnSignal = it }
                    waitForBt.await()
                    if (!scope.isActive || !shouldStayConnected || !shouldAutoReconnectFlag || connectionAttemptSeq.get() != attemptId) {
                        break
                    }
                    phaseEpisodeStartMs = clockMs()
                    phaseEpisodeAttemptIndex = 0
                }

                cancelRetryCountdown()
                val autoConnectThisAttempt = useAutoConnect || everConnected || totalRetryAttempts > 0 || isLaunchAutoConnect
                val connectTimeoutMs = when {
                    autoConnectThisAttempt -> AUTO_CONNECT_TIMEOUT_MS
                    isLaunchAutoConnect && !everConnected -> LAUNCH_CONNECT_TIMEOUT_MS
                    else -> CONNECT_TIMEOUT_MS
                }
                activeLinkEstablishedInEpisode = false
                val override = sessionRunnerOverride
                val sessionResult = if (override != null) {
                    override.invoke(
                        attemptId,
                        address,
                        deviceName,
                        connectTimeoutMs,
                        autoConnectThisAttempt
                    ) {
                        everConnected = true
                        activeLinkEstablishedInEpisode = true
                        totalRetryAttempts = 0
                        phaseEpisodeStartMs = null
                        phaseEpisodeAttemptIndex = 0
                    }
                } else {
                    runSingleGattSession(
                        attemptId = attemptId,
                        address = address,
                        deviceName = deviceName,
                        connectTimeoutMs = connectTimeoutMs,
                        useAutoConnect = autoConnectThisAttempt
                    ) {
                        everConnected = true
                        activeLinkEstablishedInEpisode = true
                        totalRetryAttempts = 0
                        phaseEpisodeStartMs = null
                        phaseEpisodeAttemptIndex = 0
                    }
                }

                // Cleanly close stale GATT handle and wait 300ms for Android BLE stack release
                closeActiveGatt()
                delayProvider(GATT_CLOSE_SETTLE_MS)
                if (!shouldStayConnected || !shouldAutoReconnectFlag || connectionAttemptSeq.get() != attemptId) {
                    break
                }

                val wasUnexpectedActiveDrop = sessionResult.handshakeSucceeded || activeLinkEstablishedInEpisode
                val nowMs = clockMs()
                if (wasUnexpectedActiveDrop || phaseEpisodeStartMs == null) {
                    phaseEpisodeStartMs = nowMs
                    phaseEpisodeAttemptIndex = 0
                }
                if (wasUnexpectedActiveDrop) {
                    recordDisconnectFirehoseEvent(deviceName = deviceName, timestampMs = nowMs)
                }

                val episodeStartMs = phaseEpisodeStartMs ?: nowMs
                val elapsedSinceDropMs = (nowMs - episodeStartMs).coerceAtLeast(0L)
                val step = computeReconnectStep(
                    elapsedSinceDisconnectMs = elapsedSinceDropMs,
                    attemptIndexInPhaseEpisode = phaseEpisodeAttemptIndex
                )
                phaseEpisodeAttemptIndex++
                totalRetryAttempts++

                val consecutiveTransient = if (BleLinkDiagnostics.isTransientGattFailure(sessionResult.gattStatus)) {
                    totalRetryAttempts
                } else {
                    0
                }
                val extraBackoffMs = BleLinkDiagnostics.transientFailureBackoffMs(
                    status = sessionResult.gattStatus,
                    consecutiveTransientFailures = consecutiveTransient
                )

                val gattHint = formatGattFailureMessage(
                    gattStatus = sessionResult.gattStatus,
                    isLaunchAutoConnect = isLaunchAutoConnect && !everConnected,
                    explicitFailureMessage = sessionResult.errorMessage
                )
                val waitMs = step.delayMs + extraBackoffMs
                val totalSeconds = ((waitMs + 999L) / 1000L).toInt().coerceAtLeast(1)
                val dropReason = BleLinkDiagnostics.formatConnectionReason(
                    status = BleConnectionStatus.RECONNECTING,
                    gattStatus = sessionResult.gattStatus,
                    lastError = gattHint,
                    reconnectAttempt = totalRetryAttempts
                )
                recordBleEvent(
                    "session ended handshake=${sessionResult.handshakeSucceeded} " +
                        "gatt=${sessionResult.gattStatus} wait=${waitMs}ms autoConnectNext=true"
                )
                _uiState.update { state ->
                    state.copy(
                        status = BleConnectionStatus.RECONNECTING,
                        reconnectAttempt = totalRetryAttempts,
                        reconnectPhase = step.phase,
                        disconnectDetectedAtMs = if (wasUnexpectedActiveDrop) {
                            nowMs
                        } else {
                            state.disconnectDetectedAtMs ?: episodeStartMs
                        },
                        retryCountdownSeconds = totalSeconds,
                        isPairing = false,
                        lastGattStatus = sessionResult.gattStatus,
                        lastError = if (!sessionResult.handshakeSucceeded && !wasUnexpectedActiveDrop) {
                            gattHint ?: state.lastError
                        } else if (wasUnexpectedActiveDrop) {
                            dropReason ?: "Lost link to $deviceName — auto-reconnecting..."
                        } else {
                            state.lastError
                        },
                        connectionReason = dropReason,
                        bleEventLog = bleEventLog.snapshot()
                    )
                }
                notifyForegroundServiceStatus(BleConnectionStatus.RECONNECTING)

                val interruptedNow = runSingleRetryCountdown(waitMs = waitMs, attemptId = attemptId)
                if (!shouldStayConnected || !shouldAutoReconnectFlag || connectionAttemptSeq.get() != attemptId) {
                    break
                }

                forceImmediateRetry = interruptedNow
                if (forceImmediateRetry) {
                    // Reset back to Phase 1 when interrupted by Retry Now or Bluetooth STATE_ON
                    phaseEpisodeStartMs = clockMs()
                    phaseEpisodeAttemptIndex = 0
                    forceImmediateRetry = false
                } else if (step.requiresTargetedScanPulse) {
                    // Phase 2: 3s targeted BLE scan pulse filtered by saved MAC + Meshtastic UUID
                    // to refresh Android's BLE GATT/MAC cache before calling connectGatt.
                    runTargetedReconnectScanPulse(
                        address = address,
                        durationMs = PHASE2_SCAN_PULSE_MS,
                        attemptId = attemptId
                    )
                }
            }
        } catch (ce: CancellationException) {
            cancelRetryCountdown()
            closeActiveGatt()
            throw ce
        } finally {
            if (connectionAttemptSeq.get() == attemptId) {
                cancelRetryCountdown()
                closeActiveGatt()
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun runTargetedReconnectScanPulse(
        address: String,
        durationMs: Long,
        attemptId: Long
    ) {
        if (!scope.isActive || !shouldStayConnected || !shouldAutoReconnectFlag || connectionAttemptSeq.get() != attemptId) {
            return
        }
        val override = targetedScanPulseHandler
        if (override != null) {
            runCatching { override.invoke(address, durationMs) }
            return
        }

        val ctx = appContext ?: return
        if (!hasBlePermissions(ctx)) return
        val adapter = bluetoothAdapter() ?: return
        if (!adapter.isEnabled) return
        val scanner = adapter.bluetoothLeScanner ?: return

        val foundTarget = CompletableDeferred<Unit>()
        val scanCallback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                if (result.device?.address.equals(address, ignoreCase = true)) {
                    foundTarget.complete(Unit)
                }
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>) {
                if (results.any { it.device?.address.equals(address, ignoreCase = true) }) {
                    foundTarget.complete(Unit)
                }
            }
        }

        val filter = runCatching {
            ScanFilter.Builder()
                .setDeviceAddress(address.uppercase(Locale.US))
                .setServiceUuid(ParcelUuid(MESHTASTIC_SERVICE_UUID))
                .build()
        }.getOrElse {
            ScanFilter.Builder()
                .setServiceUuid(ParcelUuid(MESHTASTIC_SERVICE_UUID))
                .build()
        }
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        if (!scanThrottle.tryAcquire(clockMs())) {
            recordBleEvent("reconnect scan skipped: throttle window full; connecting by address")
            return
        }
        val started = runCatching {
            scanner.startScan(listOf(filter), settings, scanCallback)
            true
        }.getOrDefault(false)

        if (!started) return

        try {
            withTimeoutOrNull(durationMs) {
                foundTarget.await()
            }
            // Brief settle after stopping targeted scan before connectGatt
            delayProvider(SCAN_STOP_SETTLE_MS)
        } finally {
            runCatching { scanner.stopScan(scanCallback) }
        }
    }

    internal suspend fun runSingleRetryCountdown(
        waitMs: Long,
        attemptId: Long = connectionAttemptSeq.get()
    ): Boolean {
        cancelRetryCountdown()
        val wakeSignal = CompletableDeferred<Boolean>()
        reconnectWaitSignal = wakeSignal
        val totalSeconds = ((waitMs + 999L) / 1000L).toInt().coerceAtLeast(1)
        val job = scope.launch {
            for (sec in totalSeconds downTo 1) {
                if (!isActive || !shouldStayConnected || connectionAttemptSeq.get() != attemptId || wakeSignal.isCompleted) {
                    break
                }
                setRetryCountdown(sec)
                delayProvider(1_000L)
            }
            if (connectionAttemptSeq.get() == attemptId) {
                setRetryCountdown(null)
            }
            wakeSignal.complete(false)
        }
        retryCountdownJob = job
        return try {
            val interrupted = wakeSignal.await()
            if (interrupted && job.isActive) {
                job.cancel()
            }
            job.join()
            interrupted
        } finally {
            if (reconnectWaitSignal === wakeSignal) {
                reconnectWaitSignal = null
            }
            if (retryCountdownJob === job) {
                retryCountdownJob = null
            }
            if (connectionAttemptSeq.get() == attemptId) {
                setRetryCountdown(null)
            }
        }
    }

    internal fun startRetryCountdownForTest(totalSeconds: Int, stepDelayMs: Long = 1_000L): Job {
        val attemptId = connectionAttemptSeq.incrementAndGet()
        shouldStayConnected = true
        cancelRetryCountdown()
        val job = scope.launch {
            for (sec in totalSeconds downTo 1) {
                if (!isActive || !shouldStayConnected || connectionAttemptSeq.get() != attemptId) break
                setRetryCountdown(sec)
                delay(stepDelayMs)
            }
            if (connectionAttemptSeq.get() == attemptId) {
                setRetryCountdown(null)
            }
        }
        retryCountdownJob = job
        return job
    }

    internal data class GattSessionOutcome(
        val handshakeSucceeded: Boolean,
        val gattStatus: Int? = null,
        val errorMessage: String? = null
    )

    internal data class DiscoveredMeshtasticChars(
        val service: BluetoothGattService?,
        val toRadioChar: BluetoothGattCharacteristic?,
        val fromRadioChar: BluetoothGattCharacteristic?,
        val fromNumChar: BluetoothGattCharacteristic?,
        val logRadioChar: BluetoothGattCharacteristic? = null,
        val discoveredServiceUuids: List<UUID>
    ) {
        val allPresent: Boolean
            get() = service != null && toRadioChar != null && fromRadioChar != null && fromNumChar != null
    }

    private sealed interface ServiceDiscoveryOutcome {
        data class Ready(val chars: DiscoveredMeshtasticChars) : ServiceDiscoveryOutcome
        data object AwaitingBond : ServiceDiscoveryOutcome
        data class MissingChars(val foundServiceUuids: List<UUID>) : ServiceDiscoveryOutcome
        data class Failed(val gattStatus: Int) : ServiceDiscoveryOutcome
    }

    @SuppressLint("MissingPermission")
    private fun findMeshtasticChars(gatt: BluetoothGatt): DiscoveredMeshtasticChars {
        val services = gatt.services.orEmpty()
        val service = gatt.getService(MESHTASTIC_SERVICE_UUID)
            ?: services.firstOrNull {
                it.uuid.toString().equals(MESHTASTIC_SERVICE_UUID.toString(), ignoreCase = true)
            }
        val chars = service?.characteristics.orEmpty()
        fun findChar(uuid: UUID): BluetoothGattCharacteristic? =
            service?.getCharacteristic(uuid)
                ?: chars.firstOrNull { it.uuid.toString().equals(uuid.toString(), ignoreCase = true) }

        val logRadio = findChar(LOGRADIO_CHAR_UUID) ?: findChar(LOGRADIO_LEGACY_CHAR_UUID)

        return DiscoveredMeshtasticChars(
            service = service,
            toRadioChar = findChar(TORADIO_CHAR_UUID),
            fromRadioChar = findChar(FROMRADIO_CHAR_UUID),
            fromNumChar = findChar(FROMNUM_CHAR_UUID),
            logRadioChar = logRadio,
            discoveredServiceUuids = services.mapNotNull { it.uuid }
        )
    }

    private fun refreshDeviceCache(gatt: BluetoothGatt): Boolean {
        return runCatching {
            val refreshMethod = gatt.javaClass.getMethod("refresh")
            refreshMethod.invoke(gatt) as? Boolean ?: false
        }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    private suspend fun runSingleGattSession(
        attemptId: Long,
        address: String,
        deviceName: String,
        connectTimeoutMs: Long,
        useAutoConnect: Boolean,
        onHandshakeComplete: () -> Unit
    ): GattSessionOutcome {
        val ctx = appContext ?: return GattSessionOutcome(false)
        val adapter = bluetoothAdapter() ?: return GattSessionOutcome(false)
        if (!adapter.isEnabled) return GattSessionOutcome(false, errorMessage = "Bluetooth is turned off.")

        val device = runCatching { adapter.getRemoteDevice(address) }.getOrNull() ?: return GattSessionOutcome(false)

        lastSessionGattStatus = BluetoothGatt.GATT_SUCCESS
        connectDeferred = CompletableDeferred()
        disconnectSignal = CompletableDeferred()
        mtuDeferred = CompletableDeferred()
        bondDeferred = CompletableDeferred()
        initialDiscoverStarted.set(false)
        discoveryEventsChannel = Channel(Channel.UNLIMITED)
        fromNumChannel = Channel(Channel.CONFLATED)
        syncRequestChannel = Channel(Channel.CONFLATED)

        val gattQueue = BleGattOperationQueue(scope)
        cacheRefreshAttempted = false
        val bondReceiver = registerBondStateReceiver(ctx, attemptId, address)
        try {
            val callback = createGattCallback(attemptId)
            val gatt = runCatching {
                device.connectGatt(ctx, useAutoConnect, callback, BluetoothDevice.TRANSPORT_LE)
            }.getOrNull() ?: return GattSessionOutcome(false, lastSessionGattStatus)
            activeGatt = gatt

            val connected = withTimeoutOrNull(connectTimeoutMs) {
                connectDeferred?.await() == true
            }
            if (connected != true) {
                val statusCode = lastSessionGattStatus.takeIf { it != BluetoothGatt.GATT_SUCCESS }
                    ?: if (connected == null) GATT_CONN_TIMEOUT_STATUS else null
                recordBleEvent("connectGatt timed out or failed status=$statusCode autoConnect=$useAutoConnect")
                closeActiveGatt()
                return GattSessionOutcome(false, gattStatus = statusCode)
            }

            recordBleEvent("GATT connected $address; waiting for MTU then service discovery")
            withTimeoutOrNull(MTU_WAIT_TIMEOUT_MS) { mtuDeferred?.await() }
            val resolvedOutcome = awaitResolvedMeshtasticCharacteristics(
                device = device,
                gatt = gatt,
                attemptId = attemptId
            )
            val discoveredChars = when (resolvedOutcome) {
                is ServiceDiscoveryOutcome.Ready -> resolvedOutcome.chars
                is ServiceDiscoveryOutcome.MissingChars -> {
                    return GattSessionOutcome(
                        handshakeSucceeded = false,
                        gattStatus = lastSessionGattStatus.takeIf { it != BluetoothGatt.GATT_SUCCESS },
                        errorMessage = formatMissingPhoneApiCharacteristicsError(resolvedOutcome.foundServiceUuids)
                    )
                }
                is ServiceDiscoveryOutcome.Failed -> {
                    return GattSessionOutcome(
                        handshakeSucceeded = false,
                        gattStatus = resolvedOutcome.gattStatus.takeIf { it != BluetoothGatt.GATT_SUCCESS },
                        errorMessage = "Failed to discover Meshtastic GATT service (status ${resolvedOutcome.gattStatus})."
                    )
                }
                ServiceDiscoveryOutcome.AwaitingBond -> {
                    return GattSessionOutcome(
                        handshakeSucceeded = false,
                        gattStatus = lastSessionGattStatus.takeIf { it != BluetoothGatt.GATT_SUCCESS },
                        errorMessage = "Bluetooth pairing did not complete. Confirm the PIN prompt on Android and try again."
                    )
                }
            }

            val toRadioChar = discoveredChars.toRadioChar!!
            val fromRadioChar = discoveredChars.fromRadioChar!!
            val fromNumChar = discoveredChars.fromNumChar!!

            // Enable notifications on FromNum and wait for onDescriptorWrite before ToRadio write
            val notificationsEnabled = gattQueue.execute {
                enableFromNumNotificationsLocked(gatt, fromNumChar)
            }
            if (!notificationsEnabled) {
                val statusCode = lastSessionGattStatus.takeIf { it != BluetoothGatt.GATT_SUCCESS }
                return GattSessionOutcome(
                    handshakeSucceeded = false,
                    gattStatus = statusCode,
                    errorMessage = "Failed to enable FromNum notifications on $deviceName."
                )
            }

            // Optional: subscribe to Meshtastic logradio notifications if advertised
            discoveredChars.logRadioChar?.let { logChar ->
                gattQueue.execute {
                    enableFromNumNotificationsLocked(gatt, logChar)
                }
            }

            // Transition to Syncing & request full NodeDB handshake via want_config_id
            _uiState.update { state ->
                state.copy(
                    status = BleConnectionStatus.SYNCING,
                    connectedAddress = address,
                    connectedDeviceName = deviceName,
                    isAutoConnecting = false,
                    isPairing = false,
                    lastGattStatus = null,
                    lastError = null
                )
            }

            val wantConfigId = Random.nextInt(1, Int.MAX_VALUE)
            val wantConfigBytes = MeshtasticBleParser.buildWantConfigPacket(wantConfigId)
            val wroteWantConfig = gattQueue.execute {
                writeCharacteristicBytesLocked(gatt, toRadioChar, wantConfigBytes)
            }
            if (!wroteWantConfig) {
                val statusCode = lastSessionGattStatus.takeIf { it != BluetoothGatt.GATT_SUCCESS }
                return GattSessionOutcome(
                    handshakeSucceeded = false,
                    gattStatus = statusCode,
                    errorMessage = "Failed to send want_config handshake to $deviceName."
                )
            }

            // Drain initial NodeDB handshake from FromRadio until empty (serialized via gattQueue)
            val syncedConfig = drainFromRadioLoop(
                gatt = gatt,
                gattQueue = gattQueue,
                fromRadioChar = fromRadioChar,
                expectedConfigId = wantConfigId
            )

            // Immediately request LocalStats (noise_floor + channel stats) after want_config dump
            _uiState.value.myNodeNum?.takeIf { it > 0L }?.let { myNum ->
                if (shouldStayConnected && disconnectSignal?.isCompleted != true) {
                    val localStatsReq = MeshtasticBleParser.buildLocalStatsRequestPacket(myNum)
                    val wroteReq = runCatching {
                        gattQueue.execute {
                            writeCharacteristicBytesLocked(gatt, toRadioChar, localStatsReq)
                        }
                    }.getOrDefault(false)
                    if (wroteReq) {
                        fromNumChannel.trySend(Unit)
                    }
                }
            }

            activeGattQueue = gattQueue
            activeToRadioChar = toRadioChar
            onHandshakeComplete()
            _uiState.update { state ->
                state.copy(
                    status = BleConnectionStatus.CONNECTED,
                    isAutoConnecting = false,
                    autoConnectTimedOut = false,
                    reconnectAttempt = 0,
                    retryCountdownSeconds = null,
                    isPairing = false,
                    lastGattStatus = null,
                    lastError = null
                )
            }
            notifyForegroundServiceStatus(BleConnectionStatus.CONNECTED)
            recordBleEvent("handshake complete; PhoneAPI link ready")
            publishConnectionReason()
            gattQueue.execute { readRemoteRssiLocked(gatt) }

            // Keep draining whenever FromNum or Sync Now signals queued packets, until link drops or cancelled
            val drop = disconnectSignal ?: return GattSessionOutcome(syncedConfig)
            val syncForwardJob = scope.launch {
                while (isActive && shouldStayConnected && !drop.isCompleted && connectionAttemptSeq.get() == attemptId) {
                    syncRequestChannel.receiveCatching().getOrNull() ?: break
                    if (!shouldStayConnected || drop.isCompleted || connectionAttemptSeq.get() != attemptId) break
                    val manualSyncId = Random.nextInt(1, Int.MAX_VALUE)
                    val manualWantConfig = MeshtasticBleParser.buildWantConfigPacket(manualSyncId)
                    val wrote = runCatching {
                        gattQueue.execute {
                            writeCharacteristicBytesLocked(gatt, toRadioChar, manualWantConfig)
                        }
                    }.getOrDefault(false)
                    if (wrote) {
                        fromNumChannel.trySend(Unit)
                    }
                }
            }
            try {
                while (scope.isActive && shouldStayConnected && !drop.isCompleted && connectionAttemptSeq.get() == attemptId) {
                    val notified = withTimeoutOrNull(IDLE_POLL_CHECK_MS) {
                        fromNumChannel.receive()
                        true
                    } ?: false
                    if (drop.isCompleted || !shouldStayConnected || connectionAttemptSeq.get() != attemptId) break
                    if (notified) {
                        drainFromRadioLoop(
                            gatt = gatt,
                            gattQueue = gattQueue,
                            fromRadioChar = fromRadioChar,
                            expectedConfigId = null
                        )
                    }
                    runCatching { gattQueue.execute { readRemoteRssiLocked(gatt) } }
                }
            } finally {
                syncForwardJob.cancel()
            }
            return GattSessionOutcome(
                handshakeSucceeded = true,
                gattStatus = lastSessionGattStatus.takeIf { it != BluetoothGatt.GATT_SUCCESS }
            )
        } finally {
            activeGattQueue = null
            activeToRadioChar = null
            runCatching { ctx.unregisterReceiver(bondReceiver) }
            gattQueue.close()
            _uiState.update { it.copy(isPairing = false) }
            closeActiveGatt()
        }
    }

    @SuppressLint("MissingPermission")
    private fun registerBondStateReceiver(
        ctx: Context,
        attemptId: Long,
        targetAddress: String
    ): BroadcastReceiver {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action != BluetoothDevice.ACTION_BOND_STATE_CHANGED) return
                if (connectionAttemptSeq.get() != attemptId) return
                val changedDevice = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                }
                if (changedDevice?.address != targetAddress) return
                val bondState = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.BOND_NONE)
                val prevBondState = intent.getIntExtra(BluetoothDevice.EXTRA_PREVIOUS_BOND_STATE, BluetoothDevice.BOND_NONE)
                when (bondState) {
                    BluetoothDevice.BOND_BONDING -> {
                        _uiState.update { it.copy(isPairing = true) }
                    }
                    BluetoothDevice.BOND_BONDED -> {
                        _uiState.update { it.copy(isPairing = false) }
                        bondDeferred?.complete(true)
                        // Re-discover services after bonding so encrypted/authenticated
                        // PhoneAPI characteristics become visible immediately after PIN entry.
                        if (shouldStayConnected && connectionAttemptSeq.get() == attemptId) {
                            activeGatt?.let { gatt ->
                                runCatching { gatt.discoverServices() }
                            }
                        }
                    }
                    BluetoothDevice.BOND_NONE -> {
                        _uiState.update { it.copy(isPairing = false) }
                        if (prevBondState == BluetoothDevice.BOND_BONDING) {
                            bondDeferred?.complete(false)
                        }
                    }
                }
            }
        }
        ContextCompat.registerReceiver(
            ctx,
            receiver,
            IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED),
            ContextCompat.RECEIVER_EXPORTED
        )
        return receiver
    }

    private suspend fun receiveNextDiscoveryOutcome(timeoutMs: Long): ServiceDiscoveryOutcome? {
        if (disconnectSignal?.isCompleted == true) return null
        return withTimeoutOrNull(timeoutMs) {
            discoveryEventsChannel.receiveCatching().getOrNull()
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun awaitResolvedMeshtasticCharacteristics(
        device: BluetoothDevice,
        gatt: BluetoothGatt,
        attemptId: Long
    ): ServiceDiscoveryOutcome {
        val initialTimeoutMs = POST_CONNECT_MTU_DELAY_MS + MTU_DISCOVER_FALLBACK_DELAY_MS + SERVICE_DISCOVERY_TIMEOUT_MS
        var outcome = receiveNextDiscoveryOutcome(initialTimeoutMs)
            ?: return ServiceDiscoveryOutcome.Failed(
                lastSessionGattStatus.takeIf { it != BluetoothGatt.GATT_SUCCESS } ?: GATT_CONN_TIMEOUT_STATUS
            )

        var bondAttempted = false
        while (scope.isActive && shouldStayConnected && connectionAttemptSeq.get() == attemptId) {
            val currentBondState = runCatching { device.bondState }.getOrDefault(BluetoothDevice.BOND_NONE)
            when (outcome) {
                ServiceDiscoveryOutcome.AwaitingBond -> {
                    _uiState.update { it.copy(isPairing = true) }
                    val bonded = awaitBondCompletion(device)
                    if (!bonded) return ServiceDiscoveryOutcome.AwaitingBond
                    outcome = receiveNextDiscoveryOutcome(SERVICE_DISCOVERY_TIMEOUT_MS)
                        ?: return ServiceDiscoveryOutcome.Failed(
                            lastSessionGattStatus.takeIf { it != BluetoothGatt.GATT_SUCCESS } ?: GATT_CONN_TIMEOUT_STATUS
                        )
                }
                is ServiceDiscoveryOutcome.Ready -> {
                    if (currentBondState == BluetoothDevice.BOND_BONDED) {
                        return outcome
                    }
                    if (!bondAttempted) {
                        bondAttempted = true
                        while (discoveryEventsChannel.tryReceive().isSuccess) {
                            // Clear pre-bond discovery events before triggering/awaiting bonding
                        }
                        if (currentBondState == BluetoothDevice.BOND_NONE) {
                            _uiState.update { it.copy(isPairing = true) }
                            val started = runCatching { device.createBond() }.getOrDefault(false)
                            if (!started && runCatching { device.bondState }.getOrDefault(BluetoothDevice.BOND_NONE) != BluetoothDevice.BOND_BONDED) {
                                return ServiceDiscoveryOutcome.AwaitingBond
                            }
                        } else {
                            _uiState.update { it.copy(isPairing = true) }
                        }
                        val bonded = awaitBondCompletion(device)
                        if (!bonded) return ServiceDiscoveryOutcome.AwaitingBond
                        val refreshedOutcome = receiveNextDiscoveryOutcome(SERVICE_DISCOVERY_TIMEOUT_MS)
                        if (disconnectSignal?.isCompleted == true) {
                            return ServiceDiscoveryOutcome.Failed(lastSessionGattStatus)
                        }
                        outcome = refreshedOutcome ?: outcome
                    } else {
                        return outcome
                    }
                }
                is ServiceDiscoveryOutcome.MissingChars -> {
                    if (!cacheRefreshAttempted) {
                        cacheRefreshAttempted = true
                        recordBleEvent("PhoneAPI chars missing; refreshing GATT cache once")
                        refreshDeviceCache(gatt)
                        delayProvider(GATT_CACHE_REFRESH_SETTLE_MS)
                        initialDiscoverStarted.set(false)
                        if (initialDiscoverStarted.compareAndSet(false, true)) {
                            runCatching { gatt.discoverServices() }
                        }
                        outcome = receiveNextDiscoveryOutcome(SERVICE_DISCOVERY_TIMEOUT_MS)
                            ?: return ServiceDiscoveryOutcome.Failed(
                                lastSessionGattStatus.takeIf { it != BluetoothGatt.GATT_SUCCESS } ?: GATT_CONN_TIMEOUT_STATUS
                            )
                        continue
                    }
                    if (currentBondState != BluetoothDevice.BOND_BONDED && !bondAttempted) {
                        bondAttempted = true
                        while (discoveryEventsChannel.tryReceive().isSuccess) {
                            // Clear pre-bond discovery events
                        }
                        if (currentBondState == BluetoothDevice.BOND_NONE) {
                            _uiState.update { it.copy(isPairing = true) }
                            val started = runCatching { device.createBond() }.getOrDefault(false)
                            if (!started && runCatching { device.bondState }.getOrDefault(BluetoothDevice.BOND_NONE) != BluetoothDevice.BOND_BONDED) {
                                return outcome
                            }
                        } else {
                            _uiState.update { it.copy(isPairing = true) }
                        }
                        val bonded = awaitBondCompletion(device)
                        if (!bonded) return ServiceDiscoveryOutcome.AwaitingBond
                        val refreshedOutcome = receiveNextDiscoveryOutcome(SERVICE_DISCOVERY_TIMEOUT_MS)
                        if (disconnectSignal?.isCompleted == true) {
                            return ServiceDiscoveryOutcome.Failed(lastSessionGattStatus)
                        }
                        outcome = refreshedOutcome ?: outcome
                    } else {
                        return outcome
                    }
                }
                is ServiceDiscoveryOutcome.Failed -> return outcome
            }
        }
        return ServiceDiscoveryOutcome.Failed(lastSessionGattStatus)
    }

    @SuppressLint("MissingPermission")
    private suspend fun awaitBondCompletion(device: BluetoothDevice): Boolean {
        if (runCatching { device.bondState }.getOrDefault(BluetoothDevice.BOND_NONE) == BluetoothDevice.BOND_BONDED) {
            _uiState.update { it.copy(isPairing = false) }
            return true
        }
        val activeDeferred = bondDeferred?.takeIf { !it.isCompleted } ?: CompletableDeferred<Boolean>().also {
            bondDeferred = it
        }
        val completed = withTimeoutOrNull(BOND_TIMEOUT_MS) {
            activeDeferred.await()
        }
        _uiState.update { it.copy(isPairing = false) }
        return completed == true ||
            runCatching { device.bondState }.getOrDefault(BluetoothDevice.BOND_NONE) == BluetoothDevice.BOND_BONDED
    }

    private suspend fun drainFromRadioLoop(
        gatt: BluetoothGatt,
        gattQueue: BleGattOperationQueue,
        fromRadioChar: BluetoothGattCharacteristic,
        expectedConfigId: Int?
    ): Boolean {
        val pendingBatch = mutableListOf<LiveTelemetryUpdate>()
        var sawConfigComplete = false
        var framesRead = 0
        var nodesIncrement = 0
        var packetsIncrement = 0

        while (scope.isActive && shouldStayConnected && framesRead < MAX_DRAIN_FRAMES_PER_BURST) {
            if (disconnectSignal?.isCompleted == true) break
            val bytes = gattQueue.execute {
                readCharacteristicBytesLocked(gatt, fromRadioChar)
            }
            if (bytes == null || bytes.isEmpty()) break
            framesRead++

            val nowMs = System.currentTimeMillis()
            val currentMyNodeNum = _uiState.value.myNodeNum
            val diagnostic = withContext(Dispatchers.Default) {
                MeshtasticBleParser.parseFromRadioWithDiagnostics(
                    bytes = bytes,
                    myNodeNum = currentMyNodeNum,
                    nowMs = nowMs,
                    sequenceId = packetSequence.incrementAndGet(),
                    nodeNameResolver = { num -> knownNodeNames[num] }
                )
            }

            diagnostic.packetEvent?.let { pkt ->
                recordPacketEvent(pkt)
            }
            diagnostic.meshPacket?.let { packet ->
                runCatching { meshPacketHeardHandler?.invoke(packet, packet.channel) }
            }
            diagnostic.decodedTraceroute?.let { trace ->
                recordDecodedTraceroute(trace)
            }
            handleHandshakeAndAdminDiagnostics(diagnostic)
            diagnostic.incomingTextMessage?.let { textMsg ->
                _incomingTextMessages.tryEmit(textMsg)
            }
            diagnostic.waypoint?.let { waypoint ->
                _incomingWaypoints.tryEmit(waypoint)
            }
            diagnostic.routingReceipt?.let { receipt ->
                _routingReceipts.tryEmit(receipt)
            }
            diagnostic.probeReply?.let { reply ->
                _probeReplies.tryEmit(reply)
            }
            if (diagnostic.otaRxRssi != null && diagnostic.otaRxSnr != null) {
                recordOverTheAirPacketReception(
                    rxSnr = diagnostic.otaRxSnr,
                    rxRssi = diagnostic.otaRxRssi
                )
            }
            diagnostic.firmwareLog?.let { logLine ->
                recordFirmwareLogLine(logLine)
            }

            when (val parsed = diagnostic.event) {
                is ParsedFromRadioEvent.MyNodeInfoEvent -> {
                    _uiState.update { it.copy(myNodeNum = parsed.myNodeNum) }
                }

                is ParsedFromRadioEvent.ConfigCompleteEvent -> {
                    if (expectedConfigId == null || parsed.configId == expectedConfigId) {
                        sawConfigComplete = true
                    }
                }

                is ParsedFromRadioEvent.LoraConfigEvent -> {
                    updateLoraConfigPreset(
                        presetLabel = parsed.modemPresetLabel,
                        defaultHopLimit = parsed.defaultHopLimit
                    )
                }

                is ParsedFromRadioEvent.ChannelConfigEvent -> {
                    updateChannelFromConfig(
                        channel = parsed.channel,
                        rawNameBlank = parsed.rawNameBlank
                    )
                }

                is ParsedFromRadioEvent.TelemetryBatchEvent -> {
                    parsed.updates.forEach { upd ->
                        val num = upd.nodeNum
                        val name = upd.shortName?.trim()?.takeIf { it.isNotEmpty() }
                            ?: upd.longName?.trim()?.takeIf { it.isNotEmpty() }
                        if (num != null && name != null) {
                            knownNodeNames[num] = name
                        }
                        val resolvedNum = num ?: upd.nodeId.trim().removePrefix("!").toLongOrNull(16)
                        val heardMs = PlannedNodeEntity.normalizeTimestampMs(upd.lastHeard)
                            ?: if (!parsed.isNodeInfoRecord) nowMs else null
                        if (resolvedNum != null && heardMs != null) {
                            recordLiveNodeHeard(resolvedNum.toInt(), heardMs)
                        }
                        if (!parsed.isNodeInfoRecord) {
                            clearCategoryOnIncomingTelemetry(
                                resolvedNum = resolvedNum,
                                upd = upd,
                                nowMs = nowMs
                            )
                        }
                    }
                    applyLocalRadioTelemetryUpdates(parsed.updates)
                    pendingBatch.addAll(parsed.updates)
                    if (parsed.isNodeInfoRecord) {
                        nodesIncrement += parsed.updates.size
                    } else {
                        packetsIncrement++
                    }
                    parsed.selfShortName?.let { shortName ->
                        updateConnectedShortName(shortName)
                    }
                    if (pendingBatch.size >= HANDSHAKE_BATCH_SIZE) {
                        flushTelemetryBatch(pendingBatch.toList(), nodesIncrement, packetsIncrement)
                        pendingBatch.clear()
                        nodesIncrement = 0
                        packetsIncrement = 0
                    }
                }

                is ParsedFromRadioEvent.LogRecordEvent -> {
                    if (diagnostic.firmwareLog == null) {
                        recordFirmwareLogLine(parsed.logLine)
                    }
                }

                ParsedFromRadioEvent.Ignored -> Unit
            }
        }

        if (pendingBatch.isNotEmpty() || nodesIncrement > 0 || packetsIncrement > 0) {
            flushTelemetryBatch(pendingBatch.toList(), nodesIncrement, packetsIncrement)
        }
        return sawConfigComplete
    }

    fun ingestIncomingFromRadioBytes(bytes: ByteArray) {
        processIncomingFromRadioBytesForTest(bytes)
    }

    internal fun processIncomingFromRadioBytesForTest(
        bytes: ByteArray,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val currentMyNodeNum = _uiState.value.myNodeNum
        val diagnostic = MeshtasticBleParser.parseFromRadioWithDiagnostics(
            bytes = bytes,
            myNodeNum = currentMyNodeNum,
            nowMs = nowMs,
            sequenceId = packetSequence.incrementAndGet(),
            nodeNameResolver = { num -> knownNodeNames[num] }
        )
        diagnostic.packetEvent?.let(::recordPacketEvent)
        diagnostic.meshPacket?.let { packet ->
            runCatching { meshPacketHeardHandler?.invoke(packet, packet.channel) }
        }
        diagnostic.decodedTraceroute?.let(::recordDecodedTraceroute)
        handleHandshakeAndAdminDiagnostics(diagnostic)
        diagnostic.incomingTextMessage?.let { textMsg ->
            _incomingTextMessages.tryEmit(textMsg)
        }
        diagnostic.waypoint?.let { waypoint ->
            _incomingWaypoints.tryEmit(waypoint)
        }
        diagnostic.routingReceipt?.let { receipt ->
            _routingReceipts.tryEmit(receipt)
        }
        diagnostic.probeReply?.let { reply ->
            _probeReplies.tryEmit(reply)
        }
        if (diagnostic.otaRxRssi != null && diagnostic.otaRxSnr != null) {
            recordOverTheAirPacketReception(
                rxSnr = diagnostic.otaRxSnr,
                rxRssi = diagnostic.otaRxRssi
            )
        }
        diagnostic.firmwareLog?.let(::recordFirmwareLogLine)
        when (val parsed = diagnostic.event) {
            is ParsedFromRadioEvent.TelemetryBatchEvent -> {
                parsed.updates.forEach { upd ->
                    val num = upd.nodeNum
                    val name = upd.shortName?.trim()?.takeIf { it.isNotEmpty() }
                        ?: upd.longName?.trim()?.takeIf { it.isNotEmpty() }
                    if (num != null && name != null) {
                        knownNodeNames[num] = name
                    }
                    val resolvedNum = num ?: upd.nodeId.trim().removePrefix("!").toLongOrNull(16)
                    val heardMs = PlannedNodeEntity.normalizeTimestampMs(upd.lastHeard)
                        ?: if (!parsed.isNodeInfoRecord) nowMs else null
                    if (resolvedNum != null && heardMs != null) {
                        recordLiveNodeHeard(resolvedNum.toInt(), heardMs)
                    }
                    if (!parsed.isNodeInfoRecord) {
                        clearCategoryOnIncomingTelemetry(
                            resolvedNum = resolvedNum,
                            upd = upd,
                            nowMs = nowMs
                        )
                    }
                }
                applyLocalRadioTelemetryUpdates(parsed.updates)
                parsed.selfShortName?.let { shortName ->
                    updateConnectedShortName(shortName)
                }
                if (parsed.updates.isNotEmpty()) {
                    _incomingUpdates.tryEmit(parsed.updates)
                }
            }
            is ParsedFromRadioEvent.MyNodeInfoEvent -> {
                _uiState.update { it.copy(myNodeNum = parsed.myNodeNum) }
            }
            is ParsedFromRadioEvent.LoraConfigEvent -> {
                updateLoraConfigPreset(
                    presetLabel = parsed.modemPresetLabel,
                    defaultHopLimit = parsed.defaultHopLimit
                )
            }
            is ParsedFromRadioEvent.ChannelConfigEvent -> {
                updateChannelFromConfig(
                    channel = parsed.channel,
                    rawNameBlank = parsed.rawNameBlank
                )
            }
            else -> Unit
        }
    }

    private fun clearLocalRfMetricsState() {
        synchronized(noiseFloorLock) {
            hardwareNoiseFloorDbm = null
            recentImpliedNoiseFloors.clear()
        }
        _currentNoiseFloorDbm.value = null
        _isNoiseFloorEstimated.value = false
        _localChannelUtilPercent.value = null
        _localAirUtilTxPercent.value = null
    }

    private fun recordOverTheAirPacketReception(rxSnr: Float, rxRssi: Int) {
        if (rxRssi >= 0 || !rxSnr.isFinite()) return
        val impliedNf = if (rxSnr > 0f) (rxRssi - rxSnr).roundToInt() else rxRssi
        val fallbackMedian: Int? = synchronized(noiseFloorLock) {
            if (recentImpliedNoiseFloors.size >= NOISE_FLOOR_WINDOW_SIZE) {
                recentImpliedNoiseFloors.removeFirst()
            }
            recentImpliedNoiseFloors.addLast(impliedNf)
            if (hardwareNoiseFloorDbm != null) {
                null
            } else {
                val sorted = recentImpliedNoiseFloors.sorted()
                val mid = sorted.size / 2
                if (sorted.size % 2 == 1) {
                    sorted[mid]
                } else {
                    ((sorted[mid - 1] + sorted[mid]) / 2.0).roundToInt()
                }
            }
        }
        if (fallbackMedian != null) {
            _currentNoiseFloorDbm.value = fallbackMedian
            _isNoiseFloorEstimated.value = true
            _uiState.update {
                it.copy(
                    currentNoiseFloorDbm = fallbackMedian,
                    isNoiseFloorEstimated = true
                )
            }
        }
    }

    private fun applyLocalRadioTelemetryUpdates(updates: List<LiveTelemetryUpdate>) {
        if (updates.isEmpty()) return
        val activeMyNum = _uiState.value.myNodeNum
        val selfUpdates = updates.filter { upd ->
            upd.isSelf == true || (activeMyNum != null && upd.nodeNum == activeMyNum)
        }
        if (selfUpdates.isEmpty()) return

        var updatedHwNf: Int? = null
        var updatedChUtil: Float? = null
        var updatedAirTx: Float? = null
        var updatedChUtilTs: Long? = null
        val fallbackNowMs = System.currentTimeMillis()
        selfUpdates.forEach { upd ->
            upd.noiseFloorDbm?.takeIf { it in VALID_NOISE_FLOOR_MIN_DBM..VALID_NOISE_FLOOR_MAX_DBM }?.let { nf ->
                updatedHwNf = nf
            }
            val ch = upd.channelUtilization?.toFloat()?.takeIf { it.isFinite() && it >= 0f }?.coerceIn(0f, 100f)
            val air = upd.airUtilTx?.toFloat()?.takeIf { it.isFinite() && it >= 0f }?.coerceIn(0f, 100f)
            if (ch != null) updatedChUtil = ch
            if (air != null) updatedAirTx = air
            if (ch != null || air != null) {
                updatedChUtilTs = PlannedNodeEntity.normalizeTimestampMs(upd.lastHeard) ?: fallbackNowMs
            }
        }
        updatedHwNf?.let { nf ->
            synchronized(noiseFloorLock) {
                hardwareNoiseFloorDbm = nf
            }
            _currentNoiseFloorDbm.value = nf
            _isNoiseFloorEstimated.value = false
        }
        updatedChUtil?.let { ch ->
            _localChannelUtilPercent.value = ch
        }
        updatedAirTx?.let { air ->
            _localAirUtilTxPercent.value = air
        }

        _uiState.update { state ->
            var batt = state.localBatteryPercent
            var volt = state.localVoltage
            var temp = state.localTempCelsius
            var press = state.localPressureHpa
            var humid = state.localHumidityPercent
            var nf = state.currentNoiseFloorDbm
            var nfEstimated = state.isNoiseFloorEstimated
            var chUtil = state.localChannelUtilPercent
            var airTx = state.localAirUtilTxPercent
            var chUtilTs = state.lastLocalChUtilTimestampMs
            selfUpdates.forEach { upd ->
                upd.batteryLevel?.takeIf { it > 0 }?.let { batt = it }
                upd.voltage?.toFloat()?.takeIf { it.isFinite() && it > 0f }?.let { volt = it }
                upd.temperature?.toFloat()?.takeIf { it.isFinite() }?.let { temp = it }
                upd.barometricPressure?.toFloat()?.takeIf { it.isFinite() && it > 0f }?.let { press = it }
                upd.relativeHumidity?.toFloat()?.takeIf { it.isFinite() && it >= 0f }?.let { humid = it }
                upd.noiseFloorDbm?.takeIf { it in VALID_NOISE_FLOOR_MIN_DBM..VALID_NOISE_FLOOR_MAX_DBM }?.let { hwNf ->
                    nf = hwNf
                    nfEstimated = false
                }
                val ch = upd.channelUtilization?.toFloat()?.takeIf { it.isFinite() && it >= 0f }?.coerceIn(0f, 100f)
                val air = upd.airUtilTx?.toFloat()?.takeIf { it.isFinite() && it >= 0f }?.coerceIn(0f, 100f)
                if (ch != null) chUtil = ch
                if (air != null) airTx = air
                if (ch != null || air != null) {
                    val ts = PlannedNodeEntity.normalizeTimestampMs(upd.lastHeard) ?: fallbackNowMs
                    chUtilTs = maxOf(chUtilTs ?: 0L, ts)
                }
            }
            state.copy(
                localBatteryPercent = batt,
                localVoltage = volt,
                localTempCelsius = temp,
                localPressureHpa = press,
                localHumidityPercent = humid,
                currentNoiseFloorDbm = nf,
                isNoiseFloorEstimated = nfEstimated,
                localChannelUtilPercent = chUtil,
                localAirUtilTxPercent = airTx,
                lastLocalChUtilTimestampMs = chUtilTs ?: updatedChUtilTs
            )
        }
    }

    private fun notifyForegroundServiceStatus(status: BleConnectionStatus) {
        val ctx = appContext ?: return
        val handler = foregroundServiceSyncHandler
        if (handler != null) {
            handler.invoke(ctx, status)
        } else {
            MeshAppRuntime.syncForegroundServiceFromRepository(ctx, status)
        }
    }

    internal fun processIncomingLogRadioBytesForTest(
        bytes: ByteArray,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val line = MeshtasticWireInspector.decodeLogRecord(
            bytes = bytes,
            timestampMs = nowMs,
            sequenceId = logSequence.incrementAndGet(),
            fromLogRadioChar = true
        ) ?: return
        recordFirmwareLogLine(line)
    }

    private fun recordLiveNodeHeard(nodeNumInt: Int, timestampMs: Long) {
        if (nodeNumInt == 0 || nodeNumInt == -1) return
        val normalizedMs = PlannedNodeEntity.normalizeTimestampMs(timestampMs) ?: return
        _liveNodeLastHeardMs.update { current ->
            val existing = current[nodeNumInt] ?: 0L
            if (normalizedMs > existing) {
                current + (nodeNumInt to normalizedMs)
            } else {
                current
            }
        }
    }

    private fun recordPacketEvent(event: LivePacketEvent) {
        _lastPacketTimestampMs.value = event.timestampMs
        recordLiveNodeHeard(event.fromNodeNum, event.timestampMs)
        _packetFirehose.update { current ->
            if (current.size >= MAX_FIREHOSE_EVENTS) {
                current.drop(current.size - MAX_FIREHOSE_EVENTS + 1) + event
            } else {
                current + event
            }
        }
        us.lemesh.nodedb.feature.topology3d.TopologyEventBus.offerBle(event, _uiState.value.myNodeNum)
    }

    internal fun recordDisconnectFirehoseEvent(
        deviceName: String,
        timestampMs: Long = clockMs()
    ) {
        val cleanName = deviceName.trim().ifEmpty { "Meshtastic Radio" }
        val myNumInt = _uiState.value.myNodeNum?.toInt() ?: 0
        val alertEvent = LivePacketEvent(
            id = packetSequence.incrementAndGet(),
            timestampMs = timestampMs,
            fromNodeNum = myNumInt,
            fromDisplayName = cleanName,
            toNodeNum = 0,
            portNum = -1,
            portName = "BLE_LINK",
            rxSnr = null,
            rxRssi = null,
            hopStart = null,
            hopLimit = null,
            decodedSummary = DISCONNECT_FIREHOSE_MESSAGE,
            isRoutingError = false,
            routingErrorName = null,
            rawHex = "",
            rawBase64 = "",
            wireFieldBreakdown = listOf("BLE GATT link dropped ($cleanName) — auto-reconnect started"),
            isSystemAlert = true
        )
        _lastPacketTimestampMs.value = timestampMs
        _packetFirehose.update { current ->
            if (current.size >= MAX_FIREHOSE_EVENTS) {
                current.drop(current.size - MAX_FIREHOSE_EVENTS + 1) + alertEvent
            } else {
                current + alertEvent
            }
        }
    }

    private fun recordDecodedTraceroute(traceroute: DecodedTraceroute) {
        val pending = _pendingTracerouteTargetNum.value
        val matchesPending = pending != null &&
            (traceroute.responderNodeNum == pending ||
                traceroute.forwardHops.any { it.toNodeNum == pending })
        val computedRttMs = if (matchesPending && pendingTracerouteStartedMs > 0L) {
            (clockMs() - pendingTracerouteStartedMs).coerceAtLeast(1L)
        } else {
            traceroute.roundTripMs
        }
        val enriched = traceroute.copy(
            roundTripMs = computedRttMs,
            isComplete = true
        )
        _traceroutes.update { current ->
            (listOf(enriched) + current).take(MAX_TRACEROUTE_HISTORY)
        }
        _decodedTracerouteEvents.tryEmit(enriched)
        _activeTraceroute.value = enriched
        if (matchesPending) {
            pendingTracerouteTimeoutJob?.cancel()
            pendingTracerouteTimeoutJob = null
            _pendingTracerouteTargetNum.value = null
        }
    }

    private fun recordFirmwareLogLine(line: FirmwareLogLine) {
        val normalized = if (line.id <= 0L) {
            line.copy(id = logSequence.incrementAndGet())
        } else {
            line
        }
        _firmwareLogs.update { current ->
            if (current.size >= MAX_FIRMWARE_LOG_LINES) {
                current.drop(current.size - MAX_FIRMWARE_LOG_LINES + 1) + normalized
            } else {
                current + normalized
            }
        }
    }

    private suspend fun flushTelemetryBatch(
        batch: List<LiveTelemetryUpdate>,
        nodesIncrement: Int,
        packetsIncrement: Int
    ) {
        if (batch.isNotEmpty()) {
            _incomingUpdates.emit(batch)
        }
        val nowMs = System.currentTimeMillis()
        val nowSec = nowMs / 1000L
        batch.forEach { upd ->
            val rawNum = upd.nodeNum ?: upd.nodeId.trim().removePrefix("!").toLongOrNull(16)
            val heardMs = PlannedNodeEntity.normalizeTimestampMs(upd.lastHeard)
            if (rawNum != null && heardMs != null) {
                recordLiveNodeHeard(rawNum.toInt(), heardMs)
            }
        }
        _uiState.value.myNodeNum?.let { myNum ->
            if (packetsIncrement > 0) {
                recordLiveNodeHeard(myNum.toInt(), nowMs)
            }
        }
        _lastPacketTimestampMs.update { existing ->
            if (existing == null || nowMs > existing) nowMs else existing
        }
        _uiState.update { state ->
            state.copy(
                nodesSyncedCount = state.nodesSyncedCount + nodesIncrement,
                packetsReceivedCount = state.packetsReceivedCount + packetsIncrement + (if (nodesIncrement > 0) 1 else 0),
                lastPacketEpochSeconds = nowSec
            )
        }
    }

    private fun updateConnectedShortName(shortName: String) {
        val clean = shortName.trim()
        if (clean.isEmpty()) return
        _uiState.update { state ->
            val updatedSaved = state.savedRadio?.let { saved ->
                if (saved.address == state.connectedAddress) saved.copy(shortName = clean) else saved
            }
            if (updatedSaved != null) {
                persistSavedRadio(updatedSaved)
            }
            state.copy(
                connectedShortName = clean,
                savedRadio = updatedSaved ?: state.savedRadio
            )
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun enableFromNumNotificationsLocked(
        gatt: BluetoothGatt,
        fromNumChar: BluetoothGattCharacteristic
    ): Boolean {
        if (!gatt.setCharacteristicNotification(fromNumChar, true)) {
            return false
        }
        val cccd = fromNumChar.getDescriptor(CCCD_DESCRIPTOR_UUID) ?: return true
        val deferred = CompletableDeferred<Boolean>()
        descriptorWriteDeferred = deferred
        val started = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) ==
                android.bluetooth.BluetoothStatusCodes.SUCCESS
        } else {
            @Suppress("DEPRECATION")
            cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            @Suppress("DEPRECATION")
            gatt.writeDescriptor(cccd)
        }
        val result = if (started) {
            withTimeoutOrNull(GATT_OP_TIMEOUT_MS) { deferred.await() } == true
        } else {
            false
        }
        descriptorWriteDeferred = null
        return result
    }

    @SuppressLint("MissingPermission")
    private suspend fun writeCharacteristicBytesLocked(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        payload: ByteArray
    ): Boolean {
        val deferred = CompletableDeferred<Boolean>()
        characteristicWriteDeferred = deferred
        val writeType = if (
            (characteristic.properties and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0
        ) {
            BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        } else {
            BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        }
        val started = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt.writeCharacteristic(characteristic, payload, writeType) ==
                android.bluetooth.BluetoothStatusCodes.SUCCESS
        } else {
            @Suppress("DEPRECATION")
            characteristic.writeType = writeType
            @Suppress("DEPRECATION")
            characteristic.value = payload
            @Suppress("DEPRECATION")
            gatt.writeCharacteristic(characteristic)
        }
        val ok = if (started) {
            withTimeoutOrNull(GATT_OP_TIMEOUT_MS) { deferred.await() } == true
        } else {
            false
        }
        characteristicWriteDeferred = null
        return ok
    }

    @SuppressLint("MissingPermission")
    private suspend fun readCharacteristicBytesLocked(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic
    ): ByteArray? {
        val deferred = CompletableDeferred<ByteArray?>()
        characteristicReadDeferred = deferred
        val started = runCatching { gatt.readCharacteristic(characteristic) }.getOrDefault(false)
        val result = if (started) {
            withTimeoutOrNull(GATT_OP_TIMEOUT_MS) { deferred.await() }
        } else {
            null
        }
        characteristicReadDeferred = null
        return result
    }

    @SuppressLint("MissingPermission")
    private suspend fun readRemoteRssiLocked(gatt: BluetoothGatt): Boolean {
        val deferred = CompletableDeferred<Boolean>()
        rssiReadDeferred = deferred
        val started = runCatching { gatt.readRemoteRssi() }.getOrDefault(false)
        val ok = if (started) {
            withTimeoutOrNull(GATT_OP_TIMEOUT_MS) { deferred.await() } == true
        } else {
            false
        }
        rssiReadDeferred = null
        return ok
    }

    @SuppressLint("MissingPermission")
    private fun createGattCallback(attemptId: Long): BluetoothGattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (connectionAttemptSeq.get() != attemptId) {
                runCatching { gatt.disconnect() }
                runCatching { gatt.close() }
                return
            }
            if (status != BluetoothGatt.GATT_SUCCESS) {
                lastSessionGattStatus = status
            }
            if (status == BluetoothGatt.GATT_SUCCESS && newState == BluetoothProfile.STATE_CONNECTED) {
                connectDeferred?.complete(true)
                recordBleEvent("onConnectionStateChange connected status=$status")
                runCatching { gatt.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH) }

                // Request MTU first and wait for onMtuChanged before discoverServices.
                // A fallback timer covers peripherals that ignore requestMtu.
                mtuFallbackJob?.cancel()
                mtuFallbackJob = scope.launch {
                    delay(POST_CONNECT_MTU_DELAY_MS)
                    if (!isActive || !shouldStayConnected || connectionAttemptSeq.get() != attemptId) {
                        return@launch
                    }
                    val mtuStarted = runCatching { gatt.requestMtu(REQUESTED_MTU) }.getOrDefault(false)
                    if (!mtuStarted) {
                        mtuDeferred?.complete(DEFAULT_BLE_MTU)
                        if (initialDiscoverStarted.compareAndSet(false, true)) {
                            runCatching { gatt.discoverServices() }
                        }
                        return@launch
                    }
                    delay(MTU_DISCOVER_FALLBACK_DELAY_MS)
                    if (isActive && shouldStayConnected && connectionAttemptSeq.get() == attemptId) {
                        mtuDeferred?.complete(DEFAULT_BLE_MTU)
                        if (initialDiscoverStarted.compareAndSet(false, true)) {
                            recordBleEvent("MTU callback missing; discovering services with fallback")
                            runCatching { gatt.discoverServices() }
                        }
                    }
                }
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED ||
                (status != BluetoothGatt.GATT_SUCCESS && newState != BluetoothProfile.STATE_CONNECTED)
            ) {
                mtuFallbackJob?.cancel()
                mtuFallbackJob = null
                connectDeferred?.complete(false)
                mtuDeferred?.complete(DEFAULT_BLE_MTU)
                bondDeferred?.complete(false)
                descriptorWriteDeferred?.complete(false)
                characteristicWriteDeferred?.complete(false)
                characteristicReadDeferred?.complete(null)
                rssiReadDeferred?.complete(false)
                discoveryEventsChannel.close()
                disconnectSignal?.complete(Unit)
                recordBleEvent("onConnectionStateChange disconnected status=$status newState=$newState")
                // Session teardown owns disconnect()+close(); closing here races the next connectGatt.
            }
        }

        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
            if (connectionAttemptSeq.get() != attemptId) return
            val negotiated = if (status == BluetoothGatt.GATT_SUCCESS) mtu else DEFAULT_BLE_MTU
            mtuDeferred?.complete(negotiated)
            _uiState.update { it.copy(negotiatedMtu = negotiated.coerceAtLeast(DEFAULT_BLE_MTU)) }

            mtuFallbackJob?.cancel()
            mtuFallbackJob = null
            recordBleEvent("onMtuChanged mtu=$negotiated status=$status")
            if (initialDiscoverStarted.compareAndSet(false, true)) {
                runCatching { gatt.discoverServices() }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (connectionAttemptSeq.get() != attemptId) return
            val chars = findMeshtasticChars(gatt)
            val bondState = runCatching { gatt.device.bondState }.getOrDefault(BluetoothDevice.BOND_NONE)

            if (bondState == BluetoothDevice.BOND_BONDING) {
                // Pairing dialog is still in flight; wait for ACTION_BOND_STATE_CHANGED
                // (BOND_BONDED triggers another discoverServices() pass).
                _uiState.update { it.copy(isPairing = true) }
                discoveryEventsChannel.trySend(ServiceDiscoveryOutcome.AwaitingBond)
                return
            }

            if (status != BluetoothGatt.GATT_SUCCESS) {
                lastSessionGattStatus = status
                discoveryEventsChannel.trySend(ServiceDiscoveryOutcome.Failed(status))
                return
            }

            if (chars.allPresent) {
                discoveryEventsChannel.trySend(ServiceDiscoveryOutcome.Ready(chars))
            } else {
                discoveryEventsChannel.trySend(ServiceDiscoveryOutcome.MissingChars(chars.discoveredServiceUuids))
            }
        }

        override fun onDescriptorWrite(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int
        ) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                lastSessionGattStatus = status
            }
            descriptorWriteDeferred?.complete(status == BluetoothGatt.GATT_SUCCESS)
        }

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                lastSessionGattStatus = status
            }
            characteristicWriteDeferred?.complete(status == BluetoothGatt.GATT_SUCCESS)
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                @Suppress("DEPRECATION")
                val value = if (status == BluetoothGatt.GATT_SUCCESS) characteristic.value else null
                characteristicReadDeferred?.complete(value)
            }
        }

        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
            status: Int
        ) {
            characteristicReadDeferred?.complete(
                if (status == BluetoothGatt.GATT_SUCCESS) value else null
            )
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                val uuid = characteristic.uuid
                if (uuid.toString().equals(FROMNUM_CHAR_UUID.toString(), ignoreCase = true)) {
                    fromNumChannel.trySend(Unit)
                } else if (isLogRadioUuid(uuid)) {
                    @Suppress("DEPRECATION")
                    val raw = characteristic.value?.copyOf() ?: return
                    handleLogRadioNotification(raw)
                }
            }
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            val uuid = characteristic.uuid
            if (uuid.toString().equals(FROMNUM_CHAR_UUID.toString(), ignoreCase = true)) {
                fromNumChannel.trySend(Unit)
            } else if (isLogRadioUuid(uuid)) {
                handleLogRadioNotification(value.copyOf())
            }
        }

        override fun onReadRemoteRssi(gatt: BluetoothGatt, rssi: Int, status: Int) {
            if (connectionAttemptSeq.get() == attemptId && status == BluetoothGatt.GATT_SUCCESS) {
                _uiState.update { it.copy(connectedRssiDbm = rssi) }
            }
            rssiReadDeferred?.complete(status == BluetoothGatt.GATT_SUCCESS)
        }
    }

    private fun handleLogRadioNotification(bytes: ByteArray) {
        if (bytes.isEmpty()) return
        val nowMs = System.currentTimeMillis()
        scope.launch(Dispatchers.Default) {
            val line = MeshtasticWireInspector.decodeLogRecord(
                bytes = bytes,
                timestampMs = nowMs,
                sequenceId = logSequence.incrementAndGet(),
                fromLogRadioChar = true
            ) ?: return@launch
            recordFirmwareLogLine(line)
        }
    }

    @SuppressLint("MissingPermission")
    private fun closeActiveGatt() {
        val gatt = activeGatt
        activeGatt = null
        activeGattQueue = null
        activeToRadioChar = null
        pendingTracerouteTimeoutJob?.cancel()
        pendingTracerouteTimeoutJob = null
        _pendingTracerouteTargetNum.value = null
        devicePollTimeoutJob?.cancel()
        devicePollTimeoutJob = null
        envPollTimeoutJob?.cancel()
        envPollTimeoutJob = null
        noiseFloorPollTimeoutJob?.cancel()
        noiseFloorPollTimeoutJob = null
        devicePollCooldownJob?.cancel()
        devicePollCooldownJob = null
        envPollCooldownJob?.cancel()
        envPollCooldownJob = null
        noiseFloorPollCooldownJob?.cancel()
        noiseFloorPollCooldownJob = null
        _telemetryPollState.value = TelemetryPollUiState()
        if (_rangeTestState.value.isActive) {
            stopRangeTest(RangeTestAutoStopReason.BLE_DISCONNECTED)
        }
        mtuFallbackJob?.cancel()
        mtuFallbackJob = null
        connectDeferred?.complete(false)
        mtuDeferred?.complete(DEFAULT_BLE_MTU)
        bondDeferred?.complete(false)
        descriptorWriteDeferred?.complete(false)
        characteristicWriteDeferred?.complete(false)
        characteristicReadDeferred?.complete(null)
        rssiReadDeferred?.complete(false)
        discoveryEventsChannel.close()
        disconnectSignal?.complete(Unit)
        if (gatt != null) {
            runCatching { gatt.disconnect() }
            runCatching { gatt.close() }
        }
    }

    private fun recordBleEvent(message: String) {
        val snapshot = bleEventLog.append(message, clockMs())
        _uiState.update { it.copy(bleEventLog = snapshot) }
    }

    private fun publishConnectionReason() {
        _uiState.update { state ->
            state.copy(
                connectionReason = BleLinkDiagnostics.formatConnectionReason(
                    status = state.status,
                    gattStatus = state.lastGattStatus,
                    lastError = state.lastError,
                    reconnectAttempt = state.reconnectAttempt
                ),
                bleEventLog = bleEventLog.snapshot()
            )
        }
    }

    private fun persistSavedRadio(radio: SavedBleRadio) {
        prefs?.edit()?.apply {
            putString(KEY_SAVED_ADDRESS, radio.address)
            putString(KEY_SAVED_NAME, radio.name)
            putString(KEY_SAVED_SHORT_NAME, radio.shortName)
            putString(KEY_LAST_CONNECTED_ADDRESS, radio.address)
            putString(KEY_LAST_CONNECTED_NAME, radio.name)
            apply()
        }
    }

    private fun persistShouldAutoReconnect(shouldReconnect: Boolean) {
        prefs?.edit()?.putBoolean(KEY_SHOULD_AUTO_RECONNECT, shouldReconnect)?.apply()
    }

    private fun loadPersistedShouldAutoReconnect(): Boolean {
        val p = prefs ?: return false
        val hasSaved = !p.getString(KEY_LAST_CONNECTED_ADDRESS, null).isNullOrBlank() ||
            !p.getString(KEY_SAVED_ADDRESS, null).isNullOrBlank()
        if (!hasSaved) return false
        return p.getBoolean(KEY_SHOULD_AUTO_RECONNECT, true)
    }

    private fun loadSavedRadio(): SavedBleRadio? {
        val p = prefs ?: return null
        val address = (p.getString(KEY_LAST_CONNECTED_ADDRESS, null)
            ?: p.getString(KEY_SAVED_ADDRESS, null))
            ?.trim()?.takeIf { it.isNotEmpty() }
            ?: return null
        val name = (p.getString(KEY_LAST_CONNECTED_NAME, null)
            ?: p.getString(KEY_SAVED_NAME, null))
            ?.trim()?.takeIf { it.isNotEmpty() }
            ?: "Meshtastic Radio"
        val shortName = p.getString(KEY_SAVED_SHORT_NAME, null)?.trim()?.takeIf { it.isNotEmpty() }
        return SavedBleRadio(address = address, name = name, shortName = shortName)
    }

    companion object {
        val MESHTASTIC_SERVICE_UUID: UUID = UUID.fromString("6ba1b218-15a8-461f-9fa8-5dcae273eafd")
        val TORADIO_CHAR_UUID: UUID = UUID.fromString("f75c76d2-129e-4dad-a1dd-7866124401e7")
        val FROMRADIO_CHAR_UUID: UUID = UUID.fromString("2c55e69e-4993-11ed-b878-0242ac120002")
        val FROMNUM_CHAR_UUID: UUID = UUID.fromString("ed9da18c-a800-4f66-a670-aa7547e34453")
        val LOGRADIO_CHAR_UUID: UUID = UUID.fromString("5a3d6e49-06e6-4423-9944-e9de8cdf9547")
        val LOGRADIO_LEGACY_CHAR_UUID: UUID = UUID.fromString("6c6fd238-78fa-436b-aacf-15c5be1ef2e2")

        val TO_RADIO_CHARACTERISTIC_UUID: UUID = TORADIO_CHAR_UUID
        val FROM_RADIO_CHARACTERISTIC_UUID: UUID = FROMRADIO_CHAR_UUID
        val FROM_NUM_CHARACTERISTIC_UUID: UUID = FROMNUM_CHAR_UUID
        val CCCD_DESCRIPTOR_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

        fun isLogRadioUuid(uuid: UUID?): Boolean {
            val s = uuid?.toString() ?: return false
            return s.equals(LOGRADIO_CHAR_UUID.toString(), ignoreCase = true) ||
                s.equals(LOGRADIO_LEGACY_CHAR_UUID.toString(), ignoreCase = true)
        }

        const val GATT_CLOSE_SETTLE_MS = 300L
        const val PHASE1_WINDOW_MS = 60_000L
        const val PHASE1_FIRST_DELAY_MS = 1_000L
        const val PHASE1_REPEAT_DELAY_MS = 3_000L
        const val PHASE2_END_MS = 600_000L
        const val PHASE2_INTERVAL_MS = 10_000L
        const val PHASE2_SCAN_PULSE_MS = 3_000L
        const val PHASE3_INTERVAL_MS = 25_000L

        const val DISCONNECT_FIREHOSE_MESSAGE = "[DISCONNECTED — Auto-reconnecting...]"

        fun computeReconnectStep(
            elapsedSinceDisconnectMs: Long,
            attemptIndexInPhaseEpisode: Int
        ): BleReconnectStep = when {
            elapsedSinceDisconnectMs < PHASE1_WINDOW_MS -> BleReconnectStep(
                phase = BleReconnectPhase.FAST_RECOVERY,
                delayMs = if (attemptIndexInPhaseEpisode <= 0) PHASE1_FIRST_DELAY_MS else PHASE1_REPEAT_DELAY_MS,
                requiresTargetedScanPulse = false
            )
            elapsedSinceDisconnectMs < PHASE2_END_MS -> BleReconnectStep(
                phase = BleReconnectPhase.ACTIVE_SCAN,
                delayMs = PHASE2_INTERVAL_MS,
                requiresTargetedScanPulse = true
            )
            else -> BleReconnectStep(
                phase = BleReconnectPhase.FIELD_PATROL,
                delayMs = PHASE3_INTERVAL_MS,
                requiresTargetedScanPulse = false
            )
        }

        val RECONNECT_BACKOFF_MS: List<Long> = listOf(1_000L, 3_000L, 10_000L, 25_000L)

        const val MAX_FIREHOSE_EVENTS = 250
        const val MAX_FIRMWARE_LOG_LINES = 300
        const val MAX_TRACEROUTE_HISTORY = 50
        private const val TRACEROUTE_REPLY_TIMEOUT_MS = 30_000L
        private const val TELEMETRY_POLL_TIMEOUT_MS = 12_000L
        private const val TELEMETRY_POLL_COOLDOWN_SEC = 8
        const val NOISE_FLOOR_WINDOW_SIZE = 20
        const val VALID_NOISE_FLOOR_MIN_DBM = -145
        const val VALID_NOISE_FLOOR_MAX_DBM = -50

        const val GATT_ERROR_STATUS = BleLinkDiagnostics.GATT_ERROR_STATUS
        const val GATT_CONN_TIMEOUT_STATUS = BleLinkDiagnostics.GATT_CONN_TIMEOUT_STATUS
        const val GATT_CONNECT_HINT_133_OR_8 =
            "Could not connect to radio. Make sure the official Meshtastic app is disconnected and the node is awake."

        private const val REQUESTED_MTU = 512
        private const val DEFAULT_BLE_MTU = 23
        private const val SCAN_DURATION_MS = 12_000L
        private const val SCAN_STOP_SETTLE_MS = 150L
        private const val POST_CONNECT_MTU_DELAY_MS = 300L
        private const val MTU_DISCOVER_FALLBACK_DELAY_MS = 1_500L
        private const val CONNECT_TIMEOUT_MS = 20_000L
        private const val LAUNCH_CONNECT_TIMEOUT_MS = 15_000L
        private const val AUTO_CONNECT_TIMEOUT_MS = 30_000L
        private const val MTU_WAIT_TIMEOUT_MS = 4_000L
        private const val GATT_CACHE_REFRESH_SETTLE_MS = 400L
        private const val SERVICE_DISCOVERY_TIMEOUT_MS = 8_000L
        private const val GATT_OP_TIMEOUT_MS = 4_500L
        private const val BOND_TIMEOUT_MS = 40_000L
        private const val IDLE_POLL_CHECK_MS = 15_000L
        private const val HANDSHAKE_BATCH_SIZE = 12
        private const val MAX_DRAIN_FRAMES_PER_BURST = 2_000

        private const val PREFS_NAME = "lemesh_ble_sync_prefs"
        private const val KEY_SAVED_ADDRESS = "saved_ble_address"
        private const val KEY_SAVED_NAME = "saved_ble_name"
        private const val KEY_SAVED_SHORT_NAME = "saved_ble_short_name"
        private const val KEY_LAST_CONNECTED_ADDRESS = "last_connected_device_address"
        private const val KEY_LAST_CONNECTED_NAME = "last_connected_device_name"
        private const val KEY_SHOULD_AUTO_RECONNECT = "should_auto_reconnect"

        internal fun formatMissingPhoneApiCharacteristicsError(foundServiceUuids: List<UUID>): String {
            val formattedServices = if (foundServiceUuids.isEmpty()) {
                "none"
            } else {
                foundServiceUuids.joinToString(", ") { it.toString() }
            }
            return "Missing PhoneAPI chars. Found services: [$formattedServices]"
        }

        internal fun formatGattFailureMessage(
            gattStatus: Int?,
            isLaunchAutoConnect: Boolean,
            explicitFailureMessage: String? = null
        ): String? {
            if (isLaunchAutoConnect) return null
            if (gattStatus == GATT_ERROR_STATUS || gattStatus == GATT_CONN_TIMEOUT_STATUS) {
                return GATT_CONNECT_HINT_133_OR_8
            }
            return explicitFailureMessage?.takeIf { it.isNotBlank() }
        }

        fun requiredBlePermissions(): Array<String> =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                arrayOf(
                    Manifest.permission.BLUETOOTH_SCAN,
                    Manifest.permission.BLUETOOTH_CONNECT
                )
            } else {
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION
                )
            }

        fun requiredBleAndNotificationPermissions(includeNotifications: Boolean = true): Array<String> {
            val base = requiredBlePermissions().toMutableList()
            if (includeNotifications && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                base.add(Manifest.permission.POST_NOTIFICATIONS)
            }
            return base.toTypedArray()
        }

        fun hasBlePermissions(context: Context): Boolean =
            requiredBlePermissions().all { permission ->
                ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
            }

        fun hasNotificationPermission(context: Context): Boolean =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
    }
}
