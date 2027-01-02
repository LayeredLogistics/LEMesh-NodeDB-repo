package us.lemesh.nodedb

import android.app.Activity
import android.graphics.Insets
import android.graphics.Rect
import android.view.DisplayCutout
import android.view.View
import android.view.WindowInsets
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import okio.ByteString.Companion.toByteString
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.meshtastic.proto.Data
import org.meshtastic.proto.DeviceMetrics as ProtoDeviceMetrics
import org.meshtastic.proto.FromRadio
import org.meshtastic.proto.HardwareModel
import org.meshtastic.proto.LocalStats
import org.meshtastic.proto.MeshPacket
import org.meshtastic.proto.NodeInfo
import org.meshtastic.proto.PortNum
import org.meshtastic.proto.Position
import org.meshtastic.proto.RouteDiscovery
import org.meshtastic.proto.Telemetry
import org.meshtastic.proto.User
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import us.lemesh.nodedb.data.BleConnectionStatus
import us.lemesh.nodedb.data.BleSyncUiState
import us.lemesh.nodedb.data.FirmwareLogLevel
import us.lemesh.nodedb.data.FirmwareLogLine
import us.lemesh.nodedb.data.LivePacketEvent
import us.lemesh.nodedb.data.LiveSyncStatus
import us.lemesh.nodedb.data.LiveSyncUiState
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.MeshtasticBleParser
import us.lemesh.nodedb.data.MeshtasticBleRepository
import us.lemesh.nodedb.data.PacketTickerStore
import us.lemesh.nodedb.ui.BridgeUiState
import us.lemesh.nodedb.ui.MeshRfWorkspaceScreen
import us.lemesh.nodedb.ui.NodeMapUiState
import us.lemesh.nodedb.ui.PacketFirehoseSheet
import us.lemesh.nodedb.ui.TopBleFirehoseTicker
import us.lemesh.nodedb.ui.ViewshedUiState
import us.lemesh.nodedb.ui.formatTopTickerPacketLine
import us.lemesh.nodedb.ui.state.MapViewportState
import us.lemesh.nodedb.ui.state.WorkspaceMode
import us.lemesh.nodedb.ui.theme.LEMeshTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TopBleFirehoseTickerAndSheetTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleNode(
        num: Long,
        id: String,
        shortName: String,
        longName: String
    ): MeshNode = MeshNode(
        num = num,
        id = id,
        longName = longName,
        shortName = shortName,
        hwModel = "HELTEC_V3",
        role = "ROUTER",
        latitude = 42.1292,
        longitude = -80.0851,
        altitude = 230,
        hopsAway = 0,
        viaMqtt = false,
        isFavorite = true,
        isSelf = false,
        snr = 7.5,
        rssi = -84,
        lastHeard = 1_750_000_000L,
        deviceMetrics = null,
        environmentMetrics = null,
        rawJson = "{}"
    )

    private fun dispatchCutoutAndStatusInsets(
        rootView: View,
        statusBarTopPx: Int,
        cutoutTopPx: Int
    ) {
        val context = rootView.context
        if (context is Activity) {
            WindowCompat.setDecorFitsSystemWindows(context.window, false)
        }
        val safeInsets = Insets.of(0, cutoutTopPx, 0, 0)
        val topRect = Rect(460, 0, 560, cutoutTopPx)
        val displayCutout = DisplayCutout(safeInsets, null, topRect, null, null)
        val insets = WindowInsets.Builder()
            .setInsets(WindowInsets.Type.statusBars(), Insets.of(0, statusBarTopPx, 0, 0))
            .setInsets(WindowInsets.Type.navigationBars(), Insets.of(0, 0, 0, 48))
            .setInsets(WindowInsets.Type.displayCutout(), safeInsets)
            .setDisplayCutout(displayCutout)
            .build()
        rootView.dispatchApplyWindowInsets(insets)
    }

    @Test
    fun ringBufferMaxCapacityIs250() {
        assertEquals(250, MeshtasticBleRepository.MAX_FIREHOSE_EVENTS)
    }

    @Test
    @Config(qualifiers = "w412dp-h820dp")
    fun workspaceTopBleFirehoseTickerSitsBelowCutoutAboveCommandBarAndOpensSheet() {
        val nowMs = System.currentTimeMillis()
        val peerNode = sampleNode(0x11223344L, "!11223344", "EERIE", "Erie Ridge")
        val destNode = sampleNode(0x22334455L, "!22334455", "BASE", "Base Gateway")
        val telemBytes = Telemetry.ADAPTER.encode(
            Telemetry(
                device_metrics = ProtoDeviceMetrics(
                    battery_level = 92,
                    voltage = 4.12f,
                    channel_utilization = 14.2f
                )
            )
        )
        val telemFrame = FromRadio.ADAPTER.encode(
            FromRadio(
                packet = MeshPacket(
                    from = 0x11223344,
                    to = 0x22334455,
                    decoded = Data(portnum = PortNum.TELEMETRY_APP, payload = telemBytes.toByteString()),
                    rx_snr = 8.5f,
                    rx_rssi = -79,
                    hop_start = 3,
                    hop_limit = 3
                )
            )
        )
        val pkt = MeshtasticBleParser.parseFromRadioWithDiagnostics(
            bytes = telemFrame,
            nowMs = nowMs - 500L,
            sequenceId = 101L,
            nodeNameResolver = { num ->
                when (num) {
                    0x11223344L -> "EERIE"
                    0x22334455L -> "BASE"
                    else -> null
                }
            }
        ).packetEvent!!

        var capturedView: View? = null
        PacketTickerStore(ApplicationProvider.getApplicationContext()).setEnabled(true)
        composeRule.setContent {
            capturedView = LocalView.current
            LEMeshTheme {
                Box(modifier = Modifier.size(412.dp, 820.dp)) {
                    MeshRfWorkspaceScreen(
                        activeMode = WorkspaceMode.MESH,
                        viewportState = MapViewportState(),
                        meshState = NodeMapUiState(allNodes = listOf(peerNode, destNode)),
                        viewshedState = ViewshedUiState(),
                        bridgeState = BridgeUiState(),
                        bleSyncState = BleSyncUiState(status = BleConnectionStatus.CONNECTED),
                        packetFirehose = listOf(pkt),
                        lastPacketTimestampMs = pkt.timestampMs,
                        initialTopCardExpanded = false
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val cutoutTopPx = 112
        composeRule.runOnUiThread {
            dispatchCutoutAndStatusInsets(
                rootView = requireNotNull(capturedView).rootView,
                statusBarTopPx = 80,
                cutoutTopPx = cutoutTopPx
            )
        }
        composeRule.waitForIdle()

        val tickerBounds = composeRule.onNodeWithTag("top_ble_firehose_ticker")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        val topCardBounds = composeRule.onNodeWithTag("horizon_radio_status_bar")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        val topRightClusterBounds = composeRule.onNodeWithTag("map_top_right_gis_cluster")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot

        assertTrue(
            "Expected top_ble_firehose_ticker (${tickerBounds.top}) cleanly below cutout ($cutoutTopPx)",
            tickerBounds.top >= cutoutTopPx - 1f
        )
        assertTrue(
            "Expected top_ble_firehose_ticker (${tickerBounds.top}) below radio bar (${topCardBounds.bottom})",
            tickerBounds.top >= topCardBounds.bottom - 2f
        )
        composeRule.onNodeWithTag("map_right_control_stack").assertIsDisplayed()
        assertTrue(
            "Expected map controls (${topRightClusterBounds.top}) to stay on the map below the radio header",
            topRightClusterBounds.top >= topCardBounds.bottom - 1f
        )

        composeRule.onNodeWithTag("top_ticker_count_badge", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("1 pkts").assertIsDisplayed()
        composeRule.onNodeWithTag("top_ticker_packet_stream", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("[EERIE → BASE] TELEM", substring = true).assertIsDisplayed()

        // Tapping the ticker opens PacketFirehoseSheet
        composeRule.onNodeWithTag("top_ble_firehose_ticker").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("packet_firehose_sheet").assertIsDisplayed()
        composeRule.onNodeWithText("Live BLE Packet Firehose").assertIsDisplayed()
        composeRule.onNodeWithText("pkts/min • 1/250 buffered", substring = true).assertIsDisplayed()
    }

    @Test
    fun topBleFirehoseTickerFormatsOfflineAndIncomingPacketTypes() {
        val nowMs = System.currentTimeMillis()
        val srcNode = sampleNode(0x11223344L, "!11223344", "TBEAM", "T-Beam Ridge")
        val dstNode = sampleNode(0x22334455L, "!22334455", "BASE", "Base Station")
        val nodes = listOf(srcNode, dstNode)

        val localStatsBytes = Telemetry.ADAPTER.encode(
            Telemetry(local_stats = LocalStats(noise_floor = -119, num_online_nodes = 14))
        )
        val localStatsEvent = MeshtasticBleParser.parseFromRadioWithDiagnostics(
            bytes = FromRadio.ADAPTER.encode(
                FromRadio(
                    packet = MeshPacket(
                        from = 0x11223344,
                        to = 0xFFFFFFFF.toInt(),
                        decoded = Data(portnum = PortNum.TELEMETRY_APP, payload = localStatsBytes.toByteString())
                    )
                )
            ),
            nowMs = nowMs,
            sequenceId = 1L,
            nodeNameResolver = { "TBEAM" }
        ).packetEvent!!

        val nodeInfoBytes = NodeInfo.ADAPTER.encode(
            NodeInfo(
                num = 0x11223344,
                user = User(short_name = "TBEAM", long_name = "T-Beam Ridge", hw_model = HardwareModel.HELTEC_V3)
            )
        )
        val nodeInfoEvent = MeshtasticBleParser.parseFromRadioWithDiagnostics(
            bytes = FromRadio.ADAPTER.encode(
                FromRadio(
                    packet = MeshPacket(
                        from = 0x11223344,
                        to = 0x22334455,
                        decoded = Data(portnum = PortNum.NODEINFO_APP, payload = nodeInfoBytes.toByteString())
                    )
                )
            ),
            nowMs = nowMs,
            sequenceId = 2L,
            nodeNameResolver = { "TBEAM" }
        ).packetEvent!!

        val formattedStats = formatTopTickerPacketLine(localStatsEvent, nodes)
        assertTrue("Expected LOCAL_STATS format, got: $formattedStats", formattedStats.contains("[TBEAM → ALL] LOCAL_STATS"))
        assertTrue("Expected Noise -119 dBm in $formattedStats", formattedStats.contains("Noise -119"))

        val formattedNodeInfo = formatTopTickerPacketLine(nodeInfoEvent, nodes)
        assertTrue("Expected NODEINFO format, got: $formattedNodeInfo", formattedNodeInfo.contains("[TBEAM → BASE] NODEINFO"))

        var packets by mutableStateOf<List<LivePacketEvent>>(emptyList())
        var bleStatus by mutableStateOf(BleConnectionStatus.OFFLINE)
        var lastPacketTs by mutableStateOf<Long?>(null)

        composeRule.setContent {
            LEMeshTheme {
                Column {
                    TopBleFirehoseTicker(
                        packetFirehose = packets,
                        allNodes = nodes,
                        lastPacketTimestampMs = lastPacketTs,
                        bleSyncState = BleSyncUiState(status = bleStatus),
                        liveSyncState = LiveSyncUiState(status = LiveSyncStatus.OFFLINE),
                        onClick = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Offline").assertIsDisplayed()
        composeRule.onNodeWithText("BLE Offline • Tap to inspect last 100 cached packets").assertIsDisplayed()
        composeRule.onNodeWithText("0 pkts").assertIsDisplayed()

        bleStatus = BleConnectionStatus.CONNECTED
        packets = listOf(localStatsEvent)
        lastPacketTs = nowMs
        composeRule.waitForIdle()

        composeRule.onNodeWithText("LIVE").assertIsDisplayed()
        composeRule.onNodeWithText("1 pkts").assertIsDisplayed()
        composeRule.onNodeWithText("[TBEAM → ALL] LOCAL_STATS", substring = true).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w412dp-h820dp")
    fun packetFirehoseSheetSupportsPauseQueueFilterChipsInlineRawAndNodeInspectorJump() {
        val nowMs = System.currentTimeMillis()
        val srcNode = sampleNode(0x11223344L, "!11223344", "EERIE", "Erie Ridge")
        val dstNode = sampleNode(0x22334455L, "!22334455", "BASE", "Base Relay")
        val nodes = listOf(srcNode, dstNode)

        val traceBytes = RouteDiscovery.ADAPTER.encode(RouteDiscovery(route = listOf(0x33445566)))
        val traceEvent = MeshtasticBleParser.parseFromRadioWithDiagnostics(
            bytes = FromRadio.ADAPTER.encode(
                FromRadio(
                    packet = MeshPacket(
                        from = 0x11223344,
                        to = 0x22334455,
                        decoded = Data(portnum = PortNum.TRACEROUTE_APP, payload = traceBytes.toByteString()),
                        rx_snr = 4.25f,
                        rx_rssi = -91,
                        hop_start = 3,
                        hop_limit = 2
                    )
                )
            ),
            nowMs = nowMs - 2_000L,
            sequenceId = 10L,
            nodeNameResolver = { "EERIE" }
        ).packetEvent!!

        val posBytes = Position.ADAPTER.encode(Position(latitude_i = 421292000, longitude_i = -800851000))
        val posEvent = MeshtasticBleParser.parseFromRadioWithDiagnostics(
            bytes = FromRadio.ADAPTER.encode(
                FromRadio(
                    packet = MeshPacket(
                        from = 0x22334455,
                        to = 0xFFFFFFFF.toInt(),
                        decoded = Data(portnum = PortNum.POSITION_APP, payload = posBytes.toByteString()),
                        rx_snr = 6.5f
                    )
                )
            ),
            nowMs = nowMs - 1_000L,
            sequenceId = 11L,
            nodeNameResolver = { "BASE" }
        ).packetEvent!!

        val textEvent = MeshtasticBleParser.parseFromRadioWithDiagnostics(
            bytes = FromRadio.ADAPTER.encode(
                FromRadio(
                    packet = MeshPacket(
                        from = 0x11223344,
                        to = 0x22334455,
                        decoded = Data(
                            portnum = PortNum.TEXT_MESSAGE_APP,
                            payload = "Check antenna VSWR".toByteArray(Charsets.UTF_8).toByteString()
                        )
                    )
                )
            ),
            nowMs = nowMs,
            sequenceId = 12L,
            nodeNameResolver = { "EERIE" }
        ).packetEvent!!

        var packets by mutableStateOf(listOf(traceEvent, posEvent))
        var cleared = false
        var inspectedNodeFromFeed: MeshNode? = null

        composeRule.setContent {
            LEMeshTheme {
                PacketFirehoseSheet(
                    packetFirehose = packets,
                    firmwareLogs = listOf(
                        FirmwareLogLine(1L, nowMs, source = "Radio", level = FirmwareLogLevel.INFO, message = "RX ok")
                    ),
                    allNodes = nodes,
                    onClearPackets = {
                        cleared = true
                        packets = emptyList()
                    },
                    onClearFirmwareLogs = {},
                    onDismiss = {},
                    onInspectNode = { inspectedNodeFromFeed = it }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("firehose_sheet_title").assertIsDisplayed()
        composeRule.onNodeWithTag("firehose_rate_subtitle").assertIsDisplayed()
        composeRule.onNodeWithTag("firehose_packet_stripe_11", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("→ ALL", substring = true).assertIsDisplayed()

        // Pause freezes displayed packets and tracks queued count on new arrivals
        composeRule.onNodeWithTag("firehose_pause_toggle").performClick()
        composeRule.waitForIdle()
        packets = listOf(traceEvent, posEvent, textEvent)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Paused (+1 queued)", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("firehose_packet_card_12").assertDoesNotExist()

        // Resume shows queued packet
        composeRule.onNodeWithTag("firehose_pause_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("firehose_packet_card_12").assertIsDisplayed()

        // Filter chip RF / Trace filters down to traceroute packet 10
        composeRule.onNodeWithTag("firehose_filter_rf_trace").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("firehose_packet_card_10").assertIsDisplayed()
        composeRule.onNodeWithTag("firehose_packet_stripe_10", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("→ BASE (!22334455)", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("firehose_packet_card_11").assertDoesNotExist()
        composeRule.onNodeWithTag("firehose_packet_card_12").assertDoesNotExist()

        // All chip restores all 3 packets
        composeRule.onNodeWithTag("firehose_filter_all").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("firehose_packet_card_11").assertIsDisplayed()
        composeRule.onNodeWithTag("firehose_packet_card_12").assertIsDisplayed()

        // Text / Admin filter narrows to packet 12
        composeRule.onNodeWithTag("firehose_filter_text_admin").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("firehose_packet_card_12").assertIsDisplayed()
        composeRule.onNodeWithTag("firehose_packet_card_10").assertDoesNotExist()

        // Reset to All and toggle inline Raw Protobuf / Hex panel on card 12
        composeRule.onNodeWithTag("firehose_filter_all").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("firehose_raw_toggle_12").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("firehose_inline_raw_12", useUnmergedTree = true).assertIsDisplayed()

        // Tapping source node callsign pill triggers Node Inspector jump
        composeRule.onNodeWithTag("firehose_inspect_node_12").performClick()
        composeRule.waitForIdle()
        assertEquals("!11223344", inspectedNodeFromFeed?.id)

        // Clear button clears buffered packets
        composeRule.onNodeWithTag("firehose_clear_button").performClick()
        composeRule.waitForIdle()
        assertTrue(cleared)
        assertTrue(packets.isEmpty())
    }
}
