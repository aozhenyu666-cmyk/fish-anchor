package io.github.ccch1mneyyy.dsh_app.fish.anchor

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class V26104OfflineVerifyBreakpointAndSyncRefreshTest {

    private fun resolveAppDir(): File {
        val direct = File("app")
        return if (direct.isDirectory) direct else File(".")
    }

    @Test
    fun `offline Stage-2 verification rescue, queue advancement, 3m breather, and sanctuary refresh hold`() {
        val appDir = resolveAppDir()
        val javaRoot = File(appDir, "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor")

        val verifySrc = File(javaRoot, "ui/VerificationSubmitActivity.kt").readText()
        assertTrue(verifySrc.contains("stage2OfflineRescueBox"))
        assertTrue(verifySrc.contains("pending_semantic_audit"))
        assertTrue(verifySrc.contains("val firstOpen = db.listTodaySlices().firstOrNull"))
        assertTrue(verifySrc.contains("今日队列已清零"))
        assertTrue(verifySrc.contains("YumaoPrefs.setL0RecoveryUntilWallMs(this, now + 3 * 60_000L)"))

        val quizSrc = File(javaRoot, "ui/QuizGateActivity.kt").readText()
        assertTrue(quizSrc.contains("今日队列已清零"))
        assertTrue(quizSrc.contains("TaskBreakpointSnapshot("))
        assertTrue(quizSrc.contains("YumaoPrefs.setL0RecoveryUntilWallMs(this, now + 3 * 60_000L)"))

        val sanctuarySrc = File(javaRoot, "ui/FocusSanctuaryActivity.kt").readText()
        val onResumeBlock = sanctuarySrc.substringAfter("override fun onResume()")
            .substringBefore("override fun onActivityResult")
        assertTrue(onResumeBlock.contains("lastPushedHash = 0"))
        assertTrue(onResumeBlock.contains("pushStateAsync(shuffle = false)"))

        val bpBlock = sanctuarySrc.substringAfter("fun savePinnedBreakpoint(")
            .substringBefore("fun applyFlexDownscale(")
        assertTrue(bpBlock.contains("MicroBlockService.stop(app)"))
        assertTrue(bpBlock.contains("YumaoPrefs.setL0RecoveryUntilWallMs(app, now + 3 * 60_000L)"))
        assertTrue(bpBlock.contains("breakpoint_pause_3m"))
    }
}
