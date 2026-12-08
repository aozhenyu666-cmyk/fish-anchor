package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AppTier
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ArbiterContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ArbiterDecisionKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CompanionMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayLifecycleEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayPhase
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EmergencyPolicyAndReports
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EmergencyQuotaKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FocusArbiterEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiBridgeParser
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GuidedVisionButtonState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveFrameworkState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MicroReportKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnlockTriggerKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class V120FullDayDispatcherAndGuardTest {

    @Test
    fun `dynamic IME immunity protects Doubao and arbitrary OS IMEs with zero false lock`() {
        val decDoubao = FocusArbiterEngine.arbitrate(
            ArbiterContext(
                frontPackage = "com.larus.ime.doubao",
                dynamicImePackages = setOf("com.larus.ime.doubao", "com.custom.keyboard.xyz"),
                defensiveLockActive = true,
                companionEnforced = true,
            ),
        )
        assertEquals(ArbiterDecisionKind.ALLOW, decDoubao.kind)
        assertEquals(AppTier.CONSTITUTIONAL_NEVER_BLOCK, decDoubao.tier)

        val decArbitraryDynamicIme = FocusArbiterEngine.arbitrate(
            ArbiterContext(
                frontPackage = "com.vendor.totallycustomime",
                dynamicImePackages = setOf("com.vendor.totallycustomime"),
                defensiveLockActive = true,
            ),
        )
        assertEquals(ArbiterDecisionKind.ALLOW, decArbitraryDynamicIme.kind)
        assertEquals(AppTier.CONSTITUTIONAL_NEVER_BLOCK, decArbitraryDynamicIme.tier)
    }

    @Test
    fun `unclassified third party app opens smart triage instead of blind bricking`() {
        val dec = FocusArbiterEngine.arbitrate(
            ArbiterContext(
                frontPackage = "com.example.brandnewtool",
                defensiveLockActive = true,
            ),
        )
        assertEquals(ArbiterDecisionKind.SHOW_UNCLASSIFIED_TRIAGE, dec.kind)
        assertEquals(AppTier.UNCLASSIFIED_THIRD_PARTY, dec.tier)
    }

    @Test
    fun `guided vision button node parser detects OFF badge accurately without false online`() {
        assertEquals(GuidedVisionButtonState.READY_OFF, GeminiBridgeParser.classifyGuidedVisionNodeText("随行视界 关"))
        assertEquals(GuidedVisionButtonState.READY_OFF, GeminiBridgeParser.classifyGuidedVisionNodeText("Gemini 随行视界 已关闭"))
        assertEquals(GuidedVisionButtonState.ACTIVE_ON, GeminiBridgeParser.classifyGuidedVisionNodeText("随行视界 运行中"))
        assertEquals(GuidedVisionButtonState.ABSENT, GeminiBridgeParser.classifyGuidedVisionNodeText("微信 通知"))
    }

    @Test
    fun `option A audio mutual exclusion yields for tier1 or authorized pass media only and cools down 20s`() {
        val now = 500_000L
        // 1. Authorized Tier 1 study app (Bilibili/Fenbi) playing -> MEDIA_MUTUAL_YIELD
        val studyVideoPlaying = DayLifecycleEngine.evaluateLiveFrameworkState(
            liveSignalOnline = false,
            frontPackage = "com.fenbi.android.servant",
            dayPhase = DayPhase.ACTIVE_FLOW,
            playingMediaPkg = "com.fenbi.android.servant",
            playingMediaTitle = "资料分析基期专项课",
            audioMediaActive = true,
            inPhoneCall = false,
            studyWorkPackages = setOf("com.fenbi.android.servant"),
            activePassPkg = "",
            activePassUntilMs = 0L,
            manualYieldUntilMs = 0L,
            lastMediaYieldMs = 0L,
            nowMs = now,
        )
        assertEquals(LiveFrameworkState.MEDIA_MUTUAL_YIELD, studyVideoPlaying.state)
        assertTrue(studyVideoPlaying.mediaYieldActiveNow)

        // Arbiter suppresses catch-back when mediaMutualYieldActive is true
        val arbiterDuringStudyVideo = FocusArbiterEngine.arbitrate(
            ArbiterContext(
                frontPackage = "com.bbk.launcher2",
                detectedHomePackages = setOf("com.bbk.launcher2"),
                companionEnforced = true,
                companionMode = CompanionMode.GUIDED_VISION,
                catchBack8sEnabled = true,
                lastCompanionSeenMs = now - 30_000L,
                mediaMutualYieldActive = true,
                nowMs = now,
            ),
        )
        assertEquals(ArbiterDecisionKind.ALLOW, arbiterDuringStudyVideo.kind)

        // 2. Unauthorized Tier 3 Douyin video NEVER earns mutual-exclusion yield!
        val unauthorizedDouyin = DayLifecycleEngine.evaluateLiveFrameworkState(
            liveSignalOnline = false,
            frontPackage = "com.ss.android.ugc.aweme",
            dayPhase = DayPhase.ACTIVE_FLOW,
            playingMediaPkg = "com.ss.android.ugc.aweme",
            playingMediaTitle = "搞笑短视频",
            audioMediaActive = true,
            inPhoneCall = false,
            studyWorkPackages = setOf("com.fenbi.android.servant"),
            activePassPkg = "",
            activePassUntilMs = 0L,
            manualYieldUntilMs = 0L,
            lastMediaYieldMs = 0L,
            nowMs = now,
        )
        assertEquals(LiveFrameworkState.LIVE_PULLBACK_REQUIRED, unauthorizedDouyin.state)
        assertFalse(unauthorizedDouyin.mediaYieldActiveNow)

        // 3. After stopping authorized study video, 20s YIELD_COOLDOWN before PULLBACK
        val paused10s = DayLifecycleEngine.evaluateLiveFrameworkState(
            liveSignalOnline = false,
            frontPackage = "com.bbk.launcher2",
            dayPhase = DayPhase.ACTIVE_FLOW,
            playingMediaPkg = "",
            playingMediaTitle = "",
            audioMediaActive = false,
            inPhoneCall = false,
            studyWorkPackages = setOf("com.fenbi.android.servant"),
            activePassPkg = "",
            activePassUntilMs = 0L,
            manualYieldUntilMs = 0L,
            lastMediaYieldMs = now - 10_000L,
            nowMs = now,
        )
        assertEquals(LiveFrameworkState.YIELD_COOLDOWN, paused10s.state)

        val paused25s = DayLifecycleEngine.evaluateLiveFrameworkState(
            liveSignalOnline = false,
            frontPackage = "com.bbk.launcher2",
            dayPhase = DayPhase.ACTIVE_FLOW,
            playingMediaPkg = "",
            playingMediaTitle = "",
            audioMediaActive = false,
            inPhoneCall = false,
            studyWorkPackages = setOf("com.fenbi.android.servant"),
            activePassPkg = "",
            activePassUntilMs = 0L,
            manualYieldUntilMs = 0L,
            lastMediaYieldMs = now - 25_000L,
            nowMs = now,
        )
        assertEquals(LiveFrameworkState.LIVE_PULLBACK_REQUIRED, paused25s.state)
    }

    @Test
    fun `full day 6 phase state machine logical rollover at 04_00 and bedtime lock`() {
        val tz = TimeZone.getTimeZone("Asia/Shanghai")
        val calLate = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 8, 2, 30, 0)
        }
        val calMorning = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 8, 4, 30, 0)
        }
        assertEquals("2026-12-07", DayLifecycleEngine.logicalDayKey(calLate.timeInMillis))
        assertEquals("2026-12-08", DayLifecycleEngine.logicalDayKey(calMorning.timeInMillis))

        assertEquals(DayPhase.MORNING_IGNITION, DayLifecycleEngine.resolveDayPhase(8, 0, morningIgnitedToday = false))
        assertEquals(DayPhase.ACTIVE_FLOW, DayLifecycleEngine.resolveDayPhase(9, 0, morningIgnitedToday = true))
        assertEquals(DayPhase.MIDDAY_BUFFER, DayLifecycleEngine.resolveDayPhase(12, 30, morningIgnitedToday = true))
        assertEquals(DayPhase.MIDDAY_RECALIBRATE, DayLifecycleEngine.resolveDayPhase(13, 50, morningIgnitedToday = true, middayRecalibratedToday = false))
        assertEquals(DayPhase.EVENING_WRAP_UP, DayLifecycleEngine.resolveDayPhase(21, 30, morningIgnitedToday = true, middayRecalibratedToday = true, eveningWrappedToday = false))
        assertEquals(DayPhase.BEDTIME_SHIELD, DayLifecycleEngine.resolveDayPhase(23, 30, morningIgnitedToday = true, middayRecalibratedToday = true, eveningWrappedToday = true))

        // Idle >= 35m triggers retro attribution during active flow
        assertEquals(
            UnlockTriggerKind.IDLE_RETRO_CAPTURE,
            DayLifecycleEngine.evaluateUnlockTrigger(
                hourOfDay = 10,
                minuteOfHour = 15,
                morningIgnitedToday = true,
                middayRecalibratedToday = false,
                eveningWrappedToday = false,
                screenOffDurationMin = 42,
                activeFocusRunning = false,
                activeBreakRunning = false,
                idleCooldownOk = true,
            ),
        )

        // Bedtime suppresses Live pullback while keeping Tier 3 entertainment blocked
        val bedtimeEnt = FocusArbiterEngine.arbitrate(
            ArbiterContext(
                frontPackage = "com.ss.android.ugc.aweme",
                dayPhase = DayPhase.BEDTIME_SHIELD,
                defensiveLockActive = false,
                companionEnforced = true,
                lastCompanionSeenMs = 1_000L,
                nowMs = 90_000L,
            ),
        )
        assertEquals(ArbiterDecisionKind.SHOW_HARD_BRICK_BLOCK, bedtimeEnt.kind)
    }

    @Test
    fun `gemini dispatch order enforces 45m constitutional ceiling and 12 char anchor`() {
        val raw = """
            好的，今天允许你看 B站 网课：
            【语锚调度】模式=网课互斥 | 放行=B站:120m | 焦点=资料分析基期增长率专题精讲 | 拉回=40m | 验收=复述基期公式 | 明日=早8点开粉笔做5题
        """.trimIndent()
        val parsed = GeminiBridgeParser.parseDispatchOrder(raw, 123_456L)
        assertNotNull(parsed)
        assertEquals("网课互斥", parsed!!.mode)
        assertEquals("B站", parsed.allowAppQuery)
        assertEquals(45, parsed.allowMinutes) // Capped at 45m constitutional ceiling!
        assertEquals(12, parsed.focusAnchor12.length)
        assertEquals(40, parsed.pullbackAfterMin)
        assertEquals("早8点开粉笔做5题", parsed.tomorrowFirstStep)
    }

    @Test
    fun `emergency policy receipt lock and structured micro reports enforce quality gate`() {
        // Pending receipt blocks new emergency grant
        val blockedByPending = EmergencyPolicyAndReports.checkEmergencyGrant(
            kind = EmergencyQuotaKind.URGENT_10M,
            urgentUsedToday = 0,
            outingUsedToday = 0,
            pendingReceiptLabel = "紧急10m：查妈妈社保",
            rawReason = "去楼下买水付款支付二维码",
        )
        assertFalse(blockedByPending.allowed)

        // Valid emergency grant passes when clean and reason >= 6 chars
        val granted = EmergencyPolicyAndReports.checkEmergencyGrant(
            kind = EmergencyQuotaKind.URGENT_10M,
            urgentUsedToday = 1,
            outingUsedToday = 0,
            pendingReceiptLabel = "",
            rawReason = "去医保窗口因为要补充材料确认电话",
        )
        assertTrue(granted.allowed)
        assertEquals(0, granted.remainingForKind)

        // Fluff micro-report rejected; real stop-loss report accepted + pins 12-char anchor
        val badReport = EmergencyPolicyAndReports.validateStructuredReport(
            MicroReportKind.ERRAND_STOP_LOSS,
            "买菜",
            "好的",
        )
        assertFalse(badReport.passed)

        val goodReport = EmergencyPolicyAndReports.validateStructuredReport(
            MicroReportKind.ERRAND_STOP_LOSS,
            "只查妈妈社保窗口缴费年限与电话",
            "拿到明确截图后立刻退出绝不刷首页推荐",
        )
        assertTrue(goodReport.passed)
        assertTrue(goodReport.pinnedAnchor12.length in 1..12)
        assertEquals(4, goodReport.rewardMinutes)
    }
}
