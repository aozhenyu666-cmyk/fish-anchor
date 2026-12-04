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
import org.junit.Assert.assertNotEquals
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
    )

    private fun tick(
        nowElapsed: Long,
        rt: AnchorRuntimeState,
        cfg: AnchorConfig = baseCfg,
        signals: LiveSignalsSnapshot = LiveSignalsSnapshot(frontPackage = "com.vivo.launcher", visibleAppPackages = setOf("com.vivo.launcher")),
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
            ownPackage = ownPkg,
            ownUiResumed = false,
            calibratorShowing = false,
        ),
    )

    @Test
    fun `collision 3 hits triggers 3m silence and flips in place after 180s`() {
        var rt = AnchorRuntimeState()
        val biliSignals = LiveSignalsSnapshot(
            frontPackage = "tv.danmaku.bili",
            visibleAppPackages = setOf("tv.danmaku.bili"),
        )
        val t1 = tick(10_000L, rt, signals = biliSignals)
        assertEquals(AnchorState.DEFAULT_LOCK, t1.nextRuntime.state)
        assertEquals(AnchorAction.SHOW_LOCK_OR_SILENCE, t1.action)
        rt = t1.nextRuntime

        val t2 = tick(20_000L, rt, signals = biliSignals)
        assertEquals(AnchorState.DEFAULT_LOCK, t2.nextRuntime.state)
        rt = t2.nextRuntime

        val t3 = tick(30_000L, rt, signals = biliSignals)
        assertEquals(AnchorState.SILENCE_3M, t3.nextRuntime.state)
        assertTrue(t3.recordSilenceFlip)
        rt = t3.nextRuntime

        val mid = tick(120_000L, rt, signals = LiveSignalsSnapshot(frontPackage = ownPkg, visibleAppPackages = setOf(ownPkg)))
        assertEquals(AnchorState.SILENCE_3M, mid.nextRuntime.state)

        val flipped = tick(30_000L + 180_000L, mid.nextRuntime, signals = LiveSignalsSnapshot(frontPackage = ownPkg, visibleAppPackages = setOf(ownPkg)))
        assertEquals(AnchorState.FLIP_CHOICE, flipped.nextRuntime.state)
    }

    @Test
    fun `scheduled silence fires once per day and cannot be bypassed by launcher`() {
        val rt = AnchorRuntimeState()
        val out = tick(10_000L, rt, minuteOfDay = 8 * 60 + 30)
        assertEquals(AnchorState.SILENCE_3M, out.nextRuntime.state)
        assertTrue(out.recordSilenceFlip)

        // Pressing Home during SILENCE_3M triggers immediate pullback
        val escape = tick(15_000L, out.nextRuntime, minuteOfDay = 8 * 60 + 30)
        assertEquals(AnchorAction.SHOW_LOCK_OR_SILENCE, escape.action)
        assertEquals("com.vivo.launcher", escape.blockedPackage)
    }

    @Test
    fun `floating entertainment window is caught even when launcher or gemini is active`() {
        val rt = AnchorRuntimeState()
        val splitSignals = LiveSignalsSnapshot(
            frontPackage = "com.vivo.launcher",
            visibleAppPackages = setOf("com.vivo.launcher", "com.ss.android.ugc.aweme"),
        )
        val out = tick(10_000L, rt, signals = splitSignals)
        assertEquals(AnchorAction.SHOW_LOCK_OR_SILENCE, out.action)
        assertEquals("com.ss.android.ugc.aweme", out.blockedPackage)
    }

    @Test
    fun `gemini text pass allows camera and gallery companions without kicking user out`() {
        val rt = AnchorStateMachine.enterGeminiTextPass(AnchorRuntimeState(), 10_000L, 10)
        val camSignals = LiveSignalsSnapshot(
            frontPackage = "com.vivo.camera",
            visibleAppPackages = setOf("com.vivo.camera"),
        )
        val out = tick(50_000L, rt, signals = camSignals)
        assertEquals(AnchorAction.NONE, out.action)
        assertEquals(AnchorState.GEMINI_TEXT_PASS, out.nextRuntime.state)

        // Lingering in camera > 90s triggers gentle warning
        val warn = tick(50_000L + 92_000L, out.nextRuntime, signals = camSignals)
        assertEquals(AnchorAction.MEDIA_COMPANION_DWELL_WARN, warn.action)
    }

    @Test
    fun `two consecutive empty-handed gemini passes trigger 20m cooldown`() {
        var rt = AnchorStateMachine.enterGeminiTextPass(AnchorRuntimeState(), 1_000L, 10)
        val exp1 = tick(1_000L + 10 * 60_000L, rt)
        assertEquals(AnchorState.DEFAULT_LOCK, exp1.nextRuntime.state)
        assertTrue(exp1.recordEmptyHanded)
        assertEquals(1, exp1.nextRuntime.consecutiveEmptyHanded)
        assertFalse(AnchorStateMachine.isGeminiInCooldown(exp1.nextRuntime, 1_000L + 10 * 60_000L))

        rt = AnchorStateMachine.enterGeminiTextPass(exp1.nextRuntime, 700_000L, 10)
        val exp2 = tick(700_000L + 10 * 60_000L, rt)
        assertEquals(AnchorState.DEFAULT_LOCK, exp2.nextRuntime.state)
        assertTrue(exp2.recordEmptyHanded)
        assertTrue(AnchorStateMachine.isGeminiInCooldown(exp2.nextRuntime, 700_000L + 10 * 60_000L))
    }

    @Test
    fun `live watch accrues effective seconds and transitions into 3m text harvest buffer`() {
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
        assertEquals(AnchorState.GEMINI_TEXT_PASS, ended.nextRuntime.state)
        assertNotEquals(0L, ended.nextRuntime.stateEndsElapsedMs)
    }

    @Test
    fun `pure brick mode blocks dialer and launcher while non-brick allows dialer`() {
        val dialer = listOf("com.vivo.dialer")
        val normalRes = SafeForegroundPolicy.evaluateVisiblePackages(
            visibleAppPackages = dialer,
            state = AnchorState.DEFAULT_LOCK,
            config = baseCfg.copy(pureBrickMode = false, allowPhoneSms = true),
            ownPackage = ownPkg,
        )
        assertTrue(normalRes.allowed)

        val brickRes = SafeForegroundPolicy.evaluateVisiblePackages(
            visibleAppPackages = dialer,
            state = AnchorState.DEFAULT_LOCK,
            config = baseCfg.copy(pureBrickMode = true, allowPhoneSms = true),
            ownPackage = ownPkg,
        )
        assertFalse(brickRes.allowed)
        assertEquals("com.vivo.dialer", brickRes.blockedPackage)
    }
}
