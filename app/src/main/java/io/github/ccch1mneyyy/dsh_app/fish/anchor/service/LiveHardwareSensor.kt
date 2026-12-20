package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.Context
import android.hardware.camera2.CameraManager
import android.hardware.display.DisplayManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.media.AudioRecordingConfiguration
import android.os.Build
import android.view.Display
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GuidedVisionButtonState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.KernelLiveProbeResult
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveTruthArbiter
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ShizukuLiveDumpParser
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

data class HardwareLiveSnapshot(
    val liveOnline: Boolean = false,
    val screenShareOnline: Boolean = false,
    val cameraOnline: Boolean = false,
    val inPhoneCall: Boolean = false,
    val ghostNotifSuspected: Boolean = false,
    val reason: String = "Live 未开启",
)

/**
 * Lightweight hardware cross-truth Live sensor (distilled from main:AnchorLiveSignalSensor.kt).
 * Feeds AudioManager / DisplayManager / CameraManager + 15s-throttled Shizuku kernel dump
 * straight into existing `LiveTruthArbiter` so ghost status-bar notifications never fake online.
 */
object LiveHardwareSensor {
    private val probeExec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "LiveKernelProbe").apply { isDaemon = true }
    }
    private val probing = AtomicBoolean(false)
    @Volatile private var lastKernelDumpMs = 0L
    @Volatile private var lastKernel = KernelLiveProbeResult()
    @Volatile private var cameraBusyFlag = false
    @Volatile private var camRegistered = false
    @Volatile private var lastHardwareActiveMs = 0L
    @Volatile var lastSnapshot = HardwareLiveSnapshot()
        private set

    private fun ensureCameraCallback(app: Context) {
        if (camRegistered) return
        runCatching {
            val cm = app.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
            cm.registerAvailabilityCallback(
                object : CameraManager.AvailabilityCallback() {
                    override fun onCameraUnavailable(cameraId: String) {
                        cameraBusyFlag = true
                    }
                    override fun onCameraAvailable(cameraId: String) {
                        cameraBusyFlag = false
                    }
                },
                null,
            )
            camRegistered = true
        }
    }

    private fun refreshKernelAsyncIfStale(app: Context, nowMs: Long) {
        if (nowMs - lastKernelDumpMs < 15_000L) return
        if (!probing.compareAndSet(false, true)) return
        lastKernelDumpMs = nowMs
        probeExec.execute {
            try {
                val (ready, _) = ShizukuProbeClient.checkStatus()
                if (ready) {
                    val (out, _) = ShizukuProbeClient.runShellCommand(app, YumaoShizukuUserService.PROBE_SCRIPT)
                    if (!out.isNullOrBlank()) {
                        lastKernel = ShizukuLiveDumpParser.parse(out)
                    }
                } else {
                    lastKernel = KernelLiveProbeResult(available = false)
                }
            } catch (_: Throwable) {
                lastKernel = KernelLiveProbeResult(available = false)
            } finally {
                probing.set(false)
            }
        }
    }

    fun sample(context: Context, nowMs: Long = System.currentTimeMillis()): HardwareLiveSnapshot {
        val app = context.applicationContext ?: context
        ensureCameraCallback(app)
        refreshKernelAsyncIfStale(app, nowMs)

        val am = runCatching { app.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }.getOrNull()
        val audioMode = runCatching { am?.mode ?: AudioManager.MODE_NORMAL }.getOrDefault(AudioManager.MODE_NORMAL)
        val inCall = audioMode == AudioManager.MODE_IN_CALL
        val audioInComm = audioMode == AudioManager.MODE_IN_COMMUNICATION

        val micRec = runCatching {
            if (Build.VERSION.SDK_INT >= 24) {
                am?.activeRecordingConfigurations?.isNotEmpty() == true
            } else {
                false
            }
        }.getOrDefault(false)

        val voicePlay = runCatching {
            if (Build.VERSION.SDK_INT >= 26) {
                val list: List<AudioPlaybackConfiguration> = am?.activePlaybackConfigurations.orEmpty()
                list.any { cfg ->
                    val usage = cfg.audioAttributes.usage
                    usage == AudioAttributes.USAGE_ASSISTANT || usage == AudioAttributes.USAGE_VOICE_COMMUNICATION
                }
            } else {
                false
            }
        }.getOrDefault(false)

        val virtualDisp = runCatching {
            val dm = app.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager ?: return@runCatching false
            dm.displays.any { d -> d.displayId != Display.DEFAULT_DISPLAY && d.state != Display.STATE_OFF }
        }.getOrDefault(false)

        val kernel = lastKernel
        val anyHwNow = micRec || voicePlay || audioInComm || virtualDisp ||
            kernel.micRunning || kernel.screenRunning || kernel.cameraRunning
        if (anyHwNow) lastHardwareActiveMs = nowMs
        val idleSec = if (lastHardwareActiveMs > 0L) ((nowMs - lastHardwareActiveMs) / 1000L).toInt().coerceAtLeast(0) else 999

        val verdict = LiveTruthArbiter.resolveHardwareVerifiedLive(
            kernelMicActive = kernel.micRunning,
            kernelCameraActive = kernel.cameraRunning,
            kernelScreenActive = kernel.screenRunning,
            kernelFgsLiveActive = kernel.fgsLiveRunning,
            shizukuKernelUsed = kernel.available,
            micRecording = micRec,
            voicePlayback = voicePlay,
            audioInComm = audioInComm,
            cameraBusy = cameraBusyFlag,
            virtualDisplayActive = virtualDisp,
            a11yShareChip = AnchorA11yService.latestShareChipActive,
            a11yGeminiOverlay = AnchorA11yService.latestGeminiOverlayActive,
            notifLiveActive = AnchorLiveNotifListener.liveNotificationActive,
            notifScreenShareActive = AnchorLiveNotifListener.notifScreenShareActive,
            notifCameraActive = AnchorLiveNotifListener.notifCameraActive,
            guidedVisionButtonState = GuidedVisionButtonState.ABSENT,
            idleWithoutHardwareSec = idleSec,
            recordingDropObserved = !micRec && kernel.available && !kernel.micRunning,
        )

        val snap = HardwareLiveSnapshot(
            liveOnline = verdict.liveOnline,
            screenShareOnline = verdict.screenShareOnline,
            cameraOnline = verdict.cameraOnline,
            inPhoneCall = inCall,
            ghostNotifSuspected = verdict.ghostNotificationSuspected,
            reason = verdict.diagnosticReason,
        )
        lastSnapshot = snap
        return snap
    }
}
