package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

enum class LedgerCategory(val code: String, val tag: String, val label: String) {
    STUDY("study", "#学习", "学习"),
    WORK("work", "#工作", "工作"),
    THOUGHT("thought", "#思考", "思考"),
    REAL_LIFE("real_life", "#现实事务", "现实"),
    REVIEW("review", "#复盘", "复盘"),
    ;

    companion object {
        fun fromCode(raw: String?): LedgerCategory =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: THOUGHT
    }
}

enum class LedgerEntryType(val code: String, val label: String) {
    VERIFY_10M("verify_10m", "10m硬验收"),
    FRAGMENT("fragment", "碎片想法"),
    LIVE_SESSION("live_session", "Live伴航"),
    QUESTION_ANSWER("question_answer", "追问作答"),
    REAL_TASK("real_task", "现实事务"),
    ;

    companion object {
        fun fromCode(raw: String?): LedgerEntryType =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: FRAGMENT
    }
}

data class LifeLedgerEntry(
    val id: String,
    val day: String,
    val yearMonth: String,
    val year: String,
    val entryType: LedgerEntryType,
    val category: LedgerCategory,
    val title: String,
    val doneSlot: String,
    val thoughtSlot: String,
    val nextSlot: String,
    val screenshotUri: String = "",
    val screenshotAHash: String = "",
    val durationMin: Int = 0,
    val processedByAi: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

data class PeriodLedgerSummary(
    val prefix: String,
    val activeDays: Int,
    val totalVerifyUnits: Int,
    val totalFocusMin: Int,
    val totalFragments: Int,
    val totalQuestionAnswers: Int,
    val countByCategory: Map<LedgerCategory, Int>,
)

data class ProactiveQuestionRow(
    val id: String,
    val questionText: String,
    val source: String,
    val answeredText: String,
    val status: String,
    val createdAt: Long,
    val answeredAt: Long,
)

/**
 * Pure JVM-testable long-term execution collector & Obsidian Markdown serializer.
 * Aggregates daily / monthly / yearly evidence, generates YAML-headed `.md` ledgers,
 * and packs unprocessed fragments for Gemini synthesis + next-day proactive questions.
 */
object LifeLedgerModels {
    private val QUESTION_LINE_RE = Regex("【?主动提问】?\\s*[:：]?\\s*(.+)$", RegexOption.MULTILINE)

    fun parseProactiveQuestionsFromText(rawText: String): List<String> =
        QUESTION_LINE_RE.findAll(rawText)
            .map { it.groupValues[1].trim() }
            .filter { it.length in 5..140 }
            .distinct()
            .take(5)
            .toList()

    fun buildDailyMarkdown(
        day: String,
        entries: List<LifeLedgerEntry>,
        usageSummary: DailyUsageSummary?,
        liveMin: Int,
        studyPackages: Set<String>,
        utilityPackages: Set<String>,
        entertainmentPackages: Set<String>,
        energyModeLabel: String,
    ): String {
        val verifyCount = entries.count { it.entryType == LedgerEntryType.VERIFY_10M }
        val fragCount = entries.count { it.entryType == LedgerEntryType.FRAGMENT || it.thoughtSlot.isNotBlank() }
        val qaCount = entries.count { it.entryType == LedgerEntryType.QUESTION_ANSWER }

        var studyMin = usageSummary?.studyMin ?: 0
        var utilityMin = 0
        var entMin = usageSummary?.entertainmentMin ?: 0
        if (usageSummary != null && usageSummary.topApps.isNotEmpty()) {
            studyMin = usageSummary.topApps.filter { it.pkg in studyPackages }.sumOf { it.foregroundMin }
            utilityMin = usageSummary.topApps.filter { it.pkg in utilityPackages }.sumOf { it.foregroundMin }
            entMin = usageSummary.topApps.filter { it.pkg in entertainmentPackages }.sumOf { it.foregroundMin }
        }

        val tagSet = linkedSetOf("语锚V9", "执行收集器")
        entries.forEach { tagSet.add(it.category.tag.removePrefix("#")) }

        val sb = StringBuilder()
        sb.appendLine("---")
        sb.appendLine("title: \"$day · 语锚长期执行与碎片日志\"")
        sb.appendLine("category: raw_ledger")
        sb.appendLine("status: raw")
        sb.appendLine("created: $day")
        sb.appendLine("updated: $day")
        sb.appendLine("tags:")
        tagSet.forEach { sb.appendLine("  - $it") }
        sb.appendLine("summary: \"完成 ${verifyCount} 格10m硬验收 · Live伴航 ${liveMin}m · 碎片 ${fragCount} 条 · 追问作答 ${qaCount} 条\"")
        sb.appendLine("---")
        sb.appendLine()
        sb.appendLine("# $day · 语锚每日执行与碎片沉淀 ($energyModeLabel)")
        sb.appendLine()
        sb.appendLine("## 一、当日客观投入账本")
        sb.appendLine("| 指标 | 数值 |")
        sb.appendLine("| :--- | :--- |")
        sb.appendLine("| 10 分钟硬验收格数 | **$verifyCount 格** (${verifyCount * 10} 分钟) |")
        sb.appendLine("| Gemini Live 伴航时长 | **${liveMin}m** |")
        sb.appendLine("| 一类学习工作 App 用时 | ${studyMin}m |")
        sb.appendLine("| 二类生活刚需 App 用时 | ${utilityMin}m |")
        sb.appendLine("| 三类纯娱乐 App 用时 | ${entMin}m |")
        sb.appendLine("| 新增碎片 / 追问作答 | ${fragCount} 条 / ${qaCount} 条 |")
        sb.appendLine()

        val verifications = entries.filter { it.entryType == LedgerEntryType.VERIFY_10M }
        sb.appendLine("## 二、10 分钟硬验收流水")
        if (verifications.isEmpty()) {
            sb.appendLine("- 暂无 10m 硬验收记录。")
        } else {
            verifications.forEachIndexed { idx, e ->
                val picMark = if (e.screenshotUri.isNotBlank()) " `[附图]`" else ""
                sb.appendLine("${idx + 1}. **[${e.category.tag}]$picMark ${e.title}**")
                if (e.doneSlot.isNotBlank()) sb.appendLine("   - 推进：${e.doneSlot}")
                if (e.thoughtSlot.isNotBlank()) sb.appendLine("   - 念头/卡点：${e.thoughtSlot}")
                if (e.nextSlot.isNotBlank()) sb.appendLine("   - 下步动作：${e.nextSlot}")
            }
        }
        sb.appendLine()

        val thoughts = entries.filter { it.entryType != LedgerEntryType.VERIFY_10M }
        sb.appendLine("## 三、碎片思考与追问沉淀")
        if (thoughts.isEmpty()) {
            sb.appendLine("- 暂无额外碎片。")
        } else {
            thoughts.forEach { e ->
                sb.appendLine("- **[${e.category.tag} · ${e.entryType.label}]** ${e.title}")
                if (e.doneSlot.isNotBlank()) sb.appendLine("  > ${e.doneSlot}")
            }
        }
        return sb.toString().trim() + "\n"
    }

    fun buildGeminiDigestPrompt(
        periodLabel: String,
        unprocessedEntries: List<LifeLedgerEntry>,
        summary: PeriodLedgerSummary,
    ): String {
        val sb = StringBuilder()
        sb.appendLine("【语锚长期收集器外脑加工包 · $periodLabel】")
        sb.appendLine("- 周期累计：活跃 ${summary.activeDays} 天 | ${summary.totalVerifyUnits} 格 10m 硬验收 | 碎片 ${summary.totalFragments} 条 | 追问作答 ${summary.totalQuestionAnswers} 条")
        sb.appendLine()
        sb.appendLine("以下是我近期留下的原始动作与碎片（可能很散很乱），请帮我：")
        sb.appendLine("1. 帮我合并同类项，提炼出 2~3 条我真正反复卡住的模式或主线进展（用最直白的短句，别写鸡汤）；")
        sb.appendLine("2. 根据我没做完或逃避的点，在回复最后生成 3 个明天会在我手机桌面悬浮主动追问我的尖锐问题，严格按如下格式单独成行：")
        sb.appendLine("【主动提问】你昨天卡在……今天到底有没有查清楚哪一项具体参数？")
        sb.appendLine()
        sb.appendLine("--- 原始流水（共 ${unprocessedEntries.size} 条） ---")
        unprocessedEntries.take(25).forEachIndexed { idx, e ->
            sb.appendLine("${idx + 1}. [${e.day} ${e.category.tag}] ${e.title} | 推进=${e.doneSlot} | 念头=${e.thoughtSlot} | 下步=${e.nextSlot}")
        }
        return sb.toString().trim()
    }
}
