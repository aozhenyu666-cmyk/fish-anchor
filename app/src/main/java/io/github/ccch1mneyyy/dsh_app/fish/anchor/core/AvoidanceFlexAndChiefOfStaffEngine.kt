package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Pure-JVM Rigid-Spine × Elastic-Joints Engine for Avoidance-Prone Users & Gemini Chief-of-Staff Scheduling:
 * - Rigid Spine: Daily unbroken chain floor = 1 Thinking Gym session + 1 verified 10m output slot (never waives truth).
 * - Elastic Joints: Up to 2 free legal relief actions/day (Downscale Half OR Lateral Pivot to productive track).
 * - Anti-Permanent-Avoidance: Avoiding the same main track for 2 consecutive days escalates to Gemini Chief-of-Staff.
 * - Chief-of-Staff 3-Trigger Detection: Morning empty queue / Evening tomorrow lock / Lag >20% or 2d avoidance.
 * - Software Ceiling Alert: Flags 3 consecutive zero-floor days to recommend physical/human external scaffolding.
 */
enum class FlexOpKind(val code: String, val label: String) {
    DOWNSCALE_HALF("downscale_half", "缩半破冰"),
    LATERAL_PIVOT("lateral_pivot", "横向换正事轨"),
}

enum class LateralPivotTarget(val code: String, val label: String, val defaultMin: Int) {
    THINKING_GYM("thinking_gym", "阶梯思维健身房", 10),
    PHOTO_MISTAKE_SCAN("photo_mistake", "拍照扫错题入FSRS", 10),
    HEADSET_REVIEW("headset_review", "耳机复盘抽考", 10),
    REAL_TASK_5M("real_task_5m", "5分钟现实排雷", 5),
    ;

    companion object {
        fun fromCode(raw: String?): LateralPivotTarget =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: THINKING_GYM
    }
}

data class DailyFloorStatus(
    val floorKept: Boolean,
    val gymDone: Int,
    val verifiedSlots: Int,
    val heatmapLevel: Int,
    val headline: String,
)

data class FlexDecision(
    val allowed: Boolean,
    val remainingToday: Int,
    val newDurationMin: Int,
    val targetLabel: String,
    val escalateToChiefOfStaff: Boolean,
    val reason: String,
)

enum class ChiefOfStaffTriggerKind(val code: String, val label: String) {
    NONE("none", "无需重排"),
    MORNING_EMPTY_QUEUE("morning_empty", "早间零切片请参谋长立牌"),
    EVENING_SETTLE_TOMORROW("evening_settle", "晚间定明日3块切片"),
    TRACK_LAG_OVER_20PCT("track_lag", "长期轨道落后超20%消红重排"),
    REPEATED_AVOIDANCE_2D("avoidance_2d", "连躲同一主科2天请参谋长砍枝重拆"),
    WEEKLY_FLYWHEEL_REVIEW("weekly_flywheel", "周度资产飞轮复盘迭代"),
}

data class ChiefOfStaffTriggerDecision(
    val triggered: Boolean,
    val kind: ChiefOfStaffTriggerKind,
    val targetTrackTitle: String,
    val headline: String,
)

data class EvolutionAssetSnapshot(
    val floorKept: Boolean,
    val streakDays: Int,
    val thinkingTierCode: String,
    val independentPassRatePct: Int,
    val ifThenRuleCount: Int,
    val fsrsMasteredCount: Int,
    val dueReviewCount: Int,
    val flexRemainingToday: Int,
    val consecutiveZeroFloorDays: Int,
    val softwareCeilingAlert: Boolean,
)

object AvoidanceFlexAndChiefOfStaffEngine {
    const val MAX_FREE_FLEX_PER_DAY = 2
    const val TRACK_LAG_REPLAN_THRESHOLD_PCT = 20
    const val REPEATED_AVOIDANCE_ESCALATE_DAYS = 2
    const val SOFTWARE_CEILING_ZERO_DAYS = 3

    fun evaluateDailyFloor(gymDoneToday: Int, verifiedSlotsToday: Int): DailyFloorStatus {
        val g = gymDoneToday.coerceAtLeast(0)
        val v = verifiedSlotsToday.coerceAtLeast(0)
        val kept = g >= 1 && v >= 1
        val level = when {
            !kept && v == 0 -> 0
            kept && v >= 10 -> 4
            kept && v >= 6 -> 3
            kept && v >= 3 -> 2
            kept -> 1
            else -> 0
        }
        val headline = when {
            kept -> "不断链地板已点亮（思维 $g 局 + 硬验收 $v 槽 · 可降量绝不降真）"
            g == 0 && v == 0 -> "今日地板待点亮：需 1 局思维课 + 1 槽 10m 硬验收"
            g == 0 -> "已完成 $v 槽验收，再过 1 局思维课即点亮不断链绿格"
            else -> "思维课已完成，再过 1 槽 10m 实操硬验收即点亮不断链绿格"
        }
        return DailyFloorStatus(
            floorKept = kept,
            gymDone = g,
            verifiedSlots = v,
            heatmapLevel = level,
            headline = headline,
        )
    }

    fun evaluateFlexRequest(
        op: FlexOpKind,
        currentSliceMin: Int,
        flexUsedToday: Int,
        consecutiveDaysAvoidedSameTrack: Int,
        pivotTarget: LateralPivotTarget = LateralPivotTarget.THINKING_GYM,
    ): FlexDecision {
        val used = flexUsedToday.coerceAtLeast(0)
        val escalate = consecutiveDaysAvoidedSameTrack >= REPEATED_AVOIDANCE_ESCALATE_DAYS
        if (used >= MAX_FREE_FLEX_PER_DAY) {
            return FlexDecision(
                allowed = false,
                remainingToday = 0,
                newDurationMin = currentSliceMin.coerceIn(5, 25),
                targetLabel = "",
                escalateToChiefOfStaff = true,
                reason = "今日 2 次免费泄压已用完：请直接先碰 5 分钟最小物理动作，或一键唤起 Gemini 参谋长重拆任务。",
            )
        }
        val remAfter = (MAX_FREE_FLEX_PER_DAY - used - 1).coerceAtLeast(0)
        return when (op) {
            FlexOpKind.DOWNSCALE_HALF -> {
                val shrunk = (currentSliceMin / 2).coerceIn(5, 10)
                FlexDecision(
                    allowed = true,
                    remainingToday = remAfter,
                    newDurationMin = shrunk,
                    targetLabel = "缩半破冰 ${shrunk}m",
                    escalateToChiefOfStaff = escalate,
                    reason = buildString {
                        append("合法降阶至 ${shrunk}m（余 $remAfter/$MAX_FREE_FLEX_PER_DAY 次），可降量绝不降真，到点仍须过 Stage 2 反考。")
                        if (escalate) append(" ⚠️ 该主科已连续躲避 $consecutiveDaysAvoidedSameTrack 天，建议随即请参谋长重拆！")
                    },
                )
            }
            FlexOpKind.LATERAL_PIVOT -> {
                FlexDecision(
                    allowed = true,
                    remainingToday = remAfter,
                    newDurationMin = pivotTarget.defaultMin,
                    targetLabel = pivotTarget.label,
                    escalateToChiefOfStaff = escalate,
                    reason = buildString {
                        append("合法横向换轨至「${pivotTarget.label} (${pivotTarget.defaultMin}m)」（余 $remAfter/$MAX_FREE_FLEX_PER_DAY 次），把逃避冲动留在正事池。")
                        if (escalate) append(" ⚠️ 原主科已连躲 $consecutiveDaysAvoidedSameTrack 天，换完轨请点 Gemini 参谋长砍枝重排！")
                    },
                )
            }
        }
    }

    fun evaluateChiefOfStaffTrigger(
        hourOfDay: Int,
        openSlicesCount: Int,
        eveningSettledToday: Boolean,
        tomorrowFirstStep: String,
        maxTrackLagPct: Int,
        repeatedAvoidedTrackTitle: String,
        consecutiveDaysAvoided: Int,
    ): ChiefOfStaffTriggerDecision {
        return when {
            consecutiveDaysAvoided >= REPEATED_AVOIDANCE_ESCALATE_DAYS && repeatedAvoidedTrackTitle.isNotBlank() ->
                ChiefOfStaffTriggerDecision(
                    triggered = true,
                    kind = ChiefOfStaffTriggerKind.REPEATED_AVOIDANCE_2D,
                    targetTrackTitle = repeatedAvoidedTrackTitle,
                    headline = "连续 $consecutiveDaysAvoided 天躲避「$repeatedAvoidedTrackTitle」：请 Gemini 参谋长重拆/砍枝出 A/B 方案",
                )
            maxTrackLagPct > TRACK_LAG_REPLAN_THRESHOLD_PCT ->
                ChiefOfStaffTriggerDecision(
                    triggered = true,
                    kind = ChiefOfStaffTriggerKind.TRACK_LAG_OVER_20PCT,
                    targetTrackTitle = repeatedAvoidedTrackTitle,
                    headline = "长期轨道落后 ${maxTrackLagPct}%：已隐藏恐吓红字，一键请参谋长消红重排",
                )
            hourOfDay in 7..20 && openSlicesCount == 0 ->
                ChiefOfStaffTriggerDecision(
                    triggered = true,
                    kind = ChiefOfStaffTriggerKind.MORNING_EMPTY_QUEUE,
                    targetTrackTitle = "",
                    headline = "当前无待跑切片：一键唤起 Gemini 参谋长梳理前 2 块带靶切片",
                )
            hourOfDay >= 21 && (!eveningSettledToday || tomorrowFirstStep.isBlank()) ->
                ChiefOfStaffTriggerDecision(
                    triggered = true,
                    kind = ChiefOfStaffTriggerKind.EVENING_SETTLE_TOMORROW,
                    targetTrackTitle = "",
                    headline = "晚间收口：一键让 Gemini 参谋长锁死明早第 1 步与 3 块切片",
                )
            else ->
                ChiefOfStaffTriggerDecision(
                    triggered = false,
                    kind = ChiefOfStaffTriggerKind.NONE,
                    targetTrackTitle = "",
                    headline = "当前排程节奏平稳",
                )
        }
    }

    fun buildEvolutionSnapshot(
        floorStatus: DailyFloorStatus,
        streakDays: Int,
        thinkingTierCode: String,
        totalGymSessions: Int,
        independentGymPasses: Int,
        ifThenRuleCount: Int,
        fsrsMasteredCount: Int,
        dueReviewCount: Int,
        flexUsedToday: Int,
        consecutiveZeroFloorDays: Int,
    ): EvolutionAssetSnapshot {
        val passRate = if (totalGymSessions <= 0) 0 else ((independentGymPasses * 100) / totalGymSessions).coerceIn(0, 100)
        val zeroDays = if (floorStatus.floorKept) 0 else consecutiveZeroFloorDays.coerceAtLeast(0)
        return EvolutionAssetSnapshot(
            floorKept = floorStatus.floorKept,
            streakDays = streakDays.coerceAtLeast(0),
            thinkingTierCode = thinkingTierCode.ifBlank { "L0_SCAFFOLD" },
            independentPassRatePct = passRate,
            ifThenRuleCount = ifThenRuleCount.coerceAtLeast(0),
            fsrsMasteredCount = fsrsMasteredCount.coerceAtLeast(0),
            dueReviewCount = dueReviewCount.coerceAtLeast(0),
            flexRemainingToday = (MAX_FREE_FLEX_PER_DAY - flexUsedToday.coerceAtLeast(0)).coerceAtLeast(0),
            consecutiveZeroFloorDays = zeroDays,
            softwareCeilingAlert = zeroDays >= SOFTWARE_CEILING_ZERO_DAYS,
        )
    }
}
