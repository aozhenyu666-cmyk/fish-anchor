package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiBridgeParser
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.QueuedAiPush
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TailscaleBridgeConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TailscaleBridgeProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V78BridgeAndGemProtocolTest {

    @Test
    fun geminiBridgeParserExtractsDirectiveQueuedPushesAndNaturalFallback() {
        val now = 1_770_000_000_000L
        val sharedWithPush = """
            刚才你把资料分析的增长率估算又搞混了，记住别盲目精算。
            【语锚指令】动作=记账 | 题数=+3 | 口诀=选项差距大于10%直接截两位 | 死线=明晚模考 | 明日起点=翻开行测第42页
            【推面】外壳=专注 | 标题=先截两位再心算 | 内容=打开计时器先做3道基期量，做完再核对答案
            【推面】外壳=雷达 | 标题=明晚模考前卡位 | 内容=今晚19点前把资料分析错题本过一遍
        """.trimIndent()

        val parsed = GeminiBridgeParser.parseSharedText(sharedWithPush, nowWallMs = now)
        assertNotNull(parsed.directive)
        assertEquals(2, parsed.queuedPushes.size)
        assertEquals("focus", parsed.queuedPushes[0].targetShell)
        assertEquals("先截两位再心算", parsed.queuedPushes[0].title)
        assertEquals("radar", parsed.queuedPushes[1].targetShell)
        assertEquals("明晚模考前卡位", parsed.queuedPushes[1].title)

        val naturalPlain = """
            复盘建议：
            - 明早 09:00 去银行打印流水
            - 后天把毕业材料发给辅导员
            核心：先做物理最小动作，不要打开微信刷视频
        """.trimIndent()
        val fallback = GeminiBridgeParser.parseSharedText(naturalPlain, nowWallMs = now)
        assertEquals(null, fallback.directive)
        assertTrue(fallback.queuedPushes.isEmpty())
        assertEquals(2, fallback.extractedRealTasks.size)
        assertTrue(fallback.extractedRealTasks[0].contains("银行"))
        assertTrue(fallback.extractedTip.contains("物理最小动作"))

        val blueprint = GeminiBridgeParser.buildGeminiGemBlueprint()
        assertTrue(blueprint.contains("【语锚指令】"))
        assertTrue(blueprint.contains("【推面】"))
    }

    @Test
    fun queuedAiPushFilterDropsExpiredAndRespectsCap() {
        val now = 1_770_000_000_000L
        val items = ArrayList<QueuedAiPush>()
        items.add(
            QueuedAiPush(
                id = "expired_1",
                targetShell = "debate",
                title = "过期卡片",
                body = "不应保留",
                createdWallMs = now - 10_000L,
                expiresWallMs = now - 1L,
            ),
        )
        items.add(
            QueuedAiPush(
                id = "blank_1",
                targetShell = "debate",
                title = "",
                body = "",
                createdWallMs = now,
                expiresWallMs = now + 60_000L,
            ),
        )
        for (i in 1..10) {
            items.add(
                QueuedAiPush(
                    id = "valid_$i",
                    targetShell = if (i % 2 == 0) "focus" else "debate",
                    title = "有效弹窗_$i",
                    body = "正文_$i",
                    createdWallMs = now,
                    expiresWallMs = now + 600_000L,
                ),
            )
        }

        val filtered = GeminiBridgeParser.filterActiveQueuedPushes(items, nowWallMs = now)
        assertEquals(GeminiBridgeParser.MAX_QUEUED_PUSHES, filtered.size)
        assertFalse(filtered.any { it.id == "expired_1" || it.id == "blank_1" })
        assertEquals("valid_1", filtered.first().id)

        val encoded = GeminiBridgeParser.encodeQueuedPushes(filtered)
        val decoded = GeminiBridgeParser.decodeQueuedPushes(encoded)
        assertEquals(filtered.size, decoded.size)
        assertEquals("valid_1", decoded.first().id)
        assertEquals("focus", decoded[1].targetShell)
    }

    @Test
    fun tailscaleBridgeNormalizesHostGeneratesObsidianYamlAndParsesInboundPayload() {
        assertEquals("100.88.12.34", TailscaleBridgeProtocol.normalizeHost("https://100.88.12.34:8765/api/sync"))
        assertEquals("my-pc.tail123.ts.net", TailscaleBridgeProtocol.normalizeHost("http://my-pc.tail123.ts.net/"))
        assertEquals("", TailscaleBridgeProtocol.normalizeHost("not a host!"))

        assertTrue(TailscaleBridgeProtocol.isLikelyTailscaleIp("100.64.0.1"))
        assertTrue(TailscaleBridgeProtocol.isLikelyTailscaleIp("100.127.255.254"))
        assertTrue(TailscaleBridgeProtocol.isLikelyTailscaleIp("workstation.tail9a.ts.net"))
        assertFalse(TailscaleBridgeProtocol.isLikelyTailscaleIp("192.168.1.50"))

        val cfg = TailscaleBridgeConfig(host = "http://100.77.10.20:8765", autoSyncEnabled = true)
        assertEquals("http://100.77.10.20:8001/docs", TailscaleBridgeProtocol.deepTutorApiHealthUrl(cfg))
        assertEquals("http://100.77.10.20:3782/", TailscaleBridgeProtocol.deepTutorWebUrl(cfg))
        assertEquals("http://100.77.10.20:8765/health", TailscaleBridgeProtocol.obsidianHealthUrl(cfg))
        assertEquals("http://100.77.10.20:8765/api/sync", TailscaleBridgeProtocol.obsidianSyncUrl(cfg))

        val md = TailscaleBridgeProtocol.buildObsidianDailyNoteMarkdown(
            day = "2026-12-07",
            campaignName = "2026行测冲刺",
            task3d = "完成30道资料分析",
            usageLine = "学习45m · 娱乐12m · 通讯18m",
            breakBankMin = 25,
            openRealTasks = listOf("取快递", "发简历"),
            recentMemories = listOf("截位法提速明显"),
            updatedIso = "2026-12-07T08:30:00+08:00",
        )
        assertTrue(md.contains("category: inbox_sync"))
        assertTrue(md.contains("status: raw_mobile_sync"))
        assertTrue(md.contains("sources: [fish-anchor-android]"))
        assertTrue(md.contains("- [ ] 取快递"))
        assertTrue(md.contains("2026行测冲刺"))

        val json = """
            {
              "ok": true,
              "message": "已写入 Obsidian 并下发 1 道错题",
              "pending_pushes": [
                {"shell": "专注", "title": "DeepTutor 错题复盘", "body": "先把昨天基期比重错题再做一遍"}
              ],
              "quiz_items": [
                {
                  "id": "dt_001",
                  "topic": "资料分析",
                  "stem": "2025年某指标为120，同比增长20%，2024年约为多少？",
                  "options": ["A. 96", "B. 100", "C. 104", "D. 108"],
                  "answer": "b",
                  "analysis": "120 / 1.2 = 100"
                }
              ]
            }
        """.trimIndent()
        val inbound = TailscaleBridgeProtocol.parseInboundSyncResponse(json, nowWallMs = 1_770_000_000_000L)
        assertEquals("已写入 Obsidian 并下发 1 道错题", inbound.serverMessage)
        assertEquals(1, inbound.queuedPushes.size)
        assertEquals("focus", inbound.queuedPushes[0].targetShell)
        assertEquals(1, inbound.quizItems.size)
        assertEquals("B", inbound.quizItems[0].answer)
        assertEquals("dt_001", inbound.quizItems[0].id)
    }

    @Test
    fun pcBridgePythonScriptContainsInboxRawGuardAndSyncRoute() {
        val py = TailscaleBridgeProtocol.generatePcBridgePythonScript()
        assertTrue(py.contains("01_Inbox_Raw"))
        assertTrue(py.contains("yumao_outbound_pushes.json"))
        assertTrue(py.contains("/api/sync"))
        assertTrue(py.contains("/health"))
    }
}
