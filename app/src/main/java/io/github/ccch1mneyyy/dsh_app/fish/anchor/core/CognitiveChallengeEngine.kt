package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import kotlin.math.abs

/**
 * Pure-JVM Cognitive Challenge & Counterfactual Follow-up Engine.
 * Replaces static A-locked choice order and repetitive step 2/3 text with:
 * - Deterministic per-session option shuffling (`shuffleStep2Choices`)
 * - Targeted flaw-poking when user picks a wrong option (`buildChoicePokeFeedback`)
 * - 1st-hop counterfactual variable-shift follow-up (<50ms local, enriched async by LLM)
 * - Structured Echo Queue draft (`buildEchoDraft`) for next-day/next-task priming
 */
data class ShuffledDrillView(
    val drill: ThinkingDrillItem,
    val shuffledChoices: List<String>,
    val correctShuffledIndex: Int,
    val permutation: List<Int>,
)

data class CounterfactualChallenge(
    val drillId: String,
    val flawDiagnosis: String,
    val followUpQuestion: String,
    val variableShiftTag: String,
    val hintAnchor: String,
    val isAiGenerated: Boolean = false,
)

data class CognitiveEchoDraft(
    val originType: String,
    val topicTags: String,
    val correctionRule: String,
    val followUpQuestion: String,
    val priority: Int,
)

object CognitiveChallengeEngine {

    fun shuffleStep2Choices(drill: ThinkingDrillItem, sessionSeed: Long): ShuffledDrillView {
        val orig = drill.step2Choices
        if (orig.size <= 1) {
            return ShuffledDrillView(drill, orig, drill.step2CorrectIndex.coerceIn(0, (orig.size - 1).coerceAtLeast(0)), orig.indices.toList())
        }
        val seedHash = abs(drill.id.hashCode().toLong() * 31L + sessionSeed)
        val indices = orig.indices.toMutableList()
        var state = seedHash xor 0x5DEECE66DL
        for (i in indices.lastIndex downTo 1) {
            state = (state * 6364136223846793005L + 1442695040888963407L)
            val j = (abs(state ushr 17) % (i + 1).toLong()).toInt()
            val tmp = indices[i]
            indices[i] = indices[j]
            indices[j] = tmp
        }
        // Prevent degenerate identity mapping on 3+ choices when original correct index is 0
        if (orig.size >= 3 && indices[0] == drill.step2CorrectIndex && drill.step2CorrectIndex == 0) {
            val swapIdx = 1 + ((abs(seedHash) % (orig.size - 1).toLong()).toInt())
            val tmp = indices[0]
            indices[0] = indices[swapIdx]
            indices[swapIdx] = tmp
        }
        val shuffled = indices.map { orig[it] }
        val newCorrect = indices.indexOf(drill.step2CorrectIndex).coerceAtLeast(0)
        return ShuffledDrillView(drill, shuffled, newCorrect, indices)
    }

    fun buildChoicePokeFeedback(
        drill: ThinkingDrillItem,
        pickedText: String,
        isCorrect: Boolean,
    ): String {
        val cleanPick = pickedText.trim().take(40)
        val skill = ThinkingGymEngine.resolveSkillForDrill(drill)
        return if (isCorrect) {
            "抓准了硬约束「$cleanPick」。下一步别急着收工：直接进入条件反转挑刺，把结论推到边界。"
        } else {
            "你刚选了「$cleanPick」——先挑刺：这更像表层感受/次要噪声，漏掉了题干里的【${skill.shortLabel}】约束。带着这个漏洞进第 2 拍反推纠正。"
        }
    }

    fun buildLocalCounterfactualFollowUp(
        drill: ThinkingDrillItem,
        userPickedText: String,
        userReasoning: String,
        isChoiceCorrect: Boolean,
    ): CounterfactualChallenge {
        val cleanReason = userReasoning.trim().take(70)
        val skill = ThinkingGymEngine.resolveSkillForDrill(drill)
        val anchors = drill.expectedAnchors.filter { it.isNotBlank() }.take(3)
        val anchorHint = if (anchors.isNotEmpty()) anchors.joinToString(" / ") else "时间窗 / 成本 / 可验证证据"

        if (!isChoiceCorrect) {
            return CounterfactualChallenge(
                drillId = drill.id,
                flawDiagnosis = "错位归因：你选了「${userPickedText.take(24)}」，但 ${drill.domain} 里真正决定成败的是硬约束而非表层变量。",
                followUpQuestion = "假设你按刚才选的「${userPickedText.take(18)}」加倍投入（时间/钱翻倍），为什么问题大概率还在原地打转？把你的 1 句反例写出来。",
                variableShiftTag = "逆向打脸 · ${skill.code}",
                hintAnchor = anchorHint,
            )
        }

        if (cleanReason.length < 10) {
            return CounterfactualChallenge(
                drillId = drill.id,
                flawDiagnosis = "结论压得太扁：方向对了，但还没给出改变条件后的失效边界。",
                followUpQuestion = "再变一个条件：${drill.step3WhatIfPrompt} —— 如果这一步被突发打断（比如只剩一半时间），你的最小动作会缩成哪 1 步？",
                variableShiftTag = "压缩极限 · ${skill.code}",
                hintAnchor = anchorHint,
            )
        }

        val hitAnchor = anchors.firstOrNull { cleanReason.contains(it, ignoreCase = true) }
        return if (hitAnchor != null) {
            CounterfactualChallenge(
                drillId = drill.id,
                flawDiagnosis = "命中关键变量「$hitAnchor」，逻辑主干成立。继续升半档压力测试。",
                followUpQuestion = "你在推演里押注了「$cleanReason」。反条件追问：若「$hitAnchor」恰好不可控或信息是二手转述，你今天会先改哪 1 个动作来兜底？",
                variableShiftTag = "反条件兜底 · ${skill.code}",
                hintAnchor = drill.defaultIfThenRule.take(40),
            )
        } else {
            CounterfactualChallenge(
                drillId = drill.id,
                flawDiagnosis = "思路有推进，但和「${anchors.firstOrNull().orEmpty().ifBlank { "硬约束" }}」还差半步对齐。",
                followUpQuestion = "顺着你的话「$cleanReason」往后推 72 小时：哪一个隐蔽前提一旦不成立，整套打算会直接崩盘？",
                variableShiftTag = "72h 爆雷挑刺 · ${skill.code}",
                hintAnchor = anchorHint,
            )
        }
    }

    fun buildEchoDraftFromVerdict(
        drill: ThinkingDrillItem,
        userReasoning: String,
        extractedRule: String,
        passedIndependently: Boolean,
        followUpQuestion: String,
    ): CognitiveEchoDraft {
        val skill = ThinkingGymEngine.resolveSkillForDrill(drill)
        val topicTags = listOf(drill.domain, skill.code, skill.shortLabel)
            .joinToString(",") { it.replace(",", "·").trim() }
        val cleanRule = extractedRule.trim().ifBlank { drill.defaultIfThenRule }
        val q = if (passedIndependently) {
            "复测 ${drill.domain}：不看提示，上次结论「${cleanRule.take(36)}」在什么情况下会失效？"
        } else {
            followUpQuestion.ifBlank { "再战卡点：${drill.step3WhatIfPrompt}（你上次卡在：${userReasoning.take(28)}）" }
        }
        return CognitiveEchoDraft(
            originType = "cognitive",
            topicTags = topicTags,
            correctionRule = cleanRule,
            followUpQuestion = q,
            priority = if (passedIndependently) 2 else 4,
        )
    }
}
