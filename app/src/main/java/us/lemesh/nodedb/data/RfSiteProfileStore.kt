package us.lemesh.nodedb.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class RfSiteProfile(
    val id: String,
    val name: String,
    val heightFeet: Float,
    val powerDbm: Float,
    val gainDbi: Float
)

class RfSiteProfileStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(): List<RfSiteProfile> {
        val raw = prefs.getString(KEY, "[]").orEmpty()
        val array = runCatching { JSONArray(raw) }.getOrDefault(JSONArray())
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                val name = obj.optString("name")
                if (id.isBlank() || name.isBlank()) continue
                add(
                    RfSiteProfile(
                        id = id,
                        name = name,
                        heightFeet = obj.optDouble("heightFeet", 30.0).toFloat(),
                        powerDbm = obj.optDouble("powerDbm", 22.0).toFloat(),
                        gainDbi = obj.optDouble("gainDbi", 3.0).toFloat()
                    )
                )
            }
        }
    }

    fun save(profile: RfSiteProfile) {
        val next = load().filterNot { it.id == profile.id } + profile
        write(next)
    }

    fun rename(id: String, name: String) {
        write(load().map { if (it.id == id) it.copy(name = name) else it })
    }

    fun delete(id: String) {
        write(load().filterNot { it.id == id })
    }

    private fun write(profiles: List<RfSiteProfile>) {
        val array = JSONArray()
        profiles.forEach { profile ->
            array.put(
                JSONObject()
                    .put("id", profile.id)
                    .put("name", profile.name)
                    .put("heightFeet", profile.heightFeet.toDouble())
                    .put("powerDbm", profile.powerDbm.toDouble())
                    .put("gainDbi", profile.gainDbi.toDouble())
            )
        }
        prefs.edit().putString(KEY, array.toString()).apply()
    }

    companion object {
        private const val PREFS = "mesh_horizon_rf_site_profiles"
        private const val KEY = "profiles"
    }
}
