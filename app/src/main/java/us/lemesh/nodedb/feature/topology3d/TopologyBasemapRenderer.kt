package us.lemesh.nodedb.feature.topology3d

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min

/**
 * Builds a lake-night raster tile from Terrarium DEM so the 3D view still shows
 * land, hillshade, and water when CARTO tiles are unavailable.
 */
internal object TopologyBasemapRenderer {
    fun render(terrariumPng: ByteArray): ByteArray? {
        val src = BitmapFactory.decodeByteArray(terrariumPng, 0, terrariumPng.size) ?: return null
        val w = src.width
        val h = src.height
        val elev = FloatArray(w * h)
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            elev[i] = (r * 256 + g + b / 256f) - 32768f
        }
        val out = IntArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val i = y * w + x
                val e = elev[i]
                val water = e in 150f..176.4f
                if (water) {
                    val depth = ((176.4f - e) / 20f).coerceIn(0f, 1f)
                    val r = (8 + 10 * (1 - depth)).toInt()
                    val g = (28 + 22 * (1 - depth)).toInt()
                    val b = (42 + 28 * (1 - depth)).toInt()
                    out[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                } else {
                    val l = elev[y * w + max(0, x - 1)]
                    val rgt = elev[y * w + min(w - 1, x + 1)]
                    val u = elev[max(0, y - 1) * w + x]
                    val d = elev[min(h - 1, y + 1) * w + x]
                    val dx = (rgt - l) * 0.045f
                    val dy = (d - u) * 0.045f
                    val shade = (0.62f + dx * 0.55f - dy * 0.35f).coerceIn(0.28f, 1.15f)
                    val t = ((e - 176f) / 280f).coerceIn(0f, 1f)
                    val baseR = 18 + (28 * t)
                    val baseG = 36 + (34 * t)
                    val baseB = 48 + (30 * t)
                    val r = (baseR * shade).toInt().coerceIn(0, 255)
                    val g = (baseG * shade).toInt().coerceIn(0, 255)
                    val b = (baseB * shade).toInt().coerceIn(0, 255)
                    out[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
        }
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.setPixels(out, 0, w, 0, 0, w, h)
        val bytes = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 92, bytes)
        src.recycle()
        bmp.recycle()
        return bytes.toByteArray()
    }

    fun looksLikeCartoPlaceholder(bytes: ByteArray): Boolean {
        return bytes.size in 1..4500
    }
}
