package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import io.github.ccch1mneyyy.dsh_app.fish.anchor.R
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MatterSchedulerEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.TimeModality
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.MainActivity
import java.util.Calendar
import java.util.TimeZone

/**
 * Companion Next distilled alarm receiver: ONLY 5 clean actions.
 * BOOT/MY_PACKAGE_REPLACED, REFREEZE, MICRO_BLOCK_DONE, CHORE_SLOT, AGENT_R_SYNC.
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
            }
            ACTION_REFREEZE_ALARM -> {
                NextPrefs.clearActivePass(app)
                if (NextPrefs.timeModality(app) != TimeModality.LEISURE) {
                    EntertainmentFreezeController.freezeBlacklist(app, "pass_expired")
                }
            }
            ACTION_MICRO_BLOCK_DONE -> {
                val db = NextDb.get(app)
                val slot = db.getActiveSlot()
                if (slot.status == "RUNNING") {
                    db.upsertActiveSlot(slot.copy(status = "VERIFYING"))
                    triggerGentleChimeAndVibrate(app)
                    postNotification(
                        app,
                        7203,
                        "切片到点：${slot.title.ifBlank { "当前主线" }}",
                        "点击返回交卷结算（三档收敛 · 最多打回 1 次）",
                    )
                }
            }
            ACTION_CHORE_SLOT_ALARM -> {
                val dayKey = NextDb.todayKey()
                if (NextPrefs.lastChoreSlotAlarmDay(app) != dayKey) {
                    NextPrefs.setLastChoreSlotAlarmDay(app, dayKey)
                    val choreCount = NextDb.get(app).listMatters(lane = "CHORE").size
                    if (choreCount > 0 && NextPrefs.timeModality(app) != TimeModality.LEISURE) {
                        postNotification(
                            app,
                            7204,
                            "15 分钟杂事清淤槽",
                            "杂事池现有 $choreCount 件待清空，点开一口气连刷。",
                            openTab = "p06",
                        )
                    }
                }
                scheduleDailyChoreSlotAlarm(app)
            }
            ACTION_AGENT_R_SYNC -> {
                val pending = goAsync()
                Thread({
                    try {
                        AgentRApiClient.syncNow(app, manual = false)
                        MatterSchedulerEngine.recomputeAllDecay(app)
                    } finally {
                        scheduleAgentRSyncAlarm(app)
                        runCatching { pending.finish() }
                    }
                }, "AgentRSyncAlarm").start()
            }
        }
    }

    companion object {
        const val ACTION_REFREEZE_ALARM = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_REFREEZE_ALARM"
        const val ACTION_MICRO_BLOCK_DONE = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_MICRO_BLOCK_DONE"
        const val ACTION_CHORE_SLOT_ALARM = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_CHORE_SLOT_ALARM"
        const val ACTION_AGENT_R_SYNC = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_AGENT_R_SYNC"

        private const val ALERT_CHANNEL_ID = "companion_next_alerts"

        private fun am(ctx: Context): AlarmManager? = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

        private fun pending(ctx: Context, req: Int, action: String): PendingIntent =
            PendingIntent.getBroadcast(
                ctx,
                req,
                Intent(ctx, RefreezeAlarmReceiver::class.java).setAction(action),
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

        fun scheduleRefreezeAlarm(ctx: Context, triggerMs: Long) {
            setExactCompat(ctx, triggerMs, pending(ctx, 8101, ACTION_REFREEZE_ALARM))
        }

        fun scheduleMicroBlockAlarm(ctx: Context, triggerMs: Long) {
            setExactCompat(ctx, triggerMs, pending(ctx, 8102, ACTION_MICRO_BLOCK_DONE))
        }

        fun cancelMicroBlockAlarm(ctx: Context) {
            am(ctx)?.cancel(pending(ctx, 8102, ACTION_MICRO_BLOCK_DONE))
        }

        fun scheduleDailyChoreSlotAlarm(ctx: Context, nowMs: Long = System.currentTimeMillis()) {
            val choreMin = RuntimePolicyStore.load(ctx).choreSlotMinute
            val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply {
                timeInMillis = nowMs
                set(Calendar.HOUR_OF_DAY, choreMin / 60)
                set(Calendar.MINUTE, choreMin % 60)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= nowMs + 10_000L) add(Calendar.DAY_OF_YEAR, 1)
            }
            setExactCompat(ctx, cal.timeInMillis, pending(ctx, 8103, ACTION_CHORE_SLOT_ALARM))
        }

        fun scheduleAgentRSyncAlarm(ctx: Context, nowMs: Long = System.currentTimeMillis()) {
            val cfg = RuntimePolicyStore.load(ctx).externalIngest
            if (!cfg.enabled || cfg.pollIntervalMin <= 0) {
                am(ctx)?.cancel(pending(ctx, 8104, ACTION_AGENT_R_SYNC))
                return
            }
            val nextMs = nowMs + cfg.pollIntervalMin.coerceAtLeast(5) * 60_000L
            setExactCompat(ctx, nextMs, pending(ctx, 8104, ACTION_AGENT_R_SYNC))
        }

        fun triggerGentleChimeAndVibrate(ctx: Context) {
            runCatching {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                RingtoneManager.getRingtone(ctx, uri)?.play()
            }
            runCatching {
                val vib = if (Build.VERSION.SDK_INT >= 31) {
                    (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                }
                if (Build.VERSION.SDK_INT >= 26) {
                    vib?.vibrate(VibrationEffect.createOneShot(180L, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    vib?.vibrate(180L)
                }
            }
        }

        @Suppress("DEPRECATION")
        fun postNotification(ctx: Context, id: Int, title: String, text: String, openTab: String = "p01") {
            val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && nm.getNotificationChannel(ALERT_CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(ALERT_CHANNEL_ID, "伴生提醒", NotificationManager.IMPORTANCE_HIGH),
                )
            }
            val pi = PendingIntent.getActivity(
                ctx,
                id,
                Intent(ctx, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    .putExtra("open_tab", openTab),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val b = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Notification.Builder(ctx, ALERT_CHANNEL_ID) else Notification.Builder(ctx)
            nm.notify(
                id,
                b.setSmallIcon(R.drawable.ic_stat_live)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setAutoCancel(true)
                    .setContentIntent(pi)
                    .build(),
            )
        }
    }
}
