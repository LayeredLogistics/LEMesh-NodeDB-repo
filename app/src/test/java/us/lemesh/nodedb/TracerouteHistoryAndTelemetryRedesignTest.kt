package us.lemesh.nodedb

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import us.lemesh.nodedb.data.BleConnectionStatus
import us.lemesh.nodedb.data.BleSyncUiState
import us.lemesh.nodedb.data.DecodedTraceroute
import us.lemesh.nodedb.data.DeviceMetrics
import us.lemesh.nodedb.data.EnvironmentMetrics
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.RfPlannerDatabase
import us.lemesh.nodedb.data.TelemetryHistoryRepository
import us.lemesh.nodedb.data.TelemetrySampleEntity
import us.lemesh.nodedb.data.TelemetryTimeframe
import us.lemesh.nodedb.data.TracerouteHopLeg
import us.lemesh.nodedb.data.TraceroutePathFilter
import us.lemesh.nodedb.data.TracerouteRecordEntity
import us.lemesh.nodedb.ui.ActiveTracerouteBanner
import us.lemesh.nodedb.ui.BridgeUiState
import us.lemesh.nodedb.ui.LidarStreetUiState
import us.lemesh.nodedb.ui.NodeDirectoryCard
import us.lemesh.nodedb.ui.NodeInspectorContent
import us.lemesh.nodedb.ui.NodeMapUiState
import us.lemesh.nodedb.ui.NodeMapViewModel
import us.lemesh.nodedb.ui.NodeTelemetryStatsScreen
import us.lemesh.nodedb.ui.TRACEROUTE_COLOR_GOOD
import us.lemesh.nodedb.ui.TRACEROUTE_COLOR_MARGINAL
import us.lemesh.nodedb.ui.TRACEROUTE_COLOR_WEAK
import us.lemesh.nodedb.ui.TelemetryNodeOption
import us.lemesh.nodedb.ui.TracerouteHistorySheetContent
import us.lemesh.nodedb.ui.ViewshedUiState
import us.lemesh.nodedb.ui.WorkspaceTopFloatingOverlay
import us.lemesh.nodedb.ui.colorForTracerouteSnr
import us.lemesh.nodedb.ui.resolveTracerouteGeometry
import us.lemesh.nodedb.ui.state.WorkspaceMode
import us.lemesh.nodedb.ui.theme.HorizonTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TracerouteHistoryAndTelemetryRedesignTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun roomMigration9To10_preservesLegacyRowsAndPersistsCompleteAndTimedOutTraceroutes() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val dbName = "traceroute_migration_9_10_${System.nanoTime()}.db"
        app.deleteDatabase(dbName)

        // Create minimal v9 schema for traceroute_records and insert 1 legacy row
        val config = SupportSQLiteOpenHelper.Configuration.builder(app)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(9) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS traceroute_records (
                            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            packetId INTEGER NOT NULL,
                            timestampMs INTEGER NOT NULL,
                            requesterNodeNum INTEGER NOT NULL,
                            responderNodeNum INTEGER NOT NULL,
                            hasReturnPath INTEGER NOT NULL,
                            hopsJson TEXT NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_traceroute_records_timestampMs ON traceroute_records (timestampMs)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_traceroute_records_responderNodeNum ON traceroute_records (responderNodeNum)")
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS radio_profiles (
                            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            name TEXT NOT NULL,
                            createdAtMs INTEGER NOT NULL,
                            firmwareVersion TEXT,
                            hwModel TEXT,
                            role TEXT,
                            modemPreset TEXT,
                            hopLimit INTEGER,
                            txPowerDbm INTEGER,
                            region TEXT,
                            telemetryDeviceIntervalSec INTEGER,
                            telemetryEnvIntervalSec INTEGER,
                            channelsJson TEXT NOT NULL DEFAULT '[]',
                            configBlobBase64 TEXT NOT NULL DEFAULT '',
                            moduleConfigBlobBase64 TEXT NOT NULL DEFAULT '',
                            meshtasticUrl TEXT NOT NULL DEFAULT ''
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_radio_profiles_createdAtMs ON radio_profiles (createdAtMs)")
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS neighbor_edges (
                            fromNodeNum INTEGER NOT NULL,
                            toNodeNum INTEGER NOT NULL,
                            snrDb REAL NOT NULL,
                            lastObservedMs INTEGER NOT NULL,
                            PRIMARY KEY(fromNodeNum, toNodeNum)
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_neighbor_edges_fromNodeNum ON neighbor_edges (fromNodeNum)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_neighbor_edges_toNodeNum ON neighbor_edges (toNodeNum)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_neighbor_edges_lastObservedMs ON neighbor_edges (lastObservedMs)")
                    db.execSQL(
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
                            isFavorite INTEGER NOT NULL DEFAULT 0,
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
                            isConfigLocked INTEGER NOT NULL DEFAULT 0,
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
                    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_planned_nodes_nodeNum ON planned_nodes (nodeNum)")
                    db.execSQL(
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
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_telemetry_samples_nodeNum_timestampMs ON telemetry_samples (nodeNum, timestampMs)")
                    db.execSQL(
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
                            elapsedSinceLastPacketMs INTEGER,
                            rangeTestPdrPct REAL
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_gps_track_points_nodeNum_timestampMs ON gps_track_points (nodeNum, timestampMs)")
                    db.execSQL(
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
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_mesh_messages_packetId ON mesh_messages (packetId)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_mesh_messages_conversationKey ON mesh_messages (conversationKey)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_mesh_messages_timestampMs ON mesh_messages (timestampMs)")
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()
        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        helper.writableDatabase.apply {
            execSQL(
                """
                INSERT INTO traceroute_records (packetId, timestampMs, requesterNodeNum, responderNodeNum, hasReturnPath, hopsJson)
                VALUES (1001, 1750000000000, 101, 202, 0, '{"forward":[],"return":[]}')
                """.trimIndent()
            )
            close()
        }
        helper.close()

        val db = Room.databaseBuilder(app, RfPlannerDatabase::class.java, dbName)
            .addMigrations(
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
            val dao = db.tracerouteRecordDao()
            val afterMigration = dao.observeRecentRecords(limit = 50).first()
            assertEquals(1, afterMigration.size)
            assertEquals(1001, afterMigration.first().packetId)
            assertTrue(afterMigration.first().isComplete)

            val completeTrace = DecodedTraceroute(
                packetId = 2002,
                timestampMs = 1_750_000_050_000L,
                requesterNodeNum = 101,
                responderNodeNum = 303,
                forwardHops = listOf(
                    TracerouteHopLeg(101, 202, 6.5f, isReturnLeg = false, hopIndex = 0),
                    TracerouteHopLeg(202, 303, -2.5f, isReturnLeg = false, hopIndex = 1)
                ),
                returnHops = listOf(
                    TracerouteHopLeg(303, 101, 4.0f, isReturnLeg = true, hopIndex = 0)
                ),
                hasReturnPath = true,
                roundTripMs = 1_850L,
                isComplete = true
            )
            val completeId = dao.insertRecord(
                TracerouteRecordEntity.fromDecodedTraceroute(
                    trace = completeTrace,
                    targetNodeName = "Summit Repeater",
                    targetShortName = "SUMM"
                )
            )
            val timedOutId = dao.insertRecord(
                TracerouteRecordEntity.fromTimedOutTraceroute(
                    requesterNodeNum = 101,
                    targetNodeNum = 404,
                    targetNodeName = "West Ridge",
                    targetShortName = "WRDG",
                    timestampMs = 1_750_000_090_000L,
                    roundTripMs = 30_000L
                )
            )

            val allRows = dao.observeRecentRecords(limit = 50).first()
            assertEquals(3, allRows.size)
            // Ordered newest-first
            assertEquals(timedOutId, allRows[0].id)
            assertFalse(allRows[0].isComplete)
            assertEquals(30_000L, allRows[0].roundTripMs)
            assertEquals(completeId, allRows[1].id)
            assertTrue(allRows[1].isComplete)
            assertEquals(1_850L, allRows[1].roundTripMs)
            assertNotNull(allRows[1].toDecodedTraceroute())
            assertEquals(2, allRows[1].toDecodedTraceroute()!!.forwardHops.size)

            dao.deleteRecordById(timedOutId)
            assertEquals(2, dao.observeRecentRecords(limit = 50).first().size)

            dao.deleteAllRecords()
            assertEquals(0, dao.observeRecentRecords(limit = 50).first().size)
        } finally {
            db.close()
            app.deleteDatabase(dbName)
        }
    }

    @Test
    @Config(qualifiers = "w412dp-h1000dp")
    fun tracerouteCooldown_enforces30SecondsAndDisablesInspectorDirectoryAndBanner() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = NodeMapViewModel(app).apply {
            tracerouteCooldownTickMs = 35L
        }
        assertEquals(0, viewModel.tracerouteCooldownRemainingSec.value)
        viewModel.sendTraceroute(0x22222222)
        assertEquals(30, viewModel.tracerouteCooldownRemainingSec.value)

        // Wait a few ticks and verify duplicate call during cooldown does NOT reset back to 30
        val mainLooper = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
        repeat(8) {
            mainLooper.idleFor(40L, java.util.concurrent.TimeUnit.MILLISECONDS)
        }
        val midValue = viewModel.tracerouteCooldownRemainingSec.value
        assertTrue("Expected cooldown to tick down, got $midValue", midValue in 1..28)
        viewModel.sendTraceroute(0x33333333)
        assertTrue(viewModel.tracerouteCooldownRemainingSec.value <= midValue)

        // Wait until cooldown hits 0
        repeat(40) {
            if (viewModel.tracerouteCooldownRemainingSec.value <= 0) return@repeat
            mainLooper.idleFor(40L, java.util.concurrent.TimeUnit.MILLISECONDS)
        }
        assertEquals(0, viewModel.tracerouteCooldownRemainingSec.value)

        // Verify UI lockouts in NodeInspectorContent, ActiveTracerouteBanner, and NodeDirectoryCard
        val targetNode = MeshNode(
            num = 0x22222222L,
            id = "!22222222",
            longName = "Harbor Relay",
            shortName = "HARB",
            hwModel = "TBEAM",
            role = "ROUTER",
            latitude = 42.14,
            longitude = -80.10,
            altitude = 210,
            hopsAway = 1,
            viaMqtt = false,
            isFavorite = false,
            isSelf = false,
            snr = 5.5,
            rssi = -85,
            lastHeard = 1_750_000_000L,
            deviceMetrics = DeviceMetrics(82, 4.05, 5.0, 1.0, 1200L),
            environmentMetrics = null,
            rawJson = "{}"
        )
        val trace = DecodedTraceroute(
            packetId = 77,
            timestampMs = 1_750_000_000_000L,
            requesterNodeNum = 0x11111111,
            responderNodeNum = 0x22222222,
            forwardHops = listOf(TracerouteHopLeg(0x11111111, 0x22222222, 5.5f, isReturnLeg = false, hopIndex = 0)),
            returnHops = emptyList(),
            hasReturnPath = false
        )
        var historyClicked = 0
        var clearClicked = 0

        composeRule.setContent {
            HorizonTheme {
                Box(modifier = Modifier.size(width = 411.dp, height = 1000.dp)) {
                    androidx.compose.foundation.layout.Column(
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    ) {
                        ActiveTracerouteBanner(
                            traceroute = trace,
                            recentTraceroutes = listOf(trace),
                            allNodes = listOf(targetNode),
                            pathFilter = TraceroutePathFilter.BOTH,
                            tracerouteCooldownSec = 19,
                            tracerouteHistoryCount = 4,
                            onSelectPathFilter = {},
                            onSelectTraceroute = {},
                            onOpenTracerouteHistory = { historyClicked++ },
                            onClear = { clearClicked++ }
                        )
                        NodeInspectorContent(
                            node = targetNode,
                            selfNode = null,
                            onAssignViewshedTx = {},
                            onAssignViewshedRx = {},
                            onAssignBridgeTx = {},
                            onAssignBridgeRx = {},
                            isBleConnected = true,
                            onSendTraceroute = {},
                            tracerouteCooldownSec = 24,
                            tracerouteHistoryCount = 4,
                            onOpenTracerouteHistory = { historyClicked++ }
                        )
                        NodeDirectoryCard(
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
                            onTracerouteClick = {},
                            tracerouteCooldownSec = 12
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("banner_traceroute_cooldown_pill").assertIsDisplayed()
        composeRule.onNodeWithText("Trace (19s)").assertIsDisplayed()
        composeRule.onNodeWithTag("banner_traceroute_history_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("banner_clear_trace_pill").assertIsDisplayed().performClick()
        assertEquals(1, historyClicked)
        assertEquals(1, clearClicked)

        composeRule.onNodeWithTag("inspector_send_traceroute_button").assertIsNotEnabled()
        composeRule.onNodeWithText("Trace (24s)").assertIsDisplayed()
        composeRule.onNodeWithTag("inspector_tab_2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inspector_traceroute_history_button").performClick()
        assertEquals(2, historyClicked)

        composeRule.onNodeWithTag("node_directory_card_${targetNode.stableKey}").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("directory_card_more_${targetNode.stableKey}").assertDoesNotExist()
    }

    @Test
    fun tracerouteHistorySheet_displaysCompleteAndTimedOutRecordsAndTriggersActions() {
        val completeTrace = DecodedTraceroute(
            packetId = 901,
            timestampMs = 1_750_000_000_000L,
            requesterNodeNum = 101,
            responderNodeNum = 303,
            forwardHops = listOf(
                TracerouteHopLeg(101, 202, 7.5f, isReturnLeg = false, hopIndex = 0),
                TracerouteHopLeg(202, 303, -3.0f, isReturnLeg = false, hopIndex = 1)
            ),
            returnHops = listOf(
                TracerouteHopLeg(303, 101, 4.5f, isReturnLeg = true, hopIndex = 0)
            ),
            hasReturnPath = true,
            roundTripMs = 1_900L,
            isComplete = true
        )
        val recordComplete = TracerouteRecordEntity.fromDecodedTraceroute(
            trace = completeTrace,
            targetNodeName = "Erie Lighthouse",
            targetShortName = "ERIE"
        ).copy(id = 11L)
        val recordTimedOut = TracerouteRecordEntity.fromTimedOutTraceroute(
            requesterNodeNum = 101,
            targetNodeNum = 404,
            targetNodeName = "Outer Shoal",
            targetShortName = "SHOL",
            timestampMs = 1_750_000_060_000L,
            roundTripMs = 30_000L
        ).copy(id = 22L)

        var shownRecordId: Long? = null
        var deletedRecordId: Long? = null
        var clearAllCalls = 0

        composeRule.setContent {
            HorizonTheme {
                Box(modifier = Modifier.size(width = 411.dp, height = 840.dp)) {
                    TracerouteHistorySheetContent(
                        records = listOf(recordTimedOut, recordComplete),
                        allNodes = emptyList(),
                        selfNode = null,
                        onShowOnMap = { shownRecordId = it.id },
                        onDeleteRecord = { deletedRecordId = it },
                        onClearAll = { clearAllCalls++ },
                        onDismiss = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("traceroute_history_row_11").assertIsDisplayed()
        composeRule.onNodeWithTag("traceroute_history_row_22").assertIsDisplayed()
        composeRule.onNodeWithText("COMPLETE").assertIsDisplayed()
        composeRule.onNodeWithText("TIMED OUT").assertIsDisplayed()
        composeRule.onNodeWithText("• 1.9s RTT").assertIsDisplayed()
        composeRule.onNodeWithText("• 30.0s RTT").assertIsDisplayed()

        composeRule.onNodeWithTag("traceroute_history_show_on_map_11").performScrollTo().assertIsEnabled().performClick()
        assertEquals(11L, shownRecordId)
        composeRule.onNodeWithTag("traceroute_history_show_on_map_22").assertIsNotEnabled()

        composeRule.onNodeWithTag("traceroute_history_delete_22").performClick()
        assertEquals(22L, deletedRecordId)

        composeRule.onNodeWithTag("traceroute_history_clear_all").performClick()
        assertEquals(1, clearAllCalls)
    }

    @Test
    fun tracerouteOverlayGeometry_generatesOrderedStopBadgesAndDynamicSnrColors() {
        val nodes = listOf(
            MeshNode(101L, "!00000065", "Base Station", "BASE", "RAK4631", "ROUTER", 42.10, -80.10, 200, 0, false, false, true, 8.0, -75, 0L, null, null, "{}"),
            MeshNode(202L, "!000000ca", "Relay One", "REL1", "TBEAM", "ROUTER", 42.12, -80.08, 220, 1, false, false, false, 6.0, -80, 0L, null, null, "{}"),
            MeshNode(303L, "!0000012f", "Relay Two", "REL2", "TBEAM", "ROUTER", 42.14, -80.06, 230, 2, false, false, false, -3.0, -98, 0L, null, null, "{}"),
            MeshNode(404L, "!00000194", "Destination", "DEST", "HELTEC", "CLIENT", 42.16, -80.04, 240, 3, false, false, false, -11.0, -112, 0L, null, null, "{}")
        )
        val trace = DecodedTraceroute(
            packetId = 314,
            timestampMs = 1_750_000_000_000L,
            requesterNodeNum = 101,
            responderNodeNum = 404,
            forwardHops = listOf(
                TracerouteHopLeg(101, 202, 6.5f, isReturnLeg = false, hopIndex = 0),
                TracerouteHopLeg(202, 303, -3.0f, isReturnLeg = false, hopIndex = 1),
                TracerouteHopLeg(303, 404, -11.0f, isReturnLeg = false, hopIndex = 2)
            ),
            returnHops = listOf(
                TracerouteHopLeg(404, 101, 4.0f, isReturnLeg = true, hopIndex = 0)
            ),
            hasReturnPath = true
        )

        val geometry = resolveTracerouteGeometry(
            traceroute = trace,
            allNodes = nodes,
            selfNode = nodes.first()
        )

        assertEquals(3, geometry.forwardSegments.size)
        assertEquals(1, geometry.returnSegments.size)
        assertEquals(4, geometry.stopBadges.size)
        assertEquals(
            listOf(
                "1 • BASE Base Station 00000065",
                "2 • REL1 Relay One 000000ca",
                "3 • REL2 Relay Two 0000012f",
                "4 • DEST Destination 00000194"
            ),
            geometry.stopBadges.map { "${it.stopNumber} • ${it.callsign}" }
        )
        assertEquals(TRACEROUTE_COLOR_GOOD, colorForTracerouteSnr(geometry.forwardSegments[0].snrDb))
        assertEquals(TRACEROUTE_COLOR_MARGINAL, colorForTracerouteSnr(geometry.forwardSegments[1].snrDb))
        assertEquals(TRACEROUTE_COLOR_WEAK, colorForTracerouteSnr(geometry.forwardSegments[2].snrDb))
        assertEquals(TRACEROUTE_COLOR_GOOD, colorForTracerouteSnr(geometry.returnSegments[0].snrDb))
    }

    @Test
    fun telemetryTab_hidesTopCommsPill_hidesEmptyMetricGroups_andOpensRawRecordsSheet() {
        val now = 1_750_000_000_000L
        val node = MeshNode(
            num = 101L,
            id = "!00000065",
            longName = "Solar Weather Base",
            shortName = "SLWX",
            hwModel = "RAK4631",
            role = "SENSOR",
            latitude = 42.12,
            longitude = -80.08,
            altitude = 195,
            hopsAway = 0,
            viaMqtt = false,
            isFavorite = true,
            isSelf = false,
            snr = null,
            rssi = null,
            lastHeard = (now - 180_000L) / 1000L,
            deviceMetrics = DeviceMetrics(
                batteryLevel = 88,
                voltage = 4.12,
                channelUtilization = null,
                airUtilTx = null,
                uptimeSeconds = null
            ),
            environmentMetrics = EnvironmentMetrics(
                temperature = 20.0,
                relativeHumidity = 55.0,
                barometricPressure = null
            ),
            rawJson = "{}"
        )
        val sample1 = TelemetrySampleEntity(
            id = 1L,
            nodeNum = 101,
            timestampMs = now - 600_000L,
            batteryLevel = 86,
            voltage = 4.10f,
            temperatureCelsius = 19.0f,
            relativeHumidity = 52.0f
        )
        val sample2 = TelemetrySampleEntity(
            id = 2L,
            nodeNum = 101,
            timestampMs = now - 180_000L,
            batteryLevel = 88,
            voltage = 4.12f,
            temperatureCelsius = 20.0f,
            relativeHumidity = 55.0f
        )
        val samples = listOf(sample1, sample2)
        val resolvedUiState = TelemetryHistoryRepository.resolveNodeTelemetryUiState(
            nodeNum = 101,
            timeframe = TelemetryTimeframe.D7,
            activeMeshNode = node,
            latestAllTimeSample = sample2,
            samples = samples,
            aggregateStats = null
        )

        var activeMode = androidx.compose.runtime.mutableStateOf(WorkspaceMode.TELEMETRY)
        composeRule.setContent {
            HorizonTheme {
                Box(modifier = Modifier.size(width = 411.dp, height = 960.dp)) {
                    androidx.compose.foundation.layout.Column {
                        WorkspaceTopFloatingOverlay(
                            activeMode = activeMode.value,
                            meshState = NodeMapUiState(allNodes = listOf(node), totalCount = 1),
                            viewshedState = ViewshedUiState(),
                            bridgeState = BridgeUiState(),
                            lidarState = LidarStreetUiState(),
                            activeFilterCount = 0,
                            layersBadgeCount = 0,
                            hasFilteredSubset = false,
                            selectedBridgeObstruction = null,
                            activeBridgeCandidateRank = null,
                            onSearchQueryChange = {},
                            onOpenFilters = {},
                            onOpenLayers = {},
                            onLoadJsonClick = {},
                            onToggleAddNodeMode = {},
                            onResetAllFilters = {},
                            onCancelAggregateCompute = {},
                            onDismissMeshError = {},
                            onDismissAggregateError = {},
                            onSwapViewshedTxRx = {},
                            onDismissViewshedError = {},
                            onSwapBridgeTxRx = {},
                            onDismissBridgeError = {},
                            onDismissBridgeObstructionCallout = {},
                            bleSyncState = BleSyncUiState(status = BleConnectionStatus.OFFLINE),
                            totalNodeCount = 1,
                            onOpenComms = {}
                        )
                        NodeTelemetryStatsScreen(
                            nodeOptions = listOf(
                                TelemetryNodeOption(
                                    nodeNum = 101,
                                    displayName = "Solar Weather Base",
                                    shortName = "SLWX",
                                    nodeIdHex = "!00000065"
                                )
                            ),
                            selectedNodeNum = 101,
                            timeframe = TelemetryTimeframe.D7,
                            samples = samples,
                            allNodeSamples = samples,
                            gpsPoints = emptyList(),
                            aggregateStats = null,
                            telemetryUiState = resolvedUiState,
                            activeMeshNode = node,
                            isPinnedOnMainMap = false,
                            onSelectNodeNum = {},
                            onSwitchNodeClick = {},
                            onSelectTimeframe = {},
                            onTogglePinToMainMap = {},
                            onExportCsv = {},
                            onExportJson = {},
                            onClose = {},
                            nowProvider = { now }
                        )
                    }
                }
            }
        }

        // Top Comms pill is hidden in TELEMETRY mode, visible when switching back to MESH
        composeRule.onNodeWithTag("comms_toolbar_button").assertDoesNotExist()
        activeMode.value = WorkspaceMode.MESH
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("comms_toolbar_button").assertIsDisplayed()

        // Pinned Telemetry header + Live tab grouped cards (RF card collapses to 1-row without empty KPI tiles)
        composeRule.onNodeWithTag("telemetry_selected_node_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("telemetry_switch_node_button").assertIsDisplayed()
        composeRule.onNodeWithTag("telemetry_group_rf_link_card").assertIsDisplayed()
        composeRule.onNodeWithTag("kpi_snr_card").assertDoesNotExist()
        composeRule.onNodeWithTag("kpi_ch_util_card").assertDoesNotExist()
        composeRule.onNodeWithTag("telemetry_group_power_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("telemetry_group_environment_card").performScrollTo().assertIsDisplayed()

        // Bottom clickable sample summary opens raw records sheet with category filters
        composeRule.onNodeWithTag("telemetry_received_records_bar").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("telemetry_records_modal").assertIsDisplayed()
        composeRule.onNodeWithTag("telemetry_records_filter_weather").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("2 / 2").onFirst().assertIsDisplayed()
        composeRule.onNodeWithTag("telemetry_records_close").performClick()
        composeRule.waitForIdle()

        // Switch to Charts tab and verify populated Power & Environment charts (ChUtil & SNR absent)
        composeRule.onNodeWithTag("telemetry_tab_charts").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chart_power_voltage_battery").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("chart_env_temp_humidity").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("chart_ch_util_pct").assertDoesNotExist()
        composeRule.onNodeWithTag("chart_rf_snr").assertDoesNotExist()
    }
}
