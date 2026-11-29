package us.lemesh.nodedb.ui

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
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
import us.lemesh.nodedb.data.LidarViewshedEngine
import us.lemesh.nodedb.data.LoraBenchConfig
import us.lemesh.nodedb.data.MapExportEngine
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.MeshtasticChannelUrlCodec
import us.lemesh.nodedb.data.OutreachContactConfig
import us.lemesh.nodedb.data.RelayBridgeEngine
import us.lemesh.nodedb.data.SolarAutonomyEngine
import us.lemesh.nodedb.data.SolarHardwareConfig
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.roundToInt

enum class OutreachCardTheme(val label: String) {
    DAYLIGHT_OUTREACH("Daylight Outreach"),
    DARK_TACTICAL("Dark Tactical")
}

data class BasicSpecCardItem(
    val title: String,
    val detail: String
)

data class SiteSpecCardData(
    val siteName: String,
    val siteBadge: String,
    val coordinatesText: String,
    val mountingHeightText: String,
    val txPowerText: String,
    val antennaGainText: String,
    val linkMarginText: String,
    val zeroSunAutonomyText: String,
    val contactConfig: OutreachContactConfig = OutreachContactConfig(),
    val includeFullRfDetails: Boolean = false
) {
    val basicSpecs: List<BasicSpecCardItem> = listOf(
        BasicSpecCardItem(
            title = "Off-Grid Solar Power",
            detail = "100% Self-Contained Solar + Cold-Weather Battery • 0W Building Power Draw"
        ),
        BasicSpecCardItem(
            title = "License-Free Radio",
            detail = "906.875 MHz ISM LoRa (< 1W) • Zero Permits or Wi-Fi Required"
        ),
        BasicSpecCardItem(
            title = "Local Weather Station",
            detail = "Live Micro-Weather Telemetry (°F Temp, Humidity, Barometric Pressure)"
        ),
        BasicSpecCardItem(
            title = "Non-Invasive Mount",
            detail = "Compact Weatherproof Enclosure • Zero Roof Penetrations"
        )
    )

    companion object {
        fun fromContext(
            selectedNode: MeshNode? = null,
            viewshedState: ViewshedUiState? = null,
            bridgeState: BridgeUiState? = null,
            loraBenchConfig: LoraBenchConfig? = null,
            sandboxConfig: SolarHardwareConfig = SolarHardwareConfig.DEFAULT_SANDBOX,
            contactConfig: OutreachContactConfig = OutreachContactConfig(),
            includeFullRfDetails: Boolean = false
        ): SiteSpecCardData {
            val resolvedSiteName = selectedNode?.displayLongName?.takeIf { it.isNotBlank() }
                ?: viewshedState?.siteLabel?.takeIf { it.isNotBlank() && it != "TX Site" }
                ?: bridgeState?.txLabel?.takeIf { it.isNotBlank() && it != "TX Site" }
                ?: "Proposed Community Relay Site"

            val resolvedBadge = selectedNode?.displayShortName?.takeIf { it.isNotBlank() }
                ?: "PROPOSED HOST SITE"

            val lat = selectedNode?.latitude
                ?: viewshedState?.txLat
                ?: bridgeState?.txLat
            val lon = selectedNode?.longitude
                ?: viewshedState?.txLon
                ?: bridgeState?.txLon
            val groundMeters = selectedNode?.groundElevationMeters
                ?: selectedNode?.altitude?.toDouble()
                ?: viewshedState?.groundElevationMeters
                ?: viewshedState?.currentResult?.groundElevationMeters
                ?: bridgeState?.txGroundElevationMeters
                ?: bridgeState?.currentResult?.txGroundElevationMeters

            val coordsLine = if (lat != null && lon != null) {
                val elevPart = groundMeters?.let { m ->
                    val ft = (m * 3.28084).roundToInt()
                    String.format(Locale.US, " • %d ft (%.0f m) ASL", ft, m)
                } ?: ""
                String.format(Locale.US, "%.5f, %.5f%s", lat, lon, elevPart)
            } else {
                "Site coordinates finalized with property host"
            }

            val heightMeters = selectedNode?.antennaHeightFeet?.let { it * 0.3048 }
                ?: viewshedState?.antennaHeightMeters?.toDouble()
                ?: bridgeState?.txAntennaHeightMeters?.toDouble()
                ?: 3.048
            val heightFeet = selectedNode?.antennaHeightFeet
                ?: (heightMeters * 3.28084)
            val mountingLine = String.format(
                Locale.US,
                "+%.0f ft (%.1f m) AGL",
                heightFeet,
                heightMeters
            )

            val txPowerDbm: Double = selectedNode?.txPowerDbm
                ?: viewshedState?.txPowerDbm?.toDouble()
                ?: bridgeState?.txPowerDbm?.toDouble()
                ?: loraBenchConfig?.txPowerDbm?.toDouble()
                ?: RelayBridgeEngine.DEFAULT_TX_POWER_DBM
            val antennaGainDbi: Double = selectedNode?.antennaGainDbi
                ?: viewshedState?.antennaGainDbi?.toDouble()
                ?: bridgeState?.txAntennaGainDbi?.toDouble()
                ?: loraBenchConfig?.txAntennaGainDbi?.toDouble()
                ?: RelayBridgeEngine.DEFAULT_ANTENNA_GAIN_DBI

            val selectedBridgeCandidate = bridgeState?.currentResult?.let { res ->
                res.topCandidates.getOrNull(bridgeState.selectedCandidateIndex) ?: res.topCandidates.firstOrNull()
            }
            val liveLinkMarginDb: Double = selectedBridgeCandidate?.worstLinkMarginDb
                ?: bridgeState?.currentResult?.directBaseline?.bottleneckLinkMarginDb
                ?: viewshedState?.rxLinkResult?.hop?.linkMarginDb
                ?: run {
                    // Standard 5 km unobstructed 906.875 MHz LoRa reference margin
                    val fspl5Km = 32.45 + 20.0 * log10(906.875) + 20.0 * log10(5.0)
                    val cableLossDb = (loraBenchConfig?.txCableLossDb ?: LidarViewshedEngine.DEFAULT_CABLE_LOSS_DB).toDouble()
                    val rxDbm = txPowerDbm + antennaGainDbi + RelayBridgeEngine.DEFAULT_ANTENNA_GAIN_DBI -
                        cableLossDb - fspl5Km
                    rxDbm - RelayBridgeEngine.DEFAULT_SENSITIVITY_DBM
                }

            val solarConfig = selectedNode?.let { SolarHardwareConfig.fromMeshNode(it) }
                ?: sandboxConfig.normalized()
            val autonomy = SolarAutonomyEngine.evaluate(
                rawConfig = solarConfig,
                latitudeDeg = lat ?: SolarAutonomyEngine.DEFAULT_SANDBOX_LATITUDE
            )

            return SiteSpecCardData(
                siteName = resolvedSiteName,
                siteBadge = resolvedBadge,
                coordinatesText = coordsLine,
                mountingHeightText = mountingLine,
                txPowerText = String.format(Locale.US, "%.0f dBm", txPowerDbm),
                antennaGainText = String.format(Locale.US, "%.1f dBi", antennaGainDbi),
                linkMarginText = String.format(Locale.US, "%+.1f dB", liveLinkMarginDb),
                zeroSunAutonomyText = String.format(Locale.US, "%.1f Days", autonomy.zeroSunSurvivalDays),
                contactConfig = contactConfig,
                includeFullRfDetails = includeFullRfDetails
            )
        }
    }
}

object SiteSpecCardRenderer {

    const val EXPORT_CARD_WIDTH_PX = 1200
    const val BANNER_ASPECT_RATIO = 2.35f
    const val QR_CODE_SIZE_PX = 160

    // Maritime / Great Lakes Card Palette
    const val COLOR_DAYLIGHT_CANVAS = 0xFFF4F8FB.toInt()
    const val COLOR_DAYLIGHT_CARD = 0xFFFFFFFF.toInt()
    const val COLOR_DAYLIGHT_BORDER = 0xFFCBD5E1.toInt()
    const val COLOR_DARK_CANVAS = 0xFF090E14.toInt()
    const val COLOR_DARK_CARD = 0xFF151F2B.toInt()
    const val COLOR_DARK_BORDER = 0xFF283749.toInt()
    const val COLOR_MARITIME_NAVY = 0xFF0F2B46.toInt()
    const val COLOR_BURNT_ORANGE = 0xFFD96B27.toInt()
    const val COLOR_SLATE_BODY = 0xFF1E293B.toInt()
    const val COLOR_SLATE_LABEL = 0xFF475569.toInt()
    const val COLOR_DARK_BODY = 0xFFE2E8F0.toInt()
    const val COLOR_DARK_LABEL = 0xFF94A3B8.toInt()
    const val COLOR_WEB_SKY = 0xFF38BDF8.toInt()
    const val COLOR_FOOTER_MUTED = 0xFFCBD5E1.toInt()

    fun buildPlainTextSummary(data: SiteSpecCardData): String = buildString {
        val org = data.contactConfig.organizationName.ifBlank {
            OutreachContactConfig.DEFAULT_ORGANIZATION_NAME
        }
        appendLine("$org — Site & Host Outreach Summary")
        appendLine("Site: ${data.siteName}")
        appendLine("Location & Ground: ${data.coordinatesText}")
        appendLine("Proposed Mount Height: ${data.mountingHeightText}")
        appendLine()
        appendLine("Technical Overview:")
        data.basicSpecs.forEach { spec ->
            appendLine("- ${spec.title}: ${spec.detail}")
        }
        if (data.includeFullRfDetails) {
            appendLine()
            appendLine("RF & Winter Autonomy Details:")
            appendLine("- TX Power: ${data.txPowerText}")
            appendLine("- Antenna Gain: ${data.antennaGainText}")
            appendLine("- Link Margin: ${data.linkMarginText}")
            appendLine("- Zero-Sun Battery Autonomy: ${data.zeroSunAutonomyText}")
        }
        val cfg = data.contactConfig
        val hasAnyContact = cfg.organizationName.isNotBlank() ||
            cfg.contactName.isNotBlank() ||
            cfg.contactPhone.isNotBlank() ||
            cfg.contactEmail.isNotBlank() ||
            cfg.websiteUrl.isNotBlank() ||
            cfg.tagline.isNotBlank()
        if (hasAnyContact) {
            appendLine()
            appendLine("Contact & Network Information:")
            if (cfg.organizationName.isNotBlank()) appendLine(cfg.organizationName)
            if (cfg.contactName.isNotBlank()) {
                val roleSuffix = if (cfg.contactRole.isNotBlank()) " • ${cfg.contactRole}" else ""
                appendLine("${cfg.contactName}$roleSuffix")
            }
            if (cfg.contactPhone.isNotBlank()) appendLine("Phone: ${cfg.contactPhone}")
            if (cfg.contactEmail.isNotBlank()) appendLine("Email: ${cfg.contactEmail}")
            if (cfg.websiteUrl.isNotBlank()) appendLine("Web: ${cfg.websiteUrl}")
            if (cfg.tagline.isNotBlank()) appendLine(cfg.tagline)
        }
    }.trimEnd()

    fun renderToBitmap(
        context: Context,
        data: SiteSpecCardData,
        theme: OutreachCardTheme = OutreachCardTheme.DAYLIGHT_OUTREACH
    ): Bitmap {
        val width = EXPORT_CARD_WIDTH_PX
        val marginH = 44f
        val contentW = width - marginH * 2f
        val bannerHeight = (width / BANNER_ASPECT_RATIO).roundToInt()

        val isDaylight = theme == OutreachCardTheme.DAYLIGHT_OUTREACH
        val canvasBgColor = if (isDaylight) COLOR_DAYLIGHT_CANVAS else COLOR_DARK_CANVAS
        val cardBgColor = if (isDaylight) COLOR_DAYLIGHT_CARD else COLOR_DARK_CARD
        val cardBorderColor = if (isDaylight) COLOR_DAYLIGHT_BORDER else COLOR_DARK_BORDER
        val headerTitleColor = if (isDaylight) COLOR_MARITIME_NAVY else 0xFFF8FAFC.toInt()
        val bodyTextColor = if (isDaylight) COLOR_SLATE_BODY else COLOR_DARK_BODY
        val labelTextColor = if (isDaylight) COLOR_SLATE_LABEL else COLOR_DARK_LABEL
        val primaryValueColor = if (isDaylight) COLOR_MARITIME_NAVY else 0xFFF8FAFC.toInt()

        // TextPaints (at 1200 px render scale, minimum typography floor >= 22 px for fields,
        // 26 px uppercase headers, 30 px primary spec values, 24 px contact lines)
        val siteBadgePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 22f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            letterSpacing = 0.04f
        }
        val siteTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 32f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val siteSubPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFE2E8F0.toInt()
            textSize = 22f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            fontFeatureSettings = "tnum"
        }
        val siteMountPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFDBA74.toInt()
            textSize = 24f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            fontFeatureSettings = "tnum"
        }
        val sectionKickerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = headerTitleColor
            textSize = 26f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.04f
        }
        val specTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = headerTitleColor
            textSize = 26f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.04f
        }
        val specDetailPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = bodyTextColor
            textSize = 22f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val rfLabelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = labelTextColor
            textSize = 22f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val rfValuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryValueColor
            textSize = 30f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            fontFeatureSettings = "tnum"
        }
        val footerOrgPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_BURNT_ORANGE
            textSize = 22f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.05f
        }
        val footerNamePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 26f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val footerContactPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF8FAFC.toInt()
            textSize = 24f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            fontFeatureSettings = "tnum"
        }
        val footerWebPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_WEB_SKY
            textSize = 24f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val footerTaglinePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_FOOTER_MUTED
            textSize = 20f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val qrLabelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_FOOTER_MUTED
            textSize = 16f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.03f
        }

        // Measure Site & Node Header Strip
        val headerPadH = 30f
        val headerPadV = 24f
        val badgeTextW = siteBadgePaint.measureText(data.siteBadge) + 28f
        val headerLeftW = (contentW - headerPadH * 2f - badgeTextW - 18f).roundToInt().coerceAtLeast(320)
        val siteTitleLayout = buildLayout(data.siteName, siteTitlePaint, headerLeftW)
        val coordsLayout = buildLayout(data.coordinatesText, siteSubPaint, (contentW - headerPadH * 2f).roundToInt())
        val mountLayout = buildLayout("Proposed Mount: ${data.mountingHeightText}", siteMountPaint, (contentW - headerPadH * 2f).roundToInt())
        val siteHeaderHeight = headerPadV * 2f + siteTitleLayout.height + 10f + coordsLayout.height + 8f + mountLayout.height

        // Measure 2x2 Basic Spec Grid
        val gridGap = 24f
        val cardW = (contentW - gridGap) / 2f
        val cardPadL = 26f
        val cardPadR = 22f
        val cardPadV = 22f
        val innerCardW = (cardW - cardPadL - cardPadR).roundToInt().coerceAtLeast(180)
        val specLayouts = data.basicSpecs.map { item ->
            val titleLayout = buildLayout(item.title.uppercase(Locale.US), specTitlePaint, innerCardW)
            val detailLayout = buildLayout(item.detail, specDetailPaint, innerCardW)
            Triple(item, titleLayout, detailLayout)
        }
        val row1H = max(
            cardPadV * 2f + specLayouts[0].second.height + 10f + specLayouts[0].third.height,
            cardPadV * 2f + specLayouts[1].second.height + 10f + specLayouts[1].third.height
        )
        val row2H = max(
            cardPadV * 2f + specLayouts[2].second.height + 10f + specLayouts[2].third.height,
            cardPadV * 2f + specLayouts[3].second.height + 10f + specLayouts[3].third.height
        )

        // Optional Full RF & Winter Autonomy Strip
        val rfStripHeight = if (data.includeFullRfDetails) {
            val rfLabelH = buildLayout("TX POWER", rfLabelPaint, 240).height
            val rfValH = buildLayout(data.txPowerText, rfValuePaint, 240).height
            42f + rfLabelH + 8f + rfValH
        } else 0f

        // Measure Contact Footer
        val cfg = data.contactConfig
        val hasWebsite = cfg.websiteUrl.isNotBlank()
        val qrBlockW = if (hasWebsite) QR_CODE_SIZE_PX + 28f else 0f
        val footerPadH = 30f
        val footerPadV = 26f
        val footerTextW = (contentW - footerPadH * 2f - qrBlockW - if (hasWebsite) 20f else 0f)
            .roundToInt().coerceAtLeast(300)

        val footerLayouts = mutableListOf<Pair<StaticLayout, Float>>()
        if (cfg.organizationName.isNotBlank()) {
            footerLayouts += buildLayout(cfg.organizationName.uppercase(Locale.US), footerOrgPaint, footerTextW) to 8f
        }
        if (cfg.contactName.isNotBlank()) {
            val roleSuffix = if (cfg.contactRole.isNotBlank()) " • ${cfg.contactRole}" else ""
            footerLayouts += buildLayout("${cfg.contactName}$roleSuffix", footerNamePaint, footerTextW) to 10f
        }
        if (cfg.contactPhone.isNotBlank()) {
            footerLayouts += buildLayout("Phone: ${cfg.contactPhone}", footerContactPaint, footerTextW) to 6f
        }
        if (cfg.contactEmail.isNotBlank()) {
            footerLayouts += buildLayout("Email: ${cfg.contactEmail}", footerContactPaint, footerTextW) to 6f
        }
        if (cfg.websiteUrl.isNotBlank()) {
            footerLayouts += buildLayout("Web: ${cfg.websiteUrl}", footerWebPaint, footerTextW) to 10f
        }
        if (cfg.tagline.isNotBlank()) {
            footerLayouts += buildLayout(cfg.tagline, footerTaglinePaint, footerTextW) to 0f
        }
        val textColHeight = footerLayouts.sumOf { (l, gap) -> l.height.toDouble() + gap.toDouble() }.toFloat()
        val qrLabelLayout = if (hasWebsite) buildLayout("SCAN FOR LIVE MAP", qrLabelPaint, QR_CODE_SIZE_PX + 24) else null
        val qrColHeight = if (hasWebsite) QR_CODE_SIZE_PX + 16f + 10f + (qrLabelLayout?.height ?: 20) else 0f
        val footerHeight = footerPadV * 2f + 6f + max(textColHeight, qrColHeight)

        // Assemble total vertical layout (~1620 px in basic mode)
        val sectionKickerLayout = buildLayout("TECHNICAL OVERVIEW", sectionKickerPaint, contentW.roundToInt())
        val gapAfterBanner = 24f
        val gapAfterHeader = 26f
        val gapAfterKicker = 14f
        val gapAfterGrid = 26f
        val gapAfterRf = if (data.includeFullRfDetails) 26f else 0f
        val bottomPad = 32f

        val totalHeight = (
            bannerHeight +
                gapAfterBanner +
                siteHeaderHeight +
                gapAfterHeader +
                sectionKickerLayout.height +
                gapAfterKicker +
                row1H +
                gridGap +
                row2H +
                gapAfterGrid +
                (if (data.includeFullRfDetails) rfStripHeight + gapAfterRf else 0f) +
                footerHeight +
                bottomPad
            ).roundToInt()

        val bitmap = createBitmap(width, totalHeight, Bitmap.Config.ARGB_8888)
        var bannerBmp: Bitmap? = null
        var qrBmp: Bitmap? = null

        try {
            bitmap.eraseColor(canvasBgColor)
            val canvas = Canvas(bitmap)
            canvas.drawColor(canvasBgColor)

            // 1. Full-Bleed Top Banner (zero overlaid text/badges)
            bannerBmp = runCatching {
                BitmapFactory.decodeResource(context.resources, R.drawable.lemesh_banner)
            }.getOrNull()
            if (bannerBmp != null && !bannerBmp.isRecycled) {
                val scale = width.toFloat() / bannerBmp.width.toFloat()
                val scaledH = bannerBmp.height * scale
                val topOffset = ((bannerHeight - scaledH) / 2f).coerceAtMost(0f)
                val dst = RectF(0f, topOffset, width.toFloat(), topOffset + scaledH)
                canvas.save()
                canvas.clipRect(0f, 0f, width.toFloat(), bannerHeight.toFloat())
                canvas.drawBitmap(bannerBmp, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
                canvas.restore()
            } else {
                val fallbackPaint = Paint().apply { color = COLOR_MARITIME_NAVY }
                canvas.drawRect(0f, 0f, width.toFloat(), bannerHeight.toFloat(), fallbackPaint)
            }

            // Orange divider bar cleanly anchoring the bottom of the banner
            val orangePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_BURNT_ORANGE }
            canvas.drawRect(0f, bannerHeight.toFloat() - 5f, width.toFloat(), bannerHeight.toFloat(), orangePaint)

            var y = bannerHeight + gapAfterBanner

            // 2. Site & Node Header Strip
            val headerRect = RectF(marginH, y, width - marginH, y + siteHeaderHeight)
            val navyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_MARITIME_NAVY }
            val cornerR = 20f
            canvas.drawRoundRect(headerRect, cornerR, cornerR, navyPaint)

            // Badge top-right
            val badgeH = 38f
            val badgeRect = RectF(
                headerRect.right - headerPadH - badgeTextW,
                headerRect.top + headerPadV,
                headerRect.right - headerPadH,
                headerRect.top + headerPadV + badgeH
            )
            canvas.drawRoundRect(badgeRect, 10f, 10f, orangePaint)
            val badgeBaseline = badgeRect.centerY() - (siteBadgePaint.descent() + siteBadgePaint.ascent()) / 2f
            canvas.drawText(data.siteBadge, badgeRect.left + 14f, badgeBaseline, siteBadgePaint)

            drawLayoutAt(canvas, siteTitleLayout, headerRect.left + headerPadH, headerRect.top + headerPadV)
            val coordsY = headerRect.top + headerPadV + siteTitleLayout.height + 10f
            drawLayoutAt(canvas, coordsLayout, headerRect.left + headerPadH, coordsY)
            val mountY = coordsY + coordsLayout.height + 8f
            drawLayoutAt(canvas, mountLayout, headerRect.left + headerPadH, mountY)

            y += siteHeaderHeight + gapAfterHeader

            // 3. Section Kicker
            drawLayoutAt(canvas, sectionKickerLayout, marginH, y)
            canvas.drawRect(
                marginH + sectionKickerPaint.measureText("TECHNICAL OVERVIEW") + 20f,
                y + sectionKickerLayout.height / 2f - 2f,
                width - marginH,
                y + sectionKickerLayout.height / 2f + 2f,
                orangePaint.apply { alpha = 180 }
            )
            orangePaint.alpha = 255
            y += sectionKickerLayout.height + gapAfterKicker

            // 4. 2x2 Grid of Host-Friendly Technical Specifications
            val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cardBgColor }
            val cardStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = cardBorderColor
                style = Paint.Style.STROKE
                strokeWidth = 3f
            }

            fun drawSpecCard(
                left: Float,
                top: Float,
                height: Float,
                titleLayout: StaticLayout,
                detailLayout: StaticLayout
            ) {
                val rect = RectF(left, top, left + cardW, top + height)
                canvas.drawRoundRect(rect, cornerR, cornerR, cardPaint)
                canvas.save()
                val clip = Path().apply { addRoundRect(rect, cornerR, cornerR, Path.Direction.CW) }
                canvas.clipPath(clip)
                canvas.drawRect(rect.left, rect.top, rect.left + 8f, rect.bottom, orangePaint)
                canvas.restore()
                canvas.drawRoundRect(rect, cornerR, cornerR, cardStrokePaint)

                drawLayoutAt(canvas, titleLayout, rect.left + cardPadL, rect.top + cardPadV)
                drawLayoutAt(canvas, detailLayout, rect.left + cardPadL, rect.top + cardPadV + titleLayout.height + 10f)
            }

            drawSpecCard(marginH, y, row1H, specLayouts[0].second, specLayouts[0].third)
            drawSpecCard(marginH + cardW + gridGap, y, row1H, specLayouts[1].second, specLayouts[1].third)
            y += row1H + gridGap
            drawSpecCard(marginH, y, row2H, specLayouts[2].second, specLayouts[2].third)
            drawSpecCard(marginH + cardW + gridGap, y, row2H, specLayouts[3].second, specLayouts[3].third)
            y += row2H + gapAfterGrid

            // 5. Optional Full RF & Winter Autonomy Strip
            if (data.includeFullRfDetails) {
                val rfRect = RectF(marginH, y, width - marginH, y + rfStripHeight)
                canvas.drawRoundRect(rfRect, cornerR, cornerR, cardPaint)
                canvas.drawRoundRect(rfRect, cornerR, cornerR, cardStrokePaint)
                val rfItems = listOf(
                    "TX POWER" to data.txPowerText,
                    "ANTENNA GAIN" to data.antennaGainText,
                    "LINK MARGIN" to data.linkMarginText,
                    "ZERO-SUN AUTONOMY" to data.zeroSunAutonomyText
                )
                val colW = contentW / rfItems.size
                rfItems.forEachIndexed { idx, (lbl, value) ->
                    val colX = rfRect.left + idx * colW + 22f
                    val colMaxW = (colW - 32f).roundToInt().coerceAtLeast(100)
                    val lLayout = buildLayout(lbl, rfLabelPaint, colMaxW)
                    val vLayout = buildLayout(value, rfValuePaint, colMaxW)
                    drawLayoutAt(canvas, lLayout, colX, rfRect.top + 20f)
                    drawLayoutAt(canvas, vLayout, colX, rfRect.top + 20f + lLayout.height + 8f)
                    if (idx > 0) {
                        val divPaint = Paint().apply {
                            color = cardBorderColor
                            strokeWidth = 2f
                        }
                        canvas.drawLine(
                            rfRect.left + idx * colW,
                            rfRect.top + 18f,
                            rfRect.left + idx * colW,
                            rfRect.bottom - 18f,
                            divPaint
                        )
                    }
                }
                y += rfStripHeight + gapAfterRf
            }

            // 6. Contact & Network Information Footer Card
            val footerRect = RectF(marginH, y, width - marginH, y + footerHeight)
            canvas.drawRoundRect(footerRect, cornerR, cornerR, navyPaint)
            canvas.save()
            val footerClip = Path().apply { addRoundRect(footerRect, cornerR, cornerR, Path.Direction.CW) }
            canvas.clipPath(footerClip)
            canvas.drawRect(footerRect.left, footerRect.top, footerRect.right, footerRect.top + 6f, orangePaint)
            canvas.restore()

            var fy = footerRect.top + 6f + footerPadV
            footerLayouts.forEach { (layout, gap) ->
                drawLayoutAt(canvas, layout, footerRect.left + footerPadH, fy)
                fy += layout.height + gap
            }

            if (hasWebsite) {
                val qrBoxSize = QR_CODE_SIZE_PX + 16f
                val qrLeft = footerRect.right - footerPadH - qrBoxSize
                val qrTop = footerRect.top + 6f + footerPadV
                val qrBoxRect = RectF(qrLeft, qrTop, qrLeft + qrBoxSize, qrTop + qrBoxSize)
                val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
                canvas.drawRoundRect(qrBoxRect, 12f, 12f, whitePaint)

                qrBmp = runCatching {
                    MeshtasticChannelUrlCodec.generateQrBitmap(cfg.websiteUrl, QR_CODE_SIZE_PX)
                }.getOrNull()
                if (qrBmp != null && !qrBmp.isRecycled) {
                    val qrDst = RectF(
                        qrLeft + 8f,
                        qrTop + 8f,
                        qrLeft + 8f + QR_CODE_SIZE_PX,
                        qrTop + 8f + QR_CODE_SIZE_PX
                    )
                    canvas.drawBitmap(qrBmp, null, qrDst, Paint(Paint.FILTER_BITMAP_FLAG))
                }
                qrLabelLayout?.let { labelLayout ->
                    val labelX = qrBoxRect.centerX() - labelLayout.width / 2f
                    drawLayoutAt(canvas, labelLayout, labelX, qrBoxRect.bottom + 10f)
                }
            }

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
            if (qrBmp != null && !qrBmp.isRecycled) {
                qrBmp.recycle()
            }
        }
    }

    suspend fun shareCardPng(
        context: Context,
        data: SiteSpecCardData,
        theme: OutreachCardTheme
    ): Result<Unit> {
        val fileName = suggestedCardFilename(data.siteName)
        val bytesResult = withContext(Dispatchers.Default) {
            runCatching {
                val bitmap = renderToBitmap(context, data, theme)
                try {
                    MapExportEngine.encodeBitmapToPngBytes(bitmap)
                } finally {
                    if (!bitmap.isRecycled) bitmap.recycle()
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
                title = "Share Site & Host Outreach Card"
            )
        }
    }

    suspend fun saveCardToPhotos(
        context: Context,
        data: SiteSpecCardData,
        theme: OutreachCardTheme
    ): Result<Uri> {
        val fileName = suggestedCardFilename(data.siteName)
        val bytesResult = withContext(Dispatchers.Default) {
            runCatching {
                val bitmap = renderToBitmap(context, data, theme)
                try {
                    MapExportEngine.encodeBitmapToPngBytes(bitmap)
                } finally {
                    if (!bitmap.isRecycled) bitmap.recycle()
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

    fun suggestedCardFilename(siteName: String, epochMs: Long = System.currentTimeMillis()): String {
        val safe = siteName.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(28)
            .ifBlank { "site" }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(epochMs))
        return "lemesh_outreach_${safe}_$stamp.png"
    }

    private fun buildLayout(text: String, paint: TextPaint, widthPx: Int): StaticLayout {
        return StaticLayout.Builder
            .obtain(text, 0, text.length, paint, widthPx.coerceAtLeast(60))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1.12f)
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
