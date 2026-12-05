package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ApiProviderPresets
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BrainToolType
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GovernanceProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V61CockpitAndApiTest {
    private val cfg = AnchorConfig()

    @Test
    fun `api provider presets resolve models endpoint and parse openAI models response`() {
        assertEquals(
            "https://api.deepseek.com/v1/models",
            ApiProviderPresets.buildModelsEndpoint("https://api.deepseek.com/v1/"),
        )
        assertEquals(
            "https://openrouter.ai/api/v1/models",
            ApiProviderPresets.buildModelsEndpoint("https://openrouter.ai/api/v1/chat/completions"),
        )

        val raw = """
            {
              "object": "list",
              "data": [
                {"id": "gpt-4o-mini"},
                {"id": "deepseek-chat"},
                {"id": "deepseek-chat"},
                {"id": ""}
              ]
            }
        """.trimIndent()
        val parsed = ApiProviderPresets.parseModelsListResponse(raw)
        assertEquals(listOf("deepseek-chat", "gpt-4o-mini"), parsed)
        assertEquals("DeepSeek", ApiProviderPresets.findByBaseUrl("https://api.deepseek.com/v1")?.name)
    }

    @Test
    fun `governance brain parses 4 new task, practice, and dept tools plus offline fallback`() {
        val raw = """
            {
              "reply": "已为你写入微任务并记录主线与四部门监督。",
              "moodTag": "冷静调度",
              "actions": [
                {"tool": "ADD_TASKS", "tasks": [{"id": "t1", "title": "行测言语15题", "durationMin": 15, "deliverable": "错题拍照", "rewardMin": 5}]},
                {"tool": "COMPLETE_CURRENT_TASK", "reason": "卡在第12题关联词辨析"},
                {"tool": "LOG_PRACTICE", "title": "省考冲刺", "memoryCategory": "公考", "reason": "每日资料分析1套"},
                {"tool": "LOG_DEPT_AUDIT", "memoryCategory": "info_gather", "title": "已核对报名截止日期", "reason": "确认下周三截止"}
              ]
            }
        """.trimIndent()
        val dec = GovernanceProtocol.parseBrainDecision(raw, cfg)
        assertNotNull(dec)
        assertEquals(4, dec!!.actions.size)
        assertEquals(BrainToolType.ADD_TASKS, dec.actions[0].tool)
        assertEquals("行测言语15题", dec.actions[0].tasks.first().title)
        assertEquals(BrainToolType.COMPLETE_CURRENT_TASK, dec.actions[1].tool)
        assertEquals(BrainToolType.LOG_PRACTICE, dec.actions[2].tool)
        assertEquals(BrainToolType.LOG_DEPT_AUDIT, dec.actions[3].tool)

        val offAdd = GovernanceProtocol.offlineFallbackDecision("加任务 整理错题本 15分钟", cfg)
        assertEquals(BrainToolType.ADD_TASKS, offAdd.actions.first().tool)
        val offDone = GovernanceProtocol.offlineFallbackDecision("刚才那块完成了", cfg)
        assertEquals(BrainToolType.COMPLETE_CURRENT_TASK, offDone.actions.first().tool)
    }

    @Test
    fun `proactive opening message adapts to idle state and injects risk deadlines`() {
        val (msg, quick) = GovernanceProtocol.buildProactiveOpeningMessage(
            day = "2026-12-05",
            stateLabel = "底网硬锁待命",
            usageSummary = "工具 10m · 娱乐 0m",
            activeTaskTitle = "",
            riskMemories = listOf("母亲社保缴费核实(2026-12-08)"),
            minuteOfDay = 15 * 60,
        )
        assertTrue(msg.contains("下午好"))
        assertTrue(msg.contains("尚无运行中计划"))
        assertTrue(msg.contains("母亲社保缴费核实"))
        assertTrue("残血 15m" in quick)
        assertTrue("主动巡检" in quick)
    }

    @Test
    fun `preset prompt cleanly embeds 4 human-ai interaction fixtures without legacy playlist jargon`() {
        val prompt = GovernanceProtocol.buildGeminiPresetPrompt()
        assertTrue(prompt.contains("4 道人×AI 交互夹具"))
        assertTrue(prompt.contains("通用预设模板"))
        assertTrue(!prompt.contains("歌单"))
    }
}
