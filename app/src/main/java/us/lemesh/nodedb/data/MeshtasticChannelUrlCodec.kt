package us.lemesh.nodedb.data

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import okio.ByteString.Companion.toByteString
import org.meshtastic.proto.Channel
import org.meshtastic.proto.ChannelSet
import org.meshtastic.proto.ChannelSettings
import org.meshtastic.proto.Config
import java.util.Base64

data class DecodedChannelSetUrl(
    val canonicalUrl: String,
    val channels: List<RadioChannelProfileItem>,
    val loraConfig: Config.LoRaConfig?
)

/**
 * Bidirectional codec for Meshtastic `https://meshtastic.org/e/#...` and `meshtastic://...`
 * ChannelSet URLs and ZXing QR bitmaps / camera YUV frames.
 */
object MeshtasticChannelUrlCodec {
    private const val WEB_SHARE_PREFIX = "https://meshtastic.org/e/#"

    fun extractPayloadSegment(rawInput: String): String? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null
        val fragment = when {
            trimmed.contains("#") -> trimmed.substringAfter("#")
            trimmed.startsWith("meshtastic://", ignoreCase = true) -> {
                val afterScheme = trimmed.substringAfter("://")
                afterScheme.substringAfter("e/", afterScheme).trimStart('/')
            }
            trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true) -> {
                val afterHost = trimmed.substringAfter("/e/", "")
                afterHost.ifBlank { return null }
            }
            else -> trimmed
        }.trim().substringBefore("?").substringBefore("&")
        return fragment.takeIf { it.isNotEmpty() }
    }

    fun encodeUrl(
        channels: List<RadioChannelProfileItem>,
        loraConfig: Config.LoRaConfig? = null,
        useCustomScheme: Boolean = false
    ): String {
        val settingsList = channels
            .filter { !it.role.equals("DISABLED", ignoreCase = true) || it.index == 0 }
            .sortedBy { it.index }
            .map { item ->
                val pskBytes = runCatching {
                    if (item.pskBase64.isBlank()) ByteArray(0)
                    else Base64.getDecoder().decode(item.pskBase64)
                }.getOrDefault(ByteArray(0))
                ChannelSettings(
                    channel_num = item.index,
                    psk = pskBytes.toByteString(),
                    name = item.name,
                    uplink_enabled = item.uplinkEnabled,
                    downlink_enabled = item.downlinkEnabled
                )
            }
        val channelSet = ChannelSet(
            settings = settingsList,
            lora_config = loraConfig
        )
        val protoBytes = ChannelSet.ADAPTER.encode(channelSet)
        val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(protoBytes)
        return if (useCustomScheme) {
            "meshtastic://e/#$encoded"
        } else {
            "$WEB_SHARE_PREFIX$encoded"
        }
    }

    fun decodeUrl(rawUrl: String): Result<DecodedChannelSetUrl> = runCatching {
        val payloadB64 = extractPayloadSegment(rawUrl)
            ?: throw IllegalArgumentException("Unrecognized Meshtastic Channel URL")
        val normalized = payloadB64
            .replace('-', '+')
            .replace('_', '/')
            .let { s ->
                val mod = s.length % 4
                if (mod == 0) s else s + "=".repeat(4 - mod)
            }
        val bytes = Base64.getDecoder().decode(normalized)
        val channelSet = ChannelSet.ADAPTER.decode(bytes)
        val items = channelSet.settings.mapIndexed { idx, setting ->
            val pskB64 = Base64.getEncoder().encodeToString(setting.psk.toByteArray())
            val role = if (idx == 0) Channel.Role.PRIMARY.name else Channel.Role.SECONDARY.name
            RadioChannelProfileItem(
                index = idx,
                name = setting.name,
                role = role,
                pskBase64 = pskB64,
                uplinkEnabled = setting.uplink_enabled,
                downlinkEnabled = setting.downlink_enabled
            )
        }
        val canonical = encodeUrl(items, channelSet.lora_config, useCustomScheme = false)
        DecodedChannelSetUrl(
            canonicalUrl = canonical,
            channels = items,
            loraConfig = channelSet.lora_config
        )
    }

    fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap {
        val hints = mapOf(EncodeHintType.MARGIN to 1)
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val pixels = IntArray(sizePx * sizePx)
        for (y in 0 until sizePx) {
            val offset = y * sizePx
            for (x in 0 until sizePx) {
                pixels[offset + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
            }
        }
        return Bitmap.createBitmap(pixels, sizePx, sizePx, Bitmap.Config.ARGB_8888)
    }

    fun decodeQrBitmap(bitmap: Bitmap): Result<String> = runCatching {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val source: LuminanceSource = RGBLuminanceSource(w, h, pixels)
        decodeQrFromSource(source)
    }

    fun decodeQrYuvPlane(
        yPlane: ByteArray,
        width: Int,
        height: Int
    ): Result<String> = runCatching {
        val source = PlanarYUVLuminanceSource(
            yPlane,
            width,
            height,
            0,
            0,
            width,
            height,
            false
        )
        decodeQrFromSource(source)
    }

    private fun decodeQrFromSource(source: LuminanceSource): String {
        val binary = BinaryBitmap(HybridBinarizer(source))
        val hints = mapOf(DecodeHintType.TRY_HARDER to true)
        return QRCodeReader().decode(binary, hints).text
    }
}
