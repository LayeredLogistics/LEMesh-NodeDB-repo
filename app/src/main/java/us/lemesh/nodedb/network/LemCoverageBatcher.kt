package us.lemesh.nodedb.network

class LemCoverageBatcher(
    private val maxPoints: Int = LemNetworkDefaults.COVERAGE_BATCH_MAX_POINTS,
    private val maxAgeMs: Long = LemNetworkDefaults.COVERAGE_BATCH_MAX_MS,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val points = mutableListOf<LemCoveragePoint>()
    private var openedAtMs: Long? = null

    @Synchronized
    fun add(point: LemCoveragePoint, maxAgeOverrideMs: Long = maxAgeMs): List<LemCoveragePoint>? {
        if (openedAtMs == null) openedAtMs = clockMs()
        points.add(point)
        return flushIfReady(maxAgeOverrideMs)
    }

    @Synchronized
    fun flushIfReady(maxAgeOverrideMs: Long = maxAgeMs): List<LemCoveragePoint>? {
        if (points.isEmpty()) return null
        val opened = openedAtMs ?: clockMs()
        val aged = clockMs() - opened >= maxAgeOverrideMs
        if (points.size >= maxPoints || aged) {
            return drain()
        }
        return null
    }

    @Synchronized
    fun flushNow(): List<LemCoveragePoint>? {
        if (points.isEmpty()) return null
        return drain()
    }

    @Synchronized
    fun size(): Int = points.size

    private fun drain(): List<LemCoveragePoint> {
        val batch = points.toList()
        points.clear()
        openedAtMs = null
        return batch
    }
}
