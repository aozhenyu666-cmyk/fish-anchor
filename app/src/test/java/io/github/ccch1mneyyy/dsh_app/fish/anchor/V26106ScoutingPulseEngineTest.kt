package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ScoutingPulseEngine
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V26106ScoutingPulseEngineTest {

    @Test
    fun `scouting pulse covers xhs, douyin, and bilibili while blocking others`() {
        assertTrue(ScoutingPulseEngine.isScoutingEligiblePackage("com.xingin.xhs"))
        assertTrue(ScoutingPulseEngine.isScoutingEligiblePackage("com.ss.android.ugc.aweme"))
        assertTrue(ScoutingPulseEngine.isScoutingEligiblePackage("tv.danmaku.bili"))
        assertFalse(ScoutingPulseEngine.isScoutingEligiblePackage("com.tencent.tmgp.pubgmhd"))
    }

    @Test
    fun `scouting pulse enforces daytime window, focus lock, non-consecutive cooldown, and 10 daily cap`() {
        val now = 5_000_000L

        val ok = ScoutingPulseEngine.evaluatePulseRequest(
            pkg = "com.xingin.xhs",
            hourOfDay = 12,
            minuteOfHour = 15,
            nowMs = now,
            usedToday = 2,
            nextAllowedWallMs = 0L,
            focusSliceRunning = false,
        )
        assertTrue(ok.allowed)
        assertEquals(8, ok.remainingToday)
        assertEquals(3, ok.pulseMinutes)

        val tooEarly = ScoutingPulseEngine.evaluatePulseRequest(
            pkg = "com.xingin.xhs",
            hourOfDay = 8,
            minuteOfHour = 30,
            nowMs = now,
            usedToday = 0,
            nextAllowedWallMs = 0L,
            focusSliceRunning = false,
        )
        assertFalse(tooEarly.allowed)

        val nightBlocked = ScoutingPulseEngine.evaluatePulseRequest(
            pkg = "tv.danmaku.bili",
            hourOfDay = 22,
            minuteOfHour = 30,
            nowMs = now,
            usedToday = 0,
            nextAllowedWallMs = 0L,
            focusSliceRunning = false,
        )
        assertFalse(nightBlocked.allowed)

        val duringFocus = ScoutingPulseEngine.evaluatePulseRequest(
            pkg = "com.ss.android.ugc.aweme",
            hourOfDay = 14,
            minuteOfHour = 0,
            nowMs = now,
            usedToday = 0,
            nextAllowedWallMs = 0L,
            focusSliceRunning = true,
        )
        assertFalse(duringFocus.allowed)

        val cooling = ScoutingPulseEngine.evaluatePulseRequest(
            pkg = "com.xingin.xhs",
            hourOfDay = 14,
            minuteOfHour = 0,
            nowMs = now,
            usedToday = 3,
            nextAllowedWallMs = now + 90_000L,
            focusSliceRunning = false,
        )
        assertFalse(cooling.allowed)
        assertEquals(90, cooling.cooldownRemainingSec)

        val exhausted = ScoutingPulseEngine.evaluatePulseRequest(
            pkg = "com.xingin.xhs",
            hourOfDay = 16,
            minuteOfHour = 0,
            nowMs = now,
            usedToday = 10,
            nextAllowedWallMs = 0L,
            focusSliceRunning = false,
        )
        assertFalse(exhausted.allowed)
        assertEquals(0, exhausted.remainingToday)
    }

    @Test
    fun `cooldown calculator enforces 12m normal and 25m drift penalty and wiring exists`() {
        val now = 10_000_000L
        assertEquals(now + 12 * 60_000L, ScoutingPulseEngine.computeNextCooldownWallMs(now, driftedIntoPlay = false))
        assertEquals(now + 25 * 60_000L, ScoutingPulseEngine.computeNextCooldownWallMs(now, driftedIntoPlay = true))

        val appDir = if (File("app").isDirectory) File("app") else File(".")
        val freezeSrc = File(appDir, "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/service/EntertainmentFreezeController.kt").readText()
        assertTrue(freezeSrc.contains("showScoutingReceiptOverlay"))
        val overlaySrc = File(appDir, "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/overlay/WindowOverlayGuard.kt").readText()
        assertTrue(overlaySrc.contains("ScoutingPulseEngine.isScoutingEligiblePackage"))
        assertTrue(overlaySrc.contains("receipt_drifted"))
    }
}
