package us.lemesh.nodedb.ui

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.view.MotionEvent
import android.view.ViewConfiguration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import us.lemesh.nodedb.data.BrandingRuntime
import us.lemesh.nodedb.data.AggregateCoverageResult
import us.lemesh.nodedb.data.BridgeHopEvaluation
import us.lemesh.nodedb.data.BridgeObstructionItem
import us.lemesh.nodedb.data.BridgeProfileSample
import us.lemesh.nodedb.data.BridgeResult
import us.lemesh.nodedb.data.DecodedTraceroute
import us.lemesh.nodedb.data.DirectedNeighborEdgeUi
import us.lemesh.nodedb.data.GpsTrackPointEntity
import us.lemesh.nodedb.data.LidarViewshedResult
import us.lemesh.nodedb.data.LinkDiagnosticSummary
import us.lemesh.nodedb.data.LiveTravelTelemetry
import us.lemesh.nodedb.data.LiveTravelTracker
import us.lemesh.nodedb.data.LocationTrackingMode
import us.lemesh.nodedb.data.LosAnalysisResult
import us.lemesh.nodedb.data.LosEndpoint
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.NodeChUtilPeakRow
import us.lemesh.nodedb.data.SavedViewshedLayer
import us.lemesh.nodedb.data.SurveyTrailPoint
import us.lemesh.nodedb.data.TraceroutePathFilter
import us.lemesh.nodedb.data.ViewshedResult
import us.lemesh.nodedb.ui.state.OverlayContinuityMode
import us.lemesh.nodedb.ui.state.ViewshedRangePreset
import us.lemesh.nodedb.ui.state.WorkspaceMode

private val DEFAULT_ERIE_COUNTY_PA = GeoPoint(42.1292, -80.0851)
private const val STARTUP_INITIAL_ZOOM = 4.0
private const val STARTUP_TARGET_ZOOM = 13.0
private const val STARTUP_ZOOM_DURATION_MS = 2500L

@Composable
fun MeshRfMapCanvas(
    mode: WorkspaceMode,
    baseLayer: MapBaseLayer,
    overlayContinuityMode: OverlayContinuityMode = OverlayContinuityMode.KEEP_NODEDB_WITH_RF,
    viewshedRangePreset: ViewshedRangePreset = ViewshedRangePreset.DEM_10KM,
    nodes: List<MeshNode> = emptyList(),
    selfNode: MeshNode? = null,
    showRfSightlines: Boolean = true,
    isMeasureMode: Boolean = false,
    measureAnchorA: MeshNode? = null,
    measureAnchorB: MeshNode? = null,
    isLosMode: Boolean = false,
    isAddNodeMode: Boolean = false,
    losPointA: LosEndpoint? = null,
    losPointB: LosEndpoint? = null,
    losResult: LosAnalysisResult? = null,
    sightlineFresnelResults: Map<String, LosAnalysisResult> = emptyMap(),
    sightlineDiagnostics: Map<String, LinkDiagnosticSummary> = emptyMap(),
    aggregateCoverageResult: AggregateCoverageResult? = null,
    isAggregateCoverageEnabled: Boolean = false,
    isChUtilHeatmapEnabled: Boolean = false,
    chUtilHeatmapMetric: ChUtilHeatmapMetric = ChUtilHeatmapMetric.CH_UTIL,
    chUtilHeatmapTimeMode: ChUtilHeatmapTimeMode = ChUtilHeatmapTimeMode.LIVE,
    chUtilPeak1hByNodeNum: Map<Int, NodeChUtilPeakRow> = emptyMap(),
    isNeighborLinksEnabled: Boolean = false,
    directedNeighborEdges: List<DirectedNeighborEdgeUi> = emptyList(),
    isTerrainGridEnabled: Boolean = false,
    savedViewshedLayers: List<SavedViewshedLayer> = emptyList(),
    overlayOpacity: Float = 0.68f,
    // Viewshed & Bridge shared endpoint/RF fields
    viewshedTxLat: Double? = null,
    viewshedTxLon: Double? = null,
    viewshedRxLat: Double? = null,
    viewshedRxLon: Double? = null,
    viewshedRadiusKm: Int = 25,
    viewshedResult: ViewshedResult? = null,
    viewshedRxLinkResult: ViewshedRxLinkResult? = null,
    viewshedPinnedSnapshot: ViewshedResult? = null,
    viewshedShowSnapshotOnMap: Boolean = false,
    bridgeTxLat: Double? = null,
    bridgeTxLon: Double? = null,
    bridgeRxLat: Double? = null,
    bridgeRxLon: Double? = null,
    bridgeRadiusKm: Int = 25,
    bridgeResult: BridgeResult? = null,
    bridgeSelectedCandidateIndex: Int = 0,
    bridgePreviewCandidateIndex: Int? = null,
    bridgeObstructions: List<BridgeObstructionItem> = emptyList(),
    bridgeSelectedObstructionId: String? = null,
    bridgeObstructionFocusNonce: Long = 0L,
    bridgeLiveDirectHop: BridgeHopEvaluation? = null,
    bridgeScrubbedProfileSample: BridgeProfileSample? = null,
    isTxLocked: Boolean = false,
    isRxLocked: Boolean = false,
    // LiDAR / Street fields
    lidarTxLat: Double? = null,
    lidarTxLon: Double? = null,
    lidarRadiusMeters: Int = 500,
    lidarResult: LidarViewshedResult? = null,
    isRfPlacementArmed: Boolean = false,
    surveyTrailPoints: List<SurveyTrailPoint> = emptyList(),
    communityCoverageCells: List<us.lemesh.nodedb.network.LemCoverageCell> = emptyList(),
    showCommunityCoverage: Boolean = false,
    plotDriveTestOnMap: Boolean = true,
    pinnedGpsTrackPoints: List<GpsTrackPointEntity> = emptyList(),
    activeTraceroute: DecodedTraceroute? = null,
    showTracerouteOverlays: Boolean = true,
    meshWaypoints: List<us.lemesh.nodedb.data.MeshWaypoint> = emptyList(),
    traceroutePathFilter: TraceroutePathFilter = TraceroutePathFilter.BOTH,
    fitTracerouteRequestId: Long = 0L,
    allNodesForTraceroute: List<MeshNode> = nodes,
    connectedRadioNodeNum: Long? = null,
    fallbackOriginGps: Pair<Double, Double>? = null,
    spiderfiedCluster: SpiderfiedCluster? = null,
    // Camera requests
    fitBoundsRequestId: Long = 0L,
    centerFocusRequestId: Long = 0L,
    centerFocusLat: Double? = null,
    centerFocusLon: Double? = null,
    centerFocusMinZoom: Double? = null,
    startupTargetLat: Double? = null,
    startupTargetLon: Double? = null,
    hasStartedStartupZoom: Boolean = false,
    savedCameraLat: Double? = null,
    savedCameraLon: Double? = null,
    savedCameraZoom: Double? = null,
    savedCameraBearingDeg: Float = 0f,
    // Callbacks
    onMeshNodeClick: (MeshNode) -> Unit = {},
    onSightlineClick: (MeshNode) -> Unit = onMeshNodeClick,
    onRfNodeTap: (MeshNode) -> Unit = onMeshNodeClick,
    onTriggerSpiderfy: (GeoPoint, List<MeshNode>, List<SpiderfySpoke>) -> Unit = { _, _, _ -> },
    onUpdateSpiderfySpokes: (List<SpiderfySpoke>) -> Unit = {},
    onDismissSpiderfy: () -> Unit = {},
    onMapCoordinateTap: (Double, Double) -> Unit = { _, _ -> },
    onMapOrNodeTapped: ((Double, Double, MeshNode?) -> Unit)? = null,
    onPinDragStart: (WorkspaceMode) -> Unit = {},
    onTxDragEnd: (Double, Double) -> Unit = { _, _ -> },
    onRxDragEnd: (Double, Double) -> Unit = { _, _ -> },
    onEndpointPinTap: (RfPinEndpoint) -> Unit = {},
    onCandidatePinTap: (Int) -> Unit = {},
    onObstructionPinTap: (String) -> Unit = {},
    onStartupZoomStarted: () -> Unit = {},
    onSaveCameraState: (Double, Double, Double, Float) -> Unit = { _, _, _, _ -> },
    onLiveCameraMetricsChange: (Double, Float) -> Unit = { _, _ -> },
    onVisibleBoundsChange: (Double, Double, Double, Double) -> Unit = { _, _, _, _ -> },
    onMapViewReady: (MapView?) -> Unit = {},
    liveTravelTelemetry: LiveTravelTelemetry = LiveTravelTelemetry(),
    cameraFollowMode: CameraFollowMode = CameraFollowMode.FREE_PAN,
    onUserPanGesture: () -> Unit = {},
    onDriveTestSegmentTap: (SurveyTrailPoint) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var mapViewRef by remember { mutableStateOf<MapView?>(null) }
    var lastAppliedLayer by remember { mutableStateOf<MapBaseLayer?>(null) }
    var lastOverlayFingerprint by remember { mutableStateOf(0) }
    var lastHandledFitId by remember { mutableStateOf(0L) }
    var lastHandledTracerouteFitId by remember { mutableStateOf(0L) }
    var lastHandledCenterFocusId by remember { mutableStateOf(0L) }
    var lastFittedViewshedResult by remember { mutableStateOf<ViewshedResult?>(viewshedResult) }
    var lastFittedBridgeResult by remember { mutableStateOf<BridgeResult?>(bridgeResult) }
    var lastFittedLidarResult by remember { mutableStateOf<LidarViewshedResult?>(lidarResult) }
    var liveMapZoom by remember { mutableDoubleStateOf(savedCameraZoom ?: STARTUP_TARGET_ZOOM) }
    var lastSpiderfyZoom by remember { mutableDoubleStateOf(savedCameraZoom ?: STARTUP_TARGET_ZOOM) }
    var lastFollowMode by remember { mutableStateOf(CameraFollowMode.FREE_PAN) }
    var touchDownX by remember { mutableFloatStateOf(0f) }
    var touchDownY by remember { mutableFloatStateOf(0f) }

    val dragController = remember { RfPinDragController() }
    val overlayPool = remember { CrispOverlayPool() }
    val hybridOverlayHolder = remember(context) { HybridOverlayHolder(context.applicationContext) }

    val currentMode by rememberUpdatedState(mode)
    val currentNodes by rememberUpdatedState(nodes)
    val currentConnectedRadioNodeNum by rememberUpdatedState(connectedRadioNodeNum)
    val currentSpiderfiedCluster by rememberUpdatedState(spiderfiedCluster)
    val currentIsMeasureMode by rememberUpdatedState(isMeasureMode)
    val currentMeasureAnchorA by rememberUpdatedState(measureAnchorA)
    val currentMeasureAnchorB by rememberUpdatedState(measureAnchorB)
    val currentIsLosMode by rememberUpdatedState(isLosMode)
    val currentLosPointA by rememberUpdatedState(losPointA)
    val currentLosPointB by rememberUpdatedState(losPointB)
    val currentIsAddNodeMode by rememberUpdatedState(isAddNodeMode)
    val currentIsRfPlacementArmed by rememberUpdatedState(isRfPlacementArmed)
    val currentOnMapTap by rememberUpdatedState(onMapCoordinateTap)
    val currentOnMapOrNodeTapped by rememberUpdatedState(onMapOrNodeTapped)
    val currentOnPinDragStart by rememberUpdatedState(onPinDragStart)
    val currentOnTxDragEnd by rememberUpdatedState(onTxDragEnd)
    val currentOnRxDragEnd by rememberUpdatedState(onRxDragEnd)
    val currentOnEndpointPinTap by rememberUpdatedState(onEndpointPinTap)
    val currentOnMeshNodeClick by rememberUpdatedState(onMeshNodeClick)
    val currentOnSightlineClick by rememberUpdatedState(onSightlineClick)
    val currentOnRfNodeTap by rememberUpdatedState(onRfNodeTap)
    val currentOnTriggerSpiderfy by rememberUpdatedState(onTriggerSpiderfy)
    val currentOnUpdateSpiderfySpokes by rememberUpdatedState(onUpdateSpiderfySpokes)
    val currentOnDismissSpiderfy by rememberUpdatedState(onDismissSpiderfy)
    val currentOnCandidateTap by rememberUpdatedState(onCandidatePinTap)
    val currentOnObstructionTap by rememberUpdatedState(onObstructionPinTap)
    val currentHasStartedStartupZoom by rememberUpdatedState(hasStartedStartupZoom)
    val currentOnStartupZoomStarted by rememberUpdatedState(onStartupZoomStarted)
    val currentOnSaveCameraState by rememberUpdatedState(onSaveCameraState)
    val currentOnLiveCameraMetricsChange by rememberUpdatedState(onLiveCameraMetricsChange)
    val currentOnVisibleBoundsChange by rememberUpdatedState(onVisibleBoundsChange)
    val currentOnMapViewReady by rememberUpdatedState(onMapViewReady)
    val currentCameraFollowMode by rememberUpdatedState(cameraFollowMode)
    val currentOnUserPanGesture by rememberUpdatedState(onUserPanGesture)
    val currentOnDriveTestSegmentTap by rememberUpdatedState(onDriveTestSegmentTap)

    DisposableEffect(hybridOverlayHolder) {
        onDispose {
            overlayPool.dispose()
            hybridOverlayHolder.dispose()
        }
    }

    DisposableEffect(mapViewRef) {
        currentOnMapViewReady(mapViewRef)
        onDispose {
            currentOnMapViewReady(null)
        }
    }

    RfMapLifecycleEffect(lifecycleOwner = lifecycleOwner, mapView = mapViewRef)

    Box(modifier = modifier.clipToBounds()) {
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(0f),
            factory = { context ->
                Configuration.getInstance().userAgentValue = context.packageName
                MapView(context).apply {
                    clipToPadding = true
                    clipChildren = true
                    setTileSource(rfMapTileSource(baseLayer))
                    applyTilesOverlayStyle(this, baseLayer)
                    lastAppliedLayer = baseLayer
                    setMultiTouchControls(true)
                    zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
                    isTilesScaledToDpi = true
                    minZoomLevel = 3.0
                    maxZoomLevel = 19.0
                    mapOrientation = savedCameraBearingDeg

                    when {
                        savedCameraLat != null && savedCameraLon != null && savedCameraZoom != null -> {
                            controller.setZoom(savedCameraZoom)
                            controller.setCenter(GeoPoint(savedCameraLat, savedCameraLon))
                        }
                        mode == WorkspaceMode.MESH -> {
                            val initialCenter = if (startupTargetLat != null && startupTargetLon != null) {
                                GeoPoint(startupTargetLat, startupTargetLon)
                            } else {
                                BrandingRuntime.defaultMapCenter().let { GeoPoint(it.first, it.second) }
                            }
                            controller.setZoom(if (hasStartedStartupZoom) STARTUP_TARGET_ZOOM else STARTUP_INITIAL_ZOOM)
                            controller.setCenter(initialCenter)
                        }
                        else -> {
                            val isLidarViewshed = mode == WorkspaceMode.VIEWSHED && viewshedRangePreset.isLidar
                            val txLat = when (mode) {
                                WorkspaceMode.VIEWSHED -> if (isLidarViewshed) lidarTxLat else viewshedTxLat
                                WorkspaceMode.BRIDGE -> bridgeTxLat
                                WorkspaceMode.MESH, WorkspaceMode.TELEMETRY, WorkspaceMode.OPS -> null
                            }
                            val txLon = when (mode) {
                                WorkspaceMode.VIEWSHED -> if (isLidarViewshed) lidarTxLon else viewshedTxLon
                                WorkspaceMode.BRIDGE -> bridgeTxLon
                                WorkspaceMode.MESH, WorkspaceMode.TELEMETRY, WorkspaceMode.OPS -> null
                            }
                            val rxLat = when (mode) {
                                WorkspaceMode.VIEWSHED -> if (isLidarViewshed) null else viewshedRxLat
                                WorkspaceMode.BRIDGE -> bridgeRxLat
                                WorkspaceMode.MESH, WorkspaceMode.TELEMETRY, WorkspaceMode.OPS -> null
                            }
                            val rxLon = when (mode) {
                                WorkspaceMode.VIEWSHED -> if (isLidarViewshed) null else viewshedRxLon
                                WorkspaceMode.BRIDGE -> bridgeRxLon
                                WorkspaceMode.MESH, WorkspaceMode.TELEMETRY, WorkspaceMode.OPS -> null
                            }
                            controller.setZoom(if (isLidarViewshed) 16.0 else 10.5)
                            controller.setCenter(resolveInitialRfMapCenter(txLat, txLon, rxLat, rxLon, nodes))
                        }
                    }

                    addMapListener(object : MapListener {
                        override fun onScroll(event: ScrollEvent?): Boolean {
                            val zoomNow = zoomLevelDouble
                            liveMapZoom = zoomNow
                            currentOnLiveCameraMetricsChange(zoomNow, mapOrientation)
                            boundingBox.let { box ->
                                currentOnVisibleBoundsChange(box.lonWest, box.latSouth, box.lonEast, box.latNorth)
                            }
                            if (currentHasStartedStartupZoom || currentMode != WorkspaceMode.MESH) {
                                val center = mapCenter
                                currentOnSaveCameraState(
                                    center.latitude,
                                    center.longitude,
                                    zoomNow,
                                    mapOrientation
                                )
                            }
                            return false
                        }

                        override fun onZoom(event: ZoomEvent?): Boolean {
                            val zoomNow = zoomLevelDouble
                            liveMapZoom = zoomNow
                            currentOnLiveCameraMetricsChange(zoomNow, mapOrientation)
                            boundingBox.let { box ->
                                currentOnVisibleBoundsChange(box.lonWest, box.latSouth, box.lonEast, box.latNorth)
                            }
                            if (currentHasStartedStartupZoom || currentMode != WorkspaceMode.MESH) {
                                val center = mapCenter
                                currentOnSaveCameraState(
                                    center.latitude,
                                    center.longitude,
                                    zoomNow,
                                    mapOrientation
                                )
                            }
                            val activeSpiderfy = currentSpiderfiedCluster
                            if (activeSpiderfy != null && abs(zoomNow - lastSpiderfyZoom) > 0.02) {
                                lastSpiderfyZoom = zoomNow
                                post {
                                    val latestSpiderfy = currentSpiderfiedCluster
                                    if (isAttachedToWindow && latestSpiderfy != null) {
                                        val pKeys = buildSet {
                                            currentMeasureAnchorA?.let { add(it.stableKey) }
                                            currentMeasureAnchorB?.let { add(it.stableKey) }
                                            currentLosPointA?.node?.let { add(it.stableKey) }
                                            currentLosPointB?.node?.let { add(it.stableKey) }
                                        }
                                        val reprojected = SpiderfyController.computeSpokesForMapView(
                                            mapView = this@apply,
                                            anchor = latestSpiderfy.anchorLatLng,
                                            nodes = latestSpiderfy.nodes,
                                            connectedRadioNodeNum = currentConnectedRadioNodeNum,
                                            priorityKeys = pKeys
                                        )
                                        currentOnUpdateSpiderfySpokes(reprojected)
                                    }
                                }
                            }
                            return false
                        }
                    })

                    val touchSlopPx = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
                    setOnTouchListener { _, event ->
                        if (currentCameraFollowMode != CameraFollowMode.FREE_PAN) {
                            when (event.actionMasked) {
                                MotionEvent.ACTION_DOWN -> {
                                    touchDownX = event.x
                                    touchDownY = event.y
                                }
                                MotionEvent.ACTION_POINTER_DOWN -> {
                                    currentOnUserPanGesture()
                                }
                                MotionEvent.ACTION_MOVE -> {
                                    if (event.pointerCount > 1 ||
                                        hypot(event.x - touchDownX, event.y - touchDownY) > touchSlopPx
                                    ) {
                                        currentOnUserPanGesture()
                                    }
                                }
                            }
                        }
                        false
                    }

                    currentOnLiveCameraMetricsChange(zoomLevelDouble, mapOrientation)
                    mapViewRef = this
                }
            },
            update = { mapView ->
                if (lastAppliedLayer != baseLayer) {
                    mapView.setTileSource(rfMapTileSource(baseLayer))
                    applyTilesOverlayStyle(mapView, baseLayer)
                    lastAppliedLayer = baseLayer
                    mapView.invalidate()
                }
                currentOnLiveCameraMetricsChange(mapView.zoomLevelDouble, mapView.mapOrientation)

                val isLidarViewshed = mode == WorkspaceMode.VIEWSHED && viewshedRangePreset.isLidar
                val showContinuityOverlays = overlayContinuityMode == OverlayContinuityMode.KEEP_NODEDB_WITH_RF
                val activeTxPoint: GeoPoint?
                val activeRxPoint: GeoPoint?
                when (mode) {
                    WorkspaceMode.MESH -> {
                        // Home map stays clean. LOS pins appear only while that tool is active.
                        if (isLosMode) {
                            activeTxPoint = if (dragController.draggingTarget == RfPinEndpoint.TX) {
                                dragController.txPosition
                            } else losPointA?.let { GeoPoint(it.latitude, it.longitude) }
                            activeRxPoint = if (dragController.draggingTarget == RfPinEndpoint.RX) {
                                dragController.rxPosition
                            } else losPointB?.let { GeoPoint(it.latitude, it.longitude) }
                        } else {
                            activeTxPoint = null
                            activeRxPoint = null
                        }
                    }
                    WorkspaceMode.TELEMETRY, WorkspaceMode.OPS -> {
                        activeTxPoint = null
                        activeRxPoint = null
                    }
                    WorkspaceMode.VIEWSHED -> {
                        if (isLidarViewshed) {
                            activeTxPoint = if (dragController.draggingTarget == RfPinEndpoint.TX) {
                                dragController.txPosition
                            } else if (lidarTxLat != null && lidarTxLon != null) {
                                GeoPoint(lidarTxLat, lidarTxLon)
                            } else null
                            activeRxPoint = null
                        } else {
                            activeTxPoint = if (dragController.draggingTarget == RfPinEndpoint.TX) {
                                dragController.txPosition
                            } else if (viewshedTxLat != null && viewshedTxLon != null) {
                                GeoPoint(viewshedTxLat, viewshedTxLon)
                            } else null
                            activeRxPoint = if (dragController.draggingTarget == RfPinEndpoint.RX) {
                                dragController.rxPosition
                            } else if (viewshedRxLat != null && viewshedRxLon != null) {
                                GeoPoint(viewshedRxLat, viewshedRxLon)
                            } else null
                        }
                    }
                    WorkspaceMode.BRIDGE -> {
                        activeTxPoint = if (dragController.draggingTarget == RfPinEndpoint.TX) {
                            dragController.txPosition
                        } else if (bridgeTxLat != null && bridgeTxLon != null) {
                            GeoPoint(bridgeTxLat, bridgeTxLon)
                        } else null
                        activeRxPoint = if (dragController.draggingTarget == RfPinEndpoint.RX) {
                            dragController.rxPosition
                        } else if (bridgeRxLat != null && bridgeRxLon != null) {
                            GeoPoint(bridgeRxLat, bridgeRxLon)
                        } else null
                    }
                }

                val overlayFingerprint = listOf(
                    mode,
                    nodes.size,
                    nodes.hashCode(),
                    selfNode?.stableKey,
                    overlayContinuityMode,
                    isNeighborLinksEnabled,
                    directedNeighborEdges.hashCode(),
                    surveyTrailPoints.size,
                    plotDriveTestOnMap,
                    communityCoverageCells.size,
                    showCommunityCoverage,
                    activeTraceroute?.timestampMs,
                    meshWaypoints.hashCode(),
                    viewshedResult,
                    bridgeResult,
                    lidarResult,
                    spiderfiedCluster,
                    pinnedGpsTrackPoints.size,
                    isChUtilHeatmapEnabled,
                    activeTxPoint,
                    activeRxPoint,
                    baseLayer,
                    dragController.draggingTarget
                ).hashCode()
                val skipOverlayRebuild =
                    dragController.draggingTarget == null &&
                    overlayFingerprint == lastOverlayFingerprint &&
                    mapView.overlays.isNotEmpty()
                if (skipOverlayRebuild) {
                    mapView.invalidate()
                } else {
                lastOverlayFingerprint = overlayFingerprint

                mapView.overlays.clear()
                if (dragController.draggingTarget == null) {
                    dragController.txPosition = activeTxPoint
                    dragController.rxPosition = activeRxPoint
                }
                dragController.connectingLine = null

                mapView.overlays.add(
                    MapEventsOverlay(object : MapEventsReceiver {
                        override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                            val hadSpiderfy = currentSpiderfiedCluster != null
                            if (hadSpiderfy) {
                                currentOnDismissSpiderfy()
                            }
                            if (currentIsRfPlacementArmed) {
                                val unified = currentOnMapOrNodeTapped
                                if (unified != null) {
                                    unified(p.latitude, p.longitude, null)
                                } else {
                                    currentOnMapTap(p.latitude, p.longitude)
                                }
                                return true
                            }
                            if (currentMode == WorkspaceMode.MESH && (currentIsLosMode || currentIsAddNodeMode)) {
                                currentOnMapTap(p.latitude, p.longitude)
                                return true
                            }
                            return hadSpiderfy
                        }

                        override fun longPressHelper(p: GeoPoint): Boolean = false
                    })
                )

                if (baseLayer == MapBaseLayer.ESRI_HYBRID) {
                    mapView.overlays.addAll(hybridOverlayHolder.getOverlays())
                }

                // Drive-test RF breadcrumb trail & live travel heading cone render strictly beneath
                // node pins, clusters, spiderfy spokes, sightlines, and TX/RX pins across all map modes.
                if (showCommunityCoverage && communityCoverageCells.isNotEmpty()) {
                    mapView.overlays.add(CommunityCoverageOverlay(communityCoverageCells))
                }
                if (plotDriveTestOnMap && surveyTrailPoints.size >= 2) {
                    mapView.overlays.add(
                        DriveTestTrailOverlay(
                            points = surveyTrailPoints,
                            onSegmentTap = { tappedPoint -> currentOnDriveTestSegmentTap(tappedPoint) }
                        )
                    )
                }
                if (liveTravelTelemetry.hasValidPosition &&
                    liveTravelTelemetry.trackingMode != LocationTrackingMode.RADIO_GPS_ONLY &&
                    (liveTravelTelemetry.isInActiveTravel || liveTravelTelemetry.speedMps > 0.4f)
                ) {
                    mapView.overlays.add(
                        LiveHeadingConeOverlay(
                            latitude = liveTravelTelemetry.latitude!!,
                            longitude = liveTravelTelemetry.longitude!!,
                            bearingDeg = liveTravelTelemetry.bearingDeg,
                            accuracyMeters = liveTravelTelemetry.horizontalAccuracyMeters
                        )
                    )
                }

                val activePoolKeys = HashSet<String>()
                when (mode) {
                    WorkspaceMode.MESH, WorkspaceMode.TELEMETRY, WorkspaceMode.OPS -> {
                        val effectiveZoom = if (mapView.zoomLevelDouble > 0.0) {
                            mapView.zoomLevelDouble
                        } else {
                            liveMapZoom
                        }
                        addMeshMapOverlays(
                            context = mapView.context,
                            mapView = mapView,
                            overlayPool = overlayPool,
                            activePoolKeys = activePoolKeys,
                            nodes = nodes,
                            selfNode = selfNode,
                            showRfSightlines = showRfSightlines,
                            isMeasureMode = isMeasureMode,
                            measureAnchorA = measureAnchorA,
                            measureAnchorB = measureAnchorB,
                            isLosMode = isLosMode,
                            losPointA = losPointA,
                            losPointB = losPointB,
                            losResult = losResult,
                            savedViewshedLayers = savedViewshedLayers,
                            viewshedOverlayOpacity = overlayOpacity,
                            aggregateCoverageResult = aggregateCoverageResult,
                            isAggregateCoverageEnabled = isAggregateCoverageEnabled,
                            sightlineFresnelResults = sightlineFresnelResults,
                            sightlineDiagnostics = sightlineDiagnostics,
                            currentZoom = effectiveZoom,
                            connectedRadioNodeNum = connectedRadioNodeNum,
                            spiderfiedCluster = spiderfiedCluster,
                            onClusterClick = { cluster ->
                                if (currentIsRfPlacementArmed) {
                                    currentOnDismissSpiderfy()
                                    val singleNode = cluster.nodes.singleOrNull()?.takeIf { it.hasValidGps }
                                    val unified = currentOnMapOrNodeTapped
                                    if (unified != null) {
                                        if (singleNode != null) {
                                            unified(singleNode.latitude!!, singleNode.longitude!!, singleNode)
                                        } else {
                                            unified(cluster.center.latitude, cluster.center.longitude, null)
                                        }
                                    } else if (singleNode != null) {
                                        currentOnRfNodeTap(singleNode)
                                    } else {
                                        currentOnMapTap(cluster.center.latitude, cluster.center.longitude)
                                    }
                                } else {
                                    val zoomNow = mapView.zoomLevelDouble
                                    when (val action = SpiderfyController.decideClusterTapAction(cluster, zoomNow)) {
                                        is ClusterTapAction.ZoomToCluster -> {
                                            currentOnDismissSpiderfy()
                                            mapView.controller.animateTo(action.center, action.zoom, 420L)
                                        }
                                        is ClusterTapAction.SpiderfyCluster -> {
                                            lastSpiderfyZoom = zoomNow
                                            val pKeys = buildSet {
                                                currentMeasureAnchorA?.let { add(it.stableKey) }
                                                currentMeasureAnchorB?.let { add(it.stableKey) }
                                                currentLosPointA?.node?.let { add(it.stableKey) }
                                                currentLosPointB?.node?.let { add(it.stableKey) }
                                            }
                                            val spokes = SpiderfyController.computeSpokesForMapView(
                                                mapView = mapView,
                                                anchor = action.anchor,
                                                nodes = action.nodes,
                                                connectedRadioNodeNum = currentConnectedRadioNodeNum,
                                                priorityKeys = pKeys
                                            )
                                            currentOnTriggerSpiderfy(action.anchor, action.nodes, spokes)
                                        }
                                    }
                                }
                            },
                            onSpiderfiedNodeClick = { node ->
                                currentOnDismissSpiderfy()
                                if (currentIsRfPlacementArmed) {
                                    val lat = node.latitude
                                    val lon = node.longitude
                                    val unified = currentOnMapOrNodeTapped
                                    if (unified != null && lat != null && lon != null) {
                                        unified(lat, lon, node)
                                    } else {
                                        currentOnRfNodeTap(node)
                                    }
                                } else {
                                    currentOnMeshNodeClick(node)
                                }
                            },
                            onNodeClick = { node ->
                                if (currentIsRfPlacementArmed) {
                                    currentOnDismissSpiderfy()
                                    val lat = node.latitude
                                    val lon = node.longitude
                                    val unified = currentOnMapOrNodeTapped
                                    if (unified != null && lat != null && lon != null) {
                                        unified(lat, lon, node)
                                    } else {
                                        currentOnRfNodeTap(node)
                                    }
                                } else {
                                    val lat = node.latitude
                                    val lon = node.longitude
                                    val canDisambiguate = !currentIsLosMode && !currentIsMeasureMode && !currentIsAddNodeMode &&
                                        lat != null && lon != null
                                    if (canDisambiguate) {
                                        val zoomNow = mapView.zoomLevelDouble
                                        val pKeys = buildSet {
                                            currentMeasureAnchorA?.let { add(it.stableKey) }
                                            currentMeasureAnchorB?.let { add(it.stableKey) }
                                            currentLosPointA?.node?.let { add(it.stableKey) }
                                            currentLosPointB?.node?.let { add(it.stableKey) }
                                        }
                                        val anchor = GeoPoint(lat!!, lon!!)
                                        val hits = SpiderfyController.findOverlappingNodesWithinTouchRadius(
                                            anchorGeo = anchor,
                                            nodes = currentNodes,
                                            zoomLevel = zoomNow,
                                            connectedRadioNodeNum = currentConnectedRadioNodeNum,
                                            priorityKeys = pKeys
                                        )
                                        if (hits.size >= 2) {
                                            lastSpiderfyZoom = zoomNow
                                            val spokes = SpiderfyController.computeSpokesForMapView(
                                                mapView = mapView,
                                                anchor = anchor,
                                                nodes = hits,
                                                connectedRadioNodeNum = currentConnectedRadioNodeNum,
                                                priorityKeys = pKeys
                                            )
                                            currentOnTriggerSpiderfy(anchor, hits, spokes)
                                        } else {
                                            currentOnDismissSpiderfy()
                                            currentOnMeshNodeClick(node)
                                        }
                                    } else {
                                        currentOnDismissSpiderfy()
                                        currentOnMeshNodeClick(node)
                                    }
                                }
                            },
                            onSightlineClick = { node ->
                                currentOnDismissSpiderfy()
                                if (currentIsRfPlacementArmed) {
                                    val lat = node.latitude
                                    val lon = node.longitude
                                    val unified = currentOnMapOrNodeTapped
                                    if (unified != null && lat != null && lon != null) {
                                        unified(lat, lon, node)
                                    } else {
                                        currentOnRfNodeTap(node)
                                    }
                                } else {
                                    currentOnSightlineClick(node)
                                }
                            },
                            activeTxPoint = activeTxPoint,
                            activeRxPoint = activeRxPoint,
                            dragController = dragController,
                            onEndpointPinTap = { endpoint -> currentOnEndpointPinTap(endpoint) },
                            isRfPlacementArmed = currentIsRfPlacementArmed,
                            onArmedCoordinateTap = { lat, lon ->
                                currentOnDismissSpiderfy()
                                val unified = currentOnMapOrNodeTapped
                                if (unified != null) {
                                    unified(lat, lon, null)
                                } else {
                                    currentOnMapTap(lat, lon)
                                }
                            },
                            isChUtilHeatmapEnabled = isChUtilHeatmapEnabled && mode == WorkspaceMode.MESH,
                            chUtilHeatmapMetric = chUtilHeatmapMetric,
                            chUtilHeatmapTimeMode = chUtilHeatmapTimeMode,
                            chUtilPeak1hByNodeNum = chUtilPeak1hByNodeNum,
                            isNeighborLinksEnabled = isNeighborLinksEnabled && mode == WorkspaceMode.MESH,
                            directedNeighborEdges = directedNeighborEdges,
                            isTerrainGridEnabled = isTerrainGridEnabled
                        )
                    }
                    WorkspaceMode.VIEWSHED -> {
                        if (isTerrainGridEnabled) {
                            mapView.overlays.add(TerrainGridOverlay())
                        }
                        if (isLidarViewshed) {
                            addLidarStreetOverlays(
                                context = mapView.context,
                                mapView = mapView,
                                dragController = dragController,
                                overlayPool = overlayPool,
                                activePoolKeys = activePoolKeys,
                                activeTxPoint = activeTxPoint,
                                radiusMeters = lidarRadiusMeters,
                                existingNodes = nodes,
                                showNodeDbAndSavedLayers = showContinuityOverlays,
                                currentResult = lidarResult,
                                overlayOpacity = overlayOpacity,
                                onEndpointPinTap = { endpoint -> currentOnEndpointPinTap(endpoint) },
                                onNodeTap = { node ->
                                    val lat = node.latitude
                                    val lon = node.longitude
                                    val unified = currentOnMapOrNodeTapped
                                    if (currentIsRfPlacementArmed && unified != null && lat != null && lon != null) {
                                        unified(lat, lon, node)
                                    } else {
                                        currentOnRfNodeTap(node)
                                    }
                                }
                            )
                        } else {
                            addViewshedOverlays(
                                context = mapView.context,
                                mapView = mapView,
                                dragController = dragController,
                                overlayPool = overlayPool,
                                activePoolKeys = activePoolKeys,
                                activeTxPoint = activeTxPoint,
                                activeRxPoint = activeRxPoint,
                                radiusKm = viewshedRadiusKm,
                                existingNodes = nodes,
                                showNodeDbAndSavedLayers = showContinuityOverlays,
                                currentResult = viewshedResult,
                                rxLinkResult = viewshedRxLinkResult,
                                pinnedSnapshot = viewshedPinnedSnapshot,
                                showSnapshotOnMap = viewshedShowSnapshotOnMap,
                                savedLayers = savedViewshedLayers,
                                overlayOpacity = overlayOpacity,
                                onEndpointPinTap = { endpoint -> currentOnEndpointPinTap(endpoint) },
                                onNodeTap = { node ->
                                    val lat = node.latitude
                                    val lon = node.longitude
                                    val unified = currentOnMapOrNodeTapped
                                    if (currentIsRfPlacementArmed && unified != null && lat != null && lon != null) {
                                        unified(lat, lon, node)
                                    } else {
                                        currentOnRfNodeTap(node)
                                    }
                                }
                            )
                        }
                    }
                    WorkspaceMode.BRIDGE -> {
                        if (isTerrainGridEnabled) {
                            mapView.overlays.add(TerrainGridOverlay())
                        }
                        addBridgeOverlays(
                            context = mapView.context,
                            mapView = mapView,
                            dragController = dragController,
                            overlayPool = overlayPool,
                            activePoolKeys = activePoolKeys,
                            activeTxPoint = activeTxPoint,
                            activeRxPoint = activeRxPoint,
                            radiusKm = bridgeRadiusKm,
                            existingNodes = nodes,
                            showNodeDbAndSavedLayers = showContinuityOverlays,
                            savedLayers = savedViewshedLayers,
                            currentResult = bridgeResult,
                            selectedCandidateIndex = bridgeSelectedCandidateIndex,
                            obstructions = bridgeObstructions,
                            selectedObstructionId = bridgeSelectedObstructionId,
                            overlayOpacity = overlayOpacity,
                            liveDirectHop = bridgeLiveDirectHop,
                            scrubbedProfileSample = bridgeScrubbedProfileSample,
                            onEndpointPinTap = { endpoint -> currentOnEndpointPinTap(endpoint) },
                            onNodeTap = { node ->
                                val lat = node.latitude
                                val lon = node.longitude
                                val unified = currentOnMapOrNodeTapped
                                if (currentIsRfPlacementArmed && unified != null && lat != null && lon != null) {
                                    unified(lat, lon, node)
                                } else {
                                    currentOnRfNodeTap(node)
                                }
                            },
                            onCandidateTap = { idx -> currentOnCandidateTap(idx) },
                            onObstructionTap = { obsId -> currentOnObstructionTap(obsId) },
                            previewCandidateIndex = bridgePreviewCandidateIndex,
                            isRfPlacementArmed = currentIsRfPlacementArmed,
                            onArmedCoordinateTap = { lat, lon ->
                                val unified = currentOnMapOrNodeTapped
                                if (unified != null) {
                                    unified(lat, lon, null)
                                } else {
                                    currentOnMapTap(lat, lon)
                                }
                            }
                        )
                    }
                }
                overlayPool.pruneExcept(activePoolKeys)

                if (pinnedGpsTrackPoints.isNotEmpty()) {
                    addGpsTrackAndHeatmapOverlays(
                        context = mapView.context,
                        mapView = mapView,
                        points = pinnedGpsTrackPoints,
                        showHeatmap = true
                    )
                }

                if (meshWaypoints.isNotEmpty()) {
                    addWaypointOverlays(mapView, meshWaypoints)
                }

                if (showTracerouteOverlays && activeTraceroute != null && (mode == WorkspaceMode.MESH || showContinuityOverlays)) {
                    addTracerouteOverlays(
                        mapView = mapView,
                        traceroute = activeTraceroute,
                        allNodes = allNodesForTraceroute,
                        selfNode = selfNode,
                        pathFilter = traceroutePathFilter,
                        fallbackOriginGps = fallbackOriginGps,
                        connectedRadioNodeNum = connectedRadioNodeNum
                    )
                }

                if (rfEndpointPinsVisibleForMode(mode) || (mode == WorkspaceMode.MESH && isLosMode)) {
                    appendTxRxEndpointOverlay(
                        context = mapView.context,
                        mapView = mapView,
                        dragController = dragController,
                        activeTxPoint = activeTxPoint,
                        activeRxPoint = activeRxPoint,
                        isPlacementArmed = currentIsRfPlacementArmed,
                        onEndpointPinTap = { endpoint -> currentOnEndpointPinTap(endpoint) }
                    )
                }

                if (mode != WorkspaceMode.MESH || isLosMode) {
                    mapView.overlays.add(
                        DirectRfPinDragOverlay(
                            controller = dragController,
                            onTxDragEnd = { lat, lon -> currentOnTxDragEnd(lat, lon) },
                            onRxDragEnd = { lat, lon -> currentOnRxDragEnd(lat, lon) },
                            onEndpointPinTap = { endpoint -> currentOnEndpointPinTap(endpoint) },
                            onDragStart = { currentOnPinDragStart(currentMode) },
                            isTxLocked = isTxLocked,
                            isRxLocked = isRxLocked,
                            isPlacementArmed = currentIsRfPlacementArmed
                        )
                    )
                }

                mapView.invalidate()
                }
            },
            onRelease = { mapView ->
                if (currentHasStartedStartupZoom || currentMode != WorkspaceMode.MESH) {
                    val center = mapView.mapCenter
                    currentOnSaveCameraState(
                        center.latitude,
                        center.longitude,
                        mapView.zoomLevelDouble,
                        mapView.mapOrientation
                    )
                }
                mapView.onPause()
                mapView.onDetach()
                if (mapViewRef === mapView) {
                    mapViewRef = null
                }
            }
        )

        Text(
            text = mapAttributionFor(baseLayer),
            color = Color(0xE6F8FAFC),
            fontSize = 12.sp,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 8.dp, bottom = 8.dp)
                .background(Color(0x99090E14))
                .padding(horizontal = 6.dp, vertical = 3.dp)
                .zIndex(2f)
        )
    }

    LaunchedEffect(startupTargetLat, startupTargetLon, hasStartedStartupZoom, mapViewRef) {
        val mapView = mapViewRef ?: return@LaunchedEffect
        val targetLat = startupTargetLat ?: return@LaunchedEffect
        val targetLon = startupTargetLon ?: return@LaunchedEffect
        if (!hasStartedStartupZoom && mode == WorkspaceMode.MESH) {
            mapView.post {
                if (mapView.isAttachedToWindow && !currentHasStartedStartupZoom) {
                    currentOnStartupZoomStarted()
                    mapView.controller.animateTo(
                        GeoPoint(targetLat, targetLon),
                        STARTUP_TARGET_ZOOM,
                        STARTUP_ZOOM_DURATION_MS
                    )
                }
            }
        }
    }

    LaunchedEffect(fitBoundsRequestId, nodes, mapViewRef) {
        val mapView = mapViewRef ?: return@LaunchedEffect
        if (fitBoundsRequestId > 0L && fitBoundsRequestId != lastHandledFitId) {
            val gpsPoints = nodes.mapNotNull { node ->
                val lat = node.latitude
                val lon = node.longitude
                if (lat != null && lon != null) GeoPoint(lat, lon) else null
            }
            if (gpsPoints.isNotEmpty()) {
                lastHandledFitId = fitBoundsRequestId
                mapView.post {
                    if (mapView.isAttachedToWindow && mapView.width > 0 && mapView.height > 0) {
                        fitMapToPoints(mapView, gpsPoints)
                    }
                }
            }
        }
    }

    LaunchedEffect(
        fitTracerouteRequestId,
        activeTraceroute,
        allNodesForTraceroute,
        selfNode,
        fallbackOriginGps,
        connectedRadioNodeNum,
        mapViewRef
    ) {
        val mapView = mapViewRef ?: return@LaunchedEffect
        val trace = activeTraceroute ?: return@LaunchedEffect
        if (fitTracerouteRequestId > 0L && fitTracerouteRequestId != lastHandledTracerouteFitId) {
            val geometry = resolveTracerouteGeometry(
                traceroute = trace,
                allNodes = allNodesForTraceroute,
                selfNode = selfNode,
                fallbackOriginGps = fallbackOriginGps,
                connectedRadioNodeNum = connectedRadioNodeNum
            )
            if (geometry.allGpsPoints.isNotEmpty()) {
                var attempts = 0
                while (attempts < 16 && (!mapView.isAttachedToWindow || mapView.width <= 0 || mapView.height <= 0)) {
                    kotlinx.coroutines.delay(32L)
                    attempts++
                }
                if (mapView.isAttachedToWindow && mapView.width > 0 && mapView.height > 0) {
                    lastHandledTracerouteFitId = fitTracerouteRequestId
                    mapView.post {
                        if (mapView.isAttachedToWindow && mapView.width > 0 && mapView.height > 0) {
                            fitTracerouteToPoints(mapView, geometry.allGpsPoints)
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(centerFocusRequestId, mapViewRef) {
        val mapView = mapViewRef ?: return@LaunchedEffect
        val targetLat = centerFocusLat ?: return@LaunchedEffect
        val targetLon = centerFocusLon ?: return@LaunchedEffect
        if (centerFocusRequestId > 0L && centerFocusRequestId != lastHandledCenterFocusId) {
            lastHandledCenterFocusId = centerFocusRequestId
            val targetPoint = GeoPoint(targetLat, targetLon)
            val minZoom = centerFocusMinZoom
            mapView.post {
                if (mapView.isAttachedToWindow) {
                    if (minZoom != null && mapView.zoomLevelDouble < minZoom) {
                        mapView.controller.animateTo(targetPoint, minZoom, 450L)
                    } else {
                        mapView.controller.animateTo(targetPoint)
                    }
                }
            }
        }
    }

    LaunchedEffect(viewshedResult, mapViewRef) {
        val mapView = mapViewRef ?: return@LaunchedEffect
        if (viewshedResult != null && viewshedResult != lastFittedViewshedResult) {
            lastFittedViewshedResult = viewshedResult
            zoomMapToBoundsSafely(
                mapView = mapView,
                northLat = viewshedResult.northLat,
                eastLon = viewshedResult.eastLon,
                southLat = viewshedResult.southLat,
                westLon = viewshedResult.westLon
            )
        }
    }

    LaunchedEffect(bridgeResult, mapViewRef) {
        val mapView = mapViewRef ?: return@LaunchedEffect
        if (bridgeResult != null && bridgeResult != lastFittedBridgeResult) {
            lastFittedBridgeResult = bridgeResult
            zoomMapToBoundsSafely(
                mapView = mapView,
                northLat = bridgeResult.northLat,
                eastLon = bridgeResult.eastLon,
                southLat = bridgeResult.southLat,
                westLon = bridgeResult.westLon
            )
        }
    }

    LaunchedEffect(lidarResult, mapViewRef) {
        val mapView = mapViewRef ?: return@LaunchedEffect
        if (lidarResult != null && lidarResult != lastFittedLidarResult) {
            lastFittedLidarResult = lidarResult
            zoomMapToBoundsSafely(
                mapView = mapView,
                northLat = lidarResult.northLat,
                eastLon = lidarResult.eastLon,
                southLat = lidarResult.southLat,
                westLon = lidarResult.westLon
            )
        }
    }

    LaunchedEffect(bridgeSelectedObstructionId, bridgeObstructionFocusNonce, mapViewRef) {
        if (mode != WorkspaceMode.BRIDGE) return@LaunchedEffect
        val mapView = mapViewRef ?: return@LaunchedEffect
        val obsId = bridgeSelectedObstructionId ?: return@LaunchedEffect
        val target = bridgeObstructions.firstOrNull { it.id == obsId } ?: return@LaunchedEffect
        val targetPoint = GeoPoint(target.point.latitude, target.point.longitude)
        if (mapView.zoomLevelDouble < 13.0) {
            mapView.controller.animateTo(targetPoint, 13.0, 450L)
        } else {
            mapView.controller.animateTo(targetPoint)
        }
    }

    LaunchedEffect(
        cameraFollowMode,
        liveTravelTelemetry.latitude,
        liveTravelTelemetry.longitude,
        liveTravelTelemetry.bearingDeg,
        mapViewRef
    ) {
        val mapView = mapViewRef ?: return@LaunchedEffect
        when (cameraFollowMode) {
            CameraFollowMode.FREE_PAN -> {
                lastFollowMode = CameraFollowMode.FREE_PAN
            }
            CameraFollowMode.FOLLOW_NORTH_UP -> {
                val entering = lastFollowMode != CameraFollowMode.FOLLOW_NORTH_UP
                lastFollowMode = CameraFollowMode.FOLLOW_NORTH_UP
                if (abs(mapView.mapOrientation) > 0.1f) {
                    mapView.mapOrientation = 0f
                    mapView.invalidate()
                    currentOnLiveCameraMetricsChange(mapView.zoomLevelDouble, 0f)
                }
                val lat = liveTravelTelemetry.latitude
                val lon = liveTravelTelemetry.longitude
                if (lat != null && lon != null && liveTravelTelemetry.hasValidPosition) {
                    val targetZoom = if (entering && mapView.zoomLevelDouble < 14.5) 14.5 else mapView.zoomLevelDouble
                    mapView.controller.animateTo(GeoPoint(lat, lon), targetZoom, 450L)
                }
            }
            CameraFollowMode.DRIVE_COURSE_UP -> {
                val entering = lastFollowMode != CameraFollowMode.DRIVE_COURSE_UP
                lastFollowMode = CameraFollowMode.DRIVE_COURSE_UP
                val bearing = liveTravelTelemetry.bearingDeg
                val targetOrientation = -bearing
                mapView.mapOrientation = targetOrientation
                val targetZoom = if (entering) max(mapView.zoomLevelDouble, 16.5) else mapView.zoomLevelDouble
                val lat = liveTravelTelemetry.latitude
                val lon = liveTravelTelemetry.longitude
                if (lat != null && lon != null && liveTravelTelemetry.hasValidPosition) {
                    val (aheadLat, aheadLon) = LiveTravelTracker.destinationPoint(
                        latDeg = lat,
                        lonDeg = lon,
                        bearingDeg = bearing.toDouble(),
                        distanceMeters = 90.0
                    )
                    mapView.controller.animateTo(
                        GeoPoint(aheadLat, aheadLon),
                        targetZoom,
                        if (entering) 450L else 300L
                    )
                } else if (entering && mapView.zoomLevelDouble < 16.5) {
                    mapView.controller.setZoom(16.5)
                }
                mapView.invalidate()
                currentOnLiveCameraMetricsChange(targetZoom, targetOrientation)
            }
        }
    }
}

private fun applyTilesOverlayStyle(mapView: MapView, baseLayer: MapBaseLayer) {
    val tilesOverlay = mapView.overlayManager?.tilesOverlay ?: return
    when (baseLayer) {
        MapBaseLayer.DARK_NO_LABELS -> {
            // Desaturated monochrome dark graphite treatment so cyan/emerald/amber RF overlays pop
            val matrix = ColorMatrix().apply { setSaturation(0f) }
            tilesOverlay.setColorFilter(ColorMatrixColorFilter(matrix))
            tilesOverlay.loadingBackgroundColor = 0xFF11161D.toInt()
            tilesOverlay.loadingLineColor = 0xFF1E293B.toInt()
        }
        MapBaseLayer.VOYAGER,
        MapBaseLayer.VOYAGER_NO_LABELS,
        MapBaseLayer.POSITRON,
        MapBaseLayer.POSITRON_NO_LABELS,
        MapBaseLayer.OSM_STANDARD,
        MapBaseLayer.OPEN_TOPO,
        MapBaseLayer.ESRI_TERRAIN_RELIEF -> {
            tilesOverlay.setColorFilter(null)
            tilesOverlay.loadingBackgroundColor = 0xFFEDE8DF.toInt()
            tilesOverlay.loadingLineColor = 0xFFD4CFC4.toInt()
        }
        MapBaseLayer.DARK_MATTER,
        MapBaseLayer.ESRI_SATELLITE,
        MapBaseLayer.ESRI_HYBRID -> {
            tilesOverlay.setColorFilter(null)
            tilesOverlay.loadingBackgroundColor = 0xFF090E14.toInt()
            tilesOverlay.loadingLineColor = 0xFF1E293B.toInt()
        }
        MapBaseLayer.USGS_TOPO -> {
            tilesOverlay.setColorFilter(null)
            tilesOverlay.loadingBackgroundColor = 0xFFE8E2D4.toInt()
            tilesOverlay.loadingLineColor = 0xFFD4CFC4.toInt()
        }
    }
    if (!isCartoKeyConfigured() && (baseLayer == MapBaseLayer.DARK_MATTER || baseLayer == MapBaseLayer.DARK_NO_LABELS)) {
        val invert = ColorMatrix(
            floatArrayOf(
                -1f, 0f, 0f, 0f, 255f,
                0f, -1f, 0f, 0f, 255f,
                0f, 0f, -1f, 0f, 255f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        tilesOverlay.setColorFilter(ColorMatrixColorFilter(invert))
        tilesOverlay.loadingBackgroundColor = 0xFF090E14.toInt()
    }
}

internal fun rfEndpointPinsVisibleOnHomeMap(): Boolean = false

internal fun rfEndpointPinsVisibleForMode(mode: WorkspaceMode): Boolean =
    mode == WorkspaceMode.VIEWSHED || mode == WorkspaceMode.BRIDGE
