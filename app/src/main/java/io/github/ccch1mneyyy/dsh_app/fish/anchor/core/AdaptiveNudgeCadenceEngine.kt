package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Adaptive Nudge Cadence Engine ("自适应调度节拍器").
 *
 * Balances protection and autonomy without falling into binary "hard-lock vs rage-uninstall":
 *  - CURFEW_PROTECT: late-night hard lock, only lock tomorrow's 1st step (no break valve).
 *  - FLOW:           user is already in focus or Gemini Live is online -> stay quiet.
 *  - FRICTION_CHOICE:repeated unanswered pushes or >=2d stall -> shrink ask to 5-10m micro restart
 *                    and optionally offer a legit bounded break valve when break bank >= 5m.
 *  - GENTLE_BATON:   default steady rhythm matched to energy score (10m low / 15m normal).
 */
object AdaptiveNudgeCadenceEngine {
    enum class InterventionTier(val code: String, val label: String) {
        FLOW("flow", "心流静默陪跑"),
        GENTLE_BATON("gentle_baton", "轻推接续"),
        FRICTION_CHOICE("friction_choice", "防僵死二选一"),
        CURFEW_PROTECT("curfew_protect", "护眠收网"),
    }

    data class CadenceInput(
        val unansweredStreak: Int,
        val daysSinceLastVerified: Int,
        val energyScore: Int,
        val breakBankMin: Int,
        val hourOfDay: Int,
        val liveOnline: Boolean,
        val activeFocusRunning: Boolean,
        val curfewHardActive: Boolean,
    )

    data class CadenceDecision(
        val tier: InterventionTier,
        val badgeText: String,
        val headline: String,
        val primaryActionLabel: String,
        val secondaryActionLabel: String,
        val suggestedMinutes: Int,
        val offerLegitBreakValve: Boolean,
    ) {
        fun toMap(): Map<String, Any?> = linkedMapOf(
            "tier" to tier.code,
            "tierLabel" to tier.label,
            "badgeText" to badgeText,
            "headline" to headline,
            "primaryActionLabel" to primaryActionLabel,
            "secondaryActionLabel" to secondaryActionLabel,
            "suggestedMinutes" to suggestedMinutes,
            "offerLegitBreakValve" to offerLegitBreakValve,
        )
    }

    fun evaluate(input: CadenceInput): CadenceDecision {
        val safeBank = input.breakBankMin.coerceAtLeast(0)
        val safeGap = input.daysSinceLastVerified.coerceAtLeast(0)
        val safeStreak = input.unansweredStreak.coerceAtLeast(0)
        val safeEnergy = input.energyScore.coerceIn(1, 5)

        if (input.curfewHardActive) {
            return CadenceDecision(
                tier = InterventionTier.CURFEW_PROTECT,
                badgeText = "护眠保护 · 不发放风",
                headline = "已进入护眠硬锁时段，仅保留明早第 1 步锁定",
                primaryActionLabel = "锁明早第 1 步并休息",
                secondaryActionLabel = "查看今日停点",
                suggestedMinutes = 3,
                offerLegitBreakValve = false,
            )
        }

        if (input.activeFocusRunning || input.liveOnline) {
            val statusNote = if (input.activeFocusRunning) "专注计时中" else "Gemini Live 伴航在线"
            return CadenceDecision(
                tier = InterventionTier.FLOW,
                badgeText = "$statusNote · 静默",
                headline = "当前节奏在线，调度器保持静默不打断",
                primaryActionLabel = "保持当前节奏",
                secondaryActionLabel = "记录 10s 停点",
                suggestedMinutes = 10,
                offerLegitBreakValve = false,
            )
        }

        if (safeStreak >= 2 || safeGap >= 2) {
            val canBreak = safeBank >= 5
            val reason = when {
                safeGap >= 2 && safeStreak >= 2 -> "已断档 ${safeGap} 天且连 ${safeStreak} 次未响应"
                safeGap >= 2 -> "已断档 ${safeGap} 天"
                else -> "连续 ${safeStreak} 次未响应"
            }
            return CadenceDecision(
                tier = InterventionTier.FRICTION_CHOICE,
                badgeText = "防僵死二选一 · $reason",
                headline = "别硬憋也别删软件：选一个最小出口立刻打破僵局",
                primaryActionLabel = "5–10m 超微破冰重启",
                secondaryActionLabel = if (canBreak) "改领 10m 正当放风（不罚扣）" else "去统筹台回 1 句攒 +1m",
                suggestedMinutes = 10,
                offerLegitBreakValve = canBreak,
            )
        }

        val mins = if (safeEnergy <= 2) 10 else 15
        return CadenceDecision(
            tier = InterventionTier.GENTLE_BATON,
            badgeText = "精力 ${safeEnergy}/5 · 轻推 ${mins}m",
            headline = if (input.hourOfDay in 6..11) "早间破冰：先用 ${mins}m 拿下今日第 1 块实干" else "沿着上次停点轻推 ${mins}m",
            primaryActionLabel = "接续今日唯一首步",
            secondaryActionLabel = "先开 6 题热身",
            suggestedMinutes = mins,
            offerLegitBreakValve = false,
        )
    }
}
