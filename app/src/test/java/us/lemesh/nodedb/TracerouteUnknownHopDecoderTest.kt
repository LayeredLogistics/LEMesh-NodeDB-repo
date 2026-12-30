package us.lemesh.nodedb

import okio.ByteString.Companion.toByteString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.meshtastic.proto.Data
import org.meshtastic.proto.FromRadio
import org.meshtastic.proto.MeshPacket
import org.meshtastic.proto.PortNum
import org.meshtastic.proto.RouteDiscovery
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import us.lemesh.nodedb.data.MeshtasticBleParser

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TracerouteUnknownHopDecoderTest {

    private val requester = 0x11111111
    private val relay = 0x22222222
    private val responder = 0x44444444
    private val unknown = -1 // 0xFFFFFFFF

    @Test
    fun unknownForwardHop_keepsPlaceholderAndAlignsSnrToDestination() {
        val trace = decodeReply(
            RouteDiscovery(
                route = listOf(unknown, relay),
                snr_towards = listOf(20, -8, 12) // 5.0, -2.0, 3.0 dB
            )
        )

        assertEquals(3, trace.forwardHops.size)
        assertEquals(requester, trace.forwardHops[0].fromNodeNum)
        assertEquals(unknown, trace.forwardHops[0].toNodeNum)
        assertEquals(5.0f, trace.forwardHops[0].snrDb!!, 0.01f)

        assertEquals(unknown, trace.forwardHops[1].fromNodeNum)
        assertEquals(relay, trace.forwardHops[1].toNodeNum)
        assertEquals(-2.0f, trace.forwardHops[1].snrDb!!, 0.01f)

        assertEquals(relay, trace.forwardHops[2].fromNodeNum)
        assertEquals(responder, trace.forwardHops[2].toNodeNum)
        assertEquals(3.0f, trace.forwardHops[2].snrDb!!, 0.01f)
        assertFalse(trace.hasReturnPath)
        assertTrue(trace.returnHops.isEmpty())
    }

    @Test
    fun unknownReturnHop_keepsIndexAndUnknownSnrSentinel() {
        val trace = decodeReply(
            RouteDiscovery(
                route = listOf(relay),
                snr_towards = listOf(16, 8),
                route_back = listOf(unknown),
                snr_back = listOf(-128, 4)
            )
        )

        assertTrue(trace.hasReturnPath)
        assertEquals(2, trace.returnHops.size)
        assertEquals(responder, trace.returnHops[0].fromNodeNum)
        assertEquals(unknown, trace.returnHops[0].toNodeNum)
        assertNull(trace.returnHops[0].snrDb)
        assertEquals(unknown, trace.returnHops[1].fromNodeNum)
        assertEquals(requester, trace.returnHops[1].toNodeNum)
        assertEquals(1.0f, trace.returnHops[1].snrDb!!, 0.01f)
    }

    @Test
    fun partialRoute_keepsHopsWhenSnrArrayIsShort() {
        val trace = decodeReply(
            RouteDiscovery(
                route = listOf(unknown, relay),
                snr_towards = listOf(24) // only the first link reported SNR
            )
        )

        assertEquals(3, trace.forwardHops.size)
        assertEquals(6.0f, trace.forwardHops[0].snrDb!!, 0.01f)
        assertNull(trace.forwardHops[1].snrDb)
        assertNull(trace.forwardHops[2].snrDb)
        assertEquals(responder, trace.forwardHops[2].toNodeNum)
    }

    @Test
    fun missingReturnLeg_leavesReturnHopsEmpty() {
        val trace = decodeReply(
            RouteDiscovery(
                route = listOf(relay),
                snr_towards = listOf(10, -4),
                route_back = emptyList(),
                snr_back = emptyList()
            )
        )

        assertFalse(trace.hasReturnPath)
        assertTrue(trace.returnHops.isEmpty())
        assertEquals(2, trace.forwardHops.size)
        assertEquals(-1.0f, trace.forwardHops[1].snrDb!!, 0.01f)
    }

    @Test
    fun zeroPlaceholderAndOutOfRangeSnr_areUnknownWithoutShiftingLaterHops() {
        val trace = decodeReply(
            RouteDiscovery(
                route = listOf(0, relay),
                snr_towards = listOf(200, -128, 0)
            )
        )

        assertEquals(3, trace.forwardHops.size)
        assertEquals(0, trace.forwardHops[0].toNodeNum)
        assertNull(trace.forwardHops[0].snrDb)
        assertNull(trace.forwardHops[1].snrDb)
        assertEquals(0.0f, trace.forwardHops[2].snrDb!!, 0.01f)
        assertEquals(responder, trace.forwardHops[2].toNodeNum)
        assertEquals("unknown", MeshtasticBleParser.formatTracerouteNodeLabel(0))
        assertEquals("unknown", MeshtasticBleParser.formatTracerouteNodeLabel(unknown))
    }

    private fun decodeReply(discovery: RouteDiscovery) =
        MeshtasticBleParser.parseFromRadioWithDiagnostics(
            bytes = FromRadio.ADAPTER.encode(
                FromRadio(
                    packet = MeshPacket(
                        id = 9001,
                        from = responder,
                        to = requester,
                        decoded = Data(
                            portnum = PortNum.TRACEROUTE_APP,
                            payload = RouteDiscovery.ADAPTER.encode(discovery).toByteString(),
                            request_id = 9000
                        )
                    )
                )
            ),
            myNodeNum = requester.toLong(),
            nowMs = 1_730_000_100_000L,
            sequenceId = 11L
        ).decodedTraceroute!!
}
