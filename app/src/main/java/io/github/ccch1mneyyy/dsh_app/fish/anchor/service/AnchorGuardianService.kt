package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import io.github.ccch1mneyyy.dsh_app.fish.anchor.R
import io.github.ccch1mneyyy.dsh_app.fish.anchor.YumaoApplication
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MatterSchedulerEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.TimeModality
import io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.LiveSoftKeepaliveBanner
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.MainActivity

/**
 * Companion Next lightweight foreground guardian:
 * - Recomputes matter decay scores on unlock (`ACTION_USER_PRESENT`).
 * - Gentle Live keepalive during active work slices:
 *   > 30s offline -> non-blocking top banner; > 90s -> soft return to recovery view.
 *   ZERO bank penalty, ZERO cooldown lock.
 */
class AnchorGuardianService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private var softRecoveryFiredForDropMs = 0L
    private var receiverRegistered = false

    private val unlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_USER_PRESENT) {
                runCatching { MatterSchedulerEngine.recomputeAllDecay(applicationContext) }
            }
        }
    }

    private val liveMonitor = object : Runnable {
        override fun run() {
            runCatching { checkGentleLiveKeepalive() }
                .onFailure { YumaoApplication.recordThrowable(applicationContext, "guardian_tick", it) }
            main.postDelayed(this, 5_000L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        runCatching {
            val filter = IntentFilter(Intent.ACTION_USER_PRESENT)
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(unlockReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                registerReceiver(unlockReceiver, filter)
            }
            receiverRegistered = true
        }.onFailure {
            YumaoApplication.recordThrowable(applicationContext, "guardian_register", it)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val started = runCatching {
            ensureChannel()
            val notif = buildNotification()
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIF_ID, notif)
            }
        }.onFailure {
            YumaoApplication.recordThrowable(applicationContext, "guardian_fgs", it)
        }.isSuccess
        if (!started) {
            runCatching { stopSelf() }
            return START_NOT_STICKY
        }
        main.removeCallbacks(liveMonitor)
        main.post(liveMonitor)
        return START_STICKY
    }

    override fun onDestroy() {
        main.removeCallbacks(liveMonitor)
        if (receiverRegistered) {
            runCatching { unregisterReceiver(unlockReceiver) }
            receiverRegistered = false
        }
        LiveSoftKeepaliveBanner.dismiss(this)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun checkGentleLiveKeepalive() {
        val now = System.currentTimeMillis()
        val modality = NextPrefs.timeModality(this)
        val slot = NextDb.get(this).getActiveSlot()
        val shouldWatch = modality == TimeModality.WORK && slot.status == "RUNNING" && !AnchorA11yService.ownUiResumed
        if (!shouldWatch) {
            NextPrefs.setLiveOfflineSinceMs(this, 0L)
            softRecoveryFiredForDropMs = 0L
            LiveSoftKeepaliveBanner.dismiss(this)
            return
        }
        if (AnchorLiveNotifListener.liveNotificationActive) {
            NextPrefs.setLiveOfflineSinceMs(this, 0L)
            softRecoveryFiredForDropMs = 0L
            LiveSoftKeepaliveBanner.dismiss(this)
            return
        }
        val since = NextPrefs.liveOfflineSinceMs(this)
        if (since <= 0L) {
            NextPrefs.setLiveOfflineSinceMs(this, now)
            return
        }
        val offSec = (now - since) / 1000L
        if (offSec in 30L..89L) {
            LiveSoftKeepaliveBanner.show(
                this,
                "Live 暂时离线（${offSec}s）",
                "不影响计时与银行余额，可随时点重连",
            )
        } else if (offSec >= 90L && softRecoveryFiredForDropMs != since) {
            softRecoveryFiredForDropMs = since
            LiveSoftKeepaliveBanner.dismiss(this)
            val recover = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra("open_tab", "p04")
                putExtra("live_soft_recover", true)
            }
            runCatching { startActivity(recover) }
        }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "伴生后台守护", NotificationManager.IMPORTANCE_LOW),
                )
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun buildNotification(): Notification {
        val pi = PendingIntent.getActivity(
            this,
            7101,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val b = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Notification.Builder(this, CHANNEL_ID) else Notification.Builder(this)
        return b.setSmallIcon(R.drawable.ic_stat_live)
            .setContentTitle("伴生 · Next 守护中")
            .setContentText("后台多维并行，前台单点显露")
            .setOngoing(true)
            .setContentIntent(pi)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "companion_next_guardian"
        private const val NOTIF_ID = 7101

        fun startIfEnabled(context: Context) {
            val app = context.applicationContext ?: context
            val i = Intent(app, AnchorGuardianService::class.java)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) app.startForegroundService(i) else app.startService(i)
            }
        }
    }
}
