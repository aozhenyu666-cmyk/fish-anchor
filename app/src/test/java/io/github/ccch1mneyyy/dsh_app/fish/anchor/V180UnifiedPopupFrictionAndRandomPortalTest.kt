package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProgressiveFrictionEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryCardKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryEnforcementMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryWheelContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryWheelEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedPolicyAction
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedPolicyInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedPopupPolicyEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V180UnifiedPopupFrictionAndRandomPortalTest {

    private fun resolveProjectRoot(): File {
        val candidates = listOf(File("."), File("app/.."), File("D:/code/fish-anchor"))
        return candidates.first { File(it, "app/src/main/assets/cockpit/app.js").exists() }
    }

    @Test
    fun progressiveFriction_escalatesPauseTapsAndReasonAcrossRepeatedAttempts() {
        val now = 1_765_500_000_000L
        val (spec1, ts1) = ProgressiveFrictionEngine.evaluateAppAttempt("com.taobao.taobao", "淘宝", emptyList(), now, baseTapCount = 4)
        assertEquals(1, spec1.attemptNumber)
        assertEquals(5, spec1.pauseSeconds)
        assertEquals(4, spec1.requiredTaps)
        assertFalse(spec1.requireReasonInput)
        assertFalse(spec1.escalateToSanctuary)

        val (spec2, ts2) = ProgressiveFrictionEngine.evaluateAppAttempt("com.taobao.taobao", "淘宝", ts1, now + 60_000L, baseTapCount = 4)
        assertEquals(2, spec2.attemptNumber)
        assertEquals(8, spec2.pauseSeconds)
        assertEquals(6, spec2.requiredTaps)
        assertTrue(spec2.requireReasonInput)
        assertFalse(spec2.escalateToSanctuary)

        val (spec3, ts3) = ProgressiveFrictionEngine.evaluateAppAttempt("com.taobao.taobao", "淘宝", ts2, now + 120_000L, baseTapCount = 4)
        assertEquals(3, spec3.attemptNumber)
        assertEquals(12, spec3.pauseSeconds)
        assertEquals(9, spec3.requiredTaps)

        val (spec4, _) = ProgressiveFrictionEngine.evaluateAppAttempt("com.taobao.taobao", "淘宝", ts3, now + 180_000L, baseTapCount = 4)
        assertEquals(4, spec4.attemptNumber)
        assertTrue(spec4.escalateToSanctuary)

        val resist = ProgressiveFrictionEngine.evaluateDismissResistance("pause_trial", baseTaps = 5)
        assertEquals(4, resist.pauseSeconds)
        assertEquals(5, resist.requiredTaps)

        // Null & corrupt attempt history decoding must never throw
        assertTrue(ProgressiveFrictionEngine.decodeAttemptMap(null).isEmpty())
        assertTrue(ProgressiveFrictionEngine.decodeAttemptMap("").isEmpty())
        assertTrue(ProgressiveFrictionEngine.decodeAttemptMap("{bad-json").isEmpty())
        val round = ProgressiveFrictionEngine.decodeAttemptMap(
            ProgressiveFrictionEngine.encodeAttemptMap(mapOf("com.taobao.taobao" to ts3)),
        )
        assertEquals(3, round["com.taobao.taobao"]?.size)
    }

    @Test
    fun unifiedPopupPolicy_enforcesDesktopReclaimFrictionGateAndImmunity() {
        // U1: IME immunity (Doubao IME)
        val ime = UnifiedPopupPolicyEngine.evaluate(
            UnifiedPolicyInput(frontPackage = "com.bytedance.android.doubaoime", isImePackage = true, defensiveLockActive = true),
        )
        assertEquals(UnifiedPolicyAction.ALLOW_CONSTITUTIONAL, ime.action)

        // U4: Desktop under 2.5s allows quick transition, >=2.5s reclaims into Sanctuary
        val shortDesktop = UnifiedPopupPolicyEngine.evaluate(
            UnifiedPolicyInput(
                frontPackage = "com.bbk.launcher2",
                isHomeLauncher = true,
                desktopReclaimEnabled = true,
                desktopDwellMs = 1_200L,
                focusSliceRunning = true,
            ),
        )
        assertEquals(UnifiedPolicyAction.ALLOW_SAFE, shortDesktop.action)

        val longDesktop = UnifiedPopupPolicyEngine.evaluate(
            UnifiedPolicyInput(
                frontPackage = "com.bbk.launcher2",
                isHomeLauncher = true,
                desktopReclaimEnabled = true,
                desktopDwellMs = 2_600L,
                focusSliceRunning = true,
            ),
        )
        assertEquals(UnifiedPolicyAction.SANCTUARY_DESKTOP_RECLAIM, longDesktop.action)

        // U5: Tier 2 Utility -> Progressive Friction, escalating to Sanctuary at attempt 4+
        val util1 = UnifiedPopupPolicyEngine.evaluate(
            UnifiedPolicyInput(
                frontPackage = "com.taobao.taobao",
                isTier2Utility = true,
                defensiveLockActive = true,
                recentAppAttempts = 1,
            ),
        )
        assertEquals(UnifiedPolicyAction.PROGRESSIVE_FRICTION_GATE, util1.action)

        val util4 = UnifiedPopupPolicyEngine.evaluate(
            UnifiedPolicyInput(
                frontPackage = "com.taobao.taobao",
                isTier2Utility = true,
                defensiveLockActive = true,
                recentAppAttempts = 4,
            ),
        )
        assertEquals(UnifiedPolicyAction.SANCTUARY_BLACKLIST_PULLBACK, util4.action)

        // U5: Blacklist -> Sanctuary pullback
        val blk = UnifiedPopupPolicyEngine.evaluate(
            UnifiedPolicyInput(
                frontPackage = "com.ss.android.ugc.aweme",
                isBlacklist = true,
                defensiveLockActive = true,
            ),
        )
        assertEquals(UnifiedPolicyAction.SANCTUARY_BLACKLIST_PULLBACK, blk.action)
    }

    @Test
    fun sanctuaryWheel_supports10PlusEditableAndResultModulesWithZeroEmojis() {
        val ctx = SanctuaryWheelContext(
            focusAnchor12 = "资料分析P14前5题",
            activeTrackTitle = "行测突破",
            currentSliceTitle = "资料分析15m",
            liveConnected = true,
            escalationStage = 0,
            todayCompletedSlices = 5,
            dailyTargetSlots = 16,
            breakBankMin = 8,
            openFragmentCount = 1,
            quizQuestionTitle = "现期/基期公式",
            quizChoices = listOf("A", "B"),
            quizCorrectIndex = 0,
            quizExplain = "解析",
            recentCardCodes = emptyList(),
            seed = 99L,
            openSliceCount = 1,
            weekOneThing = "稳住资料分析正确率",
            studyMin = 45,
            aiMin = 15,
            hasPendingHarvestOrCompiled = true,
            pendingHarvestSummary = "DS已拆解2块积木",
        )
        val cards = SanctuaryWheelEngine.buildCandidateCards(ctx)
        assertTrue(cards.size >= 11)
        val codes = cards.map { it.kind }.toSet()
        assertTrue(SanctuaryCardKind.LEGO_QUEUE_EDIT in codes)
        assertTrue(SanctuaryCardKind.HORIZON_EDIT in codes)
        assertTrue(SanctuaryCardKind.VERIFY_RESULT_CHECK in codes)
        assertTrue(SanctuaryCardKind.FOUR_BUCKET_RESULT in codes)
        assertTrue(SanctuaryCardKind.DAY_JOURNAL_RESULT in codes)
        assertTrue(SanctuaryCardKind.GEMINI_HARVEST_EXEC in codes)

        val forced = SanctuaryWheelEngine.pickNextSpotlightCard(ctx.copy(forceKindCode = SanctuaryCardKind.HORIZON_EDIT.code))
        assertEquals(SanctuaryCardKind.HORIZON_EDIT, forced.kind)

        val antiRepeat = SanctuaryWheelEngine.pickNextSpotlightCard(
            ctx.copy(recentCardCodes = listOf(SanctuaryCardKind.GEMINI_HARVEST_EXEC.code, SanctuaryCardKind.LEGO_QUEUE_EDIT.code)),
        )
        assertNotEquals(SanctuaryCardKind.GEMINI_HARVEST_EXEC, antiRepeat.kind)
        assertNotEquals(SanctuaryCardKind.LEGO_QUEUE_EDIT, antiRepeat.kind)
    }

    @Test
    fun staticAudit_v18UnifiedRouterZeroStarsZeroFake24hAndPortalDock() {
        val root = resolveProjectRoot()

        val cockpitHtml = File(root, "app/src/main/assets/cockpit/index.html").readText()
        assertTrue("Bottom nav must contain 圣殿 portal tab", cockpitHtml.contains("data-tab=\"portal\""))
        assertFalse(cockpitHtml.contains("http://") || cockpitHtml.contains("https://"))

        val cockpitJs = File(root, "app/src/main/assets/cockpit/app.js").readText()
        assertFalse("Must remove fake 8..11h timeline-24 loop", cockpitJs.contains("h >= 8 && h <= 11"))
        assertTrue("Must contain stepLocalKinetics1s 1-second real tick", cockpitJs.contains("stepLocalKinetics1s"))

        val sanctuaryJs = File(root, "app/src/main/assets/sanctuary/sanctuary.js").readText()
        assertFalse("Must remove abstract orbiting star dot orbX", sanctuaryJs.contains("orbX"))
        assertTrue("Sanctuary must support 5-tap pause resistance", sanctuaryJs.contains("advancePauseFriction"))

        val mainKt = File(root, "app/src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/ui/MainActivity.kt").readText()
        assertFalse("MainActivity must not hardcode offlineSec = 0", mainKt.contains("offlineSec = 0,"))
        assertTrue("MainActivity must export real hourly24h pixels", mainKt.contains("hourly24h"))

        val routerKt = File(root, "app/src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/service/ProactivePushRouter.kt").readText()
        assertTrue("ProactivePushRouter must route into FocusSanctuaryActivity", routerKt.contains("FocusSanctuaryActivity"))

        val receiverKt = File(root, "app/src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/service/RefreezeAlarmReceiver.kt").readText()
        assertTrue("RefreezeAlarmReceiver must unify escalations into FocusSanctuaryActivity", receiverKt.contains("FocusSanctuaryActivity"))

        val guardKt = File(root, "app/src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/overlay/WindowOverlayGuard.kt").readText()
        assertTrue(guardKt.contains("showProgressiveFrictionOverlay"))
        assertTrue(guardKt.contains("CountdownRingView"))
        assertFalse(guardKt.contains("FLAG_BLUR_BEHIND"))
    }
}
