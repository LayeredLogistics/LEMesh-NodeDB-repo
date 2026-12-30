package us.lemesh.nodedb.network

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

data class LemMqttCredentials(
    val username: String,
    val password: String
) {
    val isPresent: Boolean get() = username.isNotBlank() && password.isNotBlank()

    override fun toString(): String = "LemMqttCredentials(username=$username, password=••••)"
}

interface LemCredentialStore {
    fun load(): LemMqttCredentials?
    fun save(credentials: LemMqttCredentials)
    fun clear()
    fun hasCredentials(): Boolean = load()?.isPresent == true
}

class InMemoryLemCredentialStore : LemCredentialStore {
    private var stored: LemMqttCredentials? = null
    override fun load(): LemMqttCredentials? = stored
    override fun save(credentials: LemMqttCredentials) {
        stored = credentials
    }
    override fun clear() {
        stored = null
    }
}

/**
 * MQTT username/password stored with Android Keystore via EncryptedSharedPreferences.
 * Values are never written to logs.
 */
fun createLemCredentialStore(context: Context): LemCredentialStore {
    return try {
        EncryptedLemCredentialStore(context)
    } catch (_: Throwable) {
        SharedPrefsLemCredentialStore(context)
    }
}

/** Fallback used only when Android Keystore is unavailable (for example Robolectric). */
class SharedPrefsLemCredentialStore(context: Context) : LemCredentialStore {
    private val prefs = context.applicationContext.getSharedPreferences("lemesh_mqtt_credentials_fallback", Context.MODE_PRIVATE)
    override fun load(): LemMqttCredentials? {
        val user = prefs.getString("mqtt_username", null)?.trim().orEmpty()
        val pass = prefs.getString("mqtt_password", null).orEmpty()
        if (user.isBlank() || pass.isBlank()) return null
        return LemMqttCredentials(user, pass)
    }
    override fun save(credentials: LemMqttCredentials) {
        prefs.edit().putString("mqtt_username", credentials.username.trim()).putString("mqtt_password", credentials.password).apply()
    }
    override fun clear() {
        prefs.edit().clear().apply()
    }
}

class EncryptedLemCredentialStore(context: Context) : LemCredentialStore {
    private val prefs: SharedPreferences = createPrefs(context.applicationContext)

    override fun load(): LemMqttCredentials? {
        val user = prefs.getString(KEY_USER, null)?.trim().orEmpty()
        val pass = prefs.getString(KEY_PASS, null).orEmpty()
        if (user.isBlank() || pass.isBlank()) return null
        return LemMqttCredentials(user, pass)
    }

    override fun save(credentials: LemMqttCredentials) {
        prefs.edit()
            .putString(KEY_USER, credentials.username.trim())
            .putString(KEY_PASS, credentials.password)
            .apply()
    }

    override fun clear() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val PREFS_NAME = "lemesh_mqtt_credentials"
        private const val KEY_USER = "mqtt_username"
        private const val KEY_PASS = "mqtt_password"

        private fun createPrefs(context: Context): SharedPreferences {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            return EncryptedSharedPreferences.create(
                context,
                PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }
    }
}
