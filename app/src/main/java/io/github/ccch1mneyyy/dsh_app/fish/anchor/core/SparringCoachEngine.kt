package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Pure-JVM Zero-Lag 3-Beat Street-Smart Sparring Coach Engine (`42` real-world dilemmas
 * + `120` adapted cognitive drills = `162` ready-to-play cases).
 *
 * Replaces cold blank typing with rapid interactive coaching:
 * - Beat 1: Vivid 2-sentence everyday dilemma + 3 non-preachy intuitive vs strategic options.
 * - Beat 2: Reactive coach pushback responding directly to Beat 1 choice + variable twist / causal question.
 * - Beat 3: X-Ray underlying mechanism + crisp 1-line Action Cue + automatic 4h/24h FSRS scheduling.
 */
data class SparringCase(
    val id: String,
    val domain: String,
    val moveCode: String,
    val title: String,
    val scene: String,
    val beat1Question: String,
    val beat1Options: List<String>,
    val beat1CorrectIndex: Int,
    val coachPushbackOnWrong: String,
    val coachPushbackOnRight: String,
    val beat2MoveLabel: String,
    val beat2Question: String,
    val beat2Options: List<String>,
    val beat2CorrectIndex: Int,
    val xrayMechanism: String,
    val actionCue: String,
    val sourceKind: String = "street_smart",
)

data class SparringOutcome(
    val caseId: String,
    val beat1Correct: Boolean,
    val beat2Correct: Boolean,
    val score: Int,
    val coachVerdictTitle: String,
    val coachFeedbackLine: String,
    val takeawayRule: String,
    val nextFsrsHours: Int,
)

object SparringCoachEngine {

    val STREET_DOMAINS: List<String> = listOf(
        "规则人性局",
        "职场求职",
        "消费防坑",
        "游戏竞技",
        "人际边界",
        "生活反直觉",
        "公考实战",
    )

    fun parseStreetSmartCasesJson(rawJson: String): List<SparringCase> {
        if (rawJson.isBlank()) return emptyList()
        val root = runCatching { AnchorJson.parse(rawJson) as? Map<*, *> }.getOrNull() ?: return emptyList()
        val list = root["cases"] as? List<*> ?: return emptyList()
        val out = ArrayList<SparringCase>(list.size)
        val seen = HashSet<String>(list.size)
        for (item in list) {
            val m = item as? Map<*, *> ?: continue
            val id = m["id"]?.toString()?.trim().orEmpty()
            val domain = m["domain"]?.toString()?.trim().orEmpty()
            val moveCode = m["moveCode"]?.toString()?.trim()?.uppercase().orEmpty().ifBlank { "M2" }
            val title = m["title"]?.toString()?.trim().orEmpty()
            val scene = m["scene"]?.toString()?.trim().orEmpty()
            val b1Q = m["beat1Question"]?.toString()?.trim().orEmpty()
            val b1Opts = (m["beat1Options"] as? List<*>)?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }.orEmpty()
            val b2Lbl = m["beat2MoveLabel"]?.toString()?.trim().orEmpty().ifBlank { "$moveCode 变量推演" }
            val b2Q = m["beat2Question"]?.toString()?.trim().orEmpty()
            val b2Opts = (m["beat2Options"] as? List<*>)?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }.orEmpty()
            val wrongPush = m["coachPushbackOnWrong"]?.toString()?.trim().orEmpty()
            val rightPush = m["coachPushbackOnRight"]?.toString()?.trim().orEmpty()
            val xray = m["xrayMechanism"]?.toString()?.trim().orEmpty()
            val cue = m["actionCue"]?.toString()?.trim().orEmpty()

            if (id.isEmpty() || !seen.add(id)) continue
            if (scene.isEmpty() || b1Q.isEmpty() || b1Opts.size < 2 || b2Q.isEmpty() || b2Opts.size < 2) continue

            val b1Idx = ((m["beat1CorrectIndex"] as? Number)?.toInt() ?: 0).coerceIn(0, b1Opts.lastIndex)
            val b2Idx = ((m["beat2CorrectIndex"] as? Number)?.toInt() ?: 0).coerceIn(0, b2Opts.lastIndex)
            out.add(
                SparringCase(
                    id = id,
                    domain = domain.ifBlank { "生活反直觉" },
                    moveCode = moveCode,
                    title = title.ifBlank { scene.take(22) },
                    scene = scene,
                    beat1Question = b1Q,
                    beat1Options = b1Opts,
                    beat1CorrectIndex = b1Idx,
                    coachPushbackOnWrong = wrongPush.ifBlank { "先停一下！刚才那选项容易踩中直觉预设，教练切个变量看你接不接得住：" },
                    coachPushbackOnRight = rightPush.ifBlank { "稳！一眼看破第一层干扰。教练顺势再拧紧半圈：" },
                    beat2MoveLabel = b2Lbl,
                    beat2Question = b2Q,
                    beat2Options = b2Opts,
                    beat2CorrectIndex = b2Idx,
                    xrayMechanism = xray.ifBlank { "脱离表面口号，盯死真正决定走势的关键前提与利益方。" },
                    actionCue = cue.ifBlank { "先拆 1 个最关键条件反转后的结果，再落桌行动。" },
                    sourceKind = "street_smart",
                ),
            )
        }
        return out
    }

    fun convertThinkingDrillToSparringCase(drill: ThinkingDrillItem): SparringCase {
        val mappedDomain = when {
            drill.domain.contains("资料") -> "公考实战"
            drill.domain.contains("求职") -> "职场求职"
            drill.domain.contains("博弈") -> "规则人性局"
            else -> "生活反直觉"
        }
        val skill = CognitiveSkillCode.fromCode(drill.dimension.trim().take(2))
        val moveCode = when (skill) {
            CognitiveSkillCode.S1_BASE_RATE -> "M2"
            CognitiveSkillCode.S2_COSTLY_SIGNAL -> "M4"
            CognitiveSkillCode.S3_MIN_PROBE -> "M4"
            CognitiveSkillCode.S4_FIRST_PRINCIPLES -> "M1"
            CognitiveSkillCode.S5_PREMORTEM_72H -> "M2"
            CognitiveSkillCode.S6_SUNK_COST_CUT -> "M3"
        }
        val wrongOptionPrompt = "刚才先猜偏了！记住这条抓手：${drill.scaffoldStepAHint}"
        val rightOptionPrompt = "不错，抓对了硬条件！接下来直接做「${skill.shortLabel}」反事实微调："

        return SparringCase(
            id = "drill_${drill.id}",
            domain = mappedDomain,
            moveCode = moveCode,
            title = "${drill.domain} · ${skill.shortLabel}",
            scene = drill.shortMaterial,
            beat1Question = drill.step1FactPrompt,
            beat1Options = drill.step2Choices,
            beat1CorrectIndex = drill.step2CorrectIndex.coerceIn(0, (drill.step2Choices.size - 1).coerceAtLeast(0)),
            coachPushbackOnWrong = wrongOptionPrompt,
            coachPushbackOnRight = rightOptionPrompt,
            beat2MoveLabel = "$moveCode ${skill.shortLabel} · 下一步纠偏",
            beat2Question = drill.step3WhatIfPrompt.ifBlank { "现在选出最省力且切中要害的下一步处理动作：" },
            beat2Options = drill.scaffoldStepBChoices,
            beat2CorrectIndex = drill.scaffoldStepBCorrectIndex.coerceIn(0, (drill.scaffoldStepBChoices.size - 1).coerceAtLeast(0)),
            xrayMechanism = drill.standardBreakdown,
            actionCue = drill.defaultIfThenRule,
            sourceKind = "drill_v26",
        )
    }

    fun buildUnifiedCaseLibrary(
        streetCases: List<SparringCase>,
        thinkingDrills: List<ThinkingDrillItem>,
    ): List<SparringCase> {
        val out = ArrayList<SparringCase>(streetCases.size + thinkingDrills.size)
        val seen = HashSet<String>()
        streetCases.forEach {
            if (seen.add(it.id)) out.add(it)
        }
        thinkingDrills.forEach { drill ->
            val adapted = convertThinkingDrillToSparringCase(drill)
            if (seen.add(adapted.id)) out.add(adapted)
        }
        return out
    }

    fun pickNextCase(
        allCases: List<SparringCase>,
        domainFilter: String = "",
        moveFilter: String = "",
        seenIds: Set<String> = emptySet(),
        seed: Long = System.currentTimeMillis(),
    ): SparringCase? {
        if (allCases.isEmpty()) return null
        val dom = domainFilter.trim()
        val mv = moveFilter.trim().uppercase()
        var pool = allCases.filter { c ->
            (dom.isEmpty() || dom == "全部" || c.domain == dom) &&
                (mv.isEmpty() || mv == "ALL" || c.moveCode == mv)
        }
        if (pool.isEmpty()) {
            pool = if (dom.isNotEmpty() && dom != "全部") {
                allCases.filter { it.domain == dom }.ifEmpty { allCases }
            } else {
                allCases
            }
        }
        val unseen = pool.filterNot { it.id in seenIds }
        val activePool = if (unseen.isNotEmpty()) unseen else pool
        // Prioritize native street-smart cases earlier when filter is "全部" and unseen exists
        val streetFirst = if (dom.isEmpty() || dom == "全部") {
            activePool.filter { it.sourceKind == "street_smart" }.ifEmpty { activePool }
        } else {
            activePool
        }
        val idx = (kotlin.math.abs(seed) % streetFirst.size).toInt().coerceIn(0, streetFirst.lastIndex)
        return streetFirst[idx]
    }

    fun evaluateSparringMatch(
        caseItem: SparringCase,
        beat1Pick: Int,
        beat2Pick: Int,
    ): SparringOutcome {
        val b1Ok = beat1Pick == caseItem.beat1CorrectIndex
        val b2Ok = beat2Pick == caseItem.beat2CorrectIndex
        val score = (if (b1Ok) 1 else 0) + (if (b2Ok) 1 else 0)
        val (title, line, hours) = when (score) {
            2 -> Triple(
                "2/2 犀利穿透！",
                "第一反应没上套、条件翻转也接住了。已排入 24 小时后 FSRS 轻量抽查。",
                24,
            )
            1 -> Triple(
                "1/2 途中扳回",
                if (b1Ok) "首轮直觉抓得准，第二拍反事实切换略犹豫。已排 4 小时后再抽 1 次同类局。"
                else "首轮稍微踩了表象坑，好在教练追问后第二拍立刻拧正过来了！4 小时后复习巩固。",
                4,
            )
            else -> Triple(
                "0/2 拆穿直觉坑（赚到！）",
                "两拍都被常规直觉/口号带跑了——这正是练一局赚一局的时候。已记入 4 小时后回想重练。",
                4,
            )
        }
        val rule = "[${caseItem.domain}·${caseItem.moveCode}] ${caseItem.title}｜${caseItem.actionCue.take(100)}"
        return SparringOutcome(
            caseId = caseItem.id,
            beat1Correct = b1Ok,
            beat2Correct = b2Ok,
            score = score,
            coachVerdictTitle = title,
            coachFeedbackLine = line,
            takeawayRule = rule,
            nextFsrsHours = hours,
        )
    }
}
