package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

enum class PopupCardType {
    TASK_FOCUS,
    LONG_TERM_PRACTICE,
    USAGE_AUDIT,
    INBOX_TRIAGE,
}

data class PopupDecision(
    val type: PopupCardType,
    val reason: String,
    val inboxTarget: FragmentItem? = null,
)

/**
 * Pure JVM proactive micro-submit deck selector for `AnchorLockActivity`:
 * Surfaces Long-Term Plan quick-entry, Daily Screen-Time P&L audit, and Inbox triage
 * inside the lock/flip popup so all built capabilities are actively fed without manual hunting.
 */
object ProactivePopupDeck {
    fun choosePopupCard(
        planQueue: PlanQueueState,
        practiceState: PracticeState,
        usageToday: DailyUsageSnapshot?,
        openFragments: List<FragmentItem>,
        dayKey: String,
        minuteOfDay: Int,
        nowWall: Long,
        roll: Int,
        lastUsageAuditDay: String,
        lastPracticePromptDay: String,
    ): PopupDecision {
        // Priority 1: Daily phone usage audit in the evening or if L1+L3 spend hits 60m+
        if (usageToday != null &&
            usageToday.totalScreenMin > 0 &&
            lastUsageAuditDay != dayKey &&
            (minuteOfDay >= 20 * 60 + 30 || usageToday.entertainmentMin + usageToday.grayMin >= 60)
        ) {
            return PopupDecision(
                type = PopupCardType.USAGE_AUDIT,
                reason = if (usageToday.entertainmentMin + usageToday.grayMin >= 60) "usage_high_spend" else "evening_usage_audit",
            )
        }

        // Priority 2: Prompt long-term Practice creation/refresh when missing or stale >= 3 days
        if (practiceState.needsPopupPrompt(dayKey, nowWall) && lastPracticePromptDay != dayKey) {
            return PopupDecision(
                type = PopupCardType.LONG_TERM_PRACTICE,
                reason = "practice_missing_or_stale",
            )
        }

        // Priority 3: Controlled randomized micro-prompts (always keeping TASK_FOCUS majority ~56%)
        val r = ((roll % 100) + 100) % 100
        return when {
            r in 0..17 -> PopupDecision(
                type = PopupCardType.LONG_TERM_PRACTICE,
                reason = "random_practice_checkin",
            )
            r in 18..31 && usageToday != null && usageToday.totalScreenMin >= 10 -> PopupDecision(
                type = PopupCardType.USAGE_AUDIT,
                reason = "random_usage_audit",
            )
            r in 32..43 && openFragments.size >= 3 -> PopupDecision(
                type = PopupCardType.INBOX_TRIAGE,
                reason = "random_inbox_triage",
                inboxTarget = openFragments[r % openFragments.size],
            )
            else -> PopupDecision(
                type = PopupCardType.TASK_FOCUS,
                reason = if (planQueue.hasActivePlan()) "active_plan_focus" else "default_focus",
            )
        }
    }
}
