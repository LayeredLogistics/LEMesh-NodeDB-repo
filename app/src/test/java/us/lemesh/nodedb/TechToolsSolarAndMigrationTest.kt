package us.lemesh.nodedb

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.hardware.Sensor
import android.hardware.SensorManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSensor
import us.lemesh.nodedb.data.AutonomyTier
import us.lemesh.nodedb.data.BatteryChemistry
import us.lemesh.nodedb.data.ChargeControllerType
import us.lemesh.nodedb.data.DeviceMetrics
import us.lemesh.nodedb.data.EnvironmentMetrics
import us.lemesh.nodedb.data.LiveTelemetryUpdate
import us.lemesh.nodedb.data.MeshAppRuntime
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.RfPlannerDatabase
import us.lemesh.nodedb.data.SolarAutonomyEngine
import us.lemesh.nodedb.data.SolarHardwareConfig
import us.lemesh.nodedb.ui.HybridNumericSliderRow
import us.lemesh.nodedb.ui.NodeInspectorContent
import us.lemesh.nodedb.ui.NodeMapViewModel
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.LEMeshTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TechToolsSolarAndMigrationTest {

    @get:Rule
    val composeRule = createComposeRule()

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

    private fun sampleNode(
        num: Long = 0x1010L,
        id: String = "!00001010",
        longName: String = "Summit Solar Router",
        shortName: String = "SUMM",
        lat: Double = 42.1292,
        lon: Double = -80.0851,
        isFavorite: Boolean = false,
        isConfigLocked: Boolean = false,
        solarConfig: SolarHardwareConfig = SolarHardwareConfig()
    ): MeshNode = MeshNode(
        num = num,
        id = id,
        longName = longName,
        shortName = shortName,
        hwModel = "STATION_G2",
        role = "ROUTER",
        latitude = lat,
        longitude = lon,
        altitude = 285,
        hopsAway = 0,
        viaMqtt = false,
        isFavorite = isFavorite,
        isSelf = false,
        snr = 7.5,
        rssi = -81,
        lastHeard = 1_750_000_000L,
        deviceMetrics = DeviceMetrics(88, 13.15, 3.0, 0.5, 14400L),
        environmentMetrics = EnvironmentMetrics(
            temperature = -2.0,
            relativeHumidity = 65.0,
            barometricPressure = 1012.0,
            voltage = 13.12,
            current = 28.5
        ),
        rawJson = "{}",
        groundElevationMeters = 280.0,
        antennaHeightFeet = 40.0,
        txPowerDbm = 27.0,
        antennaGainDbi = 5.8,
        cableLossDb = 1.0,
        modemPreset = "LONG_FAST",
        isConfigLocked = isConfigLocked,
        batteryChemistry = solarConfig.batteryChemistry,
        batteryNominalVoltage = solarConfig.batteryNominalVoltage,
        batteryCapacityMah = solarConfig.batteryCapacityMah,
        avgCurrentDrawMa = solarConfig.avgCurrentDrawMa,
        solarPanelWatts = solarConfig.solarPanelWatts,
        panelTiltDegrees = solarConfig.panelTiltDegrees,
        chargeControllerType = solarConfig.chargeControllerType,
        controllerEfficiencyPct = solarConfig.controllerEfficiencyPct,
        winterHeaterWatts = solarConfig.winterHeaterWatts,
        heaterDutyCyclePct = solarConfig.heaterDutyCyclePct,
        winterDeratingPct = solarConfig.winterDeratingPct
    )

    @Test
    fun roomMigration4To5_preservesExistingDataAndPersistsSolarConfigAcrossBleUpdates(): Unit = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val dbName = "tech_migration_v4_to_v5_test.db"
        app.deleteDatabase(dbName)
        val dbFile = app.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        // Create authentic v4 SQLite schema (without the 11 solar columns)
        val sqlite = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        sqlite.execSQL(
            """
            CREATE TABLE IF NOT EXISTS planned_nodes (
                id TEXT NOT NULL PRIMARY KEY,
                nodeNum INTEGER,
                longName TEXT NOT NULL,
                shortName TEXT NOT NULL,
                role TEXT,
                hwModel TEXT,
                latitude REAL,
                longitude REAL,
                groundElevationMeters REAL,
                antennaHeightFeet REAL,
                txPowerDbm REAL,
                antennaGainDbi REAL,
                cableLossDb REAL,
                modemPreset TEXT,
                isVirtual INTEGER NOT NULL,
                lastHeardTimestampMs INTEGER,
                lastRxSnr REAL,
                lastRxRssi INTEGER,
                batteryLevel INTEGER,
                notes TEXT,
                altitude INTEGER,
                hopsAway INTEGER,
                viaMqtt INTEGER NOT NULL,
                isFavorite INTEGER NOT NULL,
                isSelf INTEGER NOT NULL,
                isEdited INTEGER NOT NULL,
                customColorArgb INTEGER,
                maskLocationOnExport INTEGER NOT NULL,
                overrideLocation INTEGER NOT NULL,
                overrideTelemetry INTEGER NOT NULL,
                overrideName INTEGER NOT NULL,
                voltage REAL,
                channelUtilization REAL,
                airUtilTx REAL,
                uptimeSeconds INTEGER,
                temperature REAL,
                relativeHumidity REAL,
                barometricPressure REAL,
                envVoltage REAL,
                envCurrent REAL,
                iaq INTEGER,
                lux REAL,
                windDirection INTEGER,
                windSpeed REAL,
                neighborLinksJson TEXT,
                rawJson TEXT NOT NULL,
                isConfigLocked INTEGER NOT NULL
            )
            """.trimIndent()
        )
        sqlite.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_planned_nodes_nodeNum ON planned_nodes (nodeNum)")
        sqlite.execSQL(
            """
            CREATE TABLE IF NOT EXISTS telemetry_samples (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                nodeNum INTEGER NOT NULL,
                timestampMs INTEGER NOT NULL,
                batteryLevel INTEGER,
                voltage REAL,
                channelUtilization REAL,
                airUtilTx REAL,
                uptimeSeconds INTEGER,
                temperatureCelsius REAL,
                relativeHumidity REAL,
                barometricPressure REAL,
                envVoltage REAL,
                envCurrent REAL,
                iaq INTEGER,
                lux REAL,
                windDirection INTEGER,
                windSpeed REAL,
                rxSnr REAL,
                rxRssi INTEGER
            )
            """.trimIndent()
        )
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS index_telemetry_samples_nodeNum_timestampMs ON telemetry_samples (nodeNum, timestampMs)")
        sqlite.execSQL(
            """
            CREATE TABLE IF NOT EXISTS gps_track_points (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                nodeNum INTEGER NOT NULL,
                timestampMs INTEGER NOT NULL,
                latitude REAL NOT NULL,
                longitude REAL NOT NULL,
                altitudeMeters INTEGER,
                rxSnr REAL
            )
            """.trimIndent()
        )
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS index_gps_track_points_nodeNum_timestampMs ON gps_track_points (nodeNum, timestampMs)")
        sqlite.execSQL(
            """
            INSERT INTO planned_nodes (
                id, nodeNum, longName, shortName, role, hwModel, latitude, longitude,
                isVirtual, viaMqtt, isFavorite, isSelf, isEdited, maskLocationOnExport,
                overrideLocation, overrideTelemetry, overrideName, notes, rawJson, isConfigLocked
            ) VALUES (
                '!00001234', 4660, 'Ridge Tower', 'RIDG', 'ROUTER', 'RAK4631', 42.1292, -80.0851,
                0, 0, 1, 0, 1, 0,
                0, 0, 1, 'Water tank rail', '{}', 0
            )
            """.trimIndent()
        )
        sqlite.execSQL(
            "INSERT INTO telemetry_samples (nodeNum, timestampMs, batteryLevel, voltage) VALUES (4660, 1750000000000, 91, 4.12)"
        )
        sqlite.version = 4
        sqlite.close()

        val migratedDb = Room.databaseBuilder(app.applicationContext, RfPlannerDatabase::class.java, dbName)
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

        val dao = migratedDb.plannedNodeDao()
        val migrated = dao.getById("!00001234")!!
        assertEquals("Ridge Tower", migrated.longName)
        assertTrue(migrated.isFavorite)
        assertEquals("Water tank rail", migrated.notes)
        assertEquals("LI_ION", migrated.batteryChemistry)
        assertEquals(3.7f, migrated.batteryNominalVoltage, 1e-4f)
        assertEquals(9600, migrated.batteryCapacityMah)
        assertEquals(14.0f, migrated.avgCurrentDrawMa, 1e-4f)
        assertEquals(6.0f, migrated.solarPanelWatts, 1e-4f)
        assertEquals(60, migrated.panelTiltDegrees)
        assertEquals("MPPT", migrated.chargeControllerType)
        assertEquals(92, migrated.controllerEfficiencyPct)
        assertEquals(0.0f, migrated.winterHeaterWatts, 1e-4f)
        assertEquals(35, migrated.heaterDutyCyclePct)
        assertEquals(45, migrated.winterDeratingPct)
        assertEquals(1, migratedDb.telemetryHistoryDao().getTelemetrySamplesOnce(4660, 0L).size)

        // Persist custom per-node solar hardware and confirm BLE upsert does NOT overwrite it
        dao.updateNodeSolarHardware(
            nodeId = "!00001234",
            batteryChemistry = "LIFEPO4",
            batteryNominalVoltage = 12.8f,
            batteryCapacityMah = 20000,
            avgCurrentDrawMa = 45.0f,
            solarPanelWatts = 30.0f,
            panelTiltDegrees = 56,
            chargeControllerType = "PWM_LINEAR",
            controllerEfficiencyPct = 78,
            winterHeaterWatts = 5.0f,
            heaterDutyCyclePct = 40,
            winterDeratingPct = 50
        )
        dao.upsertLiveNode(
            LiveTelemetryUpdate(
                nodeNum = 4660L,
                nodeId = "!00001234",
                longName = "Stock Name",
                shortName = "STCK",
                batteryLevel = 95
            )
        )
        migratedDb.close()

        val reopenedDb = Room.databaseBuilder(app.applicationContext, RfPlannerDatabase::class.java, dbName)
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
        val persisted = reopenedDb.plannedNodeDao().getById("!00001234")!!
        assertEquals(95, persisted.batteryLevel)
        assertEquals("Ridge Tower", persisted.longName)
        assertEquals("LIFEPO4", persisted.batteryChemistry)
        assertEquals(12.8f, persisted.batteryNominalVoltage, 1e-4f)
        assertEquals(20000, persisted.batteryCapacityMah)
        assertEquals(45.0f, persisted.avgCurrentDrawMa, 1e-4f)
        assertEquals(30.0f, persisted.solarPanelWatts, 1e-4f)
        assertEquals(56, persisted.panelTiltDegrees)
        assertEquals("PWM_LINEAR", persisted.chargeControllerType)
        assertEquals(78, persisted.controllerEfficiencyPct)
        assertEquals(5.0f, persisted.winterHeaterWatts, 1e-4f)
        assertEquals(40, persisted.heaterDutyCyclePct)
        assertEquals(50, persisted.winterDeratingPct)

        reopenedDb.close()
        app.deleteDatabase(dbName)
    }

    @Test
    fun solarAutonomyEngine_computesTiltChemistryControllerHeaterAndTiers() {
        assertEquals(56, SolarAutonomyEngine.optimalWinterTiltDegrees(42.1292))
        assertEquals(56, SolarAutonomyEngine.optimalWinterTiltDegrees(-42.1292))

        val base = SolarHardwareConfig(
            batteryChemistry = BatteryChemistry.LI_ION.id,
            batteryNominalVoltage = 12.0f,
            batteryCapacityMah = 10_000,
            avgCurrentDrawMa = 20.0f,
            solarPanelWatts = 25.0f,
            panelTiltDegrees = 56,
            chargeControllerType = ChargeControllerType.MPPT.id,
            controllerEfficiencyPct = 92,
            winterHeaterWatts = 0.0f,
            heaterDutyCyclePct = 50,
            winterDeratingPct = 40
        )

        val liIon = SolarAutonomyEngine.evaluate(base, 42.1292)
        val lifepo4 = SolarAutonomyEngine.evaluate(base.copy(batteryChemistry = BatteryChemistry.LIFEPO4.id), 42.1292)
        val sla = SolarAutonomyEngine.evaluate(base.copy(batteryChemistry = BatteryChemistry.SLA_AGM.id), 42.1292)

        assertTrue(lifepo4.usablePackWh > liIon.usablePackWh)
        assertTrue(liIon.usablePackWh > sla.usablePackWh)
        assertEquals(15, liIon.appliedColdPenaltyPct)
        assertEquals(5, lifepo4.appliedColdPenaltyPct)
        assertEquals(20, sla.appliedColdPenaltyPct)
        assertEquals(AutonomyTier.WINTER_PROOF, lifepo4.tier)

        // PWM vs MPPT harvest difference
        val pwm = SolarAutonomyEngine.evaluate(
            base.copy(
                chargeControllerType = ChargeControllerType.PWM_LINEAR.id,
                controllerEfficiencyPct = 76
            ),
            42.1292
        )
        assertTrue(liIon.winterHarvestWhPerDay > pwm.winterHarvestWhPerDay)

        // Heated enclosure eliminates battery cold-derate penalty and adds 8h nightly duty-cycle load
        val heated = SolarAutonomyEngine.evaluate(
            base.copy(winterHeaterWatts = 2.0f, heaterDutyCyclePct = 50),
            42.1292
        )
        assertEquals(0, heated.appliedColdPenaltyPct)
        assertEquals(8.0, heated.dailyHeaterLoadWh, 1e-4) // 2.0W * 8h * 50%

        // Zero-solar pack is DEFICIT
        val zeroSolar = SolarAutonomyEngine.evaluate(base.copy(solarPanelWatts = 0.0f), 42.1292)
        assertEquals(AutonomyTier.DEFICIT, zeroSolar.tier)
        assertTrue(zeroSolar.clearSunRechargeHours.isInfinite())

        // Spec export card text contains explicit hardware specs and zero hardware presets
        val spec = SolarAutonomyEngine.buildSiteDeploymentSpecText(
            siteTitle = "Summit Tower",
            node = sampleNode(solarConfig = base),
            autonomy = liIon
        )
        assertTrue(spec.contains("Summit Tower"))
        assertTrue(spec.contains("25.0W @ 56°"))
        assertTrue(spec.contains("MPPT (92% eff)"))
        assertFalse(spec.contains("1W Router"))
        assertFalse(spec.contains("Heltec"))
    }

    @Test
    fun viewModelUpdateNodeSolarConfig_persistsAndEnforcesConfigLock(): Unit = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val runtime = MeshAppRuntime.get(app)
        runtime.nodePersistenceRepository.clearAllNodes()

        val vm1 = NodeMapViewModel(app)
        waitUntil { vm1.uiState.value.isInitialCacheRestored }

        vm1.applyLiveTelemetryUpdates(
            listOf(
                LiveTelemetryUpdate(
                    nodeNum = 0x2222L,
                    nodeId = "!00002222",
                    longName = "Solar Bench Node",
                    shortName = "SLBN",
                    latitude = 42.1292,
                    longitude = -80.0851,
                    batteryLevel = 87
                )
            )
        )
        waitUntil { vm1.uiState.value.allNodes.size == 1 }

        val node = vm1.uiState.value.allNodes.first()
        val firstConfig = SolarHardwareConfig(
            batteryChemistry = BatteryChemistry.LIFEPO4.id,
            batteryNominalVoltage = 12.8f,
            batteryCapacityMah = 20_000,
            avgCurrentDrawMa = 32.0f,
            solarPanelWatts = 24.0f,
            panelTiltDegrees = 56,
            chargeControllerType = ChargeControllerType.MPPT.id,
            controllerEfficiencyPct = 94,
            winterHeaterWatts = 3.0f,
            heaterDutyCyclePct = 45,
            winterDeratingPct = 40
        )
        vm1.updateNodeSolarConfig(node, firstConfig)
        waitUntil {
            vm1.uiState.value.allNodes.firstOrNull()?.batteryCapacityMah == 20_000
        }

        // Lock node -> updates must be blocked
        val updatedNode = vm1.uiState.value.allNodes.first()
        vm1.setNodeConfigLocked(updatedNode, true)
        waitUntil { vm1.uiState.value.allNodes.firstOrNull()?.isConfigLocked == true }

        val lockedNode = vm1.uiState.value.allNodes.first()
        vm1.updateNodeSolarConfig(
            lockedNode,
            firstConfig.copy(batteryCapacityMah = 5000, solarPanelWatts = 2.0f)
        )
        delay(150L)
        assertEquals(20_000, vm1.uiState.value.allNodes.first().batteryCapacityMah)
        assertEquals(24.0f, vm1.uiState.value.allNodes.first().solarPanelWatts, 1e-4f)

        // Unlock -> update succeeds and survives ViewModel recreation
        vm1.setNodeConfigLocked(lockedNode, false)
        waitUntil { vm1.uiState.value.allNodes.firstOrNull()?.isConfigLocked == false }
        vm1.updateNodeSolarConfig(
            vm1.uiState.value.allNodes.first(),
            firstConfig.copy(solarPanelWatts = 35.0f)
        )
        waitUntil {
            vm1.uiState.value.allNodes.firstOrNull()?.solarPanelWatts == 35.0f &&
                runtime.nodePersistenceRepository.getAllNodesOnce().firstOrNull()?.solarPanelWatts == 35.0f
        }

        val vm2 = NodeMapViewModel(app)
        waitUntil { vm2.uiState.value.isInitialCacheRestored && vm2.uiState.value.allNodes.size == 1 }
        val restored = vm2.uiState.value.allNodes.first()
        assertEquals("LIFEPO4", restored.batteryChemistry)
        assertEquals(20_000, restored.batteryCapacityMah)
        assertEquals(35.0f, restored.solarPanelWatts, 1e-4f)

        runtime.nodePersistenceRepository.clearAllNodes()
    }

    @Test
    fun hybridNumericSliderRow_clampsAndQuantizesOnImeDoneAndFocusLoss() {
        var latestValue by mutableStateOf(10.0f)

        composeRule.setContent {
            LEMeshTheme {
                Column {
                    HybridNumericSliderRow(
                        label = "Solar Panel Output",
                        value = latestValue,
                        valueRange = 0.0f..100.0f,
                        step = 0.5f,
                        unitSuffix = "W",
                        isDecimal = true,
                        accentColor = HorizonColors.Amber,
                        sliderTestTag = "test_panel_slider",
                        inputTestTag = "test_panel_input",
                        onValueChange = { latestValue = it }
                    )
                    androidx.compose.material3.OutlinedTextField(
                        value = "",
                        onValueChange = {},
                        modifier = Modifier.testTag("other_focus_sink")
                    )
                }
            }
        }

        // Clamping above max on IME Done
        composeRule.onNodeWithTag("test_panel_input").performTextReplacement("999")
        composeRule.onNodeWithTag("test_panel_input").performImeAction()
        composeRule.waitForIdle()
        assertEquals(100.0f, latestValue, 1e-4f)

        // Quantizing step 0.5 on focus loss (12.3 -> 12.5)
        composeRule.onNodeWithTag("test_panel_input").performTextReplacement("12.3")
        composeRule.onNodeWithTag("other_focus_sink").performClick()
        composeRule.waitForIdle()
        assertEquals(12.5f, latestValue, 1e-4f)
    }

    @Test
    fun nodeInspectorContent_showsSolarAutonomyPillAndTriggersEditInTech() {
        val node = sampleNode(
            solarConfig = SolarHardwareConfig(
                batteryChemistry = BatteryChemistry.LIFEPO4.id,
                batteryNominalVoltage = 12.8f,
                batteryCapacityMah = 20_000,
                avgCurrentDrawMa = 15.0f,
                solarPanelWatts = 25.0f,
                panelTiltDegrees = 56
            )
        )
        var handedOffNode: MeshNode? = null

        composeRule.setContent {
            LEMeshTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    NodeInspectorContent(
                        node = node,
                        selfNode = null,
                        onEditInTech = { handedOffNode = it }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("inspector_tab_1").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inspector_solar_autonomy_pill").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("WINTER-PROOF", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("inspector_edit_in_tech_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertNotNull(handedOffNode)
        assertEquals(node.stableKey, handedOffNode?.stableKey)
    }
}
