package us.lemesh.nodedb.ui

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
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.LoraBenchConfig
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.MeshtasticChannelUrlCodec
import us.lemesh.nodedb.data.OutreachContactConfig
import us.lemesh.nodedb.data.SolarHardwareConfig
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.tnum
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SiteSpecExportSheet(
    contactConfig: OutreachContactConfig,
    onSaveContactConfig: (OutreachContactConfig) -> Unit,
    selectedNode: MeshNode? = null,
    viewshedState: ViewshedUiState? = null,
    bridgeState: BridgeUiState? = null,
    loraBenchConfig: LoraBenchConfig? = null,
    sandboxConfig: SolarHardwareConfig = SolarHardwareConfig.DEFAULT_SANDBOX,
    onShowMessage: (String) -> Unit = {},
    onCopySummaryMessage: String = "Site outreach summary copied",
    onDismiss: () -> Unit
) {
    val palette = LocalTacticalPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showEditContactSheet by rememberSaveable { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.level0Backdrop,
        contentColor = palette.textPrimary,
        modifier = Modifier
            .statusBarsPadding()
            .displayCutoutPadding()
            .testTag("tech_spec_modal_sheet")
    ) {
        SiteSpecExportContent(
            contactConfig = contactConfig,
            selectedNode = selectedNode,
            viewshedState = viewshedState,
            bridgeState = bridgeState,
            loraBenchConfig = loraBenchConfig,
            sandboxConfig = sandboxConfig,
            onOpenEditContact = { showEditContactSheet = true },
            onShowMessage = onShowMessage,
            onCopySummaryMessage = onCopySummaryMessage,
            onDismiss = onDismiss
        )
    }

    if (showEditContactSheet) {
        OutreachSettingsSheet(
            initialConfig = contactConfig,
            onSave = { updated ->
                onSaveContactConfig(updated)
                onShowMessage("Outreach contact info saved")
            },
            onDismiss = { showEditContactSheet = false }
        )
    }
}

@Composable
internal fun SiteSpecExportContent(
    contactConfig: OutreachContactConfig,
    selectedNode: MeshNode? = null,
    viewshedState: ViewshedUiState? = null,
    bridgeState: BridgeUiState? = null,
    loraBenchConfig: LoraBenchConfig? = null,
    sandboxConfig: SolarHardwareConfig = SolarHardwareConfig.DEFAULT_SANDBOX,
    onOpenEditContact: () -> Unit = {},
    onShowMessage: (String) -> Unit = {},
    onCopySummaryMessage: String = "Site outreach summary copied",
    onDismiss: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val coroutineScope = rememberCoroutineScope()

    var cardTheme by rememberSaveable { mutableStateOf(OutreachCardTheme.DAYLIGHT_OUTREACH) }
    var includeFullRfDetails by rememberSaveable { mutableStateOf(false) }
    var copiedFeedback by remember(contactConfig, selectedNode?.stableKey, includeFullRfDetails) {
        mutableStateOf(false)
    }
    var isRenderingAction by remember { mutableStateOf(false) }

    val cardData = remember(
        selectedNode,
        viewshedState,
        bridgeState,
        loraBenchConfig,
        sandboxConfig,
        contactConfig,
        includeFullRfDetails
    ) {
        SiteSpecCardData.fromContext(
            selectedNode = selectedNode,
            viewshedState = viewshedState,
            bridgeState = bridgeState,
            loraBenchConfig = loraBenchConfig,
            sandboxConfig = sandboxConfig,
            contactConfig = contactConfig,
            includeFullRfDetails = includeFullRfDetails
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(bottom = 20.dp)
            .testTag("site_spec_export_sheet"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Site & Host Outreach Card",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = onOpenEditContact,
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                border = BorderStroke(1.dp, HorizonColors.snrMarginal.copy(alpha = 0.8f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = HorizonColors.snrMarginal),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("site_spec_edit_contact_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = stringResource(R.string.site_spec_edit_contact),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("site_spec_close_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close outreach card sheet",
                    tint = palette.textSecondary
                )
            }
        }

        // Theme Toggle + Full RF Toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutreachCardTheme.entries.forEach { option ->
                val isSelected = cardTheme == option
                Surface(
                    color = if (isSelected) Color(0xFF0F2B46) else palette.level2MetricWell,
                    contentColor = if (isSelected) Color.White else palette.textSecondary,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) Color(0xFFD96B27) else palette.wellBorder
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { cardTheme = option }
                        .testTag(
                            if (option == OutreachCardTheme.DAYLIGHT_OUTREACH) {
                                "site_spec_theme_daylight"
                            } else {
                                "site_spec_theme_dark"
                            }
                        )
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = option.label,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        Surface(
            color = palette.level1CardSurface,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(palette.cardBorderWidth, palette.cardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { includeFullRfDetails = !includeFullRfDetails }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Include Full RF & Winter Autonomy Details",
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = includeFullRfDetails,
                    onCheckedChange = { includeFullRfDetails = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = Color(0xFFD96B27),
                        uncheckedThumbColor = palette.textSecondary,
                        uncheckedTrackColor = palette.level2MetricWell
                    ),
                    modifier = Modifier.testTag("site_spec_full_rf_toggle")
                )
            }
        }

        // Non-exported helper banner when all personal contact fields are blank
        if (!contactConfig.hasPersonalContactDetails) {
            Surface(
                color = HorizonColors.snrMarginal.copy(alpha = 0.14f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, HorizonColors.snrMarginal.copy(alpha = 0.65f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenEditContact)
                    .testTag("site_spec_blank_contact_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = HorizonColors.snrMarginal,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "No personal contact details set — tap Edit Contact Info to add your name, phone, or email",
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 12.sp,
                        color = palette.textPrimary
                    )
                }
            }
        }

        // Live Scrollable Card Preview
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .heightIn(min = 240.dp, max = 440.dp)
                .verticalScroll(rememberScrollState())
                .testTag("tech_spec_preview_card")
        ) {
            SiteSpecCardPreview(
                data = cardData,
                theme = cardTheme,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("site_spec_card_preview")
            )
        }

        // Bottom 3 Export Actions
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        if (isRenderingAction) return@Button
                        isRenderingAction = true
                        coroutineScope.launch {
                            val res = SiteSpecCardRenderer.shareCardPng(context, cardData, cardTheme)
                            isRenderingAction = false
                            res.onFailure { err ->
                                onShowMessage(err.message ?: "Unable to share outreach card PNG")
                            }
                        }
                    },
                    enabled = !isRenderingAction,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF0F2B46),
                        contentColor = Color.White
                    ),
                    border = BorderStroke(1.dp, Color(0xFFD96B27)),
                    modifier = Modifier
                        .weight(1.15f)
                        .heightIn(min = 48.dp)
                        .testTag("site_spec_share_png_button")
                ) {
                    if (isRenderingAction) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.site_spec_share_png),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = {
                        if (isRenderingAction) return@OutlinedButton
                        isRenderingAction = true
                        coroutineScope.launch {
                            val res = SiteSpecCardRenderer.saveCardToPhotos(context, cardData, cardTheme)
                            isRenderingAction = false
                            res.onSuccess {
                                onShowMessage("Saved to Pictures/LEMeshHorizon")
                            }.onFailure { err ->
                                onShowMessage(err.message ?: "Unable to save image to Photos")
                            }
                        }
                    },
                    enabled = !isRenderingAction,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    border = BorderStroke(1.dp, HorizonColors.snrStrong.copy(alpha = 0.8f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = HorizonColors.snrStrong),
                    modifier = Modifier
                        .weight(0.85f)
                        .heightIn(min = 48.dp)
                        .testTag("site_spec_save_photos_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SaveAlt,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = stringResource(R.string.site_spec_save_photos),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            OutlinedButton(
                onClick = {
                    val plainSummary = SiteSpecCardRenderer.buildPlainTextSummary(cardData)
                    clipboardManager.setText(AnnotatedString(plainSummary))
                    copiedFeedback = true
                    onShowMessage(onCopySummaryMessage)
                },
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, HorizonColors.accent.copy(alpha = 0.75f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = HorizonColors.accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("tech_copy_spec_button")
            ) {
                Icon(
                    imageVector = if (copiedFeedback) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (copiedFeedback) "Copied Text Summary" else stringResource(R.string.site_spec_copy_summary),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun SiteSpecCardPreview(
    data: SiteSpecCardData,
    theme: OutreachCardTheme = OutreachCardTheme.DAYLIGHT_OUTREACH,
    modifier: Modifier = Modifier
) {
    val isDaylight = theme == OutreachCardTheme.DAYLIGHT_OUTREACH
    val canvasBg = if (isDaylight) Color(0xFFF4F8FB) else Color(0xFF090E14)
    val cardBg = if (isDaylight) Color(0xFFFFFFFF) else Color(0xFF151F2B)
    val cardBorder = if (isDaylight) Color(0xFFCBD5E1) else Color(0xFF283749)
    val navyColor = Color(0xFF0F2B46)
    val orangeColor = Color(0xFFD96B27)
    val headingColor = if (isDaylight) navyColor else Color(0xFFF8FAFC)
    val bodyColor = if (isDaylight) Color(0xFF1E293B) else Color(0xFFE2E8F0)
    val labelColor = if (isDaylight) Color(0xFF475569) else Color(0xFF94A3B8)

    val qrBitmap = remember(data.contactConfig.websiteUrl) {
        val url = data.contactConfig.websiteUrl.trim()
        if (url.isNotEmpty()) {
            runCatching {
                MeshtasticChannelUrlCodec.generateQrBitmap(
                    url,
                    SiteSpecCardRenderer.QR_CODE_SIZE_PX
                ).asImageBitmap()
            }.getOrNull()
        } else {
            null
        }
    }

    Surface(
        color = canvasBg,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(2.dp, cardBorder),
        modifier = modifier
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Full-Bleed Website Banner Header (zero text or badges overlaid on artwork)
            Image(
                painter = painterResource(id = R.drawable.lemesh_banner),
                contentDescription = "Lake Effect Mesh Banner",
                contentScale = ContentScale.FillWidth,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(SiteSpecCardRenderer.BANNER_ASPECT_RATIO)
                    .clipToBounds()
                    .testTag("site_spec_banner_image")
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(orangeColor)
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Site & Node Header Strip
                Surface(
                    color = navyColor,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("site_spec_header_strip")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = data.siteName,
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                color = orangeColor,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = data.siteBadge,
                                    color = Color.White,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Text(
                            text = data.coordinatesText,
                            style = MaterialTheme.typography.bodySmall.tnum(),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = Color(0xFFE2E8F0)
                        )
                        Text(
                            text = "Proposed Mount: ${data.mountingHeightText}",
                            style = MaterialTheme.typography.bodySmall.tnum(),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFFDBA74)
                        )
                    }
                }

                // Technical Overview Section Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "TECHNICAL OVERVIEW",
                        color = headingColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(2.dp)
                            .background(orangeColor.copy(alpha = 0.75f))
                    )
                }

                // Clean 2x2 Grid of Host-Friendly Basic Technical Specifications
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    data.basicSpecs.chunked(2).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowItems.forEach { item ->
                                TacticalStatusCard(
                                    statusBarColor = orangeColor,
                                    statusBarWidth = 4.dp,
                                    containerColor = cardBg,
                                    borderColor = cardBorder,
                                    borderWidth = 2.dp,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = item.title.uppercase(Locale.US),
                                            color = headingColor,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.5.sp
                                        )
                                        Text(
                                            text = item.detail,
                                            color = bodyColor,
                                            fontSize = 12.sp,
                                            lineHeight = 15.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Optional Full RF & Winter Autonomy Strip
                if (data.includeFullRfDetails) {
                    Surface(
                        color = cardBg,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(2.dp, cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("site_spec_full_rf_strip")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                RfStripStat(
                                    label = "TX POWER",
                                    value = data.txPowerText,
                                    labelColor = labelColor,
                                    valueColor = headingColor,
                                    modifier = Modifier.weight(1f)
                                )
                                RfStripStat(
                                    label = "ANTENNA GAIN",
                                    value = data.antennaGainText,
                                    labelColor = labelColor,
                                    valueColor = headingColor,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                RfStripStat(
                                    label = "LINK MARGIN",
                                    value = data.linkMarginText,
                                    labelColor = labelColor,
                                    valueColor = headingColor,
                                    modifier = Modifier.weight(1f)
                                )
                                RfStripStat(
                                    label = "ZERO-SUN AUTONOMY",
                                    value = data.zeroSunAutonomyText,
                                    labelColor = labelColor,
                                    valueColor = headingColor,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                // Bottom Contact & Network Information Card
                val cfg = data.contactConfig
                Surface(
                    color = navyColor,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("site_spec_contact_footer")
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .background(orangeColor)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (cfg.organizationName.isNotBlank()) {
                                    Text(
                                        text = cfg.organizationName.uppercase(Locale.US),
                                        color = orangeColor,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.6.sp
                                    )
                                }
                                if (cfg.contactName.isNotBlank()) {
                                    val roleSuffix = if (cfg.contactRole.isNotBlank()) " • ${cfg.contactRole}" else ""
                                    Text(
                                        text = "${cfg.contactName}$roleSuffix",
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (cfg.contactPhone.isNotBlank()) {
                                    Text(
                                        text = "Phone: ${cfg.contactPhone}",
                                        style = MaterialTheme.typography.bodySmall.tnum(),
                                        color = Color(0xFFF8FAFC),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                if (cfg.contactEmail.isNotBlank()) {
                                    Text(
                                        text = "Email: ${cfg.contactEmail}",
                                        color = Color(0xFFF8FAFC),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                if (cfg.websiteUrl.isNotBlank()) {
                                    Text(
                                        text = "Web: ${cfg.websiteUrl}",
                                        color = Color(0xFF38BDF8),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                if (cfg.tagline.isNotBlank()) {
                                    Text(
                                        text = cfg.tagline,
                                        color = Color(0xFFCBD5E1),
                                        fontSize = 12.sp,
                                        lineHeight = 15.sp
                                    )
                                }
                            }

                            if (cfg.websiteUrl.isNotBlank() && qrBitmap != null) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(80.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color.White)
                                            .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(8.dp))
                                            .padding(4.dp)
                                            .testTag("site_spec_qr_code")
                                    ) {
                                        Image(
                                            bitmap = qrBitmap,
                                            contentDescription = "Website QR Code",
                                            modifier = Modifier.matchParentSize()
                                        )
                                    }
                                    Text(
                                        text = "SCAN FOR LIVE MAP",
                                        color = Color(0xFFCBD5E1),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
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

@Composable
private fun RfStripStat(
    label: String,
    value: String,
    labelColor: Color,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            color = labelColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.tnum(),
            fontFamily = JetBrainsMonoFontFamily,
            color = valueColor,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
