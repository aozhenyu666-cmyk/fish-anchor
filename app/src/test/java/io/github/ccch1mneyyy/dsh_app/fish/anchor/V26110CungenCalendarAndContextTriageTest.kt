package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class V26110CungenCalendarAndContextTriageTest {

    private fun resolveAppDir(): File {
        val candidates = listOf(File("app"), File("."))
        return candidates.first { File(it, "src/main/assets").isDirectory }
    }

    @Test
    fun calendarPayloadBuilds42CellsFanCardsUpcomingAgendaAndDailyStubs() {
        val today = "2026-12-19"
        val payload = ScheduleStubCalendarEngine.buildMonthPayload(
            year = 2026,
            month = 12,
            todayKey = today,
            selectedDayKey = today,
            dailySummaries = listOf(
                DailyUsageSummary(
                    day = "2026-12-18",
                    studyMin = 70,
                    aiMin = 15,
                    rawGreyZoneMin = 20,
                    exemptedWorkdayGreyMin = 0,
                    entertainmentMin = 5,
                    blacklistAttempts = 1,
                    topApps = emptyList(),
                ),
                DailyUsageSummary(
                    day = today,
                    studyMin = 90,
                    aiMin = 20,
                    rawGreyZoneMin = 10,
                    exemptedWorkdayGreyMin = 0,
                    entertainmentMin = 0,
                    blacklistAttempts = 0,
                    topApps = emptyList(),
                ),
            ),
            verifiedSlotsByDay = mapOf("2026-12-18" to 3, today to 4),
            selectedDaySlices = listOf(
                PlanSliceRow(id = "s1", day = today, title = "资料分析基期 10 题", durationMin = 15, status = "done", createdAt = 1_766_100_000_000L),
                PlanSliceRow(id = "s2", day = today, title = "投递 3 家前端岗位", durationMin = 15, status = "open", createdAt = 1_766_100_900_000L),
            ),
            selectedDayVerifications = listOf(
                VerificationUnitRow(
                    id = 1L,
                    day = today,
                    period = "am",
                    noteText = "完成 P14 资料分析 10 题",
                    screenshotUri = "",
                    screenshotHash = "",
                    unitMinutes = 15,
                    bankAwardMin = 5,
                    createdAt = 1_766_099_000_000L,
                ),
            ),
            selectedDayLedger = emptyList(),
            selectedDayApps = listOf(
                AppDailyUsage(day = today, pkg = "com.fenbi.android.servant", appLabel = "粉笔", bucket = UsageBucket.L1_STUDY, foregroundMin = 55),
            ),
            openRealTasks = listOf(
                RealWorldTaskRow(
                    id = "rt1",
                    title = "核对省考报名材料",
                    firstStep = "打开报名网站截屏",
                    dueWallMs = 1_766_200_000_000L,
                    dueLabel = "明天17:00",
                    status = "open",
                    deferCount = 0,
                    category = "exam",
                    createdAt = 1L,
                    updatedAt = 1L,
                ),
            ),
            recurringTasks = listOf(
                CustomRecurringTask(id = "ct1", title = "晚间复盘错题", firstStep = "过 3 道错题", targetMin = 15, enabled = true, lastCompletedDay = "2026-12-18"),
            ),
            breakBankMin = 12,
            weekDoneSlots = 14,
            targetSlotsPerDay = 8,
        )

        assertEquals(42, payload.cells.size)
        assertEquals(2, payload.monthSummary.activeDays)
        assertEquals(7, payload.monthSummary.totalVerifiedSlots)
        assertEquals(12, payload.monthSummary.breakBankMin)
        assertEquals(4, payload.fanCards.size)
        assertTrue(payload.todayProgressPct in 50..100)
        assertEquals(2, payload.upcomingAgenda.size)
        val stamps = payload.selectedDayStubs.map { it.stamp }
        assertTrue(stamps.contains("已验"))
        assertTrue(stamps.contains("实干"))
        assertTrue(stamps.contains("待办"))
        assertTrue(stamps.contains("用时"))
        assertTrue(payload.selectedDayStubs.all { it.serialNo.startsWith("STUB-") })
    }

    @Test
    fun contextTriageStaysLocalWhenRichAndEscalatesProperlyOnStallOrOfflineApi() {
        val rich = ProactiveContextTriageEngine.evaluate(
            ProactiveContextTriageEngine.ContextDossierInput(
                hourOfDay = 10,
                todayCoreMin = 75,
                verifiedSlotsToday = 3,
                breakBankMin = 10,
                doneSliceTitles = listOf("资料分析P14"),
                openSliceTitles = listOf("言语理解15题"),
                pcActivitySummary = "正事60m/娱0m (VSCode)",
                minutesSinceLastOutput = 10,
                energyScore = 4,
                apiConfigured = true,
                apiHealthy = true,
                liveOnline = true,
                userContextNote = "刚完成第1篇，准备接第2篇",
            ),
        )
        assertFalse(rich.shouldEscalateToGemini)
        assertEquals("local_sufficient", rich.escalationMode)
        assertTrue(rich.confidenceScore >= 80)

        val stalling = ProactiveContextTriageEngine.evaluate(
            ProactiveContextTriageEngine.ContextDossierInput(
                hourOfDay = 15,
                todayCoreMin = 10,
                todayGreyMin = 35,
                verifiedSlotsToday = 0,
                minutesSinceLastOutput = 60,
                unansweredStreak = 2,
                apiConfigured = true,
                apiHealthy = true,
                liveOnline = false,
            ),
        )
        assertTrue(stalling.shouldEscalateToGemini)
        assertEquals("gemini_live_6d", stalling.escalationMode)
        assertTrue(stalling.geminiHandoffDossier.contains("客观实据"))
        assertTrue(stalling.geminiHandoffDossier.contains("信息盲区"))

        val offlineApi = ProactiveContextTriageEngine.evaluate(
            ProactiveContextTriageEngine.ContextDossierInput(
                hourOfDay = 11,
                openSliceTitles = listOf("改简历"),
                minutesSinceLastOutput = 10,
                apiConfigured = false,
                apiHealthy = false,
                liveOnline = true,
            ),
        )
        assertTrue(offlineApi.shouldEscalateToGemini)
        assertEquals("gemini_deep_chat", offlineApi.escalationMode)

        val withoutNote = ProactiveContextTriageEngine.evaluate(
            ProactiveContextTriageEngine.ContextDossierInput(minutesSinceLastOutput = 40, apiConfigured = true, apiHealthy = true),
        )
        val withNote = ProactiveContextTriageEngine.evaluate(
            ProactiveContextTriageEngine.ContextDossierInput(minutesSinceLastOutput = 40, apiConfigured = true, apiHealthy = true, userContextNote = "我在等 HR 回复同时卡在简历项目描述"),
        )
        assertTrue(withNote.confidenceScore > withoutNote.confidenceScore)
    }

    @Test
    fun cungenOfflineTokensAndBridgeContractsHold() {
        val appDir = resolveAppDir()
        val assets = File(appDir, "src/main/assets")

        val offlineFiles = listOf(
            "shared/porcelain_tokens.css",
            "planninghub/index.html",
            "aicoach/index.html",
            "cockpit/index.html",
            "sanctuary/index.html",
            "quizstudio/index.html",
        )
        for (rel in offlineFiles) {
            val txt = File(assets, rel).readText(Charsets.UTF_8)
            assertFalse("$rel must remain 100% offline (no http://)", txt.contains("http://"))
            assertFalse("$rel must remain 100% offline (no https://)", txt.contains("https://"))
        }

        val tokens = File(assets, "shared/porcelain_tokens.css").readText(Charsets.UTF_8)
        assertTrue(tokens.contains(".ym-liquid-glass"))
        assertTrue(tokens.contains(".ym-stub-card"))
        assertTrue(tokens.contains(".ym-crimson-needle"))

        val phHtml = File(assets, "planninghub/index.html").readText(Charsets.UTF_8)
        assertTrue(phHtml.contains("phWaterCanvas"))
        assertTrue(phHtml.contains("phStubFanStage"))
        assertTrue(phHtml.contains("phTriageCard"))
        assertTrue(phHtml.contains("phAiReplanBtn"))
        assertTrue(phHtml.contains("ph-command-orb"))

        val coachHtml = File(assets, "aicoach/index.html").readText(Charsets.UTF_8)
        assertTrue(coachHtml.contains("triageBanner"))
        val coachCss = File(assets, "aicoach/aicoach.css").readText(Charsets.UTF_8)
        assertTrue(coachCss.contains("#F5F3EE"))
        assertTrue(coachCss.contains("#C96442"))
        assertTrue(coachCss.contains("min-height: 44px"))
        assertFalse(coachCss.contains("#131824"))

        val javaRoot = File(appDir, "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor")
        assertTrue(File(javaRoot, "ui/PlanningIntelHubActivity.kt").readText(Charsets.UTF_8).contains("escalateTriageToGemini"))
        assertTrue(File(javaRoot, "ui/ApiCoachActivity.kt").readText(Charsets.UTF_8).contains("escalateDossierToGemini"))
    }
}
