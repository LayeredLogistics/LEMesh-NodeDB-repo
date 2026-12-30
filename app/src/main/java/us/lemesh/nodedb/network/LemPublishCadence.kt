package us.lemesh.nodedb.network

enum class LemNetworkMetering {
    UNMETERED,
    METERED,
    OFFLINE
}

data class LemDevicePowerState(
    val batteryPercent: Int? = null,
    val charging: Boolean = false,
    val metering: LemNetworkMetering = LemNetworkMetering.UNMETERED
)

data class LemCadenceDecision(
    val allowMqttSession: Boolean,
    val allowMeshUplink: Boolean,
    val allowAppUploads: Boolean,
    val coverageBatchMaxMs: Long,
    val statusIntervalMs: Long,
    val neighborIntervalMs: Long,
    val apiPollIntervalMs: Long,
    val reason: String
)

/**
 * Battery-aware batching cadence. Low battery and metered networks slow or pause
 * non-essential uploads while still allowing a live subscribe session when the
 * user is signed in.
 */
object LemPublishCadence {
    const val LOW_BATTERY_PERCENT = 20
    const val CRITICAL_BATTERY_PERCENT = 10

    fun decide(
        signedIn: Boolean,
        power: LemDevicePowerState,
        meshUplinkOptIn: Boolean,
        anyAppUploadOptIn: Boolean
    ): LemCadenceDecision {
        if (!signedIn) {
            return LemCadenceDecision(
                allowMqttSession = false,
                allowMeshUplink = false,
                allowAppUploads = false,
                coverageBatchMaxMs = LemNetworkDefaults.COVERAGE_BATCH_MAX_MS,
                statusIntervalMs = 60_000L,
                neighborIntervalMs = 120_000L,
                apiPollIntervalMs = 60_000L,
                reason = "signed-out"
            )
        }
        if (power.metering == LemNetworkMetering.OFFLINE) {
            return LemCadenceDecision(
                allowMqttSession = false,
                allowMeshUplink = false,
                allowAppUploads = false,
                coverageBatchMaxMs = LemNetworkDefaults.COVERAGE_BATCH_MAX_MS,
                statusIntervalMs = 120_000L,
                neighborIntervalMs = 180_000L,
                apiPollIntervalMs = 120_000L,
                reason = "offline"
            )
        }

        val battery = power.batteryPercent
        val critical = !power.charging && battery != null && battery <= CRITICAL_BATTERY_PERCENT
        val low = !power.charging && battery != null && battery <= LOW_BATTERY_PERCENT
        val metered = power.metering == LemNetworkMetering.METERED

        if (critical) {
            return LemCadenceDecision(
                allowMqttSession = true,
                allowMeshUplink = false,
                allowAppUploads = false,
                coverageBatchMaxMs = 180_000L,
                statusIntervalMs = 300_000L,
                neighborIntervalMs = 300_000L,
                apiPollIntervalMs = 300_000L,
                reason = "critical-battery"
            )
        }

        val coverageMs = when {
            low && metered -> 180_000L
            low || metered -> 120_000L
            else -> LemNetworkDefaults.COVERAGE_BATCH_MAX_MS
        }
        val statusMs = when {
            low && metered -> 300_000L
            low || metered -> 180_000L
            else -> 60_000L
        }
        return LemCadenceDecision(
            allowMqttSession = true,
            allowMeshUplink = meshUplinkOptIn && !low,
            allowAppUploads = anyAppUploadOptIn && !critical,
            coverageBatchMaxMs = coverageMs,
            statusIntervalMs = statusMs,
            neighborIntervalMs = if (metered || low) 240_000L else 120_000L,
            apiPollIntervalMs = if (metered || low) 180_000L else 60_000L,
            reason = when {
                low && metered -> "low-battery-metered"
                low -> "low-battery"
                metered -> "metered"
                else -> "normal"
            }
        )
    }
}
