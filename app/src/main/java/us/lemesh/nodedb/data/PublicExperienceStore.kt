package us.lemesh.nodedb.data

import android.content.Context
import java.io.File

data class PublicExperienceState(
    val initialized: Boolean = false,
    val existingInstall: Boolean = false,
    val showAdvancedDetails: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val locationSharingOptIn: Boolean = false,
    val networkUplinkOptIn: Boolean = false,
    val reducedPositionPrecision: Boolean = true,
    val updateCheckEnabled: Boolean = true,
    val eriePresetPending: Boolean = false,
    val pendingOwnerLongName: String = "",
    val pendingOwnerShortName: String = ""
)

/**
 * First-run and public-facing defaults. New installs stay simple and private.
 * Upgrades from an existing Lake Effect / Mesh Horizon install keep the owner's
 * advanced view and current sharing behavior.
 */
class PublicExperienceStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun initialize(): PublicExperienceState {
        if (prefs.getBoolean(KEY_INITIALIZED, false)) {
            return snapshot()
        }
        val existing = detectExistingInstall(appContext)
        prefs.edit()
            .putBoolean(KEY_INITIALIZED, true)
            .putBoolean(KEY_EXISTING_INSTALL, existing)
            .putBoolean(KEY_SHOW_ADVANCED, existing)
            .putBoolean(KEY_ONBOARDING_DONE, existing)
            .putBoolean(KEY_LOCATION_SHARING, existing)
            .putBoolean(KEY_NETWORK_UPLINK, existing)
            .putBoolean(KEY_REDUCED_POSITION, !existing)
            .putBoolean(KEY_UPDATE_CHECK, true)
            .putBoolean(KEY_ERIE_PENDING, false)
            .apply()
        return snapshot()
    }

    fun snapshot(): PublicExperienceState = PublicExperienceState(
        initialized = prefs.getBoolean(KEY_INITIALIZED, false),
        existingInstall = prefs.getBoolean(KEY_EXISTING_INSTALL, false),
        showAdvancedDetails = prefs.getBoolean(KEY_SHOW_ADVANCED, false),
        onboardingCompleted = prefs.getBoolean(KEY_ONBOARDING_DONE, false),
        locationSharingOptIn = prefs.getBoolean(KEY_LOCATION_SHARING, false),
        networkUplinkOptIn = prefs.getBoolean(KEY_NETWORK_UPLINK, false),
        reducedPositionPrecision = prefs.getBoolean(KEY_REDUCED_POSITION, true),
        updateCheckEnabled = prefs.getBoolean(KEY_UPDATE_CHECK, true),
        eriePresetPending = prefs.getBoolean(KEY_ERIE_PENDING, false),
        pendingOwnerLongName = prefs.getString(KEY_OWNER_LONG, "").orEmpty(),
        pendingOwnerShortName = prefs.getString(KEY_OWNER_SHORT, "").orEmpty()
    )

    fun setShowAdvancedDetails(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_ADVANCED, enabled).apply()
    }

    fun setOnboardingCompleted(completed: Boolean) {
        prefs.edit().putBoolean(KEY_ONBOARDING_DONE, completed).apply()
    }

    fun setLocationSharingOptIn(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOCATION_SHARING, enabled).apply()
    }

    fun setNetworkUplinkOptIn(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NETWORK_UPLINK, enabled).apply()
    }

    fun setReducedPositionPrecision(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_REDUCED_POSITION, enabled).apply()
    }

    fun setUpdateCheckEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_UPDATE_CHECK, enabled).apply()
    }

    fun markEriePresetPending(
        pending: Boolean,
        ownerLongName: String = snapshot().pendingOwnerLongName,
        ownerShortName: String = snapshot().pendingOwnerShortName
    ) {
        prefs.edit()
            .putBoolean(KEY_ERIE_PENDING, pending)
            .putString(KEY_OWNER_LONG, ownerLongName.take(39))
            .putString(KEY_OWNER_SHORT, ownerShortName.take(4))
            .apply()
    }

    companion object {
        const val PREFS_NAME = "mesh_horizon_public_prefs"
        const val REDUCED_POSITION_PRECISION_BITS = 16

        private const val KEY_INITIALIZED = "initialized"
        private const val KEY_EXISTING_INSTALL = "existing_install"
        private const val KEY_SHOW_ADVANCED = "show_advanced_details"
        private const val KEY_ONBOARDING_DONE = "onboarding_completed"
        private const val KEY_LOCATION_SHARING = "location_sharing_opt_in"
        private const val KEY_NETWORK_UPLINK = "network_uplink_opt_in"
        private const val KEY_REDUCED_POSITION = "reduced_position_precision"
        private const val KEY_UPDATE_CHECK = "update_check_enabled"
        private const val KEY_ERIE_PENDING = "erie_preset_pending"
        private const val KEY_OWNER_LONG = "pending_owner_long"
        private const val KEY_OWNER_SHORT = "pending_owner_short"

        fun detectExistingInstall(context: Context): Boolean {
            val app = context.applicationContext
            if (app.getDatabasePath(RfPlannerDatabase.DATABASE_NAME).exists()) return true
            val blePrefs = app.getSharedPreferences("lemesh_ble_sync_prefs", Context.MODE_PRIVATE)
            if (blePrefs.all.isNotEmpty()) return true
            val sharedPrefsDir = File(app.applicationInfo.dataDir, "shared_prefs")
            val otherPrefs = sharedPrefsDir.listFiles().orEmpty().any { file ->
                file.isFile &&
                    file.name.endsWith(".xml") &&
                    file.name != "$PREFS_NAME.xml"
            }
            if (otherPrefs) return true
            val datastoreDir = File(app.filesDir, "datastore")
            return datastoreDir.listFiles().orEmpty().any { it.isFile }
        }
    }
}
