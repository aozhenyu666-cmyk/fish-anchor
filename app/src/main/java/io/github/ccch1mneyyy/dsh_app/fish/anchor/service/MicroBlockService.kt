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
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.MainActivity

/**
 * Wall-clock persisted, strictly idempotent 15/20m micro-block countdown service.
 * Switching apps or reopening UI NEVER resets an active countdown; completion only chimes and notifies.
 */
class MicroBlockService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            val endWall = YumaoPrefs.microBlockEndWallMs(this@MicroBlockService)
            val now = System.currentTimeMillis()
            if (endWall <= 0L) {
                stopForegroundCompat()
                stopSelf()
                return
            }
            if (now >= endWall) {
                val label = YumaoPrefs.microBlockLabel(this@MicroBlockService).ifBlank { "催命哨微块" }
                val dur = YumaoPrefs.microBlockDurationMin(this@MicroBlockService)
                YumaoPrefs.clearMicroBlockState(this@MicroBlockService)
                RefreezeAlarmReceiver.cancelMicroBlockAlarm(this@MicroBlockService)
                RefreezeAlarmReceiver.triggerGentleChimeAndVibrate(this@MicroBlockService)
                YumaoDb.get(this@MicroBlockService).saveMemory(
                    kind = "micro_block",
                    title = "微块完成：$label (${dur}m)",
                    content = "催命哨按时响铃，请回对话台或 Gemini 交出物理进度。",
                )
                RefreezeAlarmReceiver.postNotification(
                    this@MicroBlockService,
                    7203,
                    "⏰ 催命哨到点：$label",
                    "请花 30 秒回语锚对话台（或点进 Gemini）交草稿/口诀。",
                )
                stopForegroundCompat()
                stopSelf()
                return
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.notify(NOTIF_ID, buildRunningNotification(endWall - now))
            main.postDelayed(this, 5_000L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val endWall = YumaoPrefs.microBlockEndWallMs(this)
        if (endWall <= 0L) {
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }
        ensureChannel()
        val notif = buildRunningNotification((endWall - System.currentTimeMillis()).coerceAtLeast(0L))
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notif)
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
        if (Build.VERSION.SDK_INT >= 24) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            stopForeground(true)
        }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "催命哨微块计时", NotificationManager.IMPORTANCE_LOW),
                )
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun buildRunningNotification(remainingMs: Long): Notification {
        val label = YumaoPrefs.microBlockLabel(this).ifBlank { "专心微块" }
        val totalSec = (remainingMs / 1000L).toInt().coerceAtLeast(0)
        val mm = totalSec / 60
        val ss = totalSec % 60
        val openPi = PendingIntent.getActivity(
            this,
            7301,
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val b = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            Notification.Builder(this)
        }
        return b.setSmallIcon(R.drawable.ic_stat_live)
            .setContentTitle("⏱ 催命哨运行中 · %02d:%02d".format(mm, ss))
            .setContentText("当前微块：$label（切屏不重置，不强锁屏）")
            .setOngoing(true)
            .setContentIntent(openPi)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "yumao_micro_block"
        private const val NOTIF_ID = 7301

        /**
         * Starts a new micro-block if none is running; if one is already running, keeps existing
         * wall-clock deadline untouched (idempotent across screen switches).
         */
        fun startOrResume(context: Context, durationMin: Int, label: String): Pair<Boolean, Long> {
            val app = context.applicationContext ?: context
            val now = System.currentTimeMillis()
            val existingEnd = YumaoPrefs.microBlockEndWallMs(app)
            val alreadyActive = existingEnd > now
            val targetEnd = if (alreadyActive) {
                existingEnd
            } else {
                val mins = durationMin.coerceIn(5, 45)
                val endWall = now + mins * 60_000L
                YumaoPrefs.setMicroBlockState(app, endWall, label.ifBlank { "${mins}m 催命哨微块" }.take(60), mins)
                RefreezeAlarmReceiver.scheduleMicroBlockAlarm(app, endWall)
                endWall
            }
            val svcIntent = Intent(app, MicroBlockService::class.java)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    app.startForegroundService(svcIntent)
                } else {
                    app.startService(svcIntent)
                }
            }
            return !alreadyActive to targetEnd
        }

        fun stop(context: Context) {
            val app = context.applicationContext ?: context
            RefreezeAlarmReceiver.cancelMicroBlockAlarm(app)
            YumaoPrefs.clearMicroBlockState(app)
            app.stopService(Intent(app, MicroBlockService::class.java))
        }
    }
}
