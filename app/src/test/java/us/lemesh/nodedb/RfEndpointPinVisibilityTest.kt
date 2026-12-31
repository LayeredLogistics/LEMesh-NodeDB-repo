package us.lemesh.nodedb

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import us.lemesh.nodedb.ui.rfEndpointPinsVisibleForMode
import us.lemesh.nodedb.ui.rfEndpointPinsVisibleOnHomeMap
import us.lemesh.nodedb.ui.state.WorkspaceMode

class RfEndpointPinVisibilityTest {
    @Test
    fun homeMapNeverShowsPersistedRfEndpointPins() {
        assertFalse(rfEndpointPinsVisibleOnHomeMap())
        assertFalse(rfEndpointPinsVisibleForMode(WorkspaceMode.MESH))
        assertFalse(rfEndpointPinsVisibleForMode(WorkspaceMode.TELEMETRY))
        assertFalse(rfEndpointPinsVisibleForMode(WorkspaceMode.OPS))
    }

    @Test
    fun rfToolsShowEndpointPinsOnlyWhileActive() {
        assertTrue(rfEndpointPinsVisibleForMode(WorkspaceMode.VIEWSHED))
        assertTrue(rfEndpointPinsVisibleForMode(WorkspaceMode.BRIDGE))
    }
}
