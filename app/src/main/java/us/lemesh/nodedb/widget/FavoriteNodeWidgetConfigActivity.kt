package us.lemesh.nodedb.widget

import android.appwidget.AppWidgetManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.GlanceAppWidgetManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import us.lemesh.nodedb.data.MeshAppRuntime
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.WidgetSnapshotStore
import us.lemesh.nodedb.ui.theme.HorizonCard
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.HorizonSectionHeader
import us.lemesh.nodedb.ui.theme.HorizonTheme

class FavoriteNodeWidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val widgetId = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        setResult(RESULT_CANCELED)
        setContent {
            HorizonTheme {
                us.lemesh.nodedb.ui.HideImeOnBackHandler()
                val scope = rememberCoroutineScope()
                val nodes by produceState(initialValue = emptyList<MeshNode>()) {
                    value = withContext(Dispatchers.IO) {
                        MeshAppRuntime.get(this@FavoriteNodeWidgetConfigActivity)
                            .nodePersistenceRepository
                            .getAllNodesOnce()
                            .sortedBy { it.displayLongName.lowercase() }
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HorizonSectionHeader(
                        title = "Favorite widget node",
                        subtitle = "Choose which station this home-screen widget tracks."
                    )
                    if (nodes.isEmpty()) {
                        HorizonCard {
                            Text(text = "No nodes stored yet", color = HorizonColors.textMain)
                            Text(
                                text = "Open Mesh Horizon, connect or import a NodeDB, then reconfigure this widget.",
                                color = HorizonColors.textDim
                            )
                        }
                    }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(nodes, key = { it.stableKey }) { node ->
                            HorizonCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        scope.launch {
                                            val store = WidgetSnapshotStore(this@FavoriteNodeWidgetConfigActivity)
                                            store.setConfiguredFavoriteNodeNum(node.num?.toInt(), widgetId)
                                            HorizonWidgetUpdater.refreshFromRuntime(
                                                this@FavoriteNodeWidgetConfigActivity,
                                                force = true
                                            )
                                            val glanceId = GlanceAppWidgetManager(this@FavoriteNodeWidgetConfigActivity)
                                                .getGlanceIdBy(widgetId)
                                            FavoriteTelemetryWidget().update(
                                                this@FavoriteNodeWidgetConfigActivity,
                                                glanceId
                                            )
                                            setResult(
                                                RESULT_OK,
                                                intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                                            )
                                            finish()
                                        }
                                    }
                            ) {
                                Text(text = node.displayLongName, color = HorizonColors.textMain)
                                Text(text = node.id, color = HorizonColors.textDim)
                            }
                        }
                    }
                }
            }
        }
    }
}
