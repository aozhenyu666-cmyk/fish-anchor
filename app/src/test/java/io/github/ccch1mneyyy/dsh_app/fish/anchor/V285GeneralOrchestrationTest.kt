package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.bio.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/**
 * v28.5 General Orchestration Core Verification Suite.
 * Zero business-specific hardcoding: tests universal dossier triage,
 * constraint-aware tactical scheduling, targeted Gemini distillation & reality-check auditing.
 */
class V285GeneralOrchestrationTest {
    private fun appDir(): File =
        listOf(File("app"), File(".")).first { File(it, "src/main/AndroidManifest.xml").exists() }

    private fun srcRoot(): File =
        File(appDir(), "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor")

    @Test
    fun dossierTriageClassifiesCluesAndRoundTripsJson() {
        val nodes = listOf(
            ProcessNode("p1", "核验外部协议条款", ProcessState.READY, exitProofSpec = "拿到对方书面确认"),
            ProcessNode("p2", "整理年度资料归档", ProcessState.READY, exitProofSpec = "完成目录清单"),
        )

        val f1 = CaseDossierEngine.triageAndMergeLocal("核验外部协议条款时发现第三条限制已确认", nodes)
        assertEquals("p1", f1.matchedProcessId)
        assertEquals("FACT", f1.category)
        assertEquals(1, f1.updatedDossier.knownFacts.size)

        val f2 = CaseDossierEngine.triageAndMergeLocal("这个条款到底是否影响后续续约？待查", listOf(nodes[0].copy(dossierJson = f1.updatedDossier.toJson())), "p1")
        assertEquals("UNKNOWN", f2.category)
        assertEquals(1, f2.updatedDossier.openUnknowns.size)

        val f3 = CaseDossierEngine.triageAndMergeLocal("上次走邮件申诉的路走不通，被拒了", listOf(nodes[0].copy(dossierJson = f2.updatedDossier.toJson())), "p1")
        assertEquals("FAILED_PATH", f3.category)
        assertEquals(1, f3.updatedDossier.failedPaths.size)

        val f4 = CaseDossierEngine.triageAndMergeLocal("已发信息等对方负责人回复", listOf(nodes[0].copy(dossierJson = f3.updatedDossier.toJson())), "p1")
        assertEquals("WAITING", f4.category)
        assertTrue(f4.detectedWaitingFor.isNotBlank())

        val rt = CaseDossier.fromJson(f4.updatedDossier.toJson())
        assertEquals(1, rt.knownFacts.size)
        assertEquals(1, rt.openUnknowns.size)
        assertEquals(1, rt.failedPaths.size)
        assertEquals(1, rt.nextCheckpoints.size)
        val summary = rt.toCompactPromptSummary(420)
        assertTrue(summary.contains("已知事实") && summary.contains("待破黑盒") && summary.contains("已排死路"))

        val distill = CaseDossierEngine.parseDossierDistillJson(
            """{"known_facts":["事实A"],"open_unknowns":["未知B"],"failed_paths":["死路C"],"next_checkpoints":["核验D"],"waiting_for":"对方","window_rule":"WORKDAY_DAY","context_tag":"PHONE_CALL"}""",
            rt,
            1000L,
        )
        assertTrue(distill.ok)
        assertEquals("WORKDAY_DAY", distill.windowRule)
        assertEquals("PHONE_CALL", distill.contextTag)
        assertEquals("对方", distill.waitingFor)
    }

    @Test
    fun constraintAwareSchedulerDefersWrongWindowContextAndDetectsOverdueFollowUps() {
        val now = 1_700_000_000_000L
        val nodes = listOf(
            ProcessNode("wday", "工作日白天电话核验", ProcessState.READY, energyCost = 2, windowRule = TimeWindowRule.WORKDAY_DAY, exitProofSpec = "拿到回执"),
            ProcessNode("desk", "桌前深度整理文档", ProcessState.RUNNING, energyCost = 2, contextTag = ContextTag.DESK_PC, exitProofSpec = "输出目录"),
            ProcessNode("wait_ok", "已发问询等回复", ProcessState.WAITING_RECEIPT, waitingFor = "对接人", followUpAtMs = now + 3_600_000L, exitProofSpec = "收到回复"),
            ProcessNode("wait_due", "超期未回复待催办", ProcessState.WAITING_RECEIPT, waitingFor = "经办人", followUpAtMs = now - 3_600_000L, exitProofSpec = "催办留痕"),
            ProcessNode("no_info", "信息空白待侦察", ProcessState.READY, energyCost = 1, exitProofSpec = ""),
        )

        val overdue = ProcessSchedulerEngine.detectOverdueFollowUps(nodes, now)
        assertEquals(listOf("wait_due"), overdue.map { it.id })

        // Evening (21:00) on a weekday, indoors
        val eveningBrief = ProcessSchedulerEngine.buildTacticalBriefing(nodes, dailyBudget = 4, nowMs = now, hourOfDay = 21, isWeekend = false, isOutdoorNow = false, avgDailyDone7d = 2.0)
        assertEquals(listOf("wait_due"), eveningBrief.overdueFollowUps.map { it.id })
        assertTrue(eveningBrief.nowExecutable.any { it.id == "desk" })
        assertTrue("WORKDAY_DAY task must be deferred at 21:00", eveningBrief.deferredWithReasons.any { it.id == "wday" && it.reason.contains("工作日白天") })
        assertTrue("Active waiting-for task must NOT consume active focus slot", eveningBrief.deferredWithReasons.any { it.id == "wait_ok" && it.reason.contains("暂不占今日槽") })
        assertTrue(eveningBrief.missingInfoAlerts.any { it.id == "no_info" })

        // Outdoor mode must defer DESK_PC
        val outdoorBrief = ProcessSchedulerEngine.buildTacticalBriefing(nodes, dailyBudget = 4, nowMs = now, hourOfDay = 14, isWeekend = false, isOutdoorNow = true, avgDailyDone7d = 2.0)
        assertTrue("DESK_PC task must be deferred outdoors", outdoorBrief.deferredWithReasons.any { it.id == "desk" && it.reason.contains("桌前专注") })
    }

    @Test
    fun targetedGeminiTicketsRichReturnParsingAndRealityCheckAuditor() {
        val dos = CaseDossier(
            knownFacts = listOf("已确认基础条件A"),
            openUnknowns = listOf("边界条件B是否成立"),
            failedPaths = listOf("路径C已被拒绝"),
        )
        val tk = GeminiHandoffBridge.buildOutboundTicket(
            activeBoardMd = "# 当前活战局",
            recentTurns = listOf("我：卡住了"),
            knownFacts = emptyList(),
            unknowns = emptyList(),
            exitProofSpec = "拿到明确书面回复",
            usageSummary = "学习20m",
            obsidianHits = emptyList(),
            focusedQuestion = "",
            ticketId = "TK-8888",
            targetProcessTitle = "核心测试事务",
            mode = GeminiTicketMode.DECOMPOSE_CHAOS,
            dossier = dos,
        )
        assertTrue(tk.payload.contains("乱麻拆解单"))
        assertTrue(tk.payload.contains("已排除死路（勿重复建议）：路径C已被拒绝"))
        assertTrue(tk.payload.contains("已确认基础条件A"))

        val rich = GeminiHandoffBridge.parseRichReturn(
            rawText = "[回传尾标 #TK-8888]\n结论：先做最小验证\n风险：别忽略前置条件",
            distilledJson = """{"conclusion":"先验最小分支","new_facts":["事实1","事实2"],"remaining_unknowns":["待核项"],"risks":["容易忽略时限"],"proof_needed":"截图或邮件","candidate_steps":[{"title":"步1","window_rule":"WORKDAY_DAY","energy_cost":2,"exit_proof_spec":"回执1"},{"title":"步2","energy_cost":2,"exit_proof_spec":"回执2"},{"title":"步3","energy_cost":2,"exit_proof_spec":"回执3"},{"title":"步4","energy_cost":2,"exit_proof_spec":"回执4"}]}""",
        )
        assertEquals("TK-8888", rich.ticketId)
        assertEquals("先验最小分支", rich.conclusion)
        assertEquals(2, rich.newFacts.size)
        assertEquals(4, rich.candidateSteps.size)
        assertEquals(1, rich.risks.size)

        val audit = RealityCheckAuditor.auditGeminiProposal(rich.candidateSteps, activeProcessCount = 3, remainingEnergyBudget = 3, avgDailyDone7d = 1.0)
        assertTrue("4 steps totaling 8 energy with 1.0 avgDailyDone7d MUST trigger overloaded warning", audit.overloaded)
        assertTrue(audit.riskFlags.size >= 2)
        assertTrue("Reality auditor must trim bloated proposal to <= 2 steps", audit.trimmedSteps.size in 1..2)
        assertTrue(audit.critiqueSummary.contains("反审预警"))
    }

    @Test
    fun dbMigrationUiContractAndBridgeComplete() {
        val dbSrc = File(srcRoot(), "data/CognitiveCoreDb.kt").readText(Charsets.UTF_8)
        assertTrue("DB_VERSION must remain 2 with idempotent ALTER TABLE migration", dbSrc.contains("DB_VERSION = 2") && dbSrc.contains("ensureProcessBoardV285Columns"))
        listOf("window_rule", "context_tag", "waiting_for", "follow_up_at_ms", "dossier_json").forEach { col ->
            assertTrue("CognitiveCoreDb must migrate column $col", dbSrc.contains(col))
        }

        val main = File(srcRoot(), "ui/MainActivity.kt").readText(Charsets.UTF_8)
        val html = File(appDir(), "src/main/assets/next/index.html").readText(Charsets.UTF_8)
        val css = File(appDir(), "src/main/assets/next/components.css").readText(Charsets.UTF_8)
        val js = File(appDir(), "src/main/assets/next/app.js").readText(Charsets.UTF_8)

        // Two-way matter/process sync + new v28.5 UI elements
        assertTrue("MainActivity must sync matters to process_board", main.contains("syncMatterToProcessBoard"))
        assertTrue("index.html must expose briefing card, dossier sheet, inbox clue, and reality audit", html.contains("v10BriefingCard") && html.contains("sheetCaseDossier") && html.contains("inputInboxClue") && html.contains("btnGpApplyTrimmed"))
        assertFalse(css.contains("!important", ignoreCase = true) || css.contains("#F4F1EA", ignoreCase = true))
        assertFalse(html.contains("峰价") || html.contains("谷价"))

        // Zero missing JS -> KT NextBridge calls
        val called = Regex("""\bB\.([a-zA-Z0-9_]+)\s*\(""").findAll(js).map { it.groupValues[1] }.toSet()
        val declared = Regex("""@JavascriptInterface\s+fun\s+([a-zA-Z0-9_]+)\s*\(""").findAll(main).map { it.groupValues[1] }.toSet()
        val missing = called - declared
        assertTrue("JS->KT NextBridge missing methods: $missing", missing.isEmpty())
    }
}
