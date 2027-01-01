package us.lemesh.nodedb.data

import android.content.Context

/** Optional map packet ticker. Off unless the owner turns it on from Network. */
class PacketTickerStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isEnabled(): Boolean = prefs.getBoolean(KEY_ENABLED, false)

    fun setEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    companion object {
        const val PREFS = "mesh_horizon_packet_ticker"
        private const val KEY_ENABLED = "enabled"
    }
}
