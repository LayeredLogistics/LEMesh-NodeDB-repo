package us.lemesh.nodedb.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.dp

private fun buildTacticalDarkColorScheme(palette: TacticalColorPalette) = darkColorScheme(
    primary = NodeDirectGreen,
    onPrimary = palette.level0Backdrop,
    primaryContainer = palette.level2MetricWell,
    onPrimaryContainer = palette.textPrimary,
    secondary = NodeMultiHopSky,
    onSecondary = palette.level0Backdrop,
    secondaryContainer = palette.level2MetricWell,
    onSecondaryContainer = palette.textPrimary,
    tertiary = NodeSelfAmber,
    onTertiary = palette.level0Backdrop,
    background = palette.level0Backdrop,
    onBackground = palette.textPrimary,
    surface = palette.level1CardSurface,
    onSurface = palette.textPrimary,
    surfaceVariant = palette.level2MetricWell,
    onSurfaceVariant = palette.textSecondary,
    outline = palette.cardBorder,
    outlineVariant = palette.hudBorder,
    error = AlertErrorRed,
    onError = palette.textPrimary
)

val TacticalShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(12.dp)
)

@Composable
fun LEMeshTheme(
    highContrastCabMode: Boolean = false,
    content: @Composable () -> Unit
) {
    val palette = if (highContrastCabMode) HighContrastCabTacticalPalette else StandardTacticalPalette
    val colorScheme = buildTacticalDarkColorScheme(palette)
    CompositionLocalProvider(LocalTacticalPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = TacticalShapes,
            content = content
        )
    }
}
