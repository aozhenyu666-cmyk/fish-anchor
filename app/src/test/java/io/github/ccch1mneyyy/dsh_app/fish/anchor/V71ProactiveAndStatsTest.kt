package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AgentProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AntiFluffValidator
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EnergyMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GovernanceRules
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.OfflineSeedBank
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveCardEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveCardKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RawUsageEvent
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RealWorldTaskRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UsageModels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.Random
import java.util.TimeZone

class V71ProactiveAndStatsTest {

    @Test
    fun `anti-fluff validator blocks clichés, spam, missing anchors, and copy-paste while accepting real thinking`() {
        assertFalse(AntiFluffValidator.validate("").passed)
        assertFalse(AntiFluffValidator.validate("粗心了").passed)
        assertFalse(AntiFluffValidator.validate("哈哈哈哈哈哈哈哈哈哈哈哈哈哈哈哈哈哈").passed)
        // Too vague even if long enough (no logical connector / numeric anchor)
        assertFalse(AntiFluffValidator.validate("今天感觉有点累但还是在桌前看着题本慢慢消化一下内容").passed)

        val validThought = "因为资料分析把基期看成现期了，所以先还原分母再对比增速，下个20分钟做P19第3篇前5题"
        val accepted = AntiFluffValidator.validate(validThought)
        assertTrue(accepted.passed)
        assertTrue(accepted.scoreHint >= 68)

        // Copy-paste of nearly identical previous response must fail
        val duplicate = AntiFluffValidator.validate(
            "因为资料分析把基期看成现期了，所以先还原分母再对比增速，下个20分钟做P19第3篇前6题",
            recentSubmissions = listOf(validThought),
        )
        assertFalse(duplicate.passed)

        assertFalse(AntiFluffValidator.liveReadinessHint("").first)
        assertFalse(AntiFluffValidator.liveReadinessHint("先看看吧").first)
        val readyHint = AntiFluffValidator.liveReadinessHint(validThought)
        assertTrue(readyHint.first)
        assertTrue(readyHint.second.contains("✓"))
    }

    @Test
    fun `usage models compute unlocks, app switches, longest continuous focus block, and 24h hourly buckets`() {
        val tz = TimeZone.getTimeZone("Asia/Shanghai")
        val dayStart = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 6, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val events = listOf(
            // Unlock #1 + #2
            RawUsageEvent("android", RawUsageEvent.TYPE_SCREEN_INTERACTIVE, dayStart + 9 * 3600_000L + 4 * 60_000L),
            RawUsageEvent("android", RawUsageEvent.TYPE_KEYGUARD_HIDDEN, dayStart + 9 * 3600_000L + 4 * 60_000L + 5000L),
            // 09:05 - 09:35 Fenbi (30m L1)
            RawUsageEvent("com.fenbi.android.servant", RawUsageEvent.TYPE_RESUMED, dayStart + 9 * 3600_000L + 5 * 60_000L),
            RawUsageEvent("com.fenbi.android.servant", RawUsageEvent.TYPE_PAUSED, dayStart + 9 * 3600_000L + 35 * 60_000L),
            // 30s gap <= 90s -> chains directly into Gemini 09:35:30 - 09:50:30 (15m L2 => 45m continuous focus!)
            RawUsageEvent("com.google.android.apps.bard", RawUsageEvent.TYPE_RESUMED, dayStart + 9 * 3600_000L + 35 * 60_000L + 30_000L),
            RawUsageEvent("com.google.android.apps.bard", RawUsageEvent.TYPE_PAUSED, dayStart + 9 * 3600_000L + 50 * 60_000L + 30_000L),
            // Afternoon cross-hour boundary WeChat session: 14:50 - 15:15 (10m in h14, 15m in h15)
            RawUsageEvent("android", RawUsageEvent.TYPE_KEYGUARD_HIDDEN, dayStart + 14 * 3600_000L + 49 * 60_000L),
            RawUsageEvent("com.tencent.mm", RawUsageEvent.TYPE_RESUMED, dayStart + 14 * 3600_000L + 50 * 60_000L),
            RawUsageEvent("com.tencent.mm", RawUsageEvent.TYPE_PAUSED, dayStart + 15 * 3600_000L + 15 * 60_000L),
        )

        val summary = UsageModels.aggregateEvents(
            day = "2026-12-06",
            dayStartWall = dayStart,
            nowWall = dayStart + 16 * 3600_000L,
            events = events,
            labelsByPkg = mapOf("com.fenbi.android.servant" to "粉笔", "com.tencent.mm" to "微信"),
            blacklistPkgs = ProtectedAppPolicy.DEFAULT_L4_BLACKLIST,
            studyToolPkgs = ProtectedAppPolicy.DEFAULT_L1_STUDY_TOOLS,
            energyMode = EnergyMode.NORMAL_SPRINT,
        )

        // Screen wake + keyguard hidden 5s apart deduplicates to 1 physical unlock; afternoon event adds #2
        assertEquals(2, summary.unlockCount)
        assertEquals(3, summary.appSwitchCount)
        assertEquals(45, summary.longestStudyBlockMin)
        assertEquals("09:05", summary.firstActiveHhmm)
        assertEquals("15:15", summary.lastActiveHhmm)
        assertEquals(45, summary.hourlyStudyMin[9])
        assertEquals(10, summary.hourlyGreyMin[14])
        assertEquals(15, summary.hourlyGreyMin[15])
        assertTrue(UsageModels.formatHourlyTimeline(summary).contains("09h"))
    }

    @Test
    fun `proactive card engine rotates across all card types, respects active hours & suppression, and safely falls back`() {
        val rules = GovernanceRules.DEFAULT_RULES.associateBy { it.key }
        val sampleQ = OfflineSeedBank.QUESTIONS.first()
        val now = 1_796_500_000_000L
        val nonUrgentReal = RealWorldTaskRow(
            id = "rt_1", title = "核对报考材料", firstStep = "打开网站查清单",
            dueWallMs = now + 72 * 3600_000L, dueLabel = "3天后", status = "open",
            deferCount = 0, category = "errand", createdAt = now, updatedAt = now,
        )
        val seenKinds = (0..5).map { seed ->
            ProactiveCardEngine.pickRandomCard(
                rollSeed = seed,
                campaignName = "2026国考+求职双线冲刺",
                task3d = "盘清资料分析+改好后端简历",
                doneUnits = 15,
                targetUnits = 40,
                unitLabel = "题",
                nearestDeadline = "周五 17:00 提交网申",
                tomorrowFirstStep = "粉笔P19前5题",
                todaySummary = null,
                dailyTargetMin = 390,
                recentMistakeTips = listOf("基期比重别忘了除1+b"),
                unresolvedFragments = listOf("核对社保卡办理窗口"),
                quizQuestion = sampleQ,
                urgentRealTask = nonUrgentReal,
                nowWallMs = now,
            ).kind
        }.toSet()
        assertEquals(ProactiveCardEngine.RANDOM_POOL.toSet(), seenKinds)

        // QUIZ_FLASH seed (= 3) safely falls back to DEBATE_CHALLENGE if no question supplied
        val fallbackCard = ProactiveCardEngine.pickRandomCard(
            rollSeed = ProactiveCardKind.QUIZ_FLASH.ordinal,
            campaignName = "test",
            task3d = "t",
            doneUnits = 0,
            targetUnits = 10,
            unitLabel = "题",
            nearestDeadline = "",
            tomorrowFirstStep = "",
            todaySummary = null,
            dailyTargetMin = 390,
            recentMistakeTips = emptyList(),
            unresolvedFragments = emptyList(),
            quizQuestion = null,
        )
        assertEquals(ProactiveCardKind.DEBATE_CHALLENGE, fallbackCard.kind)

        val tz = TimeZone.getTimeZone("Asia/Shanghai")
        val middayMs = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 6, 14, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val lateNightMs = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 6, 23, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        assertFalse(ProactiveCardEngine.shouldSuppressPopup(middayMs, 0L, 0L, true, rules))
        assertTrue(ProactiveCardEngine.shouldSuppressPopup(middayMs, middayMs + 60_000L, 0L, true, rules))
        assertTrue(ProactiveCardEngine.shouldSuppressPopup(middayMs, 0L, middayMs + 60_000L, true, rules))
        assertTrue(ProactiveCardEngine.shouldSuppressPopup(middayMs, 0L, 0L, false, rules))
        assertTrue(ProactiveCardEngine.shouldSuppressPopup(lateNightMs, 0L, 0L, true, rules))

        val nextDaytime = ProactiveCardEngine.computeNextPopupWallMs(middayMs, rules, Random(42))
        val deltaMin = (nextDaytime - middayMs) / 60_000L
        assertTrue(deltaMin in 45L..85L)

        val nearCutoffMs = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 6, 21, 45, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val rolledMorning = ProactiveCardEngine.computeNextPopupWallMs(nearCutoffMs, rules, Random(7))
        val rolledCal = Calendar.getInstance(tz).apply { timeInMillis = rolledMorning }
        assertEquals(7, rolledCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(8, rolledCal.get(Calendar.HOUR_OF_DAY))
    }

    @Test
    fun `v71 flexible rules and debate prompts validate cleanly`() {
        val okTarget = GovernanceRules.validateRuleUpdate(GovernanceRules.KEY_DAILY_STUDY_TARGET_MIN, "420")
        assertTrue(okTarget.allowed)
        assertEquals("420", okTarget.normalizedValue)

        val badTarget = GovernanceRules.validateRuleUpdate(GovernanceRules.KEY_DAILY_STUDY_TARGET_MIN, "1000")
        assertFalse(badTarget.allowed)

        val graderPrompt = AgentProtocol.buildDebateGraderPrompt(
            cardTitle = "反例攻击测试",
            cardPrompt = "改动时间范围前提",
            userAnswer = "因为题干求2024基期所以要先除以1+r",
            usageLine = "正事45m",
        )
        assertTrue(graderPrompt.contains("反谄媚认知辩论裁判"))

        val geminiDirective = AgentProtocol.buildGeminiCardDirective("反例攻击测试", "改动前提", "正事45m")
        assertTrue(geminiDirective.contains("【语锚指令】"))
    }
}
