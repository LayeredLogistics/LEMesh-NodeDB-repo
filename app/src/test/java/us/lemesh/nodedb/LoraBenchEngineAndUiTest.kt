package us.lemesh.nodedb

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import us.lemesh.nodedb.data.BenchMarginTier
import us.lemesh.nodedb.data.LoraBenchConfig
import us.lemesh.nodedb.data.LoraBenchEngine
import us.lemesh.nodedb.data.LowDataRateMode
import us.lemesh.nodedb.data.MeshGeoUtils
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.MeshtasticPhyProfile
import us.lemesh.nodedb.ui.BridgeUiState
import us.lemesh.nodedb.ui.TechLoraBenchCard
import us.lemesh.nodedb.ui.ViewshedUiState
import us.lemesh.nodedb.ui.theme.LEMeshTheme
import kotlin.math.ceil
import kotlin.math.log10
import kotlin.math.pow

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LoraBenchEngineAndUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun loraBenchEngine_matchesExactSemtechSx126xPhysicsAndLdroRules() {
        // Test SF11 / BW 250kHz / CR 4/5 / 48B payload / 16 preamble / CRC on / Explicit header / LDRO AUTO
        val cfg = LoraBenchConfig(
            spreadingFactor = 11,
            bandwidthHz = 250_000.0,
            codingRateDenom = 5,
            frequencyMhz = 906.875f,
            payloadBytes = 48,
            preambleSymbols = 16,
            crcEnabled = true,
            implicitHeader = false,
            lowDataRateMode = LowDataRateMode.AUTO,
            txPowerDbm = 22.0f,
            txAntennaGainDbi = 3.0f,
            txCableLossDb = 0.5f,
            rxAntennaGainDbi = 3.0f,
            rxCableLossDb = 0.5f,
            noiseFigureDb = 5.0f,
            distanceKm = 15.0f,
            txCurrentMa = 115.0f
        )
        val res = LoraBenchEngine.evaluate(cfg, packVoltage = 3.7)

        // Symbol duration: 2048 / 250000 = 8.192 ms (< 16.38 ms => DE = 0 in AUTO)
        assertEquals(8.192, res.tSymMs, 1e-6)
        assertFalse(res.lowDataRateOptEnabled)

        val expectedPreambleMs = (16 + 4.25) * 8.192 // 165.888
        assertEquals(expectedPreambleMs, res.tPreambleMs, 1e-6)

        val expectedPayloadSyms = 8 + ceil((8 * 48 - 4 * 11 + 28 + 16).toDouble() / (4 * 11)).toInt() * 5 // 8 + 9*5 = 53
        assertEquals(expectedPayloadSyms, res.payloadSymCount)
        assertEquals(expectedPreambleMs + expectedPayloadSyms * 8.192, res.totalAirtimeMs, 1e-6)

        val expectedBitrate = 11.0 * (250_000.0 / 2048.0) * (4.0 / 5.0)
        assertEquals(expectedBitrate, res.effectiveBitrateBps, 1e-6)

        val expectedSens = -174.0 + 10.0 * log10(250_000.0) + 5.0 - 17.5
        assertEquals(expectedSens, res.rxSensitivityDbm, 1e-6)

        val expectedMapl = 22.0 + 3.0 - 0.5 + 3.0 - 0.5 - expectedSens
        assertEquals(expectedMapl, res.maplDb, 1e-6)

        val expectedFspl = 32.44 + 20.0 * log10(15.0) + 20.0 * log10(906.875)
        assertEquals(expectedFspl, res.fsplDb, 1e-6)
        assertEquals(expectedMapl - expectedFspl, res.benchLinkMarginDb, 1e-6)

        val expectedMaxLos = 10.0.pow((expectedMapl - 32.44 - 20.0 * log10(906.875)) / 20.0)
        assertEquals(expectedMaxLos, res.maxTheoreticalLosKm, 1e-6)

        val expectedEnergyMwh = (115.0 / 1000.0) * 3.7 * (res.totalAirtimeMs / 3_600_000.0) * 1000.0
        val expectedChargeUah = 115.0 * (res.totalAirtimeMs / 3_600_000.0) * 1000.0
        assertEquals(expectedEnergyMwh, res.txEnergyMwh, 1e-6)
        assertEquals(expectedChargeUah, res.txChargeMicroAh, 1e-6)
        assertEquals((60_000.0 * 0.10) / res.totalAirtimeMs, res.maxPacketsPerMinAt10PctDuty, 1e-6)

        // AUTO LDRO enables when tSymMs >= 16.38 ms (e.g., SF11 @ 125 kHz => tSym = 16.384 ms)
        val ldroAutoOn = LoraBenchEngine.evaluate(
            cfg.copy(spreadingFactor = 11, bandwidthHz = 125_000.0, lowDataRateMode = LowDataRateMode.AUTO)
        )
        assertEquals(16.384, ldroAutoOn.tSymMs, 1e-6)
        assertTrue(ldroAutoOn.lowDataRateOptEnabled)

        // FORCE_OFF overrides AUTO even at SF12 / 62.5 kHz
        val ldroForceOff = LoraBenchEngine.evaluate(
            cfg.copy(spreadingFactor = 12, bandwidthHz = 62_500.0, lowDataRateMode = LowDataRateMode.FORCE_OFF)
        )
        assertFalse(ldroForceOff.lowDataRateOptEnabled)

        // SF7..SF12 sweep returns 6 monotonic sensitivity/airtime entries
        val sweep = LoraBenchEngine.evaluateSfSweep(cfg)
        assertEquals(6, sweep.size)
        assertEquals(listOf(7, 8, 9, 10, 11, 12), sweep.map { it.spreadingFactor })
        assertTrue(sweep.zipWithNext().all { (a, b) -> b.totalAirtimeMs > a.totalAirtimeMs })
        assertTrue(sweep.zipWithNext().all { (a, b) -> b.rxSensitivityDbm < a.rxSensitivityDbm })

        // Margin tiers (TX floor is 18 dBm)
        assertEquals(BenchMarginTier.STRONG, LoraBenchEngine.evaluate(cfg.copy(distanceKm = 5.0f)).marginTier)
        assertEquals(
            BenchMarginTier.MARGINAL,
            LoraBenchEngine.evaluate(
                cfg.copy(
                    distanceKm = 120.0f,
                    txPowerDbm = 18.0f,
                    txAntennaGainDbi = -2.0f,
                    rxAntennaGainDbi = -2.0f
                )
            ).marginTier
        )
        assertEquals(
            BenchMarginTier.DEFICIT,
            LoraBenchEngine.evaluate(
                cfg.copy(
                    distanceKm = 150.0f,
                    txPowerDbm = 18.0f,
                    txAntennaGainDbi = -3.0f,
                    rxAntennaGainDbi = -3.0f,
                    txCableLossDb = 6.0f,
                    rxCableLossDb = 6.0f,
                    noiseFigureDb = 12.0f
                )
            ).marginTier
        )
    }

    @Test
    @Config(qualifiers = "w412dp-h840dp")
    fun techLoraBenchCard_controlsMatrixPhyBarAndPullMapLinkWorkWithoutPresets() {
        var config by mutableStateOf(LoraBenchConfig())
        var lastMessage by mutableStateOf<String?>(null)

        val txNode = MeshNode(
            num = 0x1111L,
            id = "!00001111",
            longName = "TX Ridge",
            shortName = "TXRG",
            hwModel = "STATION_G2",
            role = "ROUTER",
            latitude = 42.1000,
            longitude = -80.1000,
            altitude = 250,
            hopsAway = 0,
            viaMqtt = false,
            isFavorite = false,
            isSelf = false,
            snr = 7.0,
            rssi = -80,
            lastHeard = 1_750_000_000L,
            deviceMetrics = null,
            environmentMetrics = null,
            rawJson = "{}",
            cableLossDb = 1.2
        )
        val rxNode = MeshNode(
            num = 0x2222L,
            id = "!00002222",
            longName = "RX Valley",
            shortName = "RXVL",
            hwModel = "RAK4631",
            role = "CLIENT",
            latitude = 42.2000,
            longitude = -80.0000,
            altitude = 210,
            hopsAway = 0,
            viaMqtt = false,
            isFavorite = false,
            isSelf = false,
            snr = 6.5,
            rssi = -84,
            lastHeard = 1_750_000_000L,
            deviceMetrics = null,
            environmentMetrics = null,
            rawJson = "{}",
            cableLossDb = 0.8
        )
        val expectedPullDistKm = MeshGeoUtils.haversineKm(42.1000, -80.1000, 42.2000, -80.0000).toFloat()

        val bridgeState = BridgeUiState(
            txLat = 42.1000,
            txLon = -80.1000,
            txNode = txNode,
            rxLat = 42.2000,
            rxLon = -80.0000,
            rxNode = rxNode,
            frequencyText = "914.875",
            txPowerDbm = 27f,
            txAntennaGainDbi = 5.8f,
            rxAntennaGainDbi = 4.2f
        )

        composeRule.setContent {
            LEMeshTheme {
                Box(
                    modifier = Modifier
                        .size(width = 412.dp, height = 840.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    TechLoraBenchCard(
                        config = config,
                        packVoltage = 12.8,
                        viewshedState = ViewshedUiState(),
                        bridgeState = bridgeState,
                        onConfigChange = { config = it },
                        onShowMessage = { lastMessage = it }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Zero generic hardware presets
        composeRule.onNodeWithText("Heltec", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("RAK", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("1W Router", substring = true).assertDoesNotExist()

        // Core sections present
        composeRule.onNodeWithTag("tech_lora_bench_card").assertIsDisplayed()
        composeRule.onNodeWithTag("tech_lora_kpi_grid").assertIsDisplayed()
        composeRule.onNodeWithTag("tech_lora_ops_strip").assertIsDisplayed()

        // Manual PHY bar & frequency controls removed; live BLE RF telemetry pill displayed instead
        composeRule.onNodeWithTag("tech_lora_phy_bar").assertDoesNotExist()
        composeRule.onNodeWithTag("tech_lora_slider_freq").assertDoesNotExist()
        composeRule.onNodeWithTag("tech_lora_input_freq").assertDoesNotExist()
        composeRule.onNodeWithTag("live_radio_rf_telemetry_pill").performScrollTo().assertIsDisplayed()

        // Manually change CR -> automatically switches PHY profile to CUSTOM
        composeRule.onNodeWithTag("tech_lora_cr_7").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(MeshtasticPhyProfile.CUSTOM, config.activePhyProfile)
        assertEquals(7, config.codingRateDenom)

        // Preamble editable box accepts >64 up to 65535
        composeRule.onNodeWithTag("tech_lora_input_preamble").performScrollTo().performTextReplacement("1024")
        composeRule.onNodeWithTag("tech_lora_input_preamble").performImeAction()
        composeRule.waitForIdle()
        assertEquals(1024, config.preambleSymbols)

        // Negative antenna gain works via HybridNumericSliderRow
        composeRule.onNodeWithTag("tech_lora_input_tx_gain").performScrollTo().performTextReplacement("-2.5")
        composeRule.onNodeWithTag("tech_lora_input_tx_gain").performImeAction()
        composeRule.waitForIdle()
        assertEquals(-2.5f, config.txAntennaGainDbi, 1e-3f)

        // SF7-SF12 matrix rows are read-only reference comparisons and do not mutate SF
        val sfBeforeTap = config.spreadingFactor
        composeRule.onNodeWithTag("tech_lora_matrix_row_sf9").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(sfBeforeTap, config.spreadingFactor)

        // Pull Map Link copies active map TX/RX distance, frequency, power, gains, and cable losses
        composeRule.onNodeWithTag("tech_lora_pull_map_link_button")
            .performScrollTo()
            .assertIsEnabled()
            .performClick()
        composeRule.waitForIdle()
        assertEquals(expectedPullDistKm, config.distanceKm, 0.05f)
        assertEquals(914.875f, config.frequencyMhz, 1e-3f)
        assertEquals(27.0f, config.txPowerDbm, 1e-3f)
        assertEquals(5.8f, config.txAntennaGainDbi, 1e-3f)
        assertEquals(4.2f, config.rxAntennaGainDbi, 1e-3f)
        assertEquals(1.2f, config.txCableLossDb, 1e-3f)
        assertEquals(0.8f, config.rxCableLossDb, 1e-3f)
        assertTrue(lastMessage?.contains("Pulled map link") == true)
    }
}
