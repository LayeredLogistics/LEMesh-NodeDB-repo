package us.lemesh.nodedb

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.meshtastic.proto.Config
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config as RobolectricConfig
import us.lemesh.nodedb.data.BoardPowerPreset
import us.lemesh.nodedb.data.HardwarePowerDefaults
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.NodeTemplateEntity
import us.lemesh.nodedb.data.RadioProfileSnapshot
import us.lemesh.nodedb.data.RemoteAdminAuthMode
import us.lemesh.nodedb.data.RemoteAdminUiState
import us.lemesh.nodedb.data.RfPlannerDatabase
import us.lemesh.nodedb.ui.HybridNumericSliderRow
import us.lemesh.nodedb.ui.NodeEditorBottomSheet
import us.lemesh.nodedb.ui.NodeEditorDraft
import us.lemesh.nodedb.ui.NodeInspectorContent
import us.lemesh.nodedb.ui.RemoteAdminSheet
import us.lemesh.nodedb.ui.UnifiedNodeConfigBlock
import us.lemesh.nodedb.ui.UnifiedNodeConfigValues
import us.lemesh.nodedb.ui.quantizeAndClampNumericValue
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.HorizonTheme

@RunWith(RobolectricTestRunner::class)
@RobolectricConfig(sdk = [35])
class HardwarePresetsAndConfigUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun hardwarePowerDefaults_wattsMathAndBoardPeripheralPresets() {
        assertEquals("63 mW", HardwarePowerDefaults.formatWattsCompact(18.0))
        assertEquals("158 mW", HardwarePowerDefaults.formatWattsCompact(22.0))
        assertEquals("1.0 W", HardwarePowerDefaults.formatWattsCompact(30.0))
        assertEquals("3.2 W", HardwarePowerDefaults.formatWattsCompact(35.0))
        assertEquals("30 dBm \u2022 1.0 W", HardwarePowerDefaults.formatTxPowerWithWatts(30.0))
        assertEquals("18 dBm \u2022 63 mW", HardwarePowerDefaults.formatTxPowerWithWatts(10.0))
        assertEquals("35 dBm \u2022 3.2 W", HardwarePowerDefaults.formatTxPowerWithWatts(42.0))

        // Board preset base draw + peripheral toggles (+12 mA OLED, +22 mA GPS)
        assertEquals(10f, BoardPowerPreset.RAK4631.baseAvgDrawMa, 1e-4f)
        assertEquals(22f, BoardPowerPreset.RAK4631.computeAvgDrawMa(hasScreen = true, hasGps = false), 1e-4f)
        assertEquals(32f, BoardPowerPreset.RAK4631.computeAvgDrawMa(hasScreen = false, hasGps = true), 1e-4f)
        assertEquals(44f, BoardPowerPreset.RAK4631.computeAvgDrawMa(hasScreen = true, hasGps = true), 1e-4f)
        assertEquals(11f, BoardPowerPreset.HELTEC_T096.baseAvgDrawMa, 1e-4f)
        assertEquals(68f, BoardPowerPreset.HELTEC_V3.baseAvgDrawMa, 1e-4f)
        assertEquals(85f, BoardPowerPreset.HELTEC_V4.baseAvgDrawMa, 1e-4f)
        assertEquals(22f, BoardPowerPreset.RAK_1W.baseAvgDrawMa, 1e-4f)

        assertEquals(30f, BoardPowerPreset.RAK_1W.txPowerDbm, 1e-4f)
        assertEquals(28f, BoardPowerPreset.HELTEC_V4.txPowerDbm, 1e-4f)

        // Snap quantization respects step increments and range
        assertEquals(25f, quantizeAndClampNumericValue(23.7f, 0f..150f, 5f, isDecimal = false), 1e-4f)
        assertEquals(5.5f, quantizeAndClampNumericValue(5.38f, 0f..12f, 0.5f, isDecimal = true), 1e-4f)
    }

    @Test
    fun roomMigration10To11_createsNodeTemplatesTableAndCrudWorks() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val dbName = "migration_10_11_${System.nanoTime()}.db"
        app.deleteDatabase(dbName)

        val callback = object : SupportSQLiteOpenHelper.Callback(10) {
            override fun onCreate(db: SupportSQLiteDatabase) {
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
                    CREATE TABLE IF NOT EXISTS traceroute_records (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        packetId INTEGER NOT NULL,
                        timestampMs INTEGER NOT NULL,
                        requesterNodeNum INTEGER NOT NULL,
                        responderNodeNum INTEGER NOT NULL,
                        hasReturnPath INTEGER NOT NULL,
                        hopsJson TEXT NOT NULL,
                        sourceNodeNum INTEGER NOT NULL DEFAULT 0,
                        targetNodeNum INTEGER NOT NULL DEFAULT 0,
                        targetNodeName TEXT NOT NULL DEFAULT '',
                        targetShortName TEXT NOT NULL DEFAULT '',
                        forwardHopNodeNumsJson TEXT NOT NULL DEFAULT '[]',
                        forwardHopSnrsJson TEXT NOT NULL DEFAULT '[]',
                        returnHopNodeNumsJson TEXT NOT NULL DEFAULT '[]',
                        returnHopSnrsJson TEXT NOT NULL DEFAULT '[]',
                        roundTripMs INTEGER,
                        isComplete INTEGER NOT NULL DEFAULT 1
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
                    "INSERT INTO planned_nodes (id, nodeNum, longName, shortName, isVirtual, viaMqtt, isFavorite, isSelf, isEdited, maskLocationOnExport, overrideLocation, overrideTelemetry, overrideName, rawJson, isConfigLocked) VALUES ('!00000101', 257, 'Presque Isle', 'PRSQ', 0, 0, 1, 0, 0, 0, 0, 0, 0, '{}', 1)"
                )
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(app)
                .name(dbName)
                .callback(callback)
                .build()
        )
        helper.writableDatabase.close()
        helper.close()

        val db = Room.databaseBuilder(app, RfPlannerDatabase::class.java, dbName)
            .addMigrations(
                RfPlannerDatabase.MIGRATION_10_11,
                RfPlannerDatabase.MIGRATION_11_12,
                RfPlannerDatabase.MIGRATION_12_13,
                RfPlannerDatabase.MIGRATION_13_14,
                RfPlannerDatabase.MIGRATION_14_15
            )
            .allowMainThreadQueries()
            .build()
        try {
            val preserved = db.plannedNodeDao().getById("!00000101")
            assertEquals("Presque Isle", preserved?.longName)

            val templateDao = db.nodeTemplateDao()
            val insertedId = templateDao.insertTemplate(
                NodeTemplateEntity(
                    name = "1W Ridge Tower",
                    hwModel = BoardPowerPreset.RAK_1W.hwModelId,
                    mastHeightFeet = 60.0,
                    txPowerDbm = 30.0,
                    antennaGainDbi = 6.0,
                    cableLossDb = 1.0,
                    hasScreen = false,
                    hasGps = true,
                    batteryCapacityMah = 20000,
                    avgCurrentDrawMa = 93f,
                    solarPanelWatts = 20f
                )
            )
            assertTrue(insertedId > 0L)

            val all = templateDao.observeAllTemplates().first()
            assertEquals(1, all.size)
            assertEquals("1W Ridge Tower", all.first().name)
            assertTrue(all.first().hasGps)

            templateDao.deleteTemplateById(insertedId)
            assertTrue(templateDao.getAllTemplatesOnce().isEmpty())
        } finally {
            db.close()
            app.deleteDatabase(dbName)
        }
    }

    @Test
    @RobolectricConfig(qualifiers = "w412dp-h840dp")
    fun hybridNumericSliderRow_snapsStepsAndLocksParentScrollDuringDrag() {
        var value by mutableStateOf(22f)
        val dragEvents = mutableListOf<Boolean>()

        composeRule.setContent {
            HorizonTheme {
                Box(modifier = Modifier.size(width = 380.dp, height = 220.dp)) {
                    HybridNumericSliderRow(
                        label = "TX Power",
                        value = value,
                        valueRange = 18f..35f,
                        step = 1f,
                        unitSuffix = "dBm",
                        isDecimal = false,
                        accentColor = HorizonColors.Amber,
                        sliderTestTag = "test_tx_slider",
                        inputTestTag = "test_tx_input",
                        tickValues = HardwarePowerDefaults.TX_POWER_NOTCHES_DBM,
                        secondaryValueText = HardwarePowerDefaults.formatWattsCompact(value.toDouble()),
                        onDragStateChange = { dragEvents += it },
                        onValueChange = { value = it }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Drag across slider -> emits drag true then false, and updates quantized integer value
        composeRule.onNodeWithTag("test_tx_slider").performTouchInput {
            down(Offset(width * 0.25f, height / 2f))
            moveBy(Offset(width * 0.45f, 0f))
            up()
        }
        composeRule.waitForIdle()

        assertTrue("Expected drag start/end callbacks", dragEvents.contains(true))
        assertFalse("Expected drag to release on pointer up", dragEvents.last())
        assertTrue("Expected snapped value >= 22 dBm, got $value", value >= 22f)

        // Direct text entry enforces bounds & quantization
        composeRule.onNodeWithTag("test_tx_input").performTextReplacement("30")
        composeRule.onNodeWithTag("test_tx_input").performImeAction()
        composeRule.waitForIdle()
        assertEquals(30f, value, 1e-3f)
    }

    @Test
    @RobolectricConfig(qualifiers = "w412dp-h840dp")
    fun unifiedNodeConfigBlock_presetsPeripheralsTemplateSaveApplyDeleteAndLiveKpis() {
        var values by mutableStateOf(UnifiedNodeConfigValues())
        var templates by mutableStateOf(emptyList<NodeTemplateEntity>())
        var nextId = 1L

        composeRule.setContent {
            HorizonTheme {
                Box(
                    modifier = Modifier
                        .size(width = 412.dp, height = 840.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    UnifiedNodeConfigBlock(
                        values = values,
                        templates = templates,
                        groundElevationMeters = 200.0,
                        onValuesChange = { values = it },
                        onSaveTemplate = { tpl ->
                            templates = templates + tpl.copy(id = nextId++)
                        },
                        onDeleteTemplate = { id ->
                            templates = templates.filterNot { it.id == id }
                        }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Live BLE RF telemetry pill and 4-KPI readout strip are visible
        composeRule.onNodeWithTag("live_radio_rf_telemetry_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("unified_config_eirp_readout").assertIsDisplayed()
        composeRule.onNodeWithTag("unified_config_rf_output_readout").assertIsDisplayed()
        composeRule.onNodeWithTag("unified_config_draw_readout").assertIsDisplayed()
        composeRule.onNodeWithTag("unified_config_autonomy_readout").assertIsDisplayed()

        // Default RAK4631 = 10 mA
        composeRule.onNodeWithText("10 mA").performScrollTo().assertIsDisplayed()

        // Select RAK 1W board preset -> TX becomes 30 dBm (1.0 W), draw 22 mA
        composeRule.onNodeWithTag("board_preset_rak_1w").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(30.0, values.txPowerDbm, 1e-4)
        assertEquals(22f, values.avgCurrentDrawMa, 1e-4f)
        composeRule.onAllNodesWithText("1.0 W", substring = true).onLast().performScrollTo().assertIsDisplayed()

        // Toggle + Screen (+12 mA) & + GPS (+22 mA) -> 22 + 12 + 22 = 56 mA
        composeRule.onNodeWithTag("toggle_peripheral_screen").performScrollTo().performClick()
        composeRule.onNodeWithTag("toggle_peripheral_gps").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(values.hasScreen)
        assertTrue(values.hasGps)
        assertEquals(56f, values.avgCurrentDrawMa, 1e-4f)
        composeRule.onNodeWithText("56 mA").performScrollTo().assertIsDisplayed()

        // Save custom template via BookmarkAdd dialog
        composeRule.onNodeWithTag("save_node_template_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("save_node_template_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("save_node_template_name_input").performTextReplacement("Storm Tower")
        composeRule.onNodeWithTag("confirm_save_node_template_button").performClick()
        composeRule.waitForIdle()

        assertEquals(1, templates.size)
        val savedId = templates.first().id
        composeRule.onNodeWithTag("template_chip_$savedId").assertIsDisplayed()

        // Switch away to Heltec V3 (22 dBm), then re-apply saved template
        composeRule.onNodeWithTag("board_preset_heltec_v3").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(22.0, values.txPowerDbm, 1e-4)

        composeRule.onNodeWithTag("template_chip_$savedId").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(30.0, values.txPowerDbm, 1e-4)
        assertEquals(56f, values.avgCurrentDrawMa, 1e-4f)

        // Delete template via trailing icon
        composeRule.onNodeWithTag("delete_template_$savedId").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(templates.isEmpty())
    }

    @Test
    @RobolectricConfig(qualifiers = "w412dp-h840dp")
    fun nodeEditorBottomSheet_quickDropCollapsedMetadataAlwaysVisibleNotesAndUnifiedConfig() {
        var savedDraft by mutableStateOf<NodeEditorDraft?>(null)

        composeRule.setContent {
            HorizonTheme {
                NodeEditorBottomSheet(
                    initialDraft = NodeEditorDraft(
                        originalKey = null,
                        isCreatingNew = true,
                        isManual = true,
                        isEdited = false,
                        id = "!0000cafe",
                        num = 0x0000CAFE,
                        longName = "",
                        shortName = "",
                        latitudeText = "42.129200",
                        longitudeText = "-80.085100",
                        altitudeText = "",
                        hwModelText = "RAK4631",
                        roleText = "CLIENT",
                        hopsAwayText = "",
                        viaMqtt = false,
                        isFavorite = false,
                        isSelf = false,
                        snrText = "",
                        rssiText = "",
                        notesText = "",
                        customColorArgb = null
                    ),
                    onSave = { draft ->
                        savedDraft = draft
                        null
                    },
                    onPickOnMap = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Preset strip and antenna height input present, secondary metadata collapsed by default
        composeRule.onNodeWithTag("unified_preset_strip").assertIsDisplayed()
        composeRule.onNodeWithTag("editor_antenna_height_ft_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("editor_notes_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("editor_snr_input").assertDoesNotExist()

        // Expand advanced metadata reveals SNR/RSSI/elevation controls
        composeRule.onNodeWithTag("editor_advanced_metadata_toggle").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("editor_snr_input").performScrollTo().assertIsDisplayed()

        // Quick Drop fills defaults and invokes onSave immediately
        composeRule.onNodeWithTag("quick_drop_node_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(savedDraft != null)
        assertTrue(savedDraft!!.longName.isNotBlank())
        assertTrue(savedDraft!!.shortName.isNotBlank())
    }

    @Test
    @RobolectricConfig(qualifiers = "w412dp-h840dp")
    fun nodeInspectorContent_rfConfigUnlockBannerAndTwoStepOtaAdminActions() {
        val sampleNode = MeshNode(
            num = 0x12345678L,
            id = "!12345678",
            longName = "Harbor Relay",
            shortName = "HRBR",
            hwModel = "RAK4631",
            role = "ROUTER",
            latitude = 42.14,
            longitude = -80.10,
            altitude = 185,
            hopsAway = 1,
            viaMqtt = false,
            isFavorite = false,
            isSelf = false,
            snr = 5.5,
            rssi = -88,
            lastHeard = 1_750_000_000L,
            deviceMetrics = null,
            environmentMetrics = null,
            rawJson = "{}",
            isConfigLocked = true,
            antennaHeightFeet = 40.0,
            txPowerDbm = 22.0,
            antennaGainDbi = 3.0,
            cableLossDb = 0.5
        )

        var nodeState by mutableStateOf(sampleNode)
        var lastRfUpdate by mutableStateOf<UnifiedNodeConfigValues?>(null)
        var syncedNode by mutableStateOf<MeshNode?>(null)
        var adminState by mutableStateOf(
            RemoteAdminUiState(
                targetNodeNum = 0x12345678L,
                targetNodeName = "Harbor Relay",
                authMode = RemoteAdminAuthMode.PKI_DM,
                role = Config.DeviceConfig.Role.CLIENT,
                hopLimit = 3
            )
        )
        var appliedCount = 0
        var rebootCount = 0
        var openedProfilesQr = false

        composeRule.setContent {
            HorizonTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                ) {
                    NodeInspectorContent(
                        node = nodeState,
                        selfNode = null,
                        isBleConnected = true,
                        onToggleNodeConfigLock = { _, locked ->
                            nodeState = nodeState.copy(isConfigLocked = locked)
                        },
                        onUpdateNodeRfConfig = { _, cfg ->
                            lastRfUpdate = cfg
                        },
                        remoteAdminState = adminState,
                        onRequestRemoteAdminSync = { syncedNode = it },
                        onUpdateRemoteAdminDraft = { role, hop, tx, _, _ ->
                            adminState = adminState.copy(
                                role = role ?: adminState.role,
                                hopLimit = hop ?: adminState.hopLimit,
                                txPowerDbm = tx ?: adminState.txPowerDbm
                            )
                        },
                        onApplyRemoteAdminConfig = { appliedCount++ },
                        onRebootRemoteAdminNode = { _, _ -> rebootCount++ },
                        onOpenRemoteAdminProfilesQr = { openedProfilesQr = true }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Does NOT auto-sync remote admin while accordion is closed
        assertEquals(null, syncedNode)

        // Switch to RF & Admin tab while locked -> shows inline lock banner + Unlock button
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inspector_rf_locked_banner").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("inspector_apply_ota_button").let { /* ota still collapsed */ }
        composeRule.onNodeWithTag("inspector_unlock_inline_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertFalse(nodeState.isConfigLocked)

        // Now unlocked -> tapping RAK 1W preset triggers live onUpdateNodeRfConfig
        composeRule.onNodeWithTag("unified_preset_strip").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("unified_preset_strip")
            .performScrollToNode(hasTestTag("board_preset_rak_1w"))
        composeRule.onNodeWithTag("board_preset_rak_1w")
            .assertIsDisplayed()
            .assertIsEnabled()
            .performClick()
        composeRule.waitForIdle()
        assertEquals(30.0, lastRfUpdate?.txPowerDbm ?: 0.0, 1e-4)

        // Expand OTA Radio Admin accordion -> role, hop limit, apply, 2-step reboot, profiles QR
        composeRule.onNodeWithTag("inspector_ota_admin_accordion").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("inspector_ota_role_router").performScrollTo().performClick()
        composeRule.onNodeWithTag("inspector_ota_hop_plus").performScrollTo().performClick()
        composeRule.onNodeWithTag("inspector_ota_hop_plus").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(Config.DeviceConfig.Role.ROUTER, adminState.role)
        assertEquals(5, adminState.hopLimit)

        composeRule.onNodeWithTag("inspector_apply_ota_button").performScrollTo().assertIsEnabled().performClick()
        composeRule.waitForIdle()
        assertEquals(1, appliedCount)

        // Reboot requires 2-step confirmation
        composeRule.onNodeWithTag("inspector_reboot_node_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(0, rebootCount)
        composeRule.onNodeWithTag("inspector_confirm_reboot_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(1, rebootCount)

        composeRule.onNodeWithTag("inspector_open_profiles_qr_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(openedProfilesQr)
    }

    @Test
    @RobolectricConfig(qualifiers = "w412dp-h840dp")
    fun remoteAdminSheet_txPowerSliderShows18To35DbmWithWatts() {
        var adminState by mutableStateOf(
            RemoteAdminUiState(
                targetNodeNum = 101L,
                targetNodeName = "Ridge Node",
                authMode = RemoteAdminAuthMode.PKI_DM,
                txPowerDbm = 30
            )
        )

        composeRule.setContent {
            HorizonTheme {
                RemoteAdminSheet(
                    targetNode = null,
                    isBleConnected = true,
                    localProfileSnapshot = RadioProfileSnapshot(),
                    remoteAdminState = adminState,
                    savedProfiles = emptyList(),
                    computeProfileDiff = { emptyList() },
                    onUpdateRemoteDraft = { _, _, tx, _, _ ->
                        tx?.let { adminState = adminState.copy(txPowerDbm = it) }
                    },
                    onApplyRemoteConfig = {},
                    onRebootRemoteNode = {},
                    onSaveProfile = {},
                    onDeleteProfile = {},
                    onCloneProfile = { _, _ -> },
                    onImportChannelUrl = { _, _ -> },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("admin_tx_power_slider").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("1.0 W", substring = true).assertIsDisplayed()

        composeRule.onNodeWithTag("admin_tx_power_input").performScrollTo().performTextReplacement("35")
        composeRule.onNodeWithTag("admin_tx_power_input").performImeAction()
        composeRule.waitForIdle()
        assertEquals(35, adminState.txPowerDbm)
        composeRule.onNodeWithText("3.2 W", substring = true).assertIsDisplayed()
    }
}
