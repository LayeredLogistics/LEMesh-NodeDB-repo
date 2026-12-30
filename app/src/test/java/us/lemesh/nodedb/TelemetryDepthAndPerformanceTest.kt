package us.lemesh.nodedb

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import us.lemesh.nodedb.data.DeviceMetrics
import us.lemesh.nodedb.data.EnvironmentMetrics
import us.lemesh.nodedb.data.FavoriteWatchdogConfig
import us.lemesh.nodedb.data.FavoriteWatchdogEvaluator
import us.lemesh.nodedb.data.LiveTelemetryUpdate
import us.lemesh.nodedb.data.MeshHealthCalculator
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.NeighborLinkTelemetry
import us.lemesh.nodedb.data.NeighborSignalDistribution
import us.lemesh.nodedb.data.PowerMetricsSnapshot
import us.lemesh.nodedb.data.RfPlannerDatabase
import us.lemesh.nodedb.data.TelemetryHistoryRepository
import us.lemesh.nodedb.data.TelemetrySampleEntity
import us.lemesh.nodedb.data.TelemetrySeriesDownsampler
import us.lemesh.nodedb.data.TelemetryTimeframe
import us.lemesh.nodedb.data.TimedTelemetryPoint
import us.lemesh.nodedb.data.WatchdogRuleType

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TelemetryDepthAndPerformanceTest {

    @Test
    fun downsamplerKeepsEndpointsAndCapsPointCount() {
        val points = (0 until 2_000).map { index ->
            TimedTelemetryPoint(timestampMs = index * 1_000L, value = (index % 40).toFloat())
        }
        val sampled = TelemetrySeriesDownsampler.downsample(points, maxPoints = 120)
        assertEquals(120, sampled.size)
        assertEquals(points.first(), sampled.first())
        assertEquals(points.last(), sampled.last())
    }

    @Test
    fun neighborDistributionsBucketSnrAndRssi() {
        val snr = NeighborSignalDistribution.snrBins(listOf(-12f, -6f, -1f, 2f, 7f, 12f))
        assertEquals(6, snr.sumOf { it.count })
        val rssi = NeighborSignalDistribution.rssiBins(listOf(-125, -115, -105, -95, -85, -70))
        assertEquals(6, rssi.sumOf { it.count })
    }

    @Test
    fun watchdogFlagsLowBatteryAndTemperature() {
        val node = MeshNode(
            num = 0x11,
            id = "!00000011",
            longName = "Harbor",
            shortName = "HARB",
            isFavorite = true,
            lastHeard = System.currentTimeMillis(),
            deviceMetrics = DeviceMetrics(batteryLevel = 12, voltage = 3.9),
            environmentMetrics = EnvironmentMetrics(
                temperature = 62.0,
                relativeHumidity = 40.0,
                barometricPressure = 1012.0
            )
        )
        val alerts = FavoriteWatchdogEvaluator.evaluate(
            nodes = listOf(node),
            config = FavoriteWatchdogConfig(),
            muteAllAlerts = false
        )
        assertTrue(alerts.any { it.ruleType == WatchdogRuleType.LOW_BATTERY })
        assertTrue(alerts.any { it.ruleType == WatchdogRuleType.HIGH_TEMP })
    }

    @Test
    fun meshHealthCountsOnlineAndLowBattery() {
        val now = 1_800_000_000_000L
        val nodes = listOf(
            MeshNode(
                num = 1,
                id = "!1",
                longName = "A",
                shortName = "A",
                lastHeard = now - 10_000L,
                deviceMetrics = DeviceMetrics(batteryLevel = 80),
                snr = 4.0
            ),
            MeshNode(
                num = 2,
                id = "!2",
                longName = "B",
                shortName = "B",
                lastHeard = now - 8L * 3_600_000L,
                deviceMetrics = DeviceMetrics(batteryLevel = 10),
                snr = -9.0
            )
        )
        val health = MeshHealthCalculator.snapshot(nodes, emptyList(), nowMs = now)
        assertEquals(2, health.nodeCount)
        assertEquals(1, health.onlineCount)
        assertEquals(1, health.lowBatteryCount)
    }

    @Test
    fun recordsPowerChannelsNeighborSamplesAndCsvColumns() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(app, RfPlannerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repo = TelemetryHistoryRepository(db.telemetryHistoryDao()) { 1_800_000_000_000L }
        repo.recordTelemetryUpdates(
            listOf(
                LiveTelemetryUpdate(
                    nodeNum = 0x22,
                    nodeId = "!00000022",
                    batteryLevel = 77,
                    voltage = 4.01,
                    iaq = 42,
                    powerMetrics = PowerMetricsSnapshot(ch1Voltage = 12.4f, ch1CurrentMa = 180f),
                    neighborLinks = listOf(
                        NeighborLinkTelemetry(neighborNum = 0x33, neighborId = "!00000033", snrDb = 6.5)
                    )
                )
            )
        )
        val samples = repo.getTelemetrySamplesOnce(0x22, TelemetryTimeframe.ALL)
        assertEquals(1, samples.size)
        assertEquals(12.4f, samples.single().powerCh1Voltage)
        assertEquals(42, samples.single().iaq)
        val neighbor = repo.getNeighborLinkSamplesOnce(0x22, TelemetryTimeframe.ALL)
        assertEquals(1, neighbor.size)
        assertEquals(6.5f, neighbor.single().snrDb, 0.01f)
        val csv = TelemetryHistoryRepository.buildCsvExport("Pier", "!00000022", samples, emptyList())
        assertTrue(csv.contains("power_ch1_v"))
        assertTrue(csv.contains("12.40"))
        db.close()
    }

    @Test
    fun csvKeepsExistingTelemetryHeaderPrefix() {
        val csv = TelemetryHistoryRepository.buildCsvExport(
            "Summit",
            "!11223344",
            listOf(
                TelemetrySampleEntity(
                    nodeNum = 0x11223344,
                    timestampMs = 1_800_000_000_000L,
                    temperatureCelsius = 20f,
                    noiseFloorDbm = -110f
                )
            ),
            emptyList()
        )
        assertTrue(csv.contains("temperature_f"))
        assertTrue(csv.contains("noise_floor_dbm"))
        assertTrue(csv.contains("68.0"))
    }
}
