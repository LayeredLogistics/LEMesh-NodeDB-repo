package us.lemesh.nodedb.feature.topology3d

import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.webkit.WebView
import java.io.File

internal object TopologyVideoRecorder {
    fun recordWebView(webView: WebView, output: File, durationMs: Long = 8_000L, fps: Int = 12): Boolean {
        val width = (webView.width / 2) * 2
        val height = (webView.height / 2) * 2
        if (width < 16 || height < 16) return false
        output.parentFile?.mkdirs()
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar)
            setInteger(MediaFormat.KEY_BIT_RATE, 4_000_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        return try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            val muxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var track = -1
            var muxerStarted = false
            val frameInterval = 1000L / fps
            val frames = (durationMs / frameInterval).toInt().coerceAtLeast(8)
            val info = MediaCodec.BufferInfo()
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            repeat(frames) { index ->
                webView.draw(canvas)
                val yuv = argbToNv12(bitmap)
                val inIndex = codec.dequeueInputBuffer(20_000)
                if (inIndex >= 0) {
                    val input = codec.getInputBuffer(inIndex) ?: return@repeat
                    input.clear()
                    input.put(yuv)
                    val pts = index * frameInterval * 1000L
                    val flags = if (index == frames - 1) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0
                    codec.queueInputBuffer(inIndex, 0, yuv.size, pts, flags)
                }
                drain(codec, muxer, info, trackHolder = { track }, setTrack = { track = it }, started = { muxerStarted }, setStarted = { muxerStarted = it })
                Thread.sleep(frameInterval)
            }
            drain(codec, muxer, info, trackHolder = { track }, setTrack = { track = it }, started = { muxerStarted }, setStarted = { muxerStarted = it }, end = true)
            if (muxerStarted) muxer.stop()
            muxer.release()
            bitmap.recycle()
            output.exists() && output.length() > 0L
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
        }
    }

    private fun drain(
        codec: MediaCodec,
        muxer: MediaMuxer,
        info: MediaCodec.BufferInfo,
        trackHolder: () -> Int,
        setTrack: (Int) -> Unit,
        started: () -> Boolean,
        setStarted: (Boolean) -> Unit,
        end: Boolean = false
    ) {
        var idle = 0
        while (idle < 8) {
            val outIndex = codec.dequeueOutputBuffer(info, if (end) 20_000 else 0)
            when {
                outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> idle += 1
                outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    setTrack(muxer.addTrack(codec.outputFormat))
                    muxer.start()
                    setStarted(true)
                }
                outIndex >= 0 -> {
                    val encoded = codec.getOutputBuffer(outIndex)
                    if (encoded != null && info.size > 0 && started()) {
                        encoded.position(info.offset)
                        encoded.limit(info.offset + info.size)
                        muxer.writeSampleData(trackHolder(), encoded, info)
                    }
                    codec.releaseOutputBuffer(outIndex, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                    idle = 0
                }
            }
        }
    }

    private fun argbToNv12(bitmap: Bitmap): ByteArray {
        val w = bitmap.width
        val h = bitmap.height
        val argb = IntArray(w * h)
        bitmap.getPixels(argb, 0, w, 0, 0, w, h)
        val yuv = ByteArray(w * h * 3 / 2)
        var yIndex = 0
        var uvIndex = w * h
        for (j in 0 until h) {
            for (i in 0 until w) {
                val c = argb[j * w + i]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val y = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                yuv[yIndex++] = y.coerceIn(0, 255).toByte()
                if (j % 2 == 0 && i % 2 == 0) {
                    val u = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                    val v = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                    yuv[uvIndex++] = u.coerceIn(0, 255).toByte()
                    yuv[uvIndex++] = v.coerceIn(0, 255).toByte()
                }
            }
        }
        return yuv
    }
}
