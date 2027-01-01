package us.lemesh.nodedb.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.util.Log
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.meshtastic.proto.MeshPacket
import us.lemesh.nodedb.BuildConfig
import us.lemesh.nodedb.data.DecodedTraceroute
import us.lemesh.nodedb.data.LiveTelemetryUpdate
import us.lemesh.nodedb.data.NeighborLinkTelemetry
import us.lemesh.nodedb.data.SurveyTrailPoint
import java.util.UUID

class LemNetworkRepository(
    context: Context,
    private val credentialStore: LemCredentialStore = createLemCredentialStore(context),
    private val prefs: LemNetworkPrefs = LemNetworkPrefs(context),
    private val queueStore: LemQueueStore = LemFileQueueStore(context),
    private val api: LemReadApiClient = LemReadApiClient(
        primaryBase = { prefs.state.value.apiBaseUrl },
        fallbackBase = { prefs.state.value.fallbackApiBaseUrl }
    ),
    private val scope: CoroutineScope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, error ->
            Log.w(TAG, "Lake Effect network work failed", error)
        }
    ),
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val appContext = context.applicationContext
    private val queue = LemOfflineQueue(clockMs = clockMs)
    private val coverageBatcher = LemCoverageBatcher(clockMs = clockMs)
    private val deduper = LemPacketDeduper(clockMs = clockMs)
    private val sessionMutex = Mutex()

    private val _uiState = MutableStateFlow(
        LemNetworkUiState(
            hasCredentials = credentialStore.hasCredentials(),
            username = credentialStore.load()?.username.orEmpty(),
            showCredentialPrompt = !prefs.state.value.promptCompleted && !credentialStore.hasCredentials(),
            prefs = prefs.state.value
        )
    )
    val uiState: StateFlow<LemNetworkUiState> = _uiState.asStateFlow()

    private val _incomingUpdates = MutableSharedFlow<List<LiveTelemetryUpdate>>(extraBufferCapacity = 32)
    val incomingUpdates: SharedFlow<List<LiveTelemetryUpdate>> = _incomingUpdates.asSharedFlow()

    private val _incomingTextMessages =
        MutableSharedFlow<us.lemesh.nodedb.data.IncomingTextMessageEvent>(extraBufferCapacity = 32)
    val incomingTextMessages: SharedFlow<us.lemesh.nodedb.data.IncomingTextMessageEvent> =
        _incomingTextMessages.asSharedFlow()

    private val _decodedTracerouteEvents =
        MutableSharedFlow<us.lemesh.nodedb.data.DecodedTraceroute>(extraBufferCapacity = 16)
    val decodedTracerouteEvents: SharedFlow<us.lemesh.nodedb.data.DecodedTraceroute> =
        _decodedTracerouteEvents.asSharedFlow()

    private val _incomingLinks =
        MutableSharedFlow<List<us.lemesh.nodedb.data.NeighborEdgeEntity>>(extraBufferCapacity = 8)
    val incomingLinks: SharedFlow<List<us.lemesh.nodedb.data.NeighborEdgeEntity>> =
        _incomingLinks.asSharedFlow()

    private val _incomingApiTraceroutes =
        MutableSharedFlow<us.lemesh.nodedb.data.DecodedTraceroute>(extraBufferCapacity = 16)
    val incomingApiTraceroutes: SharedFlow<us.lemesh.nodedb.data.DecodedTraceroute> =
        _incomingApiTraceroutes.asSharedFlow()

    @Volatile private var session: LemMqttSession? = null
    private var loopJob: Job? = null
    private var apiJob: Job? = null
    private var lastStatusPublishMs = 0L
    private var lastNeighborPublishMs = 0L
    private var myNodeNum: Long? = null
    private var channels: List<LemChannelUplinkSetting> = emptyList()
    private var radioMqtt = LemRadioMqttState()
    private var lastRfHeardMs = HashMap<String, Long>()
    private val coverageCache = LinkedHashMap<String, List<LemCoverageCell>>()
    private var coverageJob: Job? = null
    @Volatile private var lastCoverageBbox: DoubleArray? = null

    init {
        queue.replaceAll(queueStore.load())
        _uiState.update { it.copy(queueSize = queue.size()) }
        scope.launch {
            prefs.state.collect { p ->
                _uiState.update { it.copy(prefs = p) }
            }
        }
        if (credentialStore.hasCredentials()) {
            start()
        }
        val robolectric = android.os.Build.FINGERPRINT.contains("robolectric", ignoreCase = true)
        if (!robolectric || LemApiRuntimeFlags.forceApiPoll) {
            startApiPoll()
        }
    }

    fun saveCredentials(username: String, password: String) {
        val user = username.trim()
        if (user.isBlank() || password.isBlank()) {
            _uiState.update { it.copy(lastError = "Enter the MQTT username and password issued for you.") }
            return
        }
        credentialStore.save(LemMqttCredentials(user, password))
        prefs.markPromptCompleted()
        _uiState.update {
            it.copy(
                hasCredentials = true,
                username = user,
                showCredentialPrompt = false,
                lastError = null
            )
        }
        start()
    }

    fun dismissPrompt() {
        prefs.markPromptCompleted()
        _uiState.update { it.copy(showCredentialPrompt = false) }
    }

    fun signOut() {
        stopSession()
        credentialStore.clear()
        queue.clear()
        queueStore.save(emptyList())
        _uiState.update {
            it.copy(
                status = LemConnectionStatus.SIGNED_OUT,
                hasCredentials = false,
                username = "",
                lastError = null,
                lastTestResult = null,
                queueSize = 0
            )
        }
    }

    fun updatePrefs(transform: (LemNetworkPrefsState) -> LemNetworkPrefsState) {
        prefs.update(transform)
    }

    fun start() {
        if (!credentialStore.hasCredentials()) return
        if (loopJob?.isActive == true) return
        loopJob = scope.launch { runSessionLoop() }
    }

    fun testConnection(username: String? = null, password: String? = null) {
        scope.launch {
            val creds = if (!username.isNullOrBlank() && !password.isNullOrBlank()) {
                LemMqttCredentials(username.trim(), password)
            } else {
                credentialStore.load()
            }
            if (creds == null || !creds.isPresent) {
                _uiState.update { it.copy(lastTestResult = "Enter MQTT credentials first.") }
                return@launch
            }
            val p = prefs.state.value
            val probe = LemMqttSession(appContext, p.mqttHost, p.transport, creds.username, creds.password)
            val result = runCatching {
                probe.connectAndSubscribe(p.topicRoot)
                "Connected to ${p.mqttHost} over ${if (p.transport == LemMqttTransportKind.TLS_8883) "TLS 8883" else "WSS 8084"} and subscribed to ${LemMqttTopics.subscribeFilter(p.topicRoot)}."
            }.getOrElse { err ->
                err.message ?: "Connection test failed."
            }
            probe.close()
            _uiState.update { it.copy(lastTestResult = result) }
        }
    }

    fun onRadioIdentity(nodeNum: Long?) {
        myNodeNum = nodeNum
    }

    fun onChannels(settings: List<LemChannelUplinkSetting>) {
        channels = settings
    }

    fun onRadioMqtt(state: LemRadioMqttState) {
        radioMqtt = state
    }

    fun onBleMeshPacket(packet: MeshPacket, channelIndex: Int) {
        val fromNum = packet.from.toLong() and 0xFFFFFFFFL
        val key = LemServiceEnvelope.packetIdKey(packet)
        lastRfHeardMs[LemNodeIds.format(fromNum)] = clockMs()
        deduper.shouldAccept(key, viaNetwork = false)
        val prefsState = prefs.state.value
        val cadence = currentCadence()
        if (!cadence.allowMeshUplink) return
        val heard = LemHeardPacket(
            packetId = packet.id,
            fromNodeNum = fromNum,
            channelIndex = channelIndex,
            viaMqtt = packet.via_mqtt
        )
        if (!LemUplinkPolicy.shouldUplinkMeshPacket(heard, channels, radioMqtt, prefsState.meshUplinkEnabled)) {
            return
        }
        val gatewayNum = myNodeNum ?: return
        val gatewayId = LemNodeIds.format(gatewayNum)
        val channelName = LemUplinkPolicy.channelNameForPacket(channelIndex, channels)
        val topic = LemMqttTopics.meshUplink(channelName, gatewayId, prefsState.topicRoot)
        val payload = LemServiceEnvelope.encode(packet, channelName, gatewayId)
        enqueue(topic, payload, retained = false)
        maybeRecordPassiveCoverage(packet, channelName)
    }

    fun onNetworkEnvelope(topic: String, payload: ByteArray) {
        if (!LemMqttTopics.isMeshEnvelopeTopic(topic, prefs.state.value.topicRoot) &&
            !topic.contains("/2/e/")
        ) {
            return
        }
        val envelope = LemServiceEnvelope.decode(payload) ?: return
        val decrypted = envelope.copy(
            packet = us.lemesh.nodedb.data.MeshtasticPacketDecryptor.decryptIfNeeded(envelope.packet)
        )
        val key = LemServiceEnvelope.packetIdKey(decrypted.packet)
        if (!deduper.shouldAccept(key, viaNetwork = true)) return
        val fromId = LemNodeIds.format(decrypted.packet.from.toLong() and 0xFFFFFFFFL)
        val rfAt = lastRfHeardMs[fromId] ?: 0L
        val updates = LemEnvelopeDecoder.toLiveUpdates(decrypted, myNodeNum).map { upd ->
            if (clockMs() - rfAt < 15 * 60_000L) upd.copy(viaMqtt = false) else upd.copy(viaMqtt = true)
        }
        us.lemesh.nodedb.data.MeshtasticBleParser.decodeIncomingTextMessage(decrypted.packet)?.let { event ->
            scope.launch { _incomingTextMessages.emit(event) }
        }
        us.lemesh.nodedb.data.MeshtasticBleParser.decodeTracerouteFromPacket(decrypted.packet, myNodeNum)?.let { trace ->
            scope.launch { _decodedTracerouteEvents.emit(trace) }
        }
        if (updates.isNotEmpty()) {
            scope.launch { _incomingUpdates.emit(updates) }
            _uiState.update { it.copy(packetsReceived = it.packetsReceived + 1) }
        } else {
            _uiState.update { it.copy(packetsReceived = it.packetsReceived + 1) }
        }
    }

    fun onDriveTestPoint(point: SurveyTrailPoint, heardFrom: String?, channel: String) {
        if (!prefs.state.value.coverageUploadEnabled) return
        val from = LemNodeIds.normalize(heardFrom) ?: return
        val snr = point.snrDb ?: return
        val rssi = point.rssiDbm ?: return
        val coverage = LemCoveragePoint(
            ts = LemAppPayloads.isoUtc(point.timestampMs),
            lat = point.latitude,
            lon = point.longitude,
            alt = point.altitudeMeters?.toDouble(),
            accM = point.accuracyMeters?.toDouble(),
            heardFrom = from,
            snr = snr,
            rssi = rssi,
            hops = point.hopsUsed,
            channel = channel
        )
        val flushed = coverageBatcher.add(coverage, currentCadence().coverageBatchMaxMs)
        if (flushed != null) publishCoverage(flushed)
    }

    fun onTraceroute(trace: DecodedTraceroute) {
        if (!prefs.state.value.tracerouteUploadEnabled) return
        val reporter = myNodeNum?.let { LemNodeIds.format(it) } ?: return
        val user = credentialStore.load()?.username ?: return
        val forward = trace.forwardHops.mapNotNull { hop ->
            val node = LemNodeIds.format(hop.toNodeNum.toLong() and 0xFFFFFFFFL)
            val snr = hop.snrDb?.toDouble() ?: return@mapNotNull null
            LemTracerouteHop(node, snr)
        }
        val back = trace.returnHops.mapNotNull { hop ->
            val node = LemNodeIds.format(hop.toNodeNum.toLong() and 0xFFFFFFFFL)
            val snr = hop.snrDb?.toDouble() ?: return@mapNotNull null
            LemTracerouteHop(node, snr)
        }
        val json = LemAppPayloads.traceroute(
            ts = LemAppPayloads.isoUtc(clockMs()),
            appVersion = BuildConfig.VERSION_NAME,
            reporter = reporter,
            target = LemNodeIds.format(trace.responderNodeNum.toLong() and 0xFFFFFFFFL),
            forward = forward,
            back = back,
            durationMs = trace.roundTripMs ?: 0L
        )
        enqueue(LemMqttTopics.appTopic(user, AppTopicKind.TRACEROUTE), json.toByteArray(Charsets.UTF_8), retained = false)
    }

    fun onNeighbors(nodeId: String, neighbors: List<NeighborLinkTelemetry>) {
        if (!prefs.state.value.neighborsUploadEnabled) return
        val now = clockMs()
        if (now - lastNeighborPublishMs < currentCadence().neighborIntervalMs) return
        val reporter = myNodeNum?.let { LemNodeIds.format(it) } ?: return
        val user = credentialStore.load()?.username ?: return
        val json = LemAppPayloads.neighbors(
            ts = LemAppPayloads.isoUtc(now),
            appVersion = BuildConfig.VERSION_NAME,
            reporter = reporter,
            node = LemNodeIds.normalize(nodeId) ?: nodeId,
            neighbors = neighbors.map {
                LemNeighborEntry(
                    node = LemNodeIds.normalize(it.neighborId) ?: it.neighborId,
                    snr = it.snrDb,
                    lastRx = it.lastRxTime
                )
            }
        )
        lastNeighborPublishMs = now
        enqueue(LemMqttTopics.appTopic(user, AppTopicKind.NEIGHBORS), json.toByteArray(Charsets.UTF_8), retained = false)
    }

    fun onLocalStatus(battery: Int?, voltage: Double?, chUtil: Double?, airUtilTx: Double?, uptime: Long?) {
        if (!prefs.state.value.statusUploadEnabled) return
        val now = clockMs()
        if (now - lastStatusPublishMs < currentCadence().statusIntervalMs) return
        val reporter = myNodeNum?.let { LemNodeIds.format(it) } ?: return
        val user = credentialStore.load()?.username ?: return
        val json = LemAppPayloads.status(
            ts = LemAppPayloads.isoUtc(now),
            appVersion = BuildConfig.VERSION_NAME,
            reporter = reporter,
            battery = battery,
            voltage = voltage,
            chUtil = chUtil,
            airUtilTx = airUtilTx,
            uptime = uptime
        )
        lastStatusPublishMs = now
        enqueue(LemMqttTopics.appTopic(user, AppTopicKind.STATUS), json.toByteArray(Charsets.UTF_8), retained = false)
    }

    fun refreshApi(bbox: DoubleArray? = null) {
        scope.launch { pollApi(bbox) }
    }

    fun requestCoverageBbox(west: Double, south: Double, east: Double, north: Double) {
        if (!west.isFinite() || !south.isFinite() || !east.isFinite() || !north.isFinite()) return
        if (east <= west || north <= south) return
        lastCoverageBbox = doubleArrayOf(west, south, east, north)
        coverageJob?.cancel()
        coverageJob = scope.launch {
            delay(450)
            loadCoverage(west, south, east, north)
        }
    }

    private fun startApiPoll() {
        if (apiJob?.isActive == true) return
        apiJob = scope.launch {
            while (isActive) {
                pollApi(null)
                delay(currentCadence().apiPollIntervalMs)
            }
        }
    }

    private suspend fun pollApi(bbox: DoubleArray?) {
        try {
            val snap = runCatching { api.fetchNetworkSnapshot() }.getOrNull()
            val health = snap?.health ?: runCatching { api.fetchHealth() }.getOrNull()
            val box = bbox ?: lastCoverageBbox ?: doubleArrayOf(-80.6, 41.8, -79.6, 42.4)
            loadCoverage(box[0], box[1], box[2], box[3])
            val nodes = snap?.nodes.orEmpty().toMutableList()
            nodes.take(8).forEach { node ->
                val id = node.nodeId.ifBlank { return@forEach }
                val telem = runCatching { api.fetchTelemetry(id, "device") }.getOrNull()
                    ?.let { body -> runCatching { LemReadApiParser.parseTelemetryUpdate(body) }.getOrNull() }
                if (telem != null) nodes.add(telem)
            }
            if (nodes.isNotEmpty()) {
                _incomingUpdates.emit(nodes)
            }
            val since = java.time.Instant.ofEpochMilli(clockMs() - 24L * 60L * 60L * 1000L).toString()
            val linksBody = runCatching { api.fetchLinks(since) }.getOrNull()
            val links = linksBody?.let { body ->
                runCatching { LemReadApiParser.parseLinks(body) }.getOrDefault(emptyList())
            }.orEmpty()
            if (links.isNotEmpty()) _incomingLinks.emit(links)
            val traces = runCatching { api.fetchTraceroutes(limit = 20) }.getOrNull()
                ?.let { body -> runCatching { LemReadApiParser.parseTraceroutes(body) }.getOrDefault(emptyList()) }
                .orEmpty()
            traces.forEach { _incomingApiTraceroutes.emit(it) }
            _uiState.update {
                it.copy(
                    health = health ?: it.health,
                    apiSource = snap?.source ?: it.apiSource
                )
            }
        } catch (error: Throwable) {
            Log.w(TAG, "Website backfill failed", error)
        }
    }

    private suspend fun loadCoverage(west: Double, south: Double, east: Double, north: Double) {
        val key = listOf(west, south, east, north).joinToString(",") { String.format(java.util.Locale.US, "%.2f", it) }
        val cached = coverageCache[key]
        val coverage = cached ?: runCatching { api.fetchCoverage(west, south, east, north, 8) }
            .onFailure { Log.w(TAG, "Coverage fetch failed", it) }
            .getOrDefault(emptyList())
        if (cached == null && coverage.isNotEmpty()) {
            coverageCache[key] = coverage
            if (coverageCache.size > 24) {
                val oldest = coverageCache.keys.first()
                coverageCache.remove(oldest)
            }
        }
        if (coverage.isNotEmpty()) {
            _uiState.update { it.copy(coverageCells = coverage) }
        }
    }

    private suspend fun runSessionLoop() {
        var backoff = 2_000L
        while (scope.isActive && credentialStore.hasCredentials()) {
            val cadence = currentCadence()
            _uiState.update { it.copy(cadenceReason = cadence.reason) }
            if (!cadence.allowMqttSession) {
                _uiState.update {
                    it.copy(
                        status = LemConnectionStatus.ERROR,
                        lastError = when (cadence.reason) {
                            "offline" -> "No network connection. MQTT paused."
                            else -> it.lastError
                        }
                    )
                }
                delay(5_000L)
                continue
            }
            val creds = credentialStore.load() ?: break
            val p = prefs.state.value
            _uiState.update { it.copy(status = LemConnectionStatus.CONNECTING, lastError = null) }
            val mqtt = LemMqttSession(appContext, p.mqttHost, p.transport, creds.username, creds.password)
            try {
                mqtt.connectAndSubscribe(p.topicRoot)
                sessionMutex.withLock { session = mqtt }
                backoff = 2_000L
                _uiState.update { it.copy(status = LemConnectionStatus.CONNECTED, lastError = null) }
                var lastPing = clockMs()
                while (scope.isActive && credentialStore.hasCredentials()) {
                    flushQueue(mqtt)
                    coverageBatcher.flushIfReady(currentCadence().coverageBatchMaxMs)?.let { publishCoverage(it) }
                    val incoming = mqtt.readIncoming(1_000)
                    if (incoming != null && prefs.state.value.subscribeNetworkEnabled) {
                        onNetworkEnvelope(incoming.topic, incoming.payload)
                    }
                    if (clockMs() - lastPing >= 30_000L) {
                        mqtt.ping()
                        lastPing = clockMs()
                    }
                }
            } catch (t: Throwable) {
                val msg = redact(t.message ?: t.javaClass.simpleName, creds)
                _uiState.update { it.copy(status = LemConnectionStatus.ERROR, lastError = msg) }
            } finally {
                mqtt.close()
                sessionMutex.withLock { if (session === mqtt) session = null }
            }
            delay(backoff)
            backoff = (backoff * 2).coerceAtMost(30_000L)
        }
    }

    private suspend fun flushQueue(mqtt: LemMqttSession) {
        while (true) {
            val next = queue.peekReady() ?: break
            try {
                mqtt.publish(next.topic, next.payload, qos = next.qos, retained = next.retained)
                queue.markSuccess(next.id)
                queueStore.save(queue.snapshot())
                _uiState.update { it.copy(packetsPublished = it.packetsPublished + 1, queueSize = queue.size()) }
            } catch (t: Throwable) {
                queue.markFailure(next.id)
                queueStore.save(queue.snapshot())
                _uiState.update {
                    it.copy(
                        lastError = redact(t.message ?: "Publish failed", credentialStore.load()),
                        queueSize = queue.size()
                    )
                }
                throw t
            }
        }
    }

    private fun enqueue(topic: String, payload: ByteArray, retained: Boolean) {
        val user = credentialStore.load()?.username ?: return
        if (!LemMqttAcl.canPublish(topic, user, prefs.state.value.topicRoot)) {
            _uiState.update { it.copy(lastError = LemMqttStatusMessages.publishDenied(topic)) }
            return
        }
        queue.enqueue(
            LemQueuedMessage(
                id = UUID.randomUUID().toString(),
                topic = topic,
                payload = payload,
                qos = 1,
                retained = retained,
                enqueuedAtMs = clockMs()
            )
        )
        queueStore.save(queue.snapshot())
        _uiState.update { it.copy(queueSize = queue.size()) }
    }

    private fun publishCoverage(points: List<LemCoveragePoint>) {
        if (!prefs.state.value.coverageUploadEnabled) return
        if (!currentCadence().allowAppUploads) return
        val reporter = myNodeNum?.let { LemNodeIds.format(it) } ?: return
        val user = credentialStore.load()?.username ?: return
        val json = LemAppPayloads.coverage(
            ts = LemAppPayloads.isoUtc(clockMs()),
            appVersion = BuildConfig.VERSION_NAME,
            reporter = reporter,
            points = points
        )
        enqueue(LemMqttTopics.appTopic(user, AppTopicKind.COVERAGE), json.toByteArray(Charsets.UTF_8), retained = false)
    }

    private fun maybeRecordPassiveCoverage(packet: MeshPacket, channel: String) {
        if (!prefs.state.value.coverageUploadEnabled) return
        val snr = LemSnr.packetRxSnrDb(packet.rx_snr) ?: return
        val rssi = packet.rx_rssi.takeIf { it != 0 } ?: return
        // Passive coverage needs a phone/radio position; drive-test path supplies lat/lon.
        // Skip if we do not have coordinates on this packet.
    }

    private fun currentCadence(): LemCadenceDecision {
        val p = prefs.state.value
        return LemPublishCadence.decide(
            signedIn = credentialStore.hasCredentials(),
            power = readPower(),
            meshUplinkOptIn = p.meshUplinkEnabled,
            anyAppUploadOptIn = p.anyAppUploadEnabled
        )
    }

    private fun readPower(): LemDevicePowerState {
        val bm = appContext.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val pct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val charging = bm?.isCharging == true
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val network = cm?.activeNetwork
        val caps = network?.let { cm.getNetworkCapabilities(it) }
        val metering = when {
            caps == null -> LemNetworkMetering.OFFLINE
            cm.isActiveNetworkMetered -> LemNetworkMetering.METERED
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) -> LemNetworkMetering.UNMETERED
            else -> LemNetworkMetering.OFFLINE
        }
        return LemDevicePowerState(batteryPercent = pct, charging = charging, metering = metering)
    }

    fun close() {
        apiJob?.cancel()
        apiJob = null
        coverageJob?.cancel()
        coverageJob = null
        stopSession()
        scope.cancel()
    }

    private fun stopSession() {
        loopJob?.cancel()
        loopJob = null
        session?.close()
        session = null
    }

    companion object {
        private const val TAG = "LemNetwork"
    }

    private fun redact(raw: String, creds: LemMqttCredentials?): String {
        var sanitized = raw
        creds?.password?.takeIf { it.isNotBlank() }?.let { sanitized = sanitized.replace(it, "••••") }
        creds?.username?.takeIf { it.isNotBlank() }?.let { sanitized = sanitized.replace(it, "[user]") }
        return sanitized.take(220)
    }
}
