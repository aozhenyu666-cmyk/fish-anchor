package io.github.ccch1mneyyy.dsh_app.fish.anchor.core.bio

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorJson
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.Stage2RubricNormalizer

/**
 * General, business-agnostic Case Dossier & Intelligence Triage Engine (pure JVM, zero Android dep).
 * Rolls loose clues, chat discoveries, and Gemini returns into a structured living dossier per process:
 * - knownFacts / openUnknowns / failedPaths / nextCheckpoints
 * - auto-match clues to active processes via bigramDice
 * - RealityCheckAuditor trims bloated Gemini proposals against real 7-day completion baseline.
 */
data class CaseDossier(
    val knownFacts: List<String> = emptyList(),
    val openUnknowns: List<String> = emptyList(),
    val failedPaths: List<String> = emptyList(),
    val nextCheckpoints: List<String> = emptyList(),
    val rawClueCount: Int = 0,
    val lastSynthesizedMs: Long = 0L,
) {
    fun normalized(): CaseDossier = copy(
        knownFacts = cleanList(knownFacts),
        openUnknowns = cleanList(openUnknowns),
        failedPaths = cleanList(failedPaths),
        nextCheckpoints = cleanList(nextCheckpoints),
        rawClueCount = rawClueCount.coerceAtLeast(0),
    )

    fun toMap(): Map<String, Any?> {
        val n = normalized()
        return linkedMapOf(
            "knownFacts" to n.knownFacts,
            "openUnknowns" to n.openUnknowns,
            "failedPaths" to n.failedPaths,
            "nextCheckpoints" to n.nextCheckpoints,
            "rawClueCount" to n.rawClueCount,
            "lastSynthesizedMs" to n.lastSynthesizedMs,
        )
    }

    fun toJson(): String = AnchorJson.encode(toMap())

    fun isEmpty(): Boolean =
        knownFacts.isEmpty() && openUnknowns.isEmpty() && failedPaths.isEmpty() && nextCheckpoints.isEmpty()

    fun toCompactPromptSummary(maxChars: Int = 420): String {
        val n = normalized()
        if (n.isEmpty()) return ""
        val parts = mutableListOf<String>()
        if (n.knownFacts.isNotEmpty()) parts.add("已知事实：${n.knownFacts.take(3).joinToString("；")}")
        if (n.openUnknowns.isNotEmpty()) parts.add("待破黑盒：${n.openUnknowns.take(3).joinToString("；")}")
        if (n.failedPaths.isNotEmpty()) parts.add("已排死路：${n.failedPaths.take(2).joinToString("；")}")
        if (n.nextCheckpoints.isNotEmpty()) parts.add("待验关口：${n.nextCheckpoints.take(2).joinToString("；")}")
        return parts.joinToString("\n").take(maxChars)
    }

    companion object {
        const val MAX_ITEMS_PER_BUCKET = 6
        const val MAX_ITEM_LEN = 110

        private fun cleanList(items: List<String>): List<String> =
            items.map { it.trim().take(MAX_ITEM_LEN) }
                .filter { it.isNotEmpty() }
                .distinct()
                .takeLast(MAX_ITEMS_PER_BUCKET)

        fun fromJson(raw: String?): CaseDossier {
            val s = raw?.trim().orEmpty()
            if (s.isEmpty() || s == "{}") return CaseDossier()
            val m = runCatching { AnchorJson.parse(s) as? Map<*, *> }.getOrNull() ?: return CaseDossier()
            fun strList(key: String, alt: String = ""): List<String> {
                val list = (m[key] ?: if (alt.isNotEmpty()) m[alt] else null) as? List<*> ?: return emptyList()
                return list.mapNotNull { it?.toString()?.trim()?.takeIf { t -> t.isNotEmpty() } }
            }
            return CaseDossier(
                knownFacts = strList("knownFacts", "known_facts"),
                openUnknowns = strList("openUnknowns", "open_unknowns"),
                failedPaths = strList("failedPaths", "failed_paths"),
                nextCheckpoints = strList("nextCheckpoints", "next_checkpoints"),
                rawClueCount = (m["rawClueCount"] as? Number)?.toInt() ?: 0,
                lastSynthesizedMs = (m["lastSynthesizedMs"] as? Number)?.toLong() ?: 0L,
            ).normalized()
        }
    }
}

data class TriageResult(
    val matchedProcessId: String,
    val matchScore: Double,
    val updatedDossier: CaseDossier,
    val category: String, // FACT | UNKNOWN | FAILED_PATH | WAITING
    val detectedWaitingFor: String = "",
)

data class DistilledDossierResult(
    val ok: Boolean,
    val dossier: CaseDossier,
    val waitingFor: String = "",
    val windowRule: String = "",
    val contextTag: String = "",
)

object CaseDossierEngine {
    const val MIN_MATCH_SCORE = 0.16

    private val UNKNOWN_MARKERS = listOf("?", "？", "不确定", "待查", "还没问", "不知道", "核实", "怎么选", "待确认", "未知")
    private val FAILED_MARKERS = listOf("走不通", "被拒", "不行", "作废", "失败", "没戏", "放弃该路", "无效", "已否决", "死路")
    private val WAITING_REGEX = Regex("""(?:等|等待)\s*([^，。；！？,\s]{1,12}?)\s*(?:回复|回信|消息|结果|确认|通知)|已发.*?等\s*([^，。；,\s]{1,12})|等对方""")

    fun classifyClue(rawClue: String): Pair<String, String> {
        val clean = rawClue.trim()
        val wm = WAITING_REGEX.find(clean)
        if (wm != null) {
            val who = wm.groupValues.drop(1).firstOrNull { it.isNotBlank() }?.trim().orEmpty().ifBlank { "对方" }
            return "WAITING" to who
        }
        if (FAILED_MARKERS.any { clean.contains(it, ignoreCase = true) }) return "FAILED_PATH" to ""
        if (UNKNOWN_MARKERS.any { clean.contains(it, ignoreCase = true) }) return "UNKNOWN" to ""
        return "FACT" to ""
    }

    fun triageAndMergeLocal(
        rawClue: String,
        activeNodes: List<ProcessNode>,
        targetProcessId: String = "",
        nowMs: Long = System.currentTimeMillis(),
    ): TriageResult {
        val clean = rawClue.trim().take(240)
        val (category, waitingWho) = classifyClue(clean)
        val target = if (targetProcessId.isNotBlank()) {
            activeNodes.firstOrNull { it.id == targetProcessId }
        } else null

        var bestNode: ProcessNode? = target
        var bestScore = if (target != null) 1.0 else 0.0
        if (bestNode == null && clean.isNotEmpty()) {
            for (node in activeNodes.filter { it.state.isActive }) {
                val d = CaseDossier.fromJson(node.dossierJson)
                val haystack = "${node.title} ${node.exitProofSpec} ${d.toCompactPromptSummary(240)}"
                val score = maxOf(
                    HippocampusEngramEngine.bigramDice(clean, node.title),
                    HippocampusEngramEngine.bigramDice(clean, haystack),
                )
                if (score > bestScore) {
                    bestScore = score
                    bestNode = node
                }
            }
            if (bestScore < MIN_MATCH_SCORE) {
                bestNode = null
            }
        }

        val base = bestNode?.let { CaseDossier.fromJson(it.dossierJson) } ?: CaseDossier()
        if (clean.isEmpty()) {
            return TriageResult(bestNode?.id.orEmpty(), bestScore, base, category, waitingWho)
        }
        val updated = when (category) {
            "UNKNOWN" -> base.copy(openUnknowns = base.openUnknowns + clean)
            "FAILED_PATH" -> base.copy(failedPaths = base.failedPaths + clean)
            "WAITING" -> base.copy(nextCheckpoints = base.nextCheckpoints + clean)
            else -> base.copy(knownFacts = base.knownFacts + clean)
        }.copy(
            rawClueCount = base.rawClueCount + 1,
            lastSynthesizedMs = if (base.lastSynthesizedMs > 0L) base.lastSynthesizedMs else nowMs,
        ).normalized()

        return TriageResult(
            matchedProcessId = bestNode?.id.orEmpty(),
            matchScore = bestScore,
            updatedDossier = updated,
            category = category,
            detectedWaitingFor = waitingWho,
        )
    }

    fun mergeDossier(base: CaseDossier, incoming: CaseDossier, nowMs: Long = System.currentTimeMillis()): CaseDossier =
        CaseDossier(
            knownFacts = base.knownFacts + incoming.knownFacts,
            openUnknowns = base.openUnknowns + incoming.openUnknowns,
            failedPaths = base.failedPaths + incoming.failedPaths,
            nextCheckpoints = base.nextCheckpoints + incoming.nextCheckpoints,
            rawClueCount = maxOf(base.rawClueCount, incoming.rawClueCount),
            lastSynthesizedMs = nowMs,
        ).normalized()

    fun buildDossierDistillPrompt(
        processTitle: String,
        current: CaseDossier,
        recentClues: List<String>,
        activeEdges: List<String>,
    ): List<Map<String, String>> {
        val sys = """你是通用的情报归并器。把零散线索去重蒸馏成简洁结构化事务卷宗。
严格只输出单个合法 JSON 对象：
{"known_facts":["硬事实"],"open_unknowns":["待查黑盒"],"failed_paths":["已走不通的路"],"next_checkpoints":["待验关口或下一步"],"waiting_for":"若在等外部回复填对象短名否则留空","window_rule":"ANYTIME|WORKDAY_DAY|EVENING|WEEKEND","context_tag":"ANY|PHONE_CALL|DESK_PC|OUTDOOR"}
每栏最多 5 条，每条简短实在，禁空话套话。"""
        val usr = buildString {
            appendLine("事务：$processTitle")
            appendLine("现有卷宗：${current.toCompactPromptSummary(500).ifBlank { "暂空" }}")
            if (activeEdges.isNotEmpty()) appendLine("已知事实边：${activeEdges.take(6).joinToString("；")}")
            appendLine("新增线索：")
            recentClues.takeLast(12).forEach { appendLine("- ${it.take(180)}") }
        }.trim()
        return listOf(
            linkedMapOf("role" to "system", "content" to sys),
            linkedMapOf("role" to "user", "content" to usr),
        )
    }

    fun parseDossierDistillJson(raw: String, fallback: CaseDossier, nowMs: Long): DistilledDossierResult {
        val jsonStr = Stage2RubricNormalizer.extractFirstJson(raw.trim()) ?: return DistilledDossierResult(false, fallback)
        val obj = runCatching { AnchorJson.parse(jsonStr) as? Map<*, *> }.getOrNull() ?: return DistilledDossierResult(false, fallback)
        fun listOfStr(k: String): List<String> =
            (obj[k] as? List<*>)?.mapNotNull { it?.toString()?.trim()?.takeIf { t -> t.isNotEmpty() } }.orEmpty()
        val parsed = CaseDossier(
            knownFacts = listOfStr("known_facts").ifEmpty { fallback.knownFacts },
            openUnknowns = listOfStr("open_unknowns").ifEmpty { fallback.openUnknowns },
            failedPaths = listOfStr("failed_paths").ifEmpty { fallback.failedPaths },
            nextCheckpoints = listOfStr("next_checkpoints").ifEmpty { fallback.nextCheckpoints },
            rawClueCount = fallback.rawClueCount,
            lastSynthesizedMs = nowMs,
        ).normalized()
        return DistilledDossierResult(
            ok = true,
            dossier = parsed,
            waitingFor = (obj["waiting_for"] as? String)?.trim().orEmpty().take(24),
            windowRule = (obj["window_rule"] as? String)?.trim()?.uppercase().orEmpty(),
            contextTag = (obj["context_tag"] as? String)?.trim()?.uppercase().orEmpty(),
        )
    }
}

/**
 * Audits external high-intelligence proposals (e.g. from Gemini) against the user's actual
 * 7-day completion baseline and active process cap, trimming bloated plans down to 1-2 doable steps.
 */
object RealityCheckAuditor {
    data class GeminiCandidateStep(
        val title: String,
        val windowRule: String = "ANYTIME",
        val energyCost: Int = 2,
        val exitProofSpec: String = "",
    ) {
        fun toMap(): Map<String, Any?> = linkedMapOf(
            "title" to title,
            "windowRule" to windowRule,
            "energyCost" to energyCost,
            "exitProofSpec" to exitProofSpec,
        )
    }

    data class RealityAuditResult(
        val overloaded: Boolean,
        val riskFlags: List<String>,
        val critiqueSummary: String,
        val trimmedSteps: List<GeminiCandidateStep>,
        val estimatedEnergy: Int,
        val realisticBudget: Int,
    ) {
        fun toMap(): Map<String, Any?> = linkedMapOf(
            "overloaded" to overloaded,
            "riskFlags" to riskFlags,
            "critiqueSummary" to critiqueSummary,
            "trimmedSteps" to trimmedSteps.map { it.toMap() },
            "estimatedEnergy" to estimatedEnergy,
            "realisticBudget" to realisticBudget,
        )
    }

    fun auditGeminiProposal(
        candidateSteps: List<GeminiCandidateStep>,
        activeProcessCount: Int,
        remainingEnergyBudget: Int,
        avgDailyDone7d: Double,
    ): RealityAuditResult {
        val realisticCap = when {
            avgDailyDone7d < 1.5 -> 2
            avgDailyDone7d < 3.0 -> 3
            else -> 4
        }
        val realisticBudget = minOf(remainingEnergyBudget.coerceAtLeast(1), realisticCap)
        val estimated = candidateSteps.sumOf { it.energyCost.coerceIn(1, 3) }
        val flags = mutableListOf<String>()

        if (estimated > realisticBudget) {
            flags.add("总耗能($estimated)超近期真实日容量($realisticBudget)")
        }
        if (candidateSteps.size >= 4) {
            flags.add("方案铺得过宽(${candidateSteps.size}步)")
        }
        if (activeProcessCount + candidateSteps.size > ProcessSchedulerEngine.MAX_ACTIVE_PROCESSES) {
            flags.add("全量入库将突破活跃上限(${ProcessSchedulerEngine.MAX_ACTIVE_PROCESSES}项)")
        }
        if (candidateSteps.isNotEmpty() && candidateSteps.all { it.exitProofSpec.isBlank() }) {
            flags.add("全部步骤缺少可核验退出标准")
        }

        val trimmed = mutableListOf<GeminiCandidateStep>()
        var used = 0
        for (step in candidateSteps) {
            val c = step.energyCost.coerceIn(1, 3)
            if (trimmed.isEmpty() || (trimmed.size < 2 && used + c <= realisticBudget)) {
                trimmed.add(step.copy(energyCost = c))
                used += c
            }
        }
        val overloaded = flags.isNotEmpty()
        val summary = if (!overloaded) {
            "经近7天底数校验，方案克制可行（预计耗能 $estimated / 容量 $realisticBudget）。"
        } else {
            "反审预警：${flags.joinToString("；")}。已自动瘦身为前 ${trimmed.size} 个最小验证步。"
        }
        return RealityAuditResult(overloaded, flags, summary, trimmed, estimated, realisticBudget)
    }
}
