package us.lemesh.nodedb.data

/**
 * Human-readable explanations for Meshtastic remote-admin routing failures.
 * Firmware 2.5+ requires a session passkey on state-changing remote admin
 * commands, and PKI admin only succeeds when the local radio's public key is
 * listed in the remote node's admin keys.
 */
enum class LocalRadioAdminAction {
    REBOOT,
    SHUTDOWN,
    FACTORY_RESET_CONFIG,
    FACTORY_RESET_DEVICE,
    NODEDB_RESET
}

object RemoteAdminSupport {
    const val SESSION_TTL_MS = 240_000L
    const val DEFAULT_REPLY_TIMEOUT_MS = 12_000L

    fun explainRoutingError(errorName: String?): String = when (errorName) {
        null, "", "NONE" -> "The remote node acknowledged the admin command."
        "ADMIN_PUBLIC_KEY_UNAUTHORIZED" ->
            "The admin key is not authorized on the remote node. Add this radio's public key to that node's Admin Keys, then try again."
        "ADMIN_BAD_SESSION_KEY" ->
            "The remote node rejected the admin session passkey. Refresh remote admin to fetch a new session, then retry."
        "PKI_UNKNOWN_PUBKEY" ->
            "The connected radio does not know the remote node's public key yet. Wait for a NodeInfo packet from that node, or use the legacy admin channel."
        "PKI_FAILED" ->
            "PKI decryption failed. The remote node could not decrypt this admin packet with its private key."
        "PKI_SEND_FAIL_PUBLIC_KEY" ->
            "The connected radio could not PKI-encrypt the admin packet because the destination public key is missing."
        "NOT_AUTHORIZED" ->
            "The remote node refused admin access. Enable the legacy admin channel on both radios, or authorize this radio's public key."
        "NO_CHANNEL" ->
            "No shared channel could carry the admin packet. Join the same primary channel, or configure a channel named admin."
        "NO_ROUTE" ->
            "The mesh has no route to the remote node right now."
        "TIMEOUT", "MAX_RETRANSMIT", "NO_RESPONSE" ->
            "The remote node did not answer before the mesh timed out."
        "RATE_LIMIT_EXCEEDED" ->
            "The remote node rate-limited admin traffic. Wait a few seconds and retry."
        "DUTY_CYCLE_LIMIT" ->
            "The connected radio hit its duty-cycle limit and could not transmit the admin packet."
        "GOT_NAK" ->
            "A hop along the path negatively acknowledged the admin packet."
        else -> "Admin command failed: $errorName"
    }

    fun explainTimeout(authMode: RemoteAdminAuthMode): String = when (authMode) {
        RemoteAdminAuthMode.PKI_DM ->
            "Timed out waiting for the remote node. Confirm the node is reachable and that this radio's public key is in its Admin Keys."
        RemoteAdminAuthMode.ADMIN_CHANNEL ->
            "Timed out waiting for the remote node on the legacy admin channel. Confirm both radios share a channel named admin."
        RemoteAdminAuthMode.LOCAL ->
            "Timed out waiting for the connected radio to answer the local admin request."
        RemoteAdminAuthMode.UNAVAILABLE ->
            "Remote admin is unavailable until the radio is connected."
    }
}
