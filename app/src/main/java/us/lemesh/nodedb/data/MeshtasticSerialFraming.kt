package us.lemesh.nodedb.data

/**
 * Meshtastic serial / USB PhoneAPI framing:
 * 0x94 0xC3, big-endian length, then one protobuf payload.
 */
object MeshtasticSerialFraming {
    const val START1: Byte = 0x94.toByte()
    const val START2: Byte = 0xC3.toByte()
    const val MAX_PAYLOAD = 512

    fun encode(payload: ByteArray): ByteArray {
        require(payload.size <= MAX_PAYLOAD) { "Serial payload exceeds $MAX_PAYLOAD bytes" }
        val out = ByteArray(payload.size + 4)
        out[0] = START1
        out[1] = START2
        out[2] = ((payload.size shr 8) and 0xFF).toByte()
        out[3] = (payload.size and 0xFF).toByte()
        payload.copyInto(out, 4)
        return out
    }

    fun decodeFrames(buffer: ByteArray): Pair<List<ByteArray>, ByteArray> {
        val frames = mutableListOf<ByteArray>()
        var i = 0
        while (i + 4 <= buffer.size) {
            if (buffer[i] != START1 || buffer[i + 1] != START2) {
                i++
                continue
            }
            val len = ((buffer[i + 2].toInt() and 0xFF) shl 8) or (buffer[i + 3].toInt() and 0xFF)
            if (len <= 0 || len > MAX_PAYLOAD) {
                i++
                continue
            }
            if (i + 4 + len > buffer.size) break
            frames += buffer.copyOfRange(i + 4, i + 4 + len)
            i += 4 + len
        }
        return frames to buffer.copyOfRange(i, buffer.size)
    }
}
