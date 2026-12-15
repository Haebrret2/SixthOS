package com.sixthos.app.alarm

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import com.sixthos.app.data.Ringtone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

object SoundPlayer {
    private const val SAMPLE_RATE = 44100
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private var alarmJob: Job? = null
    private var previewJob: Job? = null
    private var previewTimeoutJob: Job? = null

    // A preview timeout or leaving the alarms tab must never silence a real alert.
    @Synchronized
    fun startLoop(ringtone: Ringtone) {
        stopPreview()
        alarmJob?.cancel()
        alarmJob = play(ringtone)
    }

    @Synchronized
    fun preview(ringtone: Ringtone, durationMs: Long = 3500L) {
        if (alarmJob?.isActive == true) return
        stopPreview()
        val sample = play(ringtone)
        previewJob = sample
        previewTimeoutJob = scope.launch {
            delay(durationMs)
            sample.cancel()
        }
    }

    @Synchronized
    fun stopPreview() {
        previewTimeoutJob?.cancel()
        previewTimeoutJob = null
        previewJob?.cancel()
        previewJob = null
    }

    @Synchronized
    fun stopAlarm() {
        alarmJob?.cancel()
        alarmJob = null
    }

    private fun play(ringtone: Ringtone) = scope.launch {
        try {
            playStream(this, ringtone)
        } catch (e: RuntimeException) {
            // AudioTrack construction can fail on a device without a usable output.
            Log.w("SixthOS", "Alarm audio unavailable", e)
        }
    }

    private fun playStream(coroScope: CoroutineScope, ringtone: Ringtone) {
        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(8820)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setBufferSizeInBytes(minBuf)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        val chunk = ShortArray(2205)
        var sampleIndex = 0L

        try {
            track.play()
            while (coroScope.isActive) {
                for (i in chunk.indices) {
                    val t = sampleIndex.toDouble() / SAMPLE_RATE.toDouble()
                    val v = sampleAt(ringtone, t).coerceIn(-0.94, 0.94)
                    chunk[i] = (v * 32767.0).toInt().toShort()
                    sampleIndex++
                }
                if (track.write(chunk, 0, chunk.size) <= 0) break
            }
        } finally {
            runCatching { track.pause() }
            runCatching { track.flush() }
            runCatching { track.stop() }
            runCatching { track.release() }
        }
    }

    private fun sampleAt(ringtone: Ringtone, t: Double): Double {
        val twoPi = 2.0 * PI
        return when (ringtone) {
            Ringtone.TASK_STRIKE -> {
                // Punchy, unmistakable triple-pulse alarm bell for 10-second task alerts
                val cycle = t % 1.0
                val pulse = when {
                    cycle < 0.18 -> 1.0
                    cycle in 0.24..0.42 -> 1.0
                    cycle in 0.48..0.72 -> 1.0
                    else -> 0.0
                }
                val freq = if (cycle in 0.48..0.72) 1174.66 else 880.0
                val wave = 0.60 * sin(twoPi * freq * t) +
                    0.28 * sin(twoPi * freq * 1.5 * t) +
                    0.12 * sin(twoPi * freq * 2.0 * t)
                0.92 * pulse * wave
            }
            Ringtone.DAWN_RADAR -> {
                val ramp = (0.72 + (t / 3.0).coerceAtMost(0.24)).coerceIn(0.0, 0.96)
                val cycle = t % 1.1
                val pulse = if (cycle < 0.26 || (cycle in 0.34..0.60)) 1.0 else 0.0
                val env = (1.0 - abs((cycle % 0.34) - 0.13) * 3.5).coerceIn(0.2, 1.0)
                ramp * pulse * env * (0.68 * sin(twoPi * 880.0 * t) + 0.32 * sin(twoPi * 1320.0 * t))
            }
            Ringtone.NAP_SIREN -> {
                val cycle = t % 0.75
                val freq = if (cycle < 0.375) 784.0 else 1046.5
                val wave = 0.65 * sin(twoPi * freq * t) + 0.30 * sin(twoPi * freq * 2.0 * t)
                val gate = if ((t % 1.5) < 1.15) 1.0 else 0.0
                0.92 * gate * wave
            }
            Ringtone.FOCUS_BELL -> {
                val cycle = t % 1.6
                val env = exp(-cycle * 2.0)
                val tone = 0.55 * sin(twoPi * 659.25 * t) +
                    0.30 * sin(twoPi * 987.77 * t) +
                    0.15 * sin(twoPi * 1318.5 * t)
                0.90 * env * tone
            }
            Ringtone.WORKOUT_PULSE -> {
                val beat = t % 0.45
                val env = if (beat < 0.18) exp(-beat * 10.0) else 0.0
                val freq = 180.0 + 440.0 * exp(-beat * 14.0)
                0.90 * env * sin(twoPi * freq * t)
            }
        }
    }
}
