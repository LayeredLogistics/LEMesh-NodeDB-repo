package us.lemesh.nodedb.ui

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.ConnectedRadioRfProfile
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.MeshtasticBleParser
import us.lemesh.nodedb.data.TracerouteRecordEntity
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.HorizonShapes
import us.lemesh.nodedb.ui.theme.HorizonTheme
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.SpaceGroteskFontFamily

enum class TracerouteExportCardTheme(val label: String) {
    AUTO("Auto"),
    DARK("Dark"),
    LIGHT("Light")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TracerouteExportPreviewSheet(
    record: TracerouteRecordEntity,
    allNodes: List<MeshNode> = emptyList(),
    selfNode: MeshNode? = null,
    rfProfile: ConnectedRadioRfProfile = ConnectedRadioRfProfile.DEFAULT,
    mapStyle: MapBaseStyle = MapBaseStyle.DARK_TACTICAL,
    onShowMessage: (String) -> Unit = {},
    onDismiss: () -> Unit,
    enableLiveBasemapTiles: Boolean = true,
    fallbackOriginGps: Pair<Double, Double>? = null,
    connectedRadioNodeNum: Long? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.level0Backdrop,
        contentColor = palette.textPrimary,
        dragHandle = null,
        modifier = modifier
            .statusBarsPadding()
            .displayCutoutPadding()
            .testTag("traceroute_export_preview_modal")
    ) {
        TracerouteExportPreviewSheetContent(
            record = record,
            allNodes = allNodes,
            selfNode = selfNode,
            rfProfile = rfProfile,
            mapStyle = mapStyle,
            onShowMessage = onShowMessage,
            onDismiss = onDismiss,
            enableLiveBasemapTiles = enableLiveBasemapTiles,
            fallbackOriginGps = fallbackOriginGps,
            connectedRadioNodeNum = connectedRadioNodeNum
        )
    }
}

@Composable
internal fun TracerouteExportPreviewSheetContent(
    record: TracerouteRecordEntity,
    allNodes: List<MeshNode> = emptyList(),
    selfNode: MeshNode? = null,
    rfProfile: ConnectedRadioRfProfile = ConnectedRadioRfProfile.DEFAULT,
    mapStyle: MapBaseStyle = MapBaseStyle.DARK_TACTICAL,
    onShowMessage: (String) -> Unit = {},
    onDismiss: () -> Unit = {},
    enableLiveBasemapTiles: Boolean = true,
    fallbackOriginGps: Pair<Double, Double>? = null,
    connectedRadioNodeNum: Long? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val horizonColors = HorizonTheme.colors
    var cardTheme by rememberSaveable(record.id, record.packetId) {
        mutableStateOf(TracerouteExportCardTheme.AUTO)
    }
    val isLightCard = when (cardTheme) {
        TracerouteExportCardTheme.AUTO -> !horizonColors.isDark
        TracerouteExportCardTheme.DARK -> false
        TracerouteExportCardTheme.LIGHT -> true
    }

    var hideCoordinates by rememberSaveable(record.id, record.packetId) { mutableStateOf(false) }
    var jitterLatDeg by remember(record.id, record.packetId) { mutableStateOf(0.0) }
    var jitterLonDeg by remember(record.id, record.packetId) { mutableStateOf(0.0) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isRenderingPreview by remember { mutableStateOf(true) }
    var isExportingAction by remember { mutableStateOf(false) }

    val decoded = remember(record.id, record.packetId, record.hopsJson) {
        record.toDecodedTraceroute()
    }
    val targetShort = remember(record.targetShortName, record.targetNodeNum, allNodes, selfNode) {
        val uNum = MeshtasticBleParser.unsignedNodeNum(record.targetNodeNum)
        record.targetShortName.ifBlank {
            formatTracerouteNodeShortName(record.targetNodeNum, allNodes, selfNode)
                .ifBlank { MeshtasticBleParser.formatNodeId(uNum).takeLast(4) }
        }.take(4)
    }
    val targetName = remember(record.targetNodeName, targetShort) {
        record.targetNodeName.ifBlank { targetShort }
    }
    val hopSummary = remember(decoded) {
        val fwd = decoded?.forwardHops?.size ?: 0
        val ret = decoded?.returnHops?.size ?: 0
        "$fwd Out • $ret Back"
    }

    val savedToastText = stringResource(R.string.traceroute_export_saved_toast)
    val saveFailedText = stringResource(R.string.traceroute_export_save_failed)
    val shareFailedText = stringResource(R.string.traceroute_export_share_failed)

    LaunchedEffect(
        record.id,
        record.packetId,
        record.hopsJson,
        mapStyle,
        rfProfile,
        hideCoordinates,
        jitterLatDeg,
        jitterLonDeg,
        enableLiveBasemapTiles,
        fallbackOriginGps,
        connectedRadioNodeNum,
        isLightCard,
        horizonColors.accentPreset
    ) {
        isRenderingPreview = true
        val rendered = runCatching {
            TracerouteCardPngExporter.renderReportCardBitmap(
                context = context,
                record = record,
                allNodes = allNodes,
                selfNode = selfNode,
                rfProfile = rfProfile,
                mapStyle = mapStyle,
                hideCoordinates = hideCoordinates,
                jitterLatDeg = jitterLatDeg,
                jitterLonDeg = jitterLonDeg,
                enableLiveBasemapTiles = enableLiveBasemapTiles,
                fallbackOriginGps = fallbackOriginGps,
                connectedRadioNodeNum = connectedRadioNodeNum,
                isLightCard = isLightCard,
                accentPreset = horizonColors.accentPreset
            )
        }.getOrNull()
        val previous = previewBitmap
        previewBitmap = rendered
        if (previous != null && previous !== rendered && !previous.isRecycled) {
            previous.recycle()
        }
        isRenderingPreview = false
    }

    DisposableEffect(Unit) {
        onDispose {
            previewBitmap?.let { bmp ->
                if (!bmp.isRecycled) bmp.recycle()
            }
            previewBitmap = null
        }
    }

    val toggleHideCoordinates = {
        val next = !hideCoordinates
        if (next) {
            val (dLat, dLon) = TracerouteCardPngExporter.generatePrivacyJitterPair()
            jitterLatDeg = dLat
            jitterLonDeg = dLon
        } else {
            jitterLatDeg = 0.0
            jitterLonDeg = 0.0
        }
        hideCoordinates = next
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.level0Backdrop)
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("traceroute_export_preview_sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Image,
                contentDescription = null,
                tint = HorizonColors.accent,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.traceroute_export_sheet_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "1080 × 1350 PNG • ${mapStyle.label}",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("traceroute_export_close_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.traceroute_export_sheet_close_cd),
                    tint = palette.textSecondary
                )
            }
        }

        // Live 1080 × 1350 Card Preview Frame
        Surface(
            color = palette.level1CardSurface,
            shape = HorizonShapes.CardShape,
            border = BorderStroke(palette.cardBorderWidth, palette.cardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .heightIn(min = 240.dp, max = 460.dp)
                .testTag("traceroute_export_preview_frame")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(10.dp),
                contentAlignment = Alignment.Center
            ) {
                val bmp = previewBitmap
                if (bmp != null && !bmp.isRecycled) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = stringResource(R.string.traceroute_export_sheet_title),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(4f / 5f)
                            .clip(RoundedCornerShape(8.dp))
                            .testTag("traceroute_export_preview_image")
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(4f / 5f),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                color = HorizonColors.accent,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = stringResource(R.string.traceroute_export_rendering),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                color = palette.textSecondary
                            )
                        }
                    }
                }

                if (isRenderingPreview && bmp != null && !bmp.isRecycled) {
                    Surface(
                        color = HorizonColors.hudScrim,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, HorizonColors.accent.copy(alpha = 0.65f)),
                        modifier = Modifier.align(Alignment.Center)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                color = HorizonColors.accent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.traceroute_export_rendering),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                color = palette.textPrimary
                            )
                        }
                    }
                }
            }
        }

        // 3-Way Card Theme Selector: Auto | Dark | Light
        Surface(
            color = palette.level1CardSurface,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, palette.cardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("traceroute_export_theme_selector")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Card Theme",
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TracerouteExportCardTheme.entries.forEach { option ->
                        val selected = cardTheme == option
                        val tag = when (option) {
                            TracerouteExportCardTheme.AUTO -> "traceroute_export_theme_auto"
                            TracerouteExportCardTheme.DARK -> "traceroute_export_theme_dark"
                            TracerouteExportCardTheme.LIGHT -> "traceroute_export_theme_light"
                        }
                        Surface(
                            onClick = { cardTheme = option },
                            color = if (selected) HorizonColors.accent else palette.level2MetricWell,
                            contentColor = if (selected) HorizonColors.onAccent else palette.textSecondary,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(
                                1.dp,
                                if (selected) HorizonColors.accent else palette.wellBorder
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag(tag)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = option.label,
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // Coordinate Privacy Toggle
        Surface(
            color = palette.level1CardSurface,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, if (hideCoordinates) HorizonColors.snrMarginal else palette.cardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(onClick = toggleHideCoordinates)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("traceroute_export_hide_coords_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PrivacyTip,
                    contentDescription = null,
                    tint = if (hideCoordinates) HorizonColors.snrMarginal else palette.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.traceroute_export_hide_coords),
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.traceroute_export_hide_coords_sub),
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 12.sp,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Switch(
                    checked = hideCoordinates,
                    onCheckedChange = { toggleHideCoordinates() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = HorizonColors.onAccent,
                        checkedTrackColor = HorizonColors.snrMarginal,
                        uncheckedThumbColor = palette.textSecondary,
                        uncheckedTrackColor = palette.level2MetricWell
                    ),
                    modifier = Modifier.testTag("traceroute_export_hide_coords_toggle")
                )
            }
        }

        // Bottom 48.dp Dual Action Bar: Save PNG | Share PNG
        val canExport = !isRenderingPreview && !isExportingAction && previewBitmap != null && previewBitmap?.isRecycled == false
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = {
                    val bmp = previewBitmap ?: return@OutlinedButton
                    if (!canExport || bmp.isRecycled) return@OutlinedButton
                    isExportingAction = true
                    coroutineScope.launch {
                        val res = TracerouteCardPngExporter.saveToGallery(
                            context = context,
                            bitmap = bmp,
                            targetShortName = targetShort
                        )
                        isExportingAction = false
                        res.onSuccess {
                            runCatching {
                                Toast.makeText(context, savedToastText, Toast.LENGTH_SHORT).show()
                            }
                            onShowMessage(savedToastText)
                        }.onFailure { err ->
                            onShowMessage(err.message ?: saveFailedText)
                        }
                    }
                },
                enabled = canExport,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.5.dp, if (canExport) HorizonColors.snrStrong else palette.wellBorder),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = palette.level1CardSurface,
                    contentColor = HorizonColors.snrStrong,
                    disabledContainerColor = palette.level2MetricWell,
                    disabledContentColor = palette.textMuted
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("traceroute_export_save_png_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.traceroute_export_save_png),
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }

            Button(
                onClick = {
                    val bmp = previewBitmap ?: return@Button
                    if (!canExport || bmp.isRecycled) return@Button
                    isExportingAction = true
                    coroutineScope.launch {
                        val res = TracerouteCardPngExporter.shareCardPng(
                            context = context,
                            bitmap = bmp,
                            targetName = targetName,
                            targetShortName = targetShort,
                            hopSummary = hopSummary
                        )
                        isExportingAction = false
                        res.onFailure { err ->
                            onShowMessage(err.message ?: shareFailedText)
                        }
                    }
                },
                enabled = canExport,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = HorizonColors.accent,
                    contentColor = HorizonColors.onAccent,
                    disabledContainerColor = palette.level2MetricWell,
                    disabledContentColor = palette.textMuted
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("traceroute_export_share_png_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.traceroute_export_share_png),
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}
