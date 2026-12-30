package us.lemesh.nodedb.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import us.lemesh.nodedb.data.MeshAppRuntime
import us.lemesh.nodedb.data.WidgetSnapshotStore
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

object HorizonWidgetUpdater {
    private val lastUpdateMs = AtomicLong(0L)

    suspend fun refreshFromRuntime(context: Context, force: Boolean = false) {
        if (android.os.Build.FINGERPRINT.orEmpty().contains("robolectric", ignoreCase = true)) return
        val now = System.currentTimeMillis()
        if (!force && now - lastUpdateMs.get() < 10_000L) return
        lastUpdateMs.set(now)
        val app = context.applicationContext
        withContext(Dispatchers.IO) {
            val runtime = MeshAppRuntime.get(app)
            val store = WidgetSnapshotStore(app)
            val previous = store.read()
            val nodes = runCatching { runtime.nodePersistenceRepository.getAllNodesOnce() }.getOrDefault(emptyList())
            val snapshot = WidgetSnapshotStore.buildSnapshot(
                nodes = nodes,
                bleState = runtime.bleRepository.uiState.value,
                driveTestRecording = runtime.surveyTrailRecorder.state.value.isRecording,
                configuredFavoriteNum = store.configuredFavoriteNodeNum(),
                previousSamples = previous.channelUtilSamples,
                nowMs = now
            )
            store.write(snapshot)
            runCatching {
                val manager = GlanceAppWidgetManager(app)
                manager.getGlanceIds(FavoriteTelemetryWidget::class.java).forEach { glanceId ->
                    val widgetId = manager.getAppWidgetId(glanceId)
                    val widgetSnapshot = WidgetSnapshotStore.buildSnapshot(
                        nodes = nodes,
                        bleState = runtime.bleRepository.uiState.value,
                        driveTestRecording = runtime.surveyTrailRecorder.state.value.isRecording,
                        configuredFavoriteNum = store.configuredFavoriteNodeNum(widgetId),
                        previousSamples = previous.channelUtilSamples,
                        nowMs = now
                    )
                    store.writeFavoriteForWidget(widgetId, widgetSnapshot.favorite)
                }
            }
        }
        MeshStatusWidget().updateAll(app)
        FavoriteTelemetryWidget().updateAll(app)
        ChannelUtilWidget().updateAll(app)
        QuickActionsWidget().updateAll(app)
    }

    fun enqueuePeriodic(context: Context) {
        runCatching {
            val request = PeriodicWorkRequestBuilder<HorizonWidgetRefreshWorker>(15, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                "horizon_widget_refresh",
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}

class HorizonWidgetRefreshWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        return runCatching {
            HorizonWidgetUpdater.refreshFromRuntime(applicationContext, force = true)
            Result.success()
        }.getOrElse { Result.retry() }
    }
}
