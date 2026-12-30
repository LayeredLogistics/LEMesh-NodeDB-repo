package us.lemesh.nodedb.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.ImageDecoder
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import org.meshtastic.proto.Config
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.DecodedChannelSetUrl
import us.lemesh.nodedb.data.HardwarePowerDefaults
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.MeshtasticChannelUrlCodec
import us.lemesh.nodedb.data.ProfileDiffItem
import us.lemesh.nodedb.data.RadioProfileEntity
import us.lemesh.nodedb.data.RadioProfileSnapshot
import us.lemesh.nodedb.data.RemoteAdminAuthMode
import us.lemesh.nodedb.data.RemoteAdminUiState
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.HorizonShapes
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun RemoteAdminSheet(
    initialTabIndex: Int = 0,
    targetNode: MeshNode? = null,
    remoteAdminState: RemoteAdminUiState,
    localProfileSnapshot: RadioProfileSnapshot,
    savedProfiles: List<RadioProfileEntity>,
    isBleConnected: Boolean,
    computeProfileDiff: (RadioProfileEntity) -> List<ProfileDiffItem>,
    onUpdateRemoteDraft: (
        role: Config.DeviceConfig.Role?,
        hopLimit: Int?,
        txPowerDbm: Int?,
        deviceIntervalSec: Int?,
        envIntervalSec: Int?
    ) -> Unit,
    onApplyRemoteConfig: (String?) -> Unit,
    onRebootRemoteNode: (String?) -> Unit,
    onRefreshRemoteAdmin: (() -> Unit)? = null,
    onSetRemoteOwner: ((String, String) -> Unit)? = null,
    onRequestRemotePosition: (() -> Unit)? = null,
    onRequestRemoteTraceroute: (() -> Unit)? = null,
    onSaveProfile: (String) -> Unit,
    onDeleteProfile: (Long) -> Unit,
    onCloneProfile: (RadioProfileEntity, Boolean) -> Unit,
    onImportChannelUrl: (DecodedChannelSetUrl, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val palette = LocalTacticalPalette.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by rememberSaveable(initialTabIndex) { mutableIntStateOf(initialTabIndex.coerceIn(0, 1)) }
    var showRebootConfirm by remember { mutableStateOf(false) }

    var profileNameInput by rememberSaveable { mutableStateOf("Field Profile") }
    var urlInput by rememberSaveable { mutableStateOf("") }
    var importFeedback by remember { mutableStateOf<String?>(null) }

    var pendingCloneTarget by remember { mutableStateOf<Pair<RadioProfileEntity, List<ProfileDiffItem>>?>(null) }
    var pendingUrlTarget by remember { mutableStateOf<Pair<DecodedChannelSetUrl, List<ProfileDiffItem>>?>(null) }
    var showLiveScanner by remember { mutableStateOf(false) }
    var draggingSliders by remember { mutableStateOf(emptySet<String>()) }

    val handleDecodedUrlString: (String) -> Unit = { rawUrl ->
        urlInput = rawUrl
        MeshtasticChannelUrlCodec.decodeUrl(rawUrl)
            .onSuccess { decoded ->
                val tempEntity = RadioProfileEntity(
                    name = "URL Import",
                    createdAtMs = System.currentTimeMillis(),
                    role = localProfileSnapshot.deviceConfig?.role?.name,
                    modemPreset = decoded.loraConfig?.let {
                        if (it.use_preset) it.modem_preset.name else "Custom"
                    },
                    hopLimit = decoded.loraConfig?.hop_limit,
                    txPowerDbm = decoded.loraConfig?.tx_power,
                    region = decoded.loraConfig?.region?.name,
                    channelsJson = RadioProfileEntity.encodeChannelsJson(decoded.channels),
                    meshtasticUrl = decoded.canonicalUrl
                )
                pendingUrlTarget = decoded to computeProfileDiff(tempEntity)
                importFeedback = null
            }
            .onFailure { err ->
                importFeedback = err.message ?: "Invalid Meshtastic Channel URL"
            }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, _, _ ->
                    decoder.isMutableRequired = true
                }
            } else {
                @Suppress("DEPRECATION")
                MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
            }
            MeshtasticChannelUrlCodec.decodeQrBitmap(bitmap)
                .onSuccess(handleDecodedUrlString)
                .onFailure { importFeedback = "No valid QR found in selected image." }
        }.onFailure {
            importFeedback = "Failed to decode selected image."
        }
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            showLiveScanner = true
        } else {
            importFeedback = "Camera permission is required for live QR scanning (or use Scan QR Photo)."
        }
    }

    val currentShareUrl = remember(localProfileSnapshot) {
        MeshtasticChannelUrlCodec.encodeUrl(
            channels = localProfileSnapshot.channels,
            loraConfig = localProfileSnapshot.loraConfig
        )
    }
    val currentQrBitmap = remember(currentShareUrl) {
        runCatching { MeshtasticChannelUrlCodec.generateQrBitmap(currentShareUrl, 420) }.getOrNull()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.level0Backdrop,
        contentColor = palette.textPrimary,
        modifier = Modifier
            .statusBarsPadding()
            .displayCutoutPadding()
            .testTag("remote_admin_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AdminPanelSettings,
                        contentDescription = null,
                        tint = HorizonColors.accent
                    )
                    Text(
                        text = stringResource(R.string.admin_sheet_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = palette.textSecondary)
                }
            }

            PrimaryTabRow(
                selectedTabIndex = selectedTab,
                containerColor = palette.level1CardSurface,
                contentColor = HorizonColors.accent
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text(stringResource(R.string.admin_tab_remote), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("admin_tab_remote")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text(stringResource(R.string.admin_tab_profiles), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("admin_tab_profiles")
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState(), enabled = draggingSliders.isEmpty()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (selectedTab == 0) {
                    val authBadgeColor = when (remoteAdminState.authMode) {
                        RemoteAdminAuthMode.LOCAL -> HorizonColors.snrStrong
                        RemoteAdminAuthMode.PKI_DM -> HorizonColors.snrStrong
                        RemoteAdminAuthMode.ADMIN_CHANNEL -> HorizonColors.accent
                        RemoteAdminAuthMode.UNAVAILABLE -> HorizonColors.snrWeak
                    }
                    val authBadgeLabel = when (remoteAdminState.authMode) {
                        RemoteAdminAuthMode.LOCAL -> "Local radio"
                        RemoteAdminAuthMode.PKI_DM -> "PKI DM"
                        RemoteAdminAuthMode.ADMIN_CHANNEL -> "'admin' Channel #${remoteAdminState.adminChannelIndex ?: 0}"
                        RemoteAdminAuthMode.UNAVAILABLE -> "Unavailable"
                    }

                    Surface(
                        color = palette.level1CardSurface,
                        shape = HorizonShapes.CardShape,
                        border = BorderStroke(palette.cardBorderWidth, palette.cardBorder)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = remoteAdminState.targetNodeName.ifBlank { targetNode?.displayLongName ?: "No Target Selected" },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Surface(
                                    color = authBadgeColor.copy(alpha = 0.16f),
                                    shape = HorizonShapes.ControlShape,
                                    border = BorderStroke(1.dp, authBadgeColor.copy(alpha = 0.45f))
                                ) {
                                    Text(
                                        text = authBadgeLabel,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = authBadgeColor,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = listOfNotNull(
                                    remoteAdminState.firmwareVersion?.let { "FW $it" },
                                    remoteAdminState.hwModel,
                                    remoteAdminState.hasPkc?.let { if (it) "PKC Ready" else "No PKC" }
                                ).joinToString(" • ").ifBlank { "Awaiting node metadata" },
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                color = palette.textSecondary
                            )
                            if (remoteAdminState.isFetching) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                    Text(
                                        text = remoteAdminState.statusMessage ?: "Reading config…",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = HorizonColors.accent
                                    )
                                }
                            } else {
                                remoteAdminState.statusMessage?.let { msg ->
                                    Text(text = msg, style = MaterialTheme.typography.labelSmall, color = HorizonColors.snrStrong)
                                }
                            }
                            remoteAdminState.errorMessage?.let { err ->
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HorizonColors.snrWeak,
                                    modifier = Modifier.testTag("admin_error_message")
                                )
                            }
                            if (remoteAdminState.sessionReady) {
                                Text(
                                    text = "Admin session ready",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HorizonColors.snrStrong,
                                    modifier = Modifier.testTag("admin_session_ready")
                                )
                            }
                        }
                    }

                    var ownerLong by rememberSaveable(remoteAdminState.targetNodeNum) {
                        mutableStateOf(remoteAdminState.ownerLongName)
                    }
                    var ownerShort by rememberSaveable(remoteAdminState.targetNodeNum) {
                        mutableStateOf(remoteAdminState.ownerShortName)
                    }
                    OutlinedTextField(
                        value = ownerLong,
                        onValueChange = { ownerLong = it.take(39) },
                        label = { Text("Owner long name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_owner_long_name")
                    )
                    OutlinedTextField(
                        value = ownerShort,
                        onValueChange = { ownerShort = it.take(4) },
                        label = { Text("Short name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_owner_short_name")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onRefreshRemoteAdmin?.invoke() },
                            enabled = isBleConnected && remoteAdminState.targetNodeNum != null && !remoteAdminState.isFetching,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_refresh_button")
                        ) { Text("Refresh") }
                        OutlinedButton(
                            onClick = { onSetRemoteOwner?.invoke(ownerLong, ownerShort) },
                            enabled = isBleConnected && onSetRemoteOwner != null && ownerLong.isNotBlank(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_set_owner_button")
                        ) { Text("Set Owner") }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onRequestRemoteTraceroute?.invoke() },
                            enabled = isBleConnected && onRequestRemoteTraceroute != null,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_traceroute_button")
                        ) { Text("Traceroute") }
                        OutlinedButton(
                            onClick = { onRequestRemotePosition?.invoke() },
                            enabled = isBleConnected && onRequestRemotePosition != null,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_position_button")
                        ) { Text("Request Position") }
                    }

                    Text("Device Role", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            Config.DeviceConfig.Role.CLIENT,
                            Config.DeviceConfig.Role.CLIENT_MUTE,
                            Config.DeviceConfig.Role.CLIENT_BASE,
                            Config.DeviceConfig.Role.ROUTER
                        ).forEach { roleOption ->
                            FilterChip(
                                selected = remoteAdminState.role == roleOption,
                                onClick = {
                                    onUpdateRemoteDraft(roleOption, null, null, null, null)
                                },
                                label = {
                                    Text(roleOption.name, fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp)
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = HorizonColors.accent.copy(alpha = 0.2f),
                                    selectedLabelColor = HorizonColors.accent
                                )
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = {
                                val nextHop = (remoteAdminState.hopLimit - 1).coerceIn(1, 7)
                                onUpdateRemoteDraft(null, nextHop, null, null, null)
                            },
                            enabled = remoteAdminState.hopLimit > 1,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("admin_hop_limit_minus")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Remove,
                                contentDescription = stringResource(R.string.hop_limit_decrease_cd),
                                tint = HorizonColors.accent
                            )
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            HybridNumericSliderRow(
                                label = "Hop Limit (1..7)",
                                value = remoteAdminState.hopLimit.toFloat().coerceIn(
                                    HardwarePowerDefaults.MIN_HOP_LIMIT,
                                    HardwarePowerDefaults.MAX_HOP_LIMIT
                                ),
                                valueRange = HardwarePowerDefaults.MIN_HOP_LIMIT..HardwarePowerDefaults.MAX_HOP_LIMIT,
                                step = HardwarePowerDefaults.HOP_LIMIT_STEP,
                                unitSuffix = "hops",
                                isDecimal = false,
                                accentColor = HorizonColors.accent,
                                sliderTestTag = "admin_hop_limit_slider",
                                inputTestTag = "admin_hop_limit_input",
                                tickValues = HardwarePowerDefaults.HOP_LIMIT_NOTCHES,
                                inputWidth = 76.dp,
                                onDragStateChange = { dragging ->
                                    draggingSliders = updateDraggingSliders(draggingSliders, "admin_hop_limit", dragging)
                                },
                                onValueChange = { nextHop ->
                                    onUpdateRemoteDraft(null, nextHop.roundToInt().coerceIn(1, 7), null, null, null)
                                }
                            )
                        }
                        IconButton(
                            onClick = {
                                val nextHop = (remoteAdminState.hopLimit + 1).coerceIn(1, 7)
                                onUpdateRemoteDraft(null, nextHop, null, null, null)
                            },
                            enabled = remoteAdminState.hopLimit < 7,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("admin_hop_limit_plus")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = stringResource(R.string.hop_limit_increase_cd),
                                tint = HorizonColors.accent
                            )
                        }
                    }

                    HybridNumericSliderRow(
                        label = stringResource(R.string.admin_tx_power_label),
                        value = remoteAdminState.txPowerDbm.toFloat().coerceIn(
                            HardwarePowerDefaults.MIN_TX_POWER_DBM,
                            HardwarePowerDefaults.MAX_TX_POWER_DBM
                        ),
                        valueRange = HardwarePowerDefaults.MIN_TX_POWER_DBM..HardwarePowerDefaults.MAX_TX_POWER_DBM,
                        step = HardwarePowerDefaults.TX_POWER_STEP_DBM,
                        unitSuffix = "dBm",
                        isDecimal = false,
                        accentColor = HorizonColors.snrMarginal,
                        sliderTestTag = "admin_tx_power_slider",
                        inputTestTag = "admin_tx_power_input",
                        tickValues = HardwarePowerDefaults.TX_POWER_NOTCHES_DBM,
                        secondaryValueText = HardwarePowerDefaults.formatWattsCompact(remoteAdminState.txPowerDbm.toDouble()),
                        onDragStateChange = { dragging ->
                            draggingSliders = updateDraggingSliders(draggingSliders, "admin_tx_power", dragging)
                        },
                        onValueChange = { nextDbm ->
                            onUpdateRemoteDraft(null, null, nextDbm.roundToInt(), null, null)
                        }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = remoteAdminState.deviceTelemetryIntervalSec.toString(),
                            onValueChange = { txt ->
                                txt.toIntOrNull()?.let { onUpdateRemoteDraft(null, null, null, it, null) }
                            },
                            label = { Text("Dev Telem (s)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = remoteAdminState.envTelemetryIntervalSec.toString(),
                            onValueChange = { txt ->
                                txt.toIntOrNull()?.let { onUpdateRemoteDraft(null, null, null, null, it) }
                            },
                            label = { Text("Env Telem (s)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onApplyRemoteConfig(targetNode?.publicKeyBase64) },
                            enabled = isBleConnected &&
                                remoteAdminState.targetNodeNum != null &&
                                remoteAdminState.authMode != RemoteAdminAuthMode.UNAVAILABLE &&
                                !remoteAdminState.isApplying,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = HorizonColors.snrStrong,
                                contentColor = HorizonColors.onAccent
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("admin_apply_config_button")
                        ) {
                            Text(stringResource(R.string.admin_apply_config))
                        }
                        OutlinedButton(
                            onClick = { showRebootConfirm = true },
                            enabled = isBleConnected &&
                                remoteAdminState.targetNodeNum != null &&
                                remoteAdminState.authMode != RemoteAdminAuthMode.UNAVAILABLE,
                            border = BorderStroke(1.dp, HorizonColors.snrWeak.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = HorizonColors.snrWeak),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("admin_reboot_button")
                        ) {
                            Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.admin_reboot_node))
                        }
                    }
                } else {
                    // Tab 2: Profiles & Channel QR
                    Surface(
                        color = palette.level1CardSurface,
                        shape = HorizonShapes.CardShape,
                        border = BorderStroke(palette.cardBorderWidth, palette.cardBorder)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Current Connected Radio Share URL & QR",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                currentQrBitmap?.let { bmp ->
                                    Box(
                                        modifier = Modifier
                                            .size(116.dp)
                                            .background(Color.White, RoundedCornerShape(8.dp))
                                            .padding(4.dp)
                                    ) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = "Meshtastic Channel QR Code",
                                            modifier = Modifier.size(108.dp)
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = currentShareUrl,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 12.sp,
                                        color = palette.textSecondary,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                clipboard.setText(AnnotatedString(currentShareUrl))
                                                importFeedback = "Channel URL copied to clipboard."
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Copy", fontSize = 12.sp)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                val send = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_TEXT, currentShareUrl)
                                                }
                                                context.startActivity(Intent.createChooser(send, "Share Meshtastic Channel URL"))
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Share", fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = profileNameInput,
                            onValueChange = { profileNameInput = it },
                            label = { Text("Snapshot Name") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                onSaveProfile(profileNameInput)
                                importFeedback = "Saved snapshot '${profileNameInput.trim().ifBlank { "Radio Profile" }}'"
                            },
                            enabled = localProfileSnapshot.loraConfig != null || localProfileSnapshot.channels.isNotEmpty(),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("save_radio_profile_button")
                        ) {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Snapshot")
                        }
                    }

                    HorizontalDivider(color = palette.cardBorder)

                    Text(
                        text = "Import / Scan Meshtastic URL or QR",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        label = { Text("meshtastic:// or https://meshtastic.org/e/#...") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("channel_url_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Button(
                            onClick = { handleDecodedUrlString(urlInput) },
                            enabled = urlInput.isNotBlank(),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("preview_channel_url_button")
                        ) {
                            Icon(Icons.Filled.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Preview Diff", fontSize = 12.sp, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("scan_qr_photo_button")
                        ) {
                            Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("QR Photo", fontSize = 12.sp, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    showLiveScanner = true
                                } else {
                                    cameraPermLauncher.launch(Manifest.permission.CAMERA)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("scan_qr_camera_button")
                        ) {
                            Icon(Icons.Filled.QrCodeScanner, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Camera", fontSize = 12.sp, maxLines = 1)
                        }
                    }

                    importFeedback?.let { fb ->
                        Text(text = fb, style = MaterialTheme.typography.labelSmall, color = HorizonColors.snrMarginal)
                    }

                    if (savedProfiles.isNotEmpty()) {
                        HorizontalDivider(color = palette.cardBorder)
                        Text(
                            text = "Saved Radio Profiles (${savedProfiles.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        savedProfiles.forEach { profile ->
                            Surface(
                                color = palette.level1CardSurface,
                                shape = HorizonShapes.CardShape,
                                border = BorderStroke(palette.cardBorderWidth, palette.cardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = profile.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                                                .format(Date(profile.createdAtMs)),
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 12.sp,
                                            color = palette.textSecondary
                                        )
                                    }
                                    Text(
                                        text = listOfNotNull(
                                            profile.role,
                                            profile.modemPreset,
                                            profile.hopLimit?.let { "Hop $it" },
                                            profile.txPowerDbm?.let { "${it}dBm" }
                                        ).joinToString(" • ").ifBlank { "Captured profile" },
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 12.sp,
                                        color = palette.textSecondary
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Button(
                                            onClick = {
                                                pendingCloneTarget = profile to computeProfileDiff(profile)
                                            },
                                            enabled = isBleConnected,
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Text("Clone to Radio", fontSize = 12.sp)
                                        }
                                        IconButton(
                                            onClick = { onDeleteProfile(profile.id) },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Delete profile", tint = HorizonColors.snrWeak)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRebootConfirm) {
        AlertDialog(
            onDismissRequest = { showRebootConfirm = false },
            containerColor = palette.level3FloatingHud,
            title = { Text("Confirm Remote Reboot") },
            text = { Text("Reboot ${remoteAdminState.targetNodeName} over-the-air in 5 seconds?") },
            confirmButton = {
                Button(
                    onClick = {
                        showRebootConfirm = false
                        onRebootRemoteNode(targetNode?.publicKeyBase64)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HorizonColors.snrWeak,
                        contentColor = HorizonColors.onAccent
                    )
                ) {
                    Text("Reboot Now")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showRebootConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    pendingCloneTarget?.let { (profile, diff) ->
        ProfileDiffConfirmationDialog(
            title = "Clone '${profile.name}' to Connected Radio?",
            diffItems = diff,
            onConfirm = {
                pendingCloneTarget = null
                onCloneProfile(profile, true)
                importFeedback = "Cloning '${profile.name}' to connected radio…"
            },
            onDismiss = { pendingCloneTarget = null }
        )
    }

    pendingUrlTarget?.let { (decoded, diff) ->
        ProfileDiffConfirmationDialog(
            title = "Import Channel Set to Connected Radio?",
            diffItems = diff,
            onConfirm = {
                pendingUrlTarget = null
                onImportChannelUrl(decoded, true)
                importFeedback = "Applying channel set to connected radio…"
            },
            onDismiss = { pendingUrlTarget = null }
        )
    }

    if (showLiveScanner) {
        LiveQrScannerDialog(
            onQrScanned = { scanned ->
                showLiveScanner = false
                handleDecodedUrlString(scanned)
            },
            onDismiss = { showLiveScanner = false }
        )
    }
}

@Composable
private fun ProfileDiffConfirmationDialog(
    title: String,
    diffItems: List<ProfileDiffItem>,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalTacticalPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.level3FloatingHud,
        titleContentColor = palette.textPrimary,
        textContentColor = palette.textPrimary,
        modifier = Modifier.testTag("profile_diff_confirm_dialog"),
        title = { Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                diffItems.forEach { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                if (item.isChanged) HorizonColors.snrMarginal.copy(alpha = 0.5f) else palette.cardBorder,
                                HorizonShapes.ControlShape
                            )
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.fieldLabel, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                            Text(
                                text = "${item.currentValue} -> ${item.targetValue}",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                color = if (item.isChanged) HorizonColors.snrMarginal else palette.textPrimary
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = HorizonColors.snrStrong, contentColor = HorizonColors.onAccent),
                modifier = Modifier.testTag("profile_diff_confirm_apply")
            ) {
                Text("Confirm & Apply")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
