package us.lemesh.nodedb.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Point
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.view.MotionEvent
import androidx.core.graphics.createBitmap
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.GroundOverlay
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.Polygon
import us.lemesh.nodedb.data.AggregateCoverageResult
import us.lemesh.nodedb.data.BridgeHopEvaluation
import us.lemesh.nodedb.data.BridgeObstructionItem
import us.lemesh.nodedb.data.BridgeProfileSample
import us.lemesh.nodedb.data.BridgeResult
import us.lemesh.nodedb.data.DirectedNeighborEdgeUi
import us.lemesh.nodedb.data.DriveTestSegmentTier
import us.lemesh.nodedb.data.LayerRenderMode
import us.lemesh.nodedb.data.LidarViewshedResult
import us.lemesh.nodedb.data.LinkClassification
import us.lemesh.nodedb.data.LinkDiagnosticSummary
import us.lemesh.nodedb.data.LinkDiagnosticTier
import us.lemesh.nodedb.data.LiveTravelTracker
import us.lemesh.nodedb.data.LosAnalysisResult
import us.lemesh.nodedb.data.LosAnalyzer
import us.lemesh.nodedb.data.LosEndpoint
import us.lemesh.nodedb.data.MeshGeoUtils
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.MeshtasticBleParser
import us.lemesh.nodedb.data.NodeChUtilPeakRow
import us.lemesh.nodedb.data.RelayCandidate
import us.lemesh.nodedb.data.RfViabilityTier
import us.lemesh.nodedb.data.SavedViewshedLayer
import us.lemesh.nodedb.data.SurveyTrailPoint
import us.lemesh.nodedb.data.ViewshedPointStatus
import us.lemesh.nodedb.data.ViewshedResult
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

internal fun fitMapToPoints(mapView: MapView, points: List<GeoPoint>) {
    val validPoints = points.filter { MeshGeoUtils.isValidGps(it.latitude, it.longitude) }
    if (validPoints.isEmpty()) return
    if (validPoints.size == 1) {
        mapView.controller.animateTo(validPoints.first(), 14.0, 450L)
        return
    }
    val rawBox = BoundingBox.fromGeoPoints(validPoints)
    val latSpan = max(rawBox.latitudeSpan, 0.004)
    val lonSpan = max(rawBox.longitudeSpanWithDateLine, 0.004)
    val latPad = latSpan * 0.10
    val lonPad = lonSpan * 0.10
    val paddedBox = BoundingBox(
        (rawBox.latNorth + latPad).coerceAtMost(85.0),
        (rawBox.lonEast + lonPad).coerceAtMost(180.0),
        (rawBox.latSouth - latPad).coerceAtLeast(-85.0),
        (rawBox.lonWest - lonPad).coerceAtLeast(-180.0)
    )
    val density = mapView.context.resources.displayMetrics.density.coerceAtLeast(1f)
    val paddingPx = (48f * density).toInt()
    mapView.zoomToBoundingBox(paddedBox, true, paddingPx)
}

internal fun fitTracerouteToPoints(mapView: MapView, points: List<GeoPoint>) {
    val validPoints = points.filter { MeshGeoUtils.isValidGps(it.latitude, it.longitude) }
    if (validPoints.isEmpty()) return
    if (validPoints.size == 1) {
        mapView.controller.animateTo(validPoints.first(), 13.0, 450L)
        return
    }
    val rawBox = BoundingBox.fromGeoPoints(validPoints)
    val latCenter = (rawBox.latNorth + rawBox.latSouth) * 0.5
    val lonCenter = (rawBox.lonEast + rawBox.lonWest) * 0.5
    val halfLat = max(rawBox.latitudeSpan, 0.015) * 0.5
    val halfLon = max(rawBox.longitudeSpanWithDateLine, 0.015) * 0.5
    val latPad = halfLat * 0.24
    val lonPad = halfLon * 0.24
    val paddedBox = BoundingBox(
        (latCenter + halfLat + latPad).coerceAtMost(85.0),
        (lonCenter + halfLon + lonPad).coerceAtMost(180.0),
        (latCenter - halfLat - latPad).coerceAtLeast(-85.0),
        (lonCenter - halfLon - lonPad).coerceAtLeast(-180.0)
    )
    val density = mapView.context.resources.displayMetrics.density.coerceAtLeast(1f)
    val paddingPx = (64f * density).toInt()
    mapView.zoomToBoundingBox(paddedBox, true, paddingPx)
}

internal fun appendSavedViewshedLayers(
    mapView: MapView,
    overlayPool: CrispOverlayPool,
    activePoolKeys: MutableSet<String>,
    keyPrefix: String,
    savedLayers: List<SavedViewshedLayer>,
    overlayOpacity: Float
) {
    val layerTransparency = (1f - overlayOpacity).coerceIn(0f, 1f)
    savedLayers.asReversed().forEach { layer ->
        if (layer.isEnabled) {
            val layerField = layer.polarField
            if (layerField != null) {
                val key = "${keyPrefix}_saved_${layer.id}_${layer.renderMode.name}_${layer.tintColorArgb}"
                activePoolKeys.add(key)
                val tint = if (layer.renderMode == LayerRenderMode.TINT) layer.tintColorArgb else null
                mapView.overlays.add(
                    overlayPool.obtainOverlay(
                        key = key,
                        source = CrispOverlaySource.SingleField(polarField = layerField, tintColorArgb = tint),
                        opacity = overlayOpacity
                    )
                )
            } else {
                mapView.overlays.add(
                    GroundOverlay().apply {
                        setImage(layer.displayBitmap())
                        setPosition(
                            GeoPoint(layer.northLat, layer.westLon),
                            GeoPoint(layer.southLat, layer.eastLon)
                        )
                        setTransparency(layerTransparency)
                    }
                )
            }
        }
    }
}

internal fun addMeshMapOverlays(
    context: Context,
    mapView: MapView,
    overlayPool: CrispOverlayPool,
    activePoolKeys: MutableSet<String>,
    nodes: List<MeshNode>,
    selfNode: MeshNode?,
    showRfSightlines: Boolean,
    isMeasureMode: Boolean,
    measureAnchorA: MeshNode?,
    measureAnchorB: MeshNode?,
    isLosMode: Boolean,
    losPointA: LosEndpoint?,
    losPointB: LosEndpoint?,
    losResult: LosAnalysisResult?,
    savedViewshedLayers: List<SavedViewshedLayer>,
    viewshedOverlayOpacity: Float,
    aggregateCoverageResult: AggregateCoverageResult?,
    isAggregateCoverageEnabled: Boolean,
    sightlineFresnelResults: Map<String, LosAnalysisResult>,
    sightlineDiagnostics: Map<String, LinkDiagnosticSummary> = emptyMap(),
    currentZoom: Double = 13.0,
    connectedRadioNodeNum: Long? = null,
    spiderfiedCluster: SpiderfiedCluster? = null,
    onClusterClick: (NodeClusterGroup) -> Unit = {},
    onSpiderfiedNodeClick: (MeshNode) -> Unit = {},
    onNodeClick: (MeshNode) -> Unit,
    onSightlineClick: (MeshNode) -> Unit,
    activeTxPoint: GeoPoint? = null,
    activeRxPoint: GeoPoint? = null,
    dragController: RfPinDragController? = null,
    onEndpointPinTap: (RfPinEndpoint) -> Unit = {},
    isRfPlacementArmed: Boolean = false,
    onArmedCoordinateTap: (Double, Double) -> Unit = { _, _ -> },
    isChUtilHeatmapEnabled: Boolean = false,
    chUtilHeatmapMetric: ChUtilHeatmapMetric = ChUtilHeatmapMetric.CH_UTIL,
    chUtilHeatmapTimeMode: ChUtilHeatmapTimeMode = ChUtilHeatmapTimeMode.LIVE,
    chUtilPeak1hByNodeNum: Map<Int, NodeChUtilPeakRow> = emptyMap(),
    isNeighborLinksEnabled: Boolean = false,
    directedNeighborEdges: List<DirectedNeighborEdgeUi> = emptyList(),
    isTerrainGridEnabled: Boolean = false,
    nowMs: Long = System.currentTimeMillis()
) {
    if (isTerrainGridEnabled) {
        mapView.overlays.add(TerrainGridOverlay())
    }
    if (isAggregateCoverageEnabled && aggregateCoverageResult != null && aggregateCoverageResult.fields.isNotEmpty()) {
        val aggKey = "nodemap_aggregate_coverage"
        activePoolKeys.add(aggKey)
        mapView.overlays.add(
            overlayPool.obtainOverlay(
                key = aggKey,
                source = CrispOverlaySource.AggregateFields(
                    fields = aggregateCoverageResult.fields,
                    sensitivityDbm = aggregateCoverageResult.sensitivityDbm,
                    signature = aggregateCoverageResult.signature,
                    northLat = aggregateCoverageResult.northLat,
                    southLat = aggregateCoverageResult.southLat,
                    westLon = aggregateCoverageResult.westLon,
                    eastLon = aggregateCoverageResult.eastLon
                ),
                opacity = viewshedOverlayOpacity
            )
        )
    }

    appendSavedViewshedLayers(
        mapView = mapView,
        overlayPool = overlayPool,
        activePoolKeys = activePoolKeys,
        keyPrefix = "nodemap",
        savedLayers = savedViewshedLayers,
        overlayOpacity = viewshedOverlayOpacity
    )

    if (isChUtilHeatmapEnabled && nodes.isNotEmpty()) {
        mapView.overlays.add(
            ChUtilHeatmapOverlay(
                nodes = nodes,
                metric = chUtilHeatmapMetric,
                timeMode = chUtilHeatmapTimeMode,
                peaksLastHour = chUtilPeak1hByNodeNum,
                nowMs = nowMs
            )
        )
    }

    if (isNeighborLinksEnabled && directedNeighborEdges.isNotEmpty()) {
        mapView.overlays.add(
            NeighborLinksOverlay(
                directedEdges = directedNeighborEdges,
                nodes = nodes,
                selfNode = selfNode
            )
        )
    }

    val midpointLabels = mutableListOf<CanvasBitmapOverlay>()

    if (showRfSightlines && selfNode != null && selfNode.hasValidGps) {
        val selfLat = selfNode.latitude!!
        val selfLon = selfNode.longitude!!
        val selfPoint = GeoPoint(selfLat, selfLon)
        var fresnelMidpointPillsShown = 0
        nodes.forEach { target ->
            if (!target.isSelf && !target.viaMqtt && target.hasValidGps) {
                val targetLat = target.latitude!!
                val targetLon = target.longitude!!
                val targetPoint = GeoPoint(targetLat, targetLon)
                val isDirectZeroHop = target.hopsAway == 0
                val key = LosAnalyzer.nodeSightlineKey(target)
                val fresnelResult = sightlineFresnelResults[key]
                val diagnostic = sightlineDiagnostics[key]
                val effectiveBaseColor = diagnostic?.tier?.androidColorInt
                    ?: fresnelResult?.viabilityTier?.androidColorInt
                val lineColor = when {
                    effectiveBaseColor != null -> (effectiveBaseColor and 0x00FFFFFF) or
                        (if (isDirectZeroHop) 0xE0000000.toInt() else 0xB8000000.toInt())
                    isDirectZeroHop -> 0xCC22C55E.toInt()
                    else -> 0xB306B6D4.toInt()
                }
                val isDashed = (diagnostic != null && diagnostic.tier == LinkDiagnosticTier.SEVERE_ANOMALY) ||
                    (diagnostic == null && fresnelResult != null &&
                        (fresnelResult.viabilityTier == RfViabilityTier.OBSTRUCTED ||
                            fresnelResult.viabilityTier == RfViabilityTier.WEAK_MARGIN))
                val line = InteractivePolyline(
                    mapView = mapView,
                    passThroughWhen = { isRfPlacementArmed }
                ).apply {
                    setPoints(listOf(selfPoint, targetPoint))
                    outlinePaint.color = lineColor
                    outlinePaint.strokeWidth = if (isDirectZeroHop) 5.5f else 3.4f
                    outlinePaint.strokeCap = Paint.Cap.ROUND
                    outlinePaint.isAntiAlias = true
                    if (isDashed) {
                        outlinePaint.pathEffect = DashPathEffect(floatArrayOf(18f, 12f), 0f)
                    }
                    setOnClickListener { _, _, eventPos ->
                        if (isRfPlacementArmed) {
                            if (eventPos != null) {
                                onArmedCoordinateTap(eventPos.latitude, eventPos.longitude)
                                true
                            } else {
                                false
                            }
                        } else {
                            onSightlineClick(target)
                            true
                        }
                    }
                }
                mapView.overlays.add(line)

                val isActiveLosTarget = isLosMode && losPointB?.node?.id == target.id && losPointB.node.num == target.num
                val isSelectedMeasurePair = isMeasureMode && isSamePair(measureAnchorA, measureAnchorB, selfNode, target)

                if (isDirectZeroHop && !isActiveLosTarget && !isSelectedMeasurePair) {
                    val midPoint = GeoPoint((selfLat + targetLat) / 2.0, (selfLon + targetLon) / 2.0)
                    when {
                        isMeasureMode -> {
                            val km = MeshGeoUtils.haversineKm(selfLat, selfLon, targetLat, targetLon)
                            val miles = MeshGeoUtils.kmToMiles(km)
                            val pillLabel = if (diagnostic != null) {
                                String.format(Locale.US, "%.1fmi • Δ%+.0fdB", miles, diagnostic.deltaSnrDb)
                            } else if (fresnelResult != null) {
                                val pct = fresnelResult.worstClearancePercentFresnel?.let {
                                    String.format(Locale.US, "%.0f%%", it)
                                } ?: "—"
                                String.format(Locale.US, "%.1fmi • %s", miles, pct)
                            } else {
                                String.format(Locale.US, "%.2f mi", miles)
                            }
                            midpointLabels.add(
                                CanvasBitmapOverlay(
                                    position = midPoint,
                                    bitmap = createDistancePillBitmap(
                                        context = context,
                                        text = pillLabel,
                                        borderColorInt = effectiveBaseColor ?: 0xFF22C55E.toInt()
                                    ),
                                    onClick = { tappedPos ->
                                        if (isRfPlacementArmed) {
                                            onArmedCoordinateTap(tappedPos.latitude, tappedPos.longitude)
                                        } else {
                                            onSightlineClick(target)
                                        }
                                        true
                                    }
                                )
                            )
                        }
                        (diagnostic != null || fresnelResult != null) && fresnelMidpointPillsShown < 8 -> {
                            fresnelMidpointPillsShown++
                            val pillText = if (diagnostic != null) {
                                String.format(
                                    Locale.US,
                                    "Δ%+.1fdB • %s",
                                    diagnostic.deltaSnrDb,
                                    diagnostic.tier.shortLabel
                                )
                            } else if (fresnelResult!!.viabilityTier == RfViabilityTier.OBSTRUCTED) {
                                String.format(Locale.US, "! %+.0fm", fresnelResult.worstClearanceMeters)
                            } else {
                                val pct = fresnelResult.worstClearancePercentFresnel ?: 100.0
                                String.format(Locale.US, "%.0f%% • %.0fdBm", pct, fresnelResult.predictedRssiDbm)
                            }
                            midpointLabels.add(
                                CanvasBitmapOverlay(
                                    position = midPoint,
                                    bitmap = createDistancePillBitmap(
                                        context = context,
                                        text = pillText,
                                        borderColorInt = effectiveBaseColor ?: 0xFF22C55E.toInt()
                                    ),
                                    onClick = { tappedPos ->
                                        if (isRfPlacementArmed) {
                                            onArmedCoordinateTap(tappedPos.latitude, tappedPos.longitude)
                                        } else {
                                            onSightlineClick(target)
                                        }
                                        true
                                    }
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    if (isMeasureMode &&
        measureAnchorA != null && measureAnchorA.hasValidGps &&
        measureAnchorB != null && measureAnchorB.hasValidGps
    ) {
        val latA = measureAnchorA.latitude!!
        val lonA = measureAnchorA.longitude!!
        val latB = measureAnchorB.latitude!!
        val lonB = measureAnchorB.longitude!!
        val pA = GeoPoint(latA, lonA)
        val pB = GeoPoint(latB, lonB)
        val km = MeshGeoUtils.haversineKm(latA, lonA, latB, lonB)
        val miles = MeshGeoUtils.kmToMiles(km)

        mapView.overlays.add(
            PassivePolyline(mapView).apply {
                setPoints(listOf(pA, pB))
                outlinePaint.color = 0xFFF59E0B.toInt()
                outlinePaint.strokeWidth = 7.0f
                outlinePaint.strokeCap = Paint.Cap.ROUND
                outlinePaint.isAntiAlias = true
            }
        )

        midpointLabels.add(
            CanvasBitmapOverlay(
                position = GeoPoint((latA + latB) / 2.0, (lonA + lonB) / 2.0),
                bitmap = createDistancePillBitmap(
                    context = context,
                    text = String.format(Locale.US, "%.2f mi • %.2f km", miles, km),
                    borderColorInt = 0xFFF59E0B.toInt()
                )
            )
        )
    }

    if (isLosMode && losPointA != null && losPointB != null) {
        val pathPoints = if (losResult != null && losResult.samples.size >= 2) {
            losResult.samples.map { GeoPoint(it.latitude, it.longitude) }
        } else {
            listOf(
                GeoPoint(losPointA.latitude, losPointA.longitude),
                GeoPoint(losPointB.latitude, losPointB.longitude)
            )
        }
        val lineColor = losResult?.viabilityTier?.androidColorInt ?: 0xFF38BDF8.toInt()
        mapView.overlays.add(
            PassivePolyline(mapView).apply {
                setPoints(pathPoints)
                outlinePaint.color = lineColor
                outlinePaint.strokeWidth = 7.5f
                outlinePaint.strokeCap = Paint.Cap.ROUND
                outlinePaint.isAntiAlias = true
            }
        )

        if (losResult != null) {
            val worst = losResult.worstSample
            val badgeText = when (losResult.viabilityTier) {
                RfViabilityTier.OBSTRUCTED -> String.format(
                    Locale.US,
                    "! %+.0fm • %.0fdBm",
                    worst.clearanceMeters,
                    losResult.predictedRssiDbm
                )
                RfViabilityTier.WEAK_MARGIN -> String.format(Locale.US, "Low %.0fdBm", losResult.predictedRssiDbm)
                RfViabilityTier.MARGINAL_GRAZING -> String.format(
                    Locale.US,
                    "~ %.0f%% F1 • %.0fdBm",
                    worst.clearancePercentFresnel ?: 0.0,
                    losResult.predictedRssiDbm
                )
                RfViabilityTier.VIABLE_CLEAR -> String.format(
                    Locale.US,
                    "✓ %.0f%% F1 • %.0fdBm",
                    worst.clearancePercentFresnel ?: 100.0,
                    losResult.predictedRssiDbm
                )
            }
            midpointLabels.add(
                CanvasBitmapOverlay(
                    position = GeoPoint(worst.latitude, worst.longitude),
                    bitmap = createDistancePillBitmap(
                        context = context,
                        text = badgeText,
                        borderColorInt = losResult.viabilityTier.androidColorInt
                    )
                )
            )
        }
    }

    midpointLabels.forEach { label ->
        val anchor = label.position
        val collides = nodes.any { node ->
            val lat = node.latitude
            val lon = node.longitude
            lat != null && lon != null &&
                MeshGeoUtils.haversineKm(anchor.latitude, anchor.longitude, lat, lon) < 0.12
        }
        if (collides) {
            label.position = GeoPoint(anchor.latitude + 0.0014, anchor.longitude + 0.0010)
        }
        mapView.overlays.add(label)
    }

    val priorityKeys = buildSet {
        measureAnchorA?.let { add(it.stableKey) }
        measureAnchorB?.let { add(it.stableKey) }
        losPointA?.node?.let { add(it.stableKey) }
        losPointB?.node?.let { add(it.stableKey) }
    }
    val excludedKeys = spiderfiedCluster?.nodes?.mapTo(HashSet()) { it.stableKey }.orEmpty()
    val clusteringResult = SpiderfyController.clusterNodesForZoom(
        nodes = nodes,
        zoomLevel = currentZoom,
        connectedRadioNodeNum = connectedRadioNodeNum,
        priorityKeys = priorityKeys,
        excludedKeys = excludedKeys
    )

    clusteringResult.clusters.forEach { cluster ->
        mapView.overlays.add(
            CanvasBitmapOverlay(
                position = cluster.center,
                bitmap = createClusterBadgeBitmap(
                    context = context,
                    count = cluster.nodes.size,
                    containsConnectedRadio = cluster.containsConnectedRadio
                ),
                onClick = {
                    onClusterClick(cluster)
                    true
                }
            )
        )
    }

    val density = context.resources.displayMetrics.density
    val projection = mapView.projection
    val useProjection = projection != null && mapView.width > 0 && mapView.height > 0
    val tempPt = android.graphics.Point()
    val claimedLabelRects = ArrayList<RectF>(clusteringResult.unclusteredNodes.size)
    val orderedDescending = clusteringResult.unclusteredNodes.sortedWith(
        compareByDescending<MeshNode> {
            SpiderfyController.nodeSortPriority(it, connectedRadioNodeNum, priorityKeys)
        }.thenBy { it.stableKey }
    )
    val nodeRenderList = orderedDescending.map { node ->
        val lat = node.latitude!!
        val lon = node.longitude!!
        val isAnchor = (isMeasureMode && (
            (measureAnchorA != null && node.id == measureAnchorA.id && node.num == measureAnchorA.num) ||
                (measureAnchorB != null && node.id == measureAnchorB.id && node.num == measureAnchorB.num)
            )) || (isLosMode && (
            (losPointA?.node != null && node.id == losPointA.node.id && node.num == losPointA.node.num) ||
                (losPointB?.node != null && node.id == losPointB.node.id && node.num == losPointB.node.num)
            ))
        val screenXY = if (useProjection) {
            projection.toPixels(GeoPoint(lat, lon), tempPt)
            tempPt.x.toFloat() to tempPt.y.toFloat()
        } else {
            val (mx, my) = SpiderfyController.latLonToMercatorDp(lat, lon, currentZoom)
            (mx * density).toFloat() to (my * density).toFloat()
        }
        val pillHalfW = (max(node.displayShortName.take(5).length * 6.5f + 12f, 32f) / 2f) * density
        val labelTopOffset = 14f * density
        val labelHeight = 17f * density
        val labelRect = RectF(
            screenXY.first - pillHalfW,
            screenXY.second + labelTopOffset,
            screenXY.first + pillHalfW,
            screenXY.second + labelTopOffset + labelHeight
        )
        val collides = claimedLabelRects.any { RectF.intersects(it, labelRect) }
        val zoomAllowsLabel = currentZoom >= 12.0 || node.isFavorite
        val showLabel = isAnchor || SpiderfyController.isConnectedRadio(node, connectedRadioNodeNum) || (zoomAllowsLabel && !collides)
        if (showLabel) {
            claimedLabelRects.add(labelRect)
        }
        Triple(node, isAnchor, showLabel)
    }

    // Draw lowest priority first and highest priority last so top-priority pins always paint on top.
    val showZoomedChUtilLabels = isChUtilHeatmapEnabled && currentZoom >= 13.5
    nodeRenderList.asReversed().forEach { (node, isAnchor, showLabel) ->
        val lat = node.latitude ?: return@forEach
        val lon = node.longitude ?: return@forEach
        val subLabelPair = if (showZoomedChUtilLabels && showLabel) {
            ChUtilHeatmapMath.formatNodeChUtilSubLabel(
                node = node,
                metric = chUtilHeatmapMetric,
                timeMode = chUtilHeatmapTimeMode,
                peaksLastHour = chUtilPeak1hByNodeNum,
                nowMs = nowMs
            )
        } else {
            null
        }
        val markerBitmap = createNodeMarkerBitmap(
            context = context,
            node = node,
            isHighlighted = isAnchor,
            showLabelPill = showLabel,
            chUtilSubLabel = subLabelPair?.first,
            chUtilSubLabelColorInt = subLabelPair?.second ?: 0xFF10B981.toInt()
        )
        val anchorY = when {
            !showLabel -> 0.5f
            subLabelPair != null -> 0.25f
            else -> 0.34f
        }
        mapView.overlays.add(
            CanvasBitmapOverlay(
                position = GeoPoint(lat, lon),
                bitmap = markerBitmap,
                anchorX = 0.5f,
                anchorY = anchorY,
                onClick = {
                    onNodeClick(node)
                    true
                }
            )
        )
    }

    if (spiderfiedCluster != null && spiderfiedCluster.spokes.isNotEmpty()) {
        mapView.overlays.add(
            SpiderfyMapOverlay(
                anchor = spiderfiedCluster.anchorLatLng,
                spokes = spiderfiedCluster.spokes
            )
        )
        spiderfiedCluster.spokes.forEach { spoke ->
            val node = spoke.node
            val isAnchor = (isMeasureMode && (
                (measureAnchorA != null && node.id == measureAnchorA.id && node.num == measureAnchorA.num) ||
                    (measureAnchorB != null && node.id == measureAnchorB.id && node.num == measureAnchorB.num)
                )) || (isLosMode && (
                (losPointA?.node != null && node.id == losPointA.node.id && node.num == losPointA.node.num) ||
                    (losPointB?.node != null && node.id == losPointB.node.id && node.num == losPointB.node.num)
                ))
            val spokeSubLabel = if (showZoomedChUtilLabels) {
                ChUtilHeatmapMath.formatNodeChUtilSubLabel(
                    node = node,
                    metric = chUtilHeatmapMetric,
                    timeMode = chUtilHeatmapTimeMode,
                    peaksLastHour = chUtilPeak1hByNodeNum,
                    nowMs = nowMs
                )
            } else {
                null
            }
            val spokeBitmap = createNodeMarkerBitmap(
                context = context,
                node = node,
                isHighlighted = isAnchor,
                showLabelPill = true,
                chUtilSubLabel = spokeSubLabel?.first,
                chUtilSubLabelColorInt = spokeSubLabel?.second ?: 0xFF10B981.toInt()
            )
            mapView.overlays.add(
                CanvasBitmapOverlay(
                    position = spoke.position,
                    bitmap = spokeBitmap,
                    anchorX = 0.5f,
                    anchorY = if (spokeSubLabel != null) 0.25f else 0.34f,
                    onClick = {
                        onSpiderfiedNodeClick(node)
                        true
                    }
                )
            )
        }
    }

    if (isLosMode) {
        if (losPointA != null && losPointA.node == null) {
            mapView.overlays.add(
                CanvasBitmapOverlay(
                    position = GeoPoint(losPointA.latitude, losPointA.longitude),
                    bitmap = createDistancePillBitmap(context, "TX • A", 0xFFF59E0B.toInt())
                )
            )
        }
        if (losPointB != null && losPointB.node == null) {
            mapView.overlays.add(
                CanvasBitmapOverlay(
                    position = GeoPoint(losPointB.latitude, losPointB.longitude),
                    bitmap = createDistancePillBitmap(context, "RX • B", 0xFF38BDF8.toInt())
                )
            )
        }
    }

    if (activeTxPoint != null && activeRxPoint != null) {
        val baseline = PassivePolyline(mapView).apply {
            setPoints(listOf(activeTxPoint, activeRxPoint))
            outlinePaint.color = 0x9994A3B8.toInt()
            outlinePaint.strokeWidth = 3.2f
            outlinePaint.pathEffect = DashPathEffect(floatArrayOf(12f, 10f), 0f)
            outlinePaint.isAntiAlias = true
        }
        dragController?.connectingLine = baseline
        mapView.overlays.add(baseline)
    }

    if (dragController != null && (activeTxPoint != null || activeRxPoint != null)) {
        dragController.txPosition = activeTxPoint
        dragController.rxPosition = activeRxPoint
    }
}

internal fun addViewshedOverlays(
    context: Context,
    mapView: MapView,
    dragController: RfPinDragController,
    overlayPool: CrispOverlayPool,
    activePoolKeys: MutableSet<String>,
    activeTxPoint: GeoPoint?,
    activeRxPoint: GeoPoint?,
    radiusKm: Int,
    existingNodes: List<MeshNode>,
    showNodeDbAndSavedLayers: Boolean,
    currentResult: ViewshedResult?,
    rxLinkResult: ViewshedRxLinkResult?,
    pinnedSnapshot: ViewshedResult?,
    showSnapshotOnMap: Boolean,
    savedLayers: List<SavedViewshedLayer>,
    overlayOpacity: Float,
    onEndpointPinTap: (RfPinEndpoint) -> Unit,
    onNodeTap: (MeshNode) -> Unit
) {
    if (showNodeDbAndSavedLayers) {
        appendSavedViewshedLayers(
            mapView = mapView,
            overlayPool = overlayPool,
            activePoolKeys = activePoolKeys,
            keyPrefix = "viewshed",
            savedLayers = savedLayers,
            overlayOpacity = overlayOpacity
        )
    }

    if (showSnapshotOnMap && pinnedSnapshot != null) {
        val snapField = pinnedSnapshot.field
        if (snapField != null) {
            val key = "viewshed_pinned_snapshot"
            activePoolKeys.add(key)
            mapView.overlays.add(
                overlayPool.obtainOverlay(
                    key = key,
                    source = CrispOverlaySource.SingleField(polarField = snapField),
                    opacity = (overlayOpacity * 0.65f).coerceIn(0f, 1f)
                )
            )
        } else {
            mapView.overlays.add(
                GroundOverlay().apply {
                    setImage(pinnedSnapshot.bitmap)
                    setPosition(
                        GeoPoint(pinnedSnapshot.northLat, pinnedSnapshot.westLon),
                        GeoPoint(pinnedSnapshot.southLat, pinnedSnapshot.eastLon)
                    )
                    setTransparency((1f - (overlayOpacity * 0.65f)).coerceIn(0f, 1f))
                }
            )
        }
    }

    if (currentResult != null) {
        val currentField = currentResult.field
        if (currentField != null) {
            val key = "viewshed_current"
            activePoolKeys.add(key)
            mapView.overlays.add(
                overlayPool.obtainOverlay(
                    key = key,
                    source = CrispOverlaySource.SingleField(polarField = currentField),
                    opacity = overlayOpacity
                )
            )
        } else {
            mapView.overlays.add(
                GroundOverlay().apply {
                    setImage(currentResult.bitmap)
                    setPosition(
                        GeoPoint(currentResult.northLat, currentResult.westLon),
                        GeoPoint(currentResult.southLat, currentResult.eastLon)
                    )
                    setTransparency((1f - overlayOpacity).coerceIn(0f, 1f))
                }
            )
        }
    }

    if (activeTxPoint != null) {
        mapView.overlays.add(
            PassivePolygon(mapView).apply {
                points = Polygon.pointsAsCircle(activeTxPoint, radiusKm * 1000.0)
                fillPaint.color = 0x00000000
                outlinePaint.color = 0x8838BDF8.toInt()
                outlinePaint.strokeWidth = 2.5f
                outlinePaint.isAntiAlias = true
            }
        )
    }

    if (activeTxPoint != null && activeRxPoint != null) {
        val sightline = PassivePolyline(mapView).apply {
            setPoints(listOf(activeTxPoint, activeRxPoint))
            if (rxLinkResult != null) {
                outlinePaint.color = colorForRfHopStatus(rxLinkResult.hop.status)
                outlinePaint.strokeWidth = 5.5f
                if (rxLinkResult.hop.status == ViewshedPointStatus.OBSTRUCTED) {
                    outlinePaint.pathEffect = DashPathEffect(floatArrayOf(16f, 10f), 0f)
                }
            } else {
                outlinePaint.color = 0x8894A3B8.toInt()
                outlinePaint.strokeWidth = 3f
                outlinePaint.pathEffect = DashPathEffect(floatArrayOf(12f, 10f), 0f)
            }
            outlinePaint.isAntiAlias = true
        }
        dragController.connectingLine = sightline
        mapView.overlays.add(sightline)
    }

    if (showNodeDbAndSavedLayers) {
        val clearIds = currentResult?.coveredClearNodes?.map { "${it.node.id}_${it.node.num}" }?.toSet().orEmpty()
        existingNodes.forEach { node ->
            val lat = node.latitude ?: return@forEach
            val lon = node.longitude ?: return@forEach
            val isCovered = clearIds.contains("${node.id}_${node.num}")
            mapView.overlays.add(
                CanvasBitmapOverlay(
                    position = GeoPoint(lat, lon),
                    bitmap = createRfNetworkDotBitmap(context, node, isCovered),
                    onClick = {
                        onNodeTap(node)
                        true
                    }
                )
            )
        }
    }

    dragController.txPosition = activeTxPoint
    dragController.rxPosition = activeRxPoint
}

internal fun addBridgeOverlays(
    context: Context,
    mapView: MapView,
    dragController: RfPinDragController,
    overlayPool: CrispOverlayPool,
    activePoolKeys: MutableSet<String>,
    activeTxPoint: GeoPoint?,
    activeRxPoint: GeoPoint?,
    radiusKm: Int,
    existingNodes: List<MeshNode>,
    showNodeDbAndSavedLayers: Boolean,
    savedLayers: List<SavedViewshedLayer>,
    currentResult: BridgeResult?,
    selectedCandidateIndex: Int,
    obstructions: List<BridgeObstructionItem>,
    selectedObstructionId: String?,
    overlayOpacity: Float,
    liveDirectHop: BridgeHopEvaluation?,
    scrubbedProfileSample: BridgeProfileSample?,
    onEndpointPinTap: (RfPinEndpoint) -> Unit,
    onNodeTap: (MeshNode) -> Unit,
    onCandidateTap: (Int) -> Unit,
    onObstructionTap: (String) -> Unit,
    previewCandidateIndex: Int? = null,
    isRfPlacementArmed: Boolean = false,
    onArmedCoordinateTap: (Double, Double) -> Unit = { _, _ -> }
) {
    if (showNodeDbAndSavedLayers) {
        appendSavedViewshedLayers(
            mapView = mapView,
            overlayPool = overlayPool,
            activePoolKeys = activePoolKeys,
            keyPrefix = "bridge",
            savedLayers = savedLayers,
            overlayOpacity = overlayOpacity
        )
    }

    if (currentResult != null) {
        val txF = currentResult.txField
        val rxF = currentResult.rxField
        if (txF != null && rxF != null) {
            val key = "bridge_dual"
            activePoolKeys.add(key)
            mapView.overlays.add(
                overlayPool.obtainOverlay(
                    key = key,
                    source = CrispOverlaySource.BridgeFields(
                        txField = txF,
                        rxField = rxF,
                        sensitivityDbm = currentResult.params.sensitivityDbm,
                        northLat = currentResult.northLat,
                        southLat = currentResult.southLat,
                        westLon = currentResult.westLon,
                        eastLon = currentResult.eastLon
                    ),
                    opacity = overlayOpacity
                )
            )
        } else {
            mapView.overlays.add(
                GroundOverlay().apply {
                    setImage(currentResult.bitmap)
                    setPosition(
                        GeoPoint(currentResult.northLat, currentResult.westLon),
                        GeoPoint(currentResult.southLat, currentResult.eastLon)
                    )
                    setTransparency((1f - overlayOpacity).coerceIn(0f, 1f))
                }
            )
        }
    }

    if (activeTxPoint != null) {
        mapView.overlays.add(
            PassivePolygon(mapView).apply {
                points = Polygon.pointsAsCircle(activeTxPoint, radiusKm * 1000.0)
                fillPaint.color = 0x00000000
                outlinePaint.color = 0x66F59E0B
                outlinePaint.strokeWidth = 2f
                outlinePaint.isAntiAlias = true
            }
        )
    }
    if (activeRxPoint != null) {
        mapView.overlays.add(
            PassivePolygon(mapView).apply {
                points = Polygon.pointsAsCircle(activeRxPoint, radiusKm * 1000.0)
                fillPaint.color = 0x00000000
                outlinePaint.color = 0x6638BDF8
                outlinePaint.strokeWidth = 2f
                outlinePaint.isAntiAlias = true
            }
        )
    }

    if (activeTxPoint != null && activeRxPoint != null) {
        val baseline = PassivePolyline(mapView).apply {
            setPoints(listOf(activeTxPoint, activeRxPoint))
            if (currentResult == null && liveDirectHop != null) {
                outlinePaint.color = colorForRfHopStatus(liveDirectHop.status)
                outlinePaint.strokeWidth = 5f
            } else {
                outlinePaint.color = 0x6694A3B8
                outlinePaint.strokeWidth = 2.5f
                outlinePaint.pathEffect = DashPathEffect(floatArrayOf(12f, 10f), 0f)
            }
            outlinePaint.isAntiAlias = true
        }
        dragController.connectingLine = baseline
        mapView.overlays.add(baseline)
    }

    val effectiveCandidateIdx = previewCandidateIndex ?: selectedCandidateIndex
    val isPreviewPath = previewCandidateIndex != null
    val selectedCand = currentResult?.topCandidates?.getOrNull(effectiveCandidateIdx)
        ?: currentResult?.topCandidates?.firstOrNull()
    if (selectedCand != null && activeTxPoint != null && activeRxPoint != null) {
        val relayPoint = GeoPoint(selectedCand.latitude, selectedCand.longitude)
        mapView.overlays.add(
            PassivePolyline(mapView).apply {
                setPoints(listOf(activeTxPoint, relayPoint))
                outlinePaint.color = colorForRfHopStatus(selectedCand.txHop.status)
                outlinePaint.strokeWidth = 6f
                if (isPreviewPath) {
                    outlinePaint.pathEffect = DashPathEffect(floatArrayOf(18f, 12f), 0f)
                }
                outlinePaint.isAntiAlias = true
            }
        )
        mapView.overlays.add(
            PassivePolyline(mapView).apply {
                setPoints(listOf(relayPoint, activeRxPoint))
                outlinePaint.color = colorForRfHopStatus(selectedCand.rxHop.status)
                outlinePaint.strokeWidth = 6f
                if (isPreviewPath) {
                    outlinePaint.pathEffect = DashPathEffect(floatArrayOf(18f, 12f), 0f)
                }
                outlinePaint.isAntiAlias = true
            }
        )
    }

    if (showNodeDbAndSavedLayers) {
        existingNodes.forEach { node ->
            val lat = node.latitude ?: return@forEach
            val lon = node.longitude ?: return@forEach
            mapView.overlays.add(
                CanvasBitmapOverlay(
                    position = GeoPoint(lat, lon),
                    bitmap = createRfNetworkDotBitmap(context, node, isCoveredClear = false),
                    onClick = {
                        onNodeTap(node)
                        true
                    }
                )
            )
        }
    }

    currentResult?.topCandidates?.forEachIndexed { idx, candidate ->
        val isSelected = idx == selectedCandidateIndex
        mapView.overlays.add(
            CanvasBitmapOverlay(
                position = GeoPoint(candidate.latitude, candidate.longitude),
                bitmap = createRelayCandidateBitmap(context, candidate, isSelected),
                onClick = {
                    if (isRfPlacementArmed) {
                        false
                    } else {
                        onCandidateTap(idx)
                        true
                    }
                }
            )
        )
    }

    obstructions.forEachIndexed { idx, obs ->
        val isSelected = obs.id == selectedObstructionId
        if (obs.point.status != ViewshedPointStatus.CLEAR || isSelected) {
            mapView.overlays.add(
                CanvasBitmapOverlay(
                    position = GeoPoint(obs.point.latitude, obs.point.longitude),
                    bitmap = createObstructionMarkerBitmap(
                        context = context,
                        rank = idx + 1,
                        status = obs.point.status,
                        isSelected = isSelected
                    ),
                    onClick = {
                        if (isRfPlacementArmed) {
                            false
                        } else {
                            onObstructionTap(obs.id)
                            true
                        }
                    }
                )
            )
        }
    }

    dragController.txPosition = activeTxPoint
    dragController.rxPosition = activeRxPoint

    scrubbedProfileSample?.let { sample ->
        mapView.overlays.add(
            CanvasBitmapOverlay(
                position = GeoPoint(sample.latitude, sample.longitude),
                bitmap = createTerrainProbeMarkerBitmap(context, sample.terrainElevationMeters),
                anchorX = 0.5f,
                anchorY = 0.85f
            )
        )
    }
}

internal fun addLidarStreetOverlays(
    context: Context,
    mapView: MapView,
    dragController: RfPinDragController,
    overlayPool: CrispOverlayPool,
    activePoolKeys: MutableSet<String>,
    activeTxPoint: GeoPoint?,
    radiusMeters: Int,
    existingNodes: List<MeshNode>,
    showNodeDbAndSavedLayers: Boolean,
    currentResult: LidarViewshedResult?,
    overlayOpacity: Float,
    onEndpointPinTap: (RfPinEndpoint) -> Unit,
    onNodeTap: (MeshNode) -> Unit
) {
    if (currentResult != null) {
        val key = "lidar_street_current"
        activePoolKeys.add(key)
        mapView.overlays.add(
            overlayPool.obtainOverlay(
                key = key,
                source = CrispOverlaySource.SingleField(polarField = currentResult.field),
                opacity = overlayOpacity
            )
        )
    }

    if (activeTxPoint != null) {
        mapView.overlays.add(
            PassivePolygon(mapView).apply {
                points = Polygon.pointsAsCircle(activeTxPoint, radiusMeters.toDouble())
                fillPaint.color = 0x00000000
                outlinePaint.color = 0x9922C55E.toInt()
                outlinePaint.strokeWidth = 2.5f
                outlinePaint.isAntiAlias = true
            }
        )
    }

    if (showNodeDbAndSavedLayers) {
        existingNodes.forEach { node ->
            val lat = node.latitude ?: return@forEach
            val lon = node.longitude ?: return@forEach
            mapView.overlays.add(
                CanvasBitmapOverlay(
                    position = GeoPoint(lat, lon),
                    bitmap = createRfNetworkDotBitmap(context, node, isCoveredClear = false),
                    onClick = {
                        onNodeTap(node)
                        true
                    }
                )
            )
        }
    }

    dragController.txPosition = activeTxPoint
    dragController.rxPosition = null
}

internal fun appendTxRxEndpointOverlay(
    context: Context,
    mapView: MapView,
    dragController: RfPinDragController,
    activeTxPoint: GeoPoint?,
    activeRxPoint: GeoPoint?,
    isPlacementArmed: Boolean,
    onEndpointPinTap: (RfPinEndpoint) -> Unit
) {
    if (dragController.draggingTarget == null) {
        dragController.txPosition = activeTxPoint
        dragController.rxPosition = activeRxPoint
    }
    if (dragController.txPosition == null && dragController.rxPosition == null) {
        return
    }
    mapView.overlays.add(
        TxRxEndpointCanvasOverlay(
            controller = dragController,
            txBitmap = createRfEndpointTeardropBitmap(context, "TX", 0xFFF59E0B.toInt()),
            rxBitmap = createRfEndpointTeardropBitmap(context, "RX", 0xFF06B6D4.toInt()),
            isPlacementArmed = isPlacementArmed,
            onEndpointPinTap = onEndpointPinTap
        )
    )
}

private fun isSamePair(
    anchorA: MeshNode?,
    anchorB: MeshNode?,
    selfNode: MeshNode,
    target: MeshNode
): Boolean {
    if (anchorA == null || anchorB == null) return false
    val aIsSelf = anchorA.id == selfNode.id && anchorA.num == selfNode.num
    val bIsSelf = anchorB.id == selfNode.id && anchorB.num == selfNode.num
    val aIsTarget = anchorA.id == target.id && anchorA.num == target.num
    val bIsTarget = anchorB.id == target.id && anchorB.num == target.num
    return (aIsSelf && bIsTarget) || (bIsSelf && aIsTarget)
}

internal fun createDistancePillBitmap(
    context: Context,
    text: String,
    borderColorInt: Int
): Bitmap {
    val density = context.resources.displayMetrics.density
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFF8FAFC.toInt()
        textSize = 10.5f * density
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    val textWidth = textPaint.measureText(text)
    val width = (textWidth + 16f * density).toInt()
    val height = (20f * density).toInt()

    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val rect = RectF(1f * density, 1f * density, width - 1f * density, height - 1f * density)

    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xF00B1120.toInt()
        style = Paint.Style.FILL
    }
    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = borderColorInt
        style = Paint.Style.STROKE
        strokeWidth = 1.4f * density
    }
    val radius = 10f * density
    canvas.drawRoundRect(rect, radius, radius, bgPaint)
    canvas.drawRoundRect(rect, radius, radius, strokePaint)

    val baseline = rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText(text, rect.centerX(), baseline, textPaint)
    return bitmap
}

internal fun createDistancePillDrawable(
    context: Context,
    text: String,
    borderColorInt: Int
): BitmapDrawable = BitmapDrawable(context.resources, createDistancePillBitmap(context, text, borderColorInt))

internal fun createClusterBadgeBitmap(
    context: Context,
    count: Int,
    containsConnectedRadio: Boolean
): Bitmap {
    val density = context.resources.displayMetrics.density
    val radiusDp = when {
        count >= 15 -> 26f
        count >= 5 -> 22f
        else -> 18f
    }
    val circleRadius = radiusDp * density
    val strokeWidth = 2f * density
    val sizePx = ((circleRadius + strokeWidth + 3f * density) * 2f).toInt()
    val bitmap = createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val c = sizePx / 2f

    val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (containsConnectedRadio) 0x3310B981 else 0x3306B6D4
        style = Paint.Style.FILL
    }
    canvas.drawCircle(c, c, circleRadius + strokeWidth + 2f * density, haloPaint)

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF131C26.toInt()
        style = Paint.Style.FILL
    }
    canvas.drawCircle(c, c, circleRadius, fillPaint)

    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (containsConnectedRadio) 0xFF10B981.toInt() else 0xFF06B6D4.toInt()
        style = Paint.Style.STROKE
        this.strokeWidth = strokeWidth
    }
    canvas.drawCircle(c, c, circleRadius - strokeWidth / 2f, strokePaint)

    val countLabel = if (count >= 1000) {
        String.format(Locale.US, "%.1fk", count / 1000.0)
    } else {
        count.toString()
    }
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFF8FAFC.toInt()
        textSize = when {
            count >= 100 -> 11.5f * density
            count >= 15 -> 13f * density
            else -> 12.5f * density
        }
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        fontFeatureSettings = "tnum"
        textAlign = Paint.Align.CENTER
    }
    val baseline = c - (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText(countLabel, c, baseline, textPaint)

    return bitmap
}

internal fun createClusterBadgeDrawable(
    context: Context,
    count: Int,
    containsConnectedRadio: Boolean
): BitmapDrawable = BitmapDrawable(context.resources, createClusterBadgeBitmap(context, count, containsConnectedRadio))

internal fun createNodeMarkerBitmap(
    context: Context,
    node: MeshNode,
    isHighlighted: Boolean = false,
    showLabelPill: Boolean = true,
    chUtilSubLabel: String? = null,
    chUtilSubLabelColorInt: Int = 0xFF10B981.toInt()
): Bitmap {
    val density = context.resources.displayMetrics.density
    val classification = node.linkClassification
    val colorInt = node.effectiveColorInt

    val label = node.displayShortName.take(5)
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFF8FAFC.toInt()
        textSize = 10.5f * density
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    val hasSubLabel = showLabelPill && !chUtilSubLabel.isNullOrBlank()
    val subTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = chUtilSubLabelColorInt
        textSize = 9.0f * density
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        fontFeatureSettings = "tnum"
        textAlign = Paint.Align.CENTER
    }
    val textWidth = textPaint.measureText(label)
    val subTextWidth = if (hasSubLabel) subTextPaint.measureText(chUtilSubLabel) else 0f
    val pillWidth = max(max(textWidth + 12f * density, subTextWidth + 10f * density), 32f * density)
    val pillHeight = 16f * density
    val subPillGap = if (hasSubLabel) 2f * density else 0f
    val subPillHeight = if (hasSubLabel) 13.5f * density else 0f

    val circleRadius = when {
        isHighlighted -> 12.5f * density
        classification == LinkClassification.SELF -> 11.5f * density
        classification == LinkClassification.FAVORITE -> 10.5f * density
        else -> 9f * density
    }
    val glowRadius = circleRadius + (if (isHighlighted) 6.5f else 4.5f) * density

    val canvasWidth = if (showLabelPill) {
        max(pillWidth + 6f * density, glowRadius * 2f + 6f * density).toInt()
    } else {
        (glowRadius * 2f + 6f * density).toInt()
    }
    val circleCenterY = glowRadius + 2f * density
    val pillTop = circleCenterY + circleRadius + 3f * density
    val canvasHeight = if (showLabelPill) {
        (pillTop + pillHeight + subPillGap + subPillHeight + 3f * density).toInt()
    } else {
        (circleCenterY + glowRadius + 2f * density).toInt()
    }

    val bitmap = Bitmap.createBitmap(canvasWidth, canvasHeight, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cx = canvasWidth / 2f

    val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isHighlighted) 0x77F59E0B else (colorInt and 0x00FFFFFF) or 0x44000000
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, circleCenterY, glowRadius, glowPaint)

    if (isHighlighted) {
        val highlightRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF59E0B.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 2.0f * density
        }
        canvas.drawCircle(cx, circleCenterY, glowRadius - 1f * density, highlightRing)
    }

    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF0B1120.toInt()
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, circleCenterY, circleRadius + 1.8f * density, borderPaint)

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colorInt
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, circleCenterY, circleRadius, fillPaint)

    val centerDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = when (classification) {
            LinkClassification.SELF -> 0xFF0B1120.toInt()
            LinkClassification.FAVORITE -> 0xFFFAF5FF.toInt()
            else -> 0xFFF8FAFC.toInt()
        }
        style = Paint.Style.FILL
    }
    canvas.drawCircle(
        cx,
        circleCenterY,
        if (classification == LinkClassification.SELF) 4.2f * density else 3.0f * density,
        centerDotPaint
    )

    if (classification == LinkClassification.SELF) {
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFDE68A.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 1.8f * density
        }
        canvas.drawCircle(cx, circleCenterY, circleRadius - 2.5f * density, ringPaint)
    }

    if (showLabelPill) {
        val pillRect = RectF(
            cx - pillWidth / 2f,
            pillTop,
            cx + pillWidth / 2f,
            pillTop + pillHeight
        )
        val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xEB0F172A.toInt()
            style = Paint.Style.FILL
        }
        val pillStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = (colorInt and 0x00FFFFFF) or 0xCC000000.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 1.1f * density
        }
        val cornerRadius = 5f * density
        canvas.drawRoundRect(pillRect, cornerRadius, cornerRadius, pillBgPaint)
        canvas.drawRoundRect(pillRect, cornerRadius, cornerRadius, pillStrokePaint)

        val textBaseline = pillRect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(label, cx, textBaseline, textPaint)

        if (hasSubLabel) {
            val subTop = pillTop + pillHeight + subPillGap
            val subRect = RectF(
                cx - pillWidth / 2f,
                subTop,
                cx + pillWidth / 2f,
                subTop + subPillHeight
            )
            val subStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = (chUtilSubLabelColorInt and 0x00FFFFFF) or 0xBB000000.toInt()
                style = Paint.Style.STROKE
                strokeWidth = 1.0f * density
            }
            val subRadius = 4f * density
            canvas.drawRoundRect(subRect, subRadius, subRadius, pillBgPaint)
            canvas.drawRoundRect(subRect, subRadius, subRadius, subStrokePaint)
            val subBaseline = subRect.centerY() - (subTextPaint.descent() + subTextPaint.ascent()) / 2f
            canvas.drawText(chUtilSubLabel!!, cx, subBaseline, subTextPaint)
        }
    }

    return bitmap
}

internal fun createNodeMarkerDrawable(
    context: Context,
    node: MeshNode,
    isHighlighted: Boolean = false,
    showLabelPill: Boolean = true,
    chUtilSubLabel: String? = null,
    chUtilSubLabelColorInt: Int = 0xFF10B981.toInt()
): BitmapDrawable = BitmapDrawable(
    context.resources,
    createNodeMarkerBitmap(context, node, isHighlighted, showLabelPill, chUtilSubLabel, chUtilSubLabelColorInt)
)

internal fun createRelayCandidateBitmap(
    context: Context,
    candidate: RelayCandidate,
    isSelected: Boolean
): Bitmap {
    val density = context.resources.displayMetrics.density
    val label = if (candidate.rank == 1) "#1 BEST" else "#${candidate.rank}"
    val accent = when {
        candidate.tier.name == "MUTUAL_CLEAR_LOS" -> 0xFF2EE59A.toInt()
        candidate.tier.name == "GRAZING_BRIDGE" -> 0xFFF5B942.toInt()
        else -> 0xFFFF5A6E.toInt()
    }

    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF0B1120.toInt()
        textSize = (if (isSelected) 10.5f else 9.5f) * density
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    val pillW = max(textPaint.measureText(label) + 12f * density, 38f * density)
    val pillH = 16f * density
    val ringR = (if (isSelected) 14f else 11f) * density
    val w = max(pillW + 4f * density, ringR * 2f + 6f * density).toInt()
    val h = (ringR * 2f + pillH + 10f * density).toInt()

    val bitmap = createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cx = w / 2f
    val cy = ringR + 2f * density

    if (isSelected) {
        val outerHalo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x6622C55E
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, ringR, outerHalo)
    }

    val darkBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isSelected) 0xFFFFFFFF.toInt() else 0xFF0B1120.toInt()
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, (if (isSelected) 10.5f else 8.5f) * density, darkBorder)

    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accent
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, (if (isSelected) 8.5f else 6.8f) * density, fill)

    val rankTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF0B1120.toInt()
        textSize = 9.5f * density
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    val rankBase = cy - (rankTextPaint.descent() + rankTextPaint.ascent()) / 2f
    canvas.drawText(candidate.rank.toString(), cx, rankBase, rankTextPaint)

    val pillTop = cy + ringR - 1f * density
    val rect = RectF(cx - pillW / 2f, pillTop, cx + pillW / 2f, pillTop + pillH)
    canvas.drawRoundRect(rect, 5f * density, 5f * density, fill)
    val base = rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText(label, cx, base, textPaint)

    return bitmap
}

internal fun createObstructionMarkerBitmap(
    context: Context,
    rank: Int,
    status: ViewshedPointStatus,
    isSelected: Boolean
): Bitmap {
    val density = context.resources.displayMetrics.density
    val accent = when (status) {
        ViewshedPointStatus.OBSTRUCTED -> 0xFFFF5A6E.toInt()
        ViewshedPointStatus.GRAZING -> 0xFFF5B942.toInt()
        ViewshedPointStatus.CLEAR -> 0xFF2EE59A.toInt()
    }
    val sizePx = ((if (isSelected) 30f else 20f) * density).toInt()
    val bitmap = createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val c = sizePx / 2f

    if (isSelected) {
        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = (accent and 0x00FFFFFF) or 0x55000000
            style = Paint.Style.FILL
        }
        canvas.drawCircle(c, c, sizePx * 0.48f, haloPaint)
    }

    val halfDiag = (if (isSelected) 10.5f else 7.2f) * density
    val diamondPath = Path().apply {
        moveTo(c, c - halfDiag)
        lineTo(c + halfDiag, c)
        lineTo(c, c + halfDiag)
        lineTo(c - halfDiag, c)
        close()
    }

    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isSelected) 0xFFFFFFFF.toInt() else 0xFF0B1120.toInt()
        style = Paint.Style.STROKE
        strokeWidth = (if (isSelected) 2.6f else 1.8f) * density
    }
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accent
        style = Paint.Style.FILL
    }
    canvas.drawPath(diamondPath, fillPaint)
    canvas.drawPath(diamondPath, borderPaint)

    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF0B1120.toInt()
        textSize = (if (isSelected) 9.5f else 7.8f) * density
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    val base = c - (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText(rank.toString(), c, base, textPaint)

    return bitmap
}

internal fun createTerrainProbeMarkerBitmap(
    context: Context,
    elevationMeters: Double
): Bitmap {
    val density = context.resources.displayMetrics.density
    val label = "${elevationMeters.toInt()}m"
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF0B1120.toInt()
        textSize = 9.5f * density
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    val pillW = max(textPaint.measureText(label) + 10f * density, 34f * density)
    val pillH = 16f * density
    val dotR = 5.5f * density
    val w = max(pillW + 4f * density, dotR * 2f + 8f * density).toInt()
    val h = (pillH + 6f * density + dotR * 2f).toInt()

    val bitmap = createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cx = w / 2f

    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF38BDF8.toInt()
        style = Paint.Style.FILL
    }
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 1.6f * density
    }

    val rect = RectF(cx - pillW / 2f, 1.5f * density, cx + pillW / 2f, 1.5f * density + pillH)
    canvas.drawRoundRect(rect, 5f * density, 5f * density, bgPaint)
    canvas.drawRoundRect(rect, 5f * density, 5f * density, borderPaint)
    val base = rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText(label, cx, base, textPaint)

    val dotY = h - dotR - 1.5f * density
    canvas.drawCircle(cx, dotY, dotR, borderPaint)
    canvas.drawCircle(cx, dotY, dotR - 1.5f * density, bgPaint)

    return bitmap
}

/**
 * Renders the RF-colored drive-test breadcrumb trail beneath node pins, clusters, sightlines,
 * and TX/RX markers. Separates `PHONE_GPS` vs `NODE_RF` streams, splits segments across gaps
 * (`> 5 min` or `> 1.5 km`), and applies Ramer-Douglas-Peucker (`3.5 m`) simplification per segment.
 * Tapping any segment returns its stamped [SurveyTrailPoint].
 */
internal class DriveTestTrailOverlay(
    private val points: List<SurveyTrailPoint>,
    private val onSegmentTap: (SurveyTrailPoint) -> Unit
) : Overlay() {

    private val p0 = Point()
    private val p1 = Point()
    private val casingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xCC0B1120.toInt()
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val emeraldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF2EE59A.toInt()
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val amberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFF5B942.toInt()
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val crimsonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFF5A6E.toInt()
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val deadZonePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF8AA3B5.toInt()
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val segments: List<List<SurveyTrailPoint>> = buildList {
        points.groupBy { it.sourceType }.values.forEach { sourcePoints ->
            addAll(
                us.lemesh.nodedb.data.TravelBreadcrumbTracker.prepareTrackSegments(
                    points = sourcePoints,
                    latSelector = { it.latitude },
                    lonSelector = { it.longitude },
                    fixTimestampSecSelector = { it.effectiveFixTimestampSec },
                    receivedAtMsSelector = { it.timestampMs },
                    rdpEpsilonMeters = us.lemesh.nodedb.data.TravelBreadcrumbTracker.RDP_EPSILON_METERS
                )
            )
        }
    }

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow || segments.isEmpty()) return
        val projection = mapView.projection ?: return
        val density = mapView.context.resources.displayMetrics.density

        casingPaint.strokeWidth = 9.0f * density
        emeraldPaint.strokeWidth = 5.2f * density
        amberPaint.strokeWidth = 5.2f * density
        crimsonPaint.strokeWidth = 5.2f * density
        deadZonePaint.strokeWidth = 4.6f * density
        deadZonePaint.pathEffect = DashPathEffect(floatArrayOf(12f * density, 9f * density), 0f)

        segments.forEach { segment ->
            if (segment.size < 2) return@forEach
            for (i in 1 until segment.size) {
                val prev = segment[i - 1]
                val curr = segment[i]
                projection.toPixels(GeoPoint(prev.latitude, prev.longitude), p0)
                projection.toPixels(GeoPoint(curr.latitude, curr.longitude), p1)
                canvas.drawLine(p0.x.toFloat(), p0.y.toFloat(), p1.x.toFloat(), p1.y.toFloat(), casingPaint)
                val paint = when (curr.tier) {
                    DriveTestSegmentTier.EMERALD -> emeraldPaint
                    DriveTestSegmentTier.AMBER -> amberPaint
                    DriveTestSegmentTier.CRIMSON -> crimsonPaint
                    DriveTestSegmentTier.DEAD_ZONE -> deadZonePaint
                }
                canvas.drawLine(p0.x.toFloat(), p0.y.toFloat(), p1.x.toFloat(), p1.y.toFloat(), paint)
            }
        }
    }

    override fun onSingleTapConfirmed(e: MotionEvent, mapView: MapView): Boolean {
        if (segments.isEmpty()) return false
        val projection = mapView.projection ?: return false
        val density = mapView.context.resources.displayMetrics.density
        val hitThresholdPx = 22f * density
        var bestDist = Float.MAX_VALUE
        var bestPoint: SurveyTrailPoint? = null

        segments.forEach { segment ->
            if (segment.size < 2) return@forEach
            for (i in 1 until segment.size) {
                val prev = segment[i - 1]
                val curr = segment[i]
                projection.toPixels(GeoPoint(prev.latitude, prev.longitude), p0)
                projection.toPixels(GeoPoint(curr.latitude, curr.longitude), p1)
                val d = pointToSegmentDistancePx(
                    px = e.x,
                    py = e.y,
                    ax = p0.x.toFloat(),
                    ay = p0.y.toFloat(),
                    bx = p1.x.toFloat(),
                    by = p1.y.toFloat()
                )
                if (d <= hitThresholdPx && d < bestDist) {
                    bestDist = d
                    bestPoint = curr
                }
            }
        }
        val hit = bestPoint ?: return false
        onSegmentTap(hit)
        return true
    }

    private fun pointToSegmentDistancePx(
        px: Float,
        py: Float,
        ax: Float,
        ay: Float,
        bx: Float,
        by: Float
    ): Float {
        val vx = bx - ax
        val vy = by - ay
        val lenSq = vx * vx + vy * vy
        if (lenSq <= 1e-4f) return hypot(px - ax, py - ay)
        val t = (((px - ax) * vx + (py - ay) * vy) / lenSq).coerceIn(0f, 1f)
        val projX = ax + t * vx
        val projY = ay + t * vy
        return hypot(px - projX, py - projY)
    }
}

/**
 * Projects a directional translucent cyan heading cone behind the moving radio marker while
 * automatically honoring OSMDroid's mapOrientation (Course-Up or North-Up).
 */
internal class LiveHeadingConeOverlay(
    private val latitude: Double,
    private val longitude: Double,
    private val bearingDeg: Float,
    private val accuracyMeters: Float? = null
) : Overlay() {

    private val centerPx = Point()
    private val leftPx = Point()
    private val rightPx = Point()

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow || !latitude.isFinite() || !longitude.isFinite()) return
        val projection = mapView.projection ?: return
        val density = mapView.context.resources.displayMetrics.density

        val centerGeo = GeoPoint(latitude, longitude)
        projection.toPixels(centerGeo, centerPx)

        val (leftLat, leftLon) = LiveTravelTracker.destinationPoint(
            latDeg = latitude,
            lonDeg = longitude,
            bearingDeg = bearingDeg.toDouble() - 24.0,
            distanceMeters = 90.0
        )
        val (rightLat, rightLon) = LiveTravelTracker.destinationPoint(
            latDeg = latitude,
            lonDeg = longitude,
            bearingDeg = bearingDeg.toDouble() + 24.0,
            distanceMeters = 90.0
        )
        projection.toPixels(GeoPoint(leftLat, leftLon), leftPx)
        projection.toPixels(GeoPoint(rightLat, rightLon), rightPx)

        val cx = centerPx.x.toFloat()
        val cy = centerPx.y.toFloat()
        val coneLenPx = 38f * density

        val lDx = leftPx.x - cx
        val lDy = leftPx.y - cy
        val lLen = hypot(lDx, lDy).coerceAtLeast(1f)
        val rDx = rightPx.x - cx
        val rDy = rightPx.y - cy
        val rLen = hypot(rDx, rDy).coerceAtLeast(1f)

        val lx = cx + (lDx / lLen) * coneLenPx
        val ly = cy + (lDy / lLen) * coneLenPx
        val rx = cx + (rDx / rLen) * coneLenPx
        val ry = cy + (rDy / rLen) * coneLenPx

        val conePath = Path().apply {
            moveTo(cx, cy)
            lineTo(lx, ly)
            lineTo(rx, ry)
            close()
        }

        val accuracyPx = if (accuracyMeters != null && accuracyMeters.isFinite() && accuracyMeters in 3f..120f) {
            projection.metersToPixels(accuracyMeters).coerceIn(14f * density, 52f * density)
        } else {
            18f * density
        }
        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x2638BDF8
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, accuracyPx, haloPaint)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x4D38BDF8
            style = Paint.Style.FILL
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xCC38BDF8.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 1.6f * density
        }
        canvas.drawPath(conePath, fillPaint)
        canvas.drawPath(conePath, strokePaint)
    }
}

internal class NeighborLinksOverlay(
    private val directedEdges: List<DirectedNeighborEdgeUi>,
    nodes: List<MeshNode>,
    selfNode: MeshNode?
) : Overlay() {

    private data class ResolvedNeighborLine(
        val fromPoint: GeoPoint,
        val toPoint: GeoPoint,
        val edge: DirectedNeighborEdgeUi
    )

    private val pA = Point()
    private val pB = Point()
    private val arrowPath = Path()
    private val neighborLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val neighborArrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val resolvedLines: List<ResolvedNeighborLine> = buildList {
        val gpsByUnsignedNum = HashMap<Long, GeoPoint>(nodes.size + 1)
        fun register(node: MeshNode) {
            val lat = node.latitude
            val lon = node.longitude
            if (!node.hasValidGps || lat == null || lon == null) return
            val uNum = node.num ?: node.id.trim().removePrefix("!").toLongOrNull(16)
            if (uNum != null && uNum > 0L) {
                gpsByUnsignedNum.putIfAbsent(uNum, GeoPoint(lat, lon))
            }
        }
        selfNode?.let(::register)
        nodes.forEach(::register)

        directedEdges.forEach { edge ->
            val uFrom = MeshtasticBleParser.unsignedNodeNum(edge.fromNodeNum)
            val uTo = MeshtasticBleParser.unsignedNodeNum(edge.toNodeNum)
            // Deduplicate symmetric bidirectional lines so we draw one crisp link unless asymmetric/one-way
            if (!edge.isOneWay && !edge.isAsymmetric && uFrom > uTo) {
                return@forEach
            }
            val pFrom = gpsByUnsignedNum[uFrom] ?: return@forEach
            val pTo = gpsByUnsignedNum[uTo] ?: return@forEach
            add(ResolvedNeighborLine(pFrom, pTo, edge))
        }
    }

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow || resolvedLines.isEmpty()) return
        val projection = mapView.projection ?: return
        val density = mapView.context.resources.displayMetrics.density.coerceAtLeast(1f)

        neighborLinePaint.strokeWidth = 3.2f * density
        val linePaint = neighborLinePaint
        val arrowPaint = neighborArrowPaint
        val oneWayDash = DashPathEffect(floatArrayOf(9f * density, 5f * density), 0f)
        val deltaPillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = 0xEB0B1220.toInt()
        }
        val deltaPillBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f * density
            color = 0xFFF59E0B.toInt()
        }
        val deltaPillText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFDE68A.toInt()
            textSize = 9.5f * density
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }

        val drawnDeltaPairs = HashSet<Pair<Long, Long>>()

        resolvedLines.forEach { line ->
            projection.toPixels(line.fromPoint, pA)
            projection.toPixels(line.toPoint, pB)
            var x1 = pA.x.toFloat()
            var y1 = pA.y.toFloat()
            var x2 = pB.x.toFloat()
            var y2 = pB.y.toFloat()
            val dx = x2 - x1
            val dy = y2 - y1
            val len = hypot(dx, dy)
            if (len < 3f) return@forEach

            val edge = line.edge
            if (!edge.isOneWay && edge.isAsymmetric) {
                val offsetPx = 4f * density
                val nx = -dy / len
                val ny = dx / len
                x1 += nx * offsetPx
                y1 += ny * offsetPx
                x2 += nx * offsetPx
                y2 += ny * offsetPx
            }

            val colorInt = when {
                edge.snrDb > 0f -> 0xD910B981.toInt()
                edge.snrDb >= -10f -> 0xD9F59E0B.toInt()
                else -> 0xD9EF4444.toInt()
            }
            linePaint.color = colorInt
            linePaint.strokeWidth = if (edge.isAsymmetric || edge.isOneWay) 2.8f * density else 2.2f * density
            linePaint.pathEffect = if (edge.isOneWay) oneWayDash else null
            canvas.drawLine(x1, y1, x2, y2, linePaint)

            if (edge.isOneWay || edge.isAsymmetric) {
                val tipX = x1 + (x2 - x1) * 0.68f
                val tipY = y1 + (y2 - y1) * 0.68f
                val sizePx = 6.5f * density
                val angle = atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())
                val spread = 0.52
                arrowPath.reset()
                arrowPath.moveTo(tipX, tipY)
                arrowPath.lineTo(
                    tipX - (sizePx * cos(angle - spread)).toFloat(),
                    tipY - (sizePx * sin(angle - spread)).toFloat()
                )
                arrowPath.lineTo(
                    tipX - (sizePx * cos(angle + spread)).toFloat(),
                    tipY - (sizePx * sin(angle + spread)).toFloat()
                )
                arrowPath.close()
                arrowPaint.color = colorInt
                canvas.drawPath(arrowPath, arrowPaint)
            }

            val delta = edge.asymmetryDeltaDb
            if (!edge.isOneWay && edge.isAsymmetric && delta != null && len >= 60f * density) {
                val uA = MeshtasticBleParser.unsignedNodeNum(edge.fromNodeNum)
                val uB = MeshtasticBleParser.unsignedNodeNum(edge.toNodeNum)
                val pair = if (uA <= uB) uA to uB else uB to uA
                if (drawnDeltaPairs.add(pair)) {
                    val label = String.format(Locale.US, "\u0394%.0f dB", delta)
                    val cx = (x1 + x2) * 0.5f
                    val cy = (y1 + y2) * 0.5f
                    val textW = deltaPillText.measureText(label)
                    val pillW = max(textW + 10f * density, 38f * density)
                    val pillH = 15f * density
                    val rect = RectF(cx - pillW / 2f, cy - pillH / 2f, cx + pillW / 2f, cy + pillH / 2f)
                    canvas.drawRoundRect(rect, 4f * density, 4f * density, deltaPillBg)
                    canvas.drawRoundRect(rect, 4f * density, 4f * density, deltaPillBorder)
                    val textY = rect.centerY() - (deltaPillText.descent() + deltaPillText.ascent()) / 2f
                    canvas.drawText(label, cx, textY, deltaPillText)
                }
            }
        }
    }
}

internal class TerrainGridOverlay : Overlay() {
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x5538BDF8
        strokeWidth = 1.6f
        style = Paint.Style.STROKE
        pathEffect = DashPathEffect(floatArrayOf(8f, 6f), 0f)
    }
    private val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xCC090E14.toInt()
        style = Paint.Style.FILL
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF94A3B8.toInt()
        textSize = 24f
        typeface = Typeface.MONOSPACE
    }

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow || mapView.width <= 0 || mapView.height <= 0) return
        val box = mapView.boundingBox ?: return
        val latSpan = (box.latNorth - box.latSouth).coerceAtLeast(1e-5)
        val lonSpan = (box.lonEast - box.lonWest).coerceAtLeast(1e-5)
        val stepDeg = niceGridStepDeg(maxOf(latSpan, lonSpan))
        val proj = mapView.projection
        val pt = Point()
        val density = mapView.context.resources.displayMetrics.density
        linePaint.strokeWidth = 1.2f * density
        labelPaint.textSize = 10.5f * density

        val startLat = kotlin.math.floor(box.latSouth / stepDeg) * stepDeg
        var lat = startLat
        var latGuards = 0
        while (lat <= box.latNorth + stepDeg * 0.1 && latGuards < 24) {
            latGuards++
            proj.toPixels(GeoPoint(lat, box.lonWest), pt)
            val y = pt.y.toFloat()
            if (y in 0f..mapView.height.toFloat()) {
                canvas.drawLine(0f, y, mapView.width.toFloat(), y, linePaint)
                val label = String.format(Locale.US, "%.2f°", lat)
                val tw = labelPaint.measureText(label)
                val rect = RectF(6f * density, y - 14f * density, 14f * density + tw, y - 2f * density)
                canvas.drawRoundRect(rect, 3f * density, 3f * density, pillBgPaint)
                canvas.drawText(label, 10f * density, y - 4.5f * density, labelPaint)
            }
            lat += stepDeg
        }

        val startLon = kotlin.math.floor(box.lonWest / stepDeg) * stepDeg
        var lon = startLon
        var lonGuards = 0
        while (lon <= box.lonEast + stepDeg * 0.1 && lonGuards < 24) {
            lonGuards++
            proj.toPixels(GeoPoint(box.latNorth, lon), pt)
            val x = pt.x.toFloat()
            if (x in 0f..mapView.width.toFloat()) {
                canvas.drawLine(x, 0f, x, mapView.height.toFloat(), linePaint)
                val label = String.format(Locale.US, "%.2f°", lon)
                val tw = labelPaint.measureText(label)
                val rect = RectF(x + 4f * density, 8f * density, x + 12f * density + tw, 22f * density)
                canvas.drawRoundRect(rect, 3f * density, 3f * density, pillBgPaint)
                canvas.drawText(label, x + 8f * density, 18.5f * density, labelPaint)
            }
            lon += stepDeg
        }
    }

    private fun niceGridStepDeg(spanDeg: Double): Double {
        val raw = spanDeg / 4.0
        val candidates = doubleArrayOf(0.005, 0.01, 0.02, 0.05, 0.1, 0.25, 0.5, 1.0, 2.0, 5.0, 10.0)
        return candidates.firstOrNull { it >= raw } ?: 10.0
    }
}


