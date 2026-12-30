package us.lemesh.nodedb.data

object FirmwareUpdateGuidance {
    const val WEB_FLASHER_URL = "https://flasher.meshtastic.org"

    fun guidance(installedVersion: String?): String {
        val version = installedVersion?.trim().orEmpty()
        if (version.isBlank()) {
            return "Connect the radio to read its firmware version. Flash updates with the Meshtastic web flasher."
        }
        return "Installed firmware $version. Compare it with the current stable release on the Meshtastic web flasher before updating. Full in-app OTA is not included yet."
    }
}
