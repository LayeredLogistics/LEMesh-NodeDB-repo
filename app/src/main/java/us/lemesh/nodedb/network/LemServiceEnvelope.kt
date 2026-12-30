package us.lemesh.nodedb.network

import org.meshtastic.proto.MeshPacket
import org.meshtastic.proto.ServiceEnvelope

data class DecodedServiceEnvelope(
    val packet: MeshPacket,
    val channelId: String,
    val gatewayId: String
)

object LemServiceEnvelope {
    fun encode(
        packet: MeshPacket,
        channelId: String,
        gatewayId: String
    ): ByteArray {
        val gateway = LemNodeIds.normalize(gatewayId) ?: gatewayId
        val envelope = ServiceEnvelope(
            packet = packet,
            channel_id = LemMqttTopics.sanitizeChannel(channelId),
            gateway_id = gateway
        )
        return ServiceEnvelope.ADAPTER.encode(envelope)
    }

    fun decode(bytes: ByteArray): DecodedServiceEnvelope? {
        if (bytes.isEmpty()) return null
        val envelope = runCatching { ServiceEnvelope.ADAPTER.decode(bytes) }.getOrNull() ?: return null
        val packet = envelope.packet ?: return null
        return DecodedServiceEnvelope(
            packet = packet,
            channelId = envelope.channel_id,
            gatewayId = envelope.gateway_id
        )
    }

    fun packetIdKey(packet: MeshPacket): String {
        val from = LemNodeIds.format(packet.from.toLong() and 0xFFFFFFFFL)
        val id = packet.id.toLong() and 0xFFFFFFFFL
        return "$from:$id"
    }
}
