package us.lemesh.nodedb

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.printToString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import us.lemesh.nodedb.data.BleConnectionStatus
import us.lemesh.nodedb.data.BleSyncUiState
import us.lemesh.nodedb.data.DeviceMetrics
import us.lemesh.nodedb.data.EnvironmentMetrics
import us.lemesh.nodedb.data.MeshChannelConfig
import us.lemesh.nodedb.data.MeshMessageEntity
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.MetricSummary
import us.lemesh.nodedb.data.NodeMultiSampleAverages
import us.lemesh.nodedb.data.NodeTelemetryUiState
import us.lemesh.nodedb.data.NotificationPrefsRepository
import us.lemesh.nodedb.data.TelemetryTimeframe
import us.lemesh.nodedb.ui.CommsThreadTab
import us.lemesh.nodedb.ui.DirectoryReferenceOrigin
import us.lemesh.nodedb.ui.MeshCommsSheetContent
import us.lemesh.nodedb.ui.MeshRfWorkspaceScreen
import us.lemesh.nodedb.ui.MetricFormattedText
import us.lemesh.nodedb.ui.MetricWell
import us.lemesh.nodedb.ui.NodeDirectoryCard
import us.lemesh.nodedb.ui.NodeMapUiState
import us.lemesh.nodedb.ui.NodeTelemetryStatsScreen
import us.lemesh.nodedb.ui.TacticalStatusCard
import us.lemesh.nodedb.ui.TelemetryNodeOption
import us.lemesh.nodedb.ui.state.MapViewportState
import us.lemesh.nodedb.ui.state.WorkspaceMode
import us.lemesh.nodedb.ui.theme.HighContrastCabTacticalPalette
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.HorizonTheme
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.StandardTacticalPalette
import us.lemesh.nodedb.ui.theme.TacticalColorPalette
import us.lemesh.nodedb.ui.theme.formatMetricAnnotatedString
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class VisualReadabilityOverhaulTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun notificationPrefsRepository_persistsHighContrastCabMode(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefsFile = File(context.filesDir, "test_cab_mode_${System.nanoTime()}.preferences_pb")
        prefsFile.delete()

        val scope1 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val ds1 = PreferenceDataStoreFactory.create(scope = scope1) { prefsFile }
        val repo1 = NotificationPrefsRepository(dataStore = ds1, scope = scope1)

        assertFalse(repo1.highContrastCabModeFlow.first())
        assertFalse(repo1.highContrastCabMode.value)

        repo1.updateHighContrastCabMode(true)
        assertTrue(repo1.highContrastCabModeFlow.first())
        scope1.coroutineContext[Job]?.cancelAndJoin()

        val scope2 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val ds2 = PreferenceDataStoreFactory.create(scope = scope2) { prefsFile }
        val repo2 = NotificationPrefsRepository(dataStore = ds2, scope = scope2)
        assertTrue(repo2.highContrastCabModeFlow.first())

        repo2.updateHighContrastCabMode(false)
        assertFalse(repo2.highContrastCabModeFlow.first())
        scope2.coroutineContext[Job]?.cancelAndJoin()
        prefsFile.delete()
    }

    @Test
    fun horizonTheme_providesDistinctFourStepTonalPalettesForStandardAndCabMode() {
        var cabEnabled by mutableStateOf(false)
        var capturedPalette: TacticalColorPalette? = null
        var capturedSurfaceCard: Color? = null
        var capturedSurfaceWell: Color? = null

        composeRule.setContent {
            HorizonTheme(highContrastCabMode = cabEnabled, themeMode = us.lemesh.nodedb.ui.theme.ThemeMode.DARK) {
                capturedPalette = LocalTacticalPalette.current
                capturedSurfaceCard = HorizonColors.surfaceCard
                capturedSurfaceWell = HorizonColors.surfaceWell
            }
        }
        composeRule.waitForIdle()

        assertEquals(StandardTacticalPalette, capturedPalette)
        assertFalse(capturedPalette!!.isHighContrastCabMode)
        assertEquals(1.dp, capturedPalette!!.cardBorderWidth)
        assertEquals(Color(0xFF10202C), capturedSurfaceCard)
        assertEquals(Color(0xFF0A1720), capturedSurfaceWell)

        cabEnabled = true
        composeRule.waitForIdle()

        assertEquals(HighContrastCabTacticalPalette, capturedPalette)
        assertTrue(capturedPalette!!.isHighContrastCabMode)
        assertEquals(2.dp, capturedPalette!!.cardBorderWidth)
        assertEquals(Color(0xFF173044), capturedSurfaceCard)
        assertEquals(Color(0xFF0C1C28), capturedSurfaceWell)
        assertEquals(Color(0xFFF3FAFD), capturedPalette!!.textPrimary)
    }

    @Test
    fun formatMetricAnnotatedString_preservesVisibleCharactersAndStylesUnitSuffixes() {
        val unitColor = StandardTacticalPalette.textUnitSuffix
        val samples = listOf(
            "+12.5 dB",
            "-92 dBm",
            "72.4°F",
            "13.80 V / 450 mA",
            "18.5%",
            "4.2 km",
            "1014.2 hPa",
            "245 m ASL",
            "12.5 Wh/d"
        )
        for (sample in samples) {
            val annotated = formatMetricAnnotatedString(
                text = sample,
                unitColor = unitColor,
                unitFontSize = 12.sp
            )
            assertEquals("Visible characters must match for '$sample'", sample, annotated.text)
            assertTrue(
                "Expected at least one styled unit suffix span for '$sample'",
                annotated.spanStyles.any { it.item.color == unitColor && it.item.fontSize == 12.sp }
            )
        }

        val dash = formatMetricAnnotatedString(text = "--", unitColor = unitColor)
        assertEquals("--", dash.text)
        assertTrue(dash.spanStyles.isEmpty())
    }

    @Test
    fun tacticalStatusCardAndMetricWell_renderAndTriggerClick() {
        var clickedCount = 0
        composeRule.setContent {
            HorizonTheme(highContrastCabMode = true) {
                TacticalStatusCard(
                    statusBarColor = HorizonColors.Emerald,
                    onClick = { clickedCount++ },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("test_tactical_card")
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Relay Alpha", style = MaterialTheme.typography.titleSmall)
                        MetricWell(modifier = Modifier.testTag("test_metric_well")) {
                            MetricFormattedText(
                                text = "72.4°F",
                                style = MaterialTheme.typography.titleMedium,
                                fontSize = 18.sp,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("test_tactical_card").assertIsDisplayed().performClick()
        assertEquals(1, clickedCount)
        composeRule.onNodeWithTag("test_metric_well", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("72.4°F", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w412dp-h820dp")
    fun meshRfWorkspaceScreen_contextMenuDisplaysAndTogglesCabMode() {
        var cabMode by mutableStateOf(false)

        composeRule.setContent {
            HorizonTheme(highContrastCabMode = cabMode) {
                Box(modifier = Modifier.size(412.dp, 820.dp)) {
                    MeshRfWorkspaceScreen(
                        activeMode = WorkspaceMode.MESH,
                        viewportState = MapViewportState(),
                        meshState = NodeMapUiState(),
                        highContrastCabMode = cabMode,
                        onToggleHighContrastCabMode = { cabMode = !cabMode }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("nav_tab_tools").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tools_tile_settings").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("top_menu_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("context_menu_cab_mode_row").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("context_menu_cab_mode_toggle")
            .assertIsDisplayed()
            .assertIsOff()
            .performClick()
        composeRule.waitForIdle()

        assertTrue(cabMode)
        composeRule.onNodeWithTag("context_menu_cab_mode_toggle").assertIsOn()
    }

    @Test
    fun notificationPrefsRepository_persistsMapVisibilityFiltersAndGpxExportBuildsValidXml(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefsFile = File(context.filesDir, "test_map_filters_${System.nanoTime()}.preferences_pb")
        prefsFile.delete()

        val scope1 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val ds1 = PreferenceDataStoreFactory.create(scope = scope1) { prefsFile }
        val repo1 = NotificationPrefsRepository(dataStore = ds1, scope = scope1)

        assertFalse(repo1.mapFilterRfOnly.value)
        assertFalse(repo1.mapFilterFavoritesOnly.value)
        assertFalse(repo1.mapFilterActive24hOnly.value)

        repo1.updateMapFilterRfOnly(true)
        repo1.updateMapFilterFavoritesOnly(true)
        repo1.updateMapFilterActive24hOnly(true)
        assertTrue(repo1.mapFilterRfOnlyFlow.first())
        assertTrue(repo1.mapFilterFavoritesOnlyFlow.first())
        assertTrue(repo1.mapFilterActive24hOnlyFlow.first())
        scope1.coroutineContext[Job]?.cancelAndJoin()

        val scope2 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val ds2 = PreferenceDataStoreFactory.create(scope = scope2) { prefsFile }
        val repo2 = NotificationPrefsRepository(dataStore = ds2, scope = scope2)
        assertTrue(repo2.mapFilterRfOnlyFlow.first())
        assertTrue(repo2.mapFilterFavoritesOnlyFlow.first())
        assertTrue(repo2.mapFilterActive24hOnlyFlow.first())
        scope2.coroutineContext[Job]?.cancelAndJoin()
        prefsFile.delete()

        val gpx = us.lemesh.nodedb.data.MapExportEngine.buildSurveyTrailGpx(
            listOf(
                us.lemesh.nodedb.data.SurveyTrailPoint(
                    latitude = 42.14,
                    longitude = -80.08,
                    altitudeMeters = 220,
                    snrDb = 8.5,
                    rssiDbm = -80,
                    timestampMs = 1_750_000_000_000L,
                    nodeLabel = "ALFA"
                ),
                us.lemesh.nodedb.data.SurveyTrailPoint(
                    latitude = 42.15,
                    longitude = -80.07,
                    altitudeMeters = 235,
                    snrDb = -3.0,
                    rssiDbm = -108,
                    timestampMs = 1_750_000_060_000L,
                    nodeLabel = "BRVO"
                )
            )
        )
        assertTrue(gpx.contains("""<gpx version="1.1""""))
        assertTrue(gpx.contains("""<trkpt lat="42.140000" lon="-80.080000">"""))
        assertTrue(gpx.contains("<ele>220</ele>"))
        assertTrue(gpx.contains("<snrDb>8.5</snrDb>"))
    }

    @Test
    @Config(qualifiers = "w412dp-h820dp")
    fun telemetryCardDirectoryAndCommsBubbles_renderFahrenheitLatestFirstAndAckInCabMode() {
        val now = 1_750_000_000_000L
        val selfNode = MeshNode(
            num = 0x100L,
            id = "!00000100",
            longName = "Base Command",
            shortName = "BASE",
            isSelf = true,
            lastHeard = (now - 30_000L) / 1000L,
            rawJson = "{}"
        )
        val sensorNode = MeshNode(
            num = 0x200L,
            id = "!00000200",
            longName = "Ridge Weather Relay",
            shortName = "RDGE",
            hwModel = "RAK4631",
            role = "ROUTER",
            latitude = 42.14,
            longitude = -80.08,
            altitude = 310,
            hopsAway = 0,
            isFavorite = true,
            snr = 9.2,
            rssi = -76,
            lastHeard = (now - 120_000L) / 1000L,
            deviceMetrics = DeviceMetrics(
                batteryLevel = 91,
                voltage = 4.14,
                channelUtilization = 9.5,
                airUtilTx = 1.8,
                uptimeSeconds = 86_400L
            ),
            environmentMetrics = EnvironmentMetrics(
                temperature = 22.0, // 71.6°F
                relativeHumidity = 50.0,
                barometricPressure = 1015.0
            ),
            rawJson = "{}"
        )

        val telemetryUiState = NodeTelemetryUiState(
            nodeNum = 0x200,
            timeframe = TelemetryTimeframe.D7,
            sampleCount = 4,
            temperatureF = MetricSummary(
                latestValue = 71.6f,
                latestTimestampMs = now - 120_000L,
                windowAvg = 68.4f,
                windowMin = 64.0f,
                windowMax = 72.5f
            ),
            batteryPct = MetricSummary(
                latestValue = 91f,
                latestTimestampMs = now - 120_000L,
                windowAvg = 88.5f,
                windowMin = 84f,
                windowMax = 93f
            )
        )

        val msgsFlow = MutableStateFlow(
            listOf(
                MeshMessageEntity(
                    id = 1L,
                    packetId = 7101L,
                    conversationKey = "ch_0",
                    channelIndex = 0,
                    senderNodeNum = 0x200L,
                    recipientNodeNum = MeshMessageEntity.BROADCAST_NODE_NUM,
                    isOutgoing = false,
                    body = "Ridge clear at +9.2 dB",
                    timestampMs = now - 60_000L,
                    deliveryStatus = MeshMessageEntity.STATUS_RECEIVED,
                    rxSnr = 9.2f,
                    rxRssi = -76,
                    hopsUsed = 0,
                    isRead = true
                ),
                MeshMessageEntity(
                    id = 2L,
                    packetId = 7102L,
                    conversationKey = "ch_0",
                    channelIndex = 0,
                    senderNodeNum = 0x100L,
                    recipientNodeNum = MeshMessageEntity.BROADCAST_NODE_NUM,
                    isOutgoing = true,
                    body = "Copy that, holding station",
                    timestampMs = now - 30_000L,
                    deliveryStatus = MeshMessageEntity.STATUS_ACKED,
                    rxSnr = 8.4f,
                    hopsUsed = 1,
                    isRead = true
                )
            )
        )

        var step by mutableStateOf(0)
        var cabMode by mutableStateOf(false)
        composeRule.setContent {
            HorizonTheme(highContrastCabMode = cabMode) {
                when (step) {
                    0 -> Box(modifier = Modifier.size(412.dp, 820.dp)) {
                        NodeDirectoryCard(
                            node = sensorNode,
                            effectiveLastHeardMs = now - 120_000L,
                            referenceOrigin = DirectoryReferenceOrigin(42.1292, -80.0851, "BASE"),
                            onToggleFavorite = { _, _ -> },
                            onMapClick = {},
                            onSetTxClick = {},
                            onSetRxClick = {},
                            onLockedActionTap = {},
                            onDmClick = {},
                            onStatsClick = {},
                            nowMsOverride = now,
                            multiSampleAverages = NodeMultiSampleAverages(
                                nodeNum = 0x200,
                                sampleCount = 4,
                                avgTempC = 20.2,
                                avgBattery = 88.5,
                                avgSnr = 8.1
                            )
                        )
                    }
                    1 -> Box(modifier = Modifier.size(width = 900.dp, height = 1000.dp)) {
                        NodeTelemetryStatsScreen(
                            nodeOptions = listOf(
                                TelemetryNodeOption(
                                    nodeNum = 0x200,
                                    displayName = "Ridge Weather Relay",
                                    shortName = "RDGE",
                                    nodeIdHex = "!00000200",
                                    isFavorite = true,
                                    latestTempCelsius = 22.0f,
                                    latestBatteryPercent = 91,
                                    effectiveLastHeardMs = now - 120_000L
                                )
                            ),
                            selectedNodeNum = 0x200,
                            timeframe = TelemetryTimeframe.D7,
                            samples = emptyList(),
                            gpsPoints = emptyList(),
                            aggregateStats = null,
                            telemetryUiState = telemetryUiState,
                            activeMeshNode = sensorNode,
                            isPinnedOnMainMap = false,
                            onSelectNodeNum = {},
                            onSelectTimeframe = {},
                            onTogglePinToMainMap = {},
                            onExportCsv = {},
                            onExportJson = {},
                            onDeleteNodeHistory = {},
                            onClose = {},
                            nowProvider = { now }
                        )
                    }
                    else -> Box(modifier = Modifier.size(412.dp, 760.dp)) {
                        MeshCommsSheetContent(
                            allNodes = listOf(selfNode, sensorNode),
                            selfNode = selfNode,
                            bleSyncState = BleSyncUiState(
                                status = BleConnectionStatus.CONNECTED,
                                myNodeNum = 0x100L,
                                connectedShortName = "BASE"
                            ),
                            channels = listOf(MeshChannelConfig(0, "LongFast", "PRIMARY")),
                            summaries = emptyList(),
                            observeMessages = { msgsFlow },
                            initialTab = CommsThreadTab.CHANNELS,
                            initialChannelIndex = 0,
                            onSendMessage = { _, _, _ -> Result.success(7103L) },
                            onRetryMessage = { Result.success(7104L) },
                            onDismiss = {}
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Ridge Weather Relay").assertIsDisplayed()
        composeRule.onNodeWithText("71.6°F", substring = true).assertIsDisplayed()

        // Switch to High-Contrast Cab Mode and verify Telemetry Stats screen (Latest primary + Avg subtext)
        cabMode = true
        step = 1
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("kpi_temp_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("71.6°F").performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithText("Avg", substring = true).onFirst().performScrollTo().assertIsDisplayed()

        // Verify Comms chat bubbles render incoming & outgoing ACKed bubbles cleanly in Cab Mode
        step = 2
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("comms_message_bubble_7101").assertIsDisplayed()
        composeRule.onNodeWithTag("comms_message_bubble_7102").assertIsDisplayed()
        composeRule.onNodeWithText("Ridge clear at +9.2 dB").assertIsDisplayed()
        composeRule.onNodeWithText("Copy that, holding station").assertIsDisplayed()
    }
}
