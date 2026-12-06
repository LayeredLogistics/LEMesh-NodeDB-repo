package us.lemesh.nodedb.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.material3.HorizontalDivider
import us.lemesh.nodedb.data.AntennaAlignmentMath
import us.lemesh.nodedb.data.BleSyncUiState
import us.lemesh.nodedb.data.BoardPowerPreset
import us.lemesh.nodedb.data.CompassSensorTracker
import us.lemesh.nodedb.data.ConnectedRadioRfProfile
import us.lemesh.nodedb.data.LivePacketEvent
import us.lemesh.nodedb.data.LoraBenchConfig
import us.lemesh.nodedb.data.LoraBenchEngine
import us.lemesh.nodedb.data.MeasuredOverAirLink
import us.lemesh.nodedb.data.MeshGeoUtils
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.MeshtasticPhyProfile
import us.lemesh.nodedb.data.NodeMultiSampleAverages
import us.lemesh.nodedb.data.NodeTemplateEntity
import us.lemesh.nodedb.data.OutreachContactConfig
import us.lemesh.nodedb.data.SolarAutonomyEngine
import us.lemesh.nodedb.data.SolarHardwareConfig
import us.lemesh.nodedb.data.TelemetrySampleEntity
import us.lemesh.nodedb.ui.state.TechSubTab
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.HorizonDimens
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette

internal data class TechAimLinkTarget(
    val title: String,
    val subtitle: String,
    val bearingDeg: Double,
    val distanceKm: Double,
    val verticalElevationDeg: Double?,
    val targetNodeNum: Long?
)

@Composable
fun TechToolsScreen(
    allNodes: List<MeshNode>,
    selfNode: MeshNode?,
    selectedNodeKey: String?,
    onSelectNodeKey: (String?) -> Unit,
    sandboxConfig: SolarHardwareConfig,
    onUpdateSandboxConfig: (SolarHardwareConfig) -> Unit,
    onUpdateNodeSolarConfig: (MeshNode, SolarHardwareConfig) -> Unit,
    latestMeasuredSample: TelemetrySampleEntity?,
    viewshedState: ViewshedUiState,
    bridgeState: BridgeUiState,
    bleSyncState: BleSyncUiState,
    packetFirehose: List<LivePacketEvent>,
    topContentPadding: Dp = 0.dp,
    loraBenchConfig: LoraBenchConfig = LoraBenchConfig(),
    onUpdateLoraBenchConfig: (LoraBenchConfig) -> Unit = {},
    measuredOverAirLink: MeasuredOverAirLink? = null,
    onClearMeasuredOverAirLink: () -> Unit = {},
    selectedSubTab: TechSubTab? = null,
    onSelectSubTab: ((TechSubTab) -> Unit)? = null,
    isTechTabActive: Boolean = true,
    compassSensorTracker: CompassSensorTracker? = null,
    measured24hAverages: NodeMultiSampleAverages? = null,
    node1hAveragesByNum: Map<Int, NodeMultiSampleAverages> = emptyMap(),
    outreachContactConfig: OutreachContactConfig = OutreachContactConfig(),
    onUpdateOutreachContactConfig: (OutreachContactConfig) -> Unit = {},
    onShowMessage: (String) -> Unit = {},
    connectedRfProfile: ConnectedRadioRfProfile = ConnectedRadioRfProfile.DEFAULT,
    nodeTemplates: List<NodeTemplateEntity> = emptyList(),
    onUpdateNodeRfConfig: ((MeshNode, UnifiedNodeConfigValues) -> Unit)? = null,
    onSaveNodeTemplate: ((NodeTemplateEntity) -> Unit)? = null,
    onDeleteNodeTemplate: ((Long) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var internalSubTab by rememberSaveable { mutableStateOf(TechSubTab.POWER) }
    val activeSubTab = selectedSubTab ?: internalSubTab
    val handleSelectSubTab: (TechSubTab) -> Unit = { tab ->
        internalSubTab = tab
        onSelectSubTab?.invoke(tab)
    }

    val selectedNode = remember(selectedNodeKey, allNodes) {
        if (selectedNodeKey == null) null
        else allNodes.firstOrNull { it.stableKey == selectedNodeKey }
    }
    val isLockedNode = selectedNode?.isConfigLocked == true
    val activeConfig = remember(selectedNode, sandboxConfig) {
        if (selectedNode != null) SolarHardwareConfig.fromMeshNode(selectedNode)
        else sandboxConfig.normalized()
    }
    val siteLatitudeDeg = remember(selectedNode, selfNode, viewshedState.txLat) {
        selectedNode?.latitude
            ?: selfNode?.latitude
            ?: viewshedState.txLat
            ?: SolarAutonomyEngine.DEFAULT_SANDBOX_LATITUDE
    }
    val autonomyResult = remember(activeConfig, siteLatitudeDeg) {
        SolarAutonomyEngine.evaluate(activeConfig, siteLatitudeDeg)
    }

    val applyConfigChange: (SolarHardwareConfig) -> Unit = { updated ->
        val normalized = updated.normalized()
        if (selectedNode != null) {
            if (!selectedNode.isConfigLocked) {
                onUpdateNodeSolarConfig(selectedNode, normalized)
            }
        } else {
            onUpdateSandboxConfig(normalized)
        }
    }

    // Lifecycle- and sub-tab-scoped compass + inclinometer sensor tracker:
    // ONLY registers SensorManager listeners when Tech tab is active AND Field sub-view is selected.
    var magneticHeadingDeg by remember { mutableStateOf<Double?>(null) }
    var pitchTiltDeg by remember { mutableDoubleStateOf(0.0) }
    var sensorAccuracyLow by remember { mutableStateOf(false) }

    val sensorTracker = remember(context, compassSensorTracker) {
        compassSensorTracker ?: CompassSensorTracker(
            context = context,
            onHeadingUpdate = { _, _ -> },
            onOrientationUpdate = { heading, pitch, lowAcc ->
                magneticHeadingDeg = heading
                pitchTiltDeg = pitch
                sensorAccuracyLow = lowAcc
            }
        )
    }

    val shouldRunFieldSensors = isTechTabActive && activeSubTab == TechSubTab.FIELD
    DisposableEffect(lifecycleOwner, sensorTracker, shouldRunFieldSensors) {
        if (!shouldRunFieldSensors) {
            sensorTracker.stop()
            onDispose { sensorTracker.stop() }
        } else {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> if (sensorTracker.hasSensor) sensorTracker.start()
                    Lifecycle.Event.ON_PAUSE -> sensorTracker.stop()
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) && sensorTracker.hasSensor) {
                sensorTracker.start()
            }
            onDispose {
                sensorTracker.stop()
                lifecycleOwner.lifecycle.removeObserver(observer)
            }
        }
    }

    val declinationDeg = remember(siteLatitudeDeg, selectedNode, selfNode) {
        val lon = selectedNode?.longitude ?: selfNode?.longitude ?: SolarAutonomyEngine.DEFAULT_SANDBOX_LONGITUDE
        val alt = selectedNode?.groundElevationMeters ?: selfNode?.groundElevationMeters ?: 200.0
        CompassSensorTracker.magneticDeclinationDegrees(siteLatitudeDeg, lon, alt)
    }
    val trueHeadingDeg = remember(magneticHeadingDeg, declinationDeg) {
        magneticHeadingDeg?.let { AntennaAlignmentMath.applyMagneticDeclination(it, declinationDeg) }
    }

    val activeAimTarget = remember(viewshedState, bridgeState, selectedNode, selfNode) {
        resolveActiveTechAimTarget(
            viewshedState = viewshedState,
            bridgeState = bridgeState,
            selectedNode = selectedNode,
            selfNode = selfNode
        )
    }

    val latestSignalPacket = remember(packetFirehose, activeAimTarget, selectedNode) {
        val targetNum = (activeAimTarget?.targetNodeNum ?: selectedNode?.num)?.toInt()
        val matching = if (targetNum != null) {
            packetFirehose.firstOrNull { evt ->
                evt.fromNodeNum == targetNum && (evt.rxSnr != null || evt.rxRssi != null)
            }
        } else null
        matching ?: packetFirehose.firstOrNull { it.rxSnr != null || it.rxRssi != null }
    }
    val displaySnrDb = latestSignalPacket?.rxSnr?.toDouble() ?: selectedNode?.snr
    val displayRssiDbm = latestSignalPacket?.rxRssi ?: selectedNode?.rssi ?: bleSyncState.currentNoiseFloorDbm

    var showSpecModal by rememberSaveable { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(LocalTacticalPalette.current.level0Backdrop)
            .testTag("tech_tools_screen")
    ) {
        val isWide = maxWidth >= 600.dp
        val horizontalPad = 16.dp
        var powerDrawerExpanded by rememberSaveable(isWide) { mutableStateOf(isWide) }
        var rfDrawerExpanded by rememberSaveable(isWide) { mutableStateOf(isWide) }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (isWide) {
                        Modifier
                            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.End))
                            .navigationBarsPadding()
                    } else {
                        Modifier.windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                    }
                )
                .padding(
                    top = topContentPadding + 10.dp,
                    start = horizontalPad,
                    end = horizontalPad
                ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Pinned Compact Target Header + On-Demand Spec Sheet trigger
            TechPinnedTargetHeader(
                allNodes = allNodes,
                selectedNode = selectedNode,
                siteLatitudeDeg = siteLatitudeDeg,
                onSelectNodeKey = onSelectNodeKey,
                onOpenSpecSheet = { showSpecModal = true }
            )

            // Pinned Three-Tab Segmented Sub-View Switcher
            TechSubTabSwitcher(
                selectedTab = activeSubTab,
                onSelectTab = handleSelectSubTab
            )

            // Sub-view body (independent per-tab viewport)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (activeSubTab) {
                    TechSubTab.POWER -> {
                        TechPowerSubView(
                            config = activeConfig,
                            result = autonomyResult,
                            selectedNode = selectedNode,
                            latestMeasuredSample = latestMeasuredSample,
                            isLocked = isLockedNode,
                            isWide = isWide,
                            drawerExpanded = powerDrawerExpanded,
                            onToggleDrawerExpanded = { powerDrawerExpanded = !powerDrawerExpanded },
                            onConfigChange = applyConfigChange,
                            measured24hAverages = measured24hAverages
                        )
                    }

                    TechSubTab.RF_BENCH -> {
                        TechRfBenchSubView(
                            allNodes = allNodes,
                            selectedNode = selectedNode,
                            activeSolarConfig = activeConfig,
                            isLockedNode = isLockedNode,
                            siteLatitudeDeg = siteLatitudeDeg,
                            loraBenchConfig = loraBenchConfig,
                            measuredOverAirLink = measuredOverAirLink,
                            onClearMeasuredOverAirLink = onClearMeasuredOverAirLink,
                            packVoltage = activeConfig.batteryNominalVoltage.toDouble(),
                            viewshedState = viewshedState,
                            bridgeState = bridgeState,
                            bleSyncState = bleSyncState,
                            node1hAveragesByNum = node1hAveragesByNum,
                            isWide = isWide,
                            drawerExpanded = rfDrawerExpanded,
                            onToggleDrawerExpanded = { rfDrawerExpanded = !rfDrawerExpanded },
                            onUpdateLoraBenchConfig = onUpdateLoraBenchConfig,
                            onUpdateSandboxConfig = onUpdateSandboxConfig,
                            onUpdateNodeSolarConfig = onUpdateNodeSolarConfig,
                            onUpdateNodeRfConfig = onUpdateNodeRfConfig,
                            connectedRfProfile = connectedRfProfile,
                            nodeTemplates = nodeTemplates,
                            onSaveNodeTemplate = onSaveNodeTemplate,
                            onDeleteNodeTemplate = onDeleteNodeTemplate,
                            onShowMessage = onShowMessage
                        )
                    }

                    TechSubTab.FIELD -> {
                        TechFieldAlignmentSubView(
                            hasSensor = sensorTracker.hasSensor,
                            sensorAccuracyLow = sensorAccuracyLow,
                            trueHeadingDeg = trueHeadingDeg,
                            pitchTiltDeg = pitchTiltDeg,
                            targetPanelTiltDeg = activeConfig.panelTiltDegrees,
                            aimTarget = activeAimTarget,
                            liveSnrDb = displaySnrDb,
                            liveRssiDbm = displayRssiDbm,
                            isWide = isWide
                        )
                    }
                }
            }
        }
    }

    if (showSpecModal) {
        SiteSpecExportSheet(
            contactConfig = outreachContactConfig,
            onSaveContactConfig = onUpdateOutreachContactConfig,
            selectedNode = selectedNode,
            viewshedState = viewshedState,
            bridgeState = bridgeState,
            loraBenchConfig = loraBenchConfig,
            sandboxConfig = activeConfig,
            onShowMessage = onShowMessage,
            onCopySummaryMessage = "Site deployment spec copied",
            onDismiss = { showSpecModal = false }
        )
    }
}

@Composable
private fun TechRfBenchSubView(
    allNodes: List<MeshNode>,
    selectedNode: MeshNode?,
    activeSolarConfig: SolarHardwareConfig,
    isLockedNode: Boolean,
    siteLatitudeDeg: Double,
    loraBenchConfig: LoraBenchConfig,
    measuredOverAirLink: MeasuredOverAirLink? = null,
    onClearMeasuredOverAirLink: () -> Unit = {},
    packVoltage: Double,
    viewshedState: ViewshedUiState,
    bridgeState: BridgeUiState,
    bleSyncState: BleSyncUiState,
    node1hAveragesByNum: Map<Int, NodeMultiSampleAverages> = emptyMap(),
    isWide: Boolean,
    drawerExpanded: Boolean,
    onToggleDrawerExpanded: () -> Unit,
    onUpdateLoraBenchConfig: (LoraBenchConfig) -> Unit,
    onUpdateSandboxConfig: (SolarHardwareConfig) -> Unit,
    onUpdateNodeSolarConfig: (MeshNode, SolarHardwareConfig) -> Unit,
    onUpdateNodeRfConfig: ((MeshNode, UnifiedNodeConfigValues) -> Unit)? = null,
    connectedRfProfile: ConnectedRadioRfProfile = ConnectedRadioRfProfile.DEFAULT,
    nodeTemplates: List<NodeTemplateEntity> = emptyList(),
    onSaveNodeTemplate: ((NodeTemplateEntity) -> Unit)? = null,
    onDeleteNodeTemplate: ((Long) -> Unit)? = null,
    onShowMessage: (String) -> Unit
) {
    val benchResult = remember(loraBenchConfig, packVoltage) {
        LoraBenchEngine.evaluate(loraBenchConfig, packVoltage = packVoltage)
    }
    val sfMatrixRows = remember(loraBenchConfig, packVoltage) {
        LoraBenchEngine.evaluateSfSweep(loraBenchConfig, packVoltage = packVoltage)
    }
    val rfSummaryText = remember(loraBenchConfig) {
        buildLoraBenchSummaryText(loraBenchConfig)
    }

    val applyMediumFast = {
        onUpdateLoraBenchConfig(
            loraBenchConfig.applyPhyProfile(MeshtasticPhyProfile.MEDIUM_FAST)
        )
        onShowMessage("Loaded MediumFast [SF9/250k] into LoRa Bench")
    }

    var localHasScreen by remember(selectedNode?.stableKey) { mutableStateOf(false) }
    var localHasGps by remember(selectedNode?.stableKey) { mutableStateOf(false) }
    var localSandboxHwModel by remember(selectedNode?.stableKey) {
        mutableStateOf(BoardPowerPreset.RAK4631.hwModelId)
    }
    var localSandboxMastFt by remember(selectedNode?.stableKey) { mutableDoubleStateOf(30.0) }

    val unifiedValues = remember(
        selectedNode,
        activeSolarConfig,
        loraBenchConfig,
        localHasScreen,
        localHasGps,
        localSandboxHwModel,
        localSandboxMastFt
    ) {
        UnifiedNodeConfigValues(
            hwModel = selectedNode?.hwModel ?: localSandboxHwModel,
            mastHeightFeet = selectedNode?.antennaHeightFeet ?: localSandboxMastFt,
            txPowerDbm = loraBenchConfig.txPowerDbm.toDouble(),
            antennaGainDbi = loraBenchConfig.txAntennaGainDbi.toDouble(),
            cableLossDb = loraBenchConfig.txCableLossDb.toDouble(),
            hasScreen = localHasScreen,
            hasGps = localHasGps,
            avgCurrentDrawMa = activeSolarConfig.avgCurrentDrawMa,
            batteryCapacityMah = activeSolarConfig.batteryCapacityMah,
            solarPanelWatts = activeSolarConfig.solarPanelWatts,
            batteryChemistry = activeSolarConfig.batteryChemistry,
            batteryNominalVoltage = activeSolarConfig.batteryNominalVoltage,
            panelTiltDegrees = activeSolarConfig.panelTiltDegrees
        ).normalized()
    }

    val handleUnifiedValuesChange: (UnifiedNodeConfigValues) -> Unit = { next ->
        val norm = next.normalized()
        localHasScreen = norm.hasScreen
        localHasGps = norm.hasGps
        localSandboxHwModel = norm.hwModel
        localSandboxMastFt = norm.mastHeightFeet
        onUpdateLoraBenchConfig(
            loraBenchConfig.copy(
                txPowerDbm = norm.txPowerDbm.toFloat(),
                txAntennaGainDbi = norm.antennaGainDbi.toFloat(),
                txCableLossDb = norm.cableLossDb.toFloat()
            ).normalized()
        )
        if (selectedNode != null) {
            if (!selectedNode.isConfigLocked) {
                if (onUpdateNodeRfConfig != null) {
                    onUpdateNodeRfConfig(selectedNode, norm)
                } else {
                    onUpdateNodeSolarConfig(
                        selectedNode,
                        NodeSiteConfigState.fromUnifiedValues(norm).toSolarConfig()
                    )
                }
            }
        } else {
            onUpdateSandboxConfig(NodeSiteConfigState.fromUnifiedValues(norm).toSolarConfig())
        }
    }

    var draggingSliders by remember { mutableStateOf(emptySet<String>()) }

    if (isWide) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(0.95f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState(), enabled = draggingSliders.isEmpty()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TechRegionalChannelAdvisorCard(
                    allNodes = allNodes,
                    loraBenchConfig = loraBenchConfig,
                    packVoltage = packVoltage,
                    bleSyncState = bleSyncState,
                    node1hAveragesByNum = node1hAveragesByNum,
                    onApplyMediumFastProfile = applyMediumFast
                )
                TechLoraBenchSummaryCard(
                    config = loraBenchConfig,
                    result = benchResult,
                    viewshedState = viewshedState,
                    bridgeState = bridgeState,
                    onConfigChange = onUpdateLoraBenchConfig,
                    onShowMessage = onShowMessage,
                    measuredOverAirLink = measuredOverAirLink,
                    onClearMeasuredOverAirLink = onClearMeasuredOverAirLink
                )
                TechLoraBenchSfMatrixCard(
                    config = loraBenchConfig,
                    sfMatrixRows = sfMatrixRows,
                    onConfigChange = onUpdateLoraBenchConfig
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            Column(
                modifier = Modifier
                    .weight(1.05f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState(), enabled = draggingSliders.isEmpty()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CollapsibleParametersDrawer(
                    summaryText = rfSummaryText,
                    expanded = drawerExpanded,
                    onToggleExpanded = onToggleDrawerExpanded,
                    accentColor = HorizonColors.accent,
                    headerTestTag = "tech_rf_drawer_header"
                ) {
                    UnifiedNodeConfigBlock(
                        values = unifiedValues,
                        templates = nodeTemplates,
                        enabled = !isLockedNode,
                        mode = UnifiedConfigBlockMode.FULL_BENCH,
                        connectedRfProfile = connectedRfProfile,
                        isLocked = isLockedNode,
                        groundElevationMeters = selectedNode?.groundElevationMeters,
                        gpsAltitudeMeters = selectedNode?.altitude,
                        latitudeDeg = siteLatitudeDeg,
                        onValuesChange = handleUnifiedValuesChange,
                        onSaveTemplate = { onSaveNodeTemplate?.invoke(it) },
                        onDeleteTemplate = { onDeleteNodeTemplate?.invoke(it) },
                        onSliderDragChange = { key, dragging ->
                            draggingSliders = updateDraggingSliders(draggingSliders, key, dragging)
                        }
                    )
                    HorizontalDivider(color = LocalTacticalPalette.current.cardBorder)
                    TechLoraBenchParametersContent(
                        config = loraBenchConfig,
                        result = benchResult,
                        packVoltage = packVoltage,
                        onConfigChange = onUpdateLoraBenchConfig,
                        connectedRfProfile = connectedRfProfile,
                        showLiveRfPill = false,
                        onSliderDragChange = { key, dragging ->
                            draggingSliders = updateDraggingSliders(draggingSliders, key, dragging)
                        }
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState(), enabled = draggingSliders.isEmpty())
                .testTag("tech_rf_bench_scroll"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TechRegionalChannelAdvisorCard(
                allNodes = allNodes,
                loraBenchConfig = loraBenchConfig,
                packVoltage = packVoltage,
                bleSyncState = bleSyncState,
                node1hAveragesByNum = node1hAveragesByNum,
                onApplyMediumFastProfile = applyMediumFast
            )
            TechLoraBenchSummaryCard(
                config = loraBenchConfig,
                result = benchResult,
                viewshedState = viewshedState,
                bridgeState = bridgeState,
                onConfigChange = onUpdateLoraBenchConfig,
                onShowMessage = onShowMessage,
                measuredOverAirLink = measuredOverAirLink,
                onClearMeasuredOverAirLink = onClearMeasuredOverAirLink
            )
            CollapsibleParametersDrawer(
                summaryText = rfSummaryText,
                expanded = drawerExpanded,
                onToggleExpanded = onToggleDrawerExpanded,
                accentColor = HorizonColors.accent,
                headerTestTag = "tech_rf_drawer_header"
            ) {
                UnifiedNodeConfigBlock(
                    values = unifiedValues,
                    templates = nodeTemplates,
                    enabled = !isLockedNode,
                    mode = UnifiedConfigBlockMode.FULL_BENCH,
                    connectedRfProfile = connectedRfProfile,
                    isLocked = isLockedNode,
                    groundElevationMeters = selectedNode?.groundElevationMeters,
                    gpsAltitudeMeters = selectedNode?.altitude,
                    latitudeDeg = siteLatitudeDeg,
                    onValuesChange = handleUnifiedValuesChange,
                    onSaveTemplate = { onSaveNodeTemplate?.invoke(it) },
                    onDeleteTemplate = { onDeleteNodeTemplate?.invoke(it) },
                    onSliderDragChange = { key, dragging ->
                        draggingSliders = updateDraggingSliders(draggingSliders, key, dragging)
                    }
                )
                HorizontalDivider(color = LocalTacticalPalette.current.cardBorder)
                TechLoraBenchParametersContent(
                    config = loraBenchConfig,
                    result = benchResult,
                    packVoltage = packVoltage,
                    onConfigChange = onUpdateLoraBenchConfig,
                    connectedRfProfile = connectedRfProfile,
                    showLiveRfPill = false,
                    onSliderDragChange = { key, dragging ->
                        draggingSliders = updateDraggingSliders(draggingSliders, key, dragging)
                    }
                )
            }
            TechLoraBenchSfMatrixCard(
                config = loraBenchConfig,
                sfMatrixRows = sfMatrixRows,
                onConfigChange = onUpdateLoraBenchConfig
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

private fun resolveActiveTechAimTarget(
    viewshedState: ViewshedUiState,
    bridgeState: BridgeUiState,
    selectedNode: MeshNode?,
    selfNode: MeshNode?
): TechAimLinkTarget? {
    // 1. Bridge TX -> Selected Relay or Bridge TX -> RX
    if (bridgeState.txLat != null && bridgeState.txLon != null) {
        val selectedCandidate = bridgeState.currentResult?.topCandidates?.getOrNull(bridgeState.selectedCandidateIndex)
        if (selectedCandidate != null) {
            val dist = MeshGeoUtils.haversineKm(
                bridgeState.txLat,
                bridgeState.txLon,
                selectedCandidate.latitude,
                selectedCandidate.longitude
            )
            val bearing = AntennaAlignmentMath.computeTargetAzimuthDeg(
                bridgeState.txLat,
                bridgeState.txLon,
                selectedCandidate.latitude,
                selectedCandidate.longitude
            )
            val originElev = bridgeState.txNode?.groundElevationMeters
            val elevAngle = if (originElev != null) {
                AntennaAlignmentMath.computeVerticalElevationAngleDeg(
                    distanceKm = dist,
                    originElevationMeters = originElev + bridgeState.txAntennaHeightMeters,
                    targetElevationMeters = selectedCandidate.groundElevationMeters + bridgeState.relayAntennaHeightMeters
                )
            } else null
            return TechAimLinkTarget(
                title = "BRIDGE RELAY #${selectedCandidate.rank}",
                subtitle = bridgeState.txLabel,
                bearingDeg = bearing,
                distanceKm = dist,
                verticalElevationDeg = elevAngle,
                targetNodeNum = null
            )
        }
        if (bridgeState.rxLat != null && bridgeState.rxLon != null) {
            val dist = MeshGeoUtils.haversineKm(
                bridgeState.txLat,
                bridgeState.txLon,
                bridgeState.rxLat,
                bridgeState.rxLon
            )
            val bearing = AntennaAlignmentMath.computeTargetAzimuthDeg(
                bridgeState.txLat,
                bridgeState.txLon,
                bridgeState.rxLat,
                bridgeState.rxLon
            )
            val originElev = bridgeState.txNode?.groundElevationMeters
            val targetElev = bridgeState.rxNode?.groundElevationMeters
            val elevAngle = if (originElev != null && targetElev != null) {
                AntennaAlignmentMath.computeVerticalElevationAngleDeg(
                    distanceKm = dist,
                    originElevationMeters = originElev + bridgeState.txAntennaHeightMeters,
                    targetElevationMeters = targetElev + bridgeState.rxAntennaHeightMeters
                )
            } else null
            return TechAimLinkTarget(
                title = "BRIDGE TX → RX (${bridgeState.rxLabel})",
                subtitle = bridgeState.txLabel,
                bearingDeg = bearing,
                distanceKm = dist,
                verticalElevationDeg = elevAngle,
                targetNodeNum = bridgeState.rxNode?.num
            )
        }
    }

    // 2. Viewshed TX -> RX
    if (viewshedState.txLat != null && viewshedState.txLon != null &&
        viewshedState.rxLat != null && viewshedState.rxLon != null
    ) {
        val dist = MeshGeoUtils.haversineKm(
            viewshedState.txLat,
            viewshedState.txLon,
            viewshedState.rxLat,
            viewshedState.rxLon
        )
        val bearing = AntennaAlignmentMath.computeTargetAzimuthDeg(
            viewshedState.txLat,
            viewshedState.txLon,
            viewshedState.rxLat,
            viewshedState.rxLon
        )
        val originElev = viewshedState.groundElevationMeters
        val targetElev = viewshedState.rxNode?.groundElevationMeters
        val elevAngle = if (originElev != null && targetElev != null) {
            AntennaAlignmentMath.computeVerticalElevationAngleDeg(
                distanceKm = dist,
                originElevationMeters = originElev + viewshedState.antennaHeightMeters,
                targetElevationMeters = targetElev + viewshedState.rxAntennaHeightMeters
            )
        } else null
        return TechAimLinkTarget(
            title = "VIEWSHED TX → RX (${viewshedState.rxLabel})",
            subtitle = viewshedState.siteLabel,
            bearingDeg = bearing,
            distanceKm = dist,
            verticalElevationDeg = elevAngle,
            targetNodeNum = viewshedState.rxNode?.num
        )
    }

    // 3. Self -> Selected Peer Node
    if (selfNode != null && selfNode.hasValidGps &&
        selectedNode != null && selectedNode.hasValidGps &&
        selectedNode.stableKey != selfNode.stableKey
    ) {
        val dist = MeshGeoUtils.haversineKm(
            selfNode.latitude!!,
            selfNode.longitude!!,
            selectedNode.latitude!!,
            selectedNode.longitude!!
        )
        val bearing = AntennaAlignmentMath.computeTargetAzimuthDeg(
            selfNode.latitude,
            selfNode.longitude,
            selectedNode.latitude,
            selectedNode.longitude
        )
        val originElev = selfNode.groundElevationMeters ?: selfNode.altitude?.toDouble()
        val targetElev = selectedNode.groundElevationMeters ?: selectedNode.altitude?.toDouble()
        val elevAngle = if (originElev != null && targetElev != null) {
            AntennaAlignmentMath.computeVerticalElevationAngleDeg(
                distanceKm = dist,
                originElevationMeters = originElev,
                targetElevationMeters = targetElev
            )
        } else null
        return TechAimLinkTarget(
            title = "SELF → ${selectedNode.displayShortName}",
            subtitle = selectedNode.displayLongName,
            bearingDeg = bearing,
            distanceKm = dist,
            verticalElevationDeg = elevAngle,
            targetNodeNum = selectedNode.num
        )
    }

    return null
}
