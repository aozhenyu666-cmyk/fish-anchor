package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Pure JVM Anti-Bypass Health & Stale-Off Proactive Reminder Engine:
 * Preserves safe fresh-install defaults while actively detecting when anti-uninstall,
 * Shizuku entertainment freeze, accessibility kernel, or sanctuary takeover have been
 * left turned off beyond a short grace window, emitting rate-limited proactive reminders.
 */
enum class AntiBypassSeverity {
    OK,
    WARN,
    CRITICAL,
}

data class AntiBypassCheckInput(
    val antiUninstallEnabled: Boolean,
    val shizukuFreezeEnabled: Boolean,
    val shizukuOnline: Boolean,
    val a11yAlive: Boolean,
    val sanctuaryOff: Boolean,
    val disabledSinceWallMs: Long,
    val lastReminderWallMs: Long,
    val nowWallMs: Long,
    val curfewStage: NightCurfewStage,
    val activeFocusRunning: Boolean,
    val activeBreakRunning: Boolean,
)

data class AntiBypassHealthVerdict(
    val allArmed: Boolean,
    val missingLabels: List<String>,
    val offMinutes: Int,
    val shouldRemind: Boolean,
    val severity: AntiBypassSeverity,
    val headline: String,
    val detail: String,
    val halfArmedShizukuOffline: Boolean = false,
)

object AntiBypassHealthEngine {
    const val STALE_OFF_GRACE_MIN = 30
    const val REMINDER_INTERVAL_MS = 120 * 60_000L
    const val CRITICAL_OFF_MIN = 240

    fun evaluate(input: AntiBypassCheckInput): AntiBypassHealthVerdict {
        val missing = ArrayList<String>(5)
        val halfArmedShizuku = input.shizukuFreezeEnabled && !input.shizukuOnline
        if (!input.antiUninstallEnabled) missing.add("防卸载/防设置绕过")
        if (!input.shizukuFreezeEnabled) {
            missing.add("Shizuku娱乐硬冻结")
        } else if (halfArmedShizuku) {
            missing.add("Shizuku服务离线(需点亮)")
        }
        if (input.sanctuaryOff) missing.add("时之轮圣殿接管")
        if (!input.a11yAlive) missing.add("无障碍守护内核")

        val allArmed = missing.isEmpty()
        if (allArmed) {
            return AntiBypassHealthVerdict(
                allArmed = true,
                missingLabels = emptyList(),
                offMinutes = 0,
                shouldRemind = false,
                severity = AntiBypassSeverity.OK,
                headline = "防绕过双锁与守护已全副武装",
                detail = "防卸载、Shizuku娱乐冻结、无障碍与圣殿接管均处于在线武装态。",
                halfArmedShizukuOffline = false,
            )
        }

        val offMinutes = if (input.disabledSinceWallMs > 0L && input.nowWallMs >= input.disabledSinceWallMs) {
            ((input.nowWallMs - input.disabledSinceWallMs) / 60_000L).toInt().coerceAtLeast(0)
        } else {
            0
        }

        val severity = if (offMinutes >= CRITICAL_OFF_MIN || !input.a11yAlive) {
            AntiBypassSeverity.CRITICAL
        } else {
            AntiBypassSeverity.WARN
        }

        val cooledDown = input.lastReminderWallMs <= 0L ||
            (input.nowWallMs - input.lastReminderWallMs) >= REMINDER_INTERVAL_MS
        val quietWindowBlocked = input.curfewStage == NightCurfewStage.NIGHT_HARD_CURFEW ||
            input.activeFocusRunning ||
            input.activeBreakRunning

        val shouldRemind = !quietWindowBlocked &&
            offMinutes >= STALE_OFF_GRACE_MIN &&
            cooledDown

        val missingStr = missing.joinToString(" / ")
        val headline = when {
            severity == AntiBypassSeverity.CRITICAL ->
                "⚠️ 防绕过防线已降级 ${offMinutes}m（缺：$missingStr）"
            halfArmedShizuku && missing.size == 1 ->
                "⚡ Shizuku 已掉线 · 娱乐冻结处于半武装态"
            else ->
                "🛡️ 防绕过开关未全开（已缺 ${offMinutes}m · 缺：$missingStr）"
        }
        val detail = if (halfArmedShizuku) {
            "开关虽开但 Shizuku 未激活，请点此打开 Shizuku 激活一次或进圣殿检查。"
        } else {
            "点此进圣殿一键重开「防卸载 + Shizuku 冻结」，堵住绕过漏洞。"
        }

        return AntiBypassHealthVerdict(
            allArmed = false,
            missingLabels = missing,
            offMinutes = offMinutes,
            shouldRemind = shouldRemind,
            severity = severity,
            headline = headline,
            detail = detail,
            halfArmedShizukuOffline = halfArmedShizuku,
        )
    }
}
