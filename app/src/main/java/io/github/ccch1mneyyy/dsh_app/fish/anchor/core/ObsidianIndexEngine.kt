package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Lightweight local Obsidian Index & Markdown Distillation Engine.
 * Supports keyword/tag/project indexing and instant related-knowledge lookup.
 * Strictly zero finance/accounting wording.
 */
data class ObsidianIndexRow(
    val docUri: String,
    val relPath: String,
    val title: String,
    val tagsCsv: String,
    val projectTag: String,
    val keywordsText: String,
    val summarySnippet: String,
    val updatedMs: Long,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "docUri" to docUri,
        "relPath" to relPath,
        "title" to title,
        "tagsCsv" to tagsCsv,
        "projectTag" to projectTag,
        "summarySnippet" to summarySnippet,
        "updatedMs" to updatedMs,
    )
}

object ObsidianIndexEngine {
    private val STOP_WORDS = setOf(
        "的", "了", "和", "是", "在", "我", "有", "就", "不", "人", "都", "一", "一个", "上", "也", "很", "到",
        "说", "要", "去", "你", "会", "着", "没有", "看", "好", "自己", "这", "那", "the", "and", "for", "with",
    )

    fun tokenize(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        val raw = text.lowercase()
            .replace(Regex("[#*,，。！？!?：:；;()（）\\[\\]{}<>\"'·|/\\\\_\\-\\n\\r\\t]+"), " ")
            .split(" ")
            .map { it.trim() }
            .filter { it.length >= 2 && it !in STOP_WORDS }
        val cjkBigrams = ArrayList<String>()
        for (tok in raw) {
            if (tok.any { it in '\u4e00'..'\u9fff' } && tok.length > 4) {
                for (i in 0 until tok.length - 1 step 2) {
                    val sub = tok.substring(i, minOf(i + 2, tok.length))
                    if (sub.length == 2 && sub !in STOP_WORDS) cjkBigrams.add(sub)
                }
            }
        }
        return (raw + cjkBigrams).distinct().take(40)
    }

    fun rankRelated(
        rows: List<ObsidianIndexRow>,
        queryText: String,
        projectTag: String = "",
        limit: Int = 5,
    ): List<ObsidianIndexRow> {
        val tokens = tokenize(queryText)
        val projLow = projectTag.trim().lowercase()
        return rows.mapNotNull { row ->
            val hay = "${row.title} ${row.tagsCsv} ${row.projectTag} ${row.keywordsText} ${row.summarySnippet}".lowercase()
            var score = 0
            for (t in tokens) {
                if (row.title.lowercase().contains(t)) score += 6
                else if (row.tagsCsv.lowercase().contains(t)) score += 5
                else if (hay.contains(t)) score += 2
            }
            if (projLow.isNotEmpty() && row.projectTag.lowercase() == projLow) score += 4
            if (tokens.isEmpty() || score > 0) row to score else null
        }.sortedWith(
            compareByDescending<Pair<ObsidianIndexRow, Int>> { it.second }
                .thenByDescending { it.first.updatedMs },
        ).take(limit.coerceIn(1, 20)).map { it.first }
    }

    fun buildDistilledNoteMarkdown(
        dayKey: String,
        title: String,
        projectTag: String,
        tags: List<String>,
        blocksSummary: List<String>,
        echoes: List<EchoQueueItem>,
        predictionDeltaNote: String,
        reflectionText: String,
    ): String = buildString {
        val tagList = (tags + listOf("companion", "distilled", projectTag.ifBlank { "mainline" })).distinct()
        appendLine("---")
        appendLine("title: \"${title.replace("\"", "'")}\"")
        appendLine("category: companion_distill")
        appendLine("status: pending_overseer")
        appendLine("created: $dayKey")
        appendLine("updated: $dayKey")
        appendLine("project: ${projectTag.ifBlank { "mainline" }}")
        appendLine("tags: [${tagList.joinToString(", ") { "\"$it\"" }}]")
        appendLine("sources: [\"伴生 Android 端本地蒸馏\"]")
        appendLine("summary: \"${predictionDeltaNote.replace("\"", "'").take(120)}\"")
        appendLine("---")
        appendLine()
        appendLine("# $title")
        appendLine()
        appendLine("## 1. 时段推进记录")
        if (blocksSummary.isEmpty()) appendLine("- 今日暂无已归档时段块")
        else blocksSummary.forEach { appendLine("- $it") }
        appendLine()
        appendLine("## 2. 预测—实际偏差")
        appendLine(predictionDeltaNote.ifBlank { "- 待补充晚间对比" })
        appendLine()
        appendLine("## 3. 反思与明日首步")
        appendLine(reflectionText.ifBlank { "- 待写下明日第 1 个 10m 物理动作" })
        appendLine()
        appendLine("## 4. 回响队列（待下次自动注入）")
        if (echoes.isEmpty()) appendLine("- 暂无未消化回响")
        else echoes.forEach {
            appendLine("- [${it.originType}] ${it.correctionRule}")
            if (it.followUpQuestion.isNotBlank()) appendLine("  - 追问：${it.followUpQuestion}")
        }
        appendLine()
        appendLine("> [!question] Overseer 审阅清单")
        appendLine("> - [ ] 今日归因是否直击卡脖子变量？")
        appendLine("> - [ ] 明日第 1 块是否具体到页码/动作/时长？")
    }
}
