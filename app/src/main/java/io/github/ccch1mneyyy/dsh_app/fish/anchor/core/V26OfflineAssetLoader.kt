package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * V26.0.0 Pure-JVM Offline Mega Bank & Cognitive Drills JSON Asset Parser.
 * Parses `assets/quiz/offline_bank_v26.json` & `assets/quiz/thinking_drills_v26.json`
 * without Android runtime dependencies so full validation runs in JVM unit tests.
 */
object V26OfflineAssetLoader {

    fun parseQuizBankJson(rawJson: String): List<OfflineSeedBank.SeedQuestion> {
        if (rawJson.isBlank()) return emptyList()
        val root = runCatching { AnchorJson.parse(rawJson) as? Map<*, *> }.getOrNull() ?: return emptyList()
        val list = root["questions"] as? List<*> ?: return emptyList()
        val out = ArrayList<OfflineSeedBank.SeedQuestion>(list.size)
        val seenIds = HashSet<String>(list.size)
        for (item in list) {
            val m = item as? Map<*, *> ?: continue
            val id = m["id"]?.toString()?.trim().orEmpty()
            val topic = m["topic"]?.toString()?.trim().orEmpty()
            val stem = m["stem"]?.toString()?.trim().orEmpty()
            val ans = m["answer"]?.toString()?.trim()?.uppercase()?.take(1).orEmpty()
            val analysis = m["analysis"]?.toString()?.trim().orEmpty()
            val opts = (m["options"] as? List<*>)?.mapNotNull { o ->
                o?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            }.orEmpty()
            if (id.isEmpty() || !seenIds.add(id)) continue
            if (topic.isEmpty() || stem.isEmpty() || opts.size != 4) continue
            if (ans !in setOf("A", "B", "C", "D")) continue
            out.add(
                OfflineSeedBank.SeedQuestion(
                    id = id,
                    topic = topic,
                    stem = stem,
                    options = opts,
                    answer = ans,
                    analysis = analysis,
                ),
            )
        }
        return out
    }

    fun parseThinkingDrillsJson(rawJson: String): List<ThinkingDrillItem> {
        if (rawJson.isBlank()) return emptyList()
        val root = runCatching { AnchorJson.parse(rawJson) as? Map<*, *> }.getOrNull() ?: return emptyList()
        val list = root["drills"] as? List<*> ?: return emptyList()
        val out = ArrayList<ThinkingDrillItem>(list.size)
        val seenIds = HashSet<String>(list.size)
        for (item in list) {
            val m = item as? Map<*, *> ?: continue
            val id = m["id"]?.toString()?.trim().orEmpty()
            val tierCode = m["tier"]?.toString()?.trim().orEmpty()
            val dimension = m["dimension"]?.toString()?.trim().orEmpty()
            val domain = m["domain"]?.toString()?.trim().orEmpty()
            val shortMaterial = m["shortMaterial"]?.toString()?.trim().orEmpty()
            val step1FactPrompt = m["step1FactPrompt"]?.toString()?.trim().orEmpty()
            val step3WhatIfPrompt = m["step3WhatIfPrompt"]?.toString()?.trim().orEmpty()
            val scaffoldStepAHint = m["scaffoldStepAHint"]?.toString()?.trim().orEmpty()
            val defaultIfThenRule = m["defaultIfThenRule"]?.toString()?.trim().orEmpty()
            val standardBreakdown = m["standardBreakdown"]?.toString()?.trim().orEmpty()
            val sourceTag = m["sourceTag"]?.toString()?.trim().orEmpty().ifBlank { "v26_seed" }

            val step2Choices = (m["step2Choices"] as? List<*>)?.mapNotNull {
                it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() }
            }.orEmpty()
            val expectedAnchors = (m["expectedAnchors"] as? List<*>)?.mapNotNull {
                it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() }
            }.orEmpty()
            val scaffoldChoices = (m["scaffoldStepBChoices"] as? List<*>)?.mapNotNull {
                it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() }
            }.orEmpty()

            if (id.isEmpty() || !seenIds.add(id)) continue
            if (shortMaterial.isEmpty() || step2Choices.size < 2 || scaffoldChoices.size < 2) continue

            val s2Idx = ((m["step2CorrectIndex"] as? Number)?.toInt() ?: 0).coerceIn(0, step2Choices.lastIndex)
            val scIdx = ((m["scaffoldStepBCorrectIndex"] as? Number)?.toInt() ?: 0).coerceIn(0, scaffoldChoices.lastIndex)
            out.add(
                ThinkingDrillItem(
                    id = id,
                    tier = ThinkingTier.fromCode(tierCode),
                    dimension = dimension.ifBlank { "S4 第一性拆解" },
                    domain = domain.ifBlank { "综合实战" },
                    shortMaterial = shortMaterial,
                    step1FactPrompt = step1FactPrompt.ifBlank { "圈出核心硬事实与约束：" },
                    step2Choices = step2Choices,
                    step2CorrectIndex = s2Idx,
                    step3WhatIfPrompt = step3WhatIfPrompt.ifBlank { "如果关键前提改变，结论怎么变？" },
                    expectedAnchors = expectedAnchors.ifEmpty { listOf("变量", "前提", "因果") },
                    scaffoldStepAHint = scaffoldStepAHint.ifBlank { "先看基准与约束方向" },
                    scaffoldStepBChoices = scaffoldChoices,
                    scaffoldStepBCorrectIndex = scIdx,
                    defaultIfThenRule = defaultIfThenRule.ifBlank { "IF 前提变化 -> THEN 先核查底数" },
                    standardBreakdown = standardBreakdown.ifBlank { "剥离杂音，紧盯因果链路。" },
                    sourceTag = sourceTag,
                ),
            )
        }
        return out
    }
}
