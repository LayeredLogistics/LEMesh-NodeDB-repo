package us.lemesh.nodedb

import android.app.Notification
import android.app.NotificationManager
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.os.Build
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import us.lemesh.nodedb.data.BleAlertPreferences
import us.lemesh.nodedb.data.BleAlertPreset
import us.lemesh.nodedb.data.BleConnectionStatus
import us.lemesh.nodedb.data.BleReconnectPhase
import us.lemesh.nodedb.data.BleSyncUiState
import us.lemesh.nodedb.data.DiscoveredMeshtasticDevice
import us.lemesh.nodedb.data.LivePacketEvent
import us.lemesh.nodedb.data.LiveSyncStatus
import us.lemesh.nodedb.data.LiveSyncUiState
import us.lemesh.nodedb.data.MeshtasticBleRepository
import us.lemesh.nodedb.data.NotificationPrefsRepository
import us.lemesh.nodedb.data.PersistentNotificationConfig
import us.lemesh.nodedb.data.SavedBleRadio
import us.lemesh.nodedb.data.SurveyTrailState
import us.lemesh.nodedb.feature.rfplanner.bridge.MeshBleForegroundService
import us.lemesh.nodedb.ui.BleAlertSettingsActions
import us.lemesh.nodedb.ui.BleDisconnectAlertsCard
import us.lemesh.nodedb.ui.BleRadioSyncSection
import us.lemesh.nodedb.ui.BleSyncActions
import us.lemesh.nodedb.ui.LiveNodeTickerBar
import us.lemesh.nodedb.ui.MergedHorizonStatusPill
import us.lemesh.nodedb.ui.PacketFirehoseSheet
import us.lemesh.nodedb.ui.buildTickerMarqueeText
import us.lemesh.nodedb.ui.theme.HorizonTheme
import java.io.File
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BleAutoReconnectAndAlertTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun computeReconnectStep_followsThreePhasesIndefinitely() {
        val p1First = MeshtasticBleRepository.computeReconnectStep(
            elapsedSinceDisconnectMs = 0L,
            attemptIndexInPhaseEpisode = 0
        )
        assertEquals(BleReconnectPhase.FAST_RECOVERY, p1First.phase)
        assertEquals(1_000L, p1First.delayMs)
        assertFalse(p1First.requiresTargetedScanPulse)

        val p1Repeat = MeshtasticBleRepository.computeReconnectStep(
            elapsedSinceDisconnectMs = 15_000L,
            attemptIndexInPhaseEpisode = 2
        )
        assertEquals(BleReconnectPhase.FAST_RECOVERY, p1Repeat.phase)
        assertEquals(3_000L, p1Repeat.delayMs)
        assertFalse(p1Repeat.requiresTargetedScanPulse)

        val p2 = MeshtasticBleRepository.computeReconnectStep(
            elapsedSinceDisconnectMs = 90_000L,
            attemptIndexInPhaseEpisode = 5
        )
        assertEquals(BleReconnectPhase.ACTIVE_SCAN, p2.phase)
        assertEquals(10_000L, p2.delayMs)
        assertTrue(p2.requiresTargetedScanPulse)

        val p3A = MeshtasticBleRepository.computeReconnectStep(
            elapsedSinceDisconnectMs = 650_000L,
            attemptIndexInPhaseEpisode = 12
        )
        assertEquals(BleReconnectPhase.FIELD_PATROL, p3A.phase)
        assertEquals(25_000L, p3A.delayMs)
        assertFalse(p3A.requiresTargetedScanPulse)

        val p3Late = MeshtasticBleRepository.computeReconnectStep(
            elapsedSinceDisconnectMs = 7_200_000L,
            attemptIndexInPhaseEpisode = 100
        )
        assertEquals(BleReconnectPhase.FIELD_PATROL, p3Late.phase)
        assertEquals(25_000L, p3Late.delayMs)
    }

    @Test
    fun bleRepository_runsIndefiniteTieredReconnectAndTriggersScanPulseAndRetryNow(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val repo = MeshtasticBleRepository(context = context, scope = scope)

        var fakeNowMs = 1_000_000L
        val recordedDelays = Collections.synchronizedList(mutableListOf<Long>())
        val scanPulses = Collections.synchronizedList(mutableListOf<Pair<String, Long>>())
        val attemptCounter = AtomicInteger(0)
        val phase2Reached = CompletableDeferred<Unit>()
        val phase3Reached = CompletableDeferred<Unit>()
        val retryImmediateObserved = CompletableDeferred<Unit>()

        repo.clockMs = { fakeNowMs }
        repo.delayProvider = { ms ->
            recordedDelays.add(ms)
            fakeNowMs += ms
            if (ms == 1_000L && attemptCounter.get() >= 4) {
                retryImmediateObserved.complete(Unit)
            }
        }
        repo.targetedScanPulseHandler = { addr, dur ->
            scanPulses.add(addr to dur)
            true
        }
        repo.sessionRunnerOverride = { _, _, _, _, _, onConnected ->
            val idx = attemptCounter.incrementAndGet()
            when (idx) {
                1 -> {
                    onConnected()
                    // Simulate active link drop after handshake
                    MeshtasticBleRepository.GattSessionOutcome(handshakeSucceeded = true, gattStatus = 8)
                }
                2 -> {
                    // Advance simulated clock into Phase 2 (> 60s)
                    fakeNowMs += 70_000L
                    MeshtasticBleRepository.GattSessionOutcome(handshakeSucceeded = false, gattStatus = 133)
                }
                3 -> {
                    phase2Reached.complete(Unit)
                    // Advance simulated clock into Phase 3 (> 10 min)
                    fakeNowMs += 620_000L
                    MeshtasticBleRepository.GattSessionOutcome(handshakeSucceeded = false, gattStatus = 133)
                }
                4 -> {
                    phase3Reached.complete(Unit)
                    MeshtasticBleRepository.GattSessionOutcome(handshakeSucceeded = false, gattStatus = 133)
                }
                else -> {
                    // Wait until retryConnectionNow() interrupts or disconnect() cancels
                    kotlinx.coroutines.delay(5_000L)
                    MeshtasticBleRepository.GattSessionOutcome(handshakeSucceeded = false, gattStatus = 133)
                }
            }
        }

        repo.connectToDevice(
            DiscoveredMeshtasticDevice(
                address = "AA:BB:CC:DD:EE:FF",
                name = "Heltec-Base",
                rssiDbm = -64
            )
        )

        phase2Reached.await()
        phase3Reached.await()

        assertTrue(recordedDelays.contains(MeshtasticBleRepository.GATT_CLOSE_SETTLE_MS))
        assertTrue(scanPulses.any { it.first == "AA:BB:CC:DD:EE:FF" && it.second == 3_000L })

        val firehoseAlerts = repo.packetFirehose.value.filter { it.isSystemAlert }
        assertTrue(firehoseAlerts.isNotEmpty())
        assertEquals(MeshtasticBleRepository.DISCONNECT_FIREHOSE_MESSAGE, firehoseAlerts.last().decodedSummary)

        // Reset via Bluetooth adapter STATE_ON and retryConnectionNow
        repo.handleBluetoothAdapterStateChangedForTest(BluetoothAdapter.STATE_OFF)
        assertFalse(repo.uiState.value.isBluetoothEnabled)
        repo.handleBluetoothAdapterStateChangedForTest(BluetoothAdapter.STATE_ON)
        assertTrue(repo.uiState.value.isBluetoothEnabled)
        assertEquals(BleReconnectPhase.FAST_RECOVERY, repo.uiState.value.reconnectPhase)

        repo.retryConnectionNow()
        assertEquals(BleReconnectPhase.FAST_RECOVERY, repo.uiState.value.reconnectPhase)

        // Explicit disconnect cancels shouldAutoReconnect
        repo.disconnect()
        assertFalse(repo.uiState.value.shouldAutoReconnect)
        assertEquals(BleConnectionStatus.OFFLINE, repo.uiState.value.status)

        repo.close()
        scope.coroutineContext[Job]?.cancelAndJoin()
    }

    @Test
    fun notificationPrefsRepository_persistsBleAlertPreferencesAndPresets(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefsFile = File(context.filesDir, "test_ble_alerts_${System.nanoTime()}.preferences_pb")
        prefsFile.delete()

        val scope1 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val ds1 = PreferenceDataStoreFactory.create(scope = scope1) { prefsFile }
        val repo1 = NotificationPrefsRepository(dataStore = ds1, scope = scope1)

        val defaults = repo1.bleAlertPreferencesFlow.first()
        assertTrue(defaults.disconnectBannerEnabled)
        assertTrue(defaults.disconnectSoundEnabled)
        assertTrue(defaults.disconnectVibrationEnabled)
        assertEquals(BleAlertPreset.FULL_ALERT, defaults.activePreset)

        repo1.updateBleAlertPreferences { it.applyPreset(BleAlertPreset.VIBRATE_ONLY) }
        val vibOnly = repo1.bleAlertPreferencesFlow.first()
        assertTrue(vibOnly.disconnectBannerEnabled)
        assertFalse(vibOnly.disconnectSoundEnabled)
        assertTrue(vibOnly.disconnectVibrationEnabled)
        assertEquals(BleAlertPreset.VIBRATE_ONLY, vibOnly.activePreset)

        repo1.updateBleAlertPreferences { it.applyPreset(BleAlertPreset.OFF) }
        scope1.coroutineContext[Job]?.cancelAndJoin()

        val scope2 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val ds2 = PreferenceDataStoreFactory.create(scope = scope2) { prefsFile }
        val repo2 = NotificationPrefsRepository(dataStore = ds2, scope = scope2)
        val reloaded = repo2.bleAlertPreferencesFlow.first()
        assertFalse(reloaded.disconnectBannerEnabled)
        assertEquals(BleAlertPreset.OFF, reloaded.activePreset)
        scope2.coroutineContext[Job]?.cancelAndJoin()
        prefsFile.delete()
    }

    @Test
    fun foregroundService_registersFourChannelsAndBuildsCrimsonLayerAAndLayerBWithCooldown() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val nm = context.getSystemService(NotificationManager::class.java)
        MeshBleForegroundService.resetDisconnectCooldownForTest()
        MeshBleForegroundService.ensureNotificationChannels(context, nm)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val chSoundVib = nm.getNotificationChannel(MeshBleForegroundService.CHANNEL_DISCONNECT_SOUND_VIB)
            val chSoundOnly = nm.getNotificationChannel(MeshBleForegroundService.CHANNEL_DISCONNECT_SOUND_ONLY)
            val chVibOnly = nm.getNotificationChannel(MeshBleForegroundService.CHANNEL_DISCONNECT_VIB_ONLY)
            val chSilent = nm.getNotificationChannel(MeshBleForegroundService.CHANNEL_DISCONNECT_SILENT)

            assertNotNull(chSoundVib)
            assertNotNull(chSoundOnly)
            assertNotNull(chVibOnly)
            assertNotNull(chSilent)
            assertEquals(NotificationManager.IMPORTANCE_HIGH, chSoundVib.importance)
            assertEquals(NotificationManager.IMPORTANCE_HIGH, chSoundOnly.importance)
            assertEquals(NotificationManager.IMPORTANCE_HIGH, chVibOnly.importance)
            assertEquals(NotificationManager.IMPORTANCE_HIGH, chSilent.importance)
            assertNotNull(chSoundVib.sound)
            assertTrue(chSoundVib.shouldVibrate())
            assertArrayEquals(BleAlertPreferences.DISCONNECT_VIBRATION_PATTERN, chSoundVib.vibrationPattern)
            assertNotNull(chSoundOnly.sound)
            assertFalse(chSoundOnly.shouldVibrate())
            assertNull(chVibOnly.sound)
            assertTrue(chVibOnly.shouldVibrate())
            assertNull(chSilent.sound)
            assertFalse(chSilent.shouldVibrate())
        }

        assertEquals(
            MeshBleForegroundService.CHANNEL_DISCONNECT_SOUND_VIB,
            MeshBleForegroundService.selectDisconnectChannelId(BleAlertPreferences(true, true, true))
        )
        assertEquals(
            MeshBleForegroundService.CHANNEL_DISCONNECT_SOUND_ONLY,
            MeshBleForegroundService.selectDisconnectChannelId(BleAlertPreferences(true, true, false))
        )
        assertEquals(
            MeshBleForegroundService.CHANNEL_DISCONNECT_VIB_ONLY,
            MeshBleForegroundService.selectDisconnectChannelId(BleAlertPreferences(true, false, true))
        )
        assertEquals(
            MeshBleForegroundService.CHANNEL_DISCONNECT_SILENT,
            MeshBleForegroundService.selectDisconnectChannelId(BleAlertPreferences(true, false, false))
        )
        assertNull(
            MeshBleForegroundService.selectDisconnectChannelId(BleAlertPreferences(false, true, true))
        )

        // Connected Layer A format
        val connectedState = BleSyncUiState(
            status = BleConnectionStatus.CONNECTED,
            connectedDeviceName = "Station-Alpha",
            connectedShortName = "ALFA",
            localTempCelsius = 20.0f, // 68.0°F
            localVoltage = 4.12f,
            currentNoiseFloorDbm = -109
        )
        val connectedNotif = MeshBleForegroundService.buildNotification(
            context = context,
            bleState = connectedState,
            packetFirehose = emptyList(),
            config = PersistentNotificationConfig(),
            surveyState = SurveyTrailState()
        )
        val connectedShadow = Shadows.shadowOf(connectedNotif)
        val collapsedText = connectedShadow.contentText.toString()
        assertTrue(collapsedText.startsWith("BLE: ALFA"))
        assertTrue(collapsedText.contains("68.0°F"))
        assertTrue(collapsedText.contains("4.12V"))
        assertTrue(collapsedText.contains("Noise -109 dBm"))

        // Reconnecting Layer A Crimson notification
        val reconnectingState = BleSyncUiState(
            status = BleConnectionStatus.RECONNECTING,
            connectedDeviceName = "Station-Alpha",
            connectedShortName = "ALFA",
            reconnectAttempt = 3,
            retryCountdownSeconds = 2,
            reconnectPhase = BleReconnectPhase.FAST_RECOVERY,
            disconnectDetectedAtMs = 10_000L
        )
        val disconnectedNotif = MeshBleForegroundService.buildNotification(
            context = context,
            bleState = reconnectingState,
            packetFirehose = emptyList(),
            config = PersistentNotificationConfig(),
            surveyState = SurveyTrailState()
        )
        val discShadow = Shadows.shadowOf(disconnectedNotif)
        assertEquals(MeshBleForegroundService.DISCONNECTED_LAYER_A_TITLE, discShadow.contentTitle.toString())
        assertTrue(discShadow.contentText.toString().contains("Attempt #3"))
        assertEquals(MeshBleForegroundService.CRIMSON_ALERT_COLOR, disconnectedNotif.color)
        assertTrue(disconnectedNotif.extras.getBoolean(Notification.EXTRA_COLORIZED, false))
        val actionTitles = disconnectedNotif.actions.map { it.title.toString() }
        assertTrue(actionTitles.contains("Retry Now"))
        assertTrue(actionTitles.contains("Stop"))

        // Layer B cooldown and auto-cancel
        val shadowNm = Shadows.shadowOf(nm)
        val posted1 = MeshBleForegroundService.evaluateAndDispatchDisconnectBanner(
            context = context,
            notificationManager = nm,
            bleState = reconnectingState,
            alertPrefs = BleAlertPreferences(),
            nowMs = 100_000L
        )
        assertTrue(posted1)
        assertNotNull(shadowNm.getNotification(MeshBleForegroundService.DISCONNECT_ALERT_ID))

        // Within 45s cooldown -> suppressed
        val postedWithinCooldown = MeshBleForegroundService.evaluateAndDispatchDisconnectBanner(
            context = context,
            notificationManager = nm,
            bleState = reconnectingState.copy(reconnectAttempt = 4),
            alertPrefs = BleAlertPreferences(),
            nowMs = 120_000L
        )
        assertFalse(postedWithinCooldown)

        // After 45s cooldown -> posts again
        val postedAfterCooldown = MeshBleForegroundService.evaluateAndDispatchDisconnectBanner(
            context = context,
            notificationManager = nm,
            bleState = reconnectingState.copy(reconnectAttempt = 8),
            alertPrefs = BleAlertPreferences(),
            nowMs = 150_000L
        )
        assertTrue(postedAfterCooldown)

        // Connected cancels Layer B immediately
        MeshBleForegroundService.evaluateAndDispatchDisconnectBanner(
            context = context,
            notificationManager = nm,
            bleState = connectedState,
            alertPrefs = BleAlertPreferences(),
            nowMs = 151_000L
        )
        assertNull(shadowNm.getNotification(MeshBleForegroundService.DISCONNECT_ALERT_ID))
    }

    @Test
    fun bleDisconnectAlertsCard_disablesSubTogglesWhenBannerOffAndAppliesPreset() {
        var appliedPreset: BleAlertPreset? = null

        composeRule.setContent {
            HorizonTheme {
                BleDisconnectAlertsCard(
                    prefs = BleAlertPreferences(
                        disconnectBannerEnabled = false,
                        disconnectSoundEnabled = true,
                        disconnectVibrationEnabled = true
                    ),
                    actions = BleAlertSettingsActions(
                        onApplyPreset = { appliedPreset = it }
                    )
                )
            }
        }

        composeRule.onNodeWithTag("ble_disconnect_alerts_card").assertIsDisplayed()
        composeRule.onNodeWithTag("ble_alert_switch_banner").assertIsEnabled()
        composeRule.onNodeWithTag("ble_alert_switch_sound").assertIsNotEnabled()
        composeRule.onNodeWithTag("ble_alert_switch_vibration").assertIsNotEnabled()
        composeRule.onNodeWithTag(BleAlertPreset.VIBRATE_ONLY.tag).performClick()
        assertEquals(BleAlertPreset.VIBRATE_ONLY, appliedPreset)
    }

    @Test
    fun reconnectingHudBadgeAndTickerAndRetryButton_renderAndInvokeRetryNow() {
        var retryTappedCount = 0
        var liveSyncOpenedCount = 0

        val alertEvent = LivePacketEvent(
            id = 99L,
            timestampMs = 1_730_000_000_000L,
            fromNodeNum = 0,
            fromDisplayName = "Heltec-Base",
            toNodeNum = 0,
            portNum = -1,
            portName = "BLE_LINK",
            rxSnr = null,
            rxRssi = null,
            hopStart = null,
            hopLimit = null,
            decodedSummary = MeshtasticBleRepository.DISCONNECT_FIREHOSE_MESSAGE,
            isRoutingError = false,
            routingErrorName = null,
            rawHex = "",
            rawBase64 = "",
            wireFieldBreakdown = listOf("BLE link dropped"),
            isSystemAlert = true
        )

        val marquee = buildTickerMarqueeText(
            events = listOf(alertEvent),
            allNodes = emptyList(),
            nowMs = 1_730_000_002_000L,
            isConnected = false,
            isReconnecting = true
        )
        assertTrue(marquee.contains(MeshtasticBleRepository.DISCONNECT_FIREHOSE_MESSAGE))

        composeRule.setContent {
            HorizonTheme {
                val reconnecting = BleSyncUiState(
                    status = BleConnectionStatus.RECONNECTING,
                    reconnectAttempt = 3,
                    retryCountdownSeconds = 3,
                    reconnectPhase = BleReconnectPhase.FAST_RECOVERY,
                    savedRadio = SavedBleRadio("AA:BB:CC:DD:EE:FF", "Heltec-Base", "HB")
                )
                androidx.compose.foundation.layout.Column(
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    MergedHorizonStatusPill(
                        isOfflineOnlyMode = false,
                        isOfflineDownloading = false,
                        onOpenOfflineMaps = {},
                        liveSyncStatus = LiveSyncStatus.OFFLINE,
                        onOpenLiveSync = { liveSyncOpenedCount++ },
                        bleSyncState = reconnecting,
                        onRetryBleNow = { retryTappedCount++ }
                    )
                    LiveNodeTickerBar(
                        packetFirehose = listOf(alertEvent),
                        allNodes = emptyList(),
                        lastPacketTimestampMs = alertEvent.timestampMs,
                        bleSyncState = reconnecting,
                        liveSyncState = LiveSyncUiState(),
                        onClick = {},
                        applyStatusBarPadding = false
                    )
                    BleRadioSyncSection(
                        bleState = reconnecting,
                        myRadioNode = null,
                        actions = BleSyncActions(onRetryNow = { retryTappedCount++ }),
                        onCenterDone = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("live_sync_toolbar_badge")
            .assertIsDisplayed()
            .assertTextContains("BLE: Reconnecting #3")
            .performClick()
        assertEquals(1, retryTappedCount)
        assertEquals(0, liveSyncOpenedCount)

        composeRule.onNodeWithTag("live_ticker_timer_text")
            .assertTextContains("Reconnecting #3")
        composeRule.onNodeWithTag("live_ticker_marquee_text")
            .assertTextContains(MeshtasticBleRepository.DISCONNECT_FIREHOSE_MESSAGE, substring = true)

        composeRule.onNodeWithTag("ble_retry_now_button")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertEquals(2, retryTappedCount)
    }

    @Test
    fun packetFirehoseSheet_displaysDisconnectSystemAlertWithAlertBadge() {
        val alertEvent = LivePacketEvent(
            id = 501L,
            timestampMs = 1_730_000_000_000L,
            fromNodeNum = 0,
            fromDisplayName = "Erie-Base",
            toNodeNum = 0,
            portNum = -1,
            portName = "BLE_LINK",
            rxSnr = null,
            rxRssi = null,
            hopStart = null,
            hopLimit = null,
            decodedSummary = MeshtasticBleRepository.DISCONNECT_FIREHOSE_MESSAGE,
            isRoutingError = false,
            routingErrorName = null,
            rawHex = "",
            rawBase64 = "",
            wireFieldBreakdown = listOf("BLE GATT link dropped"),
            isSystemAlert = true
        )

        composeRule.setContent {
            HorizonTheme {
                PacketFirehoseSheet(
                    packetFirehose = listOf(alertEvent),
                    firmwareLogs = emptyList(),
                    allNodes = emptyList(),
                    onClearPackets = {},
                    onClearFirmwareLogs = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("firehose_packet_card_501").assertIsDisplayed()
        composeRule.onNodeWithText("ALERT").assertIsDisplayed()
        composeRule.onNodeWithText(MeshtasticBleRepository.DISCONNECT_FIREHOSE_MESSAGE).assertIsDisplayed()
    }
}
