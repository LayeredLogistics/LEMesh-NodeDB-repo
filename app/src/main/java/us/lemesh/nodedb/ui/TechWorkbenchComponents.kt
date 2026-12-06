package us.lemesh.nodedb.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.ui.state.TechSubTab
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.HorizonDimens
import us.lemesh.nodedb.ui.theme.HorizonShapes
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.formatMetricAnnotatedString
import us.lemesh.nodedb.ui.theme.tnum
import java.util.Locale
import kotlin.math.roundToInt

internal fun quantizeAndClampNumericValue(
    raw: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    step: Float,
    isDecimal: Boolean,
    decimalPlaces: Int = 1
): Float {
    val safeStep = step.coerceAtLeast(0.001f)
    val clamped = raw.coerceIn(valueRange.start, valueRange.endInclusive)
    val stepsCount = ((clamped - valueRange.start) / safeStep).roundToInt()
    val quantized = (valueRange.start + stepsCount * safeStep)
        .coerceIn(valueRange.start, valueRange.endInclusive)
    return if (isDecimal) {
        val scale = when (decimalPlaces.coerceIn(1, 3)) {
            1 -> 10f
            2 -> 100f
            else -> 1000f
        }
        (quantized * scale).roundToInt() / scale
    } else {
        quantized.roundToInt().toFloat()
    }
}

private fun formatSliderNumericValue(
    value: Float,
    isDecimal: Boolean,
    decimalPlaces: Int
): String {
    if (!isDecimal) return value.roundToInt().toString()
    val places = decimalPlaces.coerceIn(1, 3)
    return String.format(Locale.US, "%.${places}f", value)
}

internal fun updateDraggingSliders(
    current: Set<String>,
    key: String,
    isDragging: Boolean
): Set<String> = if (isDragging) current + key else current - key

@Composable
internal fun SliderTrackNotches(
    valueRange: ClosedFloatingPointRange<Float>,
    tickValues: List<Float>,
    notchColor: Color = Color.Unspecified,
    horizontalPadding: Dp = 10.dp,
    modifier: Modifier = Modifier
) {
    if (tickValues.isEmpty()) return
    val span = valueRange.endInclusive - valueRange.start
    if (span <= 0f) return
    val resolvedNotchColor = if (notchColor != Color.Unspecified) {
        notchColor
    } else {
        LocalTacticalPalette.current.wellBorder
    }
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(10.dp)
            .padding(horizontal = horizontalPadding)
    ) {
        val strokeWidth = 1.5.dp.toPx()
        val tickHeight = 6.dp.toPx()
        val topY = (size.height - tickHeight) / 2f
        tickValues.forEach { tick ->
            if (tick > valueRange.start && tick < valueRange.endInclusive) {
                val fraction = ((tick - valueRange.start) / span).coerceIn(0f, 1f)
                val x = fraction * size.width
                drawLine(
                    color = resolvedNotchColor,
                    start = Offset(x, topY),
                    end = Offset(x, topY + tickHeight),
                    strokeWidth = strokeWidth
                )
            }
        }
    }
}

@Composable
fun HybridNumericSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    step: Float,
    unitSuffix: String,
    isDecimal: Boolean,
    accentColor: Color,
    sliderTestTag: String,
    inputTestTag: String,
    enabled: Boolean = true,
    inputRange: ClosedFloatingPointRange<Float> = valueRange,
    decimalPlaces: Int = 1,
    tickValues: List<Float> = emptyList(),
    secondaryValueText: String? = null,
    inputWidth: Dp = 108.dp,
    onDragStateChange: (Boolean) -> Unit = {},
    onValueChange: (Float) -> Unit
) {
    val palette = LocalTacticalPalette.current
    val focusManager = LocalFocusManager.current
    val hapticFeedback = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val formattedValue = remember(value, isDecimal, decimalPlaces) {
        formatSliderNumericValue(value, isDecimal, decimalPlaces)
    }
    var textDraft by remember(inputTestTag) { mutableStateOf(formattedValue) }
    var isInputFocused by remember(inputTestTag) { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }
    var lastSnappedValue by remember(sliderTestTag) {
        mutableStateOf(
            quantizeAndClampNumericValue(
                raw = value,
                valueRange = valueRange,
                step = step,
                isDecimal = isDecimal,
                decimalPlaces = decimalPlaces
            )
        )
    }

    LaunchedEffect(value, isDragging) {
        if (!isDragging) {
            lastSnappedValue = quantizeAndClampNumericValue(
                raw = value,
                valueRange = valueRange,
                step = step,
                isDecimal = isDecimal,
                decimalPlaces = decimalPlaces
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

    LaunchedEffect(formattedValue, isInputFocused) {
        if (!isInputFocused) {
            textDraft = formattedValue
        }
    }

    val allowNegative = inputRange.start < 0f
    val pattern = remember(isDecimal, allowNegative) {
        when {
            isDecimal && allowNegative -> Regex("^-?\\d*\\.?\\d*$")
            isDecimal -> Regex("^\\d*\\.?\\d*$")
            allowNegative -> Regex("^-?\\d*$")
            else -> Regex("^\\d*$")
        }
    }

    fun commitDraft() {
        val parsed = textDraft.toFloatOrNull()
        if (parsed != null && parsed.isFinite()) {
            val committed = quantizeAndClampNumericValue(
                raw = parsed,
                valueRange = inputRange,
                step = step,
                isDecimal = isDecimal,
                decimalPlaces = decimalPlaces
            )
            textDraft = formatSliderNumericValue(committed, isDecimal, decimalPlaces)
            lastSnappedValue = committed
            onValueChange(committed)
        } else {
            textDraft = formattedValue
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
                    .padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = if (enabled) palette.textPrimary else palette.textMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (!secondaryValueText.isNullOrBlank()) {
                    Text(
                        text = secondaryValueText,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        style = MaterialTheme.typography.labelSmall.tnum(),
                        color = if (enabled) palette.textSecondary else palette.textMuted,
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
                        if (parsed != null && parsed.isFinite() && parsed in inputRange) {
                            val snapped = quantizeAndClampNumericValue(
                                raw = parsed,
                                valueRange = inputRange,
                                step = step,
                                isDecimal = isDecimal,
                                decimalPlaces = decimalPlaces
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
                        color = palette.textUnitSuffix
                    )
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (isDecimal) KeyboardType.Decimal else KeyboardType.Number,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        commitDraft()
                        focusManager.clearFocus()
                    }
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
                    unfocusedBorderColor = palette.wellBorder,
                    disabledBorderColor = palette.wellBorder.copy(alpha = 0.5f)
                ),
                modifier = Modifier
                    .width(inputWidth)
                    .onFocusChanged { focusState ->
                        if (isInputFocused && !focusState.isFocused) {
                            commitDraft()
                        }
                        isInputFocused = focusState.isFocused
                    }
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
                            isDecimal = isDecimal,
                            decimalPlaces = decimalPlaces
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
                    inactiveTrackColor = palette.wellBorder
                ),
                modifier = Modifier
                    .height(30.dp)
                    .testTag(sliderTestTag)
            )
        }
    }
}

@Composable
fun CollapsibleParametersDrawer(
    summaryText: String,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    isSiteLocked: Boolean = false,
    accentColor: Color = Color.Unspecified,
    containerTestTag: String? = null,
    headerTestTag: String,
    lockedPillTestTag: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalTacticalPalette.current
    val resolvedAccentColor = if (accentColor != Color.Unspecified) accentColor else HorizonColors.accent
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "drawerChevronRotation"
    )

    Surface(
        color = palette.level1CardSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(palette.cardBorderWidth, palette.cardBorder),
        modifier = modifier
            .fillMaxWidth()
            .then(if (containerTestTag != null) Modifier.testTag(containerTestTag) else Modifier)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onToggleExpanded)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag(headerTestTag),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.tech_parameters_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                    maxLines = 1
                )

                Text(
                    text = summaryText,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    style = MaterialTheme.typography.labelSmall.tnum(),
                    color = resolvedAccentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                if (isSiteLocked) {
                    Surface(
                        color = HorizonColors.snrMarginal.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, HorizonColors.snrMarginal.copy(alpha = 0.6f)),
                        modifier = if (lockedPillTestTag != null) {
                            Modifier.testTag(lockedPillTestTag)
                        } else {
                            Modifier
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = HorizonColors.snrMarginal,
                                modifier = Modifier.size(11.dp)
                            )
                            Text(
                                text = stringResource(R.string.tech_parameters_site_locked),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = HorizonColors.snrMarginal,
                                maxLines = 1
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = if (expanded) {
                            stringResource(R.string.tech_parameters_done)
                        } else {
                            stringResource(R.string.tech_parameters_edit)
                        },
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textSecondary,
                        maxLines = 1
                    )
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = if (expanded) "Collapse parameters" else "Expand parameters",
                        tint = palette.textSecondary,
                        modifier = Modifier
                            .size(18.dp)
                            .rotate(chevronRotation)
                    )
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = palette.cardBorder)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        content = content
                    )
                }
            }
        }
    }
}

@Composable
fun TechPinnedTargetHeader(
    allNodes: List<MeshNode>,
    selectedNode: MeshNode?,
    siteLatitudeDeg: Double,
    onSelectNodeKey: (String?) -> Unit,
    onOpenSpecSheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    var dropdownExpanded by remember { mutableStateOf(false) }

    val favoriteNodes = remember(allNodes) {
        allNodes.filter { it.isFavorite }.sortedBy { it.displayLongName.lowercase(Locale.US) }
    }
    val remainingNodes = remember(allNodes) {
        allNodes.filterNot { it.isFavorite }.sortedWith(
            compareByDescending<MeshNode> { it.isSelf }
                .thenByDescending { it.lastHeard ?: 0L }
                .thenBy { it.displayLongName.lowercase(Locale.US) }
        )
    }

    Surface(
        color = palette.level3FloatingHud,
        shape = HorizonShapes.CardShape,
        border = BorderStroke(palette.hudBorderWidth, palette.hudBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("tech_target_node_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(modifier = Modifier.weight(1f)) {
                Surface(
                    color = palette.level2MetricWell,
                    shape = HorizonShapes.ControlShape,
                    border = BorderStroke(1.dp, palette.wellBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(HorizonShapes.ControlShape)
                        .clickable { dropdownExpanded = true }
                        .testTag("tech_target_node_dropdown")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = selectedNode?.displayLongName ?: stringResource(R.string.tech_sandbox_option),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val subtitle = if (selectedNode != null) {
                                val coords = if (selectedNode.hasValidGps) {
                                    String.format(Locale.US, "%.4f, %.4f", selectedNode.latitude, selectedNode.longitude)
                                } else {
                                    "No GPS"
                                }
                                val elev = selectedNode.groundElevationMeters?.let {
                                    String.format(Locale.US, "%.0fm ASL", it)
                                } ?: selectedNode.altitude?.let { "${it}m GPS" } ?: "ASL --"
                                "${selectedNode.displayShortName} • $coords • $elev"
                            } else {
                                String.format(Locale.US, "Off-DB • %.4f° lat", siteLatitudeDeg)
                            }
                            Text(
                                text = formatMetricAnnotatedString(subtitle, unitColor = palette.textUnitSuffix),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                style = MaterialTheme.typography.labelSmall.tnum(),
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Select target node",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                DropdownMenu(
                    expanded = dropdownExpanded,
                    onDismissRequest = { dropdownExpanded = false },
                    modifier = Modifier
                        .background(palette.level3FloatingHud)
                        .testTag("tech_target_node_menu")
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.tech_sandbox_option),
                                fontWeight = FontWeight.SemiBold,
                                color = HorizonColors.accent
                            )
                        },
                        onClick = {
                            dropdownExpanded = false
                            onSelectNodeKey(null)
                        },
                        modifier = Modifier.testTag("tech_dropdown_sandbox_item")
                    )

                    if (favoriteNodes.isNotEmpty()) {
                        HorizontalDivider(color = palette.hudBorder)
                        Text(
                            text = stringResource(R.string.telemetry_dropdown_favorites),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = HorizonColors.snrMarginal,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                        favoriteNodes.forEach { node ->
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Star,
                                        contentDescription = null,
                                        tint = HorizonColors.snrMarginal,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                text = {
                                    Text(
                                        text = "${node.displayShortName} • ${node.displayLongName}",
                                        color = palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                onClick = {
                                    dropdownExpanded = false
                                    onSelectNodeKey(node.stableKey)
                                }
                            )
                        }
                    }

                    if (remainingNodes.isNotEmpty()) {
                        HorizontalDivider(color = palette.hudBorder)
                        Text(
                            text = stringResource(R.string.telemetry_dropdown_all_nodes),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.textSecondary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                        remainingNodes.forEach { node ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "${node.displayShortName} • ${node.displayLongName}",
                                        color = palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                onClick = {
                                    dropdownExpanded = false
                                    onSelectNodeKey(node.stableKey)
                                }
                            )
                        }
                    }
                }
            }

            if (selectedNode != null) {
                val locked = selectedNode.isConfigLocked
                Surface(
                    color = (if (locked) HorizonColors.snrMarginal else HorizonColors.snrStrong).copy(alpha = 0.14f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(
                        1.dp,
                        (if (locked) HorizonColors.snrMarginal else HorizonColors.snrStrong).copy(alpha = 0.6f)
                    ),
                    modifier = Modifier.testTag("tech_node_lock_badge")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = if (locked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                            contentDescription = if (locked) "Site locked" else "Site unlocked",
                            tint = if (locked) HorizonColors.snrMarginal else HorizonColors.snrStrong,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = if (locked) "LOCKED" else "UNLOCKED",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (locked) HorizonColors.snrMarginal else HorizonColors.snrStrong,
                            maxLines = 1
                        )
                    }
                }
            }

            val specCd = stringResource(R.string.tech_spec_button_cd)
            OutlinedButton(
                onClick = onOpenSpecSheet,
                shape = HorizonShapes.ControlShape,
                border = BorderStroke(1.dp, HorizonColors.accent.copy(alpha = 0.65f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = HorizonColors.accent),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .minimumInteractiveComponentSize()
                    .semantics { contentDescription = specCd }
                    .testTag("tech_open_spec_modal_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.IosShare,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.tech_spec_button),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun TechSubTabSwitcher(
    selectedTab: TechSubTab,
    onSelectTab: (TechSubTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    val entries = TechSubTab.entries
    SingleChoiceSegmentedButtonRow(
        modifier = modifier
            .fillMaxWidth()
            .testTag("tech_subtab_switcher")
    ) {
        entries.forEachIndexed { index, tab ->
            val selected = selectedTab == tab
            val title = when (tab) {
                TechSubTab.POWER -> stringResource(R.string.tech_subtab_power)
                TechSubTab.RF_BENCH -> stringResource(R.string.tech_subtab_rf_bench)
                TechSubTab.FIELD -> stringResource(R.string.tech_subtab_field)
            }
            val sub = when (tab) {
                TechSubTab.POWER -> stringResource(R.string.tech_subtab_power_sub)
                TechSubTab.RF_BENCH -> stringResource(R.string.tech_subtab_rf_bench_sub)
                TechSubTab.FIELD -> stringResource(R.string.tech_subtab_field_sub)
            }
            val tag = when (tab) {
                TechSubTab.POWER -> "tech_subtab_power"
                TechSubTab.RF_BENCH -> "tech_subtab_rf_bench"
                TechSubTab.FIELD -> "tech_subtab_field"
            }

            SegmentedButton(
                selected = selected,
                onClick = { onSelectTab(tab) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = entries.size),
                icon = {},
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = HorizonColors.accent.copy(alpha = 0.18f),
                    activeContentColor = HorizonColors.accent,
                    activeBorderColor = HorizonColors.accent,
                    inactiveContainerColor = palette.level1CardSurface,
                    inactiveContentColor = palette.textSecondary,
                    inactiveBorderColor = palette.cardBorder
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = "$title — $sub" }
                    .testTag(tag)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = title,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (selected) HorizonColors.accent else palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = sub,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        color = if (selected) HorizonColors.accent.copy(alpha = 0.9f) else palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TechSiteSpecModalSheet(
    specText: String,
    copied: Boolean,
    onCopySpec: () -> Unit,
    onShareSpec: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalTacticalPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.level0Backdrop,
        contentColor = palette.textPrimary,
        modifier = Modifier.testTag("tech_spec_modal_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.tech_spec_section_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close spec sheet",
                        tint = palette.textSecondary
                    )
                }
            }

            Surface(
                color = palette.level1CardSurface,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(palette.cardBorderWidth, palette.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .testTag("tech_spec_preview_card")
            ) {
                Text(
                    text = specText,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = palette.textPrimary,
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onCopySpec,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, HorizonColors.accent.copy(alpha = 0.7f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = HorizonColors.accent),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("tech_copy_spec_button")
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (copied) "Copied" else stringResource(R.string.tech_copy_spec),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
                Button(
                    onClick = onShareSpec,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HorizonColors.snrStrong,
                        contentColor = HorizonColors.onAccent
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("tech_share_spec_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.tech_share_spec),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
