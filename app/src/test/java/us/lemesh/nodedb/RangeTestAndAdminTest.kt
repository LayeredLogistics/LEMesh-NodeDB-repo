package us.lemesh.nodedb

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import okio.ByteString.Companion.encodeUtf8
import okio.ByteString.Companion.toByteString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.meshtastic.proto.Config
import org.meshtastic.proto.Data
import org.meshtastic.proto.FromRadio
import org.meshtastic.proto.MeshPacket
import org.meshtastic.proto.PortNum
import org.meshtastic.proto.PowerMetrics
import org.meshtastic.proto.Telemetry
import org.meshtastic.proto.ToRadio
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config as RoboConfig
import us.lemesh.nodedb.data.BleConnectionStatus
import us.lemesh.nodedb.data.DecodedTraceroute
import us.lemesh.nodedb.data.GpsTrackPointEntity
import us.lemesh.nodedb.data.LoraBenchConfig
import us.lemesh.nodedb.data.LoraBenchEngine
import us.lemesh.nodedb.data.MeasuredOverAirLink
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.MeshtasticBleParser
import us.lemesh.nodedb.data.MeshtasticBleRepository
import us.lemesh.nodedb.data.MeshtasticChannelUrlCodec
import us.lemesh.nodedb.data.NeighborEdgeEntity
import us.lemesh.nodedb.data.NeighborLinkAsymmetry
import us.lemesh.nodedb.data.PowerMetricsSnapshot
import us.lemesh.nodedb.data.RadioChannelProfileItem
import us.lemesh.nodedb.data.RadioProfileEntity
import us.lemesh.nodedb.data.RangeTestAutoStopReason
import us.lemesh.nodedb.data.RangeTestConfig
import us.lemesh.nodedb.data.RangeTestSenderStats
import us.lemesh.nodedb.data.RangeTestState
import us.lemesh.nodedb.data.RfPlannerDatabase
import us.lemesh.nodedb.data.TelemetryPollType
import us.lemesh.nodedb.data.TelemetryPollUiState
import us.lemesh.nodedb.data.TracerouteHopLeg
import us.lemesh.nodedb.data.TraceroutePathFilter
import us.lemesh.nodedb.data.TracerouteRecordEntity
import us.lemesh.nodedb.ui.ActiveRangeTestBanner
import us.lemesh.nodedb.ui.ActiveTracerouteBanner
import us.lemesh.nodedb.ui.BridgeUiState
import us.lemesh.nodedb.ui.ConfirmRangeTestTxDialog
import us.lemesh.nodedb.ui.NodeDirectoryCard
import us.lemesh.nodedb.ui.NodeInspectorContent
import us.lemesh.nodedb.ui.TechLoraBenchSummaryCard
import us.lemesh.nodedb.ui.ViewshedUiState
import us.lemesh.nodedb.ui.theme.LEMeshTheme
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
@RoboConfig(sdk = [35])
class RangeTestAndAdminTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleNode(
        num: Long = 0x44444444L,
        id: String = "!44444444",
        longName: String = "Apex Ridge Relay",
        shortName: String = "APEX",
        isSelf: Boolean = false,
        powerMetrics: PowerMetricsSnapshot? = null
    ): MeshNode = MeshNode(
        id = id,
        num = num,
        longName = longName,
        shortName = shortName,
        hwModel = "RAK4631",
        role = "ROUTER",
        latitude = 42.1500,
        longitude = -80.0500,
        altitude = 320,
        hopsAway = if (isSelf) 0 else 1,
        viaMqtt = false,
        isFavorite = false,
        isSelf = isSelf,
        snr = 6.5,
        rssi = -84,
        lastHeard = 1_750_000_000L,
        deviceMetrics = null,
        environmentMetrics = null,
        powerMetrics = powerMetrics,
        rawJson = "{}"
    )

    @Test
    fun roomMigration8To9_createsNewTablesPreservesTracksAndEvaluatesNeighborAsymmetry(): Unit = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val dbName = "migration_v8_to_v9_test.db"
        app.deleteDatabase(dbName)
        val dbFile = app.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        // Construct authentic v8 SQLite schema (before v9 tables and gps_track_points.rangeTestPdrPct)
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
                isConfigLocked INTEGER NOT NULL,
                batteryChemistry TEXT NOT NULL DEFAULT 'LI_ION',
                batteryNominalVoltage REAL NOT NULL DEFAULT 3.7,
                batteryCapacityMah INTEGER NOT NULL DEFAULT 9600,
                avgCurrentDrawMa REAL NOT NULL DEFAULT 14.0,
                solarPanelWatts REAL NOT NULL DEFAULT 6.0,
                panelTiltDegrees INTEGER NOT NULL DEFAULT 60,
                chargeControllerType TEXT NOT NULL DEFAULT 'MPPT',
                controllerEfficiencyPct INTEGER NOT NULL DEFAULT 92,
                winterHeaterWatts REAL NOT NULL DEFAULT 0.0,
                heaterDutyCyclePct INTEGER NOT NULL DEFAULT 35,
                winterDeratingPct INTEGER NOT NULL DEFAULT 45,
                lastChUtilTimestampMs INTEGER NOT NULL DEFAULT 0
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
                rxSnr REAL,
                rxRssi INTEGER,
                fromNodeName TEXT,
                elapsedSinceLastPacketMs INTEGER
            )
            """.trimIndent()
        )
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS index_gps_track_points_nodeNum_timestampMs ON gps_track_points (nodeNum, timestampMs)")
        sqlite.execSQL(
            """
            CREATE TABLE IF NOT EXISTS mesh_messages (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                packetId INTEGER NOT NULL,
                conversationKey TEXT NOT NULL,
                channelIndex INTEGER NOT NULL,
                senderNodeNum INTEGER NOT NULL,
                recipientNodeNum INTEGER NOT NULL,
                isOutgoing INTEGER NOT NULL,
                body TEXT NOT NULL,
                timestampMs INTEGER NOT NULL,
                deliveryStatus TEXT NOT NULL,
                routingError TEXT,
                rxSnr REAL,
                rxRssi INTEGER,
                hopsUsed INTEGER,
                isRead INTEGER NOT NULL
            )
            """.trimIndent()
        )
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS index_mesh_messages_packetId ON mesh_messages (packetId)")
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS index_mesh_messages_conversationKey ON mesh_messages (conversationKey)")
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS index_mesh_messages_timestampMs ON mesh_messages (timestampMs)")
        sqlite.execSQL(
            "INSERT INTO gps_track_points (nodeNum, timestampMs, latitude, longitude, rxSnr) VALUES (101, 1750000000000, 42.12, -80.08, 4.5)"
        )
        sqlite.version = 8
        sqlite.close()

        val db = Room.databaseBuilder(app.applicationContext, RfPlannerDatabase::class.java, dbName)
            .addMigrations(
                RfPlannerDatabase.MIGRATION_8_9,
                RfPlannerDatabase.MIGRATION_9_10,
                RfPlannerDatabase.MIGRATION_10_11,
                RfPlannerDatabase.MIGRATION_11_12,
                RfPlannerDatabase.MIGRATION_12_13
            )
            .allowMainThreadQueries()
            .build()

        // Existing track point survives with nullable rangeTestPdrPct == null; new point persists PDR
        val trackDao = db.telemetryHistoryDao()
        trackDao.insertGpsTrackPoint(
            GpsTrackPointEntity(
                nodeNum = 101,
                timestampMs = 1_750_000_010_000L,
                latitude = 42.125,
                longitude = -80.085,
                rxSnr = 7.2f,
                rangeTestPdrPct = 75.0f
            )
        )
        val tracks = trackDao.getGpsTrackPointsOnce(101, 0L)
        assertEquals(2, tracks.size)
        assertNull(tracks.first { it.timestampMs == 1_750_000_000_000L }.rangeTestPdrPct)
        assertEquals(75.0f, tracks.first { it.timestampMs == 1_750_000_010_000L }.rangeTestPdrPct!!, 0.01f)

        // Neighbor edges + asymmetry evaluator (>10 dB or missing reverse)
        val neighborDao = db.neighborEdgeDao()
        neighborDao.upsertEdges(
            listOf(
                NeighborEdgeEntity(fromNodeNum = 10, toNodeNum = 20, snrDb = 8.0f, lastObservedMs = 1_750_000_000_000L),
                NeighborEdgeEntity(fromNodeNum = 20, toNodeNum = 10, snrDb = -4.5f, lastObservedMs = 1_750_000_000_000L),
                NeighborEdgeEntity(fromNodeNum = 10, toNodeNum = 30, snrDb = 5.0f, lastObservedMs = 1_750_000_000_000L)
            )
        )
        val evaluated = NeighborLinkAsymmetry.evaluate(neighborDao.getAllEdgesOnce())
        val asymEdge = evaluated.first { it.fromNodeNum == 10 && it.toNodeNum == 20 }
        assertFalse(asymEdge.isOneWay)
        assertTrue(asymEdge.isAsymmetric)
        assertEquals(12.5f, asymEdge.asymmetryDeltaDb!!, 0.01f)
        val oneWayEdge = evaluated.first { it.fromNodeNum == 10 && it.toNodeNum == 30 }
        assertTrue(oneWayEdge.isOneWay)
        assertTrue(oneWayEdge.isAsymmetric)

        // Traceroute records round-trip
        val traceDao = db.tracerouteRecordDao()
        val trace = DecodedTraceroute(
            packetId = 4455,
            timestampMs = 1_750_000_050_000L,
            requesterNodeNum = 10,
            responderNodeNum = 20,
            forwardHops = listOf(TracerouteHopLeg(10, 20, 6.5f, isReturnLeg = false, hopIndex = 0)),
            returnHops = listOf(TracerouteHopLeg(20, 10, -2.5f, isReturnLeg = true, hopIndex = 0)),
            hasReturnPath = true
        )
        traceDao.insertRecord(TracerouteRecordEntity.fromDecodedTraceroute(trace))
        val restoredTrace = traceDao.getRecentRecordsOnce(10).single().toDecodedTraceroute()!!
        assertEquals(4455, restoredTrace.packetId)
        assertEquals(6.5f, restoredTrace.forwardHops.single().snrDb!!, 0.01f)
        assertEquals(-2.5f, restoredTrace.returnHops.single().snrDb!!, 0.01f)

        // Radio profiles round-trip + delete
        val profileDao = db.radioProfileDao()
        val profileId = profileDao.insertProfile(
            RadioProfileEntity(
                name = "Summit Primary",
                createdAtMs = 1_750_000_060_000L,
                role = "ROUTER",
                modemPreset = "LongFast",
                hopLimit = 4,
                txPowerDbm = 30,
                region = "US"
            )
        )
        val loadedProfiles = profileDao.getAllProfilesOnce()
        assertEquals(1, loadedProfiles.size)
        assertEquals("Summit Primary", loadedProfiles.single().name)
        profileDao.deleteProfileById(profileId)
        assertTrue(profileDao.getAllProfilesOnce().isEmpty())

        db.close()
        app.deleteDatabase(dbName)
    }

    @Test
    fun channelUrlCodec_encodesDecodesCanonicalAndCustomSchemePlusQrBitmap() {
        val psk = Base64.getEncoder().encodeToString(ByteArray(16) { (it + 1).toByte() })
        val channels = listOf(
            RadioChannelProfileItem(index = 0, name = "HorizonOps", role = "PRIMARY", pskBase64 = psk, uplinkEnabled = true),
            RadioChannelProfileItem(index = 1, name = "admin", role = "SECONDARY", pskBase64 = psk)
        )
        val loraCfg = Config.LoRaConfig(
            use_preset = true,
            modem_preset = Config.LoRaConfig.ModemPreset.MEDIUM_FAST,
            region = Config.LoRaConfig.RegionCode.US,
            hop_limit = 4,
            tx_power = 30
        )

        val webUrl = MeshtasticChannelUrlCodec.encodeUrl(channels, loraCfg, useCustomScheme = false)
        assertTrue(webUrl.startsWith("https://meshtastic.org/e/#"))
        val customUrl = MeshtasticChannelUrlCodec.encodeUrl(channels, loraCfg, useCustomScheme = true)
        assertTrue(customUrl.startsWith("meshtastic://e/#"))

        val decodedCustom = MeshtasticChannelUrlCodec.decodeUrl(customUrl).getOrThrow()
        assertEquals(webUrl, decodedCustom.canonicalUrl)
        assertEquals(2, decodedCustom.channels.size)
        assertEquals("HorizonOps", decodedCustom.channels[0].name)
        assertTrue(decodedCustom.channels[0].uplinkEnabled)
        assertEquals("admin", decodedCustom.channels[1].name)
        assertEquals(Config.LoRaConfig.ModemPreset.MEDIUM_FAST, decodedCustom.loraConfig?.modem_preset)
        assertEquals(4, decodedCustom.loraConfig?.hop_limit)

        val qrBitmap = MeshtasticChannelUrlCodec.generateQrBitmap(webUrl, sizePx = 320)
        val decodedQrText = MeshtasticChannelUrlCodec.decodeQrBitmap(qrBitmap).getOrThrow()
        assertEquals(webUrl, decodedQrText)
    }

    @Test
    fun rangeTestConfigParserPdr_andPowerMetricsCh1ThroughCh3DecodeCleanly() {
        // RangeTestConfig enforces hopLimit <= 1 even if higher value passed
        val clamped = RangeTestConfig(intervalSec = 30, maxHopLimit = 7, packetCap = 50).normalized()
        assertEquals(1, clamped.maxHopLimit)

        val builtRange = MeshtasticBleParser.buildRangeTestPacket(sequenceNumber = 4, packetId = 9001, hopLimit = 5)
        val toRadio = ToRadio.ADAPTER.decode(builtRange).packet!!
        assertEquals(1, toRadio.hop_limit)
        assertEquals(PortNum.RANGE_TEST_APP, toRadio.decoded?.portnum)
        assertEquals("seq 4", toRadio.decoded?.payload?.utf8())

        // PDR calculation across missed sequence 3 (seq 1, 2, 4 -> 3/4 = 75%)
        var stats = RangeTestSenderStats(
            senderNodeNum = 0x44444444L,
            highestSeq = 0,
            receivedCount = 0,
            missedSeqs = emptyList(),
            lastSnrDb = null,
            lastRssiDbm = null,
            lastReceivedAtMs = 0L
        )
        stats = stats.recordSequence(1, rxSnr = 6.0f, rxRssi = -85, timestampMs = 1_000L)
        stats = stats.recordSequence(2, rxSnr = 5.5f, rxRssi = -86, timestampMs = 2_000L)
        stats = stats.recordSequence(4, rxSnr = 4.0f, rxRssi = -90, timestampMs = 4_000L)
        assertEquals(4, stats.highestSeq)
        assertEquals(3, stats.receivedCount)
        assertEquals(listOf(3), stats.missedSeqs)
        assertEquals(75.0f, stats.pdrPct, 0.01f)

        // PowerMetrics INA219 Ch1..Ch3 FromRadio parse
        val pmFrame = FromRadio.ADAPTER.encode(
            FromRadio(
                packet = MeshPacket(
                    id = 7100,
                    from = 0x44444444,
                    to = 0x11111111,
                    rx_snr = 7.5f,
                    rx_rssi = -82,
                    decoded = Data(
                        portnum = PortNum.TELEMETRY_APP,
                        payload = Telemetry.ADAPTER.encode(
                            Telemetry(
                                time = 1_750_000_100,
                                power_metrics = PowerMetrics(
                                    ch1_voltage = 12.64f,
                                    ch1_current = 415.0f,
                                    ch2_voltage = 5.08f,
                                    ch2_current = 190.0f,
                                    ch3_voltage = 3.31f,
                                    ch3_current = 60.0f
                                )
                            )
                        ).toByteString()
                    )
                )
            )
        )
        val parsed = MeshtasticBleParser.parseFromRadioWithDiagnostics(pmFrame, myNodeNum = 0x11111111L)
        val batch = parsed.event as us.lemesh.nodedb.data.ParsedFromRadioEvent.TelemetryBatchEvent
        val pm = batch.updates.single().powerMetrics
        assertNotNull(pm)
        assertEquals(12.64f, pm!!.ch1Voltage!!, 0.01f)
        assertEquals(415.0f, pm.ch1CurrentMa!!, 0.1f)
        assertEquals(5.08f, pm.ch2Voltage!!, 0.01f)
        assertEquals(3.31f, pm.ch3Voltage!!, 0.01f)
    }

    @Test
    fun rangeTestSafetyInterlocks_requireConfirmAndAutoStopOnCapDisconnectAndStationary(): Unit = runBlocking {
        var virtualClock = 1_000_000L
        val sentPayloads = mutableListOf<ByteArray>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val repo = MeshtasticBleRepository(scope = scope).apply {
                clockMs = { virtualClock }
                delayProvider = { ms ->
                    virtualClock += ms
                    delay(1L)
                }
            }
            repo.setConnectionStatusForTest(BleConnectionStatus.CONNECTED, myNodeNum = 0x11111111L)
            repo.testToRadioSender = { bytes ->
                sentPayloads += bytes
                true
            }

            // 1. Must reject unconfirmed start
            assertFalse(repo.startRangeTest(RangeTestConfig(intervalSec = 10, maxHopLimit = 1, packetCap = 3), confirmed = false))
            assertFalse(repo.rangeTestState.value.isActive)
            assertTrue(sentPayloads.isEmpty())

            // 2. Confirmed start transmits 3 packets with hop_limit <= 1 and auto-stops at cap
            assertTrue(repo.startRangeTest(RangeTestConfig(intervalSec = 10, maxHopLimit = 4, packetCap = 3), confirmed = true))
            val capDeadline = System.currentTimeMillis() + 3_000L
            while (repo.rangeTestState.value.isActive && System.currentTimeMillis() < capDeadline) {
                delay(10L)
            }
            assertFalse(repo.rangeTestState.value.isActive)
            assertEquals(3, repo.rangeTestState.value.sentCount)
            assertEquals(RangeTestAutoStopReason.PACKET_CAP_REACHED, repo.rangeTestState.value.lastStopReason)
            assertEquals(3, sentPayloads.size)
            sentPayloads.forEach { raw ->
                val pkt = ToRadio.ADAPTER.decode(raw).packet!!
                assertTrue(pkt.hop_limit <= 1)
            }

            // 3. Feeds RANGE_TEST_APP RX seq 1, 2, 4 -> 75% overall PDR
            listOf(1, 2, 4).forEach { seq ->
                val rxFrame = FromRadio.ADAPTER.encode(
                    FromRadio(
                        packet = MeshPacket(
                            id = 900 + seq,
                            from = 0x44444444,
                            to = 0x11111111,
                            rx_snr = 5.0f,
                            rx_rssi = -88,
                            decoded = Data(
                                portnum = PortNum.RANGE_TEST_APP,
                                payload = "seq $seq".encodeUtf8()
                            )
                        )
                    )
                )
                repo.processIncomingFromRadioBytesForTest(rxFrame, nowMs = virtualClock + seq * 1000L)
            }
            assertEquals(75.0f, repo.rangeTestState.value.overallPdrPct!!, 0.01f)

            // 4. Auto-stops on stationary < 15m for >= 3 minutes (180,000 ms)
            val stationaryRepo = MeshtasticBleRepository(scope = scope).apply {
                clockMs = { virtualClock }
                delayProvider = { delay(5_000L) }
            }
            stationaryRepo.setConnectionStatusForTest(BleConnectionStatus.CONNECTED, myNodeNum = 0x11111111L)
            stationaryRepo.testToRadioSender = { true }
            assertTrue(stationaryRepo.startRangeTest(RangeTestConfig(intervalSec = 60, maxHopLimit = 1, packetCap = 50), confirmed = true))
            delay(20L)
            stationaryRepo.recordRangeTestMovementFix(42.1292, -80.0851, nowMs = virtualClock)
            assertTrue(stationaryRepo.rangeTestState.value.isActive)
            // Move only ~1m after 3 minutes -> triggers STATIONARY_TIMEOUT
            stationaryRepo.recordRangeTestMovementFix(
                42.129205,
                -80.085105,
                nowMs = virtualClock + RangeTestState.STATIONARY_TIMEOUT_MS
            )
            assertFalse(stationaryRepo.rangeTestState.value.isActive)
            assertEquals(RangeTestAutoStopReason.STATIONARY_TIMEOUT, stationaryRepo.rangeTestState.value.lastStopReason)

            // 5. Auto-stops on BLE disconnect
            val disconnectRepo = MeshtasticBleRepository(scope = scope).apply {
                clockMs = { virtualClock }
                delayProvider = { delay(25L) }
            }
            disconnectRepo.setConnectionStatusForTest(BleConnectionStatus.CONNECTED, myNodeNum = 0x11111111L)
            assertTrue(disconnectRepo.startRangeTest(RangeTestConfig(intervalSec = 10, maxHopLimit = 0, packetCap = 50), confirmed = true))
            delay(10L)
            disconnectRepo.setConnectionStatusForTest(BleConnectionStatus.OFFLINE)
            val discDeadline = System.currentTimeMillis() + 3_000L
            while (disconnectRepo.rangeTestState.value.isActive && System.currentTimeMillis() < discDeadline) {
                delay(15L)
            }
            assertFalse(disconnectRepo.rangeTestState.value.isActive)
            assertEquals(RangeTestAutoStopReason.BLE_DISCONNECTED, disconnectRepo.rangeTestState.value.lastStopReason)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun confirmRangeTestDialog_andActiveRangeTestBanner_uiFlowsWork() {
        var startedConfig: RangeTestConfig? = null
        var stopped = false

        var showActiveBanner by mutableStateOf(false)
        composeRule.setContent {
            LEMeshTheme {
                if (!showActiveBanner) {
                    ConfirmRangeTestTxDialog(
                        isBleConnected = true,
                        onConfirmStart = { startedConfig = it },
                        onDismiss = {}
                    )
                } else {
                    ActiveRangeTestBanner(
                        state = RangeTestState(
                            isActive = true,
                            config = startedConfig!!,
                            sentCount = 7
                        ),
                        onStop = { stopped = true }
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_range_test_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("range_test_hop_0").performScrollTo().performClick()
        composeRule.onNodeWithTag("range_test_interval_15s").performScrollTo().performClick()
        composeRule.onNodeWithTag("range_test_cap_25").performScrollTo().performClick()
        composeRule.onNodeWithTag("range_test_confirm_start_button").assertIsEnabled().performClick()
        composeRule.waitForIdle()

        assertNotNull(startedConfig)
        assertEquals(0, startedConfig!!.maxHopLimit)
        assertEquals(15, startedConfig!!.intervalSec)
        assertEquals(25, startedConfig!!.packetCap)

        showActiveBanner = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("active_range_test_banner").assertIsDisplayed()
        composeRule.onNodeWithText("RANGE TX #7/25 (15s) • [STOP]", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("range_test_stop_button").performClick()
        assertTrue(stopped)
    }

    @Test
    fun directoryCardOverflow_andInspectorActiveProbesPlusIna219_andRfBenchCompareBannerWork() {
        val selfNode = sampleNode(num = 0x11111111L, id = "!11111111", longName = "Self Base", shortName = "SELF", isSelf = true)
        val targetNode = sampleNode(
            powerMetrics = PowerMetricsSnapshot(
                ch1Voltage = 12.60f,
                ch1CurrentMa = 420.0f,
                ch2Voltage = 5.04f,
                ch2CurrentMa = 185.0f
            )
        )

        var stage by mutableIntStateOf(1)
        var traced = false
        var polled: TelemetryPollType? = null
        var adminOpened = false
        var pollPending by mutableStateOf(false)
        var inspTraced = false
        var inspAdmin = false
        var compared = false
        val trace = DecodedTraceroute(
            packetId = 900,
            timestampMs = 1_750_000_000_000L,
            requesterNodeNum = 0x11111111,
            responderNodeNum = 0x44444444,
            forwardHops = listOf(TracerouteHopLeg(0x11111111, 0x44444444, 6.5f, false, 0)),
            returnHops = emptyList(),
            hasReturnPath = false
        )
        var measuredLink by mutableStateOf<MeasuredOverAirLink?>(
            MeasuredOverAirLink(
                fromLabel = "SELF",
                toLabel = "APEX",
                distanceKm = 4.8,
                observedSnrDb = 6.5,
                frequencyMhz = 906.875,
                hopCount = 1
            )
        )
        val benchCfg = LoraBenchConfig(distanceKm = 4.8f)

        composeRule.setContent {
            LEMeshTheme {
                when (stage) {
                    1 -> NodeDirectoryCard(
                        node = targetNode,
                        effectiveLastHeardMs = 1_750_000_000_000L,
                        referenceOrigin = null,
                        onToggleFavorite = { _, _ -> },
                        onMapClick = {},
                        onSetTxClick = {},
                        onSetRxClick = {},
                        onLockedActionTap = {},
                        onDmClick = {},
                        onStatsClick = {},
                        nowMsOverride = 1_750_000_060_000L,
                        onTracerouteClick = { traced = true },
                        onPollTelemetryClick = { _, type -> polled = type },
                        onRemoteAdminClick = { adminOpened = true }
                    )
                    2 -> Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        NodeInspectorContent(
                            node = targetNode,
                            selfNode = selfNode,
                            isBleConnected = true,
                            onSendTraceroute = { inspTraced = true },
                            telemetryPollState = TelemetryPollUiState(
                                isPending = pollPending,
                                targetNodeNum = targetNode.num,
                                pollType = TelemetryPollType.POWER
                            ),
                            onPollTelemetryNow = { _, _ -> pollPending = true },
                            onOpenRemoteAdmin = { inspAdmin = true }
                        )
                    }
                    3 -> ActiveTracerouteBanner(
                        traceroute = trace,
                        recentTraceroutes = listOf(trace),
                        allNodes = listOf(selfNode, targetNode),
                        selfNode = selfNode,
                        missingGpsRelayIds = emptyList(),
                        pathFilter = TraceroutePathFilter.BOTH,
                        onSelectPathFilter = {},
                        onSelectTraceroute = {},
                        onClear = {},
                        onCompareInRfBench = { compared = true }
                    )
                    else -> TechLoraBenchSummaryCard(
                        config = benchCfg,
                        result = LoraBenchEngine.evaluate(benchCfg),
                        viewshedState = ViewshedUiState(),
                        bridgeState = BridgeUiState(),
                        onConfigChange = {},
                        onShowMessage = {},
                        measuredOverAirLink = measuredLink,
                        onClearMeasuredOverAirLink = { measuredLink = null }
                    )
                }
            }
        }

        // 1. NodeDirectoryCard keeps exact 5-button footer and opens ⋮ probe menu
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("directory_card_map_!44444444").assertIsDisplayed()
        composeRule.onNodeWithTag("directory_card_set_tx_!44444444").assertIsDisplayed()
        composeRule.onNodeWithTag("directory_card_set_rx_!44444444").assertIsDisplayed()
        composeRule.onNodeWithTag("directory_card_dm_!44444444").assertIsDisplayed()
        composeRule.onNodeWithTag("directory_card_stats_!44444444").assertIsDisplayed()

        composeRule.onNodeWithTag("directory_card_more_!44444444").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Traceroute").assertIsDisplayed().performClick()
        assertTrue(traced)

        composeRule.onNodeWithTag("directory_card_more_!44444444").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Poll Telemetry Now").performClick()
        assertEquals(TelemetryPollType.DEVICE, polled)

        composeRule.onNodeWithTag("directory_card_more_!44444444").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Remote Admin").performClick()
        assertTrue(adminOpened)

        // 2. NodeInspectorContent renders inline card probes + pending badge + INA219 rails on Tab 0, Admin on Tab 2
        stage = 2
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inspector_send_traceroute_button").performScrollTo().performClick()
        assertTrue(inspTraced)
        composeRule.onNodeWithTag("inspector_refresh_device_telemetry_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inspector_poll_pending_badge").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("INA219 Power Rails").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("12.60V / 420mA").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("inspector_tab_2").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inspector_remote_admin_button").performScrollTo().performClick()
        assertTrue(inspAdmin)

        // 3. ActiveTracerouteBanner "Compare in RF Bench" -> TechLoraBenchSummaryCard "Measured Over-the-Air Link"
        stage = 3
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("traceroute_compare_rf_bench").assertIsDisplayed().performClick()
        assertTrue(compared)

        stage = 4
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tech_lora_measured_link_banner").assertIsDisplayed()
        composeRule.onNodeWithText("Measured Over-the-Air Link").assertIsDisplayed()
        composeRule.onNodeWithTag("tech_lora_clear_measured_link_button").performClick()
        composeRule.waitForIdle()
        assertNull(measuredLink)
    }
}
