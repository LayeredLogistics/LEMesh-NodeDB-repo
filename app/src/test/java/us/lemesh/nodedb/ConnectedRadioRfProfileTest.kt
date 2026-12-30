package us.lemesh.nodedb

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.meshtastic.proto.Config
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config as RobolectricConfig
import us.lemesh.nodedb.data.BleConnectionStatus
import us.lemesh.nodedb.data.ConnectedRadioRfProfile
import us.lemesh.nodedb.data.ConnectedRadioRfProfileRepository
import us.lemesh.nodedb.data.MeshtasticPhyProfile
import java.io.File
import kotlin.math.log10

@RunWith(RobolectricTestRunner::class)
@RobolectricConfig(sdk = [35])
class ConnectedRadioRfProfileTest {

    @Test
    fun computeFromProto_usLongFastDefaultSlotAndSensitivity() {
        val lora = Config.LoRaConfig(
            use_preset = true,
            modem_preset = Config.LoRaConfig.ModemPreset.LONG_FAST,
            region = Config.LoRaConfig.RegionCode.US,
            channel_num = 0
        )

        val profile = ConnectedRadioRfProfile.computeFromProto(
            lora = lora,
            primaryChannelName = "LongFast",
            isLiveConnected = true,
            updatedAtMs = 1_000L
        )

        assertEquals("US", profile.regionCode)
        assertEquals(20, profile.channelSlot)
        assertEquals("LongFast", profile.channelName)
        assertEquals(906.875, profile.frequencyMhz, 1e-4)
        assertEquals("LONG_FAST", profile.modemPreset)
        assertEquals(MeshtasticPhyProfile.LONG_FAST, profile.phyProfile)
        assertEquals(11, profile.spreadFactor)
        assertEquals(250.0, profile.bandwidthKhz, 1e-4)
        assertEquals(5, profile.codingRateDenom)
        assertFalse(profile.isOverrideFrequency)
        assertTrue(profile.isLiveConnected)

        val expectedSens = -174.0 + 10.0 * log10(250_000.0) + 5.0 - 17.5
        assertEquals(expectedSens, profile.rxSensitivityDbm, 1e-4)
        assertTrue(profile.formatCompactTelemetryLine().contains("US"))
        assertTrue(profile.formatCompactTelemetryLine().contains("Slot 20"))
        assertTrue(profile.formatCompactTelemetryLine().contains("906.875 MHz"))
    }

    @Test
    fun computeFromProto_overrideFrequencyOffsetExplicitChannelNumAndCustomParams() {
        val overrideLora = Config.LoRaConfig(
            use_preset = true,
            modem_preset = Config.LoRaConfig.ModemPreset.MEDIUM_FAST,
            region = Config.LoRaConfig.RegionCode.US,
            override_frequency = 915.125f,
            frequency_offset = 0.25f
        )
        val overrideProfile = ConnectedRadioRfProfile.computeFromProto(overrideLora)
        assertTrue(overrideProfile.isOverrideFrequency)
        assertEquals(915.375, overrideProfile.frequencyMhz, 1e-4)
        assertEquals(9, overrideProfile.spreadFactor)
        assertTrue(overrideProfile.formatCompactTelemetryLine().contains("Override"))

        val explicitChannelLora = Config.LoRaConfig(
            use_preset = true,
            modem_preset = Config.LoRaConfig.ModemPreset.LONG_FAST,
            region = Config.LoRaConfig.RegionCode.US,
            channel_num = 10,
            frequency_offset = -0.125f
        )
        val explicitProfile = ConnectedRadioRfProfile.computeFromProto(explicitChannelLora)
        assertEquals(10, explicitProfile.channelSlot)
        assertEquals(902.0 + 0.125 + 9 * 0.250 - 0.125, explicitProfile.frequencyMhz, 1e-4)

        val customLora = Config.LoRaConfig(
            use_preset = false,
            region = Config.LoRaConfig.RegionCode.US,
            spread_factor = 9,
            bandwidth = 125,
            coding_rate = 3,
            channel_num = 1
        )
        val customProfile = ConnectedRadioRfProfile.computeFromProto(
            lora = customLora,
            primaryChannelName = "CustomLink"
        )
        assertFalse(customProfile.usePreset)
        assertEquals("CUSTOM", customProfile.modemPreset)
        assertEquals(MeshtasticPhyProfile.CUSTOM, customProfile.phyProfile)
        assertEquals(9, customProfile.spreadFactor)
        assertEquals(125.0, customProfile.bandwidthKhz, 1e-4)
        assertEquals(7, customProfile.codingRateDenom)
        assertEquals("CustomLink", customProfile.channelName)
    }

    @Test
    fun computeFromProto_nonUsRegionsComputeExpectedCenterFrequencies() {
        val eu868 = ConnectedRadioRfProfile.computeFromProto(
            lora = Config.LoRaConfig(
                use_preset = true,
                modem_preset = Config.LoRaConfig.ModemPreset.LONG_FAST,
                region = Config.LoRaConfig.RegionCode.EU_868
            )
        )
        assertEquals("EU_868", eu868.regionCode)
        assertEquals(1, eu868.channelSlot)
        assertEquals(869.525, eu868.frequencyMhz, 1e-4)

        val eu433 = ConnectedRadioRfProfile.computeFromProto(
            lora = Config.LoRaConfig(
                use_preset = true,
                modem_preset = Config.LoRaConfig.ModemPreset.SHORT_FAST,
                region = Config.LoRaConfig.RegionCode.EU_433
            ),
            primaryChannelName = "ShortFast"
        )
        assertEquals("EU_433", eu433.regionCode)
        assertEquals(7, eu433.spreadFactor)
        assertTrue(eu433.frequencyMhz in 433.0..434.0)

        val lora24 = ConnectedRadioRfProfile.computeFromProto(
            lora = Config.LoRaConfig(
                use_preset = true,
                modem_preset = Config.LoRaConfig.ModemPreset.LONG_FAST,
                region = Config.LoRaConfig.RegionCode.LORA_24
            )
        )
        assertEquals("LORA_24", lora24.regionCode)
        assertTrue(lora24.frequencyMhz in 2400.0..2483.5)

        val anz = ConnectedRadioRfProfile.computeFromProto(
            lora = Config.LoRaConfig(
                use_preset = true,
                modem_preset = Config.LoRaConfig.ModemPreset.MEDIUM_FAST,
                region = Config.LoRaConfig.RegionCode.ANZ
            ),
            primaryChannelName = "MediumFast"
        )
        assertEquals("ANZ", anz.regionCode)
        assertTrue(anz.frequencyMhz in 915.0..928.0)
    }

    @Test
    fun repository_handlesOutOfOrderDecodePersistsAcrossRestartsAndRetainsCachedOnDisconnect(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefsFile = File(context.filesDir, "test_connected_rf_${System.nanoTime()}.preferences_pb")
        prefsFile.delete()

        val scope1 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val ds1 = PreferenceDataStoreFactory.create(scope = scope1) { prefsFile }
        val repo1 = ConnectedRadioRfProfileRepository(dataStore = ds1, scope = scope1)

        // Primary channel arrives before LoRaConfig + live connected state
        repo1.onConnectionStatusChanged(BleConnectionStatus.CONNECTED)
        repo1.onPrimaryChannelReceived("FieldOps", nowMs = 10_000L)
        assertEquals("FieldOps", repo1.profile.value.channelName)
        assertTrue(repo1.profile.value.isLiveConnected)

        val loraAnz = Config.LoRaConfig(
            use_preset = true,
            modem_preset = Config.LoRaConfig.ModemPreset.MEDIUM_SLOW,
            region = Config.LoRaConfig.RegionCode.ANZ
        )
        repo1.onLoraConfigReceived(loraAnz, nowMs = 20_000L)

        val expected = ConnectedRadioRfProfile.computeFromProto(
            lora = loraAnz,
            primaryChannelName = "FieldOps",
            isLiveConnected = true,
            updatedAtMs = 20_000L
        )
        assertEquals(expected.regionCode, repo1.profile.value.regionCode)
        assertEquals(expected.channelSlot, repo1.profile.value.channelSlot)
        assertEquals(expected.frequencyMhz, repo1.profile.value.frequencyMhz, 1e-4)
        assertEquals("MEDIUM_SLOW", repo1.profile.value.modemPreset)
        assertEquals(10, repo1.profile.value.spreadFactor)

        // Wait until persisted to DataStore
        val persisted1 = withTimeout(5_000L) {
            repo1.persistedProfileFlow.first { it.updatedAtMs == 20_000L }
        }
        assertEquals(expected.frequencyMhz, persisted1.frequencyMhz, 1e-4)

        // Disconnect retains cached RF parameters and marks isLiveConnected = false
        repo1.onConnectionStatusChanged(BleConnectionStatus.OFFLINE)
        assertFalse(repo1.profile.value.isLiveConnected)
        assertEquals(expected.frequencyMhz, repo1.profile.value.frequencyMhz, 1e-4)
        assertEquals("FieldOps", repo1.profile.value.channelName)

        scope1.coroutineContext[Job]?.cancelAndJoin()

        // New repository instance reloads cached profile from DataStore
        val scope2 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val ds2 = PreferenceDataStoreFactory.create(scope = scope2) { prefsFile }
        val repo2 = ConnectedRadioRfProfileRepository(dataStore = ds2, scope = scope2)

        val reloaded = withTimeout(5_000L) {
            repo2.persistedProfileFlow.first { it.updatedAtMs == 20_000L }
        }
        assertEquals("ANZ", reloaded.regionCode)
        assertEquals("FieldOps", reloaded.channelName)
        assertEquals(expected.channelSlot, reloaded.channelSlot)
        assertEquals(expected.frequencyMhz, reloaded.frequencyMhz, 1e-4)
        assertEquals(expected.rxSensitivityDbm, reloaded.rxSensitivityDbm, 1e-4)
        assertEquals("MEDIUM_SLOW", reloaded.modemPreset)
        assertFalse(reloaded.isLiveConnected)

        // Ensure init collector updates StateFlow from DataStore
        var attempts = 0
        while (repo2.profile.value.updatedAtMs != 20_000L && attempts < 25) {
            delay(20L)
            attempts++
        }
        assertEquals("ANZ", repo2.profile.value.regionCode)
        assertEquals(expected.frequencyMhz, repo2.profile.value.frequencyMhz, 1e-4)
        assertFalse(repo2.profile.value.isLiveConnected)

        scope2.coroutineContext[Job]?.cancelAndJoin()
        prefsFile.delete()
    }
}
