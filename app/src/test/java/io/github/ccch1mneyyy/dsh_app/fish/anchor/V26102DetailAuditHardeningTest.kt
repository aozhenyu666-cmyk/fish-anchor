package io.github.ccch1mneyyy.dsh_app.fish.anchor

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class V26102DetailAuditHardeningTest {

    private fun resolveAppDir(): File {
        val direct = File("app")
        return if (direct.isDirectory) direct else File(".")
    }

    @Test
    fun `capsule suppression, passive Gemini cooldown, recording debounce, and own TTS guard hold`() {
        val appDir = resolveAppDir()
        val javaRoot = File(appDir, "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor")

        val overlaySrc = File(javaRoot, "overlay/WindowOverlayGuard.kt").readText()
        assertTrue(overlaySrc.contains("AnchorA11yService.sanctuaryResumed"))
        assertTrue(overlaySrc.contains("AnchorA11yService.verificationOrQuizShowing"))
        assertTrue(overlaySrc.contains("LiveEnforcerGateActivity.isShowing"))

        val a11ySrc = File(javaRoot, "service/AnchorA11yService.kt").readText()
        assertTrue(a11ySrc.contains("lastPassiveGeminiConnectArmMs"))
        assertTrue(a11ySrc.contains("180_000L"))
        assertTrue(a11ySrc.contains("WindowOverlayGuard.dismissCapsule()"))

        val speakerSrc = File(javaRoot, "service/YumaoVoiceSpeaker.kt").readText()
        assertTrue(speakerSrc.contains("var lastOwnTtsWallMs: Long"))

        val sensorSrc = File(javaRoot, "service/AnchorLiveSignalSensor.kt").readText()
        assertTrue(sensorSrc.contains("pendingRecordingDropRunnable"))
        assertTrue(sensorSrc.contains("1_200L"))
        assertTrue(sensorSrc.contains("isOwnTtsWindow("))
        assertTrue(sensorSrc.contains("YumaoVoiceSpeaker.lastOwnTtsWallMs"))
    }

    @Test
    fun `shizuku binder recovery, quiz gate atomicity & night curfew, verification clarity, and sanctuary js hold`() {
        val appDir = resolveAppDir()
        val javaRoot = File(appDir, "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor")

        val shizukuClientSrc = File(javaRoot, "service/ShizukuProbeClient.kt").readText()
        assertTrue(shizukuClientSrc.contains("bindingInFlight.set(false)"))
        assertTrue(shizukuClientSrc.contains("fun diagnosticSummary(): String"))
        assertTrue(shizukuClientSrc.contains("Shizuku.unbindUserService(oldArgs, oldConn, true)"))

        val freezeSrc = File(javaRoot, "service/EntertainmentFreezeController.kt").readText()
        assertTrue(freezeSrc.contains("ShizukuProbeClient.diagnosticSummary()"))

        val quizSrc = File(javaRoot, "ui/QuizGateActivity.kt").readText()
        assertTrue(quizSrc.contains("override fun onNewIntent(intent: Intent?)"))
        assertTrue(quizSrc.contains("val daytimeRewardAllowed = currentCurfewStage()"))
        // Atomic pass counting happens only inside `if (ok)` after unfreeze succeeds
        val passCallBlock = quizSrc.substringAfter("EntertainmentFreezeController.grantTimedPassForApp(")
            .substringBefore("if (!daytimeRewardAllowed)")
        assertTrue(passCallBlock.contains("if (ok) {\r\n                            YumaoPrefs.incrementTodayTier2PassCount") ||
            passCallBlock.contains("if (ok) {\n                            YumaoPrefs.incrementTodayTier2PassCount"))

        val verifySrc = File(javaRoot, "ui/VerificationSubmitActivity.kt").readText()
        assertTrue(verifySrc.contains("mainHandler.post {"))
        assertTrue(verifySrc.contains("\"R1_DRIFT\" to \"跑题/漏前提\""))
        assertTrue(verifySrc.contains("\"R4_UNVERIFIED\" to \"缺核验依据\""))

        val sanctuaryJs = File(appDir, "src/main/assets/sanctuary/sanctuary.js").readText()
        assertTrue(sanctuaryJs.contains("window.onApplyFlexLateralPivot = function (explicitTarget)"))
    }
}
