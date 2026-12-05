package us.lemesh.nodedb.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.LocationSearching
import androidx.compose.material.icons.filled.SettingsInputAntenna
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.HardwarePowerDefaults
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.HorizonShapes
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.NodeDirectGreen
import us.lemesh.nodedb.ui.theme.TacticalCanvas
import us.lemesh.nodedb.ui.theme.TacticalOutline
import us.lemesh.nodedb.ui.theme.TacticalSurface
import us.lemesh.nodedb.ui.theme.TacticalSurfaceElevated
import us.lemesh.nodedb.ui.theme.TextMuted
import us.lemesh.nodedb.ui.theme.TextPrimary
import us.lemesh.nodedb.ui.theme.TextSecondary
import us.lemesh.nodedb.ui.theme.formatMetricAnnotatedString
import us.lemesh.nodedb.ui.theme.tnum
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Self-contained collapsible TX / RX "Radio & Mast" card matching [BridgeRelayRadioCard].
 * Collapsed header displays site coordinates + ground elevation ASL, compact spec summary,
 * optional Node picker button, and inline expand/collapse chevron.
 * Expanded interior hosts Mast AGL, Ant Gain, TX Power, and RX Sensitivity hybrid controls.
 */
@Composable
fun SiteRadioAndMastCard(
    role: String,
    label: String,
    lat: Double?,
    lon: Double?,
    groundElevationMeters: Double?,
    isElevLoading: Boolean,
    accentColor: Color,
    mastHeightMeters: Float,
    powerDbm: Float,
    antennaGainDbi: Float,
    sensitivityDbm: Float,
    plottedNodes: List<MeshNode>,
    tagPrefix: String,
    pickNodeTestTag: String,
    onSelectNode: (MeshNode) -> Unit,
    onMastHeightChange: (Float) -> Unit,
    onPowerChange: (Float) -> Unit,
    onAntennaGainChange: (Float) -> Unit,
    onSensitivityChange: (Float) -> Unit,
    isConfigLocked: Boolean = false,
    onToggleConfigLock: (() -> Unit)? = null,
    isFollowMeEnabled: Boolean = false,
    onToggleFollowMe: (() -> Unit)? = null,
    isRibbonPreviewEnabled: Boolean = false,
    onToggleRibbonPreview: (() -> Unit)? = null,
    onPlaceClick: (() -> Unit)? = null,
    isPlacementArmed: Boolean = false,
    onSliderDragChange: (String, Boolean) -> Unit = { _, _ -> },
    initialExpanded: Boolean = false,
    modifier: Modifier = Modifier
) {
    var rfExpanded by rememberSaveable(tagPrefix, initialExpanded) { mutableStateOf(initialExpanded) }
    var pickerExpanded by rememberSaveable(tagPrefix) { mutableStateOf(false) }

    val titleText = if (label.isBlank() || label == "Unset") {
        "$role Radio & Mast"
    } else {
        "$role Radio & Mast • $label"
    }

    val coordLine = if (lat != null && lon != null) {
        val elevString = when {
            isElevLoading -> "DEM…"
            groundElevationMeters != null -> String.format(Locale.US, "%.1f m ASL", groundElevationMeters)
            else -> "Elev N/A"
        }
        String.format(Locale.US, "%.5f, %.5f • %s", lat, lon, elevString)
    } else {
        "Not Placed — Tap Place $role"
    }

    val specSummary = String.format(
        Locale.US,
        "%dm AGL • %d dBm • %.1f dBi • %d dBm",
        mastHeightMeters.roundToInt(),
        powerDbm.roundToInt(),
        antennaGainDbi,
        sensitivityDbm.roundToInt()
    )

    val palette = LocalTacticalPalette.current

    Surface(
        color = palette.level1CardSurface,
        shape = HorizonShapes.CardShape,
        modifier = modifier
            .fillMaxWidth()
            .border(palette.cardBorderWidth, accentColor.copy(alpha = 0.55f), HorizonShapes.CardShape)
            .testTag("${tagPrefix}_site_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { rfExpanded = !rfExpanded }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.SettingsInputAntenna,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = titleText,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = accentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = formatMetricAnnotatedString(coordLine, unitColor = palette.textUnitSuffix),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            style = MaterialTheme.typography.labelSmall.tnum(),
                            color = if (lat != null && lon != null) palette.textSecondary else palette.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (onPlaceClick != null) {
                    OutlinedButton(
                        onClick = onPlaceClick,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (isPlacementArmed) accentColor else Color.Transparent,
                            contentColor = if (isPlacementArmed) TacticalCanvas else accentColor
                        ),
                        border = BorderStroke(
                            1.dp,
                            accentColor.copy(alpha = if (isPlacementArmed) 1f else 0.75f)
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("${tagPrefix}_header_place_button")
                    ) {
                        Text(
                            text = "Place $role",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isPlacementArmed) TacticalCanvas else accentColor,
                            maxLines = 1
                        )
                    }
                }

                if (plottedNodes.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { pickerExpanded = !pickerExpanded },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        border = BorderStroke(1.dp, if (pickerExpanded) accentColor else TacticalOutline),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag(pickNodeTestTag)
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocationSearching,
                            contentDescription = "Pick $role node",
                            tint = accentColor,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (pickerExpanded) "Hide" else "Node",
                            style = MaterialTheme.typography.labelMedium,
                            color = accentColor
                        )
                    }
                }

                if (onToggleConfigLock != null) {
                    IconButton(
                        onClick = onToggleConfigLock,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("${tagPrefix}_lock_toggle")
                    ) {
                        Icon(
                            imageVector = if (isConfigLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                            contentDescription = stringResource(
                                if (isConfigLocked) R.string.site_unlock_button_cd else R.string.site_lock_button_cd
                            ),
                            tint = if (isConfigLocked) HorizonColors.Amber else TextSecondary
                        )
                    }
                }

                IconButton(
                    onClick = { rfExpanded = !rfExpanded },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("${tagPrefix}_rf_toggle")
                ) {
                    Icon(
                        imageVector = if (rfExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (rfExpanded) "Collapse $role radio & mast" else "Expand $role radio & mast",
                        tint = accentColor
                    )
                }
            }

            if (isConfigLocked) {
                Surface(
                    color = HorizonColors.Amber.copy(alpha = 0.14f),
                    shape = HorizonShapes.ControlShape,
                    border = BorderStroke(1.dp, HorizonColors.Amber.copy(alpha = 0.65f)),
                    modifier = Modifier.testTag("${tagPrefix}_locked_badge")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = HorizonColors.Amber,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = stringResource(R.string.site_locked_deployed_badge),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = HorizonColors.Amber
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = formatMetricAnnotatedString(specSummary, unitColor = palette.textUnitSuffix),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    style = MaterialTheme.typography.labelSmall.tnum(),
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { rfExpanded = !rfExpanded }
                        .testTag("${tagPrefix}_rf_summary")
                )

                if (onToggleFollowMe != null) {
                    val followEnabled = isFollowMeEnabled && !isConfigLocked
                    val pillAccent = when {
                        isConfigLocked -> HorizonColors.Amber.copy(alpha = 0.7f)
                        followEnabled -> HorizonColors.Cyan
                        else -> palette.textSecondary
                    }
                    val pillBg = when {
                        isConfigLocked -> palette.level2MetricWell.copy(alpha = 0.55f)
                        followEnabled -> HorizonColors.Cyan.copy(alpha = 0.18f)
                        else -> palette.level2MetricWell
                    }
                    val pillBorder = when {
                        isConfigLocked -> HorizonColors.Amber.copy(alpha = 0.35f)
                        followEnabled -> HorizonColors.Cyan
                        else -> palette.wellBorder
                    }
                    val cdText = when {
                        isConfigLocked -> stringResource(R.string.follow_me_locked_cd)
                        role.equals("RX", ignoreCase = true) -> stringResource(R.string.follow_me_rx_cd)
                        else -> stringResource(R.string.follow_me_tx_cd)
                    }
                    Surface(
                        onClick = onToggleFollowMe,
                        enabled = !isConfigLocked,
                        color = pillBg,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, pillBorder),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("${tagPrefix}_follow_me_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MyLocation,
                                contentDescription = cdText,
                                tint = pillAccent,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = stringResource(
                                    if (followEnabled) R.string.follow_me_active_label else R.string.follow_me_label
                                ),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = if (followEnabled) FontWeight.Bold else FontWeight.SemiBold,
                                color = pillAccent,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            if (onToggleFollowMe != null && isFollowMeEnabled && !isConfigLocked && onToggleRibbonPreview != null) {
                val previewAccent = if (isRibbonPreviewEnabled) HorizonColors.Emerald else palette.textSecondary
                val previewBg = if (isRibbonPreviewEnabled) {
                    HorizonColors.Emerald.copy(alpha = 0.18f)
                } else {
                    palette.level2MetricWell
                }
                val previewBorder = if (isRibbonPreviewEnabled) HorizonColors.Emerald else palette.wellBorder
                val previewCd = stringResource(R.string.follow_me_preview_ribbon_cd)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = onToggleRibbonPreview,
                        color = previewBg,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, previewBorder),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .semantics { contentDescription = previewCd }
                            .testTag("${tagPrefix}_preview_ribbon_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Timeline,
                                contentDescription = null,
                                tint = previewAccent,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = stringResource(R.string.follow_me_preview_ribbon),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = if (isRibbonPreviewEnabled) FontWeight.Bold else FontWeight.SemiBold,
                                color = previewAccent,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(visible = pickerExpanded && plottedNodes.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 180.dp)
                        .background(palette.level2MetricWell, RoundedCornerShape(8.dp))
                        .border(1.dp, palette.wellBorder, RoundedCornerShape(8.dp))
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 2.dp)
                ) {
                    plottedNodes.forEach { node ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clickable {
                                    pickerExpanded = false
                                    onSelectNode(node)
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = node.displayShortName,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = accentColor
                            )
                            Text(
                                text = node.displayLongName,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(visible = rfExpanded) {
                SiteRadioParamsGrid(
                    roleLabel = role,
                    accentColor = accentColor,
                    mastHeightMeters = mastHeightMeters,
                    antennaGainDbi = antennaGainDbi,
                    powerDbm = powerDbm,
                    sensitivityDbm = sensitivityDbm,
                    tagPrefix = tagPrefix,
                    enabled = !isConfigLocked,
                    onMastHeightChange = onMastHeightChange,
                    onAntennaGainChange = onAntennaGainChange,
                    onPowerChange = onPowerChange,
                    onSensitivityChange = onSensitivityChange,
                    onSliderDragChange = onSliderDragChange
                )
            }
        }
    }
}

/**
 * Dedicated Relay Node Mast & RF Radio card placed in the Bridge drawer and Profile tab.
 */
@Composable
fun BridgeRelayRadioCard(
    relayHeightMeters: Float,
    relayPowerDbm: Float,
    relayAntennaGainDbi: Float,
    relaySensitivityDbm: Float,
    tagPrefix: String = "bridge_relay",
    onRelayHeightChange: (Float) -> Unit,
    onRelayPowerChange: (Float) -> Unit,
    onRelayAntennaGainChange: (Float) -> Unit,
    onRelaySensitivityChange: (Float) -> Unit,
    onSliderDragChange: (String, Boolean) -> Unit = { _, _ -> },
    initialExpanded: Boolean = false,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    var rfExpanded by rememberSaveable(tagPrefix, initialExpanded) { mutableStateOf(initialExpanded) }

    Surface(
        color = palette.level1CardSurface,
        shape = HorizonShapes.CardShape,
        modifier = modifier
            .fillMaxWidth()
            .border(palette.cardBorderWidth, NodeDirectGreen.copy(alpha = 0.5f), HorizonShapes.CardShape)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { rfExpanded = !rfExpanded }
                    .testTag("${tagPrefix}_rf_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.SettingsInputAntenna,
                        contentDescription = null,
                        tint = NodeDirectGreen,
                        modifier = Modifier.size(16.dp)
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.bridge_relay_rf_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = NodeDirectGreen,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = formatMetricAnnotatedString(
                                String.format(
                                    Locale.US,
                                    "%dm AGL • %d dBm • %.1f dBi • %d dBm",
                                    relayHeightMeters.roundToInt(),
                                    relayPowerDbm.roundToInt(),
                                    relayAntennaGainDbi,
                                    relaySensitivityDbm.roundToInt()
                                ),
                                unitColor = palette.textUnitSuffix
                            ),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            style = MaterialTheme.typography.labelSmall.tnum(),
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("${tagPrefix}_rf_summary")
                        )
                    }
                }
                Icon(
                    imageVector = if (rfExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = "Toggle relay radio parameters",
                    tint = NodeDirectGreen
                )
            }

            AnimatedVisibility(visible = rfExpanded) {
                SiteRadioParamsGrid(
                    roleLabel = "Relay",
                    accentColor = NodeDirectGreen,
                    mastHeightMeters = relayHeightMeters,
                    antennaGainDbi = relayAntennaGainDbi,
                    powerDbm = relayPowerDbm,
                    sensitivityDbm = relaySensitivityDbm,
                    tagPrefix = tagPrefix,
                    onMastHeightChange = onRelayHeightChange,
                    onAntennaGainChange = onRelayAntennaGainChange,
                    onPowerChange = onRelayPowerChange,
                    onSensitivityChange = onRelaySensitivityChange,
                    onSliderDragChange = onSliderDragChange
                )
            }
        }
    }
}

@Composable
private fun SiteRadioParamsGrid(
    roleLabel: String,
    accentColor: Color,
    mastHeightMeters: Float,
    antennaGainDbi: Float,
    powerDbm: Float,
    sensitivityDbm: Float,
    tagPrefix: String,
    enabled: Boolean = true,
    onMastHeightChange: (Float) -> Unit,
    onAntennaGainChange: (Float) -> Unit,
    onPowerChange: (Float) -> Unit,
    onSensitivityChange: (Float) -> Unit,
    onSliderDragChange: (String, Boolean) -> Unit = { _, _ -> }
) {
    val palette = LocalTacticalPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.level2MetricWell, RoundedCornerShape(8.dp))
            .border(1.dp, accentColor.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        HybridRfNumericRow(
            label = "$roleLabel Mast AGL",
            value = mastHeightMeters,
            valueRange = HardwarePowerDefaults.MIN_MAST_HEIGHT_M..HardwarePowerDefaults.MAX_MAST_HEIGHT_M,
            step = HardwarePowerDefaults.MAST_HEIGHT_STEP_M,
            unitSuffix = "m",
            isDecimal = false,
            allowNegative = false,
            accentColor = accentColor,
            sliderTestTag = "${tagPrefix}_mast_slider",
            inputTestTag = "${tagPrefix}_mast_input",
            enabled = enabled,
            tickValues = HardwarePowerDefaults.MAST_HEIGHT_NOTCHES_M,
            onDragStateChange = { onSliderDragChange("${tagPrefix}_mast", it) },
            onValueChange = { onMastHeightChange(it.roundToInt().toFloat().coerceIn(1f, 60f)) }
        )

        HybridRfNumericRow(
            label = "$roleLabel Ant Gain",
            value = antennaGainDbi,
            valueRange = 0f..15f,
            step = HardwarePowerDefaults.ANTENNA_GAIN_STEP_DBI,
            unitSuffix = "dBi",
            isDecimal = true,
            allowNegative = false,
            accentColor = accentColor,
            sliderTestTag = "${tagPrefix}_gain_slider",
            inputTestTag = "${tagPrefix}_gain_input",
            enabled = enabled,
            tickValues = HardwarePowerDefaults.ANTENNA_GAIN_NOTCHES_DBI,
            onDragStateChange = { onSliderDragChange("${tagPrefix}_gain", it) },
            onValueChange = {
                val snapped = (it * 10f).roundToInt() / 10f
                onAntennaGainChange(snapped.coerceIn(0f, 15f))
            }
        )

        HybridRfNumericRow(
            label = "$roleLabel TX Power",
            value = powerDbm,
            valueRange = HardwarePowerDefaults.MIN_TX_POWER_DBM..HardwarePowerDefaults.MAX_TX_POWER_DBM,
            step = HardwarePowerDefaults.TX_POWER_STEP_DBM,
            unitSuffix = "dBm",
            isDecimal = false,
            allowNegative = false,
            accentColor = accentColor,
            sliderTestTag = "${tagPrefix}_power_slider",
            inputTestTag = "${tagPrefix}_power_input",
            enabled = enabled,
            tickValues = HardwarePowerDefaults.TX_POWER_NOTCHES_DBM,
            secondaryValueText = HardwarePowerDefaults.formatTxPowerWithWatts(powerDbm),
            onDragStateChange = { onSliderDragChange("${tagPrefix}_power", it) },
            onValueChange = {
                onPowerChange(
                    it.roundToInt().toFloat().coerceIn(
                        HardwarePowerDefaults.MIN_TX_POWER_DBM,
                        HardwarePowerDefaults.MAX_TX_POWER_DBM
                    )
                )
            }
        )

        HybridRfNumericRow(
            label = "$roleLabel RX Sensitivity",
            value = sensitivityDbm,
            valueRange = -140f..-100f,
            step = 1f,
            unitSuffix = "dBm",
            isDecimal = false,
            allowNegative = true,
            accentColor = accentColor,
            sliderTestTag = "${tagPrefix}_sensitivity_slider",
            inputTestTag = "${tagPrefix}_sensitivity_input",
            enabled = enabled,
            tickValues = listOf(-135f, -130f, -120f, -110f),
            onDragStateChange = { onSliderDragChange("${tagPrefix}_sensitivity", it) },
            onValueChange = { onSensitivityChange(it.roundToInt().toFloat().coerceIn(-140f, -100f)) }
        )
    }
}

@Composable
internal fun HybridRfNumericRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    unitSuffix: String,
    isDecimal: Boolean,
    allowNegative: Boolean,
    accentColor: Color,
    sliderTestTag: String,
    inputTestTag: String,
    enabled: Boolean = true,
    step: Float = if (isDecimal) 0.5f else 1f,
    tickValues: List<Float> = emptyList(),
    secondaryValueText: String? = null,
    onDragStateChange: (Boolean) -> Unit = {},
    onValueChange: (Float) -> Unit
) {
    val palette = LocalTacticalPalette.current
    val hapticFeedback = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val formattedValue = remember(value, isDecimal) {
        if (isDecimal) String.format(Locale.US, "%.1f", value)
        else value.roundToInt().toString()
    }
    var textDraft by remember { mutableStateOf(formattedValue) }
    var isDragging by remember { mutableStateOf(false) }
    var lastSnappedValue by remember(sliderTestTag) {
        mutableStateOf(
            quantizeAndClampNumericValue(
                raw = value,
                valueRange = valueRange,
                step = step,
                isDecimal = isDecimal
            )
        )
    }

    LaunchedEffect(value, isDragging) {
        if (!isDragging) {
            lastSnappedValue = quantizeAndClampNumericValue(
                raw = value,
                valueRange = valueRange,
                step = step,
                isDecimal = isDecimal
            )
        }
    }

    LaunchedEffect(interactionSource) {
        var activeDrags = 0
        interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is DragInteraction.Start -> {
                    activeDrags++
                    if (!isDragging) {
                        isDragging = true
                        onDragStateChange(true)
                    }
                }
                is DragInteraction.Stop, is DragInteraction.Cancel -> {
                    activeDrags = (activeDrags - 1).coerceAtLeast(0)
                    if (activeDrags == 0 && isDragging) {
                        isDragging = false
                        onDragStateChange(false)
                    }
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (isDragging) {
                isDragging = false
                onDragStateChange(false)
            }
        }
    }

    LaunchedEffect(formattedValue) {
        val parsed = textDraft.toFloatOrNull()
        val tolerance = if (isDecimal) 0.04f else 0.4f
        if (parsed == null || abs(parsed - value) > tolerance) {
            textDraft = formattedValue
        }
    }

    val pattern = remember(isDecimal, allowNegative) {
        when {
            allowNegative && isDecimal -> Regex("^-?\\d*\\.?\\d*$")
            allowNegative -> Regex("^-?\\d*$")
            isDecimal -> Regex("^\\d*\\.?\\d*$")
            else -> Regex("^\\d*$")
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 6.dp),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = if (enabled) TextPrimary else TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!secondaryValueText.isNullOrBlank()) {
                    Text(
                        text = secondaryValueText,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        style = MaterialTheme.typography.labelSmall.tnum(),
                        color = if (enabled) palette.textSecondary else TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            OutlinedTextField(
                value = textDraft,
                onValueChange = { incoming ->
                    if (enabled && (incoming.isEmpty() || incoming.matches(pattern))) {
                        textDraft = incoming
                        val parsed = incoming.toFloatOrNull()
                        if (parsed != null && parsed in valueRange) {
                            val snapped = quantizeAndClampNumericValue(
                                raw = parsed,
                                valueRange = valueRange,
                                step = step,
                                isDecimal = isDecimal
                            )
                            lastSnappedValue = snapped
                            onValueChange(snapped)
                        }
                    }
                },
                enabled = enabled,
                singleLine = true,
                suffix = {
                    Text(
                        text = unitSuffix,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        color = palette.textSecondary
                    )
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (isDecimal || allowNegative) KeyboardType.Decimal else KeyboardType.Number
                ),
                textStyle = MaterialTheme.typography.bodySmall.tnum().copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = if (enabled) accentColor else palette.textMuted
                ),
                shape = RoundedCornerShape(8.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = palette.level0Backdrop,
                    unfocusedContainerColor = palette.level0Backdrop,
                    disabledContainerColor = palette.level0Backdrop.copy(alpha = 0.6f),
                    focusedBorderColor = accentColor,
                    unfocusedBorderColor = TacticalOutline,
                    disabledBorderColor = TacticalOutline.copy(alpha = 0.5f)
                ),
                modifier = Modifier
                    .width(96.dp)
                    .testTag(inputTestTag)
            )
        }
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            SliderTrackNotches(
                valueRange = valueRange,
                tickValues = tickValues
            )
            Slider(
                value = value.coerceIn(valueRange.start, valueRange.endInclusive),
                onValueChange = { incoming ->
                    if (enabled) {
                        val snapped = quantizeAndClampNumericValue(
                            raw = incoming,
                            valueRange = valueRange,
                            step = step,
                            isDecimal = isDecimal
                        )
                        if (snapped != lastSnappedValue) {
                            hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            lastSnappedValue = snapped
                        }
                        onValueChange(snapped)
                    }
                },
                enabled = enabled,
                valueRange = valueRange,
                interactionSource = interactionSource,
                colors = SliderDefaults.colors(
                    thumbColor = accentColor,
                    activeTrackColor = accentColor,
                    inactiveTrackColor = TacticalOutline
                ),
                modifier = Modifier
                    .height(28.dp)
                    .testTag(sliderTestTag)
            )
        }
    }
}
