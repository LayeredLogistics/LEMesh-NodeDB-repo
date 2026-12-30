package us.lemesh.nodedb.feature.topology3d

import org.json.JSONArray
import org.json.JSONObject

internal object TopologyMqttParser {
    fun parsePayload(jsonText: String, topic: String?, nowMs: Long): List<TopologyPacketObservation> {
        val trimmed = jsonText.trim()
        if (trimmed.isEmpty()) return emptyList()
        return runCatching {
            when {
                trimmed.startsWith("[") -> {
                    val arr = JSONArray(trimmed)
                    buildList {
                        for (i in 0 until arr.length()) {
                            arr.optJSONObject(i)?.let { obj ->
                                parseObject(obj, topic, nowMs)?.let(::add)
                            }
                        }
                    }
                }
                trimmed.startsWith("{") -> listOfNotNull(parseObject(JSONObject(trimmed), topic, nowMs))
                else -> emptyList()
            }
        }.getOrDefault(emptyList())
    }

    fun parseObject(obj: JSONObject, topic: String?, nowMs: Long): TopologyPacketObservation? {
        val from = readNodeNum(obj, "from")
            ?: readNodeNum(obj, "fromNum")
            ?: topicNode(topic)
            ?: return null
        val to = readNodeNum(obj, "to") ?: readNodeNum(obj, "toNum") ?: -1
        val packetId = obj.optInt("id", obj.optInt("packetId", 0))
        val type = obj.optString("type").ifBlank { obj.optString("portnum") }
        val portNum = portFromType(type)
        val hopStart = optInt(obj, "hopStart", "hop_start")
        val hopLimit = optInt(obj, "hopLimit", "hop_limit")
        val snr = optDouble(obj, "rxSnr", "snr")?.toFloat()
        val rssi = optInt(obj, "rxRssi", "rssi")
        val viaMqtt = if (obj.has("viaMqtt")) obj.optBoolean("viaMqtt") else true
        val gateway = obj.optString("gatewayId").ifBlank {
            obj.optString("gateway_id").ifBlank {
                obj.optString("sender").ifBlank { topicGateway(topic).orEmpty() }
            }
        }.ifBlank { null }
        val receiver = gateway?.let { TopologyIds.parseHex(it) }
        val relay = optInt(obj, "relayNode", "relay_node")
        val timestamp = obj.optLong("timestamp", obj.optLong("rxTime", nowMs / 1000L))
        val receivedAt = if (timestamp > 10_000_000_000L) timestamp else timestamp * 1000L
        val traceroute = parseTraceroute(obj, from, to, packetId, nowMs)
        return TopologyPacketObservation(
            originNodeNum = from,
            packetId = packetId,
            destinationNodeNum = to,
            portNum = portNum,
            receiverNodeNum = receiver,
            transport = TopologyTransport.MQTT,
            gatewayId = gateway,
            hopStart = hopStart,
            hopLimit = hopLimit,
            snrDb = snr,
            rssiDbm = rssi,
            relayNodeByte = relay,
            viaMqtt = viaMqtt,
            receivedAtMs = receivedAt.takeIf { it > 0L } ?: nowMs,
            traceroute = traceroute
        )
    }

    private fun parseTraceroute(
        obj: JSONObject,
        from: Int,
        to: Int,
        packetId: Int,
        nowMs: Long
    ): TopologyDecodedTrace? {
        val payload = obj.optJSONObject("payload") ?: obj
        val route = readIntList(payload, "route")
        val snrTowards = readIntList(payload, "snrTowards").ifEmpty { readIntList(payload, "snr_towards") }
        val routeBack = readIntList(payload, "routeBack").ifEmpty { readIntList(payload, "route_back") }
        val snrBack = readIntList(payload, "snrBack").ifEmpty { readIntList(payload, "snr_back") }
        val type = obj.optString("type").lowercase()
        if (route.isEmpty() && snrTowards.isEmpty() && routeBack.isEmpty() && snrBack.isEmpty() &&
            type != "traceroute"
        ) {
            return null
        }
        if (type != "traceroute" && route.isEmpty() && routeBack.isEmpty()) return null
        val requestId = payload.optInt("requestId", payload.optInt("request_id", 0))
        return TopologyTracerouteCodec.decodeRaw(
            raw = us.lemesh.nodedb.data.RawRouteDiscovery(route, snrTowards, routeBack, snrBack),
            packetFrom = from,
            packetTo = to,
            packetId = packetId,
            requestId = requestId,
            myNodeNum = null,
            nowMs = nowMs
        )
    }

    private fun readIntList(obj: JSONObject, key: String): List<Int> {
        val arr = obj.optJSONArray(key) ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                add(arr.optInt(i))
            }
        }
    }

    private fun readNodeNum(obj: JSONObject, key: String): Int? {
        if (!obj.has(key) || obj.isNull(key)) return null
        val asLong = obj.optLong(key, Long.MIN_VALUE)
        if (asLong != Long.MIN_VALUE) return asLong.toInt()
        return TopologyIds.parseHex(obj.optString(key))
    }

    private fun optInt(obj: JSONObject, vararg keys: String): Int? {
        keys.forEach { key ->
            if (obj.has(key) && !obj.isNull(key)) return obj.optInt(key)
        }
        return null
    }

    private fun optDouble(obj: JSONObject, vararg keys: String): Double? {
        keys.forEach { key ->
            if (obj.has(key) && !obj.isNull(key)) {
                val value = obj.optDouble(key, Double.NaN)
                if (value.isFinite()) return value
            }
        }
        return null
    }

    private fun topicNode(topic: String?): Int? {
        if (topic.isNullOrBlank()) return null
        val last = topic.trim('/').substringAfterLast('/')
        return TopologyIds.parseHex(last)
    }

    private fun topicGateway(topic: String?): String? {
        if (topic.isNullOrBlank()) return null
        val last = topic.trim('/').substringAfterLast('/')
        return last.takeIf { it.startsWith("!") }
    }

    private fun portFromType(type: String): Int {
        return when (type.lowercase()) {
            "text", "text_message" -> 1
            "position" -> 3
            "nodeinfo" -> 4
            "telemetry" -> 67
            "traceroute" -> 70
            "neighborinfo" -> 71
            else -> 0
        }
    }
}
