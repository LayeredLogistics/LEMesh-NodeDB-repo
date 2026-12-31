package us.lemesh.nodedb.feature.topology3d

import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Terrain
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.FileProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import us.lemesh.nodedb.data.BrandingRuntime
import us.lemesh.nodedb.data.DirectedNeighborEdgeUi
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.TracerouteRecordEntity
import us.lemesh.nodedb.ui.isCartoKeyConfigured
import us.lemesh.nodedb.ui.rememberHorizonAdaptiveInfo
import us.lemesh.nodedb.ui.state.MapViewportState
import java.io.File
import java.io.FileOutputStream

@Composable
fun Topology3DToggle(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.testTag("topology_3d_toggle"),
        shape = RoundedCornerShape(14.dp),
        color = Color(0xEB061018),
        border = BorderStroke(1.dp, Color(0xFF3ED6EA).copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Rounded.Terrain, contentDescription = "Open 3D mesh topology", tint = Color(0xFF3ED6EA))
            Text("3D", color = Color(0xFFF3FAFD), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        }
    }
}

@Composable
fun Topology3DScreen(
    nodes: List<MeshNode>,
    neighborEdges: List<DirectedNeighborEdgeUi>,
    tracerouteHistory: List<TracerouteRecordEntity>,
    viewportState: MapViewportState,
    modemPreset: String?,
    viewshed: us.lemesh.nodedb.data.ViewshedResult? = null,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bridge = remember { Topology3DBridge() }
    val repository = remember {
        TopologyRuntime.ensureStarted()
    }
    var layers by remember { mutableStateOf(TopologyLayerState()) }
    var presentation by remember { mutableStateOf(false) }
    var demo by remember { mutableStateOf(nodes.none { it.hasValidGps }) }
    var showLayers by remember { mutableStateOf(false) }
    var selectedHex by remember { mutableStateOf<String?>(null) }
    var camera by remember {
        mutableStateOf(
            TopologyCameraState(
                lat = viewportState.cameraLat ?: BrandingRuntime.defaultMapCenter().first,
                lon = viewportState.cameraLon ?: BrandingRuntime.defaultMapCenter().second,
                zoom = viewportState.cameraZoom ?: 10.4,
                bearing = viewportState.cameraBearingDeg.toDouble(),
                pitch = 54.0
            )
        )
    }
    var exaggeration by remember { mutableFloatStateOf(1.65f) }
    var diagnosisText by remember { mutableStateOf<String?>(null) }
    var unmapped by remember { mutableStateOf(0) }
    var brandingOn by remember { mutableStateOf(true) }
    var quality by remember { mutableStateOf("auto") }
    var showViewshed by remember { mutableStateOf(true) }
    var backtestText by remember { mutableStateOf<String?>(null) }
    val cartoEnabled = true

    fun currentNodes(): List<TopologySceneNode> {
        val live = TopologySceneMapper.nodesFromMesh(nodes, privacy = presentation || layers.privacy, nowMs = System.currentTimeMillis())
        return if (demo && live.none { it.latitude != null }) TopologyDemoCatalog.nodes() else live
    }

    fun currentLinks(): List<TopologySceneLink> {
        val seeded = TopologySceneMapper.linksFromNeighbors(neighborEdges) + repository.snapshotLinks()
        return if (demo && seeded.isEmpty()) TopologyDemoCatalog.links() else seeded.distinctBy { "${it.fromNodeNum}>${it.toNodeNum}" }
    }

    fun pushInit() {
        val sceneNodes = currentNodes()
        unmapped = TopologySceneMapper.unmappedCount(sceneNodes)
        repository.rememberNodes(sceneNodes.map { it.nodeNum })
        repository.modemPreset = modemPreset
        repository.seedLinks(currentLinks())
        tracerouteHistory.take(8).forEach { record ->
            TopologySceneMapper.tracesFromHistory(listOf(record)).forEach {
                repository.ingestTrace(it, timedOut = !it.hasReturnPath, nowMs = it.timestampMs)
            }
        }
        bridge.send(
            TopologyJson.initMessage(
                nodes = sceneNodes,
                links = currentLinks(),
                camera = camera,
                layers = layers.copy(exaggeration = exaggeration, privacy = presentation || layers.privacy),
                cartoEnabled = cartoEnabled,
                demo = demo,
                presentation = presentation,
                modemPreset = modemPreset,
                unmappedCount = unmapped,
                branding = brandingOn,
                brandText = if (brandingOn) "Lake Effect Mesh · lemesh.us" else "MeshHorizon",
                quality = quality
            )
        )
        viewshed?.let { result ->
            val stream = java.io.ByteArrayOutputStream()
            result.bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, stream)
            val url = "data:image/png;base64," + android.util.Base64.encodeToString(stream.toByteArray(), android.util.Base64.NO_WRAP)
            bridge.send(TopologyJson.viewshedMessage(url, result.northLat, result.southLat, result.westLon, result.eastLon))
        }
        backtestText = TopologyBacktest.run(tracerouteHistory, currentLinks()).summary()
        if (demo) {
            val now = System.currentTimeMillis()
            TopologyDemoCatalog.samplePackets(now).forEach { repository.ingest(it, now) }
            val trace = TopologyDemoCatalog.traceroute()
            repository.ingestTrace(trace, timedOut = false, nowMs = now)
            bridge.send(TopologyJson.traceroute(trace, emptyList(), repository.state.value.lastTrace?.diagnosis))
        } else {
            repository.state.value.lastTrace?.let { session ->
                val trace = TopologyDecodedTrace(
                    packetId = session.requestPacketId,
                    requestId = session.requestPacketId,
                    timestampMs = session.updatedAtMs,
                    requesterNodeNum = session.requesterNodeNum,
                    responderNodeNum = session.responderNodeNum,
                    isReply = session.returnHops.isNotEmpty(),
                    forwardHops = session.forwardHops,
                    returnHops = session.returnHops,
                    hasReturnPath = session.returnHops.isNotEmpty()
                )
                bridge.send(TopologyJson.traceroute(trace, session.estimatedReturnHops, session.diagnosis))
                diagnosisText = session.diagnosis?.summary
            }
        }
    }

    BackHandler(enabled = showLayers) { showLayers = false }

    DisposableEffect(Unit) {
        bridge.onReady = { pushInit() }
        bridge.onNodeTap = { selectedHex = it }
        bridge.onCamera = { camera = it }
        onDispose { bridge.onReady = null }
    }

    LaunchedEffect(nodes, neighborEdges, presentation, demo, layers, exaggeration) {
        if (bridge.ready) {
            val sceneNodes = currentNodes()
            unmapped = TopologySceneMapper.unmappedCount(sceneNodes)
            bridge.send(TopologyJson.nodesDelta(sceneNodes, unmapped))
            bridge.send(TopologyJson.linksDelta(currentLinks()))
            bridge.send(
                TopologyJson.viewSet(
                    layers = layers.copy(exaggeration = exaggeration, privacy = presentation || layers.privacy),
                    presentation = presentation
                )
            )
        }
    }

    LaunchedEffect(Unit) {
        val pending = ArrayList<TopologyPacketDraw>()
        launch {
            TopologyEventBus.events.collect { observation ->
                val draw = TopologyPathResolver.resolve(
                    observation,
                    currentNodes().map { it.nodeNum },
                    emptyMap()
                )
                if (draw != null) pending += draw
                observation.traceroute?.let { trace ->
                    repository.ingestTrace(trace, timedOut = false, nowMs = observation.receivedAtMs)
                    val session = repository.state.value.lastTrace
                    diagnosisText = session?.diagnosis?.summary
                    bridge.send(TopologyJson.traceroute(trace, session?.estimatedReturnHops.orEmpty(), session?.diagnosis))
                }
            }
        }
        while (isActive) {
            delay(130)
            if (pending.isNotEmpty() && bridge.ready && layers.showPackets) {
                val batch = pending.toList()
                pending.clear()
                bridge.send(TopologyJson.packets(batch.takeLast(24)))
            }
        }
    }

    LaunchedEffect(repository) {
        repository.state.collectLatest { state ->
            if (bridge.ready) bridge.send(TopologyJson.linksDelta(currentLinks() + state.links))
            diagnosisText = state.lastTrace?.diagnosis?.summary ?: diagnosisText
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF061018))
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("topology_3d_screen")
    ) {
        val adaptive = rememberHorizonAdaptiveInfo(maxWidth, maxHeight)
        val twoPane = adaptive.useTwoPane && !presentation
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(if (twoPane) 0.68f else 1f).fillMaxHeight()) {
                Topology3DWebView(bridge = bridge, modifier = Modifier.fillMaxSize())
                if (!presentation) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp)
                            .zIndex(2f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xEB061018),
                            border = BorderStroke(1.dp, Color(0xFF2C4A5E))
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = onClose, modifier = Modifier.testTag("topology_3d_close")) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Back to 2D map", tint = Color(0xFFF3FAFD))
                                }
                                Text("3D Mesh", color = Color(0xFFF3FAFD), fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.width(8.dp))
                                Text("2D", color = Color(0xFF8AA3B5), modifier = Modifier.padding(end = 12.dp))
                            }
                        }
                        if (demo) {
                            Surface(shape = RoundedCornerShape(10.dp), color = Color(0xCCF5B942)) {
                                Text("Demo", color = Color(0xFF041016), modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HudIcon(Icons.Rounded.Explore, "Rotate") {
                            bridge.send(TopologyJson.viewSet(command = "rotate"))
                        }
                        HudIcon(Icons.Rounded.Cameraswitch, "Tilt") {
                            bridge.send(TopologyJson.viewSet(command = "tilt"))
                        }
                        HudIcon(Icons.Rounded.MyLocation, "My node") {
                            bridge.send(TopologyJson.viewSet(command = "self"))
                        }
                        HudIcon(Icons.Rounded.Layers, "Layers") { showLayers = !showLayers }
                        HudIcon(Icons.Rounded.PlayArrow, "Demo") { demo = !demo; pushInit() }
                        HudIcon(Icons.Rounded.Share, "Present") { presentation = true }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                bridge.send(TopologyJson.viewSet(command = "orbit"))
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xEB061018))
                        ) { Text("Orbit") }
                        Button(
                            onClick = { presentation = false },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xEB061018))
                        ) { Text("Exit") }
                    }
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(16.dp)
                            .width(if (twoPane) 320.dp else 280.dp),
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xE610202C),
                        border = BorderStroke(1.dp, Color(0xFF2C4A5E))
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Site pitch", color = Color(0xFFF3FAFD), fontWeight = FontWeight.Bold)
                            Text("Proposed antenna and nearby mesh nodes on live terrain.", color = Color(0xFFC5D7E4), fontSize = 13.sp)
                            Text("Predictions are estimates. Private locations stay masked.", color = Color(0xFF8AA3B5), fontSize = 12.sp)
                            Text("${currentNodes().count { it.latitude != null }} mapped nodes", color = Color(0xFF3ED6EA), fontSize = 12.sp)
                            Text(if (showViewshed) "Coverage shown" else "Coverage hidden", color = Color(0xFFC5D7E4), fontSize = 12.sp)
                            if (brandingOn) {
                                Text("Lake Effect Mesh · lemesh.us", color = Color(0xFF8AA3B5), fontSize = 12.sp)
                            }
                        }
                    }
                }
                if (showLayers && !presentation) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0x66000000))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { showLayers = false }
                            )
                            .testTag("topology_3d_settings_scrim")
                    )
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(12.dp)
                            .fillMaxWidth()
                            .pointerInput(Unit) {
                                detectVerticalDragGestures { _, dragAmount ->
                                    if (dragAmount > 24f) showLayers = false
                                }
                            }
                            .testTag("topology_3d_settings_panel"),
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xF210202C)
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Layers", color = Color(0xFFF3FAFD), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                IconButton(
                                    onClick = { showLayers = false },
                                    modifier = Modifier.testTag("topology_3d_settings_close")
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Close 3D settings", tint = Color(0xFFF3FAFD))
                                }
                            }
                            LayerSwitch("Links", layers.showLinks) { layers = layers.copy(showLinks = it) }
                            LayerSwitch("Packets", layers.showPackets) { layers = layers.copy(showPackets = it) }
                            LayerSwitch("Traceroutes", layers.showTraceroutes) { layers = layers.copy(showTraceroutes = it) }
                            LayerSwitch("Labels", layers.showLabels) { layers = layers.copy(showLabels = it) }
                            LayerSwitch("Privacy", layers.privacy) { layers = layers.copy(privacy = it) }
                            LayerSwitch("lemesh.us branding", brandingOn) {
                                brandingOn = it
                                bridge.send(TopologyJson.viewSet(branding = it))
                            }
                            LayerSwitch("Viewshed", showViewshed) {
                                showViewshed = it
                                bridge.send(TopologyJson.viewSet(showViewshed = it))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(selected = quality == "auto", onClick = { quality = "auto"; bridge.send(TopologyJson.viewSet(quality = "auto")) }, label = { Text("Auto") })
                                FilterChip(selected = quality == "high", onClick = { quality = "high"; bridge.send(TopologyJson.viewSet(quality = "high")) }, label = { Text("High") })
                                FilterChip(selected = quality == "battery", onClick = { quality = "battery"; bridge.send(TopologyJson.viewSet(quality = "battery")) }, label = { Text("Battery") })
                            }
                            backtestText?.let { Text(it, color = Color(0xFF8AA3B5), fontSize = 12.sp) }
                            Text("Vertical exaggeration ${"%.1f".format(exaggeration)}×", color = Color(0xFFC5D7E4), fontSize = 12.sp)
                            Slider(value = exaggeration, onValueChange = { exaggeration = it }, valueRange = 1f..3f)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(selected = false, onClick = { bridge.send(TopologyJson.viewSet(command = "fit")) }, label = { Text("Fit network") })
                                FilterChip(selected = false, onClick = { bridge.send(TopologyJson.viewSet(command = "north")) }, label = { Text("North") })
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        bridge.onCapture = { dataUrl ->
                                            shareCapture(context, dataUrl)
                                        }
                                        bridge.send(TopologyJson.captureRequest())
                                    },
                                    label = { Text("Screenshot") }
                                )
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        val view = bridge.webView ?: return@FilterChip
                                        scope.launch {
                                            val file = java.io.File(java.io.File(context.cacheDir, "topology3d").apply { mkdirs() }, "meshhorizon-3d.mp4")
                                            val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                                                TopologyVideoRecorder.recordWebView(view, file)
                                            }
                                            if (ok) shareFile(context, file, "video/mp4")
                                        }
                                    },
                                    label = { Text("Video") }
                                )
                            }
                        }
                    }
                }
            }
            if (twoPane) {
                Surface(
                    modifier = Modifier.weight(0.32f).fillMaxHeight(),
                    color = Color(0xFF0A1720)
                ) {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .padding(16.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Live topology", color = Color(0xFFF3FAFD), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("${currentNodes().count { it.latitude != null }} mapped · $unmapped unmapped", color = Color(0xFFC5D7E4))
                        selectedHex?.let { hex ->
                            val node = currentNodes().firstOrNull { TopologyIds.hex(it.nodeNum) == hex }
                            Text(node?.longName ?: hex, color = Color(0xFF3ED6EA), fontWeight = FontWeight.SemiBold)
                            Text(node?.role ?: "Node", color = Color(0xFF8AA3B5), fontSize = 12.sp)
                        }
                        diagnosisText?.let {
                            Text("Traceroute", color = Color(0xFFF3FAFD), fontWeight = FontWeight.SemiBold)
                            Text(it, color = Color(0xFFC5D7E4), fontSize = 13.sp)
                        }
                        Text("Solid arcs are measured. Dashed arcs are estimated. Dotted paths arrived over MQTT.", color = Color(0xFF8AA3B5), fontSize = 12.sp)
                        if (unmapped > 0) {
                            Text("$unmapped nodes have no GPS yet and stay in the unmapped tray.", color = Color(0xFFF5B942), fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HudIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = Color(0xEB061018),
        border = BorderStroke(1.dp, Color(0xFF2C4A5E))
    ) {
        Icon(icon, contentDescription = label, tint = Color(0xFF3ED6EA), modifier = Modifier.padding(10.dp))
    }
}

@Composable
private fun LayerSwitch(label: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color(0xFFC5D7E4), modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChecked)
    }
}

private fun shareCapture(context: android.content.Context, dataUrl: String) {
    val bitmap = decodeDataUrlBitmap(dataUrl) ?: return
    val dir = File(context.cacheDir, "topology3d").apply { mkdirs() }
    val file = File(dir, "meshhorizon-3d-${System.currentTimeMillis()}.png")
    FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 92, it) }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Share 3D mesh"))
}

private fun shareFile(context: android.content.Context, file: java.io.File, mime: String) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Share 3D mesh"))
}
