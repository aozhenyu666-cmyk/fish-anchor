package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CognitiveSkillCode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewStage
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryEnforcementMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ThinkingGymEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedPolicyAction
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedPolicyInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedPopupPolicyEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.V26OfflineAssetLoader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V260MegaBankTopicSprintAndRedTeamTest {

    @Test
    fun `offline_bank_v26 json parses cleanly with 300+ unique verified civil service questions`() {
        val root = findProjectRoot()
        val jsonFile = File(root, "app/src/main/assets/quiz/offline_bank_v26.json")
        assertTrue("offline_bank_v26.json must exist", jsonFile.exists())

        val parsed = V26OfflineAssetLoader.parseQuizBankJson(jsonFile.readText(Charsets.UTF_8))
        assertTrue("Expected >= 300 questions, got ${parsed.size}", parsed.size >= 300)

        val seenStems = HashSet<String>()
        val topicCounts = HashMap<String, Int>()
        for (q in parsed) {
            assertEquals("Question ${q.id} must have 4 options", 4, q.options.size)
            assertTrue("Question ${q.id} answer invalid: ${q.answer}", q.answer in setOf("A", "B", "C", "D"))
            assertTrue("Question ${q.id} analysis missing", q.analysis.isNotBlank())
            assertTrue("Duplicate stem detected: ${q.id}", seenStems.add(q.stem.trim()))
            topicCounts[q.topic] = (topicCounts[q.topic] ?: 0) + 1
        }
        assertTrue("资料分析 >= 100, got ${topicCounts["资料分析"]}", (topicCounts["资料分析"] ?: 0) >= 100)
        assertTrue("判断推理 >= 80, got ${topicCounts["判断推理"]}", (topicCounts["判断推理"] ?: 0) >= 80)
        assertTrue("言语理解 >= 50, got ${topicCounts["言语理解"]}", (topicCounts["言语理解"] ?: 0) >= 50)
        assertTrue("数量常识 >= 25, got ${topicCounts["数量常识"]}", (topicCounts["数量常识"] ?: 0) >= 25)
    }

    @Test
    fun `thinking_drills_v26 json parses 115+ drills balanced across all 6 cognitive skills`() {
        val root = findProjectRoot()
        val drillFile = File(root, "app/src/main/assets/quiz/thinking_drills_v26.json")
        assertTrue("thinking_drills_v26.json must exist", drillFile.exists())

        val drills = V26OfflineAssetLoader.parseThinkingDrillsJson(drillFile.readText(Charsets.UTF_8))
        assertTrue("Expected >= 115 drills, got ${drills.size}", drills.size >= 115)

        val skillCounts = CognitiveSkillCode.entries.associateWith { sk ->
            drills.count { ThinkingGymEngine.resolveSkillForDrill(it) == sk }
        }
        CognitiveSkillCode.entries.forEach { sk ->
            assertTrue("Skill ${sk.code} count too low: ${skillCounts[sk]}", (skillCounts[sk] ?: 0) >= 15)
        }
    }

    @Test
    fun `redteam fixes prevent ai valve study lock curfew bypass and webview xss`() {
        // P0 #4: Gemini curfew/AI valve must NOT hijack study apps or launcher once user left Gemini
        val studyOutsideGemini = UnifiedPopupPolicyEngine.evaluate(
            UnifiedPolicyInput(
                frontPackage = "com.fenbi.android.screening",
                isGeminiOrHelper = false,
                isStudyOrExtraSafe = true,
                aiLandingValveDue = true,
                geminiCurfewBlocked = true,
                sanctuaryMode = SanctuaryEnforcementMode.STRICT_PORTAL,
            ),
        )
        assertNotEquals(UnifiedPolicyAction.SANCTUARY_AI_LANDING_VALVE, studyOutsideGemini.action)

        // P0 #5: Hard curfew must honor SanctuaryEnforcementMode.OFF
        val curfewWhenOff = UnifiedPopupPolicyEngine.evaluate(
            UnifiedPolicyInput(
                frontPackage = "com.vivo.browser",
                nightCurfewStage = NightCurfewStage.NIGHT_HARD_CURFEW,
                sanctuaryMode = SanctuaryEnforcementMode.OFF,
            ),
        )
        assertNotEquals(UnifiedPolicyAction.SANCTUARY_NIGHT_CURFEW, curfewWhenOff.action)

        // P0 #1: Single utility app pass (anyActiveBreakPass = false, activePassValid = false) must NEVER unlock Bilibili
        val singlePassLeakAttempt = UnifiedPopupPolicyEngine.evaluate(
            UnifiedPolicyInput(
                frontPackage = "tv.danmaku.bili",
                isBlacklist = true,
                activePassValid = false,
                anyActiveBreakPass = false,
                defensiveLockActive = true,
            ),
        )
        assertEquals(UnifiedPolicyAction.SANCTUARY_BLACKLIST_PULLBACK, singlePassLeakAttempt.action)
    }

    @Test
    fun `v26 db version 12 assets wiring xss escaping and offline html checks hold`() {
        val root = findProjectRoot()
        val gradleText = File(root, "app/build.gradle.kts").readText()
        assertTrue(gradleText.contains("\"26.10.1-fish-anchor\""))

        val dbText = File(root, "app/src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/data/YumaoDb.kt").readText()
        assertTrue(dbText.contains("DB_VERSION = 12"))
        assertTrue(dbText.contains("setWriteAheadLoggingEnabled(true)"))
        assertTrue(dbText.contains("offline_bank_v26.json"))
        assertTrue(dbText.contains("persistAsync"))

        val a11yText = File(root, "app/src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/service/AnchorA11yService.kt").readText()
        assertTrue(a11yText.contains("bp == \"*\""))

        val cockpitJs = File(root, "app/src/main/assets/cockpit/app.js").readText()
        val sanctuaryJs = File(root, "app/src/main/assets/sanctuary/sanctuary.js").readText()
        assertTrue(cockpitJs.contains("&#39;"))
        assertTrue(sanctuaryJs.contains("&#39;"))

        val quizGateText = File(root, "app/src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/ui/QuizGateActivity.kt").readText()
        assertTrue(quizGateText.contains("专刷错题"))
        assertTrue(quizGateText.contains("persistAsync"))

        listOf(
            "app/src/main/assets/cockpit/index.html",
            "app/src/main/assets/sanctuary/index.html",
            "app/src/main/assets/aicoach/index.html",
            "app/src/main/assets/quizstudio/index.html",
        ).forEach { rel ->
            val html = File(root, rel).readText()
            assertFalse("$rel must stay offline without http://", html.contains("http://"))
            assertFalse("$rel must stay offline without https://", html.contains("https://"))
        }
    }

    private fun findProjectRoot(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".")
        while (dir != null) {
            if (File(dir, "app/build.gradle.kts").exists()) return dir
            dir = dir.parentFile
        }
        return File("D:\\code\\fish-anchor")
    }
}
