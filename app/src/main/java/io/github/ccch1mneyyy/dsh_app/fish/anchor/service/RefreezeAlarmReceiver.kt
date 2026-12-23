package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.app.*
import android.content.*
import android.media.RingtoneManager
import android.os.*
import io.github.ccch1mneyyy.dsh_app.fish.anchor.R
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchGovernor
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MatterSchedulerEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.*
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.EnforcerGateActivity
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.MainActivity
import java.util.Calendar
import java.util.TimeZone

/**
 * Companion Next v27.1 distilled alarm receiver (removed ACTION_AGENT_R_SYNC).
 */
class RefreezeAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val app = context.applicationContext ?: context
        val action = intent?.action.orEmpty()
        when (action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_USER_UNLOCKED -> {
                ServiceRevivalCoordinator.reviveAllBackgroundMonitors(app, "boot", force = true)
                EntertainmentFreezeController.autoFreezeIfWorkMode(app, "boot")
            }
            Intent.ACTION_USER_PRESENT -> {
                NextPrefs.setLastUserActivityMs(app, io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TestClock.nowMs(app))
                runCatching { MatterSchedulerEngine.recomputeAllDecay(app) }
                EntertainmentFreezeController.autoFreezeIfWorkMode(app, "unlock_receiver")
            }
            ACTION_REFREEZE_ALARM -> {
                NextPrefs.clearActivePass(app)
                if (NextPrefs.timeModality(app) != TimeModality.LEISURE) {
                    EntertainmentFreezeController.freezeBlacklist(app, "pass_expired")
                }
            }
            ACTION_HYBRID_RESEARCH_END -> {
                val query = NextPrefs.hybridResearchQuery(app)
                NextPrefs.clearHybridResearchPass(app)
                triggerGentleChimeAndVibrate(app)
                postNotification(app, 7206, "6m 定向调研到点", "搜索词「${query.ifBlank { "查资料" }}」已结束，回「事务」补 1 句所得。", openTab = "p02")
            }
            ACTION_MICRO_BLOCK_DONE -> {
                val db = NextDb.get(app)
                val slot = db.getActiveSlot()
                if (slot.status == "RUNNING") {
                    db.upsertActiveSlot(slot.copy(status = "VERIFYING"))
                    AnchorLiveNotifListener.flushSnoozedIntoChores(app)
                    triggerGentleChimeAndVibrate(app)
                    YumaoVoiceSpeaker.speakShort(app, "切片到点，停笔留书签")
                    postNotification(app, 7203, "切片到点：${slot.title.ifBlank { "当前主线" }}", "点开留书签存盘或整块交卷验收。", openTab = "p04")
                }
            }
            ACTION_A11Y_HEARTBEAT, ACTION_GUARDIAN_REVIVE -> {
                val tag = if (action == ACTION_A11Y_HEARTBEAT) "heartbeat_20m" else "revive_5s"
                val pending = goAsync()
                Thread({
                    val pm = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
                    val wl = runCatching { pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "yumao:revive_rx")?.apply { setReferenceCounted(false); acquire(6_000L) } }.getOrNull()
                    try {
                        NextPrefs.setLastGuardianReviveReason(app, tag)
                        AnchorGuardianService.startIfEnabled(app, if (tag == "revive_5s") "fgs_retry_alarm" else tag)
                        if (action == ACTION_GUARDIAN_REVIVE && AnchorA11yService.instance == null) {
                            A11ySelfHealer.attemptSoftRestartA11y(app, triggerReason = "revive_rx")
                        } else {
                            A11ySelfHealer.attemptAutoHealIfCooledDown(app, triggerTag = tag)
                        }
                        scheduleA11yHeartbeatAlarm(app)
                    } finally {
                        runCatching { if (wl?.isHeld == true) wl.release() }
                        runCatching { pending.finish() }
                    }
                }, "PhoenixReviveRx").start()
            }
            ACTION_CHORE_SLOT_ALARM -> {
                val dayKey = NextDb.todayKey()
                if (NextPrefs.lastChoreSlotAlarmDay(app) != dayKey) {
                    NextPrefs.setLastChoreSlotAlarmDay(app, dayKey)
                    val choreCount = NextDb.get(app).listMatters(lane = "CHORE").size
                    if (choreCount > 0 && NextPrefs.timeModality(app) != TimeModality.LEISURE) {
                        postNotification(app, 7204, "15 分钟杂事清淤槽", "杂事池现有 $choreCount 件待清空。", openTab = "p06")
                    }
                }
                scheduleDailyChoreSlotAlarm(app)
            }
            ACTION_NIGHT_CURFEW_WARN -> {
                val dayMode = RuntimePolicyStore.currentDayMode(app)
                if (!dayMode.isCurfewExemptNight && RuntimePolicyStore.load(app).nightCurfewEnabled) {
                    postNotification(app, 7205, "22:30 夜间收敛提醒", "此后不发娱乐银行存款，收尾写明早首步书签。")
                }
                scheduleNightCurfewAlarms(app)
            }
            ACTION_NIGHT_CURFEW_LOCK -> {
                val dayMode = RuntimePolicyStore.currentDayMode(app)
                if (DispatchGovernor.isHardCurfewLock(dayMode, System.currentTimeMillis(), RuntimePolicyStore.load(app).nightCurfewEnabled)) {
                    EnforcerGateActivity.launchMode(app, EnforcerGateActivity.MODE_NIGHT_CURFEW, reason = "23:30 深夜硬锁生效，留 1 句明早首步书签后息屏。")
                }
                scheduleNightCurfewAlarms(app)
            }
            ACTION_DIARY_CHECKIN_2200 -> {
                val dayKey = NextDb.todayKey()
                if (NextPrefs.diaryDoneDay(app) != dayKey) {
                    triggerGentleChimeAndVibrate(app)
                    postNotification(app, 7208, "22:00 今朝独立图文日记", "拍 1 张独立新图 + 写 ≥15 字收口今日（未打卡拦娱乐兑换）", openTab = "calendar")
                    EnforcerGateActivity.launchMode(app, EnforcerGateActivity.MODE_DIARY_CHECKIN, label = "今朝日记", reason = "22:00 独立图文日记打卡：拍新图 + 写 ≥15 字")
                }
                scheduleDiaryCheckinAlarm(app)
            }
            ACTION_BRICK_EMERGENCY_END -> {
                val now = System.currentTimeMillis()
                val ends = NextPrefs.brickEndsMs(app)
                if (ends > now) {
                    GrayscaleDetoxController.setGrayscale(app, true, "紧急口结束")
                    EnforcerGateActivity.launchMode(
                        app,
                        EnforcerGateActivity.MODE_OFFSCREEN_BRICK,
                        label = "强制离屏", reason = "1 分钟紧急口已用完，继续完成离屏静默。",
                    )
                }
            }
            ACTION_PARKING_LOT_2130 -> {
                val pendingCount = NextDb.get(app).listPendingParkingLot(20).size
                if (pendingCount > 0) {
                    postNotification(app, 7216, "21:30 冲动暂存箱回推（$pendingCount 条）", "点开决定转记忆或作废，并顺手定明日 3 块弹性方块。", openTab = "chat")
                }
                scheduleParkingLot2130Alarm(app)
            }
            ACTION_MORNING_PLAN_0830 -> {
                postNotification(app, 7217, "08:30 大肥鱼今日排班已备好", "点开查看 3 块弹性任务方块，一键落入今日步骤链。", openTab = "plan")
                scheduleMorningPlan0830Alarm(app)
            }
            ACTION_PENDING_AI_BATCH -> {
                val pending = goAsync()
                Thread({
                    try {
                        Agent2ApiClient.processPendingAiBatchIfWifi(app)
                        Agent2ApiClient.retryPendingDiarySyncIfWifi(app)
                        Agent2ApiClient.pullPcVaultBrief(app)
                    } finally {
                        schedulePendingAiBatchAlarm(app)
                        runCatching { pending.finish() }
                    }
                }, "PendingAiBatch").start()
            }
        }
    }

    companion object {
        const val ACTION_REFREEZE_ALARM = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_REFREEZE_ALARM"
        const val ACTION_MICRO_BLOCK_DONE = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_MICRO_BLOCK_DONE"
        const val ACTION_CHORE_SLOT_ALARM = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_CHORE_SLOT_ALARM"
        const val ACTION_NIGHT_CURFEW_WARN = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_NIGHT_CURFEW_WARN"
        const val ACTION_NIGHT_CURFEW_LOCK = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_NIGHT_CURFEW_LOCK"
        const val ACTION_PENDING_AI_BATCH = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_PENDING_AI_BATCH"
        const val ACTION_HYBRID_RESEARCH_END = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_HYBRID_RESEARCH_END"
        const val ACTION_DIARY_CHECKIN_2200 = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_DIARY_CHECKIN_2200"
        const val ACTION_BRICK_EMERGENCY_END = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_BRICK_EMERGENCY_END"
        const val ACTION_A11Y_HEARTBEAT = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_A11Y_HEARTBEAT"
        const val ACTION_GUARDIAN_REVIVE = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_GUARDIAN_REVIVE"
        const val ACTION_PARKING_LOT_2130 = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_PARKING_LOT_2130"
        const val ACTION_MORNING_PLAN_0830 = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_MORNING_PLAN_0830"

        private const val ALERT_CHANNEL_ID = "companion_next_alerts"

        private fun am(ctx: Context): AlarmManager? = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

        private fun pending(ctx: Context, req: Int, action: String): PendingIntent =
            PendingIntent.getBroadcast(
                ctx, req, Intent(ctx, RefreezeAlarmReceiver::class.java).setAction(action),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        private fun setExactCompat(ctx: Context, triggerMs: Long, pi: PendingIntent) {
            val mgr = am(ctx) ?: return
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !mgr.canScheduleExactAlarms()) {
                    mgr.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
                } else {
                    mgr.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
                }
            }
        }

        private fun setAlarmClockCompat(ctx: Context, triggerMs: Long, pi: PendingIntent) {
            val mgr = am(ctx) ?: return
            val showPi = PendingIntent.getActivity(
                ctx, 8199,
                Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val ok = runCatching { mgr.setAlarmClock(AlarmManager.AlarmClockInfo(triggerMs, showPi), pi); true }.getOrDefault(false)
            if (!ok) setExactCompat(ctx, triggerMs, pi)
        }

        fun scheduleRefreezeAlarm(ctx: Context, triggerMs: Long) = setAlarmClockCompat(ctx, triggerMs, pending(ctx, 8101, ACTION_REFREEZE_ALARM))
        fun scheduleMicroBlockAlarm(ctx: Context, triggerMs: Long) = setAlarmClockCompat(ctx, triggerMs, pending(ctx, 8102, ACTION_MICRO_BLOCK_DONE))
        fun cancelMicroBlockAlarm(ctx: Context) { am(ctx)?.cancel(pending(ctx, 8102, ACTION_MICRO_BLOCK_DONE)) }
        fun scheduleHybridResearchEnd(ctx: Context, triggerMs: Long) = setExactCompat(ctx, triggerMs, pending(ctx, 8107, ACTION_HYBRID_RESEARCH_END))
        fun scheduleBrickEmergencyEnd(ctx: Context, triggerMs: Long) = setExactCompat(ctx, triggerMs, pending(ctx, 8109, ACTION_BRICK_EMERGENCY_END))
        fun scheduleA11yHeartbeatAlarm(ctx: Context, nowMs: Long = System.currentTimeMillis()) =
            setAlarmClockCompat(ctx, nowMs + 20 * 60_000L, pending(ctx, 8110, ACTION_A11Y_HEARTBEAT))
        fun scheduleGuardianRevive(ctx: Context, delayMs: Long = 5_000L) =
            setAlarmClockCompat(ctx, System.currentTimeMillis() + delayMs.coerceIn(1_500L, 60_000L), pending(ctx, 8111, ACTION_GUARDIAN_REVIVE))

        private fun nextClockMs(nowMs: Long, minuteOfDay: Int): Long {
            val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply {
                timeInMillis = nowMs
                set(Calendar.HOUR_OF_DAY, minuteOfDay / 60)
                set(Calendar.MINUTE, minuteOfDay % 60)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= nowMs + 10_000L) add(Calendar.DAY_OF_YEAR, 1)
            }
            return cal.timeInMillis
        }

        fun scheduleDailyChoreSlotAlarm(ctx: Context, nowMs: Long = System.currentTimeMillis()) =
            setExactCompat(ctx, nextClockMs(nowMs, RuntimePolicyStore.load(ctx).choreSlotMinute), pending(ctx, 8103, ACTION_CHORE_SLOT_ALARM))

        fun scheduleNightCurfewAlarms(ctx: Context, nowMs: Long = System.currentTimeMillis()) {
            setExactCompat(ctx, nextClockMs(nowMs, 22 * 60 + 30), pending(ctx, 8105, ACTION_NIGHT_CURFEW_WARN))
            setAlarmClockCompat(ctx, nextClockMs(nowMs, 23 * 60 + 30), pending(ctx, 8106, ACTION_NIGHT_CURFEW_LOCK))
        }

        fun schedulePendingAiBatchAlarm(ctx: Context, nowMs: Long = System.currentTimeMillis()) =
            setExactCompat(ctx, nowMs + 5 * 60_000L, pending(ctx, 8108, ACTION_PENDING_AI_BATCH))

        fun scheduleDiaryCheckinAlarm(ctx: Context, nowMs: Long = System.currentTimeMillis()) =
            setExactCompat(ctx, nextClockMs(nowMs, RuntimePolicyStore.load(ctx).diaryCheckinMinute), pending(ctx, 8109, ACTION_DIARY_CHECKIN_2200))
        fun scheduleParkingLot2130Alarm(ctx: Context, nowMs: Long = System.currentTimeMillis()) =
            setExactCompat(ctx, nextClockMs(nowMs, 21 * 60 + 30), pending(ctx, 8112, ACTION_PARKING_LOT_2130))
        fun scheduleMorningPlan0830Alarm(ctx: Context, nowMs: Long = System.currentTimeMillis()) =
            setExactCompat(ctx, nextClockMs(nowMs, 8 * 60 + 30), pending(ctx, 8113, ACTION_MORNING_PLAN_0830))

        fun triggerGentleChimeAndVibrate(ctx: Context) {
            runCatching {
                RingtoneManager.getRingtone(ctx, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))?.play()
            }
            runCatching {
                val vib = if (Build.VERSION.SDK_INT >= 31) {
                    (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                }
                vib?.vibrate(VibrationEffect.createOneShot(180L, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }

        fun postNotification(ctx: Context, id: Int, title: String, text: String, openTab: String = "p01") {
            val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(ALERT_CHANNEL_ID) == null) {
                nm.createNotificationChannel(NotificationChannel(ALERT_CHANNEL_ID, "伴生提醒", NotificationManager.IMPORTANCE_HIGH))
            }
            val pi = PendingIntent.getActivity(
                ctx, id,
                Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("open_tab", openTab),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            nm.notify(
                id,
                Notification.Builder(ctx, ALERT_CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_stat_live)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setAutoCancel(true)
                    .setContentIntent(pi)
                    .build(),
            )
        }
    }
}
