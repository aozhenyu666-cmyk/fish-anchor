package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class V261017CameraAndQrZeroInterferenceTest {

    private fun resolveAppDir(): File {
        val candidates = listOf(File("app"), File("."))
        return candidates.first { File(it, "src/main/assets").isDirectory }
    }

    @Test
    fun cameraHardwareInUseBeatsEveryPopupAndCurfewLayer() {
        val cases = listOf(
            "com.tencent.mm",
            "com.eg.android.AlipayGphone",
            "com.sankuai.meituan",
            "com.taobao.taobao",
            "com.bbk.launcher2",
            "com.android.camera",
            "com.vivo.camera",
        )
        for (pkg in cases) {
            val dec = UnifiedPopupPolicyEngine.evaluate(
                UnifiedPolicyInput(
                    frontPackage = pkg,
                    isHomeLauncher = pkg.contains("launcher"),
                    isTier2Utility = pkg.contains("meituan") || pkg.contains("taobao"),
                    sanctuaryMode = SanctuaryEnforcementMode.STRICT_PORTAL,
                    nightCurfewStage = NightCurfewStage.NIGHT_HARD_CURFEW,
                    mandatoryTakeoverPending = true,
                    escalationStage = 3,
                    morningThinkingGateRequired = true,
                    liveGateShouldTrigger = true,
                    liveOfflineSec = 120,
                    defensiveLockActive = true,
                    focusSliceRunning = true,
                    wartimeActive = true,
                    cameraHardwareInUse = true,
                ),
            )
            assertEquals("$pkg must yield ALLOW_CONSTITUTIONAL when camera hardware active", UnifiedPolicyAction.ALLOW_CONSTITUTIONAL, dec.action)
            assertEquals("$pkg priority must be 0", 0, dec.priority)
            assertTrue("$pkg must dismiss guard overlays", dec.shouldDismissGuardOverlays)
        }
    }

    @Test
    fun livePresenceGateNeverInterruptsActiveCameraOrQrSession() {
        for (pkg in listOf("com.tencent.mm", "com.eg.android.AlipayGphone", "com.sankuai.meituan")) {
            val gateDec = LivePresenceEnforcerEngine.evaluateLiveGate(
                LiveGateContext(
                    frontPackage = pkg,
                    config = LiveEnforcerConfig(enabled = true, graceSec = 5, enforceOverWeChat = true, enforceOverStudy = true),
                    liveHardwareOnline = false,
                    offlineSec = 60,
                    strikesIn10m = 3,
                    cooldownUntilWallMs = 9_999_999_999_999L,
                    nowMs = 1_000_000L,
                    cameraHardwareInUse = true,
                ),
            )
            assertFalse("$pkg must never trigger Live gate while camera hardware is active", gateDec.shouldShowGate)
        }
    }

    @Test
    fun expandedOemCameraPackagesAreProtectedAndEntertainmentStaysBlocked() {
        val oemCams = listOf(
            "com.vivo.cameracard",
            "com.vivo.cameraroll",
            "com.vivo.album",
            "com.oplus.camera",
            "com.oneplus.camera",
            "com.hihonor.camera",
            "com.sec.android.app.camera",
            "com.google.android.GoogleCamera",
            "com.example.qrscan.app",
            "com.example.scanqr.tool",
        )
        for (pkg in oemCams) {
            assertTrue("$pkg must pass isCameraQrOrPermissionPackage", ProtectedAppPolicy.isCameraQrOrPermissionPackage(pkg))
            assertTrue("$pkg must pass isConstitutionalProtected", ProtectedAppPolicy.isConstitutionalProtected(pkg))
        }
        assertFalse(ProtectedAppPolicy.isCameraQrOrPermissionPackage("tv.danmaku.bili"))
        assertFalse(ProtectedAppPolicy.isCameraQrOrPermissionPackage("com.ss.android.ugc.aweme"))
    }

    @Test
    fun shizukuProbeDropsDumpsysMediaCameraLock() {
        val javaRoot = File(resolveAppDir(), "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor")
        val shizukuSrc = File(javaRoot, "service/YumaoShizukuUserService.kt").readText()
        assertFalse(
            "YumaoShizukuUserService must NOT invoke dumpsys media.camera (CameraService binder contention)",
            shizukuSrc.contains("dumpsys media.camera"),
        )
        assertTrue(shizukuSrc.contains("cmd appops get"))
    }

    @Test
    fun allBackgroundLaunchersAndOverlaysGuardCameraOrQrProtectedSession() {
        val javaRoot = File(resolveAppDir(), "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor")
        val targets = listOf(
            "service/AnchorA11yService.kt",
            "overlay/WindowOverlayGuard.kt",
            "ui/FocusSanctuaryActivity.kt",
            "ui/LiveEnforcerGateActivity.kt",
            "service/RefreezeAlarmReceiver.kt",
            "service/AnchorGuardianService.kt",
            "service/ProactivePushRouter.kt",
        )
        for (rel in targets) {
            val src = File(javaRoot, rel).readText()
            assertTrue("$rel must guard with isCameraOrQrProtectedSession", src.contains("isCameraOrQrProtectedSession"))
        }
        val a11ySrc = File(javaRoot, "service/AnchorA11yService.kt").readText()
        assertTrue(a11ySrc.contains("isCameraQrOrPermissionPackage(pkg)"))
        assertTrue(a11ySrc.contains("WindowOverlayGuard.dismissCapsule()"))
        assertFalse(a11ySrc.contains("pkg in detectedOrganPackages"))
    }
}
