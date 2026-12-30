package us.lemesh.nodedb.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.network.LemConnectionStatus
import us.lemesh.nodedb.network.LemNetworkUiState
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette

@Composable
fun NetworkStatusIndicator(
    state: LemNetworkUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    val color = when (state.status) {
        LemConnectionStatus.CONNECTED -> HorizonColors.snrStrong
        LemConnectionStatus.CONNECTING -> HorizonColors.snrMarginal
        LemConnectionStatus.ERROR -> HorizonColors.snrMarginal
        LemConnectionStatus.SIGNED_OUT -> palette.textSecondary
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(palette.level2MetricWell)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag("network_status_indicator"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        BoxDot(color)
        Text(
            text = if (state.hasCredentials) "LEM ${state.status.label}" else "LEM sign in",
            fontSize = 11.sp,
            color = palette.textPrimary
        )
    }
}

@Composable
private fun BoxDot(color: androidx.compose.ui.graphics.Color) {
    androidx.compose.foundation.layout.Box(
        modifier = Modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(color)
    )
}
