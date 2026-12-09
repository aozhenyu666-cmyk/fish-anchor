package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AgentToolCall
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AgentToolType
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DeepSeekBudgetGuard
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DeepSeekCounselEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.KineticTelemetryCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V170DeepSeekVisionKineticsAndConstitutionalGuardTest {

    private fun resolveProjectRoot(): File {
        val candidates = listOf(File("."), File("app/.."), File("D:/code/fish-anchor"))
        return candidates.first { File(it, "app/src/main/assets/cockpit/app.js").exists() }
    }

    @Test
    fun constitutionalGuard_blocksApiBreakApprovalRuleEditAndBlacklistRemoval() {
        val blockedBreak = DeepSeekCounselEngine.isToolBlockedByConstitution(
            AgentToolCall(tool = AgentToolType.APPROVE_BREAK_PASS, minutes = 15, reason = "帮他放松"),
        )
        assertNotNull(blockedBreak)

        val blockedRule = DeepSeekCounselEngine.isToolBlockedByConstitution(
            AgentToolCall(tool = AgentToolType.UPDATE_GOVERNANCE_RULE, ruleKey = "daily_break_cap", ruleValue = "99"),
        )
        assertNotNull(blockedRule)

        val blockedBlacklistRm = DeepSeekCounselEngine.isToolBlockedByConstitution(
            AgentToolCall(tool = AgentToolType.UPDATE_APP_LIST, appListTarget = "blacklist_remove", packageName = "com.ss.android.ugc.aweme"),
        )
        assertNotNull(blockedBlacklistRm)

        val blockedSafeAdd = DeepSeekCounselEngine.isToolBlockedByConstitution(
            AgentToolCall(tool = AgentToolType.UPDATE_APP_LIST, appListTarget = "safe_add", packageName = "tv.danmaku.bili"),
        )
        assertNotNull(blockedSafeAdd)

        val allowedFragment = DeepSeekCounselEngine.isToolBlockedByConstitution(
            AgentToolCall(tool = AgentToolType.SAVE_MEMORY_OR_FRAGMENT, memoryContent = "记住分母用基期"),
        )
        assertNull(allowedFragment)
    }

    @Test
    fun parsers_enforceClampingVisionSparkQuizAndDigest() {
        // Attempted compliant break request must clamp to reject + 10m
        val negReject = DeepSeekCounselEngine.parseNegotiationOutcome(
            """{"action":"allow_play","anchor12":"刷10分钟B站","minutes":0,"reason":"顺从一下"}""",
            fallbackAnchor = "先翻开资料分析第1页",
        )
        assertEquals("reject", negReject.action)
        assertEquals(10, negReject.minutes)

        val harvest = DeepSeekCounselEngine.parseCompiledHarvest(
            """{"summary":"拆出2块资料分析","weekOneThing":"攻克增长率与基期","deadline72h":"周四核对岗表","breakpoint10s":"P14第1题","slices":[{"title":"P14前5题","durationMin":15,"proofSpec":"交图核验"}]}""",
        )
        assertNotNull(harvest)
        assertEquals(1, harvest!!.slices.size)
        assertEquals("攻克增长率与基期", harvest.weekOneThing)

        val ver = DeepSeekCounselEngine.parseMultimodalVerifyOutcome(
            """{"passed":true,"score":88,"critique":"草稿步骤清晰","followUpQuestion":"","sparkQuiz":{"topic":"基期量","stem":"已知现期与增长率求基期？","options":["现期/(1+r)","现期*(1+r)"],"answer":"A","analysis":"基期=现期/(1+r)"}}""",
            visionUsed = true,
            idSeed = 1001L,
        )
        assertNotNull(ver)
        assertTrue(ver!!.passed)
        assertTrue(ver.visionUsed)
        assertNotNull(ver.sparkQuiz)
        assertEquals("ds_spark_1001", ver.sparkQuiz!!.id)

        val triage = DeepSeekCounselEngine.parseFragmentTriage(
            """{"department":"real_life","isRisk72h":true,"firstStep":"打开招生网查截止时间","cleanSummary":"周四前完成省考缴费"}""",
        )
        assertNotNull(triage)
        assertTrue(triage!!.isRisk72h)

        val digest = DeepSeekCounselEngine.parseHorizonDigest(
            """{"daySummary60":"今日扎实完成8槽","tomorrowFirst10s":"坐桌前直接翻P18第6题","weekWin":"上午未碰手机","weekBlocker":"午后易发呆","weekPlanByDay":{"2026-12-10":"行测2槽"}}""",
        )
        assertNotNull(digest)
        assertEquals("行测2槽", digest!!.weekPlanByDay["2026-12-10"])
    }

    @Test
    fun budgetGuardAndKinetics_computeDeterministicSignals() {
        val now = 1_700_000_000_000L
        assertTrue(DeepSeekBudgetGuard.canDispatch(5, 80, 0, 0L, now).first)
        assertFalse(DeepSeekBudgetGuard.canDispatch(80, 80, 0, 0L, now).first)
        assertFalse(DeepSeekBudgetGuard.canDispatch(5, 80, 3, now + 60_000L, now).first)
        assertTrue(DeepSeekBudgetGuard.estimateMilliCny(400, 120) >= 1)

        val warnSnap = KineticTelemetryCalculator.compute(
            liveOnline = true,
            lastHeartbeatWallMs = now - 80_000L, // 10s left <= 15s
            offlineSec = 0,
            liveGraceSec = 8,
            verifiedSlotsToday = 8,
            dailyTargetSlots = 16,
            breakBankMin = 6,
            latchTimeWallOk = true,
            latchFreshPicOk = true,
            latchDeepSeekReady = true,
            studyMin = 60,
            aiMin = 20,
            greyMin = 10,
            entMin = 10,
            nowMs = now,
        )
        assertEquals(10, warnSnap.liveKeepaliveRemSec)
        assertTrue(warnSnap.liveKeepaliveWarn)
        assertTrue(warnSnap.quotaFluidPct >= 50)
        assertEquals(100, warnSnap.ribbonStudyPct + warnSnap.ribbonAiPct + warnSnap.ribbonGreyPct + warnSnap.ribbonEntPct)
    }

    @Test
    fun staticAudit_v17DeepSeekMultimodalKineticsAndConstitutionalWiring() {
        val root = resolveProjectRoot()
        val agentKt = File(root, "app/src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/service/YumaoApiAgent.kt").readText()
        assertTrue(agentKt.contains("response_format"))
        assertTrue(agentKt.contains("json_object"))
        assertTrue(agentKt.contains("image_url"))
        assertTrue(agentKt.contains("fastExec"))
        assertTrue(agentKt.contains("bgExec"))
        assertTrue(agentKt.contains("isToolBlockedByConstitution"))

        val styles = File(root, "app/src/main/assets/cockpit/styles.css").readText()
        assertTrue(styles.contains("chrono-caliper"))
        assertTrue(styles.contains("fluid-tank"))
        assertTrue(styles.contains("tri-latch"))
        assertTrue(styles.contains("ribbon-24h"))
        assertTrue(styles.contains("compiler-pulse"))

        val html = File(root, "app/src/main/assets/cockpit/index.html").readText()
        assertFalse(html.contains("http://") || html.contains("https://"))

        val mainKt = File(root, "app/src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/ui/MainActivity.kt").readText()
        assertTrue("MainActivity 后台推送必须捕获 Throwable 防止首次冷启动异常闪退", mainKt.contains("catch (t: Throwable)"))

        val horizonKt = File(root, "app/src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/core/HierarchicalHorizonEngine.kt").readText()
        assertFalse("HierarchicalHorizonEngine 不可无保护直接 AnchorJson.parse(json.orEmpty())", horizonKt.contains("AnchorJson.parse(json.orEmpty())"))
    }

    @Test
    fun coldStartNullAndCorruptJsonDecoders_neverThrow() {
        val hh = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HierarchicalHorizonEngine
        assertTrue(hh.decodeQuarterGoals(null).isEmpty())
        assertTrue(hh.decodeQuarterGoals("").isEmpty())
        assertTrue(hh.decodeQuarterGoals("   ").isEmpty())
        assertTrue(hh.decodeQuarterGoals("{corrupt").isEmpty())

        assertTrue(hh.decodeWeekPlans(null).isEmpty())
        assertTrue(hh.decodeWeekPlans("").isEmpty())
        assertTrue(hh.decodeWeekPlans("corrupt").isEmpty())

        assertTrue(hh.decodeDayJournals(null).isEmpty())
        assertTrue(hh.decodeDayJournals("").isEmpty())
        assertTrue(hh.decodeDayJournals("corrupt").isEmpty())

        assertNull(DeepSeekCounselEngine.decodeCompiledHarvest(null))
        assertNull(DeepSeekCounselEngine.decodeCompiledHarvest(""))
        assertNull(DeepSeekCounselEngine.decodeCompiledHarvest("{corrupt"))
    }
}
