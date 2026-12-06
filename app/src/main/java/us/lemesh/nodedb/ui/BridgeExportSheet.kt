package us.lemesh.nodedb.ui

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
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
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.SaveAlt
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.BridgeKmlExporter
import us.lemesh.nodedb.data.KmlAltitudeMode
import us.lemesh.nodedb.data.OutreachContactConfig
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.tnum

enum class BridgeExportFormatTab(val label: String) {
    PNG("Visual Report (PNG)"),
    KML("GIS / Google Earth (KML)")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BridgeExportSheet(
    bridgeState: BridgeUiState,
    contactConfig: OutreachContactConfig,
    onShowMessage: (String) -> Unit = {},
    onDismiss: () -> Unit
) {
    val palette = LocalTacticalPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.level0Backdrop,
        contentColor = palette.textPrimary,
        modifier = Modifier
            .statusBarsPadding()
            .displayCutoutPadding()
            .testTag("bridge_export_modal_sheet")
    ) {
        BridgeExportSheetContent(
            bridgeState = bridgeState,
            contactConfig = contactConfig,
            onShowMessage = onShowMessage,
            onDismiss = onDismiss
        )
    }
}

@Composable
internal fun BridgeExportSheetContent(
    bridgeState: BridgeUiState,
    contactConfig: OutreachContactConfig,
    onShowMessage: (String) -> Unit = {},
    onDismiss: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val defaultTitle = remember(bridgeState.txLabel, bridgeState.rxLabel) {
        BridgeKmlExporter.defaultStudyTitle(bridgeState)
    }
    var studyTitle by rememberSaveable(defaultTitle) { mutableStateOf(defaultTitle) }
    var activeTab by rememberSaveable { mutableStateOf(BridgeExportFormatTab.PNG) }
    var reportTheme by rememberSaveable { mutableStateOf(BridgeReportTheme.DAYLIGHT_REPORT) }
    var includeBanner by rememberSaveable { mutableStateOf(true) }
    var kmlAltitudeMode by rememberSaveable { mutableStateOf(KmlAltitudeMode.CLAMP_TO_GROUND) }
    var isActionBusy by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 20.dp)
            .testTag("bridge_export_sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.bridge_export_sheet_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("bridge_export_close_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close Bridge Export",
                    tint = palette.textSecondary
                )
            }
        }

        // Editable Study / Corridor Title
        OutlinedTextField(
            value = studyTitle,
            onValueChange = { studyTitle = it },
            label = {
                Text(
                    text = stringResource(R.string.bridge_export_study_title_label),
                    fontSize = 12.sp
                )
            },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = palette.level1CardSurface,
                unfocusedContainerColor = palette.level1CardSurface,
                focusedBorderColor = HorizonColors.accent,
                unfocusedBorderColor = palette.cardBorder,
                focusedTextColor = palette.textPrimary,
                unfocusedTextColor = palette.textPrimary,
                focusedLabelColor = HorizonColors.accent,
                unfocusedLabelColor = palette.textSecondary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("bridge_export_title_input")
        )

        // Format Switcher (Visual Report PNG vs GIS KML)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(palette.level2MetricWell)
                .border(palette.cardBorderWidth, palette.cardBorder, RoundedCornerShape(10.dp))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            BridgeExportFormatTab.entries.forEach { tab ->
                val selected = tab == activeTab
                val activeFill = HorizonColors.accent.copy(alpha = if (palette.isHighContrastCabMode) 0.24f else 0.16f)
                val tag = if (tab == BridgeExportFormatTab.PNG) "bridge_export_tab_png" else "bridge_export_tab_kml"
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 38.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) activeFill else Color.Transparent)
                        .then(if (selected) Modifier.border(1.dp, HorizonColors.accent, RoundedCornerShape(8.dp)) else Modifier)
                        .clickable { activeTab = tab }
                        .padding(horizontal = 8.dp, vertical = 7.dp)
                        .testTag(tag),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (tab == BridgeExportFormatTab.PNG) Icons.Rounded.Image else Icons.Rounded.Public,
                        contentDescription = null,
                        tint = if (selected) HorizonColors.accent else palette.textSecondary,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (tab == BridgeExportFormatTab.PNG) {
                            stringResource(R.string.bridge_export_tab_png)
                        } else {
                            stringResource(R.string.bridge_export_tab_kml)
                        },
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) palette.textPrimary else palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (activeTab == BridgeExportFormatTab.PNG) {
            // Theme Toggle Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BridgeReportTheme.entries.forEach { option ->
                    val selected = option == reportTheme
                    Surface(
                        onClick = { reportTheme = option },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) HorizonColors.accent.copy(alpha = 0.16f) else palette.level1CardSurface,
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else palette.cardBorderWidth,
                            color = if (selected) HorizonColors.accent else palette.cardBorder
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .testTag(
                                if (option == BridgeReportTheme.DAYLIGHT_REPORT) {
                                    "bridge_export_theme_daylight"
                                } else {
                                    "bridge_export_theme_dark"
                                }
                            )
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = option.label,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) palette.textPrimary else palette.textSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Include Lake Effect Mesh Banner Switch
            Surface(
                color = palette.level1CardSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(palette.cardBorderWidth, palette.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.bridge_export_include_banner),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = includeBanner,
                        onCheckedChange = { includeBanner = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = HorizonColors.onAccent,
                            checkedTrackColor = HorizonColors.accent
                        ),
                        modifier = Modifier.testTag("bridge_export_banner_switch")
                    )
                }
            }

            // Live PNG Preview
            val previewBitmapState = produceState<Bitmap?>(
                initialValue = null,
                key1 = bridgeState,
                key2 = studyTitle,
                key3 = Triple(reportTheme, includeBanner, contactConfig)
            ) {
                value = withContext(Dispatchers.Default) {
                    runCatching {
                        BridgeReportImageRenderer.renderToBitmap(
                            context = context,
                            uiState = bridgeState,
                            studyTitle = studyTitle,
                            theme = reportTheme,
                            includeBanner = includeBanner,
                            contactConfig = contactConfig
                        )
                    }.getOrNull()
                }
            }

            val previewBitmap = previewBitmapState.value
            DisposableEffect(previewBitmap) {
                onDispose {
                    if (previewBitmap != null && !previewBitmap.isRecycled) {
                        previewBitmap.recycle()
                    }
                }
            }

            Surface(
                color = palette.level1CardSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(palette.cardBorderWidth, palette.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bridge_export_png_preview")
            ) {
                if (previewBitmap != null && !previewBitmap.isRecycled) {
                    Image(
                        bitmap = previewBitmap.asImageBitmap(),
                        contentDescription = "Bridge Engineering Visual Report Preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(
                                BridgeReportImageRenderer.REPORT_WIDTH_PX.toFloat() /
                                    BridgeReportImageRenderer.REPORT_HEIGHT_PX.toFloat()
                            )
                            .padding(8.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 200.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = HorizonColors.accent)
                    }
                }
            }

            // PNG Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        if (!isActionBusy) {
                            isActionBusy = true
                            coroutineScope.launch {
                                val res = BridgeReportImageRenderer.sharePngImage(
                                    context = context,
                                    uiState = bridgeState,
                                    studyTitle = studyTitle,
                                    theme = reportTheme,
                                    includeBanner = includeBanner,
                                    contactConfig = contactConfig
                                )
                                isActionBusy = false
                                res.onFailure { err ->
                                    onShowMessage(err.message ?: "Failed to share PNG report")
                                }
                            }
                        }
                    },
                    enabled = !isActionBusy,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HorizonColors.accent,
                        contentColor = HorizonColors.onAccent
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("bridge_export_share_png_button")
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.bridge_export_share_png),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = {
                        if (!isActionBusy) {
                            isActionBusy = true
                            coroutineScope.launch {
                                val res = BridgeReportImageRenderer.savePngToPhotos(
                                    context = context,
                                    uiState = bridgeState,
                                    studyTitle = studyTitle,
                                    theme = reportTheme,
                                    includeBanner = includeBanner,
                                    contactConfig = contactConfig
                                )
                                isActionBusy = false
                                res.onSuccess {
                                    onShowMessage("Saved PNG report to Pictures/LEMeshHorizon")
                                }.onFailure { err ->
                                    onShowMessage(err.message ?: "Failed to save PNG report")
                                }
                            }
                        }
                    },
                    enabled = !isActionBusy,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(palette.cardBorderWidth, HorizonColors.snrStrong),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = HorizonColors.snrStrong),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("bridge_export_save_png_button")
                ) {
                    Icon(Icons.Rounded.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.bridge_export_save_png),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        } else {
            // KML Tab: Altitude Mode Toggle
            Surface(
                color = palette.level1CardSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(palette.cardBorderWidth, palette.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "KML Altitude Mode",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        KmlAltitudeMode.entries.forEach { mode ->
                            val selected = mode == kmlAltitudeMode
                            val tag = if (mode == KmlAltitudeMode.CLAMP_TO_GROUND) {
                                "bridge_export_kml_alt_clamp"
                            } else {
                                "bridge_export_kml_alt_absolute"
                            }
                            Surface(
                                onClick = { kmlAltitudeMode = mode },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) HorizonColors.accent.copy(alpha = 0.16f) else palette.level2MetricWell,
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else palette.cardBorderWidth,
                                    color = if (selected) HorizonColors.accent else palette.cardBorder
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                                    .testTag(tag)
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (mode == KmlAltitudeMode.CLAMP_TO_GROUND) {
                                            stringResource(R.string.bridge_export_kml_clamp)
                                        } else {
                                            stringResource(R.string.bridge_export_kml_absolute)
                                        },
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selected) palette.textPrimary else palette.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // OGC KML 2.2 Folder Breakdown Card
            val candidateCount = bridgeState.currentResult?.topCandidates?.take(5)?.size ?: 0
            Surface(
                color = palette.level1CardSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(palette.cardBorderWidth, palette.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bridge_export_kml_folders_card")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "OGC KML 2.2 GIS Layers Included",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary
                    )
                    KmlFolderSummaryRow(
                        name = "1. Endpoints (TX & RX)",
                        detail = "Amber TX + Cyan RX pins, ASL/AGL, gain, TX power, cable loss",
                        tint = HorizonColors.snrMarginal
                    )
                    KmlFolderSummaryRow(
                        name = "2. Direct Path (TX–RX)",
                        detail = "Color-coded LineString (PASS/MARG/BLOCK) + link budget table",
                        tint = HorizonColors.accent
                    )
                    KmlFolderSummaryRow(
                        name = "3. Ranked Bridge Relay Candidates (#1–#5)",
                        detail = "$candidateCount relay pin(s) + TX → Relay → RX two-hop LineStrings",
                        tint = HorizonColors.snrStrong
                    )
                }
            }

            // KML Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        if (!isActionBusy) {
                            isActionBusy = true
                            coroutineScope.launch {
                                val res = BridgeKmlExporter.shareKmlFile(
                                    context = context,
                                    uiState = bridgeState,
                                    studyTitle = studyTitle,
                                    altitudeMode = kmlAltitudeMode,
                                    contactConfig = contactConfig
                                )
                                isActionBusy = false
                                res.onFailure { err ->
                                    onShowMessage(err.message ?: "Failed to share KML file")
                                }
                            }
                        }
                    },
                    enabled = !isActionBusy,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HorizonColors.accent,
                        contentColor = HorizonColors.onAccent
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("bridge_export_share_kml_button")
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.bridge_export_share_kml),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = {
                        if (!isActionBusy) {
                            isActionBusy = true
                            coroutineScope.launch {
                                val res = BridgeKmlExporter.saveKmlToDownloads(
                                    context = context,
                                    uiState = bridgeState,
                                    studyTitle = studyTitle,
                                    altitudeMode = kmlAltitudeMode,
                                    contactConfig = contactConfig
                                )
                                isActionBusy = false
                                res.onSuccess {
                                    onShowMessage("Saved KML study to Downloads")
                                }.onFailure { err ->
                                    onShowMessage(err.message ?: "Failed to save KML file")
                                }
                            }
                        }
                    },
                    enabled = !isActionBusy,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(palette.cardBorderWidth, HorizonColors.snrStrong),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = HorizonColors.snrStrong),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("bridge_export_save_kml_button")
                ) {
                    Icon(Icons.Rounded.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.bridge_export_save_kml),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun KmlFolderSummaryRow(
    name: String,
    detail: String,
    tint: Color
) {
    val palette = LocalTacticalPalette.current
    MetricWell {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Folder,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary
                )
                Text(
                    text = detail,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    style = MaterialTheme.typography.labelSmall.tnum(),
                    color = palette.textSecondary
                )
            }
        }
    }
}
