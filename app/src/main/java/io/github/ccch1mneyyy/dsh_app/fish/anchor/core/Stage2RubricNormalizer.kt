package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

data class EvidenceCheckResult(
    val ok: Boolean,
    val reason: String,
)

/**
 * Pure-JVM text normalizer, off-topic/bluff offline validator, tolerant JSON extractor,
 * and plain-Chinese cold judge prompt builder (distilled from Stage2RubricProtocol.kt).
 */
object Stage2RubricNormalizer {
    private val PUNCT_RE = Regex("""[\s\p{P}\p{S}]+""")
    private val CONCRETE_ANCHOR_RE = Regex("""([0-9]|第|页|题|改|写|核|补|提|交|步|完|测|修|行|章|节|组|条|分钟|版|错)""")

    fun normalizeText(raw: String): String =
        PUNCT_RE.replace(raw.lowercase(), "")

    /** Removes copied task title text so users cannot pad length by repeating the title. */
    fun stripTargetEcho(targetTitle: String, userReport: String): String {
        var r = userReport.trim()
        val t = targetTitle.trim()
        if (t.length >= 2) {
            r = r.replace(t, "", ignoreCase = true)
            t.split(Regex("[·\\s\\-_/|]+")).filter { it.length >= 2 }.forEach { part ->
                r = r.replace(part, "", ignoreCase = true)
            }
        }
        return r.trim()
    }

    /** Offline substantive check: NEVER grants free PASS for 12-char filler text. */
    fun validateOfflineSubstantiveEvidence(
        targetTitle: String,
        userReport: String,
        hasFreshScreenshot: Boolean,
    ): EvidenceCheckResult {
        if (hasFreshScreenshot) return EvidenceCheckResult(true, "已附 20 分钟内新鲜截图")
        val stripped = stripTargetEcho(targetTitle, userReport)
        val norm = normalizeText(stripped)
        if (norm.length < 15) {
            return EvidenceCheckResult(false, "离线验收需新鲜截图，或去掉标题后至少 15 个实质字（当前 ${norm.length} 字）")
        }
        if (!CONCRETE_ANCHOR_RE.containsMatchIn(stripped)) {
            return EvidenceCheckResult(false, "请补充具体数字、页码、题号或完成动作，避免空泛总结")
        }
        return EvidenceCheckResult(true, "已包含具体推进锚点")
    }

    fun stripCodeFences(raw: String): String =
        raw.trim()
            .removePrefix("```json")
            .removePrefix("```JSON")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

    fun extractFirstJson(raw: String): String? {
        val clean = stripCodeFences(raw)
        val objStart = clean.indexOf('{')
        val arrStart = clean.indexOf('[')
        val start = when {
            objStart >= 0 && arrStart >= 0 -> minOf(objStart, arrStart)
            objStart >= 0 -> objStart
            arrStart >= 0 -> arrStart
            else -> return null
        }
        val open = clean[start]
        val close = if (open == '{') '}' else ']'
        var depth = 0
        var inStr = false
        var escape = false
        for (i in start until clean.length) {
            val ch = clean[i]
            if (escape) { escape = false; continue }
            if (ch == '\\' && inStr) { escape = true; continue }
            if (ch == '"') { inStr = !inStr; continue }
            if (!inStr) {
                if (ch == open) depth++
                else if (ch == close) {
                    depth--
                    if (depth == 0) return clean.substring(start, i + 1)
                }
            }
        }
        return null
    }

    /** Neutral, plain-Chinese Boss challenge prompt (1-2 sharp logic questions). */
    fun buildBossChallengePrompt(): String = """
        你是严厉但公允的面试官/直属上级（严肃 Boss 验收官）。
        针对用户的本轮提交，只提出 1 个最直击薄弱假设、证据缺口或边界反例的追问（≤40字）。
        不要寒暄、不要表扬、不要长篇解释，直接输出那 1 句追问。
    """.trimIndent()

    /** Neutral, plain-Chinese final verdict system prompt (no English agent boilerplate or tool directives). */
    fun buildColdJudgeSystemPrompt(): String = """
        你是严谨但公平的严肃 Boss 验收官（模拟上班汇报/面试/考场压力）。
        请核对「本轮目标」「用户交付汇报」「Boss 追问及用户作答（如有）」：
        1. 若偏题（如目标是求职/做题却汇报调设置）、纯空话或没顶住追问缺证据，判 RETRY。
        2. 若只是和 AI 聊思路未落到软件/纸笔实物，判 CHAT_ONLY。
        3. 若有真实推进但暴露了 1 个具体盲区/答辩卡壳，判 CONVERGE 并给 5 分钟返工修补动作。
        4. 若顶住追问且有具体交付痕迹或新鲜截图，判 PASS 并提炼 1 句硬口诀与下一步。
        只输出下面 4 行格式中的恰好 1 行：
        [YUMAO_VERDICT|TIER=PASS|RULE=1句口诀|NEXT=下一步具体动作]
        [YUMAO_VERDICT|TIER=CONVERGE|GAP=暴露的1个盲区|FIX_5M=5分钟单点修补]
        [YUMAO_VERDICT|TIER=CHAT_ONLY|TIP=仅停留在讨论的原因|NEXT=立刻落到桌面的第1步]
        [YUMAO_VERDICT|TIER=RETRY|TIP=偏题或缺少硬证据的简短提示]
    """.trimIndent()
}
