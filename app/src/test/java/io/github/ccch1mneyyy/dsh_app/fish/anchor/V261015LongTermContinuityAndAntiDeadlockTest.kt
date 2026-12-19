package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AntiFluffValidator
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LongTermContinuityEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V261015LongTermContinuityAndAntiDeadlockTest {

    @Test
    fun staleGoalEmitsDegraded10mRestartBatonAndAutoSeeds() {
        val rec = LongTermContinuityEngine.computeDailyBaton(
            LongTermContinuityEngine.BatonInput(
                activeCampaignTitle = "省考资料分析冲刺",
                yesterdayUnfinishedTitle = "P14 第 1 篇前 5 题",
                todayOpenTopTitle = "",
                urgentRealTaskTitle = "",
                pinnedBreakpoint12 = "",
                verifiedSlotsToday = 0,
                rolling7dVerifiedSlots = 1,
                daysSinceLastVerified = 3,
            ),
        )
        assertEquals(LongTermContinuityEngine.ContinuityState.STALE, rec.state)
        assertEquals(10, rec.durationMin)
        assertTrue(rec.shouldAutoSeedTodayQueue)
        assertTrue(rec.batonTitle.contains("P14"))
    }

    @Test
    fun urgent72hTaskOverridesNormalBacklogAndMomentumKeeps15m() {
        val rec = LongTermContinuityEngine.computeDailyBaton(
            LongTermContinuityEngine.BatonInput(
                activeCampaignTitle = "求职",
                yesterdayUnfinishedTitle = "改简历",
                todayOpenTopTitle = "刷 10 题",
                urgentRealTaskTitle = "明天 15:00 前核实社保参数",
                pinnedBreakpoint12 = "第 2 段",
                verifiedSlotsToday = 2,
                rolling7dVerifiedSlots = 9,
                daysSinceLastVerified = 0,
            ),
        )
        assertEquals(LongTermContinuityEngine.ContinuityState.MOMENTUM, rec.state)
        assertEquals(15, rec.durationMin)
        assertTrue(rec.batonTitle.contains("社保参数"))
    }

    @Test
    fun antiFluffFriendlyGuidanceUnblocksAtRoundTwo() {
        val r1 = AntiFluffValidator.friendlyAntiDeadlockGuidance("太短", attemptRound = 1)
        assertFalse(r1.first)
        assertTrue(r1.second.contains("参考格式"))

        val r2 = AntiFluffValidator.friendlyAntiDeadlockGuidance("太短", attemptRound = 2)
        assertTrue(r2.first)
        assertTrue(r2.second.contains("防死锁放行"))
    }

    @Test
    fun live6DScreenCoachFirmwareIncludesRhythmR1AndTwoStrikeExit() {
        val prompt = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiSkillFirmware.buildSkillPrompt(
            kind = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiSkillKind.LIVE_6D_SCREEN_COACH,
            focusAnchor12 = "资料分析P14前5题",
            studyMinToday = 15,
            openSlicesCount = 2,
            urgentRealTaskTitle = "",
        )
        assertTrue(prompt.contains("六维读屏教练已就位"))
        assertTrue(prompt.contains("R1 防主角漂移"))
        assertTrue(prompt.contains("领 10m 正当放风"))
        assertTrue(prompt.contains("不靠秒表计时"))
    }
}
