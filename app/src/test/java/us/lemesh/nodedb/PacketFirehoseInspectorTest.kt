package us.lemesh.nodedb

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import okio.ByteString.Companion.toByteString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.meshtastic.proto.Data
import org.meshtastic.proto.FromRadio
import org.meshtastic.proto.HardwareModel
import org.meshtastic.proto.LogRecord
import org.meshtastic.proto.MeshPacket
import org.meshtastic.proto.NodeInfo
import org.meshtastic.proto.PortNum
import org.meshtastic.proto.Position
import org.meshtastic.proto.Routing
import org.meshtastic.proto.Telemetry
import org.meshtastic.proto.DeviceMetrics as ProtoDeviceMetrics
import org.meshtastic.proto.User
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import us.lemesh.nodedb.data.BleConnectionStatus
import us.lemesh.nodedb.data.BleSyncUiState
import us.lemesh.nodedb.data.FirehoseCategory
import us.lemesh.nodedb.data.FirehoseFilterState
import us.lemesh.nodedb.data.FirmwareLogLevel
import us.lemesh.nodedb.data.FirmwareLogLine
import us.lemesh.nodedb.data.HopFilter
import us.lemesh.nodedb.data.LiveSyncStatus
import us.lemesh.nodedb.data.LiveSyncUiState
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.MeshtasticBleParser
import us.lemesh.nodedb.data.MeshtasticBleRepository
import us.lemesh.nodedb.data.MeshtasticWireInspector
import us.lemesh.nodedb.data.ParsedFromRadioEvent
import us.lemesh.nodedb.data.SignalFilter
import us.lemesh.nodedb.ui.LiveNodeTickerBar
import us.lemesh.nodedb.ui.PacketFirehoseSheet
import us.lemesh.nodedb.ui.buildTickerMarqueeText
import us.lemesh.nodedb.ui.theme.LEMeshTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PacketFirehoseInspectorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun wireInspector_capturesRawHexBase64AndIndentedWireTree() {
        val posBytes = Position.ADAPTER.encode(
            Position(latitude_i = 421292000, longitude_i = -800851000, altitude = 215)
        )
        val frameBytes = FromRadio.ADAPTER.encode(
            FromRadio(
                packet = MeshPacket(
                    from = 0x1A2B3C4D,
                    to = 0xFFFFFFFF.toInt(),
                    decoded = Data(portnum = PortNum.POSITION_APP, payload = posBytes.toByteString()),
                    rx_snr = 6.25f,
                    rx_rssi = -84,
                    hop_start = 3,
                    hop_limit = 3
                )
            )
        )

        val result = MeshtasticBleParser.parseFromRadioWithDiagnostics(
            bytes = frameBytes,
            myNodeNum = 0x00000100L,
            nowMs = 1_730_000_000_000L,
            sequenceId = 42L,
            nodeNameResolver = { num -> if (num == 0x1A2B3C4DL) "EERIE" else null }
        )

        val pkt = result.packetEvent
        assertNotNull(pkt)
        pkt!!
        assertEquals(42L, pkt.id)
        assertEquals("EERIE", pkt.fromDisplayName)
        assertEquals("POSITION_APP", pkt.portName)
        assertEquals(3, pkt.portNum)
        assertEquals(6.25f, pkt.rxSnr!!, 0.01f)
        assertEquals(-84, pkt.rxRssi)
        assertEquals(0, pkt.hopsUsed)
        assertFalse(pkt.isRoutingError)
        assertTrue(pkt.rawHex.isNotBlank())
        assertTrue(pkt.rawBase64.isNotBlank())

        val treeJoined = pkt.wireFieldBreakdown.joinToString("\n")
        assertTrue(treeJoined.contains("[Field 2] MeshPacket"))
        assertTrue(treeJoined.contains("[Field 1] from: 0x1a2b3c4d"))
        assertTrue(treeJoined.contains("[Field 8] rx_snr: 6.25"))
        assertTrue(treeJoined.contains("[Field 1] portnum: POSITION_APP (3)"))
    }

    @Test
    fun routingApp_decodesAllErrorCodesAndFlagsNonZeroErrors() {
        val errorCases = mapOf(
            0 to "NONE",
            1 to "NO_ROUTE",
            2 to "GOT_NAK",
            3 to "TIMEOUT",
            4 to "NO_INTERFACE",
            5 to "MAX_RETRANSMIT",
            6 to "NO_CHANNEL",
            7 to "TOO_LARGE",
            8 to "NO_RESPONSE",
            9 to "DUTY_CYCLE_LIMIT",
            32 to "BAD_REQUEST",
            33 to "NOT_AUTHORIZED",
            34 to "PKI_FAILED",
            35 to "PKI_UNKNOWN_PUBKEY",
            36 to "ADMIN_BAD_SESSION_KEY",
            37 to "ADMIN_PUBLIC_KEY_UNAUTHORIZED",
            38 to "RATE_LIMIT_EXCEEDED",
            39 to "PKI_SEND_FAIL_PUBLIC_KEY"
        )

        errorCases.forEach { (code, expectedName) ->
            assertEquals(expectedName, MeshtasticWireInspector.decodeRoutingErrorName(code))
            val routing = Routing.ADAPTER.decode(encodeVarintField(3, code))
            val frame = FromRadio.ADAPTER.encode(
                FromRadio(
                    packet = MeshPacket(
                        from = 0x12345678,
                        to = 0x1A2B3C4D,
                        decoded = Data(
                            portnum = PortNum.ROUTING_APP,
                            payload = encodeVarintField(3, code).toByteString()
                        )
                    )
                )
            )
            val diag = MeshtasticBleParser.parseFromRadioWithDiagnostics(frame, sequenceId = code.toLong() + 1)
            val pkt = diag.packetEvent!!
            assertEquals("ROUTING_APP", pkt.portName)
            assertEquals(expectedName, pkt.routingErrorName)
            if (code == 0) {
                assertFalse(pkt.isRoutingError)
            } else {
                assertTrue("Expected error flag for $expectedName", pkt.isRoutingError)
                assertTrue(pkt.decodedSummary.contains(expectedName))
            }
            assertNotNull(routing)
        }
    }

    @Test
    fun logRecord_fromRadioField6AndLogRadioCharacteristicDecodeAccurately() {
        val logFrame = FromRadio.ADAPTER.encode(
            FromRadio(
                log_record = LogRecord(
                    message = "LoRa TX duty cycle warning",
                    time = 12345,
                    source = "Radio",
                    level = LogRecord.Level.WARNING
                )
            )
        )
        val diag = MeshtasticBleParser.parseFromRadioWithDiagnostics(logFrame, nowMs = 1_730_000_000_000L, sequenceId = 7L)
        assertTrue(diag.event is ParsedFromRadioEvent.LogRecordEvent)
        val log = diag.firmwareLog!!
        assertEquals(FirmwareLogLevel.WARN, log.level)
        assertEquals("Radio", log.source)
        assertEquals("LoRa TX duty cycle warning", log.message)

        val rawTextLog = MeshtasticWireInspector.decodeLogRecord(
            bytes = "ERROR | 01:12:05 [Mesh] PKI verify failed".toByteArray(Charsets.UTF_8),
            timestampMs = 1_730_000_001_000L,
            sequenceId = 8L,
            fromLogRadioChar = true
        )!!
        assertEquals(FirmwareLogLevel.ERROR, rawTextLog.level)
        assertEquals("Mesh", rawTextLog.source)
        assertTrue(rawTextLog.message.contains("PKI verify failed"))

        assertEquals(
            "5a3d6e49-06e6-4423-9944-e9de8cdf9547",
            MeshtasticBleRepository.LOGRADIO_CHAR_UUID.toString().lowercase()
        )
        assertEquals(
            "6c6fd238-78fa-436b-aacf-15c5be1ef2e2",
            MeshtasticBleRepository.LOGRADIO_LEGACY_CHAR_UUID.toString().lowercase()
        )
    }

    @Test
    fun bleRepository_capsRingBuffersAndResolvesNodeNames() {
        val repo = MeshtasticBleRepository(context = null)

        // Populate node name via NodeInfo record
        val nodeInfoBytes = FromRadio.ADAPTER.encode(
            FromRadio(
                node_info = NodeInfo(
                    num = 0x11223344,
                    user = User(
                        id = "!11223344",
                        long_name = "Erie Lighthouse",
                        short_name = "EERIE",
                        hw_model = HardwareModel.HELTEC_V3
                    ),
                    snr = 6.5f
                )
            )
        )
        repo.processIncomingFromRadioBytesForTest(nodeInfoBytes, nowMs = 1_000L)

        // Feed 510 POSITION packets -> ring buffer stays at 500
        val posPayload = Position.ADAPTER.encode(Position(latitude_i = 421292000, longitude_i = -800851000))
        val posFrame = FromRadio.ADAPTER.encode(
            FromRadio(
                packet = MeshPacket(
                    from = 0x11223344,
                    decoded = Data(portnum = PortNum.POSITION_APP, payload = posPayload.toByteString()),
                    rx_snr = 6.5f
                )
            )
        )
        for (i in 1..510) {
            repo.processIncomingFromRadioBytesForTest(posFrame, nowMs = 2_000L + i)
        }
        assertEquals(MeshtasticBleRepository.MAX_FIREHOSE_EVENTS, repo.packetFirehose.value.size)
        assertEquals("EERIE", repo.packetFirehose.value.last().fromDisplayName)
        assertEquals(2_510L, repo.lastPacketTimestampMs.value)

        // Feed 310 firmware logs -> ring buffer stays at 300
        for (i in 1..310) {
            repo.processIncomingLogRadioBytesForTest(
                bytes = "INFO | line $i".toByteArray(Charsets.UTF_8),
                nowMs = 3_000L + i
            )
        }
        assertEquals(MeshtasticBleRepository.MAX_FIRMWARE_LOG_LINES, repo.firmwareLogs.value.size)

        repo.clearPacketFirehose()
        repo.clearFirmwareLogs()
        assertTrue(repo.packetFirehose.value.isEmpty())
        assertTrue(repo.firmwareLogs.value.isEmpty())
    }

    @Test
    fun tickerBar_buildsMarqueeRendersTimerAndHandlesTap() {
        val nowMs = System.currentTimeMillis()
        val (pkt1, pkt2, pkt3) = buildSampleFirehoseEvents(nowMs)
        val packets = listOf(pkt1, pkt2, pkt3)

        val marquee = buildTickerMarqueeText(
            events = packets,
            allNodes = emptyList(),
            nowMs = nowMs,
            isConnected = true
        )
        assertTrue(marquee.contains("EERIE [POS +6.5dB"))
        assertTrue(marquee.contains("HCT1 [TELEM 98%"))

        var tickerTapped = false
        composeRule.setContent {
            LEMeshTheme {
                LiveNodeTickerBar(
                    packetFirehose = packets,
                    allNodes = emptyList(),
                    lastPacketTimestampMs = nowMs - 4_000L,
                    bleSyncState = BleSyncUiState(status = BleConnectionStatus.CONNECTED),
                    liveSyncState = LiveSyncUiState(status = LiveSyncStatus.OFFLINE),
                    onClick = { tickerTapped = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("live_node_ticker_bar").assertIsDisplayed().performClick()
        assertTrue(tickerTapped)
        composeRule.onNodeWithTag("live_ticker_timer_text").assertIsDisplayed()
    }

    @Test
    fun firehoseSheet_rendersFiltersInspectsRawAndSearchesFirmwareLogs() {
        val nowMs = System.currentTimeMillis()
        val (pkt1, pkt2, pkt3) = buildSampleFirehoseEvents(nowMs)
        val packets = listOf(pkt1, pkt2, pkt3)
        val logs = listOf(
            FirmwareLogLine(1L, nowMs - 3_000L, source = "Radio", level = FirmwareLogLevel.INFO, message = "SX1262 RX ok"),
            FirmwareLogLine(2L, nowMs - 1_000L, source = "Router", level = FirmwareLogLevel.ERROR, message = "PKI_FAILED from !33445566")
        )

        composeRule.setContent {
            LEMeshTheme {
                PacketFirehoseSheet(
                    packetFirehose = packets,
                    firmwareLogs = logs,
                    allNodes = emptyList(),
                    onClearPackets = {},
                    onClearFirmwareLogs = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("packet_firehose_sheet").assertIsDisplayed()
        composeRule.onNodeWithText("Showing 3 of 3 packets").assertIsDisplayed()
        composeRule.onNodeWithText("Routing Error: PKI_FAILED (to !11223344)").assertIsDisplayed()

        // Filter Errors Only
        composeRule.onNodeWithTag("firehose_filter_errors").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Showing 1 of 3 packets").assertIsDisplayed()
        composeRule.onNodeWithTag("firehose_reset_filters_button").assertIsDisplayed()
        composeRule.onNodeWithTag("firehose_packet_card_3").assertIsDisplayed()
        composeRule.onNodeWithTag("firehose_packet_card_1").assertDoesNotExist()

        // Reset Filters restores all packets
        composeRule.onNodeWithTag("firehose_reset_filters_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Showing 3 of 3 packets").assertIsDisplayed()

        // Filter Errors Only again before opening inspector dialog on error packet
        composeRule.onNodeWithTag("firehose_filter_errors").performClick()
        composeRule.waitForIdle()

        // Open Raw Packet Inspector Dialog on error packet
        composeRule.onNodeWithTag("firehose_packet_card_3").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("copy_raw_bytes_button").assertIsDisplayed()
        composeRule.onNodeWithTag("wire_field_tree").assertIsDisplayed()
        composeRule.onNodeWithText("Close").performClick()
        composeRule.waitForIdle()

        // Switch to Firmware Logs tab and search
        composeRule.onNodeWithTag("firehose_tab_logs").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("copy_firmware_logs_button").assertIsDisplayed()
        composeRule.onNodeWithTag("firmware_logs_search_input").performTextInput("PKI_FAILED")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("SX1262 RX ok", substring = true).assertDoesNotExist()
    }

    @Test
    fun firehoseMultiAxisFilters_combineNodeSearchCategoryHopSignalAndShareHeader() {
        val nowMs = System.currentTimeMillis()
        val (pkt1, pkt2, pkt3) = buildSampleFirehoseEvents(nowMs)
        // Add a multi-hop weak-SNR text packet from !44556677
        val textFrame = FromRadio.ADAPTER.encode(
            FromRadio(
                packet = MeshPacket(
                    from = 0x44556677,
                    to = 0x22334455,
                    decoded = Data(
                        portnum = PortNum.TEXT_MESSAGE_APP,
                        payload = "Lake relay test OK".toByteArray(Charsets.UTF_8).toByteString()
                    ),
                    rx_snr = -12.5f,
                    rx_rssi = -114,
                    hop_start = 5,
                    hop_limit = 2 // 3 hops used
                )
            )
        )
        val pkt4 = MeshtasticBleParser.parseFromRadioWithDiagnostics(
            textFrame,
            nowMs = nowMs - 500L,
            sequenceId = 4L,
            nodeNameResolver = { "WEST" }
        ).packetEvent!!

        val allPackets = listOf(pkt1, pkt2, pkt3, pkt4)
        val allNodes = listOf(
            MeshNode(
                num = 0x44556677L,
                id = "!44556677",
                longName = "West Ridge Solar",
                shortName = "WEST",
                hwModel = "HELTEC_V3",
                role = "ROUTER",
                latitude = 42.11,
                longitude = -80.12,
                altitude = 320,
                hopsAway = 3,
                viaMqtt = false,
                isFavorite = false,
                isSelf = false,
                snr = -12.5,
                rssi = -114,
                lastHeard = nowMs / 1000L,
                deviceMetrics = null,
                environmentMetrics = null,
                rawJson = "{}"
            )
        )

        // Category multi-select union (Position + Telemetry)
        val catFiltered = MeshtasticWireInspector.filterPackets(
            packets = allPackets,
            filter = FirehoseFilterState(
                selectedCategories = setOf(FirehoseCategory.POSITION, FirehoseCategory.TELEMETRY)
            ),
            allNodes = allNodes
        )
        assertEquals(listOf(1L, 2L), catFiltered.map { it.id })

        // Node filter matches from OR to (!11223344 sent pkt1 and is recipient of pkt3)
        val nodeFiltered = MeshtasticWireInspector.filterPackets(
            packets = allPackets,
            filter = FirehoseFilterState(selectedNodeNum = 0x11223344),
            allNodes = allNodes
        )
        assertEquals(listOf(1L, 3L), nodeFiltered.map { it.id })

        // Hop filter (3+ hops) intersected with Signal filter (Fringe SNR < -10 dB) + Search by longName
        val combined = FirehoseFilterState(
            searchQuery = "west ridge",
            hopFilter = HopFilter.MULTI_HOP_3_PLUS,
            signalFilter = SignalFilter.FRINGE
        )
        val combinedFiltered = MeshtasticWireInspector.filterPackets(allPackets, combined, allNodes)
        assertEquals(listOf(4L), combinedFiltered.map { it.id })

        // Share dump includes "# Active Filters:" header when filters are active
        val shareWithFilters = MeshtasticWireInspector.buildDiagnosticShareDump(
            packets = combinedFiltered,
            logs = emptyList(),
            activeFilters = combined.activeCriteriaDescriptions(allNodes)
        )
        assertTrue(shareWithFilters.contains("# Packets: 1 | Firmware Logs: 0"))
        assertTrue(shareWithFilters.contains("# Active Filters: Search=\"west ridge\" | Hops=3+ Hops | Signal=SNR < -10 dB"))

        // Compose UI interaction: search input, clear button, category/signal/hop chips, collapse toggle
        composeRule.setContent {
            LEMeshTheme {
                PacketFirehoseSheet(
                    packetFirehose = allPackets,
                    firmwareLogs = emptyList(),
                    allNodes = allNodes,
                    onClearPackets = {},
                    onClearFirmwareLogs = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Showing 4 of 4 packets").assertIsDisplayed()

        composeRule.onNodeWithTag("firehose_search_input").performTextInput("!44556677")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Showing 1 of 4 packets").assertIsDisplayed()
        composeRule.onNodeWithTag("firehose_packet_card_4").assertIsDisplayed()

        composeRule.onNodeWithTag("firehose_search_clear").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Showing 4 of 4 packets").assertIsDisplayed()

        composeRule.onNodeWithTag(FirehoseCategory.POSITION.tag).performClick()
        composeRule.onNodeWithTag(HopFilter.DIRECT_ZERO_HOP.tag).performClick()
        composeRule.onNodeWithTag(SignalFilter.STRONG.tag).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Showing 1 of 4 packets").assertIsDisplayed()
        composeRule.onNodeWithTag("firehose_packet_card_1").assertIsDisplayed()

        // Collapse toggle hides filter controls while keeping status strip visible
        composeRule.onNodeWithTag("firehose_filter_collapse_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("firehose_filter_status_text").assertIsDisplayed()
        composeRule.onNodeWithTag("firehose_search_input").assertDoesNotExist()
    }

    private fun buildSampleFirehoseEvents(nowMs: Long): Triple<
        us.lemesh.nodedb.data.LivePacketEvent,
        us.lemesh.nodedb.data.LivePacketEvent,
        us.lemesh.nodedb.data.LivePacketEvent
    > {
        val posBytes = Position.ADAPTER.encode(Position(latitude_i = 421292000, longitude_i = -800851000))
        val posFrame = FromRadio.ADAPTER.encode(
            FromRadio(
                packet = MeshPacket(
                    from = 0x11223344,
                    to = 0xFFFFFFFF.toInt(),
                    decoded = Data(portnum = PortNum.POSITION_APP, payload = posBytes.toByteString()),
                    rx_snr = 6.5f,
                    rx_rssi = -82,
                    hop_start = 3,
                    hop_limit = 3
                )
            )
        )
        val telemBytes = Telemetry.ADAPTER.encode(
            Telemetry(device_metrics = ProtoDeviceMetrics(battery_level = 98, voltage = 4.19f))
        )
        val telemFrame = FromRadio.ADAPTER.encode(
            FromRadio(
                packet = MeshPacket(
                    from = 0x22334455,
                    decoded = Data(portnum = PortNum.TELEMETRY_APP, payload = telemBytes.toByteString()),
                    rx_snr = 4.0f
                )
            )
        )
        val errFrame = FromRadio.ADAPTER.encode(
            FromRadio(
                packet = MeshPacket(
                    from = 0x33445566,
                    to = 0x11223344,
                    decoded = Data(portnum = PortNum.ROUTING_APP, payload = encodeVarintField(3, 34).toByteString()),
                    hop_start = 3,
                    hop_limit = 1
                )
            )
        )

        val pkt1 = MeshtasticBleParser.parseFromRadioWithDiagnostics(
            posFrame,
            nowMs = nowMs - 2_000L,
            sequenceId = 1L,
            nodeNameResolver = { "EERIE" }
        ).packetEvent!!
        val pkt2 = MeshtasticBleParser.parseFromRadioWithDiagnostics(
            telemFrame,
            nowMs = nowMs - 14_000L,
            sequenceId = 2L,
            nodeNameResolver = { "HCT1" }
        ).packetEvent!!
        val pkt3 = MeshtasticBleParser.parseFromRadioWithDiagnostics(
            errFrame,
            nowMs = nowMs - 1_000L,
            sequenceId = 3L,
            nodeNameResolver = { "HCPR" }
        ).packetEvent!!
        return Triple(pkt1, pkt2, pkt3)
    }

    private fun encodeVarintField(fieldNumber: Int, value: Int): ByteArray {
        val out = mutableListOf<Byte>()
        fun writeVarint(v: Long) {
            var rem = v
            while (true) {
                if ((rem and 0x7FL.inv()) == 0L) {
                    out.add(rem.toByte())
                    return
                } else {
                    out.add(((rem.toInt() and 0x7F) or 0x80).toByte())
                    rem = rem ushr 7
                }
            }
        }
        writeVarint(((fieldNumber shl 3) or 0).toLong())
        writeVarint(value.toLong() and 0xFFFFFFFFL)
        return out.toByteArray()
    }
}
