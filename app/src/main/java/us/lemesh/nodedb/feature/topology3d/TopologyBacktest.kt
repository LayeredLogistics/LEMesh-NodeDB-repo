package us.lemesh.nodedb.feature.topology3d

import us.lemesh.nodedb.data.TracerouteRecordEntity

internal data class TopologyBacktestReport(
    val traces: Int,
    val compared: Int,
    val top1Hits: Int,
    val top2Hits: Int,
    val pathMatches: Int
) {
    fun summary(): String {
        if (compared == 0) return "No complete stored traces to backtest."
        return "Backtest $compared traces: weakest return link top-1 $top1Hits, top-2 $top2Hits, path match $pathMatches."
    }
}

internal object TopologyBacktest {
    fun run(records: List<TracerouteRecordEntity>, links: List<TopologySceneLink>): TopologyBacktestReport {
        var compared = 0
        var top1 = 0
        var top2 = 0
        var pathMatch = 0
        records.forEach { record ->
            val trace = TopologySceneMapper.tracesFromHistory(listOf(record)).firstOrNull() ?: return@forEach
            if (trace.returnHops.size < 1 || trace.forwardHops.isEmpty()) return@forEach
            compared += 1
            val hidden = trace.copy(returnHops = emptyList(), hasReturnPath = false)
            val estimated = TopologyInference.estimateReturnPath(hidden.forwardHops, links)
            val actualWeak = trace.returnHops.minByOrNull { it.snrDb ?: 99f }
            val session = TopologyTraceSession(
                key = "bt",
                requesterNodeNum = trace.requesterNodeNum,
                responderNodeNum = trace.responderNodeNum,
                requestPacketId = trace.packetId,
                state = TopologyTraceState.RETURN_NOT_OBSERVED,
                forwardHops = trace.forwardHops,
                returnHops = emptyList(),
                estimatedReturnHops = estimated.ifEmpty { trace.returnHops.map { it.copy(snrDb = null) } },
                diagnosis = null,
                updatedAtMs = trace.timestampMs
            )
            val diagnosis = TopologyInference.diagnose(session, emptyList(), "LongFast", trace.timestampMs)
            if (actualWeak != null && diagnosis.suspectFrom == actualWeak.fromNodeNum && diagnosis.suspectTo == actualWeak.toNodeNum) {
                top1 += 1
                top2 += 1
            } else if (actualWeak != null) {
                val ranked = (estimated.ifEmpty { trace.returnHops }).sortedBy { it.snrDb ?: 99f }
                if (ranked.take(2).any { it.fromNodeNum == actualWeak.fromNodeNum && it.toNodeNum == actualWeak.toNodeNum }) {
                    top2 += 1
                }
            }
            val actualPath = trace.returnHops.map { it.fromNodeNum to it.toNodeNum }
            val estimatedPath = estimated.map { it.fromNodeNum to it.toNodeNum }
            if (actualPath == estimatedPath) pathMatch += 1
        }
        return TopologyBacktestReport(records.size, compared, top1, top2, pathMatch)
    }
}
