package us.lemesh.nodedb.data

import org.meshtastic.proto.Data
import org.meshtastic.proto.MeshPacket
import org.meshtastic.proto.PortNum
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Meshtastic channel crypto matching firmware Channels::getKey / CryptoEngine.
 * AES-CTR, AES-128 or AES-256 from expanded PSK length.
 */
object MeshtasticChannelCrypto {
    val DEFAULT_PSK: ByteArray = byteArrayOf(
        0xd4.toByte(), 0xf1.toByte(), 0xbb.toByte(), 0x3a,
        0x20, 0x29, 0x07, 0x59,
        0xf0.toByte(), 0xbc.toByte(), 0xff.toByte(), 0xab.toByte(),
        0xcf.toByte(), 0x4e, 0x69, 0x01
    )

    data class ChannelKey(
        val index: Int,
        val name: String,
        val psk: ByteArray,
        val hash: Int
    )

    fun expandPsk(psk: ByteArray): ByteArray {
        if (psk.isEmpty()) return ByteArray(0)
        if (psk.size == 1) {
            val index = psk[0].toInt() and 0xFF
            if (index == 0) return ByteArray(0)
            val expanded = DEFAULT_PSK.copyOf()
            expanded[expanded.lastIndex] = (expanded.last() + (index - 1)).toByte()
            return expanded
        }
        if (psk.size < 16) return psk.copyOf(16)
        if (psk.size in 17..31) return psk.copyOf(32)
        if (psk.size > 32) return psk.copyOf(32)
        return psk
    }

    fun xorHash(bytes: ByteArray): Int {
        var code = 0
        for (b in bytes) code = code xor (b.toInt() and 0xFF)
        return code
    }

    fun channelHash(name: String, expandedPsk: ByteArray): Int {
        val nameBytes = name.toByteArray(Charsets.UTF_8)
        return xorHash(nameBytes) xor xorHash(expandedPsk)
    }

    fun nonce(packetId: Long, fromNode: Long): ByteArray {
        val buf = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN)
        buf.putLong(packetId)
        buf.putInt((fromNode and 0xFFFFFFFFL).toInt())
        buf.putInt(0)
        return buf.array()
    }

    fun crypt(expandedPsk: ByteArray, packetId: Long, fromNode: Long, input: ByteArray): ByteArray {
        if (expandedPsk.isEmpty() || input.isEmpty()) return input
        require(expandedPsk.size == 16 || expandedPsk.size == 32) {
            "AES key must be 16 or 32 bytes, got ${expandedPsk.size}"
        }
        val cipher = Cipher.getInstance("AES/CTR/NoPadding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(expandedPsk, "AES"),
            IvParameterSpec(nonce(packetId, fromNode))
        )
        return cipher.doFinal(input)
    }

    fun defaultLongFastKey(): ChannelKey {
        val psk = expandPsk(byteArrayOf(0x01))
        return ChannelKey(index = 0, name = "LongFast", psk = psk, hash = channelHash("LongFast", psk))
    }

    fun keysFromRadioChannels(channels: List<RadioChannelProfileItem>): List<ChannelKey> {
        return channels.mapNotNull { item ->
            if (item.role.equals("DISABLED", ignoreCase = true)) return@mapNotNull null
            val raw = runCatching {
                if (item.pskBase64.isBlank()) ByteArray(0)
                else java.util.Base64.getDecoder().decode(item.pskBase64)
            }.getOrDefault(ByteArray(0))
            val expanded = expandPsk(raw)
            val name = item.name.ifBlank { if (item.index == 0) "LongFast" else "" }
            val hashPsk = if (expanded.isEmpty()) expandPsk(byteArrayOf(0x01)) else expanded
            ChannelKey(
                index = item.index,
                name = name,
                psk = expanded,
                hash = channelHash(name.ifBlank { "LongFast" }, hashPsk)
            )
        }
    }
}

object MeshtasticChannelKeyring {
    @Volatile
    var channels: List<MeshtasticChannelCrypto.ChannelKey> = emptyList()

    fun updateFromRadio(channels: List<RadioChannelProfileItem>) {
        this.channels = MeshtasticChannelCrypto.keysFromRadioChannels(channels)
    }
}

object MeshtasticPacketDecryptor {
    fun decryptIfNeeded(
        packet: MeshPacket,
        keys: List<MeshtasticChannelCrypto.ChannelKey> = MeshtasticChannelKeyring.channels
    ): MeshPacket {
        if (packet.decoded != null) return packet
        if (packet.pki_encrypted) return packet
        val encrypted = packet.encrypted?.toByteArray() ?: return packet
        if (encrypted.isEmpty()) return packet

        val packetId = packet.id.toLong() and 0xFFFFFFFFL
        val fromNode = packet.from.toLong() and 0xFFFFFFFFL
        val candidates = candidateKeys(packet.channel, keys)
        for (key in candidates) {
            if (key.psk.isEmpty()) {
                val data = decodeData(encrypted) ?: continue
                return packet.copy(
                    decoded = data,
                    encrypted = null,
                    channel = key.index
                )
            }
            val plain = runCatching {
                MeshtasticChannelCrypto.crypt(key.psk, packetId, fromNode, encrypted)
            }.getOrNull() ?: continue
            val data = decodeData(plain) ?: continue
            return packet.copy(
                decoded = data,
                encrypted = null,
                channel = key.index
            )
        }
        return packet
    }

    private fun candidateKeys(
        packetHash: Int,
        keys: List<MeshtasticChannelCrypto.ChannelKey>
    ): List<MeshtasticChannelCrypto.ChannelKey> {
        val fallback = MeshtasticChannelCrypto.defaultLongFastKey()
        val all = if (keys.isEmpty()) listOf(fallback) else keys + fallback
        val matched = all.filter { it.hash == (packetHash and 0xFF) }
        val rest = all.filterNot { it.hash == (packetHash and 0xFF) }
        return (matched + rest).distinctBy { it.index to it.name to it.psk.contentHashCode() }
    }

    private fun decodeData(bytes: ByteArray): Data? {
        val data = runCatching { Data.ADAPTER.decode(bytes) }.getOrNull() ?: return null
        if (data.portnum == PortNum.UNKNOWN_APP && data.payload.size == 0) return null
        return data
    }
}
