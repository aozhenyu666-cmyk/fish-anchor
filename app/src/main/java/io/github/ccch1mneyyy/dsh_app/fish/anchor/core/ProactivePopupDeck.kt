package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import java.util.Random

enum class PopupCardType {
    TASK_FOCUS,
    LONG_TERM_PRACTICE,
    USAGE_AUDIT,
    INBOX_TRIAGE,
    DEPT_AUDIT,
}

data class PopupDecision(
    val type: PopupCardType,
    val reason: String,
    val inboxTarget: FragmentItem? = null,
    val deptTarget: DepartmentId? = null,
)

/**
 * Pure JVM proactive micro-submit deck selector for both Lock Screen and unlocked Floating Popups:
 * Surfaces Long-Term Plan quick-entry, Daily Screen-Time P&L audit, 4-Department Gemini Audit,
 * and Inbox triage proactively on schedule or randomly during active daytime hours.
 */
object ProactivePopupDeck {
    fun computeNextProactivePopupElapsedMs(
        nowElapsedMs: Long,
        config: AnchorConfig,
        random: Random = Random(),
    ): Long {
        val norm = config.normalized()
        val minMs = norm.proactiveMinGapMin * 60_000L
        val maxMs = norm.proactiveMaxGapMin * 60_000L
        val span = (maxMs - minMs).coerceAtLeast(0L)
        val offset = if (span == 0L) 0L else (random.nextDouble() * span).toLong()
        return nowElapsedMs + minMs + offset
    }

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
        deptState: DeptSupervisionState = DeptSupervisionState(),
        lastDeptPromptDay: String = "",
    ): PopupDecision {
        // Priority 1: Daily phone usage audit in evening or when L1+L3 >= 60m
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

        // Priority 2b: Stale Four-Department Gemini consultation needing independent Judge check
        val staleDept = deptState.staleDepartment(dayKey, nowWall)
        if (staleDept != null && lastDeptPromptDay != dayKey) {
            return PopupDecision(
                type = PopupCardType.DEPT_AUDIT,
                reason = "dept_stale_${staleDept.id}",
                deptTarget = staleDept,
            )
        }

        // Priority 3: Controlled randomized micro-prompts
        val r = ((roll % 100) + 100) % 100
        return when {
            r in 0..14 -> PopupDecision(
                type = PopupCardType.LONG_TERM_PRACTICE,
                reason = "random_practice_checkin",
            )
            r in 15..29 -> PopupDecision(
                type = PopupCardType.DEPT_AUDIT,
                reason = "random_dept_audit",
                deptTarget = deptState.rotationForRoll(roll),
            )
            r in 30..41 && usageToday != null && usageToday.totalScreenMin >= 10 -> PopupDecision(
                type = PopupCardType.USAGE_AUDIT,
                reason = "random_usage_audit",
            )
            r in 42..51 && openFragments.size >= 3 -> PopupDecision(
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

    /**
     * Used by the unlocked floating modal (`ProactivePromptActivity`):
     * Never returns empty TASK_FOCUS — always selects a concrete fillable card.
     */
    fun chooseStandaloneProactiveCard(
        practiceState: PracticeState,
        usageToday: DailyUsageSnapshot?,
        openFragments: List<FragmentItem>,
        deptState: DeptSupervisionState,
        dayKey: String,
        minuteOfDay: Int,
        nowWall: Long,
        roll: Int,
        lastUsageAuditDay: String,
        lastPracticePromptDay: String,
        lastDeptPromptDay: String,
    ): PopupDecision {
        val base = choosePopupCard(
            planQueue = PlanQueueState(),
            practiceState = practiceState,
            usageToday = usageToday,
            openFragments = openFragments,
            dayKey = dayKey,
            minuteOfDay = minuteOfDay,
            nowWall = nowWall,
            roll = roll,
            lastUsageAuditDay = lastUsageAuditDay,
            lastPracticePromptDay = lastPracticePromptDay,
            deptState = deptState,
            lastDeptPromptDay = lastDeptPromptDay,
        )
        if (base.type != PopupCardType.TASK_FOCUS) return base

        val pool = ArrayList<PopupDecision>()
        pool.add(PopupDecision(PopupCardType.LONG_TERM_PRACTICE, "standalone_practice"))
        pool.add(PopupDecision(PopupCardType.DEPT_AUDIT, "standalone_dept", deptTarget = deptState.rotationForRoll(roll)))
        if (usageToday != null && usageToday.totalScreenMin > 0) {
            pool.add(PopupDecision(PopupCardType.USAGE_AUDIT, "standalone_usage"))
        }
        if (openFragments.isNotEmpty()) {
            pool.add(
                PopupDecision(
                    type = PopupCardType.INBOX_TRIAGE,
                    reason = "standalone_inbox",
                    inboxTarget = openFragments[((roll % openFragments.size) + openFragments.size) % openFragments.size],
                ),
            )
        }
        val idx = ((roll % pool.size) + pool.size) % pool.size
        return pool[idx]
    }
}
