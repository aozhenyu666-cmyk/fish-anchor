package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextPrefs
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Offline-first Accessibility Self-Healer & Shizuku one-tap core permission granter.
 * Always runs off the main thread so ShizukuProbeClient never rejects binding.
 */
object A11ySelfHealer {
    private const val COOLDOWN_MS = 90_000L
    private val exec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "YumaoA11yHeal").apply { isDaemon = true }
    }
    private val main: Handler by lazy { Handler(Looper.getMainLooper()) }
    private val healInFlight = AtomicBoolean(false)

    fun hasOfflineSecureWritePermission(context: Context): Boolean = runCatching {
        context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    fun buildPermanentSelfHealGrantScript(pkgName: String, a11yComponentFlat: String): String = buildString {
        append("pm grant $pkgName android.permission.WRITE_SECURE_SETTINGS >/dev/null 2>&1 || true; ")
        append("cmd appops set $pkgName ACCESS_RESTRICTED_SETTINGS allow >/dev/null 2>&1 || true; ")
        append("cmd appops set $pkgName GET_USAGE_STATS allow >/dev/null 2>&1 || true; ")
        append("cmd appops set $pkgName SYSTEM_ALERT_WINDOW allow >/dev/null 2>&1 || true; ")
        append("cmd appops set $pkgName SCHEDULE_EXACT_ALARM allow >/dev/null 2>&1 || true; ")
        append("cmd appops set $pkgName RUN_IN_BACKGROUND allow >/dev/null 2>&1 || true; ")
        append("cmd appops set $pkgName RUN_ANY_IN_BACKGROUND allow >/dev/null 2>&1 || true; ")
        append("cmd appops set $pkgName START_FOREGROUND allow >/dev/null 2>&1 || true; ")
        append("cmd appops set $pkgName WAKE_LOCK allow >/dev/null 2>&1 || true; ")
        append("cmd appops set $pkgName BOOT_COMPLETED allow >/dev/null 2>&1 || true; ")
        append("cmd appops set $pkgName AUTO_START allow >/dev/null 2>&1 || true; ")
        append("cmd appops set $pkgName SYSTEM_EXEMPT_FROM_HIBERNATION allow >/dev/null 2>&1 || true; ")
        append("cmd deviceidle whitelist +$pkgName >/dev/null 2>&1 || true; ")
        append("dumpsys deviceidle whitelist +$pkgName >/dev/null 2>&1 || true; ")
        append("am set-standby-bucket $pkgName active >/dev/null 2>&1 || true; ")
        append("CUR=$(settings get secure enabled_accessibility_services 2>/dev/null); ")
        append("case \":\$CUR:\" in *\":$a11yComponentFlat:\"*) ;; *) ")
        append("if [ -z \"\$CUR\" ] || [ \"\$CUR\" = \"null\" ]; then NEXT=\"$a11yComponentFlat\"; else NEXT=\"\$CUR:$a11yComponentFlat\"; fi; ")
        append("settings put secure enabled_accessibility_services \"\$NEXT\"; ;; esac; ")
        append("settings put secure accessibility_enabled 1 >/dev/null 2>&1 || true; ")
        append("echo SELF_HEAL_GRANT_OK")
    }

    fun buildUpdatedEnabledServicesList(
        currentRaw: String?,
        flatComponent: String,
        shortComponent: String,
        enable: Boolean,
    ): String {
        val items = currentRaw.orEmpty()
            .split(':')
            .map { it.trim() }
            .filter { it.isNotEmpty() && it != flatComponent && it != shortComponent }
            .toMutableList()
        if (enable && flatComponent.isNotBlank()) items.add(flatComponent)
        return items.joinToString(":")
    }

    fun attemptAutoHealIfCooledDown(context: Context, nowMs: Long = System.currentTimeMillis(), triggerTag: String = "auto"): Boolean {
        val app = context.applicationContext ?: context
        if (!NextPrefs.a11yGuardEnabled(app)) return false
        val settingsOn = AnchorA11yService.isEnabledInSettings(app)
        val alive = AnchorA11yService.instance != null
        if (settingsOn && alive) return true
        val last = NextPrefs.lastA11yHealWallMs(app)
        if (last > 0L && nowMs - last < COOLDOWN_MS) return false
        NextPrefs.setLastA11yHealWallMs(app, nowMs)
        val reason = "$triggerTag:${if (!settingsOn) "off" else "zombie"}"
        attemptSoftRestartA11y(app, triggerReason = reason, onDone = null)
        return true
    }

    fun grantAllCorePermissionsViaShizuku(context: Context, onDone: ((Boolean, String) -> Unit)? = null) {
        val app = context.applicationContext ?: context
        exec.execute {
            val (ready, code) = ShizukuProbeClient.checkStatus()
            if (!ready) {
                val msg = if (code == "shizuku_offline") "Shizuku 未启动，请先打开 Shizuku 或手动授权" else "Shizuku 未授权，请先点击授权"
                NextPrefs.setLastA11ySelfHealStatus(app, msg)
                main.post { onDone?.invoke(false, msg) }
                return@execute
            }
            val flat = ComponentName(app, AnchorA11yService::class.java).flattenToString()
            val script = buildPermanentSelfHealGrantScript(app.packageName, flat)
            val (out, detail) = ShizukuProbeClient.runShellCommand(app, script)
            val ok = out?.contains("SELF_HEAL_GRANT_OK") == true
            val msg = if (ok) "已完成 12 项提权固化并启用无障碍守卫" else "提权未完成（$detail）"
            NextPrefs.setLastA11ySelfHealStatus(app, msg)
            main.post { onDone?.invoke(ok, msg) }
        }
    }

    fun attemptSoftRestartA11y(
        context: Context,
        triggerReason: String = "manual",
        onDone: ((Boolean, String) -> Unit)? = null,
    ) {
        val app = context.applicationContext ?: context
        if (!healInFlight.compareAndSet(false, true)) {
            main.post { onDone?.invoke(false, "无障碍自愈正在执行中") }
            return
        }
        NextPrefs.setLastA11ySelfHealStatus(app, "正在软重启无障碍（$triggerReason）")
        exec.execute {
            val pm = app.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
            val wl = runCatching { pm?.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "yumao:a11y_heal")?.apply { setReferenceCounted(false); acquire(8_000L) } }.getOrNull()
            try {
                val cn = ComponentName(app, AnchorA11yService::class.java)
                val flat = cn.flattenToString(); val short = cn.flattenToShortString()
                val settingsWereOn = AnchorA11yService.isEnabledInSettings(app)
                var toggled = false
                if (hasOfflineSecureWritePermission(app)) {
                    toggled = if (!settingsWereOn) enableOnlyViaSecureSettings(app, flat, short) else toggleViaSecureSettings(app, flat, short)
                }
                if (!toggled) {
                    val (shizukuOk, _) = ShizukuProbeClient.checkStatus()
                    if (shizukuOk) {
                        val (out, _) = ShizukuProbeClient.runShellCommand(app, buildPermanentSelfHealGrantScript(app.packageName, flat))
                        toggled = out?.contains("SELF_HEAL_GRANT_OK") == true
                        if (hasOfflineSecureWritePermission(app)) {
                            if (!AnchorA11yService.isEnabledInSettings(app)) enableOnlyViaSecureSettings(app, flat, short) else toggleViaSecureSettings(app, flat, short)
                        }
                    }
                }
                if (!toggled) {
                    val msg = "缺少离线自愈权且 Shizuku 离线，请手动开启无障碍"
                    NextPrefs.setLastA11ySelfHealStatus(app, msg)
                    recordHealOutcome(app, triggerReason, false, msg)
                    main.post { onDone?.invoke(false, msg) }
                    return@execute
                }
                main.postDelayed({
                    val alive = AnchorA11yService.instance != null
                    val msg = if (alive) "自愈成功：无障碍内核已上线" else "开关已重切，但内核仍未绑定"
                    NextPrefs.setLastA11ySelfHealStatus(app, msg)
                    recordHealOutcome(app, triggerReason, alive, msg)
                    onDone?.invoke(alive, msg)
                }, 2_500L)
            } finally {
                runCatching { if (wl?.isHeld == true) wl.release() }
                healInFlight.set(false)
            }
        }
    }

    private fun recordHealOutcome(app: Context, source: String, ok: Boolean, detail: String) {
        NextPrefs.appendA11yHealLog(app, source, ok, detail)
        if (ok) {
            NextPrefs.setA11yHealFailStreak(app, 0)
            return
        }
        val streak = NextPrefs.a11yHealFailStreak(app) + 1
        NextPrefs.setA11yHealFailStreak(app, streak)
        if (streak >= 2) {
            runCatching {
                val nm = app.getSystemService(android.app.NotificationManager::class.java) ?: return
                val ch = "companion_next_alerts"
                if (nm.getNotificationChannel(ch) == null) {
                    nm.createNotificationChannel(android.app.NotificationChannel(ch, "伴生提醒", android.app.NotificationManager.IMPORTANCE_HIGH))
                }
                val pi = android.app.PendingIntent.getActivity(
                    app, 7215,
                    android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                    android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
                )
                nm.notify(7215, android.app.Notification.Builder(app, ch)
                    .setSmallIcon(io.github.ccch1mneyyy.dsh_app.fish.anchor.R.drawable.ic_stat_live)
                    .setContentTitle("无障碍自愈连续失败（${streak}次）")
                    .setContentText("点击直达系统无障碍设置手动重开「伴生」")
                    .setAutoCancel(true).setContentIntent(pi).build())
            }
        }
    }

    private fun enableOnlyViaSecureSettings(app: Context, flat: String, short: String): Boolean = runCatching {
        val cr = app.contentResolver
        val cur = Settings.Secure.getString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        Settings.Secure.putString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, buildUpdatedEnabledServicesList(cur, flat, short, enable = true))
        Settings.Secure.putInt(cr, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
        true
    }.getOrDefault(false)

    private fun toggleViaSecureSettings(app: Context, flat: String, short: String): Boolean = runCatching {
        val cr = app.contentResolver
        val cur = Settings.Secure.getString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        val without = buildUpdatedEnabledServicesList(cur, flat, short, enable = false)
        Settings.Secure.putString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, without)
        Thread.sleep(1_200L)
        val withSvc = buildUpdatedEnabledServicesList(without, flat, short, enable = true)
        Settings.Secure.putString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, withSvc)
        Settings.Secure.putInt(cr, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
        true
    }.getOrDefault(false)
}
