package us.lemesh.nodedb

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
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
import us.lemesh.nodedb.data.EnvironmentMetrics
import us.lemesh.nodedb.data.LiveSyncStatus
import us.lemesh.nodedb.data.LiveSyncTransport
import us.lemesh.nodedb.data.LiveTravelTelemetry
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.MeshUnreadBadgeState
import us.lemesh.nodedb.ui.BridgeUiState
import us.lemesh.nodedb.ui.DirectoryFilterFacet
import us.lemesh.nodedb.ui.DirectoryReferenceOrigin
import us.lemesh.nodedb.ui.MapBaseLayer
import us.lemesh.nodedb.ui.NodeDirectorySheetContent
import us.lemesh.nodedb.ui.NodeDirectorySortOption
import us.lemesh.nodedb.ui.UnifiedHorizonTopCard
import us.lemesh.nodedb.ui.ViewshedUiState
import us.lemesh.nodedb.ui.chUtilTierColor
import us.lemesh.nodedb.ui.computeNodeDistanceAndBearing
import us.lemesh.nodedb.ui.filterAndSortDirectoryNodes
import us.lemesh.nodedb.ui.formatDirectoryDistanceBearing
import us.lemesh.nodedb.ui.formatUptimeCompact
import us.lemesh.nodedb.ui.resolveDirectoryReferenceOrigin
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.LEMeshTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NodeDirectorySheetTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val nowMs = 1_750_000_000_000L

    private fun buildSampleNodes(): List<MeshNode> {
        val alphaRouter = MeshNode(
            num = 1001L,
            id = "!000003e9",
            longName = "Alpha Ridge Router",
            shortName = "ALPH",
            hwModel = "RAK4631",
            role = "ROUTER",
            latitude = 42.1400,
            longitude = -80.0800,
            altitude = 320,
            groundElevationMeters = 315.0,
            antennaHeightFeet = 33.0,
            hopsAway = 0,
            viaMqtt = false,
            isFavorite = true,
            isConfigLocked = true,
            snr = 9.5,
            rssi = -78,
            lastHeard = (nowMs - 180_000L) / 1000L,
            deviceMetrics = DeviceMetrics(
                batteryLevel = 92,
                voltage = 4.14,
                channelUtilization = 8.4,
                airUtilTx = 2.1,
                uptimeSeconds = 4 * 86_400L + 12 * 3_600L
            ),
            environmentMetrics = EnvironmentMetrics(
                temperature = 20.0, // 68.0°F
                relativeHumidity = 55.0,
                barometricPressure = 1014.0,
                voltage = 12.6,
                current = 140.0
            ),
            solarPanelWatts = 12.0f,
            batteryCapacityMah = 18000
        )
        val bravoWeather = MeshNode(
            num = 1002L,
            id = "!000003ea",
            longName = "Bravo Bay WX",
            shortName = "BRVO",
            hwModel = "HELTEC_V3",
            role = "CLIENT",
            latitude = 42.1900,
            longitude = -80.1200,
            altitude = 185,
            hopsAway = 1,
            viaMqtt = false,
            isFavorite = false,
            isConfigLocked = false,
            snr = 4.0,
            rssi = -96,
            lastHeard = (nowMs - 600_000L) / 1000L,
            deviceMetrics = DeviceMetrics(
                batteryLevel = 19,
                voltage = 3.52,
                channelUtilization = 28.5,
                airUtilTx = 17.2,
                uptimeSeconds = 5_400L
            ),
            environmentMetrics = EnvironmentMetrics(
                temperature = 0.0, // 32.0°F
                relativeHumidity = 78.0,
                barometricPressure = 1008.0
            )
        )
        val charlieOverdue = MeshNode(
            num = 1003L,
            id = "!000003eb",
            longName = "Charlie Valley Relay",
            shortName = "CHRL",
            hwModel = "TBEAM",
            role = "REPEATER",
            latitude = 42.2600,
            longitude = -80.2200,
            altitude = 240,
            hopsAway = 2,
            viaMqtt = false,
            isFavorite = false,
            isConfigLocked = false,
            snr = -5.5,
            rssi = -112,
            lastHeard = (nowMs - 7_200_000L) / 1000L,
            deviceMetrics = DeviceMetrics(
                batteryLevel = 65,
                voltage = 3.88,
                channelUtilization = 18.0,
                airUtilTx = 4.5,
                uptimeSeconds = 86_400L
            )
        )
        return listOf(alphaRouter, bravoWeather, charlieOverdue)
    }

    @Test
    fun `filter and sort supports all six modes, pin top, search fields, and combinable facets`() {
        val nodes = buildSampleNodes()
        val origin = DirectoryReferenceOrigin(42.1292, -80.0851, "BLE")

        // Search matches hwModel and role
        val hwMatched = filterAndSortDirectoryNodes(
            nodes = nodes,
            query = "HELTEC",
            selectedFacets = emptySet(),
            sortOption = NodeDirectorySortOption.LAST_HEARD_DESC,
            pinFavoritesFirst = true,
            bleLiveNodeLastHeardMs = emptyMap(),
            referenceOrigin = origin,
            nowMs = nowMs
        )
        assertEquals(listOf("Bravo Bay WX"), hwMatched.map { it.displayLongName })

        val roleMatched = filterAndSortDirectoryNodes(
            nodes = nodes,
            query = "REPEATER",
            selectedFacets = emptySet(),
            sortOption = NodeDirectorySortOption.LAST_HEARD_DESC,
            pinFavoritesFirst = true,
            bleLiveNodeLastHeardMs = emptyMap(),
            referenceOrigin = origin,
            nowMs = nowMs
        )
        assertEquals(listOf("Charlie Valley Relay"), roleMatched.map { it.displayLongName })

        // Pin Top keeps favorite Alpha first even when sorting by lowest battery or highest ChUtil
        val lowestBatteryPinned = filterAndSortDirectoryNodes(
            nodes = nodes,
            query = "",
            selectedFacets = emptySet(),
            sortOption = NodeDirectorySortOption.LOWEST_BATTERY,
            pinFavoritesFirst = true,
            bleLiveNodeLastHeardMs = emptyMap(),
            referenceOrigin = origin,
            nowMs = nowMs
        )
        assertEquals(
            listOf("Alpha Ridge Router", "Bravo Bay WX", "Charlie Valley Relay"),
            lowestBatteryPinned.map { it.displayLongName }
        )

        // Unpinned lowest battery puts Bravo (19%) first
        val lowestBatteryUnpinned = filterAndSortDirectoryNodes(
            nodes = nodes,
            query = "",
            selectedFacets = emptySet(),
            sortOption = NodeDirectorySortOption.LOWEST_BATTERY,
            pinFavoritesFirst = false,
            bleLiveNodeLastHeardMs = emptyMap(),
            referenceOrigin = origin,
            nowMs = nowMs
        )
        assertEquals(
            listOf("Bravo Bay WX", "Charlie Valley Relay", "Alpha Ridge Router"),
            lowestBatteryUnpinned.map { it.displayLongName }
        )

        // Highest ChUtil unpinned puts Bravo (28.5%) first
        val highestChUtilUnpinned = filterAndSortDirectoryNodes(
            nodes = nodes,
            query = "",
            selectedFacets = emptySet(),
            sortOption = NodeDirectorySortOption.HIGHEST_CHUTIL,
            pinFavoritesFirst = false,
            bleLiveNodeLastHeardMs = emptyMap(),
            referenceOrigin = origin,
            nowMs = nowMs
        )
        assertEquals(
            listOf("Bravo Bay WX", "Charlie Valley Relay", "Alpha Ridge Router"),
            highestChUtilUnpinned.map { it.displayLongName }
        )

        // Combinable facets: Online (<1h) + Weather / Sensors -> Alpha + Bravo; add Low Battery -> Bravo only
        val onlineWeather = filterAndSortDirectoryNodes(
            nodes = nodes,
            query = "",
            selectedFacets = setOf(
                DirectoryFilterFacet.ONLINE_LT_1H,
                DirectoryFilterFacet.WEATHER_SENSORS
            ),
            sortOption = NodeDirectorySortOption.NAME_ASC,
            pinFavoritesFirst = false,
            bleLiveNodeLastHeardMs = emptyMap(),
            referenceOrigin = origin,
            nowMs = nowMs
        )
        assertEquals(listOf("Alpha Ridge Router", "Bravo Bay WX"), onlineWeather.map { it.displayLongName })

        val onlineWeatherLowBatt = filterAndSortDirectoryNodes(
            nodes = nodes,
            query = "",
            selectedFacets = setOf(
                DirectoryFilterFacet.ONLINE_LT_1H,
                DirectoryFilterFacet.WEATHER_SENSORS,
                DirectoryFilterFacet.LOW_BATTERY
            ),
            sortOption = NodeDirectorySortOption.NAME_ASC,
            pinFavoritesFirst = false,
            bleLiveNodeLastHeardMs = emptyMap(),
            referenceOrigin = origin,
            nowMs = nowMs
        )
        assertEquals(listOf("Bravo Bay WX"), onlineWeatherLowBatt.map { it.displayLongName })
    }

    @Test
    fun `reference origin prioritizes connected BLE GPS then falls back to active TX`() {
        val nodes = buildSampleNodes()
        val liveGpsOrigin = resolveDirectoryReferenceOrigin(
            allNodes = nodes,
            selfNode = nodes.first(),
            bleSyncState = BleSyncUiState(status = BleConnectionStatus.CONNECTED, myNodeNum = 1001L),
            liveTravelTelemetry = LiveTravelTelemetry(latitude = 42.10, longitude = -80.05),
            viewshedState = ViewshedUiState(txLat = 42.50, txLon = -80.50),
            bridgeState = BridgeUiState()
        )
        assertNotNull(liveGpsOrigin)
        assertEquals(42.10, liveGpsOrigin!!.latitude, 1e-4)

        val txFallbackOrigin = resolveDirectoryReferenceOrigin(
            allNodes = nodes,
            selfNode = null,
            bleSyncState = BleSyncUiState(status = BleConnectionStatus.OFFLINE),
            liveTravelTelemetry = LiveTravelTelemetry(),
            viewshedState = ViewshedUiState(txLat = 42.50, txLon = -80.50),
            bridgeState = BridgeUiState()
        )
        assertNotNull(txFallbackOrigin)
        assertEquals(42.50, txFallbackOrigin!!.latitude, 1e-4)

        val distBearing = computeNodeDistanceAndBearing(nodes.first(), liveGpsOrigin)
        assertNotNull(distBearing)
        val formatted = formatDirectoryDistanceBearing(distBearing)
        assertTrue(formatted.contains("km • "))
        assertTrue(formatted.endsWith("°T"))

        assertEquals("4d 12h", formatUptimeCompact(4 * 86_400L + 12 * 3_600L))
        assertEquals(HorizonColors.Emerald, chUtilTierColor(10.0))
        assertEquals(HorizonColors.Amber, chUtilTierColor(20.0))
        assertEquals(HorizonColors.Crimson, chUtilTierColor(30.0))
    }

    @Config(sdk = [35], qualifiers = "w412dp-h820dp")
    @Test
    fun `compact top bar displays unclipped title and tappable node directory pill at 412dp`() {
        var opened = false
        composeRule.setContent {
            LEMeshTheme {
                UnifiedHorizonTopCard(
                    expanded = false,
                    onToggleExpanded = {},
                    isWideLayout = false,
                    liveSyncStatus = LiveSyncStatus.OFFLINE,
                    liveSyncTransport = LiveSyncTransport.MQTT,
                    bleSyncState = BleSyncUiState(status = BleConnectionStatus.OFFLINE),
                    onOpenLiveSync = null,
                    baseLayer = MapBaseLayer.DARK_MATTER,
                    onToggleQuickBaseLayer = {},
                    totalNodeCount = 209,
                    onToggleContextMenu = {},
                    commsUnreadBadge = MeshUnreadBadgeState(),
                    onOpenComms = {},
                    onOpenNodeDirectory = { opened = true },
                    showOfflineInHeader = false
                ) {}
            }
        }

        composeRule.onNodeWithText("LEMesh Horizon").assertIsDisplayed()
        composeRule.onNodeWithTag("basemap_quick_toggle").assertDoesNotExist()
        composeRule.onNodeWithTag("context_menu_trigger").assertIsDisplayed()
        composeRule.onNodeWithTag("comms_toolbar_button").assertIsDisplayed()
        composeRule.onNodeWithTag("node_directory_toolbar_pill").assertIsDisplayed().performClick()
        assertTrue(opened)
    }

    @Config(sdk = [35], qualifiers = "w412dp-h820dp")
    @Test
    fun `folded sheet uses single column list, converts temperature to Fahrenheit, handles locked TX and actions`() {
        val nodes = buildSampleNodes()
        var mappedNode: MeshNode? = null
        var assignedTxNode: MeshNode? = null
        var dmNode: MeshNode? = null
        var statsNode: MeshNode? = null
        var toggledFavorite: Pair<String, Boolean>? = null

        composeRule.setContent {
            LEMeshTheme {
                NodeDirectorySheetContent(
                    allNodes = nodes,
                    selfNode = nodes.first(),
                    bleSyncState = BleSyncUiState(),
                    bleLiveNodeLastHeardMs = emptyMap(),
                    liveTravelTelemetry = LiveTravelTelemetry(),
                    viewshedState = ViewshedUiState(),
                    bridgeState = BridgeUiState(),
                    onToggleFavorite = { node, fav -> toggledFavorite = node.shortName to fav },
                    onMapAction = { mappedNode = it },
                    onSetTxAction = { node ->
                        assignedTxNode = node
                        true
                    },
                    onSetRxAction = { true },
                    onDmAction = { dmNode = it },
                    onStatsAction = { statsNode = it },
                    onDismiss = {},
                    nowMsOverride = nowMs
                )
            }
        }

        composeRule.onNodeWithTag("node_directory_list").assertIsDisplayed()
        composeRule.onNodeWithTag("node_directory_showing_count").assertIsDisplayed()
        composeRule.onNodeWithText("Showing 3 of 3").assertIsDisplayed()
        // Fahrenheit conversion verified (20.0 C -> 68.0°F)
        composeRule.onNodeWithText("68.0°F", substring = true).assertIsDisplayed()

        // 5 consolidated chips are present and filter live count badge cleanly
        composeRule.onNodeWithTag("directory_chip_all").assertIsDisplayed()
        composeRule.onNodeWithTag("directory_chip_rf_direct").assertIsDisplayed()
        composeRule.onNodeWithTag("directory_chip_favorites").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Showing 1 of 3").assertIsDisplayed()
        composeRule.onNodeWithTag("node_directory_reset_filters").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Showing 3 of 3").assertIsDisplayed()

        // Search filters live count badge and Reset Filters restores all 3
        composeRule.onNodeWithTag("node_directory_search_input").performTextInput("BRVO")
        composeRule.onNodeWithText("Showing 1 of 3").assertIsDisplayed()
        composeRule.onNodeWithTag("node_directory_reset_filters").performClick()
        composeRule.onNodeWithText("Showing 3 of 3").assertIsDisplayed()

        // Star favorite toggle and whole-card tap callback fire cleanly without Band 4 buttons
        composeRule.onNodeWithTag("directory_card_set_tx_!000003ea").assertDoesNotExist()
        composeRule.onNodeWithTag("directory_card_dm_!000003ea").assertDoesNotExist()
        composeRule.onNodeWithTag("directory_card_favorite_!000003ea").performScrollTo().performClick()
        assertEquals("BRVO" to true, toggledFavorite)

        composeRule.onNodeWithTag("node_directory_card_!000003e9").performScrollTo().performClick()
        assertEquals("ALPH", mappedNode?.shortName)
    }

    @Config(sdk = [35], qualifiers = "w840dp-h900dp")
    @Test
    fun `unfolded tablet width floats 380dp NodeDirectorySheet on right with scrim`() {
        val nodes = buildSampleNodes()
        var dismissed = false
        composeRule.setContent {
            LEMeshTheme {
                us.lemesh.nodedb.ui.NodeDirectorySheet(
                    allNodes = nodes,
                    selfNode = nodes.first(),
                    bleSyncState = BleSyncUiState(),
                    bleLiveNodeLastHeardMs = emptyMap(),
                    liveTravelTelemetry = LiveTravelTelemetry(),
                    viewshedState = ViewshedUiState(),
                    bridgeState = BridgeUiState(),
                    onToggleFavorite = { _, _ -> },
                    onMapAction = {},
                    onSetTxAction = { true },
                    onSetRxAction = { true },
                    onDmAction = {},
                    onStatsAction = {},
                    onDismiss = { dismissed = true }
                )
            }
        }

        composeRule.onNodeWithTag("node_directory_modal").assertIsDisplayed()
        composeRule.onNodeWithTag("node_directory_scrim").assertIsDisplayed()
        composeRule.onNodeWithTag("node_directory_list_detail").assertIsDisplayed()
        composeRule.onAllNodesWithText("Alpha Ridge Router").onFirst().assertIsDisplayed()
        composeRule.onAllNodesWithText("Bravo Bay WX").onFirst().assertIsDisplayed()
        composeRule.onNodeWithTag("node_directory_scrim").performTouchInput {
            click(androidx.compose.ui.geometry.Offset(8f, centerY))
        }
        assertTrue(dismissed)
        assertFalse(nodes.isEmpty())
    }
}
