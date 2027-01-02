package us.lemesh.nodedb.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.BleConnectionStatus
import us.lemesh.nodedb.data.BleSyncUiState
import us.lemesh.nodedb.data.LiveTravelTelemetry
import us.lemesh.nodedb.data.MeshChannelConfig
import us.lemesh.nodedb.data.MeshConversationSummary
import us.lemesh.nodedb.data.MeshGeoUtils
import us.lemesh.nodedb.data.MeshMessageEntity
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.MeshtasticBleParser
import us.lemesh.nodedb.data.MeshtasticBleRepository
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.HorizonShapes
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.formatMetricAnnotatedString
import us.lemesh.nodedb.ui.theme.tnum
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

enum class CommsThreadTab {
    CHANNELS,
    DIRECT
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MeshCommsSheet(
    allNodes: List<MeshNode>,
    selfNode: MeshNode?,
    bleSyncState: BleSyncUiState,
    channels: List<MeshChannelConfig>,
    summaries: List<MeshConversationSummary>,
    observeMessages: (String) -> Flow<List<MeshMessageEntity>>,
    liveTravelTelemetry: LiveTravelTelemetry = LiveTravelTelemetry(),
    initialTab: CommsThreadTab = CommsThreadTab.CHANNELS,
    initialChannelIndex: Int = 0,
    initialDmPeerNodeNum: Long? = null,
    onActiveConversationChange: (String?) -> Unit = {},
    onClearConversation: (String) -> Unit = {},
    onSendMessage: suspend (text: String, recipientNodeNum: Long, channelIndex: Int) -> Result<Long> = { _, _, _ -> Result.success(0L) },
    onRetryMessage: suspend (MeshMessageEntity) -> Result<Long> = { Result.success(0L) },
    tapbacks: Map<Long, List<us.lemesh.nodedb.data.MessageTapback>> = emptyMap(),
    onTapback: (MeshMessageEntity, String) -> Unit = { _, _ -> },
    onDismiss: () -> Unit
) {
    val palette = LocalTacticalPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    HorizonModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.level0Backdrop,
        contentColor = palette.textPrimary,
        modifier = Modifier
            .statusBarsPadding()
            .displayCutoutPadding()
    ) {
        MeshCommsSheetContent(
            allNodes = allNodes,
            selfNode = selfNode,
            bleSyncState = bleSyncState,
            channels = channels,
            summaries = summaries,
            observeMessages = observeMessages,
            liveTravelTelemetry = liveTravelTelemetry,
            initialTab = initialTab,
            initialChannelIndex = initialChannelIndex,
            initialDmPeerNodeNum = initialDmPeerNodeNum,
            onActiveConversationChange = onActiveConversationChange,
            onClearConversation = onClearConversation,
            onSendMessage = onSendMessage,
            onRetryMessage = onRetryMessage,
            tapbacks = tapbacks,
            onTapback = onTapback,
            onDismiss = onDismiss
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MeshCommsSheetContent(
    allNodes: List<MeshNode>,
    selfNode: MeshNode?,
    bleSyncState: BleSyncUiState,
    channels: List<MeshChannelConfig>,
    summaries: List<MeshConversationSummary>,
    observeMessages: (String) -> Flow<List<MeshMessageEntity>>,
    liveTravelTelemetry: LiveTravelTelemetry = LiveTravelTelemetry(),
    initialTab: CommsThreadTab = CommsThreadTab.CHANNELS,
    initialChannelIndex: Int = 0,
    initialDmPeerNodeNum: Long? = null,
    onActiveConversationChange: (String?) -> Unit = {},
    onClearConversation: (String) -> Unit = {},
    onSendMessage: suspend (text: String, recipientNodeNum: Long, channelIndex: Int) -> Result<Long> = { _, _, _ -> Result.success(0L) },
    onRetryMessage: suspend (MeshMessageEntity) -> Result<Long> = { Result.success(0L) },
    tapbacks: Map<Long, List<us.lemesh.nodedb.data.MessageTapback>> = emptyMap(),
    onTapback: (MeshMessageEntity, String) -> Unit = { _, _ -> },
    onDismiss: () -> Unit,
    embedded: Boolean = false,
    useTwoPane: Boolean = false,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var hasNotifPermission by remember {
        mutableStateOf(MeshtasticBleRepository.hasNotificationPermission(context))
    }
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted || MeshtasticBleRepository.hasNotificationPermission(context)
    }

    var selectedTab by rememberSaveableEnum("commsSelectedTab", initialTab)
    var selectedChannelIndex by rememberSaveableInt("commsSelectedChannel", initialChannelIndex.coerceIn(0, 7))
    val dmSummaries = remember(summaries) { summaries.filter { it.isDm } }
    var selectedDmPeerNodeNum by rememberSaveableNullableLong(
        "commsSelectedDmPeer",
        initialDmPeerNodeNum ?: dmSummaries.firstOrNull()?.peerNodeNum
    )
    LaunchedEffect(initialTab, initialChannelIndex, initialDmPeerNodeNum) {
        selectedTab = initialTab
        selectedChannelIndex = initialChannelIndex.coerceIn(0, 7)
        if (initialDmPeerNodeNum != null) {
            selectedDmPeerNodeNum = initialDmPeerNodeNum
        }
    }
    LaunchedEffect(dmSummaries) {
        if (selectedDmPeerNodeNum == null && dmSummaries.isNotEmpty()) {
            selectedDmPeerNodeNum = dmSummaries.first().peerNodeNum
        }
    }

    var draftText by rememberSaveableString("commsDraftText", "")
    var includeGpsSuffix by rememberSaveableBoolean("commsIncludeGpsSuffix", false)
    var showNewDmPicker by remember { mutableStateOf(false) }
    var sendErrorText by remember { mutableStateOf<String?>(null) }

    val availableChannels = remember(channels) {
        channels.filter { !it.isDisabled }.ifEmpty { listOf(MeshChannelConfig.DEFAULT_PRIMARY) }
    }
    LaunchedEffect(availableChannels) {
        if (availableChannels.none { it.index == selectedChannelIndex }) {
            selectedChannelIndex = availableChannels.first().index
        }
    }

    val activeConversationKey: String? = when (selectedTab) {
        CommsThreadTab.CHANNELS -> MeshMessageEntity.channelConversationKey(selectedChannelIndex)
        CommsThreadTab.DIRECT -> selectedDmPeerNodeNum?.let { MeshMessageEntity.dmConversationKey(it) }
    }

    DisposableEffect(activeConversationKey) {
        onActiveConversationChange(activeConversationKey)
        onDispose {
            onActiveConversationChange(null)
        }
    }

    val messagesFlow = remember(activeConversationKey) {
        if (activeConversationKey != null) observeMessages(activeConversationKey) else flowOf(emptyList())
    }
    val messages by messagesFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val isBleConnected = bleSyncState.status == BleConnectionStatus.CONNECTED
    val gpsSuffix = remember(includeGpsSuffix, liveTravelTelemetry, selfNode) {
        if (!includeGpsSuffix) null else formatCommsGpsAslSuffix(liveTravelTelemetry, selfNode)
    }
    val effectivePayload = remember(draftText, gpsSuffix) {
        buildEffectiveCommsPayload(draftText, gpsSuffix)
    }
    val utf8Bytes = remember(effectivePayload) {
        MeshMessageEntity.utf8ByteCount(effectivePayload)
    }
    val hasValidTarget = when (selectedTab) {
        CommsThreadTab.CHANNELS -> true
        CommsThreadTab.DIRECT -> (selectedDmPeerNodeNum ?: 0L) > 0L
    }
    val canSend = isBleConnected &&
        hasValidTarget &&
        effectivePayload.isNotBlank() &&
        utf8Bytes <= MeshMessageEntity.MAX_UTF8_BYTES

    val radioBadgeLabel = if (isBleConnected) {
        val tag = bleSyncState.connectedShortName?.takeIf { it.isNotBlank() }
            ?: bleSyncState.connectedDeviceName?.take(8)?.takeIf { it.isNotBlank() }
            ?: "Radio"
        "BLE: $tag"
    } else {
        stringResource(R.string.live_sync_status_offline)
    }

    val nodeLookup = remember(allNodes, selfNode) {
        buildMap {
            selfNode?.num?.let { put(it, selfNode) }
            allNodes.forEach { node ->
                val resolved = node.num ?: node.id.removePrefix("!").toLongOrNull(16)
                if (resolved != null && resolved > 0L) put(resolved, node)
            }
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (embedded) Modifier.fillMaxHeight() else Modifier.fillMaxHeight(0.92f))
            .background(palette.level0Backdrop)
            .then(if (embedded) Modifier else Modifier.navigationBarsPadding())
            .testTag("mesh_comms_sheet")
    ) {
    if (useTwoPane) {
        LazyColumn(
            modifier = Modifier
                .width(300.dp)
                .fillMaxHeight()
                .testTag("comms_conversation_list"),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(availableChannels, key = { "channel_${it.index}" }) { ch ->
                Text(
                    text = "#${ch.index} ${ch.name}",
                    color = if (selectedTab == CommsThreadTab.CHANNELS && ch.index == selectedChannelIndex) HorizonColors.snrStrong else palette.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable {
                            selectedTab = CommsThreadTab.CHANNELS
                            selectedChannelIndex = ch.index
                        }
                        .padding(10.dp)
                        .testTag("comms_channel_row_${ch.index}")
                )
            }
            items(dmSummaries, key = { "dm_${it.conversationKey}" }) { summary ->
                val peer = summary.peerNodeNum
                Text(
                    text = summary.peerNodeNum?.let { "DM ${it.toString(16)}" } ?: "Direct message",
                    color = if (selectedTab == CommsThreadTab.DIRECT && peer == selectedDmPeerNodeNum) HorizonColors.snrMarginal else palette.textPrimary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable {
                            selectedTab = CommsThreadTab.DIRECT
                            if (peer != null) selectedDmPeerNodeNum = peer
                        }
                        .padding(10.dp)
                        .testTag("comms_dm_row_${summary.conversationKey}")
                )
            }
        }
    }
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
    ) {
        Surface(
            color = palette.level3FloatingHud,
            contentColor = palette.textPrimary,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 6.dp, top = 2.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Forum,
                        contentDescription = null,
                        tint = HorizonColors.snrStrong,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.comms_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = radioBadgeLabel,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = if (isBleConnected) HorizonColors.snrStrong else HorizonColors.snrMarginal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (activeConversationKey != null && messages.isNotEmpty()) {
                        TextButton(
                            onClick = { onClearConversation(activeConversationKey) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("comms_clear_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = null,
                                tint = palette.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.comms_clear_thread),
                                color = palette.textSecondary,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                    if (!embedded) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("comms_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close Mesh Comms",
                                tint = palette.textSecondary
                            )
                        }
                    }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
                    Surface(
                        color = HorizonColors.snrMarginal.copy(alpha = 0.14f),
                        shape = HorizonShapes.ControlShape,
                        border = BorderStroke(1.dp, HorizonColors.snrMarginal.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .testTag("comms_notif_permission_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = HorizonColors.snrMarginal,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.comms_notif_permission_banner_title),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.textPrimary
                                )
                                Text(
                                    text = stringResource(R.string.comms_notif_permission_banner_sub),
                                    fontSize = 12.sp,
                                    color = palette.textSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                },
                                shape = HorizonShapes.ControlShape,
                                border = BorderStroke(1.dp, HorizonColors.snrMarginal),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = HorizonColors.snrMarginal),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("comms_notif_permission_enable_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.comms_notif_permission_enable),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Segmented Channels / Direct control
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 2.dp)
                ) {
                    SegmentedButton(
                        selected = selectedTab == CommsThreadTab.CHANNELS,
                        onClick = { selectedTab = CommsThreadTab.CHANNELS },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = HorizonColors.snrStrong.copy(alpha = 0.2f),
                            activeContentColor = HorizonColors.snrStrong,
                            activeBorderColor = HorizonColors.snrStrong,
                            inactiveContainerColor = palette.level2MetricWell,
                            inactiveContentColor = palette.textSecondary,
                            inactiveBorderColor = palette.wellBorder
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("comms_tab_channels")
                    ) {
                        Text(
                            text = stringResource(R.string.comms_tab_channels),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                    SegmentedButton(
                        selected = selectedTab == CommsThreadTab.DIRECT,
                        onClick = { selectedTab = CommsThreadTab.DIRECT },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = HorizonColors.snrMarginal.copy(alpha = 0.2f),
                            activeContentColor = HorizonColors.snrMarginal,
                            activeBorderColor = HorizonColors.snrMarginal,
                            inactiveContainerColor = palette.level2MetricWell,
                            inactiveContentColor = palette.textSecondary,
                            inactiveBorderColor = palette.wellBorder
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("comms_tab_direct")
                    ) {
                        val dmUnread = dmSummaries.sumOf { it.unreadCount }
                        Text(
                            text = if (dmUnread > 0) "${stringResource(R.string.comms_tab_direct)} ($dmUnread)" else stringResource(R.string.comms_tab_direct),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }

                // Thread selector strip
                if (!useTwoPane) when (selectedTab) {
                    CommsThreadTab.CHANNELS -> {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(availableChannels, key = { it.index }) { ch ->
                                val isSelected = ch.index == selectedChannelIndex
                                val unread = summaries.firstOrNull {
                                    it.conversationKey == MeshMessageEntity.channelConversationKey(ch.index)
                                }?.unreadCount ?: 0
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { selectedChannelIndex = ch.index },
                                    label = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "#${ch.index} ${ch.name}",
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 12.sp,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                            )
                                            if (unread > 0) {
                                                UnreadCountPill(count = unread, color = HorizonColors.snrStrong)
                                            }
                                        }
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = HorizonColors.snrStrong.copy(alpha = 0.18f),
                                        selectedLabelColor = HorizonColors.snrStrong,
                                        containerColor = palette.level2MetricWell,
                                        labelColor = palette.textSecondary
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = isSelected,
                                        borderColor = palette.wellBorder,
                                        selectedBorderColor = HorizonColors.snrStrong
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("comms_channel_chip_${ch.index}")
                                )
                            }
                        }
                    }

            CommsThreadTab.DIRECT -> {
                val peerIds = remember(dmSummaries, selectedDmPeerNodeNum) {
                    buildList {
                        selectedDmPeerNodeNum?.let { add(it) }
                        dmSummaries.mapNotNull { it.peerNodeNum }.forEach { peer ->
                            if (!contains(peer)) add(peer)
                        }
                    }
                }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item(key = "new_dm_btn") {
                        OutlinedButton(
                            onClick = { showNewDmPicker = true },
                            shape = HorizonShapes.ControlShape,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            border = BorderStroke(1.dp, HorizonColors.snrMarginal.copy(alpha = 0.7f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = HorizonColors.snrMarginal.copy(alpha = 0.12f),
                                contentColor = HorizonColors.snrMarginal
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("comms_new_dm_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AddComment,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = stringResource(R.string.comms_new_dm),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    items(peerIds, key = { it }) { peerNum ->
                        val peerNode = nodeLookup[peerNum]
                        val summary = dmSummaries.firstOrNull { it.peerNodeNum == peerNum }
                        val isSelected = selectedDmPeerNodeNum == peerNum
                        val label = peerNode?.displayShortName?.takeIf { it.isNotBlank() }
                            ?: MeshtasticBleParser.formatNodeId(peerNum)
                        val heardLabel = peerNode?.lastHeard?.takeIf { it > 0L }?.let {
                            " • ${MeshGeoUtils.formatRelativeTime(it)}"
                        }.orEmpty()
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedDmPeerNodeNum = peerNum },
                            label = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "$label$heardLabel",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 12.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                    val unread = summary?.unreadCount ?: 0
                                    if (unread > 0) {
                                        UnreadCountPill(count = unread, color = HorizonColors.snrMarginal)
                                    }
                                }
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = HorizonColors.snrMarginal.copy(alpha = 0.18f),
                                selectedLabelColor = HorizonColors.snrMarginal,
                                containerColor = palette.level2MetricWell,
                                labelColor = palette.textSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = palette.wellBorder,
                                selectedBorderColor = HorizonColors.snrMarginal
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("comms_dm_chip_${peerNum.toString(16)}")
                        )
                    }
                }
            }
        }
            }
        }

        HorizontalDivider(color = palette.hudBorder)

        // Message list
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (selectedTab == CommsThreadTab.DIRECT && selectedDmPeerNodeNum == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp)
                        .align(Alignment.Center),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.comms_select_dm_peer),
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )
                }
            } else if (messages.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp)
                        .align(Alignment.Center),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(
                            if (selectedTab == CommsThreadTab.CHANNELS) R.string.comms_empty_channel else R.string.comms_empty_dm
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("comms_message_list")
                ) {
                    items(messages, key = { "${it.id}_${it.packetId}" }) { msg ->
                        val senderNode = nodeLookup[msg.senderNodeNum]
                        val senderLabel = when {
                            msg.isOutgoing -> selfNode?.displayShortName ?: "ME"
                            senderNode != null -> "${senderNode.displayShortName} (${senderNode.displayLongName})"
                            else -> MeshtasticBleParser.formatNodeId(msg.senderNodeNum)
                        }
                        CommsMessageBubble(
                            message = msg,
                            senderLabel = senderLabel,
                            isBleConnected = isBleConnected,
                            tapbacks = tapbacks[msg.packetId].orEmpty(),
                            onTapback = { emoji -> onTapback(msg, emoji) },
                            onRetry = {
                                coroutineScope.launch {
                                    onRetryMessage(msg).onFailure { err ->
                                        sendErrorText = err.message
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = palette.hudBorder)

        // Level 3 Floating Composer & Quick-Ping Bar
        Surface(
            color = palette.level3FloatingHud,
            contentColor = palette.textPrimary,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Field-Test Quick-Pings + +GPS/ASL strip
                val quickPings = listOf(
                    stringResource(R.string.comms_quick_ping_site_check),
                    stringResource(R.string.comms_quick_ping_antenna_swap),
                    stringResource(R.string.comms_quick_ping_signal_report)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = includeGpsSuffix,
                        onClick = { includeGpsSuffix = !includeGpsSuffix },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.LocationOn,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                        },
                        label = {
                            Text(
                                text = stringResource(R.string.comms_gps_toggle),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = HorizonColors.accent.copy(alpha = 0.2f),
                            selectedLabelColor = HorizonColors.accent,
                            selectedLeadingIconColor = HorizonColors.accent,
                            containerColor = palette.level2MetricWell,
                            labelColor = palette.textSecondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = includeGpsSuffix,
                            borderColor = palette.wellBorder,
                            selectedBorderColor = HorizonColors.accent
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("comms_gps_toggle")
                    )
                    quickPings.forEachIndexed { idx, prompt ->
                        Surface(
                            onClick = {
                                draftText = MeshMessageEntity.trimToUtf8Limit(prompt)
                                sendErrorText = null
                            },
                            shape = HorizonShapes.ControlShape,
                            color = palette.level2MetricWell,
                            border = BorderStroke(1.dp, palette.wellBorder),
                            modifier = Modifier
                                .heightIn(min = 36.dp)
                                .testTag("comms_quick_ping_$idx")
                        ) {
                            Text(
                                text = prompt,
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.textPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                    }
                }

                if (gpsSuffix != null) {
                    Text(
                        text = formatMetricAnnotatedString(
                            text = "GPS tag appended: $gpsSuffix",
                            unitColor = palette.textUnitSuffix
                        ),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        color = palette.cyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
                    )
                }

                if (!isBleConnected) {
                    Text(
                        text = stringResource(R.string.comms_ble_offline_hint),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        color = HorizonColors.snrMarginal,
                        modifier = Modifier
                            .padding(horizontal = 14.dp, vertical = 2.dp)
                            .testTag("comms_offline_notice")
                    )
                }

                sendErrorText?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.labelSmall,
                        color = HorizonColors.snrWeak,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
                    )
                }

                // Composer Row
                val byteCounterColor = when {
                    utf8Bytes >= MeshMessageEntity.MAX_UTF8_BYTES -> HorizonColors.snrWeak
                    utf8Bytes > 200 -> HorizonColors.snrMarginal
                    else -> palette.textSecondary
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        OutlinedTextField(
                            value = draftText,
                            onValueChange = { incoming ->
                                draftText = MeshMessageEntity.trimToUtf8Limit(incoming)
                                sendErrorText = null
                            },
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.comms_message_placeholder),
                                    color = palette.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            maxLines = 3,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.textPrimary),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = palette.level0Backdrop,
                                unfocusedContainerColor = palette.level0Backdrop,
                                focusedBorderColor = HorizonColors.snrStrong,
                                unfocusedBorderColor = palette.wellBorder
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("comms_message_input")
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 3.dp, end = 4.dp),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Text(
                                text = "$utf8Bytes / ${MeshMessageEntity.MAX_UTF8_BYTES} B",
                                style = MaterialTheme.typography.labelSmall.tnum(),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = if (utf8Bytes > 200) FontWeight.Bold else FontWeight.Medium,
                                color = byteCounterColor,
                                modifier = Modifier.testTag("comms_byte_counter")
                            )
                        }
                    }

                    Button(
                        onClick = {
                            val recipient = when (selectedTab) {
                                CommsThreadTab.CHANNELS -> MeshMessageEntity.BROADCAST_NODE_NUM
                                CommsThreadTab.DIRECT -> selectedDmPeerNodeNum ?: return@Button
                            }
                            val channel = when (selectedTab) {
                                CommsThreadTab.CHANNELS -> selectedChannelIndex
                                CommsThreadTab.DIRECT -> 0
                            }
                            val payloadToSend = effectivePayload
                            coroutineScope.launch {
                                onSendMessage(payloadToSend, recipient, channel)
                                    .onSuccess {
                                        draftText = ""
                                        sendErrorText = null
                                    }
                                    .onFailure { err ->
                                        sendErrorText = err.message ?: "Failed to send"
                                    }
                            }
                        },
                        enabled = canSend,
                        shape = HorizonShapes.ControlShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HorizonColors.snrStrong,
                            contentColor = HorizonColors.onAccent,
                            disabledContainerColor = palette.level2MetricWell,
                            disabledContentColor = palette.textMuted
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("comms_send_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = stringResource(R.string.comms_send),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }

    if (showNewDmPicker) {
        DmRecipientPickerDialog(
            allNodes = allNodes,
            selfNodeNum = bleSyncState.myNodeNum ?: selfNode?.num,
            onSelectPeer = { peerNum ->
                selectedDmPeerNodeNum = peerNum
                selectedTab = CommsThreadTab.DIRECT
                showNewDmPicker = false
            },
            onDismiss = { showNewDmPicker = false }
        )
    }
    }
}

@Composable
private fun CommsMessageBubble(
    message: MeshMessageEntity,
    senderLabel: String,
    isBleConnected: Boolean,
    tapbacks: List<us.lemesh.nodedb.data.MessageTapback> = emptyList(),
    onTapback: (String) -> Unit = {},
    onRetry: () -> Unit
) {
    val palette = LocalTacticalPalette.current
    val isFailed = message.deliveryStatus == MeshMessageEntity.STATUS_FAILED
    val bubbleColor = when {
        isFailed -> HorizonColors.snrWeak.copy(alpha = 0.16f)
        message.isOutgoing -> palette.chatOutgoingContainer
        else -> palette.chatIncomingContainer
    }
    val borderColor = when {
        isFailed -> HorizonColors.snrWeak.copy(alpha = 0.8f)
        message.isOutgoing -> palette.chatOutgoingBorder
        else -> palette.chatIncomingBorder
    }
    val timeFormatted = remember(message.timestampMs) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(message.timestampMs))
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.isOutgoing) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            color = bubbleColor,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(palette.cardBorderWidth, borderColor),
            modifier = Modifier
                .widthIn(max = 310.dp)
                .testTag("comms_message_bubble_${message.packetId}")
        ) {
            Box(
                modifier = if (!message.isOutgoing) {
                    Modifier
                        .drawWithContent {
                            drawContent()
                            val barPx = 3.dp.toPx()
                            drawRect(
                                color = palette.cyan,
                                topLeft = Offset.Zero,
                                size = Size(width = barPx, height = size.height)
                            )
                        }
                        .padding(start = 3.dp)
                } else {
                    Modifier
                }
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = senderLabel,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (message.isOutgoing) HorizonColors.snrStrong else palette.cyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Text(
                            text = timeFormatted,
                            style = MaterialTheme.typography.labelSmall.tnum(),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = palette.textMuted
                        )
                    }

                    Text(
                        text = message.body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textPrimary
                    )

                    if (!message.isOutgoing) {
                        val rfParts = buildList {
                            message.hopsUsed?.let { hops ->
                                add("$hops hop${if (hops == 1) "" else "s"}")
                            }
                            if (message.rxSnr != null && message.rxRssi != null) {
                                add(String.format(Locale.US, "%+.1f dB / %d dBm", message.rxSnr, message.rxRssi))
                            } else if (message.rxSnr != null) {
                                add(String.format(Locale.US, "%+.1f dB", message.rxSnr))
                            }
                        }
                        if (rfParts.isNotEmpty()) {
                            Surface(
                                color = palette.chatReceiptPillBg,
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, palette.wellBorder.copy(alpha = 0.65f))
                            ) {
                                Text(
                                    text = formatMetricAnnotatedString(
                                        text = rfParts.joinToString(" • "),
                                        unitColor = palette.textUnitSuffix
                                    ),
                                    style = MaterialTheme.typography.labelSmall.tnum(),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    color = palette.textSecondary,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }
                    } else {
                        val (statusIcon, statusColor, statusLabel) = when (message.deliveryStatus) {
                            MeshMessageEntity.STATUS_ACKED -> {
                                val detail = buildString {
                                    append("ACK")
                                    message.hopsUsed?.let { append(" (${it}h)") }
                                    message.rxSnr?.let { append(String.format(Locale.US, " %+.1f dB", it)) }
                                }
                                Triple(Icons.Rounded.DoneAll, HorizonColors.snrStrong, detail)
                            }
                            MeshMessageEntity.STATUS_RELAYED -> {
                                val detail = buildString {
                                    append(stringResource(R.string.comms_status_relayed))
                                    message.rxSnr?.let { append(String.format(Locale.US, " %+.1f dB", it)) }
                                }
                                Triple(Icons.Rounded.Check, HorizonColors.snrStrong, detail)
                            }
                            MeshMessageEntity.STATUS_FAILED -> {
                                val reason = message.routingError?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                                Triple(Icons.Rounded.ErrorOutline, HorizonColors.snrWeak, "${stringResource(R.string.comms_status_failed)}$reason")
                            }
                            else -> Triple(Icons.Rounded.Schedule, HorizonColors.accent, stringResource(R.string.comms_status_sending))
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                color = palette.chatReceiptPillBg,
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = statusIcon,
                                        contentDescription = null,
                                        tint = statusColor,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = formatMetricAnnotatedString(
                                            text = statusLabel,
                                            unitColor = palette.textUnitSuffix
                                        ),
                                        style = MaterialTheme.typography.labelSmall.tnum(),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = statusColor
                                    )
                                }
                            }
                            if (tapbacks.isNotEmpty()) {
                                Text(
                                    text = tapbacks.joinToString(" ") { it.emoji },
                                    modifier = Modifier.testTag("comms_tapbacks_${message.packetId}")
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                listOf("👍", "❤️", "😂").forEach { emoji ->
                                    TextButton(onClick = { onTapback(emoji) }) { Text(emoji) }
                                }
                            }
                            if (isFailed) {
                                OutlinedButton(
                                    onClick = onRetry,
                                    enabled = isBleConnected,
                                    shape = HorizonShapes.ControlShape,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    border = BorderStroke(1.dp, HorizonColors.snrMarginal.copy(alpha = 0.75f)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = HorizonColors.snrMarginal),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("comms_retry_${message.packetId}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(R.string.comms_retry),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UnreadCountPill(
    count: Int,
    color: Color
) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(color)
            .padding(horizontal = 5.dp, vertical = 1.dp)
    ) {
        Text(
            text = if (count > 99) "99+" else count.toString(),
            style = MaterialTheme.typography.labelSmall.tnum(),
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = HorizonColors.onAccent
        )
    }
}

@Composable
private fun DmRecipientPickerDialog(
    allNodes: List<MeshNode>,
    selfNodeNum: Long?,
    onSelectPeer: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalTacticalPalette.current
    val candidates = remember(allNodes, selfNodeNum) {
        allNodes.mapNotNull { node ->
            val resolved = node.num ?: node.id.removePrefix("!").toLongOrNull(16)
            if (resolved != null && resolved > 0L && resolved != selfNodeNum && !node.isSelf) {
                resolved to node
            } else {
                null
            }
        }.sortedWith(compareByDescending<Pair<Long, MeshNode>> { it.second.isFavorite }.thenByDescending { it.second.lastHeard ?: 0L })
    }
    val favorites = remember(candidates) { candidates.filter { it.second.isFavorite } }
    val others = remember(candidates) { candidates.filterNot { it.second.isFavorite } }

    HorizonAlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.level3FloatingHud,
        titleContentColor = palette.textPrimary,
        textContentColor = palette.textSecondary,
        title = {
            Text(
                text = stringResource(R.string.comms_picker_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            if (candidates.isEmpty()) {
                Text(
                    text = "No peer nodes available yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (favorites.isNotEmpty()) {
                        item(key = "hdr_fav") {
                            Text(
                                text = stringResource(R.string.comms_picker_favorites),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = HorizonColors.snrMarginal,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        }
                        items(favorites, key = { "fav_${it.first}" }) { (num, node) ->
                            DmRecipientRow(nodeNum = num, node = node, onClick = { onSelectPeer(num) })
                        }
                    }
                    if (others.isNotEmpty()) {
                        item(key = "hdr_recent") {
                            Text(
                                text = stringResource(R.string.comms_picker_recent),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.textSecondary,
                                modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
                            )
                        }
                        items(others, key = { "rec_${it.first}" }) { (num, node) ->
                            DmRecipientRow(nodeNum = num, node = node, onClick = { onSelectPeer(num) })
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text(stringResource(R.string.action_cancel), color = palette.textSecondary)
            }
        }
    )
}

@Composable
private fun DmRecipientRow(
    nodeNum: Long,
    node: MeshNode,
    onClick: () -> Unit
) {
    val palette = LocalTacticalPalette.current
    Surface(
        color = palette.level2MetricWell,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, palette.wellBorder),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .testTag("comms_dm_picker_${nodeNum.toString(16)}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (node.isFavorite) {
                Icon(
                    imageVector = Icons.Rounded.Star,
                    contentDescription = null,
                    tint = HorizonColors.snrMarginal,
                    modifier = Modifier.size(16.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${node.displayShortName} • ${node.displayLongName}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${MeshtasticBleParser.formatNodeId(nodeNum)} • ${MeshGeoUtils.formatRelativeTime(node.lastHeard)}",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    color = palette.textSecondary,
                    maxLines = 1
                )
            }
        }
    }
}

internal fun formatCommsGpsAslSuffix(
    liveTravelTelemetry: LiveTravelTelemetry,
    selfNode: MeshNode?
): String? {
    val lat: Double?
    val lon: Double?
    val alt: Int?
    if (liveTravelTelemetry.hasValidPosition &&
        liveTravelTelemetry.latitude != null &&
        liveTravelTelemetry.longitude != null
    ) {
        lat = liveTravelTelemetry.latitude
        lon = liveTravelTelemetry.longitude
        alt = liveTravelTelemetry.altitudeMeters?.takeIf { it.isFinite() }?.roundToInt()
    } else if (selfNode?.hasValidGps == true) {
        lat = selfNode.latitude
        lon = selfNode.longitude
        alt = selfNode.altitude
    } else {
        lat = null
        lon = null
        alt = null
    }
    if (lat == null || lon == null) return null
    val altPart = alt?.let { " • ${it}m ASL" }.orEmpty()
    return String.format(Locale.US, "[%.4f, %.4f%s]", lat, lon, altPart)
}

internal fun buildEffectiveCommsPayload(
    draftText: String,
    gpsSuffix: String?
): String {
    val base = draftText.trimEnd()
    if (gpsSuffix.isNullOrBlank()) return base
    return if (base.isEmpty()) gpsSuffix else "$base $gpsSuffix"
}
