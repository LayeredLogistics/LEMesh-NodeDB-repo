package us.lemesh.nodedb.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import us.lemesh.nodedb.ui.theme.AccentPreset
import us.lemesh.nodedb.ui.theme.FlashIntensity
import us.lemesh.nodedb.ui.theme.ThemeMode
import java.io.IOException

private val Context.notificationPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "lemesh_notification_prefs"
)

data class PersistentNotificationConfig(
    val enabled: Boolean = true,
    val activeWindowMinutes: Int = DEFAULT_ACTIVE_WINDOW_MINUTES,
    val showLocalBattery: Boolean = true,
    val showLocalEnvironment: Boolean = true,
    val showLastHeardNode: Boolean = true,
    val showPacketRate: Boolean = true,
    val showNoiseFloor: Boolean = true,
    val showCollapsedBattery: Boolean = true,
    val showCollapsedNodesHeard: Boolean = true,
    val showCollapsedMqtt: Boolean = true
) {
    fun normalized(): PersistentNotificationConfig = copy(
        activeWindowMinutes = if (activeWindowMinutes in WINDOW_PRESETS_MINUTES) {
            activeWindowMinutes
        } else {
            DEFAULT_ACTIVE_WINDOW_MINUTES
        }
    )

    companion object {
        const val DEFAULT_ACTIVE_WINDOW_MINUTES = 30
        val WINDOW_PRESETS_MINUTES: List<Int> = listOf(15, 30, 60, 240)
    }
}

enum class BleAlertPreset(val label: String, val tag: String) {
    FULL_ALERT("Full Alert", "ble_alert_preset_full_alert"),
    VIBRATE_ONLY("Vibrate Only", "ble_alert_preset_vibrate_only"),
    SILENT_BANNER("Silent Banner", "ble_alert_preset_silent_banner"),
    OFF("Off", "ble_alert_preset_off")
}

enum class LocationTrackingMode(val id: String, val label: String) {
    AUTO_MOTION("auto_motion", "Auto Motion"),
    ALWAYS_1HZ("always_1hz", "Always 1Hz"),
    RADIO_GPS_ONLY("radio_gps_only", "Radio GPS");

    companion object {
        fun fromId(raw: String?): LocationTrackingMode {
            return entries.firstOrNull { it.id == raw } ?: AUTO_MOTION
        }
    }
}

data class BleAlertPreferences(
    val disconnectBannerEnabled: Boolean = true,
    val disconnectSoundEnabled: Boolean = true,
    val disconnectVibrationEnabled: Boolean = true,
    val muteAllAlerts: Boolean = false,
    val messageNotificationsEnabled: Boolean = true
) {
    val activePreset: BleAlertPreset?
        get() = when {
            !disconnectBannerEnabled -> BleAlertPreset.OFF
            disconnectSoundEnabled && disconnectVibrationEnabled -> BleAlertPreset.FULL_ALERT
            !disconnectSoundEnabled && disconnectVibrationEnabled -> BleAlertPreset.VIBRATE_ONLY
            !disconnectSoundEnabled && !disconnectVibrationEnabled -> BleAlertPreset.SILENT_BANNER
            else -> null
        }

    fun applyPreset(preset: BleAlertPreset): BleAlertPreferences = when (preset) {
        BleAlertPreset.FULL_ALERT -> copy(
            disconnectBannerEnabled = true,
            disconnectSoundEnabled = true,
            disconnectVibrationEnabled = true
        )
        BleAlertPreset.VIBRATE_ONLY -> copy(
            disconnectBannerEnabled = true,
            disconnectSoundEnabled = false,
            disconnectVibrationEnabled = true
        )
        BleAlertPreset.SILENT_BANNER -> copy(
            disconnectBannerEnabled = true,
            disconnectSoundEnabled = false,
            disconnectVibrationEnabled = false
        )
        BleAlertPreset.OFF -> copy(
            disconnectBannerEnabled = false
        )
    }

    companion object {
        val DISCONNECT_VIBRATION_PATTERN: LongArray = longArrayOf(0L, 250L, 150L, 250L)
    }
}

data class FavoriteWatchdogConfig(
    val enabled: Boolean = true,
    val overdueCheckInMinutes: Int = DEFAULT_OVERDUE_CHECK_IN_MINUTES,
    val lowVoltageAlertEnabled: Boolean = true,
    val lowPackVoltageVolts: Float = DEFAULT_LOW_VOLTAGE_VOLTS,
    val highChUtilAlertEnabled: Boolean = true,
    val lowBatteryAlertEnabled: Boolean = true,
    val lowBatteryPercent: Int = DEFAULT_LOW_BATTERY_PERCENT,
    val temperatureAlertEnabled: Boolean = true,
    val highTempCelsius: Float = DEFAULT_HIGH_TEMP_C,
    val lowTempCelsius: Float = DEFAULT_LOW_TEMP_C
) {
    fun normalized(): FavoriteWatchdogConfig = copy(
        overdueCheckInMinutes = if (overdueCheckInMinutes in OVERDUE_PRESETS_MINUTES) {
            overdueCheckInMinutes
        } else {
            DEFAULT_OVERDUE_CHECK_IN_MINUTES
        },
        lowPackVoltageVolts = lowPackVoltageVolts.coerceIn(3.0f, 4.2f),
        lowBatteryPercent = lowBatteryPercent.coerceIn(5, 50),
        highTempCelsius = highTempCelsius.coerceIn(30f, 80f),
        lowTempCelsius = lowTempCelsius.coerceIn(-40f, 10f)
    )

    companion object {
        const val DEFAULT_OVERDUE_CHECK_IN_MINUTES = 30
        const val DEFAULT_LOW_VOLTAGE_VOLTS = 3.55f
        const val HIGH_CH_UTIL_THRESHOLD_PERCENT = 30.0
        const val DEFAULT_LOW_BATTERY_PERCENT = 20
        const val DEFAULT_HIGH_TEMP_C = 55f
        const val DEFAULT_LOW_TEMP_C = -15f
        val OVERDUE_PRESETS_MINUTES: List<Int> = listOf(15, 30, 60, 180)
        val LOW_VOLTAGE_PRESETS: List<Float> = listOf(3.40f, 3.55f, 3.70f)
        val LOW_BATTERY_PRESETS: List<Int> = listOf(10, 20, 30)
    }
}

data class OutreachContactConfig(
    val organizationName: String = DEFAULT_ORGANIZATION_NAME,
    val contactName: String = "",
    val contactRole: String = "",
    val contactPhone: String = "",
    val contactEmail: String = "",
    val websiteUrl: String = DEFAULT_WEBSITE_URL,
    val tagline: String = DEFAULT_TAGLINE
) {
    val hasPersonalContactDetails: Boolean
        get() = contactName.isNotBlank() || contactPhone.isNotBlank() || contactEmail.isNotBlank()

    companion object {
        const val DEFAULT_ORGANIZATION_NAME = "Lake Effect Mesh"
        const val DEFAULT_WEBSITE_URL = "https://lemesh.us"
        const val DEFAULT_TAGLINE = ""
    }
}

/**
 * DataStore-backed persistence for the ongoing BLE connectedDevice status bar notification
 * and Layer B disconnect alert preferences.
 */
class NotificationPrefsRepository(
    private val dataStore: DataStore<Preferences>,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) {
    constructor(
        context: Context,
        scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    ) : this(
        dataStore = context.applicationContext.notificationPrefsDataStore,
        scope = scope
    )

    private val _config = MutableStateFlow(PersistentNotificationConfig())
    val config: StateFlow<PersistentNotificationConfig> = _config.asStateFlow()

    private val _bleAlertPreferences = MutableStateFlow(BleAlertPreferences())
    val bleAlertPreferences: StateFlow<BleAlertPreferences> = _bleAlertPreferences.asStateFlow()

    private val _locationTrackingMode = MutableStateFlow(LocationTrackingMode.AUTO_MOTION)
    val locationTrackingMode: StateFlow<LocationTrackingMode> = _locationTrackingMode.asStateFlow()

    private val _highContrastCabMode = MutableStateFlow(false)
    val highContrastCabMode: StateFlow<Boolean> = _highContrastCabMode.asStateFlow()

    private val _sunlightMode = MutableStateFlow(false)
    val sunlightMode: StateFlow<Boolean> = _sunlightMode.asStateFlow()

    private val _outreachContactConfig = MutableStateFlow(OutreachContactConfig())
    val outreachContactConfig: StateFlow<OutreachContactConfig> = _outreachContactConfig.asStateFlow()

    private val _brandingConfig = MutableStateFlow(BrandingConfig.lakeEffectDefaults())
    val brandingConfig: StateFlow<BrandingConfig> = _brandingConfig.asStateFlow()

    private val _favoriteWatchdogConfig = MutableStateFlow(FavoriteWatchdogConfig())
    val favoriteWatchdogConfig: StateFlow<FavoriteWatchdogConfig> = _favoriteWatchdogConfig.asStateFlow()

    private val _autoShowTraceroutePopup = MutableStateFlow(true)
    val autoShowTraceroutePopup: StateFlow<Boolean> = _autoShowTraceroutePopup.asStateFlow()

    private val _vibrateOnTraceroute = MutableStateFlow(true)
    val vibrateOnTraceroute: StateFlow<Boolean> = _vibrateOnTraceroute.asStateFlow()

    private val _mapFilterRfOnly = MutableStateFlow(false)
    val mapFilterRfOnly: StateFlow<Boolean> = _mapFilterRfOnly.asStateFlow()

    private val _mapFilterFavoritesOnly = MutableStateFlow(false)
    val mapFilterFavoritesOnly: StateFlow<Boolean> = _mapFilterFavoritesOnly.asStateFlow()

    private val _mapFilterActive24hOnly = MutableStateFlow(false)
    val mapFilterActive24hOnly: StateFlow<Boolean> = _mapFilterActive24hOnly.asStateFlow()

    private val _themeMode = MutableStateFlow(ThemeMode.SYSTEM)
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _accentPreset = MutableStateFlow(AccentPreset.CYAN)
    val accentPreset: StateFlow<AccentPreset> = _accentPreset.asStateFlow()

    private val _oledBlack = MutableStateFlow(false)
    val oledBlack: StateFlow<Boolean> = _oledBlack.asStateFlow()

    private val _autoPairMapWithTheme = MutableStateFlow(true)
    val autoPairMapWithTheme: StateFlow<Boolean> = _autoPairMapWithTheme.asStateFlow()

    private val _flashIntensity = MutableStateFlow(FlashIntensity.FULL)
    val flashIntensity: StateFlow<FlashIntensity> = _flashIntensity.asStateFlow()

    val configFlow: Flow<PersistentNotificationConfig> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> prefs.toConfig() }

    val bleAlertPreferencesFlow: Flow<BleAlertPreferences> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> prefs.toBleAlertPreferences() }

    val locationTrackingModeFlow: Flow<LocationTrackingMode> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> LocationTrackingMode.fromId(prefs[KEY_LOCATION_TRACKING_MODE]) }

    val sunlightModeFlow: Flow<Boolean> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> prefs[KEY_SUNLIGHT_MODE] ?: false }

    val highContrastCabModeFlow: Flow<Boolean> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> prefs[KEY_HIGH_CONTRAST_CAB_MODE] ?: false }

    val brandingConfigFlow: Flow<BrandingConfig> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> prefs.toBrandingConfig() }

    val outreachContactConfigFlow: Flow<OutreachContactConfig> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> prefs.toOutreachContactConfig() }

    val favoriteWatchdogConfigFlow: Flow<FavoriteWatchdogConfig> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> prefs.toFavoriteWatchdogConfig() }

    val autoShowTraceroutePopupFlow: Flow<Boolean> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> prefs[KEY_AUTO_SHOW_TRACEROUTE_POPUP] ?: true }

    val vibrateOnTracerouteFlow: Flow<Boolean> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> prefs[KEY_VIBRATE_ON_TRACEROUTE] ?: true }

    val mapFilterRfOnlyFlow: Flow<Boolean> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> prefs[KEY_MAP_FILTER_RF_ONLY] ?: false }

    val mapFilterFavoritesOnlyFlow: Flow<Boolean> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> prefs[KEY_MAP_FILTER_FAVORITES_ONLY] ?: false }

    val mapFilterActive24hOnlyFlow: Flow<Boolean> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> prefs[KEY_MAP_FILTER_ACTIVE_24H_ONLY] ?: false }

    val themeModeFlow: Flow<ThemeMode> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> ThemeMode.fromId(prefs[KEY_THEME_MODE]) }

    val accentPresetFlow: Flow<AccentPreset> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> AccentPreset.fromId(prefs[KEY_ACCENT_PRESET]) }

    val oledBlackFlow: Flow<Boolean> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> prefs[KEY_OLED_BLACK] ?: false }

    val autoPairMapWithThemeFlow: Flow<Boolean> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> prefs[KEY_AUTO_PAIR_MAP_WITH_THEME] ?: true }

    val flashIntensityFlow: Flow<FlashIntensity> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> FlashIntensity.fromId(prefs[KEY_FLASH_INTENSITY]) }

    init {
        scope.launch {
            configFlow.collect { loaded ->
                _config.value = loaded
            }
        }
        scope.launch {
            bleAlertPreferencesFlow.collect { loaded ->
                _bleAlertPreferences.value = loaded
            }
        }
        scope.launch {
            locationTrackingModeFlow.collect { loaded ->
                _locationTrackingMode.value = loaded
            }
        }
        scope.launch {
            highContrastCabModeFlow.collect { loaded ->
                _highContrastCabMode.value = loaded
            }
        }
        scope.launch {
            sunlightModeFlow.collect { loaded ->
                _sunlightMode.value = loaded
            }
        }
        scope.launch {
            outreachContactConfigFlow.collect { loaded ->
                _outreachContactConfig.value = loaded
            }
        }
        scope.launch {
            brandingConfigFlow.collect { loaded ->
                _brandingConfig.value = loaded
                BrandingRuntime.update(loaded)
            }
        }
        scope.launch {
            favoriteWatchdogConfigFlow.collect { loaded ->
                _favoriteWatchdogConfig.value = loaded
            }
        }
        scope.launch {
            autoShowTraceroutePopupFlow.collect { loaded ->
                _autoShowTraceroutePopup.value = loaded
            }
        }
        scope.launch {
            vibrateOnTracerouteFlow.collect { loaded ->
                _vibrateOnTraceroute.value = loaded
            }
        }
        scope.launch {
            mapFilterRfOnlyFlow.collect { loaded ->
                _mapFilterRfOnly.value = loaded
            }
        }
        scope.launch {
            mapFilterFavoritesOnlyFlow.collect { loaded ->
                _mapFilterFavoritesOnly.value = loaded
            }
        }
        scope.launch {
            mapFilterActive24hOnlyFlow.collect { loaded ->
                _mapFilterActive24hOnly.value = loaded
            }
        }
        scope.launch {
            themeModeFlow.collect { loaded ->
                _themeMode.value = loaded
            }
        }
        scope.launch {
            accentPresetFlow.collect { loaded ->
                _accentPreset.value = loaded
            }
        }
        scope.launch {
            oledBlackFlow.collect { loaded ->
                _oledBlack.value = loaded
            }
        }
        scope.launch {
            autoPairMapWithThemeFlow.collect { loaded ->
                _autoPairMapWithTheme.value = loaded
            }
        }
        scope.launch {
            flashIntensityFlow.collect { loaded ->
                _flashIntensity.value = loaded
            }
        }
    }

    suspend fun updateConfig(transform: (PersistentNotificationConfig) -> PersistentNotificationConfig) {
        val next = transform(_config.value).normalized()
        _config.value = next
        dataStore.edit { prefs ->
            prefs[KEY_ENABLED] = next.enabled
            prefs[KEY_ACTIVE_WINDOW_MINUTES] = next.activeWindowMinutes
            prefs[KEY_SHOW_LOCAL_BATTERY] = next.showLocalBattery
            prefs[KEY_SHOW_LOCAL_ENVIRONMENT] = next.showLocalEnvironment
            prefs[KEY_SHOW_LAST_HEARD_NODE] = next.showLastHeardNode
            prefs[KEY_SHOW_PACKET_RATE] = next.showPacketRate
            prefs[KEY_SHOW_NOISE_FLOOR] = next.showNoiseFloor
            prefs[KEY_SHOW_COLLAPSED_BATTERY] = next.showCollapsedBattery
            prefs[KEY_SHOW_COLLAPSED_NODES] = next.showCollapsedNodesHeard
            prefs[KEY_SHOW_COLLAPSED_MQTT] = next.showCollapsedMqtt
        }
    }

    suspend fun updateBleAlertPreferences(transform: (BleAlertPreferences) -> BleAlertPreferences) {
        val next = transform(_bleAlertPreferences.value)
        _bleAlertPreferences.value = next
        dataStore.edit { prefs ->
            prefs[KEY_BLE_DISCONNECT_BANNER] = next.disconnectBannerEnabled
            prefs[KEY_BLE_DISCONNECT_SOUND] = next.disconnectSoundEnabled
            prefs[KEY_BLE_DISCONNECT_VIBRATION] = next.disconnectVibrationEnabled
            prefs[KEY_BLE_MUTE_ALL_ALERTS] = next.muteAllAlerts
            prefs[KEY_MESSAGE_NOTIFICATIONS_ENABLED] = next.messageNotificationsEnabled
        }
    }

    suspend fun updateFavoriteWatchdogConfig(transform: (FavoriteWatchdogConfig) -> FavoriteWatchdogConfig) {
        val next = transform(_favoriteWatchdogConfig.value).normalized()
        _favoriteWatchdogConfig.value = next
        dataStore.edit { prefs ->
            prefs[KEY_WATCHDOG_ENABLED] = next.enabled
            prefs[KEY_WATCHDOG_OVERDUE_MINUTES] = next.overdueCheckInMinutes
            prefs[KEY_WATCHDOG_LOW_VOLTAGE_ENABLED] = next.lowVoltageAlertEnabled
            prefs[KEY_WATCHDOG_LOW_VOLTAGE_VOLTS] = next.lowPackVoltageVolts
            prefs[KEY_WATCHDOG_HIGH_CHUTIL_ENABLED] = next.highChUtilAlertEnabled
            prefs[KEY_WATCHDOG_LOW_BATTERY_ENABLED] = next.lowBatteryAlertEnabled
            prefs[KEY_WATCHDOG_LOW_BATTERY_PERCENT] = next.lowBatteryPercent
            prefs[KEY_WATCHDOG_TEMP_ENABLED] = next.temperatureAlertEnabled
            prefs[KEY_WATCHDOG_HIGH_TEMP_C] = next.highTempCelsius
            prefs[KEY_WATCHDOG_LOW_TEMP_C] = next.lowTempCelsius
        }
    }

    fun setEnabled(enabled: Boolean) {
        scope.launch { updateConfig { it.copy(enabled = enabled) } }
    }

    fun setActiveWindowMinutes(minutes: Int) {
        val clamped = if (minutes in PersistentNotificationConfig.WINDOW_PRESETS_MINUTES) {
            minutes
        } else {
            PersistentNotificationConfig.DEFAULT_ACTIVE_WINDOW_MINUTES
        }
        scope.launch { updateConfig { it.copy(activeWindowMinutes = clamped) } }
    }

    fun setShowLocalBattery(show: Boolean) {
        scope.launch { updateConfig { it.copy(showLocalBattery = show) } }
    }

    fun setShowLocalEnvironment(show: Boolean) {
        scope.launch { updateConfig { it.copy(showLocalEnvironment = show) } }
    }

    fun setShowLastHeardNode(show: Boolean) {
        scope.launch { updateConfig { it.copy(showLastHeardNode = show) } }
    }

    fun setShowPacketRate(show: Boolean) {
        scope.launch { updateConfig { it.copy(showPacketRate = show) } }
    }

    fun setShowNoiseFloor(show: Boolean) {
        scope.launch { updateConfig { it.copy(showNoiseFloor = show) } }
    }

    fun setShowCollapsedBattery(show: Boolean) {
        scope.launch { updateConfig { it.copy(showCollapsedBattery = show) } }
    }

    fun setShowCollapsedNodesHeard(show: Boolean) {
        scope.launch { updateConfig { it.copy(showCollapsedNodesHeard = show) } }
    }

    fun setShowCollapsedMqtt(show: Boolean) {
        scope.launch { updateConfig { it.copy(showCollapsedMqtt = show) } }
    }

    fun setDisconnectBannerEnabled(enabled: Boolean) {
        scope.launch { updateBleAlertPreferences { it.copy(disconnectBannerEnabled = enabled) } }
    }

    fun setDisconnectSoundEnabled(enabled: Boolean) {
        scope.launch { updateBleAlertPreferences { it.copy(disconnectSoundEnabled = enabled) } }
    }

    fun setDisconnectVibrationEnabled(enabled: Boolean) {
        scope.launch { updateBleAlertPreferences { it.copy(disconnectVibrationEnabled = enabled) } }
    }

    fun applyBleAlertPreset(preset: BleAlertPreset) {
        scope.launch { updateBleAlertPreferences { it.applyPreset(preset) } }
    }

    fun setMuteAllAlerts(muted: Boolean) {
        scope.launch { updateBleAlertPreferences { it.copy(muteAllAlerts = muted) } }
    }

    fun setMessageNotificationsEnabled(enabled: Boolean) {
        scope.launch { updateBleAlertPreferences { it.copy(messageNotificationsEnabled = enabled) } }
    }

    fun setWatchdogEnabled(enabled: Boolean) {
        scope.launch { updateFavoriteWatchdogConfig { it.copy(enabled = enabled) } }
    }

    fun setWatchdogOverdueMinutes(minutes: Int) {
        scope.launch { updateFavoriteWatchdogConfig { it.copy(overdueCheckInMinutes = minutes) } }
    }

    fun setWatchdogLowVoltageEnabled(enabled: Boolean) {
        scope.launch { updateFavoriteWatchdogConfig { it.copy(lowVoltageAlertEnabled = enabled) } }
    }

    fun setWatchdogLowPackVoltageVolts(volts: Float) {
        scope.launch { updateFavoriteWatchdogConfig { it.copy(lowPackVoltageVolts = volts) } }
    }

    fun setWatchdogHighChUtilEnabled(enabled: Boolean) {
        scope.launch { updateFavoriteWatchdogConfig { it.copy(highChUtilAlertEnabled = enabled) } }
    }

    fun setWatchdogLowBatteryEnabled(enabled: Boolean) {
        scope.launch { updateFavoriteWatchdogConfig { it.copy(lowBatteryAlertEnabled = enabled) } }
    }

    fun setWatchdogLowBatteryPercent(percent: Int) {
        scope.launch { updateFavoriteWatchdogConfig { it.copy(lowBatteryPercent = percent) } }
    }

    fun setWatchdogTemperatureEnabled(enabled: Boolean) {
        scope.launch { updateFavoriteWatchdogConfig { it.copy(temperatureAlertEnabled = enabled) } }
    }

    suspend fun updateLocationTrackingMode(mode: LocationTrackingMode) {
        _locationTrackingMode.value = mode
        dataStore.edit { prefs ->
            prefs[KEY_LOCATION_TRACKING_MODE] = mode.id
        }
    }

    fun setLocationTrackingMode(mode: LocationTrackingMode) {
        scope.launch { updateLocationTrackingMode(mode) }
    }

    suspend fun updateHighContrastCabMode(enabled: Boolean) {
        _highContrastCabMode.value = enabled
        dataStore.edit { prefs ->
            prefs[KEY_HIGH_CONTRAST_CAB_MODE] = enabled
        }
    }

    fun setHighContrastCabMode(enabled: Boolean) {
        scope.launch { updateHighContrastCabMode(enabled) }
    }

    suspend fun updateSunlightMode(enabled: Boolean) {
        _sunlightMode.value = enabled
        dataStore.edit { prefs ->
            prefs[KEY_SUNLIGHT_MODE] = enabled
        }
    }

    fun setSunlightMode(enabled: Boolean) {
        scope.launch { updateSunlightMode(enabled) }
    }

    suspend fun updateAutoShowTraceroutePopup(enabled: Boolean) {
        _autoShowTraceroutePopup.value = enabled
        dataStore.edit { prefs ->
            prefs[KEY_AUTO_SHOW_TRACEROUTE_POPUP] = enabled
        }
    }

    fun setAutoShowTraceroutePopup(enabled: Boolean) {
        _autoShowTraceroutePopup.value = enabled
        scope.launch { updateAutoShowTraceroutePopup(enabled) }
    }

    suspend fun updateVibrateOnTraceroute(enabled: Boolean) {
        _vibrateOnTraceroute.value = enabled
        dataStore.edit { prefs ->
            prefs[KEY_VIBRATE_ON_TRACEROUTE] = enabled
        }
    }

    fun setVibrateOnTraceroute(enabled: Boolean) {
        _vibrateOnTraceroute.value = enabled
        scope.launch { updateVibrateOnTraceroute(enabled) }
    }

    suspend fun updateMapFilterRfOnly(enabled: Boolean) {
        _mapFilterRfOnly.value = enabled
        dataStore.edit { prefs ->
            prefs[KEY_MAP_FILTER_RF_ONLY] = enabled
        }
    }

    fun setMapFilterRfOnly(enabled: Boolean) {
        _mapFilterRfOnly.value = enabled
        scope.launch { updateMapFilterRfOnly(enabled) }
    }

    suspend fun updateMapFilterFavoritesOnly(enabled: Boolean) {
        _mapFilterFavoritesOnly.value = enabled
        dataStore.edit { prefs ->
            prefs[KEY_MAP_FILTER_FAVORITES_ONLY] = enabled
        }
    }

    fun setMapFilterFavoritesOnly(enabled: Boolean) {
        _mapFilterFavoritesOnly.value = enabled
        scope.launch { updateMapFilterFavoritesOnly(enabled) }
    }

    suspend fun updateMapFilterActive24hOnly(enabled: Boolean) {
        _mapFilterActive24hOnly.value = enabled
        dataStore.edit { prefs ->
            prefs[KEY_MAP_FILTER_ACTIVE_24H_ONLY] = enabled
        }
    }

    fun setMapFilterActive24hOnly(enabled: Boolean) {
        _mapFilterActive24hOnly.value = enabled
        scope.launch { updateMapFilterActive24hOnly(enabled) }
    }

    suspend fun updateThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        dataStore.edit { prefs ->
            prefs[KEY_THEME_MODE] = mode.id
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        scope.launch { updateThemeMode(mode) }
    }

    suspend fun updateAccentPreset(preset: AccentPreset) {
        _accentPreset.value = preset
        dataStore.edit { prefs ->
            prefs[KEY_ACCENT_PRESET] = preset.id
        }
    }

    fun setAccentPreset(preset: AccentPreset) {
        _accentPreset.value = preset
        scope.launch { updateAccentPreset(preset) }
    }

    suspend fun updateOledBlack(enabled: Boolean) {
        _oledBlack.value = enabled
        dataStore.edit { prefs ->
            prefs[KEY_OLED_BLACK] = enabled
        }
    }

    fun setOledBlack(enabled: Boolean) {
        _oledBlack.value = enabled
        scope.launch { updateOledBlack(enabled) }
    }

    suspend fun updateAutoPairMapWithTheme(enabled: Boolean) {
        _autoPairMapWithTheme.value = enabled
        dataStore.edit { prefs ->
            prefs[KEY_AUTO_PAIR_MAP_WITH_THEME] = enabled
        }
    }

    fun setAutoPairMapWithTheme(enabled: Boolean) {
        _autoPairMapWithTheme.value = enabled
        scope.launch { updateAutoPairMapWithTheme(enabled) }
    }

    suspend fun updateFlashIntensity(intensity: FlashIntensity) {
        _flashIntensity.value = intensity
        dataStore.edit { prefs ->
            prefs[KEY_FLASH_INTENSITY] = intensity.id
        }
    }

    fun setFlashIntensity(intensity: FlashIntensity) {
        _flashIntensity.value = intensity
        scope.launch { updateFlashIntensity(intensity) }
    }

    suspend fun updateOutreachContactConfig(config: OutreachContactConfig) {
        val sanitized = config.copy(
            organizationName = config.organizationName.trim(),
            contactName = config.contactName.trim(),
            contactRole = config.contactRole.trim(),
            contactPhone = config.contactPhone.trim(),
            contactEmail = config.contactEmail.trim(),
            websiteUrl = config.websiteUrl.trim(),
            tagline = config.tagline.trim()
        )
        _outreachContactConfig.value = sanitized
        dataStore.edit { prefs ->
            prefs[KEY_OUTREACH_ORG_NAME] = sanitized.organizationName
            prefs[KEY_OUTREACH_CONTACT_NAME] = sanitized.contactName
            prefs[KEY_OUTREACH_CONTACT_ROLE] = sanitized.contactRole
            prefs[KEY_OUTREACH_CONTACT_PHONE] = sanitized.contactPhone
            prefs[KEY_OUTREACH_CONTACT_EMAIL] = sanitized.contactEmail
            prefs[KEY_OUTREACH_WEBSITE_URL] = sanitized.websiteUrl
            prefs[KEY_OUTREACH_TAGLINE] = sanitized.tagline
        }
    }

    fun setOutreachContactConfig(config: OutreachContactConfig) {
        scope.launch { updateOutreachContactConfig(config) }
    }

    suspend fun updateBrandingConfig(config: BrandingConfig) {
        val sanitized = config.copy(
            networkName = config.networkName.trim(),
            websiteUrl = config.websiteUrl.trim(),
            customBackdropPath = config.customBackdropPath?.trim()?.takeIf { it.isNotEmpty() }
        )
        _brandingConfig.value = sanitized
        BrandingRuntime.update(sanitized)
        dataStore.edit { prefs ->
            prefs[KEY_DEVELOPER_MODE] = sanitized.developerModeEnabled
            prefs[KEY_BRANDING_ENABLED] = sanitized.brandingEnabled
            prefs[KEY_BRANDING_NETWORK_NAME] = sanitized.networkName
            prefs[KEY_BRANDING_WEBSITE_URL] = sanitized.websiteUrl
            prefs[KEY_BRANDING_BACKDROP] = sanitized.backdrop.id
            if (sanitized.customBackdropPath != null) {
                prefs[KEY_BRANDING_CUSTOM_BACKDROP] = sanitized.customBackdropPath
            } else {
                prefs.remove(KEY_BRANDING_CUSTOM_BACKDROP)
            }
        }
    }

    fun setBrandingConfig(config: BrandingConfig) {
        scope.launch { updateBrandingConfig(config) }
    }

    suspend fun enableDeveloperMode() {
        val current = _brandingConfig.value
        val next = if (current.networkName.isBlank() && current.websiteUrl.isBlank() && !current.brandingEnabled) {
            BrandingConfig.developerDefaults()
        } else {
            current.copy(developerModeEnabled = true)
        }
        updateBrandingConfig(next)
        val outreach = _outreachContactConfig.value
        if (outreach.organizationName.isBlank() && outreach.websiteUrl.isBlank()) {
            updateOutreachContactConfig(
                outreach.copy(
                    organizationName = BrandingConfig.DEVELOPER_NETWORK_NAME,
                    websiteUrl = BrandingConfig.DEVELOPER_WEBSITE_URL,
                    tagline = "Community-powered off-grid communications & local weather network"
                )
            )
        }
    }

    fun requestEnableDeveloperMode() {
        scope.launch { enableDeveloperMode() }
    }

    private fun Preferences.toConfig(): PersistentNotificationConfig {
        val rawWindow = this[KEY_ACTIVE_WINDOW_MINUTES]
            ?: PersistentNotificationConfig.DEFAULT_ACTIVE_WINDOW_MINUTES
        return PersistentNotificationConfig(
            enabled = this[KEY_ENABLED] ?: true,
            activeWindowMinutes = rawWindow,
            showLocalBattery = this[KEY_SHOW_LOCAL_BATTERY] ?: true,
            showLocalEnvironment = this[KEY_SHOW_LOCAL_ENVIRONMENT] ?: true,
            showLastHeardNode = this[KEY_SHOW_LAST_HEARD_NODE] ?: true,
            showPacketRate = this[KEY_SHOW_PACKET_RATE] ?: true,
            showNoiseFloor = this[KEY_SHOW_NOISE_FLOOR] ?: true,
            showCollapsedBattery = this[KEY_SHOW_COLLAPSED_BATTERY] ?: true,
            showCollapsedNodesHeard = this[KEY_SHOW_COLLAPSED_NODES] ?: true,
            showCollapsedMqtt = this[KEY_SHOW_COLLAPSED_MQTT] ?: true
        ).normalized()
    }

    private fun Preferences.toBleAlertPreferences(): BleAlertPreferences {
        return BleAlertPreferences(
            disconnectBannerEnabled = this[KEY_BLE_DISCONNECT_BANNER] ?: true,
            disconnectSoundEnabled = this[KEY_BLE_DISCONNECT_SOUND] ?: true,
            disconnectVibrationEnabled = this[KEY_BLE_DISCONNECT_VIBRATION] ?: true,
            muteAllAlerts = this[KEY_BLE_MUTE_ALL_ALERTS] ?: false,
            messageNotificationsEnabled = this[KEY_MESSAGE_NOTIFICATIONS_ENABLED] ?: true
        )
    }

    private fun Preferences.toFavoriteWatchdogConfig(): FavoriteWatchdogConfig {
        return FavoriteWatchdogConfig(
            enabled = this[KEY_WATCHDOG_ENABLED] ?: true,
            overdueCheckInMinutes = this[KEY_WATCHDOG_OVERDUE_MINUTES]
                ?: FavoriteWatchdogConfig.DEFAULT_OVERDUE_CHECK_IN_MINUTES,
            lowVoltageAlertEnabled = this[KEY_WATCHDOG_LOW_VOLTAGE_ENABLED] ?: true,
            lowPackVoltageVolts = this[KEY_WATCHDOG_LOW_VOLTAGE_VOLTS]
                ?: FavoriteWatchdogConfig.DEFAULT_LOW_VOLTAGE_VOLTS,
            highChUtilAlertEnabled = this[KEY_WATCHDOG_HIGH_CHUTIL_ENABLED] ?: true,
            lowBatteryAlertEnabled = this[KEY_WATCHDOG_LOW_BATTERY_ENABLED] ?: true,
            lowBatteryPercent = this[KEY_WATCHDOG_LOW_BATTERY_PERCENT]
                ?: FavoriteWatchdogConfig.DEFAULT_LOW_BATTERY_PERCENT,
            temperatureAlertEnabled = this[KEY_WATCHDOG_TEMP_ENABLED] ?: true,
            highTempCelsius = this[KEY_WATCHDOG_HIGH_TEMP_C] ?: FavoriteWatchdogConfig.DEFAULT_HIGH_TEMP_C,
            lowTempCelsius = this[KEY_WATCHDOG_LOW_TEMP_C] ?: FavoriteWatchdogConfig.DEFAULT_LOW_TEMP_C
        ).normalized()
    }

    private fun Preferences.toBrandingConfig(): BrandingConfig {
        return BrandingConfig(
            developerModeEnabled = this[KEY_DEVELOPER_MODE] ?: true,
            brandingEnabled = this[KEY_BRANDING_ENABLED] ?: true,
            networkName = this[KEY_BRANDING_NETWORK_NAME] ?: BrandingConfig.DEVELOPER_NETWORK_NAME,
            websiteUrl = this[KEY_BRANDING_WEBSITE_URL] ?: BrandingConfig.DEVELOPER_WEBSITE_URL,
            backdrop = BrandingBackdrop.fromId(this[KEY_BRANDING_BACKDROP] ?: BrandingBackdrop.DEVELOPER_LEMESH.id),
            customBackdropPath = this[KEY_BRANDING_CUSTOM_BACKDROP]
        )
    }

    private fun Preferences.toOutreachContactConfig(): OutreachContactConfig {
        return OutreachContactConfig(
            organizationName = this[KEY_OUTREACH_ORG_NAME] ?: OutreachContactConfig.DEFAULT_ORGANIZATION_NAME,
            contactName = this[KEY_OUTREACH_CONTACT_NAME] ?: "",
            contactRole = this[KEY_OUTREACH_CONTACT_ROLE] ?: "",
            contactPhone = this[KEY_OUTREACH_CONTACT_PHONE] ?: "",
            contactEmail = this[KEY_OUTREACH_CONTACT_EMAIL] ?: "",
            websiteUrl = this[KEY_OUTREACH_WEBSITE_URL] ?: OutreachContactConfig.DEFAULT_WEBSITE_URL,
            tagline = this[KEY_OUTREACH_TAGLINE] ?: OutreachContactConfig.DEFAULT_TAGLINE
        )
    }

    companion object {
        private val KEY_ENABLED = booleanPreferencesKey("notif_enabled")
        private val KEY_ACTIVE_WINDOW_MINUTES = intPreferencesKey("notif_active_window_minutes")
        private val KEY_SHOW_LOCAL_BATTERY = booleanPreferencesKey("notif_show_local_battery")
        private val KEY_SHOW_LOCAL_ENVIRONMENT = booleanPreferencesKey("notif_show_local_environment")
        private val KEY_SHOW_LAST_HEARD_NODE = booleanPreferencesKey("notif_show_last_heard_node")
        private val KEY_SHOW_PACKET_RATE = booleanPreferencesKey("notif_show_packet_rate")
        private val KEY_SHOW_NOISE_FLOOR = booleanPreferencesKey("notif_show_noise_floor")
        private val KEY_SHOW_COLLAPSED_BATTERY = booleanPreferencesKey("notif_show_collapsed_battery")
        private val KEY_SHOW_COLLAPSED_NODES = booleanPreferencesKey("notif_show_collapsed_nodes")
        private val KEY_SHOW_COLLAPSED_MQTT = booleanPreferencesKey("notif_show_collapsed_mqtt")
        private val KEY_BLE_DISCONNECT_BANNER = booleanPreferencesKey("ble_disconnect_banner_enabled")
        private val KEY_BLE_DISCONNECT_SOUND = booleanPreferencesKey("ble_disconnect_sound_enabled")
        private val KEY_BLE_DISCONNECT_VIBRATION = booleanPreferencesKey("ble_disconnect_vibration_enabled")
        private val KEY_BLE_MUTE_ALL_ALERTS = booleanPreferencesKey("ble_mute_all_alerts")
        private val KEY_MESSAGE_NOTIFICATIONS_ENABLED = booleanPreferencesKey("mesh_message_notifications_enabled")
        private val KEY_WATCHDOG_ENABLED = booleanPreferencesKey("watchdog_enabled")
        private val KEY_WATCHDOG_OVERDUE_MINUTES = intPreferencesKey("watchdog_overdue_minutes")
        private val KEY_WATCHDOG_LOW_VOLTAGE_ENABLED = booleanPreferencesKey("watchdog_low_voltage_enabled")
        private val KEY_WATCHDOG_LOW_VOLTAGE_VOLTS = floatPreferencesKey("watchdog_low_voltage_volts")
        private val KEY_WATCHDOG_HIGH_CHUTIL_ENABLED = booleanPreferencesKey("watchdog_high_chutil_enabled")
        private val KEY_WATCHDOG_LOW_BATTERY_ENABLED = booleanPreferencesKey("watchdog_low_battery_enabled")
        private val KEY_WATCHDOG_LOW_BATTERY_PERCENT = intPreferencesKey("watchdog_low_battery_percent")
        private val KEY_WATCHDOG_TEMP_ENABLED = booleanPreferencesKey("watchdog_temp_enabled")
        private val KEY_WATCHDOG_HIGH_TEMP_C = floatPreferencesKey("watchdog_high_temp_c")
        private val KEY_WATCHDOG_LOW_TEMP_C = floatPreferencesKey("watchdog_low_temp_c")
        private val KEY_LOCATION_TRACKING_MODE = stringPreferencesKey("location_tracking_mode")
        private val KEY_HIGH_CONTRAST_CAB_MODE = booleanPreferencesKey("high_contrast_cab_mode")
        private val KEY_SUNLIGHT_MODE = booleanPreferencesKey("sunlight_mode")
        private val KEY_OUTREACH_ORG_NAME = stringPreferencesKey("outreach_org_name")
        private val KEY_OUTREACH_CONTACT_NAME = stringPreferencesKey("outreach_contact_name")
        private val KEY_OUTREACH_CONTACT_ROLE = stringPreferencesKey("outreach_contact_role")
        private val KEY_OUTREACH_CONTACT_PHONE = stringPreferencesKey("outreach_contact_phone")
        private val KEY_OUTREACH_CONTACT_EMAIL = stringPreferencesKey("outreach_contact_email")
        private val KEY_OUTREACH_WEBSITE_URL = stringPreferencesKey("outreach_website_url")
        private val KEY_OUTREACH_TAGLINE = stringPreferencesKey("outreach_tagline")
        private val KEY_AUTO_SHOW_TRACEROUTE_POPUP = booleanPreferencesKey("auto_show_traceroute_popup")
        private val KEY_VIBRATE_ON_TRACEROUTE = booleanPreferencesKey("vibrate_on_traceroute")
        private val KEY_MAP_FILTER_RF_ONLY = booleanPreferencesKey("map_filter_rf_only")
        private val KEY_MAP_FILTER_FAVORITES_ONLY = booleanPreferencesKey("map_filter_favorites_only")
        private val KEY_MAP_FILTER_ACTIVE_24H_ONLY = booleanPreferencesKey("map_filter_active_24h_only")
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_ACCENT_PRESET = stringPreferencesKey("accent_preset")
        private val KEY_OLED_BLACK = booleanPreferencesKey("oled_black")
        private val KEY_AUTO_PAIR_MAP_WITH_THEME = booleanPreferencesKey("auto_pair_map_with_theme")
        private val KEY_FLASH_INTENSITY = stringPreferencesKey("flash_intensity")
        private val KEY_DEVELOPER_MODE = booleanPreferencesKey("developer_mode_enabled")
        private val KEY_BRANDING_ENABLED = booleanPreferencesKey("branding_enabled")
        private val KEY_BRANDING_NETWORK_NAME = stringPreferencesKey("branding_network_name")
        private val KEY_BRANDING_WEBSITE_URL = stringPreferencesKey("branding_website_url")
        private val KEY_BRANDING_BACKDROP = stringPreferencesKey("branding_backdrop")
        private val KEY_BRANDING_CUSTOM_BACKDROP = stringPreferencesKey("branding_custom_backdrop")
    }
}
