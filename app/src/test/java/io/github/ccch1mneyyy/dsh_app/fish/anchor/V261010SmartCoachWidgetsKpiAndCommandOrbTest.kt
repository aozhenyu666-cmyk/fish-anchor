package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AgentProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AgentToolType
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AggregatedNotifItem
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CoachWidgetCard
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CoachWidgetEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CoachWidgetKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DailyKpiAndVaultEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DailyKpiSnapshot
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EnergyMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.IntelPriority
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TailscaleBridgeProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.VaultInterrogationCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V261010SmartCoachWidgetsKpiAndCommandOrbTest {
    private fun resolveAppDir(): File {
        val candidates = listOf(File("app"), File("../app"), File("."))
        return candidates.first { File(it, "src/main/assets/aicoach/index.html").exists() }
    }

    @Test
    fun dailyKpiSnapshotAndVaultInterrogationSelectionWork() {
        val snap = DailyKpiSnapshot(
            day = "2026-12-17",
            resumesSent = 0,
            resumesTarget = 5,
            studyMin = 60,
            studyTargetMin = 120,
            questionsSolved = 15,
            questionsTarget = 30,
            liveMin = 30,
            liveTargetMin = 60,
            microPingsDone = 2,
        )
        assertTrue(snap.completionScorePct() in 30..45)
        assertTrue(snap.weakestGapLabel(16).contains("投递简历 0/5"))

        val roundtrip = DailyKpiAndVaultEngine.decodeVaultCards(
            DailyKpiAndVaultEngine.encodeVaultCards(DailyKpiAndVaultEngine.DEFAULT_VAULT_CARDS),
        )
        assertEquals(DailyKpiAndVaultEngine.DEFAULT_VAULT_CARDS.size, roundtrip.size)

        val cardIntel = DailyKpiAndVaultEngine.pickInterrogationCard(
            syncedCards = roundtrip,
            kpi = snap,
            openRealTaskTitle = "母亲社保核验",
            unreadHighIntelSummary = "BOSS直聘-张HR：明天能来面一面吗",
            recentMistakeStem = "",
            hourOfDay = 16,
            seed = 1L,
        )
        assertEquals("intel_high", cardIntel.tag)
        assertTrue(cardIntel.question.contains("张HR"))

        val cardGap = DailyKpiAndVaultEngine.pickInterrogationCard(
            syncedCards = roundtrip,
            kpi = snap,
            openRealTaskTitle = "",
            unreadHighIntelSummary = "",
            recentMistakeStem = "",
            hourOfDay = 15,
            seed = 2L,
        )
        assertEquals("kpi_gap", cardGap.tag)
        assertTrue(cardGap.question.contains("15:00"))
    }

    @Test
    fun coachWidgetEngineRoundtripsAllSixKindsAndBuildsSmartTurns() {
        val kpi = DailyKpiSnapshot("2026-12-17", 1, 5, 45, 120, 10, 30, 20, 60)
        val raw = listOf(
            CoachWidgetCard(CoachWidgetKind.VAULT_INTERROGATION, "w1", "标题1", source = "03_Thinking_Models", prompt = "问一句", options = listOf("答A", "答B")),
            CoachWidgetCard(CoachWidgetKind.KPI_TRACKER, "w2", "KPI", kpiJson = kpi.toMap()),
            CoachWidgetCard(CoachWidgetKind.ACTION_SLICE, "w3", "切片", sliceTitle = "BOSS投2家", durationMin = 15, channelCode = "job_hunt"),
            CoachWidgetCard(CoachWidgetKind.CHOICE_GATE, "w4", "选择", options = listOf("A", "B")),
        )
        val encoded = CoachWidgetEngine.encodeWidgets(raw)
        val decoded = CoachWidgetEngine.decodeWidgets(encoded)
        assertEquals(CoachWidgetEngine.MAX_WIDGETS_PER_MSG, decoded.size)
        assertEquals(CoachWidgetKind.VAULT_INTERROGATION, decoded[0].kind)
        assertEquals(CoachWidgetKind.KPI_TRACKER, decoded[1].kind)
        assertEquals(CoachWidgetKind.ACTION_SLICE, decoded[2].kind)

        val intel = AggregatedNotifItem(
            id = "n1",
            pkg = "com.hpbr.bosszhipin",
            appLabel = "BOSS直聘",
            sender = "李HR",
            body = "约周四下午复试",
            priority = IntelPriority.HIGH,
            matchReason = "BOSS求职",
            receivedWallMs = 1000L,
        )
        val (openMsg, openWidgets) = CoachWidgetEngine.buildProactiveOpeningTurn(
            kpi = kpi,
            vaultCard = DailyKpiAndVaultEngine.DEFAULT_VAULT_CARDS.first(),
            topIntel = intel,
            topSliceTitle = "投递简历",
            hourOfDay = 17,
        )
        assertTrue(openMsg.contains("知识库质询方框"))
        assertTrue(openWidgets.any { it.kind == CoachWidgetKind.VAULT_INTERROGATION })
        assertTrue(openWidgets.any { it.kind == CoachWidgetKind.KPI_TRACKER })
        assertTrue(openWidgets.any { it.kind == CoachWidgetKind.INTEL_TRIAGE })

        val (offMsg, offWidgets) = CoachWidgetEngine.buildOfflineSmartReply(
            userText = "我今天一点都不想动，感觉快挺不住了",
            kpi = kpi,
            vaultCard = DailyKpiAndVaultEngine.DEFAULT_VAULT_CARDS.first(),
            topIntel = null,
            topSliceTitle = "资料分析第1页",
            apiErrorHint = "401 model_api_key_required",
            hourOfDay = 17,
        )
        assertTrue(offMsg.contains("401"))
        assertTrue(offWidgets.any { it.kind == CoachWidgetKind.LIVE_HANDOFF })

        val slices = CoachWidgetEngine.buildDeterministicSmartSlices(
            kpi = kpi,
            highIntel = listOf(intel),
            openRealTasks = listOf("[明天] 确认社保回执"),
            existingOpenTitles = listOf("旧任务"),
            hourOfDay = 17,
        )
        assertEquals(3, slices.size)
        assertTrue(slices.first().first.contains("BOSS直聘"))
    }

    @Test
    fun agentProtocolParsesWidgetsAndLogKpiTool() {
        val sampleJson = """
            {
              "reply": "今日投递为0，先回这1问。",
              "moodTag": "知识库质询",
              "toolCalls": [
                {"tool":"LOG_DAILY_KPI","kpiKind":"resumes","kpiDelta":1,"kpiNote":"投某后端岗"}
              ],
              "widgets": [
                {"kind":"vault_interrogation","title":"高成本信号","source":"03_Thinking_Models","prompt":"今天投了哪家？","options":["现在投BOSS"]}
              ]
            }
        """.trimIndent()
        val dec = AgentProtocol.parseAgentDecision(sampleJson)
        assertNotNull(dec)
        assertEquals(AgentToolType.LOG_DAILY_KPI, dec!!.toolCalls.first().tool)
        assertEquals("resumes", dec.toolCalls.first().kpiKind)
        assertEquals(1, dec.widgets.size)
        assertEquals(CoachWidgetKind.VAULT_INTERROGATION, dec.widgets.first().kind)

        val sysPrompt = AgentProtocol.buildAgentSystemPrompt(
            campaignSummary = "test",
            energyMode = EnergyMode.NORMAL_SPRINT,
            usageReport = "study 30m",
            rulesListText = "cap=3",
            recentMemoriesText = "none",
            kpiBrief = "投递 0/5",
            vaultContext = "IF-THEN 铁律",
            intelSummary = "BOSS-张HR",
        )
        assertTrue(sysPrompt.contains("今日硬指标仪表"))
        assertTrue(sysPrompt.contains("知识库/Obsidian 质询素材"))
        assertTrue(sysPrompt.contains("高优微信/BOSS 情报"))

        val syncJson = """
            {"ok":true,"vault_brief":{"brief_line":"同步ok","interrogation_cards":[{"id":"c1","source":"06_Decision_Ledger/r1","title":"复盘","excerpt":"摘要","question":"补救动作?"}]}}
        """.trimIndent()
        val inbound = TailscaleBridgeProtocol.parseInboundSyncResponse(syncJson, 1000L)
        assertTrue(inbound.vaultInterrogationCardsJson.contains("补救动作"))
    }

    @Test
    fun assetsAndActivitiesExposeWidgetsKpiBentoAndCommandOrbOffline() {
        val appDir = resolveAppDir()
        val assets = File(appDir, "src/main/assets")

        val aiHtml = File(assets, "aicoach/index.html").readText()
        val aiJs = File(assets, "aicoach/aicoach.js").readText()
        val aiCss = File(assets, "aicoach/aicoach.css").readText()
        assertFalse(aiHtml.contains("http://"))
        assertFalse(aiHtml.contains("https://"))
        assertTrue(aiHtml.contains("proactiveAskBtn"))
        assertTrue(aiJs.contains("renderMessageWidgets"))
        assertTrue(aiJs.contains("submitVaultWidget"))
        assertTrue(aiCss.contains("coss-widget-frame"))

        val sanHtml = File(assets, "sanctuary/index.html").readText()
        val sanJs = File(assets, "sanctuary/sanctuary.js").readText()
        assertFalse(sanHtml.contains("http://"))
        assertFalse(sanHtml.contains("https://"))
        assertTrue(sanHtml.contains("dailyKpiBentoCard"))
        assertTrue(sanHtml.contains("commandOrbBtn"))
        assertTrue(sanJs.contains("onOpenCommandOrb"))
        assertTrue(sanJs.contains("onLogDailyKpi"))

        val phHtml = File(assets, "planninghub/index.html").readText()
        val phJs = File(assets, "planninghub/planninghub.js").readText()
        assertFalse(phHtml.contains("http://"))
        assertFalse(phHtml.contains("https://"))
        assertTrue(phHtml.contains("phAiReplanBtn"))
        assertTrue(phHtml.contains("ph-command-orb"))
        assertTrue(phJs.contains("onRequestAiSmartReplan"))
        assertTrue(phJs.contains("onHubLogKpi"))

        val javaUi = File(appDir, "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/ui")
        assertTrue(File(javaUi, "ApiCoachActivity.kt").readText().contains("submitVaultAnswerFromWidget"))
        assertTrue(File(javaUi, "FocusSanctuaryActivity.kt").readText().contains("openAiCoachStudio"))
        assertTrue(File(javaUi, "PlanningIntelHubActivity.kt").readText().contains("requestAiSmartReplan"))

        val serverPy = File("D:\\code\\brain-mcp\\server.py")
        if (serverPy.exists()) {
            val pyTxt = serverPy.readText()
            assertTrue(pyTxt.contains("/api/vault/interrogate"))
            assertTrue(pyTxt.contains("_build_vault_interrogation_cards"))
        }
    }
}
