package us.lemesh.nodedb

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import us.lemesh.nodedb.data.BleConnectionStatus
import us.lemesh.nodedb.data.BleSyncUiState
import us.lemesh.nodedb.data.LiveSyncStatus
import us.lemesh.nodedb.data.LiveSyncUiState
import us.lemesh.nodedb.ui.BridgeUiState
import us.lemesh.nodedb.ui.MeshRfWorkspaceScreen
import us.lemesh.nodedb.ui.NodeMapUiState
import us.lemesh.nodedb.ui.ViewshedUiState
import us.lemesh.nodedb.ui.state.MapViewportState
import us.lemesh.nodedb.ui.state.WorkspaceMode
import us.lemesh.nodedb.ui.theme.HorizonTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HorizonNavShellTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun fiveTabShellShowsRadioPillAndHidesOps() {
        composeRule.setContent {
            HorizonTheme {
                Box(modifier = Modifier.size(412.dp, 860.dp)) {
                    MeshRfWorkspaceScreen(
                        activeMode = WorkspaceMode.MESH,
                        viewportState = MapViewportState(),
                        meshState = NodeMapUiState(totalCount = 12),
                        viewshedState = ViewshedUiState(),
                        bridgeState = BridgeUiState(),
                        bleSyncState = BleSyncUiState(
                            status = BleConnectionStatus.CONNECTED,
                            connectedShortName = "9fbd",
                            localBatteryPercent = 84,
                            localChannelUtilPercent = 5.4f
                        ),
                        liveSyncState = LiveSyncUiState(status = LiveSyncStatus.OFFLINE),
                        onSwitchMode = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("horizon_radio_status_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("horizon_notifications_bell").assertIsDisplayed()
        org.junit.Assert.assertTrue(
            composeRule.onAllNodesWithText("9fbd", substring = true).fetchSemanticsNodes().isNotEmpty()
        )
        composeRule.onNodeWithTag("nav_tab_map").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_chats").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_nodes").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_network").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_tools").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_ops").assertDoesNotExist()
        composeRule.onNodeWithTag("nav_tab_viewshed").assertDoesNotExist()
    }

    @Test
    fun toolsNetworkAndChatsTabsOpenTheirSurfaces() {
        composeRule.setContent {
            HorizonTheme {
                Box(modifier = Modifier.size(412.dp, 860.dp)) {
                    MeshRfWorkspaceScreen(
                        activeMode = WorkspaceMode.MESH,
                        viewportState = MapViewportState(),
                        meshState = NodeMapUiState(totalCount = 8),
                        viewshedState = ViewshedUiState(),
                        bridgeState = BridgeUiState(),
                        onSwitchMode = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("nav_tab_tools").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("horizon_tools_hub").assertExists()
        composeRule.onNodeWithTag("tools_tile_survey").assertExists()
        composeRule.onNodeWithTag("tools_tile_los").assertExists()

        composeRule.onNodeWithTag("nav_tab_network").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("horizon_network_tab").assertIsDisplayed()
        composeRule.onNodeWithTag("horizon_network_radio_status").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_tab_chats").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("horizon_chats_tab").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_tab_nodes").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("horizon_nodes_tab").assertIsDisplayed()
    }
}
