package us.lemesh.nodedb.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.BridgeHopEvaluation
import us.lemesh.nodedb.data.BridgeRankTier
import us.lemesh.nodedb.data.ViewshedPointStatus
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.TacticalCanvas
import us.lemesh.nodedb.ui.theme.formatMetricAnnotatedString
import us.lemesh.nodedb.ui.theme.tnum
import java.util.Locale

internal enum class BridgeLinkVerdict(val badgeText: String) {
    PASS("PASS"),
    MARG("MARG"),
    BLOCK("BLOCK"),
    UNSET("--")
}

internal fun resolveDirectVerdict(uiState: BridgeUiState): BridgeLinkVerdict {
    if (!uiState.areBothEndpointsSet) return BridgeLinkVerdict.UNSET
    val hop = uiState.currentResult?.directBaseline ?: uiState.liveDirectHop
        ?: return BridgeLinkVerdict.UNSET
    return verdictForHop(hop)
}

internal fun resolveHeaderStatusVerdict(uiState: BridgeUiState): BridgeLinkVerdict {
    if (!uiState.areBothEndpointsSet) return BridgeLinkVerdict.UNSET
    val topCand = uiState.currentResult?.topCandidates?.firstOrNull()
    if (topCand != null) {
        return when (topCand.tier) {
            BridgeRankTier.MUTUAL_CLEAR_LOS -> BridgeLinkVerdict.PASS
            BridgeRankTier.GRAZING_BRIDGE -> BridgeLinkVerdict.MARG
            BridgeRankTier.OBSTRUCTED_FALLBACK -> if (topCand.worstLinkMarginDb >= -3.0) {
                BridgeLinkVerdict.MARG
            } else {
                BridgeLinkVerdict.BLOCK
            }
        }
    }
    return resolveDirectVerdict(uiState)
}

internal fun verdictForHop(hop: BridgeHopEvaluation): BridgeLinkVerdict {
    return when {
        hop.status == ViewshedPointStatus.CLEAR && hop.bottleneckLinkMarginDb >= 0.0 -> BridgeLinkVerdict.PASS
        hop.status == ViewshedPointStatus.GRAZING || hop.bottleneckLinkMarginDb >= -3.0 -> BridgeLinkVerdict.MARG
        else -> BridgeLinkVerdict.BLOCK
    }
}

@Composable
internal fun BridgeFinderHeaderCard(
    uiState: BridgeUiState,
    controlsExpanded: Boolean,
    onCalculateBridge: () -> Unit,
    onOpenExport: () -> Unit,
    onToggleExpanded: () -> Unit,
    modifier: Modifier = Modifier,
    showExpandToggle: Boolean = true
) {
    val palette = LocalTacticalPalette.current
    val verdict = resolveHeaderStatusVerdict(uiState)
    val stripeColor = when (verdict) {
        BridgeLinkVerdict.PASS -> palette.emerald
        BridgeLinkVerdict.MARG -> palette.amber
        BridgeLinkVerdict.BLOCK -> palette.crimson
        BridgeLinkVerdict.UNSET -> palette.textUnitSuffix
    }
    val topCand = uiState.currentResult?.topCandidates?.firstOrNull()
    val directHop = uiState.currentResult?.directBaseline ?: uiState.liveDirectHop
    val distKm = uiState.currentResult?.directDistanceKm ?: uiState.directDistanceKm

    val summaryText = when {
        !uiState.areBothEndpointsSet -> stringResource(R.string.bridge_place_tx_rx_hint)
        topCand != null && distKm != null -> String.format(
            Locale.US,
            "%.1f km • Direct %+.1f dB • #1 %+.1f dB",
            distKm,
            directHop?.bottleneckLinkMarginDb ?: 0.0,
            topCand.worstLinkMarginDb
        )
        directHop != null -> String.format(
            Locale.US,
            "%.1f km • Direct %s (%+.1f dB)",
            directHop.distanceKm,
            verdictForHop(directHop).badgeText,
            directHop.bottleneckLinkMarginDb
        )
        distKm != null -> String.format(
            Locale.US,
            "%.1f km • TX %dm / RX %dm",
            distKm,
            uiState.txAntennaHeightMeters.toInt(),
            uiState.rxAntennaHeightMeters.toInt()
        )
        else -> stringResource(R.string.bridge_place_tx_rx_hint)
    }

    val summaryColor = when {
        !uiState.areBothEndpointsSet -> palette.amber
        verdict == BridgeLinkVerdict.PASS -> palette.emerald
        verdict == BridgeLinkVerdict.MARG -> palette.amber
        verdict == BridgeLinkVerdict.BLOCK -> palette.crimson
        else -> palette.textSecondary
    }

    TacticalStatusCard(
        statusBarColor = stripeColor,
        containerColor = palette.level1CardSurface,
        borderColor = palette.cardBorder,
        borderWidth = palette.cardBorderWidth,
        shape = RoundedCornerShape(12.dp),
        statusBarWidth = 3.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("bridge_finder_header_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.bridge_solver_title),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatMetricAnnotatedString(summaryText, unitColor = palette.textUnitSuffix),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    style = MaterialTheme.typography.labelSmall.tnum(),
                    color = summaryColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("bridge_header_summary")
                )
            }

            Button(
                onClick = onCalculateBridge,
                enabled = uiState.areBothEndpointsSet && !uiState.isCalculating,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = HorizonColors.Emerald,
                    contentColor = TacticalCanvas,
                    disabledContainerColor = palette.level2MetricWell,
                    disabledContentColor = palette.textMuted
                ),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .heightIn(min = 48.dp)
                    .testTag("compact_find_bridge_button")
            ) {
                Text(
                    text = stringResource(R.string.bridge_solve_button),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            OutlinedButton(
                onClick = onOpenExport,
                enabled = uiState.areBothEndpointsSet,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(0.dp),
                border = BorderStroke(
                    width = palette.cardBorderWidth,
                    color = if (uiState.areBothEndpointsSet) HorizonColors.Cyan.copy(alpha = 0.85f) else palette.cardBorder
                ),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = palette.level2MetricWell,
                    contentColor = HorizonColors.Cyan,
                    disabledContainerColor = palette.level2MetricWell.copy(alpha = 0.55f),
                    disabledContentColor = palette.textMuted
                ),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("bridge_export_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.IosShare,
                    contentDescription = if (uiState.areBothEndpointsSet) {
                        stringResource(R.string.bridge_export_cd)
                    } else {
                        stringResource(R.string.bridge_place_tx_rx_hint)
                    },
                    modifier = Modifier.size(18.dp)
                )
            }

            if (showExpandToggle) {
                IconButton(
                    onClick = onToggleExpanded,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("bridge_drawer_toggle")
                ) {
                    Icon(
                        imageVector = if (controlsExpanded) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                        contentDescription = "Toggle bridge planner controls",
                        tint = palette.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
internal fun BridgeViewSwitcher(
    activeTab: BridgeDrawerTab,
    directVerdict: BridgeLinkVerdict,
    candidateCount: Int,
    onSelectTab: (BridgeDrawerTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    val activeFill = if (palette.isHighContrastCabMode) Color(0xFF194252) else Color(0xFF13313D)
    val clampedCount = candidateCount.coerceIn(0, 5)
    val fresnelFull = stringResource(R.string.bridge_tab_fresnel_full)
    val fresnelShort = stringResource(R.string.bridge_tab_fresnel_short)
    val resultsFull = stringResource(R.string.bridge_tab_results_full)
    val resultsShort = stringResource(R.string.bridge_tab_results_short)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(palette.level2MetricWell)
            .border(palette.cardBorderWidth, palette.cardBorder, RoundedCornerShape(10.dp))
            .padding(3.dp)
            .testTag("bridge_view_switcher")
    ) {
        val useCompactLabels = maxWidth < 310.dp
        val profileLabel = if (useCompactLabels) fresnelShort else fresnelFull
        val resultsLabel = if (useCompactLabels) resultsShort else resultsFull

        val verdictColor = when (directVerdict) {
            BridgeLinkVerdict.PASS -> palette.emerald
            BridgeLinkVerdict.MARG -> palette.amber
            BridgeLinkVerdict.BLOCK -> palette.crimson
            BridgeLinkVerdict.UNSET -> palette.textMuted
        }
        val countBadgeColor = if (clampedCount > 0) palette.emerald else palette.textMuted

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BridgeSegmentButton(
                selected = activeTab == BridgeDrawerTab.OBSTRUCTIONS,
                activeFill = activeFill,
                icon = Icons.Rounded.ShowChart,
                label = profileLabel,
                badgeText = directVerdict.badgeText,
                badgeColor = verdictColor,
                onClick = { onSelectTab(BridgeDrawerTab.OBSTRUCTIONS) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("bridge_tab_obstructions")
            )

            BridgeSegmentButton(
                selected = activeTab == BridgeDrawerTab.RESULTS,
                activeFill = activeFill,
                icon = Icons.Rounded.AccountTree,
                label = resultsLabel,
                badgeText = clampedCount.toString(),
                badgeColor = countBadgeColor,
                onClick = { onSelectTab(BridgeDrawerTab.RESULTS) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("bridge_tab_results")
            )
        }
    }
}

@Composable
private fun BridgeSegmentButton(
    selected: Boolean,
    activeFill: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    badgeText: String,
    badgeColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    val textColor = if (selected) palette.textPrimary else palette.textSecondary

    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) activeFill else Color.Transparent)
            .then(
                if (selected) {
                    Modifier.border(1.dp, HorizonColors.Cyan, RoundedCornerShape(8.dp))
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) HorizonColors.Cyan else palette.textSecondary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            fontSize = if (selected) 13.sp else 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.width(6.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(badgeColor.copy(alpha = 0.16f))
                .border(1.dp, badgeColor.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = badgeText,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelSmall.tnum(),
                color = badgeColor,
                maxLines = 1
            )
        }
    }
}
