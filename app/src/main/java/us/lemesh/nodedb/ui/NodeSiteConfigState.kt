package us.lemesh.nodedb.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.BatteryChemistry
import us.lemesh.nodedb.data.BoardPowerPreset
import us.lemesh.nodedb.data.ConnectedRadioRfProfile
import us.lemesh.nodedb.data.HardwarePowerDefaults
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.SolarHardwareConfig
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.tnum
import kotlin.math.abs
import kotlin.math.roundToInt

enum class UnifiedConfigBlockMode {
    PLACEMENT,
    INSPECTOR,
    FULL_BENCH
}

data class NodeSiteConfigState(
    val hwModel: String = BoardPowerPreset.RAK4631.hwModelId,
    val mastHeightFeet: Double = 30.0,
    val txPowerDbm: Double = 22.0,
    val antennaGainDbi: Double = 3.0,
    val cableLossDb: Double = 0.5,
    val hasScreen: Boolean = false,
    val hasGps: Boolean = false,
    val avgCurrentDrawMa: Float = BoardPowerPreset.RAK4631.baseAvgDrawMa,
    val batteryCapacityMah: Int = BoardPowerPreset.RAK4631.defaultBatteryMah,
    val solarPanelWatts: Float = BoardPowerPreset.RAK4631.defaultSolarWatts,
    val batteryChemistry: String = BoardPowerPreset.RAK4631.defaultChemistry.id,
    val batteryNominalVoltage: Float = BoardPowerPreset.RAK4631.defaultNominalVoltage,
    val panelTiltDegrees: Int = SolarHardwareConfig.DEFAULT_SANDBOX.panelTiltDegrees,
    val isConfigLocked: Boolean = false,
    val connectedRfProfile: ConnectedRadioRfProfile = ConnectedRadioRfProfile.DEFAULT,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val siteLabel: String = "",
    val shortName: String = "",
    val sourceNodeKey: String? = null,
    val sourceNodeNum: Long? = null,
    val groundElevationMeters: Double? = null,
    val rxSensitivityDbm: Double = -130.0,
    val isFollowMeEnabled: Boolean = false
) {
    val mastHeightMeters: Float
        get() = (mastHeightFeet * 0.3048).toFloat().coerceIn(1f, 60f)

    fun hasValidCoordinates(): Boolean {
        val lat = latitude ?: return false
        val lon = longitude ?: return false
        return lat.isFinite() && lon.isFinite() && (lat != 0.0 || lon != 0.0)
    }

    fun displayShortTag(fallbackRole: String): String {
        val cleanedShort = shortName.trim()
        if (cleanedShort.isNotEmpty()) return cleanedShort.take(6)
        val cleanedLabel = siteLabel.trim()
        if (cleanedLabel.isNotEmpty() && !cleanedLabel.equals("Unset", ignoreCase = true)) {
            return if (cleanedLabel.length <= 8) cleanedLabel else cleanedLabel.take(8)
        }
        return fallbackRole
    }

    fun formatHeaderButtonSummary(role: String): String {
        val tag = displayShortTag(role)
        val pwr = txPowerDbm.roundToInt()
        val mastFt = mastHeightFeet.roundToInt()
        return "$role: $tag \u2022 $pwr dBm \u2022 $mastFt ft"
    }

    fun applyUnifiedValues(
        values: UnifiedNodeConfigValues,
        isLocked: Boolean = isConfigLocked
    ): NodeSiteConfigState {
        val norm = values.normalized()
        return copy(
            hwModel = norm.hwModel,
            mastHeightFeet = norm.mastHeightFeet,
            txPowerDbm = norm.txPowerDbm,
            antennaGainDbi = norm.antennaGainDbi,
            cableLossDb = norm.cableLossDb,
            hasScreen = norm.hasScreen,
            hasGps = norm.hasGps,
            avgCurrentDrawMa = norm.avgCurrentDrawMa,
            batteryCapacityMah = norm.batteryCapacityMah,
            solarPanelWatts = norm.solarPanelWatts,
            batteryChemistry = norm.batteryChemistry,
            batteryNominalVoltage = norm.batteryNominalVoltage,
            panelTiltDegrees = norm.panelTiltDegrees,
            isConfigLocked = isLocked
        )
    }

    fun sameStudyContent(other: NodeSiteConfigState?): Boolean {
        if (other == null) return false
        return hwModel == other.hwModel &&
            abs(mastHeightFeet - other.mastHeightFeet) < 1e-3 &&
            abs(txPowerDbm - other.txPowerDbm) < 1e-3 &&
            abs(antennaGainDbi - other.antennaGainDbi) < 1e-3 &&
            abs(cableLossDb - other.cableLossDb) < 1e-3 &&
            hasScreen == other.hasScreen &&
            hasGps == other.hasGps &&
            abs(avgCurrentDrawMa - other.avgCurrentDrawMa) < 1e-3f &&
            batteryCapacityMah == other.batteryCapacityMah &&
            abs(solarPanelWatts - other.solarPanelWatts) < 1e-3f &&
            batteryChemistry == other.batteryChemistry &&
            abs(batteryNominalVoltage - other.batteryNominalVoltage) < 1e-3f &&
            panelTiltDegrees == other.panelTiltDegrees &&
            isConfigLocked == other.isConfigLocked &&
            coordsMatch(latitude, other.latitude) &&
            coordsMatch(longitude, other.longitude) &&
            siteLabel == other.siteLabel &&
            shortName == other.shortName &&
            sourceNodeKey == other.sourceNodeKey &&
            sourceNodeNum == other.sourceNodeNum &&
            coordsMatch(groundElevationMeters, other.groundElevationMeters) &&
            abs(rxSensitivityDbm - other.rxSensitivityDbm) < 1e-2 &&
            isFollowMeEnabled == other.isFollowMeEnabled
    }

    fun toUnifiedValues(): UnifiedNodeConfigValues = UnifiedNodeConfigValues(
        hwModel = hwModel,
        mastHeightFeet = mastHeightFeet,
        txPowerDbm = txPowerDbm,
        antennaGainDbi = antennaGainDbi,
        cableLossDb = cableLossDb,
        hasScreen = hasScreen,
        hasGps = hasGps,
        avgCurrentDrawMa = avgCurrentDrawMa,
        batteryCapacityMah = batteryCapacityMah,
        solarPanelWatts = solarPanelWatts,
        batteryChemistry = batteryChemistry,
        batteryNominalVoltage = batteryNominalVoltage,
        panelTiltDegrees = panelTiltDegrees
    ).normalized()

    fun toSolarConfig(): SolarHardwareConfig = SolarHardwareConfig(
        batteryChemistry = BatteryChemistry.fromId(batteryChemistry).id,
        batteryNominalVoltage = batteryNominalVoltage.coerceIn(3.0f, 24.0f),
        batteryCapacityMah = batteryCapacityMah.coerceIn(500, 50_000),
        avgCurrentDrawMa = avgCurrentDrawMa.coerceIn(1.0f, 250.0f),
        solarPanelWatts = solarPanelWatts.coerceIn(0.0f, 100.0f),
        panelTiltDegrees = panelTiltDegrees.coerceIn(0, 90)
    )

    companion object {
        private fun coordsMatch(a: Double?, b: Double?): Boolean {
            if (a == null && b == null) return true
            if (a == null || b == null) return false
            return abs(a - b) < 1e-6
        }

        fun fromUnifiedValues(
            values: UnifiedNodeConfigValues,
            isConfigLocked: Boolean = false,
            connectedRfProfile: ConnectedRadioRfProfile = ConnectedRadioRfProfile.DEFAULT,
            latitude: Double? = null,
            longitude: Double? = null,
            siteLabel: String = "",
            shortName: String = "",
            sourceNodeKey: String? = null,
            sourceNodeNum: Long? = null,
            groundElevationMeters: Double? = null,
            rxSensitivityDbm: Double = connectedRfProfile.rxSensitivityDbm,
            isFollowMeEnabled: Boolean = false
        ): NodeSiteConfigState {
            val norm = values.normalized()
            return NodeSiteConfigState(
                hwModel = norm.hwModel,
                mastHeightFeet = norm.mastHeightFeet,
                txPowerDbm = norm.txPowerDbm,
                antennaGainDbi = norm.antennaGainDbi,
                cableLossDb = norm.cableLossDb,
                hasScreen = norm.hasScreen,
                hasGps = norm.hasGps,
                avgCurrentDrawMa = norm.avgCurrentDrawMa,
                batteryCapacityMah = norm.batteryCapacityMah,
                solarPanelWatts = norm.solarPanelWatts,
                batteryChemistry = norm.batteryChemistry,
                batteryNominalVoltage = norm.batteryNominalVoltage,
                panelTiltDegrees = norm.panelTiltDegrees,
                isConfigLocked = isConfigLocked,
                connectedRfProfile = connectedRfProfile,
                latitude = latitude,
                longitude = longitude,
                siteLabel = siteLabel,
                shortName = shortName,
                sourceNodeKey = sourceNodeKey,
                sourceNodeNum = sourceNodeNum,
                groundElevationMeters = groundElevationMeters,
                rxSensitivityDbm = rxSensitivityDbm,
                isFollowMeEnabled = isFollowMeEnabled
            )
        }

        fun fromMeshNode(
            node: MeshNode,
            connectedRfProfile: ConnectedRadioRfProfile = ConnectedRadioRfProfile.DEFAULT
        ): NodeSiteConfigState = fromUnifiedValues(
            values = UnifiedNodeConfigValues.fromMeshNode(node),
            isConfigLocked = node.isConfigLocked,
            connectedRfProfile = connectedRfProfile,
            latitude = node.latitude,
            longitude = node.longitude,
            siteLabel = node.displayLongName,
            shortName = node.displayShortName,
            sourceNodeKey = node.stableKey,
            sourceNodeNum = node.num,
            groundElevationMeters = node.groundElevationMeters ?: node.altitude?.toDouble(),
            rxSensitivityDbm = connectedRfProfile.rxSensitivityDbm
        )
    }
}

@Composable
internal fun LiveRadioRfTelemetryPill(
    profile: ConnectedRadioRfProfile,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    testTag: String = "live_radio_rf_telemetry_pill"
) {
    val palette = LocalTacticalPalette.current
    val dotColor = if (profile.isLiveConnected) HorizonColors.snrStrong else palette.textMuted
    val borderColor = if (profile.isLiveConnected) {
        HorizonColors.snrStrong.copy(alpha = 0.42f)
    } else {
        palette.wellBorder
    }
    val statusText = if (profile.isLiveConnected) {
        stringResource(R.string.live_rf_ble_synced)
    } else {
        stringResource(R.string.live_rf_offline_cached)
    }
    val summaryText = if (compact) {
        profile.formatCompactBadgeLine()
    } else {
        profile.formatCompactTelemetryLine()
    }

    Surface(
        color = palette.level2MetricWell,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Icon(
                imageVector = Icons.Rounded.Sensors,
                contentDescription = statusText,
                tint = if (profile.isLiveConnected) HorizonColors.snrStrong else HorizonColors.accent,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = summaryText,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.labelSmall.tnum(),
                color = palette.textPrimary,
                maxLines = if (compact) 1 else 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = statusText,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = if (profile.isLiveConnected) HorizonColors.snrStrong else palette.textSecondary,
                maxLines = 1
            )
        }
    }
}
