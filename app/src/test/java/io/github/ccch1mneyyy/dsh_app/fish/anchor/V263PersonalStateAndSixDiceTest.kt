package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class V263PersonalStateAndSixDiceTest {
    private fun findProjectRoot(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".")
        while (dir != null) {
            if (File(dir, "app/src/main/assets/quiz/thinking_drills_v26.json").exists()) return dir
            dir = dir.parentFile
        }
        return File("D:/code/fish-anchor")
    }

    @Test
    fun `six dice moves M1 to M6 map cleanly across all 120 offline thinking drills`() {
        val root = findProjectRoot()
        val drillFile = File(root, "app/src/main/assets/quiz/thinking_drills_v26.json")
        val drills = V26OfflineAssetLoader.parseThinkingDrillsJson(drillFile.readText(Charsets.UTF_8))
        assertEquals(120, drills.size)

        val moves = drills.map { ThinkingGymEngine.resolveMoveForDrill(it) }
        val counts = ThinkingMoveCode.entries.associateWith { m -> moves.count { it == m } }
        assertTrue("Expected at least 4 distinct M1-M6 moves across drills, got $counts", counts.count { it.value > 0 } >= 4)
        for (m in ThinkingMoveCode.entries) {
            assertEquals(m, ThinkingMoveCode.fromCode(m.code))
            assertTrue(m.shortLabel.isNotBlank())
            assertTrue(m.focusPrompt.isNotBlank())
        }
    }

    @Test
    fun `total scheduler respects priority ordering across pending verify curfew fsrs and low energy`() {
        val base = PersonalStateSnapshot(
            activeTrack = "2027 考编",
            stageGoal = "资料分析稳过",
            currentTask = "混合增长率第3题",
            breakpoint10s = "P14 第3题分母口径",
            energyScore = 3,
            currentMode = "独立学习",
            recentWeakness = "S1 基准率与反事实",
            nextRecall = "基期权重变式",
        )

        val pVerify = PersonalStateSchedulerEngine.computeRecommendation(
            state = base, openSlicesCount = 2, pendingVerify = true, dueFsrsCount = 3, curfewStage = NightCurfewStage.DAYTIME,
        )
        assertEquals("openVerify", pVerify.primaryActionCode)

        val hardCurfew = PersonalStateSchedulerEngine.computeRecommendation(
            state = base, openSlicesCount = 2, pendingVerify = false, dueFsrsCount = 3, curfewStage = NightCurfewStage.NIGHT_HARD_CURFEW,
        )
        assertEquals("nightWindDown", hardCurfew.primaryActionCode)

        val windDown = PersonalStateSchedulerEngine.computeRecommendation(
            state = base, openSlicesCount = 2, pendingVerify = false, dueFsrsCount = 3, curfewStage = NightCurfewStage.EVENING_WIND_DOWN,
        )
        assertEquals("openQuizSprintVerify", windDown.primaryActionCode)

        val dueFsrs = PersonalStateSchedulerEngine.computeRecommendation(
            state = base, openSlicesCount = 2, pendingVerify = false, dueFsrsCount = 2, curfewStage = NightCurfewStage.DAYTIME,
        )
        assertEquals("openQuizSprintVerify", dueFsrs.primaryActionCode)
        assertEquals(ThinkingMoveCode.M6_RECALL, dueFsrs.matchedMove)

        val lowEnergy = PersonalStateSchedulerEngine.computeRecommendation(
            state = base.copy(energyScore = 1), openSlicesCount = 1, pendingVerify = false, dueFsrsCount = 0, curfewStage = NightCurfewStage.DAYTIME,
        )
        assertEquals(10, lowEnergy.suggestedMinutes)
        assertEquals("openQuizSprintVerify", lowEnergy.primaryActionCode)

        val highEnergy = PersonalStateSchedulerEngine.computeRecommendation(
            state = base.copy(energyScore = 5), openSlicesCount = 1, pendingVerify = false, dueFsrsCount = 0, curfewStage = NightCurfewStage.DAYTIME,
        )
        assertEquals(20, highEnergy.suggestedMinutes)
        assertEquals("startSlice10", highEnergy.primaryActionCode)
    }

    @Test
    fun `v263 ui upgrades preserve warm linen assets and 3-card verification hierarchy`() {
        val root = findProjectRoot()
        val verifyKt = File(root, "app/src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/ui/VerificationSubmitActivity.kt").readText()
        assertTrue(verifyKt.contains("CARD 1"))
        assertTrue(verifyKt.contains("CARD 2"))
        assertTrue(verifyKt.contains("CARD 3"))
        assertTrue(verifyKt.contains("＋ 新增节点"))

        val sanctuaryJs = File(root, "app/src/main/assets/sanctuary/sanctuary.js").readText()
        assertTrue(sanctuaryJs.contains("v263StateStrip"))
        assertTrue(sanctuaryJs.contains("v263-combo-badge"))
        assertTrue(sanctuaryJs.contains("v263-beat-row"))

        val cockpitJs = File(root, "app/src/main/assets/cockpit/app.js").readText()
        assertTrue(cockpitJs.contains("v263-scheduler-card"))
        assertTrue(cockpitJs.contains("personalStateV263"))
    }
}
