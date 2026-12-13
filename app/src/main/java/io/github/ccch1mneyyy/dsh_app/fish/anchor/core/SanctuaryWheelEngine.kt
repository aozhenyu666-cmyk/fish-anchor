package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import kotlin.math.abs

/**
 * V18.0.0 「时之轮」随机交互与结果总控卡引擎 (Sanctuary Wheel Spotlight Engine) —— 纯 JVM。
 *
 * 兼具「随机轮转发现 + 可当场管理/编辑/核对结果」双重属性：
 * - 保留原有 6 张核心起手/破冰卡 (`wheel_ignite`, `one_quiz_spark`, `gemini_live_bridge`, `one_thought_harvest`, `next_slice_execute`, `low_resistance_reset`)；
 * - 新增 4 张直编与结果审计卡 (`lego_queue_edit`, `horizon_edit`, `verify_result_check`, `four_bucket_result`, `day_journal_result`, `gemini_harvest_exec` —— 共 11 张或精炼 10 张交互卡)；
 * - 支持在底部导航栏「圣殿」标签页与全屏 `FocusSanctuaryActivity` 共用同一套随机抽取与状态渲染逻辑；
 * - 严格零 Emoji，反重复抽签（近 2 次不撞车），支持 `forceKindCode` 按需直切任意模块。
 */
enum class SanctuaryCardKind(
    val code: String,
    val badge: String,
    val colorHex: String,
    val groupCode: String = "ignite",
) {
    WHEEL_IGNITE("wheel_ignite", "转动时之轮", "#2F5AF6", "ignite"),
    ONE_QUIZ_SPARK("one_quiz_spark", "一题破冰", "#0D8A6A", "mind"),
    COGNITIVE_WARMUP("cognitive_warmup", "思维热身推演", "#7C3AED", "mind"),
    GEMINI_LIVE_BRIDGE("gemini_live_bridge", "Live 伴航点火", "#6344F5", "ignite"),
    ONE_THOUGHT_HARVEST("one_thought_harvest", "1 句碎碎念", "#C56B12", "mind"),
    NEXT_SLICE_EXECUTE("next_slice_execute", "当前唯一切片", "#111622", "ignite"),
    LOW_RESISTANCE_RESET("low_resistance_reset", "10s 止损断点", "#C83E37", "ignite"),
    LEGO_QUEUE_EDIT("lego_queue_edit", "积木排班直编", "#B45309", "plan"),
    HORIZON_EDIT("horizon_edit", "周日规划直编", "#0D8A6A", "plan"),
    VERIFY_RESULT_CHECK("verify_result_check", "验收结果与三锁", "#2457D6", "audit"),
    FOUR_BUCKET_RESULT("four_bucket_result", "四栏实测结果", "#141923", "audit"),
    DAY_JOURNAL_RESULT("day_journal_result", "复盘与精力打分", "#5B21B6", "audit"),
    GEMINI_HARVEST_EXEC("gemini_harvest_exec", "外脑收割直执", "#0F766E", "plan"),
    GEMINI_PLAN_COBUILD("gemini_plan_cobuild", "强制共建计划", "#2F5AF6", "plan"),
    SPACED_RECALL_AUDIT("spaced_recall_audit", "2h回马枪复核", "#D97706", "mind"),
    AI_LANDING_VALVE("ai_landing_valve", "AI 20m落地压缩", "#B91C1C", "audit"),
    BEDTIME_CURFEW("bedtime_curfew", "深夜护眠锁", "#1C1917", "audit"),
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
    val openSliceCount: Int = 0,
    val weekOneThing: String = "",
    val todayPlanNote: String = "",
    val breakpoint10s: String = "",
    val urgentRealTaskCount: Int = 0,
    val urgentRealTaskTitle: String = "",
    val studyMin: Int = 0,
    val aiMin: Int = 0,
    val greyMin: Int = 0,
    val entMin: Int = 0,
    val hasPendingHarvestOrCompiled: Boolean = false,
    val pendingHarvestSummary: String = "",
    val todayEnergyScore: Int = 3,
    val todayJournalSummary: String = "",
    val forceKindCode: String = "",
    val dueSpacedRecall: SpacedRecallItem? = null,
    val userRequestedShuffle: Boolean = false,
    val warmupCase: CognitiveWarmupCase? = null,
    val warmupDoneToday: Boolean = false,
    val aiValveDue: Boolean = false,
    val aiUnverifiedStreakMin: Int = 0,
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
                    "检测到伴航在线，保持外脑语言牵引可额外折算文字配额。"
                } else {
                    "思维转不动时别硬扛，拉起 Live 讲出此刻最卡的那一小步。"
                },
                primaryActionLabel = if (ctx.liveConnected) "稳住伴航并开转 15m" else "唤起 Gemini Live",
                suggestedMinutes = 15,
                requiresTyping = false,
            ),
            SanctuarySpotlightCard(
                kind = SanctuaryCardKind.ONE_THOUGHT_HARVEST,
                title = if (ctx.urgentRealTaskCount > 0) {
                    "72h 硬死线 (${ctx.urgentRealTaskCount} 项) 与碎碎念仓"
                } else {
                    "倾倒 1 句碎碎念（秒拿 +1m 余额）"
                },
                subtitle = if (ctx.urgentRealTaskTitle.isNotBlank()) {
                    "最近紧要：${ctx.urgentRealTaskTitle}（可在此直接记念头或销账）"
                } else {
                    "脑子里还在乱转的杂念直接丢进收集箱，写 4 个字就放行你的注意力。"
                },
                primaryActionLabel = "存 1 条并返航",
                suggestedMinutes = 10,
                requiresTyping = true,
            ),
            SanctuarySpotlightCard(
                kind = SanctuaryCardKind.LOW_RESISTANCE_RESET,
                title = if (ctx.escalationStage >= 1) "S${ctx.escalationStage} 低阻力解除接管" else "10s 物理重置 · 人回桌前",
                subtitle = if (ctx.breakpoint10s.isNotBlank()) {
                    "直接接起上次 10 秒断点：「${ctx.breakpoint10s}」"
                } else {
                    "不用自责也无需解释，点一下确认回到桌前，直接切回 10 分钟最小哨。"
                },
                primaryActionLabel = "人在桌前 · 解除警报并开跑",
                suggestedMinutes = 10,
                requiresTyping = false,
            ),
            SanctuarySpotlightCard(
                kind = SanctuaryCardKind.LEGO_QUEUE_EDIT,
                title = "今日积木排班直编（待跑 ${ctx.openSliceCount} 块）",
                subtitle = if (ctx.openSliceCount < 2) {
                    "当前队列不足 2 块！直接在这里点预制积木补齐或将卡死任务降成 10m。"
                } else {
                    "可直接在下方调整先后顺序、一键降 10m 微步或增补今日接力队列。"
                },
                primaryActionLabel = "拼入并立刻开跑 15m",
                suggestedMinutes = 15,
                requiresTyping = false,
            ),
            SanctuarySpotlightCard(
                kind = SanctuaryCardKind.HORIZON_EDIT,
                title = "周 / 日规划与 10 秒断点直编",
                subtitle = if (ctx.weekOneThing.isNotBlank()) {
                    "本周头等大事：${ctx.weekOneThing}（可随时在此微调今日单句排期）"
                } else {
                    "尚未锚定本周头等大事：写一句本周核心与今日唯一微排期即刻收敛。"
                },
                primaryActionLabel = "保存规划并锁焦 15m",
                suggestedMinutes = 15,
                requiresTyping = false,
            ),
            SanctuarySpotlightCard(
                kind = SanctuaryCardKind.VERIFY_RESULT_CHECK,
                title = "验收实况：已核销 ${ctx.todayCompletedSlices}/${ctx.dailyTargetSlots} 槽",
                subtitle = "可用放风余额 ${ctx.breakBankMin}m · 查 3 把机械锁状态并一键交图+口述硬验收。",
                primaryActionLabel = "进入 10m 硬验收台",
                suggestedMinutes = 10,
                requiresTyping = false,
            ),
            SanctuarySpotlightCard(
                kind = SanctuaryCardKind.FOUR_BUCKET_RESULT,
                title = "今日四栏实测结果总览",
                subtitle = "正事 ${ctx.studyMin}m · AI ${ctx.aiMin}m · 灰区 ${ctx.greyMin}m · 红区 ${ctx.entMin}m（对照结果防空聊跑偏）",
                primaryActionLabel = "发行为审计单给 Gemini",
                suggestedMinutes = 15,
                requiresTyping = false,
            ),
            SanctuarySpotlightCard(
                kind = SanctuaryCardKind.DAY_JOURNAL_RESULT,
                title = "今日精力打分 (${ctx.todayEnergyScore}/5) 与 1 句复盘",
                subtitle = if (ctx.todayJournalSummary.isNotBlank()) {
                    "已记录：${ctx.todayJournalSummary}"
                } else {
                    "随手点选 1-5 精力分写 1 句今日得失，晚上无需再单独打开表格补账。"
                },
                primaryActionLabel = "保存复盘并定明早第 1 步",
                suggestedMinutes = 10,
                requiresTyping = false,
            ),
        )

        if (ctx.hasPendingHarvestOrCompiled) {
            list.add(
                SanctuarySpotlightCard(
                    kind = SanctuaryCardKind.GEMINI_HARVEST_EXEC,
                    title = "外脑新指令 / DS 编译草案待生效",
                    subtitle = ctx.pendingHarvestSummary.ifBlank { "刚刚捕获到 Gemini 调度回复或编译切片，点一下立刻生效入库。" },
                    primaryActionLabel = "一键采纳生效",
                    suggestedMinutes = 15,
                    requiresTyping = false,
                ),
            )
        }

        list.add(
            SanctuarySpotlightCard(
                kind = SanctuaryCardKind.GEMINI_PLAN_COBUILD,
                title = if (ctx.openSliceCount == 0) "今日零积木 · 强制唤起 Gemini 共建计划" else "注入 Gemini Skill 固件 · 深化当前计划",
                subtitle = if (ctx.openSliceCount == 0) {
                    "不自己硬扛列清单！一键把今日上下文 + 计划 Skill 塞给 Gemini，30 秒吐出前 3 块 10m 动作；或点下方「1 秒生成 3 块起手」。"
                } else {
                    "当前还剩 ${ctx.openSliceCount} 块待跑切片。可一键给 Gemini 挂载严苛验收 / 72h 排雷 / 破冰 Skill 固件。"
                },
                primaryActionLabel = "1 秒先生成 3 块 10m 破冰计划",
                suggestedMinutes = 10,
                requiresTyping = false,
            ),
        )

        val dueRecall = ctx.dueSpacedRecall
        if (dueRecall != null) {
            list.add(
                SanctuarySpotlightCard(
                    kind = SanctuaryCardKind.SPACED_RECALL_AUDIT,
                    title = "2h 回马枪复核：${dueRecall.topic}",
                    subtitle = dueRecall.stem,
                    primaryActionLabel = "完成回马枪复核并开跑",
                    suggestedMinutes = 10,
                    requiresTyping = false,
                    quizPrompt = dueRecall.stem,
                    quizChoices = dueRecall.options.take(4),
                    quizCorrectIndex = dueRecall.correctIndex.coerceIn(0, (dueRecall.options.size - 1).coerceAtLeast(0)),
                    quizExplain = dueRecall.analysis,
                ),
            )
        }

        val warmCase = ctx.warmupCase ?: CognitiveWarmupEngine.pickDailyWarmup(ctx.seed.toString())
        list.add(
            SanctuarySpotlightCard(
                kind = SanctuaryCardKind.COGNITIVE_WARMUP,
                title = "阶梯思维健身房 · ${warmCase.domainBadge}",
                subtitle = "${warmCase.scenario} —— ${warmCase.question}",
                primaryActionLabel = "提交推演并拉活思维",
                suggestedMinutes = 10,
                requiresTyping = true,
                quizPrompt = warmCase.causalPrompt,
                quizChoices = warmCase.choices,
                quizCorrectIndex = warmCase.correctIndex,
                quizExplain = warmCase.firstPrinciplesBreakdown,
            ),
        )

        if (ctx.aiValveDue || ctx.aiUnverifiedStreakMin > 0 || ctx.forceKindCode == SanctuaryCardKind.AI_LANDING_VALVE.code) {
            list.add(
                SanctuarySpotlightCard(
                    kind = SanctuaryCardKind.AI_LANDING_VALVE,
                    title = "AI 连续空聊落地压缩（已连用 ${ctx.aiUnverifiedStreakMin}m）",
                    subtitle = "停掉继续泛聊：用 30 秒把刚跟 Gemini 聊的内容压成 1 句行动规则或直接切 10m 物理真题切片。",
                    primaryActionLabel = "压成行动规则 / 切 10m 切片",
                    suggestedMinutes = 10,
                    requiresTyping = true,
                ),
            )
        }

        list.add(
            SanctuarySpotlightCard(
                kind = SanctuaryCardKind.BEDTIME_CURFEW,
                title = "深夜护眠铁律已激活 · 收尾定明日首步",
                subtitle = "夜间已切断浏览器、刷题续命与未归类应用，只保留电话/闹钟。锁好明早 10 秒第 1 步即刻休息。",
                primaryActionLabel = "锁明早第 1 步并安心入睡",
                suggestedMinutes = 10,
                requiresTyping = true,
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
                ),
            )
        }
        return list
    }

    /**
     * 优先响应 `forceKindCode`；否则避开最近连续 2 次卡片，按当前现场缺口加权抽取随机编辑/结果/起手卡。
     */
    fun pickNextSpotlightCard(ctx: SanctuaryWheelContext): SanctuarySpotlightCard {
        val candidates = buildCandidateCards(ctx)
        val forced = ctx.forceKindCode.trim()
        if (forced.isNotEmpty()) {
            val matched = candidates.firstOrNull { it.kind.code == forced }
            if (matched != null) return matched
        }

        if (ctx.aiValveDue) {
            candidates.firstOrNull { it.kind == SanctuaryCardKind.AI_LANDING_VALVE }?.let { return it }
        }

        val recentSet = ctx.recentCardCodes.takeLast(2).toSet()
        val normalPool = candidates.filterNot { it.kind == SanctuaryCardKind.BEDTIME_CURFEW }
        val freshPool = normalPool.filterNot { it.kind.code in recentSet }.ifEmpty { normalPool }

        if (!ctx.userRequestedShuffle &&
            ctx.openSliceCount == 0 &&
            ctx.todayCompletedSlices == 0 &&
            !ctx.hasPendingHarvestOrCompiled &&
            SanctuaryCardKind.GEMINI_PLAN_COBUILD.code !in recentSet
        ) {
            freshPool.firstOrNull { it.kind == SanctuaryCardKind.GEMINI_PLAN_COBUILD }?.let { return it }
        }

        if (ctx.dueSpacedRecall != null && SanctuaryCardKind.SPACED_RECALL_AUDIT.code !in recentSet) {
            freshPool.firstOrNull { it.kind == SanctuaryCardKind.SPACED_RECALL_AUDIT }?.let { return it }
        }

        val weighted = buildList {
            for (card in freshPool) {
                val weight = when {
                    ctx.openSliceCount == 0 && ctx.todayCompletedSlices == 0 && card.kind == SanctuaryCardKind.GEMINI_PLAN_COBUILD -> 6
                    ctx.hasPendingHarvestOrCompiled && card.kind == SanctuaryCardKind.GEMINI_HARVEST_EXEC -> 4
                    !ctx.warmupDoneToday && card.kind == SanctuaryCardKind.COGNITIVE_WARMUP -> 2
                    ctx.escalationStage >= 1 && card.kind == SanctuaryCardKind.LOW_RESISTANCE_RESET -> 3
                    ctx.escalationStage >= 1 && card.kind == SanctuaryCardKind.ONE_QUIZ_SPARK -> 2
                    !ctx.liveConnected && card.kind == SanctuaryCardKind.GEMINI_LIVE_BRIDGE -> 2
                    ctx.openSliceCount < 2 && card.kind == SanctuaryCardKind.LEGO_QUEUE_EDIT -> 3
                    ctx.weekOneThing.isBlank() && card.kind == SanctuaryCardKind.HORIZON_EDIT -> 2
                    ctx.urgentRealTaskCount > 0 && card.kind == SanctuaryCardKind.ONE_THOUGHT_HARVEST -> 2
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
