package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ApiProviderPresets
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiBridgeParser
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.QueuedAiPush
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryCardKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryWheelContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryWheelEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TailscaleBridgeProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V264LockPingPongAndApiTest {

    @Test
    fun staleAndLegacy1211AiPushesAreAutomaticallyExpired() {
        val now = 1_800_000_000_000L
        val fresh = QueuedAiPush(
            id = "fresh_1",
            targetShell = "debate",
            title = "今日思维核对",
            body = "为什么局部增长率不能代表整体？",
            createdWallMs = now - 3_600_000L,
            expiresWallMs = now + 20 * 3_600_000L,
        )
        val staleAge = QueuedAiPush(
            id = "stale_1",
            targetShell = "debate",
            title = "两天前的旧追问",
            body = "测试旧推文",
            createdWallMs = now - 30 * 3_600_000L,
            expiresWallMs = now + 10 * 3_600_000L,
        )
        val legacy1211 = QueuedAiPush(
            id = "legacy_1211",
            targetShell = "action",
            title = "Gemini直控成功",
            body = "今日(12-11)实时同步：PC工作95.8m...",
            createdWallMs = now - 1_000L,
            expiresWallMs = now + 24 * 3_600_000L,
        )
        assertTrue(GeminiBridgeParser.isQueuedPushFresh(fresh, now))
        assertFalse(GeminiBridgeParser.isQueuedPushFresh(staleAge, now))
        assertFalse(GeminiBridgeParser.isQueuedPushFresh(legacy1211, now))

        val filtered = GeminiBridgeParser.filterActiveQueuedPushes(listOf(staleAge, legacy1211, fresh), now)
        assertEquals(listOf("fresh_1"), filtered.map { it.id })
    }

    @Test
    fun inboundSyncDropsStaleAnd1211PushesAndKeepsFreshOnes() {
        val now = 1_800_000_000_000L
        val rawJson = """
            {
              "ok": true,
              "message": "synced",
              "pending_pushes": [
                {"title":"Gemini直控成功","body":"今日(12-11)实时同步：PC工作95.8m","shell":"action"},
                {"title":"过旧推文","body":"很久以前","created_at_ms":${now - 48 * 3_600_000L}},
                {"title":"今日追问","body":"请用一句大白话区分基期与现期","created_at_ms":${now - 600_000L},"shell":"debate"}
              ]
            }
        """.trimIndent()
        val inbound = TailscaleBridgeProtocol.parseInboundSyncResponse(rawJson, now)
        assertEquals(1, inbound.queuedPushes.size)
        assertEquals("今日追问", inbound.queuedPushes.first().title)
    }

    @Test
    fun pcRelayDetectionAndFriendly401MessageSeparateProxyFromDirectApis() {
        assertTrue(ApiProviderPresets.isPcRelayBaseUrl("https://laptop-hanac4q6.tailc51dda.ts.net/api/ai"))
        assertTrue(ApiProviderPresets.isPcRelayBaseUrl("http://100.77.226.124:8765/api/ai/v1", "100.77.226.124"))
        assertFalse(ApiProviderPresets.isPcRelayBaseUrl("https://api.deepseek.com/v1"))
        assertFalse(ApiProviderPresets.isPcRelayBaseUrl("https://api.openai.com/v1"))

        val relayErr = ApiProviderPresets.formatFriendlyApiError(
            401,
            """{"error":{"code":"model_api_key_required"}}""",
            isPcRelay = true,
        )
        assertTrue(relayErr.contains("网关 Key"))

        val directErr = ApiProviderPresets.formatFriendlyApiError(401, "Unauthorized", isPcRelay = false)
        assertTrue(directErr.contains("Base URL"))
    }

    @Test
    fun aiLandingValveIsHiddenWhenUnverifiedAiMinutesIsZero() {
        val zeroCtx = SanctuaryWheelContext(
            focusAnchor12 = "翻开P14做1题",
            activeTrackTitle = "行测专项",
            currentSliceTitle = "资料分析15m",
            liveConnected = false,
            escalationStage = 0,
            todayCompletedSlices = 1,
            dailyTargetSlots = 16,
            breakBankMin = 30,
            openFragmentCount = 0,
            quizQuestionTitle = "",
            quizChoices = emptyList(),
            quizCorrectIndex = 0,
            quizExplain = "",
            recentCardCodes = emptyList(),
            seed = 7L,
            aiValveDue = false,
            aiUnverifiedStreakMin = 0,
        )
        assertTrue(SanctuaryWheelEngine.buildCandidateCards(zeroCtx).none { it.kind == SanctuaryCardKind.AI_LANDING_VALVE })

        val activeCtx = zeroCtx.copy(aiUnverifiedStreakMin = 12)
        assertTrue(SanctuaryWheelEngine.buildCandidateCards(activeCtx).any { it.kind == SanctuaryCardKind.AI_LANDING_VALVE })
    }
}
