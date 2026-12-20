package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Offline synthesized Tibetan singing-bowl cues + gentle breathing haptic waveforms.
 * Inspired by open-source Android timers (`Breathly`, `Bodhi Timer`, `Still`).
 * Zero MP3 asset bloat; plays cleanly on a dedicated daemon thread.
 */
object MeditationCuePlayer {
    private const val SAMPLE_RATE = 22_050
    private val audioExec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "YumaoMeditateAudio").apply { isDaemon = true }
    }
    @Volatile private var currentTrack: AudioTrack? = null

    fun playCue(context: Context, kind: String, soundOn: Boolean, hapticOn: Boolean) {
        val app = context.applicationContext ?: context
        if (hapticOn) triggerHaptic(app, kind)
        if (!soundOn) return
        val (freq, durMs, gain) = when (kind) {
            "start" -> Triple(256.0, 1250, 0.30)
            "finish" -> Triple(288.0, 1500, 0.34)
            "inhale" -> Triple(396.0, 520, 0.22)
            "hold" -> Triple(440.0, 260, 0.14)
            "exhale" -> Triple(330.0, 680, 0.22)
            else -> Triple(330.0, 320, 0.16)
        }
        audioExec.execute { playBowlTone(freq, durMs, gain) }
    }

    fun stopAll() {
        runCatching {
            currentTrack?.pause()
            currentTrack?.flush()
            currentTrack?.release()
        }
        currentTrack = null
    }

    private fun triggerHaptic(context: Context, kind: String) {
        runCatching {
            val vib = if (Build.VERSION.SDK_INT >= 31) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return
            if (!vib.hasVibrator()) return
            val effect = when (kind) {
                "start", "finish" -> VibrationEffect.createWaveform(longArrayOf(0, 45, 90, 65), intArrayOf(0, 130, 0, 165), -1)
                "inhale" -> VibrationEffect.createWaveform(longArrayOf(0, 30, 40, 45), intArrayOf(0, 75, 0, 125), -1)
                "exhale" -> VibrationEffect.createWaveform(longArrayOf(0, 50, 45, 35), intArrayOf(0, 115, 0, 65), -1)
                "hold" -> VibrationEffect.createOneShot(24L, 70)
                else -> VibrationEffect.createOneShot(20L, 90)
            }
            vib.vibrate(effect)
        }
    }

    private fun playBowlTone(baseFreq: Double, durationMs: Int, peakGain: Double) {
        runCatching {
            stopAll()
            val numSamples = (SAMPLE_RATE * durationMs / 1000.0).toInt().coerceAtLeast(512)
            val pcm = ShortArray(numSamples)
            val attackSamples = (SAMPLE_RATE * 0.025).toInt().coerceAtLeast(1)
            for (i in 0 until numSamples) {
                val t = i.toDouble() / SAMPLE_RATE
                val env = if (i < attackSamples) i.toDouble() / attackSamples else exp(-3.4 * (i - attackSamples) / numSamples)
                val w = 2.0 * PI * baseFreq * t
                val sample = 0.68 * sin(w) + 0.22 * sin(w * 2.756) + 0.10 * sin(w * 5.404)
                pcm[i] = (sample * env * peakGain * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
            val track = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(SAMPLE_RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(pcm.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(pcm, 0, pcm.size)
            currentTrack = track
            track.play()
        }
    }
}
