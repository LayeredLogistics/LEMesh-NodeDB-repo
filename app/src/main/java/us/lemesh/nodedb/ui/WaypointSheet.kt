package us.lemesh.nodedb.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import us.lemesh.nodedb.data.MeshWaypoint
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WaypointSheet(
    waypoints: List<MeshWaypoint>,
    onSendWaypoint: suspend (name: String, description: String, latitude: Double, longitude: Double, expireMinutes: Int) -> Boolean,
    onDeleteWaypoint: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalTacticalPalette.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var lat by remember { mutableStateOf("") }
    var lon by remember { mutableStateOf("") }
    var expireMinutes by remember { mutableStateOf("60") }
    var status by remember { mutableStateOf<String?>(null) }

    HorizonModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = palette.level0Backdrop,
        modifier = Modifier
            .statusBarsPadding()
            .testTag("waypoint_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Waypoints", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            OutlinedTextField(name, { name = it.take(30) }, label = { Text("Name") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(description, { description = it.take(100) }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(lat, { lat = it }, label = { Text("Latitude") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(lon, { lon = it }, label = { Text("Longitude") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(expireMinutes, { expireMinutes = it.filter(Char::isDigit) }, label = { Text("Expire minutes") })
            Button(
                onClick = {
                    val latitude = lat.toDoubleOrNull()
                    val longitude = lon.toDoubleOrNull()
                    if (latitude != null && longitude != null && name.isNotBlank()) {
                        scope.launch {
                            val ok = onSendWaypoint(name, description, latitude, longitude, expireMinutes.toIntOrNull() ?: 60)
                            status = if (ok) "Waypoint sent." else "Could not send waypoint."
                        }
                    }
                },
                modifier = Modifier.testTag("send_waypoint")
            ) { Text("Send waypoint") }
            status?.let { Text(it) }
            waypoints.filterNot { it.isExpired() }.forEach { waypoint ->
                Column(modifier = Modifier.fillMaxWidth().testTag("waypoint_${waypoint.id}")) {
                    Text(waypoint.name, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (waypoint.hasPosition()) {
                            "${waypoint.latitude}, ${waypoint.longitude}"
                        } else {
                            "No position"
                        },
                        color = palette.textSecondary
                    )
                    if (waypoint.description.isNotBlank()) Text(waypoint.description)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onDeleteWaypoint(waypoint.id) }) { Text("Remove") }
                    }
                }
            }
        }
    }
}
