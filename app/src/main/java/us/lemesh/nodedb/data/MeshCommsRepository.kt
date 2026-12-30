package us.lemesh.nodedb.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Coordinates two-way Meshtastic text messaging across [MeshtasticBleRepository]
 * and Room [MeshMessageDao], including `ROUTING_APP` ACK/relay tracking and
 * 45-second timeout enforcement for unacknowledged transmissions.
 */
class MeshCommsRepository(
    private val dao: MeshMessageDao,
    private val bleRepository: MeshtasticBleRepository,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val clockMs: () -> Long = System::currentTimeMillis,
    private val ackTimeoutMs: Long = DEFAULT_ACK_TIMEOUT_MS
) {
    private val pendingTimeoutJobs = ConcurrentHashMap<Long, Job>()

    @Volatile
    private var activeOpenConversationKey: String? = null

    private val _incomingUnreadNotifications = MutableSharedFlow<MeshMessageEntity>(extraBufferCapacity = 32)
    val incomingUnreadNotifications: SharedFlow<MeshMessageEntity> = _incomingUnreadNotifications.asSharedFlow()

    private val _conversationReadEvents = MutableSharedFlow<String>(extraBufferCapacity = 32)
    val conversationReadEvents: SharedFlow<String> = _conversationReadEvents.asSharedFlow()

    val conversationSummaries: StateFlow<List<MeshConversationSummary>> =
        dao.observeAllMessagesDesc()
            .map { rows -> buildConversationSummaries(rows) }
            .stateIn(
                scope = scope,
                started = SharingStarted.Eagerly,
                initialValue = emptyList()
            )

    val unreadBadgeState: StateFlow<MeshUnreadBadgeState> =
        conversationSummaries
            .map { summaries ->
                MeshUnreadBadgeState(
                    totalUnread = summaries.sumOf { it.unreadCount },
                    hasUnreadDm = summaries.any { it.isDm && it.unreadCount > 0 }
                )
            }
            .stateIn(
                scope = scope,
                started = SharingStarted.Eagerly,
                initialValue = MeshUnreadBadgeState()
            )

    init {
        scope.launch {
            dao.failTimedOutSendingMessages(cutoffTimestampMs = clockMs() - ackTimeoutMs)
        }
        scope.launch {
            bleRepository.incomingTextMessages.collect { event ->
                handleIncomingTextMessage(event)
            }
        }
        scope.launch {
            bleRepository.routingReceipts.collect { receipt ->
                handleRoutingReceipt(receipt)
            }
        }
        scope.launch {
            bleRepository.outgoingSendFailures.collect { failedPacketId ->
                cancelTimeoutJob(failedPacketId)
                dao.failSendingMessageIfPending(
                    packetId = failedPacketId,
                    routingError = MeshMessageEntity.ERROR_BLE_DISCONNECTED
                )
            }
        }
    }

    fun observeMessages(conversationKey: String): Flow<List<MeshMessageEntity>> =
        dao.observeMessagesForConversation(conversationKey)

    fun setActiveOpenConversation(conversationKey: String?) {
        activeOpenConversationKey = conversationKey
        if (conversationKey != null) {
            scope.launch {
                dao.markConversationRead(conversationKey)
                _conversationReadEvents.tryEmit(conversationKey)
            }
        }
    }

    suspend fun markConversationRead(
        conversationKey: String,
        emitReadEvent: Boolean = true
    ) {
        dao.markConversationRead(conversationKey)
        if (emitReadEvent) {
            _conversationReadEvents.tryEmit(conversationKey)
        }
    }

    suspend fun clearConversation(conversationKey: String) {
        dao.clearConversation(conversationKey)
        _conversationReadEvents.tryEmit(conversationKey)
    }

    suspend fun getUnreadIncomingForConversation(
        conversationKey: String,
        limit: Int = 8
    ): List<MeshMessageEntity> = dao.getUnreadIncomingForConversation(conversationKey, limit)

    suspend fun getAllUnreadIncomingMessages(): List<MeshMessageEntity> =
        dao.getAllUnreadIncomingMessages()

    suspend fun sendTextMessage(
        text: String,
        recipientNodeNum: Long = MeshMessageEntity.BROADCAST_NODE_NUM,
        channelIndex: Int = 0,
        hopLimit: Int? = null
    ): Long {
        val trimmed = text.trimEnd()
        require(trimmed.isNotEmpty()) { "Message text cannot be blank." }
        require(MeshMessageEntity.utf8ByteCount(trimmed) <= MeshMessageEntity.MAX_UTF8_BYTES) {
            "Message exceeds ${MeshMessageEntity.MAX_UTF8_BYTES} UTF-8 bytes."
        }
        val packetId = bleRepository.sendMeshTextMessage(
            text = trimmed,
            recipientNodeNum = recipientNodeNum,
            channelIndex = channelIndex,
            hopLimit = hopLimit
        )
        val conversationKey = MeshMessageEntity.resolveConversationKey(
            channelIndex = channelIndex,
            senderNodeNum = bleRepository.uiState.value.myNodeNum ?: 0L,
            recipientNodeNum = recipientNodeNum,
            isOutgoing = true
        )
        val entity = MeshMessageEntity(
            packetId = packetId,
            conversationKey = conversationKey,
            channelIndex = channelIndex.coerceIn(0, 7),
            senderNodeNum = bleRepository.uiState.value.myNodeNum ?: 0L,
            recipientNodeNum = recipientNodeNum and 0xFFFFFFFFL,
            isOutgoing = true,
            body = trimmed,
            timestampMs = clockMs(),
            deliveryStatus = MeshMessageEntity.STATUS_SENDING,
            routingError = null,
            rxSnr = null,
            rxRssi = null,
            hopsUsed = null,
            isRead = true
        )
        dao.insertMessage(entity)
        scheduleAckTimeout(packetId)
        return packetId
    }

    suspend fun retryMessage(message: MeshMessageEntity): Long {
        return sendTextMessage(
            text = message.body,
            recipientNodeNum = message.recipientNodeNum,
            channelIndex = message.channelIndex
        )
    }

    internal suspend fun handleIncomingTextMessage(event: IncomingTextMessageEvent) {
        if (event.isReaction) {
            return
        }
        if (event.packetId != 0L) {
            val existing = dao.getMessageByPacketId(event.packetId)
            if (existing != null) return
        }
        val conversationKey = MeshMessageEntity.resolveConversationKey(
            channelIndex = event.channelIndex,
            senderNodeNum = event.senderNodeNum,
            recipientNodeNum = event.recipientNodeNum,
            isOutgoing = false
        )
        val myNodeNum = bleRepository.uiState.value.myNodeNum?.let { it and 0xFFFFFFFFL } ?: 0L
        val normalizedSender = event.senderNodeNum and 0xFFFFFFFFL
        val isSelfEcho = myNodeNum > 0L && normalizedSender == myNodeNum
        val isOpen = activeOpenConversationKey == conversationKey
        val entity = MeshMessageEntity(
            packetId = event.packetId,
            conversationKey = conversationKey,
            channelIndex = event.channelIndex.coerceIn(0, 7),
            senderNodeNum = event.senderNodeNum,
            recipientNodeNum = event.recipientNodeNum,
            isOutgoing = false,
            body = event.text,
            timestampMs = event.timestampMs,
            deliveryStatus = MeshMessageEntity.STATUS_RECEIVED,
            routingError = null,
            rxSnr = event.rxSnr,
            rxRssi = event.rxRssi,
            hopsUsed = event.hopsUsed,
            isRead = isOpen || isSelfEcho
        )
        val insertedId = dao.insertMessage(entity)
        if (!isOpen && !isSelfEcho) {
            _incomingUnreadNotifications.tryEmit(entity.copy(id = insertedId))
        }
    }

    internal suspend fun handleRoutingReceipt(receipt: RoutingReceiptEvent) {
        val outgoing = dao.getOutgoingByPacketId(receipt.requestId) ?: return
        if (!receipt.isNoneError) {
            cancelTimeoutJob(receipt.requestId)
            dao.updateDeliveryReceipt(
                packetId = receipt.requestId,
                deliveryStatus = MeshMessageEntity.STATUS_FAILED,
                routingError = receipt.errorReason,
                rxSnr = receipt.rxSnr,
                rxRssi = receipt.rxRssi,
                hopsUsed = receipt.hopsUsed
            )
            return
        }

        val isDm = outgoing.recipientNodeNum != MeshMessageEntity.BROADCAST_NODE_NUM &&
            outgoing.recipientNodeNum != 0L
        if (isDm && receipt.fromNodeNum == outgoing.recipientNodeNum) {
            cancelTimeoutJob(receipt.requestId)
            dao.updateDeliveryReceipt(
                packetId = receipt.requestId,
                deliveryStatus = MeshMessageEntity.STATUS_ACKED,
                routingError = null,
                rxSnr = receipt.rxSnr,
                rxRssi = receipt.rxRssi,
                hopsUsed = receipt.hopsUsed
            )
        } else if (outgoing.deliveryStatus == MeshMessageEntity.STATUS_SENDING) {
            if (!isDm) {
                cancelTimeoutJob(receipt.requestId)
            }
            dao.updateDeliveryReceipt(
                packetId = receipt.requestId,
                deliveryStatus = MeshMessageEntity.STATUS_RELAYED,
                routingError = null,
                rxSnr = receipt.rxSnr,
                rxRssi = receipt.rxRssi,
                hopsUsed = receipt.hopsUsed
            )
        }
    }

    private fun scheduleAckTimeout(packetId: Long) {
        cancelTimeoutJob(packetId)
        val job = scope.launch {
            delay(ackTimeoutMs)
            pendingTimeoutJobs.remove(packetId)
            dao.failSendingMessageIfPending(
                packetId = packetId,
                routingError = MeshMessageEntity.ERROR_NO_ACK_TIMEOUT
            )
        }
        pendingTimeoutJobs[packetId] = job
    }

    private fun cancelTimeoutJob(packetId: Long) {
        pendingTimeoutJobs.remove(packetId)?.cancel()
    }

    companion object {
        const val DEFAULT_ACK_TIMEOUT_MS = 45_000L

        internal fun buildConversationSummaries(
            descendingMessages: List<MeshMessageEntity>
        ): List<MeshConversationSummary> {
            if (descendingMessages.isEmpty()) return emptyList()
            val latestByKey = LinkedHashMap<String, MeshMessageEntity>()
            val unreadByKey = HashMap<String, Int>()
            descendingMessages.forEach { msg ->
                if (!latestByKey.containsKey(msg.conversationKey)) {
                    latestByKey[msg.conversationKey] = msg
                }
                if (!msg.isOutgoing && !msg.isRead) {
                    unreadByKey[msg.conversationKey] = (unreadByKey[msg.conversationKey] ?: 0) + 1
                }
            }
            return latestByKey.entries.map { (key, latest) ->
                MeshConversationSummary(
                    conversationKey = key,
                    lastMessage = latest,
                    unreadCount = unreadByKey[key] ?: 0
                )
            }
        }
    }
}
