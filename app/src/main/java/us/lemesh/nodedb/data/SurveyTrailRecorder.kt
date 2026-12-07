package us.lemesh.nodedb.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.abs

enum class DriveTestSegmentTier {
    EMERALD,
    AMBER,
    CRIMSON,
    DEAD_ZONE
}

data class SurveyTrailPoint(
    val latitude: Double,
    val longitude: Double,
    val altitudeMeters: Int? = null,
    val snrDb: Double? = null,
    val rssiDbm: Int? = null,
    val timestampMs: Long,
    val nodeLabel: String,
    val fromNodeName: String? = null,
    val elapsedSinceLastPacketMs: Long? = null,
    val rangeTestPdrPct: Float? = null,
    val fixTimestampSec: Long = if (timestampMs > 10_000_000_000L) timestampMs / 1000L else timestampMs,
    val sourceType: BreadcrumbSource = BreadcrumbSource.PHONE_GPS,
    val accuracyMeters: Float? = null,
    val speedMps: Float? = null,
    val hopsUsed: Int? = null
) {
    val tier: DriveTestSegmentTier
        get() = classifyTier(snrDb = snrDb, elapsedSinceLastPacketMs = elapsedSinceLastPacketMs)

    val effectiveFixTimestampSec: Long
        get() = if (fixTimestampSec > 0L) fixTimestampSec else TravelBreadcrumbTracker.normalizeFixTimestampSec(null, timestampMs)

    companion object {
        const val DEAD_ZONE_THRESHOLD_MS = 90_000L

        fun classifyTier(snrDb: Double?, elapsedSinceLastPacketMs: Long?): DriveTestSegmentTier {
            if ((elapsedSinceLastPacketMs ?: 0L) > DEAD_ZONE_THRESHOLD_MS) {
                return DriveTestSegmentTier.DEAD_ZONE
            }
            val snr = snrDb ?: return DriveTestSegmentTier.DEAD_ZONE
            return when {
                snr > 0.0 -> DriveTestSegmentTier.EMERALD
                snr >= -10.0 -> DriveTestSegmentTier.AMBER
                else -> DriveTestSegmentTier.CRIMSON
            }
        }
    }
}

data class SurveyTrailState(
    val isRecording: Boolean = false,
    val startedAtMs: Long? = null,
    val points: List<SurveyTrailPoint> = emptyList(),
    val targetNodeNumFilter: Long? = null,
    val plotOnMap: Boolean = true
)

/**
 * Tracks a live field RF survey and drive-test breadcrumb trail while connected to a Meshtastic BLE radio.
 * Separates device GNSS (`PHONE_GPS`) from Meshtastic radio (`NODE_RF`) streams, enforces monotonic fix
 * timestamps + quality/speed-jump guards, and stamps points with the most recent remote RF packet heard.
 */
class SurveyTrailRecorder {
    private val _state = MutableStateFlow(SurveyTrailState())
    val state: StateFlow<SurveyTrailState> = _state.asStateFlow()
    private val breadcrumbTracker = TravelBreadcrumbTracker()

    fun toggleSurvey(nowMs: Long = System.currentTimeMillis()): Boolean {
        var nextRecording = false
        _state.update { current ->
            nextRecording = !current.isRecording
            if (nextRecording) {
                current.copy(
                    isRecording = true,
                    startedAtMs = current.startedAtMs ?: nowMs
                )
            } else {
                current.copy(isRecording = false)
            }
        }
        return nextRecording
    }

    fun setRecording(enabled: Boolean, nowMs: Long = System.currentTimeMillis()) {
        _state.update { current ->
            if (enabled) {
                current.copy(
                    isRecording = true,
                    startedAtMs = current.startedAtMs ?: nowMs
                )
            } else {
                current.copy(isRecording = false)
            }
        }
    }

    fun setTargetNodeFilter(targetNodeNum: Long?) {
        _state.update { it.copy(targetNodeNumFilter = targetNodeNum) }
    }

    fun setPlotOnMap(enabled: Boolean) {
        _state.update { it.copy(plotOnMap = enabled) }
    }

    fun clearTrail() {
        breadcrumbTracker.resetAll()
        _state.update { current ->
            current.copy(
                startedAtMs = if (current.isRecording) System.currentTimeMillis() else null,
                points = emptyList()
            )
        }
    }

    fun recordLiveTravelFix(
        latitude: Double,
        longitude: Double,
        altitudeMeters: Int? = null,
        localNodeLabel: String = "MY",
        packetFirehose: List<LivePacketEvent>,
        myNodeNum: Long?,
        nowMs: Long = System.currentTimeMillis(),
        requireSurveyActive: Boolean = false,
        rangeTestPdrPct: Float? = null,
        fixTimestampSec: Long? = null,
        accuracyMeters: Float? = null,
        sourceType: BreadcrumbSource = BreadcrumbSource.PHONE_GPS,
        requireAccuracy: Boolean = false,
        speedMps: Float? = null,
        targetNodeNumFilter: Long? = _state.value.targetNodeNumFilter
    ): SurveyTrailPoint? {
        if (!TravelBreadcrumbTracker.isValidNonZeroCoordinate(latitude, longitude)) return null
        if (requireSurveyActive && !_state.value.isRecording) return null
        if (requireAccuracy && sourceType == BreadcrumbSource.PHONE_GPS) {
            if (accuracyMeters == null || !accuracyMeters.isFinite() || accuracyMeters < 0f ||
                accuracyMeters > TravelBreadcrumbTracker.MAX_PHONE_ACCURACY_METERS
            ) {
                return null
            }
        }

        val normalizedFixSec = TravelBreadcrumbTracker.normalizeFixTimestampSec(
            rawFixTimestampSec = fixTimestampSec,
            receivedAtMs = nowMs
        )
        val evaluationAccuracy = if (sourceType == BreadcrumbSource.PHONE_GPS && !requireAccuracy && accuracyMeters == null) {
            5.0f
        } else {
            accuracyMeters
        }
        val streamNodeNum = myNodeNum ?: 1L
        val latestSameSource = _state.value.points.lastOrNull { it.sourceType == sourceType }
        if (latestSameSource != null) {
            breadcrumbTracker.seedConfirmedTail(
                nodeNum = streamNodeNum,
                sourceType = sourceType,
                fixTimestampSec = latestSameSource.effectiveFixTimestampSec,
                latitude = latestSameSource.latitude,
                longitude = latestSameSource.longitude
            )
        }
        val ingestion = breadcrumbTracker.evaluateAndAccept(
            BreadcrumbFixCandidate(
                nodeNum = streamNodeNum,
                latitude = latitude,
                longitude = longitude,
                altitudeMeters = altitudeMeters,
                fixTimestampSec = normalizedFixSec,
                receivedAtMs = nowMs,
                sourceType = sourceType,
                accuracyMeters = evaluationAccuracy
            )
        )
        if (ingestion.acceptedFixes.isEmpty()) return null

        val latestRemote = findMostRecentRemotePacket(
            packetFirehose = packetFirehose,
            myNodeNum = myNodeNum,
            targetNodeNumFilter = targetNodeNumFilter
        )
        val elapsedSincePacketMs = latestRemote?.let { (nowMs - it.timestampMs).coerceAtLeast(0L) }
        val effectiveSnr = if (latestRemote != null && (elapsedSincePacketMs ?: 0L) <= SurveyTrailPoint.DEAD_ZONE_THRESHOLD_MS) {
            latestRemote.rxSnr?.toDouble()
        } else {
            null
        }
        val effectiveRssi = if (latestRemote != null && (elapsedSincePacketMs ?: 0L) <= SurveyTrailPoint.DEAD_ZONE_THRESHOLD_MS) {
            latestRemote.rxRssi
        } else {
            null
        }
        val effectiveHops = if (latestRemote != null && (elapsedSincePacketMs ?: 0L) <= SurveyTrailPoint.DEAD_ZONE_THRESHOLD_MS) {
            latestRemote.hopsUsed
        } else {
            null
        }
        val resolvedLabel = localNodeLabel.ifBlank { "MY" }
        val resolvedFromNode = latestRemote?.fromDisplayName?.takeIf { it.isNotBlank() }
        val resolvedPdr = rangeTestPdrPct?.takeIf { it.isFinite() }?.coerceIn(0f, 100f)

        var recorded: SurveyTrailPoint? = null
        _state.update { current ->
            if (requireSurveyActive && !current.isRecording) return@update current
            val mutable = current.points.toMutableList()
            ingestion.acceptedFixes.forEachIndexed { idx, accepted ->
                val prev = mutable.lastOrNull { it.sourceType == sourceType }
                val shouldSkip = prev != null && run {
                    val movedMeters = MeshGeoUtils.haversineKm(
                        prev.latitude,
                        prev.longitude,
                        accepted.latitude,
                        accepted.longitude
                    ) * 1000.0
                    val elapsedMs = maxOf(
                        accepted.receivedAtMs - prev.timestampMs,
                        (accepted.fixTimestampSec - prev.effectiveFixTimestampSec) * 1000L
                    )
                    movedMeters < DRIVE_TEST_MIN_DISTANCE_METERS && elapsedMs < DRIVE_TEST_MIN_INTERVAL_MS
                }
                if (!shouldSkip) {
                    val isLast = idx == ingestion.acceptedFixes.lastIndex
                    val candidate = SurveyTrailPoint(
                        latitude = accepted.latitude,
                        longitude = accepted.longitude,
                        altitudeMeters = accepted.altitudeMeters,
                        snrDb = if (isLast) effectiveSnr else null,
                        rssiDbm = if (isLast) effectiveRssi else null,
                        timestampMs = accepted.receivedAtMs,
                        nodeLabel = resolvedLabel,
                        fromNodeName = if (isLast) resolvedFromNode else null,
                        elapsedSinceLastPacketMs = if (isLast) elapsedSincePacketMs else null,
                        rangeTestPdrPct = if (isLast) resolvedPdr else null,
                        fixTimestampSec = accepted.fixTimestampSec,
                        sourceType = sourceType,
                        accuracyMeters = if (isLast) accuracyMeters else null,
                        speedMps = if (isLast) speedMps else null,
                        hopsUsed = if (isLast) effectiveHops else null
                    )
                    mutable.add(candidate)
                    recorded = candidate
                }
            }
            if (recorded == null) return@update current
            mutable.sortWith(compareBy<SurveyTrailPoint> { it.effectiveFixTimestampSec }.thenBy { it.timestampMs })
            val nextList = if (mutable.size > MAX_SURVEY_POINTS) {
                mutable.takeLast(MAX_SURVEY_POINTS)
            } else {
                mutable
            }
            current.copy(points = nextList)
        }
        return recorded
    }

    fun recordTelemetryUpdates(
        updates: List<LiveTelemetryUpdate>,
        myNodeNum: Long?,
        packetFirehose: List<LivePacketEvent> = emptyList(),
        nowMs: Long = System.currentTimeMillis(),
        isPhoneTrackingActive: Boolean = false
    ) {
        if (!_state.value.isRecording || updates.isEmpty()) return
        // When live phone GNSS tracking is active, keep drive-test trails exclusively on PHONE_GPS
        // so delayed local POSITION_APP RF packets never interleave with live movement.
        if (isPhoneTrackingActive) return

        val latestRemote = findMostRecentRemotePacket(packetFirehose, myNodeNum)
        val elapsedSincePacketMs = latestRemote?.let { (nowMs - it.timestampMs).coerceAtLeast(0L) }

        val candidatePoints = mutableListOf<SurveyTrailPoint>()
        updates.forEach { upd ->
            val lat = upd.latitude ?: return@forEach
            val lon = upd.longitude ?: return@forEach
            val isLocalRadio = upd.isSelf == true || (myNodeNum != null && upd.nodeNum == myNodeNum)
            if (!isLocalRadio) return@forEach
            val fixTsSec = TravelBreadcrumbTracker.normalizeFixTimestampSec(
                rawFixTimestampSec = upd.fixTimestampSec ?: upd.lastHeard,
                receivedAtMs = nowMs
            )
            val streamNodeNum = upd.nodeNum ?: myNodeNum ?: 1L
            val existingTail = _state.value.points.lastOrNull { it.sourceType == BreadcrumbSource.NODE_RF }
            if (existingTail != null) {
                breadcrumbTracker.seedConfirmedTail(
                    nodeNum = streamNodeNum,
                    sourceType = BreadcrumbSource.NODE_RF,
                    fixTimestampSec = existingTail.effectiveFixTimestampSec,
                    latitude = existingTail.latitude,
                    longitude = existingTail.longitude
                )
            }
            val ingestion = breadcrumbTracker.evaluateAndAccept(
                BreadcrumbFixCandidate(
                    nodeNum = streamNodeNum,
                    latitude = lat,
                    longitude = lon,
                    altitudeMeters = upd.altitude,
                    fixTimestampSec = fixTsSec,
                    receivedAtMs = nowMs,
                    sourceType = BreadcrumbSource.NODE_RF,
                    satsInView = upd.satsInView,
                    pdop = upd.pdop,
                    precisionBits = upd.precisionBits
                )
            )
            val label = upd.shortName?.takeIf { it.isNotBlank() }
                ?: upd.longName?.takeIf { it.isNotBlank() }
                ?: upd.nodeId.ifBlank { "MY" }
            ingestion.acceptedFixes.forEach { accepted ->
                candidatePoints.add(
                    SurveyTrailPoint(
                        latitude = accepted.latitude,
                        longitude = accepted.longitude,
                        altitudeMeters = accepted.altitudeMeters,
                        snrDb = upd.snr ?: latestRemote?.rxSnr?.toDouble(),
                        rssiDbm = upd.rssi ?: latestRemote?.rxRssi,
                        timestampMs = accepted.receivedAtMs,
                        nodeLabel = label,
                        fromNodeName = latestRemote?.fromDisplayName?.takeIf { it.isNotBlank() },
                        elapsedSinceLastPacketMs = elapsedSincePacketMs,
                        fixTimestampSec = accepted.fixTimestampSec,
                        sourceType = BreadcrumbSource.NODE_RF
                    )
                )
            }
        }
        if (candidatePoints.isEmpty()) return

        _state.update { current ->
            if (!current.isRecording) return@update current
            val mutable = current.points.toMutableList()
            candidatePoints.forEach { pt ->
                val prev = mutable.lastOrNull { it.sourceType == BreadcrumbSource.NODE_RF }
                val shouldSkip = prev != null && run {
                    val movedMeters = MeshGeoUtils.haversineKm(
                        prev.latitude,
                        prev.longitude,
                        pt.latitude,
                        pt.longitude
                    ) * 1000.0
                    val elapsedMs = maxOf(
                        pt.timestampMs - prev.timestampMs,
                        (pt.effectiveFixTimestampSec - prev.effectiveFixTimestampSec) * 1000L
                    )
                    movedMeters < DRIVE_TEST_MIN_DISTANCE_METERS && elapsedMs < DRIVE_TEST_MIN_INTERVAL_MS
                }
                if (!shouldSkip) {
                    mutable.add(pt)
                }
            }
            mutable.sortWith(compareBy<SurveyTrailPoint> { it.effectiveFixTimestampSec }.thenBy { it.timestampMs })
            val capped = if (mutable.size > MAX_SURVEY_POINTS) {
                mutable.takeLast(MAX_SURVEY_POINTS)
            } else {
                mutable
            }
            current.copy(points = capped)
        }
    }

    companion object {
        const val MAX_SURVEY_POINTS = 2_000
        const val DRIVE_TEST_MIN_DISTANCE_METERS = 25.0
        const val DRIVE_TEST_MIN_INTERVAL_MS = 5_000L

        fun findMostRecentRemotePacket(
            packetFirehose: List<LivePacketEvent>,
            myNodeNum: Long?,
            targetNodeNumFilter: Long? = null
        ): LivePacketEvent? {
            val myNumInt = myNodeNum?.toInt()
            val targetInt = targetNodeNumFilter?.toInt()
            return packetFirehose.lastOrNull { evt ->
                !evt.isSystemAlert &&
                    evt.portName != "MALFORMED" &&
                    evt.fromNodeNum != 0 &&
                    (myNumInt == null || evt.fromNodeNum != myNumInt) &&
                    (targetInt == null || evt.fromNodeNum == targetInt)
            }
        }

        fun computeDistanceKm(points: List<SurveyTrailPoint>): Double {
            if (points.size < 2) return 0.0
            var sum = 0.0
            for (i in 1 until points.size) {
                sum += MeshGeoUtils.haversineKm(
                    points[i - 1].latitude,
                    points[i - 1].longitude,
                    points[i].latitude,
                    points[i].longitude
                )
            }
            return sum
        }

        fun computeDistanceMiles(points: List<SurveyTrailPoint>): Double =
            computeDistanceKm(points) * 0.621371
    }
}

fun computeSurveyTrailDistanceKm(points: List<SurveyTrailPoint>): Double =
    SurveyTrailRecorder.computeDistanceKm(points)

fun computeSurveyTrailDistanceMiles(points: List<SurveyTrailPoint>): Double =
    SurveyTrailRecorder.computeDistanceMiles(points)
