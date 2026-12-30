package us.lemesh.nodedb.data

import org.json.JSONObject
import org.meshtastic.proto.LogRecord
import org.meshtastic.proto.PortNum
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.Locale

data class TracerouteHopLeg(
    val fromNodeNum: Int,
    val toNodeNum: Int,
    val snrDb: Float?,
    val isReturnLeg: Boolean,
    val hopIndex: Int
)

data class DecodedTraceroute(
    val packetId: Int,
    val timestampMs: Long,
    val requesterNodeNum: Int,
    val responderNodeNum: Int,
    val forwardHops: List<TracerouteHopLeg>,
    val returnHops: List<TracerouteHopLeg>,
    val hasReturnPath: Boolean,
    val roundTripMs: Long? = null,
    val isComplete: Boolean = true
)

data class TracerouteTimeoutEvent(
    val requesterNodeNum: Int,
    val targetNodeNum: Int,
    val packetId: Int,
    val timestampMs: Long,
    val elapsedMs: Long
)

enum class TraceroutePathFilter(val label: String) {
    BOTH("Both"),
    FORWARD_ONLY("Forward"),
    RETURN_ONLY("Return")
}

data class RawRouteDiscovery(
    val route: List<Int> = emptyList(),
    val snrTowards: List<Int> = emptyList(),
    val routeBack: List<Int> = emptyList(),
    val snrBack: List<Int> = emptyList()
)

data class LivePacketEvent(
    val id: Long,
    val timestampMs: Long,
    val fromNodeNum: Int,
    val fromDisplayName: String,
    val toNodeNum: Int,
    val portNum: Int,
    val portName: String,
    val rxSnr: Float?,
    val rxRssi: Int?,
    val hopStart: Int?,
    val hopLimit: Int?,
    val decodedSummary: String,
    val isRoutingError: Boolean,
    val routingErrorName: String?,
    val rawHex: String,
    val rawBase64: String,
    val wireFieldBreakdown: List<String>,
    val decodedTraceroute: DecodedTraceroute? = null,
    val isSystemAlert: Boolean = false
) {
    val fromNodeIdHex: String
        get() = MeshtasticBleParser.formatNodeId(MeshtasticBleParser.unsignedNodeNum(fromNodeNum))

    val toNodeIdHex: String
        get() = MeshtasticBleParser.formatNodeId(MeshtasticBleParser.unsignedNodeNum(toNodeNum))

    val hopsUsed: Int?
        get() = if (hopStart != null && hopLimit != null && hopStart > 0 && hopStart >= hopLimit) {
            hopStart - hopLimit
        } else {
            null
        }
}

enum class FirmwareLogLevel(val label: String) {
    DEBUG("DEBUG"),
    INFO("INFO"),
    WARN("WARN"),
    ERROR("ERROR")
}

data class FirmwareLogLine(
    val id: Long,
    val timestampMs: Long,
    val radioTimeSeconds: Long? = null,
    val source: String = "",
    val level: FirmwareLogLevel = FirmwareLogLevel.INFO,
    val message: String,
    val rawHex: String? = null
)

data class RangeTestRxEvent(
    val senderNodeNum: Long,
    val sequenceNumber: Int,
    val rxSnr: Float?,
    val rxRssi: Int?,
    val timestampMs: Long
)

data class DeviceMetadataSummary(
    val firmwareVersion: String?,
    val hwModel: String?,
    val role: String?,
    val hasPkc: Boolean
)

data class CapturedRadioChannel(
    val index: Int,
    val name: String,
    val role: String,
    val pskBytes: ByteArray,
    val uplinkEnabled: Boolean,
    val downlinkEnabled: Boolean
)

data class AdminResponseEvent(
    val packetId: Long,
    val requestId: Long,
    val fromNodeNum: Long,
    val config: org.meshtastic.proto.Config? = null,
    val moduleConfig: org.meshtastic.proto.ModuleConfig? = null,
    val deviceMetadata: DeviceMetadataSummary? = null,
    val channel: CapturedRadioChannel? = null,
    val sessionPasskey: ByteArray? = null,
    val ownerLongName: String? = null,
    val ownerShortName: String? = null
)

data class FromRadioDiagnosticResult(
    val event: ParsedFromRadioEvent,
    val packetEvent: LivePacketEvent? = null,
    val firmwareLog: FirmwareLogLine? = null,
    val otaRxSnr: Float? = null,
    val otaRxRssi: Int? = null,
    val decodedTraceroute: DecodedTraceroute? = null,
    val incomingTextMessage: IncomingTextMessageEvent? = null,
    val routingReceipt: RoutingReceiptEvent? = null,
    val probeReply: MeshProbeReplyEvent? = null,
    val rangeTestRx: RangeTestRxEvent? = null,
    val adminResponse: AdminResponseEvent? = null,
    val fromRadioConfig: org.meshtastic.proto.Config? = null,
    val fromRadioModuleConfig: org.meshtastic.proto.ModuleConfig? = null,
    val fromRadioMetadata: DeviceMetadataSummary? = null,
    val fromRadioChannel: CapturedRadioChannel? = null,
    val waypoint: DecodedWaypoint? = null,
    val meshPacket: org.meshtastic.proto.MeshPacket? = null
)

data class DecodedWaypoint(
    val id: Int,
    val latitude: Double?,
    val longitude: Double?,
    val expireEpochSec: Int,
    val lockedTo: Int,
    val name: String,
    val description: String,
    val icon: Int,
    val fromNodeNum: Long,
    val packetId: Long
)

data class LocalStatsMetrics(
    val channelUtilization: Float? = null,
    val airUtilTx: Float? = null,
    val numPacketsRx: Long? = null,
    val numPacketsRxBad: Long? = null,
    val numOnlineNodes: Int? = null,
    val numTotalNodes: Int? = null,
    val noiseFloorDbm: Int? = null
)

enum class FirehoseCategory(val label: String, val tag: String) {
    POSITION("Position", "firehose_filter_position"),
    NODEINFO("NodeInfo", "firehose_filter_nodeinfo"),
    TELEMETRY("Telemetry", "firehose_filter_telemetry"),
    ROUTING("Routing", "firehose_filter_routing"),
    TEXT("Text", "firehose_filter_text"),
    TRACEROUTE("Traceroute", "firehose_filter_traceroute"),
    ADMIN("Admin", "firehose_filter_admin")
}

enum class HopFilter(val label: String, val tag: String) {
    ALL("All Hops", "firehose_hop_all"),
    DIRECT_ZERO_HOP("0-Hop Direct", "firehose_hop_direct"),
    RELAYED_ONLY("Relayed", "firehose_hop_relayed"),
    MULTI_HOP_3_PLUS("3+ Hops", "firehose_hop_multi_3")
}

enum class SignalFilter(val label: String, val tag: String) {
    ALL("All Signal", "firehose_signal_all"),
    SUB_NOISE("SNR < 0 dB", "firehose_signal_sub_noise"),
    FRINGE("SNR < -10 dB", "firehose_signal_fringe"),
    STRONG("SNR >= +5 dB", "firehose_signal_strong")
}

data class FirehoseFilterState(
    val searchQuery: String = "",
    val selectedNodeNum: Int? = null,
    val selectedCategories: Set<FirehoseCategory> = emptySet(),
    val hopFilter: HopFilter = HopFilter.ALL,
    val signalFilter: SignalFilter = SignalFilter.ALL,
    val errorsOnly: Boolean = false
) {
    val isAnyActive: Boolean
        get() = searchQuery.isNotBlank() ||
            selectedNodeNum != null ||
            selectedCategories.isNotEmpty() ||
            hopFilter != HopFilter.ALL ||
            signalFilter != SignalFilter.ALL ||
            errorsOnly

    fun activeCriteriaDescriptions(allNodes: List<MeshNode> = emptyList()): List<String> = buildList {
        if (searchQuery.isNotBlank()) add("Search=\"${searchQuery.trim()}\"")
        selectedNodeNum?.let { num ->
            val uNum = MeshtasticBleParser.unsignedNodeNum(num)
            val hex = MeshtasticBleParser.formatNodeId(uNum)
            val nodeLabel = allNodes.firstOrNull {
                (uNum > 0L && it.num == uNum) || it.id.equals(hex, ignoreCase = true)
            }?.displayShortName
            add(if (!nodeLabel.isNullOrBlank()) "Node=$nodeLabel ($hex)" else "Node=$hex")
        }
        if (errorsOnly) add("Errors Only")
        if (selectedCategories.isNotEmpty()) {
            add("Types=${selectedCategories.joinToString(",") { it.label }}")
        }
        if (hopFilter != HopFilter.ALL) add("Hops=${hopFilter.label}")
        if (signalFilter != SignalFilter.ALL) add("Signal=${signalFilter.label}")
    }
}

object MeshtasticWireInspector {

    private val TIME_FORMATTER_MILLIS: DateTimeFormatter =
        DateTimeFormatter.ofPattern("HH:mm:ss.SSS", Locale.US)
    private val TIME_FORMATTER_SECONDS: DateTimeFormatter =
        DateTimeFormatter.ofPattern("HH:mm:ss", Locale.US)

    private val ANSI_ESCAPE_REGEX = Regex("\u001B\\[[0-9;]*[A-Za-z]")

    private val ROUTING_ERROR_MAP: Map<Int, String> = mapOf(
        0 to "NONE",
        1 to "NO_ROUTE",
        2 to "GOT_NAK",
        3 to "TIMEOUT",
        4 to "NO_INTERFACE",
        5 to "MAX_RETRANSMIT",
        6 to "NO_CHANNEL",
        7 to "TOO_LARGE",
        8 to "NO_RESPONSE",
        9 to "DUTY_CYCLE_LIMIT",
        32 to "BAD_REQUEST",
        33 to "NOT_AUTHORIZED",
        34 to "PKI_FAILED",
        35 to "PKI_UNKNOWN_PUBKEY",
        36 to "ADMIN_BAD_SESSION_KEY",
        37 to "ADMIN_PUBLIC_KEY_UNAUTHORIZED",
        38 to "RATE_LIMIT_EXCEEDED",
        39 to "PKI_SEND_FAIL_PUBLIC_KEY"
    )

    fun formatTimestampMillis(timestampMs: Long): String =
        Instant.ofEpochMilli(timestampMs)
            .atZone(ZoneId.systemDefault())
            .format(TIME_FORMATTER_MILLIS)

    fun formatTimestampSeconds(timestampMs: Long): String =
        Instant.ofEpochMilli(timestampMs)
            .atZone(ZoneId.systemDefault())
            .format(TIME_FORMATTER_SECONDS)

    fun decodeRoutingErrorName(errorCode: Int): String =
        ROUTING_ERROR_MAP[errorCode] ?: "ERROR_$errorCode"

    fun toHexString(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        val sb = StringBuilder(bytes.size * 3)
        bytes.forEachIndexed { index, b ->
            if (index > 0) sb.append(' ')
            sb.append(String.format(Locale.US, "%02X", b.toInt() and 0xFF))
        }
        return sb.toString()
    }

    fun toFormattedHexDump(bytes: ByteArray): String {
        if (bytes.isEmpty()) return "(0 bytes)"
        val sb = StringBuilder()
        var offset = 0
        while (offset < bytes.size) {
            val lineLen = minOf(8, bytes.size - offset)
            sb.append(String.format(Locale.US, "%04X: ", offset))
            for (i in 0 until 8) {
                if (i < lineLen) {
                    sb.append(String.format(Locale.US, "%02X ", bytes[offset + i].toInt() and 0xFF))
                } else {
                    sb.append("   ")
                }
            }
            sb.append(" |")
            for (i in 0 until lineLen) {
                val c = bytes[offset + i].toInt() and 0xFF
                sb.append(if (c in 0x20..0x7E) c.toChar() else '.')
            }
            sb.append('|')
            offset += lineLen
            if (offset < bytes.size) sb.append('\n')
        }
        return sb.toString()
    }

    fun toBase64String(bytes: ByteArray): String =
        if (bytes.isEmpty()) "" else Base64.getEncoder().encodeToString(bytes)

    /**
     * Extracts a varint field directly from serialized protobuf bytes without throwing on
     * unknown fields or partial/malformed trailing data.
     */
    fun extractVarintField(bytes: ByteArray, targetField: Int): Long? {
        var idx = 0
        while (idx < bytes.size) {
            val (tag, nextIdx) = readVarint(bytes, idx) ?: break
            idx = nextIdx
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x07).toInt()
            if (fieldNumber <= 0) break
            when (wireType) {
                0 -> {
                    val (value, afterVal) = readVarint(bytes, idx) ?: break
                    if (fieldNumber == targetField) return value
                    idx = afterVal
                }
                1 -> {
                    if (idx + 8 > bytes.size) break
                    idx += 8
                }
                2 -> {
                    val (lenLong, afterLen) = readVarint(bytes, idx) ?: break
                    val len = lenLong.toInt()
                    if (len < 0 || afterLen + len > bytes.size) break
                    idx = afterLen + len
                }
                5 -> {
                    if (idx + 4 > bytes.size) break
                    idx += 4
                }
                else -> break
            }
        }
        return null
    }

    fun extractLengthDelimitedField(bytes: ByteArray, targetField: Int): ByteArray? {
        var idx = 0
        while (idx < bytes.size) {
            val (tag, nextIdx) = readVarint(bytes, idx) ?: break
            idx = nextIdx
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x07).toInt()
            if (fieldNumber <= 0) break
            when (wireType) {
                0 -> {
                    val (_, afterVal) = readVarint(bytes, idx) ?: break
                    idx = afterVal
                }
                1 -> {
                    if (idx + 8 > bytes.size) break
                    idx += 8
                }
                2 -> {
                    val (lenLong, afterLen) = readVarint(bytes, idx) ?: break
                    val len = lenLong.toInt()
                    if (len < 0 || afterLen + len > bytes.size) break
                    if (fieldNumber == targetField) {
                        return bytes.copyOfRange(afterLen, afterLen + len)
                    }
                    idx = afterLen + len
                }
                5 -> {
                    if (idx + 4 > bytes.size) break
                    idx += 4
                }
                else -> break
            }
        }
        return null
    }

    fun extractFixed32Field(bytes: ByteArray, targetField: Int): Int? {
        var idx = 0
        while (idx < bytes.size) {
            val (tag, nextIdx) = readVarint(bytes, idx) ?: break
            idx = nextIdx
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x07).toInt()
            if (fieldNumber <= 0) break
            when (wireType) {
                0 -> {
                    val (_, afterVal) = readVarint(bytes, idx) ?: break
                    idx = afterVal
                }
                1 -> {
                    if (idx + 8 > bytes.size) break
                    idx += 8
                }
                2 -> {
                    val (lenLong, afterLen) = readVarint(bytes, idx) ?: break
                    val len = lenLong.toInt()
                    if (len < 0 || afterLen + len > bytes.size) break
                    idx = afterLen + len
                }
                5 -> {
                    if (idx + 4 > bytes.size) break
                    val rawInt = ByteBuffer.wrap(bytes, idx, 4).order(ByteOrder.LITTLE_ENDIAN).int
                    if (fieldNumber == targetField) return rawInt
                    idx += 4
                }
                else -> break
            }
        }
        return null
    }

    fun extractFloatField(bytes: ByteArray, targetField: Int): Float? =
        extractFixed32Field(bytes, targetField)
            ?.let { java.lang.Float.intBitsToFloat(it) }
            ?.takeIf { it.isFinite() }

    /**
     * Decodes `Telemetry.local_stats` (field 6 -> LocalStats) from raw TELEMETRY_APP payload bytes.
     * Ensures `noise_floor` (field 15, proto3 `int32`) uses standard two's-complement
     * `readVarint().toInt()` rather than ZigZag `sint32`, so values like `-118` decode accurately.
     */
    fun decodeLocalStatsFromTelemetry(telemetryPayload: ByteArray): LocalStatsMetrics? {
        if (telemetryPayload.isEmpty()) return null
        val localStatsBytes = extractLengthDelimitedField(telemetryPayload, 6) ?: return null
        if (localStatsBytes.isEmpty()) return LocalStatsMetrics()
        val channelUtil = extractFloatField(localStatsBytes, 2)
        val airUtilTx = extractFloatField(localStatsBytes, 3)
        val packetsRx = extractVarintField(localStatsBytes, 5)?.let { it and 0xFFFFFFFFL }
        val packetsRxBad = extractVarintField(localStatsBytes, 6)?.let { it and 0xFFFFFFFFL }
        val onlineNodes = extractVarintField(localStatsBytes, 13)?.toInt()
        val totalNodes = extractVarintField(localStatsBytes, 14)?.toInt()
        val noiseFloor = extractVarintField(localStatsBytes, 15)?.toInt()?.takeIf { it != 0 }
        return LocalStatsMetrics(
            channelUtilization = channelUtil,
            airUtilTx = airUtilTx,
            numPacketsRx = packetsRx,
            numPacketsRxBad = packetsRxBad,
            numOnlineNodes = onlineNodes,
            numTotalNodes = totalNodes,
            noiseFloorDbm = noiseFloor
        )
    }

    /**
     * Decodes a Meshtastic `RouteDiscovery` protobuf payload, handling both proto3 packed
     * (`wireType == 2`) and unpacked (`wireType == 5` fixed32 / `wireType == 0` varint) fields.
     */
    fun decodeRawRouteDiscovery(bytes: ByteArray): RawRouteDiscovery {
        if (bytes.isEmpty()) return RawRouteDiscovery()
        val route = mutableListOf<Int>()
        val snrTowards = mutableListOf<Int>()
        val routeBack = mutableListOf<Int>()
        val snrBack = mutableListOf<Int>()

        var idx = 0
        while (idx < bytes.size) {
            val (tag, afterTag) = readVarint(bytes, idx) ?: break
            idx = afterTag
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x07).toInt()
            if (fieldNumber <= 0) break

            when (wireType) {
                0 -> {
                    val (value, afterVal) = readVarint(bytes, idx) ?: break
                    idx = afterVal
                    when (fieldNumber) {
                        2 -> snrTowards.add(value.toInt())
                        4 -> snrBack.add(value.toInt())
                    }
                }
                1 -> {
                    if (idx + 8 > bytes.size) break
                    idx += 8
                }
                2 -> {
                    val (lenLong, afterLen) = readVarint(bytes, idx) ?: break
                    val len = lenLong.toInt()
                    if (len < 0 || afterLen + len > bytes.size) break
                    val end = afterLen + len
                    when (fieldNumber) {
                        1, 3 -> {
                            var cursor = afterLen
                            while (cursor + 4 <= end) {
                                val rawInt = ByteBuffer.wrap(bytes, cursor, 4)
                                    .order(ByteOrder.LITTLE_ENDIAN).int
                                if (fieldNumber == 1) route.add(rawInt) else routeBack.add(rawInt)
                                cursor += 4
                            }
                        }
                        2, 4 -> {
                            var cursor = afterLen
                            while (cursor < end) {
                                val (v, nextCursor) = readVarint(bytes, cursor) ?: break
                                if (fieldNumber == 2) snrTowards.add(v.toInt()) else snrBack.add(v.toInt())
                                cursor = nextCursor
                            }
                        }
                    }
                    idx = end
                }
                5 -> {
                    if (idx + 4 > bytes.size) break
                    val rawInt = ByteBuffer.wrap(bytes, idx, 4).order(ByteOrder.LITTLE_ENDIAN).int
                    idx += 4
                    when (fieldNumber) {
                        1 -> route.add(rawInt)
                        3 -> routeBack.add(rawInt)
                    }
                }
                else -> break
            }
        }

        return RawRouteDiscovery(
            route = route,
            snrTowards = snrTowards,
            routeBack = routeBack,
            snrBack = snrBack
        )
    }

    fun categoryForPortNum(portNum: Int): FirehoseCategory? = when (portNum) {
        PortNum.POSITION_APP.value -> FirehoseCategory.POSITION
        PortNum.NODEINFO_APP.value -> FirehoseCategory.NODEINFO
        PortNum.TELEMETRY_APP.value -> FirehoseCategory.TELEMETRY
        PortNum.ROUTING_APP.value -> FirehoseCategory.ROUTING
        PortNum.TEXT_MESSAGE_APP.value -> FirehoseCategory.TEXT
        PortNum.TRACEROUTE_APP.value -> FirehoseCategory.TRACEROUTE
        PortNum.ADMIN_APP.value -> FirehoseCategory.ADMIN
        else -> null
    }

    fun filterPackets(
        packets: List<LivePacketEvent>,
        filter: FirehoseFilterState,
        allNodes: List<MeshNode> = emptyList()
    ): List<LivePacketEvent> {
        if (!filter.isAnyActive) return packets
        val nodeByNum = allNodes.mapNotNull { n -> n.num?.let { it to n } }.toMap()
        val nodeByHex = allNodes.associateBy { it.id.lowercase(Locale.US) }
        val q = filter.searchQuery.trim().lowercase(Locale.US)

        return packets.filter { pkt ->
            if (filter.errorsOnly && !pkt.isRoutingError) return@filter false

            filter.selectedNodeNum?.let { targetNum ->
                if (pkt.fromNodeNum != targetNum && pkt.toNodeNum != targetNum) {
                    return@filter false
                }
            }

            if (filter.selectedCategories.isNotEmpty()) {
                val category = categoryForPortNum(pkt.portNum)
                if (category == null || category !in filter.selectedCategories) {
                    return@filter false
                }
            }

            val hopsUsed = pkt.hopsUsed
            val matchesHop = when (filter.hopFilter) {
                HopFilter.ALL -> true
                HopFilter.DIRECT_ZERO_HOP -> hopsUsed == 0
                HopFilter.RELAYED_ONLY -> hopsUsed != null && hopsUsed > 0
                HopFilter.MULTI_HOP_3_PLUS -> hopsUsed != null && hopsUsed >= 3
            }
            if (!matchesHop) return@filter false

            val snr = pkt.rxSnr
            val matchesSignal = when (filter.signalFilter) {
                SignalFilter.ALL -> true
                SignalFilter.SUB_NOISE -> snr != null && snr < 0f
                SignalFilter.FRINGE -> snr != null && snr < -10f
                SignalFilter.STRONG -> snr != null && snr >= 5f
            }
            if (!matchesSignal) return@filter false

            if (q.isNotEmpty()) {
                val fromNumU = MeshtasticBleParser.unsignedNodeNum(pkt.fromNodeNum)
                val toNumU = MeshtasticBleParser.unsignedNodeNum(pkt.toNodeNum)
                val fromNode = nodeByNum[fromNumU] ?: nodeByHex[pkt.fromNodeIdHex.lowercase(Locale.US)]
                val toNode = nodeByNum[toNumU] ?: nodeByHex[pkt.toNodeIdHex.lowercase(Locale.US)]

                val matchesSearch =
                    pkt.fromDisplayName.lowercase(Locale.US).contains(q) ||
                        pkt.fromNodeIdHex.lowercase(Locale.US).contains(q) ||
                        pkt.toNodeIdHex.lowercase(Locale.US).contains(q) ||
                        pkt.decodedSummary.lowercase(Locale.US).contains(q) ||
                        pkt.portName.lowercase(Locale.US).contains(q) ||
                        (pkt.routingErrorName?.lowercase(Locale.US)?.contains(q) == true) ||
                        (fromNode?.displayShortName?.lowercase(Locale.US)?.contains(q) == true) ||
                        (fromNode?.displayLongName?.lowercase(Locale.US)?.contains(q) == true) ||
                        (toNode?.displayShortName?.lowercase(Locale.US)?.contains(q) == true) ||
                        (toNode?.displayLongName?.lowercase(Locale.US)?.contains(q) == true)
                if (!matchesSearch) return@filter false
            }

            true
        }
    }

    /**
     * Decodes a protobuf byte array into a human-readable indented wire-tag tree:
     * e.g. `[Field 2] MeshPacket -> [Field 1] from: 0x1a2b3c4d`.
     */
    fun decodeWireTree(
        bytes: ByteArray,
        messageType: String = "FromRadio",
        knownPortNum: Int? = null,
        indentLevel: Int = 0
    ): List<String> {
        if (bytes.isEmpty() || indentLevel > 5) return emptyList()
        val lines = mutableListOf<String>()
        val indent = "  ".repeat(indentLevel)
        var idx = 0
        var detectedPortNum: Int? = knownPortNum

        while (idx < bytes.size) {
            val (tag, afterTag) = readVarint(bytes, idx) ?: run {
                lines.add("$indent[Malformed varint tag at byte $idx]")
                break
            }
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x07).toInt()
            if (fieldNumber <= 0) {
                lines.add("$indent[Invalid field #0 at byte $idx]")
                break
            }
            idx = afterTag
            val fieldMeta = lookupFieldMeta(messageType, fieldNumber)
            val label = fieldMeta?.name ?: "field_$fieldNumber"

            when (wireType) {
                0 -> {
                    val (value, afterVal) = readVarint(bytes, idx) ?: run {
                        lines.add("$indent[Field $fieldNumber] $label (varint): <truncated>")
                        return lines
                    }
                    idx = afterVal
                    if (messageType == "Data" && fieldNumber == 1) {
                        detectedPortNum = value.toInt()
                    }
                    val formatted = formatVarintValue(messageType, fieldNumber, value)
                    lines.add("$indent[Field $fieldNumber] $label: $formatted")
                }

                1 -> {
                    if (idx + 8 > bytes.size) {
                        lines.add("$indent[Field $fieldNumber] $label (fixed64): <truncated>")
                        break
                    }
                    val raw = ByteBuffer.wrap(bytes, idx, 8).order(ByteOrder.LITTLE_ENDIAN).long
                    val asDouble = java.lang.Double.longBitsToDouble(raw)
                    idx += 8
                    val valueStr = if (asDouble.isFinite() && kotlin.math.abs(asDouble) in 1e-6..1e12) {
                        String.format(Locale.US, "0x%016X (%.4f)", raw, asDouble)
                    } else {
                        String.format(Locale.US, "0x%016X (%d)", raw, raw)
                    }
                    lines.add("$indent[Field $fieldNumber] $label: $valueStr")
                }

                2 -> {
                    val (lenLong, afterLen) = readVarint(bytes, idx) ?: run {
                        lines.add("$indent[Field $fieldNumber] $label (len): <truncated length>")
                        return lines
                    }
                    val len = lenLong.toInt()
                    if (len < 0 || afterLen + len > bytes.size) {
                        lines.add("$indent[Field $fieldNumber] $label (len=$len): <out of bounds>")
                        break
                    }
                    val slice = bytes.copyOfRange(afterLen, afterLen + len)
                    idx = afterLen + len

                    val nestedType = resolveNestedMessageType(
                        parentType = messageType,
                        fieldNumber = fieldNumber,
                        fieldMeta = fieldMeta,
                        detectedPortNum = detectedPortNum
                    )
                    if (messageType == "RouteDiscovery" && slice.isNotEmpty()) {
                        val formattedPacked = formatPackedRouteDiscoveryField(fieldNumber, slice)
                        if (formattedPacked != null) {
                            lines.add("$indent[Field $fieldNumber] $label (packed): $formattedPacked")
                        } else {
                            val decodedVal = formatLengthDelimitedValue(fieldMeta, slice)
                            lines.add("$indent[Field $fieldNumber] $label: $decodedVal")
                        }
                    } else if (nestedType != null && slice.isNotEmpty()) {
                        lines.add("$indent[Field $fieldNumber] $nestedType ($len B) ->")
                        lines.addAll(
                            decodeWireTree(
                                bytes = slice,
                                messageType = nestedType,
                                knownPortNum = detectedPortNum,
                                indentLevel = indentLevel + 1
                            )
                        )
                    } else {
                        val decodedVal = formatLengthDelimitedValue(fieldMeta, slice)
                        lines.add("$indent[Field $fieldNumber] $label: $decodedVal")
                    }
                }

                5 -> {
                    if (idx + 4 > bytes.size) {
                        lines.add("$indent[Field $fieldNumber] $label (fixed32): <truncated>")
                        break
                    }
                    val rawInt = ByteBuffer.wrap(bytes, idx, 4).order(ByteOrder.LITTLE_ENDIAN).int
                    idx += 4
                    val formatted = formatFixed32Value(messageType, fieldNumber, fieldMeta, rawInt)
                    lines.add("$indent[Field $fieldNumber] $label: $formatted")
                }

                3, 4 -> {
                    lines.add("$indent[Field $fieldNumber] $label (group wireType=$wireType)")
                    break
                }

                else -> {
                    lines.add("$indent[Field $fieldNumber] $label (unknown wireType=$wireType at byte $idx)")
                    break
                }
            }
        }
        return lines
    }

    /**
     * Decodes either a protobuf [LogRecord] (including FromRadio field 6 wrapper if present)
     * or a raw UTF-8 text log line emitted on the optional `logradio` characteristic.
     */
    fun decodeLogRecord(
        bytes: ByteArray,
        timestampMs: Long,
        sequenceId: Long,
        fromLogRadioChar: Boolean = false
    ): FirmwareLogLine? {
        if (bytes.isEmpty()) return null

        val unwrappedLogBytes = extractLengthDelimitedField(bytes, 6)
        val candidateProtoBytes = if (unwrappedLogBytes != null && !fromLogRadioChar) {
            unwrappedLogBytes
        } else {
            bytes
        }

        val protoRecord = runCatching { LogRecord.ADAPTER.decode(candidateProtoBytes) }.getOrNull()
        val protoMsg = protoRecord?.message?.trim().orEmpty()
        val rawField1Msg = extractLengthDelimitedField(candidateProtoBytes, 1)
            ?.toString(Charsets.UTF_8)
            ?.trim()
            .orEmpty()
        val resolvedProtoMsg = protoMsg.ifEmpty { rawField1Msg }

        if (resolvedProtoMsg.isNotEmpty() && isMostlyPrintable(resolvedProtoMsg)) {
            val rawLevel = protoRecord?.level?.value
                ?: extractVarintField(candidateProtoBytes, 4)?.toInt()
                ?: 0
            val rawTime = protoRecord?.time?.let { it.toLong() and 0xFFFFFFFFL }
                ?: extractVarintField(candidateProtoBytes, 2)
            val rawSource = protoRecord?.source?.trim()?.takeIf { it.isNotEmpty() }
                ?: extractLengthDelimitedField(candidateProtoBytes, 3)
                    ?.toString(Charsets.UTF_8)
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() && isMostlyPrintable(it) }
                ?: if (fromLogRadioChar) "logradio" else "firmware"

            return FirmwareLogLine(
                id = sequenceId,
                timestampMs = timestampMs,
                radioTimeSeconds = rawTime?.takeIf { it > 0L },
                source = rawSource,
                level = mapProtoLogLevel(rawLevel),
                message = stripAnsi(resolvedProtoMsg),
                rawHex = toHexString(bytes)
            )
        }

        if (fromLogRadioChar) {
            val text = stripAnsi(bytes.toString(Charsets.UTF_8)).trim()
            if (text.isNotEmpty() && isMostlyPrintable(text)) {
                val detectedLevel = detectTextLogLevel(text)
                val detectedSource = extractTextLogSource(text) ?: "logradio"
                return FirmwareLogLine(
                    id = sequenceId,
                    timestampMs = timestampMs,
                    radioTimeSeconds = null,
                    source = detectedSource,
                    level = detectedLevel,
                    message = text,
                    rawHex = toHexString(bytes)
                )
            }
        }
        return null
    }

    fun buildDiagnosticShareDump(
        packets: List<LivePacketEvent>,
        logs: List<FirmwareLogLine>,
        activeFilters: List<String> = emptyList()
    ): String {
        val sb = StringBuilder()
        sb.appendLine("# LEMesh Horizon Radio Diagnostics Export")
        sb.appendLine("# Generated: ${Instant.now()}")
        sb.appendLine("# Packets: ${packets.size} | Firmware Logs: ${logs.size}")
        if (activeFilters.isNotEmpty()) {
            sb.appendLine("# Active Filters: ${activeFilters.joinToString(" | ")}")
        }
        sb.appendLine()
        sb.appendLine("## PACKET_FIREHOSE_JSONL")
        packets.forEach { pkt ->
            val obj = JSONObject().apply {
                put("id", pkt.id)
                put("timestampMs", pkt.timestampMs)
                put("time", formatTimestampMillis(pkt.timestampMs))
                put("fromNodeNum", pkt.fromNodeNum)
                put("fromId", pkt.fromNodeIdHex)
                put("fromName", pkt.fromDisplayName)
                put("toId", pkt.toNodeIdHex)
                put("portNum", pkt.portNum)
                put("portName", pkt.portName)
                pkt.rxSnr?.let { put("rxSnr", it.toDouble()) }
                pkt.rxRssi?.let { put("rxRssi", it) }
                pkt.hopStart?.let { put("hopStart", it) }
                pkt.hopLimit?.let { put("hopLimit", it) }
                put("isRoutingError", pkt.isRoutingError)
                pkt.routingErrorName?.let { put("routingErrorName", it) }
                put("summary", pkt.decodedSummary)
                put("rawHex", pkt.rawHex)
                put("rawBase64", pkt.rawBase64)
            }
            sb.appendLine(obj.toString())
        }
        if (logs.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("## FIRMWARE_LOGS")
            logs.forEach { log ->
                val ts = formatTimestampSeconds(log.timestampMs)
                val src = log.source.ifBlank { "firmware" }
                sb.appendLine("[$ts] ${log.level.label.padEnd(5)} [$src] ${log.message}")
            }
        }
        return sb.toString()
    }

    private fun mapProtoLogLevel(levelValue: Int): FirmwareLogLevel = when {
        levelValue >= 40 -> FirmwareLogLevel.ERROR
        levelValue in 30..39 -> FirmwareLogLevel.WARN
        levelValue in 20..29 -> FirmwareLogLevel.INFO
        levelValue > 0 -> FirmwareLogLevel.DEBUG
        else -> FirmwareLogLevel.INFO
    }

    private fun detectTextLogLevel(text: String): FirmwareLogLevel {
        val upper = text.uppercase(Locale.US)
        return when {
            upper.startsWith("CRIT") || upper.startsWith("ERR") || "ERROR |" in upper -> FirmwareLogLevel.ERROR
            upper.startsWith("WARN") || "WARN  |" in upper || "WARN |" in upper -> FirmwareLogLevel.WARN
            upper.startsWith("DEBUG") || upper.startsWith("TRACE") || "DEBUG |" in upper -> FirmwareLogLevel.DEBUG
            else -> FirmwareLogLevel.INFO
        }
    }

    private fun extractTextLogSource(text: String): String? {
        val bracketStart = text.indexOf('[')
        val bracketEnd = text.indexOf(']', startIndex = (bracketStart + 1).coerceAtLeast(0))
        if (bracketStart >= 0 && bracketEnd > bracketStart + 1 && bracketEnd - bracketStart <= 28) {
            return text.substring(bracketStart + 1, bracketEnd).trim().takeIf { it.isNotEmpty() }
        }
        return null
    }

    private fun stripAnsi(input: String): String =
        input.replace(ANSI_ESCAPE_REGEX, "").replace("\r", "")

    private fun isMostlyPrintable(s: String): Boolean {
        if (s.isEmpty()) return false
        var printable = 0
        s.forEach { ch ->
            if (!ch.isISOControl() || ch == '\n' || ch == '\t') printable++
        }
        return printable * 10 >= s.length * 8
    }

    private fun readVarint(bytes: ByteArray, startIdx: Int): Pair<Long, Int>? {
        var result = 0L
        var shift = 0
        var idx = startIdx
        while (idx < bytes.size && shift < 64) {
            val b = bytes[idx].toInt() and 0xFF
            idx++
            result = result or ((b and 0x7F).toLong() shl shift)
            if ((b and 0x80) == 0) {
                return result to idx
            }
            shift += 7
        }
        return null
    }

    private enum class FieldDisplayHint {
        NODE_ID,
        FLOAT,
        SIGNED_COORD,
        SIGNED_INT,
        UTF8_STRING,
        PORT_NUM,
        ROUTING_ERROR,
        LOG_LEVEL,
        BOOL
    }

    private data class FieldMeta(
        val name: String,
        val nestedMessage: String? = null,
        val hint: FieldDisplayHint? = null
    )

    private fun resolveNestedMessageType(
        parentType: String,
        fieldNumber: Int,
        fieldMeta: FieldMeta?,
        detectedPortNum: Int?
    ): String? {
        fieldMeta?.nestedMessage?.let { return it }
        if (parentType == "Data" && fieldNumber == 2) {
            return when (detectedPortNum) {
                PortNum.POSITION_APP.value -> "Position"
                PortNum.NODEINFO_APP.value -> "User"
                PortNum.TELEMETRY_APP.value -> "Telemetry"
                PortNum.ROUTING_APP.value -> "Routing"
                PortNum.TRACEROUTE_APP.value -> "RouteDiscovery"
                PortNum.NEIGHBORINFO_APP.value -> "NeighborInfo"
                else -> null
            }
        }
        return null
    }

    private fun formatVarintValue(messageType: String, fieldNumber: Int, value: Long): String {
        val hint = lookupFieldMeta(messageType, fieldNumber)?.hint
        return when (hint) {
            FieldDisplayHint.BOOL -> (value != 0L).toString()
            FieldDisplayHint.PORT_NUM -> {
                val code = value.toInt()
                val port = PortNum.fromValue(code)?.name ?: "PORT_$code"
                "$port ($code)"
            }
            FieldDisplayHint.ROUTING_ERROR -> {
                val code = value.toInt()
                "${decodeRoutingErrorName(code)} ($code)"
            }
            FieldDisplayHint.LOG_LEVEL -> {
                val code = value.toInt()
                "${mapProtoLogLevel(code).label} ($code)"
            }
            FieldDisplayHint.NODE_ID -> {
                val u32 = value and 0xFFFFFFFFL
                String.format(Locale.US, "0x%08x (!%08x)", u32, u32)
            }
            FieldDisplayHint.SIGNED_INT -> value.toInt().toString()
            else -> value.toString()
        }
    }

    private fun formatFixed32Value(
        messageType: String,
        fieldNumber: Int,
        fieldMeta: FieldMeta?,
        rawInt: Int
    ): String {
        val unsigned = rawInt.toLong() and 0xFFFFFFFFL
        return when (fieldMeta?.hint) {
            FieldDisplayHint.FLOAT -> {
                val f = java.lang.Float.intBitsToFloat(rawInt)
                if (f.isFinite()) String.format(Locale.US, "%.2f", f).trimEnd('0').trimEnd('.')
                else String.format(Locale.US, "0x%08x", unsigned)
            }
            FieldDisplayHint.SIGNED_COORD -> {
                val deg = rawInt.toDouble() * 1e-7
                String.format(Locale.US, "%d (%.6f°)", rawInt, deg)
            }
            FieldDisplayHint.NODE_ID -> {
                String.format(Locale.US, "0x%08x (!%08x)", unsigned, unsigned)
            }
            else -> String.format(Locale.US, "0x%08x (%d)", unsigned, unsigned)
        }
    }

    private fun formatLengthDelimitedValue(fieldMeta: FieldMeta?, slice: ByteArray): String {
        if (slice.isEmpty()) return "\"\" (0 B)"
        if (fieldMeta?.hint == FieldDisplayHint.UTF8_STRING) {
            val text = slice.toString(Charsets.UTF_8)
            if (isMostlyPrintable(text)) {
                return "\"$text\""
            }
        }
        val asText = slice.toString(Charsets.UTF_8)
        if (slice.size <= 160 && isMostlyPrintable(asText) && asText.any { it.isLetterOrDigit() }) {
            return "\"$asText\" (${slice.size} B)"
        }
        val hexPreview = toHexString(slice.copyOfRange(0, minOf(16, slice.size)))
        val suffix = if (slice.size > 16) " …" else ""
        return "bytes[${slice.size}] ($hexPreview$suffix)"
    }

    private fun formatPackedRouteDiscoveryField(fieldNumber: Int, slice: ByteArray): String? = when (fieldNumber) {
        1, 3 -> {
            val ids = mutableListOf<String>()
            var cursor = 0
            while (cursor + 4 <= slice.size) {
                val rawInt = ByteBuffer.wrap(slice, cursor, 4).order(ByteOrder.LITTLE_ENDIAN).int
                val u32 = rawInt.toLong() and 0xFFFFFFFFL
                ids.add(String.format(Locale.US, "!%08x", u32))
                cursor += 4
            }
            if (ids.isNotEmpty()) "[${ids.joinToString(", ")}]" else null
        }
        2, 4 -> {
            val snrs = mutableListOf<String>()
            var cursor = 0
            while (cursor < slice.size) {
                val (v, next) = readVarint(slice, cursor) ?: break
                val raw = v.toInt()
                if (raw == -128) {
                    snrs.add("unknown (-128)")
                } else {
                    snrs.add(String.format(Locale.US, "%+.2f dB", raw / 4.0f))
                }
                cursor = next
            }
            if (snrs.isNotEmpty()) "[${snrs.joinToString(", ")}]" else null
        }
        else -> null
    }

    private fun lookupFieldMeta(messageType: String, fieldNumber: Int): FieldMeta? = when (messageType) {
        "FromRadio" -> when (fieldNumber) {
            1 -> FieldMeta("id")
            2 -> FieldMeta("packet", nestedMessage = "MeshPacket")
            3 -> FieldMeta("my_info", nestedMessage = "MyNodeInfo")
            4 -> FieldMeta("node_info", nestedMessage = "NodeInfo")
            5 -> FieldMeta("config", nestedMessage = "Config")
            6 -> FieldMeta("log_record", nestedMessage = "LogRecord")
            7 -> FieldMeta("config_complete_id")
            8 -> FieldMeta("rebooted", hint = FieldDisplayHint.BOOL)
            9 -> FieldMeta("moduleConfig")
            10 -> FieldMeta("channel")
            11 -> FieldMeta("queueStatus")
            else -> null
        }
        "MeshPacket" -> when (fieldNumber) {
            1 -> FieldMeta("from", hint = FieldDisplayHint.NODE_ID)
            2 -> FieldMeta("to", hint = FieldDisplayHint.NODE_ID)
            3 -> FieldMeta("channel")
            4 -> FieldMeta("decoded", nestedMessage = "Data")
            5 -> FieldMeta("encrypted")
            6 -> FieldMeta("id", hint = FieldDisplayHint.NODE_ID)
            7 -> FieldMeta("rx_time")
            8 -> FieldMeta("rx_snr", hint = FieldDisplayHint.FLOAT)
            9 -> FieldMeta("hop_limit")
            10 -> FieldMeta("want_ack", hint = FieldDisplayHint.BOOL)
            11 -> FieldMeta("priority")
            12 -> FieldMeta("rx_rssi", hint = FieldDisplayHint.SIGNED_INT)
            14 -> FieldMeta("via_mqtt", hint = FieldDisplayHint.BOOL)
            15 -> FieldMeta("hop_start")
            17 -> FieldMeta("pki_encrypted", hint = FieldDisplayHint.BOOL)
            else -> null
        }
        "Data" -> when (fieldNumber) {
            1 -> FieldMeta("portnum", hint = FieldDisplayHint.PORT_NUM)
            2 -> FieldMeta("payload")
            3 -> FieldMeta("want_response", hint = FieldDisplayHint.BOOL)
            4 -> FieldMeta("dest", hint = FieldDisplayHint.NODE_ID)
            5 -> FieldMeta("source", hint = FieldDisplayHint.NODE_ID)
            6 -> FieldMeta("request_id", hint = FieldDisplayHint.NODE_ID)
            7 -> FieldMeta("reply_id", hint = FieldDisplayHint.NODE_ID)
            else -> null
        }
        "NodeInfo" -> when (fieldNumber) {
            1 -> FieldMeta("num", hint = FieldDisplayHint.NODE_ID)
            2 -> FieldMeta("user", nestedMessage = "User")
            3 -> FieldMeta("position", nestedMessage = "Position")
            4 -> FieldMeta("snr", hint = FieldDisplayHint.FLOAT)
            5 -> FieldMeta("last_heard")
            6 -> FieldMeta("device_metrics", nestedMessage = "DeviceMetrics")
            7 -> FieldMeta("channel")
            8 -> FieldMeta("via_mqtt", hint = FieldDisplayHint.BOOL)
            9 -> FieldMeta("hops_away")
            10 -> FieldMeta("is_favorite", hint = FieldDisplayHint.BOOL)
            else -> null
        }
        "MyNodeInfo" -> when (fieldNumber) {
            1 -> FieldMeta("my_node_num", hint = FieldDisplayHint.NODE_ID)
            8 -> FieldMeta("reboot_count")
            else -> null
        }
        "User" -> when (fieldNumber) {
            1 -> FieldMeta("id", hint = FieldDisplayHint.UTF8_STRING)
            2 -> FieldMeta("long_name", hint = FieldDisplayHint.UTF8_STRING)
            3 -> FieldMeta("short_name", hint = FieldDisplayHint.UTF8_STRING)
            4 -> FieldMeta("macaddr")
            5 -> FieldMeta("hw_model")
            6 -> FieldMeta("is_licensed", hint = FieldDisplayHint.BOOL)
            7 -> FieldMeta("role")
            else -> null
        }
        "Position" -> when (fieldNumber) {
            1 -> FieldMeta("latitude_i", hint = FieldDisplayHint.SIGNED_COORD)
            2 -> FieldMeta("longitude_i", hint = FieldDisplayHint.SIGNED_COORD)
            3 -> FieldMeta("altitude", hint = FieldDisplayHint.SIGNED_INT)
            4 -> FieldMeta("time")
            else -> null
        }
        "Telemetry" -> when (fieldNumber) {
            1 -> FieldMeta("time")
            2 -> FieldMeta("device_metrics", nestedMessage = "DeviceMetrics")
            3 -> FieldMeta("environment_metrics", nestedMessage = "EnvironmentMetrics")
            6 -> FieldMeta("local_stats", nestedMessage = "LocalStats")
            else -> null
        }
        "LocalStats" -> when (fieldNumber) {
            1 -> FieldMeta("uptime_seconds")
            2 -> FieldMeta("channel_utilization", hint = FieldDisplayHint.FLOAT)
            3 -> FieldMeta("air_util_tx", hint = FieldDisplayHint.FLOAT)
            4 -> FieldMeta("num_packets_tx")
            5 -> FieldMeta("num_packets_rx")
            6 -> FieldMeta("num_packets_rx_bad")
            7 -> FieldMeta("num_tx_relay")
            8 -> FieldMeta("num_tx_relay_canceled")
            11 -> FieldMeta("num_rx_dupe")
            13 -> FieldMeta("num_online_nodes")
            14 -> FieldMeta("num_total_nodes")
            15 -> FieldMeta("noise_floor", hint = FieldDisplayHint.SIGNED_INT)
            else -> null
        }
        "DeviceMetrics" -> when (fieldNumber) {
            1 -> FieldMeta("battery_level")
            2 -> FieldMeta("voltage", hint = FieldDisplayHint.FLOAT)
            3 -> FieldMeta("channel_utilization", hint = FieldDisplayHint.FLOAT)
            4 -> FieldMeta("air_util_tx", hint = FieldDisplayHint.FLOAT)
            5 -> FieldMeta("uptime_seconds")
            else -> null
        }
        "EnvironmentMetrics" -> when (fieldNumber) {
            1 -> FieldMeta("temperature", hint = FieldDisplayHint.FLOAT)
            2 -> FieldMeta("relative_humidity", hint = FieldDisplayHint.FLOAT)
            3 -> FieldMeta("barometric_pressure", hint = FieldDisplayHint.FLOAT)
            4 -> FieldMeta("gas_resistance", hint = FieldDisplayHint.FLOAT)
            5 -> FieldMeta("voltage", hint = FieldDisplayHint.FLOAT)
            6 -> FieldMeta("current", hint = FieldDisplayHint.FLOAT)
            7 -> FieldMeta("iaq")
            9 -> FieldMeta("lux", hint = FieldDisplayHint.FLOAT)
            13 -> FieldMeta("wind_direction")
            14 -> FieldMeta("wind_speed", hint = FieldDisplayHint.FLOAT)
            else -> null
        }
        "Routing" -> when (fieldNumber) {
            1 -> FieldMeta("route_request", nestedMessage = "RouteDiscovery")
            2 -> FieldMeta("route_reply", nestedMessage = "RouteDiscovery")
            3 -> FieldMeta("error_reason", hint = FieldDisplayHint.ROUTING_ERROR)
            else -> null
        }
        "RouteDiscovery" -> when (fieldNumber) {
            1 -> FieldMeta("route", hint = FieldDisplayHint.NODE_ID)
            2 -> FieldMeta("snr_towards", hint = FieldDisplayHint.SIGNED_INT)
            3 -> FieldMeta("route_back", hint = FieldDisplayHint.NODE_ID)
            4 -> FieldMeta("snr_back", hint = FieldDisplayHint.SIGNED_INT)
            else -> null
        }
        "NeighborInfo" -> when (fieldNumber) {
            1 -> FieldMeta("node_id", hint = FieldDisplayHint.NODE_ID)
            2 -> FieldMeta("last_sent_by_id", hint = FieldDisplayHint.NODE_ID)
            3 -> FieldMeta("node_broadcast_interval_secs")
            4 -> FieldMeta("neighbors", nestedMessage = "Neighbor")
            else -> null
        }
        "Neighbor" -> when (fieldNumber) {
            1 -> FieldMeta("node_id", hint = FieldDisplayHint.NODE_ID)
            2 -> FieldMeta("snr", hint = FieldDisplayHint.FLOAT)
            3 -> FieldMeta("last_rx_time")
            else -> null
        }
        "LogRecord" -> when (fieldNumber) {
            1 -> FieldMeta("message", hint = FieldDisplayHint.UTF8_STRING)
            2 -> FieldMeta("time")
            3 -> FieldMeta("source", hint = FieldDisplayHint.UTF8_STRING)
            4 -> FieldMeta("level", hint = FieldDisplayHint.LOG_LEVEL)
            else -> null
        }
        else -> null
    }
}
