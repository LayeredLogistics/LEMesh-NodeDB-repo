package us.lemesh.nodedb

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import us.lemesh.nodedb.data.LiveFresnelLinkTier
import us.lemesh.nodedb.data.LiveFresnelRibbonData
import us.lemesh.nodedb.data.LiveTravelTracker
import us.lemesh.nodedb.data.MeshGeoUtils
import us.lemesh.nodedb.data.RelayBridgeEngine
import us.lemesh.nodedb.data.TerrariumDemRepository
import us.lemesh.nodedb.data.TerrariumTileGrid
import us.lemesh.nodedb.ui.BridgeViewModel
import us.lemesh.nodedb.ui.LiveFresnelMiniRibbon
import us.lemesh.nodedb.ui.SiteRadioAndMastCard
import us.lemesh.nodedb.ui.formatRibbonClearanceReadout
import us.lemesh.nodedb.ui.formatRibbonMarginBadge
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.LEMeshTheme
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.tan

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LiveFresnelMiniRibbonTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun buildFlatGridAround(
        txLat: Double,
        txLon: Double,
        rxLat: Double,
        rxLon: Double,
        elevationMeters: Float = 200f,
        zoom: Int = 11
    ): TerrariumTileGrid {
        val pad = 0.03
        val north = (maxOf(txLat, rxLat) + pad).coerceAtMost(85.0)
        val south = (minOf(txLat, rxLat) - pad).coerceAtLeast(-85.0)
        val west = minOf(txLon, rxLon) - pad
        val east = maxOf(txLon, rxLon) + pad
        val n = (1 shl zoom).toDouble()
        fun tileX(lon: Double) = floor(((lon + 180.0) / 360.0) * n).toInt().coerceIn(0, (1 shl zoom) - 1)
        fun tileY(lat: Double): Int {
            val rad = Math.toRadians(lat.coerceIn(-85.0511, 85.0511))
            val y = (1.0 - ln(tan(rad) + 1.0 / cos(rad)) / Math.PI) / 2.0 * n
            return floor(y).toInt().coerceIn(0, (1 shl zoom) - 1)
        }
        val minTx = tileX(west)
        val maxTx = tileX(east)
        val minTy = tileY(north)
        val maxTy = tileY(south)
        val tiles = LinkedHashMap<Long, FloatArray>()
        for (tx in minTx..maxTx) {
            for (ty in minTy..maxTy) {
                tiles[TerrariumTileGrid.tileKey(tx, ty)] = FloatArray(256 * 256) { elevationMeters }
            }
        }
        return TerrariumTileGrid.fromFloatTiles(zoom = zoom, tiles = tiles)
    }

    private fun awaitCondition(timeoutMs: Long = 2_500L, predicate: () -> Boolean) = runBlocking {
        val start = System.currentTimeMillis()
        while (!predicate() && System.currentTimeMillis() - start < timeoutMs) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            delay(15)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun computeLiveFresnelRibbon_clearGrazingBlockedPhysicsAndFormatting() {
        val txLat = 42.1000
        val txLon = -80.1000
        val rxPoint = LiveTravelTracker.destinationPoint(txLat, txLon, 90.0, 6_000.0)
        val midPoint = LiveTravelTracker.destinationPoint(txLat, txLon, 90.0, 3_000.0)

        // 1. CLEAR: flat 200 m ground with 30 m masts -> wide 60%+ F1 clearance
        val clearData = RelayBridgeEngine.computeLiveFresnelRibbon(
            txLat = txLat,
            txLon = txLon,
            txAntennaHeightMeters = 30.0,
            rxLat = rxPoint.first,
            rxLon = rxPoint.second,
            rxAntennaHeightMeters = 30.0,
            freqMhz = 906.875,
            eirpDbm = 30.0,
            sensitivityDbm = -130.0,
            activeFollowLabel = "TX LIVE",
            nowMs = 1_000L
        ) { _, _ -> 200.0 }

        assertEquals(RelayBridgeEngine.LIVE_RIBBON_SAMPLE_COUNT, clearData.samples.size)
        assertEquals(48, clearData.samples.size)
        assertTrue(clearData.samples[24].earthBulgeM > 0.0)
        assertEquals(LiveFresnelLinkTier.CLEAR, clearData.tier)
        assertEquals(0.0, clearData.diffractionLossDb, 1e-6)
        assertTrue(clearData.minFresnel60ClearancePct >= 60.0)
        val clearBadge = formatRibbonMarginBadge(clearData)
        assertTrue(clearBadge.isPass)
        assertTrue(clearBadge.text.endsWith("PASS"))
        assertTrue(formatRibbonClearanceReadout(clearData).endsWith("F1 CLR"))

        // 2. GRAZING: midpoint bump reduces F1 clearance below 60% while LOS remains positive
        val grazingData = RelayBridgeEngine.computeLiveFresnelRibbon(
            txLat = txLat,
            txLon = txLon,
            txAntennaHeightMeters = 20.0,
            rxLat = rxPoint.first,
            rxLon = rxPoint.second,
            rxAntennaHeightMeters = 20.0,
            freqMhz = 906.875,
            eirpDbm = 30.0,
            sensitivityDbm = -130.0,
            nowMs = 2_000L
        ) { lat, lon ->
            val dMid = MeshGeoUtils.haversineKm(lat, lon, midPoint.first, midPoint.second)
            if (dMid < 0.35) 215.0 else 200.0
        }
        assertEquals(LiveFresnelLinkTier.GRAZING, grazingData.tier)
        assertTrue(grazingData.worstClearanceM > 0.0)
        assertTrue(grazingData.diffractionLossDb > 0.0)
        val grazingBadge = formatRibbonMarginBadge(grazingData)
        assertTrue(grazingBadge.isMarginal)
        assertTrue(grazingBadge.text.endsWith("MARG"))

        // 3. BLOCKED: 160 m ridge at midpoint kills LOS and pushes margin negative
        val blockedData = RelayBridgeEngine.computeLiveFresnelRibbon(
            txLat = txLat,
            txLon = txLon,
            txAntennaHeightMeters = 10.0,
            rxLat = rxPoint.first,
            rxLon = rxPoint.second,
            rxAntennaHeightMeters = 10.0,
            freqMhz = 906.875,
            eirpDbm = 22.0,
            sensitivityDbm = -105.0,
            nowMs = 3_000L
        ) { lat, lon ->
            val dMid = MeshGeoUtils.haversineKm(lat, lon, midPoint.first, midPoint.second)
            if (dMid < 0.45) 360.0 else 200.0
        }
        assertEquals(LiveFresnelLinkTier.BLOCKED, blockedData.tier)
        assertTrue(blockedData.worstClearanceM < 0.0)
        assertTrue(blockedData.diffractionLossDb > 15.0)
        assertTrue(blockedData.linkMarginDb < 0.0)
        val blockedBadge = formatRibbonMarginBadge(blockedData)
        assertTrue(blockedBadge.isBlocked)
        assertTrue(blockedBadge.text.endsWith("BLOCK"))
        val blockedReadout = formatRibbonClearanceReadout(blockedData)
        assertTrue(blockedReadout.contains("ft @"))
        assertTrue(blockedReadout.endsWith("km"))
    }

    @Test
    fun bridgeViewModel_ribbonActivationPreviewThrottleAndDisableLifecycle() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = BridgeViewModel(app)
        val txLat = 42.1200
        val txLon = -80.1000
        val rxPoint = LiveTravelTracker.destinationPoint(txLat, txLon, 90.0, 5_000.0)
        val syntheticGrid = buildFlatGridAround(txLat, txLon, rxPoint.first, rxPoint.second, 210f)
        vm.ribbonGridProvider = { _, _, _, _, _ -> syntheticGrid }
        vm.corridorTileGridProvider = { _, _, _, _, _ -> Result.success(syntheticGrid) }

        vm.setTxCustomCoordinate(txLat, txLon)
        vm.setRxCustomCoordinate(rxPoint.first, rxPoint.second)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertNull(vm.liveFresnelRibbonState.value)

        // Enabling Follow Me while neither BLE live nor Preview is active keeps ribbon null
        vm.toggleTxFollowMe()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertNull(vm.liveFresnelRibbonState.value)

        // Toggling Preview Ribbon on computes a PREVIEW ribbon immediately
        vm.toggleRibbonPreview()
        awaitCondition { vm.liveFresnelRibbonState.value != null }
        val previewRibbon = vm.liveFresnelRibbonState.value
        assertNotNull(previewRibbon)
        assertEquals("PREVIEW", previewRibbon!!.activeFollowLabel)
        assertTrue(previewRibbon.isPreviewMode)

        // Activating BLE live tracking promotes label to TX LIVE
        vm.setBleLiveTrackingActive(true)
        awaitCondition { vm.liveFresnelRibbonState.value?.activeFollowLabel == "TX LIVE" }
        val liveRibbon = vm.liveFresnelRibbonState.value!!
        assertEquals("TX LIVE", liveRibbon.activeFollowLabel)
        assertEquals(48, liveRibbon.samples.size)

        // Small movement < 35m within < 4s throttles ribbon refresh
        vm.refreshLiveFresnelRibbonIfNeeded(forceImmediate = true, nowMs = 10_000L)
        awaitCondition { vm.liveFresnelRibbonState.value?.updatedAtMs == 10_000L }

        val tinyShift = LiveTravelTracker.destinationPoint(txLat, txLon, 90.0, 12.0)
        // Note: onLiveConnectedPositionUpdated also has 50m/5s gate for Follow Me pin move, so move > 50m after 5.5s
        // First test direct refreshLiveFresnelRibbonIfNeeded throttling below 35m and 4s:
        vm.refreshLiveFresnelRibbonIfNeeded(forceImmediate = false, nowMs = 11_500L)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertEquals(10_000L, vm.liveFresnelRibbonState.value?.updatedAtMs)

        // After >= 4000ms elapses, ribbon recomputes even if stationary
        vm.refreshLiveFresnelRibbonIfNeeded(forceImmediate = false, nowMs = 14_500L)
        awaitCondition { vm.liveFresnelRibbonState.value?.updatedAtMs == 14_500L }
        assertEquals(14_500L, vm.liveFresnelRibbonState.value?.updatedAtMs)

        // Moving Follow-Me pin >= 50m updates TX and triggers ribbon recompute
        val movedPos = LiveTravelTracker.destinationPoint(tinyShift.first, tinyShift.second, 0.0, 120.0)
        val applied = vm.onLiveConnectedPositionUpdated(
            lat = movedPos.first,
            lon = movedPos.second,
            altitudeMeters = 215.0,
            nowMs = 20_500L
        )
        assertTrue(applied)
        awaitCondition { vm.liveFresnelRibbonState.value?.updatedAtMs == 20_500L }
        assertEquals(20_500L, vm.liveFresnelRibbonState.value?.updatedAtMs)

        // Turning off Follow Me clears liveFresnelRibbonState and preview flag
        vm.toggleTxFollowMe()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertNull(vm.liveFresnelRibbonState.value)
        assertEquals(false, vm.uiState.value.isRibbonPreviewEnabled)
    }

    @Test
    fun liveFresnelMiniRibbon_expandsAndInvokesFullProfileCallback() {
        val sampleRibbon = RelayBridgeEngine.computeLiveFresnelRibbon(
            txLat = 42.10,
            txLon = -80.10,
            txAntennaHeightMeters = 12.0,
            rxLat = 42.14,
            rxLon = -80.05,
            rxAntennaHeightMeters = 15.0,
            freqMhz = 906.875,
            activeFollowLabel = "TX LIVE",
            nowMs = 5_000L
        ) { _, _ -> 210.0 }

        var openFullProfileCalls = 0
        composeRule.setContent {
            LEMeshTheme {
                LiveFresnelMiniRibbon(
                    ribbonData = sampleRibbon,
                    onOpenFullProfile = { openFullProfileCalls++ }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("live_fresnel_mini_ribbon").assertIsDisplayed()
        composeRule.onNodeWithTag("live_fresnel_margin_badge", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("live_fresnel_clearance_text", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("live_fresnel_distance_tag", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("live_fresnel_expanded_details").assertDoesNotExist()

        // Tap ribbon -> expands to reveal TX/RX ASL, peak, and Full Profile button
        composeRule.onNodeWithTag("live_fresnel_mini_ribbon").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("live_fresnel_expanded_details", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("live_fresnel_full_profile_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(1, openFullProfileCalls)
    }

    @Test
    fun previewRibbonPill_visibleOnlyWhenFollowMeEnabledAndUnlocked() {
        var previewToggles = 0
        composeRule.setContent {
            LEMeshTheme {
                SiteRadioAndMastCard(
                    role = "TX",
                    label = "MY (GPS Link)",
                    lat = 42.1292,
                    lon = -80.0851,
                    groundElevationMeters = 225.0,
                    isElevLoading = false,
                    accentColor = HorizonColors.Amber,
                    mastHeightMeters = 10f,
                    powerDbm = 22f,
                    antennaGainDbi = 3f,
                    sensitivityDbm = -130f,
                    plottedNodes = emptyList(),
                    tagPrefix = "bridge_tx",
                    pickNodeTestTag = "bridge_tx_pick_node",
                    onSelectNode = {},
                    onMastHeightChange = {},
                    onPowerChange = {},
                    onAntennaGainChange = {},
                    onSensitivityChange = {},
                    isConfigLocked = false,
                    isFollowMeEnabled = true,
                    onToggleFollowMe = {},
                    isRibbonPreviewEnabled = false,
                    onToggleRibbonPreview = { previewToggles++ }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bridge_tx_preview_ribbon_pill").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(1, previewToggles)
    }
}
