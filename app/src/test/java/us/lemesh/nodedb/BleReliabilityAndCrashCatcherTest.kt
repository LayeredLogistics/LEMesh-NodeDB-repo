package us.lemesh.nodedb

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import us.lemesh.nodedb.data.BleConnectionStatus
import us.lemesh.nodedb.data.BleGattOperationQueue
import us.lemesh.nodedb.data.BleLinkDiagnostics
import us.lemesh.nodedb.data.BleScanThrottle
import us.lemesh.nodedb.data.CrashReportStore
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BleReliabilityAndCrashCatcherTest {

    private lateinit var crashDir: File

    @Before
    fun isolateCrashStore() {
        crashDir = File.createTempFile("crash_store", "dir").apply {
            delete()
            mkdirs()
        }
    }

    @After
    fun clearCrashStore() {
        if (::crashDir.isInitialized) {
            crashDir.deleteRecursively()
        }
    }

    @Test
    fun gattOperationQueue_runsOperationsSerially() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val queue = BleGattOperationQueue(scope)
        val inFlight = AtomicInteger(0)
        val maxInFlight = AtomicInteger(0)
        val order = mutableListOf<Int>()

        val jobs = (1..6).map { index ->
            async {
                queue.execute {
                    val now = inFlight.incrementAndGet()
                    maxInFlight.updateAndGet { current -> maxOf(current, now) }
                    delay(25)
                    synchronized(order) { order.add(index) }
                    inFlight.decrementAndGet()
                    index
                }
            }
        }
        val results = jobs.awaitAll()
        queue.close()
        scope.cancel()

        assertEquals(listOf(1, 2, 3, 4, 5, 6), results)
        assertEquals(1, maxInFlight.get())
        assertEquals(listOf(1, 2, 3, 4, 5, 6), order)
    }

    @Test
    fun gattOperationQueue_propagatesFailuresWithoutBlockingLaterOps() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val queue = BleGattOperationQueue(scope)
        val first = async {
            runCatching {
                queue.execute<Int> { error("gatt op failed") }
            }
        }
        val second = async {
            queue.execute { 42 }
        }
        assertTrue(first.await().isFailure)
        assertEquals(42, second.await())
        queue.close()
        scope.cancel()
    }

    @Test
    fun transientGattBackoff_growsForStatus133_8_19() {
        assertEquals(0L, BleLinkDiagnostics.transientFailureBackoffMs(0, 1))
        assertEquals(750L, BleLinkDiagnostics.transientFailureBackoffMs(133, 0))
        assertEquals(1_500L, BleLinkDiagnostics.transientFailureBackoffMs(8, 1))
        assertEquals(3_000L, BleLinkDiagnostics.transientFailureBackoffMs(19, 2))
        assertEquals(12_000L, BleLinkDiagnostics.transientFailureBackoffMs(133, 8))
        assertTrue(BleLinkDiagnostics.isTransientGattFailure(22))
        assertFalse(BleLinkDiagnostics.isTransientGattFailure(0))
    }

    @Test
    fun connectionReason_includesGattStatusOnReconnect() {
        val reason = BleLinkDiagnostics.formatConnectionReason(
            status = BleConnectionStatus.RECONNECTING,
            gattStatus = 8,
            lastError = null,
            reconnectAttempt = 2
        )
        assertEquals("Reconnecting: link lost (status 8)", reason)

        val gatt133 = BleLinkDiagnostics.formatConnectionReason(
            status = BleConnectionStatus.RECONNECTING,
            gattStatus = 133,
            lastError = null
        )
        assertEquals("Reconnecting: GATT error (status 133)", gatt133)
    }

    @Test
    fun scanThrottle_capsStartsInsideThirtySecondWindow() {
        val throttle = BleScanThrottle(windowMs = 30_000L, maxStarts = 4)
        assertTrue(throttle.tryAcquire(1_000L))
        assertTrue(throttle.tryAcquire(2_000L))
        assertTrue(throttle.tryAcquire(3_000L))
        assertTrue(throttle.tryAcquire(4_000L))
        assertFalse(throttle.tryAcquire(5_000L))
        assertTrue(throttle.tryAcquire(31_500L))
    }

    @Test
    fun crashReportStore_writesMetadataAndCapsToLastThree() {
        crashDir.listFiles()?.forEach { it.delete() }
        var now = 1_700_000_000_000L
        val store = CrashReportStore(
            directory = crashDir,
            clockMs = { now },
            versionName = "67.0",
            versionCode = 67,
            deviceModel = "samsung SM-F968U",
            androidVersion = "16 (SDK 36)"
        )

        repeat(4) { index ->
            now += 1_000L
            store.writeUncaughtException(
                Thread.currentThread(),
                IllegalStateException("boom-$index")
            )
        }

        val reports = store.listReports()
        assertEquals(3, reports.size)
        val latest = store.latestReport()
        assertNotNull(latest)
        assertTrue(latest!!.body.contains("App version: 67.0 (67)"))
        assertTrue(latest.body.contains("Device: samsung SM-F968U"))
        assertTrue(latest.body.contains("Android: 16 (SDK 36)"))
        assertTrue(latest.body.contains("boom-3"))
        assertFalse(reports.any { it.body.contains("boom-0") })

        val prompt = store.consumeLatestForPrompt()
        assertNotNull(prompt)
        assertNull(store.consumeLatestForPrompt())

        now += 1_000L
        store.writeCoroutineException("mesh-app-runtime", RuntimeException("scope failed"))
        assertEquals(3, store.listReports().size)
        assertTrue(store.latestReport()!!.body.contains("Kind: coroutine"))
        assertTrue(store.listReports().any { it.body.contains("Kind: uncaught") })
        store.writeCoroutineException(
            "mesh-app-runtime",
            android.database.sqlite.SQLiteDatabaseLockedException("database is locked")
        )
        assertEquals(3, store.listReports().size)
    }

    @Test
    fun crashCatcher_chainsPreviousHandlerAfterWritingFile() {
        crashDir.listFiles()?.forEach { it.delete() }
        val store = CrashReportStore(
            directory = crashDir,
            versionName = "67.0",
            versionCode = 67,
            deviceModel = "Pixel",
            androidVersion = "15 (SDK 35)"
        )
        val previousCalled = CompletableDeferred<Boolean>()
        val previous = Thread.UncaughtExceptionHandler { _, _ ->
            previousCalled.complete(true)
        }
        val handler = Thread.UncaughtExceptionHandler { thread, error ->
            store.writeUncaughtException(thread, error)
            previous.uncaughtException(thread, error)
        }
        handler.uncaughtException(Thread.currentThread(), IllegalArgumentException("handler-test"))
        assertTrue(previousCalled.isCompleted)
        assertTrue(store.latestReport()!!.body.contains("handler-test"))
    }
}
