package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ArbiterContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ArbiterDecisionKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CompanionMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DailyUsageSummary
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FeaturePushStage
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FocusArbiterEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveCardKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RewardModalKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RewardWheelAndSlices
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V110FullArchitectureAndClosureTest {

    @Test
    fun `tier 3 freeze sanitizer never includes tier 1 or tier 2 life utilities`() {
        val targets = FocusArbiterEngine.sanitizeTier3OnlyFreezeTargets(
            blacklistPackages = listOf(
                "com.ss.android.ugc.aweme",
                "com.taobao.idlefish",
                "com.fenbi.android.servant",
            ),
            lifeUtilityPackages = listOf("com.taobao.idlefish", "com.sankuai.meituan"),
            studyWorkPackages = listOf("com.fenbi.android.servant"),
            extraSafePackages = listOf("com.tencent.mm"),
            ownPackage = "io.github.ccch1mneyyy.dsh_app.fish.anchor",
        )
        assertTrue(targets.contains("com.ss.android.ugc.aweme"))
        assertFalse(targets.contains("com.taobao.idlefish"))
        assertFalse(targets.contains("com.sankuai.meituan"))
        assertFalse(targets.contains("com.fenbi.android.servant"))
    }

    @Test
    fun `screen share mode requires real screen share and guided vision accepts overlay`() {
        val now = 200_000L
        val voiceOnlyOutside = FocusArbiterEngine.arbitrate(
            ArbiterContext(
                frontPackage = "com.bbk.launcher2",
                detectedHomePackages = setOf("com.bbk.launcher2"),
                companionMode = CompanionMode.SCREEN_SHARE,
                companionEnforced = true,
                catchBack8sEnabled = true,
                micOrVoiceLiveActive = true,
                screenShareActive = false,
                lastCompanionSeenMs = now - 10_000L,
                nowMs = now,
            ),
        )
        assertFalse(voiceOnlyOutside.companionSatisfied)
        assertEquals(ArbiterDecisionKind.SHOW_EXIT_CATCH_BACK, voiceOnlyOutside.kind)

        val guidedVisionOverlayOk = FocusArbiterEngine.arbitrate(
            ArbiterContext(
                frontPackage = "com.bbk.launcher2",
                detectedHomePackages = setOf("com.bbk.launcher2"),
                companionMode = CompanionMode.GUIDED_VISION,
                companionEnforced = true,
                guidedVisionOverlayActive = true,
                lastCompanionSeenMs = now - 12_000L,
                nowMs = now,
            ),
        )
        assertTrue(guidedVisionOverlayOk.companionSatisfied)
        assertEquals(ArbiterDecisionKind.ALLOW, guidedVisionOverlayOk.kind)
    }

    @Test
    fun `persisted silent flip countdown returns remaining seconds and clears on expiry`() {
        val now = 1_000_000L
        val activeRem = FocusArbiterEngine.computeRemainingSilentFlipSec(
            silentFlip3mEnabled = true,
            consecutiveLockHits = 3,
            silentFlipUntilMs = now + 74_500L,
            nowMs = now,
        )
        assertEquals(75, activeRem)

        val freshTrigger = FocusArbiterEngine.computeRemainingSilentFlipSec(
            silentFlip3mEnabled = true,
            consecutiveLockHits = 3,
            silentFlipUntilMs = 0L,
            nowMs = now,
        )
        assertEquals(FocusArbiterEngine.SILENT_FLIP_DURATION_SEC, freshTrigger)

        val expired = FocusArbiterEngine.computeRemainingSilentFlipSec(
            silentFlip3mEnabled = true,
            consecutiveLockHits = 0,
            silentFlipUntilMs = now - 5_000L,
            nowMs = now,
        )
        assertEquals(0, expired)
    }

    @Test
    fun `period chart aggregator sums month and isolates specific selected day`() {
        val d1 = DailyUsageSummary(
            day = "2026-12-07",
            studyMin = 40,
            aiMin = 15,
            rawGreyZoneMin = 5,
            exemptedWorkdayGreyMin = 0,
            entertainmentMin = 10,
            blacklistAttempts = 1,
            topApps = emptyList(),
            hourlyStudyMin = List(24) { if (it == 9) 25 else 0 },
            hourlyGreyMin = List(24) { 0 },
        )
        val d2 = DailyUsageSummary(
            day = "2026-12-08",
            studyMin = 55,
            aiMin = 20,
            rawGreyZoneMin = 8,
            exemptedWorkdayGreyMin = 0,
            entertainmentMin = 5,
            blacklistAttempts = 0,
            topApps = emptyList(),
            hourlyStudyMin = List(24) { if (it == 9) 15 else if (it == 14) 20 else 0 },
            hourlyGreyMin = List(24) { if (it == 12) 8 else 0 },
        )
        val dayOnly = RewardWheelAndSlices.aggregatePeriodStats("2026-12-07", listOf(d1, d2), "2026-12-08", 24)
        assertEquals(40, dayOnly.studyMin)
        assertEquals(10, dayOnly.entMin)
        assertEquals(0, dayOnly.liveMin)
        assertEquals(25, dayOnly.hourlyStudyMin[9])

        val monthAll = RewardWheelAndSlices.aggregatePeriodStats("2026-12", listOf(d1, d2), "2026-12-08", 24)
        assertEquals(95, monthAll.studyMin)
        assertEquals(15, monthAll.entMin)
        assertEquals(24, monthAll.liveMin)
        assertEquals(40, monthAll.hourlyStudyMin[9])
        assertEquals(20, monthAll.hourlyStudyMin[14])
        assertEquals(8, monthAll.hourlyGreyMin[12])
    }

    @Test
    fun `contextual reward modal mapping preserves smart push intent`() {
        assertEquals(
            RewardModalKind.PLAN_SLICE_EDIT,
            FocusArbiterEngine.resolveContextualRewardKind(
                stageCode = FeaturePushStage.FOCUS_LAUNCHPAD.code,
                cognitiveKindName = null,
                triggerReason = "开局专注",
                hasCustomPayload = false,
            ),
        )
        assertEquals(
            RewardModalKind.FORCE_GEMINI_HANDOFF,
            FocusArbiterEngine.resolveContextualRewardKind(
                stageCode = FeaturePushStage.GEMINI_VOICE_STAGE.code,
                cognitiveKindName = null,
                triggerReason = "语音陪伴",
                hasCustomPayload = false,
            ),
        )
        assertEquals(
            RewardModalKind.INFO_RADAR_CAPTURE,
            FocusArbiterEngine.resolveContextualRewardKind(
                stageCode = null,
                cognitiveKindName = ProactiveCardKind.RADAR_CHECK.name,
                triggerReason = "盲区排雷",
                hasCustomPayload = true,
            ),
        )
    }
}
