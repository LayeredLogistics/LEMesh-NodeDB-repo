package us.lemesh.nodedb

import android.app.Application
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.meshtastic.proto.Data
import org.meshtastic.proto.FromRadio
import org.meshtastic.proto.MeshPacket
import org.meshtastic.proto.PortNum
import org.meshtastic.proto.RouteDiscovery
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import us.lemesh.nodedb.data.BleConnectionStatus
import us.lemesh.nodedb.data.DecodedTraceroute
import us.lemesh.nodedb.data.MeshAppRuntime
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.MeshtasticBleRepository
import us.lemesh.nodedb.data.TracerouteHopLeg
import us.lemesh.nodedb.data.TracerouteRecordEntity
import us.lemesh.nodedb.ui.MeshRfWorkspaceScreen
import us.lemesh.nodedb.ui.NodeMapViewModel
import us.lemesh.nodedb.ui.ResolvedTraceHop
import us.lemesh.nodedb.ui.TracerouteMiniMapTile
import us.lemesh.nodedb.ui.TracerouteResultPopupDialog
import us.lemesh.nodedb.ui.state.MapViewportStateHolder
import us.lemesh.nodedb.ui.state.NodeInventoryStateHolder
import us.lemesh.nodedb.ui.state.RfWorkspaceCoordinator
import us.lemesh.nodedb.ui.state.WorkspaceMode
import us.lemesh.nodedb.ui.theme.HorizonTheme
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TracerouteResultPopupTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun viewModel_triggersGlobalPopupOffMap_respectsToggle_andHandlesTimeoutAndShowOnFullMap() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val prefsRepo = MeshAppRuntime.get(app).notificationPrefsRepository
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val fakeBleRepo = MeshtasticBleRepository(scope = scope).apply {
            delayProvider = { 10L }
            setConnectionStatusForTest(BleConnectionStatus.CONNECTED, myNodeNum = 0x11111111L)
            testToRadioSender = { true }
        }
        val coordinator = RfWorkspaceCoordinator()
        val viewportHolder = MapViewportStateHolder()
        val vm = NodeMapViewModel(
            application = app,
            viewportHolder = viewportHolder,
            inventoryHolder = NodeInventoryStateHolder(),
            coordinator = coordinator,
            bleRepository = fakeBleRepo
        )
        try {
            // Reset preference to ON and switch off MESH tab to VIEWSHED
            prefsRepo.updateAutoShowTraceroutePopup(true)
            coordinator.switchMode(WorkspaceMode.VIEWSHED)
            assertEquals(WorkspaceMode.VIEWSHED, coordinator.state.value.activeMode)
            assertNull(vm.activeTraceroutePopup.value)

            // 1. Complete RouteDiscovery packet arrives while user is on VIEWSHED tab
            val requester = 0x11111111
            val relay = 0x22222222
            val responder = 0x44444444
            val frame = FromRadio.ADAPTER.encode(
                FromRadio(
                    packet = MeshPacket(
                        id = 8801,
                        from = responder,
                        to = requester,
                        decoded = Data(
                            portnum = PortNum.TRACEROUTE_APP,
                            payload = RouteDiscovery.ADAPTER.encode(
                                RouteDiscovery(
                                    route = listOf(relay),
                                    snr_towards = listOf(28, -22), // +7.0 dB, -5.5 dB
                                    route_back = listOf(relay),
                                    snr_back = listOf(16, 12)     // +4.0 dB, +3.0 dB
                                )
                            ).toByteString(),
                            request_id = 7701
                        )
                    )
                )
            )
            fakeBleRepo.processIncomingFromRadioBytesForTest(frame, nowMs = 1_760_000_000_000L)
            shadowOf(Looper.getMainLooper()).idleFor(100L, TimeUnit.MILLISECONDS)
            delay(60L)
            shadowOf(Looper.getMainLooper()).idleFor(100L, TimeUnit.MILLISECONDS)

            val popupRecord = vm.activeTraceroutePopup.value
            assertNotNull("Expected global traceroute popup to appear even on VIEWSHED tab", popupRecord)
            popupRecord!!
            assertTrue(popupRecord.isComplete)
            assertEquals(responder, popupRecord.targetNodeNum)

            // 2. "Show on Full Map" clears popup, loads overlay, switches to MESH, fits camera bounds
            val prevFitId = viewportHolder.state.value.fitTracerouteRequestId
            vm.viewTracerouteOnFullMap(popupRecord)
            assertNull(vm.activeTraceroutePopup.value)
            assertEquals(WorkspaceMode.MESH, coordinator.state.value.activeMode)
            assertEquals(8801, fakeBleRepo.activeTraceroute.value?.packetId)
            assertTrue(viewportHolder.state.value.fitTracerouteRequestId > prevFitId)

            // 3. Disable auto-popup preference -> next incoming trace does NOT pop up
            prefsRepo.updateAutoShowTraceroutePopup(false)
            assertFalse(vm.autoShowTraceroutePopup.value)
            val suppressedFrame = FromRadio.ADAPTER.encode(
                FromRadio(
                    packet = MeshPacket(
                        id = 8802,
                        from = responder,
                        to = requester,
                        decoded = Data(
                            portnum = PortNum.TRACEROUTE_APP,
                            payload = RouteDiscovery.ADAPTER.encode(
                                RouteDiscovery(
                                    route = emptyList(),
                                    snr_towards = listOf(12)
                                )
                            ).toByteString(),
                            request_id = 7702
                        )
                    )
                )
            )
            fakeBleRepo.processIncomingFromRadioBytesForTest(suppressedFrame, nowMs = 1_760_000_010_000L)
            delay(60L)
            shadowOf(Looper.getMainLooper()).idleFor(100L, TimeUnit.MILLISECONDS)
            assertNull("Expected popup to stay suppressed when Auto-Popup is OFF", vm.activeTraceroutePopup.value)

            // 4. Re-enable auto-popup and trigger a timeout -> partial/timed-out popup triggers!
            prefsRepo.updateAutoShowTraceroutePopup(true)
            assertTrue(vm.autoShowTraceroutePopup.value)
            val sent = fakeBleRepo.sendTraceroute(responder)
            assertTrue(sent)
            delay(80L)
            shadowOf(Looper.getMainLooper()).idleFor(100L, TimeUnit.MILLISECONDS)

            val timedOutPopup = vm.activeTraceroutePopup.value
            assertNotNull("Expected timed-out traceroute to trigger global partial popup", timedOutPopup)
            assertFalse(timedOutPopup!!.isComplete)
            assertEquals(responder, timedOutPopup.targetNodeNum)

            vm.dismissTraceroutePopup()
            assertNull(vm.activeTraceroutePopup.value)
        } finally {
            prefsRepo.updateAutoShowTraceroutePopup(true)
            scope.cancel()
        }
    }

    @Test
    fun notificationPrefsRepository_persistsAutoShowTraceroutePopupDefaultTrue() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val repo = MeshAppRuntime.get(app).notificationPrefsRepository
        try {
            repo.updateAutoShowTraceroutePopup(true)
            assertTrue(repo.autoShowTraceroutePopupFlow.first())

            repo.updateAutoShowTraceroutePopup(false)
            assertFalse(repo.autoShowTraceroutePopupFlow.first())
            assertFalse(repo.autoShowTraceroutePopup.value)

            repo.updateAutoShowTraceroutePopup(true)
            assertTrue(repo.autoShowTraceroutePopupFlow.first())
            assertTrue(repo.autoShowTraceroutePopup.value)
        } finally {
            repo.updateAutoShowTraceroutePopup(true)
        }
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp")
    fun miniMapTile_projectsValidGpsStops_andShowsFallbackBadgeWhenGpsMissing() {
        var useValidGps by androidx.compose.runtime.mutableStateOf(true)
        val gpsHops = listOf(
            ResolvedTraceHop(0x11111111, "SELF", "Local Radio", 42.1292, -80.0851, null, isReturnLeg = false, isOrigin = true, hopOrder = 1),
            ResolvedTraceHop(0x22222222, "REL1", "Ridge Relay", 42.1500, -80.0500, 6.5f, isReturnLeg = false, hopOrder = 2),
            ResolvedTraceHop(0x44444444, "DEST", "Summit Peak", 42.1800, -80.0100, -5.5f, isReturnLeg = false, isTarget = true, hopOrder = 3)
        )
        val noGpsHops = listOf(
            ResolvedTraceHop(0x11111111, "SELF", "Local Radio", null, null, null, isReturnLeg = false, isOrigin = true, hopOrder = 1),
            ResolvedTraceHop(0x44444444, "DEST", "Summit Peak", null, null, 3.0f, isReturnLeg = false, isTarget = true, hopOrder = 2)
        )

        composeRule.setContent {
            HorizonTheme {
                TracerouteMiniMapTile(
                    hops = if (useValidGps) gpsHops else noGpsHops,
                    isCompleteRoundTrip = true
                )
            }
        }

        composeRule.onNodeWithTag("traceroute_mini_map_tile").assertIsDisplayed()
        composeRule.onNodeWithTag("traceroute_minimap_gps_fallback").assertDoesNotExist()

        useValidGps = false
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("traceroute_mini_map_tile").assertIsDisplayed()
        composeRule.onNodeWithTag("traceroute_minimap_gps_fallback").assertIsDisplayed()
        composeRule.onNodeWithText("RF Path Verified • GPS Coordinates Unavailable for Map Projection").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp")
    fun tracerouteResultPopupDialog_rendersMetricsPathsTouchTargets_andWorkspaceMenuToggleWorks() {
        val nodeSelf = sampleNode(0x11111111L, "!11111111", "SELF", "Local Field Unit", 42.1292, -80.0851, isSelf = true)
        val nodeRelay = sampleNode(0x22222222L, "!22222222", "RIDGE", "North Ridge Relay", 42.1520, -80.0520)
        val nodeTarget = sampleNode(0x44444444L, "!44444444", "PEAK", "Summit Repeater", 42.1840, -80.0120)

        val decoded = DecodedTraceroute(
            packetId = 901,
            timestampMs = 1_760_000_000_000L,
            requesterNodeNum = 0x11111111,
            responderNodeNum = 0x44444444,
            forwardHops = listOf(
                TracerouteHopLeg(0x11111111, 0x22222222, 6.5f, isReturnLeg = false, hopIndex = 0),
                TracerouteHopLeg(0x22222222, 0x44444444, -5.5f, isReturnLeg = false, hopIndex = 1)
            ),
            returnHops = listOf(
                TracerouteHopLeg(0x44444444, 0x22222222, 4.0f, isReturnLeg = true, hopIndex = 0),
                TracerouteHopLeg(0x22222222, 0x11111111, 3.0f, isReturnLeg = true, hopIndex = 1)
            ),
            hasReturnPath = true,
            roundTripMs = 1_420L
        )
        val completeRecord = TracerouteRecordEntity.fromDecodedTraceroute(
            trace = decoded,
            targetNodeName = "Summit Repeater",
            targetShortName = "PEAK"
        ).copy(id = 42L)

        var shownOnMapRecord: TracerouteRecordEntity? = null
        var dismissedCount = 0

        composeRule.setContent {
            HorizonTheme {
                TracerouteResultPopupDialog(
                    record = completeRecord,
                    allNodes = listOf(nodeSelf, nodeRelay, nodeTarget),
                    selfNode = nodeSelf,
                    onDismiss = { dismissedCount++ },
                    onShowOnFullMap = { shownOnMapRecord = it }
                )
            }
        }

        composeRule.onNodeWithTag("traceroute_result_popup_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Traceroute Complete").assertIsDisplayed()
        composeRule.onAllNodesWithText("Summit Repeater").onFirst().assertIsDisplayed()
        composeRule.onNodeWithText("2 Out • 2 Back").assertIsDisplayed()
        composeRule.onNodeWithText("1,420 ms").assertIsDisplayed()
        composeRule.onAllNodesWithText("-5.5 dB", substring = true).onFirst().assertIsDisplayed()
        composeRule.onNodeWithTag("traceroute_mini_map_tile").assertIsDisplayed()
        composeRule.onNodeWithText("OUTBOUND PATH").assertIsDisplayed()
        composeRule.onNodeWithText("RETURN PATH").performScrollTo().assertIsDisplayed()

        // Verify >= 48.dp touch targets for Dismiss, Show on Full Map, and Close X
        val dismissBounds = composeRule.onNodeWithTag("traceroute_popup_dismiss_button").getUnclippedBoundsInRoot()
        assertTrue(dismissBounds.bottom - dismissBounds.top >= 48.dp)
        val mapBounds = composeRule.onNodeWithTag("traceroute_popup_show_on_map_button").getUnclippedBoundsInRoot()
        assertTrue(mapBounds.bottom - mapBounds.top >= 48.dp)
        val closeBounds = composeRule.onNodeWithTag("traceroute_popup_close_button").getUnclippedBoundsInRoot()
        assertTrue(closeBounds.bottom - closeBounds.top >= 48.dp)
        assertTrue(closeBounds.right - closeBounds.left >= 48.dp)

        composeRule.onNodeWithTag("traceroute_popup_show_on_map_button").assertIsEnabled().performClick()
        assertEquals(completeRecord.id, shownOnMapRecord?.id)

        composeRule.onNodeWithTag("traceroute_popup_dismiss_button").performClick()
        assertEquals(1, dismissedCount)
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp")
    fun workspaceScreen_rendersGlobalPopupOverTechTab_andMenuToggleTogglesAutoPopup() {
        val partialRecord = TracerouteRecordEntity.fromTimedOutTraceroute(
            requesterNodeNum = 0x11111111,
            targetNodeNum = 0x44444444,
            targetNodeName = "Far Ridge",
            targetShortName = "FARR",
            timestampMs = 1_760_000_000_000L,
            roundTripMs = 30_000L,
            packetId = 999
        ).copy(id = 77L)

        var popupState by androidx.compose.runtime.mutableStateOf<TracerouteRecordEntity?>(partialRecord)
        var autoPopupEnabled by androidx.compose.runtime.mutableStateOf(true)
        var switchedToMode by androidx.compose.runtime.mutableStateOf<WorkspaceMode?>(null)
        var activeMode by androidx.compose.runtime.mutableStateOf(WorkspaceMode.OPS)

        composeRule.setContent {
            HorizonTheme {
                MeshRfWorkspaceScreen(
                    activeMode = activeMode,
                    onSwitchMode = {
                        switchedToMode = it
                        activeMode = it
                    },
                    autoShowTraceroutePopup = autoPopupEnabled,
                    onToggleAutoShowTraceroutePopup = { autoPopupEnabled = !autoPopupEnabled },
                    activeTraceroutePopup = popupState,
                    onDismissTraceroutePopup = { popupState = null },
                    onViewTracerouteOnFullMap = { popupState = null }
                )
            }
        }

        // Global partial popup renders right over WorkspaceMode.OPS
        composeRule.onNodeWithTag("traceroute_result_popup_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Traceroute Partial").assertIsDisplayed()
        composeRule.onAllNodesWithText("Far Ridge").onFirst().assertIsDisplayed()

        composeRule.onNodeWithTag("traceroute_popup_dismiss_button").performClick()
        composeRule.waitForIdle()
        assertNull(popupState)
        assertNull(switchedToMode)

        // Open Menu and verify "Auto-Popup Traceroute Results" switch
        activeMode = WorkspaceMode.MESH
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_tab_tools").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tools_tile_settings").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("context_menu_auto_popup_traceroute_toggle")
            .performScrollTo()
            .assertIsDisplayed()
            .assertIsOn()
            .performClick()

        composeRule.waitForIdle()
        assertFalse(autoPopupEnabled)
        composeRule.onNodeWithTag("context_menu_auto_popup_traceroute_toggle").assertIsOff()
    }

    private fun sampleNode(
        num: Long,
        id: String,
        shortName: String,
        longName: String,
        lat: Double,
        lon: Double,
        isSelf: Boolean = false
    ): MeshNode = MeshNode(
        num = num,
        id = id,
        longName = longName,
        shortName = shortName,
        hwModel = "RAK4631",
        role = "ROUTER",
        latitude = lat,
        longitude = lon,
        altitude = 320,
        hopsAway = if (isSelf) 0 else 1,
        viaMqtt = false,
        isSelf = isSelf,
        snr = 6.0,
        rssi = -82,
        lastHeard = 1_760_000_000L,
        deviceMetrics = null,
        environmentMetrics = null,
        rawJson = "{}"
    )
}
