package us.lemesh.nodedb.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import kotlinx.coroutines.flow.collectLatest

enum class HorizonWidthClass {
    COMPACT,
    MEDIUM,
    EXPANDED
}

enum class HorizonHeightClass {
    COMPACT,
    MEDIUM,
    EXPANDED
}

enum class HorizonPosture {
    FLAT,
    TABLETOP,
    BOOK
}

@Immutable
data class HorizonAdaptiveInfo(
    val widthClass: HorizonWidthClass,
    val heightClass: HorizonHeightClass,
    val posture: HorizonPosture,
    val hingeStartPx: Int? = null,
    val hingeEndPx: Int? = null,
    val hingeTopPx: Int? = null,
    val hingeBottomPx: Int? = null
) {
    val isCompact: Boolean get() = widthClass == HorizonWidthClass.COMPACT
    val isMedium: Boolean get() = widthClass == HorizonWidthClass.MEDIUM
    val isExpanded: Boolean get() = widthClass == HorizonWidthClass.EXPANDED
    val useNavRail: Boolean get() = widthClass != HorizonWidthClass.COMPACT && posture != HorizonPosture.TABLETOP
    val useBottomNav: Boolean get() = !useNavRail
    val useTwoPane: Boolean get() = widthClass == HorizonWidthClass.EXPANDED && posture != HorizonPosture.TABLETOP
    val isTabletop: Boolean get() = posture == HorizonPosture.TABLETOP
    val isBook: Boolean get() = posture == HorizonPosture.BOOK
    val isCoverLike: Boolean get() = widthClass == HorizonWidthClass.COMPACT
}

/**
 * WindowSizeClass width breakpoints: compact < 600dp, medium < 840dp, expanded otherwise.
 */
fun horizonWidthClass(maxWidth: Dp, maxHeight: Dp = 800.dp): HorizonWidthClass = when {
    maxWidth < 600.dp -> HorizonWidthClass.COMPACT
    maxWidth < 840.dp -> HorizonWidthClass.MEDIUM
    else -> HorizonWidthClass.EXPANDED
}

fun horizonHeightClass(maxHeight: Dp): HorizonHeightClass = when {
    maxHeight < 480.dp -> HorizonHeightClass.COMPACT
    maxHeight < 900.dp -> HorizonHeightClass.MEDIUM
    else -> HorizonHeightClass.EXPANDED
}

fun foldingFeatureToPosture(feature: FoldingFeature?): HorizonPosture {
    if (feature == null || feature.state != FoldingFeature.State.HALF_OPENED) {
        return HorizonPosture.FLAT
    }
    return if (feature.orientation == FoldingFeature.Orientation.HORIZONTAL) {
        HorizonPosture.TABLETOP
    } else {
        HorizonPosture.BOOK
    }
}

@Composable
fun rememberFoldingFeature(): State<FoldingFeature?> {
    val context = LocalContext.current
    return produceState<FoldingFeature?>(initialValue = null, context) {
        val activity = context.findActivity() ?: return@produceState
        // Robolectric's WindowInfoTracker can emit continuously and keep Compose from idling.
        val fingerprint = android.os.Build.FINGERPRINT.orEmpty()
        val robolectric = fingerprint.contains("robolectric", ignoreCase = true) ||
            runCatching { Class.forName("org.robolectric.Robolectric") }.isSuccess
        if (robolectric) {
            return@produceState
        }
        runCatching {
            WindowInfoTracker.getOrCreate(activity)
                .windowLayoutInfo(activity)
                .collectLatest { info ->
                    val feature = info.displayFeatures.filterIsInstance<FoldingFeature>().firstOrNull()
                    val previous = value
                    val unchanged = previous?.state == feature?.state &&
                        previous?.orientation == feature?.orientation &&
                        previous?.bounds == feature?.bounds
                    if (!unchanged) {
                        value = feature
                    }
                }
        }
    }
}

@Composable
fun rememberHorizonAdaptiveInfo(maxWidth: Dp, maxHeight: Dp): HorizonAdaptiveInfo {
    val foldingFeature = rememberFoldingFeature().value
    val bounds = foldingFeature?.bounds
    return HorizonAdaptiveInfo(
        widthClass = horizonWidthClass(maxWidth, maxHeight),
        heightClass = horizonHeightClass(maxHeight),
        posture = foldingFeatureToPosture(foldingFeature),
        hingeStartPx = bounds?.left,
        hingeEndPx = bounds?.right,
        hingeTopPx = bounds?.top,
        hingeBottomPx = bounds?.bottom
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
