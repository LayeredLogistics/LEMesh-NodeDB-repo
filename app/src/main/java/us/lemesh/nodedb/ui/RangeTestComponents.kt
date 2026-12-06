package us.lemesh.nodedb.ui

import androidx.compose.animation.animateColor
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.RangeTestConfig
import us.lemesh.nodedb.data.RangeTestState
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.HorizonShapes
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.tnum
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun ConfirmRangeTestTxDialog(
    initialConfig: RangeTestConfig = RangeTestConfig(),
    isBleConnected: Boolean,
    onConfirmStart: (RangeTestConfig) -> Unit,
    onDismiss: () -> Unit
) {
    var intervalSec by remember { mutableIntStateOf(initialConfig.intervalSec.let { if (it in listOf(15, 30, 60)) it else 30 }) }
    var maxHopLimit by remember { mutableIntStateOf(initialConfig.maxHopLimit.coerceIn(0, 1)) }
    var packetCap by remember { mutableIntStateOf(initialConfig.packetCap.let { if (it in listOf(25, 50, 100)) it else 50 }) }

    val palette = LocalTacticalPalette.current

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        containerColor = palette.level3FloatingHud,
        titleContentColor = palette.textPrimary,
        textContentColor = palette.textPrimary,
        modifier = Modifier
            .widthIn(min = 280.dp, max = 380.dp)
            .padding(horizontal = 16.dp)
            .testTag("confirm_range_test_dialog"),
        icon = {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = null,
                tint = HorizonColors.snrMarginal
            )
        },
        title = {
            Text(
                text = stringResource(R.string.range_test_dialog_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Surface(
                    color = HorizonColors.snrMarginal.copy(alpha = 0.12f),
                    shape = HorizonShapes.ControlShape,
                    border = BorderStroke(1.dp, HorizonColors.snrMarginal.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = stringResource(R.string.range_test_dialog_warning),
                        style = MaterialTheme.typography.bodySmall,
                        color = HorizonColors.snrMarginal,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                if (!isBleConnected) {
                    Text(
                        text = "Connect a Meshtastic radio via BLE to transmit beacons.",
                        style = MaterialTheme.typography.labelSmall,
                        color = HorizonColors.snrWeak
                    )
                }

                Text(
                    text = "TX Interval",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(15, 30, 60).forEach { sec ->
                        FilterChip(
                            selected = intervalSec == sec,
                            onClick = { intervalSec = sec },
                            label = {
                                Text(
                                    text = "${sec}s",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = HorizonColors.snrMarginal.copy(alpha = 0.24f),
                                selectedLabelColor = HorizonColors.snrMarginal
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("range_test_interval_${sec}s")
                        )
                    }
                }

                Text(
                    text = "Hop Limit (Hard-capped ≤ 1)",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(0 to "0 Hops", 1 to "1 Hop").forEach { (hop, label) ->
                        FilterChip(
                            selected = maxHopLimit == hop,
                            onClick = { maxHopLimit = hop },
                            label = {
                                Text(
                                    text = label,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = HorizonColors.accent.copy(alpha = 0.22f),
                                selectedLabelColor = HorizonColors.accent
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("range_test_hop_$hop")
                        )
                    }
                }

                Text(
                    text = "Auto-Stop Packet Cap",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(25, 50, 100).forEach { cap ->
                        FilterChip(
                            selected = packetCap == cap,
                            onClick = { packetCap = cap },
                            label = {
                                Text(
                                    text = "$cap pkts",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = HorizonColors.snrMarginal.copy(alpha = 0.24f),
                                selectedLabelColor = HorizonColors.snrMarginal
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("range_test_cap_$cap")
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirmStart(
                        RangeTestConfig(
                            intervalSec = intervalSec,
                            maxHopLimit = maxHopLimit,
                            packetCap = packetCap
                        ).normalized()
                    )
                },
                enabled = isBleConnected,
                colors = ButtonDefaults.buttonColors(
                    containerColor = HorizonColors.snrWeak,
                    contentColor = HorizonColors.onAccent
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("range_test_confirm_start_button")
            ) {
                Text(stringResource(R.string.range_test_confirm_start))
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                border = BorderStroke(1.dp, palette.cardBorder),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("range_test_cancel_button")
            ) {
                Text(stringResource(R.string.range_test_cancel), color = palette.textPrimary)
            }
        }
    )
}

@Composable
internal fun ActiveRangeTestBanner(
    state: RangeTestState,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "range_test_pulse")
    val borderColor by transition.animateColor(
        initialValue = HorizonColors.snrMarginal,
        targetValue = HorizonColors.snrWeak,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850),
            repeatMode = RepeatMode.Reverse
        ),
        label = "range_test_border_pulse"
    )
    val packetFlash = rememberLiveUpdateFlashState(
        updateKey = state.sentCount to state.overallPdrPct,
        identityKey = "active_range_test_banner",
        accentColor = HorizonColors.snrStrong
    )
    val palette = LocalTacticalPalette.current
    val resolvedBorderColor = packetFlash.borderColor(borderColor)
    val resolvedBorderWidth = packetFlash.borderWidth(baseWidth = 1.5.dp, peakWidth = 3.0.dp)
    val bgColor = resolvedBorderColor.copy(alpha = 0.18f + (0.14f * packetFlash.progress))

    Surface(
        color = palette.level3FloatingHud,
        contentColor = palette.textPrimary,
        shape = HorizonShapes.CardShape,
        border = BorderStroke(resolvedBorderWidth, resolvedBorderColor),
        tonalElevation = 6.dp,
        shadowElevation = 6.dp,
        modifier = modifier
            .fillMaxWidth()
            .semantics { liveFlashProgress = packetFlash.progress }
            .graphicsLayer {
                scaleX = packetFlash.scale
                scaleY = packetFlash.scale
            }
            .clickable(onClick = onStop)
            .testTag("active_range_test_banner")
    ) {
        Surface(color = bgColor) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Radar,
                        contentDescription = null,
                        tint = resolvedBorderColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "RANGE TX #${state.sentCount}/${state.config.packetCap} (${state.config.intervalSec}s) • [STOP]",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = if (packetFlash.isFlashing) FontWeight.Black else FontWeight.Bold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    LiveUpdateBadgePill(
                        visible = packetFlash.showBadge,
                        accentColor = HorizonColors.snrStrong,
                        testTag = "range_test_updated_pill"
                    )
                }

                state.overallPdrPct?.let { pdr ->
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        color = HorizonColors.snrStrong.copy(alpha = 0.2f + (0.16f * packetFlash.progress)),
                        shape = HorizonShapes.ControlShape,
                        border = BorderStroke(
                            width = packetFlash.borderWidth(1.dp, 2.dp),
                            color = HorizonColors.snrStrong.copy(alpha = 0.5f + 0.5f * packetFlash.progress)
                        )
                    ) {
                        Text(
                            text = String.format(Locale.US, "PDR %d%%", pdr.roundToInt()),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = if (packetFlash.isFlashing) FontWeight.Black else FontWeight.Bold,
                            style = MaterialTheme.typography.labelSmall.tnum(),
                            color = HorizonColors.snrStrong,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))
                OutlinedButton(
                    onClick = onStop,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    border = BorderStroke(1.dp, HorizonColors.snrWeak.copy(alpha = 0.7f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = HorizonColors.snrWeak.copy(alpha = 0.2f),
                        contentColor = HorizonColors.snrWeak
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("range_test_stop_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.StopCircle,
                        contentDescription = "Stop Range Test TX",
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "STOP",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
