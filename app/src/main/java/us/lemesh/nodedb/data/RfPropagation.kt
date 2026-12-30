package us.lemesh.nodedb.data

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Shared 915 MHz path geometry and link-budget math used by LoS, viewshed, and bridge tools.
 *
 * This is a terrain diffraction model (Fresnel clearance + ITU-R P.526 knife-edge, Deygout
 * for multiple edges). It is not ITM / Longley-Rice.
 */
object RfPropagation {
    const val EARTH_RADIUS_KM = 6371.0088
    const val K_FACTOR = 4.0 / 3.0
    const val EFFECTIVE_EARTH_RADIUS_KM = EARTH_RADIUS_KM * K_FACTOR
    const val FRESNEL_CLEARANCE_FRACTION = 0.60
    const val SPEED_OF_LIGHT_M_S = 299_792_458.0

    /** ITU-R P.526: diffraction is treated as negligible at or below this Fresnel-Kirchhoff v. */
    const val KNIFE_EDGE_NEGLIGIBLE_V = -0.78

    const val MODEL_NAME = "Terrain Fresnel + Deygout knife-edge"
    const val MODEL_ASSUMPTIONS =
        "4/3 Earth radius, 60% first-Fresnel clearance, ITU-R P.526 / Deygout diffraction, " +
            "free-space path loss, Terrarium DEM. Trees, buildings, and ITM climate statistics are not modeled."

    fun earthBulgeMeters(d1Km: Double, d2Km: Double): Double {
        if (d1Km <= 0.0 || d2Km <= 0.0) return 0.0
        return ((d1Km * d2Km) / (2.0 * EFFECTIVE_EARTH_RADIUS_KM)) * 1000.0
    }

    /**
     * First Fresnel radius in meters.
     * Exact form: sqrt(λ d1 d2 / D). The commonly published 17.32 approximation is within ~0.1%.
     */
    fun fresnelRadiusMeters(
        d1Km: Double,
        d2Km: Double,
        frequencyMhz: Double,
        totalKm: Double
    ): Double {
        if (d1Km <= 0.0 || d2Km <= 0.0 || totalKm <= 1e-9 || frequencyMhz <= 0.0) return 0.0
        val wavelengthM = SPEED_OF_LIGHT_M_S / (frequencyMhz * 1_000_000.0)
        val d1M = d1Km * 1000.0
        val d2M = d2Km * 1000.0
        val totalM = totalKm * 1000.0
        return sqrt((wavelengthM * d1M * d2M) / totalM)
    }

    fun fsplDb(distanceKm: Double, frequencyMhz: Double): Double {
        if (distanceKm <= 1e-6 || frequencyMhz <= 0.0) return 0.0
        return 20.0 * log10(distanceKm) + 20.0 * log10(frequencyMhz) + 32.44
    }

    /**
     * Fresnel-Kirchhoff diffraction parameter.
     * [clearanceMeters] is ray height minus effective terrain; negative means the terrain is above the ray.
     */
    fun fresnelKirchhoffV(clearanceMeters: Double, fresnelRadiusMeters: Double): Double {
        if (fresnelRadiusMeters <= 1e-9) return if (clearanceMeters >= 0.0) -10.0 else 10.0
        return (-clearanceMeters * sqrt(2.0)) / fresnelRadiusMeters
    }

    /** ITU-R P.526 single knife-edge loss J(v) in dB. */
    fun knifeEdgeLossDbFromV(v: Double): Double {
        if (v <= KNIFE_EDGE_NEGLIGIBLE_V) return 0.0
        val term = v - 0.1
        val loss = 6.9 + 20.0 * log10(sqrt(term * term + 1.0) + term)
        return loss.coerceAtLeast(0.0)
    }

    fun knifeEdgeLossDb(clearanceMeters: Double, fresnelRadiusMeters: Double): Double {
        return knifeEdgeLossDbFromV(fresnelKirchhoffV(clearanceMeters, fresnelRadiusMeters))
    }

    /**
     * Approximate loss from normalized Fresnel clearance (clearance / F1).
     * Paths with at least 60% F1 clearance are treated as 0 dB, matching the planning criterion.
     */
    fun knifeEdgeLossDbFromFresnelRatio(minFresnelRatio: Double): Double {
        if (minFresnelRatio >= FRESNEL_CLEARANCE_FRACTION) return 0.0
        val v = (-minFresnelRatio * sqrt(2.0)).coerceIn(KNIFE_EDGE_NEGLIGIBLE_V, 12.0)
        return knifeEdgeLossDbFromV(v).coerceIn(0.0, 45.0)
    }

    data class PathSample(
        val distanceKm: Double,
        val terrainPlusBulgeMeters: Double
    )

    /**
     * Deygout multiple knife-edge diffraction.
     * [samples] must include the endpoints. Antenna heights are AMSL/MSL at those endpoints.
     */
    fun deygoutLossDb(
        samples: List<PathSample>,
        txAntennaMslMeters: Double,
        rxAntennaMslMeters: Double,
        frequencyMhz: Double = 906.875
    ): Double {
        if (samples.size < 3) return 0.0
        val peaks = diffractionPeaks(samples, txAntennaMslMeters, rxAntennaMslMeters, frequencyMhz)
        if (peaks.isEmpty()) return 0.0
        if (peaks.size == 1) {
            val peak = peaks.first()
            return knifeEdgeLossDb(peak.clearanceMeters, peak.fresnelRadiusMeters).coerceIn(0.0, 45.0)
        }
        return deygoutOnPeaks(
            peaks = peaks,
            startDist = samples.first().distanceKm,
            endDist = samples.last().distanceKm,
            startHeight = txAntennaMslMeters,
            endHeight = rxAntennaMslMeters,
            frequencyMhz = frequencyMhz,
            depth = 0
        ).coerceIn(0.0, 60.0)
    }

    private data class DiffractionPeak(
        val distanceKm: Double,
        val heightMeters: Double,
        val clearanceMeters: Double,
        val fresnelRadiusMeters: Double,
        val v: Double
    )

    private fun diffractionPeaks(
        samples: List<PathSample>,
        startHeight: Double,
        endHeight: Double,
        frequencyMhz: Double
    ): List<DiffractionPeak> {
        val startDist = samples.first().distanceKm
        val endDist = samples.last().distanceKm
        val spanKm = endDist - startDist
        if (spanKm <= 1e-6) return emptyList()
        val scored = samples.indices.map { i ->
            if (i == 0 || i == samples.lastIndex) {
                null
            } else {
                val d1 = samples[i].distanceKm - startDist
                val d2 = endDist - samples[i].distanceKm
                val t = d1 / spanKm
                val ray = startHeight + t * (endHeight - startHeight)
                val clearance = ray - samples[i].terrainPlusBulgeMeters
                val f1 = fresnelRadiusMeters(d1, d2, frequencyMhz, spanKm)
                DiffractionPeak(
                    distanceKm = samples[i].distanceKm,
                    heightMeters = samples[i].terrainPlusBulgeMeters,
                    clearanceMeters = clearance,
                    fresnelRadiusMeters = f1,
                    v = fresnelKirchhoffV(clearance, f1)
                )
            }
        }
        val peaks = mutableListOf<DiffractionPeak>()
        for (i in 1 until scored.lastIndex) {
            val cur = scored[i] ?: continue
            if (cur.v <= KNIFE_EDGE_NEGLIGIBLE_V) continue
            val prevV = scored[i - 1]?.v ?: Double.NEGATIVE_INFINITY
            val nextV = scored[i + 1]?.v ?: Double.NEGATIVE_INFINITY
            if (cur.v >= prevV && cur.v >= nextV) {
                peaks.add(cur)
            }
        }
        // A smooth bulge has one broad maximum; keep separated peaks only.
        val separated = mutableListOf<DiffractionPeak>()
        val minSepKm = max(0.25, spanKm * 0.08)
        for (peak in peaks.sortedByDescending { it.v }) {
            if (separated.all { abs(it.distanceKm - peak.distanceKm) >= minSepKm }) {
                separated.add(peak)
            }
        }
        return separated.sortedBy { it.distanceKm }
    }

    private fun deygoutOnPeaks(
        peaks: List<DiffractionPeak>,
        startDist: Double,
        endDist: Double,
        startHeight: Double,
        endHeight: Double,
        frequencyMhz: Double,
        depth: Int
    ): Double {
        if (peaks.isEmpty() || depth > 6) return 0.0
        val spanKm = endDist - startDist
        if (spanKm <= 1e-6) return 0.0
        var best: DiffractionPeak? = null
        var bestV = Double.NEGATIVE_INFINITY
        var bestClearance = 0.0
        var bestF1 = 0.0
        for (peak in peaks) {
            val d1 = peak.distanceKm - startDist
            val d2 = endDist - peak.distanceKm
            if (d1 <= 0.0 || d2 <= 0.0) continue
            val t = d1 / spanKm
            val ray = startHeight + t * (endHeight - startHeight)
            val clearance = ray - peak.heightMeters
            val f1 = fresnelRadiusMeters(d1, d2, frequencyMhz, spanKm)
            val v = fresnelKirchhoffV(clearance, f1)
            if (v > bestV) {
                bestV = v
                best = peak
                bestClearance = clearance
                bestF1 = f1
            }
        }
        val main = best ?: return 0.0
        if (bestV <= KNIFE_EDGE_NEGLIGIBLE_V) return 0.0
        val mainLoss = knifeEdgeLossDb(bestClearance, bestF1)
        val leftPeaks = peaks.filter { it.distanceKm < main.distanceKm - 1e-6 }
        val rightPeaks = peaks.filter { it.distanceKm > main.distanceKm + 1e-6 }
        val left = deygoutOnPeaks(leftPeaks, startDist, main.distanceKm, startHeight, main.heightMeters, frequencyMhz, depth + 1)
        val right = deygoutOnPeaks(rightPeaks, main.distanceKm, endDist, main.heightMeters, endHeight, frequencyMhz, depth + 1)
        return mainLoss + left + right
    }

    fun sampleCountForDistanceKm(distanceKm: Double, spacingMeters: Double = 40.0): Int {
        val safeSpacing = spacingMeters.coerceAtLeast(15.0)
        val raw = ceil((distanceKm.coerceAtLeast(0.05) * 1000.0) / safeSpacing).toInt() + 1
        return raw.coerceIn(64, 512)
    }

    fun receivedPowerDbm(
        txPowerDbm: Double,
        txGainDbi: Double,
        rxGainDbi: Double,
        txCableLossDb: Double,
        rxCableLossDb: Double,
        pathLossDb: Double
    ): Double {
        return txPowerDbm + txGainDbi + rxGainDbi - txCableLossDb.coerceAtLeast(0.0) -
            rxCableLossDb.coerceAtLeast(0.0) - pathLossDb
    }

    fun linkMarginDb(receivedPowerDbm: Double, sensitivityDbm: Double): Double {
        return receivedPowerDbm - sensitivityDbm
    }

    fun wavelengthMeters(frequencyMhz: Double): Double {
        return SPEED_OF_LIGHT_M_S / (frequencyMhz.coerceAtLeast(1.0) * 1_000_000.0)
    }

    fun clampSampleIndex(index: Int, size: Int): Int = min(max(index, 0), (size - 1).coerceAtLeast(0))
}
