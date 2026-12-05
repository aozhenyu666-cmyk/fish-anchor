package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.OfflineSeedBank.SeedQuestion

data class QuizImportOutcome(
    val bankName: String,
    val questions: List<SeedQuestion>,
    val skippedCount: Int,
)

/**
 * Pure Kotlin local question-bank importer supporting:
 * 1) JSON arrays or `{"名称": "...", "题目": [...]}` objects (supporting Chinese & English field names).
 * 2) Plain text numbered multiple-choice blocks with either inline answers (`答案：B`) or trailing `参考答案：1.A 2.B ...`.
 */
object LocalQuizImporter {
    private val FENCE_RE = Regex("```(?:json)?\\s*([\\s\\S]*?)\\s*```", RegexOption.IGNORE_CASE)
    private val FULLWIDTH_ALPHA_RE = Regex("[Ａ-Ｈ]")

    fun importQuestions(rawText: String, defaultBankName: String = "用户导入题库"): QuizImportOutcome {
        val text = rawText.trim()
        if (text.isEmpty()) return QuizImportOutcome(defaultBankName, emptyList(), 0)

        val jsonCandidate = FENCE_RE.find(text)?.groupValues?.get(1)?.trim()
            ?: text.takeIf { it.startsWith("{") || it.startsWith("[") }

        if (jsonCandidate != null) {
            val jsonOutcome = parseJsonBank(jsonCandidate, defaultBankName)
            if (jsonOutcome.questions.isNotEmpty()) return jsonOutcome
        }
        return parsePlainTextBank(text, defaultBankName)
    }

    private fun parseJsonBank(json: String, fallbackBank: String): QuizImportOutcome {
        val parsed = runCatching { AnchorJson.parse(json) }.getOrNull() ?: return QuizImportOutcome(fallbackBank, emptyList(), 0)
        var bankName = fallbackBank
        val items: List<*> = when (parsed) {
            is List<*> -> parsed
            is Map<*, *> -> {
                bankName = ((parsed["名称"] ?: parsed["name"] ?: parsed["title"]) as? String)?.trim().orEmpty().ifBlank { fallbackBank }
                ((parsed["题目"] ?: parsed["questions"] ?: parsed["items"]) as? List<*>) ?: emptyList<Any?>()
            }
            else -> emptyList<Any?>()
        }

        val out = ArrayList<SeedQuestion>()
        var skipped = 0
        items.forEachIndexed { idx, elem ->
            val m = elem as? Map<*, *> ?: run { skipped++; return@forEachIndexed }
            val stem = ((m["题干"] ?: m["stem"] ?: m["question"] ?: m["title"]) as? String)?.trim().orEmpty()
            val topic = ((m["题型"] ?: m["topic"] ?: m["category"]) as? String)?.trim().orEmpty().ifBlank { "综合练习" }
            val analysis = ((m["解析"] ?: m["analysis"] ?: m["explanation"]) as? String)?.trim().orEmpty()
            val rawAnswer = ((m["答案"] ?: m["answer"] ?: m["ans"]) as? String)?.trim().orEmpty()
            val answer = normalizeAnswerLetter(rawAnswer)

            val options = extractOptionsFromMap(m)
            if (stem.length < 4 || options.size < 2 || answer.isEmpty()) {
                skipped++
                return@forEachIndexed
            }
            val cleanId = ((m["id"] as? String)?.trim()).orEmpty()
                .ifBlank { "imp_${bankName.hashCode().toUInt()}_${idx + 1}_${stem.hashCode().toUInt()}" }
            out.add(
                SeedQuestion(
                    id = cleanId,
                    topic = topic.take(24),
                    stem = stem.take(1200),
                    options = options.take(6),
                    answer = answer,
                    analysis = analysis.ifBlank { "核对题干关键词与选项排除逻辑。" }.take(800),
                ),
            )
        }
        return QuizImportOutcome(bankName, out, skipped)
    }

    private fun extractOptionsFromMap(m: Map<*, *>): List<String> {
        val optRaw = m["选项"] ?: m["options"] ?: m["choices"]
        when (optRaw) {
            is List<*> -> {
                val list = optRaw.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
                    .map { stripOptionPrefix(it) }
                if (list.size >= 2) return list
            }
            is Map<*, *> -> {
                val list = listOf("A", "B", "C", "D", "E", "F").mapNotNull { k ->
                    (optRaw[k] ?: optRaw[k.lowercase()])?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                }
                if (list.size >= 2) return list
            }
        }
        return listOf("A", "B", "C", "D").mapNotNull { k ->
            (m[k] ?: m[k.lowercase()])?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        }
    }

    private fun parsePlainTextBank(raw: String, bankName: String): QuizImportOutcome {
        val trailingAnswers = HashMap<Int, String>()
        val answerSectionIdx = raw.indexOf("参考答案")
        val questionBody = if (answerSectionIdx > 0) {
            val tail = raw.substring(answerSectionIdx)
            Regex("(\\d{1,4})\\s*[.、:：\\s]\\s*([A-Ha-h])").findAll(tail).forEach { m ->
                val num = m.groupValues[1].toIntOrNull()
                if (num != null) trailingAnswers[num] = m.groupValues[2].uppercase()
            }
            raw.substring(0, answerSectionIdx)
        } else raw

        val startRe = Regex("(?m)^\\s*(\\d{1,4})[.、．)\\）]\\s+(.+)$")
        val matches = startRe.findAll(questionBody).toList()
        if (matches.isEmpty()) return QuizImportOutcome(bankName, emptyList(), 0)

        val out = ArrayList<SeedQuestion>()
        var skipped = 0
        for (i in matches.indices) {
            val num = matches[i].groupValues[1].toIntOrNull() ?: continue
            val blockStart = matches[i].range.first
            val blockEnd = if (i + 1 < matches.size) matches[i + 1].range.first else questionBody.length
            val block = questionBody.substring(blockStart, blockEnd).trim()

            val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.isEmpty()) { skipped++; continue }

            val optRe = Regex("^([A-Da-d])\\s*[.、．:：)\\）]\\s*(.+)$")
            val inlineAnsRe = Regex("(?:答案|正确答案)\\s*[:：]?\\s*([A-Da-d])")
            val inlineAnaRe = Regex("(?:解析|解释)\\s*[:：]\\s*(.+)$")

            val stemLines = ArrayList<String>()
            val opts = ArrayList<String>()
            var inlineAns = ""
            var analysis = ""

            for ((idx, line) in lines.withIndex()) {
                val firstStem = if (idx == 0) line.replace(Regex("^\\d{1,4}[.、．)\\）]\\s+"), "") else line
                val ansMatch = inlineAnsRe.find(firstStem)
                if (ansMatch != null && opts.size >= 2) {
                    inlineAns = ansMatch.groupValues[1].uppercase()
                    val anaMatch = inlineAnaRe.find(firstStem)
                    if (anaMatch != null) analysis = anaMatch.groupValues[1].trim()
                    continue
                }
                val optMatch = optRe.matchEntire(firstStem)
                if (optMatch != null) {
                    opts.add(optMatch.groupValues[2].trim())
                } else {
                    val sameLineOpts = splitSameLineOptions(firstStem)
                    if (sameLineOpts.size >= 2) {
                        opts.addAll(sameLineOpts)
                    } else if (opts.isEmpty()) {
                        stemLines.add(firstStem)
                    } else {
                        val anaMatch = inlineAnaRe.find(firstStem)
                        if (anaMatch != null) analysis = anaMatch.groupValues[1].trim()
                    }
                }
            }

            val ans = normalizeAnswerLetter(inlineAns.ifBlank { trailingAnswers[num].orEmpty() })
            val stem = stemLines.joinToString("\n").trim()
            if (stem.length < 4 || opts.size < 2 || ans.isEmpty()) {
                skipped++
            } else {
                out.add(
                    SeedQuestion(
                        id = "txt_${num}_${stem.hashCode().toUInt()}",
                        topic = "导入练习",
                        stem = stem.take(1200),
                        options = opts.take(6),
                        answer = ans,
                        analysis = analysis.ifBlank { "核对题干关键词与选项排除逻辑。" }.take(800),
                    ),
                )
            }
        }
        return QuizImportOutcome(bankName, out, skipped)
    }

    private fun splitSameLineOptions(line: String): List<String> {
        val parts = Regex("(?=[A-D][.、．])").split(line).map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size < 2 || !Regex("^[A-D][.、．]").containsMatchIn(parts.first())) return emptyList()
        return parts.map { stripOptionPrefix(it) }.filter { it.isNotEmpty() }
    }

    private fun stripOptionPrefix(s: String): String =
        s.replace(Regex("^[A-Ha-h][.、．:：)\\）]\\s*"), "").trim()

    private fun normalizeAnswerLetter(raw: String): String {
        val mapped = FULLWIDTH_ALPHA_RE.replace(raw.trim()) { m ->
            ('A' + (m.value[0].code - 'Ａ'.code)).toString()
        }.uppercase()
        return Regex("[A-H]").find(mapped)?.value.orEmpty()
    }
}
