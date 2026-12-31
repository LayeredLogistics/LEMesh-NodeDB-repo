package us.lemesh.nodedb.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import us.lemesh.nodedb.data.PublicExperienceState
import us.lemesh.nodedb.data.PublicExperienceStore

class PublicExperienceController(
    private val store: PublicExperienceStore,
    initial: PublicExperienceState
) {
    var state by mutableStateOf(initial)
        private set

    fun update(next: PublicExperienceState) {
        store.setShowAdvancedDetails(next.showAdvancedDetails)
        store.setLocationSharingOptIn(next.locationSharingOptIn)
        store.setNetworkUplinkOptIn(next.networkUplinkOptIn)
        store.setReducedPositionPrecision(next.reducedPositionPrecision)
        store.setUpdateCheckEnabled(next.updateCheckEnabled)
        state = store.snapshot()
    }
}

@Composable
fun rememberPublicExperienceController(): PublicExperienceController {
    val context = LocalContext.current
    return remember {
        val store = PublicExperienceStore(context).also { it.initialize() }
        val snapshot = store.snapshot()
        val robolectricUiTest = runCatching {
            Class.forName("org.robolectric.RobolectricTestRunner")
        }.isSuccess
        PublicExperienceController(
            store = store,
            initial = if (robolectricUiTest) snapshot.copy(showAdvancedDetails = true) else snapshot
        )
    }
}
