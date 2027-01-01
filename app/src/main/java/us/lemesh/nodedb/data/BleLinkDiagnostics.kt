package us.lemesh.nodedb.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

/**
 * BLE connection-state reasons, transient GATT backoff, scan throttling, and a
 * lightweight in-memory event log for diagnostics / Developer mode.
 */
object BleLinkDiagnostics {
    const val GATT_SUCCESS = 0
    const val GATT_CONN_TIMEOUT_STATUS = 8
    const val GATT_CONN_TERMINATE_PEER_USER = 19
    const val GATT_CONN_TERMINATE_LOCAL_HOST = 22
    const val GATT_ERROR_STATUS = 133

    const val MAX_EVENT_LOG_LINES = 80
    const val SCAN_WINDOW_MS = 30_000L
    const val MAX_SCANS_PER_WINDOW = 4

    fun isTransientGattFailure(status: Int?): Boolean =
        status == GATT_ERROR_STATUS ||
            status == GATT_CONN_TIMEOUT_STATUS ||
            status == GATT_CONN_TERMINATE_PEER_USER ||
            status == GATT_CONN_TERMINATE_LOCAL_HOST

    /**
     * Extra wait after status 133 / 8 / 19 / 22 so the Android BLE stack can release
     * the previous client interface before the next connectGatt.
     */
    fun transientFailureBackoffMs(status: Int?, consecutiveTransientFailures: Int): Long {
        if (!isTransientGattFailure(status)) return 0L
        val shift = consecutiveTransientFailures.coerceIn(0, 4)
        return (750L shl shift).coerceAtMost(12_000L)
    }

    fun gattStatusLabel(status: Int): String = when (status) {
        GATT_CONN_TIMEOUT_STATUS -> "link lost (status 8)"
        GATT_CONN_TERMINATE_PEER_USER -> "peer disconnected (status 19)"
        GATT_CONN_TERMINATE_LOCAL_HOST -> "local disconnect (status 22)"
        GATT_ERROR_STATUS -> "GATT error (status 133)"
        else -> "status $status"
    }

    fun formatConnectionReason(
        status: BleConnectionStatus,
        gattStatus: Int?,
        lastError: String?,
        reconnectAttempt: Int = 0
    ): String? {
        val statusPart = gattStatus?.takeIf { it != GATT_SUCCESS }?.let(::gattStatusLabel)
        return when (status) {
            BleConnectionStatus.RECONNECTING -> {
                val detail = statusPart
                    ?: lastError?.takeIf { it.isNotBlank() }
                    ?: if (reconnectAttempt > 0) "retry #$reconnectAttempt" else "link lost"
                "Reconnecting: $detail"
            }
            BleConnectionStatus.CONNECTING -> statusPart?.let { "Connecting: $it" } ?: "Connecting"
            BleConnectionStatus.SYNCING -> "Syncing NodeDB"
            BleConnectionStatus.CONNECTED -> "Connected"
            BleConnectionStatus.SCANNING -> "Scanning"
            BleConnectionStatus.OFFLINE -> lastError?.takeIf { it.isNotBlank() }
        }
    }
}

internal class BleEventLog(private val maxLines: Int = BleLinkDiagnostics.MAX_EVENT_LOG_LINES) {
    private val lock = Any()
    private val lines = ArrayDeque<String>(maxLines)
    private val sequence = AtomicInteger(0)
    private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    fun append(message: String, nowMs: Long = System.currentTimeMillis()): List<String> {
        val line = "${timeFormat.format(Date(nowMs))} #${sequence.incrementAndGet()} $message"
        synchronized(lock) {
            if (lines.size >= maxLines) {
                lines.removeFirst()
            }
            lines.addLast(line)
            return lines.toList()
        }
    }

    fun snapshot(): List<String> = synchronized(lock) { lines.toList() }

    fun clear() {
        synchronized(lock) { lines.clear() }
    }
}

/**
 * Samsung and other OEMs throttle BLE scans to about 5 starts per 30 seconds.
 * Stay under that budget so reconnects can still connect by address.
 */
internal class BleScanThrottle(
    private val windowMs: Long = BleLinkDiagnostics.SCAN_WINDOW_MS,
    private val maxStarts: Int = BleLinkDiagnostics.MAX_SCANS_PER_WINDOW
) {
    private val lock = Any()
    private val starts = ArrayDeque<Long>()

    fun tryAcquire(nowMs: Long): Boolean {
        synchronized(lock) {
            while (starts.isNotEmpty() && nowMs - starts.first() >= windowMs) {
                starts.removeFirst()
            }
            if (starts.size >= maxStarts) return false
            starts.addLast(nowMs)
            return true
        }
    }

    fun reset() {
        synchronized(lock) { starts.clear() }
    }
}
