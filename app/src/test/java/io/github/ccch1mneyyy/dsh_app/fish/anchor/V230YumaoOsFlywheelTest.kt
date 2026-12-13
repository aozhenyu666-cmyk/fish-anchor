package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ActiveBackpressureEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AiDriftValveEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AvoidanceFlexAndChiefOfStaffEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BackpressureStage
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BidirectionalTimerVerdict
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ChiefOfStaffTriggerKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CognitiveWarmupEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DeepSeekCounselEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EnergyAndBreakpointEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EnergyBand
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FlexOpKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FsrsCognitiveAsset
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FsrsOutlet
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FsrsRating
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiTriggerContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiTriggerPacketEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiTriggerScenario
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GymAttemptCategory
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HorizonTrackItem
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LateralPivotTarget
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MemoryAssetKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MultiHorizonDagEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.OneBoxVerificationInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProofOfThoughtVerifierEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RealWorldTaskEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryCardKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryWheelContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryWheelEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.Stage1EntryInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.StrictEnforcementEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TaskBreakpointSnapshot
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TelemetryBlackboxEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ThinkingGymEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ThinkingTier
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedFsrsMemoryEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedPolicyAction
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedPolicyInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedPopupPolicyEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.VerifyStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V230YumaoOsFlywheelTest {

    @Test
    fun `layer1_4 energy scaling, l0 recovery, breakpoint codec and solitude drift work`() {
        val lowPlan = EnergyAndBreakpointEngine.recommendAdaptivePlan(EnergyBand.LOW_1_3, 10)
        assertEquals(10, lowPlan.recommendedSliceMin)
        assertEquals(5, lowPlan.scaledTargetSlots)
        assertEquals("L0_SCAFFOLD", lowPlan.recommendedStartTierCode)

        val highPlan = EnergyAndBreakpointEngine.recommendAdaptivePlan(EnergyBand.HIGH_7_10, 10)
        assertEquals(25, highPlan.recommendedSliceMin)
        assertEquals(10, highPlan.scaledTargetSlots)

        val now = 1_770_000_000_000L
        val bp = TaskBreakpointSnapshot("资料分析", "P14 第5题基期", "先标出基期与现期年份", now)
        val decoded = EnergyAndBreakpointEngine.decodeBreakpoint(EnergyAndBreakpointEngine.encodeBreakpoint(bp))
        assertNotNull(decoded)
        assertEquals("P14 第5题基期", decoded!!.exactLocation)
        assertTrue(decoded.toDisplayLine().contains("下一步"))

        val rec = EnergyAndBreakpointEngine.evaluateRecoveryWindow(now + 120_000L, now)
        assertTrue(rec.active)
        assertEquals(120, rec.remainingSec)

        // Solitude drift wakes after >=25m idle during daytime when not in recovery/slice/pass
        val drift = EnergyAndBreakpointEngine.evaluateSolitudeDrift(
            hourOfDay = 15,
            lastProgressWallMs = now - 26 * 60_000L,
            nowWallMs = now,
            activeSliceRunning = false,
            inBreakPass = false,
            inL0Recovery = false,
            isDriftingOnDesktopOrGrey = true,
            breakpoint = bp,
        )
        assertTrue(drift.shouldWake)
        assertTrue(drift.promptLine.contains("P14 第5题基期"))

        val suppressedInL0 = EnergyAndBreakpointEngine.evaluateSolitudeDrift(
            hourOfDay = 15,
            lastProgressWallMs = now - 40 * 60_000L,
            nowWallMs = now,
            activeSliceRunning = false,
            inBreakPass = false,
            inL0Recovery = true,
            isDriftingOnDesktopOrGrey = true,
            breakpoint = bp,
        )
        assertFalse(suppressedInL0.shouldWake)
    }

    @Test
    fun `avoidance rigid spine flex limits, 2d escalation and chief of staff triggers`() {
        val noFloor = AvoidanceFlexAndChiefOfStaffEngine.evaluateDailyFloor(gymDoneToday = 0, verifiedSlotsToday = 3)
        assertFalse(noFloor.floorKept)
        val keptFloor = AvoidanceFlexAndChiefOfStaffEngine.evaluateDailyFloor(gymDoneToday = 1, verifiedSlotsToday = 2)
        assertTrue(keptFloor.floorKept)
        assertEquals(1, keptFloor.heatmapLevel)

        val down = AvoidanceFlexAndChiefOfStaffEngine.evaluateFlexRequest(
            op = FlexOpKind.DOWNSCALE_HALF,
            currentSliceMin = 20,
            flexUsedToday = 0,
            consecutiveDaysAvoidedSameTrack = 1,
        )
        assertTrue(down.allowed)
        assertEquals(10, down.newDurationMin)
        assertEquals(1, down.remainingToday)
        assertFalse(down.escalateToChiefOfStaff)

        val pivot = AvoidanceFlexAndChiefOfStaffEngine.evaluateFlexRequest(
            op = FlexOpKind.LATERAL_PIVOT,
            currentSliceMin = 15,
            flexUsedToday = 1,
            consecutiveDaysAvoidedSameTrack = 2,
            pivotTarget = LateralPivotTarget.THINKING_GYM,
        )
        assertTrue(pivot.allowed)
        assertEquals(0, pivot.remainingToday)
        assertTrue(pivot.escalateToChiefOfStaff)

        val exhausted = AvoidanceFlexAndChiefOfStaffEngine.evaluateFlexRequest(
            op = FlexOpKind.DOWNSCALE_HALF,
            currentSliceMin = 15,
            flexUsedToday = 2,
            consecutiveDaysAvoidedSameTrack = 2,
        )
        assertFalse(exhausted.allowed)
        assertTrue(exhausted.escalateToChiefOfStaff)

        val avoidTrigger = AvoidanceFlexAndChiefOfStaffEngine.evaluateChiefOfStaffTrigger(
            hourOfDay = 14,
            openSlicesCount = 2,
            eveningSettledToday = false,
            tomorrowFirstStep = "",
            maxTrackLagPct = 5,
            repeatedAvoidedTrackTitle = "行测数量关系",
            consecutiveDaysAvoided = 2,
        )
        assertTrue(avoidTrigger.triggered)
        assertEquals(ChiefOfStaffTriggerKind.REPEATED_AVOIDANCE_2D, avoidTrigger.kind)

        val morningEmpty = AvoidanceFlexAndChiefOfStaffEngine.evaluateChiefOfStaffTrigger(
            hourOfDay = 9,
            openSlicesCount = 0,
            eveningSettledToday = false,
            tomorrowFirstStep = "",
            maxTrackLagPct = 0,
            repeatedAvoidedTrackTitle = "",
            consecutiveDaysAvoided = 0,
        )
        assertTrue(morningEmpty.triggered)
        assertEquals(ChiefOfStaffTriggerKind.MORNING_EMPTY_QUEUE, morningEmpty.kind)

        val evo = AvoidanceFlexAndChiefOfStaffEngine.buildEvolutionSnapshot(
            floorStatus = noFloor,
            streakDays = 0,
            thinkingTierCode = "L1_REFLEX",
            totalGymSessions = 4,
            independentGymPasses = 3,
            ifThenRuleCount = 5,
            fsrsMasteredCount = 2,
            dueReviewCount = 1,
            flexUsedToday = 1,
            consecutiveZeroFloorDays = 3,
        )
        assertTrue(evo.softwareCeilingAlert)
        assertEquals(75, evo.independentPassRatePct)
    }

    @Test
    fun `thinking gym seed pool covers L0-L3, enforces bidirectional timing and split referee`() {
        assertTrue(ThinkingGymEngine.SEED_DRILLS.size >= 24)
        for (tier in ThinkingTier.entries) {
            assertTrue("Missing seed drills for ${tier.code}", ThinkingGymEngine.SEED_DRILLS.any { it.tier == tier })
        }

        val l1Drill = ThinkingGymEngine.SEED_DRILLS.first { it.tier == ThinkingTier.L1_REFLEX }
        assertEquals(BidirectionalTimerVerdict.TOO_FAST_SUSPECT_SHALLOW, ThinkingGymEngine.evaluateBidirectionalTiming(ThinkingTier.L1_REFLEX, 1))
        assertEquals(BidirectionalTimerVerdict.ON_PACE, ThinkingGymEngine.evaluateBidirectionalTiming(ThinkingTier.L1_REFLEX, 15))
        assertEquals(BidirectionalTimerVerdict.TIMEOUT_SLOW_RETRIEVAL, ThinkingGymEngine.evaluateBidirectionalTiming(ThinkingTier.L1_REFLEX, 40))

        // Bluff / rush attempt rejected without leveling
        val rush = ThinkingGymEngine.evaluateDrillAttempt(
            drill = l1Drill,
            chosenStep2Index = l1Drill.step2CorrectIndex,
            whatIfAnswer = "差不多就是这样写吧",
            ifThenDraft = "",
            elapsedSec = 1,
        )
        assertEquals(GymAttemptCategory.BLUFF_OR_RUSH, rush.category)
        assertEquals(0, rush.bonusBankMin)

        // Genuine misconception -> 2-step scaffold with 0m bonus & variant required
        val mis = ThinkingGymEngine.evaluateDrillAttempt(
            drill = l1Drill,
            chosenStep2Index = (l1Drill.step2CorrectIndex + 1) % l1Drill.step2Choices.size,
            whatIfAnswer = "我认为如果把前提改反了之后结果不会发生变化而是维持原来的大小",
            ifThenDraft = "",
            elapsedSec = 18,
            recentIndependentResults = listOf(false),
        )
        assertEquals(GymAttemptCategory.GENUINE_MISCONCEPTION, mis.category)
        assertEquals(0, mis.bonusBankMin)
        assertTrue(mis.needsFreshVariant)
        assertEquals(ThinkingTier.L0_SCAFFOLD, mis.nextTier)

        // Independent pass with concrete anchor & 3-streak promotion
        val anchor = l1Drill.expectedAnchors.firstOrNull() ?: "因为"
        val pass = ThinkingGymEngine.evaluateDrillAttempt(
            drill = l1Drill,
            chosenStep2Index = l1Drill.step2CorrectIndex,
            whatIfAnswer = "如果条件切换了变量方向，因为$anchor 发生变化所以结果区间必然移动",
            ifThenDraft = "IF 遇到同类变化 -> THEN 先锁死 $anchor 边界",
            elapsedSec = 16,
            usedScaffold = false,
            recentIndependentResults = listOf(true, true),
        )
        assertEquals(GymAttemptCategory.INDEPENDENT_PASS, pass.category)
        assertTrue(pass.bonusBankMin > 0)
        assertEquals(ThinkingTier.L2_MULTIFACTOR, pass.nextTier)
    }

    @Test
    fun `two-stage proof of thought blocks 4-char screenshot loophole and never silent-passes offline`() {
        val nonce = ProofOfThoughtVerifierEngine.generateLiveHandwrittenNonce(123456L)
        assertTrue(nonce.length == 5 && nonce[2] == '-')

        val now = System.currentTimeMillis()
        val shortWithPhoto = ProofOfThoughtVerifierEngine.validateStage1Entry(
            Stage1EntryInput(
                oneBoxInput = OneBoxVerificationInput(
                    bodyText = "已完成啦",
                    hasScreenshot = true,
                    screenshotModifiedWallMs = now - 60_000L,
                ),
            ),
        )
        assertFalse(shortWithPhoto.proceedToStage2)

        val validStage1 = ProofOfThoughtVerifierEngine.validateStage1Entry(
            Stage1EntryInput(
                oneBoxInput = OneBoxVerificationInput(
                    bodyText = "做了P14前5题增长率对比错第3题基期看反",
                    hasScreenshot = true,
                    screenshotModifiedWallMs = now - 120_000L,
                ),
                expectedHandwrittenNonce = nonce,
            ),
        )
        assertTrue(validStage1.proceedToStage2)

        val offlineProbe = ProofOfThoughtVerifierEngine.buildOfflineFallbackProbe(
            topic = "增长率",
            dueFsrsAssets = emptyList(),
            localDrills = ThinkingGymEngine.SEED_DRILLS,
            seed = 7,
        )
        assertTrue(offlineProbe.isOfflineFallback)
        assertTrue(offlineProbe.question.isNotBlank())

        // Anti-rush <12s rejected
        val fastStage2 = ProofOfThoughtVerifierEngine.evaluateStage2ProbeAnswer(
            probe = offlineProbe,
            userAnswer = "因为" + offlineProbe.expectedAnchors.firstOrNull().orEmpty() + " 变大所以整体分母必须反向缩小",
            elapsedSec = 4,
        )
        assertEquals(GymAttemptCategory.BLUFF_OR_RUSH, fastStage2.category)
        assertFalse(fastStage2.passedAll)

        // Slow keyword repetition cannot establish a valid inference without a semantic judge.
        val echo = "如果发生变式条件，因为 ${offlineProbe.expectedAnchors.firstOrNull().orEmpty()} 是限制边界，所以必须重新核对前一步公式"
        val local = ProofOfThoughtVerifierEngine.evaluateStage2ProbeAnswer(offlineProbe, echo, 18)
        assertTrue(local.needsEvidence)
        assertFalse(local.passedAll)
        assertEquals(0, local.bonusBankMin)
        assertEquals(echo, local.retainedAnswer)
        assertEquals(VerifyStage.STAGE2_ADVERSARIAL_PROBE, local.nextStage)

        assertTrue(ProofOfThoughtVerifierEngine.canUseHonestStop(1))
        assertFalse(ProofOfThoughtVerifierEngine.canUseHonestStop(2))
    }

    @Test
    fun `ai drift valve overrides gemini immunity after 20m and enforces landing compression`() {
        val decision = AiDriftValveEngine.evaluate(
            aiUnverifiedStreakSec = 20 * 60,
            enabled = true,
            inBreakPass = false,
            inBedtimeOrMidday = false,
            inL0Recovery = false,
            lastResolvedWallMs = 0L,
            nowWallMs = 1_770_000_000_000L,
            extensionsUsedToday = 0,
        )
        assertTrue(decision.shouldTrigger)
        assertTrue(decision.freeExtensionAvailable)

        val policy = UnifiedPopupPolicyEngine.evaluate(
            UnifiedPolicyInput(
                frontPackage = "com.google.android.apps.bard",
                isGeminiOrHelper = true,
                aiLandingValveDue = true,
            ),
        )
        assertEquals(UnifiedPolicyAction.SANCTUARY_AI_LANDING_VALVE, policy.action)
        assertEquals(SanctuaryCardKind.AI_LANDING_VALVE.code, policy.preferredSanctuaryCardCode)

        val l0Policy = UnifiedPopupPolicyEngine.evaluate(
            UnifiedPolicyInput(
                frontPackage = "com.example.distract",
                isBlacklist = true,
                inL0RecoveryWindow = true,
                morningThinkingGateRequired = true,
            ),
        )
        assertEquals(UnifiedPolicyAction.ALLOW_SAFE, l0Policy.action)

        val badCompress = AiDriftValveEngine.validateLandingCompression("好的我懂了")
        assertFalse(badCompress.accepted)
        val goodRule = AiDriftValveEngine.validateLandingCompression("如果卡在写不动第1行，就先翻开第14页抄完第1题题目")
        assertTrue(goodRule.accepted)
        assertEquals("if_then_rule", goodRule.mode)
    }

    @Test
    fun `active backpressure 45s_90s_120s debt funnel and settings anti-tamper work`() {
        val s1 = ActiveBackpressureEngine.evaluateStall(50, 0, 4, isMandatoryContext = true)
        assertEquals(BackpressureStage.STAGE1_ZERO_TYPING_VOICE, s1.stage)
        assertTrue(s1.collapseTypingToBinaryVoice)
        assertEquals(0, s1.bankDebtDeltaMin)

        val s2 = ActiveBackpressureEngine.evaluateStall(95, 0, 4, isMandatoryContext = true)
        assertEquals(BackpressureStage.STAGE2_LIVE_ESCALATION, s2.stage)
        assertTrue(s2.showGeminiLiveRescueBtn)

        val s3 = ActiveBackpressureEngine.evaluateStall(250, 1, -9, isMandatoryContext = true)
        assertEquals(BackpressureStage.STAGE3_DEBT_BACKPRESSURE, s3.stage)
        assertEquals(-1, s3.bankDebtDeltaMin) // clamps down cleanly to -10m min debt

        val s3AtFloor = ActiveBackpressureEngine.evaluateStall(400, 2, -10, isMandatoryContext = true)
        assertEquals(0, s3AtFloor.bankDebtDeltaMin)

        assertTrue(
            ActiveBackpressureEngine.isSettingsTamperTarget(
                frontPkg = "com.android.settings",
                windowTexts = listOf("语锚", "强行停止", "卸载"),
                maintenanceWindowActive = false,
            ),
        )
        assertFalse(
            ActiveBackpressureEngine.isSettingsTamperTarget(
                frontPkg = "com.android.settings",
                windowTexts = listOf("语锚", "卸载"),
                maintenanceWindowActive = true,
            ),
        )
    }

    @Test
    fun `unified fsrs cognitive bloodstream schedules across 2h_48h_5d_14d and feeds outlets`() {
        val now = 1_770_000_000_000L
        val seed = FsrsCognitiveAsset(
            id = "a1",
            kind = MemoryAssetKind.PHOTO_MISTAKE,
            topic = "基期比重差",
            promptStem = "A=12%, B=8%",
            variantQuestion = "若 B 改为 15%，结论如何变？",
            expectedAnswer = "下降",
            ifThenRule = "IF 部分增速<整体增速 -> THEN 比重下降",
            createdAtWallMs = now,
        )
        val r1 = UnifiedFsrsMemoryEngine.scheduleNext(seed, FsrsRating.GOOD, now)
        assertEquals(48.0, r1.stabilityHours, 0.1)
        val r2 = UnifiedFsrsMemoryEngine.scheduleNext(r1, FsrsRating.GOOD, now)
        assertEquals(120.0, r2.stabilityHours, 0.1)
        val lapsed = UnifiedFsrsMemoryEngine.scheduleNext(r2, FsrsRating.AGAIN, now)
        assertEquals(2.0, lapsed.stabilityHours, 0.1)
        assertEquals(1, lapsed.lapses)

        val dueList = UnifiedFsrsMemoryEngine.pickDueAssets(
            all = listOf(lapsed.copy(nextDueWallMs = now - 1000L), r2),
            nowWallMs = now,
            outlet = FsrsOutlet.VERIFY_STAGE2_FALLBACK,
        )
        assertEquals(1, dueList.size)
        assertEquals("a1", dueList.first().id)

        val segs = CognitiveWarmupEngine.buildHeadsetAudioBriefingScript(
            studyMin = 40,
            aiMin = 15,
            greyMin = 10,
            entMin = 5,
            verifiedSlots = 2,
            targetSlots = 6,
            openRealTasks = emptyList(),
            recentMistakes = emptyList(),
            tomorrowFirst10s = "P14第1题",
            dueIfThenRules = listOf("IF 基期<现期 -> THEN 判定增长量为正", "基期比重：部分<整体则下降"),
        )
        assertTrue(segs.any { it.contains("个人思维规则抽考") && it.contains("标准条件反射动作").not() || it.contains("个人思维规则抽考") })
        assertTrue(segs.any { it.contains("今日沉淀规则提醒") && it.contains("基期比重") })
    }

    @Test
    fun `strict proofSpec, realworld closure, multi-horizon floor & deepseek parsers behave`() {
        assertFalse(StrictEnforcementEngine.validateSliceProofSpec("看书", "学习").valid)
        assertTrue(StrictEnforcementEngine.validateSliceProofSpec("拍P14前5题草稿图", "资料分析").valid)

        assertFalse(RealWorldTaskEngine.validateFirstHandClosure("听说应该没事吧").first)
        assertTrue(RealWorldTaskEngine.validateFirstHandClosure("已拨打 12333 电话确认截止 5 月 20 日").first)

        val tracks = listOf(
            HorizonTrackItem(
                id = "t1",
                title = "行测主线",
                totalTargetSlots = 100,
                completedSlots = 10,
                deadlineDate = "2026-12-31",
                active = true,
            ),
        )
        val lags = MultiHorizonDagEngine.findLaggingTracksOverThreshold(
            tracks = tracks,
            recent7dVerifiedSlots = 7,
            todayDateStr = "2026-12-11",
            thresholdPct = 20,
        )
        assertEquals(1, lags.size)
        assertTrue(lags.first().second >= 20)

        val cells = MultiHorizonDagEngine.buildGitHubContributionGrid(
            dailySlotCounts = mapOf("2026-12-11" to 3, "2026-12-10" to 0),
            todayDateStr = "2026-12-11",
            weeks = 2,
            floorKeptDays = setOf("2026-12-11", "2026-12-10"),
        )
        val dec11 = cells.first { it.dayKey == "2026-12-11" }
        val dec10 = cells.first { it.dayKey == "2026-12-10" }
        val dec09 = cells.first { it.dayKey == "2026-12-09" }
        assertTrue(dec11.level >= 2)
        assertEquals(1, dec10.level) // floor-kept day lights level-1 green
        assertEquals(0, dec09.level) // non-floor 0-slot day stays level-0

        val parsedDrillBatch = DeepSeekCounselEngine.parseThinkingDrillBatch(
            """{"drills":[{"dimension":"变量控制","domain":"行测","shortMaterial":"已知A指标比基期B高出百分之十且分母保持不变","step1FactPrompt":"找基期B","step2Choices":["B","A"],"step2CorrectIndex":0,"step3WhatIfPrompt":"若A不变B翻倍如何","expectedAnchors":["降低","一半"],"scaffoldStepAHint":"先列A/B比","scaffoldStepBChoices":["比值减半","比值翻倍"],"scaffoldStepBCorrectIndex":0,"defaultIfThenRule":"IF 分母翻倍 -> THEN 比值减半","standardBreakdown":"分母变大比值变小"}]}""",
            ThinkingTier.L1_REFLEX,
        )
        assertEquals(1, parsedDrillBatch.size)

        val parsedPhoto = DeepSeekCounselEngine.parsePhotoMistakeToFsrs(
            """{"topic":"基期计算","stem":"已知现期120增长20%求基期","options":["96","100","105","110"],"answer":"B","analysis":"120/(1+0.2)=100","variantQuestion":"若增长率改为25%基期是多少？","variantExpected":"96","ifThenRule":"IF 给现期与正增长率 -> THEN 做除法"}""",
        )
        assertNotNull(parsedPhoto)
        assertEquals("96", parsedPhoto!!.fsrsAsset.expectedAnswer)

        val packet = GeminiTriggerPacketEngine.buildPacket(
            GeminiTriggerScenario.CHIEF_OF_STAFF_REPLAN,
            GeminiTriggerContext(
                logicalDay = "2026-12-11",
                phaseLabel = "P2",
                energyLabel = "中电",
                studyMin = 30,
                aiMin = 15,
                liveMin = 10,
                greyMin = 5,
                entMin = 0,
                verifiedSlots = 2,
                targetSlots = 6,
                breakBankMin = 4,
                anchor12 = "P14第5题",
                flywheelSummary = "地板=已亮",
            ),
        )
        assertTrue(packet.contains("@BrainOS") && packet.contains("地板=已亮"))

        assertEquals("owner/repo", TelemetryBlackboxEngine.validateRepoSlug("https://github.com/owner/repo.git"))
        assertNull(TelemetryBlackboxEngine.validateRepoSlug("bad slug"))

        val wheelPick = SanctuaryWheelEngine.pickNextSpotlightCard(
            SanctuaryWheelContext(
                focusAnchor12 = "测试焦点",
                activeTrackTitle = "行测",
                currentSliceTitle = "资料",
                liveConnected = true,
                escalationStage = 0,
                todayCompletedSlices = 0,
                dailyTargetSlots = 6,
                breakBankMin = 0,
                openFragmentCount = 0,
                quizQuestionTitle = "",
                quizChoices = emptyList(),
                quizCorrectIndex = 0,
                quizExplain = "",
                recentCardCodes = emptyList(),
                seed = 1L,
                aiValveDue = true,
                aiUnverifiedStreakMin = 21,
            ),
        )
        assertEquals(SanctuaryCardKind.AI_LANDING_VALVE, wheelPick.kind)
    }
}
