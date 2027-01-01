package us.lemesh.nodedb.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Entity(
    tableName = "telemetry_samples",
    indices = [Index(value = ["nodeNum", "timestampMs"])]
)
data class TelemetrySampleEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val nodeNum: Int,
    val timestampMs: Long,
    val batteryLevel: Int? = null,
    val voltage: Float? = null,
    val channelUtilization: Float? = null,
    val airUtilTx: Float? = null,
    val uptimeSeconds: Long? = null,
    val temperatureCelsius: Float? = null,
    val relativeHumidity: Float? = null,
    val barometricPressure: Float? = null,
    val envVoltage: Float? = null,
    val envCurrent: Float? = null,
    val iaq: Int? = null,
    val lux: Float? = null,
    val windDirection: Int? = null,
    val windSpeed: Float? = null,
    val rxSnr: Float? = null,
    val rxRssi: Int? = null,
    val noiseFloorDbm: Float? = null,
    val powerCh1Voltage: Float? = null,
    val powerCh1CurrentMa: Float? = null,
    val powerCh2Voltage: Float? = null,
    val powerCh2CurrentMa: Float? = null,
    val powerCh3Voltage: Float? = null,
    val powerCh3CurrentMa: Float? = null
)

@Entity(
    tableName = "neighbor_link_samples",
    indices = [Index(value = ["fromNodeNum", "toNodeNum", "timestampMs"])]
)
data class NeighborLinkSampleEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val fromNodeNum: Int,
    val toNodeNum: Int,
    val snrDb: Float,
    val rssiDbm: Int? = null,
    val timestampMs: Long
)

@Entity(
    tableName = "gps_track_points",
    indices = [
        Index(value = ["nodeNum", "timestampMs"]),
        Index(value = ["nodeNum", "sourceType", "fixTimestampSec", "receivedAtMs"])
    ]
)
data class GpsTrackPointEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val nodeNum: Int,
    val timestampMs: Long,
    val latitude: Double,
    val longitude: Double,
    val altitudeMeters: Int? = null,
    val rxSnr: Float? = null,
    val rxRssi: Int? = null,
    val fromNodeName: String? = null,
    val elapsedSinceLastPacketMs: Long? = null,
    val rangeTestPdrPct: Float? = null,
    val fixTimestampSec: Long = if (timestampMs > 10_000_000_000L) timestampMs / 1000L else timestampMs,
    val receivedAtMs: Long = timestampMs,
    val sourceType: String = BreadcrumbSource.NODE_RF.storageValue,
    val accuracyMeters: Float? = null,
    val satsInView: Int? = null,
    val pdop: Int? = null,
    val precisionBits: Int? = null
) {
    val effectiveFixTimestampSec: Long
        get() = if (fixTimestampSec > 0L) fixTimestampSec else TravelBreadcrumbTracker.normalizeFixTimestampSec(null, timestampMs)

    val effectiveReceivedAtMs: Long
        get() = if (receivedAtMs > 0L) receivedAtMs else timestampMs

    val breadcrumbSource: BreadcrumbSource
        get() = BreadcrumbSource.fromStorageValue(sourceType)
}

enum class TelemetryTimeframe(
    val label: String,
    val durationMs: Long?
) {
    H24("24H", 24L * 3_600_000L),
    D7("7D", 7L * 86_400_000L),
    D30("30D", 30L * 86_400_000L),
    ALL("All", null),
    H1("1H", 3_600_000L);

    fun sinceTimestampMs(nowMs: Long = System.currentTimeMillis()): Long {
        val d = durationMs ?: return 0L
        return (nowMs - d).coerceAtLeast(0L)
    }
}

data class TelemetryAggregateStats(
    val sampleCount: Int,
    val avgTempC: Double?,
    val minTempC: Double?,
    val maxTempC: Double?,
    val avgHumidity: Double?,
    val minHumidity: Double?,
    val maxHumidity: Double?,
    val avgPressure: Double?,
    val minPressure: Double?,
    val maxPressure: Double?,
    val avgLux: Double?,
    val minLux: Double?,
    val maxLux: Double?,
    val avgVoltage: Double?,
    val minVoltage: Double?,
    val maxVoltage: Double?,
    val avgBattery: Double?,
    val minBattery: Int?,
    val maxBattery: Int?,
    val avgSnr: Double?,
    val minSnr: Double?,
    val maxSnr: Double?,
    val avgChannelUtilPct: Float? = null,
    val minChannelUtilPct: Float? = null,
    val maxChannelUtilPct: Float? = null,
    val avgAirUtilTxPct: Float? = null,
    val maxAirUtilTxPct: Float? = null,
    val minAirUtilTxPct: Float? = null,
    val avgEnvVoltage: Double? = null,
    val minEnvVoltage: Double? = null,
    val maxEnvVoltage: Double? = null,
    val avgEnvCurrent: Double? = null,
    val minEnvCurrent: Double? = null,
    val maxEnvCurrent: Double? = null,
    val avgNoiseFloorDbm: Double? = null,
    val minNoiseFloorDbm: Double? = null,
    val maxNoiseFloorDbm: Double? = null,
    val avgRssi: Double? = null,
    val minRssi: Int? = null,
    val maxRssi: Int? = null
)

data class MetricSummary(
    val latestValue: Float?,
    val latestTimestampMs: Long,
    val windowAvg: Float?,
    val windowMin: Float?,
    val windowMax: Float?
) {
    companion object {
        val EMPTY = MetricSummary(
            latestValue = null,
            latestTimestampMs = 0L,
            windowAvg = null,
            windowMin = null,
            windowMax = null
        )
    }
}

data class NodeTelemetryUiState(
    val nodeNum: Int? = null,
    val timeframe: TelemetryTimeframe = TelemetryTimeframe.D7,
    val sampleCount: Int = 0,
    val temperatureF: MetricSummary = MetricSummary.EMPTY,
    val batteryPct: MetricSummary = MetricSummary.EMPTY,
    val voltageV: MetricSummary = MetricSummary.EMPTY,
    val snrDb: MetricSummary = MetricSummary.EMPTY,
    val chUtilPct: MetricSummary = MetricSummary.EMPTY,
    val airUtilTxPct: MetricSummary = MetricSummary.EMPTY,
    val humidityPct: MetricSummary = MetricSummary.EMPTY,
    val pressureHpa: MetricSummary = MetricSummary.EMPTY,
    val lux: MetricSummary = MetricSummary.EMPTY,
    val ina219VoltageV: MetricSummary = MetricSummary.EMPTY,
    val ina219CurrentMa: MetricSummary = MetricSummary.EMPTY,
    val noiseFloorDbm: MetricSummary = MetricSummary.EMPTY,
    val rssiDbm: MetricSummary = MetricSummary.EMPTY
) {
    val linkMarginDb: Int?
        get() {
            val rssi = rssiDbm.latestValue?.roundToInt() ?: return null
            val nf = noiseFloorDbm.latestValue?.roundToInt() ?: return null
            return rssi - nf
        }
}

data class NodeMultiSampleAverages(
    val nodeNum: Int,
    val sampleCount: Int,
    val avgTempC: Double? = null,
    val avgHumidity: Double? = null,
    val avgPressure: Double? = null,
    val avgBattery: Double? = null,
    val avgVoltage: Double? = null,
    val avgChannelUtilPct: Float? = null,
    val avgAirUtilTxPct: Float? = null,
    val avgSnr: Double? = null,
    val avgEnvVoltage: Double? = null,
    val avgEnvCurrentMa: Double? = null,
    val avgNoiseFloorDbm: Double? = null
)

data class NodeWeatherOverviewRow(
    val nodeNum: Int,
    val shortName: String,
    val longName: String,
    val latestTempCelsius: Float?,
    val latestHumidityPercent: Float?,
    val latestPressureHpa: Float?,
    val pressureTrendDeltaHpa: Float?,
    val latestVoltage: Float?,
    val latestBatteryPercent: Int?,
    val lastTelemetryTimestampMs: Long,
    val isFavorite: Boolean = false,
    val latestChannelUtilPct: Float? = null,
    val latestAirUtilTxPct: Float? = null
) {
    val hasWeatherMetrics: Boolean
        get() = latestTempCelsius != null || latestHumidityPercent != null || latestPressureHpa != null
}

data class NodeChUtilPeakRow(
    val nodeNum: Int,
    val maxChannelUtilPct: Float?,
    val maxAirUtilTxPct: Float?,
    val latestTimestampMs: Long
)

data class NodeLastHeardRow(
    val nodeNumMasked: Long,
    val lastHeardMs: Long
)

data class NodeVoltageSampleRow(
    val nodeNum: Int,
    val timestampMs: Long,
    val voltage: Float
)

data class BatterySparklineRow(
    val nodeNum: Int,
    val batteryLevel: Int,
    val timestampMs: Long
)

@Dao
interface TelemetryHistoryDao {

    @Query(
        """
        SELECT * FROM telemetry_samples
        WHERE nodeNum = :nodeNum AND timestampMs >= :sinceMs
        ORDER BY timestampMs ASC
        """
    )
    fun observeTelemetrySamples(nodeNum: Int, sinceMs: Long): Flow<List<TelemetrySampleEntity>>

    @Query(
        """
        SELECT * FROM telemetry_samples
        WHERE nodeNum = :nodeNum
        ORDER BY timestampMs DESC, id DESC
        """
    )
    fun observeAllTelemetrySamplesDesc(nodeNum: Int): Flow<List<TelemetrySampleEntity>>

    @Query(
        """
        SELECT * FROM telemetry_samples
        WHERE nodeNum = :nodeNum AND timestampMs >= :sinceMs
        ORDER BY timestampMs ASC
        """
    )
    suspend fun getTelemetrySamplesOnce(nodeNum: Int, sinceMs: Long): List<TelemetrySampleEntity>

    @Query(
        """
        SELECT * FROM gps_track_points
        WHERE nodeNum = :nodeNum
          AND ((CASE WHEN fixTimestampSec > 0 THEN fixTimestampSec * 1000 ELSE timestampMs END) >= :sinceMs OR receivedAtMs >= :sinceMs OR timestampMs >= :sinceMs)
        ORDER BY fixTimestampSec ASC, receivedAtMs ASC, id ASC
        """
    )
    fun observeGpsTrackPoints(nodeNum: Int, sinceMs: Long): Flow<List<GpsTrackPointEntity>>

    @Query(
        """
        SELECT * FROM gps_track_points
        WHERE nodeNum = :nodeNum
          AND ((CASE WHEN fixTimestampSec > 0 THEN fixTimestampSec * 1000 ELSE timestampMs END) >= :sinceMs OR receivedAtMs >= :sinceMs OR timestampMs >= :sinceMs)
        ORDER BY fixTimestampSec ASC, receivedAtMs ASC, id ASC
        """
    )
    suspend fun getGpsTrackPointsOnce(nodeNum: Int, sinceMs: Long): List<GpsTrackPointEntity>

    @Query(
        """
        SELECT * FROM gps_track_points
        WHERE nodeNum = :nodeNum
          AND sourceType = :sourceType
          AND ((CASE WHEN fixTimestampSec > 0 THEN fixTimestampSec * 1000 ELSE timestampMs END) >= :sinceMs OR receivedAtMs >= :sinceMs OR timestampMs >= :sinceMs)
        ORDER BY fixTimestampSec ASC, receivedAtMs ASC, id ASC
        """
    )
    fun observeGpsTrackPointsBySource(nodeNum: Int, sourceType: String, sinceMs: Long): Flow<List<GpsTrackPointEntity>>

    @Query(
        """
        SELECT * FROM gps_track_points
        WHERE nodeNum = :nodeNum
          AND sourceType = :sourceType
          AND ((CASE WHEN fixTimestampSec > 0 THEN fixTimestampSec * 1000 ELSE timestampMs END) >= :sinceMs OR receivedAtMs >= :sinceMs OR timestampMs >= :sinceMs)
        ORDER BY fixTimestampSec ASC, receivedAtMs ASC, id ASC
        """
    )
    suspend fun getGpsTrackPointsBySourceOnce(nodeNum: Int, sourceType: String, sinceMs: Long): List<GpsTrackPointEntity>

    @Query(
        """
        SELECT
            COUNT(*) AS sampleCount,
            AVG(temperatureCelsius) AS avgTempC,
            MIN(temperatureCelsius) AS minTempC,
            MAX(temperatureCelsius) AS maxTempC,
            AVG(relativeHumidity) AS avgHumidity,
            MIN(relativeHumidity) AS minHumidity,
            MAX(relativeHumidity) AS maxHumidity,
            AVG(barometricPressure) AS avgPressure,
            MIN(barometricPressure) AS minPressure,
            MAX(barometricPressure) AS maxPressure,
            AVG(lux) AS avgLux,
            MIN(lux) AS minLux,
            MAX(lux) AS maxLux,
            AVG(voltage) AS avgVoltage,
            MIN(voltage) AS minVoltage,
            MAX(voltage) AS maxVoltage,
            AVG(batteryLevel) AS avgBattery,
            MIN(batteryLevel) AS minBattery,
            MAX(batteryLevel) AS maxBattery,
            AVG(rxSnr) AS avgSnr,
            MIN(rxSnr) AS minSnr,
            MAX(rxSnr) AS maxSnr,
            AVG(channelUtilization) AS avgChannelUtilPct,
            MIN(channelUtilization) AS minChannelUtilPct,
            MAX(channelUtilization) AS maxChannelUtilPct,
            AVG(airUtilTx) AS avgAirUtilTxPct,
            MAX(airUtilTx) AS maxAirUtilTxPct,
            MIN(airUtilTx) AS minAirUtilTxPct,
            AVG(envVoltage) AS avgEnvVoltage,
            MIN(envVoltage) AS minEnvVoltage,
            MAX(envVoltage) AS maxEnvVoltage,
            AVG(envCurrent) AS avgEnvCurrent,
            MIN(envCurrent) AS minEnvCurrent,
            MAX(envCurrent) AS maxEnvCurrent,
            AVG(noiseFloorDbm) AS avgNoiseFloorDbm,
            MIN(noiseFloorDbm) AS minNoiseFloorDbm,
            MAX(noiseFloorDbm) AS maxNoiseFloorDbm,
            AVG(rxRssi) AS avgRssi,
            MIN(rxRssi) AS minRssi,
            MAX(rxRssi) AS maxRssi
        FROM telemetry_samples
        WHERE nodeNum = :nodeNum AND timestampMs >= :sinceMs
        """
    )
    fun observeAggregateStats(nodeNum: Int, sinceMs: Long): Flow<TelemetryAggregateStats?>

    @Query(
        """
        SELECT
            COUNT(*) AS sampleCount,
            AVG(temperatureCelsius) AS avgTempC,
            MIN(temperatureCelsius) AS minTempC,
            MAX(temperatureCelsius) AS maxTempC,
            AVG(relativeHumidity) AS avgHumidity,
            MIN(relativeHumidity) AS minHumidity,
            MAX(relativeHumidity) AS maxHumidity,
            AVG(barometricPressure) AS avgPressure,
            MIN(barometricPressure) AS minPressure,
            MAX(barometricPressure) AS maxPressure,
            AVG(lux) AS avgLux,
            MIN(lux) AS minLux,
            MAX(lux) AS maxLux,
            AVG(voltage) AS avgVoltage,
            MIN(voltage) AS minVoltage,
            MAX(voltage) AS maxVoltage,
            AVG(batteryLevel) AS avgBattery,
            MIN(batteryLevel) AS minBattery,
            MAX(batteryLevel) AS maxBattery,
            AVG(rxSnr) AS avgSnr,
            MIN(rxSnr) AS minSnr,
            MAX(rxSnr) AS maxSnr,
            AVG(channelUtilization) AS avgChannelUtilPct,
            MIN(channelUtilization) AS minChannelUtilPct,
            MAX(channelUtilization) AS maxChannelUtilPct,
            AVG(airUtilTx) AS avgAirUtilTxPct,
            MAX(airUtilTx) AS maxAirUtilTxPct,
            MIN(airUtilTx) AS minAirUtilTxPct,
            AVG(envVoltage) AS avgEnvVoltage,
            MIN(envVoltage) AS minEnvVoltage,
            MAX(envVoltage) AS maxEnvVoltage,
            AVG(envCurrent) AS avgEnvCurrent,
            MIN(envCurrent) AS minEnvCurrent,
            MAX(envCurrent) AS maxEnvCurrent,
            AVG(noiseFloorDbm) AS avgNoiseFloorDbm,
            MIN(noiseFloorDbm) AS minNoiseFloorDbm,
            MAX(noiseFloorDbm) AS maxNoiseFloorDbm,
            AVG(rxRssi) AS avgRssi,
            MIN(rxRssi) AS minRssi,
            MAX(rxRssi) AS maxRssi
        FROM telemetry_samples
        WHERE nodeNum = :nodeNum AND timestampMs >= :sinceMs
        """
    )
    suspend fun getAggregateStatsOnce(nodeNum: Int, sinceMs: Long): TelemetryAggregateStats?

    @Query(
        """
        SELECT * FROM telemetry_samples
        WHERE nodeNum = :nodeNum
        ORDER BY timestampMs DESC, id DESC
        LIMIT 1
        """
    )
    fun observeLatestTelemetrySample(nodeNum: Int): Flow<TelemetrySampleEntity?>

    @Query(
        """
        SELECT
            nodeNum,
            COUNT(*) AS sampleCount,
            AVG(temperatureCelsius) AS avgTempC,
            AVG(relativeHumidity) AS avgHumidity,
            AVG(barometricPressure) AS avgPressure,
            AVG(batteryLevel) AS avgBattery,
            AVG(voltage) AS avgVoltage,
            AVG(channelUtilization) AS avgChannelUtilPct,
            AVG(airUtilTx) AS avgAirUtilTxPct,
            AVG(rxSnr) AS avgSnr,
            AVG(envVoltage) AS avgEnvVoltage,
            AVG(envCurrent) AS avgEnvCurrentMa,
            AVG(noiseFloorDbm) AS avgNoiseFloorDbm
        FROM telemetry_samples
        WHERE timestampMs >= :sinceMs
        GROUP BY nodeNum
        """
    )
    fun observeAllNodeAverages(sinceMs: Long = 0L): Flow<List<NodeMultiSampleAverages>>

    @Query(
        """
        SELECT
            nodeNum,
            COUNT(*) AS sampleCount,
            AVG(temperatureCelsius) AS avgTempC,
            AVG(relativeHumidity) AS avgHumidity,
            AVG(barometricPressure) AS avgPressure,
            AVG(batteryLevel) AS avgBattery,
            AVG(voltage) AS avgVoltage,
            AVG(channelUtilization) AS avgChannelUtilPct,
            AVG(airUtilTx) AS avgAirUtilTxPct,
            AVG(rxSnr) AS avgSnr,
            AVG(envVoltage) AS avgEnvVoltage,
            AVG(envCurrent) AS avgEnvCurrentMa,
            AVG(noiseFloorDbm) AS avgNoiseFloorDbm
        FROM telemetry_samples
        WHERE nodeNum = :nodeNum AND timestampMs >= :sinceMs
        GROUP BY nodeNum
        """
    )
    fun observeNodeAveragesSince(nodeNum: Int, sinceMs: Long): Flow<NodeMultiSampleAverages?>

    @Query(
        """
        SELECT DISTINCT nodeNum FROM telemetry_samples
        UNION
        SELECT DISTINCT nodeNum FROM gps_track_points
        """
    )
    fun observeRecordedNodeNums(): Flow<List<Int>>

    @Query(
        """
        WITH latest_per_node AS (
            SELECT
                s.nodeNum AS nodeNum,
                COALESCE(MAX(p.shortName), '') AS shortName,
                COALESCE(MAX(p.longName), '') AS longName,
                COALESCE(MAX(p.isFavorite), 0) AS isFavorite,
                MAX(s.timestampMs) AS lastTelemetryTimestampMs,
                (
                    SELECT t.temperatureCelsius FROM telemetry_samples t
                    WHERE t.nodeNum = s.nodeNum AND t.temperatureCelsius IS NOT NULL
                    ORDER BY t.timestampMs DESC, t.id DESC LIMIT 1
                ) AS latestTempCelsius,
                (
                    SELECT t.relativeHumidity FROM telemetry_samples t
                    WHERE t.nodeNum = s.nodeNum AND t.relativeHumidity IS NOT NULL
                    ORDER BY t.timestampMs DESC, t.id DESC LIMIT 1
                ) AS latestHumidityPercent,
                (
                    SELECT t.barometricPressure FROM telemetry_samples t
                    WHERE t.nodeNum = s.nodeNum AND t.barometricPressure IS NOT NULL
                    ORDER BY t.timestampMs DESC, t.id DESC LIMIT 1
                ) AS latestPressureHpa,
                (
                    SELECT t.id FROM telemetry_samples t
                    WHERE t.nodeNum = s.nodeNum AND t.barometricPressure IS NOT NULL
                    ORDER BY t.timestampMs DESC, t.id DESC LIMIT 1
                ) AS latestPressureSampleId,
                (
                    SELECT t.timestampMs FROM telemetry_samples t
                    WHERE t.nodeNum = s.nodeNum AND t.barometricPressure IS NOT NULL
                    ORDER BY t.timestampMs DESC, t.id DESC LIMIT 1
                ) AS latestPressureTimestampMs,
                (
                    SELECT t.voltage FROM telemetry_samples t
                    WHERE t.nodeNum = s.nodeNum AND t.voltage IS NOT NULL
                    ORDER BY t.timestampMs DESC, t.id DESC LIMIT 1
                ) AS latestVoltage,
                (
                    SELECT t.batteryLevel FROM telemetry_samples t
                    WHERE t.nodeNum = s.nodeNum AND t.batteryLevel IS NOT NULL
                    ORDER BY t.timestampMs DESC, t.id DESC LIMIT 1
                ) AS latestBatteryPercent,
                (
                    SELECT t.channelUtilization FROM telemetry_samples t
                    WHERE t.nodeNum = s.nodeNum AND t.channelUtilization IS NOT NULL
                    ORDER BY t.timestampMs DESC, t.id DESC LIMIT 1
                ) AS latestChannelUtilPct,
                (
                    SELECT t.airUtilTx FROM telemetry_samples t
                    WHERE t.nodeNum = s.nodeNum AND t.airUtilTx IS NOT NULL
                    ORDER BY t.timestampMs DESC, t.id DESC LIMIT 1
                ) AS latestAirUtilTxPct
            FROM telemetry_samples s
            LEFT JOIN planned_nodes p
                ON (p.nodeNum IS NOT NULL AND (p.nodeNum & 4294967295) = (s.nodeNum & 4294967295))
            GROUP BY s.nodeNum
        )
        SELECT
            l.nodeNum AS nodeNum,
            l.shortName AS shortName,
            l.longName AS longName,
            l.latestTempCelsius AS latestTempCelsius,
            l.latestHumidityPercent AS latestHumidityPercent,
            l.latestPressureHpa AS latestPressureHpa,
            CASE
                WHEN l.latestPressureHpa IS NULL THEN NULL
                ELSE (
                    SELECT l.latestPressureHpa - AVG(p2.barometricPressure)
                    FROM telemetry_samples p2
                    WHERE p2.nodeNum = l.nodeNum
                      AND p2.barometricPressure IS NOT NULL
                      AND p2.id != l.latestPressureSampleId
                      AND p2.timestampMs >= (l.latestPressureTimestampMs - 10800000)
                      AND p2.timestampMs <= l.latestPressureTimestampMs
                )
            END AS pressureTrendDeltaHpa,
            l.latestVoltage AS latestVoltage,
            l.latestBatteryPercent AS latestBatteryPercent,
            l.lastTelemetryTimestampMs AS lastTelemetryTimestampMs,
            l.isFavorite AS isFavorite,
            l.latestChannelUtilPct AS latestChannelUtilPct,
            l.latestAirUtilTxPct AS latestAirUtilTxPct
        FROM latest_per_node l
        ORDER BY l.lastTelemetryTimestampMs DESC
        """
    )
    fun observeWeatherNetworkOverview(): Flow<List<NodeWeatherOverviewRow>>

    @Query(
        """
        SELECT
            nodeNum,
            MAX(channelUtilization) AS maxChannelUtilPct,
            MAX(airUtilTx) AS maxAirUtilTxPct,
            MAX(timestampMs) AS latestTimestampMs
        FROM telemetry_samples
        WHERE timestampMs >= :sinceMs
          AND (channelUtilization IS NOT NULL OR airUtilTx IS NOT NULL)
        GROUP BY nodeNum
        """
    )
    fun observeNodeChUtilPeaksSince(sinceMs: Long): Flow<List<NodeChUtilPeakRow>>

    @Query(
        """
        SELECT
            nodeNum,
            MAX(channelUtilization) AS maxChannelUtilPct,
            MAX(airUtilTx) AS maxAirUtilTxPct,
            MAX(timestampMs) AS latestTimestampMs
        FROM telemetry_samples
        WHERE timestampMs >= :sinceMs
          AND (channelUtilization IS NOT NULL OR airUtilTx IS NOT NULL)
        GROUP BY nodeNum
        """
    )
    suspend fun getNodeChUtilPeaksSince(sinceMs: Long): List<NodeChUtilPeakRow>

    @Query("SELECT MAX(timestampMs) FROM telemetry_samples WHERE nodeNum = :nodeNum")
    suspend fun getLatestTelemetryTimestamp(nodeNum: Int): Long?

    @Query(
        """
        SELECT nodeNum, timestampMs, voltage
        FROM telemetry_samples
        WHERE voltage IS NOT NULL AND timestampMs >= :sinceMs
        ORDER BY nodeNum ASC, timestampMs ASC, id ASC
        """
    )
    fun observeVoltageSamplesSince(sinceMs: Long): Flow<List<NodeVoltageSampleRow>>

    @Query(
        """
        SELECT nodeNumMasked, MAX(ts) AS lastHeardMs
        FROM (
            SELECT
                (nodeNum & 4294967295) AS nodeNumMasked,
                CASE
                    WHEN lastHeardTimestampMs < 10000000000 THEN lastHeardTimestampMs * 1000
                    ELSE lastHeardTimestampMs
                END AS ts
            FROM planned_nodes
            WHERE nodeNum IS NOT NULL AND lastHeardTimestampMs IS NOT NULL AND lastHeardTimestampMs > 0
            UNION ALL
            SELECT (nodeNum & 4294967295) AS nodeNumMasked, timestampMs AS ts
            FROM telemetry_samples
            WHERE timestampMs > 0
            UNION ALL
            SELECT (nodeNum & 4294967295) AS nodeNumMasked, timestampMs AS ts
            FROM gps_track_points
            WHERE timestampMs > 0
        )
        GROUP BY nodeNumMasked
        """
    )
    fun observeLatestNodeHeardTimestamps(): Flow<List<NodeLastHeardRow>>

    @Query("SELECT * FROM gps_track_points WHERE nodeNum = :nodeNum ORDER BY fixTimestampSec DESC, receivedAtMs DESC, id DESC LIMIT 1")
    suspend fun getLastGpsTrackPoint(nodeNum: Int): GpsTrackPointEntity?

    @Query("SELECT * FROM gps_track_points WHERE nodeNum = :nodeNum AND sourceType = :sourceType ORDER BY fixTimestampSec DESC, receivedAtMs DESC, id DESC LIMIT 1")
    suspend fun getLastGpsTrackPointBySource(nodeNum: Int, sourceType: String): GpsTrackPointEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTelemetrySample(sample: TelemetrySampleEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTelemetrySamples(samples: List<TelemetrySampleEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNeighborLinkSamples(samples: List<NeighborLinkSampleEntity>)

    @Query(
        """
        SELECT * FROM neighbor_link_samples
        WHERE fromNodeNum = :fromNodeNum AND timestampMs >= :sinceMs
        ORDER BY timestampMs ASC
        """
    )
    suspend fun getNeighborLinkSamplesOnce(fromNodeNum: Int, sinceMs: Long): List<NeighborLinkSampleEntity>

    @Query(
        """
        SELECT MAX(timestampMs) FROM neighbor_link_samples
        WHERE fromNodeNum = :fromNodeNum AND toNodeNum = :toNodeNum
        """
    )
    suspend fun getLatestNeighborLinkTimestamp(fromNodeNum: Int, toNodeNum: Int): Long?

    @Query(
        """
        SELECT nodeNum, batteryLevel, timestampMs FROM telemetry_samples
        WHERE timestampMs >= :sinceMs AND batteryLevel IS NOT NULL
        ORDER BY nodeNum ASC, timestampMs ASC
        """
    )
    suspend fun getBatterySparklineRows(sinceMs: Long): List<BatterySparklineRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGpsTrackPoint(point: GpsTrackPointEntity): Long

    @Query("DELETE FROM telemetry_samples WHERE nodeNum = :nodeNum")
    suspend fun deleteTelemetryForNode(nodeNum: Int)

    @Query("DELETE FROM gps_track_points WHERE nodeNum = :nodeNum")
    suspend fun deleteGpsTrackForNode(nodeNum: Int)

    @Query("DELETE FROM telemetry_samples")
    suspend fun deleteAllTelemetrySamples()

    @Query("DELETE FROM gps_track_points")
    suspend fun deleteAllGpsTrackPoints()
}

class TelemetryHistoryRepository(
    private val dao: TelemetryHistoryDao,
    private val nowProvider: () -> Long = System::currentTimeMillis
) {
    private val writeMutex = Mutex()
    private val breadcrumbTracker = TravelBreadcrumbTracker()

    suspend fun recordTelemetryUpdates(updates: List<LiveTelemetryUpdate>) {
        if (updates.isEmpty()) return
        writeMutex.withLock {
            updates.forEach { upd ->
                val rawNodeNum = upd.nodeNum
                    ?: upd.nodeId.trim().removePrefix("!").toLongOrNull(16)
                    ?: return@forEach
                if (rawNodeNum == 0L || rawNodeNum == 0xFFFFFFFFL) return@forEach
                val nodeNumInt = rawNodeNum.toInt()
                val nowMs = nowProvider()

                val hasNoiseFloor = upd.noiseFloorDbm?.takeIf { it != 0 } != null
                val power = upd.powerMetrics
                val hasMetrics = upd.batteryLevel != null ||
                    upd.voltage != null ||
                    upd.channelUtilization != null ||
                    upd.airUtilTx != null ||
                    upd.uptimeSeconds != null ||
                    upd.temperature != null ||
                    upd.relativeHumidity != null ||
                    upd.barometricPressure != null ||
                    upd.envVoltage != null ||
                    upd.envCurrent != null ||
                    upd.iaq != null ||
                    upd.lux != null ||
                    upd.windDirection != null ||
                    upd.windSpeed != null ||
                    upd.snr != null ||
                    upd.rssi != null ||
                    hasNoiseFloor ||
                    power?.hasAnyChannel == true

                if (hasMetrics) {
                    val lastTs = dao.getLatestTelemetryTimestamp(nodeNumInt)
                    if (hasNoiseFloor || lastTs == null || (nowMs - lastTs) >= TELEMETRY_THROTTLE_MS) {
                        dao.insertTelemetrySample(
                            TelemetrySampleEntity(
                                nodeNum = nodeNumInt,
                                timestampMs = nowMs,
                                batteryLevel = upd.batteryLevel,
                                voltage = upd.voltage?.toFloat(),
                                channelUtilization = upd.channelUtilization?.toFloat()?.takeIf { it.isFinite() && it >= 0f }?.coerceIn(0f, 100f),
                                airUtilTx = upd.airUtilTx?.toFloat()?.takeIf { it.isFinite() && it >= 0f }?.coerceIn(0f, 100f),
                                uptimeSeconds = upd.uptimeSeconds,
                                temperatureCelsius = upd.temperature?.toFloat(),
                                relativeHumidity = upd.relativeHumidity?.toFloat(),
                                barometricPressure = upd.barometricPressure?.toFloat(),
                                envVoltage = upd.envVoltage?.toFloat(),
                                envCurrent = upd.envCurrent?.toFloat(),
                                iaq = upd.iaq,
                                lux = upd.lux?.toFloat(),
                                windDirection = upd.windDirection,
                                windSpeed = upd.windSpeed?.toFloat(),
                                rxSnr = upd.snr?.toFloat(),
                                rxRssi = upd.rssi,
                                noiseFloorDbm = upd.noiseFloorDbm?.takeIf { it != 0 }?.toFloat(),
                                powerCh1Voltage = power?.ch1Voltage,
                                powerCh1CurrentMa = power?.ch1CurrentMa,
                                powerCh2Voltage = power?.ch2Voltage,
                                powerCh2CurrentMa = power?.ch2CurrentMa,
                                powerCh3Voltage = power?.ch3Voltage,
                                powerCh3CurrentMa = power?.ch3CurrentMa
                            )
                        )
                    }
                }

                val neighborSamples = upd.neighborLinks.orEmpty().mapNotNull { link ->
                    val toNum = (link.neighborNum
                        ?: link.neighborId.trim().removePrefix("!").toLongOrNull(16))?.toInt()
                        ?: return@mapNotNull null
                    if (toNum == 0 || toNum == -1 || toNum == nodeNumInt) return@mapNotNull null
                    if (!link.snrDb.isFinite()) return@mapNotNull null
                    val lastTs = dao.getLatestNeighborLinkTimestamp(nodeNumInt, toNum)
                    if (lastTs != null && (nowMs - lastTs) < TELEMETRY_THROTTLE_MS) return@mapNotNull null
                    NeighborLinkSampleEntity(
                        fromNodeNum = nodeNumInt,
                        toNodeNum = toNum,
                        snrDb = link.snrDb.toFloat(),
                        timestampMs = PlannedNodeEntity.normalizeTimestampMs(link.lastRxTime) ?: nowMs
                    )
                }
                if (neighborSamples.isNotEmpty()) {
                    dao.insertNeighborLinkSamples(neighborSamples)
                }

                val lat = upd.latitude
                val lon = upd.longitude
                if (TravelBreadcrumbTracker.isValidNonZeroCoordinate(lat, lon)) {
                    val safeLat = lat!!
                    val safeLon = lon!!
                    val seededTail = dao.getLastGpsTrackPointBySource(
                        nodeNum = nodeNumInt,
                        sourceType = BreadcrumbSource.NODE_RF.storageValue
                    )
                    if (seededTail != null) {
                        breadcrumbTracker.seedConfirmedTail(
                            nodeNum = rawNodeNum,
                            sourceType = BreadcrumbSource.NODE_RF,
                            fixTimestampSec = seededTail.effectiveFixTimestampSec,
                            latitude = seededTail.latitude,
                            longitude = seededTail.longitude
                        )
                    }
                    val fixTsSec = TravelBreadcrumbTracker.normalizeFixTimestampSec(
                        rawFixTimestampSec = upd.fixTimestampSec ?: upd.lastHeard,
                        receivedAtMs = nowMs
                    )
                    val candidate = BreadcrumbFixCandidate(
                        nodeNum = rawNodeNum,
                        latitude = safeLat,
                        longitude = safeLon,
                        altitudeMeters = upd.altitude,
                        fixTimestampSec = fixTsSec,
                        receivedAtMs = nowMs,
                        sourceType = BreadcrumbSource.NODE_RF,
                        satsInView = upd.satsInView,
                        pdop = upd.pdop,
                        precisionBits = upd.precisionBits
                    )
                    val result = breadcrumbTracker.evaluateAndAccept(candidate)
                    result.acceptedFixes.forEach { accepted ->
                        val lastPoint = dao.getLastGpsTrackPointBySource(
                            nodeNum = nodeNumInt,
                            sourceType = BreadcrumbSource.NODE_RF.storageValue
                        )
                        val shouldInsertPoint = if (lastPoint == null) {
                            true
                        } else {
                            val movedMeters = MeshGeoUtils.haversineKm(
                                lastPoint.latitude,
                                lastPoint.longitude,
                                accepted.latitude,
                                accepted.longitude
                            ) * 1000.0
                            val elapsedReceivedMs = accepted.receivedAtMs - lastPoint.effectiveReceivedAtMs
                            val elapsedFixMs = (accepted.fixTimestampSec - lastPoint.effectiveFixTimestampSec) * 1000L
                            movedMeters >= GPS_DISTANCE_THRESHOLD_METERS ||
                                elapsedReceivedMs >= GPS_DWELL_INTERVAL_MS ||
                                elapsedFixMs >= GPS_DWELL_INTERVAL_MS
                        }
                        if (shouldInsertPoint) {
                            dao.insertGpsTrackPoint(
                                GpsTrackPointEntity(
                                    nodeNum = nodeNumInt,
                                    timestampMs = accepted.receivedAtMs,
                                    latitude = accepted.latitude,
                                    longitude = accepted.longitude,
                                    altitudeMeters = accepted.altitudeMeters,
                                    rxSnr = upd.snr?.toFloat(),
                                    rxRssi = upd.rssi,
                                    fixTimestampSec = accepted.fixTimestampSec,
                                    receivedAtMs = accepted.receivedAtMs,
                                    sourceType = BreadcrumbSource.NODE_RF.storageValue,
                                    satsInView = accepted.satsInView,
                                    pdop = accepted.pdop,
                                    precisionBits = accepted.precisionBits
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    fun observeTelemetrySamples(nodeNum: Int, timeframe: TelemetryTimeframe): Flow<List<TelemetrySampleEntity>> {
        val sinceMs = timeframe.sinceTimestampMs(nowProvider())
        return dao.observeTelemetrySamples(nodeNum, sinceMs)
    }

    fun observeAllTelemetrySamplesDesc(nodeNum: Int): Flow<List<TelemetrySampleEntity>> =
        dao.observeAllTelemetrySamplesDesc(nodeNum)

    fun observeGpsTrackPoints(nodeNum: Int, timeframe: TelemetryTimeframe): Flow<List<GpsTrackPointEntity>> {
        val sinceMs = timeframe.sinceTimestampMs(nowProvider())
        return dao.observeGpsTrackPoints(nodeNum, sinceMs)
    }

    fun observeGpsTrackPointsBySource(
        nodeNum: Int,
        sourceType: BreadcrumbSource,
        timeframe: TelemetryTimeframe
    ): Flow<List<GpsTrackPointEntity>> {
        val sinceMs = timeframe.sinceTimestampMs(nowProvider())
        return dao.observeGpsTrackPointsBySource(nodeNum, sourceType.storageValue, sinceMs)
    }

    fun observeAggregateStats(nodeNum: Int, timeframe: TelemetryTimeframe): Flow<TelemetryAggregateStats?> {
        val sinceMs = timeframe.sinceTimestampMs(nowProvider())
        return dao.observeAggregateStats(nodeNum, sinceMs)
    }

    fun observeRecordedNodeNums(): Flow<List<Int>> = dao.observeRecordedNodeNums()

    fun observeLatestHeardTimestampsMs(): Flow<Map<Int, Long>> {
        return dao.observeLatestNodeHeardTimestamps().map { rows ->
            buildMap(rows.size) {
                rows.forEach { row ->
                    val nodeNumInt = row.nodeNumMasked.toInt()
                    if (nodeNumInt == 0 || nodeNumInt == -1) return@forEach
                    val normalized = PlannedNodeEntity.normalizeTimestampMs(row.lastHeardMs) ?: 0L
                    if (normalized > 0L) {
                        val existing = this[nodeNumInt] ?: 0L
                        if (normalized > existing) {
                            this[nodeNumInt] = normalized
                        }
                    }
                }
            }
        }
    }

    fun observeWeatherNetworkOverview(): Flow<List<NodeWeatherOverviewRow>> {
        return dao.observeWeatherNetworkOverview().map { rows ->
            rows.map { row ->
                val unsigned = MeshtasticBleParser.unsignedNodeNum(row.nodeNum)
                val hex = MeshtasticBleParser.formatNodeId(unsigned)
                val suffix = hex.removePrefix("!").takeLast(4).uppercase(Locale.US)
                row.copy(
                    shortName = row.shortName.trim().ifBlank { suffix },
                    longName = row.longName.trim().ifBlank { "Node $suffix" }
                )
            }
        }
    }

    fun observeNodeChUtilPeaksLastHour(): Flow<Map<Int, NodeChUtilPeakRow>> {
        val sinceMs = (nowProvider() - ONE_HOUR_MS).coerceAtLeast(0L)
        return dao.observeNodeChUtilPeaksSince(sinceMs).map { rows ->
            rows.associateBy { it.nodeNum }
        }
    }

    suspend fun getNodeChUtilPeaksLastHourOnce(): Map<Int, NodeChUtilPeakRow> {
        val sinceMs = (nowProvider() - ONE_HOUR_MS).coerceAtLeast(0L)
        return dao.getNodeChUtilPeaksSince(sinceMs).associateBy { it.nodeNum }
    }

    fun observeLatestTelemetrySample(nodeNum: Int): Flow<TelemetrySampleEntity?> =
        dao.observeLatestTelemetrySample(nodeNum)

    fun observeAllNodeAverages(sinceMs: Long = 0L): Flow<Map<Int, NodeMultiSampleAverages>> =
        dao.observeAllNodeAverages(sinceMs).map { rows ->
            rows.associateBy { it.nodeNum }
        }

    fun observeNodeChUtilAveragesLastHour(): Flow<Map<Int, NodeMultiSampleAverages>> {
        val sinceMs = (nowProvider() - ONE_HOUR_MS).coerceAtLeast(0L)
        return dao.observeAllNodeAverages(sinceMs).map { rows ->
            rows.associateBy { it.nodeNum }
        }
    }

    fun observeNode24hAverages(nodeNum: Int): Flow<NodeMultiSampleAverages?> {
        val sinceMs = (nowProvider() - 24L * ONE_HOUR_MS).coerceAtLeast(0L)
        return dao.observeNodeAveragesSince(nodeNum, sinceMs)
    }

    fun observeVoltageHistoryLast6h(): Flow<Map<Int, List<NodeVoltageSampleRow>>> {
        val sinceMs = (nowProvider() - 6L * ONE_HOUR_MS).coerceAtLeast(0L)
        return dao.observeVoltageSamplesSince(sinceMs).map { rows ->
            rows.groupBy { it.nodeNum }
        }
    }

    suspend fun getNeighborLinkSamplesOnce(fromNodeNum: Int, timeframe: TelemetryTimeframe): List<NeighborLinkSampleEntity> {
        return dao.getNeighborLinkSamplesOnce(fromNodeNum, timeframe.sinceTimestampMs())
    }

    suspend fun getBatterySparklines(timeframe: TelemetryTimeframe = TelemetryTimeframe.H24): Map<Int, List<Float>> {
        return dao.getBatterySparklineRows(timeframe.sinceTimestampMs())
            .groupBy { it.nodeNum }
            .mapValues { (_, rows) ->
                val values = rows.map { it.batteryLevel.toFloat() }
                TelemetrySeriesDownsampler.downsample(
                    values.mapIndexed { index, value -> TimedTelemetryPoint(index.toLong(), value) },
                    maxPoints = 24
                ).map { it.value }
            }
    }

    suspend fun getTelemetrySamplesOnce(nodeNum: Int, timeframe: TelemetryTimeframe): List<TelemetrySampleEntity> {
        return dao.getTelemetrySamplesOnce(nodeNum, timeframe.sinceTimestampMs(nowProvider()))
    }

    suspend fun getGpsTrackPointsOnce(nodeNum: Int, timeframe: TelemetryTimeframe): List<GpsTrackPointEntity> {
        return dao.getGpsTrackPointsOnce(nodeNum, timeframe.sinceTimestampMs(nowProvider()))
    }

    suspend fun getGpsTrackPointsBySourceOnce(
        nodeNum: Int,
        sourceType: BreadcrumbSource,
        timeframe: TelemetryTimeframe
    ): List<GpsTrackPointEntity> {
        return dao.getGpsTrackPointsBySourceOnce(
            nodeNum = nodeNum,
            sourceType = sourceType.storageValue,
            sinceMs = timeframe.sinceTimestampMs(nowProvider())
        )
    }

    suspend fun deleteHistoryForNode(nodeNum: Int) {
        writeMutex.withLock {
            dao.deleteTelemetryForNode(nodeNum)
            dao.deleteGpsTrackForNode(nodeNum)
            breadcrumbTracker.resetNode(nodeNum.toLong())
        }
    }

    suspend fun recordDriveTestPoint(
        nodeNum: Int,
        point: SurveyTrailPoint,
        sourceType: BreadcrumbSource = point.sourceType,
        enforcePhoneAccuracy: Boolean = false
    ): Boolean {
        if (nodeNum == 0 || nodeNum == -1) return false
        if (!TravelBreadcrumbTracker.isValidNonZeroCoordinate(point.latitude, point.longitude)) return false
        if (enforcePhoneAccuracy && sourceType == BreadcrumbSource.PHONE_GPS) {
            val acc = point.accuracyMeters
            if (acc == null || !acc.isFinite() || acc < 0f || acc > TravelBreadcrumbTracker.MAX_PHONE_ACCURACY_METERS) {
                return false
            }
        }
        return writeMutex.withLock {
            val seededTail = dao.getLastGpsTrackPointBySource(nodeNum, sourceType.storageValue)
            if (seededTail != null) {
                breadcrumbTracker.seedConfirmedTail(
                    nodeNum = nodeNum.toLong() and 0xFFFFFFFFL,
                    sourceType = sourceType,
                    fixTimestampSec = seededTail.effectiveFixTimestampSec,
                    latitude = seededTail.latitude,
                    longitude = seededTail.longitude
                )
            }
            val effectiveFixTsSec = TravelBreadcrumbTracker.normalizeFixTimestampSec(
                rawFixTimestampSec = point.fixTimestampSec,
                receivedAtMs = point.timestampMs
            )
            // When enforcePhoneAccuracy is false (legacy test builders), still reject explicit > 30m fixes
            // while allowing unpopulated null accuracy. Live LocationListener fixes set enforcePhoneAccuracy = true.
            val evaluationAccuracy = if (sourceType == BreadcrumbSource.PHONE_GPS && !enforcePhoneAccuracy && point.accuracyMeters == null) {
                5.0f
            } else {
                point.accuracyMeters
            }
            val candidate = BreadcrumbFixCandidate(
                nodeNum = nodeNum.toLong() and 0xFFFFFFFFL,
                latitude = point.latitude,
                longitude = point.longitude,
                altitudeMeters = point.altitudeMeters,
                fixTimestampSec = effectiveFixTsSec,
                receivedAtMs = point.timestampMs,
                sourceType = sourceType,
                accuracyMeters = evaluationAccuracy
            )
            val result = breadcrumbTracker.evaluateAndAccept(candidate)
            if (result.acceptedFixes.isEmpty()) return@withLock false

            var anyInserted = false
            result.acceptedFixes.forEachIndexed { idx, accepted ->
                val lastPoint = dao.getLastGpsTrackPointBySource(nodeNum, sourceType.storageValue)
                val shouldInsert = if (lastPoint == null) {
                    true
                } else {
                    val movedMeters = MeshGeoUtils.haversineKm(
                        lastPoint.latitude,
                        lastPoint.longitude,
                        accepted.latitude,
                        accepted.longitude
                    ) * 1000.0
                    val elapsedMs = maxOf(
                        accepted.receivedAtMs - lastPoint.effectiveReceivedAtMs,
                        (accepted.fixTimestampSec - lastPoint.effectiveFixTimestampSec) * 1000L
                    )
                    movedMeters >= DRIVE_TEST_DISTANCE_THRESHOLD_METERS || elapsedMs >= DRIVE_TEST_INTERVAL_MS
                }
                if (shouldInsert) {
                    val isLast = idx == result.acceptedFixes.lastIndex
                    dao.insertGpsTrackPoint(
                        GpsTrackPointEntity(
                            nodeNum = nodeNum,
                            timestampMs = accepted.receivedAtMs,
                            latitude = accepted.latitude,
                            longitude = accepted.longitude,
                            altitudeMeters = accepted.altitudeMeters,
                            rxSnr = if (isLast) point.snrDb?.toFloat() else null,
                            rxRssi = if (isLast) point.rssiDbm else null,
                            fromNodeName = if (isLast) point.fromNodeName else null,
                            elapsedSinceLastPacketMs = if (isLast) point.elapsedSinceLastPacketMs else null,
                            rangeTestPdrPct = if (isLast) point.rangeTestPdrPct else null,
                            fixTimestampSec = accepted.fixTimestampSec,
                            receivedAtMs = accepted.receivedAtMs,
                            sourceType = sourceType.storageValue,
                            accuracyMeters = if (isLast) point.accuracyMeters else accepted.accuracyMeters
                        )
                    )
                    anyInserted = true
                }
            }
            anyInserted
        }
    }

    suspend fun clearDriveTestTrack(nodeNum: Int? = null) {
        writeMutex.withLock {
            if (nodeNum != null && nodeNum != 0 && nodeNum != -1) {
                dao.deleteGpsTrackForNode(nodeNum)
                breadcrumbTracker.resetNode(nodeNum.toLong())
            } else {
                dao.deleteAllGpsTrackPoints()
                breadcrumbTracker.resetAll()
            }
        }
    }

    companion object {
        const val TELEMETRY_THROTTLE_MS = 30_000L
        const val GPS_DISTANCE_THRESHOLD_METERS = 10.0
        const val GPS_DWELL_INTERVAL_MS = 60_000L
        const val DRIVE_TEST_DISTANCE_THRESHOLD_METERS = 25.0
        const val DRIVE_TEST_INTERVAL_MS = 5_000L
        const val ONE_HOUR_MS = 3_600_000L

        private val isoFormatter = DateTimeFormatter.ISO_OFFSET_DATE_TIME
            .withZone(ZoneId.systemDefault())

        internal fun isValidNonZeroCoordinate(lat: Double?, lon: Double?): Boolean {
            if (lat == null || lon == null || !lat.isFinite() || !lon.isFinite()) return false
            if (lat !in -85.0..85.0 || lon !in -180.0..180.0) return false
            return abs(lat) > 1e-6 || abs(lon) > 1e-6
        }

        fun buildCsvExport(
            nodeLabel: String,
            nodeIdHex: String,
            samples: List<TelemetrySampleEntity>,
            gpsPoints: List<GpsTrackPointEntity>
        ): String = buildString {
            appendLine("# Mesh Horizon Telemetry & GPS History")
            appendLine("# Node: $nodeLabel ($nodeIdHex)")
            appendLine(
                "record_type,timestamp_iso,timestamp_ms,battery_pct,voltage_v,ch_util_pct,air_util_tx_pct,uptime_s,temperature_f,humidity_pct,pressure_hpa,env_voltage_v,env_current_ma,iaq,lux,wind_dir_deg,wind_speed_mps,rx_snr_db,rx_rssi_dbm,latitude,longitude,altitude_m,source_type,fix_timestamp_sec,noise_floor_dbm,power_ch1_v,power_ch1_ma,power_ch2_v,power_ch2_ma,power_ch3_v,power_ch3_ma"
            )
            samples.forEach { s ->
                val tsIso = isoFormatter.format(Instant.ofEpochMilli(s.timestampMs))
                val tempF = s.temperatureCelsius?.let {
                    String.format(Locale.US, "%.1f", TemperatureUtils.celsiusToFahrenheit(it))
                }.orEmpty()
                appendLine(
                    listOf(
                        "TELEMETRY",
                        tsIso,
                        s.timestampMs.toString(),
                        s.batteryLevel?.toString().orEmpty(),
                        s.voltage?.let { String.format(Locale.US, "%.2f", it) }.orEmpty(),
                        s.channelUtilization?.let { String.format(Locale.US, "%.1f", it) }.orEmpty(),
                        s.airUtilTx?.let { String.format(Locale.US, "%.1f", it) }.orEmpty(),
                        s.uptimeSeconds?.toString().orEmpty(),
                        tempF,
                        s.relativeHumidity?.let { String.format(Locale.US, "%.1f", it) }.orEmpty(),
                        s.barometricPressure?.let { String.format(Locale.US, "%.1f", it) }.orEmpty(),
                        s.envVoltage?.let { String.format(Locale.US, "%.2f", it) }.orEmpty(),
                        s.envCurrent?.let { String.format(Locale.US, "%.2f", it) }.orEmpty(),
                        s.iaq?.toString().orEmpty(),
                        s.lux?.let { String.format(Locale.US, "%.1f", it) }.orEmpty(),
                        s.windDirection?.toString().orEmpty(),
                        s.windSpeed?.let { String.format(Locale.US, "%.2f", it) }.orEmpty(),
                        s.rxSnr?.let { String.format(Locale.US, "%.1f", it) }.orEmpty(),
                        s.rxRssi?.toString().orEmpty(),
                        "",
                        "",
                        "",
                        "",
                        "",
                        s.noiseFloorDbm?.let { String.format(Locale.US, "%.1f", it) }.orEmpty(),
                        s.powerCh1Voltage?.let { String.format(Locale.US, "%.2f", it) }.orEmpty(),
                        s.powerCh1CurrentMa?.let { String.format(Locale.US, "%.1f", it) }.orEmpty(),
                        s.powerCh2Voltage?.let { String.format(Locale.US, "%.2f", it) }.orEmpty(),
                        s.powerCh2CurrentMa?.let { String.format(Locale.US, "%.1f", it) }.orEmpty(),
                        s.powerCh3Voltage?.let { String.format(Locale.US, "%.2f", it) }.orEmpty(),
                        s.powerCh3CurrentMa?.let { String.format(Locale.US, "%.1f", it) }.orEmpty()
                    ).joinToString(",")
                )
            }
            gpsPoints.forEach { p ->
                val tsIso = isoFormatter.format(Instant.ofEpochMilli(p.timestampMs))
                appendLine(
                    listOf(
                        "GPS",
                        tsIso,
                        p.timestampMs.toString(),
                        "", "", "", "", "", "", "", "", "", "", "", "", "", "",
                        p.rxSnr?.let { String.format(Locale.US, "%.1f", it) }.orEmpty(),
                        p.rxRssi?.toString().orEmpty(),
                        String.format(Locale.US, "%.6f", p.latitude),
                        String.format(Locale.US, "%.6f", p.longitude),
                        p.altitudeMeters?.toString().orEmpty(),
                        p.sourceType,
                        p.effectiveFixTimestampSec.toString(),
                        "",
                        "", "", "", "", "", ""
                    ).joinToString(",")
                )
            }
        }

        fun buildJsonExport(
            nodeLabel: String,
            nodeIdHex: String,
            timeframe: TelemetryTimeframe,
            samples: List<TelemetrySampleEntity>,
            gpsPoints: List<GpsTrackPointEntity>
        ): String {
            val root = JSONObject().apply {
                put("app", "Mesh Horizon")
                put("nodeName", nodeLabel)
                put("nodeId", nodeIdHex)
                put("timeframe", timeframe.label)
                put("temperatureUnit", "F")
                put("telemetrySamples", JSONArray().apply {
                    samples.forEach { s ->
                        put(JSONObject().apply {
                            put("timestampMs", s.timestampMs)
                            put("timestampIso", isoFormatter.format(Instant.ofEpochMilli(s.timestampMs)))
                            s.batteryLevel?.let { put("batteryLevel", it) }
                            s.voltage?.let { put("voltageV", it.toDouble()) }
                            s.channelUtilization?.let { put("channelUtilizationPct", it.toDouble()) }
                            s.airUtilTx?.let { put("airUtilTxPct", it.toDouble()) }
                            s.uptimeSeconds?.let { put("uptimeSeconds", it) }
                            s.temperatureCelsius?.let {
                                put("temperatureF", TemperatureUtils.celsiusToFahrenheit(it.toDouble()))
                            }
                            s.relativeHumidity?.let { put("relativeHumidityPct", it.toDouble()) }
                            s.barometricPressure?.let { put("barometricPressureHpa", it.toDouble()) }
                            s.envVoltage?.let { put("envVoltageV", it.toDouble()) }
                            s.envCurrent?.let { put("envCurrentMa", it.toDouble()) }
                            s.iaq?.let { put("iaq", it) }
                            s.lux?.let { put("lux", it.toDouble()) }
                            s.windDirection?.let { put("windDirectionDeg", it) }
                            s.windSpeed?.let { put("windSpeedMps", it.toDouble()) }
                            s.rxSnr?.let { put("rxSnrDb", it.toDouble()) }
                            s.rxRssi?.let { put("rxRssiDbm", it) }
                            s.noiseFloorDbm?.let { put("noiseFloorDbm", it.toDouble()) }
                            s.powerCh1Voltage?.let { put("powerCh1Voltage", it.toDouble()) }
                            s.powerCh1CurrentMa?.let { put("powerCh1CurrentMa", it.toDouble()) }
                            s.powerCh2Voltage?.let { put("powerCh2Voltage", it.toDouble()) }
                            s.powerCh2CurrentMa?.let { put("powerCh2CurrentMa", it.toDouble()) }
                            s.powerCh3Voltage?.let { put("powerCh3Voltage", it.toDouble()) }
                            s.powerCh3CurrentMa?.let { put("powerCh3CurrentMa", it.toDouble()) }
                        })
                    }
                })
                put("gpsTrackPoints", JSONArray().apply {
                    gpsPoints.forEach { p ->
                        put(JSONObject().apply {
                            put("timestampMs", p.timestampMs)
                            put("fixTimestampSec", p.effectiveFixTimestampSec)
                            put("receivedAtMs", p.effectiveReceivedAtMs)
                            put("sourceType", p.sourceType)
                            put("timestampIso", isoFormatter.format(Instant.ofEpochMilli(p.timestampMs)))
                            put("latitude", p.latitude)
                            put("longitude", p.longitude)
                            p.altitudeMeters?.let { put("altitudeMeters", it) }
                            p.accuracyMeters?.let { put("accuracyMeters", it.toDouble()) }
                            p.satsInView?.let { put("satsInView", it) }
                            p.pdop?.let { put("pdop", it) }
                            p.precisionBits?.let { put("precisionBits", it) }
                            p.rxSnr?.let { put("rxSnrDb", it.toDouble()) }
                            p.rxRssi?.let { put("rxRssiDbm", it) }
                            p.fromNodeName?.let { put("fromNodeName", it) }
                            p.elapsedSinceLastPacketMs?.let { put("elapsedSinceLastPacketMs", it) }
                            p.rangeTestPdrPct?.let { put("rangeTestPdrPct", it.toDouble()) }
                        })
                    }
                })
            }
            return root.toString(2)
        }

        fun mergeWeatherOverviewWithLiveSeed(
            persistedRows: List<NodeWeatherOverviewRow>,
            allNodes: List<MeshNode>,
            bleState: BleSyncUiState,
            nowMs: Long = System.currentTimeMillis()
        ): List<NodeWeatherOverviewRow> {
            val byNum = LinkedHashMap<Int, NodeWeatherOverviewRow>(persistedRows.size + allNodes.size + 1)
            persistedRows.forEach { row ->
                byNum[row.nodeNum] = row
            }

            fun mergeRow(
                nodeNumInt: Int,
                shortName: String,
                longName: String,
                tempC: Float?,
                humidityPct: Float?,
                pressureHpa: Float?,
                voltage: Float?,
                batteryPct: Int?,
                chUtilPct: Float?,
                airUtilTxPct: Float?,
                timestampMs: Long,
                isFavorite: Boolean
            ) {
                if (nodeNumInt == 0 || nodeNumInt == -1) return
                val hasAnyMetric = tempC != null ||
                    humidityPct != null ||
                    pressureHpa != null ||
                    voltage != null ||
                    batteryPct != null ||
                    chUtilPct != null ||
                    airUtilTxPct != null
                if (!hasAnyMetric) return

                val existing = byNum[nodeNumInt]
                if (existing == null) {
                    val unsigned = MeshtasticBleParser.unsignedNodeNum(nodeNumInt)
                    val hex = MeshtasticBleParser.formatNodeId(unsigned)
                    val suffix = hex.removePrefix("!").takeLast(4).uppercase(Locale.US)
                    byNum[nodeNumInt] = NodeWeatherOverviewRow(
                        nodeNum = nodeNumInt,
                        shortName = shortName.trim().ifBlank { suffix },
                        longName = longName.trim().ifBlank { "Node $suffix" },
                        latestTempCelsius = tempC,
                        latestHumidityPercent = humidityPct,
                        latestPressureHpa = pressureHpa,
                        pressureTrendDeltaHpa = null,
                        latestVoltage = voltage,
                        latestBatteryPercent = batteryPct,
                        lastTelemetryTimestampMs = timestampMs,
                        isFavorite = isFavorite,
                        latestChannelUtilPct = chUtilPct,
                        latestAirUtilTxPct = airUtilTxPct
                    )
                } else {
                    val liveIsFresher = timestampMs >= existing.lastTelemetryTimestampMs
                    byNum[nodeNumInt] = existing.copy(
                        shortName = existing.shortName.ifBlank { shortName },
                        longName = existing.longName.ifBlank { longName },
                        latestTempCelsius = if (liveIsFresher) (tempC ?: existing.latestTempCelsius) else (existing.latestTempCelsius ?: tempC),
                        latestHumidityPercent = if (liveIsFresher) (humidityPct ?: existing.latestHumidityPercent) else (existing.latestHumidityPercent ?: humidityPct),
                        latestPressureHpa = if (liveIsFresher) (pressureHpa ?: existing.latestPressureHpa) else (existing.latestPressureHpa ?: pressureHpa),
                        latestVoltage = if (liveIsFresher) (voltage ?: existing.latestVoltage) else (existing.latestVoltage ?: voltage),
                        latestBatteryPercent = if (liveIsFresher) (batteryPct ?: existing.latestBatteryPercent) else (existing.latestBatteryPercent ?: batteryPct),
                        lastTelemetryTimestampMs = maxOf(existing.lastTelemetryTimestampMs, timestampMs),
                        isFavorite = isFavorite,
                        latestChannelUtilPct = if (liveIsFresher) (chUtilPct ?: existing.latestChannelUtilPct) else (existing.latestChannelUtilPct ?: chUtilPct),
                        latestAirUtilTxPct = if (liveIsFresher) (airUtilTxPct ?: existing.latestAirUtilTxPct) else (existing.latestAirUtilTxPct ?: airUtilTxPct)
                    )
                }
            }

            allNodes.forEach { node ->
                val rawNum = node.num ?: node.id.trim().removePrefix("!").toLongOrNull(16) ?: return@forEach
                val nodeNumInt = rawNum.toInt()
                val tsMs = node.lastHeard?.let { lh ->
                    when {
                        lh <= 0L -> nowMs
                        lh > 100_000_000_000L -> lh
                        else -> lh * 1000L
                    }
                } ?: nowMs
                mergeRow(
                    nodeNumInt = nodeNumInt,
                    shortName = node.displayShortName,
                    longName = node.displayLongName,
                    tempC = node.environmentMetrics?.temperature?.toFloat(),
                    humidityPct = node.environmentMetrics?.relativeHumidity?.toFloat(),
                    pressureHpa = node.environmentMetrics?.barometricPressure?.toFloat(),
                    voltage = node.deviceMetrics?.voltage?.toFloat(),
                    batteryPct = node.deviceMetrics?.batteryLevel,
                    chUtilPct = node.deviceMetrics?.channelUtilization?.toFloat(),
                    airUtilTxPct = node.deviceMetrics?.airUtilTx?.toFloat(),
                    timestampMs = tsMs,
                    isFavorite = node.isFavorite
                )
            }

            val bleNodeNumLong = bleState.myNodeNum
            val hasBleTelemetry = bleState.localTempCelsius != null ||
                bleState.localHumidityPercent != null ||
                bleState.localPressureHpa != null ||
                bleState.localVoltage != null ||
                bleState.localBatteryPercent != null ||
                bleState.localChannelUtilPercent != null ||
                bleState.localAirUtilTxPercent != null
            if (bleNodeNumLong != null && hasBleTelemetry) {
                val bleNodeNumInt = bleNodeNumLong.toInt()
                val matchingNode = allNodes.firstOrNull {
                    (it.num ?: it.id.trim().removePrefix("!").toLongOrNull(16))?.toInt() == bleNodeNumInt
                }
                val bleTsMs = bleState.lastPacketEpochSeconds?.let { sec ->
                    when {
                        sec <= 0L -> nowMs
                        sec > 100_000_000_000L -> sec
                        else -> sec * 1000L
                    }
                } ?: nowMs
                val resolvedShort = matchingNode?.displayShortName
                    ?: bleState.connectedShortName?.takeIf { it.isNotBlank() }
                    ?: bleState.connectedDeviceName?.takeIf { it.isNotBlank() }?.take(4)
                    ?: ""
                val resolvedLong = matchingNode?.displayLongName
                    ?: bleState.connectedDeviceName?.takeIf { it.isNotBlank() }
                    ?: ""
                mergeRow(
                    nodeNumInt = bleNodeNumInt,
                    shortName = resolvedShort,
                    longName = resolvedLong,
                    tempC = bleState.localTempCelsius,
                    humidityPct = bleState.localHumidityPercent,
                    pressureHpa = bleState.localPressureHpa,
                    voltage = bleState.localVoltage,
                    batteryPct = bleState.localBatteryPercent,
                    chUtilPct = bleState.localChannelUtilPercent,
                    airUtilTxPct = bleState.localAirUtilTxPercent,
                    timestampMs = bleTsMs,
                    isFavorite = matchingNode?.isFavorite ?: byNum[bleNodeNumInt]?.isFavorite ?: false
                )
            }

            return byNum.values.sortedByDescending { it.lastTelemetryTimestampMs }
        }

        fun buildLiveFallbackSample(
            nodeNum: Int,
            allNodes: List<MeshNode>,
            bleState: BleSyncUiState,
            nowMs: Long = System.currentTimeMillis()
        ): TelemetrySampleEntity? {
            val matchingNode = allNodes.firstOrNull {
                (it.num ?: it.id.trim().removePrefix("!").toLongOrNull(16))?.toInt() == nodeNum
            }
            val isBleRadio = bleState.myNodeNum?.toInt() == nodeNum
            val tempC = (if (isBleRadio) bleState.localTempCelsius else null)
                ?: matchingNode?.environmentMetrics?.temperature?.toFloat()
            val humidity = (if (isBleRadio) bleState.localHumidityPercent else null)
                ?: matchingNode?.environmentMetrics?.relativeHumidity?.toFloat()
            val pressure = (if (isBleRadio) bleState.localPressureHpa else null)
                ?: matchingNode?.environmentMetrics?.barometricPressure?.toFloat()
            val voltage = (if (isBleRadio) bleState.localVoltage else null)
                ?: matchingNode?.deviceMetrics?.voltage?.toFloat()
            val battery = (if (isBleRadio) bleState.localBatteryPercent else null)
                ?: matchingNode?.deviceMetrics?.batteryLevel
            val lux = matchingNode?.environmentMetrics?.lux?.toFloat()
            val chUtil = (if (isBleRadio) bleState.localChannelUtilPercent else null)
                ?: matchingNode?.deviceMetrics?.channelUtilization?.toFloat()
            val airUtilTx = (if (isBleRadio) bleState.localAirUtilTxPercent else null)
                ?: matchingNode?.deviceMetrics?.airUtilTx?.toFloat()
            val uptime = matchingNode?.deviceMetrics?.uptimeSeconds
            val snr = matchingNode?.snr?.toFloat()
            val rssi = matchingNode?.rssi
            val noiseFloor = matchingNode?.latestNoiseFloorDbm?.takeIf { it != 0f }
                ?: (if (isBleRadio) bleState.currentNoiseFloorDbm?.toFloat()?.takeIf { it != 0f } else null)

            val hasAny = tempC != null ||
                humidity != null ||
                pressure != null ||
                voltage != null ||
                battery != null ||
                lux != null ||
                snr != null ||
                rssi != null ||
                noiseFloor != null ||
                chUtil != null ||
                airUtilTx != null
            if (!hasAny) return null

            val tsMs = matchingNode?.lastHeard?.let { lh ->
                when {
                    lh <= 0L -> nowMs
                    lh > 100_000_000_000L -> lh
                    else -> lh * 1000L
                }
            } ?: nowMs

            return TelemetrySampleEntity(
                id = 0L,
                nodeNum = nodeNum,
                timestampMs = tsMs,
                batteryLevel = battery,
                voltage = voltage,
                channelUtilization = chUtil,
                airUtilTx = airUtilTx,
                uptimeSeconds = uptime,
                temperatureCelsius = tempC,
                relativeHumidity = humidity,
                barometricPressure = pressure,
                envVoltage = matchingNode?.environmentMetrics?.voltage?.toFloat(),
                envCurrent = matchingNode?.environmentMetrics?.current?.toFloat(),
                iaq = matchingNode?.environmentMetrics?.iaq,
                lux = lux,
                windDirection = matchingNode?.environmentMetrics?.windDirection,
                windSpeed = matchingNode?.environmentMetrics?.windSpeed?.toFloat(),
                rxSnr = snr,
                rxRssi = rssi,
                noiseFloorDbm = noiseFloor
            )
        }

        fun resolveEffectiveLastHeardMap(
            persistedMaxByNodeNum: Map<Int, Long>,
            allNodes: List<MeshNode>,
            bleState: BleSyncUiState,
            bleLiveLastHeardMs: Map<Int, Long> = emptyMap(),
            packetFirehose: List<LivePacketEvent> = emptyList()
        ): Map<Int, Long> {
            val result = LinkedHashMap<Int, Long>(
                persistedMaxByNodeNum.size + allNodes.size + bleLiveLastHeardMs.size + 4
            )
            fun record(nodeNumInt: Int, rawTs: Long?) {
                if (nodeNumInt == 0 || nodeNumInt == -1) return
                val tsMs = PlannedNodeEntity.normalizeTimestampMs(rawTs) ?: return
                val existing = result[nodeNumInt] ?: 0L
                if (tsMs > existing) {
                    result[nodeNumInt] = tsMs
                }
            }

            persistedMaxByNodeNum.forEach { (num, ts) -> record(num, ts) }
            allNodes.forEach { node ->
                val rawNum = node.num ?: node.id.trim().removePrefix("!").toLongOrNull(16) ?: return@forEach
                record(rawNum.toInt(), node.lastHeard)
            }
            bleLiveLastHeardMs.forEach { (num, ts) -> record(num, ts) }
            packetFirehose.forEach { evt -> record(evt.fromNodeNum, evt.timestampMs) }
            bleState.myNodeNum?.let { myNum ->
                record(myNum.toInt(), bleState.lastPacketEpochSeconds)
            }
            return result
        }

        fun aggregateFromSingleSample(sample: TelemetrySampleEntity): TelemetryAggregateStats {
            val tempD = sample.temperatureCelsius?.toDouble()
            val humD = sample.relativeHumidity?.toDouble()
            val pressD = sample.barometricPressure?.toDouble()
            val luxD = sample.lux?.toDouble()
            val voltD = sample.voltage?.toDouble()
            val battD = sample.batteryLevel?.toDouble()
            val snrD = sample.rxSnr?.toDouble()
            return TelemetryAggregateStats(
                sampleCount = 1,
                avgTempC = tempD,
                minTempC = tempD,
                maxTempC = tempD,
                avgHumidity = humD,
                minHumidity = humD,
                maxHumidity = humD,
                avgPressure = pressD,
                minPressure = pressD,
                maxPressure = pressD,
                avgLux = luxD,
                minLux = luxD,
                maxLux = luxD,
                avgVoltage = voltD,
                minVoltage = voltD,
                maxVoltage = voltD,
                avgBattery = battD,
                minBattery = sample.batteryLevel,
                maxBattery = sample.batteryLevel,
                avgSnr = snrD,
                minSnr = snrD,
                maxSnr = snrD,
                avgChannelUtilPct = sample.channelUtilization,
                minChannelUtilPct = sample.channelUtilization,
                maxChannelUtilPct = sample.channelUtilization,
                avgAirUtilTxPct = sample.airUtilTx,
                maxAirUtilTxPct = sample.airUtilTx,
                minAirUtilTxPct = sample.airUtilTx,
                avgEnvVoltage = sample.envVoltage?.toDouble(),
                minEnvVoltage = sample.envVoltage?.toDouble(),
                maxEnvVoltage = sample.envVoltage?.toDouble(),
                avgEnvCurrent = sample.envCurrent?.toDouble(),
                minEnvCurrent = sample.envCurrent?.toDouble(),
                maxEnvCurrent = sample.envCurrent?.toDouble(),
                avgNoiseFloorDbm = sample.noiseFloorDbm?.toDouble(),
                minNoiseFloorDbm = sample.noiseFloorDbm?.toDouble(),
                maxNoiseFloorDbm = sample.noiseFloorDbm?.toDouble(),
                avgRssi = sample.rxRssi?.toDouble(),
                minRssi = sample.rxRssi,
                maxRssi = sample.rxRssi
            )
        }

        fun resolveNodeTelemetryUiState(
            nodeNum: Int?,
            timeframe: TelemetryTimeframe,
            activeMeshNode: MeshNode? = null,
            bleState: BleSyncUiState? = null,
            samples: List<TelemetrySampleEntity> = emptyList(),
            aggregateStats: TelemetryAggregateStats? = null,
            latestAllTimeSample: TelemetrySampleEntity? = null
        ): NodeTelemetryUiState {
            val isBleRadio = nodeNum != null && bleState?.myNodeNum?.toInt() == nodeNum
            val nodeHeardMs = PlannedNodeEntity.normalizeTimestampMs(activeMeshNode?.lastHeard) ?: 0L
            val nodeChUtilTsMs = activeMeshNode?.effectiveChUtilTimestampMs ?: nodeHeardMs
            val bleTsMs = PlannedNodeEntity.normalizeTimestampMs(bleState?.lastPacketEpochSeconds) ?: 0L
            val bleChUtilTsMs = bleState?.lastLocalChUtilTimestampMs ?: bleTsMs

            val orderedSamples = if (samples.size <= 1) samples else samples.sortedBy { it.timestampMs }
            val fallbackSamples = if (latestAllTimeSample != null) {
                (orderedSamples + latestAllTimeSample).distinctBy { "${it.id}_${it.timestampMs}" }.sortedBy { it.timestampMs }
            } else {
                orderedSamples
            }

            fun resolveLatest(
                liveValue: Float?,
                liveTimestampMs: Long,
                sampleSelector: (TelemetrySampleEntity) -> Float?
            ): Pair<Float?, Long> {
                val latestSample = fallbackSamples.lastOrNull { sampleSelector(it) != null }
                val sampleVal = latestSample?.let(sampleSelector)
                val sampleTs = latestSample?.timestampMs ?: 0L
                return when {
                    liveValue != null && (sampleVal == null || liveTimestampMs == 0L && sampleTs == 0L || liveTimestampMs >= sampleTs) -> {
                        liveValue to maxOf(liveTimestampMs, sampleTs)
                    }
                    sampleVal != null && liveValue != null && liveTimestampMs > 0L && sampleTs > 0L && (liveTimestampMs + 1_000L >= sampleTs) -> {
                        // Tolerate whole-second truncation on MeshNode.lastHeard when live packet arrived more recently than sample
                        if (liveValue != sampleVal) liveValue to maxOf(liveTimestampMs, sampleTs)
                        else sampleVal to maxOf(liveTimestampMs, sampleTs)
                    }
                    sampleVal != null -> sampleVal to sampleTs
                    liveValue != null -> liveValue to liveTimestampMs
                    else -> null to 0L
                }
            }

            fun buildSummary(
                liveValue: Float?,
                liveTimestampMs: Long,
                windowAvg: Float?,
                windowMin: Float?,
                windowMax: Float?,
                sampleSelector: (TelemetrySampleEntity) -> Float?
            ): MetricSummary {
                val (latestVal, latestTs) = resolveLatest(liveValue, liveTimestampMs, sampleSelector)
                val validWindowVals = if (orderedSamples.isNotEmpty()) {
                    orderedSamples.mapNotNull(sampleSelector).filter { it.isFinite() }
                } else emptyList()
                val effAvg = windowAvg ?: validWindowVals.takeIf { it.isNotEmpty() }?.average()?.toFloat()
                val effMin = windowMin ?: validWindowVals.minOrNull()
                val effMax = windowMax ?: validWindowVals.maxOrNull()
                return MetricSummary(
                    latestValue = latestVal,
                    latestTimestampMs = latestTs,
                    windowAvg = effAvg,
                    windowMin = effMin,
                    windowMax = effMax
                )
            }

            val envLiveTs = if (isBleRadio && (bleState?.localTempCelsius != null || bleState?.localHumidityPercent != null || bleState?.localPressureHpa != null)) {
                maxOf(bleTsMs, nodeHeardMs)
            } else nodeHeardMs

            val devLiveTs = if (isBleRadio && (bleState?.localBatteryPercent != null || bleState?.localVoltage != null)) {
                maxOf(bleTsMs, nodeHeardMs)
            } else nodeHeardMs

            val chLiveTs = if (isBleRadio && (bleState?.localChannelUtilPercent != null || bleState?.localAirUtilTxPercent != null)) {
                maxOf(bleChUtilTsMs, nodeChUtilTsMs)
            } else nodeChUtilTsMs

            val liveTempF = ((if (isBleRadio) bleState?.localTempCelsius else null)
                ?: activeMeshNode?.environmentMetrics?.temperature?.toFloat())
                ?.let { TemperatureUtils.celsiusToFahrenheit(it) }
            val liveHumidity = (if (isBleRadio) bleState?.localHumidityPercent else null)
                ?: activeMeshNode?.environmentMetrics?.relativeHumidity?.toFloat()
            val livePressure = (if (isBleRadio) bleState?.localPressureHpa else null)
                ?: activeMeshNode?.environmentMetrics?.barometricPressure?.toFloat()
            val liveBatt = ((if (isBleRadio) bleState?.localBatteryPercent else null)
                ?: activeMeshNode?.deviceMetrics?.batteryLevel)?.toFloat()
            val liveVolt = (if (isBleRadio) bleState?.localVoltage else null)
                ?: activeMeshNode?.deviceMetrics?.voltage?.toFloat()
            val liveChUtil = ((if (isBleRadio) bleState?.localChannelUtilPercent else null)
                ?: activeMeshNode?.deviceMetrics?.channelUtilization?.toFloat())
                ?.takeIf { it.isFinite() && it >= 0f }?.coerceIn(0f, 100f)
            val liveAirUtil = ((if (isBleRadio) bleState?.localAirUtilTxPercent else null)
                ?: activeMeshNode?.deviceMetrics?.airUtilTx?.toFloat())
                ?.takeIf { it.isFinite() && it >= 0f }?.coerceIn(0f, 100f)
            val liveSnr = activeMeshNode?.snr?.toFloat()
            val liveRssi = activeMeshNode?.rssi?.toFloat()
            val liveNoiseFloor = activeMeshNode?.latestNoiseFloorDbm?.takeIf { it != 0f }
                ?: (if (isBleRadio) bleState?.currentNoiseFloorDbm?.toFloat()?.takeIf { it != 0f } else null)
            val nfLiveTs = maxOf(
                activeMeshNode?.lastLocalStatsTimestampMs ?: 0L,
                if (isBleRadio && bleState?.currentNoiseFloorDbm != null) bleTsMs else 0L,
                nodeHeardMs
            )
            val liveLux = activeMeshNode?.environmentMetrics?.lux?.toFloat()
            val liveInaVolt = activeMeshNode?.powerMetrics?.ch1Voltage
                ?: activeMeshNode?.environmentMetrics?.voltage?.toFloat()
            val liveInaCurr = activeMeshNode?.powerMetrics?.ch1CurrentMa
                ?: activeMeshNode?.environmentMetrics?.current?.toFloat()

            return NodeTelemetryUiState(
                nodeNum = nodeNum,
                timeframe = timeframe,
                sampleCount = aggregateStats?.sampleCount ?: orderedSamples.size,
                temperatureF = buildSummary(
                    liveValue = liveTempF,
                    liveTimestampMs = envLiveTs,
                    windowAvg = aggregateStats?.avgTempC?.let { TemperatureUtils.celsiusToFahrenheit(it).toFloat() },
                    windowMin = aggregateStats?.minTempC?.let { TemperatureUtils.celsiusToFahrenheit(it).toFloat() },
                    windowMax = aggregateStats?.maxTempC?.let { TemperatureUtils.celsiusToFahrenheit(it).toFloat() },
                    sampleSelector = { s -> s.temperatureCelsius?.let { TemperatureUtils.celsiusToFahrenheit(it) } }
                ),
                batteryPct = buildSummary(
                    liveValue = liveBatt,
                    liveTimestampMs = devLiveTs,
                    windowAvg = aggregateStats?.avgBattery?.toFloat(),
                    windowMin = aggregateStats?.minBattery?.toFloat(),
                    windowMax = aggregateStats?.maxBattery?.toFloat(),
                    sampleSelector = { it.batteryLevel?.toFloat() }
                ),
                voltageV = buildSummary(
                    liveValue = liveVolt,
                    liveTimestampMs = devLiveTs,
                    windowAvg = aggregateStats?.avgVoltage?.toFloat(),
                    windowMin = aggregateStats?.minVoltage?.toFloat(),
                    windowMax = aggregateStats?.maxVoltage?.toFloat(),
                    sampleSelector = { it.voltage }
                ),
                snrDb = buildSummary(
                    liveValue = liveSnr,
                    liveTimestampMs = nodeHeardMs,
                    windowAvg = aggregateStats?.avgSnr?.toFloat(),
                    windowMin = aggregateStats?.minSnr?.toFloat(),
                    windowMax = aggregateStats?.maxSnr?.toFloat(),
                    sampleSelector = { it.rxSnr }
                ),
                chUtilPct = buildSummary(
                    liveValue = liveChUtil,
                    liveTimestampMs = chLiveTs,
                    windowAvg = aggregateStats?.avgChannelUtilPct,
                    windowMin = aggregateStats?.minChannelUtilPct,
                    windowMax = aggregateStats?.maxChannelUtilPct,
                    sampleSelector = { it.channelUtilization?.takeIf { v -> v.isFinite() && v >= 0f }?.coerceIn(0f, 100f) }
                ),
                airUtilTxPct = buildSummary(
                    liveValue = liveAirUtil,
                    liveTimestampMs = chLiveTs,
                    windowAvg = aggregateStats?.avgAirUtilTxPct,
                    windowMin = aggregateStats?.minAirUtilTxPct,
                    windowMax = aggregateStats?.maxAirUtilTxPct,
                    sampleSelector = { it.airUtilTx?.takeIf { v -> v.isFinite() && v >= 0f }?.coerceIn(0f, 100f) }
                ),
                humidityPct = buildSummary(
                    liveValue = liveHumidity,
                    liveTimestampMs = envLiveTs,
                    windowAvg = aggregateStats?.avgHumidity?.toFloat(),
                    windowMin = aggregateStats?.minHumidity?.toFloat(),
                    windowMax = aggregateStats?.maxHumidity?.toFloat(),
                    sampleSelector = { it.relativeHumidity }
                ),
                pressureHpa = buildSummary(
                    liveValue = livePressure,
                    liveTimestampMs = envLiveTs,
                    windowAvg = aggregateStats?.avgPressure?.toFloat(),
                    windowMin = aggregateStats?.minPressure?.toFloat(),
                    windowMax = aggregateStats?.maxPressure?.toFloat(),
                    sampleSelector = { it.barometricPressure }
                ),
                lux = buildSummary(
                    liveValue = liveLux,
                    liveTimestampMs = envLiveTs,
                    windowAvg = aggregateStats?.avgLux?.toFloat(),
                    windowMin = aggregateStats?.minLux?.toFloat(),
                    windowMax = aggregateStats?.maxLux?.toFloat(),
                    sampleSelector = { it.lux }
                ),
                ina219VoltageV = buildSummary(
                    liveValue = liveInaVolt,
                    liveTimestampMs = envLiveTs,
                    windowAvg = aggregateStats?.avgEnvVoltage?.toFloat(),
                    windowMin = aggregateStats?.minEnvVoltage?.toFloat(),
                    windowMax = aggregateStats?.maxEnvVoltage?.toFloat(),
                    sampleSelector = { it.envVoltage }
                ),
                ina219CurrentMa = buildSummary(
                    liveValue = liveInaCurr,
                    liveTimestampMs = envLiveTs,
                    windowAvg = aggregateStats?.avgEnvCurrent?.toFloat(),
                    windowMin = aggregateStats?.minEnvCurrent?.toFloat(),
                    windowMax = aggregateStats?.maxEnvCurrent?.toFloat(),
                    sampleSelector = { it.envCurrent }
                ),
                noiseFloorDbm = buildSummary(
                    liveValue = liveNoiseFloor,
                    liveTimestampMs = nfLiveTs,
                    windowAvg = aggregateStats?.avgNoiseFloorDbm?.toFloat(),
                    windowMin = aggregateStats?.minNoiseFloorDbm?.toFloat(),
                    windowMax = aggregateStats?.maxNoiseFloorDbm?.toFloat(),
                    sampleSelector = { it.noiseFloorDbm?.takeIf { v -> v.isFinite() && v != 0f } }
                ).let { summary ->
                    if (summary.windowAvg != null) summary
                    else summary.copy(windowAvg = activeMeshNode?.avgNoiseFloorDbm?.takeIf { it != 0f })
                },
                rssiDbm = buildSummary(
                    liveValue = liveRssi,
                    liveTimestampMs = nodeHeardMs,
                    windowAvg = aggregateStats?.avgRssi?.toFloat(),
                    windowMin = aggregateStats?.minRssi?.toFloat(),
                    windowMax = aggregateStats?.maxRssi?.toFloat(),
                    sampleSelector = { it.rxRssi?.toFloat() }
                )
            )
        }
    }
}
