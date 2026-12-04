package us.lemesh.nodedb.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Unified dark tactical RF instrumentation design tokens for LEMesh Horizon.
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

    val backdrop: Color
        @Composable @ReadOnlyComposable get() = LocalTacticalPalette.current.level0Backdrop
    val surfaceCard: Color
        @Composable @ReadOnlyComposable get() = LocalTacticalPalette.current.level1CardSurface
    val surfaceWell: Color
        @Composable @ReadOnlyComposable get() = LocalTacticalPalette.current.level2MetricWell
    val surfaceHud: Color
        @Composable @ReadOnlyComposable get() = LocalTacticalPalette.current.level3FloatingHud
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
}

object HorizonShapes {
    val CardShape = RoundedCornerShape(12.dp)
    val ControlShape = RoundedCornerShape(8.dp)
    val SheetTopShape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)
}

object HorizonDimens {
    val ScreenMargin = 16.dp
    val HudGap = 12.dp
    val CardPadding = 14.dp
    val BorderWidth = 1.5.dp
    val TickerHeight = 26.dp
    val TopHudHeight = 52.dp
    val TopSubBarHeight = 48.dp
    val NavRailWidth = 64.dp
    val BottomNavHeight = 56.dp
}

fun TextStyle.tnum(): TextStyle = copy(fontFeatureSettings = "tnum")

@Composable
fun HorizonTheme(
    highContrastCabMode: Boolean = false,
    content: @Composable () -> Unit
) {
    LEMeshTheme(
        highContrastCabMode = highContrastCabMode,
        content = content
    )
}
