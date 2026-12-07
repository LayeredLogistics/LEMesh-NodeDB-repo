package us.lemesh.nodedb.feature.rfplanner.bridge

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.BleConnectionStatus
import us.lemesh.nodedb.data.MeshAppRuntime
import us.lemesh.nodedb.data.MeshChannelConfig
import us.lemesh.nodedb.data.MeshCommsRepository
import us.lemesh.nodedb.data.MeshMessageEntity
import us.lemesh.nodedb.data.MeshNode

/**
 * Explicit non-exported [BroadcastReceiver] handling inline Quick Reply ([RemoteInput])
 * and Mark as Read actions dispatched directly from Meshtastic message notifications.
 */
class MeshMessageNotificationReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent == null) return
        val action = intent.action ?: return
        if (action != MeshMessageNotificationManager.ACTION_QUICK_REPLY &&
            action != MeshMessageNotificationManager.ACTION_MARK_READ
        ) {
            return
        }

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        receiverScope.launch {
            try {
                handleAction(appContext = appContext, intent = intent)
            } finally {
                pendingResult.finish()
            }
        }
    }

    internal suspend fun handleAction(
        appContext: Context,
        intent: Intent,
        commsRepositoryOverride: MeshCommsRepository? = null,
        isBleConnectedOverride: Boolean? = null,
        nodesOverride: List<MeshNode>? = null,
        channelsOverride: List<MeshChannelConfig>? = null,
        selfDisplayNameOverride: String? = null,
        notificationManagerOverride: NotificationManager? = null
    ) {
        val conversationKey = intent.getStringExtra(MeshMessageNotificationManager.EXTRA_CONVERSATION_KEY)
            ?.takeIf { it.isNotBlank() }
            ?: return
        val notificationManager = notificationManagerOverride
            ?: appContext.getSystemService(NotificationManager::class.java)
            ?: return

        val runtime = if (commsRepositoryOverride == null) MeshAppRuntime.get(appContext) else null
        val commsRepo = commsRepositoryOverride ?: runtime!!.commsRepository
        val nodes = nodesOverride
            ?: runCatching { runtime!!.nodePersistenceRepository.getAllNodesOnce() }.getOrDefault(emptyList())
        val channels = channelsOverride
            ?: runtime?.bleRepository?.channels?.value
            ?: listOf(MeshChannelConfig.DEFAULT_PRIMARY)
        val selfLabel = selfDisplayNameOverride
            ?: runtime?.bleRepository?.uiState?.value?.connectedShortName

        when (intent.action) {
            MeshMessageNotificationManager.ACTION_MARK_READ -> {
                commsRepo.markConversationRead(conversationKey)
                val remainingUnread = commsRepo.getAllUnreadIncomingMessages()
                MeshMessageNotificationManager.cancelConversationNotification(
                    context = appContext,
                    notificationManager = notificationManager,
                    conversationKey = conversationKey,
                    remainingUnreadMessages = remainingUnread,
                    nodes = nodes,
                    channels = channels
                )
            }

            MeshMessageNotificationManager.ACTION_QUICK_REPLY -> {
                val rawReply = RemoteInput.getResultsFromIntent(intent)
                    ?.getCharSequence(MeshMessageNotificationManager.KEY_QUICK_REPLY_TEXT)
                    ?.toString()
                    ?.trim()
                if (rawReply.isNullOrEmpty()) return

                val sanitizedReply = MeshMessageEntity.trimToUtf8Limit(rawReply)
                val recentBeforeRead = commsRepo.getUnreadIncomingForConversation(conversationKey)

                val isBleConnected = isBleConnectedOverride
                    ?: (runtime?.bleRepository?.uiState?.value?.status == BleConnectionStatus.CONNECTED)

                val isDm = MeshMessageEntity.isDmConversation(conversationKey)
                val dmPeer = MeshMessageEntity.parseDmPeerNodeNum(conversationKey)
                val recipientNodeNum = if (isDm && dmPeer != null) {
                    dmPeer
                } else {
                    intent.getLongExtra(
                        MeshMessageNotificationManager.EXTRA_RECIPIENT_NODE_NUM,
                        MeshMessageEntity.BROADCAST_NODE_NUM
                    )
                }
                val channelIndex = MeshMessageEntity.parseChannelIndex(conversationKey)
                    ?: intent.getIntExtra(MeshMessageNotificationManager.EXTRA_CHANNEL_INDEX, 0)

                if (!isBleConnected) {
                    val allUnread = commsRepo.getAllUnreadIncomingMessages()
                    MeshMessageNotificationManager.postQuickReplyFeedbackNotification(
                        context = appContext,
                        notificationManager = notificationManager,
                        conversationKey = conversationKey,
                        recentMessages = recentBeforeRead,
                        allUnreadMessages = allUnread,
                        nodes = nodes,
                        channels = channels,
                        replyErrorText = appContext.getString(R.string.notif_message_reply_failed_offline),
                        selfDisplayName = selfLabel
                    )
                    return
                }

                val sendResult = runCatching {
                    commsRepo.sendTextMessage(
                        text = sanitizedReply,
                        recipientNodeNum = recipientNodeNum,
                        channelIndex = channelIndex
                    )
                }

                if (sendResult.isSuccess) {
                    commsRepo.markConversationRead(conversationKey, emitReadEvent = false)
                    val remainingUnread = commsRepo.getAllUnreadIncomingMessages()
                    MeshMessageNotificationManager.postQuickReplyFeedbackNotification(
                        context = appContext,
                        notificationManager = notificationManager,
                        conversationKey = conversationKey,
                        recentMessages = recentBeforeRead,
                        allUnreadMessages = remainingUnread,
                        nodes = nodes,
                        channels = channels,
                        appendedLocalReplyText = sanitizedReply,
                        selfDisplayName = selfLabel
                    )
                } else {
                    val allUnread = commsRepo.getAllUnreadIncomingMessages()
                    MeshMessageNotificationManager.postQuickReplyFeedbackNotification(
                        context = appContext,
                        notificationManager = notificationManager,
                        conversationKey = conversationKey,
                        recentMessages = recentBeforeRead,
                        allUnreadMessages = allUnread,
                        nodes = nodes,
                        channels = channels,
                        replyErrorText = appContext.getString(R.string.notif_message_reply_failed_generic),
                        selfDisplayName = selfLabel
                    )
                }
            }
        }
    }

    companion object {
        private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
