package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * SOTA 6-Action Cognitive Thinking Graph Engine (Pure JVM, zero Android dependencies).
 *
 * Synthesizes 6 interconnected cognitive actions grounded in retrieval practice,
 * prediction error, QFT inquiry, and retrieval concept mapping:
 * - M1 精简 (Generative Distill): 10m info capture & non-verbatim synthesis
 * - M2 预判 (Prediction Error): explicit counterfactual forecast before checking
 * - M3 联想 (Cross-Context Analogy): structural mapping with past memory/mistakes
 * - M4 提问 (QFT & Elaborative Inquiry): finding the missing variable / counterexample
 * - M5 建网 (Retrieval Concept Map): linking into long-term StarNodes / knowledge graph
 * - M6 回想 (Closed-Book Retrieval): blind reconstruction & FSRS drill check
 */
data class GraphMoveMeta(
    val code: String,
    val label: String,
    val sotaMechanism: String,
    val roleTag: String,
    val shortPrompt: String,
)

data class Step1DistillVerdict(
    val accepted: Boolean,
    val reason: String,
    val cleanSummary: String,
)

data class DynamicStep2Spec(
    val moveCode: String,
    val moveLabel: String,
    val sotaTag: String,
    val prompt: String,
    val hint: String,
    val choices: List<String>,
    val referenceCardTitle: String = "",
    val referenceCardBody: String = "",
    val isRecallMasked: Boolean = false,
    val aiGenerated: Boolean = false,
)

data class GraphStep2Verdict(
    val accepted: Boolean,
    val reason: String,
    val takeawayRule: String,
    val defectCode: String = "",
    val creditEligible: Boolean = false,
    val scaffoldDowngraded: Boolean = false,
    val scaffoldPrompt: String = "",
    val scaffoldOptions: List<String> = emptyList(),
)

object ThinkingGraphFlowEngine {

    val MOVES: List<GraphMoveMeta> = listOf(
        GraphMoveMeta(
            code = "M1",
            label = "精简",
            sotaMechanism = "Generative Summarization",
            roleTag = "10m 信息收集与核心汇报",
            shortPrompt = "用自己的话压缩刚学/刚做完的 1 个核心结论 + 1 处卡点（禁纯抄写）",
        ),
        GraphMoveMeta(
            code = "M2",
            label = "预判",
            sotaMechanism = "Prediction Error",
            roleTag = "变量推演与结果押注",
            shortPrompt = "在核对答案/行动前，明确押注「如果关键条件变了，结果会怎么翻」",
        ),
        GraphMoveMeta(
            code = "M3",
            label = "联想",
            sotaMechanism = "Cross-Context Analogy",
            roleTag = "调出旧记忆做同构迁移",
            shortPrompt = "把刚才做的事和系统里过去的一条错题/经历拉起 1 条共同规律",
        ),
        GraphMoveMeta(
            code = "M4",
            label = "提问",
            sotaMechanism = "QFT & Missing-Data Inquiry",
            roleTag = "抓缺失前提与反例",
            shortPrompt = "不急着下结论，提出 1 个能推翻或验证当前判断的关键问题",
        ),
        GraphMoveMeta(
            code = "M5",
            label = "建网",
            sotaMechanism = "Retrieval Concept Mapping",
            roleTag = "挂入星图节点与因果连边",
            shortPrompt = "把它挂到对应长期主线节点上，并写 1 句下次先看什么的行动线",
        ),
        GraphMoveMeta(
            code = "M6",
            label = "回想",
            sotaMechanism = "Closed-Book Retrieval",
            roleTag = "闭卷抽背与变式复现",
            shortPrompt = "不看笔记，先把上次错因或关键公式靠脑子复现一遍再揭晓对照",
        ),
    )

    private val FILLER_ONLY_RE = Regex(
        "^(完成了|写完了|看完了|学会了|没问题|挺好的|知道了|差不多|随便|不知道|很好|学习了|打卡|ok|good|yes)[。！!.\\s]*$",
        RegexOption.IGNORE_CASE,
    )

    fun metaFor(code: String): GraphMoveMeta {
        val norm = code.trim().uppercase()
        return MOVES.firstOrNull { it.code == norm } ?: MOVES[1]
    }

    fun validateStep1Distill(rawText: String, minChars: Int = 8): Step1DistillVerdict {
        val clean = rawText.replace(Regex("\\s+"), " ").trim()
        if (clean.isEmpty()) {
            return Step1DistillVerdict(false, "可以先用口语说一句你刚才看到的事，再补一个不确定的地方。", "")
        }
        val own = listOf("我看到的是", "我猜", "还不知道").fold(clean) { text, stem -> text.replace(stem, "") }
        if (own.none { it.isLetterOrDigit() }) {
            return Step1DistillVerdict(false, "补一个你亲眼看到的细节，先不用解释原因。", "")
        }
        if (clean.length < minChars) {
            return Step1DistillVerdict(false, "再补几个字（至少 $minChars 字），点出具体主题或卡住的地方。", "")
        }
        if (FILLER_ONLY_RE.matches(clean)) {
            return Step1DistillVerdict(false, "不能只写「完成了/挺好的」这类纯口水话，写清 1 个具体结论或卡点。", "")
        }
        val words = clean.split(Regex("[\\s，,。；;]+")).filter { it.isNotBlank() }
        if (words.size >= 4 && words.distinct().size <= 1) {
            return Step1DistillVerdict(false, "检测到重复词粘贴，请用自己的话简述 1 句真实内容。", "")
        }
        val nonWs = clean.filter { !it.isWhitespace() }
        if (nonWs.length >= minChars && nonWs.toSet().size <= 3) {
            return Step1DistillVerdict(false, "检测到重复字符水字，请用自己的话简述 1 句真实内容。", "")
        }
        return Step1DistillVerdict(true, "✓ Step 1 精简汇报已锁定，正在动态生成下一步联动思考…", clean.take(180))
    }

    fun recommendNextMove(
        hasDueFsrs: Boolean,
        hasPastMemory: Boolean,
        countsToday: Map<String, Int>,
        seed: Long = 0L,
    ): String {
        val pool = buildList {
            add("M2")
            add("M4")
            add("M5")
            if (hasPastMemory) add("M3")
            if (hasDueFsrs) add("M6")
        }
        val minCnt = pool.minOf { countsToday[it] ?: 0 }
        val tied = pool.filter { (countsToday[it] ?: 0) == minCnt }
        if (hasDueFsrs && "M6" in tied) return "M6"
        val idx = (kotlin.math.abs(seed) % tied.size).toInt().coerceIn(0, tied.size - 1)
        return tied[idx]
    }

    fun buildOfflineStep2(
        targetMove: String,
        step1Text: String,
        trackTitle: String = "",
        pastMemoryTitle: String = "",
        pastMemoryBody: String = "",
        dueRecallTopic: String = "",
        dueRecallAnswer: String = "",
        starNodes: List<String> = emptyList(),
    ): DynamicStep2Spec {
        val norm = targetMove.trim().uppercase().let { if (it in listOf("M2", "M3", "M4", "M5", "M6")) it else "M2" }
        val meta = metaFor(norm)
        val anchor = step1Text.trim().take(44).ifBlank { "刚刚完成的学习内容" }
        val track = trackTitle.trim().ifBlank { "当前主线" }

        return when (norm) {
            "M2" -> DynamicStep2Spec(
                moveCode = "M2",
                moveLabel = meta.label,
                sotaTag = "Prediction Error · 预判",
                prompt = "围绕你刚总结的「$anchor」：先做 1 个明确押注，如果其中最关键的前提或分母反过来，结果会往哪边翻？",
                hint = "先选定你押注的方向，再用 1 句大白话写清原因（制造可核对的预判差）。",
                choices = listOf("结果同向放大", "结论彻底反转", "原结论不成立"),
                referenceCardTitle = "主线上下文 · $track",
                referenceCardBody = step1Text.take(120),
            )
            "M3" -> {
                val memTitle = pastMemoryTitle.trim().ifBlank { "跨情境参照：资料/逻辑常见混淆陷阱" }
                val memBody = pastMemoryBody.trim().ifBlank { "过去常出现「看到表象数字就直接套结论，忘了先对准主体和基准期」的情况。" }
                DynamicStep2Spec(
                    moveCode = "M3",
                    moveLabel = meta.label,
                    sotaTag = "Cross-Context Analogy · 联想",
                    prompt = "把你刚写的「$anchor」和左侧调出的旧记录对照：它们背后藏着哪 1 条共同的坑或底层规律？",
                    hint = "只找 1 条两件事通用的判断动作，写完直接挂入系统记忆。",
                    choices = listOf("同样易混淆主体/口径", "同样缺一手对比基准", "同一套步骤可复用"),
                    referenceCardTitle = "系统调出的旧记录 · $memTitle",
                    referenceCardBody = memBody.take(150),
                )
            }
            "M4" -> DynamicStep2Spec(
                moveCode = "M4",
                moveLabel = meta.label,
                sotaTag = "QFT Inquiry · 自主提问",
                prompt = "按 QFT 规则追问你刚做的「$anchor」：为了证明自己真不是表面看懂，你最该反问哪 1 个缺失信息或反例？",
                hint = "选一个提问切口，然后写出这 1 句你打算用来卡住自己或查证的问题。",
                choices = listOf("最缺哪组关键数据？", "哪个隐含假设会翻车？", "反过来成立的条件是什么？"),
                referenceCardTitle = "当前精简靶心",
                referenceCardBody = step1Text.take(120),
            )
            "M5" -> {
                val nodes = starNodes.filter { it.isNotBlank() }.distinct().take(3)
                    .ifEmpty { listOf("行测专项攻坚", "软工面试与项目", "现实决断与稳盘") }
                DynamicStep2Spec(
                    moveCode = "M5",
                    moveLabel = meta.label,
                    sotaTag = "Retrieval Mapping · 建网",
                    prompt = "把「$anchor」连回你的真实知识星图：它该挂在哪个节点下面？连线理由（下次先做什么）是什么？",
                    hint = "点选 1 个星图节点（也可现场新建节点名），再用 1 句话定死下次触发动作。",
                    choices = nodes,
                    referenceCardTitle = "当前关联主线",
                    referenceCardBody = "主线：$track · 写清连线理由与下次动作",
                )
            }
            else -> {
                val topic = dueRecallTopic.trim().ifBlank { "闭卷回想：刚看内容的独立复现" }
                val answer = dueRecallAnswer.trim().ifBlank {
                    "先框定对比主体与时间基准，再写出因为谁变大/变小导致什么结果，最后用极端值验算。"
                }
                DynamicStep2Spec(
                    moveCode = "M6",
                    moveLabel = meta.label,
                    sotaTag = "Closed-Book Retrieval · 闭卷回想",
                    prompt = "先别看答案！围绕「$topic」，用自己的话闭卷默写/说出核心公式、陷阱或关键步骤。",
                    hint = "写完后可点「揭晓对照」亲自核对一次，这正是对抗流利度错觉的最强做法。",
                    choices = listOf("完全闭卷复现出来", "想起大方向但卡住细节", "完全断片，需看对照重学"),
                    referenceCardTitle = "待回想盲盒：$topic",
                    referenceCardBody = answer.take(160),
                    isRecallMasked = true,
                )
            }
        }
    }

    private val R2_BUZZWORDS = setOf(
        "卷", "摆烂", "内卷", "努力", "加油", "坚持", "认真", "注意", "冷静",
        "差不多", "挺好的", "知道了", "随便", "不知道", "细心点", "心态好",
    )

    private val CAUSAL_OR_CONCRETE_HINTS = listOf(
        "因为", "所以", "如果", "导致", "卡在", "缺少", "先", "查", "改",
        "公式", "分母", "分子", "样本", "前提", "对比", "排除", "基期", "增长",
        "证据", "反例", "假设", "阶段", "节点", "例如", "否则", "变成", "降到",
    )

    fun buildPingPongFollowUp(
        moveCode: String,
        step1Text: String,
        currentReply: String,
    ): String {
        val cleanReply = currentReply.trim().take(36).ifBlank { step1Text.trim().take(28) }
        return when (moveCode.trim().uppercase()) {
            "M2" -> "继续追问 1 拍：围绕「$cleanReply」，只查 1 个最关键条件反转后的反例，结论哪一步会先断？"
            "M3" -> "继续追问 1 拍：换个场景再用「$cleanReply」，哪个条件一变就不能照搬？"
            "M4" -> "继续追问 1 拍：为了验证「$cleanReply」，今天花 3 分钟能查到的最小一手证据是什么？"
            "M5" -> "继续追问 1 拍：「$cleanReply」让你改掉了原规则中的哪一步？"
            else -> "继续追问 1 拍：闭眼 5 秒，再把「$cleanReply」的反向前提口述 1 句。"
        }
    }

    private fun buildTwoStrikeScaffold(moveCode: String): Pair<String, List<String>> = when (moveCode.trim().uppercase()) {
        "M2" -> "已连卡 2 次，自动降档给台阶：直接选 1 条最贴近你真实判断的结果方向即可过关：" to listOf(
            "台阶:核心前提反转后原结论不成立，需重算基准",
            "台阶:条件仅放大局部波动，主因果链仍照旧推进",
        )
        "M3" -> "已连卡 2 次，自动降档给台阶：选 1 条你以前最常犯的同构陷阱即可过关：" to listOf(
            "台阶:又犯了“只看表面热词没对准主体/口径”的老毛病",
            "台阶:又把“看眼熟/听懂了”当成“合书能独立写出”",
        )
        "M4" -> "已连卡 2 次，自动降档给台阶：二选一锁定你现在最该查证的缺失项：" to listOf(
            "台阶:最缺一组真实对比样本或一手基准数据验证",
            "台阶:隐含前提默认“其他条件不变”，要先反问这里",
        )
        "M5" -> "已连卡 2 次，自动降档给台阶：直接把本轮结论挂到 1 个默认行动线上：" to listOf(
            "台阶:挂入当前主线节点，明天首件事先合书复测 1 题",
            "台阶:挂入防踩坑记忆，下次遇同类词先列前因A再动手",
        )
        else -> "已连卡 2 次，自动降档给台阶：如实点选闭卷回想结果即可过关：" to listOf(
            "台阶:能合书写出核心公式/因果，但边界细节略生疏",
            "台阶:已揭晓对照看清断片位置，记入 FSRS 稍后重测",
        )
    }

    fun allowsStandaloneCredit(
        verdict: GraphStep2Verdict, summary: String, pendingProof: Boolean, tainted: Boolean,
    ): Boolean = verdict.accepted && verdict.creditEligible && !pendingProof && !tainted &&
        validateStep1Distill(summary).accepted

    fun capture(move: String, summary: String, rule: String): Map<String, String> = mapOf(
        "raw_text" to "【六思考图谱练习 M1→$move】M1: $summary ｜ $move: $rule",
        "source_app" to "yumao_thinking_graph",
        "topic" to "M1->$move",
        "image_summary" to "",
    )

    /** Match server._distill_capture's sorted, UTF-8 JSON including separator spaces. */
    fun captureId(fields: Map<String, String>): String {
        val canonical = fields.toSortedMap().entries.joinToString(", ", "{", "}") { (key, value) ->
            "${AnchorJson.encode(key)}: ${AnchorJson.encode(value)}"
        }
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray(Charsets.UTF_8))
        return "capture_" + digest.joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
    }

    // Give a task for a new example, never the old conclusion as a recall cue.
    fun transferPrompt(moveCode: String): String = when (moveCode) {
        "M2" -> "换一道同类题，遮住结果。先押一个方向，再说什么变化会让你改判。"
        "M3" -> "找一个看似相同的例子。指出两者共用的条件，再指出一处不能照搬的地方。"
        "M4" -> "换一条没核实的说法。你先问哪一个问题？两种回答会让你怎么选？"
        "M5" -> "拿今天另一件事试用旧规则。说出它归哪一类，以及一个不适用的例子。"
        "M6" -> "合上答案，从头推一遍。再对照原文，只补上第一处漏掉的条件。"
        else -> "遮住原文，用一句话说清结论，再回去找一句支持它的原话。"
    }

    fun validateStep2Response(
        moveCode: String,
        userText: String,
        selectedOption: String = "",
        attemptCount: Int = 0,
        recallAssisted: Boolean = false,
    ): GraphStep2Verdict {
        val norm = moveCode.trim().uppercase()
        val clean = userText.replace(Regex("\\s+"), " ").trim()
        val picked = selectedOption.trim()
        val meta = metaFor(norm)

        if (picked.startsWith("台阶:")) {
            val cleanScaffold = picked.removePrefix("台阶:").trim()
            val combined = if (clean.length >= 6) "$cleanScaffold ｜ $clean" else cleanScaffold
            return GraphStep2Verdict(
                accepted = true,
                reason = "✓ ${meta.label}降档台阶过关！已锁定本轮结论并记入 FSRS 复测。",
                takeawayRule = "${meta.code} ${meta.label}：${combined.take(120)}",
            )
        }

        val isBuzzwordOnly = clean.length < 14 &&
            CAUSAL_OR_CONCRETE_HINTS.none { clean.contains(it) } &&
            (R2_BUZZWORDS.any { clean.contains(it, ignoreCase = true) } || FILLER_ONLY_RE.matches(clean))

        val nonWs = clean.filter { !it.isWhitespace() }
        val lowDiversity = nonWs.length >= 6 && nonWs.toSet().size <= 2

        val rejectCodeAndMsg: Pair<String, String>? = when {
            clean.length < 6 -> "R1_TOO_SHORT" to "再补 1 句你自己的判断或动作（至少 6 个字，支持直接语音输入）。"
            FILLER_ONLY_RE.matches(clean) || isBuzzwordOnly ->
                "R2_BUZZWORD" to "命中 R2 空洞标签词：别写「卷/摆烂/差不多/加油」，写 1 个具体变量或「因为…所以…」。"
            lowDiversity -> "R2_BUZZWORD" to "检测到重复字符水字，请用大白话写 1 句真实推演。"
            else -> null
        }

        if (rejectCodeAndMsg != null) {
            if (attemptCount >= 1) { // JS passes failures before this answer.
                val (sPrompt, sOpts) = buildTwoStrikeScaffold(norm)
                return GraphStep2Verdict(
                    accepted = false,
                    reason = sPrompt,
                    takeawayRule = "",
                    defectCode = rejectCodeAndMsg.first,
                    scaffoldDowngraded = true,
                    scaffoldPrompt = sPrompt,
                    scaffoldOptions = sOpts,
                )
            }
            return GraphStep2Verdict(
                accepted = false,
                reason = rejectCodeAndMsg.second,
                takeawayRule = "",
                defectCode = rejectCodeAndMsg.first,
            )
        }

        val prefix = if (picked.isNotEmpty()) "[$picked] " else ""
        val rule = "${meta.code} ${meta.label}：$prefix${clean.take(120)}"
        return GraphStep2Verdict(
            accepted = true,
            reason = "✓ ${meta.label}过关！已记入今日思考图谱与 FSRS 间隔复测。",
            creditEligible = !recallAssisted && attemptCount in 0..1 &&
                norm in setOf("M2", "M3", "M4", "M5", "M6"),
            takeawayRule = rule,
        )
    }
}
