package us.lemesh.nodedb.feature.topology3d

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONObject

internal class Topology3DBridge {
    var webView: WebView? = null
    var onReady: (() -> Unit)? = null
    var onNodeTap: ((String) -> Unit)? = null
    var onCamera: ((TopologyCameraState) -> Unit)? = null
    var onCapture: ((String) -> Unit)? = null
    private val main = Handler(Looper.getMainLooper())
    private val pending = ArrayDeque<String>()
    @Volatile
    var ready: Boolean = false
        private set

    fun attach(view: WebView) {
        webView = view
    }

    fun detach() {
        webView = null
        ready = false
        pending.clear()
    }

    fun markReady() {
        ready = true
        flush()
        onReady?.invoke()
    }

    fun send(json: String) {
        if (!ready) {
            if (pending.size > 32) pending.removeFirst()
            pending.addLast(json)
            return
        }
        evaluate(json)
    }

    fun handleHostMessage(raw: String) {
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return
        when (obj.optString("type")) {
            "ready" -> markReady()
            "nodeTap" -> onNodeTap?.invoke(obj.optString("id"))
            "camera" -> onCamera?.invoke(
                TopologyCameraState(
                    lat = obj.optDouble("lat", 42.1292),
                    lon = obj.optDouble("lon", -80.0851),
                    zoom = obj.optDouble("zoom", 10.4),
                    bearing = obj.optDouble("bearing", 0.0),
                    pitch = obj.optDouble("pitch", 54.0)
                )
            )
            "capture" -> onCapture?.invoke(obj.optString("dataUrl"))
        }
    }

    private fun flush() {
        while (pending.isNotEmpty()) {
            evaluate(pending.removeFirst())
        }
    }

    private fun evaluate(json: String) {
        val view = webView ?: return
        val quoted = JSONObject.quote(json)
        main.post {
            view.evaluateJavascript(
                "window.TopologyApp && window.TopologyApp.onHostMessage($quoted);",
                null
            )
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun Topology3DWebView(
    bridge: Topology3DBridge,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val tileProxy = remember { TopologyTileProxy(context.applicationContext) }
    val assetLoader = remember {
        WebViewAssetLoader.Builder()
            .setDomain("appassets.androidplatform.net")
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
            .addPathHandler("/", WebViewAssetLoader.PathHandler { path -> tileProxy.handle(path) })
            .build()
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                setBackgroundColor(0xFF061018.toInt())
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.mediaPlaybackRequiresUserGesture = true
                settings.cacheMode = WebSettings.LOAD_DEFAULT
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                isVerticalScrollBarEnabled = false
                isHorizontalScrollBarEnabled = false
                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView,
                        request: WebResourceRequest
                    ): WebResourceResponse? {
                        return assetLoader.shouldInterceptRequest(request.url)
                    }

                    override fun shouldOverrideUrlLoading(
                        view: WebView,
                        request: WebResourceRequest
                    ): Boolean {
                        val host = request.url.host.orEmpty()
                        return host != "appassets.androidplatform.net"
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                    }
                }
                if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
                    WebViewCompat.addWebMessageListener(
                        this,
                        "TopologyHost",
                        setOf("https://appassets.androidplatform.net")
                    ) { _, message, _, _, _ ->
                        message.data?.let { bridge.handleHostMessage(it) }
                    }
                } else {
                    addJavascriptInterface(object {
                        @android.webkit.JavascriptInterface
                        fun postMessage(payload: String) {
                            bridge.handleHostMessage(payload)
                        }
                    }, "TopologyHost")
                }
                bridge.attach(this)
                loadUrl("https://appassets.androidplatform.net/assets/topology3d/index.html")
            }
        },
        update = { view ->
            bridge.attach(view)
        }
    )

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            val view = bridge.webView ?: return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    view.onPause()
                    view.evaluateJavascript("window.TopologyApp && window.TopologyApp.setPaused(true);", null)
                }
                Lifecycle.Event.ON_RESUME -> {
                    view.onResume()
                    view.evaluateJavascript("window.TopologyApp && window.TopologyApp.setPaused(false);", null)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            bridge.webView?.apply {
                stopLoading()
                loadUrl("about:blank")
                destroy()
            }
            bridge.detach()
        }
    }
}

internal fun decodeDataUrlBitmap(dataUrl: String): Bitmap? {
    val comma = dataUrl.indexOf(',')
    if (comma < 0) return null
    val payload = dataUrl.substring(comma + 1)
    val bytes = runCatching { android.util.Base64.decode(payload, android.util.Base64.DEFAULT) }.getOrNull()
        ?: return null
    return android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
}
