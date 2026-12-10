package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AcousticCueKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AcousticGateInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AcousticLiveBridgeEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LegoBlockSchedulerEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveDepartmentScheduleEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.QuizDocumentParserEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryCardKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryEnforcementMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedPolicyAction
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedPolicyInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedPopupPolicyEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V200CompleteSystemOverhaulTest {

    private fun resolveProjectRoot(): File {
        var cur: File? = File(System.getProperty("user.dir") ?: ".")
        repeat(4) {
            if (cur != null && File(cur, "app/src/main").exists()) return cur
            cur = cur?.parentFile
        }
        return File("D:/code/fish-anchor")
    }

    @Test
    fun quizDocumentParser_parsesChineseMcq_qaFlashcards_json_andChunks() {
        val mcqRaw = """
            1. 下列关于资料分析基期量的公式中，正确的是？
            A. 现期量 / (1 + 增长率)
            B. 现期量 * 增长率
            C. 现期量 - 增长量 * 2
            D. 增长量 / 现期量
            答案：A
            解析：基期量 = 现期量 ÷ (1 + r)。
        """.trimIndent()
        val mcqOutcome = QuizDocumentParserEngine.parseRawText(mcqRaw, "资料分析真题")
        assertTrue(mcqOutcome.questions.isNotEmpty())
        assertEquals("A", mcqOutcome.questions.first().answer)

        val qaRaw = """
            Q: 间隔增长率公式是什么？
            A: R = r1 + r2 + r1 * r2，需要注意百分号化小数防错位。
            问：混合增长率的两个核心口诀？
            答：整体居中，偏向基期大的一方。
        """.trimIndent()
        val qaOutcome = QuizDocumentParserEngine.parseRawText(qaRaw, "行测闪卡")
        assertEquals(2, qaOutcome.questions.size)
        assertEquals("A", qaOutcome.questions[0].answer)
        assertTrue(qaOutcome.questions[0].options[0].contains("R = r1 + r2"))
        assertTrue(qaOutcome.questions[1].stem.contains("混合增长率"))

        val jsonRaw = """
            [
              {
                "topic": "言语理解",
                "stem": "下列最适合填入横线的词语是？",
                "options": ["未雨绸缪", "亡羊补牢", "掩耳盗铃", "刻舟求剑"],
                "answer": "A",
                "analysis": "提前预防对应未雨绸缪。"
              }
            ]
        """.trimIndent()
        val jsonOutcome = QuizDocumentParserEngine.parseRawText(jsonRaw, "JSON导入")
        assertEquals(1, jsonOutcome.questions.size)
        assertEquals("A", jsonOutcome.questions.first().answer)

        val longText = (1..260).joinToString("\n") { "第 $it 行：资料分析练习材料数据样本 1234.56 亿元，同比增长 12.3%。" }
        val chunks = QuizDocumentParserEngine.chunkRawTextForApiCleaning(longText, maxChars = 1200)
        assertTrue(chunks.size in 2..4)
        assertTrue(chunks.all { it.length <= 1205 })
    }

    @Test
    fun flexibleSlotVaultGate_unlocksSixVerifiedWithLowBank_whilePreservingLegacyContracts() {
        // Real bug from user screenshot 6: 6/16 verified slots + 2 passes earned + 4m bank balance MUST allow withdrawal!
        val fig6Verdict = LegoBlockSchedulerEngine.evaluateFlexibleSlotVaultGate(
            verifiedSlotsToday = 6,
            dailyTargetSlots = 16,
            slotsPerPass = 3,
            withdrawsUsedToday = 0,
            bankBalanceMin = 4,
        )
        assertTrue(fig6Verdict.canWithdraw)
        assertEquals(2, fig6Verdict.remainingPasses)

        // Preserve V150 contracts: 2/3 -> locked, 3/3 -> unlocked
        val lockedAt2 = LegoBlockSchedulerEngine.evaluateFlexibleSlotVaultGate(
            verifiedSlotsToday = 2,
            dailyTargetSlots = 16,
            slotsPerPass = 3,
            withdrawsUsedToday = 0,
            bankBalanceMin = 15,
        )
        assertFalse(lockedAt2.canWithdraw)

        val unlockedAt3 = LegoBlockSchedulerEngine.evaluateFlexibleSlotVaultGate(
            verifiedSlotsToday = 3,
            dailyTargetSlots = 16,
            slotsPerPass = 3,
            withdrawsUsedToday = 0,
            bankBalanceMin = 15,
        )
        assertTrue(unlockedAt3.canWithdraw)
    }

    @Test
    fun unifiedPopupPolicy_exemptsU2U3U4_whenAnyActiveBreakPassValid() {
        val base = UnifiedPolicyInput(
            frontPackage = "tv.danmaku.bili",
            ownUiResumed = false,
            sanctuaryResumed = false,
            anyActiveBreakPass = true,
            activePassValid = false,
            mandatoryTakeoverPending = true,
            escalationStage = 2,
            liveRequiredMissing = true,
            liveGateShouldTrigger = true,
            isHomeLauncher = true,
            desktopReclaimEnabled = true,
            desktopDwellMs = 5_000L,
            isBlacklist = true,
            defensiveLockActive = true,
            sanctuaryMode = SanctuaryEnforcementMode.TRIAL_SOFT,
        )
        val decOnBlackApp = UnifiedPopupPolicyEngine.evaluate(base)
        assertNotEquals(UnifiedPolicyAction.SANCTUARY_MANDATORY_TAKEOVER, decOnBlackApp.action)
        assertNotEquals(UnifiedPolicyAction.SANCTUARY_LIVE_PULLBACK, decOnBlackApp.action)
        assertNotEquals(UnifiedPolicyAction.SANCTUARY_DESKTOP_RECLAIM, decOnBlackApp.action)
        assertEquals(UnifiedPolicyAction.ALLOW_SAFE, decOnBlackApp.action)
    }

    @Test
    fun acousticBridge_usesCrushedWakePrefix_contextualVariants_andIndoorWifiGate() {
        val baseInput = AcousticGateInput(
            enabled = true,
            screenInteractive = true,
            keyguardLocked = false,
            liveHardwareOnline = true,
            headsetConnected = false,
            inPhoneCall = false,
            mediaVolumeZero = false,
            nowMs = 1_800_000_000_000L,
            lastGlobalSpeakMs = 0L,
            lastSameKindSpeakMs = 0L,
            kind = AcousticCueKind.SLICE_DUE_VERIFY,
            focusAnchor = "资料分析第14页",
            extraDetail = "哔哩哔哩",
            indoorOnly = true,
            wifiConnected = true,
            variantSeed = 0,
        )

        val sliceV0 = AcousticLiveBridgeEngine.evaluate(baseInput)
        val sliceV1 = AcousticLiveBridgeEngine.evaluate(baseInput.copy(variantSeed = 1))
        assertTrue(sliceV0.allowSpeak)
        assertTrue(sliceV0.spokenDirective.startsWith("滴，系统播报："))
        assertTrue(sliceV1.spokenDirective.startsWith("滴，系统播报："))
        assertNotEquals(sliceV0.spokenDirective, sliceV1.spokenDirective)

        val drift = AcousticLiveBridgeEngine.evaluate(baseInput.copy(kind = AcousticCueKind.DRIFT_ESCAPE))
        assertTrue(drift.allowSpeak)
        assertTrue(drift.spokenDirective.startsWith("滴，系统播报："))
        assertTrue(drift.spokenDirective.contains("哔哩哔哩"))

        val keepalive = AcousticLiveBridgeEngine.evaluate(baseInput.copy(kind = AcousticCueKind.LIVE_KEEPALIVE))
        assertTrue(keepalive.allowSpeak)
        assertTrue(keepalive.spokenDirective.startsWith("滴，系统同步："))

        val outdoorBlocked = AcousticLiveBridgeEngine.evaluate(baseInput.copy(indoorOnly = true, wifiConnected = false))
        assertFalse(outdoorBlocked.allowSpeak)
        assertTrue(outdoorBlocked.skipReason.contains("Wi-Fi"))
    }

    @Test
    fun proactiveDepartmentScheduler_dispatchesMorningAfternoonEvening_withSameDayDedupe() {
        val morning = ProactiveDepartmentScheduleEngine.decideDueDepartmentSlot(
            hourOfDay = 8,
            minuteOfHour = 30,
            openSlicesCount = 0,
            todayDoneSlots = 0,
            alreadyTriggeredSlots = emptySet(),
        )
        assertNotNull(morning)
        assertEquals("dept_morning_plan", morning!!.slotKey)
        assertEquals(SanctuaryCardKind.GEMINI_PLAN_COBUILD.code, morning.forceCardCode)

        val morningDeduped = ProactiveDepartmentScheduleEngine.decideDueDepartmentSlot(
            hourOfDay = 8,
            minuteOfHour = 35,
            openSlicesCount = 0,
            todayDoneSlots = 0,
            alreadyTriggeredSlots = setOf("dept_morning_plan"),
        )
        assertNull(morningDeduped)

        val afternoon = ProactiveDepartmentScheduleEngine.decideDueDepartmentSlot(
            hourOfDay = 14,
            minuteOfHour = 30,
            openSlicesCount = 2,
            todayDoneSlots = 3,
            alreadyTriggeredSlots = emptySet(),
        )
        assertNotNull(afternoon)
        assertEquals("dept_afternoon_harvest", afternoon!!.slotKey)

        val evening = ProactiveDepartmentScheduleEngine.decideDueDepartmentSlot(
            hourOfDay = 21,
            minuteOfHour = 15,
            openSlicesCount = 0,
            todayDoneSlots = 8,
            alreadyTriggeredSlots = setOf("dept_afternoon_harvest"),
        )
        assertNotNull(evening)
        assertEquals("dept_evening_audit", evening!!.slotKey)
        assertEquals(SanctuaryCardKind.DAY_JOURNAL_RESULT.code, evening.forceCardCode)
    }

    @Test
    fun v200StaticIntegrityAudits_allPass() {
        val root = resolveProjectRoot()

        val speakerKt = File(root, "app/src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/service/YumaoVoiceSpeaker.kt").readText(Charsets.UTF_8)
        assertFalse("MODE_IN_COMMUNICATION must NEVER be treated as phone-call blocker", speakerKt.contains("am.mode == AudioManager.MODE_IN_COMMUNICATION"))
        assertTrue("MODE_IN_CALL should remain blocked", speakerKt.contains("AudioManager.MODE_IN_CALL"))

        val sanctuaryKt = File(root, "app/src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/ui/FocusSanctuaryActivity.kt").readText(Charsets.UTF_8)
        assertTrue(sanctuaryKt.contains("getLaunchIntentForPackage"))
        assertTrue(sanctuaryKt.contains("MainActivity.EXTRA_OPEN_SHEET"))

        val usageKt = File(root, "app/src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/service/UsageStatsCollector.kt").readText(Charsets.UTF_8)
        assertTrue(usageKt.contains("ACTIVITY_STOPPED"))
        assertTrue(usageKt.contains("INTERVAL_DAILY"))
        assertTrue(usageKt.contains("A11yUsageStopwatch"))

        val cockpitJs = File(root, "app/src/main/assets/cockpit/app.js").readText(Charsets.UTF_8)
        assertFalse("Typo 硬件验收 must be completely removed from cockpit/app.js", cockpitJs.contains("硬件验收"))
        assertTrue(cockpitJs.contains("todayVerifiedFeed"))

        val mainKt = File(root, "app/src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/ui/MainActivity.kt").readText(Charsets.UTF_8)
        assertFalse("Typo 硬件验收 must be completely removed from MainActivity.kt", mainKt.contains("硬件验收"))
        assertTrue(mainKt.contains("const val EXTRA_OPEN_SHEET"))
        assertTrue(mainKt.contains("getLaunchIntentForPackage(cleanPkg)"))

        val appKt = File(root, "app/src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/YumaoApplication.kt").readText(Charsets.UTF_8)
        assertTrue(appKt.contains("PDFBoxResourceLoader.init"))

        val htmlPaths = listOf(
            "app/src/main/assets/cockpit/index.html",
            "app/src/main/assets/sanctuary/index.html",
            "app/src/main/assets/aicoach/index.html",
        )
        for (rel in htmlPaths) {
            val html = File(root, rel).readText(Charsets.UTF_8)
            assertFalse("No external http:// CDN in $rel", html.contains("http://"))
            assertFalse("No external https:// CDN in $rel", html.contains("https://"))
        }
    }
}
