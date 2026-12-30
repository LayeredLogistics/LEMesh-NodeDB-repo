package us.lemesh.nodedb.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class WidgetFavoriteTelemetry(
    val nodeNum: Int? = null,
    val name: String = "No favorite selected",
    val batteryPercent: Int? = null,
    val voltage: Double? = null,
    val snrDb: Double? = null,
    val rssiDbm: Int? = null,
    val temperatureC: Double? = null,
    val humidityPercent: Double? = null,
    val pressureHpa: Double? = null
)

data class WidgetSnapshot(
    val nodesHeard: Int = 0,
    val onlineCount: Int = 0,
    val lastPacketMs: Long = 0L,
    val bleStatus: String = "Offline",
    val driveTestRecording: Boolean = false,
    val favorite: WidgetFavoriteTelemetry = WidgetFavoriteTelemetry(),
    val channelUtilSamples: List<Float> = emptyList(),
    val latestChannelUtil: Float? = null,
    val latestAirUtilTx: Float? = null,
    val updatedAtMs: Long = 0L
)

/**
 * Process-wide widget snapshot. Updated from existing BLE/MQTT sync paths and read by
 * Glance widgets. No independent radio polling.
 */
class WidgetSnapshotStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun read(): WidgetSnapshot {
        val samples = prefs.getString(KEY_CHUTIL, "[]").orEmpty()
        val parsedSamples = runCatching {
            val arr = JSONArray(samples)
            buildList {
                for (i in 0 until arr.length()) {
                    add(arr.optDouble(i).toFloat())
                }
            }
        }.getOrDefault(emptyList())
        return WidgetSnapshot(
            nodesHeard = prefs.getInt(KEY_NODES, 0),
            onlineCount = prefs.getInt(KEY_ONLINE, 0),
            lastPacketMs = prefs.getLong(KEY_LAST_PACKET, 0L),
            bleStatus = prefs.getString(KEY_BLE, "Offline") ?: "Offline",
            driveTestRecording = prefs.getBoolean(KEY_DRIVE, false),
            favorite = WidgetFavoriteTelemetry(
                nodeNum = prefs.getInt(KEY_FAV_NUM, Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE },
                name = prefs.getString(KEY_FAV_NAME, "No favorite selected") ?: "No favorite selected",
                batteryPercent = prefs.getInt(KEY_FAV_BATT, Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE },
                voltage = prefs.getFloat(KEY_FAV_VOLT, Float.NaN).takeIf { it.isFinite() }?.toDouble(),
                snrDb = prefs.getFloat(KEY_FAV_SNR, Float.NaN).takeIf { it.isFinite() }?.toDouble(),
                rssiDbm = prefs.getInt(KEY_FAV_RSSI, Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE },
                temperatureC = prefs.getFloat(KEY_FAV_TEMP, Float.NaN).takeIf { it.isFinite() }?.toDouble(),
                humidityPercent = prefs.getFloat(KEY_FAV_HUM, Float.NaN).takeIf { it.isFinite() }?.toDouble(),
                pressureHpa = prefs.getFloat(KEY_FAV_PRESS, Float.NaN).takeIf { it.isFinite() }?.toDouble()
            ),
            channelUtilSamples = parsedSamples,
            latestChannelUtil = prefs.getFloat(KEY_CHUTIL_LATEST, Float.NaN).takeIf { it.isFinite() },
            latestAirUtilTx = prefs.getFloat(KEY_AIRUTIL, Float.NaN).takeIf { it.isFinite() },
            updatedAtMs = prefs.getLong(KEY_UPDATED, 0L)
        )
    }

    fun write(snapshot: WidgetSnapshot) {
        val arr = JSONArray()
        snapshot.channelUtilSamples.takeLast(24).forEach { arr.put(it.toDouble()) }
        prefs.edit()
            .putInt(KEY_NODES, snapshot.nodesHeard)
            .putInt(KEY_ONLINE, snapshot.onlineCount)
            .putLong(KEY_LAST_PACKET, snapshot.lastPacketMs)
            .putString(KEY_BLE, snapshot.bleStatus)
            .putBoolean(KEY_DRIVE, snapshot.driveTestRecording)
            .putInt(KEY_FAV_NUM, snapshot.favorite.nodeNum ?: Int.MIN_VALUE)
            .putString(KEY_FAV_NAME, snapshot.favorite.name)
            .putInt(KEY_FAV_BATT, snapshot.favorite.batteryPercent ?: Int.MIN_VALUE)
            .putFloat(KEY_FAV_VOLT, snapshot.favorite.voltage?.toFloat() ?: Float.NaN)
            .putFloat(KEY_FAV_SNR, snapshot.favorite.snrDb?.toFloat() ?: Float.NaN)
            .putInt(KEY_FAV_RSSI, snapshot.favorite.rssiDbm ?: Int.MIN_VALUE)
            .putFloat(KEY_FAV_TEMP, snapshot.favorite.temperatureC?.toFloat() ?: Float.NaN)
            .putFloat(KEY_FAV_HUM, snapshot.favorite.humidityPercent?.toFloat() ?: Float.NaN)
            .putFloat(KEY_FAV_PRESS, snapshot.favorite.pressureHpa?.toFloat() ?: Float.NaN)
            .putString(KEY_CHUTIL, arr.toString())
            .putFloat(KEY_CHUTIL_LATEST, snapshot.latestChannelUtil ?: Float.NaN)
            .putFloat(KEY_AIRUTIL, snapshot.latestAirUtilTx ?: Float.NaN)
            .putLong(KEY_UPDATED, snapshot.updatedAtMs)
            .apply()
    }

    fun configuredFavoriteNodeNum(appWidgetId: Int? = null): Int? {
        if (appWidgetId != null) {
            val key = widgetFavoriteKey(appWidgetId)
            if (prefs.contains(key)) {
                return prefs.getInt(key, Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE }
            }
        }
        val value = prefs.getInt(KEY_CONFIG_FAV, Int.MIN_VALUE)
        return value.takeIf { it != Int.MIN_VALUE }
    }

    fun setConfiguredFavoriteNodeNum(nodeNum: Int?, appWidgetId: Int? = null) {
        val editor = prefs.edit().putInt(KEY_CONFIG_FAV, nodeNum ?: Int.MIN_VALUE)
        if (appWidgetId != null) {
            editor.putInt(widgetFavoriteKey(appWidgetId), nodeNum ?: Int.MIN_VALUE)
        }
        editor.apply()
    }

    fun favoriteForWidget(appWidgetId: Int): WidgetFavoriteTelemetry? {
        val raw = prefs.getString(widgetTelemetryKey(appWidgetId), null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            WidgetFavoriteTelemetry(
                nodeNum = obj.optInt("nodeNum", Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE },
                name = obj.optString("name", "No favorite selected"),
                batteryPercent = obj.optInt("battery", Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE },
                voltage = obj.optDouble("voltage", Double.NaN).takeIf { it.isFinite() },
                snrDb = obj.optDouble("snr", Double.NaN).takeIf { it.isFinite() },
                rssiDbm = obj.optInt("rssi", Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE },
                temperatureC = obj.optDouble("temp", Double.NaN).takeIf { it.isFinite() },
                humidityPercent = obj.optDouble("humidity", Double.NaN).takeIf { it.isFinite() },
                pressureHpa = obj.optDouble("pressure", Double.NaN).takeIf { it.isFinite() }
            )
        }.getOrNull()
    }

    fun writeFavoriteForWidget(appWidgetId: Int, favorite: WidgetFavoriteTelemetry) {
        val obj = JSONObject()
            .put("nodeNum", favorite.nodeNum ?: Int.MIN_VALUE)
            .put("name", favorite.name)
            .put("battery", favorite.batteryPercent ?: Int.MIN_VALUE)
            .put("rssi", favorite.rssiDbm ?: Int.MIN_VALUE)
        favorite.voltage?.let { obj.put("voltage", it) }
        favorite.snrDb?.let { obj.put("snr", it) }
        favorite.temperatureC?.let { obj.put("temp", it) }
        favorite.humidityPercent?.let { obj.put("humidity", it) }
        favorite.pressureHpa?.let { obj.put("pressure", it) }
        prefs.edit().putString(widgetTelemetryKey(appWidgetId), obj.toString()).apply()
    }

    fun clearWidget(appWidgetId: Int) {
        prefs.edit()
            .remove(widgetFavoriteKey(appWidgetId))
            .remove(widgetTelemetryKey(appWidgetId))
            .apply()
    }

    private fun widgetFavoriteKey(appWidgetId: Int) = "${KEY_CONFIG_FAV}_$appWidgetId"

    private fun widgetTelemetryKey(appWidgetId: Int) = "fav_telem_$appWidgetId"

    companion object {
        private const val PREFS = "lemesh_widget_snapshot"
        private const val KEY_NODES = "nodes"
        private const val KEY_ONLINE = "online"
        private const val KEY_LAST_PACKET = "last_packet"
        private const val KEY_BLE = "ble"
        private const val KEY_DRIVE = "drive"
        private const val KEY_FAV_NUM = "fav_num"
        private const val KEY_FAV_NAME = "fav_name"
        private const val KEY_FAV_BATT = "fav_batt"
        private const val KEY_FAV_VOLT = "fav_volt"
        private const val KEY_FAV_SNR = "fav_snr"
        private const val KEY_FAV_RSSI = "fav_rssi"
        private const val KEY_FAV_TEMP = "fav_temp"
        private const val KEY_FAV_HUM = "fav_hum"
        private const val KEY_FAV_PRESS = "fav_press"
        private const val KEY_CHUTIL = "chutil"
        private const val KEY_CHUTIL_LATEST = "chutil_latest"
        private const val KEY_AIRUTIL = "airutil"
        private const val KEY_UPDATED = "updated"
        private const val KEY_CONFIG_FAV = "config_fav"

        fun buildSnapshot(
            nodes: List<MeshNode>,
            bleState: BleSyncUiState,
            driveTestRecording: Boolean,
            configuredFavoriteNum: Int?,
            previousSamples: List<Float>,
            nowMs: Long = System.currentTimeMillis()
        ): WidgetSnapshot {
            val onlineCutoff = nowMs - 60L * 60_000L
            val online = nodes.count { node ->
                val heard = PlannedNodeEntity.normalizeTimestampMs(node.lastHeard) ?: 0L
                heard >= onlineCutoff
            }
            val favorite = configuredFavoriteNum?.let { wanted ->
                nodes.firstOrNull { it.num?.toInt() == wanted }
            } ?: nodes.firstOrNull { it.isFavorite } ?: nodes.firstOrNull { it.isSelf }
            val ch = bleState.localChannelUtilPercent
                ?: favorite?.deviceMetrics?.channelUtilization?.toFloat()
            val samples = if (ch != null && ch.isFinite()) {
                (previousSamples + ch.coerceIn(0f, 100f)).takeLast(24)
            } else {
                previousSamples
            }
            return WidgetSnapshot(
                nodesHeard = nodes.size,
                onlineCount = online,
                lastPacketMs = bleState.lastPacketEpochSeconds?.times(1000L) ?: 0L,
                bleStatus = bleState.status.name.lowercase().replaceFirstChar { it.titlecase() },
                driveTestRecording = driveTestRecording,
                favorite = WidgetFavoriteTelemetry(
                    nodeNum = favorite?.num?.toInt(),
                    name = favorite?.displayLongName ?: "No favorite selected",
                    batteryPercent = favorite?.deviceMetrics?.batteryLevel,
                    voltage = favorite?.deviceMetrics?.voltage ?: favorite?.environmentMetrics?.voltage,
                    snrDb = favorite?.snr,
                    rssiDbm = favorite?.rssi,
                    temperatureC = favorite?.environmentMetrics?.temperature,
                    humidityPercent = favorite?.environmentMetrics?.relativeHumidity,
                    pressureHpa = favorite?.environmentMetrics?.barometricPressure
                ),
                channelUtilSamples = samples,
                latestChannelUtil = ch,
                latestAirUtilTx = bleState.localAirUtilTxPercent
                    ?: favorite?.deviceMetrics?.airUtilTx?.toFloat(),
                updatedAtMs = nowMs
            )
        }
    }
}
