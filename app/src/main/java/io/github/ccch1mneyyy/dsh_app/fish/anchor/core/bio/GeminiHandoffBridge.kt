package io.github.ccch1mneyyy.dsh_app.fish.anchor.core.bio

import android.content.Context
import android.content.Intent
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorJson
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.Stage2RubricNormalizer
import java.util.UUID

enum class GeminiTicketMode(val code: String, val labelZh: String) {
    SCOUT_BLACKBOX("SCOUT_BLACKBOX", "黑盒侦察单"),
    DECOMPOSE_CHAOS("DECOMPOSE_CHAOS", "乱麻拆解单"),
    REHEARSE_NEGOTIATE("REHEARSE_NEGOTIATE", "实景演练单"),
    ;

    companion object {
        fun fromCode(raw: String?): GeminiTicketMode =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: SCOUT_BLACKBOX
    }
}

data class RichGeminiReturn(
    val ticketId: String,
    val conclusion: String,
    val newFacts: List<String>,
    val remainingUnknowns: List<String>,
    val candidateSteps: List<RealityCheckAuditor.GeminiCandidateStep>,
    val risks: List<String>,
    val proofNeeded: String,
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "ticketId" to ticketId,
        "conclusion" to conclusion,
        "newFacts" to newFacts,
        "remainingUnknowns" to remainingUnknowns,
        "candidateSteps" to candidateSteps.map { it.toMap() },
        "risks" to risks,
        "proofNeeded" to proofNeeded,
    )
}

data class GeminiOutboundTicket(
    val ticketId: String,
    val payload: String,
)

data class GeminiReturnParsed(
    val ticketId: String,
    val conclusion: String,
    val nextAction: String,
    val proofNeeded: String,
    val facts: List<String>,
)

/**
 * Link D · Lossless Native `Intent.ACTION_SEND` Bidirectional Gemini Ticket Bridge (v28.3).
 * Replaces fragile Accessibility UI-tree scraping & 90-char truncation completely.
 * Zero dependency on Gemini app UI hierarchy changes.
 */
object GeminiHandoffBridge {
    const val GEMINI_PKG = "com.google.android.apps.bard"

    /** Generate a short human-readable ticket id such as `#TK-A1B2`. */
    fun generateTicketId(seed: String = UUID.randomUUID().toString()): String {
        val hex = seed.replace("-", "").uppercase().take(4).padEnd(4, '0')
        return "TK-$hex"
    }

    /** Module 4 / v28.5: 5-part dossier-aware outbound ticket with mode & 3-line return footer. */
    fun buildOutboundTicket(
        activeBoardMd: String,
        recentTurns: List<String>,
        knownFacts: List<String>,
        unknowns: List<String>,
        exitProofSpec: String,
        usageSummary: String,
        obsidianHits: List<String>,
        focusedQuestion: String,
        ticketId: String = generateTicketId(),
        targetProcessTitle: String = "",
        redlines: List<String> = listOf(
            "别顺着我说，优先事实、竞争假设和盲区",
            "给我能拿去现实核验的具体动作或问话原话",
            "少写泛泛清单，直奔要害",
        ),
        mode: GeminiTicketMode = GeminiTicketMode.SCOUT_BLACKBOX,
        dossier: CaseDossier? = null,
    ): GeminiOutboundTicket {
        val board = BioContractFormat.enforceActiveBoardLineCap(activeBoardMd.trim())
        val defaultQ = when (mode) {
            GeminiTicketMode.SCOUT_BLACKBOX -> "帮我针对当前唯一破局锚点查出最容易漏掉的现实黑盒与核问话术。"
            GeminiTicketMode.DECOMPOSE_CHAOS -> "帮我把上面这团乱麻拆出依赖先后、砍掉次要项，给出 2 个最小验证步。"
            GeminiTicketMode.REHEARSE_NEGOTIATE -> "请按现实对方视角和我演练关键问话：找出我容易被糊弄的点并给 1 句追问原话。"
        }
        val q = focusedQuestion.trim().ifBlank { defaultQ }
        val mergedKnown = (dossier?.knownFacts.orEmpty() + knownFacts).distinct().take(5)
        val mergedUnknown = (dossier?.openUnknowns.orEmpty() + unknowns).distinct().take(4)
        val failedPaths = dossier?.failedPaths.orEmpty().take(3)
        val modeInstruction = when (mode) {
            GeminiTicketMode.SCOUT_BLACKBOX -> "本次任务：聚焦外部未知口径、隐藏风险与可核实一手渠道，列出需验证事实。"
            GeminiTicketMode.DECOMPOSE_CHAOS -> "本次任务：识别关键依赖链，主动砍掉 70% 低价值分支，只留最多 3 个最小验证步。"
            GeminiTicketMode.REHEARSE_NEGOTIATE -> "本次任务：模拟关键对话对手提出尖锐反问，给出温和但钉死事实的原话与止损线。"
        }
        val payload = buildString {
            appendLine("【1. 工单 #$ticketId · ${mode.labelZh} 与当前活战局】")
            if (targetProcessTitle.isNotBlank()) appendLine("关联进程：$targetProcessTitle")
            appendLine(board.ifBlank { "（活战局暂空）" })
            appendLine()

            appendLine("【2. 最近对话脉络】")
            if (recentTurns.isEmpty()) appendLine("- 暂无近期对话")
            else recentTurns.takeLast(5).forEach { appendLine("- ${it.take(120)}") }
            appendLine()

            appendLine("【3. 已知 / 待破黑盒 / 已排除死路 / 退出验收标准】")
            appendLine("已知：${mergedKnown.joinToString("；").ifBlank { "暂无" }}")
            appendLine("待查黑盒：${mergedUnknown.joinToString("；").ifBlank { "需外部核实关键口径与隐蔽风险" }}")
            if (failedPaths.isNotEmpty()) appendLine("已排除死路（勿重复建议）：${failedPaths.joinToString("；")}")
            appendLine("退出验收标准：${exitProofSpec.ifBlank { "拿到 1 条可验证的外部书面/实测回执" }}")
            appendLine()

            appendLine("【4. 现实佐证（手机用量 & 本地笔记）】")
            appendLine("用量与体感：${usageSummary.ifBlank { "无实时用量" }}")
            appendLine("本地笔记：${if (obsidianHits.isEmpty()) "未命中或未绑库" else obsidianHits.take(2).joinToString("；")}")
            appendLine()

            appendLine("【5. 本次唯一聚焦问题与回传格式】")
            appendLine(modeInstruction)
            appendLine("问题：$q")
            redlines.forEach { appendLine("- 红线：$it") }
            appendLine()
            appendLine("请在回复末尾严格附上回传尾标（方便我一键分享回语锚归并卷宗）：")
            appendLine("[回传尾标 #$ticketId]")
            appendLine("结论：（1句核心判断）")
            appendLine("下一步物理动作：（1个可执行动作）")
            appendLine("需核验回执：（拿什么凭证算过关）")
            appendLine("新事实：（可选，简列核心发现）")
            append("风险点：（可选，最容易踩的坑）")
        }.trim()
        return GeminiOutboundTicket(ticketId, payload)
    }

    /** Backwards-compatible wrapper for older callers/tests. */
    fun buildOutboundContext(
        activeBoardMd: String,
        focusedQuestion: String,
        redlines: List<String> = listOf(
            "别顺着我说，优先事实和盲区",
            "给我能拿去现实核验的具体动作或口径",
            "少写套话清单，直奔要害",
        ),
    ): String {
        val board = BioContractFormat.enforceActiveBoardLineCap(activeBoardMd.trim())
        val q = focusedQuestion.trim().ifBlank { "帮我针对上面唯一破局锚点查出最容易漏掉的现实黑盒与核问话术。" }
        return buildString {
            appendLine("【语锚 · Gemini 双向交接】")
            if (board.isNotBlank()) {
                appendLine(board)
                appendLine()
            }
            appendLine("【这次只问 1 件事】")
            appendLine(q)
            if (redlines.isNotEmpty()) {
                appendLine()
                appendLine("【沟通红线】")
                redlines.forEach { appendLine("- $it") }
            }
        }.trim()
    }

    /** Launch native Android ACTION_SEND straight to Gemini App (gracefully falls back to chooser). */
    fun launchShareToGemini(context: Context, payload: String): Pair<Boolean, String> {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, payload)
            putExtra(Intent.EXTRA_SUBJECT, "语锚战局交接")
            setPackage(GEMINI_PKG)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val directOk = runCatching {
            context.startActivity(sendIntent)
            true
        }.getOrDefault(false)
        if (directOk) return true to "已通过系统分享直投 Gemini"

        val chooser = Intent.createChooser(
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, payload)
                putExtra(Intent.EXTRA_SUBJECT, "语锚战局交接")
            },
            "交接给 Gemini Live / Deep Research",
        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }

        return runCatching {
            context.startActivity(chooser)
            true to "已拉起系统分享面板（请选择 Gemini）"
        }.getOrElse { e ->
            false to "系统分享拉起失败：${e.javaClass.simpleName}"
        }
    }

    /** Parse returned Gemini shared text & optional `[回传尾标 #TK-xxxx]` footer. */
    fun parseReturnTicket(sharedText: String): GeminiReturnParsed {
        val clean = sharedText.trim()
        val idMatch = Regex("""#?(TK-[A-Z0-9]{4,8})""", RegexOption.IGNORE_CASE).find(clean)
        val ticketId = idMatch?.groupValues?.get(1)?.uppercase().orEmpty()
        fun grab(prefix: String): String =
            Regex("""^$prefix[：:]\s*(.+)$""", RegexOption.MULTILINE).find(clean)?.groupValues?.get(1)?.trim().orEmpty()
        val conclusion = grab("结论")
        val nextAction = grab("下一步物理动作").ifBlank { grab("下一步") }
        val proofNeeded = grab("需核验回执").ifBlank { grab("核验回执") }
        val facts = extractReturnFacts(clean)
        return GeminiReturnParsed(ticketId, conclusion, nextAction, proofNeeded, facts)
    }

    /** Build LLM prompt to distill an arbitrary long Gemini reply into structured assets. */
    fun buildGeminiDistillPrompt(rawText: String, targetTitle: String): List<Map<String, String>> {
        val sys = """你是结构化回流蒸馏器。请从外脑长回复中无损提取事实、未知项、风险与最小候选步骤。
严格只输出单个合法 JSON 对象：
{"conclusion":"1句核心判断","new_facts":["事实1"],"remaining_unknowns":["待核实项"],"risks":["风险坑点"],"proof_needed":"需拿回的现实凭证","candidate_steps":[{"title":"短动作名","window_rule":"ANYTIME|WORKDAY_DAY|EVENING|WEEKEND","energy_cost":2,"exit_proof_spec":"可核验退出标准"}]}"""
        val usr = "关联事务：${targetTitle.ifBlank { "未指定" }}\n\n外脑回流全文：\n${rawText.take(3600)}"
        return listOf(
            linkedMapOf("role" to "system", "content" to sys),
            linkedMapOf("role" to "user", "content" to usr),
        )
    }

    /** Parse rich structured return from distilled JSON with lossless fallback to raw text bullets. */
    fun parseRichReturn(rawText: String, distilledJson: String = ""): RichGeminiReturn {
        val base = parseReturnTicket(rawText)
        val jsonStr = distilledJson.trim().takeIf { it.isNotEmpty() }?.let { Stage2RubricNormalizer.extractFirstJson(it) }
        val obj = jsonStr?.let { runCatching { AnchorJson.parse(it) as? Map<*, *> }.getOrNull() }
        if (obj != null) {
            fun listOfStr(key: String): List<String> =
                (obj[key] as? List<*>)?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }.orEmpty().take(6)
            val steps = (obj["candidate_steps"] as? List<*>)?.mapNotNull { item ->
                val m = item as? Map<*, *> ?: return@mapNotNull null
                val t = m["title"]?.toString()?.trim().orEmpty()
                if (t.isEmpty()) return@mapNotNull null
                RealityCheckAuditor.GeminiCandidateStep(
                    title = t.take(40),
                    windowRule = m["window_rule"]?.toString()?.trim()?.uppercase().orEmpty().ifBlank { "ANYTIME" },
                    energyCost = ((m["energy_cost"] as? Number)?.toInt() ?: 2).coerceIn(1, 3),
                    exitProofSpec = m["exit_proof_spec"]?.toString()?.trim().orEmpty().take(120),
                )
            }.orEmpty().take(6)
            return RichGeminiReturn(
                ticketId = base.ticketId,
                conclusion = (obj["conclusion"] as? String)?.trim().orEmpty().ifBlank { base.conclusion },
                newFacts = listOfStr("new_facts").ifEmpty { base.facts.take(4) },
                remainingUnknowns = listOfStr("remaining_unknowns"),
                candidateSteps = steps.ifEmpty {
                    if (base.nextAction.isNotBlank()) listOf(RealityCheckAuditor.GeminiCandidateStep(base.nextAction.take(40), "ANYTIME", 2, base.proofNeeded)) else emptyList()
                },
                risks = listOfStr("risks"),
                proofNeeded = (obj["proof_needed"] as? String)?.trim().orEmpty().ifBlank { base.proofNeeded },
            )
        }

        // Lossless local fallback parser extracting footer lines & bulleted risks/steps
        val lines = rawText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val bulletFacts = mutableListOf<String>()
        val bulletRisks = mutableListOf<String>()
        val bulletSteps = mutableListOf<RealityCheckAuditor.GeminiCandidateStep>()
        for (line in lines) {
            if (line.startsWith("[回传尾标") || line.startsWith("结论")) continue
            val stripped = line.trimStart('-', '*', '•', '·', '0', '1', '2', '3', '4', '5', '6', '7', '8', '9', '.', '、', ')', ' ')
            if (stripped.length < 6) continue
            when {
                line.startsWith("风险") || stripped.contains("坑") || stripped.contains("风险") || stripped.contains("注意") -> bulletRisks.add(stripped.take(100))
                line.startsWith("下一步") || Regex("""^[1-9][.、)]""").containsMatchIn(line) -> {
                    bulletSteps.add(RealityCheckAuditor.GeminiCandidateStep(stripped.take(40), "ANYTIME", 2, base.proofNeeded))
                }
                line.startsWith("新事实") || line.startsWith("-") || line.startsWith("*") || line.startsWith("•") -> bulletFacts.add(stripped.take(100))
            }
        }
        val finalSteps = bulletSteps.take(5).ifEmpty {
            if (base.nextAction.isNotBlank()) listOf(RealityCheckAuditor.GeminiCandidateStep(base.nextAction.take(40), "ANYTIME", 2, base.proofNeeded)) else emptyList()
        }
        return RichGeminiReturn(
            ticketId = base.ticketId,
            conclusion = base.conclusion.ifBlank { base.facts.firstOrNull().orEmpty().take(160) },
            newFacts = bulletFacts.distinct().take(5).ifEmpty { base.facts.take(4) },
            remainingUnknowns = emptyList(),
            candidateSteps = finalSteps,
            risks = bulletRisks.distinct().take(4),
            proofNeeded = base.proofNeeded,
        )
    }

    /** Parse returned Gemini shared text into clean fact summary lines for MemCell & reconciliation. */
    fun extractReturnFacts(sharedText: String): List<String> {
        val lines = sharedText.lines()
            .map { it.trim().trimStart('-', '*', '•', '·', ' ') }
            .filter { it.length >= 8 && !it.startsWith("[回传尾标") }
        return lines.take(8)
    }
}
