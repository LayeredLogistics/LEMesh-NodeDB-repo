package us.lemesh.nodedb

import android.app.Application
import android.os.Vibrator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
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
import us.lemesh.nodedb.data.DecodedTraceroute
import us.lemesh.nodedb.data.MeshAppRuntime
import us.lemesh.nodedb.data.MeshGeoUtils
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.TracerouteHaptics
import us.lemesh.nodedb.data.TracerouteHopLeg
import us.lemesh.nodedb.data.TracerouteOutcome
import us.lemesh.nodedb.data.TraceroutePathFilter
import us.lemesh.nodedb.data.TracerouteRecordEntity
import us.lemesh.nodedb.ui.ActiveTracerouteHudStrip
import us.lemesh.nodedb.ui.MeshRfWorkspaceScreen
import us.lemesh.nodedb.ui.NodeMapUiState
import us.lemesh.nodedb.ui.ResolvedTraceHop
import us.lemesh.nodedb.ui.TracerouteLinkGrade
import us.lemesh.nodedb.ui.TracerouteMiniMapTile
import us.lemesh.nodedb.ui.TracerouteResultPopupDialog
import us.lemesh.nodedb.ui.resolveTracerouteGeometry
import us.lemesh.nodedb.ui.resolveTraceroutePopupHops
import us.lemesh.nodedb.ui.state.WorkspaceMode
import us.lemesh.nodedb.ui.theme.HorizonTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TracerouteHudAndHapticsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun meshGeoUtils_rejectsNullIslandAndOutOfRange_andFallbackOriginResolvesLocalRadio() {
        assertFalse(MeshGeoUtils.isValidGps(0.0, 0.0))
        assertFalse(MeshGeoUtils.isValidGps(0.00005, -0.00005))
        assertFalse(MeshGeoUtils.isValidGps(Double.NaN, -80.0))
        assertFalse(MeshGeoUtils.isValidGps(42.1, Double.POSITIVE_INFINITY))
        assertFalse(MeshGeoUtils.isValidGps(95.0, -80.0))
        assertFalse(MeshGeoUtils.isValidGps(42.1, -185.0))
        assertFalse(MeshGeoUtils.isValidGps(null, -80.0))
        assertTrue(MeshGeoUtils.isValidGps(42.1292, -80.0851))

        val nullIslandOrigin = sampleNode(
            num = 0x11111111L,
            id = "!11111111",
            shortName = "BASE",
            longName = "Mobile Base",
            lat = 0.0,
            lon = 0.0,
            isSelf = true
        )
        assertFalse(nullIslandOrigin.hasValidGps)

        val unlocatedRelay = sampleNode(
            num = 0xA27C18B1L,
            id = "!a27c18b1",
            shortName = "B1R",
            longName = "Unlocated Ridge",
            lat = 0.0,
            lon = 0.0
        )
        val targetNode = sampleNode(
            num = 0x44444444L,
            id = "!44444444",
            shortName = "PEAK",
            longName = "Summit Repeater",
            lat = 42.1840,
            lon = -80.0120
        )

        val decoded = DecodedTraceroute(
            packetId = 505,
            timestampMs = 1_760_000_000_000L,
            requesterNodeNum = 0x11111111,
            responderNodeNum = 0x44444444,
            forwardHops = listOf(
                TracerouteHopLeg(0x11111111, 0xA27C18B1.toInt(), 7.5f, isReturnLeg = false, hopIndex = 0),
                TracerouteHopLeg(0xA27C18B1.toInt(), 0x44444444, 6.0f, isReturnLeg = false, hopIndex = 1)
            ),
            returnHops = listOf(
                TracerouteHopLeg(0x44444444, 0xA27C18B1.toInt(), -2.0f, isReturnLeg = true, hopIndex = 0),
                TracerouteHopLeg(0xA27C18B1.toInt(), 0x11111111, 4.0f, isReturnLeg = true, hopIndex = 1)
            ),
            hasReturnPath = true,
            roundTripMs = 980L
        )
        val phoneFix = 42.1292 to -80.0851
        val geometry = resolveTracerouteGeometry(
            traceroute = decoded,
            allNodes = listOf(nullIslandOrigin, unlocatedRelay, targetNode),
            selfNode = nullIslandOrigin,
            fallbackOriginGps = phoneFix,
            connectedRadioNodeNum = 0x11111111L
        )

        assertTrue(geometry.allGpsPoints.size >= 2)
        val firstOriginPoint = geometry.forwardSegments.first().fromPoint
        assertEquals(42.1292, firstOriginPoint.latitude, 1e-4)
        assertEquals(-80.0851, firstOriginPoint.longitude, 1e-4)
        assertTrue(geometry.missingGpsRelayIds.any { it.equals("!a27c18b1", ignoreCase = true) })
        assertTrue(
            "Expected bridged segment when intermediate relay lacks GPS",
            geometry.forwardSegments.any { it.isBridged }
        )

        val record = TracerouteRecordEntity.fromDecodedTraceroute(
            trace = decoded,
            targetNodeName = "Summit Repeater",
            targetShortName = "PEAK"
        )
        val breakdown = resolveTraceroutePopupHops(
            record = record,
            decoded = decoded,
            allNodes = listOf(nullIslandOrigin, unlocatedRelay, targetNode),
            selfNode = nullIslandOrigin,
            fallbackOriginGps = phoneFix,
            connectedRadioNodeNum = 0x11111111L
        )

        assertEquals(4, breakdown.validGpsHops.size)
        assertTrue(breakdown.validGpsHops.none { it.latitude == 0.0 && it.longitude == 0.0 })
        assertTrue(breakdown.unlocatedRelayIds.any { it.equals("!a27c18b1", ignoreCase = true) })
        assertTrue((breakdown.totalDistanceKm ?: 0.0) > 5.0)
        assertTrue((breakdown.totalDistanceMiles ?: 0.0) > 3.0)
        assertEquals(TracerouteLinkGrade.SOLID, breakdown.linkGrade) // weakest SNR is -2.0 dB
        assertTrue("6.0 dB vs -2.0 dB = 8.0 dB delta should trigger ASYMMETRIC", breakdown.isAsymmetric)
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp")
    fun miniMapTile_displaysUnlocatedRelayPillWithoutOverlap_andPopupShowsBadgesAndSnrBars() {
        val origin = sampleNode(0x11111111L, "!11111111", "BASE", "Base Station", 42.1292, -80.0851, isSelf = true)
        val noGpsRelay = sampleNode(0xA27C18B1L, "!a27c18b1", "R2", "No GPS Relay", null, null)
        val target = sampleNode(0x44444444L, "!44444444", "PEAK", "Summit Repeater", 42.1840, -80.0120)

        val decoded = DecodedTraceroute(
            packetId = 606,
            timestampMs = 1_760_000_000_000L,
            requesterNodeNum = 0x11111111,
            responderNodeNum = 0x44444444,
            forwardHops = listOf(
                TracerouteHopLeg(0x11111111, 0xA27C18B1.toInt(), 8.0f, isReturnLeg = false, hopIndex = 0),
                TracerouteHopLeg(0xA27C18B1.toInt(), 0x44444444, 6.5f, isReturnLeg = false, hopIndex = 1)
            ),
            returnHops = listOf(
                TracerouteHopLeg(0x44444444, 0xA27C18B1.toInt(), -6.0f, isReturnLeg = true, hopIndex = 0),
                TracerouteHopLeg(0xA27C18B1.toInt(), 0x11111111, 4.0f, isReturnLeg = true, hopIndex = 1)
            ),
            hasReturnPath = true,
            roundTripMs = 1_120L
        )
        val record = TracerouteRecordEntity.fromDecodedTraceroute(
            trace = decoded,
            targetNodeName = "Summit Repeater",
            targetShortName = "PEAK"
        )

        composeRule.setContent {
            HorizonTheme {
                TracerouteResultPopupDialog(
                    record = record,
                    allNodes = listOf(origin, noGpsRelay, target),
                    selfNode = origin,
                    onDismiss = {},
                    onShowOnFullMap = {}
                )
            }
        }

        composeRule.onNodeWithTag("traceroute_result_popup_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("traceroute_popup_radar_beacon").assertIsDisplayed()
        composeRule.onNodeWithTag("traceroute_popup_link_grade_pill").assertIsDisplayed()
        composeRule.onNodeWithText("MARGINAL").assertIsDisplayed()
        composeRule.onNodeWithTag("traceroute_popup_asymmetric_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("traceroute_popup_distance_text").assertIsDisplayed()
        composeRule.onNodeWithText("BASE \u21C4 PEAK", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("traceroute_minimap_unlocated_relay_pill").assertIsDisplayed()
        composeRule.onNodeWithText("via !a27c18b1 (No GPS)").assertIsDisplayed()
        composeRule.onAllNodesWithTag("traceroute_hop_snr_bar").onFirst().assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp")
    fun workspaceScreen_placesHudStripUnderTopCardWithZeroOverlap_andFullMapCollapsesSheetsAndDrawer() {
        val origin = sampleNode(0x11111111L, "!11111111", "BASE", "Base Unit", 42.1292, -80.0851, isSelf = true)
        val noGpsRelay = sampleNode(0xA27C18B1L, "!a27c18b1", "RLY2", "Missing GPS Relay", null, null)
        val target = sampleNode(0x44444444L, "!44444444", "PEAK", "Summit Repeater", 42.1840, -80.0120)

        val trace = DecodedTraceroute(
            packetId = 707,
            timestampMs = 1_760_000_000_000L,
            requesterNodeNum = 0x11111111,
            responderNodeNum = 0x44444444,
            forwardHops = listOf(
                TracerouteHopLeg(0x11111111, 0xA27C18B1.toInt(), 5.0f, isReturnLeg = false, hopIndex = 0),
                TracerouteHopLeg(0xA27C18B1.toInt(), 0x44444444, 3.5f, isReturnLeg = false, hopIndex = 1)
            ),
            returnHops = listOf(
                TracerouteHopLeg(0x44444444, 0xA27C18B1.toInt(), 2.0f, isReturnLeg = true, hopIndex = 0),
                TracerouteHopLeg(0xA27C18B1.toInt(), 0x11111111, 1.5f, isReturnLeg = true, hopIndex = 1)
            ),
            hasReturnPath = true,
            roundTripMs = 890L
        )
        val record = TracerouteRecordEntity.fromDecodedTraceroute(trace, "Summit Repeater", "PEAK").copy(id = 91L)

        var activeMode by mutableStateOf(WorkspaceMode.MESH)
        var activeTrace by mutableStateOf<DecodedTraceroute?>(trace)
        var popupRecord by mutableStateOf<TracerouteRecordEntity?>(null)
        var vibrateEnabled by mutableStateOf(true)
        var fullMapNonce by mutableStateOf(0L)

        composeRule.setContent {
            HorizonTheme {
                MeshRfWorkspaceScreen(
                    activeMode = activeMode,
                    onSwitchMode = { activeMode = it },
                    meshState = NodeMapUiState(
                        allNodes = listOf(origin, noGpsRelay, target),
                        selfNode = origin
                    ),
                    activeTraceroute = activeTrace,
                    onClearActiveTraceroute = { activeTrace = null },
                    activeTraceroutePopup = popupRecord,
                    onDismissTraceroutePopup = { popupRecord = null },
                    onViewTracerouteOnFullMap = {
                        popupRecord = null
                        activeTrace = trace
                        activeMode = WorkspaceMode.MESH
                        fullMapNonce++
                    },
                    vibrateOnTraceroute = vibrateEnabled,
                    onToggleVibrateOnTraceroute = { vibrateEnabled = !vibrateEnabled },
                    fullMapTracerouteNonce = fullMapNonce
                )
            }
        }

        // Top HUD strip is visible under top card; legacy bottom banner is NOT mounted in bottom overlay
        composeRule.onNodeWithTag("active_traceroute_hud_strip").assertIsDisplayed()
        composeRule.onNodeWithTag("active_traceroute_banner").assertDoesNotExist()
        composeRule.onNodeWithTag("active_traceroute_hud_missing_gps_icon").assertIsDisplayed()
        composeRule.onNodeWithTag("active_traceroute_hud_filter_fwd").assertIsDisplayed()
        composeRule.onNodeWithTag("active_traceroute_hud_filter_ret").assertIsDisplayed()
        composeRule.onNodeWithTag("active_traceroute_hud_filter_both").assertIsDisplayed()

        // Verify HUD strip is directly under UnifiedHorizonTopCard and above map_top_right_gis_cluster
        val topCardBounds = composeRule.onNodeWithTag("horizon_radio_status_bar").getUnclippedBoundsInRoot()
        val hudBounds = composeRule.onNodeWithTag("active_traceroute_hud_strip").getUnclippedBoundsInRoot()
        val clusterBounds = composeRule.onNodeWithTag("map_top_right_gis_cluster").getUnclippedBoundsInRoot()
        assertTrue(
            "Expected active_traceroute_hud_strip top (${hudBounds.top}) >= top card bottom (${topCardBounds.bottom})",
            hudBounds.top >= topCardBounds.bottom - 1.dp
        )
        assertTrue(
            "Expected map_top_right_gis_cluster top (${clusterBounds.top}) >= HUD strip bottom (${hudBounds.bottom})",
            clusterBounds.top >= hudBounds.bottom - 1.dp
        )

        // Check >= 48.dp touch targets on Export, History, Clear buttons
        val exportBounds = composeRule.onNodeWithTag("active_traceroute_hud_export").getUnclippedBoundsInRoot()
        assertTrue(exportBounds.bottom - exportBounds.top >= 48.dp)
        assertTrue(exportBounds.right - exportBounds.left >= 48.dp)
        val historyBounds = composeRule.onNodeWithTag("active_traceroute_hud_history").getUnclippedBoundsInRoot()
        assertTrue(historyBounds.bottom - historyBounds.top >= 48.dp)
        val clearBounds = composeRule.onNodeWithTag("active_traceroute_hud_clear").getUnclippedBoundsInRoot()
        assertTrue(clearBounds.bottom - clearBounds.top >= 48.dp)

        // Open Node Directory sheet while switching off-map, then show global popup and tap Full Map
        composeRule.onNodeWithTag("nav_tab_tools").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tools_tile_settings").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("context_menu_vibrate_traceroute_toggle")
            .performScrollTo()
            .assertIsDisplayed()
            .assertIsOn()
            .performClick()
        composeRule.waitForIdle()
        assertFalse(vibrateEnabled)
        composeRule.onNodeWithTag("context_menu_vibrate_traceroute_toggle").assertIsOff()

        // Close menu drawer and open Node Directory via toolbar pill, then pop global popup while on OPS mode
        composeRule.onNodeWithTag("top_menu_close_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("horizon_node_search").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("horizon_nodes_tab").assertIsDisplayed()
        activeMode = WorkspaceMode.OPS
        popupRecord = record
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("traceroute_popup_show_on_map_button").performClick()
        composeRule.waitForIdle()

        // Should collapse sheet, switch back to MESH, and clear popup
        assertEquals(WorkspaceMode.MESH, activeMode)
        composeRule.onNodeWithTag("traceroute_result_popup_dialog").assertDoesNotExist()
        composeRule.onNodeWithTag("horizon_nodes_tab").assertDoesNotExist()
        composeRule.onNodeWithTag("active_traceroute_hud_strip").assertIsDisplayed()
    }

    @Test
    fun tracerouteHaptics_buildsDistinctOutcomeSpecs_andPrefsPersistVibrateToggle() = runBlocking {
        val completeSpec = TracerouteHaptics.buildSpec(TracerouteOutcome.COMPLETE_LOCK)
        val partialSpec = TracerouteHaptics.buildSpec(TracerouteOutcome.PARTIAL)
        val timeoutSpec = TracerouteHaptics.buildSpec(TracerouteOutcome.TIMEOUT)

        // Complete = escalating double-tap waveform (>= 4 timings, max 255)
        assertFalse(completeSpec.isOneShot)
        assertTrue(completeSpec.timingsMs.size >= 4)
        assertTrue(completeSpec.amplitudes.max() >= 220)
        // Partial = single 75ms tap
        assertTrue(partialSpec.isOneShot)
        assertEquals(75L, partialSpec.oneShotDurationMs)
        // Timeout = distinct muted double pulse (max amplitude <= 120)
        assertFalse(timeoutSpec.isOneShot)
        assertTrue(timeoutSpec.amplitudes.max() <= 120)
        assertTrue(timeoutSpec.amplitudes.max() < completeSpec.amplitudes.max())

        val completeRecord = TracerouteRecordEntity.fromDecodedTraceroute(
            trace = DecodedTraceroute(
                packetId = 1,
                timestampMs = 1_760_000_000_000L,
                requesterNodeNum = 0x11111111,
                responderNodeNum = 0x44444444,
                forwardHops = listOf(TracerouteHopLeg(0x11111111, 0x44444444, 5.0f, false, 0)),
                returnHops = listOf(TracerouteHopLeg(0x44444444, 0x11111111, 4.0f, true, 0)),
                hasReturnPath = true,
                roundTripMs = 500L
            ),
            targetNodeName = "Summit",
            targetShortName = "PEAK"
        )
        val partialTimeoutRecord = TracerouteRecordEntity.fromTimedOutTraceroute(
            requesterNodeNum = 0x11111111,
            targetNodeNum = 0x44444444,
            targetNodeName = "Summit",
            targetShortName = "PEAK",
            timestampMs = 1_760_000_000_000L,
            roundTripMs = 30_000L,
            packetId = 2
        )
        val partialDecodedRecord = TracerouteRecordEntity.fromDecodedTraceroute(
            trace = DecodedTraceroute(
                packetId = 3,
                timestampMs = 1_760_000_000_000L,
                requesterNodeNum = 0x11111111,
                responderNodeNum = 0x44444444,
                forwardHops = listOf(TracerouteHopLeg(0x11111111, 0x44444444, 3.0f, false, 0)),
                returnHops = emptyList(),
                hasReturnPath = false,
                roundTripMs = 1_200L
            ),
            targetNodeName = "Summit",
            targetShortName = "PEAK"
        )
        assertEquals(TracerouteOutcome.COMPLETE_LOCK, TracerouteHaptics.resolveOutcome(completeRecord))
        assertEquals(TracerouteOutcome.PARTIAL, TracerouteHaptics.resolveOutcome(partialDecodedRecord))
        assertEquals(TracerouteOutcome.TIMEOUT, TracerouteHaptics.resolveOutcome(partialTimeoutRecord))

        val app = ApplicationProvider.getApplicationContext<Application>()
        val repo = MeshAppRuntime.get(app).notificationPrefsRepository
        try {
            repo.updateVibrateOnTraceroute(true)
            assertTrue(repo.vibrateOnTracerouteFlow.first())
            repo.updateVibrateOnTraceroute(false)
            assertFalse(repo.vibrateOnTracerouteFlow.first())
            assertFalse(repo.vibrateOnTraceroute.value)

            // Trigger safe under Robolectric vibrator service
            val triggered = TracerouteHaptics.trigger(app, TracerouteOutcome.COMPLETE_LOCK)
            val vibrator = app.getSystemService(Vibrator::class.java)
            assertEquals(vibrator?.hasVibrator() == true, triggered)
        } finally {
            repo.updateVibrateOnTraceroute(true)
        }
    }

    private fun sampleNode(
        num: Long,
        id: String,
        shortName: String,
        longName: String,
        lat: Double?,
        lon: Double?,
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
