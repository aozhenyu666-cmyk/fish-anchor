package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorLedger
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ClipboardProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NoncePoolState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PlanParseResult
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PlanQueueState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ReceiptVerifyResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipboardProtocolTest {
    private val cfg = AnchorConfig(maxRewardPerPassMin = 25, dailyRewardCapMin = 60, minVerifyDwellSec = 60, minVerifyScore = 60)
    private val nowWall = 1_700_000_000_000L

    @Test
    fun `verify brief embeds first turn ban iron rule and verify accepts noisy pass after 60s`() {
        val (p1, c1) = NoncePoolState().issueOrReuse(nowWall)
        assertEquals(4, c1.length)
        val (p2, c2) = p1.issueOrReuse(nowWall + 60_000L)
        assertEquals(c1, c2)

        val brief = ClipboardProtocol.buildVerifyBrief(
            nonce = c1,
            nowWall = nowWall,
            day = "2026-12-04",
            ledger = AnchorLedger(),
            planQueue = PlanQueueState(),
            openFragments = emptyList(),
        )
        assertTrue(brief.startsWith(ClipboardProtocol.FIRST_TURN_BAN_RULE))

        val noisyReply = """
            好的，我看完你拍的资料分析照片了，这次做得不错！
            [DFY_PASS]
            **CODE**： ${c1.lowercase()}
            SCORE: 82
            DID： 完成20道资料分析真题并拍图复盘两期比重差错题
            BREAKPOINT: 资料分析错题第14题待重算
            REWARD_MIN: 99
            [/DFY_PASS]
            继续加油！
        """.trimIndent()

        // Under 60s dwell -> rejected even if payload is valid
        val tooFast = ClipboardProtocol.parseAndVerifyPass(
            rawClipboard = noisyReply,
            noncePool = p2,
            activeWindowCode = c1,
            windowStartedElapsedMs = 10_000L,
            nowElapsedMs = 45_000L, // only 35s
            nowWall = nowWall + 35_000L,
            day = "2026-12-04",
            ledger = AnchorLedger(),
            config = cfg,
            lastGeminiForegroundWallMs = nowWall + 34_000L,
            requireGeminiSource = true,
        )
        assertTrue(tooFast is ReceiptVerifyResult.Rejected)
        assertEquals("too_fast_under_60s", (tooFast as ReceiptVerifyResult.Rejected).reason)

        // At 65s dwell -> verified & reward clamped to 25m
        val res = ClipboardProtocol.parseAndVerifyPass(
            rawClipboard = noisyReply,
            noncePool = p2,
            activeWindowCode = c1,
            windowStartedElapsedMs = 10_000L,
            nowElapsedMs = 75_000L,
            nowWall = nowWall + 65_000L,
            day = "2026-12-04",
            ledger = AnchorLedger(),
            config = cfg,
            lastGeminiForegroundWallMs = nowWall + 63_000L,
            requireGeminiSource = true,
        )
        assertTrue(res is ReceiptVerifyResult.Verified)
        val v = res as ReceiptVerifyResult.Verified
        assertEquals(c1, v.code)
        assertEquals(82, v.score)
        assertEquals(25, v.grantedRewardMin)
        assertEquals("资料分析错题第14题待重算", v.breakpoint)

        // Replay must be rejected
        val replay = ClipboardProtocol.parseAndVerifyPass(
            rawClipboard = noisyReply,
            noncePool = v.updatedPool,
            activeWindowCode = "",
            windowStartedElapsedMs = 10_000L,
            nowElapsedMs = 80_000L,
            nowWall = nowWall + 70_000L,
            day = "2026-12-04",
            ledger = AnchorLedger(),
            config = cfg,
            lastGeminiForegroundWallMs = nowWall + 69_000L,
            requireGeminiSource = true,
        )
        assertTrue(replay is ReceiptVerifyResult.Rejected)
        assertEquals("replay_code", (replay as ReceiptVerifyResult.Rejected).reason)
    }

    @Test
    fun `rejects score under 30 and accepts partial 30 to 59 without completing block`() {
        val (pool, code) = NoncePoolState().issueOrReuse(nowWall)
        val lowScore = """
            【DFY_PASS】
            CODE: $code
            SCORE: 20
            DID: 只写了一句话没有任何证据
            BREAKPOINT: 重做第1题
            REWARD_MIN: 15
            【/DFY_PASS】
        """.trimIndent()
        val lowRes = ClipboardProtocol.parseAndVerifyPass(
            rawClipboard = lowScore,
            noncePool = pool,
            activeWindowCode = code,
            windowStartedElapsedMs = 1_000L,
            nowElapsedMs = 80_000L,
            nowWall = nowWall + 79_000L,
            day = "2026-12-04",
            ledger = AnchorLedger(),
            config = cfg,
            lastGeminiForegroundWallMs = nowWall + 75_000L,
            requireGeminiSource = true,
        )
        assertTrue(lowRes is ReceiptVerifyResult.Rejected)
        assertEquals("score_below_30", (lowRes as ReceiptVerifyResult.Rejected).reason)

        // Score 45 -> PARTIAL carry-over (5m breather, completesBlock=false)
        val partialReply = lowScore.replace("SCORE: 20", "SCORE: 45")
        val partialRes = ClipboardProtocol.parseAndVerifyPass(
            rawClipboard = partialReply,
            noncePool = pool,
            activeWindowCode = code,
            windowStartedElapsedMs = 1_000L,
            nowElapsedMs = 80_000L,
            nowWall = nowWall + 79_000L,
            day = "2026-12-04",
            ledger = AnchorLedger(),
            config = cfg,
            lastGeminiForegroundWallMs = nowWall + 75_000L,
            requireGeminiSource = true,
        )
        assertTrue(partialRes is ReceiptVerifyResult.Verified)
        val pv = partialRes as ReceiptVerifyResult.Verified
        assertEquals("PARTIAL", pv.result)
        assertEquals(cfg.partialPassRewardMin, pv.grantedRewardMin)
        assertEquals(false, pv.completesBlock)

        // Gemini source window relaxed to 5 minutes: 4 minutes old passes, 6 minutes old rejects
        val goodReply = lowScore.replace("SCORE: 20", "SCORE: 75")
        val okWithin5m = ClipboardProtocol.parseAndVerifyPass(
            rawClipboard = goodReply,
            noncePool = pool,
            activeWindowCode = code,
            windowStartedElapsedMs = 1_000L,
            nowElapsedMs = 240_000L,
            nowWall = nowWall + 240_000L,
            day = "2026-12-04",
            ledger = AnchorLedger(),
            config = cfg,
            lastGeminiForegroundWallMs = nowWall, // 4m ago -> allowed
            requireGeminiSource = true,
        )
        assertTrue(okWithin5m is ReceiptVerifyResult.Verified)

        val staleOver5m = ClipboardProtocol.parseAndVerifyPass(
            rawClipboard = goodReply,
            noncePool = pool,
            activeWindowCode = code,
            windowStartedElapsedMs = 1_000L,
            nowElapsedMs = 400_000L,
            nowWall = nowWall + 400_000L,
            day = "2026-12-04",
            ledger = AnchorLedger(),
            config = cfg,
            lastGeminiForegroundWallMs = nowWall, // >5m ago -> rejected
            requireGeminiSource = true,
        )
        assertTrue(staleOver5m is ReceiptVerifyResult.Rejected)
        assertEquals("source_not_gemini", (staleOver5m as ReceiptVerifyResult.Rejected).reason)
    }

    @Test
    fun `parses DFY_PLAN JSON and tolerant KV blocks up to 4 blocks`() {
        val jsonReply = """
            给你排好了今天下午的 2 个执行块：
            【DFY_PLAN】
            {"blocks":[
              {"title":"行测资料分析20题","duration_min":35,"deliverable":"拍纸质答题卡照片","reward_min":15},
              {"title":"申论单一概括题复盘","duration_min":40,"deliverable":"发手写提纲截图","reward_min":20}
            ]}
            【/DFY_PLAN】
        """.trimIndent()
        val parsedJson = ClipboardProtocol.parsePlanBlock(jsonReply)
        assertTrue(parsedJson is PlanParseResult.Parsed)
        val blocks = (parsedJson as PlanParseResult.Parsed).blocks
        assertEquals(2, blocks.size)
        assertEquals("行测资料分析20题", blocks[0].title)
        assertEquals(35, blocks[0].durationMin)
        assertEquals("active", blocks[0].status)
        assertEquals("pending", blocks[1].status)

        val kvReply = """
            [DFY_PLAN]
            TITLE: 刷完40道数量关系
            DURATION_MIN: 45
            DELIVERABLE: 提交错题拍照图
            REWARD_MIN: 18
            ---
            TITLE: 整理错题本到Obsidian
            DURATION_MIN: 25
            DELIVERABLE: 贴出笔记截图
            REWARD_MIN: 10
            [/DFY_PLAN]
        """.trimIndent()
        val parsedKv = ClipboardProtocol.parsePlanBlock(kvReply)
        assertTrue(parsedKv is PlanParseResult.Parsed)
        val kvBlocks = (parsedKv as PlanParseResult.Parsed).blocks
        assertEquals(2, kvBlocks.size)
        assertNotEquals(blocks[0].id, kvBlocks[1].id)
    }
}
