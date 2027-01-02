package us.lemesh.nodedb

import android.app.Application
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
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
import us.lemesh.nodedb.data.NotificationPrefsRepository
import us.lemesh.nodedb.data.SurveyTrailState
import us.lemesh.nodedb.ui.MapBaseStyle
import us.lemesh.nodedb.ui.NodeMapViewModel
import us.lemesh.nodedb.ui.TopMenuSheet
import us.lemesh.nodedb.ui.state.MapViewportStateHolder
import us.lemesh.nodedb.ui.state.NodeInventoryStateHolder
import us.lemesh.nodedb.ui.theme.AccentPreset
import us.lemesh.nodedb.ui.theme.FlashIntensity
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.HorizonTheme
import us.lemesh.nodedb.ui.theme.LocalFlashIntensity
import us.lemesh.nodedb.ui.theme.ThemeMode
import us.lemesh.nodedb.ui.theme.darkAccentColor
import us.lemesh.nodedb.ui.theme.lightAccentColor
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DualThemeAndAccentOverhaulTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun notificationPrefsRepository_persistsAllDisplayThemePreferences(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefsFile = File(context.filesDir, "test_display_theme_${System.nanoTime()}.preferences_pb")
        prefsFile.delete()

        val scope1 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val ds1 = PreferenceDataStoreFactory.create(scope = scope1) { prefsFile }
        val repo1 = NotificationPrefsRepository(dataStore = ds1, scope = scope1)

        assertEquals(ThemeMode.SYSTEM, repo1.themeModeFlow.first())
        assertEquals(AccentPreset.CYAN, repo1.accentPresetFlow.first())
        assertFalse(repo1.oledBlackFlow.first())
        assertTrue(repo1.autoPairMapWithThemeFlow.first())
        assertEquals(FlashIntensity.FULL, repo1.flashIntensityFlow.first())

        repo1.updateThemeMode(ThemeMode.LIGHT)
        repo1.updateAccentPreset(AccentPreset.TACTICAL_ORANGE)
        repo1.updateOledBlack(true)
        repo1.updateAutoPairMapWithTheme(false)
        repo1.updateFlashIntensity(FlashIntensity.SUBTLE)
        scope1.coroutineContext[Job]?.cancelAndJoin()

        val scope2 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val ds2 = PreferenceDataStoreFactory.create(scope = scope2) { prefsFile }
        val repo2 = NotificationPrefsRepository(dataStore = ds2, scope = scope2)

        assertEquals(ThemeMode.LIGHT, repo2.themeModeFlow.first())
        assertEquals(AccentPreset.TACTICAL_ORANGE, repo2.accentPresetFlow.first())
        assertTrue(repo2.oledBlackFlow.first())
        assertFalse(repo2.autoPairMapWithThemeFlow.first())
        assertEquals(FlashIntensity.SUBTLE, repo2.flashIntensityFlow.first())

        scope2.coroutineContext[Job]?.cancelAndJoin()
        prefsFile.delete()
    }

    @Test
    fun horizonTheme_appliesLightDarkOledBlackAndAccentPresets() {
        var mode by mutableStateOf(ThemeMode.DARK)
        var accent by mutableStateOf(AccentPreset.CYAN)
        var oled by mutableStateOf(false)
        var flash by mutableStateOf(FlashIntensity.FULL)

        var capturedDark = true
        var capturedBackdrop = Color.Unspecified
        var capturedCard = Color.Unspecified
        var capturedAccent = Color.Unspecified
        var capturedOnAccent = Color.Unspecified
        var capturedFlash = FlashIntensity.FULL

        composeRule.setContent {
            HorizonTheme(
                themeMode = mode,
                accentPreset = accent,
                oledBlack = oled,
                flashIntensity = flash
            ) {
                capturedDark = HorizonColors.isDark
                capturedBackdrop = HorizonColors.backdrop
                capturedCard = HorizonColors.surfaceCard
                capturedAccent = HorizonColors.accent
                capturedOnAccent = HorizonColors.onAccent
                capturedFlash = LocalFlashIntensity.current
            }
        }
        composeRule.waitForIdle()

        assertTrue(capturedDark)
        assertEquals(Color(0xFF061018), capturedBackdrop)
        assertEquals(Color(0xFF10202C), capturedCard)
        assertEquals(AccentPreset.CYAN.darkAccentColor(), capturedAccent)
        assertEquals(Color(0xFF041016), capturedOnAccent)
        assertEquals(FlashIntensity.FULL, capturedFlash)

        oled = true
        accent = AccentPreset.EMERALD
        flash = FlashIntensity.OFF
        composeRule.waitForIdle()

        assertEquals(Color(0xFF000000), capturedBackdrop)
        assertEquals(AccentPreset.EMERALD.darkAccentColor(), capturedAccent)
        assertEquals(FlashIntensity.OFF, capturedFlash)

        mode = ThemeMode.LIGHT
        accent = AccentPreset.AMBER
        composeRule.waitForIdle()

        assertFalse(capturedDark)
        assertEquals(Color(0xFFF3F7FA), capturedBackdrop)
        assertEquals(Color(0xFFFFFFFF), capturedCard)
        assertEquals(AccentPreset.AMBER.lightAccentColor(), capturedAccent)
        assertEquals(Color(0xFFFFFFFF), capturedOnAccent)
    }

    @Test
    @Config(qualifiers = "w412dp-h860dp")
    fun topMenuSheet_displayThemeCard_invokesAllSelectorsAndToggles() {
        var selectedMode by mutableStateOf(ThemeMode.DARK)
        var selectedAccent by mutableStateOf(AccentPreset.CYAN)
        var oledEnabled by mutableStateOf(false)
        var autoPairEnabled by mutableStateOf(true)
        var selectedFlash by mutableStateOf(FlashIntensity.FULL)

        composeRule.setContent {
            HorizonTheme(
                themeMode = selectedMode,
                accentPreset = selectedAccent,
                oledBlack = oledEnabled,
                flashIntensity = selectedFlash
            ) {
                Box(modifier = Modifier.size(412.dp, 860.dp)) {
                    TopMenuSheet(
                        onDismiss = {},
                        isLosMode = false,
                        isMeasureMode = false,
                        isAddNodeMode = false,
                        onToggleLosMode = {},
                        onToggleMeasureMode = {},
                        onToggleAddNodeMode = {},
                        onFitLocalMesh = {},
                        surveyTrailState = SurveyTrailState(),
                        onToggleSurveyTrailRecording = {},
                        onClearDriveTestTrail = {},
                        onExportBreadcrumbsGpx = {},
                        rfOnlyHideMqtt = false,
                        favoritesOnly = false,
                        active24hOnly = false,
                        onToggleRfOnly = {},
                        onToggleFavoritesOnly = {},
                        onToggleActive24hOnly = {},
                        isOfflineOnlyMode = false,
                        isOfflineDownloading = false,
                        onOpenOfflineMaps = {},
                        tracerouteHistoryCount = 0,
                        packetFirehoseCount = 0,
                        onOpenTracerouteHistory = {},
                        onOpenPacketFirehose = {},
                        highContrastCabMode = false,
                        autoShowTraceroutePopup = true,
                        vibrateOnTraceroute = true,
                        onToggleHighContrastCabMode = {},
                        onToggleAutoShowTraceroutePopup = {},
                        onToggleVibrateOnTraceroute = {},
                        onOpenOutreachSettings = {},
                        themeMode = selectedMode,
                        onSelectThemeMode = { selectedMode = it },
                        accentPreset = selectedAccent,
                        onSelectAccentPreset = { selectedAccent = it },
                        oledBlack = oledEnabled,
                        onToggleOledBlack = { oledEnabled = !oledEnabled },
                        autoPairMapWithTheme = autoPairEnabled,
                        onToggleAutoPairMapWithTheme = { autoPairEnabled = !autoPairEnabled },
                        flashIntensity = selectedFlash,
                        onSelectFlashIntensity = { selectedFlash = it }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("display_theme_settings_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("theme_mode_light").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(ThemeMode.LIGHT, selectedMode)

        composeRule.onNodeWithTag("theme_mode_system").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(ThemeMode.SYSTEM, selectedMode)

        composeRule.onNodeWithTag("accent_preset_tactical_orange").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(AccentPreset.TACTICAL_ORANGE, selectedAccent)

        composeRule.onNodeWithTag("flash_intensity_subtle").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(FlashIntensity.SUBTLE, selectedFlash)

        composeRule.onNodeWithTag("oled_black_toggle").performScrollTo().assertIsOff().performClick()
        composeRule.waitForIdle()
        assertTrue(oledEnabled)

        composeRule.onNodeWithTag("auto_pair_map_toggle").performScrollTo().assertIsOn().performClick()
        composeRule.waitForIdle()
        assertFalse(autoPairEnabled)
    }

    @Test
    fun nodeMapViewModel_autoPairsMapStyleAcrossDarkAndLightThemes() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = NodeMapViewModel(
            application = app,
            viewportHolder = MapViewportStateHolder(),
            inventoryHolder = NodeInventoryStateHolder()
        )
        vm.setAutoPairMapWithTheme(true)
        vm.selectMapStyle(MapBaseStyle.DARK_TACTICAL)

        vm.onEffectiveDarkThemeChanged(isDark = true)
        assertEquals(MapBaseStyle.DARK_TACTICAL, vm.selectedMapStyle.value)

        vm.onEffectiveDarkThemeChanged(isDark = false)
        assertEquals(MapBaseStyle.DAYLIGHT_CRISP, vm.selectedMapStyle.value)

        vm.onEffectiveDarkThemeChanged(isDark = true)
        assertEquals(MapBaseStyle.DARK_TACTICAL, vm.selectedMapStyle.value)

        // Satellite style is neither dark-only nor daylight-only; it stays unchanged on theme switches.
        vm.selectMapStyle(MapBaseStyle.SATELLITE)
        vm.onEffectiveDarkThemeChanged(isDark = false)
        assertEquals(MapBaseStyle.SATELLITE, vm.selectedMapStyle.value)
    }
}
