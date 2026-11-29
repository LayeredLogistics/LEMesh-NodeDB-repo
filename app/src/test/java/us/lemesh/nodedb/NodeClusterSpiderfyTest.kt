package us.lemesh.nodedb

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.osmdroid.util.GeoPoint
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.ui.ClusterTapAction
import us.lemesh.nodedb.ui.NodeMapViewModel
import us.lemesh.nodedb.ui.OverlappingNodesQuickSelectStrip
import us.lemesh.nodedb.ui.SpiderfyController
import us.lemesh.nodedb.ui.theme.HorizonTheme
import kotlin.math.hypot

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NodeClusterSpiderfyTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun clusterNodesForZoom_groupsWithinRadiusUpToZoom15_andRespectsExclusions() {
        val baseLat = 42.1292
        val baseLon = -80.0851
        val connectedSelf = sampleNode(0x1111L, "!00001111", "SELF", baseLat, baseLon, isSelf = true)
        val nearbyLive = sampleNode(0x2222L, "!00002222", "N2", baseLat + 0.0002, baseLon + 0.0002)
        val nearbyVirtual = sampleNode(0x3333L, "!00003333", "VIRT", baseLat + 0.0003, baseLon - 0.0002, isManual = true)
        val distantNode = sampleNode(0x4444L, "!00004444", "DIST", baseLat + 0.15, baseLon + 0.15)
        val nodes = listOf(connectedSelf, nearbyLive, nearbyVirtual, distantNode)

        val clustered = SpiderfyController.clusterNodesForZoom(
            nodes = nodes,
            zoomLevel = 12.0,
            connectedRadioNodeNum = 0x1111L
        )
        assertEquals(1, clustered.clusters.size)
        assertEquals(3, clustered.clusters.first().nodes.size)
        assertTrue(clustered.clusters.first().containsConnectedRadio)
        assertEquals(1, clustered.unclusteredNodes.size)
        assertEquals("!00004444", clustered.unclusteredNodes.first().id)

        // Above max cluster zoom (15.0), all nodes render unclustered
        val highZoom = SpiderfyController.clusterNodesForZoom(
            nodes = nodes,
            zoomLevel = 15.5,
            connectedRadioNodeNum = 0x1111L
        )
        assertTrue(highZoom.clusters.isEmpty())
        assertEquals(4, highZoom.unclusteredNodes.size)

        // Active spiderfied keys are excluded from background clusters
        val excluded = SpiderfyController.clusterNodesForZoom(
            nodes = nodes,
            zoomLevel = 12.0,
            connectedRadioNodeNum = 0x1111L,
            excludedKeys = setOf("!00001111", "!00002222", "!00003333")
        )
        assertTrue(excluded.clusters.isEmpty())
        assertEquals(listOf("!00004444"), excluded.unclusteredNodes.map { it.id })
    }

    @Test
    fun nodeSortPriority_ordersConnectedRadioThenAnchorThenVirtualThenLive() {
        val selfNode = sampleNode(0x1111L, "!00001111", "SELF", 42.1, -80.0, isSelf = false)
        val anchorNode = sampleNode(0x2222L, "!00002222", "ANCH", 42.1, -80.0)
        val virtualNode = sampleNode(0x3333L, "!00003333", "VIRT", 42.1, -80.0, isManual = true)
        val liveNode = sampleNode(0x4444L, "!00004444", "LIVE", 42.1, -80.0)

        val pKeys = setOf(anchorNode.stableKey)
        val pSelf = SpiderfyController.nodeSortPriority(selfNode, 0x1111L, pKeys)
        val pAnchor = SpiderfyController.nodeSortPriority(anchorNode, 0x1111L, pKeys)
        val pVirtual = SpiderfyController.nodeSortPriority(virtualNode, 0x1111L, pKeys)
        val pLive = SpiderfyController.nodeSortPriority(liveNode, 0x1111L, pKeys)

        assertEquals(100f, pSelf, 0.01f)
        assertEquals(90f, pAnchor, 0.01f)
        assertEquals(70f, pVirtual, 0.01f)
        assertEquals(50f, pLive, 0.01f)
        assertTrue(pSelf > pAnchor && pAnchor > pVirtual && pVirtual > pLive)
    }

    @Test
    fun decideClusterTapAction_zoomsWhenSpreadOver15mElseSpiderfies() {
        // Two nodes ~500m apart at zoom 11 -> ZoomToCluster
        val n1 = sampleNode(1L, "!1", "A", 42.1292, -80.0851)
        val n2 = sampleNode(2L, "!2", "B", 42.1337, -80.0851)
        val spreadCluster = SpiderfyController.clusterNodesForZoom(
            nodes = listOf(n1, n2),
            zoomLevel = 11.0
        ).clusters.first()

        val spreadAction = SpiderfyController.decideClusterTapAction(spreadCluster, currentZoom = 11.0)
        assertTrue(spreadAction is ClusterTapAction.ZoomToCluster)
        val zoomAction = spreadAction as ClusterTapAction.ZoomToCluster
        assertTrue(zoomAction.zoom > 11.0 && zoomAction.zoom <= 16.0)

        // Two co-located nodes 4m apart -> SpiderfyCluster directly without useless zoom
        val c1 = sampleNode(3L, "!3", "C1", 42.129200, -80.085100)
        val c2 = sampleNode(4L, "!4", "C2", 42.129230, -80.085100)
        val colocatedCluster = SpiderfyController.clusterNodesForZoom(
            nodes = listOf(c1, c2),
            zoomLevel = 13.0
        ).clusters.first()

        assertTrue(colocatedCluster.maxSpreadMeters <= 15.0)
        val colocatedAction = SpiderfyController.decideClusterTapAction(colocatedCluster, currentZoom = 13.0)
        assertTrue(colocatedAction is ClusterTapAction.SpiderfyCluster)
    }

    @Test
    fun findOverlappingNodesWithinTouchRadius_detects28dpOverlap() {
        val anchorLat = 42.1292
        val anchorLon = -80.0851
        val n1 = sampleNode(1L, "!1", "N1", anchorLat, anchorLon)
        val n2 = sampleNode(2L, "!2", "N2", anchorLat + 0.00004, anchorLon + 0.00004, isManual = true)
        val far = sampleNode(3L, "!3", "FAR", anchorLat + 0.02, anchorLon + 0.02)

        val hits = SpiderfyController.findOverlappingNodesWithinTouchRadius(
            anchorGeo = GeoPoint(anchorLat, anchorLon),
            nodes = listOf(n1, n2, far),
            zoomLevel = 16.5,
            touchRadiusDp = 28.0
        )
        assertEquals(2, hits.size)
        // Virtual node (70f) comes before Live node (50f)
        assertEquals("!2", hits[0].id)
        assertEquals("!1", hits[1].id)
    }

    @Test
    fun computeScreenSpaceSpiderfySpokes_handlesSingleAndDoubleConcentricRings() {
        val anchor = GeoPoint(42.1292, -80.0851)
        val density = 2f
        val zoom = 16.0
        val toScreen: (GeoPoint) -> Pair<Float, Float> = { geo ->
            val (mx, my) = SpiderfyController.latLonToMercatorDp(geo.latitude, geo.longitude, zoom)
            (mx * density).toFloat() to (my * density).toFloat()
        }
        val toGeo: (Float, Float) -> GeoPoint = { sx, sy ->
            SpiderfyController.mercatorDpToLatLon(sx / density.toDouble(), sy / density.toDouble(), zoom)
        }
        val (ax, ay) = toScreen(anchor)

        // 4 nodes -> single 48dp ring
        val fourNodes = (1..4).map { sampleNode(it.toLong(), "!$it", "N$it", anchor.latitude, anchor.longitude) }
        val singleRingSpokes = SpiderfyController.computeScreenSpaceSpiderfySpokes(
            anchor = anchor,
            nodes = fourNodes,
            toScreen = toScreen,
            toGeo = toGeo,
            density = density
        )
        assertEquals(4, singleRingSpokes.size)
        assertTrue(singleRingSpokes.all { it.ringIndex == 0 })
        singleRingSpokes.forEach { spoke ->
            val (sx, sy) = toScreen(spoke.position)
            val distDp = hypot(sx - ax, sy - ay) / density
            assertEquals(48f, distDp, 1.5f)
        }

        // 10 nodes -> inner ring of 8 at 42dp + outer ring of 2 at 76dp
        val tenNodes = (1..10).map { sampleNode(it.toLong(), "!$it", "N$it", anchor.latitude, anchor.longitude) }
        val doubleRingSpokes = SpiderfyController.computeScreenSpaceSpiderfySpokes(
            anchor = anchor,
            nodes = tenNodes,
            toScreen = toScreen,
            toGeo = toGeo,
            density = density
        )
        assertEquals(10, doubleRingSpokes.size)
        val inner = doubleRingSpokes.filter { it.ringIndex == 0 }
        val outer = doubleRingSpokes.filter { it.ringIndex == 1 }
        assertEquals(8, inner.size)
        assertEquals(2, outer.size)
        inner.forEach { spoke ->
            val (sx, sy) = toScreen(spoke.position)
            assertEquals(42f, hypot(sx - ax, sy - ay) / density, 1.5f)
        }
        outer.forEach { spoke ->
            val (sx, sy) = toScreen(spoke.position)
            assertEquals(76f, hypot(sx - ax, sy - ay) / density, 1.5f)
        }
    }

    @Test
    fun overlappingNodesQuickSelectStrip_displaysMetadataAndHandlesSelectionAndDismiss() {
        val nowSec = System.currentTimeMillis() / 1000L
        val liveNode = sampleNode(
            num = 0x101L,
            id = "!00000101",
            shortName = "EERI",
            longName = "Erie Rooftop Repeater",
            lat = 42.1292,
            lon = -80.0851,
            snr = 7.5,
            lastHeard = nowSec - 120L,
            isManual = false
        )
        val virtualNode = sampleNode(
            num = 0x102L,
            id = "!00000102",
            shortName = "VMAST",
            longName = "Virtual Mast Site",
            lat = 42.1292,
            lon = -80.0851,
            snr = null,
            lastHeard = null,
            isManual = true
        )

        var selected: MeshNode? = null
        var dismissed = false

        composeRule.setContent {
            HorizonTheme {
                OverlappingNodesQuickSelectStrip(
                    nodes = listOf(liveNode, virtualNode),
                    onSelectNode = { selected = it },
                    onDismiss = { dismissed = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("overlapping_nodes_strip").assertIsDisplayed()
        composeRule.onNodeWithText("Overlapping Nodes (2)").assertIsDisplayed()
        composeRule.onNodeWithText("EERI").assertIsDisplayed()
        composeRule.onNodeWithText("Erie Rooftop Repeater").assertIsDisplayed()
        composeRule.onNodeWithText("Live").assertIsDisplayed()
        composeRule.onNodeWithText("VMAS").assertIsDisplayed()
        composeRule.onNodeWithText("Virtual").assertIsDisplayed()

        composeRule.onNodeWithTag("spiderfy_node_chip_!00000101").performClick()
        assertEquals("!00000101", selected?.id)

        composeRule.onNodeWithTag("close_spiderfy_strip_button").performClick()
        assertTrue(dismissed)
    }

    @Test
    fun viewModel_spiderfyState_clearsOnNodeSelection() {
        val app = RuntimeEnvironment.getApplication()
        val vm = NodeMapViewModel(application = app)
        val anchor = GeoPoint(42.1292, -80.0851)
        val n1 = sampleNode(1L, "!00000001", "A", 42.1292, -80.0851)
        val n2 = sampleNode(2L, "!00000002", "B", 42.1292, -80.0851)

        assertNull(vm.spiderfiedState.value)
        vm.triggerSpiderfy(anchor, listOf(n1, n2), emptyList())
        assertNotNull(vm.spiderfiedState.value)
        assertEquals(2, vm.spiderfiedState.value?.nodes?.size)

        vm.selectNode(n1)
        assertNull(vm.spiderfiedState.value)
        assertEquals("!00000001", vm.uiState.value.selectedNode?.id)
    }

    private fun sampleNode(
        num: Long,
        id: String,
        shortName: String,
        lat: Double,
        lon: Double,
        longName: String = shortName,
        isSelf: Boolean = false,
        isManual: Boolean = false,
        snr: Double? = 5.0,
        lastHeard: Long? = 1_730_000_000L
    ): MeshNode = MeshNode(
        num = num,
        id = id,
        longName = longName,
        shortName = shortName,
        hwModel = "RAK4631",
        role = "ROUTER",
        latitude = lat,
        longitude = lon,
        altitude = 250,
        hopsAway = if (isSelf) 0 else 1,
        viaMqtt = false,
        isFavorite = false,
        isSelf = isSelf,
        snr = snr,
        rssi = -85,
        lastHeard = lastHeard,
        deviceMetrics = null,
        environmentMetrics = null,
        rawJson = "{}",
        isManual = isManual
    )
}
