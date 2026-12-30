package us.lemesh.nodedb.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Point
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.view.MotionEvent
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toDrawable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import us.lemesh.nodedb.BuildConfig
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.ViewshedPointStatus
import us.lemesh.nodedb.ui.theme.HorizonColors
import org.osmdroid.tileprovider.MapTileProviderBasic
import org.osmdroid.tileprovider.tilesource.ITileSource
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.TilesOverlay
import kotlin.math.hypot
import kotlin.math.max

const val CARTO_API_KEY_PLACEHOLDER = "CARTO_API_KEY_DEFAULT_VALUE"

fun resolveCartoApiKey(rawKey: String = BuildConfig.CARTO_API_KEY): String? {
    val trimmed = rawKey.trim()
    if (trimmed.isEmpty() || trimmed == CARTO_API_KEY_PLACEHOLDER) return null
    return trimmed
}

fun isCartoKeyConfigured(rawKey: String = BuildConfig.CARTO_API_KEY): Boolean {
    return resolveCartoApiKey(rawKey) != null
}

fun buildCartoTileUrl(
    baseUrl: String,
    zoom: Int,
    x: Int,
    y: Int,
    apiKey: String? = resolveCartoApiKey()
): String {
    val path = "$baseUrl$zoom/$x/$y.png"
    return if (!apiKey.isNullOrBlank()) {
        "$path?key=${Uri.encode(apiKey)}"
    } else {
        path
    }
}

fun createCartoTileSource(
    styleSlug: String,
    apiKey: String? = resolveCartoApiKey()
): OnlineTileSourceBase {
    val cleanSlug = styleSlug.trim('/')
    return object : OnlineTileSourceBase(
        "Carto_${cleanSlug}_256",
        0,
        20,
        256,
        ".png",
        arrayOf(
            "https://a.basemaps.cartocdn.com/rastertiles/$cleanSlug/",
            "https://b.basemaps.cartocdn.com/rastertiles/$cleanSlug/",
            "https://c.basemaps.cartocdn.com/rastertiles/$cleanSlug/",
            "https://d.basemaps.cartocdn.com/rastertiles/$cleanSlug/"
        ),
        "© OpenStreetMap contributors © CARTO"
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            return buildCartoTileUrl(
                baseUrl = baseUrl,
                zoom = MapTileIndex.getZoom(pMapTileIndex),
                x = MapTileIndex.getX(pMapTileIndex),
                y = MapTileIndex.getY(pMapTileIndex),
                apiKey = apiKey
            )
        }
    }
}

private val SharedOpenTopoSource: OnlineTileSourceBase by lazy {
    object : OnlineTileSourceBase(
        "OpenTopoMap_Shared",
        0,
        17,
        256,
        ".png",
        arrayOf(
            "https://a.tile.opentopomap.org/",
            "https://b.tile.opentopomap.org/",
            "https://c.tile.opentopomap.org/"
        ),
        "© OpenStreetMap contributors, SRTM | © OpenTopoMap"
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            return baseUrl +
                MapTileIndex.getZoom(pMapTileIndex) + "/" +
                MapTileIndex.getX(pMapTileIndex) + "/" +
                MapTileIndex.getY(pMapTileIndex) + mImageFilenameEnding
        }
    }
}

fun buildEsriImageryTileUrl(zoom: Int, x: Int, y: Int): String =
    "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/$zoom/$y/$x"

fun buildEsriBoundariesTileUrl(zoom: Int, x: Int, y: Int): String =
    "https://services.arcgisonline.com/ArcGIS/rest/services/Reference/World_Boundaries_and_Places/MapServer/tile/$zoom/$y/$x"

fun buildCartoDarkOnlyLabelsUrl(
    baseUrl: String,
    zoom: Int,
    x: Int,
    y: Int,
    apiKey: String? = resolveCartoApiKey()
): String {
    val path = "$baseUrl$zoom/$x/$y.png"
    return if (!apiKey.isNullOrBlank()) {
        "$path?key=${Uri.encode(apiKey)}"
    } else {
        path
    }
}

val SharedUsgsTopoSource: OnlineTileSourceBase by lazy {
    object : OnlineTileSourceBase(
        "USGS_Topo_Shared",
        0,
        16,
        256,
        "",
        arrayOf("https://basemap.nationalmap.gov/arcgis/rest/services/USGSTopo/MapServer/tile/"),
        "USGS The National Map"
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            return baseUrl +
                MapTileIndex.getZoom(pMapTileIndex) + "/" +
                MapTileIndex.getY(pMapTileIndex) + "/" +
                MapTileIndex.getX(pMapTileIndex)
        }
    }
}

fun mapAttributionFor(layer: MapBaseLayer): String = when (layer) {
    MapBaseLayer.DARK_MATTER,
    MapBaseLayer.DARK_NO_LABELS,
    MapBaseLayer.POSITRON,
    MapBaseLayer.POSITRON_NO_LABELS,
    MapBaseLayer.VOYAGER,
    MapBaseLayer.VOYAGER_NO_LABELS ->
        if (isCartoKeyConfigured()) "© OpenStreetMap contributors © CARTO" else "© OpenStreetMap contributors"
    MapBaseLayer.OSM_STANDARD -> "© OpenStreetMap contributors"
    MapBaseLayer.OPEN_TOPO -> "© OpenStreetMap contributors, SRTM | © OpenTopoMap"
    MapBaseLayer.USGS_TOPO -> "USGS The National Map"
    MapBaseLayer.ESRI_SATELLITE -> "Tiles © Esri — Source: Esri, Maxar, Earthstar Geographics"
    MapBaseLayer.ESRI_HYBRID -> "Tiles © Esri — Source: Esri, Maxar, Earthstar Geographics | © CARTO"
    MapBaseLayer.ESRI_TERRAIN_RELIEF -> "Tiles © Esri — Source: Esri, USGS, NOAA"
}

val SharedEsriSatelliteSource: OnlineTileSourceBase by lazy {
    object : OnlineTileSourceBase(
        "Esri_World_Imagery",
        0,
        19,
        256,
        "",
        arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/"),
        "Esri, Maxar, Earthstar Geographics"
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            return buildEsriImageryTileUrl(
                zoom = MapTileIndex.getZoom(pMapTileIndex),
                x = MapTileIndex.getX(pMapTileIndex),
                y = MapTileIndex.getY(pMapTileIndex)
            )
        }
    }
}

val SharedEsriBoundariesOverlaySource: OnlineTileSourceBase by lazy {
    object : OnlineTileSourceBase(
        "Esri_World_Boundaries_Places",
        0,
        19,
        256,
        "",
        arrayOf("https://services.arcgisonline.com/ArcGIS/rest/services/Reference/World_Boundaries_and_Places/MapServer/tile/"),
        "Esri"
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            return buildEsriBoundariesTileUrl(
                zoom = MapTileIndex.getZoom(pMapTileIndex),
                x = MapTileIndex.getX(pMapTileIndex),
                y = MapTileIndex.getY(pMapTileIndex)
            )
        }
    }
}

val SharedCartoDarkOnlyLabelsSource: OnlineTileSourceBase by lazy {
    val apiKey = resolveCartoApiKey()
    object : OnlineTileSourceBase(
        "Carto_Dark_Only_Labels",
        0,
        20,
        256,
        ".png",
        arrayOf(
            "https://a.basemaps.cartocdn.com/dark_only_labels/",
            "https://b.basemaps.cartocdn.com/dark_only_labels/",
            "https://c.basemaps.cartocdn.com/dark_only_labels/",
            "https://d.basemaps.cartocdn.com/dark_only_labels/"
        ),
        "© OpenStreetMap contributors © CARTO"
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            return buildCartoDarkOnlyLabelsUrl(
                baseUrl = baseUrl,
                zoom = MapTileIndex.getZoom(pMapTileIndex),
                x = MapTileIndex.getX(pMapTileIndex),
                y = MapTileIndex.getY(pMapTileIndex),
                apiKey = apiKey
            )
        }
    }
}

fun buildEsriTerrainReliefTileUrl(zoom: Int, x: Int, y: Int): String =
    "https://server.arcgisonline.com/ArcGIS/rest/services/World_Topo_Map/MapServer/tile/$zoom/$y/$x"

val SharedEsriTerrainReliefSource: OnlineTileSourceBase by lazy {
    object : OnlineTileSourceBase(
        "Esri_World_Terrain_Relief",
        0,
        19,
        256,
        "",
        arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/World_Topo_Map/MapServer/tile/"),
        "Esri, HERE, Garmin, USGS, Intermap, INCREMENT P"
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            return buildEsriTerrainReliefTileUrl(
                zoom = MapTileIndex.getZoom(pMapTileIndex),
                x = MapTileIndex.getX(pMapTileIndex),
                y = MapTileIndex.getY(pMapTileIndex)
            )
        }
    }
}

private val cachedCartoTileSources: Map<MapBaseLayer, OnlineTileSourceBase> by lazy {
    val apiKey = resolveCartoApiKey()
    MapBaseLayer.entries
        .mapNotNull { layer ->
            layer.cartoStyleSlug?.let { slug ->
                layer to createCartoTileSource(styleSlug = slug, apiKey = apiKey)
            }
        }
        .toMap()
}

fun rfMapTileSource(layer: MapBaseLayer): ITileSource = when (layer) {
    MapBaseLayer.OSM_STANDARD -> TileSourceFactory.MAPNIK
    MapBaseLayer.OPEN_TOPO -> SharedOpenTopoSource
    MapBaseLayer.USGS_TOPO -> SharedUsgsTopoSource
    MapBaseLayer.ESRI_SATELLITE, MapBaseLayer.ESRI_HYBRID -> SharedEsriSatelliteSource
    MapBaseLayer.ESRI_TERRAIN_RELIEF -> SharedEsriTerrainReliefSource
    else -> {
        if (layer.requiresCartoKey && !isCartoKeyConfigured()) {
            TileSourceFactory.MAPNIK
        } else {
            cachedCartoTileSources[layer] ?: TileSourceFactory.MAPNIK
        }
    }
}

/**
 * Holds cached OSMDroid [TilesOverlay] instances for Hybrid mode (Esri Boundaries + CARTO Dark Labels)
 * rendered immediately above Satellite base tiles and strictly below all RF/node/cluster layers.
 */
class HybridOverlayHolder(context: Context) {
    private val appContext = context.applicationContext
    private var boundariesProvider: MapTileProviderBasic? = null
    private var labelsProvider: MapTileProviderBasic? = null
    private var cachedOverlays: List<TilesOverlay>? = null

    fun getOverlays(): List<TilesOverlay> {
        cachedOverlays?.let { return it }
        val bProvider = MapTileProviderBasic(appContext, SharedEsriBoundariesOverlaySource).also {
            boundariesProvider = it
        }
        val lProvider = MapTileProviderBasic(appContext, SharedCartoDarkOnlyLabelsSource).also {
            labelsProvider = it
        }
        val boundariesOverlay = TilesOverlay(bProvider, appContext).apply {
            loadingBackgroundColor = android.graphics.Color.TRANSPARENT
            loadingLineColor = android.graphics.Color.TRANSPARENT
        }
        val labelsOverlay = TilesOverlay(lProvider, appContext).apply {
            loadingBackgroundColor = android.graphics.Color.TRANSPARENT
            loadingLineColor = android.graphics.Color.TRANSPARENT
        }
        return listOf(boundariesOverlay, labelsOverlay).also {
            cachedOverlays = it
        }
    }

    fun dispose() {
        cachedOverlays = null
        runCatching { boundariesProvider?.detach() }
        runCatching { labelsProvider?.detach() }
        boundariesProvider = null
        labelsProvider = null
    }
}

open class PassivePolygon(mapView: MapView) : Polygon(mapView) {
    init {
        infoWindow = null
    }

    override fun showInfoWindow() = Unit

    override fun onSingleTapConfirmed(event: MotionEvent, mapView: MapView): Boolean = false
}

open class PassivePolyline(mapView: MapView) : Polyline(mapView) {
    init {
        infoWindow = null
    }

    override fun showInfoWindow() = Unit

    override fun onSingleTapConfirmed(event: MotionEvent, mapView: MapView): Boolean = false
}

class InteractivePolyline(
    mapView: MapView,
    private val passThroughWhen: () -> Boolean = { false }
) : Polyline(mapView) {
    init {
        infoWindow = null
    }

    override fun showInfoWindow() = Unit

    override fun onSingleTapConfirmed(event: MotionEvent, mapView: MapView): Boolean {
        if (passThroughWhen()) return false
        return super.onSingleTapConfirmed(event, mapView)
    }
}

open class CanvasBitmapOverlay(
    var position: GeoPoint,
    var bitmap: Bitmap,
    var anchorX: Float = 0.5f,
    var anchorY: Float = 0.5f,
    private val minTouchTargetDp: Float = 48f,
    private val onClick: ((GeoPoint) -> Boolean)? = null
) : Overlay() {
    private val screenPoint = Point()
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow || bitmap.isRecycled) return
        val projection = mapView.projection ?: return
        projection.toPixels(position, screenPoint)
        val left = screenPoint.x.toFloat() - bitmap.width * anchorX
        val top = screenPoint.y.toFloat() - bitmap.height * anchorY
        if (left + bitmap.width < 0f || top + bitmap.height < 0f ||
            left > canvas.width.toFloat() || top > canvas.height.toFloat()
        ) {
            return
        }
        canvas.drawBitmap(bitmap, left, top, bitmapPaint)
    }

    override fun onSingleTapConfirmed(e: MotionEvent, mapView: MapView): Boolean {
        val handler = onClick ?: return false
        val projection = mapView.projection ?: return false
        projection.toPixels(position, screenPoint)
        val density = mapView.resources.displayMetrics.density.coerceAtLeast(1f)
        val minSizePx = minTouchTargetDp * density
        val left = screenPoint.x.toFloat() - bitmap.width * anchorX
        val top = screenPoint.y.toFloat() - bitmap.height * anchorY
        val right = left + bitmap.width
        val bottom = top + bitmap.height
        val padX = ((minSizePx - bitmap.width) / 2f).coerceAtLeast(4f * density)
        val padY = ((minSizePx - bitmap.height) / 2f).coerceAtLeast(4f * density)
        val hit = e.x in (left - padX)..(right + padX) &&
            e.y in (top - padY)..(bottom + padY)
        return if (hit) handler(position) else false
    }
}

class TxRxEndpointCanvasOverlay(
    private val controller: RfPinDragController,
    private val txBitmap: Bitmap,
    private val rxBitmap: Bitmap,
    private val isPlacementArmed: Boolean,
    private val onEndpointPinTap: (RfPinEndpoint) -> Unit
) : Overlay() {
    private val screenPoint = Point()
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow) return
        val projection = mapView.projection ?: return

        controller.txPosition?.let { txPos ->
            if (!txBitmap.isRecycled) {
                projection.toPixels(txPos, screenPoint)
                val left = screenPoint.x.toFloat() - txBitmap.width * 0.5f
                val top = screenPoint.y.toFloat() - txBitmap.height * 0.92f
                canvas.drawBitmap(txBitmap, left, top, bitmapPaint)
            }
        }
        controller.rxPosition?.let { rxPos ->
            if (!rxBitmap.isRecycled) {
                projection.toPixels(rxPos, screenPoint)
                val left = screenPoint.x.toFloat() - rxBitmap.width * 0.5f
                val top = screenPoint.y.toFloat() - rxBitmap.height * 0.92f
                canvas.drawBitmap(rxBitmap, left, top, bitmapPaint)
            }
        }
    }

    override fun onSingleTapConfirmed(e: MotionEvent, mapView: MapView): Boolean {
        if (isPlacementArmed) return false
        val projection = mapView.projection ?: return false
        val density = mapView.resources.displayMetrics.density.coerceAtLeast(1f)
        val minHitPx = 48f * density

        fun hits(pos: GeoPoint?, bmp: Bitmap): Boolean {
            if (pos == null || bmp.isRecycled) return false
            projection.toPixels(pos, screenPoint)
            val left = screenPoint.x.toFloat() - bmp.width * 0.5f
            val top = screenPoint.y.toFloat() - bmp.height * 0.92f
            val padX = ((minHitPx - bmp.width) / 2f).coerceAtLeast(4f * density)
            val padY = ((minHitPx - bmp.height) / 2f).coerceAtLeast(4f * density)
            return e.x in (left - padX)..(left + bmp.width + padX) &&
                e.y in (top - padY)..(top + bmp.height + padY)
        }

        // Check RX second-drawn (on top) first, then TX.
        if (hits(controller.rxPosition, rxBitmap)) {
            onEndpointPinTap(RfPinEndpoint.RX)
            return true
        }
        if (hits(controller.txPosition, txBitmap)) {
            onEndpointPinTap(RfPinEndpoint.TX)
            return true
        }
        return false
    }
}

enum class RfPinEndpoint {
    TX,
    RX
}

class RfPinDragController {
    var txPosition: GeoPoint? = null
    var rxPosition: GeoPoint? = null
    var connectingLine: PassivePolyline? = null
    var draggingTarget: RfPinEndpoint? = null
    var downScreenX: Float = 0f
    var downScreenY: Float = 0f
    var touchOffsetX: Float = 0f
    var touchOffsetY: Float = 0f
    var hasMovedBeyondSlop: Boolean = false
}

class DirectRfPinDragOverlay(
    private val controller: RfPinDragController,
    private val onTxDragEnd: (Double, Double) -> Unit,
    private val onRxDragEnd: (Double, Double) -> Unit,
    private val onEndpointPinTap: (RfPinEndpoint) -> Unit,
    private val onDragStart: () -> Unit = {},
    private val isTxLocked: Boolean = false,
    private val isRxLocked: Boolean = false,
    private val isPlacementArmed: Boolean = false
) : Overlay() {

    private val scratchPointA = Point()
    private val scratchPointB = Point()

    override fun draw(c: Canvas?, osmv: MapView?, shadow: Boolean) = Unit

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent, mapView: MapView): Boolean {
        val density = mapView.resources.displayMetrics.density
        val hitRadiusPx = 42f * density
        val headCenterOffsetYPx = 18f * density
        val touchSlopPx = 6f * density

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (isPlacementArmed || event.pointerCount != 1) return false

                val txPos = controller.txPosition
                val rxPos = controller.rxPosition

                val txDist = if (txPos != null) {
                    mapView.projection.toPixels(txPos, scratchPointA)
                    hypot(
                        event.x - scratchPointA.x.toFloat(),
                        event.y - (scratchPointA.y.toFloat() - headCenterOffsetYPx)
                    )
                } else {
                    Float.MAX_VALUE
                }

                val rxDist = if (rxPos != null) {
                    mapView.projection.toPixels(rxPos, scratchPointB)
                    hypot(
                        event.x - scratchPointB.x.toFloat(),
                        event.y - (scratchPointB.y.toFloat() - headCenterOffsetYPx)
                    )
                } else {
                    Float.MAX_VALUE
                }

                val chosenTarget: RfPinEndpoint?
                val chosenPoint: Point?
                when {
                    txDist <= hitRadiusPx && txDist <= rxDist -> {
                        chosenTarget = RfPinEndpoint.TX
                        chosenPoint = scratchPointA
                    }
                    rxDist <= hitRadiusPx -> {
                        chosenTarget = RfPinEndpoint.RX
                        chosenPoint = scratchPointB
                    }
                    else -> {
                        chosenTarget = null
                        chosenPoint = null
                    }
                }

                if (chosenTarget != null && chosenPoint != null) {
                    controller.draggingTarget = chosenTarget
                    controller.downScreenX = event.x
                    controller.downScreenY = event.y
                    controller.touchOffsetX = chosenPoint.x.toFloat() - event.x
                    controller.touchOffsetY = chosenPoint.y.toFloat() - event.y
                    controller.hasMovedBeyondSlop = false
                    return true
                }
                return false
            }

            MotionEvent.ACTION_MOVE -> {
                val activeTarget = controller.draggingTarget ?: return false
                if (event.pointerCount > 1) return true
                val targetLocked = when (activeTarget) {
                    RfPinEndpoint.TX -> isTxLocked
                    RfPinEndpoint.RX -> isRxLocked
                }
                if (targetLocked) return true

                val dx = event.x - controller.downScreenX
                val dy = event.y - controller.downScreenY
                if (!controller.hasMovedBeyondSlop && hypot(dx, dy) > touchSlopPx) {
                    controller.hasMovedBeyondSlop = true
                    onDragStart()
                }

                if (controller.hasMovedBeyondSlop) {
                    val geo = mapView.projection.fromPixels(
                        (event.x + controller.touchOffsetX).toInt(),
                        (event.y + controller.touchOffsetY).toInt()
                    ) as GeoPoint

                    when (activeTarget) {
                        RfPinEndpoint.TX -> controller.txPosition = geo
                        RfPinEndpoint.RX -> controller.rxPosition = geo
                    }

                    val txPos = controller.txPosition
                    val rxPos = controller.rxPosition
                    if (txPos != null && rxPos != null) {
                        controller.connectingLine?.setPoints(listOf(txPos, rxPos))
                    }
                    mapView.invalidate()
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val finishedTarget = controller.draggingTarget ?: return false
                val moved = controller.hasMovedBeyondSlop
                controller.draggingTarget = null
                controller.hasMovedBeyondSlop = false

                if (event.actionMasked == MotionEvent.ACTION_UP) {
                    if (moved) {
                        val finalPos = when (finishedTarget) {
                            RfPinEndpoint.TX -> controller.txPosition
                            RfPinEndpoint.RX -> controller.rxPosition
                        }
                        if (finalPos != null) {
                            when (finishedTarget) {
                                RfPinEndpoint.TX -> onTxDragEnd(finalPos.latitude, finalPos.longitude)
                                RfPinEndpoint.RX -> onRxDragEnd(finalPos.latitude, finalPos.longitude)
                            }
                        }
                    } else {
                        onEndpointPinTap(finishedTarget)
                    }
                }
                return true
            }
        }
        return false
    }
}

@Composable
fun RfMapLifecycleEffect(
    lifecycleOwner: LifecycleOwner,
    mapView: MapView?
) {
    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView?.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView?.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
}

@Composable
fun RfCrosshairReticle(
    isTxTarget: Boolean,
    modifier: Modifier = Modifier
) {
    val crosshairColor = if (isTxTarget) HorizonColors.snrMarginal else HorizonColors.accent
    val haloColor = Color(0xFF070B10)
    ComposeCanvas(modifier = modifier.size(32.dp)) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val armOuter = size.minDimension * 0.44f
        val armInner = size.minDimension * 0.18f
        val outerStroke = 4.dp.toPx()
        val innerStroke = 2.dp.toPx()

        fun drawArm(start: Offset, end: Offset) {
            drawLine(
                color = haloColor.copy(alpha = 0.85f),
                start = start,
                end = end,
                strokeWidth = outerStroke
            )
            drawLine(
                color = crosshairColor.copy(alpha = 0.92f),
                start = start,
                end = end,
                strokeWidth = innerStroke
            )
        }

        drawArm(Offset(cx - armOuter, cy), Offset(cx - armInner, cy))
        drawArm(Offset(cx + armInner, cy), Offset(cx + armOuter, cy))
        drawArm(Offset(cx, cy - armOuter), Offset(cx, cy - armInner))
        drawArm(Offset(cx, cy + armInner), Offset(cx, cy + armOuter))

        drawCircle(
            color = haloColor.copy(alpha = 0.9f),
            radius = 3.2.dp.toPx(),
            center = Offset(cx, cy)
        )
        drawCircle(
            color = Color.White,
            radius = 1.6.dp.toPx(),
            center = Offset(cx, cy)
        )
    }
}

fun resolveInitialRfMapCenter(
    txLat: Double?,
    txLon: Double?,
    rxLat: Double?,
    rxLon: Double?,
    existingNodes: List<MeshNode>
): GeoPoint = when {
    txLat != null && txLon != null && rxLat != null && rxLon != null ->
        GeoPoint((txLat + rxLat) * 0.5, (txLon + rxLon) * 0.5)
    txLat != null && txLon != null -> GeoPoint(txLat, txLon)
    rxLat != null && rxLon != null -> GeoPoint(rxLat, rxLon)
    else -> {
        val fallbackNode = existingNodes.firstOrNull { it.isSelf && it.hasValidGps }
            ?: existingNodes.firstOrNull { it.hasValidGps }
        if (fallbackNode != null) {
            GeoPoint(fallbackNode.latitude!!, fallbackNode.longitude!!)
        } else {
            us.lemesh.nodedb.data.BrandingRuntime.defaultMapCenter().let { GeoPoint(it.first, it.second) }
        }
    }
}

fun zoomMapToBoundsSafely(
    mapView: MapView,
    northLat: Double,
    eastLon: Double,
    southLat: Double,
    westLon: Double
) {
    val box = BoundingBox(northLat, eastLon, southLat, westLon)
    mapView.post {
        if (mapView.isAttachedToWindow && mapView.width > 0 && mapView.height > 0) {
            mapView.zoomToBoundingBox(box, true, 36)
        }
    }
}

fun colorForRfHopStatus(status: ViewshedPointStatus): Int = when (status) {
    ViewshedPointStatus.CLEAR -> 0xFF2EE59A.toInt()
    ViewshedPointStatus.GRAZING -> 0xFFF5B942.toInt()
    ViewshedPointStatus.OBSTRUCTED -> 0xFFFF5A6E.toInt()
}

fun createRfNetworkDotBitmap(
    context: Context,
    node: MeshNode,
    isCoveredClear: Boolean = false
): Bitmap {
    val density = context.resources.displayMetrics.density
    val size = (if (isCoveredClear) 24f else 18f) * density
    val bitmap = createBitmap(size.toInt(), size.toInt(), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cx = size / 2f
    val cy = size / 2f

    if (isCoveredClear) {
        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x5522C55E
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, size * 0.48f, haloPaint)
    }

    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF0B1120.toInt()
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, (if (isCoveredClear) 7.5f else 6f) * density, borderPaint)

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isCoveredClear) 0xFF22C55E.toInt() else node.effectiveColorInt
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, (if (isCoveredClear) 5.8f else 4.4f) * density, fillPaint)
    return bitmap
}

fun createRfNetworkDotDrawable(
    context: Context,
    node: MeshNode,
    isCoveredClear: Boolean = false
): BitmapDrawable = createRfNetworkDotBitmap(context, node, isCoveredClear).toDrawable(context.resources)

fun createRfEndpointTeardropBitmap(
    context: Context,
    label: String,
    accentColor: Int
): Bitmap {
    val density = context.resources.displayMetrics.density
    val headR = 14.5f * density
    val w = (headR * 2f + 12f * density).toInt()
    val h = (headR * 2f + 18f * density).toInt()
    val bitmap = createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val cx = w / 2f
    val headCy = headR + 4f * density
    val tipY = h - 3.5f * density

    // Soft outer halo behind pin head
    val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = (accentColor and 0x00FFFFFF) or 0x55000000
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, headCy, headR + 3.2f * density, haloPaint)

    // Teardrop silhouette path (head + pointer tip)
    val pinPath = Path().apply {
        val arcRect = RectF(cx - headR, headCy - headR, cx + headR, headCy + headR)
        arcTo(arcRect, 145f, 250f, true)
        quadTo(cx + headR * 0.55f, headCy + headR * 1.15f, cx, tipY)
        quadTo(cx - headR * 0.55f, headCy + headR * 1.15f, cx - headR * 0.819f, headCy + headR * 0.574f)
        close()
    }

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accentColor
        style = Paint.Style.FILL
    }
    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF0B1120.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 2.4f * density
        strokeJoin = Paint.Join.ROUND
    }
    canvas.drawPath(pinPath, fillPaint)
    canvas.drawPath(pinPath, strokePaint)

    // Crisp target anchor dot at tip coordinate
    val tipRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF0B1120.toInt()
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, tipY, 2.8f * density, tipRingPaint)
    val tipCenterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accentColor
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, tipY, 1.4f * density, tipCenterPaint)

    // Bold dark badge label centered inside teardrop head
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF0B1120.toInt()
        textSize = 11f * density
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    val base = headCy - (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText(label, cx, base, textPaint)

    return bitmap
}

fun createRfEndpointBadgeDrawable(
    context: Context,
    label: String,
    accentColor: Int
): BitmapDrawable = createRfEndpointTeardropBitmap(context, label, accentColor).toDrawable(context.resources)
