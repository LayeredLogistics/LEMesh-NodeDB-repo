package us.lemesh.nodedb.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.R
import us.lemesh.nodedb.ui.theme.HorizonTheme
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette

private val GridScrimBackdrop = Color(0xD9090E14)
private val GridLabelWhite = Color(0xFFF8FAFC)

/**
 * 3×2 + 1 visual swatch grid popover anchored beside the top-right GIS cluster for
 * 1-tap selection across all 7 basemap styles, featuring a full-width Tactical Mono RF Overlay tile.
 */
@Composable
fun MapStyleGridPopover(
    selectedStyle: MapBaseStyle,
    previousStyle: MapBaseStyle,
    onSelectStyle: (MapBaseStyle) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    val accent = HorizonTheme.colors.accent
    val gridShape = RoundedCornerShape(12.dp)
    val rows = listOf(
        listOf(MapBaseStyle.DARK_TACTICAL, MapBaseStyle.CLEAN_LIGHT),
        listOf(MapBaseStyle.SATELLITE, MapBaseStyle.HYBRID),
        listOf(MapBaseStyle.TOPO, MapBaseStyle.HIGH_CONTRAST),
        listOf(MapBaseStyle.TERRAIN_RELIEF, MapBaseStyle.DAYLIGHT_CRISP)
    )

    Surface(
        color = palette.level3FloatingHud.copy(alpha = 0.97f),
        shape = gridShape,
        border = BorderStroke(1.dp, palette.cardBorder),
        tonalElevation = 8.dp,
        shadowElevation = 12.dp,
        modifier = modifier.testTag("map_style_grid_popover")
    ) {
        Column(
            modifier = Modifier
                .width(204.dp)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.map_style_popover_title),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textSecondary,
                    maxLines = 1
                )
                Text(
                    text = stringResource(R.string.map_style_flip_hint, previousStyle.badgeCode),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .testTag("map_style_quick_flip_hint")
                )
            }

            rows.forEach { rowStyles ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowStyles.forEach { style ->
                        MapStyleSwatchTile(
                            style = style,
                            selected = style == selectedStyle,
                            onClick = { onSelectStyle(style) }
                        )
                    }
                }
            }

            // Full-width featured RF-overlay basemap tile at the bottom (184.dp x 50.dp)
            TacticalMonoFeaturedTile(
                selected = selectedStyle == MapBaseStyle.TACTICAL_MONO,
                onClick = { onSelectStyle(MapBaseStyle.TACTICAL_MONO) }
            )
        }
    }
}

@Composable
private fun MapStyleSwatchTile(
    style: MapBaseStyle,
    selected: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalTacticalPalette.current
    val accent = HorizonTheme.colors.accent
    val tileShape = RoundedCornerShape(10.dp)
    val tileCd = stringResource(R.string.map_style_tile_cd, style.label)
    Surface(
        color = palette.level2MetricWell,
        shape = tileShape,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) accent else palette.cardBorder
        ),
        modifier = Modifier
            .size(width = 88.dp, height = 62.dp)
            .clip(tileShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = tileCd }
            .testTag("map_style_tile_${style.name.lowercase()}")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            MapStylePreviewCanvas(
                style = style,
                modifier = Modifier.fillMaxSize()
            )

            if (selected) {
                SelectedCheckBadge(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(21.dp)
                    .background(GridScrimBackdrop)
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = style.label,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = GridLabelWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun TacticalMonoFeaturedTile(
    selected: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalTacticalPalette.current
    val accent = HorizonTheme.colors.accent
    val style = MapBaseStyle.TACTICAL_MONO
    val tileShape = RoundedCornerShape(10.dp)
    val tileCd = stringResource(R.string.map_style_tile_cd, style.label)
    Surface(
        color = palette.level2MetricWell,
        shape = tileShape,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) accent else palette.cardBorder
        ),
        modifier = Modifier
            .size(width = 184.dp, height = 50.dp)
            .clip(tileShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = tileCd }
            .testTag("map_style_tile_${style.name.lowercase()}")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            MapStylePreviewCanvas(
                style = style,
                modifier = Modifier.fillMaxSize()
            )

            if (selected) {
                SelectedCheckBadge(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                )
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(22.dp)
                    .background(GridScrimBackdrop)
                    .padding(horizontal = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = style.label,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = GridLabelWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Surface(
                    color = HorizonTheme.colors.accent.copy(alpha = 0.22f),
                    shape = RoundedCornerShape(5.dp),
                    border = BorderStroke(1.dp, HorizonTheme.colors.accent.copy(alpha = 0.65f))
                ) {
                    Text(
                        text = stringResource(R.string.tactical_mono_rf_overlay_badge),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = GridLabelWhite,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectedCheckBadge(modifier: Modifier = Modifier) {
    val horizonColors = HorizonTheme.colors
    Box(
        modifier = modifier
            .size(16.dp)
            .clip(CircleShape)
            .background(horizonColors.accent),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.Check,
            contentDescription = null,
            tint = horizonColors.onAccent,
            modifier = Modifier.size(11.dp)
        )
    }
}
