package us.lemesh.nodedb.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.BleConnectionStatus
import us.lemesh.nodedb.data.BleSyncUiState
import us.lemesh.nodedb.data.LiveSyncStatus
import us.lemesh.nodedb.data.LiveSyncTransport
import us.lemesh.nodedb.data.MeshUnreadBadgeState
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.HorizonDimens
import us.lemesh.nodedb.ui.theme.HorizonShapes
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.NodeDirectGreen
import us.lemesh.nodedb.ui.theme.NodeMultiHopSky
import us.lemesh.nodedb.ui.theme.NodeSelfAmber
import us.lemesh.nodedb.ui.theme.TacticalCanvas
import us.lemesh.nodedb.ui.theme.TacticalOutline
import us.lemesh.nodedb.ui.theme.TacticalSurfaceElevated
import us.lemesh.nodedb.ui.theme.TextMuted
import us.lemesh.nodedb.ui.theme.TextPrimary
import us.lemesh.nodedb.ui.theme.TextSecondary
import us.lemesh.nodedb.ui.theme.tnum

/**
 * Unified collapsible top workspace HUD card used across Mesh, Viewshed, and Bridge modes.
 * Row 1 stays a slim 48.dp bar showing emblem, title, single-line summary, BLE/Sync pill,
 * quick Dark/Topo basemap toggle, and expand/collapse chevron.
 */
@Composable
internal fun UnifiedHorizonTopCard(
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    modifier: Modifier = Modifier,
    isWideLayout: Boolean = false,
    wideInlineSummary: String? = null,
    wideInlineSummaryColor: Color = TextSecondary,
    wideCenterControls: (@Composable RowScope.() -> Unit)? = null,
    wideRightAction: (@Composable () -> Unit)? = null,
    savedLayersActiveCount: Int = 0,
    layersTestTag: String = "chip_saved_layers",
    layersIconTintActive: Boolean = savedLayersActiveCount > 0,
    onOpenLayers: (() -> Unit)? = null,
    isOfflineOnlyMode: Boolean = false,
    isOfflineDownloading: Boolean = false,
    onOpenOfflineMaps: (() -> Unit)? = null,
    liveSyncStatus: LiveSyncStatus = LiveSyncStatus.OFFLINE,
    liveSyncTransport: LiveSyncTransport = LiveSyncTransport.MQTT,
    bleSyncState: BleSyncUiState = BleSyncUiState(),
    onOpenLiveSync: (() -> Unit)? = null,
    onRetryBleNow: (() -> Unit)? = null,
    baseLayer: MapBaseLayer? = null,
    onToggleQuickBaseLayer: (() -> Unit)? = null,
    totalNodeCount: Int = 0,
    isContextMenuExpanded: Boolean = false,
    hasSelectedContext: Boolean = false,
    onToggleContextMenu: (() -> Unit)? = null,
    commsUnreadBadge: MeshUnreadBadgeState = MeshUnreadBadgeState(),
    onOpenComms: (() -> Unit)? = null,
    onOpenNodeDirectory: (() -> Unit)? = null,
    showOfflineInHeader: Boolean = true,
    persistentSubBar: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        color = HorizonColors.surfaceHud,
        shape = HorizonShapes.CardShape,
        border = BorderStroke(HorizonColors.borderWidthHud, HorizonColors.borderHud),
        tonalElevation = 4.dp,
        shadowElevation = 6.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("unified_horizon_top_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = HorizonDimens.TopHudHeight)
                    .padding(start = 6.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("horizon_brand_pill"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.lemesh_brand_emblem),
                        contentDescription = stringResource(R.string.lemesh_brand_emblem_cd),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .border(1.dp, HorizonColors.Emerald.copy(alpha = 0.65f), CircleShape)
                            .testTag("toolbar_lemesh_emblem")
                    )
                    Text(
                        text = stringResource(R.string.app_full_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!wideInlineSummary.isNullOrBlank()) {
                        Text(
                            text = "•",
                            fontSize = 11.sp,
                            color = TextMuted
                        )
                        Text(
                            text = wideInlineSummary,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            style = MaterialTheme.typography.labelSmall.tnum(),
                            color = wideInlineSummaryColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .testTag("wide_header_site_summary")
                        )
                    }
                }

                if (isWideLayout && wideCenterControls != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        wideCenterControls()
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    if (isWideLayout && wideRightAction != null) {
                        wideRightAction()
                    }

                    if (showOfflineInHeader) {
                        if (onOpenOfflineMaps != null || onOpenLiveSync != null) {
                            MergedHorizonStatusPill(
                                isOfflineOnlyMode = isOfflineOnlyMode,
                                isOfflineDownloading = isOfflineDownloading,
                                onOpenOfflineMaps = onOpenOfflineMaps,
                                liveSyncStatus = liveSyncStatus,
                                liveSyncTransport = liveSyncTransport,
                                bleSyncState = bleSyncState,
                                onOpenLiveSync = onOpenLiveSync,
                                onRetryBleNow = onRetryBleNow
                            )
                        }
                    } else if (onOpenLiveSync != null) {
                        CompactLiveSyncBadge(
                            liveSyncStatus = liveSyncStatus,
                            liveSyncTransport = liveSyncTransport,
                            bleSyncState = bleSyncState,
                            onOpenLiveSync = onOpenLiveSync,
                            onRetryBleNow = onRetryBleNow
                        )
                    }

                    if (onOpenNodeDirectory != null) {
                        NodeDirectoryToolbarPill(
                            totalNodeCount = totalNodeCount,
                            onClick = onOpenNodeDirectory
                        )
                    }

                    if (onOpenComms != null) {
                        MeshCommsToolbarButton(
                            unreadBadge = commsUnreadBadge,
                            onClick = onOpenComms
                        )
                    }

                    @Suppress("UNUSED_VARIABLE")
                    val unusedBaseLayer = baseLayer
                    @Suppress("UNUSED_VARIABLE")
                    val unusedQuickToggle = onToggleQuickBaseLayer

                    if (showOfflineInHeader && onOpenLayers != null) {
                        HeaderSavedLayersButton(
                            savedLayersActiveCount = savedLayersActiveCount,
                            layersTestTag = layersTestTag,
                            layersIconTintActive = layersIconTintActive,
                            onOpenLayers = onOpenLayers
                        )
                    }

                    if (onToggleContextMenu != null) {
                        TopBarContextMenuTrigger(
                            isExpanded = isContextMenuExpanded,
                            hasSelectedContext = hasSelectedContext,
                            onToggleExpanded = onToggleContextMenu
                        )
                    }

                    IconButton(
                        onClick = onToggleExpanded,
                        modifier = Modifier
                            .widthIn(min = 34.dp)
                            .heightIn(min = 48.dp)
                            .testTag("top_card_collapse_toggle")
                    ) {
                        Icon(
                            imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = stringResource(
                                if (expanded) R.string.action_collapse_top_bar else R.string.action_expand_top_bar
                            ),
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (persistentSubBar != null) {
                HorizontalDivider(
                    thickness = HorizonDimens.BorderWidth,
                    color = HorizonColors.BorderHairline
                )
                Column(modifier = Modifier.fillMaxWidth()) {
                    persistentSubBar()
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(
                        thickness = HorizonDimens.BorderWidth,
                        color = HorizonColors.BorderHairline
                    )
                    content()
                }
            }
        }
    }
}

@Composable
internal fun NodeDirectoryToolbarPill(
    totalNodeCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cd = stringResource(R.string.directory_toolbar_cd, totalNodeCount)
    Surface(
        onClick = onClick,
        shape = HorizonShapes.ControlShape,
        color = HorizonColors.surfaceWell,
        border = BorderStroke(
            width = HorizonColors.borderWidthCard,
            color = if (totalNodeCount > 0) HorizonColors.Emerald.copy(alpha = 0.55f) else HorizonColors.borderCard
        ),
        modifier = modifier
            .heightIn(min = 36.dp)
            .semantics { contentDescription = cd }
            .testTag("node_directory_toolbar_pill")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Hub,
                contentDescription = null,
                tint = HorizonColors.Emerald,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = totalNodeCount.toString(),
                style = MaterialTheme.typography.labelSmall.tnum(),
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (totalNodeCount > 0) HorizonColors.Emerald else HorizonColors.textSub,
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun TopBarContextMenuTrigger(
    isExpanded: Boolean,
    hasSelectedContext: Boolean,
    onToggleExpanded: () -> Unit,
    modifier: Modifier = Modifier
) {
    val active = isExpanded || hasSelectedContext
    Surface(
        onClick = onToggleExpanded,
        shape = HorizonShapes.ControlShape,
        color = if (isExpanded) HorizonColors.Emerald.copy(alpha = 0.16f) else HorizonColors.surfaceWell,
        contentColor = HorizonColors.textMain,
        border = BorderStroke(
            width = HorizonColors.borderWidthCard,
            color = if (active) HorizonColors.Emerald.copy(alpha = 0.7f) else HorizonColors.borderCard
        ),
        modifier = modifier
            .heightIn(min = 36.dp)
            .testTag("context_menu_trigger")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Tune,
                contentDescription = stringResource(R.string.context_menu_trigger_cd),
                tint = if (active) HorizonColors.Emerald else HorizonColors.textMain,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = stringResource(R.string.context_menu_trigger_label),
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (isExpanded) HorizonColors.Emerald else HorizonColors.textMain,
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun MeshCommsToolbarButton(
    unreadBadge: MeshUnreadBadgeState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasUnread = unreadBadge.totalUnread > 0
    val badgeColor = if (unreadBadge.hasUnreadDm) HorizonColors.Amber else HorizonColors.Emerald
    val buttonTint = if (hasUnread) badgeColor else HorizonColors.textSub
    Surface(
        onClick = onClick,
        shape = HorizonShapes.ControlShape,
        color = if (hasUnread) badgeColor.copy(alpha = 0.16f) else HorizonColors.surfaceWell,
        border = BorderStroke(
            width = HorizonColors.borderWidthCard,
            color = if (hasUnread) badgeColor.copy(alpha = 0.7f) else HorizonColors.borderCard
        ),
        modifier = modifier
            .heightIn(min = 36.dp)
            .semantics {
                contentDescription = if (hasUnread) {
                    "Mesh Comms, ${unreadBadge.totalUnread} unread"
                } else {
                    "Mesh Comms"
                }
            }
            .testTag("comms_toolbar_button")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Forum,
                contentDescription = stringResource(R.string.comms_toolbar_cd),
                tint = buttonTint,
                modifier = Modifier.size(14.dp)
            )
            if (hasUnread) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(badgeColor)
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                        .testTag("comms_unread_badge")
                ) {
                    Text(
                        text = if (unreadBadge.totalUnread > 99) "99+" else unreadBadge.totalUnread.toString(),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        style = MaterialTheme.typography.labelSmall.tnum(),
                        color = TacticalCanvas,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
internal fun HeaderSavedLayersButton(
    savedLayersActiveCount: Int,
    layersTestTag: String,
    layersIconTintActive: Boolean,
    onOpenLayers: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onOpenLayers,
        color = if (savedLayersActiveCount > 0) HorizonColors.Emerald.copy(alpha = 0.16f) else HorizonColors.surfaceWell,
        shape = HorizonShapes.ControlShape,
        border = BorderStroke(
            1.dp,
            if (savedLayersActiveCount > 0) HorizonColors.Emerald.copy(alpha = 0.7f) else HorizonColors.borderCard
        ),
        modifier = modifier
            .heightIn(min = 36.dp)
            .testTag(layersTestTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Layers,
                contentDescription = stringResource(R.string.saved_layers_title),
                tint = if (layersIconTintActive) HorizonColors.Emerald else HorizonColors.textSub,
                modifier = Modifier.size(15.dp)
            )
            if (savedLayersActiveCount > 0) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(HorizonColors.Emerald)
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = savedLayersActiveCount.toString(),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        style = MaterialTheme.typography.labelSmall.tnum(),
                        color = TacticalCanvas
                    )
                }
            }
        }
    }
}

@Composable
internal fun HeaderOfflineDemButton(
    isOfflineOnlyMode: Boolean,
    isOfflineDownloading: Boolean,
    onOpenOfflineMaps: () -> Unit,
    modifier: Modifier = Modifier
) {
    val offlineTint = when {
        isOfflineOnlyMode -> HorizonColors.Amber
        isOfflineDownloading -> HorizonColors.Emerald
        else -> HorizonColors.textSub
    }
    Surface(
        onClick = onOpenOfflineMaps,
        color = when {
            isOfflineOnlyMode -> HorizonColors.Amber.copy(alpha = 0.16f)
            isOfflineDownloading -> HorizonColors.Emerald.copy(alpha = 0.16f)
            else -> HorizonColors.surfaceWell
        },
        shape = HorizonShapes.ControlShape,
        border = BorderStroke(
            1.dp,
            when {
                isOfflineOnlyMode -> HorizonColors.Amber.copy(alpha = 0.7f)
                isOfflineDownloading -> HorizonColors.Emerald.copy(alpha = 0.65f)
                else -> HorizonColors.borderCard
            }
        ),
        modifier = modifier
            .heightIn(min = 36.dp)
            .testTag("offline_maps_toolbar_button")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (isOfflineOnlyMode) Icons.Default.CloudOff else Icons.Default.CloudDownload,
                contentDescription = stringResource(R.string.action_offline_maps),
                tint = offlineTint,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = "DEM",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (isOfflineOnlyMode || isOfflineDownloading) offlineTint else HorizonColors.textSub,
                maxLines = 1
            )
        }
    }
}

private val BleReconnectCrimson = Color(0xFFB91C1C)

@Composable
private fun CompactLiveSyncBadge(
    liveSyncStatus: LiveSyncStatus,
    liveSyncTransport: LiveSyncTransport,
    bleSyncState: BleSyncUiState,
    onOpenLiveSync: () -> Unit,
    onRetryBleNow: (() -> Unit)? = null
) {
    val bleIsConnected = bleSyncState.status == BleConnectionStatus.CONNECTED
    val bleIsSyncing = bleSyncState.status == BleConnectionStatus.SYNCING ||
        bleSyncState.status == BleConnectionStatus.CONNECTING
    val bleIsReconnecting = bleSyncState.status == BleConnectionStatus.RECONNECTING
    val bleHighlightActive = bleIsConnected || bleIsSyncing || bleIsReconnecting

    val reconnectingPulseColor = if (bleIsReconnecting) {
        val pulseTransition = rememberInfiniteTransition(label = "compact_ble_reconnect_pulse")
        val animated by pulseTransition.animateColor(
            initialValue = BleReconnectCrimson,
            targetValue = HorizonColors.Amber,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 750),
                repeatMode = RepeatMode.Reverse
            ),
            label = "compact_ble_reconnect_color"
        )
        animated
    } else {
        HorizonColors.Amber
    }

    val syncAccent = when {
        bleIsConnected -> HorizonColors.Emerald
        bleIsSyncing -> HorizonColors.Cyan
        bleIsReconnecting -> reconnectingPulseColor
        liveSyncStatus == LiveSyncStatus.CONNECTED -> HorizonColors.Emerald
        liveSyncStatus == LiveSyncStatus.RECONNECTING -> HorizonColors.Amber
        else -> TextSecondary
    }
    val syncLabel = when {
        bleIsConnected -> {
            val shortTag = bleSyncState.connectedShortName
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: bleSyncState.connectedDeviceName?.trim()?.take(8)?.takeIf { it.isNotEmpty() }
                ?: "Radio"
            "BLE: $shortTag"
        }
        bleIsSyncing -> stringResource(R.string.ble_status_syncing)
        bleIsReconnecting -> "BLE: Reconnecting #${bleSyncState.reconnectAttempt.coerceAtLeast(1)}"
        liveSyncStatus == LiveSyncStatus.CONNECTED -> {
            if (liveSyncTransport == LiveSyncTransport.MQTT) "MQTT"
            else stringResource(R.string.live_sync_status_connected)
        }
        liveSyncStatus == LiveSyncStatus.RECONNECTING -> stringResource(R.string.live_sync_status_reconnecting)
        else -> stringResource(R.string.live_sync_status_offline)
    }
    val isSyncHighlighted = bleHighlightActive || liveSyncStatus != LiveSyncStatus.OFFLINE
    val borderAccent = when {
        bleIsConnected || liveSyncStatus == LiveSyncStatus.CONNECTED -> HorizonColors.Emerald.copy(alpha = 0.65f)
        bleIsSyncing -> HorizonColors.Cyan.copy(alpha = 0.7f)
        bleIsReconnecting -> reconnectingPulseColor.copy(alpha = 0.85f)
        liveSyncStatus == LiveSyncStatus.RECONNECTING -> HorizonColors.Amber.copy(alpha = 0.7f)
        else -> HorizonColors.BorderHairline
    }
    val pillClick = if (bleIsReconnecting) (onRetryBleNow ?: onOpenLiveSync) else onOpenLiveSync

    Surface(
        onClick = pillClick,
        color = if (!isSyncHighlighted) HorizonColors.SurfaceElevated else syncAccent.copy(alpha = if (bleIsReconnecting) 0.24f else 0.16f),
        shape = HorizonShapes.ControlShape,
        border = BorderStroke(1.dp, borderAccent),
        modifier = Modifier
            .heightIn(min = 36.dp)
            .semantics { contentDescription = "Radio and telemetry sync: $syncLabel" }
            .testTag("live_sync_toolbar_badge")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (bleHighlightActive) {
                Icon(
                    imageVector = if (bleIsConnected) Icons.Default.BluetoothConnected else Icons.Default.BluetoothSearching,
                    contentDescription = null,
                    tint = syncAccent,
                    modifier = Modifier.size(13.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(syncAccent)
                )
            }
            Text(
                text = syncLabel,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelSmall.tnum(),
                color = if (!isSyncHighlighted) HorizonColors.textMain else syncAccent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun MergedHorizonStatusPill(
    isOfflineOnlyMode: Boolean,
    isOfflineDownloading: Boolean,
    onOpenOfflineMaps: (() -> Unit)?,
    liveSyncStatus: LiveSyncStatus,
    onOpenLiveSync: (() -> Unit)?,
    modifier: Modifier = Modifier,
    liveSyncTransport: LiveSyncTransport = LiveSyncTransport.MQTT,
    bleSyncState: BleSyncUiState = BleSyncUiState(),
    onRetryBleNow: (() -> Unit)? = null
) {
    val bleIsConnected = bleSyncState.status == BleConnectionStatus.CONNECTED
    val bleIsSyncing = bleSyncState.status == BleConnectionStatus.SYNCING ||
        bleSyncState.status == BleConnectionStatus.CONNECTING
    val bleIsReconnecting = bleSyncState.status == BleConnectionStatus.RECONNECTING
    val bleHighlightActive = bleIsConnected || bleIsSyncing || bleIsReconnecting

    val reconnectingPulseColor = if (bleIsReconnecting) {
        val pulseTransition = rememberInfiniteTransition(label = "merged_ble_reconnect_pulse")
        val animated by pulseTransition.animateColor(
            initialValue = BleReconnectCrimson,
            targetValue = NodeSelfAmber,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 750),
                repeatMode = RepeatMode.Reverse
            ),
            label = "merged_ble_reconnect_color"
        )
        animated
    } else {
        NodeSelfAmber
    }

    val syncAccent = when {
        bleIsConnected -> NodeDirectGreen
        bleIsSyncing -> NodeMultiHopSky
        bleIsReconnecting -> reconnectingPulseColor
        liveSyncStatus == LiveSyncStatus.CONNECTED -> NodeDirectGreen
        liveSyncStatus == LiveSyncStatus.RECONNECTING -> NodeSelfAmber
        else -> TextSecondary
    }
    val syncLabel = when {
        bleIsConnected -> {
            val shortTag = bleSyncState.connectedShortName
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: bleSyncState.connectedDeviceName?.trim()?.take(8)?.takeIf { it.isNotEmpty() }
                ?: "Radio"
            "BLE: $shortTag"
        }
        bleIsSyncing -> stringResource(R.string.ble_status_syncing)
        bleIsReconnecting -> "BLE: Reconnecting #${bleSyncState.reconnectAttempt.coerceAtLeast(1)}"
        liveSyncStatus == LiveSyncStatus.CONNECTED -> {
            if (liveSyncTransport == LiveSyncTransport.MQTT) "MQTT"
            else stringResource(R.string.live_sync_status_connected)
        }
        liveSyncStatus == LiveSyncStatus.RECONNECTING -> stringResource(R.string.live_sync_status_reconnecting)
        else -> stringResource(R.string.live_sync_status_offline)
    }
    val isSyncHighlighted = bleHighlightActive || liveSyncStatus != LiveSyncStatus.OFFLINE
    val offlineTint = when {
        isOfflineOnlyMode -> NodeSelfAmber
        isOfflineDownloading -> NodeDirectGreen
        else -> TextSecondary
    }
    val borderAccent = when {
        bleIsConnected || liveSyncStatus == LiveSyncStatus.CONNECTED -> NodeDirectGreen.copy(alpha = 0.65f)
        bleIsSyncing -> NodeMultiHopSky.copy(alpha = 0.7f)
        bleIsReconnecting -> reconnectingPulseColor.copy(alpha = 0.85f)
        isOfflineOnlyMode || liveSyncStatus == LiveSyncStatus.RECONNECTING -> NodeSelfAmber.copy(alpha = 0.7f)
        isOfflineDownloading -> NodeDirectGreen.copy(alpha = 0.65f)
        else -> TacticalOutline
    }

    Surface(
        color = HorizonColors.surfaceWell,
        shape = HorizonShapes.ControlShape,
        border = BorderStroke(HorizonColors.borderWidthCard, borderAccent),
        modifier = modifier
            .heightIn(min = 36.dp)
            .clip(HorizonShapes.ControlShape)
            .testTag("merged_status_pill")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onOpenOfflineMaps != null) {
                Box(
                    modifier = Modifier
                        .widthIn(min = 34.dp)
                        .heightIn(min = 36.dp)
                        .background(
                            when {
                                isOfflineOnlyMode -> NodeSelfAmber.copy(alpha = 0.16f)
                                isOfflineDownloading -> NodeDirectGreen.copy(alpha = 0.16f)
                                else -> TacticalSurfaceElevated.copy(alpha = 0f)
                            }
                        )
                        .clickable(onClick = onOpenOfflineMaps)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .testTag("offline_maps_toolbar_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isOfflineOnlyMode) Icons.Default.CloudOff else Icons.Default.CloudDownload,
                        contentDescription = stringResource(R.string.action_offline_maps),
                        tint = offlineTint,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            if (onOpenOfflineMaps != null && onOpenLiveSync != null) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(18.dp)
                        .background(HorizonColors.borderCard)
                )
            }

            if (onOpenLiveSync != null) {
                val badgeClick = if (bleIsReconnecting) (onRetryBleNow ?: onOpenLiveSync) else onOpenLiveSync
                Row(
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .background(
                            if (!isSyncHighlighted) {
                                TacticalSurfaceElevated.copy(alpha = 0f)
                            } else {
                                syncAccent.copy(alpha = if (bleIsReconnecting) 0.24f else 0.16f)
                            }
                        )
                        .clickable(onClick = badgeClick)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .semantics {
                            contentDescription = "Radio and telemetry sync: $syncLabel"
                        }
                        .testTag("live_sync_toolbar_badge"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (bleHighlightActive) {
                        Icon(
                            imageVector = if (bleIsConnected) Icons.Default.BluetoothConnected else Icons.Default.BluetoothSearching,
                            contentDescription = null,
                            tint = syncAccent,
                            modifier = Modifier.size(13.dp)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(syncAccent)
                        )
                    }
                    Text(
                        text = syncLabel,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelSmall.tnum(),
                        color = if (!isSyncHighlighted) HorizonColors.textMain else syncAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Expanded MESH sub-bar inside [UnifiedHorizonTopCard]: search bar + Filters + optional Layers/DEM shortcuts.
 */
@Composable
internal fun ColumnScope.UnifiedMeshTopCardBody(
    searchQuery: String,
    activeFilterCount: Int,
    onSearchQueryChange: (String) -> Unit,
    onOpenFilters: () -> Unit,
    showStandbyActions: Boolean,
    showAddNodeButton: Boolean,
    onLoadJsonClick: () -> Unit,
    onToggleAddNodeMode: () -> Unit,
    hasFilteredSubset: Boolean,
    filteredCount: Int,
    plottedGpsCount: Int,
    onResetFilters: () -> Unit,
    showFiltersButton: Boolean = true,
    savedLayersActiveCount: Int = 0,
    onOpenLayers: (() -> Unit)? = null,
    isOfflineOnlyMode: Boolean = false,
    isOfflineDownloading: Boolean = false,
    onOpenOfflineMaps: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = HorizonDimens.TopSubBarHeight)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Search,
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier.size(17.dp)
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 38.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (searchQuery.isEmpty()) {
                Text(
                    text = stringResource(R.string.search_placeholder),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    color = TextPrimary
                ),
                cursorBrush = SolidColor(HorizonColors.Emerald),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("map_search_input")
            )
        }

        if (searchQuery.isNotEmpty()) {
            IconButton(
                onClick = { onSearchQueryChange("") },
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.action_clear_search),
                    tint = TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        if (onOpenLayers != null) {
            HeaderSavedLayersButton(
                savedLayersActiveCount = savedLayersActiveCount,
                layersTestTag = "chip_saved_layers",
                layersIconTintActive = savedLayersActiveCount > 0,
                onOpenLayers = onOpenLayers
            )
        }

        if (onOpenOfflineMaps != null) {
            HeaderOfflineDemButton(
                isOfflineOnlyMode = isOfflineOnlyMode,
                isOfflineDownloading = isOfflineDownloading,
                onOpenOfflineMaps = onOpenOfflineMaps
            )
        }

        if (showFiltersButton) {
            Surface(
                onClick = onOpenFilters,
                color = if (activeFilterCount > 0) HorizonColors.Cyan.copy(alpha = 0.16f) else HorizonColors.SurfaceElevated,
                shape = HorizonShapes.ControlShape,
                border = BorderStroke(
                    1.dp,
                    if (activeFilterCount > 0) HorizonColors.Cyan.copy(alpha = 0.7f) else HorizonColors.BorderHairline
                ),
                modifier = Modifier
                    .heightIn(min = 36.dp)
                    .testTag("map_filters_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = stringResource(R.string.map_filters_tools_title),
                        tint = if (activeFilterCount > 0) HorizonColors.Cyan else TextPrimary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = stringResource(R.string.map_filters_short),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (activeFilterCount > 0) HorizonColors.Cyan else TextPrimary
                    )
                    if (activeFilterCount > 0) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(HorizonColors.Cyan)
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = activeFilterCount.toString(),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                style = MaterialTheme.typography.labelSmall.tnum(),
                                color = TacticalCanvas
                            )
                        }
                    }
                }
            }
        }
    }

    if (showStandbyActions) {
        HorizontalDivider(
            thickness = HorizonDimens.BorderWidth,
            color = HorizonColors.BorderHairline
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = onLoadJsonClick,
                shape = HorizonShapes.ControlShape,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = HorizonColors.Emerald,
                    contentColor = TacticalCanvas
                ),
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("load_json_button")
            ) {
                Icon(
                    imageVector = Icons.Default.FolderOpen,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.action_load_json),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (showAddNodeButton) {
                OutlinedButton(
                    onClick = onToggleAddNodeMode,
                    shape = HorizonShapes.ControlShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    border = BorderStroke(1.dp, HorizonColors.Cyan.copy(alpha = 0.7f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = HorizonColors.SurfaceElevated,
                        contentColor = HorizonColors.Cyan
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("standby_add_node_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.AddLocationAlt,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.action_add_node),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    if (hasFilteredSubset) {
        HorizontalDivider(
            thickness = HorizonDimens.BorderWidth,
            color = HorizonColors.BorderHairline
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onResetFilters)
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag("filtered_subset_reset_row"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "$filteredCount/$plottedGpsCount GPS visible",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelSmall.tnum(),
                color = HorizonColors.Cyan
            )
            Text(
                text = stringResource(R.string.filters_reset_all),
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
