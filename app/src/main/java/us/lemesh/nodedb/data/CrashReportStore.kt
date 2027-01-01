package us.lemesh.nodedb.data

import android.content.Context
import android.os.Build
import us.lemesh.nodedb.BuildConfig
import java.io.File
import java.io.FileOutputStream
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicLong

data class CrashReport(
    val fileName: String,
    val timestampMs: Long,
    val body: String
)

/**
 * App-private crash files. No network upload. Caps stored reports to [MAX_REPORTS].
 */
class CrashReportStore(
    private val directory: File,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val versionName: String = BuildConfig.VERSION_NAME,
    private val versionCode: Int = BuildConfig.VERSION_CODE,
    private val deviceModel: String = "${Build.MANUFACTURER} ${Build.MODEL}",
    private val androidVersion: String = "${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})"
) {
    private val writeSeq = AtomicLong(seedSequence())

    fun writeUncaughtException(thread: Thread, error: Throwable): File {
        return writeReport(
            kind = "uncaught",
            threadName = thread.name,
            error = error
        )
    }

    fun writeCoroutineException(scopeName: String, error: Throwable): File? {
        if (error is android.database.sqlite.SQLiteDatabaseLockedException) return null
        return writeReport(
            kind = "coroutine",
            threadName = scopeName,
            error = error
        )
    }

    fun latestReport(): CrashReport? = listReports().firstOrNull()

    fun latestUncaughtReport(): CrashReport? =
        listReports().firstOrNull { it.body.contains("Kind: uncaught") }

    fun listReports(): List<CrashReport> {
        val files = reportFiles()
        return files.mapNotNull { file ->
            val body = runCatching { file.readText() }.getOrNull() ?: return@mapNotNull null
            CrashReport(
                fileName = file.name,
                timestampMs = file.lastModified(),
                body = body
            )
        }
    }

    fun consumeLatestForPrompt(): CrashReport? {
        val latest = latestUncaughtReport() ?: return null
        if (alreadyShown(latest.fileName)) return null
        markShown(latest.fileName)
        return latest
    }

    fun peekUnconsumedUncaught(): CrashReport? {
        val latest = latestUncaughtReport() ?: return null
        if (alreadyShown(latest.fileName)) return null
        return latest
    }

    fun dismissPrompt() {
        val latest = latestUncaughtReport() ?: return
        markShown(latest.fileName)
    }

    fun formatShareText(report: CrashReport? = latestReport()): String = report?.body.orEmpty()

    private fun alreadyShown(fileName: String): Boolean {
        val marker = File(directory, PROMPT_MARKER)
        val alreadyShown = runCatching { marker.readText().trim() }.getOrNull()
        return alreadyShown == fileName
    }

    private fun markShown(fileName: String) {
        runCatching { writeSynced(File(directory, PROMPT_MARKER), fileName) }
    }

    private fun writeReport(kind: String, threadName: String, error: Throwable): File {
        directory.mkdirs()
        val now = clockMs()
        val stamp = formatStamp(now)
        val seq = writeSeq.incrementAndGet()
        val file = File(directory, "crash_${stamp}_${seq.toString().padStart(6, '0')}_$kind.txt")
        val stack = StringWriter().also { writer ->
            error.printStackTrace(PrintWriter(writer))
        }.toString().take(MAX_STACK_CHARS)
        val body = buildString {
            appendLine("Mesh Horizon crash report")
            appendLine("Kind: $kind")
            appendLine("Timestamp: ${formatIso(now)}")
            appendLine("App version: $versionName ($versionCode)")
            appendLine("Device: $deviceModel")
            appendLine("Android: $androidVersion")
            appendLine("Thread: $threadName")
            appendLine()
            append(stack)
        }.take(MAX_REPORT_CHARS)
        writeSynced(file, body)
        file.setLastModified(now)
        trimOldReports()
        return file
    }

    private fun writeSynced(file: File, body: String) {
        file.parentFile?.mkdirs()
        FileOutputStream(file).use { output ->
            output.write(body.toByteArray(Charsets.UTF_8))
            output.flush()
            output.fd.sync()
        }
    }

    private fun reportFiles(): List<File> {
        if (!directory.isDirectory) return emptyList()
        return directory.listFiles { file ->
            file.isFile && file.name.startsWith("crash_") && file.name.endsWith(".txt")
        }?.sortedWith(
            compareByDescending<File> { reportSequence(it.name) }
                .thenByDescending { reportStamp(it.name) }
                .thenByDescending { it.name }
        ).orEmpty()
    }

    private fun reportStamp(fileName: String): String {
        val parts = fileName.removePrefix("crash_").removeSuffix(".txt").split('_')
        return parts.take(3).joinToString("_")
    }

    private fun reportSequence(fileName: String): Long {
        val parts = fileName.removePrefix("crash_").removeSuffix(".txt").split('_')
        return parts.getOrNull(3)?.toLongOrNull() ?: 0L
    }

    private fun seedSequence(): Long {
        return reportFiles().maxOfOrNull { reportSequence(it.name) } ?: 0L
    }

    private fun formatStamp(nowMs: Long): String {
        val formatter = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return formatter.format(Date(nowMs))
    }

    private fun formatIso(nowMs: Long): String {
        synchronized(ISO_STAMP) {
            return ISO_STAMP.format(Date(nowMs))
        }
    }

    private fun trimOldReports() {
        reportFiles().drop(MAX_REPORTS).forEach { old ->
            runCatching { old.delete() }
        }
    }

    companion object {
        const val MAX_REPORTS = 3
        const val DIR_NAME = "crash_reports"
        private const val PROMPT_MARKER = "last_prompted_crash.txt"
        private const val MAX_STACK_CHARS = 12_000
        private const val MAX_REPORT_CHARS = 16_000

        private val ISO_STAMP = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }

        fun from(context: Context): CrashReportStore =
            CrashReportStore(File(context.applicationContext.filesDir, DIR_NAME))
    }
}
