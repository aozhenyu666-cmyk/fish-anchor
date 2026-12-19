package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchOutcome
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * V15 Offline Accessibility Self-Healer (zero Wi-Fi / wireless ADB dependency once granted):
 * 1. One-time Shizuku grant of `WRITE_SECURE_SETTINGS` + `ACCESS_RESTRICTED_SETTINGS`.
 * 2. Offline `Settings.Secure` toggle (disable -> 650ms -> enable + `accessibility_enabled=1`) without
 *    disturbing Gemini Guided Vision or other user accessibility services.
 * 3. Verifies actual `AnchorA11yService.instance != null` after 2.4s to detect OriginOS firmware overrides.
 */
object A11ySelfHealer {
    private const val AUTO_HEAL_COOLDOWN_MS = 90_000L
    private val exec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "YumaoA11yHeal").apply { isDaemon = true }
    }
    private val main: Handler by lazy { Handler(Looper.getMainLooper()) }
    private val healInFlight = AtomicBoolean(false)

    fun hasOfflineSecureWritePermission(context: Context): Boolean = runCatching {
        context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    fun buildPermanentSelfHealGrantScript(pkgName: String): String = buildString {
        append("pm grant $pkgName android.permission.WRITE_SECURE_SETTINGS >/dev/null 2>&1 || true; ")
        append("cmd appops set $pkgName ACCESS_RESTRICTED_SETTINGS allow >/dev/null 2>&1 || true; ")
        append("cmd appops set $pkgName RUN_IN_BACKGROUND allow >/dev/null 2>&1 || true; ")
        append("cmd appops set $pkgName RUN_ANY_IN_BACKGROUND allow >/dev/null 2>&1 || true; ")
        append("cmd appops set $pkgName START_FOREGROUND allow >/dev/null 2>&1 || true; ")
        append("cmd appops set $pkgName WAKE_LOCK allow >/dev/null 2>&1 || true; ")
        append("cmd appops set $pkgName SYSTEM_ALERT_WINDOW allow >/dev/null 2>&1 || true; ")
        append("cmd appops set $pkgName SCHEDULE_EXACT_ALARM allow >/dev/null 2>&1 || true; ")
        append("cmd appops set $pkgName BOOT_COMPLETED allow >/dev/null 2>&1 || true; ")
        append("cmd appops set $pkgName AUTO_START allow >/dev/null 2>&1 || true; ")
        append("dumpsys deviceidle whitelist +$pkgName >/dev/null 2>&1 || true; ")
        append("am set-standby-bucket $pkgName active >/dev/null 2>&1 || true; ")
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
            .filter { it.isNotEmpty() }
            .filterNot { it == flatComponent || it == shortComponent }
            .toMutableList()
        if (enable && flatComponent.isNotBlank()) {
            items.add(flatComponent)
        }
        return items.joinToString(":")
    }

    fun grantPermanentSelfHealViaShizuku(
        context: Context,
        onDone: ((Boolean, String) -> Unit)? = null,
    ) {
        val app = context.applicationContext ?: context
        val (ready, code) = ShizukuProbeClient.checkStatus()
        if (!ready) {
            val msg = if (code == "shizuku_offline") "Shizuku 离线，无法初次固化离线自愈权" else "Shizuku 未授权"
            YumaoPrefs.setLastA11ySelfHealStatus(app, msg)
            onDone?.invoke(false, msg)
            return
        }
        exec.execute {
            val script = buildPermanentSelfHealGrantScript(app.packageName)
            val (out, detail) = ShizukuProbeClient.runShellCommand(app, script)
            val grantedNow = hasOfflineSecureWritePermission(app)
            val ok = (out?.contains("SELF_HEAL_GRANT_OK") == true) && grantedNow
            val msg = if (ok) {
                "已永久固化离线无障碍自愈权（WRITE_SECURE_SETTINGS），断网也能一键软重启"
            } else if (grantedNow) {
                "已持有离线自愈权 ($detail)"
            } else {
                "固化未成功 ($detail)：请确认 Shizuku 授权后重试"
            }
            YumaoPrefs.setLastA11ySelfHealStatus(app, msg)
            main.post { onDone?.invoke(ok || grantedNow, msg) }
        }
    }

    fun attemptAutoHealIfCooledDown(context: Context, nowMs: Long = System.currentTimeMillis()): Boolean {
        val app = context.applicationContext ?: context
        if (AnchorA11yService.instance != null) return false
        if (!YumaoPrefs.a11yGuardEnabled(app)) return false
        val lastMs = YumaoPrefs.lastA11ySelfHealWallMs(app)
        if (lastMs > 0L && (nowMs - lastMs) < AUTO_HEAL_COOLDOWN_MS) return false
        attemptSoftRestartA11y(app, triggerReason = "watchdog_auto_heal", onDone = null)
        return true
    }

    fun attemptSoftRestartA11y(
        context: Context,
        triggerReason: String = "manual",
        onDone: ((Boolean, String) -> Unit)? = null,
    ) {
        val app = context.applicationContext ?: context
        if (!healInFlight.compareAndSet(false, true)) {
            main.post { onDone?.invoke(false, "无障碍软重启正在进行中…") }
            return
        }
        val now = System.currentTimeMillis()
        YumaoPrefs.setLastA11ySelfHealStatus(app, "正在软重启无障碍 ($triggerReason)…", now)

        exec.execute {
            try {
                val cn = ComponentName(app, AnchorA11yService::class.java)
                val flat = cn.flattenToString()
                val short = cn.flattenToShortString()
                var toggled = false

                if (hasOfflineSecureWritePermission(app)) {
                    toggled = toggleViaSecureSettings(app, flat, short)
                }
                if (!toggled) {
                    val (shizukuOk, _) = ShizukuProbeClient.checkStatus()
                    if (shizukuOk) {
                        val grantAndRestart = buildPermanentSelfHealGrantScript(app.packageName) +
                            "; settings put secure accessibility_enabled 1 >/dev/null 2>&1 || true"
                        ShizukuProbeClient.runShellCommand(app, grantAndRestart)
                        if (hasOfflineSecureWritePermission(app)) {
                            toggled = toggleViaSecureSettings(app, flat, short)
                        }
                    }
                }

                if (!toggled) {
                    val msg = "无障碍重启受限：缺少离线自愈权且 Shizuku 离线，请点「跳转无障碍页」手动开一次"
                    YumaoPrefs.setLastA11ySelfHealStatus(app, msg)
                    main.post { onDone?.invoke(false, msg) }
                    return@execute
                }

                main.postDelayed({
                    val alive = AnchorA11yService.instance != null
                    val verdict = if (alive) {
                        "离线软重启成功：无障碍内核已重绑上线 ($triggerReason)"
                    } else {
                        "已切换系统开关但 OriginOS 尚未唤醒绑定，请去系统无障碍开关复核"
                    }
                    YumaoPrefs.setLastA11ySelfHealStatus(app, verdict)
                    YumaoDb.get(app).logDispatchEvent(
                        channel = "a11y_heal",
                        target = if (alive) "无障碍自愈成功" else "自愈待手动复核",
                        outcome = if (alive) DispatchOutcome.COMPLETED else DispatchOutcome.ESCAPED,
                        verdictText = verdict,
                    )
                    if (!alive) {
                        SelfDiagnosticCollector.record(
                            app,
                            category = "a11y_drop",
                            source = triggerReason,
                            detail = mapOf("status" to verdict),
                        )
                        runCatching {
                            val nm = app.getSystemService(android.app.NotificationManager::class.java)
                            val chId = "yumao_health_alert"
                            if (android.os.Build.VERSION.SDK_INT >= 26) {
                                nm?.createNotificationChannel(
                                    android.app.NotificationChannel(
                                        chId,
                                        "伴生权限掉线修复提醒",
                                        android.app.NotificationManager.IMPORTANCE_HIGH,
                                    ),
                                )
                            }
                            val fixIntent = android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            val pi = android.app.PendingIntent.getActivity(
                                app,
                                26120,
                                fixIntent,
                                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
                            )
                            val notif = android.app.Notification.Builder(app, chId)
                                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                                .setContentTitle("伴生 · 无障碍守卫已掉线")
                                .setContentText("点击直达系统无障碍开关一键恢复锁机与时长统计")
                                .setContentIntent(pi)
                                .setAutoCancel(true)
                                .build()
                            nm?.notify(26120, notif)
                        }
                    }
                    onDone?.invoke(alive, verdict)
                }, 2_400L)
            } finally {
                healInFlight.set(false)
            }
        }
    }

    private fun toggleViaSecureSettings(app: Context, flat: String, short: String): Boolean {
        return runCatching {
            val cr = app.contentResolver
            val cur = Settings.Secure.getString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            val withoutSelf = buildUpdatedEnabledServicesList(cur, flat, short, enable = false)
            val withSelf = buildUpdatedEnabledServicesList(cur, flat, short, enable = true)
            Settings.Secure.putString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, withoutSelf)
            Thread.sleep(650L)
            Settings.Secure.putString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, withSelf)
            Settings.Secure.putInt(cr, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
            true
        }.getOrDefault(false)
    }
}
