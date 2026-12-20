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
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import io.github.ccch1mneyyy.dsh_app.fish.anchor.R
import io.github.ccch1mneyyy.dsh_app.fish.anchor.YumaoApplication
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchGovernor
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DualModeStrategistEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveCompanionEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MatterSchedulerEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MicroPingCheckinEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MicroPingScheduleInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.TimeModality
import io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.LiveSoftKeepaliveBanner
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.EnforcerGateActivity
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.MainActivity

/**
 * Companion Next v27.1 foreground guardian:
 * - Polls `LiveHardwareSensor` every 3s during active LIVE_DESK slices.
 * - 0..thresholdSec (15s default / 30s): shows countdown banner; >= thresholdSec: launches `EnforcerGateActivity(MODE_LIVE_REQUIRED)`.
 * - Monitors 15m idle icebreaker (MAINLINE decay >= 50), night curfew, and A11y disconnect repair.
 */
class AnchorGuardianService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private var receiverRegistered = false
    private var lastGateMs = 0L

    private val unlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_USER_PRESENT) {
                runCatching {
                    val now = System.currentTimeMillis()
                    NextPrefs.setLastUserActivityMs(applicationContext, now)
                    MatterSchedulerEngine.recomputeAllDecay(applicationContext, now)
                }
            }
        }
    }

    private val guardianLoop = object : Runnable {
        override fun run() {
            runCatching { runGuardianTick() }
                .onFailure { YumaoApplication.recordThrowable(applicationContext, "guardian_tick", it) }
            main.postDelayed(this, 3_000L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        runCatching {
            val filter = IntentFilter(Intent.ACTION_USER_PRESENT)
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(unlockReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                registerReceiver(unlockReceiver, filter)
            }
            receiverRegistered = true
        }.onFailure {
            YumaoApplication.recordThrowable(applicationContext, "guardian_register", it)
        }
        runCatching { HomeWifiHookMonitor.register(this) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val started = runCatching {
            ensureChannel()
            val notif = buildNotification()
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIF_ID, notif)
            }
        }.onFailure {
            YumaoApplication.recordThrowable(applicationContext, "guardian_fgs", it)
        }.isSuccess
        if (!started) {
            runCatching { stopSelf() }
            return START_NOT_STICKY
        }
        main.removeCallbacks(guardianLoop)
        main.post(guardianLoop)
        return START_STICKY
    }

    override fun onDestroy() {
        main.removeCallbacks(guardianLoop)
        if (receiverRegistered) {
            runCatching { unregisterReceiver(unlockReceiver) }
            receiverRegistered = false
        }
        LiveSoftKeepaliveBanner.dismiss(this)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun runGuardianTick() {
        val app = applicationContext
        val now = System.currentTimeMillis()
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val screenOff = pm?.isInteractive == false
        val policy = RuntimePolicyStore.load(app)
        val dayMode = RuntimePolicyStore.currentDayMode(app, now)
        val modality = NextPrefs.timeModality(app)
        val db = NextDb.get(app)
        val slot = db.getActiveSlot()

        if (slot.status != "RUNNING") {
            AnchorLiveNotifListener.flushSnoozedIntoChores(app)
        }

        // 1. Check A11y broken -> MODE_A11Y_REPAIR
        if (!screenOff && NextPrefs.a11yGuardEnabled(app) && !AnchorA11yService.isEnabledInSettings(app)) {
            if (!A11ySelfHealer.attemptAutoHealIfCooledDown(app, now) && now - lastGateMs > 60_000L && !EnforcerGateActivity.isShowing) {
                lastGateMs = now
                EnforcerGateActivity.launchMode(app, EnforcerGateActivity.MODE_A11Y_REPAIR, reason = "无障碍守卫已断开且 Shizuku 未能自愈")
            }
            return
        }

        // 2. Hard Night Curfew (23:30-06:30 Sun-Thu)
        if (!screenOff && DispatchGovernor.isHardCurfewLock(dayMode, now, policy.nightCurfewEnabled) &&
            modality != TimeModality.LEISURE && !AnchorA11yService.ownUiResumed && !EnforcerGateActivity.isShowing
        ) {
            if (now - lastGateMs > 20_000L) {
                lastGateMs = now
                EnforcerGateActivity.launchMode(app, EnforcerGateActivity.MODE_NIGHT_CURFEW, reason = "深夜护眠锁已生效，写 1 句明早首步书签并息屏。")
            }
            return
        }

        // 2b. 22:00 Mandatory Independent Photo+Text Diary Check-in
        val todayKey = NextDb.todayKey(now)
        if (!screenOff && DispatchGovernor.isDiaryCheckinRequiredNow(now, NextPrefs.diaryDoneDay(app) == todayKey, policy.diaryCheckinMinute) &&
            !AnchorA11yService.ownUiResumed && !EnforcerGateActivity.isShowing && now - lastGateMs > 25 * 60_000L
        ) {
            lastGateMs = now
            EnforcerGateActivity.launchMode(app, EnforcerGateActivity.MODE_DIARY_CHECKIN, label = "今朝日记", reason = "22:00 已到，拍 1 张独立新图 + 写 ≥15 字完成今日收口。")
            return
        }

        // 3. Hardware-verified Live drop enforcement + DraftBaton 4m handoff check
        val snap = LiveHardwareSensor.sample(app, now)
        val baton = LiveCompanionEngine.evaluateDraftToLiveBaton(
            liveOnline = snap.liveOnline,
            continuousTextStreakSec = NextPrefs.geminiTextStreakSec(app),
        )
        if (!screenOff && (baton.shouldSoftNudge || baton.shouldForceLiveHandoff) &&
            AnchorA11yService.latestFrontPackage in ProtectedAppPolicy.REAL_GEMINI_INTERACTIVE_PACKAGES &&
            now - NextPrefs.lastDraftBatonNudgeMs(app) >= 45_000L
        ) {
            NextPrefs.setLastDraftBatonNudgeMs(app, now)
            LiveSoftKeepaliveBanner.show(app, baton.headline, baton.actionHint)
        }

        val watchLive = modality == TimeModality.WORK && slot.status == "RUNNING" && slot.postureMode == "LIVE_DESK"
        if (watchLive && !screenOff) {
            if (snap.liveOnline) {
                NextPrefs.setLiveOfflineSinceMs(app, 0L)
                LiveSoftKeepaliveBanner.dismiss(app)
            } else if (!AnchorA11yService.ownUiResumed) {
                val since = NextPrefs.liveOfflineSinceMs(app).let {
                    if (it <= 0L) { NextPrefs.setLiveOfflineSinceMs(app, now); now } else it
                }
                val offSec = ((now - since) / 1000L).toInt()
                val elapsedStart = if (slot.startedMs > 0L) ((now - slot.startedMs) / 1000L).toInt() else 999
                val netDropElapsed = NextPrefs.lastNetDropMs(app).let { if (it > 0L) ((now - it) / 1000L).toInt() else 999 }
                val cameraBusy = ProtectedAppPolicy.isCameraQrOrPermissionPackage(AnchorA11yService.latestFrontPackage)
                val dec = DispatchGovernor.shouldTriggerLiveGate(
                    offlineSec = offSec,
                    thresholdSec = policy.liveDropThresholdSec,
                    inPhoneCall = snap.inPhoneCall,
                    cameraInUse = cameraBusy,
                    screenOff = screenOff,
                    elapsedSinceStartSec = elapsedStart,
                    elapsedSinceNetDropSec = netDropElapsed,
                )
                if (dec.allowed && !EnforcerGateActivity.isShowing) {
                    LiveSoftKeepaliveBanner.dismiss(app)
                    lastGateMs = now
                    EnforcerGateActivity.launchMode(
                        app,
                        mode = EnforcerGateActivity.MODE_LIVE_REQUIRED,
                        label = slot.title.ifBlank { "当前主线" },
                        reason = "${if (snap.ghostNotifSuspected) "检测到状态栏幽灵残留 · " else ""}硬件确认 Live 离线 ${offSec}s（阈值 ${policy.liveDropThresholdSec}s）",
                    )
                } else if (!dec.allowed && offSec in 1 until policy.liveDropThresholdSec) {
                    val rem = (policy.liveDropThresholdSec - offSec).coerceAtLeast(1)
                    LiveSoftKeepaliveBanner.show(app, "Live 离线倒数 ${rem}s", if (snap.ghostNotifSuspected) "硬件未检测到语音/投屏，请重连" else "点重连立即消警，0 罚扣")
                }
            }
            return
        } else {
            NextPrefs.setLiveOfflineSinceMs(app, 0L)
            LiveSoftKeepaliveBanner.dismiss(app)
        }

        // 4. 15m idle icebreaker (decay >= 50) OR 12-22m MicroPing OR controlled random blind box
        if (modality == TimeModality.WORK && dayMode.isBusyWindow && !AnchorA11yService.ownUiResumed && !EnforcerGateActivity.isShowing) {
            val top = db.listMatters(lane = "MAINLINE").maxByOrNull { it.decayScore }
            val dec = DispatchGovernor.shouldTriggerIdleIcebreaker(
                nowMs = now,
                lastActivityMs = NextPrefs.lastUserActivityMs(app),
                slotRunning = slot.status == "RUNNING",
                inWorkWindow = true,
                topMainlineDecayScore = top?.decayScore ?: 0.0,
                lastIcebreakerMs = NextPrefs.lastIcebreakerMs(app),
                screenOff = screenOff,
            )
            if (dec.allowed && top != null) {
                NextPrefs.setLastIcebreakerMs(app, now)
                lastGateMs = now
                val note = ObsidianSafSyncService.findRelatedNotes(app, top.title, 1).firstOrNull()?.title.orEmpty()
                EnforcerGateActivity.launchMode(
                    app,
                    mode = EnforcerGateActivity.MODE_IDLE_ICEBREAKER,
                    matterId = top.id,
                    label = top.title,
                    reason = "主线衰减 ${top.decayScore} · 停手书签：${top.nextStep.ifBlank { top.stage.ifBlank { "推进 1 步" } }}${if (note.isNotBlank()) " · 笔记：$note" else ""}",
                )
                return
            }

            // Controlled random jitter MicroPing (12..22m) or BlindBox when idle outside slice/Live
            val mpSched = MicroPingCheckinEngine.evaluateSchedule(
                MicroPingScheduleInput(
                    enabled = true,
                    hardCurfewActive = false,
                    activeFocusRunning = slot.status == "RUNNING",
                    geminiLiveOnline = snap.liveOnline,
                    activeBreakRunning = now < NextPrefs.activePassUntilMs(app),
                    ownUiActive = AnchorA11yService.ownUiResumed,
                    screenInteractive = !screenOff,
                    inStudyWindow = dayMode.isBusyWindow,
                ),
                dayKey = todayKey,
                slotIndex = NextPrefs.microPingSlotIndex(app),
            )
            val gapMs = mpSched.nextDelayMin * 60_000L
            if (mpSched.shouldTriggerNow && now - NextPrefs.microPingLastPromptMs(app) >= gapMs) {
                NextPrefs.setMicroPingLastPromptMs(app, now)
                NextPrefs.bumpMicroPingSlotIndex(app)
                val dueFsrs = db.listDueFsrsFragments(now, 1).firstOrNull()
                val oldInbox = db.listFragments(onlyInbox = true, limit = 1).firstOrNull()
                val box = DualModeStrategistEngine.rollControlledBlindBox(
                    nowMs = now,
                    lastBoxMs = NextPrefs.lastBlindBoxMs(app),
                    dueFsrsCount = if (dueFsrs != null) 1 else 0,
                    dueFsrsSummary = dueFsrs?.summary.orEmpty(),
                    oldFragmentSummary = oldInbox?.summary.orEmpty(),
                    failStreak = top?.failStreak ?: 0,
                )
                if (box != null) {
                    NextPrefs.setLastBlindBoxMs(app, now)
                    EnforcerGateActivity.launchMode(app, EnforcerGateActivity.MODE_RANDOM_BOX, label = box.title, reason = box.prompt, matterId = box.kind)
                } else {
                    EnforcerGateActivity.launchMode(app, EnforcerGateActivity.MODE_MICRO_PING, label = "及时汇报", reason = "此刻正推进哪一步？写具体对象或题号（有效 +2 积分）")
                }
            }
        }
    }

    private fun ensureChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL_ID, "伴生后台守护", NotificationManager.IMPORTANCE_LOW))
        }
    }

    private fun buildNotification(): Notification {
        val pi = PendingIntent.getActivity(
            this,
            7101,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_live)
            .setContentTitle("伴生 · Next v27.1 守护中")
            .setContentText("硬件 Live 判真 · 三姿态围栏 · 衰减破冰")
            .setOngoing(true)
            .setContentIntent(pi)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "companion_next_guardian"
        private const val NOTIF_ID = 7101

        fun startIfEnabled(context: Context) {
            val app = context.applicationContext ?: context
            runCatching { app.startForegroundService(Intent(app, AnchorGuardianService::class.java)) }
        }
    }
}
