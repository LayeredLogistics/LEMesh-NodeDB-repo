package us.lemesh.nodedb.network

/**
 * Dedupes mesh packets heard over RF and via the network using from+packetId.
 * RF observations win: a later network copy of the same packet is ignored.
 */
class LemPacketDeduper(
    private val maxEntries: Int = 2_048,
    private val ttlMs: Long = 15 * 60_000L,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private data class Seen(val atMs: Long, val viaNetwork: Boolean)

    private val seen = LinkedHashMap<String, Seen>(maxEntries, 0.75f, true)

    @Synchronized
    fun shouldAccept(key: String, viaNetwork: Boolean): Boolean {
        prune()
        val existing = seen[key]
        if (existing != null) {
            if (!viaNetwork && existing.viaNetwork) {
                seen[key] = Seen(clockMs(), viaNetwork = false)
            }
            return false
        }
        seen[key] = Seen(clockMs(), viaNetwork)
        trim()
        return true
    }

    @Synchronized
    fun wasHeardOverRf(key: String): Boolean = seen[key]?.viaNetwork == false

    @Synchronized
    fun clear() = seen.clear()

    private fun prune() {
        val cutoff = clockMs() - ttlMs
        val iterator = seen.entries.iterator()
        while (iterator.hasNext()) {
            if (iterator.next().value.atMs < cutoff) iterator.remove()
        }
    }

    private fun trim() {
        while (seen.size > maxEntries) {
            val first = seen.keys.firstOrNull() ?: break
            seen.remove(first)
        }
    }
}
