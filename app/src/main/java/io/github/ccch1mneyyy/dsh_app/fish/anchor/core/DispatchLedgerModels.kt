package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class DispatchOutcome(val code: String, val label: String) {
    DISPATCHED("dispatched", "已触发"),
    COMPLETED("completed", "已完成"),
    LOCKED_IN("locked_in", "已进锁机"),
    SNOOZED("snoozed", "延后20m"),
    ESCAPED("escaped", "逃逸/切走"),
    PENALIZED("penalized", "裁决罚扣"),
    OVERRIDDEN("overridden", "手动略过"),
    ;

    companion object {
        fun fromCode(raw: String?): DispatchOutcome =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: DISPATCHED
    }
}

data class DispatchLogRow(
    val id: Long,
    val day: String,
    val channel: String,
    val target: String,
    val outcome: DispatchOutcome,
    val durationSec: Int,
    val bankDeltaMin: Int,
    val verdictText: String,
    val createdAt: Long,
)

data class DispatchStatsSummary(
    val dayCount: Int,
    val totalDispatched: Int,
    val completedCount: Int,
    val lockedInCount: Int,
    val snoozedCount: Int,
    val escapedCount: Int,
    val penalizedCount: Int,
    val totalFocusMin: Int,
    val totalBreakSpentMin: Int,
    val netBankDeltaMin: Int,
    val fulfillmentRatePct: Int,
    val avgResponseSec: Int,
    val channelBreakdown: Map<String, Int>,
)

/**
 * Pure JVM analytics engine for scheduling records, focus-lock time accounting, and fulfillment metrics.
 */
object DispatchLedgerAnalytics {
    private val OUTCOMES_WITH_RESPONSE = setOf(
        DispatchOutcome.COMPLETED,
        DispatchOutcome.LOCKED_IN,
        DispatchOutcome.SNOOZED,
        DispatchOutcome.ESCAPED,
    )

    fun summarize(rows: List<DispatchLogRow>, dayCount: Int = 1): DispatchStatsSummary {
        var dispatchedRaw = 0
        var completed = 0
        var lockedIn = 0
        var snoozed = 0
        var escaped = 0
        var penalized = 0
        var overridden = 0
        var totalFocusSec = 0
        var totalBreakSpentMin = 0
        var netBankDeltaMin = 0
        var responseSumSec = 0
        var responseCount = 0
        val breakdown = LinkedHashMap<String, Int>()

        for (row in rows) {
            breakdown[row.channel] = (breakdown[row.channel] ?: 0) + 1
            netBankDeltaMin += row.bankDeltaMin
            when (row.outcome) {
                DispatchOutcome.DISPATCHED -> dispatchedRaw++
                DispatchOutcome.COMPLETED -> completed++
                DispatchOutcome.LOCKED_IN -> lockedIn++
                DispatchOutcome.SNOOZED -> snoozed++
                DispatchOutcome.ESCAPED -> escaped++
                DispatchOutcome.PENALIZED -> penalized++
                DispatchOutcome.OVERRIDDEN -> overridden++
            }
            val chLower = row.channel.lowercase(Locale.US)
            if (row.outcome == DispatchOutcome.COMPLETED &&
                (chLower.contains("lock") || chLower.contains("micro") || chLower.contains("focus"))
            ) {
                totalFocusSec += row.durationSec.coerceAtLeast(0)
            }
            if (row.bankDeltaMin < 0 && row.channel == "break_withdraw") {
                totalBreakSpentMin += -row.bankDeltaMin
            }
            if (row.durationSec in 1..1800 && row.outcome in OUTCOMES_WITH_RESPONSE) {
                responseSumSec += row.durationSec
                responseCount++
            }
        }

        val actionableCount = completed + lockedIn + snoozed + escaped + penalized + overridden
        val totalDispatched = dispatchedRaw.coerceAtLeast(actionableCount)
        val fulfillmentRatePct = if (actionableCount == 0) {
            0
        } else {
            (((completed + lockedIn) * 100) / actionableCount).coerceIn(0, 100)
        }
        val avgResponseSec = if (responseCount == 0) 0 else responseSumSec / responseCount

        return DispatchStatsSummary(
            dayCount = dayCount.coerceAtLeast(1),
            totalDispatched = totalDispatched,
            completedCount = completed,
            lockedInCount = lockedIn,
            snoozedCount = snoozed,
            escapedCount = escaped,
            penalizedCount = penalized,
            totalFocusMin = totalFocusSec / 60,
            totalBreakSpentMin = totalBreakSpentMin,
            netBankDeltaMin = netBankDeltaMin,
            fulfillmentRatePct = fulfillmentRatePct,
            avgResponseSec = avgResponseSec,
            channelBreakdown = breakdown,
        )
    }

    fun formatUpcomingCountdown(targetWallMs: Long, nowWallMs: Long = System.currentTimeMillis()): String {
        if (targetWallMs <= 0L) return "未排程"
        if (targetWallMs <= nowWallMs) return "已到期 · 待拉起"
        val remMin = ((targetWallMs - nowWallMs + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
        val hhmm = SimpleDateFormat("HH:mm", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("Asia/Shanghai")
        }.format(Date(targetWallMs))
        return if (remMin >= 60) {
            "${remMin / 60}h ${remMin % 60}m 后 ($hhmm)"
        } else {
            "${remMin}m 后 ($hhmm)"
        }
    }
}
