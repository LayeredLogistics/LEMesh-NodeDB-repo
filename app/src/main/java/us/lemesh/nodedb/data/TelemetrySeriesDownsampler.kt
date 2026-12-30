package us.lemesh.nodedb.data

import kotlin.math.abs

data class TimedTelemetryPoint(
    val timestampMs: Long,
    val value: Float
)

/**
 * Largest-Triangle-Three-Buckets downsampling for dense telemetry charts.
 * Keeps first/last points and preserves visual peaks without drawing every sample.
 */
object TelemetrySeriesDownsampler {
    const val DEFAULT_MAX_POINTS = 240

    fun downsample(
        points: List<TimedTelemetryPoint>,
        maxPoints: Int = DEFAULT_MAX_POINTS
    ): List<TimedTelemetryPoint> {
        if (points.size <= maxPoints || maxPoints < 3) return points
        val sampled = ArrayList<TimedTelemetryPoint>(maxPoints)
        val bucketSize = (points.size - 2).toDouble() / (maxPoints - 2)
        sampled += points.first()
        var previousIndex = 0
        for (i in 0 until maxPoints - 2) {
            val avgRangeStart = ((i + 1) * bucketSize).toInt() + 1
            val avgRangeEnd = (((i + 2) * bucketSize).toInt() + 1).coerceAtMost(points.size)
            var avgX = 0.0
            var avgY = 0.0
            val avgCount = (avgRangeEnd - avgRangeStart).coerceAtLeast(1)
            for (j in avgRangeStart until avgRangeEnd) {
                avgX += points[j].timestampMs.toDouble()
                avgY += points[j].value.toDouble()
            }
            avgX /= avgCount
            avgY /= avgCount

            val rangeStart = (i * bucketSize).toInt() + 1
            val rangeEnd = (((i + 1) * bucketSize).toInt() + 1).coerceAtMost(points.size - 1)
            val prev = points[previousIndex]
            var maxArea = -1.0
            var nextIndex = rangeStart
            for (j in rangeStart until rangeEnd) {
                val area = abs(
                    (prev.timestampMs - avgX) * (points[j].value - prev.value) -
                        (prev.timestampMs - points[j].timestampMs) * (avgY - prev.value)
                )
                if (area > maxArea) {
                    maxArea = area
                    nextIndex = j
                }
            }
            sampled += points[nextIndex]
            previousIndex = nextIndex
        }
        sampled += points.last()
        return sampled
    }
}

data class SignalDistributionBin(
    val label: String,
    val count: Int
)

object NeighborSignalDistribution {
    fun snrBins(values: List<Float>): List<SignalDistributionBin> {
        val buckets = linkedMapOf(
            "< -10" to 0,
            "-10..-5" to 0,
            "-5..0" to 0,
            "0..5" to 0,
            "5..10" to 0,
            "> 10" to 0
        )
        values.filter { it.isFinite() }.forEach { snr ->
            val key = when {
                snr < -10f -> "< -10"
                snr < -5f -> "-10..-5"
                snr < 0f -> "-5..0"
                snr < 5f -> "0..5"
                snr < 10f -> "5..10"
                else -> "> 10"
            }
            buckets[key] = (buckets[key] ?: 0) + 1
        }
        return buckets.map { SignalDistributionBin(it.key, it.value) }
    }

    fun rssiBins(values: List<Int>): List<SignalDistributionBin> {
        val buckets = linkedMapOf(
            "< -120" to 0,
            "-120..-110" to 0,
            "-110..-100" to 0,
            "-100..-90" to 0,
            "-90..-80" to 0,
            "> -80" to 0
        )
        values.forEach { rssi ->
            val key = when {
                rssi < -120 -> "< -120"
                rssi < -110 -> "-120..-110"
                rssi < -100 -> "-110..-100"
                rssi < -90 -> "-100..-90"
                rssi < -80 -> "-90..-80"
                else -> "> -80"
            }
            buckets[key] = (buckets[key] ?: 0) + 1
        }
        return buckets.map { SignalDistributionBin(it.key, it.value) }
    }
}

data class MeshHealthSnapshot(
    val nodeCount: Int,
    val onlineCount: Int,
    val offlineCount: Int,
    val favoriteCount: Int,
    val lowBatteryCount: Int,
    val medianBatteryPct: Int?,
    val medianSnrDb: Float?,
    val peakChannelUtilPct: Float?,
    val alertCount: Int
)

object MeshHealthCalculator {
    fun snapshot(
        nodes: List<MeshNode>,
        alerts: List<FavoriteWatchdogAlert>,
        nowMs: Long = System.currentTimeMillis(),
        onlineWindowMs: Long = 60L * 60_000L,
        lowBatteryPct: Int = 20
    ): MeshHealthSnapshot {
        val onlineCutoff = nowMs - onlineWindowMs
        var online = 0
        val batteries = ArrayList<Int>()
        val snrs = ArrayList<Float>()
        var peakCh = Float.NEGATIVE_INFINITY
        var favorites = 0
        var lowBattery = 0
        nodes.forEach { node ->
            if (node.isFavorite) favorites++
            val heard = PlannedNodeEntity.normalizeTimestampMs(node.lastHeard) ?: 0L
            if (heard >= onlineCutoff) online++
            node.deviceMetrics?.batteryLevel?.takeIf { it in 0..100 }?.let { batteries += it }
            node.snr?.takeIf { it.isFinite() }?.let { snrs += it.toFloat() }
            node.deviceMetrics?.channelUtilization?.toFloat()?.takeIf { it.isFinite() }?.let {
                if (it > peakCh) peakCh = it
            }
            val batt = node.deviceMetrics?.batteryLevel
            if (batt != null && batt in 0..100 && batt <= lowBatteryPct) lowBattery++
        }
        return MeshHealthSnapshot(
            nodeCount = nodes.size,
            onlineCount = online,
            offlineCount = (nodes.size - online).coerceAtLeast(0),
            favoriteCount = favorites,
            lowBatteryCount = lowBattery,
            medianBatteryPct = medianInt(batteries),
            medianSnrDb = medianFloat(snrs),
            peakChannelUtilPct = peakCh.takeIf { it.isFinite() },
            alertCount = alerts.size
        )
    }

    private fun medianInt(values: List<Int>): Int? {
        if (values.isEmpty()) return null
        val sorted = values.sorted()
        return sorted[sorted.size / 2]
    }

    private fun medianFloat(values: List<Float>): Float? {
        if (values.isEmpty()) return null
        val sorted = values.sorted()
        return sorted[sorted.size / 2]
    }
}
