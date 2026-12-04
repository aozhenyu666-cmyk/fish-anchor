package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FragmentItem
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RandomPulsePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class RandomPulsePolicyTest {
    private val cfg = AnchorConfig(
        lockEnabled = true,
        randomSilenceEnabled = true,
        randomMinGapMin = 45,
        randomMaxGapMin = 90,
        activeStartMin = 8 * 60,
        activeEndMin = 22 * 60,
    )

    @Test
    fun `next random pulse stays inside configured min-max window`() {
        val next = RandomPulsePolicy.computeNextPulseElapsedMs(10_000L, cfg, Random(42L))
        assertTrue(next in (10_000L + 45 * 60_000L)..(10_000L + 90 * 60_000L))
    }

    @Test
    fun `random silence only fires in DEFAULT_LOCK and active window`() {
        assertTrue(
            RandomPulsePolicy.shouldTriggerRandomSilence(
                state = AnchorState.DEFAULT_LOCK,
                minuteOfDay = 14 * 60,
                nowElapsedMs = 5_000_000L,
                nextRandomPulseElapsedMs = 4_900_000L,
                config = cfg,
                screenOn = true,
            ),
        )
        assertFalse(
            RandomPulsePolicy.shouldTriggerRandomSilence(
                state = AnchorState.GEMINI_TEXT_PASS,
                minuteOfDay = 14 * 60,
                nowElapsedMs = 5_000_000L,
                nextRandomPulseElapsedMs = 4_900_000L,
                config = cfg,
                screenOn = true,
            ),
        )
        assertFalse(
            RandomPulsePolicy.shouldTriggerRandomSilence(
                state = AnchorState.DEFAULT_LOCK,
                minuteOfDay = 23 * 60 + 30,
                nowElapsedMs = 5_000_000L,
                nextRandomPulseElapsedMs = 4_900_000L,
                config = cfg,
                screenOn = true,
            ),
        )
    }

    @Test
    fun `pickFlipTarget selects breather only after at least 1 pass today`() {
        val frags = listOf(FragmentItem(id = "f1", text = "完成两期比重差练习", pinned = true))
        val target = RandomPulsePolicy.pickFlipTarget(frags, "", passedToday = 0, roll = 95)
        assertFalse(target.isBreather)

        val breather = RandomPulsePolicy.pickFlipTarget(frags, "", passedToday = 1, roll = 95)
        assertTrue(breather.isBreather)
        assertEquals("随机彩蛋 · 合法喘息", breather.badge)
    }
}
