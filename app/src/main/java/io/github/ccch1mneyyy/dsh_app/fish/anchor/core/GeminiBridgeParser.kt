package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Lightweight natural-reply harvester ported from legacy `GeminiBridgeParser.kt`.
 * Strips Gemini UI button noise and extracts the latest actionable conclusion without
 * requiring rigid square-bracket markup.
 */
data class ParsedGeminiHarvest(
    val summary: String,
    val fullText: String,
    val suggestedStep: String,
    val fingerprint: String,
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "summary" to summary,
        "fullText" to fullText,
        "suggestedStep" to suggestedStep,
        "fingerprint" to fingerprint,
    )
}

object GeminiBridgeParser {
    private val NOISE_LINE_EXACT = setOf(
        "gemini", "live", "ask gemini", "问问 gemini", "共享屏幕", "停止共享",
        "stop sharing", "分享屏幕", "麦克风", "发送", "复制", "点赞", "点踩",
        "重新生成", "朗读", "暂停", "关闭", "更多", "好", "好的", "收起", "展开",
        "新对话", "设置", "历史记录", "共享", "编辑", "重试", "语音输入",
    )

    private val NOISE_CONTAINS = listOf(
        "正在共享屏幕", "tap to speak", "type a message", "gemini 可能会出错",
        "请核查重要信息", "ask anything", "listening", "speaking", "已复制到剪贴板",
        "ai-generated", "内容由 ai 生成", "长按复制", "轻触即可",
    )

    private val PLACEHOLDER_MARKERS = listOf(
        "(或", "（或", "12字以内", "应用名:", "时长m", "核心避坑结论或新动作", "精确到页码",
    )

    private val TIME_ONLY_RE = Regex("^\\d{1,2}:\\d{2}(\\s*[APap][Mm])?$")
    private val STEP_VERB_RE = Regex("(先|改|写|删|补|查|看|投|发|整理|梳理|列出|打开|复盘|练习|核对|验证|拍|记录).{2,26}")

    fun extractLatestNaturalReply(rawScreenText: String?): ParsedGeminiHarvest? {
        val raw = rawScreenText?.trim().orEmpty()
        if (raw.length < 12) return null
        val cleanLines = raw.split(Regex("[\\r\\n]+"))
            .map { it.trim().trimStart('•', '-', '*', '·', ' ') }
            .filter { line -> isMeaningfulLine(line) }
            .distinct()
        if (cleanLines.isEmpty()) return null

        val candidateLines = cleanLines.takeLast(4)
        val full = candidateLines.joinToString("\n").take(600)
        val best = candidateLines.lastOrNull { it.length >= 12 } ?: candidateLines.joinToString("；")
        val nonWsLen = best.replace(Regex("\\s+"), "").length
        if (nonWsLen < 12) return null

        val summary = best.replace(Regex("\\s+"), " ").trim().take(90)
        val stepMatch = STEP_VERB_RE.find(summary)?.value?.trim()?.take(28)
            ?: summary.take(24)
        val fp = summary.lowercase().replace(Regex("[^\\p{L}\\p{N}]"), "").take(48)
        if (fp.length < 6) return null
        return ParsedGeminiHarvest(
            summary = summary,
            fullText = full,
            suggestedStep = stepMatch,
            fingerprint = "${fp}_${summary.length}",
        )
    }

    private fun isMeaningfulLine(line: String): Boolean {
        if (line.length < 4) return false
        val low = line.lowercase()
        if (low in NOISE_LINE_EXACT) return false
        if (TIME_ONLY_RE.matches(line)) return false
        if (NOISE_CONTAINS.any { low.contains(it) }) return false
        if (PLACEHOLDER_MARKERS.any { line.contains(it, ignoreCase = true) }) return false
        if (line.all { !it.isLetterOrDigit() }) return false
        return true
    }
}
