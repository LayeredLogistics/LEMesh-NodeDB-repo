package us.lemesh.nodedb.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import us.lemesh.nodedb.ui.BridgeUiState
import java.io.File
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

enum class KmlAltitudeMode(
    val kmlTagValue: String,
    val label: String
) {
    CLAMP_TO_GROUND("clampToGround", "Clamp to Ground"),
    ABSOLUTE("absolute", "Absolute (ASL + Mast)")
}

object BridgeKmlExporter {

    private const val KML_PADDLE_ICON_URL = "https://maps.google.com/mapfiles/kml/paddle/wht-blank.png"
    private const val KML_RELAY_PIN_URL = "https://maps.google.com/mapfiles/kml/shapes/target.png"

    private val CANDIDATE_RANK_COLORS_ARGB = listOf(
        0xFF10B981.toInt(), // #1 Emerald
        0xFF06B6D4.toInt(), // #2 Cyan
        0xFFF59E0B.toInt(), // #3 Amber
        0xFFA855F7.toInt(), // #4 Violet
        0xFF64748B.toInt()  // #5 Slate
    )

    fun rankColorArgb(rank: Int): Int {
        val index = (rank - 1).coerceIn(0, CANDIDATE_RANK_COLORS_ARGB.lastIndex)
        return CANDIDATE_RANK_COLORS_ARGB[index]
    }

    fun defaultStudyTitle(uiState: BridgeUiState): String {
        val txName = uiState.txLabel.takeIf { it.isNotBlank() && it != "Unset" } ?: "TX Site"
        val rxName = uiState.rxLabel.takeIf { it.isNotBlank() && it != "Unset" } ?: "RX Site"
        return "$txName to $rxName Bridge Study"
    }

    fun buildBridgeStudyKml(
        uiState: BridgeUiState,
        studyTitle: String = defaultStudyTitle(uiState),
        altitudeMode: KmlAltitudeMode = KmlAltitudeMode.CLAMP_TO_GROUND,
        contactConfig: OutreachContactConfig = OutreachContactConfig(),
        exportedAtIso: String = MapExportEngine.formatIsoTimestamp()
    ): String {
        val resolvedTitle = studyTitle.trim().ifBlank { defaultStudyTitle(uiState) }
        val result = uiState.currentResult
        val txLat = result?.params?.txLat ?: uiState.txLat
        val txLon = result?.params?.txLon ?: uiState.txLon
        val rxLat = result?.params?.rxLat ?: uiState.rxLat
        val rxLon = result?.params?.rxLon ?: uiState.rxLon
        val txGroundM = result?.txGroundElevationMeters ?: uiState.txGroundElevationMeters
        val rxGroundM = result?.rxGroundElevationMeters ?: uiState.rxGroundElevationMeters
        val txMastM = result?.params?.txAntennaHeightMeters ?: uiState.txAntennaHeightMeters.toDouble()
        val rxMastM = result?.params?.rxAntennaHeightMeters ?: uiState.rxAntennaHeightMeters.toDouble()
        val relayMastM = result?.params?.relayAntennaHeightMeters ?: uiState.relayAntennaHeightMeters.toDouble()
        val freqMhz = result?.params?.frequencyMhz
            ?: uiState.frequencyText.toDoubleOrNull()
            ?: LosAnalyzer.DEFAULT_LORA_US_FREQ_MHZ
        val cableLossDb = LidarViewshedEngine.DEFAULT_CABLE_LOSS_DB.toDouble()

        val sb = StringBuilder(8192)
        sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        sb.appendLine("""<kml xmlns="http://www.opengis.net/kml/2.2">""")
        sb.appendLine("  <Document>")
        sb.appendLine("    <name>${escapeXml(resolvedTitle)}</name>")
        sb.appendLine("    <open>1</open>")

        val contactLine = listOf(
            contactConfig.organizationName.takeIf { it.isNotBlank() } ?: OutreachContactConfig.DEFAULT_ORGANIZATION_NAME,
            contactConfig.contactName.takeIf { it.isNotBlank() },
            contactConfig.contactPhone.takeIf { it.isNotBlank() },
            contactConfig.contactEmail.takeIf { it.isNotBlank() },
            contactConfig.websiteUrl.takeIf { it.isNotBlank() }
        ).filterNotNull().joinToString(" • ")

        sb.appendLine(
            "    <description><![CDATA[LEMesh Horizon Bridge Study • Exported $exportedAtIso • " +
                "Frequency: ${String.format(Locale.US, "%.3f MHz", freqMhz)} • " +
                "Altitude Mode: ${escapeXml(altitudeMode.label)}<br/>" +
                "${escapeXml(contactLine)}]]></description>"
        )

        // Endpoint Styles
        appendIconStyle(sb, "style_pin_tx", 0xFFF59E0B.toInt(), 1.35, KML_PADDLE_ICON_URL)
        appendIconStyle(sb, "style_pin_rx", 0xFF06B6D4.toInt(), 1.35, KML_PADDLE_ICON_URL)

        // Direct Path Status Styles
        val directHop = result?.directBaseline ?: uiState.liveDirectHop
        val directColorArgb = when {
            directHop == null -> 0xFF64748B.toInt()
            directHop.status == ViewshedPointStatus.CLEAR && directHop.bottleneckLinkMarginDb >= 0.0 -> 0xFF10B981.toInt()
            directHop.status == ViewshedPointStatus.GRAZING || directHop.bottleneckLinkMarginDb >= -3.0 -> 0xFFF59E0B.toInt()
            else -> 0xFFEF4444.toInt()
        }
        appendLineStyle(sb, "style_direct_path", directColorArgb, 3.5)

        // Per-rank Candidate Styles (#1 - #5)
        for (rank in 1..5) {
            val rankColor = rankColorArgb(rank)
            appendIconStyle(sb, "style_relay_pin_$rank", rankColor, if (rank == 1) 1.35 else 1.15, KML_RELAY_PIN_URL)
            appendLineStyle(sb, "style_relay_hop_$rank", rankColor, if (rank == 1) 4.0 else 2.75)
        }

        // Folder 1: Endpoints (TX & RX)
        sb.appendLine("    <Folder>")
        sb.appendLine("      <name>Endpoints (TX &amp; RX)</name>")
        sb.appendLine("      <open>1</open>")
        if (txLat != null && txLon != null) {
            val txLabel = result?.params?.txLabel ?: uiState.txLabel.takeIf { it.isNotBlank() && it != "Unset" } ?: "TX Site"
            val txPower = result?.params?.txPowerDbm ?: uiState.txPowerDbm.toDouble()
            val txGain = result?.params?.txAntennaGainDbi ?: uiState.txAntennaGainDbi.toDouble()
            val txSens = result?.params?.txSensitivityDbm ?: uiState.txSensitivityDbm.toDouble()
            val txAlt = resolveAltitudeMeters(txGroundM, txMastM, altitudeMode)
            val txHtml = buildHtmlTable(
                listOf(
                    "Role" to "TX Site",
                    "Label" to txLabel,
                    "Coordinates" to String.format(Locale.US, "%.6f, %.6f", txLat, txLon),
                    "Ground ASL" to (txGroundM?.let { String.format(Locale.US, "%.1f m (%.0f ft)", it, it * 3.28084) } ?: "N/A"),
                    "Mast AGL" to String.format(Locale.US, "%.1f m (%.0f ft)", txMastM, txMastM * 3.28084),
                    "TX Power" to String.format(Locale.US, "%.1f dBm", txPower),
                    "Antenna Gain" to String.format(Locale.US, "%.1f dBi", txGain),
                    "Cable Loss" to String.format(Locale.US, "%.1f dB", cableLossDb),
                    "RX Sensitivity" to String.format(Locale.US, "%.0f dBm", txSens),
                    "Frequency" to String.format(Locale.US, "%.3f MHz", freqMhz)
                )
            )
            appendPointPlacemark(
                sb = sb,
                indent = "      ",
                name = "TX: $txLabel",
                styleId = "style_pin_tx",
                descriptionHtml = txHtml,
                extendedFields = listOf(
                    "role" to "TX",
                    "label" to txLabel,
                    "latitude" to String.format(Locale.US, "%.6f", txLat),
                    "longitude" to String.format(Locale.US, "%.6f", txLon),
                    "groundAslM" to (txGroundM?.let { String.format(Locale.US, "%.1f", it) } ?: ""),
                    "mastAglM" to String.format(Locale.US, "%.1f", txMastM),
                    "txPowerDbm" to String.format(Locale.US, "%.1f", txPower),
                    "antennaGainDbi" to String.format(Locale.US, "%.1f", txGain),
                    "cableLossDb" to String.format(Locale.US, "%.1f", cableLossDb),
                    "frequencyMhz" to String.format(Locale.US, "%.3f", freqMhz)
                ),
                lat = txLat,
                lon = txLon,
                altMeters = txAlt,
                altitudeMode = altitudeMode
            )
        }

        if (rxLat != null && rxLon != null) {
            val rxLabel = result?.params?.rxLabel ?: uiState.rxLabel.takeIf { it.isNotBlank() && it != "Unset" } ?: "RX Site"
            val rxPower = result?.params?.rxPowerDbm ?: uiState.rxPowerDbm.toDouble()
            val rxGain = result?.params?.rxAntennaGainDbi ?: uiState.rxAntennaGainDbi.toDouble()
            val rxSens = result?.params?.rxSensitivityDbm ?: uiState.rxSensitivityDbm.toDouble()
            val rxAlt = resolveAltitudeMeters(rxGroundM, rxMastM, altitudeMode)
            val rxHtml = buildHtmlTable(
                listOf(
                    "Role" to "RX Site",
                    "Label" to rxLabel,
                    "Coordinates" to String.format(Locale.US, "%.6f, %.6f", rxLat, rxLon),
                    "Ground ASL" to (rxGroundM?.let { String.format(Locale.US, "%.1f m (%.0f ft)", it, it * 3.28084) } ?: "N/A"),
                    "Mast AGL" to String.format(Locale.US, "%.1f m (%.0f ft)", rxMastM, rxMastM * 3.28084),
                    "TX Power" to String.format(Locale.US, "%.1f dBm", rxPower),
                    "Antenna Gain" to String.format(Locale.US, "%.1f dBi", rxGain),
                    "Cable Loss" to String.format(Locale.US, "%.1f dB", cableLossDb),
                    "RX Sensitivity" to String.format(Locale.US, "%.0f dBm", rxSens),
                    "Frequency" to String.format(Locale.US, "%.3f MHz", freqMhz)
                )
            )
            appendPointPlacemark(
                sb = sb,
                indent = "      ",
                name = "RX: $rxLabel",
                styleId = "style_pin_rx",
                descriptionHtml = rxHtml,
                extendedFields = listOf(
                    "role" to "RX",
                    "label" to rxLabel,
                    "latitude" to String.format(Locale.US, "%.6f", rxLat),
                    "longitude" to String.format(Locale.US, "%.6f", rxLon),
                    "groundAslM" to (rxGroundM?.let { String.format(Locale.US, "%.1f", it) } ?: ""),
                    "mastAglM" to String.format(Locale.US, "%.1f", rxMastM),
                    "txPowerDbm" to String.format(Locale.US, "%.1f", rxPower),
                    "antennaGainDbi" to String.format(Locale.US, "%.1f", rxGain),
                    "cableLossDb" to String.format(Locale.US, "%.1f", cableLossDb),
                    "frequencyMhz" to String.format(Locale.US, "%.3f", freqMhz)
                ),
                lat = rxLat,
                lon = rxLon,
                altMeters = rxAlt,
                altitudeMode = altitudeMode
            )
        }
        sb.appendLine("    </Folder>")

        // Folder 2: Direct Path (TX–RX)
        sb.appendLine("    <Folder>")
        sb.appendLine("      <name>Direct Path (TX–RX)</name>")
        sb.appendLine("      <open>1</open>")
        if (txLat != null && txLon != null && rxLat != null && rxLon != null) {
            val distKm = directHop?.distanceKm
                ?: result?.directDistanceKm
                ?: MeshGeoUtils.haversineKm(txLat, txLon, rxLat, rxLon)
            val txPower = result?.params?.txPowerDbm ?: uiState.txPowerDbm.toDouble()
            val txGain = result?.params?.txAntennaGainDbi ?: uiState.txAntennaGainDbi.toDouble()
            val rxGain = result?.params?.rxAntennaGainDbi ?: uiState.rxAntennaGainDbi.toDouble()
            val totalPathLossDb = directHop?.let {
                (txPower + txGain + rxGain - cableLossDb) - it.predictedRssiDbm
            }
            val directStatusLabel = when {
                directHop == null -> "UNSOLVED"
                directHop.status == ViewshedPointStatus.CLEAR && directHop.bottleneckLinkMarginDb >= 0.0 -> "PASS"
                directHop.status == ViewshedPointStatus.GRAZING || directHop.bottleneckLinkMarginDb >= -3.0 -> "MARGINAL"
                else -> "BLOCKED"
            }
            val directHtml = buildHtmlTable(
                listOfNotNull(
                    "Status" to directStatusLabel,
                    "Distance" to String.format(Locale.US, "%.2f km (%.2f mi)", distKm, MeshGeoUtils.kmToMiles(distKm)),
                    totalPathLossDb?.let { "Total Path Loss" to String.format(Locale.US, "%.1f dB", it) },
                    directHop?.let { "Forward Margin (TX → RX)" to String.format(Locale.US, "%+.1f dB (%.1f dBm)", it.linkMarginDb, it.predictedRssiDbm) },
                    directHop?.let { "Reverse Margin (RX → TX)" to String.format(Locale.US, "%+.1f dB (%.1f dBm)", it.reverseLinkMarginDb, it.reverseRssiDbm) },
                    directHop?.let { "Bottleneck Margin" to String.format(Locale.US, "%+.1f dB", it.bottleneckLinkMarginDb) },
                    directHop?.let { "Min F1 Clearance" to String.format(Locale.US, "%.0f%% (%.1f m)", it.minFresnelRatio * 100.0, it.worstClearanceMeters) }
                )
            )
            val txAlt = resolveAltitudeMeters(txGroundM, txMastM, altitudeMode)
            val rxAlt = resolveAltitudeMeters(rxGroundM, rxMastM, altitudeMode)
            appendLinePlacemark(
                sb = sb,
                indent = "      ",
                name = "Direct TX–RX ($directStatusLabel • ${String.format(Locale.US, "%.2f km", distKm)})",
                styleId = "style_direct_path",
                descriptionHtml = directHtml,
                extendedFields = listOfNotNull(
                    "status" to directStatusLabel,
                    "distanceKm" to String.format(Locale.US, "%.3f", distKm),
                    totalPathLossDb?.let { "pathLossDb" to String.format(Locale.US, "%.1f", it) },
                    directHop?.let { "forwardMarginDb" to String.format(Locale.US, "%.1f", it.linkMarginDb) },
                    directHop?.let { "reverseMarginDb" to String.format(Locale.US, "%.1f", it.reverseLinkMarginDb) },
                    directHop?.let { "bottleneckMarginDb" to String.format(Locale.US, "%.1f", it.bottleneckLinkMarginDb) }
                ),
                points = listOf(
                    Triple(txLat, txLon, txAlt),
                    Triple(rxLat, rxLon, rxAlt)
                ),
                altitudeMode = altitudeMode
            )
        }
        sb.appendLine("    </Folder>")

        // Folder 3: Ranked Bridge Relay Candidates (#1–#5)
        sb.appendLine("    <Folder>")
        sb.appendLine("      <name>Ranked Bridge Relay Candidates (#1–#5)</name>")
        sb.appendLine("      <open>1</open>")
        val candidates = result?.topCandidates?.take(5).orEmpty()
        if (candidates.isNotEmpty() && txLat != null && txLon != null && rxLat != null && rxLon != null) {
            val txAlt = resolveAltitudeMeters(txGroundM, txMastM, altitudeMode)
            val rxAlt = resolveAltitudeMeters(rxGroundM, rxMastM, altitudeMode)
            candidates.forEach { cand ->
                val rank = cand.rank.coerceIn(1, 5)
                val relayAlt = resolveAltitudeMeters(cand.groundElevationMeters, relayMastM, altitudeMode)
                val pinName = String.format(Locale.US, "Bridge #%d (%+.1f dB)", cand.rank, cand.worstLinkMarginDb)
                val pinHtml = buildHtmlTable(
                    listOf(
                        "Rank" to "#${cand.rank}",
                        "Tier" to cand.tier.name,
                        "Coordinates" to String.format(Locale.US, "%.6f, %.6f", cand.latitude, cand.longitude),
                        "Ground ASL" to String.format(Locale.US, "%.1f m (%.0f ft)", cand.groundElevationMeters, cand.groundElevationMeters * 3.28084),
                        "Relay Mast AGL" to String.format(Locale.US, "%.1f m (%.0f ft)", relayMastM, relayMastM * 3.28084),
                        "TX → Relay Margin" to String.format(Locale.US, "%+.1f dB (Rev %+.1f dB)", cand.txHop.linkMarginDb, cand.txHop.reverseLinkMarginDb),
                        "Relay → RX Margin" to String.format(Locale.US, "%+.1f dB (Rev %+.1f dB)", cand.rxHop.linkMarginDb, cand.rxHop.reverseLinkMarginDb),
                        "Bottleneck Margin" to String.format(Locale.US, "%+.1f dB", cand.worstLinkMarginDb),
                        "Min F1 Clearance" to String.format(Locale.US, "%.0f%%", cand.minFresnelRatio * 100.0),
                        "Mutual Overlap" to cand.inViewshedOverlap.toString()
                    )
                )
                appendPointPlacemark(
                    sb = sb,
                    indent = "      ",
                    name = pinName,
                    styleId = "style_relay_pin_$rank",
                    descriptionHtml = pinHtml,
                    extendedFields = listOf(
                        "rank" to cand.rank.toString(),
                        "tier" to cand.tier.name,
                        "groundAslM" to String.format(Locale.US, "%.1f", cand.groundElevationMeters),
                        "relayMastAglM" to String.format(Locale.US, "%.1f", relayMastM),
                        "txHopMarginDb" to String.format(Locale.US, "%.1f", cand.txHop.bottleneckLinkMarginDb),
                        "rxHopMarginDb" to String.format(Locale.US, "%.1f", cand.rxHop.bottleneckLinkMarginDb),
                        "bottleneckMarginDb" to String.format(Locale.US, "%.1f", cand.worstLinkMarginDb),
                        "minFresnelPct" to String.format(Locale.US, "%.0f", cand.minFresnelRatio * 100.0)
                    ),
                    lat = cand.latitude,
                    lon = cand.longitude,
                    altMeters = relayAlt,
                    altitudeMode = altitudeMode
                )

                val twoHopDistKm = cand.txHop.distanceKm + cand.rxHop.distanceKm
                val pathName = String.format(
                    Locale.US,
                    "Two-Hop Path #%d: TX → Relay → RX (%.2f km • %+.1f dB)",
                    cand.rank,
                    twoHopDistKm,
                    cand.worstLinkMarginDb
                )
                val pathHtml = buildHtmlTable(
                    listOf(
                        "Candidate" to "Bridge #${cand.rank}",
                        "Total Distance" to String.format(Locale.US, "%.2f km (%.2f + %.2f km)", twoHopDistKm, cand.txHop.distanceKm, cand.rxHop.distanceKm),
                        "TX ↔ Relay Bottleneck" to String.format(Locale.US, "%+.1f dB (%.0f%% F1)", cand.txHop.bottleneckLinkMarginDb, cand.txHop.minFresnelRatio * 100.0),
                        "Relay ↔ RX Bottleneck" to String.format(Locale.US, "%+.1f dB (%.0f%% F1)", cand.rxHop.bottleneckLinkMarginDb, cand.rxHop.minFresnelRatio * 100.0),
                        "2-Way Bottleneck Margin" to String.format(Locale.US, "%+.1f dB", cand.worstLinkMarginDb)
                    )
                )
                appendLinePlacemark(
                    sb = sb,
                    indent = "      ",
                    name = pathName,
                    styleId = "style_relay_hop_$rank",
                    descriptionHtml = pathHtml,
                    extendedFields = listOf(
                        "rank" to cand.rank.toString(),
                        "totalDistanceKm" to String.format(Locale.US, "%.3f", twoHopDistKm),
                        "txHopDistanceKm" to String.format(Locale.US, "%.3f", cand.txHop.distanceKm),
                        "rxHopDistanceKm" to String.format(Locale.US, "%.3f", cand.rxHop.distanceKm),
                        "bottleneckMarginDb" to String.format(Locale.US, "%.1f", cand.worstLinkMarginDb)
                    ),
                    points = listOf(
                        Triple(txLat, txLon, txAlt),
                        Triple(cand.latitude, cand.longitude, relayAlt),
                        Triple(rxLat, rxLon, rxAlt)
                    ),
                    altitudeMode = altitudeMode
                )
            }
        }
        sb.appendLine("    </Folder>")

        sb.appendLine("  </Document>")
        sb.appendLine("</kml>")
        return sb.toString()
    }

    fun suggestedKmlFilename(
        studyTitle: String,
        epochMs: Long = System.currentTimeMillis()
    ): String {
        val safe = studyTitle.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(32)
            .ifBlank { "bridge_study" }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(epochMs))
        return "lemesh_bridge_${safe}_$stamp.kml"
    }

    suspend fun shareKmlFile(
        context: Context,
        uiState: BridgeUiState,
        studyTitle: String,
        altitudeMode: KmlAltitudeMode = KmlAltitudeMode.CLAMP_TO_GROUND,
        contactConfig: OutreachContactConfig = OutreachContactConfig()
    ): Result<Unit> {
        val fileName = suggestedKmlFilename(studyTitle)
        val bytes = withContext(Dispatchers.Default) {
            buildBridgeStudyKml(
                uiState = uiState,
                studyTitle = studyTitle,
                altitudeMode = altitudeMode,
                contactConfig = contactConfig
            ).toByteArray(StandardCharsets.UTF_8)
        }
        val uri = MapExportEngine.writeShareCacheFile(context, fileName, bytes)
            .getOrElse { return Result.failure(it) }
        return runCatching {
            MapExportEngine.launchShareChooser(
                context = context,
                uri = uri,
                mimeType = MapExportFormat.KML.mimeType,
                title = "Share Bridge Study (KML)"
            )
        }
    }

    suspend fun saveKmlToDownloads(
        context: Context,
        uiState: BridgeUiState,
        studyTitle: String,
        altitudeMode: KmlAltitudeMode = KmlAltitudeMode.CLAMP_TO_GROUND,
        contactConfig: OutreachContactConfig = OutreachContactConfig()
    ): Result<Uri> {
        val fileName = suggestedKmlFilename(studyTitle)
        val bytes = withContext(Dispatchers.Default) {
            buildBridgeStudyKml(
                uiState = uiState,
                studyTitle = studyTitle,
                altitudeMode = altitudeMode,
                contactConfig = contactConfig
            ).toByteArray(StandardCharsets.UTF_8)
        }
        return withContext(Dispatchers.IO) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                        put(MediaStore.Downloads.MIME_TYPE, MapExportFormat.KML.mimeType)
                        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    val itemUri = resolver.insert(collection, values)
                        ?: error("Unable to create MediaStore download entry")
                    try {
                        resolver.openOutputStream(itemUri)?.use { out ->
                            out.write(bytes)
                            out.flush()
                        } ?: error("Unable to open KML output stream")
                        values.clear()
                        values.put(MediaStore.Downloads.IS_PENDING, 0)
                        resolver.update(itemUri, values, null, null)
                        itemUri
                    } catch (t: Throwable) {
                        resolver.delete(itemUri, null, null)
                        throw t
                    }
                } else {
                    val baseDownloads = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                        ?: context.filesDir
                    val outDir = File(baseDownloads, "LEMeshHorizon").apply { mkdirs() }
                    val outFile = File(outDir, fileName)
                    outFile.outputStream().use { out ->
                        out.write(bytes)
                        out.flush()
                    }
                    Uri.fromFile(outFile)
                }
            }
        }
    }

    private fun resolveAltitudeMeters(
        groundElevationMeters: Double?,
        mastHeightMeters: Double,
        altitudeMode: KmlAltitudeMode
    ): Double = when (altitudeMode) {
        KmlAltitudeMode.CLAMP_TO_GROUND -> 0.0
        KmlAltitudeMode.ABSOLUTE -> (groundElevationMeters ?: 0.0) + mastHeightMeters
    }

    private fun appendIconStyle(
        sb: StringBuilder,
        styleId: String,
        argb: Int,
        scale: Double,
        iconHref: String
    ) {
        val kmlColor = MapKmlExportBuilder.argbToKmlColor(argb)
        sb.appendLine("    <Style id=\"$styleId\">")
        sb.appendLine("      <IconStyle>")
        sb.appendLine("        <color>$kmlColor</color>")
        sb.appendLine(String.format(Locale.US, "        <scale>%.2f</scale>", scale))
        sb.appendLine("        <Icon><href>${escapeXml(iconHref)}</href></Icon>")
        sb.appendLine("      </IconStyle>")
        sb.appendLine("      <LabelStyle><scale>0.9</scale></LabelStyle>")
        sb.appendLine("    </Style>")
    }

    private fun appendLineStyle(sb: StringBuilder, styleId: String, argb: Int, width: Double) {
        val kmlColor = MapKmlExportBuilder.argbToKmlColor(argb)
        sb.appendLine("    <Style id=\"$styleId\">")
        sb.appendLine("      <LineStyle>")
        sb.appendLine("        <color>$kmlColor</color>")
        sb.appendLine(String.format(Locale.US, "        <width>%.1f</width>", width))
        sb.appendLine("      </LineStyle>")
        sb.appendLine("    </Style>")
    }

    private fun appendPointPlacemark(
        sb: StringBuilder,
        indent: String,
        name: String,
        styleId: String,
        descriptionHtml: String,
        extendedFields: List<Pair<String, String>>,
        lat: Double,
        lon: Double,
        altMeters: Double,
        altitudeMode: KmlAltitudeMode
    ) {
        sb.appendLine("$indent<Placemark>")
        sb.appendLine("$indent  <name>${escapeXml(name)}</name>")
        sb.appendLine("$indent  <styleUrl>#$styleId</styleUrl>")
        sb.appendLine("$indent  <description><![CDATA[$descriptionHtml]]></description>")
        appendExtendedData(sb, "$indent  ", extendedFields)
        sb.appendLine("$indent  <Point>")
        sb.appendLine("$indent    <altitudeMode>${altitudeMode.kmlTagValue}</altitudeMode>")
        sb.appendLine(String.format(Locale.US, "$indent    <coordinates>%.6f,%.6f,%.1f</coordinates>", lon, lat, altMeters))
        sb.appendLine("$indent  </Point>")
        sb.appendLine("$indent</Placemark>")
    }

    private fun appendLinePlacemark(
        sb: StringBuilder,
        indent: String,
        name: String,
        styleId: String,
        descriptionHtml: String,
        extendedFields: List<Pair<String, String>>,
        points: List<Triple<Double, Double, Double>>,
        altitudeMode: KmlAltitudeMode
    ) {
        sb.appendLine("$indent<Placemark>")
        sb.appendLine("$indent  <name>${escapeXml(name)}</name>")
        sb.appendLine("$indent  <styleUrl>#$styleId</styleUrl>")
        sb.appendLine("$indent  <description><![CDATA[$descriptionHtml]]></description>")
        appendExtendedData(sb, "$indent  ", extendedFields)
        sb.appendLine("$indent  <LineString>")
        sb.appendLine("$indent    <tessellate>1</tessellate>")
        sb.appendLine("$indent    <altitudeMode>${altitudeMode.kmlTagValue}</altitudeMode>")
        val coordText = points.joinToString(" ") { (la, lo, alt) ->
            String.format(Locale.US, "%.6f,%.6f,%.1f", lo, la, alt)
        }
        sb.appendLine("$indent    <coordinates>$coordText</coordinates>")
        sb.appendLine("$indent  </LineString>")
        sb.appendLine("$indent</Placemark>")
    }

    private fun appendExtendedData(
        sb: StringBuilder,
        indent: String,
        fields: List<Pair<String, String>>
    ) {
        if (fields.isEmpty()) return
        sb.appendLine("$indent<ExtendedData>")
        fields.forEach { (k, v) ->
            sb.appendLine("$indent  <Data name=\"${escapeXml(k)}\"><value>${escapeXml(v)}</value></Data>")
        }
        sb.appendLine("$indent</ExtendedData>")
    }

    private fun buildHtmlTable(rows: List<Pair<String, String>>): String {
        return buildString {
            append("<table border=\"1\" cellpadding=\"4\" cellspacing=\"0\" style=\"border-collapse:collapse;font-family:sans-serif;font-size:12px;\">")
            rows.forEach { (label, value) ->
                append("<tr><td><b>${escapeXml(label)}</b></td><td>${escapeXml(value)}</td></tr>")
            }
            append("</table>")
        }
    }

    private fun escapeXml(input: String): String {
        return buildString(input.length + 12) {
            for (ch in input) {
                when (ch) {
                    '&' -> append("&amp;")
                    '<' -> append("&lt;")
                    '>' -> append("&gt;")
                    '"' -> append("&quot;")
                    '\'' -> append("&apos;")
                    else -> append(ch)
                }
            }
        }
    }
}
