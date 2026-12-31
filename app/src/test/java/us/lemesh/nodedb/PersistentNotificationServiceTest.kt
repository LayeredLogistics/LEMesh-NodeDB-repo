package us.lemesh.nodedb

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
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
import org.meshtastic.proto.EnvironmentMetrics as ProtoEnvironmentMetrics
import org.meshtastic.proto.FromRadio
import org.meshtastic.proto.MeshPacket
import org.meshtastic.proto.MyNodeInfo
import org.meshtastic.proto.PortNum
import org.meshtastic.proto.Position
import org.meshtastic.proto.Telemetry
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import us.lemesh.nodedb.data.BleConnectionStatus
import us.lemesh.nodedb.data.BleSyncUiState
import us.lemesh.nodedb.data.LiveTelemetryUpdate
import us.lemesh.nodedb.data.MeshtasticBleParser
import us.lemesh.nodedb.data.MeshtasticBleRepository
import us.lemesh.nodedb.data.NotificationPrefsRepository
import us.lemesh.nodedb.data.PersistentNotificationConfig
import us.lemesh.nodedb.data.SurveyTrailRecorder
import us.lemesh.nodedb.data.SurveyTrailState
import us.lemesh.nodedb.feature.rfplanner.bridge.MeshBleForegroundService
import us.lemesh.nodedb.feature.rfplanner.bridge.MeshBleNotificationContentBuilder
import us.lemesh.nodedb.ui.NotificationSettingsActions
import us.lemesh.nodedb.ui.StatusBarNotificationSettingsCard
import us.lemesh.nodedb.ui.theme.LEMeshTheme
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PersistentNotificationServiceTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun notificationPrefsRepository_persistsConfigAcrossDataStoreInstances(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefsFile = File(context.filesDir, "test_notif_prefs_${System.nanoTime()}.preferences_pb")
        prefsFile.delete()

        val scope1 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val ds1 = PreferenceDataStoreFactory.create(scope = scope1) { prefsFile }
        val repo1 = NotificationPrefsRepository(dataStore = ds1, scope = scope1)

        val defaults = repo1.configFlow.first()
        assertTrue(defaults.enabled)
        assertEquals(30, defaults.activeWindowMinutes)
        assertTrue(defaults.showLocalBattery)
        assertTrue(defaults.showLocalEnvironment)
        assertTrue(defaults.showLastHeardNode)
        assertTrue(defaults.showPacketRate)
        assertTrue(defaults.showNoiseFloor)
        assertTrue(defaults.showCollapsedBattery)
        assertTrue(defaults.showCollapsedNodesHeard)
        assertTrue(defaults.showCollapsedMqtt)

        repo1.updateConfig {
            it.copy(
                enabled = false,
                activeWindowMinutes = 240,
                showLocalBattery = false,
                showLocalEnvironment = true,
                showLastHeardNode = false,
                showPacketRate = true,
                showNoiseFloor = false
            )
        }
        scope1.coroutineContext[Job]?.cancelAndJoin()

        val scope2 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val ds2 = PreferenceDataStoreFactory.create(scope = scope2) { prefsFile }
        val repo2 = NotificationPrefsRepository(dataStore = ds2, scope = scope2)
        val reloaded = repo2.configFlow.first()
        assertFalse(reloaded.enabled)
        assertEquals(240, reloaded.activeWindowMinutes)
        assertFalse(reloaded.showLocalBattery)
        assertTrue(reloaded.showLocalEnvironment)
        assertFalse(reloaded.showLastHeardNode)
        assertTrue(reloaded.showPacketRate)
        assertFalse(reloaded.showNoiseFloor)
        scope2.coroutineContext[Job]?.cancelAndJoin()
        prefsFile.delete()
    }

    @Test
    fun bleRepository_tracksLocalNodeNumAndLocalTelemetryAppMetrics() {
        val repo = MeshtasticBleRepository(context = null)
        val myNum = 0x11223344

        val myInfoFrame = FromRadio.ADAPTER.encode(
            FromRadio(my_info = MyNodeInfo(my_node_num = myNum))
        )
        repo.processIncomingFromRadioBytesForTest(myInfoFrame, nowMs = 1_000L)
        assertEquals(myNum.toLong() and 0xFFFFFFFFL, repo.uiState.value.myNodeNum)

        val localDevTelemetryBytes = Telemetry.ADAPTER.encode(
            Telemetry(device_metrics = ProtoDeviceMetrics(battery_level = 87, voltage = 4.14f))
        )
        val localEnvTelemetryBytes = Telemetry.ADAPTER.encode(
            Telemetry(
                environment_metrics = ProtoEnvironmentMetrics(
                    temperature = 19.6f,
                    barometric_pressure = 1013.2f,
                    relative_humidity = 52.0f
                )
            )
        )
        listOf(localDevTelemetryBytes, localEnvTelemetryBytes).forEach { payloadBytes ->
            val localTelemetryFrame = FromRadio.ADAPTER.encode(
                FromRadio(
                    packet = MeshPacket(
                        from = myNum,
                        decoded = Data(
                            portnum = PortNum.TELEMETRY_APP,
                            payload = payloadBytes.toByteString()
                        )
                    )
                )
            )
            repo.processIncomingFromRadioBytesForTest(localTelemetryFrame, nowMs = 2_000L)
        }

        // Remote node telemetry should NOT overwrite local radio telemetry
        val remoteDevTelemetryBytes = Telemetry.ADAPTER.encode(
            Telemetry(device_metrics = ProtoDeviceMetrics(battery_level = 12, voltage = 3.22f))
        )
        val remoteEnvTelemetryBytes = Telemetry.ADAPTER.encode(
            Telemetry(environment_metrics = ProtoEnvironmentMetrics(temperature = -4.0f))
        )
        listOf(remoteDevTelemetryBytes, remoteEnvTelemetryBytes).forEach { payloadBytes ->
            val remoteTelemetryFrame = FromRadio.ADAPTER.encode(
                FromRadio(
                    packet = MeshPacket(
                        from = 0x55667788,
                        decoded = Data(
                            portnum = PortNum.TELEMETRY_APP,
                            payload = payloadBytes.toByteString()
                        ),
                        rx_snr = 7.5f
                    )
                )
            )
            repo.processIncomingFromRadioBytesForTest(remoteTelemetryFrame, nowMs = 3_000L)
        }

        val state = repo.uiState.value
        assertEquals(87, state.localBatteryPercent)
        assertEquals(4.14f, state.localVoltage!!, 0.01f)
        assertEquals(19.6f, state.localTempCelsius!!, 0.01f)
        assertEquals(1013.2f, state.localPressureHpa!!, 0.1f)
        assertEquals(52.0f, state.localHumidityPercent!!, 0.1f)
    }

    @Test
    fun notificationContentBuilder_computesRollingWindowAndDynamicInboxLines() {
        val nowMs = 1_730_000_000_000L
        val posBytes = Position.ADAPTER.encode(Position(latitude_i = 421292000, longitude_i = -800851000))
        val pktOld = MeshtasticBleParser.parseFromRadioWithDiagnostics(
            bytes = FromRadio.ADAPTER.encode(
                FromRadio(
                    packet = MeshPacket(
                        from = 0x22334455,
                        decoded = Data(portnum = PortNum.POSITION_APP, payload = posBytes.toByteString()),
                        rx_snr = 2.0f
                    )
                )
            ),
            myNodeNum = 0x11223344L,
            nowMs = nowMs - 45 * 60_000L, // outside 30m window, inside 60m window
            sequenceId = 1L,
            nodeNameResolver = { "OLD1" }
        ).packetEvent!!
        val pktRecent = MeshtasticBleParser.parseFromRadioWithDiagnostics(
            bytes = FromRadio.ADAPTER.encode(
                FromRadio(
                    packet = MeshPacket(
                        from = 0x33445566,
                        decoded = Data(portnum = PortNum.POSITION_APP, payload = posBytes.toByteString()),
                        rx_snr = 6.5f
                    )
                )
            ),
            myNodeNum = 0x11223344L,
            nowMs = nowMs - 15_000L,
            sequenceId = 2L,
            nodeNameResolver = { "HCT1" }
        ).packetEvent!!

        val bleState = BleSyncUiState(
            status = BleConnectionStatus.CONNECTED,
            connectedDeviceName = "Erie-Base",
            connectedShortName = "EERIE",
            myNodeNum = 0x11223344L,
            localBatteryPercent = 91,
            localVoltage = 4.18f,
            localTempCelsius = 21.4f,
            localPressureHpa = 1015f,
            localHumidityPercent = 48f
        )

        val snap30m = MeshBleNotificationContentBuilder.buildContentSnapshot(
            bleState = bleState,
            packetFirehose = listOf(pktOld, pktRecent),
            config = PersistentNotificationConfig(activeWindowMinutes = 30),
            surveyState = SurveyTrailState(isRecording = false),
            nowMs = nowMs
        )
        assertEquals("Connected · EERIE", snap30m.title)
        assertTrue(snap30m.collapsedText.contains("Connected · EERIE"))
        assertTrue(snap30m.collapsedText.contains("91%"))
        assertTrue(snap30m.collapsedText.contains("nodes"))
        assertTrue(snap30m.collapsedText.contains("MQTT"))
        assertFalse(snap30m.collapsedText.contains("Ch "))
        assertEquals("Survey On", snap30m.surveyActionLabel)
        assertTrue(snap30m.inboxLines.any { it.contains("Noise Floor: -- dBm (Awaiting) • ChUtil: --%") })
        assertTrue(snap30m.inboxLines.any { it.contains("91%") && it.contains("4.18V") })
        assertTrue(snap30m.inboxLines.any { it.contains("70.5°F") && it.contains("1015 hPa") && it.contains("48% RH") })
        assertTrue(snap30m.inboxLines.any { it.contains("2 rx") && it.contains("2 active nodes") })
        assertTrue(snap30m.inboxLines.any { it.contains("Last Heard: HCT1 (+6.5 dB") })

        // Packet-estimated noise floor title & InboxStyle line
        val snapEstNf = MeshBleNotificationContentBuilder.buildContentSnapshot(
            bleState = bleState.copy(
                currentNoiseFloorDbm = -108,
                isNoiseFloorEstimated = true,
                localChannelUtilPercent = 12.4f
            ),
            packetFirehose = listOf(pktOld, pktRecent),
            config = PersistentNotificationConfig(activeWindowMinutes = 30, showNoiseFloor = true),
            surveyState = SurveyTrailState(isRecording = false),
            nowMs = nowMs
        )
        assertEquals("Connected · EERIE", snapEstNf.title)
        assertFalse(snapEstNf.collapsedText.contains("Ch 12.4%"))
        assertFalse(snapEstNf.collapsedText.contains("ChUtil"))
        assertTrue(snapEstNf.inboxLines.any { it == "Noise Floor: -108 dBm (Packet Est.) • ChUtil: 12.4%" })

        // Hardware LocalStats noise floor title & InboxStyle line
        val snapHwNf = MeshBleNotificationContentBuilder.buildContentSnapshot(
            bleState = bleState.copy(
                currentNoiseFloorDbm = -118,
                isNoiseFloorEstimated = false,
                localChannelUtilPercent = 14.5f
            ),
            packetFirehose = listOf(pktOld, pktRecent),
            config = PersistentNotificationConfig(activeWindowMinutes = 30, showNoiseFloor = true),
            surveyState = SurveyTrailState(isRecording = false),
            nowMs = nowMs
        )
        assertEquals("Connected · EERIE", snapHwNf.title)
        assertFalse(snapHwNf.collapsedText.contains("Ch 14.5%"))
        assertFalse(snapHwNf.collapsedText.contains("ChUtil"))
        assertTrue(snapHwNf.inboxLines.any { it == "Noise Floor: -118 dBm (Hardware) • ChUtil: 14.5%" })

        // Reconnecting state & hidden sensor toggles (including showNoiseFloor = false)
        val snapReconnect = MeshBleNotificationContentBuilder.buildContentSnapshot(
            bleState = bleState.copy(status = BleConnectionStatus.RECONNECTING),
            packetFirehose = listOf(pktOld, pktRecent),
            config = PersistentNotificationConfig(
                activeWindowMinutes = 60,
                showLocalBattery = false,
                showLocalEnvironment = false,
                showLastHeardNode = false,
                showPacketRate = true,
                showNoiseFloor = false
            ),
            surveyState = SurveyTrailState(isRecording = true),
            nowMs = nowMs
        )
        assertEquals("Reconnecting…", snapReconnect.title)
        assertEquals("Survey Off", snapReconnect.surveyActionLabel)
        assertFalse(snapReconnect.inboxLines.any { it.contains("Noise Floor:") })
        assertFalse(snapReconnect.inboxLines.any { it.contains("Local Radio:") })
        assertFalse(snapReconnect.inboxLines.any { it.contains("Sensors:") })
        assertFalse(snapReconnect.inboxLines.any { it.contains("Last Heard:") })
        assertTrue(snapReconnect.inboxLines.any { it.contains("2 rx") && it.contains("2 active nodes") })

        val snapRadioNameFallback = MeshBleNotificationContentBuilder.buildContentSnapshot(
            bleState = bleState,
            packetFirehose = listOf(pktOld, pktRecent),
            config = PersistentNotificationConfig(activeWindowMinutes = 30, showNoiseFloor = false),
            surveyState = SurveyTrailState(isRecording = false),
            nowMs = nowMs
        )
        assertEquals("Connected · EERIE", snapRadioNameFallback.title)
    }

    @Test
    fun foregroundService_createsSilentChannelBuildsActionsAndHandlesShadeIntents() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val notification = MeshBleForegroundService.buildNotification(
            context = context,
            bleState = BleSyncUiState(
                status = BleConnectionStatus.CONNECTED,
                connectedShortName = "EERIE",
                localBatteryPercent = 85
            ),
            packetFirehose = emptyList(),
            config = PersistentNotificationConfig(),
            surveyState = SurveyTrailState(isRecording = false)
        )

        assertTrue((notification.flags and Notification.FLAG_ONGOING_EVENT) != 0)
        assertEquals(Notification.CATEGORY_SERVICE, notification.category)
        assertEquals(3, notification.actions.size)
        assertEquals("Open map", notification.actions[0].title.toString())
        assertEquals("Message", notification.actions[1].title.toString())
        assertEquals("Disconnect", notification.actions[2].title.toString())
        assertTrue((notification.flags and Notification.FLAG_ONLY_ALERT_ONCE) != 0)

        val controller = Robolectric.buildService(MeshBleForegroundService::class.java).create()
        val service = controller.get()
        val nm = context.getSystemService(NotificationManager::class.java)
        val channel = nm.getNotificationChannel(MeshBleForegroundService.CHANNEL_ID)
        assertNotNull(channel)
        assertEquals(NotificationManager.IMPORTANCE_LOW, channel.importance)
        assertNull(channel.sound)
        assertFalse(channel.shouldVibrate())

        val shadowService = Shadows.shadowOf(service)
        service.onStartCommand(Intent(context, MeshBleForegroundService::class.java).apply {
            action = MeshBleForegroundService.ACTION_DISCONNECT
        }, 0, 1)
        assertTrue(shadowService.isStoppedBySelf)
    }

    @Test
    fun surveyTrailRecorder_togglesAndRecordsLocalRadioPoints() {
        val recorder = SurveyTrailRecorder()
        assertFalse(recorder.state.value.isRecording)
        assertTrue(recorder.toggleSurvey(nowMs = 1_000L))
        assertTrue(recorder.state.value.isRecording)

        recorder.recordTelemetryUpdates(
            updates = listOf(
                LiveTelemetryUpdate(
                    nodeNum = 0x11223344L,
                    nodeId = "!11223344",
                    shortName = "EERIE",
                    latitude = 42.1292,
                    longitude = -80.0851,
                    snr = 6.5,
                    isSelf = true
                ),
                LiveTelemetryUpdate(
                    nodeNum = 0x99887766L,
                    nodeId = "!99887766",
                    shortName = "PEER",
                    latitude = 42.1500,
                    longitude = -80.1000,
                    isSelf = false
                )
            ),
            myNodeNum = 0x11223344L,
            nowMs = 2_000L
        )
        assertEquals(1, recorder.state.value.points.size)
        assertEquals("EERIE", recorder.state.value.points.first().nodeLabel)
        assertFalse(recorder.toggleSurvey(nowMs = 3_000L))
    }

    @Test
    fun statusBarNotificationSettingsCard_togglesSwitchWindowsAndMetricChips() {
        var config = PersistentNotificationConfig()
        composeRule.setContent {
            LEMeshTheme {
                Box(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    StatusBarNotificationSettingsCard(
                        config = config,
                        actions = NotificationSettingsActions(
                            onSetEnabled = { config = config.copy(enabled = it) },
                            onSetActiveWindowMinutes = { config = config.copy(activeWindowMinutes = it) },
                            onSetShowLocalBattery = { config = config.copy(showLocalBattery = it) },
                            onSetShowLocalEnvironment = { config = config.copy(showLocalEnvironment = it) },
                            onSetShowPacketRate = { config = config.copy(showPacketRate = it) },
                            onSetShowLastHeardNode = { config = config.copy(showLastHeardNode = it) },
                            onSetShowNoiseFloor = { config = config.copy(showNoiseFloor = it) },
                            onSetShowCollapsedBattery = { config = config.copy(showCollapsedBattery = it) },
                            onSetShowCollapsedNodesHeard = { config = config.copy(showCollapsedNodesHeard = it) },
                            onSetShowCollapsedMqtt = { config = config.copy(showCollapsedMqtt = it) }
                        )
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("status_bar_notification_card").assertIsDisplayed()
        composeRule.onNodeWithTag("notif_window_15m").performScrollTo().performClick()
        assertEquals(15, config.activeWindowMinutes)

        composeRule.onNodeWithTag("notif_window_240m").performScrollTo().performClick()
        assertEquals(240, config.activeWindowMinutes)

        composeRule.onNodeWithTag("notif_toggle_collapsed_battery").performScrollTo().performClick()
        assertFalse(config.showCollapsedBattery)

        composeRule.onNodeWithTag("notif_toggle_collapsed_chutil").assertDoesNotExist()

        composeRule.onNodeWithTag("notif_toggle_collapsed_nodes").performScrollTo().performClick()
        assertFalse(config.showCollapsedNodesHeard)

        composeRule.onNodeWithTag("notif_toggle_collapsed_mqtt").performScrollTo().performClick()
        assertFalse(config.showCollapsedMqtt)

        composeRule.onNodeWithTag("notif_enabled_switch").performScrollTo().performClick()
        assertFalse(config.enabled)
    }

    @Test
    fun localStats_decodesNegativeNoiseFloorAndRepositoryUsesRollingFallbackBeforeHardware() {
        // Build Telemetry(local_stats = LocalStats(channel_utilization=14.5f, air_util_tx=2.25f,
        //   num_packets_rx=420, num_packets_rx_bad=3, num_online_nodes=12, num_total_nodes=18, noise_floor=-118))
        val localStatsInner = buildList<Byte> {
            addAll(encodeFixed32Field(2, java.lang.Float.floatToRawIntBits(14.5f)).toList())
            addAll(encodeFixed32Field(3, java.lang.Float.floatToRawIntBits(2.25f)).toList())
            addAll(encodeVarintFieldBytes(5, 420L).toList())
            addAll(encodeVarintFieldBytes(6, 3L).toList())
            addAll(encodeVarintFieldBytes(13, 12L).toList())
            addAll(encodeVarintFieldBytes(14, 18L).toList())
            // Standard proto3 int32 two's complement (-118 -> 0xFFFFFFFFFFFFFF8A -> 10-byte varint)
            addAll(encodeVarintFieldBytes(15, (-118).toLong()).toList())
        }.toByteArray()
        val telemetryPayload = encodeLengthDelimitedField(6, localStatsInner)

        val decodedStats = us.lemesh.nodedb.data.MeshtasticWireInspector.decodeLocalStatsFromTelemetry(telemetryPayload)
        assertNotNull(decodedStats)
        decodedStats!!
        assertEquals(14.5f, decodedStats.channelUtilization!!, 0.01f)
        assertEquals(2.25f, decodedStats.airUtilTx!!, 0.01f)
        assertEquals(420L, decodedStats.numPacketsRx)
        assertEquals(3L, decodedStats.numPacketsRxBad)
        assertEquals(12, decodedStats.numOnlineNodes)
        assertEquals(18, decodedStats.numTotalNodes)
        assertEquals(-118, decodedStats.noiseFloorDbm)

        // Verify buildLocalStatsRequestPacket targets myNodeNum on TELEMETRY_APP with want_response=true & 0x32 0x00
        val myNum = 0x11223344
        val reqBytes = MeshtasticBleParser.buildLocalStatsRequestPacket(myNum.toLong() and 0xFFFFFFFFL)
        val reqProto = org.meshtastic.proto.ToRadio.ADAPTER.decode(reqBytes)
        val reqPacket = reqProto.packet!!
        assertEquals(myNum, reqPacket.to)
        assertEquals(PortNum.TELEMETRY_APP, reqPacket.decoded!!.portnum)
        assertTrue(reqPacket.decoded!!.want_response == true)
        assertEquals(listOf(0x32.toByte(), 0x00.toByte()), reqPacket.decoded!!.payload.toByteArray().toList())

        // Verify MeshtasticBleRepository fallback rolling median -> hardware override
        val repo = MeshtasticBleRepository(context = null)
        repo.processIncomingFromRadioBytesForTest(
            FromRadio.ADAPTER.encode(FromRadio(my_info = MyNodeInfo(my_node_num = myNum))),
            nowMs = 1_000L
        )

        val posBytes = Position.ADAPTER.encode(Position(latitude_i = 421292000, longitude_i = -800851000))
        // Feed 3 OTA packets:
        //   1) rxRssi=-100, rxSnr=6.0 -> implied NF = -106
        //   2) rxRssi=-110, rxSnr=-2.0 -> implied NF = -110 (sub-noise: use rxRssi)
        //   3) rxRssi=-104, rxSnr=4.0 -> implied NF = -108
        // Sorted = [-110, -108, -106] -> median = -108 dBm
        listOf(
            -100 to 6.0f,
            -110 to -2.0f,
            -104 to 4.0f
        ).forEachIndexed { idx, (rssi, snr) ->
            repo.processIncomingFromRadioBytesForTest(
                FromRadio.ADAPTER.encode(
                    FromRadio(
                        packet = MeshPacket(
                            from = 0x55667788,
                            decoded = Data(portnum = PortNum.POSITION_APP, payload = posBytes.toByteString()),
                            rx_rssi = rssi,
                            rx_snr = snr,
                            via_mqtt = false
                        )
                    )
                ),
                nowMs = 2_000L + idx
            )
        }
        assertEquals(-108, repo.currentNoiseFloorDbm.value)
        assertTrue(repo.isNoiseFloorEstimated.value)

        // DeviceMetrics from myNodeNum updates localChannelUtilPercent
        val devMetricsPayload = Telemetry.ADAPTER.encode(
            Telemetry(device_metrics = ProtoDeviceMetrics(battery_level = 92, channel_utilization = 9.75f))
        )
        repo.processIncomingFromRadioBytesForTest(
            FromRadio.ADAPTER.encode(
                FromRadio(
                    packet = MeshPacket(
                        from = myNum,
                        decoded = Data(portnum = PortNum.TELEMETRY_APP, payload = devMetricsPayload.toByteString())
                    )
                )
            ),
            nowMs = 3_000L
        )
        assertEquals(9.75f, repo.localChannelUtilPercent.value!!, 0.01f)

        // Remote LocalStats must NOT override myNodeNum hardware noise floor
        repo.processIncomingFromRadioBytesForTest(
            FromRadio.ADAPTER.encode(
                FromRadio(
                    packet = MeshPacket(
                        from = 0x55667788,
                        decoded = Data(portnum = PortNum.TELEMETRY_APP, payload = telemetryPayload.toByteString()),
                        rx_rssi = -100,
                        rx_snr = 4.0f
                    )
                )
            ),
            nowMs = 4_000L
        )
        assertTrue(repo.isNoiseFloorEstimated.value)

        // Local myNodeNum LocalStats overrides estimate cleanly
        repo.processIncomingFromRadioBytesForTest(
            FromRadio.ADAPTER.encode(
                FromRadio(
                    packet = MeshPacket(
                        from = myNum,
                        decoded = Data(portnum = PortNum.TELEMETRY_APP, payload = telemetryPayload.toByteString())
                    )
                )
            ),
            nowMs = 5_000L
        )
        assertEquals(-118, repo.currentNoiseFloorDbm.value)
        assertFalse(repo.isNoiseFloorEstimated.value)
        assertEquals(14.5f, repo.localChannelUtilPercent.value!!, 0.01f)
    }

    private fun encodeVarintFieldBytes(fieldNumber: Int, value: Long): ByteArray {
        val out = mutableListOf<Byte>()
        fun writeVarint(v: Long) {
            var rem = v
            while (true) {
                if ((rem and 0x7FL.inv()) == 0L) {
                    out.add(rem.toByte())
                    return
                } else {
                    out.add(((rem.toInt() and 0x7F) or 0x80).toByte())
                    rem = rem ushr 7
                }
            }
        }
        writeVarint(((fieldNumber shl 3) or 0).toLong())
        writeVarint(value)
        return out.toByteArray()
    }

    private fun encodeFixed32Field(fieldNumber: Int, rawBits: Int): ByteArray {
        val out = mutableListOf<Byte>()
        out.add((((fieldNumber shl 3) or 5) and 0xFF).toByte())
        out.add((rawBits and 0xFF).toByte())
        out.add(((rawBits ushr 8) and 0xFF).toByte())
        out.add(((rawBits ushr 16) and 0xFF).toByte())
        out.add(((rawBits ushr 24) and 0xFF).toByte())
        return out.toByteArray()
    }

    private fun encodeLengthDelimitedField(fieldNumber: Int, inner: ByteArray): ByteArray {
        val out = mutableListOf<Byte>()
        var tag = ((fieldNumber shl 3) or 2).toLong()
        while (true) {
            if ((tag and 0x7FL.inv()) == 0L) {
                out.add(tag.toByte())
                break
            } else {
                out.add(((tag.toInt() and 0x7F) or 0x80).toByte())
                tag = tag ushr 7
            }
        }
        var len = inner.size.toLong()
        while (true) {
            if ((len and 0x7FL.inv()) == 0L) {
                out.add(len.toByte())
                break
            } else {
                out.add(((len.toInt() and 0x7F) or 0x80).toByte())
                len = len ushr 7
            }
        }
        out.addAll(inner.toList())
        return out.toByteArray()
    }
}
