package us.lemesh.nodedb.data

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot

/**
 * Separates device GNSS fixes from Meshtastic radio/MQTT `POSITION_APP` reports
 * so the two streams never interleave or sawtooth inside the same track polyline.
 */
enum class BreadcrumbSource(val storageValue: String) {
    PHONE_GPS("PHONE_GPS"),
    NODE_RF("NODE_RF");

    companion object {
        fun fromStorageValue(raw: String?): BreadcrumbSource = when (raw?.trim()?.uppercase()) {
            "PHONE_GPS" -> PHONE_GPS
            else -> NODE_RF
        }
    }
}

data class BreadcrumbFixCandidate(
    val nodeNum: Long,
    val latitude: Double,
    val longitude: Double,
    val altitudeMeters: Int? = null,
    val fixTimestampSec: Long,
    val receivedAtMs: Long,
    val sourceType: BreadcrumbSource,
    val accuracyMeters: Float? = null,
    val satsInView: Int? = null,
    val pdop: Int? = null,
    val precisionBits: Int? = null
)

enum class BreadcrumbRejectReason {
    INVALID_COORDINATE,
    PHONE_ACCURACY_MISSING_OR_COARSE,
    LOW_PRECISION_BITS,
    INSUFFICIENT_SATELLITES,
    HIGH_PDOP,
    OUT_OF_ORDER_FIX_TIMESTAMP,
    DUPLICATE_FIX_TIMESTAMP,
    TELEPORT_SPIKE_PENDING_CONFIRMATION,
    TELEPORT_SPIKE_DISCARDED
}

data class BreadcrumbIngestionResult(
    val acceptedFixes: List<BreadcrumbFixCandidate>,
    val rejectedReason: BreadcrumbRejectReason? = null
)

/**
 * Stateful monotonic filter, quality gate, deduplicator, kinematic teleport guard,
 * segment splitter (> 5 min / > 1.5 km), and Ramer-Douglas-Peucker (3.5 m) simplifier
 * for road-accurate GPS breadcrumb trails.
 */
class TravelBreadcrumbTracker(
    private val maxPhoneAccuracyMeters: Float = MAX_PHONE_ACCURACY_METERS,
    private val dedupWindowSec: Long = FIX_DEDUP_WINDOW_SEC,
    private val maxSpeedMps: Double = MAX_SPEED_MPS,
    private val segmentBreakTimeSec: Long = SEGMENT_BREAK_TIME_SEC,
    private val segmentBreakDistanceMeters: Double = SEGMENT_BREAK_DISTANCE_METERS,
    private val rdpEpsilonMeters: Double = RDP_EPSILON_METERS
) {

    private data class TrackStreamKey(
        val nodeNumMasked: Long,
        val sourceType: BreadcrumbSource
    )

    private data class ConfirmedFix(
        val fixTimestampSec: Long,
        val latitude: Double,
        val longitude: Double
    )

    private data class PendingOutlier(
        val fix: BreadcrumbFixCandidate
    )

    private val confirmedByStream = HashMap<TrackStreamKey, ConfirmedFix>()
    private val pendingOutlierByStream = HashMap<TrackStreamKey, PendingOutlier>()

    @Synchronized
    fun resetAll() {
        confirmedByStream.clear()
        pendingOutlierByStream.clear()
    }

    @Synchronized
    fun resetStream(nodeNum: Long, sourceType: BreadcrumbSource) {
        val key = TrackStreamKey(nodeNum and 0xFFFFFFFFL, sourceType)
        confirmedByStream.remove(key)
        pendingOutlierByStream.remove(key)
    }

    @Synchronized
    fun resetNode(nodeNum: Long) {
        val masked = nodeNum and 0xFFFFFFFFL
        confirmedByStream.keys.removeAll { it.nodeNumMasked == masked }
        pendingOutlierByStream.keys.removeAll { it.nodeNumMasked == masked }
    }

    /**
     * Seeds confirmed tail state from persisted Room history so cold starts immediately
     * enforce monotonic timestamps and kinematic guards against existing stored breadcrumbs.
     */
    @Synchronized
    fun seedConfirmedTail(
        nodeNum: Long,
        sourceType: BreadcrumbSource,
        fixTimestampSec: Long,
        latitude: Double,
        longitude: Double
    ) {
        if (!isValidNonZeroCoordinate(latitude, longitude) || fixTimestampSec <= 0L) return
        val key = TrackStreamKey(nodeNum and 0xFFFFFFFFL, sourceType)
        val existing = confirmedByStream[key]
        if (existing == null || fixTimestampSec >= existing.fixTimestampSec) {
            confirmedByStream[key] = ConfirmedFix(
                fixTimestampSec = fixTimestampSec,
                latitude = latitude,
                longitude = longitude
            )
            pendingOutlierByStream.remove(key)
        }
    }

    /**
     * Validates quality, fix-timestamp monotonicity, 2-second dedup, and 55 m/s teleport guard.
     * Note that two consecutive outlier points in a consistent direction will confirm a genuine
     * post-tunnel relocation and emit both `[pending, current]`.
     */
    @Synchronized
    fun evaluateAndAccept(candidate: BreadcrumbFixCandidate): BreadcrumbIngestionResult {
        val qualityError = validateFixQuality(candidate, maxPhoneAccuracyMeters)
        if (qualityError != null) {
            return BreadcrumbIngestionResult(
                acceptedFixes = emptyList(),
                rejectedReason = qualityError
            )
        }

        val normalizedTs = normalizeFixTimestampSec(
            rawFixTimestampSec = candidate.fixTimestampSec,
            receivedAtMs = candidate.receivedAtMs
        )
        val normalizedCandidate = if (normalizedTs != candidate.fixTimestampSec) {
            candidate.copy(fixTimestampSec = normalizedTs)
        } else {
            candidate
        }

        val streamKey = TrackStreamKey(
            nodeNumMasked = normalizedCandidate.nodeNum and 0xFFFFFFFFL,
            sourceType = normalizedCandidate.sourceType
        )

        val prev = confirmedByStream[streamKey]
        if (prev == null) {
            confirmedByStream[streamKey] = ConfirmedFix(
                fixTimestampSec = normalizedCandidate.fixTimestampSec,
                latitude = normalizedCandidate.latitude,
                longitude = normalizedCandidate.longitude
            )
            pendingOutlierByStream.remove(streamKey)
            return BreadcrumbIngestionResult(acceptedFixes = listOf(normalizedCandidate))
        }

        val dtSigned = normalizedCandidate.fixTimestampSec - prev.fixTimestampSec
        if (dtSigned < 0L) {
            return BreadcrumbIngestionResult(
                acceptedFixes = emptyList(),
                rejectedReason = BreadcrumbRejectReason.OUT_OF_ORDER_FIX_TIMESTAMP
            )
        }
        if (dtSigned <= dedupWindowSec) {
            return BreadcrumbIngestionResult(
                acceptedFixes = emptyList(),
                rejectedReason = BreadcrumbRejectReason.DUPLICATE_FIX_TIMESTAMP
            )
        }

        val distFromPrevMeters = MeshGeoUtils.haversineKm(
            prev.latitude,
            prev.longitude,
            normalizedCandidate.latitude,
            normalizedCandidate.longitude
        ) * 1000.0
        val impliedSpeedMps = distFromPrevMeters / dtSigned.toDouble()

        if (impliedSpeedMps <= maxSpeedMps) {
            pendingOutlierByStream.remove(streamKey)
            confirmedByStream[streamKey] = ConfirmedFix(
                fixTimestampSec = normalizedCandidate.fixTimestampSec,
                latitude = normalizedCandidate.latitude,
                longitude = normalizedCandidate.longitude
            )
            return BreadcrumbIngestionResult(acceptedFixes = listOf(normalizedCandidate))
        }

        // Speed > 55 m/s: hold single outlier or check 2-point directional confirmation.
        val pending = pendingOutlierByStream[streamKey]?.fix
        if (pending == null ||
            normalizedCandidate.fixTimestampSec <= pending.fixTimestampSec ||
            (normalizedCandidate.fixTimestampSec - pending.fixTimestampSec) <= dedupWindowSec
        ) {
            pendingOutlierByStream[streamKey] = PendingOutlier(normalizedCandidate)
            return BreadcrumbIngestionResult(
                acceptedFixes = emptyList(),
                rejectedReason = BreadcrumbRejectReason.TELEPORT_SPIKE_PENDING_CONFIRMATION
            )
        }

        val step2Dt = (normalizedCandidate.fixTimestampSec - pending.fixTimestampSec).coerceAtLeast(1L)
        val step2DistMeters = MeshGeoUtils.haversineKm(
            pending.latitude,
            pending.longitude,
            normalizedCandidate.latitude,
            normalizedCandidate.longitude
        ) * 1000.0
        val step2SpeedMps = step2DistMeters / step2Dt.toDouble()

        val confirmedSameDirection = if (step2SpeedMps <= maxSpeedMps) {
            if (step2DistMeters < 15.0 && distFromPrevMeters > 100.0) {
                true
            } else {
                val bearing1 = MeshGeoUtils.bearingDegrees(
                    prev.latitude,
                    prev.longitude,
                    pending.latitude,
                    pending.longitude
                )
                val bearing2 = MeshGeoUtils.bearingDegrees(
                    pending.latitude,
                    pending.longitude,
                    normalizedCandidate.latitude,
                    normalizedCandidate.longitude
                )
                angularDiffDeg(bearing1, bearing2) <= CONFIRMATION_MAX_BEARING_DELTA_DEG
            }
        } else {
            false
        }

        return if (confirmedSameDirection) {
            pendingOutlierByStream.remove(streamKey)
            confirmedByStream[streamKey] = ConfirmedFix(
                fixTimestampSec = normalizedCandidate.fixTimestampSec,
                latitude = normalizedCandidate.latitude,
                longitude = normalizedCandidate.longitude
            )
            BreadcrumbIngestionResult(acceptedFixes = listOf(pending, normalizedCandidate))
        } else {
            pendingOutlierByStream[streamKey] = PendingOutlier(normalizedCandidate)
            BreadcrumbIngestionResult(
                acceptedFixes = emptyList(),
                rejectedReason = BreadcrumbRejectReason.TELEPORT_SPIKE_DISCARDED
            )
        }
    }

    fun <T> prepareTrackSegments(
        points: List<T>,
        latSelector: (T) -> Double,
        lonSelector: (T) -> Double,
        fixTimestampSecSelector: (T) -> Long,
        receivedAtMsSelector: (T) -> Long,
        idSelector: (T) -> Long = { 0L },
        applyRdp: Boolean = true
    ): List<List<T>> = Companion.prepareTrackSegments(
        points = points,
        latSelector = latSelector,
        lonSelector = lonSelector,
        fixTimestampSecSelector = fixTimestampSecSelector,
        receivedAtMsSelector = receivedAtMsSelector,
        idSelector = idSelector,
        dedupWindowSec = dedupWindowSec,
        segmentBreakTimeSec = segmentBreakTimeSec,
        segmentBreakDistanceMeters = segmentBreakDistanceMeters,
        rdpEpsilonMeters = if (applyRdp) rdpEpsilonMeters else 0.0
    )

    companion object {
        const val MAX_PHONE_ACCURACY_METERS = 30.0f
        const val MIN_PRECISION_BITS_UNQUANTIZED = 29
        const val MIN_SATS_IN_VIEW = 4
        const val MAX_PDOP_CENTESIMAL = 600 // PDOP 6.0
        const val FIX_DEDUP_WINDOW_SEC = 2L
        const val MAX_SPEED_MPS = 55.0 // ~123 mph
        const val CONFIRMATION_MAX_BEARING_DELTA_DEG = 60.0
        const val SEGMENT_BREAK_TIME_SEC = 300L // 5 minutes
        const val SEGMENT_BREAK_DISTANCE_METERS = 1_500.0 // 1.5 km
        const val RDP_EPSILON_METERS = 3.5

        fun normalizeFixTimestampSec(rawFixTimestampSec: Long?, receivedAtMs: Long): Long {
            val fallbackSec = (receivedAtMs / 1000L).coerceAtLeast(1L)
            val raw = rawFixTimestampSec ?: return fallbackSec
            if (raw <= 0L) return fallbackSec
            return if (raw > 10_000_000_000L) raw / 1000L else raw
        }

        fun isValidNonZeroCoordinate(lat: Double?, lon: Double?): Boolean {
            if (lat == null || lon == null || !lat.isFinite() || !lon.isFinite()) return false
            if (lat !in -85.0..85.0 || lon !in -180.0..180.0) return false
            return abs(lat) > 1e-6 || abs(lon) > 1e-6
        }

        fun validateFixQuality(
            candidate: BreadcrumbFixCandidate,
            maxPhoneAccuracyMeters: Float = MAX_PHONE_ACCURACY_METERS
        ): BreadcrumbRejectReason? {
            if (!isValidNonZeroCoordinate(candidate.latitude, candidate.longitude)) {
                return BreadcrumbRejectReason.INVALID_COORDINATE
            }
            return when (candidate.sourceType) {
                BreadcrumbSource.PHONE_GPS -> {
                    val acc = candidate.accuracyMeters
                    if (acc == null || !acc.isFinite() || acc < 0f || acc > maxPhoneAccuracyMeters) {
                        BreadcrumbRejectReason.PHONE_ACCURACY_MISSING_OR_COARSE
                    } else {
                        null
                    }
                }
                BreadcrumbSource.NODE_RF -> {
                    val precision = candidate.precisionBits
                    if (precision != null && precision in 1 until MIN_PRECISION_BITS_UNQUANTIZED) {
                        return BreadcrumbRejectReason.LOW_PRECISION_BITS
                    }
                    val sats = candidate.satsInView
                    if (sats != null && sats in 1 until MIN_SATS_IN_VIEW) {
                        return BreadcrumbRejectReason.INSUFFICIENT_SATELLITES
                    }
                    val pdop = candidate.pdop
                    if (pdop != null && pdop > MAX_PDOP_CENTESIMAL) {
                        return BreadcrumbRejectReason.HIGH_PDOP
                    }
                    null
                }
            }
        }

        fun validateNodePositionQuality(
            lat: Double?,
            lon: Double?,
            precisionBits: Int? = null,
            satsInView: Int? = null,
            pdop: Int? = null
        ): BreadcrumbRejectReason? = validateFixQuality(
            BreadcrumbFixCandidate(
                nodeNum = 1L,
                latitude = lat ?: Double.NaN,
                longitude = lon ?: Double.NaN,
                fixTimestampSec = 1L,
                receivedAtMs = 1_000L,
                sourceType = BreadcrumbSource.NODE_RF,
                precisionBits = precisionBits,
                satsInView = satsInView,
                pdop = pdop
            )
        )

        fun validatePhoneLocationQuality(
            lat: Double?,
            lon: Double?,
            accuracyMeters: Float?
        ): BreadcrumbRejectReason? = validateFixQuality(
            BreadcrumbFixCandidate(
                nodeNum = 1L,
                latitude = lat ?: Double.NaN,
                longitude = lon ?: Double.NaN,
                fixTimestampSec = 1L,
                receivedAtMs = 1_000L,
                sourceType = BreadcrumbSource.PHONE_GPS,
                accuracyMeters = accuracyMeters
            )
        )

        fun angularDiffDeg(a: Double, b: Double): Double {
            val raw = abs(((a - b) % 360.0 + 540.0) % 360.0 - 180.0)
            return raw.coerceIn(0.0, 180.0)
        }

        /**
         * Sorts points strictly by `(fixTimestampSec, receivedAtMs, id)` and removes any
         * duplicate fixes sharing the same `fixTimestampSec` within [dedupWindowSec] (<= 2s).
         */
        fun <T> sortAndDeduplicateTrackPoints(
            points: List<T>,
            fixTimestampSecSelector: (T) -> Long,
            receivedAtMsSelector: (T) -> Long,
            idSelector: (T) -> Long = { 0L },
            dedupWindowSec: Long = FIX_DEDUP_WINDOW_SEC
        ): List<T> {
            if (points.size <= 1) return points
            val sorted = points.sortedWith(
                compareBy<T>(fixTimestampSecSelector)
                    .thenBy(receivedAtMsSelector)
                    .thenBy(idSelector)
            )
            val result = ArrayList<T>(sorted.size)
            var lastFixSec = Long.MIN_VALUE
            sorted.forEach { pt ->
                val fixSec = fixTimestampSecSelector(pt)
                if (result.isEmpty() || abs(fixSec - lastFixSec) > dedupWindowSec) {
                    result.add(pt)
                    lastFixSec = fixSec
                }
            }
            return result
        }

        /**
         * Splits sorted points into separate contiguous polyline segments whenever consecutive
         * fixes have a time gap `> segmentBreakTimeSec` (300s) OR spatial gap `> segmentBreakDistanceMeters` (1.5 km).
         */
        fun <T> splitIntoContinuousSegments(
            sortedPoints: List<T>,
            latSelector: (T) -> Double,
            lonSelector: (T) -> Double,
            fixTimestampSecSelector: (T) -> Long,
            segmentBreakTimeSec: Long = SEGMENT_BREAK_TIME_SEC,
            segmentBreakDistanceMeters: Double = SEGMENT_BREAK_DISTANCE_METERS
        ): List<List<T>> {
            if (sortedPoints.isEmpty()) return emptyList()
            val segments = ArrayList<MutableList<T>>()
            var current = ArrayList<T>()
            sortedPoints.forEach { pt ->
                if (current.isEmpty()) {
                    current.add(pt)
                } else {
                    val prev = current.last()
                    val dtSec = abs(fixTimestampSecSelector(pt) - fixTimestampSecSelector(prev))
                    val distM = MeshGeoUtils.haversineKm(
                        latSelector(prev),
                        lonSelector(prev),
                        latSelector(pt),
                        lonSelector(pt)
                    ) * 1000.0
                    if (dtSec > segmentBreakTimeSec || distM > segmentBreakDistanceMeters) {
                        segments.add(current)
                        current = ArrayList()
                    }
                    current.add(pt)
                }
            }
            if (current.isNotEmpty()) {
                segments.add(current)
            }
            return segments
        }

        /**
         * Ramer-Douglas-Peucker simplification in local tangent-plane meters (`epsilon = 3.5 m`).
         * Always retains segment start and end vertices.
         */
        fun <T> simplifySegmentRdp(
            segment: List<T>,
            latSelector: (T) -> Double,
            lonSelector: (T) -> Double,
            epsilonMeters: Double = RDP_EPSILON_METERS
        ): List<T> {
            if (segment.size <= 2 || epsilonMeters <= 0.0) return segment
            val originLat = latSelector(segment.first())
            val originLon = lonSelector(segment.first())
            val cosLat = cos(Math.toRadians(originLat)).coerceAtLeast(1e-4)
            val metersPerDegLat = 111_132.92
            val metersPerDegLon = 111_412.84 * cosLat

            val xy = Array(segment.size) { i ->
                val lat = latSelector(segment[i])
                val lon = lonSelector(segment[i])
                doubleArrayOf(
                    (lon - originLon) * metersPerDegLon,
                    (lat - originLat) * metersPerDegLat
                )
            }

            val keep = BooleanArray(segment.size)
            keep[0] = true
            keep[segment.lastIndex] = true

            val stack = ArrayDeque<IntRange>()
            stack.addLast(0..segment.lastIndex)
            while (stack.isNotEmpty()) {
                val range = stack.removeLast()
                val startIdx = range.first
                val endIdx = range.last
                if (endIdx - startIdx <= 1) continue

                val ax = xy[startIdx][0]
                val ay = xy[startIdx][1]
                val bx = xy[endIdx][0]
                val by = xy[endIdx][1]

                var maxDist = -1.0
                var maxIdx = -1
                for (i in (startIdx + 1) until endIdx) {
                    val d = perpendicularDistanceMeters(
                        px = xy[i][0],
                        py = xy[i][1],
                        ax = ax,
                        ay = ay,
                        bx = bx,
                        by = by
                    )
                    if (d > maxDist) {
                        maxDist = d
                        maxIdx = i
                    }
                }

                if (maxDist > epsilonMeters && maxIdx > startIdx) {
                    keep[maxIdx] = true
                    stack.addLast(startIdx..maxIdx)
                    stack.addLast(maxIdx..endIdx)
                }
            }

            return buildList(segment.size) {
                for (i in segment.indices) {
                    if (keep[i]) add(segment[i])
                }
            }
        }

        fun <T> prepareTrackSegments(
            points: List<T>,
            latSelector: (T) -> Double,
            lonSelector: (T) -> Double,
            fixTimestampSecSelector: (T) -> Long,
            receivedAtMsSelector: (T) -> Long,
            idSelector: (T) -> Long = { 0L },
            dedupWindowSec: Long = FIX_DEDUP_WINDOW_SEC,
            segmentBreakTimeSec: Long = SEGMENT_BREAK_TIME_SEC,
            segmentBreakDistanceMeters: Double = SEGMENT_BREAK_DISTANCE_METERS,
            rdpEpsilonMeters: Double = RDP_EPSILON_METERS
        ): List<List<T>> {
            val sorted = sortAndDeduplicateTrackPoints(
                points = points,
                fixTimestampSecSelector = fixTimestampSecSelector,
                receivedAtMsSelector = receivedAtMsSelector,
                idSelector = idSelector,
                dedupWindowSec = dedupWindowSec
            )
            val split = splitIntoContinuousSegments(
                sortedPoints = sorted,
                latSelector = latSelector,
                lonSelector = lonSelector,
                fixTimestampSecSelector = fixTimestampSecSelector,
                segmentBreakTimeSec = segmentBreakTimeSec,
                segmentBreakDistanceMeters = segmentBreakDistanceMeters
            )
            return if (rdpEpsilonMeters > 0.0) {
                split.map { seg ->
                    simplifySegmentRdp(
                        segment = seg,
                        latSelector = latSelector,
                        lonSelector = lonSelector,
                        epsilonMeters = rdpEpsilonMeters
                    )
                }
            } else {
                split
            }
        }

        /**
         * Computes total distance across split segments (in km) WITHOUT counting artificial
         * straight-line bridges across > 5 min or > 1.5 km segment breaks.
         */
        fun <T> computeSegmentedDistanceKm(
            segments: List<List<T>>,
            latSelector: (T) -> Double,
            lonSelector: (T) -> Double
        ): Double {
            var totalKm = 0.0
            segments.forEach { seg ->
                for (i in 1 until seg.size) {
                    totalKm += MeshGeoUtils.haversineKm(
                        latSelector(seg[i - 1]),
                        lonSelector(seg[i - 1]),
                        latSelector(seg[i]),
                        lonSelector(seg[i])
                    )
                }
            }
            return totalKm
        }

        private fun perpendicularDistanceMeters(
            px: Double,
            py: Double,
            ax: Double,
            ay: Double,
            bx: Double,
            by: Double
        ): Double {
            val dx = bx - ax
            val dy = by - ay
            val lenSq = dx * dx + dy * dy
            if (lenSq <= 1e-9) {
                return hypot(px - ax, py - ay)
            }
            val t = (((px - ax) * dx + (py - ay) * dy) / lenSq).coerceIn(0.0, 1.0)
            val projX = ax + t * dx
            val projY = ay + t * dy
            return hypot(px - projX, py - projY)
        }
    }
}
