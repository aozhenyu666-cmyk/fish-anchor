package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AccountabilityEscalator
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AntiFluffValidator
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EscalationTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V76ProactivityAndMotionTest {

    @Test
    fun `accountability escalator ladder tightens retry, bank penalty, rescue, and blacklist across strikes`() {
        val strike1 = AccountabilityEscalator.onPopupEscapedOrIgnored(0)
        assertEquals(1, strike1.nextStreak)
        assertEquals(EscalationTier.SHORT_PURSUIT, strike1.tier)
        assertEquals(8, strike1.retryDelayMin)
        assertEquals(0, strike1.breakBankPenaltyMin)
        assertFalse(strike1.activateRescueMode)
        assertFalse(strike1.tightenBlacklist)

        val strike2 = AccountabilityEscalator.onPopupEscapedOrIgnored(strike1.nextStreak)
        assertEquals(2, strike2.nextStreak)
        assertEquals(EscalationTier.BANK_PENALTY_RESCUE, strike2.tier)
        assertEquals(5, strike2.retryDelayMin)
        assertEquals(5, strike2.breakBankPenaltyMin)
        assertTrue(strike2.activateRescueMode)
        assertFalse(strike2.tightenBlacklist)

        val strike3 = AccountabilityEscalator.onPopupEscapedOrIgnored(strike2.nextStreak)
        assertEquals(3, strike3.nextStreak)
        assertEquals(EscalationTier.SHIZUKU_TIGHTEN_RESCUE, strike3.tier)
        assertEquals(5, strike3.retryDelayMin)
        assertEquals(10, strike3.breakBankPenaltyMin)
        assertTrue(strike3.activateRescueMode)
        assertTrue(strike3.tightenBlacklist)
    }

    @Test
    fun `snooze quota allows 2 free 20m delays then requires concrete reason and deducts penalty`() {
        val free1 = AccountabilityEscalator.evaluateSnoozeRequest(0, "")
        assertTrue(free1.allowed)
        assertEquals(20, free1.delayMin)
        assertEquals(0, free1.penaltyMin)

        val free2 = AccountabilityEscalator.evaluateSnoozeRequest(1, "")
        assertTrue(free2.allowed)
        assertEquals(20, free2.delayMin)
        assertEquals(0, free2.penaltyMin)

        val vagueBlocked = AccountabilityEscalator.evaluateSnoozeRequest(2, "有点事")
        assertFalse(vagueBlocked.allowed)
        assertTrue(vagueBlocked.requiresReason)

        val shortBlocked = AccountabilityEscalator.evaluateSnoozeRequest(2, "出门")
        assertFalse(shortBlocked.allowed)

        val concreteAllowed = AccountabilityEscalator.evaluateSnoozeRequest(2, "带爸去医院取药排队中")
        assertTrue(concreteAllowed.allowed)
        assertEquals(10, concreteAllowed.delayMin)
        assertEquals(AccountabilityEscalator.EXTRA_SNOOZE_PENALTY_MIN, concreteAllowed.penaltyMin)
    }

    @Test
    fun `anti-fluff v2 blocks empty slogans and detects usage telemetry study claim mismatch`() {
        val sloganOnly = AntiFluffValidator.validate("因为今天有点累所以我应该调整状态好好努力提高效率")
        assertFalse(sloganOnly.passed)

        val concreteThought = AntiFluffValidator.validate(
            "因为资料分析基期看错所以先圈时间再做P14第2篇前5题",
        )
        assertTrue(concreteThought.passed)

        // Phone logged 0m core + 30m distraction while user claims "刚学完看书..." without offline flag
        val mismatchBlocked = AntiFluffValidator.validate(
            rawInput = "因为刚学完看书所以先歇一会儿，刚才做了很多资料分析题",
            todayCoreMin = 0,
            todayDistractionMin = 30,
            offlineStudyDeclared = false,
        )
        assertFalse(mismatchBlocked.passed)

        val mismatchClearedWithOffline = AntiFluffValidator.validate(
            rawInput = "因为刚学完看书所以先整理错题，刚才在纸质题本做了P18资料分析10题",
            todayCoreMin = 0,
            todayDistractionMin = 30,
            offlineStudyDeclared = true,
        )
        assertTrue(mismatchClearedWithOffline.passed)
    }

    @Test
    fun `idle drift nudge triggers only after 45m awake stagnation with repeated phone unlocks`() {
        val anchorMs = 1_796_600_000_000L
        // Too early (30m) -> false
        assertFalse(
            AccountabilityEscalator.shouldTriggerIdleDriftNudge(
                nowWallMs = anchorMs + 30 * 60_000L,
                lastActiveAnchorWallMs = anchorMs,
                todayCoreMin = 10,
                lastRecordedCoreMin = 10,
                todayUnlocks = 12,
                lastRecordedUnlocks = 6,
            ),
        )
        // Core study increased -> false
        assertFalse(
            AccountabilityEscalator.shouldTriggerIdleDriftNudge(
                nowWallMs = anchorMs + 50 * 60_000L,
                lastActiveAnchorWallMs = anchorMs,
                todayCoreMin = 25,
                lastRecordedCoreMin = 10,
                todayUnlocks = 12,
                lastRecordedUnlocks = 6,
            ),
        )
        // >=45m gap + 0 core progress + >=4 unlocks -> true
        assertTrue(
            AccountabilityEscalator.shouldTriggerIdleDriftNudge(
                nowWallMs = anchorMs + 48 * 60_000L,
                lastActiveAnchorWallMs = anchorMs,
                todayCoreMin = 10,
                lastRecordedCoreMin = 10,
                todayUnlocks = 11,
                lastRecordedUnlocks = 6,
            ),
        )
    }
}
