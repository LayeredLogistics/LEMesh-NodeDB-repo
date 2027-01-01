package us.lemesh.nodedb.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Groups workspace sheet visibility so [MeshRfWorkspaceScreen] stays under the
 * JVM method-slot limit after Phase 2 node-detail state was added.
 */
class WorkspaceSheetFlags {
    var showSavedLayersSheet by mutableStateOf(false)
    var showFiltersSheet by mutableStateOf(false)
    var showMapToolsSheet by mutableStateOf(false)
    var showSaveLayerDialog by mutableStateOf(false)
    var showExportDialog by mutableStateOf(false)
    var showOfflineMapsDialog by mutableStateOf(false)
    var showLiveSyncSheet by mutableStateOf(false)
    var showNetworkSettings by mutableStateOf(false)
    var showPacketFirehoseSheet by mutableStateOf(false)
    var showMeshCommsSheet by mutableStateOf(false)
    var showConfirmRangeTestDialog by mutableStateOf(false)
    var showRemoteAdminSheet by mutableStateOf(false)
    var showOutreachSettingsSheet by mutableStateOf(false)
    var showBrandingSettingsSheet by mutableStateOf(false)
    var showAboutSheet by mutableStateOf(false)
    var showConnectedRadioSettings by mutableStateOf(false)
    var showWaypointSheet by mutableStateOf(false)
    var showOutreachExportSheet by mutableStateOf(false)
}
