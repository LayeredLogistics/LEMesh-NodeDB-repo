package us.lemesh.nodedb.network

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

data class LemHttpResult(
    val code: Int,
    val body: String,
    val url: String
)

fun interface LemHttpGetter {
    fun get(url: String): LemHttpResult
}

/**
 * Optional override used by Robolectric launch tests so the startup backfill
 * can be fed recorded lemesh.us payloads without hitting the network.
 */
object LemApiRuntimeFlags {
    @Volatile
    var httpGetter: LemHttpGetter? = null

    @Volatile
    var forceApiPoll: Boolean = false

    fun currentGetter(): LemHttpGetter = httpGetter ?: UrlConnectionLemHttpGetter()
}

class UrlConnectionLemHttpGetter : LemHttpGetter {
    override fun get(url: String): LemHttpResult {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 10_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "MeshHorizon/Android")
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            LemHttpResult(code, body, url)
        } finally {
            conn.disconnect()
        }
    }
}

/**
 * Read-only client for proposed /api/v1 plus /data/mesh.json fallback.
 * Unknown fields are ignored. Failures fall back rather than crashing.
 */
class LemReadApiClient(
    private val http: LemHttpGetter = LemHttpGetter { url -> LemApiRuntimeFlags.currentGetter().get(url) },
    private val primaryBase: () -> String = { LemNetworkDefaults.WEBSITE_URL },
    private val fallbackBase: () -> String = { LemNetworkDefaults.PREVIEW_WEBSITE_URL }
) {
    fun fetchNodes(): LemApiSnapshot = fetchWithFallback("/api/v1/nodes") { body, source ->
        LemApiSnapshot(nodes = LemReadApiParser.parseNodes(body), source = source)
    }

    fun fetchHealth(): LemHealthSummary? {
        val api = getFirstAvailable("/api/v1/health")
        if (api != null) {
            LemReadApiParser.parseHealth(api.body, source = "api")?.let { return it }
        }
        val snap = fetchSnapshot()
        return snap.health
    }

    fun fetchCoverage(west: Double, south: Double, east: Double, north: Double, res: Int = 8): List<LemCoverageCell> {
        val bbox = listOf(west, south, east, north).joinToString(",")
        val path = "/api/v1/coverage?bbox=${enc(bbox)}&res=$res"
        val api = getFirstAvailable(path) ?: return emptyList()
        return runCatching { LemReadApiParser.parseCoverage(api.body) }.getOrDefault(emptyList())
    }

    fun fetchLinks(sinceIso: String? = null): String? {
        val path = if (sinceIso.isNullOrBlank()) "/api/v1/links" else "/api/v1/links?since=${enc(sinceIso)}"
        return getFirstAvailable(path)?.body
    }

    fun fetchTraceroutes(node: String? = null, limit: Int = 50): String? {
        val params = buildList {
            node?.let { add("node=${enc(it)}") }
            add("limit=$limit")
        }.joinToString("&")
        return getFirstAvailable("/api/v1/traceroutes?$params")?.body
    }

    fun fetchTelemetry(nodeId: String, metric: String, sinceIso: String? = null, bucket: String = "1h"): String? {
        val id = LemNodeIds.normalize(nodeId) ?: nodeId
        val qs = buildList {
            add("metric=${enc(metric)}")
            sinceIso?.let { add("since=${enc(it)}") }
            add("bucket=${enc(bucket)}")
        }.joinToString("&")
        return getFirstAvailable("/api/v1/nodes/${enc(id)}/telemetry?$qs")?.body
    }

    fun fetchSnapshot(): LemApiSnapshot {
        val result = getFirstAvailable(LemNetworkDefaults.SNAPSHOT_PATH)
            ?: return LemApiSnapshot(usedFallback = true, source = "none")
        return LemReadApiParser.parseSnapshotMeshJson(result.body).copy(source = "snapshot")
    }

    fun fetchNetworkSnapshot(): LemApiSnapshot {
        val nodes = fetchNodes()
        if (nodes.nodes.isNotEmpty()) {
            val health = fetchHealth()
            return nodes.copy(health = health, usedFallback = nodes.usedFallback)
        }
        return fetchSnapshot()
    }

    private fun fetchWithFallback(path: String, parse: (String, String) -> LemApiSnapshot): LemApiSnapshot {
        val api = getFirstAvailable(path)
        if (api != null && api.code in 200..299 && looksLikeJson(api.body)) {
            val parsed = runCatching { parse(api.body, "api") }.getOrNull()
            if (parsed != null && (parsed.nodes.isNotEmpty() || api.body.contains("nodes"))) return parsed
        }
        return fetchSnapshot()
    }

    private fun getFirstAvailable(path: String): LemHttpResult? {
        val bases = listOf(primaryBase(), fallbackBase()).map { it.trim().trimEnd('/') }.distinct()
        for (base in bases) {
            if (base.isBlank()) continue
            val url = if (path.startsWith("http")) path else "$base$path"
            val result = runCatching { http.get(url) }.getOrNull() ?: continue
            if (result.code in 200..299 && result.body.isNotBlank()) return result
        }
        return null
    }

    private fun looksLikeJson(body: String): Boolean {
        val t = body.trim()
        return t.startsWith("{") || t.startsWith("[")
    }

    private fun enc(value: String): String = URLEncoder.encode(value, StandardCharsets.UTF_8.name())
}

@Suppress("unused")
private fun ignoreUnknown(obj: JSONObject) = obj.keys()
