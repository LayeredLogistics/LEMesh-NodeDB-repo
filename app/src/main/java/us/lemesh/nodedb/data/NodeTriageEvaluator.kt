package us.lemesh.nodedb.data

import java.util.Locale

enum class TriageFilter(val label: String) {
    ALL("All Alerts"),
    POWER_SOLAR("Power / Solar"),
    SILENT_OFFLINE("Silent / Offline"),
    WEAK_RF("Weak RF")
}

enum class TriageCategory(val label: String) {
    POWER_SOLAR("Power / Solar"),
    SILENT_OFFLINE("Silent / Offline"),
    WEAK_RF("Weak RF")
}

enum class TriageSeverity(val rank: Int) {
    CRITICAL(2),
    WARNING(1)
}

data class NodeTriageAlert(
    val node: MeshNode,
    val severity: TriageSeverity,
    val categories: Set<TriageCategory>,
    val reasons: List<String>,
    val primaryCategory: TriageCategory,
    val voltageV: Float? = null,
    val batteryPct: Int? = null,
    val voltageDrop6hV: Float? = null,
    val silentAgeMs: Long? = null,
    val snrDb: Double? = null,
    val chUtilPct: Double? = null
) {
    val stableKey: String get() = node.stableKey
}

object NodeTriageEvaluator {
    const val CRITICAL_VOLTAGE_THRESHOLD_V = 3.40f
    const val WARNING_VOLTAGE_THRESHOLD_V = 3.55f
    const val LOW_BATTERY_THRESHOLD_PCT = 25
    const val VOLTAGE_DROP_6H_THRESHOLD_V = 0.15f
    const val SILENT_WARNING_MS = 6L * 3_600_000L
    const val SILENT_CRITICAL_MS = 24L * 3_600_000L
    const val WEAK_SNR_THRESHOLD_DB = -8.0
    const val HIGH_CHUTIL_THRESHOLD_PCT = 25.0

    fun evaluate(
        nodes: List<MeshNode>,
        voltageHistory6hByNodeNum: Map<Int, List<NodeVoltageSampleRow>> = emptyMap(),
        liveHeardMsByNodeNum: Map<Int, Long> = emptyMap(),
        nowMs: Long = System.currentTimeMillis()
    ): List<NodeTriageAlert> {
        if (nodes.isEmpty()) return emptyList()

        return nodes.mapNotNull { node ->
            val nodeNumInt = node.num?.toInt()
                ?: node.id.trim().removePrefix("!").toLongOrNull(16)?.toInt()

            val categories = linkedSetOf<TriageCategory>()
            val reasons = mutableListOf<String>()
            var severity: TriageSeverity? = null

            fun raiseSeverity(candidate: TriageSeverity) {
                val cur = severity
                if (cur == null || candidate.rank > cur.rank) {
                    severity = candidate
                }
            }

            // 1) Power / Solar Watch
            val voltageV = node.deviceMetrics?.voltage?.toFloat()
                ?.takeIf { it.isFinite() && it > 0f }
            val batteryPct = node.deviceMetrics?.batteryLevel
                ?.takeIf { it in 0..100 }
            val voltageSamples = nodeNumInt?.let { voltageHistory6hByNodeNum[it] }.orEmpty()
                .filter { it.voltage.isFinite() && it.voltage > 0f && it.timestampMs >= (nowMs - SILENT_WARNING_MS) }
                .sortedBy { it.timestampMs }
            val voltageDrop6hV = if (voltageSamples.size >= 2) {
                val earliest = voltageSamples.first().voltage
                val latest = voltageV ?: voltageSamples.last().voltage
                val drop = earliest - latest
                if (drop > VOLTAGE_DROP_6H_THRESHOLD_V) drop else null
            } else null

            if (voltageV != null && voltageV <= WARNING_VOLTAGE_THRESHOLD_V) {
                categories.add(TriageCategory.POWER_SOLAR)
                reasons.add(String.format(Locale.US, "%.2fV", voltageV))
                if (voltageV < CRITICAL_VOLTAGE_THRESHOLD_V) {
                    raiseSeverity(TriageSeverity.CRITICAL)
                } else {
                    raiseSeverity(TriageSeverity.WARNING)
                }
            }
            if (batteryPct != null && batteryPct <= LOW_BATTERY_THRESHOLD_PCT) {
                categories.add(TriageCategory.POWER_SOLAR)
                reasons.add("$batteryPct% Batt")
                raiseSeverity(TriageSeverity.WARNING)
            }
            if (voltageDrop6hV != null) {
                categories.add(TriageCategory.POWER_SOLAR)
                reasons.add(String.format(Locale.US, "-%.2fV / 6h", voltageDrop6hV))
                raiseSeverity(TriageSeverity.WARNING)
            }

            // 2) Silent / Offline Watch (favorite / router / infrastructure nodes)
            val isMonitoredInfra = !node.isSelf && isInfrastructureOrFavorite(node)
            val heardMs = maxOf(
                PlannedNodeEntity.normalizeTimestampMs(node.lastHeard) ?: 0L,
                nodeNumInt?.let { liveHeardMsByNodeNum[it] } ?: 0L
            )
            val silentAgeMs = if (isMonitoredInfra && heardMs > 0L) {
                (nowMs - heardMs).coerceAtLeast(0L).takeIf { it > SILENT_WARNING_MS }
            } else null

            if (silentAgeMs != null) {
                categories.add(TriageCategory.SILENT_OFFLINE)
                reasons.add("Silent ${formatDurationShort(silentAgeMs)}")
                if (silentAgeMs > SILENT_CRITICAL_MS) {
                    raiseSeverity(TriageSeverity.CRITICAL)
                } else {
                    raiseSeverity(TriageSeverity.WARNING)
                }
            }

            // 3) Weak RF Watch (direct neighbors: hopsAway == 0 && !viaMqtt)
            val isDirectNeighbor = !node.isSelf && !node.viaMqtt && node.hopsAway == 0
            val snrDb = node.snr?.takeIf { it.isFinite() }
            val chUtilPct = node.deviceMetrics?.channelUtilization?.takeIf { it.isFinite() }

            if (isDirectNeighbor && snrDb != null && snrDb < WEAK_SNR_THRESHOLD_DB) {
                categories.add(TriageCategory.WEAK_RF)
                reasons.add(String.format(Locale.US, "SNR %+.1f dB", snrDb))
                raiseSeverity(TriageSeverity.WARNING)
            }
            if (isDirectNeighbor && chUtilPct != null && chUtilPct > HIGH_CHUTIL_THRESHOLD_PCT) {
                categories.add(TriageCategory.WEAK_RF)
                reasons.add(String.format(Locale.US, "ChUtil %.0f%%", chUtilPct))
                raiseSeverity(TriageSeverity.WARNING)
            }

            val resolvedSeverity = severity ?: return@mapNotNull null
            val primaryCategory = when {
                resolvedSeverity == TriageSeverity.CRITICAL &&
                    voltageV != null && voltageV < CRITICAL_VOLTAGE_THRESHOLD_V -> TriageCategory.POWER_SOLAR
                resolvedSeverity == TriageSeverity.CRITICAL &&
                    silentAgeMs != null && silentAgeMs > SILENT_CRITICAL_MS -> TriageCategory.SILENT_OFFLINE
                else -> categories.first()
            }

            NodeTriageAlert(
                node = node,
                severity = resolvedSeverity,
                categories = categories,
                reasons = reasons,
                primaryCategory = primaryCategory,
                voltageV = voltageV,
                batteryPct = batteryPct,
                voltageDrop6hV = voltageDrop6hV,
                silentAgeMs = silentAgeMs,
                snrDb = snrDb,
                chUtilPct = chUtilPct
            )
        }.sortedWith(
            compareByDescending<NodeTriageAlert> { it.severity.rank }
                .thenByDescending { it.categories.size }
                .thenBy { it.voltageV ?: Float.MAX_VALUE }
                .thenByDescending { it.silentAgeMs ?: 0L }
                .thenBy { it.snrDb ?: Double.MAX_VALUE }
                .thenBy { it.node.displayShortName }
        )
    }

    fun filterAlerts(alerts: List<NodeTriageAlert>, filter: TriageFilter): List<NodeTriageAlert> =
        when (filter) {
            TriageFilter.ALL -> alerts
            TriageFilter.POWER_SOLAR -> alerts.filter { TriageCategory.POWER_SOLAR in it.categories }
            TriageFilter.SILENT_OFFLINE -> alerts.filter { TriageCategory.SILENT_OFFLINE in it.categories }
            TriageFilter.WEAK_RF -> alerts.filter { TriageCategory.WEAK_RF in it.categories }
        }

    fun isInfrastructureOrFavorite(node: MeshNode): Boolean {
        if (node.isFavorite) return true
        val role = node.role?.trim()?.uppercase(Locale.US).orEmpty()
        return role == "ROUTER" ||
            role == "ROUTER_LATE" ||
            role == "ROUTER_CLIENT" ||
            role == "REPEATER" ||
            role == "CLIENT_BASE" ||
            "ROUTER" in role ||
            "REPEATER" in role
    }

    fun formatDurationShort(durationMs: Long): String {
        val hours = durationMs / 3_600_000L
        if (hours >= 48L) {
            val days = hours / 24L
            return "${days}d"
        }
        return "${hours.coerceAtLeast(1L)}h"
    }
}
