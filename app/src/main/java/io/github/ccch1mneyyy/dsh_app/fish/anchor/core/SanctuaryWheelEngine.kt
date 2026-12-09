package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import kotlin.math.abs

/**
 * V16.0.0 「时之轮」随机聚焦调度卡引擎 (Sanctuary Wheel Spotlight Engine) —— 纯 JVM。
 *
 * 解决用户痛点：
 * - 「要填写的东西越来越多，我的专注力和意志力支撑不住固定枯燥表单，希望弹出页主焦点能随机轮转、低摩擦、好看又有效。」
 *
 * 特性：
 * - 6 张形态各异的行动卡片（10m 最小起手、1 题破冰、语音 Live 一键唤醒、1 条碎碎念记账、今日最紧切片推进、5m 冷静复归）；
 * - 反重复轮转队列（近 2 张不连续撞车）+ 确定性伪随机偏移（支持测试传入 seed）；
 * - 严防“卡死期还要敲大段字”的挫败感：每张卡均可在 1 次点击或 1 句话内完成起手并点亮时之轮倒计时。
 */
enum class SanctuaryCardKind(
    val code: String,
    val badge: String,
    val colorHex: String,
) {
    WHEEL_IGNITE("wheel_ignite", "转动时之轮", "#2F5AF6"),
    ONE_QUIZ_SPARK("one_quiz_spark", "一题破冰", "#0D8A6A"),
    GEMINI_LIVE_BRIDGE("gemini_live_bridge", "Live 伴航点火", "#6344F5"),
    ONE_THOUGHT_HARVEST("one_thought_harvest", "1 句碎碎念", "#C56B12"),
    NEXT_SLICE_EXECUTE("next_slice_execute", "当前唯一切片", "#111622"),
    LOW_RESISTANCE_RESET("low_resistance_reset", "10s 止损断点", "#C83E37"),
}

data class SanctuarySpotlightCard(
    val kind: SanctuaryCardKind,
    val title: String,
    val subtitle: String,
    val primaryActionLabel: String,
    val suggestedMinutes: Int,
    val requiresTyping: Boolean,
    val quizPrompt: String = "",
    val quizChoices: List<String> = emptyList(),
    val quizCorrectIndex: Int = 0,
    val quizExplain: String = "",
)

data class SanctuaryWheelContext(
    val focusAnchor12: String,
    val activeTrackTitle: String,
    val currentSliceTitle: String,
    val liveConnected: Boolean,
    val escalationStage: Int,
    val todayCompletedSlices: Int,
    val dailyTargetSlots: Int,
    val breakBankMin: Int,
    val openFragmentCount: Int,
    val quizQuestionTitle: String,
    val quizChoices: List<String>,
    val quizCorrectIndex: Int,
    val quizExplain: String,
    val recentCardCodes: List<String>,
    val seed: Long,
)

object SanctuaryWheelEngine {

    fun buildCandidateCards(ctx: SanctuaryWheelContext): List<SanctuarySpotlightCard> {
        val anchor = ctx.focusAnchor12.ifBlank { "先翻开手头第 1 页做 10 分钟" }
        val sliceTitle = ctx.currentSliceTitle.ifBlank { anchor }
        val hasQuiz = ctx.quizQuestionTitle.isNotBlank() && ctx.quizChoices.size >= 2

        val list = mutableListOf(
            SanctuarySpotlightCard(
                kind = SanctuaryCardKind.WHEEL_IGNITE,
                title = "拨动时之轮 · 先转 10 分钟",
                subtitle = "不列大计划、不写长文字。手指拖转圆环选 10~25 分钟，立刻锁定「$anchor」。",
                primaryActionLabel = "转动开跑 10m",
                suggestedMinutes = 10,
                requiresTyping = false,
            ),
            SanctuarySpotlightCard(
                kind = SanctuaryCardKind.NEXT_SLICE_EXECUTE,
                title = "唯一切片：$sliceTitle",
                subtitle = "当前战役「${ctx.activeTrackTitle.ifBlank { "主线推进" }}」· 今日已稳态完成 ${ctx.todayCompletedSlices}/${ctx.dailyTargetSlots} 槽。",
                primaryActionLabel = "直接进这一槽 (15m)",
                suggestedMinutes = 15,
                requiresTyping = false,
            ),
            SanctuarySpotlightCard(
                kind = SanctuaryCardKind.GEMINI_LIVE_BRIDGE,
                title = if (ctx.liveConnected) "Live 已伴航 · 对着说话直接开始" else "一键唤起 Gemini Live 共驾",
                subtitle = if (ctx.liveConnected) {
                    "检测到伴航在线，保持外脑语言牵引可额外折算文字/放风配额。"
                } else {
                    "思维转不动时别硬扛，拉起 Live 讲出此刻最卡的那一小步。"
                },
                primaryActionLabel = if (ctx.liveConnected) "稳住伴航并开转 15m" else "唤起 Gemini Live",
                suggestedMinutes = 15,
                requiresTyping = false,
            ),
            SanctuarySpotlightCard(
                kind = SanctuaryCardKind.ONE_THOUGHT_HARVEST,
                title = "倾倒 1 句碎碎念（秒拿 +1m 余额）",
                subtitle = "脑子里还在乱转的杂念直接丢进收集箱，写 4 个字就放行你的注意力。",
                primaryActionLabel = "存 1 条并返航",
                suggestedMinutes = 10,
                requiresTyping = true,
            ),
            SanctuarySpotlightCard(
                kind = SanctuaryCardKind.LOW_RESISTANCE_RESET,
                title = if (ctx.escalationStage >= 1) "S${ctx.escalationStage} 低阻力断点核销" else "10s 深呼吸物理重置",
                subtitle = "不用自责也无需解释，点一下确认「我人回到桌前」，直接切回 10 分钟最小哨。",
                primaryActionLabel = "人在桌前 · 解除警报并开跑",
                suggestedMinutes = 10,
                requiresTyping = false,
            ),
        )

        if (hasQuiz) {
            list.add(
                SanctuarySpotlightCard(
                    kind = SanctuaryCardKind.ONE_QUIZ_SPARK,
                    title = "10 秒热身一题 · 激活前额叶",
                    subtitle = ctx.quizQuestionTitle,
                    primaryActionLabel = "答对即转时之轮",
                    suggestedMinutes = 10,
                    requiresTyping = false,
                    quizPrompt = ctx.quizQuestionTitle,
                    quizChoices = ctx.quizChoices.take(4),
                    quizCorrectIndex = ctx.quizCorrectIndex.coerceIn(0, (ctx.quizChoices.size - 1).coerceAtLeast(0)),
                    quizExplain = ctx.quizExplain,
                )
            )
        }
        return list
    }

    /**
     * 优先避开最近连续出现过的卡片，强接管(escalationStage >= 1)时提高破冰/时之轮/热身一题权重。
     */
    fun pickNextSpotlightCard(ctx: SanctuaryWheelContext): SanctuarySpotlightCard {
        val candidates = buildCandidateCards(ctx)
        val recentSet = ctx.recentCardCodes.takeLast(2).toSet()
        val freshPool = candidates.filterNot { it.kind.code in recentSet }.ifEmpty { candidates }

        val weighted = buildList {
            for (card in freshPool) {
                val weight = when {
                    ctx.escalationStage >= 1 && card.kind == SanctuaryCardKind.LOW_RESISTANCE_RESET -> 3
                    ctx.escalationStage >= 1 && card.kind == SanctuaryCardKind.ONE_QUIZ_SPARK -> 2
                    !ctx.liveConnected && card.kind == SanctuaryCardKind.GEMINI_LIVE_BRIDGE -> 2
                    card.kind == SanctuaryCardKind.WHEEL_IGNITE -> 2
                    else -> 1
                }
                repeat(weight) { add(card) }
            }
        }
        val idx = abs((ctx.seed xor (ctx.recentCardCodes.size.toLong() * 31L)).toInt()) % weighted.size
        return weighted[idx]
    }
}
