package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Pure JVM V20.0 Document & PDF-Extracted Quiz Parser + Proactive 4-Dept Schedule Engine:
 * - Synthesizes `TomRoush/PdfBox-Android` + `saba1207B/FlashCardQuizApp` multi-format quiz ingestion:
 *   1) Delegates JSON & numbered MCQ parsing to `LocalQuizImporter`;
 *   2) Falls back to `Q:/A:` & `问：/答：` flashcard extraction (auto-packaging crisp 2-choice recall checks);
 *   3) Chunks complex/multi-column PDF text cleanly for LLM API cleanup.
 */
object QuizDocumentParserEngine {
    private val QA_Q_RE = Regex("^(?:Q|Question|问|题目)\\s*[:：]\\s*(.+)$", RegexOption.IGNORE_CASE)
    private val QA_A_RE = Regex("^(?:A|Answer|答|答案|解析)\\s*[:：]\\s*(.+)$", RegexOption.IGNORE_CASE)

    fun parseRawText(rawText: String, defaultBankName: String = "导入文档题库"): QuizImportOutcome {
        val clean = rawText.replace("\uFEFF", "").replace("\r\n", "\n").trim()
        if (clean.isEmpty()) return QuizImportOutcome(defaultBankName, emptyList(), 0, "文本为空")

        val primary = LocalQuizImporter.importQuestions(clean, defaultBankName)
        if (primary.questions.isNotEmpty()) return primary

        val flashcards = parseFlashcardPairs(clean, defaultBankName)
        if (flashcards.isNotEmpty()) {
            return QuizImportOutcome(
                bankName = defaultBankName,
                questions = flashcards,
                skippedCount = 0,
                diagnostic = "识别到 ${flashcards.size} 张 Q:/A: 问答复习卡",
            )
        }

        val mistakeCards = parseMistakeNoteBlocks(clean, defaultBankName)
        return QuizImportOutcome(
            bankName = defaultBankName,
            questions = mistakeCards,
            skippedCount = 0,
            diagnostic = if (mistakeCards.isNotEmpty()) {
                "自动将 ${mistakeCards.size} 段错题/要点笔记转为记忆复习卡"
            } else {
                primary.diagnostic.ifBlank { "未能识别选择题、Q:/A: 问答对或错题要点" }
            },
        )
    }

    fun parseMistakeNoteBlocks(rawText: String, bankName: String = "错题归纳本"): List<OfflineSeedBank.SeedQuestion> {
        val norm = rawText.replace("\r\n", "\n").trim()
        if (norm.length < 12) return emptyList()
        val blocks = norm.split(Regex("(?:\\n\\s*---\\s*\\n|\\n{2,}|(?=^#{1,3}\\s+))", RegexOption.MULTILINE))
            .map { it.replace(Regex("^#{1,4}\\s+"), "").trim() }
            .filter { it.length >= 12 }
        if (blocks.isEmpty()) return emptyList()
        val cueRe = Regex("(?:错因|解析|易错|注意|公式|结论|要点|坑点|辨析|复盘|题干|考点|答案|反例|总结)")
        val out = ArrayList<OfflineSeedBank.SeedQuestion>()
        blocks.forEachIndexed { idx, blk ->
            if (!cueRe.containsMatchIn(blk)) return@forEachIndexed
            val lines = blk.lines().map { it.trim() }.filter { it.isNotEmpty() }
            val title = lines.firstOrNull()?.take(180).orEmpty()
            val detail = if (lines.size > 1) lines.drop(1).joinToString(" ").take(360) else blk.take(360)
            if (title.length < 6) return@forEachIndexed
            out.add(
                OfflineSeedBank.SeedQuestion(
                    id = "mb_${bankName.hashCode().toUInt()}_${idx + 1}_${title.hashCode().toUInt()}",
                    topic = bankName.take(16),
                    stem = "【错题/要点自检】$title\n\n（请先自己口述一遍陷阱条件或公式，再对照下方结论）",
                    options = listOf(
                        "已精准说出核心条件/避坑点",
                        "仍有卡顿或漏条件，标记为错题重刷",
                    ),
                    answer = "A",
                    analysis = detail,
                ),
            )
        }
        return out.take(60)
    }

    fun parseFlashcardPairs(rawText: String, bankName: String = "导入闪卡题库"): List<OfflineSeedBank.SeedQuestion> {
        val out = ArrayList<OfflineSeedBank.SeedQuestion>()
        var curQ: String? = null
        val curA = StringBuilder()

        fun flushPair() {
            val q = curQ?.trim().orEmpty()
            val a = curA.toString().trim()
            if (q.length >= 4 && a.length >= 2) {
                val idx = out.size + 1
                out.add(
                    OfflineSeedBank.SeedQuestion(
                        id = "fc_${bankName.hashCode().toUInt()}_${idx}_${q.hashCode().toUInt()}",
                        topic = bankName.take(16),
                        stem = "$q\n\n（请回想核心结论后再作答：你的思路是否覆盖答案要点？）",
                        options = listOf(
                            "准确记忆：${a.take(90)}",
                            "暂未想起 / 概念混淆，重刷巩固",
                        ),
                        answer = "A",
                        analysis = a.take(400),
                    ),
                )
            }
            curQ = null
            curA.clear()
        }

        for (rawLine in rawText.lines()) {
            val line = rawLine.trim()
                .replace(Regex("^[-*•>]\\s+"), "")
                .replace("**", "")
            if (line.isEmpty()) continue
            val qm = QA_Q_RE.matchEntire(line)
            if (qm != null) {
                flushPair()
                curQ = qm.groupValues[1].trim()
                continue
            }
            val am = QA_A_RE.matchEntire(line)
            if (am != null && curQ != null) {
                if (curA.isNotEmpty()) curA.append(" ")
                curA.append(am.groupValues[1].trim())
                continue
            }
            if (curQ != null && curA.isNotEmpty()) {
                curA.append(" ").append(line)
            }
        }
        flushPair()
        return out
    }

    fun chunkRawTextForApiCleaning(rawText: String, maxChars: Int = 3200): List<String> {
        val normalized = rawText.replace("\r\n", "\n").replace(Regex("\n{3,}"), "\n\n").trim()
        if (normalized.isEmpty()) return emptyList()
        if (normalized.length <= maxChars) return listOf(normalized)

        val chunks = ArrayList<String>()
        var start = 0
        val stepLimit = maxChars.coerceIn(800, 6000)
        while (start < normalized.length) {
            val hardEnd = minOf(start + stepLimit, normalized.length)
            val splitAt = if (hardEnd < normalized.length) {
                val nl = normalized.lastIndexOf('\n', hardEnd)
                if (nl > start + stepLimit / 2) nl + 1 else hardEnd
            } else {
                hardEnd
            }
            chunks.add(normalized.substring(start, splitAt).trim())
            start = splitAt
        }
        return chunks.filter { it.isNotEmpty() }.take(4)
    }
}

/**
 * Pure JVM V20.0 4-Department Proactive Scheduled Dispatcher:
 * Triggers Morning Plan Co-build, 14:30 Inbox/72h Reality Check, and 21:30 Day Audit & Archive automatically.
 */
data class DepartmentSlotDecision(
    val slotKey: String,
    val departmentName: String,
    val forceCardCode: String,
    val promptReason: String,
)

object ProactiveDepartmentScheduleEngine {
    fun decideDueDepartmentSlot(
        hourOfDay: Int,
        minuteOfHour: Int,
        openSlicesCount: Int,
        todayDoneSlots: Int,
        alreadyTriggeredSlots: Set<String>,
    ): DepartmentSlotDecision? {
        val totalMin = hourOfDay * 60 + minuteOfHour
        return when {
            totalMin in (7 * 60)..(11 * 60 + 30) &&
                openSlicesCount == 0 &&
                todayDoneSlots == 0 &&
                "dept_morning_plan" !in alreadyTriggeredSlots -> {
                DepartmentSlotDecision(
                    slotKey = "dept_morning_plan",
                    departmentName = "统筹规划部",
                    forceCardCode = SanctuaryCardKind.GEMINI_PLAN_COBUILD.code,
                    promptReason = "早间零切片空转预警：统筹规划部主动弹窗，立即同 Gemini 定下前 3 块 10m 切片！",
                )
            }
            totalMin in (14 * 60 + 20)..(15 * 60 + 30) &&
                "dept_afternoon_harvest" !in alreadyTriggeredSlots -> {
                DepartmentSlotDecision(
                    slotKey = "dept_afternoon_harvest",
                    departmentName = "信息收集部 · 72h 排雷",
                    forceCardCode = SanctuaryCardKind.ONE_THOUGHT_HARVEST.code,
                    promptReason = "14:30 例行巡检：信息收集部邀请清空碎碎念并核对 72h 现实硬死线。",
                )
            }
            totalMin in (21 * 60)..(22 * 60 + 30) &&
                "dept_evening_audit" !in alreadyTriggeredSlots -> {
                DepartmentSlotDecision(
                    slotKey = "dept_evening_audit",
                    departmentName = "晚间审计 · 四栏汇报部",
                    forceCardCode = SanctuaryCardKind.DAY_JOURNAL_RESULT.code,
                    promptReason = "21:00 晚间审计节点：查看今日客观 4 栏时长并一键把全天结果同步 Gemini。",
                )
            }
            else -> null
        }
    }
}
