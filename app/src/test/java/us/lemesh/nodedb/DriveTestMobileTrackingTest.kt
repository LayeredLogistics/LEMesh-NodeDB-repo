package us.lemesh.nodedb

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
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
import us.lemesh.nodedb.data.ActiveLocationSource
import us.lemesh.nodedb.data.DriveTestSegmentTier
import us.lemesh.nodedb.data.LivePacketEvent
import us.lemesh.nodedb.data.LiveTravelTelemetry
import us.lemesh.nodedb.data.LiveTravelTracker
import us.lemesh.nodedb.data.LocationRequestProfile
import us.lemesh.nodedb.data.LocationTrackingMode
import us.lemesh.nodedb.data.MeshGeoUtils
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.MotionAdaptiveState
import us.lemesh.nodedb.data.RfPlannerDatabase
import us.lemesh.nodedb.data.SurveyTrailPoint
import us.lemesh.nodedb.data.SurveyTrailRecorder
import us.lemesh.nodedb.data.TelemetryHistoryRepository
import us.lemesh.nodedb.ui.BridgeViewModel
import us.lemesh.nodedb.ui.CameraFollowMode
import us.lemesh.nodedb.ui.CenterTargetSource
import us.lemesh.nodedb.ui.SiteRadioAndMastCard
import us.lemesh.nodedb.ui.ViewshedViewModel
import us.lemesh.nodedb.ui.resolveCenterOnNodeOrGpsTarget
import us.lemesh.nodedb.ui.state.ViewshedRangePreset
import us.lemesh.nodedb.ui.state.WorkspaceMode
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.LEMeshTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DriveTestMobileTrackingTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun makeRemotePacket(
        id: Long = 1L,
        timestampMs: Long = 1_000_000L,
        fromNodeNum: Int = 0x2222,
        fromDisplayName: String = "Ridge Repeater",
        rxSnr: Float? = 6.5f,
        rxRssi: Int? = -89,
        portName: String = "TEXT_MESSAGE_APP",
        isSystemAlert: Boolean = false
    ) = LivePacketEvent(
        id = id,
        timestampMs = timestampMs,
        fromNodeNum = fromNodeNum,
        fromDisplayName = fromDisplayName,
        toNodeNum = -1,
        portNum = 1,
        portName = portName,
        rxSnr = rxSnr,
        rxRssi = rxRssi,
        hopStart = 3,
        hopLimit = 2,
        decodedSummary = "Ping",
        isRoutingError = false,
        routingErrorName = null,
        rawHex = "00",
        rawBase64 = "AA==",
        wireFieldBreakdown = emptyList(),
        isSystemAlert = isSystemAlert
    )

    @Test
    fun motionAdaptive_stationaryPromotesAndDemotesCleanly() {
        val baseLat = 42.1292
        val baseLon = -80.0851
        val t0 = 1_750_000_000_000L

        // First fix starts stationary
        val s0 = LiveTravelTracker.evaluateMotionTransition(
            state = MotionAdaptiveState(),
            lat = baseLat,
            lon = baseLon,
            speedMps = 0.1f,
            bearingDeg = 45f,
            trackingMode = LocationTrackingMode.AUTO_MOTION,
            nowMs = t0
        )
        assertFalse(s0.isActiveTravel)
        assertEquals(
            LocationRequestProfile.STATIONARY,
            LiveTravelTracker.resolveTargetProfile(LocationTrackingMode.AUTO_MOTION, s0.isActiveTravel)
        )

        // Small jitter < 15m stays stationary
        val near = LiveTravelTracker.destinationPoint(baseLat, baseLon, 90.0, 6.0)
        val s1 = LiveTravelTracker.evaluateMotionTransition(
            state = s0,
            lat = near.first,
            lon = near.second,
            speedMps = 0.2f,
            bearingDeg = 90f,
            trackingMode = LocationTrackingMode.AUTO_MOTION,
            nowMs = t0 + 10_000L
        )
        assertFalse(s1.isActiveTravel)

        // Moving > 15m or > 1.2 m/s promotes immediately to Active Travel (1Hz)
        val moved = LiveTravelTracker.destinationPoint(baseLat, baseLon, 45.0, 22.0)
        val s2 = LiveTravelTracker.evaluateMotionTransition(
            state = s1,
            lat = moved.first,
            lon = moved.second,
            speedMps = 4.5f,
            bearingDeg = 45f,
            trackingMode = LocationTrackingMode.AUTO_MOTION,
            nowMs = t0 + 15_000L
        )
        assertTrue(s2.isActiveTravel)
        assertEquals(
            LocationRequestProfile.ACTIVE_TRAVEL,
            LiveTravelTracker.resolveTargetProfile(LocationTrackingMode.AUTO_MOTION, s2.isActiveTravel)
        )

        // Stop briefly (20s < 45s cooldown) -> stays in Active Travel
        val s3 = LiveTravelTracker.evaluateMotionTransition(
            state = s2,
            lat = moved.first,
            lon = moved.second,
            speedMps = 0.1f,
            bearingDeg = 45f,
            trackingMode = LocationTrackingMode.AUTO_MOTION,
            nowMs = t0 + 35_000L
        )
        assertTrue(s3.isActiveTravel)

        // Still slow at 44s -> still Active Travel
        val s4 = LiveTravelTracker.evaluateMotionTransition(
            state = s3,
            lat = moved.first,
            lon = moved.second,
            speedMps = 0.2f,
            bearingDeg = 45f,
            trackingMode = LocationTrackingMode.AUTO_MOTION,
            nowMs = t0 + 35_000L + 24_000L // 24s after slow start at t0+35_000
        )
        assertTrue(s4.isActiveTravel)

        // Still slow after >= 45s cooldown -> demotes back to Stationary
        val s5 = LiveTravelTracker.evaluateMotionTransition(
            state = s4,
            lat = moved.first,
            lon = moved.second,
            speedMps = 0.0f,
            bearingDeg = 45f,
            trackingMode = LocationTrackingMode.AUTO_MOTION,
            nowMs = t0 + 35_000L + 45_500L
        )
        assertFalse(s5.isActiveTravel)

        // ALWAYS_1HZ stays active even at 0 m/s; RADIO_GPS_ONLY stays off
        val forced1Hz = LiveTravelTracker.evaluateMotionTransition(
            state = MotionAdaptiveState(),
            lat = baseLat,
            lon = baseLon,
            speedMps = 0f,
            bearingDeg = 0f,
            trackingMode = LocationTrackingMode.ALWAYS_1HZ,
            nowMs = t0
        )
        assertTrue(forced1Hz.isActiveTravel)
        assertEquals(
            LocationRequestProfile.ACTIVE_TRAVEL,
            LiveTravelTracker.resolveTargetProfile(LocationTrackingMode.ALWAYS_1HZ, forced1Hz.isActiveTravel)
        )
        assertEquals(
            LocationRequestProfile.OFF,
            LiveTravelTracker.resolveTargetProfile(LocationTrackingMode.RADIO_GPS_ONLY, false)
        )
    }

    @Test
    fun applyLiveTravelToDisplayNodes_updatesOnlyConnectedRadioAndRespectsRadioGpsOnly() {
        val localNode = MeshNode(
            num = 1001L,
            id = "!000003e9",
            longName = "Mobile Radio",
            shortName = "MOB",
            latitude = 42.1000,
            longitude = -80.1000,
            altitude = 210,
            isSelf = true
        )
        val remoteNode = MeshNode(
            num = 2002L,
            id = "!000007d2",
            longName = "Tower Relay",
            shortName = "TWR",
            latitude = 42.2000,
            longitude = -80.2000,
            altitude = 380,
            isSelf = false
        )
        val liveTelemetry = LiveTravelTelemetry(
            connectedNodeNum = 1001L,
            activeSource = ActiveLocationSource.PHONE_GNSS_TRAVEL,
            trackingMode = LocationTrackingMode.AUTO_MOTION,
            latitude = 42.1555,
            longitude = -80.0555,
            bearingDeg = 135f,
            isInActiveTravel = true,
            hasLocationPermission = true
        )

        val shifted = LiveTravelTracker.applyLiveTravelToDisplayNodes(
            nodes = listOf(localNode, remoteNode),
            telemetry = liveTelemetry
        )
        assertEquals(42.1555, shifted[0].latitude!!, 1e-6)
        assertEquals(-80.0555, shifted[0].longitude!!, 1e-6)
        assertEquals(210, shifted[0].altitude) // altitude preserved
        assertEquals(42.2000, shifted[1].latitude!!, 1e-6)
        assertEquals(-80.2000, shifted[1].longitude!!, 1e-6)

        // RADIO_GPS_ONLY does not shift with phone GNSS
        val unchanged = LiveTravelTracker.applyLiveTravelToDisplayNodes(
            nodes = listOf(localNode, remoteNode),
            telemetry = liveTelemetry.copy(trackingMode = LocationTrackingMode.RADIO_GPS_ONLY)
        )
        assertEquals(42.1000, unchanged[0].latitude!!, 1e-6)
    }

    @Test
    fun cameraFollowMode_cyclesAndCenterPriorityRespectsLiveTravel() {
        assertEquals(CameraFollowMode.FOLLOW_NORTH_UP, CameraFollowMode.FREE_PAN.nextMode())
        assertEquals(CameraFollowMode.DRIVE_COURSE_UP, CameraFollowMode.FOLLOW_NORTH_UP.nextMode())
        assertEquals(CameraFollowMode.FREE_PAN, CameraFollowMode.DRIVE_COURSE_UP.nextMode())

        val resolved = resolveCenterOnNodeOrGpsTarget(
            allNodes = emptyList(),
            selfNode = null,
            connectedRadioNodeNum = 1001L,
            deviceLocation = null,
            activeMode = WorkspaceMode.MESH,
            viewshedRangePreset = ViewshedRangePreset.DEM_10KM,
            viewshedTxLat = null,
            viewshedTxLon = null,
            bridgeTxLat = null,
            bridgeTxLon = null,
            lidarTxLat = null,
            lidarTxLon = null,
            liveTravelTelemetry = LiveTravelTelemetry(
                connectedNodeNum = 1001L,
                activeSource = ActiveLocationSource.PHONE_GNSS_TRAVEL,
                trackingMode = LocationTrackingMode.AUTO_MOTION,
                latitude = 42.14,
                longitude = -80.07,
                hasLocationPermission = true
            )
        )
        assertNotNull(resolved)
        assertEquals(CenterTargetSource.DEVICE_GPS, resolved!!.source)
        assertEquals(42.14, resolved.point.latitude, 1e-6)
        assertEquals(-80.07, resolved.point.longitude, 1e-6)
    }

    @Test
    fun surveyTrailRecorder_throttles25mOr5s_classifiesSnrAndDeadZone_andClears() {
        val recorder = SurveyTrailRecorder()
        val myNum = 0x1111L
        val t0 = 1_750_000_000_000L
        val firehose = listOf(
            makeRemotePacket(id = 1L, timestampMs = t0 - 1_000L, fromNodeNum = myNum.toInt(), fromDisplayName = "MY", rxSnr = 12f),
            makeRemotePacket(id = 2L, timestampMs = t0 - 2_000L, fromNodeNum = 0x2222, fromDisplayName = "Ridge Repeater", rxSnr = 5.5f, rxRssi = -85),
            makeRemotePacket(id = 3L, timestampMs = t0 - 500L, fromNodeNum = 0, fromDisplayName = "System", portName = "MALFORMED", isSystemAlert = true)
        )

        // Most recent valid remote packet skips MY local and system/malformed packets
        val remote = SurveyTrailRecorder.findMostRecentRemotePacket(firehose, myNum)
        assertNotNull(remote)
        assertEquals("Ridge Repeater", remote!!.fromDisplayName)

        // First fix recorded -> EMERALD
        val p1 = recorder.recordLiveTravelFix(
            latitude = 42.1292,
            longitude = -80.0851,
            altitudeMeters = 225,
            localNodeLabel = "MOB",
            packetFirehose = firehose,
            myNodeNum = myNum,
            nowMs = t0
        )
        assertNotNull(p1)
        assertEquals(DriveTestSegmentTier.EMERALD, p1!!.tier)
        assertEquals("Ridge Repeater", p1.fromNodeName)
        assertEquals(-85, p1.rssiDbm)

        // Within 25m and 5s -> throttled out
        val near = LiveTravelTracker.destinationPoint(42.1292, -80.0851, 90.0, 10.0)
        val skipped = recorder.recordLiveTravelFix(
            latitude = near.first,
            longitude = near.second,
            packetFirehose = firehose,
            myNodeNum = myNum,
            nowMs = t0 + 2_000L
        )
        assertNull(skipped)
        assertEquals(1, recorder.state.value.points.size)

        // Moved >= 25m -> AMBER SNR (-5.0 dB)
        val far = LiveTravelTracker.destinationPoint(42.1292, -80.0851, 90.0, 35.0)
        val amberFirehose = listOf(
            makeRemotePacket(id = 4L, timestampMs = t0 + 2_500L, fromNodeNum = 0x3333, fromDisplayName = "Lake Base", rxSnr = -5.0f, rxRssi = -108)
        )
        val p2 = recorder.recordLiveTravelFix(
            latitude = far.first,
            longitude = far.second,
            packetFirehose = amberFirehose,
            myNodeNum = myNum,
            nowMs = t0 + 3_000L
        )
        assertNotNull(p2)
        assertEquals(DriveTestSegmentTier.AMBER, p2!!.tier)

        // Elapsed >= 5s even if stationary -> CRIMSON SNR (-14.0 dB)
        val crimsonFirehose = listOf(
            makeRemotePacket(id = 5L, timestampMs = t0 + 8_000L, fromNodeNum = 0x3333, fromDisplayName = "Lake Base", rxSnr = -14.0f, rxRssi = -119)
        )
        val p3 = recorder.recordLiveTravelFix(
            latitude = far.first,
            longitude = far.second,
            packetFirehose = crimsonFirehose,
            myNodeNum = myNum,
            nowMs = t0 + 9_000L
        )
        assertNotNull(p3)
        assertEquals(DriveTestSegmentTier.CRIMSON, p3!!.tier)

        // > 90s since last packet -> DEAD_ZONE
        val p4 = recorder.recordLiveTravelFix(
            latitude = far.first,
            longitude = far.second,
            packetFirehose = crimsonFirehose,
            myNodeNum = myNum,
            nowMs = t0 + 100_000L
        )
        assertNotNull(p4)
        assertEquals(DriveTestSegmentTier.DEAD_ZONE, p4!!.tier)
        assertNull(p4.snrDb)

        recorder.clearTrail()
        assertTrue(recorder.state.value.points.isEmpty())
    }

    @Test
    fun followMe_togglesLockGuardsAnd50m5sThrottle_inViewshedAndBridge() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewshedVm = ViewshedViewModel(app)
        val bridgeVm = BridgeViewModel(app)
        val t0 = 1_750_000_000_000L

        viewshedVm.toggleTxFollowMe()
        assertTrue(viewshedVm.uiState.value.isTxFollowMeEnabled)
        assertTrue(viewshedVm.onLiveConnectedPositionUpdated(42.1292, -80.0851, 220.0, t0))
        assertEquals(42.1292, viewshedVm.uiState.value.txLat!!, 1e-6)
        assertEquals("MY (GPS Link)", viewshedVm.uiState.value.siteLabel)

        // Within 50m and 5s -> throttled out
        val near = LiveTravelTracker.destinationPoint(42.1292, -80.0851, 90.0, 20.0)
        assertFalse(viewshedVm.onLiveConnectedPositionUpdated(near.first, near.second, 222.0, t0 + 2_000L))

        // >= 50m -> applied
        val far = LiveTravelTracker.destinationPoint(42.1292, -80.0851, 90.0, 65.0)
        assertTrue(viewshedVm.onLiveConnectedPositionUpdated(far.first, far.second, 225.0, t0 + 3_000L))
        assertEquals(far.first, viewshedVm.uiState.value.txLat!!, 1e-6)

        // Locking TX automatically disables TX Follow Me
        viewshedVm.setTxConfigLocked(true)
        assertFalse(viewshedVm.uiState.value.isTxFollowMeEnabled)
        viewshedVm.toggleTxFollowMe() // stays disabled while locked
        assertFalse(viewshedVm.uiState.value.isTxFollowMeEnabled)

        // BridgeViewModel RX Follow Me + Swap + Lock
        bridgeVm.toggleRxFollowMe()
        assertTrue(bridgeVm.uiState.value.isRxFollowMeEnabled)
        assertTrue(bridgeVm.onLiveConnectedPositionUpdated(42.1400, -80.0700, 240.0, t0))
        assertEquals(42.1400, bridgeVm.uiState.value.rxLat!!, 1e-6)
        bridgeVm.swapTxAndRx()
        assertTrue(bridgeVm.uiState.value.isTxFollowMeEnabled)
        assertFalse(bridgeVm.uiState.value.isRxFollowMeEnabled)
        bridgeVm.setTxConfigLocked(true)
        assertFalse(bridgeVm.uiState.value.isTxFollowMeEnabled)
    }

    @Test
    fun migration6to7_preservesExistingDataAndPersistsDriveTestTrackAndClear() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val dbFile = app.getDatabasePath("drivetest_migration_v6_v7_test.db")
        if (dbFile.exists()) dbFile.delete()

        val rawDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        rawDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `planned_nodes` (
                `id` TEXT NOT NULL,
                `nodeNum` INTEGER,
                `longName` TEXT NOT NULL,
                `shortName` TEXT NOT NULL,
                `role` TEXT,
                `hwModel` TEXT,
                `latitude` REAL,
                `longitude` REAL,
                `groundElevationMeters` REAL,
                `antennaHeightFeet` REAL,
                `txPowerDbm` REAL,
                `antennaGainDbi` REAL,
                `cableLossDb` REAL,
                `modemPreset` TEXT,
                `isVirtual` INTEGER NOT NULL,
                `lastHeardTimestampMs` INTEGER,
                `lastRxSnr` REAL,
                `lastRxRssi` INTEGER,
                `batteryLevel` INTEGER,
                `notes` TEXT,
                `altitude` INTEGER,
                `hopsAway` INTEGER,
                `viaMqtt` INTEGER NOT NULL,
                `isFavorite` INTEGER NOT NULL,
                `isSelf` INTEGER NOT NULL,
                `isEdited` INTEGER NOT NULL,
                `customColorArgb` INTEGER,
                `maskLocationOnExport` INTEGER NOT NULL,
                `overrideLocation` INTEGER NOT NULL,
                `overrideTelemetry` INTEGER NOT NULL,
                `overrideName` INTEGER NOT NULL,
                `voltage` REAL,
                `channelUtilization` REAL,
                `airUtilTx` REAL,
                `uptimeSeconds` INTEGER,
                `temperature` REAL,
                `relativeHumidity` REAL,
                `barometricPressure` REAL,
                `envVoltage` REAL,
                `envCurrent` REAL,
                `iaq` INTEGER,
                `lux` REAL,
                `windDirection` INTEGER,
                `windSpeed` REAL,
                `neighborLinksJson` TEXT,
                `rawJson` TEXT NOT NULL,
                `isConfigLocked` INTEGER NOT NULL,
                `batteryChemistry` TEXT NOT NULL,
                `batteryNominalVoltage` REAL NOT NULL,
                `batteryCapacityMah` INTEGER NOT NULL,
                `avgCurrentDrawMa` REAL NOT NULL,
                `solarPanelWatts` REAL NOT NULL,
                `panelTiltDegrees` INTEGER NOT NULL,
                `chargeControllerType` TEXT NOT NULL,
                `controllerEfficiencyPct` INTEGER NOT NULL,
                `winterHeaterWatts` REAL NOT NULL,
                `heaterDutyCyclePct` INTEGER NOT NULL,
                `winterDeratingPct` INTEGER NOT NULL,
                `lastChUtilTimestampMs` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        rawDb.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_planned_nodes_nodeNum` ON `planned_nodes` (`nodeNum`)")
        rawDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `dataset_meta` (
                `id` INTEGER NOT NULL,
                `hasLoadedFile` INTEGER NOT NULL,
                `loadedFileName` TEXT,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        rawDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `telemetry_samples` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `nodeNum` INTEGER NOT NULL,
                `timestampMs` INTEGER NOT NULL,
                `batteryLevel` INTEGER,
                `voltage` REAL,
                `channelUtilization` REAL,
                `airUtilTx` REAL,
                `uptimeSeconds` INTEGER,
                `temperatureCelsius` REAL,
                `relativeHumidity` REAL,
                `barometricPressure` REAL,
                `envVoltage` REAL,
                `envCurrent` REAL,
                `iaq` INTEGER,
                `lux` REAL,
                `windDirection` INTEGER,
                `windSpeed` REAL,
                `rxSnr` REAL,
                `rxRssi` INTEGER
            )
            """.trimIndent()
        )
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_telemetry_samples_nodeNum_timestampMs` ON `telemetry_samples` (`nodeNum`, `timestampMs`)")
        rawDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `gps_track_points` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `nodeNum` INTEGER NOT NULL,
                `timestampMs` INTEGER NOT NULL,
                `latitude` REAL NOT NULL,
                `longitude` REAL NOT NULL,
                `altitudeMeters` INTEGER,
                `rxSnr` REAL
            )
            """.trimIndent()
        )
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_gps_track_points_nodeNum_timestampMs` ON `gps_track_points` (`nodeNum`, `timestampMs`)")
        rawDb.execSQL(
            "INSERT INTO `gps_track_points` (nodeNum, timestampMs, latitude, longitude, altitudeMeters, rxSnr) VALUES (1001, 1750000000000, 42.12, -80.08, 220, 4.5)"
        )
        rawDb.version = 6
        rawDb.close()

        val db = Room.databaseBuilder(app, RfPlannerDatabase::class.java, dbFile.name)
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

        try {
            val existing = db.telemetryHistoryDao().getGpsTrackPointsOnce(1001, 0L)
            assertEquals(1, existing.size)
            assertEquals(4.5f, existing[0].rxSnr!!, 1e-4f)
            assertNull(existing[0].fromNodeName)

            val repo = TelemetryHistoryRepository(db.telemetryHistoryDao())
            val recorded = repo.recordDriveTestPoint(
                nodeNum = 1001,
                point = SurveyTrailPoint(
                    latitude = 42.13,
                    longitude = -80.09,
                    altitudeMeters = 235,
                    snrDb = 8.2,
                    rssiDbm = -82,
                    timestampMs = 1_750_000_010_000L,
                    nodeLabel = "MOB",
                    fromNodeName = "Summit Repeater",
                    elapsedSinceLastPacketMs = 1_200L
                )
            )
            assertTrue(recorded)
            val afterInsert = db.telemetryHistoryDao().getGpsTrackPointsOnce(1001, 0L)
            assertEquals(2, afterInsert.size)
            assertEquals("Summit Repeater", afterInsert[1].fromNodeName)
            assertEquals(-82, afterInsert[1].rxRssi)
            assertEquals(1_200L, afterInsert[1].elapsedSinceLastPacketMs)

            repo.clearDriveTestTrack(1001)
            val afterClear = db.telemetryHistoryDao().getGpsTrackPointsOnce(1001, 0L)
            assertTrue(afterClear.isEmpty())
        } finally {
            db.close()
            dbFile.delete()
        }
    }

    @Test
    fun followMePill_respectsLockStateInComposeUi() {
        var clickedCount = 0
        composeRule.setContent {
            LEMeshTheme {
                SiteRadioAndMastCard(
                    role = "TX",
                    label = "MY (GPS Link)",
                    lat = 42.1292,
                    lon = -80.0851,
                    groundElevationMeters = 225.0,
                    isElevLoading = false,
                    accentColor = HorizonColors.Amber,
                    mastHeightMeters = 10f,
                    powerDbm = 22f,
                    antennaGainDbi = 3f,
                    sensitivityDbm = -130f,
                    plottedNodes = emptyList(),
                    tagPrefix = "viewshed_tx",
                    pickNodeTestTag = "viewshed_tx_pick_node",
                    onSelectNode = {},
                    onMastHeightChange = {},
                    onPowerChange = {},
                    onAntennaGainChange = {},
                    onSensitivityChange = {},
                    isConfigLocked = false,
                    isFollowMeEnabled = true,
                    onToggleFollowMe = { clickedCount++ }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("viewshed_tx_follow_me_pill").assertIsDisplayed().performClick()
        assertEquals(1, clickedCount)
    }
}
