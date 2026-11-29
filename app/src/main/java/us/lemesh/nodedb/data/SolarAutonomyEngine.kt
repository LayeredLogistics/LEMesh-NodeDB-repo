package us.lemesh.nodedb.data

import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

enum class BatteryChemistry(
    val id: String,
    val label: String,
    val shortLabel: String,
    val depthOfDischargeFraction: Float,
    val coldDerateFraction: Float
) {
    LI_ION(
        id = "LI_ION",
        label = "Li-Ion",
        shortLabel = "Li-Ion (80% DoD)",
        depthOfDischargeFraction = 0.80f,
        coldDerateFraction = 0.15f
    ),
    LIFEPO4(
        id = "LIFEPO4",
        label = "LiFePO4",
        shortLabel = "LiFePO4 (90% DoD)",
        depthOfDischargeFraction = 0.90f,
        coldDerateFraction = 0.05f
    ),
    SLA_AGM(
        id = "SLA_AGM",
        label = "SLA / AGM",
        shortLabel = "SLA / AGM (50% DoD)",
        depthOfDischargeFraction = 0.50f,
        coldDerateFraction = 0.20f
    );

    companion object {
        fun fromId(raw: String?): BatteryChemistry {
            return entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: LI_ION
        }
    }
}

enum class ChargeControllerType(
    val id: String,
    val label: String,
    val defaultEfficiencyPct: Int
) {
    MPPT(
        id = "MPPT",
        label = "MPPT",
        defaultEfficiencyPct = 92
    ),
    PWM_LINEAR(
        id = "PWM_LINEAR",
        label = "PWM / Linear",
        defaultEfficiencyPct = 76
    );

    companion object {
        fun fromId(raw: String?): ChargeControllerType {
            return entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: MPPT
        }
    }
}

data class SolarHardwareConfig(
    val batteryChemistry: String = BatteryChemistry.LI_ION.id,
    val batteryNominalVoltage: Float = 3.7f,
    val batteryCapacityMah: Int = 9600,
    val avgCurrentDrawMa: Float = 14.0f,
    val solarPanelWatts: Float = 6.0f,
    val panelTiltDegrees: Int = 60,
    val chargeControllerType: String = ChargeControllerType.MPPT.id,
    val controllerEfficiencyPct: Int = 92,
    val winterHeaterWatts: Float = 0.0f,
    val heaterDutyCyclePct: Int = 35,
    val winterDeratingPct: Int = 45
) {
    val chemistryEnum: BatteryChemistry
        get() = BatteryChemistry.fromId(batteryChemistry)

    val controllerEnum: ChargeControllerType
        get() = ChargeControllerType.fromId(chargeControllerType)

    fun normalized(): SolarHardwareConfig {
        return copy(
            batteryChemistry = chemistryEnum.id,
            batteryNominalVoltage = batteryNominalVoltage.coerceIn(3.0f, 24.0f),
            batteryCapacityMah = batteryCapacityMah.coerceIn(500, 50_000),
            avgCurrentDrawMa = avgCurrentDrawMa.coerceIn(1.0f, 250.0f),
            solarPanelWatts = solarPanelWatts.coerceIn(0.0f, 100.0f),
            panelTiltDegrees = panelTiltDegrees.coerceIn(0, 90),
            chargeControllerType = controllerEnum.id,
            controllerEfficiencyPct = controllerEfficiencyPct.coerceIn(60, 98),
            winterHeaterWatts = winterHeaterWatts.coerceIn(0.0f, 20.0f),
            heaterDutyCyclePct = heaterDutyCyclePct.coerceIn(0, 100),
            winterDeratingPct = winterDeratingPct.coerceIn(0, 75)
        )
    }

    companion object {
        val DEFAULT_SANDBOX = SolarHardwareConfig()

        fun fromMeshNode(node: MeshNode): SolarHardwareConfig {
            return SolarHardwareConfig(
                batteryChemistry = node.batteryChemistry,
                batteryNominalVoltage = node.batteryNominalVoltage,
                batteryCapacityMah = node.batteryCapacityMah,
                avgCurrentDrawMa = node.avgCurrentDrawMa,
                solarPanelWatts = node.solarPanelWatts,
                panelTiltDegrees = node.panelTiltDegrees,
                chargeControllerType = node.chargeControllerType,
                controllerEfficiencyPct = node.controllerEfficiencyPct,
                winterHeaterWatts = node.winterHeaterWatts,
                heaterDutyCyclePct = node.heaterDutyCyclePct,
                winterDeratingPct = node.winterDeratingPct
            ).normalized()
        }
    }
}

enum class AutonomyTier(val label: String) {
    WINTER_PROOF("WINTER-PROOF"),
    MARGINAL("MARGINAL"),
    DEFICIT("DEFICIT")
}

data class SolarAutonomyResult(
    val config: SolarHardwareConfig,
    val siteLatitudeDeg: Double,
    val grossPackWh: Double,
    val usablePackWh: Double,
    val dailyRadioLoadWh: Double,
    val dailyHeaterLoadWh: Double,
    val totalDailyLoadWh: Double,
    val zeroSunSurvivalDays: Double,
    val winterSolsticePeakSunHours: Double,
    val winterHarvestWhPerDay: Double,
    val netDailyWinterMarginWh: Double,
    val clearSunRechargeHours: Double,
    val optimalWinterTiltDeg: Int,
    val appliedColdPenaltyPct: Int,
    val tier: AutonomyTier
) {
    val hasDailySurplus: Boolean
        get() = netDailyWinterMarginWh >= 0.0
}

object SolarAutonomyEngine {
    const val DEFAULT_SANDBOX_LATITUDE = 42.1292
    const val DEFAULT_SANDBOX_LONGITUDE = -80.0851
    const val NIGHT_HEATER_WINDOW_HOURS = 8.0
    private const val WINTER_SOLSTICE_DECLINATION_DEG = -23.44

    fun optimalWinterTiltDegrees(latitudeDeg: Double): Int {
        val absLat = abs(latitudeDeg.takeIf { it.isFinite() } ?: DEFAULT_SANDBOX_LATITUDE)
            .coerceIn(0.0, 85.0)
        return (0.875 * absLat + 19.2).roundToInt().coerceIn(0, 90)
    }

    /**
     * Estimates clear-sky Plane-of-Array (POA) Peak Sun Hours on December 21 (winter solstice)
     * for an equator-facing solar panel tilted at [panelTiltDeg] degrees at [latitudeDeg].
     */
    fun calculateWinterSolsticePeakSunHours(
        latitudeDeg: Double,
        panelTiltDeg: Int
    ): Double {
        val absLatDeg = abs(latitudeDeg.takeIf { it.isFinite() } ?: DEFAULT_SANDBOX_LATITUDE)
            .coerceIn(0.0, 66.0)
        val tiltDeg = panelTiltDeg.coerceIn(0, 90).toDouble()

        val latRad = Math.toRadians(absLatDeg)
        val decRad = Math.toRadians(WINTER_SOLSTICE_DECLINATION_DEG)
        val tiltRad = Math.toRadians(tiltDeg)
        val effectiveLatMinusTiltRad = Math.toRadians(absLatDeg - tiltDeg)

        val cosSunset = (-tan(latRad) * tan(decRad)).coerceIn(-1.0, 1.0)
        val sunsetRad = acos(cosSunset)
        if (!sunsetRad.isFinite() || sunsetRad <= 0.01) return 0.0

        val steps = 72
        val dOmega = (2.0 * sunsetRad) / steps
        val stepHours = (dOmega * 12.0) / PI

        var totalPoaKwhPerM2 = 0.0
        for (i in 0 until steps) {
            val omega = -sunsetRad + (i + 0.5) * dOmega
            val sinAlpha = sin(latRad) * sin(decRad) + cos(latRad) * cos(decRad) * cos(omega)
            if (sinAlpha <= 0.015) continue

            val alphaDeg = Math.toDegrees(kotlin.math.asin(sinAlpha.coerceIn(-1.0, 1.0)))
            val airMass = 1.0 / (sinAlpha + 0.15 * (alphaDeg + 3.885).pow(-1.253))
            // Clear-sky direct normal irradiance (kW/m^2, normalized to 1.0 kW/m^2 STC)
            val dni = (1.367 * 0.70.pow(airMass.pow(0.678))).coerceIn(0.0, 1.05)

            val cosIncidence = (
                sin(effectiveLatMinusTiltRad) * sin(decRad) +
                    cos(effectiveLatMinusTiltRad) * cos(decRad) * cos(omega)
                ).coerceAtLeast(0.0)

            val dhi = 0.14 * sinAlpha * dni
            val ghi = dni * sinAlpha + dhi
            val skyDiffuse = dhi * (1.0 + cos(tiltRad)) * 0.5
            val groundReflected = ghi * 0.22 * (1.0 - cos(tiltRad)) * 0.5
            val poaIrradiance = (dni * cosIncidence + skyDiffuse + groundReflected).coerceAtLeast(0.0)

            totalPoaKwhPerM2 += poaIrradiance * stepHours
        }
        return max(0.0, totalPoaKwhPerM2)
    }

    fun evaluate(
        rawConfig: SolarHardwareConfig,
        latitudeDeg: Double? = null
    ): SolarAutonomyResult {
        val config = rawConfig.normalized()
        val lat = latitudeDeg?.takeIf { it.isFinite() } ?: DEFAULT_SANDBOX_LATITUDE
        val chemistry = config.chemistryEnum

        val grossPackWh = (config.batteryCapacityMah / 1000.0) * config.batteryNominalVoltage
        val heaterActive = config.winterHeaterWatts > 0.0f
        val coldDerateFraction = if (heaterActive) 0.0 else chemistry.coldDerateFraction.toDouble()
        val usablePackWh = grossPackWh * chemistry.depthOfDischargeFraction.toDouble() * (1.0 - coldDerateFraction)

        val dailyRadioLoadWh = (config.avgCurrentDrawMa / 1000.0) * config.batteryNominalVoltage * 24.0
        val dailyHeaterLoadWh = if (heaterActive) {
            config.winterHeaterWatts.toDouble() * NIGHT_HEATER_WINDOW_HOURS * (config.heaterDutyCyclePct / 100.0)
        } else {
            0.0
        }
        val totalDailyLoadWh = (dailyRadioLoadWh + dailyHeaterLoadWh).coerceAtLeast(1e-4)

        val zeroSunSurvivalDays = usablePackWh / totalDailyLoadWh

        val peakSunHours = calculateWinterSolsticePeakSunHours(
            latitudeDeg = lat,
            panelTiltDeg = config.panelTiltDegrees
        )
        val controllerEff = config.controllerEfficiencyPct / 100.0
        val winterWeatherFactor = 1.0 - (config.winterDeratingPct / 100.0)
        val winterHarvestWhPerDay = config.solarPanelWatts.toDouble() * peakSunHours * controllerEff * winterWeatherFactor
        val netDailyWinterMarginWh = winterHarvestWhPerDay - totalDailyLoadWh

        val clearSunEffectiveW = config.solarPanelWatts.toDouble() * controllerEff * 0.85
        val clearSunRechargeHours = if (clearSunEffectiveW <= 1e-4) {
            Double.POSITIVE_INFINITY
        } else {
            totalDailyLoadWh / clearSunEffectiveW
        }

        val tier = when {
            netDailyWinterMarginWh < 0.0 || zeroSunSurvivalDays < 2.0 -> AutonomyTier.DEFICIT
            zeroSunSurvivalDays < 5.0 || netDailyWinterMarginWh < totalDailyLoadWh * 0.25 -> AutonomyTier.MARGINAL
            else -> AutonomyTier.WINTER_PROOF
        }

        return SolarAutonomyResult(
            config = config,
            siteLatitudeDeg = lat,
            grossPackWh = grossPackWh,
            usablePackWh = usablePackWh,
            dailyRadioLoadWh = dailyRadioLoadWh,
            dailyHeaterLoadWh = dailyHeaterLoadWh,
            totalDailyLoadWh = totalDailyLoadWh,
            zeroSunSurvivalDays = zeroSunSurvivalDays,
            winterSolsticePeakSunHours = peakSunHours,
            winterHarvestWhPerDay = winterHarvestWhPerDay,
            netDailyWinterMarginWh = netDailyWinterMarginWh,
            clearSunRechargeHours = clearSunRechargeHours,
            optimalWinterTiltDeg = optimalWinterTiltDegrees(lat),
            appliedColdPenaltyPct = (coldDerateFraction * 100.0).roundToInt(),
            tier = tier
        )
    }

    fun buildSiteDeploymentSpecText(
        siteTitle: String,
        node: MeshNode?,
        autonomy: SolarAutonomyResult,
        frequencyMhzText: String = "906.875 MHz",
        modemPresetText: String? = null
    ): String {
        val cfg = autonomy.config
        val chem = cfg.chemistryEnum
        val ctrl = cfg.controllerEnum
        val coordsLine = if (node?.hasValidGps == true) {
            String.format(Locale.US, "%.5f, %.5f", node.latitude, node.longitude)
        } else {
            String.format(Locale.US, "%.4f° lat (Bench Sandbox)", autonomy.siteLatitudeDeg)
        }
        val groundAslLine = node?.groundElevationMeters?.let {
            String.format(Locale.US, "%.0f m (%.0f ft)", it, it * 3.28084)
        } ?: node?.altitude?.let { "$it m (GPS)" } ?: "Unresolved"
        val mastAglLine = node?.antennaHeightFeet?.let {
            String.format(Locale.US, "%.0f ft (%.1f m)", it, it * 0.3048)
        } ?: "10 ft (3.0 m std)"
        val gainLine = node?.antennaGainDbi?.let {
            String.format(Locale.US, "%.1f dBi", it)
        } ?: "5.8 dBi"
        val txPowerLine = node?.txPowerDbm?.let {
            String.format(Locale.US, "%.0f dBm", it)
        } ?: "30 dBm"
        val presetLine = modemPresetText ?: node?.modemPreset ?: "LONG_FAST ($frequencyMhzText)"

        return buildString {
            appendLine("=== LEMesh Horizon Site Deployment Spec ===")
            appendLine("Site: $siteTitle" + (node?.id?.let { " ($it)" } ?: ""))
            appendLine("Coords: $coordsLine | Ground ASL: $groundAslLine")
            appendLine("RF: $presetLine | Mast AGL: $mastAglLine | Gain: $gainLine | TX: $txPowerLine")
            appendLine("---")
            appendLine(
                String.format(
                    Locale.US,
                    "Battery: %s %.1fV %d mAh (%.1f Wh usable @ %.0f%% DoD%s)",
                    chem.label,
                    cfg.batteryNominalVoltage,
                    cfg.batteryCapacityMah,
                    autonomy.usablePackWh,
                    chem.depthOfDischargeFraction * 100f,
                    if (autonomy.appliedColdPenaltyPct > 0) ", -${autonomy.appliedColdPenaltyPct}% cold" else ", heated"
                )
            )
            appendLine(
                String.format(
                    Locale.US,
                    "Solar: %.1fW @ %d° tilt (opt %d°) | %s (%d%% eff) | %d%% winter derate",
                    cfg.solarPanelWatts,
                    cfg.panelTiltDegrees,
                    autonomy.optimalWinterTiltDeg,
                    ctrl.label,
                    cfg.controllerEfficiencyPct,
                    cfg.winterDeratingPct
                )
            )
            if (cfg.winterHeaterWatts > 0f) {
                appendLine(
                    String.format(
                        Locale.US,
                        "Heater: %.1fW @ %d%% nightly duty (8h) = %.2f Wh/d",
                        cfg.winterHeaterWatts,
                        cfg.heaterDutyCyclePct,
                        autonomy.dailyHeaterLoadWh
                    )
                )
            } else {
                appendLine("Heater: Disabled (0.0W)")
            }
            appendLine(
                String.format(
                    Locale.US,
                    "Load: %.2f Wh/d (%.1f mA) | Dec 21 Harvest: %.2f Wh/d (%.2f PSH)",
                    autonomy.totalDailyLoadWh,
                    cfg.avgCurrentDrawMa,
                    autonomy.winterHarvestWhPerDay,
                    autonomy.winterSolsticePeakSunHours
                )
            )
            val marginPrefix = if (autonomy.netDailyWinterMarginWh >= 0) "+" else ""
            val rechargeText = if (autonomy.clearSunRechargeHours.isFinite()) {
                String.format(Locale.US, "%.1fh clear sun", autonomy.clearSunRechargeHours)
            } else "N/A"
            append(
                String.format(
                    Locale.US,
                    "Autonomy: %s | Zero-Sun: %.1f days | Net Margin: %s%.2f Wh/d | Recharge: %s",
                    autonomy.tier.label,
                    autonomy.zeroSunSurvivalDays,
                    marginPrefix,
                    autonomy.netDailyWinterMarginWh,
                    rechargeText
                )
            )
        }
    }
}
