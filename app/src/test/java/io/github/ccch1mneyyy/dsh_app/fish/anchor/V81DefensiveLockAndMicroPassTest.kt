package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DefensiveLockContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DefensiveLockPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DefensiveQuotaMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DefensiveVerificationEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TimeSlotTrack
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.VerificationPaceMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V81DefensiveLockAndMicroPassTest {

    @Test
    fun defensiveLockLocksStudyWindowsAndUnfulfilledOffHoursInBothModes() {
        val dailyPolicy = DefensiveLockPolicy(
            enabled = true,
            quotaMode = DefensiveQuotaMode.DAILY_FLAT,
            dailyTargetUnits = 2,
        )
        // Study window (CAMPAIGN_SPRINT) stays locked even if quota is met
        val studyLocked = DefensiveVerificationEngine.evaluateLockState(
            DefensiveLockContext(
                hourOfDay = 9,
                activeTrack = TimeSlotTrack.CAMPAIGN_SPRINT,
                policy = dailyPolicy,
                verifiedTotalToday = 3,
                verifiedAmToday = 3,
                verifiedPmToday = 0,
            ),
        )
        assertTrue(studyLocked.shouldKeepLocked)
        assertTrue(studyLocked.inStudyWindow)

        // Off-hour (MIDDAY_BUFFER 12:00) stays locked when verifiedTotalToday < 2
        val offHourUnmet = DefensiveVerificationEngine.evaluateLockState(
            DefensiveLockContext(
                hourOfDay = 12,
                activeTrack = TimeSlotTrack.MIDDAY_BUFFER,
                policy = dailyPolicy,
                verifiedTotalToday = 1,
                verifiedAmToday = 1,
                verifiedPmToday = 0,
            ),
        )
        assertTrue(offHourUnmet.shouldKeepLocked)
        assertFalse(offHourUnmet.quotaMet)

        // Off-hour unlocks when verifiedTotalToday >= 2
        val offHourMet = DefensiveVerificationEngine.evaluateLockState(
            DefensiveLockContext(
                hourOfDay = 12,
                activeTrack = TimeSlotTrack.MIDDAY_BUFFER,
                policy = dailyPolicy,
                verifiedTotalToday = 2,
                verifiedAmToday = 2,
                verifiedPmToday = 0,
            ),
        )
        assertFalse(offHourMet.shouldKeepLocked)
        assertTrue(offHourMet.quotaMet)

        // SPLIT_AM_PM checks AM before 14:00 and PM after 14:00 independently
        val splitPolicy = DefensiveLockPolicy(
            enabled = true,
            quotaMode = DefensiveQuotaMode.SPLIT_AM_PM,
            amTargetUnits = 3,
            pmTargetUnits = 3,
        )
        val pmUnmet = DefensiveVerificationEngine.evaluateLockState(
            DefensiveLockContext(
                hourOfDay = 18,
                activeTrack = TimeSlotTrack.EVENING_CLEANUP,
                policy = splitPolicy,
                verifiedTotalToday = 4,
                verifiedAmToday = 3,
                verifiedPmToday = 1,
            ),
        )
        assertTrue(pmUnmet.shouldKeepLocked)
        assertEquals(1, pmUnmet.currentUnits)
        assertEquals(3, pmUnmet.targetUnits)

        val pmMet = DefensiveVerificationEngine.evaluateLockState(
            DefensiveLockContext(
                hourOfDay = 18,
                activeTrack = TimeSlotTrack.EVENING_CLEANUP,
                policy = splitPolicy,
                verifiedTotalToday = 6,
                verifiedAmToday = 3,
                verifiedPmToday = 3,
            ),
        )
        assertFalse(pmMet.shouldKeepLocked)
    }

    @Test
    fun verificationPaceSupportsSmartLadderAndFixedTenMinuteModes() {
        val smart = DefensiveLockPolicy(paceMode = VerificationPaceMode.SMART_LADDER)
        assertEquals(10, DefensiveVerificationEngine.nextCheckpointIntervalMin(0, smart))
        assertEquals(10, DefensiveVerificationEngine.nextCheckpointIntervalMin(1, smart))
        assertEquals(25, DefensiveVerificationEngine.nextCheckpointIntervalMin(2, smart))

        val fixed = DefensiveLockPolicy(paceMode = VerificationPaceMode.FIXED_10M)
        assertEquals(10, DefensiveVerificationEngine.nextCheckpointIntervalMin(0, fixed))
        assertEquals(10, DefensiveVerificationEngine.nextCheckpointIntervalMin(5, fixed))
    }

    @Test
    fun evidenceValidatorAcceptsScreenshotOrTextAndBlocksDuplicateScreenshots() {
        val recent = listOf("abc123def456")

        // Valid new screenshot + short 4+ char description
        val withShot = DefensiveVerificationEngine.validateVerificationEvidence(
            noteText = "刚写完接口和单测",
            screenshotHash = "ff99887766",
            recentScreenshotHashes = recent,
        )
        assertTrue(withShot.passed)
        assertTrue(withShot.hasScreenshot)
        assertEquals(5, withShot.bonusBankMin)

        // Blocks re-submitting duplicate screenshot hash
        val dupShot = DefensiveVerificationEngine.validateVerificationEvidence(
            noteText = "再交一次图",
            screenshotHash = "abc123def456",
            recentScreenshotHashes = recent,
        )
        assertFalse(dupShot.passed)
        assertTrue(dupShot.reason.contains("重复"))

        // Accepts natural writing / communication note without screenshot (>=10 chars, non-fluff)
        val textOnly = DefensiveVerificationEngine.validateVerificationEvidence(
            noteText = "刚才和Gemini讨论了验收锁边界，确认先把闲鱼放入受控灰名单",
            screenshotHash = "",
            recentScreenshotHashes = recent,
        )
        assertTrue(textOnly.passed)
        assertFalse(textOnly.hasScreenshot)
        assertEquals(4, textOnly.bonusBankMin)

        // Rejects slogan fluff
        val fluff = DefensiveVerificationEngine.validateVerificationEvidence(
            noteText = "认真学习提高效率",
            screenshotHash = "",
            recentScreenshotHashes = recent,
        )
        assertFalse(fluff.passed)
    }

    @Test
    fun microPassAllowsThreeFreeFiveMinUtilityPassesAndBlocksFluffOrOverQuota() {
        val policy = DefensiveLockPolicy(microPassDailyQuota = 3, microPassMaxMin = 5)

        val vague = DefensiveVerificationEngine.evaluateMicroPassRequest(
            usedToday = 0,
            requestedMin = 5,
            targetPkg = "com.taobao.idlefish",
            purpose = "看看",
            policy = policy,
        )
        assertFalse(vague.allowed)

        val valid = DefensiveVerificationEngine.evaluateMicroPassRequest(
            usedToday = 1,
            requestedMin = 5,
            targetPkg = "com.taobao.idlefish",
            purpose = "查看闲鱼快递单号并回复买家",
            policy = policy,
        )
        assertTrue(valid.allowed)
        assertEquals(5, valid.grantedMin)
        assertEquals(1, valid.remainingFreePasses)

        val capped = DefensiveVerificationEngine.evaluateMicroPassRequest(
            usedToday = 0,
            requestedMin = 20,
            targetPkg = "com.taobao.idlefish",
            purpose = "核对淘宝退货物流单号",
            policy = policy,
        )
        assertTrue(capped.allowed)
        assertEquals(5, capped.grantedMin)

        val overQuota = DefensiveVerificationEngine.evaluateMicroPassRequest(
            usedToday = 3,
            requestedMin = 3,
            targetPkg = "com.taobao.idlefish",
            purpose = "再次打开闲鱼确认消息",
            policy = policy,
        )
        assertFalse(overQuota.allowed)
        assertTrue(overQuota.reason.contains("用完"))
    }

    @Test
    fun defensiveLockPolicyJsonRoundTripsAndPreservesConstitutionalProtections() {
        val original = DefensiveLockPolicy(
            enabled = true,
            quotaMode = DefensiveQuotaMode.SPLIT_AM_PM,
            paceMode = VerificationPaceMode.FIXED_10M,
            dailyTargetUnits = 4,
            amTargetUnits = 2,
            pmTargetUnits = 3,
            microPassDailyQuota = 4,
            microPassMaxMin = 5,
        )
        val decoded = DefensiveLockPolicy.decode(DefensiveLockPolicy.encode(original))
        assertEquals(original, decoded)

        assertTrue(ProtectedAppPolicy.DEFAULT_CONTROLLED_UTILITIES.contains("com.taobao.idlefish"))
        // Constitutional apps like WeChat/Gemini/Launcher still never get frozen even if added alongside utilities
        val sanitized = ProtectedAppPolicy.sanitizeFreezeTargets(
            ProtectedAppPolicy.DEFAULT_CONTROLLED_UTILITIES + listOf("com.tencent.mm", ProtectedAppPolicy.GEMINI_PACKAGE, "com.bbk.launcher2"),
            extraSafePkgs = emptyList(),
        )
        assertTrue(sanitized.contains("com.taobao.idlefish"))
        assertFalse(sanitized.contains("com.tencent.mm"))
        assertFalse(sanitized.contains(ProtectedAppPolicy.GEMINI_PACKAGE))
        assertFalse(sanitized.contains("com.bbk.launcher2"))
    }
}
