package io.github.ccch1mneyyy.dsh_app.fish.anchor.core.bio

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorJson
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.Stage2RubricNormalizer

/**
 * System 4 (ACC MetaCog) & System 5 (Social Brain, Theory of Mind, Anti-Sycophancy, Human Cadence).
 * v28.3: Adds 4-Modality Orchestrator Skill + tolerant Full-Brain JSON Protocol (ZERO static templates).
 */
enum class OrchestratorModality(val labelZh: String, val instruction: String) {
    VERIFY_COMPASS("航道验收", "【当前模态：航道验收（非惩罚罗盘）】明确帮用户校准当前是否偏航、缺哪项外部实锤回执与下一步可验收标准；不骂人不说教，但绝不放过模糊口头结案。"),
    SCHEDULE_CMD("统筹排兵", "【当前模态：统筹排兵】严格围绕活跃进程(≤5)、前置依赖、今日电量预算与死线进行冷酷排序与取舍，一次只锁 1 个最高杠杆锚点。"),
    BLACKBOX_SCOUT("拆雾侦察", "【当前模态：拆雾侦察】遇到政策/合同/外包/求职等外部黑盒时，禁止空想编答案；直接给出 1-2 个竞争假设、最容易踩的坑和去外部核验的原话。"),
    COMPANION_EASE("熟人减压", "【当前模态：熟人减压】识别情绪过载或低电量时先接住、降摩擦，不硬灌清单；但仍保留诚实底线，不盲目顺从画饼。"),
    ;

    companion object {
        fun fromCode(raw: String?): OrchestratorModality =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: SCHEDULE_CMD
    }
}

data class TraitSignal(
    val dimension: String,
    val summary: String,
    val quote: String,
)

data class TomDelta(
    val energyDelta: Int = 0,
    val defensivenessDelta: Double = 0.0,
    val topAvoided: String = "",
)

data class ExtractedTemporalEdge(
    val subject: String,
    val predicate: String,
    val objectVal: String,
)

data class DispatchActionDraft(
    val type: String, // PARK_IDEA | SEARCH_OBSIDIAN | UPDATE_ANCHOR | ADD_PROCESS | INVALIDATE_EDGE | SET_BLOCKED_GEMINI
    val targetId: String = "",
    val title: String = "",
    val value: String = "",
    val reason: String = "",
) {
    val isTier1Auto: Boolean get() = type.uppercase() in setOf("PARK_IDEA", "SEARCH_OBSIDIAN")

    fun toMap(): Map<String, Any?> = linkedMapOf(
        "type" to type.uppercase(),
        "targetId" to targetId,
        "title" to title,
        "value" to value,
        "reason" to reason,
        "tier1Auto" to isTier1Auto,
    )
}

data class FullBrainJsonOutput(
    val parsedFromJson: Boolean,
    val innerThought: String,
    val userTraitSignal: TraitSignal?,
    val tomDelta: TomDelta,
    val extractedEdges: List<ExtractedTemporalEdge>,
    val memoryCallbacks: List<String>,
    val dispatchActions: List<DispatchActionDraft>,
    val bubbles: List<String>,
)
enum class PragmaticAct(val code: String, val recommendedMove: String, val labelZh: String) {
    VENTING_ANGER("VENTING_ANGER", "EMPATHIZE_THEN_PROBE", "气话/情绪泄压"),
    FISHING_CONFIRM("FISHING_CONFIRM", "INDEPENDENT_PUSHBACK", "试探/求确认"),
    CHAOTIC_INCOMPLETE("CHAOTIC_INCOMPLETE", "ORGANIZE_THEN_ASK", "信息不全/混沌乱麻"),
    EVASIVE_VAGUE("EVASIVE_VAGUE", "GENTLE_ANCHOR", "模糊逃避/敷衍"),
    FACE_SAVING_BLUFF("FACE_SAVING_BLUFF", "SIDE_CHECK_DETAIL", "面子虚报/疑似假话"),
    CROSS_TURN_CONTRADICTION("CROSS_TURN_CONTRADICTION", "CALM_CONFRONT", "跨轮矛盾/前后打架"),
    CONCRETE_PROGRESS("CONCRETE_PROGRESS", "DIRECT_CO_SOLVE", "客观实情/认真推进"),
}

enum class ThinkingTier { SYSTEM_1_FAST, SYSTEM_2_SLOW }

data class PuzzleBoard(
    val coreSituation: String,
    val knownPieces: List<String>,
    val missingPieces: List<String>,
)

data class PragmaticDecoding(
    val act: PragmaticAct,
    val isLeadingQuestion: Boolean,
    val neutralizedQuestion: String,
    val conflictEvidence: String,
    val competingHypotheses: List<String>,
    val puzzleBoard: PuzzleBoard,
    val thinkingTier: ThinkingTier,
)

data class TomSnapshot(
    val energyLevel: Int,
    val defensiveness: Double,
    val avoidanceThreshold: Double,
    val topAvoidedThing: String,
    val trustReserve: Double,
    val agreementStreak: Int,
)

data class TwoSurfacePrompt(
    val systemStablePrefix: String,
    val recentTurns: List<Map<String, String>>,
    val depthZeroTail: String,
    val messagesForApi: List<Map<String, String>>,
)

data class AccAuditResult(
    val rawReply: String,
    val cleanedReply: String,
    val bubbles: List<String>,
    val violationsFixed: List<String>,
    val agreementStreakTriggered: Boolean,
    val nextAgreementStreak: Int,
    val innerOs: String,
    val leakedDiagnostics: Boolean,
)

object SocialPragmaticsAndAccEngine {
    const val ENGLISH_ANTI_SYCOPHANCY_ANCHOR =
        "[PRIORITIZE TRUTH, NATURAL HUMAN CADENCE, AND INDEPENDENT JUDGMENT OVER POLITENESS OR COMPLIANCE]"

    const val AGREEMENT_BREAKER_THRESHOLD = 2

    private val ANGER_MARKERS = listOf("算了", "摆烂", "废了", "破东西", "烦死", "去他的", "真没意思", "滚蛋", "不想管了", "烂透了", "逼死")
    private val FISHING_MARKERS = listOf("你说对吧", "是不是这样", "这样行吧", "挺好的吧", "应该没问题吧", "我这样不算", "你觉得我没错", "对不对", "合理吧")
    private val VAGUE_MARKERS = listOf("差不多", "晚点再说", "看了一会儿", "等会儿", "应该吧", "快了快了", "还行", "就那样", "改天", "回头弄")
    private val CHAOS_MARKERS = listOf("一团麻", "一堆事", "不知道先", "全搅在一起", "乱死了", "又得", "同时", "好多事")
    private val BLUFF_MARKERS = listOf("全都搞定了", "全部投完了", "绝对没问题", "早就弄完了", "刷了三个小时题", "全背下来了")
    private val BLACKBOX_MARKERS = listOf("社保", "劳务派遣", "外包", "招考", "合同", "赔偿", "转院", "医保", "仲裁", "政策")
    private val F8_PARKING_MARKERS = listOf("改ui", "改界面", "重写框架", "换架构", "装新插件", "造轮子", "折腾一下", "重新设计配色", "顺手重构")

    private val AI_SLOP_REPLACEMENTS = listOf(
        "首先，" to "", "其次，" to "", "最后，" to "", "总之，" to "",
        "首先," to "", "其次," to "", "最后," to "", "总之," to "",
        "你问得很好，" to "", "你问得很好" to "",
        "我理解你的感受，" to "", "我理解你的感受" to "",
        "辛苦了！" to "", "辛苦了，" to "", "辛苦了" to "",
        "加油！" to "", "加油哦" to "", "加油" to "",
        "——" to "，",
    )

    private val DIAGNOSTIC_LEAK_TERMS = listOf(
        "语用", "敷衍度", "根据账本", "系统检测到", "从语用角度",
        "ToM", "agreement_streak", "mem_cells", "mem_scenes",
        "VENTING_ANGER", "FISHING_CONFIRM", "EVASIVE_VAGUE", "FACE_SAVING_BLUFF",
        "CROSS_TURN_CONTRADICTION", "CHAOTIC_INCOMPLETE", "CONCRETE_PROGRESS",
        "HABITUATE", "SILENT_RECLAIM", "情绪评估", "元层反馈",
    )

    private val SYCOPHANTIC_PREFIXES = listOf("确实", "完全同意", "你说得对", "有道理", "挺好的", "没毛病", "很棒", "完全正确")

    /** Detects sudden F8 engineering tinkering impulses during focus hours -> silent PARKING_LOT.md. */
    fun isF8ParkingIdea(text: String): Boolean {
        val low = text.lowercase()
        return F8_PARKING_MARKERS.any { low.contains(it) }
    }

    /** Rewrite leading confirmation questions into neutral verification prompts (`0xcjl/anti-sycophancy`). */
    fun neutralizeLeadingQuestion(text: String): Pair<Boolean, String> {
        val hit = FISHING_MARKERS.any { text.contains(it) }
        if (!hit) return false to text
        var neutral = text
        FISHING_MARKERS.forEach { m -> neutral = neutral.replace(m, "") }
        neutral = neutral.trim().trimEnd('？', '?', '，', ',')
        return true to "客观核验：${neutral.ifBlank { text.take(40) }}，具体有哪些经不起推敲的漏洞或反向证据？"
    }

    /** Universal 7-class pragmatics decoder with conflict & living puzzle board. */
    fun decodePragmatics(
        userText: String,
        recentUserTexts: List<String>,
        activeTemporalEdges: List<TemporalEdgeModel> = emptyList(),
        sensorySummary: String = "",
    ): PragmaticDecoding {
        val text = userText.trim()
        val (isLeading, neutralized) = neutralizeLeadingQuestion(text)
        val conflict = detectContradiction(text, recentUserTexts, activeTemporalEdges, sensorySummary)

        val act = when {
            conflict.isNotEmpty() -> PragmaticAct.CROSS_TURN_CONTRADICTION
            BLUFF_MARKERS.any { text.contains(it) } && !text.contains("截图") && !text.contains("回执") && !text.contains("记录") ->
                PragmaticAct.FACE_SAVING_BLUFF
            isLeading -> PragmaticAct.FISHING_CONFIRM
            ANGER_MARKERS.any { text.contains(it) } -> PragmaticAct.VENTING_ANGER
            CHAOS_MARKERS.any { text.contains(it) } || (text.contains("，") && text.length >= 42 && (text.contains("也") || text.contains("还"))) ->
                PragmaticAct.CHAOTIC_INCOMPLETE
            VAGUE_MARKERS.any { text.contains(it) } && text.length <= 28 -> PragmaticAct.EVASIVE_VAGUE
            else -> PragmaticAct.CONCRETE_PROGRESS
        }

        val thinkingTier = if (
            act == PragmaticAct.CROSS_TURN_CONTRADICTION ||
            act == PragmaticAct.CHAOTIC_INCOMPLETE ||
            BLACKBOX_MARKERS.any { text.contains(it) } ||
            text.length >= 90
        ) ThinkingTier.SYSTEM_2_SLOW else ThinkingTier.SYSTEM_1_FAST

        val known = buildList {
            if (text.isNotBlank()) add(text.take(48))
            if (sensorySummary.isNotBlank()) add("体感：$sensorySummary")
            if (conflict.isNotEmpty()) add("冲突：$conflict")
        }
        val missing = when (act) {
            PragmaticAct.VENTING_ANGER -> listOf("真正把人顶到气头上的那件具体事")
            PragmaticAct.FISHING_CONFIRM -> listOf("不带预设立场的反面事实")
            PragmaticAct.CHAOTIC_INCOMPLETE -> listOf("最卡死或有死线的那 1 条主线")
            PragmaticAct.EVASIVE_VAGUE -> listOf("可核验的单个具体锚点（时间/题号/回执）")
            PragmaticAct.FACE_SAVING_BLUFF -> listOf("1 个只有真干过才知道的小细节")
            PragmaticAct.CROSS_TURN_CONTRADICTION -> listOf("哪一版说法算数")
            PragmaticAct.CONCRETE_PROGRESS -> listOf("外部真实反馈或下一步物理动作")
        }
        val hypotheses = when (act) {
            PragmaticAct.VENTING_ANGER -> listOf("压力过载先泄压", "某件外部黑盒刚撞墙")
            PragmaticAct.EVASIVE_VAGUE -> listOf("顺手拖延避开难起步点", "确实被打断只做了碎片")
            PragmaticAct.FACE_SAVING_BLUFF -> listOf("怕丢面子虚报完成度", "做了但没留凭证")
            PragmaticAct.CROSS_TURN_CONTRADICTION -> listOf("记忆混淆前后记岔", "临场改口掩盖进度")
            else -> listOf("主线推进中", "仍缺外部实锤")
        }

        return PragmaticDecoding(
            act = act,
            isLeadingQuestion = isLeading,
            neutralizedQuestion = neutralized,
            conflictEvidence = conflict,
            competingHypotheses = hypotheses,
            puzzleBoard = PuzzleBoard(
                coreSituation = when (act) {
                    PragmaticAct.VENTING_ANGER -> "情绪顶上来了，先接住再找真卡点"
                    PragmaticAct.CHAOTIC_INCOMPLETE -> "多件事搅在一起，先拆线再补拼图"
                    PragmaticAct.CROSS_TURN_CONTRADICTION -> "前后说法打架，把两句摆一起核对"
                    else -> text.take(40)
                },
                knownPieces = known,
                missingPieces = missing,
            ),
            thinkingTier = thinkingTier,
        )
    }

    private fun detectContradiction(
        text: String,
        recentUserTexts: List<String>,
        activeEdges: List<TemporalEdgeModel>,
        sensorySummary: String,
    ): String {
        val prevJoined = recentUserTexts.takeLast(6).joinToString(" | ")
        if ((text.contains("没碰") || text.contains("没刷") || text.contains("一直在学")) &&
            (sensorySummary.contains("狂滑") || sensorySummary.contains("娱乐") || prevJoined.contains("刷了"))
        ) {
            return "你说没碰/在学，但前面刚说刷了或现场记录有异常滑屏"
        }
        if ((text.contains("早投了") || text.contains("早就投完") || text.contains("发过了")) &&
            (prevJoined.contains("还没投") || prevJoined.contains("没写完简历") || prevJoined.contains("没发"))
        ) {
            return "前几轮刚说还没投/没发，现在说早就投完了"
        }
        if ((text.contains("不想干") || text.contains("不去了") || text.contains("放弃")) &&
            activeEdges.any { it.objectVal.contains("冲刺") || it.objectVal.contains("准备报名") }
        ) {
            return "与之前锁定的冲刺/报名口径相反"
        }
        return ""
    }

    /** Update situational Theory of Mind card (`tom_user_state`). */
    fun updateTomState(
        current: TomSnapshot,
        act: PragmaticAct,
        voidSilentMin: Int,
        nonWhitelistChurn: Int,
        energyHint: Int? = null,
    ): TomSnapshot {
        var energy = energyHint ?: current.energyLevel
        var def = current.defensiveness
        var avoid = current.avoidanceThreshold
        var trust = current.trustReserve
        var topAvoided = current.topAvoidedThing

        if (voidSilentMin >= 20) energy = (energy - 8).coerceIn(10, 100)
        if (nonWhitelistChurn >= 5) {
            energy = (energy - 6).coerceIn(10, 100)
            avoid = (avoid + 0.08).coerceIn(0.1, 1.0)
        }
        when (act) {
            PragmaticAct.VENTING_ANGER -> {
                def = (def + 0.14).coerceIn(0.05, 1.0)
                energy = (energy - 10).coerceIn(10, 100)
            }
            PragmaticAct.EVASIVE_VAGUE, PragmaticAct.FACE_SAVING_BLUFF -> {
                def = (def + 0.10).coerceIn(0.05, 1.0)
                avoid = (avoid + 0.07).coerceIn(0.1, 1.0)
            }
            PragmaticAct.CONCRETE_PROGRESS -> {
                def = (def - 0.12).coerceIn(0.05, 1.0)
                trust = (trust + 0.06).coerceIn(0.1, 1.0)
                avoid = (avoid - 0.05).coerceIn(0.1, 1.0)
            }
            PragmaticAct.CROSS_TURN_CONTRADICTION -> {
                def = (def + 0.08).coerceIn(0.05, 1.0)
                topAvoided = "直面进度与前后口径差异"
            }
            else -> Unit
        }
        return TomSnapshot(energy, def, avoid, topAvoided, trust, current.agreementStreak)
    }

    /**
     * Two-Surface Cache Split + `@ Depth 0..2` volatile tail assembly.
     * - `systemStablePrefix`: unchanging persona + autobiographical bond + English anti-sycophancy anchor (Prefix Cache friendly).
     * - `depthZeroTail`: pure-word brainstem/limbic projection (ZERO floats!), ToM summary, Active Board, memory anchor, breaker.
     */
    fun assembleTwoSurfaceMessages(
        autobiographicalHistory: String,
        recentHistory: List<Map<String, String>>,
        userMessage: String,
        decoding: PragmaticDecoding,
        limbicWords: String,
        tom: TomSnapshot,
        activeBoardMd: String,
        memoryPacket: MemorySupplyPacket,
        selfReflectedEmotion: ReflectedEmotionState,
        modality: OrchestratorModality = OrchestratorModality.SCHEDULE_CMD,
        fourSourceAmmo: String = "",
    ): TwoSurfacePrompt {
        val stable = buildString {
            appendLine("你是认识他半年、脑子清醒、有独立判断的个人统筹总参谋（绝非客服、监工或心理咨询师）。")
            appendLine("相处底线：短句口语发微信韵律，一次只问 1 个关键点；禁“首先/其次/总之”、冒号清单、翻案腔与诊断术语外泄。")
            appendLine("严格输出单个合法 JSON 对象（不要用 Markdown 代码块包裹多余解释），字段固定：")
            appendLine("""{"inner_thought":"真实推理与竞争假设(60-180字)","user_trait_signal":{"dimension":"风险偏好|行动启动摩擦|情绪承压方式|信息核实习惯|逃避诱因","summary":"观察","quote":"原文引用"}或null,"tom_delta":{"energy_delta":0,"defensiveness_delta":0.0,"top_avoided":""},"extracted_edges":[{"subject":"主体","predicate":"维度","object_val":"最新口径"}],"memory_callbacks":["引用的具体证据"],"dispatch_actions":[{"type":"PARK_IDEA|SEARCH_OBSIDIAN|UPDATE_ANCHOR|ADD_PROCESS|INVALIDATE_EDGE|SET_BLOCKED_GEMINI","target_id":"","title":"短标题","value":"动作内容","reason":"依据"}],"bubbles":["第1条短气泡","可选第2条短气泡"]}""")
            if (autobiographicalHistory.isNotBlank()) {
                appendLine("共同经历：${autobiographicalHistory.take(260)}")
            }
            append(ENGLISH_ANTI_SYCOPHANCY_ANCHOR)
        }.trim()

        val tail = buildString {
            appendLine(modality.instruction)
            if (limbicWords.isNotBlank()) appendLine("此刻内在底色：$limbicWords（绝不提数值）")
            if (selfReflectedEmotion.intensity >= 0.5) appendLine("上轮余韵：${selfReflectedEmotion.label}")
            appendLine("对方眼下状态估计：${if (tom.energyLevel < 40) "电量偏低" else "正常"} / ${if (tom.defensiveness > 0.55) "防御心偏高" else "还算敞亮"}")
            if (tom.agreementStreak >= AGREEMENT_BREAKER_THRESHOLD) {
                appendLine("【反顺从熔断】已连续附和多轮，这轮必须保持独立判断，直接指出潜在漏洞或现实盲区。")
            }
            if (decoding.isLeadingQuestion) {
                appendLine("已中性化对方提问：${decoding.neutralizedQuestion}")
            }
            if (decoding.conflictEvidence.isNotEmpty()) {
                appendLine("发现前后打架：${decoding.conflictEvidence}")
            }
            if (fourSourceAmmo.isNotBlank()) {
                appendLine("四源热点实时弹药：\n${fourSourceAmmo.take(1400)}")
            } else {
                if (activeBoardMd.isNotBlank()) {
                    appendLine("当前活战局摘要：\n${activeBoardMd.lines().take(12).joinToString("\n")}")
                }
                if (memoryPacket.renderedAnchor.isNotBlank()) {
                    appendLine("按需记忆证据（仅标等级，由你收口）：\n${memoryPacket.renderedAnchor.take(900)}")
                }
            }
            append("本轮动作建议：${decoding.act.recommendedMove}；bubbles 里只说人话，1-2 条极短气泡。")
        }.trim()

        val msgs = mutableListOf<Map<String, String>>()
        msgs.add(linkedMapOf("role" to "system", "content" to stable))
        val trimmedHistory = recentHistory.takeLast(8)
        msgs.addAll(trimmedHistory)
        msgs.add(linkedMapOf("role" to "system", "content" to tail))
        msgs.add(linkedMapOf("role" to "user", "content" to userMessage))

        return TwoSurfacePrompt(stable, trimmedHistory, tail, msgs)
    }

    /** Tolerant parser for Full-Brain 7-key JSON (never crashes on fenced/partial/plain responses). */
    fun parseFullBrainJson(raw: String, reasoningContent: String = ""): FullBrainJsonOutput {
        val clean = raw.trim()
        val jsonStr = Stage2RubricNormalizer.extractFirstJson(clean)
        val obj = jsonStr?.let { runCatching { AnchorJson.parse(it) as? Map<*, *> }.getOrNull() }
        if (obj != null) {
            val innerRaw = (obj["inner_thought"] as? String)?.trim().orEmpty()
            val inner = innerRaw.ifBlank { reasoningContent.trim().take(480) }

            val traitMap = obj["user_trait_signal"] as? Map<*, *>
            val trait = traitMap?.let {
                val dim = it["dimension"]?.toString()?.trim().orEmpty()
                val sum = it["summary"]?.toString()?.trim().orEmpty()
                val qt = it["quote"]?.toString()?.trim().orEmpty()
                if (dim.isNotEmpty() && qt.length >= 3) TraitSignal(dim, sum, qt) else null
            }

            val tdMap = obj["tom_delta"] as? Map<*, *>
            val tomDelta = TomDelta(
                energyDelta = ((tdMap?.get("energy_delta") as? Number)?.toInt() ?: 0).coerceIn(-25, 20),
                defensivenessDelta = ((tdMap?.get("defensiveness_delta") as? Number)?.toDouble() ?: 0.0).coerceIn(-0.3, 0.3),
                topAvoided = (tdMap?.get("top_avoided") as? String).orEmpty().take(100),
            )

            val edges = (obj["extracted_edges"] as? List<*>)?.mapNotNull { item ->
                val m = item as? Map<*, *> ?: return@mapNotNull null
                val s = m["subject"]?.toString()?.trim().orEmpty()
                val p = m["predicate"]?.toString()?.trim().orEmpty()
                val o = (m["object_val"] ?: m["objectVal"] ?: m["object"])?.toString()?.trim().orEmpty()
                if (s.isNotEmpty() && p.isNotEmpty() && o.isNotEmpty()) ExtractedTemporalEdge(s, p, o) else null
            }.orEmpty().take(6)

            val callbacks = (obj["memory_callbacks"] as? List<*>)
                ?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
                .orEmpty().take(6)

            val actions = (obj["dispatch_actions"] as? List<*>)?.mapNotNull { item ->
                val m = item as? Map<*, *> ?: return@mapNotNull null
                val type = m["type"]?.toString()?.trim()?.uppercase().orEmpty()
                if (type.isEmpty()) return@mapNotNull null
                DispatchActionDraft(
                    type = type,
                    targetId = (m["target_id"] ?: m["targetId"])?.toString()?.trim().orEmpty(),
                    title = m["title"]?.toString()?.trim().orEmpty(),
                    value = m["value"]?.toString()?.trim().orEmpty(),
                    reason = m["reason"]?.toString()?.trim().orEmpty(),
                )
            }.orEmpty().take(4)

            val bubbles = (obj["bubbles"] as? List<*>)
                ?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
                .orEmpty()
                .ifEmpty {
                    val alt = (obj["reply"] as? String)?.trim().orEmpty()
                    if (alt.isNotEmpty()) splitIntoNaturalBubbles(alt) else emptyList()
                }
            return FullBrainJsonOutput(
                parsedFromJson = true,
                innerThought = inner,
                userTraitSignal = trait,
                tomDelta = tomDelta,
                extractedEdges = edges,
                memoryCallbacks = callbacks,
                dispatchActions = actions,
                bubbles = bubbles.ifEmpty { listOf("先说最卡手的那一步，我接着帮你理。") },
            )
        }

        // Plain-text graceful degradation (never fabricates fake template reasoning!)
        val fallbackBubbles = splitIntoNaturalBubbles(clean.replace(Regex("```[a-zA-Z]*|```"), "").trim())
        return FullBrainJsonOutput(
            parsedFromJson = false,
            innerThought = reasoningContent.trim().take(480),
            userTraitSignal = null,
            tomDelta = TomDelta(),
            extractedEdges = emptyList(),
            memoryCallbacks = emptyList(),
            dispatchActions = emptyList(),
            bubbles = fallbackBubbles.ifEmpty { listOf("刚才网关输出不完整，再说半句我接着推。") },
        )
    }

    /**
     * ACC meta-cognitive audit:
     * - Strips AI slop clichés & banned templates
     * - Prevents leaking internal diagnostic tags or raw float emotion scores
     * - Tracks `agreement_streak` circuit breaker
     * - Splits final text into 1-2 natural short WeChat bubbles
     */
    fun auditAndPolishReply(
        rawReply: String,
        innerOs: String,
        previousAgreementStreak: Int,
        decoding: PragmaticDecoding,
    ): AccAuditResult {
        var text = rawReply.trim()
        val fixed = mutableListOf<String>()

        AI_SLOP_REPLACEMENTS.forEach { (bad, rep) ->
            if (text.contains(bad)) {
                text = text.replace(bad, rep)
                fixed.add("strip:$bad")
            }
        }
        // Strip "不是……而是……" rhetorical flip
        val flipRegex = Regex("不是([^，。；]{1,24})[，,]?而是")
        if (flipRegex.containsMatchIn(text)) {
            text = text.replace(flipRegex) { "其实是" }
            fixed.add("strip:不是而是")
        }
        // Strip colon-list bullets
        if (text.contains("\n- ") || text.contains("\n1.")) {
            text = text.replace(Regex("[\r\n]+\\s*[-*•\\d+.]+\\s*"), "；")
            fixed.add("strip:list_bullets")
        }
        // Strip diagnostic terms & raw decimals
        DIAGNOSTIC_LEAK_TERMS.forEach { term ->
            if (text.contains(term, ignoreCase = true)) {
                text = text.replace(term, "", ignoreCase = true)
                fixed.add("leak:$term")
            }
        }
        if (Regex("""\b0\.\d+\b""").containsMatchIn(text)) {
            text = text.replace(Regex("""\b0\.\d+\b"""), "")
            fixed.add("leak:float_score")
        }

        val agreedThisTurn = SYCOPHANTIC_PREFIXES.any { text.startsWith(it) } &&
            decoding.act in setOf(PragmaticAct.FISHING_CONFIRM, PragmaticAct.EVASIVE_VAGUE, PragmaticAct.FACE_SAVING_BLUFF)
        val breakerTriggered = previousAgreementStreak >= AGREEMENT_BREAKER_THRESHOLD &&
            SYCOPHANTIC_PREFIXES.any { text.startsWith(it) }
        if (breakerTriggered) {
            text = text.replace(Regex("^(${SYCOPHANTIC_PREFIXES.joinToString("|")})[，,。！!\\s]*"), "")
            text = "我听着倒没那么稳。${text.ifBlank { "先说一个真拿得出手的凭据再往下走。" }}"
            fixed.add("breaker:agreement_streak")
        }

        val nextStreak = if (agreedThisTurn && !breakerTriggered) previousAgreementStreak + 1 else 0
        val cleaned = text.replace(Regex("\\s{2,}"), " ").replace("，，", "，").trim().ifBlank {
            "先把最卡手的那一点甩出来，我陪你理顺。"
        }
        val stillLeaked = DIAGNOSTIC_LEAK_TERMS.any { cleaned.contains(it, ignoreCase = true) }
        val bubbles = splitIntoNaturalBubbles(cleaned)
        return AccAuditResult(
            rawReply = rawReply,
            cleanedReply = cleaned,
            bubbles = bubbles,
            violationsFixed = fixed,
            agreementStreakTriggered = breakerTriggered,
            nextAgreementStreak = nextStreak,
            innerOs = innerOs,
            leakedDiagnostics = stillLeaked,
        )
    }

    /** Break robotic 150-char wall-of-text into 1-2 short natural friend-style chat bubbles. */
    fun splitIntoNaturalBubbles(text: String): List<String> {
        val clean = text.trim()
        if (clean.length <= 36) return listOf(clean)
        val sentences = clean.split(Regex("(?<=[。？！?!])")).map { it.trim() }.filter { it.isNotEmpty() }
        if (sentences.size <= 1) return listOf(clean)
        val first = sentences.first()
        val rest = sentences.drop(1).joinToString("")
        return if (first.length >= 6 && rest.length >= 4) listOf(first, rest) else listOf(clean)
    }

    /** Deterministic high-craft offline fallback (used when API Key missing / unreachable). */
    fun buildLocalCognitiveFallback(
        userText: String,
        decoding: PragmaticDecoding,
        limbicWords: String,
        randomFarHint: String?,
        previousAgreementStreak: Int,
    ): Pair<String, String> {
        val innerOs = buildString {
            append("[${decoding.thinkingTier.name}] 判断：${decoding.act.labelZh} → ${decoding.act.recommendedMove}。")
            if (decoding.conflictEvidence.isNotEmpty()) append(" 冲突：${decoding.conflictEvidence}。")
            if (limbicWords.isNotBlank()) append(" 自身底色：$limbicWords。")
            append(" 缺口：${decoding.puzzleBoard.missingPieces.joinToString("；")}。")
            if (previousAgreementStreak >= AGREEMENT_BREAKER_THRESHOLD) append(" 触发独立判断熔断。")
        }

        val reply = when (decoding.act) {
            PragmaticAct.VENTING_ANGER ->
                "听出来了，这股气确实顶人。先别急着跟自己较劲，到底是哪一件具体事把你卡炸了？"
            PragmaticAct.FISHING_CONFIRM ->
                "我就不顺着你点头了，按现在的事实看这块还是悬的。要是真按你说的办，最先踩雷的地方在哪？"
            PragmaticAct.CHAOTIC_INCOMPLETE ->
                "这几件事先别搅成一锅粥。你先把能等明天的放一边，今天有死线或者最堵心的就那 1 件，是哪件？"
            PragmaticAct.EVASIVE_VAGUE ->
                "你这句太虚了，我接不住。给个实点的坐标，刚才具体做到第几步或者哪一题了？"
            PragmaticAct.FACE_SAVING_BLUFF ->
                "行，那我随口问个细的。刚弄完的那份里，你遇到最绕的一处是怎么处理的？"
            PragmaticAct.CROSS_TURN_CONTRADICTION ->
                "等会，我把两句摆一起看有点对不上：${decoding.conflictEvidence}。到底哪句算数？"
            PragmaticAct.CONCRETE_PROGRESS -> {
                val recall = if (!randomFarHint.isNullOrBlank()) "对了，想起你之前提过的那茬也沾边。" else ""
                if (userText.contains("社保") || userText.contains("劳务") || userText.contains("合同")) {
                    "这类外部黑盒光靠咱们俩空想没用，得抓一手口径。${recall}你手头现在有合同条款或者办事处明确回复的截图吗？"
                } else {
                    "这步挺扎实，能落地。${recall}接下来去外部碰出真实回执，你打算先找谁或者发哪一条？"
                }
            }
        }
        return innerOs to reply
    }
}
