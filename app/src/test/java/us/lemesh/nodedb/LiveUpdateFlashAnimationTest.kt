package us.lemesh.nodedb

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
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
import us.lemesh.nodedb.data.RelayBridgeEngine
import us.lemesh.nodedb.data.TelemetrySampleEntity
import us.lemesh.nodedb.data.TelemetryTimeframe
import us.lemesh.nodedb.ui.AnimatedMetricWell
import us.lemesh.nodedb.ui.LiveFlashProgressSemanticsKey
import us.lemesh.nodedb.ui.LiveFresnelMiniRibbon
import us.lemesh.nodedb.ui.NodeDirectoryCard
import us.lemesh.nodedb.ui.NodeInspectorContent
import us.lemesh.nodedb.ui.NodeSiteConfigState
import us.lemesh.nodedb.ui.NodeTelemetryStatsScreen
import us.lemesh.nodedb.ui.PinPlacementControlCluster
import us.lemesh.nodedb.ui.PinPlacementMode
import us.lemesh.nodedb.ui.SyncedStudyHeaderBadgeStrip
import us.lemesh.nodedb.ui.TacticalCardHeader
import us.lemesh.nodedb.ui.TacticalStatusCard
import us.lemesh.nodedb.ui.TelemetryNodeOption
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.LEMeshTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LiveUpdateFlashAnimationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun SemanticsNodeInteraction.readFlashProgress(): Float {
        val node = fetchSemanticsNode()
        assertTrue(
            "Expected LiveFlashProgressSemanticsKey on node ${node.config.getOrNull(SemanticsProperties.TestTag)}",
            node.config.contains(LiveFlashProgressSemanticsKey)
        )
        return node.config[LiveFlashProgressSemanticsKey]
    }

    private fun pumpComposeFrames(advanceMs: Long = 48L) {
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(advanceMs)
        composeRule.waitForIdle()
    }

    private fun buildSampleNode(
        num: Long = 0x11223344L,
        id: String = "!11223344",
        shortName: String = "ALPH",
        longName: String = "Alpha Ridge",
        battery: Int = 82,
        voltage: Double = 3.95,
        chUtil: Double = 4.2,
        airUtil: Double = 1.5,
        tempC: Double = 18.0,
        snr: Double = 6.5,
        rssi: Int = -76,
        noiseFloor: Float = -117f,
        lastHeard: Long = 1_750_000_000L
    ): MeshNode = MeshNode(
        num = num,
        id = id,
        longName = longName,
        shortName = shortName,
        hwModel = "RAK4631",
        role = "ROUTER",
        latitude = 42.1200,
        longitude = -80.1000,
        altitude = 320,
        hopsAway = 0,
        viaMqtt = false,
        snr = snr,
        rssi = rssi,
        lastHeard = lastHeard,
        latestNoiseFloorDbm = noiseFloor,
        avgNoiseFloorDbm = noiseFloor,
        lastLocalStatsTimestampMs = lastHeard * 1000L,
        deviceMetrics = DeviceMetrics(
            batteryLevel = battery,
            voltage = voltage,
            channelUtilization = chUtil,
            airUtilTx = airUtil,
            uptimeSeconds = 3600L
        ),
        environmentMetrics = EnvironmentMetrics(
            temperature = tempC,
            relativeHumidity = 52.0,
            barometricPressure = 1012.4
        ),
        rawJson = "{}"
    )

    @Test
    fun initialMountAndNodeSwitch_neverTriggerFalseFlashes() {
        var inspectedNode by mutableStateOf(buildSampleNode())
        var dirNode by mutableStateOf(buildSampleNode(num = 0x55667788L, id = "!55667788", shortName = "BETA"))
        val ribbon = RelayBridgeEngine.computeLiveFresnelRibbon(
            txLat = 42.10,
            txLon = -80.10,
            txAntennaHeightMeters = 12.0,
            rxLat = 42.14,
            rxLon = -80.05,
            rxAntennaHeightMeters = 15.0,
            freqMhz = 906.875,
            activeFollowLabel = "TX LIVE",
            nowMs = 1_000L
        ) { _, _ -> 210.0 }
        var txCfg by mutableStateOf(NodeSiteConfigState(sourceNodeKey = "!11223344", shortName = "ALPH", mastHeightFeet = 30.0))
        var rxCfg by mutableStateOf(NodeSiteConfigState(sourceNodeKey = "!55667788", shortName = "BETA", mastHeightFeet = 15.0))

        composeRule.setContent {
            LEMeshTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    NodeInspectorContent(
                        node = inspectedNode,
                        selfNode = inspectedNode,
                        isBleConnected = true,
                        noiseFloorDbm = inspectedNode.latestNoiseFloorDbm?.toInt(),
                        onEditNode = {},
                        onToggleNodeConfigLock = { _, _ -> },
                        onToggleNodeFavorite = { _, _ -> }
                    )
                    NodeDirectoryCard(
                        node = dirNode,
                        effectiveLastHeardMs = (dirNode.lastHeard ?: 0L) * 1000L,
                        referenceOrigin = null,
                        onToggleFavorite = { _, _ -> },
                        onMapClick = {},
                        onSetTxClick = {},
                        onSetRxClick = {},
                        onLockedActionTap = {},
                        onDmClick = {},
                        onStatsClick = {},
                        nowMsOverride = 1_750_000_050_000L
                    )
                    LiveFresnelMiniRibbon(
                        ribbonData = ribbon,
                        onOpenFullProfile = {}
                    )
                    PinPlacementControlCluster(
                        placementMode = PinPlacementMode.NONE,
                        hasTxSet = true,
                        hasRxSet = true,
                        testTagPrefix = "viewshed",
                        onTogglePlaceTx = {},
                        onTogglePlaceRx = {},
                        onClearPins = {},
                        txSiteConfig = txCfg,
                        rxSiteConfig = rxCfg,
                        syncTriggerKey = 100L
                    )
                    SyncedStudyHeaderBadgeStrip(
                        hasTxSet = true,
                        hasRxSet = true,
                        txSiteConfig = txCfg,
                        rxSiteConfig = rxCfg,
                        syncTriggerKey = 100L
                    )
                    AnimatedMetricWell(
                        label = "SNR",
                        value = "+6.5 dB",
                        identityKey = "test_well_${inspectedNode.stableKey}",
                        modifier = Modifier.testTag("custom_animated_well")
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Zero flash and zero UPDATED badges on initial mount
        assertEquals(0f, composeRule.onNodeWithTag("inspector_device_telemetry_card").readFlashProgress(), 0.001f)
        assertEquals(0f, composeRule.onNodeWithTag("inspector_environment_telemetry_card").readFlashProgress(), 0.001f)
        assertEquals(0f, composeRule.onNodeWithTag("inspector_rf_link_metrics_card").readFlashProgress(), 0.001f)
        assertEquals(0f, composeRule.onNodeWithTag("node_directory_card_!55667788").readFlashProgress(), 0.001f)
        assertEquals(0f, composeRule.onNodeWithTag("live_fresnel_mini_ribbon").readFlashProgress(), 0.001f)
        assertEquals(0f, composeRule.onNodeWithTag("viewshed_place_tx_button").readFlashProgress(), 0.001f)
        assertEquals(0f, composeRule.onNodeWithTag("viewshed_place_rx_button").readFlashProgress(), 0.001f)
        assertEquals(0f, composeRule.onNodeWithTag("synced_tx_rx_badge").readFlashProgress(), 0.001f)
        assertEquals(0f, composeRule.onNodeWithTag("custom_animated_well").readFlashProgress(), 0.001f)
        assertTrue(composeRule.onAllNodesWithText("UPDATED").fetchSemanticsNodes().isEmpty())

        // Switch to a completely different node identity -> still must NOT false-flash
        composeRule.mainClock.autoAdvance = false
        inspectedNode = buildSampleNode(
            num = 0x99887766L,
            id = "!99887766",
            shortName = "ZULU",
            battery = 41,
            tempC = 3.5,
            snr = -2.0,
            noiseFloor = -112f
        )
        dirNode = buildSampleNode(
            num = 0x22334455L,
            id = "!22334455",
            shortName = "ECHO",
            battery = 63
        )
        pumpComposeFrames(48L)

        assertEquals(0f, composeRule.onNodeWithTag("inspector_device_telemetry_card").readFlashProgress(), 0.001f)
        assertEquals(0f, composeRule.onNodeWithTag("inspector_environment_telemetry_card").readFlashProgress(), 0.001f)
        assertEquals(0f, composeRule.onNodeWithTag("inspector_rf_link_metrics_card").readFlashProgress(), 0.001f)
        assertEquals(0f, composeRule.onNodeWithTag("node_directory_card_!22334455").readFlashProgress(), 0.001f)
        assertEquals(0f, composeRule.onNodeWithTag("custom_animated_well").readFlashProgress(), 0.001f)
        assertTrue(composeRule.onAllNodesWithText("UPDATED").fetchSemanticsNodes().isEmpty())
    }

    @Test
    @Config(sdk = [35], qualifiers = "w412dp-h2400dp")
    fun nodeInspectorTelemetryAndRfUpdate_popsCardAndMetricWellsOnTelemetryPacket() {
        var nodeState by mutableStateOf(buildSampleNode())

        composeRule.setContent {
            LEMeshTheme {
                Column(modifier = Modifier.size(width = 412.dp, height = 2200.dp)) {
                    NodeInspectorContent(
                        node = nodeState,
                        selfNode = nodeState,
                        isBleConnected = true,
                        noiseFloorDbm = nodeState.latestNoiseFloorDbm?.toInt(),
                        onEditNode = {},
                        onToggleNodeConfigLock = { _, _ -> },
                        onToggleNodeFavorite = { _, _ -> }
                    )
                }
            }
        }
        composeRule.waitForIdle()
        assertEquals(0f, composeRule.onNodeWithTag("inspector_device_telemetry_card").readFlashProgress(), 0.001f)
        assertEquals(0f, composeRule.onNodeWithTag("inspector_rf_link_metrics_card").readFlashProgress(), 0.001f)

        composeRule.mainClock.autoAdvance = false
        nodeState = buildSampleNode(
            battery = 96,
            voltage = 4.18,
            chUtil = 12.4,
            tempC = 22.5,
            snr = 10.5,
            rssi = -64,
            noiseFloor = -121f,
            lastHeard = 1_750_000_045L
        )
        pumpComposeFrames(48L)

        assertTrue(composeRule.onNodeWithTag("inspector_device_telemetry_card").readFlashProgress() > 0.5f)
        assertTrue(composeRule.onNodeWithTag("inspector_environment_telemetry_card").readFlashProgress() > 0.5f)
        assertTrue(composeRule.onNodeWithTag("inspector_rf_link_metrics_card").readFlashProgress() > 0.5f)
        assertTrue(composeRule.onNodeWithTag("inspector_noise_floor_tile").readFlashProgress() > 0.5f)

        composeRule.onNodeWithTag("inspector_device_updated_pill", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("inspector_env_updated_pill", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("inspector_rf_updated_pill", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun liveUpdateFlash_decaysBorderHaloAt1800msAndDismissesBadgeAfter2200ms() {
        var batteryState by mutableStateOf(80)

        composeRule.setContent {
            LEMeshTheme {
                TacticalStatusCard(
                    statusBarColor = HorizonColors.Emerald,
                    updateKey = batteryState,
                    identityKey = "decay_test_card",
                    updateAccentColor = HorizonColors.Emerald,
                    modifier = Modifier.testTag("decay_test_card")
                ) {
                    Column {
                        TacticalCardHeader(
                            icon = Icons.Default.BatteryChargingFull,
                            iconTint = HorizonColors.Emerald,
                            title = "Device Telemetry",
                            updatedBadgeTestTag = "decay_test_updated_pill"
                        )
                        AnimatedMetricWell(
                            label = "Battery",
                            value = "$batteryState%",
                            identityKey = "decay_test_battery_well",
                            accentColor = HorizonColors.Emerald,
                            modifier = Modifier.testTag("decay_test_battery_well")
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        assertEquals(0f, composeRule.onNodeWithTag("decay_test_card").readFlashProgress(), 0.001f)
        assertEquals(0f, composeRule.onNodeWithTag("decay_test_battery_well").readFlashProgress(), 0.001f)
        composeRule.onNodeWithTag("decay_test_updated_pill", useUnmergedTree = true).assertDoesNotExist()

        composeRule.mainClock.autoAdvance = false
        batteryState = 97
        pumpComposeFrames(48L)

        assertTrue(composeRule.onNodeWithTag("decay_test_card").readFlashProgress() > 0.5f)
        assertTrue(composeRule.onNodeWithTag("decay_test_battery_well").readFlashProgress() > 0.5f)
        composeRule.onNodeWithTag("decay_test_updated_pill", useUnmergedTree = true).assertIsDisplayed()

        // After 1,850 ms (total 1,898 ms): border halo has completed 1,800 ms decay, badge (2,200 ms) remains visible
        pumpComposeFrames(1850L)
        assertEquals(0f, composeRule.onNodeWithTag("decay_test_card").readFlashProgress(), 0.01f)
        assertEquals(0f, composeRule.onNodeWithTag("decay_test_battery_well").readFlashProgress(), 0.01f)
        composeRule.onNodeWithTag("decay_test_updated_pill", useUnmergedTree = true).assertIsDisplayed()

        // After another 900 ms (past 2,200 ms + fadeOut): UPDATED badge vanishes
        pumpComposeFrames(900L)
        composeRule.onNodeWithTag("decay_test_updated_pill", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun nodeTelemetryStatsScreen_popsOnlyUpdatedPowerGroupAndKpiWell() {
        val nodeNum = 0x11223344
        var samplesState by mutableStateOf(
            listOf(
                TelemetrySampleEntity(
                    id = 1L,
                    nodeNum = nodeNum,
                    timestampMs = 1_750_000_000_000L,
                    batteryLevel = 80,
                    voltage = 3.92f,
                    channelUtilization = 4.0f,
                    airUtilTx = 1.2f,
                    temperatureCelsius = 16.0f,
                    relativeHumidity = 50.0f,
                    barometricPressure = 1012.0f,
                    rxSnr = 6.0f,
                    rxRssi = -78
                )
            )
        )
        var meshNodeState by mutableStateOf(buildSampleNode(battery = 80, voltage = 3.92, tempC = 16.0, snr = 6.0, rssi = -78))
        val options = listOf(
            TelemetryNodeOption(
                nodeNum = nodeNum,
                displayName = "Alpha Ridge",
                shortName = "ALPH",
                nodeIdHex = "!11223344",
                effectiveLastHeardMs = 1_750_000_000_000L
            )
        )

        composeRule.setContent {
            LEMeshTheme {
                NodeTelemetryStatsScreen(
                    nodeOptions = options,
                    selectedNodeNum = nodeNum,
                    timeframe = TelemetryTimeframe.ALL,
                    samples = samplesState,
                    gpsPoints = emptyList(),
                    aggregateStats = null,
                    isPinnedOnMainMap = false,
                    onSelectNodeNum = {},
                    onSelectTimeframe = {},
                    onTogglePinToMainMap = {},
                    onExportCsv = {},
                    onExportJson = {},
                    activeMeshNode = meshNodeState,
                    nowProvider = { 1_750_000_060_000L },
                    modifier = Modifier.size(width = 412.dp, height = 900.dp)
                )
            }
        }
        composeRule.waitForIdle()
        assertEquals(0f, composeRule.onNodeWithTag("telemetry_group_power_card").readFlashProgress(), 0.001f)
        assertEquals(0f, composeRule.onNodeWithTag("telemetry_group_environment_card").readFlashProgress(), 0.001f)
        assertEquals(0f, composeRule.onNodeWithTag("kpi_battery_card").readFlashProgress(), 0.001f)

        // Update ONLY Power & Battery readings -> Power group + Battery KPI pop while Environment stays calm
        composeRule.mainClock.autoAdvance = false
        samplesState = listOf(
            samplesState.first(),
            TelemetrySampleEntity(
                id = 2L,
                nodeNum = nodeNum,
                timestampMs = 1_750_000_045_000L,
                batteryLevel = 95,
                voltage = 4.19f
            )
        )
        meshNodeState = buildSampleNode(
            battery = 95,
            voltage = 4.19,
            tempC = 16.0,
            snr = 6.0,
            rssi = -78,
            lastHeard = 1_750_000_045L
        )
        pumpComposeFrames(48L)

        assertTrue(composeRule.onNodeWithTag("telemetry_group_power_card").readFlashProgress() > 0.5f)
        assertTrue(composeRule.onNodeWithTag("kpi_battery_card").readFlashProgress() > 0.5f)
        composeRule.onNodeWithTag("telemetry_group_power_card_updated_pill", useUnmergedTree = true).assertIsDisplayed()

        assertEquals(0f, composeRule.onNodeWithTag("telemetry_group_environment_card").readFlashProgress(), 0.001f)
        composeRule.onNodeWithTag("telemetry_group_environment_card_updated_pill", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun nodeDirectoryCard_andMapStudyControls_flashSynchronouslyOnLiveSync() {
        var dirNode by mutableStateOf(buildSampleNode(num = 0xAABBCCDDL, id = "!aabbccdd", shortName = "RIDGE", battery = 74, snr = 3.2))
        var dirLastHeardMs by mutableLongStateOf(1_750_000_000_000L)
        var ribbonData by mutableStateOf(
            RelayBridgeEngine.computeLiveFresnelRibbon(
                txLat = 42.10,
                txLon = -80.10,
                txAntennaHeightMeters = 12.0,
                rxLat = 42.14,
                rxLon = -80.05,
                rxAntennaHeightMeters = 15.0,
                freqMhz = 906.875,
                activeFollowLabel = "TX LIVE",
                nowMs = 10_000L
            ) { _, _ -> 210.0 }
        )
        var syncKey by mutableLongStateOf(1_000L)
        var txCfg by mutableStateOf(NodeSiteConfigState(sourceNodeKey = "!11223344", shortName = "ALPH", mastHeightFeet = 30.0))
        var rxCfg by mutableStateOf(NodeSiteConfigState(sourceNodeKey = "!aabbccdd", shortName = "RIDGE", mastHeightFeet = 20.0))

        composeRule.setContent {
            LEMeshTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    NodeDirectoryCard(
                        node = dirNode,
                        effectiveLastHeardMs = dirLastHeardMs,
                        referenceOrigin = null,
                        onToggleFavorite = { _, _ -> },
                        onMapClick = {},
                        onSetTxClick = {},
                        onSetRxClick = {},
                        onLockedActionTap = {},
                        onDmClick = {},
                        onStatsClick = {},
                        nowMsOverride = 1_750_000_060_000L
                    )
                    LiveFresnelMiniRibbon(
                        ribbonData = ribbonData,
                        onOpenFullProfile = {}
                    )
                    PinPlacementControlCluster(
                        placementMode = PinPlacementMode.NONE,
                        hasTxSet = true,
                        hasRxSet = true,
                        testTagPrefix = "viewshed",
                        onTogglePlaceTx = {},
                        onTogglePlaceRx = {},
                        onClearPins = {},
                        txSiteConfig = txCfg,
                        rxSiteConfig = rxCfg,
                        syncTriggerKey = syncKey
                    )
                    SyncedStudyHeaderBadgeStrip(
                        hasTxSet = true,
                        hasRxSet = true,
                        txSiteConfig = txCfg,
                        rxSiteConfig = rxCfg,
                        syncTriggerKey = syncKey
                    )
                }
            }
        }
        composeRule.waitForIdle()
        assertEquals(0f, composeRule.onNodeWithTag("node_directory_card_!aabbccdd").readFlashProgress(), 0.001f)
        assertEquals(0f, composeRule.onNodeWithTag("live_fresnel_mini_ribbon").readFlashProgress(), 0.001f)
        assertEquals(0f, composeRule.onNodeWithTag("viewshed_place_tx_button").readFlashProgress(), 0.001f)
        assertEquals(0f, composeRule.onNodeWithTag("synced_tx_rx_badge").readFlashProgress(), 0.001f)

        composeRule.mainClock.autoAdvance = false
        dirNode = buildSampleNode(num = 0xAABBCCDDL, id = "!aabbccdd", shortName = "RIDGE", battery = 89, snr = 8.4)
        dirLastHeardMs = 1_750_000_045_000L
        ribbonData = RelayBridgeEngine.computeLiveFresnelRibbon(
            txLat = 42.10,
            txLon = -80.10,
            txAntennaHeightMeters = 24.0,
            rxLat = 42.14,
            rxLon = -80.05,
            rxAntennaHeightMeters = 15.0,
            freqMhz = 906.875,
            activeFollowLabel = "TX LIVE",
            nowMs = 15_000L
        ) { _, _ -> 210.0 }
        syncKey = 2_000L
        txCfg = txCfg.copy(mastHeightFeet = 80.0)
        rxCfg = rxCfg.copy(mastHeightFeet = 40.0)
        pumpComposeFrames(48L)

        assertTrue(composeRule.onNodeWithTag("node_directory_card_!aabbccdd").readFlashProgress() > 0.5f)
        composeRule.onNodeWithTag("directory_card_updated_!aabbccdd", useUnmergedTree = true).assertIsDisplayed()
        assertTrue(composeRule.onNodeWithTag("live_fresnel_mini_ribbon").readFlashProgress() > 0.5f)
        assertTrue(composeRule.onNodeWithTag("viewshed_place_tx_button").readFlashProgress() > 0.5f)
        assertTrue(composeRule.onNodeWithTag("viewshed_place_rx_button").readFlashProgress() > 0.5f)
        assertTrue(composeRule.onNodeWithTag("synced_tx_rx_badge").readFlashProgress() > 0.5f)
    }
}
