package us.lemesh.nodedb

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import us.lemesh.nodedb.data.AppUpdateChecker
import us.lemesh.nodedb.data.FriendlyErrors
import us.lemesh.nodedb.data.ProblemReport
import us.lemesh.nodedb.data.PublicExperienceStore
import us.lemesh.nodedb.data.SignalQuality
import us.lemesh.nodedb.ui.horizonToolsFor

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PublicExperienceTest {

    @Test
    fun freshInstallDefaultsStaySimpleAndPrivate() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences(PublicExperienceStore.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
        val store = PublicExperienceStore(context)
        val state = store.initialize()
        if (!state.existingInstall) {
            assertFalse(state.showAdvancedDetails)
            assertFalse(state.onboardingCompleted)
            assertFalse(state.locationSharingOptIn)
            assertFalse(state.networkUplinkOptIn)
            assertTrue(state.reducedPositionPrecision)
        } else {
            assertTrue(state.showAdvancedDetails)
            assertTrue(state.onboardingCompleted)
        }
        assertTrue(state.updateCheckEnabled)
        store.setShowAdvancedDetails(true)
        assertTrue(store.snapshot().showAdvancedDetails)
    }

    @Test
    fun signalQualityUsesPlainLabelsAndShapeCues() {
        assertEquals(SignalQuality.GOOD, SignalQuality.fromSnr(2.5))
        assertEquals(SignalQuality.FAIR, SignalQuality.fromSnr(-4.0))
        assertEquals(SignalQuality.WEAK, SignalQuality.fromSnr(-12.0))
        assertEquals("●", SignalQuality.GOOD.shapeCue)
        assertEquals("◆", SignalQuality.FAIR.shapeCue)
        assertEquals("▲", SignalQuality.WEAK.shapeCue)
    }

    @Test
    fun beginnerToolsHidePowerUserTiles() {
        val beginner = horizonToolsFor(false).map { it.id }
        assertTrue(beginner.contains("survey"))
        assertTrue(beginner.contains("los"))
        assertFalse(beginner.contains("firehose"))
        assertFalse(beginner.contains("admin"))
        assertTrue(horizonToolsFor(true).any { it.id == "firehose" })
    }

    @Test
    fun updateParserReadsNumberedApkVersionCode() {
        val info = AppUpdateChecker.parseRelease(
            """
            {
              "name": "LEMesh Horizon (Latest Build)",
              "body": "notes",
              "assets": [
                {"name": "LEMesh-Horizon-latest.apk", "browser_download_url": "https://example.com/latest.apk"},
                {"name": "LEMesh-Horizon-b42.apk", "browser_download_url": "https://example.com/b42.apk"}
              ]
            }
            """.trimIndent()
        )
        assertEquals(1042, info.latestVersionCode)
        assertEquals("https://example.com/latest.apk", info.apkUrl)
    }

    @Test
    fun problemReportRedactsLocationAndSecrets() {
        val redacted = ProblemReport.redact("lat 42.129123 password=secret home@example.com")
        assertFalse(redacted.contains("42.129123"))
        assertFalse(redacted.contains("secret"))
        assertFalse(redacted.contains("home@example.com"))
        assertTrue(FriendlyErrors.fromMessage("BLE GATT timeout").contains("radio", ignoreCase = true))
    }
}
