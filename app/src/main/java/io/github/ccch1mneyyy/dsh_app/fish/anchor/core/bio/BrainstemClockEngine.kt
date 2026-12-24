package io.github.ccch1mneyyy.dsh_app.fish.anchor.core.bio

import kotlin.math.exp
import kotlin.math.floor

/**
 * System 2 · Brainstem Biological Clock (pure JVM, zero LLM).
 * - Closed-form exponential decay over explicit 30-minute integration slots (never collapses long silence into 1 tick).
 * - Unresolved matters NEVER decay with time; only an external collision receipt clears their weight to 0.0.
 * - Single-writer contract: every step returns a fresh immutable [BrainstemState].
 */
data class BrainstemState(
    val valence: Double = 0.0,         // -1.0 .. +1.0 (baseline 0.0, tau = 180m)
    val arousal: Double = 0.35,        // 0.0 .. 1.0 (baseline 0.35, tau = 45m)
    val dominance: Double = 0.5,       // 0.0 .. 1.0 (baseline 0.5, tau = 120m)
    val needConnection: Double = 0.2,  // 0.0 .. 1.0 (tau = 240m, +0.18 * activity)
    val needStimulation: Double = 0.2, // 0.0 .. 1.0 (tau = 120m, +0.14 * activity)
    val needClosure: Double = 0.2,     // 0.0 .. 1.0 (tau = 360m, +0.12 * activity)
    val lastIntegratedMs: Long = 0L,
    val integratedSlotCount: Int = 0,
    val quietMinutes: Int = 0,
)

data class SilenceGateDecision(
    val allowSpeak: Boolean,
    val reason: String,
    val drowsiness: Double,
)

object BrainstemClockEngine {
    const val SLOT_MINUTES = 30
    const val SLOT_MS = SLOT_MINUTES * 60_000L

    const val TAU_VALENCE_MIN = 180.0
    const val TAU_AROUSAL_MIN = 45.0
    const val TAU_DOMINANCE_MIN = 120.0
    const val TAU_NEED_CONNECTION_MIN = 240.0
    const val TAU_NEED_STIMULATION_MIN = 120.0
    const val TAU_NEED_CLOSURE_MIN = 360.0

    const val BASE_VALENCE = 0.0
    const val BASE_AROUSAL = 0.35
    const val BASE_DOMINANCE = 0.5

    /** Closed-form exponential relaxation toward baseline. */
    fun decay(value: Double, baseline: Double, dtMin: Double, tauMin: Double): Double {
        if (dtMin <= 0.0 || tauMin <= 0.0) return value
        return baseline + (value - baseline) * exp(-dtMin / tauMin)
    }

    /**
     * Advance state across explicit 30-minute slots from [lastIntegratedMs] to [nowMs].
     * Example: 15 hours silent = 30 pure decay slots (NOT 1 single read).
     * Catch-up across reboot/sleep gaps is automatic and deterministic.
     */
    fun integrateSlots(
        state: BrainstemState,
        lastIntegratedMs: Long,
        nowMs: Long,
        slotActivities: List<Double> = emptyList(),
    ): BrainstemState {
        if (lastIntegratedMs <= 0L) {
            return state.copy(lastIntegratedMs = nowMs)
        }
        val deltaMs = (nowMs - lastIntegratedMs).coerceAtLeast(0L)
        val slotCount = floor(deltaMs.toDouble() / SLOT_MS.toDouble()).toInt().coerceAtMost(336) // cap 7 days catch-up
        if (slotCount <= 0) {
            return state
        }

        var v = state.valence
        var a = state.arousal
        var d = state.dominance
        var nc = state.needConnection
        var ns = state.needStimulation
        var ncl = state.needClosure
        var quiet = state.quietMinutes
        val dt = SLOT_MINUTES.toDouble()

        for (i in 0 until slotCount) {
            val act = slotActivities.getOrNull(i)?.coerceIn(0.0, 1.0) ?: 0.0
            v = decay(v, BASE_VALENCE, dt, TAU_VALENCE_MIN)
            a = decay(a, BASE_AROUSAL, dt, TAU_AROUSAL_MIN)
            d = decay(d, BASE_DOMINANCE, dt, TAU_DOMINANCE_MIN)
            nc = (decay(nc, 0.0, dt, TAU_NEED_CONNECTION_MIN) + 0.18 * act).coerceIn(0.0, 1.0)
            ns = (decay(ns, 0.0, dt, TAU_NEED_STIMULATION_MIN) + 0.14 * act).coerceIn(0.0, 1.0)
            ncl = (decay(ncl, 0.0, dt, TAU_NEED_CLOSURE_MIN) + 0.12 * act).coerceIn(0.0, 1.0)
            quiet = if (act < 0.08) quiet + SLOT_MINUTES else 0
        }

        return state.copy(
            valence = v.coerceIn(-1.0, 1.0),
            arousal = a.coerceIn(0.0, 1.0),
            dominance = d.coerceIn(0.0, 1.0),
            needConnection = nc,
            needStimulation = ns,
            needClosure = ncl,
            lastIntegratedMs = lastIntegratedMs + slotCount * SLOT_MS,
            integratedSlotCount = state.integratedSlotCount + slotCount,
            quietMinutes = quiet,
        )
    }

    /**
     * Sleep gate `drowsinessOf`:
     * - >= 0.5: gradually drowsy
     * - >= 1.0: deep sleep window (suppresses proactive outreach)
     */
    fun drowsinessOf(hour: Int, minute: Int, continuousScreenOnMin: Int = 0): Double {
        val m = hour.coerceIn(0, 23) * 60 + minute.coerceIn(0, 59)
        val nightScore = when {
            m >= 23 * 60 + 30 || m < 6 * 60 + 30 -> 1.15
            m >= 22 * 60 + 30 -> 0.55 + ((m - (22 * 60 + 30)).toDouble() / 60.0) * 0.50
            m in (6 * 60 + 30) until (7 * 60 + 30) -> 0.55 * (1.0 - (m - (6 * 60 + 30)).toDouble() / 60.0)
            m in (12 * 60 + 45) until (13 * 60 + 45) -> 0.35
            else -> 0.08
        }
        val fatigue = (continuousScreenOnMin.coerceAtLeast(0) / 180.0).coerceAtMost(0.4)
        return (nightScore + fatigue).coerceIn(0.0, 1.5)
    }

    /** Silence is a first-class legitimate output. */
    fun silenceGate(
        state: BrainstemState,
        hour: Int,
        minute: Int,
        continuousScreenOnMin: Int = 0,
        quietMinOverride: Int? = null,
    ): SilenceGateDecision {
        val drowsy = drowsinessOf(hour, minute, continuousScreenOnMin)
        val quiet = quietMinOverride ?: state.quietMinutes
        if (drowsy >= 1.0) {
            return SilenceGateDecision(false, "sleep_window", drowsy)
        }
        if (drowsy >= 0.7 && state.needClosure < 0.75) {
            return SilenceGateDecision(false, "drowsy_soft_mute", drowsy)
        }
        if (quiet < 15 && state.arousal < 0.75) {
            return SilenceGateDecision(false, "recent_activity_no_interrupt", drowsy)
        }
        return SilenceGateDecision(true, "open", drowsy)
    }

    /**
     * Unresolved matter burden NEVER decays naturally.
     * Cleared to 0.0 ONLY when an external real-world collision receipt exists.
     */
    fun unresolvedWeight(ageDays: Double, hasExternalReceipt: Boolean): Double {
        if (hasExternalReceipt) return 0.0
        return 0.15 + 0.12 * ageDays.coerceAtLeast(0.0)
    }
}
