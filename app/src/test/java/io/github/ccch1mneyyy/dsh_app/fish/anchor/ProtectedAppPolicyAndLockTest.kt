package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayModeTruthEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HardVerificationEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PhysicalProofInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RuntimePolicyConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ThreeTierDecisionKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ThreeTierLockEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ThreeTierLockInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtectedAppPolicyAndLockTest {
    @Test
    fun sanitizeTier3OnlyStripsStudyAndUtilityAndIme() {
        val targets = ProtectedAppPolicy.sanitizeTier3OnlyFreezeTargets(
            blacklistPackages = listOf(
                "com.ss.android.ugc.aweme",
                "com.fenbi.android.servant",
                "com.taobao.taobao",
                "com.bytedance.android.doubaoime",
                "com.vivo.camera",
                ProtectedAppPolicy.OWN_PACKAGE,
            ),
            lifeUtilityPackages = listOf("com.taobao.taobao"),
            studyWorkPackages = listOf("com.fenbi.android.servant"),
            extraSafePackages = emptyList(),
            ownPackage = ProtectedAppPolicy.OWN_PACKAGE,
        )
        assertEquals(listOf("com.ss.android.ugc.aweme"), targets)
    }

    @Test
    fun tenMinuteHopBypassTriggersHardBlock() {
        val policy = RuntimePolicyConfig()
        val dayMode = DayModeTruthEngine.resolve(policy, 1_734_662_400_000L)
        val decision = ThreeTierLockEngine.evaluate(
            ThreeTierLockInput(
                frontPackage = "com.ss.android.ugc.aweme",
                isEntertainmentBlacklist = true,
                dayMode = dayMode,
                policy = policy,
                rolling10mEntHopSec = 120,
                nowMs = 1_734_662_400_000L,
            ),
        )
        assertEquals(ThreeTierDecisionKind.HARD_BLOCK_HOP_BYPASS, decision.kind)
        assertTrue(decision.shouldKickHome)
    }

    @Test
    fun physicalProofRejectsStaleAndDuplicateScreenshots() {
        val now = 1_734_662_400_000L
        val stale = HardVerificationEngine.validatePhysicalProof(
            PhysicalProofInput(
                hasScreenshot = true,
                screenshotSha256 = "abc",
                screenshotAHash = "0000000000000000",
                screenshotModifiedWallMs = now - 25 * 60_000L,
                nowWallMs = now,
            ),
        )
        assertFalse(stale.passed)

        val dup = HardVerificationEngine.validatePhysicalProof(
            PhysicalProofInput(
                hasScreenshot = true,
                screenshotSha256 = "abc",
                screenshotAHash = "ffffffffffffffff",
                screenshotModifiedWallMs = now - 5 * 60_000L,
                recentSha256s = listOf("abc"),
                nowWallMs = now,
            ),
        )
        assertFalse(dup.passed)
    }

    @Test
    fun cameraAndQrPackagesAlwaysImmune() {
        assertTrue(ProtectedAppPolicy.isCameraQrOrPermissionPackage("com.vivo.camera"))
        assertTrue(ProtectedAppPolicy.isCameraQrOrPermissionPackage("com.iqoo.scanner"))
        assertTrue(ProtectedAppPolicy.isConstitutionalProtected("com.bytedance.android.doubaoime"))
        assertTrue(ProtectedAppPolicy.isConstitutionalProtected("com.google.android.apps.bard"))
        assertFalse(ProtectedAppPolicy.isCameraQrOrPermissionPackage("com.ss.android.ugc.aweme"))
    }

    @Test
    fun busyVsIdleRedemptionQuoteAndCooldown() {
        val policy = RuntimePolicyConfig()
        val busyMode = DayModeTruthEngine.resolve(policy, 1_734_660_000_000L).copy(isWeekend = false, isBusyWindow = true, windowLabel = "上午忙时")
        val idleMode = busyMode.copy(isBusyWindow = false, windowLabel = "日间闲时")

        val busyQuote = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RewardRedemptionEngine.quote(
            requestedPassMin = 5,
            currentBankMin = 12,
            dayMode = busyMode,
            policy = policy,
            entTotalTodaySec = 0,
            globalRedeemCooldownUntilMs = 0L,
            nowMs = 1_734_660_000_000L,
        )
        assertTrue(busyQuote.allowed)
        assertEquals(10, busyQuote.bankCostMin)

        val idleQuote = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RewardRedemptionEngine.quote(
            requestedPassMin = 5,
            currentBankMin = 12,
            dayMode = idleMode,
            policy = policy,
            entTotalTodaySec = 0,
            globalRedeemCooldownUntilMs = 0L,
            nowMs = 1_734_660_000_000L,
        )
        assertTrue(idleQuote.allowed)
        assertEquals(5, idleQuote.bankCostMin)

        val blockedCooldown = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RewardRedemptionEngine.quote(
            requestedPassMin = 5,
            currentBankMin = 30,
            dayMode = idleMode,
            policy = policy,
            entTotalTodaySec = 0,
            globalRedeemCooldownUntilMs = 1_734_660_600_000L,
            nowMs = 1_734_660_000_000L,
        )
        assertFalse(blockedCooldown.allowed)
    }

    @Test
    fun aHash64IdenticalAndDistinctDistance() {
        val dark = IntArray(64) { if (it < 32) 10 else 200 }
        val same = HardVerificationEngine.computeAHash64(dark)
        assertEquals(0, HardVerificationEngine.aHashHammingDistance(same, same))

        val inverted = IntArray(64) { if (it < 32) 200 else 10 }
        val other = HardVerificationEngine.computeAHash64(inverted)
        val dist = HardVerificationEngine.aHashHammingDistance(same, other)!!
        assertTrue("Expected distinct aHash distance >= 5, got $dist", dist >= 5)
    }
}
