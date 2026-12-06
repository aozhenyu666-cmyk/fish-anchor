package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AgentProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AgentToolType
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BreakBankPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveCardEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveCardKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RawUsageEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V73BreakBankAndSessionTest {

    @Test
    fun `break bank accumulates up to cap and deducts safely without underflow`() {
        var bal = 0
        bal = BreakBankPolicy.earnMinutes(bal, BreakBankPolicy.REWARD_MICRO_15_20_MIN)
        assertEquals(5, bal)
        bal = BreakBankPolicy.earnMinutes(bal, BreakBankPolicy.REWARD_SESSION_45_MIN)
        assertEquals(20, bal)
        bal = BreakBankPolicy.earnMinutes(bal, 500)
        assertEquals(BreakBankPolicy.MAX_BANK_CAP_MIN, bal)

        assertEquals(0, BreakBankPolicy.deductMinutes(3, 10))
    }

    @Test
    fun `single-app break withdrawal validates concrete purpose and balance limits`() {
        assertFalse(BreakBankPolicy.validateEntertainmentDeclaration("", "看1集历史纪录片").allowed)
        assertFalse(BreakBankPolicy.validateEntertainmentDeclaration("com.ss.android.ugc.aweme", "随便刷刷").allowed)
        assertFalse(BreakBankPolicy.validateEntertainmentDeclaration("tv.danmaku.bili", "看视频").allowed)
        assertTrue(BreakBankPolicy.validateEntertainmentDeclaration("tv.danmaku.bili", "看1集历史纪录片").allowed)

        // Insufficient balance (< 5m) -> blocked
        val lowCheck = BreakBankPolicy.evaluateWithdrawal(
            currentBalance = 3,
            requestedMin = 10,
            maxSingleBreakMin = 20,
            targetPkg = "tv.danmaku.bili",
            rawPurpose = "看1集历史纪录片",
        )
        assertFalse(lowCheck.allowed)

        // Valid 15m balance with 20m request -> granted clamped to 15m, 0m left
        val okCheck = BreakBankPolicy.evaluateWithdrawal(
            currentBalance = 15,
            requestedMin = 20,
            maxSingleBreakMin = 20,
            targetPkg = "tv.danmaku.bili",
            rawPurpose = "看1集历史纪录片",
        )
        assertTrue(okCheck.allowed)
        assertEquals(15, okCheck.grantedMin)
        assertEquals(0, okCheck.remainingBankMin)
    }

    @Test
    fun `anti-hopping auditor allows declared single app and penalizes multi-app hopping`() {
        val t0 = 1_796_600_000_000L
        val blacklist = ProtectedAppPolicy.DEFAULT_L4_BLACKLIST

        // Staying inside declared Bilibili + brief reply in WeChat -> PASS
        val cleanEvents = listOf(
            RawUsageEvent("tv.danmaku.bili", RawUsageEvent.TYPE_RESUMED, t0 + 10_000L),
            RawUsageEvent("com.tencent.mm", RawUsageEvent.TYPE_RESUMED, t0 + 60_000L),
            RawUsageEvent("tv.danmaku.bili", RawUsageEvent.TYPE_RESUMED, t0 + 90_000L),
        )
        val cleanAudit = BreakBankPolicy.auditBreakAppHopping(
            events = cleanEvents,
            breakStartWall = t0,
            nowWall = t0 + 600_000L,
            declaredPkg = "tv.danmaku.bili",
            blacklistPkgs = blacklist,
        )
        assertFalse(cleanAudit.violated)

        // Sneaking into Douyin while declaring Bilibili -> VIOLATION (-5m)
        val sneakEvents = cleanEvents + RawUsageEvent("com.ss.android.ugc.aweme", RawUsageEvent.TYPE_RESUMED, t0 + 180_000L)
        val sneakAudit = BreakBankPolicy.auditBreakAppHopping(
            events = sneakEvents,
            breakStartWall = t0,
            nowWall = t0 + 600_000L,
            declaredPkg = "tv.danmaku.bili",
            blacklistPkgs = blacklist,
        )
        assertTrue(sneakAudit.violated)
        assertEquals(BreakBankPolicy.HOP_PENALTY_MIN, sneakAudit.penaltyMin)
        assertTrue(sneakAudit.unexpectedPkgs.contains("com.ss.android.ugc.aweme"))

        // Excessive hopping (> 5 switches) even across non-blacklisted apps -> VIOLATION (-5m)
        val hopEvents = (0..7).map { idx ->
            val pkg = if (idx % 2 == 0) "tv.danmaku.bili" else "com.tencent.mm"
            RawUsageEvent(pkg, RawUsageEvent.TYPE_RESUMED, t0 + idx * 30_000L)
        }
        val hopAudit = BreakBankPolicy.auditBreakAppHopping(
            events = hopEvents,
            breakStartWall = t0,
            nowWall = t0 + 600_000L,
            declaredPkg = "tv.danmaku.bili",
            blacklistPkgs = blacklist,
            maxAllowedSwitches = 5,
        )
        assertTrue(hopAudit.violated)
        assertEquals(BreakBankPolicy.HOP_PENALTY_MIN, hopAudit.penaltyMin)
    }

    @Test
    fun `checkpoint 10m card is excluded from random pool and agent protocol parses bank tools`() {
        assertFalse(ProactiveCardEngine.RANDOM_POOL.contains(ProactiveCardKind.CHECKPOINT_10M))

        val ckCard = ProactiveCardEngine.pickRandomCard(
            rollSeed = 0,
            campaignName = "省考",
            task3d = "t",
            doneUnits = 0,
            targetUnits = 20,
            unitLabel = "题",
            nearestDeadline = "",
            tomorrowFirstStep = "",
            todaySummary = null,
            dailyTargetMin = 390,
            recentMistakeTips = emptyList(),
            unresolvedFragments = emptyList(),
            quizQuestion = null,
            forceKind = ProactiveCardKind.CHECKPOINT_10M,
            sessionGoal = "盘完资料分析第2篇",
            checkpointIndex = 2,
        )
        assertEquals(ProactiveCardKind.CHECKPOINT_10M, ckCard.kind)
        assertTrue(ckCard.badge.contains("第 2 个 10m"))
        assertTrue(ckCard.body.contains("盘完资料分析第2篇"))

        val json = """
            {
              "reply": "记入存款并批准单App放风",
              "moodTag": "单App放风",
              "toolCalls": [
                {"tool": "BANK_BREAK_MINUTES", "deltaMin": 15, "reason": "45m局完成"},
                {"tool": "APPROVE_BREAK_PASS", "minutes": 10, "targetPkg": "tv.danmaku.bili", "reason": "看1集历史纪录片"}
              ]
            }
        """.trimIndent()
        val dec = AgentProtocol.parseAgentDecision(json)
        assertNotNull(dec)
        assertEquals(AgentToolType.BANK_BREAK_MINUTES, dec!!.toolCalls[0].tool)
        assertEquals(15, dec.toolCalls[0].breakDeltaMin)
        assertEquals(AgentToolType.APPROVE_BREAK_PASS, dec.toolCalls[1].tool)
        assertEquals("tv.danmaku.bili", dec.toolCalls[1].targetPkg)
    }
}
