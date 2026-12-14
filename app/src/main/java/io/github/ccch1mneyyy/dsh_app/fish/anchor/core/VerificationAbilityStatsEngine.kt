package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import kotlin.math.roundToInt

data class VerificationAbilityReport(
    val slots7d: Int,
    val slots30d: Int,
    val activeDays7d: Int,
    val activeDays30d: Int,
    val avgDailySlots7d: Double,
    val avgDailySlots30d: Double,
    val trendLabel: String,
    val photoProofRatioPct: Int,
    val fastQuizSlots30d: Int,
    val quizAccuracyPct: Int,
    val totalBankAwardMin30d: Int,
    val summaryLine: String,
)

object VerificationAbilityStatsEngine {
    private const val DAY_MS = 86_400_000L

    fun evaluate(
        unitsLast30d: List<VerificationUnitRow>,
        quizAttempts: Int,
        quizWrong: Int,
        nowWallMs: Long = System.currentTimeMillis(),
    ): VerificationAbilityReport {
        val start30 = nowWallMs - 30L * DAY_MS
        val start7 = nowWallMs - 7L * DAY_MS
        val scoped = unitsLast30d.filter { it.createdAt in start30..nowWallMs }
        val in7 = scoped.filter { it.createdAt >= start7 }
        val prior23 = scoped.filter { it.createdAt < start7 }

        val slots7d = in7.size
        val slots30d = scoped.size
        val activeDays7d = in7.map { it.day }.filter { it.isNotBlank() }.distinct().size
        val activeDays30d = scoped.map { it.day }.filter { it.isNotBlank() }.distinct().size

        val avg7 = slots7d / 7.0
        val avg30 = slots30d / 30.0
        val avgPrior23 = prior23.size / 23.0
        val trendLabel = when {
            slots30d == 0 -> "平稳"
            avg7 >= avgPrior23 * 1.15 && slots7d >= 2 -> "上升"
            avgPrior23 > 0.0 && avg7 <= avgPrior23 * 0.75 -> "回落"
            else -> "平稳"
        }

        val withPhoto = scoped.count { it.screenshotHash.trim().isNotEmpty() }
        val photoRatioPct = if (slots30d > 0) ((withPhoto * 100.0) / slots30d).roundToInt().coerceIn(0, 100) else 0
        val fastQuizSlots = scoped.count { row ->
            val n = row.noteText
            n.contains("连刷") || n.contains("快通")
        }

        val safeAttempts = quizAttempts.coerceAtLeast(0)
        val safeWrong = quizWrong.coerceIn(0, safeAttempts)
        val quizAccPct = if (safeAttempts > 0) {
            (((safeAttempts - safeWrong) * 100.0) / safeAttempts).roundToInt().coerceIn(0, 100)
        } else 0
        val totalBankMin = scoped.sumOf { it.bankAwardMin.coerceAtLeast(0) }

        val summary = if (slots30d == 0 && safeAttempts == 0) {
            "近 30 天尚无核销记录 · 完成第 1 次验收或 6 题快通后开始积累曲线"
        } else {
            "近7天 ${slots7d}格/${activeDays7d}天 · 近30天 ${slots30d}格（$trendLabel）· 题库正确率 ${quizAccPct}% · 实图实证 ${photoRatioPct}%"
        }

        return VerificationAbilityReport(
            slots7d = slots7d,
            slots30d = slots30d,
            activeDays7d = activeDays7d,
            activeDays30d = activeDays30d,
            avgDailySlots7d = avg7,
            avgDailySlots30d = avg30,
            trendLabel = trendLabel,
            photoProofRatioPct = photoRatioPct,
            fastQuizSlots30d = fastQuizSlots,
            quizAccuracyPct = quizAccPct,
            totalBankAwardMin30d = totalBankMin,
            summaryLine = summary,
        )
    }
}
