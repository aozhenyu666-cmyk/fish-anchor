package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.Context
import android.hardware.camera2.CameraManager
import android.hardware.display.DisplayManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.media.AudioRecordingConfiguration
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GuidedVisionButtonState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveTruthArbiter
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ShizukuLiveDumpParser
import io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.WindowOverlayGuard
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

data class HardwareLiveSignals(
    val micRecording: Boolean = false,
    val voicePlayback: Boolean = false,
    val audioInComm: Boolean = false,
    val inPhoneCall: Boolean = false,
    val mediaAudioActive: Boolean = false,
    val playingMediaPkg: String = "",
    val playingMediaTitle: String = "",
    val cameraBusy: Boolean = false,
    val virtualDisplayActive: Boolean = false,
    val a11yShareChip: Boolean = false,
    val a11yGeminiOverlay: Boolean = false,
    val notifLiveActive: Boolean = false,
    val notifScreenShareActive: Boolean = false,
    val notifCameraActive: Boolean = false,
    val kernelMicActive: Boolean = false,
    val kernelCameraActive: Boolean = false,
    val kernelScreenActive: Boolean = false,
    val kernelFgsLiveActive: Boolean = false,
    val shizukuKernelUsed: Boolean = false,
    val kernelSourceSummary: String = "",
    val ghostNotifSuspected: Boolean = false,
    val liveTruthReason: String = "",
    val guidedVisionState: GuidedVisionButtonState = GuidedVisionButtonState.ABSENT,
    val idleWithoutHardwareSec: Int = 0,
) {
    private val verdict by lazy {
        LiveTruthArbiter.resolveHardwareVerifiedLive(
            kernelMicActive = kernelMicActive,
            kernelCameraActive = kernelCameraActive,
            kernelScreenActive = kernelScreenActive,
            kernelFgsLiveActive = kernelFgsLiveActive,
            shizukuKernelUsed = shizukuKernelUsed,
            micRecording = micRecording,
            voicePlayback = voicePlayback,
            audioInComm = audioInComm,
            cameraBusy = cameraBusy,
            virtualDisplayActive = virtualDisplayActive,
            a11yShareChip = a11yShareChip,
            a11yGeminiOverlay = a11yGeminiOverlay,
            notifLiveActive = notifLiveActive,
            notifScreenShareActive = notifScreenShareActive,
            notifCameraActive = notifCameraActive,
            guidedVisionButtonState = guidedVisionState,
            idleWithoutHardwareSec = idleWithoutHardwareSec,
        )
    }

    val effectiveMicOrVoice: Boolean
        get() = verdict.liveOnline

    val effectiveScreenShare: Boolean
        get() = verdict.screenShareOnline

    val effectiveCamera: Boolean
        get() = verdict.cameraOnline
}

/**
 * Multi-layer native + Shizuku hardware signal sensor (zero Accessibility bloat):
 * Combines AudioRecordingCallback, AudioPlaybackCallback, CameraManager availability,
 * Virtual Display detection, NotificationListener, and optional Shizuku `cmd appops get`.
 */
object AnchorLiveSignalSensor {
    private val main = Handler(Looper.getMainLooper())
    private val registered = AtomicBoolean(false)
    private val shizukuProbeInFlight = AtomicBoolean(false)
    private val busyCameras = ConcurrentHashMap.newKeySet<String>()
    private val shizukuExec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "YumaoKernelLiveSensor").apply { isDaemon = true }
    }

    @Volatile private var lastVoicePlaybackMs: Long = 0L
    @Volatile private var lastMediaAudioActiveMs: Long = 0L
    @Volatile private var lastShizukuProbeMs: Long = 0L
    @Volatile private var lastShizukuSuccessMs: Long = 0L
    @Volatile private var kernelMic: Boolean = false
    @Volatile private var kernelCamera: Boolean = false
    @Volatile private var kernelScreen: Boolean = false
    @Volatile private var kernelFgs: Boolean = false
    @Volatile private var kernelSummary: String = ""
    @Volatile private var kernelAvailable: Boolean = false
    @Volatile private var lastHardwareActiveWallMs: Long = 0L
    @Volatile private var firstNotifOnlyWallMs: Long = 0L
    @Volatile private var lastRecordingDropWallMs: Long = 0L
    @Volatile private var wasRecordingActive: Boolean = false
    @Volatile private var pendingRecordingDropRunnable: Runnable? = null
    @Volatile private var lastUrgentProbeMs: Long = 0L
    @Volatile private var lastMediaPlayingObserved: Boolean = false
    @Volatile private var mediaPausedAtWallMs: Long = 0L
    @Volatile private var cachedSnapshot: HardwareLiveSignals? = null
    @Volatile private var cachedSnapshotWallMs: Long = 0L
    @Volatile private var externalCameraSessionActive: Boolean = false
    @Volatile private var lastExternalCameraClosedWallMs: Long = 0L
    @Volatile private var lastGeminiCamConflictToastMs: Long = 0L
    private val cacheRefreshInFlight = AtomicBoolean(false)

    fun isGeminiHoldingCameraNow(): Boolean = kernelCamera || AnchorLiveNotifListener.notifCameraActive

    fun isCameraOrQrProtectedSession(
        frontPkg: String? = AnchorA11yService.latestFrontPackage,
        nowMs: Long = System.currentTimeMillis(),
        blacklistPackages: Collection<String> = emptyList(),
    ): Boolean {
        if (ProtectedAppPolicy.isCameraQrOrPermissionPackage(frontPkg)) return true
        val clean = frontPkg?.trim().orEmpty()
        if (clean.isNotEmpty() && clean in ProtectedAppPolicy.GEMINI_PACKAGES) return false
        if (clean.isNotEmpty() && blacklistPackages.any { it.trim() == clean }) return false
        if (externalCameraSessionActive) return true
        if (busyCameras.isNotEmpty() && !isGeminiHoldingCameraNow()) return true
        if (lastExternalCameraClosedWallMs > 0L && (nowMs - lastExternalCameraClosedWallMs) in 0L..4_000L) return true
        return false
    }

    fun maybeToastGeminiCameraContention(
        context: Context,
        frontPkg: String?,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        if (!ProtectedAppPolicy.isCameraQrOrPermissionPackage(frontPkg)) return
        if (!isGeminiHoldingCameraNow()) return
        if (nowMs - lastGeminiCamConflictToastMs < 15_000L) return
        lastGeminiCamConflictToastMs = nowMs
        val app = context.applicationContext ?: context
        main.post {
            android.widget.Toast.makeText(
                app,
                "⚠️ 检测到 Gemini Live 正在占用摄像头硬件，请先在 Live 画面关闭摄像头再拍照/扫码",
                android.widget.Toast.LENGTH_LONG,
            ).show()
        }
    }

    private fun isOwnTtsWindow(nowMs: Long): Boolean =
        (nowMs - YumaoVoiceSpeaker.lastOwnTtsWallMs) in 0L..4_500L

    fun mediaPausedAtMs(): Long = mediaPausedAtWallMs

    /**
     * V16.0.0 零主线程卡顿快速采集：
     * 1.5s 内直接返回内存快照，过期则在后台线程异步刷新（AudioManager/CameraManager/DisplayManager IPC 绝不卡顿主线程/输入法）。
     */
    fun collectCachedFast(context: Context): HardwareLiveSignals {
        val now = System.currentTimeMillis()
        val snap = cachedSnapshot
        if (snap != null && (now - cachedSnapshotWallMs) <= 1_500L) {
            return snap
        }
        if (snap != null) {
            if (cacheRefreshInFlight.compareAndSet(false, true)) {
                val app = context.applicationContext ?: context
                shizukuExec.execute {
                    try {
                        val fresh = collectSync(app)
                        cachedSnapshot = fresh
                        cachedSnapshotWallMs = System.currentTimeMillis()
                    } finally {
                        cacheRefreshInFlight.set(false)
                    }
                }
            }
            return snap
        }
        val first = collectSync(context)
        cachedSnapshot = first
        cachedSnapshotWallMs = System.currentTimeMillis()
        return first
    }

    fun triggerUrgentProbe(context: Context) {
        val now = System.currentTimeMillis()
        if (now - lastUrgentProbeMs < 1_500L) return
        lastUrgentProbeMs = now
        val app = context.applicationContext ?: context
        if (shizukuProbeInFlight.compareAndSet(false, true)) {
            lastShizukuProbeMs = now
            shizukuExec.execute {
                try {
                    probeShizukuAppOps(app)
                } finally {
                    shizukuProbeInFlight.set(false)
                }
            }
        }
    }

    fun ensureWatchers(context: Context) {
        if (!registered.compareAndSet(false, true)) return
        val app = context.applicationContext ?: context
        runCatching {
            val cm = app.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            cm?.registerAvailabilityCallback(
                object : CameraManager.AvailabilityCallback() {
                    override fun onCameraUnavailable(cameraId: String) {
                        busyCameras.add(cameraId)
                        val front = AnchorA11yService.latestFrontPackage
                        if (front !in ProtectedAppPolicy.GEMINI_PACKAGES && !isGeminiHoldingCameraNow()) {
                            externalCameraSessionActive = true
                            WindowOverlayGuard.dismissCapsule()
                            WindowOverlayGuard.dismissGuardLockOverlays()
                        }
                    }

                    override fun onCameraAvailable(cameraId: String) {
                        busyCameras.remove(cameraId)
                        if (busyCameras.isEmpty() && externalCameraSessionActive) {
                            externalCameraSessionActive = false
                            lastExternalCameraClosedWallMs = System.currentTimeMillis()
                        }
                    }
                },
                main,
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            runCatching {
                val am = app.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                am?.registerAudioPlaybackCallback(
                    object : AudioManager.AudioPlaybackCallback() {
                        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
                            val nowCb = System.currentTimeMillis()
                            val ownTtsActive = isOwnTtsWindow(nowCb) &&
                                am.mode != AudioManager.MODE_IN_COMMUNICATION &&
                                runCatching { am.activeRecordingConfigurations.isEmpty() }.getOrDefault(true)
                            val hitVoice = configs?.any { cfg ->
                                val u = cfg.audioAttributes.usage
                                u == AudioAttributes.USAGE_VOICE_COMMUNICATION ||
                                    u == AudioAttributes.USAGE_VOICE_COMMUNICATION_SIGNALLING ||
                                    (!ownTtsActive && u == AudioAttributes.USAGE_ASSISTANT)
                            } == true
                            if (hitVoice) lastVoicePlaybackMs = nowCb

                            val hitMedia = am.isMusicActive && configs?.any { cfg ->
                                val u = cfg.audioAttributes.usage
                                u == AudioAttributes.USAGE_MEDIA || u == AudioAttributes.USAGE_GAME
                            } == true
                            if (hitMedia) lastMediaAudioActiveMs = nowCb
                        }
                    },
                    main,
                )
                am?.registerAudioRecordingCallback(
                    object : AudioManager.AudioRecordingCallback() {
                        override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>?) {
                            val activeNow = !configs.isNullOrEmpty()
                            if (activeNow) {
                                pendingRecordingDropRunnable?.let { main.removeCallbacks(it) }
                                pendingRecordingDropRunnable = null
                                wasRecordingActive = true
                                lastRecordingDropWallMs = 0L
                            } else if (wasRecordingActive) {
                                pendingRecordingDropRunnable?.let { main.removeCallbacks(it) }
                                val checkRunnable = Runnable {
                                    pendingRecordingDropRunnable = null
                                    val stillEmpty = runCatching { am.activeRecordingConfigurations.isEmpty() }.getOrDefault(true)
                                    val notInComm = am.mode != AudioManager.MODE_IN_COMMUNICATION
                                    if (stillEmpty && notInComm && wasRecordingActive) {
                                        wasRecordingActive = false
                                        lastRecordingDropWallMs = System.currentTimeMillis()
                                        kernelMic = false
                                        lastVoicePlaybackMs = 0L
                                        triggerUrgentProbe(app)
                                        AnchorA11yService.onInstantLiveDrop(app)
                                    }
                                }
                                pendingRecordingDropRunnable = checkRunnable
                                main.postDelayed(checkRunnable, 1_200L)
                            }
                        }
                    },
                    main,
                )
            }
        }
    }

    fun collectSync(context: Context): HardwareLiveSignals {
        val app = context.applicationContext ?: context
        ensureWatchers(app)
        val now = System.currentTimeMillis()
        val am = app.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

        val inPhoneCall = am?.let { it.mode == AudioManager.MODE_IN_CALL } ?: false
        val audioInComm = am?.let {
            it.mode == AudioManager.MODE_IN_COMMUNICATION || it.mode == AudioManager.MODE_IN_CALL
        } ?: false

        val micRec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && am != null) {
            runCatching {
                am.activeRecordingConfigurations.isNotEmpty()
            }.getOrDefault(false)
        } else false

        val liveMediaActiveNow = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && am != null) {
            runCatching {
                am.isMusicActive && am.activePlaybackConfigurations.any { cfg ->
                    val u = cfg.audioAttributes.usage
                    u == AudioAttributes.USAGE_MEDIA || u == AudioAttributes.USAGE_GAME
                }
            }.getOrDefault(false)
        } else false
        if (liveMediaActiveNow) lastMediaAudioActiveMs = now

        val mediaSession = AnchorLiveNotifListener.queryActivePlayingMedia(app)
        val playingPkg = mediaSession?.first ?: AnchorLiveNotifListener.activeMediaPkg
        val playingTitle = mediaSession?.second ?: AnchorLiveNotifListener.activeMediaTitle
        val mediaAudioActive = liveMediaActiveNow || playingPkg.isNotEmpty() || (now - lastMediaAudioActiveMs) <= 4_000L
        if (mediaAudioActive) {
            lastMediaPlayingObserved = true
            mediaPausedAtWallMs = 0L
        } else if (lastMediaPlayingObserved) {
            lastMediaPlayingObserved = false
            mediaPausedAtWallMs = now
        }

        val ownTtsGuard = isOwnTtsWindow(now) && !audioInComm && !micRec
        val liveVoiceActiveNow = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && am != null) {
            runCatching {
                am.activePlaybackConfigurations.any { cfg ->
                    val u = cfg.audioAttributes.usage
                    u == AudioAttributes.USAGE_VOICE_COMMUNICATION ||
                        u == AudioAttributes.USAGE_VOICE_COMMUNICATION_SIGNALLING ||
                        (!ownTtsGuard && u == AudioAttributes.USAGE_ASSISTANT)
                }
            }.getOrDefault(false)
        } else false
        if (liveVoiceActiveNow) lastVoicePlaybackMs = now
        val voicePlay = liveVoiceActiveNow || (!ownTtsGuard && (now - lastVoicePlaybackMs) <= 5_000L)

        val virtualDisplay = runCatching {
            val dm = app.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager ?: return@runCatching false
            dm.displays.any { d ->
                d.displayId != Display.DEFAULT_DISPLAY &&
                    d.state != Display.STATE_OFF &&
                    (d.flags and Display.FLAG_PRESENTATION != 0 || d.name.contains("MediaProjection", true) || d.name.contains("Screen", true))
            }
        }.getOrDefault(false)

        val shizukuIntervalMs = if (io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs.strictLiveGuardEnabled(app)) 4_000L else 10_000L
        if (!isCameraOrQrProtectedSession(AnchorA11yService.latestFrontPackage, now) &&
            now - lastShizukuProbeMs >= shizukuIntervalMs &&
            shizukuProbeInFlight.compareAndSet(false, true)
        ) {
            lastShizukuProbeMs = now
            shizukuExec.execute {
                try {
                    probeShizukuAppOps(app)
                } finally {
                    shizukuProbeInFlight.set(false)
                }
            }
        }

        val shizukuFresh = kernelAvailable && lastShizukuSuccessMs > 0L && (now - lastShizukuSuccessMs <= 35_000L)
        val effKernelMic = if (shizukuFresh) kernelMic else false
        val effKernelCam = if (shizukuFresh) kernelCamera else false
        val effKernelScreen = if (shizukuFresh) kernelScreen else false
        val effKernelFgs = if (shizukuFresh) kernelFgs else false
        val gvState = AnchorA11yService.guidedVisionButtonState
        val a11yShare = AnchorA11yService.latestShareChipActive
        val a11yOverlay = AnchorA11yService.latestGeminiFloatingLive

        val hwAny = effKernelMic || effKernelScreen || effKernelCam ||
            micRec || voicePlay || audioInComm || virtualDisplay || a11yShare
        val softResidual = AnchorLiveNotifListener.liveNotificationActive || effKernelFgs
        if (hwAny) {
            lastHardwareActiveWallMs = now
            firstNotifOnlyWallMs = 0L
        } else if (softResidual) {
            if (firstNotifOnlyWallMs == 0L) {
                firstNotifOnlyWallMs = now
            }
        } else {
            firstNotifOnlyWallMs = 0L
        }
        val idleNoHwSec = if (!hwAny && firstNotifOnlyWallMs > 0L && now >= firstNotifOnlyWallMs) {
            ((now - firstNotifOnlyWallMs) / 1000L).toInt()
        } else 0
        val recordingDropObserved = lastRecordingDropWallMs > 0L && (now - lastRecordingDropWallMs) in 0L..12_000L

        val truth = LiveTruthArbiter.resolveHardwareVerifiedLive(
            kernelMicActive = effKernelMic,
            kernelCameraActive = effKernelCam,
            kernelScreenActive = effKernelScreen,
            kernelFgsLiveActive = effKernelFgs,
            shizukuKernelUsed = shizukuFresh,
            micRecording = micRec,
            voicePlayback = voicePlay,
            audioInComm = audioInComm,
            cameraBusy = busyCameras.isNotEmpty(),
            virtualDisplayActive = virtualDisplay,
            a11yShareChip = a11yShare,
            a11yGeminiOverlay = a11yOverlay,
            notifLiveActive = AnchorLiveNotifListener.liveNotificationActive,
            notifScreenShareActive = AnchorLiveNotifListener.notifScreenShareActive,
            notifCameraActive = AnchorLiveNotifListener.notifCameraActive,
            guidedVisionButtonState = gvState,
            idleWithoutHardwareSec = idleNoHwSec,
            recordingDropObserved = recordingDropObserved,
        )

        return HardwareLiveSignals(
            micRecording = micRec,
            voicePlayback = voicePlay,
            audioInComm = audioInComm,
            inPhoneCall = inPhoneCall,
            mediaAudioActive = mediaAudioActive,
            playingMediaPkg = playingPkg,
            playingMediaTitle = playingTitle,
            cameraBusy = busyCameras.isNotEmpty(),
            virtualDisplayActive = virtualDisplay,
            a11yShareChip = a11yShare,
            a11yGeminiOverlay = a11yOverlay,
            notifLiveActive = AnchorLiveNotifListener.liveNotificationActive,
            notifScreenShareActive = AnchorLiveNotifListener.notifScreenShareActive,
            notifCameraActive = AnchorLiveNotifListener.notifCameraActive,
            kernelMicActive = effKernelMic,
            kernelCameraActive = effKernelCam,
            kernelScreenActive = effKernelScreen,
            kernelFgsLiveActive = effKernelFgs,
            shizukuKernelUsed = shizukuFresh,
            kernelSourceSummary = if (shizukuFresh) kernelSummary else "",
            ghostNotifSuspected = truth.ghostNotificationSuspected,
            liveTruthReason = truth.diagnosticReason,
            guidedVisionState = gvState,
            idleWithoutHardwareSec = idleNoHwSec,
        )
    }

    private fun probeShizukuAppOps(app: Context) {
        val (ready, _) = ShizukuProbeClient.checkStatus()
        if (!ready) {
            kernelAvailable = false
            kernelFgs = false
            kernelSummary = ""
            return
        }
        val (rawDump, _) = ShizukuProbeClient.probeRaw(app)
        if (!rawDump.isNullOrBlank()) {
            val parsed = ShizukuLiveDumpParser.parse(rawDump)
            if (parsed.available) {
                kernelAvailable = true
                kernelMic = parsed.micRunning
                kernelCamera = parsed.cameraRunning
                kernelScreen = parsed.screenRunning
                kernelFgs = parsed.fgsLiveRunning
                kernelSummary = parsed.sourceSummary
                lastShizukuSuccessMs = System.currentTimeMillis()
                return
            }
        }

        // Fallback to raw `cmd appops get` if composite UserService probe returned empty
        val pkgs = listOf(ProtectedAppPolicy.GEMINI_PACKAGE, ProtectedAppPolicy.GOOGLE_LIVE_HOST_PACKAGE)
        var mic = false
        var cam = false
        var proj = false
        var anyOk = false
        for (p in pkgs) {
            val cmd = "cmd appops get $p RECORD_AUDIO CAMERA PROJECT_MEDIA 2>/dev/null"
            val (out, _) = ShizukuProbeClient.runShellCommand(app, cmd)
            if (out != null) {
                anyOk = true
                out.lines().forEach { line ->
                    val low = line.lowercase()
                    val hasRunning = !low.contains("duration=") &&
                        !low.contains("rejecttime=") &&
                        Regex("\\brunning\\b", RegexOption.IGNORE_CASE).containsMatchIn(line)
                    if (hasRunning && line.contains("RECORD_AUDIO")) mic = true
                    if (hasRunning && line.contains("CAMERA")) cam = true
                    if (hasRunning && line.contains("PROJECT_MEDIA")) proj = true
                }
            }
        }
        kernelAvailable = anyOk
        if (anyOk) {
            kernelMic = mic
            kernelCamera = cam
            kernelScreen = proj
            kernelFgs = false
            kernelSummary = if (mic || cam || proj) "appops" else ""
            lastShizukuSuccessMs = System.currentTimeMillis()
        }
    }
}
