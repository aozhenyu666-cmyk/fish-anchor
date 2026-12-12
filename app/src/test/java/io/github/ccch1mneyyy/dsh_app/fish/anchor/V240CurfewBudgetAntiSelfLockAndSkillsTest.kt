package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CognitiveSkillCode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewStage
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryEnforcementMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TailscaleBridgeConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TailscaleBridgeProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ThinkingGymEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedPolicyAction
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedPolicyInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedPopupPolicyEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V240CurfewBudgetAntiSelfLockAndSkillsTest {

    @Test
    fun `night curfew resolves three stages across day winddown hard curfew and morning wakeup`() {
        val policy = NightCurfewPolicy() // 22:30 windDown, 23:30 hardLock, 06:30 wakeup
        assertEquals(NightCurfewStage.DAYTIME, NightCurfewAndBudgetEngine.resolveStage(14, 0, policy))
        assertEquals(NightCurfewStage.DAYTIME, NightCurfewAndBudgetEngine.resolveStage(22, 29, policy))
        assertEquals(NightCurfewStage.EVENING_WIND_DOWN, NightCurfewAndBudgetEngine.resolveStage(22, 30, policy))
        assertEquals(NightCurfewStage.EVENING_WIND_DOWN, NightCurfewAndBudgetEngine.resolveStage(23, 29, policy))
        assertEquals(NightCurfewStage.NIGHT_HARD_CURFEW, NightCurfewAndBudgetEngine.resolveStage(23, 30, policy))
        assertEquals(NightCurfewStage.NIGHT_HARD_CURFEW, NightCurfewAndBudgetEngine.resolveStage(1, 45, policy))
        assertEquals(NightCurfewStage.NIGHT_HARD_CURFEW, NightCurfewAndBudgetEngine.resolveStage(6, 29, policy))
        assertEquals(NightCurfewStage.DAYTIME, NightCurfewAndBudgetEngine.resolveStage(6, 30, policy))
    }

    @Test
    fun `hard curfew blocks browsers and unclassified apps while keeping phone alarm settings imes`() {
        assertTrue(NightCurfewAndBudgetEngine.isHardCurfewSurvivalEssential("com.android.dialer"))
        assertTrue(NightCurfewAndBudgetEngine.isHardCurfewSurvivalEssential("com.android.deskclock"))
        assertTrue(NightCurfewAndBudgetEngine.isHardCurfewSurvivalEssential("com.android.settings"))
        assertTrue(NightCurfewAndBudgetEngine.isHardCurfewSurvivalEssential("com.eg.android.AlipayGphone"))
        assertTrue(NightCurfewAndBudgetEngine.isHardCurfewSurvivalEssential("com.tailscale.ipn"))

        assertFalse(NightCurfewAndBudgetEngine.isHardCurfewSurvivalEssential("com.vivo.browser"))
        assertFalse(NightCurfewAndBudgetEngine.isHardCurfewSurvivalEssential("com.tencent.mm"))
        assertFalse(NightCurfewAndBudgetEngine.isHardCurfewSurvivalEssential("com.taobao.taobao"))
        assertFalse(NightCurfewAndBudgetEngine.isHardCurfewSurvivalEssential("tv.danmaku.bili"))

        val browserHardDecision = UnifiedPopupPolicyEngine.evaluate(
            UnifiedPolicyInput(
                frontPackage = "com.vivo.browser",
                nightCurfewStage = NightCurfewStage.NIGHT_HARD_CURFEW,
                isHardCurfewSurvivalEssential = false,
            ),
        )
        assertEquals(UnifiedPolicyAction.SANCTUARY_NIGHT_CURFEW, browserHardDecision.action)
    }

    @Test
    fun `trial pause enforces strict portal block curfew block 2 per day 60m cooldown and 2 quiz questions`() {
        val now = 1_700_000_000_000L

        val strictDenied = NightCurfewAndBudgetEngine.evaluateTrialPauseRequest(
            sanctuaryMode = SanctuaryEnforcementMode.STRICT_PORTAL,
            curfewStage = NightCurfewStage.DAYTIME,
            mandatoryTakeoverPending = false,
            pausesUsedToday = 0,
            lastPauseWallMs = 0L,
            nowMs = now,
        )
        assertFalse(strictDenied.allowed)

        val nightDenied = NightCurfewAndBudgetEngine.evaluateTrialPauseRequest(
            sanctuaryMode = SanctuaryEnforcementMode.TRIAL_SOFT,
            curfewStage = NightCurfewStage.EVENING_WIND_DOWN,
            mandatoryTakeoverPending = false,
            pausesUsedToday = 0,
            lastPauseWallMs = 0L,
            nowMs = now,
        )
        assertFalse(nightDenied.allowed)

        val cooldownDenied = NightCurfewAndBudgetEngine.evaluateTrialPauseRequest(
            sanctuaryMode = SanctuaryEnforcementMode.TRIAL_SOFT,
            curfewStage = NightCurfewStage.DAYTIME,
            mandatoryTakeoverPending = false,
            pausesUsedToday = 1,
            lastPauseWallMs = now - 25 * 60_000L,
            nowMs = now,
        )
        assertFalse(cooldownDenied.allowed)

        val dayAllowed = NightCurfewAndBudgetEngine.evaluateTrialPauseRequest(
            sanctuaryMode = SanctuaryEnforcementMode.TRIAL_SOFT,
            curfewStage = NightCurfewStage.DAYTIME,
            mandatoryTakeoverPending = false,
            pausesUsedToday = 1,
            lastPauseWallMs = now - 65 * 60_000L,
            nowMs = now,
        )
        assertTrue(dayAllowed.allowed)
        assertEquals(2, dayAllowed.requiredQuizCount)
        assertEquals(10, dayAllowed.durationMin)
    }

    @Test
    fun `tier2 quiz pass blocks wind down loop enforces 4 per day and 15m same app cooldown`() {
        val now = 1_700_000_000_000L
        val windDownQuiz = NightCurfewAndBudgetEngine.evaluateTier2PassRequest(
            curfewStage = NightCurfewStage.EVENING_WIND_DOWN,
            isBlacklist = false,
            isUtility = true,
            requestKind = "quiz_pass",
            freePassesUsedToday = 0,
            windDownPassesUsedToday = 0,
            sameAppLastPassEndMs = 0L,
            nowMs = now,
        )
        assertFalse(windDownQuiz.allowed)

        val blacklistDenied = NightCurfewAndBudgetEngine.evaluateTier2PassRequest(
            curfewStage = NightCurfewStage.DAYTIME,
            isBlacklist = true,
            isUtility = false,
            requestKind = "quiz_pass",
            freePassesUsedToday = 0,
            windDownPassesUsedToday = 0,
            sameAppLastPassEndMs = 0L,
            nowMs = now,
        )
        assertFalse(blacklistDenied.allowed)

        val cooldownDenied = NightCurfewAndBudgetEngine.evaluateTier2PassRequest(
            curfewStage = NightCurfewStage.DAYTIME,
            isBlacklist = false,
            isUtility = true,
            requestKind = "quiz_pass",
            freePassesUsedToday = 1,
            windDownPassesUsedToday = 0,
            sameAppLastPassEndMs = now - 5 * 60_000L,
            nowMs = now,
        )
        assertFalse(cooldownDenied.allowed)

        val budgetDenied = NightCurfewAndBudgetEngine.evaluateTier2PassRequest(
            curfewStage = NightCurfewStage.DAYTIME,
            isBlacklist = false,
            isUtility = true,
            requestKind = "quiz_pass",
            freePassesUsedToday = 4,
            windDownPassesUsedToday = 0,
            sameAppLastPassEndMs = 0L,
            nowMs = now,
        )
        assertFalse(budgetDenied.allowed)
        assertEquals(1, NightCurfewAndBudgetEngine.MAX_WAVE2_EXTENSIONS_PER_PASS)
    }

    @Test
    fun `strict mode never self locks on transition grace and never blocks study or wechat at morning gate`() {
        val transitionOk = UnifiedPopupPolicyEngine.evaluate(
            UnifiedPolicyInput(
                frontPackage = "com.vivo.launcher",
                ownAppTransitionGrace = true,
                sanctuaryMode = SanctuaryEnforcementMode.STRICT_PORTAL,
                mandatoryTakeoverPending = true,
            ),
        )
        assertEquals(UnifiedPolicyAction.SUPPRESS_OWN_UI, transitionOk.action)

        val studyMorningAllowed = UnifiedPopupPolicyEngine.evaluate(
            UnifiedPolicyInput(
                frontPackage = "com.fenbi.android.screening",
                isStudyOrExtraSafe = true,
                morningThinkingGateRequired = true,
                sanctuaryMode = SanctuaryEnforcementMode.STRICT_PORTAL,
            ),
        )
        assertEquals(UnifiedPolicyAction.ALLOW_SAFE, studyMorningAllowed.action)

        val blacklistPausedDenied = UnifiedPopupPolicyEngine.evaluate(
            UnifiedPolicyInput(
                frontPackage = "tv.danmaku.bili",
                isBlacklist = true,
                defensiveLockActive = true,
                sanctuaryTrialPaused = true,
                sanctuaryMode = SanctuaryEnforcementMode.TRIAL_SOFT,
            ),
        )
        assertEquals(UnifiedPolicyAction.SANCTUARY_BLACKLIST_PULLBACK, blacklistPausedDenied.action)

        assertFalse("com.google.android.gms" in ProtectedAppPolicy.REAL_GEMINI_INTERACTIVE_PACKAGES)
        assertTrue(ProtectedAppPolicy.GEMINI_PACKAGE in ProtectedAppPolicy.REAL_GEMINI_INTERACTIVE_PACKAGES)
    }

    @Test
    fun `thinking gym maps 30 seed drills across all 6 cognitive skills`() {
        assertEquals(30, ThinkingGymEngine.SEED_DRILLS.size)
        val counts = CognitiveSkillCode.entries.associateWith { sk ->
            ThinkingGymEngine.SEED_DRILLS.count { ThinkingGymEngine.resolveSkillForDrill(it) == sk }
        }
        CognitiveSkillCode.entries.forEach { sk ->
            assertTrue("Skill ${sk.code} must have at least 1 drill", (counts[sk] ?: 0) >= 1)
        }
    }

    @Test
    fun `tailscale pairing supports yumao deeplink bare token and api ai path`() {
        val dl = TailscaleBridgeProtocol.parseQuickPairingInput(
            "yumao://pair?host=laptop-hanac4q6.tailc51dda.ts.net&port=443&token=yumao_test_token_123456",
        )
        assertTrue(dl.matchedTriadOrUrl)
        assertEquals("laptop-hanac4q6.tailc51dda.ts.net", dl.host)
        assertEquals(443, dl.port)
        assertEquals("yumao_test_token_123456", dl.token)

        val bare = TailscaleBridgeProtocol.parseQuickPairingInput("yumao_secret_key_abcdef123456")
        assertFalse(bare.matchedTriadOrUrl)
        assertEquals("yumao_secret_key_abcdef123456", bare.token)

        val cfg = TailscaleBridgeConfig(host = "laptop-hanac4q6.tailc51dda.ts.net", obsidianBridgePort = 443, authToken = "tok123")
        assertEquals("https://laptop-hanac4q6.tailc51dda.ts.net/health", TailscaleBridgeProtocol.obsidianHealthUrl(cfg))
    }

    @Test
    fun `warm linen ui tokens keepalive watchdog and static asset invariants hold`() {
        val root = findProjectRoot()
        val gradleText = File(root, "app/build.gradle.kts").readText()
        assertTrue(Regex("\"(2[4-9]|[3-9]\\d)\\.\\d+\\.\\d+-fish-anchor\"").containsMatchIn(gradleText))

        val manifestText = File(root, "app/src/main/AndroidManifest.xml").readText()
        assertTrue(manifestText.contains("YumaoKeepAliveJobService"))
        assertTrue(manifestText.contains("android:scheme=\"yumao\""))

        val clientText = File(root, "app/src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/service/TailscaleBridgeClient.kt").readText()
        assertTrue(clientText.contains("/api/ai/models") && clientText.contains("/api/ai"))
        assertFalse(clientText.contains("/api/a2a/v1"))

        val cockpitCss = File(root, "app/src/main/assets/cockpit/styles.css").readText()
        val sanctuaryCss = File(root, "app/src/main/assets/sanctuary/sanctuary.css").readText()
        assertTrue(cockpitCss.contains("#F4F1EA"))
        assertTrue(cockpitCss.contains("#1C1917"))
        assertTrue(sanctuaryCss.contains("#F4F1EA"))
        assertTrue(sanctuaryCss.contains("curfew-dark"))

        val htmlFiles = listOf(
            "app/src/main/assets/cockpit/index.html",
            "app/src/main/assets/sanctuary/index.html",
            "app/src/main/assets/aicoach/index.html",
            "app/src/main/assets/quizstudio/index.html",
        )
        htmlFiles.forEach { rel ->
            val html = File(root, rel).readText()
            assertFalse("$rel must remain offline-safe without http://", html.contains("http://"))
            assertFalse("$rel must remain offline-safe without https://", html.contains("https://"))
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
