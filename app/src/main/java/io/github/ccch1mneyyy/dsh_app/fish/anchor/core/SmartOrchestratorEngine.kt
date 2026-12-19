package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Smart Orchestrator Engine:
 * - Assembles live multi-source context dossier for every AI call (no blind hardcoded chatter!)
 * - Parses structured executable action proposals returned by the AI chat/dispatcher
 * - Parses structured task card extractions from unified `input_queue` items
 */
data class AiActionProposal(
    val actionType: String, // CREATE_BLOCK | RESCHEDULE_TODAY | LAUNCH_STUDY_APP | START_COGNITIVE_SPAR | ADD_ECHO | DISTILL_OBSIDIAN | HANDOFF_GEMINI_LIVE
    val label: String,
    val payload: Map<String, Any?> = emptyMap(),
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "actionType" to actionType,
        "label" to label,
        "payload" to payload,
    )
}

data class InputQueueRow(
    val id: String,
    val sourceType: String, // "share" | "manual" | "notif" | "mcp" | "obsidian" | "gmail_reserved"
    val rawContent: String,
    val extractedJson: String = "",
    val targetDayKey: String = "",
    val status: String = "pending", // "pending" | "triaged" | "converted" | "dismissed"
    val createdMs: Long = 0L,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "id" to id,
        "sourceType" to sourceType,
        "rawContent" to rawContent,
        "extractedJson" to extractedJson,
        "targetDayKey" to targetDayKey,
        "status" to status,
        "createdMs" to createdMs,
    )
}

data class ExtractedTaskCard(
    val title: String,
    val projectTag: String,
    val dayKey: String,
    val expectedMin: Int,
    val acceptanceCriteria: String,
    val assumedRisk: String,
    val targetPkg: String,
    val tags: List<String>,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "title" to title,
        "projectTag" to projectTag,
        "dayKey" to dayKey,
        "expectedMin" to expectedMin,
        "acceptanceCriteria" to acceptanceCriteria,
        "assumedRisk" to assumedRisk,
        "targetPkg" to targetPkg,
        "tags" to tags,
    )
}

object SmartOrchestratorEngine {
    val ALLOWED_ACTIONS = setOf(
        "CREATE_BLOCK",
        "RESCHEDULE_TODAY",
        "LAUNCH_STUDY_APP",
        "START_COGNITIVE_SPAR",
        "ADD_ECHO",
        "DISTILL_OBSIDIAN",
        "HANDOFF_GEMINI_LIVE",
    )

    fun buildLiveContextDossier(
        dayKey: String,
        dayMode: DayModeSnapshot,
        blocks: List<ScheduleBlockRow>,
        studyMinToday: Int,
        entMinToday: Int,
        bankMin: Int,
        openEchoes: List<EchoQueueItem>,
        pendingQueueCount: Int,
        recentRelatedNotes: List<ObsidianIndexRow>,
        recentTuningNote: String,
        policy: RuntimePolicyConfig,
    ): String = buildString {
        appendLine("【伴生实时全量上下文 · $dayKey】")
        appendLine("状态：${dayMode.modeLabel} / ${dayMode.windowLabel} | 时间银行：${bankMin}m | 今日专注：${studyMinToday}m | 今日娱乐：${entMinToday}m | 配置 v${policy.version}")
        appendLine("待处理输入队列：${pendingQueueCount} 条 | 默认单块：${policy.defaultBlockMin}m")
        if (blocks.isNotEmpty()) {
            appendLine("今日时段（${blocks.size} 块）：")
            blocks.take(8).forEach { b ->
                appendLine("  - [${b.timeRangeLabel()} · ${b.status.label}] ${b.title}（预期${b.expectedMin}m / 实际${b.actualMin}m）${if (b.missReason.isNotBlank()) " 延因:${b.missReason}" else ""}")
            }
        } else {
            appendLine("今日时段：暂未排期，建议先建 1 个 20m 具体原子块。")
        }
        if (openEchoes.isNotEmpty()) {
            appendLine(EchoQueueEngine.formatPromptContext(openEchoes.take(3)))
        }
        if (recentRelatedNotes.isNotEmpty()) {
            appendLine("关联历史笔记：")
            recentRelatedNotes.take(3).forEach { n ->
                appendLine("  - 《${n.title}》(${n.projectTag}): ${n.summarySnippet.take(70)}")
            }
        }
        if (recentTuningNote.isNotBlank()) {
            appendLine("近期偏差调优：$recentTuningNote")
        }
    }.trim()

    fun parseExtractedTaskJson(rawJson: String, fallbackRawText: String, defaultDayKey: String): ExtractedTaskCard {
        val cleaned = rawJson.trim()
            .removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        val m = runCatching { AnchorJson.parse(cleaned) as? Map<*, *> }.getOrNull()
        val title = (m?.get("title") as? String)?.trim().orEmpty()
            .ifBlank { fallbackRawText.trim().take(30).ifBlank { "待细化行动项" } }
        val proj = (m?.get("projectTag") as? String)?.trim().orEmpty().ifBlank { "主线" }
        val day = (m?.get("dayKey") as? String)?.trim().orEmpty().ifBlank { defaultDayKey }
        val min = ((m?.get("expectedMin") as? Number)?.toInt() ?: 25).coerceIn(10, 60)
        val accept = (m?.get("acceptanceCriteria") as? String)?.trim().orEmpty()
            .ifBlank { "完成可核验的 1 份结果并留记录" }
        val risk = (m?.get("assumedRisk") as? String)?.trim().orEmpty()
            .ifBlank { "手机消息或无边界浏览打断" }
        val pkg = (m?.get("targetPkg") as? String)?.trim().orEmpty()
        val tags = (m?.get("tags") as? List<*>)?.mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotEmpty) }.orEmpty()
            .ifEmpty { listOf(proj) }
        return ExtractedTaskCard(title, proj, day, min, accept, risk, pkg, tags)
    }

    fun parseActionProposals(rawText: String): List<AiActionProposal> {
        val start = rawText.indexOf("```json")
        val candidate = if (start >= 0) {
            val end = rawText.indexOf("```", start + 7)
            if (end > start) rawText.substring(start + 7, end).trim() else ""
        } else {
            val b = rawText.indexOf('[')
            val e = rawText.lastIndexOf(']')
            if (b >= 0 && e > b) rawText.substring(b, e + 1) else ""
        }
        if (candidate.isBlank()) return emptyList()
        val parsed = runCatching { AnchorJson.parse(candidate) }.getOrNull()
        val list = when (parsed) {
            is Map<*, *> -> (parsed["actions"] as? List<*>) ?: emptyList<Any?>()
            is List<*> -> parsed
            else -> emptyList()
        }
        return list.mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            val type = (m["actionType"] ?: m["type"])?.toString()?.trim()?.uppercase().orEmpty()
            if (type !in ALLOWED_ACTIONS) return@mapNotNull null
            val label = (m["label"] ?: m["title"])?.toString()?.trim().orEmpty().ifBlank { type }
            val payload = (m["payload"] as? Map<*, *>)?.entries?.associate { (k, v) -> k.toString() to v }.orEmpty()
            AiActionProposal(type, label, payload)
        }.take(4)
    }
}
