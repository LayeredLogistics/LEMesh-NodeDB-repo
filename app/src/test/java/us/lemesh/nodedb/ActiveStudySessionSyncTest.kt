package us.lemesh.nodedb

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import us.lemesh.nodedb.data.ActiveStudySessionRepository
import us.lemesh.nodedb.data.ActiveStudySessionState
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.RfEnvironmentStateHolder
import us.lemesh.nodedb.ui.BridgeModeActions
import us.lemesh.nodedb.ui.BridgeUiState
import us.lemesh.nodedb.ui.BridgeViewModel
import us.lemesh.nodedb.ui.LidarStreetViewModel
import us.lemesh.nodedb.ui.MeshRfWorkspaceScreen
import us.lemesh.nodedb.ui.NodeMapUiState
import us.lemesh.nodedb.ui.NodeSiteConfigState
import us.lemesh.nodedb.ui.PinPlacementMode
import us.lemesh.nodedb.ui.ViewshedModeActions
import us.lemesh.nodedb.ui.ViewshedUiState
import us.lemesh.nodedb.ui.ViewshedViewModel
import us.lemesh.nodedb.ui.state.MapViewportState
import us.lemesh.nodedb.ui.state.MapViewportStateHolder
import us.lemesh.nodedb.ui.state.RfWorkspaceCoordinator
import us.lemesh.nodedb.ui.state.WorkspaceMode
import us.lemesh.nodedb.ui.theme.LEMeshTheme
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ActiveStudySessionSyncTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleNode(
        num: Long,
        id: String,
        longName: String,
        shortName: String,
        lat: Double,
        lon: Double,
        isConfigLocked: Boolean = false
    ): MeshNode = MeshNode(
        num = num,
        id = id,
        longName = longName,
        shortName = shortName,
        hwModel = "RAK4631",
        role = "ROUTER",
        latitude = lat,
        longitude = lon,
        altitude = 240,
        antennaHeightFeet = 40.0,
        txPowerDbm = 27.0,
        antennaGainDbi = 5.8,
        cableLossDb = 0.5,
        isFavorite = true,
        rawJson = "{}",
        isConfigLocked = isConfigLocked
    )

    private fun createIsolatedRepository(app: Application, name: String): ActiveStudySessionRepository {
        val file = File(app.cacheDir, "study_session_$name.preferences_pb").apply {
            if (exists()) delete()
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val dataStore = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { file }
        )
        return ActiveStudySessionRepository(
            context = app,
            scope = scope,
            dataStoreOverride = dataStore
        )
    }

    @Test
    fun repositoryPersistsTxRxConfigsAcrossDataStoreReload() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val file = File(app.cacheDir, "study_session_persist.preferences_pb").apply {
            if (exists()) delete()
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val dataStore = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { file }
        )
        val repo1 = ActiveStudySessionRepository(app, scope = scope, dataStoreOverride = dataStore)
        val tx = NodeSiteConfigState(
            hwModel = "HELTEC_V3",
            mastHeightFeet = 55.0,
            txPowerDbm = 29.0,
            antennaGainDbi = 6.0,
            cableLossDb = 1.0,
            isConfigLocked = true,
            latitude = 42.141,
            longitude = -80.062,
            siteLabel = "Presque Isle Tower",
            shortName = "PI-TWR",
            sourceNodeKey = "node_101",
            sourceNodeNum = 101L
        )
        val rx = NodeSiteConfigState(
            hwModel = "TBEAM",
            mastHeightFeet = 22.0,
            txPowerDbm = 22.0,
            antennaGainDbi = 3.0,
            cableLossDb = 0.5,
            latitude = 42.105,
            longitude = -80.095,
            siteLabel = "Harbor View",
            shortName = "HRBR",
            sourceNodeKey = "node_102",
            sourceNodeNum = 102L
        )

        repo1.updateSession(tx, rx, WorkspaceMode.VIEWSHED)
        repo1.persistNow()

        val repo2 = ActiveStudySessionRepository(app, scope = scope, dataStoreOverride = dataStore)
        val reloaded = repo2.reloadFromDiskForTest()
        assertEquals(WorkspaceMode.VIEWSHED, reloaded.lastModifiedInTab)
        assertNotNull(reloaded.txSiteConfig)
        assertNotNull(reloaded.rxSiteConfig)
        assertEquals("PI-TWR", reloaded.txSiteConfig!!.shortName)
        assertEquals(55.0, reloaded.txSiteConfig!!.mastHeightFeet, 1e-3)
        assertEquals(29.0, reloaded.txSiteConfig!!.txPowerDbm, 1e-3)
        assertTrue(reloaded.txSiteConfig!!.isConfigLocked)
        assertEquals("HRBR", reloaded.rxSiteConfig!!.shortName)
        assertEquals(42.105, reloaded.rxSiteConfig!!.latitude!!, 1e-5)
    }

    @Test
    fun viewshedBridgeAndLidarSyncBidirectionallyViaStudyRepository() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val repo = createIsolatedRepository(app, "bidirectional")
        val viewport = MapViewportStateHolder()
        val coordinator = RfWorkspaceCoordinator()
        val env = RfEnvironmentStateHolder()

        val viewshedVm = ViewshedViewModel(app, viewport, coordinator, env, repo)
        val bridgeVm = BridgeViewModel(app, viewport, coordinator, env, repo)
        val lidarVm = LidarStreetViewModel(app, viewport, coordinator, env, repo)

        val txNode = sampleNode(501L, "!000001f5", "Erie Roof", "ERIE", 42.1292, -80.0851)
        val rxNode = sampleNode(502L, "!000001f6", "Bayfront Pier", "BAY", 42.1380, -80.0950)

        // Place TX & RX on Viewshed -> Bridge and LiDAR (TX) sync automatically
        viewshedVm.selectExistingNode(txNode)
        viewshedVm.selectRxNode(rxNode)
        composeRule.waitForIdle()

        assertEquals(42.1292, bridgeVm.uiState.value.txLat!!, 1e-5)
        assertEquals(42.1380, bridgeVm.uiState.value.rxLat!!, 1e-5)
        assertEquals("ERIE", bridgeVm.uiState.value.txSiteConfig?.shortName)
        assertEquals("BAY", bridgeVm.uiState.value.rxSiteConfig?.shortName)
        assertEquals(42.1292, lidarVm.uiState.value.txLat!!, 1e-5)

        // Edit TX mast height & power from Bridge -> syncs back to Viewshed and LiDAR
        val updatedTx = bridgeVm.uiState.value.txSiteConfig!!.copy(
            mastHeightFeet = 48.0,
            txPowerDbm = 30.0,
            antennaGainDbi = 7.5
        )
        bridgeVm.updateTxSiteConfig(updatedTx)
        composeRule.waitForIdle()

        assertEquals(48.0, viewshedVm.uiState.value.txSiteConfig!!.mastHeightFeet, 1e-2)
        assertEquals(30.0f, viewshedVm.uiState.value.txPowerDbm, 1e-2f)
        assertEquals(7.5f, viewshedVm.uiState.value.antennaGainDbi, 1e-2f)
        assertEquals(48.0f, lidarVm.uiState.value.txHeightFt, 1e-2f)
        assertEquals(30.0f, lidarVm.uiState.value.txPowerDbm, 1e-2f)

        // Swap on Viewshed -> Bridge swaps TX & RX
        viewshedVm.swapTxAndRx()
        composeRule.waitForIdle()
        assertEquals(42.1380, bridgeVm.uiState.value.txLat!!, 1e-5)
        assertEquals(42.1292, bridgeVm.uiState.value.rxLat!!, 1e-5)

        // Reset on Bridge -> Viewshed & LiDAR clear cleanly
        bridgeVm.resetBridgeAll()
        composeRule.waitForIdle()
        assertNull(viewshedVm.uiState.value.txLat)
        assertNull(viewshedVm.uiState.value.rxLat)
        assertNull(lidarVm.uiState.value.txLat)
        assertFalse(repo.session.value.hasAnyEndpoint)
    }

    @Test
    @Config(qualifiers = "w412dp-h860dp")
    fun meshCleanSlateMenuHandoffSyncedBadgesSheetEditAndLockedResetDialog() {
        var activeMode by mutableStateOf(WorkspaceMode.MESH)
        val initialTx = NodeSiteConfigState(
            mastHeightFeet = 45.0,
            txPowerDbm = 28.0,
            antennaGainDbi = 5.0,
            isConfigLocked = true,
            latitude = 42.1292,
            longitude = -80.0851,
            siteLabel = "Erie Mast",
            shortName = "EERIE",
            sourceNodeKey = "node_tx"
        )
        val initialRx = NodeSiteConfigState(
            mastHeightFeet = 20.0,
            txPowerDbm = 22.0,
            antennaGainDbi = 3.0,
            latitude = 42.1400,
            longitude = -80.0700,
            siteLabel = "Bayfront RX",
            shortName = "BAY",
            sourceNodeKey = "node_rx"
        )
        var studySession by mutableStateOf(
            ActiveStudySessionState(
                txSiteConfig = initialTx,
                rxSiteConfig = initialRx,
                lastModifiedInTab = WorkspaceMode.BRIDGE
            )
        )
        var viewshedState by mutableStateOf(
            ViewshedUiState(
                txLat = initialTx.latitude,
                txLon = initialTx.longitude,
                siteLabel = initialTx.siteLabel,
                txConfigLocked = true,
                rxLat = initialRx.latitude,
                rxLon = initialRx.longitude,
                rxLabel = initialRx.siteLabel,
                txSiteConfig = initialTx,
                rxSiteConfig = initialRx,
                isCoverageStale = true
            )
        )
        var bridgeState by mutableStateOf(
            BridgeUiState(
                txLat = initialTx.latitude,
                txLon = initialTx.longitude,
                txLabel = initialTx.siteLabel,
                txConfigLocked = true,
                rxLat = initialRx.latitude,
                rxLon = initialRx.longitude,
                rxLabel = initialRx.siteLabel,
                txSiteConfig = initialTx,
                rxSiteConfig = initialRx
            )
        )

        composeRule.setContent {
            LEMeshTheme {
                Box(modifier = Modifier.size(412.dp, 860.dp)) {
                    MeshRfWorkspaceScreen(
                        activeMode = activeMode,
                        viewportState = MapViewportState(),
                        meshState = NodeMapUiState(),
                        viewshedState = viewshedState,
                        bridgeState = bridgeState,
                        activeStudySession = studySession,
                        viewshedActions = ViewshedModeActions(
                            onTogglePlacementMode = { m ->
                                viewshedState = viewshedState.copy(placementMode = m)
                            },
                            onClearAllAndStartFresh = {
                                viewshedState = ViewshedUiState()
                                bridgeState = BridgeUiState()
                                studySession = ActiveStudySessionState()
                            }
                        ),
                        bridgeActions = BridgeModeActions(
                            onTogglePlacementMode = { m ->
                                bridgeState = bridgeState.copy(placementMode = m)
                            }
                        ),
                        onUpdateStudyTxConfig = { updated ->
                            studySession = studySession.copy(txSiteConfig = updated)
                            viewshedState = viewshedState.copy(txSiteConfig = updated)
                            bridgeState = bridgeState.copy(txSiteConfig = updated)
                        },
                        onUpdateStudyRxConfig = { updated ->
                            studySession = studySession.copy(rxSiteConfig = updated)
                            viewshedState = viewshedState.copy(rxSiteConfig = updated)
                            bridgeState = bridgeState.copy(rxSiteConfig = updated)
                        },
                        onSwitchMode = { activeMode = it },
                        initialTopCardExpanded = false
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // 1. MESH tab has no constant Place TX / RX bar
        composeRule.onNodeWithTag("persistent_tx_rx_placement_strip").assertDoesNotExist()
        composeRule.onNodeWithTag("viewshed_place_tx_button").assertDoesNotExist()

        // Switching to Viewshed via bottom nav and expanding drawer arms TX placement
        composeRule.onNodeWithTag("nav_tab_tools").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tools_tile_viewshed").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("viewshed_drawer_toggle").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("viewshed_place_tx_button").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(WorkspaceMode.VIEWSHED, activeMode)
        assertEquals(PinPlacementMode.PLACE_TX, viewshedState.placementMode)

        // 2. Expanded VIEWSHED drawer displays configured summaries, Synced TX/RX + Stale badges, and Edit TX/RX
        composeRule.onNodeWithText("TX: EERIE • 28 dBm • 45 ft").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("RX: BAY • 22 dBm • 20 ft").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("synced_tx_rx_badge").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("viewshed_stale_sync_badge").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("study_edit_tx_button").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("study_endpoint_config_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("study_endpoint_config_close").performClick()
        composeRule.waitForIdle()

        // 3. Clicking Reset while TX is locked prompts confirmation dialog instead of wiping immediately
        composeRule.onNodeWithTag("viewshed_clear_pins_button").assertIsEnabled().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("locked_site_reset_dialog").assertIsDisplayed()
        assertNotNull(viewshedState.txLat)
        composeRule.onNodeWithTag("locked_site_reset_confirm").performClick()
        composeRule.waitForIdle()
        assertNull(viewshedState.txLat)
        assertFalse(studySession.hasAnyEndpoint)
        composeRule.onNodeWithTag("viewshed_clear_pins_button").assertIsNotEnabled()
    }
}
