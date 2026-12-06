package us.lemesh.nodedb.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.LocationSearching
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.data.ConnectedRadioRfProfile
import us.lemesh.nodedb.data.HardwarePowerDefaults
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.FadeMarginPreset
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.NodeTemplateEntity
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.formatMetricAnnotatedString
import us.lemesh.nodedb.ui.theme.tnum
import java.util.Locale
import kotlin.math.roundToInt

enum class PinPlacementMode {
    NONE,
    PLACE_TX,
    PLACE_RX
}

/**
 * One-tap Seasonal Clutter & Lake-Effect Storm Fade Margin selector synced globally
 * across Viewshed, Bridge Finder, LoS, and Aggregate Coverage via RfEnvironmentStateHolder.
 */
@Composable
fun PropagationFadeMarginStrip(
    selectedPreset: FadeMarginPreset,
    onSelectPreset: (FadeMarginPreset) -> Unit,
    testTagPrefix: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.fade_margin_section_title),
                style = MaterialTheme.typography.labelMedium,
                color = HorizonColors.textSub
            )
            Text(
                text = if (selectedPreset.fadeMarginDb > 0.0) {
                    String.format(Locale.US, "+%.0f dB margin", selectedPreset.fadeMarginDb)
                } else {
                    "0 dB clear"
                },
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = when (selectedPreset) {
                    FadeMarginPreset.WINTER_CLEAR -> HorizonColors.snrStrong
                    FadeMarginPreset.SUMMER_CANOPY -> HorizonColors.snrMarginal
                    FadeMarginPreset.LAKE_EFFECT_SQUALL -> HorizonColors.snrWeak
                }
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FadeMarginPreset.entries.forEach { preset ->
                val accent = when (preset) {
                    FadeMarginPreset.WINTER_CLEAR -> HorizonColors.snrStrong
                    FadeMarginPreset.SUMMER_CANOPY -> HorizonColors.snrMarginal
                    FadeMarginPreset.LAKE_EFFECT_SQUALL -> HorizonColors.snrWeak
                }
                val isSelected = preset == selectedPreset
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectPreset(preset) },
                    label = {
                        Text(
                            text = preset.shortLabel,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = HorizonColors.surfaceWell,
                        labelColor = HorizonColors.textSub,
                        selectedContainerColor = accent.copy(alpha = 0.22f),
                        selectedLabelColor = accent
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isSelected,
                        borderColor = HorizonColors.borderCard,
                        selectedBorderColor = accent.copy(alpha = 0.75f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("${testTagPrefix}_fade_preset_${preset.name.lowercase(Locale.US)}")
                )
            }
        }
    }
}

@Composable
fun RfBaseLayerSelectorChipRow(
    baseLayer: MapBaseLayer,
    testTagPrefix: String,
    onSelectBaseLayer: (MapBaseLayer) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MapBaseLayer.entries.forEach { layer ->
                FilterChip(
                    selected = layer == baseLayer,
                    onClick = { onSelectBaseLayer(layer) },
                    label = {
                        Text(
                            text = layer.displayName,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = HorizonColors.surfaceWell,
                        labelColor = HorizonColors.textSub,
                        selectedContainerColor = HorizonColors.snrStrong.copy(alpha = 0.22f),
                        selectedLabelColor = HorizonColors.snrStrong
                    ),
                    modifier = Modifier.testTag("${testTagPrefix}_base_layer_${layer.name.lowercase()}")
                )
            }
        }
        if (baseLayer.requiresCartoKey && !isCartoKeyConfigured()) {
            Text(
                text = "Set CARTO_API_KEY in AI Studio Secrets for CARTO basemap tiles.",
                style = MaterialTheme.typography.labelSmall,
                color = HorizonColors.snrMarginal,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
fun PinPlacementControlCluster(
    placementMode: PinPlacementMode,
    hasTxSet: Boolean,
    hasRxSet: Boolean,
    testTagPrefix: String,
    onTogglePlaceTx: () -> Unit,
    onTogglePlaceRx: () -> Unit = {},
    onSwapTxRx: () -> Unit = {},
    onClearPins: () -> Unit,
    showRxControls: Boolean = true,
    txSiteConfig: NodeSiteConfigState? = null,
    rxSiteConfig: NodeSiteConfigState? = null,
    txSummaryFallback: String? = null,
    rxSummaryFallback: String? = null,
    isTxLocked: Boolean = txSiteConfig?.isConfigLocked == true,
    isRxLocked: Boolean = rxSiteConfig?.isConfigLocked == true,
    syncTriggerKey: Any? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    val isTxArmed = placementMode == PinPlacementMode.PLACE_TX
    val isRxArmed = placementMode == PinPlacementMode.PLACE_RX
    val hasAnyPin = hasTxSet || (showRxControls && hasRxSet)
    val amberAccent = HorizonColors.snrMarginal
    val cyanAccent = HorizonColors.accent
    var showLockedResetDialog by remember { mutableStateOf(false) }

    val txFlashState = rememberLiveUpdateFlashState(
        updateKey = syncTriggerKey to txSiteConfig,
        identityKey = "${testTagPrefix}_tx_cluster",
        accentColor = amberAccent
    )
    val rxFlashState = rememberLiveUpdateFlashState(
        updateKey = syncTriggerKey to rxSiteConfig,
        identityKey = "${testTagPrefix}_rx_cluster",
        accentColor = cyanAccent
    )

    val txButtonLabel = when {
        hasTxSet && txSiteConfig != null -> txSiteConfig.formatHeaderButtonSummary("TX")
        hasTxSet && !txSummaryFallback.isNullOrBlank() -> txSummaryFallback
        hasTxSet -> "TX Placed"
        else -> "Place TX"
    }
    val rxButtonLabel = when {
        hasRxSet && rxSiteConfig != null -> rxSiteConfig.formatHeaderButtonSummary("RX")
        hasRxSet && !rxSummaryFallback.isNullOrBlank() -> rxSummaryFallback
        hasRxSet -> "RX Placed"
        else -> "Place RX"
    }

    if (showLockedResetDialog) {
        AlertDialog(
            onDismissRequest = { showLockedResetDialog = false },
            containerColor = palette.level1CardSurface,
            titleContentColor = palette.textPrimary,
            textContentColor = palette.textSecondary,
            title = {
                Text(
                    text = stringResource(R.string.study_reset_locked_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.study_reset_locked_body),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLockedResetDialog = false
                        onClearPins()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HorizonColors.snrWeak,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .testTag("locked_site_reset_confirm")
                ) {
                    Text(stringResource(R.string.study_reset_confirm), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showLockedResetDialog = false },
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .testTag("locked_site_reset_cancel")
                ) {
                    Text("Cancel", color = palette.textSecondary)
                }
            },
            modifier = Modifier.testTag("locked_site_reset_dialog")
        )
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val txContainerColor = when {
            isTxArmed -> amberAccent
            txFlashState.isFlashing -> amberAccent.copy(alpha = 0.16f * txFlashState.progress)
                .compositeOver(palette.level2MetricWell)
            else -> palette.level2MetricWell
        }
        val txBaseBorder = amberAccent.copy(alpha = if (isTxArmed || hasTxSet) 0.95f else 0.7f)
        Surface(
            onClick = onTogglePlaceTx,
            shape = RoundedCornerShape(9.dp),
            color = txContainerColor,
            border = BorderStroke(
                width = txFlashState.borderWidth(
                    baseWidth = if (isTxArmed) 1.5.dp else 1.dp,
                    peakWidth = 2.5.dp
                ),
                color = txFlashState.borderColor(txBaseBorder)
            ),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .graphicsLayer {
                    scaleX = txFlashState.scale
                    scaleY = txFlashState.scale
                }
                .semantics {
                    liveFlashProgress = txFlashState.progress
                }
                .testTag("${testTagPrefix}_place_tx_button")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = if (hasTxSet && isTxLocked) Icons.Rounded.Lock else Icons.Default.LocationOn,
                    contentDescription = null,
                    tint = if (isTxArmed) HorizonColors.onAccent else amberAccent,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                val txBaseColor = if (isTxArmed) HorizonColors.onAccent else if (hasTxSet) palette.textPrimary else amberAccent
                Text(
                    text = txButtonLabel,
                    fontFamily = if (hasTxSet) JetBrainsMonoFontFamily else null,
                    fontSize = 12.sp,
                    style = MaterialTheme.typography.labelSmall.tnum(),
                    fontWeight = if (txFlashState.isFlashing) FontWeight.Black else FontWeight.SemiBold,
                    color = if (isTxArmed) txBaseColor else lerp(txBaseColor, amberAccent, 0.55f * txFlashState.progress),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (showRxControls) {
            Surface(
                onClick = onSwapTxRx,
                enabled = hasAnyPin,
                shape = RoundedCornerShape(9.dp),
                color = palette.level2MetricWell,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (hasAnyPin) palette.hudBorder else palette.hudBorder.copy(alpha = 0.4f)
                ),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("${testTagPrefix}_swap_tx_rx_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.SwapHoriz,
                        contentDescription = "Swap TX and RX endpoints",
                        tint = if (hasAnyPin) palette.textPrimary else palette.textSecondary.copy(alpha = 0.45f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        Surface(
            onClick = {
                if (isTxLocked || (showRxControls && isRxLocked)) {
                    showLockedResetDialog = true
                } else {
                    onClearPins()
                }
            },
            enabled = hasAnyPin,
            shape = RoundedCornerShape(9.dp),
            color = palette.level2MetricWell,
            border = BorderStroke(
                width = 1.dp,
                color = if (hasAnyPin) HorizonColors.snrWeak.copy(alpha = 0.7f) else palette.hudBorder.copy(alpha = 0.4f)
            ),
            modifier = Modifier
                .size(48.dp)
                .testTag("${testTagPrefix}_clear_pins_button")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.RestartAlt,
                    contentDescription = stringResource(R.string.study_reset_pins_cd),
                    tint = if (hasAnyPin) HorizonColors.snrWeak else palette.textSecondary.copy(alpha = 0.45f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        if (showRxControls) {
            val rxContainerColor = when {
                isRxArmed -> cyanAccent
                rxFlashState.isFlashing -> cyanAccent.copy(alpha = 0.16f * rxFlashState.progress)
                    .compositeOver(palette.level2MetricWell)
                else -> palette.level2MetricWell
            }
            val rxBaseBorder = cyanAccent.copy(alpha = if (isRxArmed || hasRxSet) 0.95f else 0.7f)
            Surface(
                onClick = onTogglePlaceRx,
                shape = RoundedCornerShape(9.dp),
                color = rxContainerColor,
                border = BorderStroke(
                    width = rxFlashState.borderWidth(
                        baseWidth = if (isRxArmed) 1.5.dp else 1.dp,
                        peakWidth = 2.5.dp
                    ),
                    color = rxFlashState.borderColor(rxBaseBorder)
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .graphicsLayer {
                        scaleX = rxFlashState.scale
                        scaleY = rxFlashState.scale
                    }
                    .semantics {
                        liveFlashProgress = rxFlashState.progress
                    }
                    .testTag("${testTagPrefix}_place_rx_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (hasRxSet && isRxLocked) Icons.Rounded.Lock else Icons.Default.LocationOn,
                        contentDescription = null,
                        tint = if (isRxArmed) HorizonColors.onAccent else cyanAccent,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    val rxBaseColor = if (isRxArmed) HorizonColors.onAccent else if (hasRxSet) palette.textPrimary else cyanAccent
                    Text(
                        text = rxButtonLabel,
                        fontFamily = if (hasRxSet) JetBrainsMonoFontFamily else null,
                        fontSize = 12.sp,
                        style = MaterialTheme.typography.labelSmall.tnum(),
                        fontWeight = if (rxFlashState.isFlashing) FontWeight.Black else FontWeight.SemiBold,
                        color = if (isRxArmed) rxBaseColor else lerp(rxBaseColor, cyanAccent, 0.55f * rxFlashState.progress),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SyncedStudyHeaderBadgeStrip(
    hasTxSet: Boolean,
    hasRxSet: Boolean,
    showRxControls: Boolean = true,
    isViewshedStale: Boolean = false,
    syncTriggerKey: Any? = null,
    txSiteConfig: NodeSiteConfigState? = null,
    rxSiteConfig: NodeSiteConfigState? = null,
    onEditTx: (() -> Unit)? = null,
    onEditRx: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val hasAnyEndpoint = hasTxSet || (showRxControls && hasRxSet)
    if (!hasAnyEndpoint) return
    val palette = LocalTacticalPalette.current
    val syncFlashState = rememberLiveUpdateFlashState(
        updateKey = Triple(syncTriggerKey, txSiteConfig, rxSiteConfig),
        identityKey = "synced_tx_rx_badge",
        accentColor = HorizonColors.accent
    )
    val syncContainerColor = if (syncFlashState.isFlashing) {
        HorizonColors.accent.copy(alpha = 0.16f * syncFlashState.progress)
            .compositeOver(palette.level2MetricWell)
    } else {
        palette.level2MetricWell
    }

    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            color = syncContainerColor,
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(
                width = syncFlashState.borderWidth(1.dp, 2.5.dp),
                color = syncFlashState.borderColor(HorizonColors.accent.copy(alpha = 0.75f))
            ),
            modifier = Modifier
                .heightIn(min = 34.dp)
                .graphicsLayer {
                    scaleX = syncFlashState.scale
                    scaleY = syncFlashState.scale
                }
                .semantics {
                    liveFlashProgress = syncFlashState.progress
                }
                .testTag("synced_tx_rx_badge")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Sync,
                    contentDescription = null,
                    tint = lerp(HorizonColors.accent, palette.textPrimary, 0.5f * syncFlashState.progress),
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = stringResource(R.string.study_synced_tx_rx_badge),
                    fontSize = 12.sp,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (syncFlashState.isFlashing) FontWeight.ExtraBold else FontWeight.SemiBold,
                    color = lerp(HorizonColors.accent, palette.textPrimary, 0.65f * syncFlashState.progress),
                    maxLines = 1
                )
            }
        }

        if (isViewshedStale) {
            Surface(
                color = HorizonColors.snrMarginal.copy(alpha = 0.14f),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, HorizonColors.snrMarginal.copy(alpha = 0.65f)),
                modifier = Modifier
                    .heightIn(min = 36.dp)
                    .testTag("viewshed_stale_sync_badge")
            ) {
                Text(
                    text = stringResource(R.string.study_viewshed_stale_badge),
                    fontSize = 12.sp,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = HorizonColors.snrMarginal,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }
        }

        if (hasTxSet && onEditTx != null) {
            Surface(
                onClick = onEditTx,
                color = palette.level2MetricWell,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, HorizonColors.snrMarginal.copy(alpha = 0.7f)),
                modifier = Modifier
                    .heightIn(min = 38.dp)
                    .testTag("study_edit_tx_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        tint = HorizonColors.snrMarginal,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = stringResource(R.string.study_edit_tx),
                        fontSize = 12.sp,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = HorizonColors.snrMarginal,
                        maxLines = 1
                    )
                }
            }
        }

        if (showRxControls && hasRxSet && onEditRx != null) {
            Surface(
                onClick = onEditRx,
                color = palette.level2MetricWell,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, HorizonColors.accent.copy(alpha = 0.7f)),
                modifier = Modifier
                    .heightIn(min = 38.dp)
                    .testTag("study_edit_rx_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        tint = HorizonColors.accent,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = stringResource(R.string.study_edit_rx),
                        fontSize = 12.sp,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = HorizonColors.accent,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StudyEndpointConfigSheet(
    roleLabel: String,
    siteConfig: NodeSiteConfigState,
    templates: List<NodeTemplateEntity>,
    connectedRfProfile: ConnectedRadioRfProfile,
    onUpdateConfig: (NodeSiteConfigState) -> Unit,
    onSaveTemplate: (NodeTemplateEntity) -> Unit,
    onDeleteTemplate: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalTacticalPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scrollState = rememberScrollState()
    var isDraggingSlider by remember { mutableStateOf(false) }
    val isTx = roleLabel.equals("TX", ignoreCase = true)
    val accent = if (isTx) HorizonColors.snrMarginal else HorizonColors.accent
    val titleRes = if (isTx) R.string.study_endpoint_tx_title else R.string.study_endpoint_rx_title

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.level1CardSurface,
        contentColor = palette.textPrimary,
        modifier = Modifier
            .statusBarsPadding()
            .displayCutoutPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .testTag("study_endpoint_config_sheet")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(titleRes),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                    val coords = if (siteConfig.hasValidCoordinates()) {
                        String.format(
                            Locale.US,
                            "%s • %.5f, %.5f",
                            siteConfig.displayShortTag(roleLabel),
                            siteConfig.latitude,
                            siteConfig.longitude
                        )
                    } else {
                        siteConfig.displayShortTag(roleLabel)
                    }
                    Text(
                        text = coords,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        style = MaterialTheme.typography.labelSmall.tnum(),
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("study_endpoint_config_close")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close configuration sheet",
                        tint = palette.textSecondary
                    )
                }
            }
            HorizontalDivider(color = palette.hudBorder)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState, enabled = !isDraggingSlider)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                UnifiedNodeConfigBlock(
                    values = siteConfig.toUnifiedValues(),
                    templates = templates,
                    enabled = !siteConfig.isConfigLocked,
                    mode = UnifiedConfigBlockMode.INSPECTOR,
                    connectedRfProfile = connectedRfProfile,
                    isLocked = siteConfig.isConfigLocked,
                    onToggleLock = { locked ->
                        onUpdateConfig(siteConfig.copy(isConfigLocked = locked))
                    },
                    groundElevationMeters = siteConfig.groundElevationMeters,
                    latitudeDeg = siteConfig.latitude,
                    onValuesChange = { newValues ->
                        onUpdateConfig(siteConfig.applyUnifiedValues(newValues, isLocked = siteConfig.isConfigLocked))
                    },
                    onSaveTemplate = onSaveTemplate,
                    onDeleteTemplate = onDeleteTemplate,
                    onSliderDragChange = { _, dragging ->
                        isDraggingSlider = dragging
                    }
                )
            }
        }
    }
}

@Composable
fun ArmedPlacementPromptBanner(
    placementMode: PinPlacementMode,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (placementMode == PinPlacementMode.NONE) return
    val isTx = placementMode == PinPlacementMode.PLACE_TX
    val accent = if (isTx) HorizonColors.snrMarginal else HorizonColors.accent
    val message = if (isTx) {
        stringResource(R.string.rf_armed_prompt_tx)
    } else {
        stringResource(R.string.rf_armed_prompt_rx)
    }

    Surface(
        color = HorizonColors.hudScrim,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.85f)),
        tonalElevation = 4.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("armed_placement_banner")
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.LocationOn,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onCancel,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("armed_placement_cancel_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Cancel pin placement",
                    tint = HorizonColors.textSub,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
fun RfEndpointCard(
    role: String,
    label: String,
    lat: Double?,
    lon: Double?,
    groundElevationMeters: Double?,
    isElevLoading: Boolean,
    accentColor: Color,
    plottedNodes: List<MeshNode>,
    pickNodeTestTag: String,
    onSelectNode: (MeshNode) -> Unit,
    onPlaceClick: (() -> Unit)? = null,
    isPlacementArmed: Boolean = false,
    placeButtonTestTag: String? = null,
    extraContent: (@Composable ColumnScope.() -> Unit)? = null
) {
    val palette = LocalTacticalPalette.current
    var pickerExpanded by remember { mutableStateOf(false) }

    Surface(
        color = palette.level1CardSurface,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(palette.cardBorderWidth, accentColor.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "$role • $label",
                    style = MaterialTheme.typography.titleSmall,
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (onPlaceClick != null) {
                    OutlinedButton(
                        onClick = onPlaceClick,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (isPlacementArmed) accentColor else Color.Transparent,
                            contentColor = if (isPlacementArmed) HorizonColors.onAccent else accentColor
                        ),
                        border = BorderStroke(
                            1.dp,
                            accentColor.copy(alpha = if (isPlacementArmed) 1f else 0.75f)
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .then(
                                if (placeButtonTestTag != null) Modifier.testTag(placeButtonTestTag)
                                else Modifier
                            )
                    ) {
                        Text(
                            text = "Place $role",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isPlacementArmed) HorizonColors.onAccent else accentColor,
                            maxLines = 1
                        )
                    }
                }
                if (plottedNodes.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { pickerExpanded = !pickerExpanded },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        border = BorderStroke(1.dp, if (pickerExpanded) accentColor else palette.cardBorder),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag(pickNodeTestTag)
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocationSearching,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (pickerExpanded) "Hide" else "Node",
                            style = MaterialTheme.typography.labelMedium,
                            color = accentColor
                        )
                    }
                }
            }

            if (lat != null && lon != null) {
                val elevString = when {
                    isElevLoading -> "DEM…"
                    groundElevationMeters != null -> String.format(Locale.US, "%.1f m ASL", groundElevationMeters)
                    else -> "N/A"
                }
                Text(
                    text = formatMetricAnnotatedString(
                        text = String.format(Locale.US, "%.5f, %.5f • Ground %s", lat, lon, elevString),
                        unitColor = palette.textUnitSuffix,
                        unitFontSize = 12.sp
                    ),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    style = MaterialTheme.typography.labelSmall.tnum(),
                    color = palette.textSecondary
                )
            } else {
                Text(
                    text = "Not Placed — Tap Place $role",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    color = palette.textMuted
                )
            }

            AnimatedVisibility(visible = pickerExpanded && plottedNodes.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                        .heightIn(max = 180.dp)
                        .background(palette.level2MetricWell, RoundedCornerShape(8.dp))
                        .border(1.dp, palette.wellBorder, RoundedCornerShape(8.dp))
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 2.dp)
                ) {
                    plottedNodes.forEach { node ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clickable {
                                    pickerExpanded = false
                                    onSelectNode(node)
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = node.displayShortName,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = accentColor
                            )
                            Text(
                                text = node.displayLongName,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            if (extraContent != null) {
                extraContent()
            }
        }
    }
}

@Composable
fun RfRadioParamsSection(
    radiusLabel: String,
    radiusKm: Int,
    radiusTagPrefix: String,
    selectedRadiusColor: Color,
    frequencyText: String,
    txPowerDbm: Float,
    antennaGainDbi: Float,
    sensitivityDbm: Float,
    opacityLabel: String,
    overlayOpacity: Float,
    errorMessage: String?,
    onRadiusKmChange: (Int) -> Unit,
    onFrequencyChange: (String) -> Unit,
    onTxPowerChange: (Float) -> Unit,
    onAntennaGainChange: (Float) -> Unit,
    onSensitivityChange: (Float) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onDismissError: () -> Unit,
    showPerNodeRadioSliders: Boolean = true,
    onSliderDragChange: (String, Boolean) -> Unit = { _, _ -> },
    connectedRfProfile: us.lemesh.nodedb.data.ConnectedRadioRfProfile = us.lemesh.nodedb.data.ConnectedRadioRfProfile.DEFAULT,
    initialAdvancedExpanded: Boolean = false
) {
    var advancedExpanded by rememberSaveable(radiusTagPrefix, initialAdvancedExpanded) {
        mutableStateOf(initialAdvancedExpanded)
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = radiusLabel,
            style = MaterialTheme.typography.labelMedium,
            color = HorizonColors.textSub
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(10, 25, 40, 50).forEach { rKm ->
                FilterChip(
                    selected = radiusKm == rKm,
                    onClick = { onRadiusKmChange(rKm) },
                    label = {
                        Text(
                            text = "${rKm}km",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = HorizonColors.surfaceWell,
                        labelColor = HorizonColors.textSub,
                        selectedContainerColor = selectedRadiusColor.copy(alpha = 0.22f),
                        selectedLabelColor = selectedRadiusColor
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("${radiusTagPrefix}$rKm")
                )
            }
        }
    }

    val palette = LocalTacticalPalette.current
    Surface(
        color = palette.level1CardSurface,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(palette.cardBorderWidth, palette.cardBorder, RoundedCornerShape(12.dp))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { advancedExpanded = !advancedExpanded }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("${radiusTagPrefix}advanced_rf_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = null,
                        tint = HorizonColors.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Column {
                        Text(
                            text = stringResource(
                                if (showPerNodeRadioSliders) R.string.rf_advanced_section else R.string.bridge_channel_overlay_section
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.textPrimary
                        )
                        Text(
                            text = formatMetricAnnotatedString(
                                text = if (showPerNodeRadioSliders) {
                                    String.format(
                                        Locale.US,
                                        "%s MHz • %d dBm • %.1f dBi • %d dBm • %d%%",
                                        frequencyText.ifBlank { "906.875" },
                                        txPowerDbm.roundToInt(),
                                        antennaGainDbi,
                                        sensitivityDbm.roundToInt(),
                                        (overlayOpacity * 100).roundToInt()
                                    )
                                } else {
                                    String.format(
                                        Locale.US,
                                        "%s MHz • %d%% opacity",
                                        frequencyText.ifBlank { "906.875" },
                                        (overlayOpacity * 100).roundToInt()
                                    )
                                },
                                unitColor = palette.textUnitSuffix,
                                unitFontSize = 12.sp
                            ),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(
                    imageVector = if (advancedExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = stringResource(R.string.rf_advanced_section),
                    tint = palette.textSecondary
                )
            }

            AnimatedVisibility(visible = advancedExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LiveRadioRfTelemetryPill(
                        profile = connectedRfProfile,
                        compact = true,
                        testTag = "live_radio_rf_telemetry_pill"
                    )

                    if (showPerNodeRadioSliders) {
                        RfLabeledSlider(
                            label = "TX Power",
                            valueText = HardwarePowerDefaults.formatTxPowerWithWatts(txPowerDbm),
                            value = txPowerDbm,
                            valueRange = HardwarePowerDefaults.MIN_TX_POWER_DBM..HardwarePowerDefaults.MAX_TX_POWER_DBM,
                            step = HardwarePowerDefaults.TX_POWER_STEP_DBM,
                            tickValues = HardwarePowerDefaults.TX_POWER_NOTCHES_DBM,
                            accentColor = HorizonColors.snrStrong,
                            onDragStateChange = { onSliderDragChange("${radiusTagPrefix}tx_power", it) },
                            onValueChange = onTxPowerChange
                        )
                    }

                    if (showPerNodeRadioSliders) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                RfLabeledSlider(
                                    label = "Ant Gain",
                                    valueText = String.format(Locale.US, "%.1f dBi", antennaGainDbi),
                                    value = antennaGainDbi,
                                    valueRange = 0f..15f,
                                    step = HardwarePowerDefaults.ANTENNA_GAIN_STEP_DBI,
                                    tickValues = HardwarePowerDefaults.ANTENNA_GAIN_NOTCHES_DBI,
                                    accentColor = HorizonColors.snrStrong,
                                    onDragStateChange = { onSliderDragChange("${radiusTagPrefix}ant_gain", it) },
                                    onValueChange = onAntennaGainChange
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                RfLabeledSlider(
                                    label = "RX Sens",
                                    valueText = "${sensitivityDbm.roundToInt()} dBm",
                                    value = sensitivityDbm,
                                    valueRange = -140f..-100f,
                                    step = 1f,
                                    tickValues = listOf(-135f, -130f, -120f, -110f),
                                    accentColor = HorizonColors.snrStrong,
                                    onDragStateChange = { onSliderDragChange("${radiusTagPrefix}rx_sens", it) },
                                    onValueChange = onSensitivityChange
                                )
                            }
                        }
                    }

                    RfLabeledSlider(
                        label = opacityLabel,
                        valueText = "${(overlayOpacity * 100).roundToInt()}%",
                        value = overlayOpacity,
                        valueRange = 0.1f..0.95f,
                        step = 0.05f,
                        tickValues = listOf(0.25f, 0.5f, 0.75f),
                        accentColor = HorizonColors.accent,
                        onDragStateChange = { onSliderDragChange("${radiusTagPrefix}opacity", it) },
                        onValueChange = onOpacityChange
                    )
                }
            }
        }
    }

    if (errorMessage != null) {
        RfFloatingErrorBanner(
            message = errorMessage,
            onDismiss = onDismissError
        )
    }
}

@Composable
fun RfFloatingErrorBanner(
    message: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    Surface(
        color = HorizonColors.snrWeak.copy(alpha = 0.94f),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White
                )
                if (actionLabel != null && onActionClick != null) {
                    TextButton(
                        onClick = onActionClick,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        colors = ButtonDefaults.textButtonColors(
                            containerColor = Color.Black.copy(alpha = 0.25f),
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("open_offline_maps_from_error")
                    ) {
                        Text(
                            text = actionLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(Icons.Default.Close, contentDescription = "Dismiss error", tint = Color.White)
            }
        }
    }
}

@Composable
fun RfLabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    accentColor: Color = Color.Unspecified,
    sliderTestTag: String? = null,
    step: Float = 0f,
    tickValues: List<Float> = emptyList(),
    onDragStateChange: (Boolean) -> Unit = {},
    onValueChange: (Float) -> Unit
) {
    val resolvedAccent = if (accentColor == Color.Unspecified) HorizonColors.snrStrong else accentColor
    val hapticFeedback = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    var isDragging by remember { mutableStateOf(false) }
    val snapValue: (Float) -> Float = { raw ->
        if (step > 0f) {
            val isDec = step < 1f
            val places = if (step < 0.1f) 2 else 1
            quantizeAndClampNumericValue(
                raw = raw,
                valueRange = valueRange,
                step = step,
                isDecimal = isDec,
                decimalPlaces = places
            )
        } else {
            raw.coerceIn(valueRange.start, valueRange.endInclusive)
        }
    }
    var lastSnappedValue by remember(sliderTestTag ?: label) {
        mutableStateOf(snapValue(value))
    }

    LaunchedEffect(value, isDragging) {
        if (!isDragging) {
            lastSnappedValue = snapValue(value)
        }
    }

    LaunchedEffect(interactionSource) {
        var activeDrags = 0
        interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is DragInteraction.Start -> {
                    activeDrags++
                    if (!isDragging) {
                        isDragging = true
                        onDragStateChange(true)
                    }
                }
                is DragInteraction.Stop, is DragInteraction.Cancel -> {
                    activeDrags = (activeDrags - 1).coerceAtLeast(0)
                    if (activeDrags == 0 && isDragging) {
                        isDragging = false
                        onDragStateChange(false)
                    }
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (isDragging) {
                isDragging = false
                onDragStateChange(false)
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = HorizonColors.textSub
            )
            Text(
                text = valueText,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = HorizonColors.textMain
            )
        }
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            SliderTrackNotches(
                valueRange = valueRange,
                tickValues = tickValues
            )
            Slider(
                value = value.coerceIn(valueRange.start, valueRange.endInclusive),
                onValueChange = { incoming ->
                    val snapped = snapValue(incoming)
                    if (step > 0f && snapped != lastSnappedValue) {
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        lastSnappedValue = snapped
                    }
                    onValueChange(snapped)
                },
                valueRange = valueRange,
                interactionSource = interactionSource,
                colors = SliderDefaults.colors(
                    thumbColor = resolvedAccent,
                    activeTrackColor = resolvedAccent,
                    inactiveTrackColor = HorizonColors.borderCard
                ),
                modifier = Modifier
                    .height(30.dp)
                    .let { if (sliderTestTag != null) it.testTag(sliderTestTag) else it }
            )
        }
    }
}

@Composable
fun RfPlannerProgressOverlay(
    note: String,
    borderColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = HorizonColors.hudScrim,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.border(1.dp, borderColor, RoundedCornerShape(12.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = borderColor,
                strokeWidth = 2.5.dp
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = note,
                style = MaterialTheme.typography.bodySmall,
                color = HorizonColors.textMain
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RfNodeSiteActionSheet(
    node: MeshNode,
    isCurrentTx: Boolean,
    isCurrentRx: Boolean,
    onSetAsTx: () -> Unit,
    onSetAsRx: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    txButtonLabel: String = stringResource(R.string.rf_use_as_tx),
    rxButtonLabel: String = stringResource(R.string.rf_use_as_rx),
    onAlignAntenna: (() -> Unit)? = null
) {
    val palette = LocalTacticalPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val classification = node.linkClassification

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
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(classification.color.copy(alpha = 0.16f))
                            .border(1.5.dp, classification.color, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = node.displayShortName.take(4),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = classification.color
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusBadge(text = classification.label.uppercase(), color = classification.color)
                            if (isCurrentTx) {
                                StatusBadge(text = "ACTIVE TX", color = HorizonColors.snrMarginal)
                            }
                            if (isCurrentRx) {
                                StatusBadge(text = "ACTIVE RX", color = HorizonColors.accent)
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = node.displayLongName,
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = node.id.ifBlank { "ID Unknown" },
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = palette.textSecondary
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("rf_node_sheet_close")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close node selection",
                        tint = palette.textSecondary
                    )
                }
            }

            Surface(
                color = palette.level2MetricWell,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, palette.wellBorder, RoundedCornerShape(12.dp))
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (node.latitude != null && node.longitude != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = null,
                                tint = HorizonColors.accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = buildString {
                                    append(String.format(Locale.US, "%.5f, %.5f", node.latitude, node.longitude))
                                    if (node.altitude != null) {
                                        append("  •  ${node.altitude} m")
                                    }
                                },
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                color = palette.textPrimary
                            )
                        }
                    }
                    Text(
                        text = buildString {
                            append(node.hwModel ?: "Unknown HW")
                            append("  •  Hops: ${node.hopsAway ?: "N/A"}")
                            node.snr?.let { append(String.format(Locale.US, "  •  SNR: %.1f dB", it)) }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onSetAsTx,
                    enabled = node.hasValidGps,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HorizonColors.snrMarginal,
                        contentColor = HorizonColors.onAccent
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("rf_node_set_tx_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.CellTower,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = txButtonLabel,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (onSetAsRx != null) {
                    Button(
                        onClick = onSetAsRx,
                        enabled = node.hasValidGps,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HorizonColors.accent,
                            contentColor = HorizonColors.onAccent
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("rf_node_set_rx_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Radar,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = rxButtonLabel,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (onAlignAntenna != null && node.hasValidGps) {
                OutlinedButton(
                    onClick = onAlignAntenna,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, HorizonColors.snrStrong.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("rf_node_align_antenna_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Explore,
                        contentDescription = null,
                        tint = HorizonColors.snrStrong,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Align Directional Antenna to ${node.displayShortName}",
                        fontWeight = FontWeight.Bold,
                        color = HorizonColors.snrStrong,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
