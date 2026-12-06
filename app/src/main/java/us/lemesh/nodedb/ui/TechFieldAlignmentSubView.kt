package us.lemesh.nodedb.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.R
import us.lemesh.nodedb.data.AntennaAlignmentMath
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.formatMetricAnnotatedString
import us.lemesh.nodedb.ui.theme.tnum
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
internal fun TechFieldAlignmentSubView(
    hasSensor: Boolean,
    sensorAccuracyLow: Boolean,
    trueHeadingDeg: Double?,
    pitchTiltDeg: Double,
    targetPanelTiltDeg: Int,
    aimTarget: TechAimLinkTarget?,
    liveSnrDb: Double?,
    liveRssiDbm: Int?,
    isWide: Boolean,
    modifier: Modifier = Modifier
) {
    val tiltDeltaDeg = abs(pitchTiltDeg - targetPanelTiltDeg.toDouble())
    val isTiltOnTarget = tiltDeltaDeg <= 2.0
    val tiltColor by animateColorAsState(
        targetValue = if (isTiltOnTarget) HorizonColors.snrStrong else HorizonColors.snrMarginal,
        label = "fieldTiltColor"
    )

    val relativeTurnDeg = remember(trueHeadingDeg, aimTarget) {
        if (trueHeadingDeg != null && aimTarget != null) {
            AntennaAlignmentMath.computeRelativeTurnDeg(trueHeadingDeg, aimTarget.bearingDeg)
        } else null
    }
    val isHeadingAligned = relativeTurnDeg != null && abs(relativeTurnDeg) <= 5.0

    TacticalStatusCard(
        statusBarColor = tiltColor,
        modifier = modifier
            .fillMaxSize()
            .testTag("tech_compass_inclinometer_card")
    ) {
        if (isWide) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    FieldHeaderRow(
                        hasSensor = hasSensor,
                        sensorAccuracyLow = sensorAccuracyLow
                    )
                    LargeTrueNorthCompassRose(
                        trueHeadingDeg = trueHeadingDeg,
                        aimTarget = aimTarget,
                        isHeadingAligned = isHeadingAligned,
                        roseSize = 216.dp
                    )
                    TurnGuidanceTargetCard(
                        aimTarget = aimTarget,
                        relativeTurnDeg = relativeTurnDeg,
                        isHeadingAligned = isHeadingAligned
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PanelTiltInclinometerCard(
                        pitchTiltDeg = pitchTiltDeg,
                        targetPanelTiltDeg = targetPanelTiltDeg,
                        isTiltOnTarget = isTiltOnTarget,
                        tiltColor = tiltColor
                    )
                    LiveSignalPeakingCard(
                        liveSnrDb = liveSnrDb,
                        liveRssiDbm = liveRssiDbm
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp)
                    .testTag("tech_field_scroll"),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                FieldHeaderRow(
                    hasSensor = hasSensor,
                    sensorAccuracyLow = sensorAccuracyLow
                )
                LargeTrueNorthCompassRose(
                    trueHeadingDeg = trueHeadingDeg,
                    aimTarget = aimTarget,
                    isHeadingAligned = isHeadingAligned,
                    roseSize = 196.dp
                )
                TurnGuidanceTargetCard(
                    aimTarget = aimTarget,
                    relativeTurnDeg = relativeTurnDeg,
                    isHeadingAligned = isHeadingAligned
                )
                PanelTiltInclinometerCard(
                    pitchTiltDeg = pitchTiltDeg,
                    targetPanelTiltDeg = targetPanelTiltDeg,
                    isTiltOnTarget = isTiltOnTarget,
                    tiltColor = tiltColor
                )
                LiveSignalPeakingCard(
                    liveSnrDb = liveSnrDb,
                    liveRssiDbm = liveRssiDbm
                )
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun FieldHeaderRow(
    hasSensor: Boolean,
    sensorAccuracyLow: Boolean
) {
    val palette = LocalTacticalPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Explore,
                contentDescription = null,
                tint = HorizonColors.accent,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = stringResource(R.string.tech_compass_section_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary
            )
        }
        if (!hasSensor) {
            Text(
                text = "NO SENSOR",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = HorizonColors.snrMarginal
            )
        } else if (sensorAccuracyLow) {
            Text(
                text = "CALIBRATE ∞",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = HorizonColors.snrMarginal
            )
        }
    }
}

@Composable
private fun LargeTrueNorthCompassRose(
    trueHeadingDeg: Double?,
    aimTarget: TechAimLinkTarget?,
    isHeadingAligned: Boolean,
    roseSize: Dp
) {
    val palette = LocalTacticalPalette.current
    val headingColor = if (isHeadingAligned) HorizonColors.snrStrong else HorizonColors.accent
    val alignedRingColor = HorizonColors.snrStrong
    val northTickColor = HorizonColors.snrWeak
    val targetPointerColor = HorizonColors.snrMarginal
    Box(
        modifier = Modifier.size(roseSize),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = size.minDimension * 0.44f
            drawCircle(
                color = palette.level0Backdrop,
                radius = radius,
                center = center
            )
            drawCircle(
                color = if (isHeadingAligned) alignedRingColor.copy(alpha = 0.7f) else palette.cardBorder,
                radius = radius,
                center = center,
                style = Stroke(width = 2.5.dp.toPx())
            )
            drawCircle(
                color = palette.cardBorder.copy(alpha = 0.55f),
                radius = radius * 0.62f,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
            // Cardinal & degree ticks
            for (deg in 0 until 360 step 15) {
                val rad = Math.toRadians(deg.toDouble() - 90.0)
                val inner = when {
                    deg % 90 == 0 -> radius * 0.76f
                    deg % 30 == 0 -> radius * 0.84f
                    else -> radius * 0.90f
                }
                drawLine(
                    color = when {
                        deg == 0 -> northTickColor
                        deg % 90 == 0 -> palette.textPrimary.copy(alpha = 0.85f)
                        else -> palette.textSecondary.copy(alpha = 0.5f)
                    },
                    start = Offset(
                        center.x + (inner * cos(rad)).toFloat(),
                        center.y + (inner * sin(rad)).toFloat()
                    ),
                    end = Offset(
                        center.x + (radius * cos(rad)).toFloat(),
                        center.y + (radius * sin(rad)).toFloat()
                    ),
                    strokeWidth = if (deg % 90 == 0) 2.5.dp.toPx() else 1.2.dp.toPx()
                )
            }
            // Target Azimuth Pointer (Amber)
            if (aimTarget != null) {
                val tRad = Math.toRadians(aimTarget.bearingDeg - 90.0)
                drawLine(
                    color = targetPointerColor,
                    start = center,
                    end = Offset(
                        center.x + (radius * 0.84f * cos(tRad)).toFloat(),
                        center.y + (radius * 0.84f * sin(tRad)).toFloat()
                    ),
                    strokeWidth = 3.5.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
            // Live Heading Pointer (Cyan / Emerald)
            val hDeg = trueHeadingDeg ?: 0.0
            val hRad = Math.toRadians(hDeg - 90.0)
            drawLine(
                color = headingColor,
                start = center,
                end = Offset(
                    center.x + (radius * 0.92f * cos(hRad)).toFloat(),
                    center.y + (radius * 0.92f * sin(hRad)).toFloat()
                ),
                strokeWidth = 4.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawCircle(color = headingColor, radius = 5.dp.toPx(), center = center)
        }

        // Cardinal markers
        Text(
            text = "N",
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = HorizonColors.snrWeak,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 2.dp)
        )

        Text(
            text = trueHeadingDeg?.let {
                String.format(Locale.US, "%03d°T", it.roundToInt() % 360)
            } ?: "---°T",
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleSmall.tnum(),
            color = headingColor,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .background(palette.level3FloatingHud, RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 2.dp)
                .testTag("tech_compass_heading_readout")
        )
    }
}

@Composable
private fun TurnGuidanceTargetCard(
    aimTarget: TechAimLinkTarget?,
    relativeTurnDeg: Double?,
    isHeadingAligned: Boolean
) {
    val palette = LocalTacticalPalette.current
    val guidanceColor = when {
        aimTarget == null -> palette.textSecondary
        isHeadingAligned -> HorizonColors.snrStrong
        relativeTurnDeg != null -> HorizonColors.snrMarginal
        else -> HorizonColors.accent
    }

    MetricWell(
        shape = RoundedCornerShape(10.dp),
        borderColor = guidanceColor.copy(alpha = 0.55f),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tech_aim_target_readout")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (aimTarget != null) {
                Text(
                    text = aimTarget.title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = HorizonColors.snrMarginal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val turnLabel = when {
                    relativeTurnDeg == null -> String.format(
                        Locale.US,
                        "TARGET BEARING %03d°T",
                        aimTarget.bearingDeg.roundToInt() % 360
                    )
                    abs(relativeTurnDeg) <= 5.0 -> "ON TARGET (${aimTarget.bearingDeg.roundToInt()}°T)"
                    relativeTurnDeg > 0 -> String.format(Locale.US, "TURN RIGHT %02d°", relativeTurnDeg.roundToInt())
                    else -> String.format(Locale.US, "TURN LEFT %02d°", abs(relativeTurnDeg).roundToInt())
                }
                Text(
                    text = turnLabel,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium.tnum(),
                    color = if (isHeadingAligned) HorizonColors.snrStrong else palette.textPrimary
                )
                val distMi = aimTarget.distanceKm * 0.621371
                val elevPart = aimTarget.verticalElevationDeg?.let {
                    String.format(Locale.US, " • Elev %+.1f°", it)
                }.orEmpty()
                Text(
                    text = formatMetricAnnotatedString(
                        text = String.format(Locale.US, "%.2f km (%.2f mi)%s", aimTarget.distanceKm, distMi, elevPart),
                        unitColor = palette.textUnitSuffix
                    ),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    style = MaterialTheme.typography.labelSmall.tnum(),
                    color = palette.textSecondary
                )
            } else {
                Text(
                    text = "TARGET BEARING",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textSecondary
                )
                Text(
                    text = "Place TX & RX or select peer node for bearing lock",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
            }
        }
    }
}

@Composable
private fun PanelTiltInclinometerCard(
    pitchTiltDeg: Double,
    targetPanelTiltDeg: Int,
    isTiltOnTarget: Boolean,
    tiltColor: androidx.compose.ui.graphics.Color
) {
    val palette = LocalTacticalPalette.current
    MetricWell(
        shape = RoundedCornerShape(10.dp),
        borderColor = tiltColor.copy(alpha = 0.65f),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tech_inclinometer_readout")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "PANEL TILT INCLINOMETER (0°–90°)",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textSecondary,
                    modifier = Modifier.weight(1f).padding(end = 6.dp)
                )
                Text(
                    text = if (isTiltOnTarget) {
                        "ON TILT (${targetPanelTiltDeg}° ±2°)"
                    } else {
                        "Target ${targetPanelTiltDeg}°"
                    },
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelSmall.tnum(),
                    color = tiltColor
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = formatMetricAnnotatedString(
                        text = String.format(Locale.US, "%.1f°", pitchTiltDeg),
                        unitColor = palette.textUnitSuffix,
                        unitFontSize = 14.sp
                    ),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.headlineSmall.tnum(),
                    color = tiltColor
                )
                val delta = pitchTiltDeg - targetPanelTiltDeg.toDouble()
                Text(
                    text = formatMetricAnnotatedString(
                        text = String.format(Locale.US, "Δ %+.1f°", delta),
                        unitColor = palette.textUnitSuffix
                    ),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.labelMedium.tnum(),
                    color = palette.textSecondary
                )
            }

            LinearProgressIndicator(
                progress = { (pitchTiltDeg / 90.0).toFloat().coerceIn(0f, 1f) },
                color = tiltColor,
                trackColor = palette.wellBorder,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape)
            )
        }
    }
}

@Composable
private fun LiveSignalPeakingCard(
    liveSnrDb: Double?,
    liveRssiDbm: Int?
) {
    val palette = LocalTacticalPalette.current
    MetricWell(
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tech_live_signal_peaking_bar")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "LIVE RX SIGNAL PEAKING",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textSecondary
                )
                val signalText = buildList {
                    liveSnrDb?.let { add(String.format(Locale.US, "SNR %+.1f dB", it)) }
                    liveRssiDbm?.let { add("RSSI $it dBm") }
                }.ifEmpty { listOf("Awaiting RF packet…") }.joinToString(" • ")
                Text(
                    text = formatMetricAnnotatedString(
                        text = signalText,
                        unitColor = palette.textUnitSuffix
                    ),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelSmall.tnum(),
                    color = when {
                        liveSnrDb != null && liveSnrDb >= 2.0 -> HorizonColors.snrStrong
                        liveSnrDb != null && liveSnrDb >= -6.0 -> HorizonColors.snrMarginal
                        liveSnrDb != null -> HorizonColors.snrWeak
                        else -> palette.textSecondary
                    }
                )
            }
            val snrFraction = liveSnrDb?.let { ((it + 20.0) / 32.0).toFloat().coerceIn(0.05f, 1.0f) } ?: 0f
            val barColor = when {
                snrFraction >= 0.65f -> HorizonColors.snrStrong
                snrFraction >= 0.35f -> HorizonColors.snrMarginal
                snrFraction > 0f -> HorizonColors.snrWeak
                else -> palette.textSecondary
            }
            LinearProgressIndicator(
                progress = { snrFraction },
                color = barColor,
                trackColor = palette.wellBorder,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape)
            )
        }
    }
}
