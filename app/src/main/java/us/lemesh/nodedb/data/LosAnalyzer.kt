package us.lemesh.nodedb.data

import androidx.compose.ui.graphics.Color
import us.lemesh.nodedb.ui.theme.AlertErrorRed
import us.lemesh.nodedb.ui.theme.NodeDirectGreen
import us.lemesh.nodedb.ui.theme.NodeSelfAmber
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

enum class LosStatus(
    val label: String,
    val color: Color,
    val androidColorInt: Int
) {
    CLEAR_LOS(
        label = "Clear LoS",
        color = NodeDirectGreen,
        androidColorInt = 0xFF22C55E.toInt()
    ),
    MARGINAL_GRAZING(
        label = "Marginal / Grazing",
        color = NodeSelfAmber,
        androidColorInt = 0xFFEAB308.toInt()
    ),
    OBSTRUCTED(
        label = "Obstructed",
        color = AlertErrorRed,
        androidColorInt = 0xFFEF4444.toInt()
    )
}

enum class LosElevationSource(val label: String) {
    TERRARIUM_DEM("Terrarium DEM"),
    OPEN_METEO("Open-Meteo"),
    FLAT_FALLBACK("Flat Fallback")
}

enum class RfViabilityTier(
    val label: String,
    val color: Color,
    val androidColorInt: Int
) {
    VIABLE_CLEAR(
        label = "Viable Clear",
        color = NodeDirectGreen,
        androidColorInt = 0xFF22C55E.toInt()
    ),
    MARGINAL_GRAZING(
        label = "Fresnel Grazing",
        color = NodeSelfAmber,
        androidColorInt = 0xFFEAB308.toInt()
    ),
    WEAK_MARGIN(
        label = "Weak Margin",
        color = Color(0xFFF97316),
        androidColorInt = 0xFFF97316.toInt()
    ),
    OBSTRUCTED(
        label = "Terrain Blocked",
        color = AlertErrorRed,
        androidColorInt = 0xFFEF4444.toInt()
    )
}

data class LosEndpoint(
    val latitude: Double,
    val longitude: Double,
    val label: String,
    val shortLabel: String,
    val node: MeshNode? = null
)

data class LosSamplePoint(
    val index: Int,
    val latitude: Double,
    val longitude: Double,
    val distanceFromAKm: Double,
    val rawTerrainMeters: Double,
    val earthBulgeMeters: Double,
    val adjustedTerrainMeters: Double,
    val losRayMeters: Double,
    val fresnelRadiusMeters: Double,
    val fresnel60RadiusMeters: Double,
    val fresnel60UpperMeters: Double,
    val fresnel60LowerMeters: Double,
    val clearanceMeters: Double,
    val clearancePercentFresnel: Double?,
    val fresnel100UpperMeters: Double = losRayMeters + fresnelRadiusMeters,
    val fresnel100LowerMeters: Double = losRayMeters - fresnelRadiusMeters
)

data class LosAnalysisResult(
    val pointA: LosEndpoint,
    val pointB: LosEndpoint,
    val txHeightMeters: Double,
    val rxHeightMeters: Double,
    val frequencyMhz: Double,
    val totalDistanceKm: Double,
    val totalDistanceMiles: Double,
    val fsplDb: Double,
    val status: LosStatus,
    val samples: List<LosSamplePoint>,
    val worstSample: LosSamplePoint,
    val worstClearanceMeters: Double,
    val worstClearancePercentFresnel: Double?,
    val txPowerDbm: Double = RelayBridgeEngine.DEFAULT_TX_POWER_DBM,
    val txGainDbi: Double = RelayBridgeEngine.DEFAULT_ANTENNA_GAIN_DBI,
    val rxGainDbi: Double = RelayBridgeEngine.DEFAULT_ANTENNA_GAIN_DBI,
    val sensitivityDbm: Double = RelayBridgeEngine.DEFAULT_SENSITIVITY_DBM,
    val maxFresnel1RadiusMeters: Double = 0.0,
    val diffractionLossDb: Double = 0.0,
    val totalPathLossDb: Double = fsplDb,
    val predictedRssiDbm: Double = 0.0,
    val linkMarginDb: Double = 0.0,
    val viabilityTier: RfViabilityTier = RfViabilityTier.VIABLE_CLEAR,
    val requiredTxMastDeltaMeters: Double = 0.0,
    val requiredRxMastDeltaMeters: Double = 0.0,
    val requiredEqualMastDeltaMeters: Double = 0.0,
    val elevationSource: LosElevationSource = LosElevationSource.OPEN_METEO,
    val fadeMarginDb: Double = 0.0,
    val predictedSnrDb: Double = (predictedRssiDbm - LosAnalyzer.DEFAULT_LORA_NOISE_FLOOR_DBM)
        .coerceIn(LosAnalyzer.MIN_LORA_SNR_DB, LosAnalyzer.MAX_LORA_SNR_DB),
    val txCableLossDb: Double = 0.0,
    val rxCableLossDb: Double = 0.0,
    val modelName: String = RfPropagation.MODEL_NAME,
    val modelAssumptions: String = RfPropagation.MODEL_ASSUMPTIONS
)

object LosAnalyzer {
    const val DEFAULT_LORA_US_FREQ_MHZ = 906.875
    const val DEFAULT_SAMPLE_COUNT = 100

    fun sampleCountForDistanceKm(distanceKm: Double): Int =
        RfPropagation.sampleCountForDistanceKm(distanceKm)
    /** Effective thermal + receiver noise floor (dBm) for 915 MHz LoRa LongFast (250 kHz BW, ~6 dB NF). */
    const val DEFAULT_LORA_NOISE_FLOOR_DBM = -114.0
    const val MIN_LORA_SNR_DB = -20.0
    const val MAX_LORA_SNR_DB = 15.0

    fun nodeSightlineKey(node: MeshNode): String = "${node.num}:${node.id}"

    fun estimatePredictedSnrDb(predictedRssiDbm: Double): Double =
        (predictedRssiDbm - DEFAULT_LORA_NOISE_FLOOR_DBM).coerceIn(MIN_LORA_SNR_DB, MAX_LORA_SNR_DB)

    /**
     * Evaluates observed Meshtastic SNR/RSSI telemetry against the theoretical link-budget
     * prediction from [LosAnalyzer.analyze].
     *
     * Classification thresholds:
     * - Nominal (Green): within +/- 6 dB of theoretical prediction (or outperforming)
     * - Clutter / Foliage Loss (Amber): 6 dB to 12 dB below theoretical prediction
     * - Severe Obstruction / Hardware Anomaly (Red): > 12 dB below theoretical prediction
     */
    fun evaluateObservedVsPredicted(
        observedSnrDb: Double?,
        observedRssiDbm: Int?,
        predicted: LosAnalysisResult
    ): LinkDiagnosticSummary? {
        if (observedSnrDb == null) return null
        val predictedSnr = predicted.predictedSnrDb
        val deltaSnr = observedSnrDb - predictedSnr
        val deltaRssi = observedRssiDbm?.let { it.toDouble() - predicted.predictedRssiDbm }

        val tier = when {
            deltaSnr < -12.0 -> LinkDiagnosticTier.SEVERE_ANOMALY
            deltaSnr < -6.0 -> LinkDiagnosticTier.CLUTTER_LOSS
            else -> LinkDiagnosticTier.NOMINAL
        }
        val note = when (tier) {
            LinkDiagnosticTier.NOMINAL ->
                if (deltaSnr > 6.0) "Outperforming model (likely elevated site or higher antenna gain)"
                else "Within ±6 dB of theoretical RF link budget"
            LinkDiagnosticTier.CLUTTER_LOSS ->
                "6–12 dB below theory — check summer foliage, urban clutter, or roof edge"
            LinkDiagnosticTier.SEVERE_ANOMALY ->
                ">12 dB below theory — inspect canopy obstruction, feedline/connector loss, or antenna SWR"
        }

        return LinkDiagnosticSummary(
            observedSnrDb = observedSnrDb,
            predictedSnrDb = predictedSnr,
            deltaSnrDb = deltaSnr,
            observedRssiDbm = observedRssiDbm,
            predictedRssiDbm = predicted.predictedRssiDbm,
            deltaRssiDb = deltaRssi,
            tier = tier,
            diagnosticNote = note
        )
    }

    /**
     * Resolves the best available observed SNR between [selfNode] and [peerNode] from direct
     * NodeDB metrics or neighbor link telemetry arrays.
     */
    fun resolveObservedSnr(selfNode: MeshNode?, peerNode: MeshNode): Double? {
        val selfMatch = selfNode?.neighborLinks?.firstOrNull { n ->
            (peerNode.num != null && n.neighborNum == peerNode.num) ||
                (peerNode.id.isNotBlank() && n.neighborId.equals(peerNode.id, ignoreCase = true))
        }
        if (selfMatch != null) return selfMatch.snrDb
        val reverseMatch = if (selfNode != null) {
            peerNode.neighborLinks.firstOrNull { n ->
                (selfNode.num != null && n.neighborNum == selfNode.num) ||
                    (selfNode.id.isNotBlank() && n.neighborId.equals(selfNode.id, ignoreCase = true))
            }
        } else null
        if (reverseMatch != null) return reverseMatch.snrDb
        return peerNode.snr
    }

    /**
     * Generates [count] evenly spaced coordinates along the great-circle path
     * from [pointA] to [pointB] using spherical linear interpolation.
     */
    fun sampleGreatCirclePath(
        pointA: LosEndpoint,
        pointB: LosEndpoint,
        count: Int = DEFAULT_SAMPLE_COUNT
    ): List<Pair<Double, Double>> {
        require(count >= 2) { "Sample count must be at least 2." }

        val lat1 = Math.toRadians(pointA.latitude)
        val lon1 = Math.toRadians(pointA.longitude)
        val lat2 = Math.toRadians(pointB.latitude)
        val lon2 = Math.toRadians(pointB.longitude)

        val dLat = lat2 - lat1
        val dLon = lon2 - lon1
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(lat1) * cos(lat2) * sin(dLon / 2) * sin(dLon / 2)
        val angularDistance = 2.0 * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))

        if (angularDistance < 1e-12) {
            return List(count) { pointA.latitude to pointA.longitude }
        }

        val sinDelta = sin(angularDistance)
        return List(count) { index ->
            val f = index.toDouble() / (count - 1).toDouble()
            val weightA = sin((1.0 - f) * angularDistance) / sinDelta
            val weightB = sin(f * angularDistance) / sinDelta

            val x = weightA * cos(lat1) * cos(lon1) + weightB * cos(lat2) * cos(lon2)
            val y = weightA * cos(lat1) * sin(lon1) + weightB * cos(lat2) * sin(lon2)
            val z = weightA * sin(lat1) + weightB * sin(lat2)

            val lat = Math.toDegrees(atan2(z, sqrt(x * x + y * y)))
            val lon = Math.toDegrees(atan2(y, x))
            lat to lon
        }
    }

    fun analyze(
        pointA: LosEndpoint,
        pointB: LosEndpoint,
        coordinates: List<Pair<Double, Double>>,
        elevationsMeters: List<Double>,
        txHeightMeters: Double,
        rxHeightMeters: Double,
        frequencyMhz: Double,
        txPowerDbm: Double = RelayBridgeEngine.DEFAULT_TX_POWER_DBM,
        txGainDbi: Double = RelayBridgeEngine.DEFAULT_ANTENNA_GAIN_DBI,
        rxGainDbi: Double = RelayBridgeEngine.DEFAULT_ANTENNA_GAIN_DBI,
        sensitivityDbm: Double = RelayBridgeEngine.DEFAULT_SENSITIVITY_DBM,
        elevationSource: LosElevationSource = LosElevationSource.OPEN_METEO,
        fadeMarginDb: Double = 0.0,
        txCableLossDb: Double = 0.0,
        rxCableLossDb: Double = 0.0
    ): LosAnalysisResult {
        require(coordinates.size >= 2 && coordinates.size == elevationsMeters.size) {
            "Coordinates and elevation samples must match and have at least 2 points."
        }
        val safeTxHeight = txHeightMeters.coerceAtLeast(0.0)
        val safeRxHeight = rxHeightMeters.coerceAtLeast(0.0)
        val safeFreqMhz = frequencyMhz.coerceAtLeast(1.0)
        val totalKm = MeshGeoUtils.haversineKm(
            pointA.latitude,
            pointA.longitude,
            pointB.latitude,
            pointB.longitude
        )
        val totalMiles = MeshGeoUtils.kmToMiles(totalKm)

        val fsplDb = RfPropagation.fsplDb(totalKm, safeFreqMhz)

        val antennaAElev = elevationsMeters.first() + safeTxHeight
        val antennaBElev = elevationsMeters.last() + safeRxHeight
        val count = coordinates.size

        var maxFresnel1 = 0.0
        var reqEqualDelta = 0.0
        var reqTxDelta = 0.0
        var reqRxDelta = 0.0

        val samples = coordinates.mapIndexed { index, (lat, lon) ->
            val t = index.toDouble() / (count - 1).toDouble()
            val d1Km = MeshGeoUtils.haversineKm(pointA.latitude, pointA.longitude, lat, lon)
                .coerceIn(0.0, totalKm)
            val d2Km = (totalKm - d1Km).coerceAtLeast(0.0)

            val bulgeMeters = RfPropagation.earthBulgeMeters(d1Km, d2Km)

            val rawTerrain = elevationsMeters[index]
            val adjustedTerrain = rawTerrain + bulgeMeters
            val rayMeters = antennaAElev + t * (antennaBElev - antennaAElev)

            val fresnel1 = RfPropagation.fresnelRadiusMeters(d1Km, d2Km, safeFreqMhz, totalKm)
            if (fresnel1 > maxFresnel1) {
                maxFresnel1 = fresnel1
            }

            val fresnel60 = fresnel1 * 0.60
            val clearance = rayMeters - adjustedTerrain
            val clearancePercent = if (fresnel1 > 1e-6) {
                (clearance / fresnel1) * 100.0
            } else {
                null
            }

            if (index in 1 until (count - 1)) {
                val deficit60 = (adjustedTerrain + fresnel60) - rayMeters
                if (deficit60 > 0.0) {
                    reqEqualDelta = max(reqEqualDelta, deficit60)
                    reqTxDelta = max(reqTxDelta, deficit60 / (1.0 - t).coerceAtLeast(0.05))
                    reqRxDelta = max(reqRxDelta, deficit60 / t.coerceAtLeast(0.05))
                }
            }

            LosSamplePoint(
                index = index,
                latitude = lat,
                longitude = lon,
                distanceFromAKm = d1Km,
                rawTerrainMeters = rawTerrain,
                earthBulgeMeters = bulgeMeters,
                adjustedTerrainMeters = adjustedTerrain,
                losRayMeters = rayMeters,
                fresnelRadiusMeters = fresnel1,
                fresnel60RadiusMeters = fresnel60,
                fresnel60UpperMeters = rayMeters + fresnel60,
                fresnel60LowerMeters = rayMeters - fresnel60,
                clearanceMeters = clearance,
                clearancePercentFresnel = clearancePercent,
                fresnel100UpperMeters = rayMeters + fresnel1,
                fresnel100LowerMeters = rayMeters - fresnel1
            )
        }

        val interiorSamples = if (samples.size > 2) samples.subList(1, samples.size - 1) else samples

        val hasDirectObstruction = interiorSamples.any { it.adjustedTerrainMeters > it.losRayMeters }
        val hasFresnelIntrusion = !hasDirectObstruction && interiorSamples.any {
            it.adjustedTerrainMeters > it.fresnel60LowerMeters
        }

        val status = when {
            hasDirectObstruction -> LosStatus.OBSTRUCTED
            hasFresnelIntrusion -> LosStatus.MARGINAL_GRAZING
            else -> LosStatus.CLEAR_LOS
        }

        val worstSample = when {
            hasDirectObstruction -> interiorSamples.minBy { it.clearanceMeters }
            else -> interiorSamples.minBy { it.clearancePercentFresnel ?: Double.POSITIVE_INFINITY }
        }

        val diffractionProfile = samples.map { sample ->
            RfPropagation.PathSample(
                distanceKm = sample.distanceFromAKm,
                terrainPlusBulgeMeters = sample.adjustedTerrainMeters
            )
        }
        val minFresnelRatio = (worstSample.clearancePercentFresnel ?: 100.0) / 100.0
        val diffractionLossDb = if (minFresnelRatio >= RfPropagation.FRESNEL_CLEARANCE_FRACTION) {
            0.0
        } else {
            RfPropagation.deygoutLossDb(diffractionProfile, antennaAElev, antennaBElev, safeFreqMhz)
        }

        val safeFadeMarginDb = fadeMarginDb.coerceAtLeast(0.0)
        val safeTxCable = txCableLossDb.coerceAtLeast(0.0)
        val safeRxCable = rxCableLossDb.coerceAtLeast(0.0)
        val totalPathLossDb = fsplDb + diffractionLossDb + safeFadeMarginDb
        val predictedRssiDbm = RfPropagation.receivedPowerDbm(
            txPowerDbm = txPowerDbm,
            txGainDbi = txGainDbi,
            rxGainDbi = rxGainDbi,
            txCableLossDb = safeTxCable,
            rxCableLossDb = safeRxCable,
            pathLossDb = totalPathLossDb
        )
        val linkMarginDb = RfPropagation.linkMarginDb(predictedRssiDbm, sensitivityDbm)
        val predictedSnrDb = estimatePredictedSnrDb(predictedRssiDbm)

        val viabilityTier = when {
            status == LosStatus.OBSTRUCTED -> RfViabilityTier.OBSTRUCTED
            linkMarginDb < 0.0 -> RfViabilityTier.WEAK_MARGIN
            status == LosStatus.MARGINAL_GRAZING || linkMarginDb < 6.0 -> RfViabilityTier.MARGINAL_GRAZING
            else -> RfViabilityTier.VIABLE_CLEAR
        }

        val roundedEqual = if (reqEqualDelta > 1e-3) ceil((reqEqualDelta + 1e-4) * 10.0) / 10.0 else 0.0
        val roundedTx = if (reqTxDelta > 1e-3) ceil((reqTxDelta + 1e-4) * 10.0) / 10.0 else 0.0
        val roundedRx = if (reqRxDelta > 1e-3) ceil((reqRxDelta + 1e-4) * 10.0) / 10.0 else 0.0

        return LosAnalysisResult(
            pointA = pointA,
            pointB = pointB,
            txHeightMeters = safeTxHeight,
            rxHeightMeters = safeRxHeight,
            frequencyMhz = safeFreqMhz,
            totalDistanceKm = totalKm,
            totalDistanceMiles = totalMiles,
            fsplDb = fsplDb,
            status = status,
            samples = samples,
            worstSample = worstSample,
            worstClearanceMeters = worstSample.clearanceMeters,
            worstClearancePercentFresnel = worstSample.clearancePercentFresnel,
            txPowerDbm = txPowerDbm,
            txGainDbi = txGainDbi,
            rxGainDbi = rxGainDbi,
            sensitivityDbm = sensitivityDbm,
            maxFresnel1RadiusMeters = maxFresnel1,
            diffractionLossDb = diffractionLossDb,
            totalPathLossDb = totalPathLossDb,
            predictedRssiDbm = predictedRssiDbm,
            linkMarginDb = linkMarginDb,
            viabilityTier = viabilityTier,
            requiredTxMastDeltaMeters = roundedTx,
            requiredRxMastDeltaMeters = roundedRx,
            requiredEqualMastDeltaMeters = roundedEqual,
            elevationSource = elevationSource,
            fadeMarginDb = safeFadeMarginDb,
            predictedSnrDb = predictedSnrDb,
            txCableLossDb = safeTxCable,
            rxCableLossDb = safeRxCable,
            modelName = RfPropagation.MODEL_NAME,
            modelAssumptions = RfPropagation.MODEL_ASSUMPTIONS
        )
    }
}
