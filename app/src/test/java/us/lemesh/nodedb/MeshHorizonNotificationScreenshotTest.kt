package us.lemesh.nodedb

import android.app.Notification
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import us.lemesh.nodedb.data.BleConnectionStatus
import us.lemesh.nodedb.data.BleSyncUiState
import us.lemesh.nodedb.data.LivePacketEvent
import us.lemesh.nodedb.data.PersistentNotificationConfig
import us.lemesh.nodedb.data.SurveyTrailState
import us.lemesh.nodedb.feature.rfplanner.bridge.MeshBleForegroundService
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MeshHorizonNotificationScreenshotTest {

    @Test
    fun renderCollapsedAndExpandedRadioNotification() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val nowMs = 1_760_000_000_000L
        val notification = MeshBleForegroundService.buildNotification(
            context = context,
            bleState = BleSyncUiState(
                status = BleConnectionStatus.CONNECTED,
                connectedShortName = "LEM-Carry",
                localBatteryPercent = 84,
                localChannelUtilPercent = 5.4f
            ),
            packetFirehose = listOf(
                LivePacketEvent(
                    id = 1L,
                    timestampMs = nowMs - 120_000L,
                    fromNodeNum = 0x9A02,
                    fromDisplayName = "Harborcreek",
                    toNodeNum = 0xFFFFFFFF.toInt(),
                    portNum = 1,
                    portName = "TEXT",
                    rxSnr = 5.8f,
                    rxRssi = -91,
                    hopStart = 3,
                    hopLimit = 3,
                    decodedSummary = "hello",
                    isRoutingError = false,
                    routingErrorName = null,
                    rawHex = "",
                    rawBase64 = "",
                    wireFieldBreakdown = emptyList()
                )
            ),
            config = PersistentNotificationConfig(),
            surveyState = SurveyTrailState(),
            nowMs = nowMs,
            mqttConnected = true,
            unreadDmCount = 1
        )

        assertEquals(Notification.CATEGORY_SERVICE, notification.category)
        val collapsed = notification.contentView ?: notification.bigContentView
        val expanded = notification.bigContentView
        assertNotNull(collapsed)
        assertNotNull(expanded)

        val darkContext = nightContext(context, dark = true)
        val lightContext = nightContext(context, dark = false)
        val darkNotification = MeshBleForegroundService.buildNotification(
            context = darkContext,
            bleState = BleSyncUiState(
                status = BleConnectionStatus.CONNECTED,
                connectedShortName = "LEM-Carry",
                localBatteryPercent = 84,
                localChannelUtilPercent = 5.4f
            ),
            packetFirehose = listOf(
                LivePacketEvent(
                    id = 1L,
                    timestampMs = nowMs - 120_000L,
                    fromNodeNum = 0x9A02,
                    fromDisplayName = "Harborcreek",
                    toNodeNum = 0xFFFFFFFF.toInt(),
                    portNum = 1,
                    portName = "TEXT",
                    rxSnr = 5.8f,
                    rxRssi = -91,
                    hopStart = 3,
                    hopLimit = 3,
                    decodedSummary = "hello",
                    isRoutingError = false,
                    routingErrorName = null,
                    rawHex = "",
                    rawBase64 = "",
                    wireFieldBreakdown = emptyList()
                )
            ),
            config = PersistentNotificationConfig(),
            surveyState = SurveyTrailState(),
            nowMs = nowMs,
            mqttConnected = true,
            unreadDmCount = 1
        )
        val lightNotification = MeshBleForegroundService.buildNotification(
            context = lightContext,
            bleState = BleSyncUiState(
                status = BleConnectionStatus.CONNECTED,
                connectedShortName = "LEM-Carry",
                localBatteryPercent = 84,
                localChannelUtilPercent = 5.4f
            ),
            packetFirehose = listOf(
                LivePacketEvent(
                    id = 1L,
                    timestampMs = nowMs - 120_000L,
                    fromNodeNum = 0x9A02,
                    fromDisplayName = "Harborcreek",
                    toNodeNum = 0xFFFFFFFF.toInt(),
                    portNum = 1,
                    portName = "TEXT",
                    rxSnr = 5.8f,
                    rxRssi = -91,
                    hopStart = 3,
                    hopLimit = 3,
                    decodedSummary = "hello",
                    isRoutingError = false,
                    routingErrorName = null,
                    rawHex = "",
                    rawBase64 = "",
                    wireFieldBreakdown = emptyList()
                )
            ),
            config = PersistentNotificationConfig(),
            surveyState = SurveyTrailState(),
            nowMs = nowMs,
            mqttConnected = true,
            unreadDmCount = 1
        )
        saveRemoteViews(darkContext, darkNotification.contentView ?: darkNotification.bigContentView!!, "notification-collapsed.png", dark = true)
        saveRemoteViews(darkContext, darkNotification.bigContentView!!, "notification-expanded.png", dark = true)
        saveRemoteViews(lightContext, lightNotification.contentView ?: lightNotification.bigContentView!!, "notification-collapsed-light.png", dark = false)
        saveRemoteViews(lightContext, lightNotification.bigContentView!!, "notification-expanded-light.png", dark = false)
    }

    private fun nightContext(base: Context, dark: Boolean): Context {
        val config = android.content.res.Configuration(base.resources.configuration)
        config.uiMode = (config.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK.inv()) or
            if (dark) android.content.res.Configuration.UI_MODE_NIGHT_YES
            else android.content.res.Configuration.UI_MODE_NIGHT_NO
        return base.createConfigurationContext(config)
    }

    private fun saveRemoteViews(
        context: Context,
        remoteViews: android.widget.RemoteViews,
        name: String,
        dark: Boolean
    ) {
        val view = remoteViews.apply(context, FrameLayout(context))
        val width = 1080
        view.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        view.layout(0, 0, view.measuredWidth, view.measuredHeight.coerceAtLeast(96))
        val bitmap = Bitmap.createBitmap(
            view.measuredWidth.coerceAtLeast(1),
            view.measuredHeight.coerceAtLeast(1),
            Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(bitmap)
        canvas.drawColor(if (dark) 0xFF061018.toInt() else 0xFFF4FAFC.toInt())
        view.draw(canvas)
        listOf(File("/opt/cursor/artifacts"), File("build/screenshots")).forEach { dir ->
            dir.mkdirs()
            File(dir, name).outputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        }
    }
}
