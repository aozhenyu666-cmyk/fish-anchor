package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TailscaleBridgeConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TailscaleBridgeProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TailscaleV26UnifiedProtocolTest {

    @Test
    fun `parses unified break bank, rest day state, quiz totals, and warmup flag from inbound sync`() {
        val raw = """
            {
              "ok": true,
              "message": "同步完成",
              "unified_break_bank": {
                "day_key": "2026-12-12",
                "balance_min": 142,
                "carryover_min": 80,
                "base_grant_min": 60,
                "earned_min": 12,
                "spent_min": 10,
                "max_carryover_min": 180,
                "in_curfew": false,
                "server_version_ms": 1797000000000,
                "reconciled_applied": true,
                "applied_delta_min": 4
              },
              "rest_day_state": {
                "is_rest_day_today": true,
                "rest_day_paused_today": false,
                "rest_days": [5],
                "source": "rest_day"
              },
              "pc_quiz_total": 1055,
              "pc_quiz_max_id": 1055,
              "warmup_done_today": true
            }
        """.trimIndent()

        val payload = TailscaleBridgeProtocol.parseInboundSyncResponse(raw, 1797000000100L)
        assertNotNull(payload.unifiedBreakBank)
        assertEquals(142, payload.unifiedBreakBank?.balanceMin)
        assertEquals(80, payload.unifiedBreakBank?.carryoverMin)
        assertTrue(payload.unifiedBreakBank?.reconciledApplied == true)
        assertEquals(4, payload.unifiedBreakBank?.appliedDeltaMin)

        assertNotNull(payload.restDayState)
        assertTrue(payload.restDayState?.isRestDayToday == true)
        assertFalse(payload.restDayState?.restDayPausedToday == true)
        assertEquals(listOf(5), payload.restDayState?.restDays)

        assertEquals(1055, payload.pcQuizTotal)
        assertEquals(1055, payload.pcQuizMaxId)
        assertTrue(payload.warmupDoneToday)
    }

    @Test
    fun `parses incremental quiz sync batch with deterministic pc ids`() {
        val raw = """
            {
              "ok": true,
              "items": [
                {
                  "id": "pc_42",
                  "pc_id": 42,
                  "bank_name": "资料分析高频精选",
                  "topic": "基期计算",
                  "stem": "现期 120，增长率 20%，基期为？",
                  "options": ["96", "100", "105", "110"],
                  "answer": "b",
                  "analysis": "120 / 1.2 = 100"
                }
              ],
              "count": 1,
              "total": 1055,
              "max_id": 1055,
              "next_since_id": 42,
              "has_more": true
            }
        """.trimIndent()

        val batch = TailscaleBridgeProtocol.parseQuizSyncBatch(raw)
        assertTrue(batch.ok)
        assertEquals(1, batch.items.size)
        assertEquals("pc_42", batch.items[0].id)
        assertEquals("B", batch.items[0].answer)
        assertEquals(1055, batch.total)
        assertEquals(42, batch.nextSinceId)
        assertTrue(batch.hasMore)
    }

    @Test
    fun `builds 5G funnel proxy urls for DeepTutor web, health, and quiz sync`() {
        val funnelCfg = TailscaleBridgeConfig(
            host = "https://my-pc.tail1234.ts.net/",
            obsidianBridgePort = 443,
            authToken = "tok+123",
        )
        assertEquals(
            "https://my-pc.tail1234.ts.net/dt-web/?token=tok%2B123",
            TailscaleBridgeProtocol.deepTutorWebUrl(funnelCfg),
        )
        assertEquals(
            "https://my-pc.tail1234.ts.net/dt-proxy/api/knowledge-bases",
            TailscaleBridgeProtocol.deepTutorApiHealthUrl(funnelCfg),
        )
        assertEquals(
            "https://my-pc.tail1234.ts.net/api/quiz/sync?since_id=300&limit=300",
            TailscaleBridgeProtocol.quizSyncUrl(funnelCfg, sinceId = 300, limit = 300),
        )

        val lanCfg = TailscaleBridgeConfig(
            host = "100.64.1.8",
            deepTutorApiPort = 8001,
            deepTutorWebPort = 3782,
            obsidianBridgePort = 8765,
            authToken = "lanTok",
        )
        assertEquals("http://100.64.1.8:3782/", TailscaleBridgeProtocol.deepTutorWebUrl(lanCfg))
        assertEquals("http://100.64.1.8:8001/docs", TailscaleBridgeProtocol.deepTutorApiHealthUrl(lanCfg))
        assertEquals("http://100.64.1.8:8765/api/quiz/sync?since_id=0&limit=300", TailscaleBridgeProtocol.quizSyncUrl(lanCfg, 0, 300))
    }
}
