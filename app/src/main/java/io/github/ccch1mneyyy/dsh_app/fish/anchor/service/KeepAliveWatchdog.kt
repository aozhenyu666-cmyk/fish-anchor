package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.AnchorStore
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.MainActivity
import java.util.Calendar
import java.util.TimeZone

object KeepAliveWatchdog {
    const val ACTION_KEEPALIVE_ALARM = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_KEEPALIVE_ALARM"
    const val ACTION_SILENCE_ALARM = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_SILENCE_ALARM"
    const val ACTION_REFREEZE_ALARM = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_REFREEZE_ALARM"
    const val ACTION_RETRY_SILENCE_ALARM = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_RETRY_SILENCE_ALARM"
    const val ACTION_FREE_WINDOW_END_ALARM = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_FREE_WINDOW_END_ALARM"
    const val ACTION_PERMIT_EXPIRE_ALARM = "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_PERMIT_EXPIRE_ALARM"

    private const val JOB_ID = 42091
    private const val REQ_PERIODIC_ALARM = 42092
    private const val REQ_IMMEDIATE_RESTART = 42093
    private const val REQ_SILENCE_ALARM = 42094
    private const val REQ_SHOW_INTENT = 42095
    private const val REQ_REFREEZE_ALARM = 42096
    private const val REQ_RETRY_SILENCE_ALARM = 42097
    private const val REQ_FREE_WINDOW_END = 42098
    private const val REQ_PERMIT_EXPIRE = 42099
    private const val PERIODIC_INTERVAL_MS = 5 * 60_000L
    private const val JOB_INTERVAL_MS = 15 * 60_000L

    fun schedule(context: Context) {
        val app = context.applicationContext ?: context
        AnchorStore.init(app)
        val cfg = AnchorStore.config(app)
        if (!cfg.lockEnabled || !cfg.autoStartWatchdogEnabled) {
            cancel(app)
            return
        }
        schedulePersistedJob(app)
        schedulePeriodicAlarm(app, System.currentTimeMillis() + PERIODIC_INTERVAL_MS)
        scheduleNextSilenceAlarm(app)
    }

    fun scheduleImmediateRestart(context: Context, delayMs: Long = 1_500L) {
        val app = context.applicationContext ?: context
        AnchorStore.init(app)
        val cfg = AnchorStore.config(app)
        if (!cfg.lockEnabled || !cfg.autoStartWatchdogEnabled) return
        val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = alarmPendingIntent(app, ACTION_KEEPALIVE_ALARM, REQ_IMMEDIATE_RESTART)
        val triggerAt = System.currentTimeMillis() + delayMs.coerceAtLeast(800L)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            } else {
                am.set(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        }
    }

    fun scheduleRefreezeAlarm(context: Context, triggerAtWallMs: Long, isEmergency: Boolean = false) {
        val app = context.applicationContext ?: context
        val intent = Intent(app, KeepAliveWatchdogReceiver::class.java).apply {
            action = ACTION_REFREEZE_ALARM
            putExtra("isEmergency", isEmergency)
        }
        val pi = PendingIntent.getBroadcast(
            app,
            REQ_REFREEZE_ALARM,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        scheduleExactOrIdle(app, triggerAtWallMs, pi)
    }

    fun cancelRefreezeAlarm(context: Context) {
        val app = context.applicationContext ?: context
        val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        runCatching { am.cancel(alarmPendingIntent(app, ACTION_REFREEZE_ALARM, REQ_REFREEZE_ALARM)) }
    }

    fun scheduleRetrySilenceAlarm(context: Context, triggerAtWallMs: Long) {
        val app = context.applicationContext ?: context
        val pi = alarmPendingIntent(app, ACTION_RETRY_SILENCE_ALARM, REQ_RETRY_SILENCE_ALARM)
        scheduleExactOrIdle(app, triggerAtWallMs, pi)
    }

    fun cancelRetrySilenceAlarm(context: Context) {
        val app = context.applicationContext ?: context
        val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        runCatching { am.cancel(alarmPendingIntent(app, ACTION_RETRY_SILENCE_ALARM, REQ_RETRY_SILENCE_ALARM)) }
    }

    fun scheduleFreeWindowEndAlarm(context: Context, triggerAtWallMs: Long) {
        val app = context.applicationContext ?: context
        scheduleExactOrIdle(app, triggerAtWallMs, alarmPendingIntent(app, ACTION_FREE_WINDOW_END_ALARM, REQ_FREE_WINDOW_END))
    }

    fun cancelFreeWindowEndAlarm(context: Context) {
        val app = context.applicationContext ?: context
        val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        runCatching { am.cancel(alarmPendingIntent(app, ACTION_FREE_WINDOW_END_ALARM, REQ_FREE_WINDOW_END)) }
    }

    fun schedulePermitExpireAlarm(context: Context, pkg: String, triggerAtWallMs: Long) {
        val app = context.applicationContext ?: context
        val intent = Intent(app, KeepAliveWatchdogReceiver::class.java).apply {
            action = ACTION_PERMIT_EXPIRE_ALARM
            putExtra("pkg", pkg)
        }
        val pi = PendingIntent.getBroadcast(
            app,
            REQ_PERMIT_EXPIRE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        scheduleExactOrIdle(app, triggerAtWallMs, pi)
    }

    fun cancelPermitExpireAlarm(context: Context) {
        val app = context.applicationContext ?: context
        val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        runCatching { am.cancel(alarmPendingIntent(app, ACTION_PERMIT_EXPIRE_ALARM, REQ_PERMIT_EXPIRE)) }
    }

    fun scheduleNextSilenceAlarm(context: Context) {
        val app = context.applicationContext ?: context
        AnchorStore.init(app)
        val cfg = AnchorStore.config(app)
        val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = alarmPendingIntent(app, ACTION_SILENCE_ALARM, REQ_SILENCE_ALARM)
        if (!cfg.lockEnabled || cfg.scheduledSilenceMinutes.isEmpty()) {
            runCatching { am.cancel(pi) }
            return
        }
        val tz = TimeZone.getTimeZone("Asia/Shanghai")
        val nowWall = System.currentTimeMillis()
        val cal = Calendar.getInstance(tz).apply { timeInMillis = nowWall }
        var bestTrigger = Long.MAX_VALUE
        for (dayOffset in 0..1) {
            for (minOfDay in cfg.scheduledSilenceMinutes) {
                val cand = (cal.clone() as Calendar).apply {
                    add(Calendar.DAY_OF_YEAR, dayOffset)
                    set(Calendar.HOUR_OF_DAY, minOfDay / 60)
                    set(Calendar.MINUTE, minOfDay % 60)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                if (cand > nowWall + 5_000L && cand < bestTrigger) {
                    bestTrigger = cand
                }
            }
        }
        if (bestTrigger == Long.MAX_VALUE) return
        scheduleExactOrIdle(app, bestTrigger, pi)
    }

    private fun scheduleExactOrIdle(app: Context, triggerAtWallMs: Long, pi: PendingIntent) {
        val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val showIntent = PendingIntent.getActivity(
            app,
            REQ_SHOW_INTENT,
            Intent(app, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        runCatching {
            val canExact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
            if (canExact) {
                am.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAtWallMs, showIntent), pi)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtWallMs, pi)
            } else {
                am.set(AlarmManager.RTC_WAKEUP, triggerAtWallMs, pi)
            }
        }
    }

    fun cancel(context: Context) {
        val app = context.applicationContext ?: context
        val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        runCatching { am?.cancel(alarmPendingIntent(app, ACTION_KEEPALIVE_ALARM, REQ_PERIODIC_ALARM)) }
        runCatching { am?.cancel(alarmPendingIntent(app, ACTION_KEEPALIVE_ALARM, REQ_IMMEDIATE_RESTART)) }
        runCatching { am?.cancel(alarmPendingIntent(app, ACTION_SILENCE_ALARM, REQ_SILENCE_ALARM)) }
        runCatching { am?.cancel(alarmPendingIntent(app, ACTION_REFREEZE_ALARM, REQ_REFREEZE_ALARM)) }
        runCatching { am?.cancel(alarmPendingIntent(app, ACTION_RETRY_SILENCE_ALARM, REQ_RETRY_SILENCE_ALARM)) }
        runCatching { am?.cancel(alarmPendingIntent(app, ACTION_FREE_WINDOW_END_ALARM, REQ_FREE_WINDOW_END)) }
        runCatching { am?.cancel(alarmPendingIntent(app, ACTION_PERMIT_EXPIRE_ALARM, REQ_PERMIT_EXPIRE)) }
        val scheduler = app.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler
        runCatching { scheduler?.cancel(JOB_ID) }
    }

    private fun schedulePeriodicAlarm(context: Context, triggerAtWallMs: Long) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = alarmPendingIntent(context, ACTION_KEEPALIVE_ALARM, REQ_PERIODIC_ALARM)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtWallMs, pi)
            } else {
                am.set(AlarmManager.RTC_WAKEUP, triggerAtWallMs, pi)
            }
        }
    }

    private fun schedulePersistedJob(context: Context) {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        val hasExisting = runCatching { scheduler.allPendingJobs.any { it.id == JOB_ID } }.getOrDefault(false)
        if (hasExisting) return
        val component = ComponentName(context, AnchorKeepAliveJobService::class.java)
        val builder = JobInfo.Builder(JOB_ID, component)
            .setPersisted(true)
            .setPeriodic(JOB_INTERVAL_MS)
        runCatching { scheduler.schedule(builder.build()) }
    }

    private fun alarmPendingIntent(context: Context, actionName: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, KeepAliveWatchdogReceiver::class.java).apply {
            action = actionName
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(context, requestCode, intent, flags)
    }
}
