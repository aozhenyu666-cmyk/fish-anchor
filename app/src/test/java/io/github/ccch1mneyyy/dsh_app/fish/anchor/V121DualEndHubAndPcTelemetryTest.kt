package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayLifecycleEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TailscaleBridgeProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class V121DualEndHubAndPcTelemetryTest {

    @Test
    fun parseInboundSyncResponseExtractsPcActivityAndDegradesWhenMissing() {
        val now = 1_765_188_900_000L
        val withPc = """
            {
              "ok": true,
              "message": "已写入 Yumao_Sync_2026-12-08.md",
              "pending_pushes": [],
              "quiz_items": [],
              "pc_activity": {
                "dayKey": "2026-12-08",
                "workMinutes": 75.5,
                "entertainmentMinutes": 12.0,
                "dualMinutes": 8.0,
                "afkMinutes": 15.0,
                "activeApp": "obsidian",
                "activeTitle": "行测复盘.md",
                "blocksTriggered": 2,
                "updatedAtUtcMs": $now
              }
            }
        """.trimIndent()
        val parsed = TailscaleBridgeProtocol.parseInboundSyncResponse(withPc, now)
        assertNotNull(parsed.pcActivity)
        val pc = parsed.pcActivity!!
        assertTrue(pc.online)
        assertEquals("2026-12-08", pc.dayKey)
        assertEquals(75.5, pc.workMinutes, 0.01)
        assertEquals(12.0, pc.entertainmentMinutes, 0.01)
        assertEquals("obsidian", pc.activeApp)
        assertEquals(2, pc.blocksTriggered)

        val withoutPc = """{"ok": true, "message": "ok", "pending_pushes": [], "quiz_items": []}"""
        val parsedEmpty = TailscaleBridgeProtocol.parseInboundSyncResponse(withoutPc, now)
        assertNull(parsedEmpty.pcActivity)
    }

    @Test
    fun generatedPcBridgeScriptContainsUnifiedDualEndRoutes() {
        val script = TailscaleBridgeProtocol.generatePcBridgePythonScript()
        assertTrue(script.contains("/api/pc/activity"))
        assertTrue(script.contains("/api/pc/state"))
        assertTrue(script.contains("/api/pc/outbound"))
        assertTrue(script.contains("pc_activity"))
    }

    @Test
    fun logicalDayKeyMatchesPc0400Boundary() {
        val bj = ZoneId.of("Asia/Shanghai")
        val before0400 = ZonedDateTime.of(2026, 12, 8, 3, 59, 0, 0, bj).toInstant().toEpochMilli()
        val at0400 = ZonedDateTime.of(2026, 12, 8, 4, 0, 0, 0, bj).toInstant().toEpochMilli()
        assertEquals("2026-12-07", DayLifecycleEngine.logicalDayKey(before0400))
        assertEquals("2026-12-08", DayLifecycleEngine.logicalDayKey(at0400))
    }
}
