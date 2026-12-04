package us.lemesh.nodedb

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import okio.ByteString.Companion.toByteString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.meshtastic.proto.Data
import org.meshtastic.proto.FromRadio
import org.meshtastic.proto.MeshPacket
import org.meshtastic.proto.PortNum
import org.meshtastic.proto.Position
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import us.lemesh.nodedb.data.BreadcrumbFixCandidate
import us.lemesh.nodedb.data.BreadcrumbRejectReason
import us.lemesh.nodedb.data.BreadcrumbSource
import us.lemesh.nodedb.data.GpsTrackPointEntity
import us.lemesh.nodedb.data.LiveTelemetryUpdate
import us.lemesh.nodedb.data.LiveTravelTracker
import us.lemesh.nodedb.data.LocationRequestProfile
import us.lemesh.nodedb.data.MeshtasticBleParser
import us.lemesh.nodedb.data.ParsedFromRadioEvent
import us.lemesh.nodedb.data.RfPlannerDatabase
import us.lemesh.nodedb.data.SurveyTrailPoint
import us.lemesh.nodedb.data.SurveyTrailRecorder
import us.lemesh.nodedb.data.TelemetryHistoryRepository
import us.lemesh.nodedb.data.TelemetryTimeframe
import us.lemesh.nodedb.data.TravelBreadcrumbTracker
import us.lemesh.nodedb.ui.computeTrackTotalDistanceKm

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BreadcrumbTrajectoryFilterTest {

    @Test
    fun tracker_enforcesMonotonicFixTimestampAnd2sDeduplication() {
        val tracker = TravelBreadcrumbTracker()
        val nodeNum = 0x11223344L
        val t0Sec = 1_750_000_100L

        val first = tracker.evaluateAndAccept(
            BreadcrumbFixCandidate(
                nodeNum = nodeNum,
                latitude = 42.1290,
                longitude = -80.0850,
                fixTimestampSec = t0Sec,
                receivedAtMs = t0Sec * 1000L,
                sourceType = BreadcrumbSource.NODE_RF
            )
        )
        assertEquals(1, first.acceptedFixes.size)

        // Duplicate / <= 2s fix timestamp arrives later via MQTT rebroadcast -> deduplicated
        val dup = tracker.evaluateAndAccept(
            BreadcrumbFixCandidate(
                nodeNum = nodeNum,
                latitude = 42.1292,
                longitude = -80.0852,
                fixTimestampSec = t0Sec + 2L,
                receivedAtMs = (t0Sec + 30L) * 1000L,
                sourceType = BreadcrumbSource.NODE_RF
            )
        )
        assertTrue(dup.acceptedFixes.isEmpty())
        assertEquals(BreadcrumbRejectReason.DUPLICATE_FIX_TIMESTAMP, dup.rejectedReason)

        // Stale out-of-order delayed RF packet (earlier fixTimestampSec despite later arrival) -> rejected
        val stale = tracker.evaluateAndAccept(
            BreadcrumbFixCandidate(
                nodeNum = nodeNum,
                latitude = 42.1200,
                longitude = -80.0950,
                fixTimestampSec = t0Sec - 15L,
                receivedAtMs = (t0Sec + 45L) * 1000L,
                sourceType = BreadcrumbSource.NODE_RF
            )
        )
        assertTrue(stale.acceptedFixes.isEmpty())
        assertEquals(BreadcrumbRejectReason.OUT_OF_ORDER_FIX_TIMESTAMP, stale.rejectedReason)

        // Newer forward point (> 2s) -> accepted
        val next = tracker.evaluateAndAccept(
            BreadcrumbFixCandidate(
                nodeNum = nodeNum,
                latitude = 42.1295,
                longitude = -80.0850,
                fixTimestampSec = t0Sec + 10L,
                receivedAtMs = (t0Sec + 12L) * 1000L,
                sourceType = BreadcrumbSource.NODE_RF
            )
        )
        assertEquals(1, next.acceptedFixes.size)
    }

    @Test
    fun qualityFilters_rejectCoarsePhoneAccuracyQuantizedPrecisionLowSatsAndHighPdop() {
        val tracker = TravelBreadcrumbTracker()
        val ts = 1_750_000_200L

        // Phone GNSS missing accuracy or > 30m -> rejected
        val missingAcc = tracker.evaluateAndAccept(
            BreadcrumbFixCandidate(
                nodeNum = 1001L,
                latitude = 42.13,
                longitude = -80.08,
                fixTimestampSec = ts,
                receivedAtMs = ts * 1000L,
                sourceType = BreadcrumbSource.PHONE_GPS,
                accuracyMeters = null
            )
        )
        assertEquals(BreadcrumbRejectReason.PHONE_ACCURACY_MISSING_OR_COARSE, missingAcc.rejectedReason)

        val coarseCell = tracker.evaluateAndAccept(
            BreadcrumbFixCandidate(
                nodeNum = 1001L,
                latitude = 42.13,
                longitude = -80.08,
                fixTimestampSec = ts + 5L,
                receivedAtMs = (ts + 5L) * 1000L,
                sourceType = BreadcrumbSource.PHONE_GPS,
                accuracyMeters = 45.0f
            )
        )
        assertEquals(BreadcrumbRejectReason.PHONE_ACCURACY_MISSING_OR_COARSE, coarseCell.rejectedReason)

        val finePhone = tracker.evaluateAndAccept(
            BreadcrumbFixCandidate(
                nodeNum = 1001L,
                latitude = 42.13,
                longitude = -80.08,
                fixTimestampSec = ts + 10L,
                receivedAtMs = (ts + 10L) * 1000L,
                sourceType = BreadcrumbSource.PHONE_GPS,
                accuracyMeters = 6.5f
            )
        )
        assertEquals(1, finePhone.acceptedFixes.size)

        // Radio POSITION_APP quantized precision_bits (1..28), low sats (< 4), high PDOP (> 600), or (0, 0)
        assertEquals(
            BreadcrumbRejectReason.INVALID_COORDINATE,
            TravelBreadcrumbTracker.validateNodePositionQuality(0.0, 0.0, 32, 8, 120)
        )
        assertEquals(
            BreadcrumbRejectReason.LOW_PRECISION_BITS,
            TravelBreadcrumbTracker.validateNodePositionQuality(42.13, -80.08, precisionBits = 13, satsInView = 8, pdop = 150)
        )
        assertEquals(
            BreadcrumbRejectReason.INSUFFICIENT_SATELLITES,
            TravelBreadcrumbTracker.validateNodePositionQuality(42.13, -80.08, precisionBits = 32, satsInView = 3, pdop = 150)
        )
        assertEquals(
            BreadcrumbRejectReason.HIGH_PDOP,
            TravelBreadcrumbTracker.validateNodePositionQuality(42.13, -80.08, precisionBits = 32, satsInView = 7, pdop = 650)
        )
        assertNull(
            TravelBreadcrumbTracker.validateNodePositionQuality(42.13, -80.08, precisionBits = 32, satsInView = 7, pdop = 180)
        )

        // MeshtasticBleParser extracts time, precision_bits, sats_in_view, and PDOP from POSITION_APP
        val posBytes = Position.ADAPTER.encode(
            Position(
                latitude_i = 421_300_000,
                longitude_i = -800_800_000,
                altitude = 230,
                time = 1_750_000_500,
                precision_bits = 14,
                sats_in_view = 3,
                PDOP = 720
            )
        )
        val parsed = MeshtasticBleParser.parseFromRadio(
            FromRadio.ADAPTER.encode(
                FromRadio(
                    packet = MeshPacket(
                        from = 0x11223344,
                        decoded = Data(portnum = PortNum.POSITION_APP, payload = posBytes.toByteString())
                    )
                )
            )
        ) as ParsedFromRadioEvent.TelemetryBatchEvent
        val upd = parsed.updates.single()
        assertEquals(1_750_000_500L, upd.fixTimestampSec)
        assertEquals(14, upd.precisionBits)
        assertEquals(3, upd.satsInView)
        assertEquals(720, upd.pdop)
    }

    @Test
    fun kinematicTeleportGuard_dropsSingleSpikeAndConfirmsTwoPointRelocation() {
        val tracker = TravelBreadcrumbTracker()
        val nodeNum = 0x2222L
        val t0 = 1_750_001_000L

        assertEquals(
            1,
            tracker.evaluateAndAccept(
                BreadcrumbFixCandidate(
                    nodeNum = nodeNum,
                    latitude = 42.1292,
                    longitude = -80.0851,
                    fixTimestampSec = t0,
                    receivedAtMs = t0 * 1000L,
                    sourceType = BreadcrumbSource.PHONE_GPS,
                    accuracyMeters = 5f
                )
            ).acceptedFixes.size
        )

        // Single wild jump 2 km east in 5 seconds (~400 m/s >> 55 m/s) -> held pending confirmation
        val jumpTarget = LiveTravelTracker.destinationPoint(42.1292, -80.0851, 90.0, 2_000.0)
        val spikeRes = tracker.evaluateAndAccept(
            BreadcrumbFixCandidate(
                nodeNum = nodeNum,
                latitude = jumpTarget.first,
                longitude = jumpTarget.second,
                fixTimestampSec = t0 + 5L,
                receivedAtMs = (t0 + 5L) * 1000L,
                sourceType = BreadcrumbSource.PHONE_GPS,
                accuracyMeters = 8f
            )
        )
        assertTrue(spikeRes.acceptedFixes.isEmpty())
        assertEquals(BreadcrumbRejectReason.TELEPORT_SPIKE_PENDING_CONFIRMATION, spikeRes.rejectedReason)

        // Next fix continues moving smoothly near original point -> outlier dropped, smooth road point accepted!
        val normalStep = LiveTravelTracker.destinationPoint(42.1292, -80.0851, 0.0, 120.0)
        val recovered = tracker.evaluateAndAccept(
            BreadcrumbFixCandidate(
                nodeNum = nodeNum,
                latitude = normalStep.first,
                longitude = normalStep.second,
                fixTimestampSec = t0 + 10L,
                receivedAtMs = (t0 + 10L) * 1000L,
                sourceType = BreadcrumbSource.PHONE_GPS,
                accuracyMeters = 5f
            )
        )
        assertEquals(1, recovered.acceptedFixes.size)
        assertEquals(normalStep.first, recovered.acceptedFixes[0].latitude, 1e-6)

        // Two consecutive points in a consistent direction after relocation -> confirms BOTH [pending, current]
        val reloc1 = LiveTravelTracker.destinationPoint(normalStep.first, normalStep.second, 45.0, 1_800.0)
        val hold = tracker.evaluateAndAccept(
            BreadcrumbFixCandidate(
                nodeNum = nodeNum,
                latitude = reloc1.first,
                longitude = reloc1.second,
                fixTimestampSec = t0 + 15L,
                receivedAtMs = (t0 + 15L) * 1000L,
                sourceType = BreadcrumbSource.PHONE_GPS,
                accuracyMeters = 4f
            )
        )
        assertEquals(BreadcrumbRejectReason.TELEPORT_SPIKE_PENDING_CONFIRMATION, hold.rejectedReason)

        val reloc2 = LiveTravelTracker.destinationPoint(reloc1.first, reloc1.second, 48.0, 100.0)
        val confirmed = tracker.evaluateAndAccept(
            BreadcrumbFixCandidate(
                nodeNum = nodeNum,
                latitude = reloc2.first,
                longitude = reloc2.second,
                fixTimestampSec = t0 + 20L,
                receivedAtMs = (t0 + 20L) * 1000L,
                sourceType = BreadcrumbSource.PHONE_GPS,
                accuracyMeters = 4f
            )
        )
        assertEquals(2, confirmed.acceptedFixes.size)
        assertEquals(reloc1.first, confirmed.acceptedFixes[0].latitude, 1e-6)
        assertEquals(reloc2.first, confirmed.acceptedFixes[1].latitude, 1e-6)
    }

    @Test
    fun surveyRecorder_separatesPhoneGpsAndNodeRf_andProfileUses2sAnd8m() {
        assertEquals(2_000L, LocationRequestProfile.ACTIVE_TRAVEL.minTimeMs)
        assertEquals(8f, LocationRequestProfile.ACTIVE_TRAVEL.minDistanceMeters)
        assertTrue(LocationRequestProfile.ACTIVE_TRAVEL.highAccuracy)

        val recorder = SurveyTrailRecorder()
        val myNum = 0x1111L
        val t0 = 1_750_002_000_000L
        recorder.setRecording(true, nowMs = t0)

        // Record genuine PHONE_GPS point with <= 30m accuracy
        val phonePt = recorder.recordLiveTravelFix(
            latitude = 42.1292,
            longitude = -80.0851,
            packetFirehose = emptyList(),
            myNodeNum = myNum,
            nowMs = t0,
            fixTimestampSec = t0 / 1000L,
            accuracyMeters = 6.0f,
            sourceType = BreadcrumbSource.PHONE_GPS,
            requireAccuracy = true
        )
        assertNotNull(phonePt)
        assertEquals(BreadcrumbSource.PHONE_GPS, phonePt!!.sourceType)

        // Coarse > 30m phone fix rejected
        val coarsePhonePt = recorder.recordLiveTravelFix(
            latitude = 42.1320,
            longitude = -80.0851,
            packetFirehose = emptyList(),
            myNodeNum = myNum,
            nowMs = t0 + 5_000L,
            fixTimestampSec = (t0 + 5_000L) / 1000L,
            accuracyMeters = 65.0f,
            sourceType = BreadcrumbSource.PHONE_GPS,
            requireAccuracy = true
        )
        assertNull(coarsePhonePt)

        // While phone tracking is active, incoming local POSITION_APP RF packet MUST NOT interleave
        recorder.recordTelemetryUpdates(
            updates = listOf(
                LiveTelemetryUpdate(
                    nodeNum = myNum,
                    nodeId = "!00001111",
                    latitude = 42.1100,
                    longitude = -80.1000,
                    isSelf = true,
                    fixTimestampSec = (t0 + 6_000L) / 1000L
                )
            ),
            myNodeNum = myNum,
            nowMs = t0 + 6_000L,
            isPhoneTrackingActive = true
        )
        assertEquals(1, recorder.state.value.points.size)
        assertTrue(recorder.state.value.points.all { it.sourceType == BreadcrumbSource.PHONE_GPS })
    }

    @Test
    fun polylinePreparation_splitsTimeAndDistanceGaps_andSimplifiesCollinearZigZags() {
        val t0Sec = 1_750_003_000L
        // 5 points along straight East line (~25m steps, tiny 0.5m lateral jitter < 3.5m RDP epsilon)
        // followed by a sharp 90-degree North turn, then a 10-minute tunnel gap -> second segment!
        val seg1Base = 42.1292
        val seg1Lon = -80.0851
        val pts = mutableListOf<GpsTrackPointEntity>()
        for (i in 0..4) {
            val east = LiveTravelTracker.destinationPoint(seg1Base, seg1Lon, 90.0, i * 30.0)
            val jittered = if (i in 1..3) {
                LiveTravelTracker.destinationPoint(east.first, east.second, if (i % 2 == 0) 0.0 else 180.0, 0.8)
            } else east
            pts += GpsTrackPointEntity(
                id = (i + 1).toLong(),
                nodeNum = 1001,
                timestampMs = (t0Sec + i * 5L) * 1000L,
                latitude = jittered.first,
                longitude = jittered.second,
                fixTimestampSec = t0Sec + i * 5L,
                receivedAtMs = (t0Sec + i * 5L) * 1000L,
                sourceType = BreadcrumbSource.PHONE_GPS.storageValue
            )
        }
        // Corner turn 60m North
        val endEast = LiveTravelTracker.destinationPoint(seg1Base, seg1Lon, 90.0, 4 * 30.0)
        val northCorner = LiveTravelTracker.destinationPoint(endEast.first, endEast.second, 0.0, 80.0)
        pts += GpsTrackPointEntity(
            id = 6L,
            nodeNum = 1001,
            timestampMs = (t0Sec + 25L) * 1000L,
            latitude = northCorner.first,
            longitude = northCorner.second,
            fixTimestampSec = t0Sec + 25L,
            receivedAtMs = (t0Sec + 25L) * 1000L,
            sourceType = BreadcrumbSource.PHONE_GPS.storageValue
        )

        // Second segment after > 300s gap AND 2.0 km away (bridge must NOT count in total distance!)
        val seg2Start = LiveTravelTracker.destinationPoint(northCorner.first, northCorner.second, 90.0, 2_000.0)
        val seg2End = LiveTravelTracker.destinationPoint(seg2Start.first, seg2Start.second, 90.0, 100.0)
        pts += GpsTrackPointEntity(
            id = 7L,
            nodeNum = 1001,
            timestampMs = (t0Sec + 450L) * 1000L,
            latitude = seg2Start.first,
            longitude = seg2Start.second,
            fixTimestampSec = t0Sec + 450L,
            receivedAtMs = (t0Sec + 450L) * 1000L,
            sourceType = BreadcrumbSource.PHONE_GPS.storageValue
        )
        pts += GpsTrackPointEntity(
            id = 8L,
            nodeNum = 1001,
            timestampMs = (t0Sec + 455L) * 1000L,
            latitude = seg2End.first,
            longitude = seg2End.second,
            fixTimestampSec = t0Sec + 455L,
            receivedAtMs = (t0Sec + 455L) * 1000L,
            sourceType = BreadcrumbSource.PHONE_GPS.storageValue
        )

        val prepared = TravelBreadcrumbTracker.prepareTrackSegments(
            points = pts.shuffled(), // input out-of-order to verify strict sorting!
            latSelector = { it.latitude },
            lonSelector = { it.longitude },
            fixTimestampSecSelector = { it.effectiveFixTimestampSec },
            receivedAtMsSelector = { it.effectiveReceivedAtMs },
            idSelector = { it.id },
            rdpEpsilonMeters = TravelBreadcrumbTracker.RDP_EPSILON_METERS
        )
        assertEquals(2, prepared.size)
        // First segment: collinear jittered middle points simplified down to start -> corner1 -> corner2 (3 points)
        assertEquals(3, prepared[0].size)
        assertEquals(1L, prepared[0].first().id)
        assertEquals(5L, prepared[0][1].id)
        assertEquals(6L, prepared[0].last().id)
        // Second segment preserved cleanly
        assertEquals(2, prepared[1].size)

        // Distance must reflect ~0.12 + 0.08 + 0.10 = ~0.30 km, NOT the 2.0 km tunnel jump!
        val distKm = computeTrackTotalDistanceKm(pts.shuffled())
        assertTrue("Expected ~0.30 km without 2 km bridge, got $distKm", distKm in 0.27..0.35)
    }

    @Test
    fun roomMigration12to13_backfillsFixTimestampAndSeparatesSources() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val dbName = "breadcrumb_migration_v12_v13_test.db"
        app.deleteDatabase(dbName)
        val dbFile = app.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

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
        // Insert out-of-order rows with earlier vs later timestampMs
        rawDb.execSQL(
            "INSERT INTO `gps_track_points` (nodeNum, timestampMs, latitude, longitude) VALUES (1001, 1750000020000, 42.1310, -80.0850)"
        )
        rawDb.execSQL(
            "INSERT INTO `gps_track_points` (nodeNum, timestampMs, latitude, longitude) VALUES (1001, 1750000010000, 42.1290, -80.0850)"
        )
        rawDb.version = 6
        rawDb.close()

        val db = Room.databaseBuilder(app, RfPlannerDatabase::class.java, dbName)
            .addMigrations(*RfPlannerDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = TelemetryHistoryRepository(db.telemetryHistoryDao())
            val migratedPoints = repo.getGpsTrackPointsBySourceOnce(
                nodeNum = 1001,
                sourceType = BreadcrumbSource.NODE_RF,
                timeframe = TelemetryTimeframe.ALL
            )
            assertEquals(2, migratedPoints.size)
            assertEquals(1_750_000_010L, migratedPoints[0].fixTimestampSec)
            assertEquals(1_750_000_020L, migratedPoints[1].fixTimestampSec)
            assertEquals(BreadcrumbSource.NODE_RF.storageValue, migratedPoints[0].sourceType)

            // Record a PHONE_GPS point into the same nodeNum and verify strict source separation
            val phoneOk = repo.recordDriveTestPoint(
                nodeNum = 1001,
                point = SurveyTrailPoint(
                    latitude = 42.1350,
                    longitude = -80.0800,
                    timestampMs = 1_750_000_030_000L,
                    nodeLabel = "MOB",
                    fixTimestampSec = 1_750_000_030L,
                    sourceType = BreadcrumbSource.PHONE_GPS,
                    accuracyMeters = 7.5f
                ),
                sourceType = BreadcrumbSource.PHONE_GPS,
                enforcePhoneAccuracy = true
            )
            assertTrue(phoneOk)
            // Missing accuracy when enforcePhoneAccuracy=true is rejected
            val phoneNoAcc = repo.recordDriveTestPoint(
                nodeNum = 1001,
                point = SurveyTrailPoint(
                    latitude = 42.1380,
                    longitude = -80.0800,
                    timestampMs = 1_750_000_040_000L,
                    nodeLabel = "MOB",
                    fixTimestampSec = 1_750_000_040L,
                    sourceType = BreadcrumbSource.PHONE_GPS,
                    accuracyMeters = null
                ),
                sourceType = BreadcrumbSource.PHONE_GPS,
                enforcePhoneAccuracy = true
            )
            assertFalse(phoneNoAcc)

            val phoneList = repo.getGpsTrackPointsBySourceOnce(1001, BreadcrumbSource.PHONE_GPS, TelemetryTimeframe.ALL)
            val rfList = repo.getGpsTrackPointsBySourceOnce(1001, BreadcrumbSource.NODE_RF, TelemetryTimeframe.ALL)
            assertEquals(1, phoneList.size)
            assertEquals(2, rfList.size)
        } finally {
            db.close()
            app.deleteDatabase(dbName)
        }
    }
}
