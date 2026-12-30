package us.lemesh.nodedb.network

data class LemChannelUplinkSetting(
    val index: Int,
    val name: String,
    val uplinkEnabled: Boolean
)

data class LemRadioMqttState(
    val mqttEnabled: Boolean = false,
    val proxyToClientEnabled: Boolean = false,
    val radioHasOwnUplink: Boolean = false
)

data class LemHeardPacket(
    val packetId: Int,
    val fromNodeNum: Long,
    val channelIndex: Int,
    val viaMqtt: Boolean,
    val encryptedOrDecoded: Boolean = true
)

/**
 * Stock Meshtastic uplink rules:
 * - only channels with uplink enabled
 * - skip packets already tagged via MQTT
 * - skip if the node itself is already uplinking (MQTT enabled, not proxy-to-client)
 */
object LemUplinkPolicy {
    fun shouldUplinkMeshPacket(
        packet: LemHeardPacket,
        channels: List<LemChannelUplinkSetting>,
        radioMqtt: LemRadioMqttState,
        meshUplinkOptIn: Boolean
    ): Boolean {
        if (!meshUplinkOptIn) return false
        if (packet.viaMqtt) return false
        if (radioMqtt.radioHasOwnUplink && !radioMqtt.proxyToClientEnabled) return false
        val channel = channels.firstOrNull { it.index == packet.channelIndex }
            ?: channels.firstOrNull { it.index == 0 }
        return channel?.uplinkEnabled == true
    }

    fun channelNameForPacket(
        channelIndex: Int,
        channels: List<LemChannelUplinkSetting>,
        fallback: String = LemNetworkDefaults.DEFAULT_CHANNEL_NAME
    ): String {
        val named = channels.firstOrNull { it.index == channelIndex }?.name?.trim().orEmpty()
        if (named.isNotEmpty()) return named
        val primary = channels.firstOrNull { it.index == 0 }?.name?.trim().orEmpty()
        return primary.ifBlank { fallback }
    }

    fun radioHasOwnUplink(mqttEnabled: Boolean, proxyToClientEnabled: Boolean, address: String?): Boolean {
        if (!mqttEnabled) return false
        if (proxyToClientEnabled) return false
        // If MQTT is enabled on the radio and it is not asking the phone to proxy,
        // the node publishes itself when it has a broker address or Wi-Fi/ethernet.
        return !address.isNullOrBlank() || mqttEnabled
    }
}
