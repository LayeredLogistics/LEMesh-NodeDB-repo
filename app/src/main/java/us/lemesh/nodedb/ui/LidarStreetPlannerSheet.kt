package us.lemesh.nodedb.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.ConnectedRadioRfProfile
import us.lemesh.nodedb.data.FadeMarginPreset
import us.lemesh.nodedb.data.HardwarePowerDefaults
import us.lemesh.nodedb.data.LidarDataSource
import us.lemesh.nodedb.data.LidarViewshedEngine
import us.lemesh.nodedb.data.LidarViewshedResult
import us.lemesh.nodedb.data.MeshNode
import androidx.compose.ui.graphics.takeOrElse
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.HorizonShapes
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.formatMetricAnnotatedString
import us.lemesh.nodedb.ui.theme.tnum
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Row 2 controls rendered inside [UnifiedHorizonTopCard] when [WorkspaceMode.VIEWSHED] uses a LiDAR preset:
 * Single TX site summary, explicit Place TX / Clear controls, and finest-resolution elevation source badge.
 */
@Composable
internal fun ColumnScope.UnifiedLidarTopCardBody(
    uiState: LidarStreetUiState,
    onTogglePlaceTx: () -> Unit = {},
    onClearPins: () -> Unit = {}
) {
    val sourceAccent = lidarDataSourceColor(uiState.activeDataSource)
    val elevStr = uiState.groundElevationMeters?.let {
        String.format(Locale.US, "%.1fm", it)
    } ?: if (uiState.isGroundElevLoading) "LiDAR…" else "—"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (uiState.hasTxSet) {
                        "TX: ${uiState.siteLabel}"
                    } else {
                        "Unplaced • Tap Place TX to begin survey"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = HorizonColors.snrMarginal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val palette = LocalTacticalPalette.current
                val detailText = if (uiState.hasTxSet) {
                    String.format(
                        Locale.US,
                        "%.5f, %.5f • %s • TX %dft • RX %dft",
                        uiState.txLat,
                        uiState.txLon,
                        elevStr,
                        uiState.txHeightFt.roundToInt(),
                        uiState.rxHeightFt.roundToInt()
                    )
                } else {
                    "RX ${uiState.rxHeightFt.roundToInt()} ft AGL • 1.0 m viewshed"
                }
                Text(
                    text = formatMetricAnnotatedString(detailText, unitColor = palette.textUnitSuffix),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    style = MaterialTheme.typography.labelSmall.tnum(),
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            LidarSourceBadge(
                source = uiState.activeDataSource,
                label = uiState.activeShortSourceLabel,
                accentColor = sourceAccent
            )
        }

        PinPlacementControlCluster(
            placementMode = uiState.placementMode,
            hasTxSet = uiState.hasTxSet,
            hasRxSet = false,
            testTagPrefix = "lidar",
            showRxControls = false,
            onTogglePlaceTx = onTogglePlaceTx,
            onClearPins = onClearPins
        )

        Text(
            text = "Place TX then tap map or node • Drag TX to adjust • SX1262 LongFast -134 dBm RX",
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 12.sp,
            color = LocalTacticalPalette.current.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun CompactLidarStreetBottomDrawer(
    uiState: LidarStreetUiState,
    plottedNodes: List<MeshNode>,
    controlsExpanded: Boolean,
    onToggleExpanded: () -> Unit,
    onSelectTxNode: (MeshNode) -> Unit,
    onTxHeightSliderChange: (Float) -> Unit,
    onTxHeightTextChange: (String) -> Unit,
    onRxHeightSliderChange: (Float) -> Unit,
    onRxHeightTextChange: (String) -> Unit,
    onRadiusSliderChange: (Int) -> Unit,
    onRadiusTextChange: (String) -> Unit,
    onFrequencyChange: (String) -> Unit,
    onTxPowerChange: (Float) -> Unit,
    onAntennaGainChange: (Float) -> Unit,
    onCableLossChange: (Float) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onCalculateViewshed: () -> Unit,
    onImportLocalLidar: () -> Unit,
    onExportGeoTiff: () -> Unit = {},
    onClearImportedLidar: () -> Unit,
    onDismissExportStatus: () -> Unit = {},
    onDismissError: () -> Unit = {},
    onSelectFadeMarginPreset: ((FadeMarginPreset) -> Unit)? = null,
    showCardChrome: Boolean = true,
    maxDrawerHeight: Dp = 420.dp,
    onPlaceTxClick: (() -> Unit)? = null,
    connectedRfProfile: ConnectedRadioRfProfile = ConnectedRadioRfProfile.DEFAULT
) {
    val body: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxDrawerHeight)
                .then(
                    if (showCardChrome) Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    else Modifier
                )
        ) {
            LidarDrawerHeader(
                uiState = uiState,
                controlsExpanded = controlsExpanded,
                onCalculateViewshed = onCalculateViewshed,
                onToggleExpanded = onToggleExpanded
            )
            var draggingSliders by remember { mutableStateOf(emptySet<String>()) }
            AnimatedVisibility(
                visible = controlsExpanded,
                modifier = Modifier.weight(1f, fill = false)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState(), enabled = draggingSliders.isEmpty())
                        .padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LidarStreetControlsContent(
                        uiState = uiState,
                        plottedNodes = plottedNodes,
                        onSelectTxNode = onSelectTxNode,
                        onTxHeightSliderChange = onTxHeightSliderChange,
                        onTxHeightTextChange = onTxHeightTextChange,
                        onRxHeightSliderChange = onRxHeightSliderChange,
                        onRxHeightTextChange = onRxHeightTextChange,
                        onRadiusSliderChange = onRadiusSliderChange,
                        onRadiusTextChange = onRadiusTextChange,
                        onFrequencyChange = onFrequencyChange,
                        onTxPowerChange = onTxPowerChange,
                        onAntennaGainChange = onAntennaGainChange,
                        onCableLossChange = onCableLossChange,
                        onOpacityChange = onOpacityChange,
                        onCalculateViewshed = onCalculateViewshed,
                        onImportLocalLidar = onImportLocalLidar,
                        onExportGeoTiff = onExportGeoTiff,
                        onClearImportedLidar = onClearImportedLidar,
                        onDismissExportStatus = onDismissExportStatus,
                        onDismissError = onDismissError,
                        onSelectFadeMarginPreset = onSelectFadeMarginPreset,
                        onPlaceTxClick = onPlaceTxClick,
                        connectedRfProfile = connectedRfProfile,
                        onSliderDragChange = { key, isDragging ->
                            draggingSliders = updateDraggingSliders(draggingSliders, key, isDragging)
                        }
                    )
                }
            }
        }
    }
    if (showCardChrome) {
        val palette = LocalTacticalPalette.current
        Surface(
            color = palette.level3FloatingHud,
            shape = HorizonShapes.CardShape,
            modifier = Modifier
                .fillMaxWidth()
                .border(palette.hudBorderWidth, palette.hudBorder, HorizonShapes.CardShape)
        ) {
            body()
        }
    } else {
        body()
    }
}

@Composable
internal fun LidarStreetModeSidePanel(
    uiState: LidarStreetUiState,
    plottedNodes: List<MeshNode>,
    onSelectTxNode: (MeshNode) -> Unit,
    onTxHeightSliderChange: (Float) -> Unit,
    onTxHeightTextChange: (String) -> Unit,
    onRxHeightSliderChange: (Float) -> Unit,
    onRxHeightTextChange: (String) -> Unit,
    onRadiusSliderChange: (Int) -> Unit,
    onRadiusTextChange: (String) -> Unit,
    onFrequencyChange: (String) -> Unit,
    onTxPowerChange: (Float) -> Unit,
    onAntennaGainChange: (Float) -> Unit,
    onCableLossChange: (Float) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onCalculateViewshed: () -> Unit,
    onImportLocalLidar: () -> Unit,
    onExportGeoTiff: () -> Unit = {},
    onClearImportedLidar: () -> Unit,
    onDismissExportStatus: () -> Unit = {},
    onDismissError: () -> Unit = {},
    onSelectFadeMarginPreset: ((FadeMarginPreset) -> Unit)? = null,
    connectedRfProfile: ConnectedRadioRfProfile = ConnectedRadioRfProfile.DEFAULT,
    modifier: Modifier = Modifier
) {
    var draggingSliders by remember { mutableStateOf(emptySet<String>()) }
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState(), enabled = draggingSliders.isEmpty())
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Top))
            .statusBarsPadding()
            .padding(14.dp)
            .testTag("lidar_side_panel"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        LidarDrawerHeader(
            uiState = uiState,
            controlsExpanded = true,
            onCalculateViewshed = onCalculateViewshed,
            onToggleExpanded = {}
        )
        HorizontalDivider(color = HorizonColors.borderCard.copy(alpha = 0.6f))
        LidarStreetControlsContent(
            uiState = uiState,
            plottedNodes = plottedNodes,
            onSelectTxNode = onSelectTxNode,
            onTxHeightSliderChange = onTxHeightSliderChange,
            onTxHeightTextChange = onTxHeightTextChange,
            onRxHeightSliderChange = onRxHeightSliderChange,
            onRxHeightTextChange = onRxHeightTextChange,
            onRadiusSliderChange = onRadiusSliderChange,
            onRadiusTextChange = onRadiusTextChange,
            onFrequencyChange = onFrequencyChange,
            onTxPowerChange = onTxPowerChange,
            onAntennaGainChange = onAntennaGainChange,
            onCableLossChange = onCableLossChange,
            onOpacityChange = onOpacityChange,
            onCalculateViewshed = onCalculateViewshed,
            onImportLocalLidar = onImportLocalLidar,
            onExportGeoTiff = onExportGeoTiff,
            onClearImportedLidar = onClearImportedLidar,
            onDismissExportStatus = onDismissExportStatus,
            onDismissError = onDismissError,
            onSelectFadeMarginPreset = onSelectFadeMarginPreset,
            connectedRfProfile = connectedRfProfile,
            onSliderDragChange = { key, isDragging ->
                draggingSliders = updateDraggingSliders(draggingSliders, key, isDragging)
            }
        )
    }
}

@Composable
internal fun LidarDrawerHeader(
    uiState: LidarStreetUiState,
    controlsExpanded: Boolean,
    onCalculateViewshed: () -> Unit,
    onToggleExpanded: () -> Unit,
    showExpandToggle: Boolean = true
) {
    val result = uiState.currentResult
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onToggleExpanded)
                .padding(vertical = 2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Terrain,
                    contentDescription = null,
                    tint = HorizonColors.snrStrong,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.lidar_street_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = HorizonColors.textMain,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            val summary = if (result != null) {
                String.format(
                    Locale.US,
                    "%.2f ac • %.0fm max • %.0f%% F1 • %s",
                    result.coveredAreaAcres,
                    result.maxClearRangeMeters,
                    result.corridorClearancePct,
                    result.shortSourceLabel
                )
            } else {
                val txFt = uiState.txHeightFt.roundToInt()
                val rxFt = uiState.rxHeightFt.roundToInt()
                "TX ${txFt}ft • RX ${rxFt}ft • ${uiState.radiusMeters}m • ${uiState.activeShortSourceLabel}"
            }
            Text(
                text = summary,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                style = MaterialTheme.typography.labelSmall.tnum(),
                color = if (result != null) HorizonColors.snrStrong else HorizonColors.textSub,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Button(
                onClick = onCalculateViewshed,
                enabled = uiState.hasTxSet && !uiState.isCalculating,
                shape = HorizonShapes.ControlShape,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = HorizonColors.snrStrong,
                    contentColor = HorizonColors.onAccent
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("lidar_quick_solve_button")
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(3.dp))
                Text("Scan", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }

            if (showExpandToggle) {
                IconButton(
                    onClick = onToggleExpanded,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("lidar_drawer_toggle")
                ) {
                    Icon(
                        imageVector = if (controlsExpanded) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                        contentDescription = if (controlsExpanded) "Collapse LiDAR drawer" else "Expand LiDAR drawer",
                        tint = HorizonColors.textSub
                    )
                }
            }
        }
    }
}

@Composable
internal fun LidarStreetControlsContent(
    uiState: LidarStreetUiState,
    plottedNodes: List<MeshNode>,
    onSelectTxNode: (MeshNode) -> Unit,
    onTxHeightSliderChange: (Float) -> Unit,
    onTxHeightTextChange: (String) -> Unit,
    onRxHeightSliderChange: (Float) -> Unit,
    onRxHeightTextChange: (String) -> Unit,
    onRadiusSliderChange: (Int) -> Unit,
    onRadiusTextChange: (String) -> Unit,
    onFrequencyChange: (String) -> Unit,
    onTxPowerChange: (Float) -> Unit,
    onAntennaGainChange: (Float) -> Unit,
    onCableLossChange: (Float) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onCalculateViewshed: () -> Unit,
    onImportLocalLidar: () -> Unit,
    onExportGeoTiff: () -> Unit = {},
    onClearImportedLidar: () -> Unit,
    onDismissExportStatus: () -> Unit = {},
    onDismissError: () -> Unit = {},
    onSelectFadeMarginPreset: ((FadeMarginPreset) -> Unit)? = null,
    onPlaceTxClick: (() -> Unit)? = null,
    connectedRfProfile: ConnectedRadioRfProfile = ConnectedRadioRfProfile.DEFAULT,
    onSliderDragChange: (String, Boolean) -> Unit = { _, _ -> },
    expandRadioAccordionByDefault: Boolean = false
) {
    val currentResult = uiState.currentResult
    if (currentResult != null) {
        LidarCoverageScorecard(result = currentResult)
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Elevation Source",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                color = LocalTacticalPalette.current.textSecondary
            )
            LidarSourceBadge(
                source = uiState.activeDataSource,
                label = uiState.activeSourceLabel
            )
        }
    }

    RfEndpointCard(
        role = "TX",
        label = uiState.siteLabel,
        lat = uiState.txLat,
        lon = uiState.txLon,
        groundElevationMeters = uiState.groundElevationMeters,
        isElevLoading = uiState.isGroundElevLoading,
        accentColor = HorizonColors.snrMarginal,
        plottedNodes = plottedNodes,
        pickNodeTestTag = "select_lidar_tx_node_button",
        onSelectNode = onSelectTxNode,
        onPlaceClick = onPlaceTxClick,
        isPlacementArmed = uiState.placementMode == PinPlacementMode.PLACE_TX,
        placeButtonTestTag = "lidar_tx_header_place_button"
    )

    // TX Height AGL (0–50 ft)
    LidarHybridNumericSliderRow(
        label = "TX Height AGL (0–50 ft)",
        dualSubLabel = String.format(
            Locale.US,
            "%.1f m AGL",
            uiState.txHeightFt * LidarViewshedEngine.FEET_TO_METERS
        ),
        value = uiState.txHeightFt,
        valueRange = LidarViewshedEngine.MIN_TX_HEIGHT_FT..LidarViewshedEngine.MAX_TX_HEIGHT_FT,
        step = 1f,
        tickValues = listOf(10f, 20f, 30f, 40f),
        textValue = uiState.txHeightText,
        unitSuffix = "ft",
        accentColor = HorizonColors.snrMarginal,
        sliderTag = "lidar_tx_height_slider",
        inputTag = "lidar_tx_height_input",
        onDragStateChange = { onSliderDragChange("lidar_tx_height", it) },
        onSliderChange = onTxHeightSliderChange,
        onTextChange = onTxHeightTextChange
    )

    // RX Target Height AGL (0–10 ft)
    LidarHybridNumericSliderRow(
        label = "RX Target Height AGL (0–10 ft)",
        dualSubLabel = String.format(
            Locale.US,
            "%.1f m AGL • Viewshed target slice",
            uiState.rxHeightFt * LidarViewshedEngine.FEET_TO_METERS
        ),
        value = uiState.rxHeightFt,
        valueRange = LidarViewshedEngine.MIN_RX_HEIGHT_FT..LidarViewshedEngine.MAX_RX_HEIGHT_FT,
        step = 1f,
        tickValues = listOf(2f, 5f, 8f),
        textValue = uiState.rxHeightText,
        unitSuffix = "ft",
        accentColor = HorizonColors.accent,
        sliderTag = "lidar_rx_height_slider",
        inputTag = "lidar_rx_height_input",
        onDragStateChange = { onSliderDragChange("lidar_rx_height", it) },
        onSliderChange = onRxHeightSliderChange,
        onTextChange = onRxHeightTextChange
    )

    LidarHybridNumericSliderRow(
        label = "Street Scan Radius (100–2,000 m)",
        dualSubLabel = String.format(
            Locale.US,
            "%.0f ft • %.2f mi • 1.0 m ray step",
            uiState.radiusMeters * LidarViewshedEngine.METERS_TO_FEET,
            uiState.radiusMeters / 1609.344
        ),
        value = uiState.radiusMeters.toFloat(),
        valueRange = LidarViewshedEngine.MIN_RADIUS_METERS.toFloat()..LidarViewshedEngine.MAX_RADIUS_METERS.toFloat(),
        step = 50f,
        tickValues = listOf(500f, 1000f, 1500f),
        textValue = uiState.radiusText,
        unitSuffix = "m",
        accentColor = HorizonColors.snrStrong,
        sliderTag = "lidar_radius_slider",
        inputTag = "lidar_radius_input",
        onDragStateChange = { onSliderDragChange("lidar_radius", it) },
        onSliderChange = { onRadiusSliderChange(it.roundToInt()) },
        onTextChange = onRadiusTextChange
    )

    // Read-only Semtech SX1262 LongFast RX baseline pill
    LidarSx1262SpecPill()

    LidarRadioAccordion(
        uiState = uiState,
        onFrequencyChange = onFrequencyChange,
        onTxPowerChange = onTxPowerChange,
        onAntennaGainChange = onAntennaGainChange,
        onCableLossChange = onCableLossChange,
        onOpacityChange = onOpacityChange,
        connectedRfProfile = connectedRfProfile,
        onSliderDragChange = onSliderDragChange,
        initialExpanded = expandRadioAccordionByDefault
    )

    if (onSelectFadeMarginPreset != null) {
        PropagationFadeMarginStrip(
            selectedPreset = uiState.fadeMarginPreset,
            onSelectPreset = onSelectFadeMarginPreset,
            testTagPrefix = "lidar"
        )
    }

    Button(
        onClick = onCalculateViewshed,
        enabled = uiState.hasTxSet && !uiState.isCalculating && !uiState.isExportingGeoTiff,
        shape = HorizonShapes.ControlShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = HorizonColors.snrStrong,
            contentColor = HorizonColors.onAccent
        ),
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("lidar_calculate_button")
    ) {
        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.lidar_calculate_viewshed),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedButton(
            onClick = onImportLocalLidar,
            enabled = !uiState.isCalculating && !uiState.isExportingGeoTiff,
            shape = HorizonShapes.ControlShape,
            border = BorderStroke(1.dp, HorizonColors.accent.copy(alpha = 0.7f)),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = HorizonColors.surfaceWell,
                contentColor = HorizonColors.accent
            ),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("lidar_import_file_button")
        ) {
            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = stringResource(R.string.lidar_import_local_grid),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        val canExportGeoTiff = (uiState.hasTxSet || uiState.activePatch != null) &&
            !uiState.isCalculating &&
            !uiState.isExportingGeoTiff
        OutlinedButton(
            onClick = onExportGeoTiff,
            enabled = canExportGeoTiff,
            shape = HorizonShapes.ControlShape,
            border = BorderStroke(
                1.dp,
                if (canExportGeoTiff) HorizonColors.snrMarginal.copy(alpha = 0.75f) else HorizonColors.borderCard
            ),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = HorizonColors.surfaceWell,
                contentColor = HorizonColors.snrMarginal
            ),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("lidar_export_geotiff_button")
        ) {
            if (uiState.isExportingGeoTiff) {
                CircularProgressIndicator(
                    modifier = Modifier.size(15.dp),
                    color = HorizonColors.snrMarginal,
                    strokeWidth = 2.dp
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Download,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = if (uiState.isExportingGeoTiff) "Saving…" else stringResource(R.string.lidar_export_geotiff),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    if (uiState.exportStatusMessage != null) {
        Surface(
            color = HorizonColors.snrStrong.copy(alpha = 0.12f),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, HorizonColors.snrStrong.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("lidar_export_status_banner")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = uiState.exportStatusMessage,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    color = HorizonColors.snrStrong,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismissExportStatus,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("lidar_dismiss_export_status_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Dismiss GeoTIFF export status",
                        tint = HorizonColors.textSub,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }

    if (uiState.errorMessage != null) {
        val errorColor = MaterialTheme.colorScheme.error
        Surface(
            color = errorColor.copy(alpha = 0.12f),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, errorColor.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("lidar_error_banner")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = uiState.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = errorColor,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismissError,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("lidar_dismiss_error_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Dismiss LiDAR error",
                        tint = HorizonColors.textSub,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }

    if (uiState.importedFileName != null) {
        Surface(
            color = HorizonColors.snrStrong.copy(alpha = 0.12f),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, HorizonColors.snrStrong.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Local DSM/DTM: ${uiState.importedFileName}",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    color = HorizonColors.snrStrong,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onClearImportedLidar,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("lidar_clear_imported_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Clear imported local LiDAR grid",
                        tint = HorizonColors.textSub,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun LidarSx1262SpecPill() {
    Surface(
        color = HorizonColors.accent.copy(alpha = 0.10f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, HorizonColors.accent.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("lidar_sx1262_spec_pill")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Sensors,
                contentDescription = null,
                tint = HorizonColors.accent,
                modifier = Modifier.size(16.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Semtech SX1262 RX Baseline (Fixed)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = HorizonColors.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.lidar_sx1262_rx_summary),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    color = LocalTacticalPalette.current.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun LidarCoverageScorecard(result: LidarViewshedResult) {
    val palette = LocalTacticalPalette.current
    val accent = lidarDataSourceColor(result.dataSource)
    Surface(
        color = palette.level1CardSurface,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(palette.cardBorderWidth, accent.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
            .testTag("lidar_scorecard")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                LidarSourceBadge(
                    source = result.dataSource,
                    label = result.sourceLabel,
                    accentColor = accent
                )
                Text(
                    text = "${result.computeTimeMs} ms • 1.0 m step",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    style = MaterialTheme.typography.labelSmall.tnum(),
                    color = palette.textSecondary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LidarMetricTile(
                    label = "Covered Area",
                    primary = String.format(Locale.US, "%.2f ac", result.coveredAreaAcres),
                    secondary = String.format(Locale.US, "%,.0f m²", result.coveredAreaSqMeters),
                    accentColor = HorizonColors.snrStrong,
                    modifier = Modifier.weight(1f)
                )
                LidarMetricTile(
                    label = "Max Clear Range",
                    primary = String.format(Locale.US, "%.0f m", result.maxClearRangeMeters),
                    secondary = String.format(
                        Locale.US,
                        "%.0f ft",
                        result.maxClearRangeMeters * LidarViewshedEngine.METERS_TO_FEET
                    ),
                    accentColor = HorizonColors.accent,
                    modifier = Modifier.weight(1f)
                )
                LidarMetricTile(
                    label = "Corridor ≥60% F1",
                    primary = String.format(Locale.US, "%.1f%%", result.corridorClearancePct),
                    secondary = String.format(
                        Locale.US,
                        "TX %.0fft / RX %.0fft",
                        result.params.txHeightFt,
                        result.params.rxHeightFt
                    ),
                    accentColor = HorizonColors.snrMarginal,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun LidarMetricTile(
    label: String,
    primary: String,
    secondary: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    MetricWell(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = formatMetricAnnotatedString(primary, unitColor = palette.textUnitSuffix),
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                style = MaterialTheme.typography.labelLarge.tnum(),
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = formatMetricAnnotatedString(secondary, unitColor = palette.textUnitSuffix),
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                style = MaterialTheme.typography.labelSmall.tnum(),
                color = palette.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LidarHybridNumericSliderRow(
    label: String,
    dualSubLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    step: Float,
    textValue: String,
    unitSuffix: String,
    accentColor: Color,
    sliderTag: String,
    inputTag: String,
    tickValues: List<Float> = emptyList(),
    onDragStateChange: (Boolean) -> Unit = {},
    onSliderChange: (Float) -> Unit,
    onTextChange: (String) -> Unit
) {
    val palette = LocalTacticalPalette.current
    val hapticFeedback = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    var isDragging by remember { mutableStateOf(false) }
    var lastSnappedValue by remember(sliderTag) {
        mutableStateOf(
            quantizeAndClampNumericValue(
                raw = value,
                valueRange = valueRange,
                step = step,
                isDecimal = step < 1f
            )
        )
    }

    LaunchedEffect(value, isDragging) {
        if (!isDragging) {
            lastSnappedValue = quantizeAndClampNumericValue(
                raw = value,
                valueRange = valueRange,
                step = step,
                isDecimal = step < 1f
            )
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

    Surface(
        color = palette.level1CardSurface,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(palette.cardBorderWidth, palette.cardBorder, RoundedCornerShape(10.dp))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = dualSubLabel,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        color = palette.textSecondary
                    )
                }
                OutlinedTextField(
                    value = textValue,
                    onValueChange = onTextChange,
                    singleLine = true,
                    suffix = {
                        Text(
                            text = unitSuffix,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = palette.textSecondary
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    textStyle = MaterialTheme.typography.bodySmall.tnum().copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = accentColor
                    ),
                    shape = RoundedCornerShape(8.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = palette.level2MetricWell,
                        unfocusedContainerColor = palette.level2MetricWell,
                        focusedBorderColor = accentColor,
                        unfocusedBorderColor = palette.wellBorder
                    ),
                    modifier = Modifier
                        .width(96.dp)
                        .testTag(inputTag)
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
                        val snapped = quantizeAndClampNumericValue(
                            raw = incoming,
                            valueRange = valueRange,
                            step = step,
                            isDecimal = step < 1f
                        )
                        if (snapped != lastSnappedValue) {
                            hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            lastSnappedValue = snapped
                        }
                        onSliderChange(snapped)
                    },
                    valueRange = valueRange,
                    interactionSource = interactionSource,
                    colors = SliderDefaults.colors(
                        thumbColor = accentColor,
                        activeTrackColor = accentColor,
                        inactiveTrackColor = palette.cardBorder
                    ),
                    modifier = Modifier
                        .height(28.dp)
                        .testTag(sliderTag)
                )
            }
        }
    }
}

@Composable
private fun LidarRadioAccordion(
    uiState: LidarStreetUiState,
    @Suppress("UNUSED_PARAMETER")
    onFrequencyChange: (String) -> Unit,
    onTxPowerChange: (Float) -> Unit,
    onAntennaGainChange: (Float) -> Unit,
    onCableLossChange: (Float) -> Unit,
    onOpacityChange: (Float) -> Unit,
    connectedRfProfile: ConnectedRadioRfProfile = ConnectedRadioRfProfile.DEFAULT,
    onSliderDragChange: (String, Boolean) -> Unit = { _, _ -> },
    initialExpanded: Boolean = false
) {
    var expanded by rememberSaveable(initialExpanded) { mutableStateOf(initialExpanded) }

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
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("lidar_advanced_rf_toggle"),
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
                            text = stringResource(R.string.lidar_tx_rf_params_section),
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.textPrimary
                        )
                        val summaryText = String.format(
                            Locale.US,
                            "%s MHz • %d dBm • %.1f dBi • -%.1f dB loss",
                            uiState.frequencyText.ifBlank { "906.875" },
                            uiState.txPowerDbm.roundToInt(),
                            uiState.antennaGainDbi,
                            uiState.cableLossDb
                        )
                        Text(
                            text = formatMetricAnnotatedString(summaryText, unitColor = palette.textUnitSuffix),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            style = MaterialTheme.typography.labelSmall.tnum(),
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = "Toggle TX RF parameters",
                    tint = palette.textSecondary
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LiveRadioRfTelemetryPill(
                        profile = connectedRfProfile,
                        compact = true,
                        testTag = "lidar_live_rf_telemetry_pill"
                    )

                    RfLabeledSlider(
                        label = "TX Power",
                        valueText = HardwarePowerDefaults.formatTxPowerWithWatts(uiState.txPowerDbm),
                        value = uiState.txPowerDbm,
                        valueRange = HardwarePowerDefaults.MIN_TX_POWER_DBM..HardwarePowerDefaults.MAX_TX_POWER_DBM,
                        step = HardwarePowerDefaults.TX_POWER_STEP_DBM,
                        tickValues = HardwarePowerDefaults.TX_POWER_NOTCHES_DBM,
                        accentColor = HorizonColors.snrStrong,
                        sliderTestTag = "lidar_tx_power_slider",
                        onDragStateChange = { onSliderDragChange("lidar_tx_power", it) },
                        onValueChange = onTxPowerChange
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            RfLabeledSlider(
                                label = "Ant Gain",
                                valueText = String.format(Locale.US, "%.1f dBi", uiState.antennaGainDbi),
                                value = uiState.antennaGainDbi,
                                valueRange = -3f..12f,
                                step = HardwarePowerDefaults.ANTENNA_GAIN_STEP_DBI,
                                tickValues = listOf(0f) + HardwarePowerDefaults.ANTENNA_GAIN_NOTCHES_DBI,
                                accentColor = HorizonColors.snrStrong,
                                sliderTestTag = "lidar_gain_slider",
                                onDragStateChange = { onSliderDragChange("lidar_gain", it) },
                                onValueChange = onAntennaGainChange
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            RfLabeledSlider(
                                label = "Cable Loss",
                                valueText = String.format(Locale.US, "%.1f dB", uiState.cableLossDb),
                                value = uiState.cableLossDb,
                                valueRange = 0f..6f,
                                step = HardwarePowerDefaults.CABLE_LOSS_STEP_DB,
                                tickValues = HardwarePowerDefaults.CABLE_LOSS_NOTCHES_DB + listOf(4.0f, 5.0f),
                                accentColor = HorizonColors.snrMarginal,
                                sliderTestTag = "lidar_cable_loss_slider",
                                onDragStateChange = { onSliderDragChange("lidar_loss", it) },
                                onValueChange = onCableLossChange
                            )
                        }
                    }

                    RfLabeledSlider(
                        label = "Overlay Opacity",
                        valueText = "${(uiState.overlayOpacity * 100).roundToInt()}%",
                        value = uiState.overlayOpacity,
                        valueRange = 0.15f..0.95f,
                        step = 0.05f,
                        tickValues = listOf(0.25f, 0.5f, 0.75f),
                        accentColor = HorizonColors.accent,
                        sliderTestTag = "lidar_opacity_slider",
                        onDragStateChange = { onSliderDragChange("lidar_opacity", it) },
                        onValueChange = onOpacityChange
                    )
                }
            }
        }
    }
}

@Composable
internal fun LidarSourceBadge(
    source: LidarDataSource,
    label: String,
    accentColor: Color = Color.Unspecified,
    modifier: Modifier = Modifier
) {
    val resolvedAccent = accentColor.takeOrElse { lidarDataSourceColor(source) }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(resolvedAccent.copy(alpha = 0.16f))
            .border(1.dp, resolvedAccent.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .testTag("lidar_source_badge"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(resolvedAccent)
        )
        Text(
            text = label,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            color = resolvedAccent,
            maxLines = 1
        )
    }
}

@Composable
internal fun lidarDataSourceColor(source: LidarDataSource): Color = when (source) {
    LidarDataSource.USGS_3DEP_1M,
    LidarDataSource.LOCAL_GEOTIFF,
    LidarDataSource.LOCAL_ASCII_GRID -> HorizonColors.snrStrong
    LidarDataSource.CACHED_3DEP_1M -> HorizonColors.accent
    LidarDataSource.TERRARIUM_10M_FALLBACK -> HorizonColors.snrMarginal
}
