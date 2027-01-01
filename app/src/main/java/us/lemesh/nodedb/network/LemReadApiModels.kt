package us.lemesh.nodedb.network

import org.json.JSONArray
import org.json.JSONObject
import us.lemesh.nodedb.data.LiveTelemetryUpdate

data class LemHealthSummary(
    val activeNodes1h: Int? = null,
    val activeNodes24h: Int? = null,
    val packetsPerHour: Int? = null,
    val gatewaysOnline: Int? = null,
    val avgChUtil: Double? = null,
    val lastPacketAt: String? = null,
    val source: String = "unknown"
)

data class LemCoverageCell(
    val h3: String,
    val count: Int,
    val snrAvg: Double?,
    val rssiAvg: Double?,
    val bestSnr: Double?,
    val lastSeen: String?
)

data class LemApiSnapshot(
    val nodes: List<LiveTelemetryUpdate> = emptyList(),
    val health: LemHealthSummary? = null,
    val coverage: List<LemCoverageCell> = emptyList(),
    val usedFallback: Boolean = false,
    val source: String = "none"
)

object LemReadApiParser {
    fun parseHealth(json: String, source: String = "api"): LemHealthSummary? {
        val obj = runCatching { JSONObject(json) }.getOrNull() ?: return null
        return LemHealthSummary(
            activeNodes1h = obj.optNullableInt("activeNodes1h"),
            activeNodes24h = obj.optNullableInt("activeNodes24h"),
            packetsPerHour = obj.optNullableInt("packetsPerHour"),
            gatewaysOnline = obj.optNullableInt("gatewaysOnline"),
            avgChUtil = obj.optNullableDouble("avgChUtil"),
            lastPacketAt = obj.optNullableString("lastPacketAt"),
            source = source
        )
    }

    fun parseSnapshotMeshJson(json: String): LemApiSnapshot {
        val obj = runCatching { JSONObject(json) }.getOrNull() ?: return LemApiSnapshot()
        val nodesArr = obj.optJSONArray("nodes") ?: JSONArray()
        val nodes = buildList {
            for (i in 0 until nodesArr.length()) {
                val n = nodesArr.optJSONObject(i) ?: continue
                val id = LemNodeIds.normalize(n.optNullableString("id")) ?: continue
                add(
                    LiveTelemetryUpdate(
                        nodeNum = LemNodeIds.nodeNum(id),
                        nodeId = id,
                        longName = n.optNullableString("name"),
                        role = n.optNullableString("role"),
                        hwModel = n.optNullableString("hardware"),
                        latitude = n.optNullableDouble("lat"),
                        longitude = n.optNullableDouble("lon"),
                        lastHeard = parseEpochSeconds(n.opt("lastHeard")),
                        batteryLevel = n.optNullableInt("battery"),
                        viaMqtt = true
                    )
                )
            }
        }
        val stats = obj.optJSONObject("stats")
        val health = LemHealthSummary(
            activeNodes24h = stats?.optNullableInt("activeNodes24h"),
            lastPacketAt = stats?.optNullableString("lastPacketAt"),
            source = "snapshot"
        )
        return LemApiSnapshot(nodes = nodes, health = health, usedFallback = true, source = "snapshot")
    }

    fun parseNodes(json: String): List<LiveTelemetryUpdate> {
        val trimmed = json.trim()
        val arr = when {
            trimmed.startsWith("[") -> runCatching { JSONArray(trimmed) }.getOrNull()
            else -> {
                val obj = runCatching { JSONObject(trimmed) }.getOrNull()
                obj?.optJSONArray("nodes") ?: obj?.optJSONArray("items")
            }
        } ?: return parseSnapshotMeshJson(json).nodes
        return buildList {
            for (i in 0 until arr.length()) {
                runCatching {
                    val n = arr.optJSONObject(i) ?: return@runCatching
                    val id = LemNodeIds.normalize(
                        n.optNullableString("id") ?: n.optNullableString("nodeId")
                    ) ?: return@runCatching
                    val lastPos = n.optJSONObject("lastPosition")
                    val telem = n.optJSONObject("latestTelemetry")
                    val device = telem?.optJSONObject("device") ?: telem
                    add(
                        LiveTelemetryUpdate(
                            nodeNum = LemNodeIds.nodeNum(id),
                            nodeId = id,
                            longName = n.optNullableString("name") ?: n.optNullableString("longName"),
                            shortName = n.optNullableString("shortName"),
                            role = n.optNullableString("role"),
                            hwModel = n.optNullableString("hardware") ?: n.optNullableString("hwModel"),
                            latitude = n.optNullableDouble("lat") ?: lastPos?.optNullableDouble("lat")
                                ?: lastPos?.optNullableDouble("latitude"),
                            longitude = n.optNullableDouble("lon") ?: lastPos?.optNullableDouble("lon")
                                ?: lastPos?.optNullableDouble("longitude"),
                            lastHeard = parseEpochSeconds(firstPresent(n, "lastHeard", "lastSeen")),
                            batteryLevel = n.optNullableInt("battery") ?: device?.optNullableInt("battery")
                                ?: device?.optNullableInt("batteryLevel"),
                            voltage = device?.optNullableDouble("voltage"),
                            channelUtilization = device?.optNullableDouble("channelUtilization")
                                ?: device?.optNullableDouble("chUtil"),
                            viaMqtt = true
                        )
                    )
                }
            }
        }
    }

    fun parseCoverage(json: String): List<LemCoverageCell> {
        val trimmed = json.trim()
        val obj = runCatching { JSONObject(trimmed) }.getOrNull()
        val cells = obj?.optJSONArray("cells")
        if (cells != null) {
            return parseCellArray(cells)
        }
        val features = obj?.optJSONArray("features")
        if (features != null) {
            return buildList {
                for (i in 0 until features.length()) {
                    val feature = features.optJSONObject(i) ?: continue
                    val props = feature.optJSONObject("properties") ?: feature
                    parseCell(props)?.let(::add)
                }
            }
        }
        if (trimmed.startsWith("[")) {
            return parseCellArray(runCatching { JSONArray(trimmed) }.getOrNull() ?: JSONArray())
        }
        return emptyList()
    }

    private fun parseCellArray(arr: JSONArray): List<LemCoverageCell> = buildList {
        for (i in 0 until arr.length()) {
            val cell = runCatching {
                arr.optJSONObject(i)?.let(::parseCell)
            }.getOrNull()
            if (cell != null) add(cell)
        }
    }

    private fun parseCell(obj: JSONObject): LemCoverageCell? {
        val h3 = obj.optNullableString("h3") ?: obj.optNullableString("h3Index") ?: return null
        return LemCoverageCell(
            h3 = h3,
            count = obj.optNullableInt("count") ?: 0,
            snrAvg = obj.optNullableDouble("snrAvg"),
            rssiAvg = obj.optNullableDouble("rssiAvg"),
            bestSnr = obj.optNullableDouble("bestSnr"),
            lastSeen = formatSeen(obj.opt("lastSeen"))
        )
    }

    fun parseLinks(json: String): List<us.lemesh.nodedb.data.NeighborEdgeEntity> {
        val trimmed = json.trim()
        val arr = when {
            trimmed.startsWith("[") -> runCatching { JSONArray(trimmed) }.getOrNull()
            else -> runCatching { JSONObject(trimmed) }.getOrNull()?.optJSONArray("links")
        } ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                runCatching {
                    val link = arr.optJSONObject(i) ?: return@runCatching
                    val from = LemNodeIds.nodeNum(link.optNullableString("from"))?.toInt() ?: return@runCatching
                    val to = LemNodeIds.nodeNum(link.optNullableString("to"))?.toInt() ?: return@runCatching
                    if (from == 0 || to == 0 || from == to) return@runCatching
                    val snr = link.optNullableDouble("snrLast") ?: link.optNullableDouble("snrAvg") ?: return@runCatching
                    val seenMs = parseEpochMillis(firstPresent(link, "lastRx", "lastSeen")) ?: return@runCatching
                    add(
                        us.lemesh.nodedb.data.NeighborEdgeEntity(
                            fromNodeNum = from,
                            toNodeNum = to,
                            snrDb = snr.toFloat(),
                            lastObservedMs = seenMs
                        )
                    )
                }
            }
        }
    }

    fun parseTelemetryUpdate(json: String): LiveTelemetryUpdate? {
        return runCatching {
            val obj = JSONObject(json)
            val id = LemNodeIds.normalize(obj.optNullableString("node")) ?: return@runCatching null
            val points = obj.optJSONArray("points") ?: return@runCatching null
            val last = (0 until points.length()).mapNotNull { points.optJSONObject(it) }.lastOrNull()
                ?: return@runCatching null
            LiveTelemetryUpdate(
                nodeNum = LemNodeIds.nodeNum(id),
                nodeId = id,
                batteryLevel = last.optNullableInt("batteryLevel") ?: last.optNullableInt("battery"),
                voltage = last.optNullableDouble("voltage"),
                channelUtilization = last.optNullableDouble("channelUtilization") ?: last.optNullableDouble("chUtil"),
                airUtilTx = last.optNullableDouble("airUtilTx"),
                uptimeSeconds = last.optNullableInt("uptimeSeconds")?.toLong(),
                lastHeard = parseEpochSeconds(last.opt("at")),
                viaMqtt = true
            )
        }.getOrNull()
    }

    fun parseTraceroutes(json: String): List<us.lemesh.nodedb.data.DecodedTraceroute> {
        val trimmed = json.trim()
        val arr = when {
            trimmed.startsWith("[") -> runCatching { JSONArray(trimmed) }.getOrNull()
            else -> runCatching { JSONObject(trimmed) }.getOrNull()?.let {
                it.optJSONArray("traceroutes") ?: it.optJSONArray("items")
            }
        } ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                runCatching {
                    val obj = arr.optJSONObject(i) ?: return@runCatching
                    val from = LemNodeIds.nodeNum(obj.optNullableString("from") ?: obj.optNullableString("requester"))?.toInt()
                        ?: return@runCatching
                    val to = LemNodeIds.nodeNum(obj.optNullableString("to") ?: obj.optNullableString("responder") ?: obj.optNullableString("target"))?.toInt()
                        ?: return@runCatching
                    val atMs = parseEpochMillis(firstPresent(obj, "at", "timestamp", "lastSeen")) ?: return@runCatching
                    val hops = parseHopNodes(obj.optJSONArray("hops") ?: obj.optJSONArray("route") ?: obj.optJSONArray("forward"))
                    val path = if (hops.isEmpty()) listOf(from, to) else hops
                    val legs = path.zipWithNext().mapIndexed { index, (a, b) ->
                        us.lemesh.nodedb.data.TracerouteHopLeg(
                            fromNodeNum = a,
                            toNodeNum = b,
                            snrDb = null,
                            isReturnLeg = false,
                            hopIndex = index
                        )
                    }
                    if (legs.isEmpty()) return@runCatching
                    add(
                        us.lemesh.nodedb.data.DecodedTraceroute(
                            packetId = obj.optNullableInt("packetId") ?: obj.optNullableInt("id") ?: (atMs / 1000L).toInt(),
                            timestampMs = atMs,
                            requesterNodeNum = from,
                            responderNodeNum = to,
                            forwardHops = legs,
                            returnHops = emptyList(),
                            hasReturnPath = false,
                            isComplete = true
                        )
                    )
                }
            }
        }
    }

    private fun parseHopNodes(arr: JSONArray?): List<Int> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val raw = arr.opt(i)
                val id = when (raw) {
                    is JSONObject -> raw.optNullableString("id") ?: raw.optNullableString("node")
                    is String -> raw
                    is Number -> LemNodeIds.format(raw.toLong())
                    else -> null
                }
                LemNodeIds.nodeNum(id)?.toInt()?.let(::add)
            }
        }
    }

    fun parseEpochMillis(raw: Any?): Long? = parseEpochSeconds(raw)?.times(1000L)

    private fun firstPresent(obj: JSONObject, vararg keys: String): Any? {
        for (key in keys) {
            if (!obj.has(key) || obj.isNull(key)) continue
            return obj.opt(key)
        }
        return null
    }

    private fun formatSeen(raw: Any?): String? {
        if (raw == null || raw == JSONObject.NULL) return null
        if (raw is String) return raw.takeIf { it.isNotBlank() && it != "null" }
        return parseEpochSeconds(raw)?.let { java.time.Instant.ofEpochSecond(it).toString() }
    }

    private fun parseEpochSeconds(raw: Any?): Long? {
        if (raw == null || raw == JSONObject.NULL) return null
        when (raw) {
            is Number -> {
                val v = raw.toLong()
                return if (v > 10_000_000_000L) v / 1000L else v
            }
            is String -> {
                raw.toLongOrNull()?.let { v ->
                    return if (v > 10_000_000_000L) v / 1000L else v
                }
                runCatching { java.time.Instant.parse(raw).epochSecond }.getOrNull()?.let { return it }
                return runCatching { java.time.OffsetDateTime.parse(raw).toEpochSecond() }.getOrNull()
            }
        }
        return null
    }

    private fun JSONObject.optNullableString(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return optString(key, "").takeIf { it.isNotBlank() && it != "null" }
    }

    private fun JSONObject.optNullableInt(key: String): Int? {
        if (!has(key) || isNull(key)) return null
        return when (val raw = opt(key)) {
            is Number -> raw.toInt()
            is String -> raw.toIntOrNull()
            else -> null
        }
    }

    private fun JSONObject.optNullableDouble(key: String): Double? {
        if (!has(key) || isNull(key)) return null
        val v = when (val raw = opt(key)) {
            is Number -> raw.toDouble()
            is String -> raw.toDoubleOrNull()
            else -> null
        }
        return v?.takeIf { it.isFinite() }
    }
}
