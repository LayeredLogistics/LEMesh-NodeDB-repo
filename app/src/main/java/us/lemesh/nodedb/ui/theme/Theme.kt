package us.lemesh.nodedb.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.dp

private fun buildHorizonDarkColorScheme(
    horizon: HorizonColorScheme,
    palette: TacticalColorPalette
) = darkColorScheme(
    primary = horizon.accent,
    onPrimary = horizon.onAccent,
    primaryContainer = horizon.recessedWell,
    onPrimaryContainer = horizon.textPrimary,
    secondary = horizon.snrStrong,
    onSecondary = horizon.onAccent,
    secondaryContainer = horizon.recessedWell,
    onSecondaryContainer = horizon.textPrimary,
    tertiary = horizon.snrMarginal,
    onTertiary = horizon.onAccent,
    background = palette.level0Backdrop,
    onBackground = palette.textPrimary,
    surface = palette.level1CardSurface,
    onSurface = palette.textPrimary,
    surfaceVariant = palette.level2MetricWell,
    onSurfaceVariant = palette.textSecondary,
    outline = palette.cardBorder,
    outlineVariant = palette.hudBorder,
    error = horizon.snrWeak,
    onError = palette.textPrimary
)

private fun buildHorizonLightColorScheme(
    horizon: HorizonColorScheme,
    palette: TacticalColorPalette
) = lightColorScheme(
    primary = horizon.accent,
    onPrimary = horizon.onAccent,
    primaryContainer = horizon.recessedWell,
    onPrimaryContainer = horizon.textPrimary,
    secondary = horizon.snrStrong,
    onSecondary = horizon.onAccent,
    secondaryContainer = horizon.recessedWell,
    onSecondaryContainer = horizon.textPrimary,
    tertiary = horizon.snrMarginal,
    onTertiary = horizon.onAccent,
    background = palette.level0Backdrop,
    onBackground = palette.textPrimary,
    surface = palette.level1CardSurface,
    onSurface = palette.textPrimary,
    surfaceVariant = palette.level2MetricWell,
    onSurfaceVariant = palette.textSecondary,
    outline = palette.cardBorder,
    outlineVariant = palette.hudBorder,
    error = horizon.snrWeak,
    onError = horizon.onAccent
)

val TacticalShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun LEMeshTheme(
    highContrastCabMode: Boolean = false,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    accentPreset: AccentPreset = AccentPreset.CYAN,
    oledBlack: Boolean = false,
    flashIntensity: FlashIntensity = FlashIntensity.FULL,
    content: @Composable () -> Unit
) {
    val isDark = resolveIsDarkTheme(themeMode)
    val horizonColors = if (isDark) {
        darkHorizonColors(
            accentPreset = accentPreset,
            oledBlack = oledBlack,
            highContrastCabMode = highContrastCabMode,
            themeMode = themeMode
        )
    } else {
        lightHorizonColors(
            accentPreset = accentPreset,
            highContrastCabMode = highContrastCabMode,
            themeMode = themeMode
        )
    }
    val palette = horizonColors.toTacticalPalette(highContrastCabMode = highContrastCabMode)
    val colorScheme = if (isDark) {
        buildHorizonDarkColorScheme(horizonColors, palette)
    } else {
        buildHorizonLightColorScheme(horizonColors, palette)
    }
    val typography = scaledTypography(highContrastCabMode = highContrastCabMode)
    CompositionLocalProvider(
        LocalHorizonColors provides horizonColors,
        LocalTacticalPalette provides palette,
        LocalFlashIntensity provides flashIntensity,
        LocalHighContrastCabMode provides highContrastCabMode
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = TacticalShapes,
            content = content
        )
    }
}

