package us.lemesh.nodedb.network

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class LemMqttTransportKind { TLS_8883, WSS_8084 }

data class LemNetworkPrefsState(
    val promptCompleted: Boolean = false,
    val transport: LemMqttTransportKind = LemMqttTransportKind.TLS_8883,
    val mqttHost: String = LemNetworkDefaults.MQTT_HOST,
    val topicRoot: String = LemNetworkDefaults.MQTT_TOPIC_ROOT,
    val apiBaseUrl: String = LemNetworkDefaults.WEBSITE_URL,
    val fallbackApiBaseUrl: String = LemNetworkDefaults.PREVIEW_WEBSITE_URL,
    val meshUplinkEnabled: Boolean = false,
    val coverageUploadEnabled: Boolean = false,
    val tracerouteUploadEnabled: Boolean = false,
    val neighborsUploadEnabled: Boolean = false,
    val statusUploadEnabled: Boolean = false,
    val subscribeNetworkEnabled: Boolean = true,
    val showCommunityCoverage: Boolean = true,
    val customNetworkLabel: String = LemNetworkDefaults.NETWORK_NAME
) {
    val anyAppUploadEnabled: Boolean
        get() = coverageUploadEnabled || tracerouteUploadEnabled || neighborsUploadEnabled || statusUploadEnabled
}

class LemNetworkPrefs(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<LemNetworkPrefsState> = _state.asStateFlow()

    fun update(transform: (LemNetworkPrefsState) -> LemNetworkPrefsState) {
        val next = transform(_state.value)
        persist(next)
        _state.value = next
    }

    fun markPromptCompleted() = update { it.copy(promptCompleted = true) }

    private fun load(): LemNetworkPrefsState = LemNetworkPrefsState(
        promptCompleted = prefs.getBoolean(KEY_PROMPT, false),
        transport = runCatching {
            LemMqttTransportKind.valueOf(prefs.getString(KEY_TRANSPORT, LemMqttTransportKind.TLS_8883.name)!!)
        }.getOrDefault(LemMqttTransportKind.TLS_8883),
        mqttHost = prefs.getString(KEY_HOST, LemNetworkDefaults.MQTT_HOST) ?: LemNetworkDefaults.MQTT_HOST,
        topicRoot = prefs.getString(KEY_ROOT, LemNetworkDefaults.MQTT_TOPIC_ROOT) ?: LemNetworkDefaults.MQTT_TOPIC_ROOT,
        apiBaseUrl = prefs.getString(KEY_API, LemNetworkDefaults.WEBSITE_URL) ?: LemNetworkDefaults.WEBSITE_URL,
        fallbackApiBaseUrl = prefs.getString(KEY_API_FALLBACK, LemNetworkDefaults.PREVIEW_WEBSITE_URL)
            ?: LemNetworkDefaults.PREVIEW_WEBSITE_URL,
        meshUplinkEnabled = prefs.getBoolean(KEY_UPLINK_MESH, false),
        coverageUploadEnabled = prefs.getBoolean(KEY_UPLINK_COVERAGE, false),
        tracerouteUploadEnabled = prefs.getBoolean(KEY_UPLINK_TRACE, false),
        neighborsUploadEnabled = prefs.getBoolean(KEY_UPLINK_NEIGHBORS, false),
        statusUploadEnabled = prefs.getBoolean(KEY_UPLINK_STATUS, false),
        subscribeNetworkEnabled = prefs.getBoolean(KEY_SUBSCRIBE, true),
        showCommunityCoverage = prefs.getBoolean(KEY_COVERAGE_LAYER, true),
        customNetworkLabel = prefs.getString(KEY_LABEL, LemNetworkDefaults.NETWORK_NAME)
            ?: LemNetworkDefaults.NETWORK_NAME
    )

    private fun persist(state: LemNetworkPrefsState) {
        prefs.edit()
            .putBoolean(KEY_PROMPT, state.promptCompleted)
            .putString(KEY_TRANSPORT, state.transport.name)
            .putString(KEY_HOST, state.mqttHost)
            .putString(KEY_ROOT, state.topicRoot)
            .putString(KEY_API, state.apiBaseUrl)
            .putString(KEY_API_FALLBACK, state.fallbackApiBaseUrl)
            .putBoolean(KEY_UPLINK_MESH, state.meshUplinkEnabled)
            .putBoolean(KEY_UPLINK_COVERAGE, state.coverageUploadEnabled)
            .putBoolean(KEY_UPLINK_TRACE, state.tracerouteUploadEnabled)
            .putBoolean(KEY_UPLINK_NEIGHBORS, state.neighborsUploadEnabled)
            .putBoolean(KEY_UPLINK_STATUS, state.statusUploadEnabled)
            .putBoolean(KEY_SUBSCRIBE, state.subscribeNetworkEnabled)
            .putBoolean(KEY_COVERAGE_LAYER, state.showCommunityCoverage)
            .putString(KEY_LABEL, state.customNetworkLabel)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "lemesh_network_prefs"
        private const val KEY_PROMPT = "prompt_completed"
        private const val KEY_TRANSPORT = "transport"
        private const val KEY_HOST = "mqtt_host"
        private const val KEY_ROOT = "topic_root"
        private const val KEY_API = "api_base"
        private const val KEY_API_FALLBACK = "api_fallback"
        private const val KEY_UPLINK_MESH = "uplink_mesh"
        private const val KEY_UPLINK_COVERAGE = "uplink_coverage"
        private const val KEY_UPLINK_TRACE = "uplink_trace"
        private const val KEY_UPLINK_NEIGHBORS = "uplink_neighbors"
        private const val KEY_UPLINK_STATUS = "uplink_status"
        private const val KEY_SUBSCRIBE = "subscribe_network"
        private const val KEY_COVERAGE_LAYER = "coverage_layer"
        private const val KEY_LABEL = "network_label"
    }
}
