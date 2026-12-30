package us.lemesh.nodedb.feature.topology3d

import android.content.Context
import android.webkit.WebResourceResponse
import us.lemesh.nodedb.data.TerrariumDemRepository
import us.lemesh.nodedb.data.TileCoord
import us.lemesh.nodedb.ui.buildCartoTileUrl
import us.lemesh.nodedb.ui.resolveCartoApiKey
import java.io.ByteArrayInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

internal class TopologyTileProxy(
    private val context: Context
) {
    fun handle(path: String): WebResourceResponse? {
        val clean = path.trimStart('/')
        return when {
            clean.startsWith("tiles/dem/") -> serveDem(clean.removePrefix("tiles/dem/"))
            clean.startsWith("tiles/carto/") -> serveCarto(clean.removePrefix("tiles/carto/"))
            else -> null
        }
    }

    private fun serveDem(spec: String): WebResourceResponse {
        val coord = parseTile(spec) ?: return emptyPng()
        val cached = TerrariumDemRepository.demTileFile(context, coord.zoom, coord.x, coord.y)
        val bytes = when {
            cached.exists() && cached.length() > 0L -> cached.readBytes()
            TerrariumDemRepository.isOfflineOnlyEnabled(context) -> null
            else -> downloadDem(coord)?.also { writeAtomically(cached, it) }
        }
        return if (bytes != null) png(bytes) else emptyPng()
    }

    private fun serveCarto(spec: String): WebResourceResponse {
        val coord = parseTile(spec) ?: return emptyPng()
        val cacheFile = File(File(File(File(context.cacheDir, "topology3d_carto"), coord.zoom.toString()), coord.x.toString()), "${coord.y}.png")
        if (cacheFile.exists() && cacheFile.length() > 0L) {
            return png(cacheFile.readBytes())
        }
        val key = resolveCartoApiKey()
        if (key != null && !TerrariumDemRepository.isOfflineOnlyEnabled(context)) {
            val url = buildCartoTileUrl(
                baseUrl = "https://basemaps.cartocdn.com/rastertiles/dark_all/",
                zoom = coord.zoom,
                x = coord.x,
                y = coord.y,
                apiKey = key
            )
            val bytes = download(url)
            if (bytes != null && !TopologyBasemapRenderer.looksLikeCartoPlaceholder(bytes)) {
                writeAtomically(cacheFile, bytes)
                return png(bytes)
            }
        }
        val dem = serveDemBytes(coord) ?: return emptyPng()
        val painted = TopologyBasemapRenderer.render(dem) ?: return emptyPng()
        writeAtomically(cacheFile, painted)
        return png(painted)
    }

    private fun serveDemBytes(coord: TileCoord): ByteArray? {
        val cached = TerrariumDemRepository.demTileFile(context, coord.zoom, coord.x, coord.y)
        return when {
            cached.exists() && cached.length() > 0L -> cached.readBytes()
            TerrariumDemRepository.isOfflineOnlyEnabled(context) -> null
            else -> downloadDem(coord)?.also { writeAtomically(cached, it) }
        }
    }

    private fun downloadDem(coord: TileCoord): ByteArray? {
        return download("https://s3.amazonaws.com/elevation-tiles-prod/terrarium/${coord.zoom}/${coord.x}/${coord.y}.png")
    }

    private fun download(url: String): ByteArray? {
        return runCatching {
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 8_000
            }
            try {
                if (connection.responseCode !in 200..299) return@runCatching null
                connection.inputStream.use { it.readBytes() }
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    }

    private fun parseTile(spec: String): TileCoord? {
        val parts = spec.removeSuffix(".png").split('/')
        if (parts.size != 3) return null
        val z = parts[0].toIntOrNull() ?: return null
        val x = parts[1].toIntOrNull() ?: return null
        val y = parts[2].toIntOrNull() ?: return null
        if (z !in 0..15) return null
        val max = 1 shl z
        if (x !in 0 until max || y !in 0 until max) return null
        return TileCoord(z, x, y)
    }

    private fun png(bytes: ByteArray) = WebResourceResponse(
        "image/png",
        null,
        ByteArrayInputStream(bytes)
    )

    private fun emptyPng(): WebResourceResponse {
        // 1x1 Terrarium encoding of ~0 m: R=128, G=0, B=0 → 128*256 - 32768 = 0
        val bytes = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
            0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01,
            0x08, 0x02, 0x00, 0x00, 0x00, 0x90.toByte(), 0x77, 0x53,
            0xDE.toByte(), 0x00, 0x00, 0x00, 0x0C, 0x49, 0x44, 0x41,
            0x54, 0x08, 0xD7.toByte(), 0x63, 0xF8.toByte(), 0xCF.toByte(), 0xC0.toByte(), 0x00,
            0x00, 0x00, 0x03, 0x00, 0x01, 0x18, 0xDD.toByte(), 0x8D.toByte(),
            0xB4.toByte(), 0x00, 0x00, 0x00, 0x00, 0x49, 0x45, 0x4E,
            0x44, 0xAE.toByte(), 0x42, 0x60, 0x82.toByte()
        )
        return png(bytes)
    }

    private fun writeAtomically(target: File, bytes: ByteArray) {
        runCatching {
            target.parentFile?.mkdirs()
            val tmp = File(target.parentFile, "${target.name}.tmp")
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(target)) {
                target.writeBytes(bytes)
                tmp.delete()
            }
        }
    }
}
