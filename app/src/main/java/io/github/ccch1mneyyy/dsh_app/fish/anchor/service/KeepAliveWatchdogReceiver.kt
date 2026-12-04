package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorStateMachine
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
            KeepAliveWatchdog.ACTION_RETRY_SILENCE_ALARM -> {
                AnchorKeeperService.triggerScheduledSilenceNow(app, "empty_handed_15m_retry_alarm")
            }
            KeepAliveWatchdog.ACTION_REFREEZE_ALARM -> {
                val isEmergency = intent.getBooleanExtra("isEmergency", false)
                ShizukuFreezeController.freezeAll(app, if (isEmergency) "emergency_expired_alarm" else "reward_expired_alarm")
                val nowElapsed = SystemClock.elapsedRealtime()
                val cur = AnchorStore.runtime.state
                if (cur == AnchorState.REWARD_PASS) {
                    AnchorStore.updateRuntime(app) { rt ->
                        AnchorStateMachine.enterSilence3m(rt, nowElapsed, cfg, "reward_expired_alarm")
                    }
                    AnchorStore.updateLedger(app) { it.recordSilenceFlip(AnchorStore.todayKey()) }
                    AnchorKeeperService.launchLockScreen(app, "", "reward_expired_alarm")
                } else if (cur == AnchorState.EMERGENCY_3M) {
                    AnchorStore.updateRuntime(app) { rt ->
                        rt.copy(state = AnchorState.IDLE_STANDBY, stateEndsElapsedMs = 0L, lastReason = "emergency_expired_alarm")
                    }
                }
            }
            Intent.ACTION_USER_PRESENT,
            Intent.ACTION_TIME_CHANGED -> {
                KeepAliveWatchdog.scheduleNextSilenceAlarm(app)
            }
        }
    }
}
