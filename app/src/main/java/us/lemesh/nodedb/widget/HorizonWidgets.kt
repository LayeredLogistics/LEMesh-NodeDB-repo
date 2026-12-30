package us.lemesh.nodedb.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import us.lemesh.nodedb.MainActivity
import us.lemesh.nodedb.data.TimeUtils
import us.lemesh.nodedb.data.WidgetFavoriteTelemetry
import us.lemesh.nodedb.data.WidgetSnapshot
import us.lemesh.nodedb.data.WidgetSnapshotStore
import java.util.Locale

private val LakeNight = ColorProvider(Color(0xFF061018))
private val LakeCard = ColorProvider(Color(0xFF10202C))
private val Ice = ColorProvider(Color(0xFF3ED6EA))
private val Snow = ColorProvider(Color(0xFFF3FAFD))
private val Mist = ColorProvider(Color(0xFFC5D7E4))
private val Mute = ColorProvider(Color(0xFF8AA3B5))
private val Good = ColorProvider(Color(0xFF2EE59A))
private val Warn = ColorProvider(Color(0xFFF5B942))

internal fun widgetLaunchIntent(context: Context, action: String? = null): Intent {
    return Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        if (!action.isNullOrBlank()) {
            putExtra(MainActivity.EXTRA_WIDGET_ACTION, action)
        }
    }
}

internal fun sparklineBarCount(width: Dp): Int {
    val usable = (width.value - 24f).coerceAtLeast(48f)
    return (usable / 9f).toInt().coerceIn(6, 24)
}

@Composable
private fun WidgetScaffold(
    title: String,
    modifier: GlanceModifier = GlanceModifier,
    content: @Composable () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(LakeNight)
            .cornerRadius(20.dp)
            .padding(12.dp)
    ) {
        Text(
            text = title,
            style = TextStyle(color = Ice, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        )
        Spacer(modifier = GlanceModifier.height(8.dp))
        content()
    }
}

@Composable
private fun MetricLine(label: String, value: String, valueColor: ColorProvider = Snow) {
    Row(modifier = GlanceModifier.fillMaxWidth()) {
        Text(text = label, style = TextStyle(color = Mute, fontSize = 12.sp), modifier = GlanceModifier.defaultWeight())
        Text(text = value, style = TextStyle(color = valueColor, fontSize = 13.sp, fontWeight = FontWeight.Bold))
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    modifier: GlanceModifier = GlanceModifier,
    valueColor: ColorProvider = Snow
) {
    Column(
        modifier = modifier
            .background(LakeCard)
            .cornerRadius(12.dp)
            .padding(horizontal = 8.dp, vertical = 8.dp)
    ) {
        Text(text = label, style = TextStyle(color = Mute, fontSize = 11.sp))
        Spacer(modifier = GlanceModifier.height(4.dp))
        Text(text = value, style = TextStyle(color = valueColor, fontSize = 16.sp, fontWeight = FontWeight.Bold), maxLines = 1)
    }
}

class MeshStatusWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = WidgetSnapshotStore(context).read()
        provideContent {
            val size = LocalSize.current
            val compact = size.width < 180.dp || size.height < 120.dp
            val expanded = size.width >= 280.dp && size.height >= 140.dp
            val last = if (snapshot.lastPacketMs > 0L) {
                TimeUtils.formatMetricFreshness(snapshot.lastPacketMs)
            } else {
                "No packets yet"
            }
            WidgetScaffold(
                title = "MESH HORIZON",
                modifier = GlanceModifier.clickable(actionStartActivity(widgetLaunchIntent(context)))
            ) {
                Text(
                    text = snapshot.bleStatus,
                    style = TextStyle(color = Snow, fontSize = if (compact) 16.sp else 20.sp, fontWeight = FontWeight.Bold)
                )
                Spacer(modifier = GlanceModifier.height(6.dp))
                if (expanded) {
                    Row(modifier = GlanceModifier.fillMaxWidth()) {
                        StatTile("Heard", snapshot.nodesHeard.toString(), GlanceModifier.defaultWeight(), Ice)
                        Spacer(modifier = GlanceModifier.width(8.dp))
                        StatTile("Online 1h", snapshot.onlineCount.toString(), GlanceModifier.defaultWeight(), Good)
                        Spacer(modifier = GlanceModifier.width(8.dp))
                        StatTile("Last packet", last, GlanceModifier.defaultWeight(), Mist)
                    }
                } else {
                    MetricLine("Heard", snapshot.nodesHeard.toString(), Ice)
                    MetricLine("Online 1h", snapshot.onlineCount.toString(), Good)
                    if (!compact) {
                        MetricLine("Last packet", last, Mist)
                    }
                }
            }
        }
    }
}

class FavoriteTelemetryWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val store = WidgetSnapshotStore(context)
        val snapshot = store.read()
        val appWidgetId = runCatching { GlanceAppWidgetManager(context).getAppWidgetId(id) }.getOrNull()
        val fav = appWidgetId?.let { store.favoriteForWidget(it) } ?: snapshot.favorite
        provideContent {
            FavoriteTelemetryContent(fav = fav, context = context)
        }
    }
}

@Composable
private fun FavoriteTelemetryContent(fav: WidgetFavoriteTelemetry, context: Context) {
    val size = LocalSize.current
    val compact = size.height < 140.dp || size.width < 160.dp
    val showEnvironment = size.height >= 180.dp
    val wide = size.width >= 280.dp
    WidgetScaffold(
        title = "FAVORITE NODE",
        modifier = GlanceModifier.clickable(actionStartActivity(widgetLaunchIntent(context)))
    ) {
        Text(
            text = fav.name,
            style = TextStyle(color = Snow, fontSize = 16.sp, fontWeight = FontWeight.Bold),
            maxLines = 1
        )
        Spacer(modifier = GlanceModifier.height(6.dp))
        if (wide) {
            Row(modifier = GlanceModifier.fillMaxWidth()) {
                StatTile("Battery", fav.batteryPercent?.let { "$it%" } ?: "--", GlanceModifier.defaultWeight(), Good)
                Spacer(modifier = GlanceModifier.width(8.dp))
                StatTile("Voltage", fav.voltage?.let { String.format(Locale.US, "%.2f V", it) } ?: "--", GlanceModifier.defaultWeight())
                Spacer(modifier = GlanceModifier.width(8.dp))
                StatTile("SNR", fav.snrDb?.let { String.format(Locale.US, "%+.1f dB", it) } ?: "--", GlanceModifier.defaultWeight(), Ice)
            }
            if (!compact) {
                Spacer(modifier = GlanceModifier.height(6.dp))
                MetricLine("RSSI", fav.rssiDbm?.let { "$it dBm" } ?: "--")
            }
        } else {
            MetricLine("Battery", fav.batteryPercent?.let { "$it%" } ?: "--", Good)
            if (!compact) {
                MetricLine("Voltage", fav.voltage?.let { String.format(Locale.US, "%.2f V", it) } ?: "--")
            }
            MetricLine(
                "SNR / RSSI",
                "${fav.snrDb?.let { String.format(Locale.US, "%+.1f dB", it) } ?: "--"}  ${fav.rssiDbm?.let { "$it dBm" } ?: "--"}"
            )
        }
        if (showEnvironment) {
            MetricLine("Temp", fav.temperatureC?.let { String.format(Locale.US, "%.1f°C", it) } ?: "--")
            MetricLine("Humidity", fav.humidityPercent?.let { String.format(Locale.US, "%.0f%%", it) } ?: "--")
            MetricLine("Pressure", fav.pressureHpa?.let { String.format(Locale.US, "%.1f hPa", it) } ?: "--")
        }
    }
}

class ChannelUtilWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = WidgetSnapshotStore(context).read()
        provideContent {
            val size = LocalSize.current
            WidgetScaffold(
                title = "CHANNEL UTIL",
                modifier = GlanceModifier.clickable(actionStartActivity(widgetLaunchIntent(context)))
            ) {
                Text(
                    text = snapshot.latestChannelUtil?.let { String.format(Locale.US, "%.1f%%", it) } ?: "--",
                    style = TextStyle(color = Ice, fontSize = if (size.width < 180.dp) 18.sp else 22.sp, fontWeight = FontWeight.Bold)
                )
                Text(
                    text = "Air TX ${snapshot.latestAirUtilTx?.let { String.format(Locale.US, "%.1f%%", it) } ?: "--"}",
                    style = TextStyle(color = Mist, fontSize = 12.sp)
                )
                Spacer(modifier = GlanceModifier.height(8.dp))
                SparklineRow(snapshot = snapshot, width = size.width, tall = size.height >= 150.dp)
            }
        }
    }
}

@Composable
private fun SparklineRow(snapshot: WidgetSnapshot, width: Dp, tall: Boolean) {
    val samples = snapshot.channelUtilSamples.ifEmpty { listOf(0f) }
    val visible = samples.takeLast(sparklineBarCount(width))
    val max = (visible.maxOrNull() ?: 1f).coerceAtLeast(1f)
    val chartHeight = if (tall) 48f else 32f
    Row(
        modifier = GlanceModifier.fillMaxWidth().height(chartHeight.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        val rowScope = this
        visible.forEach { sample ->
            val h = ((sample / max) * (chartHeight - 4f)).coerceIn(4f, chartHeight - 4f)
            Spacer(
                modifier = with(rowScope) { GlanceModifier.defaultWeight() }
                    .height(h.dp)
                    .background(if (sample >= 25f) Warn else Ice)
                    .cornerRadius(2.dp)
            )
            Spacer(modifier = GlanceModifier.width(3.dp))
        }
    }
}

class QuickActionsWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = WidgetSnapshotStore(context).read()
        provideContent {
            val size = LocalSize.current
            val wide = size.width >= 280.dp && size.height < 160.dp
            val driveLabel = if (snapshot.driveTestRecording) "Stop drive test" else "Start drive test"
            WidgetScaffold(title = "QUICK ACTIONS") {
                if (wide) {
                    Row(modifier = GlanceModifier.fillMaxWidth()) {
                        ActionChip(
                            label = driveLabel,
                            intent = widgetLaunchIntent(context, MainActivity.WIDGET_ACTION_DRIVE_TEST),
                            modifier = GlanceModifier.defaultWeight()
                        )
                        Spacer(modifier = GlanceModifier.width(6.dp))
                        ActionChip(
                            label = "Traceroute",
                            intent = widgetLaunchIntent(context, MainActivity.WIDGET_ACTION_TRACEROUTE),
                            modifier = GlanceModifier.defaultWeight()
                        )
                        Spacer(modifier = GlanceModifier.width(6.dp))
                        ActionChip(
                            label = "Open map",
                            intent = widgetLaunchIntent(context, MainActivity.WIDGET_ACTION_MAP),
                            modifier = GlanceModifier.defaultWeight()
                        )
                    }
                } else {
                    ActionChip(
                        label = driveLabel,
                        intent = widgetLaunchIntent(context, MainActivity.WIDGET_ACTION_DRIVE_TEST)
                    )
                    Spacer(modifier = GlanceModifier.height(6.dp))
                    ActionChip(
                        label = "Traceroute favorite",
                        intent = widgetLaunchIntent(context, MainActivity.WIDGET_ACTION_TRACEROUTE)
                    )
                    if (size.height >= 130.dp) {
                        Spacer(modifier = GlanceModifier.height(6.dp))
                        ActionChip(
                            label = "Open map",
                            intent = widgetLaunchIntent(context, MainActivity.WIDGET_ACTION_MAP)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionChip(label: String, intent: Intent, modifier: GlanceModifier = GlanceModifier) {
    Text(
        text = label,
        style = TextStyle(color = LakeNight, fontSize = 13.sp, fontWeight = FontWeight.Bold),
        maxLines = 1,
        modifier = modifier
            .fillMaxWidth()
            .background(Ice)
            .cornerRadius(12.dp)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .clickable(actionStartActivity(intent))
    )
}

abstract class HorizonWidgetReceiver : GlanceAppWidgetReceiver() {
    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        val store = WidgetSnapshotStore(context)
        appWidgetIds.forEach { store.clearWidget(it) }
    }
}

class MeshStatusWidgetReceiver : HorizonWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MeshStatusWidget()
}

class FavoriteTelemetryWidgetReceiver : HorizonWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FavoriteTelemetryWidget()
}

class ChannelUtilWidgetReceiver : HorizonWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ChannelUtilWidget()
}

class QuickActionsWidgetReceiver : HorizonWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = QuickActionsWidget()
}
