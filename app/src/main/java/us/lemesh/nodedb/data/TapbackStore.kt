package us.lemesh.nodedb.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class MessageTapback(
    val replyToPacketId: Long,
    val emoji: String,
    val fromNodeNum: Long
)

class TapbackStore {
    private val _tapbacks = MutableStateFlow<Map<Long, List<MessageTapback>>>(emptyMap())
    val tapbacks: StateFlow<Map<Long, List<MessageTapback>>> = _tapbacks.asStateFlow()

    @Synchronized
    fun record(replyToPacketId: Long, emoji: String, fromNodeNum: Long) {
        if (replyToPacketId == 0L || emoji.isBlank()) return
        val current = _tapbacks.value[replyToPacketId].orEmpty()
        val withoutSender = current.filterNot { it.fromNodeNum == fromNodeNum && it.emoji == emoji }
        _tapbacks.value = _tapbacks.value + (replyToPacketId to (withoutSender + MessageTapback(replyToPacketId, emoji, fromNodeNum)))
    }
}
