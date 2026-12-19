package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Layer 3 Pure-JVM Stepped 4-Step Atomic Reasoning Gym (`L0 -> L1 -> L2 -> L3`):
 * Directly operationalizes:
 * - Six-Dimensional Thinking V3 (skill moves vs compute capacity + bidirectional timing protocol)
 * - ThinkingGymOS (same-screen short target + 4 atomic steps + What-if variable shift + IF-THEN tree)
 * - Split Referee (genuine misconception -> scaffolded 2-step teaching + 0m -> fresh variant retest;
 *   bluff/paste/shallow rush -> audio-haptic penalty)
 */
enum class CognitiveSkillCode(
    val code: String,
    val shortLabel: String,
    val coreRule: String,
) {
    S1_BASE_RATE("S1", "基准率与反事实", "先查1000例真实底数，再只砍1个卡脖子变量"),
    S2_COSTLY_SIGNAL("S2", "高成本信号识别", "忽略漂亮话，只看对方或自己愿付的不可逆成本"),
    S3_MIN_PROBE("S3", "最小采数实验", "缺核心事实时拒绝空想，先用5分钟低成本动作采一手样本"),
    S4_FIRST_PRINCIPLES("S4", "第一性硬事实拆解", "剥离情绪修饰，圈死主体、时间差与硬约束三要素"),
    S5_PREMORTEM_72H("S5", "72h逆向排雷", "动手前先倒推72小时后最可能在哪一环爆雷并提前封口"),
    S6_SUNK_COST_CUT("S6", "沉没成本清零", "已经花掉的时间归零，只按接下来10分钟的边际收益决断"),
    ;

    companion object {
        fun fromCode(raw: String?): CognitiveSkillCode =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: S4_FIRST_PRINCIPLES
    }
}

/**
 * Six-Dice Layer-1 atomic cognitive moves (`M1–M6`) paired with Cognitive OS weapons (`S1–S6`).
 */
enum class ThinkingMoveCode(
    val code: String,
    val shortLabel: String,
    val focusPrompt: String,
) {
    M1_DISTILL("M1", "精简", "提取核心主体与硬条件，剔除情绪与无关修饰"),
    M2_PREDICT("M2", "预判", "正反推演改变 1 个关键变量后的后果变化"),
    M3_ANALOGIZE("M3", "联想", "识别跨情境的底层同构规律，不靠表层词面生搬"),
    M4_QUESTION("M4", "提问", "揪出缺失的一手底数，提出最能翻转结论的 1 个问题"),
    M5_SYNTHESIZE("M5", "建网", "把新洞见挂进旧认知节点并修正原有假设"),
    M6_RECALL("M6", "回想", "合上提示闭卷复现推导路径与 IF-THEN 动作"),
    ;

    companion object {
        fun fromCode(raw: String?): ThinkingMoveCode =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: M1_DISTILL
    }
}

data class SkillMasteryItem(
    val skill: CognitiveSkillCode,
    val totalAttempts: Int,
    val independentPasses: Int,
    val levelLabel: String,
)

enum class ThinkingTier(
    val code: String,
    val label: String,
    val minSec: Int,
    val maxSec: Int,
) {
    L0_SCAFFOLD("L0_SCAFFOLD", "L0 脚手架入门", 5, 180),
    L1_REFLEX("L1_REFLEX", "L1 单步限时", 3, 25),
    L2_MULTIFACTOR("L2_MULTIFACTOR", "L2 多因变更要素", 10, 120),
    L3_ADVERSARIAL("L3_ADVERSARIAL", "L3 博弈反事实重构", 15, 240),
    ;

    fun nextUp(): ThinkingTier = when (this) {
        L0_SCAFFOLD -> L1_REFLEX
        L1_REFLEX -> L2_MULTIFACTOR
        L2_MULTIFACTOR -> L3_ADVERSARIAL
        L3_ADVERSARIAL -> L3_ADVERSARIAL
    }

    fun nextDown(): ThinkingTier = when (this) {
        L0_SCAFFOLD -> L0_SCAFFOLD
        L1_REFLEX -> L0_SCAFFOLD
        L2_MULTIFACTOR -> L1_REFLEX
        L3_ADVERSARIAL -> L2_MULTIFACTOR
    }

    companion object {
        fun fromCode(raw: String?): ThinkingTier =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: L0_SCAFFOLD
    }
}

enum class BidirectionalTimerVerdict(val label: String) {
    TOO_FAST_SUSPECT_SHALLOW("秒答抢答嫌疑（思考下限未满）"),
    ON_PACE("双向配速达标"),
    TIMEOUT_SLOW_RETRIEVAL("超时提取过慢（未自动化）"),
}

enum class GymAttemptCategory {
    INDEPENDENT_PASS,
    GENUINE_MISCONCEPTION,
    BLUFF_OR_RUSH,
}

data class ThinkingDrillItem(
    val id: String,
    val tier: ThinkingTier,
    val dimension: String,
    val domain: String,
    val shortMaterial: String,
    val step1FactPrompt: String,
    val step2Choices: List<String>,
    val step2CorrectIndex: Int,
    val step3WhatIfPrompt: String,
    val expectedAnchors: List<String>,
    val scaffoldStepAHint: String,
    val scaffoldStepBChoices: List<String>,
    val scaffoldStepBCorrectIndex: Int,
    val defaultIfThenRule: String,
    val standardBreakdown: String,
    val sourceTag: String = "seed",
)

data class GymAttemptVerdict(
    val category: GymAttemptCategory,
    val timingVerdict: BidirectionalTimerVerdict,
    val bonusBankMin: Int,
    val headline: String,
    val detailFeedback: String,
    val scaffoldHint: String,
    val scaffoldChoices: List<String>,
    val scaffoldCorrectIndex: Int,
    val needsFreshVariant: Boolean,
    val extractedIfThenRule: String,
    val nextTier: ThinkingTier,
)

object ThinkingGymEngine {
    enum class Beat { CLARIFY_PREMISE, PROBE_COUNTERFACTUAL, LOCK_IF_THEN }
    enum class Review { ACCEPT, RETRY, NEEDS_EVIDENCE }

    data class Dialogue(
        val drill: ThinkingDrillItem,
        val beat: Beat = Beat.CLARIFY_PREMISE,
        val premise: String = "",
        val counterfactual: String = "",
        val rule: String = "",
        val failures: Int = 0,
        val usedHelp: Boolean = false,
    ) {
        val skill get() = resolveSkillForDrill(drill)
        val tier get() = drill.tier
        val complete get() = rule.isNotEmpty()
        val independent get() = complete && !usedHelp && tier != ThinkingTier.L0_SCAFFOLD
        val choices get() = if (!complete && failures >= 2) drill.scaffoldStepBChoices else emptyList()
        val prompt get() = when {
            complete -> ""
            failures >= 2 -> drill.scaffoldStepAHint
            beat == Beat.CLARIFY_PREMISE -> drill.step1FactPrompt
            beat == Beat.PROBE_COUNTERFACTUAL -> drill.step3WhatIfPrompt
            else -> "将「" + skill.shortLabel + "」锁定为可复测的触发条件和可执行动作。"
        }
    }

    /** A reviewer owns semantic acceptance. Replays of a previous beat cannot advance this one. */
    fun advance(
        state: Dialogue, answering: Beat, review: Review, answer: String, action: String = "",
    ): Dialogue {
        if (state.complete || state.beat != answering || review == Review.NEEDS_EVIDENCE) return state
        if (review == Review.RETRY) {
            val n = (state.failures + 1).coerceAtMost(2)
            return state.copy(failures = n, usedHelp = state.usedHelp || n == 2)
        }
        if (answer.isBlank()) return state
        return when (state.beat) {
            Beat.CLARIFY_PREMISE -> state.copy(
                premise = answer.trim(), beat = Beat.PROBE_COUNTERFACTUAL, failures = 0)
            Beat.PROBE_COUNTERFACTUAL -> state.copy(
                counterfactual = answer.trim(), beat = Beat.LOCK_IF_THEN, failures = 0)
            Beat.LOCK_IF_THEN -> if (action.isBlank()) state else state.copy(
                rule = "IF " + answer.trim().take(70) + " -> THEN " + action.trim().take(76), failures = 0)
        }
    }

    private val VAGUE_DRAFT_RE = Regex("^(不知道|随便|感觉|猜的|大概|没错|选这个|就是这样|对的|跳过)[。！!.]*$")
    private val CAUSAL_ANCHOR_RE = Regex(
        "(?:因为|所以|如果|否则|但是|前提|条件|基期|现期|时间|成本|收益|风险|变量|视野|兵线|信息|官方|死线|边界|反例|排除|降|升|错|先|再|[0-9])",
    )

    fun resolveSkillForDrill(drill: ThinkingDrillItem): CognitiveSkillCode {
        val tagLower = drill.sourceTag.trim().lowercase()
        val idLower = drill.id.trim().lowercase()
        val dimUpper = drill.dimension.trim().uppercase()
        when {
            tagLower == "v26_s1" || idLower.startsWith("tg_v26_s1_") || dimUpper.startsWith("S1 ") -> return CognitiveSkillCode.S1_BASE_RATE
            tagLower == "v26_s2" || idLower.startsWith("tg_v26_s2_") || dimUpper.startsWith("S2 ") -> return CognitiveSkillCode.S2_COSTLY_SIGNAL
            tagLower == "v26_s3" || idLower.startsWith("tg_v26_s3_") || dimUpper.startsWith("S3 ") -> return CognitiveSkillCode.S3_MIN_PROBE
            tagLower == "v26_s4" || idLower.startsWith("tg_v26_s4_") || dimUpper.startsWith("S4 ") -> return CognitiveSkillCode.S4_FIRST_PRINCIPLES
            tagLower == "v26_s5" || idLower.startsWith("tg_v26_s5_") || dimUpper.startsWith("S5 ") -> return CognitiveSkillCode.S5_PREMORTEM_72H
            tagLower == "v26_s6" || idLower.startsWith("tg_v26_s6_") || dimUpper.startsWith("S6 ") -> return CognitiveSkillCode.S6_SUNK_COST_CUT
        }
        val text = "${drill.id} ${drill.dimension} ${drill.domain} ${drill.shortMaterial} ${drill.defaultIfThenRule}"
        return when {
            text.contains("基准") || text.contains("反事实") || text.contains("胜率") || text.contains("概率") -> CognitiveSkillCode.S1_BASE_RATE
            text.contains("信号") || text.contains("Cheap Talk") || text.contains("承诺") || text.contains("作弊") || text.contains("机制") -> CognitiveSkillCode.S2_COSTLY_SIGNAL
            text.contains("采数") || text.contains("一手") || text.contains("求证") || text.contains("电话") || text.contains("试投") -> CognitiveSkillCode.S3_MIN_PROBE
            text.contains("72h") || text.contains("预判") || text.contains("爆雷") || text.contains("死线") || text.contains("买菜") || text.contains("转院") -> CognitiveSkillCode.S5_PREMORTEM_72H
            text.contains("沉没") || text.contains("止损") || text.contains("伪努力") || text.contains("熬夜") || text.contains("归零") -> CognitiveSkillCode.S6_SUNK_COST_CUT
            else -> CognitiveSkillCode.S4_FIRST_PRINCIPLES
        }
    }

    fun resolveMoveForDrill(drill: ThinkingDrillItem): ThinkingMoveCode {
        val text = "${drill.dimension} ${drill.step1FactPrompt} ${drill.step3WhatIfPrompt} ${drill.defaultIfThenRule}"
        return when {
            text.contains("回想") || text.contains("复述") || text.contains("闭卷") -> ThinkingMoveCode.M6_RECALL
            text.contains("类比") || text.contains("迁移") || text.contains("联想") -> ThinkingMoveCode.M3_ANALOGIZE
            text.contains("缺失") || text.contains("底数") || text.contains("问") || text.contains("求证") -> ThinkingMoveCode.M4_QUESTION
            text.contains("预判") || text.contains("推演") || text.contains("变化") || text.contains("72h") -> ThinkingMoveCode.M2_PREDICT
            text.contains("体系") || text.contains("关联") || text.contains("归零") || text.contains("修正") -> ThinkingMoveCode.M5_SYNTHESIZE
            else -> when (resolveSkillForDrill(drill)) {
                CognitiveSkillCode.S1_BASE_RATE -> ThinkingMoveCode.M2_PREDICT
                CognitiveSkillCode.S2_COSTLY_SIGNAL -> ThinkingMoveCode.M1_DISTILL
                CognitiveSkillCode.S3_MIN_PROBE -> ThinkingMoveCode.M4_QUESTION
                CognitiveSkillCode.S4_FIRST_PRINCIPLES -> ThinkingMoveCode.M1_DISTILL
                CognitiveSkillCode.S5_PREMORTEM_72H -> ThinkingMoveCode.M2_PREDICT
                CognitiveSkillCode.S6_SUNK_COST_CUT -> ThinkingMoveCode.M5_SYNTHESIZE
            }
        }
    }

    fun buildSkillMasteryList(statsMap: Map<String, Pair<Int, Int>>): List<SkillMasteryItem> =
        CognitiveSkillCode.entries.map { sk ->
            val (tot, indep) = statsMap[sk.code] ?: (0 to 0)
            val lvl = when {
                indep >= 5 -> "精通"
                indep >= 2 -> "熟练"
                tot >= 1 -> "入门"
                else -> "待练"
            }
            SkillMasteryItem(sk, tot, indep, lvl)
        }

    fun buildSkillMasterySummaryLine(statsMap: Map<String, Pair<Int, Int>>): String {
        val items = buildSkillMasteryList(statsMap)
        val weakest = items.minByOrNull { it.independentPasses * 10 + it.totalAttempts } ?: return ""
        return items.joinToString(" ") { "${it.skill.code}:${it.independentPasses}" } + "（最弱:${weakest.skill.code} ${weakest.skill.shortLabel}）"
    }

    fun evaluateBidirectionalTiming(tier: ThinkingTier, elapsedSec: Int): BidirectionalTimerVerdict {
        val sec = elapsedSec.coerceAtLeast(0)
        return when {
            sec < tier.minSec -> BidirectionalTimerVerdict.TOO_FAST_SUSPECT_SHALLOW
            sec > tier.maxSec -> BidirectionalTimerVerdict.TIMEOUT_SLOW_RETRIEVAL
            else -> BidirectionalTimerVerdict.ON_PACE
        }
    }

    fun normalizeIfThenRule(rawDraft: String, fallback: String): String {
        val clean = rawDraft.trim()
        if (clean.length < 8 || VAGUE_DRAFT_RE.matches(clean)) return fallback
        if (clean.startsWith("IF", ignoreCase = true) && (clean.contains("->") || clean.contains("THEN", ignoreCase = true))) {
            return clean.take(140)
        }
        if (clean.contains("->") || clean.contains("→")) {
            val normalized = clean.replace("→", "->")
            return if (normalized.startsWith("IF", ignoreCase = true)) normalized.take(140) else "IF $normalized".take(140)
        }
        return "IF 遇到同类场景 -> THEN $clean".take(140)
    }

    fun resolveNextTier(
        current: ThinkingTier,
        recentIndependentResults: List<Boolean>,
    ): ThinkingTier {
        if (recentIndependentResults.size >= 3 && recentIndependentResults.takeLast(3).all { it }) {
            return current.nextUp()
        }
        if (recentIndependentResults.size >= 2 && recentIndependentResults.takeLast(2).all { !it }) {
            return current.nextDown()
        }
        return current
    }

    fun evaluateDrillAttempt(
        drill: ThinkingDrillItem,
        chosenStep2Index: Int,
        whatIfAnswer: String,
        ifThenDraft: String,
        elapsedSec: Int,
        usedScaffold: Boolean = false,
        pastedSuspected: Boolean = false,
        recentSubmissions: List<String> = emptyList(),
        recentIndependentResults: List<Boolean> = emptyList(),
    ): GymAttemptVerdict {
        val timing = evaluateBidirectionalTiming(drill.tier, elapsedSec)
        val cleanWhatIf = whatIfAnswer.trim()
        val ruleOut = normalizeIfThenRule(ifThenDraft, drill.defaultIfThenRule)

        if (pastedSuspected) {
            return GymAttemptVerdict(
                category = GymAttemptCategory.BLUFF_OR_RUSH,
                timingVerdict = timing,
                bonusBankMin = 0,
                headline = "拦截疑似粘贴：思维训练禁止复制外部答案",
                detailFeedback = "请用你自己的大白话写出「改变条件后会怎样」，哪怕只有 10 个字。",
                scaffoldHint = drill.scaffoldStepAHint,
                scaffoldChoices = drill.scaffoldStepBChoices,
                scaffoldCorrectIndex = drill.scaffoldStepBCorrectIndex,
                needsFreshVariant = false,
                extractedIfThenRule = ruleOut,
                nextTier = resolveNextTier(drill.tier, recentIndependentResults + false),
            )
        }

        if (timing == BidirectionalTimerVerdict.TOO_FAST_SUSPECT_SHALLOW) {
            return GymAttemptVerdict(
                category = GymAttemptCategory.BLUFF_OR_RUSH,
                timingVerdict = timing,
                bonusBankMin = 0,
                headline = "抢答拦截（仅耗时 ${elapsedSec}s < 下限 ${drill.tier.minSec}s）",
                detailFeedback = "${drill.tier.label}要求沉下来推满两层再交卷，请重读「${drill.step1FactPrompt}」后作答。",
                scaffoldHint = drill.scaffoldStepAHint,
                scaffoldChoices = drill.scaffoldStepBChoices,
                scaffoldCorrectIndex = drill.scaffoldStepBCorrectIndex,
                needsFreshVariant = false,
                extractedIfThenRule = ruleOut,
                nextTier = resolveNextTier(drill.tier, recentIndependentResults),
            )
        }

        if (chosenStep2Index !in drill.step2Choices.indices) {
            return GymAttemptVerdict(
                category = GymAttemptCategory.BLUFF_OR_RUSH,
                timingVerdict = timing,
                bonusBankMin = 0,
                headline = "先点选第 1 拍的核心判断",
                detailFeedback = "不用一次想完整段材料，先点一个你觉得最关键的选项，再进入第 2 拍写 1 句反推。",
                scaffoldHint = drill.scaffoldStepAHint,
                scaffoldChoices = drill.scaffoldStepBChoices,
                scaffoldCorrectIndex = drill.scaffoldStepBCorrectIndex,
                needsFreshVariant = false,
                extractedIfThenRule = ruleOut,
                nextTier = drill.tier,
            )
        }

        if (cleanWhatIf.length < 6 || VAGUE_DRAFT_RE.matches(cleanWhatIf)) {
            return GymAttemptVerdict(
                category = GymAttemptCategory.BLUFF_OR_RUSH,
                timingVerdict = timing,
                bonusBankMin = 0,
                headline = "第 2 拍反推还差 1 句具体变化（至少 6 字）",
                detailFeedback = "试着照这个格式写 1 句：如果「${drill.step3WhatIfPrompt.take(26)}」，那么具体会变成什么结果。",
                scaffoldHint = drill.scaffoldStepAHint,
                scaffoldChoices = drill.scaffoldStepBChoices,
                scaffoldCorrectIndex = drill.scaffoldStepBCorrectIndex,
                needsFreshVariant = false,
                extractedIfThenRule = ruleOut,
                nextTier = resolveNextTier(drill.tier, recentIndependentResults),
            )
        }

        val antiDup = AntiFluffValidator.validate(
            rawInput = cleanWhatIf,
            recentSubmissions = recentSubmissions,
            minChars = 6,
            requireConcreteFact = false,
        )
        if (!antiDup.passed && antiDup.reason.contains("雷同")) {
            return GymAttemptVerdict(
                category = GymAttemptCategory.BLUFF_OR_RUSH,
                timingVerdict = timing,
                bonusBankMin = 0,
                headline = "拦截重复套话：禁止复读上一题句子",
                detailFeedback = antiDup.reason,
                scaffoldHint = drill.scaffoldStepAHint,
                scaffoldChoices = drill.scaffoldStepBChoices,
                scaffoldCorrectIndex = drill.scaffoldStepBCorrectIndex,
                needsFreshVariant = false,
                extractedIfThenRule = ruleOut,
                nextTier = drill.tier,
            )
        }

        val choiceOk = chosenStep2Index == drill.step2CorrectIndex
        val hasExpectedAnchor = drill.expectedAnchors.any { anchor ->
            anchor.isNotBlank() && cleanWhatIf.contains(anchor, ignoreCase = true)
        }
        val hasGeneralCausal = CAUSAL_ANCHOR_RE.containsMatchIn(cleanWhatIf) && cleanWhatIf.length >= 8
        val reasoningSolid = hasExpectedAnchor || (choiceOk && hasGeneralCausal)

        if (usedScaffold) {
            return GymAttemptVerdict(
                category = GymAttemptCategory.GENUINE_MISCONCEPTION,
                timingVerdict = timing,
                bonusBankMin = 0,
                headline = "脚手架推通已完成（0 存款 · 规则已存 FSRS）",
                detailFeedback = "本轮使用了提示脚手架：请看清底层拆解「${drill.standardBreakdown}」，接下来必须独立答对 1 道同阶新题才算真正通关！",
                scaffoldHint = drill.scaffoldStepAHint,
                scaffoldChoices = drill.scaffoldStepBChoices,
                scaffoldCorrectIndex = drill.scaffoldStepBCorrectIndex,
                needsFreshVariant = true,
                extractedIfThenRule = ruleOut,
                nextTier = resolveNextTier(drill.tier, recentIndependentResults),
            )
        }

        if (choiceOk && reasoningSolid && timing == BidirectionalTimerVerdict.ON_PACE) {
            val nextTier = resolveNextTier(drill.tier, recentIndependentResults + true)
            val tierMsg = if (nextTier != drill.tier) " · 连续 3 题稳过，自动升阶至 ${nextTier.label}！" else ""
            return GymAttemptVerdict(
                category = GymAttemptCategory.INDEPENDENT_PASS,
                timingVerdict = timing,
                bonusBankMin = 2,
                headline = "独立推理通关（+2m · ${timing.label}）$tierMsg",
                detailFeedback = "抓住了一阶因果与边界条件！已沉淀规则「$ruleOut」并排入 48h FSRS 回马枪。",
                scaffoldHint = "",
                scaffoldChoices = emptyList(),
                scaffoldCorrectIndex = 0,
                needsFreshVariant = false,
                extractedIfThenRule = ruleOut,
                nextTier = nextTier,
            )
        }

        val missReason = when {
            !choiceOk -> "第 2 步变量判断偏了（直觉劫持），进入脚手架带你拆通这步"
            timing == BidirectionalTimerVerdict.TIMEOUT_SLOW_RETRIEVAL -> "超时 (${elapsedSec}s > ${drill.tier.maxSec}s) 说明动作还没自动化，进脚手架压缩条件反射后重抽 1 题"
            else -> "推演缺关键边界词（建议关注：${drill.expectedAnchors.take(3).joinToString("/")}），进脚手架补齐这半步"
        }
        return GymAttemptVerdict(
            category = GymAttemptCategory.GENUINE_MISCONCEPTION,
            timingVerdict = timing,
            bonusBankMin = 0,
            headline = "真卡点分流教学（0 存款 · 不扣款）",
            detailFeedback = "$missReason。核心原理：${drill.standardBreakdown}",
            scaffoldHint = drill.scaffoldStepAHint,
            scaffoldChoices = drill.scaffoldStepBChoices,
            scaffoldCorrectIndex = drill.scaffoldStepBCorrectIndex,
            needsFreshVariant = true,
            extractedIfThenRule = ruleOut,
            nextTier = resolveNextTier(drill.tier, recentIndependentResults + false),
        )
    }

    /**
     * 24 authentic layered seed drills (`L0_SCAFFOLD`, `L1_REFLEX`, `L2_MULTIFACTOR`, `L3_ADVERSARIAL` x 6 each).
     */
    val SEED_DRILLS: List<ThinkingDrillItem> = listOf(
        // ==================== L0_SCAFFOLD (6) ====================
        ThinkingDrillItem(
            id = "tg_l0_01",
            tier = ThinkingTier.L0_SCAFFOLD,
            dimension = "1·精简压缩",
            domain = "备考·资料分析",
            shortMaterial = "材料：2025年四川省软件业务收入4200亿元，同比增长12%，占全国比重为4.2%。问题：求2024年四川省软件业务收入。",
            step1FactPrompt = "先圈出硬事实：问的是哪一年？主体是省还是全国？",
            step2Choices = listOf("2024年四川省（基期量 = 4200/(1+12%)）", "2025年全国总量", "2025年四川省增长量"),
            step2CorrectIndex = 0,
            step3WhatIfPrompt = "如果问题把「2024年」改成「2023年」，公式最先怎么变？",
            expectedAnchors = listOf("两年", "间隔", "平方", "两期", "1+r", "r1", "r2"),
            scaffoldStepAHint = "脚手架提示：已知2025求2024是往前推1年（单期基期）；求2023则是往前推2年！",
            scaffoldStepBChoices = listOf("用间隔增长率先算两年总增速再除以(1+R)", "直接用4200除以12%"),
            scaffoldStepBCorrectIndex = 0,
            defaultIfThenRule = "IF 看到资料分析问前推年份 -> THEN 先圈死时间差1年还是2年再选基期/间隔公式",
            standardBreakdown = "圈出「时间+主体+单位」三要素，就能消灭资料分析 70% 的错看坑。",
        ),
        ThinkingDrillItem(
            id = "tg_l0_02",
            tier = ThinkingTier.L0_SCAFFOLD,
            dimension = "2·预判与反推",
            domain = "现实·买菜规划",
            shortMaterial = "现状：下午5点半空手下楼买菜，没有列菜单，打算去街上看到什么买什么；平时经常来回走7趟花45分钟。",
            step1FactPrompt = "硬约束：为什么每次会来回走7趟？缺的不是腿脚，是什么？",
            step2Choices = listOf("缺少前置清单：没在出门前定死「2个菜名+对应3样食材」", "菜市场摊位太分散", "走得不够快"),
            step2CorrectIndex = 0,
            step3WhatIfPrompt = "如果出门前强制只写「番茄炒蛋+清炒菠菜」3样食材，逛街路径会怎么变？",
            expectedAnchors = listOf("直奔", "一次", "不回头", "10分钟", "减少", "目标"),
            scaffoldStepAHint = "脚手架提示：有靶子时眼睛只搜那3个摊位，拿完即走；没靶子时每步都在现场重新决策。",
            scaffoldStepBChoices = listOf("拿完3样单线收工，耗时从45m压到10m", "还是要多逛几圈找灵感"),
            scaffoldStepBCorrectIndex = 0,
            defaultIfThenRule = "IF 准备出门买菜/办事 -> THEN 出门前花30秒锁死3样具体清单再穿鞋",
            standardBreakdown = "用 30 秒前置视觉清单替代现场反复决策，直接砍掉 75% 梦游耗散。",
        ),
        ThinkingDrillItem(
            id = "tg_l0_03",
            tier = ThinkingTier.L0_SCAFFOLD,
            dimension = "4·提问补盲",
            domain = "现实·社保与应届",
            shortMaterial = "现状：2026年6月刚毕业，看到一家月薪5000元的本地数据标注岗要求签合同并立即缴职工社保。",
            step1FactPrompt = "决定能不能接这个岗的唯一硬边界是什么？",
            step2Choices = listOf("当地省考/事业编对「应届生缴纳职工社保」的红线规定", "公司离家坐地铁几站", "午休有几个小时"),
            step2CorrectIndex = 0,
            step3WhatIfPrompt = "如果省考公告写明「缴过职工社保即失去应届生资格」，这一步该怎么调整？",
            expectedAnchors = listOf("不缴", "兼职", "外包", "放弃", "延后", "核实", "考完"),
            scaffoldStepAHint = "脚手架提示：每月5000元是一次性小钱，应届生身份是一整年的考试竞争门槛。",
            scaffoldStepBChoices = listOf("先打招考办电话核死条文，或改为不缴社保的兼职回血", "先签了再说"),
            scaffoldStepBCorrectIndex = 0,
            defaultIfThenRule = "IF 遇到签合同/缴社保/报名窗口 -> THEN 先打官方电话核死不可逆资格红线再签字",
            standardBreakdown = "不可逆身份红线（应届资格/医疗转院窗）必须拿一手官方依据拍板，绝不赌「以为没事」。",
        ),
        ThinkingDrillItem(
            id = "tg_l0_04",
            tier = ThinkingTier.L0_SCAFFOLD,
            dimension = "5·特征挂树",
            domain = "备考·言语理解",
            shortMaterial = "题干：「虽然AI能秒出千字长文，然而真正卡住个人行动的从来不是攻略不够多，而是面对第一页空白时的启动摩擦。」",
            step1FactPrompt = "句中最强转折词在哪里？作者真正想强调的是转折前还是转折后？",
            step2Choices = listOf("转折词「然而…不是…而是…」之后：核心在第一页启动摩擦", "转折前：AI写文章很厉害", "攻略数量太少"),
            step2CorrectIndex = 0,
            step3WhatIfPrompt = "如果选项 D 偷换成「所以我们要多收集AI攻略」，为什么必错？",
            expectedAnchors = listOf("反了", "不是", "主旨", "转折前", "偏离", "摩擦"),
            scaffoldStepAHint = "脚手架提示：「不是A而是B」结构中，作者已明确否定A（攻略不够多）。",
            scaffoldStepBChoices = listOf("与文段「不是攻略不够多」直接矛盾，属反向干扰项", "因为太长了"),
            scaffoldStepBCorrectIndex = 0,
            defaultIfThenRule = "IF 言语见「虽然…然而…不是…而是…」 -> THEN 立刻画掉前面所有铺垫，死盯「而是」后面",
            standardBreakdown = "抓「强转折+正反并列」标志词，5 秒锁定中心句，不被铺垫例证带偏。",
        ),
        ThinkingDrillItem(
            id = "tg_l0_05",
            tier = ThinkingTier.L0_SCAFFOLD,
            dimension = "3·变更要素",
            domain = "工程·A11y排错",
            shortMaterial = "现象：用户在验收页打字时输入法突然卡死退出，日志显示每2秒无障碍服务在主线程扫窗口+读数据库。",
            step1FactPrompt = "导致输入法切窗卡死的最直接物理瓶颈是什么？",
            step2Choices = listOf("主线程被周期性 Binder IPC 和 SQLite 阻塞，抢占了 UI 响应", "手机屏幕亮度太高", "文字颜色不好看"),
            step2CorrectIndex = 0,
            step3WhatIfPrompt = "如果只把周期扫描从2秒改成1秒而不挪到后台线程，卡顿会怎么变？",
            expectedAnchors = listOf("更卡", "加倍", "更严重", "阻塞", "闪退"),
            scaffoldStepAHint = "脚手架提示：主线程只有1条跑道，越频繁往里面塞耗时任务，输入法越卡死。",
            scaffoldStepBChoices = listOf("主线程阻塞翻倍、卡死和 ANR 更严重；必须整块迁去 HandlerThread", "会变流畅"),
            scaffoldStepBCorrectIndex = 0,
            defaultIfThenRule = "IF UI输入打字或页面切窗卡顿 -> THEN 先查主线程有没有在做IPC/IO扫描，有就迁走或短路",
            standardBreakdown = "性能优化第一性：先定位阻塞在主线程还是后台线程，切勿凭感觉调频率或换皮肤。",
        ),
        ThinkingDrillItem(
            id = "tg_l0_06",
            tier = ThinkingTier.L0_SCAFFOLD,
            dimension = "6·止损起手",
            domain = "行为·早间破冰",
            shortMaterial = "现状：早上刚醒脑子发懵，手机里有12个长期大目标和3篇长方法论，坐桌前15分钟一个字没动。",
            step1FactPrompt = "此刻脑子不动的原因是目标太小还是信息过载？",
            step2Choices = listOf("无边界大目标榨干了工作记忆，需要立刻切到「1页+10分钟」单点物理动作", "还需要再搜2篇晨间高效秘籍", "硬坐着等状态自己变好"),
            step2CorrectIndex = 0,
            step3WhatIfPrompt = "如果把目标压缩成「只翻开资料书 P14 做第 1-3 题并拍草稿」，启动阻力会怎么偏？",
            expectedAnchors = listOf("变小", "降低", "能动", "开始", "门槛", "反馈"),
            scaffoldStepAHint = "脚手架提示：工作记忆极窄时，大脑只认「手边具体的第几页第几题」。",
            scaffoldStepBChoices = listOf("阻力骤降，做完3题拿回反馈后大脑自己就热起来了", "还是完全不动"),
            scaffoldStepBCorrectIndex = 0,
            defaultIfThenRule = "IF 坐桌前发呆超2分钟 -> THEN 停掉所有宏大计划，直接锁定手边具体的页码+3道题",
            standardBreakdown = "不是想清楚了才动手，而是先靠 1 个极具体微动作拿回第一拍反馈拉活前额叶。",
        ),

        // ==================== L1_REFLEX (6, maxSec=25s) ====================
        ThinkingDrillItem(
            id = "tg_l1_01",
            tier = ThinkingTier.L1_REFLEX,
            dimension = "5·特征路由",
            domain = "备考·图形推理",
            shortMaterial = "图形特征：题干4个图形全是汉字/封闭区间明显，且出现「日」「田」「中」典型变形。",
            step1FactPrompt = "25秒内触发哪条第一优先规律？",
            step2Choices = listOf("优先数笔画/奇点数（一笔画特征图）再查面数量", "先数所有图形的面积", "先猜对称轴角度"),
            step2CorrectIndex = 0,
            step3WhatIfPrompt = "若每个图都明显是单一线条相交出头、出现「☆」或「日」变形，第一步算什么？",
            expectedAnchors = listOf("奇点", "一笔画", "笔画", "0", "2"),
            scaffoldStepAHint = "脚手架提示：「日/田/星/出头端点」是图推公认的一笔画/多笔画强信号。",
            scaffoldStepBChoices = listOf("数奇点数（0或2即一笔画）", "数汉字偏旁部首"),
            scaffoldStepBCorrectIndex = 0,
            defaultIfThenRule = "IF 图推见日/田/星/出头交点 -> THEN 3秒内先数奇点判笔画数",
            standardBreakdown = "L1 反射速度决定考场下限：看到典型特征图必须在 3 秒内触发对应考点树。",
        ),
        ThinkingDrillItem(
            id = "tg_l1_02",
            tier = ThinkingTier.L1_REFLEX,
            dimension = "2·基期快判",
            domain = "备考·资料分析",
            shortMaterial = "已知2025年产量为 540 万吨，同比下降 10%，求 2024 年产量。",
            step1FactPrompt = "注意「下降 10%」，分母是 1+10% 还是 1-10%？",
            step2Choices = listOf("540 / (1 - 10%) = 600 万吨", "540 / (1 + 10%)", "540 * 0.9"),
            step2CorrectIndex = 0,
            step3WhatIfPrompt = "如果选项里同时放了 491 和 600，分别错选在哪个坑？",
            expectedAnchors = listOf("加号", "1+10%", "增长", "符号", "反了", "现期"),
            scaffoldStepAHint = "脚手架提示：下降意味着去年（基期）比今年（540）更大！答案必须大于 540。",
            scaffoldStepBChoices = listOf("去年一定>540，所以只能除以0.9得600；491是错把下降当增长除以1.1", "去年比今年小"),
            scaffoldStepBCorrectIndex = 0,
            defaultIfThenRule = "IF 资料分析见「下降r%求基期」 -> THEN 立刻在心里喊「去年更大」并写成 /(1-r)",
            standardBreakdown = "先用「去年更大还是今年更大」定性扫一眼，5 秒杜绝正负号看反。",
        ),
        ThinkingDrillItem(
            id = "tg_l1_03",
            tier = ThinkingTier.L1_REFLEX,
            dimension = "1·逻辑否定",
            domain = "备考·判断推理",
            shortMaterial = "命题：「只有完成 1 槽真题硬验收，才能解锁晚间 45 分钟放风。」已知今晚小李解锁了放风。",
            step1FactPrompt = "「只有P才Q」翻译成箭头方向是？",
            step2Choices = listOf("放风 -> 完成1槽验收（肯前必肯后：所以一定完成了验收）", "完成验收 -> 放风", "没完成也能放风"),
            step2CorrectIndex = 0,
            step3WhatIfPrompt = "若改成「小李完成了1槽验收」，能必然推出今晚放风吗？",
            expectedAnchors = listOf("不能", "不一定", "必要", "肯后", "充分"),
            scaffoldStepAHint = "脚手架提示：「只有P才Q」记口诀——后推前（Q -> P），完成验收只是必要条件。",
            scaffoldStepBChoices = listOf("不能，肯定箭头后面推不出前面（肯后推不出肯前）", "能，一定能放风"),
            scaffoldStepBCorrectIndex = 0,
            defaultIfThenRule = "IF 逻辑见「只有A才B」 -> THEN 秒写 B -> A，严禁逆推",
            standardBreakdown = "「如果就」前推后，「只有才」后推前；L1 必须做到条件反射零犹豫。",
        ),
        ThinkingDrillItem(
            id = "tg_l1_04",
            tier = ThinkingTier.L1_REFLEX,
            dimension = "4·一手信源",
            domain = "现实·就医转院",
            shortMaterial = "现状：爷爷住院第3天，亲戚口头说「医生讲先挂水看看，不用急着转院」，但没人见过主管医生书面结论或化验危急值。",
            step1FactPrompt = "这条消息属于可靠一手硬事实，还是低成本二手转述？",
            step2Choices = listOf("二手转述（高风险盲区），必须在今天拿主管医生本人明确口径+检验单", "完全可靠，不用再问", "再等一周看看"),
            step2CorrectIndex = 0,
            step3WhatIfPrompt = "如果主管医生本人说的其实是「这48小时是黄金转院窗」，二手转述漏了什么致命词？",
            expectedAnchors = listOf("窗口", "时间", "48小时", "条件", "截止", "风险"),
            scaffoldStepAHint = "脚手架提示：中间人转述天然过滤掉「最坏情况」和「截止时间窗」。",
            scaffoldStepBChoices = listOf("过滤了最关键的截止时间窗与危急指征", "漏了病房号"),
            scaffoldStepBCorrectIndex = 0,
            defaultIfThenRule = "IF 重大医疗/钱/资格事听到亲友口头安慰 -> THEN 5分钟内直接向一手当事人拿截止窗与书面单",
            standardBreakdown = "安抚话几乎零成本（Cheap Talk），只有一手单据与明确死线才是决策依据。",
        ),
        ThinkingDrillItem(
            id = "tg_l1_05",
            tier = ThinkingTier.L1_REFLEX,
            dimension = "2·战局抢点",
            domain = "游戏·MOBA节奏",
            shortMaterial = "打野 3 分钟：我方中下压线有线权，上路半血退塔，河蟹刚刷新，我方打野在附近有惩戒。",
            step1FactPrompt = "25秒内第一动作选哪一个？",
            step2Choices = listOf("叫中单靠拢先抢河蟹拿视野，逼出敌野位置再决定反蹲", "无视野直接强越满血敌塔", "退回自家石头人刷小野"),
            step2CorrectIndex = 0,
            step3WhatIfPrompt = "如果我方中单此时刚死在泉水读秒，还能硬抢这条河蟹吗？",
            expectedAnchors = listOf("不能", "撤", "放弃", "线权", "人数", "2v1", "换野"),
            scaffoldStepAHint = "脚手架提示：没有中路线权就是 1v2 送人头+送双buff。",
            scaffoldStepBChoices = listOf("不能硬抢，立刻止损去反蹲或换对侧资源", "头铁硬拼惩戒"),
            scaffoldStepBCorrectIndex = 0,
            defaultIfThenRule = "IF 河道资源刷新 -> THEN 先扫一眼中边兵线谁先能动，有线权抢资源、没线权直接换区",
            standardBreakdown = "线权 = 队友支援时间差；所有博弈先看兵线和视野，后看操作。",
        ),
        ThinkingDrillItem(
            id = "tg_l1_06",
            tier = ThinkingTier.L1_REFLEX,
            dimension = "6·防伪掌握",
            domain = "备考·复盘检验",
            shortMaterial = "刚看完一节数量关系网课，觉得老师讲得太清晰了，合上视频准备去刷下一节视频。",
            step1FactPrompt = "现在处于「真掌握」还是「被动听懂幻觉」？",
            step2Choices = listOf("被动听懂幻觉：必须立刻遮住解析重做刚才那道母题+写1句触发条件", "已经完全会了", "再开2倍速看下一节"),
            step2CorrectIndex = 0,
            step3WhatIfPrompt = "如果遮住解析立刻卡住做不出来，下一拍最优动作是什么？",
            expectedAnchors = listOf("补", "拆", "哪一步", "卡点", "规则", "重算", "写"),
            scaffoldStepAHint = "脚手架提示：卡在具体哪一行算式，哪里就是考场真正丢分点。",
            scaffoldStepBChoices = listOf("定位卡住的那一行，写成「看到什么词用什么式」然后重做一遍", "继续往下看新视频"),
            scaffoldStepBCorrectIndex = 0,
            defaultIfThenRule = "IF 听完课觉得全懂 -> THEN 立刻遮答案独立重做1道原题，卡住处就是今日唯一错因",
            standardBreakdown = "听懂是识别，做对是提取；没经历「遮答案卡住→打通」的过程等于零学习。",
        ),

        // ==================== L2_MULTIFACTOR (6, 10s-120s) ====================
        ThinkingDrillItem(
            id = "tg_l2_01",
            tier = ThinkingTier.L2_MULTIFACTOR,
            dimension = "2·竞争假设排错",
            domain = "现实·系统故障",
            shortMaterial = "现象：晚上发现笔记本合盖关机状态但机身明显发烫；昨天也有一次忘了拔电源线。",
            step1FactPrompt = "列竞争假设：除了「刚有人偷用并提前关机」，还有哪两个常见物理原因？",
            step2Choices = listOf("合盖休眠卡死/后台唤醒空转、或刚拔快充余热；应先查电源适配器温度与系统事件日志", "一定是有人偷用，立刻去质问家人", "笔记本自己坏了直接送修"),
            step2CorrectIndex = 0,
            step3WhatIfPrompt = "变更一个观测变量：摸电源适配器冰凉，但事件日志显示10分钟前有用户登录，结论怎么收敛？",
            expectedAnchors = listOf("偷用", "登录", "人工", "排除了", "余热", "休眠"),
            scaffoldStepAHint = "脚手架提示：事件日志是硬证据，适配器冰凉排除了长时间满载刚拔插头。",
            scaffoldStepBChoices = listOf("基本排除休眠与电源余热，收敛到有人操作过（且不能打草惊蛇直接吵）", "依然无法判断"),
            scaffoldStepBCorrectIndex = 0,
            defaultIfThenRule = "IF 面对异常现象下结论前 -> THEN 先列3个竞争假设并找1个零成本硬信号证伪其中2个",
            standardBreakdown = "L2 核心能力：不被第一直觉单一解释绑架，学会用最小成本区分信号做排除法。",
        ),
        ThinkingDrillItem(
            id = "tg_l2_02",
            tier = ThinkingTier.L2_MULTIFACTOR,
            dimension = "3·变更要素对比",
            domain = "备考·增长率比较",
            shortMaterial = "两期比重公式为 (A/B) × (a-b)/(1+a)。题目只问「2025年某省占比比去年上升还是下降」，给出 a=8.3%，b=8.1%。",
            step1FactPrompt = "要判断升降方向，需要硬算整个分数还是只看一个差值？",
            step2Choices = listOf("只需比较部分增速 a 与整体增速 b：a(8.3%) > b(8.1%) 故一定上升", "必须把4位有效数字全部除出来", "看基期现期绝对差谁大"),
            step2CorrectIndex = 0,
            step3WhatIfPrompt = "变更要素：若问题同时问「上升了多少个百分点」，且已知当前 A/B = 20%，差值上限受哪个因子压住？",
            expectedAnchors = listOf("0.2", "小于", "a-b", "20%", "比重", "乘积", "0.04"),
            scaffoldStepAHint = "脚手架提示：|a-b| = 0.2个百分点，还要再乘以小于1的 A/B (20%)！",
            scaffoldStepBChoices = listOf("结果必然远小于 |a-b|=0.2%，约 0.04 个百分点，可直接秒杀大于0.2%的干扰项", "结果大于0.2%"),
            scaffoldStepBCorrectIndex = 0,
            defaultIfThenRule = "IF 两期比重求上升几个百分点 -> THEN 先算|a-b|当绝对天花板，优先秒选小于A/B×|a-b|的选项",
            standardBreakdown = "拆清「判断方向（看 a-b 正负）」和「定量放缩（乘 A/B/(1+a)）」两个独立层级，避开 90% 精算浪费。",
        ),
        ThinkingDrillItem(
            id = "tg_l2_03",
            tier = ThinkingTier.L2_MULTIFACTOR,
            dimension = "4·破隐含前提",
            domain = "备考·削弱论证",
            shortMaterial = "论点：「某款线上封闭自律营宣传学员上岸率达45%，因此花2万元报名就能解决我专注力差的问题。」",
            step1FactPrompt = "揪出这个论证最脆弱的隐含前提（幸存者偏差与混杂变量）？",
            step2Choices = listOf("能主动花2万且坚持打卡的学员本身基础自驱力高，且未统计退费/中途掉队分母", "2万元价格太贵了", "线上无法见面"),
            step2CorrectIndex = 0,
            step3WhatIfPrompt = "如果针对你自己「无手机时仍会呆看书页空转」这一事实，封闭营能解决哪一半、解决不了哪一半？",
            expectedAnchors = listOf("手机", "物理", "呆看", "理解", "治不了", "输入", "思考"),
            scaffoldStepAHint = "脚手架提示：封闭营只物理隔离了手机诱惑，并不自动给你装上「思考回路」。",
            scaffoldStepBChoices = listOf("能挡玩手机，但治不了看着题脑子空转；须先用14天低成本真题压测验证", "进了营就会自动学会思考"),
            scaffoldStepBCorrectIndex = 0,
            defaultIfThenRule = "IF 看到高成功率宣传想花钱买外部方案 -> THEN 先查分母是否含掉队者 + 检查它治不治我的真实卡点",
            standardBreakdown = "把「外部物理隔离」和「内部加工能力」拆开归因，才能避免花冤枉钱买心理安慰。",
        ),
        ThinkingDrillItem(
            id = "tg_l2_04",
            tier = ThinkingTier.L2_MULTIFACTOR,
            dimension = "2·非对称盈亏",
            domain = "游戏·摸金撤离",
            shortMaterial = "东楼走廊：身上背包已有20万高价值红物，撤离倒计时剩2分40秒；楼上响起两队交火和打药声，你独狼且甲只剩半管。",
            step1FactPrompt = "决定「上楼劝架 vs 封烟撤离」的核心数学模型是什么？",
            step2Choices = listOf("非对称盈亏比：身上收益已近封顶、未知第三方与残甲导致败率暴增，必须转撤离", "听到打药必残血，冲上去肯定全收", "原地蹲到最后一秒再说"),
            step2CorrectIndex = 0,
            step3WhatIfPrompt = "变更要素：如果你身上只有2万白板垃圾、满状态满弹且刚开局12分钟，决策又怎么变？",
            expectedAnchors = listOf("博", "上楼", "亏", "收益", "成本", "低", "可打"),
            scaffoldStepAHint = "脚手架提示：光脚时输了亏损接近0，赢了上限20万，此时赔率才倒向主动抓战机！",
            scaffoldStepBChoices = listOf("光脚成本极低而收益上限极高，可卡楼梯视野/听声摸近打劝架", "无论何时都不应该接架"),
            scaffoldStepBCorrectIndex = 0,
            defaultIfThenRule = "IF 决策前先看手里已有确定性收益 -> THEN 已拿大头时守盈亏比收口，光脚试错时才去抓高赔率",
            standardBreakdown = "同样一个动作（上楼），随着手里筹码和剩余时间不同，最优解会完全反转。",
        ),
        ThinkingDrillItem(
            id = "tg_l2_05",
            tier = ThinkingTier.L2_MULTIFACTOR,
            dimension = "1·变量冲突提取",
            domain = "调度·精力分配",
            shortMaterial = "现状：今晚只剩80分钟清醒，待办有「改1页简历明天截稿」「做40分钟行测套卷」「清理45条软件杂念」。",
            step1FactPrompt = "剥离情绪，哪两项满足「不可逆外部死线」或「单轨闭环」？",
            step2Choices = listOf("改1页简历(外部死线不可逆) + 25m行测单科+10m错因闭环，杂念砍到明天", "三件事各花25分钟全部开个头", "花80分钟把45条杂念整理成漂亮表格"),
            step2CorrectIndex = 0,
            step3WhatIfPrompt = "为什么「三件事各做25分钟都没收尾」的实际产出常常低于「做完2件事」？",
            expectedAnchors = listOf("切换", "损耗", "烂尾", "没交付", "半成品", "死线"),
            scaffoldStepAHint = "脚手架提示：简历没改完投不出去=0产出；多线切换还会吃掉约30%工作记忆。",
            scaffoldStepBChoices = listOf("半成品在外部死线前价值=0，且频繁切换损耗掉本就窄的工作记忆", "因为做得不够快"),
            scaffoldStepBCorrectIndex = 0,
            defaultIfThenRule = "IF 剩余时间<90分钟且多事并发 -> THEN 先保外部不可逆死线 + 1个完整闭环，其余直接砍到明天",
            standardBreakdown = "用「死线不可逆性 × 完整交付闭环」排序，坚决拒绝全部开一半烂尾。",
        ),
        ThinkingDrillItem(
            id = "tg_l2_06",
            tier = ThinkingTier.L2_MULTIFACTOR,
            dimension = "5·冲突边界仲裁",
            domain = "行为·刚柔调度",
            shortMaterial = "矛盾：系统需要硬防逃避（否则一松就玩4小时），但太硬又会让规避型大脑直接麻木死皮躺平。",
            step1FactPrompt = "怎么划分「绝对不可退让的脊柱」与「可以退让的关节」？",
            step2Choices = listOf("只缩「任务量/换同正事轨道(日限2次)」，绝不降「过真思考反考与断黑名单」的真", "干脆取消所有锁机靠自觉", "每次卡住都无限跳过"),
            step2CorrectIndex = 0,
            step3WhatIfPrompt = "如果允许无限次「横向换正事轨」，系统过一周会出现什么二阶漏洞？",
            expectedAnchors = listOf("躲", "逃避", "主科", "偏科", "刷杂事", "难"),
            scaffoldStepAHint = "脚手架提示：人会一直把“买菜/整理”当正事盾牌，永远不去碰最难的行测/投简历。",
            scaffoldStepBChoices = listOf("用低难度杂事合法逃避主科硬骨头，必须限次+连躲2天请参谋长重拆", "会自然把主科也做了"),
            scaffoldStepBCorrectIndex = 0,
            defaultIfThenRule = "IF 卡在主线硬骨头想逃 -> THEN 优先缩量做半块不降真，换轨日限2次且连躲2天必重拆",
            standardBreakdown = "系统的最高智慧不是「要么死磕要么摆烂」，而是把泄压口精准限制在「降量不降真、正事池内受控换轨」。",
        ),

        // ==================== L3_ADVERSARIAL (6, 15s-240s) ====================
        ThinkingDrillItem(
            id = "tg_l3_01",
            tier = ThinkingTier.L3_ADVERSARIAL,
            dimension = "2·反制与二阶博弈",
            domain = "系统·防作弊设计",
            shortMaterial = "博弈：以前设计了「10m后交1句总结就能拿4m放风」。结果测试发现大脑只花15秒找AI抄一句带数字的话贴进去就过关。",
            step1FactPrompt = "用激励相容视角看：为什么单轮总结锁必被绕过？",
            step2Choices = listOf("因为抄写/编造的成本远低于真做10m，必须用「禁粘贴+手写暗号+当场改条件追问」把作弊成本抬到高于真做", "把字数要求从10字改成500字", "每天骂用户两句"),
            step2CorrectIndex = 0,
            step3WhatIfPrompt = "变更系统机制：如果改成禁粘贴+现场追问「把刚才那道题增长率变负数怎么算」，为什么大脑反而愿意老实做题？",
            expectedAnchors = listOf("成本", "高", "现场", "猜不", "算", "不如", "绕不过"),
            scaffoldStepAHint = "脚手架提示：现编一个合乎因果的新变式答案+手写草稿暗号，比花10分钟老实看题更累！",
            scaffoldStepBChoices = listOf("当绕过成本 > 真做成本时，规避型大脑就会顺从最小阻力老实推进", "因为提示语更吓人"),
            scaffoldStepBCorrectIndex = 0,
            defaultIfThenRule = "IF 规则总被自己钻空子 -> THEN 别靠道德谴责，改机制让「钻空子比真干更麻烦」",
            standardBreakdown = "L3 机制设计第一性：人不跟原则对抗，人只顺着最小阻力路径流淌——把正确路径磨光滑，把作弊路径焊死。",
        ),
        ThinkingDrillItem(
            id = "tg_l3_02",
            tier = ThinkingTier.L3_ADVERSARIAL,
            dimension = "4·重构伪问题",
            domain = "现实·工具与成长",
            shortMaterial = "现实复盘：过去3周写了55份工具工程单、把手机App改到V22，但12-11黑匣子显示 studyMin=6m、aiMin=202m。",
            step1FactPrompt = "用反事实剃刀提问：我们是不是一直在解一个伪问题？",
            step2Choices = listOf("真问题是「把造工具/聊AI当成了真做题的替代刺激」，下一步必须停工14天只跑真题数据", "因为App还差第101个炫酷动画", "因为需要换个新模型再聊5小时"),
            step2CorrectIndex = 0,
            step3WhatIfPrompt = "反事实检验：假设明天白送你一套零Bug完美系统，如果不把「AI空聊20m」卡断并坐下来做真题，studyMin会涨吗？",
            expectedAnchors = listOf("不会", "不变", "逃逸", "202", "流向", "替换"),
            scaffoldStepAHint = "脚手架提示：娱乐锁住后，水流只是从短视频改道冲进了「跟AI聊方案」。",
            scaffoldStepBChoices = listOf("不会涨，水流机制会把时间继续灌进AI空聊里，必须连AI空聊也设20m落地阀门", "会自动涨到300分钟"),
            scaffoldStepBCorrectIndex = 0,
            defaultIfThenRule = "IF 连续几天正事分钟数极低而AI/工具分钟数极高 -> THEN 立刻警惕「伪努力替代」，强行切回10m物理真题",
            standardBreakdown = "最高阶元认知：识别「高智力感伪努力」对「枯燥真推进」的隐蔽替代。",
        ),
        ThinkingDrillItem(
            id = "tg_l3_03",
            tier = ThinkingTier.L3_ADVERSARIAL,
            dimension = "3·反直觉嫁接",
            domain = "职业·求职破局",
            shortMaterial = "现状：23岁软工应届，在成都无大厂实习且心气不足；一方面想考公保底，另一方面怕全职备考空转1年颗粒无收。",
            step1FactPrompt = "如何把「工具开发经验」与「稳妥考公/过渡现金流」嫁接出反直觉最优解，而非纯二选一？",
            step2Choices = listOf("先以14天硬真题斜率测试验真是否真能学进去；同时把全栈/自动化项目压成1页实证作品集留作技术岗与事业编双保险", "立刻交2万封闭营赌一把", "继续在家不做题也不投简历"),
            step2CorrectIndex = 0,
            step3WhatIfPrompt = "如果14天无手机/硬验收真题测试结果是「提分斜率稳定且每日能干满90m」，下一步怎么锁死？如果完全干不动呢？",
            expectedAnchors = listOf("止损", "转", "路径", "B", "工作", "物理", "斜率"),
            scaffoldStepAHint = "脚手架提示：用14天小成本实验买真实个人基准率，胜过空想半年。",
            scaffoldStepBChoices = listOf("达标就全力锁死春考+设考后止损日；若14天仍干不动则果断切过渡工作买回作息与活人接触", "不管结果如何继续拖着"),
            scaffoldStepBCorrectIndex = 0,
            defaultIfThenRule = "IF 面对重大人生路径二选一纠结 -> THEN 先设计7-14天低成本真实压测拿个人基准率再拍板",
            standardBreakdown = "用最小采数实验把「虚幻焦虑」变成「客观实证分岔口」。",
        ),
        ThinkingDrillItem(
            id = "tg_l3_04",
            tier = ThinkingTier.L3_ADVERSARIAL,
            dimension = "1·升维划界",
            domain = "调度·规则边界",
            shortMaterial = "规律：『遇到任何阻力都先缩小动作到10分钟，就能启动。』",
            step1FactPrompt = "这条规律在什么边界之外会彻底失效甚至起反作用？",
            step2Choices = listOf("当缺关键外部信息/工具权限，或已连续3天零推进时——此时缩小动作只是原地打转，必须外部介入查情报或换环境", "任何情况下都永远有效", "只有在周三失效"),
            step2CorrectIndex = 0,
            step3WhatIfPrompt = "举1个反例：比如办社保截止只剩2天却连官网要求什么材料都不知道，光把动作缩成「看5分钟旧笔记」为什么必爆雷？",
            expectedAnchors = listOf("截止", "死线", "一手", "官方", "电话", "外部", "信息"),
            scaffoldStepAHint = "脚手架提示：卡点在「外部未知规则+硬死线」，不在「任务太大」。",
            scaffoldStepBChoices = listOf("因为缩量改变不了外部信息黑盒与倒计时死线，必须先花2分钟打官方电话拿硬参数", "看旧笔记也能通过"),
            scaffoldStepBCorrectIndex = 0,
            defaultIfThenRule = "IF 缩小动作后依然连卡2次 -> THEN 跳出「缩量思维」，检查是不是缺一手情报或外部物理支撑",
            standardBreakdown = "任何思维模型都有生效边界；能说出一条规律在什么条件下失效，才算真正掌握了它。",
        ),
        ThinkingDrillItem(
            id = "tg_l3_05",
            tier = ThinkingTier.L3_ADVERSARIAL,
            dimension = "6·元认知偏差校准",
            domain = "复盘·过度自信纠偏",
            shortMaterial = "复盘：过去写决策账本时总假设「只要把锁加严，人就会主动去刷题」，但真实发生的是「改用合法灰区/聊天逃避」。",
            step1FactPrompt = "复盘当时推理在哪个底层假设上被情绪与习惯劫持了？",
            step2Choices = listOf("把「封堵负向出口」误当成了「自动生成正向抓手」——没给具体第一眼能干的小靶子，再严的锁也只会让人盯着天花板发呆", "当时锁还不够花哨", "手机屏幕太小"),
            step2CorrectIndex = 0,
            step3WhatIfPrompt = "基于这次偏差校准，系统每次锁住娱乐后，屏幕正中间必须立刻递给大脑的「唯一抓手」是什么？",
            expectedAnchors = listOf("停点", "具体", "二选一", "1步", "短材料", "页码"),
            scaffoldStepAHint = "脚手架提示：回忆「通常能做，独处时容易断」——缺少同屏明确一步与原停点。",
            scaffoldStepBChoices = listOf("直接贴出「上次原停点+2句短材料+1步二选一」，免去大脑从零找事的耗散", "放一句加油名言"),
            scaffoldStepBCorrectIndex = 0,
            defaultIfThenRule = "IF 设计任何约束机制 -> THEN 必须成对配齐「堵逃跑旁路 + 同屏递1步低阻力正路」",
            standardBreakdown = "堵路不给低阻出口 = 逼出死皮瘫痪；只有「旁路死堵 + 正路滑梯」双管齐下才能跑通。",
        ),
        ThinkingDrillItem(
            id = "tg_l3_06",
            tier = ThinkingTier.L3_ADVERSARIAL,
            dimension = "5·模型仲裁",
            domain = "实战·综合决策",
            shortMaterial = "冲突：今天电量只有2分（低电态），但有一项72h现实死线明天下午到期，同时主科已连续躲避2天。",
            step1FactPrompt = "当「低电保护」「72h不可逆死线」「主科防躲避」三个模型同时冲突时，谁优先？",
            step2Choices = listOf("72h不可逆现实死线第一（花5m先打确认电话保底线） -> 1局L0思维课+10m极小主科动作保地板 -> 剩余请参谋长重拆", "低电直接全天躺平不管明天死线", "硬逼自己做2小时高难行测套卷"),
            step2CorrectIndex = 0,
            step3WhatIfPrompt = "为什么这里绝对不能选「硬逼做2小时套卷」也不能选「全天躺平」？写出损失对比。",
            expectedAnchors = listOf("爆雷", "破窗", "不可逆", "崩溃", "地板", "5分钟"),
            scaffoldStepAHint = "脚手架提示：躺平会让明天死线不可逆爆雷；硬逼2小时会让低电大脑彻底坍塌。",
            scaffoldStepBChoices = listOf("先花5m拆掉不可逆炸弹，再用最小10m动作守住不断链地板，兼顾零爆雷与防崩溃", "随便选哪个都一样"),
            scaffoldStepBCorrectIndex = 0,
            defaultIfThenRule = "IF 多目标冲突且低电 -> THEN 不可逆外部死线永远第一，其次极小动作保不断链，其余全部重排",
            standardBreakdown = "最高阶元架构能力：在多约束冲突中按「不可逆损失大小」仲裁优先级，而非一刀切。",
        ),
        // ==================== V24 S1-S6 个人认知OS专项实战训练 (6) ====================
        ThinkingDrillItem(
            id = "tg_v24_s1",
            tier = ThinkingTier.L0_SCAFFOLD,
            dimension = "S1·基准率与反事实",
            domain = "认知OS·备考决策",
            shortMaterial = "情境：晚上 22:40 打开浏览器想「再搜一套更好的网课」，心里想的是「万一那套课能让我快速提分呢」。",
            step1FactPrompt = "先查大样本基准率：搜新资料而不做手里现有第14页5道题，真实提分率是多少？",
            step2Choices = listOf("基准率接近0%：这是逃避动手摩擦的「收集癖替代动作」，砍掉找新课动作直接做P14第1题", "再搜3小时对比完再说", "明天再开始"),
            step2CorrectIndex = 0,
            step3WhatIfPrompt = "反事实剃刀：如果把今晚的浏览器关闭，只做完手头现成资料的3道题，明天早上的确定性收益有什么不同？",
            expectedAnchors = listOf("错题", "掌握", "推进", "动手", "3题", "做完", "不焦虑"),
            scaffoldStepAHint = "脚手架提示：找资料感觉像在努力，但真正长进大脑的只有你亲手算完的那3道题。",
            scaffoldStepBChoices = listOf("手里至少多出3道真做完的题和具体错因，不再靠囤资料缓解焦虑", "会错过全网最好网课"),
            scaffoldStepBCorrectIndex = 0,
            defaultIfThenRule = "IF 夜间想打开浏览器搜「更好的方法/课程」 -> THEN 直接用基准率否决囤货，只做手头第1页3题",
            standardBreakdown = "S1 基准率与反事实：用真实产出概率拍死「搜集等于学会」的幻觉。",
        ),
        ThinkingDrillItem(
            id = "tg_v24_s2",
            tier = ThinkingTier.L1_REFLEX,
            dimension = "S2·高成本信号识别",
            domain = "认知OS·自我欺骗审计",
            shortMaterial = "情境：今天发誓「今晚一定早睡」，但到了 23:25 还在找各种合理理由（点个小工具/再看一条科普/找Gemini再优化一遍计划）。",
            step1FactPrompt = "用高成本信号原则区分：什么是廉价表态（Cheap Talk），什么是不可逆行动信号？",
            step2Choices = listOf("「发誓早睡」是零成本空话；把手机放在卧室门外充电+锁上23:30铁律才是唯一可信的高成本信号", "心里再默念三遍早睡", "把锁屏时间推迟到1点"),
            step2CorrectIndex = 0,
            step3WhatIfPrompt = "如果今晚允许自己「再刷2道题换5分钟浏览器」，为什么到23:50时大概率还会继续点下去？",
            expectedAnchors = listOf("循环", "停不", "惯性", "熬夜", "成本", "继续"),
            scaffoldStepAHint = "脚手架提示：只要口子没在物理时间点封死，大脑就会把「5分钟」无线续命成「凌晨2点」。",
            scaffoldStepBChoices = listOf("因为低成本绕过通道存在时，深夜疲惫大脑会无限重复「再来5分钟」直到凌晨", "5分钟后就会自觉睡觉"),
            scaffoldStepBCorrectIndex = 0,
            defaultIfThenRule = "IF 已过22:30却在给自己批「最后5分钟」 -> THEN 识破廉价借口，执行物理断网离手",
            standardBreakdown = "S2 高成本信号：不听自己此刻感觉，只认不可逆物理阻断动作。",
        ),
        ThinkingDrillItem(
            id = "tg_v24_s3",
            tier = ThinkingTier.L0_SCAFFOLD,
            dimension = "S3·最小采数实验",
            domain = "认知OS·现实情报",
            shortMaterial = "情境：家人医院转院或社保缴费卡在政策不明，你坐在桌前脑补了半小时各种糟糕后果，就是不敢打12333或医院电话。",
            step1FactPrompt = "面对未知规则与情绪内耗，最省力的 5 分钟最小采数实验是什么？",
            step2Choices = listOf("花2分钟写下3个硬问题直接拨打官方/科室电话，拿到「需要什么单据+截止几点」的一手录音或笔记", "继续脑补半小时等明天问朋友", "去小红书翻3小时评论区猜答案"),
            step2CorrectIndex = 0,
            step3WhatIfPrompt = "如果打通电话后发现自己想错了其中一半前提，为什么这通3分钟电话反而省掉了后面3小时焦虑？",
            expectedAnchors = listOf("真实", "一手", "前提", "省", "焦虑", "确定"),
            scaffoldStepAHint = "脚手架提示：用3分钟一手事实摧毁100%虚幻内耗。",
            scaffoldStepBChoices = listOf("因为一手信息直接清零了猜疑链，剩下的只有明确下一步动作清单", "打电话纯属浪费时间"),
            scaffoldStepBCorrectIndex = 0,
            defaultIfThenRule = "IF 现实事务在脑中反复内耗超过10分钟 -> THEN 停止脑补，立刻设计1个5分钟直接采数动作（电话/官网）",
            standardBreakdown = "S3 最小采数实验：用极小行动换一手事实，永远比坐在原地空想成本更低。",
        ),
        ThinkingDrillItem(
            id = "tg_v24_s4",
            tier = ThinkingTier.L1_REFLEX,
            dimension = "S4·第一性硬事实拆解",
            domain = "认知OS·抗混沌",
            shortMaterial = "情境：看着手机上满屏「积木、四层规划、AI参谋、严锁」按钮，大脑瞬间发木：『功能好多好乱，我还是不知道先干嘛』。 ",
            step1FactPrompt = "剥离所有名词干扰，此刻桌上唯一客观存在的 2 个物理事实是什么？",
            step2Choices = listOf("① 当前停点手头材料（具体到哪页/哪事）；② 接下来只需开启 10 分钟倒计时完成这1小步", "把20个设置全研究一遍再开始", "先给界面再改3个配色"),
            step2CorrectIndex = 0,
            step3WhatIfPrompt = "当你陷入「觉得系统太复杂想逃避」时，如何只用一句话把自己拉回第一性动作？",
            expectedAnchors = listOf("不管", "10分钟", "先做", "这一", "页", "小步"),
            scaffoldStepAHint = "脚手架提示：所有复杂弹窗都只是护栏，护栏不是你的工作内容。",
            scaffoldStepBChoices = listOf("先不管其它按钮，只看「此刻停点」+ 点中间圆形开转10分钟", "继续看完整说明书再动手"),
            scaffoldStepBCorrectIndex = 0,
            defaultIfThenRule = "IF 面对满屏功能大脑过载发木 -> THEN 只看「上次停点」+ 点最大号开始钮先干10分钟",
            standardBreakdown = "S4 第一性硬事实：工具再多，唯一产生价值的是你把停点往前推1页的那10分钟。",
        ),
        ThinkingDrillItem(
            id = "tg_v24_s5",
            tier = ThinkingTier.L2_MULTIFACTOR,
            dimension = "S5·72h逆向排雷",
            domain = "认知OS·事务闭环",
            shortMaterial = "情境：准备明天上午去政务大厅办件事，今晚睡前随口想「明天去了问工作人员就行」，没核对身份证/原件/预约号。",
            step1FactPrompt = "做一次 72h 逆向预演（Pre-mortem）：明天上午 10:30 最可能因为哪 1 个低级漏项白跑一趟？",
            step2Choices = listOf("缺核心原件/未提前线上预约/非窗口受理日——今晚睡前花2分钟核对官方清单并装进包里放在门口", "明天早起5分钟即可", "到了现场再现场借"),
            step2CorrectIndex = 0,
            step3WhatIfPrompt = "为什么办完事绝对不能满足于「对方说差不多办好了」，而必须在离开前留存回执/单号/经办人姓氏？",
            expectedAnchors = listOf("凭证", "回执", "一手", "推诿", "追溯", "证据"),
            scaffoldStepAHint = "脚手架提示：口头「差不多」没有法律和系统状态保障，漏件往往在3天后才暴露。",
            scaffoldStepBChoices = listOf("留下正式回执或官方系统状态截图，才能把「以为办好了」变成100%不可逆闭环", "口头答应就算完成了"),
            scaffoldStepBCorrectIndex = 0,
            defaultIfThenRule = "IF 涉及外出办事/医疗/报名/缴费 -> THEN 出门前查清单装件，离开前必拿回执/系统状态截屏",
            standardBreakdown = "S5 72h 逆向排雷：出门前 2 分钟防白跑，现场 1 张凭证防三天后返工。",
        ),
        ThinkingDrillItem(
            id = "tg_v24_s6",
            tier = ThinkingTier.L2_MULTIFACTOR,
            dimension = "S6·沉没成本清零",
            domain = "认知OS·熬夜止损",
            shortMaterial = "情境：今晚原本想只玩 15 分钟就睡，但不知不觉通过各种小工具刷到了凌晨 0:45。大脑产生想法：『今晚已经毁了，干脆再玩到 2 点吧』。",
            step1FactPrompt = "识破「破窗效应 + 沉没成本谬误」：0:45 这个时刻，已经过去的 1 小时还能收回来吗？接下来怎么选总损失最小？",
            step2Choices = listOf("过去的1小时已完全沉没归零；0:45立刻锁机睡觉能保住明天7:00不崩溃，继续玩到2点是双重亏损", "既然破戒了就玩爽再说", "自责半小时再睡"),
            step2CorrectIndex = 0,
            step3WhatIfPrompt = "如果此时不带任何自责地把手机锁进深夜护眠卡，10秒写好明天第1步再睡，第二天恢复概率会怎么变？",
            expectedAnchors = listOf("恢复", "高", "保住", "明天", "不崩", "清零"),
            scaffoldStepAHint = "脚手架提示：0:45 停下来只亏今天 1 小时；1:45 停下来会连明天的精力一起赔光。",
            scaffoldStepBChoices = listOf("睡够6小时能让明天白天恢复推进能力，不会出现「连崩三天」的连锁反应", "睡5小时和睡7小时毫无区别"),
            scaffoldStepBCorrectIndex = 0,
            defaultIfThenRule = "IF 发现自己已经超时破窗 -> THEN 瞬间把过去时间清零，立刻止损进入下一合法稳态（睡觉或10m地板）",
            standardBreakdown = "S6 沉没成本清零：真正毁掉一周的从来不是那 30 分钟破窗，而是破窗后「干脆摆烂」的自暴自弃。",
        ),
    )
}
