package us.lemesh.nodedb.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import us.lemesh.nodedb.data.CrashReport
import us.lemesh.nodedb.data.CrashReportStore

@Composable
fun CrashReportHost() {
    val context = LocalContext.current
    val store = remember { CrashReportStore.from(context) }
    var pending by remember { mutableStateOf(runCatching { store.consumeLatestForPrompt() }.getOrNull()) }
    val report = pending ?: return
    CrashReportDialog(
        report = report,
        onShare = { shareCrashReport(context, report.body) },
        onCopy = { copyCrashReport(context, report.body) },
        onDismiss = {
            store.dismissPrompt()
            pending = null
        }
    )
}

@Composable
fun CrashReportDialog(
    report: CrashReport,
    onShare: () -> Unit,
    onCopy: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("crash_report_dialog"),
        title = { Text("Mesh Horizon closed unexpectedly last time") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 240.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("A crash report was saved on this phone. Share or copy it if you want help diagnosing the close.")
            }
        },
        confirmButton = {
            TextButton(
                onClick = onShare,
                modifier = Modifier.testTag("crash_report_share")
            ) { Text("Share report") }
        },
        dismissButton = {
            TextButton(
                onClick = onCopy,
                modifier = Modifier.testTag("crash_report_copy")
            ) { Text("Copy") }
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("crash_report_dismiss")
            ) { Text("Dismiss") }
        }
    )
}

internal fun shareCrashReport(context: Context, body: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "Mesh Horizon crash report")
        putExtra(Intent.EXTRA_TEXT, body)
    }
    runCatching {
        context.startActivity(Intent.createChooser(send, "Share crash report"))
    }
}

internal fun copyCrashReport(context: Context, body: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("Mesh Horizon crash report", body))
}
