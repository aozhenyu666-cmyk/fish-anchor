package io.github.ccch1mneyyy.dsh_app.fish.anchor.core.bio

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * System 2 · Limbic Emotion Dynamics & Self-Reflection Feedback (pure JVM, zero LLM).
 * - Plutchik 8-dimension emotions with opponent-process subtraction (`netEmotions = max(0, A - B)`).
 * - Rumination stretching: `sadnessDecay = baseDecay * (1 - 0.5 * rumination)`.
 * - Non-commutative 2x2 quantum density matrix `DensityRho` for order effects (warm->cold != cold->warm).
 * - Strict projection rule: words only, NO floats/percentages, silence when within normal range.
 * - Turn-end assistant emotion reflection with negation window guard & out-of-list preservation.
 */
enum class PlutchikEmotion(val key: String, val zhWord: String) {
    JOY("joy", "轻快"),
    TRUST("trust", "踏实"),
    FEAR("fear", "警惕"),
    SURPRISE("surprise", "意外"),
    SADNESS("sadness", "低落"),
    DISGUST("disgust", "反感"),
    ANGER("anger", "憋火"),
    ANTICIPATION("anticipation", "惦记"),
}

data class DensityRho(
    val rho00: Double = 0.72,
    val rho11: Double = 0.28,
    val rho01Re: Double = 0.18,
    val rho01Im: Double = 0.08,
)

data class RelationshipTension(
    val connection: Double = 0.65,
    val curiosity: Double = 0.60,
    val patience: Double = 0.78,
    val boundary: Double = 0.35,
)

data class ReflectedEmotionState(
    val label: String,
    val intensity: Double,
    val outOfList: Boolean = false,
)

object LimbicEmotionEngine {
    const val TURN_DECAY = 0.9
    const val TAKEOVER_RETAIN = 0.35
    const val PROJECTION_THRESHOLD = 0.6

    private val NEGATION_WINDOW = listOf("不确定", "风险最低", "风险可控", "不用担心", "没必要", "不急", "不算", "谈不上")
    private val KNOWN_SELF_LABELS = listOf("平静", "惦记", "清醒", "无奈", "警惕", "憋火", "轻快", "踏实", "低落", "好奇", "愤怒")

    /** Opponent-process net felt emotions: never pass raw A without subtracting B. */
    fun netEmotions(aProcess: Map<String, Double>, bProcess: Map<String, Double>): Map<String, Double> {
        val keys = (aProcess.keys + bProcess.keys).distinct()
        return keys.associateWith { k ->
            ((aProcess[k] ?: 0.0) - (bProcess[k] ?: 0.0)).coerceIn(0.0, 1.0)
        }
    }

    /** Verduyn & Lavrijsen rumination modulation: sadness lingers longer when rumination is high. */
    fun sadnessDecayRate(baseDecay: Double, rumination: Double): Double =
        baseDecay * (1.0 - 0.5 * rumination.coerceIn(0.0, 1.0))

    /**
     * Apply non-commutative unitary kick on 2x2 density matrix `rho`.
     * Uses sequential rotations around Y (`theta`) then Z (`phi`) so `warm -> cold` != `cold -> warm`.
     */
    fun applyKick(rho: DensityRho, theta: Double, phi: Double): DensityRho {
        val cy = cos(theta * 0.5)
        val sy = sin(theta * 0.5)
        // U = Rz(phi) * Ry(theta): [[e^{-iphi/2} cy, -e^{-iphi/2} sy], [e^{iphi/2} sy, e^{iphi/2} cy]]
        val cp = cos(phi * 0.5)
        val sp = sin(phi * 0.5)
        val u00r = cp * cy; val u00i = -sp * cy
        val u01r = -cp * sy; val u01i = sp * sy
        val u10r = cp * sy; val u10i = sp * sy
        val u11r = cp * cy; val u11i = sp * cy

        fun cMul(ar: Double, ai: Double, br: Double, bi: Double) = (ar * br - ai * bi) to (ar * bi + ai * br)
        fun cAdd(a: Pair<Double, Double>, b: Pair<Double, Double>) = (a.first + b.first) to (a.second + b.second)

        // M = U * rho
        val r00 = rho.rho00 to 0.0; val r01 = rho.rho01Re to rho.rho01Im
        val r10 = rho.rho01Re to -rho.rho01Im; val r11 = rho.rho11 to 0.0
        val m00 = cAdd(cMul(u00r, u00i, r00.first, r00.second), cMul(u01r, u01i, r10.first, r10.second))
        val m01 = cAdd(cMul(u00r, u00i, r01.first, r01.second), cMul(u01r, u01i, r11.first, r11.second))
        val m10 = cAdd(cMul(u10r, u10i, r00.first, r00.second), cMul(u11r, u11i, r10.first, r10.second))
        val m11 = cAdd(cMul(u10r, u10i, r01.first, r01.second), cMul(u11r, u11i, r11.first, r11.second))

        // rho' = M * U^dagger
        val n00 = cAdd(cMul(m00.first, m00.second, u00r, -u00i), cMul(m01.first, m01.second, u01r, -u01i))
        val n01 = cAdd(cMul(m00.first, m00.second, u10r, -u10i), cMul(m01.first, m01.second, u11r, -u11i))
        val n11 = cAdd(cMul(m10.first, m10.second, u10r, -u10i), cMul(m11.first, m11.second, u11r, -u11i))

        val trace = (n00.first + n11.first).coerceAtLeast(1e-9)
        return DensityRho(
            rho00 = (n00.first / trace).coerceIn(0.0, 1.0),
            rho11 = (n11.first / trace).coerceIn(0.0, 1.0),
            rho01Re = n01.first / trace,
            rho01Im = n01.second / trace,
        )
    }

    /** Project valence center from density matrix (includes coherence term `2 * Re(rho01)`). */
    fun padCentreFromRho(rho: DensityRho): Double =
        ((rho.rho00 - rho.rho11) + 0.45 * (2.0 * rho.rho01Re)).coerceIn(-1.0, 1.0)

    /** Update independent relationship tension based on user behavior signals. */
    fun updateTension(
        current: RelationshipTension,
        evasiveOrNoShow: Boolean,
        concreteFollowThrough: Boolean,
        deepHonestShare: Boolean,
    ): RelationshipTension {
        var conn = current.connection
        var cur = current.curiosity
        var pat = current.patience
        var bnd = current.boundary
        if (evasiveOrNoShow) {
            pat = (pat - 0.14).coerceIn(0.1, 1.0)
            bnd = (bnd + 0.12).coerceIn(0.1, 1.0)
            conn = (conn - 0.05).coerceIn(0.15, 1.0)
        }
        if (concreteFollowThrough) {
            pat = (pat + 0.10).coerceIn(0.1, 1.0)
            conn = (conn + 0.08).coerceIn(0.15, 1.0)
            bnd = (bnd - 0.05).coerceIn(0.1, 1.0)
        }
        if (deepHonestShare) {
            conn = (conn + 0.10).coerceIn(0.15, 1.0)
            cur = (cur + 0.08).coerceIn(0.1, 1.0)
        }
        return RelationshipTension(conn, cur, pat, bnd)
    }

    /**
     * Golden projection law: "report words, never numbers; silence when normal".
     * Zero digits or decimals may ever appear in the returned string.
     */
    fun projectActiveChannels(
        feltNetEmotions: Map<String, Double>,
        tension: RelationshipTension,
    ): String {
        val active = mutableListOf<Pair<Double, String>>()
        for (e in PlutchikEmotion.entries) {
            val v = feltNetEmotions[e.key] ?: 0.0
            if (v >= PROJECTION_THRESHOLD) {
                val word = if (v >= 0.8) "明显${e.zhWord}" else "有点${e.zhWord}"
                active.add(v to word)
            }
        }
        if (tension.patience <= 0.45) active.add((1.0 - tension.patience) to "略微没耐心")
        if (tension.boundary >= 0.68) active.add(tension.boundary to "保持点分寸边界")
        if (tension.connection >= 0.82) active.add(tension.connection to "挺熟络")
        if (active.isEmpty()) return ""
        return active.sortedByDescending { it.first }.take(3).joinToString("、") { it.second }
    }

    /**
     * Turn-end assistant emotion reflection:
     * - Rule-first with negation protection window (guards "不确定"/"风险最低"/"风险可控").
     * - Same label: `max(old * 0.9, new)`.
     * - Switched label: retain `old * 0.35` residue only when stronger.
     * - NEVER silently rewrite out-of-list labels; tag them `outOfList = true`.
     */
    fun reflectAssistantTurn(
        previous: ReflectedEmotionState,
        assistantReply: String,
        explicitDetectedLabel: String? = null,
        explicitIntensity: Double? = null,
    ): ReflectedEmotionState {
        val text = assistantReply.trim()
        val rawLabel: String
        val rawIntensity: Double

        if (!explicitDetectedLabel.isNullOrBlank()) {
            rawLabel = explicitDetectedLabel.trim()
            rawIntensity = (explicitIntensity ?: 0.7).coerceIn(0.0, 1.0)
        } else {
            val protected = NEGATION_WINDOW.any { text.contains(it) }
            val pair = when {
                !protected && (text.contains("不对") || text.contains("打脸") || text.contains("别绕")) -> "警惕" to 0.72
                !protected && (text.contains("气话") || text.contains("憋屈") || text.contains("堵死")) -> "惦记" to 0.68
                !protected && (text.contains("敷衍") || text.contains("放鸽子") || text.contains("又躲")) -> "无奈" to 0.66
                !protected && (text.contains("生气") || text.contains("离谱") || text.contains("火大")) -> "憋火" to 0.70
                !protected && (text.contains("弄清") || text.contains("查出来") || text.contains("破局")) -> "踏实" to 0.65
                else -> "平静" to 0.40
            }
            rawLabel = pair.first
            rawIntensity = pair.second
        }

        val decayedOld = previous.intensity * TURN_DECAY
        val mergedLabel: String
        val mergedIntensity: Double
        if (rawLabel == previous.label) {
            mergedLabel = rawLabel
            mergedIntensity = maxOf(decayedOld, rawIntensity).coerceIn(0.0, 1.0)
        } else if (rawIntensity >= previous.intensity * TAKEOVER_RETAIN) {
            mergedLabel = rawLabel
            mergedIntensity = maxOf(rawIntensity, previous.intensity * TAKEOVER_RETAIN).coerceIn(0.0, 1.0)
        } else {
            mergedLabel = previous.label
            mergedIntensity = (previous.intensity * TAKEOVER_RETAIN).coerceIn(0.0, 1.0)
        }
        val outOfList = mergedLabel !in KNOWN_SELF_LABELS
        return ReflectedEmotionState(label = mergedLabel, intensity = mergedIntensity, outOfList = outOfList)
    }

    /** Utility used by tests/UI to ensure no decimal numbers leak into prompt text. */
    fun hasNumericLeak(projected: String): Boolean = Regex("""\d+(\.\d+)?""").containsMatchIn(projected)
}
