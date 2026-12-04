package us.lemesh.nodedb.data

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

enum class TracerouteOutcome {
    COMPLETE_LOCK,
    PARTIAL,
    TIMEOUT
}

data class TracerouteVibrationSpec(
    val isOneShot: Boolean,
    val timingsMs: LongArray,
    val amplitudes: IntArray,
    val oneShotDurationMs: Long = 0L,
    val oneShotAmplitude: Int = 0
)

/**
 * Outcome-specific tactile vibration feedback for resolved traceroutes.
 * Respects Vibrator availability and amplitude-control capabilities gracefully across Android APIs.
 */
object TracerouteHaptics {

    fun buildSpec(outcome: TracerouteOutcome): TracerouteVibrationSpec = when (outcome) {
        TracerouteOutcome.COMPLETE_LOCK -> TracerouteVibrationSpec(
            isOneShot = false,
            timingsMs = longArrayOf(0L, 45L, 70L, 95L),
            amplitudes = intArrayOf(0, 180, 0, 255)
        )
        TracerouteOutcome.PARTIAL -> TracerouteVibrationSpec(
            isOneShot = true,
            timingsMs = longArrayOf(0L, 75L),
            amplitudes = intArrayOf(0, 200),
            oneShotDurationMs = 75L,
            oneShotAmplitude = 200
        )
        TracerouteOutcome.TIMEOUT -> TracerouteVibrationSpec(
            isOneShot = false,
            timingsMs = longArrayOf(0L, 30L, 50L, 30L),
            amplitudes = intArrayOf(0, 110, 0, 110)
        )
    }

    fun resolveOutcome(record: TracerouteRecordEntity): TracerouteOutcome {
        val decoded = record.toDecodedTraceroute()
        val isCompleteRoundTrip = record.isComplete &&
            (record.hasReturnPath || decoded?.returnHops?.isNotEmpty() == true)
        return when {
            isCompleteRoundTrip -> TracerouteOutcome.COMPLETE_LOCK
            record.isComplete || (decoded?.forwardHops?.size ?: 0) >= 2 -> TracerouteOutcome.PARTIAL
            else -> TracerouteOutcome.TIMEOUT
        }
    }

    fun trigger(context: Context, outcome: TracerouteOutcome): Boolean {
        return runCatching {
            val vibrator = obtainVibrator(context) ?: return false
            if (!vibrator.hasVibrator()) return false
            val spec = buildSpec(outcome)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = if (spec.isOneShot) {
                    val amp = if (vibrator.hasAmplitudeControl()) {
                        spec.oneShotAmplitude
                    } else {
                        VibrationEffect.DEFAULT_AMPLITUDE
                    }
                    VibrationEffect.createOneShot(spec.oneShotDurationMs, amp)
                } else {
                    if (vibrator.hasAmplitudeControl()) {
                        VibrationEffect.createWaveform(spec.timingsMs, spec.amplitudes, -1)
                    } else {
                        VibrationEffect.createWaveform(spec.timingsMs, -1)
                    }
                }
                vibrator.vibrate(effect)
            } else {
                @Suppress("DEPRECATION")
                if (spec.isOneShot) {
                    vibrator.vibrate(spec.oneShotDurationMs)
                } else {
                    vibrator.vibrate(spec.timingsMs, -1)
                }
            }
            true
        }.getOrDefault(false)
    }

    private fun obtainVibrator(context: Context): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }
}
