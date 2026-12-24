package io.github.ccch1mneyyy.dsh_app.fish.anchor.core.bio

import java.security.MessageDigest
import kotlin.math.exp
import kotlin.random.Random

/**
 * System 3 · Hippocampal Engram OS (pure JVM, zero LLM).
 * Implements:
 * - Content hash expiry (`hashOf`)
 * - Two-stage user correction detector (strong / weak+command / negation exemptions)
 * - Bigram Dice >= 0.6 surprise merging (`^N` hit counter & `*` pin protection)
 * - Bi-temporal edge reconciliation (`valid_at` / `invalid_at`, never deletes old beliefs/claims)
 * - Tombstone anti-relearning (rejected memories stay dead)
 * - MemRL utility score `updateQ` & FadeMem forgetting curve
 * - Safe consolidation gate (`refreshed < current` + secret scanner)
 * - 6-step memory supply pipeline with HHH input/output decoupling (`DIRECT`/`WEAK`/`MENTION`, <= 1600 chars)
 * - Obsidian write-lock guard (HARD BLOCK on `03_Thinking_Models/`)
 */
enum class CorrectionStrength { NONE, WEAK, STRONG }
enum class SupplyDepth { LIGHT, MEDIUM, DEEP }
enum class EvidenceGrade { DIRECT, WEAK, MENTION }

data class MemCellDraft(
    val id: String,
    val content: String,
    val source: String,
    val contentHash: String,
    val correction: CorrectionStrength = CorrectionStrength.NONE,
    val createdMs: Long,
)

data class MemSceneModel(
    val id: String,
    val topic: String,
    val summary: String,
    val hitCount: Int = 1,
    val pinned: Boolean = false,
    val qValue: Double = 0.5,
    val availability: Double = 1.0,
    val updatedMs: Long,
)

data class TemporalEdgeModel(
    val id: String,
    val subject: String,
    val predicate: String,
    val objectVal: String,
    val validAt: Long,
    val invalidAt: Long? = null,
    val sourceCellId: String = "",
)

data class ContradictionAudit(
    val subject: String,
    val predicate: String,
    val oldVal: String,
    val newVal: String,
    val oldValidAt: Long,
    val invalidatedAt: Long,
)

data class EdgeReconcileResult(
    val updatedOldEdge: TemporalEdgeModel?,
    val newActiveEdge: TemporalEdgeModel,
    val contradiction: ContradictionAudit?,
)

data class TombstoneModel(
    val id: String,
    val pattern: String,
    val reason: String,
    val createdMs: Long,
)

data class SuppliedEvidence(
    val text: String,
    val grade: EvidenceGrade,
    val origin: String, // recent | scene | random_far | temporal_edge
)

data class MemorySupplyPacket(
    val depth: SupplyDepth,
    val items: List<SuppliedEvidence>,
    val renderedAnchor: String, // hard capped <= 1600 chars
    val randomFarMemory: String?,
)

data class SafeConsolidationCheck(
    val allowed: Boolean,
    val reason: String,
)

data class FadeMetabolismResult(
    val updatedScenes: List<MemSceneModel>,
    val hotScenes: List<MemSceneModel>,
    val coldArchivedScenes: List<MemSceneModel>,
    val pinnedCount: Int,
)

data class FourSourceAmmoPack(
    val rendered: String,
    val usageSummary: String,
    val obsidianSummary: String,
    val processAndEdgesSummary: String,
    val traitsAndFarSummary: String,
)

object ObsidianWriteGuard {
    private val ALLOWED_PREFIXES = listOf("02_Staging_Review/", "Yumao_Inbox/")

    fun isSafeWritePath(relPath: String): Boolean {
        val norm = relPath.trim().replace('\\', '/').trimStart('/')
        if (norm.isBlank() || norm.contains("..")) return false
        if (norm.contains("03_Thinking_Models", ignoreCase = true)) return false
        return ALLOWED_PREFIXES.any { norm.startsWith(it, ignoreCase = true) }
    }

    fun assertSafeWritePath(relPath: String) {
        if (!isSafeWritePath(relPath)) {
            throw SecurityException("Obsidian 写锁硬拦截：禁止写入受保护或未授权路径 -> $relPath")
        }
    }
}

object HippocampusEngramEngine {
    const val SURPRISE_DICE_THRESHOLD = 0.6
    const val SUPPLY_MAX_CHARS = 1600
    const val SCREENER_FLOOR = 0.6

    private val EXEMPTION_PHRASES = listOf(
        "没关系", "没事", "不用谢", "其实挺好", "别在意", "无所谓",
        "no worries", "no problem", "actually looks great", "never mind",
    )
    private val STRONG_CORRECTION = listOf(
        "我说过", "刚才说了", "已经说过了", "不是这个意思", "你搞错了", "你记错了",
        "我说的是", "重说一遍", "i said", "we already discussed", "you got it wrong",
    )
    private val WEAK_PREFIX = listOf("不对", "不是", "其实", "no,", "actually")
    private val COMMAND_VERBS = listOf("改成", "应该是", "别", "记住", "不要", "换成", "改为", "别再", "change", "use", "stop", "remember")

    private val SECRET_PATTERNS = listOf(
        Regex("""sk-[A-Za-z0-9_\-]{12,}"""),
        Regex("""AIza[A-Za-z0-9_\-]{16,}"""),
        Regex("""ghp_[A-Za-z0-9]{16,}"""),
        Regex("""Bearer\s+[A-Za-z0-9._\-]{16,}""", RegexOption.IGNORE_CASE),
        Regex("""-----BEGIN [A-Z ]*PRIVATE KEY-----"""),
        Regex("""(api[_-]?key|password|secret)\s*[:=]\s*[^\s"']{6,}""", RegexOption.IGNORE_CASE),
    )

    /** SHA-256 hex digest for source freshness / expiry detection. */
    fun hashOf(content: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val bytes = md.digest(content.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    /** Zero-LLM two-stage user correction detector. */
    fun detectUserCorrection(text: String): CorrectionStrength {
        val low = text.trim().lowercase()
        if (low.isBlank()) return CorrectionStrength.NONE
        if (EXEMPTION_PHRASES.any { low.contains(it.lowercase()) }) return CorrectionStrength.NONE
        if (STRONG_CORRECTION.any { low.contains(it.lowercase()) }) return CorrectionStrength.STRONG
        val hasWeak = WEAK_PREFIX.any { low.contains(it.lowercase()) }
        val hasCmd = COMMAND_VERBS.any { low.contains(it.lowercase()) }
        return if (hasWeak && hasCmd) CorrectionStrength.WEAK else CorrectionStrength.NONE
    }

    /** Character bigram Dice similarity coefficient in [0.0, 1.0]. */
    fun bigramDice(a: String, b: String): Double {
        val sa = normalizeForDice(a)
        val sb = normalizeForDice(b)
        if (sa == sb && sa.isNotEmpty()) return 1.0
        if (sa.length < 2 || sb.length < 2) return if (sa == sb && sa.isNotEmpty()) 1.0 else 0.0
        val ba = HashMap<String, Int>()
        for (i in 0 until sa.length - 1) {
            val g = sa.substring(i, i + 2)
            ba[g] = (ba[g] ?: 0) + 1
        }
        var overlap = 0
        for (i in 0 until sb.length - 1) {
            val g = sb.substring(i, i + 2)
            val cnt = ba[g] ?: 0
            if (cnt > 0) {
                overlap++
                ba[g] = cnt - 1
            }
        }
        return (2.0 * overlap.toDouble()) / ((sa.length - 1) + (sb.length - 1)).toDouble()
    }

    private fun normalizeForDice(raw: String): String =
        raw.lowercase().replace(Regex("[\\s\\p{Punct}，。？！、；：“”‘’（）【】《》—…]+"), "")

    /**
     * Surprise-based scene merging:
     * - If Dice >= 0.6 with an existing scene -> merge in place (`hitCount + 1`, keep longer summary, keep `pinned`).
     * - Otherwise -> append new scene.
     * Sort order: `pinned (*)` > `hitCount (^N)` > `updatedMs`.
     */
    fun mergeOrAppendScene(
        existing: List<MemSceneModel>,
        newId: String,
        topic: String,
        summary: String,
        nowMs: Long,
    ): Pair<MemSceneModel, Boolean> {
        val hit = existing.maxByOrNull { maxOf(bigramDice(it.topic, topic), bigramDice(it.summary, summary)) }
        val sim = if (hit != null) maxOf(bigramDice(hit.topic, topic), bigramDice(hit.summary, summary)) else 0.0
        if (hit != null && sim >= SURPRISE_DICE_THRESHOLD) {
            val merged = hit.copy(
                summary = if (summary.length > hit.summary.length) summary else hit.summary,
                hitCount = hit.hitCount + 1,
                availability = 1.0,
                updatedMs = nowMs,
            )
            return merged to true
        }
        return MemSceneModel(
            id = newId,
            topic = topic.take(48),
            summary = summary.take(280),
            hitCount = 1,
            pinned = false,
            qValue = 0.5,
            availability = 1.0,
            updatedMs = nowMs,
        ) to false
    }

    fun sortScenes(scenes: List<MemSceneModel>): List<MemSceneModel> =
        scenes.sortedWith(
            compareByDescending<MemSceneModel> { it.pinned }
                .thenByDescending { it.hitCount }
                .thenByDescending { it.updatedMs },
        )

    /** Bi-temporal reconciliation: NEVER delete old edges; mark `invalid_at = nowMs` on conflict. */
    fun reconcileTemporalEdge(
        activeEdges: List<TemporalEdgeModel>,
        newEdgeId: String,
        subject: String,
        predicate: String,
        objectVal: String,
        sourceCellId: String,
        nowMs: Long,
    ): EdgeReconcileResult {
        val sNorm = subject.trim()
        val pNorm = predicate.trim()
        val oNorm = objectVal.trim()
        val existing = activeEdges.firstOrNull {
            it.invalidAt == null && it.subject.equals(sNorm, ignoreCase = true) && it.predicate.equals(pNorm, ignoreCase = true)
        }
        val newEdge = TemporalEdgeModel(newEdgeId, sNorm, pNorm, oNorm, validAt = nowMs, invalidAt = null, sourceCellId = sourceCellId)
        if (existing != null && !existing.objectVal.equals(oNorm, ignoreCase = true)) {
            val invalidated = existing.copy(invalidAt = nowMs)
            val audit = ContradictionAudit(
                subject = sNorm, predicate = pNorm,
                oldVal = existing.objectVal, newVal = oNorm,
                oldValidAt = existing.validAt, invalidatedAt = nowMs,
            )
            return EdgeReconcileResult(invalidated, newEdge, audit)
        }
        if (existing != null && existing.objectVal.equals(oNorm, ignoreCase = true)) {
            return EdgeReconcileResult(null, existing, null)
        }
        return EdgeReconcileResult(null, newEdge, null)
    }

    /** Tombstone check: rejected ideas/memories stay dead and are never resurrected. */
    fun matchesTombstone(text: String, tombstones: List<TombstoneModel>): Boolean {
        val low = text.lowercase()
        return tombstones.any { tb ->
            val p = tb.pattern.trim().lowercase()
            p.isNotEmpty() && low.contains(p)
        }
    }

    /** MemRL utility update (`alpha = 0.25`). */
    fun updateQ(currentQ: Double, reward: Double, alpha: Double = 0.25): Double =
        (currentQ + alpha * (reward - currentQ)).coerceIn(0.0, 1.0)

    /** FadeMem forgetting availability curve. */
    fun fadeAvailability(currentAvailability: Double, daysIdle: Double, tauDays: Double = 14.0): Double =
        (currentAvailability * exp(-daysIdle.coerceAtLeast(0.0) / tauDays)).coerceIn(0.0, 1.0)

    /**
     * Batch FadeMem metabolism:
     * - `pinned == true` scenes NEVER decay (kept at 1.0).
     * - Normal scenes decay with 14-day tau based on `(nowMs - updatedMs)`.
     * - Scenes dropping below `coldThreshold` (0.18) are cold-archived out of hot-path recall.
     */
    fun applyFadeMetabolism(
        scenes: List<MemSceneModel>,
        nowMs: Long,
        tauDays: Double = 14.0,
        coldThreshold: Double = 0.18,
    ): FadeMetabolismResult {
        val updated = mutableListOf<MemSceneModel>()
        val hot = mutableListOf<MemSceneModel>()
        val cold = mutableListOf<MemSceneModel>()
        var pinnedCnt = 0
        for (sc in scenes) {
            if (sc.pinned) {
                pinnedCnt++
                val fixed = sc.copy(availability = 1.0)
                updated.add(fixed)
                hot.add(fixed)
            } else {
                val daysIdle = ((nowMs - sc.updatedMs).coerceAtLeast(0L)) / 86_400_000.0
                val nextAvail = fadeAvailability(sc.availability, daysIdle, tauDays)
                val next = sc.copy(availability = nextAvail)
                updated.add(next)
                if (nextAvail < coldThreshold) cold.add(next) else hot.add(next)
            }
        }
        return FadeMetabolismResult(updated, hot, cold, pinnedCnt)
    }

    /**
     * Module 3: 4-Source Hot-Path Ammo Pack (hard capped <= 1400 chars).
     * 1) Real phone usage + churn + screen-off silence
     * 2) Real Obsidian SAF hits
     * 3) Live process_board (<=5) + bi-temporal edges
     * 4) Promoted (>=2 evidence) 5D thinking traits (tombstone-filtered) + 1 random distant hot scene
     */
    fun buildFourSourceHotAmmo(
        usageSummary: String,
        obsidianHits: List<String>,
        activeProcesses: List<ProcessNode>,
        activeEdges: List<TemporalEdgeModel>,
        invalidatedEdges: List<TemporalEdgeModel>,
        promotedTraits: List<Pair<String, String>>,
        hotScenes: List<MemSceneModel>,
        tombstones: List<TombstoneModel>,
        randomSeed: Long = System.currentTimeMillis(),
        maxChars: Int = 1400,
    ): FourSourceAmmoPack {
        val s1 = usageSummary.trim().ifBlank { "无实时用量数据" }.take(280)
        val s2 = if (obsidianHits.isEmpty()) "笔记库未绑定或无相关命中" else obsidianHits.joinToString("；").take(280)
        val procPart = activeProcesses.take(5).joinToString("；") {
            "${it.title}[${it.state.labelZh}/⚡${it.energyCost}${if (it.deferCount >= 2) "/拖${it.deferCount}次" else ""}]"
        }.ifBlank { "暂无活跃进程" }
        val edgePart = activeEdges.filterNot { matchesTombstone("${it.subject}${it.predicate}${it.objectVal}", tombstones) }
            .take(5).joinToString("；") { "${it.subject}${it.predicate}=${it.objectVal}" }
        val invPart = invalidatedEdges.take(2).joinToString("；") { "已推翻:${it.subject}${it.predicate}≠${it.objectVal}" }
        val s3 = listOf(procPart, edgePart, invPart).filter { it.isNotBlank() }.joinToString(" | ").take(420)

        val safeTraits = promotedTraits.filterNot { (d, sm) -> matchesTombstone("$d $sm", tombstones) }
        val traitPart = safeTraits.take(5).joinToString("；") { (d, sm) -> "$d:$sm" }.ifBlank { "暂未满2条实证特质" }
        val farCandidates = hotScenes.filter { it.availability >= 0.18 && !matchesTombstone("${it.topic} ${it.summary}", tombstones) }
        val farPart = if (farCandidates.isNotEmpty()) {
            val pick = farCandidates[Random(randomSeed).nextInt(farCandidates.size)]
            "远期闪回:${pick.topic}(${pick.summary.take(50)})"
        } else ""
        val s4 = listOf(traitPart, farPart).filter { it.isNotBlank() }.joinToString(" | ").take(320)

        val rendered = buildString {
            appendLine("[1.手机用量与体感] $s1")
            appendLine("[2.Obsidian笔记] $s2")
            appendLine("[3.活进程与双时态] $s3")
            append("[4.特质与远期闪回] $s4")
        }.trim().take(maxChars)

        return FourSourceAmmoPack(rendered, s1, s2, s3, s4)
    }

    fun containsSecret(text: String): Boolean = SECRET_PATTERNS.any { it.containsMatchIn(text) }

    /**
     * Safe consolidation hard gate (Hermes / dsh-persona-memory discipline):
     * 1) Must be non-blank;
     * 2) Must be strictly shorter (`refreshed.length < current.length`);
     * 3) Must pass secret scanner.
     */
    fun validateSafeConsolidation(current: String, refreshed: String): SafeConsolidationCheck {
        val trimmed = refreshed.trim()
        if (trimmed.isEmpty()) return SafeConsolidationCheck(false, "empty_refreshed")
        if (trimmed.length >= current.trim().length) {
            return SafeConsolidationCheck(false, "not_shorter_${trimmed.length}_vs_${current.trim().length}")
        }
        if (containsSecret(trimmed)) return SafeConsolidationCheck(false, "secret_detected")
        return SafeConsolidationCheck(true, "ok")
    }

    /**
     * 6-step memory supply pipeline with strict HHH decoupling:
     * Labels evidence as DIRECT / WEAK / MENTION only — NEVER refuses on behalf of the main brain.
     */
    fun supplyMemoryContext(
        query: String,
        recentCells: List<MemCellDraft>,
        scenes: List<MemSceneModel>,
        activeEdges: List<TemporalEdgeModel>,
        tombstones: List<TombstoneModel>,
        randomSeed: Long = System.currentTimeMillis(),
    ): MemorySupplyPacket {
        val depth = when {
            query.length >= 60 || query.contains("社保") || query.contains("劳务") || query.contains("矛盾") || query.contains("以前") -> SupplyDepth.DEEP
            query.length >= 20 -> SupplyDepth.MEDIUM
            else -> SupplyDepth.LIGHT
        }
        val queryTokens = tokenize(query)
        val collected = mutableListOf<SuppliedEvidence>()

        // Active temporal edges first (anti-contradiction ground truth)
        for (edge in activeEdges.filter { it.invalidAt == null }) {
            val line = "${edge.subject}${edge.predicate}:${edge.objectVal}"
            if (matchesTombstone(line, tombstones)) continue
            val hit = queryTokens.any { line.contains(it, ignoreCase = true) }
            val grade = if (hit) EvidenceGrade.DIRECT else EvidenceGrade.MENTION
            if (hit || depth != SupplyDepth.LIGHT) {
                collected.add(SuppliedEvidence(line, grade, "temporal_edge"))
            }
        }

        // Scenes ranked by relevance + pin + Q + availability (filtered by tombstones & cold-archived < 0.18)
        val safeScenes = sortScenes(scenes)
            .filter { it.pinned || it.availability >= 0.18 }
            .filterNot { matchesTombstone("${it.topic} ${it.summary}", tombstones) }
        val scoredScenes = safeScenes.map { sc ->
            val rel = tokenOverlap(queryTokens, "${sc.topic} ${sc.summary}")
            val score = (rel * 0.65) + (if (sc.pinned) 0.25 else 0.0) + (sc.qValue * 0.1) * sc.availability
            Triple(sc, rel, score)
        }.sortedByDescending { it.third }

        val maxScenes = when (depth) {
            SupplyDepth.LIGHT -> 2; SupplyDepth.MEDIUM -> 4; SupplyDepth.DEEP -> 6
        }
        for ((sc, rel, score) in scoredScenes.take(maxScenes)) {
            if (rel <= 0.0 && score < SCREENER_FLOOR && !sc.pinned) continue
            val grade = when {
                rel >= 0.35 -> EvidenceGrade.DIRECT
                rel > 0.0 || sc.pinned -> EvidenceGrade.WEAK
                else -> EvidenceGrade.MENTION
            }
            val mark = if (sc.pinned) "*" else "^${sc.hitCount}"
            collected.add(SuppliedEvidence("[$mark] ${sc.topic}：${sc.summary}", grade, "scene"))
        }

        // Recent raw cells (keep up to 4 most recent surviving tombstones)
        recentCells.filterNot { matchesTombstone(it.content, tombstones) }.takeLast(4).forEach { c ->
            collected.add(SuppliedEvidence(c.content.take(120), EvidenceGrade.MENTION, "recent"))
        }

        // RisuAI HypaMemory trick: intentionally mix 1 random distant memory for living recall spark
        val farCandidates = safeScenes.drop(maxScenes).filter { it.hitCount >= 1 }
        val randomFar = if (farCandidates.isNotEmpty()) {
            val pick = farCandidates[Random(randomSeed).nextInt(farCandidates.size)]
            val txt = "远期闪回：${pick.topic}（${pick.summary.take(70)}）"
            collected.add(SuppliedEvidence(txt, EvidenceGrade.MENTION, "random_far"))
            txt
        } else null

        val sb = StringBuilder()
        val kept = mutableListOf<SuppliedEvidence>()
        for (item in collected) {
            val line = "[${item.grade.name}] ${item.text}\n"
            if (sb.length + line.length > SUPPLY_MAX_CHARS) break
            sb.append(line)
            kept.add(item)
        }
        return MemorySupplyPacket(
            depth = depth,
            items = kept,
            renderedAnchor = sb.toString().trim().take(SUPPLY_MAX_CHARS),
            randomFarMemory = randomFar,
        )
    }

    private fun tokenize(text: String): List<String> =
        text.lowercase()
            .split(Regex("[\\s\\p{Punct}，。？！、；：“”‘’（）【】《》]+"))
            .flatMap { tok ->
                when {
                    tok.length <= 1 -> emptyList()
                    tok.length <= 4 -> listOf(tok)
                    else -> listOf(tok) + (0 until (tok.length - 1).coerceAtMost(8)).map { tok.substring(it, it + 2) }
                }
            }.distinct()

    private fun tokenOverlap(queryTokens: List<String>, target: String): Double {
        if (queryTokens.isEmpty()) return 0.0
        val low = target.lowercase()
        val hits = queryTokens.count { low.contains(it) }
        return (hits.toDouble() / queryTokens.size.coerceAtLeast(1).toDouble()).coerceIn(0.0, 1.0)
    }
}
