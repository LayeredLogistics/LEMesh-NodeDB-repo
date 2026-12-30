package us.lemesh.nodedb.data

import android.graphics.Bitmap
import android.graphics.Color
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

data class BridgeParams(
    val txLat: Double,
    val txLon: Double,
    val txLabel: String,
    val txNode: MeshNode? = null,
    val rxLat: Double,
    val rxLon: Double,
    val rxLabel: String,
    val rxNode: MeshNode? = null,
    val txAntennaHeightMeters: Double = 10.0,
    val rxAntennaHeightMeters: Double = 10.0,
    val relayAntennaHeightMeters: Double = 15.0,
    val radiusKm: Int = 25,
    val frequencyMhz: Double = LosAnalyzer.DEFAULT_LORA_US_FREQ_MHZ,
    val txPowerDbm: Double = RelayBridgeEngine.DEFAULT_TX_POWER_DBM,
    val antennaGainDbi: Double = RelayBridgeEngine.DEFAULT_ANTENNA_GAIN_DBI,
    val sensitivityDbm: Double = RelayBridgeEngine.DEFAULT_SENSITIVITY_DBM,
    val rxPowerDbm: Double = txPowerDbm,
    val rxAntennaGainDbi: Double = antennaGainDbi,
    val rxSensitivityDbm: Double = sensitivityDbm,
    val relayPowerDbm: Double = txPowerDbm,
    val relayAntennaGainDbi: Double = antennaGainDbi,
    val relaySensitivityDbm: Double = sensitivityDbm,
    val fadeMarginDb: Double = 0.0,
    val txConfigLocked: Boolean = false,
    val rxConfigLocked: Boolean = false,
    val txCableLossDb: Double = 0.0,
    val rxCableLossDb: Double = 0.0,
    val relayCableLossDb: Double = 0.0,
    val siteConstraints: BridgeSiteConstraints = BridgeSiteConstraints()
) {
    val txAntennaGainDbi: Double get() = antennaGainDbi
    val txSensitivityDbm: Double get() = sensitivityDbm
}

enum class LinkStatus(val label: String) {
    PASS("PASS"),
    MARGINAL("MARGINAL"),
    FAIL("FAIL")
}

data class TxRxSiteConfig(
    val latitude: Double? = null,
    val longitude: Double? = null,
    val label: String = "",
    val antennaHeightMeters: Double = 10.0,
    val txPowerDbm: Double = RelayBridgeEngine.DEFAULT_TX_POWER_DBM,
    val antennaGainDbi: Double = RelayBridgeEngine.DEFAULT_ANTENNA_GAIN_DBI,
    val sensitivityDbm: Double = RelayBridgeEngine.DEFAULT_SENSITIVITY_DBM,
    val isConfigLocked: Boolean = false
)

sealed class FixAction {
    data class UpdateTxMastAgl(val newHeightMeters: Double) : FixAction()
    data class UpdateRxMastAgl(val newHeightMeters: Double) : FixAction()
    data class UpdateTxRf(
        val txPowerDbm: Double? = null,
        val antennaGainDbi: Double? = null,
        val sensitivityDbm: Double? = null
    ) : FixAction()
    data class UpdateRxRf(
        val txPowerDbm: Double? = null,
        val antennaGainDbi: Double? = null,
        val sensitivityDbm: Double? = null
    ) : FixAction()
    data class DeployRelayCandidate(
        val candidateIndex: Int,
        val candidate: RelayCandidate
    ) : FixAction()
    data class ChangeModemPreset(
        val presetName: String,
        val sensitivityDbm: Double
    ) : FixAction()
}

data class BridgeFixOption(
    val id: String,
    val rank: Int,
    val title: String,
    val deltaDescription: String,
    val marginGainDb: Double,
    val projectedCombinedMarginDb: Double,
    val projectedStatus: LinkStatus,
    val action: FixAction
)

data class CombinedFixProjection(
    val totalGainDb: Double,
    val projectedCombinedMarginDb: Double,
    val projectedStatus: LinkStatus
)

enum class BridgeLinkSegment(val label: String) {
    DIRECT("Direct TX–RX"),
    TX_TO_RELAY("TX → Relay"),
    RELAY_TO_RX("Relay → RX")
}

data class HopObstructionPoint(
    val latitude: Double,
    val longitude: Double,
    val distanceFromOriginKm: Double,
    val terrainElevationMeters: Double,
    val earthBulgeMeters: Double,
    val effectiveTerrainMeters: Double,
    val rayElevationMeters: Double,
    val clearanceMeters: Double,
    val fresnelRatio: Double,
    val status: ViewshedPointStatus
)

data class BridgeObstructionItem(
    val id: String,
    val segment: BridgeLinkSegment,
    val rankWithinSegment: Int,
    val point: HopObstructionPoint
)

enum class BridgeProfileMode(val label: String) {
    DIRECT("Direct TX–RX"),
    RELAY("TX → Relay → RX")
}

data class BridgeProfileSample(
    val latitude: Double,
    val longitude: Double,
    val distanceFromStartKm: Double,
    val terrainElevationMeters: Double,
    val earthBulgeMeters: Double,
    val effectiveTerrainMeters: Double,
    val rayElevationMeters: Double,
    val fresnel60LowerMeters: Double,
    val fresnel60UpperMeters: Double,
    val clearanceMeters: Double,
    val fresnelRatio: Double,
    val status: ViewshedPointStatus,
    val segment: BridgeLinkSegment = BridgeLinkSegment.DIRECT
)

data class BridgeCompositeProfile(
    val mode: BridgeProfileMode,
    val samples: List<BridgeProfileSample>,
    val totalDistanceKm: Double,
    val relayHingeIndex: Int?,
    val relayHingeDistanceKm: Double?,
    val relayGroundMeters: Double?,
    val relayAntennaMeters: Double?,
    val txAntennaMeters: Double,
    val rxAntennaMeters: Double,
    val visibleObstructions: List<BridgeObstructionItem>
)

data class BridgeHopEvaluation(
    val distanceKm: Double,
    val status: ViewshedPointStatus,
    val predictedRssiDbm: Double,
    val linkMarginDb: Double,
    val worstClearanceMeters: Double,
    val minFresnelRatio: Double,
    val worstObstruction: HopObstructionPoint? = null,
    val obstructions: List<HopObstructionPoint> = emptyList(),
    val profileSamples: List<BridgeProfileSample> = emptyList(),
    val reverseRssiDbm: Double = predictedRssiDbm,
    val reverseLinkMarginDb: Double = linkMarginDb,
    val bottleneckLinkMarginDb: Double = min(linkMarginDb, reverseLinkMarginDb)
) {
    val forwardPasses: Boolean get() = linkMarginDb >= 0.0
    val reversePasses: Boolean get() = reverseLinkMarginDb >= 0.0
    val isBidirectionalViable: Boolean get() = forwardPasses && reversePasses
}

enum class BridgeRankTier {
    MUTUAL_CLEAR_LOS,
    GRAZING_BRIDGE,
    OBSTRUCTED_FALLBACK
}

data class RelayCandidate(
    val rank: Int,
    val latitude: Double,
    val longitude: Double,
    val groundElevationMeters: Double,
    val txHop: BridgeHopEvaluation,
    val rxHop: BridgeHopEvaluation,
    val worstLinkMarginDb: Double,
    val minFresnelRatio: Double,
    val tier: BridgeRankTier,
    val inViewshedOverlap: Boolean,
    val selectionReason: String = "",
    val onLand: Boolean = true,
    val distanceToRoadKm: Double? = null
)

data class BridgeResult(
    val params: BridgeParams,
    val txGroundElevationMeters: Double,
    val rxGroundElevationMeters: Double,
    val directDistanceKm: Double,
    val directBaseline: BridgeHopEvaluation,
    val bitmap: Bitmap,
    val northLat: Double,
    val southLat: Double,
    val westLon: Double,
    val eastLon: Double,
    val txCoveredAreaKm2: Double,
    val rxCoveredAreaKm2: Double,
    val mutualOverlapAreaKm2: Double,
    val candidatesEvaluated: Int,
    val topCandidates: List<RelayCandidate>,
    val tileCountUsed: Int,
    val computeTimeMs: Long,
    val txField: PolarVisibilityField? = null,
    val rxField: PolarVisibilityField? = null,
    val siteFilterNote: String = "",
    val modelAssumptions: String = RfPropagation.MODEL_ASSUMPTIONS
)

enum class LiveFresnelLinkTier {
    CLEAR,
    GRAZING,
    BLOCKED
}

data class LiveFresnelSamplePoint(
    val index: Int,
    val distanceKm: Double,
    val groundElevationM: Double,
    val earthBulgeM: Double,
    val effectiveTerrainM: Double,
    val losRayElevationM: Double,
    val fresnelRadiusM: Double,
    val fresnel60LowerM: Double,
    val fresnel60UpperM: Double,
    val clearanceM: Double,
    val fresnelRatio: Double
) {
    val fresnel60ClearancePct: Double
        get() = if (fresnelRadiusM > 0.001) {
            (clearanceM / (0.60 * fresnelRadiusM)) * 100.0
        } else if (clearanceM >= 0.0) {
            100.0
        } else {
            0.0
        }
}

data class LiveFresnelRibbonData(
    val samples: List<LiveFresnelSamplePoint>,
    val totalDistanceKm: Double,
    val frequencyMhz: Double,
    val txGroundElevationM: Double,
    val rxGroundElevationM: Double,
    val txAntennaHeightM: Double,
    val rxAntennaHeightM: Double,
    val bottleneckIndex: Int,
    val minFresnelClearanceRatio: Double,
    val obstructionDepthM: Double,
    val worstClearanceM: Double,
    val bottleneckDistanceKm: Double,
    val peakObstacleElevationM: Double,
    val diffractionLossDb: Double,
    val linkMarginDb: Double,
    val tier: LiveFresnelLinkTier,
    val activeFollowLabel: String,
    val isPreviewMode: Boolean,
    val minTerrainElevationM: Double,
    val maxTerrainElevationM: Double,
    val maxEnvelopeElevationM: Double,
    val updatedAtMs: Long
) {
    val minFresnel60ClearancePct: Double
        get() = (minFresnelClearanceRatio / 0.60) * 100.0
}

object RelayBridgeEngine {
    private const val EARTH_RADIUS_KM = 6371.0088
    private const val K_FACTOR = 4.0 / 3.0
    private const val EFFECTIVE_EARTH_RADIUS_KM = EARTH_RADIUS_KM * K_FACTOR
    private const val DIFFRACTION_MARGIN_METERS = 6.0
    private const val RX_NOMINAL_AGL_METERS = 2.0
    private const val HOP_SAMPLE_COUNT = 64
    private const val SEED_SCAN_SIZE = 512
    private const val MAX_STAGE2_CANDIDATES = 160
    private const val STAGE1_PRUNE_CLEARANCE_THRESHOLD_M = -45.0
    private const val STAGE1_MIN_SURVIVOR_FLOOR = 24
    const val RASTER_SIZE = 1024

    const val DEFAULT_TX_POWER_DBM = 22.0
    const val DEFAULT_ANTENNA_GAIN_DBI = 3.0
    const val DEFAULT_SENSITIVITY_DBM = -130.0

    fun computeBridgeBounds(params: BridgeParams): DoubleArray {
        val radiusKm = params.radiusKm.coerceIn(1, ViewshedEngine.MAX_SUPPORTED_RADIUS_KM).toDouble()
        val latPad = (radiusKm / 111.12) * 1.04
        val txCos = cos(Math.toRadians(params.txLat)).coerceAtLeast(0.15)
        val rxCos = cos(Math.toRadians(params.rxLat)).coerceAtLeast(0.15)
        val txLonPad = (radiusKm / (111.32 * txCos)) * 1.04
        val rxLonPad = (radiusKm / (111.32 * rxCos)) * 1.04

        val north = (max(params.txLat, params.rxLat) + latPad).coerceAtMost(85.0)
        val south = (min(params.txLat, params.rxLat) - latPad).coerceAtLeast(-85.0)
        val west = min(params.txLon - txLonPad, params.rxLon - rxLonPad)
        val east = max(params.txLon + txLonPad, params.rxLon + rxLonPad)
        return doubleArrayOf(north, south, west, east)
    }

    suspend fun computeBridgeAnalysisSuspend(
        params: BridgeParams,
        grid: TerrariumTileGrid,
        landWaterMask: LandWaterMask = LandWaterMask(grid)
    ): BridgeResult {
        val ctx = currentCoroutineContext()
        return computeBridgeAnalysis(
            params = params,
            grid = grid,
            checkCancellation = { ctx.ensureActive() },
            landWaterMask = landWaterMask
        )
    }

    fun computeBridgeAnalysis(
        params: BridgeParams,
        grid: TerrariumTileGrid,
        checkCancellation: (() -> Unit)? = null,
        enableStage1Pruning: Boolean = true,
        landWaterMask: LandWaterMask = LandWaterMask(grid)
    ): BridgeResult {
        checkCancellation?.invoke()
        val startMs = System.currentTimeMillis()
        val freqMhz = params.frequencyMhz.coerceAtLeast(1.0)
        val freqGhz = freqMhz / 1000.0

        val txGroundElev = grid.sampleElevation(params.txLat, params.txLon) ?: 0.0
        val rxGroundElev = grid.sampleElevation(params.rxLat, params.rxLon) ?: 0.0
        val directDistKm = MeshGeoUtils.haversineKm(params.txLat, params.txLon, params.rxLat, params.rxLon)

        val directBaseline = evaluateHop(
            latA = params.txLat,
            lonA = params.txLon,
            heightAMeters = params.txAntennaHeightMeters,
            latB = params.rxLat,
            lonB = params.rxLon,
            heightBMeters = params.rxAntennaHeightMeters,
            freqMhz = freqMhz,
            freqGhz = freqGhz,
            eirpDbm = params.txPowerDbm + params.txAntennaGainDbi + params.rxAntennaGainDbi,
            sensitivityDbm = params.rxSensitivityDbm,
            grid = grid,
            collectObstructionPeaks = true,
            reverseEirpDbm = params.rxPowerDbm + params.rxAntennaGainDbi + params.txAntennaGainDbi,
            reverseSensitivityDbm = params.txSensitivityDbm,
            fadeMarginDb = params.fadeMarginDb,
            txCableLossDb = params.txCableLossDb,
            rxCableLossDb = params.rxCableLossDb
        )

        val clampedRadiusKm = params.radiusKm.coerceIn(1, ViewshedEngine.MAX_SUPPORTED_RADIUS_KM).toDouble()

        val txBidirectionalThreshold = max(params.relaySensitivityDbm, params.txSensitivityDbm)
        val txBidirectionalEffectiveEirp = min(
            params.txPowerDbm - params.relaySensitivityDbm,
            params.relayPowerDbm - params.txSensitivityDbm
        ) + params.txAntennaGainDbi + params.relayAntennaGainDbi + txBidirectionalThreshold

        val rxBidirectionalThreshold = max(params.relaySensitivityDbm, params.rxSensitivityDbm)
        val rxBidirectionalEffectiveEirp = min(
            params.rxPowerDbm - params.relaySensitivityDbm,
            params.relayPowerDbm - params.rxSensitivityDbm
        ) + params.rxAntennaGainDbi + params.relayAntennaGainDbi + rxBidirectionalThreshold

        val txField = computePolarField(
            originLat = params.txLat,
            originLon = params.txLon,
            antennaHeightMeters = params.txAntennaHeightMeters,
            radiusKm = clampedRadiusKm,
            freqMhz = freqMhz,
            freqGhz = freqGhz,
            eirpDbm = txBidirectionalEffectiveEirp,
            sensitivityDbm = txBidirectionalThreshold,
            grid = grid,
            checkCancellation = checkCancellation,
            fadeMarginDb = params.fadeMarginDb
        )

        val rxField = computePolarField(
            originLat = params.rxLat,
            originLon = params.rxLon,
            antennaHeightMeters = params.rxAntennaHeightMeters,
            radiusKm = clampedRadiusKm,
            freqMhz = freqMhz,
            freqGhz = freqGhz,
            eirpDbm = rxBidirectionalEffectiveEirp,
            sensitivityDbm = rxBidirectionalThreshold,
            grid = grid,
            checkCancellation = checkCancellation,
            fadeMarginDb = params.fadeMarginDb
        )

        val bounds = computeBridgeBounds(params)
        val northLat = bounds[0]
        val southLat = bounds[1]
        val westLon = bounds[2]
        val eastLon = bounds[3]

        // Collect mutual-overlap seeds & area on a fast scan grid, then render crisp 1024px bitmap
        val mercNorth = latToMercY(northLat)
        val mercSouth = latToMercY(southLat)
        val mercSpan = mercSouth - mercNorth
        val lonSpan = eastLon - westLon

        val midLatCos = cos(Math.toRadians((northLat + southLat) * 0.5)).coerceAtLeast(0.15)
        val totalHeightKm = (northLat - southLat) * 111.132
        val totalWidthKm = lonSpan * 111.320 * midLatCos
        val pixelAreaKm2 = (totalWidthKm / SEED_SCAN_SIZE) * (totalHeightKm / SEED_SCAN_SIZE)

        var overlapPixels = 0
        val overlapSeeds = ArrayList<Pair<Double, Double>>(512)

        for (py in 0 until SEED_SCAN_SIZE) {
            if ((py and 31) == 0) checkCancellation?.invoke()
            val yFrac = (py + 0.5) / SEED_SCAN_SIZE.toDouble()
            val lat = mercYToLat(mercNorth + yFrac * mercSpan)
            for (px in 0 until SEED_SCAN_SIZE) {
                val xFrac = (px + 0.5) / SEED_SCAN_SIZE.toDouble()
                val lon = westLon + xFrac * lonSpan

                val txSt = txField.statusAt(lat, lon)
                if (txSt == ViewshedPointStatus.OBSTRUCTED.code) continue
                val rxSt = rxField.statusAt(lat, lon)
                if (rxSt == ViewshedPointStatus.OBSTRUCTED.code) continue

                overlapPixels++
                if (py % 8 == 0 && px % 8 == 0) {
                    overlapSeeds.add(lat to lon)
                }
            }
        }

        checkCancellation?.invoke()
        val bitmap = PolarVisibilityField.rasterizeDualBridgeSubRegion(
            txField = txField,
            rxField = rxField,
            sensitivityDbm = max(txBidirectionalThreshold, rxBidirectionalThreshold),
            renderNorthLat = northLat,
            renderSouthLat = southLat,
            renderWestLon = westLon,
            renderEastLon = eastLon,
            width = RASTER_SIZE,
            height = RASTER_SIZE
        )
        val overlapAreaKm2 = overlapPixels * pixelAreaKm2

        // Build candidate search grid: Mutual viewshed overlap seeds + Elliptical corridor grid
        val candidateCoords = LinkedHashMap<Long, Triple<Double, Double, Boolean>>()
        fun addCandidate(lat: Double, lon: Double, inOverlap: Boolean) {
            val qLat = (lat * 2000.0).roundToInt().toLong()
            val qLon = (lon * 2000.0).roundToInt().toLong()
            val key = (qLat shl 32) xor (qLon and 0xFFFFFFFFL)
            val prev = candidateCoords[key]
            if (prev == null || (inOverlap && !prev.third)) {
                candidateCoords[key] = Triple(lat, lon, inOverlap)
            }
        }

        overlapSeeds.forEach { (lat, lon) -> addCandidate(lat, lon, true) }

        // Rotated elliptical corridor grid spanning between TX and RX
        val midLat = (params.txLat + params.rxLat) * 0.5
        val midLon = (params.txLon + params.rxLon) * 0.5
        val corridorCos = cos(Math.toRadians(midLat)).coerceAtLeast(0.15)
        val dxSpanKm = (params.rxLon - params.txLon) * 111.320 * corridorCos
        val dySpanKm = (params.rxLat - params.txLat) * 111.132
        val axisLenKm = sqrt(dxSpanKm * dxSpanKm + dySpanKm * dySpanKm).coerceAtLeast(1.0)
        val ux = dxSpanKm / axisLenKm
        val uy = dySpanKm / axisLenKm
        val pxVec = -uy
        val pyVec = ux

        val halfLongKm = max(clampedRadiusKm * 0.65, axisLenKm * 0.62)
        val halfCrossKm = max(3.5, min(clampedRadiusKm, axisLenKm * 0.42 + 2.5))
        val ellipseLimitKm = max(axisLenKm * 1.45, axisLenKm + 6.0)

        val uSteps = 28
        val vSteps = 18
        for (ui in 0..uSteps) {
            checkCancellation?.invoke()
            val uFrac = -1.0 + (2.0 * ui) / uSteps
            val alongKm = uFrac * halfLongKm
            for (vi in 0..vSteps) {
                val vFrac = -1.0 + (2.0 * vi) / vSteps
                val crossKm = vFrac * halfCrossKm
                val gxKm = alongKm * ux + crossKm * pxVec
                val gyKm = alongKm * uy + crossKm * pyVec
                val cLat = midLat + gyKm / 111.132
                val cLon = midLon + gxKm / (111.320 * corridorCos)

                val dTx = MeshGeoUtils.haversineKm(params.txLat, params.txLon, cLat, cLon)
                val dRx = MeshGeoUtils.haversineKm(cLat, cLon, params.rxLat, params.rxLon)
                if (dTx < 0.25 || dRx < 0.25) continue
                if (dTx + dRx > ellipseLimitKm) continue

                val txVis = txField.statusAt(cLat, cLon) != ViewshedPointStatus.OBSTRUCTED.code
                val rxVis = rxField.statusAt(cLat, cLon) != ViewshedPointStatus.OBSTRUCTED.code
                addCandidate(cLat, cLon, txVis && rxVis)
            }
        }

        // Stage 1: Fast Geometric & Horizon Pre-Filter (zero ray-profile allocations).
        // Reject water, excluded, and deeply occluded valley cells before Fresnel raymarching.
        val txAntAbs = txGroundElev + params.txAntennaHeightMeters.coerceAtLeast(0.5)
        val rxAntAbs = rxGroundElev + params.rxAntennaHeightMeters.coerceAtLeast(0.5)
        val baselineElev = (txGroundElev + rxGroundElev) * 0.5
        val constraints = params.siteConstraints
        var rejectedWater = 0
        var rejectedConstraint = 0

        val stage1Scored = ArrayList<Stage1Candidate>(candidateCoords.size)
        var stage1Counter = 0
        for ((lat, lon, inOverlap) in candidateCoords.values) {
            if ((stage1Counter++ and 63) == 0) checkCancellation?.invoke()
            val reject = landWaterMask.rejectionReason(lat, lon, constraints)
            if (reject != null) {
                if (reject.startsWith("Water")) rejectedWater++ else rejectedConstraint++
                continue
            }
            val candElev = grid.sampleElevation(lat, lon) ?: baselineElev
            val relayAntAbs = candElev + params.relayAntennaHeightMeters.coerceAtLeast(0.5)
            val txClearance = estimateFastGeometricClearanceMeters(
                latA = params.txLat,
                lonA = params.txLon,
                antAMeters = txAntAbs,
                latB = lat,
                lonB = lon,
                antBMeters = relayAntAbs,
                grid = grid
            )
            val rxClearance = estimateFastGeometricClearanceMeters(
                latA = lat,
                lonA = lon,
                antAMeters = relayAntAbs,
                latB = params.rxLat,
                lonB = params.rxLon,
                antBMeters = rxAntAbs,
                grid = grid
            )
            val minGeomClearance = min(txClearance, rxClearance)
            val geomViableBonus = if (minGeomClearance >= -6.0) 1500.0 else 0.0
            val overlapBonus = if (inOverlap) 2500.0 else 0.0
            val prominence = (candElev - baselineElev).coerceAtLeast(0.0)
            val localHigh = landWaterMask.localProminenceMeters(lat, lon).coerceAtLeast(0.0)
            val roadKm = landWaterMask.distanceToNearestRoadKm(lat, lon)
            val roadBonus = if (roadKm != null) (8.0 - roadKm).coerceIn(0.0, 8.0) * 40.0 else 0.0
            val score = overlapBonus + geomViableBonus +
                minGeomClearance.coerceIn(-120.0, 120.0) * 6.0 +
                candElev + prominence * 0.5 + localHigh * 4.0 + roadBonus
            stage1Scored.add(
                Stage1Candidate(
                    lat = lat,
                    lon = lon,
                    inOverlap = inOverlap,
                    groundElev = candElev,
                    minGeomClearance = minGeomClearance,
                    score = score
                )
            )
        }

        stage1Scored.sortByDescending { it.score }
        val stage2Pool = if (enableStage1Pruning) {
            val nonOccludedStage1 = stage1Scored.filter {
                it.inOverlap || it.minGeomClearance >= STAGE1_PRUNE_CLEARANCE_THRESHOLD_M
            }
            if (nonOccludedStage1.size >= STAGE1_MIN_SURVIVOR_FLOOR) {
                nonOccludedStage1.take(MAX_STAGE2_CANDIDATES)
            } else {
                stage1Scored.take(MAX_STAGE2_CANDIDATES)
            }
        } else {
            stage1Scored
        }

        // Stage 2: Full RF, 60% Fresnel, knife-edge diffraction & bidirectional link-budget evaluation
        val txToRelayFwdEirp = params.txPowerDbm + params.txAntennaGainDbi + params.relayAntennaGainDbi
        val relayToTxRevEirp = params.relayPowerDbm + params.relayAntennaGainDbi + params.txAntennaGainDbi
        val relayToRxFwdEirp = params.relayPowerDbm + params.relayAntennaGainDbi + params.rxAntennaGainDbi
        val rxToRelayRevEirp = params.rxPowerDbm + params.rxAntennaGainDbi + params.relayAntennaGainDbi

        val evaluated = stage2Pool.map { cand ->
            checkCancellation?.invoke()
            val txHop = evaluateHop(
                latA = params.txLat,
                lonA = params.txLon,
                heightAMeters = params.txAntennaHeightMeters,
                latB = cand.lat,
                lonB = cand.lon,
                heightBMeters = params.relayAntennaHeightMeters,
                freqMhz = freqMhz,
                freqGhz = freqGhz,
                eirpDbm = txToRelayFwdEirp,
                sensitivityDbm = params.relaySensitivityDbm,
                grid = grid,
                collectObstructionPeaks = false,
                reverseEirpDbm = relayToTxRevEirp,
                reverseSensitivityDbm = params.txSensitivityDbm,
                fadeMarginDb = params.fadeMarginDb,
                txCableLossDb = params.txCableLossDb,
                rxCableLossDb = params.relayCableLossDb
            )
            val rxHop = evaluateHop(
                latA = cand.lat,
                lonA = cand.lon,
                heightAMeters = params.relayAntennaHeightMeters,
                latB = params.rxLat,
                lonB = params.rxLon,
                heightBMeters = params.rxAntennaHeightMeters,
                freqMhz = freqMhz,
                freqGhz = freqGhz,
                eirpDbm = relayToRxFwdEirp,
                sensitivityDbm = params.rxSensitivityDbm,
                grid = grid,
                collectObstructionPeaks = false,
                reverseEirpDbm = rxToRelayRevEirp,
                reverseSensitivityDbm = params.relaySensitivityDbm,
                fadeMarginDb = params.fadeMarginDb,
                txCableLossDb = params.relayCableLossDb,
                rxCableLossDb = params.rxCableLossDb
            )

            val worstMargin = min(txHop.bottleneckLinkMarginDb, rxHop.bottleneckLinkMarginDb)
            val minFresnel = min(txHop.minFresnelRatio, rxHop.minFresnelRatio)
            val tier = when {
                txHop.status == ViewshedPointStatus.CLEAR &&
                    rxHop.status == ViewshedPointStatus.CLEAR &&
                    worstMargin >= 0.0 -> BridgeRankTier.MUTUAL_CLEAR_LOS
                txHop.status != ViewshedPointStatus.OBSTRUCTED &&
                    rxHop.status != ViewshedPointStatus.OBSTRUCTED &&
                    worstMargin >= 0.0 -> BridgeRankTier.GRAZING_BRIDGE
                else -> BridgeRankTier.OBSTRUCTED_FALLBACK
            }

            val roadKm = landWaterMask.distanceToNearestRoadKm(cand.lat, cand.lon)
            RelayCandidate(
                rank = 0,
                latitude = cand.lat,
                longitude = cand.lon,
                groundElevationMeters = cand.groundElev,
                txHop = txHop,
                rxHop = rxHop,
                worstLinkMarginDb = worstMargin,
                minFresnelRatio = minFresnel,
                tier = tier,
                inViewshedOverlap = cand.inOverlap,
                onLand = landWaterMask.isLand(cand.lat, cand.lon),
                distanceToRoadKm = roadKm,
                selectionReason = buildCandidateReason(
                    worstMarginDb = worstMargin,
                    minFresnelRatio = minFresnel,
                    groundElev = cand.groundElev,
                    onLand = true,
                    roadKm = roadKm,
                    txMarginDb = txHop.bottleneckLinkMarginDb,
                    rxMarginDb = rxHop.bottleneckLinkMarginDb
                )
            )
        }.sortedWith(
            compareBy<RelayCandidate> { it.tier.ordinal }
                .thenByDescending { it.worstLinkMarginDb }
                .thenByDescending { it.minFresnelRatio }
                .thenByDescending { it.groundElevationMeters }
                .thenBy { it.distanceToRoadKm ?: Double.POSITIVE_INFINITY }
        )

        // Spatial de-clustering so Top 3 recommendations represent distinct ridge/site alternatives
        val minSeparationKm = max(0.8, directDistKm * 0.08)
        val top3 = mutableListOf<RelayCandidate>()
        for (cand in evaluated) {
            if (top3.size >= 3) break
            val farEnough = top3.all { chosen ->
                MeshGeoUtils.haversineKm(chosen.latitude, chosen.longitude, cand.latitude, cand.longitude) >= minSeparationKm
            }
            if (farEnough) {
                top3.add(cand.copy(rank = top3.size + 1))
            }
        }
        if (top3.size < 3) {
            for (cand in evaluated) {
                if (top3.size >= 3) break
                val alreadyAdded = top3.any {
                    MeshGeoUtils.haversineKm(it.latitude, it.longitude, cand.latitude, cand.longitude) < 0.1
                }
                if (!alreadyAdded) {
                    top3.add(cand.copy(rank = top3.size + 1))
                }
            }
        }

        val detailedTop3 = top3.map { cand ->
            val detailedTx = evaluateHop(
                latA = params.txLat,
                lonA = params.txLon,
                heightAMeters = params.txAntennaHeightMeters,
                latB = cand.latitude,
                lonB = cand.longitude,
                heightBMeters = params.relayAntennaHeightMeters,
                freqMhz = freqMhz,
                freqGhz = freqGhz,
                eirpDbm = txToRelayFwdEirp,
                sensitivityDbm = params.relaySensitivityDbm,
                grid = grid,
                collectObstructionPeaks = true,
                reverseEirpDbm = relayToTxRevEirp,
                reverseSensitivityDbm = params.txSensitivityDbm,
                fadeMarginDb = params.fadeMarginDb,
                txCableLossDb = params.txCableLossDb,
                rxCableLossDb = params.relayCableLossDb
            )
            val detailedRx = evaluateHop(
                latA = cand.latitude,
                lonA = cand.longitude,
                heightAMeters = params.relayAntennaHeightMeters,
                latB = params.rxLat,
                lonB = params.rxLon,
                heightBMeters = params.rxAntennaHeightMeters,
                freqMhz = freqMhz,
                freqGhz = freqGhz,
                eirpDbm = relayToRxFwdEirp,
                sensitivityDbm = params.rxSensitivityDbm,
                grid = grid,
                collectObstructionPeaks = true,
                reverseEirpDbm = rxToRelayRevEirp,
                reverseSensitivityDbm = params.relaySensitivityDbm,
                fadeMarginDb = params.fadeMarginDb,
                txCableLossDb = params.relayCableLossDb,
                rxCableLossDb = params.rxCableLossDb
            )
            cand.copy(txHop = detailedTx, rxHop = detailedRx)
        }

        return BridgeResult(
            params = params,
            txGroundElevationMeters = txGroundElev,
            rxGroundElevationMeters = rxGroundElev,
            directDistanceKm = directDistKm,
            directBaseline = directBaseline,
            bitmap = bitmap,
            northLat = northLat,
            southLat = southLat,
            westLon = westLon,
            eastLon = eastLon,
            txCoveredAreaKm2 = txField.coveredAreaKm2,
            rxCoveredAreaKm2 = rxField.coveredAreaKm2,
            mutualOverlapAreaKm2 = overlapAreaKm2,
            candidatesEvaluated = evaluated.size,
            topCandidates = detailedTop3,
            tileCountUsed = grid.tileCount,
            computeTimeMs = System.currentTimeMillis() - startMs,
            txField = txField,
            rxField = rxField,
            siteFilterNote = buildSiteFilterNote(
                landOnly = constraints.landOnly,
                rejectedWater = rejectedWater,
                rejectedConstraint = rejectedConstraint,
                kept = stage1Scored.size
            ),
            modelAssumptions = RfPropagation.MODEL_ASSUMPTIONS
        )
    }

    fun recalculateHopsOnGrid(
        existingResult: BridgeResult,
        updatedParams: BridgeParams,
        grid: TerrariumTileGrid
    ): BridgeResult {
        val startMs = System.currentTimeMillis()
        val freqMhz = updatedParams.frequencyMhz.coerceAtLeast(1.0)
        val freqGhz = freqMhz / 1000.0

        val updatedDirectBaseline = evaluateHop(
            latA = updatedParams.txLat,
            lonA = updatedParams.txLon,
            heightAMeters = updatedParams.txAntennaHeightMeters,
            latB = updatedParams.rxLat,
            lonB = updatedParams.rxLon,
            heightBMeters = updatedParams.rxAntennaHeightMeters,
            freqMhz = freqMhz,
            freqGhz = freqGhz,
            eirpDbm = updatedParams.txPowerDbm + updatedParams.txAntennaGainDbi + updatedParams.rxAntennaGainDbi,
            sensitivityDbm = updatedParams.rxSensitivityDbm,
            grid = grid,
            collectObstructionPeaks = true,
            reverseEirpDbm = updatedParams.rxPowerDbm + updatedParams.rxAntennaGainDbi + updatedParams.txAntennaGainDbi,
            reverseSensitivityDbm = updatedParams.txSensitivityDbm,
            fadeMarginDb = updatedParams.fadeMarginDb,
            txCableLossDb = updatedParams.txCableLossDb,
            rxCableLossDb = updatedParams.rxCableLossDb
        )

        val txToRelayFwdEirp = updatedParams.txPowerDbm + updatedParams.txAntennaGainDbi + updatedParams.relayAntennaGainDbi
        val relayToTxRevEirp = updatedParams.relayPowerDbm + updatedParams.relayAntennaGainDbi + updatedParams.txAntennaGainDbi
        val relayToRxFwdEirp = updatedParams.relayPowerDbm + updatedParams.relayAntennaGainDbi + updatedParams.rxAntennaGainDbi
        val rxToRelayRevEirp = updatedParams.rxPowerDbm + updatedParams.rxAntennaGainDbi + updatedParams.relayAntennaGainDbi

        val updatedCandidates = existingResult.topCandidates.map { cand ->
            val updatedTxHop = evaluateHop(
                latA = updatedParams.txLat,
                lonA = updatedParams.txLon,
                heightAMeters = updatedParams.txAntennaHeightMeters,
                latB = cand.latitude,
                lonB = cand.longitude,
                heightBMeters = updatedParams.relayAntennaHeightMeters,
                freqMhz = freqMhz,
                freqGhz = freqGhz,
                eirpDbm = txToRelayFwdEirp,
                sensitivityDbm = updatedParams.relaySensitivityDbm,
                grid = grid,
                collectObstructionPeaks = true,
                reverseEirpDbm = relayToTxRevEirp,
                reverseSensitivityDbm = updatedParams.txSensitivityDbm,
                fadeMarginDb = updatedParams.fadeMarginDb,
                txCableLossDb = updatedParams.txCableLossDb,
                rxCableLossDb = updatedParams.relayCableLossDb
            )
            val updatedRxHop = evaluateHop(
                latA = cand.latitude,
                lonA = cand.longitude,
                heightAMeters = updatedParams.relayAntennaHeightMeters,
                latB = updatedParams.rxLat,
                lonB = updatedParams.rxLon,
                heightBMeters = updatedParams.rxAntennaHeightMeters,
                freqMhz = freqMhz,
                freqGhz = freqGhz,
                eirpDbm = relayToRxFwdEirp,
                sensitivityDbm = updatedParams.rxSensitivityDbm,
                grid = grid,
                collectObstructionPeaks = true,
                reverseEirpDbm = rxToRelayRevEirp,
                reverseSensitivityDbm = updatedParams.relaySensitivityDbm,
                fadeMarginDb = updatedParams.fadeMarginDb,
                txCableLossDb = updatedParams.relayCableLossDb,
                rxCableLossDb = updatedParams.rxCableLossDb
            )
            val worstMargin = min(updatedTxHop.bottleneckLinkMarginDb, updatedRxHop.bottleneckLinkMarginDb)
            val minFresnel = min(updatedTxHop.minFresnelRatio, updatedRxHop.minFresnelRatio)
            val tier = when {
                updatedTxHop.status == ViewshedPointStatus.CLEAR &&
                    updatedRxHop.status == ViewshedPointStatus.CLEAR &&
                    worstMargin >= 0.0 -> BridgeRankTier.MUTUAL_CLEAR_LOS
                updatedTxHop.status != ViewshedPointStatus.OBSTRUCTED &&
                    updatedRxHop.status != ViewshedPointStatus.OBSTRUCTED &&
                    worstMargin >= 0.0 -> BridgeRankTier.GRAZING_BRIDGE
                else -> BridgeRankTier.OBSTRUCTED_FALLBACK
            }
            cand.copy(
                txHop = updatedTxHop,
                rxHop = updatedRxHop,
                worstLinkMarginDb = worstMargin,
                minFresnelRatio = minFresnel,
                tier = tier
            )
        }

        return existingResult.copy(
            params = updatedParams,
            directBaseline = updatedDirectBaseline,
            topCandidates = updatedCandidates,
            computeTimeMs = System.currentTimeMillis() - startMs
        )
    }

    fun buildObstructionList(
        result: BridgeResult,
        selectedCandidateIndex: Int
    ): List<BridgeObstructionItem> {
        val candidate = result.topCandidates.getOrNull(selectedCandidateIndex)
            ?: result.topCandidates.firstOrNull()

        val collected = mutableListOf<BridgeObstructionItem>()

        fun appendSegment(segment: BridgeLinkSegment, hop: BridgeHopEvaluation) {
            val points = if (hop.obstructions.isNotEmpty()) {
                hop.obstructions
            } else {
                listOfNotNull(hop.worstObstruction)
            }
            points.forEachIndexed { idx, pt ->
                val rankWithin = idx + 1
                collected.add(
                    BridgeObstructionItem(
                        id = "${segment.name}_$rankWithin",
                        segment = segment,
                        rankWithinSegment = rankWithin,
                        point = pt
                    )
                )
            }
        }

        appendSegment(BridgeLinkSegment.DIRECT, result.directBaseline)
        if (candidate != null) {
            appendSegment(BridgeLinkSegment.TX_TO_RELAY, candidate.txHop)
            appendSegment(BridgeLinkSegment.RELAY_TO_RX, candidate.rxHop)
        }

        return collected.sortedWith(
            compareBy<BridgeObstructionItem> {
                when (it.point.status) {
                    ViewshedPointStatus.OBSTRUCTED -> 0
                    ViewshedPointStatus.GRAZING -> 1
                    ViewshedPointStatus.CLEAR -> 2
                }
            }
                .thenBy { it.point.fresnelRatio }
                .thenBy { it.point.clearanceMeters }
                .thenBy { it.segment.ordinal }
        )
    }

    fun buildDirectObstructionList(directHop: BridgeHopEvaluation?): List<BridgeObstructionItem> {
        val hop = directHop ?: return emptyList()
        val points = if (hop.obstructions.isNotEmpty()) {
            hop.obstructions
        } else {
            listOfNotNull(hop.worstObstruction)
        }
        return points.mapIndexed { idx, pt ->
            val rankWithin = idx + 1
            BridgeObstructionItem(
                id = "${BridgeLinkSegment.DIRECT.name}_$rankWithin",
                segment = BridgeLinkSegment.DIRECT,
                rankWithinSegment = rankWithin,
                point = pt
            )
        }
    }

    fun buildCompositeProfile(
        mode: BridgeProfileMode,
        directHop: BridgeHopEvaluation?,
        result: BridgeResult?,
        selectedCandidateIndex: Int
    ): BridgeCompositeProfile? {
        val candidate = result?.topCandidates?.getOrNull(selectedCandidateIndex)
            ?: result?.topCandidates?.firstOrNull()
        val effectiveDirect = result?.directBaseline ?: directHop

        if (mode == BridgeProfileMode.RELAY && candidate != null) {
            val txSamples = candidate.txHop.profileSamples
            val rxSamples = candidate.rxHop.profileSamples
            if (txSamples.size >= 2 && rxSamples.size >= 2) {
                val txDist = candidate.txHop.distanceKm
                val combined = ArrayList<BridgeProfileSample>(txSamples.size + rxSamples.size)
                txSamples.forEach { sample ->
                    combined.add(sample.copy(segment = BridgeLinkSegment.TX_TO_RELAY))
                }
                val hingeIndex = combined.lastIndex
                val relayGround = txSamples.last().terrainElevationMeters
                val relayAnt = txSamples.last().rayElevationMeters
                rxSamples.forEachIndexed { idx, sample ->
                    if (idx == 0) return@forEachIndexed
                    combined.add(
                        sample.copy(
                            distanceFromStartKm = txDist + sample.distanceFromStartKm,
                            segment = BridgeLinkSegment.RELAY_TO_RX
                        )
                    )
                }
                val relayObs = buildObstructionList(result!!, selectedCandidateIndex)
                    .filter { it.segment != BridgeLinkSegment.DIRECT }
                return BridgeCompositeProfile(
                    mode = BridgeProfileMode.RELAY,
                    samples = combined,
                    totalDistanceKm = txDist + candidate.rxHop.distanceKm,
                    relayHingeIndex = hingeIndex,
                    relayHingeDistanceKm = txDist,
                    relayGroundMeters = relayGround,
                    relayAntennaMeters = relayAnt,
                    txAntennaMeters = combined.first().rayElevationMeters,
                    rxAntennaMeters = combined.last().rayElevationMeters,
                    visibleObstructions = relayObs
                )
            }
        }

        val fallbackDirect = effectiveDirect ?: return null
        val samples = fallbackDirect.profileSamples
        if (samples.size < 2) return null
        val directObs = if (result != null) {
            buildObstructionList(result, selectedCandidateIndex).filter { it.segment == BridgeLinkSegment.DIRECT }
        } else {
            buildDirectObstructionList(fallbackDirect)
        }
        return BridgeCompositeProfile(
            mode = BridgeProfileMode.DIRECT,
            samples = samples,
            totalDistanceKm = fallbackDirect.distanceKm,
            relayHingeIndex = null,
            relayHingeDistanceKm = null,
            relayGroundMeters = null,
            relayAntennaMeters = null,
            txAntennaMeters = samples.first().rayElevationMeters,
            rxAntennaMeters = samples.last().rayElevationMeters,
            visibleObstructions = directObs
        )
    }

    fun evaluateHop(
        latA: Double,
        lonA: Double,
        heightAMeters: Double,
        latB: Double,
        lonB: Double,
        heightBMeters: Double,
        freqMhz: Double,
        freqGhz: Double,
        eirpDbm: Double,
        sensitivityDbm: Double,
        grid: TerrariumTileGrid,
        collectObstructionPeaks: Boolean = true,
        reverseEirpDbm: Double? = null,
        reverseSensitivityDbm: Double? = null,
        fadeMarginDb: Double = 0.0,
        txCableLossDb: Double = 0.0,
        rxCableLossDb: Double = 0.0
    ): BridgeHopEvaluation {
        val totalKm = MeshGeoUtils.haversineKm(latA, lonA, latB, lonB).coerceAtLeast(0.01)
        val elevA = grid.sampleElevation(latA, lonA) ?: 0.0
        val elevB = grid.sampleElevation(latB, lonB) ?: 0.0
        val antA = elevA + heightAMeters.coerceAtLeast(0.5)
        val antB = elevB + heightBMeters.coerceAtLeast(0.5)
        val diffractionProfile = ArrayList<RfPropagation.PathSample>(160)

        var worstClearanceMeters = Double.POSITIVE_INFINITY
        var minFresnelRatio = Double.POSITIVE_INFINITY
        var worstPoint: HopObstructionPoint? = null
        val sampledInteriorPoints = if (collectObstructionPeaks) ArrayList<HopObstructionPoint>(128) else null
        val fullProfileSamples = if (collectObstructionPeaks) ArrayList<BridgeProfileSample>(128) else null

        val phi1 = Math.toRadians(latA)
        val lambda1 = Math.toRadians(lonA)
        val phi2 = Math.toRadians(latB)
        val lambda2 = Math.toRadians(lonB)

        val dPhi = phi2 - phi1
        val dLambda = lambda2 - lambda1
        val haversineA = sin(dPhi / 2.0) * sin(dPhi / 2.0) +
            cos(phi1) * cos(phi2) * sin(dLambda / 2.0) * sin(dLambda / 2.0)
        val delta = 2.0 * atan2(sqrt(haversineA), sqrt(max(0.0, 1.0 - haversineA)))

        val minSamples = if (collectObstructionPeaks) 96 else HOP_SAMPLE_COUNT
        val sampleCount = max(minSamples, RfPropagation.sampleCountForDistanceKm(totalKm, 45.0)).coerceIn(minSamples, 256)
        for (i in 0 until sampleCount) {
            val f = i.toDouble() / (sampleCount - 1)
            val sLat: Double
            val sLon: Double
            if (delta < 1e-7) {
                sLat = latA + (latB - latA) * f
                sLon = lonA + (lonB - lonA) * f
            } else {
                val sinDelta = sin(delta)
                val wA = sin((1.0 - f) * delta) / sinDelta
                val wB = sin(f * delta) / sinDelta
                val x = wA * cos(phi1) * cos(lambda1) + wB * cos(phi2) * cos(lambda2)
                val y = wA * cos(phi1) * sin(lambda1) + wB * cos(phi2) * sin(lambda2)
                val z = wA * sin(phi1) + wB * sin(phi2)
                sLat = Math.toDegrees(atan2(z, sqrt(x * x + y * y)))
                sLon = Math.toDegrees(atan2(y, x))
            }

            val isEndpoint = i == 0 || i == sampleCount - 1
            val rawTerrain = when (i) {
                0 -> elevA
                sampleCount - 1 -> elevB
                else -> grid.sampleElevation(sLat, sLon) ?: elevA
            }
            val d1Km = f * totalKm
            val d2Km = (1.0 - f) * totalKm
            val bulgeM = RfPropagation.earthBulgeMeters(d1Km, d2Km)
            val effTerrain = rawTerrain + bulgeM
            val rayElev = antA + (antB - antA) * f
            val clearance = rayElev - effTerrain
            val f1 = RfPropagation.fresnelRadiusMeters(d1Km, d2Km, freqMhz, totalKm)
            diffractionProfile.add(RfPropagation.PathSample(d1Km, effTerrain))
            val fresnel60Radius = 0.60 * f1
            val ratio = if (f1 > 0.001) clearance / f1 else 1.0
            val pointStatus = if (isEndpoint) {
                ViewshedPointStatus.CLEAR
            } else {
                when {
                    clearance < 0.0 -> ViewshedPointStatus.OBSTRUCTED
                    ratio < 0.60 -> ViewshedPointStatus.GRAZING
                    else -> ViewshedPointStatus.CLEAR
                }
            }

            if (fullProfileSamples != null) {
                fullProfileSamples.add(
                    BridgeProfileSample(
                        latitude = sLat,
                        longitude = sLon,
                        distanceFromStartKm = d1Km,
                        terrainElevationMeters = rawTerrain,
                        earthBulgeMeters = bulgeM,
                        effectiveTerrainMeters = effTerrain,
                        rayElevationMeters = rayElev,
                        fresnel60LowerMeters = rayElev - fresnel60Radius,
                        fresnel60UpperMeters = rayElev + fresnel60Radius,
                        clearanceMeters = clearance,
                        fresnelRatio = ratio,
                        status = pointStatus
                    )
                )
            }

            if (!isEndpoint) {
                if (clearance < worstClearanceMeters) worstClearanceMeters = clearance
                if (ratio < minFresnelRatio) minFresnelRatio = ratio

                if (sampledInteriorPoints != null) {
                    val pt = HopObstructionPoint(
                        latitude = sLat,
                        longitude = sLon,
                        distanceFromOriginKm = d1Km,
                        terrainElevationMeters = rawTerrain,
                        earthBulgeMeters = bulgeM,
                        effectiveTerrainMeters = effTerrain,
                        rayElevationMeters = rayElev,
                        clearanceMeters = clearance,
                        fresnelRatio = ratio,
                        status = pointStatus
                    )
                    sampledInteriorPoints.add(pt)
                    val prevWorst = worstPoint
                    if (prevWorst == null || ratio < prevWorst.fresnelRatio || (ratio == prevWorst.fresnelRatio && clearance < prevWorst.clearanceMeters)) {
                        worstPoint = pt
                    }
                }
            }
        }

        if (worstClearanceMeters.isInfinite()) {
            worstClearanceMeters = min(heightAMeters, heightBMeters)
            minFresnelRatio = 1.0
        }

        val status = when {
            worstClearanceMeters < 0.0 -> ViewshedPointStatus.OBSTRUCTED
            minFresnelRatio < 0.60 -> ViewshedPointStatus.GRAZING
            else -> ViewshedPointStatus.CLEAR
        }

        val obstructionPeaks = if (sampledInteriorPoints != null && sampledInteriorPoints.isNotEmpty()) {
            extractDeclusteredObstructionPeaks(sampledInteriorPoints, totalKm, worstPoint)
        } else {
            emptyList()
        }

        val fspl = RfPropagation.fsplDb(totalKm, freqMhz)
        val diffractionLossDb = if (status != ViewshedPointStatus.CLEAR) {
            RfPropagation.deygoutLossDb(diffractionProfile, antA, antB, freqMhz)
        } else {
            0.0
        }
        val safeFadeMarginDb = fadeMarginDb.coerceAtLeast(0.0)
        val pathLoss = fspl + diffractionLossDb + safeFadeMarginDb
        val rssi = eirpDbm - txCableLossDb.coerceAtLeast(0.0) - rxCableLossDb.coerceAtLeast(0.0) - pathLoss
        val margin = rssi - sensitivityDbm
        val reverseRssi = (reverseEirpDbm ?: eirpDbm) - txCableLossDb.coerceAtLeast(0.0) -
            rxCableLossDb.coerceAtLeast(0.0) - pathLoss
        val reverseMargin = reverseRssi - (reverseSensitivityDbm ?: sensitivityDbm)
        val bottleneckMargin = min(margin, reverseMargin)

        return BridgeHopEvaluation(
            distanceKm = totalKm,
            status = status,
            predictedRssiDbm = rssi,
            linkMarginDb = margin,
            worstClearanceMeters = worstClearanceMeters,
            minFresnelRatio = minFresnelRatio,
            worstObstruction = worstPoint,
            obstructions = obstructionPeaks,
            profileSamples = fullProfileSamples ?: emptyList(),
            reverseRssiDbm = reverseRssi,
            reverseLinkMarginDb = reverseMargin,
            bottleneckLinkMarginDb = bottleneckMargin
        )
    }

    private fun extractDeclusteredObstructionPeaks(
        samples: List<HopObstructionPoint>,
        totalKm: Double,
        overallWorst: HopObstructionPoint?
    ): List<HopObstructionPoint> {
        val localMinima = mutableListOf<HopObstructionPoint>()
        for (i in samples.indices) {
            val cur = samples[i]
            if (cur.status == ViewshedPointStatus.CLEAR) continue
            val prevRatio = if (i > 0) samples[i - 1].fresnelRatio else Double.POSITIVE_INFINITY
            val nextRatio = if (i < samples.lastIndex) samples[i + 1].fresnelRatio else Double.POSITIVE_INFINITY
            if (cur.fresnelRatio <= prevRatio && cur.fresnelRatio <= nextRatio) {
                localMinima.add(cur)
            }
        }
        if (localMinima.isEmpty()) {
            val nonClearWorst = overallWorst?.takeIf { it.status != ViewshedPointStatus.CLEAR }
            return listOfNotNull(nonClearWorst)
        }

        val sorted = localMinima.sortedWith(
            compareBy<HopObstructionPoint> { it.fresnelRatio }
                .thenBy { it.clearanceMeters }
        )
        val minSeparationKm = max(0.35, totalKm * 0.05)
        val peaks = mutableListOf<HopObstructionPoint>()
        for (candidate in sorted) {
            if (peaks.size >= 5) break
            val farEnough = peaks.all { chosen ->
                kotlin.math.abs(chosen.distanceFromOriginKm - candidate.distanceFromOriginKm) >= minSeparationKm
            }
            if (farEnough) {
                peaks.add(candidate)
            }
        }
        return peaks
    }

    private data class Stage1Candidate(
        val lat: Double,
        val lon: Double,
        val inOverlap: Boolean,
        val groundElev: Double,
        val minGeomClearance: Double,
        val score: Double
    )

    private fun estimateFastGeometricClearanceMeters(
        latA: Double,
        lonA: Double,
        antAMeters: Double,
        latB: Double,
        lonB: Double,
        antBMeters: Double,
        grid: TerrariumTileGrid
    ): Double {
        val totalKm = MeshGeoUtils.haversineKm(latA, lonA, latB, lonB).coerceAtLeast(0.05)
        var worstClearance = Double.POSITIVE_INFINITY
        val probeFractions = doubleArrayOf(0.25, 0.50, 0.75)
        for (f in probeFractions) {
            val sLat = latA + (latB - latA) * f
            val sLon = lonA + (lonB - lonA) * f
            val terrain = grid.sampleElevation(sLat, sLon) ?: continue
            val d1Km = f * totalKm
            val d2Km = (1.0 - f) * totalKm
            val bulgeM = RfPropagation.earthBulgeMeters(d1Km, d2Km)
            val rayElev = antAMeters + (antBMeters - antAMeters) * f
            val clearance = rayElev - (terrain + bulgeM)
            if (clearance < worstClearance) worstClearance = clearance
        }
        return if (worstClearance.isFinite()) worstClearance else 0.0
    }

    private fun computePolarField(
        originLat: Double,
        originLon: Double,
        antennaHeightMeters: Double,
        radiusKm: Double,
        freqMhz: Double,
        freqGhz: Double,
        eirpDbm: Double,
        sensitivityDbm: Double,
        grid: TerrariumTileGrid,
        checkCancellation: (() -> Unit)? = null,
        fadeMarginDb: Double = 0.0
    ): PolarVisibilityField {
        val safeFadeMarginDb = fadeMarginDb.coerceAtLeast(0.0)
        val stepMeters = ViewshedEngine.fineStepMeters(radiusKm)
        val numSteps = max(10, ((radiusKm * 1000.0) / stepMeters).roundToInt())
        val stepKm = stepMeters / 1000.0
        val originElev = grid.sampleElevation(originLat, originLon) ?: 0.0
        val txElev = originElev + antennaHeightMeters.coerceAtLeast(0.5)

        val statusGrid = ByteArray(ViewshedEngine.RAY_COUNT * numSteps)
        val rssiGrid = FloatArray(ViewshedEngine.RAY_COUNT * numSteps)
        val terrainEffElev = DoubleArray(numSteps)
        val hullDistM = DoubleArray(numSteps + 1)
        val hullEffElev = DoubleArray(numSteps + 1)
        val hullRawElev = DoubleArray(numSteps + 1)

        val lat1Rad = Math.toRadians(originLat)
        val lon1Rad = Math.toRadians(originLon)
        val sinLat1 = sin(lat1Rad)
        val cosLat1 = cos(lat1Rad)
        val dThetaRad = (2.0 * PI) / ViewshedEngine.RAY_COUNT
        var coveredAreaKm2 = 0.0

        for (rIdx in 0 until ViewshedEngine.RAY_COUNT) {
            if ((rIdx and 31) == 0) checkCancellation?.invoke()
            val bearingRad = rIdx * dThetaRad
            val sinBearing = sin(bearingRad)
            val cosBearing = cos(bearingRad)

            var maxTerrainSlope = Double.NEGATIVE_INFINITY
            hullDistM[0] = 0.0
            hullEffElev[0] = txElev
            hullRawElev[0] = originElev
            var hullSize = 1

            for (sIdx in 0 until numSteps) {
                val distM = (sIdx + 1) * stepMeters
                val distKm = distM / 1000.0
                val angDist = distKm / EARTH_RADIUS_KM
                val sinAng = sin(angDist)
                val cosAng = cos(angDist)

                val destLatRad = asin((sinLat1 * cosAng + cosLat1 * sinAng * cosBearing).coerceIn(-1.0, 1.0))
                val destLonRad = lon1Rad + atan2(
                    sinBearing * sinAng * cosLat1,
                    cosAng - sinLat1 * sin(destLatRad)
                )

                val rawElev = grid.sampleElevation(
                    Math.toDegrees(destLatRad),
                    Math.toDegrees(destLonRad)
                ) ?: originElev

                val bulgeM = RfPropagation.earthBulgeMeters(distKm, distKm)
                val effTerrainElev = rawElev - bulgeM
                val rxTargetElev = (rawElev + RX_NOMINAL_AGL_METERS) - bulgeM
                terrainEffElev[sIdx] = effTerrainElev

                val terrainSlope = (effTerrainElev - txElev) / distM
                val targetSlope = (rxTargetElev - txElev) / distM

                var minFresnelRatio = 1.0
                val pointStatus: Byte
                if (targetSlope >= maxTerrainSlope) {
                    for (h in 1 until hullSize) {
                        val obsDistM = hullDistM[h]
                        val obsElev = hullEffElev[h]
                        val obsRaw = hullRawElev[h]
                        val isProm = obsRaw > rawElev + 0.5 || obsRaw > originElev + 0.5
                        val isMid = obsDistM >= distM * 0.35 && obsDistM <= distM * 0.65
                        if (!isProm && !isMid) continue

                        val rayAtObs = txElev + targetSlope * obsDistM
                        val d1Km = obsDistM / 1000.0
                        val d2Km = (distM - obsDistM) / 1000.0
                        if (d1Km > 0.0 && d2Km > 0.0) {
                            val f1 = RfPropagation.fresnelRadiusMeters(d1Km, d2Km, freqMhz, distKm)
                            if (f1 > 0.001) {
                                val ratio = (rayAtObs - obsElev) / f1
                                if (ratio < minFresnelRatio) minFresnelRatio = ratio
                            }
                        }
                    }

                    if (sIdx >= 2) {
                        val sampleIndices = intArrayOf(sIdx / 3, sIdx / 2, (sIdx * 2) / 3)
                        for (k in sampleIndices) {
                            if (k < 0 || k >= sIdx) continue
                            val obsDistM = (k + 1) * stepMeters
                            val obsElev = terrainEffElev[k]
                            val rayAtObs = txElev + targetSlope * obsDistM
                            val d1Km = obsDistM / 1000.0
                            val d2Km = (distM - obsDistM) / 1000.0
                            if (d1Km > 0.0 && d2Km > 0.0) {
                                val f1 = RfPropagation.fresnelRadiusMeters(d1Km, d2Km, freqMhz, distKm)
                                if (f1 > 0.001) {
                                    val ratio = (rayAtObs - obsElev) / f1
                                    if (ratio < minFresnelRatio) minFresnelRatio = ratio
                                }
                            }
                        }
                    }

                    pointStatus = if (minFresnelRatio < 0.60) {
                        ViewshedPointStatus.GRAZING.code
                    } else {
                        ViewshedPointStatus.CLEAR.code
                    }
                } else {
                    val horizonElev = txElev + maxTerrainSlope * distM
                    val shadowDepthM = horizonElev - rxTargetElev
                    if (shadowDepthM <= DIFFRACTION_MARGIN_METERS) {
                        pointStatus = ViewshedPointStatus.GRAZING.code
                        val approxF1 = RfPropagation.fresnelRadiusMeters(distKm * 0.5, distKm * 0.5, freqMhz, distKm)
                            .coerceAtLeast(4.0)
                        minFresnelRatio = (-shadowDepthM / approxF1).coerceAtMost(0.0)
                    } else {
                        pointStatus = ViewshedPointStatus.OBSTRUCTED.code
                    }
                }

                if (terrainSlope > maxTerrainSlope) maxTerrainSlope = terrainSlope
                while (hullSize >= 2) {
                    val ax = hullDistM[hullSize - 2]
                    val ay = hullEffElev[hullSize - 2]
                    val bx = hullDistM[hullSize - 1]
                    val by = hullEffElev[hullSize - 1]
                    val cross = (bx - ax) * (effTerrainElev - ay) - (by - ay) * (distM - ax)
                    if (cross >= 0.0) hullSize-- else break
                }
                hullDistM[hullSize] = distM
                hullEffElev[hullSize] = effTerrainElev
                hullRawElev[hullSize] = rawElev
                hullSize++

                if (pointStatus != ViewshedPointStatus.OBSTRUCTED.code) {
                    val fspl = RfPropagation.fsplDb(distKm, freqMhz)
                    val diffractionLossDb = if (pointStatus == ViewshedPointStatus.GRAZING.code) {
                        ViewshedEngine.knifeEdgeDiffractionLossDb(minFresnelRatio)
                    } else {
                        0.0
                    }
                    val rssi = eirpDbm - fspl - diffractionLossDb - safeFadeMarginDb
                    if (rssi >= sensitivityDbm) {
                        val cellOffset = rIdx * numSteps + sIdx
                        statusGrid[cellOffset] = pointStatus
                        rssiGrid[cellOffset] = rssi.toFloat()
                        coveredAreaKm2 += dThetaRad * distKm * stepKm
                    }
                }
            }
        }

        val latDelta = (radiusKm / 111.12) * 1.01
        val lonDelta = (radiusKm / (111.32 * cosLat1.coerceAtLeast(0.15))) * 1.01
        val northLat = (originLat + latDelta).coerceAtMost(85.0)
        val southLat = (originLat - latDelta).coerceAtLeast(-85.0)
        val westLon = originLon - lonDelta
        val eastLon = originLon + lonDelta

        return PolarVisibilityField(
            originLat = originLat,
            originLon = originLon,
            radiusKm = radiusKm,
            rayCount = ViewshedEngine.RAY_COUNT,
            stepMeters = stepMeters,
            numSteps = numSteps,
            sensitivityDbm = sensitivityDbm,
            statusGrid = statusGrid,
            rssiGrid = rssiGrid,
            coveredAreaKm2 = coveredAreaKm2,
            northLat = northLat,
            southLat = southLat,
            westLon = westLon,
            eastLon = eastLon
        )
    }

    private fun latToMercY(latDeg: Double): Double {
        val latRad = Math.toRadians(latDeg.coerceIn(-85.05112878, 85.05112878))
        return ln(tan(PI / 4.0 + latRad / 2.0))
    }

    private fun mercYToLat(mercY: Double): Double {
        return Math.toDegrees(2.0 * atan2(exp(mercY), 1.0) - PI / 2.0)
    }

    data class ModemPresetSpec(
        val name: String,
        val sensitivityDbm: Double
    )

    val MODEM_PRESETS: List<ModemPresetSpec> = listOf(
        ModemPresetSpec("SHORT_TURBO", -118.0),
        ModemPresetSpec("SHORT_FAST", -121.0),
        ModemPresetSpec("SHORT_SLOW", -124.0),
        ModemPresetSpec("MEDIUM_FAST", -126.0),
        ModemPresetSpec("MEDIUM_SLOW", -128.0),
        ModemPresetSpec("LONG_FAST", -130.0),
        ModemPresetSpec("LONG_MODERATE", -134.0),
        ModemPresetSpec("LONG_SLOW", -136.0),
        ModemPresetSpec("VERY_LONG_SLOW", -139.0)
    )

    fun sensitivityForPreset(presetName: String?): Double? {
        val clean = presetName?.trim()?.uppercase(java.util.Locale.US) ?: return null
        return MODEM_PRESETS.firstOrNull { it.name == clean }?.sensitivityDbm
    }

    fun inferModemPresetName(sensitivityDbm: Double): String {
        return MODEM_PRESETS.minByOrNull { kotlin.math.abs(it.sensitivityDbm - sensitivityDbm) }?.name
            ?: "LONG_FAST"
    }

    fun classifyLinkStatus(marginDb: Double, status: ViewshedPointStatus? = null): LinkStatus {
        return when {
            status == ViewshedPointStatus.OBSTRUCTED && marginDb < 0.0 -> LinkStatus.FAIL
            marginDb >= 6.0 && status != ViewshedPointStatus.OBSTRUCTED -> LinkStatus.PASS
            marginDb >= 0.0 -> LinkStatus.MARGINAL
            else -> LinkStatus.FAIL
        }
    }

    fun generateFixOptions(
        result: BridgeResult,
        currentModemPreset: String? = null
    ): List<BridgeFixOption> {
        val params = result.params
        val txLocked = params.txConfigLocked
        val rxLocked = params.rxConfigLocked
        val direct = result.directBaseline
        val directMargin = direct.bottleneckLinkMarginDb
        val worstSens = max(params.txSensitivityDbm, params.rxSensitivityDbm)
        val activePresetName = currentModemPreset?.trim()?.takeIf { it.isNotEmpty() }
            ?: inferModemPresetName(worstSens)

        val options = mutableListOf<BridgeFixOption>()

        // 1. Deploy Relay Candidates (always valid regardless of TX/RX locks)
        result.topCandidates.take(3).forEachIndexed { idx, cand ->
            val candStatus = when {
                cand.tier == BridgeRankTier.MUTUAL_CLEAR_LOS && cand.worstLinkMarginDb >= 6.0 -> LinkStatus.PASS
                cand.tier != BridgeRankTier.OBSTRUCTED_FALLBACK && cand.worstLinkMarginDb >= 0.0 -> LinkStatus.MARGINAL
                cand.worstLinkMarginDb >= 6.0 -> LinkStatus.PASS
                cand.worstLinkMarginDb >= 0.0 -> LinkStatus.MARGINAL
                else -> LinkStatus.FAIL
            }
            val gainDb = (cand.worstLinkMarginDb - directMargin).coerceAtLeast(0.0)
            val totalPathKm = cand.txHop.distanceKm + cand.rxHop.distanceKm
            options.add(
                BridgeFixOption(
                    id = "relay_${cand.rank}",
                    rank = 0,
                    title = "Deploy Relay #${cand.rank}",
                    deltaDescription = String.format(
                        java.util.Locale.US,
                        "Relay #${cand.rank} (%.0fm ASL • %.1f km): %+.1f dB margin",
                        cand.groundElevationMeters,
                        totalPathKm,
                        cand.worstLinkMarginDb
                    ),
                    marginGainDb = gainDb,
                    projectedCombinedMarginDb = cand.worstLinkMarginDb,
                    projectedStatus = candStatus,
                    action = FixAction.DeployRelayCandidate(candidateIndex = idx, candidate = cand)
                )
            )
        }

        // 2. TX Mast & RF fixes (strictly omitted when TX is locked)
        if (!txLocked) {
            val oldTxH = params.txAntennaHeightMeters
            if (oldTxH < 52.0) {
                val newTxH = (oldTxH + 12.0).coerceIn(12.0, 60.0)
                if (newTxH > oldTxH + 1.5) {
                    val gainDb = estimateMastGainDb(
                        deltaMeters = newTxH - oldTxH,
                        isTxSide = true,
                        directHop = direct,
                        totalDistKm = result.directDistanceKm.coerceAtLeast(0.1)
                    )
                    val projected = directMargin + gainDb
                    val nextStatus = if (projected >= 6.0 && direct.worstClearanceMeters + (newTxH - oldTxH) * 0.5 >= 0.0) {
                        LinkStatus.PASS
                    } else {
                        classifyLinkStatus(projected, direct.status)
                    }
                    options.add(
                        BridgeFixOption(
                            id = "tx_mast",
                            rank = 0,
                            title = "Raise TX Mast AGL",
                            deltaDescription = String.format(
                                java.util.Locale.US,
                                "TX Mast: %.0fm \u2192 %.0fm (+%.1f dB)",
                                oldTxH,
                                newTxH,
                                gainDb
                            ),
                            marginGainDb = gainDb,
                            projectedCombinedMarginDb = projected,
                            projectedStatus = nextStatus,
                            action = FixAction.UpdateTxMastAgl(newTxH)
                        )
                    )
                }
            }

            val oldTxPower = params.txPowerDbm
            val oldTxGain = params.txAntennaGainDbi
            val targetTxPower = if (oldTxPower < params.rxPowerDbm && oldTxPower < 30.0) {
                min(30.0, params.rxPowerDbm)
            } else {
                oldTxPower
            }
            val targetTxGain = if (oldTxGain < 6.0) 6.0 else (oldTxGain + 3.0).coerceAtMost(10.0)
            val txRfGainDb = (targetTxGain - oldTxGain).coerceAtLeast(0.0) +
                (targetTxPower - oldTxPower).coerceAtLeast(0.0)
            if (txRfGainDb >= 1.5) {
                val projected = directMargin + txRfGainDb
                options.add(
                    BridgeFixOption(
                        id = "tx_rf",
                        rank = 0,
                        title = "Upgrade TX Antenna & Radio",
                        deltaDescription = String.format(
                            java.util.Locale.US,
                            "TX RF: %.0fdBm/%.1fdBi \u2192 %.0fdBm/%.1fdBi (+%.1f dB)",
                            oldTxPower,
                            oldTxGain,
                            targetTxPower,
                            targetTxGain,
                            txRfGainDb
                        ),
                        marginGainDb = txRfGainDb,
                        projectedCombinedMarginDb = projected,
                        projectedStatus = classifyLinkStatus(projected, direct.status),
                        action = FixAction.UpdateTxRf(
                            txPowerDbm = targetTxPower.takeIf { it > oldTxPower + 0.1 },
                            antennaGainDbi = targetTxGain.takeIf { it > oldTxGain + 0.1 }
                        )
                    )
                )
            }
        }

        // 3. RX Mast & RF fixes (strictly omitted when RX is locked)
        if (!rxLocked) {
            val oldRxH = params.rxAntennaHeightMeters
            if (oldRxH < 52.0) {
                val newRxH = (oldRxH + 12.0).coerceIn(12.0, 60.0)
                if (newRxH > oldRxH + 1.5) {
                    val gainDb = estimateMastGainDb(
                        deltaMeters = newRxH - oldRxH,
                        isTxSide = false,
                        directHop = direct,
                        totalDistKm = result.directDistanceKm.coerceAtLeast(0.1)
                    )
                    val projected = directMargin + gainDb
                    val nextStatus = if (projected >= 6.0 && direct.worstClearanceMeters + (newRxH - oldRxH) * 0.5 >= 0.0) {
                        LinkStatus.PASS
                    } else {
                        classifyLinkStatus(projected, direct.status)
                    }
                    options.add(
                        BridgeFixOption(
                            id = "rx_mast",
                            rank = 0,
                            title = "Raise RX Mast AGL",
                            deltaDescription = String.format(
                                java.util.Locale.US,
                                "RX Mast: %.0fm \u2192 %.0fm (+%.1f dB)",
                                oldRxH,
                                newRxH,
                                gainDb
                            ),
                            marginGainDb = gainDb,
                            projectedCombinedMarginDb = projected,
                            projectedStatus = nextStatus,
                            action = FixAction.UpdateRxMastAgl(newRxH)
                        )
                    )
                }
            }

            val oldRxPower = params.rxPowerDbm
            val oldRxGain = params.rxAntennaGainDbi
            val targetRxPower = if (oldRxPower < params.txPowerDbm && oldRxPower < 30.0) {
                min(30.0, params.txPowerDbm)
            } else {
                oldRxPower
            }
            val targetRxGain = if (oldRxGain < 6.0) 6.0 else (oldRxGain + 3.0).coerceAtMost(10.0)
            val rxRfGainDb = (targetRxGain - oldRxGain).coerceAtLeast(0.0) +
                (targetRxPower - oldRxPower).coerceAtLeast(0.0)
            if (rxRfGainDb >= 1.5) {
                val projected = directMargin + rxRfGainDb
                options.add(
                    BridgeFixOption(
                        id = "rx_rf",
                        rank = 0,
                        title = "Upgrade RX Antenna & Radio",
                        deltaDescription = String.format(
                            java.util.Locale.US,
                            "RX RF: %.0fdBm/%.1fdBi \u2192 %.0fdBm/%.1fdBi (+%.1f dB)",
                            oldRxPower,
                            oldRxGain,
                            targetRxPower,
                            targetRxGain,
                            rxRfGainDb
                        ),
                        marginGainDb = rxRfGainDb,
                        projectedCombinedMarginDb = projected,
                        projectedStatus = classifyLinkStatus(projected, direct.status),
                        action = FixAction.UpdateRxRf(
                            txPowerDbm = targetRxPower.takeIf { it > oldRxPower + 0.1 },
                            antennaGainDbi = targetRxGain.takeIf { it > oldRxGain + 0.1 }
                        )
                    )
                )
            }
        }

        // 4. Slower / Higher-Sensitivity LoRa Modem Presets (always available regardless of locks)
        val slowerPresets = MODEM_PRESETS
            .filter { it.sensitivityDbm < worstSens - 0.5 }
            .sortedByDescending { it.sensitivityDbm }
        val chosenPresets = buildList {
            slowerPresets.firstOrNull()?.let { add(it) }
            slowerPresets.lastOrNull()?.takeIf { it.name != slowerPresets.firstOrNull()?.name }?.let { add(it) }
        }
        chosenPresets.forEach { preset ->
            val gainDb = (worstSens - preset.sensitivityDbm).coerceAtLeast(0.0)
            val projected = directMargin + gainDb
            options.add(
                BridgeFixOption(
                    id = "preset_${preset.name.lowercase(java.util.Locale.US)}",
                    rank = 0,
                    title = "Switch to ${preset.name}",
                    deltaDescription = String.format(
                        java.util.Locale.US,
                        "Preset: %s \u2192 %s (+%.1f dB)",
                        activePresetName,
                        preset.name,
                        gainDb
                    ),
                    marginGainDb = gainDb,
                    projectedCombinedMarginDb = projected,
                    projectedStatus = classifyLinkStatus(projected, direct.status),
                    action = FixAction.ChangeModemPreset(
                        presetName = preset.name,
                        sensitivityDbm = preset.sensitivityDbm
                    )
                )
            )
        }

        // Sort so viable fixes and highest projected margin appear first, then assign rank 1..N
        val sorted = options.sortedWith(
            compareByDescending<BridgeFixOption> { it.projectedStatus == LinkStatus.PASS }
                .thenByDescending { it.projectedStatus == LinkStatus.MARGINAL }
                .thenByDescending { it.projectedCombinedMarginDb }
                .thenByDescending { it.marginGainDb }
        )

        return sorted.mapIndexed { idx, opt -> opt.copy(rank = idx + 1) }
    }

    fun computeCombinedProjection(
        result: BridgeResult,
        selectedFixes: List<BridgeFixOption>
    ): CombinedFixProjection {
        val baseMargin = result.directBaseline.bottleneckLinkMarginDb
        if (selectedFixes.isEmpty()) {
            return CombinedFixProjection(
                totalGainDb = 0.0,
                projectedCombinedMarginDb = baseMargin,
                projectedStatus = classifyLinkStatus(baseMargin, result.directBaseline.status)
            )
        }
        if (selectedFixes.size == 1) {
            val single = selectedFixes.first()
            return CombinedFixProjection(
                totalGainDb = single.projectedCombinedMarginDb - baseMargin,
                projectedCombinedMarginDb = single.projectedCombinedMarginDb,
                projectedStatus = single.projectedStatus
            )
        }

        val relayFix = selectedFixes.firstOrNull { it.action is FixAction.DeployRelayCandidate }
        if (relayFix != null) {
            val cand = (relayFix.action as FixAction.DeployRelayCandidate).candidate
            var combinedMargin = cand.worstLinkMarginDb
            val txBottleneck = cand.txHop.bottleneckLinkMarginDb <= cand.rxHop.bottleneckLinkMarginDb
            selectedFixes.forEach { fix ->
                when (fix.action) {
                    is FixAction.DeployRelayCandidate -> Unit
                    is FixAction.ChangeModemPreset -> combinedMargin += fix.marginGainDb
                    is FixAction.UpdateTxMastAgl, is FixAction.UpdateTxRf -> {
                        combinedMargin += if (txBottleneck) fix.marginGainDb else fix.marginGainDb * 0.5
                    }
                    is FixAction.UpdateRxMastAgl, is FixAction.UpdateRxRf -> {
                        combinedMargin += if (!txBottleneck) fix.marginGainDb else fix.marginGainDb * 0.5
                    }
                }
            }
            val projectedStatus = when {
                cand.tier == BridgeRankTier.MUTUAL_CLEAR_LOS && combinedMargin >= 6.0 -> LinkStatus.PASS
                cand.tier != BridgeRankTier.OBSTRUCTED_FALLBACK && combinedMargin >= 0.0 -> LinkStatus.MARGINAL
                combinedMargin >= 6.0 -> LinkStatus.PASS
                combinedMargin >= 0.0 -> LinkStatus.MARGINAL
                else -> LinkStatus.FAIL
            }
            return CombinedFixProjection(
                totalGainDb = combinedMargin - baseMargin,
                projectedCombinedMarginDb = combinedMargin,
                projectedStatus = projectedStatus
            )
        }

        val totalGain = selectedFixes.sumOf { it.marginGainDb }
        val projectedMargin = baseMargin + totalGain
        val hasMastRaise = selectedFixes.any {
            it.action is FixAction.UpdateTxMastAgl || it.action is FixAction.UpdateRxMastAgl
        }
        val status = if (projectedMargin >= 6.0 && (hasMastRaise || result.directBaseline.status != ViewshedPointStatus.OBSTRUCTED)) {
            LinkStatus.PASS
        } else {
            classifyLinkStatus(projectedMargin, result.directBaseline.status)
        }
        return CombinedFixProjection(
            totalGainDb = totalGain,
            projectedCombinedMarginDb = projectedMargin,
            projectedStatus = status
        )
    }

    private fun estimateMastGainDb(
        deltaMeters: Double,
        isTxSide: Boolean,
        directHop: BridgeHopEvaluation,
        totalDistKm: Double
    ): Double {
        val obs = directHop.worstObstruction
        if (obs == null || obs.fresnelRatio >= 0.60) {
            return (deltaMeters * 0.30).coerceIn(2.0, 6.5)
        }
        val frac = (obs.distanceFromOriginKm / totalDistKm).coerceIn(0.05, 0.95)
        val weight = if (isTxSide) (1.0 - frac) else frac
        val rayLiftM = deltaMeters * weight
        val deficitM = (-obs.clearanceMeters + 4.0).coerceAtLeast(3.0)
        val diffractionGain = (rayLiftM / deficitM).coerceIn(0.15, 1.0) * 10.0
        return (2.0 + diffractionGain).coerceIn(2.5, 12.0)
    }

    private fun buildCandidateReason(
        worstMarginDb: Double,
        minFresnelRatio: Double,
        groundElev: Double,
        onLand: Boolean,
        roadKm: Double?,
        txMarginDb: Double,
        rxMarginDb: Double
    ): String {
        val land = if (onLand) "land site" else "water"
        val road = roadKm?.let { String.format(java.util.Locale.US, ", %.1f km from road", it) }.orEmpty()
        return String.format(
            java.util.Locale.US,
            "%s at %.0f m%s • TX hop %+.1f dB • RX hop %+.1f dB • bottleneck %+.1f dB • F1 %.0f%%",
            land,
            groundElev,
            road,
            txMarginDb,
            rxMarginDb,
            worstMarginDb,
            minFresnelRatio * 100.0
        )
    }

    private fun buildSiteFilterNote(
        landOnly: Boolean,
        rejectedWater: Int,
        rejectedConstraint: Int,
        kept: Int
    ): String {
        val land = if (landOnly) "Land-only" else "Land and water allowed"
        return "$land • kept $kept sites • excluded $rejectedWater water • $rejectedConstraint other constraints"
    }

    const val LIVE_RIBBON_SAMPLE_COUNT = 48

    /**
     * Computes a 48-point great-circle Fresnel clearance & k=4/3 earth-curved terrain profile
     * for the real-time Follow-Me mini-ribbon. Pure CPU math suitable for Dispatchers.Default.
     */
    fun computeLiveFresnelRibbon(
        txLat: Double,
        txLon: Double,
        txAntennaHeightMeters: Double,
        rxLat: Double,
        rxLon: Double,
        rxAntennaHeightMeters: Double,
        freqMhz: Double = LosAnalyzer.DEFAULT_LORA_US_FREQ_MHZ,
        eirpDbm: Double = DEFAULT_TX_POWER_DBM + 2.0 * DEFAULT_ANTENNA_GAIN_DBI,
        sensitivityDbm: Double = DEFAULT_SENSITIVITY_DBM,
        reverseEirpDbm: Double = eirpDbm,
        reverseSensitivityDbm: Double = sensitivityDbm,
        fadeMarginDb: Double = 0.0,
        txFallbackElevM: Double = 0.0,
        rxFallbackElevM: Double = txFallbackElevM,
        activeFollowLabel: String = "TX LIVE",
        isPreviewMode: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
        elevationSampler: (Double, Double) -> Double?
    ): LiveFresnelRibbonData {
        val sampleCount = LIVE_RIBBON_SAMPLE_COUNT
        val totalKm = MeshGeoUtils.haversineKm(txLat, txLon, rxLat, rxLon).coerceAtLeast(0.01)
        val safeFreqMhz = freqMhz.takeIf { it.isFinite() && it > 0.0 } ?: LosAnalyzer.DEFAULT_LORA_US_FREQ_MHZ
        val freqGhz = safeFreqMhz / 1000.0

        val elevA = elevationSampler(txLat, txLon) ?: txFallbackElevM
        val elevB = elevationSampler(rxLat, rxLon) ?: rxFallbackElevM
        val safeTxMast = txAntennaHeightMeters.coerceAtLeast(0.5)
        val safeRxMast = rxAntennaHeightMeters.coerceAtLeast(0.5)
        val antA = elevA + safeTxMast
        val antB = elevB + safeRxMast

        val phi1 = Math.toRadians(txLat)
        val lambda1 = Math.toRadians(txLon)
        val phi2 = Math.toRadians(rxLat)
        val lambda2 = Math.toRadians(rxLon)
        val dPhi = phi2 - phi1
        val dLambda = lambda2 - lambda1
        val havA = sin(dPhi / 2.0) * sin(dPhi / 2.0) +
            cos(phi1) * cos(phi2) * sin(dLambda / 2.0) * sin(dLambda / 2.0)
        val delta = 2.0 * atan2(sqrt(havA), sqrt(max(0.0, 1.0 - havA)))
        val sinDelta = sin(delta)

        val samples = ArrayList<LiveFresnelSamplePoint>(sampleCount)
        var bottleneckIndex = 0
        var minFresnelRatio = Double.POSITIVE_INFINITY
        var worstClearanceM = Double.POSITIVE_INFINITY
        var peakObstacleElevM = Double.NEGATIVE_INFINITY
        var minTerrainElevM = Double.POSITIVE_INFINITY
        var maxTerrainElevM = Double.NEGATIVE_INFINITY
        var maxEnvelopeElevM = Double.NEGATIVE_INFINITY

        for (i in 0 until sampleCount) {
            val f = i.toDouble() / (sampleCount - 1)
            val sLat: Double
            val sLon: Double
            if (delta < 1e-7 || sinDelta == 0.0) {
                sLat = txLat + (rxLat - txLat) * f
                sLon = txLon + (rxLon - txLon) * f
            } else {
                val wA = sin((1.0 - f) * delta) / sinDelta
                val wB = sin(f * delta) / sinDelta
                val x = wA * cos(phi1) * cos(lambda1) + wB * cos(phi2) * cos(lambda2)
                val y = wA * cos(phi1) * sin(lambda1) + wB * cos(phi2) * sin(lambda2)
                val z = wA * sin(phi1) + wB * sin(phi2)
                sLat = Math.toDegrees(atan2(z, sqrt(x * x + y * y)))
                sLon = Math.toDegrees(atan2(y, x))
            }

            val interpFallback = elevA + (elevB - elevA) * f
            val groundElev = when (i) {
                0 -> elevA
                sampleCount - 1 -> elevB
                else -> elevationSampler(sLat, sLon) ?: interpFallback
            }
            val d1Km = f * totalKm
            val d2Km = (1.0 - f) * totalKm
            val bulgeM = RfPropagation.earthBulgeMeters(d1Km, d2Km)
            val effTerrainM = groundElev + bulgeM
            val rayElevM = antA + (antB - antA) * f
            val f1RadiusM = if (d1Km > 0.0 && d2Km > 0.0) {
                RfPropagation.fresnelRadiusMeters(d1Km, d2Km, safeFreqMhz, totalKm)
            } else {
                0.0
            }
            val fresnel60RadiusM = 0.60 * f1RadiusM
            val clearanceM = rayElevM - effTerrainM
            val ratio = if (f1RadiusM > 0.001) clearanceM / f1RadiusM else 1.0

            val pt = LiveFresnelSamplePoint(
                index = i,
                distanceKm = d1Km,
                groundElevationM = groundElev,
                earthBulgeM = bulgeM,
                effectiveTerrainM = effTerrainM,
                losRayElevationM = rayElevM,
                fresnelRadiusM = f1RadiusM,
                fresnel60LowerM = rayElevM - fresnel60RadiusM,
                fresnel60UpperM = rayElevM + fresnel60RadiusM,
                clearanceM = clearanceM,
                fresnelRatio = ratio
            )
            samples.add(pt)

            if (effTerrainM < minTerrainElevM) minTerrainElevM = effTerrainM
            if (effTerrainM > maxTerrainElevM) maxTerrainElevM = effTerrainM
            val upperEnv = max(effTerrainM, rayElevM + fresnel60RadiusM)
            if (upperEnv > maxEnvelopeElevM) maxEnvelopeElevM = upperEnv

            if (i in 1 until (sampleCount - 1)) {
                if (ratio < minFresnelRatio || (ratio == minFresnelRatio && clearanceM < worstClearanceM)) {
                    minFresnelRatio = ratio
                    worstClearanceM = clearanceM
                    bottleneckIndex = i
                }
                if (groundElev > peakObstacleElevM) {
                    peakObstacleElevM = groundElev
                }
            }
        }

        if (minFresnelRatio.isInfinite()) {
            minFresnelRatio = 1.0
            worstClearanceM = min(safeTxMast, safeRxMast)
            bottleneckIndex = sampleCount / 2
        }
        val bottleneckSample = samples[bottleneckIndex]
        if (peakObstacleElevM.isInfinite()) {
            peakObstacleElevM = bottleneckSample.groundElevationM
        }

        val tier = when {
            worstClearanceM < 0.0 -> LiveFresnelLinkTier.BLOCKED
            minFresnelRatio < 0.60 -> LiveFresnelLinkTier.GRAZING
            else -> LiveFresnelLinkTier.CLEAR
        }

        val fspl = RfPropagation.fsplDb(totalKm, safeFreqMhz)
        val diffractionLossDb = if (tier != LiveFresnelLinkTier.CLEAR) {
            ViewshedEngine.knifeEdgeDiffractionLossDb(minFresnelRatio)
        } else {
            0.0
        }
        val safeFadeDb = fadeMarginDb.coerceAtLeast(0.0)
        val fwdMargin = eirpDbm - fspl - diffractionLossDb - safeFadeDb - sensitivityDbm
        val revMargin = reverseEirpDbm - fspl - diffractionLossDb - safeFadeDb - reverseSensitivityDbm
        val worstMargin = min(fwdMargin, revMargin)

        return LiveFresnelRibbonData(
            samples = samples,
            totalDistanceKm = totalKm,
            frequencyMhz = safeFreqMhz,
            txGroundElevationM = elevA,
            rxGroundElevationM = elevB,
            txAntennaHeightM = safeTxMast,
            rxAntennaHeightM = safeRxMast,
            bottleneckIndex = bottleneckIndex,
            minFresnelClearanceRatio = minFresnelRatio,
            obstructionDepthM = max(0.0, -worstClearanceM),
            worstClearanceM = worstClearanceM,
            bottleneckDistanceKm = bottleneckSample.distanceKm,
            peakObstacleElevationM = peakObstacleElevM,
            diffractionLossDb = diffractionLossDb,
            linkMarginDb = worstMargin,
            tier = tier,
            activeFollowLabel = activeFollowLabel,
            isPreviewMode = isPreviewMode,
            minTerrainElevationM = minTerrainElevM,
            maxTerrainElevationM = maxTerrainElevM,
            maxEnvelopeElevationM = max(maxTerrainElevM, maxEnvelopeElevM),
            updatedAtMs = nowMs
        )
    }
}
