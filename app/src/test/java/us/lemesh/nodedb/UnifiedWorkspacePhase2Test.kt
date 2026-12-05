package us.lemesh.nodedb

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import us.lemesh.nodedb.data.LosAnalysisResult
import us.lemesh.nodedb.data.LosElevationSource
import us.lemesh.nodedb.data.LosEndpoint
import us.lemesh.nodedb.data.LosSamplePoint
import us.lemesh.nodedb.data.LosStatus
import us.lemesh.nodedb.data.MeshAppRuntime
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.RfViabilityTier
import us.lemesh.nodedb.ui.BridgePlacementTarget
import us.lemesh.nodedb.ui.BridgeUiState
import us.lemesh.nodedb.ui.BridgeViewModel
import us.lemesh.nodedb.ui.LidarStreetUiState
import us.lemesh.nodedb.ui.MeshModeActions
import us.lemesh.nodedb.ui.MeshRfWorkspaceScreen
import us.lemesh.nodedb.ui.NodeEditorDraft
import us.lemesh.nodedb.ui.NodeInspectorBottomSheet
import us.lemesh.nodedb.ui.NodeMapFiltersSheet
import us.lemesh.nodedb.ui.NodeMapUiState
import us.lemesh.nodedb.ui.NodeMapViewModel
import us.lemesh.nodedb.ui.SavedViewshedLayersSheet
import us.lemesh.nodedb.ui.ViewshedUiState
import us.lemesh.nodedb.ui.ViewshedViewModel
import us.lemesh.nodedb.ui.state.MapViewportState
import us.lemesh.nodedb.ui.state.MapViewportStateHolder
import us.lemesh.nodedb.ui.state.NodeInventoryStateHolder
import us.lemesh.nodedb.ui.state.OverlayContinuityMode
import us.lemesh.nodedb.ui.state.RfWorkspaceCoordinator
import us.lemesh.nodedb.ui.state.ViewshedRangePreset
import us.lemesh.nodedb.ui.state.WorkspaceMode
import us.lemesh.nodedb.ui.theme.LEMeshTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class UnifiedWorkspacePhase2Test {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleNode(
        num: Long,
        id: String,
        longName: String,
        shortName: String,
        hwModel: String?,
        role: String?,
        lat: Double,
        lon: Double,
        isSelf: Boolean = false
    ): MeshNode = MeshNode(
        num = num,
        id = id,
        longName = longName,
        shortName = shortName,
        hwModel = hwModel,
        role = role,
        latitude = lat,
        longitude = lon,
        altitude = 240,
        hopsAway = 0,
        viaMqtt = false,
        isFavorite = false,
        isSelf = isSelf,
        snr = 6.5,
        rssi = -82,
        lastHeard = 1_700_000_000L,
        deviceMetrics = null,
        environmentMetrics = null,
        rawJson = "{}"
    )

    @Test
    fun `shared viewport holder preserves camera position zoom and bearing across mode switches`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewportHolder = MapViewportStateHolder()
        val inventoryHolder = NodeInventoryStateHolder()
        val coordinator = RfWorkspaceCoordinator()
        val mapVm = NodeMapViewModel(app, viewportHolder, inventoryHolder, coordinator)

        mapVm.saveMapCameraState(
            lat = 42.1500,
            lon = -80.0200,
            zoom = 12.75,
            bearingDeg = 42.5f
        )
        delay(60L)

        coordinator.switchMode(WorkspaceMode.VIEWSHED)
        assertEquals(WorkspaceMode.VIEWSHED, coordinator.state.value.activeMode)
        coordinator.switchMode(WorkspaceMode.BRIDGE)
        assertEquals(WorkspaceMode.BRIDGE, coordinator.state.value.activeMode)
        coordinator.switchMode(WorkspaceMode.MESH)
        assertEquals(WorkspaceMode.MESH, coordinator.state.value.activeMode)

        val vp = viewportHolder.state.value
        assertEquals(42.1500, vp.cameraLat!!, 1e-6)
        assertEquals(-80.0200, vp.cameraLon!!, 1e-6)
        assertEquals(12.75, vp.cameraZoom!!, 1e-6)
        assertEquals(42.5f, vp.cameraBearingDeg, 1e-3f)

        val ui = mapVm.uiState.value
        assertEquals(42.1500, ui.savedCameraLat!!, 1e-6)
        assertEquals(-80.0200, ui.savedCameraLon!!, 1e-6)
        assertEquals(12.75, ui.savedCameraZoom!!, 1e-6)
        assertEquals(42.5f, ui.savedCameraBearingDeg, 1e-3f)
    }

    @Test
    fun `overlay continuity mode updates viewport state and toggles from SavedViewshedLayersSheet`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewportHolder = MapViewportStateHolder()
        val inventoryHolder = NodeInventoryStateHolder()
        val coordinator = RfWorkspaceCoordinator()
        val mapVm = NodeMapViewModel(app, viewportHolder, inventoryHolder, coordinator)

        assertEquals(OverlayContinuityMode.KEEP_NODEDB_WITH_RF, viewportHolder.state.value.overlayContinuityMode)
        mapVm.setOverlayContinuityMode(OverlayContinuityMode.ACTIVE_MODE_ONLY)
        assertEquals(OverlayContinuityMode.ACTIVE_MODE_ONLY, viewportHolder.state.value.overlayContinuityMode)
        assertEquals(OverlayContinuityMode.ACTIVE_MODE_ONLY, mapVm.uiState.value.overlayContinuityMode)

        var selectedMode = OverlayContinuityMode.KEEP_NODEDB_WITH_RF
        composeRule.setContent {
            LEMeshTheme {
                SavedViewshedLayersSheet(
                    layers = emptyList(),
                    overlayOpacity = 0.68f,
                    onOpacityChange = {},
                    onToggleEnabled = {},
                    onToggleRenderMode = {},
                    onDeleteLayer = {},
                    onDismiss = {},
                    overlayContinuityMode = selectedMode,
                    onSelectOverlayContinuityMode = { selectedMode = it }
                )
            }
        }

        composeRule.onNodeWithTag("overlay_continuity_card").assertIsDisplayed()
        composeRule.onNodeWithTag("continuity_active_only").performClick()
        composeRule.waitForIdle()
        assertEquals(OverlayContinuityMode.ACTIVE_MODE_ONLY, selectedMode)

        composeRule.onNodeWithTag("continuity_keep_nodedb").performClick()
        composeRule.waitForIdle()
        assertEquals(OverlayContinuityMode.KEEP_NODEDB_WITH_RF, selectedMode)
    }

    @Test
    fun `hardware model and role filters filter nodes and reset cleanly`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewportHolder = MapViewportStateHolder()
        val inventoryHolder = NodeInventoryStateHolder()
        val coordinator = RfWorkspaceCoordinator()
        val mapVm = NodeMapViewModel(app, viewportHolder, inventoryHolder, coordinator)

        mapVm.saveNodeEditorDraft(
            NodeEditorDraft(
                originalKey = null,
                isCreatingNew = true,
                isManual = true,
                isEdited = false,
                id = "!a0000001",
                num = 0xA0000001L,
                longName = "Tower North",
                shortName = "TWRN",
                latitudeText = "42.1400",
                longitudeText = "-80.0800",
                altitudeText = "240",
                hwModelText = "STATION_G2",
                roleText = "ROUTER",
                hopsAwayText = "0",
                viaMqtt = false,
                isFavorite = false,
                isSelf = true,
                snrText = "",
                rssiText = "",
                notesText = "",
                customColorArgb = null
            )
        )
        mapVm.saveNodeEditorDraft(
            NodeEditorDraft(
                originalKey = null,
                isCreatingNew = true,
                isManual = true,
                isEdited = false,
                id = "!a0000002",
                num = 0xA0000002L,
                longName = "Pocket Unit",
                shortName = "PKT2",
                latitudeText = "42.1600",
                longitudeText = "-80.0500",
                altitudeText = "200",
                hwModelText = "HELTEC_V3",
                roleText = "CLIENT",
                hopsAwayText = "1",
                viaMqtt = false,
                isFavorite = false,
                isSelf = false,
                snrText = "",
                rssiText = "",
                notesText = "",
                customColorArgb = null
            )
        )
        delay(120L)

        assertEquals(listOf("CLIENT", "ROUTER"), mapVm.uiState.value.availableRoles)
        assertEquals(2, mapVm.uiState.value.filteredMapNodes.size)
        assertEquals(
            setOf("HELTEC_V3", "STATION_G2"),
            mapVm.uiState.value.filteredMapNodes.mapNotNull { it.hwModel }.toSet()
        )

        mapVm.toggleRoleFilter("CLIENT")
        assertEquals(listOf("Pocket Unit"), mapVm.uiState.value.filteredMapNodes.map { it.longName })

        mapVm.resetAllFilters()
        assertEquals(2, mapVm.uiState.value.filteredMapNodes.size)

        var toggledRole: String? = null
        var resetTriggered = false
        val sheetState = mapVm.uiState.value.copy(selectedRoles = setOf("ROUTER"))

        composeRule.setContent {
            LEMeshTheme {
                NodeMapFiltersSheet(
                    uiState = sheetState,
                    onToggleShowMqtt = {},
                    onToggleRfSightlines = {},
                    onToggleFavoritesOnly = {},
                    onToggleRoleFilter = { toggledRole = it },
                    onToggleLosMode = {},
                    onToggleMeasureMode = {},
                    onOpenDirectLinksSheet = {},
                    onOpenNoGpsSheet = {},
                    onLoadJsonClick = {},
                    onClearJsonClick = {},
                    onResetFilters = { resetTriggered = true },
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("filter_hw_STATION_G2").assertDoesNotExist()

        composeRule.onNodeWithTag("filter_role_ROUTER").performScrollTo().performClick()
        assertEquals("ROUTER", toggledRole)

        composeRule.onNodeWithTag("filters_reset_all_button").performScrollTo().performClick()
        assertTrue(resetTriggered)
    }

    @Test
    fun `viewshed node handoff derives rf preset switches mode and auto starts coverage`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewportHolder = MapViewportStateHolder()
        val coordinator = RfWorkspaceCoordinator()
        val viewshedVm = ViewshedViewModel(app, viewportHolder, coordinator)

        val routerNode = sampleNode(
            num = 101L,
            id = "!00000065",
            longName = "Ridge Station G2",
            shortName = "RDG2",
            hwModel = "STATION_G2",
            role = "ROUTER",
            lat = 42.1425,
            lon = -80.0615
        )
        viewshedVm.selectRxNode(routerNode)

        val accepted = viewshedVm.applyNodeHandoffAndCalculate(routerNode, listOf(routerNode))
        assertTrue(accepted)

        val ui = viewshedVm.uiState.value
        assertEquals(WorkspaceMode.VIEWSHED, coordinator.state.value.activeMode)
        assertEquals(routerNode.stableKey, coordinator.state.value.lastHandoffSourceNodeKey)
        assertEquals(42.1425, ui.txLat!!, 1e-6)
        assertEquals(-80.0615, ui.txLon!!, 1e-6)
        assertEquals(15f, ui.antennaHeightMeters, 1e-3f)
        assertEquals(30f, ui.txPowerDbm, 1e-3f)
        assertEquals(5.8f, ui.antennaGainDbi, 1e-3f)
        assertNull(ui.rxLat)
        assertNull(ui.rxNode)
        assertTrue(ui.isCalculating || coordinator.hasActiveJob("viewshed_calculate"))

        viewshedVm.cancelActiveCalculations()
    }

    @Test
    fun `bridge node handoff clears unpositioned opposite endpoint then auto solves when both nodes set`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        MeshAppRuntime.get(app).activeStudySessionRepository.clearSession()
        val viewportHolder = MapViewportStateHolder()
        val coordinator = RfWorkspaceCoordinator()
        val bridgeVm = BridgeViewModel(app, viewportHolder, coordinator)

        val nodeA = sampleNode(
            num = 201L,
            id = "!000000c9",
            longName = "West Repeater",
            shortName = "WRPT",
            hwModel = "STATION_G2",
            role = "ROUTER",
            lat = 42.1100,
            lon = -80.1400
        )
        val nodeB = sampleNode(
            num = 202L,
            id = "!000000ca",
            longName = "East Field",
            shortName = "EFLD",
            hwModel = "HELTEC_V3",
            role = "CLIENT",
            lat = 42.2000,
            lon = -79.9600
        )

        val assignedA = bridgeVm.applyNodeHandoffForEndpoint(BridgePlacementTarget.TX, nodeA, autoSolveIfReady = true)
        assertTrue(assignedA)
        val afterA = bridgeVm.uiState.value
        assertEquals(WorkspaceMode.BRIDGE, coordinator.state.value.activeMode)
        assertEquals(42.1100, afterA.txLat!!, 1e-6)
        assertEquals(15f, afterA.txAntennaHeightMeters, 1e-3f)
        assertEquals(30f, afterA.txPowerDbm, 1e-3f)
        assertNull(afterA.rxLat)
        assertNull(afterA.rxLon)
        assertFalse(afterA.isCalculating)

        val assignedB = bridgeVm.applyNodeHandoffForEndpoint(BridgePlacementTarget.RX, nodeB, autoSolveIfReady = true)
        assertTrue(assignedB)
        val afterB = bridgeVm.uiState.value
        assertEquals(42.2000, afterB.rxLat!!, 1e-6)
        assertEquals(-79.9600, afterB.rxLon!!, 1e-6)
        assertEquals(10f, afterB.rxAntennaHeightMeters, 1e-3f)
        assertEquals(22f, afterB.rxPowerDbm, 1e-3f)
        assertTrue(afterB.isCalculating || coordinator.hasActiveJob("bridge_calculate"))

        bridgeVm.cancelActiveCalculations()
    }

    @Test
    fun `coordinator cancels scoped background jobs when pin drag starts`() {
        val coordinator = RfWorkspaceCoordinator()
        val scope = CoroutineScope(Dispatchers.Default)
        val viewshedJob = scope.launch { delay(5_000L) }
        val bridgeJob = scope.launch { delay(5_000L) }
        val meshLosJob = scope.launch { delay(5_000L) }

        coordinator.registerJob("viewshed_calculate", viewshedJob)
        coordinator.registerJob("bridge_calculate", bridgeJob)
        coordinator.registerJob("mesh_los_probe", meshLosJob)

        coordinator.onPinDragStarted(WorkspaceMode.VIEWSHED)
        assertTrue(viewshedJob.isCancelled)
        assertFalse(bridgeJob.isCancelled)
        assertFalse(meshLosJob.isCancelled)

        coordinator.onPinDragStarted(WorkspaceMode.BRIDGE)
        assertTrue(bridgeJob.isCancelled)
        assertFalse(meshLosJob.isCancelled)

        coordinator.onPinDragStarted(WorkspaceMode.MESH)
        assertTrue(meshLosJob.isCancelled)
    }

    @Test
    fun `node inspector displays unified phase 2 handoff labels`() {
        val node = sampleNode(
            num = 301L,
            id = "!0000012d",
            longName = "Harbor Tower",
            shortName = "HRBR",
            hwModel = "RAK4631",
            role = "ROUTER",
            lat = 42.1350,
            lon = -80.0800
        )

        var viewshedTapped = false
        var bridgeATapped = false
        var bridgeBTapped = false

        composeRule.setContent {
            LEMeshTheme {
                NodeInspectorBottomSheet(
                    node = node,
                    selfNode = null,
                    onDismiss = {},
                    onAssignViewshedTx = { viewshedTapped = true },
                    onAssignBridgeTx = { bridgeATapped = true },
                    onAssignBridgeRx = { bridgeBTapped = true }
                )
            }
        }

        composeRule.onNodeWithTag("inspector_tab_2").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Set TX").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Set Bridge A").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Set Bridge B").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("inspector_viewshed_tx_button").performScrollTo().performClick()
        assertTrue(viewshedTapped)
        composeRule.onNodeWithTag("inspector_bridge_tx_button").performScrollTo().performClick()
        assertTrue(bridgeATapped)
        composeRule.onNodeWithTag("inspector_bridge_rx_button").performScrollTo().performClick()
        assertTrue(bridgeBTapped)
    }

    @Test
    fun `unified workspace adapts between compact bottom navigation and expanded split pane`() {
        var compactMode = WorkspaceMode.MESH
        composeRule.setContent {
            LEMeshTheme {
                Box(modifier = Modifier.size(380.dp, 800.dp)) {
                    MeshRfWorkspaceScreen(
                        activeMode = compactMode,
                        viewportState = MapViewportState(),
                        meshState = NodeMapUiState(),
                        viewshedState = ViewshedUiState(),
                        bridgeState = BridgeUiState(),
                        onSwitchMode = { compactMode = it }
                    )
                }
            }
        }

        composeRule.onNodeWithTag("nav_tab_map").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_viewshed").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_bridge").assertIsDisplayed()
        composeRule.onNodeWithTag("workspace_side_panel").assertDoesNotExist()

        composeRule.onNodeWithTag("nav_tab_viewshed").performClick()
        composeRule.waitForIdle()
        assertEquals(WorkspaceMode.VIEWSHED, compactMode)

        composeRule.onNodeWithTag("nav_tab_bridge").performClick()
        composeRule.waitForIdle()
        assertEquals(WorkspaceMode.BRIDGE, compactMode)
    }

    @Test
    @Config(qualifiers = "w840dp-h800dp")
    fun `unfolded wide workspace omits permanent side panel and toggles collapsible context menu`() {
        var switchedMode: WorkspaceMode? = null
        var addNodeToggled = false
        composeRule.setContent {
            LEMeshTheme {
                Box(modifier = Modifier.size(840.dp, 800.dp)) {
                    MeshRfWorkspaceScreen(
                        activeMode = WorkspaceMode.VIEWSHED,
                        viewportState = MapViewportState(),
                        meshState = NodeMapUiState(totalCount = 12),
                        viewshedState = ViewshedUiState(),
                        bridgeState = BridgeUiState(),
                        onSwitchMode = { switchedMode = it },
                        meshActions = MeshModeActions(
                            onToggleAddNodeMode = { addNodeToggled = true }
                        )
                    )
                }
            }
        }

        // Permanent side panel is completely removed even on wide/unfolded widths.
        composeRule.onNodeWithTag("workspace_side_panel").assertDoesNotExist()
        composeRule.onNodeWithTag("viewshed_side_panel").assertDoesNotExist()
        composeRule.onNodeWithTag("map_tools_fab").assertDoesNotExist()
        composeRule.onNodeWithTag("compass_align_fab").assertDoesNotExist()

        // Bottom-right trigger starts collapsed.
        composeRule.onNodeWithTag("context_menu_trigger").assertIsDisplayed()
        composeRule.onNodeWithTag("context_menu_card").assertDoesNotExist()

        // Tapping trigger expands pop-up menu with Global Site Tools.
        composeRule.onNodeWithTag("context_menu_trigger").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("context_menu_card").assertIsDisplayed()
        composeRule.onNodeWithTag("context_menu_nodes_sync").assertIsDisplayed()
        composeRule.onNodeWithTag("context_menu_add_virtual_node").assertIsDisplayed()
        composeRule.onNodeWithTag("context_menu_bridge_finder").assertIsDisplayed()
        composeRule.onNodeWithTag("context_menu_export_plan").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("context_menu_map_tools").performScrollTo().assertIsDisplayed()
        // No selected node/link -> contextual section is omitted.
        composeRule.onNodeWithTag("context_menu_inspect_node").assertDoesNotExist()

        // Tapping scrim collapses the pop-up menu.
        composeRule.onNodeWithTag("context_menu_scrim").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("context_menu_card").assertDoesNotExist()

        // Re-open and tap Add Virtual Node -> switches to MESH, toggles Add Node Mode, auto-closes menu.
        composeRule.onNodeWithTag("context_menu_trigger").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("context_menu_add_virtual_node").performClick()
        composeRule.waitForIdle()
        assertEquals(WorkspaceMode.MESH, switchedMode)
        assertTrue(addNodeToggled)
        composeRule.onNodeWithTag("context_menu_card").assertDoesNotExist()
    }

    @Test
    fun `context menu shows contextual actions and find bridge only for marginal or failed link`() {
        val clearNode = sampleNode(
            num = 401L,
            id = "!00000191",
            longName = "Clear Relay",
            shortName = "CLR",
            hwModel = "RAK4631",
            role = "ROUTER",
            lat = 42.1400,
            lon = -80.0700
        ).copy(snr = 8.5, rssi = -82)

        val obstructedSample = LosSamplePoint(
            index = 1,
            latitude = 42.1500,
            longitude = -80.0600,
            distanceFromAKm = 2.0,
            rawTerrainMeters = 260.0,
            earthBulgeMeters = 0.2,
            adjustedTerrainMeters = 260.2,
            losRayMeters = 240.0,
            fresnelRadiusMeters = 12.0,
            fresnel60RadiusMeters = 7.2,
            fresnel60UpperMeters = 247.2,
            fresnel60LowerMeters = 232.8,
            clearanceMeters = -20.2,
            clearancePercentFresnel = -168.0
        )
        val epA = LosEndpoint(42.1292, -80.0851, "Self", "SELF")
        val epB = LosEndpoint(42.1600, -80.0500, "Clear Relay", "CLR", node = clearNode)
        val obstructedLos = LosAnalysisResult(
            pointA = epA,
            pointB = epB,
            txHeightMeters = 10.0,
            rxHeightMeters = 10.0,
            frequencyMhz = 906.875,
            totalDistanceKm = 4.5,
            totalDistanceMiles = 2.8,
            fsplDb = 104.7,
            status = LosStatus.OBSTRUCTED,
            samples = listOf(obstructedSample),
            worstSample = obstructedSample,
            worstClearanceMeters = -20.2,
            worstClearancePercentFresnel = -168.0,
            linkMarginDb = -4.5,
            viabilityTier = RfViabilityTier.OBSTRUCTED,
            elevationSource = LosElevationSource.TERRARIUM_DEM
        )

        composeRule.setContent {
            LEMeshTheme {
                Box(modifier = Modifier.size(800.dp, 800.dp)) {
                    MeshRfWorkspaceScreen(
                        activeMode = WorkspaceMode.MESH,
                        viewportState = MapViewportState(),
                        meshState = NodeMapUiState(
                            allNodes = listOf(clearNode),
                            totalCount = 1,
                            selectedNode = clearNode,
                            losResult = obstructedLos
                        ),
                        viewshedState = ViewshedUiState(),
                        bridgeState = BridgeUiState()
                    )
                }
            }
        }

        // Open menu -> contextual actions AND Find Bridge appear for obstructed link.
        composeRule.onNodeWithTag("context_menu_trigger").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("context_menu_inspect_node").assertIsDisplayed()
        composeRule.onNodeWithTag("context_menu_run_viewshed").assertIsDisplayed()
        composeRule.onNodeWithTag("context_menu_field_check_hud").assertIsDisplayed()
        composeRule.onNodeWithTag("context_menu_find_bridge").assertIsDisplayed()

        // Tapping Inspect Selected Node / Link opens NodeInspectorBottomSheet and closes menu.
        composeRule.onNodeWithTag("context_menu_inspect_node").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("context_menu_card").assertDoesNotExist()
        composeRule.onNodeWithTag("inspector_tab_2").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inspector_viewshed_tx_button").assertExists()
    }

    @Test
    fun `context menu hides find bridge when selected node and link are nominal`() {
        val nominalNode = sampleNode(
            num = 402L,
            id = "!00000192",
            longName = "Clear Ridge",
            shortName = "CRDG",
            hwModel = "RAK4631",
            role = "ROUTER",
            lat = 42.1400,
            lon = -80.0700
        ).copy(snr = 10.0, rssi = -78)

        composeRule.setContent {
            LEMeshTheme {
                Box(modifier = Modifier.size(800.dp, 800.dp)) {
                    MeshRfWorkspaceScreen(
                        activeMode = WorkspaceMode.MESH,
                        viewportState = MapViewportState(),
                        meshState = NodeMapUiState(
                            allNodes = listOf(nominalNode),
                            totalCount = 1,
                            selectedNode = nominalNode
                        ),
                        viewshedState = ViewshedUiState(),
                        bridgeState = BridgeUiState()
                    )
                }
            }
        }

        composeRule.onNodeWithTag("context_menu_trigger").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("context_menu_inspect_node").assertIsDisplayed()
        composeRule.onNodeWithTag("context_menu_run_viewshed").assertIsDisplayed()
        composeRule.onNodeWithTag("context_menu_field_check_hud").assertIsDisplayed()
        composeRule.onNodeWithTag("context_menu_find_bridge").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w840dp-h800dp")
    fun `unfolded wide header starts collapsed in single row and expands secondary details`() {
        composeRule.setContent {
            LEMeshTheme {
                Box(modifier = Modifier.size(840.dp, 800.dp)) {
                    MeshRfWorkspaceScreen(
                        activeMode = WorkspaceMode.VIEWSHED,
                        viewportState = MapViewportState(),
                        meshState = NodeMapUiState(totalCount = 5),
                        viewshedState = ViewshedUiState(
                            txLat = 42.1425,
                            txLon = -80.0615,
                            siteLabel = "Hilltop",
                            groundElevationMeters = 245.0
                        ),
                        bridgeState = BridgeUiState()
                    )
                }
            }
        }

        // Wide layout keeps slim single-row top HUD with inline summary while workbench rail displays Viewshed controls cleanly.
        composeRule.onNodeWithTag("wide_header_site_summary").assertIsDisplayed()
        composeRule.onNodeWithTag("basemap_quick_toggle").assertDoesNotExist()
        composeRule.onNodeWithTag("top_card_collapse_toggle").assertDoesNotExist()
        composeRule.onNodeWithTag("tactical_wide_side_rail").assertIsDisplayed()
        composeRule.onNodeWithTag("viewshed_preset_lidar_500m").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("viewshed_preset_lidar_2km").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("viewshed_preset_dem_10km").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("viewshed_preset_dem_30km").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("viewshed_place_tx_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("viewshed_place_rx_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("viewshed_swap_tx_rx_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("viewshed_clear_pins_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("viewshed_layers_button").performScrollTo().assertIsDisplayed()

        // On >= 600dp screens, full-width top bar sits above both NavigationRail and workbench rail,
        // and TX/RX radio cards default expanded inside Viewshed.
        val navRailContainerBounds = composeRule.onNodeWithTag("workspace_nav_rail").fetchSemanticsNode().boundsInRoot
        val topCardBounds = composeRule.onNodeWithTag("unified_horizon_top_card").fetchSemanticsNode().boundsInRoot
        val wideRailBounds = composeRule.onNodeWithTag("tactical_wide_side_rail").fetchSemanticsNode().boundsInRoot
        val menuTriggerBounds = composeRule.onNodeWithTag("context_menu_trigger").fetchSemanticsNode().boundsInRoot
        val navRailBounds = composeRule.onNodeWithTag("nav_tab_map").fetchSemanticsNode().boundsInRoot
        val minRailWidthPx = with(composeRule.density) { 72.dp.toPx() }

        assertTrue(navRailContainerBounds.width >= minRailWidthPx - 1f)
        assertTrue(topCardBounds.bottom <= navRailBounds.top + 1f)
        assertTrue(topCardBounds.bottom <= wideRailBounds.top + 1f)
        assertTrue(navRailBounds.right <= wideRailBounds.left + 1f)
        assertTrue(menuTriggerBounds.top >= topCardBounds.top - 1f)
        assertTrue(menuTriggerBounds.bottom <= topCardBounds.bottom + 1f)
        composeRule.onNodeWithTag("viewshed_tx_mast_slider").performScrollTo().assertExists()
    }

    @Test
    @Config(qualifiers = "w840dp-h800dp")
    fun `unfolded wide lidar preset keeps inline source badge flush bottom bar and unsqueezed menu`() {
        var selectedPreset by mutableStateOf(ViewshedRangePreset.LIDAR_500M)
        composeRule.setContent {
            LEMeshTheme {
                Box(modifier = Modifier.size(840.dp, 800.dp)) {
                    MeshRfWorkspaceScreen(
                        activeMode = WorkspaceMode.VIEWSHED,
                        viewshedRangePreset = selectedPreset,
                        onSelectViewshedRangePreset = { selectedPreset = it },
                        viewportState = MapViewportState(),
                        meshState = NodeMapUiState(totalCount = 4),
                        viewshedState = ViewshedUiState(),
                        bridgeState = BridgeUiState(),
                        lidarState = LidarStreetUiState(
                            txLat = 42.1400,
                            txLon = -80.0800,
                            siteLabel = "Downtown",
                            groundElevationMeters = 198.0
                        )
                    )
                }
            }
        }

        composeRule.onNodeWithTag("wide_header_site_summary").assertIsDisplayed()
        composeRule.onNodeWithTag("basemap_quick_toggle").assertDoesNotExist()
        composeRule.onNodeWithTag("tactical_wide_side_rail").assertIsDisplayed()
        composeRule.onNodeWithTag("viewshed_preset_lidar_500m").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("viewshed_preset_lidar_2km").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("lidar_source_badge").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("lidar_place_tx_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("lidar_clear_pins_button").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("viewshed_preset_lidar_2km").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(ViewshedRangePreset.LIDAR_2KM, selectedPreset)

        // Expanding the top-bar menu anchors it cleanly in the right map pane below the full-width top bar without shrinking the dock rail.
        val topCardBounds = composeRule.onNodeWithTag("unified_horizon_top_card").fetchSemanticsNode().boundsInRoot
        val wideRailBounds = composeRule.onNodeWithTag("tactical_wide_side_rail").fetchSemanticsNode().boundsInRoot
        val railWidthBefore = wideRailBounds.width
        composeRule.onNodeWithTag("context_menu_trigger").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("context_menu_card").assertIsDisplayed()
        val menuCardBounds = composeRule.onNodeWithTag("context_menu_card").fetchSemanticsNode().boundsInRoot
        assertTrue(menuCardBounds.top >= topCardBounds.bottom - 1f)
        assertTrue(menuCardBounds.left >= wideRailBounds.right - 1f)
        assertTrue(menuCardBounds.width <= topCardBounds.width + 1f)
        val railWidthAfter = composeRule.onNodeWithTag("tactical_wide_side_rail").fetchSemanticsNode().boundsInRoot.width
        assertEquals(railWidthBefore, railWidthAfter, 2f)
    }

    @Test
    @Config(qualifiers = "w412dp-h820dp")
    fun `armed placement banner renders when placementMode is active and cancels on tap`() {
        var mode by mutableStateOf(us.lemesh.nodedb.ui.PinPlacementMode.NONE)
        composeRule.setContent {
            LEMeshTheme {
                Box(modifier = Modifier.size(412.dp, 820.dp)) {
                    MeshRfWorkspaceScreen(
                        activeMode = WorkspaceMode.VIEWSHED,
                        viewportState = MapViewportState(),
                        meshState = NodeMapUiState(),
                        viewshedState = ViewshedUiState(placementMode = mode),
                        bridgeState = BridgeUiState(),
                        viewshedActions = us.lemesh.nodedb.ui.ViewshedModeActions(
                            onTogglePlacementMode = { requested ->
                                mode = if (mode == requested) us.lemesh.nodedb.ui.PinPlacementMode.NONE else requested
                            },
                            onDisarmPlacementMode = { mode = us.lemesh.nodedb.ui.PinPlacementMode.NONE }
                        ),
                        initialTopCardExpanded = true
                    )
                }
            }
        }

        composeRule.onNodeWithTag("armed_placement_banner").assertDoesNotExist()
        composeRule.onNodeWithTag("viewshed_drawer_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("viewshed_place_tx_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(us.lemesh.nodedb.ui.PinPlacementMode.PLACE_TX, mode)
        composeRule.onNodeWithTag("armed_placement_banner").assertIsDisplayed()

        composeRule.onNodeWithTag("armed_placement_cancel_button").performClick()
        composeRule.waitForIdle()
        assertEquals(us.lemesh.nodedb.ui.PinPlacementMode.NONE, mode)
        composeRule.onNodeWithTag("armed_placement_banner").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w412dp-h820dp")
    fun `bottom dock spans full width caps expanded drawer at 48 percent and keeps mesh actions docked`() {
        val loadedNode = sampleNode(
            num = 501L,
            id = "!000001f5",
            longName = "Ridge Hub",
            shortName = "RDG",
            hwModel = "RAK4631",
            role = "ROUTER",
            lat = 42.1425,
            lon = -80.0615,
            isSelf = true
        )
        var activeMode by mutableStateOf(WorkspaceMode.MESH)

        composeRule.setContent {
            LEMeshTheme {
                Box(
                    modifier = Modifier
                        .size(412.dp, 820.dp)
                        .testTag("workspace_test_root")
                ) {
                    MeshRfWorkspaceScreen(
                        activeMode = activeMode,
                        viewportState = MapViewportState(),
                        meshState = NodeMapUiState(
                            allNodes = listOf(loadedNode),
                            totalCount = 1,
                            plottedGpsCount = 1,
                            selfNode = loadedNode
                        ),
                        viewshedState = ViewshedUiState(
                            txLat = 42.1425,
                            txLon = -80.0615,
                            rxLat = 42.1600,
                            rxLon = -80.0400,
                            siteLabel = "Ridge Hub"
                        ),
                        bridgeState = BridgeUiState(
                            txLat = 42.1425,
                            txLon = -80.0615,
                            rxLat = 42.1600,
                            rxLon = -80.0400
                        ),
                        onSwitchMode = { activeMode = it }
                    )
                }
            }
        }

        // Mesh Map renders compact PEEK bottom drawer spanning full width; Add Node is in Menu & drawer.
        val rootBounds = composeRule.onNodeWithTag("workspace_test_root").fetchSemanticsNode().boundsInRoot
        val topCardBounds = composeRule.onNodeWithTag("unified_horizon_top_card").fetchSemanticsNode().boundsInRoot
        val meshDrawerBounds = composeRule.onNodeWithTag("tactical_bottom_drawer").fetchSemanticsNode().boundsInRoot
        assertTrue(meshDrawerBounds.width >= rootBounds.width - 4f)

        // Switch to Viewshed and expand bottom drawer -> spans full width and stays capped <= 48% of main content area.
        composeRule.onNodeWithTag("nav_tab_viewshed").performClick()
        composeRule.waitForIdle()
        val viewshedCollapsedBounds = composeRule.onNodeWithTag("tactical_bottom_drawer").fetchSemanticsNode().boundsInRoot
        assertTrue(viewshedCollapsedBounds.width >= topCardBounds.width)
        assertTrue(viewshedCollapsedBounds.width >= rootBounds.width - 4f)
        composeRule.onNodeWithTag("viewshed_drawer_toggle").performClick()
        composeRule.waitForIdle()
        val viewshedDockBounds = composeRule.onNodeWithTag("tactical_bottom_drawer").fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Expanded viewshed drawer height ${viewshedDockBounds.height} exceeded 48% cap of ${rootBounds.height}",
            viewshedDockBounds.height <= rootBounds.height * 0.48f + 4f
        )

        // Switch to Bridge Finder (drawer remains HALF) -> height must stay capped <= 48% of main content area.
        composeRule.onNodeWithTag("nav_tab_bridge").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bridge_tx_site_card").assertExists()
        val bridgeDockBounds = composeRule.onNodeWithTag("tactical_bottom_drawer").fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Expanded bridge drawer height ${bridgeDockBounds.height} exceeded 48% cap of ${rootBounds.height}",
            bridgeDockBounds.height <= rootBounds.height * 0.48f + 4f
        )
    }

    @Test
    @Config(qualifiers = "w412dp-h820dp")
    fun `viewshed tx and rx site radio cards collapse and expand with hybrid controls`() {
        composeRule.setContent {
            LEMeshTheme {
                Box(modifier = Modifier.size(412.dp, 820.dp)) {
                    MeshRfWorkspaceScreen(
                        activeMode = WorkspaceMode.VIEWSHED,
                        viewportState = MapViewportState(),
                        meshState = NodeMapUiState(totalCount = 2),
                        viewshedState = ViewshedUiState(
                            txLat = 42.1425,
                            txLon = -80.0615,
                            rxLat = 42.1600,
                            rxLon = -80.0400,
                            siteLabel = "Hilltop",
                            groundElevationMeters = 245.0,
                            rxGroundElevationMeters = 212.0
                        ),
                        bridgeState = BridgeUiState()
                    )
                }
            }
        }

        composeRule.onNodeWithTag("viewshed_drawer_toggle").performClick()
        composeRule.waitForIdle()

        // Collapsed site cards show compact summaries without stray Mast AGL sliders floating outside.
        composeRule.onNodeWithTag("viewshed_tx_rf_summary").assertExists()
        composeRule.onNodeWithTag("viewshed_rx_rf_summary").assertExists()
        composeRule.onNodeWithTag("viewshed_tx_mast_slider").assertDoesNotExist()
        composeRule.onNodeWithTag("viewshed_rx_mast_slider").assertDoesNotExist()

        // Expanding TX card reveals all 4 hybrid slider + numeric input controls.
        composeRule.onNodeWithTag("viewshed_tx_rf_toggle").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("viewshed_tx_mast_slider").assertExists()
        composeRule.onNodeWithTag("viewshed_tx_mast_input").assertExists()
        composeRule.onNodeWithTag("viewshed_tx_gain_slider").assertExists()
        composeRule.onNodeWithTag("viewshed_tx_power_slider").assertExists()
        composeRule.onNodeWithTag("viewshed_tx_sensitivity_slider").assertExists()

        // Expanding RX card reveals symmetric RX hybrid slider + numeric input controls.
        composeRule.onNodeWithTag("viewshed_rx_rf_toggle").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("viewshed_rx_mast_slider").assertExists()
        composeRule.onNodeWithTag("viewshed_rx_mast_input").assertExists()
        composeRule.onNodeWithTag("viewshed_rx_gain_slider").assertExists()
        composeRule.onNodeWithTag("viewshed_rx_power_slider").assertExists()
        composeRule.onNodeWithTag("viewshed_rx_sensitivity_slider").assertExists()
    }

    @Test
    @Config(qualifiers = "w840dp-h800dp")
    fun `unfolded mesh dock populates trace gps summary card live node actions and right pane clusters`() {
        val selfNode = sampleNode(
            num = 601L,
            id = "!00000259",
            longName = "Base Alpha",
            shortName = "ALFA",
            hwModel = "STATION_G2",
            role = "ROUTER",
            lat = 42.1400,
            lon = -80.0800,
            isSelf = true
        )
        val remoteNode = sampleNode(
            num = 602L,
            id = "!0000025a",
            longName = "Hill Relay",
            shortName = "HILL",
            hwModel = "RAK4631",
            role = "ROUTER",
            lat = 42.1600,
            lon = -80.0500
        )

        var txAssignedKey: String? = null
        var rxAssignedKey: String? = null
        var inspectedKey: String? = null

        composeRule.setContent {
            LEMeshTheme {
                Box(modifier = Modifier.size(840.dp, 800.dp)) {
                    MeshRfWorkspaceScreen(
                        activeMode = WorkspaceMode.MESH,
                        viewportState = MapViewportState(),
                        meshState = NodeMapUiState(
                            allNodes = listOf(selfNode, remoteNode),
                            totalCount = 2,
                            plottedGpsCount = 2,
                            selfNode = selfNode
                        ),
                        viewshedState = ViewshedUiState(),
                        bridgeState = BridgeUiState(),
                        meshActions = MeshModeActions(
                            onAssignViewshedFromNode = { txAssignedKey = it.stableKey },
                            onAssignViewshedRx = { rxAssignedKey = it.stableKey },
                            onMapNodeClick = { inspectedKey = it.stableKey },
                            onSelectNode = { if (it != null) inspectedKey = it.stableKey }
                        )
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Full-width top chrome items are all visible and unsqueezed.
        composeRule.onNodeWithTag("top_ble_firehose_ticker").assertIsDisplayed()
        composeRule.onNodeWithTag("live_sync_toolbar_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("node_directory_toolbar_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("comms_toolbar_button").assertIsDisplayed()
        composeRule.onNodeWithTag("context_menu_trigger").assertIsDisplayed()

        // Left dock populates Trace/GPS summary card and filtered node list below quick actions.
        composeRule.onNodeWithTag("mesh_drawer_scroll_list")
            .performScrollToNode(hasTestTag("mesh_dock_trace_gps_card"))
        composeRule.onNodeWithTag("mesh_dock_trace_gps_card").assertIsDisplayed()
        composeRule.onNodeWithTag("mesh_drawer_scroll_list")
            .performScrollToNode(hasTestTag("mesh_dock_nodes_header"))
        composeRule.onNodeWithTag("mesh_dock_nodes_header").assertIsDisplayed()
        composeRule.onNodeWithTag("mesh_drawer_scroll_list")
            .performScrollToNode(hasTestTag("mesh_dock_node_card_!0000025a"))
        composeRule.onNodeWithTag("mesh_dock_node_card_!0000025a").assertIsDisplayed()

        val minTouchPx = with(composeRule.density) { 48.dp.toPx() }
        val setTxBounds = composeRule.onNodeWithTag("mesh_dock_set_tx_!0000025a")
            .performScrollTo()
            .fetchSemanticsNode()
            .boundsInRoot
        assertTrue("Expected Set TX touch target >= 48dp, got ${setTxBounds.height}", setTxBounds.height >= minTouchPx - 1f)

        composeRule.onNodeWithTag("mesh_dock_set_tx_!0000025a").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(remoteNode.stableKey, txAssignedKey)

        composeRule.onNodeWithTag("mesh_dock_set_rx_!0000025a").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(remoteNode.stableKey, rxAssignedKey)

        composeRule.onNodeWithTag("mesh_dock_inspect_!0000025a").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(remoteNode.stableKey, inspectedKey)

        // Right map clusters remain strictly inside the map pane to the right of the dock rail.
        val wideRailBounds = composeRule.onNodeWithTag("tactical_wide_side_rail").fetchSemanticsNode().boundsInRoot
        val topRightClusterBounds = composeRule.onNodeWithTag("map_top_right_gis_cluster").fetchSemanticsNode().boundsInRoot
        val bottomRightClusterBounds = composeRule.onNodeWithTag("map_bottom_right_camera_cluster").fetchSemanticsNode().boundsInRoot
        assertTrue(topRightClusterBounds.left >= wideRailBounds.right - 1f)
        assertTrue(bottomRightClusterBounds.left >= wideRailBounds.right - 1f)
    }

    @Test
    @Config(qualifiers = "w680dp-h620dp")
    fun `unfolded narrow 680dp screen uses adaptive 320dp rail and expands bridge radio cards`() {
        composeRule.setContent {
            LEMeshTheme {
                Box(modifier = Modifier.size(680.dp, 620.dp)) {
                    MeshRfWorkspaceScreen(
                        activeMode = WorkspaceMode.BRIDGE,
                        viewportState = MapViewportState(),
                        meshState = NodeMapUiState(totalCount = 3),
                        viewshedState = ViewshedUiState(),
                        bridgeState = BridgeUiState(
                            txLat = 42.1400,
                            txLon = -80.0800,
                            rxLat = 42.1900,
                            rxLon = -79.9800,
                            txLabel = "Site A",
                            rxLabel = "Site B"
                        )
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val wideRailBounds = composeRule.onNodeWithTag("tactical_wide_side_rail").fetchSemanticsNode().boundsInRoot
        val minRailPx = with(composeRule.density) { 318.dp.toPx() }
        val maxRailPx = with(composeRule.density) { 324.dp.toPx() }
        assertTrue(
            "Expected adaptive 320dp dock on 680dp screen, got ${wideRailBounds.width}",
            wideRailBounds.width in minRailPx..maxRailPx
        )

        val rightClusterBounds = composeRule.onNodeWithTag("map_top_right_gis_cluster").fetchSemanticsNode().boundsInRoot
        assertTrue(rightClusterBounds.left >= wideRailBounds.right - 1f)

        composeRule.onNodeWithTag("bridge_tx_mast_slider").performScrollTo().assertExists()
        composeRule.onNodeWithTag("bridge_rx_mast_slider").performScrollTo().assertExists()
        composeRule.onNodeWithTag("bridge_relay_mast_slider").performScrollTo().assertExists()
    }
}
