package us.lemesh.nodedb.data

import us.lemesh.nodedb.network.LemReadApiParser
import java.time.Instant
import java.util.Locale
import kotlin.math.abs

enum class NodeMetricGroup(
    val id: String,
    val title: String
) {
    RF_LINK("rf", "RF Link"),
    POWER("power", "Power"),
    ENVIRONMENT("environment", "Environment"),
    AIRTIME("airtime", "Airtime");

    companion object {
        fun fromId(raw: String?): NodeMetricGroup =
            entries.firstOrNull { it.id == raw } ?: RF_LINK
    }
}

enum class MetricHealth(
    val label: String,
    val shapeCue: String
) {
    GOOD("Good", "●"),
    FAIR("Fair", "◆"),
    WEAK("Weak", "▲"),
    UNKNOWN("Unknown", "○");

    companion object {
        fun fromSignal(quality: SignalQuality): MetricHealth = when (quality) {
            SignalQuality.GOOD -> GOOD
            SignalQuality.FAIR -> FAIR
            SignalQuality.WEAK -> WEAK
            SignalQuality.UNKNOWN -> UNKNOWN
        }
    }
}

data class SeriesStats(
    val min: Float?,
    val avg: Float?,
    val max: Float?,
    val latest: Float?,
    val count: Int
) {
    companion object {
        fun from(values: List<Float>): SeriesStats {
            val finite = values.filter { it.isFinite() }
            if (finite.isEmpty()) return SeriesStats(null, null, null, null, 0)
            return SeriesStats(
                min = finite.minOrNull(),
                avg = finite.average().toFloat(),
                max = finite.maxOrNull(),
                latest = finite.last(),
                count = finite.size
            )
        }
    }
}

data class NodeMetricTileSnapshot(
    val group: NodeMetricGroup,
    val headline: String,
    val status: MetricHealth,
    val sparkline: List<Float>,
    val advancedDetail: String?
)

object NodeMetricSnapshots {
    fun tiles(
        node: MeshNode,
        samples: List<TelemetrySampleEntity>,
        showAdvancedDetails: Boolean
    ): List<NodeMetricTileSnapshot> = listOf(
        rfLink(node, samples, showAdvancedDetails),
        power(node, samples, showAdvancedDetails),
        environment(node, samples, showAdvancedDetails),
        airtime(node, samples, showAdvancedDetails)
    )

    fun rfLink(
        node: MeshNode,
        samples: List<TelemetrySampleEntity>,
        showAdvancedDetails: Boolean
    ): NodeMetricTileSnapshot {
        val snr = node.snr ?: samples.mapNotNull { it.rxSnr?.toDouble() }.lastOrNull()
        val quality = SignalQuality.fromSnr(snr)
        val spark = samples.mapNotNull { it.rxSnr }.ifEmpty {
            listOfNotNull(snr?.toFloat())
        }
        val advanced = if (showAdvancedDetails) {
            buildString {
                snr?.let { append(String.format(Locale.US, "SNR %.1f dB", it)) }
                node.rssi?.let {
                    if (isNotEmpty()) append("  ")
                    append("RSSI $it dBm")
                }
            }.ifBlank { null }
        } else null
        return NodeMetricTileSnapshot(
            group = NodeMetricGroup.RF_LINK,
            headline = quality.label,
            status = MetricHealth.fromSignal(quality),
            sparkline = spark,
            advancedDetail = advanced
        )
    }

    fun power(
        node: MeshNode,
        samples: List<TelemetrySampleEntity>,
        showAdvancedDetails: Boolean
    ): NodeMetricTileSnapshot {
        val battery = node.deviceMetrics?.batteryLevel
            ?: samples.mapNotNull { it.batteryLevel }.lastOrNull()
        val voltage = node.deviceMetrics?.voltage
            ?: samples.mapNotNull { it.voltage?.toDouble() }.lastOrNull()
        val status = when {
            battery == null && voltage == null -> MetricHealth.UNKNOWN
            battery != null && battery > 100 -> MetricHealth.GOOD
            battery != null && battery >= 50 -> MetricHealth.GOOD
            battery != null && battery >= 20 -> MetricHealth.FAIR
            battery != null -> MetricHealth.WEAK
            voltage != null && voltage >= 3.7 -> MetricHealth.GOOD
            voltage != null && voltage >= 3.4 -> MetricHealth.FAIR
            else -> MetricHealth.WEAK
        }
        val headline = when {
            battery != null && battery > 100 -> "Plugged in"
            battery != null -> "$battery%"
            voltage != null -> String.format(Locale.US, "%.2f V", voltage)
            else -> "—"
        }
        val spark = samples.mapNotNull { sample ->
            sample.batteryLevel?.takeIf { it in 0..100 }?.toFloat()
                ?: sample.voltage
        }
        val advanced = if (showAdvancedDetails) {
            buildString {
                battery?.let { append("$it%") }
                voltage?.let {
                    if (isNotEmpty()) append("  ")
                    append(String.format(Locale.US, "%.2f V", it))
                }
            }.ifBlank { null }
        } else null
        return NodeMetricTileSnapshot(
            group = NodeMetricGroup.POWER,
            headline = headline,
            status = status,
            sparkline = spark,
            advancedDetail = advanced
        )
    }

    fun environment(
        node: MeshNode,
        samples: List<TelemetrySampleEntity>,
        showAdvancedDetails: Boolean
    ): NodeMetricTileSnapshot {
        val tempC = node.environmentMetrics?.temperature
            ?: samples.mapNotNull { it.temperatureCelsius?.toDouble() }.lastOrNull()
        val humidity = node.environmentMetrics?.relativeHumidity
            ?: samples.mapNotNull { it.relativeHumidity?.toDouble() }.lastOrNull()
        val status = when {
            tempC == null && humidity == null -> MetricHealth.UNKNOWN
            tempC != null && tempC in -5.0..38.0 -> MetricHealth.GOOD
            tempC != null && tempC in -15.0..45.0 -> MetricHealth.FAIR
            tempC != null -> MetricHealth.WEAK
            else -> MetricHealth.FAIR
        }
        val headline = when {
            tempC != null -> String.format(Locale.US, "%.0f°F", TemperatureUtils.celsiusToFahrenheit(tempC))
            humidity != null -> String.format(Locale.US, "%.0f%% humid", humidity)
            else -> "—"
        }
        val spark = samples.mapNotNull { it.temperatureCelsius }
        val advanced = if (showAdvancedDetails) {
            buildString {
                tempC?.let { append(String.format(Locale.US, "%.1f°C", it)) }
                humidity?.let {
                    if (isNotEmpty()) append("  ")
                    append(String.format(Locale.US, "%.0f%% RH", it))
                }
                node.environmentMetrics?.barometricPressure?.let {
                    if (isNotEmpty()) append("  ")
                    append(String.format(Locale.US, "%.1f hPa", it))
                }
            }.ifBlank { null }
        } else null
        return NodeMetricTileSnapshot(
            group = NodeMetricGroup.ENVIRONMENT,
            headline = headline,
            status = status,
            sparkline = spark,
            advancedDetail = advanced
        )
    }

    fun airtime(
        node: MeshNode,
        samples: List<TelemetrySampleEntity>,
        showAdvancedDetails: Boolean
    ): NodeMetricTileSnapshot {
        val chUtil = node.deviceMetrics?.channelUtilization
            ?: samples.mapNotNull { it.channelUtilization?.toDouble() }.lastOrNull()
        val airUtil = node.deviceMetrics?.airUtilTx
            ?: samples.mapNotNull { it.airUtilTx?.toDouble() }.lastOrNull()
        val status = when {
            chUtil == null && airUtil == null -> MetricHealth.UNKNOWN
            (chUtil ?: 0.0) < 25.0 && (airUtil ?: 0.0) < 8.0 -> MetricHealth.GOOD
            (chUtil ?: 0.0) < 50.0 && (airUtil ?: 0.0) < 15.0 -> MetricHealth.FAIR
            else -> MetricHealth.WEAK
        }
        val headline = when (status) {
            MetricHealth.GOOD -> "Quiet"
            MetricHealth.FAIR -> "Busy"
            MetricHealth.WEAK -> "Congested"
            MetricHealth.UNKNOWN -> "—"
        }
        val spark = samples.mapNotNull { it.channelUtilization }
        val advanced = if (showAdvancedDetails) {
            buildString {
                chUtil?.let { append(String.format(Locale.US, "ChUtil %.1f%%", it)) }
                airUtil?.let {
                    if (isNotEmpty()) append("  ")
                    append(String.format(Locale.US, "AirTx %.1f%%", it))
                }
            }.ifBlank { null }
        } else null
        return NodeMetricTileSnapshot(
            group = NodeMetricGroup.AIRTIME,
            headline = headline,
            status = status,
            sparkline = spark,
            advancedDetail = advanced
        )
    }
}

object TelemetryHistoryMerger {
    private const val LOCAL_PREFERENCE_WINDOW_MS = 30_000L

    fun merge(
        local: List<TelemetrySampleEntity>,
        remote: List<TelemetrySampleEntity>
    ): List<TelemetrySampleEntity> {
        if (remote.isEmpty()) return local.sortedBy { it.timestampMs }
        if (local.isEmpty()) return remote.sortedBy { it.timestampMs }
        val merged = local.toMutableList()
        remote.forEach { candidate ->
            val duplicate = merged.any { existing ->
                existing.nodeNum == candidate.nodeNum &&
                    abs(existing.timestampMs - candidate.timestampMs) <= LOCAL_PREFERENCE_WINDOW_MS
            }
            if (!duplicate) merged += candidate
        }
        return merged.sortedBy { it.timestampMs }
    }

    fun filterSince(
        samples: List<TelemetrySampleEntity>,
        timeframe: TelemetryTimeframe,
        nowMs: Long = System.currentTimeMillis()
    ): List<TelemetrySampleEntity> {
        val since = timeframe.sinceTimestampMs(nowMs)
        return samples.filter { it.timestampMs >= since }
    }
}

fun LemReadApiParser.parseTelemetrySamples(json: String, fallbackNodeNum: Int): List<TelemetrySampleEntity> {
    val obj = runCatching { org.json.JSONObject(json) }.getOrNull() ?: return emptyList()
    val nodeId = obj.optString("node").ifBlank { obj.optString("id") }
    val nodeNum = us.lemesh.nodedb.network.LemNodeIds.nodeNum(nodeId)?.toInt() ?: fallbackNodeNum
    val points = obj.optJSONArray("points") ?: obj.optJSONArray("samples") ?: return emptyList()
    return buildList {
        for (i in 0 until points.length()) {
            val point = points.optJSONObject(i) ?: continue
            val atMs = parsePointTimestampMs(point) ?: continue
            add(
                TelemetrySampleEntity(
                    nodeNum = nodeNum,
                    timestampMs = atMs,
                    batteryLevel = point.optNullableIntLocal("batteryLevel")
                        ?: point.optNullableIntLocal("battery")
                        ?: point.optNullableIntLocal("batteryAvg"),
                    voltage = point.optNullableFloatLocal("voltage")
                        ?: point.optNullableFloatLocal("voltageAvg"),
                    channelUtilization = point.optNullableFloatLocal("channelUtilization")
                        ?: point.optNullableFloatLocal("chUtil")
                        ?: point.optNullableFloatLocal("channelUtilizationAvg"),
                    airUtilTx = point.optNullableFloatLocal("airUtilTx")
                        ?: point.optNullableFloatLocal("airUtilTxAvg"),
                    uptimeSeconds = point.optNullableIntLocal("uptimeSeconds")?.toLong(),
                    temperatureCelsius = point.optNullableFloatLocal("temperature")
                        ?: point.optNullableFloatLocal("temperatureCelsius"),
                    relativeHumidity = point.optNullableFloatLocal("relativeHumidity")
                        ?: point.optNullableFloatLocal("humidity"),
                    barometricPressure = point.optNullableFloatLocal("barometricPressure")
                        ?: point.optNullableFloatLocal("pressure"),
                    lux = point.optNullableFloatLocal("lux"),
                    rxSnr = point.optNullableFloatLocal("snr")
                        ?: point.optNullableFloatLocal("rxSnr"),
                    rxRssi = point.optNullableIntLocal("rssi")
                        ?: point.optNullableIntLocal("rxRssi")
                )
            )
        }
    }
}

private fun parsePointTimestampMs(point: org.json.JSONObject): Long? {
    val raw = when {
        point.has("at") && !point.isNull("at") -> point.opt("at")
        point.has("timestamp") && !point.isNull("timestamp") -> point.opt("timestamp")
        point.has("t") && !point.isNull("t") -> point.opt("t")
        else -> null
    } ?: return null
    return when (raw) {
        is Number -> {
            val v = raw.toLong()
            if (v > 10_000_000_000L) v else v * 1000L
        }
        is String -> {
            raw.toLongOrNull()?.let { v -> if (v > 10_000_000_000L) v else v * 1000L }
                ?: runCatching { Instant.parse(raw).toEpochMilli() }.getOrNull()
        }
        else -> null
    }
}

private fun org.json.JSONObject.optNullableIntLocal(key: String): Int? {
    if (!has(key) || isNull(key)) return null
    return when (val raw = opt(key)) {
        is Number -> raw.toInt()
        is String -> raw.toIntOrNull()
        else -> null
    }
}

private fun org.json.JSONObject.optNullableFloatLocal(key: String): Float? {
    if (!has(key) || isNull(key)) return null
    val v = when (val raw = opt(key)) {
        is Number -> raw.toFloat()
        is String -> raw.toFloatOrNull()
        else -> null
    }
    return v?.takeIf { it.isFinite() }
}

fun TelemetryTimeframe.apiBucket(): String = when (this) {
    TelemetryTimeframe.H1 -> "5m"
    TelemetryTimeframe.H24 -> "15m"
    TelemetryTimeframe.D7 -> "1h"
    TelemetryTimeframe.D30 -> "6h"
    TelemetryTimeframe.ALL -> "6h"
}

fun TelemetryTimeframe.sinceIso(nowMs: Long = System.currentTimeMillis()): String? {
    val since = sinceTimestampMs(nowMs)
    if (since <= 0L) return null
    return Instant.ofEpochMilli(since).toString()
}

val NodeDetailTimeframes: List<TelemetryTimeframe> = listOf(
    TelemetryTimeframe.H1,
    TelemetryTimeframe.H24,
    TelemetryTimeframe.D7,
    TelemetryTimeframe.D30
)
