package us.lemesh.nodedb.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.data.SignalQuality
import us.lemesh.nodedb.ui.theme.HorizonColors
import java.util.Locale

@Composable
fun SignalQualityChip(
    snrDb: Double?,
    rssi: Int?,
    modifier: Modifier = Modifier,
    testTag: String = "signal_quality_chip"
) {
    val quality = SignalQuality.fromSnr(snrDb)
    val color = when (quality) {
        SignalQuality.GOOD -> HorizonColors.snrStrong
        SignalQuality.FAIR -> HorizonColors.snrMarginal
        SignalQuality.WEAK -> HorizonColors.snrWeak
        SignalQuality.UNKNOWN -> HorizonColors.textSub
    }
    var showDetail by remember { mutableStateOf(false) }
    val snrText = snrDb?.let { String.format(Locale.US, "%+.1f dB", it) } ?: "not reported"
    val rssiText = rssi?.let { "$it dBm" } ?: "not reported"
    Surface(
        color = color.copy(alpha = 0.16f),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.7f)),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clickable { showDetail = true }
            .semantics {
                contentDescription = "Signal ${quality.label}. Tap for SNR and RSSI."
            }
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(quality.shapeCue, color = color, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(quality.label, color = color, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        }
    }
    if (showDetail) {
        AlertDialog(
            onDismissRequest = { showDetail = false },
            title = { Text("Signal details") },
            text = {
                Text("SNR $snrText\nRSSI $rssiText\n\nGood, Fair, and Weak are plain-language summaries. The numbers stay one tap away.")
            },
            confirmButton = {
                TextButton(onClick = { showDetail = false }) { Text("Close") }
            }
        )
    }
}

