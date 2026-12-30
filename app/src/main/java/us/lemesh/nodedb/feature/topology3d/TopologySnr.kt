package us.lemesh.nodedb.feature.topology3d

import kotlin.math.max
import kotlin.math.min

internal enum class TopologySnrBand(val label: String, val hex: String) {
    STRONG("Strong", "#2EE59A"),
    FAIR("Fair", "#F5B942"),
    WEAK("Weak", "#FF8A3D"),
    CRITICAL("Critical", "#FF5A6E"),
    UNKNOWN("Unknown", "#8AA3B5")
}

internal object TopologySnr {
    const val UNKNOWN_SNR_RAW = -128

    fun decodeQuarterDb(raw: Int?): Float? {
        if (raw == null || raw == UNKNOWN_SNR_RAW || raw == Int.MIN_VALUE) return null
        return raw / 4.0f
    }

    fun thresholdDb(modemPreset: String?): Float {
        val key = modemPreset.orEmpty().lowercase()
        return when {
            key.contains("shortturbo") || key.contains("short turbo") -> -7.5f
            key.contains("shortfast") || key.contains("short fast") -> -7.5f
            key.contains("shortslow") || key.contains("short slow") -> -10.0f
            key.contains("mediumfast") || key.contains("medium fast") -> -12.5f
            key.contains("mediumslow") || key.contains("medium slow") -> -15.0f
            key.contains("longslow") || key.contains("long slow") -> -20.0f
            key.contains("longmoderate") || key.contains("long moderate") -> -17.5f
            else -> -17.5f // LongFast SF11 default
        }
    }

    fun marginDb(snrDb: Float?, modemPreset: String?): Float? {
        if (snrDb == null || !snrDb.isFinite()) return null
        return snrDb - thresholdDb(modemPreset)
    }

    fun band(snrDb: Float?, modemPreset: String? = null): TopologySnrBand {
        val margin = marginDb(snrDb, modemPreset) ?: return TopologySnrBand.UNKNOWN
        return when {
            margin >= 12f -> TopologySnrBand.STRONG
            margin >= 6f -> TopologySnrBand.FAIR
            margin >= 3f -> TopologySnrBand.WEAK
            else -> TopologySnrBand.CRITICAL
        }
    }

    fun colorHex(snrDb: Float?, modemPreset: String? = null): String = band(snrDb, modemPreset).hex

    fun clamp01(value: Float): Float = min(1f, max(0f, value))
}
