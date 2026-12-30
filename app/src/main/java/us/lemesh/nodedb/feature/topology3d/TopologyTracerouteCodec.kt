package us.lemesh.nodedb.feature.topology3d

import org.meshtastic.proto.FromRadio
import org.meshtastic.proto.MeshPacket
import org.meshtastic.proto.PortNum
import us.lemesh.nodedb.data.MeshtasticWireInspector
import us.lemesh.nodedb.data.RawRouteDiscovery

/**
 * Reconstructs traceroute hops while preserving unknown placeholders so SNR
 * values stay aligned with the hop they were recorded on.
 */
internal object TopologyTracerouteCodec {
    fun decodeFromLiveRawHex(
        rawHex: String,
        myNodeNum: Int?,
        nowMs: Long
    ): TopologyDecodedTrace? {
        val bytes = hexToBytes(rawHex) ?: return null
        val packet = decodeMeshPacket(bytes) ?: return null
        return decodeFromPacket(packet, myNodeNum, nowMs)
    }

    fun decodeFromPacket(
        packet: MeshPacket,
        myNodeNum: Int?,
        nowMs: Long
    ): TopologyDecodedTrace? {
        val decoded = packet.decoded ?: return null
        if (decoded.portnum != PortNum.TRACEROUTE_APP) return null
        val raw = MeshtasticWireInspector.decodeRawRouteDiscovery(decoded.payload.toByteArray())
        return decodeRaw(
            raw = raw,
            packetFrom = packet.from,
            packetTo = packet.to,
            packetId = packet.id,
            requestId = decoded.request_id,
            myNodeNum = myNodeNum,
            nowMs = nowMs
        )
    }

    fun decodeRaw(
        raw: RawRouteDiscovery,
        packetFrom: Int,
        packetTo: Int,
        packetId: Int,
        requestId: Int,
        myNodeNum: Int?,
        nowMs: Long
    ): TopologyDecodedTrace {
        val isReply = requestId != 0
        val resolvedTo = if (isReply && TopologyIds.isUnknown(packetTo) && myNodeNum != null) {
            myNodeNum
        } else {
            packetTo
        }
        val requester = if (isReply) resolvedTo else packetFrom
        val responder = if (isReply) packetFrom else resolvedTo
        val forwardHops = buildHops(
            start = requester,
            intermediates = raw.route,
            end = responder,
            snrs = raw.snrTowards,
            isReturn = false
        )
        val hasReturn = raw.routeBack.isNotEmpty() || raw.snrBack.isNotEmpty()
        val returnHops = if (hasReturn) {
            buildHops(
                start = responder,
                intermediates = raw.routeBack,
                end = requester,
                snrs = raw.snrBack,
                isReturn = true
            )
        } else {
            emptyList()
        }
        val resolvedPacketId = when {
            packetId != 0 -> packetId
            requestId != 0 -> requestId
            else -> 0
        }
        return TopologyDecodedTrace(
            packetId = resolvedPacketId,
            requestId = requestId,
            timestampMs = nowMs,
            requesterNodeNum = requester,
            responderNodeNum = responder,
            isReply = isReply,
            forwardHops = forwardHops,
            returnHops = returnHops,
            hasReturnPath = hasReturn,
            rawRoute = raw.route,
            rawSnrTowards = raw.snrTowards,
            rawRouteBack = raw.routeBack,
            rawSnrBack = raw.snrBack
        )
    }

    fun buildHops(
        start: Int,
        intermediates: List<Int>,
        end: Int,
        snrs: List<Int>,
        isReturn: Boolean
    ): List<TopologyHop> {
        val chain = ArrayList<Int>(intermediates.size + 2)
        chain += start
        chain.addAll(intermediates)
        chain += end
        if (chain.size < 2) return emptyList()
        return (0 until chain.size - 1).map { i ->
            TopologyHop(
                fromNodeNum = chain[i],
                toNodeNum = chain[i + 1],
                snrDb = TopologySnr.decodeQuarterDb(snrs.getOrNull(i)),
                isReturn = isReturn,
                hopIndex = i
            )
        }
    }

    private fun decodeMeshPacket(bytes: ByteArray): MeshPacket? {
        runCatching { FromRadio.ADAPTER.decode(bytes).packet }.getOrNull()?.let { return it }
        return runCatching { MeshPacket.ADAPTER.decode(bytes) }.getOrNull()
    }

    private fun hexToBytes(rawHex: String): ByteArray? {
        val clean = rawHex.trim().replace(" ", "").replace("\n", "")
        if (clean.length < 4 || clean.length % 2 != 0) return null
        return runCatching {
            ByteArray(clean.length / 2) { i ->
                clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
        }.getOrNull()
    }
}
