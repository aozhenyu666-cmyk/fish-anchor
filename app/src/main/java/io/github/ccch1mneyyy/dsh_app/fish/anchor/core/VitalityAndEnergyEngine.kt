package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import android.content.Context
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextPrefs

data class VitalityRecommendation(
    val bandCode: String, val bandLabel: String, val targetSlots: Int, val defaultSliceMin: Int, val slotsPerPass: Int,
    val recommendVoiceOnly: Boolean,
)

data class VitalitySnapshot(
    val mentalEnergy: Int, val bodyVitality: Int, val bandCode: String, val bandLabel: String, val targetSlots: Int,
    val defaultSliceMin: Int, val slotsPerPass: Int, val recommendVoiceOnly: Boolean, val l0RecoveryUntilMs: Long,
    val l0RemainingSec: Int,
) {
    val l0Active: Boolean get() = l0RemainingSec > 0

    fun toMap(): Map<String, Any?> = linkedMapOf(
        "mentalEnergy" to mentalEnergy, "bodyVitality" to bodyVitality,
        "bandCode" to bandCode, "bandLabel" to bandLabel,
        "targetSlots" to targetSlots, "defaultSliceMin" to defaultSliceMin,
        "slotsPerPass" to slotsPerPass, "recommendVoiceOnly" to recommendVoiceOnly,
        "l0RecoveryUntilMs" to l0RecoveryUntilMs, "l0RemainingSec" to l0RemainingSec,
        "l0Active" to l0Active,
    )
}

/**
 * Dual-track MentalEnergy (0..100) + BodyVitality (0..100) automatic estimator (0 extra tables).
 * Drives adaptive 3/6/8 slot tiers, default slice length, and free 10m L0 guilt-free recovery.
 */
@Deprecated("Frozen/Retired in v28.2 — replaced by BioCognitiveCoordinator")
object VitalityAndEnergyEngine {
    const val L0_RECOVERY_MS = 10 * 60_000L

    fun initialMorning(keptCurfewYesterday: Boolean): Pair<Int, Int> =
        (if (keptCurfewYesterday) 95 else 85) to 90

    fun applyDelta(mental: Int, body: Int, event: String): Pair<Int, Int> = when (event.uppercase()) {
        "DEEP_SLICE" -> (mental - 12).coerceIn(0, 100) to body.coerceIn(0, 100)
        "GREY_SLIP_15M" -> (mental - 15).coerceIn(0, 100) to body.coerceIn(0, 100)
        "MEDITATION" -> (mental + 12).coerceIn(0, 100) to body.coerceIn(0, 100)
        "L0_RECOVERY" -> (mental + 18).coerceIn(0, 100) to (body + 12).coerceIn(0, 100)
        "MIDDAY_REST" -> (mental + 25).coerceIn(0, 100) to (body + 20).coerceIn(0, 100)
        "SCREEN_ON_15M" -> mental.coerceIn(0, 100) to (body - 12).coerceIn(0, 100)
        else -> mental.coerceIn(0, 100) to body.coerceIn(0, 100)
    }

    fun recommendFromMental(mental: Int): VitalityRecommendation = when {
        mental > 65 -> VitalityRecommendation("sprint", "冲刺", 8, 25, 2, false)
        mental >= 35 -> VitalityRecommendation("normal", "常态", 6, 15, 2, false)
        else -> VitalityRecommendation("recovery", "残血", 3, 10, 2, true)
    }

    fun isL0Active(untilMs: Long, nowMs: Long = System.currentTimeMillis()): Boolean = untilMs > nowMs

    fun shouldAutoUnlockL0(completedFullToday: Int, mental: Int): Boolean =
        (completedFullToday > 0 && completedFullToday % 2 == 0) || mental < 25

    fun ensureDailyInit(ctx: Context, nowMs: Long = System.currentTimeMillis()) {
        val day = NextDb.todayKey(nowMs)
        if (NextPrefs.vitalityDay(ctx) != day) {
            val (m, b) = initialMorning(NextPrefs.keptCurfewYesterday(ctx, day))
            NextPrefs.setVitality(ctx, day, m, b)
        }
    }

    fun applyEvent(ctx: Context, event: String, nowMs: Long = System.currentTimeMillis()): VitalitySnapshot {
        ensureDailyInit(ctx, nowMs)
        val day = NextDb.todayKey(nowMs)
        val (m, b) = applyDelta(NextPrefs.mentalEnergy(ctx), NextPrefs.bodyVitality(ctx), event)
        NextPrefs.setVitality(ctx, day, m, b)
        return snapshot(ctx, nowMs)
    }

    fun startL0Recovery(ctx: Context, nowMs: Long = System.currentTimeMillis()): Long {
        val until = nowMs + L0_RECOVERY_MS
        NextPrefs.setL0RecoveryUntilMs(ctx, until)
        NextPrefs.setL0RecoverySettledForMs(ctx, 0L)
        return until
    }

    fun snapshot(ctx: Context, nowMs: Long = System.currentTimeMillis()): VitalitySnapshot {
        ensureDailyInit(ctx, nowMs)
        val m = NextPrefs.mentalEnergy(ctx)
        val b = NextPrefs.bodyVitality(ctx)
        val rec = recommendFromMental(m)
        val until = NextPrefs.l0RecoveryUntilMs(ctx)
        val remSec = if (until > nowMs) ((until - nowMs + 999L) / 1000L).toInt().coerceAtLeast(1) else 0
        return VitalitySnapshot(m, b, rec.bandCode, rec.bandLabel, rec.targetSlots, rec.defaultSliceMin, rec.slotsPerPass, rec.recommendVoiceOnly, until, remSec)
    }
}
