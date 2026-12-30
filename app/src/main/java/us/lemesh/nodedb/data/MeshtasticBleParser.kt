package us.lemesh.nodedb.data

import okio.ByteString.Companion.encodeUtf8
import okio.ByteString.Companion.toByteString
import org.json.JSONObject
import org.meshtastic.proto.AdminMessage
import org.meshtastic.proto.Channel
import org.meshtastic.proto.ChannelSettings
import org.meshtastic.proto.Config
import org.meshtastic.proto.Data
import org.meshtastic.proto.DeviceMetadata
import org.meshtastic.proto.DeviceMetrics as ProtoDeviceMetrics
import org.meshtastic.proto.EnvironmentMetrics as ProtoEnvironmentMetrics
import org.meshtastic.proto.FromRadio
import org.meshtastic.proto.MeshPacket
import org.meshtastic.proto.ModuleConfig
import org.meshtastic.proto.NeighborInfo
import org.meshtastic.proto.NodeInfo
import org.meshtastic.proto.PortNum
import org.meshtastic.proto.Position
import org.meshtastic.proto.PowerMetrics
import org.meshtastic.proto.RouteDiscovery
import org.meshtastic.proto.Routing
import org.meshtastic.proto.Telemetry
import org.meshtastic.proto.ToRadio
import org.meshtastic.proto.User
import java.util.Base64
import java.util.Locale
import kotlin.math.abs

data class MeshChannelConfig(
    val index: Int,
    val name: String,
    val role: String
) {
    val isDisabled: Boolean get() = role.equals("DISABLED", ignoreCase = true)
    val isPrimary: Boolean get() = role.equals("PRIMARY", ignoreCase = true) || index == 0

    companion object {
        val DEFAULT_PRIMARY = MeshChannelConfig(
            index = 0,
            name = "LongFast",
            role = "PRIMARY"
        )
    }
}

data class IncomingTextMessageEvent(
    val packetId: Long,
    val senderNodeNum: Long,
    val recipientNodeNum: Long,
    val channelIndex: Int,
    val text: String,
    val rxSnr: Float?,
    val rxRssi: Int?,
    val hopsUsed: Int,
    val timestampMs: Long,
    val replyId: Long = 0L,
    val isReaction: Boolean = false
)

data class RoutingReceiptEvent(
    val requestId: Long,
    val fromNodeNum: Long,
    val errorReason: String,
    val isNoneError: Boolean,
    val rxSnr: Float?,
    val rxRssi: Int?,
    val hopsUsed: Int?
)

data class MeshProbeReplyEvent(
    val requestId: Long,
    val fromNodeNum: Long,
    val isAck: Boolean,
    val isError: Boolean,
    val errorReason: String? = null,
    val rxSnr: Float? = null,
    val rxRssi: Int? = null,
    val hopsUsed: Int? = null,
    val timestampMs: Long
)

sealed class ParsedFromRadioEvent {
    data class MyNodeInfoEvent(
        val myNodeNum: Long,
        val nodeId: String
    ) : ParsedFromRadioEvent()

    data class ConfigCompleteEvent(
        val configId: Int
    ) : ParsedFromRadioEvent()

    data class ChannelConfigEvent(
        val channel: MeshChannelConfig,
        val rawNameBlank: Boolean
    ) : ParsedFromRadioEvent()

    data class LoraConfigEvent(
        val modemPresetLabel: String,
        val defaultHopLimit: Int
    ) : ParsedFromRadioEvent()

    data class TelemetryBatchEvent(
        val updates: List<LiveTelemetryUpdate>,
        val isNodeInfoRecord: Boolean = false,
        val selfShortName: String? = null
    ) : ParsedFromRadioEvent()

    data class LogRecordEvent(
        val logLine: FirmwareLogLine
    ) : ParsedFromRadioEvent()

    data object Ignored : ParsedFromRadioEvent()
}

/**
 * Pure Kotlin parser/encoder for Meshtastic PhoneAPI BLE protobuf frames
 * (`org.meshtastic:protobufs` Wire KMP models).
 */
object MeshtasticBleParser {

    private const val COORDINATE_SCALE = 1e-7
    private const val UNKNOWN_TRACEROUTE_SNR = -128
    const val UNKNOWN_TRACEROUTE_NODE = -1 // 0xFFFFFFFF placeholder used by RouteDiscovery

    fun isUnknownTracerouteNodeNum(nodeNum: Int): Boolean {
        val unsigned = unsignedNodeNum(nodeNum)
        return unsigned == 0L || unsigned == 0xFFFFFFFFL
    }

    fun decodeTracerouteSnrDb(rawQuarterDb: Int?): Float? {
        if (rawQuarterDb == null) return null
        // Meshtastic stores unknown SNR as int8 -128. Values outside the int8 SNR
        // range are also treated as unknown so a bad sentinel cannot shift later hops.
        if (rawQuarterDb == UNKNOWN_TRACEROUTE_SNR ||
            rawQuarterDb == Int.MIN_VALUE ||
            rawQuarterDb < -128 ||
            rawQuarterDb > 127
        ) {
            return null
        }
        return rawQuarterDb / 4.0f
    }

    /**
     * Builds requester -> route[i] -> responder without dropping unknown placeholders.
     * [route] stays index-aligned with the positional SNR array.
     */
    fun buildTracerouteNodeChain(
        startNodeNum: Int,
        route: List<Int>,
        endNodeNum: Int
    ): List<Int> = buildList {
        add(startNodeNum)
        route.forEach { add(it) }
        add(endNodeNum)
    }

    fun unsignedNodeNum(rawNum: Int): Long = rawNum.toLong() and 0xFFFFFFFFL

    fun formatNodeId(nodeNum: Long): String = LiveTelemetryUpdate.formatNodeNumAsHex(nodeNum)

    fun buildWantConfigPacket(configId: Int): ByteArray {
        val safeId = if (configId > 0) configId else 1
        return ToRadio.ADAPTER.encode(ToRadio(want_config_id = safeId))
    }

    /**
     * Builds a `ToRadio` `MeshPacket` targeting [targetNodeNum] with `TRACEROUTE_APP` (`70`),
     * `channel = 0`, `hop_limit = 7`, `want_ack = true`, and `Data.want_response = true`.
     */
    fun buildTracerouteRequestPacket(
        targetNodeNum: Int,
        packetId: Int = kotlin.random.Random.nextInt(1, Int.MAX_VALUE)
    ): ByteArray {
        val safePacketId = if (packetId > 0) packetId else (packetId and 0x7FFFFFFF).coerceAtLeast(1)
        val packet = MeshPacket(
            to = targetNodeNum,
            channel = 0,
            id = safePacketId,
            hop_limit = 7,
            want_ack = true,
            decoded = Data(
                portnum = PortNum.TRACEROUTE_APP,
                payload = okio.ByteString.EMPTY,
                want_response = true
            )
        )
        return ToRadio.ADAPTER.encode(ToRadio(packet = packet))
    }

    /**
     * Builds a `ToRadio` `MeshPacket` carrying UTF-8 text on `PortNum.TEXT_MESSAGE_APP` (`1`)
     * with `want_ack = true`, enforcing the 228-byte Meshtastic payload ceiling.
     */
    fun buildTextMessagePacket(
        text: String,
        recipientNodeNum: Long = MeshMessageEntity.BROADCAST_NODE_NUM,
        channelIndex: Int = 0,
        packetId: Int = kotlin.random.Random.nextInt(1, Int.MAX_VALUE),
        hopLimit: Int = 3
    ): ByteArray {
        val utf8Bytes = text.toByteArray(Charsets.UTF_8)
        require(utf8Bytes.isNotEmpty()) { "Message text must not be empty." }
        require(utf8Bytes.size <= MeshMessageEntity.MAX_UTF8_BYTES) {
            "Message exceeds ${MeshMessageEntity.MAX_UTF8_BYTES} UTF-8 bytes (${utf8Bytes.size})."
        }
        val safePacketId = if (packetId != 0) packetId else 1
        val packet = MeshPacket(
            to = recipientNodeNum.toInt(),
            channel = channelIndex.coerceIn(0, 7),
            id = safePacketId,
            hop_limit = hopLimit.coerceIn(1, 7),
            want_ack = true,
            decoded = Data(
                portnum = PortNum.TEXT_MESSAGE_APP,
                payload = text.encodeUtf8()
            )
        )
        return ToRadio.ADAPTER.encode(ToRadio(packet = packet))
    }

    fun formatModemPresetName(preset: Config.LoRaConfig.ModemPreset?): String = when (preset) {
        Config.LoRaConfig.ModemPreset.LONG_FAST -> "LongFast"
        Config.LoRaConfig.ModemPreset.LONG_SLOW -> "LongSlow"
        Config.LoRaConfig.ModemPreset.VERY_LONG_SLOW -> "VeryLongSlow"
        Config.LoRaConfig.ModemPreset.MEDIUM_SLOW -> "MediumSlow"
        Config.LoRaConfig.ModemPreset.MEDIUM_FAST -> "MediumFast"
        Config.LoRaConfig.ModemPreset.SHORT_SLOW -> "ShortSlow"
        Config.LoRaConfig.ModemPreset.SHORT_FAST -> "ShortFast"
        Config.LoRaConfig.ModemPreset.LONG_MODERATE -> "LongModerate"
        Config.LoRaConfig.ModemPreset.SHORT_TURBO -> "ShortTurbo"
        Config.LoRaConfig.ModemPreset.LONG_TURBO -> "LongTurbo"
        Config.LoRaConfig.ModemPreset.LITE_FAST -> "LiteFast"
        Config.LoRaConfig.ModemPreset.LITE_SLOW -> "LiteSlow"
        Config.LoRaConfig.ModemPreset.NARROW_FAST -> "NarrowFast"
        Config.LoRaConfig.ModemPreset.NARROW_SLOW -> "NarrowSlow"
        null -> "LongFast"
    }

    /**
     * Builds a single `ToRadio` `MeshPacket` targeting `myNodeNum` with `TELEMETRY_APP` (`67`)
     * empty `LocalStats` submessage (`0x32, 0x00`) and `want_response = true` so the connected
     * radio immediately responds with its hardware `LocalStats` (including `noise_floor`).
     */
    fun buildLocalStatsRequestPacket(myNodeNum: Long): ByteArray {
        val packet = MeshPacket(
            to = myNodeNum.toInt(),
            decoded = Data(
                portnum = PortNum.TELEMETRY_APP,
                payload = byteArrayOf(0x32, 0x00).toByteString(),
                want_response = true
            )
        )
        return ToRadio.ADAPTER.encode(ToRadio(packet = packet))
    }

    fun buildTelemetryRequestPacket(
        targetNodeNum: Long,
        packetId: Int = kotlin.random.Random.nextInt(1, Int.MAX_VALUE),
        type: TelemetryPollType = TelemetryPollType.DEVICE,
        hopLimit: Int = 3
    ): ByteArray {
        val payloadBytes = when (type) {
            TelemetryPollType.DEVICE -> Telemetry.ADAPTER.encode(Telemetry(device_metrics = ProtoDeviceMetrics()))
            TelemetryPollType.ENVIRONMENT -> Telemetry.ADAPTER.encode(Telemetry(environment_metrics = ProtoEnvironmentMetrics()))
            TelemetryPollType.POWER -> Telemetry.ADAPTER.encode(Telemetry(power_metrics = PowerMetrics()))
            TelemetryPollType.LOCAL_STATS -> byteArrayOf(0x32, 0x00)
        }
        val safePacketId = if (packetId > 0) packetId else (packetId and 0x7FFFFFFF).coerceAtLeast(1)
        val packet = MeshPacket(
            to = targetNodeNum.toInt(),
            channel = 0,
            id = safePacketId,
            hop_limit = hopLimit.coerceIn(0, 7),
            want_ack = true,
            decoded = Data(
                portnum = PortNum.TELEMETRY_APP,
                payload = payloadBytes.toByteString(),
                want_response = true
            )
        )
        return ToRadio.ADAPTER.encode(ToRadio(packet = packet))
    }

    fun buildRangeTestPacket(
        sequenceNumber: Int,
        packetId: Int = kotlin.random.Random.nextInt(1, Int.MAX_VALUE),
        hopLimit: Int = 1
    ): ByteArray {
        val safeSeq = sequenceNumber.coerceAtLeast(1)
        val safeHopLimit = hopLimit.coerceIn(0, 1) // Hard safety cap: never exceed 1 hop
        val safePacketId = if (packetId > 0) packetId else (packetId and 0x7FFFFFFF).coerceAtLeast(1)
        val packet = MeshPacket(
            to = MeshMessageEntity.BROADCAST_NODE_NUM.toInt(),
            channel = 0,
            id = safePacketId,
            hop_limit = safeHopLimit,
            want_ack = false,
            decoded = Data(
                portnum = PortNum.RANGE_TEST_APP,
                payload = "seq $safeSeq".encodeUtf8()
            )
        )
        return ToRadio.ADAPTER.encode(ToRadio(packet = packet))
    }

    fun withAdminSessionPasskey(
        adminMessage: AdminMessage,
        sessionPasskey: ByteArray?
    ): AdminMessage {
        val key = sessionPasskey?.takeIf { it.isNotEmpty() } ?: return adminMessage
        return adminMessage.copy(session_passkey = key.toByteString())
    }

    fun buildAdminMessagePacket(
        targetNodeNum: Long,
        adminMessage: AdminMessage,
        packetId: Int = kotlin.random.Random.nextInt(1, Int.MAX_VALUE),
        channelIndex: Int = 0,
        publicKeyBytes: ByteArray? = null,
        wantResponse: Boolean = false,
        sessionPasskey: ByteArray? = null,
        hopLimit: Int = 7,
        pkiEncrypted: Boolean = publicKeyBytes?.isNotEmpty() == true
    ): ByteArray {
        val safePacketId = if (packetId > 0) packetId else (packetId and 0x7FFFFFFF).coerceAtLeast(1)
        val payload = withAdminSessionPasskey(adminMessage, sessionPasskey)
        // PhoneAPI sends a decoded packet. The local radio performs PKI encryption using the
        // destination key already in its NodeDB. MeshPacket.public_key is the *sender* key and
        // must stay empty on client-originated packets.
        val packet = MeshPacket(
            to = targetNodeNum.toInt(),
            channel = if (pkiEncrypted) 0 else channelIndex.coerceIn(0, 7),
            id = safePacketId,
            hop_limit = hopLimit.coerceIn(1, 7),
            want_ack = true,
            pki_encrypted = pkiEncrypted,
            public_key = okio.ByteString.EMPTY,
            decoded = Data(
                portnum = PortNum.ADMIN_APP,
                payload = AdminMessage.ADAPTER.encode(payload).toByteString(),
                want_response = wantResponse
            )
        )
        return ToRadio.ADAPTER.encode(ToRadio(packet = packet))
    }

    fun buildAdminGetConfigPacket(
        targetNodeNum: Long,
        configType: AdminMessage.ConfigType,
        packetId: Int = kotlin.random.Random.nextInt(1, Int.MAX_VALUE),
        channelIndex: Int = 0,
        publicKeyBytes: ByteArray? = null,
        sessionPasskey: ByteArray? = null,
        pkiEncrypted: Boolean = publicKeyBytes?.isNotEmpty() == true
    ): ByteArray = buildAdminMessagePacket(
        targetNodeNum = targetNodeNum,
        adminMessage = AdminMessage(get_config_request = configType),
        packetId = packetId,
        channelIndex = channelIndex,
        publicKeyBytes = publicKeyBytes,
        wantResponse = true,
        sessionPasskey = sessionPasskey,
        pkiEncrypted = pkiEncrypted
    )

    fun buildAdminGetModuleConfigPacket(
        targetNodeNum: Long,
        moduleType: AdminMessage.ModuleConfigType,
        packetId: Int = kotlin.random.Random.nextInt(1, Int.MAX_VALUE),
        channelIndex: Int = 0,
        publicKeyBytes: ByteArray? = null,
        sessionPasskey: ByteArray? = null,
        pkiEncrypted: Boolean = publicKeyBytes?.isNotEmpty() == true
    ): ByteArray = buildAdminMessagePacket(
        targetNodeNum = targetNodeNum,
        adminMessage = AdminMessage(get_module_config_request = moduleType),
        packetId = packetId,
        channelIndex = channelIndex,
        publicKeyBytes = publicKeyBytes,
        wantResponse = true,
        sessionPasskey = sessionPasskey,
        pkiEncrypted = pkiEncrypted
    )

    fun buildAdminGetMetadataPacket(
        targetNodeNum: Long,
        packetId: Int = kotlin.random.Random.nextInt(1, Int.MAX_VALUE),
        channelIndex: Int = 0,
        publicKeyBytes: ByteArray? = null,
        sessionPasskey: ByteArray? = null,
        pkiEncrypted: Boolean = publicKeyBytes?.isNotEmpty() == true
    ): ByteArray = buildAdminMessagePacket(
        targetNodeNum = targetNodeNum,
        adminMessage = AdminMessage(get_device_metadata_request = true),
        packetId = packetId,
        channelIndex = channelIndex,
        publicKeyBytes = publicKeyBytes,
        wantResponse = true,
        sessionPasskey = sessionPasskey,
        pkiEncrypted = pkiEncrypted
    )

    fun buildAdminGetOwnerPacket(
        targetNodeNum: Long,
        packetId: Int = kotlin.random.Random.nextInt(1, Int.MAX_VALUE),
        channelIndex: Int = 0,
        publicKeyBytes: ByteArray? = null,
        sessionPasskey: ByteArray? = null,
        pkiEncrypted: Boolean = publicKeyBytes?.isNotEmpty() == true
    ): ByteArray = buildAdminMessagePacket(
        targetNodeNum = targetNodeNum,
        adminMessage = AdminMessage(get_owner_request = true),
        packetId = packetId,
        channelIndex = channelIndex,
        publicKeyBytes = publicKeyBytes,
        wantResponse = true,
        sessionPasskey = sessionPasskey,
        pkiEncrypted = pkiEncrypted
    )

    fun buildAdminGetChannelPacket(
        targetNodeNum: Long,
        channelIndexOneBased: Int,
        packetId: Int = kotlin.random.Random.nextInt(1, Int.MAX_VALUE),
        adminChannelIndex: Int = 0,
        publicKeyBytes: ByteArray? = null,
        sessionPasskey: ByteArray? = null,
        pkiEncrypted: Boolean = publicKeyBytes?.isNotEmpty() == true
    ): ByteArray = buildAdminMessagePacket(
        targetNodeNum = targetNodeNum,
        adminMessage = AdminMessage(get_channel_request = channelIndexOneBased.coerceIn(1, 8)),
        packetId = packetId,
        channelIndex = adminChannelIndex,
        publicKeyBytes = publicKeyBytes,
        wantResponse = true,
        sessionPasskey = sessionPasskey,
        pkiEncrypted = pkiEncrypted
    )

    fun buildAdminBeginEditPacket(
        targetNodeNum: Long,
        packetId: Int = kotlin.random.Random.nextInt(1, Int.MAX_VALUE),
        channelIndex: Int = 0,
        publicKeyBytes: ByteArray? = null,
        sessionPasskey: ByteArray? = null,
        pkiEncrypted: Boolean = publicKeyBytes?.isNotEmpty() == true
    ): ByteArray = buildAdminMessagePacket(
        targetNodeNum = targetNodeNum,
        adminMessage = AdminMessage(begin_edit_settings = true),
        packetId = packetId,
        channelIndex = channelIndex,
        publicKeyBytes = publicKeyBytes,
        sessionPasskey = sessionPasskey,
        pkiEncrypted = pkiEncrypted
    )

    fun buildAdminSetConfigPacket(
        targetNodeNum: Long,
        config: Config,
        packetId: Int = kotlin.random.Random.nextInt(1, Int.MAX_VALUE),
        channelIndex: Int = 0,
        publicKeyBytes: ByteArray? = null,
        sessionPasskey: ByteArray? = null,
        pkiEncrypted: Boolean = publicKeyBytes?.isNotEmpty() == true
    ): ByteArray = buildAdminMessagePacket(
        targetNodeNum = targetNodeNum,
        adminMessage = AdminMessage(set_config = config),
        packetId = packetId,
        channelIndex = channelIndex,
        publicKeyBytes = publicKeyBytes,
        sessionPasskey = sessionPasskey,
        pkiEncrypted = pkiEncrypted
    )

    fun buildAdminSetModuleConfigPacket(
        targetNodeNum: Long,
        moduleConfig: ModuleConfig,
        packetId: Int = kotlin.random.Random.nextInt(1, Int.MAX_VALUE),
        channelIndex: Int = 0,
        publicKeyBytes: ByteArray? = null,
        sessionPasskey: ByteArray? = null,
        pkiEncrypted: Boolean = publicKeyBytes?.isNotEmpty() == true
    ): ByteArray = buildAdminMessagePacket(
        targetNodeNum = targetNodeNum,
        adminMessage = AdminMessage(set_module_config = moduleConfig),
        packetId = packetId,
        channelIndex = channelIndex,
        publicKeyBytes = publicKeyBytes,
        sessionPasskey = sessionPasskey,
        pkiEncrypted = pkiEncrypted
    )

    fun buildAdminSetChannelPacket(
        targetNodeNum: Long,
        channel: Channel,
        packetId: Int = kotlin.random.Random.nextInt(1, Int.MAX_VALUE),
        adminChannelIndex: Int = 0,
        publicKeyBytes: ByteArray? = null,
        sessionPasskey: ByteArray? = null,
        pkiEncrypted: Boolean = publicKeyBytes?.isNotEmpty() == true
    ): ByteArray = buildAdminMessagePacket(
        targetNodeNum = targetNodeNum,
        adminMessage = AdminMessage(set_channel = channel),
        packetId = packetId,
        channelIndex = adminChannelIndex,
        publicKeyBytes = publicKeyBytes,
        sessionPasskey = sessionPasskey,
        pkiEncrypted = pkiEncrypted
    )

    fun buildAdminCommitEditPacket(
        targetNodeNum: Long,
        packetId: Int = kotlin.random.Random.nextInt(1, Int.MAX_VALUE),
        channelIndex: Int = 0,
        publicKeyBytes: ByteArray? = null,
        sessionPasskey: ByteArray? = null,
        pkiEncrypted: Boolean = publicKeyBytes?.isNotEmpty() == true
    ): ByteArray = buildAdminMessagePacket(
        targetNodeNum = targetNodeNum,
        adminMessage = AdminMessage(commit_edit_settings = true),
        packetId = packetId,
        channelIndex = channelIndex,
        publicKeyBytes = publicKeyBytes,
        sessionPasskey = sessionPasskey,
        pkiEncrypted = pkiEncrypted
    )

    fun buildAdminSetOwnerPacket(
        targetNodeNum: Long,
        longName: String,
        shortName: String,
        packetId: Int = kotlin.random.Random.nextInt(1, Int.MAX_VALUE),
        channelIndex: Int = 0,
        publicKeyBytes: ByteArray? = null,
        sessionPasskey: ByteArray? = null,
        pkiEncrypted: Boolean = publicKeyBytes?.isNotEmpty() == true
    ): ByteArray = buildAdminMessagePacket(
        targetNodeNum = targetNodeNum,
        adminMessage = AdminMessage(
            set_owner = User(
                long_name = longName.trim().take(39),
                short_name = shortName.trim().take(4)
            )
        ),
        packetId = packetId,
        channelIndex = channelIndex,
        publicKeyBytes = publicKeyBytes,
        sessionPasskey = sessionPasskey,
        pkiEncrypted = pkiEncrypted
    )

    fun buildAdminShutdownPacket(
        targetNodeNum: Long,
        seconds: Int = 5,
        packetId: Int = kotlin.random.Random.nextInt(1, Int.MAX_VALUE),
        channelIndex: Int = 0,
        publicKeyBytes: ByteArray? = null,
        sessionPasskey: ByteArray? = null,
        pkiEncrypted: Boolean = publicKeyBytes?.isNotEmpty() == true
    ): ByteArray = buildAdminMessagePacket(
        targetNodeNum = targetNodeNum,
        adminMessage = AdminMessage(shutdown_seconds = seconds.coerceIn(1, 60)),
        packetId = packetId,
        channelIndex = channelIndex,
        publicKeyBytes = publicKeyBytes,
        sessionPasskey = sessionPasskey,
        pkiEncrypted = pkiEncrypted
    )

    fun buildAdminFactoryResetConfigPacket(
        targetNodeNum: Long,
        packetId: Int = kotlin.random.Random.nextInt(1, Int.MAX_VALUE),
        channelIndex: Int = 0,
        publicKeyBytes: ByteArray? = null,
        sessionPasskey: ByteArray? = null,
        pkiEncrypted: Boolean = publicKeyBytes?.isNotEmpty() == true
    ): ByteArray = buildAdminMessagePacket(
        targetNodeNum = targetNodeNum,
        adminMessage = AdminMessage(factory_reset_config = 1),
        packetId = packetId,
        channelIndex = channelIndex,
        publicKeyBytes = publicKeyBytes,
        sessionPasskey = sessionPasskey,
        pkiEncrypted = pkiEncrypted
    )

    fun buildAdminFactoryResetDevicePacket(
        targetNodeNum: Long,
        packetId: Int = kotlin.random.Random.nextInt(1, Int.MAX_VALUE),
        channelIndex: Int = 0,
        publicKeyBytes: ByteArray? = null,
        sessionPasskey: ByteArray? = null,
        pkiEncrypted: Boolean = publicKeyBytes?.isNotEmpty() == true
    ): ByteArray = buildAdminMessagePacket(
        targetNodeNum = targetNodeNum,
        adminMessage = AdminMessage(factory_reset_device = 1),
        packetId = packetId,
        channelIndex = channelIndex,
        publicKeyBytes = publicKeyBytes,
        sessionPasskey = sessionPasskey,
        pkiEncrypted = pkiEncrypted
    )

    fun buildAdminNodeDbResetPacket(
        targetNodeNum: Long,
        packetId: Int = kotlin.random.Random.nextInt(1, Int.MAX_VALUE),
        channelIndex: Int = 0,
        publicKeyBytes: ByteArray? = null,
        sessionPasskey: ByteArray? = null,
        pkiEncrypted: Boolean = publicKeyBytes?.isNotEmpty() == true
    ): ByteArray = buildAdminMessagePacket(
        targetNodeNum = targetNodeNum,
        adminMessage = AdminMessage(nodedb_reset = true),
        packetId = packetId,
        channelIndex = channelIndex,
        publicKeyBytes = publicKeyBytes,
        sessionPasskey = sessionPasskey,
        pkiEncrypted = pkiEncrypted
    )

    fun buildAdminSetFixedPositionPacket(
        targetNodeNum: Long,
        latitude: Double,
        longitude: Double,
        altitudeMeters: Int? = null,
        packetId: Int = kotlin.random.Random.nextInt(1, Int.MAX_VALUE),
        channelIndex: Int = 0,
        publicKeyBytes: ByteArray? = null,
        sessionPasskey: ByteArray? = null,
        pkiEncrypted: Boolean = publicKeyBytes?.isNotEmpty() == true
    ): ByteArray = buildAdminMessagePacket(
        targetNodeNum = targetNodeNum,
        adminMessage = AdminMessage(
            set_fixed_position = Position(
                latitude_i = (latitude * 1e7).toInt(),
                longitude_i = (longitude * 1e7).toInt(),
                altitude = altitudeMeters
            )
        ),
        packetId = packetId,
        channelIndex = channelIndex,
        publicKeyBytes = publicKeyBytes,
        sessionPasskey = sessionPasskey,
        pkiEncrypted = pkiEncrypted
    )

    fun buildAdminRemoveFixedPositionPacket(
        targetNodeNum: Long,
        packetId: Int = kotlin.random.Random.nextInt(1, Int.MAX_VALUE),
        channelIndex: Int = 0,
        publicKeyBytes: ByteArray? = null,
        sessionPasskey: ByteArray? = null,
        pkiEncrypted: Boolean = publicKeyBytes?.isNotEmpty() == true
    ): ByteArray = buildAdminMessagePacket(
        targetNodeNum = targetNodeNum,
        adminMessage = AdminMessage(remove_fixed_position = true),
        packetId = packetId,
        channelIndex = channelIndex,
        publicKeyBytes = publicKeyBytes,
        sessionPasskey = sessionPasskey,
        pkiEncrypted = pkiEncrypted
    )

    fun buildPhonePositionPacket(
        targetNodeNum: Int,
        latitude: Double,
        longitude: Double,
        altitudeMeters: Int? = null,
        packetId: Int = kotlin.random.Random.nextInt(1, Int.MAX_VALUE)
    ): ByteArray {
        val safePacketId = if (packetId > 0) packetId else 1
        val position = Position(
            latitude_i = (latitude * 1e7).toInt(),
            longitude_i = (longitude * 1e7).toInt(),
            altitude = altitudeMeters,
            time = (System.currentTimeMillis() / 1000L).toInt(),
            location_source = Position.LocSource.LOC_MANUAL
        )
        val packet = MeshPacket(
            to = targetNodeNum,
            channel = 0,
            id = safePacketId,
            hop_limit = 3,
            want_ack = true,
            decoded = Data(
                portnum = PortNum.POSITION_APP,
                payload = Position.ADAPTER.encode(position).toByteString()
            )
        )
        return ToRadio.ADAPTER.encode(ToRadio(packet = packet))
    }

    fun buildWaypointPacket(
        waypoint: org.meshtastic.proto.Waypoint,
        channelIndex: Int = 0,
        packetId: Int = kotlin.random.Random.nextInt(1, Int.MAX_VALUE)
    ): ByteArray {
        val safePacketId = if (packetId > 0) packetId else 1
        val packet = MeshPacket(
            to = MeshMessageEntity.BROADCAST_NODE_NUM.toInt(),
            channel = channelIndex.coerceIn(0, 7),
            id = safePacketId,
            hop_limit = 3,
            want_ack = true,
            decoded = Data(
                portnum = PortNum.WAYPOINT_APP,
                payload = org.meshtastic.proto.Waypoint.ADAPTER.encode(waypoint).toByteString()
            )
        )
        return ToRadio.ADAPTER.encode(ToRadio(packet = packet))
    }

    fun buildTapbackPacket(
        emoji: String,
        replyToPacketId: Int,
        recipientNodeNum: Long,
        channelIndex: Int,
        packetId: Int = kotlin.random.Random.nextInt(1, Int.MAX_VALUE)
    ): ByteArray {
        val safePacketId = if (packetId > 0) packetId else 1
        val packet = MeshPacket(
            to = recipientNodeNum.toInt(),
            channel = channelIndex.coerceIn(0, 7),
            id = safePacketId,
            hop_limit = 3,
            want_ack = true,
            decoded = Data(
                portnum = PortNum.TEXT_MESSAGE_APP,
                payload = emoji.encodeUtf8(),
                reply_id = replyToPacketId,
                emoji = 1
            )
        )
        return ToRadio.ADAPTER.encode(ToRadio(packet = packet))
    }

    fun buildAdminRebootPacket(
        targetNodeNum: Long,
        seconds: Int = 5,
        packetId: Int = kotlin.random.Random.nextInt(1, Int.MAX_VALUE),
        channelIndex: Int = 0,
        publicKeyBytes: ByteArray? = null,
        sessionPasskey: ByteArray? = null,
        pkiEncrypted: Boolean = publicKeyBytes?.isNotEmpty() == true
    ): ByteArray = buildAdminMessagePacket(
        targetNodeNum = targetNodeNum,
        adminMessage = AdminMessage(reboot_seconds = seconds.coerceIn(1, 60)),
        packetId = packetId,
        channelIndex = channelIndex,
        publicKeyBytes = publicKeyBytes,
        sessionPasskey = sessionPasskey,
        pkiEncrypted = pkiEncrypted
    )

    fun buildPositionRequestPacket(
        targetNodeNum: Int,
        packetId: Int = kotlin.random.Random.nextInt(1, Int.MAX_VALUE),
        hopLimit: Int = 7
    ): ByteArray {
        val safePacketId = if (packetId > 0) packetId else (packetId and 0x7FFFFFFF).coerceAtLeast(1)
        val packet = MeshPacket(
            to = targetNodeNum,
            channel = 0,
            id = safePacketId,
            hop_limit = hopLimit.coerceIn(1, 7),
            want_ack = true,
            decoded = Data(
                portnum = PortNum.POSITION_APP,
                payload = okio.ByteString.EMPTY,
                want_response = true
            )
        )
        return ToRadio.ADAPTER.encode(ToRadio(packet = packet))
    }

    fun parseFromRadio(
        bytes: ByteArray,
        myNodeNum: Long? = null,
        nowEpochSeconds: Long = System.currentTimeMillis() / 1000L
    ): ParsedFromRadioEvent {
        return parseFromRadioWithDiagnostics(
            bytes = bytes,
            myNodeNum = myNodeNum,
            nowMs = nowEpochSeconds * 1000L,
            sequenceId = 0L,
            nodeNameResolver = null
        ).event
    }

    fun parseFromRadioWithDiagnostics(
        bytes: ByteArray,
        myNodeNum: Long? = null,
        nowMs: Long = System.currentTimeMillis(),
        sequenceId: Long = 0L,
        nodeNameResolver: ((Long) -> String?)? = null
    ): FromRadioDiagnosticResult {
        if (bytes.isEmpty()) return FromRadioDiagnosticResult(ParsedFromRadioEvent.Ignored)
        val nowEpochSeconds = nowMs / 1000L
        val frameResult = runCatching { FromRadio.ADAPTER.decode(bytes) }
        val frame = frameResult.getOrNull()

        if (frame == null) {
            // Still inspect FromRadio field 6 raw LogRecord or malformed wire frame if present
            val rawLog = MeshtasticWireInspector.decodeLogRecord(
                bytes = bytes,
                timestampMs = nowMs,
                sequenceId = sequenceId,
                fromLogRadioChar = false
            )
            if (rawLog != null) {
                return FromRadioDiagnosticResult(
                    event = ParsedFromRadioEvent.LogRecordEvent(rawLog),
                    firmwareLog = rawLog
                )
            }
            val malformedPacket = LivePacketEvent(
                id = sequenceId,
                timestampMs = nowMs,
                fromNodeNum = 0,
                fromDisplayName = "Unknown",
                toNodeNum = 0,
                portNum = -1,
                portName = "MALFORMED",
                rxSnr = null,
                rxRssi = null,
                hopStart = null,
                hopLimit = null,
                decodedSummary = "Malformed FromRadio frame (${bytes.size} B)",
                isRoutingError = false,
                routingErrorName = null,
                rawHex = MeshtasticWireInspector.toHexString(bytes),
                rawBase64 = MeshtasticWireInspector.toBase64String(bytes),
                wireFieldBreakdown = MeshtasticWireInspector.decodeWireTree(bytes, "FromRadio")
            )
            return FromRadioDiagnosticResult(
                event = ParsedFromRadioEvent.Ignored,
                packetEvent = malformedPacket
            )
        }

        frame.log_record?.let {
            val logLine = MeshtasticWireInspector.decodeLogRecord(
                bytes = bytes,
                timestampMs = nowMs,
                sequenceId = sequenceId,
                fromLogRadioChar = false
            )
            if (logLine != null) {
                return FromRadioDiagnosticResult(
                    event = ParsedFromRadioEvent.LogRecordEvent(logLine),
                    firmwareLog = logLine
                )
            }
        }
        // Fallback: if FromRadio field 6 was present as unknown/wire bytes
        if (MeshtasticWireInspector.extractLengthDelimitedField(bytes, 6) != null) {
            val logLine = MeshtasticWireInspector.decodeLogRecord(
                bytes = bytes,
                timestampMs = nowMs,
                sequenceId = sequenceId,
                fromLogRadioChar = false
            )
            if (logLine != null) {
                return FromRadioDiagnosticResult(
                    event = ParsedFromRadioEvent.LogRecordEvent(logLine),
                    firmwareLog = logLine
                )
            }
        }

        frame.my_info?.let { myInfo ->
            val num = unsignedNodeNum(myInfo.my_node_num)
            if (num > 0L) {
                return FromRadioDiagnosticResult(
                    event = ParsedFromRadioEvent.MyNodeInfoEvent(
                        myNodeNum = num,
                        nodeId = formatNodeId(num)
                    )
                )
            }
        }

        val configCompleteId = frame.config_complete_id
        if (configCompleteId != null && configCompleteId != 0) {
            return FromRadioDiagnosticResult(
                event = ParsedFromRadioEvent.ConfigCompleteEvent(configCompleteId)
            )
        }

        frame.config?.let { cfg ->
            val lora = cfg.lora
            if (lora != null) {
                val presetName = if (lora.use_preset) {
                    formatModemPresetName(lora.modem_preset)
                } else {
                    "Custom"
                }
                val hops = lora.hop_limit.takeIf { it in 1..7 } ?: 3
                return FromRadioDiagnosticResult(
                    event = ParsedFromRadioEvent.LoraConfigEvent(
                        modemPresetLabel = presetName,
                        defaultHopLimit = hops
                    ),
                    fromRadioConfig = cfg
                )
            }
            return FromRadioDiagnosticResult(
                event = ParsedFromRadioEvent.Ignored,
                fromRadioConfig = cfg
            )
        }

        frame.moduleConfig?.let { mCfg ->
            return FromRadioDiagnosticResult(
                event = ParsedFromRadioEvent.Ignored,
                fromRadioModuleConfig = mCfg
            )
        }

        frame.metadata?.let { meta ->
            return FromRadioDiagnosticResult(
                event = ParsedFromRadioEvent.Ignored,
                fromRadioMetadata = DeviceMetadataSummary(
                    firmwareVersion = meta.firmware_version.takeIf { it.isNotBlank() },
                    hwModel = meta.hw_model.name.takeIf { it != "UNSET" },
                    role = meta.role.name,
                    hasPkc = meta.hasPKC
                )
            )
        }

        frame.channel?.let { ch ->
            val idx = ch.index.coerceIn(0, 7)
            val rawName = ch.settings?.name?.trim().orEmpty()
            val roleName = ch.role.name.ifBlank {
                if (idx == 0) Channel.Role.PRIMARY.name else Channel.Role.SECONDARY.name
            }
            val resolvedName = when {
                rawName.isNotEmpty() -> rawName
                idx == 0 -> "LongFast"
                else -> "Ch $idx"
            }
            return FromRadioDiagnosticResult(
                event = ParsedFromRadioEvent.ChannelConfigEvent(
                    channel = MeshChannelConfig(
                        index = idx,
                        name = resolvedName,
                        role = roleName
                    ),
                    rawNameBlank = rawName.isEmpty()
                ),
                fromRadioChannel = CapturedRadioChannel(
                    index = idx,
                    name = rawName.ifEmpty { resolvedName },
                    role = roleName,
                    pskBytes = ch.settings?.psk?.toByteArray() ?: ByteArray(0),
                    uplinkEnabled = ch.settings?.uplink_enabled == true,
                    downlinkEnabled = ch.settings?.downlink_enabled == true
                )
            )
        }

        frame.node_info?.let { nodeInfo ->
            val update = parseNodeInfo(nodeInfo, myNodeNum, nowEpochSeconds)
                ?: return FromRadioDiagnosticResult(ParsedFromRadioEvent.Ignored)
            val selfShort = if (update.isSelf == true) {
                update.shortName?.takeIf { it.isNotBlank() }
            } else {
                null
            }
            val displayName = update.shortName
                ?: update.longName
                ?: nodeNameResolver?.invoke(update.nodeNum ?: 0L)
                ?: update.nodeId
            val summary = buildString {
                append("NodeInfo: ")
                append(update.longName ?: update.shortName ?: update.nodeId)
                update.shortName?.let { append(" ($it)") }
                update.hwModel?.let { append(" • $it") }
            }
            val packetEvent = LivePacketEvent(
                id = sequenceId,
                timestampMs = nowMs,
                fromNodeNum = nodeInfo.num,
                fromDisplayName = displayName,
                toNodeNum = 0,
                portNum = PortNum.NODEINFO_APP.value,
                portName = PortNum.NODEINFO_APP.name,
                rxSnr = nodeInfo.snr.takeIf { it.isFinite() && it != 0f },
                rxRssi = null,
                hopStart = nodeInfo.hops_away,
                hopLimit = if (nodeInfo.hops_away != null) 0 else null,
                decodedSummary = summary,
                isRoutingError = false,
                routingErrorName = null,
                rawHex = MeshtasticWireInspector.toHexString(bytes),
                rawBase64 = MeshtasticWireInspector.toBase64String(bytes),
                wireFieldBreakdown = MeshtasticWireInspector.decodeWireTree(bytes, "FromRadio")
            )
            return FromRadioDiagnosticResult(
                event = ParsedFromRadioEvent.TelemetryBatchEvent(
                    updates = listOf(update),
                    isNodeInfoRecord = true,
                    selfShortName = selfShort
                ),
                packetEvent = packetEvent
            )
        }

        frame.packet?.let { packet ->
            val decodedTraceroute = decodeTracerouteFromPacket(packet, myNodeNum, nowMs)
            val incomingTextMessage = decodeIncomingTextMessage(packet, nowMs)
            val routingReceipt = decodeRoutingReceipt(packet)
            val probeReply = decodeProbeReply(packet, routingReceipt, nowMs)
            val rangeTestRx = decodeRangeTestRx(packet, nowMs)
            val adminResponse = decodeAdminResponse(packet)
            val waypoint = decodeWaypoint(packet)
            val updates = parseMeshPacket(packet, myNodeNum, nowEpochSeconds)
            val packetEvent = buildMeshPacketDiagnosticEvent(
                rawFromRadioBytes = bytes,
                packet = packet,
                sequenceId = sequenceId,
                nowMs = nowMs,
                nodeNameResolver = nodeNameResolver,
                decodedTraceroute = decodedTraceroute
            )
            val event = if (updates.isNotEmpty()) {
                val selfShort = updates.firstOrNull { it.isSelf == true }
                    ?.shortName
                    ?.takeIf { it.isNotBlank() }
                ParsedFromRadioEvent.TelemetryBatchEvent(
                    updates = updates,
                    isNodeInfoRecord = false,
                    selfShortName = selfShort
                )
            } else {
                ParsedFromRadioEvent.Ignored
            }
            val isOtaReception = !packet.via_mqtt && packet.rx_rssi < 0 && packet.rx_snr.isFinite()
            return FromRadioDiagnosticResult(
                event = event,
                packetEvent = packetEvent,
                otaRxSnr = if (isOtaReception) packet.rx_snr else null,
                otaRxRssi = if (isOtaReception) packet.rx_rssi else null,
                decodedTraceroute = decodedTraceroute,
                incomingTextMessage = incomingTextMessage,
                routingReceipt = routingReceipt,
                probeReply = probeReply,
                rangeTestRx = rangeTestRx,
                adminResponse = adminResponse,
                waypoint = waypoint,
                meshPacket = packet
            )
        }

        return FromRadioDiagnosticResult(ParsedFromRadioEvent.Ignored)
    }

    internal fun decodePowerMetrics(pm: PowerMetrics?, timestampMs: Long = System.currentTimeMillis()): PowerMetricsSnapshot? {
        if (pm == null) return null
        val snap = PowerMetricsSnapshot(
            ch1Voltage = pm.ch1_voltage?.takeIf { it.isFinite() && it != 0f },
            ch1CurrentMa = pm.ch1_current?.takeIf { it.isFinite() && it != 0f },
            ch2Voltage = pm.ch2_voltage?.takeIf { it.isFinite() && it != 0f },
            ch2CurrentMa = pm.ch2_current?.takeIf { it.isFinite() && it != 0f },
            ch3Voltage = pm.ch3_voltage?.takeIf { it.isFinite() && it != 0f },
            ch3CurrentMa = pm.ch3_current?.takeIf { it.isFinite() && it != 0f },
            ch4Voltage = pm.ch4_voltage?.takeIf { it.isFinite() && it != 0f },
            ch4CurrentMa = pm.ch4_current?.takeIf { it.isFinite() && it != 0f },
            ch5Voltage = pm.ch5_voltage?.takeIf { it.isFinite() && it != 0f },
            ch5CurrentMa = pm.ch5_current?.takeIf { it.isFinite() && it != 0f },
            ch6Voltage = pm.ch6_voltage?.takeIf { it.isFinite() && it != 0f },
            ch6CurrentMa = pm.ch6_current?.takeIf { it.isFinite() && it != 0f },
            ch7Voltage = pm.ch7_voltage?.takeIf { it.isFinite() && it != 0f },
            ch7CurrentMa = pm.ch7_current?.takeIf { it.isFinite() && it != 0f },
            ch8Voltage = pm.ch8_voltage?.takeIf { it.isFinite() && it != 0f },
            ch8CurrentMa = pm.ch8_current?.takeIf { it.isFinite() && it != 0f },
            timestampMs = timestampMs
        )
        return snap.takeIf { it.hasAnyChannel }
    }

    internal fun decodeRangeTestRx(
        packet: MeshPacket,
        nowMs: Long = System.currentTimeMillis()
    ): RangeTestRxEvent? {
        val decoded = packet.decoded ?: return null
        if (decoded.portnum != PortNum.RANGE_TEST_APP) return null
        val senderNum = unsignedNodeNum(packet.from)
        if (senderNum == 0L) return null
        val raw = decoded.payload.toByteArray()
            .toString(Charsets.UTF_8)
            .trimEnd('\u0000')
            .trim()
        val match = Regex("(?:seq\\s*)?(\\d+)", RegexOption.IGNORE_CASE).find(raw)
        val seq = match?.groupValues?.getOrNull(1)?.toIntOrNull() ?: return null
        val rxRssi = packet.rx_rssi.takeIf { it != 0 }
        val rxSnr = packet.rx_snr.takeIf { it.isFinite() && (packet.rx_snr != 0f || rxRssi != null) }
        val rxTimeMs = unsignedNodeNum(packet.rx_time).takeIf { it > 0L }?.times(1000L)
        return RangeTestRxEvent(
            senderNodeNum = senderNum,
            sequenceNumber = seq,
            rxSnr = rxSnr,
            rxRssi = rxRssi,
            timestampMs = rxTimeMs ?: nowMs
        )
    }

    internal fun decodeAdminResponse(packet: MeshPacket): AdminResponseEvent? {
        val decoded = packet.decoded ?: return null
        if (decoded.portnum != PortNum.ADMIN_APP) return null
        val payloadBytes = decoded.payload.toByteArray()
        val adminMsg = runCatching { AdminMessage.ADAPTER.decode(payloadBytes) }.getOrNull() ?: return null
        val meta = adminMsg.get_device_metadata_response?.let { m ->
            DeviceMetadataSummary(
                firmwareVersion = m.firmware_version.takeIf { it.isNotBlank() },
                hwModel = m.hw_model.name.takeIf { it != "UNSET" },
                role = m.role.name,
                hasPkc = m.hasPKC
            )
        }
        val ch = adminMsg.get_channel_response?.let { c ->
            val idx = c.index.coerceIn(0, 7)
            val rawName = c.settings?.name?.trim().orEmpty()
            CapturedRadioChannel(
                index = idx,
                name = rawName.ifEmpty { if (idx == 0) "LongFast" else "Ch $idx" },
                role = c.role.name.ifBlank { if (idx == 0) "PRIMARY" else "SECONDARY" },
                pskBytes = c.settings?.psk?.toByteArray() ?: ByteArray(0),
                uplinkEnabled = c.settings?.uplink_enabled == true,
                downlinkEnabled = c.settings?.downlink_enabled == true
            )
        }
        val sessionPasskey = adminMsg.session_passkey.toByteArray().takeIf { it.isNotEmpty() }
        val owner = adminMsg.get_owner_response
        if (adminMsg.get_config_response == null &&
            adminMsg.get_module_config_response == null &&
            meta == null &&
            ch == null &&
            owner == null &&
            sessionPasskey == null
        ) {
            return null
        }
        return AdminResponseEvent(
            packetId = unsignedNodeNum(packet.id),
            requestId = unsignedNodeNum(decoded.request_id),
            fromNodeNum = unsignedNodeNum(packet.from),
            config = adminMsg.get_config_response,
            moduleConfig = adminMsg.get_module_config_response,
            deviceMetadata = meta,
            channel = ch,
            sessionPasskey = sessionPasskey,
            ownerLongName = owner?.long_name?.takeIf { it.isNotBlank() },
            ownerShortName = owner?.short_name?.takeIf { it.isNotBlank() }
        )
    }

    internal fun decodeWaypoint(packet: MeshPacket): DecodedWaypoint? {
        val decoded = packet.decoded ?: return null
        if (decoded.portnum != PortNum.WAYPOINT_APP) return null
        val waypoint = runCatching {
            org.meshtastic.proto.Waypoint.ADAPTER.decode(decoded.payload)
        }.getOrNull() ?: return null
        val lat = waypoint.latitude_i?.let { it / 1e7 }
        val lon = waypoint.longitude_i?.let { it / 1e7 }
        return DecodedWaypoint(
            id = waypoint.id,
            latitude = lat,
            longitude = lon,
            expireEpochSec = waypoint.expire,
            lockedTo = waypoint.locked_to,
            name = waypoint.name,
            description = waypoint.description,
            icon = waypoint.icon,
            fromNodeNum = unsignedNodeNum(packet.from),
            packetId = unsignedNodeNum(packet.id)
        )
    }

    internal fun decodeIncomingTextMessage(
        packet: MeshPacket,
        nowMs: Long = System.currentTimeMillis()
    ): IncomingTextMessageEvent? {
        val decoded = packet.decoded ?: return null
        if (decoded.portnum != PortNum.TEXT_MESSAGE_APP) return null
        val senderNum = unsignedNodeNum(packet.from)
        if (senderNum == 0L) return null
        val rawText = decoded.payload.toByteArray()
            .toString(Charsets.UTF_8)
            .trimEnd('\u0000')
        if (rawText.isEmpty()) return null
        val rawRecipient = unsignedNodeNum(packet.to)
        val recipientNum = if (rawRecipient == 0L) MeshMessageEntity.BROADCAST_NODE_NUM else rawRecipient
        val rxRssi = packet.rx_rssi.takeIf { it != 0 }
        val rxSnr = packet.rx_snr.takeIf {
            it.isFinite() && (packet.rx_snr != 0f || rxRssi != null)
        }
        val hopsUsed = if (packet.hop_start > 0 && packet.hop_start >= packet.hop_limit) {
            (packet.hop_start - packet.hop_limit).coerceAtLeast(0)
        } else {
            0
        }
        val rxTimeMs = unsignedNodeNum(packet.rx_time).takeIf { it > 0L }?.times(1000L)
        val timestampMs = rxTimeMs ?: nowMs
        return IncomingTextMessageEvent(
            packetId = unsignedNodeNum(packet.id),
            senderNodeNum = senderNum,
            recipientNodeNum = recipientNum,
            channelIndex = packet.channel.coerceIn(0, 7),
            text = rawText,
            replyId = unsignedNodeNum(decoded.reply_id),
            isReaction = decoded.emoji != 0 || decoded.reply_id != 0,
            rxSnr = rxSnr,
            rxRssi = rxRssi,
            hopsUsed = hopsUsed,
            timestampMs = timestampMs
        )
    }

    internal fun decodeRoutingReceipt(packet: MeshPacket): RoutingReceiptEvent? {
        val decoded = packet.decoded ?: return null
        if (decoded.portnum != PortNum.ROUTING_APP) return null
        if (decoded.request_id == 0) return null
        val payloadBytes = decoded.payload.toByteArray()
        val routing = runCatching { Routing.ADAPTER.decode(payloadBytes) }.getOrNull()
        if (routing?.route_reply != null || routing?.route_request != null) {
            return null
        }
        val rawErrorCode = MeshtasticWireInspector.extractVarintField(payloadBytes, 3)?.toInt()
            ?: routing?.error_reason?.value
            ?: 0
        val rxRssi = packet.rx_rssi.takeIf { it != 0 }
        val rxSnr = packet.rx_snr.takeIf {
            it.isFinite() && (packet.rx_snr != 0f || rxRssi != null)
        }
        val hopsUsed = if (packet.hop_start > 0 && packet.hop_start >= packet.hop_limit) {
            (packet.hop_start - packet.hop_limit).coerceAtLeast(0)
        } else {
            null
        }
        return RoutingReceiptEvent(
            requestId = unsignedNodeNum(decoded.request_id),
            fromNodeNum = unsignedNodeNum(packet.from),
            errorReason = MeshtasticWireInspector.decodeRoutingErrorName(rawErrorCode),
            isNoneError = rawErrorCode == 0,
            rxSnr = rxSnr,
            rxRssi = rxRssi,
            hopsUsed = hopsUsed
        )
    }

    internal fun decodeProbeReply(
        packet: MeshPacket,
        routingReceipt: RoutingReceiptEvent?,
        nowMs: Long = System.currentTimeMillis()
    ): MeshProbeReplyEvent? {
        if (routingReceipt != null) {
            return MeshProbeReplyEvent(
                requestId = routingReceipt.requestId,
                fromNodeNum = routingReceipt.fromNodeNum,
                isAck = routingReceipt.isNoneError,
                isError = !routingReceipt.isNoneError,
                errorReason = if (routingReceipt.isNoneError) null else routingReceipt.errorReason,
                rxSnr = routingReceipt.rxSnr,
                rxRssi = routingReceipt.rxRssi,
                hopsUsed = routingReceipt.hopsUsed,
                timestampMs = nowMs
            )
        }
        val decoded = packet.decoded ?: return null
        if (decoded.request_id == 0) return null
        if (decoded.portnum != PortNum.TELEMETRY_APP &&
            decoded.portnum != PortNum.POSITION_APP &&
            decoded.portnum != PortNum.NODEINFO_APP &&
            decoded.portnum != PortNum.ADMIN_APP
        ) {
            return null
        }
        val rxRssi = packet.rx_rssi.takeIf { it != 0 }
        val rxSnr = packet.rx_snr.takeIf {
            it.isFinite() && (packet.rx_snr != 0f || rxRssi != null)
        }
        val hopsUsed = if (packet.hop_start > 0 && packet.hop_start >= packet.hop_limit) {
            (packet.hop_start - packet.hop_limit).coerceAtLeast(0)
        } else {
            null
        }
        return MeshProbeReplyEvent(
            requestId = unsignedNodeNum(decoded.request_id),
            fromNodeNum = unsignedNodeNum(packet.from),
            isAck = true,
            isError = false,
            errorReason = null,
            rxSnr = rxSnr,
            rxRssi = rxRssi,
            hopsUsed = hopsUsed,
            timestampMs = nowMs
        )
    }

    internal fun parseNodeInfo(
        nodeInfo: NodeInfo,
        myNodeNum: Long?,
        nowEpochSeconds: Long
    ): LiveTelemetryUpdate? {
        val nodeNum = unsignedNodeNum(nodeInfo.num)
        if (nodeNum == 0L) return null
        val user = nodeInfo.user
        val nodeId = user?.id?.trim()?.takeIf { it.isNotEmpty() } ?: formatNodeId(nodeNum)
        val isSelf = myNodeNum != null && myNodeNum == nodeNum

        val (lat, lon, alt) = extractPosition(nodeInfo.position)
        val lastHeardRaw = unsignedNodeNum(nodeInfo.last_heard)
        val lastHeard = when {
            lastHeardRaw > 0L -> lastHeardRaw
            isSelf -> nowEpochSeconds
            else -> null
        }

        val dm = nodeInfo.device_metrics
        val hops = when {
            isSelf -> 0
            nodeInfo.hops_away != null -> nodeInfo.hops_away
            else -> null
        }
        val snr = nodeInfo.snr.toDouble().takeIf { it.isFinite() && nodeInfo.snr != 0f }

        val publicKeyB64 = user?.public_key?.toByteArray()
            ?.takeIf { it.isNotEmpty() }
            ?.let { Base64.getEncoder().encodeToString(it) }

        val posMeta = extractPositionMetadata(nodeInfo.position, lastHeardRaw)
        return LiveTelemetryUpdate(
            nodeNum = nodeNum,
            nodeId = nodeId,
            longName = user?.long_name?.trim()?.takeIf { it.isNotEmpty() },
            shortName = user?.short_name?.trim()?.takeIf { it.isNotEmpty() },
            hwModel = user?.hw_model?.name?.takeIf { it != "UNSET" },
            role = user?.role?.name,
            latitude = lat,
            longitude = lon,
            altitude = alt,
            snr = snr,
            rssi = null,
            hopsAway = hops,
            viaMqtt = if (isSelf) false else nodeInfo.via_mqtt,
            lastHeard = lastHeard,
            batteryLevel = dm?.battery_level,
            voltage = dm?.voltage?.toDouble()?.takeIf { it.isFinite() && it > 0.0 },
            channelUtilization = dm?.channel_utilization?.toDouble()?.takeIf { it.isFinite() && it >= 0.0 }?.coerceIn(0.0, 100.0),
            airUtilTx = dm?.air_util_tx?.toDouble()?.takeIf { it.isFinite() && it >= 0.0 }?.coerceIn(0.0, 100.0),
            uptimeSeconds = dm?.uptime_seconds?.let { unsignedNodeNum(it) }?.takeIf { it > 0L },
            isSelf = if (isSelf) true else null,
            publicKeyBase64 = publicKeyB64,
            fixTimestampSec = posMeta.fixTimestampSec,
            precisionBits = posMeta.precisionBits,
            satsInView = posMeta.satsInView,
            pdop = posMeta.pdop,
            rawJson = buildBleSummaryJson(
                source = "ble_node_info",
                nodeId = nodeId,
                nodeNum = nodeNum,
                snr = snr,
                rssi = null,
                hopsAway = hops,
                viaMqtt = if (isSelf) false else nodeInfo.via_mqtt
            )
        )
    }

    internal fun parseMeshPacket(
        packet: MeshPacket,
        myNodeNum: Long?,
        nowEpochSeconds: Long
    ): List<LiveTelemetryUpdate> {
        val rawFromNum = unsignedNodeNum(packet.from)
        val fromNum = when {
            rawFromNum > 0L -> rawFromNum
            myNodeNum != null &&
                myNodeNum > 0L &&
                packet.rx_rssi == 0 &&
                packet.rx_snr == 0f &&
                !packet.via_mqtt -> myNodeNum
            else -> return emptyList()
        }
        val fromId = formatNodeId(fromNum)
        val isSelf = myNodeNum != null && myNodeNum == fromNum

        val rxTimeRaw = unsignedNodeNum(packet.rx_time)
        val lastHeard = if (rxTimeRaw > 0L) rxTimeRaw else nowEpochSeconds

        val rxRssi = packet.rx_rssi.takeIf { it != 0 }
        val rxSnr = packet.rx_snr.toDouble().takeIf {
            it.isFinite() && (packet.rx_snr != 0f || rxRssi != null)
        }
        val hopsAway = when {
            isSelf -> 0
            packet.hop_start > 0 && packet.hop_start >= packet.hop_limit -> packet.hop_start - packet.hop_limit
            else -> null
        }
        val viaMqtt = if (isSelf) false else packet.via_mqtt

        val decoded = packet.decoded ?: return if (rxSnr != null || rxRssi != null) {
            listOf(
                LiveTelemetryUpdate(
                    nodeNum = fromNum,
                    nodeId = fromId,
                    snr = rxSnr,
                    rssi = rxRssi,
                    hopsAway = hopsAway,
                    viaMqtt = viaMqtt,
                    lastHeard = lastHeard,
                    isSelf = if (isSelf) true else null,
                    rawJson = buildBleSummaryJson(
                        source = "ble_packet",
                        nodeId = fromId,
                        nodeNum = fromNum,
                        snr = rxSnr,
                        rssi = rxRssi,
                        hopsAway = hopsAway,
                        viaMqtt = viaMqtt
                    )
                )
            )
        } else {
            emptyList()
        }

        val payloadBytes = decoded.payload.toByteArray()
        val baseSummary = buildBleSummaryJson(
            source = "ble_${decoded.portnum.name.lowercase(Locale.US)}",
            nodeId = fromId,
            nodeNum = fromNum,
            snr = rxSnr,
            rssi = rxRssi,
            hopsAway = hopsAway,
            viaMqtt = viaMqtt
        )

        return when (decoded.portnum) {
            PortNum.POSITION_APP -> {
                val pos = runCatching { Position.ADAPTER.decode(payloadBytes) }.getOrNull()
                val (lat, lon, alt) = extractPosition(pos)
                if (lat == null && alt == null && rxSnr == null && rxRssi == null) return emptyList()
                val posMeta = extractPositionMetadata(pos, rxTimeRaw.takeIf { it > 0L } ?: lastHeard)
                listOf(
                    LiveTelemetryUpdate(
                        nodeNum = fromNum,
                        nodeId = fromId,
                        latitude = lat,
                        longitude = lon,
                        altitude = alt,
                        snr = rxSnr,
                        rssi = rxRssi,
                        hopsAway = hopsAway,
                        viaMqtt = viaMqtt,
                        lastHeard = lastHeard,
                        isSelf = if (isSelf) true else null,
                        fixTimestampSec = posMeta.fixTimestampSec,
                        precisionBits = posMeta.precisionBits,
                        satsInView = posMeta.satsInView,
                        pdop = posMeta.pdop,
                        rawJson = baseSummary
                    )
                )
            }

            PortNum.NODEINFO_APP -> {
                val user = runCatching { User.ADAPTER.decode(payloadBytes) }.getOrNull()
                val resolvedId = user?.id?.trim()?.takeIf { it.isNotEmpty() } ?: fromId
                val publicKeyB64 = user?.public_key?.toByteArray()
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { Base64.getEncoder().encodeToString(it) }
                listOf(
                    LiveTelemetryUpdate(
                        nodeNum = fromNum,
                        nodeId = resolvedId,
                        longName = user?.long_name?.trim()?.takeIf { it.isNotEmpty() },
                        shortName = user?.short_name?.trim()?.takeIf { it.isNotEmpty() },
                        hwModel = user?.hw_model?.name?.takeIf { it != "UNSET" },
                        role = user?.role?.name,
                        snr = rxSnr,
                        rssi = rxRssi,
                        hopsAway = hopsAway,
                        viaMqtt = viaMqtt,
                        lastHeard = lastHeard,
                        isSelf = if (isSelf) true else null,
                        publicKeyBase64 = publicKeyB64,
                        rawJson = baseSummary
                    )
                )
            }

            PortNum.TELEMETRY_APP -> {
                val telemetry = runCatching { Telemetry.ADAPTER.decode(payloadBytes) }.getOrNull()
                val dm: ProtoDeviceMetrics? = telemetry?.device_metrics
                val em: ProtoEnvironmentMetrics? = telemetry?.environment_metrics
                val pm = decodePowerMetrics(telemetry?.power_metrics, lastHeard * 1000L)
                val localStats = MeshtasticWireInspector.decodeLocalStatsFromTelemetry(payloadBytes)
                if (dm == null && em == null && pm == null && localStats == null && rxSnr == null && rxRssi == null) {
                    return emptyList()
                }
                val chUtil = (dm?.channel_utilization?.toDouble()?.takeIf { it.isFinite() && it >= 0.0 }
                    ?: localStats?.channelUtilization?.toDouble()?.takeIf { it.isFinite() && it >= 0.0 })
                    ?.coerceIn(0.0, 100.0)
                val airTx = (dm?.air_util_tx?.toDouble()?.takeIf { it.isFinite() && it >= 0.0 }
                    ?: localStats?.airUtilTx?.toDouble()?.takeIf { it.isFinite() && it >= 0.0 })
                    ?.coerceIn(0.0, 100.0)
                listOf(
                    LiveTelemetryUpdate(
                        nodeNum = fromNum,
                        nodeId = fromId,
                        snr = rxSnr,
                        rssi = rxRssi,
                        hopsAway = hopsAway,
                        viaMqtt = viaMqtt,
                        lastHeard = lastHeard,
                        batteryLevel = dm?.battery_level,
                        voltage = dm?.voltage?.toDouble()?.takeIf { it.isFinite() && it > 0.0 },
                        channelUtilization = chUtil,
                        airUtilTx = airTx,
                        uptimeSeconds = dm?.uptime_seconds?.let { unsignedNodeNum(it) }?.takeIf { it > 0L },
                        temperature = em?.temperature?.toDouble()?.takeIf { it.isFinite() },
                        relativeHumidity = em?.relative_humidity?.toDouble()?.takeIf { it.isFinite() },
                        barometricPressure = em?.barometric_pressure?.toDouble()?.takeIf { it.isFinite() && it > 0.0 },
                        envVoltage = em?.voltage?.toDouble()?.takeIf { it.isFinite() && it > 0.0 },
                        envCurrent = em?.current?.toDouble()?.takeIf { it.isFinite() },
                        iaq = em?.iaq?.takeIf { it > 0 },
                        lux = em?.lux?.toDouble()?.takeIf { it.isFinite() && it >= 0.0 },
                        windDirection = em?.wind_direction?.takeIf { it in 0..360 },
                        windSpeed = em?.wind_speed?.toDouble()?.takeIf { it.isFinite() && it >= 0.0 },
                        noiseFloorDbm = localStats?.noiseFloorDbm,
                        isSelf = if (isSelf) true else null,
                        powerMetrics = pm,
                        rawJson = baseSummary
                    )
                )
            }

            PortNum.NEIGHBORINFO_APP -> {
                val neighborInfo = runCatching { NeighborInfo.ADAPTER.decode(payloadBytes) }.getOrNull()
                val reporterNum = neighborInfo?.node_id?.let { unsignedNodeNum(it) }?.takeIf { it > 0L } ?: fromNum
                val reporterId = formatNodeId(reporterNum)
                val links = neighborInfo?.neighbors.orEmpty().mapNotNull { neighbor ->
                    val nNum = unsignedNodeNum(neighbor.node_id)
                    if (nNum == 0L) return@mapNotNull null
                    val nSnr = neighbor.snr.toDouble()
                    if (!nSnr.isFinite()) return@mapNotNull null
                    NeighborLinkTelemetry(
                        neighborNum = nNum,
                        neighborId = formatNodeId(nNum),
                        snrDb = nSnr,
                        lastRxTime = unsignedNodeNum(neighbor.last_rx_time).takeIf { it > 0L } ?: lastHeard
                    )
                }
                if (links.isEmpty() && rxSnr == null && rxRssi == null) return emptyList()
                listOf(
                    LiveTelemetryUpdate(
                        nodeNum = reporterNum,
                        nodeId = reporterId,
                        snr = if (reporterNum == fromNum) rxSnr else null,
                        rssi = if (reporterNum == fromNum) rxRssi else null,
                        hopsAway = if (reporterNum == fromNum) hopsAway else null,
                        viaMqtt = viaMqtt,
                        lastHeard = lastHeard,
                        isSelf = if (myNodeNum != null && myNodeNum == reporterNum) true else null,
                        neighborLinks = links.takeIf { it.isNotEmpty() },
                        rawJson = baseSummary
                    )
                )
            }

            PortNum.TRACEROUTE_APP, PortNum.ROUTING_APP -> {
                val routeDiscovery = decodeRouteDiscovery(decoded.portnum, payloadBytes)
                val hopUpdates = if (routeDiscovery != null) {
                    buildTracerouteHopUpdates(
                        packetFromNum = fromNum,
                        packetToNum = unsignedNodeNum(packet.to),
                        isReply = decoded.portnum == PortNum.ROUTING_APP || decoded.request_id != 0,
                        myNodeNum = myNodeNum,
                        routeDiscovery = routeDiscovery,
                        lastHeard = lastHeard,
                        viaMqtt = viaMqtt
                    )
                } else {
                    emptyList()
                }
                val senderSignalUpdate = if (rxSnr != null || rxRssi != null) {
                    LiveTelemetryUpdate(
                        nodeNum = fromNum,
                        nodeId = fromId,
                        snr = rxSnr,
                        rssi = rxRssi,
                        hopsAway = hopsAway,
                        viaMqtt = viaMqtt,
                        lastHeard = lastHeard,
                        isSelf = if (isSelf) true else null,
                        rawJson = baseSummary
                    )
                } else {
                    null
                }
                buildList {
                    senderSignalUpdate?.let(::add)
                    addAll(hopUpdates)
                }
            }

            else -> {
                if (rxSnr == null && rxRssi == null) return emptyList()
                listOf(
                    LiveTelemetryUpdate(
                        nodeNum = fromNum,
                        nodeId = fromId,
                        snr = rxSnr,
                        rssi = rxRssi,
                        hopsAway = hopsAway,
                        viaMqtt = viaMqtt,
                        lastHeard = lastHeard,
                        isSelf = if (isSelf) true else null,
                        rawJson = baseSummary
                    )
                )
            }
        }
    }

    internal fun decodeTracerouteFromPacket(
        packet: MeshPacket,
        myNodeNum: Long? = null,
        nowMs: Long = System.currentTimeMillis()
    ): DecodedTraceroute? {
        val decoded = packet.decoded ?: return null
        if (decoded.portnum != PortNum.TRACEROUTE_APP) return null

        val payloadBytes = decoded.payload.toByteArray()
        val rawRd = MeshtasticWireInspector.decodeRawRouteDiscovery(payloadBytes)
        val isReply = decoded.request_id != 0
        val resolvedTo = if (isReply && (packet.to == 0 || packet.to == -1) && myNodeNum != null) {
            myNodeNum.toInt()
        } else {
            packet.to
        }
        val requesterNodeNum = if (isReply) resolvedTo else packet.from
        val responderNodeNum = if (isReply) packet.from else resolvedTo

        fun hopsFromChain(chain: List<Int>, snrQuarterDb: List<Int>, isReturnLeg: Boolean): List<TracerouteHopLeg> {
            if (chain.size < 2) return emptyList()
            return (0 until chain.size - 1).map { i ->
                TracerouteHopLeg(
                    fromNodeNum = chain[i],
                    toNodeNum = chain[i + 1],
                    snrDb = decodeTracerouteSnrDb(snrQuarterDb.getOrNull(i)),
                    isReturnLeg = isReturnLeg,
                    hopIndex = i
                )
            }
        }

        val forwardChain = buildTracerouteNodeChain(
            startNodeNum = requesterNodeNum,
            route = rawRd.route,
            endNodeNum = responderNodeNum
        )
        val forwardHops = hopsFromChain(forwardChain, rawRd.snrTowards, isReturnLeg = false)

        val hasReturnPath = rawRd.routeBack.isNotEmpty() || rawRd.snrBack.isNotEmpty()
        val returnHops = if (hasReturnPath) {
            hopsFromChain(
                chain = buildTracerouteNodeChain(
                    startNodeNum = responderNodeNum,
                    route = rawRd.routeBack,
                    endNodeNum = requesterNodeNum
                ),
                snrQuarterDb = rawRd.snrBack,
                isReturnLeg = true
            )
        } else {
            emptyList()
        }

        val packetId = when {
            packet.id != 0 -> packet.id
            decoded.request_id != 0 -> decoded.request_id
            else -> 0
        }

        return DecodedTraceroute(
            packetId = packetId,
            timestampMs = nowMs,
            requesterNodeNum = requesterNodeNum,
            responderNodeNum = responderNodeNum,
            forwardHops = forwardHops,
            returnHops = returnHops,
            hasReturnPath = hasReturnPath
        )
    }

    internal fun formatTracerouteNodeLabel(
        nodeNum: Int,
        nodeNameResolver: ((Long) -> String?)? = null
    ): String {
        if (isUnknownTracerouteNodeNum(nodeNum)) return "unknown"
        val uNum = unsignedNodeNum(nodeNum)
        val hexId = formatNodeId(uNum)
        val resolved = nodeNameResolver?.invoke(uNum)?.trim()?.takeIf { it.isNotEmpty() }
        return resolved ?: hexId
    }

    internal fun formatTracerouteSummary(
        traceroute: DecodedTraceroute,
        nodeNameResolver: ((Long) -> String?)? = null
    ): String {
        val fwdCount = traceroute.forwardHops.size
        val retCount = traceroute.returnHops.size
        val countPart = if (traceroute.hasReturnPath) {
            "$fwdCount ${if (fwdCount == 1) "hop" else "hops"} fwd / $retCount ${if (retCount == 1) "hop" else "hops"} back"
        } else {
            "$fwdCount ${if (fwdCount == 1) "hop" else "hops"} fwd"
        }
        val forwardChainStr = if (traceroute.forwardHops.isEmpty()) {
            formatTracerouteNodeLabel(traceroute.requesterNodeNum, nodeNameResolver)
        } else {
            buildString {
                append(formatTracerouteNodeLabel(traceroute.forwardHops.first().fromNodeNum, nodeNameResolver))
                traceroute.forwardHops.forEach { leg ->
                    append(" -> ")
                    append(formatTracerouteNodeLabel(leg.toNodeNum, nodeNameResolver))
                    leg.snrDb?.let { snr ->
                        append(String.format(Locale.US, " (%+.1f dB)", snr))
                    }
                }
            }
        }
        return "Traceroute ($countPart): $forwardChainStr"
    }

    internal fun formatTracerouteHopBreakdown(
        traceroute: DecodedTraceroute,
        nodeNameResolver: ((Long) -> String?)? = null
    ): List<String> = buildList {
        add("  [Traceroute Summary] ${formatTracerouteSummary(traceroute, nodeNameResolver)}")
        add("  [Forward Path (${traceroute.forwardHops.size} hops)]")
        traceroute.forwardHops.forEach { leg ->
            val fromLabel = formatTracerouteNodeLabel(leg.fromNodeNum, nodeNameResolver)
            val toLabel = formatTracerouteNodeLabel(leg.toNodeNum, nodeNameResolver)
            val snrStr = leg.snrDb?.let { String.format(Locale.US, "%+.2f dB", it) } ?: "? dB"
            add("    Fwd #${leg.hopIndex + 1}: $fromLabel -> $toLabel ($snrStr)")
        }
        if (traceroute.hasReturnPath) {
            add("  [Return Path (${traceroute.returnHops.size} hops)]")
            traceroute.returnHops.forEach { leg ->
                val fromLabel = formatTracerouteNodeLabel(leg.fromNodeNum, nodeNameResolver)
                val toLabel = formatTracerouteNodeLabel(leg.toNodeNum, nodeNameResolver)
                val snrStr = leg.snrDb?.let { String.format(Locale.US, "%+.2f dB", it) } ?: "? dB"
                add("    Ret #${leg.hopIndex + 1}: $fromLabel -> $toLabel ($snrStr)")
            }
        }
    }

    private fun decodeRouteDiscovery(portNum: PortNum, payloadBytes: ByteArray): RawRouteDiscovery? {
        if (payloadBytes.isEmpty()) return null
        if (portNum == PortNum.TRACEROUTE_APP) {
            return MeshtasticWireInspector.decodeRawRouteDiscovery(payloadBytes)
        }
        val routing = runCatching { Routing.ADAPTER.decode(payloadBytes) }.getOrNull()
        val nested = routing?.route_reply ?: routing?.route_request
        if (nested != null) {
            return RawRouteDiscovery(
                route = nested.route,
                snrTowards = nested.snr_towards,
                routeBack = nested.route_back,
                snrBack = nested.snr_back
            )
        }
        return MeshtasticWireInspector.decodeRawRouteDiscovery(payloadBytes).takeIf {
            it.route.isNotEmpty() || it.snrTowards.isNotEmpty() ||
                it.routeBack.isNotEmpty() || it.snrBack.isNotEmpty()
        }
    }

    private fun buildTracerouteHopUpdates(
        packetFromNum: Long,
        packetToNum: Long,
        isReply: Boolean,
        myNodeNum: Long?,
        routeDiscovery: RawRouteDiscovery,
        lastHeard: Long,
        viaMqtt: Boolean
    ): List<LiveTelemetryUpdate> {
        val linksByObserver = LinkedHashMap<Long, MutableList<NeighborLinkTelemetry>>()

        fun recordHop(observerNum: Long, heardNum: Long, rawSnrQuarterDb: Int) {
            if (observerNum == 0L || heardNum == 0L || observerNum == heardNum) return
            if (rawSnrQuarterDb == UNKNOWN_TRACEROUTE_SNR ||
                rawSnrQuarterDb == Int.MIN_VALUE ||
                abs(rawSnrQuarterDb) > 240
            ) return
            val snrDb = rawSnrQuarterDb / 4.0
            linksByObserver.getOrPut(observerNum) { mutableListOf() }.add(
                NeighborLinkTelemetry(
                    neighborNum = heardNum,
                    neighborId = formatNodeId(heardNum),
                    snrDb = snrDb,
                    lastRxTime = lastHeard
                )
            )
        }

        val requesterNum = if (isReply) {
            packetToNum.takeIf { it != 0L && it != 0xFFFFFFFFL } ?: myNodeNum ?: 0L
        } else {
            packetFromNum.takeIf { it != 0L && it != 0xFFFFFFFFL } ?: myNodeNum ?: 0L
        }
        val responderNum = if (isReply) {
            packetFromNum
        } else {
            packetToNum.takeIf { it != 0L && it != 0xFFFFFFFFL } ?: 0L
        }

        // Forward path: requester -> route[0] -> ... -> responder
        val forwardChain = buildTracerouteNodeChain(
            startNodeNum = requesterNum.toInt(),
            route = routeDiscovery.route,
            endNodeNum = responderNum.toInt()
        ).map { unsignedNodeNum(it) }
        if (forwardChain.size >= 2) {
            val pairCount = minOf(forwardChain.size - 1, routeDiscovery.snrTowards.size)
            for (i in 0 until pairCount) {
                recordHop(
                    observerNum = forwardChain[i + 1],
                    heardNum = forwardChain[i],
                    rawSnrQuarterDb = routeDiscovery.snrTowards[i]
                )
            }
        }

        // Return path: responder -> route_back[0] -> ... -> requester
        val returnChain = buildTracerouteNodeChain(
            startNodeNum = responderNum.toInt(),
            route = routeDiscovery.routeBack,
            endNodeNum = requesterNum.toInt()
        ).map { unsignedNodeNum(it) }
        if (returnChain.size >= 2) {
            val pairCount = minOf(returnChain.size - 1, routeDiscovery.snrBack.size)
            for (i in 0 until pairCount) {
                recordHop(
                    observerNum = returnChain[i + 1],
                    heardNum = returnChain[i],
                    rawSnrQuarterDb = routeDiscovery.snrBack[i]
                )
            }
        }

        return linksByObserver.map { (observerNum, links) ->
            LiveTelemetryUpdate(
                nodeNum = observerNum,
                nodeId = formatNodeId(observerNum),
                viaMqtt = if (myNodeNum != null && observerNum == myNodeNum) false else viaMqtt,
                lastHeard = lastHeard,
                isSelf = if (myNodeNum != null && observerNum == myNodeNum) true else null,
                neighborLinks = links,
                rawJson = buildBleSummaryJson(
                    source = "ble_traceroute",
                    nodeId = formatNodeId(observerNum),
                    nodeNum = observerNum,
                    snr = null,
                    rssi = null,
                    hopsAway = null,
                    viaMqtt = viaMqtt
                )
            )
        }
    }

    private data class PositionMetadata(
        val fixTimestampSec: Long?,
        val precisionBits: Int?,
        val satsInView: Int?,
        val pdop: Int?
    )

    private fun extractPositionMetadata(pos: Position?, fallbackEpochSec: Long): PositionMetadata {
        if (pos == null) {
            return PositionMetadata(
                fixTimestampSec = fallbackEpochSec.takeIf { it > 0L },
                precisionBits = null,
                satsInView = null,
                pdop = null
            )
        }
        val timeSec = unsignedNodeNum(pos.time).takeIf { it > 0L }
        val tsSec = unsignedNodeNum(pos.timestamp).takeIf { it > 0L }
        val resolvedFixSec = timeSec ?: tsSec ?: fallbackEpochSec.takeIf { it > 0L }
        val precision = pos.precision_bits.takeIf { it > 0 }
        val sats = pos.sats_in_view.takeIf { it > 0 }
        val pdopVal = pos.PDOP.takeIf { it > 0 }
        return PositionMetadata(
            fixTimestampSec = resolvedFixSec,
            precisionBits = precision,
            satsInView = sats,
            pdop = pdopVal
        )
    }

    private fun extractPosition(pos: Position?): Triple<Double?, Double?, Int?> {
        if (pos == null) return Triple(null, null, null)
        val latI = pos.latitude_i
        val lonI = pos.longitude_i
        var lat: Double? = null
        var lon: Double? = null
        if (latI != null && lonI != null && (latI != 0 || lonI != 0)) {
            val candLat = latI.toDouble() * COORDINATE_SCALE
            val candLon = lonI.toDouble() * COORDINATE_SCALE
            if (candLat in -85.0..85.0 && candLon in -180.0..180.0 &&
                (abs(candLat) > 1e-6 || abs(candLon) > 1e-6)
            ) {
                lat = candLat
                lon = candLon
            }
        }
        val alt = pos.altitude?.takeIf { it != 0 || lat != null }
        return Triple(lat, lon, alt)
    }

    private fun buildMeshPacketDiagnosticEvent(
        rawFromRadioBytes: ByteArray,
        packet: MeshPacket,
        sequenceId: Long,
        nowMs: Long,
        nodeNameResolver: ((Long) -> String?)?,
        decodedTraceroute: DecodedTraceroute? = null
    ): LivePacketEvent {
        val fromNumUnsigned = unsignedNodeNum(packet.from)
        val toNumUnsigned = unsignedNodeNum(packet.to)
        val fromId = formatNodeId(fromNumUnsigned)
        val toId = formatNodeId(toNumUnsigned)
        val rxRssi = packet.rx_rssi.takeIf { it != 0 }
        val rxSnr = packet.rx_snr.takeIf {
            it.isFinite() && (packet.rx_snr != 0f || rxRssi != null)
        }
        val hopStart = packet.hop_start.takeIf { it > 0 }
        val hopLimit = packet.hop_limit.takeIf { packet.hop_start > 0 || it > 0 }

        var resolvedDisplayName = nodeNameResolver?.invoke(fromNumUnsigned) ?: fromId
        val decoded = packet.decoded
        val portNum = decoded?.portnum?.value ?: 0
        val encryptedSize = packet.encrypted?.size ?: 0
        val portName = when {
            decoded != null -> decoded.portnum.name.ifBlank { "PORT_$portNum" }
            encryptedSize > 0 -> "ENCRYPTED"
            else -> "RAW_PACKET"
        }

        var isRoutingError = false
        var routingErrorName: String? = null

        val decodedSummary = if (decoded == null) {
            if (encryptedSize > 0) {
                "Encrypted payload ($encryptedSize B • ch ${packet.channel})"
            } else {
                "Empty/raw MeshPacket to $toId"
            }
        } else {
            val payloadBytes = decoded.payload.toByteArray()
            when (decoded.portnum) {
                PortNum.POSITION_APP -> {
                    val pos = runCatching { Position.ADAPTER.decode(payloadBytes) }.getOrNull()
                    val (lat, lon, alt) = extractPosition(pos)
                    if (lat != null && lon != null) {
                        val altStr = alt?.let { " • ${it}m" } ?: ""
                        String.format(Locale.US, "Pos: %.4f, %.4f%s", lat, lon, altStr)
                    } else {
                        "Pos update (no GPS fix)"
                    }
                }

                PortNum.NODEINFO_APP -> {
                    val user = runCatching { User.ADAPTER.decode(payloadBytes) }.getOrNull()
                    val shortName = user?.short_name?.trim()?.takeIf { it.isNotEmpty() }
                    val longName = user?.long_name?.trim()?.takeIf { it.isNotEmpty() }
                    if (shortName != null) {
                        resolvedDisplayName = shortName
                    } else if (longName != null) {
                        resolvedDisplayName = longName
                    }
                    val hw = user?.hw_model?.name?.takeIf { it != "UNSET" }
                    buildString {
                        append("NodeInfo: ")
                        append(longName ?: shortName ?: fromId)
                        if (shortName != null && longName != null) append(" ($shortName)")
                        if (hw != null) append(" • $hw")
                    }
                }

                PortNum.TELEMETRY_APP -> {
                    val telemetry = runCatching { Telemetry.ADAPTER.decode(payloadBytes) }.getOrNull()
                    val dm = telemetry?.device_metrics
                    val em = telemetry?.environment_metrics
                    val pm = decodePowerMetrics(telemetry?.power_metrics, nowMs)
                    val localStats = MeshtasticWireInspector.decodeLocalStatsFromTelemetry(payloadBytes)
                    val chUtil = (dm?.channel_utilization?.takeIf { it.isFinite() && it >= 0f }
                        ?: localStats?.channelUtilization?.takeIf { it.isFinite() && it >= 0f })
                        ?.coerceIn(0f, 100f)
                    val airTx = (dm?.air_util_tx?.takeIf { it.isFinite() && it >= 0f }
                        ?: localStats?.airUtilTx?.takeIf { it.isFinite() && it >= 0f })
                        ?.coerceIn(0f, 100f)
                    val parts = buildList {
                        dm?.battery_level?.takeIf { it > 0 }?.let { add("${it}%") }
                        dm?.voltage?.takeIf { it.isFinite() && it > 0f }?.let {
                            add(String.format(Locale.US, "%.2fV", it))
                        }
                        localStats?.noiseFloorDbm?.let { nf ->
                            add("NF ${nf} dBm")
                        }
                        chUtil?.let {
                            add(String.format(Locale.US, "ChUtil %.1f%%", it))
                        }
                        airTx?.let {
                            add(String.format(Locale.US, "AirTX %.1f%%", it))
                        }
                        pm?.primaryRailVoltage?.let { v ->
                            val cStr = pm.primaryRailCurrentMa?.let { c ->
                                String.format(Locale.US, " / %.0fmA", c)
                            }.orEmpty()
                            add(String.format(Locale.US, "Ch1 %.2fV%s", v, cStr))
                        }
                        em?.temperature?.takeIf { it.isFinite() }?.let {
                            add(TemperatureUtils.formatFahrenheit(it))
                        }
                        em?.relative_humidity?.takeIf { it.isFinite() && it >= 0f }?.let {
                            add(String.format(Locale.US, "%.0f%% RH", it))
                        }
                        em?.barometric_pressure?.takeIf { it.isFinite() && it > 0f }?.let {
                            add(String.format(Locale.US, "%.0f hPa", it))
                        }
                        em?.lux?.takeIf { it.isFinite() && it >= 0f }?.let {
                            add(String.format(Locale.US, "%.0f lx", it))
                        }
                        em?.iaq?.takeIf { it > 0 }?.let {
                            add("IAQ $it")
                        }
                        if (localStats?.numOnlineNodes != null && localStats.numTotalNodes != null) {
                            add("${localStats.numOnlineNodes}/${localStats.numTotalNodes} online")
                        }
                    }
                    if (parts.isNotEmpty()) {
                        "Telem: ${parts.joinToString(" • ")}"
                    } else {
                        "Telemetry packet (${payloadBytes.size} B)"
                    }
                }

                PortNum.ROUTING_APP -> {
                    val routing = runCatching { Routing.ADAPTER.decode(payloadBytes) }.getOrNull()
                    val hasField3 = MeshtasticWireInspector.extractVarintField(payloadBytes, 3) != null
                    val rawErrorCode = MeshtasticWireInspector.extractVarintField(payloadBytes, 3)?.toInt()
                        ?: routing?.error_reason?.value
                    if (rawErrorCode != null && rawErrorCode != 0) {
                        isRoutingError = true
                        routingErrorName = MeshtasticWireInspector.decodeRoutingErrorName(rawErrorCode)
                        val targetSuffix = if (toNumUnsigned != 0L && toNumUnsigned != 0xFFFFFFFFL) " (to $toId)" else ""
                        "Routing Error: $routingErrorName$targetSuffix"
                    } else if (hasField3 || routing?.error_reason != null) {
                        routingErrorName = "NONE"
                        val targetSuffix = if (toNumUnsigned != 0L && toNumUnsigned != 0xFFFFFFFFL) " (to $toId)" else ""
                        "Routing ACK (NONE)$targetSuffix"
                    } else if (routing?.route_reply != null) {
                        "Route Reply (${routing.route_reply!!.route.size} hops)"
                    } else if (routing?.route_request != null) {
                        "Route Request (${routing.route_request!!.route.size} hops)"
                    } else {
                        "Routing frame (${payloadBytes.size} B)"
                    }
                }

                PortNum.TEXT_MESSAGE_APP -> {
                    val text = payloadBytes.toString(Charsets.UTF_8)
                        .replace("\n", " ")
                        .trim()
                    val clipped = if (text.length > 72) text.take(69) + "..." else text
                    if (clipped.isNotEmpty()) "Msg: \"$clipped\"" else "Empty text message"
                }

                PortNum.TRACEROUTE_APP -> {
                    if (decodedTraceroute != null) {
                        formatTracerouteSummary(decodedTraceroute, nodeNameResolver)
                    } else {
                        "Traceroute (${payloadBytes.size} B)"
                    }
                }

                PortNum.NEIGHBORINFO_APP -> {
                    val ni = runCatching { NeighborInfo.ADAPTER.decode(payloadBytes) }.getOrNull()
                    if (ni != null) {
                        "NeighborInfo: ${ni.neighbors.size} neighbors"
                    } else {
                        "NeighborInfo (${payloadBytes.size} B)"
                    }
                }

                PortNum.RANGE_TEST_APP -> {
                    val rtText = payloadBytes.toString(Charsets.UTF_8).trimEnd('\u0000').trim()
                    if (rtText.isNotEmpty()) "RangeTest: $rtText" else "RangeTest (${payloadBytes.size} B)"
                }

                PortNum.ADMIN_APP -> {
                    val admin = runCatching { AdminMessage.ADAPTER.decode(payloadBytes) }.getOrNull()
                    when {
                        admin?.get_config_response != null -> "Admin: Config response"
                        admin?.get_module_config_response != null -> "Admin: ModuleConfig response"
                        admin?.get_device_metadata_response != null -> "Admin: Metadata (${admin.get_device_metadata_response!!.firmware_version})"
                        admin?.get_channel_response != null -> "Admin: Channel #${admin.get_channel_response!!.index}"
                        admin?.set_config != null -> "Admin: Set Config"
                        admin?.set_module_config != null -> "Admin: Set ModuleConfig"
                        admin?.set_channel != null -> "Admin: Set Channel"
                        else -> "Admin command (${payloadBytes.size} B)"
                    }
                }

                else -> "$portName (${payloadBytes.size} B)"
            }
        }

        val wireBreakdown = buildList {
            addAll(MeshtasticWireInspector.decodeWireTree(rawFromRadioBytes, "FromRadio"))
            if (decodedTraceroute != null) {
                addAll(formatTracerouteHopBreakdown(decodedTraceroute, nodeNameResolver))
            }
        }

        return LivePacketEvent(
            id = sequenceId,
            timestampMs = nowMs,
            fromNodeNum = packet.from,
            fromDisplayName = resolvedDisplayName,
            toNodeNum = packet.to,
            portNum = portNum,
            portName = portName,
            rxSnr = rxSnr,
            rxRssi = rxRssi,
            hopStart = hopStart,
            hopLimit = hopLimit,
            decodedSummary = decodedSummary,
            isRoutingError = isRoutingError,
            routingErrorName = routingErrorName,
            rawHex = MeshtasticWireInspector.toHexString(rawFromRadioBytes),
            rawBase64 = MeshtasticWireInspector.toBase64String(rawFromRadioBytes),
            wireFieldBreakdown = wireBreakdown,
            decodedTraceroute = decodedTraceroute
        )
    }

    private fun buildBleSummaryJson(
        source: String,
        nodeId: String,
        nodeNum: Long,
        snr: Double?,
        rssi: Int?,
        hopsAway: Int?,
        viaMqtt: Boolean
    ): String {
        return JSONObject().apply {
            put("source", source)
            put("id", nodeId)
            put("num", nodeNum)
            if (snr != null) put("snr", snr)
            if (rssi != null) put("rssi", rssi)
            if (hopsAway != null) put("hopsAway", hopsAway)
            put("viaMqtt", viaMqtt)
        }.toString(2)
    }
}
