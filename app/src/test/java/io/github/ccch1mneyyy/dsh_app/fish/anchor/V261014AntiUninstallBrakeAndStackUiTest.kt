package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AntiUninstallBrakeEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V261014AntiUninstallBrakeAndStackUiTest {

    @Test
    fun brakeAllowsImmediateToggleWhenDisarmedOrInMaintenance() {
        val d1 = AntiUninstallBrakeEngine.evaluateDisarmAttempt(
            antiUninstallEnabled = false,
            maintenanceWindowActive = false,
            brakeReadyAtMs = 0L,
            nowMs = 1_000L,
        )
        assertTrue(d1.allowDisarmNow)
        assertEquals(AntiUninstallBrakeEngine.Status.DISARMED, d1.status)

        val d2 = AntiUninstallBrakeEngine.evaluateDisarmAttempt(
            antiUninstallEnabled = true,
            maintenanceWindowActive = true,
            brakeReadyAtMs = 0L,
            nowMs = 1_000L,
        )
        assertTrue(d2.allowDisarmNow)
    }

    @Test
    fun brakeLifecycleBlocksInstantDisarmCoolsThenOpensWindowAndResetsOnExpiry() {
        val t0 = 1_700_000_000_000L
        val start = AntiUninstallBrakeEngine.evaluateDisarmAttempt(true, false, 0L, t0)
        assertFalse(start.allowDisarmNow)
        assertEquals(AntiUninstallBrakeEngine.Status.ARMED_IDLE, start.status)
        assertEquals(t0 + AntiUninstallBrakeEngine.COOLING_DELAY_MS, start.nextReadyAtMs)

        val cooling = AntiUninstallBrakeEngine.evaluateDisarmAttempt(true, false, start.nextReadyAtMs, t0 + 120_000L)
        assertFalse(cooling.allowDisarmNow)
        assertEquals(AntiUninstallBrakeEngine.Status.COOLING, cooling.status)
        assertEquals(480, cooling.remainingSec)

        val ready = AntiUninstallBrakeEngine.evaluateDisarmAttempt(true, false, start.nextReadyAtMs, start.nextReadyAtMs + 10_000L)
        assertTrue(ready.allowDisarmNow)
        assertEquals(AntiUninstallBrakeEngine.Status.READY_TO_DISARM, ready.status)
        assertEquals(0L, ready.nextReadyAtMs)

        val expired = AntiUninstallBrakeEngine.evaluateDisarmAttempt(
            true,
            false,
            start.nextReadyAtMs,
            start.nextReadyAtMs + AntiUninstallBrakeEngine.CONFIRM_WINDOW_MS + 1_000L,
        )
        assertFalse(expired.allowDisarmNow)
        assertEquals(AntiUninstallBrakeEngine.Status.EXPIRED_RESET, expired.status)
        assertTrue(expired.nextReadyAtMs > start.nextReadyAtMs)
    }
}
