package us.lemesh.nodedb.network

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import us.lemesh.nodedb.data.MqttV311WireCodec
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLSocket

data class LemMqttIncoming(
    val topic: String,
    val payload: ByteArray
)

class LemMqttException(message: String) : Exception(message)

/**
 * MQTT 3.1.1 session over TLS 8883 or WSS 8084 /mqtt.
 * Never opens a plaintext port. Subscribe list is ACL-safe (msh root only).
 */
class LemMqttSession(
    private val context: Context,
    private val host: String,
    private val transport: LemMqttTransportKind,
    private val username: String,
    private val password: String
) {
    private var socket: Socket? = null
    private var output: OutputStream? = null
    private var input: DataInputStream? = null
    private var webSocket: WebSocket? = null
    private var okHttp: OkHttpClient? = null
    private val wssIncoming = LinkedBlockingQueue<ByteArray>()
    private val wssBuffer = ByteArrayOutputStream()
    private val pendingPublishes = ArrayDeque<LemMqttIncoming>()
    @Volatile private var closed = false
    private var nextPacketId = 1

    suspend fun connectAndSubscribe(topicRoot: String): Unit = withContext(Dispatchers.IO) {
        closed = false
        when (transport) {
            LemMqttTransportKind.TLS_8883 -> openTls()
            LemMqttTransportKind.WSS_8084 -> openWss()
        }
        val clientId = "mh_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        writePacket(
            MqttV311WireCodec.encodeConnectPacket(
                clientId = clientId,
                username = username,
                password = password,
                keepAliveSeconds = 45
            )
        )
        val (ackHeader, ackBody) = readPacket(12_000)
        if (!MqttV311WireCodec.isConnAckAccepted(ackHeader, ackBody)) {
            throw LemMqttException(LemMqttStatusMessages.connAck(MqttV311WireCodec.connAckReturnCode(ackBody)))
        }
        val filters = LemMqttAcl.subscribeFilters(topicRoot)
        filters.forEach { filter ->
            if (LemMqttAcl.isForbiddenSubscribe(filter)) {
                throw LemMqttException("Refusing to subscribe to $filter")
            }
            val packetId = nextId()
            writePacket(MqttV311WireCodec.encodeSubscribePacket(packetId, filter).let { qos1Subscribe(it, packetId, filter) })
            waitForSubAck(packetId, filter)
        }
    }

    suspend fun publish(topic: String, payload: ByteArray, qos: Int = 1, retained: Boolean = false): Unit =
        withContext(Dispatchers.IO) {
            LemMqttAcl.assertPublishAllowed(topic, username)
            val packetId = if (qos > 0) nextId() else 0
            writePacket(
                MqttV311WireCodec.encodePublishPacket(
                    topic = topic,
                    payload = payload,
                    qos = qos,
                    packetId = packetId,
                    retained = retained
                )
            )
            if (qos > 0) {
                waitForPubAck(packetId, topic)
            }
        }

    suspend fun ping() = withContext(Dispatchers.IO) {
        writePacket(MqttV311WireCodec.encodePingReqPacket())
    }

    suspend fun readIncoming(timeoutMs: Int = 1_000): LemMqttIncoming? = withContext(Dispatchers.IO) {
        pendingPublishes.removeFirstOrNull()?.let { return@withContext it }
        val packet = try {
            readPacket(timeoutMs)
        } catch (_: java.net.SocketTimeoutException) {
            return@withContext null
        } catch (_: java.io.InterruptedIOException) {
            return@withContext null
        }
        val (header, body) = packet
        when {
            MqttV311WireCodec.isPublish(header) -> {
                val decoded = MqttV311WireCodec.decodePublishBody(header and 0x0F, body) ?: return@withContext null
                val qos = (header ushr 1) and 0x03
                if (qos > 0) {
                    val packetId = publishPacketId(body)
                    if (packetId != null) writePacket(MqttV311WireCodec.encodePubAckPacket(packetId))
                }
                LemMqttIncoming(decoded.topic, decoded.payload)
            }
            MqttV311WireCodec.isPingResp(header) -> null
            MqttV311WireCodec.isPubAck(header) -> null
            else -> null
        }
    }

    fun close() {
        closed = true
        runCatching { writePacket(MqttV311WireCodec.encodeDisconnectPacket()) }
        runCatching { socket?.close() }
        runCatching { webSocket?.close(1000, "bye") }
        runCatching { okHttp?.dispatcher?.executorService?.shutdown() }
        socket = null
        webSocket = null
        output = null
        input = null
    }

    private fun openTls() {
        val ssl = LemTls.sslSocketFactory(context).createSocket() as SSLSocket
        ssl.soTimeout = 8_000
        ssl.connect(InetSocketAddress(host, LemNetworkDefaults.MQTT_TLS_PORT), 8_000)
        ssl.startHandshake()
        val hv = HttpsURLConnection.getDefaultHostnameVerifier()
        if (!hv.verify(host, ssl.session)) {
            ssl.close()
            throw LemMqttException("TLS hostname verification failed for $host")
        }
        socket = ssl
        output = ssl.getOutputStream()
        input = DataInputStream(BufferedInputStream(ssl.getInputStream()))
        ssl.soTimeout = 1_000
    }

    private fun openWss() {
        val trust = LemTls.trustManager(context)
        val client = OkHttpClient.Builder()
            .sslSocketFactory(LemTls.sslSocketFactory(context), trust)
            .pingInterval(20, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .build()
        okHttp = client
        val url = "wss://$host:${LemNetworkDefaults.MQTT_WSS_PORT}${LemNetworkDefaults.MQTT_WSS_PATH}"
        val request = Request.Builder()
            .url(url)
            .header("Sec-WebSocket-Protocol", "mqtt")
            .build()
        val opened = LinkedBlockingQueue<Boolean>()
        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                opened.offer(true)
            }
            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                wssIncoming.offer(bytes.toByteArray())
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                opened.offer(false)
                closed = true
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                closed = true
            }
        })
        val ok = opened.poll(10, TimeUnit.SECONDS) == true
        if (!ok) throw LemMqttException("WSS connection to $url failed")
    }

    private fun writePacket(bytes: ByteArray) {
        if (closed) throw LemMqttException("MQTT session closed")
        val ws = webSocket
        if (ws != null) {
            if (!ws.send(bytes.toByteString())) throw LemMqttException("WSS send failed")
            return
        }
        val out = output ?: throw LemMqttException("MQTT socket not open")
        out.write(bytes)
        out.flush()
    }

    private fun readPacket(timeoutMs: Int): Pair<Int, ByteArray> {
        val ws = webSocket
        if (ws != null) {
            val deadline = System.currentTimeMillis() + timeoutMs
            while (System.currentTimeMillis() < deadline) {
                val chunk = wssIncoming.poll(50, TimeUnit.MILLISECONDS)
                if (chunk != null) wssBuffer.write(chunk)
                val parsed = tryParseBufferedPacket()
                if (parsed != null) return parsed
            }
            throw java.net.SocketTimeoutException("WSS read timeout")
        }
        val stream = input ?: throw LemMqttException("MQTT socket not open")
        socket?.soTimeout = timeoutMs
        return MqttV311WireCodec.readNextPacket(stream)
    }

    private fun tryParseBufferedPacket(): Pair<Int, ByteArray>? {
        val data = wssBuffer.toByteArray()
        if (data.size < 2) return null
        return try {
            val din = DataInputStream(ByteArrayInputStream(data))
            val packet = MqttV311WireCodec.readNextPacket(din)
            val consumed = data.size - din.available()
            wssBuffer.reset()
            if (consumed < data.size) wssBuffer.write(data, consumed, data.size - consumed)
            packet
        } catch (_: Exception) {
            null
        }
    }

    private fun waitForSubAck(packetId: Int, filter: String) {
        val deadline = System.currentTimeMillis() + 8_000
        while (System.currentTimeMillis() < deadline) {
            val (header, body) = try {
                readPacket(1_000)
            } catch (_: java.net.SocketTimeoutException) {
                continue
            }
            if (MqttV311WireCodec.isSubAck(header)) {
                val decoded = MqttV311WireCodec.decodeSubAck(body)
                    ?: throw LemMqttException(LemMqttStatusMessages.subAckFailure(filter))
                if (decoded.first == packetId) {
                    if (MqttV311WireCodec.isSubAckFailure(decoded.second)) {
                        throw LemMqttException(LemMqttStatusMessages.subAckFailure(filter, decoded.second))
                    }
                    return
                }
            }
        }
        throw LemMqttException(LemMqttStatusMessages.subAckFailure(filter))
    }

    private fun waitForPubAck(packetId: Int, topic: String) {
        val deadline = System.currentTimeMillis() + 8_000
        while (System.currentTimeMillis() < deadline) {
            val packet = try {
                readPacket(1_000)
            } catch (_: java.net.SocketTimeoutException) {
                continue
            } catch (e: Exception) {
                throw LemMqttException(LemMqttStatusMessages.disconnectedAfterPublish(topic))
            }
            val (header, body) = packet
            if (MqttV311WireCodec.isPubAck(header)) {
                val ackId = MqttV311WireCodec.decodePubAckPacketId(body)
                if (ackId == packetId) return
            }
            if (MqttV311WireCodec.isPublish(header)) {
                val decoded = MqttV311WireCodec.decodePublishBody(header and 0x0F, body)
                if (decoded != null) {
                    pendingPublishes.addLast(LemMqttIncoming(decoded.topic, decoded.payload))
                    val qos = (header ushr 1) and 0x03
                    if (qos > 0) {
                        publishPacketId(body)?.let { writePacket(MqttV311WireCodec.encodePubAckPacket(it)) }
                    }
                }
            }
        }
        throw LemMqttException(LemMqttStatusMessages.pubAckTimeout(topic))
    }

    private fun qos1Subscribe(original: ByteArray, packetId: Int, filter: String): ByteArray {
        // Existing codec subscribes at QoS 0. Rebuild at QoS 1 so SUBACK still applies.
        val body = ByteArrayOutputStream()
        body.write((packetId ushr 8) and 0xFF)
        body.write(packetId and 0xFF)
        val bytes = filter.toByteArray(Charsets.UTF_8)
        body.write((bytes.size ushr 8) and 0xFF)
        body.write(bytes.size and 0xFF)
        body.write(bytes)
        body.write(0x01)
        return MqttV311WireCodec.framePacket(0x82, body.toByteArray())
    }

    private fun publishPacketId(body: ByteArray): Int? {
        if (body.size < 2) return null
        val topicLen = ((body[0].toInt() and 0xFF) shl 8) or (body[1].toInt() and 0xFF)
        val offset = 2 + topicLen
        if (offset + 2 > body.size) return null
        return ((body[offset].toInt() and 0xFF) shl 8) or (body[offset + 1].toInt() and 0xFF)
    }

    private fun nextId(): Int {
        val id = nextPacketId
        nextPacketId = if (nextPacketId >= 0xFFFF) 1 else nextPacketId + 1
        return id
    }
}

@Suppress("unused")
private fun unusedInput(stream: InputStream) = stream
