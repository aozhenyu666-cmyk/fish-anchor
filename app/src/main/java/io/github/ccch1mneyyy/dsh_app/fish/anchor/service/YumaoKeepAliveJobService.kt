package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.app.job.*
import android.content.ComponentName
import android.content.Context
import java.util.concurrent.Executors

/** Persisted OS-level JobScheduler watchdog (survives OEM kills & device reboots). */
class YumaoKeepAliveJobService : JobService() {
    private val exec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "YumaoJobWatchdog").apply { isDaemon = true }
    }

    override fun onStartJob(params: JobParameters?): Boolean {
        val app = applicationContext ?: this
        exec.execute {
            try {
                val now = System.currentTimeMillis()
                AnchorGuardianService.startIfEnabled(app)
                A11ySelfHealer.attemptAutoHealIfCooledDown(app, now, "job_watchdog")
                EntertainmentFreezeController.autoFreezeIfWorkMode(app, "job_watchdog")
                RefreezeAlarmReceiver.scheduleA11yHeartbeatAlarm(app, now)
                RefreezeAlarmReceiver.scheduleDailyChoreSlotAlarm(app, now)
                RefreezeAlarmReceiver.scheduleNightCurfewAlarms(app, now)
                RefreezeAlarmReceiver.schedulePendingAiBatchAlarm(app, now)
                RefreezeAlarmReceiver.scheduleParkingLot2130Alarm(app, now)
                RefreezeAlarmReceiver.scheduleMorningPlan0830Alarm(app, now)
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean = true

    companion object {
        private const val JOB_ID = 7901

        fun schedulePersistedWatchdog(context: Context) {
            val app = context.applicationContext ?: context
            val js = app.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
            val info = JobInfo.Builder(JOB_ID, ComponentName(app, YumaoKeepAliveJobService::class.java))
                .setPeriodic(15 * 60_000L)
                .setPersisted(true)
                .build()
            runCatching { js.schedule(info) }
        }
    }
}
