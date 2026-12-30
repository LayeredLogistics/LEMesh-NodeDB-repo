package us.lemesh.nodedb.feature.topology3d

import us.lemesh.nodedb.data.LiveTelemetryUpdate
import us.lemesh.nodedb.data.MeshtasticBleParser

internal object TopologyIds {
    const val UNKNOWN_NODE = -1
    const val BROADCAST_NODE = -1

    fun unsigned(nodeNum: Int): Long = MeshtasticBleParser.unsignedNodeNum(nodeNum)

    fun hex(nodeNum: Int): String = LiveTelemetryUpdate.formatNodeNumAsHex(unsigned(nodeNum))

    fun hex(nodeNum: Long): String = LiveTelemetryUpdate.formatNodeNumAsHex(nodeNum and 0xFFFFFFFFL)

    fun parseHex(raw: String?): Int? {
        if (raw.isNullOrBlank()) return null
        val clean = raw.trim().removePrefix("!").removePrefix("0x")
        val value = clean.toLongOrNull(16) ?: raw.trim().toLongOrNull() ?: return null
        return value.toInt()
    }

    fun isUnknown(nodeNum: Int): Boolean = nodeNum == 0 || nodeNum == UNKNOWN_NODE

    fun lastByte(nodeNum: Int): Int = unsigned(nodeNum).toInt() and 0xFF
}
