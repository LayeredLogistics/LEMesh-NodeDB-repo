package us.lemesh.nodedb.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ContactMail
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.Terrain
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.SurveyTrailState
import us.lemesh.nodedb.data.computeSurveyTrailDistanceMiles
import us.lemesh.nodedb.ui.theme.AccentPreset
import us.lemesh.nodedb.ui.theme.FlashIntensity
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.HorizonShapes
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.ThemeMode
import us.lemesh.nodedb.ui.theme.tnum

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopMenuSheet(
    onDismiss: () -> Unit,
    isLosMode: Boolean,
    isMeasureMode: Boolean,
    isAddNodeMode: Boolean,
    onToggleLosMode: () -> Unit,
    onToggleMeasureMode: () -> Unit,
    onToggleAddNodeMode: () -> Unit,
    onFitLocalMesh: () -> Unit,
    surveyTrailState: SurveyTrailState,
    onToggleSurveyTrailRecording: () -> Unit,
    onClearDriveTestTrail: () -> Unit,
    onExportBreadcrumbsGpx: () -> Unit,
    rfOnlyHideMqtt: Boolean,
    favoritesOnly: Boolean,
    active24hOnly: Boolean,
    onToggleRfOnly: () -> Unit,
    onToggleFavoritesOnly: () -> Unit,
    onToggleActive24hOnly: () -> Unit,
    isOfflineOnlyMode: Boolean,
    isOfflineDownloading: Boolean,
    onOpenOfflineMaps: () -> Unit,
    tracerouteHistoryCount: Int,
    packetFirehoseCount: Int,
    onOpenTracerouteHistory: () -> Unit,
    onOpenPacketFirehose: () -> Unit,
    highContrastCabMode: Boolean,
    sunlightMode: Boolean = false,
    onToggleSunlightMode: () -> Unit = {},
    autoShowTraceroutePopup: Boolean,
    vibrateOnTraceroute: Boolean,
    onToggleHighContrastCabMode: () -> Unit,
    onToggleAutoShowTraceroutePopup: () -> Unit,
    onToggleVibrateOnTraceroute: () -> Unit,
    onOpenOutreachSettings: () -> Unit,
    onOpenBrandingSettings: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
    onOpenConnectedRadioSettings: () -> Unit = {},
    onOpenWaypoints: () -> Unit = {},
    onExportOutreachCard: () -> Unit = {},
    onOpenTelemetryTracks: () -> Unit = {},
    onInspectSelectedNode: (() -> Unit)? = null,
    onPlaceTxRxSite: () -> Unit = {},
    onOpenFieldLogging: () -> Unit = {},
    onOpenNotificationsInbox: () -> Unit = {},
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    onSelectThemeMode: (ThemeMode) -> Unit = {},
    accentPreset: AccentPreset = AccentPreset.CYAN,
    onSelectAccentPreset: (AccentPreset) -> Unit = {},
    oledBlack: Boolean = false,
    onToggleOledBlack: () -> Unit = {},
    autoPairMapWithTheme: Boolean = true,
    onToggleAutoPairMapWithTheme: () -> Unit = {},
    flashIntensity: FlashIntensity = FlashIntensity.FULL,
    onSelectFlashIntensity: (FlashIntensity) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 600.dp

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
                        .testTag("context_menu_scrim")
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
                        .width(360.dp)
                        .fillMaxHeight()
                        .testTag("top_menu_sheet")
                ) {
                    TopMenuSheetBody(
                        onDismiss = onDismiss,
                        isLosMode = isLosMode,
                        isMeasureMode = isMeasureMode,
                        isAddNodeMode = isAddNodeMode,
                        onToggleLosMode = onToggleLosMode,
                        onToggleMeasureMode = onToggleMeasureMode,
                        onToggleAddNodeMode = onToggleAddNodeMode,
                        onFitLocalMesh = onFitLocalMesh,
                        surveyTrailState = surveyTrailState,
                        onToggleSurveyTrailRecording = onToggleSurveyTrailRecording,
                        onClearDriveTestTrail = onClearDriveTestTrail,
                        onExportBreadcrumbsGpx = onExportBreadcrumbsGpx,
                        rfOnlyHideMqtt = rfOnlyHideMqtt,
                        favoritesOnly = favoritesOnly,
                        active24hOnly = active24hOnly,
                        onToggleRfOnly = onToggleRfOnly,
                        onToggleFavoritesOnly = onToggleFavoritesOnly,
                        onToggleActive24hOnly = onToggleActive24hOnly,
                        isOfflineOnlyMode = isOfflineOnlyMode,
                        isOfflineDownloading = isOfflineDownloading,
                        onOpenOfflineMaps = onOpenOfflineMaps,
                        tracerouteHistoryCount = tracerouteHistoryCount,
                        packetFirehoseCount = packetFirehoseCount,
                        onOpenTracerouteHistory = onOpenTracerouteHistory,
                        onOpenPacketFirehose = onOpenPacketFirehose,
                        highContrastCabMode = highContrastCabMode,
                        sunlightMode = sunlightMode,
                        onToggleSunlightMode = onToggleSunlightMode,
                        autoShowTraceroutePopup = autoShowTraceroutePopup,
                        vibrateOnTraceroute = vibrateOnTraceroute,
                        onToggleHighContrastCabMode = onToggleHighContrastCabMode,
                        onToggleAutoShowTraceroutePopup = onToggleAutoShowTraceroutePopup,
                        onToggleVibrateOnTraceroute = onToggleVibrateOnTraceroute,
                        onOpenOutreachSettings = onOpenOutreachSettings,
                        onOpenBrandingSettings = onOpenBrandingSettings,
                        onOpenAbout = onOpenAbout,
                        onOpenConnectedRadioSettings = onOpenConnectedRadioSettings,
                        onOpenWaypoints = onOpenWaypoints,
                        onExportOutreachCard = onExportOutreachCard,
                        onOpenTelemetryTracks = onOpenTelemetryTracks,
                        onInspectSelectedNode = onInspectSelectedNode,
                        onPlaceTxRxSite = onPlaceTxRxSite,
                        onOpenFieldLogging = onOpenFieldLogging,
                        onOpenNotificationsInbox = onOpenNotificationsInbox,
                        themeMode = themeMode,
                        onSelectThemeMode = onSelectThemeMode,
                        accentPreset = accentPreset,
                        onSelectAccentPreset = onSelectAccentPreset,
                        oledBlack = oledBlack,
                        onToggleOledBlack = onToggleOledBlack,
                        autoPairMapWithTheme = autoPairMapWithTheme,
                        onToggleAutoPairMapWithTheme = onToggleAutoPairMapWithTheme,
                        flashIntensity = flashIntensity,
                        onSelectFlashIntensity = onSelectFlashIntensity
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
                    .statusBarsPadding()
                    .displayCutoutPadding()
                    .testTag("top_menu_sheet")
            ) {
                TopMenuSheetBody(
                    onDismiss = onDismiss,
                    isLosMode = isLosMode,
                    isMeasureMode = isMeasureMode,
                    isAddNodeMode = isAddNodeMode,
                    onToggleLosMode = onToggleLosMode,
                    onToggleMeasureMode = onToggleMeasureMode,
                    onToggleAddNodeMode = onToggleAddNodeMode,
                    onFitLocalMesh = onFitLocalMesh,
                    surveyTrailState = surveyTrailState,
                    onToggleSurveyTrailRecording = onToggleSurveyTrailRecording,
                    onClearDriveTestTrail = onClearDriveTestTrail,
                    onExportBreadcrumbsGpx = onExportBreadcrumbsGpx,
                    rfOnlyHideMqtt = rfOnlyHideMqtt,
                    favoritesOnly = favoritesOnly,
                    active24hOnly = active24hOnly,
                    onToggleRfOnly = onToggleRfOnly,
                    onToggleFavoritesOnly = onToggleFavoritesOnly,
                    onToggleActive24hOnly = onToggleActive24hOnly,
                    isOfflineOnlyMode = isOfflineOnlyMode,
                    isOfflineDownloading = isOfflineDownloading,
                    onOpenOfflineMaps = onOpenOfflineMaps,
                    tracerouteHistoryCount = tracerouteHistoryCount,
                    packetFirehoseCount = packetFirehoseCount,
                    onOpenTracerouteHistory = onOpenTracerouteHistory,
                    onOpenPacketFirehose = onOpenPacketFirehose,
                    highContrastCabMode = highContrastCabMode,
                    sunlightMode = sunlightMode,
                    onToggleSunlightMode = onToggleSunlightMode,
                    autoShowTraceroutePopup = autoShowTraceroutePopup,
                    vibrateOnTraceroute = vibrateOnTraceroute,
                    onToggleHighContrastCabMode = onToggleHighContrastCabMode,
                    onToggleAutoShowTraceroutePopup = onToggleAutoShowTraceroutePopup,
                    onToggleVibrateOnTraceroute = onToggleVibrateOnTraceroute,
                    onOpenOutreachSettings = onOpenOutreachSettings,
                    onOpenBrandingSettings = onOpenBrandingSettings,
                    onOpenAbout = onOpenAbout,
                    onOpenConnectedRadioSettings = onOpenConnectedRadioSettings,
                    onOpenWaypoints = onOpenWaypoints,
                    onExportOutreachCard = onExportOutreachCard,
                    onOpenTelemetryTracks = onOpenTelemetryTracks,
                    onInspectSelectedNode = onInspectSelectedNode,
                    onPlaceTxRxSite = onPlaceTxRxSite,
                    onOpenFieldLogging = onOpenFieldLogging,
                    onOpenNotificationsInbox = onOpenNotificationsInbox,
                    themeMode = themeMode,
                    onSelectThemeMode = onSelectThemeMode,
                    accentPreset = accentPreset,
                    onSelectAccentPreset = onSelectAccentPreset,
                    oledBlack = oledBlack,
                    onToggleOledBlack = onToggleOledBlack,
                    autoPairMapWithTheme = autoPairMapWithTheme,
                    onToggleAutoPairMapWithTheme = onToggleAutoPairMapWithTheme,
                    flashIntensity = flashIntensity,
                    onSelectFlashIntensity = onSelectFlashIntensity
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TopMenuSheetBody(
    onDismiss: () -> Unit,
    isLosMode: Boolean,
    isMeasureMode: Boolean,
    isAddNodeMode: Boolean,
    onToggleLosMode: () -> Unit,
    onToggleMeasureMode: () -> Unit,
    onToggleAddNodeMode: () -> Unit,
    onFitLocalMesh: () -> Unit,
    surveyTrailState: SurveyTrailState,
    onToggleSurveyTrailRecording: () -> Unit,
    onClearDriveTestTrail: () -> Unit,
    onExportBreadcrumbsGpx: () -> Unit,
    rfOnlyHideMqtt: Boolean,
    favoritesOnly: Boolean,
    active24hOnly: Boolean,
    onToggleRfOnly: () -> Unit,
    onToggleFavoritesOnly: () -> Unit,
    onToggleActive24hOnly: () -> Unit,
    isOfflineOnlyMode: Boolean,
    isOfflineDownloading: Boolean,
    onOpenOfflineMaps: () -> Unit,
    tracerouteHistoryCount: Int,
    packetFirehoseCount: Int,
    onOpenTracerouteHistory: () -> Unit,
    onOpenPacketFirehose: () -> Unit,
    highContrastCabMode: Boolean,
    sunlightMode: Boolean = false,
    onToggleSunlightMode: () -> Unit = {},
    autoShowTraceroutePopup: Boolean,
    vibrateOnTraceroute: Boolean,
    onToggleHighContrastCabMode: () -> Unit,
    onToggleAutoShowTraceroutePopup: () -> Unit,
    onToggleVibrateOnTraceroute: () -> Unit,
    onOpenOutreachSettings: () -> Unit,
    onOpenBrandingSettings: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenConnectedRadioSettings: () -> Unit,
    onOpenWaypoints: () -> Unit,
    onExportOutreachCard: () -> Unit,
    onOpenTelemetryTracks: () -> Unit,
    onInspectSelectedNode: (() -> Unit)?,
    onPlaceTxRxSite: () -> Unit,
    onOpenFieldLogging: () -> Unit,
    onOpenNotificationsInbox: () -> Unit,
    themeMode: ThemeMode,
    onSelectThemeMode: (ThemeMode) -> Unit,
    accentPreset: AccentPreset,
    onSelectAccentPreset: (AccentPreset) -> Unit,
    oledBlack: Boolean,
    onToggleOledBlack: () -> Unit,
    autoPairMapWithTheme: Boolean,
    onToggleAutoPairMapWithTheme: () -> Unit,
    flashIntensity: FlashIntensity,
    onSelectFlashIntensity: (FlashIntensity) -> Unit
) {
    val palette = LocalTacticalPalette.current
    val trailPoints = surveyTrailState.points
    val trailMiles = remember(trailPoints) { computeSurveyTrailDistanceMiles(trailPoints) }

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(
            color = palette.level3FloatingHud,
            contentColor = palette.textPrimary,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = null,
                    tint = HorizonColors.snrStrong,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.menu_sheet_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("top_menu_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.menu_sheet_close_cd),
                        tint = palette.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        HorizontalDivider(thickness = palette.hudBorderWidth, color = palette.hudBorder)

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Section 1 — Map & Field Tools
            MenuSectionCard(
                title = stringResource(R.string.menu_section_map_field_tools),
                accentColor = HorizonColors.accent,
                testTag = "menu_section_map_field_tools"
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MenuToolGridButton(
                            label = stringResource(R.string.menu_tool_los),
                            icon = Icons.Rounded.Terrain,
                            active = isLosMode,
                            accentColor = HorizonColors.accent,
                            onClick = {
                                onDismiss()
                                onToggleLosMode()
                            },
                            testTag = "menu_tool_los",
                            modifier = Modifier.weight(1f)
                        )
                        MenuToolGridButton(
                            label = stringResource(R.string.menu_tool_ruler),
                            icon = Icons.Rounded.Straighten,
                            active = isMeasureMode,
                            accentColor = HorizonColors.snrMarginal,
                            onClick = {
                                onDismiss()
                                onToggleMeasureMode()
                            },
                            testTag = "menu_tool_ruler",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MenuToolGridButton(
                            label = stringResource(R.string.menu_tool_add_planned_site),
                            icon = Icons.Rounded.AddLocationAlt,
                            active = isAddNodeMode,
                            accentColor = HorizonColors.snrStrong,
                            onClick = {
                                onDismiss()
                                onToggleAddNodeMode()
                            },
                            testTag = "menu_tool_add_planned_site",
                            modifier = Modifier.weight(1f)
                        )
                        MenuToolGridButton(
                            label = stringResource(R.string.menu_tool_fit_local_mesh),
                            icon = Icons.Rounded.CenterFocusStrong,
                            active = false,
                            accentColor = HorizonColors.accent,
                            onClick = {
                                onDismiss()
                                onFitLocalMesh()
                            },
                            testTag = "menu_tool_fit_local_mesh",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    MenuToolGridButton(
                        label = stringResource(R.string.context_menu_place_tx_rx_site),
                        icon = Icons.Rounded.MyLocation,
                        active = false,
                        accentColor = HorizonColors.snrMarginal,
                        onClick = {
                            onDismiss()
                            onPlaceTxRxSite()
                        },
                        testTag = "context_menu_place_tx_rx_site",
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Combined Drive-Test Breadcrumbs well
                Surface(
                    color = palette.level2MetricWell,
                    shape = HorizonShapes.ControlShape,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (surveyTrailState.isRecording) HorizonColors.snrStrong.copy(alpha = 0.7f) else palette.wellBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("menu_breadcrumbs_well")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MyLocation,
                                    contentDescription = null,
                                    tint = if (surveyTrailState.isRecording) HorizonColors.snrStrong else HorizonColors.accent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Column {
                                    Text(
                                        text = stringResource(R.string.menu_breadcrumbs_title),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.menu_breadcrumbs_stats_fmt,
                                            trailPoints.size,
                                            trailMiles
                                        ),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 12.sp,
                                        style = MaterialTheme.typography.labelSmall.tnum(),
                                        color = if (surveyTrailState.isRecording) HorizonColors.snrStrong else palette.textSecondary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val isRec = surveyTrailState.isRecording
                            val recColor = if (isRec) HorizonColors.snrWeak else HorizonColors.snrStrong
                            OutlinedButton(
                                onClick = onToggleSurveyTrailRecording,
                                shape = HorizonShapes.ControlShape,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                border = BorderStroke(1.dp, recColor.copy(alpha = 0.75f)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = recColor.copy(alpha = 0.14f),
                                    contentColor = recColor
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("menu_breadcrumbs_toggle")
                            ) {
                                Icon(
                                    imageVector = if (isRec) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = stringResource(
                                        if (isRec) R.string.menu_breadcrumbs_stop else R.string.menu_breadcrumbs_start
                                    ),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }

                            OutlinedButton(
                                onClick = onClearDriveTestTrail,
                                enabled = trailPoints.isNotEmpty(),
                                shape = HorizonShapes.ControlShape,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (trailPoints.isNotEmpty()) HorizonColors.snrMarginal.copy(alpha = 0.7f) else palette.wellBorder
                                ),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = HorizonColors.snrMarginal),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("menu_breadcrumbs_clear")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = stringResource(R.string.layers_clear_short),
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(3.dp))
                                Text(
                                    text = stringResource(R.string.layers_clear_short),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }

                            OutlinedButton(
                                onClick = onExportBreadcrumbsGpx,
                                enabled = trailPoints.isNotEmpty(),
                                shape = HorizonShapes.ControlShape,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (trailPoints.isNotEmpty()) HorizonColors.accent.copy(alpha = 0.75f) else palette.wellBorder
                                ),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = HorizonColors.accent),
                                modifier = Modifier
                                    .weight(1.25f)
                                    .heightIn(min = 48.dp)
                                    .testTag("menu_breadcrumbs_export_gpx")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FileDownload,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.menu_breadcrumbs_export_gpx),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            // Section 2 — Map Visibility & Filters
            MenuSectionCard(
                title = stringResource(R.string.menu_section_map_visibility),
                accentColor = HorizonColors.snrStrong,
                testTag = "menu_section_map_visibility"
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MenuVisibilityFilterChip(
                        label = stringResource(R.string.menu_filter_rf_only),
                        selected = rfOnlyHideMqtt,
                        accent = HorizonColors.snrStrong,
                        onClick = onToggleRfOnly,
                        testTag = "menu_filter_rf_only"
                    )
                    MenuVisibilityFilterChip(
                        label = stringResource(R.string.menu_filter_favorites_only),
                        selected = favoritesOnly,
                        accent = HorizonColors.snrMarginal,
                        onClick = onToggleFavoritesOnly,
                        testTag = "menu_filter_favorites_only"
                    )
                    MenuVisibilityFilterChip(
                        label = stringResource(R.string.menu_filter_active_24h),
                        selected = active24hOnly,
                        accent = HorizonColors.accent,
                        onClick = onToggleActive24hOnly,
                        testTag = "menu_filter_active_24h"
                    )
                }

                MenuActionRow(
                    icon = if (isOfflineOnlyMode) Icons.Rounded.CloudOff else Icons.Rounded.CloudDownload,
                    label = stringResource(R.string.menu_offline_dem_cache),
                    accentColor = when {
                        isOfflineOnlyMode -> HorizonColors.snrMarginal
                        isOfflineDownloading -> HorizonColors.snrStrong
                        else -> HorizonColors.accent
                    },
                    badgeText = when {
                        isOfflineOnlyMode -> "OFFLINE"
                        isOfflineDownloading -> "SYNC"
                        else -> null
                    },
                    onClick = {
                        onDismiss()
                        onOpenOfflineMaps()
                    },
                    testTag = "menu_offline_dem_row"
                )
            }

            // Section 3 — Logs & History
            MenuSectionCard(
                title = stringResource(R.string.menu_section_logs_history),
                accentColor = HorizonColors.accent,
                testTag = "menu_section_logs_history"
            ) {
                MenuActionRow(
                    icon = Icons.Rounded.History,
                    label = stringResource(R.string.traceroute_history_button_fmt, tracerouteHistoryCount),
                    accentColor = HorizonColors.accent,
                    onClick = {
                        onDismiss()
                        onOpenTracerouteHistory()
                    },
                    testTag = "menu_traceroute_history_row"
                )
                MenuActionRow(
                    icon = Icons.Rounded.GraphicEq,
                    label = stringResource(R.string.ble_open_packet_firehose),
                    accentColor = HorizonColors.snrStrong,
                    badgeText = packetFirehoseCount.takeIf { it > 0 }?.toString(),
                    onClick = {
                        onDismiss()
                        onOpenPacketFirehose()
                    },
                    testTag = "context_menu_packet_firehose"
                )
                MenuActionRow(
                    icon = Icons.Rounded.Timeline,
                    label = stringResource(R.string.context_menu_telemetry_tracks),
                    accentColor = HorizonColors.accent,
                    onClick = {
                        onDismiss()
                        onOpenTelemetryTracks()
                    },
                    testTag = "context_menu_telemetry_tracks"
                )
                if (onInspectSelectedNode != null) {
                    MenuActionRow(
                        icon = Icons.Rounded.MyLocation,
                        label = stringResource(R.string.context_menu_inspect_node),
                        accentColor = HorizonColors.snrStrong,
                        onClick = {
                            onDismiss()
                            onInspectSelectedNode()
                        },
                        testTag = "context_menu_inspect_node"
                    )
                }
            }

            // Section 4 — Field Preferences
            MenuSectionCard(
                title = stringResource(R.string.menu_section_field_preferences),
                accentColor = HorizonColors.snrMarginal,
                testTag = "menu_section_field_preferences"
            ) {
                DisplayThemeSettingsCard(
                    themeMode = themeMode,
                    onSelectThemeMode = onSelectThemeMode,
                    accentPreset = accentPreset,
                    onSelectAccentPreset = onSelectAccentPreset,
                    oledBlack = oledBlack,
                    onToggleOledBlack = onToggleOledBlack,
                    autoPairMapWithTheme = autoPairMapWithTheme,
                    onToggleAutoPairMapWithTheme = onToggleAutoPairMapWithTheme,
                    flashIntensity = flashIntensity,
                    onSelectFlashIntensity = onSelectFlashIntensity
                )
                MenuSwitchRow(
                    icon = Icons.Rounded.WbSunny,
                    title = "Sunlight / glove mode",
                    subtitle = "Bigger targets, larger type, and maximum contrast for outdoor use.",
                    checked = sunlightMode,
                    accentColor = HorizonColors.snrMarginal,
                    onToggle = onToggleSunlightMode,
                    rowTestTag = "sunlight_mode_row",
                    switchTestTag = "sunlight_mode_toggle"
                )
                MenuSwitchRow(
                    icon = Icons.Rounded.Brightness6,
                    title = stringResource(R.string.context_menu_cab_mode),
                    subtitle = stringResource(R.string.context_menu_cab_mode_sub),
                    checked = highContrastCabMode,
                    accentColor = HorizonColors.snrMarginal,
                    onToggle = onToggleHighContrastCabMode,
                    rowTestTag = "context_menu_cab_mode_row",
                    switchTestTag = "context_menu_cab_mode_toggle"
                )
                MenuSwitchRow(
                    icon = Icons.Rounded.Timeline,
                    title = stringResource(R.string.context_menu_auto_popup_traceroute),
                    subtitle = stringResource(R.string.context_menu_auto_popup_traceroute_sub),
                    checked = autoShowTraceroutePopup,
                    accentColor = HorizonColors.accent,
                    onToggle = onToggleAutoShowTraceroutePopup,
                    rowTestTag = "context_menu_auto_popup_traceroute_row",
                    switchTestTag = "context_menu_auto_popup_traceroute_toggle"
                )
                MenuSwitchRow(
                    icon = Icons.Rounded.Vibration,
                    title = stringResource(R.string.context_menu_vibrate_traceroute),
                    subtitle = stringResource(R.string.context_menu_vibrate_traceroute_sub),
                    checked = vibrateOnTraceroute,
                    accentColor = HorizonColors.snrStrong,
                    onToggle = onToggleVibrateOnTraceroute,
                    rowTestTag = "context_menu_vibrate_traceroute_row",
                    switchTestTag = "context_menu_vibrate_traceroute_toggle"
                )
                MenuActionRow(
                    icon = Icons.Rounded.FileDownload,
                    label = stringResource(R.string.context_menu_export_outreach_card),
                    accentColor = HorizonColors.accent,
                    onClick = {
                        onDismiss()
                        onExportOutreachCard()
                    },
                    testTag = "context_menu_export_outreach_card"
                )
                MenuActionRow(
                    icon = Icons.Rounded.ContactMail,
                    label = stringResource(R.string.menu_outreach_export_settings),
                    accentColor = HorizonColors.accent,
                    onClick = {
                        onDismiss()
                        onOpenOutreachSettings()
                    },
                    testTag = "context_menu_outreach_settings"
                )
                MenuActionRow(
                    icon = Icons.Rounded.ContactMail,
                    label = "Branding",
                    accentColor = HorizonColors.accent,
                    onClick = {
                        onDismiss()
                        onOpenBrandingSettings()
                    },
                    testTag = "context_menu_branding_settings"
                )
                MenuActionRow(
                    icon = Icons.Rounded.Settings,
                    label = "Radio settings",
                    accentColor = HorizonColors.accent,
                    onClick = {
                        onDismiss()
                        onOpenConnectedRadioSettings()
                    },
                    testTag = "context_menu_radio_settings"
                )
                MenuActionRow(
                    icon = Icons.Rounded.AddLocationAlt,
                    label = "Waypoints",
                    accentColor = HorizonColors.accent,
                    onClick = {
                        onDismiss()
                        onOpenWaypoints()
                    },
                    testTag = "context_menu_waypoints"
                )
                MenuActionRow(
                    icon = Icons.Rounded.ContactMail,
                    label = "About",
                    accentColor = HorizonColors.accent,
                    onClick = {
                        onDismiss()
                        onOpenAbout()
                    },
                    testTag = "context_menu_about"
                )
            }

            MenuSectionCard(
                title = "Advanced",
                accentColor = HorizonColors.snrMarginal,
                testTag = "menu_section_advanced"
            ) {
                MenuActionRow(
                    icon = Icons.Rounded.Timeline,
                    label = "Field logging",
                    accentColor = HorizonColors.accent,
                    onClick = {
                        onDismiss()
                        onOpenFieldLogging()
                    },
                    testTag = "context_menu_field_logging"
                )
                MenuActionRow(
                    icon = Icons.Rounded.Timeline,
                    label = "Node alerts",
                    accentColor = HorizonColors.snrMarginal,
                    onClick = {
                        onDismiss()
                        onOpenNotificationsInbox()
                    },
                    testTag = "context_menu_node_alerts"
                )
            }
        }
    }
}

@Composable
private fun MenuSectionCard(
    title: String,
    accentColor: Color,
    testTag: String,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalTacticalPalette.current
    Surface(
        color = palette.level1CardSurface,
        contentColor = palette.textPrimary,
        shape = HorizonShapes.CardShape,
        border = BorderStroke(palette.cardBorderWidth, palette.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title.uppercase(),
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.7.sp,
                color = accentColor
            )
            content()
        }
    }
}

@Composable
private fun MenuToolGridButton(
    label: String,
    icon: ImageVector,
    active: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    OutlinedButton(
        onClick = onClick,
        shape = HorizonShapes.ControlShape,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (active) accentColor else palette.wellBorder
        ),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (active) accentColor.copy(alpha = 0.18f) else palette.level2MetricWell,
            contentColor = if (active) accentColor else palette.textPrimary
        ),
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) accentColor else accentColor.copy(alpha = 0.85f),
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MenuVisibilityFilterChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    testTag: String
) {
    val palette = LocalTacticalPalette.current
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = accent.copy(alpha = 0.2f),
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
            .testTag(testTag)
    )
}

@Composable
private fun MenuActionRow(
    icon: ImageVector,
    label: String,
    accentColor: Color,
    badgeText: String? = null,
    onClick: () -> Unit,
    testTag: String
) {
    val palette = LocalTacticalPalette.current
    Surface(
        onClick = onClick,
        color = palette.level2MetricWell,
        shape = HorizonShapes.ControlShape,
        border = BorderStroke(1.dp, palette.wellBorder),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (!badgeText.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = palette.level3FloatingHud,
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = badgeText,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelSmall.tnum(),
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MenuSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    accentColor: Color,
    onToggle: () -> Unit,
    rowTestTag: String,
    switchTestTag: String
) {
    val palette = LocalTacticalPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onToggle)
            .padding(vertical = 4.dp)
            .testTag(rowTestTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (checked) accentColor else palette.textSecondary,
            modifier = Modifier.size(18.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = { onToggle() },
            colors = SwitchDefaults.colors(
                checkedThumbColor = HorizonColors.onAccent,
                checkedTrackColor = accentColor,
                uncheckedThumbColor = palette.textSecondary,
                uncheckedTrackColor = palette.level2MetricWell
            ),
            modifier = Modifier.testTag(switchTestTag)
        )
    }
}
