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
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import io.github.ccch1mneyyy.dsh_app.fish.anchor.R
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BreakBankPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveCardEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveCardKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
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
                var penaltyNote = ""
                if (audit != null && audit.violated && !YumaoPrefs.activeBreakPenaltyApplied(app)) {
                    YumaoPrefs.markActiveBreakPenaltyApplied(app)
                    val newBal = YumaoPrefs.addBreakBankMinutes(app, -audit.penaltyMin)
                    YumaoDb.get(app).saveMemory(
                        kind = "fragment",
                        title = "⚠️ 放风结束审计扣款 -${audit.penaltyMin}m",
                        content = "${audit.reason} 余额剩余 ${newBal}m。",
                    )
                    penaltyNote = "\n⚠️ ${audit.reason}"
                }
                YumaoPrefs.clearActiveBreakDeclaration(app)
                YumaoPrefs.setTempUnfreezeUntilWallMs(app, 0L)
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
                val newBal = if (wasActive) YumaoPrefs.addBreakBankMinutes(app, reward) else YumaoPrefs.breakBankBalanceMin(app)
                triggerGentleChimeAndVibrate(app)
                postNotification(
                    app,
                    NOTIF_MICRO_DONE_ID,
                    "⏰ 催命哨到点：$label（+${reward}m 存款）",
                    "当前放风余额 ${newBal}m｜请花 30 秒切回语锚对话台（或进 Gemini）交草稿/口诀。",
                )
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
                    triggerGentleChimeAndVibrate(app)
                    postPopupNotification(app, reason, "花 15 秒打点报出本段实推进度（禁止长文），马上接下一段！")
                    if (interactive && canDrawOverlays(app)) {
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
            ACTION_NIGHT_REMINDER -> {
                if (YumaoPrefs.nightReminderEnabled(app)) {
                    postNotification(
                        app,
                        NOTIF_NIGHT_ID,
                        "🌙 21:30 晚间对账与 72h 排雷时间",
                        "点此回语锚用 3 分钟盘清今日 4 栏时长、72h 生存死线与明日第 1 个 15m 起手动作。",
                    )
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
                    YumaoPrefs.setLastPopupDispatchedWallMs(app, now)
                    triggerGentleChimeAndVibrate(app)
                    postPopupNotification(
                        app,
                        "⚡ 语锚 · 随机思考突击弹窗",
                        "点击交出 1 句实质推理/微排程（禁止空话，或进 Gemini 辩论回传）",
                    )
                    if (canDrawOverlays(app)) {
                        runCatching {
                            app.startActivity(
                                Intent(app, ProactivePopupActivity::class.java).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                },
                            )
                        }
                    }
                }
                scheduleNextProactivePopup(app)
            }
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                EntertainmentFreezeController.checkAndEnforceOverdueRefreeze(app)
                if (YumaoPrefs.nightReminderEnabled(app)) {
                    scheduleNextNightReminder(app)
                }
                scheduleNextProactivePopup(app)
                AnchorGuardianService.startIfEnabled(app)
            }
        }
    }

    companion object {
        const val ACTION_REFREEZE_ALARM = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_REFREEZE_ALARM"
        const val ACTION_NIGHT_REMINDER = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_NIGHT_REMINDER"
        const val ACTION_MICRO_BLOCK_DONE = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_MICRO_BLOCK_DONE"
        const val ACTION_PROACTIVE_POPUP = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_PROACTIVE_POPUP"
        const val ACTION_SESSION_CHECKPOINT = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_SESSION_CHECKPOINT"

        private const val CHANNEL_ID = "yumao_v7_alerts"
        private const val REQ_REFREEZE = 7101
        private const val REQ_NIGHT = 7102
        private const val REQ_MICRO_DONE = 7103
        private const val REQ_PROACTIVE_POPUP = 7104
        private const val REQ_SESSION_CHECKPOINT = 7105
        private const val NOTIF_REFREEZE_ID = 7201
        private const val NOTIF_NIGHT_ID = 7202
        private const val NOTIF_MICRO_DONE_ID = 7203
        private const val NOTIF_PROACTIVE_ID = 7204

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
            ensureChannel(context)
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            val openPi = PendingIntent.getActivity(
                context,
                id,
                Intent(context, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                },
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
        fun postPopupNotification(context: Context, title: String, text: String) {
            ensureChannel(context)
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            val openPi = PendingIntent.getActivity(
                context,
                NOTIF_PROACTIVE_ID,
                Intent(context, ProactivePopupActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                },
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
                .setFullScreenIntent(openPi, true)
            nm.notify(NOTIF_PROACTIVE_ID, builder.build())
        }
    }
}
