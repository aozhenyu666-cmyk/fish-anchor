package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.Context
import java.util.concurrent.Executors

/**
 * V26.10.0 Automatic Foreground Revival Coordinator:
 * OriginOS/Android hibernation often kills background services or drops scheduled alarms when screen stays off.
 * Every time the user opens ANY Yumao page (`onResume`) or taps the 1-tap revive button,
 * this coordinator immediately revives GuardianService, Watchdog alarms, Curfew alarms,
 * KeepAlive JobService, A11y self-healer, and PC SSE sync on a background thread.
 */
object ServiceRevivalCoordinator {
    private val exec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "YumaoServiceRevive").apply { isDaemon = true }
    }

    @Volatile
    private var lastReviveWallMs: Long = 0L

    fun reviveAllBackgroundMonitors(
        context: Context,
        sourceTag: String,
        force: Boolean = false,
        onDone: ((String) -> Unit)? = null,
    ) {
        val now = System.currentTimeMillis()
        if (!force && now - lastReviveWallMs < 3_000L) {
            return
        }
        lastReviveWallMs = now
        val app = context.applicationContext ?: context
        exec.execute {
            val okItems = ArrayList<String>()
            runCatching {
                AnchorGuardianService.startIfEnabled(app)
                okItems.add("守护服务")
            }
            runCatching {
                RefreezeAlarmReceiver.scheduleNextProactivePopup(app)
                okItems.add("主动调度闹钟")
            }
            runCatching {
                RefreezeAlarmReceiver.scheduleNextDayWatchdogTick(app, now)
                RefreezeAlarmReceiver.scheduleNightCurfewAlarms(app, now)
                RefreezeAlarmReceiver.scheduleMorningRitualAlarms(app, now)
                RefreezeAlarmReceiver.scheduleDailyAutostartRefreshAlarm(app, now)
                RefreezeAlarmReceiver.scheduleNextMicroPing10m(app, now)
                okItems.add("昼夜守门")
            }
            runCatching {
                YumaoKeepAliveJobService.schedulePersistedWatchdog(app)
                okItems.add("保活Job")
            }
            runCatching {
                A11ySelfHealer.attemptAutoHealIfCooledDown(app, now)
                okItems.add("无障碍自愈")
            }
            runCatching {
                EntertainmentFreezeController.healSuspendedAppsWhenFreezeOffAsync(app)
            }
            runCatching {
                ShizukuProbeClient.applyLiveKeepalivePolicyIfStale(app)
            }
            runCatching {
                TailscaleBridgeClient.ensureSseStreamRunning(app)
                okItems.add("PC双端同步")
            }
            val summary = "已复活(${okItems.size}/6 · $sourceTag)：${okItems.joinToString(" / ")}"
            TelemetryBlackbox.recordEvent(app, "revive_bg_${sourceTag.take(20)}")
            onDone?.invoke(summary)
        }
    }
}
