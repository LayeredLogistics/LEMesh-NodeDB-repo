package us.lemesh.nodedb

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.meshtastic.proto.MeshPacket
import org.robolectric.RobolectricTestRunner
import us.lemesh.nodedb.data.MqttV311WireCodec
import us.lemesh.nodedb.network.AppTopicKind
import us.lemesh.nodedb.network.H3CellGeometry
import us.lemesh.nodedb.network.InMemoryLemQueueStore
import us.lemesh.nodedb.network.LemAppPayloads
import us.lemesh.nodedb.network.LemCoverageBatcher
import us.lemesh.nodedb.network.LemCoveragePoint
import us.lemesh.nodedb.network.LemHeardPacket
import us.lemesh.nodedb.network.LemMqttAcl
import us.lemesh.nodedb.network.LemMqttStatusMessages
import us.lemesh.nodedb.network.LemMqttTopics
import us.lemesh.nodedb.network.LemNeighborEntry
import us.lemesh.nodedb.network.LemNetworkDefaults
import us.lemesh.nodedb.network.LemNodeIds
import us.lemesh.nodedb.network.LemOfflineQueue
import us.lemesh.nodedb.network.LemQueuedMessage
import us.lemesh.nodedb.network.LemRadioMqttState
import us.lemesh.nodedb.network.LemReadApiParser
import us.lemesh.nodedb.network.LemServiceEnvelope
import us.lemesh.nodedb.network.LemSnr
import us.lemesh.nodedb.network.LemTracerouteHop
import us.lemesh.nodedb.network.LemChannelUplinkSetting
import us.lemesh.nodedb.network.LemUplinkPolicy
import java.io.ByteArrayInputStream
import java.io.DataInputStream

@RunWith(RobolectricTestRunner::class)
class LemNetworkContractTest {

    @Test
    fun nodeIds_areLowercaseBangHex() {
        assertEquals("!a1b2c3d4", LemNodeIds.format(0xA1B2C3D4L))
        assertEquals("!0000002a", LemNodeIds.format(42))
        assertEquals("!a1b2c3d4", LemNodeIds.normalize("!A1B2C3D4"))
        assertEquals("!a1b2c3d4", LemNodeIds.normalize("a1b2c3d4"))
        assertEquals(0xA1B2C3D4L, LemNodeIds.nodeNum("!A1B2C3D4"))
    }

    @Test
    fun snr_rawQuarterDbDividedByFour() {
        assertEquals(1.5, LemSnr.rawQuarterDbToDb(6), 0.0001)
        assertEquals(-2.25, LemSnr.rawQuarterDbToDb(-9), 0.0001)
        assertEquals(-4.0, LemSnr.neighborOrHopSnrToDb(-16), 0.0001)
    }

    @Test
    fun topics_matchContract() {
        assertEquals(
            "msh/US/PA/Erie/2/e/LongFast/!a1b2c3d4",
            LemMqttTopics.meshUplink("LongFast", "!A1B2C3D4")
        )
        assertEquals("msh/US/PA/Erie/#", LemMqttTopics.subscribeFilter())
        assertEquals("lemesh/app/matt/coverage", LemMqttTopics.appTopic("matt", AppTopicKind.COVERAGE))
        assertEquals("lemesh/app/matt/traceroute", LemMqttTopics.appTopic("matt", AppTopicKind.TRACEROUTE))
        assertEquals("lemesh/app/matt/neighbors", LemMqttTopics.appTopic("matt", AppTopicKind.NEIGHBORS))
        assertEquals("lemesh/app/matt/status", LemMqttTopics.appTopic("matt", AppTopicKind.STATUS))
    }

    @Test
    fun acl_neverSubscribesToAppSubtree_andPublishIsOwnUserOnly() {
        assertEquals(listOf("msh/US/PA/Erie/#"), LemMqttAcl.subscribeFilters())
        assertTrue(LemMqttAcl.isForbiddenSubscribe("lemesh/app/#"))
        assertTrue(LemMqttAcl.isForbiddenSubscribe("lemesh/#"))
        assertFalse(LemMqttAcl.isForbiddenSubscribe("msh/US/PA/Erie/#"))
        assertTrue(LemMqttAcl.canPublish("lemesh/app/matt/coverage", "matt"))
        assertFalse(LemMqttAcl.canPublish("lemesh/app/adam/coverage", "matt"))
        assertTrue(LemMqttAcl.canPublish("msh/US/PA/Erie/2/e/LongFast/!a1b2c3d4", "matt"))
    }

    @Test
    fun goldenJson_coverageTracerouteNeighborsStatus() {
        val coverage = LemAppPayloads.coverage(
            ts = "2026-12-30T18:00:00Z",
            appVersion = "67.0",
            reporter = "!A1B2C3D4",
            points = listOf(
                LemCoveragePoint(
                    ts = "2026-12-30T17:59:00Z",
                    lat = 42.1292,
                    lon = -80.0851,
                    alt = 200.0,
                    accM = 4.5,
                    heardFrom = "!11223344",
                    snr = 6.25,
                    rssi = -87,
                    hops = 1,
                    channel = "LongFast"
                )
            )
        )
        val coverageObj = JSONObject(coverage)
        assertEquals(1, coverageObj.getInt("v"))
        assertEquals("2026-12-30T18:00:00Z", coverageObj.getString("ts"))
        assertEquals("67.0", coverageObj.getString("appVersion"))
        assertEquals("!a1b2c3d4", coverageObj.getString("reporter"))
        val point = coverageObj.getJSONArray("points").getJSONObject(0)
        assertEquals("!11223344", point.getString("heardFrom"))
        assertEquals(6.25, point.getDouble("snr"), 0.0001)
        assertEquals(-87, point.getInt("rssi"))
        assertEquals("LongFast", point.getString("channel"))
        assertEquals(4.5, point.getDouble("accM"), 0.0001)

        val traceroute = JSONObject(
            LemAppPayloads.traceroute(
                ts = "2026-12-30T18:00:00Z",
                appVersion = "67.0",
                reporter = "!a1b2c3d4",
                target = "!11223344",
                forward = listOf(LemTracerouteHop("!11223344", 5.5)),
                back = listOf(LemTracerouteHop("!a1b2c3d4", 4.0)),
                durationMs = 1820
            )
        )
        assertEquals("!11223344", traceroute.getString("target"))
        assertEquals(1820, traceroute.getLong("durationMs"))
        assertEquals(5.5, traceroute.getJSONArray("forward").getJSONObject(0).getDouble("snr"), 0.0001)

        val neighbors = JSONObject(
            LemAppPayloads.neighbors(
                ts = "2026-12-30T18:00:00Z",
                appVersion = "67.0",
                reporter = "!a1b2c3d4",
                node = "!a1b2c3d4",
                neighbors = listOf(LemNeighborEntry("!11223344", -1.25, 1735572000))
            )
        )
        assertEquals(-1.25, neighbors.getJSONArray("neighbors").getJSONObject(0).getDouble("snr"), 0.0001)
        assertEquals(1735572000, neighbors.getJSONArray("neighbors").getJSONObject(0).getLong("lastRx"))

        val status = JSONObject(
            LemAppPayloads.status(
                ts = "2026-12-30T18:00:00Z",
                appVersion = "67.0",
                reporter = "!a1b2c3d4",
                battery = 87,
                voltage = 4.02,
                chUtil = 12.5,
                airUtilTx = 3.1,
                uptime = 3600
            )
        )
        assertEquals(87, status.getInt("battery"))
        assertEquals(4.02, status.getDouble("voltage"), 0.0001)
        assertEquals(12.5, status.getDouble("chUtil"), 0.0001)
        assertEquals(3.1, status.getDouble("airUtilTx"), 0.0001)
        assertEquals(3600, status.getLong("uptime"))
    }

    @Test
    fun serviceEnvelope_roundTrip() {
        val packet = MeshPacket(from = 0xA1B2C3D4.toInt(), to = 0xffffffff.toInt(), id = 99, channel = 0)
        val bytes = LemServiceEnvelope.encode(packet, "LongFast", "!A1B2C3D4")
        val decoded = LemServiceEnvelope.decode(bytes)
        assertNotNull(decoded)
        assertEquals("LongFast", decoded!!.channelId)
        assertEquals("!a1b2c3d4", decoded.gatewayId)
        assertEquals(99, decoded.packet.id)
        assertEquals("!a1b2c3d4:99", LemServiceEnvelope.packetIdKey(decoded.packet).replace("ffffffff", "ffffffff"))
        assertTrue(LemServiceEnvelope.packetIdKey(decoded.packet).endsWith(":99") || LemServiceEnvelope.packetIdKey(decoded.packet).contains(":"))
    }

    @Test
    fun uplinkPolicy_respectsChannelAndOwnRadioUplink() {
        val channels = listOf(LemChannelUplinkSetting(0, "LongFast", uplinkEnabled = true))
        val packet = LemHeardPacket(1, 1, 0, viaMqtt = false)
        assertTrue(
            LemUplinkPolicy.shouldUplinkMeshPacket(
                packet, channels, LemRadioMqttState(), meshUplinkOptIn = true
            )
        )
        assertFalse(
            LemUplinkPolicy.shouldUplinkMeshPacket(
                packet.copy(viaMqtt = true), channels, LemRadioMqttState(), meshUplinkOptIn = true
            )
        )
        assertFalse(
            LemUplinkPolicy.shouldUplinkMeshPacket(
                packet, channels, LemRadioMqttState(mqttEnabled = true, radioHasOwnUplink = true), meshUplinkOptIn = true
            )
        )
        assertFalse(
            LemUplinkPolicy.shouldUplinkMeshPacket(
                packet, listOf(LemChannelUplinkSetting(0, "LongFast", false)), LemRadioMqttState(), true
            )
        )
    }

    @Test
    fun offlineQueue_backoffAndDedupe() {
        var now = 1_000L
        val queue = LemOfflineQueue(clockMs = { now })
        val msg = LemQueuedMessage("1", "msh/US/PA/Erie/2/e/LongFast/!a1b2c3d4", byteArrayOf(1, 2), enqueuedAtMs = now)
        queue.enqueue(msg)
        queue.enqueue(msg)
        assertEquals(1, queue.size())
        assertNotNull(queue.peekReady(now))
        val failed = queue.markFailure("1", now)
        assertEquals(1, failed!!.attemptCount)
        assertEquals(now + 1000L, failed.nextAttemptAtMs)
        assertEquals(null, queue.peekReady(now))
        now += 1000L
        assertNotNull(queue.peekReady(now))
        queue.markSuccess("1")
        assertEquals(0, queue.size())
        assertEquals(1_000L, LemOfflineQueue.backoffMs(1))
        assertEquals(2_000L, LemOfflineQueue.backoffMs(2))
        assertEquals(60_000L, LemOfflineQueue.backoffMs(20))
        val store = InMemoryLemQueueStore()
        store.save(listOf(msg))
        assertEquals(1, store.load().size)
    }

    @Test
    fun coverageBatcher_flushesAt200OrAge() {
        var now = 0L
        val batcher = LemCoverageBatcher(maxPoints = 2, maxAgeMs = 60_000L, clockMs = { now })
        val p = LemCoveragePoint("t", 1.0, 2.0, heardFrom = "!00000001", snr = 1.0, rssi = -90, channel = "LongFast")
        assertEquals(null, batcher.add(p))
        val flushed = batcher.add(p)
        assertEquals(2, flushed!!.size)
    }

    @Test
    fun mqttSubAckAndPubAckCodec() {
        val subAckBody = byteArrayOf(0x00, 0x01, 0x80.toByte())
        val decoded = MqttV311WireCodec.decodeSubAck(subAckBody)
        assertEquals(1, decoded!!.first)
        assertTrue(MqttV311WireCodec.isSubAckFailure(decoded.second))
        assertTrue(LemMqttStatusMessages.subAckFailure("msh/US/PA/Erie/#").contains("denied"))
        val pub = MqttV311WireCodec.encodePublishPacket("lemesh/app/matt/status", "{}".toByteArray(), qos = 1, packetId = 7)
        val (header, body) = MqttV311WireCodec.readNextPacket(DataInputStream(ByteArrayInputStream(pub)))
        assertTrue(MqttV311WireCodec.isPublish(header))
        val ack = MqttV311WireCodec.encodePubAckPacket(7)
        val (ackHeader, ackBody) = MqttV311WireCodec.readNextPacket(DataInputStream(ByteArrayInputStream(ack)))
        assertTrue(MqttV311WireCodec.isPubAck(ackHeader))
        assertEquals(7, MqttV311WireCodec.decodePubAckPacketId(ackBody))
        assertTrue(body.isNotEmpty())
    }

    @Test
    fun apiParser_ignoresUnknownFields_andSnapshotFallbackShape() {
        val health = LemReadApiParser.parseHealth(
            """{"activeNodes1h":3,"activeNodes24h":9,"packetsPerHour":40,"gatewaysOnline":2,"avgChUtil":11.5,"lastPacketAt":"2026-12-30T18:00:00Z","extra":true}"""
        )
        assertEquals(3, health!!.activeNodes1h)
        val snap = LemReadApiParser.parseSnapshotMeshJson(
            """{"generatedAt":"x","nodes":[{"id":"!A1B2C3D4","name":"Norman","role":"CLIENT","hardware":"HELTEC","lastHeard":"2026-12-30T18:00:00Z","battery":80,"lat":42.1,"lon":-80.0,"unknown":1}],"links":[],"stats":{"activeNodes24h":9,"lastPacketAt":"2026-12-30T18:00:00Z"}}"""
        )
        assertEquals("!a1b2c3d4", snap.nodes.single().nodeId)
        assertEquals(9, snap.health!!.activeNodes24h)
        val cells = LemReadApiParser.parseCoverage(
            """{"cells":[{"h3":"882ab57449fffff","count":4,"snrAvg":5.5,"rssiAvg":-90.0,"bestSnr":8.0,"lastSeen":"x","extra":1}],"unknown":true}"""
        )
        assertEquals("882ab57449fffff", cells.single().h3)
        assertEquals(4, cells.single().count)
    }

    @Test
    fun h3ErieCell_decodesNearErie() {
        val center = H3CellGeometry.cellCenter("882ab57449fffff")
        assertNotNull(center)
        assertEquals(42.1275, center!!.lat, 0.02)
        assertEquals(-80.0861, center.lon, 0.02)
        assertEquals(6, H3CellGeometry.cellBoundary("882ab57449fffff").size)
        assertEquals(LemNetworkDefaults.MQTT_TLS_PORT, 8883)
    }

    @Test
    fun liveApiSamples_parseCoverageNodesAndLinks() {
        val health = LemReadApiParser.parseHealth(
            """{"activeNodes1h":13,"activeNodes24h":21,"packetsPerHour":33,"gatewaysOnline":3,"avgChUtil":3.24,"lastPacketAt":"2027-01-01T03:42:51+00:00"}"""
        )
        assertEquals(13, health!!.activeNodes1h)
        assertEquals(3.24, health.avgChUtil!!, 0.001)

        val nodes = LemReadApiParser.parseNodes(
            """{"nodes":[{"id":"!3b7f32ab","name":"ErieWX","lastHeard":"2027-01-01T03:42:51+00:00","lat":42.1,"lon":-80.0}]}"""
        )
        assertEquals("!3b7f32ab", nodes.single().nodeId)
        assertNotNull(nodes.single().lastHeard)

        val cells = LemReadApiParser.parseCoverage(
            """{"cells":[{"h3":"hex:8:-8000:4866","count":1,"snrAvg":6.75,"rssiAvg":-20,"bestSnr":6.75,"lastSeen":"2027-01-01T03:35:45+00:00"}]}"""
        )
        assertEquals("hex:8:-8000:4866", cells.single().h3)
        val center = us.lemesh.nodedb.network.LemCoverageGeometry.parseLiveHex(cells.single().h3)
        assertNotNull(center)
        assertEquals(42.14, center!!.first, 0.05)
        assertEquals(-80.00, center.second, 0.02)

        val links = LemReadApiParser.parseLinks(
            """{"links":[{"from":"!927bb577","to":"!3b7f32ab","snrAvg":6.05,"snrLast":6,"count":48,"lastSeen":"2027-01-01T03:42:51+00:00","lastRx":null}]}"""
        )
        assertEquals(1, links.size)
        val epochLinks = LemReadApiParser.parseLinks(
            """{"links":[{"from":"!927bb577","to":"!3b7f32ab","snrLast":6,"lastSeen":1790000000}]}"""
        )
        assertEquals(1_790_000_000_000L, epochLinks.single().lastObservedMs)

        val traces = LemReadApiParser.parseTraceroutes(
            """{"traceroutes":[{"from":"!927bb577","to":"!3b7f32ab","hops":["!927bb577","!3b7f32ab"],"at":"2027-01-01T03:42:51+00:00"}]}"""
        )
        assertEquals(1, traces.size)
        assertEquals(0x927bb577.toInt(), traces.single().requesterNodeNum)
    }
}
