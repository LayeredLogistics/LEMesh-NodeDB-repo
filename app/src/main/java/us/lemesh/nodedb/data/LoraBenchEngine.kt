package us.lemesh.nodedb.data

import java.util.Locale
import kotlin.math.ceil
import kotlin.math.log10
import kotlin.math.pow

enum class LowDataRateMode(val id: String, val label: String) {
    AUTO("AUTO", "Auto"),
    FORCE_ON("FORCE_ON", "On"),
    FORCE_OFF("FORCE_OFF", "Off")
}

enum class LoraBandwidthOption(
    val bandwidthHz: Double,
    val label: String,
    val tagSuffix: String
) {
    BW_62_5(62_500.0, "62.5 kHz", "62_5"),
    BW_125(125_000.0, "125 kHz", "125"),
    BW_250(250_000.0, "250 kHz", "250"),
    BW_500(500_000.0, "500 kHz", "500");

    companion object {
        fun closestTo(hz: Double): LoraBandwidthOption {
            return entries.minByOrNull { kotlin.math.abs(it.bandwidthHz - hz) } ?: BW_250
        }
    }
}

enum class LoraCodingRate(val denom: Int, val label: String) {
    CR_4_5(5, "4/5"),
    CR_4_6(6, "4/6"),
    CR_4_7(7, "4/7"),
    CR_4_8(8, "4/8");

    companion object {
        fun fromDenom(denom: Int): LoraCodingRate {
            return entries.firstOrNull { it.denom == denom } ?: CR_4_5
        }
    }
}

enum class MeshtasticPhyProfile(
    val label: String,
    val spreadingFactor: Int?,
    val bandwidthHz: Double?,
    val codingRateDenom: Int?
) {
    CUSTOM("Custom", null, null, null),
    LONG_FAST("LongFast [SF11/250k]", 11, 250_000.0, 5),
    LONG_MODERATE("LongModerate [SF11/125k]", 11, 125_000.0, 5),
    LONG_SLOW("LongSlow [SF12/125k]", 12, 125_000.0, 5),
    MEDIUM_FAST("MediumFast [SF9/250k]", 9, 250_000.0, 5),
    MEDIUM_SLOW("MediumSlow [SF10/250k]", 10, 250_000.0, 5),
    SHORT_FAST("ShortFast [SF7/250k]", 7, 250_000.0, 5),
    SHORT_SLOW("ShortSlow [SF8/250k]", 8, 250_000.0, 5),
    SHORT_TURBO("ShortTurbo [SF7/500k]", 7, 500_000.0, 5)
}

enum class BenchMarginTier {
    STRONG,
    MARGINAL,
    DEFICIT
}

data class LoraBenchConfig(
    val spreadingFactor: Int = 11,
    val bandwidthHz: Double = 250_000.0,
    val codingRateDenom: Int = 5,
    val frequencyMhz: Float = 906.875f,
    val payloadBytes: Int = 48,
    val preambleSymbols: Int = 16,
    val crcEnabled: Boolean = true,
    val implicitHeader: Boolean = false,
    val lowDataRateMode: LowDataRateMode = LowDataRateMode.AUTO,
    val txPowerDbm: Float = 22.0f,
    val txAntennaGainDbi: Float = 3.0f,
    val txCableLossDb: Float = 0.5f,
    val rxAntennaGainDbi: Float = 3.0f,
    val rxCableLossDb: Float = 0.5f,
    val noiseFigureDb: Float = 5.0f,
    val distanceKm: Float = 15.0f,
    val txCurrentMa: Float = 115.0f,
    val activePhyProfile: MeshtasticPhyProfile = MeshtasticPhyProfile.LONG_FAST
) {
    fun normalized(): LoraBenchConfig {
        val normBw = LoraBandwidthOption.closestTo(bandwidthHz).bandwidthHz
        return copy(
            spreadingFactor = spreadingFactor.coerceIn(7, 12),
            bandwidthHz = normBw,
            codingRateDenom = codingRateDenom.coerceIn(5, 8),
            frequencyMhz = frequencyMhz.coerceIn(100.0f, 2500.0f),
            payloadBytes = payloadBytes.coerceIn(1, 255),
            preambleSymbols = preambleSymbols.coerceIn(6, 65_535),
            txPowerDbm = txPowerDbm.coerceIn(
                HardwarePowerDefaults.MIN_TX_POWER_DBM,
                HardwarePowerDefaults.MAX_TX_POWER_DBM
            ),
            txAntennaGainDbi = txAntennaGainDbi.coerceIn(-3.0f, 15.0f),
            txCableLossDb = txCableLossDb.coerceIn(0.0f, 6.0f),
            rxAntennaGainDbi = rxAntennaGainDbi.coerceIn(-3.0f, 15.0f),
            rxCableLossDb = rxCableLossDb.coerceIn(0.0f, 6.0f),
            noiseFigureDb = noiseFigureDb.coerceIn(2.0f, 12.0f),
            distanceKm = distanceKm.coerceIn(0.1f, 150.0f),
            txCurrentMa = txCurrentMa.coerceIn(20.0f, 1200.0f)
        )
    }

    fun applyPhyProfile(profile: MeshtasticPhyProfile): LoraBenchConfig {
        if (profile == MeshtasticPhyProfile.CUSTOM) {
            return copy(activePhyProfile = MeshtasticPhyProfile.CUSTOM)
        }
        return copy(
            spreadingFactor = profile.spreadingFactor ?: spreadingFactor,
            bandwidthHz = profile.bandwidthHz ?: bandwidthHz,
            codingRateDenom = profile.codingRateDenom ?: codingRateDenom,
            activePhyProfile = profile
        ).normalized()
    }
}

data class LoraBenchResult(
    val config: LoraBenchConfig,
    val spreadingFactor: Int,
    val tSymSec: Double,
    val tSymMs: Double,
    val lowDataRateOptEnabled: Boolean,
    val tPreambleMs: Double,
    val payloadSymCount: Int,
    val tPayloadMs: Double,
    val totalAirtimeMs: Double,
    val effectiveBitrateBps: Double,
    val requiredSnrDb: Double,
    val rxSensitivityDbm: Double,
    val maplDb: Double,
    val fsplDb: Double,
    val benchLinkMarginDb: Double,
    val maxTheoreticalLosKm: Double,
    val txEnergyMwh: Double,
    val txChargeMicroAh: Double,
    val maxPacketsPerMinAt10PctDuty: Double
) {
    val marginTier: BenchMarginTier
        get() = when {
            benchLinkMarginDb >= 15.0 -> BenchMarginTier.STRONG
            benchLinkMarginDb >= 0.0 -> BenchMarginTier.MARGINAL
            else -> BenchMarginTier.DEFICIT
        }
}

object LoraBenchEngine {

    fun requiredSnrDb(sf: Int): Float = when (sf.coerceIn(7, 12)) {
        7 -> -7.5f
        8 -> -10.0f
        9 -> -12.5f
        10 -> -15.0f
        11 -> -17.5f
        else -> -20.0f
    }

    fun evaluate(
        rawConfig: LoraBenchConfig,
        packVoltage: Double = 3.7
    ): LoraBenchResult {
        val config = rawConfig.normalized()
        val sf = config.spreadingFactor
        val bw = config.bandwidthHz
        val crDenom = config.codingRateDenom
        val safeVoltage = packVoltage.takeIf { it.isFinite() && it > 0.0 } ?: 3.7

        val sfFactor = (1 shl sf).toDouble()
        val tSymSec = sfFactor / bw
        val tSymMs = tSymSec * 1000.0

        val de = when (config.lowDataRateMode) {
            LowDataRateMode.AUTO -> if (tSymMs >= 16.38) 1 else 0
            LowDataRateMode.FORCE_ON -> 1
            LowDataRateMode.FORCE_OFF -> 0
        }

        val tPreambleMs = (config.preambleSymbols + 4.25) * tSymMs

        val crcBit = if (config.crcEnabled) 1 else 0
        val ihBit = if (config.implicitHeader) 1 else 0
        val numerator = 8 * config.payloadBytes - 4 * sf + 28 + 16 * crcBit - 20 * ihBit
        val denominator = 4 * (sf - 2 * de)
        val payloadSymCount = 8 + maxOf(ceil(numerator.toDouble() / denominator.toDouble()).toInt() * crDenom, 0)

        val tPayloadMs = payloadSymCount * tSymMs
        val totalAirtimeMs = tPreambleMs + tPayloadMs

        val effectiveBitrateBps = sf * (bw / sfFactor) * (4.0 / crDenom)

        val reqSnr = requiredSnrDb(sf).toDouble()
        val rxSensitivityDbm = -174.0 + 10.0 * log10(bw) + config.noiseFigureDb + reqSnr

        val maplDb = config.txPowerDbm +
            config.txAntennaGainDbi -
            config.txCableLossDb +
            config.rxAntennaGainDbi -
            config.rxCableLossDb -
            rxSensitivityDbm

        val distKm = maxOf(config.distanceKm.toDouble(), 0.001)
        val freqMhz = config.frequencyMhz.toDouble()
        val fsplDb = 32.44 + 20.0 * log10(distKm) + 20.0 * log10(freqMhz)
        val benchLinkMarginDb = maplDb - fsplDb
        val maxTheoreticalLosKm = 10.0.pow((maplDb - 32.44 - 20.0 * log10(freqMhz)) / 20.0)

        val txEnergyMwh = (config.txCurrentMa / 1000.0) * safeVoltage * (totalAirtimeMs / 3_600_000.0) * 1000.0
        val txChargeMicroAh = config.txCurrentMa * (totalAirtimeMs / 3_600_000.0) * 1000.0
        val maxPacketsPerMinAt10PctDuty = (60_000.0 * 0.10) / totalAirtimeMs

        return LoraBenchResult(
            config = config,
            spreadingFactor = sf,
            tSymSec = tSymSec,
            tSymMs = tSymMs,
            lowDataRateOptEnabled = de == 1,
            tPreambleMs = tPreambleMs,
            payloadSymCount = payloadSymCount,
            tPayloadMs = tPayloadMs,
            totalAirtimeMs = totalAirtimeMs,
            effectiveBitrateBps = effectiveBitrateBps,
            requiredSnrDb = reqSnr,
            rxSensitivityDbm = rxSensitivityDbm,
            maplDb = maplDb,
            fsplDb = fsplDb,
            benchLinkMarginDb = benchLinkMarginDb,
            maxTheoreticalLosKm = maxTheoreticalLosKm,
            txEnergyMwh = txEnergyMwh,
            txChargeMicroAh = txChargeMicroAh,
            maxPacketsPerMinAt10PctDuty = maxPacketsPerMinAt10PctDuty
        )
    }

    fun evaluateSfSweep(
        config: LoraBenchConfig,
        packVoltage: Double = 3.7
    ): List<LoraBenchResult> {
        return (7..12).map { sf ->
            evaluate(config.copy(spreadingFactor = sf), packVoltage = packVoltage)
        }
    }

    fun evaluateRegionalChannelLoad(
        allNodes: List<MeshNode>,
        benchResult: LoraBenchResult,
        bleSyncState: BleSyncUiState? = null,
        beaconIntervalSec: Int = 60,
        nowMs: Long = System.currentTimeMillis(),
        node1hAveragesByNum: Map<Int, NodeMultiSampleAverages> = emptyMap()
    ): RegionalChannelLoadSummary {
        val oneHourMs = 3_600_000L
        val safeIntervalSec = beaconIntervalSec.coerceIn(10, 3_600)
        val modeledDutyPct = ((benchResult.totalAirtimeMs / (safeIntervalSec * 1000.0)) * 100.0)
            .takeIf { it.isFinite() }
            ?.coerceIn(0.0, 100.0)
            ?: 0.0

        data class SampledNodeLoad(
            val nodeNum: Long?,
            val label: String,
            val chUtil: Double?,
            val airUtilTx: Double?,
            val timestampMs: Long
        )

        val sampled = mutableListOf<SampledNodeLoad>()
        for (node in allNodes) {
            val ch = node.deviceMetrics?.channelUtilization
                ?.takeIf { it.isFinite() && it >= 0.0 }
                ?.coerceIn(0.0, 100.0)
            val air = node.deviceMetrics?.airUtilTx
                ?.takeIf { it.isFinite() && it >= 0.0 }
                ?.coerceIn(0.0, 100.0)
            if (ch == null && air == null) continue
            val ts = node.effectiveChUtilTimestampMs
                ?: PlannedNodeEntity.normalizeTimestampMs(node.lastHeard)
                ?: continue
            val age = nowMs - ts
            if (age in 0L..oneHourMs) {
                sampled += SampledNodeLoad(
                    nodeNum = node.num,
                    label = node.displayLongName.ifBlank { node.displayShortName },
                    chUtil = ch,
                    airUtilTx = air,
                    timestampMs = ts
                )
            }
        }

        val bleCh = bleSyncState?.localChannelUtilPercent
            ?.takeIf { it.isFinite() && it >= 0f }
            ?.toDouble()
            ?.coerceIn(0.0, 100.0)
        val bleAir = bleSyncState?.localAirUtilTxPercent
            ?.takeIf { it.isFinite() && it >= 0f }
            ?.toDouble()
            ?.coerceIn(0.0, 100.0)
        val bleTs = bleSyncState?.lastLocalChUtilTimestampMs
        if ((bleCh != null || bleAir != null) &&
            (bleTs == null || (nowMs - bleTs) in 0L..oneHourMs)
        ) {
            val myNum = bleSyncState?.myNodeNum
            val alreadyIncluded = myNum != null && sampled.any { it.nodeNum == myNum }
            if (!alreadyIncluded) {
                sampled += SampledNodeLoad(
                    nodeNum = myNum,
                    label = "Local Radio",
                    chUtil = bleCh,
                    airUtilTx = bleAir,
                    timestampMs = bleTs ?: nowMs
                )
            }
        }

        val chValues = sampled.mapNotNull { it.chUtil }
        val airValues = sampled.mapNotNull { it.airUtilTx }
        val latestAvgCh = chValues.takeIf { it.isNotEmpty() }?.average()
        val latestAvgAir = airValues.takeIf { it.isNotEmpty() }?.average()
        val peakSample = sampled.filter { it.chUtil != null }.maxByOrNull { it.chUtil!! }
        val highLoadCount = chValues.count { it > 25.0 }

        val activeNodeNumsInt = sampled.mapNotNull { it.nodeNum?.toInt() }.toSet()
        val history1hRows = if (activeNodeNumsInt.isNotEmpty()) {
            node1hAveragesByNum.filterKeys { it in activeNodeNumsInt }.values
                .ifEmpty { node1hveragesFallback(node1hAveragesByNum) }
        } else {
            node1hveragesFallback(node1hAveragesByNum)
        }
        val rolling1hAvgCh = history1hRows.mapNotNull { it.avgChannelUtilPct?.toDouble() }
            .takeIf { it.isNotEmpty() }
            ?.average()
            ?: latestAvgCh
        val rolling1hAvgAir = history1hRows.mapNotNull { it.avgAirUtilTxPct?.toDouble() }
            .takeIf { it.isNotEmpty() }
            ?.average()
            ?: latestAvgAir
        val rolling1hPeakNodeAvgCh = peakSample?.nodeNum?.toInt()
            ?.let { node1hAveragesByNum[it]?.avgChannelUtilPct?.toDouble() }

        val projectedOccupancy = ((latestAvgCh ?: 0.0) + modeledDutyPct).coerceIn(0.0, 100.0)
        val basisPct = maxOf(latestAvgCh ?: 0.0, projectedOccupancy)
        val peakCh = peakSample?.chUtil

        val tier = when {
            basisPct > 25.0 || (peakCh ?: 0.0) >= 35.0 || highLoadCount > 0 -> CongestionTier.SATURATED
            basisPct >= 15.0 || (peakCh ?: 0.0) >= 22.0 -> CongestionTier.ELEVATED
            else -> CongestionTier.OPTIMAL
        }

        val shouldSuggestMediumFast = (tier != CongestionTier.OPTIMAL) &&
            (benchResult.spreadingFactor > 9 || benchResult.config.bandwidthHz < 250_000.0)

        val diagnostic = when {
            sampled.isEmpty() -> {
                String.format(
                    Locale.US,
                    "No live DeviceMetrics in last 60m — modeled bench node adds %.2f%% airtime duty at %ds interval.",
                    modeledDutyPct,
                    safeIntervalSec
                )
            }
            tier == CongestionTier.SATURATED -> {
                val peakPart = peakSample?.let {
                    String.format(Locale.US, " Peak %s at %.1f%%.", it.label, it.chUtil)
                } ?: ""
                "Saturated RF channel (>25%): packet collisions and hop drops likely.$peakPart Consider SF9 / 250 kHz (MediumFast) or widening telemetry intervals."
            }
            tier == CongestionTier.ELEVATED -> {
                "Elevated spectrum load (15–25%): approaching CSMA/CA backoff threshold. Keep non-router hop limits lean and avoid aggressive beacon rates."
            }
            else -> {
                String.format(
                    Locale.US,
                    "Healthy regional airtime (<15%%): %.1f%% latest network + %.2f%% modeled bench duty leaves ample CSMA headroom.",
                    latestAvgCh ?: 0.0,
                    modeledDutyPct
                )
            }
        }

        return RegionalChannelLoadSummary(
            reportingNodeCountLastHour = sampled.size,
            highLoadRouterCount = highLoadCount,
            networkAvgChUtilPct = latestAvgCh,
            networkAvgAirUtilTxPct = latestAvgAir,
            peakNodeName = peakSample?.label,
            peakNodeChUtilPct = peakCh,
            peakNodeAirUtilTxPct = peakSample?.airUtilTx,
            modeledNodeDutyPct = modeledDutyPct,
            projectedOccupancyPct = projectedOccupancy,
            congestionTier = tier,
            diagnosticMessage = diagnostic,
            shouldSuggestMediumFast = shouldSuggestMediumFast,
            latestActiveChUtilPct = latestAvgCh,
            latestActiveAirUtilTxPct = latestAvgAir,
            rolling1hAvgChUtilPct = rolling1hAvgCh,
            rolling1hAvgAirUtilTxPct = rolling1hAvgAir,
            rolling1hPeakNodeAvgChUtilPct = rolling1hPeakNodeAvgCh
        )
    }

    private fun node1hveragesFallback(
        node1hAveragesByNum: Map<Int, NodeMultiSampleAverages>
    ): Collection<NodeMultiSampleAverages> = node1hAveragesByNum.values
}

enum class CongestionTier(val label: String) {
    OPTIMAL("OPTIMAL"),
    ELEVATED("ELEVATED"),
    SATURATED("SATURATED")
}

data class RegionalChannelLoadSummary(
    val reportingNodeCountLastHour: Int,
    val highLoadRouterCount: Int,
    val networkAvgChUtilPct: Double?,
    val networkAvgAirUtilTxPct: Double?,
    val peakNodeName: String?,
    val peakNodeChUtilPct: Double?,
    val peakNodeAirUtilTxPct: Double?,
    val modeledNodeDutyPct: Double,
    val projectedOccupancyPct: Double,
    val congestionTier: CongestionTier,
    val diagnosticMessage: String,
    val shouldSuggestMediumFast: Boolean,
    val latestActiveChUtilPct: Double? = networkAvgChUtilPct,
    val latestActiveAirUtilTxPct: Double? = networkAvgAirUtilTxPct,
    val rolling1hAvgChUtilPct: Double? = networkAvgChUtilPct,
    val rolling1hAvgAirUtilTxPct: Double? = networkAvgAirUtilTxPct,
    val rolling1hPeakNodeAvgChUtilPct: Double? = null
)
