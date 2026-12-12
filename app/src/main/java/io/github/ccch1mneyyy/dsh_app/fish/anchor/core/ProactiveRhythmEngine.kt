package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * V25.0.0 主动节奏调度官 (Proactive Rhythm Engine) —— 纯 JVM 无 Android 依赖。
 *
 * 解决痛点：「主动功能性不足」—— 不等用户主动去点，只在安全高价值节点主动递题/收口：
 * 1) 白天息屏 >=10m 后首次解锁 (`UNLOCK_QUIZ_SPARK`) -> 主动递 3/6 题即刷即用；
 * 2) 白天连续 >=35m 无有效推进且有到期 FSRS 错题或当日 0 验收槽 (`STALL_MISTAKE_RECALL`) -> 主动递题破呆；
 * 3) 专注期、合法放风期、夜间 22:30+、非白天时段或达每日 6 次触达上限时严格静默，绝不烦人。
 */
enum class ProactiveNudgeKind(val code: String, val label: String) {
    NONE("none", "静默等待"),
    UNLOCK_QUIZ_SPARK("unlock_quiz_spark", "解锁主动递题"),
    STALL_MISTAKE_RECALL("stall_mistake_recall", "停滞回马枪"),
    SLICE_DUE_CLOSURE("slice_due_closure", "到点收口"),
}

data class ProactiveRhythmInput(
    val hourOfDay: Int,
    val minuteOfHour: Int = 0,
    val curfewStage: NightCurfewStage = NightCurfewStage.DAYTIME,
    val proactiveEnabled: Boolean = true,
    val activeFocusRunning: Boolean = false,
    val activeBreakRunning: Boolean = false,
    val screenOffDurationMin: Int = 0,
    val minutesSinceLastProgress: Int = 0,
    val minutesSinceLastNudge: Int = 999,
    val nudgesTodayCount: Int = 0,
    val dueFsrsCount: Int = 0,
    val todayVerifiedSlots: Int = 0,
    val isUnlockEvent: Boolean = false,
)

data class ProactiveRhythmDecision(
    val kind: ProactiveNudgeKind,
    val title: String,
    val subtitle: String,
    val primaryActionLabel: String,
    val secondaryActionLabel: String,
    val targetQuizCount: Int,
)

object ProactiveRhythmEngine {
    const val MAX_NUDGES_PER_DAY = 6
    const val UNLOCK_MIN_OFF_MIN = 10
    const val UNLOCK_COOLDOWN_MIN = 35
    const val STALL_PROGRESS_MIN = 35
    const val STALL_COOLDOWN_MIN = 40

    fun evaluate(input: ProactiveRhythmInput): ProactiveRhythmDecision {
        val none = ProactiveRhythmDecision(
            kind = ProactiveNudgeKind.NONE,
            title = "",
            subtitle = "",
            primaryActionLabel = "",
            secondaryActionLabel = "",
            targetQuizCount = 0,
        )
        if (!input.proactiveEnabled) return none
        if (input.curfewStage != NightCurfewStage.DAYTIME) return none
        if (input.activeFocusRunning || input.activeBreakRunning) return none
        val hour = ((input.hourOfDay % 24) + 24) % 24
        if (hour !in 8..21) return none
        if (input.nudgesTodayCount >= MAX_NUDGES_PER_DAY) return none

        if (input.isUnlockEvent &&
            input.screenOffDurationMin >= UNLOCK_MIN_OFF_MIN &&
            input.minutesSinceLastNudge >= UNLOCK_COOLDOWN_MIN
        ) {
            val targetQ = if (input.todayVerifiedSlots == 0) QuizSprintVerificationEngine.DEFAULT_VERIFY_TARGET else 3
            return ProactiveRhythmDecision(
                kind = ProactiveNudgeKind.UNLOCK_QUIZ_SPARK,
                title = "刚拿回手机（离屏 ${input.screenOffDurationMin}m）· 主动先刷 ${targetQ} 题",
                subtitle = if (input.todayVerifiedSlots == 0) {
                    "今日首槽还没点亮，直接刷满 6 题秒完成并拿首波奖励，不用折腾写长字。"
                } else {
                    "顺手热身 3 题直接唤醒专注，或直接开转 10m 切片。"
                },
                primaryActionLabel = "⚡ 立即连刷 ${targetQ} 题",
                secondaryActionLabel = "▶ 开转 10m 切片",
                targetQuizCount = targetQ,
            )
        }

        if (!input.isUnlockEvent &&
            input.minutesSinceLastProgress >= STALL_PROGRESS_MIN &&
            input.minutesSinceLastNudge >= STALL_COOLDOWN_MIN &&
            (input.dueFsrsCount > 0 || input.todayVerifiedSlots == 0)
        ) {
            val targetQ = QuizSprintVerificationEngine.DEFAULT_VERIFY_TARGET
            val reason = if (input.dueFsrsCount > 0) {
                "你有 ${input.dueFsrsCount} 道 FSRS 错题待回马枪"
            } else {
                "已 ${input.minutesSinceLastProgress}m 无有效核销"
            }
            return ProactiveRhythmDecision(
                kind = ProactiveNudgeKind.STALL_MISTAKE_RECALL,
                title = "主动节拍官：$reason",
                subtitle = "别靠空想重启——直接刷 $targetQ 道真题完成 1 轮核销（全程 0 卡顿、可继续多刷）。",
                primaryActionLabel = "⚡ 刷 $targetQ 题秒核销",
                secondaryActionLabel = "▶ 先转 10m",
                targetQuizCount = targetQ,
            )
        }

        return none
    }
}
