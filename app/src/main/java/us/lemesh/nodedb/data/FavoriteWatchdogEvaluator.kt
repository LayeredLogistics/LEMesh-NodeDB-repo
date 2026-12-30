package us.lemesh.nodedb.data

import java.util.Locale

enum class WatchdogRuleType(val tagSuffix: String) {
    OVERDUE_CHECK_IN("overdue"),
    LOW_VOLTAGE("low_voltage"),
    HIGH_CH_UTIL("high_chutil"),
    LOW_BATTERY("low_battery"),
    HIGH_TEMP("high_temp"),
    LOW_TEMP("low_temp")
}

data class FavoriteWatchdogAlert(
    val nodeKey: String,
    val nodeLabel: String,
    val ruleType: WatchdogRuleType,
    val summary: String
) {
    val dedupKey: String
        get() = "${nodeKey}_${ruleType.tagSuffix}"
}

/**
 * Pure evaluator for favorite node watchdog priority alerts:
 * - Overdue check-in relative to [FavoriteWatchdogConfig.overdueCheckInMinutes]
 * - Low pack voltage <= [FavoriteWatchdogConfig.lowPackVoltageVolts]
 * - Sustained >30% ChUtil congestion
 */
object FavoriteWatchdogEvaluator {

    fun evaluate(
        nodes: List<MeshNode>,
        config: FavoriteWatchdogConfig,
        muteAllAlerts: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): List<FavoriteWatchdogAlert> {
        if (muteAllAlerts || !config.enabled) return emptyList()
        val normalized = config.normalized()
        val alerts = mutableListOf<FavoriteWatchdogAlert>()
        val overdueThresholdMs = normalized.overdueCheckInMinutes * 60_000L

        for (node in nodes) {
            if (!node.isFavorite) continue
            val label = node.displayLongName.ifBlank { node.displayShortName }

            val lastHeardMs = PlannedNodeEntity.normalizeTimestampMs(node.lastHeard)
            if (lastHeardMs != null && nowMs > lastHeardMs) {
                val elapsedMs = nowMs - lastHeardMs
                if (elapsedMs >= overdueThresholdMs) {
                    val elapsedMin = (elapsedMs / 60_000L).coerceAtLeast(normalized.overdueCheckInMinutes.toLong())
                    alerts.add(
                        FavoriteWatchdogAlert(
                            nodeKey = node.stableKey,
                            nodeLabel = label,
                            ruleType = WatchdogRuleType.OVERDUE_CHECK_IN,
                            summary = "$label overdue: last heard ${elapsedMin}m ago (limit ${normalized.overdueCheckInMinutes}m)"
                        )
                    )
                }
            }

            if (normalized.lowVoltageAlertEnabled) {
                val volts = node.deviceMetrics?.voltage
                if (volts != null && volts.isFinite() && volts > 0.5f && volts <= normalized.lowPackVoltageVolts) {
                    alerts.add(
                        FavoriteWatchdogAlert(
                            nodeKey = node.stableKey,
                            nodeLabel = label,
                            ruleType = WatchdogRuleType.LOW_VOLTAGE,
                            summary = String.format(
                                Locale.US,
                                "%s low battery pack: %.2f V (limit %.2f V)",
                                label,
                                volts,
                                normalized.lowPackVoltageVolts
                            )
                        )
                    )
                }
            }

            if (normalized.lowBatteryAlertEnabled) {
                val battery = node.deviceMetrics?.batteryLevel
                if (battery != null && battery in 0..100 && battery <= normalized.lowBatteryPercent) {
                    alerts.add(
                        FavoriteWatchdogAlert(
                            nodeKey = node.stableKey,
                            nodeLabel = label,
                            ruleType = WatchdogRuleType.LOW_BATTERY,
                            summary = "$label low battery: $battery% (limit ${normalized.lowBatteryPercent}%)"
                        )
                    )
                }
            }

            val tempC = node.environmentMetrics?.temperature
            if (normalized.temperatureAlertEnabled && tempC != null && tempC.isFinite()) {
                if (tempC >= normalized.highTempCelsius) {
                    alerts.add(
                        FavoriteWatchdogAlert(
                            nodeKey = node.stableKey,
                            nodeLabel = label,
                            ruleType = WatchdogRuleType.HIGH_TEMP,
                            summary = String.format(
                                Locale.US,
                                "%s high temperature: %.1f°C (limit %.1f°C)",
                                label,
                                tempC,
                                normalized.highTempCelsius
                            )
                        )
                    )
                } else if (tempC <= normalized.lowTempCelsius) {
                    alerts.add(
                        FavoriteWatchdogAlert(
                            nodeKey = node.stableKey,
                            nodeLabel = label,
                            ruleType = WatchdogRuleType.LOW_TEMP,
                            summary = String.format(
                                Locale.US,
                                "%s low temperature: %.1f°C (limit %.1f°C)",
                                label,
                                tempC,
                                normalized.lowTempCelsius
                            )
                        )
                    )
                }
            }

            if (normalized.highChUtilAlertEnabled) {
                val chUtil = node.deviceMetrics?.channelUtilization
                if (chUtil != null && chUtil.isFinite() &&
                    chUtil > FavoriteWatchdogConfig.HIGH_CH_UTIL_THRESHOLD_PERCENT
                ) {
                    alerts.add(
                        FavoriteWatchdogAlert(
                            nodeKey = node.stableKey,
                            nodeLabel = label,
                            ruleType = WatchdogRuleType.HIGH_CH_UTIL,
                            summary = String.format(
                                Locale.US,
                                "%s channel busy: %.1f%% ChUtil (>30%%)",
                                label,
                                chUtil
                            )
                        )
                    )
                }
            }
        }
        return alerts
    }
}
