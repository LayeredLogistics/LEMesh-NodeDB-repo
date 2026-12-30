package us.lemesh.nodedb.feature.topology3d

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

internal data class TopologyRuntimeState(
    val recentDraws: List<TopologyPacketDraw> = emptyList(),
    val links: List<TopologySceneLink> = emptyList(),
    val sessions: List<TopologyTraceSession> = emptyList(),
    val droppedPackets: Int = 0,
    val lastTrace: TopologyTraceSession? = null
)

internal class TopologyRepository(
    private val scope: CoroutineScope,
    private val historyDao: TopologyLinkObservationDao? = null
) {
    private val samples = ArrayDeque<TopologyLinkSample>()
    private val linkMap = ConcurrentHashMap<String, TopologySceneLink>()
    private val sessions = ConcurrentHashMap<String, TopologyTraceSession>()
    private val neighborHints = ConcurrentHashMap<Int, MutableSet<Int>>()
    private val knownNodes = ConcurrentHashMap.newKeySet<Int>()

    private val _state = MutableStateFlow(TopologyRuntimeState())
    val state: StateFlow<TopologyRuntimeState> = _state.asStateFlow()

    @Volatile
    var modemPreset: String? = "LongFast"

    fun start() {
        scope.launch {
            TopologyEventBus.events.collect { observation ->
                ingest(observation)
            }
        }
    }

    fun rememberNodes(nodeNums: Collection<Int>) {
        knownNodes.addAll(nodeNums)
    }

    fun seedLinks(links: List<TopologySceneLink>) {
        links.forEach { link ->
            linkMap[key(link.fromNodeNum, link.toNodeNum)] = link
            neighborHints.getOrPut(link.toNodeNum) { mutableSetOf() }.add(link.fromNodeNum)
            if (link.snrDb != null) {
                rememberSample(link.fromNodeNum, link.toNodeNum, link.snrDb, link.lastObservedMs, 0.8f)
            }
        }
        publish()
    }

    fun ingest(observation: TopologyPacketObservation, nowMs: Long = observation.receivedAtMs) {
        if (observation.isSystemAlert) return
        knownNodes += observation.originNodeNum
        observation.receiverNodeNum?.let { knownNodes += it }
        observation.traceroute?.let { ingestTrace(it, timedOut = false, nowMs = nowMs) }
        val draw = TopologyPathResolver.resolve(observation, knownNodes, neighborHints)
        if (draw != null) {
            draw.hops.forEach { hop ->
                if (hop.evidence == TopologyEvidence.MEASURED && hop.snrDb != null &&
                    !TopologyIds.isUnknown(hop.fromNodeNum) && !TopologyIds.isUnknown(hop.toNodeNum)
                ) {
                    val link = TopologySceneLink(
                        fromNodeNum = hop.fromNodeNum,
                        toNodeNum = hop.toNodeNum,
                        snrDb = hop.snrDb,
                        evidence = hop.evidence,
                        lastObservedMs = nowMs,
                        source = observation.transport.name.lowercase()
                    )
                    linkMap[key(hop.fromNodeNum, hop.toNodeNum)] = link
                    rememberSample(hop.fromNodeNum, hop.toNodeNum, hop.snrDb, nowMs, 0.9f)
                    persistSample(hop.fromNodeNum, hop.toNodeNum, hop.snrDb, nowMs, observation.transport.name.lowercase())
                    neighborHints.getOrPut(hop.toNodeNum) { mutableSetOf() }.add(hop.fromNodeNum)
                }
            }
            _state.update { current ->
                val next = (current.recentDraws + draw).takeLast(48)
                current.copy(recentDraws = next, links = linkMap.values.toList())
            }
        } else {
            _state.update { it.copy(droppedPackets = it.droppedPackets + 1) }
        }
    }

    fun ingestTrace(trace: TopologyDecodedTrace, timedOut: Boolean, nowMs: Long) {
        val key = "${trace.requesterNodeNum}:${trace.requestId.takeIf { it != 0 } ?: trace.packetId}"
        val links = linkMap.values.toList()
        val estimated = if (trace.returnHops.isEmpty()) {
            TopologyInference.estimateReturnPath(trace.forwardHops, links)
        } else {
            emptyList()
        }
        val draft = TopologyTraceSession(
            key = key,
            requesterNodeNum = trace.requesterNodeNum,
            responderNodeNum = trace.responderNodeNum,
            requestPacketId = trace.requestId.takeIf { it != 0 } ?: trace.packetId,
            state = TopologyInference.sessionState(trace, timedOut),
            forwardHops = trace.forwardHops,
            returnHops = trace.returnHops,
            estimatedReturnHops = estimated,
            diagnosis = null,
            updatedAtMs = nowMs
        )
        val diagnosis = TopologyInference.diagnose(draft, samples.toList(), modemPreset, nowMs)
        val session = draft.copy(diagnosis = diagnosis)
        sessions[key] = session
        (trace.forwardHops + trace.returnHops).forEach { hop ->
            if (hop.snrDb != null && !hop.unknownFrom && !hop.unknownTo) {
                rememberSample(hop.fromNodeNum, hop.toNodeNum, hop.snrDb, nowMs, 1.0f)
                persistSample(hop.fromNodeNum, hop.toNodeNum, hop.snrDb, nowMs, "traceroute")
                linkMap[key(hop.fromNodeNum, hop.toNodeNum)] = TopologySceneLink(
                    fromNodeNum = hop.fromNodeNum,
                    toNodeNum = hop.toNodeNum,
                    snrDb = hop.snrDb,
                    evidence = TopologyEvidence.MEASURED,
                    lastObservedMs = nowMs,
                    source = "traceroute"
                )
            }
        }
        _state.update {
            it.copy(
                sessions = sessions.values.sortedByDescending { session -> session.updatedAtMs }.take(24),
                lastTrace = session,
                links = linkMap.values.toList()
            )
        }
    }

    fun snapshotLinks(): List<TopologySceneLink> = linkMap.values.toList()

    fun loadHistory() {
        val dao = historyDao ?: return
        scope.launch {
            val cutoff = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
            runCatching { dao.pruneOlderThan(cutoff) }
            runCatching { dao.recent(cutoff) }.getOrDefault(emptyList()).forEach { row ->
                rememberSample(row.fromNodeNum, row.toNodeNum, row.snrDb, row.observedAtMs, 0.8f)
                linkMap[key(row.fromNodeNum, row.toNodeNum)] = TopologySceneLink(
                    fromNodeNum = row.fromNodeNum,
                    toNodeNum = row.toNodeNum,
                    snrDb = row.snrDb,
                    evidence = TopologyEvidence.MEASURED,
                    lastObservedMs = row.observedAtMs,
                    source = row.source
                )
            }
            publish()
        }
    }

    private fun persistSample(from: Int, to: Int, snr: Float, atMs: Long, source: String) {
        val dao = historyDao ?: return
        scope.launch {
            runCatching {
                dao.insert(
                    TopologyLinkObservationEntity(
                        fromNodeNum = from,
                        toNodeNum = to,
                        snrDb = snr,
                        source = source,
                        observedAtMs = atMs
                    )
                )
            }
        }
    }

    private fun rememberSample(from: Int, to: Int, snr: Float, atMs: Long, weight: Float) {
        samples.addLast(TopologyLinkSample(from, to, snr, atMs, weight))
        while (samples.size > 2_000) samples.removeFirst()
    }

    private fun publish() {
        _state.update { it.copy(links = linkMap.values.toList()) }
    }

    private fun key(from: Int, to: Int) = "$from>$to"
}

internal object TopologyRuntime {
    private val scope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default
    )

    @Volatile
    private var repository: TopologyRepository? = null

    fun ensureStarted(historyDao: TopologyLinkObservationDao? = null): TopologyRepository {
        repository?.let { return it }
        return synchronized(this) {
            repository ?: TopologyRepository(scope, historyDao).also {
                it.start()
                it.loadHistory()
                repository = it
            }
        }
    }

    fun get(): TopologyRepository? = repository
}
