package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.*
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.A11ySelfHealer
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService
import org.junit.Assert.*
import org.junit.Test

class V274OrganIntegrationTest {

    @Test
    fun t1_lowBatteryProducesRestSuggestionNotHardPush() {
        val nudge = ContextNudgeEngine.evaluate(
            SensorSnapshot(idleMinInStudy = 25, batteryPct = 12, isCharging = false, topMainlineTitle = "找工作"),
            CoreMemoryBlock(),
        )
        assertEquals("LOW_BATTERY", nudge.kind)
        assertTrue(nudge.observation.contains("12%"))
        assertTrue(nudge.stepLabel.contains("充电"))
    }

    @Test
    fun t2_selfHealerScriptAndAntiTamperGuard() {
        val script = A11ySelfHealer.buildPermanentSelfHealGrantScript("io.test.app", "io.test.app/.AnchorA11yService")
        assertTrue(script.contains("WRITE_SECURE_SETTINGS"))
        assertTrue(script.contains("enabled_accessibility_services"))
        assertTrue(script.contains("accessibility_enabled 1"))

        val updated = A11ySelfHealer.buildUpdatedEnabledServicesList(
            "com.other/.Svc:io.test.app/.AnchorA11yService",
            "io.test.app/.AnchorA11yService",
            "io.test.app/.AnchorA11yService",
            enable = false,
        )
        assertEquals("com.other/.Svc", updated)

        assertTrue(AnchorA11yService.isSettingsTamperTarget("com.android.settings", listOf("应用信息 伴生", "强行停止", "卸载"), maintenanceWindowActive = false))
        assertFalse(AnchorA11yService.isSettingsTamperTarget("com.android.settings", listOf("应用信息 伴生", "强行停止"), maintenanceWindowActive = true))
        assertFalse(AnchorA11yService.isSettingsTamperTarget("com.tencent.mm", listOf("伴生", "强行停止"), maintenanceWindowActive = false))
    }

    @Test
    fun t3_geminiBridgeParserFiltersUiNoiseAndExtractsConclusion() {
        val raw = """
            Gemini
            共享屏幕
            14:22
            先把简历项目一量化指标补齐，再投递 5 份后端岗位。
            复制
            点赞
        """.trimIndent()
        val parsed = GeminiBridgeParser.extractLatestNaturalReply(raw)
        assertNotNull(parsed)
        assertTrue(parsed!!.summary.contains("量化指标"))
        assertFalse(parsed.summary.contains("共享屏幕"))
        assertFalse(parsed.summary.contains("复制"))
    }

    @Test
    fun t4_legoSchedulerQuotaAndSingleReadyStepChain() {
        val q3 = LegoBlockScheduler.computeQuota(2, 3)
        assertEquals("残血", q3.tierLabel)
        assertEquals(1, q3.unlockedPasses)
        assertEquals(2, q3.slotsUntilNextPass)

        val steps = LegoBlockScheduler.parseLadder("", "改项目一量化")
        assertEquals(1, steps.count { it.state == "ready" })

        val chain = LegoBlockScheduler.normalizeSingleReady(
            listOf(StepNode("1", "锁岗位", "done"), StepNode("2", "改简历", "ready"), StepNode("3", "投递", "ready")),
        )
        assertEquals(1, chain.count { it.state == "ready" })
        assertEquals("2", LegoBlockScheduler.currentReadyStep(chain)?.id)

        val advanced = LegoBlockScheduler.advanceCurrentStep(chain)
        assertEquals("3", LegoBlockScheduler.currentReadyStep(advanced)?.id)

        val micro = LegoBlockScheduler.prependMicroStep(advanced, "挑错：只改第一行")
        assertEquals("挑错：只改第一行", LegoBlockScheduler.currentReadyStep(micro)?.title)
    }

    @Test
    fun t5_contextNudgeSilentAndThreePartDiagnostic() {
        val silent = ContextNudgeEngine.evaluate(
            SensorSnapshot(greySwitchCount45m = 1, idleMinInStudy = 3, topMainlineIdleDays = 0.2, completedSlotsToday = 2, targetSlotsToday = 6),
            CoreMemoryBlock(),
        )
        assertEquals("SILENT", silent.kind)

        val nudge = ContextNudgeEngine.evaluate(
            SensorSnapshot(greySwitchCount45m = 9, idleMinInStudy = 4, completedSlotsToday = 0, targetSlotsToday = 3, topMainlineTitle = "找工作", topMainlineNextStep = "挑1份JD"),
            CoreMemoryBlock(goal = listOf("30天拿真实面试")),
        )
        assertEquals("NUDGE", nudge.kind)
        assertTrue(nudge.observation.contains("9"))
        assertTrue(nudge.goal.contains("面试"))
        assertTrue(nudge.stepLabel.contains("3m"))
    }

    @Test
    fun t6_coreMemoryReplaceAnd30LineCap() {
        val many = (1..18).map { "规则 $it" }
        val b = CoreMemoryBlock.replaceSlot(CoreMemoryBlock(), "human", many)
        assertEquals(10, b.human.size)
        val full = CoreMemoryBlock.clamp(CoreMemoryBlock((1..12).map { "h$it" }, (1..12).map { "g$it" }, (1..12).map { "p$it" }))
        assertTrue(full.totalLines <= 30)
    }

    @Test
    fun t7_whitelistPurgedLegacyCivilServiceApps() {
        val white = ProtectedAppPolicy.DEFAULT_L1_STUDY_TOOLS
        assertTrue(white.contains("com.hpbr.bosszhipin"))
        assertTrue(white.contains("md.obsidian"))
        assertFalse(white.any { it.contains("fenbi") || it.contains("huatu") || it.contains("wps") || it.contains("anki") })
    }

    @Test
    fun t8_globalFuzzySearchRanksExactAndSubsequence() {
        val docs = GlobalFuzzySearchEngine.STATIC_SETTINGS_DOCS + listOf(
            SearchDoc("m1", "MATTER", "找工作主线", "改简历项目一量化成果", "matter", "m1"),
            SearchDoc("f1", "FRAGMENT", "面试复盘线索", "系统设计缺少限流指标", "matter", "m1"),
        )
        val r1 = GlobalFuzzySearchEngine.search("无障碍", docs)
        assertTrue(r1.isNotEmpty())
        assertTrue(r1.first().doc.routeTarget == "sheetPerms")

        val r2 = GlobalFuzzySearchEngine.search("简历 量化", docs)
        assertEquals("m1", r2.first().doc.id)

        val r3 = GlobalFuzzySearchEngine.search("冥想", docs)
        assertTrue(r3.any { it.doc.routeTarget == "sheetMeditate" })

        val r4 = GlobalFuzzySearchEngine.search("限指", docs)
        assertTrue(r4.any { it.doc.id == "f1" })
    }
}
