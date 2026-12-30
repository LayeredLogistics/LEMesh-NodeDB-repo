package us.lemesh.nodedb.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import us.lemesh.nodedb.data.DecodedTraceroute
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.TraceroutePathFilter
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.HorizonTheme
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.SpaceGroteskFontFamily
import us.lemesh.nodedb.ui.theme.tnum
import java.util.Locale

/**
 * Sleek single-row active traceroute telemetry & control HUD strip tucked directly
 * underneath the top command bar on Mesh Map, freeing the center canvas completely.
 */
@Composable
fun ActiveTracerouteHudStrip(
    traceroute: DecodedTraceroute,
    allNodes: List<MeshNode>,
    selfNode: MeshNode? = null,
    pathFilter: TraceroutePathFilter,
    onSelectPathFilter: (TraceroutePathFilter) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    onExportCard: (() -> Unit)? = null,
    onOpenHistory: (() -> Unit)? = null,
    fallbackOriginGps: Pair<Double, Double>? = null,
    connectedRadioNodeNum: Long? = null
) {
    val palette = LocalTacticalPalette.current
    val geometry = remember(traceroute, allNodes, selfNode, fallbackOriginGps, connectedRadioNodeNum) {
        resolveTracerouteGeometry(
            traceroute = traceroute,
            allNodes = allNodes,
            selfNode = selfNode,
            fallbackOriginGps = fallbackOriginGps,
            connectedRadioNodeNum = connectedRadioNodeNum
        )
    }

    val originShort = remember(traceroute.requesterNodeNum, allNodes, selfNode) {
        formatTracerouteNodeShortName(traceroute.requesterNodeNum, allNodes, selfNode).take(4)
    }
    val targetShort = remember(traceroute.responderNodeNum, allNodes, selfNode) {
        formatTracerouteNodeShortName(traceroute.responderNodeNum, allNodes, selfNode).take(4)
    }
    val weakestSnrDb = remember(traceroute.forwardHops, traceroute.returnHops) {
        (traceroute.forwardHops + traceroute.returnHops)
            .mapNotNull { it.snrDb?.takeIf { s -> s.isFinite() } }
            .minOrNull()
    }
    val weakestSnrText = weakestSnrDb?.let { String.format(Locale.US, "%+.1f dB", it) } ?: "Partial"
    val stripeColor = if (traceroute.hasReturnPath) HorizonColors.snrStrong else HorizonColors.snrMarginal
    val hopCount = traceroute.forwardHops.size.coerceAtLeast(traceroute.returnHops.size)
    val rttText = traceroute.roundTripMs?.let { ms -> String.format(Locale.US, "%.1fs", ms / 1000.0) }
    val unplacedCount = geometry.unplacedHops.size
    val routeSummaryText = buildString {
        append("$originShort \u21C4 $targetShort")
        append(" \u2022 ${hopCount}h")
        rttText?.let { append(" \u2022 $it") }
        append(" \u2022 $weakestSnrText")
        if (unplacedCount > 0) append(" \u2022 $unplacedCount unplaced")
    }
    val accent = HorizonTheme.colors.accent

    Surface(
        color = palette.level3FloatingHud,
        shape = us.lemesh.nodedb.ui.theme.HorizonShapes.CardShape,
        border = BorderStroke(palette.hudBorderWidth, accent),
        shadowElevation = 8.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("active_traceroute_hud_strip")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 3.dp left semantic status stripe
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(stripeColor)
            )

            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 8.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = routeSummaryText,
                    style = MaterialTheme.typography.labelLarge.tnum(),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("active_traceroute_hud_summary")
                )

                if (geometry.missingGpsRelayIds.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = stringResource(R.string.traceroute_hud_missing_gps_cd),
                        tint = HorizonColors.snrMarginal,
                        modifier = Modifier
                            .size(16.dp)
                            .testTag("active_traceroute_hud_missing_gps_icon")
                    )
                }

                // Inline compact Fwd | Ret | Both segmented toggle pill
                Surface(
                    color = palette.level2MetricWell,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, palette.wellBorder)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.padding(2.dp)
                    ) {
                        val hasReturn = traceroute.hasReturnPath
                        val options = listOf(
                            Triple(TraceroutePathFilter.FORWARD_ONLY, "Fwd", true),
                            Triple(TraceroutePathFilter.RETURN_ONLY, "Ret", hasReturn),
                            Triple(TraceroutePathFilter.BOTH, "Both", true)
                        )
                        options.forEach { (option, label, enabled) ->
                            val selected = pathFilter == option
                            val pillColor = when {
                                selected -> accent
                                enabled -> Color.Transparent
                                else -> Color.Transparent
                            }
                            val labelColor = when {
                                selected -> HorizonTheme.colors.onAccent
                                enabled -> palette.textSecondary
                                else -> palette.textMuted
                            }
                            val optionTag = when (option) {
                                TraceroutePathFilter.FORWARD_ONLY -> "active_traceroute_hud_filter_fwd"
                                TraceroutePathFilter.RETURN_ONLY -> "active_traceroute_hud_filter_ret"
                                TraceroutePathFilter.BOTH -> "active_traceroute_hud_filter_both"
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(pillColor)
                                    .clickable(enabled = enabled) { onSelectPathFilter(option) }
                                    .minimumInteractiveComponentSize()
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                                    .testTag(optionTag)
                            ) {
                                Text(
                                    text = label,
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                    color = labelColor,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                if (onExportCard != null) {
                    IconButton(
                        onClick = onExportCard,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("active_traceroute_hud_export")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = stringResource(R.string.traceroute_export_card_cd),
                            tint = HorizonColors.snrStrong,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                if (onOpenHistory != null) {
                    IconButton(
                        onClick = onOpenHistory,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("active_traceroute_hud_history")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = stringResource(R.string.traceroute_hud_history_cd),
                            tint = accent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onClear,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("active_traceroute_hud_clear")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.traceroute_clear_cd),
                        tint = palette.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
