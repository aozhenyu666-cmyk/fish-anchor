package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

data class AntiFluffResult(
    val passed: Boolean,
    val scoreHint: Int,
    val reason: String,
)

/**
 * Pure JVM-testable local anti-fluff & anti-evasion gate for forced popup responses and debate rounds:
 * - Blocks short vague clichés and abstract empty slogans ("提高效率/调整状态/认真学习").
 * - Requires substantive character count (`minChars`), diversity against character spam,
 *   logical/causal anchor, concrete domain/number/action anchor, and UsageStats cross-verification.
 */
object AntiFluffValidator {
    private val STRIP_NOISE_RE = Regex("[\\s\\p{Punct}，。！？、；：“”‘’（）【】《》…—·]+")
    private val ANCHOR_CONNECTOR_RE = Regex(
        "(?:[0-9]|因为|所以|前提|反例|如果|那么|但是|然而|区别|否则|先|再|核心|漏洞|步骤|指标|增长率|基期|现期|条件|结论|对比|假设|排除|错在|原因|应该)",
    )
    private val CONCRETE_FACT_ANCHOR_RE = Regex(
        "(?:[0-9]|第[一二三四五六七八九十]|P[0-9]+|资料分析|言语|判断|数量|申论|常识|基期|现期|比重|增长率|倍数|平均数|成语|逻辑|图推|粉笔|华图|Anki|简历|面试|投递|岗位|代码|报错|接口|算法|医院|复诊|病历|社保|缴费|医保|电费|水费|买菜|做饭|快递|洗碗|微信|抖音|B站|小红书|知乎|浏览器|翻开|写完|核对|打卡|错题|笔记|草稿|录音|背诵|视频|刷题|题本|网课)",
        RegexOption.IGNORE_CASE,
    )
    private val STUDY_CLAIM_RE = Regex("(?:刚学完|一直在学|一直在看书|刚做完|刚刷完|认真学了|看了很久书)")

    private val FLUFF_PHRASES = setOf(
        "粗心", "粗心了", "看错了", "忘了", "知道了", "好的", "嗯嗯", "收到", "明白",
        "差不多", "随便", "还好", "挺好的", "一般般", "没问题", "没啥问题", "待会再看",
        "一会做", "有点累", "好累", "不想动", "继续努力", "加油", "复习一下", "认真学习",
        "会注意", "下次注意", "看懂了", "没看清", "忘记了", "不记得",
    )

    private val ABSTRACT_SLOGAN_PHRASES = setOf(
        "提高效率", "认真学习", "好好努力", "调整状态", "抓紧时间", "专心致志",
        "避免走神", "好好看书", "多做题", "多复习", "继续加油", "保持专注",
        "管住自己", "不能拖延", "先这样", "下次一定", "好好准备", "努力备考",
    )
    private val VERIFY_GENERIC_BLUFF_RE = Regex(
        "(?:任务完成|已完成|做好了准备|已经做好了|和AI|跟AI|与AI|进行交流|交流和倾诉|倾诉|汇报情况|学习结束|完成打卡|准备开始|开始学习|准备就绪|状态不错)",
        RegexOption.IGNORE_CASE,
    )

    /**
     * V21.2 Hard-fact anti-bluff detector for 10m verification & API-crash fallback:
     * Rejects empty meta-claims ("任务完成，我已经做好了和 AI 进行交流和倾诉的内容。") when they lack
     * any concrete page number, question count, formula/subject anchor, or physical output action.
     */
    fun detectVerificationBluff(rawInput: String): String? {
        val raw = rawInput.trim()
        if (raw.isEmpty()) return "禁止交白卷：请写出具体页码、题号、公式或错因。"
        val normalized = STRIP_NOISE_RE.replace(raw, "")
        if (normalized in FLUFF_PHRASES || normalized in ABSTRACT_SLOGAN_PHRASES) {
            return "拦截空话口号（「$normalized」不算有效验收）：请写明刚才做对/做错的具体细节。"
        }
        val hasFact = CONCRETE_FACT_ANCHOR_RE.containsMatchIn(raw)
        if (!hasFact) {
            val hint = if (VERIFY_GENERIC_BLUFF_RE.containsMatchIn(raw)) {
                "拦截「交流/已完成」空洞套话：请写明具体页码/题号/公式/错因（如「资料分析P14第3题」或「简历第2段改完」）或直接拍草稿纸！"
            } else {
                "缺少硬事实锚点：请补至少 1 个数字、页码、题型或实物动作（如「P14前5题」「基期公式」「投了3岗」），或页内直拍。"
            }
            return hint
        }
        return null
    }

    fun validate(
        rawInput: String,
        recentSubmissions: Collection<String> = emptyList(),
        minChars: Int = 18,
        requireConcreteFact: Boolean = true,
        todayCoreMin: Int? = null,
        todayDistractionMin: Int? = null,
        offlineStudyDeclared: Boolean = false,
    ): AntiFluffResult {
        val raw = rawInput.trim()
        if (raw.isEmpty()) {
            return AntiFluffResult(false, 0, "禁止交白卷：请写出具体前提、错因对比或可执行动作。")
        }

        val normalized = STRIP_NOISE_RE.replace(raw, "")
        if (normalized in FLUFF_PHRASES || normalized in ABSTRACT_SLOGAN_PHRASES) {
            return AntiFluffResult(false, 10, "拦截空话口号（「$normalized」不算思考）：请改写具体哪一步错、为什么错或改哪个物理步骤。")
        }

        // Strip common fluff & abstract slogan filler tokens before counting substantive content
        var stripped = normalized
        for (phrase in FLUFF_PHRASES) {
            stripped = stripped.replace(phrase, "")
        }
        for (slogan in ABSTRACT_SLOGAN_PHRASES) {
            stripped = stripped.replace(slogan, "")
        }
        val effectiveLen = stripped.length
        if (stripped.length < minChars && normalized.length < minChars + 6) {
            return AntiFluffResult(
                false,
                25,
                "有效思考内容偏短（扣除口号套话后仅 ${stripped.length} 字，需 ≥ $minChars 字）：请补全前提条件、数值例或动作细节。",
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

        // Require at least 1 concrete number / page / exam domain / physical action (Anti-Fluff v2)
        if (requireConcreteFact && minChars >= 12 && !CONCRETE_FACT_ANCHOR_RE.containsMatchIn(raw)) {
            return AntiFluffResult(
                false,
                38,
                "检测到空洞口号/泛泛表态（缺少具体数字、页码、题型或实物动作）：请补至少 1 个硬事实（如「P14第3题/15分钟/基期比重/简历第1段/买菜」）。",
            )
        }

        // Cross-check UsageStats: reject vague "I was studying" claims when phone logged 0m study & >=20m distraction
        if (todayCoreMin != null && todayDistractionMin != null && !offlineStudyDeclared &&
            todayCoreMin == 0 && todayDistractionMin >= 20 && STUDY_CLAIM_RE.containsMatchIn(raw)
        ) {
            return AntiFluffResult(
                false,
                30,
                "账本核对异常：手机记录今日正事+AI 为 0m，而灰区/娱乐已达 ${todayDistractionMin}m。若你在用纸质书或电脑学习，请先勾选「线下纸书/电脑学习」并写出具体页码/题号。",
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

    fun liveReadinessHint(
        rawInput: String,
        minChars: Int = 18,
        requireConcreteFact: Boolean = true,
    ): Pair<Boolean, String> {
        val raw = rawInput.trim()
        if (raw.isEmpty()) {
            return false to "实时校验：0/$minChars 字 · 需含因果词（因为/所以/前提等）+ 具体页码/题型/动作"
        }
        val res = validate(raw, minChars = minChars, requireConcreteFact = requireConcreteFact)
        return if (res.passed) {
            true to "✓ 本地思考门槛已达标（${raw.length} 字 · 含逻辑+硬事实锚点）"
        } else {
            false to "待补齐：${res.reason}"
        }
    }

    const val MAX_STRICT_ATTEMPTS = 2

    fun friendlyAntiDeadlockGuidance(
        baseReason: String,
        attemptRound: Int,
        fallbackTemplate: String = "因为刚才卡在【具体阻碍】，我已完成【第X页/第Y题/某动作】，下一步先做【10m小步】。",
    ): Pair<Boolean, String> {
        if (attemptRound >= MAX_STRICT_ATTEMPTS) {
            return true to "防死锁放行（第 $attemptRound 轮）：已记录你的说明；下次可直接套用「$fallbackTemplate」一次通过。"
        }
        return false to "$baseReason\n💡 参考格式：$fallbackTemplate（再交 1 次仍卡壳将自动放行，不死锁）"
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
