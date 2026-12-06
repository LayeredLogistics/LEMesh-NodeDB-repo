package us.lemesh.nodedb.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.data.DirectRfLink
import us.lemesh.nodedb.data.LinkDiagnosticTier
import us.lemesh.nodedb.data.MeshGeoUtils
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.formatMetricAnnotatedString
import us.lemesh.nodedb.ui.theme.tnum
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DirectRfLinksBottomSheet(
    links: List<DirectRfLink>,
    selfNode: MeshNode?,
    sortDescending: Boolean,
    onToggleSort: () -> Unit,
    onInspectNode: (MeshNode) -> Unit,
    onMeasureOnMap: (MeshNode) -> Unit,
    onAnalyzeLos: (MeshNode) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalTacticalPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val maxKm = links.maxOfOrNull { it.distanceKm }
    val avgKm = if (links.isNotEmpty()) links.map { it.distanceKm }.average() else null

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.level0Backdrop,
        contentColor = palette.textPrimary,
        modifier = Modifier
            .statusBarsPadding()
            .displayCutoutPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Straighten,
                        contentDescription = null,
                        tint = HorizonColors.snrStrong,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Direct RF Link Distances (${links.size})",
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.textPrimary
                        )
                        Text(
                            text = if (selfNode != null) {
                                "0-hop RF from ${selfNode.displayShortName} (${selfNode.id})"
                            } else {
                                "Self node GPS required for automatic 0-hop range"
                            },
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = palette.textSecondary
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_direct_links_sheet_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close direct RF links",
                        tint = palette.textSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (links.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DirectSummaryStat(
                        label = "Max Reach",
                        value = maxKm?.let {
                            String.format(Locale.US, "%.2f mi / %.2f km", MeshGeoUtils.kmToMiles(it), it)
                        } ?: "N/A",
                        modifier = Modifier.weight(1f)
                    )
                    DirectSummaryStat(
                        label = "Avg Range",
                        value = avgKm?.let {
                            String.format(Locale.US, "%.2f mi / %.2f km", MeshGeoUtils.kmToMiles(it), it)
                        } ?: "N/A",
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    OutlinedButton(
                        onClick = onToggleSort,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("toggle_direct_links_sort")
                    ) {
                        Icon(
                            imageVector = Icons.Default.SwapVert,
                            contentDescription = null,
                            tint = HorizonColors.snrStrong,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (sortDescending) "Longest First" else "Shortest First",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textPrimary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
            }

            if (links.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (selfNode == null || !selfNode.hasValidGps) {
                            "Self node lacks valid GPS coordinates. Use Measure RF mode on the map to measure between any two plotted nodes."
                        } else {
                            "No 0-hop direct RF nodes with valid GPS coordinates found."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 12.dp)
                ) {
                    items(links, key = { "${it.node.id}_${it.node.num}" }) { link ->
                        DirectRfLinkRow(
                            link = link,
                            onInspect = { onInspectNode(link.node) },
                            onMeasureOnMap = { onMeasureOnMap(link.node) },
                            onAnalyzeLos = { onAnalyzeLos(link.node) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DirectSummaryStat(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    MetricWell(modifier = modifier) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = palette.textSecondary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = formatMetricAnnotatedString(
                    text = value,
                    unitColor = palette.textUnitSuffix,
                    unitFontSize = 12.sp
                ),
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                style = MaterialTheme.typography.labelMedium.tnum(),
                color = HorizonColors.snrStrong,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DirectRfLinkRow(
    link: DirectRfLink,
    onInspect: () -> Unit,
    onMeasureOnMap: () -> Unit,
    onAnalyzeLos: () -> Unit
) {
    val palette = LocalTacticalPalette.current
    val node = link.node
    val classification = node.linkClassification
    val cardinal = MeshGeoUtils.formatCardinalDirection(link.bearingDegrees)
    val diagnostic = link.diagnostic
    val tierAccent = when (diagnostic?.tier) {
        LinkDiagnosticTier.NOMINAL -> HorizonColors.snrStrong
        LinkDiagnosticTier.CLUTTER_LOSS -> HorizonColors.snrMarginal
        LinkDiagnosticTier.SEVERE_ANOMALY -> HorizonColors.snrWeak
        null -> classification.color
    }

    TacticalStatusCard(
        statusBarColor = tierAccent,
        borderColor = if (diagnostic != null) tierAccent.copy(alpha = 0.72f) else palette.cardBorder,
        borderWidth = if (diagnostic != null) 1.4.dp else palette.cardBorderWidth,
        onClick = onAnalyzeLos,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("direct_link_row_${node.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(classification.color.copy(alpha = 0.16f))
                        .border(1.dp, classification.color.copy(alpha = 0.7f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = node.displayShortName.take(4),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = classification.color
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = node.displayLongName,
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(node.id)
                            append(" • ")
                            append(String.format(Locale.US, "%.0f° %s", link.bearingDegrees, cardinal))
                        },
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        color = palette.textSecondary
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatMetricAnnotatedString(
                            text = String.format(Locale.US, "%.2f mi", link.distanceMiles),
                            unitColor = palette.textUnitSuffix,
                            unitFontSize = 12.sp
                        ),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        style = MaterialTheme.typography.titleSmall.tnum(),
                        color = HorizonColors.snrStrong
                    )
                    Text(
                        text = formatMetricAnnotatedString(
                            text = String.format(Locale.US, "%.2f km", link.distanceKm),
                            unitColor = palette.textUnitSuffix,
                            unitFontSize = 12.sp
                        ),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        style = MaterialTheme.typography.labelSmall.tnum(),
                        color = palette.textSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (diagnostic != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(tierAccent.copy(alpha = 0.14f))
                        .border(1.dp, tierAccent.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                        .testTag("direct_link_diagnostic_${node.id}"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = formatMetricAnnotatedString(
                            text = String.format(
                                Locale.US,
                                "ΔSNR %+.1f dB • %s",
                                diagnostic.deltaSnrDb,
                                diagnostic.tier.shortLabel
                            ),
                            unitColor = palette.textUnitSuffix,
                            unitFontSize = 12.sp
                        ),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = tierAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = formatMetricAnnotatedString(
                            text = String.format(
                                Locale.US,
                                "Obs %.1f / Pred %.1f dB",
                                diagnostic.observedSnrDb,
                                diagnostic.predictedSnrDb
                            ),
                            unitColor = palette.textUnitSuffix,
                            unitFontSize = 12.sp
                        ),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        color = palette.textSecondary,
                        maxLines = 1
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val snrText = node.snr?.let { String.format(Locale.US, "SNR %.1f dB", it) } ?: "SNR N/A"
                    val rssiText = node.rssi?.let { "RSSI $it dBm" } ?: "RSSI N/A"
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(palette.level2MetricWell)
                            .border(1.dp, palette.wellBorder, RoundedCornerShape(6.dp))
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = formatMetricAnnotatedString(
                                text = "$snrText  •  $rssiText",
                                unitColor = palette.textUnitSuffix,
                                unitFontSize = 12.sp
                            ),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = HorizonColors.accent
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    TextButton(
                        onClick = onAnalyzeLos,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                        modifier = Modifier.testTag("los_link_${node.id}")
                    ) {
                        Text(
                            text = "Fresnel LoS",
                            style = MaterialTheme.typography.labelMedium,
                            color = HorizonColors.accent
                        )
                    }
                    TextButton(
                        onClick = onInspect,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                        modifier = Modifier.testTag("inspect_link_${node.id}")
                    ) {
                        Text(
                            text = "Inspect",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textSecondary
                        )
                    }
                    TextButton(
                        onClick = onMeasureOnMap,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                        modifier = Modifier.testTag("highlight_link_${node.id}")
                    ) {
                        Text(
                            text = "Map",
                            style = MaterialTheme.typography.labelMedium,
                            color = HorizonColors.snrMarginal
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun RfLinkRulerBar(
    anchorA: MeshNode?,
    anchorB: MeshNode?,
    selfNode: MeshNode?,
    onUseSelfAsAnchorA: () -> Unit,
    onInspectAnchorB: (MeshNode) -> Unit,
    onAnalyzeLos: () -> Unit,
    onOpenDirectLinksSheet: () -> Unit,
    onClear: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    showCardChrome: Boolean = true
) {
    val palette = LocalTacticalPalette.current
    val hasBothCoords = anchorA?.hasValidGps == true && anchorB?.hasValidGps == true
    val distanceKm = if (hasBothCoords) {
        MeshGeoUtils.haversineKm(
            anchorA!!.latitude!!,
            anchorA.longitude!!,
            anchorB!!.latitude!!,
            anchorB.longitude!!
        )
    } else null
    val bearing = if (hasBothCoords) {
        MeshGeoUtils.bearingDegrees(
            anchorA!!.latitude!!,
            anchorA.longitude!!,
            anchorB!!.latitude!!,
            anchorB.longitude!!
        )
    } else null
    val elevDeltaM = if (hasBothCoords && anchorA?.altitude != null && anchorB?.altitude != null) {
        anchorB.altitude - anchorA.altitude
    } else null

    val rulerContent: @Composable () -> Unit = {
        Column(
            modifier = Modifier.then(
                if (showCardChrome) Modifier.padding(12.dp) else Modifier
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Straighten,
                        contentDescription = null,
                        tint = HorizonColors.snrMarginal,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = buildString {
                            append(anchorA?.displayShortName ?: "Tap Node A")
                            append("  →  ")
                            append(anchorB?.displayShortName ?: "Tap Node B")
                        },
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                TextButton(
                    onClick = onDone,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.testTag("ruler_done_button")
                ) {
                    Text(
                        text = "Done",
                        style = MaterialTheme.typography.labelLarge,
                        color = HorizonColors.snrMarginal
                    )
                }
            }

            if (distanceKm != null && bearing != null) {
                val miles = MeshGeoUtils.kmToMiles(distanceKm)
                val cardinal = MeshGeoUtils.formatCardinalDirection(bearing)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.level2MetricWell)
                            .border(1.dp, palette.wellBorder, RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Column {
                            Text(
                                text = formatMetricAnnotatedString(
                                    text = String.format(Locale.US, "%.2f mi  •  %.2f km", miles, distanceKm),
                                    unitColor = palette.textUnitSuffix,
                                    unitFontSize = 12.sp
                                ),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                style = MaterialTheme.typography.titleSmall.tnum(),
                                color = HorizonColors.snrStrong
                            )
                            Text(
                                text = formatMetricAnnotatedString(
                                    text = buildString {
                                        append(String.format(Locale.US, "Bearing %.0f° %s", bearing, cardinal))
                                        if (elevDeltaM != null) {
                                            val sign = if (elevDeltaM >= 0) "+" else ""
                                            append("  •  ΔElev ${sign}${elevDeltaM}m")
                                        }
                                        val snr = anchorB?.snr
                                        if (snr != null) {
                                            append(String.format(Locale.US, "  •  SNR %.1f dB", snr))
                                        }
                                    },
                                    unitColor = palette.textUnitSuffix,
                                    unitFontSize = 12.sp
                                ),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = if (anchorA == null) {
                        "Tap any two plotted nodes on the map to measure distance and bearing."
                    } else {
                        "Anchor A set (${anchorA.displayShortName}). Tap a second node on the map to measure."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (selfNode?.hasValidGps == true && anchorA?.id != selfNode.id) {
                    OutlinedButton(
                        onClick = onUseSelfAsAnchorA,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("ruler_from_self_button")
                    ) {
                        Text(
                            text = "From Self",
                            style = MaterialTheme.typography.labelMedium,
                            color = HorizonColors.snrMarginal
                        )
                    }
                }

                if (anchorB != null) {
                    OutlinedButton(
                        onClick = { onInspectAnchorB(anchorB) },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("ruler_inspect_b_button")
                    ) {
                        Text(
                            text = "Inspect ${anchorB.displayShortName}",
                            style = MaterialTheme.typography.labelMedium,
                            color = HorizonColors.accent
                        )
                    }
                }

                if (anchorA != null && anchorB != null) {
                    OutlinedButton(
                        onClick = onAnalyzeLos,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("ruler_los_button")
                    ) {
                        Text(
                            text = "Fresnel",
                            style = MaterialTheme.typography.labelMedium,
                            color = HorizonColors.accent
                        )
                    }
                }

                OutlinedButton(
                    onClick = onOpenDirectLinksSheet,
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("ruler_direct_list_button")
                ) {
                    Text(
                        text = "Direct List",
                        style = MaterialTheme.typography.labelMedium,
                        color = HorizonColors.snrStrong
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                if (anchorA != null || anchorB != null) {
                    TextButton(
                        onClick = onClear,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("ruler_clear_button")
                    ) {
                        Text(
                            text = "Clear",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textSecondary
                        )
                    }
                }
            }
        }
    }

    if (showCardChrome) {
        Surface(
            color = palette.level3FloatingHud,
            shape = RoundedCornerShape(12.dp),
            modifier = modifier
                .fillMaxWidth()
                .border(palette.hudBorderWidth, HorizonColors.snrMarginal.copy(alpha = 0.75f), RoundedCornerShape(12.dp))
                .testTag("rf_link_ruler_bar")
        ) {
            rulerContent()
        }
    } else {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .testTag("rf_link_ruler_bar")
        ) {
            rulerContent()
        }
    }
}

