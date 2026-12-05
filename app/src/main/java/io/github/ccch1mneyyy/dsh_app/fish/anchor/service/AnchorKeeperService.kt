package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.R
import io.github.ccch1mneyyy.dsh_app.fish.anchor.a11y.AnchorA11yService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.a11y.GeminiLauncher
import io.github.ccch1mneyyy.dsh_app.fish.anchor.a11y.GeminiLiveAutomator
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorAction
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorLedger
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorStateMachine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AutopilotSchedulePolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GovernanceProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorTickInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DynamicModalSpec
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FreeWindowPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ModalOption
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SilenceHeartbeatAction
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SilenceKeepalivePolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.AnchorStore
import io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.CoordinateCalibratorOverlay
import io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.CueCapsuleOverlay
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.AnchorLockActivity
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.MainActivity
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.ProactivePromptActivity
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.QuickLaunchActivity
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.VerifySubmissionActivity
import java.util.Locale

class AnchorKeeperService : Service() {

    private val main = Handler(Looper.getMainLooper())
    private var lastTickElapsedMs = 0L
    private var lastLedgerFlushElapsedMs = 0L
    private var lastNotifUpdateElapsedMs = 0L
    private var lastLockShownElapsedMs = 0L
    private var lastA11yHealElapsedMs = 0L
    private var screenReceiver: BroadcastReceiver? = null
    private var cpuWakeLock: PowerManager.WakeLock? = null

    private val ticker = object : Runnable {
        override fun run() {
            step()
            val delay = if (AnchorStore.latestSignals.screenOn) 1_500L else 6_000L
            main.postDelayed(this, delay)
        }
    }

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        AnchorStore.init(this)
        ensureChannel()
        startForegroundCompat(buildNotification())
        LiveSignalEngine.ensureWatchers(this)
        LiveSignalEngine.setOnSignalChanged { main.post { step() } }
        registerScreenReceiver()
        KeepAliveWatchdog.schedule(this)
        val cfg = AnchorStore.config(this)
        val cur = AnchorStore.runtime.state
        val allowFreezeOnStart = !cfg.freezeOnlyDuringActiveSession || cur != AnchorState.IDLE_STANDBY
        if (allowFreezeOnStart && cfg.lockEnabled && cfg.shizukuFreezeEnabled && cur != AnchorState.REWARD_PASS && cur != AnchorState.EMERGENCY_3M && cur != AnchorState.FREE_WINDOW) {
            ShizukuFreezeController.freezeAll(this, "service_start")
        }
        lastTickElapsedMs = SystemClock.elapsedRealtime()
        main.post(ticker)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        step()
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        val cfg = AnchorStore.config(this)
        if (cfg.lockEnabled && cfg.autoStartWatchdogEnabled) {
            KeepAliveWatchdog.scheduleImmediateRestart(this, delayMs = 1_200L)
        }
    }

    override fun onDestroy() {
        isRunning = false
        main.removeCallbacks(ticker)
        LiveSignalEngine.setOnSignalChanged(null)
        CueCapsuleOverlay.dismiss()
        releaseCpuWakeLock()
        AnchorStore.persistLedgerNow(this)
        AnchorStore.persistRuntimeNow(this)
        runCatching { screenReceiver?.let(::unregisterReceiver) }
        screenReceiver = null
        val cfg = AnchorStore.config(this)
        if (cfg.lockEnabled && cfg.autoStartWatchdogEnabled) {
            KeepAliveWatchdog.scheduleImmediateRestart(this, delayMs = 1_800L)
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun registerScreenReceiver() {
        val r = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                main.post { step() }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(r, filter, RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(r, filter)
        }
        screenReceiver = r
    }

    private fun step() {
        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        val dtSec = if (lastTickElapsedMs <= 0L) 0 else ((nowElapsed - lastTickElapsedMs) / 1000L).toInt().coerceIn(0, 15)
        lastTickElapsedMs = nowElapsed

        val cfg = AnchorStore.config(this)
        val signals = LiveSignalEngine.probe(this, cfg.mutedPauseSec)
        AnchorStore.latestSignals = signals
        if (signals.screenOn) {
            DailyUsageStatsCollector.refreshIfStale(this, maxAgeMs = 120_000L)
        }

        // Periodic Shizuku Accessibility self-heal if accessibility drops while lock & Shizuku active
        if (cfg.lockEnabled && cfg.shizukuFreezeEnabled && !AnchorA11yService.isConnected(this) && nowElapsed - lastA11yHealElapsedMs >= 45_000L) {
            lastA11yHealElapsedMs = nowElapsed
            ShizukuFreezeController.healAccessibility(this)
        }

        val day = AnchorStore.todayKey(nowWall)
        val queue = AnchorStore.queue(this)
        val curBlock = queue.currentBlock()
        val prevRt = AnchorStore.runtime
        val out = AnchorStateMachine.evaluateTick(
            AnchorTickInput(
                nowElapsedMs = nowElapsed,
                nowWallMs = nowWall,
                dtSec = dtSec,
                dayKey = day,
                minuteOfDay = AnchorStore.minuteOfDay(nowWall),
                config = cfg,
                runtime = prevRt,
                signals = signals,
                hasActivePlan = curBlock != null,
                currentBlockDurationMin = curBlock?.durationMin ?: 30,
                ownPackage = packageName,
                ownUiResumed = AnchorStore.ownUiResumed,
                calibratorShowing = CoordinateCalibratorOverlay.isShowing(),
                automatorRunning = GeminiLiveAutomator.isRunning(),
            ),
        )

        val stateChanged = out.nextRuntime.state != prevRt.state
        AnchorStore.updateRuntime(this, persist = stateChanged) { out.nextRuntime }

        if (out.recordEmptyHanded || out.recordSilenceFlip || out.recordIntercept || out.accrueLiveEffectiveSec > 0) {
            AnchorStore.updateLedger(this, persist = out.recordEmptyHanded || out.recordSilenceFlip) { ld ->
                var cur = ld
                if (out.recordEmptyHanded) cur = cur.recordEmptyHanded(day)
                if (out.recordSilenceFlip) cur = cur.recordSilenceFlip(day)
                if (out.recordIntercept) cur = cur.recordIntercept(day)
                if (out.accrueLiveEffectiveSec > 0) cur = cur.addLiveEffectiveSec(day, out.accrueLiveEffectiveSec)
                cur
            }
        }
        if (out.recordSilenceFlip) {
            AnchorStore.flipRollSeed++
            KeepAliveWatchdog.scheduleNextSilenceAlarm(this)
        }
        if (out.recordIntercept) {
            runCatching {
                AnchorStore.db(this).logTelemetry(day, "intercept", out.blockedPackage.orEmpty(), out.reason)
            }
        }
        if (!out.blockedPackage.isNullOrBlank()) {
            AnchorStore.lastBlockedPackage = out.blockedPackage
        }

        val rt = out.nextRuntime
        val liveOnline = rt.state == AnchorState.GEMINI_LIVE_WATCH && signals.satisfiedFor(cfg.liveCheckMode)
        if (liveOnline) {
            if (prevRt.state != AnchorState.GEMINI_LIVE_WATCH || signals.voicePlayback) {
                AnchorStore.lastVoiceActivityElapsedMs = nowElapsed
            }
            if (cfg.keepScreenAwakeInLive) ensureCpuWakeLock() else releaseCpuWakeLock()
            when (
                val hb = SilenceKeepalivePolicy.decideHeartbeat(
                    nowMs = nowElapsed,
                    cfg = cfg,
                    state = rt.state,
                    liveOnline = true,
                    signals = signals,
                    lastVoiceActivityMs = AnchorStore.lastVoiceActivityElapsedMs,
                    lastHeartbeatMs = AnchorStore.lastSilenceHeartbeatElapsedMs,
                )
            ) {
                is SilenceHeartbeatAction.SPEAK_KEEPALIVE_TO_MIC -> {
                    AnchorStore.lastSilenceHeartbeatElapsedMs = nowElapsed
                    AnchorStore.lastVoiceActivityElapsedMs = nowElapsed
                    playKeepaliveNoFocus(this, hb.phrase)
                }
                is SilenceHeartbeatAction.HEADSET_NUDGE -> {
                    AnchorStore.lastSilenceHeartbeatElapsedMs = nowElapsed
                    AnchorStore.lastVoiceActivityElapsedMs = nowElapsed
                    playKeepaliveNoFocus(this, hb.phrase)
                }
                SilenceHeartbeatAction.NONE -> Unit
            }
            if (cfg.cueCapsuleEnabled && signals.screenOn) {
                CueCapsuleOverlay.showOrUpdate(this, keepScreenOn = cfg.keepScreenAwakeInLive)
            } else {
                CueCapsuleOverlay.dismiss()
            }
        } else {
            releaseCpuWakeLock()
            CueCapsuleOverlay.dismiss()
        }

        when (out.action) {
            AnchorAction.SHOW_LOCK_OR_SILENCE -> {
                if (!AnchorStore.ownUiResumed && nowElapsed - lastLockShownElapsedMs >= 800L) {
                    lastLockShownElapsedMs = nowElapsed
                    pulseHaptic(if (rt.state == AnchorState.SILENCE_3M) 180L else 90L)
                    launchLockScreen(this, out.blockedPackage.orEmpty(), out.reason)
                }
            }
            AnchorAction.AUTO_LAUNCH_GEMINI_PLAN -> {
                pulseHaptic(120L)
                GeminiLauncher.launchPlanPass(this)
            }
            AnchorAction.AUTO_LAUNCH_GEMINI_VERIFY -> {
                pulseHaptic(120L)
                GeminiLauncher.launchVerifyPass(this)
            }
            AnchorAction.REFREEZE_AND_START_SILENCE -> {
                KeepAliveWatchdog.cancelRefreezeAlarm(this)
                ShizukuFreezeController.freezeAll(this, "reward_expired_next_cycle")
                pulseHaptic(180L)
                launchLockScreen(this, "", out.reason)
            }
            AnchorAction.REFREEZE_ONLY -> {
                KeepAliveWatchdog.cancelRefreezeAlarm(this)
                ShizukuFreezeController.freezeAll(this, "emergency_expired")
            }
            AnchorAction.UNFREEZE_FOR_FREE_WINDOW -> {
                KeepAliveWatchdog.cancelRetrySilenceAlarm(this)
                ShizukuFreezeController.unfreezeAll(this, "free_window_entered")
                val minOfDay = AnchorStore.minuteOfDay(nowWall)
                val remMin = FreeWindowPolicy.remainingMinutesInFreeWindow(minOfDay, cfg)
                if (remMin > 0) {
                    KeepAliveWatchdog.scheduleFreeWindowEndAlarm(this, nowWall + remMin * 60_000L)
                }
            }
            AnchorAction.FREE_WINDOW_ENDED_REFREEZE_SILENCE -> {
                KeepAliveWatchdog.cancelFreeWindowEndAlarm(this)
                ShizukuFreezeController.freezeAll(this, "free_window_ended")
                pulseHaptic(180L)
                launchLockScreen(this, "", out.reason)
            }
            AnchorAction.EXPIRE_PERMIT_REFREEZE -> {
                KeepAliveWatchdog.cancelPermitExpireAlarm(this)
                val expiredPkg = out.blockedPackage.orEmpty()
                if (expiredPkg.isNotBlank()) {
                    ShizukuFreezeController.freezeSingle(this, expiredPkg, "permit_expired")
                } else {
                    ShizukuFreezeController.freezeAll(this, "permit_expired")
                }
                pulseHaptic(150L)
                launchLockScreen(this, expiredPkg, out.reason)
            }
            AnchorAction.SHOW_PROACTIVE_POPUP -> {
                if (!AnchorStore.ownUiResumed) {
                    pulseHaptic(45L)
                    GovernanceBrainExecutor.runAutonomousPatrol(this)
                }
            }
            AnchorAction.SHOW_EXAM_HEARTBEAT -> {
                if (!AnchorStore.ownUiResumed) {
                    pulseHaptic(80L)
                    val remMin = (AnchorStateMachine.stateRemainingSec(rt, nowElapsed) / 60).coerceAtLeast(1)
                    val spec = DynamicModalSpec(
                        modalKind = DynamicModalSpec.KIND_EXAM_HEARTBEAT,
                        badge = "考场心跳防走神 · 剩余 ${remMin}m",
                        title = "你还在「${rt.examTitle.ifBlank { "考场推进" }}」里吗？",
                        body = "高度分心期每 ${cfg.examHeartbeatIntervalMin}m 检查一次心跳。选一个动作继续，不要无声发呆。",
                        options = listOf(
                            ModalOption("keep_exam", "✓ 仍在考场，继续下一段", "keep_exam"),
                            ModalOption("early_defense", "📋 已提前产出，立即交卷答辩", "defense"),
                            ModalOption("errand_10", "🔀 申请 10 分钟处理杂事", "errand_10"),
                            ModalOption("brick_10", "🧱 已走神！先变砖 10 分钟收心", "brick_10"),
                        ),
                        inputHint = "可选：1句话写下刚才推进到哪一步",
                        requireInput = false,
                        lockDismissSec = 10,
                    )
                    GovernanceBrainExecutor.launchPopupActivity(this, spec)
                }
            }
            AnchorAction.START_DEFENSE_AUDIT -> {
                pulseHaptic(180L)
                val defIntent = Intent(this, VerifySubmissionActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    putExtra(VerifySubmissionActivity.EXTRA_MODE, VerifySubmissionActivity.MODE_DEFENSE_AUDIT)
                }
                val a11yOk = AnchorA11yService.instance?.launchIntent(defIntent) == true
                if (!a11yOk) runCatching { startActivity(defIntent) }
            }
            AnchorAction.REPROMPT_WAKE_PROOF -> {
                if (!AnchorStore.ownUiResumed) {
                    pulseHaptic(140L)
                    val remMin = (io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorStateMachine.stateRemainingSec(rt, nowElapsed) / 60).coerceAtLeast(15)
                    val modal = GovernanceBrainExecutor.buildWakeProofModal(
                        title = rt.pendingWakeProofTitle.ifBlank { "到点自动排班 · 物理起手确认" },
                        wakeAction = "未收到起手确认，请完成物理动作并点下方确认按钮（第 ${rt.wakeProofAttempts}/${AnchorStateMachine.MAX_WAKE_PROOF_ATTEMPTS} 次提醒）",
                        attempt = rt.wakeProofAttempts,
                        downshifted = rt.missedSlotsToday > 0,
                        durationMin = remMin,
                    )
                    GovernanceBrainExecutor.launchPopupActivity(this, modal)
                }
            }
            AnchorAction.SCHEDULE_RETRY_SILENCE_15M -> {
                KeepAliveWatchdog.scheduleRetrySilenceAlarm(this, nowWall + cfg.retrySilenceDelayMin * 60_000L)
                launchLockScreen(this, "", out.reason)
            }
            AnchorAction.PULL_LIVE -> {
                pulseHaptic(120L)
                GeminiLauncher.launchLiveWatch(this, skipClipboardAndBrief = true)
            }
            AnchorAction.RECONNECT_LIVE_DIRECT -> {
                pulseHaptic(120L)
                GeminiLauncher.launchLiveWatch(this, directLive = true, skipClipboardAndBrief = true)
            }
            AnchorAction.HEADSET_ACOUSTIC_RECALL -> {
                playHeadsetRecallChimeAndSpeak(this, "Gemini Live 已断麦，请亮屏切回语音")
            }
            AnchorAction.MEDIA_COMPANION_DWELL_WARN -> {
                pulseHaptic(120L)
                Toast.makeText(this, "已在相机/相册停留超 90 秒，请尽快回到 Gemini 交图或拿回执", Toast.LENGTH_LONG).show()
            }
            AnchorAction.NONE -> {
                if (cfg.autopilotScheduleEnabled && rt.state == AnchorState.IDLE_STANDBY && signals.screenOn) {
                    val playbooks = runCatching { AnchorStore.db(this).listPlaybooks() }.getOrElse { GovernanceProtocol.DEFAULT_PLAYBOOKS }
                    val trigger = AutopilotSchedulePolicy.evaluateScheduledSlot(
                        playbooks = playbooks,
                        config = cfg,
                        runtime = rt,
                        minuteOfDay = AnchorStore.minuteOfDay(nowWall),
                        nowElapsedMs = nowElapsed,
                    )
                    if (trigger != null) {
                        pulseHaptic(110L)
                        GovernanceBrainExecutor.triggerAutopilotSlot(this, trigger)
                    }
                }
            }
        }

        if (nowElapsed - lastLedgerFlushElapsedMs >= 20_000L) {
            lastLedgerFlushElapsedMs = nowElapsed
            AnchorStore.persistLedgerNow(this)
            AnchorStore.persistRuntimeNow(this)
            DeviceAuthorityController.syncUninstallProtection(this)
        }
        if (stateChanged || nowElapsed - lastNotifUpdateElapsedMs >= 5_000L) {
            lastNotifUpdateElapsedMs = nowElapsed
            val nm = getSystemService(NotificationManager::class.java)
            nm?.notify(NOTIF_ID, buildNotification())
        }
    }

    private fun ensureCpuWakeLock() {
        val wl = cpuWakeLock
        if (wl != null && wl.isHeld) return
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        runCatching {
            val lock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "fishanchor:keepalive").apply {
                setReferenceCounted(false)
            }
            lock.acquire(30 * 60_000L)
            cpuWakeLock = lock
        }
    }

    private fun releaseCpuWakeLock() {
        val wl = cpuWakeLock ?: return
        cpuWakeLock = null
        runCatching { if (wl.isHeld) wl.release() }
    }

    @Suppress("DEPRECATION")
    private fun pulseHaptic(durationMs: Long) {
        runCatching {
            val vib = if (Build.VERSION.SDK_INT >= 31) {
                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vib != null && vib.hasVibrator()) {
                vib.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    private fun ensureChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "语锚·静默 常驻守护", NotificationManager.IMPORTANCE_LOW).apply {
                    setShowBadge(false)
                },
            )
        }
        if (nm.getNotificationChannel(SILENCE_CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(SILENCE_CHANNEL_ID, "强制静默翻转强提示", NotificationManager.IMPORTANCE_HIGH).apply {
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                },
            )
        }
    }

    private fun buildNotification(): Notification {
        val day = AnchorStore.todayKey()
        val st = AnchorStore.ledger(this).statsFor(day)
        val rt = AnchorStore.runtime
        val nowElapsed = SystemClock.elapsedRealtime()
        val remSec = AnchorStateMachine.stateRemainingSec(rt, nowElapsed)
        val stateLabel = if (remSec > 0) "${rt.state.label} (${AnchorLedger.formatDuration(remSec)})" else rt.state.label
        val freezeTag = if (ShizukuFreezeController.isFrozen) "硬冻结" else if (AnchorStore.config(this).pureBrickMode) "纯变砖" else "底网锁"
        val blockTitle = AnchorStore.queue(this).currentBlock()?.title?.let { " · $it" }.orEmpty()

        val openMain = PendingIntent.getActivity(
            this, 1, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val verifyPi = PendingIntent.getActivity(
            this, 4,
            Intent(this, QuickLaunchActivity::class.java).setAction(QuickLaunchActivity.ACTION_OPEN_VERIFY),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val silencePi = PendingIntent.getActivity(
            this, 2,
            Intent(this, QuickLaunchActivity::class.java).setAction(QuickLaunchActivity.ACTION_TRIGGER_SILENCE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val livePi = PendingIntent.getActivity(
            this, 3,
            Intent(this, QuickLaunchActivity::class.java).setAction(QuickLaunchActivity.ACTION_DIRECT_LIVE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_live)
            .setContentTitle("$freezeTag · $stateLabel$blockTitle")
            .setContentText("今日过关 ${st.passedCount}次(+${st.rewardGrantedMin}m) ｜ 点「提交验收」直接核验")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openMain)
            .addAction(Notification.Action.Builder(null, "📋 提交验收", verifyPi).build())
            .addAction(Notification.Action.Builder(null, "🔒 3m静默", silencePi).build())
            .addAction(Notification.Action.Builder(null, "🎙 Live", livePi).build())
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "fish-anchor-keeper"
        private const val SILENCE_CHANNEL_ID = "fish-anchor-silence-alert"
        private const val NOTIF_ID = 7700
        private const val SILENCE_ALERT_NOTIF_ID = 7702

        @Volatile var isRunning: Boolean = false
            private set
        @Volatile private var tts: TextToSpeech? = null
        @Volatile private var audioFocusReq: AudioFocusRequest? = null

        fun ensureRunning(context: Context) {
            val app = context.applicationContext ?: context
            val intent = Intent(app, AnchorKeeperService::class.java)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    app.startForegroundService(intent)
                } else {
                    app.startService(intent)
                }
            }
        }

        fun triggerScheduledSilenceNow(context: Context, reason: String) {
            val app = context.applicationContext ?: context
            AnchorStore.init(app)
            val cfg = AnchorStore.config(app)
            if (!cfg.lockEnabled) return
            val st = AnchorStore.runtime.state
            if (st != AnchorState.IDLE_STANDBY) return
            val nowElapsed = SystemClock.elapsedRealtime()
            val day = AnchorStore.todayKey()
            AnchorStore.flipRollSeed++
            AnchorStore.updateRuntime(app) { rt ->
                AnchorStateMachine.enterSilence3m(rt, nowElapsed, cfg, reason)
            }
            AnchorStore.updateLedger(app) { it.recordSilenceFlip(day) }
            KeepAliveWatchdog.scheduleNextSilenceAlarm(app)
            ShizukuFreezeController.freezeAll(app, reason)
            launchLockScreen(app, "", reason)
        }

        fun launchLockScreen(context: Context, blockedPkg: String, reason: String) {
            val app = context.applicationContext ?: context
            val i = Intent(app, AnchorLockActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra("blockedPackage", blockedPkg)
                putExtra("reason", reason)
            }
            val a11yOk = AnchorA11yService.instance?.launchIntent(i) == true
            val directOk = if (!a11yOk) runCatching { app.startActivity(i); true }.getOrDefault(false) else true
            if (!directOk) {
                postSilenceFullScreenFallback(app, i)
            }
        }

        private fun postSilenceFullScreenFallback(app: Context, intent: Intent) {
            runCatching {
                val nm = app.getSystemService(NotificationManager::class.java) ?: return
                if (nm.getNotificationChannel(SILENCE_CHANNEL_ID) == null) {
                    nm.createNotificationChannel(
                        NotificationChannel(SILENCE_CHANNEL_ID, "强制静默翻转强提示", NotificationManager.IMPORTANCE_HIGH).apply {
                            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                        },
                    )
                }
                val pi = PendingIntent.getActivity(app, SILENCE_ALERT_NOTIF_ID, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                val n = Notification.Builder(app, SILENCE_CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_stat_live)
                    .setContentTitle("🔒 强制静默清脑节点已触发")
                    .setContentText("点击进入 3 分钟静默翻转页")
                    .setCategory(Notification.CATEGORY_ALARM)
                    .setFullScreenIntent(pi, true)
                    .setContentIntent(pi)
                    .setAutoCancel(true)
                    .setTimeoutAfter(45_000L)
                    .build()
                nm.notify(SILENCE_ALERT_NOTIF_ID, n)
            }
        }

        fun silenceTtsAndReleaseFocus(context: Context) {
            runCatching { tts?.stop() }
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusReq?.let { runCatching { am.abandonAudioFocusRequest(it) } }
                audioFocusReq = null
            }
        }

        fun playKeepaliveNoFocus(context: Context, line: String) {
            val app = context.applicationContext ?: context
            if (line.isBlank()) return
            val speakBody = {
                val engine = tts
                if (engine != null) {
                    val attrs = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                    engine.setAudioAttributes(attrs)
                    engine.speak(line, TextToSpeech.QUEUE_FLUSH, null, "keepalive_${System.currentTimeMillis()}")
                }
            }
            if (tts == null) {
                tts = TextToSpeech(app) { status ->
                    if (status == TextToSpeech.SUCCESS) {
                        tts?.language = Locale.CHINESE
                        speakBody()
                    }
                }
            } else {
                speakBody()
            }
        }

        fun playHeadsetRecallChimeAndSpeak(context: Context, line: String) {
            val app = context.applicationContext ?: context
            runCatching {
                val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 55)
                tg.startTone(ToneGenerator.TONE_PROP_BEEP, 180)
                Handler(Looper.getMainLooper()).postDelayed({ runCatching { tg.release() } }, 350L)
            }
            val am = app.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && am != null) {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(attrs)
                    .build()
                audioFocusReq = req
                am.requestAudioFocus(req)
            }
            if (tts == null) {
                tts = TextToSpeech(app) { status ->
                    if (status == TextToSpeech.SUCCESS) {
                        tts?.language = Locale.CHINESE
                        speakNow(app, line)
                    }
                }
            } else {
                speakNow(app, line)
            }
        }

        private fun speakNow(app: Context, line: String) {
            val engine = tts ?: return
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit
                override fun onDone(utteranceId: String?) = silenceTtsAndReleaseFocus(app)
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) = silenceTtsAndReleaseFocus(app)
            })
            engine.speak(line, TextToSpeech.QUEUE_FLUSH, null, "headset_recall_${System.currentTimeMillis()}")
        }
    }
}
