package us.lemesh.nodedb

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import okio.ByteString.Companion.toByteString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.meshtastic.proto.Data
import org.meshtastic.proto.FromRadio
import org.meshtastic.proto.MeshPacket
import org.meshtastic.proto.PortNum
import org.meshtastic.proto.RouteDiscovery
import org.meshtastic.proto.ToRadio
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import us.lemesh.nodedb.data.BleConnectionStatus
import us.lemesh.nodedb.data.DecodedTraceroute
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.MeshtasticBleParser
import us.lemesh.nodedb.data.MeshtasticBleRepository
import us.lemesh.nodedb.data.TracerouteHopLeg
import us.lemesh.nodedb.data.TraceroutePathFilter
import us.lemesh.nodedb.ui.ActiveTracerouteBanner
import us.lemesh.nodedb.ui.NodeInspectorBottomSheet
import us.lemesh.nodedb.ui.PacketFirehoseSheet
import us.lemesh.nodedb.ui.resolveTracerouteGeometry
import us.lemesh.nodedb.ui.theme.HorizonTheme
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TracerouteVisualizationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun routeDiscovery_packedAndUnpacked_decodesSnrSentinelAndRequestReplyDirection() {
        val requester = 0x11111111
        val relay1 = 0x22222222
        val relay2 = 0x33333333
        val responder = 0x44444444

        // Packed RouteDiscovery via Wire ADAPTER (proto3 packed fixed32 / int32)
        // Forward hops: requester -> relay1 (+6.5 dB = 26) -> responder (-4.0 dB = -16)
        // Return hops: responder -> relay2 (unknown = -128 -> null) -> requester (+2.0 dB = 8)
        val packedPayload = RouteDiscovery.ADAPTER.encode(
            RouteDiscovery(
                route = listOf(relay1),
                snr_towards = listOf(26, -16),
                route_back = listOf(relay2),
                snr_back = listOf(-128, 8)
            )
        )
        val replyFrame = FromRadio.ADAPTER.encode(
            FromRadio(
                packet = MeshPacket(
                    id = 5001,
                    from = responder,
                    to = requester,
                    decoded = Data(
                        portnum = PortNum.TRACEROUTE_APP,
                        payload = packedPayload.toByteString(),
                        request_id = 4001
                    )
                )
            )
        )

        val names = mapOf(
            requester.toLong() to "SELF",
            relay1.toLong() to "HWT1",
            relay2.toLong() to "HCPR",
            responder.toLong() to "EERIE"
        )
        val diag = MeshtasticBleParser.parseFromRadioWithDiagnostics(
            bytes = replyFrame,
            myNodeNum = requester.toLong(),
            nowMs = 1_730_000_000_000L,
            sequenceId = 7L,
            nodeNameResolver = { names[it] }
        )

        val trace = diag.decodedTraceroute
        assertNotNull(trace)
        trace!!
        assertEquals(requester, trace.requesterNodeNum)
        assertEquals(responder, trace.responderNodeNum)
        assertTrue(trace.hasReturnPath)
        assertEquals(2, trace.forwardHops.size)
        assertEquals(relay1, trace.forwardHops[0].toNodeNum)
        assertEquals(6.5f, trace.forwardHops[0].snrDb!!, 0.01f)
        assertEquals(responder, trace.forwardHops[1].toNodeNum)
        assertEquals(-4.0f, trace.forwardHops[1].snrDb!!, 0.01f)

        assertEquals(2, trace.returnHops.size)
        assertEquals(relay2, trace.returnHops[0].toNodeNum)
        assertNull(trace.returnHops[0].snrDb)
        assertEquals(requester, trace.returnHops[1].toNodeNum)
        assertEquals(2.0f, trace.returnHops[1].snrDb!!, 0.01f)

        val pkt = diag.packetEvent!!
        assertTrue(pkt.decodedSummary.contains("SELF"))
        assertTrue(pkt.decodedSummary.contains("HWT1"))
        assertTrue(pkt.decodedSummary.contains("EERIE"))
        assertTrue(pkt.decodedSummary.contains("+6.5 dB"))
        assertTrue(pkt.wireFieldBreakdown.any { it.contains("Fwd #1:") && it.contains("HWT1") })
        assertTrue(pkt.wireFieldBreakdown.any { it.contains("Ret #1:") && it.contains("? dB") })

        // Unpacked proto payload (wireType 5 fixed32 + wireType 0 two's-complement int32 varint)
        val unpackedBytes = buildUnpackedRouteDiscovery(
            route = listOf(relay1),
            snrTowards = listOf(-16, 12),
            routeBack = emptyList(),
            snrBack = emptyList()
        )
        val requestFrame = FromRadio.ADAPTER.encode(
            FromRadio(
                packet = MeshPacket(
                    id = 5002,
                    from = requester,
                    to = responder,
                    decoded = Data(
                        portnum = PortNum.TRACEROUTE_APP,
                        payload = unpackedBytes.toByteString(),
                        request_id = 0
                    )
                )
            )
        )
        val reqDiag = MeshtasticBleParser.parseFromRadioWithDiagnostics(
            bytes = requestFrame,
            myNodeNum = responder.toLong(),
            nowMs = 1_730_000_005_000L,
            sequenceId = 8L
        )
        val reqTrace = reqDiag.decodedTraceroute!!
        assertFalse(reqTrace.hasReturnPath)
        assertEquals(requester, reqTrace.requesterNodeNum)
        assertEquals(responder, reqTrace.responderNodeNum)
        assertEquals(-4.0f, reqTrace.forwardHops[0].snrDb!!, 0.01f)
        assertEquals(3.0f, reqTrace.forwardHops[1].snrDb!!, 0.01f)
    }

    @Test
    fun buildTracerouteRequestPacket_andRepositorySendAndHistoryCap() = runBlocking {
        val target = 0x99887766.toInt()
        val encoded = MeshtasticBleParser.buildTracerouteRequestPacket(targetNodeNum = target, packetId = 98765)
        val toRadio = ToRadio.ADAPTER.decode(encoded)
        val pkt = toRadio.packet
        assertNotNull(pkt)
        pkt!!
        assertEquals(target, pkt.to)
        assertEquals(0, pkt.channel)
        assertEquals(98765, pkt.id)
        assertEquals(7, pkt.hop_limit)
        assertTrue(pkt.want_ack)
        assertEquals(PortNum.TRACEROUTE_APP, pkt.decoded?.portnum)
        assertEquals(true, pkt.decoded?.want_response)

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val sentPayloads = mutableListOf<ByteArray>()
            val repo = MeshtasticBleRepository(scope = scope)
            repo.setConnectionStatusForTest(BleConnectionStatus.CONNECTED, myNodeNum = 0x11223344L)
            repo.testToRadioSender = { bytes ->
                sentPayloads.add(bytes)
                true
            }

            val sentOk = repo.sendTraceroute(target)
            assertTrue(sentOk)
            assertEquals(1, sentPayloads.size)
            assertEquals(target, repo.pendingTracerouteTargetNum.value)

            // Feed 52 distinct traceroute replies and verify rolling cap of 50 + pending clear
            for (i in 1..52) {
                val frame = FromRadio.ADAPTER.encode(
                    FromRadio(
                        packet = MeshPacket(
                            id = 1000 + i,
                            from = target,
                            to = 0x11223344,
                            decoded = Data(
                                portnum = PortNum.TRACEROUTE_APP,
                                payload = RouteDiscovery.ADAPTER.encode(
                                    RouteDiscovery(
                                        route = listOf(0x55660000 + i),
                                        snr_towards = listOf(20, 16)
                                    )
                                ).toByteString(),
                                request_id = 500 + i
                            )
                        )
                    )
                )
                repo.processIncomingFromRadioBytesForTest(frame, nowMs = 1_730_000_000_000L + i * 1000L)
            }

            assertNull(repo.pendingTracerouteTargetNum.value)
            assertEquals(MeshtasticBleRepository.MAX_TRACEROUTE_HISTORY, repo.traceroutes.value.size)
            assertEquals(1052, repo.traceroutes.value.first().packetId)

            repo.setActiveTraceroute(repo.traceroutes.value.first())
            assertEquals(1052, repo.activeTraceroute.value?.packetId)
            repo.clearActiveTraceroute()
            assertNull(repo.activeTraceroute.value)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun resolveTracerouteGeometry_bridgesMissingGpsRelayAndCollectsWarning() {
        val nodeA = sampleNode(num = 0x11111111L, id = "!11111111", shortName = "SELF", lat = 42.1292, lon = -80.0851, isSelf = true)
        val nodeBNoGps = sampleNode(num = 0x22222222L, id = "!22222222", shortName = "NOGPS", lat = null, lon = null)
        val nodeC = sampleNode(num = 0x33333333L, id = "!33333333", shortName = "REL2", lat = 42.1500, lon = -80.0500)
        val nodeD = sampleNode(num = 0x44444444L, id = "!44444444", shortName = "DEST", lat = 42.1800, lon = -80.0100)

        val trace = DecodedTraceroute(
            packetId = 77,
            timestampMs = 1_730_000_000_000L,
            requesterNodeNum = 0x11111111,
            responderNodeNum = 0x44444444,
            forwardHops = listOf(
                TracerouteHopLeg(0x11111111, 0x22222222, 6.0f, isReturnLeg = false, hopIndex = 0),
                TracerouteHopLeg(0x22222222, 0x33333333, 2.5f, isReturnLeg = false, hopIndex = 1),
                TracerouteHopLeg(0x33333333, 0x44444444, -6.0f, isReturnLeg = false, hopIndex = 2)
            ),
            returnHops = listOf(
                TracerouteHopLeg(0x44444444, 0x11111111, -3.5f, isReturnLeg = true, hopIndex = 0)
            ),
            hasReturnPath = true
        )

        val geometry = resolveTracerouteGeometry(
            traceroute = trace,
            allNodes = listOf(nodeA, nodeBNoGps, nodeC, nodeD),
            selfNode = nodeA
        )

        assertEquals(listOf("!22222222"), geometry.missingGpsRelayIds)
        assertEquals(2, geometry.forwardSegments.size)
        assertTrue(geometry.forwardSegments[0].isBridged)
        assertEquals(0x11111111, geometry.forwardSegments[0].fromNodeNum)
        assertEquals(0x33333333, geometry.forwardSegments[0].toNodeNum)
        assertFalse(geometry.forwardSegments[1].isBridged)
        assertEquals(-6.0f, geometry.forwardSegments[1].snrDb!!, 0.01f)
        assertEquals(1, geometry.returnSegments.size)
        assertEquals(1, geometry.relayBadges.size)
        assertEquals(2, geometry.relayBadges.first().hopNumber)
        assertEquals(1, geometry.unplacedHops.size)
        assertEquals(0x22222222, geometry.unplacedHops.first().nodeNum)
        assertEquals("NOGPS", geometry.unplacedHops.first().callsign)
    }

    @Test
    @Config(qualifiers = "w412dp-h840dp")
    fun firehoseInspectorAndBanner_uiControlsWorkEndToEnd() {
        val nodeSelf = sampleNode(0x11111111L, "!11111111", "SELF", 42.1292, -80.0851, isSelf = true)
        val nodeRelay = sampleNode(0x22222222L, "!22222222", "HCPR", 42.1400, -80.0700)
        val nodeDest = sampleNode(0x44444444L, "!44444444", "EERIE", 42.1600, -80.0400)
        val allNodes = listOf(nodeSelf, nodeRelay, nodeDest)

        val payload = RouteDiscovery.ADAPTER.encode(
            RouteDiscovery(
                route = listOf(0x22222222),
                snr_towards = listOf(26, -16),
                route_back = listOf(0x22222222),
                snr_back = listOf(12, 8)
            )
        )
        val frame = FromRadio.ADAPTER.encode(
            FromRadio(
                packet = MeshPacket(
                    id = 8801,
                    from = 0x44444444,
                    to = 0x11111111,
                    decoded = Data(
                        portnum = PortNum.TRACEROUTE_APP,
                        payload = payload.toByteString(),
                        request_id = 8800
                    )
                )
            )
        )
        val diag = MeshtasticBleParser.parseFromRadioWithDiagnostics(
            bytes = frame,
            myNodeNum = 0x11111111L,
            nowMs = 1_730_000_000_000L,
            sequenceId = 99L,
            nodeNameResolver = { num -> allNodes.firstOrNull { it.num == num }?.shortName }
        )
        val packet = diag.packetEvent!!
        var plottedTrace: DecodedTraceroute? = null
        var isConnected by mutableStateOf(false)
        var isPending by mutableStateOf(false)
        var sentToNode: MeshNode? = null
        var activeFilter by mutableStateOf(TraceroutePathFilter.BOTH)
        var cleared = false
        val trace = diag.decodedTraceroute!!
        var uiStep by mutableStateOf(0)

        composeRule.setContent {
            HorizonTheme {
                when (uiStep) {
                    0 -> PacketFirehoseSheet(
                        packetFirehose = listOf(packet),
                        firmwareLogs = emptyList(),
                        allNodes = allNodes,
                        onClearPackets = {},
                        onClearFirmwareLogs = {},
                        onDismiss = {},
                        onPlotTraceroute = { plottedTrace = it }
                    )
                    1 -> NodeInspectorBottomSheet(
                        node = nodeDest,
                        selfNode = nodeSelf,
                        onDismiss = {},
                        isBleConnected = isConnected,
                        isTraceroutePending = isPending,
                        onSendTraceroute = {
                            sentToNode = it
                            isPending = true
                        }
                    )
                    else -> ActiveTracerouteBanner(
                        traceroute = trace,
                        recentTraceroutes = listOf(trace),
                        allNodes = allNodes,
                        selfNode = nodeSelf,
                        missingGpsRelayIds = listOf("!deadbeef"),
                        pathFilter = activeFilter,
                        onSelectPathFilter = { activeFilter = it },
                        onSelectTraceroute = {},
                        onClear = { cleared = true }
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("firehose_packet_list")
            .performScrollToNode(hasTestTag("firehose_plot_traceroute_99"))
        composeRule.onNodeWithTag("firehose_plot_traceroute_99").assertIsDisplayed().performClick()
        assertEquals(8801, plottedTrace?.packetId)

        // Inspector button states (disconnected vs connected + pending badge)
        uiStep = 1
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inspector_send_traceroute_button").performScrollTo().assertIsDisplayed().assertIsNotEnabled()
        composeRule.runOnUiThread { isConnected = true }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inspector_send_traceroute_button").performScrollTo().assertIsEnabled().performClick()
        composeRule.waitForIdle()
        assertEquals("!44444444", sentToNode?.id)
        composeRule.onNodeWithTag("inspector_traceroute_pending_badge").performScrollTo().assertIsDisplayed()

        // ActiveTracerouteBanner filter toggles, warning, and clear action
        uiStep = 2
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("active_traceroute_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("traceroute_missing_gps_warning").assertIsDisplayed()
        composeRule.onNodeWithTag("traceroute_history_dropdown").assertIsDisplayed()
        composeRule.onNodeWithTag("traceroute_filter_forward").performClick()
        assertEquals(TraceroutePathFilter.FORWARD_ONLY, activeFilter)
        composeRule.onNodeWithTag("traceroute_filter_return").performClick()
        assertEquals(TraceroutePathFilter.RETURN_ONLY, activeFilter)
        composeRule.onNodeWithTag("clear_traceroute_banner_button").performClick()
        assertTrue(cleared)
    }

    private fun buildUnpackedRouteDiscovery(
        route: List<Int>,
        snrTowards: List<Int>,
        routeBack: List<Int>,
        snrBack: List<Int>
    ): ByteArray {
        val out = ByteArrayOutputStream()
        fun writeVarint(value: Long) {
            var v = value
            while (true) {
                if ((v and 0x7FL.inv()) == 0L) {
                    out.write(v.toInt())
                    return
                }
                out.write(((v.toInt() and 0x7F) or 0x80))
                v = v ushr 7
            }
        }
        fun writeFixed32(fieldNumber: Int, value: Int) {
            writeVarint(((fieldNumber shl 3) or 5).toLong())
            out.write(value and 0xFF)
            out.write((value ushr 8) and 0xFF)
            out.write((value ushr 16) and 0xFF)
            out.write((value ushr 24) and 0xFF)
        }
        fun writeSignedVarint(fieldNumber: Int, value: Int) {
            writeVarint(((fieldNumber shl 3) or 0).toLong())
            // Protobuf int32 negative encoding is 10-byte two's-complement 64-bit varint
            writeVarint(value.toLong())
        }
        route.forEach { writeFixed32(1, it) }
        snrTowards.forEach { writeSignedVarint(2, it) }
        routeBack.forEach { writeFixed32(3, it) }
        snrBack.forEach { writeSignedVarint(4, it) }
        return out.toByteArray()
    }

    private fun sampleNode(
        num: Long,
        id: String,
        shortName: String,
        lat: Double?,
        lon: Double?,
        isSelf: Boolean = false
    ): MeshNode = MeshNode(
        id = id,
        num = num,
        longName = shortName,
        shortName = shortName,
        hwModel = "RAK4631",
        role = "ROUTER",
        latitude = lat,
        longitude = lon,
        altitude = 250,
        hopsAway = if (isSelf) 0 else 1,
        viaMqtt = false,
        isFavorite = false,
        isSelf = isSelf,
        snr = 5.0,
        rssi = -85,
        lastHeard = 1_730_000_000L,
        deviceMetrics = null,
        environmentMetrics = null,
        rawJson = "{}"
    )
}
