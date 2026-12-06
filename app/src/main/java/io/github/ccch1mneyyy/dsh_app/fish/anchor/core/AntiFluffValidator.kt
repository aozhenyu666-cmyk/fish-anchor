package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

data class AntiFluffResult(
    val passed: Boolean,
    val scoreHint: Int,
    val reason: String,
)

/**
 * Pure JVM-testable local anti-fluff & anti-evasion gate for forced popup responses and debate rounds:
 * - Blocks short vague clichés ("粗心", "看错了", "知道了", "差不多", etc.)
 * - Requires substantive character count (`minChars`), diversity against character spam,
 *   concrete reasoning/causal/numeric anchor, and anti-copy-paste 2-gram Jaccard check.
 */
object AntiFluffValidator {
    private val STRIP_NOISE_RE = Regex("[\\s\\p{Punct}，。！？、；：“”‘’（）【】《》…—·]+")
    private val ANCHOR_CONNECTOR_RE = Regex(
        "(?:[0-9]|因为|所以|前提|反例|如果|那么|但是|然而|区别|否则|先|再|核心|漏洞|步骤|指标|增长率|基期|现期|条件|结论|对比|假设|排除|错在|原因|应该)",
    )
    private val FLUFF_PHRASES = setOf(
        "粗心", "粗心了", "看错了", "忘了", "知道了", "好的", "嗯嗯", "收到", "明白",
        "差不多", "随便", "还好", "挺好的", "一般般", "没问题", "没啥问题", "待会再看",
        "一会做", "有点累", "好累", "不想动", "继续努力", "加油", "复习一下", "认真学习",
        "会注意", "下次注意", "看懂了", "没看清", "忘记了", "不记得",
    )

    fun validate(
        rawInput: String,
        recentSubmissions: Collection<String> = emptyList(),
        minChars: Int = 18,
    ): AntiFluffResult {
        val raw = rawInput.trim()
        if (raw.isEmpty()) {
            return AntiFluffResult(false, 0, "禁止交白卷：请写出具体前提、错因对比或可执行动作。")
        }

        val normalized = STRIP_NOISE_RE.replace(raw, "")
        if (normalized in FLUFF_PHRASES) {
            return AntiFluffResult(false, 10, "拦截空话口水话（「$normalized」不算思考）：请改写具体哪一步错、为什么错或改哪个物理步骤。")
        }

        // Remove common fluff filler tokens before counting substantive thinking content
        var stripped = normalized
        for (phrase in FLUFF_PHRASES) {
            stripped = stripped.replace(phrase, "")
        }
        val effectiveLen = maxOf(stripped.length, normalized.length - (normalized.length - stripped.length))
        if (stripped.length < minChars && normalized.length < minChars + 6) {
            return AntiFluffResult(
                false,
                25,
                "有效思考内容偏短（扣除套话后仅 ${stripped.length} 字，需 ≥ $minChars 字）：请补全前提条件、数值例或动作细节。",
            )
        }

        // Block repeated single-character or keyboard-smash spam
        val distinctRatio = normalized.toSet().size.toFloat() / normalized.length.coerceAtLeast(1)
        if (normalized.length >= 10 && distinctRatio < 0.28f) {
            return AntiFluffResult(false, 15, "检测到重复字符灌水（字符丰富度 ${(distinctRatio * 100).toInt()}%），请认真写出有效思路。")
        }

        // Must have at least 1 logical connector, causal word, or concrete numeric/symbol anchor
        if (!ANCHOR_CONNECTOR_RE.containsMatchIn(raw)) {
            return AntiFluffResult(
                false,
                35,
                "缺少逻辑链或具体锚点（如「因为/所以/前提/区别/反例/先…再…」或具体数字页码）：禁止泛泛而谈，请指明因果或具体参数。",
            )
        }

        // Check anti-copy-paste similarity against recent historical submissions
        for (prev in recentSubmissions) {
            val prevNorm = STRIP_NOISE_RE.replace(prev.trim(), "")
            if (prevNorm.length < 10) continue
            val sim = bigramJaccard(normalized, prevNorm)
            if (sim >= 0.72) {
                return AntiFluffResult(
                    false,
                    20,
                    "检测到与近期提交高度雷同（相似度 ${(sim * 100).toInt()}%），禁止复制粘贴过关，请针对本轮问题重新组织思考。",
                )
            }
        }

        val richnessBonus = ((effectiveLen - minChars).coerceIn(0, 40) / 2)
        val anchorCount = ANCHOR_CONNECTOR_RE.findAll(raw).count().coerceIn(1, 5)
        val hintScore = (65 + richnessBonus + anchorCount * 3).coerceIn(68, 95)
        return AntiFluffResult(true, hintScore, "本地反敷衍校验通过")
    }

    fun liveReadinessHint(rawInput: String, minChars: Int = 18): Pair<Boolean, String> {
        val raw = rawInput.trim()
        if (raw.isEmpty()) {
            return false to "实时校验：0/$minChars 字 · 需写出因果/对比词（因为/所以/前提/区别等）或具体数字"
        }
        val res = validate(raw, minChars = minChars)
        return if (res.passed) {
            true to "✓ 本地思考门槛已达标（${raw.length} 字 · 含逻辑/参数锚点）"
        } else {
            false to "待补齐：${res.reason}"
        }
    }

    private fun bigramJaccard(a: String, b: String): Double {
        if (a.length < 2 || b.length < 2) return if (a == b) 1.0 else 0.0
        val setA = (0 until a.length - 1).map { a.substring(it, it + 2) }.toSet()
        val setB = (0 until b.length - 1).map { b.substring(it, it + 2) }.toSet()
        val inter = setA.intersect(setB).size
        val union = setA.union(setB).size
        return if (union == 0) 0.0 else inter.toDouble() / union.toDouble()
    }
}
