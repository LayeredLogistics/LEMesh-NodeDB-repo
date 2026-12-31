package us.lemesh.nodedb

import android.app.Activity
import android.graphics.Insets
import android.graphics.Rect
import android.view.DisplayCutout
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import us.lemesh.nodedb.ui.BridgeUiState
import us.lemesh.nodedb.ui.MeshRfWorkspaceScreen
import us.lemesh.nodedb.ui.NodeMapUiState
import us.lemesh.nodedb.ui.ViewshedUiState
import us.lemesh.nodedb.ui.state.MapViewportState
import us.lemesh.nodedb.ui.state.WorkspaceMode
import us.lemesh.nodedb.ui.theme.LEMeshTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StatusBarAndCutoutInsetsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun dispatchCutoutAndStatusInsets(
        rootView: View,
        statusBarTopPx: Int,
        cutoutTopPx: Int,
        cutoutLeftPx: Int = 0,
        cutoutRightPx: Int = 0,
        navBarBottomPx: Int = 48
    ) {
        val context = rootView.context
        if (context is Activity) {
            WindowCompat.setDecorFitsSystemWindows(context.window, false)
        }
        val safeInsets = Insets.of(cutoutLeftPx, cutoutTopPx, cutoutRightPx, 0)
        val topRect = if (cutoutTopPx > 0) Rect(460, 0, 560, cutoutTopPx) else null
        val leftRect = if (cutoutLeftPx > 0) Rect(0, 340, cutoutLeftPx, 440) else null
        val rightRect = if (cutoutRightPx > 0) Rect(1000 - cutoutRightPx, 340, 1000, 440) else null
        val displayCutout = DisplayCutout(safeInsets, leftRect, topRect, rightRect, null)
        val insets = WindowInsets.Builder()
            .setInsets(WindowInsets.Type.statusBars(), Insets.of(0, statusBarTopPx, 0, 0))
            .setInsets(WindowInsets.Type.navigationBars(), Insets.of(0, 0, 0, navBarBottomPx))
            .setInsets(
                WindowInsets.Type.displayCutout(),
                Insets.of(cutoutLeftPx, cutoutTopPx, cutoutRightPx, 0)
            )
            .setDisplayCutout(displayCutout)
            .build()
        rootView.dispatchApplyWindowInsets(insets)
    }

    @Test
    @Config(qualifiers = "w412dp-h820dp")
    fun compactTopChromeMapClustersAndTelemetrySitBelowStatusBarAndCameraCutout() {
        var activeMode by mutableStateOf(WorkspaceMode.MESH)
        var capturedView: View? = null

        composeRule.setContent {
            capturedView = LocalView.current
            LEMeshTheme {
                Box(modifier = Modifier.size(412.dp, 820.dp)) {
                    MeshRfWorkspaceScreen(
                        activeMode = activeMode,
                        viewportState = MapViewportState(),
                        meshState = NodeMapUiState(),
                        viewshedState = ViewshedUiState(),
                        bridgeState = BridgeUiState(),
                        initialTopCardExpanded = false,
                        onSwitchMode = { activeMode = it }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val statusTopPx = 84
        val cutoutTopPx = 116
        composeRule.runOnUiThread {
            val view = requireNotNull(capturedView)
            dispatchCutoutAndStatusInsets(
                rootView = view.rootView,
                statusBarTopPx = statusTopPx,
                cutoutTopPx = cutoutTopPx
            )
        }
        composeRule.waitForIdle()

        val radioBarBounds = composeRule.onNodeWithTag("horizon_radio_status_bar")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        val topCardBounds = composeRule.onNodeWithTag("unified_horizon_top_card")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        val topRightClusterBounds = composeRule.onNodeWithTag("map_top_right_gis_cluster")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot

        assertTrue(
            "Expected radio status bar to extend edge-to-edge behind status bar (top=${radioBarBounds.top})",
            radioBarBounds.top <= 1f
        )
        assertTrue(
            "Expected unified_horizon_top_card (${topCardBounds.top}) below radio bar (${radioBarBounds.bottom}) and camera cutout (${cutoutTopPx})",
            topCardBounds.top >= radioBarBounds.bottom - 1f && topCardBounds.top >= cutoutTopPx - 1f
        )
        assertTrue(
            "Expected top-right GIS cluster (${topRightClusterBounds.top}) below top card (${topCardBounds.bottom})",
            topRightClusterBounds.top >= topCardBounds.bottom + 4f
        )

        // Switch to Telemetry tab and verify Selected Node bar clears the cutout and status bar.
        activeMode = WorkspaceMode.TELEMETRY
        composeRule.waitForIdle()
        val telemetryBarBounds = composeRule.onNodeWithTag("telemetry_selected_node_bar")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        assertTrue(
            "Expected telemetry_selected_node_bar (${telemetryBarBounds.top}) strictly below camera cutout (${cutoutTopPx})",
            telemetryBarBounds.top >= cutoutTopPx - 1f
        )
    }

    @Test
    @Config(qualifiers = "w840dp-h800dp")
    fun wideUnfoldedTopChromeAndNavRailStayClearOfTopAndLeftCutouts() {
        var activeMode by mutableStateOf(WorkspaceMode.MESH)
        var capturedView: View? = null

        composeRule.setContent {
            capturedView = LocalView.current
            LEMeshTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    MeshRfWorkspaceScreen(
                        activeMode = activeMode,
                        viewportState = MapViewportState(),
                        meshState = NodeMapUiState(),
                        viewshedState = ViewshedUiState(),
                        bridgeState = BridgeUiState(),
                        initialTopCardExpanded = false,
                        onSwitchMode = { activeMode = it }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val statusTopPx = 64
        val cutoutTopPx = 96
        val cutoutLeftPx = 44
        composeRule.runOnUiThread {
            val view = requireNotNull(capturedView)
            dispatchCutoutAndStatusInsets(
                rootView = view.rootView,
                statusBarTopPx = statusTopPx,
                cutoutTopPx = cutoutTopPx,
                cutoutLeftPx = cutoutLeftPx
            )
        }
        composeRule.waitForIdle()

        val radioBarBounds = composeRule.onNodeWithTag("horizon_radio_status_bar")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        val topCardBounds = composeRule.onNodeWithTag("unified_horizon_top_card")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        val firstRailItemBounds = composeRule.onNodeWithTag("nav_tab_map")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot

        assertTrue(
            "Expected wide radio status bar (${radioBarBounds.top}) at the top edge",
            radioBarBounds.top <= 1f
        )
        assertTrue(
            "Expected wide unified_horizon_top_card (${topCardBounds.top}) below radio bar and top cutout ($cutoutTopPx)",
            topCardBounds.top >= radioBarBounds.bottom - 1f && topCardBounds.top >= cutoutTopPx - 1f
        )
        assertTrue(
            "Expected wide nav_tab_map (${firstRailItemBounds.top}) below top cutout ($cutoutTopPx)",
            firstRailItemBounds.top >= cutoutTopPx - 1f
        )
        assertTrue(
            "Expected wide nav_tab_map (${firstRailItemBounds.left}) clear of left cutout ($cutoutLeftPx)",
            firstRailItemBounds.left >= cutoutLeftPx - 1f
        )
    }

    @Test
    fun mainActivityConfiguresDarkEdgeToEdgeAndCutoutSupport() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        val window = activity.window
        val insetsController = WindowCompat.getInsetsController(window, window.decorView)

        assertFalse(insetsController.isAppearanceLightStatusBars)
        assertFalse(insetsController.isAppearanceLightNavigationBars)
        val cutoutMode = window.attributes.layoutInDisplayCutoutMode
        assertTrue(
            "Expected edge-to-edge display cutout mode, got $cutoutMode",
            cutoutMode == WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES ||
                cutoutMode == WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        )
        assertEquals(android.graphics.Color.TRANSPARENT, window.statusBarColor)
    }
}
