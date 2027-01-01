package us.lemesh.nodedb

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okio.ByteString.Companion.toByteString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.meshtastic.proto.Data
import org.meshtastic.proto.DeviceMetrics as ProtoDeviceMetrics
import org.meshtastic.proto.EnvironmentMetrics as ProtoEnvironmentMetrics
import org.meshtastic.proto.FromRadio
import org.meshtastic.proto.MeshPacket
import org.meshtastic.proto.PortNum
import org.meshtastic.proto.Telemetry
import org.meshtastic.proto.ToRadio
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import us.lemesh.nodedb.data.BleConnectionStatus
import us.lemesh.nodedb.data.DeviceMetrics
import us.lemesh.nodedb.data.EnvironmentMetrics
import us.lemesh.nodedb.data.LiveTelemetryUpdate
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.MeshtasticBleParser
import us.lemesh.nodedb.data.MeshtasticBleRepository
import us.lemesh.nodedb.data.MeshtasticWireInspector
import us.lemesh.nodedb.data.NodeMultiSampleAverages
import us.lemesh.nodedb.data.PowerMetricsSnapshot
import us.lemesh.nodedb.data.RfPlannerDatabase
import us.lemesh.nodedb.data.TelemetryHistoryRepository
import us.lemesh.nodedb.data.TelemetryPollType
import us.lemesh.nodedb.data.TelemetryPollUiState
import us.lemesh.nodedb.data.TelemetryTimeframe
import us.lemesh.nodedb.ui.NodeInspectorContent
import us.lemesh.nodedb.ui.theme.LEMeshTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NodeInspectorTelemetryOrderTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun fullTelemetry_placesDeviceEnvironmentThenRfWithInlineHeaderActionsAndNoiseFloor() {
        val node = MeshNode(
            num = 0xB71406D8L,
            id = "!b71406d8",
            longName = "Eat at Vinnie's (lemesh)",
            shortName = "Vinn",
            hwModel = "RAK4631",
            role = "CLIENT",
            latitude = 42.11876,
            longitude = -79.75363,
            altitude = 492,
            hopsAway = 0,
            viaMqtt = false,
            snr = 9.8,
            rssi = -68,
            lastHeard = 1_750_000_000L,
            deviceMetrics = DeviceMetrics(
                batteryLevel = 91,
                voltage = 4.07,
                channelUtilization = 0.0,
                airUtilTx = 2.0,
                uptimeSeconds = 7200L
            ),
            environmentMetrics = EnvironmentMetrics(
                temperature = 7.05,
                relativeHumidity = null,
                barometricPressure = 676.5
            ),
            latestNoiseFloorDbm = -117f,
            avgNoiseFloorDbm = -119f,
            rawJson = "{}"
        )

        val pollCalls = mutableListOf<TelemetryPollType>()
        var tracedNode: MeshNode? = null
        var signalNfNode: MeshNode? = null
        var adminOpened = false
        var historyOpened = false

        composeRule.setContent {
            LEMeshTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    NodeInspectorContent(
                        node = node,
                        selfNode = node,
                        isBleConnected = true,
                        onEditNode = {},
                        onToggleNodeConfigLock = { _, _ -> },
                        onToggleNodeFavorite = { _, _ -> },
                        onSendTraceroute = { tracedNode = it },
                        onPollTelemetryNow = { _, type -> pollCalls += type },
                        onProbeSignalNoiseFloor = { signalNfNode = it },
                        noiseFloorDbm = -117,
                        isNoiseFloorEstimated = false,
                        onOpenRemoteAdmin = { adminOpened = true },
                        onMessageNode = {},
                        multiSampleAverages = NodeMultiSampleAverages(
                            nodeNum = 0xB71406D8.toInt(),
                            sampleCount = 4,
                            avgNoiseFloorDbm = -119.0
                        ),
                        tracerouteHistoryCount = 7,
                        onOpenTracerouteHistory = { historyOpened = true }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val titleBounds = composeRule.onNodeWithText("!b71406d8").getUnclippedBoundsInRoot()
        val deviceBounds = composeRule.onNodeWithTag("inspector_device_telemetry_card").getUnclippedBoundsInRoot()
        val envBounds = composeRule.onNodeWithTag("inspector_environment_telemetry_card").getUnclippedBoundsInRoot()
        val rfBounds = composeRule.onNodeWithTag("inspector_rf_link_metrics_card").getUnclippedBoundsInRoot()

        assertTrue("Device Telemetry should appear directly under node title header", titleBounds.bottom < deviceBounds.top)
        assertTrue("Environment Telemetry should appear after Device Telemetry", deviceBounds.bottom < envBounds.top)
        assertTrue("RF Link Metrics should appear last of the 3 telemetry boxes", envBounds.bottom < rfBounds.top)

        // Noise Floor tile, avg noise floor & link margin inside RF Link Metrics
        composeRule.onNodeWithTag("inspector_noise_floor_tile").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Noise").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("-117 dBm").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Avg -119 dBm").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Margin +49 dB").performScrollTo().assertIsDisplayed()

        // Inline card header actions
        composeRule.onNodeWithTag("inspector_refresh_device_telemetry_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("inspector_refresh_env_telemetry_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("inspector_send_traceroute_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("inspector_refresh_signal_nf_button").performScrollTo().performClick()

        assertEquals(
            listOf(TelemetryPollType.DEVICE, TelemetryPollType.ENVIRONMENT),
            pollCalls
        )
        assertEquals("!b71406d8", tracedNode?.id)
        assertEquals("!b71406d8", signalNfNode?.id)

        // Old lower Poll Now button removed
        composeRule.onNodeWithTag("inspector_poll_telemetry_button").assertDoesNotExist()

        // RF & Admin tab holds site lock toggle
        composeRule.onNodeWithTag("inspector_tab_1").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inspector_config_lock_toggle").performScrollTo().assertIsDisplayed()

        // Actions tab holds Send DM, History, Edit, and Admin
        composeRule.onNodeWithTag("inspector_tab_2").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inspector_lower_action_row").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("inspector_send_dm_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("inspector_edit_node_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("inspector_remote_admin_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("inspector_traceroute_history_button").performScrollTo().performClick()
        assertTrue(adminOpened)
        assertTrue(historyOpened)
    }

    @Test
    fun emptyDeviceAndEnvironmentTelemetry_rendersCollapsedOneRowPollHeadersAndKeepsRfLastAtTop() {
        val nodeWithAllNullSubfields = MeshNode(
            num = 0x11223344L,
            id = "!11223344",
            longName = "Relay Ridge",
            shortName = "RLY1",
            hopsAway = 1,
            viaMqtt = false,
            snr = 4.5,
            rssi = -84,
            lastHeard = 1_750_000_000L,
            deviceMetrics = DeviceMetrics(
                batteryLevel = null,
                voltage = null,
                channelUtilization = null,
                airUtilTx = null,
                uptimeSeconds = 1200L
            ),
            powerMetrics = PowerMetricsSnapshot(),
            environmentMetrics = EnvironmentMetrics(
                temperature = null,
                relativeHumidity = null,
                barometricPressure = null
            ),
            rawJson = "{}"
        )

        val polled = mutableListOf<TelemetryPollType>()

        composeRule.setContent {
            LEMeshTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    NodeInspectorContent(
                        node = nodeWithAllNullSubfields,
                        selfNode = nodeWithAllNullSubfields,
                        isBleConnected = true,
                        onEditNode = {},
                        onToggleNodeConfigLock = { _, _ -> },
                        onToggleNodeFavorite = { _, _ -> },
                        onPollTelemetryNow = { _, type -> polled += type }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Collapsed one-row headers exist with Poll actions, without metric tiles or empty filler strings
        composeRule.onNodeWithTag("inspector_device_telemetry_card").assertIsDisplayed()
        composeRule.onNodeWithTag("inspector_environment_telemetry_card").assertIsDisplayed()
        composeRule.onNodeWithTag("inspector_refresh_device_telemetry_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("inspector_refresh_env_telemetry_button").assertIsDisplayed().performClick()
        assertEquals(listOf(TelemetryPollType.DEVICE, TelemetryPollType.ENVIRONMENT), polled)

        composeRule.onNodeWithText("Battery").assertDoesNotExist()
        composeRule.onNodeWithText("Temperature").assertDoesNotExist()
        composeRule.onNodeWithText("No deviceMetrics recorded in NodeDB.").assertDoesNotExist()
        composeRule.onNodeWithText("No environmentMetrics recorded in NodeDB.").assertDoesNotExist()

        // Strict ordering: Header -> Collapsed Device -> Collapsed Env -> RF Link Metrics
        val titleBounds = composeRule.onNodeWithText("!11223344").getUnclippedBoundsInRoot()
        val deviceBounds = composeRule.onNodeWithTag("inspector_device_telemetry_card").getUnclippedBoundsInRoot()
        val envBounds = composeRule.onNodeWithTag("inspector_environment_telemetry_card").getUnclippedBoundsInRoot()
        val rfBounds = composeRule.onNodeWithTag("inspector_rf_link_metrics_card").getUnclippedBoundsInRoot()

        assertTrue(titleBounds.bottom < deviceBounds.top)
        assertTrue(deviceBounds.bottom < envBounds.top)
        assertTrue(envBounds.bottom < rfBounds.top)

        composeRule.onNodeWithTag("inspector_tab_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inspector_config_lock_toggle").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun ina219AndSignalNfProbeStates_renderInlineBadgesInsideRespectiveCards() {
        val inaOnlyNode = MeshNode(
            num = 0x55667788L,
            id = "!55667788",
            longName = "Solar Bench",
            shortName = "SOLR",
            hopsAway = 0,
            viaMqtt = false,
            snr = 7.2,
            rssi = -73,
            lastHeard = 1_750_000_000L,
            deviceMetrics = null,
            powerMetrics = PowerMetricsSnapshot(
                ch1Voltage = 12.84f,
                ch1CurrentMa = 320f
            ),
            environmentMetrics = null,
            rawJson = "{}"
        )

        var pollState by mutableStateOf(
            TelemetryPollUiState(
                isPending = true,
                targetNodeNum = 0x55667788L,
                pollType = TelemetryPollType.DEVICE,
                isSignalNfProbe = true
            )
        )

        composeRule.setContent {
            LEMeshTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    NodeInspectorContent(
                        node = inaOnlyNode,
                        selfNode = null,
                        isBleConnected = true,
                        isTraceroutePending = true,
                        telemetryPollState = pollState,
                        onPollTelemetryNow = { _, _ -> },
                        onProbeSignalNoiseFloor = {},
                        noiseFloorDbm = -114,
                        isNoiseFloorEstimated = true
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("inspector_device_telemetry_card").assertIsDisplayed()
        composeRule.onNodeWithText("INA219 Power Rails").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("inspector_environment_telemetry_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("inspector_rf_link_metrics_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("~-114 dBm").assertDoesNotExist()
        composeRule.onNodeWithText("-114 dBm").assertDoesNotExist()
        composeRule.onNodeWithText("Tap Noise to poll").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("inspector_traceroute_pending_badge").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("inspector_signal_nf_pending_badge").performScrollTo().assertIsDisplayed()

        // Switching to an Environment poll shows the pending banner on the Environment card instead
        pollState = TelemetryPollUiState(
            isPending = true,
            targetNodeNum = 0x55667788L,
            pollType = TelemetryPollType.ENVIRONMENT,
            isSignalNfProbe = false
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inspector_signal_nf_pending_badge").assertDoesNotExist()
        composeRule.onNodeWithTag("inspector_poll_pending_badge").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun ina219SingleDevicePoll_andCooldownStates_renderAndPreventDuplicateTaps() {
        val inaNode = MeshNode(
            num = 0x77889900L,
            id = "!77889900",
            longName = "Solar Tower",
            shortName = "SLRT",
            hopsAway = 0,
            viaMqtt = false,
            snr = 9.0,
            rssi = -69,
            lastHeard = 1_750_000_000L,
            deviceMetrics = DeviceMetrics(
                batteryLevel = 95,
                voltage = 4.15,
                channelUtilization = 2.0,
                airUtilTx = 1.0,
                uptimeSeconds = 3600L
            ),
            powerMetrics = PowerMetricsSnapshot(
                ch1Voltage = 13.1f,
                ch1CurrentMa = 450f
            ),
            environmentMetrics = EnvironmentMetrics(
                temperature = 11.2,
                relativeHumidity = 55.0,
                barometricPressure = 1013.2
            ),
            rawJson = "{}"
        )

        var pollState by mutableStateOf(TelemetryPollUiState())
        var tracerouteCooldown by mutableStateOf(0)
        val pollCalls = mutableListOf<TelemetryPollType>()
        var traceCalls = 0
        var nfCalls = 0

        composeRule.setContent {
            LEMeshTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    NodeInspectorContent(
                        node = inaNode,
                        selfNode = null,
                        isBleConnected = true,
                        tracerouteCooldownSec = tracerouteCooldown,
                        telemetryPollState = pollState,
                        onSendTraceroute = { traceCalls += 1 },
                        onPollTelemetryNow = { _, type -> pollCalls += type },
                        onProbeSignalNoiseFloor = { nfCalls += 1 },
                        noiseFloorDbm = -118,
                        isNoiseFloorEstimated = false
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Single Device Poll button handles INA219 nodes without any separate power poll button
        composeRule.onNodeWithTag("inspector_refresh_power_telemetry_button").assertDoesNotExist()
        composeRule.onNodeWithTag("inspector_refresh_device_telemetry_button")
            .performScrollTo()
            .assertIsEnabled()
            .performClick()
        assertEquals(listOf(TelemetryPollType.DEVICE), pollCalls)

        // Active polling state shows "Polling…" and disables duplicate taps on Device, Env, and Noise
        pollState = TelemetryPollUiState(
            isPending = true,
            isPollingDevice = true,
            isPollingEnvironment = true,
            isPollingNoiseFloor = true,
            deviceTargetNodeNum = 0x77889900L,
            environmentTargetNodeNum = 0x77889900L,
            noiseFloorTargetNodeNum = 0x77889900L,
            targetNodeNum = 0x77889900L,
            pollType = TelemetryPollType.DEVICE
        )
        composeRule.waitForIdle()
        assertEquals(3, composeRule.onAllNodesWithText("Polling…").fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("inspector_refresh_device_telemetry_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("inspector_refresh_env_telemetry_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("inspector_refresh_signal_nf_button").assertIsNotEnabled()

        // Cooldown state renders countdown text and keeps all header pills disabled
        pollState = TelemetryPollUiState(
            deviceCooldownRemainingSec = 5,
            environmentCooldownRemainingSec = 4,
            noiseFloorCooldownRemainingSec = 6
        )
        tracerouteCooldown = 12
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Poll (5s)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Poll (4s)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Noise (6s)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Trace (12s)").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("inspector_refresh_device_telemetry_button").assertIsNotEnabled().performClick()
        composeRule.onNodeWithTag("inspector_refresh_env_telemetry_button").assertIsNotEnabled().performClick()
        composeRule.onNodeWithTag("inspector_refresh_signal_nf_button").assertIsNotEnabled().performClick()
        composeRule.onNodeWithTag("inspector_send_traceroute_button").assertIsNotEnabled().performClick()

        assertEquals(1, pollCalls.size)
        assertEquals(0, nfCalls)
        assertEquals(0, traceCalls)
    }

    @Test
    fun bleRepository_requestSignalAndNoiseFloor_addressesRemoteNodeStrictlyAndClearsOnlyOnRemoteLocalStatsReply(): Unit = runBlocking {
        val sentPayloads = mutableListOf<ByteArray>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val repo = MeshtasticBleRepository(scope = scope).apply {
                clockMs = { 2_000_000L }
                delayProvider = { ms -> delay(ms) }
            }
            repo.setConnectionStatusForTest(BleConnectionStatus.CONNECTED, myNodeNum = 0x11111111L)
            repo.testToRadioSender = { bytes ->
                sentPayloads += bytes
                true
            }

            // Broadcast / invalid targets must be rejected
            assertEquals(0L, repo.requestSignalAndNoiseFloor(targetNodeNum = 0L))
            assertEquals(0L, repo.requestSignalAndNoiseFloor(targetNodeNum = 0xFFFFFFFFL))
            assertEquals(0, sentPayloads.size)

            repo.requestSignalAndNoiseFloor(targetNodeNum = 0x44444444L)
            delay(20L)

            assertTrue(repo.telemetryPollState.value.isPending)
            assertTrue(repo.telemetryPollState.value.isPollingNoiseFloor)
            assertEquals(0x44444444L, repo.telemetryPollState.value.noiseFloorTargetNodeNum)
            // Must send ONLY ONE packet addressed strictly to the remote inspected node (never myNodeNum)
            assertEquals(1, sentPayloads.size)

            val pkt0 = ToRadio.ADAPTER.decode(sentPayloads[0]).packet!!
            assertEquals(0x44444444, pkt0.to)
            assertEquals(PortNum.TELEMETRY_APP, pkt0.decoded?.portnum)
            assertTrue(pkt0.decoded?.want_response == true)
            assertEquals(listOf<Byte>(0x32, 0x00), pkt0.decoded?.payload?.toByteArray()?.toList())

            fun buildLocalStatsPayload(nfDbm: Int): ByteArray {
                var v = nfDbm.toLong()
                val varintBytes = mutableListOf<Byte>()
                while (true) {
                    if ((v and 0x7FL.inv()) == 0L) {
                        varintBytes += v.toByte()
                        break
                    } else {
                        varintBytes += ((v.toInt() and 0x7F) or 0x80).toByte()
                        v = v ushr 7
                    }
                }
                val localStatsSub = byteArrayOf(0x78) + varintBytes.toByteArray()
                return byteArrayOf(0x32, localStatsSub.size.toByte()) + localStatsSub
            }

            // 1. Local radio (myNodeNum) LOCAL_STATS reply must NOT clear the pending remote Noise Floor poll
            val localStatsReplyBytes = FromRadio.ADAPTER.encode(
                FromRadio(
                    packet = MeshPacket(
                        id = 776,
                        from = 0x11111111,
                        to = 0x11111111,
                        decoded = Data(
                            portnum = PortNum.TELEMETRY_APP,
                            payload = buildLocalStatsPayload(-115).toByteString()
                        )
                    )
                )
            )
            repo.processIncomingFromRadioBytesForTest(localStatsReplyBytes, nowMs = 2_000_500L)
            assertTrue(repo.telemetryPollState.value.isPollingNoiseFloor)
            assertEquals(-115, repo.currentNoiseFloorDbm.value)

            // 2. Remote DEVICE reply without local_stats must NOT falsely satisfy the Noise Floor poll
            val deviceOnlyReplyBytes = FromRadio.ADAPTER.encode(
                FromRadio(
                    packet = MeshPacket(
                        id = 777,
                        from = 0x44444444,
                        to = 0x11111111,
                        rx_snr = 8.5f,
                        rx_rssi = -71,
                        decoded = Data(
                            portnum = PortNum.TELEMETRY_APP,
                            payload = Telemetry.ADAPTER.encode(
                                Telemetry(device_metrics = ProtoDeviceMetrics(battery_level = 85, voltage = 4.02f))
                            ).toByteString()
                        )
                    )
                )
            )
            repo.processIncomingFromRadioBytesForTest(deviceOnlyReplyBytes, nowMs = 2_001_000L)
            assertTrue(repo.telemetryPollState.value.isPollingNoiseFloor)

            // 3. Remote LOCAL_STATS reply from inspected node 0x44444444 clears pending state & preserves local radio NF
            val remoteLocalStatsReply = FromRadio.ADAPTER.encode(
                FromRadio(
                    packet = MeshPacket(
                        id = 778,
                        from = 0x44444444,
                        to = 0x11111111,
                        rx_snr = 8.5f,
                        rx_rssi = -71,
                        decoded = Data(
                            portnum = PortNum.TELEMETRY_APP,
                            payload = buildLocalStatsPayload(-121).toByteString()
                        )
                    )
                )
            )
            repo.processIncomingFromRadioBytesForTest(remoteLocalStatsReply, nowMs = 2_001_500L)

            assertFalse(repo.telemetryPollState.value.isPending)
            assertFalse(repo.telemetryPollState.value.isSignalNfProbe)
            assertFalse(repo.telemetryPollState.value.isPollingNoiseFloor)
            assertEquals("Noise floor updated", repo.telemetryPollState.value.statusNote)
            assertEquals(-115, repo.currentNoiseFloorDbm.value)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun bleRepository_requestNodeTelemetry_localStatsRemoteNeverTargetsMyNodeNum(): Unit = runBlocking {
        val sentPayloads = mutableListOf<ByteArray>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val repo = MeshtasticBleRepository(scope = scope).apply {
                clockMs = { 2_000_000L }
                delayProvider = { ms -> delay(ms) }
            }
            repo.setConnectionStatusForTest(BleConnectionStatus.CONNECTED, myNodeNum = 0x11111111L)
            repo.testToRadioSender = { bytes ->
                sentPayloads += bytes
                true
            }

            assertEquals(0L, repo.requestNodeTelemetry(0L, TelemetryPollType.LOCAL_STATS))
            assertEquals(0L, repo.requestNodeTelemetry(0xFFFFFFFFL, TelemetryPollType.LOCAL_STATS))

            val pktId = repo.requestNodeTelemetry(0x44444444L, TelemetryPollType.LOCAL_STATS)
            delay(20L)
            assertTrue(pktId > 0L)
            assertEquals(1, sentPayloads.size)
            val pkt = ToRadio.ADAPTER.decode(sentPayloads[0]).packet!!
            assertEquals(0x44444444, pkt.to)
            assertEquals(PortNum.TELEMETRY_APP, pkt.decoded?.portnum)
            assertEquals(listOf<Byte>(0x32, 0x00), pkt.decoded?.payload?.toByteArray()?.toList())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun remoteNode_withNullNoiseFloor_showsDashAndTapNoiseToPoll_ignoringLocalBleNoiseFloor() {
        val remoteNode = MeshNode(
            num = 0x44444444L,
            id = "!44444444",
            longName = "Ridge Relay",
            shortName = "RIDG",
            hopsAway = 1,
            viaMqtt = false,
            snr = 5.5,
            rssi = -78,
            lastHeard = 1_750_000_000L,
            latestNoiseFloorDbm = null,
            avgNoiseFloorDbm = null,
            rawJson = "{}"
        )

        composeRule.setContent {
            LEMeshTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    NodeInspectorContent(
                        node = remoteNode,
                        selfNode = MeshNode(
                            num = 0x11111111L,
                            id = "!11111111",
                            longName = "Local Radio",
                            shortName = "LOCL",
                            isSelf = true,
                            latestNoiseFloorDbm = -112f,
                            avgNoiseFloorDbm = -112f,
                            rawJson = "{}"
                        ),
                        isBleConnected = true,
                        onProbeSignalNoiseFloor = {},
                        noiseFloorDbm = -112,
                        isNoiseFloorEstimated = false
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("inspector_noise_floor_tile").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Tap Noise to poll").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Noise").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("-112 dBm").assertDoesNotExist()
        composeRule.onNodeWithText("~-112 dBm").assertDoesNotExist()
    }

    @Test
    fun parseMeshPacket_fromZeroResolvesToMyNodeOnlyWhenLocalAndNeverTouchesRemote() {
        val localStatsSub = byteArrayOf(0x78) + (-116L).let { neg ->
            val out = mutableListOf<Byte>()
            var rem = neg
            while (true) {
                if ((rem and 0x7FL.inv()) == 0L) {
                    out += rem.toByte()
                    break
                } else {
                    out += ((rem.toInt() and 0x7F) or 0x80).toByte()
                    rem = rem ushr 7
                }
            }
            out.toByteArray()
        }
        val telemetryPayload = byteArrayOf(0x32, localStatsSub.size.toByte()) + localStatsSub

        val localZeroFromPacket = MeshPacket(
            from = 0,
            to = 0x11111111,
            rx_rssi = 0,
            rx_snr = 0f,
            via_mqtt = false,
            decoded = Data(portnum = PortNum.TELEMETRY_APP, payload = telemetryPayload.toByteString())
        )
        val localParsed = MeshtasticBleParser.parseMeshPacket(
            packet = localZeroFromPacket,
            myNodeNum = 0x11111111L,
            nowEpochSeconds = 1_750_000_000L
        )
        assertEquals(1, localParsed.size)
        assertEquals(0x11111111L, localParsed[0].nodeNum)
        assertEquals(true, localParsed[0].isSelf)
        assertEquals(-116, localParsed[0].noiseFloorDbm)

        // OTA/MQTT packet with from == 0 must be dropped rather than attributed to myNodeNum
        val otaZeroFromPacket = MeshPacket(
            from = 0,
            to = 0x11111111,
            rx_rssi = -88,
            rx_snr = 2.5f,
            via_mqtt = false,
            decoded = Data(portnum = PortNum.TELEMETRY_APP, payload = telemetryPayload.toByteString())
        )
        val otaParsed = MeshtasticBleParser.parseMeshPacket(
            packet = otaZeroFromPacket,
            myNodeNum = 0x11111111L,
            nowEpochSeconds = 1_750_000_000L
        )
        assertTrue(otaParsed.isEmpty())
    }

    @Test
    fun roomPersistenceAndHistory_keyLocalStatsNoiseFloorStrictlyBySourceNodeNum(): Unit = runBlocking {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val db = Room.inMemoryDatabaseBuilder(app, RfPlannerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            var nowMs = 1_750_000_000_000L
            val historyRepo = TelemetryHistoryRepository(db.telemetryHistoryDao(), nowProvider = { nowMs })

            val localUpdate = LiveTelemetryUpdate(
                nodeNum = 0x11111111L,
                nodeId = "!11111111",
                isSelf = true,
                noiseFloorDbm = -112,
                lastHeard = 1_750_000_000L
            )
            val remoteDeviceOnly = LiveTelemetryUpdate(
                nodeNum = 0x44444444L,
                nodeId = "!44444444",
                batteryLevel = 88,
                rssi = -74,
                snr = 6.0,
                lastHeard = 1_750_000_000L
            )

            db.plannedNodeDao().upsertLiveNode(localUpdate)
            db.plannedNodeDao().upsertLiveNode(remoteDeviceOnly)
            historyRepo.recordTelemetryUpdates(listOf(localUpdate, remoteDeviceOnly))

            val localNodeBefore = db.plannedNodeDao().getById("!11111111")!!
            val remoteNodeBefore = db.plannedNodeDao().getById("!44444444")!!
            assertEquals(-112f, localNodeBefore.latestNoiseFloorDbm)
            assertNull(remoteNodeBefore.latestNoiseFloorDbm)
            assertNull(remoteNodeBefore.avgNoiseFloorDbm)

            // Remote LOCAL_STATS arriving 5s later bypasses 30s throttle and persists ONLY for 0x44444444
            nowMs += 5_000L
            val remoteLocalStats = LiveTelemetryUpdate(
                nodeNum = 0x44444444L,
                nodeId = "!44444444",
                noiseFloorDbm = -123,
                lastHeard = 1_750_000_005L
            )
            db.plannedNodeDao().upsertLiveNode(remoteLocalStats)
            historyRepo.recordTelemetryUpdates(listOf(remoteLocalStats))

            val localNodeAfter = db.plannedNodeDao().getById("!11111111")!!
            val remoteNodeAfter = db.plannedNodeDao().getById("!44444444")!!
            assertEquals(-112f, localNodeAfter.latestNoiseFloorDbm)
            assertEquals(-123f, remoteNodeAfter.latestNoiseFloorDbm)
            assertEquals(-123f, remoteNodeAfter.avgNoiseFloorDbm)

            val remoteSamples = historyRepo.getTelemetrySamplesOnce(0x44444444, TelemetryTimeframe.ALL)
            assertEquals(2, remoteSamples.size)
            assertEquals(-123f, remoteSamples.last().noiseFloorDbm)

            val avgs = db.telemetryHistoryDao().observeAllNodeAverages(0L).first()
                .associateBy { it.nodeNum }
            assertEquals(-112.0, avgs[0x11111111]!!.avgNoiseFloorDbm!!, 0.01)
            assertEquals(-123.0, avgs[0x44444444]!!.avgNoiseFloorDbm!!, 0.01)
        } finally {
            db.close()
        }
    }

    @Test
    fun localStatsRequestPacketAndDecode_handlesNonZeroNoiseFloorAndIgnoresZero() {
        val rawToRadio = MeshtasticBleParser.buildTelemetryRequestPacket(
            targetNodeNum = 0x12345678L,
            packetId = 42,
            type = TelemetryPollType.LOCAL_STATS
        )
        val decodedToRadio = ToRadio.ADAPTER.decode(rawToRadio).packet!!
        assertEquals(0x12345678, decodedToRadio.to)
        assertEquals(PortNum.TELEMETRY_APP, decodedToRadio.decoded?.portnum)
        assertTrue(decodedToRadio.decoded?.want_response == true)
        assertEquals(listOf<Byte>(0x32, 0x00), decodedToRadio.decoded?.payload?.toByteArray()?.toList())

        // Wire-encode Telemetry.local_stats(noise_floor = -118) -> tag 0x32, len 12, field 15 (0x78) varint two's complement -118
        val neg118 = -118L
        val varintBytes = mutableListOf<Byte>()
        var v = neg118
        while (true) {
            if ((v and 0x7FL.inv()) == 0L) {
                varintBytes += v.toByte()
                break
            } else {
                varintBytes += ((v.toInt() and 0x7F) or 0x80).toByte()
                v = v ushr 7
            }
        }
        val localStatsSub = byteArrayOf(0x78) + varintBytes.toByteArray()
        val telemetryPayload = byteArrayOf(0x32, localStatsSub.size.toByte()) + localStatsSub
        val decoded = MeshtasticWireInspector.decodeLocalStatsFromTelemetry(telemetryPayload)
        assertEquals(-118, decoded?.noiseFloorDbm)

        // Zero noise_floor should be treated as unset (null)
        val zeroSub = byteArrayOf(0x78, 0x00)
        val zeroTelemetry = byteArrayOf(0x32, zeroSub.size.toByte()) + zeroSub
        assertNull(MeshtasticWireInspector.decodeLocalStatsFromTelemetry(zeroTelemetry)?.noiseFloorDbm)
    }

    @Test
    fun bleRepository_independentCategoryPolling_tracksCooldownsAnd12sTimeout(): Unit = runBlocking {
        val sentPayloads = mutableListOf<ByteArray>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val repo = MeshtasticBleRepository(scope = scope).apply {
                clockMs = { 5_000_000L }
                delayProvider = { ms ->
                    // Shorten 1s cooldown ticks and 12s timeout cleanly for fast deterministic unit testing
                    if (ms >= 10_000L) delay(250L) else delay(20L)
                }
            }
            repo.setConnectionStatusForTest(BleConnectionStatus.CONNECTED, myNodeNum = 0x11111111L)
            repo.testToRadioSender = { bytes ->
                sentPayloads += bytes
                true
            }

            val devId = repo.requestNodeTelemetry(0x44444444L, TelemetryPollType.DEVICE, includePower = true)
            val envId = repo.requestNodeTelemetry(0x44444444L, TelemetryPollType.ENVIRONMENT)
            val nfId = repo.requestNodeTelemetry(0x44444444L, TelemetryPollType.LOCAL_STATS)
            assertTrue(devId > 0L && envId > 0L && nfId > 0L)

            // Cooldown blocks duplicate Device poll inside 8s window
            val spamDevice = repo.requestNodeTelemetry(0x44444444L, TelemetryPollType.DEVICE)
            assertEquals(0L, spamDevice)

            val st = repo.telemetryPollState.value
            assertTrue(st.isPollingDevice)
            assertTrue(st.isPollingEnvironment)
            assertTrue(st.isPollingNoiseFloor)
            assertTrue(st.deviceCooldownRemainingSec > 0)
            assertTrue(st.environmentCooldownRemainingSec > 0)
            assertTrue(st.noiseFloorCooldownRemainingSec > 0)

            // Incoming Device reply clears ONLY isPollingDevice, keeping Env and NoiseFloor active
            val deviceReply = FromRadio.ADAPTER.encode(
                FromRadio(
                    packet = MeshPacket(
                        id = 101,
                        from = 0x44444444,
                        to = 0x11111111,
                        decoded = Data(
                            portnum = PortNum.TELEMETRY_APP,
                            payload = Telemetry.ADAPTER.encode(
                                Telemetry(device_metrics = ProtoDeviceMetrics(battery_level = 92, voltage = 4.10f))
                            ).toByteString()
                        )
                    )
                )
            )
            repo.processIncomingFromRadioBytesForTest(deviceReply, nowMs = 5_000_500L)
            assertFalse(repo.telemetryPollState.value.isPollingDevice)
            assertTrue(repo.telemetryPollState.value.isPollingEnvironment)
            assertTrue(repo.telemetryPollState.value.isPollingNoiseFloor)

            // Incoming Env reply clears isPollingEnvironment
            val envReply = FromRadio.ADAPTER.encode(
                FromRadio(
                    packet = MeshPacket(
                        id = 102,
                        from = 0x44444444,
                        to = 0x11111111,
                        decoded = Data(
                            portnum = PortNum.TELEMETRY_APP,
                            payload = Telemetry.ADAPTER.encode(
                                Telemetry(environment_metrics = ProtoEnvironmentMetrics(temperature = 14.5f))
                            ).toByteString()
                        )
                    )
                )
            )
            repo.processIncomingFromRadioBytesForTest(envReply, nowMs = 5_000_700L)
            assertFalse(repo.telemetryPollState.value.isPollingEnvironment)
            assertTrue(repo.telemetryPollState.value.isPollingNoiseFloor)

            // Wait for 12s timeout reset on remaining NoiseFloor poll
            delay(320L)
            assertFalse(repo.telemetryPollState.value.isPollingNoiseFloor)
            assertFalse(repo.telemetryPollState.value.isPending)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun migration11To12_preservesExistingNodesAndPersistsNoiseFloorColumns(): Unit = runBlocking {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val dbName = "migration_11_12_test.db"
        app.deleteDatabase(dbName)

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(app)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(11) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS planned_nodes (
                                id TEXT NOT NULL PRIMARY KEY,
                                nodeNum INTEGER,
                                longName TEXT NOT NULL,
                                shortName TEXT NOT NULL,
                                role TEXT,
                                hwModel TEXT,
                                latitude REAL,
                                longitude REAL,
                                groundElevationMeters REAL,
                                antennaHeightFeet REAL,
                                txPowerDbm REAL,
                                antennaGainDbi REAL,
                                cableLossDb REAL,
                                modemPreset TEXT,
                                isVirtual INTEGER NOT NULL DEFAULT 0,
                                lastHeardTimestampMs INTEGER,
                                lastRxSnr REAL,
                                lastRxRssi INTEGER,
                                batteryLevel INTEGER,
                                notes TEXT,
                                altitude INTEGER,
                                hopsAway INTEGER,
                                viaMqtt INTEGER NOT NULL DEFAULT 0,
                                isFavorite INTEGER NOT NULL DEFAULT 0,
                                isSelf INTEGER NOT NULL DEFAULT 0,
                                isEdited INTEGER NOT NULL DEFAULT 0,
                                customColorArgb INTEGER,
                                maskLocationOnExport INTEGER NOT NULL DEFAULT 0,
                                overrideLocation INTEGER NOT NULL DEFAULT 0,
                                overrideTelemetry INTEGER NOT NULL DEFAULT 0,
                                overrideName INTEGER NOT NULL DEFAULT 0,
                                voltage REAL,
                                channelUtilization REAL,
                                airUtilTx REAL,
                                uptimeSeconds INTEGER,
                                temperature REAL,
                                relativeHumidity REAL,
                                barometricPressure REAL,
                                envVoltage REAL,
                                envCurrent REAL,
                                iaq INTEGER,
                                lux REAL,
                                windDirection INTEGER,
                                windSpeed REAL,
                                neighborLinksJson TEXT,
                                rawJson TEXT NOT NULL DEFAULT '{}',
                                isConfigLocked INTEGER NOT NULL DEFAULT 0,
                                batteryChemistry TEXT NOT NULL DEFAULT 'LI_ION',
                                batteryNominalVoltage REAL NOT NULL DEFAULT 3.7,
                                batteryCapacityMah INTEGER NOT NULL DEFAULT 9600,
                                avgCurrentDrawMa REAL NOT NULL DEFAULT 14.0,
                                solarPanelWatts REAL NOT NULL DEFAULT 6.0,
                                panelTiltDegrees INTEGER NOT NULL DEFAULT 60,
                                chargeControllerType TEXT NOT NULL DEFAULT 'MPPT',
                                controllerEfficiencyPct INTEGER NOT NULL DEFAULT 92,
                                winterHeaterWatts REAL NOT NULL DEFAULT 0.0,
                                heaterDutyCyclePct INTEGER NOT NULL DEFAULT 35,
                                winterDeratingPct INTEGER NOT NULL DEFAULT 45,
                                lastChUtilTimestampMs INTEGER NOT NULL DEFAULT 0
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_planned_nodes_nodeNum ON planned_nodes (nodeNum)")
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS telemetry_samples (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                nodeNum INTEGER NOT NULL,
                                timestampMs INTEGER NOT NULL,
                                batteryLevel INTEGER,
                                voltage REAL,
                                channelUtilization REAL,
                                airUtilTx REAL,
                                uptimeSeconds INTEGER,
                                temperatureCelsius REAL,
                                relativeHumidity REAL,
                                barometricPressure REAL,
                                envVoltage REAL,
                                envCurrent REAL,
                                iaq INTEGER,
                                lux REAL,
                                windDirection INTEGER,
                                windSpeed REAL,
                                rxSnr REAL,
                                rxRssi INTEGER
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE INDEX IF NOT EXISTS index_telemetry_samples_nodeNum_timestampMs ON telemetry_samples (nodeNum, timestampMs)")
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS gps_track_points (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                nodeNum INTEGER NOT NULL,
                                timestampMs INTEGER NOT NULL,
                                latitude REAL NOT NULL,
                                longitude REAL NOT NULL,
                                altitudeMeters INTEGER,
                                rxSnr REAL,
                                rxRssi INTEGER,
                                fromNodeName TEXT,
                                elapsedSinceLastPacketMs INTEGER,
                                rangeTestPdrPct REAL
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE INDEX IF NOT EXISTS index_gps_track_points_nodeNum_timestampMs ON gps_track_points (nodeNum, timestampMs)")
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS mesh_messages (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                packetId INTEGER NOT NULL,
                                conversationKey TEXT NOT NULL,
                                channelIndex INTEGER NOT NULL,
                                senderNodeNum INTEGER NOT NULL,
                                recipientNodeNum INTEGER NOT NULL,
                                isOutgoing INTEGER NOT NULL,
                                body TEXT NOT NULL,
                                timestampMs INTEGER NOT NULL,
                                deliveryStatus TEXT NOT NULL,
                                routingError TEXT,
                                rxSnr REAL,
                                rxRssi INTEGER,
                                hopsUsed INTEGER,
                                isRead INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE INDEX IF NOT EXISTS index_mesh_messages_packetId ON mesh_messages (packetId)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS index_mesh_messages_conversationKey ON mesh_messages (conversationKey)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS index_mesh_messages_timestampMs ON mesh_messages (timestampMs)")
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS neighbor_edges (
                                fromNodeNum INTEGER NOT NULL,
                                toNodeNum INTEGER NOT NULL,
                                snrDb REAL NOT NULL,
                                lastObservedMs INTEGER NOT NULL,
                                PRIMARY KEY(fromNodeNum, toNodeNum)
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE INDEX IF NOT EXISTS index_neighbor_edges_fromNodeNum ON neighbor_edges (fromNodeNum)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS index_neighbor_edges_toNodeNum ON neighbor_edges (toNodeNum)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS index_neighbor_edges_lastObservedMs ON neighbor_edges (lastObservedMs)")
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS traceroute_records (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                packetId INTEGER NOT NULL,
                                timestampMs INTEGER NOT NULL,
                                requesterNodeNum INTEGER NOT NULL,
                                responderNodeNum INTEGER NOT NULL,
                                hasReturnPath INTEGER NOT NULL,
                                hopsJson TEXT NOT NULL,
                                sourceNodeNum INTEGER NOT NULL DEFAULT 0,
                                targetNodeNum INTEGER NOT NULL DEFAULT 0,
                                targetNodeName TEXT NOT NULL DEFAULT '',
                                targetShortName TEXT NOT NULL DEFAULT '',
                                forwardHopNodeNumsJson TEXT NOT NULL DEFAULT '[]',
                                forwardHopSnrsJson TEXT NOT NULL DEFAULT '[]',
                                returnHopNodeNumsJson TEXT NOT NULL DEFAULT '[]',
                                returnHopSnrsJson TEXT NOT NULL DEFAULT '[]',
                                roundTripMs INTEGER,
                                isComplete INTEGER NOT NULL DEFAULT 1
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE INDEX IF NOT EXISTS index_traceroute_records_timestampMs ON traceroute_records (timestampMs)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS index_traceroute_records_responderNodeNum ON traceroute_records (responderNodeNum)")
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS radio_profiles (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                name TEXT NOT NULL,
                                createdAtMs INTEGER NOT NULL,
                                firmwareVersion TEXT,
                                hwModel TEXT,
                                role TEXT,
                                modemPreset TEXT,
                                hopLimit INTEGER,
                                txPowerDbm INTEGER,
                                region TEXT,
                                telemetryDeviceIntervalSec INTEGER,
                                telemetryEnvIntervalSec INTEGER,
                                channelsJson TEXT NOT NULL DEFAULT '[]',
                                configBlobBase64 TEXT NOT NULL DEFAULT '',
                                moduleConfigBlobBase64 TEXT NOT NULL DEFAULT '',
                                meshtasticUrl TEXT NOT NULL DEFAULT ''
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE INDEX IF NOT EXISTS index_radio_profiles_createdAtMs ON radio_profiles (createdAtMs)")
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS node_templates (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                name TEXT NOT NULL,
                                hwModel TEXT NOT NULL DEFAULT 'RAK4631',
                                mastHeightFeet REAL NOT NULL DEFAULT 30.0,
                                txPowerDbm REAL NOT NULL DEFAULT 22.0,
                                antennaGainDbi REAL NOT NULL DEFAULT 3.0,
                                cableLossDb REAL NOT NULL DEFAULT 0.5,
                                hasScreen INTEGER NOT NULL DEFAULT 0,
                                hasGps INTEGER NOT NULL DEFAULT 0,
                                batteryCapacityMah INTEGER NOT NULL DEFAULT 9600,
                                avgCurrentDrawMa REAL NOT NULL DEFAULT 14.0,
                                solarPanelWatts REAL NOT NULL DEFAULT 6.0,
                                createdAtMs INTEGER NOT NULL DEFAULT 0
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE INDEX IF NOT EXISTS index_node_templates_createdAtMs ON node_templates (createdAtMs)")
                        db.execSQL(
                            """
                            INSERT INTO planned_nodes (id, nodeNum, longName, shortName)
                            VALUES ('!b71406d8', 3071543000, 'Vinnie', 'VINN')
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.writableDatabase.close()
        helper.close()

        val db = Room.databaseBuilder(app, RfPlannerDatabase::class.java, dbName)
            .addMigrations(*RfPlannerDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        try {
            val preserved = db.plannedNodeDao().getById("!b71406d8")
            assertEquals("Vinnie", preserved?.longName)

            val upd = LiveTelemetryUpdate(
                nodeNum = 3071543000L,
                nodeId = "!b71406d8",
                noiseFloorDbm = -118,
                rssi = -70,
                snr = 8.0,
                lastHeard = 1_750_000_000L
            )
            db.plannedNodeDao().upsertLiveNode(upd)
            val updatedNode = db.plannedNodeDao().getById("!b71406d8")!!
            assertEquals(-118f, updatedNode.latestNoiseFloorDbm)
            assertEquals(-118f, updatedNode.avgNoiseFloorDbm)
            assertTrue(updatedNode.lastLocalStatsTimestampMs > 0L)

            val historyRepo = TelemetryHistoryRepository(db.telemetryHistoryDao()) { 1_750_000_000_000L }
            historyRepo.recordTelemetryUpdates(listOf(upd))
            val samples = historyRepo.getTelemetrySamplesOnce(3071543000L.toInt(), TelemetryTimeframe.ALL)
            assertEquals(1, samples.size)
            assertEquals(-118f, samples[0].noiseFloorDbm)

            val avgs = db.telemetryHistoryDao().observeAllNodeAverages(0L).first()
            assertEquals(-118.0, avgs.first().avgNoiseFloorDbm!!, 0.01)
        } finally {
            db.close()
            app.deleteDatabase(dbName)
        }
    }
}
