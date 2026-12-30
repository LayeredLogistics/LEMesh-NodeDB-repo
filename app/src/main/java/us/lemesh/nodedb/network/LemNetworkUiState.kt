package us.lemesh.nodedb.network

enum class LemConnectionStatus(val label: String) {
    SIGNED_OUT("Signed out"),
    CONNECTING("Connecting"),
    CONNECTED("Connected"),
    ERROR("Error")
}

data class LemNetworkUiState(
    val status: LemConnectionStatus = LemConnectionStatus.SIGNED_OUT,
    val username: String = "",
    val hasCredentials: Boolean = false,
    val showCredentialPrompt: Boolean = false,
    val lastError: String? = null,
    val lastTestResult: String? = null,
    val packetsReceived: Int = 0,
    val packetsPublished: Int = 0,
    val queueSize: Int = 0,
    val cadenceReason: String = "signed-out",
    val health: LemHealthSummary? = null,
    val coverageCells: List<LemCoverageCell> = emptyList(),
    val apiSource: String = "none",
    val prefs: LemNetworkPrefsState = LemNetworkPrefsState()
)
