package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.*
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextPrefs
import java.util.Locale

/** Distilled local Chinese TTS engine (zero telemetry / zero network coupling). */
object YumaoVoiceSpeaker {
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var tts: TextToSpeech? = null
    @Volatile private var ready = false
    @Volatile private var initializing = false
    @Volatile private var pendingText = ""
    @Volatile private var appRef: Context? = null
    private var focusReq: AudioFocusRequest? = null

    fun isHeadsetConnected(context: Context): Boolean = runCatching {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET || it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                it.type == AudioDeviceInfo.TYPE_BLE_HEADSET || it.type == AudioDeviceInfo.TYPE_USB_HEADSET
        }
    }.getOrDefault(false)

    private fun canSpeakNow(ctx: Context, forceSpeaker: Boolean): Boolean {
        val am = runCatching { ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }.getOrNull()
        if (am?.mode == AudioManager.MODE_IN_CALL) return false
        if (LiveHardwareSensor.lastSnapshot.liveOnline) return false
        val headset = isHeadsetConnected(ctx)
        if (!headset && am?.ringerMode == AudioManager.RINGER_MODE_SILENT && !forceSpeaker) return false
        return headset || forceSpeaker || NextPrefs.voiceSpeakerEnabled(ctx)
    }

    fun speakGuided(context: Context, text: String, forceSpeaker: Boolean = true) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val app = context.applicationContext ?: context
        if (!canSpeakNow(app, forceSpeaker)) return
        enqueue(app, clean)
    }

    fun speakShort(context: Context, text: String) {
        val clean = text.trim().take(20)
        if (clean.isEmpty()) return
        val app = context.applicationContext ?: context
        if (!canSpeakNow(app, forceSpeaker = false)) return
        enqueue(app, clean)
    }

    fun stop() {
        main.post { pendingText = ""; runCatching { tts?.stop() }; abandonFocus() }
    }

    private fun requestDuckFocus(app: Context) {
        runCatching {
            val am = app.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            val req = focusReq ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setOnAudioFocusChangeListener {}
                .build().also { focusReq = it }
            am.requestAudioFocus(req)
        }
    }

    private fun abandonFocus() {
        runCatching {
            val req = focusReq ?: return
            val am = appRef?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            am.abandonAudioFocusRequest(req)
        }
    }

    private fun enqueue(app: Context, text: String) {
        appRef = app
        main.post {
            val engine = tts
            if (engine != null && ready) {
                speakNow(app, engine, text)
            } else {
                pendingText = text
                if (!initializing && engine == null) initTts(app)
            }
        }
    }

    private fun initTts(app: Context) {
        initializing = true
        runCatching {
            tts = TextToSpeech(app) { status ->
                main.post {
                    initializing = false
                    ready = status == TextToSpeech.SUCCESS
                    if (ready) {
                        val e = tts
                        runCatching { e?.language = Locale.SIMPLIFIED_CHINESE }
                        runCatching { e?.setSpeechRate(0.90f) }
                        runCatching { e?.setPitch(0.98f) }
                        runCatching {
                            e?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                                override fun onStart(utteranceId: String?) = Unit
                                override fun onDone(utteranceId: String?) { if (utteranceId?.endsWith("_pad") != true) main.post { abandonFocus() } }
                                @Deprecated("Deprecated in Java")
                                override fun onError(utteranceId: String?) { main.post { abandonFocus() } }
                                override fun onError(utteranceId: String?, errorCode: Int) { main.post { abandonFocus() } }
                            })
                        }
                        val p = pendingText; pendingText = ""
                        if (e != null && p.isNotEmpty()) speakNow(app, e, p)
                    }
                }
            }
        }.onFailure { initializing = false; ready = false }
    }

    private fun speakNow(app: Context, engine: TextToSpeech, text: String) {
        runCatching {
            requestDuckFocus(app)
            val id = "ym_${System.currentTimeMillis()}"
            engine.playSilentUtterance(180L, TextToSpeech.QUEUE_FLUSH, "${id}_pad")
            engine.speak(text, TextToSpeech.QUEUE_ADD, Bundle(), id)
        }
    }
}
