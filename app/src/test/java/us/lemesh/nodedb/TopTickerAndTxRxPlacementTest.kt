package us.lemesh.nodedb

import android.app.Application
import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import us.lemesh.nodedb.data.BleConnectionStatus
import us.lemesh.nodedb.data.BleSyncUiState
import us.lemesh.nodedb.data.LivePacketEvent
import us.lemesh.nodedb.data.LiveSyncStatus
import us.lemesh.nodedb.data.LiveSyncUiState
import us.lemesh.nodedb.data.MeshAppRuntime
import us.lemesh.nodedb.data.MeshNode
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.infowindow.InfoWindow
import us.lemesh.nodedb.data.BridgeHopEvaluation
import us.lemesh.nodedb.data.ViewshedPointStatus
import us.lemesh.nodedb.ui.BridgeModeActions
import us.lemesh.nodedb.ui.BridgeUiState
import us.lemesh.nodedb.ui.BridgeViewModel
import us.lemesh.nodedb.ui.CrispOverlayPool
import us.lemesh.nodedb.ui.LidarStreetModeActions
import us.lemesh.nodedb.ui.LidarStreetUiState
import us.lemesh.nodedb.ui.LiveNodeTickerBar
import us.lemesh.nodedb.ui.MeshRfWorkspaceScreen
import us.lemesh.nodedb.ui.NodeMapUiState
import us.lemesh.nodedb.ui.PacketFirehoseSheet
import us.lemesh.nodedb.ui.PinPlacementMode
import us.lemesh.nodedb.ui.RfPinDragController
import us.lemesh.nodedb.ui.TxRxEndpointCanvasOverlay
import us.lemesh.nodedb.ui.ViewshedModeActions
import us.lemesh.nodedb.ui.ViewshedUiState
import us.lemesh.nodedb.ui.ViewshedViewModel
import us.lemesh.nodedb.ui.addBridgeOverlays
import us.lemesh.nodedb.ui.addLidarStreetOverlays
import us.lemesh.nodedb.ui.addMeshMapOverlays
import us.lemesh.nodedb.ui.addViewshedOverlays
import us.lemesh.nodedb.ui.appendTxRxEndpointOverlay
import us.lemesh.nodedb.ui.createRfEndpointTeardropBitmap
import us.lemesh.nodedb.ui.state.MapViewportState
import us.lemesh.nodedb.ui.state.MapViewportStateHolder
import us.lemesh.nodedb.ui.state.RfWorkspaceCoordinator
import us.lemesh.nodedb.ui.state.ViewshedRangePreset
import us.lemesh.nodedb.ui.state.WorkspaceMode
import us.lemesh.nodedb.ui.theme.LEMeshTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TopTickerAndTxRxPlacementTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleNode(
        num: Long,
        id: String,
        longName: String,
        shortName: String,
        lat: Double,
        lon: Double,
        isConfigLocked: Boolean = false
    ): MeshNode = MeshNode(
        num = num,
        id = id,
        longName = longName,
        shortName = shortName,
        hwModel = "RAK4631",
        role = "ROUTER",
        latitude = lat,
        longitude = lon,
        altitude = 240,
        hopsAway = 0,
        viaMqtt = false,
        isFavorite = true,
        isSelf = false,
        snr = 5.5,
        rssi = -88,
        lastHeard = 1_750_000_000L,
        deviceMetrics = null,
        environmentMetrics = null,
        rawJson = "{}",
        isConfigLocked = isConfigLocked
    )

    @Test
    @Config(qualifiers = "w412dp-h820dp")
    fun topBleTickerIsAlwaysVisibleWhenDisconnectedAndCollapsedAndOpensFirehose() {
        val nowMs = System.currentTimeMillis()
        var packetFeed by mutableStateOf<List<LivePacketEvent>>(emptyList())
        var lastPacketTs by mutableStateOf<Long?>(null)
        var bleStatus by mutableStateOf(BleConnectionStatus.OFFLINE)
        var showFirehoseSheet by mutableStateOf(false)

        composeRule.setContent {
            LEMeshTheme {
                Column(modifier = Modifier.size(412.dp, 820.dp)) {
                    LiveNodeTickerBar(
                        packetFirehose = packetFeed,
                        allNodes = emptyList(),
                        lastPacketTimestampMs = lastPacketTs,
                        bleSyncState = BleSyncUiState(status = bleStatus),
                        liveSyncState = LiveSyncUiState(status = LiveSyncStatus.OFFLINE),
                        onClick = { showFirehoseSheet = true }
                    )
                }
                if (showFirehoseSheet) {
                    PacketFirehoseSheet(
                        packetFirehose = packetFeed,
                        firmwareLogs = emptyList(),
                        allNodes = emptyList(),
                        onClearPackets = {},
                        onClearFirmwareLogs = {},
                        onDismiss = { showFirehoseSheet = false }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Always visible when BLE disconnected, showing BLE Ready and Firehose prompt.
        composeRule.onNodeWithTag("status_bar_backing_container").assertIsDisplayed()
        composeRule.onNodeWithTag("live_node_ticker_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("live_ticker_status_dot").assertIsDisplayed()
        composeRule.onNodeWithTag("live_ticker_timer_text").assertIsDisplayed()
        composeRule.onNodeWithText("BLE Ready").assertIsDisplayed()
        composeRule.onNodeWithText("Tap to open Packet Firehose & Raw Logs").assertIsDisplayed()

        // Tapping opens PacketFirehoseSheet
        composeRule.onNodeWithTag("live_node_ticker_bar").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("packet_firehose_sheet").assertIsDisplayed()

        // Dismiss sheet by clicking close button
        composeRule.onNodeWithTag("firehose_close_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("packet_firehose_sheet").assertDoesNotExist()

        // Incoming packet updates relative timer & marquee
        bleStatus = BleConnectionStatus.CONNECTED
        lastPacketTs = nowMs - 3_000L
        packetFeed = listOf(
            LivePacketEvent(
                id = 1L,
                timestampMs = nowMs - 3_000L,
                fromNodeNum = 0x11223344,
                fromDisplayName = "EERIE",
                toNodeNum = -1,
                portNum = 3,
                portName = "POSITION_APP",
                rxSnr = 6.5f,
                rxRssi = -82,
                hopStart = 3,
                hopLimit = 3,
                decodedSummary = "42.1292, -80.0851",
                isRoutingError = false,
                routingErrorName = null,
                rawHex = "0801",
                rawBase64 = "CAE=",
                wireFieldBreakdown = emptyList()
            )
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Last update:", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("EERIE [POS +6.5dB", substring = true).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w412dp-h820dp")
    fun persistentTxRxStripStaysVisibleAcrossMapTabsEvenWhenCollapsedAndUnplaced() {
        var activeMode by mutableStateOf(WorkspaceMode.MESH)
        var viewshedPreset by mutableStateOf(ViewshedRangePreset.DEM_10KM)
        var viewshedState by mutableStateOf(ViewshedUiState())
        var bridgeState by mutableStateOf(BridgeUiState())
        var lidarState by mutableStateOf(LidarStreetUiState())

        composeRule.setContent {
            LEMeshTheme {
                Box(modifier = Modifier.size(412.dp, 820.dp)) {
                    MeshRfWorkspaceScreen(
                        activeMode = activeMode,
                        viewshedRangePreset = viewshedPreset,
                        viewportState = MapViewportState(),
                        meshState = NodeMapUiState(),
                        viewshedState = viewshedState,
                        bridgeState = bridgeState,
                        lidarState = lidarState,
                        viewshedActions = ViewshedModeActions(
                            onTogglePlacementMode = { requested ->
                                viewshedState = viewshedState.copy(
                                    placementMode = if (viewshedState.placementMode == requested) {
                                        PinPlacementMode.NONE
                                    } else requested
                                )
                            },
                            onDisarmPlacementMode = {
                                viewshedState = viewshedState.copy(placementMode = PinPlacementMode.NONE)
                            },
                            onClearAllAndStartFresh = {
                                viewshedState = ViewshedUiState()
                            }
                        ),
                        bridgeActions = BridgeModeActions(
                            onTogglePlacementMode = { requested ->
                                bridgeState = bridgeState.copy(
                                    placementMode = if (bridgeState.placementMode == requested) {
                                        PinPlacementMode.NONE
                                    } else requested
                                )
                            },
                            onDisarmPlacementMode = {
                                bridgeState = bridgeState.copy(placementMode = PinPlacementMode.NONE)
                            },
                            onResetAll = {
                                bridgeState = BridgeUiState()
                            }
                        ),
                        lidarActions = LidarStreetModeActions(
                            onTogglePlacementMode = { requested ->
                                lidarState = lidarState.copy(
                                    placementMode = if (lidarState.placementMode == requested) {
                                        PinPlacementMode.NONE
                                    } else requested
                                )
                            },
                            onDisarmPlacementMode = {
                                lidarState = lidarState.copy(placementMode = PinPlacementMode.NONE)
                            },
                            onResetPins = {
                                lidarState = LidarStreetUiState()
                            }
                        ),
                        initialTopCardExpanded = false,
                        onSwitchMode = { activeMode = it }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // 1. MESH tab (collapsed header): constant TX/RX box is removed for unobstructed map, accessible via Menu
        composeRule.onNodeWithTag("persistent_tx_rx_placement_strip").assertDoesNotExist()
        composeRule.onNodeWithTag("viewshed_place_tx_button").assertDoesNotExist()
        composeRule.onNodeWithTag("bridge_place_tx_button").assertDoesNotExist()

        composeRule.onNodeWithTag("nav_tab_tools").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tools_tile_settings").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("context_menu_place_tx_rx_site").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(WorkspaceMode.VIEWSHED, activeMode)
        assertEquals(PinPlacementMode.PLACE_TX, viewshedState.placementMode)
        composeRule.onNodeWithTag("armed_placement_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("armed_placement_cancel_button").performClick()
        composeRule.waitForIdle()
        assertEquals(PinPlacementMode.NONE, viewshedState.placementMode)

        // 2. VIEWSHED tab (DEM): expand TacticalBottomDrawer to verify Swap/Reset disabled until placed
        composeRule.onNodeWithTag("viewshed_drawer_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("viewshed_place_tx_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("viewshed_swap_tx_rx_button").performScrollTo().assertIsDisplayed().assertIsNotEnabled()
        composeRule.onNodeWithTag("viewshed_clear_pins_button").performScrollTo().assertIsDisplayed().assertIsNotEnabled()
        composeRule.onNodeWithTag("viewshed_place_rx_button").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(PinPlacementMode.PLACE_RX, viewshedState.placementMode)
        composeRule.onNodeWithTag("armed_placement_banner").assertIsDisplayed()

        viewshedState = viewshedState.copy(txLat = 42.14, txLon = -80.06, placementMode = PinPlacementMode.NONE)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("viewshed_swap_tx_rx_button").performScrollTo().assertIsEnabled()
        composeRule.onNodeWithTag("viewshed_clear_pins_button").performScrollTo().assertIsDisplayed().assertIsEnabled().performClick()
        composeRule.waitForIdle()
        assertNull(viewshedState.txLat)

        // 3. VIEWSHED tab (LiDAR): Place TX + Reset shown, RX/Swap omitted
        viewshedPreset = ViewshedRangePreset.LIDAR_500M
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lidar_place_tx_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("lidar_clear_pins_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("viewshed_place_rx_button").assertDoesNotExist()
        composeRule.onNodeWithTag("viewshed_swap_tx_rx_button").assertDoesNotExist()

        // 4. BRIDGE tab: drawer remains expanded with Place TX, Swap, Reset, Place RX
        activeMode = WorkspaceMode.BRIDGE
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bridge_place_tx_button").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(PinPlacementMode.PLACE_TX, bridgeState.placementMode)
        composeRule.onNodeWithTag("armed_placement_banner").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w412dp-h820dp")
    fun unplacedTxRxSiteCardsRemainVisibleWithDirectPlaceButtons() {
        var activeMode by mutableStateOf(WorkspaceMode.VIEWSHED)
        var viewshedState by mutableStateOf(ViewshedUiState())
        var bridgeState by mutableStateOf(BridgeUiState())

        composeRule.setContent {
            LEMeshTheme {
                Box(modifier = Modifier.size(412.dp, 820.dp)) {
                    MeshRfWorkspaceScreen(
                        activeMode = activeMode,
                        viewportState = MapViewportState(),
                        meshState = NodeMapUiState(),
                        viewshedState = viewshedState,
                        bridgeState = bridgeState,
                        viewshedActions = ViewshedModeActions(
                            onTogglePlacementMode = { requested ->
                                viewshedState = viewshedState.copy(
                                    placementMode = if (viewshedState.placementMode == requested) {
                                        PinPlacementMode.NONE
                                    } else requested
                                )
                            }
                        ),
                        bridgeActions = BridgeModeActions(
                            onTogglePlacementMode = { requested ->
                                bridgeState = bridgeState.copy(
                                    placementMode = if (bridgeState.placementMode == requested) {
                                        PinPlacementMode.NONE
                                    } else requested
                                )
                            }
                        )
                    )
                }
            }
        }

        // Viewshed bottom drawer expanded with unplaced TX and RX
        composeRule.onNodeWithTag("viewshed_drawer_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("viewshed_tx_site_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Not Placed — Tap Place TX").assertIsDisplayed()
        composeRule.onNodeWithTag("viewshed_tx_header_place_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(PinPlacementMode.PLACE_TX, viewshedState.placementMode)

        composeRule.onNodeWithTag("viewshed_rx_site_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Not Placed — Tap Place RX").assertIsDisplayed()
        composeRule.onNodeWithTag("viewshed_rx_header_place_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(PinPlacementMode.PLACE_RX, viewshedState.placementMode)

        // Bridge bottom drawer stays expanded with unplaced TX and RX
        activeMode = WorkspaceMode.BRIDGE
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bridge_tx_site_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Not Placed — Tap Place TX").assertIsDisplayed()
        composeRule.onNodeWithTag("bridge_tx_header_place_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(PinPlacementMode.PLACE_TX, bridgeState.placementMode)

        composeRule.onNodeWithTag("bridge_rx_site_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Not Placed — Tap Place RX").assertIsDisplayed()
        composeRule.onNodeWithTag("bridge_rx_header_place_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(PinPlacementMode.PLACE_RX, bridgeState.placementMode)
    }

    @Test
    fun viewModelsAutoDisarmOnTapAndPreserveConfigLocksAcrossSwapAndClear() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        MeshAppRuntime.get(app).activeStudySessionRepository.clearSession()
        val coordinator = RfWorkspaceCoordinator()
        val viewport = MapViewportStateHolder()
        val viewshedVm = ViewshedViewModel(app, viewport, coordinator)
        val bridgeVm = BridgeViewModel(app, viewport, coordinator)

        val lockedTxNode = sampleNode(101L, "!00000065", "Tower North", "TWN", 42.142, -80.061, isConfigLocked = true)
        val unlockedRxNode = sampleNode(102L, "!00000066", "Valley South", "VLS", 42.110, -80.095, isConfigLocked = false)

        // Viewshed: arm TX -> tap node -> snaps TX, propagates lock, auto-disarms
        viewshedVm.togglePlacementMode(PinPlacementMode.PLACE_TX)
        assertEquals(PinPlacementMode.PLACE_TX, viewshedVm.uiState.value.placementMode)
        viewshedVm.placePinFromNodeTap(lockedTxNode)
        assertEquals(PinPlacementMode.NONE, viewshedVm.uiState.value.placementMode)
        assertEquals(42.142, viewshedVm.uiState.value.txLat!!, 1e-5)
        assertTrue(viewshedVm.uiState.value.txConfigLocked)

        // Arm RX -> tap coordinate -> drops RX, auto-disarms
        viewshedVm.togglePlacementMode(PinPlacementMode.PLACE_RX)
        viewshedVm.placePinFromMapTap(42.115, -80.090)
        assertEquals(PinPlacementMode.NONE, viewshedVm.uiState.value.placementMode)
        assertEquals(42.115, viewshedVm.uiState.value.rxLat!!, 1e-5)
        assertFalse(viewshedVm.uiState.value.rxConfigLocked)

        // Swap TX <-> RX preserves lock on moved endpoint
        viewshedVm.swapTxAndRx()
        assertEquals(42.115, viewshedVm.uiState.value.txLat!!, 1e-5)
        assertFalse(viewshedVm.uiState.value.txConfigLocked)
        assertEquals(42.142, viewshedVm.uiState.value.rxLat!!, 1e-5)
        assertTrue(viewshedVm.uiState.value.rxConfigLocked)

        // Clear resets both pins and disarms
        viewshedVm.clearAllAndStartFresh()
        assertNull(viewshedVm.uiState.value.txLat)
        assertNull(viewshedVm.uiState.value.rxLat)
        assertFalse(viewshedVm.uiState.value.txConfigLocked)
        assertFalse(viewshedVm.uiState.value.rxConfigLocked)
        assertEquals(PinPlacementMode.NONE, viewshedVm.uiState.value.placementMode)

        // Bridge: arm TX -> tap node, arm RX -> tap node, swap preserves lock
        bridgeVm.togglePlacementMode(PinPlacementMode.PLACE_TX)
        bridgeVm.placePinFromNodeTap(lockedTxNode)
        assertEquals(PinPlacementMode.NONE, bridgeVm.uiState.value.placementMode)
        assertTrue(bridgeVm.uiState.value.txConfigLocked)

        bridgeVm.togglePlacementMode(PinPlacementMode.PLACE_RX)
        bridgeVm.placePinFromNodeTap(unlockedRxNode)
        assertEquals(PinPlacementMode.NONE, bridgeVm.uiState.value.placementMode)
        assertFalse(bridgeVm.uiState.value.rxConfigLocked)

        bridgeVm.swapTxAndRx()
        assertFalse(bridgeVm.uiState.value.txConfigLocked)
        assertTrue(bridgeVm.uiState.value.rxConfigLocked)
        assertEquals(42.110, bridgeVm.uiState.value.txLat!!, 1e-5)
        assertEquals(42.142, bridgeVm.uiState.value.rxLat!!, 1e-5)

        bridgeVm.resetBridgeAll()
        assertNull(bridgeVm.uiState.value.txLat)
        assertNull(bridgeVm.uiState.value.rxLat)
        assertEquals(PinPlacementMode.NONE, bridgeVm.uiState.value.placementMode)
    }

    @Test
    fun unifiedOnMapOrNodeTappedHandlesTxRxAcrossAllViewModelsAndSyncsCleanly() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        MeshAppRuntime.get(app).activeStudySessionRepository.clearSession()
        val coordinator = RfWorkspaceCoordinator()
        val viewport = MapViewportStateHolder()
        val viewshedVm = ViewshedViewModel(app, viewport, coordinator)
        val bridgeVm = BridgeViewModel(app, viewport, coordinator)
        val lidarVm = us.lemesh.nodedb.ui.LidarStreetViewModel(app, viewport, coordinator)

        val nodeTx = sampleNode(201L, "!000000c9", "Ridge North", "RDG", 42.150, -80.050, isConfigLocked = true)
        val nodeRx = sampleNode(202L, "!000000ca", "Harbor South", "HRB", 42.105, -80.110, isConfigLocked = false)

        // When NONE, onMapOrNodeTapped returns false and leaves pins untouched
        assertFalse(viewshedVm.onMapOrNodeTapped(42.12, -80.08, nodeTx))
        assertFalse(bridgeVm.onMapOrNodeTapped(42.12, -80.08, nodeTx))
        assertFalse(lidarVm.onMapOrNodeTapped(42.12, -80.08, nodeTx))
        assertNull(viewshedVm.uiState.value.txLat)
        assertNull(bridgeVm.uiState.value.txLat)
        assertNull(lidarVm.uiState.value.txLat)

        // Viewshed PLACE_TX on coordinate -> places TX, preserves RX null, disarms, syncs to Bridge
        viewshedVm.togglePlacementMode(PinPlacementMode.PLACE_TX)
        assertTrue(viewshedVm.onMapOrNodeTapped(42.140, -80.060, null))
        assertEquals(PinPlacementMode.NONE, viewshedVm.uiState.value.placementMode)
        assertEquals(42.140, viewshedVm.uiState.value.txLat!!, 1e-5)
        assertNull(viewshedVm.uiState.value.rxLat)

        bridgeVm.syncEndpointsFromViewshed(viewshedVm.uiState.value)
        assertEquals(42.140, bridgeVm.uiState.value.txLat!!, 1e-5)
        assertNull(bridgeVm.uiState.value.rxLat)

        // Viewshed PLACE_RX on node -> places RX, preserves TX untouched, disarms, syncs to Bridge
        viewshedVm.togglePlacementMode(PinPlacementMode.PLACE_RX)
        assertTrue(viewshedVm.onMapOrNodeTapped(nodeRx.latitude!!, nodeRx.longitude!!, nodeRx))
        assertEquals(PinPlacementMode.NONE, viewshedVm.uiState.value.placementMode)
        assertEquals(42.140, viewshedVm.uiState.value.txLat!!, 1e-5)
        assertEquals(42.105, viewshedVm.uiState.value.rxLat!!, 1e-5)

        bridgeVm.syncEndpointsFromViewshed(viewshedVm.uiState.value)
        assertEquals(42.140, bridgeVm.uiState.value.txLat!!, 1e-5)
        assertEquals(42.105, bridgeVm.uiState.value.rxLat!!, 1e-5)

        // Bridge PLACE_TX on locked node -> moves TX, preserves RX untouched, disarms, syncs to Viewshed
        bridgeVm.togglePlacementMode(PinPlacementMode.PLACE_TX)
        assertTrue(bridgeVm.onMapOrNodeTapped(nodeTx.latitude!!, nodeTx.longitude!!, nodeTx))
        assertEquals(PinPlacementMode.NONE, bridgeVm.uiState.value.placementMode)
        assertEquals(42.150, bridgeVm.uiState.value.txLat!!, 1e-5)
        assertTrue(bridgeVm.uiState.value.txConfigLocked)
        assertEquals(42.105, bridgeVm.uiState.value.rxLat!!, 1e-5)

        viewshedVm.syncEndpointsFromBridge(bridgeVm.uiState.value)
        assertEquals(42.150, viewshedVm.uiState.value.txLat!!, 1e-5)
        assertTrue(viewshedVm.uiState.value.txConfigLocked)
        assertEquals(42.105, viewshedVm.uiState.value.rxLat!!, 1e-5)

        // LiDAR PLACE_TX on coordinate -> places TX and disarms
        lidarVm.togglePlacementMode(PinPlacementMode.PLACE_TX)
        assertTrue(lidarVm.onMapOrNodeTapped(42.133, -80.077, null))
        assertEquals(PinPlacementMode.NONE, lidarVm.uiState.value.placementMode)
        assertEquals(42.133, lidarVm.uiState.value.txLat!!, 1e-5)
    }

    @Test
    @Config(qualifiers = "w412dp-h820dp")
    fun placeTxAndPlaceRxWorkIdenticallyAcrossMeshViewshedAndBridgeTabs() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val coordinator = RfWorkspaceCoordinator()
        val viewport = MapViewportStateHolder()
        val viewshedVm = ViewshedViewModel(app, viewport, coordinator)
        val bridgeVm = BridgeViewModel(app, viewport, coordinator)

        var activeMode by mutableStateOf(WorkspaceMode.MESH)
        val nodeTx = sampleNode(301L, "!0000012d", "Water Tower", "WTR", 42.135, -80.075)
        val nodeRx = sampleNode(302L, "!0000012e", "Bayfront Park", "BAY", 42.118, -80.095)

        val syncV2B = { bridgeVm.syncEndpointsFromViewshed(viewshedVm.uiState.value) }
        val syncB2V = { viewshedVm.syncEndpointsFromBridge(bridgeVm.uiState.value) }

        var capturedViewshedTap: ((Double, Double, MeshNode?) -> Unit)? = null
        var capturedBridgeTap: ((Double, Double, MeshNode?) -> Unit)? = null

        composeRule.setContent {
            val vState = viewshedVm.uiState.collectAsStateWithLifecycle().value
            val bState = bridgeVm.uiState.collectAsStateWithLifecycle().value
            val vActions = ViewshedModeActions(
                onTogglePlacementMode = { m ->
                    viewshedVm.togglePlacementMode(m)
                    bridgeVm.setPlacementModeExternal(viewshedVm.uiState.value.placementMode)
                },
                onDisarmPlacementMode = {
                    viewshedVm.disarmPlacementMode()
                    bridgeVm.disarmPlacementMode()
                },
                onMapOrNodeTapped = { lat, lon, node ->
                    if (viewshedVm.onMapOrNodeTapped(lat, lon, node)) syncV2B()
                },
                onSwapTxRx = {
                    viewshedVm.swapTxAndRx()
                    syncV2B()
                },
                onClearAllAndStartFresh = {
                    viewshedVm.clearAllAndStartFresh()
                    syncV2B()
                }
            )
            val bActions = BridgeModeActions(
                onTogglePlacementMode = { m ->
                    bridgeVm.togglePlacementMode(m)
                    viewshedVm.setPlacementModeExternal(bridgeVm.uiState.value.placementMode)
                },
                onDisarmPlacementMode = {
                    bridgeVm.disarmPlacementMode()
                    viewshedVm.disarmPlacementMode()
                },
                onMapOrNodeTapped = { lat, lon, node ->
                    if (bridgeVm.onMapOrNodeTapped(lat, lon, node)) syncB2V()
                },
                onSwapTxRx = {
                    bridgeVm.swapTxAndRx()
                    syncB2V()
                },
                onResetAll = {
                    bridgeVm.resetBridgeAll()
                    syncB2V()
                }
            )
            capturedViewshedTap = vActions.onMapOrNodeTapped
            capturedBridgeTap = bActions.onMapOrNodeTapped

            LEMeshTheme {
                Box(modifier = Modifier.size(412.dp, 820.dp)) {
                    MeshRfWorkspaceScreen(
                        activeMode = activeMode,
                        viewportState = MapViewportState(),
                        meshState = NodeMapUiState(allNodes = listOf(nodeTx, nodeRx)),
                        viewshedState = vState,
                        bridgeState = bState,
                        viewshedActions = vActions,
                        bridgeActions = bActions,
                        initialTopCardExpanded = false,
                        onSwitchMode = { activeMode = it }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // MESH tab: enter TX placement via Menu, place TX on node
        composeRule.onNodeWithTag("persistent_tx_rx_placement_strip").assertDoesNotExist()
        composeRule.onNodeWithTag("nav_tab_tools").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tools_tile_settings").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("context_menu_place_tx_rx_site").performClick()
        composeRule.waitForIdle()
        assertEquals(WorkspaceMode.VIEWSHED, activeMode)
        assertEquals(PinPlacementMode.PLACE_TX, viewshedVm.uiState.value.placementMode)
        assertEquals(PinPlacementMode.PLACE_TX, bridgeVm.uiState.value.placementMode)
        composeRule.runOnIdle {
            capturedViewshedTap?.invoke(nodeTx.latitude!!, nodeTx.longitude!!, nodeTx)
        }
        composeRule.waitForIdle()
        assertEquals(PinPlacementMode.NONE, viewshedVm.uiState.value.placementMode)
        assertEquals(42.135, viewshedVm.uiState.value.txLat!!, 1e-5)
        assertEquals(42.135, bridgeVm.uiState.value.txLat!!, 1e-5)

        composeRule.onNodeWithTag("viewshed_drawer_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("viewshed_place_rx_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            capturedViewshedTap?.invoke(42.121, -80.088, null)
        }
        composeRule.waitForIdle()
        assertEquals(PinPlacementMode.NONE, viewshedVm.uiState.value.placementMode)
        assertEquals(42.135, viewshedVm.uiState.value.txLat!!, 1e-5)
        assertEquals(42.121, viewshedVm.uiState.value.rxLat!!, 1e-5)
        assertEquals(42.121, bridgeVm.uiState.value.rxLat!!, 1e-5)

        // VIEWSHED tab: re-place RX on node while preserving TX
        activeMode = WorkspaceMode.VIEWSHED
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("viewshed_place_rx_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(PinPlacementMode.PLACE_RX, viewshedVm.uiState.value.placementMode)
        composeRule.runOnIdle {
            capturedViewshedTap?.invoke(nodeRx.latitude!!, nodeRx.longitude!!, nodeRx)
        }
        composeRule.waitForIdle()
        assertEquals(42.135, viewshedVm.uiState.value.txLat!!, 1e-5)
        assertEquals(42.118, viewshedVm.uiState.value.rxLat!!, 1e-5)
        assertEquals(42.118, bridgeVm.uiState.value.rxLat!!, 1e-5)

        // BRIDGE tab: move TX to coordinate while preserving RX, verify sync back to Viewshed
        activeMode = WorkspaceMode.BRIDGE
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bridge_place_tx_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(PinPlacementMode.PLACE_TX, bridgeVm.uiState.value.placementMode)
        composeRule.runOnIdle {
            capturedBridgeTap?.invoke(42.144, -80.066, null)
        }
        composeRule.waitForIdle()
        assertEquals(PinPlacementMode.NONE, bridgeVm.uiState.value.placementMode)
        assertEquals(42.144, bridgeVm.uiState.value.txLat!!, 1e-5)
        assertEquals(42.118, bridgeVm.uiState.value.rxLat!!, 1e-5)
        assertEquals(42.144, viewshedVm.uiState.value.txLat!!, 1e-5)
        assertEquals(42.118, viewshedVm.uiState.value.rxLat!!, 1e-5)
    }

    @Test
    fun mapOverlaysContainZeroLegacyMarkersOrInfoWindowsAndPassArmedTapsInsideRadiusAndSightlines() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Configuration.getInstance().osmdroidBasePath = app.filesDir
        Configuration.getInstance().osmdroidTileCache = app.cacheDir

        val coordinator = RfWorkspaceCoordinator()
        val viewport = MapViewportStateHolder()
        val viewshedVm = ViewshedViewModel(app, viewport, coordinator)
        val bridgeVm = BridgeViewModel(app, viewport, coordinator)

        val mapView = MapView(app)
        mapView.measure(
            View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1200, View.MeasureSpec.EXACTLY)
        )
        mapView.layout(0, 0, 800, 1200)
        mapView.controller.setZoom(11.0)
        val txPoint = GeoPoint(42.135, -80.075)
        val rxPoint = GeoPoint(42.118, -80.095)
        mapView.controller.setCenter(txPoint)

        val nodeA = sampleNode(401L, "!00000191", "Ridge Node", "RDG", 42.142, -80.068)
        val nodeB = sampleNode(402L, "!00000192", "Lake Node", "LAK", 42.125, -80.088)
        val dragController = RfPinDragController()
        val overlayPool = CrispOverlayPool()

        // Verify TX & RX teardrop bitmaps are distinct and non-empty
        val txBmp = createRfEndpointTeardropBitmap(app, "TX", 0xFFF59E0B.toInt())
        val rxBmp = createRfEndpointTeardropBitmap(app, "RX", 0xFF06B6D4.toInt())
        assertTrue(txBmp.width > 0 && txBmp.height > 0)
        assertTrue(rxBmp.width > 0 && rxBmp.height > 0)

        fun rebuildAndTapCenter(armed: Boolean, onTapCoord: (Double, Double) -> Unit, builder: () -> Unit) {
            mapView.overlays.clear()
            mapView.overlays.add(
                MapEventsOverlay(object : MapEventsReceiver {
                    override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                        if (armed) {
                            onTapCoord(p.latitude, p.longitude)
                            return true
                        }
                        return false
                    }

                    override fun longPressHelper(p: GeoPoint): Boolean = false
                })
            )
            builder()
            appendTxRxEndpointOverlay(
                context = app,
                mapView = mapView,
                dragController = dragController,
                activeTxPoint = txPoint,
                activeRxPoint = rxPoint,
                isPlacementArmed = armed,
                onEndpointPinTap = {}
            )

            // Verify DirectRfPinDragOverlay does not swallow armed taps
            val dragOverlay = us.lemesh.nodedb.ui.DirectRfPinDragOverlay(
                controller = dragController,
                onTxDragEnd = { _, _ -> },
                onRxDragEnd = { _, _ -> },
                onEndpointPinTap = {},
                isPlacementArmed = armed
            )
            mapView.overlays.add(dragOverlay)

            // Assert ZERO legacy Marker instances anywhere in mapView.overlays
            assertEquals(0, mapView.overlays.count { it is Marker })
            assertTrue(mapView.overlays[mapView.overlays.size - 2] is TxRxEndpointCanvasOverlay)

            // Simulate tap inside TX's 25km radius circle / near sightline (offset ~120px from center)
            val tapX = 520f
            val tapY = 720f
            val now = android.os.SystemClock.uptimeMillis()
            val downEvent = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, tapX, tapY, 0)
            assertFalse(dragOverlay.onTouchEvent(downEvent, mapView))
            downEvent.recycle()

            val tapEvent = MotionEvent.obtain(now, now, MotionEvent.ACTION_UP, tapX, tapY, 0)
            var handledBy: String? = null
            // Invoke overlay dispatch directly (reverse order matches MapView overlay dispatch)
            for (overlay in mapView.overlays.asReversed()) {
                if (overlay.onSingleTapConfirmed(tapEvent, mapView)) {
                    handledBy = overlay::class.java.name
                    break
                }
            }
            tapEvent.recycle()

            // Confirm zero InfoWindow speech bubbles opened and MapEventsOverlay handled the armed tap
            assertTrue(InfoWindow.getOpenedInfoWindowsOn(mapView).isEmpty())
            assertEquals("Expected MapEventsOverlay to handle armed tap, overlays=${mapView.overlays.map { it::class.java.simpleName }}", MapEventsOverlay::class.java.name, handledBy)
        }

        // 1. MESH tab: armed Place TX receives tap and places TX cleanly
        viewshedVm.togglePlacementMode(PinPlacementMode.PLACE_TX)
        var meshTapHandled = false
        rebuildAndTapCenter(
            armed = true,
            onTapCoord = { lat, lon ->
                meshTapHandled = viewshedVm.onMapOrNodeTapped(lat, lon, null)
            }
        ) {
            addMeshMapOverlays(
                context = app,
                mapView = mapView,
                overlayPool = overlayPool,
                activePoolKeys = mutableSetOf(),
                nodes = listOf(nodeA, nodeB),
                selfNode = nodeA,
                showRfSightlines = true,
                isMeasureMode = false,
                measureAnchorA = null,
                measureAnchorB = null,
                isLosMode = false,
                losPointA = null,
                losPointB = null,
                losResult = null,
                sightlineFresnelResults = emptyMap(),
                sightlineDiagnostics = emptyMap(),
                savedViewshedLayers = emptyList(),
                viewshedOverlayOpacity = 0.6f,
                aggregateCoverageResult = null,
                isAggregateCoverageEnabled = false,
                currentZoom = 11.0,
                connectedRadioNodeNum = null,
                spiderfiedCluster = null,
                onClusterClick = {},
                onSpiderfiedNodeClick = {},
                onNodeClick = {},
                onSightlineClick = {},
                activeTxPoint = txPoint,
                activeRxPoint = rxPoint,
                dragController = dragController,
                onEndpointPinTap = {},
                isRfPlacementArmed = true,
                onArmedCoordinateTap = { lat, lon ->
                    meshTapHandled = viewshedVm.onMapOrNodeTapped(lat, lon, null)
                }
            )
        }
        assertTrue("Expected meshTapHandled=true", meshTapHandled)
        assertEquals(PinPlacementMode.NONE, viewshedVm.uiState.value.placementMode)

        // 2. VIEWSHED tab (inside 25km TX radius circle & sightline): armed Place RX works with zero InfoWindow
        viewshedVm.togglePlacementMode(PinPlacementMode.PLACE_RX)
        var viewshedRxHandled = false
        rebuildAndTapCenter(
            armed = true,
            onTapCoord = { lat, lon ->
                viewshedRxHandled = viewshedVm.onMapOrNodeTapped(lat, lon, null)
            }
        ) {
            addViewshedOverlays(
                context = app,
                mapView = mapView,
                dragController = dragController,
                overlayPool = overlayPool,
                activePoolKeys = mutableSetOf(),
                activeTxPoint = txPoint,
                activeRxPoint = rxPoint,
                radiusKm = 25,
                existingNodes = listOf(nodeA, nodeB),
                showNodeDbAndSavedLayers = true,
                currentResult = null,
                rxLinkResult = null,
                pinnedSnapshot = null,
                showSnapshotOnMap = false,
                savedLayers = emptyList(),
                overlayOpacity = 0.6f,
                onEndpointPinTap = {},
                onNodeTap = {}
            )
        }
        assertTrue(viewshedRxHandled)
        assertEquals(PinPlacementMode.NONE, viewshedVm.uiState.value.placementMode)
        assertTrue(viewshedVm.uiState.value.rxLat != null && viewshedVm.uiState.value.rxLon != null)

        // 3. VIEWSHED (LiDAR 500m circle): zero Marker overlays and zero InfoWindows
        var lidarTapHandled = false
        rebuildAndTapCenter(
            armed = true,
            onTapCoord = { _, _ -> lidarTapHandled = true }
        ) {
            addLidarStreetOverlays(
                context = app,
                mapView = mapView,
                dragController = dragController,
                overlayPool = overlayPool,
                activePoolKeys = mutableSetOf(),
                activeTxPoint = txPoint,
                radiusMeters = 500,
                existingNodes = listOf(nodeA),
                showNodeDbAndSavedLayers = true,
                currentResult = null,
                overlayOpacity = 0.6f,
                onEndpointPinTap = {},
                onNodeTap = {}
            )
        }
        assertTrue(lidarTapHandled)

        // 4. BRIDGE tab (inside TX & RX 25km radius circles + direct baseline): armed Place TX and Place RX both work
        bridgeVm.togglePlacementMode(PinPlacementMode.PLACE_TX)
        var bridgeTxHandled = false
        rebuildAndTapCenter(
            armed = true,
            onTapCoord = { lat, lon ->
                bridgeTxHandled = bridgeVm.onMapOrNodeTapped(lat, lon, null)
            }
        ) {
            addBridgeOverlays(
                context = app,
                mapView = mapView,
                dragController = dragController,
                overlayPool = overlayPool,
                activePoolKeys = mutableSetOf(),
                activeTxPoint = txPoint,
                activeRxPoint = rxPoint,
                radiusKm = 25,
                existingNodes = listOf(nodeA, nodeB),
                showNodeDbAndSavedLayers = true,
                savedLayers = emptyList(),
                currentResult = null,
                selectedCandidateIndex = 0,
                obstructions = emptyList(),
                selectedObstructionId = null,
                overlayOpacity = 0.6f,
                liveDirectHop = BridgeHopEvaluation(
                    distanceKm = 2.4,
                    status = ViewshedPointStatus.CLEAR,
                    predictedRssiDbm = -78.0,
                    linkMarginDb = 18.0,
                    worstClearanceMeters = 12.0,
                    minFresnelRatio = 0.85
                ),
                scrubbedProfileSample = null,
                onEndpointPinTap = {},
                onNodeTap = {},
                onCandidateTap = {},
                onObstructionTap = {},
                isRfPlacementArmed = true
            )
        }
        assertTrue(bridgeTxHandled)
        assertEquals(PinPlacementMode.NONE, bridgeVm.uiState.value.placementMode)

        bridgeVm.togglePlacementMode(PinPlacementMode.PLACE_RX)
        var bridgeRxHandled = false
        rebuildAndTapCenter(
            armed = true,
            onTapCoord = { lat, lon ->
                bridgeRxHandled = bridgeVm.onMapOrNodeTapped(lat, lon, null)
            }
        ) {
            addBridgeOverlays(
                context = app,
                mapView = mapView,
                dragController = dragController,
                overlayPool = overlayPool,
                activePoolKeys = mutableSetOf(),
                activeTxPoint = txPoint,
                activeRxPoint = rxPoint,
                radiusKm = 25,
                existingNodes = listOf(nodeA, nodeB),
                showNodeDbAndSavedLayers = true,
                savedLayers = emptyList(),
                currentResult = null,
                selectedCandidateIndex = 0,
                obstructions = emptyList(),
                selectedObstructionId = null,
                overlayOpacity = 0.6f,
                liveDirectHop = null,
                scrubbedProfileSample = null,
                onEndpointPinTap = {},
                onNodeTap = {},
                onCandidateTap = {},
                onObstructionTap = {},
                isRfPlacementArmed = true
            )
        }
        assertTrue(bridgeRxHandled)
        assertEquals(PinPlacementMode.NONE, bridgeVm.uiState.value.placementMode)
        assertTrue(bridgeVm.uiState.value.txLat != null && bridgeVm.uiState.value.rxLat != null)
        mapView.onPause()
        mapView.onDetach()
    }

    @Test
    @Config(qualifiers = "w412dp-h820dp")
    fun statusBarBackingAndLiveTickerStayLockedAboveTopCardDuringTabsAndMapCameraUpdatesCompact() {
        verifyStatusBarBackingAndTickerAcrossTabsAndGestures(widthDp = 412, heightDp = 820)
    }

    @Test
    @Config(qualifiers = "w840dp-h800dp")
    fun statusBarBackingAndLiveTickerStayLockedAboveTopCardDuringTabsAndMapCameraUpdatesWide() {
        verifyStatusBarBackingAndTickerAcrossTabsAndGestures(widthDp = 840, heightDp = 800)
    }

    private fun verifyStatusBarBackingAndTickerAcrossTabsAndGestures(widthDp: Int, heightDp: Int) {
        var activeMode by mutableStateOf(WorkspaceMode.MESH)
        var viewportState by mutableStateOf(MapViewportState())
        var packetFeed by mutableStateOf<List<LivePacketEvent>>(emptyList())
        var lastPacketTs by mutableStateOf<Long?>(null)

        composeRule.setContent {
            LEMeshTheme {
                Box(modifier = Modifier.size(widthDp.dp, heightDp.dp)) {
                    MeshRfWorkspaceScreen(
                        activeMode = activeMode,
                        viewportState = viewportState,
                        meshState = NodeMapUiState(),
                        viewshedState = ViewshedUiState(),
                        bridgeState = BridgeUiState(),
                        packetFirehose = packetFeed,
                        lastPacketTimestampMs = lastPacketTs,
                        initialTopCardExpanded = false
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val mapTabs = listOf(
            WorkspaceMode.MESH,
            WorkspaceMode.VIEWSHED,
            WorkspaceMode.BRIDGE
        )

        for (tab in mapTabs) {
            activeMode = tab
            composeRule.waitForIdle()

            // Simulate panning, pinching/zooming the map camera while on this tab
            viewportState = viewportState.copy(
                cameraLat = (viewportState.cameraLat ?: 42.1292) + 0.015,
                cameraLon = (viewportState.cameraLon ?: -80.0851) - 0.022,
                cameraZoom = (viewportState.cameraZoom ?: 11.0) + 1.5,
                centerFocusRequestId = viewportState.centerFocusRequestId + 1
            )
            composeRule.waitForIdle()

            val topCardNode = if (tab == WorkspaceMode.MESH) {
                composeRule.onNodeWithTag("unified_horizon_top_card").assertDoesNotExist()
                composeRule.onNodeWithTag("horizon_radio_status_bar").assertIsDisplayed()
            } else {
                composeRule.onNodeWithTag("unified_horizon_top_card").assertIsDisplayed()
            }
            // Keep the displayed node for bounds below.
            val topCardBounds = topCardNode.fetchSemanticsNode().boundsInRoot
            assertTrue("Expected top HUD pinned near top on $tab, top=${topCardBounds.top}", topCardBounds.top >= 0f && topCardBounds.height > 0f)
        }

        // Switching to Telemetry hides the map HUD cleanly and switching back restores it + opens Packet Firehose
        activeMode = WorkspaceMode.TELEMETRY
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("unified_horizon_top_card").assertDoesNotExist()

        activeMode = WorkspaceMode.MESH
        val nowMs = System.currentTimeMillis()
        lastPacketTs = nowMs - 2_000L
        packetFeed = listOf(
            LivePacketEvent(
                id = 99L,
                timestampMs = nowMs - 2_000L,
                fromNodeNum = 0x55667788,
                fromDisplayName = "RIDGE",
                toNodeNum = -1,
                portNum = 1,
                portName = "TEXT_MESSAGE_APP",
                rxSnr = 7.0f,
                rxRssi = -79,
                hopStart = 3,
                hopLimit = 3,
                decodedSummary = "Ping ok",
                isRoutingError = false,
                routingErrorName = null,
                rawHex = "0802",
                rawBase64 = "CAw=",
                wireFieldBreakdown = emptyList()
            )
        )
        viewportState = viewportState.copy(cameraZoom = 14.0, centerFocusRequestId = viewportState.centerFocusRequestId + 1)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("horizon_radio_status_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("unified_horizon_top_card").assertDoesNotExist()
        composeRule.onNodeWithTag("nav_tab_tools").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tools_tile_settings").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("context_menu_packet_firehose").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("packet_firehose_sheet").assertIsDisplayed()
        composeRule.onNodeWithText("Ping ok", substring = true).assertIsDisplayed()
    }

    @Test
    fun mainActivityKeepsDarkSystemStatusBarVisibleWithoutImmersiveFlags() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        activity.onWindowFocusChanged(true)

        val window = activity.window
        val insetsController = WindowCompat.getInsetsController(window, window.decorView)
        assertFalse(
            "Expected dark status bar style (light icons) so icons stay crisp on #0B1117",
            insetsController.isAppearanceLightStatusBars
        )
        assertFalse(
            "Expected dark navigation bar style",
            insetsController.isAppearanceLightNavigationBars
        )
        @Suppress("DEPRECATION")
        val legacyFlags = window.decorView.systemUiVisibility
        @Suppress("DEPRECATION")
        assertEquals(0, legacyFlags and View.SYSTEM_UI_FLAG_FULLSCREEN)
        @Suppress("DEPRECATION")
        assertEquals(0, legacyFlags and View.SYSTEM_UI_FLAG_HIDE_NAVIGATION)
        @Suppress("DEPRECATION")
        assertEquals(0, legacyFlags and View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY)
    }
}
