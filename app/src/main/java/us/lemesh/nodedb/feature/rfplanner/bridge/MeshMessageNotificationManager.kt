package us.lemesh.nodedb.feature.rfplanner.bridge

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import us.lemesh.nodedb.MainActivity
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.BleAlertPreferences
import us.lemesh.nodedb.data.MeshChannelConfig
import us.lemesh.nodedb.data.MeshMessageEntity
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.MeshtasticBleParser
import us.lemesh.nodedb.data.MeshtasticBleRepository

/**
 * Builds, posts, updates, and cancels Android status bar notifications for incoming
 * Meshtastic direct messages and channel messages using [NotificationCompat.MessagingStyle],
 * per-conversation grouping, inline Direct Reply ([RemoteInput]), and Mark as Read actions.
 */
object MeshMessageNotificationManager {

    const val CHANNEL_MESH_MESSAGES = "mesh_messages"
    const val GROUP_KEY_MESH_MESSAGES = "us.lemesh.nodedb.group.MESH_MESSAGES"

    const val SUMMARY_NOTIFICATION_ID = 4900
    const val CONVERSATION_NOTIFICATION_ID_BASE = 5000
    private const val CONVERSATION_ID_SPAN = 1000

    const val KEY_QUICK_REPLY_TEXT = "key_mesh_quick_reply_text"
    const val ACTION_QUICK_REPLY = "us.lemesh.nodedb.action.MESH_MESSAGE_QUICK_REPLY"
    const val ACTION_MARK_READ = "us.lemesh.nodedb.action.MESH_MESSAGE_MARK_READ"

    const val EXTRA_CONVERSATION_KEY = "extra_mesh_conversation_key"
    const val EXTRA_RECIPIENT_NODE_NUM = "extra_mesh_recipient_node_num"
    const val EXTRA_CHANNEL_INDEX = "extra_mesh_channel_index"
    const val EXTRA_CONVERSATION_TITLE = "extra_mesh_conversation_title"

    const val MESSAGE_ACCENT_COLOR = 0xFF00E5FF.toInt()
    private const val MAX_MESSAGES_PER_NOTIFICATION = 8

    fun notificationIdForConversation(conversationKey: String): Int {
        val bucket = (conversationKey.hashCode() and 0x7FFFFFFF) % CONVERSATION_ID_SPAN
        return CONVERSATION_NOTIFICATION_ID_BASE + bucket
    }

    fun ensureNotificationChannel(context: Context, notificationManager: NotificationManager) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val channel = NotificationChannel(
            CHANNEL_MESH_MESSAGES,
            context.getString(R.string.notif_channel_mesh_messages_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notif_channel_mesh_messages_desc)
            setSound(Settings.System.DEFAULT_NOTIFICATION_URI, audioAttrs)
            enableVibration(true)
            setShowBadge(true)
        }
        notificationManager.createNotificationChannel(channel)
    }

    fun resolveNodeLabel(
        nodeNum: Long,
        nodes: List<MeshNode>
    ): String {
        val normalized = nodeNum and 0xFFFFFFFFL
        val matched = nodes.firstOrNull { node ->
            val candidate = node.num ?: node.id.removePrefix("!").toLongOrNull(16)
            candidate != null && (candidate and 0xFFFFFFFFL) == normalized
        }
        if (matched != null) {
            val short = matched.displayShortName.trim()
            val long = matched.displayLongName.trim()
            return when {
                short.isNotEmpty() && long.isNotEmpty() && !short.equals(long, ignoreCase = true) ->
                    "$short ($long)"
                long.isNotEmpty() -> long
                short.isNotEmpty() -> short
                else -> MeshtasticBleParser.formatNodeId(normalized)
            }
        }
        return if (normalized > 0L) MeshtasticBleParser.formatNodeId(normalized) else "Mesh Node"
    }

    fun resolveConversationTitle(
        context: Context,
        conversationKey: String,
        channels: List<MeshChannelConfig>,
        nodes: List<MeshNode>
    ): String {
        val peerNum = MeshMessageEntity.parseDmPeerNodeNum(conversationKey)
        if (peerNum != null) {
            return resolveNodeLabel(peerNum, nodes)
        }
        val chIdx = MeshMessageEntity.parseChannelIndex(conversationKey) ?: 0
        val matchedChannel = channels.firstOrNull { it.index == chIdx }
        val channelName = matchedChannel?.name?.takeIf { it.isNotBlank() }
            ?: if (chIdx == 0) "Primary" else "Channel $chIdx"
        return context.getString(R.string.notif_message_channel_title_fmt, channelName, chIdx)
    }

    fun shouldNotifyIncomingMessage(
        alertPrefs: BleAlertPreferences
    ): Boolean {
        if (alertPrefs.muteAllAlerts) return false
        if (!alertPrefs.messageNotificationsEnabled) return false
        return true
    }

    fun postIncomingMessageNotification(
        context: Context,
        notificationManager: NotificationManager,
        conversationKey: String,
        unreadMessagesForConversation: List<MeshMessageEntity>,
        allUnreadMessages: List<MeshMessageEntity>,
        nodes: List<MeshNode>,
        channels: List<MeshChannelConfig>,
        alertPrefs: BleAlertPreferences,
        selfDisplayName: String? = null
    ): Boolean {
        if (!shouldNotifyIncomingMessage(alertPrefs)) return false
        if (unreadMessagesForConversation.isEmpty()) return false
        if (!MeshtasticBleRepository.hasNotificationPermission(context)) return false

        ensureNotificationChannel(context, notificationManager)
        val notification = buildConversationNotification(
            context = context,
            conversationKey = conversationKey,
            messages = unreadMessagesForConversation.takeLast(MAX_MESSAGES_PER_NOTIFICATION),
            nodes = nodes,
            channels = channels,
            selfDisplayName = selfDisplayName
        )
        val notifId = notificationIdForConversation(conversationKey)
        runCatching {
            notificationManager.notify(notifId, notification)
        }.onFailure {
            return false
        }
        syncGroupSummaryNotification(
            context = context,
            notificationManager = notificationManager,
            allUnreadMessages = allUnreadMessages,
            nodes = nodes,
            channels = channels
        )
        return true
    }

    fun postQuickReplyFeedbackNotification(
        context: Context,
        notificationManager: NotificationManager,
        conversationKey: String,
        recentMessages: List<MeshMessageEntity>,
        allUnreadMessages: List<MeshMessageEntity>,
        nodes: List<MeshNode>,
        channels: List<MeshChannelConfig>,
        appendedLocalReplyText: String? = null,
        replyErrorText: String? = null,
        selfDisplayName: String? = null,
        nowMs: Long = System.currentTimeMillis()
    ) {
        if (!MeshtasticBleRepository.hasNotificationPermission(context)) return
        ensureNotificationChannel(context, notificationManager)
        val notification = buildConversationNotification(
            context = context,
            conversationKey = conversationKey,
            messages = recentMessages.takeLast(MAX_MESSAGES_PER_NOTIFICATION),
            nodes = nodes,
            channels = channels,
            selfDisplayName = selfDisplayName,
            appendedLocalReplyText = appendedLocalReplyText,
            appendedLocalReplyTimestampMs = nowMs,
            replyErrorText = replyErrorText,
            silentUpdate = true
        )
        val notifId = notificationIdForConversation(conversationKey)
        runCatching {
            notificationManager.notify(notifId, notification)
        }
        syncGroupSummaryNotification(
            context = context,
            notificationManager = notificationManager,
            allUnreadMessages = allUnreadMessages,
            nodes = nodes,
            channels = channels
        )
    }

    fun cancelConversationNotification(
        context: Context,
        notificationManager: NotificationManager,
        conversationKey: String,
        remainingUnreadMessages: List<MeshMessageEntity>,
        nodes: List<MeshNode>,
        channels: List<MeshChannelConfig>
    ) {
        val notifId = notificationIdForConversation(conversationKey)
        runCatching {
            notificationManager.cancel(notifId)
        }
        syncGroupSummaryNotification(
            context = context,
            notificationManager = notificationManager,
            allUnreadMessages = remainingUnreadMessages,
            nodes = nodes,
            channels = channels
        )
    }

    fun cancelAllMessageNotifications(
        notificationManager: NotificationManager,
        knownConversationKeys: Collection<String> = emptyList()
    ) {
        knownConversationKeys.forEach { key ->
            runCatching { notificationManager.cancel(notificationIdForConversation(key)) }
        }
        runCatching { notificationManager.cancel(SUMMARY_NOTIFICATION_ID) }
    }

    fun buildConversationNotification(
        context: Context,
        conversationKey: String,
        messages: List<MeshMessageEntity>,
        nodes: List<MeshNode>,
        channels: List<MeshChannelConfig>,
        selfDisplayName: String? = null,
        appendedLocalReplyText: String? = null,
        appendedLocalReplyTimestampMs: Long = System.currentTimeMillis(),
        replyErrorText: String? = null,
        silentUpdate: Boolean = false
    ): Notification {
        val isDm = MeshMessageEntity.isDmConversation(conversationKey)
        val peerNodeNum = MeshMessageEntity.parseDmPeerNodeNum(conversationKey)
        val channelIndex = MeshMessageEntity.parseChannelIndex(conversationKey)
            ?: messages.lastOrNull()?.channelIndex
            ?: 0
        val recipientNodeNum = if (isDm && peerNodeNum != null) {
            peerNodeNum
        } else {
            MeshMessageEntity.BROADCAST_NODE_NUM
        }

        val conversationTitle = resolveConversationTitle(
            context = context,
            conversationKey = conversationKey,
            channels = channels,
            nodes = nodes
        )

        val selfLabel = selfDisplayName?.takeIf { it.isNotBlank() }
            ?: context.getString(R.string.notif_message_self_label)
        val mePerson = Person.Builder()
            .setKey("self")
            .setName(selfLabel)
            .build()

        val messagingStyle = NotificationCompat.MessagingStyle(mePerson)
            .setGroupConversation(!isDm)
        if (!isDm) {
            messagingStyle.setConversationTitle(conversationTitle)
        }

        val sorted = messages.sortedWith(compareBy<MeshMessageEntity> { it.timestampMs }.thenBy { it.id })
        sorted.forEach { msg ->
            val person = if (msg.isOutgoing) {
                mePerson
            } else {
                val senderLabel = resolveNodeLabel(msg.senderNodeNum, nodes)
                Person.Builder()
                    .setKey("node_${msg.senderNodeNum and 0xFFFFFFFFL}")
                    .setName(senderLabel)
                    .build()
            }
            messagingStyle.addMessage(msg.body, msg.timestampMs, person)
        }
        if (!appendedLocalReplyText.isNullOrBlank()) {
            messagingStyle.addMessage(appendedLocalReplyText, appendedLocalReplyTimestampMs, mePerson)
        }
        if (!replyErrorText.isNullOrBlank()) {
            val systemPerson = Person.Builder()
                .setKey("system_alert")
                .setName(context.getString(R.string.app_name))
                .build()
            messagingStyle.addMessage(replyErrorText, appendedLocalReplyTimestampMs, systemPerson)
        }

        val notifId = notificationIdForConversation(conversationKey)
        val contentIntent = buildOpenThreadPendingIntent(
            context = context,
            requestCode = notifId,
            conversationKey = conversationKey
        )

        val remoteInput = RemoteInput.Builder(KEY_QUICK_REPLY_TEXT)
            .setLabel(context.getString(R.string.notif_message_reply_hint))
            .build()

        val replyIntent = Intent(context, MeshMessageNotificationReceiver::class.java).apply {
            action = ACTION_QUICK_REPLY
            putExtra(EXTRA_CONVERSATION_KEY, conversationKey)
            putExtra(EXTRA_RECIPIENT_NODE_NUM, recipientNodeNum)
            putExtra(EXTRA_CHANNEL_INDEX, channelIndex)
            putExtra(EXTRA_CONVERSATION_TITLE, conversationTitle)
        }
        val replyPendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        val replyPendingIntent = PendingIntent.getBroadcast(
            context,
            notifId + 10_000,
            replyIntent,
            replyPendingFlags
        )
        val replyAction = NotificationCompat.Action.Builder(
            R.drawable.ic_notification_mesh_horizon,
            context.getString(R.string.notif_action_reply),
            replyPendingIntent
        )
            .addRemoteInput(remoteInput)
            .setAllowGeneratedReplies(true)
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
            .setShowsUserInterface(false)
            .build()

        val markReadIntent = Intent(context, MeshMessageNotificationReceiver::class.java).apply {
            action = ACTION_MARK_READ
            putExtra(EXTRA_CONVERSATION_KEY, conversationKey)
        }
        val markReadPendingIntent = PendingIntent.getBroadcast(
            context,
            notifId + 20_000,
            markReadIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val markReadAction = NotificationCompat.Action.Builder(
            0,
            context.getString(R.string.notif_action_mark_read),
            markReadPendingIntent
        )
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ)
            .setShowsUserInterface(false)
            .build()

        val latestText = replyErrorText
            ?: appendedLocalReplyText
            ?: sorted.lastOrNull()?.body.orEmpty()
        val latestTimestamp = if (appendedLocalReplyText != null || replyErrorText != null) {
            appendedLocalReplyTimestampMs
        } else {
            sorted.lastOrNull()?.timestampMs ?: System.currentTimeMillis()
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_MESH_MESSAGES)
            .setSmallIcon(R.drawable.ic_notification_mesh_horizon)
            .setContentTitle(conversationTitle)
            .setContentText(latestText)
            .setStyle(messagingStyle)
            .setColor(MESSAGE_ACCENT_COLOR)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setGroup(GROUP_KEY_MESH_MESSAGES)
            .setAutoCancel(true)
            .setWhen(latestTimestamp)
            .setShowWhen(true)
            .setContentIntent(contentIntent)
            .addAction(replyAction)
            .addAction(markReadAction)

        if (silentUpdate) {
            builder.setOnlyAlertOnce(true)
            builder.setSilent(true)
        }
        return builder.build()
    }

    internal fun syncGroupSummaryNotification(
        context: Context,
        notificationManager: NotificationManager,
        allUnreadMessages: List<MeshMessageEntity>,
        nodes: List<MeshNode>,
        channels: List<MeshChannelConfig>
    ) {
        val grouped = allUnreadMessages.groupBy { it.conversationKey }
        if (grouped.size < 2) {
            runCatching { notificationManager.cancel(SUMMARY_NOTIFICATION_ID) }
            return
        }
        if (!MeshtasticBleRepository.hasNotificationPermission(context)) return

        val summaryTitle = context.getString(R.string.notif_message_summary_title)
        val summaryText = context.getString(
            R.string.notif_message_summary_text_fmt,
            allUnreadMessages.size,
            grouped.size
        )
        val inboxStyle = NotificationCompat.InboxStyle()
            .setBigContentTitle(summaryTitle)
            .setSummaryText(summaryText)

        grouped.entries
            .sortedByDescending { (_, msgs) -> msgs.maxOfOrNull { it.timestampMs } ?: 0L }
            .take(5)
            .forEach { (convKey, msgs) ->
                val latest = msgs.maxByOrNull { it.timestampMs } ?: return@forEach
                val convLabel = resolveConversationTitle(context, convKey, channels, nodes)
                inboxStyle.addLine("$convLabel: ${latest.body}")
            }

        val mostRecentKey = grouped.entries
            .maxByOrNull { (_, msgs) -> msgs.maxOfOrNull { it.timestampMs } ?: 0L }
            ?.key
            ?: MeshMessageEntity.channelConversationKey(0)

        val summaryPendingIntent = buildOpenThreadPendingIntent(
            context = context,
            requestCode = SUMMARY_NOTIFICATION_ID,
            conversationKey = mostRecentKey
        )

        val summaryNotification = NotificationCompat.Builder(context, CHANNEL_MESH_MESSAGES)
            .setSmallIcon(R.drawable.ic_notification_mesh_horizon)
            .setContentTitle(summaryTitle)
            .setContentText(summaryText)
            .setStyle(inboxStyle)
            .setColor(MESSAGE_ACCENT_COLOR)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setGroup(GROUP_KEY_MESH_MESSAGES)
            .setGroupSummary(true)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(summaryPendingIntent)
            .build()

        runCatching {
            notificationManager.notify(SUMMARY_NOTIFICATION_ID, summaryNotification)
        }
    }

    private fun buildOpenThreadPendingIntent(
        context: Context,
        requestCode: Int,
        conversationKey: String
    ): PendingIntent {
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_CONVERSATION_KEY, conversationKey)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
