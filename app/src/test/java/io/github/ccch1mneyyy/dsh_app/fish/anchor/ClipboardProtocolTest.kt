package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorLedger
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ClipboardProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NoncePoolState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ReceiptVerifyResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipboardProtocolTest {
    private val cfg = AnchorConfig(maxRewardPerPassMin = 25, dailyRewardCapMin = 60)
    private val nowWall = 1_700_000_000_000L

    @Test
    fun `nonce pool reuses recent code and rejects replay after consumption`() {
        val (p1, c1) = NoncePoolState().issueOrReuse(nowWall)
        assertEquals(4, c1.length)
        val (p2, c2) = p1.issueOrReuse(nowWall + 60_000L)
        assertEquals(c1, c2)

        val (p3, c3) = p2.issueOrReuse(nowWall + 15 * 60_000L)
        assertNotEquals(c1, c3)
        assertEquals(2, p3.active.size)

        val noisyReply = """
            好的，我看完你拍的资料分析照片了，这次做得不错！
            [DFY_PASS]
            **CODE**： ${c1.lowercase()}
            RESULT: PASS
            TASK： 完成20道资料分析真题并复盘两期比重差错题
            REWARD_MIN: 99
            NEXT: 明早 08:30 做申论单一概括题
            [/DFY_PASS]
            继续加油！
        """.trimIndent()

        val res = ClipboardProtocol.parseAndVerifyReceipt(
            rawClipboard = noisyReply,
            noncePool = p3,
            nowWall = nowWall + 16 * 60_000L,
            day = "2026-12-04",
            ledger = AnchorLedger(),
            config = cfg,
            lastGeminiForegroundWallMs = nowWall + 16 * 60_000L - 5_000L,
            requireGeminiSource = true,
        )
        assertTrue(res is ReceiptVerifyResult.Verified)
        val v = res as ReceiptVerifyResult.Verified
        assertEquals(c1, v.code)
        assertEquals(25, v.grantedRewardMin) // clamped to maxRewardPerPassMin
        assertEquals("明早 08:30 做申论单一概括题", v.nextTask)

        // Replay must be rejected
        val replay = ClipboardProtocol.parseAndVerifyReceipt(
            rawClipboard = noisyReply,
            noncePool = v.updatedPool,
            nowWall = nowWall + 16 * 60_000L + 1_000L,
            day = "2026-12-04",
            ledger = AnchorLedger(),
            config = cfg,
            lastGeminiForegroundWallMs = nowWall + 16 * 60_000L,
            requireGeminiSource = true,
        )
        assertTrue(replay is ReceiptVerifyResult.Rejected)
        assertEquals("replay_code", (replay as ReceiptVerifyResult.Rejected).reason)
    }

    @Test
    fun `rejects receipt pasted from non-gemini foreground`() {
        val (pool, code) = NoncePoolState().issueOrReuse(nowWall)
        val text = """
            【DFY_PASS】
            CODE: $code
            RESULT: PASS
            TASK: 在备忘录自己手打一条假回执测试
            REWARD_MIN: 15
            【/DFY_PASS】
        """.trimIndent()

        val res = ClipboardProtocol.parseAndVerifyReceipt(
            rawClipboard = text,
            noncePool = pool,
            nowWall = nowWall + 10_000L,
            day = "2026-12-04",
            ledger = AnchorLedger(),
            config = cfg,
            lastGeminiForegroundWallMs = nowWall - 120_000L, // 2 mins ago, not Gemini!
            requireGeminiSource = true,
        )
        assertTrue(res is ReceiptVerifyResult.Rejected)
        assertEquals("source_not_gemini", (res as ReceiptVerifyResult.Rejected).reason)
    }

    @Test
    fun `supports LIVE handoff receipt and daily cap truncation`() {
        val (pool, code) = NoncePoolState().issueOrReuse(nowWall)
        val liveText = """
            【DFY_PASS】
            CODE: $code
            RESULT: LIVE
            TASK: 开启实时语音盯梢做完这套套卷
            LIVE_MIN: 30
            【/DFY_PASS】
        """.trimIndent()
        val res = ClipboardProtocol.parseAndVerifyReceipt(
            rawClipboard = liveText,
            noncePool = pool,
            nowWall = nowWall + 5_000L,
            day = "2026-12-04",
            ledger = AnchorLedger(),
            config = cfg,
            lastGeminiForegroundWallMs = nowWall + 2_000L,
            requireGeminiSource = true,
        )
        assertTrue(res is ReceiptVerifyResult.Verified)
        val v = res as ReceiptVerifyResult.Verified
        assertEquals("LIVE", v.result)
        assertEquals(30, v.liveMinutes)
        assertEquals(0, v.grantedRewardMin)
    }
}
