package us.lemesh.nodedb

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config as RoboConfig
import us.lemesh.nodedb.data.LiveSyncUiState
import us.lemesh.nodedb.data.LiveTelemetryUpdate
import us.lemesh.nodedb.data.MeshAppRuntime
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.NodeColorPalette
import us.lemesh.nodedb.data.NodePersistenceRepository
import us.lemesh.nodedb.data.PlannedNodeEntity
import us.lemesh.nodedb.data.RfPlannerDatabase
import us.lemesh.nodedb.ui.LiveSyncBottomSheet
import us.lemesh.nodedb.ui.NodeMapViewModel
import us.lemesh.nodedb.ui.theme.LEMeshTheme

@RunWith(RobolectricTestRunner::class)
@RoboConfig(sdk = [35])
class RoomNodePersistenceTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun openDiskDb(app: Application): RfPlannerDatabase {
        return Room.databaseBuilder(
            app.applicationContext,
            RfPlannerDatabase::class.java,
            RfPlannerDatabase.DATABASE_NAME
        )
            .addMigrations(
                RfPlannerDatabase.MIGRATION_1_2,
                RfPlannerDatabase.MIGRATION_2_3,
                RfPlannerDatabase.MIGRATION_3_4,
                RfPlannerDatabase.MIGRATION_4_5,
                RfPlannerDatabase.MIGRATION_5_6,
                RfPlannerDatabase.MIGRATION_6_7,
                RfPlannerDatabase.MIGRATION_7_8,
                RfPlannerDatabase.MIGRATION_8_9,
                RfPlannerDatabase.MIGRATION_9_10,
                RfPlannerDatabase.MIGRATION_10_11,
                RfPlannerDatabase.MIGRATION_11_12,
                RfPlannerDatabase.MIGRATION_12_13,
                RfPlannerDatabase.MIGRATION_13_14,
                RfPlannerDatabase.MIGRATION_14_15
            )
            .allowMainThreadQueries()
            .build()
    }

    private suspend fun waitUntil(timeoutMs: Long = 5_000L, condition: suspend () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            if (condition()) return
            delay(25L)
        }
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertTrue("Condition timed out after ${timeoutMs}ms", condition())
    }

    @Test
    fun diskBackedRoomDatabase_persistsLiveAndVirtualNodesWithRfOverridesAcrossCloseAndReopen(): Unit = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        app.deleteDatabase(RfPlannerDatabase.DATABASE_NAME)

        val db1 = openDiskDb(app)
        val dao1 = db1.plannedNodeDao()
        val emeraldArgb = NodeColorPalette.PRESETS[0].argb

        val liveNode = PlannedNodeEntity(
            id = "!00000401",
            nodeNum = 0x401L,
            longName = "Ridge Repeater",
            shortName = "RIDG",
            role = "ROUTER",
            hwModel = "STATION_G2",
            latitude = 42.1292,
            longitude = -80.0851,
            groundElevationMeters = 245.5,
            antennaHeightFeet = 45.0,
            txPowerDbm = 27.0,
            antennaGainDbi = 5.8,
            cableLossDb = 1.2,
            modemPreset = "LONG_FAST",
            isVirtual = false,
            lastHeardTimestampMs = 1_750_000_123_000L,
            lastRxSnr = 8.25,
            lastRxRssi = -72,
            batteryLevel = 92,
            notes = "Water tank top rail",
            customColorArgb = emeraldArgb,
            overrideLocation = false,
            overrideTelemetry = false,
            overrideName = true
        )
        val virtualNode = PlannedNodeEntity(
            id = "!f0009999",
            nodeNum = 0xF0009999L,
            longName = "Planned Relay East",
            shortName = "PLAN",
            role = "REPEATER",
            hwModel = "RAK4631",
            latitude = 42.1850,
            longitude = -80.0150,
            groundElevationMeters = 312.0,
            antennaHeightFeet = 60.0,
            txPowerDbm = 30.0,
            antennaGainDbi = 8.0,
            cableLossDb = 0.8,
            modemPreset = "MEDIUM_SLOW",
            isVirtual = true,
            notes = "Proposed solar tower"
        )
        dao1.upsertEntities(listOf(liveNode, virtualNode))
        db1.close()

        // Re-open database file on disk to simulate process kill / device reboot
        val db2 = openDiskDb(app)
        val restored = db2.plannedNodeDao().getAllNodesOnce()
        assertEquals(2, restored.size)

        val restoredLive = restored.first { it.id == "!00000401" }
        assertEquals("Ridge Repeater", restoredLive.longName)
        assertEquals(245.5, restoredLive.groundElevationMeters!!, 1e-4)
        assertEquals(45.0, restoredLive.antennaHeightFeet!!, 1e-4)
        assertEquals(27.0, restoredLive.txPowerDbm!!, 1e-4)
        assertEquals(5.8, restoredLive.antennaGainDbi!!, 1e-4)
        assertEquals(1.2, restoredLive.cableLossDb!!, 1e-4)
        assertEquals("LONG_FAST", restoredLive.modemPreset)
        assertEquals(92, restoredLive.batteryLevel)
        assertEquals(-72, restoredLive.lastRxRssi)
        assertEquals(8.25, restoredLive.lastRxSnr!!, 1e-4)
        assertEquals("Water tank top rail", restoredLive.notes)
        assertEquals(emeraldArgb, restoredLive.customColorArgb)
        assertFalse(restoredLive.isVirtual)

        val restoredVirtual = restored.first { it.id == "!f0009999" }
        assertTrue(restoredVirtual.isVirtual)
        assertEquals(60.0, restoredVirtual.antennaHeightFeet!!, 1e-4)
        assertEquals("MEDIUM_SLOW", restoredVirtual.modemPreset)
        assertEquals("Proposed solar tower", restoredVirtual.notes)

        db2.close()
        app.deleteDatabase(RfPlannerDatabase.DATABASE_NAME)
    }

    @Test
    fun upsertLiveNode_mergesNonDestructivelyAndPreservesRfSiteOverrides(): Unit = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        app.deleteDatabase(RfPlannerDatabase.DATABASE_NAME)

        val db = openDiskDb(app)
        val dao = db.plannedNodeDao()

        // 1. Live node with custom RF site planning overrides + custom name, NOT location-pinned
        dao.upsertEntity(
            PlannedNodeEntity(
                id = "!00000555",
                nodeNum = 0x555L,
                longName = "Custom Tower Label",
                shortName = "TOWR",
                role = "ROUTER",
                hwModel = "HELTEC_V3",
                latitude = 42.1000,
                longitude = -80.1000,
                groundElevationMeters = 210.0,
                antennaHeightFeet = 52.0,
                txPowerDbm = 28.0,
                antennaGainDbi = 6.5,
                cableLossDb = 1.1,
                modemPreset = "LONG_FAST",
                isVirtual = false,
                lastHeardTimestampMs = 1_750_000_000_000L,
                lastRxSnr = 4.0,
                lastRxRssi = -92,
                batteryLevel = 80,
                notes = "Keep this mast note",
                isEdited = true,
                overrideLocation = false,
                overrideTelemetry = false,
                overrideName = true
            )
        )

        // 2. Second location-pinned node (overrideLocation = true)
        dao.upsertEntity(
            PlannedNodeEntity(
                id = "!00000666",
                nodeNum = 0x666L,
                longName = "Pinned Rooftop",
                shortName = "PINN",
                latitude = 42.2000,
                longitude = -80.2000,
                groundElevationMeters = 250.0,
                antennaHeightFeet = 35.0,
                overrideLocation = true
            )
        )

        // Simulate BLE want_config_id re-sync + new live position/telemetry packets
        dao.upsertLiveNodes(
            listOf(
                LiveTelemetryUpdate(
                    nodeNum = 0x555L,
                    nodeId = "!00000555",
                    longName = "Stock Firmware Name",
                    shortName = "STCK",
                    latitude = 42.1150,
                    longitude = -80.1150,
                    snr = 11.5,
                    rssi = -68,
                    batteryLevel = 97,
                    lastHeard = 1_750_005_000L
                ),
                LiveTelemetryUpdate(
                    nodeNum = 0x666L,
                    nodeId = "!00000666",
                    longName = "Updated Rooftop",
                    shortName = "UPDT",
                    latitude = 42.9999,
                    longitude = -80.9999,
                    rssi = -74,
                    snr = 7.0
                )
            )
        )

        val tower = dao.getByNodeNum(0x555L)!!
        // Coords updated & stale ground elevation invalidated for DEM re-query
        assertEquals(42.1150, tower.latitude!!, 1e-6)
        assertEquals(-80.1150, tower.longitude!!, 1e-6)
        assertNull(tower.groundElevationMeters)
        // Telemetry & timestamps refreshed
        assertEquals(11.5, tower.lastRxSnr!!, 1e-4)
        assertEquals(-68, tower.lastRxRssi)
        assertEquals(97, tower.batteryLevel)
        assertEquals(1_750_005_000_000L, tower.lastHeardTimestampMs)
        // RF planning overrides, notes & custom name strictly preserved
        assertEquals("Custom Tower Label", tower.longName)
        assertEquals("TOWR", tower.shortName)
        assertEquals(52.0, tower.antennaHeightFeet!!, 1e-4)
        assertEquals(28.0, tower.txPowerDbm!!, 1e-4)
        assertEquals(6.5, tower.antennaGainDbi!!, 1e-4)
        assertEquals(1.1, tower.cableLossDb!!, 1e-4)
        assertEquals("LONG_FAST", tower.modemPreset)
        assertEquals("Keep this mast note", tower.notes)

        val pinned = dao.getByNodeNum(0x666L)!!
        // Pinned coordinates & ground elevation NOT overwritten
        assertEquals(42.2000, pinned.latitude!!, 1e-6)
        assertEquals(-80.2000, pinned.longitude!!, 1e-6)
        assertEquals(250.0, pinned.groundElevationMeters!!, 1e-4)
        assertEquals(35.0, pinned.antennaHeightFeet!!, 1e-4)
        assertEquals(-74, pinned.lastRxRssi)

        db.close()
        app.deleteDatabase(RfPlannerDatabase.DATABASE_NAME)
    }

    @Test
    fun viewModelPersistsLiveAndEditedRfNodesAcrossRecreationAndOnlyWipesOnClearLocalDatabase() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val runtime = MeshAppRuntime.get(app)
        runtime.nodePersistenceRepository.clearAllNodes()

        val vm1 = NodeMapViewModel(app)
        waitUntil { vm1.uiState.value.isInitialCacheRestored }

        // 1. Live telemetry update arrives (e.g. from BLE)
        vm1.applyLiveTelemetryUpdates(
            listOf(
                LiveTelemetryUpdate(
                    nodeNum = 0x1234L,
                    nodeId = "!00001234",
                    longName = "Harbor Beacon",
                    shortName = "HARB",
                    latitude = 42.1420,
                    longitude = -80.0890,
                    snr = 6.5,
                    rssi = -83,
                    batteryLevel = 84,
                    viaMqtt = false
                )
            )
        )
        waitUntil { vm1.uiState.value.allNodes.size == 1 }

        // 2. User edits RF planning specs on that live node
        val harbor = vm1.uiState.value.allNodes.first()
        vm1.openEditNodeEditor(harbor)
        val draft = vm1.uiState.value.editingDraft!!
        val err = vm1.saveNodeEditorDraft(
            draft.copy(
                antennaHeightFeetText = "42",
                txPowerDbmText = "27",
                antennaGainDbiText = "5.8",
                cableLossDbText = "1.0",
                modemPresetText = "LONG_FAST",
                notesText = "North pier mast"
            )
        )
        assertNull(err)

        // 3. User also adds a virtual planning node
        vm1.openNewNodeEditor(lat = 42.1600, lon = -80.0400)
        val virtualDraft = vm1.uiState.value.editingDraft!!
        assertNull(
            vm1.saveNodeEditorDraft(
                virtualDraft.copy(
                    longName = "Virtual Relay",
                    shortName = "VRLY",
                    antennaHeightFeetText = "80"
                )
            )
        )
        waitUntil { vm1.uiState.value.allNodes.size == 2 }
        delay(200L)

        // 4. Simulate cold app restart -> fresh NodeMapViewModel with zero BLE connection
        val vm2 = NodeMapViewModel(app)
        waitUntil { vm2.uiState.value.isInitialCacheRestored && vm2.uiState.value.allNodes.size == 2 }

        val restoredHarbor = vm2.uiState.value.allNodes.first { it.id == "!00001234" }
        assertEquals(42.0, restoredHarbor.antennaHeightFeet!!, 1e-4)
        assertEquals(27.0, restoredHarbor.txPowerDbm!!, 1e-4)
        assertEquals(5.8, restoredHarbor.antennaGainDbi!!, 1e-4)
        assertEquals(1.0, restoredHarbor.cableLossDb!!, 1e-4)
        assertEquals("LONG_FAST", restoredHarbor.modemPreset)
        assertEquals("North pier mast", restoredHarbor.notes)
        assertEquals(84, restoredHarbor.deviceMetrics?.batteryLevel)

        val restoredVirtual = vm2.uiState.value.allNodes.first { it.isManual }
        assertEquals("Virtual Relay", restoredVirtual.longName)
        assertEquals(80.0, restoredVirtual.antennaHeightFeet!!, 1e-4)

        // 5. Explicit user-confirmed clearLocalDatabase wipes Room completely
        vm2.clearLocalDatabase()
        waitUntil { vm2.uiState.value.totalCount == 0 && runtime.nodePersistenceRepository.countNodes() == 0 }
        assertEquals(0, vm2.uiState.value.manualNodeCount)
        assertEquals(0, runtime.nodePersistenceRepository.countNodes())

        // 6. Another restart sees empty database
        val vm3 = NodeMapViewModel(app)
        waitUntil { vm3.uiState.value.isInitialCacheRestored }
        assertEquals(0, vm3.uiState.value.totalCount)
    }

    @Test
    fun clearLocalDatabaseButton_showsConfirmationDialogAndRequiresExplicitConfirm() {
        var clearedCount = 0

        composeRule.setContent {
            LEMeshTheme {
                LiveSyncBottomSheet(
                    uiState = LiveSyncUiState(),
                    onUpdateConfig = {},
                    onConnect = {},
                    onDisconnect = {},
                    onDismissError = {},
                    onDismiss = {},
                    persistedNodeCount = 250,
                    onClearLocalDatabase = { clearedCount++ }
                )
            }
        }

        // Scroll to Clear Local Database (250 nodes) button
        composeRule.onNodeWithTag("clear_local_database_button")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("Clear Local Database (250 nodes)")
            .assertIsDisplayed()

        // Tap Clear -> opens AlertDialog -> Cancel does NOT clear
        composeRule.onNodeWithTag("clear_local_database_button").performClick()
        composeRule.onNodeWithTag("clear_local_db_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Clear Local Database?").assertIsDisplayed()
        composeRule.onNodeWithTag("clear_local_db_cancel").performClick()
        assertEquals(0, clearedCount)

        // Tap Clear again -> Confirm "Delete All Nodes" triggers callback
        composeRule.onNodeWithTag("clear_local_database_button")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("clear_local_db_confirm").performClick()
        assertEquals(1, clearedCount)
    }
}
