package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import io.github.ccch1mneyyy.dsh_app.fish.anchor.R
import io.github.ccch1mneyyy.dsh_app.fish.anchor.YumaoApplication
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.MainActivity

/**
 * Wall-clock idempotent focus slice timer backed by `NextDb.active_slot`.
 * Completion transitions status to `VERIFYING` and sends a gentle chime/notification
 * (NO free +3m backdoor without verification).
 */
class MicroBlockService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            runCatching {
                val db = NextDb.get(this@MicroBlockService)
                val slot = db.getActiveSlot()
                val now = System.currentTimeMillis()
                if (slot.status != "RUNNING" || slot.endsMs <= 0L) {
                    stopForegroundCompat()
                    stopSelf()
                    return
                }
                if (now >= slot.endsMs) {
                    db.upsertActiveSlot(slot.copy(status = "VERIFYING"))
                    RefreezeAlarmReceiver.cancelMicroBlockAlarm(this@MicroBlockService)
                    RefreezeAlarmReceiver.triggerGentleChimeAndVibrate(this@MicroBlockService)
                    RefreezeAlarmReceiver.postNotification(
                        this@MicroBlockService,
                        7203,
                        "切片到点：${slot.title.ifBlank { "当前任务" }}",
                        "点开交 1 张近 20 分钟新图或口述回执，走三档收敛结算。",
                    )
                    stopForegroundCompat()
                    stopSelf()
                    return
                }
                val nm = getSystemService(NotificationManager::class.java)
                nm?.notify(NOTIF_ID, buildNotification(slot.title, slot.endsMs - now))
            }.onFailure {
                YumaoApplication.recordThrowable(applicationContext, "microblock_tick", it)
            }
            main.postDelayed(this, 5_000L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        var slot = io.github.ccch1mneyyy.dsh_app.fish.anchor.data.ActiveSlotRow()
        val started = runCatching {
            ensureChannel()
            slot = NextDb.get(this).getActiveSlot()
            val notif = buildNotification(slot.title, (slot.endsMs - System.currentTimeMillis()).coerceAtLeast(0L))
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIF_ID, notif)
            }
        }.onFailure {
            YumaoApplication.recordThrowable(applicationContext, "microblock_fgs", it)
        }.isSuccess
        if (!started) {
            runCatching { stopSelf() }
            return START_NOT_STICKY
        }
        if (slot.status != "RUNNING" || slot.endsMs <= 0L) {
            runCatching { stopForegroundCompat() }
            runCatching { stopSelf() }
            return START_NOT_STICKY
        }
        main.removeCallbacks(ticker)
        main.post(ticker)
        return START_STICKY
    }

    override fun onDestroy() {
        main.removeCallbacks(ticker)
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else stopForeground(true)
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "伴生专注切片计时", NotificationManager.IMPORTANCE_LOW),
                )
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun buildNotification(title: String, remainingMs: Long): Notification {
        val totalSec = (remainingMs / 1000L).toInt().coerceAtLeast(0)
        val openPi = PendingIntent.getActivity(
            this,
            7301,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val b = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Notification.Builder(this, CHANNEL_ID) else Notification.Builder(this)
        return b.setSmallIcon(R.drawable.ic_stat_live)
            .setContentTitle("专注切片 · %02d:%02d".format(totalSec / 60, totalSec % 60))
            .setContentText(title.ifBlank { "正在推进主线切片" })
            .setOngoing(true)
            .setContentIntent(openPi)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "companion_next_slice"
        private const val NOTIF_ID = 7301

        fun startOrResume(
            context: Context,
            matterId: String?,
            slotMode: String,
            title: String,
            boundPkg: String,
            durationMin: Int,
            verifyHint: String,
        ): Long {
            val app = context.applicationContext ?: context
            val now = System.currentTimeMillis()
            val db = NextDb.get(app)
            val existing = db.getActiveSlot()
            val endsMs = if (existing.status == "RUNNING" && existing.endsMs > now) {
                existing.endsMs
            } else {
                val safeDur = durationMin.coerceIn(2, 60)
                val end = now + io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TestClock.scaleDurationMs(app, safeDur * 60_000L, minMs = 3_000L)
                db.upsertActiveSlot(
                    existing.copy(
                        matterId = matterId,
                        slotMode = slotMode,
                        title = title.ifBlank { "专注切片" },
                        boundPkg = boundPkg,
                        durationMin = safeDur,
                        verifyHint = verifyHint,
                        status = "RUNNING",
                        retryCount = 0,
                        verdictTier = "",
                        startedMs = now,
                        endsMs = end,
                    ),
                )
                RefreezeAlarmReceiver.scheduleMicroBlockAlarm(app, end)
                end
            }
            val i = Intent(app, MicroBlockService::class.java)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) app.startForegroundService(i) else app.startService(i)
            }
            return endsMs
        }

        fun stopToIdle(context: Context) {
            val app = context.applicationContext ?: context
            RefreezeAlarmReceiver.cancelMicroBlockAlarm(app)
            val db = NextDb.get(app)
            db.upsertActiveSlot(db.getActiveSlot().copy(status = "IDLE", startedMs = 0L, endsMs = 0L, retryCount = 0))
            app.stopService(Intent(app, MicroBlockService::class.java))
        }
    }
}
