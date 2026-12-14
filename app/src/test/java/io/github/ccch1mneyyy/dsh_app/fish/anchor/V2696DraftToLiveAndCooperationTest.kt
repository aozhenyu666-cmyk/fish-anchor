package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class V2696DraftToLiveAndCooperationTest {

    private fun resolveAppDir(): File {
        val candidates = listOf(File("app"), File("."))
        return candidates.first { File(it, "src/main/assets").isDirectory }
    }

    @Test
    fun draftToLiveBatonSupports4MinDraftSoftWarningAndLiveReset() {
        val drafting = LiveCompanionEngine.evaluateDraftToLiveBaton(
            liveOnline = false,
            continuousTextStreakSec = 120,
            enabled = true,
        )
        assertEquals(DraftBatonPhase.DRAFTING_ALLOWED, drafting.phase)
        assertFalse(drafting.shouldSoftNudge)
        assertFalse(drafting.shouldForceLiveHandoff)
        assertEquals(120, drafting.remainingDraftSec)

        val softWarn = LiveCompanionEngine.evaluateDraftToLiveBaton(
            liveOnline = false,
            continuousTextStreakSec = 215,
            enabled = true,
        )
        assertEquals(DraftBatonPhase.SOFT_HANDOFF_WARNING, softWarn.phase)
        assertTrue(softWarn.shouldSoftNudge)
        assertFalse(softWarn.shouldForceLiveHandoff)

        val batonDue = LiveCompanionEngine.evaluateDraftToLiveBaton(
            liveOnline = false,
            continuousTextStreakSec = 240,
            enabled = true,
        )
        assertEquals(DraftBatonPhase.BATON_DUE, batonDue.phase)
        assertTrue(batonDue.shouldForceLiveHandoff)
        assertEquals(0, batonDue.remainingDraftSec)

        val liveActive = LiveCompanionEngine.evaluateDraftToLiveBaton(
            liveOnline = true,
            continuousTextStreakSec = 600,
            enabled = true,
        )
        assertEquals(DraftBatonPhase.LIVE_ACTIVE, liveActive.phase)
        assertEquals(0, liveActive.textStreakSec)
        assertFalse(liveActive.shouldForceLiveHandoff)

        val disabled = LiveCompanionEngine.evaluateDraftToLiveBaton(
            liveOnline = false,
            continuousTextStreakSec = 600,
            enabled = false,
        )
        assertFalse(disabled.shouldSoftNudge)
        assertFalse(disabled.shouldForceLiveHandoff)
    }

    @Test
    fun dispatchGovernorDeescalatesOnNonComplianceStreakWhileKeepingP0() {
        val now = 2_000_000_000L
        val p3Base = GovernorInput(
            priority = DispatchPriority.P3_AMBIENT_NUDGE,
            sourceTag = "proactive_push_deck",
            nowWallMs = now,
            lastAnyProactiveWallMs = now - 30 * 60_000L,
            proactiveCountToday = 1,
            unansweredPopupStreak = 0,
        )
        assertEquals(SchedulerCooperationMode.NORMAL, GlobalDispatchGovernorEngine.evaluate(p3Base).cooperationMode)
        assertTrue(GlobalDispatchGovernorEngine.evaluate(p3Base).allowed)

        // Streak 2..3 -> SOFT_REENTRY: P3 suppressed, P1 cooldown doubled (25m -> 50m)
        val p3Soft = GlobalDispatchGovernorEngine.evaluate(p3Base.copy(unansweredPopupStreak = 2))
        assertEquals(SchedulerCooperationMode.SOFT_REENTRY, p3Soft.cooperationMode)
        assertFalse(p3Soft.allowed)
        assertEquals("cooperation_soft_suppress_p3", p3Soft.reasonCode)

        val p1SoftCooldown = GlobalDispatchGovernorEngine.evaluate(
            p3Base.copy(priority = DispatchPriority.P1_STATE_TRIGGER, unansweredPopupStreak = 3),
        )
        assertEquals(SchedulerCooperationMode.SOFT_REENTRY, p1SoftCooldown.cooperationMode)
        assertFalse(p1SoftCooldown.allowed)
        assertEquals("global_cooldown", p1SoftCooldown.reasonCode)
        assertEquals(20, p1SoftCooldown.cooldownRemainingMin)

        // Streak >= 4 -> CONSERVE_SILENT: non-P0 paused to stop rebellion spiral, P0 still bypasses
        val p1Silent = GlobalDispatchGovernorEngine.evaluate(
            p3Base.copy(priority = DispatchPriority.P1_STATE_TRIGGER, unansweredPopupStreak = 4),
        )
        assertEquals(SchedulerCooperationMode.CONSERVE_SILENT, p1Silent.cooperationMode)
        assertFalse(p1Silent.allowed)
        assertEquals("cooperation_silent", p1Silent.reasonCode)

        val p0Bypass = GlobalDispatchGovernorEngine.evaluate(
            p3Base.copy(priority = DispatchPriority.P0_OBLIGATION, unansweredPopupStreak = 5),
        )
        assertTrue(p0Bypass.allowed)
        assertEquals(SchedulerCooperationMode.CONSERVE_SILENT, p0Bypass.cooperationMode)
    }

    @Test
    fun thinkingFlowEditorialCssHtmlAndNoOnpasteHold() {
        val assets = File(resolveAppDir(), "src/main/assets")
        val css = File(assets, "thinkingflow/flow.css").readText()
        val html = File(assets, "thinkingflow/index.html").readText()
        val js = File(assets, "thinkingflow/flow.js").readText()

        assertTrue(css.contains("details > summary"))
        assertTrue(css.contains("prefers-reduced-motion: reduce"))
        assertTrue(css.contains("min-height: 44px"))
        assertFalse(html.contains("http://"))
        assertFalse(html.contains("https://"))
        assertFalse(js.contains("onpaste"))
    }
}
