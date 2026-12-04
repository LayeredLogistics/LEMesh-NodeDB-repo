package us.lemesh.nodedb

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import us.lemesh.nodedb.data.LiveSyncStatus
import us.lemesh.nodedb.data.LiveSyncUiState
import us.lemesh.nodedb.ui.BridgeUiState
import us.lemesh.nodedb.ui.MapBaseLayer
import us.lemesh.nodedb.ui.MapToolsBottomSheet
import us.lemesh.nodedb.ui.MapToolsLegendMode
import us.lemesh.nodedb.ui.state.MapViewportState
import us.lemesh.nodedb.ui.MeshRfWorkspaceScreen
import us.lemesh.nodedb.ui.NodeMapFiltersSheet
import us.lemesh.nodedb.ui.NodeMapUiState
import us.lemesh.nodedb.ui.RfRadioParamsSection
import us.lemesh.nodedb.ui.ViewshedUiState
import us.lemesh.nodedb.ui.state.WorkspaceMode
import us.lemesh.nodedb.ui.theme.LEMeshTheme
import us.lemesh.nodedb.ui.theme.NodeMultiHopSky
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StreamlinedUiComposeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `rf radio params starts with advanced section collapsed and expands on tap`() {
        composeRule.setContent {
            LEMeshTheme {
                RfRadioParamsSection(
                    radiusLabel = "Max Calculation Radius",
                    radiusKm = 25,
                    radiusTagPrefix = "radius_chip_",
                    selectedRadiusColor = NodeMultiHopSky,
                    frequencyText = "906.875",
                    txPowerDbm = 30f,
                    antennaGainDbi = 5.8f,
                    sensitivityDbm = -130f,
                    opacityLabel = "Heatmap Opacity",
                    overlayOpacity = 0.68f,
                    errorMessage = null,
                    onRadiusKmChange = {},
                    onFrequencyChange = {},
                    onTxPowerChange = {},
                    onAntennaGainChange = {},
                    onSensitivityChange = {},
                    onOpacityChange = {},
                    onDismissError = {}
                )
            }
        }

        // Radius chips are visible upfront
        composeRule.onNodeWithTag("radius_chip_25").assertIsDisplayed()
        // Advanced RF accordion starts collapsed
        composeRule.onNodeWithTag("radius_chip_advanced_rf_toggle").assertIsDisplayed()
        composeRule.onNodeWithTag("live_radio_rf_telemetry_pill").assertDoesNotExist()
        composeRule.onNodeWithText("Freq (MHz)").assertDoesNotExist()
        composeRule.onNodeWithText("TX Power").assertDoesNotExist()

        // Tapping toggle reveals read-only Live RF telemetry pill & TX Power without Freq (MHz) manual input
        composeRule.onNodeWithTag("radius_chip_advanced_rf_toggle").performClick()
        composeRule.onNodeWithText("Freq (MHz)").assertDoesNotExist()
        composeRule.onNodeWithTag("live_radio_rf_telemetry_pill").assertIsDisplayed()
        composeRule.onNodeWithText("TX Power").assertIsDisplayed()
    }

    @Test
    fun `map tools bottom sheet displays contextual legend and actions without duplicate basemap grid`() {
        var exported = false
        var clearedOverlay = false

        composeRule.setContent {
            LEMeshTheme {
                MapToolsBottomSheet(
                    baseLayer = MapBaseLayer.DARK_MATTER,
                    legendMode = MapToolsLegendMode.BRIDGE,
                    sensitivityDbm = -130.0,
                    testTagPrefix = "bridge",
                    onSelectBaseLayer = {},
                    onExport = { exported = true },
                    hasClearableOverlay = true,
                    onClearOverlay = { clearedOverlay = true },
                    hasResettablePins = true,
                    onResetPins = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("bridge_base_layer_osm_standard").assertDoesNotExist()

        composeRule.onNodeWithText("Mutual Bridge RSSI").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("bridge_clear_overlay_button").performScrollTo().performClick()
        assertTrue(clearedOverlay)

        composeRule.onNodeWithTag("bridge_export_button").performScrollTo().performClick()
        assertTrue(exported)
    }

    @Test
    fun `node map filters sheet toggles visibility and triggers field tools`() {
        var mqttToggled = false
        var losToggled = false
        var directLinksOpened = false

        composeRule.setContent {
            LEMeshTheme {
                NodeMapFiltersSheet(
                    uiState = NodeMapUiState(
                        hasLoadedFile = true,
                        loadedFileName = "sample.json",
                        totalCount = 12,
                        plottedGpsCount = 9
                    ),
                    onToggleShowMqtt = { mqttToggled = true },
                    onToggleRfSightlines = {},
                    onToggleFavoritesOnly = {},
                    onToggleLosMode = { losToggled = true },
                    onToggleMeasureMode = {},
                    onOpenDirectLinksSheet = { directLinksOpened = true },
                    onOpenNoGpsSheet = {},
                    onLoadJsonClick = {},
                    onClearJsonClick = {},
                    onResetFilters = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("chip_show_mqtt").performScrollTo().performClick()
        assertTrue(mqttToggled)

        composeRule.onNodeWithTag("chip_los_profile").performScrollTo().performClick()
        assertTrue(losToggled)

        composeRule.onNodeWithTag("chip_direct_links").performScrollTo().performClick()
        assertTrue(directLinksOpened)
    }

    @Test
    @Config(qualifiers = "w412dp-h820dp")
    fun `unified top card hides standby buttons when loaded and wraps viewshed and bridge with collapse toggle`() {
        var activeMode by mutableStateOf(WorkspaceMode.MESH)
        var loaded by mutableStateOf(false)

        composeRule.setContent {
            LEMeshTheme {
                Box(modifier = Modifier.size(width = 412.dp, height = 820.dp)) {
                    MeshRfWorkspaceScreen(
                        activeMode = activeMode,
                        viewportState = MapViewportState(),
                        meshState = NodeMapUiState(
                            hasLoadedFile = loaded,
                            loadedFileName = if (loaded) "mesh.json" else null,
                            totalCount = if (loaded) 3 else 0
                        ),
                        viewshedState = ViewshedUiState(),
                        bridgeState = BridgeUiState(),
                        liveSyncState = LiveSyncUiState(status = LiveSyncStatus.CONNECTED),
                        onSwitchMode = { activeMode = it }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Slim top HUD shows Live Sync badge cleanly without duplicate basemap quick toggle
        composeRule.onNodeWithTag("unified_horizon_top_card").assertIsDisplayed()
        composeRule.onNodeWithTag("live_sync_toolbar_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("basemap_quick_toggle").assertDoesNotExist()

        // Expand bottom drawer on Mesh standby -> shows Load JSON, Add Node, layers, DEM, and search
        composeRule.onNodeWithTag("mesh_drawer_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("load_json_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("standby_add_node_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("chip_saved_layers").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("offline_maps_toolbar_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("map_search_input").performScrollTo().assertIsDisplayed()

        // Loaded NodeDB hides standby Load JSON row while preserving search
        loaded = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("load_json_button").assertDoesNotExist()
        composeRule.onNodeWithTag("map_search_input").performScrollTo().assertIsDisplayed()

        // Switching to Viewshed (drawer already HALF) reveals presets, viewshed layers, Place TX/RX & collapse toggle
        activeMode = WorkspaceMode.VIEWSHED
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("viewshed_preset_lidar_2km").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("viewshed_layers_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("viewshed_place_tx_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("viewshed_place_rx_button").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("viewshed_drawer_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("viewshed_preset_lidar_2km").assertDoesNotExist()
        composeRule.onNodeWithTag("viewshed_drawer_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("viewshed_preset_lidar_2km").performScrollTo().assertIsDisplayed()

        // Switching to Bridge (drawer stays HALF) exposes bridge placement controls
        activeMode = WorkspaceMode.BRIDGE
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bridge_place_tx_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("bridge_place_rx_button").performScrollTo().assertIsDisplayed()
    }
}
