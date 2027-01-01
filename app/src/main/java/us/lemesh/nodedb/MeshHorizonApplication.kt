package us.lemesh.nodedb

import android.app.Application
import us.lemesh.nodedb.data.CrashReportStore

class MeshHorizonApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        installCrashCatcher()
    }

    private fun installCrashCatcher() {
        val store = CrashReportStore.from(this)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { store.writeUncaughtException(thread, error) }
            previous?.uncaughtException(thread, error)
        }
    }
}
