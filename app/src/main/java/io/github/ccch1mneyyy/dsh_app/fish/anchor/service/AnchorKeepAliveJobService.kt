package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.app.job.JobParameters
import android.app.job.JobService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.AnchorStore

class AnchorKeepAliveJobService : JobService() {
    override fun onStartJob(params: JobParameters?): Boolean {
        val app = applicationContext ?: this
        AnchorStore.init(app)
        val cfg = AnchorStore.config(app)
        if (cfg.lockEnabled && cfg.autoStartWatchdogEnabled) {
            if (!AnchorKeeperService.isRunning) {
                AnchorKeeperService.ensureRunning(app)
            }
            KeepAliveWatchdog.schedule(app)
        }
        jobFinished(params, false)
        return false
    }

    override fun onStopJob(params: JobParameters?): Boolean = false
}
