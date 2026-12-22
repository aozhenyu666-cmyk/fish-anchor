package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.Context
import java.util.concurrent.Executors

object ServiceRevivalCoordinator {
    private val exec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "NextServiceRevive").apply { isDaemon = true }
    }

    @Volatile private var lastReviveWallMs: Long = 0L

    fun reviveAllBackgroundMonitors(
        context: Context,
        sourceTag: String,
        force: Boolean = false,
        onDone: ((String) -> Unit)? = null,
    ) {
        val now = System.currentTimeMillis()
        if (!force && now - lastReviveWallMs < 3_000L) return
        lastReviveWallMs = now
        val app = context.applicationContext ?: context
        exec.execute {
            val ok = ArrayList<String>()
            runCatching {
                AnchorGuardianService.startIfEnabled(app)
                ok.add("守护服务")
            }
            runCatching {
                RefreezeAlarmReceiver.scheduleDailyChoreSlotAlarm(app, now)
                RefreezeAlarmReceiver.scheduleDiaryCheckinAlarm(app, now)
                RefreezeAlarmReceiver.scheduleNightCurfewAlarms(app, now)
                RefreezeAlarmReceiver.schedulePendingAiBatchAlarm(app, now)
                RefreezeAlarmReceiver.scheduleA11yHeartbeatAlarm(app, now)
                RefreezeAlarmReceiver.scheduleParkingLot2130Alarm(app, now)
                RefreezeAlarmReceiver.scheduleMorningPlan0830Alarm(app, now)
                ok.add("闹钟与批处理")
            }
            runCatching {
                YumaoKeepAliveJobService.schedulePersistedWatchdog(app)
                ok.add("保活Job")
            }
            runCatching {
                A11ySelfHealer.attemptAutoHealIfCooledDown(app, now, "revival_coord")
                ok.add("无障碍自愈")
            }
            onDone?.invoke("已恢复 ${ok.size}/4（$sourceTag）")
        }
    }
}
