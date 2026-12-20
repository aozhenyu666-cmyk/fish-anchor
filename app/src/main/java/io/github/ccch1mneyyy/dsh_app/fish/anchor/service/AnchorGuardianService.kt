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
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BrickConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BrickStateSnapshot
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchGovernor
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DualModeStrategistEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveCompanionEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MatterSchedulerEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MicroPingCheckinEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MicroPingScheduleInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.OffscreenBrickEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TestClock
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
                    val now = TestClock.nowMs(applicationContext)
                    NextPrefs.setLastUserActivityMs(applicationContext, now)
                    MatterSchedulerEngine.recomputeAllDecay(applicationContext, now)
                    EntertainmentFreezeController.autoFreezeIfWorkMode(applicationContext, "unlock")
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
        runCatching { EntertainmentFreezeController.autoFreezeIfWorkMode(applicationContext, "guardian_start") }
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
        val wallNow = System.currentTimeMillis()
        val now = TestClock.nowMs(app, wallNow)
        val speed = TestClock.speedMultiplier(app)
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val screenOff = pm?.isInteractive == false
        val policy = RuntimePolicyStore.load(app)
        val dayMode = RuntimePolicyStore.currentDayMode(app, now)
        val modality = NextPrefs.timeModality(app)
        val db = NextDb.get(app)
        val slot = db.getActiveSlot()
        val todayKey = NextDb.todayKey(now)

        if (slot.status != "RUNNING") {
            AnchorLiveNotifListener.flushSnoozedIntoChores(app)
        }

        if (modality == TimeModality.WORK) {
            EntertainmentFreezeController.autoFreezeIfWorkMode(app, "work_tick")
        }

        // 0. Continuous screen-on counter & Offscreen Brick state machine (runs even when screen off!)
        val brickCfg = BrickConfig(
            enabled = policy.offscreenBrickEnabled,
            continuousScreenOnMin = policy.brickScreenOnThresholdMin,
            brickDurationMin = policy.brickDurationMin,
            daytimeQuietSlotEnabled = policy.daytimeRandomQuietEnabled,
        )
        if (screenOff) {
            val offAt = NextPrefs.lastScreenOffAtMs(app).let {
                if (it <= 0L) { NextPrefs.setLastScreenOffAtMs(app, now); now } else it
            }
            if ((now - offAt) >= brickCfg.screenOffResetMin * 60_000L) {
                NextPrefs.setContinuousScreenOnSec(app, 0)
            }
        } else {
            NextPrefs.setLastScreenOffAtMs(app, 0L)
            if (!EnforcerGateActivity.isShowing && NextPrefs.brickEndsMs(app) <= 0L) {
                NextPrefs.setContinuousScreenOnSec(app, NextPrefs.continuousScreenOnSec(app) + 3 * speed)
            }
        }
        val brickState = BrickStateSnapshot(
            active = NextPrefs.brickEndsMs(app) > 0L,
            endsMs = NextPrefs.brickEndsMs(app),
            emergencyUsed = NextPrefs.brickEmergencyUsed(app),
            emergencyEndsMs = NextPrefs.brickEmergencyEndsMs(app),
            reason = NextPrefs.brickReason(app),
            continuousScreenOnSec = NextPrefs.continuousScreenOnSec(app),
            pendingAfterSlice = NextPrefs.brickPendingAfterSlice(app),
        )
        if (brickState.active && wallNow >= brickState.endsMs) {
            if (NextPrefs.brickReceiptLoggedForEndsMs(app) != brickState.endsMs) {
                NextPrefs.setBrickReceiptLoggedForEndsMs(app, brickState.endsMs)
                val durMin = brickCfg.brickDurationMin.coerceIn(5, 25)
                db.insertFragmentIgnoreDup(
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.data.FragmentRow(
                        id = "brk_${java.util.UUID.randomUUID().toString().take(8)}",
                        matterId = null,
                        source = "slot_receipt",
                        summary = "[OFFSCREEN_BRICK] 强制离屏完成 ${durMin}m",
                        rawContent = "DURATION_MIN:0\n${brickState.reason}",
                        isResolved = true,
                        createdMs = now,
                    ),
                )
            }
            NextPrefs.clearBrick(app)
            GrayscaleDetoxController.setGrayscale(app, false, "变砖结束")
            RefreezeAlarmReceiver.postNotification(app, 7211, "离屏静默已结束", "可以重新拿起手机，继续下一棒推进。", "p01")
        }

        val snap = LiveHardwareSensor.sample(app, wallNow)
        val cameraBusyNow = ProtectedAppPolicy.isCameraQrOrPermissionPackage(AnchorA11yService.latestFrontPackage)
        val brickActiveNow = NextPrefs.brickEndsMs(app) > wallNow

        // Sync hardware grayscale detox (grey-zone / brick / post-22:30 wind-down; color always restored for camera/pay/leisure)
        val isWindDown = DispatchGovernor.isWindDownOrCurfew(dayMode, now)
        GrayscaleDetoxController.syncForContext(
            context = app,
            frontPkg = AnchorA11yService.latestFrontPackage.orEmpty(),
            modality = modality,
            brickActive = brickActiveNow,
            isWindDown = isWindDown,
        )

        // 1. Check A11y broken or zombie-bound -> async self-heal first, then MODE_A11Y_REPAIR
        val a11yHealthy = AnchorA11yService.isEnabledInSettings(app) && AnchorA11yService.instance != null
        if (!screenOff && NextPrefs.a11yGuardEnabled(app) && !a11yHealthy) {
            A11ySelfHealer.attemptAutoHealIfCooledDown(app, wallNow)
            if (wallNow - lastGateMs > 90_000L && !EnforcerGateActivity.isShowing) {
                lastGateMs = wallNow
                EnforcerGateActivity.launchMode(app, EnforcerGateActivity.MODE_A11Y_REPAIR, reason = "无障碍守卫已断开，正在尝试后台自愈")
            }
            return
        }

        // 1b. Enforce active Offscreen Brick (unless inside the single 60s emergency hatch or call/camera)
        if (brickActiveNow) {
            val curState = BrickStateSnapshot(
                active = true,
                endsMs = NextPrefs.brickEndsMs(app),
                emergencyUsed = NextPrefs.brickEmergencyUsed(app),
                emergencyEndsMs = NextPrefs.brickEmergencyEndsMs(app),
                reason = NextPrefs.brickReason(app),
            )
            if (!screenOff && !snap.inPhoneCall && !cameraBusyNow && OffscreenBrickEngine.isBlockedNow(curState, wallNow) && !EnforcerGateActivity.isShowing) {
                lastGateMs = wallNow
                EnforcerGateActivity.launchMode(
                    app,
                    EnforcerGateActivity.MODE_OFFSCREEN_BRICK,
                    label = "强制离屏",
                    reason = curState.reason.ifBlank { "把手机扣在桌上，喝水 / 走动 / 拿纸笔" },
                )
            }
            return
        }

        // 1c. Evaluate new Offscreen Brick / daytime random quiet trigger
        val brickDec = OffscreenBrickEngine.evaluateTick(
            cfg = brickCfg,
            state = brickState,
            nowMs = now,
            dayKey = todayKey,
            daytimeQuietDoneToday = NextPrefs.daytimeQuietDoneDay(app) == todayKey,
            sliceRunning = slot.status == "RUNNING",
            inPhoneCall = snap.inPhoneCall,
            cameraInUse = cameraBusyNow,
            isLeisureMode = modality == TimeModality.LEISURE,
        )
        if (brickDec.deferAfterSlice && !brickState.pendingAfterSlice) {
            NextPrefs.setBrickPendingAfterSlice(app, true)
        } else if (brickDec.shouldAdvanceWarn && wallNow - NextPrefs.brickLastWarnMs(app) > 90_000L) {
            NextPrefs.setBrickLastWarnMs(app, wallNow)
            LiveSoftKeepaliveBanner.show(app, "随机静默预告", brickDec.reason)
        } else if (brickDec.shouldTrigger && !screenOff) {
            val durMs = TestClock.scaleDurationMs(app, brickDec.durationMin * 60_000L, minMs = 10_000L)
            val act = OffscreenBrickEngine.activateBrick(wallNow, durMs, brickDec.reason)
            NextPrefs.saveBrickSnapshot(app, act.endsMs, act.emergencyUsed, act.emergencyEndsMs, act.reason)
            NextPrefs.setContinuousScreenOnSec(app, 0)
            NextPrefs.setBrickPendingAfterSlice(app, false)
            if (brickDec.triggerKind == "DAYTIME_QUIET") NextPrefs.setDaytimeQuietDoneDay(app, todayKey)
            GrayscaleDetoxController.setGrayscale(app, true, "变砖离屏")
            lastGateMs = wallNow
            EnforcerGateActivity.launchMode(app, EnforcerGateActivity.MODE_OFFSCREEN_BRICK, label = "强制离屏", reason = brickDec.reason)
            return
        }

        // 2. Hard Night Curfew (23:30-06:30 Sun-Thu)
        if (!screenOff && DispatchGovernor.isHardCurfewLock(dayMode, now, policy.nightCurfewEnabled) &&
            modality != TimeModality.LEISURE && !AnchorA11yService.ownUiResumed && !EnforcerGateActivity.isShowing
        ) {
            if (wallNow - lastGateMs > 20_000L) {
                lastGateMs = wallNow
                EnforcerGateActivity.launchMode(app, EnforcerGateActivity.MODE_NIGHT_CURFEW, reason = "深夜护眠锁已生效，写 1 句明早首步书签并息屏。")
            }
            return
        }

        // 2b. 22:00 Mandatory Independent Photo+Text Diary Check-in
        if (!screenOff && DispatchGovernor.isDiaryCheckinRequiredNow(now, NextPrefs.diaryDoneDay(app) == todayKey, policy.diaryCheckinMinute) &&
            !AnchorA11yService.ownUiResumed && !EnforcerGateActivity.isShowing && wallNow - lastGateMs > 25 * 60_000L
        ) {
            lastGateMs = wallNow
            EnforcerGateActivity.launchMode(app, EnforcerGateActivity.MODE_DIARY_CHECKIN, label = "今朝日记", reason = "22:00 已到，拍 1 张独立新图 + 写 ≥15 字完成今日收口。")
            return
        }

        // 3. Hardware-verified Live drop enforcement (active LIVE_DESK slice OR optional all-day study window enforce) + DraftBaton 4m handoff check
        val baton = LiveCompanionEngine.evaluateDraftToLiveBaton(
            liveOnline = snap.liveOnline,
            continuousTextStreakSec = NextPrefs.geminiTextStreakSec(app),
        )
        if (!screenOff && (baton.shouldSoftNudge || baton.shouldForceLiveHandoff) &&
            AnchorA11yService.latestFrontPackage in ProtectedAppPolicy.REAL_GEMINI_INTERACTIVE_PACKAGES &&
            wallNow - NextPrefs.lastDraftBatonNudgeMs(app) >= 45_000L
        ) {
            NextPrefs.setLastDraftBatonNudgeMs(app, wallNow)
            LiveSoftKeepaliveBanner.show(app, baton.headline, baton.actionHint)
        }

        val activePassValid = now < NextPrefs.activePassUntilMs(app) && AnchorA11yService.latestFrontPackage == NextPrefs.activePassPkg(app)
        val sliceWatchLive = modality == TimeModality.WORK && slot.status == "RUNNING" && slot.postureMode == "LIVE_DESK"
        val allDayWatchLive = policy.allDayStudyLiveEnforce && modality == TimeModality.WORK && dayMode.isBusyWindow &&
            slot.postureMode != "SILENT_SINGLE_APP" && slot.postureMode != "OUTDOOR_VOICE" && !activePassValid
        val watchLive = sliceWatchLive || allDayWatchLive

        if (watchLive && !screenOff) {
            if (snap.liveOnline) {
                NextPrefs.setLiveOfflineSinceMs(app, 0L)
                LiveSoftKeepaliveBanner.dismiss(app)
            } else if (!AnchorA11yService.ownUiResumed) {
                val since = NextPrefs.liveOfflineSinceMs(app).let {
                    if (it <= 0L) { NextPrefs.setLiveOfflineSinceMs(app, wallNow); wallNow } else it
                }
                val offSec = ((wallNow - since) / 1000L).toInt()
                val elapsedStart = if (sliceWatchLive && slot.startedMs > 0L) ((wallNow - slot.startedMs) / 1000L).toInt() else 999
                val netDropElapsed = NextPrefs.lastNetDropMs(app).let { if (it > 0L) ((wallNow - it) / 1000L).toInt() else 999 }
                val dec = DispatchGovernor.shouldTriggerLiveGate(
                    offlineSec = offSec,
                    thresholdSec = policy.liveDropThresholdSec,
                    inPhoneCall = snap.inPhoneCall,
                    cameraInUse = cameraBusyNow,
                    screenOff = screenOff,
                    elapsedSinceStartSec = elapsedStart,
                    elapsedSinceNetDropSec = netDropElapsed,
                )
                if (dec.allowed && !EnforcerGateActivity.isShowing) {
                    LiveSoftKeepaliveBanner.dismiss(app)
                    lastGateMs = wallNow
                    EnforcerGateActivity.launchMode(
                        app,
                        mode = EnforcerGateActivity.MODE_LIVE_REQUIRED,
                        label = if (sliceWatchLive) slot.title.ifBlank { "当前主线" } else "学习段开启 Live",
                        reason = "${if (snap.ghostNotifSuspected) "检测到状态栏幽灵残留 · " else ""}硬件确认 Live 离线 ${offSec}s（阈值 ${policy.liveDropThresholdSec}s）",
                    )
                    return
                } else if (!dec.allowed && offSec in 1 until policy.liveDropThresholdSec) {
                    val rem = (policy.liveDropThresholdSec - offSec).coerceAtLeast(1)
                    LiveSoftKeepaliveBanner.show(app, "Live 离线倒数 ${rem}s", if (snap.ghostNotifSuspected) "硬件未检测到语音/投屏，请重连" else "点重连立即消警，0 罚扣")
                }
            }
        } else {
            NextPrefs.setLiveOfflineSinceMs(app, 0L)
            LiveSoftKeepaliveBanner.dismiss(app)
        }

        // 4. Battery-aware 15m diagnostic nudge & idle icebreaker (never shadowed by online Live!)
        val battIntent = runCatching { app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }.getOrNull()
        val battLv = battIntent?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, 100) ?: 100
        val battScale = (battIntent?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100) ?: 100).coerceAtLeast(1)
        val battPct = ((battLv * 100) / battScale).coerceIn(0, 100)
        val battStatus = battIntent?.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = battStatus == android.os.BatteryManager.BATTERY_STATUS_CHARGING || battStatus == android.os.BatteryManager.BATTERY_STATUS_FULL
        if (!isCharging && battPct in 1..15) return

        if (modality == TimeModality.WORK && dayMode.isBusyWindow && !AnchorA11yService.ownUiResumed && !EnforcerGateActivity.isShowing) {
            val lastProd = NextPrefs.lastProductiveWorkMs(app).let {
                if (it <= 0L) { NextPrefs.setLastProductiveWorkMs(app, now); now } else it
            }
            val top = db.listMatters(lane = "MAINLINE").maxByOrNull { it.decayScore }
            val dec = DispatchGovernor.shouldTriggerIdleIcebreaker(
                nowMs = now,
                lastActivityMs = lastProd,
                slotRunning = slot.status == "RUNNING",
                inWorkWindow = true,
                topMainlineDecayScore = top?.decayScore ?: 0.0,
                lastIcebreakerMs = NextPrefs.lastIcebreakerMs(app),
                screenOff = screenOff,
            )
            if (dec.allowed && top != null) {
                val idleMin = ((now - lastProd).coerceAtLeast(0L) / 60_000L).toInt()
                val idleDays = (now - top.lastTouchedMs).coerceAtLeast(0L).toDouble() / MatterSchedulerEngine.DAY_MS
                val nudge = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ContextNudgeEngine.evaluate(
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SensorSnapshot(
                        greySwitchCount45m = AnchorA11yService.recentGreySwitchCount45m(wallNow),
                        idleMinInStudy = idleMin,
                        completedSlotsToday = db.listTodayAchievements().size,
                        targetSlotsToday = policy.dailyTargetSlots,
                        topMainlineTitle = top.title,
                        topMainlineNextStep = top.nextStep.ifBlank { top.stage },
                        topMainlineIdleDays = idleDays,
                        batteryPct = battPct,
                        isCharging = isCharging,
                    ),
                    NextPrefs.coreMemoryBlock(app),
                )
                if (nudge.kind != "SILENT") {
                    NextPrefs.setLastIcebreakerMs(app, now)
                    lastGateMs = wallNow
                    val note = ObsidianSafSyncService.findRelatedNotes(app, top.title, 1).firstOrNull()?.title.orEmpty()
                    EnforcerGateActivity.launchMode(
                        app,
                        mode = EnforcerGateActivity.MODE_IDLE_ICEBREAKER,
                        matterId = top.id,
                        label = top.title,
                        reason = "${nudge.formatCompact()}${if (note.isNotBlank()) "\n关联笔记：$note" else ""}",
                    )
                    return
                }
            }

            // BUG-09 fix: initialize microPingLastPromptMs on first entry into study window instead of firing in 3 seconds!
            val lastMp = NextPrefs.microPingLastPromptMs(app)
            if (lastMp <= 0L) {
                NextPrefs.setMicroPingLastPromptMs(app, now)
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
            if (mpSched.shouldTriggerNow && now - lastMp >= gapMs) {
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
            .setContentTitle("伴生 · Next v27.4 守护中")
            .setContentText("硬件 Live 判真 · 自动冻结 · 离屏变砖")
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
