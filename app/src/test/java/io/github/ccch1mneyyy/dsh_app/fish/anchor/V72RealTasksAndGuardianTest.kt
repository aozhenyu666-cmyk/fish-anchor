package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AgentProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AgentToolType
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EnergyMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GovernanceRules
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveCardEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveCardKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RawUsageEvent
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RealWorldTaskEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RealWorldTaskRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UsageModels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class V72RealTasksAndGuardianTest {

    @Test
    fun `real world task engine parses natural date phrases and decomposes 2-minute physical starters`() {
        val tz = TimeZone.getTimeZone("Asia/Shanghai")
        val nowMs = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 6, 13, 0, 0) // Sunday 13:00
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val medical = RealWorldTaskEngine.parseNaturalInput("明天下午3点去社区医院陪家人复诊", nowMs)
        assertEquals("medical", medical.category)
        assertEquals("明天 15:00", medical.dueLabel)
        assertTrue(medical.firstStep.contains("医保卡"))
        assertTrue(medical.dueWallMs > nowMs + 24 * 3600_000L)

        val errand = RealWorldTaskEngine.parseNaturalInput("周五17:00前去社保局缴费", nowMs)
        assertEquals("errand", errand.category)
        assertEquals("周五 17:00", errand.dueLabel)
        assertTrue(errand.firstStep.contains("官网") || errand.firstStep.contains("材料"))

        val fallback = RealWorldTaskEngine.parseNaturalInput("给房间买晾衣架", nowMs)
        assertEquals("24h内确认", fallback.dueLabel)
        assertEquals("life", fallback.category)
        assertTrue(fallback.firstStep.contains("2分钟"))
    }

    @Test
    fun `urgent picker and three-strike zombie confrontation card behave deterministically`() {
        val now = 1_796_500_000_000L
        val doneTask = RealWorldTaskRow(
            id = "rt_done", title = "已办完", firstStep = "step",
            dueWallMs = now + 60_000L, dueLabel = "今天", status = "done",
            deferCount = 3, category = "errand", createdAt = now, updatedAt = now,
        )
        val zombie = RealWorldTaskRow(
            id = "rt_z", title = "核对社保卡信息", firstStep = "花2分钟打开小程序查余额",
            dueWallMs = now + 2 * 3600_000L, dueLabel = "今天 16:00", status = "open",
            deferCount = 2, category = "errand", createdAt = now, updatedAt = now,
        )
        val later = RealWorldTaskRow(
            id = "rt_later", title = "买菜", firstStep = "挂袋子",
            dueWallMs = now + 30 * 3600_000L, dueLabel = "明晚", status = "open",
            deferCount = 0, category = "errand", createdAt = now, updatedAt = now,
        )

        val picked = RealWorldTaskEngine.pickTopUrgentTask(listOf(doneTask, later, zombie), now)
        assertEquals("rt_z", picked?.id)
        assertTrue(RealWorldTaskEngine.isThreeStrikeZombie(picked!!))
        assertEquals("剩2h", RealWorldTaskEngine.formatUrgencyTag(picked, now))

        val card = ProactiveCardEngine.pickRandomCard(
            rollSeed = 1,
            campaignName = "备考",
            task3d = "t",
            doneUnits = 5,
            targetUnits = 20,
            unitLabel = "题",
            nearestDeadline = "",
            tomorrowFirstStep = "",
            todaySummary = null,
            dailyTargetMin = 390,
            recentMistakeTips = emptyList(),
            unresolvedFragments = emptyList(),
            quizQuestion = null,
            urgentRealTask = picked,
            nowWallMs = now,
            forceKind = ProactiveCardKind.REAL_TASK_PUSH,
        )
        assertEquals(ProactiveCardKind.REAL_TASK_PUSH, card.kind)
        assertTrue(card.body.contains("三次拖延摊牌"))
        assertEquals(6, card.minChars)
    }

    @Test
    fun `recent grey-zone leak detector snipes 25m sprint leak while exempting workday daytime`() {
        val tz = TimeZone.getTimeZone("Asia/Shanghai")
        // Monday Dec 7, 2026 at 14:35 (weekday daytime -> ERRAND_WORKDAY should exempt)
        val mondayNow = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 7, 14, 35, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val events = listOf(
            RawUsageEvent("com.tencent.mm", RawUsageEvent.TYPE_RESUMED, mondayNow - 30 * 60_000L),
            RawUsageEvent("com.tencent.mm", RawUsageEvent.TYPE_PAUSED, mondayNow - 2 * 60_000L),
        )

        val normalLeak = UsageModels.detectRecentGreyLeakMin(
            events = events,
            nowWall = mondayNow,
            windowMin = 35,
            blacklistPkgs = ProtectedAppPolicy.DEFAULT_L4_BLACKLIST.toSet(),
            studyToolPkgs = ProtectedAppPolicy.DEFAULT_L1_STUDY_TOOLS.toSet(),
            energyMode = EnergyMode.NORMAL_SPRINT,
        )
        assertEquals(28, normalLeak)

        val workdayExemptLeak = UsageModels.detectRecentGreyLeakMin(
            events = events,
            nowWall = mondayNow,
            windowMin = 35,
            blacklistPkgs = ProtectedAppPolicy.DEFAULT_L4_BLACKLIST.toSet(),
            studyToolPkgs = ProtectedAppPolicy.DEFAULT_L1_STUDY_TOOLS.toSet(),
            energyMode = EnergyMode.ERRAND_WORKDAY,
        )
        assertEquals(0, workdayExemptLeak)
    }

    @Test
    fun `agent protocol and sniper rule handle real-world task tools`() {
        assertTrue(GovernanceRules.validateRuleUpdate(GovernanceRules.KEY_GREY_LEAK_SNIPER_MIN, "25").allowed)
        assertFalse(GovernanceRules.validateRuleUpdate(GovernanceRules.KEY_GREY_LEAK_SNIPER_MIN, "5").allowed)

        val json = """
            {
              "reply": "已登记明天复诊并核销电费。",
              "moodTag": "防爆雷排期",
              "toolCalls": [
                {"tool": "ADD_REAL_TASK", "title": "明天下午3点复诊", "firstStep": "装好医保卡"},
                {"tool": "COMPLETE_REAL_TASK", "taskId": "rt_123", "reason": "已缴清120元"}
              ]
            }
        """.trimIndent()
        val dec = AgentProtocol.parseAgentDecision(json)
        assertNotNull(dec)
        assertEquals(2, dec!!.toolCalls.size)
        assertEquals(AgentToolType.ADD_REAL_TASK, dec.toolCalls[0].tool)
        assertEquals("装好医保卡", dec.toolCalls[0].realTaskFirstStep)
        assertEquals(AgentToolType.COMPLETE_REAL_TASK, dec.toolCalls[1].tool)
        assertEquals("rt_123", dec.toolCalls[1].realTaskId)
    }
}
