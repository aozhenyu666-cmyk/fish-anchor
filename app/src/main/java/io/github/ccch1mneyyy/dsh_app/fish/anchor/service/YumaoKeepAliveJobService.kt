package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context

class YumaoKeepAliveJobService : JobService() {
    override fun onStartJob(params: JobParameters?): Boolean {
        runCatching {
            AnchorGuardianService.startIfEnabled(applicationContext)
            RefreezeAlarmReceiver.scheduleDailyChoreSlotAlarm(applicationContext)
            RefreezeAlarmReceiver.scheduleNightCurfewAlarms(applicationContext)
            RefreezeAlarmReceiver.schedulePendingAiBatchAlarm(applicationContext)
        }
        jobFinished(params, false)
        return false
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
