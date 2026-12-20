package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ConvergentVerdictEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MatterSchedulerEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.VerdictTier
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.FragmentRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.MatterRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.TimeModality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MatterSchedulerAndVerdictTest {
    @Test
    fun decayScoreMatchesThreeSampleScenarios() {
        val now = 1_734_662_400_000L
        val resume = MatterRow(
            id = "m_resume",
            lane = "MAINLINE",
            category = "CORE_GOAL",
            title = "求职简历",
            lastTouchedMs = now - (3.2 * 86_400_000.0).toLong(),
            weeklyQuotaPct = 35,
            progressSlots = 0,
            createdMs = now,
            updatedMs = now,
        )
        val study = MatterRow(
            id = "m_study",
            lane = "MAINLINE",
            category = "CORE_GOAL",
            title = "资料分析",
            dueMs = now + 18 * 3_600_000L,
            lastTouchedMs = now - (1.5 * 86_400_000.0).toLong(),
            weeklyQuotaPct = 50,
            progressSlots = 1,
            createdMs = now,
            updatedMs = now,
        )
        val tool = MatterRow(
            id = "m_tool",
            lane = "MAINLINE",
            category = "TOOL_MOD",
            title = "工具改造",
            lastTouchedMs = now - (0.2 * 86_400_000.0).toLong(),
            weeklyQuotaPct = 10,
            progressSlots = 3,
            createdMs = now,
            updatedMs = now,
        )

        val sResume = MatterSchedulerEngine.computeDecayScore(resume, now, isoDayOfWeek = 5, recentUnresolvedIntelCount = 1, weeklyToolModSharePct = 18)
        val sStudy = MatterSchedulerEngine.computeDecayScore(study, now, isoDayOfWeek = 5, recentUnresolvedIntelCount = 0, weeklyToolModSharePct = 18)
        val sTool = MatterSchedulerEngine.computeDecayScore(tool, now, isoDayOfWeek = 5, recentUnresolvedIntelCount = 0, weeklyToolModSharePct = 18)

        assertTrue("resume score=$sResume should surface high", sResume > 45.0)
        assertTrue("study urgent score=$sStudy should outrank resume=$sResume", sStudy > sResume)
        assertEquals(0.0, sTool, 0.01)
    }

    @Test
    fun timeModalitiesRespectChoreIsolationAndLeisureSilence() {
        val now = 1_734_662_400_000L
        val main = MatterRow(id = "m1", lane = "MAINLINE", title = "简历", lastTouchedMs = now - 86_400_000L, decayScore = 40.0, createdMs = now, updatedMs = now)
        val chore = MatterRow(id = "c1", lane = "CHORE", title = "寄快递", lastTouchedMs = now, createdMs = now, updatedMs = now)
        val flaw = FragmentRow(id = "f1", matterId = "m1", source = "echo_flaw", summary = "别漏指标", createdMs = now)

        val workRec = MatterSchedulerEngine.recommendFocus(TimeModality.WORK, listOf(main), listOf(chore), listOf(flaw), isChoreSlotDue = false, nowMs = now)
        assertEquals("MAINLINE_SLICE", workRec.kind)

        val fragRec = MatterSchedulerEngine.recommendFocus(TimeModality.FRAGMENT, listOf(main), listOf(chore), listOf(flaw), isChoreSlotDue = false, nowMs = now)
        assertEquals("ECHO_FLAW", fragRec.kind)

        val leisureRec = MatterSchedulerEngine.recommendFocus(TimeModality.LEISURE, listOf(main), listOf(chore), listOf(flaw), isChoreSlotDue = true, nowMs = now)
        assertEquals("REST_SILENT", leisureRec.kind)
    }

    @Test
    fun verdictForcesConvergeOnSecondRetry() {
        val pass = ConvergentVerdictEngine.parseTag("[YUMAO_VERDICT|TIER=PASS|RULE=先看分母|NEXT=刷2道]")!!
        assertEquals(VerdictTier.PASS, pass.tier)
        assertEquals("先看分母", pass.rule)

        val firstRetry = ConvergentVerdictEngine.reconcile(
            ConvergentVerdictEngine.parseTag("[YUMAO_VERDICT|TIER=RETRY|TIP=补截图]")!!,
            currentRetryCount = 0,
        )
        assertEquals(VerdictTier.RETRY, firstRetry.tier)

        val secondRetry = ConvergentVerdictEngine.reconcile(
            ConvergentVerdictEngine.parseTag("[YUMAO_VERDICT|TIER=RETRY|TIP=仍缺痕迹]")!!,
            currentRetryCount = 1,
        )
        assertEquals(VerdictTier.CONVERGE, secondRetry.tier)
        assertTrue(secondRetry.autoEscalatedFromRetry)
        assertEquals(2, secondRetry.bankDeltaMin)
    }

    @Test
    fun fallbackVerdictEscalatesOnSecondRetry() {
        val v1 = ConvergentVerdictEngine.fallbackEvaluate("做了一点", hasFreshScreenshot = false, currentRetryCount = 0)
        assertEquals(VerdictTier.RETRY, v1.tier)
        val v2 = ConvergentVerdictEngine.fallbackEvaluate("做了一点", hasFreshScreenshot = false, currentRetryCount = 1)
        assertEquals(VerdictTier.CONVERGE, v2.tier)
        assertTrue(v2.autoEscalatedFromRetry)
        val vPass = ConvergentVerdictEngine.fallbackEvaluate("完成了资料分析第14页全部两组计时材料并记录了误差", hasFreshScreenshot = false, currentRetryCount = 0)
        assertEquals(VerdictTier.PASS, vPass.tier)
        assertEquals(4, vPass.bankDeltaMin)
    }
}
