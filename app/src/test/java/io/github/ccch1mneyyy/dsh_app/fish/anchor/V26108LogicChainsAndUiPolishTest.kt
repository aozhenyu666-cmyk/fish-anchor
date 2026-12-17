package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AntiBypassCheckInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AntiBypassHealthEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AntiBypassSeverity
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveCompanionEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V26108LogicChainsAndUiPolishTest {

    private fun resolveAppDir(): File {
        val candidates = listOf(File("app"), File("."))
        return candidates.firstOrNull { File(it, "src/main/AndroidManifest.xml").isFile }
            ?: error("Could not locate app module dir from ${File(".").absolutePath}")
    }

    @Test
    fun emergencyRelaxIsBlockedDuringCurfewAndCappedAtTwoWithCooldown() {
        val now = 1_790_000_000_000L

        val nightDenied = NightCurfewAndBudgetEngine.evaluateEmergencyRelaxRequest(
            curfewStage = NightCurfewStage.NIGHT_HARD_CURFEW,
            usedToday = 0,
            lastUsedWallMs = 0L,
            nowMs = now,
        )
        assertFalse(nightDenied.allowed)
        assertTrue(nightDenied.reason.contains("深夜"))

        val first = NightCurfewAndBudgetEngine.evaluateEmergencyRelaxRequest(
            curfewStage = NightCurfewStage.DAYTIME,
            usedToday = 0,
            lastUsedWallMs = 0L,
            nowMs = now,
        )
        assertTrue(first.allowed)
        assertEquals(1, first.remainingAfter)

        val cooldownDenied = NightCurfewAndBudgetEngine.evaluateEmergencyRelaxRequest(
            curfewStage = NightCurfewStage.DAYTIME,
            usedToday = 1,
            lastUsedWallMs = now - 10 * 60_000L,
            nowMs = now,
        )
        assertFalse(cooldownDenied.allowed)
        assertTrue(cooldownDenied.reason.contains("冷却"))

        val second = NightCurfewAndBudgetEngine.evaluateEmergencyRelaxRequest(
            curfewStage = NightCurfewStage.DAYTIME,
            usedToday = 1,
            lastUsedWallMs = now - 50 * 60_000L,
            nowMs = now,
        )
        assertTrue(second.allowed)
        assertEquals(0, second.remainingAfter)

        val thirdDenied = NightCurfewAndBudgetEngine.evaluateEmergencyRelaxRequest(
            curfewStage = NightCurfewStage.DAYTIME,
            usedToday = 2,
            lastUsedWallMs = now - 60 * 60_000L,
            nowMs = now,
        )
        assertFalse(thirdDenied.allowed)
        assertTrue(thirdDenied.reason.contains("2/2"))
    }

    @Test
    fun strictVisionCameraEvaluatesCameraDropYieldAndCooldown() {
        val now = 1_790_000_000_000L

        val disabled = LiveCompanionEngine.evaluateStrictVisionCamera(
            strictCameraEnabled = false,
            liveOnline = true,
            cameraOrScreenActive = false,
            cameraYieldActive = false,
            cameraOfflineSec = 40,
            lastAlertWallMs = 0L,
            nowWallMs = now,
        )
        assertFalse(disabled.cameraMissing)
        assertFalse(disabled.shouldAlert)

        val activeCam = LiveCompanionEngine.evaluateStrictVisionCamera(
            strictCameraEnabled = true,
            liveOnline = true,
            cameraOrScreenActive = true,
            cameraYieldActive = false,
            cameraOfflineSec = 40,
            lastAlertWallMs = 0L,
            nowWallMs = now,
        )
        assertFalse(activeCam.cameraMissing)
        assertFalse(activeCam.shouldAlert)

        val yieldGrace = LiveCompanionEngine.evaluateStrictVisionCamera(
            strictCameraEnabled = true,
            liveOnline = true,
            cameraOrScreenActive = false,
            cameraYieldActive = true,
            cameraOfflineSec = 40,
            lastAlertWallMs = 0L,
            nowWallMs = now,
        )
        assertFalse(yieldGrace.shouldAlert)

        val shortDrop = LiveCompanionEngine.evaluateStrictVisionCamera(
            strictCameraEnabled = true,
            liveOnline = true,
            cameraOrScreenActive = false,
            cameraYieldActive = false,
            cameraOfflineSec = 10,
            lastAlertWallMs = 0L,
            nowWallMs = now,
        )
        assertTrue(shortDrop.cameraMissing)
        assertFalse(shortDrop.shouldAlert)
        assertTrue(shortDrop.capsuleTag.contains("画面断10s"))

        val alertDue = LiveCompanionEngine.evaluateStrictVisionCamera(
            strictCameraEnabled = true,
            liveOnline = true,
            cameraOrScreenActive = false,
            cameraYieldActive = false,
            cameraOfflineSec = 30,
            lastAlertWallMs = 0L,
            nowWallMs = now,
        )
        assertTrue(alertDue.shouldAlert)

        val cooledDown = LiveCompanionEngine.evaluateStrictVisionCamera(
            strictCameraEnabled = true,
            liveOnline = true,
            cameraOrScreenActive = false,
            cameraYieldActive = false,
            cameraOfflineSec = 45,
            lastAlertWallMs = now - 30_000L,
            nowWallMs = now,
        )
        assertFalse(cooledDown.shouldAlert)
    }

    @Test
    fun antiBypassFlagsHalfArmedShizukuOfflineState() {
        val now = 1_790_000_000_000L
        val halfArmed = AntiBypassHealthEngine.evaluate(
            AntiBypassCheckInput(
                antiUninstallEnabled = true,
                shizukuFreezeEnabled = true,
                shizukuOnline = false,
                a11yAlive = true,
                sanctuaryOff = false,
                disabledSinceWallMs = now - 40 * 60_000L,
                lastReminderWallMs = 0L,
                nowWallMs = now,
                curfewStage = NightCurfewStage.DAYTIME,
                activeFocusRunning = false,
                activeBreakRunning = false,
            ),
        )
        assertFalse(halfArmed.allArmed)
        assertTrue(halfArmed.halfArmedShizukuOffline)
        assertTrue(halfArmed.shouldRemind)
        assertEquals(AntiBypassSeverity.WARN, halfArmed.severity)
        assertTrue(halfArmed.missingLabels.any { it.contains("Shizuku") })
    }

    @Test
    fun crossModuleWiringAndEditorialUiPolishContractsHold() {
        val appDir = resolveAppDir()
        val pkgDir = File(appDir, "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor")

        val receiverSrc = File(pkgDir, "service/RefreezeAlarmReceiver.kt").readText()
        assertTrue(receiverSrc.contains("PASS_TYPE_SCOUTING"))
        assertTrue(receiverSrc.contains("handleScoutingPulseExpiry"))
        assertTrue(receiverSrc.contains("postShizukuOfflineBootAlertIfNeeded"))

        val a11ySrc = File(pkgDir, "service/AnchorA11yService.kt").readText()
        assertTrue(a11ySrc.contains("val morningRitualDoneNow"))
        assertTrue(a11ySrc.contains("MorningRitualActivity.launch(app)"))
        assertTrue(a11ySrc.contains("latestCameraOrScreenActive"))

        val sanActSrc = File(pkgDir, "ui/FocusSanctuaryActivity.kt").readText()
        assertTrue(sanActSrc.contains("evaluateEmergencyRelaxRequest"))
        assertTrue(sanActSrc.contains("toggleStrictVisionCameraMode"))
        assertTrue(sanActSrc.contains("openShizukuAppNow"))
        val relaxFn = sanActSrc.substringAfter("fun pauseAllGuardFor30m()").substringBefore("fun fireGeminiAudit()")
        assertFalse(relaxFn.contains("tempUnfreezeForMinutes"))

        val sanCss = File(appDir, "src/main/assets/sanctuary/sanctuary.css").readText()
        assertTrue(sanCss.contains(".sheet-tunnel-row.cols-3"))
        assertTrue(sanCss.contains(".sheet-tunnel-row.cols-2"))
        assertTrue(sanCss.contains(".sheet-group"))

        val sanHtml = File(appDir, "src/main/assets/sanctuary/index.html").readText()
        assertFalse(sanHtml.contains("http://") || sanHtml.contains("https://"))

        val mrHtml = File(appDir, "src/main/assets/morningritual/index.html").readText()
        assertFalse(mrHtml.contains("http://") || mrHtml.contains("https://"))
    }
}
