package us.lemesh.nodedb.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import java.util.concurrent.atomic.AtomicBoolean

/**
 * When the soft keyboard is visible, system back / the keyboard-hide control must
 * only hide the IME. Navigation, dialogs, and sheets stay put until a later back.
 */
object ImeBackPolicy {
    fun shouldHideImeOnly(imeVisible: Boolean): Boolean = imeVisible

    fun shouldDispatchBack(imeVisible: Boolean): Boolean = !imeVisible
}

/**
 * Tracks IME visibility without reading [androidx.compose.foundation.layout.WindowInsets]
 * during composition. Reading those insets from the activity root recomposes the whole
 * map on every keyboard animation frame, and writing Compose state from a layout
 * listener can keep the main thread busy until the app has to be force-closed.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun rememberImeVisible(): Boolean {
    val composeImeVisible = WindowInsets.isImeVisible
    val view = LocalView.current
    val windowImeVisible = remember(view) { mutableStateOf(view.isImeVisibleNow()) }

    DisposableEffect(view) {
        val listener = android.view.ViewTreeObserver.OnGlobalLayoutListener {
            val visible = view.isImeVisibleNow()
            if (visible != windowImeVisible.value) {
                view.post {
                    if (view.isAttachedToWindow) {
                        windowImeVisible.value = view.isImeVisibleNow()
                    }
                }
            }
        }
        val observer = view.viewTreeObserver
        observer.addOnGlobalLayoutListener(listener)
        onDispose {
            if (observer.isAlive) {
                observer.removeOnGlobalLayoutListener(listener)
            }
        }
    }

    return composeImeVisible || windowImeVisible.value
}

@Composable
fun HideImeOnBackHandler() {
    val imeVisible = rememberImeVisible()
    val hideIme = rememberHideImeAction()
    val view = LocalView.current
    BackHandler(enabled = ImeBackPolicy.shouldHideImeOnly(imeVisible)) {
        if (view.isImeVisibleNow() || imeVisible) {
            hideIme()
        }
    }
}

@Composable
fun ImeAwareBackHandler(
    enabled: Boolean = true,
    onBack: () -> Unit
) {
    val imeVisible = rememberImeVisible()
    val view = LocalView.current
    HideImeOnBackHandler()
    BackHandler(
        enabled = enabled && ImeBackPolicy.shouldDispatchBack(imeVisible) && !view.isImeVisibleNow(),
        onBack = onBack
    )
}

/**
 * Dialog and sheet windows often deliver back as [onDismissRequest]. If the IME is
 * visible, hide the keyboard and keep the overlay open.
 */
@Composable
fun rememberImeAwareDismissRequest(onDismissRequest: () -> Unit): () -> Unit {
    val imeVisible = rememberImeVisible()
    val hideIme = rememberHideImeAction()
    val view = LocalView.current
    val latestImeVisible = rememberUpdatedState(imeVisible)
    val latestHideIme = rememberUpdatedState(hideIme)
    val latestDismiss = rememberUpdatedState(onDismissRequest)
    return remember(view) {
        {
            if (view.imeConsumesBack() || ImeBackPolicy.shouldHideImeOnly(latestImeVisible.value)) {
                latestHideIme.value()
            } else {
                latestDismiss.value()
            }
        }
    }
}

@Composable
fun rememberHideImeAction(): () -> Unit {
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val view = LocalView.current
    return remember(keyboardController, focusManager, view) {
        {
            hideImeWithoutBlocking(view) {
                keyboardController?.hide()
                val window = view.context.findActivity()?.window
                if (window != null) {
                    WindowCompat.getInsetsController(window, view)
                        .hide(WindowInsetsCompat.Type.ime())
                }
                // Clear focus after the keyboard has started hiding. Doing it
                // synchronously inside back dispatch can refocus the field and
                // re-show the Samsung keyboard, which then sends back again.
                view.post {
                    if (view.isAttachedToWindow && !view.isImeVisibleNow()) {
                        focusManager.clearFocus(force = true)
                    }
                }
            }
        }
    }
}

private val hideInFlight = AtomicBoolean(false)

private fun hideImeWithoutBlocking(view: View, hide: () -> Unit) {
    if (!hideInFlight.compareAndSet(false, true)) return
    try {
        hide()
    } finally {
        view.post { hideInFlight.set(false) }
    }
}

private fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

internal fun View.isImeVisibleNow(): Boolean {
    val insets = ViewCompat.getRootWindowInsets(this) ?: return false
    return insets.isVisible(WindowInsetsCompat.Type.ime()) ||
        insets.getInsets(WindowInsetsCompat.Type.ime()).bottom > 0
}

/**
 * Samsung's keyboard-hide control sends BACK while the keyboard is still shown.
 * The sheet window can miss the activity IME insets, so check both windows.
 */
internal fun View.imeConsumesBack(): Boolean {
    if (isImeVisibleNow()) return true
    val activityDecor = context.findActivity()?.window?.decorView
    return activityDecor != null && activityDecor !== this && activityDecor.isImeVisibleNow()
}
