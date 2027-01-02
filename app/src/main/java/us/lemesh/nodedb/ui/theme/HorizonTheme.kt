package us.lemesh.nodedb.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class ThemeMode(val id: String, val label: String) {
    SYSTEM("system", "System"),
    DARK("dark", "Dark"),
    LIGHT("light", "Light");

    companion object {
        fun fromId(raw: String?): ThemeMode = entries.firstOrNull { it.id == raw } ?: SYSTEM
    }
}

enum class AccentPreset(val id: String, val label: String) {
    CYAN("cyan", "Cyan"),
    EMERALD("emerald", "Emerald"),
    AMBER("amber", "Amber"),
    TACTICAL_ORANGE("tactical_orange", "Orange");

    companion object {
        fun fromId(raw: String?): AccentPreset = entries.firstOrNull { it.id == raw } ?: CYAN
    }
}

enum class FlashIntensity(val id: String, val label: String) {
    FULL("full", "Full"),
    SUBTLE("subtle", "Subtle"),
    OFF("off", "Off");

    companion object {
        fun fromId(raw: String?): FlashIntensity = entries.firstOrNull { it.id == raw } ?: FULL
    }
}

@Immutable
data class HorizonColorScheme(
    val isDark: Boolean,
    val oledBlack: Boolean,
    val themeMode: ThemeMode,
    val accentPreset: AccentPreset,
    val backdrop: Color,
    val cardSurface: Color,
    val recessedWell: Color,
    val hudScrim: Color,
    val border: Color,
    val hudBorder: Color,
    val wellBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val onAccent: Color,
    val snrStrong: Color,
    val snrMarginal: Color,
    val snrWeak: Color,
    val navChrome: Color,
    val terrainFill: Color,
    val raySlate: Color
)

fun AccentPreset.darkAccentColor(): Color = when (this) {
    AccentPreset.CYAN -> Color(0xFF3ED6EA)
    AccentPreset.EMERALD -> Color(0xFF2EE59A)
    AccentPreset.AMBER -> Color(0xFFF5B942)
    AccentPreset.TACTICAL_ORANGE -> Color(0xFFFF8A3D)
}

fun AccentPreset.lightAccentColor(): Color = when (this) {
    AccentPreset.CYAN -> Color(0xFF0B7C96)
    AccentPreset.EMERALD -> Color(0xFF0F7A4A)
    AccentPreset.AMBER -> Color(0xFF9A6700)
    AccentPreset.TACTICAL_ORANGE -> Color(0xFFC2410C)
}

fun AccentPreset.swatchColor(isDark: Boolean): Color =
    if (isDark) darkAccentColor() else lightAccentColor()

fun darkHorizonColors(
    accentPreset: AccentPreset = AccentPreset.CYAN,
    oledBlack: Boolean = false,
    highContrastCabMode: Boolean = false,
    themeMode: ThemeMode = ThemeMode.SYSTEM
): HorizonColorScheme = HorizonColorScheme(
    isDark = true,
    oledBlack = oledBlack,
    themeMode = themeMode,
    accentPreset = accentPreset,
    backdrop = when {
        oledBlack -> Color(0xFF000000)
        highContrastCabMode -> Color(0xFF03090E)
        else -> Color(0xFF061018)
    },
    cardSurface = if (highContrastCabMode) Color(0xFF173044) else Color(0xFF10202C),
    recessedWell = if (highContrastCabMode) Color(0xFF0C1C28) else Color(0xFF0A1720),
    hudScrim = when {
        oledBlack -> Color(0xEB000000)
        highContrastCabMode -> Color(0xFC07141C)
        else -> Color(0xEB061018)
    },
    border = if (highContrastCabMode) Color(0xFF4A6D84) else Color(0xFF2C4A5E),
    hudBorder = if (highContrastCabMode) Color(0xFF4A6D84) else Color(0xFF35586C),
    wellBorder = if (highContrastCabMode) Color(0xFF3A5A70) else Color(0xFF1E3646),
    textPrimary = Color(0xFFF3FAFD),
    textSecondary = Color(0xFFC5D7E4),
    textMuted = if (highContrastCabMode) Color(0xFFE7F2F8) else Color(0xFF8AA3B5),
    accent = accentPreset.darkAccentColor(),
    onAccent = Color(0xFF041016),
    snrStrong = Color(0xFF2EE59A),
    snrMarginal = Color(0xFFF5B942),
    snrWeak = Color(0xFFFF5A6E),
    navChrome = if (oledBlack) Color(0xFF000000) else Color(0xFF08141C),
    terrainFill = Color(0xFF1A3040),
    raySlate = Color(0xFFC5D7E4)
)

fun lightHorizonColors(
    accentPreset: AccentPreset = AccentPreset.CYAN,
    highContrastCabMode: Boolean = false,
    themeMode: ThemeMode = ThemeMode.LIGHT
): HorizonColorScheme = HorizonColorScheme(
    isDark = false,
    oledBlack = false,
    themeMode = themeMode,
    accentPreset = accentPreset,
    backdrop = if (highContrastCabMode) Color(0xFFF7FBFD) else Color(0xFFF3F7FA),
    cardSurface = Color(0xFFFFFFFF),
    recessedWell = if (highContrastCabMode) Color(0xFFE4EEF4) else Color(0xFFE7F0F5),
    hudScrim = Color(0xF7FFFFFF),
    border = if (highContrastCabMode) Color(0xFF1E3A4C) else Color(0xFF7F9AAB),
    hudBorder = if (highContrastCabMode) Color(0xFF163044) else Color(0xFF6E8B9C),
    wellBorder = if (highContrastCabMode) Color(0xFF1E3A4C) else Color(0xFF5E7C8C),
    textPrimary = Color(0xFF07141C),
    textSecondary = if (highContrastCabMode) Color(0xFF0B1C28) else Color(0xFF1C3646),
    textMuted = if (highContrastCabMode) Color(0xFF0B1C28) else Color(0xFF2C4A5C),
    accent = accentPreset.lightAccentColor(),
    onAccent = Color(0xFFFFFFFF),
    snrStrong = Color(0xFF0B6B40),
    snrMarginal = Color(0xFF8A5A00),
    snrWeak = Color(0xFFB42332),
    navChrome = Color(0xFFFFFFFF),
    terrainFill = Color(0xFFD5E3EC),
    raySlate = Color(0xFF1C3646)
)

val LocalHorizonColors = staticCompositionLocalOf {
    darkHorizonColors(accentPreset = AccentPreset.CYAN, oledBlack = false)
}

val LocalFlashIntensity = staticCompositionLocalOf { FlashIntensity.FULL }

val LocalHighContrastCabMode = staticCompositionLocalOf { false }

object HorizonTheme {
    val colors: HorizonColorScheme
        @Composable @ReadOnlyComposable get() = LocalHorizonColors.current

    val flashIntensity: FlashIntensity
        @Composable @ReadOnlyComposable get() = LocalFlashIntensity.current

    val isHighContrastCabMode: Boolean
        @Composable @ReadOnlyComposable get() = LocalHighContrastCabMode.current

    val minTouchTarget: Dp
        @Composable @ReadOnlyComposable get() = if (LocalHighContrastCabMode.current) 56.dp else 48.dp

    val minFontSp: Float
        @Composable @ReadOnlyComposable get() = if (LocalHighContrastCabMode.current) 16f else 12f
}

/**
 * Dual-theme RF instrumentation design tokens for LEMesh Horizon.
 * Static vals are kept for non-@Composable callers and legacy unit tests;
 * lowercase/semantic properties resolve dynamically from [LocalHorizonColors] / [LocalTacticalPalette].
 */
object HorizonColors {
    val Canvas: Color = TacticalCanvas
    val SurfaceHud: Color = TacticalSurface.copy(alpha = 0.94f)
    val SurfaceSolid: Color = TacticalSurface
    val SurfaceElevated: Color = TacticalSurfaceElevated
    val NavChrome: Color = NavChromeSurface
    val BorderHairline: Color = TacticalOutline
    val Emerald: Color = NodeDirectGreen
    val Cyan: Color = SightlineMultiHopCyan
    val Amber: Color = NodeSelfAmber
    val Crimson: Color = AlertErrorRed
    val TextMain: Color = TextPrimary
    val TextSub: Color = TextSecondary
    val TextDim: Color = TextMuted
    val TerrainFill: Color = TerrainSilhouetteFill
    val RayLight: Color = LosRaySlate

    val isDark: Boolean
        @Composable @ReadOnlyComposable get() = LocalHorizonColors.current.isDark
    val backdrop: Color
        @Composable @ReadOnlyComposable get() = LocalTacticalPalette.current.level0Backdrop
    val surfaceCard: Color
        @Composable @ReadOnlyComposable get() = LocalTacticalPalette.current.level1CardSurface
    val surfaceWell: Color
        @Composable @ReadOnlyComposable get() = LocalTacticalPalette.current.level2MetricWell
    val surfaceHud: Color
        @Composable @ReadOnlyComposable get() = LocalTacticalPalette.current.level3FloatingHud
    val hudScrim: Color
        @Composable @ReadOnlyComposable get() = LocalHorizonColors.current.hudScrim
    val borderCard: Color
        @Composable @ReadOnlyComposable get() = LocalTacticalPalette.current.cardBorder
    val borderHud: Color
        @Composable @ReadOnlyComposable get() = LocalTacticalPalette.current.hudBorder
    val borderWell: Color
        @Composable @ReadOnlyComposable get() = LocalTacticalPalette.current.wellBorder
    val borderWidthCard: Dp
        @Composable @ReadOnlyComposable get() = LocalTacticalPalette.current.cardBorderWidth
    val borderWidthHud: Dp
        @Composable @ReadOnlyComposable get() = LocalTacticalPalette.current.hudBorderWidth
    val textMain: Color
        @Composable @ReadOnlyComposable get() = LocalTacticalPalette.current.textPrimary
    val textSub: Color
        @Composable @ReadOnlyComposable get() = LocalTacticalPalette.current.textSecondary
    val textUnit: Color
        @Composable @ReadOnlyComposable get() = LocalTacticalPalette.current.textUnitSuffix
    val textDim: Color
        @Composable @ReadOnlyComposable get() = LocalTacticalPalette.current.textMuted
    val accent: Color
        @Composable @ReadOnlyComposable get() = LocalHorizonColors.current.accent
    val onAccent: Color
        @Composable @ReadOnlyComposable get() = LocalHorizonColors.current.onAccent
    val snrStrong: Color
        @Composable @ReadOnlyComposable get() = LocalHorizonColors.current.snrStrong
    val snrMarginal: Color
        @Composable @ReadOnlyComposable get() = LocalHorizonColors.current.snrMarginal
    val snrWeak: Color
        @Composable @ReadOnlyComposable get() = LocalHorizonColors.current.snrWeak
    val navChrome: Color
        @Composable @ReadOnlyComposable get() = LocalHorizonColors.current.navChrome
    val terrainFill: Color
        @Composable @ReadOnlyComposable get() = LocalHorizonColors.current.terrainFill
    val rayLight: Color
        @Composable @ReadOnlyComposable get() = LocalHorizonColors.current.raySlate
}

object HorizonShapes {
    val CardShape = RoundedCornerShape(16.dp)
    val ControlShape = RoundedCornerShape(10.dp)
    val ChipShape = RoundedCornerShape(999.dp)
    val SheetTopShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    val WellShape = RoundedCornerShape(12.dp)
}

object HorizonDimens {
    val SpaceXs = 4.dp
    val SpaceSm = 8.dp
    val SpaceMd = 12.dp
    val SpaceLg = 16.dp
    val SpaceXl = 24.dp
    val ScreenMargin = 16.dp
    val HudGap = 12.dp
    val CardPadding = 12.dp
    val BorderWidth = 1.dp
    val TickerHeight = 26.dp
    val TopHudHeight = 52.dp
    val TopSubBarHeight = 48.dp
    val NavRailWidth = 68.dp
    val BottomNavHeight = 64.dp
    val CoverMinTouch = 48.dp
    val ExpandedDetailPane = 360.dp
}

fun TextStyle.tnum(): TextStyle = copy(fontFeatureSettings = "tnum")

@Composable
fun resolveIsDarkTheme(themeMode: ThemeMode): Boolean = when (themeMode) {
    ThemeMode.DARK -> true
    ThemeMode.LIGHT -> false
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
}

@Composable
fun HorizonTheme(
    highContrastCabMode: Boolean = false,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    accentPreset: AccentPreset = AccentPreset.CYAN,
    oledBlack: Boolean = false,
    flashIntensity: FlashIntensity = FlashIntensity.FULL,
    content: @Composable () -> Unit
) {
    LEMeshTheme(
        highContrastCabMode = highContrastCabMode,
        themeMode = themeMode,
        accentPreset = accentPreset,
        oledBlack = oledBlack,
        flashIntensity = flashIntensity,
        content = content
    )
}

