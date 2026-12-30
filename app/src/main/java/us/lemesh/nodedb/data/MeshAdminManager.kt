package us.lemesh.nodedb.data

import org.meshtastic.proto.Config
import org.meshtastic.proto.ModuleConfig
import java.util.Base64

enum class RangeTestAutoStopReason(val message: String) {
    MANUAL_STOP("Range Test stopped by operator"),
    PACKET_CAP_REACHED("Range Test completed — packet cap reached"),
    BLE_DISCONNECTED("Range Test stopped — BLE connection dropped"),
    STATIONARY_TIMEOUT("Range Test auto-stopped — stationary < 15m for 3 minutes")
}

data class RangeTestConfig(
    val intervalSec: Int = 30,
    val maxHopLimit: Int = 1,
    val packetCap: Int = 50
) {
    fun normalized(): RangeTestConfig = copy(
        intervalSec = intervalSec.coerceIn(10, 300),
        maxHopLimit = maxHopLimit.coerceIn(0, 1), // Hard-capped at 1 hop
        packetCap = packetCap.coerceIn(1, 200)
    )
}

data class RangeTestSenderStats(
    val senderNodeNum: Long,
    val highestSeq: Int,
    val receivedCount: Int,
    val missedSeqs: List<Int>,
    val lastSnrDb: Float?,
    val lastRssiDbm: Int?,
    val lastReceivedAtMs: Long,
    val receivedSeqSet: Set<Int> = emptySet()
) {
    val expectedCount: Int get() = highestSeq.coerceAtLeast(receivedCount).coerceAtLeast(1)
    val pdrPct: Float get() = ((receivedCount.toFloat() / expectedCount.toFloat()) * 100f).coerceIn(0f, 100f)

    fun recordSequence(
        seq: Int,
        rxSnr: Float?,
        rxRssi: Int?,
        timestampMs: Long
    ): RangeTestSenderStats {
        val nextSet = (receivedSeqSet + seq)
        val nextHigh = maxOf(highestSeq, seq)
        val missing = if (nextHigh <= 1) {
            emptyList()
        } else {
            val startSeq = maxOf(1, nextHigh - 199)
            (startSeq..nextHigh).filter { it !in nextSet }
        }
        return copy(
            highestSeq = nextHigh,
            receivedCount = nextSet.size,
            missedSeqs = missing,
            lastSnrDb = rxSnr ?: lastSnrDb,
            lastRssiDbm = rxRssi ?: lastRssiDbm,
            lastReceivedAtMs = maxOf(lastReceivedAtMs, timestampMs),
            receivedSeqSet = nextSet
        )
    }
}

data class RangeTestState(
    val isActive: Boolean = false,
    val config: RangeTestConfig = RangeTestConfig(),
    val sentCount: Int = 0,
    val startedAtMs: Long? = null,
    val nextTxAtMs: Long? = null,
    val lastStopReason: RangeTestAutoStopReason? = null,
    val senderStatsByNode: Map<Long, RangeTestSenderStats> = emptyMap(),
    val anchorLat: Double? = null,
    val anchorLon: Double? = null,
    val stationarySinceMs: Long? = null
) {
    val overallPdrPct: Float?
        get() {
            val stats = senderStatsByNode.values
            if (stats.isEmpty()) return null
            val sumRx = stats.sumOf { it.receivedCount }
            val sumExpected = stats.sumOf { it.expectedCount }
            if (sumExpected <= 0) return null
            return ((sumRx.toFloat() / sumExpected.toFloat()) * 100f).coerceIn(0f, 100f)
        }

    companion object {
        const val STATIONARY_DISPLACEMENT_METERS = 15.0
        const val STATIONARY_TIMEOUT_MS = 180_000L
    }
}

data class TelemetryPollUiState(
    val isPending: Boolean = false,
    val targetNodeNum: Long? = null,
    val pollType: TelemetryPollType = TelemetryPollType.DEVICE,
    val isSignalNfProbe: Boolean = false,
    val isPollingDevice: Boolean = false,
    val isPollingEnvironment: Boolean = false,
    val isPollingNoiseFloor: Boolean = false,
    val deviceTargetNodeNum: Long? = null,
    val environmentTargetNodeNum: Long? = null,
    val noiseFloorTargetNodeNum: Long? = null,
    val deviceCooldownRemainingSec: Int = 0,
    val environmentCooldownRemainingSec: Int = 0,
    val noiseFloorCooldownRemainingSec: Int = 0,
    val activePacketId: Long? = null,
    val startedAtMs: Long? = null,
    val lastCompletedAtMs: Long? = null,
    val statusNote: String? = null
) {
    fun isDevicePendingFor(nodeNum: Long?): Boolean =
        nodeNum != null && (
            (isPollingDevice && (deviceTargetNodeNum == null || deviceTargetNodeNum == nodeNum)) ||
                (isPending && !isSignalNfProbe && targetNodeNum == nodeNum &&
                    (pollType == TelemetryPollType.DEVICE || pollType == TelemetryPollType.POWER))
            )

    fun isEnvironmentPendingFor(nodeNum: Long?): Boolean =
        nodeNum != null && (
            (isPollingEnvironment && (environmentTargetNodeNum == null || environmentTargetNodeNum == nodeNum)) ||
                (isPending && !isSignalNfProbe && targetNodeNum == nodeNum &&
                    pollType == TelemetryPollType.ENVIRONMENT)
            )

    fun isNoiseFloorPendingFor(nodeNum: Long?): Boolean =
        nodeNum != null && (
            (isPollingNoiseFloor && (noiseFloorTargetNodeNum == null || noiseFloorTargetNodeNum == nodeNum)) ||
                (isPending && targetNodeNum == nodeNum &&
                    (isSignalNfProbe || pollType == TelemetryPollType.LOCAL_STATS))
            )
}

data class RadioProfileSnapshot(
    val firmwareVersion: String? = null,
    val hwModel: String? = null,
    val ownerLongName: String? = null,
    val ownerShortName: String? = null,
    val deviceConfig: Config.DeviceConfig? = null,
    val loraConfig: Config.LoRaConfig? = null,
    val telemetryConfig: ModuleConfig.TelemetryConfig? = null,
    val positionConfig: Config.PositionConfig? = null,
    val powerConfig: Config.PowerConfig? = null,
    val networkConfig: Config.NetworkConfig? = null,
    val displayConfig: Config.DisplayConfig? = null,
    val bluetoothConfig: Config.BluetoothConfig? = null,
    val securityConfig: Config.SecurityConfig? = null,
    val mqttConfig: ModuleConfig.MQTTConfig? = null,
    val serialConfig: ModuleConfig.SerialConfig? = null,
    val externalNotificationConfig: ModuleConfig.ExternalNotificationConfig? = null,
    val storeForwardConfig: ModuleConfig.StoreForwardConfig? = null,
    val rangeTestConfig: ModuleConfig.RangeTestConfig? = null,
    val cannedMessageConfig: ModuleConfig.CannedMessageConfig? = null,
    val neighborInfoConfig: ModuleConfig.NeighborInfoConfig? = null,
    val detectionSensorConfig: ModuleConfig.DetectionSensorConfig? = null,
    val paxcounterConfig: ModuleConfig.PaxcounterConfig? = null,
    val channels: List<RadioChannelProfileItem> = emptyList(),
    val metadata: DeviceMetadataSummary? = null,
    val capturedAtMs: Long = System.currentTimeMillis()
) {
    fun toEntity(name: String): RadioProfileEntity {
        val fullCfg = Config(
            device = deviceConfig,
            position = positionConfig,
            power = powerConfig,
            network = networkConfig,
            display = displayConfig,
            lora = loraConfig,
            bluetooth = bluetoothConfig,
            security = securityConfig
        )
        val fullModCfg = ModuleConfig(
            mqtt = mqttConfig,
            serial = serialConfig,
            external_notification = externalNotificationConfig,
            store_forward = storeForwardConfig,
            range_test = rangeTestConfig,
            telemetry = telemetryConfig,
            canned_message = cannedMessageConfig,
            neighbor_info = neighborInfoConfig,
            detection_sensor = detectionSensorConfig,
            paxcounter = paxcounterConfig
        )
        val cfgB64 = Base64.getEncoder().encodeToString(Config.ADAPTER.encode(fullCfg))
        val modB64 = Base64.getEncoder().encodeToString(ModuleConfig.ADAPTER.encode(fullModCfg))
        val url = MeshtasticChannelUrlCodec.encodeUrl(channels = channels, loraConfig = loraConfig)
        return RadioProfileEntity(
            name = name.trim().ifBlank { "Radio Profile" },
            createdAtMs = capturedAtMs,
            firmwareVersion = firmwareVersion ?: metadata?.firmwareVersion,
            hwModel = hwModel ?: metadata?.hwModel,
            role = deviceConfig?.role?.name ?: metadata?.role,
            modemPreset = loraConfig?.let {
                if (it.use_preset) MeshtasticBleParser.formatModemPresetName(it.modem_preset) else "Custom"
            },
            hopLimit = loraConfig?.hop_limit?.takeIf { it in 1..7 },
            txPowerDbm = loraConfig?.tx_power?.takeIf { it > 0 },
            region = loraConfig?.region?.name?.takeIf { it != "UNSET" },
            telemetryDeviceIntervalSec = telemetryConfig?.device_update_interval?.takeIf { it > 0 },
            telemetryEnvIntervalSec = telemetryConfig?.environment_update_interval?.takeIf { it > 0 },
            channelsJson = RadioProfileEntity.encodeChannelsJson(channels),
            configBlobBase64 = cfgB64,
            moduleConfigBlobBase64 = modB64,
            meshtasticUrl = url
        )
    }
}

data class ProfileDiffItem(
    val fieldLabel: String,
    val currentValue: String,
    val targetValue: String
) {
    val isChanged: Boolean get() = currentValue != targetValue
}

enum class RemoteAdminAuthMode {
    LOCAL,
    PKI_DM,
    ADMIN_CHANNEL,
    UNAVAILABLE
}

data class RemoteAdminUiState(
    val targetNodeNum: Long? = null,
    val targetNodeName: String = "",
    val authMode: RemoteAdminAuthMode = RemoteAdminAuthMode.UNAVAILABLE,
    val adminChannelIndex: Int? = null,
    val isFetching: Boolean = false,
    val isApplying: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val firmwareVersion: String? = null,
    val hwModel: String? = null,
    val hasPkc: Boolean? = null,
    val role: Config.DeviceConfig.Role = Config.DeviceConfig.Role.CLIENT,
    val hopLimit: Int = 3,
    val txPowerDbm: Int = 30,
    val deviceTelemetryIntervalSec: Int = 900,
    val envTelemetryIntervalSec: Int = 900,
    val remoteLoraConfig: Config.LoRaConfig? = null,
    val remoteDeviceConfig: Config.DeviceConfig? = null,
    val remoteTelemetryConfig: ModuleConfig.TelemetryConfig? = null,
    val remotePositionConfig: Config.PositionConfig? = null,
    val remoteMqttConfig: ModuleConfig.MQTTConfig? = null,
    val ownerLongName: String = "",
    val ownerShortName: String = "",
    val sessionReady: Boolean = false,
    val targetPublicKeyBase64: String? = null
)

data class MeasuredOverAirLink(
    val fromLabel: String,
    val toLabel: String,
    val distanceKm: Double,
    val observedSnrDb: Double?,
    val frequencyMhz: Double,
    val hopCount: Int,
    val returnSnrDb: Double? = null
)
