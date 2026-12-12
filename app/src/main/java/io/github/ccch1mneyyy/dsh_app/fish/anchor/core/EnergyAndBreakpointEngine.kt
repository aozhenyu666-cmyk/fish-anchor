package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Layer 1 + Layer 4 Pure-JVM Engine:
 * - Adaptive 3-tier energy scaling (`LOW_1_3`, `MID_4_6`, `HIGH_7_10`).
 * - L0 guilt-free recovery window (10m) after high-effort drills or verified slots.
 * - Mandatory 1-line Task Breakpoint ("做到哪页哪题 + 下一拍 10s 物理动作") for frictionless resumption.
 * - 25-minute solitude drift breaker during active daytime hours.
 */
enum class EnergyBand(
    val code: String,
    val label: String,
    val recommendedSliceMin: Int,
    val targetSlotScale: Double,
    val recommendedStartTierCode: String,
) {
    LOW_1_3("low", "低电 1-3", 10, 0.5, "L0_SCAFFOLD"),
    MID_4_6("mid", "中电 4-6", 15, 0.85, "L1_REFLEX"),
    HIGH_7_10("high", "高电 7-10", 25, 1.0, "L2_MULTIFACTOR"),
    ;

    companion object {
        fun fromCode(raw: String?): EnergyBand = when (raw?.trim()?.lowercase()) {
            "low", "1", "2", "3" -> LOW_1_3
            "high", "7", "8", "9", "10" -> HIGH_7_10
            else -> MID_4_6
        }
    }
}

data class TaskBreakpointSnapshot(
    val taskTitle: String,
    val exactLocation: String,
    val next10sAction: String,
    val savedAtWallMs: Long,
) {
    fun toDisplayLine(): String {
        val loc = exactLocation.trim().ifBlank { taskTitle.trim() }
        val act = next10sAction.trim()
        return when {
            loc.isNotBlank() && act.isNotBlank() -> "$loc → 下一步：$act"
            loc.isNotBlank() -> loc
            act.isNotBlank() -> act
            else -> "先翻开手头第 1 页做 1 题"
        }
    }
}

data class AdaptivePlanRecommendation(
    val band: EnergyBand,
    val scaledTargetSlots: Int,
    val recommendedSliceMin: Int,
    val recommendedStartTierCode: String,
    val hint: String,
)

data class RecoveryWindowVerdict(
    val active: Boolean,
    val remainingSec: Int,
    val reason: String,
)

data class SolitudeDriftVerdict(
    val shouldWake: Boolean,
    val idleMin: Int,
    val promptLine: String,
)

object EnergyAndBreakpointEngine {
    const val L0_RECOVERY_DURATION_MS = 10 * 60_000L
    const val SOLITUDE_DRIFT_THRESHOLD_MS = 25 * 60_000L

    fun recommendAdaptivePlan(band: EnergyBand, baseTargetSlots: Int): AdaptivePlanRecommendation {
        val base = baseTargetSlots.coerceIn(2, 24)
        val scaled = kotlin.math.round(base * band.targetSlotScale).toInt().coerceIn(2, base)
        val hint = when (band) {
            EnergyBand.LOW_1_3 -> "低电保护：缩为 ${band.recommendedSliceMin}m 微切片 + L0 脚手架带练，目标降档为 $scaled 槽不断链"
            EnergyBand.MID_4_6 -> "中电稳推：${band.recommendedSliceMin}m 标准切片 + L1 单步限时，目标 $scaled 槽"
            EnergyBand.HIGH_7_10 -> "高电攻坚：${band.recommendedSliceMin}m 深度切片 + L2 多因变式，满额 $scaled 槽"
        }
        return AdaptivePlanRecommendation(
            band = band,
            scaledTargetSlots = scaled,
            recommendedSliceMin = band.recommendedSliceMin,
            recommendedStartTierCode = band.recommendedStartTierCode,
            hint = hint,
        )
    }

    fun evaluateRecoveryWindow(
        recoveryUntilWallMs: Long,
        nowWallMs: Long = System.currentTimeMillis(),
    ): RecoveryWindowVerdict {
        if (recoveryUntilWallMs <= nowWallMs) {
            return RecoveryWindowVerdict(active = false, remainingSec = 0, reason = "")
        }
        val remSec = ((recoveryUntilWallMs - nowWallMs + 999L) / 1000L).toInt().coerceAtLeast(1)
        return RecoveryWindowVerdict(
            active = true,
            remainingSec = remSec,
            reason = "L0 刷题后无罪恢复期（剩 ${remSec / 60}m${remSec % 60}s · 严禁催促任务）",
        )
    }

    fun canActivateL0Recovery(verifiedSlotsToday: Int, explicitFatigue: Boolean): Boolean =
        verifiedSlotsToday >= 2 || explicitFatigue

    fun evaluateSolitudeDrift(
        hourOfDay: Int,
        lastProgressWallMs: Long,
        nowWallMs: Long,
        activeSliceRunning: Boolean,
        inBreakPass: Boolean,
        inL0Recovery: Boolean,
        isDriftingOnDesktopOrGrey: Boolean,
        breakpoint: TaskBreakpointSnapshot?,
    ): SolitudeDriftVerdict {
        if (activeSliceRunning || inBreakPass || inL0Recovery || !isDriftingOnDesktopOrGrey) {
            return SolitudeDriftVerdict(false, 0, "")
        }
        if (hourOfDay !in 7..22 || lastProgressWallMs <= 0L) {
            return SolitudeDriftVerdict(false, 0, "")
        }
        val elapsedMs = nowWallMs - lastProgressWallMs
        if (elapsedMs < SOLITUDE_DRIFT_THRESHOLD_MS) {
            return SolitudeDriftVerdict(false, (elapsedMs / 60_000L).toInt(), "")
        }
        val idleMin = (elapsedMs / 60_000L).toInt()
        val resumeLine = breakpoint?.toDisplayLine()?.takeIf { it.isNotBlank() }
            ?: "翻开手头资料第 1 页只做 1 题（10 分钟）"
        return SolitudeDriftVerdict(
            shouldWake = true,
            idleMin = idleMin,
            promptLine = "独处空转已 ${idleMin}m · 直接接续原停点：「$resumeLine」",
        )
    }

    fun encodeBreakpoint(bp: TaskBreakpointSnapshot): String = AnchorJson.encode(
        linkedMapOf(
            "taskTitle" to bp.taskTitle.take(60),
            "exactLocation" to bp.exactLocation.take(80),
            "next10sAction" to bp.next10sAction.take(80),
            "savedAtWallMs" to bp.savedAtWallMs,
        ),
    )

    fun decodeBreakpoint(rawJson: String?): TaskBreakpointSnapshot? {
        val raw = rawJson?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val m = runCatching { AnchorJson.parse(raw) as? Map<*, *> }.getOrNull() ?: return null
        val title = (m["taskTitle"] as? String).orEmpty().trim()
        val loc = (m["exactLocation"] as? String).orEmpty().trim()
        val next = (m["next10sAction"] as? String).orEmpty().trim()
        val ts = (m["savedAtWallMs"] as? Number)?.toLong() ?: 0L
        if (title.isEmpty() && loc.isEmpty() && next.isEmpty()) return null
        return TaskBreakpointSnapshot(title, loc, next, ts)
    }
}
