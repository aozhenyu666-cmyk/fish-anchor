package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.AnchorStore

class KeepAliveWatchdogReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val app = context.applicationContext ?: context
        AnchorStore.init(app)
        val cfg = AnchorStore.config(app)
        if (!cfg.lockEnabled) return

        AnchorKeeperService.ensureRunning(app)
        KeepAliveWatchdog.schedule(app)

        when (intent?.action) {
            KeepAliveWatchdog.ACTION_SILENCE_ALARM -> {
                AnchorKeeperService.triggerScheduledSilenceNow(app, "scheduled_alarm")
            }
            Intent.ACTION_USER_PRESENT,
            Intent.ACTION_TIME_CHANGED -> {
                KeepAliveWatchdog.scheduleNextSilenceAlarm(app)
            }
        }
    }
}
