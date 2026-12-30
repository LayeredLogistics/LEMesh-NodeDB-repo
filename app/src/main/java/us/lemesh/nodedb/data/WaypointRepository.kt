package us.lemesh.nodedb.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class MeshWaypoint(
    val id: Int,
    val name: String,
    val description: String,
    val latitude: Double?,
    val longitude: Double?,
    val expireEpochSec: Int,
    val lockedTo: Int,
    val icon: Int,
    val fromNodeNum: Long,
    val updatedAtMs: Long
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (expireEpochSec <= 0) return false
        return expireEpochSec * 1000L <= nowMs
    }

    fun hasPosition(): Boolean = latitude != null && longitude != null
}

class WaypointRepository(context: Context) {
    private val file = File(context.filesDir, "mesh_waypoints.json")
    private val _waypoints = MutableStateFlow(load().filterNot { it.isExpired() })
    val waypoints: StateFlow<List<MeshWaypoint>> = _waypoints.asStateFlow()

    @Synchronized
    fun upsert(waypoint: MeshWaypoint) {
        if (waypoint.isExpired()) {
            remove(waypoint.id)
            return
        }
        val next = (_waypoints.value.filterNot { it.id == waypoint.id } + waypoint)
            .sortedBy { it.name.lowercase() }
        _waypoints.value = next
        persist(next)
    }

    @Synchronized
    fun ingest(decoded: DecodedWaypoint) {
        upsert(
            MeshWaypoint(
                id = decoded.id,
                name = decoded.name.ifBlank { "Waypoint ${decoded.id}" },
                description = decoded.description,
                latitude = decoded.latitude,
                longitude = decoded.longitude,
                expireEpochSec = decoded.expireEpochSec,
                lockedTo = decoded.lockedTo,
                icon = decoded.icon,
                fromNodeNum = decoded.fromNodeNum,
                updatedAtMs = System.currentTimeMillis()
            )
        )
    }

    @Synchronized
    fun remove(id: Int) {
        val next = _waypoints.value.filterNot { it.id == id }
        _waypoints.value = next
        persist(next)
    }

    @Synchronized
    fun pruneExpired(nowMs: Long = System.currentTimeMillis()) {
        val next = _waypoints.value.filterNot { it.isExpired(nowMs) }
        if (next.size != _waypoints.value.size) {
            _waypoints.value = next
            persist(next)
        }
    }

    private fun load(): List<MeshWaypoint> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(file.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        MeshWaypoint(
                            id = o.getInt("id"),
                            name = o.optString("name"),
                            description = o.optString("description"),
                            latitude = if (o.has("latitude")) o.getDouble("latitude") else null,
                            longitude = if (o.has("longitude")) o.getDouble("longitude") else null,
                            expireEpochSec = o.optInt("expireEpochSec"),
                            lockedTo = o.optInt("lockedTo"),
                            icon = o.optInt("icon"),
                            fromNodeNum = o.optLong("fromNodeNum"),
                            updatedAtMs = o.optLong("updatedAtMs")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun persist(items: List<MeshWaypoint>) {
        val arr = JSONArray()
        items.forEach { wp ->
            arr.put(
                JSONObject()
                    .put("id", wp.id)
                    .put("name", wp.name)
                    .put("description", wp.description)
                    .put("expireEpochSec", wp.expireEpochSec)
                    .put("lockedTo", wp.lockedTo)
                    .put("icon", wp.icon)
                    .put("fromNodeNum", wp.fromNodeNum)
                    .put("updatedAtMs", wp.updatedAtMs)
                    .apply {
                        wp.latitude?.let { put("latitude", it) }
                        wp.longitude?.let { put("longitude", it) }
                    }
            )
        }
        file.writeText(arr.toString())
    }
}
