package us.lemesh.nodedb.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FilterListOff
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.BleSyncUiState
import us.lemesh.nodedb.data.LiveTravelTelemetry
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.NodeMultiSampleAverages
import us.lemesh.nodedb.data.TelemetryPollType
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.HorizonDimens
import us.lemesh.nodedb.ui.theme.HorizonShapes
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.tnum
import java.util.Locale

private const val ONE_HOUR_MS = 3_600_000L

enum class NodeDirectorySortOption(
    val label: String,
    val shortLabel: String
) {
    LAST_HEARD_DESC("Last Heard (Newest)", "Last Heard"),
    NAME_ASC("Name (A–Z)", "Name A–Z"),
    NEAREST_DISTANCE("Nearest Distance", "Nearest"),
    BEST_SNR("Best SNR", "Best SNR"),
    LOWEST_BATTERY("Lowest Battery", "Low Batt"),
    HIGHEST_CHUTIL("Highest ChUtil", "High ChUtil")
}

enum class DirectoryFilterFacet(val label: String) {
    FAVORITES("Favorites"),
    ONLINE_LT_1H("Online (<1h)"),
    OVERDUE_GT_1H("Overdue (>1h)"),
    WEATHER_SENSORS("Weather / Sensors"),
    ROUTERS("Routers"),
    DIRECT_0_HOPS("Direct (0 Hops)"),
    LOW_BATTERY("Low Battery (<25%)"),
    LOCKED_SITES("Locked Sites")
}

enum class DirectoryQuickFilter {
    ALL,
    RF_DIRECT,
    FAVORITES,
    NO_GPS,
    PLANNED
}

private val ROUTER_ROLE_NAMES = setOf("ROUTER", "ROUTER_CLIENT", "REPEATER")

fun resolveDirectoryStableKey(node: MeshNode): String {
    val num = node.num
    return if (num != null && num != 0L) "num:$num" else "key:${node.stableKey}"
}

fun matchesDirectorySearchQuery(node: MeshNode, query: String): Boolean {
    if (query.isBlank()) return true
    val q = query.trim().lowercase(Locale.US)
    return node.longName.lowercase(Locale.US).contains(q) ||
        node.shortName.lowercase(Locale.US).contains(q) ||
        node.id.lowercase(Locale.US).contains(q) ||
        (node.hwModel?.lowercase(Locale.US)?.contains(q) == true) ||
        (node.role?.lowercase(Locale.US)?.contains(q) == true) ||
        (node.num?.toString()?.contains(q) == true)
}

fun matchesDirectoryFacet(
    node: MeshNode,
    facet: DirectoryFilterFacet,
    effectiveLastHeardMs: Long,
    nowMs: Long
): Boolean {
    return when (facet) {
        DirectoryFilterFacet.FAVORITES -> node.isFavorite
        DirectoryFilterFacet.ONLINE_LT_1H ->
            effectiveLastHeardMs > 0L && (nowMs - effectiveLastHeardMs).coerceAtLeast(0L) < ONE_HOUR_MS
        DirectoryFilterFacet.OVERDUE_GT_1H ->
            effectiveLastHeardMs <= 0L || (nowMs - effectiveLastHeardMs).coerceAtLeast(0L) >= ONE_HOUR_MS
        DirectoryFilterFacet.WEATHER_SENSORS -> {
            val env = node.environmentMetrics
            env != null && (
                env.temperature != null ||
                    env.relativeHumidity != null ||
                    env.barometricPressure != null ||
                    env.voltage != null ||
                    env.current != null
                )
        }
        DirectoryFilterFacet.ROUTERS ->
            node.role?.trim()?.uppercase(Locale.US) in ROUTER_ROLE_NAMES
        DirectoryFilterFacet.DIRECT_0_HOPS ->
            node.hopsAway == 0 && !node.viaMqtt
        DirectoryFilterFacet.LOW_BATTERY ->
            node.deviceMetrics?.batteryLevel?.let { it in 0..24 } == true
        DirectoryFilterFacet.LOCKED_SITES ->
            node.isConfigLocked
    }
}

fun filterAndSortDirectoryNodes(
    nodes: List<MeshNode>,
    query: String,
    selectedFacets: Set<DirectoryFilterFacet>,
    sortOption: NodeDirectorySortOption,
    pinFavoritesFirst: Boolean,
    bleLiveNodeLastHeardMs: Map<Int, Long>,
    referenceOrigin: DirectoryReferenceOrigin?,
    nowMs: Long = System.currentTimeMillis()
): List<MeshNode> {
    val filtered = nodes.filter { node ->
        if (!matchesDirectorySearchQuery(node, query)) return@filter false
        if (selectedFacets.isEmpty()) return@filter true
        val effLastHeardMs = resolveEffectiveLastHeardMs(node, bleLiveNodeLastHeardMs)
        selectedFacets.all { facet ->
            matchesDirectoryFacet(
                node = node,
                facet = facet,
                effectiveLastHeardMs = effLastHeardMs,
                nowMs = nowMs
            )
        }
    }

    val comparator = Comparator<MeshNode> { a, b ->
        if (pinFavoritesFirst && a.isFavorite != b.isFavorite) {
            return@Comparator if (a.isFavorite) -1 else 1
        }
        val primary = when (sortOption) {
            NodeDirectorySortOption.LAST_HEARD_DESC -> {
                val aMs = resolveEffectiveLastHeardMs(a, bleLiveNodeLastHeardMs)
                val bMs = resolveEffectiveLastHeardMs(b, bleLiveNodeLastHeardMs)
                bMs.compareTo(aMs)
            }
            NodeDirectorySortOption.NAME_ASC -> {
                a.displayLongName.lowercase(Locale.US)
                    .compareTo(b.displayLongName.lowercase(Locale.US))
            }
            NodeDirectorySortOption.NEAREST_DISTANCE -> {
                val aDist = computeNodeDistanceKm(a, referenceOrigin) ?: Double.MAX_VALUE
                val bDist = computeNodeDistanceKm(b, referenceOrigin) ?: Double.MAX_VALUE
                aDist.compareTo(bDist)
            }
            NodeDirectorySortOption.BEST_SNR -> {
                val aSnr = a.snr ?: Double.NEGATIVE_INFINITY
                val bSnr = b.snr ?: Double.NEGATIVE_INFINITY
                bSnr.compareTo(aSnr)
            }
            NodeDirectorySortOption.LOWEST_BATTERY -> {
                val aBatt = a.deviceMetrics?.batteryLevel ?: Int.MAX_VALUE
                val bBatt = b.deviceMetrics?.batteryLevel ?: Int.MAX_VALUE
                aBatt.compareTo(bBatt)
            }
            NodeDirectorySortOption.HIGHEST_CHUTIL -> {
                val aCh = a.deviceMetrics?.channelUtilization ?: Double.NEGATIVE_INFINITY
                val bCh = b.deviceMetrics?.channelUtilization ?: Double.NEGATIVE_INFINITY
                bCh.compareTo(aCh)
            }
        }
        if (primary != 0) {
            primary
        } else {
            val nameCmp = a.displayLongName.lowercase(Locale.US)
                .compareTo(b.displayLongName.lowercase(Locale.US))
            if (nameCmp != 0) nameCmp else a.stableKey.compareTo(b.stableKey)
        }
    }

    return filtered.sortedWith(comparator)
}

fun matchesDirectoryQuickFilter(
    node: MeshNode,
    filter: DirectoryQuickFilter
): Boolean = when (filter) {
    DirectoryQuickFilter.ALL -> true
    DirectoryQuickFilter.RF_DIRECT -> node.hopsAway == 0 && !node.viaMqtt
    DirectoryQuickFilter.FAVORITES -> node.isFavorite
    DirectoryQuickFilter.NO_GPS -> !node.hasValidGps
    DirectoryQuickFilter.PLANNED -> node.isManual || node.isEdited
}

fun filterAndSortDirectoryQuickNodes(
    nodes: List<MeshNode>,
    query: String,
    quickFilter: DirectoryQuickFilter,
    sortOption: NodeDirectorySortOption,
    pinFavoritesFirst: Boolean,
    bleLiveNodeLastHeardMs: Map<Int, Long>,
    referenceOrigin: DirectoryReferenceOrigin?
): List<MeshNode> {
    val matching = nodes.filter { node ->
        matchesDirectorySearchQuery(node, query) && matchesDirectoryQuickFilter(node, quickFilter)
    }
    return filterAndSortDirectoryNodes(
        nodes = matching,
        query = "",
        selectedFacets = emptySet(),
        sortOption = sortOption,
        pinFavoritesFirst = pinFavoritesFirst,
        bleLiveNodeLastHeardMs = bleLiveNodeLastHeardMs,
        referenceOrigin = referenceOrigin
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NodeDirectorySheet(
    allNodes: List<MeshNode>,
    selfNode: MeshNode?,
    bleSyncState: BleSyncUiState,
    bleLiveNodeLastHeardMs: Map<Int, Long>,
    liveTravelTelemetry: LiveTravelTelemetry,
    viewshedState: ViewshedUiState,
    bridgeState: BridgeUiState,
    onToggleFavorite: (MeshNode, Boolean) -> Unit,
    onMapAction: (MeshNode) -> Unit,
    onSetTxAction: (MeshNode) -> Boolean,
    onSetRxAction: (MeshNode) -> Boolean,
    onDmAction: (MeshNode) -> Unit,
    onStatsAction: (MeshNode) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onTracerouteAction: ((MeshNode) -> Unit)? = null,
    onPollTelemetryAction: ((MeshNode, TelemetryPollType) -> Unit)? = null,
    onRemoteAdminAction: ((MeshNode) -> Unit)? = null,
    nodeMultiSampleAverages: Map<Int, NodeMultiSampleAverages> = emptyMap(),
    tracerouteCooldownSec: Int = 0,
    selectionMode: Boolean = false,
    onSelectNodeForTelemetry: ((MeshNode) -> Unit)? = null,
    initialQuickFilter: DirectoryQuickFilter = DirectoryQuickFilter.ALL,
    showAdvancedDetails: Boolean = true
) {
    val palette = LocalTacticalPalette.current

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 600.dp
        // Workspace nav rail leaves the overlay host narrower than the full window,
        // so list-detail keys off the sheet host width rather than the raw window size.
        val isExpanded = maxWidth >= 700.dp
        val sheetWidth = if (isExpanded) {
            (maxWidth * 0.88f).coerceIn(560.dp, 780.dp)
        } else {
            380.dp
        }

        if (isWide) {
            ImeAwareBackHandler(onBack = onDismiss)
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onDismiss
                        )
                        .testTag("node_directory_scrim")
                )
                Surface(
                    color = palette.level0Backdrop,
                    contentColor = palette.textPrimary,
                    shape = HorizonShapes.CardShape,
                    border = BorderStroke(palette.hudBorderWidth, palette.hudBorder),
                    tonalElevation = 8.dp,
                    shadowElevation = 14.dp,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .displayCutoutPadding()
                        .padding(top = 12.dp, bottom = 12.dp, end = 16.dp)
                        .width(sheetWidth)
                        .fillMaxHeight()
                        .testTag("node_directory_modal")
                ) {
                    NodeDirectorySheetContent(
                        allNodes = allNodes,
                        selfNode = selfNode,
                        bleSyncState = bleSyncState,
                        bleLiveNodeLastHeardMs = bleLiveNodeLastHeardMs,
                        liveTravelTelemetry = liveTravelTelemetry,
                        viewshedState = viewshedState,
                        bridgeState = bridgeState,
                        onToggleFavorite = onToggleFavorite,
                        onMapAction = onMapAction,
                        onSetTxAction = onSetTxAction,
                        onSetRxAction = onSetRxAction,
                        onDmAction = onDmAction,
                        onStatsAction = onStatsAction,
                        onDismiss = onDismiss,
                        onTracerouteAction = onTracerouteAction,
                        onPollTelemetryAction = onPollTelemetryAction,
                        onRemoteAdminAction = onRemoteAdminAction,
                        nodeMultiSampleAverages = nodeMultiSampleAverages,
                        tracerouteCooldownSec = tracerouteCooldownSec,
                        selectionMode = selectionMode,
                        onSelectNodeForTelemetry = onSelectNodeForTelemetry,
                        initialQuickFilter = initialQuickFilter,
                        enableListDetail = isExpanded,
                        showAdvancedDetails = showAdvancedDetails
                    )
                }
            }
        } else {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            HorizonModalBottomSheet(
                onDismissRequest = onDismiss,
                sheetState = sheetState,
                containerColor = palette.level0Backdrop,
                contentColor = palette.textPrimary,
                dragHandle = null,
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .displayCutoutPadding()
                    .testTag("node_directory_modal")
            ) {
                NodeDirectorySheetContent(
                    allNodes = allNodes,
                    selfNode = selfNode,
                    bleSyncState = bleSyncState,
                    bleLiveNodeLastHeardMs = bleLiveNodeLastHeardMs,
                    liveTravelTelemetry = liveTravelTelemetry,
                    viewshedState = viewshedState,
                    bridgeState = bridgeState,
                    onToggleFavorite = onToggleFavorite,
                    onMapAction = onMapAction,
                    onSetTxAction = onSetTxAction,
                    onSetRxAction = onSetRxAction,
                    onDmAction = onDmAction,
                    onStatsAction = onStatsAction,
                    onDismiss = onDismiss,
                    onTracerouteAction = onTracerouteAction,
                    onPollTelemetryAction = onPollTelemetryAction,
                    onRemoteAdminAction = onRemoteAdminAction,
                    nodeMultiSampleAverages = nodeMultiSampleAverages,
                    tracerouteCooldownSec = tracerouteCooldownSec,
                    selectionMode = selectionMode,
                    onSelectNodeForTelemetry = onSelectNodeForTelemetry,
                    initialQuickFilter = initialQuickFilter,
                    showAdvancedDetails = showAdvancedDetails
                )
            }
        }
    }
}

@Composable
fun NodeDirectorySheetContent(
    allNodes: List<MeshNode>,
    selfNode: MeshNode?,
    bleSyncState: BleSyncUiState,
    bleLiveNodeLastHeardMs: Map<Int, Long>,
    liveTravelTelemetry: LiveTravelTelemetry,
    viewshedState: ViewshedUiState,
    bridgeState: BridgeUiState,
    onToggleFavorite: (MeshNode, Boolean) -> Unit,
    onMapAction: (MeshNode) -> Unit,
    onSetTxAction: (MeshNode) -> Boolean,
    onSetRxAction: (MeshNode) -> Boolean,
    onDmAction: (MeshNode) -> Unit,
    onStatsAction: (MeshNode) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    nowMsOverride: Long? = null,
    onTracerouteAction: ((MeshNode) -> Unit)? = null,
    onPollTelemetryAction: ((MeshNode, TelemetryPollType) -> Unit)? = null,
    onRemoteAdminAction: ((MeshNode) -> Unit)? = null,
    nodeMultiSampleAverages: Map<Int, NodeMultiSampleAverages> = emptyMap(),
    tracerouteCooldownSec: Int = 0,
    selectionMode: Boolean = false,
    onSelectNodeForTelemetry: ((MeshNode) -> Unit)? = null,
    initialQuickFilter: DirectoryQuickFilter = DirectoryQuickFilter.ALL,
    enableListDetail: Boolean = false,
    showCloseButton: Boolean = true,
    showAdvancedDetails: Boolean = true
) {
    @Suppress("UNUSED_VARIABLE")
    val unusedSetTx = onSetTxAction
    @Suppress("UNUSED_VARIABLE")
    val unusedSetRx = onSetRxAction
    @Suppress("UNUSED_VARIABLE")
    val unusedDm = onDmAction
    @Suppress("UNUSED_VARIABLE")
    val unusedStats = onStatsAction
    @Suppress("UNUSED_VARIABLE")
    val unusedTrace = onTracerouteAction
    @Suppress("UNUSED_VARIABLE")
    val unusedPoll = onPollTelemetryAction
    @Suppress("UNUSED_VARIABLE")
    val unusedAdmin = onRemoteAdminAction
    @Suppress("UNUSED_VARIABLE")
    val unusedCooldown = tracerouteCooldownSec

    var searchQuery by rememberSaveableString("nodeDirectorySearch", "")
    var sortOptionName by rememberSaveableString("nodeDirectorySort", NodeDirectorySortOption.LAST_HEARD_DESC.name)
    var pinFavoritesFirst by rememberSaveableBoolean("nodeDirectoryPinFavorites", true)
    var selectedQuickFilterName by rememberSaveableString(
        "nodeDirectoryQuickFilter_${initialQuickFilter.name}",
        initialQuickFilter.name
    )
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var selectedDetailKey by rememberSaveableNullableString("nodeDirectoryDetailKey", null)

    val sortOption = remember(sortOptionName) {
        NodeDirectorySortOption.entries.firstOrNull { it.name == sortOptionName }
            ?: NodeDirectorySortOption.LAST_HEARD_DESC
    }
    val selectedQuickFilter = remember(selectedQuickFilterName) {
        DirectoryQuickFilter.entries.firstOrNull { it.name == selectedQuickFilterName }
            ?: DirectoryQuickFilter.ALL
    }

    val referenceOrigin = remember(
        allNodes,
        selfNode,
        bleSyncState,
        liveTravelTelemetry,
        viewshedState.txLat,
        viewshedState.txLon,
        bridgeState.txLat,
        bridgeState.txLon
    ) {
        resolveDirectoryReferenceOrigin(
            allNodes = allNodes,
            selfNode = selfNode,
            bleSyncState = bleSyncState,
            liveTravelTelemetry = liveTravelTelemetry,
            viewshedState = viewshedState,
            bridgeState = bridgeState
        )
    }

    val noGpsCount = remember(allNodes) { allNodes.count { !it.hasValidGps } }

    val filteredNodes = remember(
        allNodes,
        searchQuery,
        selectedQuickFilter,
        sortOption,
        pinFavoritesFirst,
        bleLiveNodeLastHeardMs,
        referenceOrigin
    ) {
        filterAndSortDirectoryQuickNodes(
            nodes = allNodes,
            query = searchQuery,
            quickFilter = selectedQuickFilter,
            sortOption = sortOption,
            pinFavoritesFirst = pinFavoritesFirst,
            bleLiveNodeLastHeardMs = bleLiveNodeLastHeardMs,
            referenceOrigin = referenceOrigin
        )
    }

    val searchFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(80L)
        runCatching { searchFocusRequester.requestFocus() }
    }

    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()

    LaunchedEffect(searchQuery, selectedQuickFilterName, sortOptionName, pinFavoritesFirst) {
        listState.scrollToItem(0)
        gridState.scrollToItem(0)
    }

    val palette = LocalTacticalPalette.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.level0Backdrop)
            .testTag("node_directory_sheet_content")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Pinned Header (Level 3 Floating HUD)
            Surface(
                color = palette.level3FloatingHud,
                contentColor = palette.textPrimary,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Row 1: Title, live Showing X of Y badge, Pin Top toggle, Close button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Hub,
                            contentDescription = null,
                            tint = HorizonColors.snrStrong,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (selectionMode) "Select Telemetry Node" else stringResource(R.string.directory_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            color = palette.level2MetricWell,
                            shape = HorizonShapes.ControlShape,
                            border = BorderStroke(1.dp, palette.wellBorder),
                            modifier = Modifier.testTag("node_directory_showing_count")
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.directory_showing_count,
                                    filteredNodes.size,
                                    allNodes.size
                                ),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.labelSmall.tnum(),
                                color = HorizonColors.accent,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        FilterChip(
                            selected = pinFavoritesFirst,
                            onClick = { pinFavoritesFirst = !pinFavoritesFirst },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Star,
                                    contentDescription = null,
                                    tint = if (pinFavoritesFirst) HorizonColors.snrMarginal else palette.textMuted,
                                    modifier = Modifier.size(13.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = stringResource(R.string.directory_pin_top),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = if (pinFavoritesFirst) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = HorizonColors.snrMarginal.copy(alpha = 0.16f),
                                selectedLabelColor = HorizonColors.snrMarginal,
                                containerColor = palette.level2MetricWell,
                                labelColor = palette.textSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = pinFavoritesFirst,
                                borderColor = palette.wellBorder,
                                selectedBorderColor = HorizonColors.snrMarginal.copy(alpha = 0.7f)
                            ),
                            modifier = Modifier
                                .heightIn(min = 36.dp)
                                .testTag("node_directory_pin_top_toggle")
                        )
                        if (showCloseButton) {
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("node_directory_close")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.directory_close_cd),
                                    tint = palette.textSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    // Row 2: Search Bar + Sort Dropdown
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            color = palette.level2MetricWell,
                            shape = HorizonShapes.ControlShape,
                            border = BorderStroke(
                                1.dp,
                                if (searchQuery.isNotBlank()) HorizonColors.accent.copy(alpha = 0.65f) else palette.wellBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = if (searchQuery.isNotBlank()) HorizonColors.accent else palette.textMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                                Box(modifier = Modifier.weight(1f)) {
                                    if (searchQuery.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.directory_search_placeholder_v2),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.textMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    BasicTextField(
                                        value = searchQuery,
                                        onValueChange = { searchQuery = it },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodySmall.copy(
                                            color = palette.textPrimary,
                                            fontFamily = JetBrainsMonoFontFamily
                                        ),
                                        cursorBrush = SolidColor(HorizonColors.accent),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .focusRequester(searchFocusRequester)
                                            .testTag("node_directory_search_input")
                                    )
                                }
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { searchQuery = "" },
                                        modifier = Modifier
                                            .size(32.dp)
                                            .testTag("node_directory_search_clear")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = stringResource(R.string.directory_search_clear_cd),
                                            tint = palette.textSecondary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Box {
                            OutlinedButton(
                                onClick = { sortMenuExpanded = true },
                                shape = HorizonShapes.ControlShape,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                border = BorderStroke(1.dp, palette.wellBorder),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("node_directory_sort_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Sort,
                                    contentDescription = null,
                                    tint = HorizonColors.accent,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = sortOption.shortLabel,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.textPrimary,
                                    maxLines = 1
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ArrowDropDown,
                                    contentDescription = null,
                                    tint = palette.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }

                            DropdownMenu(
                                expanded = sortMenuExpanded,
                                onDismissRequest = { sortMenuExpanded = false },
                                modifier = Modifier
                                    .background(palette.level3FloatingHud)
                                    .testTag("node_directory_sort_menu")
                            ) {
                                NodeDirectorySortOption.entries.forEach { option ->
                                    val isSelected = option == sortOption
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = option.label,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 12.sp,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isSelected) HorizonColors.accent else palette.textPrimary
                                            )
                                        },
                                        onClick = {
                                            sortOptionName = option.name
                                            sortMenuExpanded = false
                                        },
                                        modifier = Modifier.testTag("directory_sort_option_${option.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }

                    // Row 3: Single horizontal row of 5 consolidated filter chips + optional Reset
                    val hasAnyActiveFilter = searchQuery.isNotBlank() || selectedQuickFilter != DirectoryQuickFilter.ALL
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (hasAnyActiveFilter) {
                            OutlinedButton(
                                onClick = {
                                    searchQuery = ""
                                    selectedQuickFilterName = DirectoryQuickFilter.ALL.name
                                },
                                shape = HorizonShapes.ControlShape,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                border = BorderStroke(1.dp, HorizonColors.snrMarginal.copy(alpha = 0.7f)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("node_directory_reset_filters")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FilterListOff,
                                    contentDescription = null,
                                    tint = HorizonColors.snrMarginal,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.directory_reset_filters),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = HorizonColors.snrMarginal,
                                    maxLines = 1
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DirectoryQuickFilter.entries.forEach { quickFilter ->
                                val selected = quickFilter == selectedQuickFilter
                                val chipLabel = when (quickFilter) {
                                    DirectoryQuickFilter.ALL -> stringResource(R.string.directory_chip_all)
                                    DirectoryQuickFilter.RF_DIRECT -> stringResource(R.string.directory_chip_rf_direct)
                                    DirectoryQuickFilter.FAVORITES -> stringResource(R.string.directory_chip_favorites)
                                    DirectoryQuickFilter.NO_GPS -> stringResource(R.string.directory_chip_no_gps_fmt, noGpsCount)
                                    DirectoryQuickFilter.PLANNED -> stringResource(R.string.directory_chip_planned)
                                }
                                val accent = when (quickFilter) {
                                    DirectoryQuickFilter.ALL -> HorizonColors.accent
                                    DirectoryQuickFilter.RF_DIRECT -> HorizonColors.snrStrong
                                    DirectoryQuickFilter.FAVORITES -> HorizonColors.snrMarginal
                                    DirectoryQuickFilter.NO_GPS -> HorizonColors.snrMarginal
                                    DirectoryQuickFilter.PLANNED -> HorizonColors.accent
                                }
                                val tag = "directory_chip_${quickFilter.name.lowercase()}"
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        selectedQuickFilterName = if (selected && quickFilter != DirectoryQuickFilter.ALL) {
                                            DirectoryQuickFilter.ALL.name
                                        } else {
                                            quickFilter.name
                                        }
                                    },
                                    label = {
                                        Text(
                                            text = chipLabel,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 12.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            style = MaterialTheme.typography.labelSmall.tnum(),
                                            maxLines = 1
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = accent.copy(alpha = 0.20f),
                                        selectedLabelColor = accent,
                                        containerColor = palette.level2MetricWell,
                                        labelColor = palette.textSecondary
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = selected,
                                        borderColor = palette.wellBorder,
                                        selectedBorderColor = accent.copy(alpha = 0.8f)
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag(tag)
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(
                thickness = palette.hudBorderWidth,
                color = palette.hudBorder
            )

            // Responsive Body
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val useTwoColumnGrid = maxWidth >= 600.dp

                if (filteredNodes.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp)
                            .testTag("node_directory_empty_state"),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Hub,
                            contentDescription = null,
                            tint = palette.textMuted,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.size(10.dp))
                        Text(
                            text = stringResource(R.string.directory_empty_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary
                        )
                        Spacer(modifier = Modifier.size(4.dp))
                        Text(
                            text = stringResource(R.string.directory_empty_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    }
                } else if (enableListDetail) {
                    val selectedNode = filteredNodes.firstOrNull {
                        resolveDirectoryStableKey(it) == selectedDetailKey
                    } ?: filteredNodes.firstOrNull()
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("node_directory_list_detail"),
                        horizontalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(start = 12.dp, end = 8.dp, top = 12.dp, bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .weight(0.46f)
                                .fillMaxHeight()
                                .testTag("node_directory_list")
                        ) {
                            items(
                                items = filteredNodes,
                                key = { resolveDirectoryStableKey(it) }
                            ) { node ->
                                val effLastHeardMs = resolveEffectiveLastHeardMs(node, bleLiveNodeLastHeardMs)
                                val avgKey = resolveDirectoryNumericId(node)?.toInt()
                                NodeDirectoryCard(
                                    node = node,
                                    effectiveLastHeardMs = effLastHeardMs,
                                    referenceOrigin = referenceOrigin,
                                    onToggleFavorite = onToggleFavorite,
                                    onMapClick = onMapAction,
                                    nowMsOverride = nowMsOverride,
                                    multiSampleAverages = avgKey?.let { nodeMultiSampleAverages[it] },
                                    onSelectCard = { selectedDetailKey = resolveDirectoryStableKey(it) },
                                    showAdvancedDetails = showAdvancedDetails
                                )
                            }
                        }
                        VerticalDivider(color = palette.hudBorder)
                        Box(
                            modifier = Modifier
                                .weight(0.54f)
                                .fillMaxHeight()
                                .padding(12.dp)
                                .testTag("node_directory_detail_pane")
                        ) {
                            if (selectedNode == null) {
                                us.lemesh.nodedb.ui.theme.HorizonEmptyState(
                                    title = "Select a node",
                                    message = "Pick a station from the list to inspect battery, signal, and last heard."
                                )
                            } else {
                                NodeDirectoryDetailPane(
                                    node = selectedNode,
                                    effectiveLastHeardMs = resolveEffectiveLastHeardMs(selectedNode, bleLiveNodeLastHeardMs),
                                    onMapAction = onMapAction,
                                    onStatsAction = onStatsAction,
                                    onToggleFavorite = onToggleFavorite,
                                    onTracerouteAction = onTracerouteAction,
                                    onRemoteAdminAction = onRemoteAdminAction,
                                    showAdvancedDetails = showAdvancedDetails
                                )
                            }
                        }
                    }
                } else if (useTwoColumnGrid) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        state = gridState,
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 72.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("node_directory_grid")
                    ) {
                        items(
                            items = filteredNodes,
                            key = { resolveDirectoryStableKey(it) }
                        ) { node ->
                            val effLastHeardMs = resolveEffectiveLastHeardMs(node, bleLiveNodeLastHeardMs)
                            val avgKey = resolveDirectoryNumericId(node)?.toInt()
                            val cardTap = if (selectionMode && onSelectNodeForTelemetry != null) {
                                onSelectNodeForTelemetry
                            } else {
                                onMapAction
                            }
                            NodeDirectoryCard(
                                node = node,
                                effectiveLastHeardMs = effLastHeardMs,
                                referenceOrigin = referenceOrigin,
                                onToggleFavorite = onToggleFavorite,
                                onMapClick = onMapAction,
                                nowMsOverride = nowMsOverride,
                                multiSampleAverages = avgKey?.let { nodeMultiSampleAverages[it] },
                                onSelectCard = cardTap,
                                showAdvancedDetails = showAdvancedDetails
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 72.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("node_directory_list")
                    ) {
                        items(
                            items = filteredNodes,
                            key = { resolveDirectoryStableKey(it) }
                        ) { node ->
                            val effLastHeardMs = resolveEffectiveLastHeardMs(node, bleLiveNodeLastHeardMs)
                            val avgKey = resolveDirectoryNumericId(node)?.toInt()
                            val cardTap = if (selectionMode && onSelectNodeForTelemetry != null) {
                                onSelectNodeForTelemetry
                            } else {
                                onMapAction
                            }
                            NodeDirectoryCard(
                                node = node,
                                effectiveLastHeardMs = effLastHeardMs,
                                referenceOrigin = referenceOrigin,
                                onToggleFavorite = onToggleFavorite,
                                onMapClick = onMapAction,
                                nowMsOverride = nowMsOverride,
                                multiSampleAverages = avgKey?.let { nodeMultiSampleAverages[it] },
                                onSelectCard = cardTap,
                                showAdvancedDetails = showAdvancedDetails
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NodeDirectoryDetailPane(
    node: MeshNode,
    effectiveLastHeardMs: Long,
    onMapAction: (MeshNode) -> Unit,
    onStatsAction: (MeshNode) -> Unit,
    onToggleFavorite: (MeshNode, Boolean) -> Unit,
    onTracerouteAction: ((MeshNode) -> Unit)?,
    onRemoteAdminAction: ((MeshNode) -> Unit)?,
    showAdvancedDetails: Boolean = true
) {
    val palette = LocalTacticalPalette.current
    val battery = node.deviceMetrics?.batteryLevel
    val voltage = node.deviceMetrics?.voltage ?: node.environmentMetrics?.voltage
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = node.displayLongName,
            style = MaterialTheme.typography.titleLarge,
            color = palette.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "${node.shortName}  ${node.id}",
            style = MaterialTheme.typography.labelMedium,
            color = palette.textMuted,
            fontFamily = JetBrainsMonoFontFamily
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            us.lemesh.nodedb.ui.theme.HorizonStatTile(
                label = "Battery",
                value = battery?.toString() ?: "--",
                unit = if (battery != null) "%" else "",
                modifier = Modifier.weight(1f)
            )
            us.lemesh.nodedb.ui.theme.HorizonStatTile(
                label = "Voltage",
                value = voltage?.let { String.format(java.util.Locale.US, "%.2f", it) } ?: "--",
                unit = if (voltage != null) "V" else "",
                modifier = Modifier.weight(1f)
            )
        }
        if (showAdvancedDetails) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                us.lemesh.nodedb.ui.theme.HorizonStatTile(
                    label = "SNR",
                    value = node.snr?.let { String.format(java.util.Locale.US, "%+.1f", it) } ?: "--",
                    unit = if (node.snr != null) "dB" else "",
                    modifier = Modifier.weight(1f)
                )
                us.lemesh.nodedb.ui.theme.HorizonStatTile(
                    label = "RSSI",
                    value = node.rssi?.toString() ?: "--",
                    unit = if (node.rssi != null) "dBm" else "",
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            SignalQualityChip(snrDb = node.snr, rssi = node.rssi, testTag = "detail_signal_quality")
        }
        val samples = rememberMergedNodeTelemetryHistory(node, us.lemesh.nodedb.data.TelemetryTimeframe.H24)
        val batterySeries = samples.mapNotNull { it.batteryLevel }
        if (batterySeries.isNotEmpty()) {
            Text(
                text = "Battery last 24h: ${batterySeries.takeLast(8).joinToString(" → ") { "$it%" }}",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textPrimary,
                modifier = Modifier.testTag("node_detail_battery_chart")
            )
        }
        Text(
            text = if (effectiveLastHeardMs > 0L) {
                "Last heard ${us.lemesh.nodedb.data.MeshGeoUtils.formatRelativeTime(effectiveLastHeardMs)}"
            } else {
                "Last heard unknown"
            },
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary
        )
        node.environmentMetrics?.temperature?.let { tempC ->
            Text(
                text = String.format(
                    java.util.Locale.US,
                    "Temp %.1f°F",
                    us.lemesh.nodedb.data.TemperatureUtils.celsiusToFahrenheit(tempC.toFloat())
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textPrimary
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onMapAction(node) }) { Text("Show on map") }
            OutlinedButton(onClick = { onStatsAction(node) }) { Text("Telemetry") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onToggleFavorite(node, !node.isFavorite) }) {
                Text(if (node.isFavorite) "Unfavorite" else "Favorite")
            }
            if (onTracerouteAction != null) {
                OutlinedButton(onClick = { onTracerouteAction(node) }) { Text("Traceroute") }
            }
        }
        if (onRemoteAdminAction != null) {
            OutlinedButton(onClick = { onRemoteAdminAction(node) }) { Text("Remote admin") }
        }
    }
}
