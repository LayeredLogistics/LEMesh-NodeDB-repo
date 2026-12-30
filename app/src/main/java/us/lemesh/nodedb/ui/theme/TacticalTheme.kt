package us.lemesh.nodedb.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 4-Step Tonal Elevation Palette for LEMesh Horizon.
 *
 * Strictly enforces tonal separation across:
 * - Level 0: Canvas / Sheet Backdrop (deepest)
 * - Level 1: Primary Card Surface
 * - Level 2: Nested Well / Sub-Container (brighter inner panel)
 * - Level 3: Floating HUD Overlay / Popover / Header Bar
 */
@Immutable
data class TacticalColorPalette(
    val isHighContrastCabMode: Boolean,
    val level0Backdrop: Color,
    val level1CardSurface: Color,
    val level2MetricWell: Color,
    val level3FloatingHud: Color,
    val cardBorder: Color,
    val hudBorder: Color,
    val wellBorder: Color,
    val cardBorderWidth: Dp,
    val hudBorderWidth: Dp,
    val textPrimary: Color,
    val textSecondary: Color,
    val textUnitSuffix: Color,
    val textMuted: Color,
    val chatIncomingContainer: Color,
    val chatIncomingBorder: Color,
    val chatOutgoingContainer: Color,
    val chatOutgoingBorder: Color,
    val chatReceiptPillBg: Color,
    val emerald: Color = NodeDirectGreen,
    val amber: Color = NodeSelfAmber,
    val crimson: Color = AlertErrorRed,
    val cyan: Color = SightlineMultiHopCyan,
    val mutedBar: Color = Color(0xFF475569),
    val isDark: Boolean = true,
    val onAccent: Color = Color(0xFF041016)
)

val StandardTacticalPalette = TacticalColorPalette(
    isHighContrastCabMode = false,
    level0Backdrop = Color(0xFF061018),
    level1CardSurface = Color(0xFF10202C),
    level2MetricWell = Color(0xFF0A1720),
    level3FloatingHud = Color(0xF70C1C28),
    cardBorder = Color(0xFF2C4A5E),
    hudBorder = Color(0xFF35586C),
    wellBorder = Color(0xFF1E3646),
    cardBorderWidth = 1.5.dp,
    hudBorderWidth = 1.5.dp,
    textPrimary = Color(0xFFF3FAFD),
    textSecondary = Color(0xFFC5D7E4),
    textUnitSuffix = Color(0xFF8AA3B5),
    textMuted = Color(0xFF8AA3B5),
    chatIncomingContainer = Color(0xFF10202C),
    chatIncomingBorder = Color(0xFF2C4A5E),
    chatOutgoingContainer = Color(0xFF0E3340),
    chatOutgoingBorder = Color(0xFF1F6A7C),
    chatReceiptPillBg = Color(0xFF0A1720)
)

val HighContrastCabTacticalPalette = TacticalColorPalette(
    isHighContrastCabMode = true,
    level0Backdrop = Color(0xFF03090E),
    level1CardSurface = Color(0xFF173044),
    level2MetricWell = Color(0xFF0C1C28),
    level3FloatingHud = Color(0xFC07141C),
    cardBorder = Color(0xFF4A6D84),
    hudBorder = Color(0xFF4A6D84),
    wellBorder = Color(0xFF3A5A70),
    cardBorderWidth = 2.dp,
    hudBorderWidth = 2.dp,
    textPrimary = Color(0xFFF3FAFD),
    textSecondary = Color(0xFFC5D7E4),
    textUnitSuffix = Color(0xFFC5D7E4),
    textMuted = Color(0xFFC5D7E4),
    chatIncomingContainer = Color(0xFF173044),
    chatIncomingBorder = Color(0xFF4A6D84),
    chatOutgoingContainer = Color(0xFF134554),
    chatOutgoingBorder = Color(0xFF2E7A8C),
    chatReceiptPillBg = Color(0xFF08141C)
)

fun HorizonColorScheme.toTacticalPalette(highContrastCabMode: Boolean): TacticalColorPalette {
    if (isDark && accentPreset == AccentPreset.CYAN && !oledBlack) {
        return if (highContrastCabMode) HighContrastCabTacticalPalette else StandardTacticalPalette
    }
    return if (isDark) {
        val base = if (highContrastCabMode) HighContrastCabTacticalPalette else StandardTacticalPalette
        base.copy(
            level0Backdrop = backdrop,
            level1CardSurface = cardSurface,
            level2MetricWell = recessedWell,
            level3FloatingHud = if (oledBlack) Color(0xFA05080C) else base.level3FloatingHud,
            cardBorder = border,
            hudBorder = hudBorder,
            wellBorder = wellBorder,
            textPrimary = textPrimary,
            textSecondary = textSecondary,
            textUnitSuffix = textSecondary,
            textMuted = textMuted,
            emerald = snrStrong,
            amber = snrMarginal,
            crimson = snrWeak,
            cyan = accent,
            chatOutgoingContainer = accent.copy(alpha = 0.16f),
            chatOutgoingBorder = accent.copy(alpha = 0.55f),
            chatReceiptPillBg = recessedWell,
            isDark = true,
            onAccent = onAccent
        )
    } else {
        TacticalColorPalette(
            isHighContrastCabMode = highContrastCabMode,
            level0Backdrop = backdrop,
            level1CardSurface = cardSurface,
            level2MetricWell = recessedWell,
            level3FloatingHud = hudScrim,
            cardBorder = border,
            hudBorder = hudBorder,
            wellBorder = wellBorder,
            cardBorderWidth = if (highContrastCabMode) 2.dp else 1.5.dp,
            hudBorderWidth = if (highContrastCabMode) 2.dp else 1.5.dp,
            textPrimary = textPrimary,
            textSecondary = textSecondary,
            textUnitSuffix = textSecondary,
            textMuted = textMuted,
            chatIncomingContainer = cardSurface,
            chatIncomingBorder = border,
            chatOutgoingContainer = accent.copy(alpha = 0.12f),
            chatOutgoingBorder = accent.copy(alpha = 0.45f),
            chatReceiptPillBg = recessedWell,
            emerald = snrStrong,
            amber = snrMarginal,
            crimson = snrWeak,
            cyan = accent,
            mutedBar = Color(0xFF64748B),
            isDark = false,
            onAccent = onAccent
        )
    }
}

val LocalTacticalPalette = staticCompositionLocalOf { StandardTacticalPalette }

private val METRIC_UNIT_REGEX = Regex(
    pattern = """(?<=[0-9°])\s*(°F|°C|dBm|dB|Wh/d|Wh|hPa|mAh|MHz|kHz|bps|m/s|ms|lx|ASL|km|mi|mA|ft|°|%|V|W|A|m|h|s|d)(?=$|[\s/•),])"""
)

/**
 * Formats a metric string so unit suffixes (`dB`, `dBm`, `V`, `mA`, `°F`, `%`, `km`, `mAh`, `hPa`,
 * `ASL`, `Wh/d`, etc.) render clearly (`textUnitSuffix`), keeping the numerical hero figure sharp
 * and instantly scannable.
 */
fun formatMetricAnnotatedString(
    text: String,
    unitColor: Color,
    unitFontSize: TextUnit? = null,
    valueColor: Color = Color.Unspecified
): AnnotatedString {
    if (text.isEmpty() || text == "--") {
        return AnnotatedString(text)
    }
    val matches = METRIC_UNIT_REGEX.findAll(text).toList()
    if (matches.isEmpty()) {
        return AnnotatedString(text)
    }
    val resolvedUnitSize = if (unitFontSize != null && unitFontSize != TextUnit.Unspecified) {
        unitFontSize.value.coerceAtLeast(12f).sp
    } else {
        TextUnit.Unspecified
    }
    val unitStyle = SpanStyle(
        color = unitColor,
        fontWeight = FontWeight.Medium,
        fontSize = resolvedUnitSize
    )
    return buildAnnotatedString {
        var cursor = 0
        for (match in matches) {
            if (match.range.first > cursor) {
                val numSegment = text.substring(cursor, match.range.first)
                if (valueColor != Color.Unspecified) {
                    withStyle(SpanStyle(color = valueColor)) {
                        append(numSegment)
                    }
                } else {
                    append(numSegment)
                }
            }
            withStyle(unitStyle) {
                append(match.value)
            }
            cursor = match.range.last + 1
        }
        if (cursor < text.length) {
            val tail = text.substring(cursor)
            if (valueColor != Color.Unspecified) {
                withStyle(SpanStyle(color = valueColor)) {
                    append(tail)
                }
            } else {
                append(tail)
            }
        }
    }
}

/**
 * Convenience builder when value and unit are already separate strings.
 */
fun buildMetricUnitAnnotatedString(
    valueText: String,
    unitText: String,
    unitColor: Color,
    unitFontSize: TextUnit = 12.sp
): AnnotatedString = buildAnnotatedString {
    append(valueText)
    if (unitText.isNotEmpty()) {
        val safeSize = if (unitFontSize != TextUnit.Unspecified) {
            unitFontSize.value.coerceAtLeast(12f).sp
        } else {
            12.sp
        }
        withStyle(
            SpanStyle(
                color = unitColor,
                fontWeight = FontWeight.Medium,
                fontSize = safeSize
            )
        ) {
            append(unitText)
        }
    }
}
