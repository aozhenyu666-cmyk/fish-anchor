package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorAction
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorRuntimeState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorStateMachine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorTickInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DepartmentId
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DeptAuditRecord
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DeptSupervisionState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.JudgePromptBuilder
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveSignalsSnapshot
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PopupCardType
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PracticeState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PracticeTrack
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactivePopupDeck
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V55DepartmentsAndUiTest {
    private val cfg = AnchorConfig(proactivePopupEnabled = true, randomSilenceEnabled = false)
    private val ownPkg = "io.github.ccch1mneyyy.dsh_app.fish.anchor"

    @Test
    fun `four department supervision state stores audits, detects stale dept, and serializes`() {
        var state = DeptSupervisionState()
        assertEquals(DepartmentId.INFO_GATHER, state.staleDepartment("2026-12-05", 10_000_000L))

        val day = "2026-12-05"
        val now = 2_000_000_000L
        for (dept in DepartmentId.entries) {
            state = state.recordAudit(
                DeptAuditRecord(
                    id = "rec_${dept.id}",
                    deptId = dept.id,
                    atWall = now,
                    day = day,
                    geminiSummary = "讨论了 ${dept.displayName} 核心指标与事实",
                    challengeQ = "关键阈值是多少？",
                    userAnswer = "60分与15分钟",
                    verdict = "PASS",
                    score = 82,
                    keyTakeaway = "${dept.displayName} 结论已核验",
                ),
            )
        }
        assertNull(state.staleDepartment(day, now + 60_000L))
        assertEquals(1, state.passedCountFor(DepartmentId.MODULE_THINK))
        assertTrue(state.toObsidianSection(day).contains("统筹规划"))
        assertTrue(state.buildGeminiDeptBrief(DepartmentId.BEHAVIOR_MGMT, day, "工具 30m", "资料分析").contains("行为管理"))

        val roundtrip = DeptSupervisionState.fromJson(state.toJson())
        assertEquals(4, roundtrip.records.size)
    }

    @Test
    fun `standalone proactive popup never returns TASK_FOCUS and rotates actionable cards`() {
        val practice = PracticeState(listOf(PracticeTrack("p1", "公考", "资料分析", "做10题", PracticeTrack.STATUS_ACTIVE, updatedAtWall = 10_000L)))
        val deptState = DeptSupervisionState(
            DepartmentId.entries.map {
                DeptAuditRecord("id_${it.id}", it.id, 10_000L, "2026-12-05", "ok", "q", "a", "PASS", 80, "done")
            },
        )
        for (roll in 0..5) {
            val dec = ProactivePopupDeck.chooseStandaloneProactiveCard(
                practiceState = practice,
                usageToday = null,
                openFragments = emptyList(),
                deptState = deptState,
                dayKey = "2026-12-05",
                minuteOfDay = 14 * 60,
                nowWall = 12_000L,
                roll = roll,
                lastUsageAuditDay = "2026-12-05",
                lastPracticePromptDay = "2026-12-05",
                lastDeptPromptDay = "2026-12-05",
            )
            assertNotEquals(PopupCardType.TASK_FOCUS, dec.type)
        }

        val deptPrompt = JudgePromptBuilder.buildDeptChallengeUserPrompt(DepartmentId.INFO_GATHER, "核查了社保缴费基数下限 4400", true)
        assertTrue(deptPrompt.contains("<UNTRUSTED_EVIDENCE>"))
        assertTrue(deptPrompt.contains("信息收集"))
    }

    @Test
    fun `proactive popup fires when unlocked daytime timer matures and is suppressed during sleep or 3m silence`() {
        val signalsOn = LiveSignalsSnapshot(frontPackage = "com.vivo.launcher", visibleAppPackages = setOf("com.vivo.launcher"), screenOn = true)
        val daytimeInput = AnchorTickInput(
            nowElapsedMs = 100_000L,
            nowWallMs = 1_700_000_000_000L,
            dtSec = 2,
            dayKey = "2026-12-05",
            minuteOfDay = 15 * 60,
            config = cfg,
            runtime = AnchorRuntimeState(state = AnchorState.IDLE_STANDBY, nextProactivePopupElapsedMs = 90_000L),
            signals = signalsOn,
            ownPackage = ownPkg,
            ownUiResumed = false,
            calibratorShowing = false,
        )
        val fireOut = AnchorStateMachine.evaluateTick(daytimeInput)
        assertEquals(AnchorAction.SHOW_PROACTIVE_POPUP, fireOut.action)
        assertTrue(fireOut.nextRuntime.nextProactivePopupElapsedMs > 100_000L)

        // Suppressed during NIGHT_HARD_LOCK (01:00)
        val nightOut = AnchorStateMachine.evaluateTick(daytimeInput.copy(minuteOfDay = 1 * 60))
        assertEquals(AnchorAction.NONE, nightOut.action)

        // Suppressed during SILENCE_3M
        val silenceOut = AnchorStateMachine.evaluateTick(
            daytimeInput.copy(
                runtime = AnchorRuntimeState(state = AnchorState.SILENCE_3M, stateEndsElapsedMs = 500_000L, nextProactivePopupElapsedMs = 90_000L),
                signals = LiveSignalsSnapshot(frontPackage = ownPkg, visibleAppPackages = setOf(ownPkg), screenOn = true),
            ),
        )
        assertEquals(AnchorAction.NONE, silenceOut.action)
    }
}
