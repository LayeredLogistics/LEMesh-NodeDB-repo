package us.lemesh.nodedb

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import us.lemesh.nodedb.data.LiveTravelTelemetry
import us.lemesh.nodedb.data.MapStylePrefsRepository
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.RangeTestState
import us.lemesh.nodedb.data.SurveyTrailState
import us.lemesh.nodedb.ui.BottomRightCameraCluster
import us.lemesh.nodedb.ui.CameraFollowMode
import us.lemesh.nodedb.ui.CenterTargetSource
import us.lemesh.nodedb.ui.HybridOverlayHolder
import us.lemesh.nodedb.ui.MapBaseLayer
import us.lemesh.nodedb.ui.MapBaseStyle
import us.lemesh.nodedb.ui.MapControlPill
import us.lemesh.nodedb.ui.MapStyleGridPopover
import us.lemesh.nodedb.ui.MapStylePreviewButton
import us.lemesh.nodedb.ui.MeshRfWorkspaceScreen
import us.lemesh.nodedb.ui.NodeMapViewModel
import us.lemesh.nodedb.ui.SharedCartoDarkOnlyLabelsSource
import us.lemesh.nodedb.ui.SharedEsriBoundariesOverlaySource
import us.lemesh.nodedb.ui.SharedEsriSatelliteSource
import us.lemesh.nodedb.ui.SharedEsriTerrainReliefSource
import us.lemesh.nodedb.ui.buildEsriBoundariesTileUrl
import us.lemesh.nodedb.ui.buildEsriImageryTileUrl
import us.lemesh.nodedb.ui.buildEsriTerrainReliefTileUrl
import us.lemesh.nodedb.ui.resolveCenterOnNodeOrGpsTarget
import us.lemesh.nodedb.ui.SharedUsgsTopoSource
import us.lemesh.nodedb.ui.mapAttributionFor
import us.lemesh.nodedb.ui.rfMapTileSource
import us.lemesh.nodedb.ui.state.MapViewportState
import us.lemesh.nodedb.ui.state.ViewshedRangePreset
import us.lemesh.nodedb.ui.state.WorkspaceMode
import us.lemesh.nodedb.ui.theme.HorizonTheme
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MapStyleAndControlPillTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun sevenMapStylesAndTileSources_useExactMappingsAndHybridOverlayStack() {
        val zoom = 14
        val x = 4549
        val y = 6090
        val idx = MapTileIndex.getTileIndex(zoom, x, y)

        assertEquals(
            "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/14/6090/4549",
            buildEsriImageryTileUrl(zoom, x, y)
        )
        assertEquals(
            buildEsriImageryTileUrl(zoom, x, y),
            SharedEsriSatelliteSource.getTileURLString(idx)
        )
        assertEquals(19, SharedEsriSatelliteSource.maximumZoomLevel)

        assertEquals(
            "https://server.arcgisonline.com/ArcGIS/rest/services/World_Topo_Map/MapServer/tile/14/6090/4549",
            buildEsriTerrainReliefTileUrl(zoom, x, y)
        )
        assertEquals(
            buildEsriTerrainReliefTileUrl(zoom, x, y),
            SharedEsriTerrainReliefSource.getTileURLString(idx)
        )

        assertEquals(
            "https://services.arcgisonline.com/ArcGIS/rest/services/Reference/World_Boundaries_and_Places/MapServer/tile/14/6090/4549",
            buildEsriBoundariesTileUrl(zoom, x, y)
        )
        assertEquals(
            buildEsriBoundariesTileUrl(zoom, x, y),
            SharedEsriBoundariesOverlaySource.getTileURLString(idx)
        )

        val cartoLabelsUrl = SharedCartoDarkOnlyLabelsSource.getTileURLString(idx)
        assertTrue(cartoLabelsUrl.contains(".basemaps.cartocdn.com/dark_only_labels/14/4549/6090.png"))

        assertEquals(SharedEsriSatelliteSource, rfMapTileSource(MapBaseLayer.ESRI_SATELLITE))
        assertEquals(SharedEsriSatelliteSource, rfMapTileSource(MapBaseLayer.ESRI_HYBRID))
        assertEquals(SharedEsriTerrainReliefSource, rfMapTileSource(MapBaseLayer.ESRI_TERRAIN_RELIEF))

        // Verify all styles round-trip cleanly to MapBaseLayer
        assertEquals(9, MapBaseStyle.entries.size)
        assertEquals(MapBaseLayer.DARK_MATTER, MapBaseStyle.DARK_TACTICAL.toBaseLayer())
        assertEquals(MapBaseLayer.POSITRON, MapBaseStyle.CLEAN_LIGHT.toBaseLayer())
        assertEquals(MapBaseLayer.OPEN_TOPO, MapBaseStyle.TOPO.toBaseLayer())
        assertEquals(MapBaseLayer.ESRI_SATELLITE, MapBaseStyle.SATELLITE.toBaseLayer())
        assertEquals(MapBaseLayer.ESRI_HYBRID, MapBaseStyle.HYBRID.toBaseLayer())
        assertEquals(MapBaseLayer.ESRI_TERRAIN_RELIEF, MapBaseStyle.TERRAIN_RELIEF.toBaseLayer())
        assertEquals(MapBaseLayer.VOYAGER, MapBaseStyle.DAYLIGHT_CRISP.toBaseLayer())
        assertEquals(MapBaseLayer.USGS_TOPO, MapBaseStyle.HIGH_CONTRAST.toBaseLayer())
        assertEquals(MapBaseLayer.DARK_NO_LABELS, MapBaseStyle.TACTICAL_MONO.toBaseLayer())
        assertEquals(SharedUsgsTopoSource, rfMapTileSource(MapBaseLayer.USGS_TOPO))
        assertTrue(mapAttributionFor(MapBaseLayer.OPEN_TOPO).contains("OpenTopoMap"))

        MapBaseStyle.entries.forEach { style ->
            assertEquals(style, MapBaseStyle.fromBaseLayer(style.toBaseLayer()))
        }

        val context = RuntimeEnvironment.getApplication()
        val holder = HybridOverlayHolder(context)
        val overlays = holder.getOverlays()
        assertEquals(2, overlays.size)
        holder.dispose()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun mapStylePrefsRepository_andViewModel_persistSevenStylesQuickFlipAndZoomToggle() = runTest {
        val app = RuntimeEnvironment.getApplication()
        val tempFile = File.createTempFile("map_style_test_", ".preferences_pb", app.cacheDir)
        tempFile.deleteOnExit()
        val testScope = TestScope(UnconfinedTestDispatcher(testScheduler))
        val dataStore = PreferenceDataStoreFactory.create(
            scope = testScope,
            produceFile = { tempFile }
        )
        val repo = MapStylePrefsRepository(dataStore = dataStore, scope = testScope)
        val vm = NodeMapViewModel(
            application = app,
            mapStylePrefsRepository = repo
        )

        val anchor = GeoPoint(42.1292, -80.0851)
        val n1 = sampleNode(1L, "!00000001", "ALPHA", 42.1292, -80.0851)
        val n2 = sampleNode(2L, "!00000002", "BRAVO", 42.1292, -80.0851)
        vm.triggerSpiderfy(anchor, listOf(n1, n2), emptyList())

        vm.selectMapStyle(MapBaseStyle.TERRAIN_RELIEF)
        assertEquals(MapBaseStyle.TERRAIN_RELIEF, vm.selectedMapStyle.value)
        assertEquals(MapBaseLayer.ESRI_TERRAIN_RELIEF, vm.uiState.value.baseLayer)
        assertEquals(MapBaseLayer.ESRI_TERRAIN_RELIEF, repo.readInitialBaseLayer())
        assertNotNull(vm.spiderfiedState.value)

        vm.selectMapStyle(MapBaseStyle.TACTICAL_MONO)
        assertEquals(MapBaseStyle.TACTICAL_MONO, vm.selectedMapStyle.value)
        assertEquals(MapBaseLayer.DARK_NO_LABELS, vm.uiState.value.baseLayer)
        assertEquals(MapBaseStyle.TERRAIN_RELIEF, vm.previousMapStyle.value)

        // Quick-flip swaps back to previous distinct style
        val flipped = vm.flipToPreviousMapStyle()
        assertEquals(MapBaseStyle.TERRAIN_RELIEF, flipped)
        assertEquals(MapBaseStyle.TERRAIN_RELIEF, vm.selectedMapStyle.value)
        assertEquals(MapBaseStyle.TACTICAL_MONO, vm.previousMapStyle.value)

        // Zoom rocker toggle persists via DataStore
        assertTrue(vm.showZoomButtons.value)
        vm.toggleShowZoomButtons()
        assertFalse(vm.showZoomButtons.value)
    }

    @Test
    fun mapStylePreviewButton_and3x2Plus1GridPopover_supportAll7StylesAndLongPressFlip() {
        var selectedStyle by mutableStateOf(MapBaseStyle.DARK_TACTICAL)
        var previousStyle by mutableStateOf(MapBaseStyle.HYBRID)
        var gridOpen by mutableStateOf(false)
        var longPressFlips = 0

        composeRule.setContent {
            HorizonTheme {
                Box {
                    MapStylePreviewButton(
                        currentStyle = selectedStyle,
                        onClick = { gridOpen = !gridOpen },
                        onLongClick = {
                            longPressFlips++
                            val old = selectedStyle
                            selectedStyle = previousStyle
                            previousStyle = old
                        },
                        isGridExpanded = gridOpen
                    )
                    if (gridOpen) {
                        MapStyleGridPopover(
                            selectedStyle = selectedStyle,
                            previousStyle = previousStyle,
                            onSelectStyle = { next ->
                                if (next != selectedStyle) {
                                    previousStyle = selectedStyle
                                    selectedStyle = next
                                }
                                gridOpen = false
                            }
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        val density = composeRule.density
        val buttonBounds = composeRule.onNodeWithTag("map_style_preview_button").fetchSemanticsNode().boundsInRoot
        with(density) {
            assertEquals(48f, buttonBounds.width.toDp().value, 0.5f)
            assertEquals(48f, buttonBounds.height.toDp().value, 0.5f)
        }

        // Long press quick-flips to previous style
        composeRule.onNodeWithTag("map_style_preview_button").performTouchInput { longClick() }
        composeRule.waitForIdle()
        assertEquals(1, longPressFlips)
        assertEquals(MapBaseStyle.HYBRID, selectedStyle)
        assertEquals(MapBaseStyle.DARK_TACTICAL, previousStyle)

        // Single tap opens 3x2 + 1 grid popover with featured Tactical Mono RF Overlay tile
        composeRule.onNodeWithTag("map_style_preview_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("map_style_grid_popover").assertIsDisplayed()

        MapBaseStyle.entries.forEach { style ->
            composeRule.onNodeWithTag("map_style_tile_${style.name.lowercase()}").assertIsDisplayed()
        }
        composeRule.onNodeWithText("RF Overlay").assertIsDisplayed()

        val monoBounds = composeRule.onNodeWithTag("map_style_tile_tactical_mono").fetchSemanticsNode().boundsInRoot
        val daylightBounds = composeRule.onNodeWithTag("map_style_tile_daylight_crisp").fetchSemanticsNode().boundsInRoot
        with(density) {
            assertEquals(88f, daylightBounds.width.toDp().value, 0.5f)
            assertEquals(62f, daylightBounds.height.toDp().value, 0.5f)
            assertEquals(184f, monoBounds.width.toDp().value, 0.5f)
            assertEquals(50f, monoBounds.height.toDp().value, 0.5f)
        }

        // Selecting Daylight Crisp updates active style and closes popover
        composeRule.onNodeWithTag("map_style_tile_daylight_crisp").performClick()
        composeRule.waitForIdle()
        assertEquals(MapBaseStyle.DAYLIGHT_CRISP, selectedStyle)
        composeRule.onNodeWithTag("map_style_grid_popover").assertDoesNotExist()
    }

    @Test
    fun bottomRightCameraCluster_autoHidesCompassAtNorthAndTogglesZoomRocker() {
        var zoom by mutableStateOf(14.0)
        var bearing by mutableFloatStateOf(0f)
        var followMode by mutableStateOf(CameraFollowMode.FREE_PAN)
        var showZoom by mutableStateOf(true)
        var resetClicks = 0

        composeRule.setContent {
            HorizonTheme {
                BottomRightCameraCluster(
                    currentZoom = zoom,
                    cameraBearingDeg = bearing,
                    cameraFollowMode = followMode,
                    showZoomButtons = showZoom,
                    onCenterGps = { followMode = followMode.nextMode() },
                    onResetNorth = {
                        resetClicks++
                        bearing = 0f
                    },
                    onZoomIn = { zoom += 1.0 },
                    onZoomOut = { zoom -= 1.0 }
                )
            }
        }
        composeRule.waitForIdle()

        // Compass is hidden when bearing is 0°
        composeRule.onNodeWithTag("map_bottom_right_camera_cluster").assertIsDisplayed()
        composeRule.onNodeWithTag("map_control_center_gps").assertIsDisplayed()
        composeRule.onNodeWithTag("map_control_compass_reset").assertDoesNotExist()
        composeRule.onNodeWithTag("map_control_zoom_in").assertIsDisplayed()
        composeRule.onNodeWithText("Z14").assertIsDisplayed()

        // Rotating map reveals compass with °T bearing; tapping resets to North and hides compass
        bearing = -45f
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("map_control_compass_reset").assertIsDisplayed()
        composeRule.onNodeWithText("45°T").assertIsDisplayed()
        composeRule.onNodeWithTag("map_control_compass_reset").performClick()
        composeRule.waitForIdle()
        assertEquals(1, resetClicks)
        composeRule.onNodeWithTag("map_control_compass_reset").assertDoesNotExist()

        // Follow button cycles 3 states
        composeRule.onNodeWithTag("map_control_center_gps").performClick()
        assertEquals(CameraFollowMode.FOLLOW_NORTH_UP, followMode)
        composeRule.onNodeWithTag("map_control_center_gps").performClick()
        assertEquals(CameraFollowMode.DRIVE_COURSE_UP, followMode)
        composeRule.onNodeWithTag("map_control_center_gps").performClick()
        assertEquals(CameraFollowMode.FREE_PAN, followMode)

        // Zoom buttons toggle cleanly
        showZoom = false
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("map_control_zoom_in").assertDoesNotExist()
        composeRule.onNodeWithTag("map_control_zoom_out").assertDoesNotExist()
    }

    @Test
    fun mapControlPill_rendersZoomReadoutCompassAndActionsWithoutStyleButton() {
        var zoom by mutableStateOf(14.0)
        var bearing by mutableStateOf(35f)
        var zoomInClicks = 0
        var zoomOutClicks = 0
        var resetNorthClicks = 0
        var centerGpsClicks = 0

        composeRule.setContent {
            HorizonTheme {
                MapControlPill(
                    currentZoom = zoom,
                    cameraBearingDeg = bearing,
                    onZoomIn = {
                        zoomInClicks++
                        zoom += 1.0
                    },
                    onZoomOut = {
                        zoomOutClicks++
                        zoom -= 1.0
                    },
                    onResetNorth = {
                        resetNorthClicks++
                        bearing = 0f
                    },
                    onCenterGps = { centerGpsClicks++ }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("map_control_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("map_control_style_button").assertDoesNotExist()
        composeRule.onNodeWithText("Z14").assertIsDisplayed()

        composeRule.onNodeWithTag("map_control_zoom_in").performClick()
        composeRule.waitForIdle()
        assertEquals(1, zoomInClicks)
        composeRule.onNodeWithText("Z15").assertIsDisplayed()

        composeRule.onNodeWithTag("map_control_zoom_out").performClick()
        composeRule.waitForIdle()
        assertEquals(1, zoomOutClicks)
        composeRule.onNodeWithText("Z14").assertIsDisplayed()

        composeRule.onNodeWithTag("map_control_compass_reset").performClick()
        composeRule.onNodeWithTag("map_control_center_gps").performClick()
        composeRule.waitForIdle()
        assertEquals(1, resetNorthClicks)
        assertEquals(0f, bearing, 0.01f)
        assertEquals(1, centerGpsClicks)
    }

    @Test
    fun resolveCenterOnNodeOrGpsTarget_respectsRadioThenDeviceGpsThenTxPriority() {
        val radioNode = sampleNode(0x101L, "!00000101", "MYRD", 42.10, -80.10, isSelf = true)
        val deviceLoc = 42.20 to -80.20

        val fromRadio = resolveCenterOnNodeOrGpsTarget(
            allNodes = listOf(radioNode),
            selfNode = radioNode,
            connectedRadioNodeNum = 0x101L,
            deviceLocation = deviceLoc,
            activeMode = WorkspaceMode.VIEWSHED,
            viewshedRangePreset = ViewshedRangePreset.DEM_10KM,
            viewshedTxLat = 42.30,
            viewshedTxLon = -80.30,
            bridgeTxLat = null,
            bridgeTxLon = null,
            lidarTxLat = null,
            lidarTxLon = null
        )
        assertNotNull(fromRadio)
        assertEquals(CenterTargetSource.CONNECTED_RADIO, fromRadio!!.source)
        assertEquals(42.10, fromRadio.point.latitude, 1e-5)

        val fromDevice = resolveCenterOnNodeOrGpsTarget(
            allNodes = emptyList(),
            selfNode = null,
            connectedRadioNodeNum = null,
            deviceLocation = deviceLoc,
            activeMode = WorkspaceMode.VIEWSHED,
            viewshedRangePreset = ViewshedRangePreset.DEM_10KM,
            viewshedTxLat = 42.30,
            viewshedTxLon = -80.30,
            bridgeTxLat = null,
            bridgeTxLon = null,
            lidarTxLat = null,
            lidarTxLon = null
        )
        assertNotNull(fromDevice)
        assertEquals(CenterTargetSource.DEVICE_GPS, fromDevice!!.source)

        val fromActiveTx = resolveCenterOnNodeOrGpsTarget(
            allNodes = emptyList(),
            selfNode = null,
            connectedRadioNodeNum = null,
            deviceLocation = null,
            activeMode = WorkspaceMode.BRIDGE,
            viewshedRangePreset = ViewshedRangePreset.DEM_10KM,
            viewshedTxLat = 42.30,
            viewshedTxLon = -80.30,
            bridgeTxLat = 42.40,
            bridgeTxLon = -80.40,
            lidarTxLat = null,
            lidarTxLon = null
        )
        assertNotNull(fromActiveTx)
        assertEquals(CenterTargetSource.ACTIVE_TX_SITE, fromActiveTx!!.source)

        val noneAvailable = resolveCenterOnNodeOrGpsTarget(
            allNodes = emptyList(),
            selfNode = null,
            connectedRadioNodeNum = null,
            deviceLocation = null,
            activeMode = WorkspaceMode.MESH,
            viewshedRangePreset = ViewshedRangePreset.DEM_10KM,
            viewshedTxLat = null,
            viewshedTxLon = null,
            bridgeTxLat = null,
            bridgeTxLon = null,
            lidarTxLat = null,
            lidarTxLon = null
        )
        assertNull(noneAvailable)
    }

    @Test
    @Config(qualifiers = "w411dp-h760dp")
    fun workspaceScreen_edgeToEdgeMeshMapAndSplitCornerOverlayBehaveCleanlyWithoutOverlap() {
        var mode by mutableStateOf(WorkspaceMode.MESH)
        var surveyState by mutableStateOf(SurveyTrailState(isRecording = false))
        var rangeState by mutableStateOf(RangeTestState(isActive = false))
        var showZoom by mutableStateOf(true)
        var liveTelemetry by mutableStateOf(
            LiveTravelTelemetry(
                latitude = 42.13,
                longitude = -80.08,
                altitudeMeters = 215.0,
                speedMps = 12.5f,
                bearingDeg = 285f
            )
        )

        composeRule.setContent {
            HorizonTheme {
                Box(modifier = Modifier.size(width = 411.dp, height = 760.dp)) {
                    MeshRfWorkspaceScreen(
                        activeMode = mode,
                        viewportState = MapViewportState(),
                        onSwitchMode = { mode = it },
                        surveyTrailState = surveyState,
                        rangeTestState = rangeState,
                        liveTravelTelemetry = liveTelemetry,
                        showZoomButtons = showZoom,
                        onToggleShowZoomButtons = { showZoom = !showZoom }
                    )
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.waitForIdle()

        // Idle Mesh Map has NO bottom drawer, NO Place TX/RX bar, and NO travel telemetry pill
        composeRule.onNodeWithTag("tactical_bottom_drawer").assertDoesNotExist()
        composeRule.onNodeWithTag("viewshed_place_tx_button").assertDoesNotExist()
        composeRule.onNodeWithTag("bridge_place_tx_button").assertDoesNotExist()
        composeRule.onNodeWithTag("mesh_travel_telemetry_pill").assertDoesNotExist()
        composeRule.onNodeWithTag("map_top_right_gis_cluster").assertIsDisplayed()
        composeRule.onNodeWithTag("map_bottom_right_camera_cluster").assertIsDisplayed()

        // Split corner clusters remain vertically separated with an open middle-right edge
        val density = composeRule.density
        val topHud = composeRule.onNodeWithTag("horizon_radio_status_bar").fetchSemanticsNode().boundsInRoot
        val topCluster = composeRule.onNodeWithTag("map_top_right_gis_cluster").fetchSemanticsNode().boundsInRoot
        val bottomCluster = composeRule.onNodeWithTag("map_bottom_right_camera_cluster").fetchSemanticsNode().boundsInRoot
        with(density) {
            assertTrue(topCluster.top >= topHud.bottom + 6.dp.toPx())
            assertTrue(bottomCluster.top >= topCluster.bottom + 4.dp.toPx())
            assertTrue(bottomCluster.bottom > topCluster.bottom)
        }

        // Activating Drive-Test Trail surfaces the floating travel telemetry pill without clipping BottomRightCameraCluster
        surveyState = SurveyTrailState(isRecording = true)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("mesh_travel_telemetry_pill").assertIsDisplayed()
        composeRule.onNodeWithText("45 km/h • 285°T • 215m").assertIsDisplayed()
        val pillBounds = composeRule.onNodeWithTag("mesh_travel_telemetry_pill").fetchSemanticsNode().boundsInRoot
        assertTrue(pillBounds.right <= bottomCluster.left + 1f)

        // Deactivating Drive-Test Trail and activating Range Test keeps the pill visible, then hides when idle
        surveyState = SurveyTrailState(isRecording = false)
        rangeState = RangeTestState(isActive = true)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("mesh_travel_telemetry_pill").assertIsDisplayed()

        rangeState = RangeTestState(isActive = false)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("mesh_travel_telemetry_pill").assertDoesNotExist()

        // Layers popover toggles Zoom Rocker cleanly
        composeRule.onNodeWithTag("map_control_layers").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("layers_popover_show_zoom_rocker").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertFalse(showZoom)
        composeRule.onNodeWithTag("map_control_zoom_in").assertDoesNotExist()

        // Re-enable Zoom Rocker and switch to Viewshed -> BottomRightCameraCluster slides above expanded dock
        composeRule.onNodeWithTag("layers_popover_show_zoom_rocker").performClick()
        composeRule.onNodeWithTag("map_popover_dismiss_scrim").performClick()
        composeRule.waitForIdle()
        mode = WorkspaceMode.VIEWSHED
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.waitForIdle()

        val cameraCollapsed = composeRule.onNodeWithTag("map_bottom_right_camera_cluster").fetchSemanticsNode().boundsInRoot
        val dockCollapsed = composeRule.onNodeWithTag("tactical_bottom_drawer").fetchSemanticsNode().boundsInRoot
        with(density) {
            assertTrue(cameraCollapsed.bottom <= dockCollapsed.top - 10.dp.toPx())
        }

        composeRule.onNodeWithTag("viewshed_drawer_toggle").performClick()
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.waitForIdle()

        val cameraExpanded = composeRule.onNodeWithTag("map_bottom_right_camera_cluster").fetchSemanticsNode().boundsInRoot
        val dockExpanded = composeRule.onNodeWithTag("tactical_bottom_drawer").fetchSemanticsNode().boundsInRoot
        with(density) {
            assertTrue(dockExpanded.top < dockCollapsed.top - 40.dp.toPx())
            assertTrue(cameraExpanded.bottom < cameraCollapsed.bottom - 40.dp.toPx())
            assertTrue(cameraExpanded.bottom <= dockExpanded.top - 10.dp.toPx())
        }
    }

    private fun sampleNode(
        num: Long,
        id: String,
        shortName: String,
        lat: Double,
        lon: Double,
        isSelf: Boolean = false
    ): MeshNode = MeshNode(
        num = num,
        id = id,
        longName = shortName,
        shortName = shortName,
        hwModel = "RAK4631",
        role = "CLIENT",
        latitude = lat,
        longitude = lon,
        altitude = 200,
        hopsAway = 0,
        viaMqtt = false,
        isFavorite = false,
        isSelf = isSelf,
        snr = 6.0,
        rssi = -80,
        lastHeard = 1_730_000_000L,
        deviceMetrics = null,
        environmentMetrics = null,
        rawJson = "{}",
        isManual = false
    )
}
