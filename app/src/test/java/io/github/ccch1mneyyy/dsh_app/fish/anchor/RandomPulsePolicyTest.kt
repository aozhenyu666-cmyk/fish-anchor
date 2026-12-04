package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FragmentItem
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PlanBlock
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PlanQueueState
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
    fun `random silence only fires in IDLE_STANDBY and active window`() {
        assertTrue(
            RandomPulsePolicy.shouldTriggerRandomSilence(
                state = AnchorState.IDLE_STANDBY,
                minuteOfDay = 14 * 60,
                nowElapsedMs = 5_000_000L,
                nextRandomPulseElapsedMs = 4_900_000L,
                config = cfg,
                screenOn = true,
            ),
        )
        assertFalse(
            RandomPulsePolicy.shouldTriggerRandomSilence(
                state = AnchorState.FOCUS_BLOCK,
                minuteOfDay = 14 * 60,
                nowElapsedMs = 5_000_000L,
                nextRandomPulseElapsedMs = 4_900_000L,
                config = cfg,
                screenOn = true,
            ),
        )
        assertFalse(
            RandomPulsePolicy.shouldTriggerRandomSilence(
                state = AnchorState.IDLE_STANDBY,
                minuteOfDay = 23 * 60 + 30,
                nowElapsedMs = 5_000_000L,
                nextRandomPulseElapsedMs = 4_900_000L,
                config = cfg,
                screenOn = true,
            ),
        )
    }

    @Test
    fun `pickFocusTarget prioritizes unique active PlanBlock then Inbox #1 then scalpel`() {
        val frags = listOf(FragmentItem(id = "f1", text = "完成两期比重差练习", pinned = true))
        val queue = PlanQueueState(
            blocks = listOf(
                PlanBlock("b1", "行测第一块", 35, "交答题卡照片", 15, PlanBlock.STATUS_ACTIVE),
                PlanBlock("b2", "隐藏第二块", 40, "交笔记截图", 20, PlanBlock.STATUS_PENDING),
            ),
            lastBreakpoint = "停在第12题",
        )
        val realTarget = RandomPulsePolicy.pickFocusTarget(queue, frags, roll = 5)
        assertTrue(realTarget.isRealPlanBlock)
        assertEquals("行测第一块", realTarget.title)
        assertEquals("交答题卡照片", realTarget.deliverable)
        assertEquals("停在第12题", realTarget.breakpointHint)

        val inboxTarget = RandomPulsePolicy.pickFocusTarget(PlanQueueState(), frags, roll = 5)
        assertFalse(inboxTarget.isRealPlanBlock)
        assertTrue(inboxTarget.title.contains("完成两期比重差练习"))

        val scalpelTarget = RandomPulsePolicy.pickFocusTarget(PlanQueueState(), emptyList(), roll = 5)
        assertFalse(scalpelTarget.isRealPlanBlock)
        assertTrue(scalpelTarget.badge.startsWith("兜底引子"))
    }
}
