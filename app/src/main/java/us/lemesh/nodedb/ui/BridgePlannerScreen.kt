package us.lemesh.nodedb.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.BridgeProfileMode
import us.lemesh.nodedb.data.BridgeProfileSample
import us.lemesh.nodedb.data.FadeMarginPreset
import us.lemesh.nodedb.data.MapExportEngine
import us.lemesh.nodedb.data.MeshGeoUtils
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.OutreachContactConfig
import us.lemesh.nodedb.data.RelayBridgeEngine
import us.lemesh.nodedb.data.RelayCandidate
import us.lemesh.nodedb.data.ViewshedPointStatus
import us.lemesh.nodedb.ui.state.WorkspaceMode
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.formatMetricAnnotatedString
import us.lemesh.nodedb.ui.theme.tnum
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun BridgePlannerScreen(
    uiState: BridgeUiState,
    existingNodes: List<MeshNode>,
    baseLayer: MapBaseLayer,
    onSelectBaseLayer: (MapBaseLayer) -> Unit,
    @Suppress("UNUSED_PARAMETER") onToggleTopBarExpanded: () -> Unit,
    onTogglePlacementMode: (PinPlacementMode) -> Unit = {},
    onDisarmPlacementMode: () -> Unit = {},
    onMapTap: (Double, Double) -> Unit,
    onPlacePinFromNodeTap: (MeshNode) -> Unit = {},
    onTxDragEnd: (Double, Double) -> Unit,
    onRxDragEnd: (Double, Double) -> Unit,
    onSelectTxNode: (MeshNode) -> Unit,
    onSelectRxNode: (MeshNode) -> Unit,
    @Suppress("UNUSED_PARAMETER") onExistingNodeTap: (MeshNode) -> Unit,
    onSwapTxRx: () -> Unit,
    onClearOverlay: () -> Unit,
    onResetAll: () -> Unit,
    onTxHeightChange: (Float) -> Unit,
    onRxHeightChange: (Float) -> Unit,
    onRelayHeightChange: (Float) -> Unit,
    onRadiusKmChange: (Int) -> Unit,
    onFrequencyChange: (String) -> Unit,
    onTxPowerChange: (Float) -> Unit,
    onTxAntennaGainChange: (Float) -> Unit,
    onTxSensitivityChange: (Float) -> Unit,
    onRxPowerChange: (Float) -> Unit,
    onRxAntennaGainChange: (Float) -> Unit,
    onRxSensitivityChange: (Float) -> Unit,
    onRelayPowerChange: (Float) -> Unit,
    onRelayAntennaGainChange: (Float) -> Unit,
    onRelaySensitivityChange: (Float) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onCalculateBridge: () -> Unit,
    onSelectCandidate: (Int) -> Unit,
    onSelectDrawerTab: (BridgeDrawerTab) -> Unit,
    onSelectObstruction: (String?) -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier,
    onSelectProfileMode: (BridgeProfileMode) -> Unit = {},
    onScrubProfileSample: (BridgeProfileSample?) -> Unit = {},
    onRetryLiveProfile: () -> Unit = {},
    onToggleTxConfigLock: (() -> Unit)? = null,
    onToggleRxConfigLock: (() -> Unit)? = null,
    onToggleFixSelection: (String) -> Unit = {},
    onApplySingleFix: (String) -> Unit = {},
    onApplySelectedFixes: () -> Unit = {},
    outreachContactConfig: OutreachContactConfig = OutreachContactConfig(),
    onSaveCandidateAsNode: ((RelayCandidate) -> Unit)? = null,
    onLandOnlyChange: (Boolean) -> Unit = {},
    onMinRelayElevationChange: (Float) -> Unit = {},
    onMaxRoadDistanceChange: (Float) -> Unit = {},
    onExcludeRadiusChange: (Float) -> Unit = {},
    onExcludeCenterChange: (Double?, Double?) -> Unit = { _, _ -> }
) {
    val plottedNodes = remember(existingNodes) {
        existingNodes.filter { it.hasValidGps }.sortedBy { it.displayLongName.lowercase() }
    }
    var controlsExpanded by rememberSaveable { mutableStateOf(false) }
    var showMapToolsSheet by remember { mutableStateOf(false) }
    var inspectedMapNode by remember { mutableStateOf<MeshNode?>(null) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showBridgeExportSheet by rememberSaveable { mutableStateOf(false) }
    var activeMapView by remember { mutableStateOf<MapView?>(null) }

    val isPlacementArmed = uiState.placementMode != PinPlacementMode.NONE

    val obstructions = remember(uiState.currentResult, uiState.selectedCandidateIndex, uiState.liveDirectHop) {
        val solved = uiState.currentResult
        if (solved != null) {
            RelayBridgeEngine.buildObstructionList(solved, uiState.selectedCandidateIndex)
        } else {
            RelayBridgeEngine.buildDirectObstructionList(uiState.liveDirectHop)
        }
    }
    val selectedObstruction = remember(obstructions, uiState.selectedObstructionId) {
        obstructions.firstOrNull { it.id == uiState.selectedObstructionId }
    }
    val activeCandidateRank = remember(uiState.currentResult, uiState.selectedCandidateIndex) {
        val result = uiState.currentResult ?: return@remember null
        (result.topCandidates.getOrNull(uiState.selectedCandidateIndex)
            ?: result.topCandidates.firstOrNull())?.rank
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(HorizonColors.backdrop)
    ) {
        MeshRfMapCanvas(
            mode = WorkspaceMode.BRIDGE,
            baseLayer = baseLayer,
            nodes = plottedNodes,
            overlayOpacity = uiState.overlayOpacity,
            bridgeTxLat = uiState.txLat,
            bridgeTxLon = uiState.txLon,
            bridgeRxLat = uiState.rxLat,
            bridgeRxLon = uiState.rxLon,
            bridgeRadiusKm = uiState.radiusKm,
            bridgeResult = uiState.currentResult,
            bridgeSelectedCandidateIndex = uiState.selectedCandidateIndex,
            bridgePreviewCandidateIndex = uiState.previewCandidateIndex,
            bridgeObstructions = obstructions,
            bridgeSelectedObstructionId = uiState.selectedObstructionId,
            bridgeObstructionFocusNonce = uiState.obstructionFocusNonce,
            bridgeLiveDirectHop = uiState.liveDirectHop,
            bridgeScrubbedProfileSample = uiState.scrubbedProfileSample,
            isTxLocked = uiState.txConfigLocked,
            isRxLocked = uiState.rxConfigLocked,
            isRfPlacementArmed = isPlacementArmed,
            onMapCoordinateTap = onMapTap,
            onMapOrNodeTapped = { lat, lon, tappedNode ->
                if (isPlacementArmed) {
                    val gpsNode = tappedNode?.takeIf { it.hasValidGps }
                    if (gpsNode != null) {
                        onPlacePinFromNodeTap(gpsNode)
                    } else {
                        onMapTap(lat, lon)
                    }
                } else if (tappedNode != null) {
                    inspectedMapNode = tappedNode
                }
            },
            onTxDragEnd = onTxDragEnd,
            onRxDragEnd = onRxDragEnd,
            onEndpointPinTap = { endpoint ->
                if (isPlacementArmed) {
                    val target = when (endpoint) {
                        RfPinEndpoint.TX -> uiState.txLat?.let { lat ->
                            uiState.txLon?.let { lon -> Triple(lat, lon, uiState.txNode) }
                        }
                        RfPinEndpoint.RX -> uiState.rxLat?.let { lat ->
                            uiState.rxLon?.let { lon -> Triple(lat, lon, uiState.rxNode) }
                        }
                    }
                    if (target != null) {
                        val gpsNode = target.third?.takeIf { it.hasValidGps }
                        if (gpsNode != null) {
                            onPlacePinFromNodeTap(gpsNode)
                        } else {
                            onMapTap(target.first, target.second)
                        }
                    }
                }
            },
            onRfNodeTap = { tappedNode ->
                if (isPlacementArmed) {
                    onPlacePinFromNodeTap(tappedNode)
                } else {
                    inspectedMapNode = tappedNode
                }
            },
            onCandidatePinTap = onSelectCandidate,
            onObstructionPinTap = { obsId ->
                onSelectObstruction(obsId)
                onSelectDrawerTab(BridgeDrawerTab.OBSTRUCTIONS)
                controlsExpanded = true
            },
            onMapViewReady = { activeMapView = it },
            modifier = Modifier.fillMaxSize()
        )

        var isTopCardExpanded by rememberSaveable { mutableStateOf(true) }

        // Unified collapsible top card
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .statusBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            UnifiedHorizonTopCard(
                expanded = isTopCardExpanded,
                onToggleExpanded = { isTopCardExpanded = !isTopCardExpanded }
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PinPlacementControlCluster(
                        placementMode = uiState.placementMode,
                        hasTxSet = uiState.hasTxSet,
                        hasRxSet = uiState.hasRxSet,
                        testTagPrefix = "bridge",
                        txSiteConfig = uiState.txSiteConfig,
                        rxSiteConfig = uiState.rxSiteConfig,
                        isTxLocked = uiState.txConfigLocked,
                        isRxLocked = uiState.rxConfigLocked,
                        onTogglePlaceTx = { onTogglePlacementMode(PinPlacementMode.PLACE_TX) },
                        onTogglePlaceRx = { onTogglePlacementMode(PinPlacementMode.PLACE_RX) },
                        onSwapTxRx = onSwapTxRx,
                        onClearPins = onResetAll
                    )
                    BridgeStatusLine(uiState = uiState)
                }
            }

            ArmedPlacementPromptBanner(
                placementMode = uiState.placementMode,
                onCancel = onDisarmPlacementMode
            )

            AnimatedVisibility(visible = uiState.errorMessage != null) {
                RfFloatingErrorBanner(
                    message = uiState.errorMessage.orEmpty(),
                    onDismiss = onDismissError
                )
            }

            AnimatedVisibility(visible = selectedObstruction != null) {
                selectedObstruction?.let { obs ->
                    BridgeSelectedObstructionCallout(
                        item = obs,
                        relayRank = activeCandidateRank,
                        onDismiss = { onSelectObstruction(null) }
                    )
                }
            }
        }

        if (uiState.isCalculating) {
            RfPlannerProgressOverlay(
                note = uiState.statusNote ?: "Solving TX–RX bridge…",
                borderColor = HorizonColors.snrStrong,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 720.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                FloatingMapToolsButton(
                    onClick = { showMapToolsSheet = true },
                    testTag = "bridge_map_tools_fab"
                )
            }

            val palette = LocalTacticalPalette.current
            Surface(
                color = palette.level3FloatingHud,
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(palette.hudBorderWidth, palette.hudBorder, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    BridgeFinderHeaderCard(
                        uiState = uiState,
                        controlsExpanded = controlsExpanded,
                        onCalculateBridge = {
                            controlsExpanded = true
                            onCalculateBridge()
                        },
                        onOpenExport = { showBridgeExportSheet = true },
                        onToggleExpanded = { controlsExpanded = !controlsExpanded },
                        showExpandToggle = true
                    )

                    AnimatedVisibility(visible = controlsExpanded) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BridgeViewSwitcher(
                                activeTab = uiState.activeDrawerTab,
                                directVerdict = resolveDirectVerdict(uiState),
                                candidateCount = uiState.currentResult?.topCandidates?.size ?: 0,
                                onSelectTab = onSelectDrawerTab
                            )

                            var draggingSliders by remember { mutableStateOf(emptySet<String>()) }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 400.dp)
                                    .verticalScroll(rememberScrollState(), enabled = draggingSliders.isEmpty()),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                when (uiState.activeDrawerTab) {
                                    BridgeDrawerTab.RESULTS -> {
                                        BridgeControlsContent(
                                            uiState = uiState,
                                            plottedNodes = plottedNodes,
                                            onSelectTxNode = onSelectTxNode,
                                            onSelectRxNode = onSelectRxNode,
                                            onTxHeightChange = onTxHeightChange,
                                            onRxHeightChange = onRxHeightChange,
                                            onRelayHeightChange = onRelayHeightChange,
                                            onRadiusKmChange = onRadiusKmChange,
                                            onFrequencyChange = onFrequencyChange,
                                            onTxPowerChange = onTxPowerChange,
                                            onTxAntennaGainChange = onTxAntennaGainChange,
                                            onTxSensitivityChange = onTxSensitivityChange,
                                            onRxPowerChange = onRxPowerChange,
                                            onRxAntennaGainChange = onRxAntennaGainChange,
                                            onRxSensitivityChange = onRxSensitivityChange,
                                            onRelayPowerChange = onRelayPowerChange,
                                            onRelayAntennaGainChange = onRelayAntennaGainChange,
                                            onRelaySensitivityChange = onRelaySensitivityChange,
                                            onOpacityChange = onOpacityChange,
                                            onCalculateBridge = onCalculateBridge,
                                            onDismissError = onDismissError,
                                            onLandOnlyChange = onLandOnlyChange,
                                            onMinRelayElevationChange = onMinRelayElevationChange,
                                            onMaxRoadDistanceChange = onMaxRoadDistanceChange,
                                            onExcludeRadiusChange = onExcludeRadiusChange,
                                            onExcludeCenterChange = onExcludeCenterChange,
                                            onToggleTxConfigLock = onToggleTxConfigLock,
                                            onToggleRxConfigLock = onToggleRxConfigLock,
                                            onSliderDragChange = { key, isDragging ->
                                                draggingSliders = updateDraggingSliders(draggingSliders, key, isDragging)
                                            }
                                        )
                                        if (uiState.currentResult != null) {
                                            BridgeScorecardSection(
                                                result = uiState.currentResult,
                                                selectedCandidateIndex = uiState.selectedCandidateIndex,
                                                onSelectCandidate = onSelectCandidate,
                                                isViewshedStale = uiState.isViewshedStale,
                                                onFocusCandidate = { idx, cand ->
                                                    onSelectCandidate(idx)
                                                    activeMapView?.controller?.animateTo(
                                                        GeoPoint(cand.latitude, cand.longitude),
                                                        13.5,
                                                        450L
                                                    )
                                                },
                                                onSaveCandidateAsNode = onSaveCandidateAsNode,
                                                txConfigLocked = uiState.txConfigLocked,
                                                rxConfigLocked = uiState.rxConfigLocked,
                                                suggestedFixes = uiState.suggestedFixes,
                                                selectedFixIds = uiState.selectedFixIds,
                                                onToggleFixSelection = onToggleFixSelection,
                                                onApplySingleFix = onApplySingleFix,
                                                onApplySelectedFixes = onApplySelectedFixes
                                            )
                                        } else {
                                            BridgeEmptyPrompt()
                                        }
                                    }

                                    BridgeDrawerTab.OBSTRUCTIONS -> {
                                        val result = uiState.currentResult
                                        val hasProfileSource = result != null ||
                                            uiState.liveDirectHop != null ||
                                            uiState.isLiveProfileLoading ||
                                            uiState.liveProfileError != null
                                        if (hasProfileSource) {
                                            BridgeObstructionsSection(
                                                result = result,
                                                selectedCandidateIndex = uiState.selectedCandidateIndex,
                                                selectedObstructionId = uiState.selectedObstructionId,
                                                txHeightMeters = uiState.txAntennaHeightMeters,
                                                rxHeightMeters = uiState.rxAntennaHeightMeters,
                                                relayHeightMeters = uiState.relayAntennaHeightMeters,
                                                onTxHeightChange = onTxHeightChange,
                                                onRxHeightChange = onRxHeightChange,
                                                onRelayHeightChange = onRelayHeightChange,
                                                onSelectCandidate = onSelectCandidate,
                                                onSelectObstruction = { obsId ->
                                                    onSelectObstruction(obsId)
                                                },
                                                liveDirectHop = uiState.liveDirectHop,
                                                isLiveProfileLoading = uiState.isLiveProfileLoading,
                                                liveProfileError = uiState.liveProfileError,
                                                profileMode = uiState.profileMode,
                                                scrubbedProfileSample = uiState.scrubbedProfileSample,
                                                onSelectProfileMode = onSelectProfileMode,
                                                onScrubProfileSample = onScrubProfileSample,
                                                onRetryLiveProfile = onRetryLiveProfile,
                                                relayPowerDbm = uiState.relayPowerDbm,
                                                relayAntennaGainDbi = uiState.relayAntennaGainDbi,
                                                relaySensitivityDbm = uiState.relaySensitivityDbm,
                                                onRelayPowerChange = onRelayPowerChange,
                                                onRelayAntennaGainChange = onRelayAntennaGainChange,
                                                onRelaySensitivityChange = onRelaySensitivityChange,
                                                onSliderDragChange = { key, isDragging ->
                                                    draggingSliders = updateDraggingSliders(draggingSliders, key, isDragging)
                                                }
                                            )
                                        } else {
                                            BridgeObstructionsEmptyPrompt(
                                                onSwitchToResults = { onSelectDrawerTab(BridgeDrawerTab.RESULTS) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showMapToolsSheet) {
        MapToolsBottomSheet(
            baseLayer = baseLayer,
            legendMode = MapToolsLegendMode.BRIDGE,
            sensitivityDbm = maxOf(
                uiState.txSensitivityDbm,
                uiState.rxSensitivityDbm,
                uiState.relaySensitivityDbm
            ).toDouble(),
            testTagPrefix = "bridge",
            onSelectBaseLayer = onSelectBaseLayer,
            onExport = { showExportDialog = true },
            hasClearableOverlay = uiState.currentResult != null && !uiState.isCalculating,
            onClearOverlay = onClearOverlay,
            hasResettablePins = uiState.hasAnyOverlayOrPins && !uiState.isCalculating,
            onResetPins = onResetAll,
            onDismiss = { showMapToolsSheet = false }
        )
    }

    inspectedMapNode?.let { tappedNode ->
        val isCurrentTx = uiState.txNode?.let { it.id == tappedNode.id && it.num == tappedNode.num } == true
        val isCurrentRx = uiState.rxNode?.let { it.id == tappedNode.id && it.num == tappedNode.num } == true
        RfNodeSiteActionSheet(
            node = tappedNode,
            isCurrentTx = isCurrentTx,
            isCurrentRx = isCurrentRx,
            onSetAsTx = {
                onSelectTxNode(tappedNode)
                inspectedMapNode = null
            },
            onSetAsRx = {
                onSelectRxNode(tappedNode)
                inspectedMapNode = null
            },
            onDismiss = { inspectedMapNode = null }
        )
    }

    MapExportHost(
        visible = showExportDialog,
        filePrefix = "lemesh_bridge",
        mapViewProvider = { activeMapView },
        buildGeoJson = {
            MapExportEngine.buildBridgeGeoJson(
                uiState = uiState,
                baseLayerName = baseLayer.displayName
            )
        },
        buildSummary = {
            MapExportEngine.buildBridgeSummary(
                uiState = uiState,
                baseLayer = baseLayer
            )
        },
        buildKml = {
            MapExportEngine.buildBridgeKml(
                uiState = uiState,
                baseLayerName = baseLayer.displayName
            )
        },
        onDismiss = { showExportDialog = false }
    )

    if (showBridgeExportSheet) {
        BridgeExportSheet(
            bridgeState = uiState,
            contactConfig = outreachContactConfig,
            onDismiss = { showBridgeExportSheet = false }
        )
    }
}

@Composable
internal fun BridgeStatusLine(uiState: BridgeUiState) {
    val distKm = uiState.directDistanceKm
    val bearingDeg = uiState.directBearingDeg
    val statusText = if (distKm != null && bearingDeg != null) {
        val modeSuffix = when (uiState.placementMode) {
            PinPlacementMode.PLACE_TX -> " • Tap map or node for TX"
            PinPlacementMode.PLACE_RX -> " • Tap map or node for RX"
            PinPlacementMode.NONE -> ""
        }
        String.format(
            Locale.US,
            "TX ↔ RX: %.2f km (%s)%s",
            distKm,
            MeshGeoUtils.formatCardinalDirection(bearingDeg),
            modeSuffix
        )
    } else {
        val txBadge = if (uiState.hasTxSet) "TX: ${uiState.txLabel}" else "TX Unset"
        val rxBadge = if (uiState.hasRxSet) "RX: ${uiState.rxLabel}" else "RX Unset"
        val actionHint = when (uiState.placementMode) {
            PinPlacementMode.PLACE_TX -> "Tap map or node for TX"
            PinPlacementMode.PLACE_RX -> "Tap map or node for RX"
            PinPlacementMode.NONE -> "Tap Place TX or Place RX"
        }
        "$txBadge • $rxBadge • $actionHint"
    }

    Text(
        text = statusText,
        fontFamily = JetBrainsMonoFontFamily,
        fontSize = 12.sp,
        color = if (distKm != null) HorizonColors.snrStrong else HorizonColors.snrMarginal,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
internal fun BridgeControlsContent(
    uiState: BridgeUiState,
    plottedNodes: List<MeshNode>,
    onSelectTxNode: (MeshNode) -> Unit,
    onSelectRxNode: (MeshNode) -> Unit,
    onTxHeightChange: (Float) -> Unit,
    onRxHeightChange: (Float) -> Unit,
    onRelayHeightChange: (Float) -> Unit,
    onRadiusKmChange: (Int) -> Unit,
    onFrequencyChange: (String) -> Unit,
    onTxPowerChange: (Float) -> Unit,
    onTxAntennaGainChange: (Float) -> Unit,
    onTxSensitivityChange: (Float) -> Unit,
    onRxPowerChange: (Float) -> Unit,
    onRxAntennaGainChange: (Float) -> Unit,
    onRxSensitivityChange: (Float) -> Unit,
    onRelayPowerChange: (Float) -> Unit,
    onRelayAntennaGainChange: (Float) -> Unit,
    onRelaySensitivityChange: (Float) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onCalculateBridge: () -> Unit,
    onDismissError: () -> Unit,
    onLandOnlyChange: (Boolean) -> Unit = {},
    onMinRelayElevationChange: (Float) -> Unit = {},
    onMaxRoadDistanceChange: (Float) -> Unit = {},
    onExcludeRadiusChange: (Float) -> Unit = {},
    onExcludeCenterChange: (Double?, Double?) -> Unit = { _, _ -> },
    onSelectFadeMarginPreset: ((FadeMarginPreset) -> Unit)? = null,
    onToggleTxConfigLock: (() -> Unit)? = null,
    onToggleRxConfigLock: (() -> Unit)? = null,
    onToggleTxFollowMe: (() -> Unit)? = null,
    onToggleRxFollowMe: (() -> Unit)? = null,
    onToggleRibbonPreview: (() -> Unit)? = null,
    onPlaceTxClick: (() -> Unit)? = null,
    onPlaceRxClick: (() -> Unit)? = null,
    onSliderDragChange: (String, Boolean) -> Unit = { _, _ -> },
    connectedRfProfile: us.lemesh.nodedb.data.ConnectedRadioRfProfile = us.lemesh.nodedb.data.ConnectedRadioRfProfile.DEFAULT,
    expandRadioCardsByDefault: Boolean = false
) {
    SiteRadioAndMastCard(
        role = "TX",
        label = uiState.txLabel,
        lat = uiState.txLat,
        lon = uiState.txLon,
        groundElevationMeters = uiState.txGroundElevationMeters,
        isElevLoading = uiState.isTxElevLoading,
        accentColor = HorizonColors.snrMarginal,
        mastHeightMeters = uiState.txAntennaHeightMeters,
        powerDbm = uiState.txPowerDbm,
        antennaGainDbi = uiState.txAntennaGainDbi,
        sensitivityDbm = uiState.txSensitivityDbm,
        plottedNodes = plottedNodes,
        tagPrefix = "bridge_tx",
        pickNodeTestTag = "bridge_pick_tx_node",
        onSelectNode = onSelectTxNode,
        onMastHeightChange = onTxHeightChange,
        onPowerChange = onTxPowerChange,
        onAntennaGainChange = onTxAntennaGainChange,
        onSensitivityChange = onTxSensitivityChange,
        isConfigLocked = uiState.txConfigLocked,
        onToggleConfigLock = onToggleTxConfigLock,
        isFollowMeEnabled = uiState.isTxFollowMeEnabled,
        onToggleFollowMe = onToggleTxFollowMe,
        isRibbonPreviewEnabled = uiState.isRibbonPreviewEnabled,
        onToggleRibbonPreview = onToggleRibbonPreview,
        onPlaceClick = onPlaceTxClick,
        isPlacementArmed = uiState.placementMode == PinPlacementMode.PLACE_TX,
        onSliderDragChange = onSliderDragChange,
        initialExpanded = expandRadioCardsByDefault
    )

    SiteRadioAndMastCard(
        role = "RX",
        label = uiState.rxLabel,
        lat = uiState.rxLat,
        lon = uiState.rxLon,
        groundElevationMeters = uiState.rxGroundElevationMeters,
        isElevLoading = uiState.isRxElevLoading,
        accentColor = HorizonColors.accent,
        mastHeightMeters = uiState.rxAntennaHeightMeters,
        powerDbm = uiState.rxPowerDbm,
        antennaGainDbi = uiState.rxAntennaGainDbi,
        sensitivityDbm = uiState.rxSensitivityDbm,
        plottedNodes = plottedNodes,
        tagPrefix = "bridge_rx",
        pickNodeTestTag = "bridge_pick_rx_node",
        onSelectNode = onSelectRxNode,
        onMastHeightChange = onRxHeightChange,
        onPowerChange = onRxPowerChange,
        onAntennaGainChange = onRxAntennaGainChange,
        onSensitivityChange = onRxSensitivityChange,
        isConfigLocked = uiState.rxConfigLocked,
        onToggleConfigLock = onToggleRxConfigLock,
        isFollowMeEnabled = uiState.isRxFollowMeEnabled,
        onToggleFollowMe = onToggleRxFollowMe,
        isRibbonPreviewEnabled = uiState.isRibbonPreviewEnabled,
        onToggleRibbonPreview = onToggleRibbonPreview,
        onPlaceClick = onPlaceRxClick,
        isPlacementArmed = uiState.placementMode == PinPlacementMode.PLACE_RX,
        onSliderDragChange = onSliderDragChange,
        initialExpanded = expandRadioCardsByDefault
    )

    BridgeRelayRadioCard(
        relayHeightMeters = uiState.relayAntennaHeightMeters,
        relayPowerDbm = uiState.relayPowerDbm,
        relayAntennaGainDbi = uiState.relayAntennaGainDbi,
        relaySensitivityDbm = uiState.relaySensitivityDbm,
        tagPrefix = "bridge_relay",
        onRelayHeightChange = onRelayHeightChange,
        onRelayPowerChange = onRelayPowerChange,
        onRelayAntennaGainChange = onRelayAntennaGainChange,
        onRelaySensitivityChange = onRelaySensitivityChange,
        onSliderDragChange = onSliderDragChange,
        initialExpanded = expandRadioCardsByDefault
    )

    RfRadioParamsSection(
        radiusLabel = "Viewshed Radius per Endpoint",
        radiusKm = uiState.radiusKm,
        radiusTagPrefix = "bridge_radius_",
        selectedRadiusColor = HorizonColors.snrStrong,
        frequencyText = uiState.frequencyText,
        txPowerDbm = uiState.txPowerDbm,
        antennaGainDbi = uiState.txAntennaGainDbi,
        sensitivityDbm = uiState.txSensitivityDbm,
        opacityLabel = "Overlay Opacity",
        overlayOpacity = uiState.overlayOpacity,
        errorMessage = null,
        onRadiusKmChange = onRadiusKmChange,
        onFrequencyChange = onFrequencyChange,
        onTxPowerChange = {},
        onAntennaGainChange = {},
        onSensitivityChange = {},
        onOpacityChange = onOpacityChange,
        onDismissError = onDismissError,
        showPerNodeRadioSliders = false,
        onSliderDragChange = onSliderDragChange,
        connectedRfProfile = connectedRfProfile,
        initialAdvancedExpanded = expandRadioCardsByDefault
    )

    BridgeSiteConstraintsCard(
        uiState = uiState,
        onLandOnlyChange = onLandOnlyChange,
        onMinRelayElevationChange = onMinRelayElevationChange,
        onMaxRoadDistanceChange = onMaxRoadDistanceChange,
        onExcludeRadiusChange = onExcludeRadiusChange,
        onExcludeCenterChange = onExcludeCenterChange
    )

    if (onSelectFadeMarginPreset != null) {
        PropagationFadeMarginStrip(
            selectedPreset = uiState.fadeMarginPreset,
            onSelectPreset = onSelectFadeMarginPreset,
            testTagPrefix = "bridge"
        )
    }

    Button(
        onClick = onCalculateBridge,
        enabled = uiState.areBothEndpointsSet && !uiState.isCalculating,
        shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = HorizonColors.snrStrong,
            contentColor = HorizonColors.onAccent
        ),
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("find_best_bridge_button")
    ) {
        Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = "Find Best Bridge Location",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
internal fun BridgeEmptyPrompt() {
    val palette = LocalTacticalPalette.current
    Surface(
        color = palette.level1CardSurface,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(palette.cardBorderWidth, palette.cardBorder, RoundedCornerShape(12.dp))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "Ready to Bridge TX ↔ RX",
                style = MaterialTheme.typography.titleSmall,
                color = palette.textPrimary
            )
            Text(
                text = "Tap Place TX and Place RX to position endpoints on the map or snap to existing nodes, drag either pin to fine-tune, then tap Find Best Bridge Location.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted
            )
        }
    }
}

@Composable
internal fun BridgeObstructionsEmptyPrompt(
    onSwitchToResults: () -> Unit
) {
    val palette = LocalTacticalPalette.current
    Surface(
        color = palette.level1CardSurface,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(palette.cardBorderWidth, palette.cardBorder, RoundedCornerShape(12.dp))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = stringResource(R.string.bridge_obstructions_empty_title),
                style = MaterialTheme.typography.titleSmall,
                color = palette.textPrimary
            )
            Text(
                text = stringResource(R.string.bridge_obstructions_empty_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted
            )
            OutlinedButton(
                onClick = onSwitchToResults,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text(
                    text = stringResource(R.string.bridge_tab_results),
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}

@Composable
internal fun BridgeSiteConstraintsCard(
    uiState: BridgeUiState,
    onLandOnlyChange: (Boolean) -> Unit,
    onMinRelayElevationChange: (Float) -> Unit,
    onMaxRoadDistanceChange: (Float) -> Unit,
    onExcludeRadiusChange: (Float) -> Unit,
    onExcludeCenterChange: (Double?, Double?) -> Unit
) {
    val palette = LocalTacticalPalette.current
    Surface(
        color = palette.level1CardSurface,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(palette.cardBorderWidth, palette.cardBorder, RoundedCornerShape(12.dp))
            .testTag("bridge_site_constraints_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Relay site constraints",
                style = MaterialTheme.typography.titleSmall,
                color = palette.textPrimary,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Land-only keeps relays off Lake Erie and other water. Rank is still the weaker of the two hop margins.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Land only", style = MaterialTheme.typography.labelMedium, color = palette.textPrimary)
                Switch(
                    checked = uiState.landOnlySites,
                    onCheckedChange = onLandOnlyChange,
                    modifier = Modifier.testTag("bridge_land_only_switch")
                )
            }
            Text(
                text = if (uiState.minRelayElevationMeters > 0.5f) {
                    String.format(Locale.US, "Min elevation %.0f m", uiState.minRelayElevationMeters)
                } else {
                    "Min elevation off"
                },
                style = MaterialTheme.typography.labelMedium,
                color = palette.textSecondary
            )
            Slider(
                value = uiState.minRelayElevationMeters,
                onValueChange = onMinRelayElevationChange,
                valueRange = 0f..400f,
                modifier = Modifier.testTag("bridge_min_elevation_slider")
            )
            Text(
                text = if (uiState.maxDistanceFromRoadKm > 0.05f) {
                    String.format(Locale.US, "Max road distance %.1f km", uiState.maxDistanceFromRoadKm)
                } else {
                    "Road distance off (needs OSM when online)"
                },
                style = MaterialTheme.typography.labelMedium,
                color = palette.textSecondary
            )
            Slider(
                value = uiState.maxDistanceFromRoadKm,
                onValueChange = onMaxRoadDistanceChange,
                valueRange = 0f..8f,
                modifier = Modifier.testTag("bridge_max_road_slider")
            )
            Text(
                text = if (uiState.excludeRadiusKm > 0.05f) {
                    String.format(Locale.US, "Exclude radius %.1f km", uiState.excludeRadiusKm)
                } else {
                    "Exclude area off"
                },
                style = MaterialTheme.typography.labelMedium,
                color = palette.textSecondary
            )
            Slider(
                value = uiState.excludeRadiusKm,
                onValueChange = onExcludeRadiusChange,
                valueRange = 0f..5f,
                modifier = Modifier.testTag("bridge_exclude_radius_slider")
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onExcludeCenterChange(uiState.txLat, uiState.txLon) },
                    enabled = uiState.txLat != null && uiState.txLon != null,
                    modifier = Modifier.testTag("bridge_exclude_tx_button")
                ) { Text("Exclude near TX") }
                OutlinedButton(
                    onClick = { onExcludeCenterChange(uiState.rxLat, uiState.rxLon) },
                    enabled = uiState.rxLat != null && uiState.rxLon != null,
                    modifier = Modifier.testTag("bridge_exclude_rx_button")
                ) { Text("Exclude near RX") }
            }
        }
    }
}
