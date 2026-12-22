package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.Context
import android.content.Intent
import android.os.Build
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.TimeModality
import java.util.concurrent.Executors

/**
 * OS-level pure-entertainment suspension controller via Shizuku (`pm suspend --user 0`).
 * Never suspends constitutional protected packages or hybrid buffer apps.
 */
object EntertainmentFreezeController {
    private val exec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "NextFreezeWorker").apply { isDaemon = true }
    }

    @Volatile var lastStatus: String = "待检查"
        private set

    fun isShizukuReady(): Pair<Boolean, String> = ShizukuProbeClient.checkStatus()

    fun openShizukuApp(context: Context): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(ProtectedAppPolicy.SHIZUKU_PACKAGE)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } ?: return false
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun isPackageSystemSuspended(context: Context, pkg: String): Boolean {
        if (pkg.isBlank()) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { context.packageManager.isPackageSuspended(pkg) }.getOrDefault(false)
        } else {
            false
        }
    }

    fun getFreezeTargets(context: Context): List<String> =
        ProtectedAppPolicy.sanitizeTier3OnlyFreezeTargets(
            blacklistPackages = NextPrefs.blacklistPackages(context),
            lifeUtilityPackages = NextPrefs.lifeUtilityPackages(context),
            studyWorkPackages = NextPrefs.studyToolPackages(context) + NextPrefs.bufferHybridPackages(context),
            extraSafePackages = NextPrefs.extraSafePackages(context),
            ownPackage = context.packageName,
        )

    fun countActuallySuspendedBlacklist(context: Context): Int {
        val app = context.applicationContext ?: context
        val targets = getFreezeTargets(app)
        val count = targets.count { isPackageSystemSuspended(app, it) }
        NextPrefs.setLastKnownSuspendedCount(app, count)
        return count
    }

    fun autoFreezeIfWorkMode(context: Context, reason: String, throttleMs: Long = 60_000L, force: Boolean = false) {
        val app = context.applicationContext ?: context
        if (NextPrefs.timeModality(app) == TimeModality.LEISURE) return
        val evalNow = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TestClock.nowMs(app)
        if (evalNow < NextPrefs.activePassUntilMs(app)) return
        val last = NextPrefs.lastAutoFreezeMs(app)
        if (!force && last > 0L && (System.currentTimeMillis() - last) in 0L until throttleMs) return
        NextPrefs.setLastAutoFreezeMs(app, System.currentTimeMillis())
        freezeBlacklist(app, reason) { _, _ ->
            runCatching { countActuallySuspendedBlacklist(app) }
        }
    }

    fun freezeBlacklist(context: Context, reason: String, onDone: ((Boolean, String) -> Unit)? = null) {
        val app = context.applicationContext ?: context
        if (NextPrefs.timeModality(app) == TimeModality.LEISURE) {
            unfreezeAll(app, "pure_leisure", onDone)
            return
        }
        if (!NextPrefs.shizukuFreezeEnabled(app)) {
            lastStatus = "伴侣模式运行中（冻结开关已关闭）"
            onDone?.invoke(false, lastStatus)
            return
        }
        val (ready, code) = isShizukuReady()
        if (!ready) {
            lastStatus = if (code == "shizuku_offline") "Shizuku 未启动（伴侣模式运行中）" else "Shizuku 未授权（伴侣模式运行中）"
            onDone?.invoke(false, lastStatus)
            return
        }
        val targets = getFreezeTargets(app)
        if (targets.isEmpty()) {
            lastStatus = "娱乐黑名单为空"
            onDone?.invoke(false, lastStatus)
            return
        }
        exec.execute {
            val cmd = ProtectedAppPolicy.buildSuspendShellCmd(targets)
            val (out, detail) = ShizukuProbeClient.runShellCommand(app, cmd)
            val ok = out != null && out.contains("SUSPENDED:")
            lastStatus = if (ok) "已冻结 ${targets.size} 个纯娱乐应用（$reason）" else "冻结未完成（$detail）"
            onDone?.invoke(ok, lastStatus)
        }
    }

    fun unfreezeAll(context: Context, reason: String, onDone: ((Boolean, String) -> Unit)? = null) {
        val app = context.applicationContext ?: context
        val (ready, _) = isShizukuReady()
        if (!ready) {
            lastStatus = "Shizuku 离线，伴侣模式已放行"
            onDone?.invoke(true, lastStatus)
            return
        }
        val all = ProtectedAppPolicy.allUnfreezeTargets(
            NextPrefs.blacklistPackages(app) + NextPrefs.bufferHybridPackages(app),
            app.packageName,
        )
        exec.execute {
            val (out, detail) = ShizukuProbeClient.runShellCommand(app, ProtectedAppPolicy.buildUnsuspendShellCmd(all))
            val ok = out != null && out.contains("UNSUSPENDED:")
            lastStatus = if (ok) "已全部解冻（$reason）" else "解冻未完成（$detail）"
            onDone?.invoke(ok, lastStatus)
        }
    }

    internal const val MAX_SINGLE_PASS_MIN = 60
    internal fun clampPassMinutes(minutes: Int): Int = minutes.coerceIn(1, MAX_SINGLE_PASS_MIN)

    fun grantSingleAppPass(
        context: Context,
        pkg: String,
        minutes: Int,
        cooldownAfterMin: Int = 12,
        onDone: ((Boolean, String) -> Unit)? = null,
    ) {
        val app = context.applicationContext ?: context
        val safeMin = clampPassMinutes(minutes)
        val wallNow = System.currentTimeMillis()
        val evalNow = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TestClock.nowMs(app, wallNow)
        val durMs = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TestClock.scaleDurationMs(app, safeMin * 60_000L)
        val evalUntil = evalNow + safeMin * 60_000L
        NextPrefs.setActivePass(app, pkg, evalUntil)
        NextPrefs.setGlobalRedeemCooldownUntilMs(app, evalUntil + cooldownAfterMin.coerceIn(3, 60) * 60_000L)
        RefreezeAlarmReceiver.scheduleRefreezeAlarm(app, wallNow + durMs)

        val (ready, _) = isShizukuReady()
        if (!ready) {
            lastStatus = "伴侣模式放行 ${safeMin}m"
            onDone?.invoke(true, lastStatus)
            return
        }
        exec.execute {
            val (out, detail) = ShizukuProbeClient.runShellCommand(app, ProtectedAppPolicy.buildUnsuspendShellCmd(listOf(pkg)))
            val ok = out != null && out.contains("UNSUSPENDED:")
            lastStatus = if (ok) "已临时解冻 ${safeMin}m" else "解冻提示：$detail"
            onDone?.invoke(ok, lastStatus)
        }
    }
}
