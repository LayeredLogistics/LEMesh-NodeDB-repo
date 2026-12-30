package us.lemesh.nodedb.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.AggregateCoverageResult
import us.lemesh.nodedb.data.LAYER_TINT_PALETTE
import us.lemesh.nodedb.data.LayerRenderMode
import us.lemesh.nodedb.data.SavedViewshedLayer
import us.lemesh.nodedb.ui.state.OverlayContinuityMode
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.formatMetricAnnotatedString
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SaveViewshedLayerDialog(
    initialName: String,
    initialTintArgb: Int,
    onDismiss: () -> Unit,
    onConfirmSave: (name: String, tintColorArgb: Int, renderMode: LayerRenderMode) -> Unit
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var selectedTint by remember(initialTintArgb) { mutableIntStateOf(initialTintArgb) }
    var selectedMode by remember { mutableStateOf(LayerRenderMode.TINT) }
    val palette = LocalTacticalPalette.current

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.level3FloatingHud,
        titleContentColor = palette.textPrimary,
        textContentColor = palette.textSecondary,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Layers,
                    contentDescription = null,
                    tint = HorizonColors.snrStrong,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.save_layer_dialog_title),
                    style = MaterialTheme.typography.titleMedium
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.save_layer_name_label)) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.textPrimary),
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = palette.level1CardSurface,
                        unfocusedContainerColor = palette.level1CardSurface,
                        focusedBorderColor = HorizonColors.snrStrong,
                        unfocusedBorderColor = palette.cardBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save_layer_name_input")
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.save_layer_tint_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textSecondary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LAYER_TINT_PALETTE.forEachIndexed { idx, argb ->
                            val isSelected = selectedTint == argb
                            val swatchColor = Color(argb)
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable { selectedTint = argb }
                                    .padding(6.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .border(
                                        width = if (isSelected) 2.5.dp else 1.dp,
                                        color = if (isSelected) palette.textPrimary else palette.cardBorder,
                                        shape = CircleShape
                                    )
                                    .testTag("layer_tint_swatch_$idx"),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    val checkTint = if (
                                        (swatchColor.red * 0.299f + swatchColor.green * 0.587f + swatchColor.blue * 0.114f) > 0.5f
                                    ) {
                                        Color(0xFF070B10)
                                    } else {
                                        Color.White
                                    }
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Selected color",
                                        tint = checkTint,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.save_layer_mode_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedMode == LayerRenderMode.TINT,
                            onClick = { selectedMode = LayerRenderMode.TINT },
                            label = {
                                Text(
                                    text = stringResource(R.string.mode_distinct_tint),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(Color(selectedTint))
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = palette.level2MetricWell,
                                labelColor = palette.textSecondary,
                                selectedContainerColor = Color(selectedTint).copy(alpha = 0.22f),
                                selectedLabelColor = palette.textPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("save_layer_mode_tint")
                        )
                        FilterChip(
                            selected = selectedMode == LayerRenderMode.RSSI,
                            onClick = { selectedMode = LayerRenderMode.RSSI },
                            label = {
                                Text(
                                    text = stringResource(R.string.mode_rssi_heatmap),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = palette.level2MetricWell,
                                labelColor = palette.textSecondary,
                                selectedContainerColor = HorizonColors.accent.copy(alpha = 0.22f),
                                selectedLabelColor = HorizonColors.accent
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("save_layer_mode_rssi")
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmSave(name.trim(), selectedTint, selectedMode) },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = HorizonColors.snrStrong,
                    contentColor = palette.onAccent
                ),
                modifier = Modifier.testTag("confirm_save_layer_button")
            ) {
                Text(
                    text = stringResource(R.string.action_save),
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_save_layer_button")
            ) {
                Text(
                    text = stringResource(R.string.action_cancel),
                    color = palette.textSecondary
                )
            }
        }
    )
}

data class AggregateCoverageSheetConfig(
    val isEnabled: Boolean,
    val radiusKm: Int,
    val mastHeightMeters: Double,
    val eligibleRfNodeCount: Int,
    val isLoading: Boolean,
    val progressDone: Int,
    val progressTotal: Int,
    val isStale: Boolean,
    val errorMessage: String?,
    val result: AggregateCoverageResult?,
    val onToggleEnabled: () -> Unit,
    val onRadiusChange: (Int) -> Unit,
    val onMastHeightChange: (Double) -> Unit,
    val onRefresh: () -> Unit,
    val onCancelCompute: () -> Unit,
    val onDismissError: () -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedViewshedLayersSheet(
    layers: List<SavedViewshedLayer>,
    overlayOpacity: Float,
    onOpacityChange: (Float) -> Unit,
    onToggleEnabled: (String) -> Unit,
    onToggleRenderMode: (String) -> Unit,
    onDeleteLayer: (String) -> Unit,
    onDismiss: () -> Unit,
    aggregateConfig: AggregateCoverageSheetConfig? = null,
    overlayContinuityMode: OverlayContinuityMode = OverlayContinuityMode.KEEP_NODEDB_WITH_RF,
    onSelectOverlayContinuityMode: ((OverlayContinuityMode) -> Unit)? = null,
    neighborLinksEnabled: Boolean = false,
    onToggleNeighborLinks: (() -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var pendingDeleteLayer by remember { mutableStateOf<SavedViewshedLayer?>(null) }
    val enabledCount = layers.count { it.isEnabled }
    val showOpacitySlider = layers.isNotEmpty() || aggregateConfig != null
    val palette = LocalTacticalPalette.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.level0Backdrop,
        contentColor = palette.textPrimary,
        modifier = Modifier
            .statusBarsPadding()
            .displayCutoutPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Layers,
                        contentDescription = null,
                        tint = HorizonColors.accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.saved_layers_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary
                        )
                        Text(
                            text = "$enabledCount of ${layers.size} active on map",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = if (enabledCount > 0) HorizonColors.snrStrong else palette.textSecondary
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_saved_layers_sheet")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close layers sheet",
                        tint = palette.textSecondary
                    )
                }
            }

            if (onSelectOverlayContinuityMode != null) {
                OverlayContinuityCard(
                    selectedMode = overlayContinuityMode,
                    onSelectMode = onSelectOverlayContinuityMode
                )
            }

            if (aggregateConfig != null) {
                AggregateCoverageControlCard(config = aggregateConfig)
            }

            if (onToggleNeighborLinks != null) {
                Surface(
                    color = palette.level1CardSurface,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            palette.cardBorderWidth,
                            if (neighborLinksEnabled) HorizonColors.snrStrong.copy(alpha = 0.55f) else palette.cardBorder,
                            RoundedCornerShape(12.dp)
                        )
                        .clickable(onClick = onToggleNeighborLinks)
                        .testTag("chip_neighbor_links")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.layers_neighbor_links),
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.textPrimary
                            )
                            Text(
                                text = stringResource(R.string.layers_neighbor_links_sub),
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary
                            )
                        }
                        Switch(
                            checked = neighborLinksEnabled,
                            onCheckedChange = { onToggleNeighborLinks() },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = palette.onAccent,
                                checkedTrackColor = HorizonColors.snrStrong
                            )
                        )
                    }
                }
            }

            if (showOpacitySlider) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Overlay Opacity",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textSecondary
                        )
                        Text(
                            text = "${(overlayOpacity * 100).roundToInt()}%",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = palette.textPrimary
                        )
                    }
                    Slider(
                        value = overlayOpacity.coerceIn(0.1f, 0.95f),
                        onValueChange = onOpacityChange,
                        valueRange = 0.1f..0.95f,
                        colors = SliderDefaults.colors(
                            thumbColor = HorizonColors.snrStrong,
                            activeTrackColor = HorizonColors.snrStrong,
                            inactiveTrackColor = palette.cardBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("node_map_layers_opacity_slider")
                    )
                }
            }

            if (layers.isEmpty()) {
                SavedLayersEmptyState(compact = aggregateConfig != null)
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 8.dp)
                ) {
                    items(layers, key = { it.id }) { layer ->
                        SavedLayerCard(
                            layer = layer,
                            onToggleEnabled = { onToggleEnabled(layer.id) },
                            onToggleRenderMode = { onToggleRenderMode(layer.id) },
                            onRequestDelete = { pendingDeleteLayer = layer }
                        )
                    }
                }
            }
        }
    }

    pendingDeleteLayer?.let { target ->
        DeleteLayerConfirmationDialog(
            layerName = target.name,
            onConfirm = {
                pendingDeleteLayer = null
                onDeleteLayer(target.id)
            },
            onDismiss = { pendingDeleteLayer = null }
        )
    }
}

@Composable
private fun OverlayContinuityCard(
    selectedMode: OverlayContinuityMode,
    onSelectMode: (OverlayContinuityMode) -> Unit
) {
    val palette = LocalTacticalPalette.current
    Surface(
        color = palette.level1CardSurface,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(palette.cardBorderWidth, palette.cardBorder, RoundedCornerShape(12.dp))
            .testTag("overlay_continuity_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = stringResource(R.string.overlay_continuity_title),
                style = MaterialTheme.typography.titleSmall,
                color = palette.textPrimary
            )
            Text(
                text = selectedMode.subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedMode == OverlayContinuityMode.KEEP_NODEDB_WITH_RF,
                    onClick = { onSelectMode(OverlayContinuityMode.KEEP_NODEDB_WITH_RF) },
                    label = {
                        Text(
                            text = stringResource(R.string.overlay_continuity_keep_nodedb),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = palette.level2MetricWell,
                        labelColor = palette.textSecondary,
                        selectedContainerColor = HorizonColors.snrStrong.copy(alpha = 0.22f),
                        selectedLabelColor = HorizonColors.snrStrong
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("continuity_keep_nodedb")
                )
                FilterChip(
                    selected = selectedMode == OverlayContinuityMode.ACTIVE_MODE_ONLY,
                    onClick = { onSelectMode(OverlayContinuityMode.ACTIVE_MODE_ONLY) },
                    label = {
                        Text(
                            text = stringResource(R.string.overlay_continuity_active_only),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = palette.level2MetricWell,
                        labelColor = palette.textSecondary,
                        selectedContainerColor = HorizonColors.accent.copy(alpha = 0.22f),
                        selectedLabelColor = HorizonColors.accent
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("continuity_active_only")
                )
            }
        }
    }
}

@Composable
private fun AggregateCoverageControlCard(
    config: AggregateCoverageSheetConfig
) {
    val radiusOptions = listOf(5, 10, 15, 25)
    val mastOptions = listOf(2.0, 10.0, 20.0)
    val isActive = config.isEnabled
    val palette = LocalTacticalPalette.current

    Surface(
        color = palette.level1CardSurface,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = palette.cardBorderWidth,
                color = if (isActive) HorizonColors.snrStrong.copy(alpha = 0.65f) else palette.cardBorder,
                shape = RoundedCornerShape(12.dp)
            )
            .testTag("aggregate_coverage_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Waves,
                        contentDescription = null,
                        tint = if (isActive) HorizonColors.snrStrong else HorizonColors.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.aggregate_coverage_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.textPrimary
                        )
                        Text(
                            text = if (config.eligibleRfNodeCount > 0) {
                                "${config.eligibleRfNodeCount} active RF GPS nodes"
                            } else {
                                stringResource(R.string.aggregate_coverage_empty_hint)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Switch(
                    checked = isActive,
                    onCheckedChange = { config.onToggleEnabled() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = palette.onAccent,
                        checkedTrackColor = HorizonColors.snrStrong,
                        uncheckedThumbColor = palette.textSecondary,
                        uncheckedTrackColor = palette.level0Backdrop
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("aggregate_coverage_switch")
                )
            }

            if (config.isLoading) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = HorizonColors.snrStrong,
                            strokeWidth = 2.dp
                        )
                        Text(
                            text = "${stringResource(R.string.aggregate_coverage_computing)} ${config.progressDone}/${config.progressTotal}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = HorizonColors.snrStrong
                        )
                    }
                    TextButton(
                        onClick = config.onCancelCompute,
                        modifier = Modifier.testTag("aggregate_coverage_cancel")
                    ) {
                        Text(stringResource(R.string.action_cancel), color = palette.textSecondary)
                    }
                }
            }

            if (config.errorMessage != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(HorizonColors.snrWeak.copy(alpha = 0.16f))
                        .border(1.dp, HorizonColors.snrWeak.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = config.errorMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = config.onDismissError,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Dismiss error",
                            tint = palette.textPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            config.result?.takeIf { isActive }?.let { res ->
                val capNote = if (res.skippedCapCount > 0) " (top ${res.contributingNodeCount})" else ""
                val summaryStr = String.format(
                    Locale.US,
                    "%d nodes%s • %.1f km² • peak %.0f dBm • %d ms",
                    res.contributingNodeCount,
                    capNote,
                    res.estimatedCoveredAreaKm2,
                    res.peakRssiDbm,
                    res.computeTimeMs
                )
                Text(
                    text = formatMetricAnnotatedString(
                        text = summaryStr,
                        unitColor = palette.textUnitSuffix
                    ),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    color = if (config.isStale) HorizonColors.snrMarginal else HorizonColors.snrStrong
                )
            }

            if (isActive && config.isStale && !config.isLoading) {
                Text(
                    text = stringResource(R.string.aggregate_coverage_stale_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = HorizonColors.snrMarginal
                )
            }

            // Radius Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stringResource(R.string.aggregate_coverage_radius_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary
                )
                radiusOptions.forEach { km ->
                    val selected = config.radiusKm == km
                    FilterChip(
                        selected = selected,
                        onClick = { config.onRadiusChange(km) },
                        label = {
                            Text(
                                text = "${km}km",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = palette.level2MetricWell,
                            labelColor = palette.textSecondary,
                            selectedContainerColor = HorizonColors.accent.copy(alpha = 0.22f),
                            selectedLabelColor = HorizonColors.accent
                        ),
                        modifier = Modifier.testTag("aggregate_radius_chip_$km")
                    )
                }
            }

            // Mast Height Chips + Refresh Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.aggregate_coverage_mast_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary
                    )
                    mastOptions.forEach { mastM ->
                        val selected = kotlin.math.abs(config.mastHeightMeters - mastM) < 0.2
                        val labelInt = mastM.roundToInt()
                        FilterChip(
                            selected = selected,
                            onClick = { config.onMastHeightChange(mastM) },
                            label = {
                                Text(
                                    text = "${labelInt}m",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = palette.level2MetricWell,
                                labelColor = palette.textSecondary,
                                selectedContainerColor = HorizonColors.snrStrong.copy(alpha = 0.22f),
                                selectedLabelColor = HorizonColors.snrStrong
                            ),
                            modifier = Modifier.testTag("aggregate_mast_chip_$labelInt")
                        )
                    }
                }

                if (isActive) {
                    Spacer(modifier = Modifier.width(6.dp))
                    OutlinedButton(
                        onClick = config.onRefresh,
                        enabled = !config.isLoading && config.eligibleRfNodeCount > 0,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("aggregate_coverage_refresh")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.aggregate_coverage_refresh),
                            tint = HorizonColors.accent,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.aggregate_coverage_refresh),
                            style = MaterialTheme.typography.labelSmall,
                            color = HorizonColors.accent
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedLayerCard(
    layer: SavedViewshedLayer,
    onToggleEnabled: () -> Unit,
    onToggleRenderMode: () -> Unit,
    onRequestDelete: () -> Unit
) {
    val palette = LocalTacticalPalette.current
    val tintColor = Color(layer.tintColorArgb)
    val isTintMode = layer.renderMode == LayerRenderMode.TINT

    TacticalStatusCard(
        statusBarColor = if (layer.isEnabled) tintColor else palette.mutedBar,
        borderColor = if (layer.isEnabled) tintColor.copy(alpha = 0.55f) else palette.cardBorder,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("saved_layer_card_${layer.id}")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .then(
                            if (isTintMode) {
                                Modifier.background(tintColor)
                            } else {
                                Modifier.background(
                                    Brush.linearGradient(
                                        listOf(
                                            HorizonColors.snrStrong,
                                            HorizonColors.accent,
                                            HorizonColors.snrMarginal
                                        )
                                    )
                                )
                            }
                        )
                        .border(1.dp, palette.textPrimary.copy(alpha = 0.4f), CircleShape)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = layer.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (layer.isEnabled) palette.textPrimary else palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val layerMetricsText = String.format(
                        Locale.US,
                        "%dm AGL • %dkm • %.1f km² • %.1fkm clear",
                        layer.antennaHeightMeters.roundToInt(),
                        layer.radiusKm,
                        layer.coveredAreaKm2,
                        layer.maxUnobstructedRangeKm
                    )
                    Text(
                        text = formatMetricAnnotatedString(
                            text = layerMetricsText,
                            unitColor = palette.textUnitSuffix
                        ),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Switch(
                    checked = layer.isEnabled,
                    onCheckedChange = { onToggleEnabled() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = palette.onAccent,
                        checkedTrackColor = HorizonColors.snrStrong,
                        uncheckedThumbColor = palette.textSecondary,
                        uncheckedTrackColor = palette.level2MetricWell
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("layer_enable_switch_${layer.id}")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                FilterChip(
                    selected = isTintMode,
                    onClick = onToggleRenderMode,
                    label = {
                        Text(
                            text = if (isTintMode) "Mode: Tint" else "Mode: RSSI",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Palette,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = palette.level2MetricWell,
                        labelColor = HorizonColors.accent,
                        iconColor = HorizonColors.accent,
                        selectedContainerColor = tintColor.copy(alpha = 0.2f),
                        selectedLabelColor = tintColor,
                        selectedLeadingIconColor = tintColor
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("layer_mode_toggle_${layer.id}")
                )

                IconButton(
                    onClick = onRequestDelete,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("layer_delete_button_${layer.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Delete layer ${layer.name}",
                        tint = HorizonColors.snrWeak
                    )
                }
            }
        }
    }
}

@Composable
private fun SavedLayersEmptyState(compact: Boolean) {
    val palette = LocalTacticalPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.level1CardSurface)
            .border(1.dp, palette.cardBorder, RoundedCornerShape(10.dp))
            .padding(if (compact) 10.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.Radar,
            contentDescription = null,
            tint = palette.textMuted,
            modifier = Modifier.size(if (compact) 20.dp else 28.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column {
            Text(
                text = stringResource(R.string.saved_layers_empty_title),
                style = MaterialTheme.typography.labelLarge,
                color = palette.textPrimary
            )
            Text(
                text = stringResource(R.string.saved_layers_empty_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary
            )
        }
    }
}

@Composable
private fun DeleteLayerConfirmationDialog(
    layerName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalTacticalPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.level3FloatingHud,
        titleContentColor = palette.textPrimary,
        textContentColor = palette.textSecondary,
        title = {
            Text(
                text = stringResource(R.string.delete_layer_confirm_title),
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            Text(
                text = "\"$layerName\" — ${stringResource(R.string.delete_layer_confirm_message)}",
                style = MaterialTheme.typography.bodySmall
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = HorizonColors.snrWeak,
                    contentColor = HorizonColors.onAccent
                ),
                modifier = Modifier.testTag("confirm_delete_layer_button")
            ) {
                Text(stringResource(R.string.action_delete), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = palette.textSecondary)
            }
        }
    )
}
