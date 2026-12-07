package us.lemesh.nodedb

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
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
import org.meshtastic.proto.FromRadio
import org.meshtastic.proto.MeshPacket
import org.meshtastic.proto.MyNodeInfo
import org.meshtastic.proto.PortNum
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import us.lemesh.nodedb.data.BleAlertPreferences
import us.lemesh.nodedb.data.BleConnectionStatus
import us.lemesh.nodedb.data.BleSyncUiState
import us.lemesh.nodedb.data.MeshChannelConfig
import us.lemesh.nodedb.data.MeshCommsRepository
import us.lemesh.nodedb.data.MeshMessageEntity
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.MeshtasticBleRepository
import us.lemesh.nodedb.data.NotificationPrefsRepository
import us.lemesh.nodedb.data.RfPlannerDatabase
import us.lemesh.nodedb.feature.rfplanner.bridge.MeshMessageNotificationManager
import us.lemesh.nodedb.feature.rfplanner.bridge.MeshMessageNotificationReceiver
import us.lemesh.nodedb.ui.BleAlertSettingsActions
import us.lemesh.nodedb.ui.BleConnectionAndAlertsContent
import us.lemesh.nodedb.ui.BleSyncActions
import us.lemesh.nodedb.ui.CommsThreadTab
import us.lemesh.nodedb.ui.MeshCommsSheetContent
import us.lemesh.nodedb.ui.theme.HorizonTheme
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MeshMessageNotificationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private suspend fun waitUntil(timeoutMs: Long = 2_500L, predicate: suspend () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (predicate()) return
            delay(15L)
        }
        assertTrue("Condition was not satisfied within ${timeoutMs}ms", predicate())
    }

    @Test
    fun ensureNotificationChannel_createsHighImportanceMeshMessagesChannel() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val nm = context.getSystemService(NotificationManager::class.java)

        MeshMessageNotificationManager.ensureNotificationChannel(context, nm)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = nm.getNotificationChannel(MeshMessageNotificationManager.CHANNEL_MESH_MESSAGES)
            assertNotNull(channel)
            assertEquals(NotificationManager.IMPORTANCE_HIGH, channel.importance)
            assertTrue(channel.shouldVibrate())
            assertNotNull(channel.sound)
        }
    }

    @Test
    fun postIncomingMessageNotification_postsMessagingStyleWithQuickReplyMarkReadAndGroupSummary() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val nm = app.getSystemService(NotificationManager::class.java)
        val shadowNm = Shadows.shadowOf(nm)

        val peerNum = 0x11223344L
        val dmKey = MeshMessageEntity.dmConversationKey(peerNum)
        val chKey = MeshMessageEntity.channelConversationKey(1)

        val nodes = listOf(
            MeshNode(
                id = "!11223344",
                num = peerNum,
                shortName = "BRAV",
                longName = "Bravo Relay"
            )
        )
        val channels = listOf(
            MeshChannelConfig.DEFAULT_PRIMARY,
            MeshChannelConfig(index = 1, name = "OpsNet", role = "SECONDARY")
        )

        val dmMsg = MeshMessageEntity(
            id = 1L,
            packetId = 1001L,
            conversationKey = dmKey,
            channelIndex = 0,
            senderNodeNum = peerNum,
            recipientNodeNum = 0x00000100L,
            body = "Copy from summit?",
            timestampMs = 1_750_000_000_000L,
            deliveryStatus = MeshMessageEntity.STATUS_RECEIVED,
            isOutgoing = false,
            isRead = false
        )
        val chMsg = MeshMessageEntity(
            id = 2L,
            packetId = 1002L,
            conversationKey = chKey,
            channelIndex = 1,
            senderNodeNum = peerNum,
            recipientNodeNum = MeshMessageEntity.BROADCAST_NODE_NUM,
            body = "Net check on OpsNet",
            timestampMs = 1_750_000_005_000L,
            deliveryStatus = MeshMessageEntity.STATUS_RECEIVED,
            isOutgoing = false,
            isRead = false
        )

        // Post first conversation (DM) -> single conversation, no summary yet
        val postedDm = MeshMessageNotificationManager.postIncomingMessageNotification(
            context = app,
            notificationManager = nm,
            conversationKey = dmKey,
            unreadMessagesForConversation = listOf(dmMsg),
            allUnreadMessages = listOf(dmMsg),
            nodes = nodes,
            channels = channels,
            alertPrefs = BleAlertPreferences(),
            selfDisplayName = "ALFA"
        )
        assertTrue(postedDm)
        val dmNotifId = MeshMessageNotificationManager.notificationIdForConversation(dmKey)
        val dmNotification = shadowNm.getNotification(dmNotifId)
        assertNotNull(dmNotification)
        assertEquals(MeshMessageNotificationManager.GROUP_KEY_MESH_MESSAGES, dmNotification.group)
        assertNull(shadowNm.getNotification(MeshMessageNotificationManager.SUMMARY_NOTIFICATION_ID))

        // Verify MessagingStyle extracted cleanly
        val dmStyle = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(dmNotification)
        assertNotNull(dmStyle)
        assertFalse(dmStyle!!.isGroupConversation)
        assertEquals(1, dmStyle.messages.size)
        assertEquals("Copy from summit?", dmStyle.messages.first().text.toString())

        // Verify content intent carries EXTRA_CONVERSATION_KEY -> MainActivity
        val contentIntent = Shadows.shadowOf(dmNotification.contentIntent).savedIntent
        assertEquals(MainActivity::class.java.name, contentIntent.component?.className)
        assertEquals(dmKey, contentIntent.getStringExtra(MeshMessageNotificationManager.EXTRA_CONVERSATION_KEY))

        // Verify inline Reply action with RemoteInput and Mark as Read action
        val actions = dmNotification.actions
        assertNotNull(actions)
        assertEquals(2, actions.size)

        val replyAction = actions[0]
        assertEquals(app.getString(R.string.notif_action_reply), replyAction.title.toString())
        assertNotNull(replyAction.remoteInputs)
        assertEquals(1, replyAction.remoteInputs.size)
        assertEquals(
            MeshMessageNotificationManager.KEY_QUICK_REPLY_TEXT,
            replyAction.remoteInputs[0].resultKey
        )
        val replyBroadcastIntent = Shadows.shadowOf(replyAction.actionIntent).savedIntent
        assertEquals(MeshMessageNotificationManager.ACTION_QUICK_REPLY, replyBroadcastIntent.action)
        assertEquals(dmKey, replyBroadcastIntent.getStringExtra(MeshMessageNotificationManager.EXTRA_CONVERSATION_KEY))
        assertEquals(peerNum, replyBroadcastIntent.getLongExtra(MeshMessageNotificationManager.EXTRA_RECIPIENT_NODE_NUM, -1L))

        val markReadAction = actions[1]
        assertEquals(app.getString(R.string.notif_action_mark_read), markReadAction.title.toString())
        val markReadBroadcastIntent = Shadows.shadowOf(markReadAction.actionIntent).savedIntent
        assertEquals(MeshMessageNotificationManager.ACTION_MARK_READ, markReadBroadcastIntent.action)
        assertEquals(dmKey, markReadBroadcastIntent.getStringExtra(MeshMessageNotificationManager.EXTRA_CONVERSATION_KEY))

        // Post second conversation (Channel) -> group summary should now appear
        val postedCh = MeshMessageNotificationManager.postIncomingMessageNotification(
            context = app,
            notificationManager = nm,
            conversationKey = chKey,
            unreadMessagesForConversation = listOf(chMsg),
            allUnreadMessages = listOf(dmMsg, chMsg),
            nodes = nodes,
            channels = channels,
            alertPrefs = BleAlertPreferences(),
            selfDisplayName = "ALFA"
        )
        assertTrue(postedCh)
        val chNotifId = MeshMessageNotificationManager.notificationIdForConversation(chKey)
        val chNotification = shadowNm.getNotification(chNotifId)
        assertNotNull(chNotification)
        val chStyle = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(chNotification)
        assertNotNull(chStyle)
        assertTrue(chStyle!!.isGroupConversation)
        assertEquals("OpsNet (Ch 1)", chStyle.conversationTitle?.toString())

        val summaryNotification = shadowNm.getNotification(MeshMessageNotificationManager.SUMMARY_NOTIFICATION_ID)
        assertNotNull(summaryNotification)
        assertTrue((summaryNotification.flags and Notification.FLAG_GROUP_SUMMARY) != 0)

        // Cancelling one conversation drops distinct unread conversations below 2 -> summary cancels too
        MeshMessageNotificationManager.cancelConversationNotification(
            context = app,
            notificationManager = nm,
            conversationKey = dmKey,
            remainingUnreadMessages = listOf(chMsg),
            nodes = nodes,
            channels = channels
        )
        assertNull(shadowNm.getNotification(dmNotifId))
        assertNull(shadowNm.getNotification(MeshMessageNotificationManager.SUMMARY_NOTIFICATION_ID))
    }

    @Test
    fun messageNotifications_respectMuteAllAndToggleAndPersistInDataStore(): Unit = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val nm = app.getSystemService(NotificationManager::class.java)

        assertTrue(MeshMessageNotificationManager.shouldNotifyIncomingMessage(BleAlertPreferences()))
        assertFalse(
            MeshMessageNotificationManager.shouldNotifyIncomingMessage(
                BleAlertPreferences(muteAllAlerts = true, messageNotificationsEnabled = true)
            )
        )
        assertFalse(
            MeshMessageNotificationManager.shouldNotifyIncomingMessage(
                BleAlertPreferences(muteAllAlerts = false, messageNotificationsEnabled = false)
            )
        )

        val msg = MeshMessageEntity(
            id = 10L,
            packetId = 9001L,
            conversationKey = MeshMessageEntity.channelConversationKey(0),
            channelIndex = 0,
            senderNodeNum = 0x55667788L,
            recipientNodeNum = MeshMessageEntity.BROADCAST_NODE_NUM,
            body = "Suppressed alert test",
            timestampMs = 1_750_000_010_000L,
            deliveryStatus = MeshMessageEntity.STATUS_RECEIVED,
            isOutgoing = false,
            isRead = false
        )
        assertFalse(
            MeshMessageNotificationManager.postIncomingMessageNotification(
                context = app,
                notificationManager = nm,
                conversationKey = msg.conversationKey,
                unreadMessagesForConversation = listOf(msg),
                allUnreadMessages = listOf(msg),
                nodes = emptyList(),
                channels = listOf(MeshChannelConfig.DEFAULT_PRIMARY),
                alertPrefs = BleAlertPreferences(messageNotificationsEnabled = false)
            )
        )

        // Verify DataStore persistence
        val prefsFile = File(app.filesDir, "test_msg_notif_prefs_${System.nanoTime()}.preferences_pb")
        prefsFile.delete()
        val scope1 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val ds1 = PreferenceDataStoreFactory.create(scope = scope1) { prefsFile }
        val repo1 = NotificationPrefsRepository(dataStore = ds1, scope = scope1)
        assertTrue(repo1.bleAlertPreferencesFlow.first().messageNotificationsEnabled)

        repo1.setMessageNotificationsEnabled(false)
        waitUntil { !repo1.bleAlertPreferencesFlow.first().messageNotificationsEnabled }
        scope1.coroutineContext[Job]?.cancelAndJoin()

        val scope2 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val ds2 = PreferenceDataStoreFactory.create(scope = scope2) { prefsFile }
        val repo2 = NotificationPrefsRepository(dataStore = ds2, scope = scope2)
        assertFalse(repo2.bleAlertPreferencesFlow.first().messageNotificationsEnabled)
        scope2.coroutineContext[Job]?.cancelAndJoin()
        prefsFile.delete()
    }

    @Test
    fun meshCommsRepository_emitsUnreadAlertsFiltersOpenThreadAndSelfEchoesAndEmitsReadEvents(): Unit = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(app, RfPlannerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val bleRepo = MeshtasticBleRepository(context = null)
        val myNodeNum = 0x00000100
        bleRepo.processIncomingFromRadioBytesForTest(
            FromRadio.ADAPTER.encode(FromRadio(my_info = MyNodeInfo(my_node_num = myNodeNum))),
            nowMs = 1_000L
        )
        val commsRepo = MeshCommsRepository(
            dao = db.meshMessageDao(),
            bleRepository = bleRepo,
            scope = scope,
            clockMs = { 1_750_000_020_000L }
        )

        val notified = mutableListOf<MeshMessageEntity>()
        val readEvents = mutableListOf<String>()
        val collectJob1 = scope.launch { commsRepo.incomingUnreadNotifications.collect { notified += it } }
        val collectJob2 = scope.launch { commsRepo.conversationReadEvents.collect { readEvents += it } }

        try {
            val peerNum = 0x22334455
            val dmKey = MeshMessageEntity.dmConversationKey(peerNum.toLong())
            val ch0Key = MeshMessageEntity.channelConversationKey(0)

            // 1. Incoming DM while no thread open -> emits unread notification
            bleRepo.processIncomingFromRadioBytesForTest(
                FromRadio.ADAPTER.encode(
                    FromRadio(
                        packet = MeshPacket(
                            id = 501,
                            from = peerNum,
                            to = myNodeNum,
                            channel = 0,
                            decoded = Data(
                                portnum = PortNum.TEXT_MESSAGE_APP,
                                payload = "Inbound DM".encodeToByteArray().toByteString()
                            )
                        )
                    )
                ),
                nowMs = 2_000L
            )
            waitUntil { notified.size == 1 }
            assertEquals(dmKey, notified.last().conversationKey)
            assertEquals("Inbound DM", notified.last().body)

            // 2. Self-echo on Channel 0 -> ignored (no notification)
            bleRepo.processIncomingFromRadioBytesForTest(
                FromRadio.ADAPTER.encode(
                    FromRadio(
                        packet = MeshPacket(
                            id = 502,
                            from = myNodeNum,
                            to = MeshMessageEntity.BROADCAST_NODE_NUM.toInt(),
                            channel = 0,
                            decoded = Data(
                                portnum = PortNum.TEXT_MESSAGE_APP,
                                payload = "My own echo".encodeToByteArray().toByteString()
                            )
                        )
                    )
                ),
                nowMs = 3_000L
            )
            delay(80L)
            assertEquals(1, notified.size)

            // 3. Open DM thread -> emits read event, and next DM in that open thread does NOT notify
            commsRepo.setActiveOpenConversation(dmKey)
            waitUntil { readEvents.contains(dmKey) }

            bleRepo.processIncomingFromRadioBytesForTest(
                FromRadio.ADAPTER.encode(
                    FromRadio(
                        packet = MeshPacket(
                            id = 503,
                            from = peerNum,
                            to = myNodeNum,
                            channel = 0,
                            decoded = Data(
                                portnum = PortNum.TEXT_MESSAGE_APP,
                                payload = "While thread open".encodeToByteArray().toByteString()
                            )
                        )
                    )
                ),
                nowMs = 4_000L
            )
            waitUntil { commsRepo.observeMessages(dmKey).first().size == 2 }
            assertEquals(1, notified.size)

            // 4. Meanwhile, incoming message on Channel 0 (different thread) DOES notify
            bleRepo.processIncomingFromRadioBytesForTest(
                FromRadio.ADAPTER.encode(
                    FromRadio(
                        packet = MeshPacket(
                            id = 504,
                            from = peerNum,
                            to = MeshMessageEntity.BROADCAST_NODE_NUM.toInt(),
                            channel = 0,
                            decoded = Data(
                                portnum = PortNum.TEXT_MESSAGE_APP,
                                payload = "Channel ping".encodeToByteArray().toByteString()
                            )
                        )
                    )
                ),
                nowMs = 5_000L
            )
            waitUntil { notified.size == 2 }
            assertEquals(ch0Key, notified.last().conversationKey)

            // 5. markConversationRead with emitReadEvent = false does NOT emit read event
            val readCountBefore = readEvents.size
            commsRepo.markConversationRead(ch0Key, emitReadEvent = false)
            delay(50L)
            assertEquals(readCountBefore, readEvents.size)
            assertTrue(commsRepo.getUnreadIncomingForConversation(ch0Key).isEmpty())
        } finally {
            collectJob1.cancel()
            collectJob2.cancel()
            scope.coroutineContext[Job]?.cancelAndJoin()
            db.close()
        }
    }

    @Test
    fun notificationReceiver_handlesMarkReadAndQuickReplyConnectedAndOffline(): Unit = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val nm = app.getSystemService(NotificationManager::class.java)
        val shadowNm = Shadows.shadowOf(nm)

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
            FromRadio.ADAPTER.encode(FromRadio(my_info = MyNodeInfo(my_node_num = 0x00000100))),
            nowMs = 1_000L
        )
        val commsRepo = MeshCommsRepository(
            dao = db.meshMessageDao(),
            bleRepository = bleRepo,
            scope = scope,
            clockMs = { 1_750_000_050_000L }
        )

        val peerNum = 0x33445566L
        val dmKey = MeshMessageEntity.dmConversationKey(peerNum)
        val chKey = MeshMessageEntity.channelConversationKey(0)
        val nodes = listOf(MeshNode(id = "!33445566", num = peerNum, shortName = "ECHO", longName = "Echo Base"))
        val channels = listOf(MeshChannelConfig.DEFAULT_PRIMARY)

        try {
            // Seed unread messages in DM and Channel 0
            val dmInbound = MeshMessageEntity(
                packetId = 7001L,
                conversationKey = dmKey,
                channelIndex = 0,
                senderNodeNum = peerNum,
                recipientNodeNum = 0x00000100L,
                body = "Need status update",
                timestampMs = 1_750_000_040_000L,
                deliveryStatus = MeshMessageEntity.STATUS_RECEIVED,
                isOutgoing = false,
                isRead = false
            )
            val chInbound = MeshMessageEntity(
                packetId = 7002L,
                conversationKey = chKey,
                channelIndex = 0,
                senderNodeNum = peerNum,
                recipientNodeNum = MeshMessageEntity.BROADCAST_NODE_NUM,
                body = "All stations check in",
                timestampMs = 1_750_000_041_000L,
                deliveryStatus = MeshMessageEntity.STATUS_RECEIVED,
                isOutgoing = false,
                isRead = false
            )
            db.meshMessageDao().insertMessage(dmInbound)
            db.meshMessageDao().insertMessage(chInbound)

            MeshMessageNotificationManager.postIncomingMessageNotification(
                context = app,
                notificationManager = nm,
                conversationKey = dmKey,
                unreadMessagesForConversation = commsRepo.getUnreadIncomingForConversation(dmKey),
                allUnreadMessages = commsRepo.getAllUnreadIncomingMessages(),
                nodes = nodes,
                channels = channels,
                alertPrefs = BleAlertPreferences(),
                selfDisplayName = "ALFA"
            )
            MeshMessageNotificationManager.postIncomingMessageNotification(
                context = app,
                notificationManager = nm,
                conversationKey = chKey,
                unreadMessagesForConversation = commsRepo.getUnreadIncomingForConversation(chKey),
                allUnreadMessages = commsRepo.getAllUnreadIncomingMessages(),
                nodes = nodes,
                channels = channels,
                alertPrefs = BleAlertPreferences(),
                selfDisplayName = "ALFA"
            )

            val receiver = MeshMessageNotificationReceiver()

            // 1. Quick Reply when BLE is OFFLINE -> posts silent error feedback, does NOT send payload or clear unread
            val offlineReplyIntent = Intent(app, MeshMessageNotificationReceiver::class.java).apply {
                action = MeshMessageNotificationManager.ACTION_QUICK_REPLY
                putExtra(MeshMessageNotificationManager.EXTRA_CONVERSATION_KEY, dmKey)
                putExtra(MeshMessageNotificationManager.EXTRA_RECIPIENT_NODE_NUM, peerNum)
                putExtra(MeshMessageNotificationManager.EXTRA_CHANNEL_INDEX, 0)
            }
            RemoteInput.addResultsToIntent(
                arrayOf(RemoteInput.Builder(MeshMessageNotificationManager.KEY_QUICK_REPLY_TEXT).build()),
                offlineReplyIntent,
                Bundle().apply { putCharSequence(MeshMessageNotificationManager.KEY_QUICK_REPLY_TEXT, "Roger that") }
            )
            receiver.handleAction(
                appContext = app,
                intent = offlineReplyIntent,
                commsRepositoryOverride = commsRepo,
                isBleConnectedOverride = false,
                nodesOverride = nodes,
                channelsOverride = channels,
                selfDisplayNameOverride = "ALFA",
                notificationManagerOverride = nm
            )
            assertTrue(sentPayloads.isEmpty())
            assertEquals(1, commsRepo.getUnreadIncomingForConversation(dmKey).size)
            val offlineNotif = shadowNm.getNotification(MeshMessageNotificationManager.notificationIdForConversation(dmKey))
            assertNotNull(offlineNotif)
            val offlineStyle = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(offlineNotif)
            assertNotNull(offlineStyle)
            assertTrue(
                offlineStyle!!.messages.any {
                    it.text.toString().contains(app.getString(R.string.notif_message_reply_failed_offline))
                }
            )

            // 2. Quick Reply when BLE is CONNECTED -> sends packet, persists outgoing row, marks DM read, appends sent reply
            val onlineReplyIntent = Intent(app, MeshMessageNotificationReceiver::class.java).apply {
                action = MeshMessageNotificationManager.ACTION_QUICK_REPLY
                putExtra(MeshMessageNotificationManager.EXTRA_CONVERSATION_KEY, dmKey)
                putExtra(MeshMessageNotificationManager.EXTRA_RECIPIENT_NODE_NUM, peerNum)
                putExtra(MeshMessageNotificationManager.EXTRA_CHANNEL_INDEX, 0)
            }
            RemoteInput.addResultsToIntent(
                arrayOf(RemoteInput.Builder(MeshMessageNotificationManager.KEY_QUICK_REPLY_TEXT).build()),
                onlineReplyIntent,
                Bundle().apply { putCharSequence(MeshMessageNotificationManager.KEY_QUICK_REPLY_TEXT, "All green at base") }
            )
            receiver.handleAction(
                appContext = app,
                intent = onlineReplyIntent,
                commsRepositoryOverride = commsRepo,
                isBleConnectedOverride = true,
                nodesOverride = nodes,
                channelsOverride = channels,
                selfDisplayNameOverride = "ALFA",
                notificationManagerOverride = nm
            )
            assertEquals(1, sentPayloads.size)
            val dmRows = commsRepo.observeMessages(dmKey).first()
            assertEquals(2, dmRows.size)
            assertTrue(dmRows.any { it.isOutgoing && it.body == "All green at base" })
            assertTrue(commsRepo.getUnreadIncomingForConversation(dmKey).isEmpty())

            val repliedNotif = shadowNm.getNotification(MeshMessageNotificationManager.notificationIdForConversation(dmKey))
            assertNotNull(repliedNotif)
            val repliedStyle = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(repliedNotif)
            assertNotNull(repliedStyle)
            assertTrue(repliedStyle!!.messages.any { it.text.toString() == "All green at base" })

            // 3. Mark as Read on Channel 0 -> marks channel read and cancels channel notification
            val markReadIntent = Intent(app, MeshMessageNotificationReceiver::class.java).apply {
                action = MeshMessageNotificationManager.ACTION_MARK_READ
                putExtra(MeshMessageNotificationManager.EXTRA_CONVERSATION_KEY, chKey)
            }
            receiver.handleAction(
                appContext = app,
                intent = markReadIntent,
                commsRepositoryOverride = commsRepo,
                isBleConnectedOverride = true,
                nodesOverride = nodes,
                channelsOverride = channels,
                selfDisplayNameOverride = "ALFA",
                notificationManagerOverride = nm
            )
            assertTrue(commsRepo.getUnreadIncomingForConversation(chKey).isEmpty())
            assertNull(shadowNm.getNotification(MeshMessageNotificationManager.notificationIdForConversation(chKey)))
        } finally {
            scope.coroutineContext[Job]?.cancelAndJoin()
            db.close()
        }
    }

    @Test
    fun bleAlertsSheet_rendersAndTogglesMessageNotificationsSwitch() {
        var toggledValue: Boolean? = null

        composeRule.setContent {
            HorizonTheme {
                androidx.compose.foundation.layout.Column(
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    BleConnectionAndAlertsContent(
                        bleState = BleSyncUiState(status = BleConnectionStatus.OFFLINE),
                        myRadioNode = null,
                        actions = BleSyncActions(),
                        onCenterDone = {},
                        bleAlertPrefs = BleAlertPreferences(messageNotificationsEnabled = true),
                        bleAlertActions = BleAlertSettingsActions(
                            onSetMessageNotificationsEnabled = { toggledValue = it }
                        )
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ble_message_notifs_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("ble_message_notifs_switch").performClick()
        composeRule.waitForIdle()

        assertEquals(false, toggledValue)
    }

    @Test
    fun meshCommsSheet_switchesThreadsOnDeepLinkUpdateAndShowsPermissionBannerWhenDenied() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

        val peerNum = 0x44556677L
        val peerNode = MeshNode(id = "!44556677", num = peerNum, shortName = "ZULU", longName = "Zulu Outpost")
        var currentTab by mutableStateOf(CommsThreadTab.CHANNELS)
        var currentChannel by mutableStateOf(0)
        var currentDmPeer by mutableStateOf<Long?>(null)
        val observedActiveKeys = mutableListOf<String?>()

        composeRule.setContent {
            HorizonTheme {
                MeshCommsSheetContent(
                    allNodes = listOf(peerNode),
                    selfNode = null,
                    bleSyncState = BleSyncUiState(status = BleConnectionStatus.CONNECTED),
                    channels = listOf(
                        MeshChannelConfig.DEFAULT_PRIMARY,
                        MeshChannelConfig(index = 2, name = "FieldOps", role = "SECONDARY")
                    ),
                    summaries = emptyList(),
                    observeMessages = { flowOf(emptyList()) },
                    initialTab = currentTab,
                    initialChannelIndex = currentChannel,
                    initialDmPeerNodeNum = currentDmPeer,
                    onActiveConversationChange = { observedActiveKeys += it },
                    onDismiss = {}
                )
            }
        }

        composeRule.waitForIdle()
        // Android 13+ permission banner visible when POST_NOTIFICATIONS is denied
        composeRule.onNodeWithTag("comms_notif_permission_banner").assertIsDisplayed()
        assertEquals(MeshMessageEntity.channelConversationKey(0), observedActiveKeys.lastOrNull())

        // Simulate deep-link tap to a DM thread while sheet is already open
        composeRule.runOnUiThread {
            currentTab = CommsThreadTab.DIRECT
            currentDmPeer = peerNum
        }
        composeRule.waitForIdle()
        assertEquals(MeshMessageEntity.dmConversationKey(peerNum), observedActiveKeys.lastOrNull())

        // Simulate deep-link tap to Channel 2
        composeRule.runOnUiThread {
            currentTab = CommsThreadTab.CHANNELS
            currentChannel = 2
            currentDmPeer = null
        }
        composeRule.waitForIdle()
        assertEquals(MeshMessageEntity.channelConversationKey(2), observedActiveKeys.lastOrNull())
    }
}
