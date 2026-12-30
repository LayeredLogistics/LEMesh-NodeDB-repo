package us.lemesh.nodedb.network

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

data class LemCoveragePoint(
    val ts: String,
    val lat: Double,
    val lon: Double,
    val alt: Double? = null,
    val accM: Double? = null,
    val heardFrom: String,
    val snr: Double,
    val rssi: Int,
    val hops: Int? = null,
    val channel: String
)

data class LemTracerouteHop(
    val node: String,
    val snr: Double
)

data class LemNeighborEntry(
    val node: String,
    val snr: Double,
    val lastRx: Long? = null
)

/**
 * JSON v=1 payloads for `lemesh/app/<mqttUsername>/{coverage,traceroute,neighbors,status}`.
 * Field names and units match the backend contract exactly.
 */
object LemAppPayloads {
    private val isoUtc: DateTimeFormatter = DateTimeFormatter.ISO_INSTANT.withZone(ZoneOffset.UTC)

    fun isoUtc(epochMs: Long): String = isoUtc.format(Instant.ofEpochMilli(epochMs))

    fun coverage(
        ts: String,
        appVersion: String,
        reporter: String,
        points: List<LemCoveragePoint>
    ): String {
        val root = common(ts, appVersion, reporter)
        val arr = JSONArray()
        points.forEach { point ->
            val obj = JSONObject()
            obj.put("ts", point.ts)
            obj.put("lat", point.lat)
            obj.put("lon", point.lon)
            point.alt?.let { obj.put("alt", it) }
            point.accM?.let { obj.put("accM", it) }
            obj.put("heardFrom", LemNodeIds.normalize(point.heardFrom) ?: point.heardFrom)
            obj.put("snr", point.snr)
            obj.put("rssi", point.rssi)
            point.hops?.let { obj.put("hops", it) }
            obj.put("channel", point.channel)
            arr.put(obj)
        }
        root.put("points", arr)
        return root.toString()
    }

    fun traceroute(
        ts: String,
        appVersion: String,
        reporter: String,
        target: String,
        forward: List<LemTracerouteHop>,
        back: List<LemTracerouteHop>,
        durationMs: Long
    ): String {
        val root = common(ts, appVersion, reporter)
        root.put("target", LemNodeIds.normalize(target) ?: target)
        root.put("forward", hopsArray(forward))
        root.put("back", hopsArray(back))
        root.put("durationMs", durationMs)
        return root.toString()
    }

    fun neighbors(
        ts: String,
        appVersion: String,
        reporter: String,
        node: String,
        neighbors: List<LemNeighborEntry>
    ): String {
        val root = common(ts, appVersion, reporter)
        root.put("node", LemNodeIds.normalize(node) ?: node)
        val arr = JSONArray()
        neighbors.forEach { entry ->
            val obj = JSONObject()
            obj.put("node", LemNodeIds.normalize(entry.node) ?: entry.node)
            obj.put("snr", entry.snr)
            entry.lastRx?.let { obj.put("lastRx", it) }
            arr.put(obj)
        }
        root.put("neighbors", arr)
        return root.toString()
    }

    fun status(
        ts: String,
        appVersion: String,
        reporter: String,
        battery: Int? = null,
        voltage: Double? = null,
        chUtil: Double? = null,
        airUtilTx: Double? = null,
        uptime: Long? = null
    ): String {
        val root = common(ts, appVersion, reporter)
        battery?.let { root.put("battery", it) }
        voltage?.let { root.put("voltage", it) }
        chUtil?.let { root.put("chUtil", it) }
        airUtilTx?.let { root.put("airUtilTx", it) }
        uptime?.let { root.put("uptime", it) }
        return root.toString()
    }

    private fun common(ts: String, appVersion: String, reporter: String): JSONObject {
        val root = JSONObject()
        root.put("v", LemNetworkDefaults.PAYLOAD_VERSION)
        root.put("ts", ts)
        root.put("appVersion", appVersion)
        root.put("reporter", LemNodeIds.normalize(reporter) ?: reporter)
        return root
    }

    private fun hopsArray(hops: List<LemTracerouteHop>): JSONArray {
        val arr = JSONArray()
        hops.forEach { hop ->
            val obj = JSONObject()
            obj.put("node", LemNodeIds.normalize(hop.node) ?: hop.node)
            obj.put("snr", hop.snr)
            arr.put(obj)
        }
        return arr
    }
}
