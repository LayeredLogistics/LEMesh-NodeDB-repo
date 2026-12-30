package us.lemesh.nodedb.ui

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.graphics.createBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.BrandingRuntime
import us.lemesh.nodedb.data.BridgeCompositeProfile
import us.lemesh.nodedb.data.BridgeKmlExporter
import us.lemesh.nodedb.data.BridgeProfileMode
import us.lemesh.nodedb.data.BridgeProfileSample
import us.lemesh.nodedb.data.BridgeRankTier
import us.lemesh.nodedb.data.LidarViewshedEngine
import us.lemesh.nodedb.data.LosAnalyzer
import us.lemesh.nodedb.data.MapExportEngine
import us.lemesh.nodedb.data.MeshGeoUtils
import us.lemesh.nodedb.data.OutreachContactConfig
import us.lemesh.nodedb.data.RelayBridgeEngine
import us.lemesh.nodedb.data.RelayCandidate
import us.lemesh.nodedb.data.ViewshedPointStatus
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class BridgeReportTheme(val label: String) {
    DAYLIGHT_REPORT("Daylight Report"),
    DARK_TACTICAL("Dark Tactical")
}

object BridgeReportImageRenderer {

    const val REPORT_WIDTH_PX = 1200
    const val REPORT_HEIGHT_PX = 1650

    fun renderToBitmap(
        context: Context,
        uiState: BridgeUiState,
        studyTitle: String = BridgeKmlExporter.defaultStudyTitle(uiState),
        theme: BridgeReportTheme = BridgeReportTheme.DAYLIGHT_REPORT,
        includeBanner: Boolean = true,
        contactConfig: OutreachContactConfig = OutreachContactConfig(),
        exportedAtLabel: String = MapExportEngine.formatDisplayTimestamp()
    ): Bitmap {
        val isDark = theme == BridgeReportTheme.DARK_TACTICAL
        val bgColor = if (isDark) 0xFF090E14.toInt() else 0xFFF4F8FB.toInt()
        val cardBg = if (isDark) 0xFF151F2B.toInt() else 0xFFFFFFFF.toInt()
        val wellBg = if (isDark) 0xFF1E2B3A.toInt() else 0xFFEBF2F7.toInt()
        val cardBorder = if (isDark) 0xFF283749.toInt() else 0xFFCBD8E4.toInt()
        val headerBg = if (isDark) 0xFF151F2B.toInt() else 0xFF0F2B46.toInt()
        val accentOrange = 0xFFD96B27.toInt()
        val primaryText = if (isDark) 0xFFF8FAFC.toInt() else 0xFF0F2B46.toInt()
        val secondaryText = if (isDark) 0xFFCBD5E1.toInt() else 0xFF334155.toInt()
        val mutedText = if (isDark) 0xFF94A3B8.toInt() else 0xFF64748B.toInt()
        val emerald = 0xFF2EE59A.toInt()
        val amber = 0xFFF5B942.toInt()
        val crimson = 0xFFFF5A6E.toInt()
        val cyan = 0xFF06B6D4.toInt()

        val bitmap = createBitmap(REPORT_WIDTH_PX, REPORT_HEIGHT_PX, Bitmap.Config.ARGB_8888)
        var bannerBmp: Bitmap? = null
        try {
            bitmap.eraseColor(bgColor)
            val canvas = Canvas(bitmap)
            canvas.drawColor(bgColor)

            val outerMargin = 44f
            val contentWidth = REPORT_WIDTH_PX - outerMargin * 2f
            val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cardBg }
            val wellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = wellBg }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = cardBorder
                style = Paint.Style.STROKE
                strokeWidth = 2f
            }
            val orangePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentOrange }

            var cursorY = 0f

            // 1. Optional Banner or Compact Brand Header Strip
            if (includeBanner) {
                val opts = BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                bannerBmp = runCatching {
                    BitmapFactory.decodeResource(context.resources, R.drawable.lemesh_banner, opts)
                }.getOrNull()
            }

            if (bannerBmp != null && !bannerBmp.isRecycled) {
                val bannerH = 204f
                val srcRatio = bannerBmp.width.toFloat() / bannerBmp.height.toFloat().coerceAtLeast(1f)
                val dstRatio = REPORT_WIDTH_PX.toFloat() / bannerH
                val srcRect = if (srcRatio > dstRatio) {
                    val targetW = (bannerBmp.height * dstRatio).roundToInt().coerceAtLeast(1)
                    val left = ((bannerBmp.width - targetW) / 2).coerceAtLeast(0)
                    Rect(left, 0, left + targetW, bannerBmp.height)
                } else {
                    val targetH = (bannerBmp.width / dstRatio).roundToInt().coerceAtLeast(1)
                    val top = ((bannerBmp.height - targetH) / 2).coerceAtLeast(0)
                    Rect(0, top, bannerBmp.width, top + targetH)
                }
                canvas.drawBitmap(
                    bannerBmp,
                    srcRect,
                    RectF(0f, 0f, REPORT_WIDTH_PX.toFloat(), bannerH),
                    Paint(Paint.FILTER_BITMAP_FLAG)
                )
                canvas.drawRect(0f, bannerH, REPORT_WIDTH_PX.toFloat(), bannerH + 5f, orangePaint)
                cursorY = bannerH + 22f
            } else {
                val barH = 74f
                canvas.drawRect(0f, 0f, REPORT_WIDTH_PX.toFloat(), barH, Paint().apply { color = headerBg })
                canvas.drawRect(0f, barH, REPORT_WIDTH_PX.toFloat(), barH + 5f, orangePaint)
                val brandPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xFFF8FAFC.toInt()
                    textSize = 22f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    letterSpacing = 0.06f
                }
                val rightTagPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xFFCBD5E1.toInt()
                    textSize = 18f
                    typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                }
                canvas.drawText("LAKE EFFECT MESH • RF BRIDGE STUDY", outerMargin, 46f, brandPaint)
                val tag = "915 MHz LoRa"
                canvas.drawText(tag, REPORT_WIDTH_PX - outerMargin - rightTagPaint.measureText(tag), 46f, rightTagPaint)
                cursorY = barH + 22f
            }

            // 2. Study Title, Timestamp & Overall Verdict Pill
            val result = uiState.currentResult
            val topCand = result?.topCandidates?.firstOrNull()
            val directHop = result?.directBaseline ?: uiState.liveDirectHop
            val overallVerdict = when {
                topCand != null -> when (topCand.tier) {
                    BridgeRankTier.MUTUAL_CLEAR_LOS -> "RELAY CLEAR" to emerald
                    BridgeRankTier.GRAZING_BRIDGE -> "RELAY MARG" to amber
                    BridgeRankTier.OBSTRUCTED_FALLBACK -> "RELAY BLOCK" to crimson
                }
                directHop != null -> when (verdictForHop(directHop)) {
                    BridgeLinkVerdict.PASS -> "DIRECT PASS" to emerald
                    BridgeLinkVerdict.MARG -> "DIRECT MARG" to amber
                    BridgeLinkVerdict.BLOCK -> "DIRECT BLOCK" to crimson
                    BridgeLinkVerdict.UNSET -> "UNSOLVED" to mutedText
                }
                else -> "UNSOLVED" to mutedText
            }

            val badgeTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = overallVerdict.second
                textSize = 18f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            }
            val badgePadH = 18f
            val badgeW = badgeTextPaint.measureText(overallVerdict.first) + badgePadH * 2f
            val badgeRect = RectF(REPORT_WIDTH_PX - outerMargin - badgeW, cursorY + 4f, REPORT_WIDTH_PX - outerMargin, cursorY + 46f)
            canvas.drawRoundRect(
                badgeRect,
                10f,
                10f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = applyAlpha(overallVerdict.second, if (isDark) 0.22f else 0.14f)
                }
            )
            canvas.drawRoundRect(
                badgeRect,
                10f,
                10f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = overallVerdict.second
                    style = Paint.Style.STROKE
                    strokeWidth = 2f
                }
            )
            canvas.drawText(overallVerdict.first, badgeRect.left + badgePadH, badgeRect.top + 29f, badgeTextPaint)

            val resolvedTitle = studyTitle.trim().ifBlank { BridgeKmlExporter.defaultStudyTitle(uiState) }
            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = primaryText
                textSize = 34f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val titleLayout = buildLayout(resolvedTitle, titlePaint, (contentWidth - badgeW - 24f).toInt())
            drawLayoutAt(canvas, titleLayout, outerMargin, cursorY)

            val tsPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = mutedText
                textSize = 18f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            }
            val distKm = result?.directDistanceKm ?: uiState.directDistanceKm
            val freqMhz = result?.params?.frequencyMhz
                ?: uiState.frequencyText.toDoubleOrNull()
                ?: LosAnalyzer.DEFAULT_LORA_US_FREQ_MHZ
            val subHeader = buildString {
                append(exportedAtLabel)
                distKm?.let { append(String.format(Locale.US, "  •  %.2f km Span", it)) }
                append(String.format(Locale.US, "  •  %.3f MHz", freqMhz))
            }
            val afterTitleY = cursorY + max(titleLayout.height.toFloat(), 44f) + 6f
            canvas.drawText(subHeader, outerMargin, afterTitleY + 18f, tsPaint)
            cursorY = afterTitleY + 34f

            // 3. 2-Column TX & RX Endpoint Summary Cards
            val colGap = 20f
            val colW = (contentWidth - colGap) / 2f
            val endpointCardH = 228f

            val txGround = result?.txGroundElevationMeters ?: uiState.txGroundElevationMeters
            val rxGround = result?.rxGroundElevationMeters ?: uiState.rxGroundElevationMeters
            drawEndpointSummaryCard(
                canvas = canvas,
                rect = RectF(outerMargin, cursorY, outerMargin + colW, cursorY + endpointCardH),
                roleBadge = "TX SITE",
                siteLabel = result?.params?.txLabel ?: uiState.txLabel.takeIf { it.isNotBlank() && it != "Unset" } ?: "TX Site",
                accentColor = if (isDark) amber else accentOrange,
                lat = result?.params?.txLat ?: uiState.txLat,
                lon = result?.params?.txLon ?: uiState.txLon,
                groundM = txGround,
                mastAglM = result?.params?.txAntennaHeightMeters ?: uiState.txAntennaHeightMeters.toDouble(),
                gainDbi = result?.params?.txAntennaGainDbi ?: uiState.txAntennaGainDbi.toDouble(),
                txPowerDbm = result?.params?.txPowerDbm ?: uiState.txPowerDbm.toDouble(),
                freqMhz = freqMhz,
                cardPaint = cardPaint,
                borderPaint = borderPaint,
                wellPaint = wellPaint,
                primaryText = primaryText,
                secondaryText = secondaryText,
                mutedText = mutedText
            )
            drawEndpointSummaryCard(
                canvas = canvas,
                rect = RectF(outerMargin + colW + colGap, cursorY, REPORT_WIDTH_PX - outerMargin, cursorY + endpointCardH),
                roleBadge = "RX SITE",
                siteLabel = result?.params?.rxLabel ?: uiState.rxLabel.takeIf { it.isNotBlank() && it != "Unset" } ?: "RX Site",
                accentColor = if (isDark) cyan else 0xFF0E7490.toInt(),
                lat = result?.params?.rxLat ?: uiState.rxLat,
                lon = result?.params?.rxLon ?: uiState.rxLon,
                groundM = rxGround,
                mastAglM = result?.params?.rxAntennaHeightMeters ?: uiState.rxAntennaHeightMeters.toDouble(),
                gainDbi = result?.params?.rxAntennaGainDbi ?: uiState.rxAntennaGainDbi.toDouble(),
                txPowerDbm = result?.params?.rxPowerDbm ?: uiState.rxPowerDbm.toDouble(),
                freqMhz = freqMhz,
                cardPaint = cardPaint,
                borderPaint = borderPaint,
                wellPaint = wellPaint,
                primaryText = primaryText,
                secondaryText = secondaryText,
                mutedText = mutedText
            )
            cursorY += endpointCardH + 20f

            // 4. Terrain & 60% F1 Fresnel Cross-Section Graph
            val graphCardH = 446f
            val graphRect = RectF(outerMargin, cursorY, REPORT_WIDTH_PX - outerMargin, cursorY + graphCardH)
            drawTerrainFresnelGraphCard(
                canvas = canvas,
                rect = graphRect,
                uiState = uiState,
                isDark = isDark,
                cardPaint = cardPaint,
                borderPaint = borderPaint,
                wellPaint = wellPaint,
                primaryText = primaryText,
                secondaryText = secondaryText,
                mutedText = mutedText,
                emerald = emerald,
                amber = amber,
                crimson = crimson,
                cyan = cyan
            )
            cursorY += graphCardH + 20f

            // 5. Ranked Relay Candidates Table (#1–#5)
            val footerH = 104f
            val tableBottom = REPORT_HEIGHT_PX - 26f - footerH - 16f
            val tableRect = RectF(outerMargin, cursorY, REPORT_WIDTH_PX - outerMargin, tableBottom)
            drawCandidatesTableCard(
                canvas = canvas,
                rect = tableRect,
                uiState = uiState,
                isDark = isDark,
                cardPaint = cardPaint,
                borderPaint = borderPaint,
                wellPaint = wellPaint,
                primaryText = primaryText,
                secondaryText = secondaryText,
                mutedText = mutedText,
                emerald = emerald,
                amber = amber,
                crimson = crimson,
                cyan = cyan
            )

            // 6. Footer Strip
            val footerRect = RectF(
                outerMargin,
                REPORT_HEIGHT_PX - 26f - footerH,
                REPORT_WIDTH_PX - outerMargin,
                REPORT_HEIGHT_PX - 26f
            )
            drawReportFooter(
                canvas = canvas,
                rect = footerRect,
                contactConfig = contactConfig,
                isDark = isDark,
                headerBg = headerBg,
                accentOrange = accentOrange
            )

            return bitmap
        } catch (t: Throwable) {
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
            throw t
        } finally {
            if (bannerBmp != null && !bannerBmp.isRecycled) {
                bannerBmp.recycle()
            }
        }
    }

    private fun drawEndpointSummaryCard(
        canvas: Canvas,
        rect: RectF,
        roleBadge: String,
        siteLabel: String,
        accentColor: Int,
        lat: Double?,
        lon: Double?,
        groundM: Double?,
        mastAglM: Double,
        gainDbi: Double,
        txPowerDbm: Double,
        freqMhz: Double,
        cardPaint: Paint,
        borderPaint: Paint,
        wellPaint: Paint,
        primaryText: Int,
        secondaryText: Int,
        mutedText: Int
    ) {
        canvas.drawRoundRect(rect, 14f, 14f, cardPaint)
        canvas.drawRoundRect(rect, 14f, 14f, borderPaint)

        canvas.save()
        val clip = Path().apply { addRoundRect(rect, 14f, 14f, Path.Direction.CW) }
        canvas.clipPath(clip)
        canvas.drawRect(rect.left, rect.top, rect.left + 8f, rect.bottom, Paint().apply { color = accentColor })
        canvas.restore()

        val innerL = rect.left + 24f
        val innerR = rect.right - 20f
        val rolePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            textSize = 16f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            letterSpacing = 0.08f
        }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryText
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedText
            textSize = 15f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val valuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryText
            textSize = 18f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }

        canvas.drawText(roleBadge, innerL, rect.top + 30f, rolePaint)
        val clippedTitle = clipText(siteLabel, titlePaint, innerR - innerL)
        canvas.drawText(clippedTitle, innerL, rect.top + 58f, titlePaint)

        val coordsText = if (lat != null && lon != null) {
            String.format(Locale.US, "%.5f, %.5f", lat, lon)
        } else {
            "Coordinates Unset"
        }
        val coordsPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = secondaryText
            textSize = 17f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
        canvas.drawText(coordsText, innerL, rect.top + 86f, coordsPaint)

        val gridTop = rect.top + 102f
        val cellGap = 10f
        val cellW = (innerR - innerL - cellGap) / 2f
        val cellH = 50f

        val cells = listOf(
            "GROUND ASL" to (groundM?.let { String.format(Locale.US, "%.0f m (%d ft)", it, (it * 3.28084).roundToInt()) } ?: "N/A"),
            "MAST AGL" to String.format(Locale.US, "%.1f m (%d ft)", mastAglM, (mastAglM * 3.28084).roundToInt()),
            "GAIN / TX PWR" to String.format(Locale.US, "%.1f dBi • %.0f dBm", gainDbi, txPowerDbm),
            "FREQUENCY" to String.format(Locale.US, "%.3f MHz", freqMhz)
        )
        cells.forEachIndexed { idx, (lbl, v) ->
            val col = idx % 2
            val row = idx / 2
            val cx = innerL + col * (cellW + cellGap)
            val cy = gridTop + row * (cellH + cellGap)
            val cellRect = RectF(cx, cy, cx + cellW, cy + cellH)
            canvas.drawRoundRect(cellRect, 8f, 8f, wellPaint)
            canvas.drawText(lbl, cx + 10f, cy + 19f, labelPaint)
            canvas.drawText(clipText(v, valuePaint, cellW - 20f), cx + 10f, cy + 41f, valuePaint)
        }
    }

    private fun drawTerrainFresnelGraphCard(
        canvas: Canvas,
        rect: RectF,
        uiState: BridgeUiState,
        isDark: Boolean,
        cardPaint: Paint,
        borderPaint: Paint,
        wellPaint: Paint,
        primaryText: Int,
        secondaryText: Int,
        mutedText: Int,
        emerald: Int,
        amber: Int,
        crimson: Int,
        cyan: Int
    ) {
        canvas.drawRoundRect(rect, 14f, 14f, cardPaint)
        canvas.drawRoundRect(rect, 14f, 14f, borderPaint)

        val result = uiState.currentResult
        val topCand = result?.topCandidates?.firstOrNull()
        val relayProfile = if (topCand != null) {
            RelayBridgeEngine.buildCompositeProfile(
                mode = BridgeProfileMode.RELAY,
                directHop = uiState.liveDirectHop,
                result = result,
                selectedCandidateIndex = 0
            )
        } else {
            null
        }
        val directProfile = RelayBridgeEngine.buildCompositeProfile(
            mode = BridgeProfileMode.DIRECT,
            directHop = uiState.liveDirectHop,
            result = result,
            selectedCandidateIndex = 0
        )
        val activeProfile = relayProfile ?: directProfile

        val padH = 22f
        val headerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryText
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val headerLabel = if (relayProfile != null) {
            "TERRAIN & 60% F1 PROFILE • #1 TWO-HOP RELAY PATH (k = 4/3)"
        } else {
            "TERRAIN & 60% F1 PROFILE • DIRECT TX → RX PATH (k = 4/3)"
        }
        canvas.drawText(headerLabel, rect.left + padH, rect.top + 34f, headerPaint)

        // Right-side callout badge
        val directHop = result?.directBaseline ?: uiState.liveDirectHop
        val calloutText = when {
            topCand != null -> String.format(Locale.US, "#1 Bottleneck %+.1f dB", topCand.worstLinkMarginDb)
            directHop != null -> String.format(Locale.US, "Direct Margin %+.1f dB", directHop.bottleneckLinkMarginDb)
            else -> "Awaiting DEM Sample"
        }
        val calloutColor = when {
            topCand != null -> if (topCand.worstLinkMarginDb >= 0.0) emerald else crimson
            directHop != null -> if (directHop.bottleneckLinkMarginDb >= 0.0) emerald else crimson
            else -> mutedText
        }
        val calloutPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = calloutColor
            textSize = 17f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        canvas.drawText(calloutText, rect.right - padH - calloutPaint.measureText(calloutText), rect.top + 34f, calloutPaint)

        val plotRect = RectF(rect.left + 78f, rect.top + 56f, rect.right - 26f, rect.bottom - 58f)
        canvas.drawRoundRect(plotRect, 10f, 10f, wellPaint)
        canvas.drawRoundRect(plotRect, 10f, 10f, borderPaint)

        if (activeProfile == null || activeProfile.samples.size < 2) {
            val emptyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = mutedText
                textSize = 20f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val msg = "Place TX & RX endpoints and run terrain profile / bridge solver"
            canvas.drawText(msg, plotRect.centerX() - emptyPaint.measureText(msg) / 2f, plotRect.centerY(), emptyPaint)
            return
        }

        val samples = activeProfile.samples
        val totalDistKm = activeProfile.totalDistanceKm.coerceAtLeast(0.05)
        val minYRaw = samples.minOf { min(it.effectiveTerrainMeters, min(it.rayElevationMeters, it.fresnel60LowerMeters)) }
        val maxYRaw = samples.maxOf { max(it.effectiveTerrainMeters, max(it.rayElevationMeters, it.fresnel60UpperMeters)) }
        val span = max(maxYRaw - minYRaw, 20.0)
        val yMin = floor((minYRaw - span * 0.08) / 5.0) * 5.0
        val yMax = ceil((maxYRaw + span * 0.16) / 5.0) * 5.0
        val yRange = (yMax - yMin).coerceAtLeast(10.0)

        fun mapX(distKm: Double): Float =
            plotRect.left + ((distKm / totalDistKm).toFloat().coerceIn(0f, 1f)) * plotRect.width()

        fun mapY(elevM: Double): Float =
            plotRect.bottom - (((elevM - yMin) / yRange).toFloat().coerceIn(0f, 1f)) * plotRect.height()

        // Gridlines & Y-Axis Labels
        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = applyAlpha(borderPaint.color, 0.7f)
            strokeWidth = 1.5f
        }
        val axisTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedText
            textSize = 15f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
        val ySteps = 4
        for (i in 0..ySteps) {
            val frac = i / ySteps.toFloat()
            val yVal = yMin + frac * yRange
            val yPx = mapY(yVal)
            if (i in 1 until ySteps) {
                canvas.drawLine(plotRect.left, yPx, plotRect.right, yPx, gridPaint)
            }
            val label = String.format(Locale.US, "%.0fm", yVal)
            canvas.drawText(label, plotRect.left - 10f - axisTextPaint.measureText(label), yPx + 5f, axisTextPaint)
        }

        // X-Axis Distance Labels
        val xSteps = 4
        for (i in 0..xSteps) {
            val dKm = (i / xSteps.toDouble()) * totalDistKm
            val xPx = mapX(dKm)
            if (i in 1 until xSteps) {
                canvas.drawLine(xPx, plotRect.top, xPx, plotRect.bottom, gridPaint)
            }
            val label = String.format(Locale.US, "%.1f km", dKm)
            val tw = axisTextPaint.measureText(label)
            val drawX = when (i) {
                0 -> plotRect.left
                xSteps -> plotRect.right - tw
                else -> xPx - tw / 2f
            }
            canvas.drawText(label, drawX, plotRect.bottom + 20f, axisTextPaint)
        }

        // Clip plotting shapes inside plotRect
        canvas.save()
        val plotClip = Path().apply { addRoundRect(plotRect, 10f, 10f, Path.Direction.CW) }
        canvas.clipPath(plotClip)

        // 1. 60% Fresnel Zone Envelope
        val fresnelPath = Path()
        samples.forEachIndexed { idx, s ->
            val x = mapX(s.distanceFromStartKm)
            val y = mapY(s.fresnel60UpperMeters)
            if (idx == 0) fresnelPath.moveTo(x, y) else fresnelPath.lineTo(x, y)
        }
        for (i in samples.indices.reversed()) {
            val s = samples[i]
            fresnelPath.lineTo(mapX(s.distanceFromStartKm), mapY(s.fresnel60LowerMeters))
        }
        fresnelPath.close()
        val zoneColor = if (relayProfile != null) emerald else cyan
        canvas.drawPath(
            fresnelPath,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = applyAlpha(zoneColor, 0.22f) }
        )

        // Lower 60% F1 boundary dashed stroke
        val f1LowerPath = Path()
        samples.forEachIndexed { idx, s ->
            val x = mapX(s.distanceFromStartKm)
            val y = mapY(s.fresnel60LowerMeters)
            if (idx == 0) f1LowerPath.moveTo(x, y) else f1LowerPath.lineTo(x, y)
        }
        canvas.drawPath(
            f1LowerPath,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = applyAlpha(zoneColor, 0.85f)
                style = Paint.Style.STROKE
                strokeWidth = 2.2f
                pathEffect = DashPathEffect(floatArrayOf(10f, 6f), 0f)
            }
        )

        // 2. Terrain Silhouette (k = 4/3 effective terrain)
        val terrainFillPath = Path()
        val terrainStrokePath = Path()
        terrainFillPath.moveTo(mapX(samples.first().distanceFromStartKm), plotRect.bottom)
        samples.forEachIndexed { idx, s ->
            val x = mapX(s.distanceFromStartKm)
            val y = mapY(s.effectiveTerrainMeters)
            terrainFillPath.lineTo(x, y)
            if (idx == 0) terrainStrokePath.moveTo(x, y) else terrainStrokePath.lineTo(x, y)
        }
        terrainFillPath.lineTo(mapX(samples.last().distanceFromStartKm), plotRect.bottom)
        terrainFillPath.close()

        canvas.drawPath(
            terrainFillPath,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isDark) 0xFF334155.toInt() else 0xFF94A3B8.toInt()
            }
        )
        canvas.drawPath(
            terrainStrokePath,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isDark) 0xFFCBD5E1.toInt() else 0xFF334155.toInt()
                style = Paint.Style.STROKE
                strokeWidth = 3f
            }
        )

        // 3. LoS Ray(s)
        val rayColor = when {
            relayProfile != null && topCand != null -> if (topCand.worstLinkMarginDb >= 0.0) emerald else amber
            directHop != null -> if (directHop.status == ViewshedPointStatus.CLEAR) emerald else crimson
            else -> cyan
        }
        val rayPath = Path()
        samples.forEachIndexed { idx, s ->
            val x = mapX(s.distanceFromStartKm)
            val y = mapY(s.rayElevationMeters)
            if (idx == 0) rayPath.moveTo(x, y) else rayPath.lineTo(x, y)
        }
        canvas.drawPath(
            rayPath,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = rayColor
                style = Paint.Style.STROKE
                strokeWidth = 3.6f
            }
        )

        // If relay profile, also draw faint direct TX->RX reference chord + #1 relay mast marker
        if (relayProfile != null && topCand != null) {
            val firstRayY = mapY(samples.first().rayElevationMeters)
            val lastRayY = mapY(samples.last().rayElevationMeters)
            canvas.drawLine(
                mapX(0.0),
                firstRayY,
                mapX(totalDistKm),
                lastRayY,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = applyAlpha(crimson, 0.72f)
                    strokeWidth = 2.4f
                    pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
                }
            )

            val hingeDist = relayProfile.relayHingeDistanceKm
            val hingeGround = relayProfile.relayGroundMeters
            val hingeAnt = relayProfile.relayAntennaMeters
            if (hingeDist != null && hingeGround != null && hingeAnt != null) {
                val hx = mapX(hingeDist)
                val hgY = mapY(hingeGround)
                val haY = mapY(hingeAnt)
                canvas.drawLine(
                    hx,
                    hgY,
                    hx,
                    haY,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = emerald
                        strokeWidth = 4f
                    }
                )
                canvas.drawCircle(hx, haY, 9f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = emerald })
                canvas.drawCircle(
                    hx,
                    haY,
                    9f,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = if (isDark) 0xFF090E14.toInt() else 0xFFFFFFFF.toInt()
                        style = Paint.Style.STROKE
                        strokeWidth = 2.5f
                    }
                )

                val tagText = String.format(Locale.US, "Relay #1 (%+.1f dB)", topCand.worstLinkMarginDb)
                val tagPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xFFFFFFFF.toInt()
                    textSize = 15f
                    typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                }
                val tagW = tagPaint.measureText(tagText) + 16f
                val tagX = (hx - tagW / 2f).coerceIn(plotRect.left + 8f, plotRect.right - tagW - 8f)
                val tagY = (haY - 34f).coerceAtLeast(plotRect.top + 8f)
                canvas.drawRoundRect(
                    RectF(tagX, tagY, tagX + tagW, tagY + 26f),
                    6f,
                    6f,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply { color = emerald }
                )
                canvas.drawText(tagText, tagX + 8f, tagY + 18f, tagPaint)
            }
        }

        // TX & RX Masts
        val txGroundY = mapY(samples.first().effectiveTerrainMeters)
        val txRayY = mapY(samples.first().rayElevationMeters)
        val rxGroundY = mapY(samples.last().effectiveTerrainMeters)
        val rxRayY = mapY(samples.last().rayElevationMeters)
        canvas.drawLine(mapX(0.0), txGroundY, mapX(0.0), txRayY, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = amber; strokeWidth = 5f })
        canvas.drawCircle(mapX(0.0), txRayY, 7f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = amber })
        canvas.drawLine(mapX(totalDistKm), rxGroundY, mapX(totalDistKm), rxRayY, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cyan; strokeWidth = 5f })
        canvas.drawCircle(mapX(totalDistKm), rxRayY, 7f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cyan })

        canvas.restore()

        // Legend row beneath X-axis
        val legendY = rect.bottom - 14f
        val legendPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = secondaryText
            textSize = 15f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        var lx = plotRect.left
        val items = buildList {
            add("Terrain (k=4/3)" to (if (isDark) 0xFF94A3B8.toInt() else 0xFF475569.toInt()))
            add("60% F1 Zone" to zoneColor)
            if (relayProfile != null) {
                add("2-Hop LoS Ray" to rayColor)
                add("Direct Reference" to crimson)
            } else {
                add("Direct LoS Ray" to rayColor)
            }
        }
        items.forEach { (lbl, col) ->
            canvas.drawCircle(lx + 6f, legendY - 5f, 6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col })
            canvas.drawText(lbl, lx + 18f, legendY, legendPaint)
            lx += 18f + legendPaint.measureText(lbl) + 28f
        }
    }

    private fun drawCandidatesTableCard(
        canvas: Canvas,
        rect: RectF,
        uiState: BridgeUiState,
        isDark: Boolean,
        cardPaint: Paint,
        borderPaint: Paint,
        wellPaint: Paint,
        primaryText: Int,
        secondaryText: Int,
        mutedText: Int,
        emerald: Int,
        amber: Int,
        crimson: Int,
        cyan: Int
    ) {
        canvas.drawRoundRect(rect, 14f, 14f, cardPaint)
        canvas.drawRoundRect(rect, 14f, 14f, borderPaint)

        val padH = 22f
        val result = uiState.currentResult
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryText
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("RANKED BRIDGE RELAY CANDIDATES (#1–#5)", rect.left + padH, rect.top + 34f, titlePaint)

        val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedText
            textSize = 16f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
        val metaText = if (result != null) {
            String.format(
                Locale.US,
                "%d sites checked • %.1f km² overlap • %.0f m relay mast",
                result.candidatesEvaluated,
                result.mutualOverlapAreaKm2,
                result.params.relayAntennaHeightMeters
            )
        } else {
            "No solved relay candidates yet — run Solve Bridge to populate"
        }
        canvas.drawText(metaText, rect.right - padH - metaPaint.measureText(metaText), rect.top + 34f, metaPaint)

        val tableL = rect.left + padH
        val tableR = rect.right - padH
        val tableW = tableR - tableL
        val colStarts = floatArrayOf(
            tableL + 12f,
            tableL + tableW * 0.11f,
            tableL + tableW * 0.44f,
            tableL + tableW * 0.57f,
            tableL + tableW * 0.72f,
            tableL + tableW * 0.87f
        )

        val hdrRect = RectF(tableL, rect.top + 48f, tableR, rect.top + 86f)
        canvas.drawRoundRect(hdrRect, 8f, 8f, wellPaint)
        val hdrPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedText
            textSize = 15f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val headers = listOf("RANK", "COORDINATES / GROUND ASL", "MAST", "TX→RELAY", "RELAY→RX", "BOTTLENECK")
        headers.forEachIndexed { i, h ->
            canvas.drawText(h, colStarts[i], hdrRect.top + 25f, hdrPaint)
        }

        val candidates = result?.topCandidates?.take(5).orEmpty()
        if (candidates.isEmpty()) {
            val direct = result?.directBaseline ?: uiState.liveDirectHop
            val rowTop = hdrRect.bottom + 18f
            val infoPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = secondaryText
                textSize = 18f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            }
            val msg = if (direct != null) {
                String.format(
                    Locale.US,
                    "Direct Path Baseline: %.2f km • Forward %+.1f dB • Reverse %+.1f dB • Bottleneck %+.1f dB",
                    direct.distanceKm,
                    direct.linkMarginDb,
                    direct.reverseLinkMarginDb,
                    direct.bottleneckLinkMarginDb
                )
            } else {
                "Tap Solve Bridge in LEMesh Horizon to rank top 5 relay locations."
            }
            canvas.drawText(msg, tableL + 12f, rowTop + 26f, infoPaint)
            return
        }

        val rowH = ((rect.bottom - 18f - hdrRect.bottom - 8f) / 5f).coerceIn(50f, 68f)
        val monoPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryText
            textSize = 16f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val subMonoPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = secondaryText
            textSize = 15f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
        val relayMastM = result?.params?.relayAntennaHeightMeters ?: uiState.relayAntennaHeightMeters.toDouble()

        candidates.forEachIndexed { idx, cand ->
            val rTop = hdrRect.bottom + 8f + idx * rowH
            val rRect = RectF(tableL, rTop, tableR, rTop + rowH - 6f)
            if (idx == 0) {
                canvas.drawRoundRect(
                    rRect,
                    8f,
                    8f,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply { color = applyAlpha(emerald, if (isDark) 0.14f else 0.09f) }
                )
            } else if (idx % 2 == 1) {
                canvas.drawRoundRect(
                    rRect,
                    8f,
                    8f,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply { color = applyAlpha(mutedText, 0.07f) }
                )
            }

            val tierCol = when (cand.tier) {
                BridgeRankTier.MUTUAL_CLEAR_LOS -> emerald
                BridgeRankTier.GRAZING_BRIDGE -> amber
                BridgeRankTier.OBSTRUCTED_FALLBACK -> crimson
            }
            val rankText = if (cand.rank == 1) "#1 BEST" else "#${cand.rank}"
            val rankPaint = TextPaint(monoPaint).apply { color = tierCol }
            canvas.drawText(rankText, colStarts[0], rRect.centerY() + 6f, rankPaint)

            val coordsAsl = String.format(
                Locale.US,
                "%.5f, %.5f • %.0f m ASL",
                cand.latitude,
                cand.longitude,
                cand.groundElevationMeters
            )
            canvas.drawText(coordsAsl, colStarts[1], rRect.centerY() + 6f, subMonoPaint)

            canvas.drawText(
                String.format(Locale.US, "%.0f m", relayMastM),
                colStarts[2],
                rRect.centerY() + 6f,
                subMonoPaint
            )

            val txPaint = TextPaint(monoPaint).apply {
                color = if (cand.txHop.bottleneckLinkMarginDb >= 0.0) emerald else crimson
            }
            val rxPaint = TextPaint(monoPaint).apply {
                color = if (cand.rxHop.bottleneckLinkMarginDb >= 0.0) emerald else crimson
            }
            val botPaint = TextPaint(monoPaint).apply { color = tierCol }

            canvas.drawText(String.format(Locale.US, "%+.1f dB", cand.txHop.bottleneckLinkMarginDb), colStarts[3], rRect.centerY() + 6f, txPaint)
            canvas.drawText(String.format(Locale.US, "%+.1f dB", cand.rxHop.bottleneckLinkMarginDb), colStarts[4], rRect.centerY() + 6f, rxPaint)
            canvas.drawText(String.format(Locale.US, "%+.1f dB", cand.worstLinkMarginDb), colStarts[5], rRect.centerY() + 6f, botPaint)
        }
    }

    private fun drawReportFooter(
        canvas: Canvas,
        rect: RectF,
        contactConfig: OutreachContactConfig,
        isDark: Boolean,
        headerBg: Int,
        accentOrange: Int
    ) {
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = headerBg }
        canvas.drawRoundRect(rect, 14f, 14f, footerPaint)
        canvas.save()
        val clip = Path().apply { addRoundRect(rect, 14f, 14f, Path.Direction.CW) }
        canvas.clipPath(clip)
        canvas.drawRect(rect.left, rect.top, rect.right, rect.top + 5f, Paint().apply { color = accentOrange })
        canvas.restore()

        val orgPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF8FAFC.toInt()
            textSize = 21f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val contactPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFCBD5E1.toInt()
            textSize = 18f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }

        val orgLine = BrandingRuntime.snapshot.attributionLine().ifBlank {
            contactConfig.organizationName.ifBlank { contactConfig.websiteUrl }
        }
        if (orgLine.isNotBlank()) {
            canvas.drawText(orgLine, rect.left + 24f, rect.top + 42f, orgPaint)
        }

        val contactParts = listOfNotNull(
            contactConfig.contactName.takeIf { it.isNotBlank() },
            contactConfig.contactPhone.takeIf { it.isNotBlank() },
            contactConfig.contactEmail.takeIf { it.isNotBlank() }
        )
        val secondLine = if (contactParts.isNotEmpty()) {
            contactParts.joinToString("  •  ")
        } else {
            contactConfig.tagline.ifBlank { OutreachContactConfig.DEFAULT_TAGLINE }
        }
        canvas.drawText(clipText(secondLine, contactPaint, rect.width() - 280f), rect.left + 24f, rect.top + 76f, contactPaint)

        val rightNote = "LEMesh Horizon"
        val rightPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isDark) 0xFF94A3B8.toInt() else 0xFFCBD5E1.toInt()
            textSize = 17f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        canvas.drawText(rightNote, rect.right - 24f - rightPaint.measureText(rightNote), rect.top + 42f, rightPaint)
    }

    suspend fun sharePngImage(
        context: Context,
        uiState: BridgeUiState,
        studyTitle: String,
        theme: BridgeReportTheme = BridgeReportTheme.DAYLIGHT_REPORT,
        includeBanner: Boolean = true,
        contactConfig: OutreachContactConfig = OutreachContactConfig()
    ): Result<Unit> {
        val fileName = suggestedReportFilename(studyTitle)
        val bytesResult = withContext(Dispatchers.Default) {
            runCatching {
                val bmp = renderToBitmap(
                    context = context,
                    uiState = uiState,
                    studyTitle = studyTitle,
                    theme = theme,
                    includeBanner = includeBanner,
                    contactConfig = contactConfig
                )
                try {
                    MapExportEngine.encodeBitmapToPngBytes(bmp)
                } finally {
                    if (!bmp.isRecycled) bmp.recycle()
                }
            }
        }
        val bytes = bytesResult.getOrElse { return Result.failure(it) }
        val uri = MapExportEngine.writeShareCacheFile(context, fileName, bytes)
            .getOrElse { return Result.failure(it) }
        return runCatching {
            MapExportEngine.launchShareChooser(
                context = context,
                uri = uri,
                mimeType = "image/png",
                title = "Share Bridge Engineering Report (PNG)"
            )
        }
    }

    suspend fun savePngToPhotos(
        context: Context,
        uiState: BridgeUiState,
        studyTitle: String,
        theme: BridgeReportTheme = BridgeReportTheme.DAYLIGHT_REPORT,
        includeBanner: Boolean = true,
        contactConfig: OutreachContactConfig = OutreachContactConfig()
    ): Result<Uri> {
        val fileName = suggestedReportFilename(studyTitle)
        val bytesResult = withContext(Dispatchers.Default) {
            runCatching {
                val bmp = renderToBitmap(
                    context = context,
                    uiState = uiState,
                    studyTitle = studyTitle,
                    theme = theme,
                    includeBanner = includeBanner,
                    contactConfig = contactConfig
                )
                try {
                    MapExportEngine.encodeBitmapToPngBytes(bmp)
                } finally {
                    if (!bmp.isRecycled) bmp.recycle()
                }
            }
        }
        val bytes = bytesResult.getOrElse { return Result.failure(it) }

        return withContext(Dispatchers.IO) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(
                            MediaStore.Images.Media.RELATIVE_PATH,
                            "${Environment.DIRECTORY_PICTURES}/LEMeshHorizon"
                        )
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    val itemUri = resolver.insert(collection, values)
                        ?: error("Unable to create MediaStore image entry")
                    try {
                        resolver.openOutputStream(itemUri)?.use { out ->
                            out.write(bytes)
                            out.flush()
                        } ?: error("Unable to open image output stream")
                        values.clear()
                        values.put(MediaStore.Images.Media.IS_PENDING, 0)
                        resolver.update(itemUri, values, null, null)
                        itemUri
                    } catch (t: Throwable) {
                        resolver.delete(itemUri, null, null)
                        throw t
                    }
                } else {
                    val basePictures = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
                        ?: context.filesDir
                    val outDir = File(basePictures, "LEMeshHorizon").apply { mkdirs() }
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

    fun suggestedReportFilename(
        studyTitle: String,
        epochMs: Long = System.currentTimeMillis()
    ): String {
        val safe = studyTitle.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(32)
            .ifBlank { "bridge_report" }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(epochMs))
        return "lemesh_bridge_${safe}_$stamp.png"
    }

    private fun applyAlpha(argb: Int, alphaFrac: Float): Int {
        val a = (alphaFrac.coerceIn(0f, 1f) * 255f).roundToInt()
        return (a shl 24) or (argb and 0x00FFFFFF)
    }

    private fun clipText(text: String, paint: TextPaint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 3 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return text.substring(0, end.coerceAtLeast(1)) + "…"
    }

    private fun buildLayout(text: String, paint: TextPaint, widthPx: Int): StaticLayout {
        return StaticLayout.Builder
            .obtain(text, 0, text.length, paint, widthPx.coerceAtLeast(60))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(2)
            .setLineSpacing(0f, 1.1f)
            .setIncludePad(false)
            .build()
    }

    private fun drawLayoutAt(canvas: Canvas, layout: StaticLayout, x: Float, y: Float) {
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
    }
}
