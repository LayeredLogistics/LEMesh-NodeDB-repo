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
    val mutedBar: Color = Color(0xFF475569)
)

val StandardTacticalPalette = TacticalColorPalette(
    isHighContrastCabMode = false,
    level0Backdrop = Color(0xFF090E14),
    level1CardSurface = Color(0xFF151F2B),
    level2MetricWell = Color(0xFF1E2B3A),
    level3FloatingHud = Color(0xF7101822),
    cardBorder = Color(0xFF283749),
    hudBorder = Color(0xFF334155),
    wellBorder = Color(0xFF2C3E52),
    cardBorderWidth = 1.dp,
    hudBorderWidth = 1.dp,
    textPrimary = Color(0xFFF8FAFC),
    textSecondary = Color(0xFFCBD5E1),
    textUnitSuffix = Color(0xFF94A3B8),
    textMuted = Color(0xFF94A3B8),
    chatIncomingContainer = Color(0xFF1A2634),
    chatIncomingBorder = Color(0xFF2E3F52),
    chatOutgoingContainer = Color(0xFF13313D),
    chatOutgoingBorder = Color(0xFF234E5E),
    chatReceiptPillBg = Color(0xFF0D151E)
)

val HighContrastCabTacticalPalette = TacticalColorPalette(
    isHighContrastCabMode = true,
    level0Backdrop = Color(0xFF060A0F),
    level1CardSurface = Color(0xFF192534),
    level2MetricWell = Color(0xFF243447),
    level3FloatingHud = Color(0xFC0E1620),
    cardBorder = Color(0xFF3B4D63),
    hudBorder = Color(0xFF475569),
    wellBorder = Color(0xFF3E526A),
    cardBorderWidth = 1.5.dp,
    hudBorderWidth = 1.5.dp,
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFE2E8F0),
    textUnitSuffix = Color(0xFFCBD5E1),
    textMuted = Color(0xFFCBD5E1),
    chatIncomingContainer = Color(0xFF202F40),
    chatIncomingBorder = Color(0xFF3B4D63),
    chatOutgoingContainer = Color(0xFF173D4C),
    chatOutgoingBorder = Color(0xFF2E6175),
    chatReceiptPillBg = Color(0xFF0A1119)
)

val LocalTacticalPalette = staticCompositionLocalOf { StandardTacticalPalette }

private val METRIC_UNIT_REGEX = Regex(
    pattern = """(?<=[0-9°])\s*(°F|°C|dBm|dB|Wh/d|Wh|hPa|mAh|MHz|kHz|bps|m/s|ms|lx|ASL|km|mi|mA|ft|°|%|V|W|A|m|h|s|d)(?=$|[\s/•),])"""
)

/**
 * Formats a metric string so unit suffixes (`dB`, `dBm`, `V`, `mA`, `°F`, `%`, `km`, `mAh`, `hPa`,
 * `ASL`, `Wh/d`, etc.) render slightly smaller and dimmed (`textUnitSuffix`), keeping the
 * numerical hero figure sharp and instantly scannable.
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
    val unitStyle = SpanStyle(
        color = unitColor,
        fontWeight = FontWeight.Medium,
        fontSize = unitFontSize ?: TextUnit.Unspecified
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
    unitFontSize: TextUnit = 11.sp
): AnnotatedString = buildAnnotatedString {
    append(valueText)
    if (unitText.isNotEmpty()) {
        withStyle(
            SpanStyle(
                color = unitColor,
                fontWeight = FontWeight.Medium,
                fontSize = unitFontSize
            )
        ) {
            append(unitText)
        }
    }
}
