package us.lemesh.nodedb.feature.topology3d

import kotlin.math.abs
import kotlin.math.min

internal data class TopologyLinkSample(
    val fromNodeNum: Int,
    val toNodeNum: Int,
    val snrDb: Float,
    val observedAtMs: Long,
    val sourceWeight: Float
)

internal object TopologyInference {
    fun estimateReturnPath(
        forwardHops: List<TopologyHop>,
        directedLinks: List<TopologySceneLink>,
        hopLimit: Int = 7
    ): List<TopologyHop> {
        if (forwardHops.isEmpty()) return emptyList()
        val start = forwardHops.last().toNodeNum
        val goal = forwardHops.first().fromNodeNum
        if (TopologyIds.isUnknown(start) || TopologyIds.isUnknown(goal)) {
            return reverseAsEstimate(forwardHops)
        }
        val path = dijkstra(start, goal, directedLinks, hopLimit.coerceAtMost(7))
        if (path.size >= 2) {
            return path.zipWithNext().mapIndexed { index, (from, to) ->
                val snr = directedLinks.firstOrNull { it.fromNodeNum == from && it.toNodeNum == to }?.snrDb
                    ?: directedLinks.firstOrNull { it.fromNodeNum == to && it.toNodeNum == from }?.snrDb
                TopologyHop(from, to, snr, isReturn = true, hopIndex = index)
            }
        }
        return reverseAsEstimate(forwardHops)
    }

    fun diagnose(
        session: TopologyTraceSession,
        samples: List<TopologyLinkSample>,
        modemPreset: String?,
        nowMs: Long
    ): TopologyDiagnosis {
        val hops = when {
            session.returnHops.isNotEmpty() -> session.returnHops
            session.estimatedReturnHops.isNotEmpty() -> session.estimatedReturnHops
            else -> session.forwardHops
        }
        if (hops.isEmpty()) {
            return TopologyDiagnosis(
                summary = "Not enough data to name a weak link.",
                suspectFrom = null,
                suspectTo = null,
                confidence = "None",
                marginDb = null,
                dropDb = null,
                evidenceNotes = listOf("No usable hop measurements were recorded.")
            )
        }

        data class Scored(
            val hop: TopologyHop,
            val score: Float,
            val margin: Float?,
            val drop: Float?,
            val notes: List<String>
        )

        val scored = hops.map { hop ->
            val current = hop.snrDb
            val history = samples.filter {
                it.fromNodeNum == hop.fromNodeNum && it.toNodeNum == hop.toNodeNum
            }.sortedByDescending { it.observedAtMs }
            val opposite = samples.filter {
                it.fromNodeNum == hop.toNodeNum && it.toNodeNum == hop.fromNodeNum
            }
            val margin = TopologySnr.marginDb(current ?: history.firstOrNull()?.snrDb, modemPreset)
            val baseline = history.drop(1).map { it.snrDb }.takeIf { it.size >= 3 }?.let { median(it) }
            val drop = if (baseline != null && current != null) baseline - current else null
            var score = 0f
            val notes = mutableListOf<String>()
            if (margin != null) {
                score += 60f * TopologySnr.clamp01((12f - margin) / 12f)
                notes += "Margin ${"%.1f".format(margin)} dB on ${modemPreset ?: "LongFast"}."
            } else {
                notes += "No current SNR on this hop."
            }
            if (drop != null) {
                score += 20f * TopologySnr.clamp01((drop - 3f) / 9f)
                notes += "Dropped ${"%.1f".format(drop)} dB from its usual level."
            }
            val reverseSnr = opposite.maxByOrNull { it.observedAtMs }?.snrDb
            if (current != null && reverseSnr != null) {
                val delta = abs(current - reverseSnr)
                if (delta > 10f) {
                    score += min(10f, delta - 10f)
                    notes += "Directions differ by ${"%.1f".format(delta)} dB."
                }
            }
            if (hop.unknownFrom || hop.unknownTo) {
                notes += "This hop includes an unknown node."
            }
            Scored(hop, score.coerceAtMost(100f), margin, drop, notes)
        }.sortedByDescending { it.score }

        val best = scored.first()
        val runnerUp = scored.getOrNull(1)
        val weak = (best.margin != null && best.margin < 6f) || (best.drop != null && best.drop >= 6f)
        if (!weak) {
            return TopologyDiagnosis(
                summary = "No weak link measured; the return may have been lost to interference, collisions, or a timeout.",
                suspectFrom = null,
                suspectTo = null,
                confidence = if (session.returnHops.isEmpty()) "Low" else "Medium",
                marginDb = best.margin,
                dropDb = best.drop,
                evidenceNotes = best.notes
            )
        }

        var confidence = when {
            best.hop.snrDb != null && samples.count {
                it.fromNodeNum == best.hop.fromNodeNum && it.toNodeNum == best.hop.toNodeNum &&
                    nowMs - it.observedAtMs <= 7L * 24 * 60 * 60 * 1000
            } >= 3 && (runnerUp == null || best.score - runnerUp.score >= 10f) &&
                !best.hop.unknownFrom && !best.hop.unknownTo -> "High"
            best.hop.snrDb != null -> "Medium"
            else -> "Low"
        }
        if (session.returnHops.isEmpty() && session.state != TopologyTraceState.COMPLETE) {
            if (confidence == "High") confidence = "Medium"
        }
        if (session.estimatedReturnHops.isNotEmpty() && session.returnHops.isEmpty()) {
            confidence = "Low"
        }
        val fromLabel = TopologyIds.hex(best.hop.fromNodeNum)
        val toLabel = TopologyIds.hex(best.hop.toNodeNum)
        val estimated = session.returnHops.isEmpty()
        val summary = buildString {
            append("Likely weak link: ")
            append(fromLabel)
            append(" → ")
            append(toLabel)
            if (estimated) append(" (estimated return)")
            append(". ")
            best.margin?.let { append("Margin about ${"%.0f".format(it)} dB") }
            best.drop?.let { append(", down ${"%.0f".format(it)} dB from its usual level") }
            append(". ")
            append(confidence)
            append(" confidence.")
        }
        return TopologyDiagnosis(
            summary = summary,
            suspectFrom = best.hop.fromNodeNum,
            suspectTo = best.hop.toNodeNum,
            confidence = confidence,
            marginDb = best.margin,
            dropDb = best.drop,
            evidenceNotes = best.notes
        )
    }

    fun sessionState(trace: TopologyDecodedTrace, timedOut: Boolean): TopologyTraceState {
        return when {
            trace.hasReturnPath && trace.returnHops.isNotEmpty() && !trace.hasUnknownHops ->
                TopologyTraceState.COMPLETE
            trace.hasUnknownHops && (trace.forwardHops.isNotEmpty() || trace.returnHops.isNotEmpty()) ->
                TopologyTraceState.PARTIAL_MEASUREMENTS
            timedOut && trace.forwardHops.isNotEmpty() && !trace.hasReturnPath ->
                TopologyTraceState.RETURN_NOT_OBSERVED
            timedOut -> TopologyTraceState.FORWARD_UNKNOWN
            else -> TopologyTraceState.PENDING
        }
    }

    private fun reverseAsEstimate(forwardHops: List<TopologyHop>): List<TopologyHop> {
        return forwardHops.asReversed().mapIndexed { index, hop ->
            TopologyHop(
                fromNodeNum = hop.toNodeNum,
                toNodeNum = hop.fromNodeNum,
                snrDb = null,
                isReturn = true,
                hopIndex = index
            )
        }
    }

    private fun dijkstra(
        start: Int,
        goal: Int,
        links: List<TopologySceneLink>,
        hopLimit: Int
    ): List<Int> {
        data class Edge(val to: Int, val cost: Double, val reverse: Boolean)
        val adj = HashMap<Int, MutableList<Edge>>()
        links.forEach { link ->
            val margin = TopologySnr.marginDb(link.snrDb, null) ?: 0f
            val base = 1.0 + 2.0 * TopologySnr.clamp01((10f - margin) / 20f).toDouble()
            adj.getOrPut(link.fromNodeNum) { mutableListOf() }
                .add(Edge(link.toNodeNum, base, reverse = false))
            adj.getOrPut(link.toNodeNum) { mutableListOf() }
                .add(Edge(link.fromNodeNum, base + 1.4, reverse = true))
        }
        val dist = HashMap<Int, Double>()
        val hops = HashMap<Int, Int>()
        val prev = HashMap<Int, Int>()
        val queue = java.util.PriorityQueue<Pair<Int, Double>>(compareBy { it.second })
        dist[start] = 0.0
        hops[start] = 0
        queue.add(start to 0.0)
        while (queue.isNotEmpty()) {
            val (node, cost) = queue.poll() ?: break
            if (cost > (dist[node] ?: Double.POSITIVE_INFINITY)) continue
            if (node == goal) break
            val hopCount = hops[node] ?: 0
            if (hopCount >= hopLimit) continue
            adj[node].orEmpty().forEach { edge ->
                val nextCost = cost + edge.cost
                if (nextCost < (dist[edge.to] ?: Double.POSITIVE_INFINITY)) {
                    dist[edge.to] = nextCost
                    hops[edge.to] = hopCount + 1
                    prev[edge.to] = node
                    queue.add(edge.to to nextCost)
                }
            }
        }
        if (goal != start && !prev.containsKey(goal)) return emptyList()
        val path = ArrayDeque<Int>()
        var cursor: Int? = goal
        while (cursor != null) {
            path.addFirst(cursor)
            if (cursor == start) break
            cursor = prev[cursor]
        }
        return if (path.firstOrNull() == start) path.toList() else emptyList()
    }

    private fun median(values: List<Float>): Float {
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 0) (sorted[mid - 1] + sorted[mid]) / 2f else sorted[mid]
    }
}
