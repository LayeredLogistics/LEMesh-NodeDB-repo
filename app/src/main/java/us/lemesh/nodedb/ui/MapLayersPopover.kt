package us.lemesh.nodedb.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.LocationTrackingMode
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.tnum

/**
 * Single focused home for Live Overlays and Travel GPS Mode, anchored from
 * [MapControlPill]'s Layers button without duplicating basemap selectors or BLE alerts.
 */
@Composable
fun MapLayersPopover(
    isChUtilHeatmapEnabled: Boolean,
    onToggleChUtilHeatmap: () -> Unit,
    isNeighborLinksEnabled: Boolean,
    onToggleNeighborLinks: () -> Unit,
    surveyTrailPointCount: Int,
    onClearDriveTestTrail: () -> Unit,
    isRangeTestActive: Boolean,
    onTriggerRangeTestTx: () -> Unit,
    isTerrainGridEnabled: Boolean,
    onToggleTerrainGrid: () -> Unit,
    isCommunityCoverageEnabled: Boolean = false,
    onToggleCommunityCoverage: () -> Unit = {},
    locationTrackingMode: LocationTrackingMode,
    onSelectLocationTrackingMode: (LocationTrackingMode) -> Unit,
    showZoomButtons: Boolean = true,
    onToggleShowZoomButtons: () -> Unit = {},
    showRfSightlines: Boolean = false,
    onToggleRfSightlines: () -> Unit = {},
    showTraceroutesLayer: Boolean = false,
    onToggleTraceroutesLayer: () -> Unit = {},
    onOpenMapStyle: () -> Unit = {},
    onOpenTopology3d: () -> Unit = {},
    onOpenSavedRfLayers: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    val popoverShape = RoundedCornerShape(12.dp)

    Surface(
        color = palette.level3FloatingHud.copy(alpha = 0.97f),
        shape = popoverShape,
        border = BorderStroke(1.dp, palette.cardBorder),
        tonalElevation = 8.dp,
        shadowElevation = 12.dp,
        modifier = modifier
            .widthIn(min = 256.dp, max = 310.dp)
            .testTag("map_layers_popover")
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onOpenMapStyle,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("map_style_preview_button")
            ) { Text("Map style") }
            OutlinedButton(
                onClick = onOpenTopology3d,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("topology_3d_toggle")
            ) { Text("3D topology") }
            OutlinedButton(
                onClick = onOpenSavedRfLayers,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("layers_popover_saved_rf")
            ) { Text("Saved RF layers") }

            Text(
                text = stringResource(R.string.layers_popover_overlays_title),
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.7.sp,
                color = palette.textSecondary
            )

            LayersOverlaySwitchRow(
                icon = Icons.Rounded.GraphicEq,
                label = stringResource(R.string.context_menu_chutil_heatmap),
                checked = isChUtilHeatmapEnabled,
                accentColor = HorizonColors.snrMarginal,
                onToggle = onToggleChUtilHeatmap,
                testTag = "layers_popover_chutil_heatmap"
            )

            LayersOverlaySwitchRow(
                icon = Icons.Rounded.Route,
                label = "Sightlines",
                checked = showRfSightlines,
                accentColor = HorizonColors.accent,
                onToggle = onToggleRfSightlines,
                testTag = "layers_popover_sightlines"
            )

            LayersOverlaySwitchRow(
                icon = Icons.Rounded.Route,
                label = "Traceroutes",
                checked = showTraceroutesLayer,
                accentColor = HorizonColors.accent,
                onToggle = onToggleTraceroutesLayer,
                testTag = "layers_popover_traceroutes"
            )

            LayersOverlaySwitchRow(
                icon = Icons.Rounded.Hub,
                label = stringResource(R.string.layers_neighbor_links),
                checked = isNeighborLinksEnabled,
                accentColor = HorizonColors.accent,
                onToggle = onToggleNeighborLinks,
                testTag = "layers_popover_neighbor_links"
            )

            LayersOverlaySwitchRow(
                icon = Icons.Rounded.GridOn,
                label = stringResource(R.string.layers_terrain_grid),
                checked = isTerrainGridEnabled,
                accentColor = HorizonColors.accent,
                onToggle = onToggleTerrainGrid,
                testTag = "layers_popover_terrain_grid"
            )

            LayersOverlaySwitchRow(
                icon = Icons.Rounded.GridOn,
                label = "Community coverage",
                checked = isCommunityCoverageEnabled,
                accentColor = HorizonColors.accent,
                onToggle = onToggleCommunityCoverage,
                testTag = "layers_popover_community_coverage"
            )

            // Drive-Test Trail row + Clear button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.level2MetricWell)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Route,
                    contentDescription = null,
                    tint = if (surveyTrailPointCount > 0) HorizonColors.snrStrong else palette.textMuted,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.layers_drive_test_trail),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.layers_drive_test_pts, surveyTrailPointCount),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        style = MaterialTheme.typography.labelSmall.tnum(),
                        color = palette.textSecondary,
                        maxLines = 1
                    )
                }
                OutlinedButton(
                    onClick = onClearDriveTestTrail,
                    enabled = surveyTrailPointCount > 0,
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    border = BorderStroke(
                        1.dp,
                        if (surveyTrailPointCount > 0) HorizonColors.snrMarginal.copy(alpha = 0.7f) else palette.wellBorder
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = palette.level1CardSurface,
                        contentColor = if (surveyTrailPointCount > 0) HorizonColors.snrMarginal else palette.textMuted
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("layers_popover_clear_trail")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteSweep,
                        contentDescription = stringResource(R.string.clear_trail_button),
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.layers_clear_short),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Safety-interlocked Range Test TX trigger
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.level2MetricWell)
                    .clickable(onClick = onTriggerRangeTestTx)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("layers_popover_range_test_tx"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Radar,
                    contentDescription = null,
                    tint = if (isRangeTestActive) HorizonColors.snrWeak else HorizonColors.snrMarginal,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.range_test_menu_label),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    color = if (isRangeTestActive) {
                        HorizonColors.snrWeak.copy(alpha = 0.22f)
                    } else {
                        HorizonColors.snrMarginal.copy(alpha = 0.14f)
                    },
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isRangeTestActive) HorizonColors.snrWeak else HorizonColors.snrMarginal.copy(alpha = 0.5f)
                    )
                ) {
                    Text(
                        text = if (isRangeTestActive) "ACTIVE" else "ARM",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isRangeTestActive) HorizonColors.snrWeak else HorizonColors.snrMarginal,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }

            HorizontalDivider(color = palette.cardBorder.copy(alpha = 0.7f))

            Text(
                text = stringResource(R.string.tracking_mode_label).uppercase(),
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.7.sp,
                color = palette.textSecondary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LocationTrackingMode.entries.forEach { mode ->
                    val selected = mode == locationTrackingMode
                    val labelRes = when (mode) {
                        LocationTrackingMode.AUTO_MOTION -> R.string.tracking_mode_auto_motion
                        LocationTrackingMode.ALWAYS_1HZ -> R.string.tracking_mode_always_1hz
                        LocationTrackingMode.RADIO_GPS_ONLY -> R.string.tracking_mode_radio_gps
                    }
                    val accent = when (mode) {
                        LocationTrackingMode.AUTO_MOTION -> HorizonColors.snrStrong
                        LocationTrackingMode.ALWAYS_1HZ -> HorizonColors.accent
                        LocationTrackingMode.RADIO_GPS_ONLY -> HorizonColors.snrMarginal
                    }
                    Surface(
                        onClick = { onSelectLocationTrackingMode(mode) },
                        color = if (selected) accent.copy(alpha = 0.20f) else palette.level2MetricWell,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(
                            1.dp,
                            if (selected) accent else palette.wellBorder
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("layers_popover_gps_${mode.name.lowercase()}")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(labelRes),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) accent else palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = palette.cardBorder.copy(alpha = 0.7f))

            LayersOverlaySwitchRow(
                icon = Icons.Rounded.ZoomIn,
                label = stringResource(R.string.show_zoom_buttons_label),
                checked = showZoomButtons,
                accentColor = HorizonColors.accent,
                onToggle = onToggleShowZoomButtons,
                testTag = "layers_popover_show_zoom_rocker"
            )
        }
    }
}

@Composable
private fun LayersOverlaySwitchRow(
    icon: ImageVector,
    label: String,
    checked: Boolean,
    accentColor: Color,
    onToggle: () -> Unit,
    testTag: String
) {
    val palette = LocalTacticalPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(palette.level2MetricWell)
            .clickable(onClick = onToggle)
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (checked) accentColor else palette.textMuted,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = { onToggle() },
            colors = SwitchDefaults.colors(
                checkedThumbColor = palette.level0Backdrop,
                checkedTrackColor = accentColor,
                uncheckedThumbColor = palette.textSecondary,
                uncheckedTrackColor = palette.level1CardSurface
            ),
            modifier = Modifier.minimumInteractiveComponentSize()
        )
    }
}
