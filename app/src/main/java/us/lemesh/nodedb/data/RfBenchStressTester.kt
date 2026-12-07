package us.lemesh.nodedb.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.random.Random

enum class RfBenchProbeStatus {
    PENDING,
    ACKED,
    DROPPED
}

data class RfBenchProbeSample(
    val index: Int,
    val packetId: Int,
    val status: RfBenchProbeStatus,
    val sentAtMs: Long,
    val rttMs: Long? = null,
    val snrDb: Double? = null,
    val rssiDbm: Int? = null,
    val hopsUsed: Int? = null,
    val errorReason: String? = null
)

data class RfBenchStressState(
    val targetNodeNum: Long? = null,
    val burstCount: Int = 5,
    val isRunning: Boolean = false,
    val aborted: Boolean = false,
    val probes: List<RfBenchProbeSample> = emptyList(),
    val statusMessage: String? = null,
    val startedAtMs: Long? = null,
    val finishedAtMs: Long? = null
) {
    val sentCount: Int get() = probes.size
    val ackedCount: Int get() = probes.count { it.status == RfBenchProbeStatus.ACKED }
    val droppedCount: Int get() = probes.count { it.status == RfBenchProbeStatus.DROPPED }
    val completedCount: Int get() = probes.count { it.status != RfBenchProbeStatus.PENDING }

    val pdrPct: Float?
        get() = if (completedCount > 0) {
            (ackedCount * 100f) / completedCount.toFloat()
        } else null

    val snrSamples: List<Double>
        get() = probes.mapNotNull {
            if (it.status == RfBenchProbeStatus.ACKED) it.snrDb?.takeIf { s -> s.isFinite() } else null
        }

    val avgSnrDb: Double?
        get() = if (snrSamples.isNotEmpty()) snrSamples.average() else null

    val minSnrDb: Double?
        get() = snrSamples.minOrNull()

    val maxSnrDb: Double?
        get() = snrSamples.maxOrNull()

    val rttSamplesMs: List<Long>
        get() = probes.mapNotNull {
            if (it.status == RfBenchProbeStatus.ACKED) it.rttMs?.takeIf { r -> r >= 0L } else null
        }

    val avgRttMs: Long?
        get() = if (rttSamplesMs.isNotEmpty()) rttSamplesMs.average().toLong() else null

    /** Mean absolute deviation across ACKed probe RTTs (RFC 3550-style inter-probe jitter). */
    val jitterMs: Long?
        get() {
            val rtts = rttSamplesMs
            if (rtts.size < 2) return if (rtts.size == 1) 0L else null
            val mean = rtts.average()
            val mad = rtts.sumOf { abs(it - mean) } / rtts.size.toDouble()
            return mad.toLong()
        }
}

class RfBenchStressTester(
    private val scope: CoroutineScope,
    private val probeReplies: Flow<MeshProbeReplyEvent>,
    private val sendProbe: suspend (targetNodeNum: Long, packetId: Int) -> Boolean,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val delayProvider: suspend (Long) -> Unit = { delay(it) },
    private val probeIntervalMs: Long = DEFAULT_PROBE_INTERVAL_MS,
    private val probeTimeoutMs: Long = DEFAULT_PROBE_TIMEOUT_MS
) {
    private val _state = MutableStateFlow(RfBenchStressState())
    val state: StateFlow<RfBenchStressState> = _state.asStateFlow()

    private var burstJob: Job? = null
    private var collectorJob: Job? = null

    init {
        collectorJob = scope.launch {
            probeReplies.collect { reply ->
                handleProbeReply(reply)
            }
        }
    }

    fun selectTargetNode(nodeNum: Long?) {
        val normalized = nodeNum?.takeIf { it > 0L && it != 0xFFFFFFFFL }
        _state.update { it.copy(targetNodeNum = normalized) }
    }

    fun selectBurstCount(count: Int) {
        val valid = if (count in ALLOWED_BURST_COUNTS) count else 5
        _state.update { it.copy(burstCount = valid) }
    }

    fun startBurst(targetNodeNum: Long? = _state.value.targetNodeNum, burstCount: Int = _state.value.burstCount): Boolean {
        val target = targetNodeNum?.takeIf { it > 0L && it != 0xFFFFFFFFL } ?: run {
            _state.update { it.copy(statusMessage = "Select a target node to ping") }
            return false
        }
        val count = if (burstCount in ALLOWED_BURST_COUNTS) burstCount else 5
        burstJob?.cancel()

        val startedMs = clockMs()
        _state.value = RfBenchStressState(
            targetNodeNum = target,
            burstCount = count,
            isRunning = true,
            aborted = false,
            probes = emptyList(),
            statusMessage = "Running $count-probe burst…",
            startedAtMs = startedMs
        )

        burstJob = scope.launch {
            val timeoutJobs = mutableListOf<Job>()
            try {
                for (idx in 0 until count) {
                    if (!isActive) break
                    val packetId = Random.nextInt(1, Int.MAX_VALUE)
                    val sentMs = clockMs()
                    val pendingSample = RfBenchProbeSample(
                        index = idx,
                        packetId = packetId,
                        status = RfBenchProbeStatus.PENDING,
                        sentAtMs = sentMs
                    )
                    _state.update { cur ->
                        if (!cur.isRunning) cur else cur.copy(probes = cur.probes + pendingSample)
                    }

                    val wrote = runCatching { sendProbe(target, packetId) }.getOrDefault(false)
                    if (!wrote) {
                        markProbeDropped(packetId, "BLE offline")
                    } else {
                        val tJob = launch {
                            delayProvider(probeTimeoutMs)
                            markProbeDropped(packetId, "Timeout")
                        }
                        timeoutJobs.add(tJob)
                    }

                    if (idx < count - 1) {
                        delayProvider(probeIntervalMs)
                    }
                }
                // Wait briefly for remaining in-flight probes to finish or time out
                while (isActive && _state.value.isRunning && _state.value.probes.any { it.status == RfBenchProbeStatus.PENDING }) {
                    delayProvider(minOf(100L, probeTimeoutMs / 4L).coerceAtLeast(10L))
                }
                _state.update { cur ->
                    if (!cur.isRunning) cur
                    else cur.copy(
                        isRunning = false,
                        finishedAtMs = clockMs(),
                        statusMessage = "Burst complete: ${cur.ackedCount}/${cur.sentCount} ACKed"
                    )
                }
            } catch (_: CancellationException) {
                timeoutJobs.forEach { it.cancel() }
                throw CancellationException()
            }
        }
        return true
    }

    fun abortBurst() {
        burstJob?.cancel()
        burstJob = null
        val nowMs = clockMs()
        _state.update { cur ->
            if (!cur.isRunning && cur.probes.none { it.status == RfBenchProbeStatus.PENDING }) {
                cur
            } else {
                cur.copy(
                    isRunning = false,
                    aborted = true,
                    finishedAtMs = nowMs,
                    probes = cur.probes.map { p ->
                        if (p.status == RfBenchProbeStatus.PENDING) {
                            p.copy(status = RfBenchProbeStatus.DROPPED, errorReason = "Aborted")
                        } else p
                    },
                    statusMessage = "Burst aborted (${cur.ackedCount}/${cur.sentCount} ACKed)"
                )
            }
        }
    }

    private fun handleProbeReply(reply: MeshProbeReplyEvent) {
        val current = _state.value
        val target = current.targetNodeNum ?: return
        val reqId = reply.requestId
        val matchIdx = current.probes.indexOfFirst {
            (it.packetId.toLong() and 0xFFFFFFFFL) == reqId && it.status == RfBenchProbeStatus.PENDING
        }
        if (matchIdx < 0) return

        val sample = current.probes[matchIdx]
        val fromTarget = reply.fromNodeNum == target
        val updated = if (reply.isAck && (fromTarget || reply.rxSnr != null || reply.rxRssi != null)) {
            val rtt = (reply.timestampMs - sample.sentAtMs).coerceAtLeast(1L)
            sample.copy(
                status = RfBenchProbeStatus.ACKED,
                rttMs = rtt,
                snrDb = reply.rxSnr?.toDouble(),
                rssiDbm = reply.rxRssi,
                hopsUsed = reply.hopsUsed
            )
        } else {
            sample.copy(
                status = RfBenchProbeStatus.DROPPED,
                errorReason = reply.errorReason ?: "Routing error"
            )
        }
        _state.update { cur ->
            val list = cur.probes.toMutableList()
            if (matchIdx in list.indices && list[matchIdx].status == RfBenchProbeStatus.PENDING) {
                list[matchIdx] = updated
                cur.copy(probes = list)
            } else cur
        }
    }

    private fun markProbeDropped(packetId: Int, reason: String) {
        _state.update { cur ->
            val idx = cur.probes.indexOfFirst { it.packetId == packetId && it.status == RfBenchProbeStatus.PENDING }
            if (idx < 0) return@update cur
            val list = cur.probes.toMutableList()
            list[idx] = list[idx].copy(status = RfBenchProbeStatus.DROPPED, errorReason = reason)
            cur.copy(probes = list)
        }
    }

    fun dispose() {
        burstJob?.cancel()
        collectorJob?.cancel()
    }

    companion object {
        val ALLOWED_BURST_COUNTS = listOf(5, 10, 20)
        const val DEFAULT_PROBE_INTERVAL_MS = 4_000L
        const val DEFAULT_PROBE_TIMEOUT_MS = 8_000L
    }
}
