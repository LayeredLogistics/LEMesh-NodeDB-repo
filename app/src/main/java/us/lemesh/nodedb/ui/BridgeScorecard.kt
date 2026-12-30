package us.lemesh.nodedb.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.BridgeFixOption
import us.lemesh.nodedb.data.BridgeHopEvaluation
import us.lemesh.nodedb.data.BridgeRankTier
import us.lemesh.nodedb.data.BridgeResult
import us.lemesh.nodedb.data.LinkStatus
import us.lemesh.nodedb.data.RelayBridgeEngine
import us.lemesh.nodedb.data.RelayCandidate
import us.lemesh.nodedb.data.ViewshedPointStatus
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.HorizonShapes
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.formatMetricAnnotatedString
import us.lemesh.nodedb.ui.theme.tnum
import java.util.Locale

import kotlin.math.min

@Composable
fun BridgeScorecardSection(
    result: BridgeResult,
    selectedCandidateIndex: Int,
    onSelectCandidate: (Int) -> Unit,
    modifier: Modifier = Modifier,
    isViewshedStale: Boolean = false,
    onAlignCandidate: ((RelayCandidate) -> Unit)? = null,
    onFocusCandidate: ((Int, RelayCandidate) -> Unit)? = null,
    onSaveCandidateAsNode: ((RelayCandidate) -> Unit)? = null,
    txConfigLocked: Boolean = false,
    rxConfigLocked: Boolean = false,
    suggestedFixes: List<BridgeFixOption> = emptyList(),
    selectedFixIds: Set<String> = emptySet(),
    onToggleFixSelection: (String) -> Unit = {},
    onApplySingleFix: (String) -> Unit = {},
    onApplySelectedFixes: () -> Unit = {}
) {
    val legendSensitivity = maxOf(
        result.params.txSensitivityDbm,
        result.params.rxSensitivityDbm,
        result.params.relaySensitivityDbm
    )

    val palette = LocalTacticalPalette.current
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        DualViewshedLegend(sensitivityDbm = legendSensitivity)

        if (result.siteFilterNote.isNotBlank() || result.modelAssumptions.isNotBlank()) {
            Text(
                text = listOf(result.siteFilterNote, result.modelAssumptions)
                    .filter { it.isNotBlank() }
                    .joinToString("\n"),
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted,
                modifier = Modifier.testTag("bridge_model_assumptions")
            )
        }

        if (isViewshedStale) {
            Surface(
                color = HorizonColors.snrMarginal.copy(alpha = 0.14f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, HorizonColors.snrMarginal.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                    .testTag("bridge_viewshed_stale_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.WarningAmber,
                        contentDescription = null,
                        tint = HorizonColors.snrMarginal,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = androidx.compose.ui.res.stringResource(us.lemesh.nodedb.R.string.bridge_viewshed_stale_banner),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textPrimary
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BridgeStatBox(
                label = "Mutual Overlap",
                value = String.format(Locale.US, "%.1f km²", result.mutualOverlapAreaKm2),
                accentColor = HorizonColors.snrStrong,
                modifier = Modifier.weight(1f).testTag("bridge_overlap_area")
            )
            BridgeStatBox(
                label = "Direct TX ↔ RX",
                value = String.format(
                    Locale.US,
                    "%.1f km • %s",
                    result.directDistanceKm,
                    statusLabel(result.directBaseline.status)
                ),
                subValue = String.format(
                    Locale.US,
                    "TX→RX %+.1f • RX→TX %+.1f dB",
                    result.directBaseline.linkMarginDb,
                    result.directBaseline.reverseLinkMarginDb
                ),
                accentColor = if (result.directBaseline.status == ViewshedPointStatus.OBSTRUCTED || !result.directBaseline.isBidirectionalViable) {
                    if (result.directBaseline.status == ViewshedPointStatus.OBSTRUCTED) HorizonColors.snrWeak else HorizonColors.snrMarginal
                } else {
                    statusColor(result.directBaseline.status)
                },
                modifier = Modifier.weight(1.25f).testTag("bridge_direct_baseline")
            )
        }
        Text(
            text = formatMetricAnnotatedString(
                String.format(
                    Locale.US,
                    "TX %.1f km² • RX %.1f km² • %d sites checked in %d ms (%d tiles)",
                    result.txCoveredAreaKm2,
                    result.rxCoveredAreaKm2,
                    result.candidatesEvaluated,
                    result.computeTimeMs,
                    result.tileCountUsed
                ),
                unitColor = palette.textUnitSuffix
            ),
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 12.sp,
            style = MaterialTheme.typography.labelSmall.tnum(),
            color = palette.textMuted
        )

        val topTier = result.topCandidates.firstOrNull()?.tier
        if (topTier != null && topTier != BridgeRankTier.MUTUAL_CLEAR_LOS) {
            Surface(
                color = HorizonColors.snrMarginal.copy(alpha = 0.14f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, HorizonColors.snrMarginal.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.WarningAmber,
                        contentDescription = null,
                        tint = HorizonColors.snrMarginal,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (topTier == BridgeRankTier.GRAZING_BRIDGE) {
                            "No site cleared 60% Fresnel on both hops. Showing highest-margin Grazing candidates—try raising the Relay Mast."
                        } else {
                            "Terrain or bidirectional RF margin prevents a clear two-hop link. Try raising masts, antenna gain, or TX power."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textPrimary
                    )
                }
            }
        }

        if (txConfigLocked && rxConfigLocked) {
            Surface(
                color = HorizonColors.snrMarginal.copy(alpha = 0.14f),
                shape = HorizonShapes.ControlShape,
                border = BorderStroke(1.dp, HorizonColors.snrMarginal.copy(alpha = 0.65f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bridge_locked_relay_preset_badge")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = HorizonColors.snrMarginal,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = stringResource(R.string.bridge_tx_rx_locked_pill),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = HorizonColors.snrMarginal
                    )
                }
            }
        }

        if (suggestedFixes.isNotEmpty()) {
            val selectedFixes = suggestedFixes.filter { it.id in selectedFixIds }
            val projection = RelayBridgeEngine.computeCombinedProjection(result, selectedFixes)
            val projColor = when (projection.projectedStatus) {
                LinkStatus.PASS -> HorizonColors.snrStrong
                LinkStatus.MARGINAL -> HorizonColors.snrMarginal
                LinkStatus.FAIL -> HorizonColors.snrWeak
            }

            Surface(
                color = projColor.copy(alpha = 0.14f),
                shape = HorizonShapes.ControlShape,
                border = BorderStroke(1.dp, projColor.copy(alpha = 0.65f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bridge_combined_projected_margin")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.bridge_combined_projected_margin),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary
                    )
                    Text(
                        text = String.format(
                            Locale.US,
                            "%+.1f dB • %s",
                            projection.projectedCombinedMarginDb,
                            projection.projectedStatus.label
                        ),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        style = MaterialTheme.typography.labelMedium.tnum(),
                        color = projColor
                    )
                }
            }

            Text(
                text = stringResource(R.string.bridge_suggested_fixes_title),
                style = MaterialTheme.typography.titleSmall,
                color = palette.textPrimary
            )

            suggestedFixes.forEach { fix ->
                val isSelected = fix.id in selectedFixIds
                val fixColor = when (fix.projectedStatus) {
                    LinkStatus.PASS -> HorizonColors.snrStrong
                    LinkStatus.MARGINAL -> HorizonColors.snrMarginal
                    LinkStatus.FAIL -> HorizonColors.snrWeak
                }
                Surface(
                    color = if (isSelected) palette.level2MetricWell else palette.level1CardSurface,
                    shape = HorizonShapes.ControlShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(HorizonShapes.ControlShape)
                        .border(
                            width = if (isSelected) 1.5.dp else palette.cardBorderWidth,
                            color = if (isSelected) HorizonColors.snrStrong else palette.cardBorder,
                            shape = HorizonShapes.ControlShape
                        )
                        .clickable { onToggleFixSelection(fix.id) }
                        .testTag("bridge_fix_card_${fix.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(if (isSelected) HorizonColors.snrStrong else fixColor.copy(alpha = 0.22f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "#${fix.rank}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = if (isSelected) HorizonColors.onAccent else fixColor
                                    )
                                }
                                Text(
                                    text = fix.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = formatMetricAnnotatedString(
                                        String.format(Locale.US, "%+.1f dB", fix.marginGainDb),
                                        unitColor = palette.textUnitSuffix
                                    ),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    style = MaterialTheme.typography.labelSmall.tnum(),
                                    color = fixColor
                                )
                            }
                            Text(
                                text = "${fix.deltaDescription} • ${fix.projectedStatus.label}",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                style = MaterialTheme.typography.labelSmall.tnum(),
                                color = palette.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = { onApplySingleFix(fix.id) },
                            shape = HorizonShapes.ControlShape,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            border = BorderStroke(1.dp, fixColor.copy(alpha = 0.7f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = fixColor),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("apply_single_fix_${fix.id}")
                        ) {
                            Text(
                                text = stringResource(R.string.bridge_apply_single_fix),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            val acceptLabel = when (selectedFixes.size) {
                0 -> "Select Fix(es) to Apply"
                1 -> {
                    val only = selectedFixes.first()
                    String.format(Locale.US, "Accept Fix #%d (%+.1f dB)", only.rank, projection.totalGainDb)
                }
                else -> String.format(
                    Locale.US,
                    "Accept %d Selected Fixes (%+.1f dB)",
                    selectedFixes.size,
                    projection.totalGainDb
                )
            }
            Button(
                onClick = onApplySelectedFixes,
                enabled = selectedFixes.isNotEmpty(),
                shape = HorizonShapes.ControlShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = HorizonColors.snrStrong,
                    contentColor = HorizonColors.onAccent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("accept_selected_fixes_button")
            ) {
                Text(
                    text = acceptLabel,
                    style = MaterialTheme.typography.labelLarge.tnum(),
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Default.EmojiEvents,
                contentDescription = null,
                tint = HorizonColors.snrMarginal,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Top ${result.topCandidates.size} Bidirectional Relay Sites",
                style = MaterialTheme.typography.titleSmall,
                color = palette.textPrimary
            )
        }

        result.topCandidates.forEachIndexed { idx, candidate ->
            BridgeCandidateCard(
                candidate = candidate,
                relayMastMeters = result.params.relayAntennaHeightMeters,
                isSelected = idx == selectedCandidateIndex,
                onClick = { onSelectCandidate(idx) },
                onFocusMap = {
                    onSelectCandidate(idx)
                    onFocusCandidate?.invoke(idx, candidate)
                },
                onSaveAsNode = onSaveCandidateAsNode?.let { cb -> { cb(candidate) } },
                onAlign = onAlignCandidate?.let { cb -> { cb(candidate) } }
            )
        }
    }
}

@Composable
internal fun BridgeCandidateCard(
    candidate: RelayCandidate,
    relayMastMeters: Double,
    isSelected: Boolean,
    onClick: () -> Unit,
    onFocusMap: (() -> Unit)? = null,
    onSaveAsNode: (() -> Unit)? = null,
    onAlign: (() -> Unit)? = null
) {
    val tierColor = when (candidate.tier) {
        BridgeRankTier.MUTUAL_CLEAR_LOS -> HorizonColors.snrStrong
        BridgeRankTier.GRAZING_BRIDGE -> HorizonColors.snrMarginal
        BridgeRankTier.OBSTRUCTED_FALLBACK -> HorizonColors.snrWeak
    }
    val onTierColor = if (candidate.tier == BridgeRankTier.OBSTRUCTED_FALLBACK) Color.White else HorizonColors.onAccent
    val tierText = when (candidate.tier) {
        BridgeRankTier.MUTUAL_CLEAR_LOS -> "Clear LoS"
        BridgeRankTier.GRAZING_BRIDGE -> "Grazing"
        BridgeRankTier.OBSTRUCTED_FALLBACK -> "Blocked"
    }

    val palette = LocalTacticalPalette.current
    TacticalStatusCard(
        statusBarColor = tierColor,
        containerColor = if (isSelected) palette.level2MetricWell else palette.level1CardSurface,
        borderColor = if (isSelected) tierColor else palette.cardBorder,
        borderWidth = if (isSelected) 1.5.dp else palette.cardBorderWidth,
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("relay_candidate_card_${candidate.rank}")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(tierColor)
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (candidate.rank == 1) "#1 BEST" else "#${candidate.rank}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = onTierColor
                        )
                    }
                    Text(
                        text = tierText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = tierColor
                    )
                    if (candidate.inViewshedOverlap) {
                        Text(
                            text = "• Overlap",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = palette.textSecondary
                        )
                    }
                }

                Text(
                    text = formatMetricAnnotatedString(
                        String.format(Locale.US, "%+.1f dB 2-way", candidate.worstLinkMarginDb),
                        unitColor = palette.textUnitSuffix
                    ),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    style = MaterialTheme.typography.labelSmall.tnum(),
                    color = if (candidate.worstLinkMarginDb >= 0.0) tierColor else HorizonColors.snrWeak
                )
            }

            Text(
                text = formatMetricAnnotatedString(
                    String.format(
                        Locale.US,
                        "%.5f, %.5f • %.0f m ASL • %.0f m AGL",
                        candidate.latitude,
                        candidate.longitude,
                        candidate.groundElevationMeters,
                        relayMastMeters
                    ),
                    unitColor = palette.textUnitSuffix
                ),
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                style = MaterialTheme.typography.labelSmall.tnum(),
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            // 3-Column Recessed Margin Readout
            MetricWell {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CandidateMarginColumn(
                        label = "TX → Relay",
                        marginDb = candidate.txHop.bottleneckLinkMarginDb,
                        accentColor = if (candidate.txHop.bottleneckLinkMarginDb >= 0.0) palette.emerald else palette.crimson,
                        modifier = Modifier.weight(1f)
                    )
                    CandidateMarginColumn(
                        label = "Relay → RX",
                        marginDb = candidate.rxHop.bottleneckLinkMarginDb,
                        accentColor = if (candidate.rxHop.bottleneckLinkMarginDb >= 0.0) palette.emerald else palette.crimson,
                        modifier = Modifier.weight(1f)
                    )
                    CandidateMarginColumn(
                        label = "Bottleneck",
                        marginDb = candidate.worstLinkMarginDb,
                        accentColor = tierColor,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 2-way reverse breakdown line
            val minFresnelPct = (min(candidate.txHop.minFresnelRatio, candidate.rxHop.minFresnelRatio) * 100.0)
                .coerceIn(-99.0, 999.0)
            Text(
                text = formatMetricAnnotatedString(
                    String.format(
                        Locale.US,
                        "Relay → TX %+.1f dB • RX → Relay %+.1f dB • F1 %.0f%%",
                        candidate.txHop.reverseLinkMarginDb,
                        candidate.rxHop.reverseLinkMarginDb,
                        minFresnelPct
                    ),
                    unitColor = palette.textUnitSuffix
                ),
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                style = MaterialTheme.typography.labelSmall.tnum(),
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (candidate.selectionReason.isNotBlank()) {
                Text(
                    text = candidate.selectionReason,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    modifier = Modifier.testTag("relay_candidate_reason_${candidate.rank}")
                )
            }

            if (onFocusMap != null || onSaveAsNode != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onFocusMap != null) {
                        OutlinedButton(
                            onClick = onFocusMap,
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            border = BorderStroke(1.dp, HorizonColors.accent.copy(alpha = 0.7f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = HorizonColors.accent),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                                .testTag("relay_candidate_focus_${candidate.rank}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CenterFocusStrong,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Focus Map",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (onSaveAsNode != null) {
                        OutlinedButton(
                            onClick = onSaveAsNode,
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            border = BorderStroke(1.dp, HorizonColors.snrMarginal.copy(alpha = 0.75f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = HorizonColors.snrMarginal),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                                .testTag("relay_candidate_save_node_${candidate.rank}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AddLocationAlt,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Save as Node",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (onAlign != null) {
                OutlinedButton(
                    onClick = onAlign,
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    border = BorderStroke(1.dp, HorizonColors.snrStrong.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .testTag("relay_candidate_align_${candidate.rank}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Explore,
                        contentDescription = null,
                        tint = HorizonColors.snrStrong,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Align Antenna to Relay #${candidate.rank}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = HorizonColors.snrStrong
                    )
                }
            }
        }
    }
}

@Composable
private fun CandidateMarginColumn(
    label: String,
    marginDb: Double,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = palette.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = formatMetricAnnotatedString(
                String.format(Locale.US, "%+.1f dB", marginDb),
                unitColor = palette.textUnitSuffix
            ),
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.labelLarge.tnum(),
            color = accentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun BidirectionalHopSummaryBlock(
    forwardLabel: String,
    reverseLabel: String,
    hop: BridgeHopEvaluation
) {
    val palette = LocalTacticalPalette.current
    val fresnelPct = (hop.minFresnelRatio * 100.0).coerceIn(-99.0, 999.0)
    val forwardColor = if (!hop.forwardPasses) HorizonColors.snrWeak else statusColor(hop.status)
    val reverseColor = if (!hop.reversePasses) HorizonColors.snrWeak else statusColor(hop.status)
    MetricWell {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatMetricAnnotatedString(
                        String.format(Locale.US, "%s • %.1f km • %.0f%% F1", forwardLabel, hop.distanceKm, fresnelPct),
                        unitColor = palette.textUnitSuffix
                    ),
                    style = MaterialTheme.typography.bodySmall.tnum(),
                    fontSize = 12.sp,
                    color = palette.textSecondary
                )
                Text(
                    text = formatMetricAnnotatedString(
                        String.format(Locale.US, "%.1f dBm (%+.1f dB)", hop.predictedRssiDbm, hop.linkMarginDb),
                        unitColor = palette.textUnitSuffix
                    ),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    style = MaterialTheme.typography.labelSmall.tnum(),
                    color = forwardColor
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = reverseLabel,
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 12.sp,
                    color = palette.textMuted
                )
                Text(
                    text = formatMetricAnnotatedString(
                        String.format(Locale.US, "%.1f dBm (%+.1f dB)", hop.reverseRssiDbm, hop.reverseLinkMarginDb),
                        unitColor = palette.textUnitSuffix
                    ),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    style = MaterialTheme.typography.labelSmall.tnum(),
                    color = reverseColor
                )
            }
        }
    }
}

@Composable
fun DualViewshedLegend(sensitivityDbm: Double) {
    val palette = LocalTacticalPalette.current
    val floorDbm = sensitivityDbm.coerceAtMost(-90.0)
    val yellowDbm = kotlin.math.round(-60.0 + (floorDbm - (-60.0)) * 0.42).toInt()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.level0Backdrop)
            .border(1.dp, palette.cardBorder, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendDot(color = HorizonColors.snrMarginal, label = "TX Only")
            LegendDot(color = HorizonColors.accent, label = "RX Only")
            LegendDot(color = HorizonColors.snrStrong, label = "Mutual Bridge RSSI")
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(
                    Brush.horizontalGradient(
                        0.0f to HorizonColors.snrStrong,
                        0.42f to HorizonColors.snrMarginal,
                        0.72f to HorizonColors.snrMarginal,
                        1.0f to HorizonColors.snrWeak
                    )
                )
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("> -60 dBm", fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp, color = HorizonColors.snrStrong)
            Text("$yellowDbm dBm", fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp, color = HorizonColors.snrMarginal)
            Text("${sensitivityDbm.toInt()} dBm", fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp, color = HorizonColors.snrWeak)
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 12.sp,
            color = LocalTacticalPalette.current.textSecondary
        )
    }
}

@Composable
private fun BridgeStatBox(
    label: String,
    value: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
    subValue: String? = null
) {
    val palette = LocalTacticalPalette.current
    MetricWell(
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = palette.textSecondary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = formatMetricAnnotatedString(value, unitColor = palette.textUnitSuffix),
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                style = MaterialTheme.typography.labelLarge.tnum(),
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subValue != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = formatMetricAnnotatedString(subValue, unitColor = palette.textUnitSuffix),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    style = MaterialTheme.typography.labelSmall.tnum(),
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun statusColor(status: ViewshedPointStatus): Color = when (status) {
    ViewshedPointStatus.CLEAR -> HorizonColors.snrStrong
    ViewshedPointStatus.GRAZING -> HorizonColors.snrMarginal
    ViewshedPointStatus.OBSTRUCTED -> HorizonColors.snrWeak
}

private fun statusLabel(status: ViewshedPointStatus): String = when (status) {
    ViewshedPointStatus.CLEAR -> "Clear"
    ViewshedPointStatus.GRAZING -> "Grazing"
    ViewshedPointStatus.OBSTRUCTED -> "Blocked"
}
