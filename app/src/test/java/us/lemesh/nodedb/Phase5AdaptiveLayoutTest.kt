package us.lemesh.nodedb

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import us.lemesh.nodedb.ui.BridgeUiState
import us.lemesh.nodedb.ui.MeshRfWorkspaceScreen
import us.lemesh.nodedb.ui.NodeMapUiState
import us.lemesh.nodedb.ui.ViewshedUiState
import us.lemesh.nodedb.ui.state.MapViewportState
import us.lemesh.nodedb.ui.state.WorkspaceMode
import us.lemesh.nodedb.ui.theme.HorizonTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w900dp-h800dp")
class Phase5AdaptiveLayoutTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun expandedWidthUsesTwoPaneNodesMessagesNetworkAndTools() {
        composeRule.setContent {
            HorizonTheme {
                Box(modifier = Modifier.size(900.dp, 800.dp)) {
                    MeshRfWorkspaceScreen(
                        activeMode = WorkspaceMode.MESH,
                        viewportState = MapViewportState(),
                        meshState = NodeMapUiState(
                            totalCount = 1,
                            allNodes = listOf(
                                us.lemesh.nodedb.data.MeshNode(
                                    num = 0xAABBCCDDL,
                                    id = "!aabbccdd",
                                    longName = "Owner Node",
                                    shortName = "OWNR",
                                    latitude = 42.13,
                                    longitude = -80.08
                                )
                            )
                        ),
                        viewshedState = ViewshedUiState(),
                        bridgeState = BridgeUiState(),
                        onSwitchMode = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("nav_tab_nodes").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("node_directory_list_detail").assertExists()
        composeRule.onNodeWithTag("node_directory_detail_pane").assertExists()

        composeRule.onNodeWithTag("nav_tab_chats").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("comms_conversation_list").assertExists()

        composeRule.onNodeWithTag("nav_tab_network").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("horizon_network_detail_pane").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_tab_tools").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("horizon_tools_list").assertExists()
        composeRule.onNodeWithTag("horizon_tools_detail_pane").assertExists()
    }
}
