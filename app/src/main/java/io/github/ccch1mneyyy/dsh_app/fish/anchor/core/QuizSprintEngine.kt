package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Pure-JVM 6-question fast-pass quiz sprint engine (N01).
 * Zero 821KB bundled JSON: pulls incrementally from PC `/api/quiz/sync` or Agent2API,
 * backed by 6 tiny reasoning warmup questions (< 2 KB) so it works offline immediately.
 */
data class QuizItem(
    val id: String,
    val track: String,
    val stem: String,
    val options: List<String>,
    val answerIdx: Int,
    val explanation: String = "",
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "id" to id,
        "track" to track,
        "stem" to stem,
        "options" to options,
        "answerIdx" to answerIdx,
        "explanation" to explanation,
    )

    companion object {
        fun fromMap(m: Map<*, *>): QuizItem? {
            val stem = (m["stem"] ?: m["question"] ?: m["prompt"])?.toString()?.trim().orEmpty()
            if (stem.isBlank()) return null
            val opts = (m["options"] as? List<*>)?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }.orEmpty()
            if (opts.size < 2) return null
            val rawAns = m["answerIdx"] ?: m["answer_idx"] ?: m["answer"]
            val idx = when (rawAns) {
                is Number -> rawAns.toInt().coerceIn(0, opts.lastIndex)
                is String -> when (rawAns.trim().uppercase()) {
                    "A" -> 0; "B" -> 1; "C" -> 2; "D" -> 3
                    else -> rawAns.toIntOrNull()?.coerceIn(0, opts.lastIndex) ?: 0
                }
                else -> 0
            }
            val id = (m["id"] ?: m["qid"])?.toString()?.trim()?.ifBlank { "q_${stem.hashCode()}" } ?: "q_${stem.hashCode()}"
            val track = (m["track"] ?: m["category"] ?: "reasoning").toString().trim()
            val exp = (m["explanation"] ?: m["analysis"] ?: "").toString().trim()
            return QuizItem(id, track, stem, opts, idx, exp)
        }
    }
}

data class QuizSprintVerdict(
    val passed: Boolean,
    val solvedCount: Int,
    val wrongCount: Int,
    val accuracyPct: Int,
    val bankAwardMin: Int,
    val summary: String,
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "passed" to passed,
        "solvedCount" to solvedCount,
        "wrongCount" to wrongCount,
        "accuracyPct" to accuracyPct,
        "bankAwardMin" to bankAwardMin,
        "summary" to summary,
    )
}

object QuizSprintEngine {
    const val TARGET_QUESTIONS = 6
    const val MIN_CORRECT_TO_PASS = 4
    const val DAY_AWARD_BANK_MIN = 3

    fun evaluateSprint(
        solvedCount: Int,
        wrongCount: Int,
        nightCurfewNoReward: Boolean,
    ): QuizSprintVerdict {
        val total = (solvedCount + wrongCount).coerceAtLeast(0)
        val acc = if (total == 0) 0 else (solvedCount * 100) / total
        val passed = solvedCount >= MIN_CORRECT_TO_PASS && acc >= 66
        val award = if (passed && !nightCurfewNoReward) DAY_AWARD_BANK_MIN else 0
        val summary = when {
            !passed -> "本轮答对 $solvedCount/$total（需 ≥$MIN_CORRECT_TO_PASS 题且正确率 ≥66%），错题已进 FSRS 队列"
            nightCurfewNoReward -> "夜间收敛期已通过 $solvedCount/$total（计实绩与 FSRS，不发娱乐银行）"
            else -> "6 题快通达标（$solvedCount/$total · ${acc}%），入账 +${award}m 银行，错题已入 FSRS"
        }
        return QuizSprintVerdict(passed, solvedCount, wrongCount, acc, award, summary)
    }

    fun parseQuizPackJson(raw: String): List<QuizItem> {
        val clean = Stage2RubricNormalizer.stripCodeFences(raw)
        val candidate = Stage2RubricNormalizer.extractFirstJson(clean) ?: clean
        val parsed = runCatching { AnchorJson.parse(candidate) }.getOrNull() ?: return emptyList()
        val list: List<*> = when (parsed) {
            is List<*> -> parsed
            is Map<*, *> -> (parsed["items"] as? List<*>) ?: (parsed["questions"] as? List<*>) ?: (parsed["data"] as? List<*>) ?: emptyList<Any?>()
            else -> emptyList<Any?>()
        }
        return list.mapNotNull { (it as? Map<*, *>)?.let(QuizItem::fromMap) }.distinctBy { it.id }
    }

    val BUILTIN_FALLBACK_ITEMS: List<QuizItem> = listOf(
        QuizItem("bi_1", "公考·资料", "基期量已知增长率 r=20%，现期 120，求基期是多少？", listOf("96", "100", "104", "108"), 1, "基期 = 120 / 1.2 = 100。"),
        QuizItem("bi_2", "推演·反事实", "快餐店熟客占 80%，涨价 4 元 vs 暗中减量，哪种长期更损利润？", listOf("明码涨价", "暗中减量", "一样", "只看今日客流"), 1, "熟客复购下，暗中减量破坏信任，流失成本远高于明码涨价。"),
        QuizItem("bi_3", "软工·并发", "Java 中 ConcurrentHashMap 1.8 主要用什么降低锁粒度？", listOf("全局 synchronized", "CAS + 桶头 synchronized", "读写锁全表锁", "ThreadLocal"), 1, "1.8 取消 Segment，改为 CAS + 单链表/红黑树头节点加锁。"),
        QuizItem("bi_4", "推演·基准率", "某工具改了 3 天 UI 仍未推进 1 个真实切片，第一刀该砍哪里？", listOf("继续加功能", "再写一份设计稿", "冻结改工具先跑 1 个 10m 切片", "换新框架"), 2, "工具改造超过 15% 配额就是替代逃避，立刻冻结回到主线产出。"),
        QuizItem("bi_5", "软工·MySQL", "联合索引 (a,b,c) 在哪条查询下无法用到 b 列的索引过滤？", listOf("a=1 AND b=2", "a=1 AND b>2 AND c=3", "a>1 AND b=2", "a=1 ORDER BY b"), 2, "最左前缀遇到范围查询 a>1 后，后续 b 无法再走索引等值定位。"),
        QuizItem("bi_6", "推演·信号", "判断一个人是否真的打算合作，应优先看哪种信息？", listOf("口头承诺会支持", "已付出的不可逆时间或定金", "语气是否热情", "群里发了几个赞"), 1, "口头表态是廉价信号，不可逆成本才是高成本真实信号。"),
    )
}
