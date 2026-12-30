package us.lemesh.nodedb.network

data class LemQueuedMessage(
    val id: String,
    val topic: String,
    val payload: ByteArray,
    val qos: Int = 1,
    val retained: Boolean = false,
    val enqueuedAtMs: Long,
    val attemptCount: Int = 0,
    val nextAttemptAtMs: Long = enqueuedAtMs
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is LemQueuedMessage) return false
        return id == other.id && topic == other.topic && payload.contentEquals(other.payload)
    }

    override fun hashCode(): Int = id.hashCode()
}

/**
 * In-memory + serializable offline MQTT queue with exponential backoff.
 * Persistence is handled by [LemQueueStore].
 */
class LemOfflineQueue(
    private val maxSize: Int = 500,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val items = ArrayDeque<LemQueuedMessage>()

    @Synchronized
    fun enqueue(message: LemQueuedMessage) {
        if (items.any { it.id == message.id }) return
        items.addLast(message)
        while (items.size > maxSize) {
            items.removeFirst()
        }
    }

    @Synchronized
    fun peekReady(nowMs: Long = clockMs()): LemQueuedMessage? =
        items.firstOrNull { it.nextAttemptAtMs <= nowMs }

    @Synchronized
    fun markSuccess(id: String) {
        items.removeAll { it.id == id }
    }

    @Synchronized
    fun markFailure(id: String, nowMs: Long = clockMs()): LemQueuedMessage? {
        val current = items.firstOrNull { it.id == id } ?: return null
        items.removeAll { it.id == id }
        val nextAttempt = current.attemptCount + 1
        val delay = backoffMs(nextAttempt)
        val updated = current.copy(
            attemptCount = nextAttempt,
            nextAttemptAtMs = nowMs + delay
        )
        items.addLast(updated)
        return updated
    }

    @Synchronized
    fun snapshot(): List<LemQueuedMessage> = items.toList()

    @Synchronized
    fun replaceAll(messages: List<LemQueuedMessage>) {
        items.clear()
        messages.takeLast(maxSize).forEach { items.addLast(it) }
    }

    @Synchronized
    fun size(): Int = items.size

    @Synchronized
    fun clear() {
        items.clear()
    }

    companion object {
        fun backoffMs(attemptCount: Int): Long {
            val exp = attemptCount.coerceIn(1, 8)
            val raw = 1_000L * (1L shl (exp - 1))
            return raw.coerceAtMost(60_000L)
        }
    }
}

interface LemQueueStore {
    fun load(): List<LemQueuedMessage>
    fun save(messages: List<LemQueuedMessage>)
}

class InMemoryLemQueueStore : LemQueueStore {
    private var stored: List<LemQueuedMessage> = emptyList()
    override fun load(): List<LemQueuedMessage> = stored
    override fun save(messages: List<LemQueuedMessage>) {
        stored = messages
    }
}
