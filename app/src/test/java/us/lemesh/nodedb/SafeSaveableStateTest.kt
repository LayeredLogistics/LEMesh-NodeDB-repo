package us.lemesh.nodedb

import androidx.compose.runtime.mutableStateOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import us.lemesh.nodedb.ui.CameraFollowMode
import us.lemesh.nodedb.ui.booleanStateSaver
import us.lemesh.nodedb.ui.enumStateSaver
import us.lemesh.nodedb.ui.restoredBoolean
import us.lemesh.nodedb.ui.restoredString

class SafeSaveableStateTest {
    @Test
    fun booleanSaver_keepsBooleanAndFallsBackOnWrongType() {
        val saver = booleanStateSaver(false)
        val restored = with(saver) { restore(true) }
        assertEquals(true, restored?.value)

        val previousInstall = with(saver) { restore(mutableStateOf(true)) }
        assertEquals(true, previousInstall?.value)

        val mismatched = with(saver) { restore(CameraFollowMode.FREE_PAN) }
        assertEquals(false, mismatched?.value)
    }

    @Test
    fun enumSaver_acceptsPreviousEnumStateAndFallsBackOnWrongType() {
        val saver = enumStateSaver(CameraFollowMode.FREE_PAN)
        val fromName = with(saver) { restore(CameraFollowMode.FOLLOW_NORTH_UP.name) }
        assertEquals(CameraFollowMode.FOLLOW_NORTH_UP, fromName?.value)

        val previousInstall = with(saver) { restore(mutableStateOf(CameraFollowMode.FOLLOW_NORTH_UP)) }
        assertEquals(CameraFollowMode.FOLLOW_NORTH_UP, previousInstall?.value)

        val mismatched = with(saver) { restore(true) }
        assertEquals(CameraFollowMode.FREE_PAN, mismatched?.value)
    }

    @Test
    fun unwrap_readsSnapshotStateFromPreviousInstall() {
        assertEquals(true, restoredBoolean(mutableStateOf(true)))
        assertEquals("FREE_PAN", restoredString(mutableStateOf(CameraFollowMode.FREE_PAN)))
        assertNull(restoredBoolean(CameraFollowMode.FREE_PAN))
    }
}
