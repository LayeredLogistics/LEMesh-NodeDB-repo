package us.lemesh.nodedb

import android.content.Context
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import us.lemesh.nodedb.data.LoraBenchConfig
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.NotificationPrefsRepository
import us.lemesh.nodedb.data.OutreachContactConfig
import us.lemesh.nodedb.data.SolarHardwareConfig
import us.lemesh.nodedb.ui.MeshRfWorkspaceScreen
import us.lemesh.nodedb.ui.NodeInspectorContent
import us.lemesh.nodedb.ui.NodeMapUiState
import us.lemesh.nodedb.ui.OutreachCardTheme
import us.lemesh.nodedb.ui.OutreachSettingsContent
import us.lemesh.nodedb.ui.SiteSpecCardData
import us.lemesh.nodedb.ui.SiteSpecCardRenderer
import us.lemesh.nodedb.ui.SiteSpecExportContent
import us.lemesh.nodedb.ui.state.MapViewportState
import us.lemesh.nodedb.ui.state.WorkspaceMode
import us.lemesh.nodedb.ui.theme.HorizonTheme
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OutreachCardExportTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleNode(): MeshNode = MeshNode(
        num = 2024L,
        id = "!000007e8",
        longName = "Marquette Bluff Solar",
        shortName = "MBLF",
        hwModel = "RAK4631",
        role = "ROUTER",
        latitude = 46.54360,
        longitude = -87.39540,
        altitude = 245,
        groundElevationMeters = 245.0,
        antennaHeightFeet = 18.0,
        txPowerDbm = 27.0,
        antennaGainDbi = 5.8,
        hopsAway = 0,
        batteryChemistry = "LiFePO4",
        batteryNominalVoltage = 12.8f,
        batteryCapacityMah = 12000,
        avgCurrentDrawMa = 32f,
        solarPanelWatts = 20f
    )

    @Test
    fun notificationPrefsRepository_persistsAndUpdatesOutreachContactConfig(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefsFile = File(context.filesDir, "test_outreach_${System.nanoTime()}.preferences_pb")
        prefsFile.delete()

        val job1 = SupervisorJob()
        val scope1 = CoroutineScope(job1 + Dispatchers.IO)
        val ds1 = PreferenceDataStoreFactory.create(scope = scope1) { prefsFile }
        val repo1 = NotificationPrefsRepository(dataStore = ds1, scope = scope1)

        val initial = repo1.outreachContactConfigFlow.first()
        assertEquals(OutreachContactConfig.DEFAULT_ORGANIZATION_NAME, initial.organizationName)
        assertEquals("", initial.contactName)
        assertEquals("", initial.contactRole)
        assertEquals("", initial.contactPhone)
        assertEquals("", initial.contactEmail)
        assertEquals(OutreachContactConfig.DEFAULT_WEBSITE_URL, initial.websiteUrl)
        assertEquals(OutreachContactConfig.DEFAULT_TAGLINE, initial.tagline)
        assertFalse(initial.hasPersonalContactDetails)

        val updated = OutreachContactConfig(
            organizationName = "Superior Mesh Project",
            contactName = "Jordan Avery",
            contactRole = "Field Coordinator",
            contactPhone = "(906) 555-0148",
            contactEmail = "jordan@lemesh.us",
            websiteUrl = "https://lemesh.us",
            tagline = "Regional storm-ready mesh & local weather relay"
        )
        repo1.updateOutreachContactConfig(updated)
        job1.cancelAndJoin()

        val job2 = SupervisorJob()
        val scope2 = CoroutineScope(job2 + Dispatchers.IO)
        val ds2 = PreferenceDataStoreFactory.create(scope = scope2) { prefsFile }
        val repo2 = NotificationPrefsRepository(dataStore = ds2, scope = scope2)
        val reloaded = repo2.outreachContactConfigFlow.first()

        assertEquals(updated, reloaded)
        assertTrue(reloaded.hasPersonalContactDetails)
        job2.cancelAndJoin()
        prefsFile.delete()
    }

    @Test
    fun siteSpecCardRenderer_renders1200PxBitmapsForBothThemesAndQrCode() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val populatedContact = OutreachContactConfig(
            organizationName = "Lake Effect Mesh",
            contactName = "Casey Mercer",
            contactRole = "Regional Coordinator",
            contactPhone = "(231) 555-0192",
            contactEmail = "casey@lemesh.us",
            websiteUrl = "https://lemesh.us",
            tagline = "Community-powered off-grid communications & local weather network"
        )

        val daylightData = SiteSpecCardData.fromContext(
            selectedNode = sampleNode(),
            loraBenchConfig = LoraBenchConfig(),
            sandboxConfig = SolarHardwareConfig.DEFAULT_SANDBOX,
            contactConfig = populatedContact,
            includeFullRfDetails = false
        )
        val daylightBitmap = SiteSpecCardRenderer.renderToBitmap(
            context = context,
            data = daylightData,
            theme = OutreachCardTheme.DAYLIGHT_OUTREACH
        )
        assertEquals(SiteSpecCardRenderer.EXPORT_CARD_WIDTH_PX, daylightBitmap.width)
        assertTrue(daylightBitmap.height in 1400..1950)
        // Bottom margin / canvas background is #F4F8FB in Daylight Outreach
        assertEquals(
            AndroidColor.parseColor("#F4F8FB"),
            daylightBitmap.getPixel(4, daylightBitmap.height - 4)
        )

        val darkWithRfData = SiteSpecCardData.fromContext(
            selectedNode = sampleNode(),
            contactConfig = populatedContact,
            includeFullRfDetails = true
        )
        val darkBitmap = SiteSpecCardRenderer.renderToBitmap(
            context = context,
            data = darkWithRfData,
            theme = OutreachCardTheme.DARK_TACTICAL
        )
        assertEquals(SiteSpecCardRenderer.EXPORT_CARD_WIDTH_PX, darkBitmap.width)
        assertTrue(darkBitmap.height > daylightBitmap.height)
        assertEquals(
            AndroidColor.parseColor("#090E14"),
            darkBitmap.getPixel(4, darkBitmap.height - 4)
        )
    }

    @Test
    fun siteSpecCardRenderer_plainTextSummaryHasNoProhibitedCopyAndRespectsOptionalFields() {
        val blankSummary = SiteSpecCardRenderer.buildPlainTextSummary(
            SiteSpecCardData.fromContext(
                selectedNode = sampleNode(),
                contactConfig = OutreachContactConfig(),
                includeFullRfDetails = false
            )
        )
        assertFalse(blankSummary.contains("*"))
        assertFalse(blankSummary.lowercase().contains("decentralized"))
        assertFalse(blankSummary.lowercase().contains("broadcast tower"))
        assertTrue(blankSummary.contains("°F"))
        assertTrue(blankSummary.contains("Marquette Bluff Solar"))
        assertTrue(blankSummary.contains("https://lemesh.us") || blankSummary.contains("Lake Effect Mesh"))
        assertFalse(blankSummary.contains("Phone:"))
        assertFalse(blankSummary.contains("Email:"))
        assertFalse(blankSummary.contains("RF & Winter Autonomy Details:"))

        val fullSummary = SiteSpecCardRenderer.buildPlainTextSummary(
            SiteSpecCardData.fromContext(
                selectedNode = sampleNode(),
                contactConfig = OutreachContactConfig(
                    organizationName = "Lake Effect Mesh",
                    contactName = "Taylor Reed",
                    contactRole = "Site Liaison",
                    contactPhone = "(906) 555-0111",
                    contactEmail = "taylor@lemesh.us",
                    websiteUrl = "https://lemesh.us",
                    tagline = "Community-powered off-grid communications & local weather network"
                ),
                includeFullRfDetails = true
            )
        )
        assertFalse(fullSummary.contains("*"))
        assertFalse(fullSummary.lowercase().contains("decentralized"))
        assertTrue(fullSummary.contains("RF & Winter Autonomy Details:"))
        assertTrue(fullSummary.contains("27 dBm"))
        assertTrue(fullSummary.contains("5.8 dBi"))
        assertTrue(fullSummary.contains("Taylor Reed • Site Liaison"))
        assertTrue(fullSummary.contains("Phone: (906) 555-0111"))
        assertTrue(fullSummary.contains("Email: taylor@lemesh.us"))
    }

    @Test
    fun outreachSettingsContent_editsAllFieldsAndSavesNormalizedConfig() {
        var savedConfig: OutreachContactConfig? = null
        var dismissed = false

        composeRule.setContent {
            HorizonTheme {
                OutreachSettingsContent(
                    initialConfig = OutreachContactConfig(),
                    onSave = { savedConfig = it },
                    onDismiss = { dismissed = true }
                )
            }
        }

        composeRule.onNodeWithTag("outreach_settings_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("outreach_input_name").performScrollTo().performTextReplacement("Alex Morgan")
        composeRule.onNodeWithTag("outreach_input_role").performScrollTo().performTextReplacement("Network Lead")
        composeRule.onNodeWithTag("outreach_input_phone").performScrollTo().performTextReplacement("(616) 555-0177")
        composeRule.onNodeWithTag("outreach_input_email").performScrollTo().performTextReplacement("alex@lemesh.us")
        composeRule.onNodeWithTag("outreach_input_org").performScrollTo().performTextReplacement("Great Lakes Relay")
        composeRule.onNodeWithTag("outreach_input_website").performScrollTo().performTextReplacement("https://lemesh.us/map")
        composeRule.onNodeWithTag("outreach_input_tagline").performScrollTo().performTextReplacement("Storm-ready regional relay")

        composeRule.onNodeWithTag("outreach_save_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertNotNull(savedConfig)
        assertEquals("Alex Morgan", savedConfig?.contactName)
        assertEquals("Network Lead", savedConfig?.contactRole)
        assertEquals("(616) 555-0177", savedConfig?.contactPhone)
        assertEquals("alex@lemesh.us", savedConfig?.contactEmail)
        assertEquals("Great Lakes Relay", savedConfig?.organizationName)
        assertEquals("https://lemesh.us/map", savedConfig?.websiteUrl)
        assertEquals("Storm-ready regional relay", savedConfig?.tagline)
        assertTrue(dismissed)
    }

    @Test
    fun siteSpecExportContent_rendersBannerHelperBannerQrThemeToggleRfToggleAndCopiesSummary() {
        var lastCopied: String? = null
        var lastToast: String? = null
        var contactConfig = OutreachContactConfig(websiteUrl = "https://example.org")

        composeRule.setContent {
            HorizonTheme {
                val clipboard = LocalClipboardManager.current
                Box(modifier = Modifier.size(width = 430.dp, height = 920.dp)) {
                    SiteSpecExportContent(
                        contactConfig = contactConfig,
                        selectedNode = sampleNode(),
                        onShowMessage = {
                            lastToast = it
                            lastCopied = clipboard.getText()?.text
                        }
                    )
                }
            }
        }

        composeRule.onNodeWithTag("site_spec_export_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("site_spec_blank_contact_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("site_spec_banner_image").assertIsDisplayed()
        composeRule.onNodeWithTag("tech_spec_preview_card").assertIsDisplayed()
        composeRule.onNodeWithTag("site_spec_full_rf_toggle").assertIsOff()

        // QR code appears when a website is configured
        composeRule.onNodeWithTag("site_spec_qr_code").performScrollTo().assertIsDisplayed()

        // Switch theme to Dark Tactical and enable Full RF details
        composeRule.onNodeWithTag("site_spec_theme_dark").performClick()
        composeRule.onNodeWithTag("site_spec_full_rf_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("site_spec_full_rf_toggle").assertIsOn()
        composeRule.onNodeWithTag("site_spec_full_rf_strip").performScrollTo().assertIsDisplayed()

        // Copy text summary
        composeRule.onNodeWithTag("tech_copy_spec_button").performClick()
        composeRule.waitForIdle()
        assertEquals("Site outreach summary copied", lastToast)
        assertNotNull(lastCopied)
        assertTrue(lastCopied!!.contains("Marquette Bluff Solar"))
        assertTrue(lastCopied!!.contains("RF & Winter Autonomy Details:"))
        assertFalse(lastCopied!!.contains("*"))
        assertFalse(lastCopied!!.lowercase().contains("decentralized"))
    }

    @Test
    fun workspaceMenu_exposesOutreachExportAndSettings() {
        val node = sampleNode()

        composeRule.setContent {
            HorizonTheme {
                Box(modifier = Modifier.size(width = 430.dp, height = 900.dp)) {
                    MeshRfWorkspaceScreen(
                        activeMode = WorkspaceMode.MESH,
                        viewportState = MapViewportState(),
                        meshState = NodeMapUiState(
                            allNodes = listOf(node),
                            selectedNode = node
                        )
                    )
                }
            }
        }

        // Open top menu and verify both Outreach items are present and open respective sheets
        composeRule.onNodeWithTag("nav_tab_tools").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tools_tile_settings").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("context_menu_export_outreach_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("context_menu_outreach_settings").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("outreach_settings_sheet").assertIsDisplayed()
        composeRule.onAllNodesWithText("Outreach & Contact Info").onFirst().assertIsDisplayed()
    }

    @Test
    fun nodeInspector_displaysShareCardButtonAndTriggersCallback() {
        val node = sampleNode()
        var shareTriggeredFor: MeshNode? = null

        composeRule.setContent {
            HorizonTheme {
                Column(
                    modifier = Modifier
                        .size(width = 430.dp, height = 900.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    NodeInspectorContent(
                        node = node,
                        selfNode = null,
                        onShareOutreachCard = { shareTriggeredFor = it }
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inspector_share_card_button").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(node.id, shareTriggeredFor?.id)
    }
}
