package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AppDailyUsage
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ExternalIngestConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UsageBucket
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.FragmentRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.MatterRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.TimeModality
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AgentRApiClient
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.DeepSeekPingPongEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentRAndPingPongTest {
    @Test
    fun agentRParserHandlesWrappedItemsAndCursor() {
        val raw = """
            {"next_cursor":"cur_2","items":[
              {"id":"ext_1","title":"后端内推截止周五","content":"强调并发与SQL调优"},
              {"uid":"ext_2","summary":"牙科复诊提醒","body":"周四下午两点"}
            ]}
        """.trimIndent()
        val (rows, cursor) = AgentRApiClient.parseIncomingFragments(raw, "agent_r_api", 1_734_662_400_000L)
        assertEquals("cur_2", cursor)
        assertEquals(2, rows.size)
        assertEquals("ext_1", rows[0].externalUid)
        assertEquals("后端内推截止周五", rows[0].summary)
        assertEquals("ext_2", rows[1].externalUid)
    }

    @Test
    fun agentRBuildsGetQueryWithCursor() {
        val cfg = ExternalIngestConfig(baseUrl = "https://host.local", syncEndpoint = "/api/feed", httpMethod = "GET", cursorToken = "abc")
        val url = AgentRApiClient.buildTargetUrl(cfg, 12345L)
        assertTrue(url.contains("since_ms=12345"))
        assertTrue(url.contains("cursor=abc"))
    }

    @Test
    fun compactContextStaysUnder900Tokens() {
        val now = 1_734_662_400_000L
        val apps = (1..8).map {
            AppDailyUsage("2026-12-20", "pkg.$it", "应用$it", UsageBucket.L1_STUDY, it * 5, it * 300, 1)
        }
        val mains = (1..3).map {
            MatterRow("m$it", "MAINLINE", "CORE_GOAL", "主线任务$it", "阶段$it", "下一步动作$it", "", 0L, now - 86_400_000L, 45.0, 1, 30, "ACTIVE", now, now)
        }
        val chores = (1..6).map {
            MatterRow("c$it", "CHORE", "LIFE", "杂事$it", "", "", "", 0L, now, 0.0, 0, 0, "ACTIVE", now, now)
        }
        val flaws = listOf(
            FragmentRow("f1", "m1", "echo_flaw", summary = "基准率易混", createdMs = now),
            FragmentRow("f2", "m2", "echo_flaw", summary = "项目缺量化", createdMs = now),
        )
        val ctx = DeepSeekPingPongEngine.buildCompactContext(TimeModality.WORK, 16, apps, mains, chores, flaws, mapOf("m1" to "新线索"), now)
        val est = DeepSeekPingPongEngine.estimateTokensApprox(ctx)
        assertTrue("Expected < 900 tokens, got $est", est < 900)
    }

    @Test
    fun agentRParserHandlesPlainArraySingleObjectAndPlainText() {
        val now = 1_734_662_400_000L
        val arr = AgentRApiClient.parseIncomingFragments("""[{"id":"a1","title":"岗位1","text":"内容1"}]""", "agent_r_api", now).first
        assertEquals(1, arr.size)
        assertEquals("a1", arr[0].externalUid)

        val single = AgentRApiClient.parseIncomingFragments("""{"message_id":"s1","subject":"邮件标题","body":"正文"}""", "agent_r_api", now).first
        assertEquals(1, single.size)
        assertEquals("s1", single[0].externalUid)
        assertEquals("邮件标题", single[0].summary)

        val plain = AgentRApiClient.parseIncomingFragments("纯文本线索一行\n第二行详情", "agent_r_api", now).first
        assertEquals(1, plain.size)
        assertEquals("纯文本线索一行", plain[0].summary)
    }

    @Test
    fun apiProviderPresetsNormalizesDeepSeekAndModels() {
        val ep = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ApiProviderPresets.buildChatCompletionsEndpoint("https://api.deepseek.com")
        assertEquals("https://api.deepseek.com/v1/chat/completions", ep)
        val models = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ApiProviderPresets.parseModelsListResponse("""{"data":[{"id":"deepseek-chat"},{"id":"deepseek-reasoner"}]}""")
        assertEquals(listOf("deepseek-chat", "deepseek-reasoner"), models)
    }
}
