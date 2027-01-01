package us.lemesh.nodedb

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.delay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import us.lemesh.nodedb.data.BleConnectionStatus
import us.lemesh.nodedb.data.BleSyncUiState
import us.lemesh.nodedb.data.DeviceMetrics
import us.lemesh.nodedb.data.DriveTestLoggerEngine
import us.lemesh.nodedb.data.DriveTestPingInterval
import us.lemesh.nodedb.data.LivePacketEvent
import us.lemesh.nodedb.data.LiveSyncStatus
import us.lemesh.nodedb.data.LiveSyncUiState
import us.lemesh.nodedb.data.LiveTravelTelemetry
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.MeshProbeReplyEvent
import us.lemesh.nodedb.data.NodeTriageEvaluator
import us.lemesh.nodedb.data.NodeVoltageSampleRow
import us.lemesh.nodedb.data.RfBenchProbeStatus
import us.lemesh.nodedb.data.RfBenchStressState
import us.lemesh.nodedb.data.RfBenchStressTester
import us.lemesh.nodedb.data.SurveyTrailPoint
import us.lemesh.nodedb.data.SurveyTrailState
import us.lemesh.nodedb.data.TriageCategory
import us.lemesh.nodedb.data.TriageFilter
import us.lemesh.nodedb.data.TriageSeverity
import us.lemesh.nodedb.ui.BridgeUiState
import us.lemesh.nodedb.ui.MeshRfWorkspaceScreen
import us.lemesh.nodedb.ui.NodeMapUiState
import us.lemesh.nodedb.ui.OpsTabScreen
import us.lemesh.nodedb.ui.ViewshedUiState
import us.lemesh.nodedb.ui.state.MapViewportState
import us.lemesh.nodedb.ui.state.WorkspaceMode
import us.lemesh.nodedb.ui.theme.HorizonTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OpsTabScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleNode(
        num: Long = 0x101L,
        id: String = "!00000101",
        shortName: String = "TEST",
        longName: String = "Test Node",
        role: String? = "CLIENT",
        isFavorite: Boolean = false,
        viaMqtt: Boolean = false,
        hopsAway: Int? = 0,
        snr: Double? = 6.5,
        rssi: Int? = -88,
        lastHeard: Long? = null,
        voltage: Double? = 4.10,
        batteryPct: Int? = 90,
        chUtil: Double? = 5.0
    ): MeshNode = MeshNode(
        id = id,
        num = num,
        shortName = shortName,
        longName = longName,
        role = role,
        isFavorite = isFavorite,
        viaMqtt = viaMqtt,
        hopsAway = hopsAway,
        snr = snr,
        rssi = rssi,
        lastHeard = lastHeard,
        deviceMetrics = DeviceMetrics(
            batteryLevel = batteryPct,
            voltage = voltage,
            channelUtilization = chUtil
        )
    )

    @Test
    @Config(qualifiers = "w412dp-h840dp")
    fun workspaceNav_renamesFifthTabToOps_andKeepsTopChromeWithoutMapControls() {
        var activeMode by mutableStateOf(WorkspaceMode.MESH)

        composeRule.setContent {
            HorizonTheme {
                Box(modifier = Modifier.size(width = 412.dp, height = 840.dp)) {
                    MeshRfWorkspaceScreen(
                        activeMode = activeMode,
                        viewportState = MapViewportState(),
                        meshState = NodeMapUiState(allNodes = listOf(sampleNode())),
                        viewshedState = ViewshedUiState(),
                        bridgeState = BridgeUiState(),
                        bleSyncState = BleSyncUiState(status = BleConnectionStatus.OFFLINE),
                        liveSyncState = LiveSyncUiState(status = LiveSyncStatus.OFFLINE),
                        onSwitchMode = { activeMode = it }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("nav_tab_tools").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_ops").assertDoesNotExist()
        composeRule.onNodeWithTag("nav_tab_tools").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tools_tile_survey").performClick()
        composeRule.waitForIdle()

        assertEquals(WorkspaceMode.OPS, activeMode)
        composeRule.onNodeWithTag("ops_tab_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("ops_compact_list").assertIsDisplayed()
        composeRule.onNodeWithTag("unified_horizon_top_card").assertIsDisplayed()
        composeRule.onNodeWithTag("map_control_pill").assertDoesNotExist()
        composeRule.onNodeWithTag("tactical_bottom_drawer").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w800dp-h900dp")
    fun opsTabScreen_unfoldedWideLayoutUsesTwoColumnGridAndNavigationRail() {
        composeRule.setContent {
            HorizonTheme {
                Box(modifier = Modifier.size(width = 800.dp, height = 900.dp)) {
                    MeshRfWorkspaceScreen(
                        activeMode = WorkspaceMode.OPS,
                        viewportState = MapViewportState(),
                        meshState = NodeMapUiState(allNodes = listOf(sampleNode())),
                        viewshedState = ViewshedUiState(),
                        bridgeState = BridgeUiState(),
                        bleSyncState = BleSyncUiState(status = BleConnectionStatus.CONNECTED),
                        liveSyncState = LiveSyncUiState(status = LiveSyncStatus.OFFLINE),
                        onSwitchMode = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("nav_tab_tools").assertIsDisplayed()
        composeRule.onNodeWithTag("ops_wide_two_column_grid").assertIsDisplayed()
        composeRule.onNodeWithTag("ops_triage_section").assertIsDisplayed()
        composeRule.onNodeWithTag("ops_drivetest_section").assertIsDisplayed()
        composeRule.onNodeWithTag("ops_bench_section").assertIsDisplayed()
    }

    @Test
    fun nodeTriageEvaluator_flagsPowerSilentAndWeakRfWithCorrectSeverity() {
        val nowMs = 1_760_000_000_000L
        val criticalVoltNode = sampleNode(
            num = 0x10L,
            id = "!00000010",
            shortName = "CRIT",
            longName = "Critical Battery",
            voltage = 3.35,
            batteryPct = 15
        )
        val sagDropNode = sampleNode(
            num = 0x20L,
            id = "!00000020",
            shortName = "SAG6",
            longName = "Solar Sagging",
            voltage = 3.65,
            batteryPct = 40
        )
        val silentCriticalRouter = sampleNode(
            num = 0x30L,
            id = "!00000030",
            shortName = "RTR1",
            longName = "Silent Router",
            role = "ROUTER",
            lastHeard = (nowMs - 26L * 3_600_000L) / 1000L,
            voltage = 4.1
        )
        val weakDirectNeighbor = sampleNode(
            num = 0x40L,
            id = "!00000040",
            shortName = "WEAK",
            longName = "Noisy Neighbor",
            hopsAway = 0,
            viaMqtt = false,
            snr = -11.5,
            chUtil = 31.0,
            voltage = 4.15
        )
        val healthyNode = sampleNode(
            num = 0x50L,
            id = "!00000050",
            shortName = "GOOD",
            longName = "Healthy Relay",
            role = "ROUTER",
            lastHeard = (nowMs - 300_000L) / 1000L,
            voltage = 4.18,
            batteryPct = 95,
            snr = 9.0,
            chUtil = 4.0
        )

        val voltage6hHistory = mapOf(
            0x20 to listOf(
                NodeVoltageSampleRow(nodeNum = 0x20, timestampMs = nowMs - 4L * 3_600_000L, voltage = 3.92f),
                NodeVoltageSampleRow(nodeNum = 0x20, timestampMs = nowMs - 60_000L, voltage = 3.65f)
            )
        )

        val alerts = NodeTriageEvaluator.evaluate(
            nodes = listOf(healthyNode, weakDirectNeighbor, sagDropNode, silentCriticalRouter, criticalVoltNode),
            voltageHistory6hByNodeNum = voltage6hHistory,
            nowMs = nowMs
        )

        assertEquals(4, alerts.size)
        assertTrue(alerts.none { it.node.num == healthyNode.num })

        val critAlert = alerts.first { it.node.num == criticalVoltNode.num }
        assertEquals(TriageSeverity.CRITICAL, critAlert.severity)
        assertTrue(TriageCategory.POWER_SOLAR in critAlert.categories)

        val sagAlert = alerts.first { it.node.num == sagDropNode.num }
        assertEquals(TriageSeverity.WARNING, sagAlert.severity)
        assertTrue(TriageCategory.POWER_SOLAR in sagAlert.categories)

        val silentAlert = alerts.first { it.node.num == silentCriticalRouter.num }
        assertEquals(TriageSeverity.CRITICAL, silentAlert.severity)
        assertTrue(TriageCategory.SILENT_OFFLINE in silentAlert.categories)

        val weakAlert = alerts.first { it.node.num == weakDirectNeighbor.num }
        assertEquals(TriageSeverity.WARNING, weakAlert.severity)
        assertTrue(TriageCategory.WEAK_RF in weakAlert.categories)

        assertEquals(2, NodeTriageEvaluator.filterAlerts(alerts, TriageFilter.POWER_SOLAR).size)
        assertEquals(1, NodeTriageEvaluator.filterAlerts(alerts, TriageFilter.SILENT_OFFLINE).size)
        assertEquals(1, NodeTriageEvaluator.filterAlerts(alerts, TriageFilter.WEAK_RF).size)
    }

    @Test
    @Config(qualifiers = "w412dp-h840dp")
    fun opsTabScreen_triageFiltersAndRowTapOpensInspectorOrShowsNominalCard() {
        val nowMs = System.currentTimeMillis()
        val lowVolt = sampleNode(
            num = 0x111L,
            id = "!00000111",
            shortName = "LOWV",
            longName = "Low Voltage Node",
            voltage = 3.35,
            batteryPct = 18
        )
        val weakNeighbor = sampleNode(
            num = 0x222L,
            id = "!00000222",
            shortName = "CHOK",
            longName = "Congested Neighbor",
            hopsAway = 0,
            viaMqtt = false,
            snr = -9.5,
            chUtil = 28.0
        )

        var nodes by mutableStateOf(listOf(lowVolt, weakNeighbor))
        var inspectedNode: MeshNode? = null

        composeRule.setContent {
            HorizonTheme {
                Box(modifier = Modifier.size(width = 412.dp, height = 840.dp)) {
                    OpsTabScreen(
                        allNodes = nodes,
                        bleSyncState = BleSyncUiState(status = BleConnectionStatus.CONNECTED),
                        bleLiveNodeLastHeardMs = mapOf(0x111 to nowMs, 0x222 to nowMs),
                        onInspectNode = { inspectedNode = it }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("triage_alert_row_${lowVolt.stableKey}").assertIsDisplayed()
        composeRule.onNodeWithTag("triage_alert_row_${weakNeighbor.stableKey}").assertIsDisplayed()

        composeRule.onNodeWithTag("triage_filter_weak_rf").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("triage_alert_row_${lowVolt.stableKey}").assertDoesNotExist()
        composeRule.onNodeWithTag("triage_alert_row_${weakNeighbor.stableKey}").assertIsDisplayed()

        composeRule.onNodeWithTag("triage_alert_row_${weakNeighbor.stableKey}").performClick()
        composeRule.waitForIdle()
        assertEquals(weakNeighbor.stableKey, inspectedNode?.stableKey)

        // When zero alerts exist, shows calm Emerald "All Monitored Nodes Nominal"
        nodes = listOf(sampleNode(num = 0x333L, id = "!00000333", voltage = 4.15, snr = 8.0, chUtil = 4.0))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("triage_nominal_card").assertIsDisplayed()
        composeRule.onNodeWithText("All Monitored Nodes Nominal").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w412dp-h840dp")
    fun driveTestLogger_exportsCsvWithRequiredColumnsAndFiltersTargetPackets() {
        val targetRouter = sampleNode(
            num = 0x555L,
            id = "!00000555",
            shortName = "RTR5",
            longName = "Summit Router",
            role = "ROUTER"
        )
        val trailPoints = listOf(
            SurveyTrailPoint(
                latitude = 42.123456,
                longitude = -80.123456,
                altitudeMeters = 245,
                snrDb = 6.5,
                rssiDbm = -88,
                timestampMs = 1_760_000_000_000L,
                nodeLabel = "MY",
                fromNodeName = "RTR5",
                speedMps = 13.4112f,
                hopsUsed = 0
            )
        )
        val packetFirehose = listOf(
            LivePacketEvent(
                id = 1L,
                timestampMs = 1_760_000_001_000L,
                fromNodeNum = 0x555,
                fromDisplayName = "RTR5",
                toNodeNum = 0x100,
                portNum = 1,
                portName = "TEXT_MESSAGE_APP",
                rxSnr = 7.0f,
                rxRssi = -84,
                hopStart = 3,
                hopLimit = 3,
                decodedSummary = "Beacon",
                isRoutingError = false,
                routingErrorName = null,
                rawHex = "",
                rawBase64 = "",
                wireFieldBreakdown = emptyList()
            ),
            LivePacketEvent(
                id = 2L,
                timestampMs = 1_760_000_002_000L,
                fromNodeNum = 0x999,
                fromDisplayName = "OTHR",
                toNodeNum = 0x100,
                portNum = 1,
                portName = "TEXT_MESSAGE_APP",
                rxSnr = -14.0f,
                rxRssi = -119,
                hopStart = 3,
                hopLimit = 1,
                decodedSummary = "Other",
                isRoutingError = false,
                routingErrorName = null,
                rawHex = "",
                rawBase64 = "",
                wireFieldBreakdown = emptyList()
            )
        )

        val metricsFiltered = DriveTestLoggerEngine.computeMetrics(
            points = trailPoints,
            packetFirehose = packetFirehose,
            myNodeNum = 0x100L,
            targetNodeNum = 0x555L,
            nowMs = 1_760_000_005_000L
        )
        assertEquals(7.0, metricsFiltered.lastRxSnrDb ?: -99.0, 1e-3)
        assertEquals("RTR5", metricsFiltered.lastRxFromLabel)

        var exportedCsv: String? = null
        var plotToggledTo: Boolean? = null
        var pingIntervalSelected: DriveTestPingInterval? = null

        composeRule.setContent {
            HorizonTheme {
                Box(modifier = Modifier.size(width = 412.dp, height = 840.dp)) {
                    OpsTabScreen(
                        allNodes = listOf(targetRouter),
                        bleSyncState = BleSyncUiState(status = BleConnectionStatus.CONNECTED, myNodeNum = 0x100L),
                        surveyTrailState = SurveyTrailState(
                            isRecording = true,
                            points = trailPoints,
                            targetNodeNumFilter = 0x555L,
                            plotOnMap = true
                        ),
                        liveTravelTelemetry = LiveTravelTelemetry(
                            latitude = 42.123456,
                            longitude = -80.123456,
                            horizontalAccuracyMeters = 5.0f,
                            hasLocationPermission = true
                        ),
                        packetFirehose = packetFirehose,
                        onToggleDriveTestPlotOnMap = { plotToggledTo = it },
                        onSelectDriveTestPingInterval = { pingIntervalSelected = it },
                        onExportDriveTestCsvOverride = { csv, _ -> exportedCsv = csv }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("ops_drivetest_plot_toggle").performScrollTo().performClick()
        assertEquals(false, plotToggledTo)

        composeRule.onNodeWithTag("ops_drivetest_ping_every_30s").performScrollTo().performClick()
        assertEquals(DriveTestPingInterval.EVERY_30S, pingIntervalSelected)

        composeRule.onNodeWithTag("ops_drivetest_export_csv_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertNotNull(exportedCsv)
        val lines = exportedCsv!!.trim().lines()
        assertEquals("timestamp,lat,lon,alt_m,speed_mph,target_node,snr_db,rssi_dbm,hops", lines[0])
        assertTrue(lines[1].contains("42.123456,-80.123456,245,30.0,RTR5,6.5,-88,0"))
    }

    @Test
    fun rfBenchStressTester_computesPdrSnrRttJitterAndSupportsAbort(): Unit = runBlocking {
        val replies = MutableSharedFlow<MeshProbeReplyEvent>(extraBufferCapacity = 32)
        val sentPacketIds = mutableListOf<Int>()
        var fakeClockMs = 1_760_000_000_000L

        val tester = RfBenchStressTester(
            scope = this,
            probeReplies = replies,
            sendProbe = { _, packetId ->
                sentPacketIds.add(packetId)
                // Reply cleanly on first 4 probes; let 5th time out
                if (sentPacketIds.size <= 4) {
                    val snr = 2.0f + sentPacketIds.size
                    val rttOffset = (sentPacketIds.size * 50L)
                    replies.tryEmit(
                        MeshProbeReplyEvent(
                            requestId = packetId.toLong() and 0xFFFFFFFFL,
                            fromNodeNum = 0x777L,
                            rxSnr = snr,
                            rxRssi = -86,
                            hopsUsed = 1,
                            isAck = true,
                            isError = false,
                            timestampMs = fakeClockMs + 100L + rttOffset
                        )
                    )
                }
                true
            },
            clockMs = { fakeClockMs },
            delayProvider = { ms ->
                fakeClockMs += ms
                delay(5L)
            },
            probeIntervalMs = 20L,
            probeTimeoutMs = 40L
        )

        tester.selectTargetNode(0x777L)
        tester.selectBurstCount(5)
        assertTrue(tester.startBurst())

        withTimeout(3_000L) {
            while (tester.state.value.isRunning || tester.state.value.probes.any { it.status == RfBenchProbeStatus.PENDING }) {
                delay(10L)
            }
        }

        val finished = tester.state.value
        assertEquals(5, finished.sentCount)
        assertEquals(4, finished.ackedCount)
        assertEquals(1, finished.droppedCount)
        assertEquals(80f, finished.pdrPct ?: -1f, 0.1f)
        assertNotNull(finished.avgSnrDb)
        assertNotNull(finished.avgRttMs)
        assertNotNull(finished.jitterMs)

        // Verify abort transitions immediately
        tester.startBurst(0x777L, 10)
        delay(10L)
        tester.abortBurst()
        val aborted = tester.state.value
        assertFalse(aborted.isRunning)
        assertTrue(aborted.aborted)
        tester.dispose()
    }

    @Test
    @Config(qualifiers = "w412dp-h840dp")
    fun opsTabScreen_rendersRfBenchKpisNoiseFloorAndSparklineCanvas() {
        val peer = sampleNode(num = 0x777L, id = "!00000777", shortName = "BNCH", longName = "Bench Peer")
        val probes = listOf(
            us.lemesh.nodedb.data.RfBenchProbeSample(
                index = 0,
                packetId = 1,
                status = RfBenchProbeStatus.ACKED,
                sentAtMs = 1_000L,
                rttMs = 120L,
                snrDb = 6.5,
                rssiDbm = -82
            ),
            us.lemesh.nodedb.data.RfBenchProbeSample(
                index = 1,
                packetId = 2,
                status = RfBenchProbeStatus.DROPPED,
                sentAtMs = 5_000L,
                errorReason = "Timeout"
            )
        )
        var selectedBurst = 5

        composeRule.setContent {
            HorizonTheme {
                Box(modifier = Modifier.size(width = 412.dp, height = 840.dp)) {
                    OpsTabScreen(
                        allNodes = listOf(peer),
                        bleSyncState = BleSyncUiState(
                            status = BleConnectionStatus.CONNECTED,
                            currentNoiseFloorDbm = -114,
                            isNoiseFloorEstimated = false
                        ),
                        rfBenchStressState = RfBenchStressState(
                            targetNodeNum = 0x777L,
                            burstCount = 5,
                            probes = probes,
                            statusMessage = "Burst complete: 1/2 ACKed"
                        ),
                        onSelectRfBenchBurstCount = { selectedBurst = it }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("ops_compact_list").performScrollToKey("ops_bench")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ops_bench_kpi_pdr").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("50%").assertIsDisplayed()
        composeRule.onNodeWithTag("ops_bench_kpi_noise").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("-114 dBm").assertIsDisplayed()
        composeRule.onNodeWithTag("ops_bench_sparkline_canvas").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("ops_bench_burst_20").performScrollTo().performClick()
        assertEquals(20, selectedBurst)
    }
}
