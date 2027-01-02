package us.lemesh.nodedb

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import us.lemesh.nodedb.data.MeshAppRuntime
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.PublicExperienceStore
import us.lemesh.nodedb.network.LemApiRuntimeFlags
import us.lemesh.nodedb.network.LemHttpGetter
import us.lemesh.nodedb.network.LemHttpResult
import us.lemesh.nodedb.network.LemReadApiParser
import us.lemesh.nodedb.ui.CommunityCoverageOverlay
import us.lemesh.nodedb.ui.state.NodeInventoryState
import java.net.URI
import java.util.concurrent.CopyOnWriteArrayList

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w673dp-h841dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LaunchCrashLiveApiTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private val uncaught = CopyOnWriteArrayList<Throwable>()
    private var previousHandler: Thread.UncaughtExceptionHandler? = null

    @Before
    fun installLiveFixtures() {
        uncaught.clear()
        previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, error ->
            // Robolectric Room can emit SQLITE_BUSY from the invalidation tracker while
            // launch tests share one process database. That does not finish the activity.
            if (error is android.database.sqlite.SQLiteDatabaseLockedException) return@setDefaultUncaughtExceptionHandler
            uncaught += error
        }
        LemApiRuntimeFlags.httpGetter = LiveLemFixtureGetter()
        LemApiRuntimeFlags.forceApiPoll = true
        context.getSharedPreferences(PublicExperienceStore.PREFS_NAME, Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @After
    fun clearLiveFixtures() {
        LemApiRuntimeFlags.httpGetter = null
        LemApiRuntimeFlags.forceApiPoll = false
        Thread.setDefaultUncaughtExceptionHandler(previousHandler)
    }

    @Test
    fun freshInstall_mainActivitySurvivesLiveBackfill() {
        PublicExperienceStore(context).initialize()
        launchAndBackfill()
    }

    @Test
    fun upgradedInstall_coldLaunchAndRecreateSurviveSavedState() {
        seedUpgradedInstall()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            ShadowLooper.idleMainLooper()
            scenario.onActivity { activity ->
                assertFalse(activity.isFinishing)
                assertFalse(activity.isDestroyed)
            }
            scenario.recreate()
            ShadowLooper.idleMainLooper()
            scenario.onActivity { activity ->
                assertFalse("Activity finished after upgraded recreate", activity.isFinishing)
                assertFalse(activity.isDestroyed)
            }
        }
        if (uncaught.isNotEmpty()) {
            fail("Uncaught exception during upgraded cold launch: ${uncaught.first()}\n${uncaught.first().stackTraceToString()}")
        }
    }

    @Test
    fun upgradedInstall_mainActivitySurvivesLiveBackfill() {
        seedExistingNodeDb()
        val store = PublicExperienceStore(context)
        store.initialize()
        store.setOnboardingCompleted(true)
        launchAndBackfill()
    }

    @Test
    fun throwingNetwork_mainActivityStillLaunches() {
        LemApiRuntimeFlags.httpGetter = LemHttpGetter { throw java.io.IOException("offline") }
        PublicExperienceStore(context).initialize()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            ShadowLooper.idleMainLooper()
            MeshAppRuntime.get(context).lemNetworkRepository.refreshApi()
            ShadowLooper.idleMainLooper()
            Thread.sleep(300)
            ShadowLooper.idleMainLooper()
            scenario.onActivity { activity ->
                assertFalse(activity.isFinishing)
                assertFalse(activity.isDestroyed)
            }
        }
        if (uncaught.isNotEmpty()) {
            fail("Uncaught exception after network failure: ${uncaught.first()}\n${uncaught.first().stackTraceToString()}")
        }
    }

    @Test
    fun liveFixtures_parseMergeAndDrawCoverageWithoutThrowing() {
        val nodesJson = readFixture("lemesh-live/nodes.json")
        val nodes = LemReadApiParser.parseNodes(nodesJson)
        assertTrue(nodes.size >= 20)
        assertTrue(nodes.any { it.latitude == null && it.longitude == null })
        assertTrue(nodes.any { it.longName?.endsWith(" ") == true })
        val merged = NodeInventoryState.mergeLiveTelemetryUpdates(emptyList(), nodes)
        assertTrue(merged.isNotEmpty())

        val links = LemReadApiParser.parseLinks(readFixture("lemesh-live/links.json"))
        assertTrue(links.isNotEmpty())
        assertTrue(links.any { it.snrDb < 0f })

        val cells = LemReadApiParser.parseCoverage(readFixture("lemesh-live/coverage.json"))
        assertTrue(cells.any { it.snrAvg == null && it.h3.startsWith("hex:") })

        val traces = LemReadApiParser.parseTraceroutes(readFixture("lemesh-live/traceroutes.json"))
        assertTrue(traces.isEmpty())

        val mapView = MapView(context)
        mapView.layout(0, 0, 1080, 1920)
        mapView.controller.setZoom(10.0)
        mapView.controller.setCenter(GeoPoint(42.13, -80.08))
        val overlay = CommunityCoverageOverlay(cells)
        val bitmap = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
        overlay.draw(Canvas(bitmap), mapView, false)
    }

    private fun launchAndBackfill() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                assertFalse(activity.isFinishing)
            }
            ShadowLooper.idleMainLooper()
            val runtime = MeshAppRuntime.get(context)
            runtime.lemNetworkRepository.refreshApi()
            waitForBackfill(runtime)
            ShadowLooper.idleMainLooper()
            scenario.onActivity { activity ->
                assertFalse("Activity finished after live backfill", activity.isFinishing)
                assertFalse(activity.isDestroyed)
            }
        }
        if (uncaught.isNotEmpty()) {
            fail("Uncaught exception during launch/backfill: ${uncaught.first()}\n${uncaught.first().stackTraceToString()}")
        }
    }

    private fun waitForBackfill(runtime: MeshAppRuntime) {
        val deadline = System.currentTimeMillis() + 30_000L
        var lastRefreshMs = 0L
        while (System.currentTimeMillis() < deadline) {
            ShadowLooper.idleMainLooper()
            if (uncaught.isNotEmpty()) {
                fail("Uncaught exception during launch/backfill: ${uncaught.first()}\n${uncaught.first().stackTraceToString()}")
            }
            val nodes = runBlocking { runtime.nodePersistenceRepository.getAllNodesOnce() }
            val coverage = runtime.lemNetworkRepository.uiState.value.coverageCells
            if (nodes.size >= 10 && coverage.isNotEmpty()) return
            val now = System.currentTimeMillis()
            if (now - lastRefreshMs >= 500L) {
                runtime.lemNetworkRepository.refreshApi()
                lastRefreshMs = now
            }
            Thread.sleep(50)
        }
        ShadowLooper.idleMainLooper()
        val nodes = runBlocking { runtime.nodePersistenceRepository.getAllNodesOnce() }
        val coverage = runtime.lemNetworkRepository.uiState.value.coverageCells
        assertTrue(
            "Expected live backfill to persist nodes and coverage, nodes=${nodes.size} coverage=${coverage.size} source=${runtime.lemNetworkRepository.uiState.value.apiSource}",
            nodes.size >= 10 && coverage.isNotEmpty()
        )
    }

    private fun seedUpgradedInstall() {
        seedExistingNodeDb()
        val store = PublicExperienceStore(context)
        store.initialize()
        store.setOnboardingCompleted(true)
        context.getSharedPreferences("mesh_horizon_packet_ticker", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("enabled", false)
            .commit()
        context.getSharedPreferences(PublicExperienceStore.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean("initialized", true)
            .putBoolean("existing_install", true)
            .putBoolean("onboarding_completed", true)
            .commit()
        context.getSharedPreferences("lemesh_ble_sync_prefs", Context.MODE_PRIVATE)
            .edit()
            .putString("last_device_address", "AA:BB:CC:DD:EE:FF")
            .commit()
        context.getSharedPreferences("lemesh_network_prefs", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("prompt_completed", true)
            .putString("api_base", "https://lemesh.us")
            .commit()
        runBlocking {
            us.lemesh.nodedb.data.MeshAppRuntime.get(context).notificationPrefsRepository.updateThemeMode(
                us.lemesh.nodedb.ui.theme.ThemeMode.SYSTEM
            )
            us.lemesh.nodedb.data.MeshAppRuntime.get(context).notificationPrefsRepository.updateSunlightMode(true)
        }
        us.lemesh.nodedb.data.RfSiteProfileStore(context).save(
            us.lemesh.nodedb.data.RfSiteProfile(
                id = "rooftop",
                name = "Rooftop 5dBi 30ft",
                heightFeet = 30f,
                powerDbm = 22f,
                gainDbi = 5f
            )
        )
        seedRealisticMesh()
    }

    private fun seedExistingNodeDb() {
        val runtime = MeshAppRuntime.get(context)
        runBlocking {
            runtime.nodePersistenceRepository.saveNode(
                MeshNode(
                    num = 0xAABBCCDDL,
                    id = "!aabbccdd",
                    longName = "Owner Node",
                    shortName = "OWNR",
                    latitude = 42.13,
                    longitude = -80.08,
                    viaMqtt = false
                )
            )
        }
    }

    private fun seedRealisticMesh() {
        val runtime = MeshAppRuntime.get(context)
        runBlocking {
            repeat(220) { index ->
                val duplicateName = index % 7 == 0
                runtime.nodePersistenceRepository.saveNode(
                    MeshNode(
                        num = 0x1000L + index,
                        id = "!%08x".format(0x1000 + index),
                        longName = if (duplicateName) "Relay Node" else "Relay Node $index",
                        shortName = if (duplicateName) "RLY" else "R$index",
                        latitude = if (index % 11 == 0) null else 42.10 + (index % 20) * 0.001,
                        longitude = if (index % 11 == 0) null else -80.08 - (index % 20) * 0.001,
                        viaMqtt = index % 5 == 0,
                        snr = if (index % 3 == 0) -4.5 else 6.0
                    )
                )
            }
            val database = us.lemesh.nodedb.data.RfPlannerDatabase.getInstance(context)
            database.tracerouteRecordDao().insertRecord(
                us.lemesh.nodedb.data.TracerouteRecordEntity(
                    packetId = 42,
                    timestampMs = 1_700_000_000_000L,
                    requesterNodeNum = 0xAABBCCDD.toInt(),
                    responderNodeNum = 0x1001,
                    hasReturnPath = true,
                    hopsJson = "[]",
                    targetNodeName = "Relay Node 1",
                    targetShortName = "R1"
                )
            )
        }
    }

    private class LiveLemFixtureGetter : LemHttpGetter {
        override fun get(url: String): LemHttpResult {
            val uri = URI(url)
            val path = uri.path.orEmpty()
            val query = uri.query.orEmpty()
            val body = when {
                path.endsWith("/api/v1/nodes") -> readFixture("lemesh-live/nodes.json")
                path.endsWith("/api/v1/health") -> readFixture("lemesh-live/health.json")
                path.endsWith("/api/v1/links") -> readFixture("lemesh-live/links.json")
                path.endsWith("/api/v1/coverage") -> readFixture("lemesh-live/coverage.json")
                path.endsWith("/api/v1/traceroutes") -> readFixture("lemesh-live/traceroutes.json")
                path.endsWith("/data/mesh.json") -> readFixture("lemesh-live/mesh.json")
                path.contains("/telemetry") -> telemetryBody(path, query)
                else -> ""
            }
            val code = if (body.isBlank()) 404 else 200
            return LemHttpResult(code, body, url)
        }

        private fun telemetryBody(path: String, query: String): String {
            val id = path.substringAfter("/nodes/").substringBefore("/telemetry")
                .removePrefix("%21")
                .removePrefix("!")
                .lowercase()
            val metric = query.split("&")
                .map { it.split("=", limit = 2) }
                .firstOrNull { it.firstOrNull() == "metric" }
                ?.getOrNull(1)
                ?: "device"
            val resource = "lemesh-live/telemetry/${id}_$metric.json"
            return readFixtureOrEmpty(resource).ifBlank {
                """{"node":"!$id","metric":"$metric","bucket":"1h","points":[]}"""
            }
        }
    }

    companion object {
        private fun readFixture(path: String): String =
            LaunchCrashLiveApiTest::class.java.classLoader!!
                .getResourceAsStream(path)!!
                .bufferedReader()
                .use { it.readText() }

        private fun readFixtureOrEmpty(path: String): String =
            LaunchCrashLiveApiTest::class.java.classLoader
                ?.getResourceAsStream(path)
                ?.bufferedReader()
                ?.use { it.readText() }
                .orEmpty()
    }
}
