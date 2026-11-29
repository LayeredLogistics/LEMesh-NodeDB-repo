package us.lemesh.nodedb.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.meshtastic.proto.Config
import org.osmdroid.views.MapView
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.ActiveStudySessionState
import us.lemesh.nodedb.data.BleSyncUiState
import us.lemesh.nodedb.data.BridgeObstructionItem
import us.lemesh.nodedb.data.BridgeProfileMode
import us.lemesh.nodedb.data.BridgeProfileSample
import us.lemesh.nodedb.data.FadeMarginPreset
import us.lemesh.nodedb.data.GeoJsonReportExporter
import us.lemesh.nodedb.data.LayerRenderMode
import us.lemesh.nodedb.data.LidarViewshedEngine
import us.lemesh.nodedb.data.LiveSyncStatus
import us.lemesh.nodedb.data.LiveSyncTransport
import us.lemesh.nodedb.data.MapExportEngine
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.MeshUnreadBadgeState
import us.lemesh.nodedb.data.NodeMultiSampleAverages
import us.lemesh.nodedb.data.NodeTemplateEntity
import us.lemesh.nodedb.data.OfflineDemPreset
import us.lemesh.nodedb.data.OfflineDemUiState
import us.lemesh.nodedb.data.RelayCandidate
import us.lemesh.nodedb.data.RemoteAdminUiState
import us.lemesh.nodedb.data.TelemetryPollType
import us.lemesh.nodedb.data.TelemetryPollUiState
import us.lemesh.nodedb.data.ViewshedPointStatus
import us.lemesh.nodedb.ui.state.MapViewportState
import us.lemesh.nodedb.ui.state.OverlayContinuityMode
import us.lemesh.nodedb.ui.state.ViewshedRangePreset
import us.lemesh.nodedb.ui.state.WorkspaceMode
import us.lemesh.nodedb.ui.theme.AlertErrorRed
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.HorizonDimens
import us.lemesh.nodedb.ui.theme.HorizonShapes
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.NodeDirectGreen
import us.lemesh.nodedb.ui.theme.NodeMultiHopSky
import us.lemesh.nodedb.ui.theme.TacticalCanvas
import us.lemesh.nodedb.ui.theme.TextPrimary
import us.lemesh.nodedb.ui.theme.TextSecondary
import us.lemesh.nodedb.ui.theme.formatMetricAnnotatedString
import us.lemesh.nodedb.ui.theme.tnum
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun WorkspaceTopFloatingOverlay(
    activeMode: WorkspaceMode,
    meshState: NodeMapUiState,
    viewshedState: ViewshedUiState,
    bridgeState: BridgeUiState,
    lidarState: LidarStreetUiState = LidarStreetUiState(),
    viewshedRangePreset: ViewshedRangePreset = ViewshedRangePreset.DEM_10KM,
    onSelectViewshedRangePreset: (ViewshedRangePreset) -> Unit = {},
    activeFilterCount: Int,
    layersBadgeCount: Int,
    hasFilteredSubset: Boolean,
    selectedBridgeObstruction: BridgeObstructionItem?,
    activeBridgeCandidateRank: Int?,
    onSearchQueryChange: (String) -> Unit,
    onOpenFilters: () -> Unit,
    onOpenLayers: () -> Unit,
    onLoadJsonClick: () -> Unit,
    onToggleAddNodeMode: () -> Unit,
    onResetAllFilters: () -> Unit,
    onCancelAggregateCompute: () -> Unit,
    onDismissMeshError: () -> Unit,
    onDismissAggregateError: () -> Unit,
    onToggleViewshedPlacementMode: (PinPlacementMode) -> Unit = {},
    onDisarmViewshedPlacementMode: () -> Unit = {},
    onSwapViewshedTxRx: () -> Unit,
    onClearViewshedPins: () -> Unit = {},
    onDismissViewshedError: () -> Unit,
    onToggleBridgePlacementMode: (PinPlacementMode) -> Unit = {},
    onDisarmBridgePlacementMode: () -> Unit = {},
    onSwapBridgeTxRx: () -> Unit,
    onClearBridgePins: () -> Unit = {},
    onDismissBridgeError: () -> Unit,
    onDismissBridgeObstructionCallout: () -> Unit,
    onToggleLidarPlacementMode: (PinPlacementMode) -> Unit = {},
    onDisarmLidarPlacementMode: () -> Unit = {},
    onClearLidarPins: () -> Unit = {},
    onDismissLidarError: () -> Unit = {},
    offlineDemState: OfflineDemUiState = OfflineDemUiState(),
    onOpenOfflineMaps: (() -> Unit)? = null,
    liveSyncStatus: LiveSyncStatus = LiveSyncStatus.OFFLINE,
    liveSyncTransport: LiveSyncTransport = LiveSyncTransport.MQTT,
    bleSyncState: BleSyncUiState = BleSyncUiState(),
    onOpenLiveSync: (() -> Unit)? = null,
    onRetryBleNow: (() -> Unit)? = null,
    onToggleQuickBaseLayer: (() -> Unit)? = null,
    totalNodeCount: Int = 0,
    isContextMenuExpanded: Boolean = false,
    hasSelectedContext: Boolean = false,
    onToggleContextMenu: (() -> Unit)? = null,
    contextMenuContent: (@Composable () -> Unit)? = null,
    commsUnreadBadge: MeshUnreadBadgeState = MeshUnreadBadgeState(),
    onOpenComms: (() -> Unit)? = null,
    onOpenNodeDirectory: (() -> Unit)? = null,
    activeStudySession: ActiveStudySessionState = ActiveStudySessionState(),
    onEditStudyTx: (() -> Unit)? = null,
    onEditStudyRx: (() -> Unit)? = null,
    isWideScreen: Boolean = false,
    initialTopCardExpanded: Boolean = false,
    modifier: Modifier = Modifier
) {
    var isTopCardExpanded by rememberSaveable { mutableStateOf(initialTopCardExpanded) }
    val palette = LocalTacticalPalette.current
    val viewshedEnabledLayersCount = viewshedState.savedLayers.count { it.isEnabled }
    val headerLayersCount = when (activeMode) {
        WorkspaceMode.MESH, WorkspaceMode.TELEMETRY, WorkspaceMode.TECH -> layersBadgeCount
        WorkspaceMode.VIEWSHED, WorkspaceMode.BRIDGE -> viewshedEnabledLayersCount
    }
    val headerLayersTestTag = when (activeMode) {
        WorkspaceMode.VIEWSHED -> "viewshed_layers_button"
        else -> "chip_saved_layers"
    }

    val wideInlineSummary = when (activeMode) {
        WorkspaceMode.MESH, WorkspaceMode.TELEMETRY -> when {
            hasFilteredSubset -> "${meshState.filteredMapNodes.size}/${meshState.plottedGpsCount} GPS"
            meshState.selectedNode != null -> "${meshState.selectedNode.displayShortName} • ${meshState.selectedNode.displayLongName}"
            meshState.selfNode != null -> "${meshState.selfNode.displayShortName} • ${meshState.totalCount} nodes"
            meshState.totalCount > 0 -> "${meshState.plottedGpsCount} GPS • ${meshState.totalCount} nodes"
            else -> "No NodeDB loaded"
        }
        WorkspaceMode.TECH -> "Solar Autonomy • Aiming • Spec Card"
        WorkspaceMode.VIEWSHED -> if (viewshedRangePreset.isLidar) {
            val elevStr = lidarState.groundElevationMeters?.let { String.format(Locale.US, "%.0fm", it) }
            if (lidarState.hasTxSet) {
                val base = "${viewshedRangePreset.shortLabel} • ${lidarState.siteLabel}"
                if (elevStr != null) "$base • $elevStr" else base
            } else {
                "${viewshedRangePreset.shortLabel} • Tap Place TX"
            }
        } else {
            val elevStr = viewshedState.groundElevationMeters?.let { String.format(Locale.US, "%.0fm", it) }
            if (viewshedState.hasTxSet) {
                val base = "${viewshedRangePreset.shortLabel} • ${viewshedState.siteLabel}"
                if (elevStr != null) "$base • $elevStr" else base
            } else {
                "${viewshedRangePreset.shortLabel} • Tap Place TX"
            }
        }
        WorkspaceMode.BRIDGE -> {
            val distKm = bridgeState.directDistanceKm
            when {
                distKm != null -> String.format(Locale.US, "%.1f km • %s", distKm, bridgeState.txLabel)
                bridgeState.hasTxSet -> "TX: ${bridgeState.txLabel}"
                else -> "Tap Place TX or Place RX"
            }
        }
    }
    val wideInlineSummaryColor = when (activeMode) {
        WorkspaceMode.MESH, WorkspaceMode.TELEMETRY -> if (hasFilteredSubset) HorizonColors.Cyan else TextSecondary
        WorkspaceMode.TECH -> HorizonColors.Cyan
        WorkspaceMode.VIEWSHED -> if (viewshedRangePreset.isLidar) {
            if (lidarState.hasTxSet) HorizonColors.Amber else TextSecondary
        } else {
            if (viewshedState.hasTxSet) HorizonColors.Amber else TextSecondary
        }
        WorkspaceMode.BRIDGE -> if (bridgeState.areBothEndpointsSet) HorizonColors.Emerald else HorizonColors.Amber
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (isWideScreen) Modifier else Modifier.widthIn(max = 640.dp))
            .padding(
                start = HorizonDimens.ScreenMargin,
                end = HorizonDimens.ScreenMargin,
                top = HorizonDimens.HudGap,
                bottom = 4.dp
            ),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        UnifiedHorizonTopCard(
            expanded = isTopCardExpanded,
            onToggleExpanded = { isTopCardExpanded = !isTopCardExpanded },
            isWideLayout = isWideScreen,
            wideInlineSummary = wideInlineSummary,
            wideInlineSummaryColor = wideInlineSummaryColor,
            savedLayersActiveCount = headerLayersCount,
            layersTestTag = headerLayersTestTag,
            layersIconTintActive = activeMode == WorkspaceMode.VIEWSHED || headerLayersCount > 0,
            onOpenLayers = onOpenLayers,
            isOfflineOnlyMode = offlineDemState.isOfflineOnlyMode,
            isOfflineDownloading = offlineDemState.activeDownload != null,
            onOpenOfflineMaps = onOpenOfflineMaps,
            liveSyncStatus = liveSyncStatus,
            liveSyncTransport = liveSyncTransport,
            bleSyncState = bleSyncState,
            onOpenLiveSync = onOpenLiveSync,
            onRetryBleNow = onRetryBleNow,
            totalNodeCount = totalNodeCount,
            isContextMenuExpanded = isContextMenuExpanded,
            hasSelectedContext = hasSelectedContext,
            onToggleContextMenu = onToggleContextMenu,
            commsUnreadBadge = commsUnreadBadge,
            onOpenComms = if (activeMode == WorkspaceMode.TELEMETRY) null else onOpenComms,
            onOpenNodeDirectory = onOpenNodeDirectory,
            showOfflineInHeader = false,
            persistentSubBar = when (activeMode) {
                WorkspaceMode.VIEWSHED -> {
                    {
                        val isLidarSubMode = viewshedRangePreset.isLidar
                        val studyTxConfig = viewshedState.txSiteConfig ?: activeStudySession.txSiteConfig
                        val studyRxConfig = viewshedState.rxSiteConfig ?: activeStudySession.rxSiteConfig
                        val hasStudyTx = if (isLidarSubMode) lidarState.hasTxSet else viewshedState.hasTxSet
                        val hasStudyRx = if (isLidarSubMode) false else viewshedState.hasRxSet
                        val txFallback = if (hasStudyTx) {
                            if (isLidarSubMode) {
                                val shortTag = lidarState.sourceNode?.displayShortName
                                    ?: lidarState.siteLabel.takeUnless { it == "Unset" }?.take(6)
                                    ?: "TX"
                                "TX: $shortTag \u2022 ${lidarState.txPowerDbm.roundToInt()} dBm \u2022 ${lidarState.txHeightFt.roundToInt()} ft"
                            } else {
                                val shortTag = viewshedState.sourceNode?.displayShortName
                                    ?: viewshedState.siteLabel.takeUnless { it == "Unset" }?.take(6)
                                    ?: "TX"
                                val mastFt = (viewshedState.antennaHeightMeters / 0.3048).roundToInt()
                                "TX: $shortTag \u2022 ${viewshedState.txPowerDbm.roundToInt()} dBm \u2022 $mastFt ft"
                            }
                        } else null
                        val rxFallback = if (hasStudyRx) {
                            val shortTag = viewshedState.rxNode?.displayShortName
                                ?: viewshedState.rxLabel.takeUnless { it == "Unset" }?.take(6)
                                ?: "RX"
                            val mastFt = (viewshedState.rxAntennaHeightMeters / 0.3048).roundToInt()
                            "RX: $shortTag \u2022 ${viewshedState.rxPowerDbm.roundToInt()} dBm \u2022 $mastFt ft"
                        } else null
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = HorizonDimens.TopSubBarHeight),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    if (isLidarSubMode) {
                                        PinPlacementControlCluster(
                                            placementMode = lidarState.placementMode,
                                            hasTxSet = lidarState.hasTxSet,
                                            hasRxSet = false,
                                            testTagPrefix = "lidar",
                                            showRxControls = false,
                                            txSiteConfig = lidarState.txSiteConfig ?: studyTxConfig,
                                            txSummaryFallback = txFallback,
                                            isTxLocked = lidarState.sourceNode?.isConfigLocked == true || viewshedState.txConfigLocked,
                                            onTogglePlaceTx = { onToggleLidarPlacementMode(PinPlacementMode.PLACE_TX) },
                                            onClearPins = onClearLidarPins
                                        )
                                    } else {
                                        PinPlacementControlCluster(
                                            placementMode = viewshedState.placementMode,
                                            hasTxSet = viewshedState.hasTxSet,
                                            hasRxSet = viewshedState.hasRxSet,
                                            testTagPrefix = "viewshed",
                                            txSiteConfig = studyTxConfig,
                                            rxSiteConfig = studyRxConfig,
                                            txSummaryFallback = txFallback,
                                            rxSummaryFallback = rxFallback,
                                            isTxLocked = viewshedState.txConfigLocked,
                                            isRxLocked = viewshedState.rxConfigLocked,
                                            onTogglePlaceTx = { onToggleViewshedPlacementMode(PinPlacementMode.PLACE_TX) },
                                            onTogglePlaceRx = { onToggleViewshedPlacementMode(PinPlacementMode.PLACE_RX) },
                                            onSwapTxRx = onSwapViewshedTxRx,
                                            onClearPins = onClearViewshedPins
                                        )
                                    }
                                }
                                HeaderSavedLayersButton(
                                    savedLayersActiveCount = viewshedEnabledLayersCount,
                                    layersTestTag = "viewshed_layers_button",
                                    layersIconTintActive = true,
                                    onOpenLayers = onOpenLayers
                                )
                                if (onOpenOfflineMaps != null) {
                                    HeaderOfflineDemButton(
                                        isOfflineOnlyMode = offlineDemState.isOfflineOnlyMode,
                                        isOfflineDownloading = offlineDemState.activeDownload != null,
                                        onOpenOfflineMaps = onOpenOfflineMaps
                                    )
                                }
                            }
                            SyncedStudyHeaderBadgeStrip(
                                hasTxSet = hasStudyTx,
                                hasRxSet = hasStudyRx,
                                showRxControls = !isLidarSubMode,
                                isViewshedStale = !isLidarSubMode && viewshedState.isCoverageStale,
                                onEditTx = onEditStudyTx,
                                onEditRx = if (isLidarSubMode) null else onEditStudyRx
                            )
                        }
                    }
                }
                WorkspaceMode.BRIDGE -> {
                    {
                        val studyTxConfig = bridgeState.txSiteConfig ?: activeStudySession.txSiteConfig
                        val studyRxConfig = bridgeState.rxSiteConfig ?: activeStudySession.rxSiteConfig
                        val txFallback = if (bridgeState.hasTxSet) {
                            val shortTag = bridgeState.txNode?.displayShortName
                                ?: bridgeState.txLabel.takeUnless { it == "Unset" }?.take(6)
                                ?: "TX"
                            val mastFt = (bridgeState.txAntennaHeightMeters / 0.3048).roundToInt()
                            "TX: $shortTag \u2022 ${bridgeState.txPowerDbm.roundToInt()} dBm \u2022 $mastFt ft"
                        } else null
                        val rxFallback = if (bridgeState.hasRxSet) {
                            val shortTag = bridgeState.rxNode?.displayShortName
                                ?: bridgeState.rxLabel.takeUnless { it == "Unset" }?.take(6)
                                ?: "RX"
                            val mastFt = (bridgeState.rxAntennaHeightMeters / 0.3048).roundToInt()
                            "RX: $shortTag \u2022 ${bridgeState.rxPowerDbm.roundToInt()} dBm \u2022 $mastFt ft"
                        } else null
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = HorizonDimens.TopSubBarHeight),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    PinPlacementControlCluster(
                                        placementMode = bridgeState.placementMode,
                                        hasTxSet = bridgeState.hasTxSet,
                                        hasRxSet = bridgeState.hasRxSet,
                                        testTagPrefix = "bridge",
                                        txSiteConfig = studyTxConfig,
                                        rxSiteConfig = studyRxConfig,
                                        txSummaryFallback = txFallback,
                                        rxSummaryFallback = rxFallback,
                                        isTxLocked = bridgeState.txConfigLocked,
                                        isRxLocked = bridgeState.rxConfigLocked,
                                        onTogglePlaceTx = { onToggleBridgePlacementMode(PinPlacementMode.PLACE_TX) },
                                        onTogglePlaceRx = { onToggleBridgePlacementMode(PinPlacementMode.PLACE_RX) },
                                        onSwapTxRx = onSwapBridgeTxRx,
                                        onClearPins = onClearBridgePins
                                    )
                                }
                                HeaderSavedLayersButton(
                                    savedLayersActiveCount = viewshedEnabledLayersCount,
                                    layersTestTag = "chip_saved_layers",
                                    layersIconTintActive = viewshedEnabledLayersCount > 0,
                                    onOpenLayers = onOpenLayers
                                )
                                if (onOpenOfflineMaps != null) {
                                    HeaderOfflineDemButton(
                                        isOfflineOnlyMode = offlineDemState.isOfflineOnlyMode,
                                        isOfflineDownloading = offlineDemState.activeDownload != null,
                                        onOpenOfflineMaps = onOpenOfflineMaps
                                    )
                                }
                            }
                            SyncedStudyHeaderBadgeStrip(
                                hasTxSet = bridgeState.hasTxSet,
                                hasRxSet = bridgeState.hasRxSet,
                                showRxControls = true,
                                isViewshedStale = false,
                                onEditTx = onEditStudyTx,
                                onEditRx = onEditStudyRx
                            )
                        }
                    }
                }
                else -> null
            }
        ) {
            when (activeMode) {
                WorkspaceMode.MESH, WorkspaceMode.TELEMETRY, WorkspaceMode.TECH -> {
                    UnifiedMeshTopCardBody(
                        searchQuery = meshState.searchQuery,
                        activeFilterCount = activeFilterCount,
                        onSearchQueryChange = onSearchQueryChange,
                        onOpenFilters = onOpenFilters,
                        showStandbyActions = !meshState.hasLoadedFile && !meshState.isLoading,
                        showAddNodeButton = !meshState.isAddNodeMode,
                        onLoadJsonClick = onLoadJsonClick,
                        onToggleAddNodeMode = onToggleAddNodeMode,
                        hasFilteredSubset = hasFilteredSubset,
                        filteredCount = meshState.filteredMapNodes.size,
                        plottedGpsCount = meshState.plottedGpsCount,
                        onResetFilters = onResetAllFilters,
                        showFiltersButton = true,
                        savedLayersActiveCount = layersBadgeCount,
                        onOpenLayers = onOpenLayers,
                        isOfflineOnlyMode = offlineDemState.isOfflineOnlyMode,
                        isOfflineDownloading = offlineDemState.activeDownload != null,
                        onOpenOfflineMaps = onOpenOfflineMaps
                    )
                }

                WorkspaceMode.VIEWSHED -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ViewshedRangePresetStrip(
                            selectedPreset = viewshedRangePreset,
                            onSelectPreset = onSelectViewshedRangePreset
                        )

                        if (viewshedRangePreset.isLidar) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                LidarSourceBadge(
                                    source = lidarState.activeDataSource,
                                    label = lidarState.activeShortSourceLabel,
                                    accentColor = lidarDataSourceColor(lidarState.activeDataSource),
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }

                            val elevStr = lidarState.groundElevationMeters?.let {
                                String.format(Locale.US, "%.1fm ASL", it)
                            } ?: if (lidarState.isGroundElevLoading) "LiDAR…" else "Elev N/A"
                            val coordLine = if (lidarState.hasTxSet) {
                                String.format(
                                    Locale.US,
                                    "TX %.5f, %.5f • %s • TX %dft • RX %dft",
                                    lidarState.txLat,
                                    lidarState.txLon,
                                    elevStr,
                                    lidarState.txHeightFt.roundToInt(),
                                    lidarState.rxHeightFt.roundToInt()
                                )
                            } else {
                                "Unplaced • Tap Place TX to begin survey • RX ${lidarState.rxHeightFt.roundToInt()}ft AGL"
                            }
                            val modem = lidarState.sourceNode?.modemPreset ?: "SX1262 LongFast"
                            Text(
                                text = formatMetricAnnotatedString(
                                    text = "$coordLine • $modem • ${lidarState.frequencyText} MHz • ${lidarState.txPowerDbm.roundToInt()} dBm • ${lidarState.activeSourceLabel}",
                                    unitColor = palette.textUnitSuffix
                                ),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                style = MaterialTheme.typography.labelSmall.tnum(),
                                color = palette.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("wide_lidar_expanded_details")
                            )
                        } else {
                            SiteCoordinatesStrip(uiState = viewshedState)
                            val txCoords = if (viewshedState.txLat != null && viewshedState.txLon != null) {
                                val elev = viewshedState.groundElevationMeters?.let { String.format(Locale.US, "%.0fm ASL", it) } ?: "Elev N/A"
                                String.format(Locale.US, "TX %.5f, %.5f (%s)", viewshedState.txLat, viewshedState.txLon, elev)
                            } else {
                                "TX coordinates unset"
                            }
                            val rxCoords = if (viewshedState.rxLat != null && viewshedState.rxLon != null) {
                                val rxElev = viewshedState.rxGroundElevationMeters?.let { String.format(Locale.US, "%.0fm ASL", it) } ?: "Elev N/A"
                                String.format(Locale.US, "RX %.5f, %.5f (%s)", viewshedState.rxLat, viewshedState.rxLon, rxElev)
                            } else {
                                "RX probe unset"
                            }
                            val modem = viewshedState.sourceNode?.modemPreset ?: "LoRa LongFast"
                            Text(
                                text = formatMetricAnnotatedString(
                                    text = "$txCoords • $rxCoords • $modem • ${viewshedState.frequencyText} MHz • ${viewshedState.txPowerDbm.roundToInt()} dBm • ${viewshedState.antennaGainDbi} dBi",
                                    unitColor = palette.textUnitSuffix
                                ),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                style = MaterialTheme.typography.labelSmall.tnum(),
                                color = palette.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("wide_viewshed_expanded_details")
                            )
                        }
                    }
                }

                WorkspaceMode.BRIDGE -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        BridgeStatusLine(uiState = bridgeState)
                        val txCoords = if (bridgeState.txLat != null && bridgeState.txLon != null) {
                            val txElev = bridgeState.txGroundElevationMeters?.let { String.format(Locale.US, "%.0fm", it) } ?: "—"
                            String.format(Locale.US, "TX %.5f, %.5f (%s)", bridgeState.txLat, bridgeState.txLon, txElev)
                        } else "TX unset"
                        val rxCoords = if (bridgeState.rxLat != null && bridgeState.rxLon != null) {
                            val rxElev = bridgeState.rxGroundElevationMeters?.let { String.format(Locale.US, "%.0fm", it) } ?: "—"
                            String.format(Locale.US, "RX %.5f, %.5f (%s)", bridgeState.rxLat, bridgeState.rxLon, rxElev)
                        } else "RX unset"
                        val modem = bridgeState.txNode?.modemPreset ?: bridgeState.rxNode?.modemPreset ?: "LoRa LongFast"
                        Text(
                            text = formatMetricAnnotatedString(
                                text = "$txCoords • $rxCoords • $modem • ${bridgeState.frequencyText} MHz • TX ${bridgeState.txPowerDbm.roundToInt()} dBm • Relay ${bridgeState.relayAntennaHeightMeters.roundToInt()}m",
                                unitColor = palette.textUnitSuffix
                            ),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            style = MaterialTheme.typography.labelSmall.tnum(),
                            color = palette.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("wide_bridge_expanded_details")
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = isContextMenuExpanded && contextMenuContent != null,
            enter = fadeIn() + expandVertically(expandFrom = Alignment.Top),
            exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Top),
            modifier = Modifier.fillMaxWidth()
        ) {
            contextMenuContent?.invoke()
        }

        when (activeMode) {
            WorkspaceMode.MESH -> {
                ArmedPlacementPromptBanner(
                    placementMode = viewshedState.placementMode,
                    onCancel = onDisarmViewshedPlacementMode
                )
            }
            WorkspaceMode.VIEWSHED -> {
                if (viewshedRangePreset.isLidar) {
                    ArmedPlacementPromptBanner(
                        placementMode = lidarState.placementMode,
                        onCancel = onDisarmLidarPlacementMode
                    )
                } else {
                    ArmedPlacementPromptBanner(
                        placementMode = viewshedState.placementMode,
                        onCancel = onDisarmViewshedPlacementMode
                    )
                }
            }
            WorkspaceMode.BRIDGE -> {
                ArmedPlacementPromptBanner(
                    placementMode = bridgeState.placementMode,
                    onCancel = onDisarmBridgePlacementMode
                )
            }
            WorkspaceMode.TELEMETRY, WorkspaceMode.TECH -> Unit
        }

        when (activeMode) {
            WorkspaceMode.MESH, WorkspaceMode.TELEMETRY, WorkspaceMode.TECH -> {
                AnimatedVisibility(visible = meshState.isAggregateCoverageLoading) {
                    Surface(
                        color = palette.level3FloatingHud,
                        shape = HorizonShapes.CardShape,
                        border = BorderStroke(palette.hudBorderWidth, HorizonColors.Emerald.copy(alpha = 0.6f)),
                        modifier = Modifier.testTag("aggregate_progress_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(Modifier.size(15.dp), color = HorizonColors.Emerald, strokeWidth = 2.dp)
                            Text(
                                text = "${stringResource(R.string.aggregate_coverage_computing)} ${meshState.aggregateCoverageProgressDone}/${meshState.aggregateCoverageProgressTotal}",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                style = MaterialTheme.typography.labelSmall.tnum(),
                                color = palette.textPrimary
                            )
                            TextButton(
                                onClick = onCancelAggregateCompute,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("aggregate_progress_cancel_button")
                            ) {
                                Text(stringResource(R.string.action_cancel), style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = meshState.isSightlinesSolving) {
                    Surface(
                        color = palette.level3FloatingHud,
                        shape = HorizonShapes.CardShape,
                        border = BorderStroke(palette.hudBorderWidth, HorizonColors.Cyan.copy(alpha = 0.6f)),
                        modifier = Modifier.testTag("fresnel_sightlines_progress_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(Modifier.size(14.dp), color = HorizonColors.Cyan, strokeWidth = 2.dp)
                            Text(
                                text = stringResource(R.string.fresnel_sightlines_solving, meshState.sightlinesSolvedCount, meshState.sightlinesTotalCount),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                style = MaterialTheme.typography.labelSmall.tnum(),
                                color = palette.textPrimary
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = meshState.errorMessage != null) {
                    ErrorBanner(message = meshState.errorMessage.orEmpty(), onDismiss = onDismissMeshError)
                }
                AnimatedVisibility(visible = meshState.aggregateCoverageError != null) {
                    ErrorBanner(
                        message = meshState.aggregateCoverageError.orEmpty(),
                        onDismiss = onDismissAggregateError,
                        actionLabel = if (meshState.isAggregateOfflineTileMissing) {
                            stringResource(R.string.offline_missing_cta)
                        } else null,
                        onActionClick = onOpenOfflineMaps
                    )
                }
            }

            WorkspaceMode.VIEWSHED -> {
                if (viewshedRangePreset.isLidar) {
                    AnimatedVisibility(visible = lidarState.errorMessage != null) {
                        RfFloatingErrorBanner(
                            message = lidarState.errorMessage.orEmpty(),
                            onDismiss = onDismissLidarError
                        )
                    }
                } else {
                    AnimatedVisibility(visible = viewshedState.errorMessage != null) {
                        RfFloatingErrorBanner(
                            message = viewshedState.errorMessage.orEmpty(),
                            onDismiss = onDismissViewshedError,
                            actionLabel = if (viewshedState.isOfflineTileMissingError) {
                                stringResource(R.string.offline_missing_cta)
                            } else null,
                            onActionClick = onOpenOfflineMaps
                        )
                    }
                }
            }

            WorkspaceMode.BRIDGE -> {
                AnimatedVisibility(visible = bridgeState.errorMessage != null) {
                    RfFloatingErrorBanner(
                        message = bridgeState.errorMessage.orEmpty(),
                        onDismiss = onDismissBridgeError,
                        actionLabel = if (bridgeState.isOfflineTileMissingError) {
                            stringResource(R.string.offline_missing_cta)
                        } else null,
                        onActionClick = onOpenOfflineMaps
                    )
                }
                AnimatedVisibility(visible = selectedBridgeObstruction != null) {
                    selectedBridgeObstruction?.let { obs ->
                        BridgeSelectedObstructionCallout(
                            item = obs,
                            relayRank = activeBridgeCandidateRank,
                            onDismiss = onDismissBridgeObstructionCallout
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ViewshedRangePresetStrip(
    selectedPreset: ViewshedRangePreset,
    onSelectPreset: (ViewshedRangePreset) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ViewshedRangePreset.entries.forEach { preset ->
            val selected = preset == selectedPreset
            val tag = when (preset) {
                ViewshedRangePreset.LIDAR_500M -> "viewshed_preset_lidar_500m"
                ViewshedRangePreset.LIDAR_2KM -> "viewshed_preset_lidar_2km"
                ViewshedRangePreset.DEM_10KM -> "viewshed_preset_dem_10km"
                ViewshedRangePreset.DEM_30KM -> "viewshed_preset_dem_30km"
            }
            Surface(
                onClick = { onSelectPreset(preset) },
                shape = HorizonShapes.ControlShape,
                color = if (selected) HorizonColors.Cyan.copy(alpha = 0.18f) else palette.level2MetricWell,
                border = BorderStroke(
                    1.dp,
                    if (selected) HorizonColors.Cyan else palette.wellBorder
                ),
                modifier = Modifier
                    .heightIn(min = 36.dp)
                    .testTag(tag)
            ) {
                Text(
                    text = preset.label,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    style = MaterialTheme.typography.labelMedium.tnum(),
                    color = if (selected) HorizonColors.Cyan else palette.textSecondary,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                )
            }
        }
    }
}

@Composable
internal fun CompactViewshedBottomDrawer(
    uiState: ViewshedUiState,
    plottedNodes: List<MeshNode>,
    controlsExpanded: Boolean,
    onToggleExpanded: () -> Unit,
    onSelectTxNode: (MeshNode) -> Unit,
    onSelectRxNode: (MeshNode) -> Unit,
    onAntennaHeightChange: (Float) -> Unit,
    onRxAntennaHeightChange: (Float) -> Unit,
    onRadiusKmChange: (Int) -> Unit,
    onFrequencyChange: (String) -> Unit,
    onTxPowerChange: (Float) -> Unit,
    onAntennaGainChange: (Float) -> Unit,
    onSensitivityChange: (Float) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onCalculateCoverage: () -> Unit,
    onOpenSaveLayerDialog: () -> Unit,
    onTogglePinSnapshot: () -> Unit,
    onToggleShowSnapshotOnMap: () -> Unit,
    onSendToBridge: () -> Unit,
    onApplyMastFix: (Float, Float) -> Unit,
    onInspectObstructedNode: (MeshNode) -> Unit,
    onDismissError: () -> Unit,
    onSelectFadeMarginPreset: ((FadeMarginPreset) -> Unit)? = null,
    showCardChrome: Boolean = true,
    onRxPowerChange: (Float) -> Unit = {},
    onRxAntennaGainChange: (Float) -> Unit = {},
    onRxSensitivityChange: (Float) -> Unit = {},
    maxDrawerHeight: Dp = 420.dp,
    onToggleTxConfigLock: (() -> Unit)? = null,
    onToggleRxConfigLock: (() -> Unit)? = null,
    onToggleTxFollowMe: (() -> Unit)? = null,
    onToggleRxFollowMe: (() -> Unit)? = null,
    onToggleRibbonPreview: (() -> Unit)? = null,
    onPlaceTxClick: (() -> Unit)? = null,
    onPlaceRxClick: (() -> Unit)? = null,
    connectedRfProfile: us.lemesh.nodedb.data.ConnectedRadioRfProfile = us.lemesh.nodedb.data.ConnectedRadioRfProfile.DEFAULT
) {
    val drawerScrollState = rememberScrollState()
    var rxLinkCardOffsetY by remember { mutableIntStateOf(0) }
    val coroutineScope = rememberCoroutineScope()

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
            ViewshedDrawerHeader(
                uiState = uiState,
                controlsExpanded = controlsExpanded,
                onCalculateCoverage = onCalculateCoverage,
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
                        .verticalScroll(drawerScrollState, enabled = draggingSliders.isEmpty())
                        .padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ViewshedControlsContent(
                        uiState = uiState,
                        plottedNodes = plottedNodes,
                        onSelectTxNode = onSelectTxNode,
                        onSelectRxNode = onSelectRxNode,
                        onAntennaHeightChange = onAntennaHeightChange,
                        onRxAntennaHeightChange = onRxAntennaHeightChange,
                        onRadiusKmChange = onRadiusKmChange,
                        onFrequencyChange = onFrequencyChange,
                        onTxPowerChange = onTxPowerChange,
                        onAntennaGainChange = onAntennaGainChange,
                        onSensitivityChange = onSensitivityChange,
                        onRxPowerChange = onRxPowerChange,
                        onRxAntennaGainChange = onRxAntennaGainChange,
                        onRxSensitivityChange = onRxSensitivityChange,
                        onOpacityChange = onOpacityChange,
                        onCalculateCoverage = onCalculateCoverage,
                        onOpenSaveLayerDialog = onOpenSaveLayerDialog,
                        onTogglePinSnapshot = onTogglePinSnapshot,
                        onToggleShowSnapshotOnMap = onToggleShowSnapshotOnMap,
                        onSendToBridge = onSendToBridge,
                        onDismissError = onDismissError,
                        onSelectFadeMarginPreset = onSelectFadeMarginPreset,
                        onToggleTxConfigLock = onToggleTxConfigLock,
                        onToggleRxConfigLock = onToggleRxConfigLock,
                        onToggleTxFollowMe = onToggleTxFollowMe,
                        onToggleRxFollowMe = onToggleRxFollowMe,
                        onToggleRibbonPreview = onToggleRibbonPreview,
                        onPlaceTxClick = onPlaceTxClick,
                        onPlaceRxClick = onPlaceRxClick,
                        connectedRfProfile = connectedRfProfile,
                        onSliderDragChange = { key, isDragging ->
                            draggingSliders = updateDraggingSliders(draggingSliders, key, isDragging)
                        }
                    )
                    if (uiState.areBothEndpointsSet) {
                        RxLinkCheckCard(
                            rxLink = uiState.rxLinkResult,
                            rxLabel = uiState.rxLabel,
                            isRxLinkLoading = uiState.isRxLinkLoading,
                            isRefreshingCoverage = uiState.isCalculating,
                            txHeightMeters = uiState.antennaHeightMeters,
                            rxHeightMeters = uiState.rxAntennaHeightMeters,
                            onAcceptMastFix = { option ->
                                onApplyMastFix(
                                    option.targetTxHeightMeters.toFloat(),
                                    option.targetRxHeightMeters.toFloat()
                                )
                            },
                            onSendToBridge = onSendToBridge,
                            modifier = Modifier.onGloballyPositioned { coords ->
                                rxLinkCardOffsetY = coords.positionInParent().y.roundToInt()
                            }
                        )
                    }
                    uiState.currentResult?.let { result ->
                        ViewshedScorecardSection(
                            result = result,
                            pinnedSnapshot = uiState.pinnedSnapshot,
                            onInspectObstructedNode = { obstructed ->
                                onInspectObstructedNode(obstructed.node)
                                coroutineScope.launch { drawerScrollState.animateScrollTo(rxLinkCardOffsetY) }
                            }
                        )
                    }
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
internal fun CompactBridgeBottomDrawer(
    uiState: BridgeUiState,
    plottedNodes: List<MeshNode>,
    obstructions: List<BridgeObstructionItem>,
    controlsExpanded: Boolean,
    onToggleExpanded: () -> Unit,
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
    onSelectCandidate: (Int) -> Unit,
    onSelectDrawerTab: (BridgeDrawerTab) -> Unit,
    onSelectObstruction: (String?) -> Unit,
    onSelectProfileMode: (BridgeProfileMode) -> Unit,
    onScrubProfileSample: (BridgeProfileSample?) -> Unit,
    onRetryLiveProfile: () -> Unit,
    onDismissError: () -> Unit,
    onOpenOfflineMaps: (() -> Unit)? = null,
    onSelectFadeMarginPreset: ((FadeMarginPreset) -> Unit)? = null,
    onAlignCandidate: ((RelayCandidate) -> Unit)? = null,
    showCardChrome: Boolean = true,
    maxDrawerHeight: Dp = 420.dp,
    onToggleTxConfigLock: (() -> Unit)? = null,
    onToggleRxConfigLock: (() -> Unit)? = null,
    onToggleTxFollowMe: (() -> Unit)? = null,
    onToggleRxFollowMe: (() -> Unit)? = null,
    onToggleRibbonPreview: (() -> Unit)? = null,
    onToggleFixSelection: (String) -> Unit = {},
    onApplySingleFix: (String) -> Unit = {},
    onApplySelectedFixes: () -> Unit = {},
    onPlaceTxClick: (() -> Unit)? = null,
    onPlaceRxClick: (() -> Unit)? = null,
    onOpenExport: () -> Unit = {},
    onFocusCandidate: ((Int, RelayCandidate) -> Unit)? = null,
    onSaveCandidateAsNode: ((RelayCandidate) -> Unit)? = null,
    connectedRfProfile: us.lemesh.nodedb.data.ConnectedRadioRfProfile = us.lemesh.nodedb.data.ConnectedRadioRfProfile.DEFAULT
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
            BridgeFinderHeaderCard(
                uiState = uiState,
                controlsExpanded = controlsExpanded,
                onCalculateBridge = {
                    if (!controlsExpanded) onToggleExpanded()
                    onCalculateBridge()
                },
                onOpenExport = onOpenExport,
                onToggleExpanded = onToggleExpanded,
                showExpandToggle = true
            )
            AnimatedVisibility(
                visible = controlsExpanded,
                modifier = Modifier.weight(1f, fill = false)
            ) {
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
                            .weight(1f, fill = false)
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
                                    onSelectFadeMarginPreset = onSelectFadeMarginPreset,
                                    onToggleTxConfigLock = onToggleTxConfigLock,
                                    onToggleRxConfigLock = onToggleRxConfigLock,
                                    onToggleTxFollowMe = onToggleTxFollowMe,
                                    onToggleRxFollowMe = onToggleRxFollowMe,
                                    onToggleRibbonPreview = onToggleRibbonPreview,
                                    onPlaceTxClick = onPlaceTxClick,
                                    onPlaceRxClick = onPlaceRxClick,
                                    connectedRfProfile = connectedRfProfile,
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
                                        onAlignCandidate = onAlignCandidate,
                                        onFocusCandidate = onFocusCandidate,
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
                                val hasProfile = uiState.currentResult != null ||
                                    uiState.liveDirectHop != null ||
                                    uiState.isLiveProfileLoading ||
                                    uiState.liveProfileError != null
                                if (hasProfile) {
                                    BridgeObstructionsSection(
                                        result = uiState.currentResult,
                                        selectedCandidateIndex = uiState.selectedCandidateIndex,
                                        selectedObstructionId = uiState.selectedObstructionId,
                                        txHeightMeters = uiState.txAntennaHeightMeters,
                                        rxHeightMeters = uiState.rxAntennaHeightMeters,
                                        relayHeightMeters = uiState.relayAntennaHeightMeters,
                                        onTxHeightChange = onTxHeightChange,
                                        onRxHeightChange = onRxHeightChange,
                                        onRelayHeightChange = onRelayHeightChange,
                                        onSelectCandidate = onSelectCandidate,
                                        onSelectObstruction = onSelectObstruction,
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
                                        isLiveProfileOfflineMissing = uiState.isLiveProfileOfflineMissingError,
                                        onOpenOfflineMaps = onOpenOfflineMaps,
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
internal fun WorkspaceModalsHost(
    activeMode: WorkspaceMode,
    overlayContinuityMode: OverlayContinuityMode,
    meshState: NodeMapUiState,
    viewshedState: ViewshedUiState,
    bridgeState: BridgeUiState,
    lidarState: LidarStreetUiState = LidarStreetUiState(),
    viewshedRangePreset: ViewshedRangePreset = ViewshedRangePreset.DEM_10KM,
    activeMapView: MapView?,
    showFiltersSheet: Boolean,
    showSavedLayersSheet: Boolean,
    showMapToolsSheet: Boolean,
    showSaveLayerDialog: Boolean,
    showExportDialog: Boolean,
    showNodeInspector: Boolean,
    inspectorFallbackNode: MeshNode? = null,
    inspectedRfNode: MeshNode?,
    onOpenNodeInspector: (MeshNode) -> Unit,
    onDismissNodeInspector: () -> Unit,
    onDismissFilters: () -> Unit,
    onDismissSavedLayers: () -> Unit,
    onOpenSavedLayers: () -> Unit,
    onDismissMapTools: () -> Unit,
    onDismissSaveLayerDialog: () -> Unit,
    onOpenExportDialog: () -> Unit,
    onDismissExportDialog: () -> Unit,
    onDismissRfNodeSheet: () -> Unit,
    onLoadJsonClick: () -> Unit,
    onClearJsonClick: () -> Unit,
    onClearAllWithManualClick: (() -> Unit)?,
    onToggleShowMqtt: () -> Unit,
    onToggleRfSightlines: () -> Unit,
    onToggleFavoritesOnly: () -> Unit,
    onToggleRoleFilter: (String) -> Unit,
    onResetAllFilters: () -> Unit,
    onToggleLosMode: () -> Unit,
    onToggleMeasureMode: () -> Unit,
    onToggleAddNodeMode: () -> Unit,
    onOpenDirectLinksSheet: () -> Unit,
    onCloseDirectLinksSheet: () -> Unit,
    onToggleDirectLinksSort: () -> Unit,
    onMeasureDirectLinkFromSelf: (MeshNode) -> Unit,
    onAnalyzeLosBetweenNodes: (MeshNode, MeshNode) -> Unit,
    onOpenNoGpsSheet: () -> Unit,
    onCloseNoGpsSheet: () -> Unit,
    onNoGpsSearchQueryChange: (String) -> Unit,
    onSelectNode: (MeshNode?) -> Unit,
    onOpenEditNodeEditor: (MeshNode) -> Unit,
    onStartCoordinatePickForEditor: (NodeEditorDraft) -> Unit,
    onDismissNodeEditor: () -> Unit,
    onSaveNodeEditorDraft: (NodeEditorDraft) -> String?,
    onDeleteManualNode: (MeshNode) -> Unit,
    onRevertNodeEdits: (MeshNode) -> Unit,
    onBuildNodeDbBackupJson: (() -> String)?,
    onConfirmPendingImportMerge: () -> Unit,
    onConfirmPendingImportReplace: () -> Unit,
    onDismissPendingImport: () -> Unit,
    onSelectBaseLayer: (MapBaseLayer) -> Unit,
    onFitBounds: () -> Unit,
    onSelectOverlayContinuityMode: (OverlayContinuityMode) -> Unit,
    onToggleAggregateCoverage: () -> Unit,
    onUpdateAggregateRadiusKm: (Int) -> Unit,
    onUpdateAggregateMastMeters: (Double) -> Unit,
    onRefreshAggregateCoverage: () -> Unit,
    onCancelAggregateCoverageCompute: () -> Unit,
    onDismissAggregateCoverageError: () -> Unit,
    onViewshedOpacityChange: (Float) -> Unit,
    onToggleSavedLayerEnabled: (String) -> Unit,
    onToggleSavedLayerRenderMode: (String) -> Unit,
    onDeleteSavedLayer: (String) -> Unit,
    suggestedLayerName: String,
    suggestedLayerTint: Int,
    onSaveLayer: (String, Int, LayerRenderMode) -> Unit,
    onClearCurrentViewshed: () -> Unit,
    onClearAllViewshed: () -> Unit,
    onClearBridgeOverlay: () -> Unit,
    onResetBridgeAll: () -> Unit,
    onAssignViewshedTx: (MeshNode) -> Unit,
    onAssignViewshedRx: (MeshNode) -> Unit,
    onAssignBridgeTx: (MeshNode) -> Unit,
    onAssignBridgeRx: (MeshNode) -> Unit,
    onAssignLidarStreet: ((MeshNode) -> Unit)? = null,
    onClearLidarOverlay: () -> Unit = {},
    onResetLidarPins: () -> Unit = {},
    onInspectFresnelSightline: (MeshNode) -> Unit,
    showOfflineMapsDialog: Boolean = false,
    offlineDemState: OfflineDemUiState = OfflineDemUiState(),
    viewportState: MapViewportState = MapViewportState(),
    onDismissOfflineMaps: () -> Unit = {},
    onToggleOfflineOnly: (Boolean) -> Unit = {},
    onDownloadPreset: (OfflineDemPreset) -> Unit = {},
    onDownloadViewport: (Double, Double, Double, Double) -> Unit = { _, _, _, _ -> },
    onCancelOfflineDownload: () -> Unit = {},
    onClearOfflineCache: () -> Unit = {},
    onAlignNode: ((MeshNode) -> Unit)? = null,
    onOpenTelemetryHistory: ((MeshNode) -> Unit)? = null,
    isBleConnected: Boolean = false,
    pendingTracerouteTargetNum: Int? = null,
    onSendTraceroute: ((MeshNode) -> Unit)? = null,
    onToggleNodeConfigLock: ((MeshNode, Boolean) -> Unit)? = null,
    onToggleNodeFavorite: ((MeshNode, Boolean) -> Unit)? = null,
    onEditInTech: ((MeshNode) -> Unit)? = null,
    onMessageNode: ((MeshNode) -> Unit)? = null,
    onToggleNeighborLinks: (() -> Unit)? = null,
    telemetryPollState: TelemetryPollUiState = TelemetryPollUiState(),
    onPollTelemetryNow: ((MeshNode, TelemetryPollType) -> Unit)? = null,
    onOpenRemoteAdmin: ((MeshNode) -> Unit)? = null,
    onShareOutreachCard: ((MeshNode) -> Unit)? = null,
    nodeMultiSampleAverages: Map<Int, NodeMultiSampleAverages> = emptyMap(),
    tracerouteCooldownSec: Int = 0,
    tracerouteHistoryCount: Int = 0,
    onOpenTracerouteHistory: (() -> Unit)? = null,
    templates: List<NodeTemplateEntity> = emptyList(),
    onSaveTemplate: (NodeTemplateEntity) -> Unit = {},
    onDeleteTemplate: (Long) -> Unit = {},
    onUpdateNodeRfConfig: ((MeshNode, UnifiedNodeConfigValues) -> Unit)? = null,
    remoteAdminState: RemoteAdminUiState = RemoteAdminUiState(),
    onRequestRemoteAdminSync: ((MeshNode) -> Unit)? = null,
    onUpdateRemoteAdminDraft: ((Config.DeviceConfig.Role?, Int?, Int?, Int?, Int?) -> Unit)? = null,
    onApplyRemoteAdminConfig: ((String?) -> Unit)? = null,
    onRebootRemoteAdminNode: ((String?, Int) -> Unit)? = null,
    onOpenRemoteAdminProfilesQr: (() -> Unit)? = null,
    connectedRfProfile: us.lemesh.nodedb.data.ConnectedRadioRfProfile = us.lemesh.nodedb.data.ConnectedRadioRfProfile.DEFAULT
) {
    var showClearConfirmDialog by remember { mutableStateOf(false) }
    var alsoClearManualNodes by remember { mutableStateOf(false) }
    val palette = LocalTacticalPalette.current
    val savedLayersActiveCount = viewshedState.savedLayers.count { it.isEnabled }
    val layersBadgeCount = savedLayersActiveCount + (if (meshState.isAggregateCoverageEnabled) 1 else 0)

    if (showFiltersSheet) {
        NodeMapFiltersSheet(
            uiState = meshState,
            onToggleShowMqtt = onToggleShowMqtt,
            onToggleRfSightlines = onToggleRfSightlines,
            onToggleFavoritesOnly = onToggleFavoritesOnly,
            onToggleLosMode = onToggleLosMode,
            onToggleMeasureMode = onToggleMeasureMode,
            onOpenDirectLinksSheet = onOpenDirectLinksSheet,
            onOpenNoGpsSheet = onOpenNoGpsSheet,
            onLoadJsonClick = onLoadJsonClick,
            onClearJsonClick = {
                alsoClearManualNodes = !meshState.hasLoadedFile && meshState.manualNodeCount > 0
                showClearConfirmDialog = true
            },
            onResetFilters = onResetAllFilters,
            onToggleNeighborLinks = onToggleNeighborLinks,
            onToggleAggregateCoverage = onToggleAggregateCoverage,
            onToggleAddNodeMode = onToggleAddNodeMode,
            onToggleRoleFilter = onToggleRoleFilter,
            onDismiss = onDismissFilters
        )
    }

    if (showSavedLayersSheet) {
        SavedViewshedLayersSheet(
            layers = viewshedState.savedLayers,
            overlayOpacity = viewshedState.overlayOpacity,
            onOpacityChange = onViewshedOpacityChange,
            onToggleEnabled = onToggleSavedLayerEnabled,
            onToggleRenderMode = onToggleSavedLayerRenderMode,
            onDeleteLayer = onDeleteSavedLayer,
            onDismiss = onDismissSavedLayers,
            overlayContinuityMode = overlayContinuityMode,
            onSelectOverlayContinuityMode = onSelectOverlayContinuityMode,
            aggregateConfig = if (activeMode == WorkspaceMode.MESH) {
                AggregateCoverageSheetConfig(
                    isEnabled = meshState.isAggregateCoverageEnabled,
                    radiusKm = meshState.aggregateCoverageRadiusKm,
                    mastHeightMeters = meshState.aggregateCoverageMastMeters,
                    eligibleRfNodeCount = meshState.eligibleAggregateRfNodeCount,
                    isLoading = meshState.isAggregateCoverageLoading,
                    progressDone = meshState.aggregateCoverageProgressDone,
                    progressTotal = meshState.aggregateCoverageProgressTotal,
                    isStale = meshState.isAggregateCoverageStale,
                    errorMessage = meshState.aggregateCoverageError,
                    result = meshState.aggregateCoverageResult,
                    onToggleEnabled = onToggleAggregateCoverage,
                    onRadiusChange = onUpdateAggregateRadiusKm,
                    onMastHeightChange = onUpdateAggregateMastMeters,
                    onRefresh = onRefreshAggregateCoverage,
                    onCancelCompute = onCancelAggregateCoverageCompute,
                    onDismissError = onDismissAggregateCoverageError
                )
            } else null,
            neighborLinksEnabled = meshState.isNeighborLinksEnabled,
            onToggleNeighborLinks = if (activeMode == WorkspaceMode.MESH) onToggleNeighborLinks else null
        )
    }

    if (showMapToolsSheet) {
        when (activeMode) {
            WorkspaceMode.MESH, WorkspaceMode.TELEMETRY, WorkspaceMode.TECH -> {
                val savedSummary = if (viewshedState.savedLayers.isNotEmpty() || meshState.isAggregateCoverageEnabled) {
                    "${stringResource(R.string.filter_saved_layers)} ($layersBadgeCount)"
                } else stringResource(R.string.filter_saved_layers)
                val showRssiLegend = meshState.isAggregateCoverageEnabled ||
                    viewshedState.savedLayers.any { it.isEnabled && it.renderMode == LayerRenderMode.RSSI }
                MapToolsBottomSheet(
                    baseLayer = meshState.baseLayer,
                    legendMode = MapToolsLegendMode.NODE_MAP,
                    sensitivityDbm = meshState.aggregateCoverageResult?.sensitivityDbm ?: -130.0,
                    testTagPrefix = "map",
                    onSelectBaseLayer = onSelectBaseLayer,
                    onExport = onOpenExportDialog,
                    onFitBounds = if (meshState.plottedGpsCount > 0) onFitBounds else null,
                    onLoadJson = onLoadJsonClick,
                    onClearJson = if (meshState.hasDatasetOrCustomNodes) {
                        {
                            alsoClearManualNodes = !meshState.hasLoadedFile && meshState.manualNodeCount > 0
                            showClearConfirmDialog = true
                        }
                    } else null,
                    savedLayersSummary = savedSummary,
                    onOpenSavedLayers = onOpenSavedLayers,
                    showNodeMapRssiLegend = showRssiLegend,
                    onAddNode = onToggleAddNodeMode,
                    onDismiss = onDismissMapTools
                )
            }
            WorkspaceMode.VIEWSHED -> {
                if (viewshedRangePreset.isLidar) {
                    val layersLabel = if (viewshedState.savedLayers.isNotEmpty()) {
                        "${stringResource(R.string.filter_saved_layers)} ($savedLayersActiveCount/${viewshedState.savedLayers.size})"
                    } else stringResource(R.string.filter_saved_layers)
                    MapToolsBottomSheet(
                        baseLayer = meshState.baseLayer,
                        legendMode = MapToolsLegendMode.VIEWSHED,
                        sensitivityDbm = LidarViewshedEngine.SX1262_LONGFAST_SENSITIVITY_DBM,
                        testTagPrefix = "lidar",
                        onSelectBaseLayer = onSelectBaseLayer,
                        onExport = onOpenExportDialog,
                        savedLayersSummary = layersLabel,
                        onOpenSavedLayers = onOpenSavedLayers,
                        hasClearableOverlay = lidarState.currentResult != null && !lidarState.isCalculating,
                        onClearOverlay = onClearLidarOverlay,
                        hasResettablePins = lidarState.hasAnyOverlayOrPins && !lidarState.isCalculating,
                        onResetPins = onResetLidarPins,
                        onDismiss = onDismissMapTools
                    )
                } else {
                    val layersLabel = if (viewshedState.savedLayers.isNotEmpty()) {
                        "${stringResource(R.string.filter_saved_layers)} ($savedLayersActiveCount/${viewshedState.savedLayers.size})"
                    } else stringResource(R.string.filter_saved_layers)
                    MapToolsBottomSheet(
                        baseLayer = meshState.baseLayer,
                        legendMode = MapToolsLegendMode.VIEWSHED,
                        sensitivityDbm = viewshedState.sensitivityDbm.toDouble(),
                        testTagPrefix = "viewshed",
                        onSelectBaseLayer = onSelectBaseLayer,
                        onExport = onOpenExportDialog,
                        savedLayersSummary = layersLabel,
                        onOpenSavedLayers = onOpenSavedLayers,
                        hasClearableOverlay = (viewshedState.currentResult != null || viewshedState.rxLinkResult != null) && !viewshedState.isCalculating,
                        onClearOverlay = onClearCurrentViewshed,
                        hasResettablePins = viewshedState.hasAnyOverlayOrPins && !viewshedState.isCalculating,
                        onResetPins = onClearAllViewshed,
                        onDismiss = onDismissMapTools
                    )
                }
            }
            WorkspaceMode.BRIDGE -> {
                MapToolsBottomSheet(
                    baseLayer = meshState.baseLayer,
                    legendMode = MapToolsLegendMode.BRIDGE,
                    sensitivityDbm = maxOf(
                        bridgeState.txSensitivityDbm,
                        bridgeState.rxSensitivityDbm,
                        bridgeState.relaySensitivityDbm
                    ).toDouble(),
                    testTagPrefix = "bridge",
                    onSelectBaseLayer = onSelectBaseLayer,
                    onExport = onOpenExportDialog,
                    hasClearableOverlay = bridgeState.currentResult != null && !bridgeState.isCalculating,
                    onClearOverlay = onClearBridgeOverlay,
                    hasResettablePins = bridgeState.hasAnyOverlayOrPins && !bridgeState.isCalculating,
                    onResetPins = onResetBridgeAll,
                    onDismiss = onDismissMapTools
                )
            }
        }
    }

    if (showSaveLayerDialog && viewshedState.currentResult != null) {
        SaveViewshedLayerDialog(
            initialName = suggestedLayerName,
            initialTintArgb = suggestedLayerTint,
            onDismiss = onDismissSaveLayerDialog,
            onConfirmSave = { name, tint, mode ->
                onDismissSaveLayerDialog()
                onSaveLayer(name, tint, mode)
            }
        )
    }

    if (meshState.showDirectLinksSheet) {
        DirectRfLinksBottomSheet(
            links = meshState.directRfLinksWithGps,
            selfNode = meshState.selfNode,
            sortDescending = meshState.directLinksSortDescending,
            onToggleSort = onToggleDirectLinksSort,
            onInspectNode = { node ->
                onCloseDirectLinksSheet()
                onOpenNodeInspector(node)
            },
            onMeasureOnMap = onMeasureDirectLinkFromSelf,
            onAnalyzeLos = { target ->
                val self = meshState.selfNode
                if (self != null) onAnalyzeLosBetweenNodes(self, target)
            },
            onDismiss = onCloseDirectLinksSheet
        )
    }

    if (meshState.showNoGpsSheet) {
        NoGpsNodesBottomSheet(
            nodes = meshState.filteredNoGpsNodes,
            searchQuery = meshState.noGpsSearchQuery,
            onSearchQueryChange = onNoGpsSearchQueryChange,
            onNodeClick = { node ->
                onCloseNoGpsSheet()
                onOpenNodeInspector(node)
            },
            onDismiss = onCloseNoGpsSheet
        )
    }

    val activeInspectorNode = if (showNodeInspector) {
        meshState.selectedNode ?: inspectorFallbackNode
    } else {
        null
    }
    activeInspectorNode?.let { selected ->
        val selectedIntNum = (selected.num ?: selected.id.removePrefix("!").toLongOrNull(16))?.toInt()
        NodeInspectorBottomSheet(
            node = selected,
            selfNode = meshState.selfNode,
            onDismiss = onDismissNodeInspector,
            onAssignViewshedTx = onAssignViewshedTx,
            onAssignViewshedRx = onAssignViewshedRx,
            onAssignBridgeTx = onAssignBridgeTx,
            onAssignBridgeRx = onAssignBridgeRx,
            onAssignLidarStreet = onAssignLidarStreet,
            onInspectFresnelSightline = if (meshState.selfNode?.hasValidGps == true && !selected.isSelf && selected.hasValidGps) {
                onInspectFresnelSightline
            } else null,
            onEditNode = onOpenEditNodeEditor,
            onAlignAntenna = onAlignNode,
            onOpenTelemetryHistory = onOpenTelemetryHistory,
            isBleConnected = isBleConnected,
            isTraceroutePending = selectedIntNum != null && selectedIntNum == pendingTracerouteTargetNum,
            onSendTraceroute = onSendTraceroute,
            onToggleNodeConfigLock = onToggleNodeConfigLock,
            onToggleNodeFavorite = onToggleNodeFavorite,
            onEditInTech = onEditInTech,
            onMessageNode = onMessageNode,
            telemetryPollState = telemetryPollState,
            onPollTelemetryNow = onPollTelemetryNow,
            onOpenRemoteAdmin = onOpenRemoteAdmin,
            onShareOutreachCard = onShareOutreachCard,
            multiSampleAverages = selectedIntNum?.let { nodeMultiSampleAverages[it] },
            tracerouteCooldownSec = tracerouteCooldownSec,
            tracerouteHistoryCount = tracerouteHistoryCount,
            onOpenTracerouteHistory = onOpenTracerouteHistory,
            templates = templates,
            onSaveTemplate = onSaveTemplate,
            onDeleteTemplate = onDeleteTemplate,
            onUpdateNodeRfConfig = onUpdateNodeRfConfig,
            remoteAdminState = remoteAdminState,
            onRequestRemoteAdminSync = onRequestRemoteAdminSync,
            onUpdateRemoteAdminDraft = onUpdateRemoteAdminDraft,
            onApplyRemoteAdminConfig = onApplyRemoteAdminConfig,
            onRebootRemoteAdminNode = onRebootRemoteAdminNode,
            onOpenRemoteAdminProfilesQr = onOpenRemoteAdminProfilesQr,
            connectedRfProfile = connectedRfProfile
        )
    }

    inspectedRfNode?.let { tappedNode ->
        val isLidarActive = activeMode == WorkspaceMode.VIEWSHED && viewshedRangePreset.isLidar
        val isTx = when (activeMode) {
            WorkspaceMode.VIEWSHED -> if (isLidarActive) {
                lidarState.sourceNode?.let { it.id == tappedNode.id && it.num == tappedNode.num } == true
            } else {
                viewshedState.sourceNode?.let { it.id == tappedNode.id && it.num == tappedNode.num } == true
            }
            WorkspaceMode.BRIDGE -> bridgeState.txNode?.let { it.id == tappedNode.id && it.num == tappedNode.num } == true
            WorkspaceMode.MESH, WorkspaceMode.TELEMETRY, WorkspaceMode.TECH -> false
        }
        val isRx = when (activeMode) {
            WorkspaceMode.VIEWSHED -> if (isLidarActive) false else {
                viewshedState.rxNode?.let { it.id == tappedNode.id && it.num == tappedNode.num } == true
            }
            WorkspaceMode.BRIDGE -> bridgeState.rxNode?.let { it.id == tappedNode.id && it.num == tappedNode.num } == true
            WorkspaceMode.MESH, WorkspaceMode.TELEMETRY, WorkspaceMode.TECH -> false
        }
        RfNodeSiteActionSheet(
            node = tappedNode,
            isCurrentTx = isTx,
            isCurrentRx = isRx,
            onSetAsTx = {
                when (activeMode) {
                    WorkspaceMode.VIEWSHED -> if (isLidarActive) onAssignLidarStreet?.invoke(tappedNode) else onAssignViewshedTx(tappedNode)
                    WorkspaceMode.BRIDGE -> onAssignBridgeTx(tappedNode)
                    WorkspaceMode.MESH, WorkspaceMode.TELEMETRY, WorkspaceMode.TECH -> Unit
                }
                onDismissRfNodeSheet()
            },
            onSetAsRx = if (isLidarActive) null else {
                {
                    when (activeMode) {
                        WorkspaceMode.VIEWSHED -> onAssignViewshedRx(tappedNode)
                        WorkspaceMode.BRIDGE -> onAssignBridgeRx(tappedNode)
                        WorkspaceMode.MESH, WorkspaceMode.TELEMETRY, WorkspaceMode.TECH -> Unit
                    }
                    onDismissRfNodeSheet()
                }
            },
            onAlignAntenna = if (onAlignNode != null && tappedNode.hasValidGps) {
                {
                    onDismissRfNodeSheet()
                    onAlignNode(tappedNode)
                }
            } else null,
            onDismiss = onDismissRfNodeSheet
        )
    }

    val draft = meshState.editingDraft
    if (draft != null && !draft.isPickingCoordinateOnMap) {
        val targetNode = if (!draft.isCreatingNew && draft.originalKey != null) {
            meshState.allNodes.firstOrNull { it.stableKey == draft.originalKey }
        } else null
        NodeEditorBottomSheet(
            initialDraft = draft,
            onSave = onSaveNodeEditorDraft,
            onPickOnMap = onStartCoordinatePickForEditor,
            onDeleteManual = if (!draft.isCreatingNew && draft.isManual && targetNode != null) {
                {
                    onDeleteManualNode(targetNode)
                    onDismissNodeEditor()
                }
            } else null,
            onRevertEdits = if (!draft.isCreatingNew && !draft.isManual && draft.isEdited && targetNode != null) {
                {
                    onRevertNodeEdits(targetNode)
                    onDismissNodeEditor()
                }
            } else null,
            onDismiss = onDismissNodeEditor,
            templates = templates,
            onSaveTemplate = onSaveTemplate,
            onDeleteTemplate = onDeleteTemplate,
            connectedRfProfile = connectedRfProfile
        )
    }

    if (showClearConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            containerColor = palette.level3FloatingHud,
            titleContentColor = palette.textPrimary,
            textContentColor = palette.textSecondary,
            title = { Text(stringResource(R.string.clear_json_dialog_title), style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.clear_json_dialog_message), style = MaterialTheme.typography.bodySmall)
                    if (meshState.manualNodeCount > 0 && meshState.hasLoadedFile && onClearAllWithManualClick != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { alsoClearManualNodes = !alsoClearManualNodes }
                                .testTag("clear_manual_nodes_checkbox_row")
                        ) {
                            Checkbox(
                                checked = alsoClearManualNodes,
                                onCheckedChange = { alsoClearManualNodes = it },
                                colors = CheckboxDefaults.colors(checkedColor = AlertErrorRed, uncheckedColor = palette.textSecondary)
                            )
                            Text("Also delete ${meshState.manualNodeCount} manual node(s)", style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearConfirmDialog = false
                        if (alsoClearManualNodes && onClearAllWithManualClick != null) onClearAllWithManualClick() else onClearJsonClick()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertErrorRed, contentColor = palette.textPrimary),
                    modifier = Modifier.testTag("confirm_clear_json_button")
                ) {
                    Text(stringResource(R.string.action_clear_confirm), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmDialog = false }, modifier = Modifier.testTag("cancel_clear_json_button")) {
                    Text(stringResource(R.string.action_cancel), color = palette.textSecondary)
                }
            }
        )
    }

    meshState.pendingImport?.let { pending ->
        AlertDialog(
            onDismissRequest = onDismissPendingImport,
            containerColor = palette.level3FloatingHud,
            titleContentColor = palette.textPrimary,
            textContentColor = palette.textSecondary,
            title = { Text(stringResource(R.string.import_db_dialog_title), style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${pending.fileName} (${pending.incomingResult.totalCount} nodes: ${pending.matchedExistingCount} matching, ${pending.newNodesCount} new).",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textPrimary
                    )
                    Text(
                        text = "Merge refreshes matching node coordinates and telemetry while keeping your custom colors, notes, edited specs, and manual nodes. Replace swaps the imported database.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                    Button(
                        onClick = onConfirmPendingImportMerge,
                        colors = ButtonDefaults.buttonColors(containerColor = NodeDirectGreen, contentColor = TacticalCanvas),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("import_merge_button")
                    ) {
                        Text(stringResource(R.string.import_db_merge_button), fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onConfirmPendingImportReplace,
                        border = BorderStroke(1.dp, NodeMultiHopSky.copy(alpha = 0.7f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = NodeMultiHopSky),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("import_replace_button")
                    ) {
                        Text(stringResource(R.string.import_db_replace_button), fontWeight = FontWeight.SemiBold)
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(
                    onClick = onDismissPendingImport,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("import_cancel_button")
                ) {
                    Text(stringResource(R.string.action_cancel), color = palette.textSecondary)
                }
            }
        )
    }

    val isLidarViewshed = activeMode == WorkspaceMode.VIEWSHED && viewshedRangePreset.isLidar
    val exportPrefix = when (activeMode) {
        WorkspaceMode.MESH, WorkspaceMode.TELEMETRY, WorkspaceMode.TECH -> "lemesh_map"
        WorkspaceMode.VIEWSHED -> if (isLidarViewshed) "lemesh_lidar" else "lemesh_viewshed"
        WorkspaceMode.BRIDGE -> "lemesh_bridge"
    }
    MapExportHost(
        visible = showExportDialog,
        filePrefix = exportPrefix,
        mapViewProvider = { activeMapView },
        buildGeoJson = {
            when (activeMode) {
                WorkspaceMode.MESH, WorkspaceMode.TELEMETRY, WorkspaceMode.TECH -> MapExportEngine.buildNodeMapGeoJson(meshState, viewshedState.savedLayers)
                WorkspaceMode.VIEWSHED -> if (isLidarViewshed) {
                    MapExportEngine.buildLidarGeoJson(lidarState, meshState.baseLayer.displayName)
                } else {
                    MapExportEngine.buildViewshedGeoJson(viewshedState, meshState.baseLayer.displayName)
                }
                WorkspaceMode.BRIDGE -> MapExportEngine.buildBridgeGeoJson(bridgeState, meshState.baseLayer.displayName)
            }
        },
        buildSummary = {
            when (activeMode) {
                WorkspaceMode.MESH, WorkspaceMode.TELEMETRY, WorkspaceMode.TECH -> MapExportEngine.buildNodeMapSummary(meshState, viewshedState.savedLayers)
                WorkspaceMode.VIEWSHED -> if (isLidarViewshed) {
                    MapExportEngine.buildLidarSummary(lidarState, meshState.baseLayer)
                } else {
                    MapExportEngine.buildViewshedSummary(viewshedState, meshState.baseLayer)
                }
                WorkspaceMode.BRIDGE -> MapExportEngine.buildBridgeSummary(bridgeState, meshState.baseLayer)
            }
        },
        buildKml = {
            when (activeMode) {
                WorkspaceMode.MESH, WorkspaceMode.TELEMETRY, WorkspaceMode.TECH -> MapExportEngine.buildNodeMapKml(meshState, viewshedState.savedLayers)
                WorkspaceMode.VIEWSHED -> if (isLidarViewshed) {
                    MapExportEngine.buildLidarKml(lidarState, meshState.baseLayer.displayName)
                } else {
                    MapExportEngine.buildViewshedKml(viewshedState, meshState.baseLayer.displayName)
                }
                WorkspaceMode.BRIDGE -> MapExportEngine.buildBridgeKml(bridgeState, meshState.baseLayer.displayName)
            }
        },
        buildNodeDbBackupJson = if (activeMode == WorkspaceMode.MESH) onBuildNodeDbBackupJson else null,
        buildHostOutreachSpec = {
            GeoJsonReportExporter.buildHostOutreachSpec(
                nodes = meshState.allNodes,
                viewshedState = if (activeMode == WorkspaceMode.VIEWSHED || viewshedState.currentResult != null) viewshedState else null,
                bridgeState = if (activeMode == WorkspaceMode.BRIDGE || bridgeState.currentResult != null) bridgeState else null
            )
        },
        onDismiss = onDismissExportDialog
    )

    OfflineMapsDialog(
        visible = showOfflineMapsDialog,
        uiState = offlineDemState,
        mapViewProvider = { activeMapView },
        viewportState = viewportState,
        onToggleOfflineOnly = onToggleOfflineOnly,
        onDownloadPreset = onDownloadPreset,
        onDownloadViewport = onDownloadViewport,
        onCancelDownload = onCancelOfflineDownload,
        onClearCache = onClearOfflineCache,
        onDismiss = onDismissOfflineMaps
    )
}
