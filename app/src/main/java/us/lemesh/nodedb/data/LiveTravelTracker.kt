package us.lemesh.nodedb.data

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class ActiveLocationSource {
    PHONE_GNSS_STATIONARY,
    PHONE_GNSS_TRAVEL,
    RADIO_POSITION_APP,
    NONE
}

data class LocationRequestProfile(
    val minTimeMs: Long,
    val minDistanceMeters: Float,
    val highAccuracy: Boolean
) {
    companion object {
        val STATIONARY = LocationRequestProfile(
            minTimeMs = LiveTravelTracker.STATIONARY_INTERVAL_MS,
            minDistanceMeters = LiveTravelTracker.STATIONARY_MIN_DISTANCE_METERS,
            highAccuracy = false
        )
        val ACTIVE_TRAVEL = LocationRequestProfile(
            minTimeMs = LiveTravelTracker.TRAVEL_INTERVAL_MS,
            minDistanceMeters = LiveTravelTracker.TRAVEL_MIN_DISTANCE_METERS,
            highAccuracy = true
        )
        val OFF = LocationRequestProfile(
            minTimeMs = Long.MAX_VALUE,
            minDistanceMeters = Float.MAX_VALUE,
            highAccuracy = false
        )
    }
}

data class MotionAdaptiveState(
    val isActiveTravel: Boolean = false,
    val stationaryAnchorLat: Double? = null,
    val stationaryAnchorLon: Double? = null,
    val lowSpeedSinceMs: Long? = null,
    val lastFixLat: Double? = null,
    val lastFixLon: Double? = null,
    val lastBearingDeg: Float = 0f,
    val lastSpeedMps: Float = 0f,
    val lastFixAtMs: Long = 0L
)

data class LiveTravelTelemetry(
    val connectedNodeNum: Long? = null,
    val activeSource: ActiveLocationSource = ActiveLocationSource.NONE,
    val trackingMode: LocationTrackingMode = LocationTrackingMode.AUTO_MOTION,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val altitudeMeters: Double? = null,
    val bearingDeg: Float = 0f,
    val speedMps: Float = 0f,
    val horizontalAccuracyMeters: Float? = null,
    val phoneUpdatedAtMs: Long? = null,
    val radioPositionUpdatedAtMs: Long? = null,
    val isInActiveTravel: Boolean = false,
    val requestProfile: LocationRequestProfile = LocationRequestProfile.STATIONARY,
    val hasLocationPermission: Boolean = false
) {
    val hasValidPosition: Boolean
        get() {
            val lat = latitude ?: return false
            val lon = longitude ?: return false
            return lat.isFinite() && lon.isFinite() &&
                lat in -85.0..85.0 && lon in -180.0..180.0 &&
                (abs(lat) > 1e-6 || abs(lon) > 1e-6)
        }
}

/**
 * Motion-adaptive dual-source position engine running inside the application runtime alongside
 * [us.lemesh.nodedb.feature.rfplanner.bridge.MeshBleForegroundService].
 *
 * Uses zero `ACTIVITY_RECOGNITION` permission: automatically shifts between stationary low-power
 * fixes (30s / 15m) and 1 Hz high-accuracy drive-test fixes (1s / 0m) from GNSS displacement and
 * velocity, and stamps RF-colored drive-test trail breadcrumbs onto [SurveyTrailRecorder] and Room.
 */
class LiveTravelTracker(
    private val context: Context,
    private val bleRepository: MeshtasticBleRepository,
    private val prefsRepository: NotificationPrefsRepository,
    private val surveyTrailRecorder: SurveyTrailRecorder,
    private val telemetryHistoryRepository: TelemetryHistoryRepository,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
) {
    private val _telemetry = MutableStateFlow(
        LiveTravelTelemetry(
            hasLocationPermission = DeviceLocationResolver.hasAnyLocationPermission(context)
        )
    )
    val telemetry: StateFlow<LiveTravelTelemetry> = _telemetry.asStateFlow()

    private val _permissionPulse = MutableStateFlow(0L)
    private val _appActive = MutableStateFlow(false)

    private var motionState = MotionAdaptiveState()
    private var locationManager: LocationManager? = context.getSystemService(LocationManager::class.java)
    private var activeProfile: LocationRequestProfile? = null
    private var activeListener: LocationListener? = null
    private var monitorJob: Job? = null
    private val breadcrumbTracker = TravelBreadcrumbTracker()

    init {
        monitorJob = scope.launch {
            combine(
                bleRepository.uiState,
                prefsRepository.locationTrackingMode,
                _permissionPulse,
                _appActive
            ) { ble, mode, _, appActive ->
                Triple(ble.isActiveOrConnected || appActive, mode, ble.myNodeNum)
            }
                .distinctUntilChanged()
                .collect { (shouldListen, mode, myNodeNum) ->
                    val hasPerm = DeviceLocationResolver.hasAnyLocationPermission(context)
                    _telemetry.update { current ->
                        val nextProfile = resolveTargetProfile(mode, current.isInActiveTravel)
                        current.copy(
                            connectedNodeNum = myNodeNum,
                            trackingMode = mode,
                            hasLocationPermission = hasPerm,
                            requestProfile = nextProfile,
                            activeSource = resolveActiveSource(mode, current, hasPerm)
                        )
                    }
                    syncLocationListener(shouldListen = shouldListen && hasPerm && mode != LocationTrackingMode.RADIO_GPS_ONLY)
                }
        }
    }

    fun setAppForegroundActive(active: Boolean) {
        _appActive.value = active
        if (active) {
            refreshLocationPermissionState()
        }
    }

    fun refreshLocationPermissionState() {
        val granted = DeviceLocationResolver.hasAnyLocationPermission(context)
        _telemetry.update { it.copy(hasLocationPermission = granted) }
        _permissionPulse.update { it + 1L }
    }

    fun isPhoneGpsBreadcrumbModeActive(): Boolean {
        val mode = prefsRepository.locationTrackingMode.value
        return mode != LocationTrackingMode.RADIO_GPS_ONLY &&
            DeviceLocationResolver.hasAnyLocationPermission(context)
    }

    fun onRadioPositionUpdate(
        updates: List<LiveTelemetryUpdate>,
        myNodeNum: Long?,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val localPos = updates.lastOrNull { upd ->
            val isLocal = upd.isSelf == true || (myNodeNum != null && upd.nodeNum == myNodeNum)
            isLocal && TravelBreadcrumbTracker.validateNodePositionQuality(
                lat = upd.latitude,
                lon = upd.longitude,
                precisionBits = upd.precisionBits,
                satsInView = upd.satsInView,
                pdop = upd.pdop
            ) == null
        } ?: return

        val lat = localPos.latitude!!
        val lon = localPos.longitude!!
        val fixTsSec = TravelBreadcrumbTracker.normalizeFixTimestampSec(
            rawFixTimestampSec = localPos.fixTimestampSec ?: localPos.lastHeard,
            receivedAtMs = nowMs
        )
        val radioCheck = breadcrumbTracker.evaluateAndAccept(
            BreadcrumbFixCandidate(
                nodeNum = myNodeNum ?: localPos.nodeNum ?: 1L,
                latitude = lat,
                longitude = lon,
                altitudeMeters = localPos.altitude,
                fixTimestampSec = fixTsSec,
                receivedAtMs = nowMs,
                sourceType = BreadcrumbSource.NODE_RF,
                satsInView = localPos.satsInView,
                pdop = localPos.pdop,
                precisionBits = localPos.precisionBits
            )
        )
        if (radioCheck.acceptedFixes.isEmpty() &&
            radioCheck.rejectedReason != BreadcrumbRejectReason.DUPLICATE_FIX_TIMESTAMP
        ) {
            return
        }

        val alt = localPos.altitude?.toDouble()
        val mode = prefsRepository.locationTrackingMode.value
        val prevLat = _telemetry.value.latitude
        val prevLon = _telemetry.value.longitude
        val computedBearing = if (prevLat != null && prevLon != null &&
            MeshGeoUtils.haversineKm(prevLat, prevLon, lat, lon) * 1000.0 >= 2.0
        ) {
            MeshGeoUtils.bearingDegrees(prevLat, prevLon, lat, lon).toFloat()
        } else {
            _telemetry.value.bearingDeg
        }

        _telemetry.update { current ->
            val phoneFresh = current.phoneUpdatedAtMs != null &&
                (nowMs - current.phoneUpdatedAtMs) <= 10_000L &&
                current.isInActiveTravel &&
                mode != LocationTrackingMode.RADIO_GPS_ONLY
            if (phoneFresh) {
                current.copy(
                    connectedNodeNum = myNodeNum ?: current.connectedNodeNum,
                    radioPositionUpdatedAtMs = nowMs
                )
            } else {
                current.copy(
                    connectedNodeNum = myNodeNum ?: current.connectedNodeNum,
                    activeSource = if (mode == LocationTrackingMode.RADIO_GPS_ONLY || !current.isInActiveTravel) {
                        ActiveLocationSource.RADIO_POSITION_APP
                    } else {
                        current.activeSource
                    },
                    latitude = lat,
                    longitude = lon,
                    altitudeMeters = alt ?: current.altitudeMeters,
                    bearingDeg = computedBearing,
                    radioPositionUpdatedAtMs = nowMs
                )
            }
        }

        bleRepository.recordRangeTestMovementFix(lat, lon, nowMs)
        val bleState = bleRepository.uiState.value
        if (bleState.isActiveOrConnected &&
            mode == LocationTrackingMode.RADIO_GPS_ONLY &&
            radioCheck.acceptedFixes.isNotEmpty()
        ) {
            radioCheck.acceptedFixes.forEach { accepted ->
                recordBreadcrumbIfConnected(
                    lat = accepted.latitude,
                    lon = accepted.longitude,
                    altitudeMeters = accepted.altitudeMeters,
                    myNodeNum = myNodeNum,
                    nowMs = accepted.receivedAtMs,
                    fixTimestampSec = accepted.fixTimestampSec,
                    accuracyMeters = null,
                    sourceType = BreadcrumbSource.NODE_RF,
                    requireAccuracy = false
                )
            }
        }
    }

    internal fun onPhoneLocationFix(
        latitude: Double,
        longitude: Double,
        altitudeMeters: Double?,
        speedMps: Float?,
        bearingDeg: Float?,
        accuracyMeters: Float?,
        nowMs: Long = System.currentTimeMillis(),
        fixTimestampSec: Long? = null
    ) {
        if (TravelBreadcrumbTracker.validatePhoneLocationQuality(latitude, longitude, accuracyMeters) != null) {
            return
        }
        val mode = prefsRepository.locationTrackingMode.value
        if (mode == LocationTrackingMode.RADIO_GPS_ONLY) return

        val bleState = bleRepository.uiState.value
        val myNodeNum = bleState.myNodeNum
        val resolvedFixSec = TravelBreadcrumbTracker.normalizeFixTimestampSec(fixTimestampSec, nowMs)
        val phoneCheck = breadcrumbTracker.evaluateAndAccept(
            BreadcrumbFixCandidate(
                nodeNum = myNodeNum ?: 1L,
                latitude = latitude,
                longitude = longitude,
                altitudeMeters = altitudeMeters?.roundToInt(),
                fixTimestampSec = resolvedFixSec,
                receivedAtMs = nowMs,
                sourceType = BreadcrumbSource.PHONE_GPS,
                accuracyMeters = accuracyMeters
            )
        )
        if (phoneCheck.acceptedFixes.isEmpty() &&
            phoneCheck.rejectedReason != BreadcrumbRejectReason.DUPLICATE_FIX_TIMESTAMP
        ) {
            return
        }

        val nextMotion = evaluateMotionTransition(
            state = motionState,
            lat = latitude,
            lon = longitude,
            speedMps = speedMps,
            bearingDeg = bearingDeg,
            trackingMode = mode,
            nowMs = nowMs
        )
        motionState = nextMotion

        val targetProfile = resolveTargetProfile(mode, nextMotion.isActiveTravel)
        val nextSource = if (nextMotion.isActiveTravel) {
            ActiveLocationSource.PHONE_GNSS_TRAVEL
        } else {
            ActiveLocationSource.PHONE_GNSS_STATIONARY
        }

        _telemetry.update { current ->
            current.copy(
                connectedNodeNum = myNodeNum ?: current.connectedNodeNum,
                activeSource = nextSource,
                trackingMode = mode,
                latitude = latitude,
                longitude = longitude,
                altitudeMeters = altitudeMeters ?: current.altitudeMeters,
                bearingDeg = nextMotion.lastBearingDeg,
                speedMps = nextMotion.lastSpeedMps,
                horizontalAccuracyMeters = accuracyMeters,
                phoneUpdatedAtMs = nowMs,
                isInActiveTravel = nextMotion.isActiveTravel,
                requestProfile = targetProfile,
                hasLocationPermission = true
            )
        }

        if (targetProfile != activeProfile && (bleState.isActiveOrConnected || _appActive.value)) {
            syncLocationListener(shouldListen = true)
        }

        if (bleState.isActiveOrConnected && phoneCheck.acceptedFixes.isNotEmpty()) {
            bleRepository.recordRangeTestMovementFix(latitude, longitude, nowMs)
            phoneCheck.acceptedFixes.forEach { accepted ->
                recordBreadcrumbIfConnected(
                    lat = accepted.latitude,
                    lon = accepted.longitude,
                    altitudeMeters = accepted.altitudeMeters,
                    myNodeNum = myNodeNum,
                    nowMs = accepted.receivedAtMs,
                    fixTimestampSec = accepted.fixTimestampSec,
                    accuracyMeters = accepted.accuracyMeters,
                    sourceType = BreadcrumbSource.PHONE_GPS,
                    requireAccuracy = true,
                    speedMps = nextMotion.lastSpeedMps
                )
            }
        }
    }

    private fun recordBreadcrumbIfConnected(
        lat: Double,
        lon: Double,
        altitudeMeters: Int?,
        myNodeNum: Long?,
        nowMs: Long,
        fixTimestampSec: Long = TravelBreadcrumbTracker.normalizeFixTimestampSec(null, nowMs),
        accuracyMeters: Float? = null,
        sourceType: BreadcrumbSource = BreadcrumbSource.PHONE_GPS,
        requireAccuracy: Boolean = (sourceType == BreadcrumbSource.PHONE_GPS),
        speedMps: Float? = null
    ) {
        val bleState = bleRepository.uiState.value
        val localLabel = bleState.connectedDeviceName
            ?.takeIf { it.isNotBlank() }
            ?: bleState.connectedShortName?.takeIf { it.isNotBlank() }
            ?: myNodeNum?.let { MeshtasticBleParser.formatNodeId(it) }
            ?: "MY"
        val rtState = bleRepository.rangeTestState.value
        val activePdr = if (rtState.isActive) rtState.overallPdrPct else null
        val recorded = surveyTrailRecorder.recordLiveTravelFix(
            latitude = lat,
            longitude = lon,
            altitudeMeters = altitudeMeters,
            localNodeLabel = localLabel,
            packetFirehose = bleRepository.packetFirehose.value,
            myNodeNum = myNodeNum,
            nowMs = nowMs,
            requireSurveyActive = false,
            rangeTestPdrPct = activePdr,
            fixTimestampSec = fixTimestampSec,
            accuracyMeters = accuracyMeters,
            sourceType = sourceType,
            requireAccuracy = requireAccuracy,
            speedMps = speedMps
        )
        if (recorded != null) {
            val nodeNumInt = myNodeNum?.toInt()
            if (nodeNumInt != null && nodeNumInt != 0 && nodeNumInt != -1) {
                scope.launch {
                    telemetryHistoryRepository.recordDriveTestPoint(
                        nodeNum = nodeNumInt,
                        point = recorded,
                        sourceType = sourceType,
                        enforcePhoneAccuracy = requireAccuracy
                    )
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun syncLocationListener(shouldListen: Boolean) {
        val lm = locationManager ?: return
        if (!shouldListen) {
            unregisterListener(lm)
            return
        }
        val mode = prefsRepository.locationTrackingMode.value
        val targetProfile = resolveTargetProfile(mode, motionState.isActiveTravel)
        if (activeListener != null && activeProfile == targetProfile) {
            return
        }
        unregisterListener(lm)
        if (!DeviceLocationResolver.hasAnyLocationPermission(context)) return

        val allowFine = DeviceLocationResolver.hasFineLocationPermission(context)
        val candidates = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
            if (allowFine) {
                add(LocationManager.GPS_PROVIDER)
            }
            add(LocationManager.NETWORK_PROVIDER)
        }.filter { provider ->
            runCatching { lm.isProviderEnabled(provider) }.getOrDefault(false)
        }
        val provider = candidates.firstOrNull() ?: return

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                val fixSec = if (location.time > 0L) location.time / 1000L else null
                onPhoneLocationFix(
                    latitude = location.latitude,
                    longitude = location.longitude,
                    altitudeMeters = if (location.hasAltitude()) location.altitude else null,
                    speedMps = if (location.hasSpeed()) location.speed else null,
                    bearingDeg = if (location.hasBearing()) location.bearing else null,
                    accuracyMeters = if (location.hasAccuracy()) location.accuracy else null,
                    fixTimestampSec = fixSec
                )
            }

            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
            override fun onProviderEnabled(provider: String) = Unit
            override fun onProviderDisabled(provider: String) = Unit
        }

        runCatching {
            lm.requestLocationUpdates(
                provider,
                targetProfile.minTimeMs,
                targetProfile.minDistanceMeters,
                listener,
                Looper.getMainLooper()
            )
            activeListener = listener
            activeProfile = targetProfile

            // Seed immediately from recent lastKnownLocation if no phone fix has arrived yet.
            if (_telemetry.value.phoneUpdatedAtMs == null) {
                val seed = lm.getLastKnownLocation(provider)
                if (seed != null && isValidCoordinate(seed.latitude, seed.longitude)) {
                    val seedFixSec = if (seed.time > 0L) seed.time / 1000L else null
                    onPhoneLocationFix(
                        latitude = seed.latitude,
                        longitude = seed.longitude,
                        altitudeMeters = if (seed.hasAltitude()) seed.altitude else null,
                        speedMps = if (seed.hasSpeed()) seed.speed else null,
                        bearingDeg = if (seed.hasBearing()) seed.bearing else null,
                        accuracyMeters = if (seed.hasAccuracy()) seed.accuracy else null,
                        fixTimestampSec = seedFixSec
                    )
                }
            }
        }
    }

    private fun unregisterListener(lm: LocationManager) {
        activeListener?.let { listener ->
            runCatching { lm.removeUpdates(listener) }
        }
        activeListener = null
        activeProfile = null
    }

    fun stop() {
        monitorJob?.cancel()
        monitorJob = null
        locationManager?.let(::unregisterListener)
    }

    companion object {
        const val STATIONARY_INTERVAL_MS = 30_000L
        const val STATIONARY_MIN_DISTANCE_METERS = 15f
        const val TRAVEL_INTERVAL_MS = 2_000L
        const val TRAVEL_MIN_DISTANCE_METERS = 8f

        const val PROMOTION_DISPLACEMENT_METERS = 15.0
        const val PROMOTION_SPEED_MPS = 1.2f
        const val DEMOTION_SPEED_MPS = 0.5f
        const val DEMOTION_COOLDOWN_MS = 45_000L

        private const val EARTH_RADIUS_METERS = 6_371_000.0

        fun isValidCoordinate(lat: Double?, lon: Double?): Boolean {
            if (lat == null || lon == null || !lat.isFinite() || !lon.isFinite()) return false
            if (lat < -85.0 || lat > 85.0 || lon < -180.0 || lon > 180.0) return false
            return abs(lat) > 1e-6 || abs(lon) > 1e-6
        }

        fun resolveTargetProfile(
            mode: LocationTrackingMode,
            isActiveTravel: Boolean
        ): LocationRequestProfile = when (mode) {
            LocationTrackingMode.ALWAYS_1HZ -> LocationRequestProfile.ACTIVE_TRAVEL
            LocationTrackingMode.RADIO_GPS_ONLY -> LocationRequestProfile.OFF
            LocationTrackingMode.AUTO_MOTION -> if (isActiveTravel) {
                LocationRequestProfile.ACTIVE_TRAVEL
            } else {
                LocationRequestProfile.STATIONARY
            }
        }

        private fun resolveActiveSource(
            mode: LocationTrackingMode,
            telemetry: LiveTravelTelemetry,
            hasPerm: Boolean
        ): ActiveLocationSource = when {
            mode == LocationTrackingMode.RADIO_GPS_ONLY -> {
                if (telemetry.radioPositionUpdatedAtMs != null) ActiveLocationSource.RADIO_POSITION_APP
                else ActiveLocationSource.NONE
            }
            !hasPerm -> {
                if (telemetry.radioPositionUpdatedAtMs != null) ActiveLocationSource.RADIO_POSITION_APP
                else ActiveLocationSource.NONE
            }
            mode == LocationTrackingMode.ALWAYS_1HZ || telemetry.isInActiveTravel -> {
                ActiveLocationSource.PHONE_GNSS_TRAVEL
            }
            telemetry.phoneUpdatedAtMs != null -> ActiveLocationSource.PHONE_GNSS_STATIONARY
            telemetry.radioPositionUpdatedAtMs != null -> ActiveLocationSource.RADIO_POSITION_APP
            else -> ActiveLocationSource.NONE
        }

        /**
         * Pure deterministic state machine governing Stationary (30s / 15m) <-> Active Travel (1s / 0m)
         * transitions without requiring Activity Recognition.
         */
        fun evaluateMotionTransition(
            state: MotionAdaptiveState,
            lat: Double,
            lon: Double,
            speedMps: Float?,
            bearingDeg: Float?,
            trackingMode: LocationTrackingMode,
            nowMs: Long
        ): MotionAdaptiveState {
            val anchorLat = state.stationaryAnchorLat ?: lat
            val anchorLon = state.stationaryAnchorLon ?: lon
            val displacementFromAnchorM = MeshGeoUtils.haversineKm(anchorLat, anchorLon, lat, lon) * 1000.0

            val prevLat = state.lastFixLat
            val prevLon = state.lastFixLon
            val stepDistanceM = if (prevLat != null && prevLon != null) {
                MeshGeoUtils.haversineKm(prevLat, prevLon, lat, lon) * 1000.0
            } else {
                0.0
            }
            val dtSec = if (state.lastFixAtMs > 0L && nowMs > state.lastFixAtMs) {
                (nowMs - state.lastFixAtMs) / 1000.0
            } else {
                0.0
            }
            val derivedSpeedMps = if (dtSec > 0.2 && stepDistanceM > 0.0) {
                (stepDistanceM / dtSec).toFloat()
            } else {
                0f
            }
            val effectiveSpeedMps = speedMps?.takeIf { it.isFinite() && it >= 0f } ?: derivedSpeedMps

            val resolvedBearing = when {
                bearingDeg != null && bearingDeg.isFinite() && (effectiveSpeedMps >= 0.4f || stepDistanceM >= 2.0) -> {
                    ((bearingDeg % 360f) + 360f) % 360f
                }
                prevLat != null && prevLon != null && stepDistanceM >= 2.0 -> {
                    MeshGeoUtils.bearingDegrees(prevLat, prevLon, lat, lon).toFloat()
                }
                else -> state.lastBearingDeg
            }

            if (trackingMode == LocationTrackingMode.ALWAYS_1HZ) {
                return state.copy(
                    isActiveTravel = true,
                    stationaryAnchorLat = lat,
                    stationaryAnchorLon = lon,
                    lowSpeedSinceMs = null,
                    lastFixLat = lat,
                    lastFixLon = lon,
                    lastBearingDeg = resolvedBearing,
                    lastSpeedMps = effectiveSpeedMps,
                    lastFixAtMs = nowMs
                )
            }

            if (trackingMode == LocationTrackingMode.RADIO_GPS_ONLY) {
                return state.copy(
                    isActiveTravel = false,
                    stationaryAnchorLat = lat,
                    stationaryAnchorLon = lon,
                    lowSpeedSinceMs = null,
                    lastFixLat = lat,
                    lastFixLon = lon,
                    lastBearingDeg = resolvedBearing,
                    lastSpeedMps = effectiveSpeedMps,
                    lastFixAtMs = nowMs
                )
            }

            // AUTO_MOTION mode
            return if (!state.isActiveTravel) {
                val shouldPromote = displacementFromAnchorM > PROMOTION_DISPLACEMENT_METERS ||
                    effectiveSpeedMps > PROMOTION_SPEED_MPS
                if (shouldPromote) {
                    state.copy(
                        isActiveTravel = true,
                        stationaryAnchorLat = lat,
                        stationaryAnchorLon = lon,
                        lowSpeedSinceMs = null,
                        lastFixLat = lat,
                        lastFixLon = lon,
                        lastBearingDeg = resolvedBearing,
                        lastSpeedMps = effectiveSpeedMps,
                        lastFixAtMs = nowMs
                    )
                } else {
                    state.copy(
                        isActiveTravel = false,
                        stationaryAnchorLat = anchorLat,
                        stationaryAnchorLon = anchorLon,
                        lowSpeedSinceMs = null,
                        lastFixLat = lat,
                        lastFixLon = lon,
                        lastBearingDeg = resolvedBearing,
                        lastSpeedMps = effectiveSpeedMps,
                        lastFixAtMs = nowMs
                    )
                }
            } else {
                // Currently in Active Travel
                val isSlow = effectiveSpeedMps < DEMOTION_SPEED_MPS
                if (!isSlow) {
                    state.copy(
                        isActiveTravel = true,
                        stationaryAnchorLat = lat,
                        stationaryAnchorLon = lon,
                        lowSpeedSinceMs = null,
                        lastFixLat = lat,
                        lastFixLon = lon,
                        lastBearingDeg = resolvedBearing,
                        lastSpeedMps = effectiveSpeedMps,
                        lastFixAtMs = nowMs
                    )
                } else {
                    val dwellAnchorLat = state.lowSpeedSinceMs?.let { state.stationaryAnchorLat } ?: lat
                    val dwellAnchorLon = state.lowSpeedSinceMs?.let { state.stationaryAnchorLon } ?: lon
                    val dwellDisplacementM = MeshGeoUtils.haversineKm(dwellAnchorLat, dwellAnchorLon, lat, lon) * 1000.0

                    if (dwellDisplacementM >= PROMOTION_DISPLACEMENT_METERS) {
                        state.copy(
                            isActiveTravel = true,
                            stationaryAnchorLat = lat,
                            stationaryAnchorLon = lon,
                            lowSpeedSinceMs = nowMs,
                            lastFixLat = lat,
                            lastFixLon = lon,
                            lastBearingDeg = resolvedBearing,
                            lastSpeedMps = effectiveSpeedMps,
                            lastFixAtMs = nowMs
                        )
                    } else {
                        val startedSlowAt = state.lowSpeedSinceMs ?: nowMs
                        val slowElapsed = nowMs - startedSlowAt
                        if (slowElapsed >= DEMOTION_COOLDOWN_MS) {
                            state.copy(
                                isActiveTravel = false,
                                stationaryAnchorLat = lat,
                                stationaryAnchorLon = lon,
                                lowSpeedSinceMs = null,
                                lastFixLat = lat,
                                lastFixLon = lon,
                                lastBearingDeg = resolvedBearing,
                                lastSpeedMps = effectiveSpeedMps,
                                lastFixAtMs = nowMs
                            )
                        } else {
                            state.copy(
                                isActiveTravel = true,
                                stationaryAnchorLat = dwellAnchorLat,
                                stationaryAnchorLon = dwellAnchorLon,
                                lowSpeedSinceMs = startedSlowAt,
                                lastFixLat = lat,
                                lastFixLon = lon,
                                lastBearingDeg = resolvedBearing,
                                lastSpeedMps = effectiveSpeedMps,
                                lastFixAtMs = nowMs
                            )
                        }
                    }
                }
            }
        }

        /**
         * Shifts the connected local radio node's UI display coordinates using live phone GNSS
         * fixes without altering persisted Room `PlannedNodeEntity` GPS sats or hardware altitude.
         */
        fun applyLiveTravelToDisplayNodes(
            nodes: List<MeshNode>,
            telemetry: LiveTravelTelemetry
        ): List<MeshNode> {
            if (!telemetry.hasValidPosition) return nodes
            if (telemetry.trackingMode == LocationTrackingMode.RADIO_GPS_ONLY) return nodes
            val liveLat = telemetry.latitude ?: return nodes
            val liveLon = telemetry.longitude ?: return nodes
            val targetNum = telemetry.connectedNodeNum

            var modified = false
            val updated = nodes.map { node ->
                val isConnectedLocal = (targetNum != null && node.num == targetNum) || node.isSelf
                if (isConnectedLocal &&
                    (telemetry.activeSource == ActiveLocationSource.PHONE_GNSS_TRAVEL ||
                        telemetry.activeSource == ActiveLocationSource.PHONE_GNSS_STATIONARY ||
                        !node.hasValidGps)
                ) {
                    modified = true
                    node.copy(
                        latitude = liveLat,
                        longitude = liveLon
                    )
                } else {
                    node
                }
            }
            return if (modified) updated else nodes
        }

        fun destinationPoint(
            latDeg: Double,
            lonDeg: Double,
            bearingDeg: Double,
            distanceMeters: Double
        ): Pair<Double, Double> {
            if (!latDeg.isFinite() || !lonDeg.isFinite() || distanceMeters <= 0.0) {
                return latDeg to lonDeg
            }
            val angularDist = distanceMeters / EARTH_RADIUS_METERS
            val bearingRad = Math.toRadians(bearingDeg)
            val lat1 = Math.toRadians(latDeg)
            val lon1 = Math.toRadians(lonDeg)

            val sinLat1 = sin(lat1)
            val cosLat1 = cos(lat1)
            val sinAng = sin(angularDist)
            val cosAng = cos(angularDist)

            val lat2 = asin((sinLat1 * cosAng + cosLat1 * sinAng * cos(bearingRad)).coerceIn(-1.0, 1.0))
            val lon2 = lon1 + atan2(
                sin(bearingRad) * sinAng * cosLat1,
                cosAng - sinLat1 * sin(lat2)
            )
            val normalizedLon = ((Math.toDegrees(lon2) + 540.0) % 360.0) - 180.0
            return Math.toDegrees(lat2) to normalizedLon
        }
    }
}
