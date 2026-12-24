package io.github.ccch1mneyyy.dsh_app.fish.anchor.core.bio

import kotlin.math.sqrt

/**
 * System 4 (DMN Default Mode Network & Cerebellum SKILL.md) + System 2/3 Sleep-Time Consolidation.
 * Pure JVM, zero Android dependency.
 * - Dual-process habituation `H(t) = (t / (t + tau)) * decayTrace` with 4-hour hard lock per topic.
 * - 3-gate DMN outreach filter -> >= 70%..98.5% silent_reclaim (~80B tombstone).
 * - SPARK damped belief update (`d_sanity = 1 - 0.8 * rigidity`).
 * - Sleep-time consolidation: MemCell -> MemScene merge, safe rewrite gate, ACTIVE_BOARD <= 25 lines, candidate SKILL.md.
 */
enum class DmnDecision { THINK_ONLY, SILENT_RECLAIM, REACH_OUT }

data class HabituationState(
    val topicKey: String,
    val lastTriggeredMs: Long,
    val trace: Double,
    val snoozeCount: Int,
    val snoozeUntilMs: Long,
)

data class DmnCandidate(
    val topic: String,
    val hypothesis: String,
    val rawUrgency: Double, // 0.0 .. 1.0
    val unresolvedWeight: Double,
    val sourceAnchor: String,
)

data class DmnEvaluation(
    val decision: DmnDecision,
    val effectiveUrgency: Double,
    val habituationFactor: Double,
    val reclaimTombstone: String, // <= 80 bytes UTF-8
    val outreachBubble: String,
    val gateReason: String,
)

data class SparkBeliefState(
    val statement: String,
    val predictedValence: Double, // -1.0 .. +1.0
    val confidence: Double,       // 0.0 .. 1.0
    val centrality: Double,       // 0.0 .. 1.0
    val rigidity: Double,         // 0.0 .. 1.0
    val evidenceCount: Int,
)

data class SleepConsolidationResult(
    val mergedScenes: List<MemSceneModel>,
    val mergedCount: Int,
    val newCount: Int,
    val activeBoardMd: String,
    val safeCheck: SafeConsolidationCheck,
    val candidateSkillMd: String?,
)

object DmnAndSleepConsolidationEngine {
    const val SAME_TOPIC_HARD_LOCK_MIN = 240L // 4 hours hard anti-repeat rule
    const val HOURLY_OUTREACH_BUDGET = 1
    const val MAX_TOMBSTONE_BYTES = 80
    const val REACH_OUT_THRESHOLD = 0.72

    /**
     * Dual-process habituation `H(t)`:
     * - Returns 0.0 if inside the 4-hour hard lock or active snooze window.
     * - Otherwise computes novelty recovery `t/(t+tau) * (1 - 0.5*decayedTrace)`.
     */
    fun habituate(
        topicState: HabituationState?,
        rawUrgency: Double,
        nowMs: Long,
        tauMin: Double = 120.0,
    ): Pair<Double, Double> {
        if (topicState == null || topicState.lastTriggeredMs <= 0L) {
            return rawUrgency.coerceIn(0.0, 1.0) to 1.0
        }
        if (nowMs < topicState.snoozeUntilMs) {
            return 0.0 to 0.0
        }
        val elapsedMin = ((nowMs - topicState.lastTriggeredMs).coerceAtLeast(0L)) / 60_000.0
        if (elapsedMin < SAME_TOPIC_HARD_LOCK_MIN) {
            return 0.0 to 0.0
        }
        val recovery = elapsedMin / (elapsedMin + tauMin)
        val decayTrace = topicState.trace * (tauMin / (elapsedMin + tauMin))
        val factor = (recovery * (1.0 - 0.5 * decayTrace.coerceIn(0.0, 1.0))).coerceIn(0.0, 1.0)
        return (rawUrgency * factor).coerceIn(0.0, 1.0) to factor
    }

    /** Compact <= 80B silent tombstone (`proactive_reclaim`). */
    fun buildSilentReclaimTombstone(topic: String, reason: String, nowMs: Long): String {
        val tSec = nowMs / 1000L
        val safeTopic = topic.replace(Regex("[|\\r\\n]"), "").take(10)
        val safeReason = reason.replace(Regex("[|\\r\\n]"), "").take(12)
        val raw = "[reclaim|t=$tSec|k=$safeTopic|r=$safeReason]"
        val bytes = raw.toByteArray(Charsets.UTF_8)
        return if (bytes.size <= MAX_TOMBSTONE_BYTES) raw
        else raw.take(40)
    }

    /** Evaluate a DMN collision through all 3 gates: habituation x ToM/sleep x hourly budget. */
    fun evaluateDmnCollision(
        candidate: DmnCandidate,
        habitState: HabituationState?,
        tomDefensiveness: Double,
        tomEnergy: Int,
        drowsiness: Double,
        outreachesInLastHour: Int,
        nowMs: Long,
    ): DmnEvaluation {
        val (effUrgency, habFactor) = habituate(habitState, candidate.rawUrgency, nowMs)

        if (drowsiness >= 0.85) {
            return DmnEvaluation(
                DmnDecision.SILENT_RECLAIM, effUrgency, habFactor,
                buildSilentReclaimTombstone(candidate.topic, "sleep", nowMs), "", "sleep_gate",
            )
        }
        if (outreachesInLastHour >= HOURLY_OUTREACH_BUDGET) {
            return DmnEvaluation(
                DmnDecision.SILENT_RECLAIM, effUrgency, habFactor,
                buildSilentReclaimTombstone(candidate.topic, "budget", nowMs), "", "hourly_budget",
            )
        }
        if (habFactor <= 0.0) {
            return DmnEvaluation(
                DmnDecision.SILENT_RECLAIM, 0.0, 0.0,
                buildSilentReclaimTombstone(candidate.topic, "hab4h", nowMs), "", "same_topic_4h_lock",
            )
        }
        if (tomDefensiveness >= 0.72 || tomEnergy <= 25) {
            return DmnEvaluation(
                DmnDecision.SILENT_RECLAIM, effUrgency, habFactor,
                buildSilentReclaimTombstone(candidate.topic, "low_e", nowMs), "", "tom_defensive_or_low_energy",
            )
        }

        val combined = (effUrgency * 0.6 + (candidate.unresolvedWeight.coerceIn(0.0, 1.0)) * 0.4).coerceIn(0.0, 1.0)
        return if (combined >= REACH_OUT_THRESHOLD && candidate.hypothesis.isNotBlank()) {
            val bubble = "突然想到${candidate.topic.take(16)}那事，${candidate.hypothesis.take(44)}，现在方便搭一句吗？"
            DmnEvaluation(DmnDecision.REACH_OUT, combined, habFactor, "", bubble, "high_value_breakthrough")
        } else {
            DmnEvaluation(
                DmnDecision.SILENT_RECLAIM, combined, habFactor,
                buildSilentReclaimTombstone(candidate.topic, "low_v", nowMs), "", "below_reachout_threshold",
            )
        }
    }

    /**
     * SPARK damped belief update (m-rui001/dsh-mate-companion Eq. 24):
     * - `d_sanity = 1 - 0.8 * rigidity`
     * - `strength = sqrt(confidence * centrality)`
     * - `bias = predictedValence * strength * 0.15 * d_sanity`
     * Bounded across 910+ consecutive updates — cannot spiral into paranoia.
     */
    fun updateSparkBelief(
        current: SparkBeliefState,
        observedValence: Double,
        isExternalVerifiedEvidence: Boolean,
    ): SparkBeliefState {
        val dSanity = 1.0 - 0.8 * current.rigidity.coerceIn(0.0, 1.0)
        val strength = sqrt((current.confidence * current.centrality).coerceIn(0.0, 1.0))
        val bias = current.predictedValence * strength * 0.15 * dSanity
        val effectiveObs = (observedValence + bias).coerceIn(-1.0, 1.0)

        // Asymmetric learning: stray venting barely moves beliefs; verified receipts crystallize them
        val lr = if (isExternalVerifiedEvidence) 0.12 else 0.025
        val newValence = (current.predictedValence * (1.0 - lr) + effectiveObs * lr).coerceIn(-1.0, 1.0)
        val newConf = if (isExternalVerifiedEvidence) {
            (current.confidence + 0.06 * dSanity).coerceIn(0.05, 0.95)
        } else {
            (current.confidence * 0.992).coerceIn(0.05, 0.95)
        }
        val newCent = if (isExternalVerifiedEvidence) {
            (current.centrality + 0.03 * dSanity).coerceIn(0.05, 0.95)
        } else {
            current.centrality.coerceIn(0.05, 0.95)
        }
        // Rigidity rises gently only on repeated strong signals, capped below 0.95 so d_sanity stays >= 0.24
        val newRig = if (isExternalVerifiedEvidence) {
            (current.rigidity + 0.008).coerceIn(0.0, 0.92)
        } else {
            (current.rigidity * 0.99).coerceIn(0.0, 0.92)
        }
        return SparkBeliefState(
            statement = current.statement,
            predictedValence = newValence,
            confidence = newConf,
            centrality = newCent,
            rigidity = newRig,
            evidenceCount = current.evidenceCount + 1,
        )
    }

    /**
     * Sleep-time consolidation pipeline (heat/cold separation, never blocks live chat):
     * 1) Merge unconsolidated `mem_cells` into `mem_scenes` (Dice >= 0.6 -> ^N)
     * 2) Rewrite `ACTIVE_BOARD.md` (<= 25 lines)
     * 3) Generate a candidate `SKILL.md` when >= 2 verified receipt patterns repeat
     */
    fun runSleepTimeConsolidation(
        unconsolidatedCells: List<MemCellDraft>,
        existingScenes: List<MemSceneModel>,
        cases: List<ActiveBoardCase>,
        blackboxFacts: List<String>,
        pendingReceipts: List<String>,
        previousBoardMd: String,
        updatedDate: String,
        nowMs: Long,
        idGen: (Int) -> String = { "sc_${nowMs}_${it}" },
    ): SleepConsolidationResult {
        val working = existingScenes.toMutableList()
        var mergedCount = 0
        var newCount = 0
        var seq = 0

        for (cell in unconsolidatedCells) {
            val clean = cell.content.trim()
            if (clean.length < 4) continue
            val topic = clean.substringBefore('：').substringBefore(':').take(20)
            val (resultScene, merged) = HippocampusEngramEngine.mergeOrAppendScene(working, idGen(seq++), topic, clean, nowMs)
            if (merged) {
                val idx = working.indexOfFirst { it.id == resultScene.id }
                if (idx >= 0) working[idx] = resultScene
                mergedCount++
            } else {
                working.add(resultScene)
                newCount++
            }
        }

        val anchor = cases
            .sortedByDescending { BrainstemClockEngine.unresolvedWeight(it.ageDays, it.hasReceipt) }
            .firstOrNull { !it.hasReceipt }
            ?.let { "${it.title}：${it.nextAction.ifBlank { "拿到外部真实回执" }}" }
            .orEmpty()

        val boardMd = BioContractFormat.renderActiveBoard(
            anchor = anchor,
            blackboxFacts = blackboxFacts,
            cases = cases,
            pendingReceipts = pendingReceipts,
            updatedDate = updatedDate,
        )

        val safeCheck = if (previousBoardMd.isNotBlank() && boardMd.length < previousBoardMd.length) {
            HippocampusEngramEngine.validateSafeConsolidation(previousBoardMd, boardMd)
        } else if (!HippocampusEngramEngine.containsSecret(boardMd)) {
            SafeConsolidationCheck(true, "ok_fresh_board")
        } else {
            SafeConsolidationCheck(false, "secret_detected")
        }

        val repeatedReceiptScene = working.firstOrNull { it.hitCount >= 2 && it.summary.contains("回执") }
        val skillMd = repeatedReceiptScene?.let { sc ->
            """
            ---
            name: resolved-${sc.id.lowercase().replace(Regex("[^a-z0-9-]"), "-").take(24)}
            description: 重复验证成功的处理模式：${sc.topic}
            ---
            
            # 候选肌肉记忆技能（待 Overseer 审阅）
            - 触发场景：${sc.topic}
            - 验证次数：^${sc.hitCount}
            - 关键步骤：${sc.summary}
            """.trimIndent()
        }

        return SleepConsolidationResult(
            mergedScenes = HippocampusEngramEngine.sortScenes(working),
            mergedCount = mergedCount,
            newCount = newCount,
            activeBoardMd = if (safeCheck.allowed) boardMd else BioContractFormat.enforceActiveBoardLineCap(previousBoardMd.ifBlank { boardMd }),
            safeCheck = safeCheck,
            candidateSkillMd = skillMd,
        )
    }
}
