package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.app.KeyguardManager
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AcousticCueKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AcousticGateInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AcousticLiveBridgeEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AcousticVerdict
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
    @Volatile private var pendingAcousticWake = false
    @Volatile private var pendingSegments: List<String> = emptyList()
    @Volatile var lastOwnTtsWallMs: Long = 0L
        private set

    fun isHeadsetConnected(context: Context): Boolean = runCatching {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
        }
    }.getOrDefault(false)

    @Suppress("DEPRECATION")
    fun triggerAlertFeedback(
        context: Context,
        patternMs: LongArray = longArrayOf(0L, 180L, 80L, 180L),
        toneLevel: Int = 1,
    ) {
        val app = context.applicationContext ?: context
        runCatching {
            val vib = if (Build.VERSION.SDK_INT >= 31) {
                (app.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                app.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vib != null && vib.hasVibrator()) {
                vib.vibrate(VibrationEffect.createWaveform(patternMs, -1))
            }
        }
        runCatching {
            val am = app.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            val inCall = am?.mode == AudioManager.MODE_IN_CALL
            val musicZero = (am?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 1) <= 0
            if (!inCall && (!musicZero || toneLevel >= 3)) {
                val stream = if (toneLevel >= 3) AudioManager.STREAM_ALARM else AudioManager.STREAM_MUSIC
                val vol = when {
                    toneLevel >= 3 -> 85
                    toneLevel == 2 -> 68
                    else -> 52
                }
                val toneType = when {
                    toneLevel >= 3 -> ToneGenerator.TONE_CDMA_ABBR_ALERT
                    toneLevel == 2 -> ToneGenerator.TONE_PROP_BEEP2
                    else -> ToneGenerator.TONE_PROP_BEEP
                }
                val tg = ToneGenerator(stream, vol)
                tg.startTone(toneType, if (toneLevel >= 3) 420 else 240)
                main.postDelayed({ runCatching { tg.release() } }, 650L)
            }
        }
    }

    /**
     * Private headset / strict-mode voice coach: speaks directly through headset or speaker without
     * blocking on `headsetConnected`, ideal for evening audio review, pouring tea, or stall alerts.
     */
    fun speakPrivateHeadsetCoach(
        context: Context,
        text: String,
        forceSpeakerIfStrict: Boolean = false,
    ): Boolean {
        val clean = text.trim()
        if (clean.isEmpty()) return false
        val app = context.applicationContext ?: context
        val headset = isHeadsetConnected(app)
        if (!headset && !forceSpeakerIfStrict) return false
        if (!YumaoPrefs.headsetPrivateCoachEnabled(app) && !forceSpeakerIfStrict) return false
        val pm = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (pm?.isInteractive == false && !headset) return false
        speak(app, clean, forceEvenIfQuiet = true, isAcousticWake = false)
        return true
    }

    fun speakBriefingSegments(
        context: Context,
        segments: List<String>,
    ) {
        val cleanList = segments.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleanList.isEmpty()) return
        val app = context.applicationContext ?: context
        main.post {
            val engine = tts
            if (engine != null && ready) {
                enqueueSegments(engine, cleanList)
                return@post
            }
            pendingSegments = cleanList
            if (!initializing && engine == null) {
                initTtsInternal(app)
            }
        }
    }

    fun speak(
        context: Context,
        text: String,
        forceEvenIfQuiet: Boolean = false,
        isAcousticWake: Boolean = false,
    ) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val app = context.applicationContext ?: context
        val pm = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val km = app.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (pm?.isInteractive == false || km?.isKeyguardLocked == true) return
        if (!forceEvenIfQuiet && !YumaoPrefs.voiceBroadcastEnabled(app)) return
        if (!forceEvenIfQuiet && isDeviceSilent(app)) return

        main.post {
            val engine = tts
            if (engine != null && ready) {
                speakNow(engine, clean, isAcousticWake)
                return@post
            }
            pendingUtterance = clean
            pendingAcousticWake = isAcousticWake
            if (!initializing && engine == null) {
                initTtsInternal(app)
            }
        }
    }

    private fun initTtsInternal(app: Context) {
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
                        val wake = pendingAcousticWake
                        val segs = pendingSegments
                        pendingUtterance = ""
                        pendingAcousticWake = false
                        pendingSegments = emptyList()
                        if (segs.isNotEmpty()) {
                            enqueueSegments(created, segs)
                        } else if (pending.isNotBlank()) {
                            speakNow(created, pending, wake)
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

    private fun enqueueSegments(engine: TextToSpeech, segments: List<String>) {
        runCatching {
            val params = Bundle().apply {
                putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC)
            }
            lastOwnTtsWallMs = System.currentTimeMillis()
            engine.setSpeechRate(0.98f)
            var first = true
            var seq = System.currentTimeMillis()
            for (seg in segments) {
                seq += 1L
                val queueMode = if (first) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
                first = false
                if (seg == "__PAUSE_4500__") {
                    engine.playSilentUtterance(4_500L, queueMode, "yumao_pause_$seq")
                } else {
                    engine.speak(seg, queueMode, params, "yumao_seg_$seq")
                }
            }
        }
    }

    fun speakAcousticToGeminiLive(
        context: Context,
        kind: AcousticCueKind,
        focusAnchor: String = "",
        extraDetail: String = "",
    ): AcousticVerdict {
        val app = context.applicationContext ?: context
        val now = System.currentTimeMillis()
        val pm = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val km = app.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val am = app.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

        val screenInteractive = pm?.isInteractive ?: true
        val keyguardLocked = km?.isKeyguardLocked ?: false
        val headsetConnected = runCatching {
            am?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.any {
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
            } ?: false
        }.getOrDefault(false)
        // Critical V20 fix: Gemini Live uses MODE_IN_COMMUNICATION itself! Only block real carrier calls (MODE_IN_CALL).
        val inCall = am?.mode == AudioManager.MODE_IN_CALL
        val mediaVolZero = (am?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 1) <= 0
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val wifiOk = runCatching {
            val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        }.getOrDefault(true)

        val verdict = AcousticLiveBridgeEngine.evaluate(
            AcousticGateInput(
                enabled = YumaoPrefs.acousticBridgeEnabled(app),
                screenInteractive = screenInteractive,
                keyguardLocked = keyguardLocked,
                liveHardwareOnline = AnchorA11yService.latestLiveOnline,
                headsetConnected = headsetConnected,
                inPhoneCall = inCall,
                mediaVolumeZero = mediaVolZero,
                nowMs = now,
                lastGlobalSpeakMs = YumaoPrefs.lastAcousticGlobalSpeakWallMs(app),
                lastSameKindSpeakMs = YumaoPrefs.lastAcousticKindSpeakWallMs(app, kind.code),
                kind = kind,
                focusAnchor = focusAnchor.ifBlank { YumaoPrefs.pinnedFocusAnchor12(app) },
                extraDetail = extraDetail,
                indoorOnly = YumaoPrefs.acousticIndoorOnly(app),
                wifiConnected = wifiOk,
                variantSeed = (now / 1000L).toInt(),
            ),
        )
        if (verdict.allowSpeak) {
            YumaoPrefs.recordAcousticSpeakTimestamp(app, kind.code, now)
            TelemetryBlackbox.recordEvent(app, "acoustic_bridge_${kind.code}")
            if (verdict.skipCode.isNotBlank()) {
                TelemetryBlackbox.recordEvent(app, verdict.skipCode)
            }
            speak(app, verdict.spokenDirective, forceEvenIfQuiet = true, isAcousticWake = true)
        } else {
            TelemetryBlackbox.recordEvent(app, "acoustic_bridge_blocked")
            if (verdict.skipCode.isNotBlank()) {
                TelemetryBlackbox.recordEvent(app, verdict.skipCode)
            }
        }
        return verdict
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

    private fun speakNow(engine: TextToSpeech, text: String, isAcousticWake: Boolean = false) {
        runCatching {
            val params = Bundle().apply {
                putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC)
            }
            val now = System.currentTimeMillis()
            lastOwnTtsWallMs = now
            val mode = if (isAcousticWake) {
                // 0.90f 稍慢清晰吐字 + 180ms 静音前置，减轻手机端 DSP 回声消除吞掉开头音节
                engine.setSpeechRate(0.90f)
                engine.playSilentUtterance(180L, TextToSpeech.QUEUE_FLUSH, "yumao_pre_$now")
                TextToSpeech.QUEUE_ADD
            } else {
                engine.setSpeechRate(1.04f)
                TextToSpeech.QUEUE_FLUSH
            }
            engine.speak(text, mode, params, "yumao_$now")
        }
    }
}
