package us.lemesh.nodedb.network

import us.lemesh.nodedb.data.LiveTelemetryUpdate
import us.lemesh.nodedb.data.MeshtasticBleParser
import us.lemesh.nodedb.data.MeshtasticPacketDecryptor

/**
 * Decodes a network ServiceEnvelope into NodeDB updates tagged as heard via network.
 * Encrypted packets that cannot be decoded still surface the from-node as last-heard.
 */
object LemEnvelopeDecoder {
    fun toLiveUpdates(
        envelope: DecodedServiceEnvelope,
        myNodeNum: Long?,
        nowEpochSeconds: Long = System.currentTimeMillis() / 1000L
    ): List<LiveTelemetryUpdate> {
        val packet = MeshtasticPacketDecryptor.decryptIfNeeded(envelope.packet).copy(via_mqtt = true)
        val parsed = MeshtasticBleParser.parseMeshPacket(
            packet = packet,
            myNodeNum = myNodeNum,
            nowEpochSeconds = nowEpochSeconds
        )
        if (parsed.isNotEmpty()) {
            return parsed.map { it.copy(viaMqtt = true) }
        }
        val fromNum = packet.from.toLong() and 0xFFFFFFFFL
        if (fromNum == 0L) return emptyList()
        return listOf(
            LiveTelemetryUpdate(
                nodeNum = fromNum,
                nodeId = LemNodeIds.format(fromNum),
                viaMqtt = true,
                lastHeard = nowEpochSeconds,
                hopsAway = if (packet.hop_start > 0 && packet.hop_start >= packet.hop_limit) {
                    packet.hop_start - packet.hop_limit
                } else {
                    null
                }
            )
        )
    }
}
