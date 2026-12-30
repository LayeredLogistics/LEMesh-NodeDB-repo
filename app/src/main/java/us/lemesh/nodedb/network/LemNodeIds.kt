package us.lemesh.nodedb.network

import java.util.Locale

/**
 * Node IDs on Lake Effect Mesh topics and payloads are always `!xxxxxxxx` lowercase hex.
 */
object LemNodeIds {
    private val HEX_ID = Regex("^!?[0-9a-fA-F]{1,8}$")

    fun format(nodeNum: Long): String {
        val unsigned32 = nodeNum and 0xFFFFFFFFL
        return "!%08x".format(Locale.US, unsigned32)
    }

    fun format(nodeNum: Int): String = format(nodeNum.toLong() and 0xFFFFFFFFL)

    fun normalize(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val withoutBang = trimmed.removePrefix("!")
        if (withoutBang.matches(Regex("^[0-9a-fA-F]{1,8}$"))) {
            val value = withoutBang.toLong(16)
            return format(value)
        }
        val asDecimal = withoutBang.toLongOrNull()
        if (asDecimal != null) return format(asDecimal)
        return if (HEX_ID.matches(trimmed)) format(withoutBang.toLong(16)) else null
    }

    fun nodeNum(raw: String?): Long? {
        val normalized = normalize(raw) ?: return null
        return normalized.removePrefix("!").toLongOrNull(16)
    }

    fun isValid(raw: String?): Boolean = normalize(raw) != null
}
