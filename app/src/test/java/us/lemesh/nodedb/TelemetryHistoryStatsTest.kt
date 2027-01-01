package us.lemesh.nodedb

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okio.ByteString.Companion.toByteString
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.meshtastic.proto.Data
import org.meshtastic.proto.DeviceMetrics as ProtoDeviceMetrics
import org.meshtastic.proto.EnvironmentMetrics as ProtoEnvironmentMetrics
import org.meshtastic.proto.FromRadio
import org.meshtastic.proto.MeshPacket
import org.meshtastic.proto.PortNum
import org.meshtastic.proto.Telemetry
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import us.lemesh.nodedb.data.BleConnectionStatus
import us.lemesh.nodedb.data.BleSyncUiState
import us.lemesh.nodedb.data.DeviceMetrics
import us.lemesh.nodedb.data.EnvironmentMetrics
import us.lemesh.nodedb.data.GpsTrackPointEntity
import us.lemesh.nodedb.data.LivePacketEvent
import us.lemesh.nodedb.data.LiveTelemetryUpdate
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.MeshtasticBleParser
import us.lemesh.nodedb.data.MeshtasticBleRepository
import us.lemesh.nodedb.data.NodeMultiSampleAverages
import us.lemesh.nodedb.data.NodeWeatherOverviewRow
import us.lemesh.nodedb.data.ParsedFromRadioEvent
import us.lemesh.nodedb.data.PersistentNotificationConfig
import us.lemesh.nodedb.data.PlannedNodeEntity
import us.lemesh.nodedb.data.RfPlannerDatabase
import us.lemesh.nodedb.data.SurveyTrailState
import us.lemesh.nodedb.data.TelemetryAggregateStats
import us.lemesh.nodedb.data.TelemetryHistoryRepository
import us.lemesh.nodedb.data.TelemetrySampleEntity
import us.lemesh.nodedb.data.TelemetryTimeframe
import us.lemesh.nodedb.data.TemperatureUtils
import us.lemesh.nodedb.data.TimeUtils
import us.lemesh.nodedb.data.lastHeardStatusColor
import us.lemesh.nodedb.feature.rfplanner.bridge.MeshBleNotificationContentBuilder
import us.lemesh.nodedb.ui.MeshRfWorkspaceScreen
import us.lemesh.nodedb.ui.NodeInspectorContent
import us.lemesh.nodedb.ui.NodeMapUiState
import us.lemesh.nodedb.ui.NodeTelemetryStatsScreen
import us.lemesh.nodedb.ui.TelemetryNodeOption
import us.lemesh.nodedb.ui.WeatherNetworkOverviewCard
import us.lemesh.nodedb.ui.computeTrackTotalDistanceKm
import us.lemesh.nodedb.ui.state.WorkspaceMode
import us.lemesh.nodedb.ui.theme.LEMeshTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TelemetryHistoryStatsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun temperatureUtils_formatsGlobalFahrenheitAndExcludesCelsiusEverywhere() {
        assertEquals("32.0°F", TemperatureUtils.formatFahrenheit(0f))
        assertEquals("70.5°F", TemperatureUtils.formatFahrenheit(21.4f))
        assertEquals("212.0°F", TemperatureUtils.formatFahrenheit(100.0))

        val envPayload = Telemetry.ADAPTER.encode(
            Telemetry(
                time = 1_750_000_000,
                environment_metrics = ProtoEnvironmentMetrics(
                    temperature = 21.4f,
                    relative_humidity = 48.0f,
                    barometric_pressure = 1015.2f,
                    iaq = 38,
                    lux = 420.0f
                )
            )
        )
        val diag = MeshtasticBleParser.parseFromRadioWithDiagnostics(
            bytes = FromRadio.ADAPTER.encode(
                FromRadio(
                    packet = MeshPacket(
                        from = 0x11223344,
                        decoded = Data(portnum = PortNum.TELEMETRY_APP, payload = envPayload.toByteString())
                    )
                )
            ),
            myNodeNum = 0x11223344L,
            nowMs = 1_750_000_000_000L,
            sequenceId = 1L
        )
        val pktSummary = diag.packetEvent?.decodedSummary.orEmpty()
        assertTrue(pktSummary.contains("70.5°F"))
        assertFalse(pktSummary.contains("°C"))

        val notifSnap = MeshBleNotificationContentBuilder.buildContentSnapshot(
            bleState = BleSyncUiState(
                status = BleConnectionStatus.CONNECTED,
                connectedShortName = "BASE",
                localTempCelsius = 21.4f,
                localHumidityPercent = 48f,
                localPressureHpa = 1015f
            ),
            packetFirehose = emptyList(),
            config = PersistentNotificationConfig(showLocalEnvironment = true),
            surveyState = SurveyTrailState(),
            nowMs = 1_750_000_000_000L
        )
        assertTrue(notifSnap.inboxLines.any { it.contains("70.5°F") })
        assertTrue(notifSnap.inboxLines.none { it.contains("°C") })
    }

    @Test
    fun parser_decodesAllEnvironmentAndDeviceMetricsFields() {
        val devFrame = FromRadio(
            packet = MeshPacket(
                from = 0x22334455,
                rx_snr = 7.5f,
                rx_rssi = -76,
                decoded = Data(
                    portnum = PortNum.TELEMETRY_APP,
                    payload = Telemetry.ADAPTER.encode(
                        Telemetry(
                            device_metrics = ProtoDeviceMetrics(
                                battery_level = 88,
                                voltage = 4.12f,
                                channel_utilization = 16.4f,
                                air_util_tx = 3.2f,
                                uptime_seconds = 14_400
                            )
                        )
                    ).toByteString()
                )
            )
        )
        val devParsed = MeshtasticBleParser.parseFromRadio(FromRadio.ADAPTER.encode(devFrame))
            as ParsedFromRadioEvent.TelemetryBatchEvent
        val devUpd = devParsed.updates.single()
        assertEquals(88, devUpd.batteryLevel)
        assertEquals(4.12, devUpd.voltage!!, 1e-2)
        assertEquals(16.4, devUpd.channelUtilization!!, 1e-2)
        assertEquals(3.2, devUpd.airUtilTx!!, 1e-2)
        assertEquals(14_400L, devUpd.uptimeSeconds)

        val envFrame = FromRadio(
            packet = MeshPacket(
                from = 0x22334455,
                rx_snr = 8.0f,
                rx_rssi = -74,
                decoded = Data(
                    portnum = PortNum.TELEMETRY_APP,
                    payload = Telemetry.ADAPTER.encode(
                        Telemetry(
                            environment_metrics = ProtoEnvironmentMetrics(
                                temperature = 24.5f,
                                relative_humidity = 52.3f,
                                barometric_pressure = 1011.8f,
                                voltage = 12.6f,
                                current = 185.0f,
                                iaq = 42,
                                lux = 1280.5f,
                                wind_direction = 225,
                                wind_speed = 6.4f
                            )
                        )
                    ).toByteString()
                )
            )
        )
        val envParsed = MeshtasticBleParser.parseFromRadio(FromRadio.ADAPTER.encode(envFrame))
            as ParsedFromRadioEvent.TelemetryBatchEvent
        val envUpd = envParsed.updates.single()
        assertEquals(24.5, envUpd.temperature!!, 1e-2)
        assertEquals(52.3, envUpd.relativeHumidity!!, 1e-2)
        assertEquals(1011.8, envUpd.barometricPressure!!, 1e-2)
        assertEquals(12.6, envUpd.envVoltage!!, 1e-2)
        assertEquals(185.0, envUpd.envCurrent!!, 1e-2)
        assertEquals(42, envUpd.iaq)
        assertEquals(1280.5, envUpd.lux!!, 1e-1)
        assertEquals(225, envUpd.windDirection)
        assertEquals(6.4, envUpd.windSpeed!!, 1e-2)
    }

    @Test
    fun roomMigration1To2_preservesExistingPlannedNodesAndAddsHistoryTables(): Unit = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val dbName = "migration_1_2_test.db"
        app.deleteDatabase(dbName)
        val dbFile = app.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        // Create authentic v1 SQLite database before Room v2 opens it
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
                neighborLinksJson TEXT,
                rawJson TEXT NOT NULL
            )
            """.trimIndent()
        )
        sqlite.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS index_planned_nodes_nodeNum ON planned_nodes (nodeNum)"
        )
        sqlite.execSQL(
            """
            INSERT INTO planned_nodes (
                id, nodeNum, longName, shortName, role, hwModel,
                latitude, longitude, isVirtual, viaMqtt, isFavorite,
                isSelf, isEdited, maskLocationOnExport, overrideLocation,
                overrideTelemetry, overrideName, temperature, rawJson
            ) VALUES (
                '!00001234', 4660, 'Summit Relay', 'SUMM', 'ROUTER', 'RAK4631',
                42.125, -80.085, 0, 0, 1,
                0, 0, 0, 0,
                0, 0, 20.0, '{}'
            )
            """.trimIndent()
        )
        sqlite.version = 1
        sqlite.close()

        val migratedDb = Room.databaseBuilder(
            app.applicationContext,
            RfPlannerDatabase::class.java,
            dbName
        )
            .addMigrations(*RfPlannerDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()

        val preserved = migratedDb.plannedNodeDao().getAllNodesOnce()
        assertEquals(1, preserved.size)
        assertEquals("Summit Relay", preserved.single().longName)
        assertEquals(20.0, preserved.single().temperature!!, 1e-4)

        val histDao = migratedDb.telemetryHistoryDao()
        histDao.insertTelemetrySample(
            TelemetrySampleEntity(
                nodeNum = 4660,
                timestampMs = 1_750_000_000_000L,
                temperatureCelsius = 22.0f,
                batteryLevel = 95
            )
        )
        histDao.insertGpsTrackPoint(
            GpsTrackPointEntity(
                nodeNum = 4660,
                timestampMs = 1_750_000_000_000L,
                latitude = 42.125,
                longitude = -80.085,
                altitudeMeters = 260
            )
        )

        assertEquals(1, histDao.getTelemetrySamplesOnce(4660, 0L).size)
        assertEquals(1, histDao.getGpsTrackPointsOnce(4660, 0L).size)

        migratedDb.close()
        app.deleteDatabase(dbName)
    }

    @Test
    fun repository_throttlesTelemetryDeduplicatesGpsComputesStatsAndExportsFahrenheit() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(app, RfPlannerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        var clockMs = 1_750_000_000_000L
        val repo = TelemetryHistoryRepository(db.telemetryHistoryDao(), nowProvider = { clockMs })

        val nodeA = 0x11223344L
        val nodeB = 0x55667788L

        // 1. Initial record inserts telemetry + GPS
        repo.recordTelemetryUpdates(
            listOf(
                LiveTelemetryUpdate(
                    nodeNum = nodeA,
                    nodeId = "!11223344",
                    latitude = 42.1290,
                    longitude = -80.0850,
                    altitude = 220,
                    batteryLevel = 80,
                    voltage = 4.05,
                    temperature = 20.0, // 68.0°F
                    relativeHumidity = 50.0,
                    lux = 300.0,
                    snr = 5.0
                )
            )
        )

        // 2. 10s later, < 3m move: BOTH telemetry (30s throttle) and GPS (<10m & <60s) skipped
        clockMs += 10_000L
        repo.recordTelemetryUpdates(
            listOf(
                LiveTelemetryUpdate(
                    nodeNum = nodeA,
                    nodeId = "!11223344",
                    latitude = 42.12901,
                    longitude = -80.08501,
                    batteryLevel = 81,
                    temperature = 22.0
                )
            )
        )
        assertEquals(1, repo.getTelemetrySamplesOnce(nodeA.toInt(), TelemetryTimeframe.ALL).size)
        assertEquals(1, repo.getGpsTrackPointsOnce(nodeA.toInt(), TelemetryTimeframe.ALL).size)

        // 3. +25s (total +35s >= 30s throttle), moved ~1.1km: inserts BOTH telemetry & GPS
        clockMs += 25_000L
        repo.recordTelemetryUpdates(
            listOf(
                LiveTelemetryUpdate(
                    nodeNum = nodeA,
                    nodeId = "!11223344",
                    latitude = 42.1390,
                    longitude = -80.0850,
                    altitude = 245,
                    batteryLevel = 90,
                    voltage = 4.15,
                    temperature = 30.0, // 86.0°F
                    relativeHumidity = 60.0,
                    lux = 700.0,
                    snr = 9.0
                )
            )
        )
        assertEquals(2, repo.getTelemetrySamplesOnce(nodeA.toInt(), TelemetryTimeframe.ALL).size)
        assertEquals(2, repo.getGpsTrackPointsOnce(nodeA.toInt(), TelemetryTimeframe.ALL).size)

        // 4. +65s (>= 60s dwell interval), zero distance change: inserts dwell GPS point!
        clockMs += 65_000L
        repo.recordTelemetryUpdates(
            listOf(
                LiveTelemetryUpdate(
                    nodeNum = nodeA,
                    nodeId = "!11223344",
                    latitude = 42.1390,
                    longitude = -80.0850,
                    batteryLevel = 89
                )
            )
        )
        val gpsPoints = repo.getGpsTrackPointsOnce(nodeA.toInt(), TelemetryTimeframe.ALL)
        assertEquals(3, gpsPoints.size)
        assertTrue(computeTrackTotalDistanceKm(gpsPoints) in 1.0..1.2)

        // Zero coordinates must never be stored
        repo.recordTelemetryUpdates(
            listOf(
                LiveTelemetryUpdate(
                    nodeNum = nodeB,
                    nodeId = "!55667788",
                    latitude = 0.0,
                    longitude = 0.0,
                    temperature = 25.0
                )
            )
        )
        assertTrue(repo.getGpsTrackPointsOnce(nodeB.toInt(), TelemetryTimeframe.ALL).isEmpty())
        assertEquals(1, repo.getTelemetrySamplesOnce(nodeB.toInt(), TelemetryTimeframe.ALL).size)

        // SQLite Aggregate Stats
        val agg = db.telemetryHistoryDao().getAggregateStatsOnce(nodeA.toInt(), 0L)
        assertNotNull(agg)
        assertEquals(3, agg!!.sampleCount)
        assertEquals(25.0, agg.avgTempC!!, 1e-3)
        assertEquals(20.0, agg.minTempC!!, 1e-3)
        assertEquals(30.0, agg.maxTempC!!, 1e-3)
        assertEquals(4.10, agg.avgVoltage!!, 1e-3)

        // CSV & JSON export check: Fahrenheit-only
        val samplesA = repo.getTelemetrySamplesOnce(nodeA.toInt(), TelemetryTimeframe.ALL)
        val csv = TelemetryHistoryRepository.buildCsvExport("Summit", "!11223344", samplesA, gpsPoints)
        assertTrue(csv.contains("temperature_f"))
        assertTrue(csv.contains("68.0"))
        assertTrue(csv.contains("86.0"))
        assertFalse(csv.contains("°C"))

        val jsonStr = TelemetryHistoryRepository.buildJsonExport(
            "Summit",
            "!11223344",
            TelemetryTimeframe.D7,
            samplesA,
            gpsPoints
        )
        val parsedJson = JSONObject(jsonStr)
        assertEquals("F", parsedJson.getString("temperatureUnit"))
        assertEquals(3, parsedJson.getJSONArray("telemetrySamples").length())
        assertEquals(3, parsedJson.getJSONArray("gpsTrackPoints").length())
        assertFalse(jsonStr.contains("temperatureC"))

        // Per-node delete leaves Node B intact
        repo.deleteHistoryForNode(nodeA.toInt())
        assertTrue(repo.getTelemetrySamplesOnce(nodeA.toInt(), TelemetryTimeframe.ALL).isEmpty())
        assertTrue(repo.getGpsTrackPointsOnce(nodeA.toInt(), TelemetryTimeframe.ALL).isEmpty())
        assertEquals(1, repo.getTelemetrySamplesOnce(nodeB.toInt(), TelemetryTimeframe.ALL).size)

        db.close()
    }

    @Test
    @Config(qualifiers = "w411dp-h840dp")
    fun compactScreen_switchesTabs_andShowsEmptyFallbackGracefully() {
        var selectedTf = TelemetryTimeframe.D7
        composeRule.setContent {
            LEMeshTheme {
                Box(modifier = Modifier.size(width = 390.dp, height = 800.dp)) {
                    NodeTelemetryStatsScreen(
                        nodeOptions = listOf(
                            TelemetryNodeOption(
                                nodeNum = 0x11223344,
                                displayName = "Summit Base",
                                shortName = "SUMM",
                                nodeIdHex = "!11223344"
                            )
                        ),
                        selectedNodeNum = 0x11223344,
                        timeframe = selectedTf,
                        samples = emptyList(),
                        gpsPoints = emptyList(),
                        aggregateStats = TelemetryAggregateStats(
                            sampleCount = 0,
                            avgTempC = null,
                            minTempC = null,
                            maxTempC = null,
                            avgHumidity = null,
                            minHumidity = null,
                            maxHumidity = null,
                            avgPressure = null,
                            minPressure = null,
                            maxPressure = null,
                            avgLux = null,
                            minLux = null,
                            maxLux = null,
                            avgVoltage = null,
                            minVoltage = null,
                            maxVoltage = null,
                            avgBattery = null,
                            minBattery = null,
                            maxBattery = null,
                            avgSnr = null,
                            minSnr = null,
                            maxSnr = null
                        ),
                        isPinnedOnMainMap = false,
                        onSelectNodeNum = {},
                        onSelectTimeframe = { selectedTf = it },
                        onTogglePinToMainMap = {},
                        onExportCsv = {},
                        onExportJson = {},
                        onDeleteNodeHistory = {},
                        onClose = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("telemetry_compact_pane").assertIsDisplayed()
        composeRule.onNodeWithTag("telemetry_tab_live").assertIsDisplayed()
        composeRule.onNodeWithTag("telemetry_tab_charts").assertIsDisplayed()
        composeRule.onNodeWithTag("telemetry_tab_map").assertIsDisplayed()

        // Empty sensor cards collapse to 1-row headers on Live tab without empty metric wells
        composeRule.onNodeWithTag("telemetry_group_rf_link_card").assertIsDisplayed()
        composeRule.onNodeWithTag("kpi_temp_card").assertDoesNotExist()

        // Switch to Charts tab for empty state & timeframe filter
        composeRule.onNodeWithTag("telemetry_tab_charts").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("telemetry_empty_state").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("telemetry_timeframe_24h").performClick()
        assertEquals(TelemetryTimeframe.H24, selectedTf)

        composeRule.onNodeWithTag("telemetry_tab_map").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("telemetry_show_on_main_map_toggle").assertIsDisplayed()
        composeRule.onNodeWithTag("telemetry_empty_gps_banner").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w840dp-h800dp")
    fun unfoldedWideScreen_showsTwoPaneKpisFahrenheitAndCallbacks() {
        var pinnedToggledNode: Int? = null
        var deletedNode: Int? = null
        var exportedCsv = false
        var exportedJson = false
        val now = 1_750_000_000_000L

        composeRule.setContent {
            LEMeshTheme {
                Box(modifier = Modifier.size(width = 840.dp, height = 680.dp)) {
                    NodeTelemetryStatsScreen(
                        nodeOptions = listOf(
                            TelemetryNodeOption(
                                nodeNum = 0x11223344,
                                displayName = "Alpine Tower",
                                shortName = "ALPN",
                                nodeIdHex = "!11223344"
                            )
                        ),
                        selectedNodeNum = 0x11223344,
                        timeframe = TelemetryTimeframe.D7,
                        samples = listOf(
                            TelemetrySampleEntity(
                                id = 1L,
                                nodeNum = 0x11223344,
                                timestampMs = now - 60_000L,
                                batteryLevel = 84,
                                voltage = 4.08f,
                                temperatureCelsius = 20.0f, // 68.0°F
                                relativeHumidity = 45.0f,
                                barometricPressure = 1012.0f,
                                lux = 450.0f,
                                rxSnr = 7.5f
                            ),
                            TelemetrySampleEntity(
                                id = 2L,
                                nodeNum = 0x11223344,
                                timestampMs = now,
                                batteryLevel = 88,
                                voltage = 4.14f,
                                temperatureCelsius = 25.0f, // 77.0°F
                                relativeHumidity = 55.0f,
                                barometricPressure = 1014.0f,
                                lux = 650.0f,
                                rxSnr = 9.5f
                            )
                        ),
                        gpsPoints = listOf(
                            GpsTrackPointEntity(1L, 0x11223344, now - 60_000L, 42.125, -80.085, 250),
                            GpsTrackPointEntity(2L, 0x11223344, now, 42.135, -80.075, 265)
                        ),
                        aggregateStats = TelemetryAggregateStats(
                            sampleCount = 2,
                            avgTempC = 22.5, // 72.5°F
                            minTempC = 20.0, // 68.0°F
                            maxTempC = 25.0, // 77.0°F
                            avgHumidity = 50.0,
                            minHumidity = 45.0,
                            maxHumidity = 55.0,
                            avgPressure = 1013.0,
                            minPressure = 1012.0,
                            maxPressure = 1014.0,
                            avgLux = 550.0,
                            minLux = 450.0,
                            maxLux = 650.0,
                            avgVoltage = 4.11,
                            minVoltage = 4.08,
                            maxVoltage = 4.14,
                            avgBattery = 86.0,
                            minBattery = 84,
                            maxBattery = 88,
                            avgSnr = 8.5,
                            minSnr = 7.5,
                            maxSnr = 9.5
                        ),
                        isPinnedOnMainMap = false,
                        onSelectNodeNum = {},
                        onSelectTimeframe = {},
                        onTogglePinToMainMap = { pinnedToggledNode = it },
                        onExportCsv = { exportedCsv = true },
                        onExportJson = { exportedJson = true },
                        onDeleteNodeHistory = { deletedNode = it },
                        onClose = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("telemetry_wide_two_pane").assertIsDisplayed()
        composeRule.onNodeWithTag("kpi_temp_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("77.0°F").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Avg 72.5°F • 68.0°–77.0°").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("telemetry_show_on_main_map_toggle").assertIsDisplayed()

        composeRule.onNodeWithTag("telemetry_show_on_main_map_toggle").performClick()
        assertEquals(0x11223344, pinnedToggledNode)

        composeRule.onNodeWithTag("telemetry_selected_node_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("telemetry_received_records_bar").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("telemetry_delete_history_button").assertDoesNotExist()
        assertEquals(null, deletedNode)

        // Switch left pane to Charts tab for CSV/JSON exports
        composeRule.onNodeWithTag("telemetry_tab_charts").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("telemetry_export_csv_button").performClick()
        assertTrue(exportedCsv)
        composeRule.onNodeWithTag("telemetry_export_json_button").performClick()
        assertTrue(exportedJson)
    }

    @Test
    fun entryPoints_openTelemetryStatsFromInspectorAndContextMenu() {
        val sampleNode = MeshNode(
            num = 0x11223344L,
            id = "!11223344",
            longName = "Presque Isle Node",
            shortName = "PRES",
            hwModel = "TBEAM",
            role = "CLIENT",
            latitude = 42.1600,
            longitude = -80.1100,
            altitude = 185,
            hopsAway = 0,
            viaMqtt = false,
            isFavorite = false,
            isSelf = true,
            snr = 8.5,
            rssi = -78,
            lastHeard = 1_750_000_000L,
            deviceMetrics = null,
            environmentMetrics = EnvironmentMetrics(
                temperature = 20.0, // 68.0°F
                relativeHumidity = 50.0,
                barometricPressure = 1013.2,
                lux = 520.0,
                iaq = 34,
                windSpeed = 4.2,
                windDirection = 180
            ),
            rawJson = "{}"
        )

        var inspectorOpenedNode: MeshNode? = null
        composeRule.setContent {
            LEMeshTheme {
                androidx.compose.foundation.layout.Column(
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    NodeInspectorContent(
                        node = sampleNode,
                        selfNode = sampleNode,
                        onDismiss = {},
                        onAssignViewshedTx = {},
                        onAssignViewshedRx = {},
                        onAssignBridgeTx = {},
                        onAssignBridgeRx = {},
                        onOpenTelemetryHistory = { inspectorOpenedNode = it }
                    )
                }
            }
        }

        composeRule.onNodeWithText("68.0°F").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("inspector_telemetry_history_button").performScrollTo().performClick()
        assertEquals("!11223344", inspectorOpenedNode?.id)
    }

    @Test
    fun workspaceContextMenu_opensTelemetryTracksScreen() {
        val sampleNode = MeshNode(
            num = 0x11223344L,
            id = "!11223344",
            longName = "Presque Isle Node",
            shortName = "PRES",
            hwModel = "TBEAM",
            role = "CLIENT",
            latitude = 42.1600,
            longitude = -80.1100,
            altitude = 185,
            hopsAway = 0,
            viaMqtt = false,
            isFavorite = false,
            isSelf = true,
            snr = 8.5,
            rssi = -78,
            lastHeard = 1_750_000_000L,
            deviceMetrics = null,
            environmentMetrics = null,
            rawJson = "{}"
        )

        var activeMode = WorkspaceMode.MESH
        composeRule.setContent {
            var mode by remember { mutableStateOf(WorkspaceMode.MESH) }
            LEMeshTheme {
                Box(modifier = Modifier.size(800.dp, 800.dp)) {
                    MeshRfWorkspaceScreen(
                        activeMode = mode,
                        onSwitchMode = {
                            mode = it
                            activeMode = it
                        },
                        meshState = NodeMapUiState(
                            allNodes = listOf(sampleNode),
                            totalCount = 1,
                            selfNode = sampleNode
                        )
                    )
                }
            }
        }

        composeRule.onNodeWithTag("nav_tab_tools").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tools_tile_settings").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("context_menu_telemetry_tracks").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(WorkspaceMode.TELEMETRY, activeMode)
        composeRule.onNodeWithTag("telemetry_stats_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_nodes").assertIsDisplayed()
    }

    @Test
    fun weatherOverviewDao_resolvesPerMetricLatestValuesJoinsHighBitNodeNumAndComputes3hPressureTrend() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(app, RfPlannerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val nodeDao = db.plannedNodeDao()
        val histDao = db.telemetryHistoryDao()
        val repo = TelemetryHistoryRepository(histDao)

        // Unsigned high-bit nodeNum (> 0x80000000) stored as Long in PlannedNodeEntity
        val wxLong = 0x99887766L
        val wxInt = wxLong.toInt()
        val battLong = 0x11223344L
        val battInt = battLong.toInt()
        val unnamedInt = 0xAABBCCDD.toInt()

        nodeDao.upsertEntities(
            listOf(
                PlannedNodeEntity(
                    id = "!99887766",
                    nodeNum = wxLong,
                    longName = "Presque Isle Weather",
                    shortName = "PIWX"
                ),
                PlannedNodeEntity(
                    id = "!11223344",
                    nodeNum = battLong,
                    longName = "Solar Repeater",
                    shortName = "SOLR"
                )
            )
        )

        val tNow = 1_750_000_000_000L
        // Split DeviceMetrics & EnvironmentMetrics intervals + prior 3h pressure history
        histDao.insertTelemetrySample(
            TelemetrySampleEntity(
                nodeNum = wxInt,
                timestampMs = tNow - 4 * 3_600_000L, // outside 3h window -> excluded from trend avg
                barometricPressure = 990.0f
            )
        )
        histDao.insertTelemetrySample(
            TelemetrySampleEntity(
                nodeNum = wxInt,
                timestampMs = tNow - 2 * 3_600_000L,
                barometricPressure = 1010.0f
            )
        )
        histDao.insertTelemetrySample(
            TelemetrySampleEntity(
                nodeNum = wxInt,
                timestampMs = tNow - 1 * 3_600_000L,
                temperatureCelsius = 0.0f, // 32.0°F
                barometricPressure = 1012.0f
            )
        )
        histDao.insertTelemetrySample(
            TelemetrySampleEntity(
                nodeNum = wxInt,
                timestampMs = tNow - 1_800_000L,
                voltage = 4.14f,
                batteryLevel = 92
            )
        )
        histDao.insertTelemetrySample(
            TelemetrySampleEntity(
                nodeNum = wxInt,
                timestampMs = tNow,
                relativeHumidity = 68.0f,
                barometricPressure = 1015.4f
            )
        )

        // Battery-only node heard earlier
        histDao.insertTelemetrySample(
            TelemetrySampleEntity(
                nodeNum = battInt,
                timestampMs = tNow - 60_000L,
                voltage = 3.38f,
                batteryLevel = 24
            )
        )

        // Unnamed weather node without PlannedNodeEntity row
        histDao.insertTelemetrySample(
            TelemetrySampleEntity(
                nodeNum = unnamedInt,
                timestampMs = tNow - 120_000L,
                temperatureCelsius = 33.0f // 91.4°F
            )
        )

        val rows = repo.observeWeatherNetworkOverview().first()
        assertEquals(3, rows.size)

        // Ordered most recently heard first: PIWX -> SOLR -> Node CCDD
        assertEquals(wxInt, rows[0].nodeNum)
        assertEquals("PIWX", rows[0].shortName)
        assertEquals("Presque Isle Weather", rows[0].longName)
        assertEquals(0.0f, rows[0].latestTempCelsius!!, 1e-3f)
        assertEquals(68.0f, rows[0].latestHumidityPercent!!, 1e-3f)
        assertEquals(1015.4f, rows[0].latestPressureHpa!!, 1e-3f)
        // Prior 3h average = (1010.0 + 1012.0) / 2 = 1011.0 -> delta = +4.4f
        assertEquals(4.4f, rows[0].pressureTrendDeltaHpa!!, 1e-2f)
        assertEquals(4.14f, rows[0].latestVoltage!!, 1e-3f)
        assertEquals(92, rows[0].latestBatteryPercent)
        assertTrue(rows[0].hasWeatherMetrics)

        assertEquals(battInt, rows[1].nodeNum)
        assertEquals("SOLR", rows[1].shortName)
        assertFalse(rows[1].hasWeatherMetrics)
        assertEquals(3.38f, rows[1].latestVoltage!!, 1e-3f)

        assertEquals(unnamedInt, rows[2].nodeNum)
        assertEquals("CCDD", rows[2].shortName)
        assertEquals("Node CCDD", rows[2].longName)
        assertTrue(rows[2].hasWeatherMetrics)

        db.close()
    }

    @Test
    fun weatherOverviewCard_compactLayoutFiltersSortsScrollsAndSelectsNode() {
        val now = 1_750_000_000_000L
        val rows = listOf(
            NodeWeatherOverviewRow(
                nodeNum = 101,
                shortName = "PIWX",
                longName = "Presque Isle",
                latestTempCelsius = 0.0f, // 32.0°F
                latestHumidityPercent = 68f,
                latestPressureHpa = 1015.4f,
                pressureTrendDeltaHpa = 2.1f,
                latestVoltage = 4.14f,
                latestBatteryPercent = 92,
                lastTelemetryTimestampMs = now - 240_000L // 4m ago
            ),
            NodeWeatherOverviewRow(
                nodeNum = 202,
                shortName = "SOLR",
                longName = "Solar Relay",
                latestTempCelsius = null,
                latestHumidityPercent = null,
                latestPressureHpa = null,
                pressureTrendDeltaHpa = null,
                latestVoltage = 3.35f,
                latestBatteryPercent = 20,
                lastTelemetryTimestampMs = now - 60_000L
            ),
            NodeWeatherOverviewRow(
                nodeNum = 303,
                shortName = "RIDG",
                longName = "Ridge Tower",
                latestTempCelsius = 33.0f, // 91.4°F
                latestHumidityPercent = 42f,
                latestPressureHpa = 1009.2f,
                pressureTrendDeltaHpa = -1.4f,
                latestVoltage = 4.05f,
                latestBatteryPercent = 85,
                lastTelemetryTimestampMs = now - 600_000L
            )
        )

        var selectedNode = 101
        composeRule.setContent {
            LEMeshTheme {
                Box(modifier = Modifier.size(width = 390.dp, height = 640.dp)) {
                    WeatherNetworkOverviewCard(
                        rows = rows,
                        selectedNodeNum = selectedNode,
                        onSelectNodeNum = { selectedNode = it },
                        nowProvider = { now }
                    )
                }
            }
        }

        // Starts collapsed: header visible, filter chips and table hidden
        composeRule.onNodeWithTag("weather_network_overview_card").assertIsDisplayed()
        composeRule.onNodeWithTag("weather_overview_header_row").assertIsDisplayed()
        composeRule.onNodeWithTag("weather_filter_stations").assertDoesNotExist()
        composeRule.onNodeWithTag("weather_overview_compact_table").assertDoesNotExist()

        // Expand overview card
        composeRule.onNodeWithTag("weather_overview_expand_toggle").performClick()
        composeRule.waitForIdle()

        // Compact pinned column + horizontal scroll metrics, defaults to Weather Stations (excludes battery-only 202)
        composeRule.onNodeWithTag("weather_overview_compact_table").assertIsDisplayed()
        composeRule.onNodeWithTag("weather_overview_pinned_node_col").assertIsDisplayed()
        composeRule.onNodeWithTag("weather_overview_metric_scroll").assertIsDisplayed()
        composeRule.onNodeWithTag("weather_overview_row_101").assertIsDisplayed()
        composeRule.onNodeWithTag("weather_overview_row_303").assertIsDisplayed()
        composeRule.onNodeWithTag("weather_overview_row_202").assertDoesNotExist()
        composeRule.onNodeWithText("4m ago").assertIsDisplayed()
        composeRule.onNodeWithText("32.0°F").assertIsDisplayed()
        composeRule.onNodeWithText("68%").assertIsDisplayed()
        composeRule.onNodeWithText("1015.4").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("↑").assertIsDisplayed()
        composeRule.onNodeWithText("4.14V").performScrollTo().assertIsDisplayed()

        // Tap All Telemetry chip to reveal battery-only node 202
        composeRule.onNodeWithTag("weather_filter_all").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("weather_overview_row_202").assertIsDisplayed()
        composeRule.onNodeWithText("3.35V").performScrollTo().assertIsDisplayed()

        // Sort by Temp (°F) header and tap Ridge Tower row
        composeRule.onNodeWithTag("weather_sort_temp").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("weather_overview_row_303").performClick()
        assertEquals(303, selectedNode)

        // Collapse chevron hides table, second tap expands
        composeRule.onNodeWithTag("weather_overview_expand_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("weather_overview_compact_table").assertDoesNotExist()
        composeRule.onNodeWithTag("weather_overview_expand_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("weather_overview_compact_table").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w840dp-h800dp")
    fun weatherOverviewCard_unfoldedLayoutDistributesFullWidthAndRendersSummaryFooter() {
        val now = 1_750_000_000_000L
        val rows = listOf(
            NodeWeatherOverviewRow(
                nodeNum = 101,
                shortName = "PIWX",
                longName = "Presque Isle",
                latestTempCelsius = 0.0f, // 32.0°F
                latestHumidityPercent = 60f,
                latestPressureHpa = 1010.0f,
                pressureTrendDeltaHpa = 1.2f,
                latestVoltage = 4.00f,
                latestBatteryPercent = 80,
                lastTelemetryTimestampMs = now - 120_000L
            ),
            NodeWeatherOverviewRow(
                nodeNum = 303,
                shortName = "RIDG",
                longName = "Ridge Tower",
                latestTempCelsius = 20.0f, // 68.0°F
                latestHumidityPercent = 80f,
                latestPressureHpa = 1020.0f,
                pressureTrendDeltaHpa = 0.0f,
                latestVoltage = 4.20f,
                latestBatteryPercent = 100,
                lastTelemetryTimestampMs = now - 60_000L
            )
        )

        composeRule.setContent {
            LEMeshTheme {
                Box(modifier = Modifier.size(width = 840.dp, height = 680.dp)) {
                    WeatherNetworkOverviewCard(
                        rows = rows,
                        selectedNodeNum = 101,
                        onSelectNodeNum = {},
                        nowProvider = { now }
                    )
                }
            }
        }

        // Starts collapsed on wide layout too
        composeRule.onNodeWithTag("weather_network_overview_card").assertIsDisplayed()
        composeRule.onNodeWithTag("weather_overview_wide_table").assertDoesNotExist()
        composeRule.onNodeWithTag("weather_filter_stations").assertDoesNotExist()

        composeRule.onNodeWithTag("weather_overview_expand_toggle").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("weather_overview_wide_table").assertIsDisplayed()
        composeRule.onNodeWithTag("weather_overview_compact_table").assertDoesNotExist()
        composeRule.onNodeWithTag("weather_network_summary_footer").assertIsDisplayed()
        // Avg temp = (32.0 + 68.0) / 2 = 50.0°F; Avg humidity = 70%; Avg pressure = 1015.0; Avg voltage = 4.10V
        composeRule.onNodeWithText("Avg 50.0°F").assertIsDisplayed()
        composeRule.onNodeWithText("32.0° / 68.0°F").assertIsDisplayed()
        composeRule.onNodeWithText("Avg 70%").assertIsDisplayed()
        composeRule.onNodeWithText("Avg 1015.0").assertIsDisplayed()
        composeRule.onNodeWithText("Avg 4.10V").assertIsDisplayed()
    }

    @Test
    fun mergeWeatherOverviewWithLiveSeed_mergesBleAndNodeInfoWhilePreservingRoomTrend() {
        val now = 1_750_000_000_000L
        val persisted = listOf(
            NodeWeatherOverviewRow(
                nodeNum = 101,
                shortName = "PIWX",
                longName = "Presque Isle",
                latestTempCelsius = 10.0f,
                latestHumidityPercent = 55f,
                latestPressureHpa = 1011.0f,
                pressureTrendDeltaHpa = 2.5f,
                latestVoltage = 4.05f,
                latestBatteryPercent = 82,
                lastTelemetryTimestampMs = now - 600_000L
            )
        )
        val liveNodes = listOf(
            MeshNode(
                num = 101L,
                id = "!00000065",
                longName = "Presque Isle",
                shortName = "PIWX",
                hwModel = "RAK4631",
                role = "ROUTER",
                latitude = 42.16,
                longitude = -80.11,
                altitude = 185,
                hopsAway = 0,
                viaMqtt = false,
                isFavorite = false,
                isSelf = false,
                snr = 8.0,
                rssi = -80,
                lastHeard = (now - 30_000L) / 1000L,
                deviceMetrics = DeviceMetrics(90, 4.15, 3.0, 1.0, 3600L),
                environmentMetrics = EnvironmentMetrics(20.0, 62.0, 1014.0),
                rawJson = "{}"
            ),
            MeshNode(
                num = 202L,
                id = "!000000ca",
                longName = "Ridge Battery",
                shortName = "RIDG",
                hwModel = "TBEAM",
                role = "CLIENT",
                latitude = 42.12,
                longitude = -80.08,
                altitude = 220,
                hopsAway = 1,
                viaMqtt = false,
                isFavorite = false,
                isSelf = false,
                snr = 5.0,
                rssi = -92,
                lastHeard = (now - 120_000L) / 1000L,
                deviceMetrics = DeviceMetrics(75, 3.98, 2.0, 0.5, 1200L),
                environmentMetrics = null,
                rawJson = "{}"
            )
        )
        val bleState = BleSyncUiState(
            status = BleConnectionStatus.CONNECTED,
            myNodeNum = 303L,
            connectedDeviceName = "Erie Base Radio",
            connectedShortName = "BASE",
            lastPacketEpochSeconds = now / 1000L,
            localBatteryPercent = 96,
            localVoltage = 4.19f,
            localTempCelsius = 25.0f, // 77.0°F
            localHumidityPercent = 48.0f,
            localPressureHpa = 1016.2f
        )

        val merged = TelemetryHistoryRepository.mergeWeatherOverviewWithLiveSeed(
            persistedRows = persisted,
            allNodes = liveNodes,
            bleState = bleState,
            nowMs = now
        )

        assertEquals(3, merged.size)
        // Sorted most recent first: BLE 303 -> Live 101 -> Live 202
        assertEquals(303, merged[0].nodeNum)
        assertEquals("BASE", merged[0].shortName)
        assertEquals(25.0f, merged[0].latestTempCelsius!!, 1e-3f)
        assertEquals(4.19f, merged[0].latestVoltage!!, 1e-3f)

        assertEquals(101, merged[1].nodeNum)
        assertEquals(20.0f, merged[1].latestTempCelsius!!, 1e-3f)
        assertEquals(2.5f, merged[1].pressureTrendDeltaHpa!!, 1e-3f)

        assertEquals(202, merged[2].nodeNum)
        assertEquals("RIDG", merged[2].shortName)
        assertFalse(merged[2].hasWeatherMetrics)
        assertEquals(3.98f, merged[2].latestVoltage!!, 1e-3f)
    }

    @Test
    @Config(qualifiers = "w411dp-h840dp")
    fun telemetryBottomTab_rendersFifthTabAndOpensStatsWithLiveSeedOverview() {
        val now = 1_750_000_000_000L
        val weatherNode = MeshNode(
            num = 0x11223344L,
            id = "!11223344",
            longName = "Presque Isle Wx",
            shortName = "PIWX",
            hwModel = "RAK4631",
            role = "SENSOR",
            latitude = 42.1600,
            longitude = -80.1100,
            altitude = 185,
            hopsAway = 0,
            viaMqtt = false,
            isFavorite = false,
            isSelf = true,
            snr = 9.0,
            rssi = -76,
            lastHeard = now / 1000L,
            deviceMetrics = DeviceMetrics(94, 4.18, 2.5, 0.8, 7200L),
            environmentMetrics = EnvironmentMetrics(
                temperature = 20.0, // 68.0°F
                relativeHumidity = 58.0,
                barometricPressure = 1014.6
            ),
            rawJson = "{}"
        )

        var currentMode = WorkspaceMode.MESH
        composeRule.setContent {
            var mode by remember { mutableStateOf(WorkspaceMode.MESH) }
            LEMeshTheme {
                Box(modifier = Modifier.size(width = 390.dp, height = 780.dp)) {
                    MeshRfWorkspaceScreen(
                        activeMode = mode,
                        onSwitchMode = {
                            mode = it
                            currentMode = it
                        },
                        meshState = NodeMapUiState(
                            allNodes = listOf(weatherNode),
                            totalCount = 1,
                            selfNode = weatherNode
                        ),
                        bleSyncState = BleSyncUiState(
                            status = BleConnectionStatus.CONNECTED,
                            myNodeNum = 0x11223344L,
                            connectedDeviceName = "Presque Isle Wx",
                            connectedShortName = "PIWX",
                            lastPacketEpochSeconds = now / 1000L,
                            localBatteryPercent = 94,
                            localVoltage = 4.18f,
                            localTempCelsius = 20.0f,
                            localHumidityPercent = 58.0f,
                            localPressureHpa = 1014.6f
                        )
                    )
                }
            }
        }

        composeRule.onNodeWithTag("nav_tab_map").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_chats").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_nodes").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_network").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_tools").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_tab_tools").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tools_tile_telemetry").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals(WorkspaceMode.TELEMETRY, currentMode)
        composeRule.onNodeWithTag("telemetry_stats_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("telemetry_selected_node_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("telemetry_switch_node_button").assertIsDisplayed()
        composeRule.onNodeWithTag("telemetry_favorites_quick_strip").assertDoesNotExist()
        composeRule.onAllNodesWithText("68.0°F").onFirst().performScrollTo().assertIsDisplayed()
        // Weather Network Overview moved to bottom and starts collapsed
        composeRule.onNodeWithTag("weather_network_overview_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("weather_overview_compact_table").assertDoesNotExist()
        composeRule.onNodeWithTag("weather_overview_expand_toggle").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("weather_overview_row_${0x11223344}").performScrollTo().assertIsDisplayed()
        // Bottom nav remains accessible inside Scaffold
        composeRule.onNodeWithTag("nav_tab_nodes").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w840dp-h900dp")
    fun nodeInspectorShortcut_switchesToTelemetryTabAndPreselectsNode() {
        val alphaNode = MeshNode(
            num = 0x10000001L,
            id = "!10000001",
            longName = "Alpha Node",
            shortName = "ALPH",
            hwModel = "TBEAM",
            role = "CLIENT",
            latitude = 42.10,
            longitude = -80.10,
            altitude = 180,
            hopsAway = 0,
            viaMqtt = false,
            isFavorite = false,
            isSelf = true,
            snr = 7.0,
            rssi = -82,
            lastHeard = 1_750_000_000L,
            deviceMetrics = null,
            environmentMetrics = null,
            rawJson = "{}"
        )
        val betaNode = MeshNode(
            num = 0x20000002L,
            id = "!20000002",
            longName = "Zulu Weather",
            shortName = "ZULU",
            hwModel = "RAK4631",
            role = "SENSOR",
            latitude = 42.14,
            longitude = -80.06,
            altitude = 210,
            hopsAway = 0,
            viaMqtt = false,
            isFavorite = false,
            isSelf = false,
            snr = 8.0,
            rssi = -79,
            lastHeard = 1_750_000_010L,
            deviceMetrics = DeviceMetrics(89, 4.11, 2.0, 0.4, 3600L),
            environmentMetrics = EnvironmentMetrics(22.0, 52.0, 1012.4),
            rawJson = "{}"
        )

        var currentMode = WorkspaceMode.MESH
        composeRule.setContent {
            var mode by remember { mutableStateOf(WorkspaceMode.MESH) }
            LEMeshTheme {
                Box(modifier = Modifier.size(width = 800.dp, height = 800.dp)) {
                    MeshRfWorkspaceScreen(
                        activeMode = mode,
                        onSwitchMode = {
                            mode = it
                            currentMode = it
                        },
                        meshState = NodeMapUiState(
                            allNodes = listOf(alphaNode, betaNode),
                            totalCount = 2,
                            selfNode = alphaNode,
                            selectedNode = betaNode
                        )
                    )
                }
            }
        }

        // Open selected node inspector from bottom-right menu, then tap Telemetry & GPS History
        composeRule.onNodeWithTag("nav_tab_tools").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tools_tile_settings").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("context_menu_inspect_node").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inspector_favorite_toggle").assertExists()
        composeRule.onNodeWithTag("inspector_telemetry_history_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals(WorkspaceMode.TELEMETRY, currentMode)
        composeRule.onNodeWithTag("telemetry_stats_screen").assertIsDisplayed()
        composeRule.onAllNodesWithText("Zulu Weather").onFirst().assertIsDisplayed()
        composeRule.onAllNodesWithText("ZULU").onFirst().assertIsDisplayed()
    }

    @Test
    fun migration_3_to_4_preservesDataAndFavoritesSurviveBleUpsertAndDbReopen(): Unit = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val dbName = "test_rf_planner_migration_v3_v4.db"
        app.deleteDatabase(dbName)

        // Create a v3 schema database lacking isFavorite to exercise ALTER TABLE migration path, plus existing data
        val dbFile = app.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()
        val sqlite = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        sqlite.execSQL(
            """
            CREATE TABLE planned_nodes (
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
                isConfigLocked INTEGER NOT NULL DEFAULT 0,
                rawJson TEXT NOT NULL
            )
            """.trimIndent()
        )
        sqlite.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_planned_nodes_nodeNum ON planned_nodes (nodeNum)")
        sqlite.execSQL(
            """
            CREATE TABLE telemetry_samples (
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
            CREATE TABLE gps_track_points (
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
                isVirtual, viaMqtt, isSelf, isEdited, maskLocationOnExport,
                overrideLocation, overrideTelemetry, overrideName, isConfigLocked, rawJson
            ) VALUES (
                '!00001234', 4660, 'Summit Relay', 'SUMM', 'ROUTER', 'RAK4631', 42.125, -80.085,
                0, 0, 0, 0, 0, 0, 0, 0, 1, '{}'
            )
            """.trimIndent()
        )
        sqlite.execSQL(
            "INSERT INTO telemetry_samples (nodeNum, timestampMs, temperatureCelsius, batteryLevel) VALUES (4660, 1750000000000, 15.0, 91)"
        )
        sqlite.version = 3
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
        val migratedNode = dao.getById("!00001234")!!
        assertEquals("Summit Relay", migratedNode.longName)
        assertTrue(migratedNode.isConfigLocked)
        assertFalse(migratedNode.isFavorite)
        assertEquals(1, migratedDb.telemetryHistoryDao().getTelemetrySamplesOnce(4660, 0L).size)

        // Toggle favorite via nodeNum and verify persistence + BLE live upsert protection
        assertTrue(dao.toggleNodeFavoriteByNum(4660))
        dao.upsertLiveNode(
            LiveTelemetryUpdate(
                nodeNum = 4660L,
                nodeId = "!00001234",
                longName = "Summit Relay BLE",
                shortName = "SUMM",
                role = "ROUTER",
                hwModel = "RAK4631",
                latitude = 42.13,
                longitude = -80.09,
                batteryLevel = 89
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
        assertTrue(persisted.isFavorite)
        assertTrue(persisted.isConfigLocked)
        assertEquals(89, persisted.batteryLevel)
        reopenedDb.close()
        app.deleteDatabase(dbName)
    }

    @Test
    fun telemetryFavorites_headerStarGroupedDropdownAndQuickSwitchStrip() {
        val initialNodes = listOf(
            MeshNode(
                num = 101L,
                id = "!00000065",
                longName = "Presque Isle Wx",
                shortName = "PIWX",
                hwModel = "RAK4631",
                role = "SENSOR",
                latitude = 42.16,
                longitude = -80.11,
                altitude = 185,
                hopsAway = 0,
                viaMqtt = false,
                isFavorite = false,
                isSelf = true,
                snr = 8.0,
                rssi = -80,
                lastHeard = 1_750_000_000L,
                deviceMetrics = DeviceMetrics(90, 4.15, 2.0, 0.4, 3600L),
                environmentMetrics = EnvironmentMetrics(20.0, 58.0, 1014.0), // 68.0°F
                rawJson = "{}"
            ),
            MeshNode(
                num = 202L,
                id = "!000000ca",
                longName = "Solar Relay",
                shortName = "SOLR",
                hwModel = "TBEAM",
                role = "ROUTER",
                latitude = 42.12,
                longitude = -80.08,
                altitude = 220,
                hopsAway = 1,
                viaMqtt = false,
                isFavorite = true,
                isSelf = false,
                snr = 5.0,
                rssi = -92,
                lastHeard = 1_750_000_000L,
                deviceMetrics = DeviceMetrics(76, 3.98, 1.0, 0.2, 1200L),
                environmentMetrics = null,
                rawJson = "{}"
            )
        )

        var switchNodeClicks = 0
        var toggledFavNode: Int? = null
        composeRule.setContent {
            var nodes by remember { mutableStateOf(initialNodes) }
            var selectedNum by remember { mutableStateOf(101) }
            val options = us.lemesh.nodedb.ui.buildTelemetryNodeOptions(nodes, emptyList())
            val samples = remember(selectedNum) {
                if (selectedNum == 202) {
                    listOf(
                        TelemetrySampleEntity(
                            nodeNum = 202,
                            timestampMs = 1_750_000_000_000L,
                            batteryLevel = 76,
                            voltage = 3.98f
                        )
                    )
                } else {
                    listOf(
                        TelemetrySampleEntity(
                            nodeNum = 101,
                            timestampMs = 1_750_000_000_000L,
                            temperatureCelsius = 20.0f,
                            batteryLevel = 90,
                            voltage = 4.15f
                        )
                    )
                }
            }
            LEMeshTheme {
                Box(modifier = Modifier.size(width = 411.dp, height = 840.dp)) {
                    NodeTelemetryStatsScreen(
                        nodeOptions = options,
                        selectedNodeNum = selectedNum,
                        timeframe = TelemetryTimeframe.D7,
                        samples = samples,
                        gpsPoints = emptyList(),
                        aggregateStats = TelemetryHistoryRepository.aggregateFromSingleSample(samples.first()),
                        isPinnedOnMainMap = false,
                        onSelectNodeNum = { selectedNum = it },
                        onSwitchNodeClick = {
                            switchNodeClicks++
                            selectedNum = 202
                        },
                        onSelectTimeframe = {},
                        onTogglePinToMainMap = {},
                        onExportCsv = {},
                        onExportJson = {},
                        onDeleteNodeHistory = {},
                        onClose = {},
                        onToggleNodeFavorite = { num ->
                            toggledFavNode = num
                            nodes = nodes.map { n ->
                                if (n.num?.toInt() == num) n.copy(isFavorite = !n.isFavorite) else n
                            }
                        }
                    )
                }
            }
        }

        // Pinned Node-Inspector-style header: identity card, favorite toggle, and Switch button (no legacy quick-switch strip)
        composeRule.onNodeWithTag("telemetry_selected_node_bar").assertIsDisplayed()
        composeRule.onNodeWithText("Presque Isle Wx").assertIsDisplayed()
        composeRule.onAllNodesWithText("68.0°F").onFirst().performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("telemetry_favorites_quick_strip").assertDoesNotExist()
        composeRule.onNodeWithTag("telemetry_header_favorite_toggle").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(101, toggledFavNode)
        composeRule.onNodeWithTag("telemetry_node_selector").assertDoesNotExist()

        // Tapping Switch opens the external directory selector and switches node cleanly
        composeRule.onNodeWithTag("telemetry_switch_node_button").performClick()
        composeRule.waitForIdle()
        assertEquals(1, switchNodeClicks)
        composeRule.onNodeWithText("Solar Relay").assertIsDisplayed()
        composeRule.onNodeWithText("76%").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun nodeInspectorAndWeatherOverview_starToggleSortsFavoritesToTop() {
        val nodeA = MeshNode(
            num = 101L,
            id = "!00000065",
            longName = "Presque Isle",
            shortName = "PIWX",
            hwModel = "RAK4631",
            role = "SENSOR",
            latitude = 42.16,
            longitude = -80.11,
            altitude = 185,
            hopsAway = 0,
            viaMqtt = false,
            isFavorite = false,
            isSelf = false,
            snr = 7.0,
            rssi = -81,
            lastHeard = 1_750_000_000L,
            deviceMetrics = null,
            environmentMetrics = null,
            rawJson = "{}"
        )
        var lastToggledFav: Pair<String, Boolean>? = null

        composeRule.setContent {
            var currentNode by remember { mutableStateOf(nodeA) }
            var rows by remember {
                mutableStateOf(
                    listOf(
                        NodeWeatherOverviewRow(
                            nodeNum = 101,
                            shortName = "PIWX",
                            longName = "Presque Isle",
                            latestTempCelsius = 10.0f,
                            latestHumidityPercent = 60f,
                            latestPressureHpa = 1012f,
                            pressureTrendDeltaHpa = 0f,
                            latestVoltage = 4.1f,
                            latestBatteryPercent = 90,
                            lastTelemetryTimestampMs = 1_750_000_000_000L,
                            isFavorite = false
                        ),
                        NodeWeatherOverviewRow(
                            nodeNum = 202,
                            shortName = "RIDG",
                            longName = "Ridge Tower",
                            latestTempCelsius = 18.0f,
                            latestHumidityPercent = 50f,
                            latestPressureHpa = 1015f,
                            pressureTrendDeltaHpa = 1f,
                            latestVoltage = 4.0f,
                            latestBatteryPercent = 82,
                            lastTelemetryTimestampMs = 1_749_999_900_000L,
                            isFavorite = false
                        )
                    )
                )
            }
            LEMeshTheme {
                Box(modifier = Modifier.size(width = 411.dp, height = 840.dp)) {
                    androidx.compose.foundation.layout.Column(
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    ) {
                        NodeInspectorContent(
                            node = currentNode,
                            selfNode = null,
                            onDismiss = {},
                            onAssignViewshedTx = {},
                            onAssignBridgeTx = {},
                            onAssignBridgeRx = {},
                            onEditNode = {},
                            onToggleNodeFavorite = { n, fav ->
                                lastToggledFav = n.id to fav
                                currentNode = n.copy(isFavorite = fav)
                            }
                        )
                        WeatherNetworkOverviewCard(
                            rows = rows,
                            selectedNodeNum = 101,
                            onSelectNodeNum = {},
                            onToggleNodeFavorite = { num ->
                                rows = rows.map { r ->
                                    if (r.nodeNum == num) r.copy(isFavorite = !r.isFavorite) else r
                                }
                            },
                            nowProvider = { 1_750_000_060_000L }
                        )
                    }
                }
            }
        }

        // Inspector star toggle triggers callback
        composeRule.onNodeWithTag("inspector_favorite_toggle").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("!00000065" to true, lastToggledFav)

        // Expand WeatherNetworkOverviewCard and star row 202 (older timestamp) -> sorts above 101
        composeRule.onNodeWithTag("weather_overview_expand_toggle").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("weather_overview_star_202").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("weather_overview_row_101").performScrollTo()
        val y202 = composeRule.onNodeWithTag("weather_overview_row_202").fetchSemanticsNode().positionInRoot.y
        val y101 = composeRule.onNodeWithTag("weather_overview_row_101").fetchSemanticsNode().positionInRoot.y
        assertTrue("Favorited row 202 should sort above non-favorited row 101", y202 < y101)
    }

    @Test
    fun timeUtils_formatsRelativeLastHeardAndComputesStatusColors() {
        val now = 1_750_000_000_000L

        assertEquals("Never heard", TimeUtils.formatLastHeard(0L, nowMs = now, compact = false))
        assertEquals("Never heard", TimeUtils.formatLastHeard(-10L, nowMs = now, compact = true))

        assertEquals("Last heard <1 min ago", TimeUtils.formatLastHeard(now - 35_000L, nowMs = now, compact = false))
        assertEquals("Last heard <1m ago", TimeUtils.formatLastHeard(now - 35_000L, nowMs = now, compact = true))

        assertEquals("Last heard 1 minute ago", TimeUtils.formatLastHeard(now - 60_000L, nowMs = now, compact = false))
        assertEquals("Last heard 1m ago", TimeUtils.formatLastHeard(now - 60_000L, nowMs = now, compact = true))

        assertEquals("Last heard 12 minutes ago", TimeUtils.formatLastHeard(now - 12L * 60_000L, nowMs = now, compact = false))
        assertEquals("Last heard 12m ago", TimeUtils.formatLastHeard(now - 12L * 60_000L, nowMs = now, compact = true))

        val twoHoursFive = now - (2L * 3_600_000L + 5L * 60_000L)
        assertEquals("Last heard 2h 5m ago", TimeUtils.formatLastHeard(twoHoursFive, nowMs = now, compact = false))
        assertEquals("Last heard 2h 5m ago", TimeUtils.formatLastHeard(twoHoursFive, nowMs = now, compact = true))

        val oneDayThree = now - (86_400_000L + 3L * 3_600_000L)
        assertEquals("Last heard 1d 3h ago", TimeUtils.formatLastHeard(oneDayThree, nowMs = now, compact = false))

        assertEquals(TimeUtils.STATUS_EMERALD, lastHeardStatusColor(now - 14L * 60_000L, nowMs = now))
        assertEquals(TimeUtils.STATUS_SLATE, lastHeardStatusColor(now - 15L * 60_000L, nowMs = now))
        assertEquals(TimeUtils.STATUS_SLATE, lastHeardStatusColor(now - 60L * 60_000L, nowMs = now))
        assertEquals(TimeUtils.STATUS_AMBER, lastHeardStatusColor(now - 61L * 60_000L, nowMs = now))
        assertEquals(TimeUtils.STATUS_AMBER, lastHeardStatusColor(0L, nowMs = now))
    }

    @Test
    fun repository_resolvesEffectiveLastHeardAcrossRoomSourcesBleAndReopen(): Unit = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val dbName = "test_effective_last_heard.db"
        app.deleteDatabase(dbName)

        val tBase = 1_750_000_000_000L
        val nodeNumLong = 0x99887766L
        val nodeNumInt = nodeNumLong.toInt()
        val peerNumLong = 0x11223344L
        val peerNumInt = peerNumLong.toInt()

        val db1 = Room.databaseBuilder(app, RfPlannerDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        val nodeDao1 = db1.plannedNodeDao()
        val histDao1 = db1.telemetryHistoryDao()
        val repo1 = TelemetryHistoryRepository(histDao1)

        nodeDao1.upsertEntities(
            listOf(
                PlannedNodeEntity(
                    id = "!99887766",
                    nodeNum = nodeNumLong,
                    longName = "Weather Tower",
                    shortName = "PIWX",
                    isFavorite = true,
                    lastHeardTimestampMs = tBase + 10_000L
                ),
                PlannedNodeEntity(
                    id = "!11223344",
                    nodeNum = peerNumLong,
                    longName = "Ridge Relay",
                    shortName = "RIDG",
                    isFavorite = true,
                    lastHeardTimestampMs = tBase + 5_000L
                )
            )
        )
        histDao1.insertTelemetrySample(
            TelemetrySampleEntity(
                nodeNum = nodeNumInt,
                timestampMs = tBase + 30_000L,
                temperatureCelsius = 20.0f
            )
        )
        histDao1.insertGpsTrackPoint(
            GpsTrackPointEntity(
                nodeNum = peerNumInt,
                timestampMs = tBase + 45_000L,
                latitude = 42.16,
                longitude = -80.11
            )
        )

        val persistedBeforeClose = repo1.observeLatestHeardTimestampsMs().first()
        assertEquals(tBase + 30_000L, persistedBeforeClose[nodeNumInt])
        assertEquals(tBase + 45_000L, persistedBeforeClose[peerNumInt])
        db1.close()

        // Reopen DB to verify persisted last-heard accuracy immediately on app restart
        val db2 = Room.databaseBuilder(app, RfPlannerDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        val repo2 = TelemetryHistoryRepository(db2.telemetryHistoryDao())
        val persistedAfterReopen = repo2.observeLatestHeardTimestampsMs().first()
        assertEquals(tBase + 30_000L, persistedAfterReopen[nodeNumInt])
        assertEquals(tBase + 45_000L, persistedAfterReopen[peerNumInt])

        // Verify MeshtasticBleRepository liveNodeLastHeardMs updates instantaneously on incoming FromRadio packet
        val bleRepo = MeshtasticBleRepository(context = null)
        val envPayload = Telemetry.ADAPTER.encode(
            Telemetry(
                time = ((tBase + 90_000L) / 1000L).toInt(),
                environment_metrics = ProtoEnvironmentMetrics(temperature = 21.0f)
            )
        )
        bleRepo.processIncomingFromRadioBytesForTest(
            bytes = FromRadio.ADAPTER.encode(
                FromRadio(
                    packet = MeshPacket(
                        from = nodeNumLong.toInt(),
                        rx_time = ((tBase + 90_000L) / 1000L).toInt(),
                        decoded = Data(portnum = PortNum.TELEMETRY_APP, payload = envPayload.toByteString())
                    )
                )
            ),
            nowMs = tBase + 90_000L
        )
        val liveBleMap = bleRepo.liveNodeLastHeardMs.value
        assertEquals(tBase + 90_000L, liveBleMap[nodeNumInt])

        // Effective resolver picks live BLE packet timestamp over older Room sample
        val resolved = TelemetryHistoryRepository.resolveEffectiveLastHeardMap(
            persistedMaxByNodeNum = persistedAfterReopen,
            allNodes = listOf(db2.plannedNodeDao().getById("!99887766")!!.toMeshNode()),
            bleState = BleSyncUiState(),
            bleLiveLastHeardMs = liveBleMap,
            packetFirehose = listOf(
                LivePacketEvent(
                    id = 1L,
                    timestampMs = tBase + 120_000L,
                    fromNodeNum = peerNumInt,
                    fromDisplayName = "RIDG",
                    toNodeNum = -1,
                    portNum = 1,
                    portName = "TEXT",
                    rxSnr = 7.0f,
                    rxRssi = -80,
                    hopStart = 3,
                    hopLimit = 3,
                    decodedSummary = "Ping",
                    isRoutingError = false,
                    routingErrorName = null,
                    rawHex = "",
                    rawBase64 = "",
                    wireFieldBreakdown = emptyList()
                )
            )
        )
        assertEquals(tBase + 90_000L, resolved[nodeNumInt])
        assertEquals(tBase + 120_000L, resolved[peerNumInt])

        db2.close()
        app.deleteDatabase(dbName)
    }

    @Test
    fun telemetryFavorites_displaysLiveLastHeardInPillsHeaderAndDropdownAndTicksEvery15Seconds() {
        val baseHeardMs = 1_750_000_000_000L
        // Start at 14m 45s after heard so advancing 15s ticks across 14m -> 15m boundary
        var fakeClockMs = baseHeardMs + 14L * 60_000L + 45_000L

        val favNode = MeshNode(
            num = 101L,
            id = "!00000065",
            longName = "Presque Isle Wx",
            shortName = "PIWX",
            hwModel = "RAK4631",
            role = "SENSOR",
            latitude = 42.16,
            longitude = -80.11,
            altitude = 185,
            hopsAway = 0,
            viaMqtt = false,
            isFavorite = true,
            isSelf = true,
            snr = 8.0,
            rssi = -80,
            lastHeard = baseHeardMs / 1000L,
            deviceMetrics = DeviceMetrics(90, 4.15, 2.0, 0.4, 3600L),
            environmentMetrics = EnvironmentMetrics(20.0, 58.0, 1014.0), // 68.0°F
            rawJson = "{}"
        )
        val staleFavNode = MeshNode(
            num = 202L,
            id = "!000000ca",
            longName = "Solar Relay",
            shortName = "SOLR",
            hwModel = "TBEAM",
            role = "ROUTER",
            latitude = 42.12,
            longitude = -80.08,
            altitude = 220,
            hopsAway = 1,
            viaMqtt = false,
            isFavorite = true,
            isSelf = false,
            snr = 5.0,
            rssi = -92,
            // 2 hours 5 minutes stale at fakeClockMs
            lastHeard = (fakeClockMs - (2L * 3_600_000L + 5L * 60_000L)) / 1000L,
            deviceMetrics = DeviceMetrics(76, 3.98, 1.0, 0.2, 1200L),
            environmentMetrics = null,
            rawJson = "{}"
        )
        val nonFavNode = MeshNode(
            num = 303L,
            id = "!0000012f",
            longName = "Harbor Node",
            shortName = "HARB",
            hwModel = "TBEAM",
            role = "CLIENT",
            latitude = 42.13,
            longitude = -80.09,
            altitude = 190,
            hopsAway = 1,
            viaMqtt = false,
            isFavorite = false,
            isSelf = false,
            snr = 6.0,
            rssi = -88,
            lastHeard = baseHeardMs / 1000L,
            deviceMetrics = null,
            environmentMetrics = null,
            rawJson = "{}"
        )

        val options = us.lemesh.nodedb.ui.buildTelemetryNodeOptions(
            nodes = listOf(favNode, staleFavNode, nonFavNode),
            recordedNodeNums = emptyList()
        )

        composeRule.setContent {
            var selectedNum by remember { mutableStateOf(101) }
            LEMeshTheme {
                Box(modifier = Modifier.size(width = 411.dp, height = 840.dp)) {
                    NodeTelemetryStatsScreen(
                        nodeOptions = options,
                        selectedNodeNum = selectedNum,
                        timeframe = TelemetryTimeframe.D7,
                        samples = emptyList(),
                        gpsPoints = emptyList(),
                        aggregateStats = null,
                        isPinnedOnMainMap = false,
                        onSelectNodeNum = { selectedNum = it },
                        onSelectTimeframe = {},
                        onTogglePinToMainMap = {},
                        onExportCsv = {},
                        onExportJson = {},
                        onDeleteNodeHistory = {},
                        onClose = {},
                        nowProvider = { fakeClockMs }
                    )
                }
            }
        }

        // 1. Selected Node Bar displays live compact last-heard timer and ticks every 15 seconds
        composeRule.onNodeWithTag("telemetry_selected_node_bar").assertIsDisplayed()
        composeRule.onNodeWithText("Last heard 14m ago").assertIsDisplayed()

        // 2. Switching via fallback dropdown shows 2h 5m ago for staleFavNode
        composeRule.onNodeWithTag("telemetry_switch_node_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("telemetry_switch_dropdown_item_202").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Last heard 2h 5m ago").assertIsDisplayed()

        // Switch back to node 101 and verify 15s automatic live tick updates 14m ago -> 15m ago
        composeRule.onNodeWithTag("telemetry_switch_node_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("telemetry_switch_dropdown_item_101").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Last heard 14m ago").assertIsDisplayed()

        fakeClockMs += 15_000L
        composeRule.mainClock.advanceTimeBy(15_000L)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Last heard 15m ago").assertIsDisplayed()
    }

    @Test
    fun latestFirstResolution_preservesLatestWhenTimeframeWindowEmpty_andFormatsMissingDash() {
        val now = 1_750_000_000_000L
        val liveNode = MeshNode(
            num = 55L,
            id = "!00000037",
            longName = "Summit Weather",
            shortName = "SUMM",
            snr = 7.5,
            lastHeard = (now - 120_000L) / 1000L,
            deviceMetrics = DeviceMetrics(
                batteryLevel = 92,
                voltage = 4.18,
                channelUtilization = 11.2,
                airUtilTx = 1.9
            ),
            environmentMetrics = EnvironmentMetrics(
                temperature = 25.0, // 77.0°F
                relativeHumidity = 48.0,
                barometricPressure = 1015.0
            ),
            rawJson = "{}"
        )

        val resolvedEmpty24h = TelemetryHistoryRepository.resolveNodeTelemetryUiState(
            nodeNum = 55,
            timeframe = TelemetryTimeframe.H24,
            activeMeshNode = liveNode,
            latestAllTimeSample = null,
            samples = emptyList(),
            aggregateStats = null
        )

        assertEquals(77.0f, resolvedEmpty24h.temperatureF.latestValue!!, 0.05f)
        assertEquals(null, resolvedEmpty24h.temperatureF.windowAvg)
        assertEquals(92.0f, resolvedEmpty24h.batteryPct.latestValue!!, 0.05f)
        assertEquals(null, resolvedEmpty24h.lux.latestValue)

        composeRule.setContent {
            LEMeshTheme {
                Box(modifier = Modifier.size(width = 900.dp, height = 1000.dp)) {
                    NodeTelemetryStatsScreen(
                        nodeOptions = listOf(
                            TelemetryNodeOption(
                                nodeNum = 55,
                                displayName = "Summit Weather",
                                shortName = "SUMM",
                                nodeIdHex = "!00000037"
                            )
                        ),
                        selectedNodeNum = 55,
                        timeframe = TelemetryTimeframe.H24,
                        samples = emptyList(),
                        gpsPoints = emptyList(),
                        aggregateStats = null,
                        telemetryUiState = resolvedEmpty24h,
                        activeMeshNode = liveNode,
                        isPinnedOnMainMap = false,
                        onSelectNodeNum = {},
                        onSelectTimeframe = {},
                        onTogglePinToMainMap = {},
                        onExportCsv = {},
                        onExportJson = {},
                        onDeleteNodeHistory = {},
                        onClose = {},
                        nowProvider = { now }
                    )
                }
            }
        }

        composeRule.onNodeWithTag("kpi_temp_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("77.0°F").performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithText("No samples in 24H").onFirst().performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("kpi_snr_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("kpi_pressure_card").performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithText("2m ago").onFirst().performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("kpi_lux_card").assertDoesNotExist()
    }

    @Test
    fun nodeInspectorContent_displaysAvgSubtextOnlyWhenMultipleSamplesExist() {
        val sampleNode = MeshNode(
            num = 0x11223344L,
            id = "!11223344",
            longName = "Presque Isle Node",
            shortName = "PRES",
            snr = 9.0,
            rssi = -76,
            lastHeard = 1_750_000_000L,
            deviceMetrics = DeviceMetrics(88, 4.12, 14.5, 3.1, 3600L),
            environmentMetrics = EnvironmentMetrics(temperature = 25.0, relativeHumidity = 52.0, barometricPressure = 1014.0),
            rawJson = "{}"
        )

        var averages by mutableStateOf<NodeMultiSampleAverages?>(
            NodeMultiSampleAverages(
                nodeNum = 0x11223344,
                sampleCount = 3,
                avgTempC = 20.0, // 68.0°F
                avgHumidity = 48.0,
                avgPressure = 1011.0,
                avgBattery = 82.0,
                avgVoltage = 4.05,
                avgChannelUtilPct = 11.2f,
                avgAirUtilTxPct = 2.4f,
                avgSnr = 7.5
            )
        )

        composeRule.setContent {
            LEMeshTheme {
                androidx.compose.foundation.layout.Column(
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    NodeInspectorContent(
                        node = sampleNode,
                        selfNode = sampleNode,
                        multiSampleAverages = averages
                    )
                }
            }
        }

        composeRule.onNodeWithText("77.0°F").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Avg 68.0°F").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Avg 82%").performScrollTo().assertIsDisplayed()

        averages = averages?.copy(sampleCount = 1)
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithText("Avg 68.0°F").fetchSemanticsNodes().size)
    }
}
