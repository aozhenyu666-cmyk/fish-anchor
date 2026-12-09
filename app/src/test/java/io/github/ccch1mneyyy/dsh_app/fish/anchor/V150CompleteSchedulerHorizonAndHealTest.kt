package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AgentProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ArchiveLogFormatter
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CatchUpStrategyKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchLogRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchOutcome
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiBridgeParser
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LegoBlockSchedulerEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MultiHorizonDagEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PlanSliceRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.A11ySelfHealer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V150CompleteSchedulerHorizonAndHealTest {

    @Test
    fun `space-separated 09_19 real log parses all fields and 09_32 template echo is strictly rejected`() {
        val log0919 = "模式=低阻破冰 放行=无(纯纸笔) 焦点=做资料分析P14前5题 拉回=15 验收=P14第1篇前5题的时间主体圈完、答案选出来了吗？"
        val parsed = GeminiBridgeParser.parseDispatchOrder(log0919, 1_765_400_000_000L)
        assertNotNull(parsed)
        assertEquals("低阻破冰", parsed!!.mode)
        assertEquals(0, parsed.allowMinutes)
        assertEquals("", parsed.allowAppQuery)
        assertEquals("做资料分析P14前5题", parsed.focusAnchor12)
        assertEquals(15, parsed.pullbackAfterMin)
        assertTrue(parsed.verifyQuestion.contains("时间主体圈完"))

        // 09:32 bug: prompt template at top must not poison directive, while bottom real directive wins
        val mixed0932 = """
            【语锚指令】动作=记账 | 题数=+0 | 口诀=核心避坑结论或新动作
            好的，收到你的手写稿！
            【语锚指令】动作=记账 | 题数=+5 | 口诀=基期比重差公式先看现期比重和增长率差号
        """.trimIndent()
        val dir = AgentProtocol.parseYumaoDirective(mixed0932)
        assertNotNull(dir)
        assertEquals(5, dir!!.deltaUnits)
        assertTrue(dir.mistakeTip.contains("基期比重差公式"))

        val templateOnly = "【语锚指令】动作=记账 | 题数=+0 | 口诀=核心避坑结论或新动作"
        assertNull(AgentProtocol.parseYumaoDirective(templateOnly))

        // 3s Smart Import draft handles both structured and natural text
        val natDraft = GeminiBridgeParser.draftSmartImport("没问题，先打开粉笔刷 15 分钟资料分析第3组，做完说说哪题算错？")
        assertEquals("natural_reply", natDraft.sourceKind)
        assertEquals(15, natDraft.pullbackMin)
        assertTrue(natDraft.verifyQuestion.contains("哪题算错"))
    }

    @Test
    fun `flexible 15 to 25 lego scheduler stepped vault lock and bujo migration work accurately`() {
        // 16-slot target with step=3 unlocks pass at 3, 6, ...
        val lockedAt2 = LegoBlockSchedulerEngine.evaluateFlexibleSlotVaultGate(
            verifiedSlotsToday = 2,
            dailyTargetSlots = 16,
            slotsPerPass = 3,
            withdrawsUsedToday = 0,
            bankBalanceMin = 15,
        )
        assertFalse(lockedAt2.canWithdraw)
        assertEquals(1, lockedAt2.slotsUntilNextPass)
        assertEquals(16, lockedAt2.matrixCells.size)

        val unlockedAt3 = LegoBlockSchedulerEngine.evaluateFlexibleSlotVaultGate(
            verifiedSlotsToday = 3,
            dailyTargetSlots = 16,
            slotsPerPass = 3,
            withdrawsUsedToday = 0,
            bankBalanceMin = 15,
        )
        assertTrue(unlockedAt3.canWithdraw)
        assertEquals(1, unlockedAt3.remainingPasses)

        // Append 2-slot brick -> appends two 15m PlanSliceRows
        val brick = LegoBlockSchedulerEngine.DEFAULT_BRICKS.first { it.slotsCount == 2 }
        val q = LegoBlockSchedulerEngine.appendBrickToQueue(emptyList(), brick, "2026-12-09", 1000L)
        assertEquals(2, q.size)
        assertEquals(15, q[0].durationMin)
        assertEquals(15, q[1].durationMin)

        // Bujo migration: downscale & keep top 2
        val extra = q + PlanSliceRow("s3", "2026-12-09", "第三块", 25, status = "open")
        val downscaled = LegoBlockSchedulerEngine.migrateUnfinishedSlices(extra, "downscale", "2026-12-10")
        assertEquals(3, downscaled.size)
        assertTrue(downscaled.all { it.durationMin == 10 && it.title.startsWith("[微步10m]") && it.day == "2026-12-10" })

        val kept2 = LegoBlockSchedulerEngine.migrateUnfinishedSlices(extra, "drop_done_keep_top2", "2026-12-09")
        assertEquals(2, kept2.size)
    }

    @Test
    fun `nexttodo dag multi-horizon engine advances milestones, forecasts pace, and builds calendar heatmap`() {
        val today = "2026-12-09"
        val tracks = MultiHorizonDagEngine.defaultTracks(today)
        val mainTrack = tracks.first()
        assertEquals("ready", mainTrack.milestones[0].status)
        assertEquals("waiting", mainTrack.milestones[1].status)

        // Advance remaining 12 slots on first milestone (18+12=30) -> unlocks milestone 2 as READY
        val updated = MultiHorizonDagEngine.advanceTrackAndDagSlot(tracks, mainTrack.id, deltaSlots = 12, newBreakpoint10s = "完成资料分析进入言语")
        val postMain = updated.first()
        assertEquals("done", postMain.milestones[0].status)
        assertEquals("ready", postMain.milestones[1].status)
        assertEquals("waiting", postMain.milestones[2].status)
        assertEquals("完成资料分析进入言语", postMain.lastBreakpoint10s)

        // Empirical forecast with slow 7d pace (7 slots in 7 days = 1.0/day vs high demand) flags lag
        val lagFc = MultiHorizonDagEngine.forecastTrack(postMain, recent7dVerifiedSlots = 7, todayDateStr = today)
        assertEquals("red_lag", lagFc.statusCode)
        assertTrue(lagFc.slipDays > 0)

        // Flexible adjustments: shift deadline +7d and trim target -10
        val relaxed = MultiHorizonDagEngine.adjustTrackFlexibly(updated, postMain.id, deltaTargetSlots = -10, shiftDeadlineDays = 7)
        assertEquals(80, relaxed.first().totalTargetSlots)
        assertEquals("2026-12-30", relaxed.first().deadlineDate)

        // Catch-up GEMINI brief generation & spread-7d
        val trimRes = MultiHorizonDagEngine.applyCatchUpStrategy(relaxed, postMain.id, CatchUpStrategyKind.TRIM_WITH_GEMINI, 7, today)
        assertTrue(trimRes.geminiBrief.contains("10 秒断点"))
        assertTrue(trimRes.geminiBrief.contains("NextTodo 当前唯一步骤"))

        // 12-month & 28-day heatmap summary
        val cal = MultiHorizonDagEngine.buildMonthlyAndHeatmapSummary(
            yearStr = "2026",
            todayDateStr = today,
            slotsByDay = mapOf("2026-12-09" to 16, "2026-12-08" to 6, "2026-11-20" to 10),
            annualTargetSlots = 1800,
        )
        assertEquals(32, cal.yearDoneSlots)
        assertEquals(22, cal.monthlySlots[11]) // December (16 + 6)
        assertEquals(10, cal.monthlySlots[10]) // November
        assertEquals(28, cal.recent28dCells.size)
        assertEquals(4, cal.recent28dCells.last().second) // 16 slots -> max level 4
    }

    @Test
    fun `archive formatter translates logs into chinese folded days and keeps fragments pure`() {
        assertFalse(ArchiveLogFormatter.isPureUserFragment("⚠️ 手动关断 Gemini Live（10m 内第 2 次）", "fragment"))
        assertFalse(ArchiveLogFormatter.isPureUserFragment("防误锁熔断已触发（暂停 60s）", "fragment"))
        assertTrue(ArchiveLogFormatter.isPureUserFragment("周四下午要核对省考准考证打印时间", "fragment"))

        val rows = listOf(
            DispatchLogRow(1L, "2026-12-09", "focus_lock", "资料分析15m", DispatchOutcome.COMPLETED, 900, 5, "到点完工", 1_765_400_000_000L),
            DispatchLogRow(2L, "2026-12-09", "gemini_harvest", "低阻破冰", DispatchOutcome.COMPLETED, 0, 0, "收割生效", 1_765_400_060_000L),
            DispatchLogRow(3L, "2026-12-09", "cognitive_popup", "盲区扫描", DispatchOutcome.PENALIZED, 0, -5, "连续2次逃避", 1_765_400_120_000L),
        )
        val groups = ArchiveLogFormatter.groupAndFoldByDay(rows)
        assertEquals(1, groups.size)
        assertEquals("切片 1 · Gemini 1 · 审计 1 · 净变动 +0m", groups[0].summaryHeader)
        assertEquals("已完工", groups[0].items[0].badgeLabel)
        assertEquals("违约扣款", groups[0].items[2].badgeLabel)
    }

    @Test
    fun `a11y self-healer preserves other services and manifest declares secure write permission`() {
        val other = "com.google.android.marvin.talkback/.TalkBackService"
        val selfFlat = "io.github.ccch1mneyyy.dsh_app.fish.anchor/io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService"
        val selfShort = "io.github.ccch1mneyyy.dsh_app.fish.anchor/.service.AnchorA11yService"

        val disabled = A11ySelfHealer.buildUpdatedEnabledServicesList("$other:$selfShort", selfFlat, selfShort, enable = false)
        assertEquals(other, disabled)

        val reEnabled = A11ySelfHealer.buildUpdatedEnabledServicesList(disabled, selfFlat, selfShort, enable = true)
        assertEquals("$other:$selfFlat", reEnabled)

        val script = A11ySelfHealer.buildPermanentSelfHealGrantScript("io.github.ccch1mneyyy.dsh_app.fish.anchor")
        assertTrue(script.contains("WRITE_SECURE_SETTINGS"))
        assertTrue(script.contains("ACCESS_RESTRICTED_SETTINGS"))

        val moduleRoot = listOf(File("app"), File(".")).first { File(it, "src/main/AndroidManifest.xml").exists() }
        val manifest = File(moduleRoot, "src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("android.permission.WRITE_SECURE_SETTINGS"))

        val a11ySrc = File(moduleRoot, "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/service/AnchorA11yService.kt").readText()
        assertTrue(a11ySrc.contains("TYPE_WINDOW_CONTENT_CHANGED"))
        assertTrue(a11ySrc.contains("ArbiterRuntimeCache"))

        val gateSrc = File(moduleRoot, "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/ui/LiveEnforcerGateActivity.kt").readText()
        assertTrue(gateSrc.contains("MODE_A11Y_REPAIR_REQUIRED"))
        assertTrue(gateSrc.contains("MODE_IDLE_ICEBREAKER"))
        assertFalse(gateSrc.contains("加入白名单"))
    }
}
