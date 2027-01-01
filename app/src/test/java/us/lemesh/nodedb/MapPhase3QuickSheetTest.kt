package us.lemesh.nodedb

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.ui.NodeInspectorBottomSheet
import us.lemesh.nodedb.ui.theme.LEMeshTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MapPhase3QuickSheetTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val node = MeshNode(
        id = "!11223344",
        num = 0x11223344,
        shortName = "BASE",
        longName = "Base Station",
        latitude = 42.13,
        longitude = -80.08,
        role = "CLIENT",
        hopsAway = 1,
        snr = 6.0,
        rssi = -80,
        lastHeard = 1_750_000_000L,
        deviceMetrics = us.lemesh.nodedb.data.DeviceMetrics(batteryLevel = 82),
        rawJson = "{}"
    )

    @Test
    fun mapTapPeekShowsIdentityAndOpensFullDetails() {
        composeRule.setContent {
            var expanded by remember { mutableStateOf(false) }
            LEMeshTheme {
                Box(modifier = Modifier.size(412.dp, 820.dp)) {
                    NodeInspectorBottomSheet(
                        node = node,
                        selfNode = null,
                        onDismiss = {},
                        onMessageNode = {},
                        onSendTraceroute = {},
                        onToggleNodeFavorite = { _, _ -> },
                        expanded = expanded,
                        onExpand = { expanded = true }
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("node_quick_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("node_quick_open_details").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("node_detail_metric_tiles").assertIsDisplayed()
    }
}
