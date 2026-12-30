package us.lemesh.nodedb

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.meshtastic.proto.Data
import org.meshtastic.proto.DeviceMetrics as ProtoDeviceMetrics
import org.meshtastic.proto.FromRadio
import org.meshtastic.proto.MeshPacket
import org.meshtastic.proto.PortNum
import org.meshtastic.proto.Telemetry
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import us.lemesh.nodedb.data.BleSyncUiState
import us.lemesh.nodedb.data.CongestionTier
import us.lemesh.nodedb.data.DeviceMetrics
import us.lemesh.nodedb.data.LoraBenchConfig
import us.lemesh.nodedb.data.LoraBenchEngine
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.MeshtasticBleParser
import us.lemesh.nodedb.data.MeshtasticPhyProfile
import us.lemesh.nodedb.data.NodeChUtilPeakRow
import us.lemesh.nodedb.data.NodeMultiSampleAverages
import us.lemesh.nodedb.data.NodePersistenceRepository
import us.lemesh.nodedb.data.NodeWeatherOverviewRow
import us.lemesh.nodedb.data.ParsedFromRadioEvent
import us.lemesh.nodedb.data.PlannedNodeEntity
import us.lemesh.nodedb.data.RfPlannerDatabase
import us.lemesh.nodedb.data.SolarHardwareConfig
import us.lemesh.nodedb.data.TelemetryAggregateStats
import us.lemesh.nodedb.data.TelemetryHistoryRepository
import us.lemesh.nodedb.data.TelemetrySampleEntity
import us.lemesh.nodedb.data.TelemetryTimeframe
import us.lemesh.nodedb.ui.BridgeUiState
import us.lemesh.nodedb.ui.ChUtilHeatmapMath
import us.lemesh.nodedb.ui.ChUtilHeatmapMetric
import us.lemesh.nodedb.ui.ChUtilHeatmapTimeMode
import us.lemesh.nodedb.ui.MeshModeActions
import us.lemesh.nodedb.ui.MeshRfWorkspaceScreen
import us.lemesh.nodedb.ui.NodeDirectoryCard
import us.lemesh.nodedb.ui.NodeMapUiState
import us.lemesh.nodedb.ui.NodeTelemetryStatsScreen
import us.lemesh.nodedb.ui.TechLoraBenchCard
import us.lemesh.nodedb.ui.TechPowerSubView
import us.lemesh.nodedb.ui.TechRegionalChannelAdvisorCard
import us.lemesh.nodedb.ui.TelemetryNodeOption
import us.lemesh.nodedb.ui.ViewshedUiState
import us.lemesh.nodedb.ui.WeatherNetworkOverviewCard
import us.lemesh.nodedb.ui.WeatherSortColumn
import us.lemesh.nodedb.ui.sortWeatherOverviewRows
import us.lemesh.nodedb.ui.state.WorkspaceMode
import us.lemesh.nodedb.ui.theme.LEMeshTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ChUtilTelemetryPipelineTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun bleParser_clampsDeviceMetricsChUtilAndAirUtilTx_andFormatsFirehoseSummary() {
        val telemetry = Telemetry(
            time = 1_750_000_000,
            device_metrics = ProtoDeviceMetrics(
                battery_level = 84,
                voltage = 4.02f,
                channel_utilization = 142.5f,
                air_util_tx = 6.75f,
                uptime_seconds = 3_600
            )
        )
        val packet = MeshPacket(
            from = 0x11223344,
            rx_snr = 7.5f,
            rx_rssi = -88,
            decoded = Data(
                portnum = PortNum.TELEMETRY_APP,
                payload = telemetry.encode().toByteString()
            )
        )
        val diag = MeshtasticBleParser.parseFromRadioWithDiagnostics(
            FromRadio(id = 9, packet = packet).encode()
        )
        val event = diag.event as? ParsedFromRadioEvent.TelemetryBatchEvent
        assertNotNull(event)
        val update = event!!.updates.single()
        assertEquals(100.0, update.channelUtilization!!, 1e-4)
        assertEquals(6.75, update.airUtilTx!!, 1e-4)
        assertTrue(diag.packetEvent!!.decodedSummary.contains("ChUtil 100.0%"))
        assertTrue(diag.packetEvent!!.decodedSummary.contains("AirTX 6.8%"))
    }

    @Test
    fun migration5to6_preservesFavoriteAndSiteLock_andPersistsChUtilAnd1hPeaks() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val dbFile = app.getDatabasePath("chutil_migration_v5_v6_test.db")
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
                `isFavorite` INTEGER NOT NULL DEFAULT 0,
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
                `isConfigLocked` INTEGER NOT NULL DEFAULT 0,
                `batteryChemistry` TEXT NOT NULL DEFAULT 'LI_ION',
                `batteryNominalVoltage` REAL NOT NULL DEFAULT 3.7,
                `batteryCapacityMah` INTEGER NOT NULL DEFAULT 9600,
                `avgCurrentDrawMa` REAL NOT NULL DEFAULT 14.0,
                `solarPanelWatts` REAL NOT NULL DEFAULT 6.0,
                `panelTiltDegrees` INTEGER NOT NULL DEFAULT 60,
                `chargeControllerType` TEXT NOT NULL DEFAULT 'MPPT',
                `controllerEfficiencyPct` INTEGER NOT NULL DEFAULT 92,
                `winterHeaterWatts` REAL NOT NULL DEFAULT 0.0,
                `heaterDutyCyclePct` INTEGER NOT NULL DEFAULT 35,
                `winterDeratingPct` INTEGER NOT NULL DEFAULT 45,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        rawDb.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_planned_nodes_nodeNum` ON `planned_nodes` (`nodeNum`)")
        rawDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `telemetry_samples` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `nodeNum` INTEGER NOT NULL,
                `timestampMs` INTEGER NOT NULL,
                `batteryLevel` INTEGER,
                `voltage` REAL,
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
        rawDb.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_telemetry_samples_nodeNum_timestampMs` ON `telemetry_samples` (`nodeNum`, `timestampMs`)"
        )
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
        rawDb.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_gps_track_points_nodeNum_timestampMs` ON `gps_track_points` (`nodeNum`, `timestampMs`)"
        )
        rawDb.execSQL(
            """
            INSERT INTO `planned_nodes` (
                id, nodeNum, shortName, longName, viaMqtt, isSelf, isVirtual, isEdited,
                overrideLocation, overrideTelemetry, overrideName, maskLocationOnExport, rawJson,
                isConfigLocked, isFavorite
            ) VALUES ('!00000101', 257, 'ERIE', 'Erie Tower', 0, 0, 0, 0, 0, 0, 0, 0, '{}', 1, 1)
            """.trimIndent()
        )
        rawDb.version = 5
        rawDb.close()

        val roomDb = Room.databaseBuilder(app, RfPlannerDatabase::class.java, dbFile.name)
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
            var now = 2_000_000_000L
            val nodeRepo = NodePersistenceRepository(roomDb.plannedNodeDao(), app)
            val telemetryRepo = TelemetryHistoryRepository(roomDb.telemetryHistoryDao()) { now }

            // Upsert live telemetry update — must preserve isFavorite=true & isConfigLocked=true and store lastChUtilTimestampMs
            nodeRepo.upsertLiveUpdates(
                listOf(
                    us.lemesh.nodedb.data.LiveTelemetryUpdate(
                        nodeId = "!00000101",
                        nodeNum = 257L,
                        channelUtilization = 22.4,
                        airUtilTx = 4.9,
                        lastHeard = now / 1000L
                    )
                )
            )
            val savedEntity = roomDb.plannedNodeDao().getById("!00000101")!!
            assertTrue(savedEntity.isFavorite)
            assertTrue(savedEntity.isConfigLocked)
            assertEquals(22.4, savedEntity.channelUtilization!!, 1e-4)
            assertEquals(4.9, savedEntity.airUtilTx!!, 1e-4)
            assertNotNull(savedEntity.lastChUtilTimestampMs)

            // Record 2 samples within last 1h + 1 stale sample >1h ago
            roomDb.telemetryHistoryDao().insertTelemetrySample(
                TelemetrySampleEntity(
                    nodeNum = 257,
                    timestampMs = now - 7_200_000L, // 2h ago (excluded from 1h peak)
                    channelUtilization = 95.0f,
                    airUtilTx = 19.0f
                )
            )
            roomDb.telemetryHistoryDao().insertTelemetrySample(
                TelemetrySampleEntity(
                    nodeNum = 257,
                    timestampMs = now - 1_200_000L, // 20m ago
                    channelUtilization = 28.5f,
                    airUtilTx = 7.2f
                )
            )
            roomDb.telemetryHistoryDao().insertTelemetrySample(
                TelemetrySampleEntity(
                    nodeNum = 257,
                    timestampMs = now - 120_000L, // 2m ago
                    channelUtilization = 16.5f,
                    airUtilTx = 3.1f
                )
            )

            val peaks = telemetryRepo.getNodeChUtilPeaksLastHourOnce()
            assertEquals(28.5f, peaks[257]!!.maxChannelUtilPct!!, 0.01f)
            assertEquals(7.2f, peaks[257]!!.maxAirUtilTxPct!!, 0.01f)

            val stats = telemetryRepo.observeAggregateStats(257, TelemetryTimeframe.H24).first()!!
            assertEquals(16.5f, stats.minChannelUtilPct!!, 0.01f)
            assertEquals(95.0f, stats.maxChannelUtilPct!!, 0.01f)
            assertEquals(19.0f, stats.maxAirUtilTxPct!!, 0.01f)

            val overview = telemetryRepo.observeWeatherNetworkOverview().first()
            assertEquals(16.5f, overview.first { it.nodeNum == 257 }.latestChannelUtilPct!!, 0.01f)
            assertEquals(3.1f, overview.first { it.nodeNum == 257 }.latestAirUtilTxPct!!, 0.01f)
        } finally {
            roomDb.close()
            dbFile.delete()
        }
    }

    @Test
    fun chUtilHeatmapMath_freshnessDecayAndPeakResolution() {
        val now = 1_750_000_000_000L
        assertEquals(1.0f, ChUtilHeatmapMath.computeFreshnessWeight(5L * 60_000L), 1e-4f)
        assertEquals(1.0f, ChUtilHeatmapMath.computeFreshnessWeight(15L * 60_000L), 1e-4f)
        val midWeight = ChUtilHeatmapMath.computeFreshnessWeight((15L + 105L / 2L) * 60_000L)
        assertTrue(midWeight in 0.55f..0.65f)
        assertEquals(0.20f, ChUtilHeatmapMath.computeFreshnessWeight(3L * 3_600_000L), 1e-4f)
        assertEquals(0.0f, ChUtilHeatmapMath.computeFreshnessWeight(7L * 3_600_000L), 1e-4f)

        val node = MeshNode(
            id = "!00000111",
            num = 273L,
            shortName = "PK1",
            longName = "Peak Tower",
            latitude = 42.12,
            longitude = -80.08,
            deviceMetrics = DeviceMetrics(channelUtilization = 14.0, airUtilTx = 2.5),
            lastChUtilTimestampMs = now - 60_000L
        )
        val peaks = mapOf(
            273 to NodeChUtilPeakRow(
                nodeNum = 273,
                maxChannelUtilPct = 31.2f,
                maxAirUtilTxPct = 8.4f,
                latestTimestampMs = now - 900_000L
            )
        )
        val liveVal = ChUtilHeatmapMath.resolveNodeMetricValueAndTimestamp(
            node = node,
            metric = ChUtilHeatmapMetric.CH_UTIL,
            timeMode = ChUtilHeatmapTimeMode.LIVE,
            peaksLastHour = peaks,
            nowMs = now
        )
        assertEquals(14.0, liveVal!!.first, 1e-3)

        val peakVal = ChUtilHeatmapMath.resolveNodeMetricValueAndTimestamp(
            node = node,
            metric = ChUtilHeatmapMetric.CH_UTIL,
            timeMode = ChUtilHeatmapTimeMode.PEAK_1H,
            peaksLastHour = peaks,
            nowMs = now
        )
        assertEquals(31.2, peakVal!!.first, 1e-3)

        val staleNode = node.copy(lastChUtilTimestampMs = now - 8L * 3_600_000L)
        assertNull(
            ChUtilHeatmapMath.resolveNodeMetricValueAndTimestamp(
                node = staleNode,
                metric = ChUtilHeatmapMetric.CH_UTIL,
                timeMode = ChUtilHeatmapTimeMode.LIVE,
                peaksLastHour = emptyMap(),
                nowMs = now
            )
        )
    }

    @Test
    @Config(qualifiers = "w412dp-h840dp")
    fun meshMap_bottomDockChUtilToggle_rendersLegendPillAndSwitchesMetricAndTimeMode() {
        val sampleNode = MeshNode(
            id = "!00000001",
            num = 1L,
            shortName = "BASE",
            longName = "Erie Base",
            latitude = 42.1292,
            longitude = -80.0851,
            isSelf = true,
            deviceMetrics = DeviceMetrics(channelUtilization = 18.5, airUtilTx = 4.2)
        )
        var meshState by mutableStateOf(
            NodeMapUiState(
                hasLoadedFile = true,
                allNodes = listOf(sampleNode),
                selfNode = sampleNode,
                totalCount = 1,
                plottedGpsCount = 1,
                rfCount = 1
            )
        )
        composeRule.setContent {
            LEMeshTheme {
                Box(modifier = Modifier.size(width = 412.dp, height = 840.dp)) {
                    MeshRfWorkspaceScreen(
                        activeMode = WorkspaceMode.MESH,
                        meshState = meshState,
                        meshActions = MeshModeActions(
                            onToggleChUtilHeatmap = {
                                meshState = meshState.copy(isChUtilHeatmapEnabled = !meshState.isChUtilHeatmapEnabled)
                            },
                            onSelectChUtilHeatmapMetric = { m ->
                                meshState = meshState.copy(chUtilHeatmapMetric = m)
                            },
                            onSelectChUtilHeatmapTimeMode = { t ->
                                meshState = meshState.copy(chUtilHeatmapTimeMode = t)
                            }
                        )
                    )
                }
            }
        }

        composeRule.onNodeWithTag("unified_bottom_dock").assertDoesNotExist()
        composeRule.onNodeWithTag("map_control_layers").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("layers_popover_chutil_heatmap").assertIsDisplayed().performClick()
        assertTrue(meshState.isChUtilHeatmapEnabled)
        composeRule.onNodeWithTag("map_layers_active_dot", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("chutil_heatmap_legend_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("map_control_layers").performClick()
        composeRule.onNodeWithTag("chutil_legend_metric_airutil").performClick()
        assertEquals(ChUtilHeatmapMetric.AIR_UTIL_TX, meshState.chUtilHeatmapMetric)
        composeRule.onNodeWithTag("chutil_legend_time_peak1h").performClick()
        assertEquals(ChUtilHeatmapTimeMode.PEAK_1H, meshState.chUtilHeatmapTimeMode)
    }

    @Test
    @Config(qualifiers = "w800dp-h1400dp")
    fun telemetryScreen_displaysChUtilKpiCards_chart_andWeatherOverviewChUtilColumnSort() {
        val now = 1_750_000_000_000L
        val samples = listOf(
            TelemetrySampleEntity(
                id = 1L,
                nodeNum = 42,
                timestampMs = now - 600_000L,
                channelUtilization = 12.0f,
                airUtilTx = 2.0f,
                temperatureCelsius = 20.0f,
                voltage = 4.05f
            ),
            TelemetrySampleEntity(
                id = 2L,
                nodeNum = 42,
                timestampMs = now - 120_000L,
                channelUtilization = 26.8f,
                airUtilTx = 6.4f,
                temperatureCelsius = 21.0f,
                voltage = 4.02f
            )
        )
        val aggregate = TelemetryAggregateStats(
            sampleCount = 2,
            avgTempC = 20.5,
            minTempC = 20.0,
            maxTempC = 21.0,
            avgHumidity = null,
            minHumidity = null,
            maxHumidity = null,
            avgPressure = null,
            minPressure = null,
            maxPressure = null,
            avgLux = null,
            minLux = null,
            maxLux = null,
            avgVoltage = 4.035,
            minVoltage = 4.02,
            maxVoltage = 4.05,
            avgBattery = 88.0,
            minBattery = 86,
            maxBattery = 90,
            avgSnr = 7.0,
            minSnr = 6.5,
            maxSnr = 7.5,
            avgChannelUtilPct = 19.4f,
            minChannelUtilPct = 12.0f,
            maxChannelUtilPct = 26.8f,
            avgAirUtilTxPct = 4.2f,
            maxAirUtilTxPct = 6.4f
        )
        val overviewRows = listOf(
            NodeWeatherOverviewRow(
                nodeNum = 42,
                shortName = "N42",
                longName = "Low Load Site",
                latestTempCelsius = 20.0f,
                latestHumidityPercent = 50f,
                latestPressureHpa = 1013f,
                pressureTrendDeltaHpa = 0.1f,
                latestVoltage = 4.02f,
                latestBatteryPercent = 88,
                lastTelemetryTimestampMs = now,
                latestChannelUtilPct = 9.5f,
                latestAirUtilTxPct = 1.8f
            ),
            NodeWeatherOverviewRow(
                nodeNum = 99,
                shortName = "N99",
                longName = "Busy Router",
                latestTempCelsius = 19.0f,
                latestHumidityPercent = 52f,
                latestPressureHpa = 1012f,
                pressureTrendDeltaHpa = -0.5f,
                latestVoltage = 3.98f,
                latestBatteryPercent = 84,
                lastTelemetryTimestampMs = now - 60_000L,
                latestChannelUtilPct = 31.4f,
                latestAirUtilTxPct = 7.9f
            )
        )

        val sortedDesc = sortWeatherOverviewRows(overviewRows, WeatherSortColumn.CH_UTIL, ascending = false)
        assertEquals(99, sortedDesc.first().nodeNum)

        composeRule.setContent {
            LEMeshTheme {
                Column(modifier = Modifier.size(width = 800.dp, height = 1400.dp)) {
                    NodeTelemetryStatsScreen(
                        nodeOptions = listOf(
                            TelemetryNodeOption(
                                nodeNum = 42,
                                displayName = "Low Load Site",
                                shortName = "N42",
                                nodeIdHex = "!0000002a"
                            )
                        ),
                        selectedNodeNum = 42,
                        timeframe = TelemetryTimeframe.H24,
                        samples = samples,
                        gpsPoints = emptyList(),
                        aggregateStats = aggregate,
                        isPinnedOnMainMap = false,
                        baseLayer = us.lemesh.nodedb.ui.MapBaseLayer.DARK_MATTER,
                        onSelectNodeNum = {},
                        onSelectTimeframe = {},
                        onTogglePinToMainMap = {},
                        weatherOverviewRows = overviewRows,
                        onExportCsv = {},
                        onExportJson = {},
                        onDeleteNodeHistory = {},
                        onClose = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("kpi_chutil_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("26.8%").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Avg 19.4% • 12.0–26.8%").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("kpi_airutil_tx_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("6.4%").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Avg 4.2% • 2.0–6.4%").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("telemetry_tab_charts").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chart_ch_util_pct").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("chart_ch_util_airtx_toggle").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("telemetry_tab_live").performClick()
        composeRule.waitForIdle()

        // Expand bottom Weather Network Overview and verify ChUtil column & sorting header
        composeRule.onNodeWithTag("weather_overview_expand_toggle").performScrollTo().performClick()
        composeRule.onNodeWithTag("weather_overview_metric_scroll").performScrollTo()
        composeRule.onNodeWithTag("weather_sort_chutil").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithText("31.4%").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun techChannelAdvisor_evaluatesCongestionTiers_andAppliesMediumFastToBench() {
        val now = 1_750_000_000_000L
        val saturatedNodes = listOf(
            MeshNode(
                id = "!00000010",
                num = 16L,
                shortName = "RTR1",
                longName = "Ridge Router",
                deviceMetrics = DeviceMetrics(channelUtilization = 32.5, airUtilTx = 8.4),
                lastChUtilTimestampMs = now - 120_000L
            ),
            MeshNode(
                id = "!00000011",
                num = 17L,
                shortName = "RTR2",
                longName = "Harbor Relay",
                deviceMetrics = DeviceMetrics(channelUtilization = 27.0, airUtilTx = 5.1),
                lastChUtilTimestampMs = now - 240_000L
            )
        )

        val initialBench = LoraBenchConfig(
            spreadingFactor = 11,
            bandwidthHz = 250_000.0,
            activePhyProfile = MeshtasticPhyProfile.LONG_FAST
        )
        val eval = LoraBenchEngine.evaluateRegionalChannelLoad(
            allNodes = saturatedNodes,
            benchResult = LoraBenchEngine.evaluate(initialBench),
            bleSyncState = BleSyncUiState(),
            nowMs = now
        )
        assertEquals(CongestionTier.SATURATED, eval.congestionTier)
        assertEquals(2, eval.reportingNodeCountLastHour)
        assertEquals(2, eval.highLoadRouterCount)
        assertTrue(eval.shouldSuggestMediumFast)

        var currentConfig by mutableStateOf(initialBench)
        composeRule.setContent {
            LEMeshTheme {
                Column(
                    modifier = Modifier
                        .size(width = 412.dp, height = 1400.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    TechLoraBenchCard(
                        config = currentConfig,
                        packVoltage = 3.7,
                        viewshedState = ViewshedUiState(),
                        bridgeState = BridgeUiState(),
                        onConfigChange = { currentConfig = it },
                        onShowMessage = {}
                    )
                    TechRegionalChannelAdvisorCard(
                        allNodes = saturatedNodes,
                        loraBenchConfig = currentConfig,
                        packVoltage = 3.7,
                        bleSyncState = BleSyncUiState(),
                        nowProvider = { now },
                        onApplyMediumFastProfile = {
                            currentConfig = currentConfig.applyPhyProfile(MeshtasticPhyProfile.MEDIUM_FAST)
                        }
                    )
                }
            }
        }

        composeRule.onNodeWithTag("tech_regional_channel_advisor_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("tech_chutil_tier_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("tech_chutil_advisory_note").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("tech_chutil_apply_medium_fast_button").assertDoesNotExist()
    }

    @Test
    fun techPowerAndAdvisorAndDirectoryCard_displayLatestPrimaryAndAverageSecondary() {
        val now = 1_750_000_000_000L
        val node = MeshNode(
            id = "!00000010",
            num = 16L,
            shortName = "RTR1",
            longName = "Ridge Router",
            snr = 8.5,
            rssi = -76,
            lastHeard = (now - 180_000L) / 1000L,
            deviceMetrics = DeviceMetrics(
                batteryLevel = 88,
                voltage = 4.15,
                channelUtilization = 24.5,
                airUtilTx = 4.2,
                uptimeSeconds = 7200L
            ),
            lastChUtilTimestampMs = now - 180_000L,
            rawJson = "{}"
        )
        val latestSample = TelemetrySampleEntity(
            nodeNum = 16,
            timestampMs = now - 180_000L,
            batteryLevel = 88,
            voltage = 4.15f,
            envVoltage = 12.40f,
            envCurrent = 145.0f
        )
        val avg24h = NodeMultiSampleAverages(
            nodeNum = 16,
            sampleCount = 6,
            avgBattery = 84.0,
            avgVoltage = 4.05,
            avgChannelUtilPct = 18.2f,
            avgAirUtilTxPct = 3.1f,
            avgSnr = 7.0,
            avgEnvVoltage = 12.10,
            avgEnvCurrentMa = 120.0
        )

        var cardAverages by mutableStateOf<NodeMultiSampleAverages?>(avg24h)
        composeRule.setContent {
            LEMeshTheme {
                Column(
                    modifier = Modifier
                        .size(width = 412.dp, height = 1600.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    TechPowerSubView(
                        config = SolarHardwareConfig.DEFAULT_SANDBOX,
                        result = us.lemesh.nodedb.data.SolarAutonomyEngine.evaluate(SolarHardwareConfig.DEFAULT_SANDBOX, 42.1),
                        selectedNode = node,
                        latestMeasuredSample = latestSample,
                        isLocked = false,
                        isWide = false,
                        drawerExpanded = false,
                        onToggleDrawerExpanded = {},
                        onConfigChange = {},
                        modifier = Modifier.height(760.dp),
                        measured24hAverages = avg24h,
                        nowProvider = { now }
                    )
                    TechRegionalChannelAdvisorCard(
                        allNodes = listOf(node),
                        loraBenchConfig = LoraBenchConfig(),
                        packVoltage = 4.15,
                        bleSyncState = BleSyncUiState(),
                        node1hAveragesByNum = mapOf(16 to avg24h),
                        nowProvider = { now },
                        onApplyMediumFastProfile = {}
                    )
                    NodeDirectoryCard(
                        node = node,
                        effectiveLastHeardMs = now - 180_000L,
                        referenceOrigin = null,
                        onToggleFavorite = { _, _ -> },
                        onMapClick = {},
                        onSetTxClick = {},
                        onSetRxClick = {},
                        onLockedActionTap = {},
                        onDmClick = {},
                        onStatsClick = {},
                        nowMsOverride = now,
                        multiSampleAverages = cardAverages
                    )
                }
            }
        }

        composeRule.onNodeWithTag("tech_measured_telemetry_row").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("tech_measured_freshness_badge").assertIsDisplayed()
        composeRule.onNodeWithText("3m ago").assertIsDisplayed()
        composeRule.onNodeWithText("LATEST NETWORK CHUTIL").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("directory_card_dev_avg_${node.stableKey}", useUnmergedTree = true).performScrollTo().assertIsDisplayed()

        cardAverages = avg24h.copy(sampleCount = 1)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("directory_card_dev_avg_${node.stableKey}", useUnmergedTree = true).assertDoesNotExist()
    }
}
