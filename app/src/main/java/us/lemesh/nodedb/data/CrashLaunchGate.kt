package us.lemesh.nodedb.data

import android.content.Context
import java.io.File
import java.io.FileOutputStream

/**
 * Decides whether the next cold start must show the plain crash screen before Compose.
 * A crash within [EARLY_CRASH_MS] of launch, or two crashed launches in a row, always qualifies.
 * Any unconsumed uncaught report also qualifies so a Compose crash can still be shared.
 */
object CrashLaunchGate {
    const val EARLY_CRASH_MS = 5_000L
    private const val STATE_FILE = "launch_guard.txt"

    fun markLaunchStarted(context: Context, nowMs: Long = System.currentTimeMillis()) {
        val state = read(context)
        write(
            context,
            state.copy(
                launchStartedAtMs = nowMs,
                launchInProgress = true
            )
        )
    }

    fun markLaunchHealthy(context: Context) {
        val state = read(context)
        write(
            context,
            state.copy(
                launchInProgress = false,
                consecutiveCrashLaunches = 0
            )
        )
    }

    fun markCrashed(context: Context, nowMs: Long = System.currentTimeMillis()) {
        val state = read(context)
        val early = state.launchStartedAtMs > 0L && nowMs - state.launchStartedAtMs <= EARLY_CRASH_MS
        val consecutive = if (state.launchInProgress) state.consecutiveCrashLaunches + 1 else state.consecutiveCrashLaunches
        write(
            context,
            state.copy(
                launchInProgress = false,
                lastCrashAtMs = nowMs,
                lastCrashWasEarly = early,
                consecutiveCrashLaunches = consecutive.coerceAtLeast(1)
            )
        )
    }

    fun shouldShowCrashScreen(context: Context): Boolean {
        val report = CrashReportStore.from(context).peekUnconsumedUncaught() ?: return false
        if (report.body.isBlank()) return false
        val state = read(context)
        return state.lastCrashWasEarly || state.consecutiveCrashLaunches >= 2 || report.body.contains("Kind: uncaught")
    }

    fun resetSavedUiState(context: Context) {
        val app = context.applicationContext
        app.getSharedPreferences(PacketTickerStore.PREFS, Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE).edit().clear().commit()
        // Saved instance state lives with the task. Drop only UI preference files.
        File(app.applicationInfo.dataDir, "shared_prefs/$UI_PREFS.xml").delete()
    }

    private fun read(context: Context): LaunchGuardState {
        val file = stateFile(context)
        val lines = runCatching { file.readLines() }.getOrDefault(emptyList())
        fun value(prefix: String): String? = lines.firstOrNull { it.startsWith(prefix) }?.substringAfter('=')
        return LaunchGuardState(
            launchStartedAtMs = value("launchStartedAtMs")?.toLongOrNull() ?: 0L,
            launchInProgress = value("launchInProgress") == "true",
            lastCrashAtMs = value("lastCrashAtMs")?.toLongOrNull() ?: 0L,
            lastCrashWasEarly = value("lastCrashWasEarly") == "true",
            consecutiveCrashLaunches = value("consecutiveCrashLaunches")?.toIntOrNull() ?: 0
        )
    }

    private fun write(context: Context, state: LaunchGuardState) {
        val body = buildString {
            appendLine("launchStartedAtMs=${state.launchStartedAtMs}")
            appendLine("launchInProgress=${state.launchInProgress}")
            appendLine("lastCrashAtMs=${state.lastCrashAtMs}")
            appendLine("lastCrashWasEarly=${state.lastCrashWasEarly}")
            appendLine("consecutiveCrashLaunches=${state.consecutiveCrashLaunches}")
        }
        val file = stateFile(context)
        file.parentFile?.mkdirs()
        FileOutputStream(file).use { output ->
            output.write(body.toByteArray(Charsets.UTF_8))
            output.flush()
            output.fd.sync()
        }
    }

    private fun stateFile(context: Context): File =
        File(context.applicationContext.filesDir, "${CrashReportStore.DIR_NAME}/$STATE_FILE")

    private data class LaunchGuardState(
        val launchStartedAtMs: Long,
        val launchInProgress: Boolean,
        val lastCrashAtMs: Long,
        val lastCrashWasEarly: Boolean,
        val consecutiveCrashLaunches: Int
    )

    const val UI_PREFS = "mesh_horizon_ui_prefs"
}
