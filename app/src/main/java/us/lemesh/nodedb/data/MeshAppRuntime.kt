package us.lemesh.nodedb.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import us.lemesh.nodedb.feature.rfplanner.bridge.MeshBleForegroundService
import us.lemesh.nodedb.feature.rfplanner.bridge.MeshMessageNotificationManager

/**
 * Process-wide runtime holder shared between [us.lemesh.nodedb.WorkspaceStateViewModel]
 * and [MeshBleForegroundService] so BLE telemetry, DataStore notification settings,
 * and Live Survey Trail state stay synchronized even when the UI is backgrounded.
 */
class MeshAppRuntime private constructor(appContext: Context) {
    private val context: Context = appContext.applicationContext
    private val runtimeScope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, error ->
            Log.w("MeshAppRuntime", "Background runtime work failed", error)
            if (error !is android.database.sqlite.SQLiteDatabaseLockedException) {
                runCatching { CrashReportStore.from(appContext).writeCoroutineException("mesh-app-runtime", error) }
            }
        }
    )

    val rfPlannerDatabase: RfPlannerDatabase = RfPlannerDatabase.getInstance(context)

    val nodePersistenceRepository: NodePersistenceRepository =
        NodePersistenceRepository(dao = rfPlannerDatabase.plannedNodeDao(), context = context)

    val telemetryHistoryRepository: TelemetryHistoryRepository =
        TelemetryHistoryRepository(dao = rfPlannerDatabase.telemetryHistoryDao())

    val notificationPrefsRepository: NotificationPrefsRepository =
        NotificationPrefsRepository(context = context)

    val mapStylePrefsRepository: MapStylePrefsRepository =
        MapStylePrefsRepository(context = context)

    val connectedRadioRfProfileRepository: ConnectedRadioRfProfileRepository =
        ConnectedRadioRfProfileRepository(context = context)

    val activeStudySessionRepository: ActiveStudySessionRepository =
        ActiveStudySessionRepository(context = context, scope = runtimeScope)

    val surveyTrailRecorder: SurveyTrailRecorder = SurveyTrailRecorder()

    private val _savedTracerouteRecords = MutableSharedFlow<TracerouteRecordEntity>(extraBufferCapacity = 16)
    val savedTracerouteRecords: SharedFlow<TracerouteRecordEntity> = _savedTracerouteRecords.asSharedFlow()

    val bleRepository: MeshtasticBleRepository = MeshtasticBleRepository(context = context)

    val waypointRepository: WaypointRepository = WaypointRepository(context)

    val tapbackStore: TapbackStore = TapbackStore()

    val usbSerialTransport: UsbSerialRadioTransport = UsbSerialRadioTransport(
        context = context,
        scope = runtimeScope,
        onFromRadio = { bytes -> bleRepository.ingestIncomingFromRadioBytes(bytes) }
    )

    val lemNetworkRepository: us.lemesh.nodedb.network.LemNetworkRepository =
        us.lemesh.nodedb.network.LemNetworkRepository(context)

    val commsRepository: MeshCommsRepository = MeshCommsRepository(
        dao = rfPlannerDatabase.meshMessageDao(),
        bleRepository = bleRepository,
        scope = runtimeScope
    )

    private val _mqttConnected = MutableStateFlow(false)
    val mqttConnected: StateFlow<Boolean> = _mqttConnected.asStateFlow()

    fun setMqttConnected(connected: Boolean) {
        _mqttConnected.value = connected
    }

    val liveTravelTracker: LiveTravelTracker = LiveTravelTracker(
        context = context,
        bleRepository = bleRepository,
        prefsRepository = notificationPrefsRepository,
        surveyTrailRecorder = surveyTrailRecorder,
        telemetryHistoryRepository = telemetryHistoryRepository,
        scope = runtimeScope
    )

    init {
        context.getSystemService(android.app.NotificationManager::class.java)?.let { nm ->
            MeshMessageNotificationManager.ensureNotificationChannel(context, nm)
        }
        bleRepository.foregroundServiceSyncHandler = { ctx, status ->
            syncServiceFor(ctx, status, notificationPrefsRepository.config.value.enabled)
        }
        bleRepository.radioLoraConfigHandler = { lora ->
            connectedRadioRfProfileRepository.onLoraConfigReceived(lora)
        }
        bleRepository.radioPrimaryChannelHandler = { channelName ->
            connectedRadioRfProfileRepository.onPrimaryChannelReceived(channelName)
        }
        us.lemesh.nodedb.feature.topology3d.TopologyRuntime.ensureStarted(rfPlannerDatabase.topologyLinkObservationDao())
        runtimeScope.launch {
            bleRepository.incomingWaypoints.collect { waypoint ->
                waypointRepository.ingest(waypoint)
            }
        }
        runtimeScope.launch {
            bleRepository.incomingTextMessages.collect { event ->
                if (event.isReaction) {
                    tapbackStore.record(event.replyId, event.text, event.senderNodeNum)
                }
            }
        }
        bleRepository.meshPacketHeardHandler = { packet, channelIndex ->
            lemNetworkRepository.onBleMeshPacket(packet, channelIndex)
        }
        runtimeScope.launch {
            bleRepository.uiState.collect { ble ->
                lemNetworkRepository.onRadioIdentity(ble.myNodeNum)
                lemNetworkRepository.onLocalStatus(
                    battery = ble.localBatteryPercent,
                    voltage = ble.localVoltage?.toDouble(),
                    chUtil = ble.localChannelUtilPercent?.toDouble(),
                    airUtilTx = ble.localAirUtilTxPercent?.toDouble(),
                    uptime = null
                )
            }
        }
        runtimeScope.launch {
            bleRepository.localProfileSnapshot.collect { snap ->
                MeshtasticChannelKeyring.updateFromRadio(snap.channels)
                lemNetworkRepository.onChannels(
                    snap.channels.map {
                        us.lemesh.nodedb.network.LemChannelUplinkSetting(
                            index = it.index,
                            name = it.name,
                            uplinkEnabled = it.uplinkEnabled
                        )
                    }
                )
            }
        }
        runtimeScope.launch {
            kotlinx.coroutines.flow.combine(
                bleRepository.localMqttEnabled,
                bleRepository.localMqttProxyToClient,
                bleRepository.localMqttAddress
            ) { enabled, proxy, address ->
                us.lemesh.nodedb.network.LemRadioMqttState(
                    mqttEnabled = enabled,
                    proxyToClientEnabled = proxy,
                    radioHasOwnUplink = us.lemesh.nodedb.network.LemUplinkPolicy.radioHasOwnUplink(
                        mqttEnabled = enabled,
                        proxyToClientEnabled = proxy,
                        address = address
                    )
                )
            }.collect { lemNetworkRepository.onRadioMqtt(it) }
        }
        runtimeScope.launch {
            bleRepository.decodedTracerouteEvents.collect { lemNetworkRepository.onTraceroute(it) }
        }
        runtimeScope.launch {
            surveyTrailRecorder.state.collect { trail ->
                val last = trail.points.lastOrNull() ?: return@collect
                val heardPacket = bleRepository.packetFirehose.value.lastOrNull { !it.isSystemAlert && it.fromNodeNum != 0 }
                val heard = heardPacket?.fromNodeIdHex
                    ?: last.fromNodeName
                lemNetworkRepository.onDriveTestPoint(
                    point = last,
                    heardFrom = heard,
                    channel = bleRepository.localProfileSnapshot.value.channels.firstOrNull()?.name
                        ?: us.lemesh.nodedb.network.LemNetworkDefaults.DEFAULT_CHANNEL_NAME
                )
            }
        }
        runtimeScope.launch {
            lemNetworkRepository.incomingUpdates.collect { updates ->
                var lastError: Throwable? = null
                repeat(4) { attempt ->
                    val written = runCatching { nodePersistenceRepository.upsertLiveUpdates(updates) }
                    if (written.isSuccess) return@collect
                    lastError = written.exceptionOrNull()
                    delay(40L * (attempt + 1))
                }
                Log.w("MeshAppRuntime", "Website node backfill write failed", lastError)
            }
        }
        runtimeScope.launch {
            lemNetworkRepository.incomingLinks.collect { links ->
                if (links.isEmpty()) return@collect
                runCatching {
                    val existing = rfPlannerDatabase.neighborEdgeDao().getAllEdgesOnce()
                        .associateBy { it.fromNodeNum to it.toNodeNum }
                    val missingOrNewer = links.filter { link ->
                        val prev = existing[link.fromNodeNum to link.toNodeNum]
                        prev == null || link.lastObservedMs > prev.lastObservedMs
                    }
                    if (missingOrNewer.isNotEmpty()) {
                        rfPlannerDatabase.neighborEdgeDao().upsertEdges(missingOrNewer)
                    }
                }
            }
        }
        runtimeScope.launch {
            lemNetworkRepository.incomingTextMessages.collect { event ->
                bleRepository.ingestExternalTextMessage(event)
            }
        }
        runtimeScope.launch {
            lemNetworkRepository.decodedTracerouteEvents.collect { trace ->
                bleRepository.ingestExternalTraceroute(trace)
            }
        }
        runtimeScope.launch {
            lemNetworkRepository.incomingApiTraceroutes.collect { trace ->
                runCatching { bleRepository.ingestNetworkTraceroute(trace) }
                    .onFailure { Log.w("MeshAppRuntime", "Website traceroute backfill failed", it) }
            }
        }
        runtimeScope.launch {
            bleRepository.uiState
                .map { it.status }
                .distinctUntilChanged()
                .collect { status ->
                    connectedRadioRfProfileRepository.onConnectionStatusChanged(status)
                }
        }

        runtimeScope.launch {
            @OptIn(FlowPreview::class)
            bleRepository.uiState
                .sample(10_000L)
                .collect {
                    runCatching {
                        us.lemesh.nodedb.widget.HorizonWidgetUpdater.refreshFromRuntime(context)
                    }
                }
        }

        runtimeScope.launch {
            surveyTrailRecorder.state
                .map { it.isRecording }
                .distinctUntilChanged()
                .collect {
                    runCatching {
                        us.lemesh.nodedb.widget.HorizonWidgetUpdater.refreshFromRuntime(context, force = true)
                    }
                }
        }

        runtimeScope.launch {
            bleRepository.incomingUpdates.collect { updates ->
                val myNum = bleRepository.uiState.value.myNodeNum
                nodePersistenceRepository.upsertLiveUpdates(updates)
                telemetryHistoryRepository.recordTelemetryUpdates(updates)
                val nowMs = System.currentTimeMillis()
                val neighborRows = updates.flatMap { upd ->
                    val fromNum = (upd.nodeNum ?: upd.nodeId.trim().removePrefix("!").toLongOrNull(16))?.toInt()
                        ?: return@flatMap emptyList()
                    if (fromNum == 0 || fromNum == -1) return@flatMap emptyList()
                    upd.neighborLinks.orEmpty().mapNotNull { link ->
                        val toNum = (link.neighborNum
                            ?: link.neighborId.trim().removePrefix("!").toLongOrNull(16))?.toInt()
                            ?: return@mapNotNull null
                        if (toNum == 0 || toNum == -1 || toNum == fromNum) return@mapNotNull null
                        val snr = link.snrDb.toFloat()
                        if (!snr.isFinite()) return@mapNotNull null
                        val obsMs = PlannedNodeEntity.normalizeTimestampMs(link.lastRxTime) ?: nowMs
                        NeighborEdgeEntity(
                            fromNodeNum = fromNum,
                            toNodeNum = toNum,
                            snrDb = snr,
                            lastObservedMs = obsMs
                        )
                    }
                }
                if (neighborRows.isNotEmpty()) {
                    runCatching { rfPlannerDatabase.neighborEdgeDao().upsertEdges(neighborRows) }
                }
                surveyTrailRecorder.recordTelemetryUpdates(
                    updates = updates,
                    myNodeNum = myNum,
                    packetFirehose = bleRepository.packetFirehose.value,
                    isPhoneTrackingActive = liveTravelTracker.isPhoneGpsBreadcrumbModeActive()
                )
                liveTravelTracker.onRadioPositionUpdate(
                    updates = updates,
                    myNodeNum = myNum
                )
            }
        }

        runtimeScope.launch {
            bleRepository.decodedTracerouteEvents.collect { trace ->
                runCatching {
                    val uTarget = MeshtasticBleParser.unsignedNodeNum(trace.responderNodeNum)
                    val hexTarget = MeshtasticBleParser.formatNodeId(uTarget)
                    val matched = nodePersistenceRepository.getAllNodesOnce().firstOrNull {
                        (uTarget > 0L && it.num == uTarget) || it.id.equals(hexTarget, ignoreCase = true)
                    }
                    val record = TracerouteRecordEntity.fromDecodedTraceroute(
                        trace = trace,
                        targetNodeName = matched?.displayLongName ?: "",
                        targetShortName = matched?.displayShortName ?: ""
                    )
                    val insertedId = rfPlannerDatabase.tracerouteRecordDao().insertRecord(record)
                    _savedTracerouteRecords.tryEmit(record.copy(id = insertedId))
                }
            }
        }

        runtimeScope.launch {
            bleRepository.timedOutTracerouteEvents.collect { timeout ->
                runCatching {
                    val uTarget = MeshtasticBleParser.unsignedNodeNum(timeout.targetNodeNum)
                    val hexTarget = MeshtasticBleParser.formatNodeId(uTarget)
                    val matched = nodePersistenceRepository.getAllNodesOnce().firstOrNull {
                        (uTarget > 0L && it.num == uTarget) || it.id.equals(hexTarget, ignoreCase = true)
                    }
                    val record = TracerouteRecordEntity.fromTimedOutTraceroute(
                        requesterNodeNum = timeout.requesterNodeNum,
                        targetNodeNum = timeout.targetNodeNum,
                        targetNodeName = matched?.displayLongName ?: "",
                        targetShortName = matched?.displayShortName ?: "",
                        timestampMs = timeout.timestampMs,
                        roundTripMs = timeout.elapsedMs,
                        packetId = timeout.packetId
                    )
                    val insertedId = rfPlannerDatabase.tracerouteRecordDao().insertRecord(record)
                    _savedTracerouteRecords.tryEmit(record.copy(id = insertedId))
                }
            }
        }

        runtimeScope.launch {
            combine(
                bleRepository.uiState,
                notificationPrefsRepository.config,
                notificationPrefsRepository.bleAlertPreferences
            ) { bleState, notifConfig, alertPrefs ->
                Triple(bleState, notifConfig.enabled, alertPrefs)
            }.collectLatest { (bleState, enabled, alertPrefs) ->
                syncServiceFor(context, bleState.status, enabled)
                val nm = context.getSystemService(android.app.NotificationManager::class.java)
                if (nm != null) {
                    MeshBleForegroundService.evaluateAndDispatchDisconnectBanner(
                        context = context,
                        notificationManager = nm,
                        bleState = bleState,
                        alertPrefs = alertPrefs
                    )
                }
            }
        }

        runtimeScope.launch {
            combine(
                nodePersistenceRepository.observeAllNodes,
                notificationPrefsRepository.favoriteWatchdogConfig,
                notificationPrefsRepository.bleAlertPreferences
            ) { domainNodes, watchdogConfig, alertPrefs ->
                Triple(domainNodes, watchdogConfig, alertPrefs)
            }.collectLatest { (domainNodes, watchdogConfig, alertPrefs) ->
                if (!alertPrefs.muteAllAlerts && watchdogConfig.enabled && domainNodes.isNotEmpty()) {
                    val nm = context.getSystemService(android.app.NotificationManager::class.java)
                    if (nm != null) {
                        MeshBleForegroundService.evaluateAndDispatchFavoriteWatchdogs(
                            context = context,
                            notificationManager = nm,
                            nodes = domainNodes,
                            watchdogConfig = watchdogConfig,
                            alertPrefs = alertPrefs
                        )
                    }
                }
            }
        }

        runtimeScope.launch {
            commsRepository.incomingUnreadNotifications.collect { incoming ->
                val nm = context.getSystemService(android.app.NotificationManager::class.java) ?: return@collect
                val alertPrefs = notificationPrefsRepository.bleAlertPreferences.value
                val unreadForThread = runCatching {
                    commsRepository.getUnreadIncomingForConversation(incoming.conversationKey)
                }.getOrDefault(listOf(incoming))
                val allUnread = runCatching {
                    commsRepository.getAllUnreadIncomingMessages()
                }.getOrDefault(unreadForThread)
                val nodes = runCatching { nodePersistenceRepository.getAllNodesOnce() }.getOrDefault(emptyList())
                val channels = bleRepository.channels.value
                MeshMessageNotificationManager.postIncomingMessageNotification(
                    context = context,
                    notificationManager = nm,
                    conversationKey = incoming.conversationKey,
                    unreadMessagesForConversation = unreadForThread,
                    allUnreadMessages = allUnread,
                    nodes = nodes,
                    channels = channels,
                    alertPrefs = alertPrefs,
                    selfDisplayName = bleRepository.uiState.value.connectedShortName
                )
            }
        }

        runtimeScope.launch {
            commsRepository.conversationReadEvents.collect { conversationKey ->
                val nm = context.getSystemService(android.app.NotificationManager::class.java) ?: return@collect
                val remainingUnread = runCatching {
                    commsRepository.getAllUnreadIncomingMessages()
                }.getOrDefault(emptyList())
                val nodes = runCatching { nodePersistenceRepository.getAllNodesOnce() }.getOrDefault(emptyList())
                val channels = bleRepository.channels.value
                MeshMessageNotificationManager.cancelConversationNotification(
                    context = context,
                    notificationManager = nm,
                    conversationKey = conversationKey,
                    remainingUnreadMessages = remainingUnread,
                    nodes = nodes,
                    channels = channels
                )
            }
        }

        runtimeScope.launch {
            notificationPrefsRepository.bleAlertPreferences
                .map { it.muteAllAlerts || !it.messageNotificationsEnabled }
                .distinctUntilChanged()
                .collect { suppressed ->
                    if (suppressed) {
                        val nm = context.getSystemService(android.app.NotificationManager::class.java)
                        if (nm != null) {
                            val keys = commsRepository.conversationSummaries.value.map { it.conversationKey }
                            MeshMessageNotificationManager.cancelAllMessageNotifications(nm, keys)
                        }
                    }
                }
        }
    }

    private fun shutdown() {
        runCatching { runtimeScope.cancel() }
        runCatching { bleRepository.close() }
        runCatching { lemNetworkRepository.close() }
    }

    private fun syncServiceFor(
        ctx: Context,
        status: BleConnectionStatus,
        notificationsEnabled: Boolean
    ) {
        val shouldRunForeground = notificationsEnabled && isBackgroundStreamStatus(status)
        if (shouldRunForeground) {
            MeshBleForegroundService.startOrSync(ctx)
        } else {
            MeshBleForegroundService.stop(ctx)
        }
    }

    companion object {
        @Volatile
        private var instance: MeshAppRuntime? = null

        fun get(context: Context): MeshAppRuntime {
            val appCtx = context.applicationContext
            val existing = instance
            if (existing != null && existing.context === appCtx) {
                return existing
            }
            return synchronized(this) {
                val synced = instance
                if (synced != null && synced.context === appCtx) {
                    synced
                } else {
                    synced?.shutdown()
                    MeshAppRuntime(appCtx).also { instance = it }
                }
            }
        }

        fun syncForegroundServiceFromRepository(ctx: Context, status: BleConnectionStatus) {
            val runtime = instance ?: return
            runtime.syncServiceFor(
                ctx = ctx,
                status = status,
                notificationsEnabled = runtime.notificationPrefsRepository.config.value.enabled
            )
        }

        internal fun isBackgroundStreamStatus(status: BleConnectionStatus): Boolean =
            status == BleConnectionStatus.CONNECTING ||
                status == BleConnectionStatus.SYNCING ||
                status == BleConnectionStatus.CONNECTED ||
                status == BleConnectionStatus.RECONNECTING
    }
}
