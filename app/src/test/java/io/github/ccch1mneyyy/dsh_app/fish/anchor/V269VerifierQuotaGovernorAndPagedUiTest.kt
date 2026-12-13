package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.*
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ScreenshotHandoffHelper
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class V269VerifierQuotaGovernorAndPagedUiTest {

    private fun resolveAppDir(): File {
        val candidates = listOf(File("app"), File("."))
        return candidates.first { File(it, "src/main/assets").isDirectory }
    }

    @Test
    fun globalDispatchGovernorEnforcesPriorityQuietWindowsAndCooldown() {
        val now = 1_000_000_000L
        val base = GovernorInput(
            priority = DispatchPriority.P1_STATE_TRIGGER,
            sourceTag = "unlock_quiz_spark",
            nowWallMs = now,
            lastAnyProactiveWallMs = 0L,
            proactiveCountToday = 0,
        )
        assertTrue(GlobalDispatchGovernorEngine.evaluate(base).allowed)

        // Quiet windows block P1..P3
        assertFalse(GlobalDispatchGovernorEngine.evaluate(base.copy(focusSliceRunning = true)).allowed)
        assertFalse(GlobalDispatchGovernorEngine.evaluate(base.copy(geminiLiveOnline = true)).allowed)
        assertFalse(GlobalDispatchGovernorEngine.evaluate(base.copy(breakPassActive = true)).allowed)
        assertFalse(GlobalDispatchGovernorEngine.evaluate(base.copy(inL0Recovery = true)).allowed)
        assertFalse(GlobalDispatchGovernorEngine.evaluate(base.copy(curfewStage = NightCurfewStage.EVENING_WIND_DOWN)).allowed)
        assertFalse(GlobalDispatchGovernorEngine.evaluate(base.copy(mutedUntilWallMs = now + 60_000L)).allowed)

        // P0 always bypasses quiet & cooldown
        assertTrue(
            GlobalDispatchGovernorEngine.evaluate(
                base.copy(
                    priority = DispatchPriority.P0_OBLIGATION,
                    focusSliceRunning = true,
                    geminiLiveOnline = true,
                    mutedUntilWallMs = now + 60_000L,
                ),
            ).allowed,
        )

        // Daily cap & 25m shared global cooldown
        assertFalse(GlobalDispatchGovernorEngine.evaluate(base.copy(proactiveCountToday = 6)).allowed)
        val cd = GlobalDispatchGovernorEngine.evaluate(base.copy(lastAnyProactiveWallMs = now - 10 * 60_000L))
        assertFalse(cd.allowed)
        assertEquals("global_cooldown", cd.reasonCode)
        assertEquals(15, cd.cooldownRemainingMin)

        // Allowed after 25m cooldown expires
        assertTrue(GlobalDispatchGovernorEngine.evaluate(base.copy(lastAnyProactiveWallMs = now - 26 * 60_000L)).allowed)
    }

    @Test
    fun liveVsTextQuotaDecouplesLiveFromTextAbuse() {
        // 10:1 ratio: 10m Live unlocks 1m text + 3m cold-start grace = 4m earned
        val ratio10 = LiveCompanionEngine.evaluateTextModeGate(
            todayLiveSec = 10 * 60,
            todayGeminiTextUsedSec = 3 * 60,
            verifiedSlotsToday = 0,
            ratioLiveToText = 10,
            enabled = true,
        )
        assertEquals(4 * 60, ratio10.earnedTextSec)
        assertEquals(60, ratio10.remainingTextSec)
        assertFalse(ratio10.blocked)

        val ratio10Blocked = LiveCompanionEngine.evaluateTextModeGate(
            todayLiveSec = 10 * 60,
            todayGeminiTextUsedSec = 4 * 60,
            verifiedSlotsToday = 0,
            ratioLiveToText = 10,
            enabled = true,
        )
        assertTrue(ratio10Blocked.blocked)

        // Verified slice gives +2m bonus
        val bonus = LiveCompanionEngine.evaluateTextModeGate(
            todayLiveSec = 0,
            todayGeminiTextUsedSec = 4 * 60,
            verifiedSlotsToday = 1,
            ratioLiveToText = 5,
            enabled = true,
        )
        assertEquals(5 * 60, bonus.earnedTextSec)
        assertFalse(bonus.blocked)

        // Disabled guard never blocks
        assertFalse(ratio10Blocked.copy().let {
            LiveCompanionEngine.evaluateTextModeGate(
                todayLiveSec = 0,
                todayGeminiTextUsedSec = 9999,
                verifiedSlotsToday = 0,
                ratioLiveToText = 10,
                enabled = false,
            ).blocked
        })
    }

    @Test
    fun unifiedPopupPolicyProtectsGeminiLiveWhileBlockingExcessTextOnly() {
        val textBlocked = UnifiedPopupPolicyEngine.evaluate(
            UnifiedPolicyInput(
                frontPackage = ProtectedAppPolicy.GEMINI_PACKAGE,
                isGeminiOrHelper = true,
                geminiTextQuotaBlocked = true,
                geminiLiveCurrentlyActive = false,
                geminiTextQuotaSummary = "Gemini 文字配额已用完",
            ),
        )
        assertEquals(UnifiedPolicyAction.SANCTUARY_AI_LANDING_VALVE, textBlocked.action)
        assertTrue(textBlocked.reason.contains("配额已用完"))

        // Same user with Gemini Live active -> allowed without interruption!
        val liveProtected = UnifiedPopupPolicyEngine.evaluate(
            UnifiedPolicyInput(
                frontPackage = ProtectedAppPolicy.GEMINI_PACKAGE,
                isGeminiOrHelper = true,
                geminiTextQuotaBlocked = true,
                aiLandingValveDue = true,
                geminiLiveCurrentlyActive = true,
            ),
        )
        assertNotEquals(UnifiedPolicyAction.SANCTUARY_AI_LANDING_VALVE, liveProtected.action)
    }

    @Test
    fun stage2RubricProtocolFixesAttempt2PassWhilePreservingV262RetryRule() {
        assertEquals(3950L, Stage2RubricProtocol.DEADLINE_MS)
        assertEquals(8500L, Stage2RubricProtocol.PHONE_SEMANTIC_CASCADE_DEADLINE_MS)
        val probe = AdversarialProbe(
            probeId = "p1",
            probeType = "what_if",
            question = "分母是谁？",
            expectedAnchors = listOf("全国业务量"),
            scaffoldHint = "看分母单位",
            scaffoldChoices = listOf("选业务量", "选收入"),
            scaffoldCorrectIndex = 0,
            skillCode = "S1",
        )
        val passJson = AnchorJson.encode(
            mapOf(
                "pass" to true,
                "verdict" to "pass",
                "matched_skill" to "S1",
                "defect_codes" to emptyList<String>(),
                "reason" to "分母口径正确",
                "next_probe" to "下一题",
                "downshift_choices" to emptyList<String>(),
            ),
        )
        val passAttempt2 = Stage2RubricProtocol.parse(passJson, probe, "分母是全国业务量", attempts = 2, assisted = true)
        assertNotNull(passAttempt2)
        assertTrue(passAttempt2!!.passedAll)

        // V262 rule: retry at attempts >= 2 still rejected as invalid
        val retryJson = AnchorJson.encode(
            mapOf(
                "pass" to false,
                "verdict" to "retry",
                "matched_skill" to "S1",
                "defect_codes" to listOf("R3_LOGIC_GAP"),
                "reason" to "逻辑缺口",
                "next_probe" to "补全理由",
                "downshift_choices" to emptyList<String>(),
            ),
        )
        assertNull(Stage2RubricProtocol.parse(retryJson, probe, "答错了", attempts = 2, assisted = false))
    }

    @Test
    fun screenshotTimestampNormalizationHandlesSecondsAndMilliseconds() {
        assertEquals(0L, ScreenshotHandoffHelper.normalizeMediaTimestampWallMs(0L))
        assertEquals(1_765_000_000_000L, ScreenshotHandoffHelper.normalizeMediaTimestampWallMs(1_765_000_000L))
        assertEquals(1_765_000_000_123L, ScreenshotHandoffHelper.normalizeMediaTimestampWallMs(1_765_000_000_123L))
    }

    @Test
    fun selfCheckDoctorPassesVersion26AndReportsPipelineAndGovernor() {
        val rep = SelfCheckDoctorEngine.evaluate(
            SelfCheckSnapshot(
                versionName = "26.9.0-fish-anchor",
                versionCode = 20261213L,
                nowWallMs = 1_765_000_000_000L,
                dayPhase = DayPhase.ACTIVE_FLOW,
                wartimeOverrideActive = false,
                lockDecision = DefensiveLockDecision(
                    shouldKeepLocked = true,
                    inStudyWindow = true,
                    quotaMet = false,
                    currentUnits = 0,
                    targetUnits = 2,
                    statusBadge = "锁",
                    reason = "focus",
                ),
                a11yEnabled = true,
                watchdogAlive = true,
                a11yGuardSwitchOn = true,
                frontPackage = "com.fenbi.android.servant",
                detectedImeCount = 1,
                detectedOrganPackages = emptyList(),
                leakedThirdPartyOrganPackages = emptyList(),
                shizukuReady = true,
                shizukuStatus = "ok",
                notifListenerGranted = true,
                notifListenerConnected = true,
                rawGeminiNotifications = emptyList(),
                liveTruthVerdict = LiveTruthArbiter.resolveHardwareVerifiedLive(
                    kernelMicActive = false, kernelCameraActive = false, kernelScreenActive = false,
                    kernelFgsLiveActive = false, shizukuKernelUsed = false, micRecording = false,
                    voicePlayback = false, audioInComm = false, cameraBusy = false, virtualDisplayActive = false,
                    a11yShareChip = false, a11yGeminiOverlay = false, notifLiveActive = false,
                    notifScreenShareActive = false, notifCameraActive = false,
                    guidedVisionButtonState = GuidedVisionButtonState.ABSENT, idleWithoutHardwareSec = 0,
                ),
                guidedVisionState = GuidedVisionButtonState.ABSENT,
                apiConfigured = true,
                apiModel = "gpt-4o",
                apiProbeOk = true,
                apiProbeNote = "OK",
                overlayReady = true,
                exactAlarmReady = true,
                batteryIgnored = true,
                escalationStageLevel = 0,
                idleMinutes = 0,
                fastTestEnabled = false,
                corruptedAnchorDetected = false,
                corruptedContractDetected = false,
                pinnedFocusAnchor = "资料P15第3题",
                safBound = true,
                obsidianSyncStatus = "已同步",
                mediaPermissionState = "full",
                pcBridgeReachable = true,
                geminiTextQuotaSummary = "Live 10m→文字余 2m(5:1)",
                schedulerNudgesToday = 1,
                schedulerDailyCap = 6,
            ),
        )
        assertEquals(CheckSeverity.PASS, rep.items.first { it.id == "version" }.severity)
        assertEquals(CheckSeverity.PASS, rep.items.first { it.id == "media_verify_pipeline" }.severity)
        assertTrue(rep.items.any { it.id == "gemini_quota_and_scheduler" })
    }

    @Test
    fun v269ManifestPagedUiAndOfflineAssetHygieneVerified() {
        val appDir = resolveAppDir()
        val manifest = File(appDir, "src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("READ_MEDIA_VISUAL_USER_SELECTED"))
        assertFalse(manifest.contains("android.permission.CAMERA"))

        val cockpitJs = File(appDir, "src/main/assets/cockpit/app.js").readText()
        assertFalse(cockpitJs.contains("deckPrev"))
        assertFalse(cockpitJs.contains("deckNext"))
        assertTrue(cockpitJs.contains("cycleHomeMode"))
        assertTrue(cockpitJs.contains("verificationTracks"))

        val sanctuaryHtml = File(appDir, "src/main/assets/sanctuary/index.html").readText()
        assertTrue(sanctuaryHtml.contains("sanctuaryPagerBar"))
        assertTrue(sanctuaryHtml.contains("onSwitchSanctuaryPage"))

        val verifyKt = File(appDir, "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/ui/VerificationSubmitActivity.kt").readText()
        assertTrue(verifyKt.contains("override fun onSaveInstanceState"))
        assertTrue(verifyKt.contains("override fun onRequestPermissionsResult"))
        assertFalse(verifyKt.contains("YumaoDb.get(this).saveMemory"))

        listOf("cockpit", "sanctuary", "thinkingflow", "aicoach", "quizstudio").forEach { dir ->
            val html = File(appDir, "src/main/assets/$dir/index.html").readText()
            assertFalse("$dir/index.html must remain 100% offline", Regex("https?://").containsMatchIn(html))
        }
    }
}
