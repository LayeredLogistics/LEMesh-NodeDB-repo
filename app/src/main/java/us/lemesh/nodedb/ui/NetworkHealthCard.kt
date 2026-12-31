package us.lemesh.nodedb.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import us.lemesh.nodedb.network.LemHealthSummary
import us.lemesh.nodedb.ui.theme.HorizonStatTile
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import java.util.Locale

@Composable
fun NetworkHealthCard(
    health: LemHealthSummary?,
    apiSource: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(12.dp)
            .testTag("network_health_card"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Lake Effect Mesh health", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = palette.textPrimary)
        Text(
            text = if (health == null) "Waiting for network health…" else "Source: ${health.source.ifBlank { apiSource }}",
            color = palette.textSecondary,
            style = MaterialTheme.typography.bodySmall
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            health?.activeNodes1h?.let { HorizonStatTile(label = "Active 1h", value = it.toString(), modifier = Modifier.weight(1f)) }
            health?.activeNodes24h?.let { HorizonStatTile(label = "Active 24h", value = it.toString(), modifier = Modifier.weight(1f)) }
            health?.packetsPerHour?.let { HorizonStatTile(label = "Pkts/h", value = it.toString(), modifier = Modifier.weight(1f)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            health?.gatewaysOnline?.let { HorizonStatTile(label = "Gateways", value = it.toString(), modifier = Modifier.weight(1f)) }
            health?.avgChUtil?.let {
                HorizonStatTile(
                    label = "Avg ChUtil",
                    value = String.format(Locale.US, "%.1f", it),
                    unit = "%",
                    modifier = Modifier.weight(1f)
                )
            }
            health?.lastPacketAt?.takeIf { it.isNotBlank() }?.let {
                HorizonStatTile(label = "Last packet", value = it, modifier = Modifier.weight(1f))
            }
        }
    }
}
