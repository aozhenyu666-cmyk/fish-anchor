package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * V25.0.0 纯本地 0 卡顿连续刷题快通核销引擎 —— 纯 JVM 无 Android 依赖。
 *
 * 解决痛点：
 * - 在点击「完成切片 / 硬验收」之前或之时，用户只需要最简单、零卡顿、可连续多刷题的方式；
 * - 达标门槛（默认 6 题）后既可立即核销闭环，也可趁热无限继续多刷（每多刷 3 题再多奖 +1m，单轮上限 8m）；
 * - 严格遵守夜间收敛纪律：22:30 后不发任何放风存款/不解娱乐黑名单，仅计入学习与 FSRS 掌握度。
 */
data class QuizSprintProgress(
    val solvedCount: Int,
    val wrongCount: Int,
    val targetCount: Int,
    val elapsedSec: Int,
    val canSettleNow: Boolean,
    val extraSolvedCount: Int,
    val projectedBankMin: Int,
    val nightCurfewNoReward: Boolean,
    val statusLine: String,
)

data class QuizSprintSettleVerdict(
    val allowed: Boolean,
    val bankAwardMin: Int,
    val verifiedSlotsAwarded: Int,
    val summaryLine: String,
)

object QuizSprintVerificationEngine {
    const val DEFAULT_VERIFY_TARGET = 6
    const val MIN_READ_COOLDOWN_SEC = 3
    const val EXTRA_STEP_QUESTIONS = 3
    const val EXTRA_BONUS_PER_STEP_MIN = 1
    const val MAX_TOTAL_SPRINT_BANK_MIN = 8

    fun evaluateProgress(
        solvedCount: Int,
        wrongCount: Int,
        targetCount: Int = DEFAULT_VERIFY_TARGET,
        elapsedSec: Int = 0,
        curfewStage: NightCurfewStage = NightCurfewStage.DAYTIME,
    ): QuizSprintProgress {
        val target = targetCount.coerceIn(3, 30)
        val solved = solvedCount.coerceAtLeast(0)
        val wrong = wrongCount.coerceAtLeast(0)
        val canSettle = solved >= target
        val extra = (solved - target).coerceAtLeast(0)
        val nightNoReward = curfewStage != NightCurfewStage.DAYTIME
        val rawBank = if (!canSettle) {
            0
        } else {
            (HardVerificationEngine.BONUS_BANK_PER_10M_MIN + (extra / EXTRA_STEP_QUESTIONS) * EXTRA_BONUS_PER_STEP_MIN)
                .coerceAtMost(MAX_TOTAL_SPRINT_BANK_MIN)
        }
        val projectedBank = if (nightNoReward) 0 else rawBank
        val status = when {
            !canSettle -> "已对 $solved/$target 题（错 $wrong 题）· 还差 ${target - solved} 题即可直接核销本轮"
            nightNoReward -> "已达标 ${solved}/${target} 题 · ${curfewStage.label}仅记学习槽与错题入库（0 放风存款）"
            extra > 0 -> "已达标并加练 +$extra 题 · 可随时核销（+${projectedBank}m 存款）或继续多刷"
            else -> "已满 $target 题！可直接核销本轮（+${projectedBank}m 存款），也可趁热多刷"
        }
        return QuizSprintProgress(
            solvedCount = solved,
            wrongCount = wrong,
            targetCount = target,
            elapsedSec = elapsedSec.coerceAtLeast(0),
            canSettleNow = canSettle,
            extraSolvedCount = extra,
            projectedBankMin = projectedBank,
            nightCurfewNoReward = nightNoReward,
            statusLine = status,
        )
    }

    fun evaluateSettle(
        solvedCount: Int,
        wrongCount: Int,
        targetCount: Int = DEFAULT_VERIFY_TARGET,
        elapsedSec: Int = 0,
        curfewStage: NightCurfewStage = NightCurfewStage.DAYTIME,
    ): QuizSprintSettleVerdict {
        val prog = evaluateProgress(solvedCount, wrongCount, targetCount, elapsedSec, curfewStage)
        if (!prog.canSettleNow) {
            return QuizSprintSettleVerdict(
                allowed = false,
                bankAwardMin = 0,
                verifiedSlotsAwarded = 0,
                summaryLine = "尚未刷满 ${prog.targetCount} 题（当前 ${prog.solvedCount}/${prog.targetCount}）",
            )
        }
        val slots = 1 + (prog.extraSolvedCount / prog.targetCount).coerceAtMost(2)
        val note = if (prog.nightCurfewNoReward) {
            "夜间连续刷对 ${prog.solvedCount} 题并记账 ${slots} 槽（护眠期不发娱乐放风）"
        } else {
            "连刷 ${prog.solvedCount} 题秒过硬验收（计 ${slots} 槽 · +${prog.projectedBankMin}m 放风存款）"
        }
        return QuizSprintSettleVerdict(
            allowed = true,
            bankAwardMin = prog.projectedBankMin,
            verifiedSlotsAwarded = slots,
            summaryLine = note,
        )
    }
}
