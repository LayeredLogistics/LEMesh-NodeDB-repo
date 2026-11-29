package us.lemesh.nodedb.data

import androidx.compose.ui.graphics.Color

object TimeUtils {

    val STATUS_EMERALD = Color(0xFF10B981)
    val STATUS_SLATE = Color(0xFF94A3B8)
    val STATUS_AMBER = Color(0xFFF59E0B)

    const val FIFTEEN_MINUTES_MS = 15L * 60_000L
    const val SIXTY_MINUTES_MS = 60L * 60_000L

    fun formatLastHeard(
        lastHeardMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        compact: Boolean = false
    ): String {
        if (lastHeardMs <= 0L) return "Never heard"
        val elapsedMs = (nowMs - lastHeardMs).coerceAtLeast(0L)
        return when {
            elapsedMs < 60_000L -> {
                if (compact) "Last heard <1m ago" else "Last heard <1 min ago"
            }
            elapsedMs < 3_600_000L -> {
                val mins = elapsedMs / 60_000L
                if (compact) {
                    "Last heard ${mins}m ago"
                } else {
                    "Last heard $mins ${if (mins == 1L) "minute" else "minutes"} ago"
                }
            }
            elapsedMs < 86_400_000L -> {
                val hours = elapsedMs / 3_600_000L
                val remMins = (elapsedMs % 3_600_000L) / 60_000L
                "Last heard ${hours}h ${remMins}m ago"
            }
            else -> {
                val days = elapsedMs / 86_400_000L
                val remHours = (elapsedMs % 86_400_000L) / 3_600_000L
                "Last heard ${days}d ${remHours}h ago"
            }
        }
    }

    fun formatMetricFreshness(
        timestampMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): String {
        if (timestampMs <= 0L) return "—"
        val elapsedMs = (nowMs - timestampMs).coerceAtLeast(0L)
        return when {
            elapsedMs < 60_000L -> "Live"
            elapsedMs < 3_600_000L -> "${elapsedMs / 60_000L}m ago"
            elapsedMs < 86_400_000L -> "${elapsedMs / 3_600_000L}h ago"
            else -> "${elapsedMs / 86_400_000L}d ago"
        }
    }

    fun lastHeardStatusColor(
        lastHeardMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): Color {
        if (lastHeardMs <= 0L) return STATUS_AMBER
        val elapsedMs = (nowMs - lastHeardMs).coerceAtLeast(0L)
        return when {
            elapsedMs < FIFTEEN_MINUTES_MS -> STATUS_EMERALD
            elapsedMs <= SIXTY_MINUTES_MS -> STATUS_SLATE
            else -> STATUS_AMBER
        }
    }
}

fun lastHeardStatusColor(
    lastHeardMs: Long,
    nowMs: Long = System.currentTimeMillis()
): Color = TimeUtils.lastHeardStatusColor(lastHeardMs = lastHeardMs, nowMs = nowMs)
