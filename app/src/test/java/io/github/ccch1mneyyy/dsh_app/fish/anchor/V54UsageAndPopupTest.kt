package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorRuntimeState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorStateMachine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AppUsageEntry
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DailyUsageSnapshot
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FragmentItem
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.JudgePromptBuilder
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PackageFreezePolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PlanQueueState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PopupCardType
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PracticeState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PracticeStrengthPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PracticeTrack
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactivePopupDeck
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RawUsageEvent
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UsageHistoryState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UsageSessionAggregator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V54UsageAndPopupTest {
    private val cfg = AnchorConfig()
    private val baseDayStart = 1_700_000_000_000L

    @Test
    fun `usage session aggregator computes 3 color buckets and filters noise or glitch spans`() {
        val events = listOf(
            // Obsidian (L2): 20m session ended by screen off
            RawUsageEvent("md.obsidian", RawUsageEvent.TYPE_RESUMED, baseDayStart + 1_000L),
            RawUsageEvent("md.obsidian", RawUsageEvent.TYPE_SCREEN_NON_INTERACTIVE, baseDayStart + 1_000L + 20 * 60_000L),
            // Launcher (ignored)
            RawUsageEvent("com.vivo.launcher", RawUsageEvent.TYPE_RESUMED, baseDayStart + 25 * 60_000L),
            // Bilibili (L3 gray): 15m interrupted by Douyin (L1)
            RawUsageEvent("tv.danmaku.bili", RawUsageEvent.TYPE_RESUMED, baseDayStart + 30 * 60_000L),
            RawUsageEvent("com.ss.android.ugc.aweme", RawUsageEvent.TYPE_RESUMED, baseDayStart + 45 * 60_000L),
            RawUsageEvent("com.ss.android.ugc.aweme", RawUsageEvent.TYPE_PAUSED, baseDayStart + 55 * 60_000L),
            // Unlisted Alipay (OTHER): 5m
            RawUsageEvent("com.eg.android.AlipayGphone", RawUsageEvent.TYPE_RESUMED, baseDayStart + 60 * 60_000L),
            RawUsageEvent("com.eg.android.AlipayGphone", RawUsageEvent.TYPE_PAUSED, baseDayStart + 65 * 60_000L),
        )
        val snap = UsageSessionAggregator.aggregateEvents(
            day = "2026-12-05",
            events = events,
            labelsByPkg = mapOf(
                "md.obsidian" to "Obsidian",
                "tv.danmaku.bili" to "哔哩哔哩",
                "com.ss.android.ugc.aweme" to "抖音",
                "com.eg.android.AlipayGphone" to "支付宝",
            ),
            config = cfg,
            dayStartWall = baseDayStart,
            nowWall = baseDayStart + 70 * 60_000L,
        )
        assertEquals(20, snap.studyMin)
        assertEquals(15, snap.grayMin)
        assertEquals(10, snap.entertainmentMin)
        assertEquals(5, snap.otherMin)
        assertEquals(50, snap.totalScreenMin)

        val hist = UsageHistoryState().recordSnapshot(snap).recordAttribution("2026-12-05", "正常放风")
        assertEquals(15, hist.minutesForPkg("2026-12-05", "tv.danmaku.bili"))
        assertTrue(hist.toBriefSummary("2026-12-05").contains("🟢学习工具 20m"))
        assertTrue(hist.toObsidianSection("2026-12-05").contains("正常放风"))
    }

    @Test
    fun `practice strength smooths gently and credits progress`() {
        val afterDay1 = PracticeStrengthPolicy.nextStrength(prevScore = 0, daysGap = 0, progressedToday = true)
        assertEquals(12, afterDay1)
        val afterMiss1 = PracticeStrengthPolicy.nextStrength(prevScore = 50, daysGap = 1, progressedToday = false)
        assertEquals(44, afterMiss1)

        val state = PracticeState(
            listOf(PracticeTrack("p1", "公考", "资料分析提速", "复盘10题", PracticeTrack.STATUS_ACTIVE, updatedAtWall = 1_000L)),
        ).recordProgress("", addedMin = 35, todayKey = "2026-12-05", nowWall = 2_000L)
        assertEquals(35, state.tracks.first().totalInvestedMin)
        assertTrue(state.tracks.first().strengthScore > 0)
    }

    @Test
    fun `proactive popup deck prioritizes usage audit, stale practice, and randomized micro cards`() {
        val highUsage = DailyUsageSnapshot(
            day = "2026-12-05",
            collectedAtWall = 10_000L,
            studyMin = 25,
            grayMin = 40,
            entertainmentMin = 25,
            totalScreenMin = 90,
            topApps = listOf(AppUsageEntry("tv.danmaku.bili", "B站", 40, "L3")),
        )
        val practiceActive = PracticeState(
            listOf(PracticeTrack("p1", "主线", "刷题", "做20题", PracticeTrack.STATUS_ACTIVE, updatedAtWall = 1_000_000L)),
        )
        // High L1+L3 >= 60m -> USAGE_AUDIT priority
        val auditDec = ProactivePopupDeck.choosePopupCard(
            planQueue = PlanQueueState(),
            practiceState = practiceActive,
            usageToday = highUsage,
            openFragments = emptyList(),
            dayKey = "2026-12-05",
            minuteOfDay = 15 * 60,
            nowWall = 1_100_000L,
            roll = 70,
            lastUsageAuditDay = "",
            lastPracticePromptDay = "2026-12-05",
        )
        assertEquals(PopupCardType.USAGE_AUDIT, auditDec.type)

        // Empty Practice -> LONG_TERM_PRACTICE priority
        val pracDec = ProactivePopupDeck.choosePopupCard(
            planQueue = PlanQueueState(),
            practiceState = PracticeState(),
            usageToday = null,
            openFragments = emptyList(),
            dayKey = "2026-12-05",
            minuteOfDay = 10 * 60,
            nowWall = 1_100_000L,
            roll = 80,
            lastUsageAuditDay = "2026-12-05",
            lastPracticePromptDay = "",
        )
        assertEquals(PopupCardType.LONG_TERM_PRACTICE, pracDec.type)

        // Random roll 45 with >= 3 inbox items -> INBOX_TRIAGE
        val frags = listOf(
            FragmentItem("1", "查社保"),
            FragmentItem("2", "买打印纸"),
            FragmentItem("3", "整理错题"),
        )
        val triageDec = ProactivePopupDeck.choosePopupCard(
            planQueue = PlanQueueState(),
            practiceState = practiceActive,
            usageToday = highUsage,
            openFragments = frags,
            dayKey = "2026-12-05",
            minuteOfDay = 15 * 60,
            nowWall = 1_100_000L,
            roll = 45,
            lastUsageAuditDay = "2026-12-05",
            lastPracticePromptDay = "2026-12-05",
            lastDeptPromptDay = "2026-12-05",
        )
        assertEquals(PopupCardType.INBOX_TRIAGE, triageDec.type)
    }

    @Test
    fun `universal permit approves non L1 utility apps with real usage prompt while blocking L1`() {
        // Alipay (not in L3 grayZonePackages and not in L1) MUST be permit-eligible
        assertTrue(PackageFreezePolicy.isPermitEligible("com.eg.android.AlipayGphone", cfg))
        assertTrue(AnchorStateMachine.canGrantPermit(AnchorRuntimeState(), "com.eg.android.AlipayGphone", "2026-12-05", 10_000L, cfg).first)

        // L1 Douyin MUST remain permanently forbidden
        assertFalse(PackageFreezePolicy.isPermitEligible("com.ss.android.ugc.aweme", cfg))
        assertFalse(AnchorStateMachine.canGrantPermit(AnchorRuntimeState(), "com.ss.android.ugc.aweme", "2026-12-05", 10_000L, cfg).first)

        val prompt = JudgePromptBuilder.buildPermitUserPrompt(
            appLabel = "支付宝",
            pkg = "com.eg.android.AlipayGphone",
            requestedMin = 10,
            purpose = "缴纳本月水电燃气费账单并截图",
            currentBlockTitle = "日常待办",
            todayPkgUsedMin = 4,
            todayGrayAndEntMin = 25,
        )
        assertTrue(prompt.contains("目标应用今日已用 4m"))
        assertTrue(prompt.contains("今日灰区+娱乐累计 25m"))
    }
}
