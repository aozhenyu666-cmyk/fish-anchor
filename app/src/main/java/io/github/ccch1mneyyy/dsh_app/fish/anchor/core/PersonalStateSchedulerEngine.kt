package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * V26.3.0 Pure-JVM 8-Field Personal State & 7-Factor Total Scheduler Engine.
 * Produces one single unambiguous next action on top of existing Warm Linen UI.
 */
data class PersonalStateSnapshot(
    val activeTrack: String = "考编 / 求职",
    val stageGoal: String = "行测资料与逻辑独立稳定推进",
    val currentTask: String = "先完成 1 组 10m 最小起步动作",
    val breakpoint10s: String = "打开手头材料第 1 页做第 1 题",
    val energyScore: Int = 3,
    val currentMode: String = "独立学习",
    val recentWeakness: String = "阅读跳读与因果断点",
    val nextRecall: String = "待安排 1 道陌生变式复测",
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "activeTrack" to activeTrack,
        "stageGoal" to stageGoal,
        "currentTask" to currentTask,
        "breakpoint10s" to breakpoint10s,
        "energyScore" to energyScore.coerceIn(1, 5),
        "currentMode" to currentMode,
        "recentWeakness" to recentWeakness,
        "nextRecall" to nextRecall,
    )
}

data class SingleRecommendation(
    val headline: String,
    val reasonLine: String,
    val suggestedMinutes: Int,
    val primaryActionCode: String, // "openQuizSprintVerify" | "openVerify" | "startSlice10" | "openThinkingGymDirect" | "nightWindDown"
    val primaryActionLabel: String,
    val verifyExpectation: String,
    val matchedMove: ThinkingMoveCode,
    val matchedSkill: CognitiveSkillCode,
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "headline" to headline,
        "reasonLine" to reasonLine,
        "suggestedMinutes" to suggestedMinutes,
        "primaryActionCode" to primaryActionCode,
        "primaryActionLabel" to primaryActionLabel,
        "verifyExpectation" to verifyExpectation,
        "matchedMoveCode" to matchedMove.code,
        "matchedMoveLabel" to matchedMove.shortLabel,
        "matchedSkillCode" to matchedSkill.code,
        "matchedSkillLabel" to matchedSkill.shortLabel,
    )
}

object PersonalStateSchedulerEngine {

    fun computeRecommendation(
        state: PersonalStateSnapshot,
        openSlicesCount: Int,
        pendingVerify: Boolean,
        dueFsrsCount: Int,
        curfewStage: NightCurfewStage = NightCurfewStage.DAYTIME,
        weakestSkill: CognitiveSkillCode = CognitiveSkillCode.S4_FIRST_PRINCIPLES,
    ): SingleRecommendation {
        val energy = state.energyScore.coerceIn(1, 5)
        val suggestedMin = when {
            energy <= 2 -> 10
            energy >= 4 -> 20
            else -> 15
        }
        val move = when {
            dueFsrsCount > 0 -> ThinkingMoveCode.M6_RECALL
            weakestSkill == CognitiveSkillCode.S1_BASE_RATE -> ThinkingMoveCode.M2_PREDICT
            weakestSkill == CognitiveSkillCode.S2_COSTLY_SIGNAL -> ThinkingMoveCode.M1_DISTILL
            weakestSkill == CognitiveSkillCode.S3_MIN_PROBE -> ThinkingMoveCode.M4_QUESTION
            weakestSkill == CognitiveSkillCode.S5_PREMORTEM_72H -> ThinkingMoveCode.M2_PREDICT
            weakestSkill == CognitiveSkillCode.S6_SUNK_COST_CUT -> ThinkingMoveCode.M5_SYNTHESIZE
            else -> ThinkingMoveCode.M1_DISTILL
        }

        if (pendingVerify) {
            return SingleRecommendation(
                headline = "先交回当前成果：${state.currentTask.take(22)}",
                reasonLine = "尚有未核销切片 · 上次停点：${state.breakpoint10s.take(28)}",
                suggestedMinutes = 5,
                primaryActionCode = "openVerify",
                primaryActionLabel = "去验收本轮（可连刷 6 题快通）",
                verifyExpectation = "二选一：连刷 ≥6 题（正确率 ≥67%），或交真实成果过 Stage 2",
                matchedMove = move,
                matchedSkill = weakestSkill,
            )
        }

        if (curfewStage == NightCurfewStage.NIGHT_HARD_CURFEW) {
            return SingleRecommendation(
                headline = "深夜护眠收敛：仅留明早断点与简短收尾",
                reasonLine = "已过护眠硬锁点，停止高耗思维与奖励刺激 · 停点已存：${state.breakpoint10s.take(24)}",
                suggestedMinutes = 3,
                primaryActionCode = "nightWindDown",
                primaryActionLabel = "打开明日第 1 步 / 安睡卡",
                verifyExpectation = "写下明天坐桌前第 10 秒动作即停手休息",
                matchedMove = ThinkingMoveCode.M6_RECALL,
                matchedSkill = CognitiveSkillCode.S6_SUNK_COST_CUT,
            )
        }

        if (curfewStage == NightCurfewStage.EVENING_WIND_DOWN) {
            return SingleRecommendation(
                headline = "晚间无奖轻练：${state.nextRecall.ifBlank { state.currentTask }.take(24)}",
                reasonLine = "22:30 后不发放风存款，仅计入学习与 FSRS 错题巩固",
                suggestedMinutes = 10,
                primaryActionCode = "openQuizSprintVerify",
                primaryActionLabel = "轻刷 6 题收尾（0 放风奖）",
                verifyExpectation = "刷 6 题留错因或锁定明早断点后准备入睡",
                matchedMove = ThinkingMoveCode.M6_RECALL,
                matchedSkill = weakestSkill,
            )
        }

        if (dueFsrsCount > 0) {
            return SingleRecommendation(
                headline = "优先复测 ${dueFsrsCount} 条到期记忆：${state.nextRecall.take(20)}",
                reasonLine = "刚暴露薄弱项「${state.recentWeakness.take(18)}」· 先闭卷复现再开新题",
                suggestedMinutes = suggestedMin.coerceAtMost(12),
                primaryActionCode = "openQuizSprintVerify",
                primaryActionLabel = "⚡ 先刷 6 题复测热身",
                verifyExpectation = "不翻提示独立说出触发条件与避坑动作",
                matchedMove = ThinkingMoveCode.M6_RECALL,
                matchedSkill = weakestSkill,
            )
        }

        if (openSlicesCount > 0 || state.currentTask.isNotBlank()) {
            val actionCode = if (energy <= 2) "openQuizSprintVerify" else "startSlice10"
            val actionLabel = if (energy <= 2) {
                "⚡ 低电起步 · 先连刷 6 题挂一挡"
            } else {
                "▶ 按当前断点开跑 ${suggestedMin}m"
            }
            return SingleRecommendation(
                headline = "${state.activeTrack.take(8)} · ${state.currentTask.take(22)}",
                reasonLine = "断点：${state.breakpoint10s.take(28)} · 精力 $energy/5",
                suggestedMinutes = suggestedMin,
                primaryActionCode = actionCode,
                primaryActionLabel = actionLabel,
                verifyExpectation = "用「${move.code} ${move.shortLabel} × ${weakestSkill.code}」检验为什么这样推",
                matchedMove = move,
                matchedSkill = weakestSkill,
            )
        }

        return SingleRecommendation(
            headline = "先做 1 轮 ${move.code} ${move.shortLabel} × ${weakestSkill.code} 思维破冰",
            reasonLine = "当前无挂起切片 · 先把注意力咬合进今日目标",
            suggestedMinutes = 10,
            primaryActionCode = "openThinkingGymDirect",
            primaryActionLabel = "开启今日第 1 轮思维训练",
            verifyExpectation = "完成三拍推演并锁定 1 条可执行 IF-THEN",
            matchedMove = move,
            matchedSkill = weakestSkill,
        )
    }
}
