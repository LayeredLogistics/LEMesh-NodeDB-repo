package us.lemesh.nodedb

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import okio.ByteString.Companion.toByteString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.meshtastic.proto.AdminMessage
import org.meshtastic.proto.Config
import org.meshtastic.proto.Data
import org.meshtastic.proto.DeviceMetadata
import org.meshtastic.proto.FromRadio
import org.meshtastic.proto.MeshPacket
import org.meshtastic.proto.PortNum
import org.meshtastic.proto.Routing
import org.meshtastic.proto.ToRadio
import org.meshtastic.proto.User
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config as RoboConfig
import us.lemesh.nodedb.data.BleConnectionStatus
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.MeshtasticBleParser
import us.lemesh.nodedb.data.MeshtasticBleRepository
import us.lemesh.nodedb.data.RemoteAdminAuthMode
import us.lemesh.nodedb.data.RemoteAdminSupport
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
@RoboConfig(sdk = [35])
class RemoteAdminProtocolTest {

    private val localNum = 0x11223344L
    private val remoteNum = 0xAABBCCDDL
    private val destKey = ByteArray(32) { 7 }
    private val destKeyB64 = Base64.getEncoder().encodeToString(destKey)
    private val sessionKey = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)

    @Test
    fun adminPackets_usePkiFlagWithoutPuttingDestinationKeyInSenderField() {
        val encoded = MeshtasticBleParser.buildAdminGetMetadataPacket(
            targetNodeNum = remoteNum,
            packetId = 4242,
            publicKeyBytes = destKey,
            pkiEncrypted = true
        )
        val packet = ToRadio.ADAPTER.decode(encoded).packet!!
        assertEquals(remoteNum.toInt(), packet.to)
        assertEquals(0, packet.channel)
        assertEquals(7, packet.hop_limit)
        assertTrue(packet.want_ack)
        assertTrue(packet.pki_encrypted)
        assertEquals(0, packet.public_key.size)
        val admin = AdminMessage.ADAPTER.decode(packet.decoded!!.payload)
        assertEquals(true, admin.get_device_metadata_request)
        assertEquals(0, admin.session_passkey.size)
    }

    @Test
    fun setOwnerAndReboot_includeSessionPasskey() {
        val ownerPacket = ToRadio.ADAPTER.decode(
            MeshtasticBleParser.buildAdminSetOwnerPacket(
                targetNodeNum = remoteNum,
                longName = "Ridge Relay",
                shortName = "RDGE",
                packetId = 99,
                publicKeyBytes = destKey,
                sessionPasskey = sessionKey,
                pkiEncrypted = true
            )
        ).packet!!
        val ownerAdmin = AdminMessage.ADAPTER.decode(ownerPacket.decoded!!.payload)
        assertEquals("Ridge Relay", ownerAdmin.set_owner!!.long_name)
        assertEquals("RDGE", ownerAdmin.set_owner!!.short_name)
        assertTrue(ownerAdmin.session_passkey.toByteArray().contentEquals(sessionKey))

        val rebootAdmin = AdminMessage.ADAPTER.decode(
            ToRadio.ADAPTER.decode(
                MeshtasticBleParser.buildAdminRebootPacket(
                    targetNodeNum = remoteNum,
                    packetId = 100,
                    sessionPasskey = sessionKey,
                    pkiEncrypted = true,
                    publicKeyBytes = destKey
                )
            ).packet!!.decoded!!.payload
        )
        assertEquals(5, rebootAdmin.reboot_seconds)
        assertTrue(rebootAdmin.session_passkey.toByteArray().contentEquals(sessionKey))
    }

    @Test
    fun decodeAdminResponse_keepsSessionPasskeyAndOwner() {
        val payload = AdminMessage.ADAPTER.encode(
            AdminMessage(
                get_device_metadata_response = DeviceMetadata(firmware_version = "2.7.15"),
                session_passkey = sessionKey.toByteString()
            )
        )
        val frame = FromRadio.ADAPTER.encode(
            FromRadio(
                packet = MeshPacket(
                    id = 77,
                    from = remoteNum.toInt(),
                    to = localNum.toInt(),
                    decoded = Data(
                        portnum = PortNum.ADMIN_APP,
                        payload = payload.toByteString(),
                        request_id = 4242
                    )
                )
            )
        )
        val admin = MeshtasticBleParser.parseFromRadioWithDiagnostics(frame).adminResponse
        assertNotNull(admin)
        assertTrue(admin!!.sessionPasskey!!.contentEquals(sessionKey))
        assertEquals("2.7.15", admin.deviceMetadata?.firmwareVersion)
        assertEquals(4242L, admin.requestId)

        val ownerFrame = FromRadio.ADAPTER.encode(
            FromRadio(
                packet = MeshPacket(
                    from = remoteNum.toInt(),
                    decoded = Data(
                        portnum = PortNum.ADMIN_APP,
                        payload = AdminMessage.ADAPTER.encode(
                            AdminMessage(
                                get_owner_response = User(long_name = "Hilltop", short_name = "HILL"),
                                session_passkey = sessionKey.toByteString()
                            )
                        ).toByteString(),
                        request_id = 8
                    )
                )
            )
        )
        val owner = MeshtasticBleParser.parseFromRadioWithDiagnostics(ownerFrame).adminResponse!!
        assertEquals("Hilltop", owner.ownerLongName)
        assertEquals("HILL", owner.ownerShortName)
    }

    @Test
    fun routingErrors_explainUnauthorizedAdminKeyAndBadSession() {
        assertTrue(
            RemoteAdminSupport.explainRoutingError("ADMIN_PUBLIC_KEY_UNAUTHORIZED")
                .contains("admin key is not authorized", ignoreCase = true)
        )
        assertTrue(
            RemoteAdminSupport.explainRoutingError("ADMIN_BAD_SESSION_KEY")
                .contains("session passkey", ignoreCase = true)
        )
        assertEquals("PKI_FAILED", us.lemesh.nodedb.data.MeshtasticWireInspector.decodeRoutingErrorName(34))
        assertEquals("ADMIN_PUBLIC_KEY_UNAUTHORIZED", us.lemesh.nodedb.data.MeshtasticWireInspector.decodeRoutingErrorName(37))
    }

    @Test
    fun repository_opensSessionThenAppliesConfigWithPasskey() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val repo = MeshtasticBleRepository(scope = scope)
            repo.adminReplyTimeoutMs = 1_500L
            repo.setConnectionStatusForTest(BleConnectionStatus.CONNECTED, myNodeNum = localNum)
            val sent = mutableListOf<ByteArray>()
            repo.testToRadioSender = { bytes ->
                sent.add(bytes)
                autoReplyToAdmin(repo, bytes)
                true
            }

            repo.prepareRemoteAdminSession(
                MeshNode(
                    num = remoteNum,
                    id = "!aabbccdd",
                    longName = "Remote Relay",
                    shortName = "RRLY",
                    publicKeyBase64 = destKeyB64
                )
            )
            waitUntil(2_000L) { repo.remoteAdminState.value.sessionReady && !repo.remoteAdminState.value.isFetching }

            val state = repo.remoteAdminState.value
            assertEquals(RemoteAdminAuthMode.PKI_DM, state.authMode)
            assertTrue(state.sessionReady)
            assertEquals("2.7.15", state.firmwareVersion)
            assertEquals(Config.DeviceConfig.Role.ROUTER, state.role)

            val setPacketsBefore = sent.size
            repo.updateRemoteAdminDraft(role = Config.DeviceConfig.Role.CLIENT, hopLimit = 5, txPowerDbm = 27)
            val applied = repo.applyRemoteAdminConfig()
            assertTrue(applied)
            val setAdmin = sent.drop(setPacketsBefore).mapNotNull { bytes ->
                val packet = ToRadio.ADAPTER.decode(bytes).packet ?: return@mapNotNull null
                if (packet.decoded?.portnum != PortNum.ADMIN_APP) return@mapNotNull null
                AdminMessage.ADAPTER.decode(packet.decoded!!.payload)
            }
            assertTrue(setAdmin.any { it.set_config?.device?.role == Config.DeviceConfig.Role.CLIENT })
            assertTrue(setAdmin.filter { it.set_config != null || it.begin_edit_settings == true || it.commit_edit_settings == true }
                .all { it.session_passkey.toByteArray().contentEquals(sessionKey) })
            assertTrue(repo.remoteAdminState.value.errorMessage == null)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun repository_surfacesUnauthorizedAdminKey() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val repo = MeshtasticBleRepository(scope = scope)
            repo.adminReplyTimeoutMs = 800L
            repo.setConnectionStatusForTest(BleConnectionStatus.CONNECTED, myNodeNum = localNum)
            repo.testToRadioSender = { bytes ->
                val packet = ToRadio.ADAPTER.decode(bytes).packet
                if (packet?.decoded?.portnum == PortNum.ADMIN_APP) {
                    repo.processIncomingFromRadioBytesForTest(
                        routingErrorFrame(
                            requestId = packet.id,
                            from = remoteNum.toInt(),
                            error = Routing.Error.ADMIN_PUBLIC_KEY_UNAUTHORIZED
                        )
                    )
                }
                true
            }
            repo.prepareRemoteAdminSession(
                MeshNode(
                    num = remoteNum,
                    id = "!aabbccdd",
                    longName = "Locked Relay",
                    shortName = "LOCK",
                    publicKeyBase64 = destKeyB64
                )
            )
            waitUntil(2_000L) { repo.remoteAdminState.value.errorMessage != null }
            val err = repo.remoteAdminState.value.errorMessage.orEmpty()
            assertTrue(err.contains("admin key is not authorized", ignoreCase = true))
            assertFalse(repo.remoteAdminState.value.sessionReady)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun positionRequestPacket_asksForResponse() {
        val packet = ToRadio.ADAPTER.decode(
            MeshtasticBleParser.buildPositionRequestPacket(remoteNum.toInt(), packetId = 55)
        ).packet!!
        assertEquals(PortNum.POSITION_APP, packet.decoded!!.portnum)
        assertEquals(true, packet.decoded!!.want_response)
        assertTrue(packet.want_ack)
    }

    private fun autoReplyToAdmin(repo: MeshtasticBleRepository, bytes: ByteArray) {
        val packet = ToRadio.ADAPTER.decode(bytes).packet ?: return
        val decoded = packet.decoded ?: return
        if (decoded.portnum != PortNum.ADMIN_APP) return
        val admin = AdminMessage.ADAPTER.decode(decoded.payload)
        val response = when {
            admin.get_device_metadata_request == true -> AdminMessage(
                get_device_metadata_response = DeviceMetadata(firmware_version = "2.7.15", hasPKC = true),
                session_passkey = sessionKey.toByteString()
            )
            admin.get_owner_request == true -> AdminMessage(
                get_owner_response = User(long_name = "Remote Relay", short_name = "RRLY"),
                session_passkey = sessionKey.toByteString()
            )
            admin.get_config_request == AdminMessage.ConfigType.DEVICE_CONFIG -> AdminMessage(
                get_config_response = Config(device = Config.DeviceConfig(role = Config.DeviceConfig.Role.ROUTER)),
                session_passkey = sessionKey.toByteString()
            )
            admin.get_config_request == AdminMessage.ConfigType.LORA_CONFIG -> AdminMessage(
                get_config_response = Config(lora = Config.LoRaConfig(hop_limit = 3, tx_power = 30)),
                session_passkey = sessionKey.toByteString()
            )
            admin.get_config_request != null || admin.get_module_config_request != null -> AdminMessage(
                session_passkey = sessionKey.toByteString()
            )
            else -> null
        }
        if (response != null) {
            repo.processIncomingFromRadioBytesForTest(
                FromRadio.ADAPTER.encode(
                    FromRadio(
                        packet = MeshPacket(
                            from = remoteNum.toInt(),
                            to = localNum.toInt(),
                            decoded = Data(
                                portnum = PortNum.ADMIN_APP,
                                payload = AdminMessage.ADAPTER.encode(response).toByteString(),
                                request_id = packet.id
                            )
                        )
                    )
                )
            )
        } else {
            repo.processIncomingFromRadioBytesForTest(
                routingErrorFrame(packet.id, remoteNum.toInt(), Routing.Error.NONE)
            )
        }
    }

    private fun routingErrorFrame(requestId: Int, from: Int, error: Routing.Error): ByteArray {
        return FromRadio.ADAPTER.encode(
            FromRadio(
                packet = MeshPacket(
                    from = from,
                    to = localNum.toInt(),
                    decoded = Data(
                        portnum = PortNum.ROUTING_APP,
                        payload = Routing.ADAPTER.encode(Routing(error_reason = error)).toByteString(),
                        request_id = requestId
                    )
                )
            )
        )
    }

    private suspend fun waitUntil(timeoutMs: Long, predicate: () -> Boolean) {
        val start = System.currentTimeMillis()
        while (!predicate() && System.currentTimeMillis() - start < timeoutMs) {
            delay(20)
        }
    }
}
