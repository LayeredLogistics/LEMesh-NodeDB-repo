package us.lemesh.nodedb.data

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class UsbSerialRadioTransport(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onFromRadio: (ByteArray) -> Unit
) {
    private val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
    private var connection: UsbDeviceConnection? = null
    private var usbInterface: UsbInterface? = null
    private var inEndpoint: UsbEndpoint? = null
    private var outEndpoint: UsbEndpoint? = null
    private var readerJob: Job? = null
    private var leftover = ByteArray(0)

    fun listCandidateDevices(): List<UsbDevice> =
        usbManager.deviceList.values.filter { device ->
            (0 until device.interfaceCount).any { idx ->
                val iface = device.getInterface(idx)
                iface.interfaceClass == UsbConstants.USB_CLASS_CDC_DATA ||
                    iface.interfaceClass == UsbConstants.USB_CLASS_COMM ||
                    iface.interfaceClass == UsbConstants.USB_CLASS_VENDOR_SPEC
            }
        }

    fun requestPermission(device: UsbDevice) {
        val intent = PendingIntent.getBroadcast(
            context,
            0,
            Intent(ACTION_USB_PERMISSION),
            PendingIntent.FLAG_IMMUTABLE
        )
        usbManager.requestPermission(device, intent)
    }

    fun hasPermission(device: UsbDevice): Boolean = usbManager.hasPermission(device)

    suspend fun connect(device: UsbDevice): Boolean = withContext(Dispatchers.IO) {
        disconnect()
        if (!usbManager.hasPermission(device)) return@withContext false
        val opened = usbManager.openDevice(device) ?: return@withContext false
        val endpoints = findBulkEndpoints(device) ?: run {
            opened.close()
            return@withContext false
        }
        if (!opened.claimInterface(endpoints.iface, true)) {
            opened.close()
            return@withContext false
        }
        connection = opened
        usbInterface = endpoints.iface
        inEndpoint = endpoints.input
        outEndpoint = endpoints.output
        startReader()
        true
    }

    suspend fun writeToRadio(payload: ByteArray): Boolean = withContext(Dispatchers.IO) {
        val conn = connection ?: return@withContext false
        val endpoint = outEndpoint ?: return@withContext false
        val framed = MeshtasticSerialFraming.encode(payload)
        val written = conn.bulkTransfer(endpoint, framed, framed.size, 1500)
        written == framed.size
    }

    fun disconnect() {
        readerJob?.cancel()
        readerJob = null
        usbInterface?.let { connection?.releaseInterface(it) }
        connection?.close()
        connection = null
        usbInterface = null
        inEndpoint = null
        outEndpoint = null
        leftover = ByteArray(0)
    }

    private fun startReader() {
        readerJob = scope.launch(Dispatchers.IO) {
            val buf = ByteArray(512)
            while (isActive) {
                val conn = connection ?: break
                val endpoint = inEndpoint ?: break
                val read = conn.bulkTransfer(endpoint, buf, buf.size, 250)
                if (read > 0) {
                    leftover += buf.copyOf(read)
                    val (frames, rest) = MeshtasticSerialFraming.decodeFrames(leftover)
                    leftover = rest
                    frames.forEach(onFromRadio)
                }
            }
        }
    }

    private data class BulkPair(val iface: UsbInterface, val input: UsbEndpoint, val output: UsbEndpoint)

    private fun findBulkEndpoints(device: UsbDevice): BulkPair? {
        for (i in 0 until device.interfaceCount) {
            val iface = device.getInterface(i)
            var input: UsbEndpoint? = null
            var output: UsbEndpoint? = null
            for (e in 0 until iface.endpointCount) {
                val ep = iface.getEndpoint(e)
                if (ep.type != UsbConstants.USB_ENDPOINT_XFER_BULK) continue
                if (ep.direction == UsbConstants.USB_DIR_IN) input = ep
                if (ep.direction == UsbConstants.USB_DIR_OUT) output = ep
            }
            if (input != null && output != null) return BulkPair(iface, input, output)
        }
        return null
    }

    companion object {
        const val ACTION_USB_PERMISSION = "us.lemesh.nodedb.USB_PERMISSION"
    }
}
