package us.lemesh.nodedb

import android.graphics.Insets
import android.view.View
import android.view.WindowInsets
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import us.lemesh.nodedb.data.LiveSyncTransport
import us.lemesh.nodedb.data.LiveSyncUiState
import us.lemesh.nodedb.ui.HideImeOnBackHandler
import us.lemesh.nodedb.ui.ImeAwareBackHandler
import us.lemesh.nodedb.ui.ImeBackPolicy
import us.lemesh.nodedb.ui.LiveSyncBottomSheet
import us.lemesh.nodedb.ui.SyncSheetTab
import us.lemesh.nodedb.ui.theme.LEMeshTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class KeyboardImeBackTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun imeBackPolicyHidesKeyboardBeforeNavigation() {
        assertTrue(ImeBackPolicy.shouldHideImeOnly(imeVisible = true))
        assertFalse(ImeBackPolicy.shouldDispatchBack(imeVisible = true))
        assertFalse(ImeBackPolicy.shouldHideImeOnly(imeVisible = false))
        assertTrue(ImeBackPolicy.shouldDispatchBack(imeVisible = false))
    }

    @Test
    fun systemBackHidesImeWithoutRunningUnderlyingBackAction() {
        var closed = false
        var rootView: View? = null
        composeRule.setContent {
            rootView = LocalView.current
            BackHandler { closed = true }
            HideImeOnBackHandler()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("ime_back_root")
            )
        }

        composeRule.onNodeWithTag("ime_back_root").assertIsDisplayed()
        dispatchImeInsets(rootView!!, visible = true)
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        assertFalse("Back must hide the keyboard before navigating", closed)

        dispatchImeInsets(rootView!!, visible = false)
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        assertTrue(closed)
    }

    @Test
    fun keyboardHideBackDoesNotFreezeAndLeavesTheScreenUp() {
        var closed = false
        var rootView: View? = null
        composeRule.setContent {
            rootView = LocalView.current
            BackHandler { closed = true }
            HideImeOnBackHandler()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("ime_hide_root")
            )
        }

        dispatchImeInsets(rootView!!, visible = true)
        composeRule.waitForIdle()
        repeat(3) {
            composeRule.runOnIdle {
                composeRule.activity.onBackPressedDispatcher.onBackPressed()
            }
            composeRule.waitForIdle()
        }
        assertFalse(closed)
        composeRule.onNodeWithTag("ime_hide_root").assertIsDisplayed()

        dispatchImeInsets(rootView!!, visible = false)
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        assertTrue(closed)
    }

    @Test
    fun imeAwareBackHandlerKeepsOverlayOpenWhileKeyboardVisible() {
        var dismissed = false
        var rootView: View? = null
        composeRule.setContent {
            rootView = LocalView.current
            ImeAwareBackHandler { dismissed = true }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("ime_overlay_root")
            )
        }

        dispatchImeInsets(rootView!!, visible = true)
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        assertFalse(dismissed)

        dispatchImeInsets(rootView!!, visible = false)
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        assertTrue(dismissed)
    }

    @Test
    fun mqttSetupSheetStaysOpenWhenBackPressedWithImeVisible() {
        var dismissed = false
        var rootView: View? = null
        composeRule.setContent {
            rootView = LocalView.current
            LEMeshTheme {
                LiveSyncBottomSheet(
                    uiState = LiveSyncUiState(
                        config = LiveSyncUiState().config.copy(transport = LiveSyncTransport.MQTT)
                    ),
                    onUpdateConfig = {},
                    onConnect = {},
                    onDisconnect = {},
                    onDismissError = {},
                    onDismiss = { dismissed = true },
                    initialTab = SyncSheetTab.MQTT
                )
            }
        }

        composeRule.onNodeWithTag("live_sync_mqtt_host_input").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        dispatchImeInsets(rootView!!, visible = true)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("live_sync_close_button").assertExists()

        pressBackOnForegroundWindow()
        composeRule.waitForIdle()

        assertFalse("MQTT setup sheet must stay open while the keyboard is visible", dismissed)
        composeRule.onNodeWithTag("live_sync_close_button").assertExists()
        composeRule.onNodeWithTag("live_sync_mqtt_host_input").assertExists()

        dispatchImeInsets(rootView!!, visible = false)
        composeRule.waitForIdle()
        pressBackOnForegroundWindow()
        composeRule.waitUntil(timeoutMillis = 5_000) { dismissed }
        composeRule.waitForIdle()
        assertTrue("A second back press after the keyboard is hidden should dismiss the sheet", dismissed)
    }

    @Test
    fun dismissingRadioSheetRemovesScrimSoMapTapLands() {
        var sheetOpen by mutableStateOf(true)
        var mapTaps = 0
        composeRule.setContent {
            LEMeshTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable { mapTaps++ }
                        .testTag("map_under_radio_sheet")
                )
                if (sheetOpen) {
                    LiveSyncBottomSheet(
                        uiState = LiveSyncUiState(
                            config = LiveSyncUiState().config.copy(transport = LiveSyncTransport.MQTT)
                        ),
                        onUpdateConfig = {},
                        onConnect = {},
                        onDisconnect = {},
                        onDismissError = {},
                        onDismiss = { sheetOpen = false },
                        initialTab = SyncSheetTab.MQTT
                    )
                }
            }
        }

        composeRule.onNodeWithTag("live_sync_mqtt_user_input").performScrollTo().assertExists()
        composeRule.onNodeWithTag("live_sync_mqtt_user_input").performClick()
        composeRule.waitForIdle()
        dispatchImeInsets(composeRule.activity.window.decorView, visible = true)
        ShadowDialog.getLatestDialog()?.window?.decorView?.let { dispatchImeInsets(it, visible = true) }
        composeRule.waitForIdle()

        pressBackOnForegroundWindow()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("live_sync_mqtt_user_input").assertExists()
        assertTrue(sheetOpen)

        dispatchImeInsets(composeRule.activity.window.decorView, visible = false)
        ShadowDialog.getLatestDialog()?.window?.decorView?.let { dispatchImeInsets(it, visible = false) }
        composeRule.waitForIdle()
        pressBackOnForegroundWindow()
        composeRule.waitUntil(timeoutMillis = 5_000) { !sheetOpen }
        composeRule.waitForIdle()
        assertFalse(sheetOpen)
        composeRule.onNodeWithTag("live_sync_mqtt_user_input").assertDoesNotExist()

        composeRule.onNodeWithTag("map_under_radio_sheet").performClick()
        composeRule.waitForIdle()
        assertTrue("Map tap must land after the sheet and scrim are gone", mapTaps == 1)
    }

    private fun pressBackOnForegroundWindow() {
        composeRule.runOnIdle {
            val dialog = ShadowDialog.getLatestDialog()
            val dispatcherOwner = dialog as? androidx.activity.OnBackPressedDispatcherOwner
            if (dialog != null && dialog.isShowing && dispatcherOwner != null) {
                dispatcherOwner.onBackPressedDispatcher.onBackPressed()
            } else {
                composeRule.activity.onBackPressedDispatcher.onBackPressed()
            }
        }
    }

    private fun dispatchImeInsets(rootView: View, visible: Boolean) {
        val imeBottom = if (visible) 240 else 0
        val insets = WindowInsets.Builder()
            .setInsets(WindowInsets.Type.ime(), Insets.of(0, 0, 0, imeBottom))
            .setVisible(WindowInsets.Type.ime(), visible)
            .build()
        rootView.dispatchApplyWindowInsets(insets)
        rootView.rootView.dispatchApplyWindowInsets(insets)
        composeRule.activity.window.decorView.dispatchApplyWindowInsets(insets)
        ShadowDialog.getLatestDialog()?.window?.decorView?.dispatchApplyWindowInsets(insets)
    }
}
