package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AutoProvisionEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.StructuredDebateJudgeEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TailscaleBridgeConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V261011GuidedDebateRadialDeckAndAutoProvisionTest {

    private fun resolveAppDir(): File {
        val candidates = listOf(File("app"), File("."))
        return candidates.firstOrNull { File(it, "src/main/AndroidManifest.xml").isFile }
            ?: error("Could not locate app module dir from ${File(".").absolutePath}")
    }

    @Test
    fun structuredDebateJudgeReproducesAndResolvesScreenshotLoopWithLockedSlots() {
        // Round 1: user's actual Screenshot 2 answer (has concrete action + tonight context, lacks proof + defense)
        val r1Text = "在接下来 今晚 20 分钟内 完成省考言语理解题库的第 10 页的前 15 道题。修改后订正并且反思，p14 题库已经做完了"
        val eval1 = StructuredDebateJudgeEngine.evaluateScheduleRubric(r1Text)
        assertFalse(eval1.paceAudit.suspicious)
        assertTrue(eval1.slots.first { it.id == StructuredDebateJudgeEngine.RubricSlotId.NOW_ACTION }.passed)
        assertFalse(eval1.slots.first { it.id == StructuredDebateJudgeEngine.RubricSlotId.PROOF_METHOD }.passed)
        assertFalse(eval1.slots.first { it.id == StructuredDebateJudgeEngine.RubricSlotId.INTERRUPT_DEFENSE }.passed)

        val verdict1 = StructuredDebateJudgeEngine.reconcileVerdict(
            attemptRound = 1,
            rawAnswer = r1Text,
            localEval = eval1,
            aiScore = 56,
            aiPassed = false,
            aiCritique = "有页码题量，但缺防打断措施",
            aiCounterQ = "20分钟后的防打断怎么防，写不出来吗？",
            previousRoundScore = 0,
        )
        assertFalse(verdict1.passed)
        assertFalse("Mocking phrase must be sanitized", verdict1.nextStepGuide.contains("写不出来吗"))
        assertTrue(verdict1.lockedPassedSlotIds.contains(StructuredDebateJudgeEngine.RubricSlotId.NOW_ACTION.name))
        assertTrue(verdict1.quickPatchChips.isNotEmpty())

        // Round 2: user taps 1-tap proof + defense patches; score cannot drop & passes cleanly
        val r2Text = "$r1Text；验收：红笔标错因并拍照；防打断：手机扣桌开专注锁"
        val locked1 = verdict1.lockedPassedSlotIds.mapNotNull { id ->
            StructuredDebateJudgeEngine.RubricSlotId.entries.firstOrNull { it.name == id }
        }.toSet()
        val eval2 = StructuredDebateJudgeEngine.evaluateScheduleRubric(r2Text, locked1)
        assertTrue(eval2.allCorePassed)
        val verdict2 = StructuredDebateJudgeEngine.reconcileVerdict(
            attemptRound = 2,
            rawAnswer = r2Text,
            localEval = eval2,
            aiScore = 40, // Even if a noisy LLM gave 40, floor & non-regression protect user
            aiPassed = false,
            aiCritique = "动作明确",
            aiCounterQ = "",
            previousRoundScore = verdict1.score,
        )
        assertTrue("All core slots passed on Round 2 must unlock focus", verdict2.passed)
        assertTrue("Score must be strictly non-decreasing", verdict2.score >= verdict1.score)
        assertTrue(verdict2.targetSummary.contains("10页") || verdict2.targetSummary.contains("言语"))
    }

    @Test
    fun unitPaceAuditFlagsBluffPacingAndRound3EnforcesAntiDeadlockCap() {
        val bluff = "接下来5道题做1小时，用红笔订正，手机放一边"
        val pace = StructuredDebateJudgeEngine.auditUnitPace(bluff)
        assertTrue("5道题做1小时 must trigger pace audit warning", pace.suspicious)
        assertTrue(pace.warning.contains("配速预警"))

        // If Round 1 AI fails because bluff pace, Round 1 rejects
        val evalBluff = StructuredDebateJudgeEngine.evaluateScheduleRubric(bluff)
        val vBluff = StructuredDebateJudgeEngine.reconcileVerdict(
            attemptRound = 1,
            rawAnswer = bluff,
            localEval = evalBluff,
            aiScore = 70,
            aiPassed = true,
            aiCritique = "",
            aiCounterQ = "",
            previousRoundScore = 0,
        )
        assertFalse(vBluff.passed)

        // Anti-deadlock cap: Round 3 with >= 2 core slots and concrete text forces constructive pass
        val twoSlots = "接下来20分钟完成言语理解第10页前15道题，用红笔标错因并拍照"
        val evalTwo = StructuredDebateJudgeEngine.evaluateScheduleRubric(twoSlots)
        assertEquals(2, evalTwo.passedCoreCount)
        val vRound3 = StructuredDebateJudgeEngine.reconcileVerdict(
            attemptRound = 3,
            rawAnswer = twoSlots,
            localEval = evalTwo,
            aiScore = 55,
            aiPassed = false,
            aiCritique = "仍缺防打断",
            aiCounterQ = "写一下防打断",
            previousRoundScore = 58,
        )
        assertTrue(vRound3.passed)
        assertTrue(vRound3.forcedAntiDeadlockPass)
        assertTrue(vRound3.score >= 70)
    }

    @Test
    fun autoProvisionHydratesFreshConfigOrderCandidatesAndPreservesOverrides() {
        val preset = AutoProvisionEngine.FixedPresetProfile(
            primaryHost = "laptop-hanac4q6.tailc51dda.ts.net",
            primaryPort = 443,
            lanFallbackHosts = AutoProvisionEngine.parseHostPortList("192.168.1.5:8765,192.168.1.127:8765"),
            pcToken = "tok_test_32chars",
            apiBaseUrl = "",
            apiKey = "",
            apiModel = "",
        )
        val emptyCfg = TailscaleBridgeConfig(host = "", obsidianBridgePort = 8765, authToken = "", autoSyncEnabled = false)
        assertTrue(AutoProvisionEngine.shouldHydrateBridge(emptyCfg, preset))
        val hydrated = AutoProvisionEngine.buildHydratedBridgeConfig(emptyCfg, preset)
        assertEquals("192.168.1.5", hydrated.host)
        assertEquals(8765, hydrated.obsidianBridgePort)
        assertEquals("tok_test_32chars", hydrated.authToken)
        assertTrue(hydrated.autoSyncEnabled)

        val candidates = AutoProvisionEngine.buildOrderedCandidates(hydrated, preset)
        assertEquals(listOf("192.168.1.5:8765", "192.168.1.127:8765", "laptop-hanac4q6.tailc51dda.ts.net:443"), candidates.map { "${it.host}:${it.port}" })

        // User override host + token must not be overwritten
        val customCfg = TailscaleBridgeConfig(host = "10.0.0.8", obsidianBridgePort = 8765, authToken = "custom_tok", autoSyncEnabled = false)
        assertFalse(AutoProvisionEngine.shouldHydrateBridge(customCfg, preset))
        assertFalse(AutoProvisionEngine.shouldHydrateApi("sk-user-key", preset))
    }

    @Test
    fun radialStackedDeckSanctuaryOrbAndFailoverContractsPresent() {
        val appDir = resolveAppDir()
        val cockpitJs = File(appDir, "src/main/assets/cockpit/app.js").readText(Charsets.UTF_8)
        val cockpitCss = File(appDir, "src/main/assets/cockpit/styles.css").readText(Charsets.UTF_8)
        assertTrue(cockpitJs.contains("brainos-deck-stack"))
        assertTrue(cockpitJs.contains("brainosRadialOverlay"))
        assertTrue(cockpitJs.contains("openBrainOsRadialArc"))
        assertTrue(cockpitJs.contains("1. @BrainOS 6 大超级触发器"))
        assertFalse(cockpitJs.contains("http://"))
        assertTrue(cockpitCss.contains("radialSpringIn"))
        assertTrue(cockpitCss.contains("brainos-radial-node.magnetic"))

        val sanctuaryHtml = File(appDir, "src/main/assets/sanctuary/index.html").readText(Charsets.UTF_8)
        val sanctuaryJs = File(appDir, "src/main/assets/sanctuary/sanctuary.js").readText(Charsets.UTF_8)
        val sanctuaryCss = File(appDir, "src/main/assets/sanctuary/sanctuary.css").readText(Charsets.UTF_8)
        assertTrue(sanctuaryHtml.contains("orbRadialArc"))
        assertFalse(sanctuaryHtml.contains("http://") || sanctuaryHtml.contains("https://"))
        assertTrue(sanctuaryJs.contains("ORB_ARC_SATELLITES"))
        assertTrue(sanctuaryJs.contains("tool-drawer-tabs"))
        assertTrue(sanctuaryCss.contains("orbSatPop"))

        val popupSrc = File(appDir, "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/ui/ProactivePopupActivity.kt").readText(Charsets.UTF_8)
        assertTrue(popupSrc.contains("gradePopupSubmissionGuided"))
        assertTrue(popupSrc.contains("renderDynamicPatchChips"))
        assertTrue(popupSrc.contains("refreshLiveScheduleRubric"))

        val manifestSrc = File(appDir, "src/main/AndroidManifest.xml").readText(Charsets.UTF_8)
        assertTrue(manifestSrc.contains("android:usesCleartextTraffic=\"true\""))

        val gradleSrc = File(appDir, "build.gradle.kts").readText(Charsets.UTF_8)
        assertTrue(gradleSrc.contains("yumaoPublicRelease"))
        assertTrue(gradleSrc.contains("PRESET_PC_TOKEN"))
    }
}
