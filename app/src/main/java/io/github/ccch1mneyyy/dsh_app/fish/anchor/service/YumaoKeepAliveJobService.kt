package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewStage
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.Executors

/**
 * V24.0.0 Persisted OS-level JobScheduler Resurrection & Curfew Watchdog:
 * Survives OEM background kills and device reboots (every 15m persisted periodic job).
 * Checks and revives AnchorGuardianService, A11ySelfHealer, Night Hard Curfew freeze, and PC SSE stream.
 */
class YumaoKeepAliveJobService : JobService() {
    private val exec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "YumaoJobWatchdog").apply { isDaemon = true }
    }

    override fun onStartJob(params: JobParameters?): Boolean {
        val app = applicationContext ?: this
        exec.execute {
            try {
                val now = System.currentTimeMillis()
                RefreezeAlarmReceiver.performLogicalRolloverIfNeeded(app, now)
                if (YumaoPrefs.guardianEnabled(app) && !AnchorGuardianService.isRunning()) {
                    AnchorGuardianService.startIfEnabled(app)
                }
                if (YumaoPrefs.a11yGuardEnabled(app) && AnchorA11yService.instance == null) {
                    if (A11ySelfHealer.attemptAutoHealIfCooledDown(app, now)) {
                        TelemetryBlackbox.recordEvent(app, "job_a11y_self_heal")
                    }
                }
                EntertainmentFreezeController.checkAndEnforceOverdueRefreeze(app)

                val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = now }
                val stage = NightCurfewAndBudgetEngine.resolveStage(
                    cal.get(Calendar.HOUR_OF_DAY),
                    cal.get(Calendar.MINUTE),
                    YumaoPrefs.nightCurfewPolicy(app),
                    dayOfWeek = cal.get(Calendar.DAY_OF_WEEK),
                )
                if (stage == NightCurfewStage.NIGHT_HARD_CURFEW) {
                    EntertainmentFreezeController.freezeBlacklist(app, "job_night_curfew")
                }
                val logicalDay = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayLifecycleEngine.logicalDayKey(now)
                if (cal.get(Calendar.HOUR_OF_DAY) >= 6 && YumaoPrefs.lastDailyAutostartRefreshDay(app) != logicalDay) {
                    RefreezeAlarmReceiver.performDailyAutostartRefresh(app, "job_daily_refresh", force = false)
                }
                TailscaleBridgeClient.ensureSseStreamRunning(app)
                RefreezeAlarmReceiver.scheduleNightCurfewAlarms(app, now)
                RefreezeAlarmReceiver.scheduleMorningRitualAlarms(app, now)
                TelemetryBlackbox.recordEvent(app, "job_watchdog_tick")
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean = true

    override fun onDestroy() {
        exec.shutdownNow()
        super.onDestroy()
    }

    companion object {
        const val JOB_ID = 24001

        fun isScheduled(context: Context): Boolean = runCatching {
            val js = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return false
            js.allPendingJobs.any { it.id == JOB_ID }
        }.getOrDefault(false)

        fun schedulePersistedWatchdog(context: Context) {
            reschedulePersistedWatchdog(context, forceRefresh = false)
        }

        fun reschedulePersistedWatchdog(context: Context, forceRefresh: Boolean = false) {
            val app = context.applicationContext ?: context
            runCatching {
                val js = app.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
                val existing = js.allPendingJobs.any { it.id == JOB_ID }
                if (existing && !forceRefresh) return
                if (existing) {
                    js.cancel(JOB_ID)
                }
                val job = JobInfo.Builder(JOB_ID, ComponentName(app, YumaoKeepAliveJobService::class.java))
                    .setPersisted(true)
                    .setPeriodic(15 * 60_000L)
                    .setRequiresDeviceIdle(false)
                    .setRequiresCharging(false)
                    .build()
                js.schedule(job)
            }
        }
    }
}
