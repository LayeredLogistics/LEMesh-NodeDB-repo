package us.lemesh.nodedb

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import us.lemesh.nodedb.data.BleSyncUiState
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.TelemetryAggregateStats
import us.lemesh.nodedb.data.TelemetryHistoryRepository
import us.lemesh.nodedb.data.TelemetryPollType
import us.lemesh.nodedb.data.TelemetryPollUiState
import us.lemesh.nodedb.data.TelemetrySampleEntity
import us.lemesh.nodedb.data.TelemetryTimeframe
import us.lemesh.nodedb.ui.NodeTelemetryStatsScreen
import us.lemesh.nodedb.ui.TelemetryNodeOption
import us.lemesh.nodedb.ui.TelemetryRecordCategory
import us.lemesh.nodedb.ui.classifySampleCategories
import us.lemesh.nodedb.ui.theme.LEMeshTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TelemetryNoiseFloorRedesignTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun repository_resolvesNoiseFloorMinMaxAvgLinkMarginAndExports() {
        val now = 1_760_000_000_000L
        val node = MeshNode(
            num = 101L,
            id = "!00000065",
            longName = "Ridge Relay",
            shortName = "RIDG",
            hwModel = "RAK4631",
            role = "ROUTER",
            latitude = 42.12,
            longitude = -80.08,
            altitude = 320,
            hopsAway = 0,
            viaMqtt = false,
            isFavorite = true,
            isSelf = false,
            snr = 7.5,
            rssi = -94,
            lastHeard = now / 1000L,
            latestNoiseFloorDbm = -112f,
            avgNoiseFloorDbm = -110f,
            lastLocalStatsTimestampMs = now,
            deviceMetrics = null,
            environmentMetrics = null,
            rawJson = "{}"
        )
        val samples = listOf(
            TelemetrySampleEntity(
                id = 1L,
                nodeNum = 101,
                timestampMs = now - 120_000L,
                rxSnr = 6.5f,
                rxRssi = -96,
                noiseFloorDbm = -115f
            ),
            TelemetrySampleEntity(
                id = 2L,
                nodeNum = 101,
                timestampMs = now - 60_000L,
                rxSnr = 7.5f,
                rxRssi = -94,
                noiseFloorDbm = -109f
            )
        )

        val resolved = TelemetryHistoryRepository.resolveNodeTelemetryUiState(
            nodeNum = 101,
            timeframe = TelemetryTimeframe.H24,
            activeMeshNode = node,
            samples = samples
        )
        assertEquals(-112f, resolved.noiseFloorDbm.latestValue ?: 0f, 0.01f)
        assertEquals(-112f, resolved.noiseFloorDbm.windowAvg ?: 0f, 0.01f)
        assertEquals(-115f, resolved.noiseFloorDbm.windowMin ?: 0f, 0.01f)
        assertEquals(-109f, resolved.noiseFloorDbm.windowMax ?: 0f, 0.01f)
        assertEquals(-94f, resolved.rssiDbm.latestValue ?: 0f, 0.01f)
        assertEquals(18, resolved.linkMarginDb)

        val fallback = TelemetryHistoryRepository.buildLiveFallbackSample(
            nodeNum = 101,
            allNodes = listOf(node),
            bleState = BleSyncUiState(),
            nowMs = now
        )
        assertNotNull(fallback)
        assertEquals(-112f, fallback?.noiseFloorDbm ?: 0f, 0.01f)

        val agg = TelemetryHistoryRepository.aggregateFromSingleSample(samples.first())
        assertEquals(-115.0, agg.avgNoiseFloorDbm ?: 0.0, 0.01)
        assertEquals(-115.0, agg.minNoiseFloorDbm ?: 0.0, 0.01)
        assertEquals(-115.0, agg.maxNoiseFloorDbm ?: 0.0, 0.01)

        val csv = TelemetryHistoryRepository.buildCsvExport("Ridge Relay", "!00000065", samples, emptyList())
        assertTrue(csv.contains("noise_floor_dbm"))
        assertTrue(csv.contains("-115.0"))

        val json = TelemetryHistoryRepository.buildJsonExport(
            nodeLabel = "Ridge Relay",
            nodeIdHex = "!00000065",
            timeframe = TelemetryTimeframe.H24,
            samples = samples,
            gpsPoints = emptyList()
        )
        assertTrue(json.contains("\"noiseFloorDbm\": -115"))
        assertTrue(TelemetryRecordCategory.RF in classifySampleCategories(samples.first()))
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp")
    fun telemetryLiveAndChartsTabs_showNoiseFloorLinkMargin_inlinePills_andDedicatedTrendChart() {
        val now = 1_760_000_000_000L
        var probedNoiseNode: Int? = null
        var tracedNode: Int? = null
        var polledDevice: Pair<Int, TelemetryPollType>? = null
        var polledEnv: Pair<Int, TelemetryPollType>? = null

        val node = MeshNode(
            num = 101L,
            id = "!00000065",
            longName = "Ridge Relay",
            shortName = "RIDG",
            hwModel = "RAK4631",
            role = "ROUTER",
            latitude = 42.12,
            longitude = -80.08,
            altitude = 320,
            hopsAway = 0,
            viaMqtt = false,
            isFavorite = false,
            isSelf = false,
            snr = 7.5,
            rssi = -94,
            lastHeard = now / 1000L,
            latestNoiseFloorDbm = -112f,
            avgNoiseFloorDbm = -110f,
            lastLocalStatsTimestampMs = now,
            deviceMetrics = null,
            environmentMetrics = null,
            rawJson = "{}"
        )
        val samples = listOf(
            TelemetrySampleEntity(
                id = 1L,
                nodeNum = 101,
                timestampMs = now - 120_000L,
                rxSnr = 6.5f,
                rxRssi = -96,
                noiseFloorDbm = -114f
            ),
            TelemetrySampleEntity(
                id = 2L,
                nodeNum = 101,
                timestampMs = now,
                rxSnr = 7.5f,
                rxRssi = -94,
                noiseFloorDbm = -112f
            )
        )

        composeRule.setContent {
            LEMeshTheme {
                Box(modifier = Modifier.size(width = 412.dp, height = 860.dp)) {
                    NodeTelemetryStatsScreen(
                        nodeOptions = listOf(
                            TelemetryNodeOption(
                                nodeNum = 101,
                                displayName = "Ridge Relay",
                                shortName = "RIDG",
                                nodeIdHex = "!00000065",
                                effectiveLastHeardMs = now
                            )
                        ),
                        selectedNodeNum = 101,
                        timeframe = TelemetryTimeframe.H24,
                        samples = samples,
                        gpsPoints = emptyList(),
                        aggregateStats = TelemetryAggregateStats(
                            sampleCount = 2,
                            avgTempC = null,
                            minTempC = null,
                            maxTempC = null,
                            avgHumidity = null,
                            minHumidity = null,
                            maxHumidity = null,
                            avgPressure = null,
                            minPressure = null,
                            maxPressure = null,
                            avgLux = null,
                            minLux = null,
                            maxLux = null,
                            avgVoltage = null,
                            minVoltage = null,
                            maxVoltage = null,
                            avgBattery = null,
                            minBattery = null,
                            maxBattery = null,
                            avgSnr = 7.0,
                            minSnr = 6.5,
                            maxSnr = 7.5,
                            avgNoiseFloorDbm = -113.0,
                            minNoiseFloorDbm = -114.0,
                            maxNoiseFloorDbm = -112.0,
                            avgRssi = -95.0,
                            minRssi = -96,
                            maxRssi = -94
                        ),
                        isPinnedOnMainMap = false,
                        activeMeshNode = node,
                        isBleConnected = true,
                        telemetryPollState = TelemetryPollUiState(),
                        onSelectNodeNum = {},
                        onSelectTimeframe = {},
                        onTogglePinToMainMap = {},
                        onExportCsv = {},
                        onExportJson = {},
                        onPollTelemetryNow = { n, t ->
                            if (t == TelemetryPollType.DEVICE) polledDevice = n to t
                            if (t == TelemetryPollType.ENVIRONMENT) polledEnv = n to t
                        },
                        onProbeSignalNoiseFloor = { probedNoiseNode = it },
                        onSendTraceroute = { tracedNode = it },
                        nowProvider = { now }
                    )
                }
            }
        }

        // Live tab: Noise Floor KPI, Link Margin, and inline Noise + Trace pills
        composeRule.onNodeWithTag("kpi_noise_floor_card").assertIsDisplayed()
        composeRule.onNodeWithText("-112 dBm").assertIsDisplayed()
        composeRule.onNodeWithText("Margin +18 dB").assertIsDisplayed()

        composeRule.onNodeWithTag("telemetry_noise_probe_pill_button").assertIsEnabled().performClick()
        composeRule.onNodeWithTag("telemetry_trace_pill_button").assertIsEnabled().performClick()
        assertEquals(101, probedNoiseNode)
        assertEquals(101, tracedNode)

        // Collapsed 1-row empty Device and Environment cards still expose clickable Poll pills
        composeRule.onNodeWithTag("kpi_battery_card").assertDoesNotExist()
        composeRule.onNodeWithTag("telemetry_poll_device_pill_button").performScrollTo().assertIsEnabled().performClick()
        assertEquals(101 to TelemetryPollType.DEVICE, polledDevice)

        composeRule.onNodeWithTag("kpi_temp_card").assertDoesNotExist()
        composeRule.onNodeWithTag("telemetry_poll_env_pill_button").performScrollTo().assertIsEnabled().performClick()
        assertEquals(101 to TelemetryPollType.ENVIRONMENT, polledEnv)

        // Open Received Telemetry Records sheet and filter by RF to verify Noise Floor log
        composeRule.onNodeWithTag("telemetry_received_records_bar").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("telemetry_records_filter_rf").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("2 / 2").onFirst().assertIsDisplayed()
        composeRule.onNodeWithTag("telemetry_records_close").performClick()
        composeRule.waitForIdle()

        // Switch to Charts tab and verify dedicated Noise Floor History trend chart & summary
        composeRule.onNodeWithTag("telemetry_tab_charts").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chart_rf_noise_floor").assertIsDisplayed()
        composeRule.onNodeWithTag("chart_noise_floor_summary").assertIsDisplayed()
        composeRule.onNodeWithText("Avg -113 dBm • Min -114 • Max -112 dBm").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp")
    fun telemetryPills_respectCooldowns_andChartsTabShowsNoiseProbeCtaWhenEmpty() {
        var chartProbeClicks = 0
        composeRule.setContent {
            LEMeshTheme {
                Box(modifier = Modifier.size(width = 412.dp, height = 860.dp)) {
                    NodeTelemetryStatsScreen(
                        nodeOptions = listOf(
                            TelemetryNodeOption(
                                nodeNum = 202,
                                displayName = "Quiet Node",
                                shortName = "QUIE",
                                nodeIdHex = "!000000ca"
                            )
                        ),
                        selectedNodeNum = 202,
                        timeframe = TelemetryTimeframe.D7,
                        samples = emptyList(),
                        gpsPoints = emptyList(),
                        aggregateStats = null,
                        isPinnedOnMainMap = false,
                        isBleConnected = true,
                        telemetryPollState = TelemetryPollUiState(
                            deviceCooldownRemainingSec = 14,
                            noiseFloorCooldownRemainingSec = 0
                        ),
                        tracerouteCooldownSec = 22,
                        onSelectNodeNum = {},
                        onSelectTimeframe = {},
                        onTogglePinToMainMap = {},
                        onExportCsv = {},
                        onExportJson = {},
                        onPollTelemetryNow = { _, _ -> },
                        onProbeSignalNoiseFloor = { chartProbeClicks++ },
                        onSendTraceroute = {}
                    )
                }
            }
        }

        // Cooldown pills are disabled with countdown text
        composeRule.onNodeWithTag("telemetry_trace_pill_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("telemetry_poll_device_pill_button").performScrollTo().assertIsNotEnabled()

        // Switch to Charts tab: Noise Floor chart shows empty probe CTA when no noise samples exist
        composeRule.onNodeWithTag("telemetry_tab_charts").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chart_rf_noise_floor").assertIsDisplayed()
        composeRule.onNodeWithTag("chart_noise_floor_probe_button").assertIsEnabled().performClick()
        assertEquals(1, chartProbeClicks)
    }
}
