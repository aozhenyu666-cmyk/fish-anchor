package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Pull-Free Long-Term Continuity Engine ("长期脉络自动接续棒").
 *
 * Solves the core failure mode of long-term planning for low-initiative users:
 *   "Long-term plans die when they sit passively waiting for the user to open them."
 *
 * Computes ONE single actionable 10-minute Baton (`接续棒`) automatically from:
 *  - yesterday's unfinished slice (auto roll-forward so mornings never start blank),
 *  - urgent 72h real-world tasks (family / social insurance / interviews),
 *  - 7-day rolling verified slot counts (detecting STALE >= 2d gaps vs MOMENTUM),
 *  - active campaign title + pinned 12-char breakpoint anchor.
 */
object LongTermContinuityEngine {
    enum class ContinuityState(val code: String, val label: String) {
        MOMENTUM("momentum", "连贯推进"),
        AT_RISK("at_risk", "断档预警"),
        STALE("stale", "已停摆 · 需最小重启"),
    }

    data class BatonInput(
        val activeCampaignTitle: String,
        val yesterdayUnfinishedTitle: String,
        val todayOpenTopTitle: String,
        val urgentRealTaskTitle: String,
        val pinnedBreakpoint12: String,
        val verifiedSlotsToday: Int,
        val rolling7dVerifiedSlots: Int,
        val daysSinceLastVerified: Int,
    )

    data class BatonRecommendation(
        val state: ContinuityState,
        val badgeText: String,
        val headline: String,
        val reasonLine: String,
        val batonTitle: String,
        val durationMin: Int,
        val shouldAutoSeedTodayQueue: Boolean,
    ) {
        fun toMap(): Map<String, Any?> = linkedMapOf(
            "state" to state.code,
            "stateLabel" to state.label,
            "badgeText" to badgeText,
            "headline" to headline,
            "reasonLine" to reasonLine,
            "batonTitle" to batonTitle,
            "durationMin" to durationMin,
            "shouldAutoSeedTodayQueue" to shouldAutoSeedTodayQueue,
        )
    }

    fun computeDailyBaton(input: BatonInput): BatonRecommendation {
        val gap = input.daysSinceLastVerified.coerceAtLeast(0)
        val state = when {
            input.verifiedSlotsToday > 0 -> ContinuityState.MOMENTUM
            gap >= 2 -> ContinuityState.STALE
            else -> ContinuityState.AT_RISK
        }

        val urgent = input.urgentRealTaskTitle.trim()
        val yest = input.yesterdayUnfinishedTitle.trim()
        val todayTop = input.todayOpenTopTitle.trim()
        val anchor = input.pinnedBreakpoint12.trim()
        val campaign = input.activeCampaignTitle.trim().ifBlank { "主线战役" }

        val chosenTitle: String
        val reason: String
        val autoSeed: Boolean
        when {
            urgent.isNotEmpty() -> {
                chosenTitle = "急事接棒：${urgent.take(36)}"
                reason = "优先清掉 72h 现实死线，避免拖成爆雷"
                autoSeed = todayTop.isEmpty()
            }
            todayTop.isNotEmpty() -> {
                chosenTitle = todayTop.take(42)
                reason = if (state == ContinuityState.STALE) {
                    "已断档 ${gap} 天，先用 10m 最小动作重新接通"
                } else {
                    "直接续跑今日队列首槽（7日已验 ${input.rolling7dVerifiedSlots} 块）"
                }
                autoSeed = false
            }
            yest.isNotEmpty() -> {
                chosenTitle = "接昨日未完：${yest.take(34)}"
                reason = "自动滚存昨日断线任务，免除早间从零回忆"
                autoSeed = true
            }
            anchor.isNotEmpty() -> {
                chosenTitle = "续上停点：${anchor.take(28)}"
                reason = "沿着上次 10 秒断点直接开跑 10m"
                autoSeed = true
            }
            else -> {
                chosenTitle = "10m 最小重启：打开「${campaign.take(18)}」做第 1 步"
                reason = "长期脉络靠最小不断火维持，先拿 1 块真切片"
                autoSeed = true
            }
        }

        val badge = when (state) {
            ContinuityState.MOMENTUM -> "今日已验 ${input.verifiedSlotsToday} · 7日 ${input.rolling7dVerifiedSlots}"
            ContinuityState.AT_RISK -> if (gap == 0) "今日未开局 · 7日 ${input.rolling7dVerifiedSlots}" else "断档 ${gap} 天 · 7日 ${input.rolling7dVerifiedSlots}"
            ContinuityState.STALE -> "已断档 ${gap} 天 · 降至 10m 重启"
        }

        val duration = if (state == ContinuityState.STALE) 10 else 15
        val headline = when (state) {
            ContinuityState.MOMENTUM -> "保持手感：$chosenTitle"
            ContinuityState.AT_RISK -> "接续脉络：$chosenTitle"
            ContinuityState.STALE -> "最小重启（10m）：$chosenTitle"
        }

        return BatonRecommendation(
            state = state,
            badgeText = badge,
            headline = headline,
            reasonLine = reason,
            batonTitle = chosenTitle,
            durationMin = duration,
            shouldAutoSeedTodayQueue = autoSeed,
        )
    }
}
