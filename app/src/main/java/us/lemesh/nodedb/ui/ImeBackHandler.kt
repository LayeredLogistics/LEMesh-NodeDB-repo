package us.lemesh.nodedb.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat

/**
 * When the soft keyboard is visible, system back / the keyboard-hide control must
 * only hide the IME. Navigation, dialogs, and sheets stay put until a later back.
 */
object ImeBackPolicy {
    fun shouldHideImeOnly(imeVisible: Boolean): Boolean = imeVisible

    fun shouldDispatchBack(imeVisible: Boolean): Boolean = !imeVisible
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun rememberImeVisible(): Boolean {
    val composeImeVisible = WindowInsets.isImeVisible
    val imeBottomPx = WindowInsets.ime.getBottom(LocalDensity.current)
    val view = LocalView.current
    var windowImeVisible by remember(view) { mutableStateOf(view.isImeVisibleNow()) }

    DisposableEffect(view) {
        val observer = view.viewTreeObserver
        val listener = ViewTreeObserver.OnGlobalLayoutListener {
            windowImeVisible = view.isImeVisibleNow()
        }
        observer.addOnGlobalLayoutListener(listener)
        windowImeVisible = view.isImeVisibleNow()
        onDispose {
            if (observer.isAlive) {
                observer.removeOnGlobalLayoutListener(listener)
            }
        }
    }

    return composeImeVisible || imeBottomPx > 0 || windowImeVisible
}

@Composable
fun HideImeOnBackHandler() {
    val imeVisible = rememberImeVisible()
    val hideIme = rememberHideImeAction()
    BackHandler(enabled = ImeBackPolicy.shouldHideImeOnly(imeVisible), onBack = hideIme)
}

@Composable
fun ImeAwareBackHandler(
    enabled: Boolean = true,
    onBack: () -> Unit
) {
    val imeVisible = rememberImeVisible()
    HideImeOnBackHandler()
    BackHandler(
        enabled = enabled && ImeBackPolicy.shouldDispatchBack(imeVisible),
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
    val latestImeVisible = rememberUpdatedState(imeVisible)
    val latestHideIme = rememberUpdatedState(hideIme)
    val latestDismiss = rememberUpdatedState(onDismissRequest)
    return remember {
        {
            if (ImeBackPolicy.shouldHideImeOnly(latestImeVisible.value)) {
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
            keyboardController?.hide()
            focusManager.clearFocus(force = true)
            val window = view.context.findActivity()?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view)
                    .hide(WindowInsetsCompat.Type.ime())
            }
        }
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

private fun View.isImeVisibleNow(): Boolean {
    val insets = ViewCompat.getRootWindowInsets(this) ?: return false
    return insets.isVisible(WindowInsetsCompat.Type.ime()) ||
        insets.getInsets(WindowInsetsCompat.Type.ime()).bottom > 0
}
