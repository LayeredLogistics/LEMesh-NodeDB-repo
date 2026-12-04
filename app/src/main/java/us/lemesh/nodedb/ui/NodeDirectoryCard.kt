package us.lemesh.nodedb.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.SolarPower
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.AutonomyTier
import us.lemesh.nodedb.data.BleConnectionStatus
import us.lemesh.nodedb.data.BleSyncUiState
import us.lemesh.nodedb.data.LiveTravelTelemetry
import us.lemesh.nodedb.data.MeshGeoUtils
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.NodeMultiSampleAverages
import us.lemesh.nodedb.data.PlannedNodeEntity
import us.lemesh.nodedb.data.SolarAutonomyEngine
import us.lemesh.nodedb.data.SolarHardwareConfig
import us.lemesh.nodedb.data.TelemetryPollType
import us.lemesh.nodedb.data.TemperatureUtils
import us.lemesh.nodedb.data.TimeUtils
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.NodeSelfAmber
import us.lemesh.nodedb.ui.theme.TextMuted
import us.lemesh.nodedb.ui.theme.TextPrimary
import us.lemesh.nodedb.ui.theme.formatMetricAnnotatedString
import us.lemesh.nodedb.ui.theme.tnum
import java.util.Locale
import kotlin.math.roundToInt

private const val DIRECTORY_FRESHNESS_TICK_MS = 15_000L
private const val FEET_TO_METERS = 0.3048

data class DirectoryReferenceOrigin(
    val latitude: Double,
    val longitude: Double,
    val label: String
)

fun resolveDirectoryNumericId(node: MeshNode): Long? {
    return node.num ?: node.id.removePrefix("!").toLongOrNull(16)
}

fun resolveEffectiveLastHeardMs(
    node: MeshNode,
    bleLiveNodeLastHeardMs: Map<Int, Long> = emptyMap()
): Long {
    val nodeMs = PlannedNodeEntity.normalizeTimestampMs(node.lastHeard) ?: 0L
    val liveKey = resolveDirectoryNumericId(node)?.toInt()
    val liveMs = if (liveKey != null) bleLiveNodeLastHeardMs[liveKey] ?: 0L else 0L
    return maxOf(nodeMs, liveMs)
}

fun resolveDirectoryReferenceOrigin(
    allNodes: List<MeshNode>,
    selfNode: MeshNode?,
    bleSyncState: BleSyncUiState,
    liveTravelTelemetry: LiveTravelTelemetry,
    viewshedState: ViewshedUiState,
    bridgeState: BridgeUiState
): DirectoryReferenceOrigin? {
    if (bleSyncState.status == BleConnectionStatus.CONNECTED) {
        if (liveTravelTelemetry.hasValidPosition) {
            val lat = liveTravelTelemetry.latitude
            val lon = liveTravelTelemetry.longitude
            if (lat != null && lon != null) {
                return DirectoryReferenceOrigin(lat, lon, "BLE")
            }
        }
        val myNum = bleSyncState.myNodeNum
        if (myNum != null) {
            val connectedNode = allNodes.firstOrNull { it.num == myNum && it.hasValidGps }
            if (connectedNode?.latitude != null && connectedNode.longitude != null) {
                return DirectoryReferenceOrigin(
                    latitude = connectedNode.latitude,
                    longitude = connectedNode.longitude,
                    label = connectedNode.displayShortName
                )
            }
        }
        if (selfNode?.hasValidGps == true) {
            return DirectoryReferenceOrigin(
                latitude = selfNode.latitude!!,
                longitude = selfNode.longitude!!,
                label = selfNode.displayShortName
            )
        }
    }

    val vTxLat = viewshedState.txLat
    val vTxLon = viewshedState.txLon
    if (vTxLat != null && vTxLon != null) {
        return DirectoryReferenceOrigin(vTxLat, vTxLon, "TX")
    }

    val bTxLat = bridgeState.txLat
    val bTxLon = bridgeState.txLon
    if (bTxLat != null && bTxLon != null) {
        return DirectoryReferenceOrigin(bTxLat, bTxLon, "TX")
    }

    if (liveTravelTelemetry.hasValidPosition &&
        liveTravelTelemetry.latitude != null &&
        liveTravelTelemetry.longitude != null
    ) {
        return DirectoryReferenceOrigin(
            latitude = liveTravelTelemetry.latitude,
            longitude = liveTravelTelemetry.longitude,
            label = "GPS"
        )
    }

    return selfNode?.takeIf { it.hasValidGps }?.let {
        DirectoryReferenceOrigin(
            latitude = it.latitude!!,
            longitude = it.longitude!!,
            label = it.displayShortName
        )
    }
}

fun computeNodeDistanceKm(
    node: MeshNode,
    origin: DirectoryReferenceOrigin?
): Double? {
    if (origin == null || !node.hasValidGps) return null
    val lat = node.latitude ?: return null
    val lon = node.longitude ?: return null
    return MeshGeoUtils.haversineKm(origin.latitude, origin.longitude, lat, lon)
}

fun computeNodeDistanceAndBearing(
    node: MeshNode,
    origin: DirectoryReferenceOrigin?
): Pair<Double, Double>? {
    if (origin == null || !node.hasValidGps) return null
    val lat = node.latitude ?: return null
    val lon = node.longitude ?: return null
    val distKm = MeshGeoUtils.haversineKm(origin.latitude, origin.longitude, lat, lon)
    val bearingDeg = MeshGeoUtils.bearingDegrees(origin.latitude, origin.longitude, lat, lon)
    return distKm to bearingDeg
}

fun formatDirectoryDistanceBearing(distanceAndBearing: Pair<Double, Double>?): String {
    if (distanceAndBearing == null) return "— km • —°T"
    val (distKm, bearingDeg) = distanceAndBearing
    val distText = if (distKm < 10.0) {
        String.format(Locale.US, "%.1f km", distKm)
    } else {
        String.format(Locale.US, "%.0f km", distKm)
    }
    val bearingInt = ((bearingDeg.roundToInt() % 360) + 360) % 360
    return String.format(Locale.US, "%s • %03d°T", distText, bearingInt)
}

fun formatUptimeCompact(uptimeSeconds: Long?): String {
    if (uptimeSeconds == null || uptimeSeconds <= 0L) return "—"
    return when {
        uptimeSeconds < 60L -> "${uptimeSeconds}s"
        uptimeSeconds < 3_600L -> "${uptimeSeconds / 60L}m"
        uptimeSeconds < 86_400L -> {
            val h = uptimeSeconds / 3_600L
            val m = (uptimeSeconds % 3_600L) / 60L
            "${h}h ${m}m"
        }
        else -> {
            val d = uptimeSeconds / 86_400L
            val h = (uptimeSeconds % 86_400L) / 3_600L
            "${d}d ${h}h"
        }
    }
}

fun chUtilTierColor(percent: Double?): Color {
    if (percent == null || !percent.isFinite()) return TextMuted
    return when {
        percent < 15.0 -> HorizonColors.Emerald
        percent <= 25.0 -> HorizonColors.Amber
        else -> HorizonColors.Crimson
    }
}

fun hasDirectoryEnvOrSolarSection(node: MeshNode): Boolean {
    val env = node.environmentMetrics
    val hasEnv = env != null && (
        env.temperature != null ||
            env.relativeHumidity != null ||
            env.barometricPressure != null ||
            env.voltage != null ||
            env.current != null
        )
    val solarConfig = SolarHardwareConfig.fromMeshNode(node)
    val hasCustomSolar = solarConfig != SolarHardwareConfig.DEFAULT_SANDBOX || node.isConfigLocked
    return hasEnv || hasCustomSolar
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NodeDirectoryCard(
    node: MeshNode,
    effectiveLastHeardMs: Long,
    referenceOrigin: DirectoryReferenceOrigin?,
    onToggleFavorite: (MeshNode, Boolean) -> Unit,
    onMapClick: (MeshNode) -> Unit,
    onSetTxClick: (MeshNode) -> Unit,
    onSetRxClick: (MeshNode) -> Unit,
    onLockedActionTap: (MeshNode) -> Unit,
    onDmClick: (MeshNode) -> Unit,
    onStatsClick: (MeshNode) -> Unit,
    modifier: Modifier = Modifier,
    nowMsOverride: Long? = null,
    onTracerouteClick: ((MeshNode) -> Unit)? = null,
    onPollTelemetryClick: ((MeshNode, TelemetryPollType) -> Unit)? = null,
    onRemoteAdminClick: ((MeshNode) -> Unit)? = null,
    multiSampleAverages: NodeMultiSampleAverages? = null,
    tracerouteCooldownSec: Int = 0,
    onSelectCard: ((MeshNode) -> Unit)? = null
) {
    val liveNowMs by produceState(
        initialValue = nowMsOverride ?: System.currentTimeMillis(),
        key1 = effectiveLastHeardMs,
        key2 = nowMsOverride
    ) {
        if (nowMsOverride != null) {
            value = nowMsOverride
        } else {
            while (true) {
                value = System.currentTimeMillis()
                delay(DIRECTORY_FRESHNESS_TICK_MS)
            }
        }
    }

    val telemetrySignature = remember(
        effectiveLastHeardMs,
        node.snr,
        node.rssi,
        node.hopsAway,
        node.deviceMetrics,
        node.environmentMetrics,
        node.latitude,
        node.longitude
    ) {
        "${effectiveLastHeardMs}_${node.snr}_${node.rssi}_${node.hopsAway}_" +
            "${node.deviceMetrics?.batteryLevel}_${node.deviceMetrics?.voltage}_" +
            "${node.deviceMetrics?.channelUtilization}_${node.deviceMetrics?.airUtilTx}_" +
            "${node.environmentMetrics?.temperature}_${node.environmentMetrics?.voltage}"
    }

    val palette = LocalTacticalPalette.current

    val freshnessColor = TimeUtils.lastHeardStatusColor(effectiveLastHeardMs, liveNowMs)
    val lastHeardText = TimeUtils.formatLastHeard(effectiveLastHeardMs, liveNowMs, compact = true)
    val distanceAndBearing = remember(node.latitude, node.longitude, referenceOrigin) {
        computeNodeDistanceAndBearing(node, referenceOrigin)
    }
    val distanceBearingText = remember(distanceAndBearing) {
        formatDirectoryDistanceBearing(distanceAndBearing)
    }

    val showEnvSolarRow = remember(
        node.environmentMetrics,
        node.batteryChemistry,
        node.batteryNominalVoltage,
        node.batteryCapacityMah,
        node.avgCurrentDrawMa,
        node.solarPanelWatts,
        node.panelTiltDegrees,
        node.chargeControllerType,
        node.controllerEfficiencyPct,
        node.winterHeaterWatts,
        node.heaterDutyCyclePct,
        node.winterDeratingPct,
        node.isConfigLocked
    ) {
        hasDirectoryEnvOrSolarSection(node)
    }

    val solarAutonomy = remember(
        showEnvSolarRow,
        node.batteryChemistry,
        node.batteryNominalVoltage,
        node.batteryCapacityMah,
        node.avgCurrentDrawMa,
        node.solarPanelWatts,
        node.panelTiltDegrees,
        node.chargeControllerType,
        node.controllerEfficiencyPct,
        node.winterHeaterWatts,
        node.heaterDutyCyclePct,
        node.winterDeratingPct,
        node.latitude
    ) {
        if (showEnvSolarRow) {
            SolarAutonomyEngine.evaluate(
                rawConfig = SolarHardwareConfig.fromMeshNode(node),
                latitudeDeg = node.latitude ?: SolarAutonomyEngine.DEFAULT_SANDBOX_LATITUDE
            )
        } else null
    }

    val peerNumericId = resolveDirectoryNumericId(node)
    val cardAccent = node.effectiveColor

    TacticalStatusCard(
        statusBarColor = freshnessColor,
        updateKey = telemetrySignature,
        identityKey = node.stableKey,
        updateAccentColor = HorizonColors.Emerald,
        onClick = onSelectCard?.let { cb -> { cb(node) } },
        modifier = modifier
            .fillMaxWidth()
            .testTag("node_directory_card_${node.stableKey}")
    ) {
        val cardFlash = LocalCardLiveUpdateFlashState.current
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 11.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Band 1: Identity & Role Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(freshnessColor)
                )
                Surface(
                    color = cardAccent.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(7.dp),
                    border = BorderStroke(1.dp, cardAccent.copy(alpha = 0.65f))
                ) {
                    Text(
                        text = node.displayShortName.take(4),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = cardAccent,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = node.displayLongName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (node.isConfigLocked) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = "Site configuration locked",
                                tint = HorizonColors.Amber,
                                modifier = Modifier
                                    .size(14.dp)
                                    .testTag("directory_card_lock_${node.stableKey}")
                            )
                        }
                        LiveUpdateBadgePill(
                            visible = cardFlash?.showBadge == true,
                            accentColor = HorizonColors.Emerald,
                            testTag = "directory_card_updated_${node.stableKey}"
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = node.id.ifBlank { peerNumericId?.let { String.format(Locale.US, "!%08x", it.toInt()) } ?: "—" },
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            style = MaterialTheme.typography.labelSmall.tnum(),
                            color = palette.textSecondary,
                            maxLines = 1
                        )
                        val hw = node.hwModel?.trim()?.takeIf { it.isNotEmpty() }
                        if (hw != null) {
                            DirectoryMetaTag(
                                text = hw,
                                textColor = HorizonColors.Cyan,
                                borderColor = HorizonColors.Cyan.copy(alpha = 0.35f)
                            )
                        }
                        val role = node.role?.trim()?.takeIf { it.isNotEmpty() }
                        if (role != null) {
                            DirectoryMetaTag(
                                text = role,
                                textColor = palette.textSecondary,
                                borderColor = palette.wellBorder
                            )
                        }
                    }
                }
                IconButton(
                    onClick = { onToggleFavorite(node, !node.isFavorite) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("directory_card_favorite_${node.stableKey}")
                ) {
                    Icon(
                        imageVector = if (node.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                        contentDescription = stringResource(
                            if (node.isFavorite) R.string.favorite_remove_cd else R.string.favorite_add_cd
                        ),
                        tint = if (node.isFavorite) NodeSelfAmber else palette.textMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }

                if (onTracerouteClick != null || onPollTelemetryClick != null || onRemoteAdminClick != null) {
                    var probeMenuExpanded by remember { mutableStateOf(false) }
                    Box {
                        IconButton(
                            onClick = { probeMenuExpanded = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("directory_card_more_${node.stableKey}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = stringResource(R.string.probe_overflow_cd),
                                tint = palette.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = probeMenuExpanded,
                            onDismissRequest = { probeMenuExpanded = false }
                        ) {
                            onTracerouteClick?.let { cb ->
                                val traceEnabled = !node.isSelf && peerNumericId != null && peerNumericId > 0L && tracerouteCooldownSec <= 0
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (tracerouteCooldownSec > 0) {
                                                stringResource(R.string.traceroute_trace_cooldown_fmt, tracerouteCooldownSec)
                                            } else {
                                                stringResource(R.string.probe_traceroute)
                                            },
                                            style = MaterialTheme.typography.bodySmall.tnum()
                                        )
                                    },
                                    enabled = traceEnabled,
                                    onClick = {
                                        probeMenuExpanded = false
                                        cb(node)
                                    },
                                    modifier = Modifier
                                        .alpha(if (tracerouteCooldownSec > 0) 0.45f else 1f)
                                        .testTag("directory_menu_traceroute_${node.stableKey}")
                                )
                            }
                            onPollTelemetryClick?.let { cb ->
                                DropdownMenuItem(
                                    text = { Text("Poll Telemetry Now") },
                                    enabled = peerNumericId != null && peerNumericId > 0L,
                                    onClick = {
                                        probeMenuExpanded = false
                                        cb(node, TelemetryPollType.DEVICE)
                                    },
                                    modifier = Modifier.testTag("directory_menu_poll_${node.stableKey}")
                                )
                            }
                            onRemoteAdminClick?.let { cb ->
                                DropdownMenuItem(
                                    text = { Text("Remote Admin") },
                                    enabled = peerNumericId != null && peerNumericId > 0L,
                                    onClick = {
                                        probeMenuExpanded = false
                                        cb(node)
                                    },
                                    modifier = Modifier.testTag("directory_menu_admin_${node.stableKey}")
                                )
                            }
                        }
                    }
                }
            }

            // Band 2: RF Link & Freshness Strip (Level 2 MetricWell)
            val rfBandUpdateKey = listOf(effectiveLastHeardMs, node.snr, node.rssi, node.hopsAway, node.viaMqtt)
            val lastHeardFlash = rememberLiveUpdateFlashState(
                updateKey = effectiveLastHeardMs,
                identityKey = "${node.stableKey}_last_heard",
                accentColor = HorizonColors.Cyan,
                durationMs = LIVE_METRIC_WELL_FLASH_DURATION_MS,
                peakScale = 1.0f
            )
            val snrFlash = rememberLiveUpdateFlashState(
                updateKey = node.snr to effectiveLastHeardMs,
                identityKey = "${node.stableKey}_snr",
                accentColor = HorizonColors.Cyan,
                durationMs = LIVE_METRIC_WELL_FLASH_DURATION_MS,
                peakScale = 1.0f
            )
            MetricWell(
                updateKey = rfBandUpdateKey,
                identityKey = "${node.stableKey}_band2",
                updateAccentColor = HorizonColors.Cyan,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 9.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = lastHeardText,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = if (lastHeardFlash.isFlashing) FontWeight.Black else FontWeight.SemiBold,
                            style = MaterialTheme.typography.labelSmall.tnum(),
                            color = lerp(freshnessColor, HorizonColors.Cyan, 0.75f * lastHeardFlash.progress),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = formatMetricAnnotatedString(distanceBearingText, palette.textUnitSuffix, 12.sp),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.labelSmall.tnum(),
                            color = HorizonColors.Cyan,
                            maxLines = 1
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val snrText = node.snr?.let { String.format(Locale.US, "SNR %+.1f dB", it) } ?: "SNR — dB"
                        val rssiText = node.rssi?.let { "RSSI $it dBm" } ?: "RSSI — dBm"
                        val hopsText = when {
                            node.hopsAway == 0 && !node.viaMqtt -> "Direct"
                            node.hopsAway == 0 && node.viaMqtt -> "Direct (MQTT)"
                            node.hopsAway == 1 -> "1 hop"
                            node.hopsAway != null && node.hopsAway > 1 -> "${node.hopsAway} hops"
                            node.viaMqtt -> "MQTT"
                            else -> "— hops"
                        }
                        val snrColor = when {
                            node.snr == null -> palette.textMuted
                            node.snr >= 0.0 -> HorizonColors.Emerald
                            node.snr >= -8.0 -> HorizonColors.Amber
                            else -> HorizonColors.Crimson
                        }
                        Text(
                            text = formatMetricAnnotatedString(snrText, palette.textUnitSuffix, 12.sp),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = if (snrFlash.isFlashing) FontWeight.Black else FontWeight.SemiBold,
                            style = MaterialTheme.typography.labelSmall.tnum(),
                            color = lerp(snrColor, HorizonColors.Cyan, 0.75f * snrFlash.progress),
                            maxLines = 1
                        )
                        Text(
                            text = formatMetricAnnotatedString(rssiText, palette.textUnitSuffix, 12.sp),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            style = MaterialTheme.typography.labelSmall.tnum(),
                            color = lerp(palette.textSecondary, Color.White, snrFlash.progress),
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        Text(
                            text = hopsText,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelSmall.tnum(),
                            color = if (node.hopsAway == 0 && !node.viaMqtt) HorizonColors.Emerald else palette.textPrimary,
                            maxLines = 1
                        )
                    }
                }
            }

            // Band 3: Telemetry & Environmental Grid (Level 2 MetricWell)
            val dm = node.deviceMetrics
            val battLevel = dm?.batteryLevel
            val battText = when {
                battLevel == null -> "—%"
                battLevel > 100 -> "USB"
                else -> "$battLevel%"
            }
            val voltText = dm?.voltage?.let { String.format(Locale.US, "%.2fV", it) } ?: "—V"
            val battColor = when {
                battLevel == null -> palette.textMuted
                battLevel > 100 -> HorizonColors.Cyan
                battLevel < 25 -> HorizonColors.Crimson
                battLevel < 50 -> HorizonColors.Amber
                else -> HorizonColors.Emerald
            }
            val chUtil = dm?.channelUtilization
            val airUtil = dm?.airUtilTx
            val chUtilColor = chUtilTierColor(chUtil)
            val airUtilColor = chUtilTierColor(airUtil)
            val chUtilText = chUtil?.let { String.format(Locale.US, "Ch %.1f%%", it) } ?: "Ch —%"
            val airUtilText = airUtil?.let { String.format(Locale.US, "Air %.1f%%", it) } ?: "Air —%"
            val uptimeText = "Up ${formatUptimeCompact(dm?.uptimeSeconds)}"

            val band3UpdateKey = listOf(dm, node.environmentMetrics)
            val battFlash = rememberLiveUpdateFlashState(
                updateKey = battLevel to dm?.voltage,
                identityKey = "${node.stableKey}_batt",
                accentColor = HorizonColors.Emerald,
                durationMs = LIVE_METRIC_WELL_FLASH_DURATION_MS,
                peakScale = 1.0f
            )
            val chAirFlash = rememberLiveUpdateFlashState(
                updateKey = chUtil to airUtil,
                identityKey = "${node.stableKey}_chutil",
                accentColor = HorizonColors.Emerald,
                durationMs = LIVE_METRIC_WELL_FLASH_DURATION_MS,
                peakScale = 1.0f
            )

            MetricWell(
                updateKey = band3UpdateKey,
                identityKey = "${node.stableKey}_band3",
                updateAccentColor = HorizonColors.Emerald,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 9.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    // Row 1 (Device Metrics - always shown)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = if ((battLevel ?: 0) > 100) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                                contentDescription = null,
                                tint = lerp(battColor, HorizonColors.Emerald, 0.7f * battFlash.progress),
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = formatMetricAnnotatedString("$battText • $voltText", palette.textUnitSuffix, 12.sp),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = if (battFlash.isFlashing) FontWeight.Black else FontWeight.SemiBold,
                                style = MaterialTheme.typography.labelSmall.tnum(),
                                color = lerp(battColor, HorizonColors.Emerald, 0.7f * battFlash.progress),
                                maxLines = 1
                            )
                        }
                        Text(
                            text = formatMetricAnnotatedString(chUtilText, palette.textUnitSuffix, 12.sp),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = if (chAirFlash.isFlashing) FontWeight.Black else FontWeight.SemiBold,
                            style = MaterialTheme.typography.labelSmall.tnum(),
                            color = lerp(chUtilColor, HorizonColors.Emerald, 0.7f * chAirFlash.progress),
                            maxLines = 1
                        )
                        Text(
                            text = formatMetricAnnotatedString(airUtilText, palette.textUnitSuffix, 12.sp),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = if (chAirFlash.isFlashing) FontWeight.Black else FontWeight.SemiBold,
                            style = MaterialTheme.typography.labelSmall.tnum(),
                            color = lerp(airUtilColor, HorizonColors.Emerald, 0.7f * chAirFlash.progress),
                            maxLines = 1
                        )
                        Text(
                            text = formatMetricAnnotatedString(uptimeText, palette.textUnitSuffix, 12.sp),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            style = MaterialTheme.typography.labelSmall.tnum(),
                            color = palette.textSecondary,
                            maxLines = 1
                        )
                    }

                    val hasMultiSampleAvg = (multiSampleAverages?.sampleCount ?: 0) > 1
                    if (hasMultiSampleAvg) {
                        val devAvgParts = buildList {
                            multiSampleAverages?.avgBattery?.let { add(String.format(Locale.US, "%.0f%%", it)) }
                            multiSampleAverages?.avgVoltage?.let { add(String.format(Locale.US, "%.2fV", it)) }
                            multiSampleAverages?.avgChannelUtilPct?.let { add(String.format(Locale.US, "Ch %.1f%%", it)) }
                            multiSampleAverages?.avgAirUtilTxPct?.let { add(String.format(Locale.US, "Air %.1f%%", it)) }
                            multiSampleAverages?.avgSnr?.let { add(String.format(Locale.US, "SNR %+.1fdB", it)) }
                        }
                        if (devAvgParts.isNotEmpty()) {
                            Text(
                                text = formatMetricAnnotatedString("Avg ${devAvgParts.joinToString(" • ")}", palette.textUnitSuffix, 12.sp),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                style = MaterialTheme.typography.labelSmall.tnum(),
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("directory_card_dev_avg_${node.stableKey}")
                            )
                        }
                    }

                    // Row 2 (Environmental & Power Sensors - shown when env sensor or solar config present)
                    if (showEnvSolarRow) {
                        HorizontalDivider(color = palette.wellBorder.copy(alpha = 0.7f))
                        val env = node.environmentMetrics
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("directory_card_env_row_${node.stableKey}")
                        ) {
                            if (env?.temperature != null) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Sensors,
                                        contentDescription = null,
                                        tint = HorizonColors.Cyan,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = formatMetricAnnotatedString(
                                            TemperatureUtils.formatFahrenheit(env.temperature),
                                            palette.textUnitSuffix,
                                            12.sp
                                        ),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.labelSmall.tnum(),
                                        color = palette.textPrimary,
                                        maxLines = 1
                                    )
                                }
                            }
                            if (env?.relativeHumidity != null) {
                                Text(
                                    text = formatMetricAnnotatedString(
                                        String.format(Locale.US, "RH %.0f%%", env.relativeHumidity),
                                        palette.textUnitSuffix,
                                        12.sp
                                    ),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    style = MaterialTheme.typography.labelSmall.tnum(),
                                    color = palette.textSecondary,
                                    maxLines = 1
                                )
                            }
                            if (env?.barometricPressure != null) {
                                Text(
                                    text = formatMetricAnnotatedString(
                                        String.format(Locale.US, "%.0f hPa", env.barometricPressure),
                                        palette.textUnitSuffix,
                                        12.sp
                                    ),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    style = MaterialTheme.typography.labelSmall.tnum(),
                                    color = palette.textSecondary,
                                    maxLines = 1
                                )
                            }
                            if (env?.voltage != null || env?.current != null) {
                                val pwrParts = buildList {
                                    env.voltage?.let { add(String.format(Locale.US, "%.2fV", it)) }
                                    env.current?.let { add(String.format(Locale.US, "%.0f mA", it)) }
                                }.joinToString(" • ")
                                Text(
                                    text = formatMetricAnnotatedString(pwrParts, palette.textUnitSuffix, 12.sp),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    style = MaterialTheme.typography.labelSmall.tnum(),
                                    color = HorizonColors.Amber,
                                    maxLines = 1
                                )
                            }
                            if (solarAutonomy != null) {
                                val tierColor = when (solarAutonomy.tier) {
                                    AutonomyTier.WINTER_PROOF -> HorizonColors.Emerald
                                    AutonomyTier.MARGINAL -> HorizonColors.Amber
                                    AutonomyTier.DEFICIT -> HorizonColors.Crimson
                                }
                                Surface(
                                    color = tierColor.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(1.dp, tierColor.copy(alpha = 0.55f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.SolarPower,
                                            contentDescription = null,
                                            tint = tierColor,
                                            modifier = Modifier.size(11.dp)
                                        )
                                        Text(
                                            text = formatMetricAnnotatedString(
                                                String.format(
                                                    Locale.US,
                                                    "%s • %.1fd",
                                                    solarAutonomy.tier.label,
                                                    solarAutonomy.zeroSunSurvivalDays
                                                ),
                                                palette.textUnitSuffix,
                                                12.sp
                                            ),
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.labelSmall.tnum(),
                                            color = tierColor,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                        if (hasMultiSampleAvg) {
                            val envAvgParts = buildList {
                                multiSampleAverages?.avgTempC?.let { add(TemperatureUtils.formatFahrenheit(it)) }
                                multiSampleAverages?.avgHumidity?.let { add(String.format(Locale.US, "RH %.0f%%", it)) }
                                multiSampleAverages?.avgPressure?.let { add(String.format(Locale.US, "%.0f hPa", it)) }
                                multiSampleAverages?.avgEnvVoltage?.let { add(String.format(Locale.US, "%.2fV", it)) }
                                multiSampleAverages?.avgEnvCurrentMa?.let { add(String.format(Locale.US, "%.0f mA", it)) }
                            }
                            if (envAvgParts.isNotEmpty()) {
                                Text(
                                    text = formatMetricAnnotatedString("Avg ${envAvgParts.joinToString(" • ")}", palette.textUnitSuffix, 12.sp),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    style = MaterialTheme.typography.labelSmall.tnum(),
                                    color = palette.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("directory_card_env_avg_${node.stableKey}")
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = palette.cardBorder.copy(alpha = 0.8f))

            // Band 4: Coordinates, Elevation & 5 Quick Actions
            val coordText = if (node.hasValidGps) {
                String.format(Locale.US, "%.5f, %.5f", node.latitude, node.longitude)
            } else {
                "No GPS fix"
            }
            val aslMeters = node.groundElevationMeters ?: node.altitude?.toDouble()
            val aslText = aslMeters?.let { String.format(Locale.US, "%.0fm ASL", it) } ?: "—m ASL"
            val mastMeters = node.antennaHeightFeet?.takeIf { it > 0.0 }?.let { it * FEET_TO_METERS }
            val aglText = mastMeters?.let { String.format(Locale.US, "+%.0fm AGL", it) }
            val elevSummary = listOfNotNull(aslText, aglText).joinToString(" • ")
            val posSource = when {
                node.isConfigLocked || node.isManual || node.isEdited -> "Locked / Manual"
                node.hasValidGps -> "GNSS"
                else -> "Unlocated"
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = coordText,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        style = MaterialTheme.typography.labelSmall.tnum(),
                        color = if (node.hasValidGps) palette.textSecondary else palette.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = formatMetricAnnotatedString(elevSummary, palette.textUnitSuffix, 12.sp),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        style = MaterialTheme.typography.labelSmall.tnum(),
                        color = palette.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                DirectoryMetaTag(
                    text = posSource,
                    textColor = if (posSource == "Locked / Manual") HorizonColors.Amber else palette.textSecondary,
                    borderColor = if (posSource == "Locked / Manual") HorizonColors.Amber.copy(alpha = 0.5f) else palette.wellBorder
                )
            }

            val txRxLocked = node.isConfigLocked
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DirectoryActionButton(
                    label = stringResource(R.string.directory_action_map),
                    accentColor = HorizonColors.Emerald,
                    enabled = node.hasValidGps,
                    showLock = false,
                    onClick = { onMapClick(node) },
                    testTag = "directory_card_map_${node.stableKey}",
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier.weight(1f)
                ) {
                    DirectoryActionButton(
                        label = stringResource(R.string.directory_action_set_tx),
                        accentColor = HorizonColors.Cyan,
                        enabled = !txRxLocked && node.hasValidGps,
                        showLock = txRxLocked,
                        onClick = { onSetTxClick(node) },
                        testTag = "directory_card_set_tx_${node.stableKey}",
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (txRxLocked) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .pointerInput(node.stableKey, txRxLocked) {
                                    detectTapGestures { onLockedActionTap(node) }
                                }
                        )
                    }
                }
                Box(
                    modifier = Modifier.weight(1f)
                ) {
                    DirectoryActionButton(
                        label = stringResource(R.string.directory_action_set_rx),
                        accentColor = HorizonColors.Cyan,
                        enabled = !txRxLocked && node.hasValidGps,
                        showLock = txRxLocked,
                        onClick = { onSetRxClick(node) },
                        testTag = "directory_card_set_rx_${node.stableKey}",
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (txRxLocked) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .pointerInput(node.stableKey, txRxLocked) {
                                    detectTapGestures { onLockedActionTap(node) }
                                }
                        )
                    }
                }
                DirectoryActionButton(
                    label = stringResource(R.string.directory_action_dm),
                    accentColor = HorizonColors.Amber,
                    enabled = peerNumericId != null && peerNumericId > 0L,
                    showLock = false,
                    onClick = { onDmClick(node) },
                    testTag = "directory_card_dm_${node.stableKey}",
                    modifier = Modifier.weight(1f)
                )
                DirectoryActionButton(
                    label = stringResource(R.string.directory_action_stats),
                    accentColor = TextPrimary,
                    enabled = peerNumericId != null && peerNumericId > 0L,
                    showLock = false,
                    onClick = { onStatsClick(node) },
                    testTag = "directory_card_stats_${node.stableKey}",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun DirectoryMetaTag(
    text: String,
    textColor: Color,
    borderColor: Color
) {
    val palette = LocalTacticalPalette.current
    Surface(
        color = palette.level2MetricWell,
        shape = RoundedCornerShape(5.dp),
        border = BorderStroke(1.dp, borderColor)
    ) {
        Text(
            text = text,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun DirectoryActionButton(
    label: String,
    accentColor: Color,
    enabled: Boolean,
    showLock: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(8.dp),
        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp),
        border = BorderStroke(
            1.dp,
            when {
                showLock -> HorizonColors.Amber.copy(alpha = 0.45f)
                enabled -> accentColor.copy(alpha = 0.65f)
                else -> palette.wellBorder
            }
        ),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = palette.level2MetricWell,
            contentColor = accentColor,
            disabledContainerColor = palette.level2MetricWell.copy(alpha = 0.55f),
            disabledContentColor = if (showLock) HorizonColors.Amber.copy(alpha = 0.65f) else palette.textMuted
        ),
        modifier = modifier
            .heightIn(min = 48.dp)
            .semantics {
                contentDescription = if (showLock) "$label (Locked)" else label
            }
            .testTag(testTag)
    ) {
        if (showLock) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                modifier = Modifier.size(11.dp)
            )
            Spacer(modifier = Modifier.width(2.dp))
        }
        Text(
            text = label,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Clip
        )
    }
}
