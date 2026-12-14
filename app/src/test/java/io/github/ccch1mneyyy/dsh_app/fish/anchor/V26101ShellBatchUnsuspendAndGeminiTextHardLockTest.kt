package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedPolicyAction
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedPolicyInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedPopupPolicyEngine
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V26101ShellBatchUnsuspendAndGeminiTextHardLockTest {

    private fun resolveAppDir(): File {
        val direct = File("app")
        return if (direct.isDirectory) direct else File(".")
    }

    @Test
    fun `batch unsuspend and suspend commands chunk by 32 and avoid per-package loop unless fallback`() {
        assertEquals("echo NO_TARGETS", ProtectedAppPolicy.buildUnsuspendShellCmd(emptyList()))
        assertEquals("echo NO_TARGETS", ProtectedAppPolicy.buildSuspendShellCmd(emptyList()))

        val pkgs = (1..40).map { "com.example.pkg$it" }
        val unsuspendCmd = ProtectedAppPolicy.buildUnsuspendShellCmd(pkgs)
        assertTrue(unsuspendCmd.contains("cmd package unsuspend --user 0 "))
        assertTrue(unsuspendCmd.endsWith("echo UNSUSPENDED:40"))
        assertEquals(2, Regex("cmd package unsuspend --user 0 ").findAll(unsuspendCmd).count())
        assertTrue(unsuspendCmd.contains("com.example.pkg1"))
        assertTrue(unsuspendCmd.contains("com.example.pkg40"))

        val suspendCmd = ProtectedAppPolicy.buildSuspendShellCmd(pkgs)
        assertTrue(suspendCmd.contains("cmd package suspend --user 0 "))
        assertTrue(suspendCmd.endsWith("echo SUSPENDED:40"))
        assertEquals(2, Regex("cmd package suspend --user 0 ").findAll(suspendCmd).count())
    }

    @Test
    fun `unified policy locks Gemini text-only when live gate triggers unless Live is active`() {
        val textBlocked = UnifiedPopupPolicyEngine.evaluate(
            UnifiedPolicyInput(
                frontPackage = ProtectedAppPolicy.GEMINI_PACKAGE,
                isGeminiOrHelper = true,
                liveGateShouldTrigger = true,
                geminiLiveCurrentlyActive = false,
            ),
        )
        assertEquals(UnifiedPolicyAction.SANCTUARY_LIVE_PULLBACK, textBlocked.action)

        val liveAllowed = UnifiedPopupPolicyEngine.evaluate(
            UnifiedPolicyInput(
                frontPackage = ProtectedAppPolicy.GEMINI_PACKAGE,
                isGeminiOrHelper = true,
                liveGateShouldTrigger = true,
                geminiLiveCurrentlyActive = true,
            ),
        )
        assertNotEquals(UnifiedPolicyAction.SANCTUARY_LIVE_PULLBACK, liveAllowed.action)
    }

    @Test
    fun `shizuku timeout default freeze-off self-heal and strict Live gate contracts hold in source`() {
        val appDir = resolveAppDir()
        val javaRoot = File(appDir, "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor")

        val shizukuServiceSrc = File(javaRoot, "service/YumaoShizukuUserService.kt").readText()
        assertTrue(shizukuServiceSrc.contains("timeoutMs = 15_000L"))

        val shizukuClientSrc = File(javaRoot, "service/ShizukuProbeClient.kt").readText()
        assertTrue(shizukuClientSrc.contains("else 15_000L"))

        val prefsSrc = File(javaRoot, "data/YumaoPrefs.kt").readText()
        assertTrue(prefsSrc.contains("getBoolean(\"shizuku_freeze_enabled\", false)"))

        val freezeSrc = File(javaRoot, "service/EntertainmentFreezeController.kt").readText()
        assertTrue(freezeSrc.contains("healSuspendedAppsWhenFreezeOffAsync"))
        assertTrue(freezeSrc.contains("if (YumaoPrefs.shizukuFreezeEnabled(app) && otherTargets.isNotEmpty())"))

        val revivalSrc = File(javaRoot, "service/ServiceRevivalCoordinator.kt").readText()
        assertTrue(revivalSrc.contains("healSuspendedAppsWhenFreezeOffAsync(app)"))

        val a11ySrc = File(javaRoot, "service/AnchorA11yService.kt").readText()
        assertFalse(a11ySrc.contains("firstOfflineWallMs == 0L && front !in ProtectedAppPolicy.GEMINI_PACKAGES"))
        assertTrue(a11ySrc.contains("LiveEnforcerGateActivity.launchLiveRequired"))

        val gateSrc = File(javaRoot, "ui/LiveEnforcerGateActivity.kt").readText()
        assertTrue(gateSrc.contains("AnchorA11yService.latestGeminiFullscreenLiveUi"))
        assertTrue(gateSrc.contains("armTextBriefGraceWindow(this, 60)"))
        assertTrue(gateSrc.contains("lastTextBriefYieldWallMs"))
    }
}
