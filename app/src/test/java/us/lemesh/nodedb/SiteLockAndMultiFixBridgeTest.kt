package us.lemesh.nodedb

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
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
import org.robolectric.annotation.Config
import us.lemesh.nodedb.data.BridgeHopEvaluation
import us.lemesh.nodedb.data.BridgeParams
import us.lemesh.nodedb.data.BridgeRankTier
import us.lemesh.nodedb.data.BridgeResult
import us.lemesh.nodedb.data.FixAction
import us.lemesh.nodedb.data.HopObstructionPoint
import us.lemesh.nodedb.data.LinkStatus
import us.lemesh.nodedb.data.LiveTelemetryUpdate
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.RelayBridgeEngine
import us.lemesh.nodedb.data.RelayCandidate
import us.lemesh.nodedb.data.RfPlannerDatabase
import us.lemesh.nodedb.data.TelemetrySampleEntity
import us.lemesh.nodedb.data.ViewshedPointStatus
import us.lemesh.nodedb.ui.BridgeScorecardSection
import us.lemesh.nodedb.ui.BridgeViewModel
import us.lemesh.nodedb.ui.NodeInspectorContent
import us.lemesh.nodedb.ui.SiteRadioAndMastCard
import us.lemesh.nodedb.ui.ViewshedViewModel
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.LEMeshTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SiteLockAndMultiFixBridgeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleNode(
        num: Long = 0x1001L,
        id: String = "!00001001",
        longName: String = "Summit Router",
        shortName: String = "SUMM",
        isConfigLocked: Boolean = false
    ): MeshNode = MeshNode(
        num = num,
        id = id,
        longName = longName,
        shortName = shortName,
        hwModel = "STATION_G2",
        role = "ROUTER",
        latitude = 42.1250,
        longitude = -80.0850,
        altitude = 260,
        hopsAway = 0,
        viaMqtt = false,
        isFavorite = false,
        isSelf = false,
        snr = 8.5,
        rssi = -78,
        lastHeard = 1_750_000_000L,
        deviceMetrics = null,
        environmentMetrics = null,
        rawJson = "{}",
        groundElevationMeters = 250.0,
        antennaHeightFeet = 40.0,
        txPowerDbm = 27.0,
        antennaGainDbi = 5.8,
        cableLossDb = 1.0,
        modemPreset = "LONG_FAST",
        isConfigLocked = isConfigLocked
    )

    private fun syntheticFailedBridgeResult(
        txLocked: Boolean = false,
        rxLocked: Boolean = false,
        txHeightM: Double = 10.0,
        rxHeightM: Double = 10.0,
        txPowerDbm: Double = 22.0,
        txGainDbi: Double = 3.0,
        txSensDbm: Double = -130.0,
        rxPowerDbm: Double = 22.0,
        rxGainDbi: Double = 3.0,
        rxSensDbm: Double = -130.0
    ): BridgeResult {
        val params = BridgeParams(
            txLat = 42.1000,
            txLon = -80.1000,
            txLabel = "TX Site",
            rxLat = 42.2200,
            rxLon = -79.9600,
            rxLabel = "RX Site",
            txAntennaHeightMeters = txHeightM,
            rxAntennaHeightMeters = rxHeightM,
            relayAntennaHeightMeters = 15.0,
            txPowerDbm = txPowerDbm,
            antennaGainDbi = txGainDbi,
            sensitivityDbm = txSensDbm,
            rxPowerDbm = rxPowerDbm,
            rxAntennaGainDbi = rxGainDbi,
            rxSensitivityDbm = rxSensDbm,
            txConfigLocked = txLocked,
            rxConfigLocked = rxLocked
        )
        val worstObs = HopObstructionPoint(
            latitude = 42.1600,
            longitude = -80.0300,
            distanceFromOriginKm = 8.5,
            terrainElevationMeters = 310.0,
            earthBulgeMeters = 1.2,
            effectiveTerrainMeters = 311.2,
            rayElevationMeters = 285.0,
            clearanceMeters = -26.2,
            fresnelRatio = -0.85,
            status = ViewshedPointStatus.OBSTRUCTED
        )
        val directBaseline = BridgeHopEvaluation(
            distanceKm = 17.6,
            status = ViewshedPointStatus.OBSTRUCTED,
            predictedRssiDbm = -138.0,
            linkMarginDb = -8.0,
            worstClearanceMeters = -26.2,
            minFresnelRatio = -0.85,
            worstObstruction = worstObs,
            obstructions = listOf(worstObs),
            reverseRssiDbm = -138.0,
            reverseLinkMarginDb = -8.0,
            bottleneckLinkMarginDb = -8.0
        )

        val relay1Tx = BridgeHopEvaluation(
            distanceKm = 9.2,
            status = ViewshedPointStatus.CLEAR,
            predictedRssiDbm = -119.5,
            linkMarginDb = 10.5,
            worstClearanceMeters = 14.0,
            minFresnelRatio = 0.92,
            reverseRssiDbm = -120.5,
            reverseLinkMarginDb = 9.5,
            bottleneckLinkMarginDb = 9.5
        )
        val relay1Rx = BridgeHopEvaluation(
            distanceKm = 9.8,
            status = ViewshedPointStatus.CLEAR,
            predictedRssiDbm = -118.0,
            linkMarginDb = 12.0,
            worstClearanceMeters = 18.0,
            minFresnelRatio = 1.05,
            reverseRssiDbm = -118.5,
            reverseLinkMarginDb = 11.5,
            bottleneckLinkMarginDb = 11.5
        )
        val candidate1 = RelayCandidate(
            rank = 1,
            latitude = 42.1650,
            longitude = -80.0450,
            groundElevationMeters = 340.0,
            txHop = relay1Tx,
            rxHop = relay1Rx,
            worstLinkMarginDb = 9.5,
            minFresnelRatio = 0.92,
            tier = BridgeRankTier.MUTUAL_CLEAR_LOS,
            inViewshedOverlap = true
        )

        val relay2Tx = relay1Tx.copy(
            status = ViewshedPointStatus.GRAZING,
            predictedRssiDbm = -127.5,
            linkMarginDb = 2.5,
            reverseRssiDbm = -128.0,
            reverseLinkMarginDb = 2.0,
            bottleneckLinkMarginDb = 2.0,
            minFresnelRatio = 0.42
        )
        val relay2Rx = relay1Rx.copy(
            predictedRssiDbm = -126.0,
            linkMarginDb = 4.0,
            reverseRssiDbm = -126.5,
            reverseLinkMarginDb = 3.5,
            bottleneckLinkMarginDb = 3.5
        )
        val candidate2 = RelayCandidate(
            rank = 2,
            latitude = 42.1550,
            longitude = -80.0100,
            groundElevationMeters = 315.0,
            txHop = relay2Tx,
            rxHop = relay2Rx,
            worstLinkMarginDb = 2.0,
            minFresnelRatio = 0.42,
            tier = BridgeRankTier.GRAZING_BRIDGE,
            inViewshedOverlap = true
        )

        return BridgeResult(
            params = params,
            txGroundElevationMeters = 220.0,
            rxGroundElevationMeters = 230.0,
            directDistanceKm = 17.6,
            directBaseline = directBaseline,
            bitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888),
            northLat = 42.26,
            southLat = 42.06,
            westLon = -80.15,
            eastLon = -79.91,
            txCoveredAreaKm2 = 42.0,
            rxCoveredAreaKm2 = 38.0,
            mutualOverlapAreaKm2 = 14.5,
            candidatesEvaluated = 24,
            topCandidates = listOf(candidate1, candidate2),
            tileCountUsed = 1,
            computeTimeMs = 12L
        )
    }

    @Test
    fun roomMigration2To3_preservesExistingDataDefaultsLockFalseAndProtectsLockedNodesFromLiveUpsert(): Unit = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val dbName = "migration_2_3_lock_test.db"
        app.deleteDatabase(dbName)
        val dbFile = app.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        val sqlite = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        sqlite.execSQL(
            """
            CREATE TABLE IF NOT EXISTS planned_nodes (
                id TEXT PRIMARY KEY NOT NULL,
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
                rawJson TEXT NOT NULL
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
                id, nodeNum, longName, shortName, role, hwModel,
                latitude, longitude, antennaHeightFeet, txPowerDbm, antennaGainDbi,
                isVirtual, viaMqtt, isFavorite, isSelf, isEdited,
                maskLocationOnExport, overrideLocation, overrideTelemetry, overrideName,
                rawJson
            ) VALUES (
                '!00001234', 4660, 'Deployed Water Tower', 'WTWR', 'ROUTER', 'STATION_G2',
                42.125, -80.085, 55.0, 30.0, 6.0,
                0, 0, 1, 0, 0,
                0, 0, 0, 0,
                '{}'
            )
            """.trimIndent()
        )
        sqlite.version = 2
        sqlite.close()

        val migratedDb = Room.databaseBuilder(
            app.applicationContext,
            RfPlannerDatabase::class.java,
            dbName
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

        val dao = migratedDb.plannedNodeDao()
        val initial = dao.getById("!00001234")
        assertNotNull(initial)
        assertFalse(initial!!.isConfigLocked)
        assertEquals(55.0, initial.antennaHeightFeet!!, 1e-4)

        // Ensure telemetry table survived migration cleanly
        migratedDb.telemetryHistoryDao().insertTelemetrySample(
            TelemetrySampleEntity(
                nodeNum = 4660,
                timestampMs = 1_750_000_000_000L,
                batteryLevel = 88
            )
        )

        // Lock node and verify live telemetry upsert protects coords/name/role/hwModel while updating telemetry
        dao.setNodeConfigLocked("!00001234", true)
        val lockedNode = dao.getById("!00001234")!!
        assertTrue(lockedNode.isConfigLocked)

        dao.upsertLiveNode(
            LiveTelemetryUpdate(
                nodeNum = 4660L,
                nodeId = "!00001234",
                longName = "Changed Firmware Name",
                shortName = "CHNG",
                role = "CLIENT",
                hwModel = "HELTEC_V3",
                latitude = 42.999,
                longitude = -80.999,
                altitude = 999,
                snr = 11.2,
                rssi = -65,
                batteryLevel = 91
            )
        )

        val afterUpsert = dao.getById("!00001234")!!
        assertTrue(afterUpsert.isConfigLocked)
        assertEquals("Deployed Water Tower", afterUpsert.longName)
        assertEquals("WTWR", afterUpsert.shortName)
        assertEquals("ROUTER", afterUpsert.role)
        assertEquals("STATION_G2", afterUpsert.hwModel)
        assertEquals(42.125, afterUpsert.latitude!!, 1e-6)
        assertEquals(-80.085, afterUpsert.longitude!!, 1e-6)
        assertEquals(55.0, afterUpsert.antennaHeightFeet!!, 1e-4)
        // Live telemetry metrics still update for health monitoring
        assertEquals(11.2, afterUpsert.lastRxSnr!!, 1e-4)
        assertEquals(-65, afterUpsert.lastRxRssi)
        assertEquals(91, afterUpsert.batteryLevel)

        migratedDb.close()
        app.deleteDatabase(dbName)
    }

    @Test
    fun relayBridgeEngine_fixOptionsRespectSiteLocksAndComputeCombinedProjection() {
        val unlockedFixes = RelayBridgeEngine.generateFixOptions(
            result = syntheticFailedBridgeResult(txLocked = false, rxLocked = false),
            currentModemPreset = "LONG_FAST"
        )
        assertTrue(unlockedFixes.any { it.action is FixAction.DeployRelayCandidate })
        assertTrue(unlockedFixes.any { it.action is FixAction.UpdateTxMastAgl })
        assertTrue(unlockedFixes.any { it.action is FixAction.UpdateTxRf })
        assertTrue(unlockedFixes.any { it.action is FixAction.UpdateRxMastAgl })
        assertTrue(unlockedFixes.any { it.action is FixAction.UpdateRxRf })
        assertTrue(unlockedFixes.any { it.action is FixAction.ChangeModemPreset })
        assertEquals((1..unlockedFixes.size).toList(), unlockedFixes.map { it.rank })

        val txLockedFixes = RelayBridgeEngine.generateFixOptions(
            result = syntheticFailedBridgeResult(txLocked = true, rxLocked = false),
            currentModemPreset = "LONG_FAST"
        )
        assertFalse(txLockedFixes.any { it.action is FixAction.UpdateTxMastAgl || it.action is FixAction.UpdateTxRf })
        assertTrue(txLockedFixes.any { it.action is FixAction.UpdateRxMastAgl || it.action is FixAction.UpdateRxRf })

        val rxLockedFixes = RelayBridgeEngine.generateFixOptions(
            result = syntheticFailedBridgeResult(txLocked = false, rxLocked = true),
            currentModemPreset = "LONG_FAST"
        )
        assertFalse(rxLockedFixes.any { it.action is FixAction.UpdateRxMastAgl || it.action is FixAction.UpdateRxRf })
        assertTrue(rxLockedFixes.any { it.action is FixAction.UpdateTxMastAgl || it.action is FixAction.UpdateTxRf })

        val bothLockedResult = syntheticFailedBridgeResult(txLocked = true, rxLocked = true)
        val bothLockedFixes = RelayBridgeEngine.generateFixOptions(
            result = bothLockedResult,
            currentModemPreset = "LONG_FAST"
        )
        assertTrue(bothLockedFixes.isNotEmpty())
        assertTrue(
            bothLockedFixes.all {
                it.action is FixAction.DeployRelayCandidate || it.action is FixAction.ChangeModemPreset
            }
        )

        // Combined projection math check: empty -> baseline, stacked -> cumulative sum + PASS upgrade
        val emptyProj = RelayBridgeEngine.computeCombinedProjection(bothLockedResult, emptyList())
        assertEquals(0.0, emptyProj.totalGainDb, 1e-4)
        assertEquals(-8.0, emptyProj.projectedCombinedMarginDb, 1e-4)
        assertEquals(LinkStatus.FAIL, emptyProj.projectedStatus)

        val txMast = unlockedFixes.first { it.action is FixAction.UpdateTxMastAgl }
        val rxRf = unlockedFixes.first { it.action is FixAction.UpdateRxRf }
        val slowestPreset = unlockedFixes.filter { it.action is FixAction.ChangeModemPreset }.maxBy { it.marginGainDb }
        val stackedProj = RelayBridgeEngine.computeCombinedProjection(
            result = syntheticFailedBridgeResult(),
            selectedFixes = listOf(txMast, rxRf, slowestPreset)
        )
        val expectedGain = txMast.marginGainDb + rxRf.marginGainDb + slowestPreset.marginGainDb
        assertEquals(expectedGain, stackedProj.totalGainDb, 1e-4)
        assertEquals(-8.0 + expectedGain, stackedProj.projectedCombinedMarginDb, 1e-4)
        assertEquals(LinkStatus.PASS, stackedProj.projectedStatus)
    }

    @Test
    fun bridgeAndViewshedViewModels_enforceSiteLocksHandleMultiFixStackingAndUndo() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val bridgeVm = BridgeViewModel(app)

        bridgeVm.setBridgeResultForTest(
            result = syntheticFailedBridgeResult(txLocked = false, rxLocked = false),
            txLocked = false,
            rxLocked = false,
            modemPreset = "LONG_FAST"
        )

        val fixes = bridgeVm.uiState.value.suggestedFixes
        assertTrue(fixes.isNotEmpty())

        // Pre-selected top fix
        assertEquals(1, bridgeVm.uiState.value.selectedFixIds.size)

        // Mutual exclusion for DeployRelayCandidate and previewCandidateIndex updates
        val relay1 = fixes.first { (it.action as? FixAction.DeployRelayCandidate)?.candidateIndex == 0 }
        val relay2 = fixes.first { (it.action as? FixAction.DeployRelayCandidate)?.candidateIndex == 1 }
        if (relay1.id !in bridgeVm.uiState.value.selectedFixIds) {
            bridgeVm.toggleFixSelection(relay1.id)
        }
        assertEquals(0, bridgeVm.uiState.value.previewCandidateIndex)

        bridgeVm.toggleFixSelection(relay2.id)
        assertFalse(relay1.id in bridgeVm.uiState.value.selectedFixIds)
        assertTrue(relay2.id in bridgeVm.uiState.value.selectedFixIds)
        assertEquals(1, bridgeVm.uiState.value.previewCandidateIndex)

        // Mutual exclusion for ChangeModemPreset + stacking with mast fix
        val presets = fixes.filter { it.action is FixAction.ChangeModemPreset }
        assertTrue(presets.size >= 2)
        val txMast = fixes.first { it.action is FixAction.UpdateTxMastAgl }
        bridgeVm.toggleFixSelection(txMast.id)
        bridgeVm.toggleFixSelection(presets[0].id)
        bridgeVm.toggleFixSelection(presets[1].id)
        assertFalse(presets[0].id in bridgeVm.uiState.value.selectedFixIds)
        assertTrue(presets[1].id in bridgeVm.uiState.value.selectedFixIds)
        assertTrue(txMast.id in bridgeVm.uiState.value.selectedFixIds)
        assertTrue(relay2.id in bridgeVm.uiState.value.selectedFixIds)

        // Apply stacked fixes -> check updates + Undo snapshot restoration
        val beforeApply = bridgeVm.uiState.value
        val expectedTxH = (txMast.action as FixAction.UpdateTxMastAgl).newHeightMeters.toFloat()
        val expectedPreset = presets[1].action as FixAction.ChangeModemPreset

        bridgeVm.applySelectedFixes()
        val applied = bridgeVm.uiState.value
        assertEquals(expectedTxH, applied.txAntennaHeightMeters, 1e-3f)
        assertEquals(expectedPreset.presetName, applied.modemPreset)
        assertEquals(expectedPreset.sensitivityDbm.toFloat(), applied.txSensitivityDbm, 1e-3f)
        assertEquals(1, applied.selectedCandidateIndex)
        assertNotNull(applied.deployedRelayCandidate)
        assertNull(applied.previewCandidateIndex)
        assertTrue(applied.canUndoLastFix)
        assertEquals(1L, applied.appliedFixEventNonce)

        bridgeVm.undoLastAppliedFix()
        val undone = bridgeVm.uiState.value
        assertEquals(beforeApply.txAntennaHeightMeters, undone.txAntennaHeightMeters, 1e-3f)
        assertEquals(beforeApply.modemPreset, undone.modemPreset)
        assertEquals(beforeApply.txSensitivityDbm, undone.txSensitivityDbm, 1e-3f)
        assertEquals(beforeApply.deployedRelayCandidate, undone.deployedRelayCandidate)
        assertFalse(undone.canUndoLastFix)

        // Apply single fix directly
        bridgeVm.applySingleFix(txMast.id)
        assertEquals(expectedTxH, bridgeVm.uiState.value.txAntennaHeightMeters, 1e-3f)
        assertTrue(bridgeVm.uiState.value.canUndoLastFix)

        // Locking TX/RX blocks RF mutations and pin dragging in BridgeViewModel
        val origTxLat = bridgeVm.uiState.value.txLat!!
        val origRxLat = bridgeVm.uiState.value.rxLat!!
        val origTxH = bridgeVm.uiState.value.txAntennaHeightMeters
        val origRxH = bridgeVm.uiState.value.rxAntennaHeightMeters
        bridgeVm.setTxConfigLocked(true)
        bridgeVm.setRxConfigLocked(true)
        bridgeVm.updateTxAntennaHeight(55f)
        bridgeVm.updateTxPowerDbm(35f)
        bridgeVm.onTxDragEnd(43.0, -79.0)
        bridgeVm.updateRxAntennaHeight(55f)
        bridgeVm.updateRxPowerDbm(35f)
        bridgeVm.onRxDragEnd(43.5, -78.5)
        assertEquals(origTxH, bridgeVm.uiState.value.txAntennaHeightMeters, 1e-3f)
        assertEquals(origRxH, bridgeVm.uiState.value.rxAntennaHeightMeters, 1e-3f)
        assertEquals(origTxLat, bridgeVm.uiState.value.txLat!!, 1e-6)
        assertEquals(origRxLat, bridgeVm.uiState.value.rxLat!!, 1e-6)

        // Locking TX/RX in ViewshedViewModel blocks height edits and pin drags
        val viewshedVm = ViewshedViewModel(app)
        viewshedVm.setCustomSiteCoordinate(42.10, -80.10)
        viewshedVm.setRxCustomCoordinate(42.18, -80.02)
        val vsTxH = viewshedVm.uiState.value.antennaHeightMeters
        val vsRxH = viewshedVm.uiState.value.rxAntennaHeightMeters
        viewshedVm.setTxConfigLocked(true)
        viewshedVm.setRxConfigLocked(true)
        viewshedVm.updateAntennaHeight(48f)
        viewshedVm.updateRxAntennaHeight(48f)
        viewshedVm.onTxDragEnd(44.0, -79.0)
        viewshedVm.onRxDragEnd(44.5, -78.5)
        assertEquals(vsTxH, viewshedVm.uiState.value.antennaHeightMeters, 1e-3f)
        assertEquals(vsRxH, viewshedVm.uiState.value.rxAntennaHeightMeters, 1e-3f)
        assertEquals(42.10, viewshedVm.uiState.value.txLat!!, 1e-6)
        assertEquals(42.18, viewshedVm.uiState.value.rxLat!!, 1e-6)
        viewshedVm.cancelActiveCalculations()
        bridgeVm.cancelActiveCalculations()
    }

    @Test
    fun siteRadioCard_andNodeInspector_renderLockBadgesAndDisableEditControlsWhenLocked() {
        var locked by mutableStateOf(true)
        var nodeState by mutableStateOf(sampleNode(isConfigLocked = true))

        composeRule.setContent {
            LEMeshTheme {
                androidx.compose.foundation.layout.Column(
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    SiteRadioAndMastCard(
                        role = "TX",
                        label = "Summit Router",
                        lat = 42.125,
                        lon = -80.085,
                        groundElevationMeters = 250.0,
                        isElevLoading = false,
                        accentColor = HorizonColors.Amber,
                        mastHeightMeters = 15f,
                        powerDbm = 27f,
                        antennaGainDbi = 5.8f,
                        sensitivityDbm = -130f,
                        plottedNodes = emptyList(),
                        tagPrefix = "viewshed_tx",
                        pickNodeTestTag = "viewshed_tx_pick_node",
                        onSelectNode = {},
                        onMastHeightChange = {},
                        onPowerChange = {},
                        onAntennaGainChange = {},
                        onSensitivityChange = {},
                        isConfigLocked = locked,
                        onToggleConfigLock = { locked = !locked }
                    )

                    NodeInspectorContent(
                        node = nodeState,
                        selfNode = null,
                        onEditNode = {},
                        onToggleNodeConfigLock = { _, next ->
                            nodeState = nodeState.copy(isConfigLocked = next)
                        }
                    )
                }
            }
        }

        // SiteRadioAndMastCard locked state + disabled mast slider/input
        composeRule.onNodeWithTag("viewshed_tx_locked_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("viewshed_tx_rf_toggle").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("viewshed_tx_mast_slider").assertIsNotEnabled()
        composeRule.onNodeWithTag("viewshed_tx_mast_input").assertIsNotEnabled()

        // NodeInspectorContent locked badge + disabled Edit Node button -> unlock enables Edit
        composeRule.onNodeWithTag("inspector_locked_badge").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("inspector_tab_2").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inspector_edit_node_button").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag("inspector_tab_1").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inspector_config_lock_toggle").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inspector_locked_badge").assertDoesNotExist()
        composeRule.onNodeWithTag("inspector_tab_2").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inspector_edit_node_button").performScrollTo().assertIsEnabled()

        // Unlocking SiteRadioAndMastCard removes badge and re-enables mast slider/input
        composeRule.onNodeWithTag("viewshed_tx_lock_toggle").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("viewshed_tx_locked_badge").assertDoesNotExist()
        composeRule.onNodeWithTag("viewshed_tx_mast_slider").assertIsEnabled()
        composeRule.onNodeWithTag("viewshed_tx_mast_input").assertIsEnabled()
    }

    @Test
    fun bridgeScorecardSection_rendersLockedPillCombinedProjectionAndMultiFixAcceptCta() {
        val result = syntheticFailedBridgeResult(txLocked = true, rxLocked = true)
        val fixes = RelayBridgeEngine.generateFixOptions(result, "LONG_FAST")
        var selectedIds by mutableStateOf(emptySet<String>())
        var singleAppliedId: String? = null
        var acceptClicks = 0

        composeRule.setContent {
            LEMeshTheme {
                androidx.compose.foundation.layout.Column(
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    BridgeScorecardSection(
                        result = result,
                        selectedCandidateIndex = 0,
                        onSelectCandidate = {},
                        txConfigLocked = true,
                        rxConfigLocked = true,
                        suggestedFixes = fixes,
                        selectedFixIds = selectedIds,
                        onToggleFixSelection = { id ->
                            selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
                        },
                        onApplySingleFix = { singleAppliedId = it },
                        onApplySelectedFixes = { acceptClicks++ }
                    )
                }
            }
        }

        composeRule.onNodeWithTag("bridge_locked_relay_preset_badge").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("bridge_combined_projected_margin").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Select Fix(es) to Apply").assertExists()

        val firstFix = fixes[0]
        val secondFix = fixes[1]

        // Select 1st fix -> Accept Fix #1 (...)
        composeRule.onNodeWithTag("bridge_fix_card_${firstFix.id}").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Accept Fix #1", substring = true).assertExists()

        // Select 2nd fix -> Accept 2 Selected Fixes (...)
        composeRule.onNodeWithTag("bridge_fix_card_${secondFix.id}").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Accept 2 Selected Fixes", substring = true).assertExists()

        // Tap Accept CTA & single Apply button
        composeRule.onNodeWithTag("accept_selected_fixes_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(1, acceptClicks)

        composeRule.onNodeWithTag("apply_single_fix_${firstFix.id}").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(firstFix.id, singleAppliedId)
    }
}
