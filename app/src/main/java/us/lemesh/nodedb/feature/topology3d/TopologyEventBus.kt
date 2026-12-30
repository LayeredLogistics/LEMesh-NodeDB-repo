package us.lemesh.nodedb.feature.topology3d

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import us.lemesh.nodedb.data.LivePacketEvent
import org.meshtastic.proto.FromRadio

/**
 * Compact live-packet tap used by the 3D topology view. BLE and MQTT ingestion
 * publish here without copying message bodies or keys into the scene.
 */
internal object TopologyEventBus {
    private val _events = MutableSharedFlow<TopologyPacketObservation>(
        extraBufferCapacity = 128,
        replay = 0
    )
    val events: SharedFlow<TopologyPacketObservation> = _events.asSharedFlow()

    fun offerBle(event: LivePacketEvent, myNodeNum: Long?) {
        if (event.isSystemAlert) return
        val observation = fromBle(event, myNodeNum?.toInt())
        _events.tryEmit(observation)
    }

    fun offerMqttJson(jsonText: String, topic: String?, nowMs: Long = System.currentTimeMillis()) {
        TopologyMqttParser.parsePayload(jsonText, topic, nowMs).forEach { _events.tryEmit(it) }
    }

    fun offer(observation: TopologyPacketObservation) {
        _events.tryEmit(observation)
    }

    internal fun fromBle(event: LivePacketEvent, myNodeNum: Int?): TopologyPacketObservation {
        val traceroute = event.decodedTraceroute?.let {
            TopologyTracerouteCodec.decodeFromLiveRawHex(event.rawHex, myNodeNum, event.timestampMs)
                ?: TopologyDecodedTrace(
                    packetId = it.packetId,
                    requestId = 0,
                    timestampMs = it.timestampMs,
                    requesterNodeNum = it.requesterNodeNum,
                    responderNodeNum = it.responderNodeNum,
                    isReply = it.hasReturnPath,
                    forwardHops = it.forwardHops.map { hop ->
                        TopologyHop(hop.fromNodeNum, hop.toNodeNum, hop.snrDb, false, hop.hopIndex)
                    },
                    returnHops = it.returnHops.map { hop ->
                        TopologyHop(hop.fromNodeNum, hop.toNodeNum, hop.snrDb, true, hop.hopIndex)
                    },
                    hasReturnPath = it.hasReturnPath
                )
        }
        val relay = readRelayByte(event.rawHex)
        return TopologyPacketObservation(
            originNodeNum = event.fromNodeNum,
            packetId = event.id.toInt(),
            destinationNodeNum = event.toNodeNum,
            portNum = event.portNum,
            receiverNodeNum = myNodeNum,
            transport = TopologyTransport.BLE,
            gatewayId = myNodeNum?.let { TopologyIds.hex(it) },
            hopStart = event.hopStart,
            hopLimit = event.hopLimit,
            snrDb = event.rxSnr,
            rssiDbm = event.rxRssi,
            relayNodeByte = relay,
            viaMqtt = false,
            receivedAtMs = event.timestampMs,
            traceroute = traceroute,
            isSystemAlert = event.isSystemAlert
        )
    }

    private fun readRelayByte(rawHex: String): Int? {
        val bytes = hexToBytes(rawHex) ?: return null
        val packet = runCatching { FromRadio.ADAPTER.decode(bytes).packet }.getOrNull() ?: return null
        val relay = runCatching { packet.relay_node }.getOrNull() ?: return null
        return relay.takeIf { it != 0 }
    }

    private fun hexToBytes(rawHex: String): ByteArray? {
        val clean = rawHex.trim().replace(" ", "")
        if (clean.length < 4 || clean.length % 2 != 0) return null
        return runCatching {
            ByteArray(clean.length / 2) { i ->
                clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
        }.getOrNull()
    }
}
