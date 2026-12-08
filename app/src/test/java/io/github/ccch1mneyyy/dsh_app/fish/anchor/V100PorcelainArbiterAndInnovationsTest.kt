package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AppHoppingDetector
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AppTier
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ArbiterContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ArbiterDecisionKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CompanionMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FocusArbiterEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HardVerificationEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LedgerCategory
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.OneBoxVerificationInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PorcelainTokens
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PorcelainVariant
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RewardModalKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RewardWheelAndSlices
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RewardWheelContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.WorkProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V100PorcelainArbiterAndInnovationsTest {

    @Test
    fun `layer 0 essentials always allowed even under strict companion and lock`() {
        val essentials = listOf(
            "com.android.phone",
            "com.android.settings",
            "com.eg.android.AlipayGphone",
            "com.vivo.gallery",
            "com.vivo.filemanager",
            ProtectedAppPolicy.GEMINI_PACKAGE,
            ProtectedAppPolicy.OWN_PACKAGE,
        )
        essentials.forEach { pkg ->
            val dec = FocusArbiterEngine.arbitrate(
                ArbiterContext(
                    frontPackage = pkg,
                    companionEnforced = true,
                    companionMode = CompanionMode.SCREEN_SHARE,
                    defensiveLockActive = true,
                    lastCompanionSeenMs = 1_000L,
                    nowMs = 30_000L,
                ),
            )
            assertEquals("$pkg must be ALLOW", ArbiterDecisionKind.ALLOW, dec.kind)
            assertEquals(AppTier.CONSTITUTIONAL_NEVER_BLOCK, dec.tier)
        }
    }

    @Test
    fun `text home companion mode counts gemini foreground as active and catches back after 8s`() {
        val now = 100_000L
        val onGemini = FocusArbiterEngine.arbitrate(
            ArbiterContext(
                frontPackage = ProtectedAppPolicy.GEMINI_PACKAGE,
                companionMode = CompanionMode.TEXT_HOME,
                companionEnforced = true,
                lastCompanionSeenMs = now - 500L,
                nowMs = now,
            ),
        )
        assertTrue(onGemini.companionSatisfied)
        assertEquals(ArbiterDecisionKind.ALLOW, onGemini.kind)

        val away9s = FocusArbiterEngine.arbitrate(
            ArbiterContext(
                frontPackage = "com.bbk.launcher2",
                detectedHomePackages = setOf("com.bbk.launcher2"),
                companionMode = CompanionMode.TEXT_HOME,
                companionEnforced = true,
                catchBack8sEnabled = true,
                lastCompanionSeenMs = now - 9_000L,
                nowMs = now,
            ),
        )
        assertFalse(away9s.companionSatisfied)
        assertEquals(ArbiterDecisionKind.SHOW_EXIT_CATCH_BACK, away9s.kind)
        assertTrue(away9s.awayFromCompanionSec >= 8)
    }

    @Test
    fun `work profile drill exam narrows study whitelist against research drift`() {
        val fenbiAllowed = FocusArbiterEngine.arbitrate(
            ArbiterContext(
                frontPackage = "com.fenbi.android.servant",
                activeFocusSliceRunning = true,
                activeWorkProfile = WorkProfile.DRILL_EXAM,
            ),
        )
        assertEquals(ArbiterDecisionKind.ALLOW, fenbiAllowed.kind)

        // Obsidian is in GENERAL_STUDY, not in DRILL_EXAM -> must be stopped during active drill slice
        val obsidianBlocked = FocusArbiterEngine.arbitrate(
            ArbiterContext(
                frontPackage = "md.obsidian",
                activeFocusSliceRunning = true,
                activeWorkProfile = WorkProfile.DRILL_EXAM,
            ),
        )
        assertEquals(ArbiterDecisionKind.SHOW_HARD_BRICK_BLOCK, obsidianBlocked.kind)
    }

    @Test
    fun `app hopping detector catches 6 rapid switches in 3 minutes`() {
        val detector = AppHoppingDetector(windowMs = 180_000L, maxSwitches = 6)
        val ignored = setOf("com.bbk.launcher2")
        val seq = listOf("app.a", "app.b", "app.c", "app.a", "app.b")
        var t = 10_000L
        seq.forEach { pkg ->
            val (hopped, _) = detector.recordForeground(pkg, ignored, t)
            assertFalse(hopped)
            t += 15_000L
        }
        val (tripped, count) = detector.recordForeground("app.c", ignored, t)
        assertTrue(tripped)
        assertEquals(6, count)

        val dec = FocusArbiterEngine.arbitrate(
            ArbiterContext(
                frontPackage = "com.fenbi.android.servant",
                hoppingDriftDetected = tripped,
                recentHopCount = count,
            ),
        )
        assertEquals(ArbiterDecisionKind.SHOW_APP_HOPPING_SNIPER, dec.kind)
    }

    @Test
    fun `3 consecutive lock hits trigger 3m silent flip`() {
        val dec = FocusArbiterEngine.arbitrate(
            ArbiterContext(
                frontPackage = "com.ss.android.ugc.aweme",
                defensiveLockActive = true,
                silentFlip3mEnabled = true,
                consecutiveLockHits = 3,
            ),
        )
        assertEquals(ArbiterDecisionKind.SHOW_HARD_BRICK_BLOCK, dec.kind)
        assertEquals(FocusArbiterEngine.SILENT_FLIP_DURATION_SEC, dec.forceSilentFlipSec)
    }

    @Test
    fun `one box verification checks 9m wall random audit and ahash freshness`() {
        val now = 1_765_000_000_000L
        val tooSoon = HardVerificationEngine.validateOneBox(
            OneBoxVerificationInput(
                bodyText = "资料分析做了六道题理解了基期比重差",
                lastVerifyWallMs = now - 5 * 60_000L,
                nowWallMs = now,
            ),
        )
        assertFalse(tooSoon.passed)

        // 2 consecutive text-only triggers random audit if audit answer missing
        val needAudit = HardVerificationEngine.validateOneBox(
            OneBoxVerificationInput(
                bodyText = "资料分析做了十道题对完了全部解析",
                consecutiveTextOnlyCount = 2,
                rollSeed = 1,
                randomAuditAnswer = "",
                nowWallMs = now,
            ),
        )
        assertFalse(needAudit.passed)
        assertTrue(needAudit.needsRandomAudit)

        // Providing random audit answer passes
        val auditOk = HardVerificationEngine.validateOneBox(
            OneBoxVerificationInput(
                bodyText = "资料分析做了十道题对完了全部解析",
                consecutiveTextOnlyCount = 2,
                rollSeed = 1,
                randomAuditAnswer = "第18页第4题分母增长率正负号看反了",
                nowWallMs = now,
            ),
        )
        assertTrue(auditOk.passed)
        assertEquals(4, auditOk.bonusBankMin)

        // Fresh screenshot passes smoothly without audit box
        val picOk = HardVerificationEngine.validateOneBox(
            OneBoxVerificationInput(
                bodyText = "P18核对完毕",
                category = LedgerCategory.STUDY,
                hasScreenshot = true,
                screenshotSha256 = "sha_ok",
                screenshotAHash = "ff00ff00ff00ff00",
                screenshotModifiedWallMs = now - 120_000L,
                nowWallMs = now,
            ),
        )
        assertTrue(picOk.passed)
    }

    @Test
    fun `reward wheel knife slice splitter starmap layout and porcelain tokens work`() {
        val split = RewardWheelAndSlices.splitInto10mSlices("申论大作文提纲拆解", 30, "2026-12-08", WorkProfile.WRITING_RESEARCH)
        assertEquals(3, split.size)
        assertTrue(split.all { it.durationMin == 10 })

        val modal = RewardWheelAndSlices.pickNextRewardModal(
            RewardWheelContext(
                openSliceCount = 0,
                openProactiveQuestionsCount = 0,
                minutesSinceLastVerify = 2,
                minutesSinceLastGemini = 20,
                rollSeed = 7,
            ),
        )
        assertEquals(RewardModalKind.PLAN_SLICE_EDIT, modal)

        val pts = RewardWheelAndSlices.computeConstellationLayout(RewardWheelAndSlices.DEFAULT_STAR_NODES, 800f, 800f)
        assertEquals(RewardWheelAndSlices.DEFAULT_STAR_NODES.size, pts.size)
        assertEquals(400f, pts.first { it.node.ringLayer == 0 }.x, 0.1f)
        assertEquals("#D65A38", PorcelainTokens.SIGNAL_VERMILION)
        assertEquals(3, PorcelainVariant.entries.size)
    }
}
