package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Pure JVM-testable Pulse Scouting Pass Engine:
 * Allows short, non-consecutive, high-frequency bursts (3m x 10/day with mandatory 12m cooldown)
 * for dual-nature platforms (Xiaohongshu, Douyin, Bilibili) to scout job/study tips without sliding
 * into continuous algorithmic feeds.
 */
data class ScoutingPulseDecision(
    val allowed: Boolean,
    val reason: String,
    val remainingToday: Int,
    val cooldownRemainingSec: Int,
    val pulseMinutes: Int,
    val badgeText: String,
)

object ScoutingPulseEngine {
    const val PASS_TYPE_SCOUTING = "scouting_pulse"
    const val DEFAULT_PULSE_MINUTES = 3
    const val DEFAULT_DAILY_MAX_PULSES = 10
    const val DEFAULT_COOLDOWN_MIN = 12
    const val DRIFT_PENALTY_COOLDOWN_MIN = 25
    const val WINDOW_START_MIN = 9 * 60 + 30
    const val WINDOW_END_MIN = 22 * 60

    val SCOUTING_ELIGIBLE_PACKAGES: Set<String> = setOf(
        "com.xingin.xhs",
        "com.ss.android.ugc.aweme",
        "com.ss.android.ugc.aweme.lite",
        "tv.danmaku.bili",
        "com.bilibili.app.in",
    )

    val PRESET_KEYWORDS: List<String> = listOf(
        "求职职人 内推 经验",
        "简历修改 面试避坑",
        "行测资料分析 速算技巧",
        "申论 公考 备考",
    )

    fun isScoutingEligiblePackage(pkg: String?): Boolean {
        val clean = pkg?.trim()?.lowercase().orEmpty()
        return clean in SCOUTING_ELIGIBLE_PACKAGES
    }

    fun evaluatePulseRequest(
        pkg: String?,
        hourOfDay: Int,
        minuteOfHour: Int,
        nowMs: Long,
        usedToday: Int,
        nextAllowedWallMs: Long,
        focusSliceRunning: Boolean,
        dailyMax: Int = DEFAULT_DAILY_MAX_PULSES,
        pulseMinutes: Int = DEFAULT_PULSE_MINUTES,
    ): ScoutingPulseDecision {
        val maxSafe = dailyMax.coerceIn(1, 20)
        val safeUsed = usedToday.coerceAtLeast(0)
        val rem = (maxSafe - safeUsed).coerceAtLeast(0)
        val safeMin = pulseMinutes.coerceIn(1, 10)
        val badge = "🔍 职人侦察脉冲（${safeMin}m · 余 $rem/$maxSafe 次）"

        if (!isScoutingEligiblePackage(pkg)) {
            return ScoutingPulseDecision(
                allowed = false,
                reason = "当前应用不支持情报侦察脉冲",
                remainingToday = rem,
                cooldownRemainingSec = 0,
                pulseMinutes = safeMin,
                badgeText = badge,
            )
        }
        if (focusSliceRunning) {
            return ScoutingPulseDecision(
                allowed = false,
                reason = "当前专注切片计时中，完成后才可开侦察脉冲",
                remainingToday = rem,
                cooldownRemainingSec = 0,
                pulseMinutes = safeMin,
                badgeText = badge,
            )
        }
        val totalMin = hourOfDay.coerceIn(0, 23) * 60 + minuteOfHour.coerceIn(0, 59)
        if (totalMin !in WINDOW_START_MIN..WINDOW_END_MIN) {
            return ScoutingPulseDecision(
                allowed = false,
                reason = "仅 09:30–22:00 开放侦察脉冲，护眠期禁用",
                remainingToday = rem,
                cooldownRemainingSec = 0,
                pulseMinutes = safeMin,
                badgeText = badge,
            )
        }
        if (rem <= 0) {
            return ScoutingPulseDecision(
                allowed = false,
                reason = "今日 $maxSafe 次侦察脉冲已用完",
                remainingToday = 0,
                cooldownRemainingSec = 0,
                pulseMinutes = safeMin,
                badgeText = badge,
            )
        }
        if (nextAllowedWallMs > nowMs) {
            val cdSec = ((nextAllowedWallMs - nowMs + 999L) / 1000L).toInt().coerceAtLeast(1)
            val mm = cdSec / 60
            val ss = cdSec % 60
            return ScoutingPulseDecision(
                allowed = false,
                reason = "禁连续冷却中 · 剩 %02d:%02d 后可再开".format(mm, ss),
                remainingToday = rem,
                cooldownRemainingSec = cdSec,
                pulseMinutes = safeMin,
                badgeText = badge,
            )
        }
        return ScoutingPulseDecision(
            allowed = true,
            reason = "复制搜索词直接开搜（禁连续 · 到点自动收回）",
            remainingToday = rem,
            cooldownRemainingSec = 0,
            pulseMinutes = safeMin,
            badgeText = badge,
        )
    }

    fun computeNextCooldownWallMs(nowMs: Long, driftedIntoPlay: Boolean): Long {
        val mins = if (driftedIntoPlay) DRIFT_PENALTY_COOLDOWN_MIN else DEFAULT_COOLDOWN_MIN
        return nowMs + mins * 60_000L
    }
}
