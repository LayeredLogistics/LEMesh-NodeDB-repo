package us.lemesh.nodedb.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.meshtastic.proto.Config
import java.io.IOException
import java.util.Locale
import kotlin.math.floor
import kotlin.math.log10

private val Context.connectedRadioRfDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "lemesh_connected_radio_rf_prefs"
)

data class RegionBandSpec(
    val regionCode: String,
    val freqStartMhz: Double,
    val freqEndMhz: Double
)

data class ConnectedRadioRfProfile(
    val regionCode: String = "US",
    val channelSlot: Int = 20,
    val channelName: String = "LongFast",
    val frequencyMhz: Double = 906.875,
    val modemPreset: String = "LONG_FAST",
    val modemPresetLabel: String = "LONG_FAST",
    val usePreset: Boolean = true,
    val bandwidthKhz: Double = 250.0,
    val spreadFactor: Int = 11,
    val codingRateDenom: Int = 5,
    val rxSensitivityDbm: Double = computeRxSensitivityDbm(250.0, 11),
    val isOverrideFrequency: Boolean = false,
    val isLiveConnected: Boolean = false,
    val updatedAtMs: Long = 0L
) {
    val bandwidthHz: Double
        get() = bandwidthKhz * 1000.0

    val phyProfile: MeshtasticPhyProfile
        get() = when {
            !usePreset -> MeshtasticPhyProfile.CUSTOM
            modemPreset == "LONG_FAST" -> MeshtasticPhyProfile.LONG_FAST
            modemPreset == "LONG_MODERATE" -> MeshtasticPhyProfile.LONG_MODERATE
            modemPreset == "LONG_SLOW" -> MeshtasticPhyProfile.LONG_SLOW
            modemPreset == "MEDIUM_FAST" -> MeshtasticPhyProfile.MEDIUM_FAST
            modemPreset == "MEDIUM_SLOW" -> MeshtasticPhyProfile.MEDIUM_SLOW
            modemPreset == "SHORT_FAST" -> MeshtasticPhyProfile.SHORT_FAST
            modemPreset == "SHORT_SLOW" -> MeshtasticPhyProfile.SHORT_SLOW
            modemPreset == "SHORT_TURBO" -> MeshtasticPhyProfile.SHORT_TURBO
            else -> MeshtasticPhyProfile.CUSTOM
        }

    fun formatCompactTelemetryLine(): String {
        val freqStr = formatFrequencyMhz(frequencyMhz)
        val bwStr = formatBandwidthKhz(bandwidthKhz)
        val slotLabel = if (isOverrideFrequency) "Override" else "Slot $channelSlot"
        return "$regionCode \u2022 $slotLabel \u2022 $freqStr MHz \u2022 $modemPresetLabel (SF$spreadFactor / $bwStr kHz)"
    }

    fun formatCompactBadgeLine(): String {
        val freqStr = formatFrequencyMhz(frequencyMhz)
        val slotLabel = if (isOverrideFrequency) "OVR" else "Ch$channelSlot"
        return "$regionCode $slotLabel \u2022 $freqStr MHz \u2022 SF$spreadFactor/${formatBandwidthKhz(bandwidthKhz)}k"
    }

    companion object {
        const val DEFAULT_NOISE_FIGURE_DB = 5.0

        val DEFAULT = ConnectedRadioRfProfile()

        private val REGION_SPECS: Map<String, RegionBandSpec> = mapOf(
            "US" to RegionBandSpec("US", 902.0, 928.0),
            "EU_433" to RegionBandSpec("EU_433", 433.0, 434.0),
            "EU_868" to RegionBandSpec("EU_868", 869.4, 869.65),
            "CN" to RegionBandSpec("CN", 470.0, 510.0),
            "JP" to RegionBandSpec("JP", 920.5, 923.5),
            "ANZ" to RegionBandSpec("ANZ", 915.0, 928.0),
            "KR" to RegionBandSpec("KR", 920.0, 923.0),
            "TW" to RegionBandSpec("TW", 920.0, 925.0),
            "RU" to RegionBandSpec("RU", 868.7, 869.2),
            "IN" to RegionBandSpec("IN", 865.0, 867.0),
            "NZ_865" to RegionBandSpec("NZ_865", 864.0, 868.0),
            "TH" to RegionBandSpec("TH", 920.0, 925.0),
            "LORA_24" to RegionBandSpec("LORA_24", 2400.0, 2483.5),
            "UA_433" to RegionBandSpec("UA_433", 433.0, 434.7),
            "UA_868" to RegionBandSpec("UA_868", 868.0, 868.6),
            "MY_433" to RegionBandSpec("MY_433", 433.0, 435.0),
            "MY_919" to RegionBandSpec("MY_919", 919.0, 924.0),
            "SG_923" to RegionBandSpec("SG_923", 917.0, 925.0),
            "PH_433" to RegionBandSpec("PH_433", 433.0, 434.7),
            "PH_868" to RegionBandSpec("PH_868", 868.0, 869.4),
            "PH_915" to RegionBandSpec("PH_915", 915.0, 918.0),
            "ANZ_433" to RegionBandSpec("ANZ_433", 433.05, 434.79),
            "KZ_433" to RegionBandSpec("KZ_433", 433.075, 434.775),
            "KZ_863" to RegionBandSpec("KZ_863", 863.0, 868.0),
            "NP_865" to RegionBandSpec("NP_865", 865.0, 868.0),
            "BR_902" to RegionBandSpec("BR_902", 902.0, 907.5),
            "EU_866" to RegionBandSpec("EU_866", 865.0, 868.0),
            "EU_874" to RegionBandSpec("EU_874", 870.0, 876.0),
            "EU_917" to RegionBandSpec("EU_917", 917.3, 920.3),
            "EU_N_868" to RegionBandSpec("EU_N_868", 863.0, 870.0),
            "ITU1_2M" to RegionBandSpec("ITU1_2M", 144.0, 146.0),
            "ITU2_2M" to RegionBandSpec("ITU2_2M", 144.0, 148.0),
            "ITU3_2M" to RegionBandSpec("ITU3_2M", 144.0, 148.0)
        )

        private data class ModemModulationSpec(
            val spreadFactor: Int,
            val bandwidthKhz: Double,
            val codingRateDenom: Int
        )

        private val PRESET_SPECS: Map<Config.LoRaConfig.ModemPreset, ModemModulationSpec> = mapOf(
            Config.LoRaConfig.ModemPreset.LONG_FAST to ModemModulationSpec(11, 250.0, 5),
            Config.LoRaConfig.ModemPreset.LONG_SLOW to ModemModulationSpec(12, 125.0, 8),
            Config.LoRaConfig.ModemPreset.VERY_LONG_SLOW to ModemModulationSpec(12, 62.5, 8),
            Config.LoRaConfig.ModemPreset.MEDIUM_SLOW to ModemModulationSpec(10, 250.0, 5),
            Config.LoRaConfig.ModemPreset.MEDIUM_FAST to ModemModulationSpec(9, 250.0, 5),
            Config.LoRaConfig.ModemPreset.SHORT_SLOW to ModemModulationSpec(8, 250.0, 5),
            Config.LoRaConfig.ModemPreset.SHORT_FAST to ModemModulationSpec(7, 250.0, 5),
            Config.LoRaConfig.ModemPreset.LONG_MODERATE to ModemModulationSpec(11, 125.0, 8),
            Config.LoRaConfig.ModemPreset.SHORT_TURBO to ModemModulationSpec(7, 500.0, 5),
            Config.LoRaConfig.ModemPreset.LONG_TURBO to ModemModulationSpec(11, 500.0, 8),
            Config.LoRaConfig.ModemPreset.LITE_FAST to ModemModulationSpec(9, 250.0, 5),
            Config.LoRaConfig.ModemPreset.LITE_SLOW to ModemModulationSpec(10, 125.0, 5),
            Config.LoRaConfig.ModemPreset.NARROW_FAST to ModemModulationSpec(9, 62.5, 5),
            Config.LoRaConfig.ModemPreset.NARROW_SLOW to ModemModulationSpec(10, 31.25, 5)
        )

        fun snrLimitForSf(sf: Int): Double = when (sf.coerceIn(7, 12)) {
            7 -> -7.5
            8 -> -10.0
            9 -> -12.5
            10 -> -15.0
            11 -> -17.5
            else -> -20.0
        }

        fun computeRxSensitivityDbm(
            bandwidthKhz: Double,
            spreadFactor: Int,
            noiseFigureDb: Double = DEFAULT_NOISE_FIGURE_DB
        ): Double {
            val safeBwHz = (bandwidthKhz.coerceAtLeast(7.8) * 1000.0)
            return -174.0 + 10.0 * log10(safeBwHz) + noiseFigureDb + snrLimitForSf(spreadFactor)
        }

        /**
         * Official Meshtastic djb2 channel-slot hash (unsigned 32-bit arithmetic).
         * Returns the 0-based channel slot index in `0 until numChannels`.
         */
        fun djb2SlotZeroBased(channelName: String, numChannels: Int): Int {
            val safeCount = numChannels.coerceAtLeast(1)
            var hash = 5381u
            for (byte in channelName.toByteArray(Charsets.UTF_8)) {
                hash = ((hash shl 5) + hash) + (byte.toUInt() and 0xFFu)
            }
            return (hash % safeCount.toUInt()).toInt()
        }

        fun regionSpecFor(region: Config.LoRaConfig.RegionCode?): RegionBandSpec {
            val key = if (region == null || region == Config.LoRaConfig.RegionCode.UNSET) {
                "US"
            } else {
                region.name
            }
            return REGION_SPECS[key] ?: REGION_SPECS.getValue("US")
        }

        fun resolveDefaultChannelName(lora: Config.LoRaConfig, rawChannelName: String?): String {
            val cleaned = rawChannelName?.trim().orEmpty()
            if (cleaned.isNotEmpty()) return cleaned
            return if (lora.use_preset) {
                MeshtasticBleParser.formatModemPresetName(lora.modem_preset)
            } else {
                "Custom"
            }
        }

        fun computeFromProto(
            lora: Config.LoRaConfig,
            primaryChannelName: String? = null,
            isLiveConnected: Boolean = true,
            updatedAtMs: Long = System.currentTimeMillis()
        ): ConnectedRadioRfProfile {
            val regionSpec = regionSpecFor(lora.region)
            val preset = lora.modem_preset
            val spec = PRESET_SPECS[preset] ?: PRESET_SPECS.getValue(Config.LoRaConfig.ModemPreset.LONG_FAST)

            val spreadFactor: Int
            val bandwidthKhz: Double
            val codingRateDenom: Int
            val presetKey: String
            val presetLabel: String

            if (lora.use_preset) {
                spreadFactor = spec.spreadFactor
                bandwidthKhz = spec.bandwidthKhz
                codingRateDenom = spec.codingRateDenom
                presetKey = preset.name
                presetLabel = preset.name
            } else {
                spreadFactor = lora.spread_factor.takeIf { it in 7..12 } ?: 11
                bandwidthKhz = decodeLoRaBandwidthKhz(lora.bandwidth)
                codingRateDenom = decodeCodingRateDenom(lora.coding_rate)
                presetKey = "CUSTOM"
                presetLabel = "CUSTOM"
            }

            // Meshtastic LORA_24 wide-band channels scale BW by ~3.25x for 2.4 GHz SX1280 if needed,
            // while standard channel spacing uses bandwidthKhz / 1000.0 MHz.
            val bwMhz = (bandwidthKhz / 1000.0).coerceAtLeast(0.0078)
            val numChannels = floor((regionSpec.freqEndMhz - regionSpec.freqStartMhz) / bwMhz)
                .toInt()
                .coerceAtLeast(1)

            val resolvedChannelName = resolveDefaultChannelName(lora, primaryChannelName)
            val offsetMhz = lora.frequency_offset.takeIf { it.isFinite() }?.toDouble() ?: 0.0
            val overrideFreq = lora.override_frequency.takeIf { it.isFinite() && it > 0f }?.toDouble()

            val slotZeroBased = if (lora.channel_num > 0) {
                (lora.channel_num - 1).coerceIn(0, numChannels - 1)
            } else {
                djb2SlotZeroBased(resolvedChannelName, numChannels)
            }
            val channelSlot = slotZeroBased + 1

            val centerFreqMhz = if (overrideFreq != null) {
                overrideFreq + offsetMhz
            } else {
                regionSpec.freqStartMhz + (bwMhz / 2.0) + (slotZeroBased * bwMhz) + offsetMhz
            }

            val rxSens = computeRxSensitivityDbm(
                bandwidthKhz = bandwidthKhz,
                spreadFactor = spreadFactor,
                noiseFigureDb = DEFAULT_NOISE_FIGURE_DB
            )

            return ConnectedRadioRfProfile(
                regionCode = regionSpec.regionCode,
                channelSlot = channelSlot,
                channelName = resolvedChannelName,
                frequencyMhz = centerFreqMhz,
                modemPreset = presetKey,
                modemPresetLabel = presetLabel,
                usePreset = lora.use_preset,
                bandwidthKhz = bandwidthKhz,
                spreadFactor = spreadFactor,
                codingRateDenom = codingRateDenom,
                rxSensitivityDbm = rxSens,
                isOverrideFrequency = overrideFreq != null,
                isLiveConnected = isLiveConnected,
                updatedAtMs = updatedAtMs
            )
        }

        private fun decodeLoRaBandwidthKhz(rawBw: Int): Double = when (rawBw) {
            0 -> 250.0
            31 -> 31.25
            62 -> 62.5
            125 -> 125.0
            250 -> 250.0
            500 -> 500.0
            else -> if (rawBw >= 10_000) rawBw / 1000.0 else rawBw.toDouble().coerceAtLeast(7.8)
        }

        private fun decodeCodingRateDenom(rawCr: Int): Int = when {
            rawCr in 5..8 -> rawCr
            rawCr in 1..4 -> rawCr + 4
            else -> 5
        }

        fun formatFrequencyMhz(freqMhz: Double): String {
            return String.format(Locale.US, "%.3f", freqMhz)
                .trimEnd('0')
                .let { if (it.endsWith('.')) "${it}0" else it }
        }

        fun formatBandwidthKhz(bwKhz: Double): String {
            return if (bwKhz % 1.0 == 0.0) {
                bwKhz.toInt().toString()
            } else {
                String.format(Locale.US, "%.2f", bwKhz).trimEnd('0').trimEnd('.')
            }
        }
    }
}

class ConnectedRadioRfProfileRepository(
    private val dataStore: DataStore<Preferences>,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) {
    constructor(
        context: Context,
        scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    ) : this(
        dataStore = context.applicationContext.connectedRadioRfDataStore,
        scope = scope
    )

    private val stateLock = Any()
    private val persistMutex = Mutex()
    private var lastPersistedAtMs: Long = 0L
    private var lastLoraConfig: Config.LoRaConfig? = null
    private var lastPrimaryChannelName: String? = null
    private var isBleConnected: Boolean = false

    private val _profile = MutableStateFlow(ConnectedRadioRfProfile.DEFAULT)
    val profile: StateFlow<ConnectedRadioRfProfile> = _profile.asStateFlow()

    val persistedProfileFlow: Flow<ConnectedRadioRfProfile> = dataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { prefs -> prefs.toProfile(isLiveConnected = isBleConnected) }

    init {
        scope.launch {
            val loaded = persistedProfileFlow.first()
            persistMutex.withLock {
                if (loaded.updatedAtMs > lastPersistedAtMs) {
                    lastPersistedAtMs = loaded.updatedAtMs
                }
            }
            synchronized(stateLock) {
                _profile.update { current ->
                    if (current.updatedAtMs > 0L) {
                        current
                    } else {
                        loaded.copy(isLiveConnected = isBleConnected)
                    }
                }
            }
        }
    }

    fun onConnectionStatusChanged(status: BleConnectionStatus) {
        val connected = status == BleConnectionStatus.CONNECTED
        synchronized(stateLock) {
            isBleConnected = connected
            _profile.update { it.copy(isLiveConnected = connected) }
        }
    }

    fun onLoraConfigReceived(
        lora: Config.LoRaConfig,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val computed: ConnectedRadioRfProfile
        synchronized(stateLock) {
            lastLoraConfig = lora
            computed = ConnectedRadioRfProfile.computeFromProto(
                lora = lora,
                primaryChannelName = lastPrimaryChannelName,
                isLiveConnected = isBleConnected,
                updatedAtMs = nowMs
            )
            _profile.value = computed
        }
        persistProfile(computed)
    }

    fun onPrimaryChannelReceived(
        channelName: String?,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val normalizedName = channelName?.trim()?.takeIf { it.isNotEmpty() }
        var computed: ConnectedRadioRfProfile? = null
        synchronized(stateLock) {
            lastPrimaryChannelName = normalizedName
            val lora = lastLoraConfig
            if (lora != null) {
                computed = ConnectedRadioRfProfile.computeFromProto(
                    lora = lora,
                    primaryChannelName = normalizedName,
                    isLiveConnected = isBleConnected,
                    updatedAtMs = nowMs
                )
                _profile.value = computed!!
            } else if (normalizedName != null) {
                val cur = _profile.value
                val defaultSpec = RegionBandSpec("US", 902.0, 928.0)
                val bwMhz = (cur.bandwidthKhz / 1000.0).coerceAtLeast(0.0078)
                val numCh = floor((defaultSpec.freqEndMhz - defaultSpec.freqStartMhz) / bwMhz)
                    .toInt()
                    .coerceAtLeast(1)
                val slotZero = ConnectedRadioRfProfile.djb2SlotZeroBased(normalizedName, numCh)
                computed = cur.copy(
                    channelName = normalizedName,
                    channelSlot = slotZero + 1,
                    frequencyMhz = defaultSpec.freqStartMhz + (bwMhz / 2.0) + slotZero * bwMhz,
                    updatedAtMs = nowMs
                )
                _profile.value = computed!!
            }
        }
        computed?.let(::persistProfile)
    }

    private fun persistProfile(profile: ConnectedRadioRfProfile) {
        scope.launch {
            persistMutex.withLock {
                // BLE callbacks can persist out of order. Never let an older snapshot
                // overwrite a newer one, or waiters for the latest timestamp hang.
                if (profile.updatedAtMs < lastPersistedAtMs) return@withLock
                runCatching {
                    dataStore.edit { prefs ->
                        prefs[KEY_REGION_CODE] = profile.regionCode
                        prefs[KEY_CHANNEL_SLOT] = profile.channelSlot
                        prefs[KEY_CHANNEL_NAME] = profile.channelName
                        prefs[KEY_FREQUENCY_MHZ] = profile.frequencyMhz
                        prefs[KEY_MODEM_PRESET] = profile.modemPreset
                        prefs[KEY_MODEM_PRESET_LABEL] = profile.modemPresetLabel
                        prefs[KEY_USE_PRESET] = profile.usePreset
                        prefs[KEY_BANDWIDTH_KHZ] = profile.bandwidthKhz
                        prefs[KEY_SPREAD_FACTOR] = profile.spreadFactor
                        prefs[KEY_CODING_RATE_DENOM] = profile.codingRateDenom
                        prefs[KEY_RX_SENSITIVITY_DBM] = profile.rxSensitivityDbm
                        prefs[KEY_IS_OVERRIDE_FREQ] = profile.isOverrideFrequency
                        prefs[KEY_UPDATED_AT_MS] = profile.updatedAtMs
                    }
                    lastPersistedAtMs = profile.updatedAtMs
                }
            }
        }
    }

    private fun Preferences.toProfile(isLiveConnected: Boolean): ConnectedRadioRfProfile {
        val def = ConnectedRadioRfProfile.DEFAULT
        val bwKhz = this[KEY_BANDWIDTH_KHZ] ?: def.bandwidthKhz
        val sf = this[KEY_SPREAD_FACTOR] ?: def.spreadFactor
        return ConnectedRadioRfProfile(
            regionCode = this[KEY_REGION_CODE] ?: def.regionCode,
            channelSlot = this[KEY_CHANNEL_SLOT] ?: def.channelSlot,
            channelName = this[KEY_CHANNEL_NAME] ?: def.channelName,
            frequencyMhz = this[KEY_FREQUENCY_MHZ] ?: def.frequencyMhz,
            modemPreset = this[KEY_MODEM_PRESET] ?: def.modemPreset,
            modemPresetLabel = this[KEY_MODEM_PRESET_LABEL] ?: def.modemPresetLabel,
            usePreset = this[KEY_USE_PRESET] ?: def.usePreset,
            bandwidthKhz = bwKhz,
            spreadFactor = sf,
            codingRateDenom = this[KEY_CODING_RATE_DENOM] ?: def.codingRateDenom,
            rxSensitivityDbm = this[KEY_RX_SENSITIVITY_DBM]
                ?: ConnectedRadioRfProfile.computeRxSensitivityDbm(bwKhz, sf),
            isOverrideFrequency = this[KEY_IS_OVERRIDE_FREQ] ?: def.isOverrideFrequency,
            isLiveConnected = isLiveConnected,
            updatedAtMs = this[KEY_UPDATED_AT_MS] ?: 0L
        )
    }

    companion object {
        private val KEY_REGION_CODE = stringPreferencesKey("rf_region_code")
        private val KEY_CHANNEL_SLOT = intPreferencesKey("rf_channel_slot")
        private val KEY_CHANNEL_NAME = stringPreferencesKey("rf_channel_name")
        private val KEY_FREQUENCY_MHZ = doublePreferencesKey("rf_frequency_mhz")
        private val KEY_MODEM_PRESET = stringPreferencesKey("rf_modem_preset")
        private val KEY_MODEM_PRESET_LABEL = stringPreferencesKey("rf_modem_preset_label")
        private val KEY_USE_PRESET = booleanPreferencesKey("rf_use_preset")
        private val KEY_BANDWIDTH_KHZ = doublePreferencesKey("rf_bandwidth_khz")
        private val KEY_SPREAD_FACTOR = intPreferencesKey("rf_spread_factor")
        private val KEY_CODING_RATE_DENOM = intPreferencesKey("rf_coding_rate_denom")
        private val KEY_RX_SENSITIVITY_DBM = doublePreferencesKey("rf_rx_sensitivity_dbm")
        private val KEY_IS_OVERRIDE_FREQ = booleanPreferencesKey("rf_is_override_freq")
        private val KEY_UPDATED_AT_MS = longPreferencesKey("rf_updated_at_ms")
    }
}
