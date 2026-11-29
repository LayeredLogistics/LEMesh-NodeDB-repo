package us.lemesh.nodedb.ui.state

import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.RelayBridgeEngine
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

enum class WorkspaceMode(val label: String) {
    MESH("Mesh Map"),
    VIEWSHED("Viewshed"),
    BRIDGE("Bridge Finder"),
    TELEMETRY("Telemetry"),
    TECH("Tech")
}

enum class TechSubTab(val label: String, val subtitle: String) {
    POWER("Power", "Solar & Battery"),
    RF_BENCH("RF Bench", "PHY & Spectrum"),
    FIELD("Field", "Compass & Tilt")
}

enum class ViewshedRangePreset(
    val label: String,
    val shortLabel: String,
    val isLidar: Boolean,
    val radiusMeters: Int,
    val radiusKm: Int
) {
    LIDAR_500M(
        label = "500m LiDAR",
        shortLabel = "500m LiDAR",
        isLidar = true,
        radiusMeters = 500,
        radiusKm = 1
    ),
    LIDAR_2KM(
        label = "2km LiDAR",
        shortLabel = "2km LiDAR",
        isLidar = true,
        radiusMeters = 2000,
        radiusKm = 2
    ),
    DEM_10KM(
        label = "10km DEM",
        shortLabel = "10km DEM",
        isLidar = false,
        radiusMeters = 10_000,
        radiusKm = 10
    ),
    DEM_30KM(
        label = "30km Regional",
        shortLabel = "30km Reg",
        isLidar = false,
        radiusMeters = 30_000,
        radiusKm = 30
    )
}

data class NodeRfPreset(
    val mastHeightMeters: Float,
    val txPowerDbm: Float,
    val antennaGainDbi: Float,
    val sensitivityDbm: Float
)

data class RfWorkspaceState(
    val activeMode: WorkspaceMode = WorkspaceMode.MESH,
    val selectedTechSubTab: TechSubTab = TechSubTab.POWER,
    val viewshedRangePreset: ViewshedRangePreset = ViewshedRangePreset.DEM_10KM,
    val lastHandoffSourceNodeKey: String? = null,
    val activeJobCount: Int = 0
)

class RfWorkspaceCoordinator {
    private val _state = MutableStateFlow(RfWorkspaceState())
    val state: StateFlow<RfWorkspaceState> = _state.asStateFlow()

    private val activeJobs = ConcurrentHashMap<String, Job>()

    fun switchMode(mode: WorkspaceMode) {
        if (_state.value.activeMode == mode) return
        // Cancel transient probe/debounce jobs from the outgoing mode without clearing solved RF outputs.
        when (_state.value.activeMode) {
            WorkspaceMode.MESH -> cancelJobsWithPrefix("mesh_transient_")
            WorkspaceMode.VIEWSHED -> {
                cancelJobsWithPrefix("viewshed_transient_")
                cancelJobsWithPrefix("lidar_transient_")
            }
            WorkspaceMode.BRIDGE -> cancelJobsWithPrefix("bridge_transient_")
            WorkspaceMode.TELEMETRY, WorkspaceMode.TECH -> Unit
        }
        _state.update { it.copy(activeMode = mode) }
    }

    fun selectTechSubTab(subTab: TechSubTab) {
        if (_state.value.selectedTechSubTab == subTab) return
        _state.update { it.copy(selectedTechSubTab = subTab) }
    }

    fun selectViewshedRangePreset(preset: ViewshedRangePreset) {
        if (_state.value.viewshedRangePreset == preset) return
        cancelJobsWithPrefix("viewshed_transient_")
        cancelJobsWithPrefix("lidar_transient_")
        _state.update { it.copy(viewshedRangePreset = preset) }
    }

    fun recordHandoff(node: MeshNode, targetMode: WorkspaceMode) {
        _state.update {
            it.copy(
                activeMode = targetMode,
                lastHandoffSourceNodeKey = node.stableKey
            )
        }
    }

    fun onPinDragStarted(mode: WorkspaceMode) {
        when (mode) {
            WorkspaceMode.VIEWSHED -> {
                cancelJobsWithPrefix("viewshed_")
                cancelJobsWithPrefix("lidar_")
            }
            WorkspaceMode.BRIDGE -> {
                cancelJobsWithPrefix("bridge_")
            }
            WorkspaceMode.MESH -> {
                cancelJobsWithPrefix("mesh_los_")
            }
            WorkspaceMode.TELEMETRY, WorkspaceMode.TECH -> Unit
        }
    }

    fun registerJob(key: String, job: Job) {
        activeJobs.put(key, job)?.cancel()
        updateActiveJobCount()
        job.invokeOnCompletion {
            activeJobs.remove(key, job)
            updateActiveJobCount()
        }
    }

    fun cancelJob(key: String) {
        activeJobs.remove(key)?.cancel()
        updateActiveJobCount()
    }

    fun cancelJobsWithPrefix(prefix: String) {
        val matchingKeys = activeJobs.keys.filter { it.startsWith(prefix) }
        matchingKeys.forEach { key ->
            activeJobs.remove(key)?.cancel()
        }
        updateActiveJobCount()
    }

    fun hasActiveJob(key: String): Boolean = activeJobs[key]?.isActive == true

    private fun updateActiveJobCount() {
        val count = activeJobs.values.count { it.isActive }
        _state.update { it.copy(activeJobCount = count) }
    }

    companion object {
        fun deriveNodeRfPreset(node: MeshNode): NodeRfPreset {
            val upperRole = node.role?.trim()?.uppercase(Locale.US).orEmpty()
            val upperHw = node.hwModel?.trim()?.uppercase(Locale.US).orEmpty()

            val heuristicMastHeight = when {
                "REPEATER" in upperRole || "ROUTER_LATE" in upperRole || upperRole == "ROUTER" -> 15f
                "ROUTER_CLIENT" in upperRole || "CLIENT_BASE" in upperRole -> 12f
                else -> 10f
            }

            val heuristicTxPower = when {
                "STATION_G2" in upperHw -> 30f
                "STATION_G1" in upperHw -> 27f
                "T_DECK" in upperHw || "TBEAM" in upperHw || "HELTEC" in upperHw || "RAK4631" in upperHw -> 22f
                else -> RelayBridgeEngine.DEFAULT_TX_POWER_DBM.toFloat()
            }

            val heuristicGainDbi = when {
                "REPEATER" in upperRole || upperRole == "ROUTER" || "ROUTER_LATE" in upperRole -> 5.8f
                "CLIENT_BASE" in upperRole -> 4.0f
                else -> RelayBridgeEngine.DEFAULT_ANTENNA_GAIN_DBI.toFloat()
            }

            val mastHeight = (node.antennaHeightFeet?.times(0.3048)?.toFloat())?.coerceIn(1f, 60f)
                ?: heuristicMastHeight
            val txPower = (node.txPowerDbm?.toFloat())?.coerceIn(
                us.lemesh.nodedb.data.HardwarePowerDefaults.MIN_TX_POWER_DBM,
                us.lemesh.nodedb.data.HardwarePowerDefaults.MAX_TX_POWER_DBM
            ) ?: heuristicTxPower
            val gainDbi = (node.antennaGainDbi?.toFloat())?.coerceIn(0f, 15f)
                ?: heuristicGainDbi
            val sensitivity = RelayBridgeEngine.sensitivityForPreset(node.modemPreset)?.toFloat()
                ?: RelayBridgeEngine.DEFAULT_SENSITIVITY_DBM.toFloat()

            return NodeRfPreset(
                mastHeightMeters = mastHeight,
                txPowerDbm = txPower,
                antennaGainDbi = gainDbi,
                sensitivityDbm = sensitivity
            )
        }
    }
}
