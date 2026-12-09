package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import kotlin.math.roundToInt

/**
 * V17.0.0 DeepSeek 官方多模态参谋全链路引擎 & 功能死绑物理动效遥测计算器 —— 纯 JVM 无 Android 依赖。
 *
 * 1. 宪法防顺从红线 (Constitutional Guardrails)：
 *    永久吊销 API 对黑名单、白名单、防线条例与绕过验收金库批放风的写权限；
 *    API 仅可在允许集合内做「有界降阶 / 免口令编译 / 多模态反套话验收 / 碎片分拣 / 基准率周排程」。
 * 2. 静态冻结系统提示词 (KV-Cache Prefix Friendly)：
 *    所有 SYS_* 提示词零动态变量，最大化命中 DeepSeek 官方前缀硬盘缓存（省费+降延迟）。
 * 3. 功能死绑物理动效遥测 (Zero-Decoration Physical Kinetics)：
 *    所有 UI 动画只驱动自真实物理量：Live 90s 静音心跳窗、8s 退出抓回、蓄能液位槽、机械三连锁扣、24h 真实像素色带。
 */

data class SanctuaryNegotiationOutcome(
    val action: String, // "downscale" | "swap" | "emergency_sub" | "reject"
    val anchor12: String,
    val minutes: Int,
    val reason: String,
    val fromApi: Boolean,
)

data class CompiledHarvestSlice(
    val title: String,
    val durationMin: Int,
    val proofSpec: String,
)

data class CompiledHarvestBundle(
    val summary: String,
    val slices: List<CompiledHarvestSlice>,
    val weekOneThing: String,
    val deadline72h: String,
    val breakpoint10s: String,
    val fromApi: Boolean,
)

data class MultimodalVerifyOutcome(
    val passed: Boolean,
    val score: Int,
    val critique: String,
    val followUpQuestion: String,
    val sparkQuiz: OfflineSeedBank.SeedQuestion?,
    val visionUsed: Boolean,
    val fromApi: Boolean,
)

data class FragmentTriageOutcome(
    val department: String, // "study" | "work" | "real_life" | "thought"
    val isRisk72h: Boolean,
    val firstStep: String,
    val cleanSummary: String,
)

data class HorizonDigestOutcome(
    val daySummary60: String,
    val tomorrowFirst10s: String,
    val weekWin: String,
    val weekBlocker: String,
    val weekPlanByDay: Map<String, String>,
)

data class KineticTelemetrySnapshot(
    val liveKeepaliveRemSec: Int,
    val liveKeepaliveWarn: Boolean,
    val liveOfflineSec: Int,
    val liveGraceSec: Int,
    val quotaFluidPct: Int,
    val latchTimeWallOk: Boolean,
    val latchFreshPicOk: Boolean,
    val latchDeepSeekReady: Boolean,
    val ribbonStudyPct: Int,
    val ribbonAiPct: Int,
    val ribbonGreyPct: Int,
    val ribbonEntPct: Int,
)

object DeepSeekBudgetGuard {
    const val DEFAULT_DAILY_CAP = 80
    const val CIRCUIT_BREAKER_FAILS = 3
    const val CIRCUIT_COOLDOWN_MS = 10 * 60_000L

    fun canDispatch(
        callsToday: Int,
        dailyCap: Int,
        consecutiveFails: Int,
        circuitOpenUntilMs: Long,
        nowMs: Long,
    ): Pair<Boolean, String> {
        if (circuitOpenUntilMs > nowMs && consecutiveFails >= CIRCUIT_BREAKER_FAILS) {
            val remSec = ((circuitOpenUntilMs - nowMs + 999L) / 1000L).toInt().coerceAtLeast(1)
            return false to "DS 熔断冷却中（余 ${remSec}s，已自动由离线内核接管）"
        }
        val cap = dailyCap.coerceAtLeast(10)
        if (callsToday >= cap) {
            return false to "已达今日 DeepSeek 预算上限 ($callsToday/$cap 次)，已切换离线引擎防超额"
        }
        return true to "DS 通道就绪"
    }

    /**
     * 估算单次调用成本（单位：毫人民币，1 = ¥0.001），用于驾驶舱透明账本展示。
     */
    fun estimateMilliCny(promptChars: Int, completionChars: Int): Int {
        val estInputTok = (promptChars.coerceAtLeast(0) * 0.75).roundToInt()
        val estOutputTok = (completionChars.coerceAtLeast(0) * 0.75).roundToInt()
        // 按 DeepSeek 官方约 ¥2/1M in (缓存命中 ¥0.2) & ¥8/1M out 的保守中值折算毫元
        val microCny = estInputTok * 2 + estOutputTok * 8
        return ((microCny + 999) / 1000).coerceAtLeast(1)
    }
}

object KineticTelemetryCalculator {
    fun compute(
        liveOnline: Boolean,
        lastHeartbeatWallMs: Long,
        offlineSec: Int,
        liveGraceSec: Int,
        verifiedSlotsToday: Int,
        dailyTargetSlots: Int,
        breakBankMin: Int,
        latchTimeWallOk: Boolean,
        latchFreshPicOk: Boolean,
        latchDeepSeekReady: Boolean,
        studyMin: Int,
        aiMin: Int,
        greyMin: Int,
        entMin: Int,
        nowMs: Long,
    ): KineticTelemetrySnapshot {
        val remSec = if (liveOnline) {
            val base = if (lastHeartbeatWallMs in 1L..nowMs) lastHeartbeatWallMs else nowMs
            val elapsed = ((nowMs - base) / 1000L).toInt().coerceIn(0, 90)
            (90 - elapsed).coerceIn(0, 90)
        } else {
            0
        }
        val warn = liveOnline && remSec <= 15

        val target = dailyTargetSlots.coerceAtLeast(1)
        val slotPct = ((verifiedSlotsToday.coerceAtLeast(0) * 100f) / target).roundToInt()
        val bankBonus = (breakBankMin.coerceAtLeast(0) * 2).coerceAtMost(25)
        val fluidPct = (slotPct + (if (slotPct < 100) bankBonus / 2 else 0)).coerceIn(0, 100)

        val s = studyMin.coerceAtLeast(0)
        val a = aiMin.coerceAtLeast(0)
        val g = greyMin.coerceAtLeast(0)
        val e = entMin.coerceAtLeast(0)
        val total = s + a + g + e
        val rStudy: Int
        val rAi: Int
        val rGrey: Int
        val rEnt: Int
        if (total <= 0) {
            rStudy = 0
            rAi = 0
            rGrey = 0
            rEnt = 0
        } else {
            rStudy = (s * 100) / total
            rAi = (a * 100) / total
            rGrey = (g * 100) / total
            rEnt = (100 - rStudy - rAi - rGrey).coerceAtLeast(0)
        }

        return KineticTelemetrySnapshot(
            liveKeepaliveRemSec = remSec,
            liveKeepaliveWarn = warn,
            liveOfflineSec = offlineSec.coerceAtLeast(0),
            liveGraceSec = liveGraceSec.coerceIn(5, 30),
            quotaFluidPct = fluidPct,
            latchTimeWallOk = latchTimeWallOk,
            latchFreshPicOk = latchFreshPicOk,
            latchDeepSeekReady = latchDeepSeekReady,
            ribbonStudyPct = rStudy,
            ribbonAiPct = rAi,
            ribbonGreyPct = rGrey,
            ribbonEntPct = rEnt,
        )
    }
}

object DeepSeekCounselEngine {
    // 静态冻结系统提示词 —— 严格含 "JSON" 字样且不含动态参数，确保持续命中 DeepSeek 官方 KV 缓存
    const val SYS_SANCTUARY_NEGOTIATE =
        "你是个人专注系统的低阻力调度参谋，仅输出严格 JSON。绝不批准刷手机/娱乐/解冻，只允许在 downscale(降阶为10-15分钟极简物理起手)、swap(切换当前更易下手的积木)、emergency_sub(突发急事置换并留后续回执)、reject(拒绝顺从并重申10分钟物理动作) 四者中选一。" +
            "JSON Schema: {\"action\":\"downscale|swap|emergency_sub|reject\",\"anchor12\":\"<=14字精确物理动作\",\"minutes\":10,\"reason\":\"<=30字冷峻原因\"}"

    const val SYS_HARVEST_COMPILER =
        "你是结构化规划编译器，只输出严格 JSON。从用户与外脑的自然对话中提取可直接落库的结构，不准编造未提及的任务。" +
            "JSON Schema: {\"summary\":\"<=30字总结\",\"weekOneThing\":\"本周唯一头等大事(无则空字符串)\",\"deadline72h\":\"72h硬死线事项(无则空)\",\"breakpoint10s\":\"此刻10秒续接断点\",\"slices\":[{\"title\":\"<=18字动作\",\"durationMin\":15,\"proofSpec\":\"<=16字验收点\"}]}"

    const val SYS_MULTIMODAL_VERIFY =
        "你是反套话学习验收裁判兼出题秘书，只输出严格 JSON。若附图可见草稿/做题/笔记或口述有具体题型数字推导，判 passed=true 并结合其刚学知识点顺手出 1 道 10 秒可做的单选变式题(sparkQuiz)；仅当纯空话/敷衍打混才判 passed=false 并追问 1 个精确反例。" +
            "JSON Schema: {\"passed\":true,\"score\":85,\"critique\":\"<=28字点评\",\"followUpQuestion\":\"未过关时的精确追问(过关则空)\",\"sparkQuiz\":{\"topic\":\"<=10字\",\"stem\":\"<=60字题干\",\"options\":[\"A选项\",\"B选项\",\"C选项\",\"D选项\"],\"answer\":\"A\",\"analysis\":\"<=35字解析\"}}"

    const val SYS_FRAGMENT_TRIAGE =
        "你是信息收集部分拣员，只输出严格 JSON。识别一条随手记归属部门及是否包含未来72小时内的现实硬死线（如考试/报名/面试/就医/缴费）。" +
            "JSON Schema: {\"department\":\"study|work|real_life|thought\",\"isRisk72h\":false,\"firstStep\":\"2分钟物理起手\",\"cleanSummary\":\"<=24字规整摘要\"}"

    const val SYS_HORIZON_DIGEST =
        "你是严格锚定历史真实数据的长短期收敛外骨骼，只输出严格 JSON。绝不可给用户排超过其近7天真实日均槽数 120% 的幻想计划。" +
            "JSON Schema: {\"daySummary60\":\"<=55字实证小结\",\"tomorrowFirst10s\":\"明早坐桌前前10秒第一物理动作\",\"weekWin\":\"本周已稳住的赢面\",\"weekBlocker\":\"头号漏电阻塞点\",\"weekPlanByDay\":{\"YYYY-MM-DD\":\"<=18字单日微目标\"}}"

    fun isToolBlockedByConstitution(call: AgentToolCall): String? {
        return when (call.tool) {
            AgentToolType.APPROVE_BREAK_PASS ->
                "🛡️ 宪法红线拦截：API 无权绕过验收金库直接批准放风"
            AgentToolType.UPDATE_GOVERNANCE_RULE ->
                "🛡️ 宪法红线拦截：API 无权篡改本地防线纪律参数"
            AgentToolType.UPDATE_APP_LIST -> {
                val target = call.appListTarget.trim().lowercase()
                if (target == "blacklist_remove" || target == "safe_add") {
                    "🛡️ 宪法红线拦截：API 无权移除娱乐黑名单或擅加第0层免锁"
                } else {
                    null
                }
            }
            else -> null
        }
    }

    fun parseNegotiationOutcome(rawJson: String, fallbackAnchor: String): SanctuaryNegotiationOutcome {
        val m = runCatching { AnchorJson.parse(AgentProtocol.extractJsonObject(rawJson)) as? Map<*, *> }.getOrNull()
            ?: return SanctuaryNegotiationOutcome(
                action = "downscale",
                anchor12 = fallbackAnchor.take(14).ifBlank { "翻开第1页做10分钟" },
                minutes = 10,
                reason = "已切为最低阻力 10 分钟物理起手",
                fromApi = false,
            )
        val rawAct = (m["action"] as? String).orEmpty().trim().lowercase()
        val act = when (rawAct) {
            "downscale", "swap", "emergency_sub", "reject" -> rawAct
            else -> "reject"
        }
        val anchorRaw = (m["anchor12"] as? String).orEmpty().trim().take(16)
        val anchor = anchorRaw.ifBlank { fallbackAnchor.take(14).ifBlank { "先做第1步10分钟" } }
        val mins = ((m["minutes"] as? Number)?.toInt() ?: 10).coerceIn(10, 25)
        val reason = (m["reason"] as? String).orEmpty().trim().take(40)
            .ifBlank { if (act == "reject") "不可靠耍嘴绕过锁机，先转 10 分钟" else "已降阶为可立刻动手的微动作" }
        return SanctuaryNegotiationOutcome(
            action = act,
            anchor12 = anchor,
            minutes = if (act == "reject") 10 else mins,
            reason = reason,
            fromApi = true,
        )
    }

    fun parseCompiledHarvest(rawJson: String): CompiledHarvestBundle? {
        val m = runCatching { AnchorJson.parse(AgentProtocol.extractJsonObject(rawJson)) as? Map<*, *> }.getOrNull()
            ?: return null
        val summary = (m["summary"] as? String).orEmpty().trim().take(60)
        val weekOne = (m["weekOneThing"] as? String).orEmpty().trim().take(50)
        val deadline72 = (m["deadline72h"] as? String).orEmpty().trim().take(60)
        val bp = (m["breakpoint10s"] as? String).orEmpty().trim().take(60)
        val rawSlices = (m["slices"] as? List<*>).orEmpty()
        val slices = rawSlices.mapNotNull { item ->
            val sm = item as? Map<*, *> ?: return@mapNotNull null
            val title = (sm["title"] as? String).orEmpty().trim().take(28)
            if (title.isEmpty()) return@mapNotNull null
            val dur = ((sm["durationMin"] as? Number)?.toInt() ?: 15).coerceIn(10, 25)
            val proof = (sm["proofSpec"] as? String).orEmpty().trim().take(30).ifBlank { "完槽拍照或口述验收" }
            CompiledHarvestSlice(title = title, durationMin = dur, proofSpec = proof)
        }.take(5)
        if (slices.isEmpty() && weekOne.isEmpty() && deadline72.isEmpty() && bp.isEmpty()) {
            return null
        }
        return CompiledHarvestBundle(
            summary = summary.ifBlank { "已提炼 ${slices.size} 块动作切片" },
            slices = slices,
            weekOneThing = weekOne,
            deadline72h = deadline72,
            breakpoint10s = bp,
            fromApi = true,
        )
    }

    fun encodeCompiledHarvest(b: CompiledHarvestBundle): String {
        return AnchorJson.encode(
            linkedMapOf(
                "summary" to b.summary,
                "weekOneThing" to b.weekOneThing,
                "deadline72h" to b.deadline72h,
                "breakpoint10s" to b.breakpoint10s,
                "fromApi" to b.fromApi,
                "slices" to b.slices.map {
                    linkedMapOf(
                        "title" to it.title,
                        "durationMin" to it.durationMin,
                        "proofSpec" to it.proofSpec,
                    )
                },
            ),
        )
    }

    fun decodeCompiledHarvest(json: String?): CompiledHarvestBundle? {
        if (json.isNullOrBlank()) return null
        val m = runCatching { AnchorJson.parse(json) as? Map<*, *> }.getOrNull() ?: return null
        val rawSlices = (m["slices"] as? List<*>).orEmpty().mapNotNull { item ->
            val sm = item as? Map<*, *> ?: return@mapNotNull null
            val title = (sm["title"] as? String).orEmpty().trim()
            if (title.isEmpty()) return@mapNotNull null
            CompiledHarvestSlice(
                title = title,
                durationMin = ((sm["durationMin"] as? Number)?.toInt() ?: 15).coerceIn(10, 25),
                proofSpec = (sm["proofSpec"] as? String).orEmpty(),
            )
        }
        return CompiledHarvestBundle(
            summary = (m["summary"] as? String).orEmpty(),
            slices = rawSlices,
            weekOneThing = (m["weekOneThing"] as? String).orEmpty(),
            deadline72h = (m["deadline72h"] as? String).orEmpty(),
            breakpoint10s = (m["breakpoint10s"] as? String).orEmpty(),
            fromApi = (m["fromApi"] as? Boolean) ?: true,
        )
    }

    fun parseMultimodalVerifyOutcome(
        rawJson: String,
        visionUsed: Boolean,
        idSeed: Long = System.currentTimeMillis(),
    ): MultimodalVerifyOutcome? {
        val m = runCatching { AnchorJson.parse(AgentProtocol.extractJsonObject(rawJson)) as? Map<*, *> }.getOrNull()
            ?: return null
        val score = ((m["score"] as? Number)?.toInt() ?: 75).coerceIn(0, 100)
        val passed = ((m["passed"] as? Boolean) ?: (score >= 70)) && score >= 65
        val critique = (m["critique"] as? String).orEmpty().trim().take(80).ifBlank { "已完成核验" }
        val followUp = (m["followUpQuestion"] as? String).orEmpty().trim().take(80)

        var sparkQuiz: OfflineSeedBank.SeedQuestion? = null
        val qm = m["sparkQuiz"] as? Map<*, *>
        if (qm != null) {
            val stem = (qm["stem"] as? String).orEmpty().trim().take(120)
            val opts = (qm["options"] as? List<*>)?.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }.orEmpty()
            val ansChar = (qm["answer"] as? String).orEmpty().trim().uppercase().firstOrNull() ?: 'A'
            val validAns = if (ansChar in 'A'..'D') ansChar.toString() else "A"
            if (stem.length >= 6 && opts.size >= 2) {
                sparkQuiz = OfflineSeedBank.SeedQuestion(
                    id = "ds_spark_$idSeed",
                    topic = (qm["topic"] as? String).orEmpty().trim().take(16).ifBlank { "实时变式" },
                    stem = stem,
                    options = opts.take(4),
                    answer = validAns,
                    analysis = (qm["analysis"] as? String).orEmpty().trim().take(100).ifBlank { critique },
                )
            }
        }
        return MultimodalVerifyOutcome(
            passed = passed,
            score = score,
            critique = critique,
            followUpQuestion = followUp,
            sparkQuiz = sparkQuiz,
            visionUsed = visionUsed,
            fromApi = true,
        )
    }

    fun parseFragmentTriage(rawJson: String): FragmentTriageOutcome? {
        val m = runCatching { AnchorJson.parse(AgentProtocol.extractJsonObject(rawJson)) as? Map<*, *> }.getOrNull()
            ?: return null
        val deptRaw = (m["department"] as? String).orEmpty().trim().lowercase()
        val dept = if (deptRaw in setOf("study", "work", "real_life", "thought")) deptRaw else "thought"
        val risk = (m["isRisk72h"] as? Boolean) ?: (dept == "real_life")
        val firstStep = (m["firstStep"] as? String).orEmpty().trim().take(40)
        val summary = (m["cleanSummary"] as? String).orEmpty().trim().take(48)
        if (summary.isEmpty() && firstStep.isEmpty()) return null
        return FragmentTriageOutcome(
            department = dept,
            isRisk72h = risk,
            firstStep = firstStep,
            cleanSummary = summary,
        )
    }

    fun parseHorizonDigest(rawJson: String): HorizonDigestOutcome? {
        val m = runCatching { AnchorJson.parse(AgentProtocol.extractJsonObject(rawJson)) as? Map<*, *> }.getOrNull()
            ?: return null
        val daySum = (m["daySummary60"] as? String).orEmpty().trim().take(100)
        val tomorrow10s = (m["tomorrowFirst10s"] as? String).orEmpty().trim().take(60)
        val win = (m["weekWin"] as? String).orEmpty().trim().take(60)
        val blk = (m["weekBlocker"] as? String).orEmpty().trim().take(60)
        val dayMap = linkedMapOf<String, String>()
        val rawMap = m["weekPlanByDay"] as? Map<*, *>
        if (rawMap != null) {
            for ((k, v) in rawMap) {
                val dk = (k as? String).orEmpty().trim()
                val dv = (v as? String).orEmpty().trim().take(36)
                if (dk.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) && dv.isNotEmpty()) {
                    dayMap[dk] = dv
                }
            }
        }
        if (daySum.isEmpty() && tomorrow10s.isEmpty() && dayMap.isEmpty()) return null
        return HorizonDigestOutcome(
            daySummary60 = daySum,
            tomorrowFirst10s = tomorrow10s,
            weekWin = win,
            weekBlocker = blk,
            weekPlanByDay = dayMap,
        )
    }
}
