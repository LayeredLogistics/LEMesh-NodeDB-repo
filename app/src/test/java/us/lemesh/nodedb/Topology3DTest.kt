package us.lemesh.nodedb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import us.lemesh.nodedb.data.RawRouteDiscovery
import us.lemesh.nodedb.feature.topology3d.TopologyDecodedTrace
import us.lemesh.nodedb.feature.topology3d.TopologyDemoCatalog
import us.lemesh.nodedb.feature.topology3d.TopologyEvidence
import us.lemesh.nodedb.feature.topology3d.TopologyHop
import us.lemesh.nodedb.feature.topology3d.TopologyIds
import us.lemesh.nodedb.feature.topology3d.TopologyInference
import us.lemesh.nodedb.feature.topology3d.TopologyJson
import us.lemesh.nodedb.feature.topology3d.TopologyLayerState
import us.lemesh.nodedb.feature.topology3d.TopologyMqttParser
import us.lemesh.nodedb.feature.topology3d.TopologyPacketObservation
import us.lemesh.nodedb.feature.topology3d.TopologyPathResolver
import us.lemesh.nodedb.feature.topology3d.TopologySceneLink
import us.lemesh.nodedb.feature.topology3d.TopologySnr
import us.lemesh.nodedb.feature.topology3d.TopologySnrBand
import us.lemesh.nodedb.feature.topology3d.TopologyTraceSession
import us.lemesh.nodedb.feature.topology3d.TopologyTraceState
import us.lemesh.nodedb.feature.topology3d.TopologyTracerouteCodec
import us.lemesh.nodedb.feature.topology3d.TopologyTransport
import us.lemesh.nodedb.feature.topology3d.TopologyCameraState

@RunWith(RobolectricTestRunner::class)
class Topology3DTest {
    @Test
    fun unknownHopsKeepSnrAlignedWithOriginalIndexes() {
        val requester = 0x11111111
        val unknown = -1
        val dest = 0x33333333
        val raw = RawRouteDiscovery(
            route = listOf(unknown, 0x22222222),
            snrTowards = listOf(20, -128, 8),
            routeBack = emptyList(),
            snrBack = emptyList()
        )
        val decoded = TopologyTracerouteCodec.decodeRaw(
            raw = raw,
            packetFrom = requester,
            packetTo = dest,
            packetId = 9,
            requestId = 0,
            myNodeNum = requester,
            nowMs = 1L
        )
        assertEquals(3, decoded.forwardHops.size)
        assertEquals(5.0f, decoded.forwardHops[0].snrDb)
        assertNull(decoded.forwardHops[1].snrDb)
        assertEquals(2.0f, decoded.forwardHops[2].snrDb)
        assertTrue(decoded.forwardHops[0].unknownTo)
        assertTrue(decoded.hasUnknownHops)
    }

    @Test
    fun unsignedNodeIdsEncodeAsHex() {
        val unsigned = TopologyIds.hex(0xF1234567.toInt())
        assertEquals("!f1234567", unsigned)
        assertEquals(0xF1234567.toInt(), TopologyIds.parseHex(unsigned))
    }

    @Test
    fun snrBandsFollowLongFastMargin() {
        assertEquals(TopologySnrBand.STRONG, TopologySnr.band(-5.0f, "LongFast"))
        assertEquals(TopologySnrBand.FAIR, TopologySnr.band(-10.0f, "LongFast"))
        assertEquals(TopologySnrBand.WEAK, TopologySnr.band(-13.0f, "LongFast"))
        assertEquals(TopologySnrBand.CRITICAL, TopologySnr.band(-16.0f, "LongFast"))
        assertEquals(TopologySnrBand.UNKNOWN, TopologySnr.band(null, "LongFast"))
    }

    @Test
    fun directPacketDrawsMeasuredArc() {
        val obs = TopologyPacketObservation(
            originNodeNum = 2,
            packetId = 7,
            destinationNodeNum = -1,
            portNum = 3,
            receiverNodeNum = 1,
            transport = TopologyTransport.BLE,
            gatewayId = "!00000001",
            hopStart = 3,
            hopLimit = 3,
            snrDb = 6.5f,
            rssiDbm = -90,
            relayNodeByte = null,
            viaMqtt = false,
            receivedAtMs = 10L
        )
        val draw = TopologyPathResolver.resolve(obs, listOf(1, 2))
        assertNotNull(draw)
        assertEquals(TopologyEvidence.MEASURED, draw!!.evidence)
        assertEquals(1, draw.hops.size)
        assertEquals(2, draw.hops[0].fromNodeNum)
        assertEquals(1, draw.hops[0].toNodeNum)
    }

    @Test
    fun multiHopWithoutRelayIsEstimated() {
        val obs = TopologyPacketObservation(
            originNodeNum = 9,
            packetId = 8,
            destinationNodeNum = -1,
            portNum = 67,
            receiverNodeNum = 1,
            transport = TopologyTransport.BLE,
            gatewayId = "!00000001",
            hopStart = 3,
            hopLimit = 1,
            snrDb = 1.0f,
            rssiDbm = -110,
            relayNodeByte = null,
            viaMqtt = false,
            receivedAtMs = 11L
        )
        val draw = TopologyPathResolver.resolve(obs, listOf(1, 9))
        assertEquals(TopologyEvidence.ESTIMATED, draw!!.evidence)
        assertEquals("Estimated", draw.label)
    }

    @Test
    fun mqttParserReadsGatewayAndPacketFields() {
        val json = """
            {"from":17,"to":4294967295,"id":44,"type":"position","hopStart":3,"hopLimit":2,
             "rxSnr":4.5,"rxRssi":-101,"sender":"!aabbccdd","viaMqtt":true}
        """.trimIndent()
        val parsed = TopologyMqttParser.parsePayload(json, "msh/US/2/json/LongFast/!aabbccdd", 50L)
        assertEquals(1, parsed.size)
        assertEquals(17, parsed[0].originNodeNum)
        assertEquals(44, parsed[0].packetId)
        assertEquals(4.5f, parsed[0].snrDb)
        assertEquals(TopologyIds.parseHex("!aabbccdd"), parsed[0].receiverNodeNum)
        assertTrue(parsed[0].viaMqtt)
    }

    @Test
    fun inferenceEstimatesReturnAndCapsConfidenceWhenReturnMissing() {
        val hops = listOf(
            TopologyHop(1, 2, 6f, false, 0),
            TopologyHop(2, 3, 1.2f, false, 1)
        )
        val links = listOf(
            TopologySceneLink(3, 2, 1.0f, TopologyEvidence.MEASURED, 1L, "traceroute"),
            TopologySceneLink(2, 1, 5.5f, TopologyEvidence.MEASURED, 1L, "traceroute")
        )
        val estimated = TopologyInference.estimateReturnPath(hops, links)
        assertTrue(estimated.isNotEmpty())
        val session = TopologyTraceSession(
            key = "1:9",
            requesterNodeNum = 1,
            responderNodeNum = 3,
            requestPacketId = 9,
            state = TopologyTraceState.RETURN_NOT_OBSERVED,
            forwardHops = hops,
            returnHops = emptyList(),
            estimatedReturnHops = estimated,
            diagnosis = null,
            updatedAtMs = 1L
        )
        val diagnosis = TopologyInference.diagnose(session, emptyList(), "LongFast", 1L)
        assertEquals("Low", diagnosis.confidence)
        assertTrue(diagnosis.summary.contains("weak link") || diagnosis.summary.contains("No weak link"))
    }

    @Test
    fun jsonBridgeEncodesNodeIdsAsHex() {
        val json = TopologyJson.initMessage(
            nodes = TopologyDemoCatalog.nodes(),
            links = TopologyDemoCatalog.links(),
            camera = TopologyCameraState(),
            layers = TopologyLayerState(),
            cartoEnabled = false,
            demo = true,
            presentation = false,
            modemPreset = "LongFast",
            unmappedCount = 0
        )
        assertTrue(json.contains("!e41e0001"))
        assertFalse(json.contains("\"id\":-"))
        val trace = TopologyDemoCatalog.traceroute()
        val traceJson = TopologyJson.traceroute(trace, emptyList(), null)
        assertTrue(traceJson.contains("\"forward\""))
        assertTrue(traceJson.contains("\"returned\""))
    }

    @Test
    fun backtestRunsOnDemoTrace() {
        val record = us.lemesh.nodedb.data.TracerouteRecordEntity.fromDecodedTraceroute(
            us.lemesh.nodedb.data.DecodedTraceroute(
                packetId = 42,
                timestampMs = 1L,
                requesterNodeNum = TopologyDemoCatalog.nodes()[0].nodeNum,
                responderNodeNum = TopologyDemoCatalog.nodes()[5].nodeNum,
                forwardHops = TopologyDemoCatalog.traceroute().forwardHops.map {
                    us.lemesh.nodedb.data.TracerouteHopLeg(it.fromNodeNum, it.toNodeNum, it.snrDb, false, it.hopIndex)
                },
                returnHops = TopologyDemoCatalog.traceroute().returnHops.map {
                    us.lemesh.nodedb.data.TracerouteHopLeg(it.fromNodeNum, it.toNodeNum, it.snrDb, true, it.hopIndex)
                },
                hasReturnPath = true
            )
        )
        val report = us.lemesh.nodedb.feature.topology3d.TopologyBacktest.run(listOf(record), TopologyDemoCatalog.links())
        assertTrue(report.compared >= 1)
        assertTrue(report.summary().contains("Backtest"))
    }

    @Test
    fun completeTraceReportsCompleteState() {
        val trace = TopologyDemoCatalog.traceroute()
        assertEquals(TopologyTraceState.COMPLETE, TopologyInference.sessionState(trace, timedOut = false))
        val partial = trace.copy(
            forwardHops = trace.forwardHops.mapIndexed { i, hop ->
                if (i == 1) hop.copy(snrDb = null) else hop
            }
        )
        assertEquals(TopologyTraceState.PARTIAL_MEASUREMENTS, TopologyInference.sessionState(partial, timedOut = false))
    }
}
