package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AppTier
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AppTierGuardEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ArbiterContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ArbiterDecisionKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CampaignHillMeta
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ChallengeCodeStatus
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ChallengeTaintEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CompanionMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ContextRouterKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DeskAnchorConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EscalationContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EscalationStage
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FocusArbiterEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LegalNegotiationOp
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NegotiationRequest
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PlanSliceRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveEscalatorEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RelayQueueAndNegotiator
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TargetedBriefSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V130ThreeLayerAndBreakthroughsTest {

    @Test
    fun `challenge code stays clean under 20s and becomes tainted with zero reward at 20s`() {
        val now = 1_765_000_000_000L
        val issued = ChallengeTaintEngine.issueChallengeCode("sl_1", "资料分析基期", now, seed = 42)
        assertTrue(issued.code.startsWith("K-"))
        assertEquals(ChallengeCodeStatus.CLEAN, issued.status)

        // < 20s unauthorized detour stays clean
        val after12s = ChallengeTaintEngine.accumulateUnauthorizedUsage(issued, "tv.danmaku.bili", 12, isAuthorizedForSlice = false)
        assertEquals(ChallengeCodeStatus.CLEAN, after12s.status)
        assertEquals(12, after12s.unauthorizedSec)

        // Reaching >= 20s flips TAINTED
        val after22s = ChallengeTaintEngine.accumulateUnauthorizedUsage(after12s, "tv.danmaku.bili", 10, isAuthorizedForSlice = false)
        assertEquals(ChallengeCodeStatus.TAINTED, after22s.status)
        assertEquals("tv.danmaku.bili", after22s.taintOffenderPkg)

        val taintedRes = ChallengeTaintEngine.validateAndBurnCode(after22s, after22s.code, emptySet(), now + 10 * 60_000L)
        assertFalse(taintedRes.valid)
        assertFalse(taintedRes.bonusEligible)
        assertTrue(taintedRes.reason.contains("tv.danmaku.bili"))

        // Clean single-use code passes once, then replay is rejected
        val cleanRes = ChallengeTaintEngine.validateAndBurnCode(after12s, after12s.code, emptySet(), now + 10 * 60_000L)
        assertTrue(cleanRes.valid)
        assertTrue(cleanRes.bonusEligible)
        val replay = ChallengeTaintEngine.validateAndBurnCode(cleanRes.nextState, after12s.code, setOf(after12s.code), now + 11 * 60_000L)
        assertFalse(replay.valid)
    }

    @Test
    fun `anti empty ai chat red light triggers on idle Gemini chat with zero output`() {
        val red1 = ChallengeTaintEngine.auditEmptyAiChat(aiChatMin = 18, completedWorkMin = 0, continuousGeminiChatMin = 16)
        assertTrue(red1.redLight)

        val red2 = ChallengeTaintEngine.auditEmptyAiChat(aiChatMin = 40, completedWorkMin = 10, continuousGeminiChatMin = 5)
        assertTrue(red2.redLight)

        val ok = ChallengeTaintEngine.auditEmptyAiChat(aiChatMin = 12, completedWorkMin = 30, continuousGeminiChatMin = 4)
        assertFalse(ok.redLight)
    }

    @Test
    fun `paste detector blocks clipboard cheats while allowing Doubao voice dictation`() {
        val clip = "我认为要保持专注努力学习认真做完今天的资料分析练习"
        assertTrue(ChallengeTaintEngine.detectClipboardPaste("我认为要保持专注努力学习认真做完", clip))

        // Long voice dictation paragraph NOT on clipboard must pass freely
        assertFalse(
            ChallengeTaintEngine.detectClipboardPaste(
                "刚才做资料分析第十四页第三题的时候发现基期乘积公式分母写反了所以下一轮重写",
                clip,
            ),
        )
    }

    @Test
    fun `3-stage proactive escalator escalates S1 to S2 to S3 and obeys suppression`() {
        val t0 = 1_765_000_000_000L
        val suppressed = ProactiveEscalatorEngine.evaluateEscalation(
            EscalationContext(
                isStudyWindow = true,
                hasActiveFocusSlice = true,
                hasLegalYield = false,
                idleSinceWallMs = t0 - 20 * 60_000L,
                nowWallMs = t0,
            ),
        )
        assertEquals(EscalationStage.NONE, suppressed.stage)

        val s1 = ProactiveEscalatorEngine.evaluateEscalation(
            EscalationContext(
                isStudyWindow = true,
                hasActiveFocusSlice = false,
                hasLegalYield = false,
                idleSinceWallMs = t0 - 15 * 60_000L,
                nowWallMs = t0,
            ),
        )
        assertEquals(EscalationStage.STAGE_1_TAKEOVER, s1.stage)
        assertTrue(s1.shouldUseShizukuAmStart)

        val s2 = ProactiveEscalatorEngine.evaluateEscalation(
            EscalationContext(
                isStudyWindow = true,
                hasActiveFocusSlice = false,
                hasLegalYield = false,
                idleSinceWallMs = t0 - 18 * 60_000L,
                stage1FiredWallMs = t0,
                nowWallMs = t0 + 3 * 60_000L,
            ),
        )
        assertEquals(EscalationStage.STAGE_2_AUDIO_VIBRATE, s2.stage)
        assertTrue(s2.shouldVibrateAndTts)
        assertFalse(s2.shouldFreezeNonEssential)

        val s3 = ProactiveEscalatorEngine.evaluateEscalation(
            EscalationContext(
                isStudyWindow = true,
                hasActiveFocusSlice = false,
                hasLegalYield = false,
                idleSinceWallMs = t0 - 21 * 60_000L,
                stage1FiredWallMs = t0,
                nowWallMs = t0 + 6 * 60_000L,
            ),
        )
        assertEquals(EscalationStage.STAGE_3_SHIZUKU_FREEZE, s3.stage)
        assertTrue(s3.shouldFreezeNonEssential)
    }

    @Test
    fun `still working check arms 5m trigger and desk anchor verifies NFC and DK token`() {
        val now = 1_765_000_000_000L
        val state = ProactiveEscalatorEngine.armStillWorkingCheck("翻开资料分析P14做第1题", now)
        assertFalse(ProactiveEscalatorEngine.isStillWorkingCheckDue(state, now + 4 * 60_000L))
        assertTrue(ProactiveEscalatorEngine.isStillWorkingCheckDue(state, now + 5 * 60_000L))

        val cfg = DeskAnchorConfig(boundNfcUidHex = "04AABBCC112233", deskCodeToken = "DK-7H9Q")
        assertTrue(ProactiveEscalatorEngine.verifyNfcUnlock(cfg, "04aabbcc112233").unlocked)
        assertFalse(ProactiveEscalatorEngine.verifyNfcUnlock(cfg, "FF0011").unlocked)
        assertTrue(ProactiveEscalatorEngine.verifyDeskCodeAndPhoto(cfg, "dk-7h9q", hasFreshPhoto = false).unlocked)

        val amCmd = ProactiveEscalatorEngine.buildShizukuAmStartTakeoverCmd(
            "io.github.ccch1mneyyy.dsh_app.fish.anchor",
            "io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.ProactivePopupActivity",
            2,
        )
        assertTrue(amCmd.contains("am start --user 0 -n"))
        assertTrue(amCmd.contains("--ei escalation_stage 2"))
    }

    @Test
    fun `bounded plan negotiator allows 3 legal ops and blocks zero-core or entertainment overrides`() {
        val s1 = PlanSliceRow(id = "s1", day = "2026-12-08", title = "资料分析第2组", durationMin = 20, orderIndex = 0)
        val s2 = PlanSliceRow(id = "s2", day = "2026-12-08", title = "修改简历第一段", durationMin = 15, orderIndex = 1)
        val list = listOf(s1, s2)

        // Reject zero-floor downscale & entertainment hijack
        val badZero = RelayQueueAndNegotiator.negotiatePlan(
            list,
            NegotiationRequest(LegalNegotiationOp.DOWNSCALE_MICRO, "s1", downscaledMin = 0),
        )
        assertFalse(badZero.allowed)
        val badEnt = RelayQueueAndNegotiator.negotiatePlan(
            list,
            NegotiationRequest(LegalNegotiationOp.SUBSTITUTE_URGENT, "s1", urgentTitle = "看B站放松一下", urgentDeadline = "16:00", inStudyWindow = true),
        )
        assertFalse(badEnt.allowed)

        // Allow swap, 10m downscale, and genuine urgent with receipt
        val swap = RelayQueueAndNegotiator.negotiatePlan(
            list,
            NegotiationRequest(LegalNegotiationOp.SWAP_ORDER, "s1", swapWithSliceId = "s2"),
        )
        assertTrue(swap.allowed)
        assertEquals("s2", swap.updatedSlices.first().id)

        val micro = RelayQueueAndNegotiator.negotiatePlan(
            list,
            NegotiationRequest(LegalNegotiationOp.DOWNSCALE_MICRO, "s1", downscaledMin = 10),
        )
        assertTrue(micro.allowed)
        assertEquals(10, micro.updatedSlices.first { it.id == "s1" }.durationMin)

        val urgent = RelayQueueAndNegotiator.negotiatePlan(
            list,
            NegotiationRequest(LegalNegotiationOp.SUBSTITUTE_URGENT, "s1", urgentTitle = "送爷爷急诊转院办手续", urgentDeadline = "15:30"),
        )
        assertTrue(urgent.allowed)
        assertTrue(urgent.requiresPostReceipt)
    }

    @Test
    fun `plan incomplete gate, 5 targeted routers, and weak-API extractors work cleanly`() {
        assertTrue(RelayQueueAndNegotiator.isPlanIncomplete(listOf(PlanSliceRow("1", "2026-12-08", "单块"))))

        val tainted = ChallengeTaintEngine.issueChallengeCode("1", "资料分析").copy(
            status = ChallengeCodeStatus.TAINTED,
            unauthorizedSec = 35,
            taintOffenderPkg = "com.xingin.xhs",
        )
        val snap = TargetedBriefSnapshot(
            logicalDay = "2026-12-08",
            dayPhaseLabel = "上午主攻",
            energyModeLabel = "满血冲刺",
            openSlices = listOf(PlanSliceRow("1", "2026-12-08", "基期练习", 15)),
            activeChallenge = tainted,
            hillCampaigns = listOf(CampaignHillMeta("c1", "省考", 40, "P14第3题", "增长率公式")),
            unprocessedFragments = listOf("查医保缴费年限"),
            urgent72hTasks = listOf("明天14:00复诊"),
        )
        for (kind in ContextRouterKind.entries) {
            val brief = RelayQueueAndNegotiator.buildTargetedBrief(kind, snap)
            assertTrue(brief.contains("语锚 V13"))
        }
        assertTrue(RelayQueueAndNegotiator.buildTargetedBrief(ContextRouterKind.VERIFY_15M, snap).contains("TAINTED"))

        val slicesJson = """
            ```json
            [
              {"title": "资料分析P15第1-5题", "durationMin": 15, "profileCode": "drill_exam", "proofSpec": "交草稿截图"},
              {"title": "简历项目栏量化2行", "durationMin": 15, "profileCode": "writing_research", "proofSpec": "导出PDF截屏"}
            ]
            ```
        """.trimIndent()
        val parsedSlices = RelayQueueAndNegotiator.parseWeakApiSlices(slicesJson)
        assertEquals(2, parsedSlices.size)
        assertEquals(15, parsedSlices[0].durationMin)

        val tag = RelayQueueAndNegotiator.parseWeakApiInboxTag(
            """{"categoryCode":"real_life","summary":"确认医保缴费","isRisk72h":true,"firstStep":"拨打12333"}""",
        )
        assertNotNull(tag)
        assertTrue(tag!!.isRisk72h)
    }

    @Test
    fun `unified 4-channel token economy caps fragments and blocks spending inside study windows`() {
        val now = 1_765_000_000_000L
        assertFalse(RelayQueueAndNegotiator.evaluateFragmentReward("好累啊", 0, 0L, now).eligible)
        assertFalse(RelayQueueAndNegotiator.evaluateFragmentReward("哈哈哈啊啊啊啊啊啊啊", 0, 0L, now).eligible)

        val okFrag = RelayQueueAndNegotiator.evaluateFragmentReward("记住今天下午三点要核对社保缴费年限记录", 0, 0L, now)
        assertTrue(okFrag.eligible)
        assertEquals(1, okFrag.rewardMin)

        // < 2m cooldown blocked
        assertFalse(
            RelayQueueAndNegotiator.evaluateFragmentReward("另外还要准备明天的简历终稿导出PDF版本", 1, now - 30_000L, now).eligible,
        )
        // Daily 10m cap enforced
        assertFalse(
            RelayQueueAndNegotiator.evaluateFragmentReward("另外还要准备明天的简历终稿导出PDF版本", 10, now - 300_000L, now).eligible,
        )

        // Spending forbidden in study window
        assertFalse(RelayQueueAndNegotiator.evaluateTokenSpend(20, 10, inStudyWindow = true, targetPkg = "tv.danmaku.bili").allowed)
        val spendOk = RelayQueueAndNegotiator.evaluateTokenSpend(20, 10, inStudyWindow = false, targetPkg = "tv.danmaku.bili")
        assertTrue(spendOk.allowed)
        assertEquals(10, spendOk.grantedMin)
    }

    @Test
    fun `OS dynamic organ immunity never blocks Doubao IME, gallery, or system pickers`() {
        val tierIme = AppTierGuardEngine.classifyPackage("com.bytedance.android.doubaoime")
        assertEquals(AppTier.CONSTITUTIONAL_NEVER_BLOCK, tierIme)

        val dynamicOrgans = setOf("com.custom.oem.gallery", "com.android.documentsui")
        val dec = FocusArbiterEngine.arbitrate(
            ArbiterContext(
                frontPackage = "com.custom.oem.gallery",
                dynamicOrganPackages = dynamicOrgans,
                companionEnforced = true,
                companionMode = CompanionMode.SCREEN_SHARE,
                screenShareActive = false,
                lastCompanionSeenMs = 1_000L,
                nowMs = 60_000L,
                defensiveLockActive = true,
            ),
        )
        assertEquals(ArbiterDecisionKind.ALLOW, dec.kind)
        assertEquals(AppTier.CONSTITUTIONAL_NEVER_BLOCK, dec.tier)
    }

    @Test
    fun `four vault files and WIP cap at 2 serialize cleanly`() {
        val capped = RelayQueueAndNegotiator.enforceWipLimit(
            listOf(
                CampaignHillMeta("1", "一", 30, isActiveWip = true),
                CampaignHillMeta("2", "二", 65, isActiveWip = true),
                CampaignHillMeta("3", "三", 10, isActiveWip = true),
            ),
        )
        assertEquals(2, capped.count { it.isActiveWip })
        assertFalse(capped[2].isActiveWip)

        val md = RelayQueueAndNegotiator.buildLongTermCampaignsMarkdown(capped, "2026-12-08")
        assertTrue(md.contains("LongTerm_Campaigns"))
        assertTrue(md.contains("wip_limit: 2"))
    }
}
