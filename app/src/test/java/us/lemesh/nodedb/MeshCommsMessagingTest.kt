package us.lemesh.nodedb

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okio.ByteString.Companion.encodeUtf8
import okio.ByteString.Companion.toByteString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.meshtastic.proto.Channel
import org.meshtastic.proto.ChannelSettings
import org.meshtastic.proto.Config as ProtoConfig
import org.meshtastic.proto.Data
import org.meshtastic.proto.FromRadio
import org.meshtastic.proto.MeshPacket
import org.meshtastic.proto.PortNum
import org.meshtastic.proto.Routing
import org.meshtastic.proto.ToRadio
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import us.lemesh.nodedb.data.BleConnectionStatus
import us.lemesh.nodedb.data.BleSyncUiState
import us.lemesh.nodedb.data.LivePacketEvent
import us.lemesh.nodedb.data.LiveSyncStatus
import us.lemesh.nodedb.data.LiveSyncUiState
import us.lemesh.nodedb.data.LiveTravelTelemetry
import us.lemesh.nodedb.data.MeshChannelConfig
import us.lemesh.nodedb.data.MeshCommsRepository
import us.lemesh.nodedb.data.MeshMessageEntity
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.MeshUnreadBadgeState
import us.lemesh.nodedb.data.MeshtasticBleParser
import us.lemesh.nodedb.data.MeshtasticBleRepository
import us.lemesh.nodedb.data.RfPlannerDatabase
import us.lemesh.nodedb.ui.CommsThreadTab
import us.lemesh.nodedb.ui.LiveNodeTickerBar
import us.lemesh.nodedb.ui.MeshCommsSheetContent
import us.lemesh.nodedb.ui.NodeInspectorContent
import us.lemesh.nodedb.ui.UnifiedHorizonTopCard
import us.lemesh.nodedb.ui.buildTickerMarqueeText
import us.lemesh.nodedb.ui.theme.LEMeshTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MeshCommsMessagingTest {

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
        num: Long,
        id: String,
        longName: String,
        shortName: String,
        isSelf: Boolean = false,
        isFavorite: Boolean = false
    ): MeshNode = MeshNode(
        num = num,
        id = id,
        longName = longName,
        shortName = shortName,
        hwModel = "TBEAM",
        role = "CLIENT",
        latitude = 42.1292,
        longitude = -80.0851,
        altitude = 240,
        hopsAway = if (isSelf) 0 else 1,
        viaMqtt = false,
        isFavorite = isFavorite,
        isSelf = isSelf,
        snr = 6.5,
        rssi = -84,
        lastHeard = 1_750_000_000L,
        rawJson = "{}"
    )

    @Test
    fun parserAndChannelTable_ingestChannelsModemPresetTextAndRoutingReceipts() {
        val bleRepo = MeshtasticBleRepository(context = null)

        // 1. LoRa config sets MediumFast + hopLimit 5
        val loraFrame = FromRadio.ADAPTER.encode(
            FromRadio(
                config = ProtoConfig(
                    lora = ProtoConfig.LoRaConfig(
                        use_preset = true,
                        modem_preset = ProtoConfig.LoRaConfig.ModemPreset.MEDIUM_FAST,
                        hop_limit = 5
                    )
                )
            )
        )
        bleRepo.processIncomingFromRadioBytesForTest(loraFrame, nowMs = 1_000L)

        // 2. Primary slot 0 (blank name inherits MediumFast), Secondary slot 1 ("FieldOps"), Disabled slot 2 filtered out
        val ch0Frame = FromRadio.ADAPTER.encode(
            FromRadio(
                channel = Channel(
                    index = 0,
                    role = Channel.Role.PRIMARY,
                    settings = ChannelSettings(name = "")
                )
            )
        )
        val ch1Frame = FromRadio.ADAPTER.encode(
            FromRadio(
                channel = Channel(
                    index = 1,
                    role = Channel.Role.SECONDARY,
                    settings = ChannelSettings(name = "FieldOps")
                )
            )
        )
        val ch2Frame = FromRadio.ADAPTER.encode(
            FromRadio(
                channel = Channel(
                    index = 2,
                    role = Channel.Role.DISABLED,
                    settings = ChannelSettings(name = "DisabledSlot")
                )
            )
        )
        bleRepo.processIncomingFromRadioBytesForTest(ch0Frame, nowMs = 1_100L)
        bleRepo.processIncomingFromRadioBytesForTest(ch1Frame, nowMs = 1_200L)
        bleRepo.processIncomingFromRadioBytesForTest(ch2Frame, nowMs = 1_300L)

        val channels = bleRepo.channels.value
        assertEquals(2, channels.size)
        assertEquals(0, channels[0].index)
        assertEquals("MediumFast", channels[0].name)
        assertEquals("PRIMARY", channels[0].role)
        assertEquals(1, channels[1].index)
        assertEquals("FieldOps", channels[1].name)
        assertEquals("SECONDARY", channels[1].role)

        // 3. Outgoing TEXT_MESSAGE_APP encoding & UTF-8 boundary checks
        val encodedBytes = MeshtasticBleParser.buildTextMessagePacket(
            text = "Summit copy?",
            recipientNodeNum = 0x11223344L,
            channelIndex = 1,
            packetId = 77_001,
            hopLimit = 4
        )
        val toRadio = ToRadio.ADAPTER.decode(encodedBytes)
        val meshPkt = toRadio.packet!!
        assertEquals(0x11223344, meshPkt.to)
        assertEquals(1, meshPkt.channel)
        assertEquals(77_001, meshPkt.id)
        assertEquals(4, meshPkt.hop_limit)
        assertTrue(meshPkt.want_ack)
        assertEquals(PortNum.TEXT_MESSAGE_APP, meshPkt.decoded?.portnum)
        assertEquals("Summit copy?", meshPkt.decoded?.payload?.utf8())

        try {
            MeshtasticBleParser.buildTextMessagePacket("")
            fail("Expected IllegalArgumentException for empty text")
        } catch (_: IllegalArgumentException) {
        }

        val oversized = "A".repeat(229)
        try {
            MeshtasticBleParser.buildTextMessagePacket(oversized)
            fail("Expected IllegalArgumentException for >228 UTF-8 bytes")
        } catch (_: IllegalArgumentException) {
        }

        val emojiHeavy = "📡".repeat(70) // 4 bytes * 70 = 280 bytes
        val trimmed = MeshMessageEntity.trimToUtf8Limit(emojiHeavy)
        assertEquals(228, MeshMessageEntity.utf8ByteCount(trimmed))
        assertEquals(57, trimmed.codePointCount(0, trimmed.length))

        // 4. Incoming text message + ROUTING_APP receipts
        val incomingText = MeshtasticBleParser.decodeIncomingTextMessage(
            MeshPacket(
                from = 0x22334455,
                to = -1,
                channel = 1,
                id = 88_123,
                hop_start = 5,
                hop_limit = 3,
                rx_snr = 7.25f,
                rx_rssi = -83,
                rx_time = 1_750_000_050,
                decoded = Data(
                    portnum = PortNum.TEXT_MESSAGE_APP,
                    payload = "Loud and clear".encodeUtf8()
                )
            ),
            nowMs = 1_750_000_050_000L
        )
        assertNotNull(incomingText)
        assertEquals(88_123L, incomingText!!.packetId)
        assertEquals(0x22334455L, incomingText.senderNodeNum)
        assertEquals(MeshMessageEntity.BROADCAST_NODE_NUM, incomingText.recipientNodeNum)
        assertEquals(1, incomingText.channelIndex)
        assertEquals("Loud and clear", incomingText.text)
        assertEquals(2, incomingText.hopsUsed)
        assertEquals(7.25f, incomingText.rxSnr!!, 1e-3f)
        assertEquals(-83, incomingText.rxRssi)

        val ackReceipt = MeshtasticBleParser.decodeRoutingReceipt(
            MeshPacket(
                from = 0x11223344,
                hop_start = 4,
                hop_limit = 3,
                rx_snr = 5.5f,
                rx_rssi = -90,
                decoded = Data(
                    portnum = PortNum.ROUTING_APP,
                    request_id = 77_001,
                    payload = Routing.ADAPTER.encode(
                        Routing(error_reason = Routing.Error.NONE)
                    ).toByteString()
                )
            )
        )
        assertNotNull(ackReceipt)
        assertTrue(ackReceipt!!.isNoneError)
        assertEquals("NONE", ackReceipt.errorReason)
        assertEquals(77_001L, ackReceipt.requestId)
        assertEquals(1, ackReceipt.hopsUsed)

        val errReceipt = MeshtasticBleParser.decodeRoutingReceipt(
            MeshPacket(
                from = 0x99887766.toInt(),
                decoded = Data(
                    portnum = PortNum.ROUTING_APP,
                    request_id = 77_002,
                    payload = Routing.ADAPTER.encode(
                        Routing(error_reason = Routing.Error.MAX_RETRANSMIT)
                    ).toByteString()
                )
            )
        )
        assertNotNull(errReceipt)
        assertFalse(errReceipt!!.isNoneError)
        assertEquals("MAX_RETRANSMIT", errReceipt.errorReason)
    }

    @Test
    fun roomMigration7To8_preservesAllExistingTablesAndSupportsMeshMessageDao(): Unit = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val dbName = "comms_migration_v7_to_v8_test.db"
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
            INSERT INTO `planned_nodes` (
                id, nodeNum, longName, shortName, isVirtual, viaMqtt, isFavorite, isSelf, isEdited,
                maskLocationOnExport, overrideLocation, overrideTelemetry, overrideName, rawJson,
                isConfigLocked, batteryChemistry, batteryNominalVoltage, batteryCapacityMah,
                avgCurrentDrawMa, solarPanelWatts, panelTiltDegrees, chargeControllerType,
                controllerEfficiencyPct, winterHeaterWatts, heaterDutyCyclePct, winterDeratingPct,
                lastChUtilTimestampMs
            ) VALUES (
                '!11223344', 287454020, 'Ridge Relay', 'RIDG', 0, 0, 1, 0, 0,
                0, 0, 0, 0, '{}',
                0, 'LI_ION', 3.7, 9600, 14.0, 6.0, 60, 'MPPT', 92, 0.0, 35, 45, 0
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
                `rxSnr` REAL,
                `rxRssi` INTEGER,
                `fromNodeName` TEXT,
                `elapsedSinceLastPacketMs` INTEGER
            )
            """.trimIndent()
        )
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_gps_track_points_nodeNum_timestampMs` ON `gps_track_points` (`nodeNum`, `timestampMs`)")
        rawDb.execSQL(
            "INSERT INTO `gps_track_points` (nodeNum, timestampMs, latitude, longitude, altitudeMeters, rxSnr, rxRssi, fromNodeName, elapsedSinceLastPacketMs) VALUES (287454020, 1750000000000, 42.12, -80.08, 250, 7.5, -81, 'RIDG', 1000)"
        )
        rawDb.version = 7
        rawDb.close()

        val db = Room.databaseBuilder(app, RfPlannerDatabase::class.java, dbName)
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
            val preservedNode = db.plannedNodeDao().getById("!11223344")
            assertNotNull(preservedNode)
            assertEquals("RIDG", preservedNode!!.shortName)
            assertEquals(1, db.telemetryHistoryDao().getGpsTrackPointsOnce(287454020, 0L).size)

            val msgDao = db.meshMessageDao()
            val dmKey = MeshMessageEntity.dmConversationKey(0x11223344L)
            msgDao.insertMessage(
                MeshMessageEntity(
                    packetId = 5001L,
                    conversationKey = dmKey,
                    channelIndex = 0,
                    senderNodeNum = 0x11223344L,
                    recipientNodeNum = 0x00000100L,
                    isOutgoing = false,
                    body = "Test inbound DM",
                    timestampMs = 1_750_000_100_000L,
                    deliveryStatus = MeshMessageEntity.STATUS_RECEIVED,
                    rxSnr = 8.0f,
                    rxRssi = -79,
                    hopsUsed = 0,
                    isRead = false
                )
            )
            val unread = msgDao.observeMessagesForConversation(dmKey).first()
            assertEquals(1, unread.size)
            assertFalse(unread.first().isRead)

            msgDao.markConversationRead(dmKey)
            val readMsgs = msgDao.observeMessagesForConversation(dmKey).first()
            assertTrue(readMsgs.first().isRead)

            msgDao.clearConversation(dmKey)
            assertTrue(msgDao.observeMessagesForConversation(dmKey).first().isEmpty())
        } finally {
            db.close()
            app.deleteDatabase(dbName)
        }
    }

    @Test
    fun meshCommsRepository_tracksReceiptsDedupAndAckTimeout(): Unit = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(app, RfPlannerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val bleRepo = MeshtasticBleRepository(context = null)
        val sentPayloads = mutableListOf<ByteArray>()
        bleRepo.testToRadioSender = { bytes ->
            sentPayloads += bytes
            true
        }
        bleRepo.processIncomingFromRadioBytesForTest(
            FromRadio.ADAPTER.encode(
                FromRadio(
                    my_info = org.meshtastic.proto.MyNodeInfo(my_node_num = 0x00000100)
                )
            ),
            nowMs = 1_000L
        )

        var nowClockMs = 1_750_000_000_000L
        val commsRepo = MeshCommsRepository(
            dao = db.meshMessageDao(),
            bleRepository = bleRepo,
            scope = scope,
            clockMs = { nowClockMs },
            ackTimeoutMs = 150L
        )

        try {
            // 1. Send DM -> starts SENDING -> RELAYED on intermediate relay ACK -> ACKED on peer ACK
            val peerNum = 0x22334455L
            val dmKey = MeshMessageEntity.dmConversationKey(peerNum)
            val packetId1 = commsRepo.sendTextMessage(
                text = "Link check?",
                recipientNodeNum = peerNum,
                channelIndex = 0
            )
            waitUntil { sentPayloads.size == 1 }
            val dmRowsInitial = commsRepo.observeMessages(dmKey).first()
            assertEquals(1, dmRowsInitial.size)
            assertEquals(MeshMessageEntity.STATUS_SENDING, dmRowsInitial.first().deliveryStatus)

            // Relay ACK from another node transitions SENDING -> RELAYED
            bleRepo.processIncomingFromRadioBytesForTest(
                FromRadio.ADAPTER.encode(
                    FromRadio(
                        packet = MeshPacket(
                            from = 0x33445566,
                            rx_snr = 4.0f,
                            decoded = Data(
                                portnum = PortNum.ROUTING_APP,
                                request_id = packetId1.toInt(),
                                payload = Routing.ADAPTER.encode(
                                    Routing(error_reason = Routing.Error.NONE)
                                ).toByteString()
                            )
                        )
                    )
                ),
                nowMs = nowClockMs + 50L
            )
            waitUntil {
                commsRepo.observeMessages(dmKey).first().first().deliveryStatus == MeshMessageEntity.STATUS_RELAYED
            }

            // Recipient ACK transitions RELAYED -> ACKED
            bleRepo.processIncomingFromRadioBytesForTest(
                FromRadio.ADAPTER.encode(
                    FromRadio(
                        packet = MeshPacket(
                            from = peerNum.toInt(),
                            hop_start = 3,
                            hop_limit = 2,
                            rx_snr = 6.0f,
                            rx_rssi = -85,
                            decoded = Data(
                                portnum = PortNum.ROUTING_APP,
                                request_id = packetId1.toInt(),
                                payload = Routing.ADAPTER.encode(
                                    Routing(error_reason = Routing.Error.NONE)
                                ).toByteString()
                            )
                        )
                    )
                ),
                nowMs = nowClockMs + 90L
            )
            waitUntil {
                commsRepo.observeMessages(dmKey).first().first().deliveryStatus == MeshMessageEntity.STATUS_ACKED
            }
            val ackedMsg = commsRepo.observeMessages(dmKey).first().first()
            assertEquals(1, ackedMsg.hopsUsed)
            assertEquals(6.0f, ackedMsg.rxSnr!!, 1e-3f)

            // 2. Second DM gets MAX_RETRANSMIT error -> FAILED
            val packetId2 = commsRepo.sendTextMessage(
                text = "Retry target",
                recipientNodeNum = peerNum,
                channelIndex = 0
            )
            bleRepo.processIncomingFromRadioBytesForTest(
                FromRadio.ADAPTER.encode(
                    FromRadio(
                        packet = MeshPacket(
                            from = peerNum.toInt(),
                            decoded = Data(
                                portnum = PortNum.ROUTING_APP,
                                request_id = packetId2.toInt(),
                                payload = Routing.ADAPTER.encode(
                                    Routing(error_reason = Routing.Error.MAX_RETRANSMIT)
                                ).toByteString()
                            )
                        )
                    )
                ),
                nowMs = nowClockMs + 120L
            )
            waitUntil {
                commsRepo.observeMessages(dmKey).first()
                    .firstOrNull { it.packetId == packetId2 }?.deliveryStatus == MeshMessageEntity.STATUS_FAILED
            }
            val failedMsg = commsRepo.observeMessages(dmKey).first().first { it.packetId == packetId2 }
            assertEquals("MAX_RETRANSMIT", failedMsg.routingError)

            // 3. Duplicate incoming packetId suppressed + unread badge state updates
            val ch1Key = MeshMessageEntity.channelConversationKey(1)
            val incomingFrame = FromRadio.ADAPTER.encode(
                FromRadio(
                    packet = MeshPacket(
                        from = peerNum.toInt(),
                        to = -1,
                        channel = 1,
                        id = 99_444,
                        rx_snr = 8.5f,
                        decoded = Data(
                            portnum = PortNum.TEXT_MESSAGE_APP,
                            payload = "Channel hello".encodeUtf8()
                        )
                    )
                )
            )
            bleRepo.processIncomingFromRadioBytesForTest(incomingFrame, nowMs = nowClockMs + 200L)
            bleRepo.processIncomingFromRadioBytesForTest(incomingFrame, nowMs = nowClockMs + 210L)
            waitUntil {
                commsRepo.observeMessages(ch1Key).first().size == 1 &&
                    commsRepo.unreadBadgeState.value.totalUnread == 1
            }

            // Opening conversation clears unread count
            commsRepo.setActiveOpenConversation(ch1Key)
            waitUntil { commsRepo.unreadBadgeState.value.totalUnread == 0 }

            // 4. Third send without ACK times out after 150ms -> FAILED (NO_ACK_TIMEOUT)
            val packetId3 = commsRepo.sendTextMessage(
                text = "Timeout check",
                recipientNodeNum = peerNum,
                channelIndex = 0
            )
            waitUntil(timeoutMs = 2_000L) {
                val msg = commsRepo.observeMessages(dmKey).first().firstOrNull { it.packetId == packetId3 }
                msg?.deliveryStatus == MeshMessageEntity.STATUS_FAILED &&
                    msg.routingError == MeshMessageEntity.ERROR_NO_ACK_TIMEOUT
            }
        } finally {
            scope.cancel()
            db.close()
        }
    }

    @Test
    @Config(qualifiers = "w412dp-h820dp")
    fun uiIntegration_tickerTopBadgeInspectorDmAndCommsSheet() {
        val selfNode = sampleNode(0x100L, "!00000100", "Base Command", "BASE", isSelf = true)
        val remoteNode = sampleNode(0x200L, "!00000200", "Ridge Lookout", "RIDG", isSelf = false, isFavorite = true)
        val nowMs = System.currentTimeMillis()

        // 1. Ticker marquee formatting + LiveNodeTickerBar [MSG] quick pill
        val textEvent = LivePacketEvent(
            id = 1L,
            timestampMs = nowMs - 2_000L,
            fromNodeNum = 0x200,
            fromDisplayName = "RIDG",
            toNodeNum = -1,
            portNum = PortNum.TEXT_MESSAGE_APP.value,
            portName = "TEXT_MESSAGE_APP",
            rxSnr = 6.5f,
            rxRssi = -82,
            hopStart = 3,
            hopLimit = 2,
            decodedSummary = "Msg: \"Signal check from north ridge\"",
            isRoutingError = false,
            routingErrorName = null,
            rawHex = "",
            rawBase64 = "",
            wireFieldBreakdown = emptyList()
        )
        val marquee = buildTickerMarqueeText(
            events = listOf(textEvent),
            allNodes = listOf(selfNode, remoteNode),
            nowMs = nowMs,
            isConnected = true
        )
        assertTrue("Expected [MSG] RIDG prefix in marquee: $marquee", marquee.contains("[MSG] RIDG: Signal check from north ridge (+6.5dB)"))

        var openedCommsFromTicker = false
        var openedCommsFromToolbar = false
        var badgeState by mutableStateOf(MeshUnreadBadgeState(totalUnread = 2, hasUnreadDm = false))
        var inspectorDmTarget by mutableStateOf<MeshNode?>(null)

        var showInspector by mutableStateOf(false)
        var inspectedNode by mutableStateOf(remoteNode)

        composeRule.setContent {
            LEMeshTheme {
                if (!showInspector) {
                    androidx.compose.foundation.layout.Column(modifier = Modifier.size(412.dp, 820.dp)) {
                        LiveNodeTickerBar(
                            packetFirehose = listOf(textEvent),
                            allNodes = listOf(selfNode, remoteNode),
                            lastPacketTimestampMs = textEvent.timestampMs,
                            bleSyncState = BleSyncUiState(status = BleConnectionStatus.CONNECTED),
                            liveSyncState = LiveSyncUiState(status = LiveSyncStatus.OFFLINE),
                            onClick = {},
                            applyStatusBarPadding = false,
                            onOpenComms = { openedCommsFromTicker = true }
                        )
                        UnifiedHorizonTopCard(
                            expanded = false,
                            onToggleExpanded = {},
                            bleSyncState = BleSyncUiState(status = BleConnectionStatus.CONNECTED),
                            onOpenLiveSync = {},
                            commsUnreadBadge = badgeState,
                            onOpenComms = { openedCommsFromToolbar = true }
                        ) {}
                    }
                } else {
                    Box(modifier = Modifier.size(412.dp, 820.dp)) {
                        NodeInspectorContent(
                            node = inspectedNode,
                            selfNode = selfNode,
                            onMessageNode = { inspectorDmTarget = it },
                            modifier = Modifier.verticalScroll(rememberScrollState())
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ticker_msg_open_comms").assertIsDisplayed().performClick()
        assertTrue(openedCommsFromTicker)

        composeRule.onNodeWithTag("comms_toolbar_button").assertIsDisplayed().performClick()
        assertTrue(openedCommsFromToolbar)
        composeRule.onNodeWithTag("comms_unread_badge", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("2").assertIsDisplayed()

        // Updating badge to include unread DM switches count to 5
        badgeState = MeshUnreadBadgeState(totalUnread = 5, hasUnreadDm = true)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("5").assertIsDisplayed()

        // 2. NodeInspector Send DM action for remote node (and hidden for self)
        showInspector = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inspector_tab_2").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inspector_send_dm_button").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(remoteNode.id, inspectorDmTarget?.id)

        inspectedNode = selfNode
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inspector_tab_2").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inspector_send_dm_button").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w412dp-h820dp")
    fun meshCommsSheet_quickPingsGpsToggleByteCounterRetryAndOfflineSendGate() {
        val selfNode = sampleNode(0x100L, "!00000100", "Base Command", "BASE", isSelf = true)
        val remoteNode = sampleNode(0x200L, "!00000200", "Ridge Lookout", "RIDG", isSelf = false, isFavorite = true)
        val ch0Flow = MutableStateFlow(
            listOf(
                MeshMessageEntity(
                    id = 1L,
                    packetId = 9001L,
                    conversationKey = "ch_0",
                    channelIndex = 0,
                    senderNodeNum = 0x100L,
                    recipientNodeNum = MeshMessageEntity.BROADCAST_NODE_NUM,
                    isOutgoing = true,
                    body = "Failed test packet",
                    timestampMs = 1_750_000_000_000L,
                    deliveryStatus = MeshMessageEntity.STATUS_FAILED,
                    routingError = "MAX_RETRANSMIT",
                    isRead = true
                )
            )
        )
        val ch1Flow = MutableStateFlow(emptyList<MeshMessageEntity>())
        val dmFlow = MutableStateFlow(emptyList<MeshMessageEntity>())

        var bleStatus by mutableStateOf(BleConnectionStatus.CONNECTED)
        var retriedPacketId by mutableStateOf<Long?>(null)
        var lastSentPayload by mutableStateOf<String?>(null)

        composeRule.setContent {
            LEMeshTheme {
                Box(modifier = Modifier.size(412.dp, 760.dp)) {
                    MeshCommsSheetContent(
                        allNodes = listOf(selfNode, remoteNode),
                        selfNode = selfNode,
                        bleSyncState = BleSyncUiState(
                            status = bleStatus,
                            myNodeNum = 0x100L,
                            connectedShortName = "BASE"
                        ),
                        channels = listOf(
                            MeshChannelConfig(0, "LongFast", "PRIMARY"),
                            MeshChannelConfig(1, "FieldOps", "SECONDARY")
                        ),
                        summaries = emptyList(),
                        observeMessages = { key ->
                            when (key) {
                                "ch_0" -> ch0Flow
                                "ch_1" -> ch1Flow
                                else -> dmFlow
                            }
                        },
                        liveTravelTelemetry = LiveTravelTelemetry(
                            latitude = 42.1292,
                            longitude = -80.0851,
                            altitudeMeters = 245.0
                        ),
                        initialTab = CommsThreadTab.CHANNELS,
                        initialChannelIndex = 0,
                        onSendMessage = { text, _, _ ->
                            lastSentPayload = text
                            Result.success(9002L)
                        },
                        onRetryMessage = { msg ->
                            retriedPacketId = msg.packetId
                            Result.success(9003L)
                        },
                        onDismiss = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Retry button visible on FAILED bubble and triggers retry callback
        composeRule.onNodeWithTag("comms_message_bubble_9001").assertIsDisplayed()
        composeRule.onNodeWithTag("comms_retry_9001").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(9001L, retriedPacketId)

        // Quick-ping fills input and updates byte counter, +GPS/ASL appends coordinates
        composeRule.onNodeWithTag("comms_quick_ping_0").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("comms_byte_counter").assertTextContains("/ 228 B", substring = true)

        composeRule.onNodeWithTag("comms_gps_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("comms_send_button").assertIsEnabled().performClick()
        composeRule.waitForIdle()
        assertNotNull(lastSentPayload)
        assertTrue(lastSentPayload!!.contains("Site Check — Please Reply"))
        assertTrue(lastSentPayload!!.contains("[42.1292, -80.0851 • 245m ASL]"))

        // Switch channel chip
        composeRule.onNodeWithTag("comms_channel_chip_1").performClick()
        composeRule.waitForIdle()

        // Disconnect BLE -> Send button disabled & offline banner visible
        bleStatus = BleConnectionStatus.OFFLINE
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("comms_message_input").performTextReplacement("Offline check")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("comms_offline_notice").assertIsDisplayed()
        composeRule.onNodeWithTag("comms_send_button").assertIsNotEnabled()
    }
}
