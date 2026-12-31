package us.lemesh.nodedb.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import us.lemesh.nodedb.BuildConfig

object ProblemReport {
    const val ISSUES_URL = "https://github.com/LayeredLogistics/LEMesh-NodeDB-repo/issues/new"
    const val SUPPORT_EMAIL = "hello@lemesh.us"

    fun redactedDiagnostics(
        context: Context,
        extraNotes: String = "",
        recentLog: String = ""
    ): String {
        val metrics = context.resources.displayMetrics
        return buildString {
            appendLine("Mesh Horizon problem report")
            appendLine("App version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Package: ${BuildConfig.APPLICATION_ID}")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("Screen: ${metrics.widthPixels}x${metrics.heightPixels} @ ${metrics.densityDpi}dpi")
            if (extraNotes.isNotBlank()) {
                appendLine()
                appendLine("What happened:")
                appendLine(redact(extraNotes))
            }
            if (recentLog.isNotBlank()) {
                appendLine()
                appendLine("Recent log (redacted):")
                appendLine(redact(recentLog))
            }
        }
    }

    fun redact(raw: String): String {
        var text = raw
        text = COORD_REGEX.replace(text, "[location hidden]")
        text = SECRET_REGEX.replace(text, "$1=[hidden]")
        text = EMAIL_REGEX.replace(text, "[email hidden]")
        return text.take(4_000)
    }

    fun composeEmail(context: Context, body: String): Boolean {
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:$SUPPORT_EMAIL")
            putExtra(Intent.EXTRA_SUBJECT, "Mesh Horizon problem report")
            putExtra(Intent.EXTRA_TEXT, body)
        }
        return runCatching {
            context.startActivity(Intent.createChooser(intent, "Report a problem"))
            true
        }.getOrDefault(false)
    }

    fun openIssueLink(context: Context, body: String): Boolean {
        val uri = Uri.parse(ISSUES_URL).buildUpon()
            .appendQueryParameter("title", "Mesh Horizon problem")
            .appendQueryParameter("body", body)
            .build()
        return runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri))
            true
        }.getOrDefault(false)
    }

    private val COORD_REGEX = Regex("""-?\d{1,3}\.\d{3,}""")
    private val SECRET_REGEX = Regex(
        """(?i)(password|passwd|token|secret|psk|authorization)\s*[:=]\s*\S+"""
    )
    private val EMAIL_REGEX = Regex("""[A-Z0-9._%+-]+@[A-Z0-9.-]+\.[A-Z]{2,}""", RegexOption.IGNORE_CASE)
}
