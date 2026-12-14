package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class V2698SafetyPlanWizardAndQuizPersistTest {

    private fun resolveAppDir(): File {
        val candidates = listOf(File("app"), File("."))
        return candidates.first { File(it, "src/main/assets").isDirectory }
    }

    @Test
    fun planBuilderRejectsVagueGoalsAndCompilesExecutableSlicesAndBrief() {
        assertFalse(PlanBuilderEngine.validateDeliverable("学习").ok)
        assertFalse(PlanBuilderEngine.validateDeliverable("刷题").ok)
        assertFalse(PlanBuilderEngine.validateDeliverable("看书加油").ok)
        assertTrue(PlanBuilderEngine.validateDeliverable("行测资料分析 P14 做完 5 题并核对草稿").ok)

        val compiled = PlanBuilderEngine.compilePlan(
            PlanDraftInput(
                deliverable = "行测资料分析 P14 做完 5 题并核对草稿",
                trapCode = "gemini_text_drift",
                first10sAction = "把手机侧放并翻开 P14 写出第 1 行公式",
                sliceMinutes = 15,
                verifyMode = "photo_desk",
            ),
            todayKey = "2026-12-14",
            nowMs = 1_700_000_000_000L,
        )
        assertEquals(3, compiled.slices.size)
        assertEquals(10, compiled.slices[0].durationMin)
        assertEquals(15, compiled.slices[1].durationMin)
        assertTrue(compiled.ifThenRule.contains("4 分钟"))
        assertTrue(compiled.geminiTriggerBrief.contains("【语锚单步触发指令"))
        assertTrue(compiled.geminiTriggerBrief.contains("P14"))
    }

    @Test
    fun quizSprintDraftRoundTripsRespectsTtlAndRetryQueueDedup() {
        val now = 2_000_000_000L
        val draft = QuizSprintDraft(
            solvedCount = 4,
            wrongCount = 1,
            targetCorrect = 6,
            openedWallMs = now - 180_000L,
            updatedWallMs = now - 60_000L,
            seenIds = listOf("q1", "q2", "q3", "q4", "q5"),
            retryIds = listOf("q2", "q4"),
            currentQuestionId = "q6",
            topicFilter = "资料分析",
            mistakesOnly = false,
        )
        val encoded = QuizSprintVerificationEngine.encodeDraft(draft)
        val decoded = QuizSprintVerificationEngine.decodeDraft(encoded)
        assertNotNull(decoded)
        assertEquals(4, decoded?.solvedCount)
        assertEquals(listOf("q2", "q4"), decoded?.retryIds)
        assertEquals("q6", decoded?.currentQuestionId)
        assertTrue(QuizSprintVerificationEngine.isDraftValid(decoded, nowMs = now))
        assertFalse(QuizSprintVerificationEngine.isDraftValid(decoded, nowMs = now + 50 * 60_000L))

        val added = QuizSprintVerificationEngine.addRetryId(listOf("q2", "q4"), "q2")
        assertEquals(listOf("q2", "q4"), added)
        val removed = QuizSprintVerificationEngine.removeRetryId(listOf("q2", "q4"), "q2")
        assertEquals(listOf("q4"), removed)
    }

    @Test
    fun safetyEscapesAntiUninstallDefaultOffAndAlarmYieldContractsHold() {
        val appDir = resolveAppDir()
        val javaRoot = File(appDir, "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor")
        val prefsSrc = File(javaRoot, "data/YumaoPrefs.kt").readText()
        val adminSrc = File(javaRoot, "service/YumaoDeviceAdminReceiver.kt").readText()
        val a11ySrc = File(javaRoot, "service/AnchorA11yService.kt").readText()
        val alarmSrc = File(javaRoot, "service/RefreezeAlarmReceiver.kt").readText()
        val manifestSrc = File(appDir, "src/main/AndroidManifest.xml").readText()

        assertTrue(prefsSrc.contains("getBoolean(KEY_ANTI_UNINSTALL_ENABLED, false)"))
        assertTrue(prefsSrc.contains("getBoolean(KEY_SYSTEM_TOOLS_ALWAYS_EXEMPT, true)"))
        assertTrue(adminSrc.contains("fun deactivateNow(context: Context)"))
        assertFalse(adminSrc.substringAfter("onDisableRequested").substringBefore("companion object").contains("维护窗"))
        assertTrue(adminSrc.contains("fun deactivateInMaintenanceWindow(context: Context): Boolean = deactivateNow(context)"))
        assertTrue(a11ySrc.contains("if (!YumaoPrefs.antiUninstallEnabled(app)) return false"))
        assertTrue(alarmSrc.contains("AnchorA11yService.verificationOrQuizShowing"))
        assertTrue(manifestSrc.contains(".ui.PlanBuilderActivity"))

        val pbDir = File(appDir, "src/main/assets/planbuilder")
        val pbHtml = File(pbDir, "index.html").readText()
        val pbCss = File(pbDir, "planbuilder.css").readText()
        val pbJs = File(pbDir, "planbuilder.js").readText()
        assertFalse(pbHtml.contains("http://") || pbHtml.contains("https://"))
        assertTrue(pbCss.contains("Noto Serif CJK SC"))
        assertTrue(pbCss.contains("#C96442"))
        assertTrue(pbCss.contains("min-height: 44px"))
        assertTrue(pbCss.contains("prefers-reduced-motion: reduce"))
        assertTrue(pbJs.contains("onNextFromStep1"))
        assertTrue(pbJs.contains("onCommitAndStart"))
    }
}
