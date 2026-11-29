package us.lemesh.nodedb.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "mesh_messages",
    indices = [
        Index(value = ["packetId"]),
        Index(value = ["conversationKey"]),
        Index(value = ["timestampMs"])
    ]
)
data class MeshMessageEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val packetId: Long,
    val conversationKey: String,
    val channelIndex: Int,
    val senderNodeNum: Long,
    val recipientNodeNum: Long,
    val isOutgoing: Boolean,
    val body: String,
    val timestampMs: Long,
    val deliveryStatus: String,
    val routingError: String? = null,
    val rxSnr: Float? = null,
    val rxRssi: Int? = null,
    val hopsUsed: Int? = null,
    val isRead: Boolean = false
) {
    companion object {
        const val BROADCAST_NODE_NUM = 0xFFFFFFFFL
        const val MAX_UTF8_BYTES = 228

        const val STATUS_SENDING = "SENDING"
        const val STATUS_RELAYED = "RELAYED"
        const val STATUS_ACKED = "ACKED"
        const val STATUS_FAILED = "FAILED"
        const val STATUS_RECEIVED = "RECEIVED"

        const val ERROR_NO_ACK_TIMEOUT = "NO_ACK_TIMEOUT"
        const val ERROR_BLE_DISCONNECTED = "BLE_DISCONNECTED"

        fun channelConversationKey(channelIndex: Int): String =
            "ch_${channelIndex.coerceIn(0, 7)}"

        fun dmConversationKey(peerNodeNum: Long): String {
            val normalized = peerNodeNum and 0xFFFFFFFFL
            return "dm_${normalized.toString(16)}"
        }

        fun isDmConversation(conversationKey: String): Boolean =
            conversationKey.startsWith("dm_")

        fun parseChannelIndex(conversationKey: String): Int? =
            if (conversationKey.startsWith("ch_")) {
                conversationKey.removePrefix("ch_").toIntOrNull()?.coerceIn(0, 7)
            } else {
                null
            }

        fun parseDmPeerNodeNum(conversationKey: String): Long? =
            if (conversationKey.startsWith("dm_")) {
                conversationKey.removePrefix("dm_").toLongOrNull(16)
            } else {
                null
            }

        fun resolveConversationKey(
            channelIndex: Int,
            senderNodeNum: Long,
            recipientNodeNum: Long,
            isOutgoing: Boolean
        ): String {
            val normalizedRecipient = recipientNodeNum and 0xFFFFFFFFL
            if (normalizedRecipient == BROADCAST_NODE_NUM || normalizedRecipient == 0L) {
                return channelConversationKey(channelIndex)
            }
            val peer = if (isOutgoing) normalizedRecipient else (senderNodeNum and 0xFFFFFFFFL)
            return if (peer > 0L && peer != BROADCAST_NODE_NUM) {
                dmConversationKey(peer)
            } else {
                channelConversationKey(channelIndex)
            }
        }

        fun utf8ByteCount(text: String): Int = text.toByteArray(Charsets.UTF_8).size

        fun trimToUtf8Limit(text: String, maxBytes: Int = MAX_UTF8_BYTES): String {
            if (utf8ByteCount(text) <= maxBytes) return text
            val sb = StringBuilder()
            var used = 0
            var i = 0
            while (i < text.length) {
                val cp = text.codePointAt(i)
                val charCount = Character.charCount(cp)
                val chunk = text.substring(i, i + charCount)
                val chunkBytes = chunk.toByteArray(Charsets.UTF_8).size
                if (used + chunkBytes > maxBytes) break
                sb.append(chunk)
                used += chunkBytes
                i += charCount
            }
            return sb.toString()
        }
    }
}

data class MeshConversationSummary(
    val conversationKey: String,
    val lastMessage: MeshMessageEntity,
    val unreadCount: Int
) {
    val isDm: Boolean get() = MeshMessageEntity.isDmConversation(conversationKey)
    val channelIndex: Int? get() = MeshMessageEntity.parseChannelIndex(conversationKey)
    val peerNodeNum: Long? get() = MeshMessageEntity.parseDmPeerNodeNum(conversationKey)
}

data class MeshUnreadBadgeState(
    val totalUnread: Int = 0,
    val hasUnreadDm: Boolean = false
)
