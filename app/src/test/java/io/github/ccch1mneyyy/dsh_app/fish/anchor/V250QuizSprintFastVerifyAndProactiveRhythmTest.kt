package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HardVerificationEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewStage
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveNudgeKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveRhythmEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveRhythmInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.QuizSprintVerificationEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V250QuizSprintFastVerifyAndProactiveRhythmTest {

    @Test
    fun `quiz sprint unlocks instant settle at 6 allows unlimited extra brushing and blocks night bank reward`() {
        val beforeThreshold = QuizSprintVerificationEngine.evaluateProgress(
            solvedCount = 5,
            wrongCount = 2,
            targetCount = 6,
            elapsedSec = 40,
            curfewStage = NightCurfewStage.DAYTIME,
        )
        assertFalse(beforeThreshold.canSettleNow)
        assertEquals(0, beforeThreshold.projectedBankMin)

        val atThreshold = QuizSprintVerificationEngine.evaluateProgress(
            solvedCount = 6,
            wrongCount = 1,
            targetCount = 6,
            elapsedSec = 55,
            curfewStage = NightCurfewStage.DAYTIME,
        )
        assertTrue(atThreshold.canSettleNow)
        assertEquals(HardVerificationEngine.BONUS_BANK_PER_10M_MIN, atThreshold.projectedBankMin)

        // Extra continuous brushing adds capped bonus without forcing stop
        val extraNine = QuizSprintVerificationEngine.evaluateSettle(
            solvedCount = 9,
            wrongCount = 1,
            targetCount = 6,
            elapsedSec = 95,
            curfewStage = NightCurfewStage.DAYTIME,
        )
        assertTrue(extraNine.allowed)
        assertEquals(HardVerificationEngine.BONUS_BANK_PER_10M_MIN + 1, extraNine.bankAwardMin)

        val extraTwenty = QuizSprintVerificationEngine.evaluateSettle(
            solvedCount = 21,
            wrongCount = 2,
            targetCount = 6,
            elapsedSec = 240,
            curfewStage = NightCurfewStage.DAYTIME,
        )
        assertTrue(extraTwenty.allowed)
        assertEquals(QuizSprintVerificationEngine.MAX_TOTAL_SPRINT_BANK_MIN, extraTwenty.bankAwardMin)

        // Night wind-down / curfew: can brush for study & FSRS, zero break reward
        val nightSettle = QuizSprintVerificationEngine.evaluateSettle(
            solvedCount = 8,
            wrongCount = 0,
            targetCount = 6,
            elapsedSec = 80,
            curfewStage = NightCurfewStage.EVENING_WIND_DOWN,
        )
        assertTrue(nightSettle.allowed)
        assertEquals(0, nightSettle.bankAwardMin)
    }

    @Test
    fun `proactive rhythm triggers on idle daytime unlock and fsrs stall while silencing focus break night and cap`() {
        val unlockSpark = ProactiveRhythmEngine.evaluate(
            ProactiveRhythmInput(
                hourOfDay = 10,
                curfewStage = NightCurfewStage.DAYTIME,
                proactiveEnabled = true,
                screenOffDurationMin = 14,
                minutesSinceLastNudge = 50,
                nudgesTodayCount = 1,
                todayVerifiedSlots = 0,
                isUnlockEvent = true,
            ),
        )
        assertEquals(ProactiveNudgeKind.UNLOCK_QUIZ_SPARK, unlockSpark.kind)
        assertEquals(6, unlockSpark.targetQuizCount)

        val stallMistakes = ProactiveRhythmEngine.evaluate(
            ProactiveRhythmInput(
                hourOfDay = 15,
                curfewStage = NightCurfewStage.DAYTIME,
                proactiveEnabled = true,
                minutesSinceLastProgress = 42,
                minutesSinceLastNudge = 45,
                nudgesTodayCount = 2,
                dueFsrsCount = 4,
                todayVerifiedSlots = 2,
                isUnlockEvent = false,
            ),
        )
        assertEquals(ProactiveNudgeKind.STALL_MISTAKE_RECALL, stallMistakes.kind)
        assertEquals(6, stallMistakes.targetQuizCount)

        val silencedInFocus = ProactiveRhythmEngine.evaluate(
            ProactiveRhythmInput(
                hourOfDay = 15,
                activeFocusRunning = true,
                screenOffDurationMin = 20,
                minutesSinceLastNudge = 90,
                isUnlockEvent = true,
            ),
        )
        assertEquals(ProactiveNudgeKind.NONE, silencedInFocus.kind)

        val silencedAtNight = ProactiveRhythmEngine.evaluate(
            ProactiveRhythmInput(
                hourOfDay = 23,
                curfewStage = NightCurfewStage.EVENING_WIND_DOWN,
                minutesSinceLastProgress = 60,
                dueFsrsCount = 3,
                isUnlockEvent = false,
            ),
        )
        assertEquals(ProactiveNudgeKind.NONE, silencedAtNight.kind)

        val silencedAtCap = ProactiveRhythmEngine.evaluate(
            ProactiveRhythmInput(
                hourOfDay = 19,
                minutesSinceLastProgress = 60,
                nudgesTodayCount = ProactiveRhythmEngine.MAX_NUDGES_PER_DAY,
                dueFsrsCount = 5,
                isUnlockEvent = false,
            ),
        )
        assertEquals(ProactiveNudgeKind.NONE, silencedAtCap.kind)
    }

    @Test
    fun `v25 zero lag verification surgery proactive overlay and release version checks hold`() {
        val root = findProjectRoot()
        val gradleText = File(root, "app/build.gradle.kts").readText()
        assertTrue(Regex("\"(2[5-9]|[3-9]\\d)\\.\\d+\\.\\d+-fish-anchor\"").containsMatchIn(gradleText))

        val apiAgent = File(root, "app/src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/service/YumaoApiAgent.kt").readText()
        assertTrue(apiAgent.contains("4_000L"))
        assertTrue(apiAgent.contains("AtomicBoolean(false)"))

        val verifyActivity = File(root, "app/src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/ui/VerificationSubmitActivity.kt").readText()
        assertTrue(verifyActivity.contains("REQ_QUIZ_SPRINT_VERIFY"))
        assertTrue(verifyActivity.contains("submitStage2LocalInstant"))

        val quizGate = File(root, "app/src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/ui/QuizGateActivity.kt").readText()
        assertTrue(quizGate.contains("EXTRA_VERIFY_SPRINT"))
        assertTrue(quizGate.contains("settleVerifySprintNow"))

        val overlayGuard = File(root, "app/src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/overlay/WindowOverlayGuard.kt").readText()
        assertTrue(overlayGuard.contains("showProactiveRhythmOverlay"))
        assertTrue(overlayGuard.contains("launchVerifySprint"))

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
