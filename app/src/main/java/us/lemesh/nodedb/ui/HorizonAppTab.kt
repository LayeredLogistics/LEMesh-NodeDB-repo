package us.lemesh.nodedb.ui

/**
 * Top-level Mesh Horizon destinations. RF planner modes stay on [us.lemesh.nodedb.ui.state.WorkspaceMode]
 * and open from Map or Tools so existing planner, telemetry, and field-logging flows keep working.
 */
enum class HorizonAppTab(val id: String, val label: String) {
    MAP("map", "Map"),
    CHATS("chats", "Chats"),
    NODES("nodes", "Nodes"),
    NETWORK("network", "Network"),
    TOOLS("tools", "Tools");

    companion object {
        fun fromId(raw: String?): HorizonAppTab =
            entries.firstOrNull { it.id == raw || it.name == raw } ?: MAP
    }
}
