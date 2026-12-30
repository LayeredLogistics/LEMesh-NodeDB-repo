package us.lemesh.nodedb.network

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Base64

class LemFileQueueStore(context: Context) : LemQueueStore {
    private val file = File(context.applicationContext.filesDir, "lemesh_mqtt_queue.json")

    override fun load(): List<LemQueuedMessage> {
        if (!file.isFile) return emptyList()
        val text = runCatching { file.readText() }.getOrNull() ?: return emptyList()
        val arr = runCatching { JSONArray(text) }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val payloadB64 = obj.optString("payload")
                val payload = runCatching { Base64.getDecoder().decode(payloadB64) }.getOrNull() ?: continue
                add(
                    LemQueuedMessage(
                        id = obj.optString("id"),
                        topic = obj.optString("topic"),
                        payload = payload,
                        qos = obj.optInt("qos", 1),
                        retained = obj.optBoolean("retained", false),
                        enqueuedAtMs = obj.optLong("enqueuedAtMs"),
                        attemptCount = obj.optInt("attemptCount"),
                        nextAttemptAtMs = obj.optLong("nextAttemptAtMs")
                    )
                )
            }
        }
    }

    override fun save(messages: List<LemQueuedMessage>) {
        val arr = JSONArray()
        messages.forEach { msg ->
            arr.put(
                JSONObject()
                    .put("id", msg.id)
                    .put("topic", msg.topic)
                    .put("payload", Base64.getEncoder().encodeToString(msg.payload))
                    .put("qos", msg.qos)
                    .put("retained", msg.retained)
                    .put("enqueuedAtMs", msg.enqueuedAtMs)
                    .put("attemptCount", msg.attemptCount)
                    .put("nextAttemptAtMs", msg.nextAttemptAtMs)
            )
        }
        file.writeText(arr.toString())
    }
}
