package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ActiveVerdictEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchLedgerAnalytics
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchLogRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchOutcome
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.VerdictContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.VerdictPrimaryAction
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.VerdictSeverity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V79DispatchAndVerdictTest {

    @Test
    fun activeVerdictPrioritizesActiveLockEveningAndRedCardLockdown() {
        val activeLock = ActiveVerdictEngine.judge(
            VerdictContext(
                hourOfDay = 15,
                activeMicroBlockRemainingMin = 12,
                activeMicroBlockLabel = "资料分析第14页",
                unansweredStreak = 3,
            ),
        )
        assertEquals(VerdictSeverity.IN_SESSION_GREEN, activeLock.severity)
        assertEquals(VerdictPrimaryAction.RESUME_ACTIVE_LOCK, activeLock.primaryAction)
        assertTrue(activeLock.spokenScript.contains("12"))
        assertFalse(activeLock.autoFreezeEntertainment)

        val evening = ActiveVerdictEngine.judge(
            VerdictContext(
                hourOfDay = 21,
                eveningSettledToday = false,
                todayCoreMin = 120,
            ),
        )
        assertEquals(VerdictSeverity.SETTLE_INDIGO, evening.severity)
        assertEquals(VerdictPrimaryAction.OPEN_EVENING_SETTLE, evening.primaryAction)

        val redCard = ActiveVerdictEngine.judge(
            VerdictContext(
                hourOfDay = 14,
                unansweredStreak = 2,
                todayEntMin = 25,
                tomorrowFirstStep = "翻开行测第42页做5题",
            ),
        )
        assertEquals(VerdictSeverity.LOCKDOWN_RED, redCard.severity)
        assertEquals(VerdictPrimaryAction.ENTER_LOCK_15M, redCard.primaryAction)
        assertEquals(15, redCard.recommendedLockMin)
        assertTrue(redCard.autoFreezeEntertainment)
        assertTrue(redCard.spokenScript.contains("红牌"))
    }

    @Test
    fun activeVerdictRoutesAiQueueUrgentTaskIceBreakerAndDeepSession() {
        val aiQueue = ActiveVerdictEngine.judge(
            VerdictContext(
                hourOfDay = 10,
                queuedAiPushCount = 2,
            ),
        )
        assertEquals(VerdictPrimaryAction.CONSUME_AI_PUSH, aiQueue.primaryAction)
        assertTrue(aiQueue.primaryButtonLabel.contains("2"))

        val urgentReal = ActiveVerdictEngine.judge(
            VerdictContext(
                hourOfDay = 10,
                hasUrgentRealTask24h = true,
                urgentRealTaskTitle = "缴电费并打印体检表",
            ),
        )
        assertEquals(VerdictPrimaryAction.START_REAL_TASK_LOCK, urgentReal.primaryAction)
        assertTrue(urgentReal.spokenScript.contains("缴电费"))

        val iceBreaker = ActiveVerdictEngine.judge(
            VerdictContext(
                hourOfDay = 9,
                todayCoreMin = 8,
                campaignTask3d = "完成基期比重20题",
            ),
        )
        assertEquals(VerdictPrimaryAction.ENTER_LOCK_15M, iceBreaker.primaryAction)
        assertEquals(15, iceBreaker.recommendedLockMin)

        val deepSession = ActiveVerdictEngine.judge(
            VerdictContext(
                hourOfDay = 16,
                todayCoreMin = 65,
                tomorrowFirstStep = "精刷言语片段15道",
            ),
        )
        assertEquals(VerdictPrimaryAction.ENTER_LOCK_45M, deepSession.primaryAction)
        assertEquals(45, deepSession.recommendedLockMin)
    }

    @Test
    fun dispatchLedgerAnalyticsComputesFulfillmentFocusTimeAndBankNet() {
        val rows = listOf(
            DispatchLogRow(1L, "2026-12-07", "opening_verdict", "红牌裁决", DispatchOutcome.DISPATCHED, 0, 0, "spoken", 100L),
            DispatchLogRow(2L, "2026-12-07", "focus_lock", "15m · 破冰", DispatchOutcome.LOCKED_IN, 0, 0, "start", 200L),
            DispatchLogRow(3L, "2026-12-07", "focus_lock", "15m · 破冰", DispatchOutcome.COMPLETED, 900, 5, "done", 300L),
            DispatchLogRow(4L, "2026-12-07", "cognitive_popup", "辩论拆解", DispatchOutcome.SNOOZED, 40, 0, "busy", 400L),
            DispatchLogRow(5L, "2026-12-07", "cognitive_popup", "用时照妖镜", DispatchOutcome.COMPLETED, 80, 3, "ok", 500L),
            DispatchLogRow(6L, "2026-12-07", "focus_lock", "破锁退场", DispatchOutcome.PENALIZED, 120, -5, "emergency", 600L),
            DispatchLogRow(7L, "2026-12-07", "break_withdraw", "B站 10m", DispatchOutcome.COMPLETED, 600, -10, "relax", 700L),
        )

        val stats = DispatchLedgerAnalytics.summarize(rows, dayCount = 1)
        // Actionable outcomes: 6 (locked_in 1 + completed 3 + snoozed 1 + penalized 1)
        // Fulfilled: locked_in(1) + completed(3) = 4 -> 4 * 100 / 6 = 66%
        assertEquals(6, stats.totalDispatched)
        assertEquals(3, stats.completedCount)
        assertEquals(1, stats.lockedInCount)
        assertEquals(1, stats.snoozedCount)
        assertEquals(1, stats.penalizedCount)
        assertEquals(66, stats.fulfillmentRatePct)
        assertEquals(15, stats.totalFocusMin)
        assertEquals(10, stats.totalBreakSpentMin)
        assertEquals(-7, stats.netBankDeltaMin)
        // Response sec rows within 1..1800 and COMPLETED/LOCKED_IN/SNOOZED/ESCAPED: 900, 40, 80, 600 -> avg 405
        assertEquals(405, stats.avgResponseSec)
        assertEquals(3, stats.channelBreakdown["focus_lock"])
    }

    @Test
    fun dispatchCountdownFormatsScheduledExpiredAndUnsetStates() {
        val now = 1_765_100_000_000L
        assertEquals("未排程", DispatchLedgerAnalytics.formatUpcomingCountdown(0L, now))
        assertEquals("已到期 · 待拉起", DispatchLedgerAnalytics.formatUpcomingCountdown(now - 5_000L, now))

        val in15Min = DispatchLedgerAnalytics.formatUpcomingCountdown(now + 15 * 60_000L, now)
        assertTrue(in15Min.startsWith("15m 后 ("))

        val in90Min = DispatchLedgerAnalytics.formatUpcomingCountdown(now + 90 * 60_000L, now)
        assertTrue(in90Min.startsWith("1h 30m 后 ("))
    }
}
