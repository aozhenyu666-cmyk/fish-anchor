package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.Context
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import java.util.Locale

/**
 * Zero-dependency offline Android TextToSpeech coach for active opening verdicts and lock-in transitions.
 * Respects silent ringer mode and user TTS toggle safely without crashing if TTS engine is absent.
 */
object YumaoVoiceSpeaker {
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var tts: TextToSpeech? = null
    @Volatile private var ready = false
    @Volatile private var initializing = false
    @Volatile private var pendingUtterance = ""

    fun speak(
        context: Context,
        text: String,
        forceEvenIfQuiet: Boolean = false,
    ) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val app = context.applicationContext ?: context
        if (!forceEvenIfQuiet && !YumaoPrefs.voiceBroadcastEnabled(app)) return
        if (!forceEvenIfQuiet && isDeviceSilent(app)) return

        main.post {
            val engine = tts
            if (engine != null && ready) {
                speakNow(engine, clean)
                return@post
            }
            pendingUtterance = clean
            if (!initializing && engine == null) {
                initializing = true
                runCatching {
                    tts = TextToSpeech(app) { status ->
                        main.post {
                            initializing = false
                            val created = tts
                            if (status == TextToSpeech.SUCCESS && created != null) {
                                configureLanguage(created)
                                created.setSpeechRate(1.04f)
                                ready = true
                                val pending = pendingUtterance
                                pendingUtterance = ""
                                if (pending.isNotBlank()) {
                                    speakNow(created, pending)
                                }
                            } else {
                                ready = false
                            }
                        }
                    }
                }.onFailure {
                    initializing = false
                    ready = false
                }
            }
        }
    }

    fun stop() {
        main.post {
            pendingUtterance = ""
            runCatching { tts?.stop() }
        }
    }

    private fun isDeviceSilent(app: Context): Boolean {
        val am = app.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        return am.ringerMode == AudioManager.RINGER_MODE_SILENT
    }

    private fun configureLanguage(engine: TextToSpeech) {
        val locales = listOf(Locale.SIMPLIFIED_CHINESE, Locale.CHINA, Locale.getDefault())
        for (loc in locales) {
            val res = runCatching { engine.setLanguage(loc) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
            if (res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED) {
                return
            }
        }
    }

    private fun speakNow(engine: TextToSpeech, text: String) {
        runCatching {
            val params = Bundle().apply {
                putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC)
            }
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, "yumao_${System.currentTimeMillis()}")
        }
    }
}
