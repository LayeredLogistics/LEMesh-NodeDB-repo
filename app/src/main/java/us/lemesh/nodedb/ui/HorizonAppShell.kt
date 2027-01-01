package us.lemesh.nodedb.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.SettingsInputAntenna
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.data.BleConnectionStatus
import us.lemesh.nodedb.data.BleSyncUiState
import us.lemesh.nodedb.data.MeshUnreadBadgeState
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.HorizonDimens
import us.lemesh.nodedb.ui.theme.HorizonShapes
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.tnum
import java.util.Locale

@Composable
fun HorizonRadioStatusBar(
    bleSyncState: BleSyncUiState,
    unreadAlertCount: Int,
    onOpenRadioSheet: () -> Unit,
    onOpenNotifications: () -> Unit,
    modifier: Modifier = Modifier,
    networkConnected: Boolean = false,
    onOpenSearch: (() -> Unit)? = null
) {
    val connected = bleSyncState.status == BleConnectionStatus.CONNECTED
    val connecting = bleSyncState.status == BleConnectionStatus.SYNCING ||
        bleSyncState.status == BleConnectionStatus.CONNECTING ||
        bleSyncState.status == BleConnectionStatus.RECONNECTING
    val shortTag = bleSyncState.connectedShortName?.trim()?.takeIf { it.isNotEmpty() }
        ?: bleSyncState.connectedDeviceName?.trim()?.take(8)?.takeIf { it.isNotEmpty() }
        ?: "Radio"
    val stateLabel = when {
        connected -> "Connected"
        bleSyncState.status == BleConnectionStatus.RECONNECTING -> "Reconnecting"
        connecting -> "Linking"
        else -> "Offline"
    }
    val connectionLabel = "$shortTag · $stateLabel"
    val batteryLabel = bleSyncState.localBatteryPercent?.let { "$it%" } ?: "--"
    val accent = when {
        connected -> HorizonColors.snrStrong
        connecting -> HorizonColors.snrMarginal
        else -> HorizonColors.textSub
    }

    Surface(
        color = HorizonColors.navChrome,
        contentColor = HorizonColors.textMain,
        modifier = modifier
            .fillMaxWidth()
            .testTag("horizon_radio_status_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                onClick = onOpenRadioSheet,
                color = accent.copy(alpha = 0.14f),
                shape = HorizonShapes.ChipShape,
                border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .semantics {
                        contentDescription = "Radio $connectionLabel, battery $batteryLabel"
                    }
                    .testTag("horizon_radio_status_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(accent, CircleShape)
                    )
                    Text(
                        text = connectionLabel,
                        color = HorizonColors.textMain,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = batteryLabel,
                        color = HorizonColors.textSub,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        style = androidx.compose.material3.MaterialTheme.typography.labelSmall.tnum(),
                        modifier = Modifier.testTag("horizon_radio_battery")
                    )
                    if (networkConnected) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(HorizonColors.accent, CircleShape)
                                .testTag("horizon_radio_lem_dot")
                        )
                    }
                }
            }
            if (onOpenSearch != null) {
                IconButton(
                    onClick = onOpenSearch,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("horizon_node_search")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Search nodes",
                        tint = HorizonColors.textSub
                    )
                }
            }
            BadgedBox(
                badge = {
                    if (unreadAlertCount > 0) {
                        Badge { Text(unreadAlertCount.coerceAtMost(99).toString()) }
                    }
                }
            ) {
                IconButton(
                    onClick = onOpenNotifications,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("horizon_notifications_bell")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Notifications,
                        contentDescription = "Notifications inbox",
                        tint = if (unreadAlertCount > 0) HorizonColors.snrMarginal else HorizonColors.textSub
                    )
                }
            }
        }
    }
}

@Composable
fun HorizonBottomNavigationBar(
    selectedTab: HorizonAppTab,
    onSelectTab: (HorizonAppTab) -> Unit,
    unreadChatCount: Int = 0,
    modifier: Modifier = Modifier
) {
    Surface(
        color = HorizonColors.navChrome,
        contentColor = HorizonColors.textMain,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(
                thickness = HorizonColors.borderWidthHud,
                color = HorizonColors.borderHud
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .windowInsetsPadding(
                        WindowInsets.displayCutout.only(
                            WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
                        )
                    )
                    .height(HorizonDimens.BottomNavHeight)
                    .testTag("workspace_bottom_nav"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val navColors = NavigationBarItemDefaults.colors(
                    selectedIconColor = HorizonColors.accent,
                    selectedTextColor = HorizonColors.accent,
                    indicatorColor = HorizonColors.surfaceWell,
                    unselectedIconColor = HorizonColors.textSub,
                    unselectedTextColor = HorizonColors.textSub
                )
                HorizonAppTab.entries.forEach { tab ->
                    val selected = selectedTab == tab
                    NavigationBarItem(
                        selected = selected,
                        onClick = { onSelectTab(tab) },
                        icon = {
                            val icon = tabIcon(tab, selected)
                            if (tab == HorizonAppTab.CHATS && unreadChatCount > 0) {
                                BadgedBox(badge = { Badge { Text(unreadChatCount.coerceAtMost(99).toString()) } }) {
                                    Icon(icon, contentDescription = tab.label)
                                }
                            } else {
                                Icon(icon, contentDescription = tab.label)
                            }
                        },
                        label = {
                            Text(
                                text = tab.label,
                                fontSize = 12.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        colors = navColors,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag(tab.testTag)
                    )
                }
            }
        }
    }
}

@Composable
fun HorizonNavigationRail(
    selectedTab: HorizonAppTab,
    onSelectTab: (HorizonAppTab) -> Unit,
    unreadChatCount: Int = 0,
    modifier: Modifier = Modifier
) {
    Surface(
        color = HorizonColors.navChrome,
        contentColor = HorizonColors.textMain,
        modifier = modifier
            .width(HorizonDimens.NavRailWidth)
            .fillMaxHeight()
    ) {
        Row(modifier = Modifier.fillMaxHeight()) {
            NavigationRail(
                containerColor = HorizonColors.navChrome,
                contentColor = HorizonColors.textMain,
                windowInsets = WindowInsets(0, 0, 0, 0),
                modifier = Modifier
                    .fillMaxHeight()
                    .navigationBarsPadding()
                    .windowInsetsPadding(
                        WindowInsets.displayCutout.only(
                            WindowInsetsSides.Start + WindowInsetsSides.Bottom
                        )
                    )
                    .width(HorizonDimens.NavRailWidth)
                    .testTag("workspace_nav_rail")
            ) {
                val railColors = NavigationRailItemDefaults.colors(
                    selectedIconColor = HorizonColors.accent,
                    selectedTextColor = HorizonColors.accent,
                    indicatorColor = HorizonColors.surfaceWell,
                    unselectedIconColor = HorizonColors.textSub,
                    unselectedTextColor = HorizonColors.textSub
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    HorizonAppTab.entries.forEach { tab ->
                        val selected = selectedTab == tab
                        NavigationRailItem(
                            selected = selected,
                            onClick = { onSelectTab(tab) },
                            icon = {
                                val icon = tabIcon(tab, selected)
                                if (tab == HorizonAppTab.CHATS && unreadChatCount > 0) {
                                    BadgedBox(badge = { Badge { Text(unreadChatCount.coerceAtMost(99).toString()) } }) {
                                        Icon(icon, contentDescription = tab.label)
                                    }
                                } else {
                                    Icon(icon, contentDescription = tab.label)
                                }
                            },
                            label = {
                                Text(
                                    text = tab.label,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = railColors,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag(tab.testTag)
                        )
                    }
                }
            }
            VerticalDivider(
                thickness = HorizonDimens.BorderWidth,
                color = HorizonColors.borderCard
            )
        }
    }
}

internal val HorizonAppTab.testTag: String
    get() = "nav_tab_$id"

private fun tabIcon(tab: HorizonAppTab, selected: Boolean): ImageVector = when (tab) {
    HorizonAppTab.MAP -> if (selected) Icons.Filled.Map else Icons.Outlined.Map
    HorizonAppTab.CHATS -> if (selected) Icons.Rounded.ChatBubble else Icons.Rounded.ChatBubbleOutline
    HorizonAppTab.NODES -> Icons.Rounded.SettingsInputAntenna
    HorizonAppTab.NETWORK -> Icons.Rounded.Public
    HorizonAppTab.TOOLS -> if (selected) Icons.Rounded.Build else Icons.Rounded.Hub
}
