package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorAction
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorRuntimeState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorStateMachine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorTickInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveSignalsSnapshot
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SafeForegroundPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnchorStateMachineTest {
    private val ownPkg = "io.github.ccch1mneyyy.dsh_app.fish.anchor"
    private val baseCfg = AnchorConfig(
        lockEnabled = true,
        pureBrickMode = false,
        allowPhoneSms = true,
        randomSilenceEnabled = false,
        scheduledSilenceMinutes = listOf(8 * 60 + 30),
        retrySilenceDelayMin = 15,
        geminiCooldownMin = 20,
    )

    private fun tick(
        nowElapsed: Long,
        rt: AnchorRuntimeState,
        cfg: AnchorConfig = baseCfg,
        signals: LiveSignalsSnapshot = LiveSignalsSnapshot(frontPackage = "com.vivo.launcher", visibleAppPackages = setOf("com.vivo.launcher")),
        hasActivePlan: Boolean = false,
        currentBlockDurationMin: Int = 35,
        minuteOfDay: Int = 10 * 60,
        dtSec: Int = 2,
    ) = AnchorStateMachine.evaluateTick(
        AnchorTickInput(
            nowElapsedMs = nowElapsed,
            nowWallMs = 1_700_000_000_000L + nowElapsed,
            dtSec = dtSec,
            dayKey = "2026-12-04",
            minuteOfDay = minuteOfDay,
            config = cfg,
            runtime = rt,
            signals = signals,
            hasActivePlan = hasActivePlan,
            currentBlockDurationMin = currentBlockDurationMin,
            ownPackage = ownPkg,
            ownUiResumed = false,
            calibratorShowing = false,
        ),
    )

    @Test
    fun `collision 3 hits triggers 3m silence and auto pushes Gemini plan when no plan`() {
        var rt = AnchorRuntimeState()
        val biliSignals = LiveSignalsSnapshot(
            frontPackage = "tv.danmaku.bili",
            visibleAppPackages = setOf("tv.danmaku.bili"),
        )
        val t1 = tick(10_000L, rt, signals = biliSignals)
        assertEquals(AnchorState.IDLE_STANDBY, t1.nextRuntime.state)
        assertEquals(AnchorAction.SHOW_LOCK_OR_SILENCE, t1.action)
        rt = t1.nextRuntime

        val t2 = tick(20_000L, rt, signals = biliSignals)
        rt = t2.nextRuntime

        val t3 = tick(30_000L, rt, signals = biliSignals)
        assertEquals(AnchorState.SILENCE_3M, t3.nextRuntime.state)
        assertTrue(t3.recordSilenceFlip)
        rt = t3.nextRuntime

        // After 180s with no active plan -> automatically pushes directly into Gemini Plan (does NOT idle)
        val push = tick(30_000L + 180_000L, rt, hasActivePlan = false)
        assertEquals(AnchorAction.AUTO_LAUNCH_GEMINI_PLAN, push.action)
        assertEquals(AnchorState.GEMINI_PLAN_PASS, push.nextRuntime.state)
    }

    @Test
    fun `scheduled 08_30 silence with active plan enters FOCUS_BLOCK then auto launches verify`() {
        val rt = AnchorRuntimeState()
        val start = tick(10_000L, rt, minuteOfDay = 8 * 60 + 30, hasActivePlan = true, currentBlockDurationMin = 35)
        assertEquals(AnchorState.SILENCE_3M, start.nextRuntime.state)
        assertTrue(start.recordSilenceFlip)

        // Pressing Home during SILENCE_3M triggers immediate zero-escape pullback
        val escape = tick(15_000L, start.nextRuntime, minuteOfDay = 8 * 60 + 30, hasActivePlan = true)
        assertEquals(AnchorAction.SHOW_LOCK_OR_SILENCE, escape.action)
        assertEquals("com.vivo.launcher", escape.blockedPackage)

        // End of 3m silence -> enters FOCUS_BLOCK for 35m and refreshes lock card to show unique active block
        val focusStart = tick(10_000L + 180_000L, escape.nextRuntime, hasActivePlan = true, currentBlockDurationMin = 35)
        assertEquals(AnchorState.FOCUS_BLOCK, focusStart.nextRuntime.state)
        assertEquals(AnchorAction.SHOW_LOCK_OR_SILENCE, focusStart.action)

        // End of 35m focus -> auto launches Gemini Verify window
        val focusEnd = tick(10_000L + 180_000L + 35 * 60_000L, focusStart.nextRuntime, hasActivePlan = true, currentBlockDurationMin = 35)
        assertEquals(AnchorAction.AUTO_LAUNCH_GEMINI_VERIFY, focusEnd.action)
        assertEquals(AnchorState.GEMINI_VERIFY_PASS, focusEnd.nextRuntime.state)
    }

    @Test
    fun `reward expiration refreezes and auto enters next 3m silence`() {
        val rt = AnchorStateMachine.enterRewardPass(AnchorRuntimeState(), 1_000L, rewardMin = 15)
        assertEquals(AnchorState.REWARD_PASS, rt.state)
        val expired = tick(1_000L + 15 * 60_000L, rt)
        assertEquals(AnchorAction.REFREEZE_AND_START_SILENCE, expired.action)
        assertEquals(AnchorState.SILENCE_3M, expired.nextRuntime.state)
        assertTrue(expired.recordSilenceFlip)
    }

    @Test
    fun `gemini window is strictly idempotent and debounces transient bounces under 1500ms`() {
        val w1 = AnchorStateMachine.enterOrResumeGeminiWindow(
            AnchorRuntimeState(),
            nowElapsedMs = 10_000L,
            targetState = AnchorState.GEMINI_VERIFY_PASS,
            durationMin = 10,
            code = "ABCD",
        )
        // Re-entering later while still active must preserve stateEndsElapsedMs & activeWindowCode
        val w2 = AnchorStateMachine.enterOrResumeGeminiWindow(
            w1,
            nowElapsedMs = 120_000L,
            targetState = AnchorState.GEMINI_VERIFY_PASS,
            durationMin = 10,
            code = "WXYZ",
        )
        assertEquals(w1.stateEndsElapsedMs, w2.stateEndsElapsedMs)
        assertEquals("ABCD", w2.activeWindowCode)

        // Foreground violation under 1500ms waits (debounce) before blocking
        val launcherSignals = LiveSignalsSnapshot(
            frontPackage = "com.vivo.launcher",
            visibleAppPackages = setOf("com.vivo.launcher"),
        )
        val hit1 = tick(140_000L, w2, signals = launcherSignals)
        assertEquals(AnchorAction.NONE, hit1.action)
        val hit2 = tick(141_600L, hit1.nextRuntime, signals = launcherSignals)
        assertEquals(AnchorAction.SHOW_LOCK_OR_SILENCE, hit2.action)
    }

    @Test
    fun `gemini allows bard googlequicksearchbox camera gallery while catching split entertainment`() {
        val rt = AnchorStateMachine.enterOrResumeGeminiWindow(
            AnchorRuntimeState(),
            10_000L,
            AnchorState.GEMINI_VERIFY_PASS,
            10,
            "K7Q2",
        )
        for (pkg in listOf("com.google.android.apps.bard", "com.google.android.googlequicksearchbox", "com.vivo.camera", "com.vivo.gallery")) {
            val out = tick(50_000L, rt, signals = LiveSignalsSnapshot(frontPackage = pkg, visibleAppPackages = setOf(pkg)))
            assertEquals("Package $pkg should be allowed", AnchorAction.NONE, out.action)
        }
        val split = tick(
            50_000L,
            rt,
            signals = LiveSignalsSnapshot(
                frontPackage = "com.google.android.apps.bard",
                visibleAppPackages = setOf("com.google.android.apps.bard", "com.ss.android.ugc.aweme"),
            ),
        )
        assertEquals(AnchorAction.NONE, split.action) // first tick starts 1500ms debounce
        val splitConfirmed = tick(
            51_600L,
            split.nextRuntime,
            signals = LiveSignalsSnapshot(
                frontPackage = "com.google.android.apps.bard",
                visibleAppPackages = setOf("com.google.android.apps.bard", "com.ss.android.ugc.aweme"),
            ),
        )
        assertEquals(AnchorAction.SHOW_LOCK_OR_SILENCE, splitConfirmed.action)
        assertEquals("com.ss.android.ugc.aweme", splitConfirmed.blockedPackage)
    }

    @Test
    fun `empty handed schedules 15m retry then second empty handed triggers 20m cooldown`() {
        val rt1 = AnchorStateMachine.enterOrResumeGeminiWindow(
            AnchorRuntimeState(),
            1_000L,
            AnchorState.GEMINI_VERIFY_PASS,
            10,
            "9M3P",
        )
        val exp1 = tick(1_000L + 10 * 60_000L, rt1)
        assertEquals(AnchorState.IDLE_STANDBY, exp1.nextRuntime.state)
        assertTrue(exp1.recordEmptyHanded)
        assertEquals(AnchorAction.SCHEDULE_RETRY_SILENCE_15M, exp1.action)
        assertEquals(1, exp1.nextRuntime.consecutiveEmptyHanded)
        assertFalse(AnchorStateMachine.isGeminiInCooldown(exp1.nextRuntime, exp1.nextRuntime.stateEndsElapsedMs))

        // At +15m, idle standby automatically fires 3m silence retry
        val retry = tick(1_000L + 25 * 60_000L, exp1.nextRuntime)
        assertEquals(AnchorState.SILENCE_3M, retry.nextRuntime.state)
        assertEquals("empty_handed_15m_retry", retry.nextRuntime.lastReason)

        // Second consecutive empty handed triggers 20m Gemini cooldown
        val rt2 = AnchorStateMachine.enterOrResumeGeminiWindow(
            exp1.nextRuntime,
            2_000_000L,
            AnchorState.GEMINI_VERIFY_PASS,
            10,
            "9M3P",
        )
        val exp2 = tick(2_000_000L + 10 * 60_000L, rt2)
        assertTrue(exp2.recordEmptyHanded)
        assertTrue(AnchorStateMachine.isGeminiInCooldown(exp2.nextRuntime, 2_000_000L + 10 * 60_000L))
    }

    @Test
    fun `live watch accrues effective seconds and transitions into verify window`() {
        val rt = AnchorStateMachine.enterGeminiLiveWatch(AnchorRuntimeState(), 1_000L, baseCfg, durationMin = 25)
        val liveSignals = LiveSignalsSnapshot(
            micRecording = true,
            voicePlayback = true,
            inGeminiPkg = true,
            frontPackage = "com.google.android.apps.bard",
            visibleAppPackages = setOf("com.google.android.apps.bard"),
        )
        val online = tick(5_000L, rt, signals = liveSignals, dtSec = 3)
        assertEquals(3, online.accrueLiveEffectiveSec)
        assertEquals(AnchorAction.NONE, online.action)

        val ended = tick(1_000L + 25 * 60_000L, online.nextRuntime, signals = liveSignals)
        assertEquals(AnchorState.GEMINI_VERIFY_PASS, ended.nextRuntime.state)
    }

    @Test
    fun `pure brick mode blocks dialer while non-brick allows dialer`() {
        val dialer = listOf("com.vivo.dialer")
        val normalRes = SafeForegroundPolicy.evaluateVisiblePackages(
            visibleAppPackages = dialer,
            state = AnchorState.IDLE_STANDBY,
            config = baseCfg.copy(pureBrickMode = false, allowPhoneSms = true),
            ownPackage = ownPkg,
        )
        assertTrue(normalRes.allowed)

        val brickRes = SafeForegroundPolicy.evaluateVisiblePackages(
            visibleAppPackages = dialer,
            state = AnchorState.IDLE_STANDBY,
            config = baseCfg.copy(pureBrickMode = true, allowPhoneSms = true),
            ownPackage = ownPkg,
        )
        assertFalse(brickRes.allowed)
        assertEquals("com.vivo.dialer", brickRes.blockedPackage)
    }
}
