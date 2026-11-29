package us.lemesh.nodedb

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import us.lemesh.nodedb.data.BridgeHopEvaluation
import us.lemesh.nodedb.data.BridgeKmlExporter
import us.lemesh.nodedb.data.BridgeLinkSegment
import us.lemesh.nodedb.data.BridgeParams
import us.lemesh.nodedb.data.BridgeProfileSample
import us.lemesh.nodedb.data.BridgeRankTier
import us.lemesh.nodedb.data.BridgeResult
import us.lemesh.nodedb.data.KmlAltitudeMode
import us.lemesh.nodedb.data.OutreachContactConfig
import us.lemesh.nodedb.data.RelayCandidate
import us.lemesh.nodedb.data.ViewshedPointStatus
import us.lemesh.nodedb.ui.BridgeCandidateCard
import us.lemesh.nodedb.ui.BridgeDrawerTab
import us.lemesh.nodedb.ui.BridgeExportSheetContent
import us.lemesh.nodedb.ui.BridgeFinderHeaderCard
import us.lemesh.nodedb.ui.BridgeLinkVerdict
import us.lemesh.nodedb.ui.BridgeReportImageRenderer
import us.lemesh.nodedb.ui.BridgeReportTheme
import us.lemesh.nodedb.ui.BridgeUiState
import us.lemesh.nodedb.ui.BridgeViewSwitcher
import us.lemesh.nodedb.ui.theme.HorizonTheme
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory
import org.xml.sax.InputSource

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BridgeFinderExportTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleProfileSamples(
        startKm: Double,
        endKm: Double,
        startTerrain: Double,
        peakTerrain: Double,
        endTerrain: Double,
        startRay: Double,
        endRay: Double,
        segment: BridgeLinkSegment
    ): List<BridgeProfileSample> {
        val count = 9
        return List(count) { idx ->
            val t = idx / (count - 1).toDouble()
            val dKm = startKm + (endKm - startKm) * t
            val terrain = if (t < 0.5) {
                startTerrain + (peakTerrain - startTerrain) * (t * 2.0)
            } else {
                peakTerrain + (endTerrain - peakTerrain) * ((t - 0.5) * 2.0)
            }
            val ray = startRay + (endRay - startRay) * t
            val f1Half = if (t == 0.0 || t == 1.0) 0.0 else 18.0 * kotlin.math.sin(Math.PI * t)
            BridgeProfileSample(
                latitude = 46.50 + t * 0.05,
                longitude = -87.40 + t * 0.05,
                distanceFromStartKm = dKm,
                terrainElevationMeters = terrain,
                earthBulgeMeters = 1.2 * kotlin.math.sin(Math.PI * t),
                effectiveTerrainMeters = terrain + 1.2 * kotlin.math.sin(Math.PI * t),
                rayElevationMeters = ray,
                fresnel60LowerMeters = ray - f1Half * 0.6,
                fresnel60UpperMeters = ray + f1Half * 0.6,
                clearanceMeters = ray - terrain,
                fresnelRatio = if (f1Half > 0.01) (ray - terrain) / f1Half else 1.0,
                status = if (ray - terrain >= f1Half * 0.6) ViewshedPointStatus.CLEAR else ViewshedPointStatus.OBSTRUCTED,
                segment = segment
            )
        }
    }

    private fun sampleSolvedBridgeState(candidateCount: Int = 3): BridgeUiState {
        val txLat = 46.54360
        val txLon = -87.39540
        val rxLat = 46.48920
        val rxLon = -87.18420
        val params = BridgeParams(
            txLat = txLat,
            txLon = txLon,
            txLabel = "Marquette Bluff",
            rxLat = rxLat,
            rxLon = rxLon,
            rxLabel = "Munising Ridge",
            txAntennaHeightMeters = 12.0,
            rxAntennaHeightMeters = 10.0,
            relayAntennaHeightMeters = 15.0,
            frequencyMhz = 906.875,
            txPowerDbm = 27.0,
            antennaGainDbi = 5.8,
            sensitivityDbm = -130.0,
            rxPowerDbm = 27.0,
            rxAntennaGainDbi = 5.8,
            rxSensitivityDbm = -130.0,
            relayPowerDbm = 27.0,
            relayAntennaGainDbi = 5.8,
            relaySensitivityDbm = -130.0
        )

        val directHop = BridgeHopEvaluation(
            distanceKm = 17.3,
            status = ViewshedPointStatus.OBSTRUCTED,
            predictedRssiDbm = -134.5,
            linkMarginDb = -4.5,
            worstClearanceMeters = -28.0,
            minFresnelRatio = -0.75,
            reverseRssiDbm = -135.2,
            reverseLinkMarginDb = -5.2,
            bottleneckLinkMarginDb = -5.2,
            profileSamples = sampleProfileSamples(
                0.0, 17.3, 210.0, 340.0, 220.0, 222.0, 230.0, BridgeLinkSegment.DIRECT
            )
        )

        val candidates = (1..candidateCount).map { rank ->
            val margin = 16.4 - (rank - 1) * 3.1
            val txHop = BridgeHopEvaluation(
                distanceKm = 8.4 + rank * 0.2,
                status = if (rank <= 2) ViewshedPointStatus.CLEAR else ViewshedPointStatus.GRAZING,
                predictedRssiDbm = -130.0 + margin + 1.5,
                linkMarginDb = margin + 1.5,
                worstClearanceMeters = 14.0 - rank * 2.0,
                minFresnelRatio = 0.92 - rank * 0.1,
                reverseRssiDbm = -130.0 + margin + 0.5,
                reverseLinkMarginDb = margin + 0.5,
                bottleneckLinkMarginDb = margin + 0.5,
                profileSamples = sampleProfileSamples(
                    0.0, 8.4 + rank * 0.2, 210.0, 235.0, 345.0, 222.0, 360.0, BridgeLinkSegment.TX_TO_RELAY
                )
            )
            val rxHop = BridgeHopEvaluation(
                distanceKm = 9.1 + rank * 0.2,
                status = if (rank <= 2) ViewshedPointStatus.CLEAR else ViewshedPointStatus.GRAZING,
                predictedRssiDbm = -130.0 + margin + 1.2,
                linkMarginDb = margin + 1.2,
                worstClearanceMeters = 12.0 - rank * 2.0,
                minFresnelRatio = 0.85 - rank * 0.1,
                reverseRssiDbm = -130.0 + margin,
                reverseLinkMarginDb = margin,
                bottleneckLinkMarginDb = margin,
                profileSamples = sampleProfileSamples(
                    0.0, 9.1 + rank * 0.2, 345.0, 240.0, 220.0, 360.0, 230.0, BridgeLinkSegment.RELAY_TO_RX
                )
            )
            RelayCandidate(
                rank = rank,
                latitude = 46.5200 + rank * 0.008,
                longitude = -87.2900 + rank * 0.01,
                groundElevationMeters = 345.0 - rank * 12.0,
                txHop = txHop,
                rxHop = rxHop,
                worstLinkMarginDb = margin,
                minFresnelRatio = rxHop.minFresnelRatio,
                tier = when {
                    rank <= 2 -> BridgeRankTier.MUTUAL_CLEAR_LOS
                    rank <= 4 -> BridgeRankTier.GRAZING_BRIDGE
                    else -> BridgeRankTier.OBSTRUCTED_FALLBACK
                },
                inViewshedOverlap = rank <= 3
            )
        }

        val result = BridgeResult(
            params = params,
            txGroundElevationMeters = 210.0,
            rxGroundElevationMeters = 220.0,
            directDistanceKm = 17.3,
            directBaseline = directHop,
            bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888),
            northLat = 46.60,
            southLat = 46.42,
            westLon = -87.48,
            eastLon = -87.10,
            txCoveredAreaKm2 = 34.5,
            rxCoveredAreaKm2 = 28.2,
            mutualOverlapAreaKm2 = 9.8,
            candidatesEvaluated = 180,
            topCandidates = candidates,
            tileCountUsed = 2,
            computeTimeMs = 142L
        )

        return BridgeUiState(
            txLat = txLat,
            txLon = txLon,
            txLabel = "Marquette Bluff",
            txGroundElevationMeters = 210.0,
            rxLat = rxLat,
            rxLon = rxLon,
            rxLabel = "Munising Ridge",
            rxGroundElevationMeters = 220.0,
            txAntennaHeightMeters = 12f,
            rxAntennaHeightMeters = 10f,
            relayAntennaHeightMeters = 15f,
            frequencyText = "906.875",
            txPowerDbm = 27f,
            txAntennaGainDbi = 5.8f,
            rxPowerDbm = 27f,
            rxAntennaGainDbi = 5.8f,
            relayPowerDbm = 27f,
            relayAntennaGainDbi = 5.8f,
            currentResult = result,
            liveDirectHop = directHop,
            activeDrawerTab = BridgeDrawerTab.RESULTS
        )
    }

    @Test
    fun bridgeFinderHeaderCard_disablesExportAndShowsHintWhenEndpointsUnset() {
        var exportClicked = false
        composeRule.setContent {
            HorizonTheme {
                BridgeFinderHeaderCard(
                    uiState = BridgeUiState(),
                    controlsExpanded = false,
                    onCalculateBridge = {},
                    onOpenExport = { exportClicked = true },
                    onToggleExpanded = {}
                )
            }
        }

        composeRule.onNodeWithTag("bridge_finder_header_card").assertIsDisplayed()
        composeRule.onNodeWithText("Place TX & RX first").assertIsDisplayed()
        composeRule.onNodeWithTag("compact_find_bridge_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("bridge_export_button").assertIsNotEnabled()
        assertFalse(exportClicked)
    }

    @Test
    fun bridgeFinderHeaderCard_enablesSolveAndExportWhenSolved() {
        var solveClicked = false
        var exportClicked = false
        val solved = sampleSolvedBridgeState()

        composeRule.setContent {
            HorizonTheme {
                BridgeFinderHeaderCard(
                    uiState = solved,
                    controlsExpanded = true,
                    onCalculateBridge = { solveClicked = true },
                    onOpenExport = { exportClicked = true },
                    onToggleExpanded = {}
                )
            }
        }

        composeRule.onNodeWithText("TX–RX Bridge Solver").assertIsDisplayed()
        composeRule.onNodeWithTag("compact_find_bridge_button").assertIsEnabled().performClick()
        composeRule.onNodeWithTag("bridge_export_button").assertIsEnabled().performClick()
        composeRule.onNodeWithTag("bridge_drawer_toggle").assertIsDisplayed()
        assertTrue(solveClicked)
        assertTrue(exportClicked)
    }

    @Test
    fun bridgeViewSwitcher_switchesLabelsResponsivelyAndTogglesTabs() {
        var activeTab by mutableStateOf(BridgeDrawerTab.OBSTRUCTIONS)
        var widthDp by mutableStateOf(360.dp)

        composeRule.setContent {
            HorizonTheme(highContrastCabMode = true) {
                Box(modifier = Modifier.width(widthDp)) {
                    BridgeViewSwitcher(
                        activeTab = activeTab,
                        directVerdict = BridgeLinkVerdict.BLOCK,
                        candidateCount = 3,
                        onSelectTab = { activeTab = it }
                    )
                }
            }
        }

        composeRule.onNodeWithText("Fresnel Profile").assertIsDisplayed()
        composeRule.onNodeWithText("Bridge Results").assertIsDisplayed()
        composeRule.onNodeWithText("BLOCK").assertIsDisplayed()
        composeRule.onNodeWithText("3").assertIsDisplayed()

        composeRule.onNodeWithTag("bridge_tab_results").performClick()
        assertEquals(BridgeDrawerTab.RESULTS, activeTab)

        // Shrink below 310.dp to verify compact fallback labels
        composeRule.runOnUiThread { widthDp = 280.dp }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Profile").assertIsDisplayed()
        composeRule.onNodeWithText("Results").assertIsDisplayed()
    }

    @Test
    fun bridgeCandidateCard_displays3ColumnMetricWellAndFiresFocusAndSaveActions() {
        val state = sampleSolvedBridgeState(candidateCount = 1)
        val cand = state.currentResult!!.topCandidates.first()
        var focusCount = 0
        var saveCount = 0
        var alignCount = 0

        composeRule.setContent {
            HorizonTheme {
                BridgeCandidateCard(
                    candidate = cand,
                    relayMastMeters = 15.0,
                    isSelected = true,
                    onClick = {},
                    onFocusMap = { focusCount++ },
                    onSaveAsNode = { saveCount++ },
                    onAlign = { alignCount++ }
                )
            }
        }

        composeRule.onNodeWithTag("relay_candidate_card_1").assertIsDisplayed()
        composeRule.onNodeWithText("TX → Relay").assertIsDisplayed()
        composeRule.onNodeWithText("Relay → RX").assertIsDisplayed()
        composeRule.onNodeWithText("Bottleneck").assertIsDisplayed()
        composeRule.onNodeWithText("Relay → TX", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("RX → Relay", substring = true).assertIsDisplayed()

        composeRule.onNodeWithTag("relay_candidate_focus_1").performClick()
        composeRule.onNodeWithTag("relay_candidate_save_node_1").performClick()
        composeRule.onNodeWithTag("relay_candidate_align_1").performClick()
        assertEquals(1, focusCount)
        assertEquals(1, saveCount)
        assertEquals(1, alignCount)
    }

    @Test
    fun bridgeKmlExporter_producesValidOgcKml22With3FoldersAndAltitudeModes() {
        val state = sampleSolvedBridgeState(candidateCount = 5)
        val contact = OutreachContactConfig(
            contactName = "Jordan Avery",
            contactPhone = "906-555-0148",
            contactEmail = "jordan@lemesh.us"
        )

        val kmlClamp = BridgeKmlExporter.buildBridgeStudyKml(
            uiState = state,
            studyTitle = "Marquette to Munising Study",
            altitudeMode = KmlAltitudeMode.CLAMP_TO_GROUND,
            contactConfig = contact
        )
        assertTrue(kmlClamp.contains("""<kml xmlns="http://www.opengis.net/kml/2.2">"""))
        assertTrue(kmlClamp.contains("<altitudeMode>clampToGround</altitudeMode>"))
        assertTrue(kmlClamp.contains("<name>Endpoints (TX &amp; RX)</name>"))
        assertTrue(kmlClamp.contains("<name>Direct Path (TX–RX)</name>"))
        assertTrue(kmlClamp.contains("<name>Ranked Bridge Relay Candidates (#1–#5)</name>"))
        assertTrue(kmlClamp.contains("Bridge #1 (+16.4 dB)"))
        assertTrue(kmlClamp.contains("Bridge #5 (+4.0 dB)"))
        assertTrue(kmlClamp.contains("<table"))
        assertTrue(kmlClamp.contains("<ExtendedData>"))

        // Verify valid XML parsing & exact 3 Folder count
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(InputSource(StringReader(kmlClamp)))
        val folders = doc.getElementsByTagName("Folder")
        assertEquals(3, folders.length)

        val kmlAbsolute = BridgeKmlExporter.buildBridgeStudyKml(
            uiState = state,
            studyTitle = "Marquette to Munising Study",
            altitudeMode = KmlAltitudeMode.ABSOLUTE,
            contactConfig = contact
        )
        assertTrue(kmlAbsolute.contains("<altitudeMode>absolute</altitudeMode>"))
        // TX Ground 210 + 12 = 222.0 m ASL+mast
        assertTrue(kmlAbsolute.contains("-87.395400,46.543600,222.0"))
    }

    @Test
    fun bridgeReportImageRenderer_rendersDaylightAndDarkTactical1200x1650Bitmaps() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val state = sampleSolvedBridgeState(candidateCount = 5)
        val contact = OutreachContactConfig(
            contactName = "Jordan Avery",
            contactPhone = "(906) 555-0148",
            contactEmail = "jordan@lemesh.us"
        )

        val daylightBmp = BridgeReportImageRenderer.renderToBitmap(
            context = context,
            uiState = state,
            studyTitle = "Marquette to Munising Bridge Study",
            theme = BridgeReportTheme.DAYLIGHT_REPORT,
            includeBanner = true,
            contactConfig = contact
        )
        try {
            assertEquals(1200, daylightBmp.width)
            assertEquals(1650, daylightBmp.height)
            // Verify daylight off-white canvas pixel at bottom-left margin
            val bgPixel = daylightBmp.getPixel(12, 1600)
            assertTrue(AndroidColor.red(bgPixel) > 220)
            assertTrue(AndroidColor.blue(bgPixel) > 220)
        } finally {
            daylightBmp.recycle()
        }

        val darkBmp = BridgeReportImageRenderer.renderToBitmap(
            context = context,
            uiState = state,
            studyTitle = "Marquette to Munising Bridge Study",
            theme = BridgeReportTheme.DARK_TACTICAL,
            includeBanner = false,
            contactConfig = contact
        )
        try {
            assertEquals(1200, darkBmp.width)
            assertEquals(1650, darkBmp.height)
            // Verify dark tactical canvas pixel at bottom-left margin
            val bgPixel = darkBmp.getPixel(12, 1600)
            assertTrue(AndroidColor.red(bgPixel) < 30)
            assertTrue(AndroidColor.blue(bgPixel) < 40)
        } finally {
            darkBmp.recycle()
        }
    }

    @Test
    fun bridgeExportSheetContent_supportsTitleEditAndFormatSwitching() {
        val state = sampleSolvedBridgeState(candidateCount = 3)
        composeRule.setContent {
            HorizonTheme {
                BridgeExportSheetContent(
                    bridgeState = state,
                    contactConfig = OutreachContactConfig(
                        contactName = "Jordan Avery",
                        contactPhone = "906-555-0148"
                    )
                )
            }
        }

        composeRule.onNodeWithTag("bridge_export_sheet").assertIsDisplayed()
        composeRule.onNodeWithText("Marquette Bluff to Munising Ridge Bridge Study").assertIsDisplayed()
        composeRule.onNodeWithTag("bridge_export_title_input")
            .performTextReplacement("Upper Peninsula Relay Corridor")
        composeRule.onNodeWithText("Upper Peninsula Relay Corridor").assertIsDisplayed()

        // PNG tab controls
        composeRule.onNodeWithTag("bridge_export_banner_switch").assertIsDisplayed()
        composeRule.onNodeWithTag("bridge_export_share_png_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("bridge_export_save_png_button").performScrollTo().assertIsDisplayed()

        // Switch to KML tab
        composeRule.onNodeWithTag("bridge_export_tab_kml").performScrollTo().performClick()
        composeRule.onNodeWithTag("bridge_export_kml_alt_clamp").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("bridge_export_kml_alt_absolute").performScrollTo().performClick()
        composeRule.onNodeWithTag("bridge_export_kml_folders_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("bridge_export_share_kml_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("bridge_export_save_kml_button").performScrollTo().assertIsDisplayed()
    }
}
