package us.lemesh.nodedb

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import us.lemesh.nodedb.data.CrashLaunchGate
import us.lemesh.nodedb.data.CrashReportStore

/**
 * Plain View crash screen. It must not touch Compose, so it can still open when
 * MainActivity or the Compose runtime is what crashed.
 */
class CrashReportActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = CrashReportStore.from(this)
        val report = store.peekUnconsumedUncaught() ?: store.latestUncaughtReport()
        val body = report?.body ?: "No crash report was saved."

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#061018"))
            setPadding(32, 48, 32, 32)
        }
        root.addView(TextView(this).apply {
            text = "Mesh Horizon closed unexpectedly"
            setTextColor(Color.WHITE)
            textSize = 20f
        })
        root.addView(TextView(this).apply {
            text = "The previous launch crashed. Share or copy the stack trace, then open the app or reset saved screen state. Node data is not deleted."
            setTextColor(Color.parseColor("#C5D0DC"))
            textSize = 14f
            setPadding(0, 16, 0, 16)
        })
        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        scroll.addView(TextView(this).apply {
            text = body
            setTextColor(Color.parseColor("#E6EDF5"))
            textSize = 12f
            setTextIsSelectable(true)
        })
        root.addView(scroll)
        root.addView(button("Share") { share(body) })
        root.addView(button("Copy") { copy(body) })
        root.addView(button("Open app anyway") { openApp(store) })
        root.addView(button("Reset saved UI state") {
            CrashLaunchGate.resetSavedUiState(this)
            openApp(store)
        })
        setContentView(root)
    }

    private fun button(label: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            setOnClickListener { onClick() }
        }
    }

    private fun share(body: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Mesh Horizon crash report")
            putExtra(Intent.EXTRA_TEXT, body)
        }
        runCatching { startActivity(Intent.createChooser(send, "Share crash report")) }
    }

    private fun copy(body: String) {
        val clipboard = getSystemService(CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText("Mesh Horizon crash report", body))
    }

    private fun openApp(store: CrashReportStore) {
        store.dismissPrompt()
        startActivity(
            Intent(this, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_SKIP_CRASH_SCREEN, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
        finish()
    }
}
