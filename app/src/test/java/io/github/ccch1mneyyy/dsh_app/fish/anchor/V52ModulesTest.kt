package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorLedger
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MaintenanceWindowPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PackageFreezePolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PlanBlock
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PlanQueueState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ReceiptRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V52ModulesTest {
    @Test
    fun `package freeze policy never suspends dialer sms gemini ime or launcher`() {
        val raw = listOf(
            "tv.danmaku.bili",
            "com.google.android.apps.bard",
            "com.google.android.googlequicksearchbox",
            "com.android.phone",
            "com.vivo.dialer",
            "com.vivo.mms",
            "com.sohu.inputmethod.sogou.vivo",
            "com.vivo.camera",
            "io.github.ccch1mneyyy.dsh_app.fish.anchor",
            "tv.danmaku.bili; rm -rf /",
        )
        val targets = PackageFreezePolicy.sanitizeFreezeTargets(raw)
        assertEquals(listOf("tv.danmaku.bili"), targets)
        val cmd = PackageFreezePolicy.buildSuspendShellCmd(targets)
        assertTrue(cmd.contains("pm suspend --user 0"))
        assertTrue(cmd.contains("tv.danmaku.bili"))
    }

    @Test
    fun `maintenance window locks protected fields outside 22_00_to_22_30 after onboarding seal`() {
        val unsealed = AnchorConfig(onboardingSealed = false, lockEnabled = true)
        val (firstSave, blockedUnsealed) = MaintenanceWindowPolicy.enforceProtectedUpdate(
            oldCfg = unsealed,
            newCfg = unsealed.copy(onboardingSealed = true, scheduledSilenceMinutes = listOf(9 * 60)),
            minuteOfDay = 10 * 60,
        )
        assertFalse(blockedUnsealed)
        assertTrue(firstSave.onboardingSealed)

        // Outside 22:00-22:30 -> disabling lock or freeze or changing silence schedule must be blocked & reverted
        val (afterOutside, blockedOutside) = MaintenanceWindowPolicy.enforceProtectedUpdate(
            oldCfg = firstSave,
            newCfg = firstSave.copy(lockEnabled = false, shizukuFreezeEnabled = false, randomSilenceEnabled = false),
            minuteOfDay = 14 * 60,
        )
        assertTrue(blockedOutside)
        assertTrue(afterOutside.lockEnabled)
        assertTrue(afterOutside.shizukuFreezeEnabled)
        assertFalse(afterOutside.randomSilenceEnabled) // non-protected field can still toggle

        // Inside 22:00-22:30 -> protected edits succeed
        val (afterInside, blockedInside) = MaintenanceWindowPolicy.enforceProtectedUpdate(
            oldCfg = firstSave,
            newCfg = firstSave.copy(scheduledSilenceMinutes = listOf(8 * 60, 20 * 60)),
            minuteOfDay = 22 * 60 + 15,
        )
        assertFalse(blockedInside)
        assertEquals(listOf(8 * 60, 20 * 60), afterInside.scheduledSilenceMinutes)
    }

    @Test
    fun `plan queue completes active block records breakpoint and promotes next block`() {
        var queue = PlanQueueState().replaceWithPlan(
            listOf(
                PlanBlock("b1", "块一", 30, "图1", 10),
                PlanBlock("b2", "块二", 40, "图2", 15),
            ),
            nowWall = 1_000L,
        )
        assertEquals("b1", queue.currentBlock()?.id)
        queue = queue.completeCurrentBlock("卡在第3题公式推导", nowWall = 2_000L)
        assertEquals("b2", queue.currentBlock()?.id)
        assertEquals("卡在第3题公式推导", queue.lastBreakpoint)
        assertEquals(1, queue.remainingCount())
    }

    @Test
    fun `fallback ledger enforces daily cap 2 and forbids consecutive fallback until real PASS`() {
        val day = "2026-12-04"
        var ledger = AnchorLedger()
        assertTrue(ledger.fallbackLedger.canStartFallback(day, 2).first)

        // 1st fallback succeeds, but immediately blocks consecutive 2nd fallback
        ledger = ledger.recordFallbackCompleted(day, rewardMin = 3)
        val consec = ledger.fallbackLedger.canStartFallback(day, 2)
        assertFalse(consec.first)

        // Completing a real 【DFY_PASS】 clears consecutive lock, allowing 2nd fallback of the day
        ledger = ledger.recordReceipt(
            ReceiptRecord(atWall = 5_000L, day = day, code = "AB23", result = "PASS", task = "完成块1", did = "完成块1提交截图", score = 80, rewardMin = 15),
            day = day,
        )
        assertTrue(ledger.fallbackLedger.canStartFallback(day, 2).first)

        // 2nd fallback hits daily cap 2 -> blocked even after another PASS
        ledger = ledger.recordFallbackCompleted(day, rewardMin = 3)
        ledger = ledger.recordReceipt(
            ReceiptRecord(atWall = 9_000L, day = day, code = "CD45", result = "PASS", task = "完成块2", did = "完成块2提交截图", score = 85, rewardMin = 15),
            day = day,
        )
        val atCap = ledger.fallbackLedger.canStartFallback(day, 2)
        assertFalse(atCap.first)
    }
}
