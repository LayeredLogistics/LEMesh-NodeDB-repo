package us.lemesh.nodedb

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import us.lemesh.nodedb.data.BleConnectionStatus
import us.lemesh.nodedb.data.BleSyncUiState
import us.lemesh.nodedb.data.DeviceMetrics
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.WidgetSnapshotStore
import us.lemesh.nodedb.ui.HorizonPosture
import us.lemesh.nodedb.ui.HorizonWidthClass
import us.lemesh.nodedb.ui.foldingFeatureToPosture
import us.lemesh.nodedb.ui.horizonWidthClass
import us.lemesh.nodedb.widget.sparklineBarCount

class HorizonAdaptiveAndWidgetTest {

    @Test
    fun widthClassesMatchCoverMediumAndUnfoldedInnerScreens() {
        assertEquals(HorizonWidthClass.COMPACT, horizonWidthClass(344.dp))
        assertEquals(HorizonWidthClass.COMPACT, horizonWidthClass(412.dp))
        assertEquals(HorizonWidthClass.MEDIUM, horizonWidthClass(680.dp))
        assertEquals(HorizonWidthClass.EXPANDED, horizonWidthClass(840.dp))
        assertEquals(HorizonWidthClass.EXPANDED, horizonWidthClass(884.dp))
    }

    @Test
    fun missingFoldingFeatureIsFlatPosture() {
        assertEquals(HorizonPosture.FLAT, foldingFeatureToPosture(null))
    }

    @Test
    fun widgetSnapshotCountsOnlineNodesAndFavoriteTelemetry() {
        val now = 1_700_000_000_000L
        val nodes = listOf(
            MeshNode(
                num = 1L,
                id = "!00000001",
                longName = "Self",
                shortName = "SELF",
                isSelf = true,
                lastHeard = now / 1000L,
                deviceMetrics = DeviceMetrics(batteryLevel = 91, voltage = 4.05, channelUtilization = 12.5)
            ),
            MeshNode(
                num = 2L,
                id = "!00000002",
                longName = "Ridge",
                shortName = "RDG",
                isFavorite = true,
                snr = 6.5,
                rssi = -92,
                lastHeard = (now / 1000L) - 120L,
                deviceMetrics = DeviceMetrics(batteryLevel = 74, voltage = 3.92)
            ),
            MeshNode(
                num = 3L,
                id = "!00000003",
                longName = "Old",
                shortName = "OLD",
                lastHeard = (now / 1000L) - 10_000L
            )
        )
        val snapshot = WidgetSnapshotStore.buildSnapshot(
            nodes = nodes,
            bleState = BleSyncUiState(
                status = BleConnectionStatus.CONNECTED,
                lastPacketEpochSeconds = now / 1000L,
                localChannelUtilPercent = 11.2f,
                localAirUtilTxPercent = 3.4f
            ),
            driveTestRecording = false,
            configuredFavoriteNum = 2,
            previousSamples = listOf(8f, 9f),
            nowMs = now
        )
        assertEquals(3, snapshot.nodesHeard)
        assertEquals(2, snapshot.onlineCount)
        assertEquals("Ridge", snapshot.favorite.name)
        assertEquals(74, snapshot.favorite.batteryPercent)
        assertEquals(listOf(8f, 9f, 11.2f), snapshot.channelUtilSamples)
        assertFalse(snapshot.driveTestRecording)
        assertTrue(snapshot.lastPacketMs > 0L)
    }

    @Test
    fun sparklineBarCountFitsCoverAndInnerWidgetWidths() {
        assertEquals(12, sparklineBarCount(140.dp))
        assertEquals(17, sparklineBarCount(180.dp))
        assertEquals(24, sparklineBarCount(360.dp))
        assertTrue(sparklineBarCount(412.dp) <= 24)
    }
}
