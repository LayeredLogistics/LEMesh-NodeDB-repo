package us.lemesh.nodedb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.meshtastic.proto.Data
import org.meshtastic.proto.MeshPacket
import org.meshtastic.proto.PortNum
import org.meshtastic.proto.ToRadio
import org.meshtastic.proto.Waypoint
import us.lemesh.nodedb.data.FirmwareUpdateGuidance
import us.lemesh.nodedb.data.MeshWaypoint
import us.lemesh.nodedb.data.MeshtasticBleParser
import us.lemesh.nodedb.data.MeshtasticSerialFraming

class StockParityRemainingGapsTest {
    @Test
    fun adminMaintenancePacketsCarryExpectedCommands() {
        val shutdown = ToRadio.ADAPTER.decode(MeshtasticBleParser.buildAdminShutdownPacket(0x11))
        val resetConfig = ToRadio.ADAPTER.decode(MeshtasticBleParser.buildAdminFactoryResetConfigPacket(0x11))
        val resetDevice = ToRadio.ADAPTER.decode(MeshtasticBleParser.buildAdminFactoryResetDevicePacket(0x11))
        val nodeDb = ToRadio.ADAPTER.decode(MeshtasticBleParser.buildAdminNodeDbResetPacket(0x11))
        assertEquals(5, admin(shutdown).shutdown_seconds)
        assertEquals(1, admin(resetConfig).factory_reset_config)
        assertEquals(1, admin(resetDevice).factory_reset_device)
        assertEquals(true, admin(nodeDb).nodedb_reset)
    }

    @Test
    fun waypointAndTapbackRoundTrip() {
        val waypoint = Waypoint(
            id = 42,
            latitude_i = 421_000_000,
            longitude_i = -801_000_000,
            expire = 1_900_000_000,
            name = "Ridge",
            description = "Meet here"
        )
        val encoded = MeshtasticBleParser.buildWaypointPacket(waypoint)
        val packet = ToRadio.ADAPTER.decode(encoded).packet!!
        assertEquals(PortNum.WAYPOINT_APP, packet.decoded!!.portnum)
        val decoded = MeshtasticBleParser.decodeWaypoint(packet)
        assertNotNull(decoded)
        assertEquals(42, decoded!!.id)
        assertEquals("Ridge", decoded.name)
        assertEquals(42.1, decoded.latitude!!, 0.0001)

        val tap = ToRadio.ADAPTER.decode(
            MeshtasticBleParser.buildTapbackPacket("👍", replyToPacketId = 99, recipientNodeNum = 7, channelIndex = 1)
        ).packet!!
        assertEquals(99, tap.decoded!!.reply_id)
        assertEquals(1, tap.decoded!!.emoji)
        assertEquals("👍", tap.decoded!!.payload.utf8())
    }

    @Test
    fun incomingReactionIsFlaggedAndWaypointDecodesFromRadio() {
        val reactionPacket = MeshPacket(
            from = 7,
            to = -1,
            id = 5,
            decoded = Data(
                portnum = PortNum.TEXT_MESSAGE_APP,
                payload = okio.ByteString.of(*"❤️".toByteArray()),
                reply_id = 44,
                emoji = 1
            )
        )
        val reaction = MeshtasticBleParser.decodeIncomingTextMessage(reactionPacket)
        assertNotNull(reaction)
        assertTrue(reaction!!.isReaction)
        assertEquals(44L, reaction.replyId)

        val waypointPacket = MeshPacket(
            from = 9,
            id = 8,
            decoded = Data(
                portnum = PortNum.WAYPOINT_APP,
                payload = okio.ByteString.of(
                    *Waypoint.ADAPTER.encode(
                        Waypoint(id = 3, latitude_i = 100_000_000, longitude_i = 200_000_000, name = "Camp")
                    )
                )
            )
        )
        assertEquals("Camp", MeshtasticBleParser.decodeWaypoint(waypointPacket)?.name)
    }

    @Test
    fun serialFramingRoundTripAndExpiry() {
        val payload = byteArrayOf(1, 2, 3, 4)
        val framed = MeshtasticSerialFraming.encode(payload)
        val (frames, rest) = MeshtasticSerialFraming.decodeFrames(framed + byteArrayOf(0x94.toByte()))
        assertEquals(1, frames.size)
        assertTrue(payload.contentEquals(frames[0]))
        assertEquals(1, rest.size)

        val expired = MeshWaypoint(
            id = 1,
            name = "Old",
            description = "",
            latitude = 1.0,
            longitude = 2.0,
            expireEpochSec = 10,
            lockedTo = 0,
            icon = 0,
            fromNodeNum = 1,
            updatedAtMs = 0
        )
        assertTrue(expired.isExpired(nowMs = 20_000))
        assertFalse(expired.copy(expireEpochSec = 0).isExpired(nowMs = 20_000))
        assertTrue(FirmwareUpdateGuidance.guidance("2.6.1").contains("2.6.1"))
        assertTrue(FirmwareUpdateGuidance.WEB_FLASHER_URL.contains("flasher.meshtastic.org"))
    }

    private fun admin(toRadio: ToRadio) =
        org.meshtastic.proto.AdminMessage.ADAPTER.decode(toRadio.packet!!.decoded!!.payload)
}
