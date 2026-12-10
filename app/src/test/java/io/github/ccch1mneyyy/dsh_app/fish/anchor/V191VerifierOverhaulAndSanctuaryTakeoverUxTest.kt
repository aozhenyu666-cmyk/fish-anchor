package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AppTier
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AppTierGuardEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ChallengeCodeStatus
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ChallengeTaintEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ForegroundGuardContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiSkillFirmware
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HardVerificationEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.InterceptAction
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LedgerCategory
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.OfflineSeedBank
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.OneBoxVerificationInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryCardKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryWheelContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryWheelEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SpacedRecallQueueEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.VerificationUpgradeEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.VerifyTaskTemplate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V191VerifierOverhaulAndSanctuaryTakeoverUxTest {

    private fun resolveProjectRoot(): File {
        var cur: File? = File(System.getProperty("user.dir") ?: ".")
        repeat(4) {
            if (cur != null && File(cur, "app/src/main").exists()) return cur!!
            cur = cur?.parentFile
        }
        return File("D:/code/fish-anchor")
    }

    @Test
    fun systemBrowsersAndOemUtilities_areNeverBlockedUnderLockdown() {
        val neverLockSamples = listOf(
            "com.vivo.browser",
            "com.android.browser",
            "com.vivo.calculator",
            "com.android.bbkcalculator",
            "com.bbk.calendar",
            "com.vivo.notes",
            "com.android.deskclock",
            "com.vivo.wallet",
            "com.vivo.ai.copilot",
        )
        for (pkg in neverLockSamples) {
            val dec = AppTierGuardEngine.evaluateForeground(
                ForegroundGuardContext(
                    frontPackage = pkg,
                    defensiveLockActive = true,
                ),
            )
            assertEquals("Package $pkg must be Tier 0 never-block", AppTier.CONSTITUTIONAL_NEVER_BLOCK, dec.tier)
            assertEquals("Package $pkg must be ALLOW", InterceptAction.ALLOW, dec.action)
        }
    }

    @Test
    fun visualProofQualityGate_rejectsDarkAndFlatWallsAndAcceptsTextGrid() {
        val w = 32
        val h = 32
        val black = IntArray(w * h) { 5 }
        val rDark = VerificationUpgradeEngine.evaluateVisualProofGrayscale(black, w, h)
        assertFalse(rDark.usable)

        val flatWall = IntArray(w * h) { 180 }
        val rFlat = VerificationUpgradeEngine.evaluateVisualProofGrayscale(flatWall, w, h)
        assertFalse(rFlat.usable)

        val notesPage = IntArray(w * h) { idx ->
            val x = idx % w
            val y = idx / w
            if (y % 4 == 1 && x % 3 != 0) 35 else 225
        }
        val rNotes = VerificationUpgradeEngine.evaluateVisualProofGrayscale(notesPage, w, h)
        assertTrue(rNotes.usable)
        assertTrue(rNotes.edgeDensityPct >= 5)
    }

    @Test
    fun hardVerifier_blocksTaintDuplicateBadVisuals_andAllowsIcebreakerAndGeminiReceipt() {
        val now = 1_800_000_000_000L
        val lastMs = now - 12 * 60_000L

        val taintedRes = HardVerificationEngine.validateOneBox(
            OneBoxVerificationInput(
                bodyText = "资料分析第14页前5题已完成并核对基期公式",
                lastVerifyWallMs = lastMs,
                nowWallMs = now,
                challengeTainted = true,
                challengeOffenderPkg = "tv.danmaku.bili",
                rollSeed = 1,
            ),
        )
        assertFalse(taintedRes.passed)
        assertTrue(taintedRes.reason.contains("污染"))

        val parrotRes = HardVerificationEngine.validateOneBox(
            OneBoxVerificationInput(
                bodyText = "资料分析第14页前5题已完成，基期增长率公式核对完毕",
                lastVerifyWallMs = lastMs,
                nowWallMs = now,
                recentBodyTexts = listOf("资料分析第14页前5题已完成，基期增长率公式核对完毕"),
                rollSeed = 1,
            ),
        )
        assertFalse(parrotRes.passed)
        assertTrue(parrotRes.reason.contains("复读") || parrotRes.reason.contains("雷同"))

        val badPicRes = HardVerificationEngine.validateOneBox(
            OneBoxVerificationInput(
                bodyText = "交一份物理书桌面照片记录一下进展",
                hasScreenshot = true,
                visualQualityPassed = false,
                visualRejectReason = "拦截纯色空白/墙壁/天花板",
                lastVerifyWallMs = lastMs,
                nowWallMs = now,
                rollSeed = 1,
            ),
        )
        assertFalse(badPicRes.passed)
        assertTrue(badPicRes.reason.contains("空白"))

        val icebreakerRes = HardVerificationEngine.validateOneBox(
            OneBoxVerificationInput(
                bodyText = "翻开",
                hasScreenshot = true,
                screenshotSha256 = "abc123",
                visualQualityPassed = true,
                firstSlotIcebreaker = true,
                lastVerifyWallMs = lastMs,
                nowWallMs = now,
                rollSeed = 1,
            ),
        )
        assertTrue(icebreakerRes.passed)

        val receiptRes = HardVerificationEngine.validateOneBox(
            OneBoxVerificationInput(
                bodyText = "ok",
                geminiReceiptVerified = true,
                lastVerifyWallMs = lastMs,
                nowWallMs = now,
                rollSeed = 0,
            ),
        )
        assertTrue(receiptRes.passed)
    }

    @Test
    fun followUpRevisionGuard_andGeminiReceiptValidator_workAccurately() {
        assertFalse(VerificationUpgradeEngine.isSubstantiveFollowUpRevision("今天看了资料分析", "今天看了资料分析"))
        assertFalse(VerificationUpgradeEngine.isSubstantiveFollowUpRevision("做了5题资料分析", "做了5题资料分析哦"))
        assertTrue(VerificationUpgradeEngine.isSubstantiveFollowUpRevision("做了5题资料分析", "做了5题资料分析，其中P14第3题把基期和限期分母弄反，正确答案12.4%"))

        val tpl1 = VerificationUpgradeEngine.inferTemplate("资料分析P14", LedgerCategory.STUDY, verifiedToday = 0)
        assertEquals(VerifyTaskTemplate.FIRST_SLOT_ICEBREAKER, tpl1)
        val tpl2 = VerificationUpgradeEngine.inferTemplate("打电话给医保局核实", LedgerCategory.REAL_LIFE, verifiedToday = 1)
        assertEquals(VerifyTaskTemplate.REAL_WORLD_RECEIPT, tpl2)

        val now = 1_800_000_000_000L
        val cleanCh = ChallengeTaintEngine.issueChallengeCode("sl1", "资料分析P14", nowWallMs = now)
        val prompt = GeminiSkillFirmware.buildStrictVerifierWithChallengePrompt(cleanCh.code, "资料分析P14", "手写草稿3道", "完成前3题")
        assertTrue(prompt.contains(cleanCh.code))
        assertTrue(prompt.contains("YUMAO_PASS"))

        val goodReply = "第2题基期分母算对了，第3题公式误差已修正。\n[YUMAO_PASS|CODE=${cleanCh.code}|SCORE=91|NEXT=资料P15后2题]"
        val okVerify = VerificationUpgradeEngine.parseAndVerifyGeminiReceipt(goodReply, cleanCh, emptySet(), now + 100_000L)
        assertTrue(okVerify.valid)
        assertEquals(91, okVerify.score)
        assertEquals("资料P15后2题", okVerify.nextAnchor12)

        val taintedCh = cleanCh.copy(unauthorizedSec = 30, taintOffenderPkg = "tv.danmaku.bili", status = ChallengeCodeStatus.TAINTED)
        val taintedVerify = VerificationUpgradeEngine.parseAndVerifyGeminiReceipt(goodReply, taintedCh, emptySet(), now + 100_000L)
        assertFalse(taintedVerify.valid)
    }

    @Test
    fun spacedRecallQueue_andSanctuaryWheelPriority_handleFakeMasteryAndRoundTrip() {
        val now = 1_800_000_000_000L
        val q = OfflineSeedBank.SeedQuestion(
            id = "sq1",
            topic = "基期增长量",
            stem = "已知现期与增长率r，求增长量简化公式？",
            options = listOf("现期/(1+r)*r", "现期/r", "现期*(1+r)", "基期/r"),
            answer = "A",
            analysis = "百化分 n=1/r 时可用 现期/(n+1)",
        )
        val list1 = SpacedRecallQueueEngine.enqueueFromSparkQuiz(emptyList(), q, "资料分析P14", nowMs = now)
        assertEquals(1, list1.size)
        assertNull(SpacedRecallQueueEngine.pickDueItem(list1, now + 30 * 60_000L))
        val due = SpacedRecallQueueEngine.pickDueItem(list1, now + 2 * 3_600_000L + 1000L)
        assertNotNull(due)

        val ctx = SanctuaryWheelContext(
            focusAnchor12 = "资料分析P14",
            activeTrackTitle = "行测突破",
            currentSliceTitle = "资料分析15m",
            liveConnected = true,
            escalationStage = 1,
            todayCompletedSlices = 2,
            dailyTargetSlots = 16,
            breakBankMin = 8,
            openFragmentCount = 0,
            quizQuestionTitle = "题干",
            quizChoices = listOf("选项A", "选项B"),
            quizCorrectIndex = 0,
            quizExplain = "解析",
            recentCardCodes = emptyList(),
            seed = 12L,
            openSliceCount = 2,
            dueSpacedRecall = due,
        )
        val picked = SanctuaryWheelEngine.pickNextSpotlightCard(ctx)
        assertEquals(SanctuaryCardKind.SPACED_RECALL_AUDIT, picked.kind)

        val (afterMiss1, u1) = SpacedRecallQueueEngine.recordAttempt(list1, due!!.id, correct = false, nowMs = now + 7_200_000L)
        assertEquals("pending", u1?.status)
        assertEquals(1, u1?.failCount)

        val (afterMiss2, u2) = SpacedRecallQueueEngine.recordAttempt(afterMiss1, due.id, correct = false, nowMs = now + 9_100_000L)
        assertEquals("fake_mastery", u2?.status)

        val decoded = SpacedRecallQueueEngine.decodeQueue(SpacedRecallQueueEngine.encodeQueue(afterMiss2))
        assertEquals(1, decoded.size)
        assertEquals("fake_mastery", decoded.first().status)
    }

    @Test
    fun staticAudit_v191AntiCheatCameraAndSanctuaryTapFixesInPlace() {
        val root = resolveProjectRoot()

        val verifyKt = File(root, "app/src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/ui/VerificationSubmitActivity.kt").readText()
        assertFalse("Must remove deepSeekFollowUpDone 2nd-click free pass", verifyKt.contains("deepSeekFollowUpDone"))
        assertTrue("VerificationSubmitActivity must include in-app camera capture", verifyKt.contains("REQ_CAPTURE_CAMERA"))
        assertTrue("VerificationSubmitActivity must verify Gemini receipts", verifyKt.contains("parseAndVerifyGeminiReceipt"))

        val sanctuaryHtml = File(root, "app/src/main/assets/sanctuary/index.html").readText()
        assertFalse("Must remove http/https CDN", sanctuaryHtml.contains("http://") || sanctuaryHtml.contains("https://"))
        assertTrue("Sanctuary wheel center must be tappable button", sanctuaryHtml.contains("id=\"wheelCenterBtn\""))
        assertTrue("Sanctuary takeover banner must have direct release button", sanctuaryHtml.contains("id=\"takeoverQuickBtn\""))
        assertTrue("Sanctuary must guard against accidental overwrite", sanctuaryHtml.contains("id=\"switchConfirmModal\""))
        assertFalse("Takeover wording must distinguish from hard verification", sanctuaryHtml.contains("主动强接管未核销"))

        val sanctuaryJs = File(root, "app/src/main/assets/sanctuary/sanctuary.js").readText()
        assertFalse("Fix 专注目运转中 typo", sanctuaryJs.contains("专注目运转中"))
        assertTrue("Sanctuary JS must render spaced recall quizzes", sanctuaryJs.contains("spaced_recall_audit"))
        assertTrue("Sanctuary JS must expose onTapWheelCenter", sanctuaryJs.contains("onTapWheelCenter"))

        val aiJs = File(root, "app/src/main/assets/aicoach/aicoach.js").readText()
        assertTrue("RikkaHub studio drawer must allow dedicated vision route", aiJs.contains("saveVisionConfig"))
    }
}
