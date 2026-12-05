package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AgentProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AgentToolType
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ApiProviderPresets
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DailyUsageSummary
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EnergyMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GovernanceRules
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LocalQuizImporter
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.OfflineSeedBank
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V7AgentAndQuizTest {

    @Test
    fun `agent protocol parses high-authority multi-tool JSON including detailed usage read and dynamic rule update`() {
        val raw = """
            ```json
            {
              "reply": "已调取本周明细并批复15分钟放风，同时下调灰区红线至45分钟。",
              "moodTag": "准许放风",
              "toolCalls": [
                {"tool": "READ_DETAILED_USAGE", "days": 7},
                {"tool": "APPROVE_BREAK_PASS", "minutes": 15, "reason": "交出利润率百分点避坑口诀"},
                {"tool": "UPDATE_GOVERNANCE_RULE", "ruleKey": "grey_zone_redline_min", "ruleValue": "45", "reason": "连续3日完成率40%"}
              ]
            }
            ```
        """.trimIndent()
        val dec = AgentProtocol.parseAgentDecision(raw)
        assertNotNull(dec)
        assertTrue(dec!!.needsFollowUpRead())
        assertEquals(3, dec.toolCalls.size)
        assertEquals(AgentToolType.READ_DETAILED_USAGE, dec.toolCalls[0].tool)
        assertEquals(7, dec.toolCalls[0].days)
        assertEquals(AgentToolType.APPROVE_BREAK_PASS, dec.toolCalls[1].tool)
        assertEquals(15, dec.toolCalls[1].minutes)
        assertEquals(AgentToolType.UPDATE_GOVERNANCE_RULE, dec.toolCalls[2].tool)
        assertEquals("grey_zone_redline_min", dec.toolCalls[2].ruleKey)
        assertEquals("45", dec.toolCalls[2].ruleValue)
    }

    @Test
    fun `forgiving directive parser supports fullwidth punctuation and embedded chat text`() {
        val raw = """
            你抓到了最阴的分母坑，已记账并批准放风：
            【语锚指令】动作=解冻=15 ｜ 题数=+5 ｜ 口诀：百分点先加回基期再作除 ｜ 死线=周四17:00核对岗位公告 ｜ 明日起点=粉笔资料分析P19第3篇做前5题
        """.trimIndent()
        val dir = AgentProtocol.parseYumaoDirective(raw)
        assertNotNull(dir)
        assertEquals("unfreeze", dir!!.actionType)
        assertEquals(15, dir.minutes)
        assertEquals(5, dir.deltaUnits)
        assertEquals("百分点先加回基期再作除", dir.mistakeTip)
        assertEquals("周四17:00核对岗位公告", dir.nearestDeadline)
        assertEquals("粉笔资料分析P19第3篇做前5题", dir.tomorrowFirstStep)
    }

    @Test
    fun `anti-cheat gate blocks empty-handed break requests while exempting real paper-study deliverables`() {
        val rules = GovernanceRules.DEFAULT_RULES.associateBy { it.key }
        val lowUsage = DailyUsageSummary(
            day = "2026-12-05",
            studyMin = 4,
            aiMin = 2,
            rawGreyZoneMin = 50,
            exemptedWorkdayGreyMin = 0,
            entertainmentMin = 0,
            blacklistAttempts = 4,
            topApps = emptyList(),
        )

        // 1. Low phone usage + NO deliverable -> BLOCKED
        val emptyDirective = AgentProtocol.parseYumaoDirective("【语锚指令】动作=解冻=15 | 口诀=累了")!!
        val blocked = AgentProtocol.auditBreakDirective(emptyDirective, lowUsage, 0, rules, EnergyMode.NORMAL_SPRINT)
        assertFalse(blocked.allowed)

        // 2. Low phone usage (paper workbook study!) + concrete question count & tip -> ALLOWED!
        val paperDirective = AgentProtocol.parseYumaoDirective(
            "【语锚指令】动作=解冻=15 | 题数=+10 | 口诀=百分点先加回基期再算增长率",
        )!!
        val allowed = AgentProtocol.auditBreakDirective(paperDirective, lowUsage, 0, rules, EnergyMode.NORMAL_SPRINT)
        assertTrue(allowed.allowed)

        // 3. Exceeding daily break cap -> BLOCKED even with deliverables
        val capped = AgentProtocol.auditBreakDirective(paperDirective, lowUsage, 3, rules, EnergyMode.NORMAL_SPRINT)
        assertFalse(capped.allowed)
    }

    @Test
    fun `external gemini brief switches 4-department agendas by time of day and plan age`() {
        val daytime = AgentProtocol.buildExternalGeminiBrief(
            todayDay = "2026-12-05",
            hourOfDay = 15,
            campaignTitle = "省考+求职",
            daysRemaining = 60,
            energyMode = EnergyMode.NORMAL_SPRINT,
            task3d = "资料分析60题",
            doneUnits = 15,
            targetUnits = 60,
            unitLabel = "题",
            nearestDeadline = "周四17:00查岗位",
            tomorrowFirstStep = "P14第1篇",
            lastPlanDay = "2026-12-04",
            usageReport = "正事20m · AI10m · 微信浏览器30m",
            fragments = listOf("买菜"),
            rulesSummary = "阈值20m",
        )
        assertTrue(daytime.contains("谋划思考部工单"))
        assertFalse(daytime.contains("统筹规划部工单"))
        assertTrue(daytime.contains("【语锚指令】"))

        val nightExpiredPlan = AgentProtocol.selectDepartmentAgenda(
            todayDay = "2026-12-05",
            hourOfDay = 21,
            lastPlanDay = "2026-12-01",
            task3dEmpty = false,
        )
        assertTrue(nightExpiredPlan.contains("统筹规划部工单"))
        assertTrue(nightExpiredPlan.contains("信息收集部(72h雷达)"))
    }

    @Test
    fun `local quiz importer parses both JSON and plain-text banks cleanly, and api presets resolve models`() {
        val jsonRaw = """
            ```json
            {
              "名称": "资料分析易错卡",
              "题目": [
                {"题型": "资料分析", "题干": "利润率28%同比下降8个百分点，则基期利润率为？", "选项": ["20%", "36%", "28%", "32%"], "答案": "B", "解析": "高减低加还原基期：28%+8%=36%。"}
              ]
            }
            ```
        """.trimIndent()
        val jsonOut = LocalQuizImporter.importQuestions(jsonRaw)
        assertEquals("资料分析易错卡", jsonOut.bankName)
        assertEquals(1, jsonOut.questions.size)
        assertEquals("B", jsonOut.questions.first().answer)

        val txtRaw = """
            1. 下列关于依法行政原则的说法正确的是：
            A. 可随意委托无资质第三方
            B. 应当遵循合法、合理、程序正当原则
            C. 无需听取陈述申辩
            D. 规章可创设人身自由限制
            2. 遗忘曲线揭示遗忘规律是：
            A. 先慢后快
            B. 先快后慢
            C. 只在夜间发生
            D. 均匀线性
            参考答案：1.B 2.B
        """.trimIndent()
        val txtOut = LocalQuizImporter.importQuestions(txtRaw)
        assertEquals(2, txtOut.questions.size)
        assertEquals("B", txtOut.questions[0].answer)
        assertEquals("B", txtOut.questions[1].answer)

        // Verify built-in bank & API preset helpers
        assertEquals(18, OfflineSeedBank.QUESTIONS.size)
        assertTrue(OfflineSeedBank.grade("${OfflineSeedBank.BANK_ID}:q1", "A").correct)
        assertEquals("https://api.deepseek.com/v1/models", ApiProviderPresets.buildModelsEndpoint("https://api.deepseek.com/v1"))
        assertEquals(listOf("deepseek-chat", "gpt-4o-mini"), ApiProviderPresets.parseModelsListResponse("""{"data":[{"id":"gpt-4o-mini"},{"id":"deepseek-chat"}]}"""))
    }

    @Test
    fun `agent json extractor strips think blocks and handles stray braces in prose`() {
        val raw = """
            <think>
            Suppose user says {"foo": 123} in reasoning scratchpad.
            </think>
            先看结论（参考变量 {a} 和 {b}）：
            {"reply":"今日正事不足，先做15m微块。","moodTag":"冷静查账","toolCalls":[{"tool":"START_MICRO_BLOCK","minutes":15,"reason":"第1篇5题"}]}
        """.trimIndent()
        val dec = AgentProtocol.parseAgentDecision(raw)
        assertNotNull(dec)
        assertEquals("冷静查账", dec!!.moodTag)
        assertEquals(1, dec.toolCalls.size)
        assertEquals(AgentToolType.START_MICRO_BLOCK, dec.toolCalls.first().tool)
        assertEquals(15, dec.toolCalls.first().minutes)
    }
}
