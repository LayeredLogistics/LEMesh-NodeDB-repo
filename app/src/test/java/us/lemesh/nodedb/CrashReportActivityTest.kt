package us.lemesh.nodedb

import android.content.Context
import android.widget.Button
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import us.lemesh.nodedb.data.CrashLaunchGate
import us.lemesh.nodedb.data.CrashReportStore
import us.lemesh.nodedb.data.PacketTickerStore

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CrashReportActivityTest {
    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun crashScreenShowsStackAndActionsWithoutCompose() {
        val store = CrashReportStore.from(context)
        store.writeUncaughtException(Thread.currentThread(), IllegalStateException("launch-boom"))
        CrashLaunchGate.markLaunchStarted(context, nowMs = 1_000L)
        CrashLaunchGate.markCrashed(context, nowMs = 2_000L)

        val activity = Robolectric.buildActivity(CrashReportActivity::class.java).setup().get()
        val texts = mutableListOf<String>()
        collectText(activity.window.decorView, texts)
        assertTrue(texts.any { it.contains("launch-boom") })
        assertTrue(texts.any { it == "Share" })
        assertTrue(texts.any { it == "Copy" })
        assertTrue(texts.any { it == "Open app anyway" })
        assertTrue(texts.any { it == "Reset saved UI state" })
        assertFalse(activity.isFinishing)
    }

    @Test
    fun earlyCrashRoutesBeforeComposeAndResetLeavesNodePrefsAlone() {
        val store = CrashReportStore.from(context)
        store.writeUncaughtException(Thread.currentThread(), RuntimeException("early"))
        CrashLaunchGate.markLaunchStarted(context, 10_000L)
        CrashLaunchGate.markCrashed(context, 12_000L)
        assertTrue(CrashLaunchGate.shouldShowCrashScreen(context))

        context.getSharedPreferences("lemesh_ble_sync_prefs", Context.MODE_PRIVATE)
            .edit().putString("keep", "node-radio").commit()
        PacketTickerStore(context).setEnabled(true)
        CrashLaunchGate.resetSavedUiState(context)
        assertFalse(PacketTickerStore(context).isEnabled())
        assertTrue(
            context.getSharedPreferences("lemesh_ble_sync_prefs", Context.MODE_PRIVATE)
                .getString("keep", null) == "node-radio"
        )
    }

    @Test
    fun mainActivityOpensCrashScreenInsteadOfComposeAfterLaunchCrash() {
        CrashReportStore.from(context).writeUncaughtException(
            Thread.currentThread(),
            IllegalStateException("compose-never-started")
        )
        CrashLaunchGate.markLaunchStarted(context, 1_000L)
        CrashLaunchGate.markCrashed(context, 1_500L)

        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        ShadowLooper.idleMainLooper()
        assertTrue(controller.get().isFinishing)
        val next = org.robolectric.Shadows.shadowOf(controller.get()).nextStartedActivity
        assertNotNull(next)
        assertTrue(next.component?.className == CrashReportActivity::class.java.name)
        controller.destroy()
    }

    private fun collectText(view: android.view.View, out: MutableList<String>) {
        when (view) {
            is TextView -> out += view.text?.toString().orEmpty()
            is Button -> out += view.text?.toString().orEmpty()
        }
        if (view is android.view.ViewGroup) {
            for (i in 0 until view.childCount) collectText(view.getChildAt(i), out)
        }
    }
}
