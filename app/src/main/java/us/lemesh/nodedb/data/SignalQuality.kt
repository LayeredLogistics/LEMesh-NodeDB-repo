package us.lemesh.nodedb.data

enum class SignalQuality(
    val label: String,
    val shapeCue: String
) {
    GOOD("Good", "●"),
    FAIR("Fair", "◆"),
    WEAK("Weak", "▲"),
    UNKNOWN("Unknown", "○");

    companion object {
        fun fromSnr(snrDb: Double?): SignalQuality = when {
            snrDb == null -> UNKNOWN
            snrDb >= 0.0 -> GOOD
            snrDb >= -8.0 -> FAIR
            else -> WEAK
        }
    }
}

object FriendlyErrors {
    fun fromThrowable(error: Throwable?): String {
        val raw = error?.message.orEmpty()
        return fromMessage(raw)
    }

    fun fromMessage(raw: String?): String {
        val text = raw.orEmpty().trim()
        if (text.isEmpty()) return "Something went wrong. Try again in a moment."
        val lower = text.lowercase()
        return when {
            "permission" in lower || "denied" in lower ->
                "Mesh Horizon needs permission for that step. You can allow it in Android Settings."
            "timeout" in lower || "timed out" in lower ->
                "The radio took too long to answer. Move closer and try again."
            "bluetooth" in lower || "ble" in lower || "gatt" in lower ->
                "The radio connection dropped. Check that Bluetooth is on and the radio is nearby."
            "mqtt" in lower || "broker" in lower ->
                "The network connection did not go through. Check your login and try again."
            "network" in lower || "unable to resolve" in lower || "failed to connect" in lower ->
                "Mesh Horizon could not reach the network. Check Wi-Fi or mobile data."
            "install" in lower ->
                "Android could not start the installer. Allow installs from this app, then try again."
            else -> "That did not work. Try again, or use Report a problem if it keeps happening."
        }
    }
}
