package us.lemesh.nodedb.ui

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.TextPaint
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import androidx.core.graphics.createBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.MapTileIndex
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.BrandingRuntime
import us.lemesh.nodedb.data.ConnectedRadioRfProfile
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.MeshtasticBleParser
import us.lemesh.nodedb.data.TracerouteRecordEntity
import us.lemesh.nodedb.ui.theme.AccentPreset
import us.lemesh.nodedb.ui.theme.darkAccentColor
import us.lemesh.nodedb.ui.theme.lightAccentColor
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan
import kotlin.random.Random

/**
 * Offscreen 1080 × 1350 px (4:5) High-Contrast Instrument-Panel PNG report card renderer,
 * raster basemap tile snapshotter (with 5-second timeout fallback to dark tactical coordinate grid),
 * MediaStore gallery saver (`Pictures/LEMesh`), and FileProvider share sheet launcher.
 */
object TracerouteCardPngExporter {

    const val CARD_WIDTH_PX = 1080
    const val CARD_HEIGHT_PX = 1350
    const val MAP_WELL_HEIGHT_PX = 460
    const val MAP_SNAPSHOT_TIMEOUT_MS = 5_000L
    const val PRIVACY_JITTER_MAX_DEG = 0.015

    // High-Contrast Instrument-Panel Palette
    const val COLOR_OUTER_CANVAS = 0xFF070B10.toInt()
    const val COLOR_MAIN_CARD = 0xFF151E29.toInt()
    const val COLOR_WELL_SURFACE = 0xFF0D141D.toInt()
    const val COLOR_MAP_GRID_BG = 0xFF090E14.toInt()
    const val COLOR_MAP_GRID_LINE = 0xFF16212E.toInt()
    const val COLOR_CARD_BORDER = 0xFF334458.toInt()
    const val COLOR_WELL_BORDER = 0xFF263547.toInt()
    const val COLOR_TEXT_PRIMARY = 0xFFFFFFFF.toInt()
    const val COLOR_TEXT_SECONDARY = 0xFFD8E2EE.toInt()
    const val COLOR_CYAN = 0xFF00E5FF.toInt()
    const val COLOR_EMERALD = 0xFF00E676.toInt()
    const val COLOR_AMBER = 0xFFFFB300.toInt()
    const val COLOR_CORAL = 0xFFFF3D5A.toInt()

    private const val TILE_SIZE_PX = 256
    private const val MAP_PADDING_PX = 64f

    internal data class ExportCardPalette(
        val isLight: Boolean,
        val outerCanvas: Int,
        val mainCard: Int,
        val wellSurface: Int,
        val mapGridBg: Int,
        val mapGridLine: Int,
        val cardBorder: Int,
        val wellBorder: Int,
        val textPrimary: Int,
        val textSecondary: Int,
        val accent: Int,
        val onAccent: Int,
        val snrStrong: Int,
        val snrMarginal: Int,
        val snrWeak: Int,
        val pillScrim: Int,
        val rfPillBg: Int,
        val scaleBg: Int,
        val glazeColor: Int,
        val haloColor: Int,
        val bannerAccent: Int
    )

    internal fun resolveExportPalette(
        isLightCard: Boolean,
        accentPreset: AccentPreset = AccentPreset.CYAN
    ): ExportCardPalette {
        val bannerAccentArgb = accentPreset.darkAccentColor().toArgb()
        return if (isLightCard) {
            ExportCardPalette(
                isLight = true,
                outerCanvas = 0xFFF1F5F9.toInt(),
                mainCard = 0xFFFFFFFF.toInt(),
                wellSurface = 0xFFE2E8F0.toInt(),
                mapGridBg = 0xFFE2E8F0.toInt(),
                mapGridLine = 0xFFCBD5E1.toInt(),
                cardBorder = 0xFFCBD5E1.toInt(),
                wellBorder = 0xFF94A3B8.toInt(),
                textPrimary = 0xFF0F172A.toInt(),
                textSecondary = 0xFF475569.toInt(),
                accent = accentPreset.lightAccentColor().toArgb(),
                onAccent = 0xFFFFFFFF.toInt(),
                snrStrong = 0xFF15803D.toInt(),
                snrMarginal = 0xFFB45309.toInt(),
                snrWeak = 0xFFDC2626.toInt(),
                pillScrim = 0xF2F8FAFC.toInt(),
                rfPillBg = 0xE60D141D.toInt(),
                scaleBg = 0xEBE2E8F0.toInt(),
                glazeColor = 0x18FFFFFF,
                haloColor = 0xCCFFFFFF.toInt(),
                bannerAccent = bannerAccentArgb
            )
        } else {
            ExportCardPalette(
                isLight = false,
                outerCanvas = COLOR_OUTER_CANVAS,
                mainCard = COLOR_MAIN_CARD,
                wellSurface = COLOR_WELL_SURFACE,
                mapGridBg = COLOR_MAP_GRID_BG,
                mapGridLine = COLOR_MAP_GRID_LINE,
                cardBorder = COLOR_CARD_BORDER,
                wellBorder = COLOR_WELL_BORDER,
                textPrimary = COLOR_TEXT_PRIMARY,
                textSecondary = COLOR_TEXT_SECONDARY,
                accent = bannerAccentArgb,
                onAccent = COLOR_OUTER_CANVAS,
                snrStrong = COLOR_EMERALD,
                snrMarginal = COLOR_AMBER,
                snrWeak = COLOR_CORAL,
                pillScrim = 0xEB070B10.toInt(),
                rfPillBg = 0xE60D141D.toInt(),
                scaleBg = 0xE0070B10.toInt(),
                glazeColor = 0x33070B10,
                haloColor = 0xCC070B10.toInt(),
                bannerAccent = bannerAccentArgb
            )
        }
    }

    internal data class ExportMapStop(
        val nodeNum: Int,
        val shortName: String,
        val lat: Double,
        val lon: Double,
        val stopNumber: Int,
        val isOrigin: Boolean,
        val isTarget: Boolean
    )

    internal data class ExportMapSegment(
        val fromLat: Double,
        val fromLon: Double,
        val toLat: Double,
        val toLon: Double,
        val fromNodeNum: Int,
        val toNodeNum: Int,
        val snrDb: Float?,
        val isReturnLeg: Boolean,
        val isBridged: Boolean = false
    )

    internal data class WebMercatorViewport(
        val zoom: Int,
        val centerWorldX: Double,
        val centerWorldY: Double,
        val widthPx: Int,
        val heightPx: Int
    ) {
        fun pixelForLatLng(lat: Double, lon: Double): Pair<Float, Float> {
            val worldX = lonToWorldX(lon, zoom)
            val worldY = latToWorldY(lat, zoom)
            val px = (widthPx * 0.5 + (worldX - centerWorldX)).toFloat()
            val py = (heightPx * 0.5 + (worldY - centerWorldY)).toFloat()
            return px to py
        }
    }

    internal data class BasemapSnapshotResult(
        val bitmap: Bitmap?,
        val usedLiveTiles: Boolean
    )

    /**
     * Injectable tile fetcher seam for unit testing & offline resilience.
     */
    internal var tileBitmapFetcher: (String) -> Bitmap? = ::downloadTileBitmap
        set(value) {
            field = value
            hasCustomTileFetcher = true
        }

    @Volatile
    internal var hasCustomTileFetcher: Boolean = false
        private set

    fun suggestedFilename(targetShortName: String, epochMs: Long = System.currentTimeMillis()): String {
        val cleanShort = targetShortName
            .replace(Regex("[^A-Za-z0-9]+"), "")
            .take(12)
            .ifBlank { "NODE" }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(epochMs))
        return "LEMesh_Trace_${cleanShort}_$stamp.png"
    }

    fun formatReportTimestamp(epochMs: Long): String {
        return SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(epochMs))
    }

    fun formatRfProfilePill(profile: ConnectedRadioRfProfile): String {
        val freq = ConnectedRadioRfProfile.formatFrequencyMhz(profile.frequencyMhz)
        return "${profile.regionCode} $freq MHz • ${profile.modemPresetLabel}"
    }

    fun generatePrivacyJitterPair(random: Random = Random.Default): Pair<Double, Double> {
        val dLat = (random.nextDouble() * 2.0 - 1.0) * PRIVACY_JITTER_MAX_DEG
        val dLon = (random.nextDouble() * 2.0 - 1.0) * PRIVACY_JITTER_MAX_DEG
        return dLat to dLon
    }

    /**
     * Renders the complete 1080 × 1350 px branded traceroute report card bitmap.
     * Attempts to load raster basemap tiles matching [mapStyle] within a 5-second timeout,
     * falling back seamlessly to the dark tactical coordinate grid if offline or unavailable.
     */
    suspend fun renderReportCardBitmap(
        context: Context,
        record: TracerouteRecordEntity,
        allNodes: List<MeshNode>,
        selfNode: MeshNode? = null,
        rfProfile: ConnectedRadioRfProfile = ConnectedRadioRfProfile.DEFAULT,
        mapStyle: MapBaseStyle = MapBaseStyle.DARK_TACTICAL,
        hideCoordinates: Boolean = false,
        jitterLatDeg: Double = if (hideCoordinates) generatePrivacyJitterPair().first else 0.0,
        jitterLonDeg: Double = if (hideCoordinates) generatePrivacyJitterPair().second else 0.0,
        enableLiveBasemapTiles: Boolean = true,
        fallbackOriginGps: Pair<Double, Double>? = null,
        connectedRadioNodeNum: Long? = null,
        isLightCard: Boolean = false,
        accentPreset: AccentPreset = AccentPreset.CYAN
    ): Bitmap {
        val exportPalette = resolveExportPalette(isLightCard = isLightCard, accentPreset = accentPreset)
        val decoded = record.toDecodedTraceroute()
        val breakdown = resolveTraceroutePopupHops(
            record = record,
            decoded = decoded,
            allNodes = allNodes,
            selfNode = selfNode,
            fallbackOriginGps = fallbackOriginGps,
            connectedRadioNodeNum = connectedRadioNodeNum
        )
        val stops = extractMapStops(breakdown.allMiniMapHops)
        val segments = extractMapSegments(breakdown.allMiniMapHops)
        val mapInnerWidth = CARD_WIDTH_PX - 96 // card margin 24*2 + stripe 8 + inner pad 20*2
        val mapInnerHeight = MAP_WELL_HEIGHT_PX

        val effectiveJitterLat = if (hideCoordinates) jitterLatDeg.coerceIn(-PRIVACY_JITTER_MAX_DEG, PRIVACY_JITTER_MAX_DEG) else 0.0
        val effectiveJitterLon = if (hideCoordinates) jitterLonDeg.coerceIn(-PRIVACY_JITTER_MAX_DEG, PRIVACY_JITTER_MAX_DEG) else 0.0

        val viewport = if (stops.size >= 2) {
            computeFittedViewport(
                stops = stops,
                widthPx = mapInnerWidth,
                heightPx = mapInnerHeight,
                paddingPx = MAP_PADDING_PX,
                centerJitterLat = effectiveJitterLat,
                centerJitterLon = effectiveJitterLon
            )
        } else {
            null
        }

        val basemapSnapshot = if (enableLiveBasemapTiles && viewport != null) {
            withTimeoutOrNull(MAP_SNAPSHOT_TIMEOUT_MS) {
                fetchBasemapSnapshot(
                    viewport = viewport,
                    mapStyle = mapStyle,
                    gridBgColor = exportPalette.mapGridBg
                )
            } ?: BasemapSnapshotResult(bitmap = null, usedLiveTiles = false)
        } else {
            BasemapSnapshotResult(bitmap = null, usedLiveTiles = false)
        }

        return withContext(Dispatchers.Default) {
            try {
                composeCardBitmapInternal(
                    context = context,
                    record = record,
                    breakdown = breakdown,
                    allNodes = allNodes,
                    selfNode = selfNode,
                    rfProfile = rfProfile,
                    mapStyle = mapStyle,
                    hideCoordinates = hideCoordinates,
                    stops = stops,
                    segments = segments,
                    viewport = viewport,
                    basemapSnapshot = basemapSnapshot,
                    palette = exportPalette
                )
            } finally {
                basemapSnapshot.bitmap?.let { bmp ->
                    if (!bmp.isRecycled) bmp.recycle()
                }
            }
        }
    }

    /**
     * Synchronous render entrypoint (grid basemap only) useful for fast previews or deterministic JVM tests.
     */
    fun renderReportCardBitmapSync(
        context: Context,
        record: TracerouteRecordEntity,
        allNodes: List<MeshNode>,
        selfNode: MeshNode? = null,
        rfProfile: ConnectedRadioRfProfile = ConnectedRadioRfProfile.DEFAULT,
        mapStyle: MapBaseStyle = MapBaseStyle.DARK_TACTICAL,
        hideCoordinates: Boolean = false,
        jitterLatDeg: Double = 0.0,
        jitterLonDeg: Double = 0.0,
        preloadedBasemap: Bitmap? = null,
        fallbackOriginGps: Pair<Double, Double>? = null,
        connectedRadioNodeNum: Long? = null,
        isLightCard: Boolean = false,
        accentPreset: AccentPreset = AccentPreset.CYAN
    ): Bitmap {
        val exportPalette = resolveExportPalette(isLightCard = isLightCard, accentPreset = accentPreset)
        val decoded = record.toDecodedTraceroute()
        val breakdown = resolveTraceroutePopupHops(
            record = record,
            decoded = decoded,
            allNodes = allNodes,
            selfNode = selfNode,
            fallbackOriginGps = fallbackOriginGps,
            connectedRadioNodeNum = connectedRadioNodeNum
        )
        val stops = extractMapStops(breakdown.allMiniMapHops)
        val segments = extractMapSegments(breakdown.allMiniMapHops)
        val mapInnerWidth = CARD_WIDTH_PX - 96
        val effectiveJitterLat = if (hideCoordinates) jitterLatDeg.coerceIn(-PRIVACY_JITTER_MAX_DEG, PRIVACY_JITTER_MAX_DEG) else 0.0
        val effectiveJitterLon = if (hideCoordinates) jitterLonDeg.coerceIn(-PRIVACY_JITTER_MAX_DEG, PRIVACY_JITTER_MAX_DEG) else 0.0
        val viewport = if (stops.size >= 2) {
            computeFittedViewport(
                stops = stops,
                widthPx = mapInnerWidth,
                heightPx = MAP_WELL_HEIGHT_PX,
                paddingPx = MAP_PADDING_PX,
                centerJitterLat = effectiveJitterLat,
                centerJitterLon = effectiveJitterLon
            )
        } else {
            null
        }
        return composeCardBitmapInternal(
            context = context,
            record = record,
            breakdown = breakdown,
            allNodes = allNodes,
            selfNode = selfNode,
            rfProfile = rfProfile,
            mapStyle = mapStyle,
            hideCoordinates = hideCoordinates,
            stops = stops,
            segments = segments,
            viewport = viewport,
            basemapSnapshot = BasemapSnapshotResult(
                bitmap = preloadedBasemap,
                usedLiveTiles = preloadedBasemap != null
            ),
            palette = exportPalette
        )
    }

    private fun composeCardBitmapInternal(
        context: Context,
        record: TracerouteRecordEntity,
        breakdown: TraceroutePopupBreakdown,
        allNodes: List<MeshNode>,
        selfNode: MeshNode?,
        rfProfile: ConnectedRadioRfProfile,
        mapStyle: MapBaseStyle,
        hideCoordinates: Boolean,
        stops: List<ExportMapStop>,
        segments: List<ExportMapSegment>,
        viewport: WebMercatorViewport?,
        basemapSnapshot: BasemapSnapshotResult,
        palette: ExportCardPalette
    ): Bitmap {
        val bitmap = createBitmap(CARD_WIDTH_PX, CARD_HEIGHT_PX, Bitmap.Config.ARGB_8888)
        var bannerBmp: Bitmap? = null
        try {
            bitmap.eraseColor(palette.outerCanvas)
            val canvas = Canvas(bitmap)
            canvas.drawColor(palette.outerCanvas)

            val isCompleteRoundTrip = breakdown.isCompleteRoundTrip
            val statusColor = if (isCompleteRoundTrip) palette.snrStrong else palette.snrMarginal
            val bannerStatusColor = if (isCompleteRoundTrip) COLOR_EMERALD else COLOR_AMBER

            val outerMargin = 24f
            val cardRect = RectF(
                outerMargin,
                outerMargin,
                CARD_WIDTH_PX - outerMargin,
                CARD_HEIGHT_PX - outerMargin
            )
            val cardRadius = 20f
            val stripeWidth = 8f

            // Main card fill
            val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.mainCard }
            canvas.drawRoundRect(cardRect, cardRadius, cardRadius, cardBgPaint)

            // Clip everything inside main card for flush header banner and 8px left semantic status stripe
            val cardClipPath = Path().apply {
                addRoundRect(cardRect, cardRadius, cardRadius, Path.Direction.CW)
            }
            canvas.save()
            canvas.clipPath(cardClipPath)

            val contentLeft = cardRect.left + stripeWidth + 20f
            val contentRight = cardRect.right - 20f
            val contentWidth = contentRight - contentLeft

            // 1. Branded Header Banner (176 px tall)
            val bannerHeight = 176f
            val bannerRect = RectF(cardRect.left + stripeWidth, cardRect.top, cardRect.right, cardRect.top + bannerHeight)

            bannerBmp = runCatching {
                val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
                BitmapFactory.decodeResource(context.resources, R.drawable.lemesh_banner, opts)
            }.getOrNull()

            if (bannerBmp != null && !bannerBmp.isRecycled) {
                val srcRatio = bannerBmp.width.toFloat() / bannerBmp.height.toFloat().coerceAtLeast(1f)
                val dstRatio = bannerRect.width() / bannerRect.height().coerceAtLeast(1f)
                val srcRect = if (srcRatio > dstRatio) {
                    val targetW = (bannerBmp.height * dstRatio).roundToInt().coerceAtLeast(1)
                    val left = ((bannerBmp.width - targetW) / 2).coerceAtLeast(0)
                    Rect(left, 0, left + targetW, bannerBmp.height)
                } else {
                    val targetH = (bannerBmp.width / dstRatio).roundToInt().coerceAtLeast(1)
                    val top = ((bannerBmp.height - targetH) / 2).coerceAtLeast(0)
                    Rect(0, top, bannerBmp.width, top + targetH)
                }
                canvas.drawBitmap(bannerBmp, srcRect, bannerRect, Paint(Paint.FILTER_BITMAP_FLAG))
            } else {
                canvas.drawRect(bannerRect, Paint().apply { color = 0xFF0F2B46.toInt() })
            }

            // Dark gradient scrim so overlay text remains ultra-crisp
            val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    bannerRect.left,
                    bannerRect.top,
                    bannerRect.left,
                    bannerRect.bottom,
                    intArrayOf(0xBF070B10.toInt(), 0xD9070B10.toInt(), 0xF5070B10.toInt()),
                    floatArrayOf(0f, 0.52f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(bannerRect, scrimPaint)

            // Header Title & Branding
            val headerTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_TEXT_PRIMARY
                textSize = 27f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                letterSpacing = 0.05f
            }
            val headerDomainPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.bannerAccent
                textSize = 20f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            }
            val headerTimestampPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_TEXT_SECONDARY
                textSize = 19f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            }
            canvas.drawText(
                "LAKE EFFECT MESH • TRACEROUTE REPORT",
                contentLeft,
                bannerRect.top + 52f,
                headerTitlePaint
            )

            val domainText = BrandingRuntime.snapshot.attributionLine().ifBlank { "Mesh Horizon" }
            val tsText = "  •  ${formatReportTimestamp(record.timestampMs)}"
            val subY = bannerRect.top + 88f
            canvas.drawText(domainText, contentLeft, subY, headerDomainPaint)
            val domainW = headerDomainPaint.measureText(domainText)
            canvas.drawText(tsText, contentLeft + domainW, subY, headerTimestampPaint)

            // Status Badge + Active RF Profile Pill on lower row of header
            val statusLabel = if (isCompleteRoundTrip) "COMPLETE ROUND-TRIP" else "PARTIAL / ONE-WAY"
            val pillTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 18f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            }
            val pillTop = bannerRect.top + 112f
            val pillHeight = 40f

            // Left pill: status
            pillTextPaint.color = bannerStatusColor
            val statusW = pillTextPaint.measureText(statusLabel) + 28f
            val statusPillRect = RectF(contentLeft, pillTop, contentLeft + statusW, pillTop + pillHeight)
            drawPillBadge(
                canvas = canvas,
                rect = statusPillRect,
                fillColor = applyColorAlpha(bannerStatusColor, 0.18f),
                borderColor = bannerStatusColor,
                label = statusLabel,
                textPaint = pillTextPaint
            )

            // Right pill: active RF profile
            val rfPillText = formatRfProfilePill(rfProfile)
            pillTextPaint.color = COLOR_TEXT_PRIMARY
            val maxRfW = (contentRight - statusPillRect.right - 14f).coerceAtLeast(180f)
            val ellipsizedRf = ellipsize(rfPillText, pillTextPaint, maxRfW - 28f)
            val rfW = pillTextPaint.measureText(ellipsizedRf) + 28f
            val rfPillRect = RectF(contentRight - rfW, pillTop, contentRight, pillTop + pillHeight)
            drawPillBadge(
                canvas = canvas,
                rect = rfPillRect,
                fillColor = palette.rfPillBg,
                borderColor = palette.bannerAccent,
                label = ellipsizedRf,
                textPaint = pillTextPaint
            )

            // Header accent rule
            canvas.drawRect(
                bannerRect.left,
                bannerRect.bottom - 3f,
                bannerRect.right,
                bannerRect.bottom,
                Paint().apply { color = statusColor }
            )

            var cursorY = bannerRect.bottom + 18f

            // 2. Endpoint Strip (Origin -> Target)
            val decoded = record.toDecodedTraceroute()
            val originHop = breakdown.outboundHops.firstOrNull()
            val originNum = originHop?.nodeNum ?: record.requesterNodeNum
            val originShort = originHop?.shortName?.ifBlank { null }
                ?: formatTracerouteNodeShortName(originNum, allNodes, selfNode)
            val targetNum = record.targetNodeNum
            val targetUnsigned = MeshtasticBleParser.unsignedNodeNum(targetNum)
            val targetHex = MeshtasticBleParser.formatNodeId(targetUnsigned)
            val targetNode = allNodes.firstOrNull {
                (targetUnsigned > 0L && it.num == targetUnsigned) || it.id.equals(targetHex, ignoreCase = true)
            }
            val targetShort = record.targetShortName.ifBlank {
                targetNode?.displayShortName ?: targetHex.takeLast(4)
            }.take(4)
            val targetLong = record.targetNodeName.ifBlank {
                targetNode?.displayLongName ?: targetHex
            }

            val endpointHeight = 68f
            val endpointRect = RectF(contentLeft, cursorY, contentRight, cursorY + endpointHeight)
            drawRecessedWell(canvas, endpointRect, palette = palette, radius = 12f)

            val endpointBadgePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 20f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            }
            val originBadgeText = originShort.take(4)
            endpointBadgePaint.color = palette.accent
            val originBadgeW = endpointBadgePaint.measureText(originBadgeText) + 24f
            val originBadgeRect = RectF(
                endpointRect.left + 16f,
                endpointRect.top + 14f,
                endpointRect.left + 16f + originBadgeW,
                endpointRect.bottom - 14f
            )
            drawPillBadge(
                canvas = canvas,
                rect = originBadgeRect,
                fillColor = applyColorAlpha(palette.accent, 0.16f),
                borderColor = palette.accent,
                label = originBadgeText,
                textPaint = endpointBadgePaint
            )

            val arrowPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.textSecondary
                textSize = 26f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val arrowX = originBadgeRect.right + 14f
            canvas.drawText("→", arrowX, endpointRect.centerY() + 9f, arrowPaint)

            endpointBadgePaint.color = statusColor
            val targetBadgeW = endpointBadgePaint.measureText(targetShort) + 24f
            val targetBadgeRect = RectF(
                arrowX + 38f,
                endpointRect.top + 14f,
                arrowX + 38f + targetBadgeW,
                endpointRect.bottom - 14f
            )
            drawPillBadge(
                canvas = canvas,
                rect = targetBadgeRect,
                fillColor = applyColorAlpha(statusColor, 0.16f),
                borderColor = statusColor,
                label = targetShort,
                textPaint = endpointBadgePaint
            )

            val hexPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.textSecondary
                textSize = 19f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            }
            val hexW = hexPaint.measureText(targetHex)
            canvas.drawText(
                targetHex,
                endpointRect.right - 16f - hexW,
                endpointRect.centerY() + 7f,
                hexPaint
            )

            val targetNamePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.textPrimary
                textSize = 24f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val availTargetNameW = (endpointRect.right - 28f - hexW - (targetBadgeRect.right + 14f)).coerceAtLeast(80f)
            canvas.drawText(
                ellipsize(targetLong, targetNamePaint, availTargetNameW),
                targetBadgeRect.right + 14f,
                endpointRect.centerY() + 8f,
                targetNamePaint
            )

            cursorY = endpointRect.bottom + 14f

            // 3. 3-Metric Summary Strip
            val fwdCount = decoded?.forwardHops?.size ?: 0
            val retCount = decoded?.returnHops?.size ?: 0
            val hopsValue = "$fwdCount Out • $retCount Back"
            val rttValue = if (isCompleteRoundTrip && record.roundTripMs != null) {
                "${NumberFormat.getIntegerInstance(Locale.US).format(record.roundTripMs)} ms"
            } else if (!isCompleteRoundTrip) {
                "Partial / One-Way"
            } else {
                "--"
            }
            val weakestSnr = breakdown.weakestSnrDb
            val weakestValue = weakestSnr?.let { String.format(Locale.US, "%+.1f dB", it) } ?: "--"
            val weakestColor = if (weakestSnr != null) snrArgb(weakestSnr, palette) else palette.textSecondary

            val metricGap = 14f
            val metricW = (contentWidth - metricGap * 2f) / 3f
            val metricH = 92f
            drawMetricWellBox(
                canvas = canvas,
                rect = RectF(contentLeft, cursorY, contentLeft + metricW, cursorY + metricH),
                label = "HOPS",
                value = hopsValue,
                valueColor = palette.textPrimary,
                palette = palette
            )
            drawMetricWellBox(
                canvas = canvas,
                rect = RectF(contentLeft + metricW + metricGap, cursorY, contentLeft + metricW * 2f + metricGap, cursorY + metricH),
                label = "ROUND-TRIP",
                value = rttValue,
                valueColor = if (isCompleteRoundTrip) palette.accent else palette.snrMarginal,
                palette = palette
            )
            drawMetricWellBox(
                canvas = canvas,
                rect = RectF(contentLeft + (metricW + metricGap) * 2f, cursorY, contentRight, cursorY + metricH),
                label = "WEAKEST LINK",
                value = weakestValue,
                valueColor = weakestColor,
                palette = palette
            )

            cursorY += metricH + 16f

            // 4. Route Map Well (460 px tall)
            val mapRect = RectF(contentLeft, cursorY, contentRight, cursorY + MAP_WELL_HEIGHT_PX)
            drawRouteMapWell(
                canvas = canvas,
                mapRect = mapRect,
                stops = stops,
                segments = segments,
                viewport = viewport,
                basemapSnapshot = basemapSnapshot,
                mapStyle = mapStyle,
                isCompleteRoundTrip = isCompleteRoundTrip,
                palette = palette
            )

            cursorY = mapRect.bottom + 16f

            // 5. Outbound & Return Hop-by-Hop SNR Table
            val footerHeight = 46f
            val tableBottom = cardRect.bottom - footerHeight - 10f
            val tableRect = RectF(contentLeft, cursorY, contentRight, tableBottom)
            drawHopTableWell(
                canvas = canvas,
                tableRect = tableRect,
                record = record,
                breakdown = breakdown,
                hideCoordinates = hideCoordinates,
                palette = palette
            )

            // 6. Footer Attribution
            val footerY = cardRect.bottom - 20f
            val footerLeftPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.textSecondary
                textSize = 19f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val footerRightPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.accent
                textSize = 18f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            }
            canvas.drawText(
                "Generated by ${BrandingRuntime.attributionOrAppName()}",
                contentLeft,
                footerY,
                footerLeftPaint
            )
            val privacyTag = if (hideCoordinates) "COORDS HIDDEN" else "VERIFIED TRACE"
            val tagW = footerRightPaint.measureText(privacyTag)
            canvas.drawText(privacyTag, contentRight - tagW, footerY, footerRightPaint)

            // 8 px left semantic status stripe
            canvas.drawRect(
                cardRect.left,
                cardRect.top,
                cardRect.left + stripeWidth,
                cardRect.bottom,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = statusColor }
            )

            canvas.restore()

            // Crisp 3 px main card outer border
            val cardBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.cardBorder
                style = Paint.Style.STROKE
                strokeWidth = 3f
            }
            canvas.drawRoundRect(cardRect, cardRadius, cardRadius, cardBorderPaint)

            return bitmap
        } catch (t: Throwable) {
            if (!bitmap.isRecycled) bitmap.recycle()
            throw t
        } finally {
            bannerBmp?.let { if (!it.isRecycled) it.recycle() }
        }
    }

    private fun drawRecessedWell(
        canvas: Canvas,
        rect: RectF,
        palette: ExportCardPalette,
        radius: Float = 12f
    ) {
        canvas.drawRoundRect(
            rect,
            radius,
            radius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.wellSurface }
        )
        canvas.drawRoundRect(
            rect,
            radius,
            radius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.wellBorder
                style = Paint.Style.STROKE
                strokeWidth = 2f
            }
        )
    }

    private fun drawMetricWellBox(
        canvas: Canvas,
        rect: RectF,
        label: String,
        value: String,
        valueColor: Int,
        palette: ExportCardPalette
    ) {
        drawRecessedWell(canvas, rect, palette = palette, radius = 12f)
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textSecondary
            textSize = 18f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            letterSpacing = 0.06f
        }
        val valuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = valueColor
            textSize = 26f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        canvas.drawText(label, rect.left + 16f, rect.top + 32f, labelPaint)
        val fittedValue = ellipsize(value, valuePaint, rect.width() - 32f)
        canvas.drawText(fittedValue, rect.left + 16f, rect.top + 70f, valuePaint)
    }

    private fun drawRouteMapWell(
        canvas: Canvas,
        mapRect: RectF,
        stops: List<ExportMapStop>,
        segments: List<ExportMapSegment>,
        viewport: WebMercatorViewport?,
        basemapSnapshot: BasemapSnapshotResult,
        mapStyle: MapBaseStyle,
        isCompleteRoundTrip: Boolean,
        palette: ExportCardPalette
    ) {
        val radius = 14f
        val clipPath = Path().apply {
            addRoundRect(mapRect, radius, radius, Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(clipPath)

        // Base background
        canvas.drawRect(mapRect, Paint().apply { color = palette.mapGridBg })

        val bmp = basemapSnapshot.bitmap
        if (basemapSnapshot.usedLiveTiles && bmp != null && !bmp.isRecycled) {
            canvas.drawBitmap(bmp, null, mapRect, Paint(Paint.FILTER_BITMAP_FLAG))
            canvas.drawRect(mapRect, Paint().apply { color = palette.glazeColor })
        } else {
            val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.mapGridLine
                strokeWidth = 2f
            }
            val cols = 6
            val rows = 4
            for (i in 1 until cols) {
                val x = mapRect.left + mapRect.width() * (i.toFloat() / cols)
                canvas.drawLine(x, mapRect.top, x, mapRect.bottom, gridPaint)
            }
            for (j in 1 until rows) {
                val y = mapRect.top + mapRect.height() * (j.toFloat() / rows)
                canvas.drawLine(mapRect.left, y, mapRect.right, y, gridPaint)
            }
        }

        if (stops.size >= 2 && viewport != null) {
            fun project(lat: Double, lon: Double): Pair<Float, Float> {
                val (localX, localY) = viewport.pixelForLatLng(lat, lon)
                val clampedX = (mapRect.left + localX).coerceIn(mapRect.left + 26f, mapRect.right - 26f)
                val clampedY = (mapRect.top + localY).coerceIn(mapRect.top + 26f, mapRect.bottom - 26f)
                return clampedX to clampedY
            }

            fun pairKey(a: Int, b: Int): Pair<Long, Long> {
                val ua = MeshtasticBleParser.unsignedNodeNum(a)
                val ub = MeshtasticBleParser.unsignedNodeNum(b)
                return if (ua <= ub) ua to ub else ub to ua
            }

            val outboundSegments = segments.filter { !it.isReturnLeg }
            val returnSegments = segments.filter { it.isReturnLeg }
            val outboundPairs = outboundSegments.map { pairKey(it.fromNodeNum, it.toNodeNum) }.toSet()
            val returnPairs = returnSegments.map { pairKey(it.fromNodeNum, it.toNodeNum) }.toSet()

            fun drawSegment(seg: ExportMapSegment, overlapsOpposite: Boolean, offsetSign: Float) {
                val (x1, y1) = project(seg.fromLat, seg.fromLon)
                val (x2, y2) = project(seg.toLat, seg.toLon)
                val dx = x2 - x1
                val dy = y2 - y1
                val len = hypot(dx, dy)
                if (len < 6f) return

                val offsetPx = if (overlapsOpposite) 10f * offsetSign else 0f
                val nx = -dy / len
                val ny = dx / len
                val sx = x1 + nx * offsetPx
                val sy = y1 + ny * offsetPx
                val ex = x2 + nx * offsetPx
                val ey = y2 + ny * offsetPx
                val segColor = snrArgb(seg.snrDb, palette)

                val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = palette.haloColor
                    style = Paint.Style.STROKE
                    strokeWidth = if (seg.isReturnLeg) 9f else 10f
                    strokeCap = Paint.Cap.ROUND
                }
                canvas.drawLine(sx, sy, ex, ey, haloPaint)

                val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = segColor
                    style = Paint.Style.STROKE
                    strokeWidth = if (seg.isReturnLeg) 5.5f else 6.5f
                    strokeCap = Paint.Cap.ROUND
                    when {
                        seg.isBridged -> pathEffect = DashPathEffect(floatArrayOf(22f, 12f), 0f)
                        seg.isReturnLeg -> pathEffect = DashPathEffect(floatArrayOf(16f, 11f), 0f)
                    }
                }
                canvas.drawLine(sx, sy, ex, ey, linePaint)

                drawArrowHead(canvas, sx, sy, ex, ey, t = 0.64f, sizePx = 15f, color = segColor)

                val snrLabel = when {
                    seg.isBridged && seg.snrDb == null -> "BRIDGE"
                    seg.snrDb != null -> String.format(Locale.US, "%+.1f dB", seg.snrDb)
                    else -> "? dB"
                }
                val midX = (sx + ex) * 0.5f + nx * (if (overlapsOpposite) 24f * offsetSign else 0f)
                val midY = (sy + ey) * 0.5f + ny * (if (overlapsOpposite) 24f * offsetSign else -22f)
                drawFloatingMapPill(
                    canvas = canvas,
                    label = snrLabel,
                    centerX = midX,
                    centerY = midY,
                    textColor = segColor,
                    borderColor = segColor,
                    fillColor = palette.pillScrim,
                    bounds = mapRect,
                    textSizePx = 19f
                )
            }

            outboundSegments.forEach { seg ->
                val overlaps = pairKey(seg.fromNodeNum, seg.toNodeNum) in returnPairs
                drawSegment(seg, overlapsOpposite = overlaps, offsetSign = -1f)
            }
            returnSegments.forEach { seg ->
                val overlaps = pairKey(seg.fromNodeNum, seg.toNodeNum) in outboundPairs
                drawSegment(seg, overlapsOpposite = overlaps, offsetSign = 1f)
            }

            // Numbered waypoint markers + 4-character callsign pills
            val nodeRadius = 21f
            stops.forEach { stop ->
                val (cx, cy) = project(stop.lat, stop.lon)
                val accent = when {
                    stop.isOrigin -> palette.accent
                    stop.isTarget -> if (isCompleteRoundTrip) palette.snrStrong else palette.snrMarginal
                    else -> palette.textSecondary
                }
                val fill = if (stop.isOrigin || stop.isTarget) accent else palette.mainCard
                val numTextColor = if (stop.isOrigin || stop.isTarget) palette.onAccent else palette.textPrimary

                canvas.drawCircle(cx, cy, nodeRadius + 4f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.outerCanvas })
                canvas.drawCircle(cx, cy, nodeRadius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fill })
                canvas.drawCircle(
                    cx,
                    cy,
                    nodeRadius,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = accent
                        style = Paint.Style.STROKE
                        strokeWidth = 3f
                    }
                )

                val numPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = numTextColor
                    textSize = 21f
                    typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
                val numText = stop.stopNumber.toString()
                val textBounds = Rect()
                numPaint.getTextBounds(numText, 0, numText.length, textBounds)
                canvas.drawText(numText, cx, cy + textBounds.height() * 0.5f, numPaint)

                val placeAbove = cy > mapRect.top + mapRect.height() * 0.36f
                val labelY = if (placeAbove) cy - nodeRadius - 20f else cy + nodeRadius + 20f
                drawFloatingMapPill(
                    canvas = canvas,
                    label = stop.shortName,
                    centerX = cx,
                    centerY = labelY,
                    textColor = palette.textPrimary,
                    borderColor = accent,
                    fillColor = palette.pillScrim,
                    bounds = mapRect,
                    textSizePx = 19f
                )
            }

            drawMapScaleBar(canvas, mapRect, viewport, stops, palette)
        } else {
            val badgePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.textSecondary
                textSize = 20f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val msg = "RF Path Verified • GPS Coordinates Unavailable for Map Projection"
            val fitted = ellipsize(msg, badgePaint, mapRect.width() - 80f)
            val badgeW = badgePaint.measureText(fitted) + 44f
            val badgeRect = RectF(
                mapRect.centerX() - badgeW * 0.5f,
                mapRect.centerY() - 28f,
                mapRect.centerX() + badgeW * 0.5f,
                mapRect.centerY() + 28f
            )
            drawPillBadge(
                canvas = canvas,
                rect = badgeRect,
                fillColor = palette.pillScrim,
                borderColor = palette.snrMarginal,
                label = fitted,
                textPaint = badgePaint
            )
        }

        // Map style tag (bottom-right)
        val styleTag = if (basemapSnapshot.usedLiveTiles) {
            "MAP • ${mapStyle.badgeCode}"
        } else {
            if (palette.isLight) "DAYLIGHT GRID" else "TACTICAL GRID"
        }
        val tagPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textSecondary
            textSize = 16f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val tagW = tagPaint.measureText(styleTag) + 22f
        val tagRect = RectF(
            mapRect.right - 14f - tagW,
            mapRect.bottom - 42f,
            mapRect.right - 14f,
            mapRect.bottom - 12f
        )
        drawPillBadge(
            canvas = canvas,
            rect = tagRect,
            fillColor = palette.pillScrim,
            borderColor = palette.wellBorder,
            label = styleTag,
            textPaint = tagPaint
        )

        canvas.restore()

        // Outer map well border
        canvas.drawRoundRect(
            mapRect,
            radius,
            radius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.wellBorder
                style = Paint.Style.STROKE
                strokeWidth = 2f
            }
        )
    }

    private fun drawMapScaleBar(
        canvas: Canvas,
        mapRect: RectF,
        viewport: WebMercatorViewport,
        stops: List<ExportMapStop>,
        palette: ExportCardPalette
    ) {
        val midLat = stops.map { it.lat }.average()
        val metersPerPx = (156_543.03392 * cos(Math.toRadians(midLat))) / 2.0.pow(viewport.zoom.toDouble())
        val targetPx = 150.0
        val desiredMeters = metersPerPx * targetPx
        val candidates = doubleArrayOf(
            50.0, 100.0, 250.0, 500.0, 1000.0, 2000.0,
            5000.0, 10000.0, 20000.0, 50000.0, 100000.0, 200000.0
        )
        val chosenMeters = candidates.minByOrNull { abs(it - desiredMeters) } ?: 1000.0
        val barPx = (chosenMeters / metersPerPx.coerceAtLeast(0.5)).toFloat().coerceIn(72f, 220f)
        val label = if (chosenMeters >= 1000.0) {
            val km = chosenMeters / 1000.0
            val mi = km * 0.621371
            String.format(Locale.US, "%.0f km • %.1f mi", km, mi)
        } else {
            val mi = (chosenMeters / 1000.0) * 0.621371
            String.format(Locale.US, "%.0f m • %.2f mi", chosenMeters, mi)
        }

        val scalePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textPrimary
            textSize = 17f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val boxW = max(barPx, scalePaint.measureText(label)) + 24f
        val boxRect = RectF(
            mapRect.left + 14f,
            mapRect.bottom - 58f,
            mapRect.left + 14f + boxW,
            mapRect.bottom - 12f
        )
        canvas.drawRoundRect(
            boxRect,
            8f,
            8f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.scaleBg }
        )
        canvas.drawText(label, boxRect.left + 12f, boxRect.top + 22f, scalePaint)

        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textPrimary
            strokeWidth = 3f
            strokeCap = Paint.Cap.ROUND
        }
        val lineY = boxRect.bottom - 11f
        val lineX = boxRect.left + 12f
        canvas.drawLine(lineX, lineY, lineX + barPx, lineY, linePaint)
        canvas.drawLine(lineX, lineY - 7f, lineX, lineY + 2f, linePaint)
        canvas.drawLine(lineX + barPx, lineY - 7f, lineX + barPx, lineY + 2f, linePaint)
    }

    private fun drawHopTableWell(
        canvas: Canvas,
        tableRect: RectF,
        record: TracerouteRecordEntity,
        breakdown: TraceroutePopupBreakdown,
        hideCoordinates: Boolean,
        palette: ExportCardPalette
    ) {
        drawRecessedWell(canvas, tableRect, palette = palette, radius = 14f)

        val padH = 18f
        val padV = 16f
        val hasReturn = breakdown.returnHops.isNotEmpty()
        val footerReserve = 36f
        val contentTop = tableRect.top + padV
        val contentBottom = tableRect.bottom - footerReserve

        if (hasReturn) {
            val midX = tableRect.centerX()
            val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.wellBorder
                strokeWidth = 2f
            }
            canvas.drawLine(midX, contentTop, midX, contentBottom - 6f, dividerPaint)

            drawHopColumn(
                canvas = canvas,
                title = "OUTBOUND PATH",
                titleColor = palette.accent,
                hops = breakdown.outboundHops,
                left = tableRect.left + padH,
                top = contentTop,
                right = midX - 14f,
                bottom = contentBottom,
                palette = palette
            )
            drawHopColumn(
                canvas = canvas,
                title = "RETURN PATH",
                titleColor = palette.snrStrong,
                hops = breakdown.returnHops,
                left = midX + 14f,
                top = contentTop,
                right = tableRect.right - padH,
                bottom = contentBottom,
                palette = palette
            )
        } else {
            drawHopColumn(
                canvas = canvas,
                title = "OUTBOUND PATH",
                titleColor = palette.accent,
                hops = breakdown.outboundHops,
                left = tableRect.left + padH,
                top = contentTop,
                right = tableRect.right - padH,
                bottom = contentBottom,
                palette = palette
            )
            if (!record.isComplete && breakdown.outboundHops.size <= 2) {
                val notePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = palette.snrMarginal
                    textSize = 18f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                }
                val noteY = (contentTop + 140f).coerceAtMost(contentBottom - 10f)
                canvas.drawText(
                    "No complete reply received within timeout window.",
                    tableRect.left + padH,
                    noteY,
                    notePaint
                )
            }
        }

        // Coordinate footer inside table well (hidden when hideCoordinates == true)
        val coordFooterPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textSecondary
            textSize = 16f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
        val footerDividerY = tableRect.bottom - footerReserve
        canvas.drawLine(
            tableRect.left + padH,
            footerDividerY,
            tableRect.right - padH,
            footerDividerY,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.wellBorder
                strokeWidth = 1.5f
            }
        )
        val coordFooterText = if (hideCoordinates) {
            "Coordinates hidden for public share (±0.015° map privacy jitter applied)"
        } else {
            val originGps = breakdown.outboundHops.firstOrNull { it.hasValidGps }
            val targetGps = breakdown.outboundHops.lastOrNull { it.hasValidGps }
            buildList {
                if (originGps != null) {
                    add(String.format(Locale.US, "ORIGIN %.5f, %.5f", originGps.latitude!!, originGps.longitude!!))
                }
                if (targetGps != null && targetGps.nodeNum != originGps?.nodeNum) {
                    add(String.format(Locale.US, "TARGET %.5f, %.5f", targetGps.latitude!!, targetGps.longitude!!))
                }
            }.joinToString("   •   ").ifBlank { "GPS coordinates unavailable for endpoints" }
        }
        canvas.drawText(
            ellipsize(coordFooterText, coordFooterPaint, tableRect.width() - padH * 2f),
            tableRect.left + padH,
            tableRect.bottom - 11f,
            coordFooterPaint
        )
    }

    private fun drawHopColumn(
        canvas: Canvas,
        title: String,
        titleColor: Int,
        hops: List<ResolvedTraceHop>,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        palette: ExportCardPalette
    ) {
        val headerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = titleColor
            textSize = 18f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            letterSpacing = 0.06f
        }
        canvas.drawText(title, left, top + 20f, headerPaint)

        val startY = top + 34f
        val availH = (bottom - startY - 6f).coerceAtLeast(40f)
        val rowHeight = 38f
        val maxRows = max(1, (availH / rowHeight).toInt())
        val displayedHops = hops.take(maxRows)

        val numPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textSecondary
            textSize = 17f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val callsignPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 16f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val namePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textPrimary
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val snrPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 16f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }

        displayedHops.forEachIndexed { idx, hop ->
            val rowTop = startY + idx * rowHeight
            val rowCenterY = rowTop + rowHeight * 0.5f

            canvas.drawText("${idx + 1}.", left, rowCenterY + 6f, numPaint)

            val badgeAccent = when {
                hop.isOrigin -> palette.accent
                hop.isTarget -> palette.snrStrong
                else -> titleColor
            }
            callsignPaint.color = badgeAccent
            val csLeft = left + 28f
            val csWidth = 68f
            val csRect = RectF(csLeft, rowTop + 4f, csLeft + csWidth, rowTop + rowHeight - 6f)
            drawPillBadge(
                canvas = canvas,
                rect = csRect,
                fillColor = applyColorAlpha(badgeAccent, 0.14f),
                borderColor = applyColorAlpha(badgeAccent, 0.65f),
                label = hop.shortName.take(4),
                textPaint = callsignPaint
            )

            val snrLabel: String
            val snrColor: Int
            when {
                idx == 0 -> {
                    snrLabel = if (hop.isTarget) "TARGET" else "ORIGIN"
                    snrColor = badgeAccent
                }
                hop.snrDb != null -> {
                    snrLabel = String.format(Locale.US, "%+.1f dB", hop.snrDb)
                    snrColor = snrArgb(hop.snrDb, palette)
                }
                else -> {
                    snrLabel = "? dB"
                    snrColor = palette.textSecondary
                }
            }
            snrPaint.color = snrColor
            val snrW = (snrPaint.measureText(snrLabel) + 18f).coerceAtLeast(82f)
            val snrRect = RectF(right - snrW, rowTop + 4f, right, rowTop + rowHeight - 6f)
            drawPillBadge(
                canvas = canvas,
                rect = snrRect,
                fillColor = applyColorAlpha(snrColor, 0.14f),
                borderColor = applyColorAlpha(snrColor, 0.65f),
                label = snrLabel,
                textPaint = snrPaint
            )

            val nameLeft = csRect.right + 10f
            val nameMaxW = (snrRect.left - nameLeft - 8f).coerceAtLeast(40f)
            canvas.drawText(
                ellipsize(hop.longName, namePaint, nameMaxW),
                nameLeft,
                rowCenterY + 6f,
                namePaint
            )
        }
    }

    private fun drawPillBadge(
        canvas: Canvas,
        rect: RectF,
        fillColor: Int,
        borderColor: Int,
        label: String,
        textPaint: TextPaint
    ) {
        val radius = 8f
        canvas.drawRoundRect(rect, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fillColor })
        canvas.drawRoundRect(
            rect,
            radius,
            radius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = borderColor
                style = Paint.Style.STROKE
                strokeWidth = 1.8f
            }
        )
        val textW = textPaint.measureText(label)
        val fm = textPaint.fontMetrics
        val baselineY = rect.centerY() - (fm.ascent + fm.descent) * 0.5f
        canvas.drawText(label, rect.centerX() - textW * 0.5f, baselineY, textPaint)
    }

    private fun drawFloatingMapPill(
        canvas: Canvas,
        label: String,
        centerX: Float,
        centerY: Float,
        textColor: Int,
        borderColor: Int,
        fillColor: Int,
        bounds: RectF,
        textSizePx: Float
    ) {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            textSize = textSizePx
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val padH = 11f
        val padV = 6f
        val textW = paint.measureText(label)
        val fm = paint.fontMetrics
        val textH = fm.descent - fm.ascent
        val pillW = textW + padH * 2f
        val pillH = textH + padV * 2f
        val left = (centerX - pillW * 0.5f).coerceIn(bounds.left + 8f, (bounds.right - pillW - 8f).coerceAtLeast(bounds.left + 8f))
        val top = (centerY - pillH * 0.5f).coerceIn(bounds.top + 8f, (bounds.bottom - pillH - 8f).coerceAtLeast(bounds.top + 8f))
        val rect = RectF(left, top, left + pillW, top + pillH)
        drawPillBadge(
            canvas = canvas,
            rect = rect,
            fillColor = fillColor,
            borderColor = borderColor,
            label = label,
            textPaint = paint
        )
    }

    private fun drawArrowHead(
        canvas: Canvas,
        sx: Float,
        sy: Float,
        ex: Float,
        ey: Float,
        t: Float,
        sizePx: Float,
        color: Int
    ) {
        val tipX = sx + (ex - sx) * t
        val tipY = sy + (ey - sy) * t
        val angle = atan2((ey - sy).toDouble(), (ex - sx).toDouble())
        val spread = 0.52
        val lx = tipX - (sizePx * cos(angle - spread)).toFloat()
        val ly = tipY - (sizePx * sin(angle - spread)).toFloat()
        val rx = tipX - (sizePx * cos(angle + spread)).toFloat()
        val ry = tipY - (sizePx * sin(angle + spread)).toFloat()
        val path = Path().apply {
            moveTo(tipX, tipY)
            lineTo(lx, ly)
            lineTo(rx, ry)
            close()
        }
        canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
    }

    internal fun snrArgb(snrDb: Float?): Int = when {
        snrDb == null || !snrDb.isFinite() -> COLOR_CYAN
        snrDb > 2.0f -> COLOR_EMERALD
        snrDb >= -8.0f -> COLOR_AMBER
        else -> COLOR_CORAL
    }

    internal fun snrArgb(snrDb: Float?, palette: ExportCardPalette): Int = when {
        snrDb == null || !snrDb.isFinite() -> palette.accent
        snrDb > 2.0f -> palette.snrStrong
        snrDb >= -8.0f -> palette.snrMarginal
        else -> palette.snrWeak
    }

    private fun applyColorAlpha(argb: Int, alphaFraction: Float): Int {
        val a = (alphaFraction.coerceIn(0f, 1f) * 255f).roundToInt()
        return (a shl 24) or (argb and 0x00FFFFFF)
    }

    private fun ellipsize(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return text.substring(0, end) + "…"
    }

    // ─────────────────────────────────────────────────────────────────────────────
    // Web Mercator projection & active MapBaseStyle raster basemap tile snapshotter
    // ─────────────────────────────────────────────────────────────────────────────

    internal fun extractMapStops(hops: List<ResolvedTraceHop>): List<ExportMapStop> {
        val seen = LinkedHashSet<Long>()
        val result = ArrayList<ExportMapStop>()
        val ordered = hops.filter { !it.isReturnLeg } + hops.filter { it.isReturnLeg }
        ordered.forEach { hop ->
            if (!hop.hasValidGps) return@forEach
            val lat = hop.latitude ?: return@forEach
            val lon = hop.longitude ?: return@forEach
            val uNum = MeshtasticBleParser.unsignedNodeNum(hop.nodeNum)
            if (seen.add(uNum)) {
                result += ExportMapStop(
                    nodeNum = hop.nodeNum,
                    shortName = hop.shortName.ifBlank {
                        MeshtasticBleParser.formatNodeId(uNum).takeLast(4)
                    }.take(4),
                    lat = lat,
                    lon = lon,
                    stopNumber = result.size + 1,
                    isOrigin = hop.isOrigin,
                    isTarget = hop.isTarget
                )
            }
        }
        return result
    }

    internal fun extractMapSegments(hops: List<ResolvedTraceHop>): List<ExportMapSegment> {
        fun build(chain: List<ResolvedTraceHop>, isReturn: Boolean): List<ExportMapSegment> {
            val out = ArrayList<ExportMapSegment>()
            var lastValid: ResolvedTraceHop? = null
            var skipped = false
            chain.forEach { hop ->
                if (!hop.hasValidGps) {
                    if (lastValid != null) skipped = true
                    return@forEach
                }
                val lat = hop.latitude ?: return@forEach
                val lon = hop.longitude ?: return@forEach
                val prev = lastValid
                if (prev != null) {
                    val pLat = prev.latitude
                    val pLon = prev.longitude
                    if (pLat != null && pLon != null) {
                        val same = abs(pLat - lat) < 1e-6 && abs(pLon - lon) < 1e-6
                        if (!same) {
                            out += ExportMapSegment(
                                fromLat = pLat,
                                fromLon = pLon,
                                toLat = lat,
                                toLon = lon,
                                fromNodeNum = prev.nodeNum,
                                toNodeNum = hop.nodeNum,
                                snrDb = if (!skipped) hop.snrDb else null,
                                isReturnLeg = isReturn,
                                isBridged = skipped
                            )
                        }
                    }
                }
                lastValid = hop
                skipped = false
            }
            return out
        }

        return build(hops.filter { !it.isReturnLeg }, isReturn = false) +
            build(hops.filter { it.isReturnLeg }, isReturn = true)
    }

    internal fun computeFittedViewport(
        stops: List<ExportMapStop>,
        widthPx: Int,
        heightPx: Int,
        paddingPx: Float = MAP_PADDING_PX,
        centerJitterLat: Double = 0.0,
        centerJitterLon: Double = 0.0,
        paddingFraction: Float = 0f,
        minSpanDeg: Double = 0.0
    ): WebMercatorViewport {
        val rawMinLat = stops.minOf { it.lat }
        val rawMaxLat = stops.maxOf { it.lat }
        val rawMinLon = stops.minOf { it.lon }
        val rawMaxLon = stops.maxOf { it.lon }
        val centerLat = ((rawMinLat + rawMaxLat) * 0.5 + centerJitterLat).coerceIn(-84.5, 84.5)
        val centerLon = ((rawMinLon + rawMaxLon) * 0.5 + centerJitterLon).coerceIn(-179.9, 179.9)
        val halfSpanLat = max((rawMaxLat - rawMinLat) * 0.5, minSpanDeg * 0.5)
        val halfSpanLon = max((rawMaxLon - rawMinLon) * 0.5, minSpanDeg * 0.5)

        val padX = if (paddingFraction > 0f) widthPx * paddingFraction else paddingPx
        val padY = if (paddingFraction > 0f) heightPx * paddingFraction else paddingPx
        val usableW = (widthPx - padX * 2f).coerceAtLeast(48f).toDouble()
        val usableH = (heightPx - padY * 2f).coerceAtLeast(48f).toDouble()

        var chosenZoom = 14
        for (z in 15 downTo 3) {
            val minX = minOf(
                stops.minOf { lonToWorldX(it.lon, z) },
                lonToWorldX((centerLon - halfSpanLon).coerceIn(-179.9, 179.9), z)
            )
            val maxX = maxOf(
                stops.maxOf { lonToWorldX(it.lon, z) },
                lonToWorldX((centerLon + halfSpanLon).coerceIn(-179.9, 179.9), z)
            )
            val minY = minOf(
                stops.minOf { latToWorldY(it.lat, z) },
                latToWorldY((centerLat + halfSpanLat).coerceIn(-84.5, 84.5), z)
            )
            val maxY = maxOf(
                stops.maxOf { latToWorldY(it.lat, z) },
                latToWorldY((centerLat - halfSpanLat).coerceIn(-84.5, 84.5), z)
            )
            val cX = lonToWorldX(centerLon, z)
            val cY = latToWorldY(centerLat, z)
            val spanX = max(abs(maxX - cX), abs(cX - minX)) * 2.0
            val spanY = max(abs(maxY - cY), abs(cY - minY)) * 2.0
            if (spanX <= usableW && spanY <= usableH) {
                chosenZoom = z
                break
            }
        }

        return WebMercatorViewport(
            zoom = chosenZoom,
            centerWorldX = lonToWorldX(centerLon, chosenZoom),
            centerWorldY = latToWorldY(centerLat, chosenZoom),
            widthPx = widthPx,
            heightPx = heightPx
        )
    }

    private fun lonToWorldX(lon: Double, zoom: Int): Double {
        val scale = TILE_SIZE_PX * 2.0.pow(zoom.toDouble())
        return ((lon + 180.0) / 360.0) * scale
    }

    private fun latToWorldY(lat: Double, zoom: Int): Double {
        val clampedLat = lat.coerceIn(-85.05112878, 85.05112878)
        val rad = Math.toRadians(clampedLat)
        val mercN = ln(tan(PI / 4.0 + rad / 2.0))
        val scale = TILE_SIZE_PX * 2.0.pow(zoom.toDouble())
        return (1.0 - mercN / PI) * 0.5 * scale
    }

    internal suspend fun fetchBasemapSnapshot(
        viewport: WebMercatorViewport,
        mapStyle: MapBaseStyle,
        gridBgColor: Int = COLOR_MAP_GRID_BG
    ): BasemapSnapshotResult = withContext(Dispatchers.IO) {
        val baseLayer = mapStyle.toBaseLayer()
        val baseSource = rfMapTileSource(baseLayer) as? OnlineTileSourceBase
            ?: return@withContext BasemapSnapshotResult(null, usedLiveTiles = false)
        val overlaySource: OnlineTileSourceBase? = when (baseLayer) {
            MapBaseLayer.ESRI_HYBRID -> SharedEsriBoundariesOverlaySource
            else -> null
        }

        val leftWorld = viewport.centerWorldX - viewport.widthPx * 0.5
        val topWorld = viewport.centerWorldY - viewport.heightPx * 0.5
        val rightWorld = viewport.centerWorldX + viewport.widthPx * 0.5
        val bottomWorld = viewport.centerWorldY + viewport.heightPx * 0.5

        val maxTileIndex = (1 shl viewport.zoom) - 1
        val startTileX = floor(leftWorld / TILE_SIZE_PX).toInt()
        val endTileX = floor(rightWorld / TILE_SIZE_PX).toInt()
        val startTileY = floor(topWorld / TILE_SIZE_PX).toInt().coerceIn(0, maxTileIndex)
        val endTileY = floor(bottomWorld / TILE_SIZE_PX).toInt().coerceIn(0, maxTileIndex)

        val tileCoords = buildList {
            for (tx in startTileX..endTileX) {
                for (ty in startTileY..endTileY) {
                    val wrappedX = ((tx % (maxTileIndex + 1)) + (maxTileIndex + 1)) % (maxTileIndex + 1)
                    add(Triple(tx, wrappedX, ty))
                }
            }
        }
        if (tileCoords.isEmpty() || tileCoords.size > 36) {
            return@withContext BasemapSnapshotResult(null, usedLiveTiles = false)
        }

        val fetchedTiles = coroutineScope {
            tileCoords.map { (drawTx, wrappedX, ty) ->
                async(Dispatchers.IO) {
                    val idx = MapTileIndex.getTileIndex(viewport.zoom, wrappedX, ty)
                    val baseUrl = runCatching { baseSource.getTileURLString(idx) }.getOrNull()
                    val baseTile = baseUrl?.let { runCatching { tileBitmapFetcher(it) }.getOrNull() }
                    val overlayTile = if (baseTile != null && overlaySource != null) {
                        val ovUrl = runCatching { overlaySource.getTileURLString(idx) }.getOrNull()
                        ovUrl?.let { runCatching { tileBitmapFetcher(it) }.getOrNull() }
                    } else {
                        null
                    }
                    Triple(drawTx to ty, baseTile, overlayTile)
                }
            }.awaitAll()
        }

        val loadedCount = fetchedTiles.count { it.second != null }
        if (loadedCount == 0) {
            return@withContext BasemapSnapshotResult(null, usedLiveTiles = false)
        }

        val outBmp = createBitmap(viewport.widthPx, viewport.heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(outBmp)
        canvas.drawColor(gridBgColor)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)

        fetchedTiles.forEach { (coord, baseTile, overlayTile) ->
            val (drawTx, ty) = coord
            val dstLeft = (drawTx * TILE_SIZE_PX - leftWorld).toFloat()
            val dstTop = (ty * TILE_SIZE_PX - topWorld).toFloat()
            val dstRect = RectF(dstLeft, dstTop, dstLeft + TILE_SIZE_PX, dstTop + TILE_SIZE_PX)
            if (baseTile != null && !baseTile.isRecycled) {
                canvas.drawBitmap(baseTile, null, dstRect, paint)
                baseTile.recycle()
            }
            if (overlayTile != null && !overlayTile.isRecycled) {
                canvas.drawBitmap(overlayTile, null, dstRect, paint)
                overlayTile.recycle()
            }
        }

        BasemapSnapshotResult(bitmap = outBmp, usedLiveTiles = true)
    }

    private fun downloadTileBitmap(urlString: String): Bitmap? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                connectTimeout = 3_000
                readTimeout = 3_500
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "LEMeshHorizon/Android")
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    // ─────────────────────────────────────────────────────────────────────────────
    // Direct Gallery Save (`MediaStore` -> `Pictures/LEMesh`) & Android Share Sheet
    // ─────────────────────────────────────────────────────────────────────────────

    suspend fun saveToGallery(
        context: Context,
        bitmap: Bitmap,
        targetShortName: String,
        epochMs: Long = System.currentTimeMillis()
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = suggestedFilename(targetShortName, epochMs)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        "${Environment.DIRECTORY_PICTURES}/LEMesh"
                    )
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val itemUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("Unable to create MediaStore image entry")
                try {
                    resolver.openOutputStream(itemUri)?.use { out ->
                        check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                            "PNG compression failed"
                        }
                        out.flush()
                    } ?: error("Unable to open MediaStore output stream")
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(itemUri, values, null, null)
                    itemUri
                } catch (t: Throwable) {
                    resolver.delete(itemUri, null, null)
                    throw t
                }
            } else {
                @Suppress("DEPRECATION")
                val publicPictures = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                val preferredDir = File(publicPictures, "LEMesh")
                val outDir = if (preferredDir.exists() || preferredDir.mkdirs()) {
                    preferredDir
                } else {
                    val appFallback = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir
                    File(appFallback, "LEMesh").apply { mkdirs() }
                }
                val outFile = File(outDir, fileName)
                outFile.outputStream().use { out ->
                    check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                        "PNG compression failed"
                    }
                    out.flush()
                }
                Uri.fromFile(outFile)
            }
        }
    }

    suspend fun writeShareCachePng(
        context: Context,
        bitmap: Bitmap,
        targetShortName: String,
        epochMs: Long = System.currentTimeMillis()
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = suggestedFilename(targetShortName, epochMs)
            val shareDir = File(context.cacheDir, "shared_traces").apply { mkdirs() }
            shareDir.listFiles()
                ?.sortedByDescending { it.lastModified() }
                ?.drop(12)
                ?.forEach { it.delete() }
            val outFile = File(shareDir, fileName)
            outFile.outputStream().use { out ->
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    "PNG compression failed"
                }
                out.flush()
            }
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
        }
    }

    suspend fun shareCardPng(
        context: Context,
        bitmap: Bitmap,
        targetName: String,
        targetShortName: String,
        hopSummary: String,
        epochMs: Long = System.currentTimeMillis()
    ): Result<Uri> {
        val uriResult = writeShareCachePng(
            context = context,
            bitmap = bitmap,
            targetShortName = targetShortName,
            epochMs = epochMs
        )
        val uri = uriResult.getOrElse { return Result.failure(it) }
        return withContext(Dispatchers.Main) {
            runCatching {
                val subject = "LEMesh Traceroute • ${targetName.ifBlank { targetShortName }}"
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, subject)
                    putExtra(Intent.EXTRA_TEXT, "$subject ($hopSummary) • ${BrandingRuntime.attributionOrAppName()}")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val chooser = Intent.createChooser(sendIntent, subject).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
                uri
            }
        }
    }
}
