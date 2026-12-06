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
import android.os.PowerManager
import io.github.ccch1mneyyy.dsh_app.fish.anchor.R
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AccountabilityEscalator
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GovernanceRules
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveCardEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveCardKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.MainActivity
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.ProactivePopupActivity
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lightweight background guardian (zero AccessibilityService, zero Device Owner, zero black-screen bricking):
 * 1. Listens to `ACTION_USER_PRESENT` / `ACTION_SCREEN_OFF` to immediately catch up missed popups
 *    and detect prolonged offline daydreaming (>= 50m screen-off return).
 * 2. Runs a 3-minute off-UI-thread check during active daytime hours to snipe continuous
 *    non-exempt grey-zone leaking (`grey_leak_sniper_min`, default 25m inside a 35m window).
 */
class AnchorGuardianService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private val bgExec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "YumaoGuardianCheck").apply { isDaemon = true }
    }
    private val checkInFlight = AtomicBoolean(false)
    private var receiverRegistered = false

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent?) {
            val act = intent?.action ?: return
            val now = System.currentTimeMillis()
            when (act) {
                Intent.ACTION_SCREEN_OFF -> {
                    YumaoPrefs.setLastScreenOffWallMs(this@AnchorGuardianService, now)
                }
                Intent.ACTION_USER_PRESENT -> {
                    handleUserUnlock(now)
                }
            }
        }
    }

    private val periodicCheck = object : Runnable {
        override fun run() {
            if (!YumaoPrefs.guardianEnabled(this@AnchorGuardianService)) {
                stopForegroundCompat()
                stopSelf()
                return
            }
            if (checkInFlight.compareAndSet(false, true)) {
                bgExec.execute {
                    try {
                        runGreyLeakCheck(System.currentTimeMillis())
                    } finally {
                        checkInFlight.set(false)
                    }
                }
            }
            main.postDelayed(this, CHECK_INTERVAL_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunningFlag.set(true)
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                registerReceiver(screenReceiver, filter)
            }
            receiverRegistered = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!YumaoPrefs.guardianEnabled(this)) {
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }
        ensureChannel()
        val notif = buildNotification()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notif)
        }
        main.removeCallbacks(periodicCheck)
        main.postDelayed(periodicCheck, 20_000L)
        return START_STICKY
    }

    override fun onDestroy() {
        isRunningFlag.set(false)
        main.removeCallbacks(periodicCheck)
        if (receiverRegistered) {
            runCatching { unregisterReceiver(screenReceiver) }
            receiverRegistered = false
        }
        bgExec.shutdownNow()
        super.onDestroy()
    }

    private fun handleUserUnlock(now: Long) {
        if (!YumaoPrefs.guardianEnabled(this)) return
        val rules = YumaoDb.get(this).rulesMap()
        if (ProactiveCardEngine.shouldSuppressPopup(
                nowWallMs = now,
                microBlockEndWallMs = YumaoPrefs.microBlockEndWallMs(this),
                tempBreakEndWallMs = YumaoPrefs.tempUnfreezeUntilWallMs(this),
                screenInteractive = true,
                rules = rules,
            )
        ) {
            return
        }

        val pendingMs = YumaoPrefs.pendingProactivePopupWallMs(this)
        if (pendingMs > 0L && (now - pendingMs) in 0L..(4 * 3600_000L)) {
            YumaoPrefs.setPendingProactivePopupWallMs(this, 0L)
            fireProactiveCard(
                triggerReason = "熄屏期间错过的思考卡，解锁即刻补弹",
                forceKind = null,
            )
            return
        }

        val lastOff = YumaoPrefs.lastScreenOffWallMs(this)
        val lastLeakWall = YumaoPrefs.lastGreyLeakPopupWallMs(this)
        if (lastOff > 0L &&
            (now - lastOff) >= 50 * 60_000L &&
            (now - lastLeakWall) >= 45 * 60_000L
        ) {
            YumaoPrefs.setLastScreenOffWallMs(this, 0L)
            YumaoPrefs.setLastGreyLeakPopupWallMs(this, now)
            fireProactiveCard(
                triggerReason = "离屏超过 ${(now - lastOff) / 60_000L} 分钟，回归先定一个 15m 起手锚",
                forceKind = ProactiveCardKind.SCHEDULE_COMMIT,
            )
        }
    }

    private fun runGreyLeakCheck(now: Long) {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (pm?.isInteractive == false) return
        if (!UsageStatsCollector.hasUsageStatsAccess(this)) return

        // Audit active declared single-app break for multi-app hopping violations
        if (YumaoPrefs.tempUnfreezeUntilWallMs(this) > now && !YumaoPrefs.activeBreakPenaltyApplied(this)) {
            val audit = UsageStatsCollector.auditActiveBreakHoppingSync(this)
            if (audit != null && audit.violated) {
                YumaoPrefs.markActiveBreakPenaltyApplied(this)
                val rem = YumaoPrefs.addBreakBankMinutes(this, -audit.penaltyMin)
                YumaoDb.get(this).saveMemory(
                    kind = "fragment",
                    title = "⚠️ 放风切屏违约罚扣 -${audit.penaltyMin}m",
                    content = "${audit.reason} 当前放风存款余额 ${rem}m。",
                )
                main.post {
                    RefreezeAlarmReceiver.triggerGentleChimeAndVibrate(this@AnchorGuardianService)
                    RefreezeAlarmReceiver.postNotification(
                        this@AnchorGuardianService,
                        7209,
                        "⚠️ 放风违约罚扣 -${audit.penaltyMin}m（余额 ${rem}m）",
                        audit.reason,
                    )
                }
            }
        }

        val rules = YumaoDb.get(this).rulesMap()
        if (ProactiveCardEngine.shouldSuppressPopup(
                nowWallMs = now,
                microBlockEndWallMs = YumaoPrefs.microBlockEndWallMs(this),
                tempBreakEndWallMs = YumaoPrefs.tempUnfreezeUntilWallMs(this),
                screenInteractive = true,
                rules = rules,
            )
        ) {
            return
        }

        // 1. Escalate if user ignored / swiped away a dispatched popup notification >= 12m
        val dispatchedAt = YumaoPrefs.lastPopupDispatchedWallMs(this)
        if (dispatchedAt > 0L && (now - dispatchedAt) >= AccountabilityEscalator.IGNORED_POPUP_TIMEOUT_MIN * 60_000L) {
            YumaoPrefs.setLastPopupDispatchedWallMs(this, 0L)
            val outcome = AccountabilityEscalator.onPopupEscapedOrIgnored(YumaoPrefs.unansweredPopupStreak(this))
            YumaoPrefs.setUnansweredPopupStreak(this, outcome.nextStreak)
            if (outcome.breakBankPenaltyMin > 0) {
                YumaoPrefs.addBreakBankMinutes(this, -outcome.breakBankPenaltyMin)
            }
            if (outcome.tightenBlacklist) {
                EntertainmentFreezeController.freezeBlacklist(this, "ignored_popup_escalation")
            }
            YumaoDb.get(this).saveMemory(
                kind = "fragment",
                title = "⚠️ ${outcome.tier.label}",
                content = outcome.bannerMessage,
            )
            main.post {
                fireProactiveCard(
                    triggerReason = outcome.bannerMessage,
                    forceKind = null,
                    rescueMode = outcome.activateRescueMode,
                )
            }
            return
        }

        val cooldownMs = 30 * 60_000L
        if (now - YumaoPrefs.lastGreyLeakPopupWallMs(this) < cooldownMs) return

        val limit = GovernanceRules.resolveInt(rules, GovernanceRules.KEY_GREY_LEAK_SNIPER_MIN, 25).coerceIn(15, 60)
        val leakMin = UsageStatsCollector.queryRecentGreyLeakMinSync(this, windowMin = 35)
        if (leakMin >= limit) {
            YumaoPrefs.setLastGreyLeakPopupWallMs(this, now)
            main.post {
                fireProactiveCard(
                    triggerReason = "⚠️ 灰区连续漏电狙击：近 35m 内微信/浏览器累计 ${leakMin}m（阈值 ${limit}m）",
                    forceKind = ProactiveCardKind.USAGE_MIRROR,
                )
            }
            return
        }

        // 2. Awake idle-drift check: phone unlocked repeatedly for >= 45m while core study + AI stalled
        val todaySum = YumaoDb.get(this).summarizeDays(1).firstOrNull()
        if (todaySum != null) {
            val anchorMs = YumaoPrefs.lastDriftAnchorWallMs(this)
            if (anchorMs == 0L) {
                YumaoPrefs.updateDriftAnchor(this, now, todaySum.coreInvestedMin, todaySum.unlockCount)
            } else if (AccountabilityEscalator.shouldTriggerIdleDriftNudge(
                    nowWallMs = now,
                    lastActiveAnchorWallMs = anchorMs,
                    todayCoreMin = todaySum.coreInvestedMin,
                    lastRecordedCoreMin = YumaoPrefs.lastDriftCoreMin(this),
                    todayUnlocks = todaySum.unlockCount,
                    lastRecordedUnlocks = YumaoPrefs.lastDriftUnlocks(this),
                )
            ) {
                YumaoPrefs.updateDriftAnchor(this, now, todaySum.coreInvestedMin, todaySum.unlockCount)
                YumaoPrefs.setLastGreyLeakPopupWallMs(this, now)
                main.post {
                    fireProactiveCard(
                        triggerReason = "近 45m 解锁频繁且正事 0 推进，先锚定一个 10–15m 起手动作",
                        forceKind = ProactiveCardKind.SCHEDULE_COMMIT,
                        rescueMode = false,
                    )
                }
            } else if (todaySum.coreInvestedMin > YumaoPrefs.lastDriftCoreMin(this)) {
                YumaoPrefs.updateDriftAnchor(this, now, todaySum.coreInvestedMin, todaySum.unlockCount)
            }
        }
    }

    private fun fireProactiveCard(
        triggerReason: String,
        forceKind: ProactiveCardKind?,
        rescueMode: Boolean = false,
    ) {
        YumaoPrefs.setLastPopupDispatchedWallMs(this, System.currentTimeMillis())
        RefreezeAlarmReceiver.triggerGentleChimeAndVibrate(this)
        RefreezeAlarmReceiver.postPopupNotification(
            this,
            "⚡ 语锚轻守卫介入提醒",
            triggerReason,
        )
        if (RefreezeAlarmReceiver.canDrawOverlays(this)) {
            runCatching {
                startActivity(
                    Intent(this, ProactivePopupActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        putExtra(ProactivePopupActivity.EXTRA_TRIGGER_REASON, triggerReason)
                        putExtra(ProactivePopupActivity.EXTRA_RESCUE_MODE, rescueMode)
                        if (forceKind != null) {
                            putExtra(ProactivePopupActivity.EXTRA_FORCE_KIND, forceKind.name)
                        }
                    },
                )
            }
        }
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
                    NotificationChannel(CHANNEL_ID, "语锚轻守卫常驻感知", NotificationManager.IMPORTANCE_LOW),
                )
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun buildNotification(): Notification {
        val openPi = PendingIntent.getActivity(
            this,
            NOTIF_ID,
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
            .setContentTitle("🛡️ 语锚轻守卫 · 解锁补弹 + 灰区漏电狙击")
            .setContentText("零无障碍零锁死 · 仅在灰区连续漏电或久别亮屏时介入")
            .setOngoing(true)
            .setContentIntent(openPi)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "yumao_guardian_channel"
        private const val NOTIF_ID = 7309
        private const val CHECK_INTERVAL_MS = 3 * 60_000L
        private val isRunningFlag = AtomicBoolean(false)

        fun isRunning(): Boolean = isRunningFlag.get()

        fun startIfEnabled(context: Context) {
            val app = context.applicationContext ?: context
            if (!YumaoPrefs.guardianEnabled(app)) return
            val intent = Intent(app, AnchorGuardianService::class.java)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    app.startForegroundService(intent)
                } else {
                    app.startService(intent)
                }
            }
        }

        fun stop(context: Context) {
            val app = context.applicationContext ?: context
            runCatching { app.stopService(Intent(app, AnchorGuardianService::class.java)) }
        }
    }
}
