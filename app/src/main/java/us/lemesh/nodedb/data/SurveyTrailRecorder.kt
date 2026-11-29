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
    val rangeTestPdrPct: Float? = null
) {
    val tier: DriveTestSegmentTier
        get() = classifyTier(snrDb = snrDb, elapsedSinceLastPacketMs = elapsedSinceLastPacketMs)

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
    val points: List<SurveyTrailPoint> = emptyList()
)

/**
 * Tracks a live field RF survey and drive-test breadcrumb trail while connected to a Meshtastic BLE radio.
 * Stamped with the most recent remote non-system RF packet heard so segments render SNR / dead-zone bands.
 */
class SurveyTrailRecorder {
    private val _state = MutableStateFlow(SurveyTrailState())
    val state: StateFlow<SurveyTrailState> = _state.asStateFlow()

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

    fun clearTrail() {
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
        rangeTestPdrPct: Float? = null
    ): SurveyTrailPoint? {
        if (!latitude.isFinite() || !longitude.isFinite()) return null
        if (abs(latitude) < 1e-6 && abs(longitude) < 1e-6) return null
        if (requireSurveyActive && !_state.value.isRecording) return null

        val latestRemote = findMostRecentRemotePacket(packetFirehose, myNodeNum)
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
        val candidate = SurveyTrailPoint(
            latitude = latitude,
            longitude = longitude,
            altitudeMeters = altitudeMeters,
            snrDb = effectiveSnr,
            rssiDbm = effectiveRssi,
            timestampMs = nowMs,
            nodeLabel = localNodeLabel.ifBlank { "MY" },
            fromNodeName = latestRemote?.fromDisplayName?.takeIf { it.isNotBlank() },
            elapsedSinceLastPacketMs = elapsedSincePacketMs,
            rangeTestPdrPct = rangeTestPdrPct?.takeIf { it.isFinite() }?.coerceIn(0f, 100f)
        )

        var recorded: SurveyTrailPoint? = null
        _state.update { current ->
            if (requireSurveyActive && !current.isRecording) return@update current
            val prev = current.points.lastOrNull()
            if (prev != null) {
                val movedMeters = MeshGeoUtils.haversineKm(
                    prev.latitude,
                    prev.longitude,
                    latitude,
                    longitude
                ) * 1000.0
                val elapsedMs = nowMs - prev.timestampMs
                if (movedMeters < DRIVE_TEST_MIN_DISTANCE_METERS && elapsedMs < DRIVE_TEST_MIN_INTERVAL_MS) {
                    return@update current
                }
            }
            recorded = candidate
            val nextList = (current.points + candidate).let { list ->
                if (list.size > MAX_SURVEY_POINTS) list.takeLast(MAX_SURVEY_POINTS) else list
            }
            current.copy(points = nextList)
        }
        return recorded
    }

    fun recordTelemetryUpdates(
        updates: List<LiveTelemetryUpdate>,
        myNodeNum: Long?,
        packetFirehose: List<LivePacketEvent> = emptyList(),
        nowMs: Long = System.currentTimeMillis()
    ) {
        if (!_state.value.isRecording || updates.isEmpty()) return

        val latestRemote = findMostRecentRemotePacket(packetFirehose, myNodeNum)
        val elapsedSincePacketMs = latestRemote?.let { (nowMs - it.timestampMs).coerceAtLeast(0L) }

        val candidatePoints = updates.mapNotNull { upd ->
            val lat = upd.latitude ?: return@mapNotNull null
            val lon = upd.longitude ?: return@mapNotNull null
            if (!lat.isFinite() || !lon.isFinite()) return@mapNotNull null
            if (abs(lat) < 1e-6 && abs(lon) < 1e-6) return@mapNotNull null
            val isLocalRadio = upd.isSelf == true || (myNodeNum != null && upd.nodeNum == myNodeNum)
            if (!isLocalRadio) return@mapNotNull null
            SurveyTrailPoint(
                latitude = lat,
                longitude = lon,
                altitudeMeters = upd.altitude,
                snrDb = upd.snr ?: latestRemote?.rxSnr?.toDouble(),
                rssiDbm = upd.rssi ?: latestRemote?.rxRssi,
                timestampMs = nowMs,
                nodeLabel = upd.shortName?.takeIf { it.isNotBlank() }
                    ?: upd.longName?.takeIf { it.isNotBlank() }
                    ?: upd.nodeId.ifBlank { "MY" },
                fromNodeName = latestRemote?.fromDisplayName?.takeIf { it.isNotBlank() },
                elapsedSinceLastPacketMs = elapsedSincePacketMs
            )
        }
        if (candidatePoints.isEmpty()) return

        _state.update { current ->
            if (!current.isRecording) return@update current
            val mutable = current.points.toMutableList()
            candidatePoints.forEach { pt ->
                val prev = mutable.lastOrNull()
                val shouldSkip = prev != null && run {
                    val movedMeters = MeshGeoUtils.haversineKm(
                        prev.latitude,
                        prev.longitude,
                        pt.latitude,
                        pt.longitude
                    ) * 1000.0
                    val elapsedMs = pt.timestampMs - prev.timestampMs
                    movedMeters < DRIVE_TEST_MIN_DISTANCE_METERS && elapsedMs < DRIVE_TEST_MIN_INTERVAL_MS
                }
                if (!shouldSkip) {
                    mutable.add(pt)
                }
            }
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
            myNodeNum: Long?
        ): LivePacketEvent? {
            val myNumInt = myNodeNum?.toInt()
            return packetFirehose.lastOrNull { evt ->
                !evt.isSystemAlert &&
                    evt.portName != "MALFORMED" &&
                    evt.fromNodeNum != 0 &&
                    (myNumInt == null || evt.fromNodeNum != myNumInt)
            }
        }
    }
}
