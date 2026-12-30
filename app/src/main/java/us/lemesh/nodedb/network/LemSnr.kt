package us.lemesh.nodedb.network

/**
 * Firmware traceroute / neighbor SNR is a signed integer in quarter-dB units.
 * Contract: SNR in dB = raw / 4.
 *
 * Phone MeshPacket.rx_snr is already a float in dB from the Android protobuf API.
 */
object LemSnr {
    fun rawQuarterDbToDb(raw: Int): Double = raw / 4.0

    fun rawQuarterDbToDb(raw: Float): Double = raw / 4.0

    /**
     * NeighborInfo and RouteDiscovery store SNR as int8 quarter-dB.
     * If a value already looks like a dB float outside the int8 range, leave it.
     */
    fun neighborOrHopSnrToDb(raw: Number): Double {
        val asDouble = raw.toDouble()
        return if (asDouble == asDouble.toInt().toDouble() && asDouble in -128.0..127.0) {
            rawQuarterDbToDb(asDouble.toInt())
        } else {
            asDouble
        }
    }

    fun packetRxSnrDb(rxSnr: Float?): Double? {
        val value = rxSnr ?: return null
        return value.toDouble().takeIf { it.isFinite() }
    }
}
