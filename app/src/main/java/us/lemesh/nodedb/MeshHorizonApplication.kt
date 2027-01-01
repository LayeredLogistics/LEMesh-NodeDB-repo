package us.lemesh.nodedb

import android.app.Application
import us.lemesh.nodedb.data.CrashLaunchGate
import us.lemesh.nodedb.data.CrashReportStore

class MeshHorizonApplication : Application() {
    override fun onCreate() {
        installCrashCatcher()
        super.onCreate()
        runCatching { CrashLaunchGate.markLaunchStarted(this) }
    }

    private fun installCrashCatcher() {
        val store = CrashReportStore.from(this)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { store.writeUncaughtException(thread, error) }
            runCatching { CrashLaunchGate.markCrashed(this) }
            previous?.uncaughtException(thread, error)
        }
    }
}
