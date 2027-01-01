package us.lemesh.nodedb

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import us.lemesh.nodedb.data.DeviceMetrics
import us.lemesh.nodedb.data.EnvironmentMetrics
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.NodeDetailTimeframes
import us.lemesh.nodedb.data.NodeMetricGroup
import us.lemesh.nodedb.data.NodeMetricSnapshots
import us.lemesh.nodedb.data.TelemetryHistoryMerger
import us.lemesh.nodedb.data.TelemetrySampleEntity
import us.lemesh.nodedb.data.TelemetryTimeframe
import us.lemesh.nodedb.data.parseTelemetrySamples
import us.lemesh.nodedb.network.LemReadApiParser
import us.lemesh.nodedb.ui.NodeInspectorContent
import us.lemesh.nodedb.ui.TelemetryDeepDiveScreen
import us.lemesh.nodedb.ui.theme.LEMeshTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NodeMetricPhase2Test {

    @get:Rule
    val composeRule = createComposeRule()

    private val node = MeshNode(
        num = 0x11223344L,
        id = "!11223344",
        longName = "Ridge Relay",
        shortName = "RDGE",
        hopsAway = 0,
        viaMqtt = false,
        snr = 6.5,
        rssi = -81,
        lastHeard = 1_750_000_000L,
        deviceMetrics = DeviceMetrics(
            batteryLevel = 82,
            voltage = 4.05,
            channelUtilization = 12.0,
            airUtilTx = 3.1,
            uptimeSeconds = 3600L
        ),
        environmentMetrics = EnvironmentMetrics(
            temperature = 21.0,
            relativeHumidity = 48.0,
            barometricPressure = 1013.2
        ),
        rawJson = "{}"
    )

    @Test
    fun timeframeIncludesOneHourAndKeepsLongerRanges() {
        assertEquals(
            listOf(TelemetryTimeframe.H1, TelemetryTimeframe.H24, TelemetryTimeframe.D7, TelemetryTimeframe.D30),
            NodeDetailTimeframes
        )
        assertEquals(3_600_000L, TelemetryTimeframe.H1.durationMs)
    }

    @Test
    fun mergerPrefersLocalSamplesAndKeepsRemoteOnlyPoints() {
        val local = listOf(
            TelemetrySampleEntity(nodeNum = 1, timestampMs = 1_000L, batteryLevel = 80, rxSnr = 5f)
        )
        val remote = listOf(
            TelemetrySampleEntity(nodeNum = 1, timestampMs = 1_010L, batteryLevel = 10, rxSnr = 1f),
            TelemetrySampleEntity(nodeNum = 1, timestampMs = 90_000L, batteryLevel = 70, rxSnr = 4f)
        )
        val merged = TelemetryHistoryMerger.merge(local, remote)
        assertEquals(2, merged.size)
        assertEquals(80, merged.first().batteryLevel)
        assertEquals(70, merged.last().batteryLevel)
    }

    @Test
    fun apiParserReadsHistoryPointsForCharts() {
        val json = """
            {
              "node":"!11223344",
              "points":[
                {"at":"2026-01-01T00:00:00Z","batteryLevel":77,"voltage":4.01,"snr":5.5,"temperature":20.5,"channelUtilization":11.2},
                {"at":1735689900,"battery":74,"chUtil":14.0,"airUtilTx":2.4}
              ]
            }
        """.trimIndent()
        val samples = LemReadApiParser.parseTelemetrySamples(json, 0x11223344)
        assertEquals(2, samples.size)
        assertEquals(77, samples[0].batteryLevel)
        assertEquals(5.5f, samples[0].rxSnr)
        assertEquals(74, samples[1].batteryLevel)
        assertEquals(14.0f, samples[1].channelUtilization)
    }

    @Test
    fun tileSnapshotsUsePlainLanguageStatus() {
        val tiles = NodeMetricSnapshots.tiles(node, emptyList(), showAdvancedDetails = false)
        assertEquals(listOf("RF Link", "Power", "Environment", "Airtime"), tiles.map { it.group.title })
        assertEquals("Good", tiles[0].headline)
        assertEquals("82%", tiles[1].headline)
        assertEquals("Quiet", tiles[3].headline)
        assertTrue(tiles.all { it.advancedDetail == null })
    }

    @Test
    fun nodeDetailShowsFourTilesAndActionsWithoutSwitcher() {
        var opened: NodeMetricGroup? = null
        composeRule.setContent {
            LEMeshTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    androidx.compose.runtime.CompositionLocalProvider(
                        us.lemesh.nodedb.ui.LocalOpenNodeMetricDeepDive provides { opened = it }
                    ) {
                        NodeInspectorContent(
                            node = node,
                            selfNode = null,
                            isBleConnected = true,
                            onSendTraceroute = {},
                            onMessageNode = {},
                            onOpenRemoteAdmin = {},
                            onToggleNodeFavorite = { _, _ -> },
                            onToggleNodeConfigLock = { _, _ -> },
                            onPollTelemetryNow = { _, _ -> }
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("node_detail_metric_tiles").assertIsDisplayed()
        composeRule.onNodeWithTag("node_metric_tile_rf").assertIsDisplayed()
        composeRule.onNodeWithTag("node_metric_tile_power").assertIsDisplayed()
        composeRule.onNodeWithTag("node_metric_tile_environment").assertIsDisplayed()
        composeRule.onNodeWithTag("node_metric_tile_airtime").assertIsDisplayed()
        composeRule.onNodeWithTag("telemetry_switch_node_button").assertDoesNotExist()
        composeRule.onNodeWithTag("inspector_send_traceroute_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("inspector_send_dm_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("inspector_remote_admin_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("inspector_config_lock_toggle").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("node_metric_tile_power").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(NodeMetricGroup.POWER, opened)
    }

    @Test
    fun deepDiveShowsRangeChipsAndMinAvgMax() {
        val samples = listOf(
            TelemetrySampleEntity(nodeNum = 0x11223344, timestampMs = 1_000L, batteryLevel = 70, voltage = 3.9f),
            TelemetrySampleEntity(nodeNum = 0x11223344, timestampMs = 2_000L, batteryLevel = 80, voltage = 4.1f)
        )
        var selected = TelemetryTimeframe.H24
        composeRule.setContent {
            LEMeshTheme {
                TelemetryDeepDiveScreen(
                    node = node,
                    group = NodeMetricGroup.POWER,
                    samples = samples,
                    timeframe = selected,
                    onSelectTimeframe = { selected = it },
                    onClose = {},
                    showAdvancedDetails = true
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("telemetry_deep_dive_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("telemetry_deep_dive_range_1h").assertIsDisplayed()
        composeRule.onNodeWithTag("telemetry_deep_dive_range_24h").assertIsDisplayed()
        composeRule.onNodeWithTag("telemetry_deep_dive_range_7d").assertIsDisplayed()
        composeRule.onNodeWithTag("telemetry_deep_dive_range_30d").assertIsDisplayed()
        composeRule.onNodeWithTag("telemetry_switch_node_button").assertDoesNotExist()
        composeRule.onNodeWithText("Min 70%   Avg 75%   Max 80%").assertIsDisplayed()
        composeRule.onNodeWithTag("telemetry_deep_dive_range_1h").performClick()
        composeRule.waitForIdle()
        assertEquals(TelemetryTimeframe.H1, selected)
    }
}
