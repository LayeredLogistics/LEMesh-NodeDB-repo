package us.lemesh.nodedb.data

import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToInt

enum class BoardPowerPreset(
    val id: String,
    val label: String,
    val hwModelId: String,
    val txPowerDbm: Float,
    val baseAvgDrawMa: Float,
    val defaultBatteryMah: Int,
    val defaultSolarWatts: Float,
    val defaultChemistry: BatteryChemistry,
    val defaultNominalVoltage: Float
) {
    RAK4631(
        id = "RAK4631",
        label = "RAK4631",
        hwModelId = "RAK4631",
        txPowerDbm = 22f,
        baseAvgDrawMa = 10f,
        defaultBatteryMah = 9600,
        defaultSolarWatts = 6f,
        defaultChemistry = BatteryChemistry.LI_ION,
        defaultNominalVoltage = 3.7f
    ),
    HELTEC_T096(
        id = "HELTEC_T096",
        label = "Heltec T096",
        hwModelId = "HELTEC_MESH_NODE_T114",
        txPowerDbm = 22f,
        baseAvgDrawMa = 11f,
        defaultBatteryMah = 6000,
        defaultSolarWatts = 5f,
        defaultChemistry = BatteryChemistry.LI_ION,
        defaultNominalVoltage = 3.7f
    ),
    HELTEC_V3(
        id = "HELTEC_V3",
        label = "Heltec V3",
        hwModelId = "HELTEC_V3",
        txPowerDbm = 22f,
        baseAvgDrawMa = 68f,
        defaultBatteryMah = 6000,
        defaultSolarWatts = 10f,
        defaultChemistry = BatteryChemistry.LI_ION,
        defaultNominalVoltage = 3.7f
    ),
    HELTEC_V4(
        id = "HELTEC_V4",
        label = "Heltec V4",
        hwModelId = "HELTEC_V4",
        txPowerDbm = 28f,
        baseAvgDrawMa = 85f,
        defaultBatteryMah = 10000,
        defaultSolarWatts = 12f,
        defaultChemistry = BatteryChemistry.LI_ION,
        defaultNominalVoltage = 3.7f
    ),
    RAK_1W(
        id = "RAK_1W",
        label = "RAK 1W",
        hwModelId = "RAK4631_1W",
        txPowerDbm = 30f,
        baseAvgDrawMa = 22f,
        defaultBatteryMah = 20000,
        defaultSolarWatts = 20f,
        defaultChemistry = BatteryChemistry.LIFEPO4,
        defaultNominalVoltage = 12.8f
    );

    fun computeAvgDrawMa(hasScreen: Boolean, hasGps: Boolean): Float {
        return HardwarePowerDefaults.computeAvgDrawMa(
            baseAvgDrawMa = baseAvgDrawMa,
            hasScreen = hasScreen,
            hasGps = hasGps
        )
    }

    companion object {
        fun fromHwModel(hwModel: String?): BoardPowerPreset? {
            val trimmed = hwModel?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val upper = trimmed.uppercase(Locale.US)
            return when {
                "1W" in upper || "STATION_G2" in upper -> RAK_1W
                "T096" in upper || "T114" in upper -> HELTEC_T096
                "HELTEC_V4" in upper || "V4" in upper -> HELTEC_V4
                "HELTEC" in upper || "V3" in upper -> HELTEC_V3
                "RAK4631" in upper || "RAK" in upper -> RAK4631
                else -> entries.firstOrNull {
                    it.id.equals(upper, ignoreCase = true) ||
                        it.label.equals(trimmed, ignoreCase = true) ||
                        it.hwModelId.equals(upper, ignoreCase = true)
                }
            }
        }
    }
}

object HardwarePowerDefaults {
    const val MIN_TX_POWER_DBM = 18f
    const val MAX_TX_POWER_DBM = 35f
    const val MIN_TX_POWER_DBM_INT = 18
    const val MAX_TX_POWER_DBM_INT = 35
    const val TX_POWER_STEP_DBM = 1f
    val TX_POWER_NOTCHES_DBM = listOf(22f, 28f, 30f, 33f)

    const val MIN_MAST_HEIGHT_FT = 0f
    const val MAX_MAST_HEIGHT_FT = 150f
    const val MAST_HEIGHT_STEP_FT = 5f
    val MAST_HEIGHT_NOTCHES_FT = listOf(25f, 50f, 75f, 100f, 125f)

    const val MIN_MAST_HEIGHT_M = 1f
    const val MAX_MAST_HEIGHT_M = 60f
    const val MAST_HEIGHT_STEP_M = 1f
    val MAST_HEIGHT_NOTCHES_M = listOf(5f, 15f, 30f, 45f)

    const val MIN_ANTENNA_GAIN_DBI = 0.0f
    const val MAX_ANTENNA_GAIN_DBI = 12.0f
    const val ANTENNA_GAIN_STEP_DBI = 0.5f
    val ANTENNA_GAIN_NOTCHES_DBI = listOf(2.0f, 5.8f, 8.0f, 10.0f)

    const val MIN_CABLE_LOSS_DB = 0.0f
    const val MAX_CABLE_LOSS_DB = 4.0f
    const val CABLE_LOSS_STEP_DB = 0.5f
    val CABLE_LOSS_NOTCHES_DB = listOf(1.0f, 2.0f, 3.0f)

    const val MIN_AVG_DRAW_MA = 1.0f
    const val MAX_AVG_DRAW_MA = 250.0f
    const val AVG_DRAW_STEP_MA = 1.0f
    val AVG_DRAW_NOTCHES_MA = listOf(15f, 30f, 60f, 120f, 180f)

    const val MIN_BATTERY_MAH = 500f
    const val MAX_BATTERY_MAH = 50_000f
    const val BATTERY_MAH_STEP = 100f
    val BATTERY_MAH_NOTCHES = listOf(5000f, 10000f, 20000f, 35000f)

    const val MIN_SOLAR_WATTS = 0f
    const val MAX_SOLAR_WATTS = 100f
    const val SOLAR_WATTS_STEP = 1f
    val SOLAR_WATTS_NOTCHES = listOf(5f, 10f, 20f, 50f)

    const val MIN_PANEL_TILT_DEG = 0f
    const val MAX_PANEL_TILT_DEG = 90f
    const val PANEL_TILT_STEP_DEG = 5f
    val PANEL_TILT_NOTCHES_DEG = listOf(15f, 30f, 45f, 60f, 75f)

    const val MIN_HOP_LIMIT = 1f
    const val MAX_HOP_LIMIT = 7f
    const val HOP_LIMIT_STEP = 1f
    val HOP_LIMIT_NOTCHES = listOf(2f, 3f, 4f, 5f, 6f)

    const val SCREEN_OLED_DRAW_MA = 12f
    const val GPS_ACTIVE_DRAW_MA = 22f

    fun computeAvgDrawMa(
        baseAvgDrawMa: Float,
        hasScreen: Boolean,
        hasGps: Boolean
    ): Float {
        val screenDelta = if (hasScreen) SCREEN_OLED_DRAW_MA else 0f
        val gpsDelta = if (hasGps) GPS_ACTIVE_DRAW_MA else 0f
        return (baseAvgDrawMa + screenDelta + gpsDelta).coerceIn(1f, 250f)
    }

    fun dbmToWatts(dbm: Double): Double = 10.0.pow((dbm - 30.0) / 10.0)

    fun formatWattsCompact(dbm: Double): String {
        val watts = dbmToWatts(dbm)
        return if (watts < 1.0) {
            val mw = (watts * 1000.0).roundToInt().coerceAtLeast(1)
            "$mw mW"
        } else {
            String.format(Locale.US, "%.1f W", watts)
        }
    }

    fun formatTxPowerWithWatts(dbm: Double): String {
        val roundedDbm = dbm.roundToInt().coerceIn(MIN_TX_POWER_DBM_INT, MAX_TX_POWER_DBM_INT)
        return "$roundedDbm dBm \u2022 ${formatWattsCompact(roundedDbm.toDouble())}"
    }

    fun formatTxPowerWithWatts(dbm: Float): String = formatTxPowerWithWatts(dbm.toDouble())
}
