package us.lemesh.nodedb

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import us.lemesh.nodedb.data.ConnectedRadioRfProfile
import us.lemesh.nodedb.data.DecodedTraceroute
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.TracerouteHopLeg
import us.lemesh.nodedb.data.TraceroutePathFilter
import us.lemesh.nodedb.data.TracerouteRecordEntity
import us.lemesh.nodedb.ui.ActiveTracerouteBanner
import us.lemesh.nodedb.ui.MapBaseStyle
import us.lemesh.nodedb.ui.TracerouteCardPngExporter
import us.lemesh.nodedb.ui.TracerouteExportPreviewSheetContent
import us.lemesh.nodedb.ui.TracerouteHistorySheetContent
import us.lemesh.nodedb.ui.TracerouteResultPopupDialog
import us.lemesh.nodedb.ui.theme.HorizonTheme
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.abs
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TracerouteCardPngExporterTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun renderReportCardBitmap_generates1080x1350Argb8888_withEmeraldCompleteAndAmberPartialStripes() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val (nodes, selfNode, completeRecord, partialRecord) = sampleFixtures()

        val completeBmp = TracerouteCardPngExporter.renderReportCardBitmap(
            context = context,
            record = completeRecord,
            allNodes = nodes,
            selfNode = selfNode,
            rfProfile = ConnectedRadioRfProfile.DEFAULT,
            mapStyle = MapBaseStyle.DARK_TACTICAL,
            hideCoordinates = false,
            enableLiveBasemapTiles = false
        )
        try {
            assertEquals(1080, completeBmp.width)
            assertEquals(1350, completeBmp.height)
            assertEquals(Bitmap.Config.ARGB_8888, completeBmp.config)
            // Left semantic stripe sits inside cardRect.left (24) .. 32
            assertEquals(
                TracerouteCardPngExporter.COLOR_EMERALD,
                completeBmp.getPixel(27, 600)
            )
            // Outer canvas background is #070B10
            assertEquals(
                TracerouteCardPngExporter.COLOR_OUTER_CANVAS,
                completeBmp.getPixel(4, 4)
            )
        } finally {
            completeBmp.recycle()
        }

        val partialBmp = TracerouteCardPngExporter.renderReportCardBitmap(
            context = context,
            record = partialRecord,
            allNodes = nodes,
            selfNode = selfNode,
            rfProfile = ConnectedRadioRfProfile.DEFAULT,
            mapStyle = MapBaseStyle.DARK_TACTICAL,
            hideCoordinates = false,
            enableLiveBasemapTiles = false
        )
        try {
            assertEquals(1080, partialBmp.width)
            assertEquals(1350, partialBmp.height)
            assertEquals(Bitmap.Config.ARGB_8888, partialBmp.config)
            assertEquals(
                TracerouteCardPngExporter.COLOR_AMBER,
                partialBmp.getPixel(27, 600)
            )
        } finally {
            partialBmp.recycle()
        }
    }

    @Test
    fun renderReportCardBitmap_usesLiveBasemapTilesWhenFetcherSucceeds_andFallsBackToGridOffline() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val (nodes, selfNode, completeRecord, _) = sampleFixtures()
        val originalFetcher = TracerouteCardPngExporter.tileBitmapFetcher
        val requestedUrls = CopyOnWriteArrayList<String>()

        try {
            // 1. Live tile fetcher succeeds with a bright teal synthetic basemap tile
            TracerouteCardPngExporter.tileBitmapFetcher = { url ->
                requestedUrls.add(url)
                createBitmap(256, 256, Bitmap.Config.ARGB_8888).apply {
                    eraseColor(0xFF287098.toInt())
                }
            }
            val liveBmp = TracerouteCardPngExporter.renderReportCardBitmap(
                context = context,
                record = completeRecord,
                allNodes = nodes,
                selfNode = selfNode,
                mapStyle = MapBaseStyle.TOPO,
                enableLiveBasemapTiles = true
            )
            try {
                assertTrue("Expected raster tile URLs to be requested", requestedUrls.isNotEmpty())
                // Sample an upper-left interior pixel of the map well (well starts around x=52, y=406)
                val mapPixel = liveBmp.getPixel(70, 430)
                // With synthetic #287098 + 20% #070B10 tactical glaze, blue channel stays distinctly > 90
                assertTrue(
                    "Expected live tile blue channel > 90, got ${AndroidColor.blue(mapPixel)}",
                    AndroidColor.blue(mapPixel) > 90
                )
            } finally {
                liveBmp.recycle()
            }

            // 2. Offline / null tile fetcher falls back cleanly to dark tactical coordinate grid
            TracerouteCardPngExporter.tileBitmapFetcher = { null }
            val fallbackBmp = TracerouteCardPngExporter.renderReportCardBitmap(
                context = context,
                record = completeRecord,
                allNodes = nodes,
                selfNode = selfNode,
                mapStyle = MapBaseStyle.DARK_TACTICAL,
                enableLiveBasemapTiles = true
            )
            try {
                assertEquals(1080, fallbackBmp.width)
                assertEquals(1350, fallbackBmp.height)
                val fallbackPixel = fallbackBmp.getPixel(70, 430)
                assertTrue(
                    "Expected dark tactical grid fallback pixel, got blue=${AndroidColor.blue(fallbackPixel)}",
                    AndroidColor.blue(fallbackPixel) < 60
                )
            } finally {
                fallbackBmp.recycle()
            }
        } finally {
            TracerouteCardPngExporter.tileBitmapFetcher = originalFetcher
        }
    }

    @Test
    fun privacyJitterAndFilename_respectBoundsAndFormat() {
        val rng = Random(1337)
        repeat(50) {
            val (dLat, dLon) = TracerouteCardPngExporter.generatePrivacyJitterPair(rng)
            assertTrue(abs(dLat) <= TracerouteCardPngExporter.PRIVACY_JITTER_MAX_DEG)
            assertTrue(abs(dLon) <= TracerouteCardPngExporter.PRIVACY_JITTER_MAX_DEG)
        }

        val stops = listOf(
            TracerouteCardPngExporter.ExportMapStop(0x11111111, "SELF", 42.1292, -80.0851, 1, isOrigin = true, isTarget = false),
            TracerouteCardPngExporter.ExportMapStop(0x44444444, "PEAK", 42.1840, -80.0120, 2, isOrigin = false, isTarget = true)
        )
        val exactViewport = TracerouteCardPngExporter.computeFittedViewport(
            stops = stops,
            widthPx = 984,
            heightPx = 460,
            centerJitterLat = 0.0,
            centerJitterLon = 0.0
        )
        val jitteredViewport = TracerouteCardPngExporter.computeFittedViewport(
            stops = stops,
            widthPx = 984,
            heightPx = 460,
            centerJitterLat = 0.012,
            centerJitterLon = -0.011
        )
        assertNotEquals(exactViewport.centerWorldX, jitteredViewport.centerWorldX, 0.5)
        assertNotEquals(exactViewport.centerWorldY, jitteredViewport.centerWorldY, 0.5)

        val filename = TracerouteCardPngExporter.suggestedFilename("PEAK!", 1_760_000_000_000L)
        assertTrue(filename.startsWith("LEMesh_Trace_PEAK_"))
        assertTrue(filename.endsWith(".png"))

        val pill = TracerouteCardPngExporter.formatRfProfilePill(ConnectedRadioRfProfile.DEFAULT)
        assertEquals("US 906.875 MHz • LONG_FAST", pill)
    }

    @Test
    fun saveToGalleryAndWriteShareCachePng_writeValidPngToMediaStoreAndSharedTracesCache() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val (nodes, selfNode, completeRecord, _) = sampleFixtures()
        val bitmap = TracerouteCardPngExporter.renderReportCardBitmapSync(
            context = context,
            record = completeRecord,
            allNodes = nodes,
            selfNode = selfNode
        )
        try {
            val shareResult = TracerouteCardPngExporter.writeShareCachePng(
                context = context,
                bitmap = bitmap,
                targetShortName = "PEAK",
                epochMs = 1_760_000_000_000L
            )
            assertTrue("writeShareCachePng failed: ${shareResult.exceptionOrNull()}", shareResult.isSuccess)
            val shareUri = shareResult.getOrThrow()
            assertEquals("${context.packageName}.fileprovider", shareUri.authority)

            val shareDir = File(context.cacheDir, "shared_traces")
            val cachedPng = shareDir.listFiles()?.firstOrNull { it.name.startsWith("LEMesh_Trace_PEAK_") && it.name.endsWith(".png") }
            assertNotNull("Expected PNG file inside cacheDir/shared_traces", cachedPng)
            val bytes = cachedPng!!.readBytes()
            assertTrue("Expected non-empty PNG output", bytes.size > 1024)
            // Standard PNG signature: 89 50 4E 47
            assertEquals(0x89.toByte(), bytes[0])
            assertEquals(0x50.toByte(), bytes[1])
            assertEquals(0x4E.toByte(), bytes[2])
            assertEquals(0x47.toByte(), bytes[3])

            val galleryResult = TracerouteCardPngExporter.saveToGallery(
                context = context,
                bitmap = bitmap,
                targetShortName = "PEAK",
                epochMs = 1_760_000_000_000L
            )
            assertTrue("saveToGallery failed: ${galleryResult.exceptionOrNull()}", galleryResult.isSuccess)
            assertNotNull(galleryResult.getOrNull())
        } finally {
            bitmap.recycle()
        }
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp")
    fun exportPreviewSheet_rendersPreviewToggleAnd48dpButtons() {
        val (nodes, selfNode, completeRecord, _) = sampleFixtures()
        var dismissed = false

        composeRule.setContent {
            HorizonTheme {
                TracerouteExportPreviewSheetContent(
                    record = completeRecord,
                    allNodes = nodes,
                    selfNode = selfNode,
                    rfProfile = ConnectedRadioRfProfile.DEFAULT,
                    mapStyle = MapBaseStyle.DARK_TACTICAL,
                    onDismiss = { dismissed = true },
                    enableLiveBasemapTiles = false
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            runCatching {
                composeRule.onNodeWithTag("traceroute_export_preview_image").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
        composeRule.waitForIdle()

        // Privacy toggle defaults OFF and toggles ON cleanly
        composeRule.onNodeWithTag("traceroute_export_hide_coords_toggle")
            .assertIsDisplayed()
            .assertIsOff()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("traceroute_export_hide_coords_toggle").assertIsOn()

        // Wait for re-render after privacy toggle
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            runCatching {
                composeRule.onNodeWithTag("traceroute_export_save_png_button").assertIsEnabled()
                true
            }.getOrDefault(false)
        }

        // Verify >= 48.dp minimum touch target height on Save PNG, Share PNG, and Close buttons
        val saveBounds = composeRule.onNodeWithTag("traceroute_export_save_png_button").getUnclippedBoundsInRoot()
        assertTrue(saveBounds.bottom - saveBounds.top >= 48.dp)
        val shareBounds = composeRule.onNodeWithTag("traceroute_export_share_png_button").getUnclippedBoundsInRoot()
        assertTrue(shareBounds.bottom - shareBounds.top >= 48.dp)
        val closeBounds = composeRule.onNodeWithTag("traceroute_export_close_button").getUnclippedBoundsInRoot()
        assertTrue(closeBounds.bottom - closeBounds.top >= 48.dp)
        assertTrue(closeBounds.right - closeBounds.left >= 48.dp)

        composeRule.onNodeWithTag("traceroute_export_close_button").performClick()
        composeRule.waitForIdle()
        assertTrue(dismissed)
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp")
    fun exportCardEntryPoints_wiredInPopupHistoryAndActiveBanner() {
        val (nodes, selfNode, completeRecord, _) = sampleFixtures()
        var popupExported: TracerouteRecordEntity? = null
        var historyExported: TracerouteRecordEntity? = null
        var bannerExportClicked = false
        var activeView by androidx.compose.runtime.mutableStateOf(0)

        composeRule.setContent {
            HorizonTheme {
                when (activeView) {
                    0 -> TracerouteResultPopupDialog(
                        record = completeRecord,
                        allNodes = nodes,
                        selfNode = selfNode,
                        onDismiss = {},
                        onShowOnFullMap = {},
                        onExportCard = { popupExported = it }
                    )
                    1 -> TracerouteHistorySheetContent(
                        records = listOf(completeRecord),
                        allNodes = nodes,
                        selfNode = selfNode,
                        onShowOnMap = {},
                        onDeleteRecord = {},
                        onClearAll = {},
                        onDismiss = {},
                        onExportCard = { historyExported = it }
                    )
                    else -> ActiveTracerouteBanner(
                        traceroute = completeRecord.toDecodedTraceroute()!!,
                        recentTraceroutes = emptyList(),
                        allNodes = nodes,
                        selfNode = selfNode,
                        pathFilter = TraceroutePathFilter.BOTH,
                        onSelectPathFilter = {},
                        onSelectTraceroute = {},
                        onExportCard = { bannerExportClicked = true },
                        onClear = {}
                    )
                }
            }
        }

        // 1. Popup Export button (>= 48.dp)
        val popupExportBounds = composeRule.onNodeWithTag("traceroute_popup_export_card_button").getUnclippedBoundsInRoot()
        assertTrue(popupExportBounds.bottom - popupExportBounds.top >= 48.dp)
        composeRule.onNodeWithTag("traceroute_popup_export_card_button").performClick()
        composeRule.waitForIdle()
        assertEquals(completeRecord.id, popupExported?.id)

        // 2. History Row Export icon button (>= 48.dp)
        activeView = 1
        composeRule.waitForIdle()
        val historyTag = "traceroute_history_export_${completeRecord.id}"
        val historyExportBounds = composeRule.onNodeWithTag(historyTag).getUnclippedBoundsInRoot()
        assertTrue(historyExportBounds.bottom - historyExportBounds.top >= 48.dp)
        assertTrue(historyExportBounds.right - historyExportBounds.left >= 48.dp)
        composeRule.onNodeWithTag(historyTag).performClick()
        composeRule.waitForIdle()
        assertEquals(completeRecord.id, historyExported?.id)

        // 3. Active Traceroute Banner Export Card button (>= 48.dp)
        activeView = 2
        composeRule.waitForIdle()
        val bannerExportBounds = composeRule.onNodeWithTag("banner_export_traceroute_card_button").getUnclippedBoundsInRoot()
        assertTrue(bannerExportBounds.bottom - bannerExportBounds.top >= 48.dp)
        composeRule.onNodeWithTag("banner_export_traceroute_card_button").performClick()
        composeRule.waitForIdle()
        assertTrue(bannerExportClicked)
        assertFalse(popupExported == null)
    }

    private data class Fixtures(
        val nodes: List<MeshNode>,
        val selfNode: MeshNode,
        val completeRecord: TracerouteRecordEntity,
        val partialRecord: TracerouteRecordEntity
    )

    private fun sampleFixtures(): Fixtures {
        val nodeSelf = sampleNode(0x11111111L, "!11111111", "SELF", "Local Field Unit", 42.1292, -80.0851, isSelf = true)
        val nodeRelay = sampleNode(0x22222222L, "!22222222", "RIDG", "North Ridge Relay", 42.1520, -80.0520)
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

        val partialRecord = TracerouteRecordEntity.fromTimedOutTraceroute(
            requesterNodeNum = 0x11111111,
            targetNodeNum = 0x44444444,
            targetNodeName = "Summit Repeater",
            targetShortName = "PEAK",
            timestampMs = 1_760_000_005_000L,
            roundTripMs = 30_000L,
            packetId = 902
        ).copy(id = 43L)

        return Fixtures(
            nodes = listOf(nodeSelf, nodeRelay, nodeTarget),
            selfNode = nodeSelf,
            completeRecord = completeRecord,
            partialRecord = partialRecord
        )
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
