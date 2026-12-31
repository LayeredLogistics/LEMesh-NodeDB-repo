package us.lemesh.nodedb

import okio.ByteString.Companion.toByteString
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.meshtastic.proto.Data
import org.meshtastic.proto.MeshPacket
import org.meshtastic.proto.PortNum
import us.lemesh.nodedb.data.MeshtasticChannelCrypto
import us.lemesh.nodedb.data.MeshtasticPacketDecryptor
import us.lemesh.nodedb.network.DecodedServiceEnvelope
import us.lemesh.nodedb.network.LemEnvelopeDecoder

@RunWith(RobolectricTestRunner::class)
class MeshtasticChannelCryptoTest {

    @Test
    fun defaultOneBytePskExpandsToFirmwareLongFastKey() {
        val expanded = MeshtasticChannelCrypto.expandPsk(byteArrayOf(0x01))
        assertArrayEquals(MeshtasticChannelCrypto.DEFAULT_PSK, expanded)
        assertEquals(16, expanded.size)
    }

    @Test
    fun shortPskIndexTwoBumpsLastDefaultByte() {
        val expanded = MeshtasticChannelCrypto.expandPsk(byteArrayOf(0x02))
        val expected = MeshtasticChannelCrypto.DEFAULT_PSK.copyOf()
        expected[expected.lastIndex] = (expected.last() + 1).toByte()
        assertArrayEquals(expected, expanded)
    }

    @Test
    fun nonceIsPacketIdThenFromNodeLittleEndian() {
        val nonce = MeshtasticChannelCrypto.nonce(0x01020304L, 0xA1B2C3D4L)
        assertArrayEquals(
            byteArrayOf(
                0x04, 0x03, 0x02, 0x01, 0x00, 0x00, 0x00, 0x00,
                0xd4.toByte(), 0xc3.toByte(), 0xb2.toByte(), 0xa1.toByte(),
                0x00, 0x00, 0x00, 0x00
            ),
            nonce
        )
    }

    @Test
    fun knownDefaultKeyTextVectorDecrypts() {
        // TEXT_MESSAGE_APP payload "hi", id=0x01020304, from=0xA1B2C3D4, default LongFast PSK.
        val cipher = hex("2c86a203c911")
        val packet = MeshPacket(
            from = 0xA1B2C3D4.toInt(),
            to = 0xffffffff.toInt(),
            id = 0x01020304,
            channel = MeshtasticChannelCrypto.defaultLongFastKey().hash,
            encrypted = cipher.toByteString()
        )
        val decoded = MeshtasticPacketDecryptor.decryptIfNeeded(packet, emptyList())
        assertNotNull(decoded.decoded)
        assertEquals(PortNum.TEXT_MESSAGE_APP, decoded.decoded!!.portnum)
        assertEquals("hi", decoded.decoded!!.payload.utf8())
    }

    @Test
    fun roundTripAes256AndEnvelopeDecoderFeedsNodeInfo() {
        val psk = ByteArray(32) { (it + 3).toByte() }
        val user = org.meshtastic.proto.User(
            id = "!a1b2c3d4",
            long_name = "Lake Node",
            short_name = "LAKE"
        )
        val data = Data(
            portnum = PortNum.NODEINFO_APP,
            payload = org.meshtastic.proto.User.ADAPTER.encode(user).toByteString()
        )
        val plain = Data.ADAPTER.encode(data)
        val packetId = 77L
        val from = 0xA1B2C3D4L
        val cipher = MeshtasticChannelCrypto.crypt(psk, packetId, from, plain)
        val key = MeshtasticChannelCrypto.ChannelKey(
            index = 1,
            name = "Ops",
            psk = psk,
            hash = MeshtasticChannelCrypto.channelHash("Ops", psk)
        )
        val packet = MeshPacket(
            from = from.toInt(),
            to = 0xffffffff.toInt(),
            id = packetId.toInt(),
            channel = key.hash,
            encrypted = cipher.toByteString()
        )
        val decodedPacket = MeshtasticPacketDecryptor.decryptIfNeeded(packet, listOf(key))
        assertEquals(PortNum.NODEINFO_APP, decodedPacket.decoded!!.portnum)

        val updates = LemEnvelopeDecoder.toLiveUpdates(
            envelope = DecodedServiceEnvelope(decodedPacket, "Ops", "!aabbccdd"),
            myNodeNum = null,
            nowEpochSeconds = 1_700_000_000L
        )
        assertTrue(updates.any { it.longName == "Lake Node" && it.shortName == "LAKE" })
    }

    private fun hex(value: String): ByteArray =
        value.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}
