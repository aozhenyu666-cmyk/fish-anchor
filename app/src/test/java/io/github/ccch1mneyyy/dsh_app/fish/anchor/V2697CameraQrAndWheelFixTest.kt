package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class V2697CameraQrAndWheelFixTest {

    private fun resolveAppDir(): File {
        val candidates = listOf(File("app"), File("."))
        return candidates.first { File(it, "src/main/assets").isDirectory }
    }

    @Test
    fun cameraQrScannerAnd2faPackagesPassAllFourProtectionLayers() {
        val criticalPkgs = listOf(
            "com.android.camera",
            "com.android.camera2",
            "com.vivo.camera",
            "com.iqoo.camera",
            "com.vivo.scanner",
            "com.iqoo.scanner",
            "com.vivo.ai.vision",
            "com.vivo.vision",
            "com.vivo.ai.lens",
            "com.github.android",
            "com.google.android.apps.authenticator2",
            "com.azure.authenticator",
            "com.authy.authy",
            "com.x8bit.bitwarden",
            "com.onepassword.android",
            "com.twofasapp",
            "io.ente.auth",
            "com.yubico.yubioath",
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller",
            "com.vivo.permissionmanager",
            "org.example.customqrcode.scanner",
        )
        for (pkg in criticalPkgs) {
            assertTrue("$pkg must pass isConstitutionalProtected", ProtectedAppPolicy.isConstitutionalProtected(pkg))
            assertTrue("$pkg must pass isCameraQrOrPermissionPackage", ProtectedAppPolicy.isCameraQrOrPermissionPackage(pkg))
            assertEquals(
                "$pkg must classify as CONSTITUTIONAL_NEVER_BLOCK",
                AppTier.CONSTITUTIONAL_NEVER_BLOCK,
                AppTierGuardEngine.classifyPackage(pkg),
            )
            assertTrue(
                "$pkg must survive hard bedtime curfew",
                NightCurfewAndBudgetEngine.isHardCurfewSurvivalEssential(pkg),
            )
            val gateDec = LivePresenceEnforcerEngine.evaluateLiveGate(
                LiveGateContext(
                    frontPackage = pkg,
                    liveHardwareOnline = false,
                    offlineSec = 60,
                    config = LiveEnforcerConfig(enabled = true, graceSec = 5),
                ),
            )
            assertFalse("$pkg must never be interrupted by Live gate", gateDec.shouldShowGate)
        }
        // Regular distractions must NOT be accidentally exempted
        assertFalse(ProtectedAppPolicy.isCameraQrOrPermissionPackage("tv.danmaku.bili"))
        assertFalse(ProtectedAppPolicy.isCameraQrOrPermissionPackage("com.ss.android.ugc.aweme"))
    }

    @Test
    fun a11yOverlayAndFreezeSelfHealContractsHold() {
        val javaRoot = File(resolveAppDir(), "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor")
        val a11ySrc = File(javaRoot, "service/AnchorA11yService.kt").readText()
        val overlaySrc = File(javaRoot, "overlay/WindowOverlayGuard.kt").readText()
        val freezeSrc = File(javaRoot, "service/EntertainmentFreezeController.kt").readText()

        assertFalse(
            "isTransientPkg must NOT filter out detectedOrganPackages (caused stale foreground on Camera)",
            a11ySrc.contains("pkg in detectedOrganPackages"),
        )
        assertTrue(a11ySrc.contains("isCameraQrOrPermissionPackage(pkg)"))
        assertTrue(a11ySrc.contains("WindowOverlayGuard.dismissCapsule()"))
        assertTrue(overlaySrc.contains("isCameraQrOrPermissionPackage(frontPkg)"))
        assertFalse(
            "healConstitutionalAndImeUnsuspendAsync must heal even when freeze switch is off",
            freezeSrc.substringAfter("fun healConstitutionalAndImeUnsuspendAsync")
                .substringBefore("exec.execute")
                .contains("if (!YumaoPrefs.shizukuFreezeEnabled(app)) return"),
        )
    }

    @Test
    fun sanctuaryWheelPreventsAccidentalTapAnd2sTickerReset() {
        val sanctuaryDir = File(resolveAppDir(), "src/main/assets/sanctuary")
        val js = File(sanctuaryDir, "sanctuary.js").readText()
        val html = File(sanctuaryDir, "index.html").readText()
        val css = File(sanctuaryDir, "sanctuary.css").readText()

        assertTrue(js.contains("var userPickedMinutes = 0;"))
        assertTrue(js.contains("wheelDragMoved"))
        assertTrue(js.contains("< 14"))
        val pointerDownBody = js.substringAfter("canvas.addEventListener('pointerdown'").substringBefore("window.addEventListener('pointermove'")
        assertFalse("pointerdown must not immediately snap selectedMinutes", pointerDownBody.contains("selectWheelMinutes"))
        assertTrue(js.contains("takeoverQuickBtn"))
        assertTrue(css.contains("Noto Serif CJK SC"))
        assertTrue(css.contains("#C96442"))
        assertTrue(css.contains("#F4F1EA"))
        assertTrue(css.contains("curfew-dark"))
        assertTrue(css.contains("white-space: normal"))
        assertFalse(html.contains("http://") || html.contains("https://"))
    }
}
