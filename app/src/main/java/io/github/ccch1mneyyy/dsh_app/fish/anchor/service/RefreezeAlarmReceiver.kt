package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.UserManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import io.github.ccch1mneyyy.dsh_app.fish.anchor.R
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BreakBankPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchOutcome
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FeaturePushStage
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveCardEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveCardKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.WindowOverlayGuard
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FeaturePushActivity
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.MainActivity
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.ProactivePopupActivity
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Exact alarm receiver for:
 * - `ACTION_REFREEZE_ALARM`: high-priority `setAlarmClock` expiry refreeze against OriginOS hibernation.
 * - `ACTION_MICRO_BLOCK_DONE`: audible chime + vibrate reminder when a 15/20m block ends (never locks screen).
 * - `ACTION_NIGHT_REMINDER`: gentle clickable 21:30 daily evening review notification.
 * - `BOOT_COMPLETED` / `MY_PACKAGE_REPLACED`: checks overdue refreeze and re-arms daily 21:30 reminder.
 */
class RefreezeAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val app = context.applicationContext ?: context
        val action = intent?.action.orEmpty()
        when (action) {
            ACTION_REFREEZE_ALARM -> {
                val pending = goAsync()
                val finished = AtomicBoolean(false)
                fun finishOnce() {
                    if (finished.compareAndSet(false, true)) {
                        runCatching { pending.finish() }
                    }
                }
                Handler(Looper.getMainLooper()).postDelayed({ finishOnce() }, 8_000L)
                val audit = UsageStatsCollector.auditActiveBreakHoppingSync(app)
                val breakLabel = YumaoPrefs.activeBreakLabel(app).ifBlank { "放风黑名单" }
                val prevPassType = YumaoPrefs.activePassType(app)
                val prevScoutingKeyword = YumaoPrefs.activeScoutingKeyword(app)
                var penaltyNote = ""
                if (audit != null && audit.violated && !YumaoPrefs.activeBreakPenaltyApplied(app)) {
                    YumaoPrefs.markActiveBreakPenaltyApplied(app)
                    val newBal = YumaoPrefs.addBreakBankMinutes(app, -audit.penaltyMin)
                    YumaoDb.get(app).saveMemory(
                        kind = "system_audit",
                        title = "⚠️ 放风结束审计扣款 -${audit.penaltyMin}m",
                        content = "${audit.reason} 余额剩余 ${newBal}m。",
                    )
                    YumaoDb.get(app).logDispatchEvent(
                        channel = "break_refreeze",
                        target = breakLabel,
                        outcome = DispatchOutcome.PENALIZED,
                        bankDeltaMin = -audit.penaltyMin,
                        verdictText = audit.reason,
                    )
                    penaltyNote = "\n⚠️ ${audit.reason}"
                } else {
                    YumaoDb.get(app).logDispatchEvent(
                        channel = "break_refreeze",
                        target = breakLabel,
                        outcome = DispatchOutcome.COMPLETED,
                        verdictText = "放风到期准时自动复冻",
                    )
                }
                YumaoPrefs.clearActiveBreakDeclaration(app)
                YumaoPrefs.setTempUnfreezeUntilWallMs(app, 0L)
                triggerGentleChimeAndVibrate(app)
                val pendingReceipt = YumaoPrefs.emergencyPendingReceiptLabel(app)
                if (pendingReceipt.isNotBlank()) {
                    WindowOverlayGuard.showEmergencyReceiptOverlay(app, pendingReceipt)
                } else if (prevPassType == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ScoutingPulseEngine.PASS_TYPE_SCOUTING) {
                    EntertainmentFreezeController.handleScoutingPulseExpiry(
                        app,
                        breakLabel,
                        prevScoutingKeyword,
                        System.currentTimeMillis(),
                    )
                } else if (YumaoPrefs.sanctuaryMode(app) != io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryEnforcementMode.OFF) {
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity.launchWithCard(
                        context = app,
                        cardCode = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryCardKind.WHEEL_IGNITE.code,
                        reason = "「$breakLabel」放风到点收回，拨转时之轮回到下一块动作",
                    )
                } else {
                    WindowOverlayGuard.forceTakeoverOnExpiry(app, breakLabel)
                }
                WindowOverlayGuard.showOrUpdateCapsule(app)
                EntertainmentFreezeController.freezeBlacklist(app, "alarm_expired_refreeze") { ok, _ ->
                    try {
                        val text = if (ok) {
                            "放风倒计时结束，已自动重新灰显挂起娱乐黑名单。$penaltyNote"
                        } else {
                            "放风已到点，但 Shizuku 离线未能自动复冻；点此查看详情或重连。$penaltyNote"
                        }
                        postNotification(app, NOTIF_REFREEZE_ID, "语锚 · 放风到期自动复冻", text)
                    } finally {
                        finishOnce()
                    }
                }
            }
            ACTION_MICRO_BLOCK_DONE -> {
                val label = YumaoPrefs.microBlockLabel(app).ifBlank { "微块计时" }
                val dur = YumaoPrefs.microBlockDurationMin(app)
                val wasActive = YumaoPrefs.microBlockEndWallMs(app) > 0L
                YumaoPrefs.clearMicroBlockState(app)
                YumaoPrefs.clearSessionCheckpointState(app)
                cancelSessionCheckpointAlarm(app)
                app.stopService(Intent(app, MicroBlockService::class.java))
                val reward = if (dur >= 40) BreakBankPolicy.REWARD_SESSION_45_MIN else BreakBankPolicy.REWARD_MICRO_15_20_MIN
                if (wasActive) {
                    YumaoPrefs.setPendingVerifyRequired(app, true)
                    YumaoPrefs.setPendingVerifyRewardMin(app, reward)
                    YumaoDb.get(app).logDispatchEvent(
                        channel = "focus_lock",
                        target = "${dur}m · $label",
                        outcome = DispatchOutcome.COMPLETED,
                        durationSec = dur * 60,
                        bankDeltaMin = 0,
                        verdictText = "到点待硬验收（核销后发放 +${reward}m）",
                    )
                }
                val newBal = YumaoPrefs.breakBankBalanceMin(app)
                val pm = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
                val interactive = pm?.isInteractive ?: true
                triggerGentleChimeAndVibrate(app)
                YumaoVoiceSpeaker.triggerAlertFeedback(app, longArrayOf(0L, 240L, 90L, 240L), toneLevel = 2)
                val verifyIntent = Intent(app, io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.VerificationSubmitActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                val quizOrVerifyActive = AnchorA11yService.verificationOrQuizShowing
                if (wasActive && interactive && !quizOrVerifyActive) {
                    runCatching { app.startActivity(verifyIntent) }
                        .onFailure {
                            postPopupNotification(
                                app,
                                "⏰ 切片到点待硬验收：$label",
                                "完成硬验收后发放 +${reward}m 存款（当前余 ${newBal}m）。",
                                verifyIntent,
                            )
                        }
                } else {
                    if (wasActive && !quizOrVerifyActive) {
                        YumaoPrefs.setPendingFeatureStage(app, FeaturePushStage.BREAK_BANK_VAULT.code)
                    }
                    if (wasActive && quizOrVerifyActive) {
                        Handler(Looper.getMainLooper()).post {
                            android.widget.Toast.makeText(
                                app,
                                "切片已到点：继续完成当前刷题即可直接核销",
                                android.widget.Toast.LENGTH_LONG,
                            ).show()
                        }
                    }
                    postPopupNotification(
                        app,
                        if (quizOrVerifyActive) "切片已到点：请先做完当前刷题" else "⏰ 催命哨到点待核销：$label",
                        "完成当前验收后领取 +${reward}m 存款（当前余 ${newBal}m）。",
                        verifyIntent,
                    )
                }
            }
            ACTION_SESSION_CHECKPOINT -> {
                val now = System.currentTimeMillis()
                val microEnd = YumaoPrefs.microBlockEndWallMs(app)
                val interval = YumaoPrefs.sessionCheckpointIntervalMin(app)
                if (microEnd > now + 60_000L && interval > 0) {
                    val doneCount = YumaoPrefs.sessionCheckpointsDone(app) + 1
                    val nextWall = now + interval * 60_000L
                    val hasAnother = nextWall < microEnd - 3 * 60_000L
                    YumaoPrefs.setSessionCheckpointState(app, interval, if (hasAnother) nextWall else 0L, doneCount)
                    if (hasAnother) {
                        scheduleSessionCheckpointAlarm(app, nextWall)
                    }
                    val pm = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
                    val interactive = pm?.isInteractive ?: true
                    val reason = "🎯 45m专注局 · 第 $doneCount 个 ${interval}m 短期目标验收"
                    YumaoDb.get(app).logDispatchEvent(
                        channel = "session_checkpoint",
                        target = "45m 第${doneCount}轮打点",
                        outcome = DispatchOutcome.DISPATCHED,
                        verdictText = reason,
                    )
                    triggerGentleChimeAndVibrate(app)
                    postPopupNotification(app, reason, "花 15 秒核对本段实推进度，马上接下一段！")
                    if (interactive && !AnchorA11yService.verificationOrQuizShowing) {
                        if (YumaoPrefs.sanctuaryMode(app) != io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryEnforcementMode.OFF) {
                            io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity.launchWithCard(
                                context = app,
                                cardCode = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryCardKind.VERIFY_RESULT_CHECK.code,
                                reason = reason,
                            )
                        } else if (canDrawOverlays(app)) {
                            runCatching {
                                app.startActivity(
                                    Intent(app, ProactivePopupActivity::class.java).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                        putExtra(ProactivePopupActivity.EXTRA_FORCE_KIND, ProactiveCardKind.CHECKPOINT_10M.name)
                                        putExtra(ProactivePopupActivity.EXTRA_TRIGGER_REASON, reason)
                                    },
                                )
                            }
                        }
                    }
                }
            }
            ACTION_NIGHT_REMINDER -> {
                TelemetryBlackbox.pushTodayToGitHubAsync(app, force = true)
                if (YumaoPrefs.nightReminderEnabled(app)) {
                    val alreadySettled = YumaoPrefs.lastEveningSettlementDay(app) == YumaoDb.todayKey()
                    if (!alreadySettled) {
                        val pm = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
                        val interactive = pm?.isInteractive ?: true
                        if (interactive) {
                            ProactivePushRouter.dispatchSmartPush(
                                app,
                                triggerReasonOverride = "21:30 晚间封账时间 · 30 秒锁好明早起手",
                                forceStage = FeaturePushStage.EVENING_SETTLEMENT,
                            )
                        } else {
                            YumaoPrefs.setPendingFeatureStage(app, FeaturePushStage.EVENING_SETTLEMENT.code)
                            val eveningIntent = Intent(app, FeaturePushActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                putExtra(FeaturePushActivity.EXTRA_STAGE, FeaturePushStage.EVENING_SETTLEMENT.code)
                                putExtra(FeaturePushActivity.EXTRA_TRIGGER_REASON, "21:30 晚间封账 · 30 秒锁好明早起手")
                            }
                            postPopupNotification(
                                app,
                                "🌙 21:30 晚间封账与明日锚定",
                                "点击用 30 秒设定明日精力档位与明早第 1 个 15m 起手动作（+5m 存款）。",
                                eveningIntent,
                            )
                        }
                    }
                    scheduleNextNightReminder(app)
                }
            }
            ACTION_PROACTIVE_POPUP -> {
                val now = System.currentTimeMillis()
                val pm = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
                val interactive = pm?.isInteractive ?: true
                val rules = YumaoDb.get(app).rulesMap()
                val microEnd = YumaoPrefs.microBlockEndWallMs(app)
                val breakEnd = YumaoPrefs.tempUnfreezeUntilWallMs(app)
                val suppressed = ProactiveCardEngine.shouldSuppressPopup(
                    nowWallMs = now,
                    microBlockEndWallMs = microEnd,
                    tempBreakEndWallMs = breakEnd,
                    screenInteractive = interactive,
                    rules = rules,
                )
                if (suppressed) {
                    val suppressedOnlyByScreenOff = !interactive && !ProactiveCardEngine.shouldSuppressPopup(
                        nowWallMs = now,
                        microBlockEndWallMs = microEnd,
                        tempBreakEndWallMs = breakEnd,
                        screenInteractive = true,
                        rules = rules,
                    )
                    if (suppressedOnlyByScreenOff) {
                        YumaoPrefs.setPendingProactivePopupWallMs(app, now)
                    }
                } else {
                    YumaoPrefs.setPendingProactivePopupWallMs(app, 0L)
                    ProactivePushRouter.dispatchSmartPush(app)
                }
                scheduleNextProactivePopup(app)
            }
            ACTION_DAY_PHASE_CHECKPOINT -> {
                val now = System.currentTimeMillis()
                performLogicalRolloverIfNeeded(app, now)
                val pm = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
                val interactive = pm?.isInteractive ?: true
                val phase = GeminiLiveProbe.resolveCurrentDayPhase(app, now)
                val focusActiveNow = YumaoPrefs.microBlockEndWallMs(app) > now
                val mutedNow = YumaoPrefs.globalSchedulerMutedUntilWallMs(app) > now
                if (interactive && !AnchorA11yService.ownUiResumed && !focusActiveNow && !AnchorA11yService.latestLiveOnline && !mutedNow) {
                    val useSanctuary = YumaoPrefs.sanctuaryMode(app) != io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryEnforcementMode.OFF
                    when (phase) {
                        io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayPhase.MIDDAY_RECALIBRATE -> {
                            if (useSanctuary) {
                                io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity.launchWithCard(
                                    context = app,
                                    cardCode = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryCardKind.LEGO_QUEUE_EDIT.code,
                                    reason = "午间重新对齐积木队列，保住下午前 2 槽起手",
                                )
                            } else if (WindowOverlayGuard.canRenderOverlay(app)) {
                                WindowOverlayGuard.showMiddayRecalibrateOverlay(app)
                            }
                        }
                        io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayPhase.EVENING_WRAP_UP -> {
                            if (useSanctuary) {
                                io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity.launchWithCard(
                                    context = app,
                                    cardCode = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryCardKind.DAY_JOURNAL_RESULT.code,
                                    reason = "晚间 10 秒封账：给今日精力打分并定明早第 1 步",
                                )
                            } else if (WindowOverlayGuard.canRenderOverlay(app)) {
                                WindowOverlayGuard.showEveningWrapUpOverlay(app)
                            }
                        }
                        else -> Unit
                    }
                }
                if (phase == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayPhase.BEDTIME_SHIELD) {
                    val calPhase = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = now }
                    val exemptWeekend = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine.isWeekendNightExempt(
                        dayOfWeek = calPhase.get(Calendar.DAY_OF_WEEK),
                        hourOfDay = calPhase.get(Calendar.HOUR_OF_DAY),
                        minuteOfHour = calPhase.get(Calendar.MINUTE),
                        policy = YumaoPrefs.nightCurfewPolicy(app),
                    )
                    if (!exemptWeekend) {
                        EntertainmentFreezeController.freezeBlacklist(app, "bedtime_shield_23h")
                    }
                }
                scheduleNextDayPhaseAlarm(app, now)
            }
            ACTION_DAY_WATCHDOG_TICK -> {
                val now = System.currentTimeMillis()
                performLogicalRolloverIfNeeded(app, now)
                if (YumaoPrefs.guardianEnabled(app) && !AnchorGuardianService.isRunning()) {
                    AnchorGuardianService.startIfEnabled(app)
                }
                if (YumaoPrefs.a11yGuardEnabled(app) && AnchorA11yService.instance == null) {
                    if (A11ySelfHealer.attemptAutoHealIfCooledDown(app, now)) {
                        TelemetryBlackbox.recordEvent(app, "a11y_self_heal_triggered")
                    }
                    if (!AnchorA11yService.isEnabledInSettings(app)) {
                        postNotification(
                            app,
                            7208,
                            "⚠️ 语锚无障碍服务已被系统关闭",
                            "OriginOS 后台限制可能关闭了无障碍权限；点此重新开启以恢复豆包免锁与随行视界保护。",
                        )
                    }
                }
                evaluateAndRemindAntiBypassIfNeeded(app, now)
                TailscaleBridgeClient.ensureSseStreamRunning(app)
                scheduleNextDayWatchdogTick(app, now)
            }
            ACTION_ESCALATION_TICK -> {
                val now = System.currentTimeMillis()
                val focusRunning = YumaoPrefs.microBlockEndWallMs(app) > now
                val legalYield = YumaoPrefs.manualYieldUntilWallMs(app) > now || YumaoPrefs.tempUnfreezeUntilWallMs(app) > now
                val wartime = YumaoPrefs.isForceStudyOverrideActive(app, now)
                val fastTest = YumaoPrefs.fastTestEscalationEnabled(app)
                val phase = GeminiLiveProbe.resolveCurrentDayPhase(app, now)
                val isStudyWin = wartime || (
                    phase != io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayPhase.BEDTIME_SHIELD &&
                        phase != io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayPhase.MIDDAY_BUFFER
                    )
                val pm = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
                val interactive = pm?.isInteractive ?: true
                val idleThresh = if (fastTest) 1 else io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveEscalatorEngine.IDLE_TRIGGER_MIN
                val s2Delay = if (fastTest) 1 else io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveEscalatorEngine.STAGE_2_DELAY_MIN
                val s3Delay = if (fastTest) 2 else io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveEscalatorEngine.STAGE_3_DELAY_MIN
                val dec = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveEscalatorEngine.evaluateEscalation(
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EscalationContext(
                        isStudyWindow = isStudyWin,
                        hasActiveFocusSlice = focusRunning,
                        hasLegalYield = legalYield,
                        idleSinceWallMs = YumaoPrefs.idleAnchorWallMs(app),
                        stage1FiredWallMs = YumaoPrefs.escalationStage1WallMs(app),
                        ignoredOrScreenOff = !interactive,
                        nowWallMs = now,
                        idleThresholdMin = idleThresh,
                        stage2DelayMin = s2Delay,
                        stage3DelayMin = s3Delay,
                    ),
                )
                if (dec.stage != io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EscalationStage.NONE) {
                    val s1Ms = YumaoPrefs.escalationStage1WallMs(app).let { if (it > 0L) it else now }
                    YumaoPrefs.setEscalationState(app, dec.stage.level, s1Ms)
                    if (dec.shouldFreezeNonEssential) {
                        EntertainmentFreezeController.freezeBlacklist(app, "escalation_stage3")
                    }
                    if (dec.shouldVibrateAndTts) {
                        triggerStrongEscalationAlert(app, dec.reason)
                    }
                    if (dec.shouldLaunchTakeover) {
                        triggerEscalationTakeover(app, dec.stage.level, dec.reason)
                    }
                    if (dec.stage != io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EscalationStage.STAGE_3_SHIZUKU_FREEZE) {
                        scheduleNextEscalationTick(app, now + (if (fastTest) 1L else 3L) * 60_000L)
                    }
                }
            }
            ACTION_STILL_WORKING_CHECK -> {
                val st = YumaoPrefs.stillWorkingCheckState(app)
                val now = System.currentTimeMillis()
                if (io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveEscalatorEngine.isStillWorkingCheckDue(st, now) &&
                    !AnchorA11yService.verificationOrQuizShowing &&
                    !AnchorLiveSignalSensor.isCameraOrQrProtectedSession(
                        AnchorA11yService.latestFrontPackage,
                        now,
                        YumaoPrefs.blacklistPackages(app),
                    )
                ) {
                    val task = st?.anchorTask.orEmpty().ifBlank { "既定起手动作" }
                    triggerGentleChimeAndVibrate(app)
                    if (YumaoPrefs.sanctuaryMode(app) != io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryEnforcementMode.OFF) {
                        io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity.launchWithCard(
                            context = app,
                            cardCode = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryCardKind.LOW_RESISTANCE_RESET.code,
                            reason = "5 分钟回马枪核查：是否还在推进「$task」？",
                        )
                    } else if (WindowOverlayGuard.canRenderOverlay(app)) {
                        WindowOverlayGuard.showStillWorkingCheckOverlay(app, task)
                    } else {
                        val pop = Intent(app, ProactivePopupActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            putExtra(ProactivePopupActivity.EXTRA_TRIGGER_REASON, "5分钟回马枪核查：$task")
                        }
                        postPopupNotification(app, "5分钟回马枪：是否还在推进「$task」？", "10秒说明实际进度（或书桌物理打卡）以防发呆回落。", pop)
                        runCatching { app.startActivity(pop) }
                    }
                }
            }
            ACTION_NIGHT_CURFEW_WARN -> {
                val now = System.currentTimeMillis()
                val calWarn = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = now }
                val exemptWarn = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine.isWeekendNightExempt(
                    dayOfWeek = calWarn.get(Calendar.DAY_OF_WEEK),
                    hourOfDay = calWarn.get(Calendar.HOUR_OF_DAY),
                    minuteOfHour = calWarn.get(Calendar.MINUTE),
                    policy = YumaoPrefs.nightCurfewPolicy(app),
                )
                if (!exemptWarn) {
                    EntertainmentFreezeController.freezeBlacklist(app, "night_curfew_warn")
                    val pm = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
                    val interactive = pm?.isInteractive ?: true
                    if (interactive && !AnchorA11yService.ownUiResumed && !io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity.isShowing) {
                        io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity.launchWithCard(
                            context = app,
                            cardCode = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryCardKind.DAY_JOURNAL_RESULT.code,
                            reason = "晚间收敛期已开启：已关闭刷题续命通道，请做完收尾并定好明早第 1 步",
                        )
                    }
                }
                scheduleNightCurfewAlarms(app, now)
            }
            ACTION_NIGHT_CURFEW_LOCK -> {
                val now = System.currentTimeMillis()
                val calLock = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = now }
                val exemptLock = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine.isWeekendNightExempt(
                    dayOfWeek = calLock.get(Calendar.DAY_OF_WEEK),
                    hourOfDay = calLock.get(Calendar.HOUR_OF_DAY),
                    minuteOfHour = calLock.get(Calendar.MINUTE),
                    policy = YumaoPrefs.nightCurfewPolicy(app),
                )
                if (!exemptLock) {
                    YumaoPrefs.setTempUnfreezeUntilWallMs(app, 0L)
                    YumaoPrefs.clearActiveBreakDeclaration(app)
                    cancelRefreezeAlarm(app)
                    EntertainmentFreezeController.freezeBlacklist(app, "night_hard_curfew")
                    triggerGentleChimeAndVibrate(app)
                    val pm = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
                    if (pm?.isInteractive != false && !AnchorA11yService.ownUiResumed) {
                        io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity.launchWithCard(
                            context = app,
                            cardCode = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryCardKind.BEDTIME_CURFEW.code,
                            reason = "深夜护眠铁律已激活：切断浏览器与临时放行，锁定明日第 1 步后休息",
                        )
                    }
                    postNotification(app, 7211, "🌙 语锚 · 深夜护眠铁律已锁定", "已自动收敛浏览器与非生存应用，明早 06:30 解锁。")
                }
                scheduleNightCurfewAlarms(app, now)
            }
            ACTION_MORNING_RITUAL_ALARM -> {
                val now = System.currentTimeMillis()
                val cfg = YumaoPrefs.morningRitualConfig(app).normalized()
                val logicalDay = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayLifecycleEngine.logicalDayKey(now)
                val doneToday = YumaoPrefs.morningRitualDoneLogicalDay(app) == logicalDay
                val calM = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = now }
                val dec = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MorningMetacognitionEngine.evaluateDue(
                    hourOfDay = calM.get(Calendar.HOUR_OF_DAY),
                    minuteOfHour = calM.get(Calendar.MINUTE),
                    doneToday = doneToday,
                    lastPromptWallMs = 0L,
                    nowWallMs = now,
                    config = cfg,
                )
                if (dec.dueNow && !AnchorA11yService.verificationOrQuizShowing && YumaoPrefs.microBlockEndWallMs(app) <= now) {
                    YumaoPrefs.setLastMorningRitualPromptWallMs(app, now)
                    val ritualIntent = Intent(app, io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.MorningRitualActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    }
                    postPopupNotification(app, dec.headline, dec.subtitle, ritualIntent)
                    val pm = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
                    val cameraBusyNow = AnchorLiveSignalSensor.isCameraOrQrProtectedSession(
                        AnchorA11yService.latestFrontPackage,
                        now,
                        YumaoPrefs.blacklistPackages(app),
                    )
                    if ((pm?.isInteractive != false) && !AnchorA11yService.ownUiResumed && !cameraBusyNow) {
                        runCatching { app.startActivity(ritualIntent) }
                    }
                }
                scheduleMorningRitualAlarms(app, now)
            }
            ACTION_DAILY_AUTOSTART_REFRESH -> {
                val pending = goAsync()
                val finished = AtomicBoolean(false)
                fun finishOnce() {
                    if (finished.compareAndSet(false, true)) {
                        runCatching { pending.finish() }
                    }
                }
                Handler(Looper.getMainLooper()).postDelayed({ finishOnce() }, 8_000L)
                Thread({
                    try {
                        val now = System.currentTimeMillis()
                        performDailyAutostartRefresh(app, "daily_alarm_0640", force = true)
                        evaluateAndRemindAntiBypassIfNeeded(app, now)
                    } finally {
                        finishOnce()
                    }
                }, "YumaoDailyAutostart").start()
            }
            ACTION_MICRO_PING_10M -> {
                val now = System.currentTimeMillis()
                val pm = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
                val interactive = pm?.isInteractive ?: true
                val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = now }
                val curfewStage = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine.resolveStage(
                    hourOfDay = cal.get(Calendar.HOUR_OF_DAY),
                    minuteOfHour = cal.get(Calendar.MINUTE),
                    policy = YumaoPrefs.nightCurfewPolicy(app),
                    dayOfWeek = cal.get(Calendar.DAY_OF_WEEK),
                )
                val dec = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MicroPingCheckinEngine.evaluateSchedule(
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MicroPingScheduleInput(
                        enabled = YumaoPrefs.microPing10mEnabled(app),
                        curfewStage = curfewStage,
                        activeFocusRunning = YumaoPrefs.microBlockEndWallMs(app) > now,
                        geminiLiveOnline = AnchorA11yService.latestLiveOnline,
                        activeBreakRunning = YumaoPrefs.tempUnfreezeUntilWallMs(app) > now,
                        ownUiActive = AnchorA11yService.ownUiResumed ||
                            AnchorA11yService.verificationOrQuizShowing ||
                            io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity.isShowing,
                        screenInteractive = interactive,
                    ),
                )
                if (dec.shouldTriggerNow) {
                    val inbox = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.WechatNotifAggregatorEngine.decodeList(
                        YumaoPrefs.aggregatedNotifInboxJson(app),
                    )
                    val summary = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.WechatNotifAggregatorEngine.summarize(inbox)
                    val bucket = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MicroPingCheckinEngine.hourBucketKey(now)
                    val hourCnt = YumaoPrefs.microPingHourlyEarnedCount(app, bucket)
                    val highTag = if (summary.unreadHighCount > 0) " · ${summary.unreadHighCount} 条高优消息待处理" else ""
                    val title = "💬 10m 微步呼叫 (+1m)$highTag"
                    val sub = "回 1 句真实进展秒攒 +1m 娱乐时长（本小时 $hourCnt/${io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MicroPingCheckinEngine.MAX_EARNED_MIN_PER_HOUR}m）。"
                    val hubIntent = Intent(app, io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.PlanningIntelHubActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        putExtra(io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.PlanningIntelHubActivity.EXTRA_FROM_PING_ALARM, true)
                    }
                    postNotificationWithIntent(app, NOTIF_MICRO_PING_ID, title, sub, hubIntent)
                    TelemetryBlackbox.recordEvent(app, "micro_ping_10m_fired")
                    if (!AnchorLiveSignalSensor.isCameraOrQrProtectedSession(
                            AnchorA11yService.latestFrontPackage,
                            now,
                            YumaoPrefs.blacklistPackages(app),
                        )
                    ) {
                        runCatching { app.startActivity(hubIntent) }
                    }
                } else {
                    TelemetryBlackbox.recordEvent(app, "micro_ping_10m_skip_${dec.reasonCode}")
                }
                scheduleNextMicroPing10m(app, now)
            }
            ACTION_GUARDIAN_REVIVE -> {
                val now = System.currentTimeMillis()
                if (isDeviceUserUnlocked(app) && YumaoPrefs.guardianEnabled(app)) {
                    AnchorGuardianService.startIfEnabled(app)
                    A11ySelfHealer.attemptAutoHealIfCooledDown(app, now)
                    TailscaleBridgeClient.ensureSseStreamRunning(app)
                }
            }
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_USER_UNLOCKED,
            ACTION_QUICKBOOT_POWERON,
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                if (!isDeviceUserUnlocked(app)) {
                    return
                }
                val now = System.currentTimeMillis()
                performLogicalRolloverIfNeeded(app, now)
                EntertainmentFreezeController.checkAndEnforceOverdueRefreeze(app)
                if (YumaoPrefs.nightReminderEnabled(app)) {
                    scheduleNextNightReminder(app)
                }
                scheduleNextProactivePopup(app)
                scheduleNextDayPhaseAlarm(app, now)
                scheduleNextDayWatchdogTick(app, now)
                AnchorGuardianService.startIfEnabled(app)
                A11ySelfHealer.attemptAutoHealIfCooledDown(app, now)
                YumaoKeepAliveJobService.schedulePersistedWatchdog(app)
                scheduleNightCurfewAlarms(app, now)
                scheduleMorningRitualAlarms(app, now)
                scheduleDailyAutostartRefreshAlarm(app, now)
                scheduleNextMicroPing10m(app, now)
                TailscaleBridgeClient.ensureSseStreamRunning(app)
                TailscaleBridgeClient.autoSyncIfEnabled(app)
            }
        }
    }

    companion object {
        const val ACTION_REFREEZE_ALARM = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_REFREEZE_ALARM"
        const val ACTION_NIGHT_REMINDER = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_NIGHT_REMINDER"
        const val ACTION_MICRO_BLOCK_DONE = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_MICRO_BLOCK_DONE"
        const val ACTION_PROACTIVE_POPUP = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_PROACTIVE_POPUP"
        const val ACTION_SESSION_CHECKPOINT = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_SESSION_CHECKPOINT"
        const val ACTION_DAY_PHASE_CHECKPOINT = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_DAY_PHASE_CHECKPOINT"
        const val ACTION_DAY_WATCHDOG_TICK = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_DAY_WATCHDOG_TICK"
        const val ACTION_ESCALATION_TICK = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_ESCALATION_TICK"
        const val ACTION_STILL_WORKING_CHECK = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_STILL_WORKING_CHECK"
        const val ACTION_GUARDIAN_REVIVE = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_GUARDIAN_REVIVE"
        const val ACTION_NIGHT_CURFEW_WARN = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_NIGHT_CURFEW_WARN"
        const val ACTION_NIGHT_CURFEW_LOCK = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_NIGHT_CURFEW_LOCK"
        const val ACTION_MORNING_RITUAL_ALARM = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_MORNING_RITUAL_ALARM"
        const val ACTION_DAILY_AUTOSTART_REFRESH = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_DAILY_AUTOSTART_REFRESH"
        const val ACTION_MICRO_PING_10M = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_MICRO_PING_10M"
        const val ACTION_QUICKBOOT_POWERON = "android.intent.action.QUICKBOOT_POWERON"

        private const val CHANNEL_ID = "yumao_v7_alerts"
        private const val REQ_REFREEZE = 7101
        private const val REQ_NIGHT = 7102
        private const val REQ_MICRO_DONE = 7103
        private const val REQ_PROACTIVE_POPUP = 7104
        private const val REQ_SESSION_CHECKPOINT = 7105
        private const val REQ_DAY_PHASE = 7106
        private const val REQ_DAY_WATCHDOG = 7107
        private const val REQ_ESCALATION_TICK = 7108
        private const val REQ_STILL_WORKING = 7109
        private const val REQ_GUARDIAN_REVIVE = 7110
        private const val REQ_NIGHT_CURFEW_WARN = 7111
        private const val REQ_NIGHT_CURFEW_LOCK = 7112
        private const val REQ_MORNING_RITUAL = 7113
        private const val REQ_DAILY_AUTOSTART = 7114
        private const val REQ_MICRO_PING_10M = 7115

        fun isDeviceUserUnlocked(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return true
            val um = context.getSystemService(Context.USER_SERVICE) as? UserManager ?: return true
            return runCatching { um.isUserUnlocked }.getOrDefault(true)
        }
        private const val NOTIF_REFREEZE_ID = 7201
        private const val NOTIF_NIGHT_ID = 7202
        private const val NOTIF_MICRO_DONE_ID = 7203
        private const val NOTIF_PROACTIVE_ID = 7204
        private const val NOTIF_ANTI_BYPASS_ID = 7214
        private const val NOTIF_DAILY_AUTOSTART_ID = 7215
        private const val NOTIF_MICRO_PING_ID = 7216

        fun performLogicalRolloverIfNeeded(context: Context, nowMs: Long = System.currentTimeMillis()) {
            val app = context.applicationContext ?: context
            val logicalDay = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayLifecycleEngine.logicalDayKey(nowMs)
            val prev = YumaoPrefs.lastLogicalRolloverDay(app)
            if (prev == logicalDay) return
            YumaoPrefs.setLastLogicalRolloverDay(app, logicalDay)
            val db = YumaoDb.get(app)
            db.cleanupLegacyPollutedFragmentsAndColdLogs(keepDays = 30)
            db.archiveExpiredOpenSlices(logicalDay)
            // V21.2 fix: 跨越 04:00 逻辑日时强制用昨日预设的 tomorrowFirstStep 替换今日 12 字焦点（无预设则清空，不再永久残留昨天旧任务）
            val camp = db.activeCampaign()
            val nextSeed = if (camp.tomorrowFirstStep.isNotBlank()) {
                io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EmergencyPolicyAndReports.buildShortAnchor12(camp.tomorrowFirstStep)
            } else {
                ""
            }
            YumaoPrefs.setPinnedFocusAnchor12(app, nextSeed)
            YumaoPrefs.setActiveDynamicContractJson(app, "")
            YumaoPrefs.setAiUnverifiedStreakSec(app, 0)
            YumaoPrefs.setL0RecoveryUntilWallMs(app, 0L)
            YumaoPrefs.setConsecutiveVerifyFailCount(app, 0)
            val delayedUnlock = YumaoPrefs.pendingDelayedUnlockWallMs(app)
            if (delayedUnlock > 0L && nowMs >= delayedUnlock) {
                YumaoPrefs.setPendingDelayedUnlockWallMs(app, 0L)
                YumaoPrefs.setMaintenanceWindowUntilWallMs(app, nowMs + 10 * 60_000L)
            }
            scheduleMorningRitualAlarms(app, nowMs)
            scheduleDailyAutostartRefreshAlarm(app, nowMs)
        }

        fun scheduleNextDayPhaseAlarm(context: Context, nowMs: Long = System.currentTimeMillis()) {
            val app = context.applicationContext ?: context
            val tz = TimeZone.getTimeZone("Asia/Shanghai")
            val checkpoints = listOf(4 to 0, 7 to 30, 13 to 45, 21 to 30, 23 to 0)
            var nextWall = Long.MAX_VALUE
            for (dayOffset in 0..1) {
                for ((h, m) in checkpoints) {
                    val c = Calendar.getInstance(tz).apply {
                        timeInMillis = nowMs
                        add(Calendar.DAY_OF_MONTH, dayOffset)
                        set(Calendar.HOUR_OF_DAY, h)
                        set(Calendar.MINUTE, m)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    if (c.timeInMillis > nowMs + 10_000L && c.timeInMillis < nextWall) {
                        nextWall = c.timeInMillis
                    }
                }
            }
            if (nextWall == Long.MAX_VALUE) return
            val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val pi = pendingIntentFor(app, ACTION_DAY_PHASE_CHECKPOINT, REQ_DAY_PHASE)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && canScheduleExactAlarms(app)) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextWall, pi)
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextWall, pi)
                } else {
                    am.set(AlarmManager.RTC_WAKEUP, nextWall, pi)
                }
            }
        }

        fun scheduleNextDayWatchdogTick(context: Context, nowMs: Long = System.currentTimeMillis()) {
            val app = context.applicationContext ?: context
            val targetWall = nowMs + 30 * 60_000L
            val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val pi = pendingIntentFor(app, ACTION_DAY_WATCHDOG_TICK, REQ_DAY_WATCHDOG)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && canScheduleExactAlarms(app)) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, targetWall, pi)
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, targetWall, pi)
                } else {
                    am.set(AlarmManager.RTC_WAKEUP, targetWall, pi)
                }
            }
        }

        fun scheduleGuardianRevive(context: Context, delayMs: Long = 3_500L) {
            val app = context.applicationContext ?: context
            val targetWall = System.currentTimeMillis() + delayMs.coerceIn(1_500L, 30_000L)
            val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val pi = pendingIntentFor(app, ACTION_GUARDIAN_REVIVE, REQ_GUARDIAN_REVIVE)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && canScheduleExactAlarms(app)) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, targetWall, pi)
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, targetWall, pi)
                } else {
                    am.set(AlarmManager.RTC_WAKEUP, targetWall, pi)
                }
            }
        }

        fun scheduleNextEscalationTick(context: Context, triggerAtWallMs: Long) {
            val app = context.applicationContext ?: context
            scheduleAlarmClockInternal(app, triggerAtWallMs, pendingIntentFor(app, ACTION_ESCALATION_TICK, REQ_ESCALATION_TICK))
        }

        fun cancelEscalationTick(context: Context) {
            val app = context.applicationContext ?: context
            val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            runCatching { am.cancel(pendingIntentFor(app, ACTION_ESCALATION_TICK, REQ_ESCALATION_TICK)) }
        }

        fun scheduleStillWorkingCheckAlarm(context: Context, anchorTask: String, nowMs: Long = System.currentTimeMillis()) {
            val app = context.applicationContext ?: context
            val st = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveEscalatorEngine.armStillWorkingCheck(anchorTask, nowMs)
            YumaoPrefs.setStillWorkingCheckState(app, st)
            scheduleAlarmClockInternal(app, st.dueAtWallMs, pendingIntentFor(app, ACTION_STILL_WORKING_CHECK, REQ_STILL_WORKING))
        }

        fun triggerStrongEscalationAlert(context: Context, reason: String) {
            val app = context.applicationContext ?: context
            runCatching {
                val vib = if (Build.VERSION.SDK_INT >= 31) {
                    (app.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    app.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                }
                if (vib != null && vib.hasVibrator()) {
                    vib.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 350, 150, 420, 150, 480), -1))
                }
            }
            YumaoVoiceSpeaker.speak(app, reason, forceEvenIfQuiet = true)
        }

        fun triggerEscalationTakeover(context: Context, stageLevel: Int, reason: String) {
            val app = context.applicationContext ?: context
            val popIntent = Intent(app, ProactivePopupActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(ProactivePopupActivity.EXTRA_TRIGGER_REASON, reason)
                putExtra(ProactivePopupActivity.EXTRA_ESCALATION_STAGE, stageLevel)
            }
            postPopupNotification(
                app,
                "语锚 S$stageLevel 强主动接管",
                reason,
                popIntent,
            )
            if (AnchorLiveSignalSensor.isCameraOrQrProtectedSession(
                    AnchorA11yService.latestFrontPackage,
                    blacklistPackages = YumaoPrefs.blacklistPackages(app),
                )
            ) {
                return
            }
            val (ready, _) = ShizukuProbeClient.checkStatus()
            val sanctuaryEnabled = YumaoPrefs.sanctuaryMode(app) != io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryEnforcementMode.OFF
            if (ready) {
                Thread({
                    runCatching {
                        val targetActivity = if (sanctuaryEnabled) {
                            io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity::class.java.name
                        } else {
                            ProactivePopupActivity::class.java.name
                        }
                        val cmd = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveEscalatorEngine.buildShizukuAmStartTakeoverCmd(
                            app.packageName,
                            targetActivity,
                            stageLevel,
                        )
                        ShizukuProbeClient.runShellCommand(app, cmd)
                    }
                }, "YumaoEscAmStart").apply { isDaemon = true }.start()
            }
            YumaoPrefs.setMandatoryTakeoverPending(app, true)
            Handler(Looper.getMainLooper()).post {
                val mode = YumaoPrefs.sanctuaryMode(app)
                if (mode != io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryEnforcementMode.OFF) {
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity.launchMandatoryTakeover(
                        context = app,
                        stageLevel = stageLevel,
                        reason = reason,
                    )
                } else {
                    val idleModeLaunch = !io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.LiveEnforcerGateActivity.isShowing
                    if (idleModeLaunch) {
                        io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.LiveEnforcerGateActivity.launchIdleIcebreaker(
                            context = app,
                            stageLevel = stageLevel,
                            reason = reason,
                        )
                    } else {
                        runCatching { app.startActivity(popIntent) }
                    }
                }
            }
        }

        fun canDrawOverlays(context: Context): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)

        fun openOverlaySettings(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}"),
                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                runCatching { context.startActivity(intent) }
            }
        }

        fun openAppDetailsSettings(context: Context) {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}"),
            ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            runCatching { context.startActivity(intent) }
        }

        fun cancelPopupNotification(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            runCatching { nm.cancel(NOTIF_PROACTIVE_ID) }
        }

        fun scheduleNextProactivePopup(context: Context, overrideDelayMin: Int? = null) {
            val app = context.applicationContext ?: context
            val rules = YumaoDb.get(app).rulesMap()
            if (io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GovernanceRules.resolveInt(
                    rules,
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GovernanceRules.KEY_PROACTIVE_ENABLED,
                    1,
                ) == 0
            ) {
                cancelProactivePopup(app)
                return
            }
            val now = System.currentTimeMillis()
            val targetWall = ProactiveCardEngine.computeNextPopupWallMs(now, rules, overrideDelayMin = overrideDelayMin)
            YumaoPrefs.setNextProactivePopupWallMs(app, targetWall)
            val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val pi = pendingIntentFor(app, ACTION_PROACTIVE_POPUP, REQ_PROACTIVE_POPUP)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && canScheduleExactAlarms(app)) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, targetWall, pi)
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, targetWall, pi)
                } else {
                    am.set(AlarmManager.RTC_WAKEUP, targetWall, pi)
                }
            }.onFailure {
                runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, targetWall, pi)
                    } else {
                        am.set(AlarmManager.RTC_WAKEUP, targetWall, pi)
                    }
                }
            }
        }

        fun cancelProactivePopup(context: Context) {
            val app = context.applicationContext ?: context
            YumaoPrefs.setNextProactivePopupWallMs(app, 0L)
            val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            runCatching { am.cancel(pendingIntentFor(app, ACTION_PROACTIVE_POPUP, REQ_PROACTIVE_POPUP)) }
        }

        fun canScheduleExactAlarms(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < 31) return true
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
            return runCatching { am.canScheduleExactAlarms() }.getOrDefault(false)
        }

        fun openExactAlarmSettings(context: Context) {
            if (Build.VERSION.SDK_INT >= 31) {
                val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { context.startActivity(intent) }
            }
        }

        fun scheduleRefreezeAlarm(context: Context, triggerAtWallMs: Long) {
            val app = context.applicationContext ?: context
            scheduleAlarmClockInternal(app, triggerAtWallMs, pendingIntentFor(app, ACTION_REFREEZE_ALARM, REQ_REFREEZE))
        }

        fun cancelRefreezeAlarm(context: Context) {
            val app = context.applicationContext ?: context
            val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            runCatching { am.cancel(pendingIntentFor(app, ACTION_REFREEZE_ALARM, REQ_REFREEZE)) }
        }

        fun scheduleMicroBlockAlarm(context: Context, triggerAtWallMs: Long) {
            val app = context.applicationContext ?: context
            scheduleAlarmClockInternal(app, triggerAtWallMs, pendingIntentFor(app, ACTION_MICRO_BLOCK_DONE, REQ_MICRO_DONE))
        }

        fun cancelMicroBlockAlarm(context: Context) {
            val app = context.applicationContext ?: context
            val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            runCatching { am.cancel(pendingIntentFor(app, ACTION_MICRO_BLOCK_DONE, REQ_MICRO_DONE)) }
        }

        fun scheduleSessionCheckpointAlarm(context: Context, triggerAtWallMs: Long) {
            val app = context.applicationContext ?: context
            val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val pi = pendingIntentFor(app, ACTION_SESSION_CHECKPOINT, REQ_SESSION_CHECKPOINT)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && canScheduleExactAlarms(app)) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtWallMs, pi)
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtWallMs, pi)
                } else {
                    am.set(AlarmManager.RTC_WAKEUP, triggerAtWallMs, pi)
                }
            }
        }

        fun cancelSessionCheckpointAlarm(context: Context) {
            val app = context.applicationContext ?: context
            val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            runCatching { am.cancel(pendingIntentFor(app, ACTION_SESSION_CHECKPOINT, REQ_SESSION_CHECKPOINT)) }
        }

        fun scheduleNextNightReminder(context: Context) {
            val app = context.applicationContext ?: context
            if (!YumaoPrefs.nightReminderEnabled(app)) {
                cancelNightReminder(app)
                return
            }
            val now = System.currentTimeMillis()
            val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply {
                timeInMillis = now
                set(Calendar.HOUR_OF_DAY, 21)
                set(Calendar.MINUTE, 30)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= now + 5_000L) add(Calendar.DAY_OF_MONTH, 1)
            }
            val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val pi = pendingIntentFor(app, ACTION_NIGHT_REMINDER, REQ_NIGHT)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
                } else {
                    am.set(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
                }
            }
        }

        fun cancelNightReminder(context: Context) {
            val app = context.applicationContext ?: context
            val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            runCatching { am.cancel(pendingIntentFor(app, ACTION_NIGHT_REMINDER, REQ_NIGHT)) }
        }

        fun scheduleNightCurfewAlarms(context: Context, nowMs: Long = System.currentTimeMillis()) {
            val app = context.applicationContext ?: context
            val policy = YumaoPrefs.nightCurfewPolicy(app).normalized()
            val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val piWarn = pendingIntentFor(app, ACTION_NIGHT_CURFEW_WARN, REQ_NIGHT_CURFEW_WARN)
            val piLock = pendingIntentFor(app, ACTION_NIGHT_CURFEW_LOCK, REQ_NIGHT_CURFEW_LOCK)
            if (!policy.enabled) {
                runCatching { am.cancel(piWarn) }
                runCatching { am.cancel(piLock) }
                return
            }
            val tz = TimeZone.getTimeZone("Asia/Shanghai")
            fun nextWallFor(minOfDay: Int): Long {
                val c = Calendar.getInstance(tz).apply {
                    timeInMillis = nowMs
                    set(Calendar.HOUR_OF_DAY, minOfDay / 60)
                    set(Calendar.MINUTE, minOfDay % 60)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                    if (timeInMillis <= nowMs + 5_000L) add(Calendar.DAY_OF_MONTH, 1)
                }
                return c.timeInMillis
            }
            val warnWall = nextWallFor(policy.windDownStartMinuteOfDay)
            val lockWall = nextWallFor(policy.hardLockStartMinuteOfDay)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && canScheduleExactAlarms(app)) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, warnWall, piWarn)
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, lockWall, piLock)
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, warnWall, piWarn)
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, lockWall, piLock)
                } else {
                    am.set(AlarmManager.RTC_WAKEUP, warnWall, piWarn)
                    am.set(AlarmManager.RTC_WAKEUP, lockWall, piLock)
                }
            }
        }

        fun scheduleMorningRitualAlarms(context: Context, nowMs: Long = System.currentTimeMillis()) {
            val app = context.applicationContext ?: context
            val cfg = YumaoPrefs.morningRitualConfig(app).normalized()
            val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val pi = pendingIntentFor(app, ACTION_MORNING_RITUAL_ALARM, REQ_MORNING_RITUAL)
            if (!cfg.enabled) {
                runCatching { am.cancel(pi) }
                return
            }
            val tz = TimeZone.getTimeZone("Asia/Shanghai")
            val slots = listOf(7 * 60 + 45, cfg.deadlineMinuteOfDay).distinct().sorted()
            var nextWall = Long.MAX_VALUE
            for (dayOffset in 0..1) {
                for (minOfDay in slots) {
                    val c = Calendar.getInstance(tz).apply {
                        timeInMillis = nowMs
                        add(Calendar.DAY_OF_MONTH, dayOffset)
                        set(Calendar.HOUR_OF_DAY, minOfDay / 60)
                        set(Calendar.MINUTE, minOfDay % 60)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    if (c.timeInMillis > nowMs + 10_000L && c.timeInMillis < nextWall) {
                        nextWall = c.timeInMillis
                    }
                }
            }
            if (nextWall == Long.MAX_VALUE) return
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && canScheduleExactAlarms(app)) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextWall, pi)
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextWall, pi)
                } else {
                    am.set(AlarmManager.RTC_WAKEUP, nextWall, pi)
                }
            }
        }

        fun scheduleDailyAutostartRefreshAlarm(context: Context, nowMs: Long = System.currentTimeMillis()) {
            val app = context.applicationContext ?: context
            val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val pi = pendingIntentFor(app, ACTION_DAILY_AUTOSTART_REFRESH, REQ_DAILY_AUTOSTART)
            val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply {
                timeInMillis = nowMs
                set(Calendar.HOUR_OF_DAY, 6)
                set(Calendar.MINUTE, 40)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= nowMs + 10_000L) add(Calendar.DAY_OF_MONTH, 1)
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && canScheduleExactAlarms(app)) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
                } else {
                    am.set(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
                }
            }
        }

        fun scheduleNextMicroPing10m(context: Context, nowMs: Long = System.currentTimeMillis()) {
            val app = context.applicationContext ?: context
            val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val pi = pendingIntentFor(app, ACTION_MICRO_PING_10M, REQ_MICRO_PING_10M)
            if (!YumaoPrefs.microPing10mEnabled(app)) {
                runCatching { am.cancel(pi) }
                return
            }
            val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = nowMs }
            val stage = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine.resolveStage(
                hourOfDay = cal.get(Calendar.HOUR_OF_DAY),
                minuteOfHour = cal.get(Calendar.MINUTE),
                policy = YumaoPrefs.nightCurfewPolicy(app),
                dayOfWeek = cal.get(Calendar.DAY_OF_WEEK),
            )
            val triggerWall = if (stage == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewStage.NIGHT_HARD_CURFEW) {
                Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply {
                    timeInMillis = nowMs
                    set(Calendar.HOUR_OF_DAY, 7)
                    set(Calendar.MINUTE, 30)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                    if (timeInMillis <= nowMs + 10_000L) add(Calendar.DAY_OF_MONTH, 1)
                }.timeInMillis
            } else {
                nowMs + io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MicroPingCheckinEngine.PING_INTERVAL_MIN * 60_000L
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && canScheduleExactAlarms(app)) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerWall, pi)
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerWall, pi)
                } else {
                    am.set(AlarmManager.RTC_WAKEUP, triggerWall, pi)
                }
            }
        }

        fun performDailyAutostartRefresh(
            context: Context,
            sourceTag: String,
            force: Boolean = false,
        ): String {
            val app = context.applicationContext ?: context
            val now = System.currentTimeMillis()
            val logicalDay = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayLifecycleEngine.logicalDayKey(now)
            if (!force && YumaoPrefs.lastDailyAutostartRefreshDay(app) == logicalDay) {
                return YumaoPrefs.lastDailyAutostartRefreshSummary(app).ifBlank { "今日自启动与守护已刷新" }
            }
            val items = ArrayList<String>()
            runCatching {
                val pm = app.packageManager
                pm.setComponentEnabledSetting(
                    android.content.ComponentName(app, RefreezeAlarmReceiver::class.java),
                    android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    android.content.pm.PackageManager.DONT_KILL_APP,
                )
                items.add("广播接收器")
            }
            runCatching {
                YumaoKeepAliveJobService.reschedulePersistedWatchdog(app, forceRefresh = true)
                items.add("保活Job")
            }
            runCatching {
                AnchorGuardianService.startIfEnabled(app)
                items.add("守护服务")
            }
            runCatching {
                scheduleNextProactivePopup(app)
                scheduleNextDayPhaseAlarm(app, now)
                scheduleNextDayWatchdogTick(app, now)
                scheduleNightCurfewAlarms(app, now)
                scheduleMorningRitualAlarms(app, now)
                scheduleNextNightReminder(app)
                scheduleDailyAutostartRefreshAlarm(app, now)
                scheduleNextMicroPing10m(app, now)
                items.add("昼夜+晨间闹钟")
            }
            runCatching {
                A11ySelfHealer.attemptAutoHealIfCooledDown(app, now)
                ShizukuProbeClient.applyLiveKeepalivePolicyIfStale(app, minIntervalMs = 20 * 3_600_000L)
                items.add("无障碍与Shizuku保活")
            }
            val summary = "每日自启动刷新(${items.size}/5 · $sourceTag)：${items.joinToString("/")}"
            YumaoPrefs.recordDailyAutostartRefresh(app, logicalDay, now, summary)
            TelemetryBlackbox.recordEvent(app, "daily_autostart_refresh")

            val pmSys = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
            val batteryOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
                (pmSys?.isIgnoringBatteryOptimizations(app.packageName) ?: true)
            val alarmOk = canScheduleExactAlarms(app)
            val a11yOk = AnchorA11yService.instance != null
            if (!batteryOk || !alarmOk || !a11yOk) {
                val gaps = mutableListOf<String>()
                if (!batteryOk) gaps.add("电池白名单")
                if (!alarmOk) gaps.add("精确闹钟")
                if (!a11yOk) gaps.add("无障碍内核")
                postNotification(
                    app,
                    NOTIF_DAILY_AUTOSTART_ID,
                    "⚠️ 语锚自启动体检发现缺项（${gaps.joinToString("/")}）",
                    "点此打开语锚主台或系统自启动管理补齐，以免被 OriginOS 夜间杀后台。",
                )
            }
            postShizukuOfflineBootAlertIfNeeded(app, now)
            return summary
        }

        fun postShizukuOfflineBootAlertIfNeeded(
            context: Context,
            nowWall: Long = System.currentTimeMillis(),
        ) {
            val app = context.applicationContext ?: context
            if (!YumaoPrefs.shizukuFreezeEnabled(app)) return
            if (ShizukuProbeClient.checkStatus().first) return
            val lastAlert = YumaoPrefs.lastShizukuOfflineBootAlertWallMs(app)
            if (lastAlert > 0L && (nowWall - lastAlert) < 90 * 60_000L) return
            YumaoPrefs.setLastShizukuOfflineBootAlertWallMs(app, nowWall)
            TelemetryBlackbox.recordEvent(app, "shizuku_half_armed_offline_alert")
            val targetIntent = runCatching {
                app.packageManager.getLaunchIntentForPackage(
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy.SHIZUKU_PACKAGE,
                )
            }.getOrNull() ?: Intent(app, io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity::class.java)
            targetIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            postNotificationWithIntent(
                app,
                NOTIF_ANTI_BYPASS_ID,
                "⚡ Shizuku 已掉线 · 娱乐冻结处于半武装态",
                "重启或后台回收后 Shizuku 服务未运行，点此直接打开 Shizuku 激活一次即可恢复硬冻结。",
                targetIntent,
            )
        }

        fun evaluateAndRemindAntiBypassIfNeeded(
            context: Context,
            nowWall: Long = System.currentTimeMillis(),
        ) {
            val app = context.applicationContext ?: context
            val antiUninstallOn = YumaoPrefs.antiUninstallEnabled(app)
            val freezeOn = YumaoPrefs.shizukuFreezeEnabled(app)
            val shizukuOnline = ShizukuProbeClient.checkStatus().first
            val a11yAlive = AnchorA11yService.instance != null
            val sanctuaryOff = YumaoPrefs.sanctuaryMode(app) == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryEnforcementMode.OFF
            val allBasicArmed = antiUninstallOn && freezeOn && shizukuOnline && a11yAlive && !sanctuaryOff
            if (allBasicArmed) {
                if (YumaoPrefs.antiBypassDisabledSinceWallMs(app) > 0L) {
                    YumaoPrefs.setAntiBypassDisabledSinceWallMs(app, 0L)
                }
                return
            }
            var sinceMs = YumaoPrefs.antiBypassDisabledSinceWallMs(app)
            if (sinceMs <= 0L) {
                sinceMs = nowWall
                YumaoPrefs.setAntiBypassDisabledSinceWallMs(app, sinceMs)
                return
            }
            val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = nowWall }
            val stage = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine.resolveStage(
                hourOfDay = cal.get(Calendar.HOUR_OF_DAY),
                minuteOfHour = cal.get(Calendar.MINUTE),
                policy = YumaoPrefs.nightCurfewPolicy(app),
                dayOfWeek = cal.get(Calendar.DAY_OF_WEEK),
            )
            val verdict = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AntiBypassHealthEngine.evaluate(
                io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AntiBypassCheckInput(
                    antiUninstallEnabled = antiUninstallOn,
                    shizukuFreezeEnabled = freezeOn,
                    shizukuOnline = shizukuOnline,
                    a11yAlive = a11yAlive,
                    sanctuaryOff = sanctuaryOff,
                    disabledSinceWallMs = sinceMs,
                    lastReminderWallMs = YumaoPrefs.lastAntiBypassReminderWallMs(app),
                    nowWallMs = nowWall,
                    curfewStage = stage,
                    activeFocusRunning = YumaoPrefs.microBlockEndWallMs(app) > nowWall,
                    activeBreakRunning = YumaoPrefs.tempUnfreezeUntilWallMs(app) > nowWall,
                ),
            )
            if (!verdict.shouldRemind) return
            YumaoPrefs.setLastAntiBypassReminderWallMs(app, nowWall)
            TelemetryBlackbox.recordEvent(app, "anti_bypass_stale_off_remind")
            val tapIntent = if (verdict.halfArmedShizukuOffline && verdict.missingLabels.size == 1) {
                runCatching {
                    app.packageManager.getLaunchIntentForPackage(
                        io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy.SHIZUKU_PACKAGE,
                    )
                }.getOrNull() ?: Intent(app, io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity::class.java)
            } else {
                Intent(app, io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity::class.java)
            }.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            postNotificationWithIntent(app, NOTIF_ANTI_BYPASS_ID, verdict.headline, verdict.detail, tapIntent)
            val pm = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
            if ((pm?.isInteractive != false) && !AnchorA11yService.ownUiResumed) {
                Handler(Looper.getMainLooper()).post {
                    android.widget.Toast.makeText(app, verdict.headline, android.widget.Toast.LENGTH_LONG).show()
                }
            }
        }

        private fun scheduleAlarmClockInternal(context: Context, triggerAtWallMs: Long, pi: PendingIntent) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val showPi = PendingIntent.getActivity(
                context,
                7199,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            runCatching {
                val canExact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
                if (canExact) {
                    am.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAtWallMs, showPi), pi)
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtWallMs, pi)
                } else {
                    am.set(AlarmManager.RTC_WAKEUP, triggerAtWallMs, pi)
                }
            }.onFailure {
                runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtWallMs, pi)
                    } else {
                        am.set(AlarmManager.RTC_WAKEUP, triggerAtWallMs, pi)
                    }
                }
            }
        }

        private fun pendingIntentFor(context: Context, action: String, reqCode: Int): PendingIntent =
            PendingIntent.getBroadcast(
                context,
                reqCode,
                Intent(context, RefreezeAlarmReceiver::class.java).apply { this.action = action },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        @Suppress("DEPRECATION")
        fun triggerGentleChimeAndVibrate(context: Context) {
            runCatching {
                val vib = if (Build.VERSION.SDK_INT >= 31) {
                    (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
                } else {
                    context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                }
                if (vib != null && vib.hasVibrator()) {
                    vib.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 220, 120, 260), -1))
                }
            }
            runCatching {
                val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 70)
                tone.startTone(ToneGenerator.TONE_PROP_BEEP2, 360)
            }
        }

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(NotificationManager::class.java) ?: return
                if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                    nm.createNotificationChannel(
                        NotificationChannel(CHANNEL_ID, "语锚提醒与自动复冻", NotificationManager.IMPORTANCE_HIGH),
                    )
                }
            }
        }

        @Suppress("DEPRECATION")
        fun postNotification(context: Context, id: Int, title: String, text: String) {
            postNotificationWithIntent(context, id, title, text, null)
        }

        @Suppress("DEPRECATION")
        fun postNotificationWithIntent(
            context: Context,
            id: Int,
            title: String,
            text: String,
            targetIntent: Intent?,
        ) {
            ensureChannel(context)
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            val resolved = (targetIntent ?: Intent(context, MainActivity::class.java)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            val openPi = PendingIntent.getActivity(
                context,
                id,
                resolved,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                android.app.Notification.Builder(context, CHANNEL_ID)
            } else {
                android.app.Notification.Builder(context)
            }
            builder.setSmallIcon(R.drawable.ic_stat_live)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(android.app.Notification.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .setContentIntent(openPi)
            nm.notify(id, builder.build())
        }

        @Suppress("DEPRECATION")
        fun postPopupNotification(
            context: Context,
            title: String,
            text: String,
            targetIntent: Intent? = null,
        ) {
            ensureChannel(context)
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            val resolvedIntent = (targetIntent ?: Intent(context, ProactivePopupActivity::class.java)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            val openPi = PendingIntent.getActivity(
                context,
                NOTIF_PROACTIVE_ID,
                resolvedIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                android.app.Notification.Builder(context, CHANNEL_ID)
            } else {
                android.app.Notification.Builder(context)
            }
            builder.setSmallIcon(R.drawable.ic_stat_live)
                .setCategory(android.app.Notification.CATEGORY_ALARM)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(android.app.Notification.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .setContentIntent(openPi)
                .setFullScreenIntent(openPi, true)
            nm.notify(NOTIF_PROACTIVE_ID, builder.build())
        }
    }
}
