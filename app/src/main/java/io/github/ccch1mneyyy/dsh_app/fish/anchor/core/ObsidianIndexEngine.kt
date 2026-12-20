package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Pure-JVM Obsidian Markdown indexer, related-note matcher, and safe YAML frontmatter writer.
 * Distilled from main:ObsidianIndexEngine.kt (119L) with zero external dependencies.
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
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "docUri" to docUri,
        "relPath" to relPath,
        "title" to title,
        "tagsCsv" to tagsCsv,
        "projectTag" to projectTag,
        "keywordsText" to keywordsText,
        "summarySnippet" to summarySnippet,
        "updatedMs" to updatedMs,
    )

    companion object {
        fun fromMap(m: Map<*, *>): ObsidianIndexRow? {
            val path = m["relPath"]?.toString()?.trim().orEmpty()
            val title = m["title"]?.toString()?.trim().orEmpty()
            if (path.isEmpty() && title.isEmpty()) return null
            return ObsidianIndexRow(
                docUri = m["docUri"]?.toString().orEmpty(),
                relPath = path,
                title = title.ifBlank { path.substringAfterLast('/').removeSuffix(".md") },
                tagsCsv = m["tagsCsv"]?.toString().orEmpty(),
                projectTag = m["projectTag"]?.toString().orEmpty(),
                keywordsText = m["keywordsText"]?.toString().orEmpty(),
                summarySnippet = m["summarySnippet"]?.toString().orEmpty(),
                updatedMs = (m["updatedMs"] as? Number)?.toLong() ?: 0L,
            )
        }
    }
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
        val bigrams = ArrayList<String>()
        for (tok in raw) {
            if (tok.any { it in '\u4e00'..'\u9fff' } && tok.length > 3) {
                for (i in 0 until tok.length - 1) {
                    bigrams.add(tok.substring(i, i + 2))
                }
            }
        }
        return (raw + bigrams).distinct().take(60)
    }

    fun indexMarkdown(docUri: String, relPath: String, rawText: String, updatedMs: Long): ObsidianIndexRow {
        val text = rawText.replace("\r\n", "\n")
        var body = text
        var fmTitle = ""
        var tagsCsv = ""
        var projectTag = ""
        var summary = ""
        if (text.startsWith("---\n")) {
            val endIdx = text.indexOf("\n---\n", startIndex = 4)
            if (endIdx > 4) {
                val fm = text.substring(4, endIdx)
                body = text.substring(endIdx + 5)
                fm.lineSequence().forEach { line ->
                    val trimmed = line.trim()
                    when {
                        trimmed.startsWith("title:") -> fmTitle = trimmed.removePrefix("title:").trim().trim('"', '\'')
                        trimmed.startsWith("tags:") -> tagsCsv = trimmed.removePrefix("tags:").trim().trim('[', ']')
                        trimmed.startsWith("project:") -> projectTag = trimmed.removePrefix("project:").trim().trim('"', '\'')
                        trimmed.startsWith("summary:") -> summary = trimmed.removePrefix("summary:").trim().trim('"', '\'')
                    }
                }
            }
        }
        val firstH1 = body.lineSequence().firstOrNull { it.trim().startsWith("# ") }
            ?.trim()?.removePrefix("# ")?.trim().orEmpty()
        val fallbackTitle = relPath.substringAfterLast('/').removeSuffix(".md")
        val title = fmTitle.ifBlank { firstH1.ifBlank { fallbackTitle } }
        val snippet = summary.ifBlank {
            body.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") && !it.startsWith("---") }
                .take(3)
                .joinToString(" ")
        }.take(180)
        val keywords = tokenize("$title $tagsCsv $projectTag $snippet").joinToString(" ")
        return ObsidianIndexRow(
            docUri = docUri,
            relPath = relPath,
            title = title,
            tagsCsv = tagsCsv,
            projectTag = projectTag,
            keywordsText = keywords,
            summarySnippet = snippet,
            updatedMs = updatedMs,
        )
    }

    fun findTopRelated(rows: List<ObsidianIndexRow>, queryText: String, limit: Int = 2): List<ObsidianIndexRow> {
        if (rows.isEmpty() || queryText.isBlank()) return emptyList()
        val qTokens = tokenize(queryText).toSet()
        if (qTokens.isEmpty()) return emptyList()
        return rows.map { row ->
            val hay = "${row.title} ${row.tagsCsv} ${row.projectTag} ${row.keywordsText} ${row.summarySnippet}".lowercase()
            var score = 0
            qTokens.forEach { tok ->
                if (row.title.lowercase().contains(tok)) score += 4
                else if (row.tagsCsv.lowercase().contains(tok) || row.projectTag.lowercase().contains(tok)) score += 3
                else if (hay.contains(tok)) score += 1
            }
            row to score
        }
            .filter { it.second > 0 }
            .sortedWith(compareByDescending<Pair<ObsidianIndexRow, Int>> { it.second }.thenByDescending { it.first.updatedMs })
            .take(limit.coerceIn(1, 5))
            .map { it.first }
    }

    fun buildInboxNoteMarkdown(
        title: String,
        category: String,
        tags: List<String>,
        body: String,
        createdIso: String,
    ): String {
        val safeTitle = title.replace("\"", "\\\"").trim()
        val tagList = (tags + "companion-next").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        return buildString {
            appendLine("---")
            appendLine("title: \"$safeTitle\"")
            appendLine("category: $category")
            appendLine("status: pending_overseer")
            appendLine("created: $createdIso")
            appendLine("updated: $createdIso")
            appendLine("tags: [${tagList.joinToString(", ")}]")
            appendLine("sources: [companion-next-v27.1]")
            appendLine("summary: \"${body.replace('\n', ' ').replace("\"", "'").take(100)}\"")
            appendLine("---")
            appendLine()
            appendLine("# $title")
            appendLine()
            appendLine(body.trim())
        }
    }
}
