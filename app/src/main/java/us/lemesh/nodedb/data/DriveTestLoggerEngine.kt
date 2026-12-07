package us.lemesh.nodedb.data

import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class DriveTestPingInterval(val label: String, val intervalMs: Long?) {
    PASSIVE("Passive Listen", null),
    EVERY_30S("Every 30s", 30_000L),
    EVERY_60S("Every 60s", 60_000L)
}

data class DriveTestLiveMetrics(
    val loggedPoints: Int = 0,
    val distanceMiles: Double = 0.0,
    val distanceKm: Double = 0.0,
    val lastRxSnrDb: Double? = null,
    val lastRxRssiDbm: Int? = null,
    val lastRxFromLabel: String? = null,
    val lastRxAgeSeconds: Long? = null,
    val bestSnrDb: Double? = null,
    val worstSnrDb: Double? = null
)

object DriveTestLoggerEngine {
    private val isoUtcFormatter = DateTimeFormatter.ISO_INSTANT.withZone(ZoneOffset.UTC)
    private const val MPS_TO_MPH = 2.23693629f

    fun filterMatchingRemotePackets(
        packetFirehose: List<LivePacketEvent>,
        myNodeNum: Long?,
        targetNodeNum: Long?
    ): List<LivePacketEvent> {
        val myNumInt = myNodeNum?.toInt()
        val targetInt = targetNodeNum?.toInt()
        return packetFirehose.filter { evt ->
            !evt.isSystemAlert &&
                evt.portName != "MALFORMED" &&
                evt.fromNodeNum != 0 &&
                (myNumInt == null || evt.fromNodeNum != myNumInt) &&
                (targetInt == null || evt.fromNodeNum == targetInt)
        }
    }

    fun computeMetrics(
        points: List<SurveyTrailPoint>,
        packetFirehose: List<LivePacketEvent>,
        myNodeNum: Long?,
        targetNodeNum: Long?,
        nowMs: Long = System.currentTimeMillis()
    ): DriveTestLiveMetrics {
        val matchingPackets = filterMatchingRemotePackets(
            packetFirehose = packetFirehose,
            myNodeNum = myNodeNum,
            targetNodeNum = targetNodeNum
        )
        val lastSignalPkt = matchingPackets.lastOrNull { it.rxSnr != null || it.rxRssi != null }
            ?: matchingPackets.lastOrNull()

        val pointSnrs = points.mapNotNull { pt ->
            val targetMatch = targetNodeNum == null || pt.fromNodeName == null ||
                matchingPackets.any { it.fromDisplayName == pt.fromNodeName }
            if (targetMatch) pt.snrDb?.takeIf { it.isFinite() } else null
        }
        val packetSnrs = matchingPackets.mapNotNull { it.rxSnr?.toDouble()?.takeIf { s -> s.isFinite() } }
        val combinedSnrs = if (pointSnrs.isNotEmpty()) pointSnrs else packetSnrs

        val lastRxAgeSec = lastSignalPkt?.let { ((nowMs - it.timestampMs).coerceAtLeast(0L)) / 1000L }

        return DriveTestLiveMetrics(
            loggedPoints = points.size,
            distanceMiles = SurveyTrailRecorder.computeDistanceMiles(points),
            distanceKm = SurveyTrailRecorder.computeDistanceKm(points),
            lastRxSnrDb = lastSignalPkt?.rxSnr?.toDouble(),
            lastRxRssiDbm = lastSignalPkt?.rxRssi,
            lastRxFromLabel = lastSignalPkt?.fromDisplayName?.takeIf { it.isNotBlank() },
            lastRxAgeSeconds = lastRxAgeSec,
            bestSnrDb = combinedSnrs.maxOrNull(),
            worstSnrDb = combinedSnrs.minOrNull()
        )
    }

    fun buildCsv(
        points: List<SurveyTrailPoint>,
        targetLabel: String = "Any Direct Node"
    ): String = buildString {
        appendLine("timestamp,lat,lon,alt_m,speed_mph,target_node,snr_db,rssi_dbm,hops")
        points.forEach { pt ->
            val tsIso = isoUtcFormatter.format(Instant.ofEpochMilli(pt.timestampMs))
            val latStr = String.format(Locale.US, "%.6f", pt.latitude)
            val lonStr = String.format(Locale.US, "%.6f", pt.longitude)
            val altStr = pt.altitudeMeters?.toString().orEmpty()
            val speedMphStr = pt.speedMps
                ?.takeIf { it.isFinite() && it >= 0f }
                ?.let { String.format(Locale.US, "%.1f", it * MPS_TO_MPH) }
                .orEmpty()
            val resolvedTarget = escapeCsv(pt.fromNodeName?.takeIf { it.isNotBlank() } ?: targetLabel)
            val snrStr = pt.snrDb?.takeIf { it.isFinite() }?.let { String.format(Locale.US, "%.1f", it) }.orEmpty()
            val rssiStr = pt.rssiDbm?.toString().orEmpty()
            val hopsStr = pt.hopsUsed?.toString().orEmpty()
            appendLine(
                listOf(
                    tsIso,
                    latStr,
                    lonStr,
                    altStr,
                    speedMphStr,
                    resolvedTarget,
                    snrStr,
                    rssiStr,
                    hopsStr
                ).joinToString(",")
            )
        }
    }

    private fun escapeCsv(raw: String): String {
        val clean = raw.replace("\"", "\"\"")
        return if (clean.contains(',') || clean.contains('"') || clean.contains('\n')) {
            "\"$clean\""
        } else {
            clean
        }
    }
}
