package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CustomRecurringTask
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchActionKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchIntensityMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DueReviewItem
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EnergyMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiBridgeParser
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GovernanceRuleEntry
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GovernanceRules
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.OrchestrationContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RealWorldTaskRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SchedulePolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TaskOrchestratorEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TaskSourceKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TimeSlotTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V80TaskOrchestratorTest {

    @Test
    fun defaultSchedulePolicyUsesReducedDifficultyWindowsAndRoundTripsJson() {
        val policy = SchedulePolicy()
        assertEquals(DispatchIntensityMode.HYBRID_AB, policy.intensityMode)
        assertEquals(8, policy.morningStart)
        assertEquals(11, policy.morningEnd)
        assertEquals(14, policy.afternoonStart)
        assertEquals(17, policy.afternoonEnd)

        assertEquals(TimeSlotTrack.CAMPAIGN_SPRINT, policy.resolveActiveSlot(9).track)
        assertEquals(TimeSlotTrack.MIDDAY_BUFFER, policy.resolveActiveSlot(12).track)
        assertEquals(TimeSlotTrack.MIXED_REVIEW_REAL, policy.resolveActiveSlot(15).track)
        assertEquals(TimeSlotTrack.EVENING_CLEANUP, policy.resolveActiveSlot(19).track)
        assertEquals(TimeSlotTrack.NIGHT_SETTLE, policy.resolveActiveSlot(21).track)
        assertEquals(TimeSlotTrack.QUIET_SLEEP, policy.resolveActiveSlot(23).track)

        val encoded = SchedulePolicy.encode(
            policy.copy(intensityMode = DispatchIntensityMode.STRICT_FULLSCREEN, morningEnd = 12),
        )
        val decoded = SchedulePolicy.decode(encoded)
        assertEquals(DispatchIntensityMode.STRICT_FULLSCREEN, decoded.intensityMode)
        assertEquals(12, decoded.morningEnd)
    }

    @Test
    fun orchestratorPrioritizesDeepTutorReviewWhenTailscaleOnlineAndMatchesSlot() {
        val now = 1_765_100_000_000L
        val reviews = listOf(
            DueReviewItem(
                id = "local_q",
                bankName = "seed_bank",
                topic = "言语理解",
                stemPreview = "近义词辨析第3题",
                wrongCount = 1,
                lastSeenAt = now - 4 * 86_400_000L,
                overdueDays = 4,
                isDeepTutorSync = false,
            ),
            DueReviewItem(
                id = "dt_q",
                bankName = "cross_device_sync",
                topic = "DeepTutor 资料分析基期",
                stemPreview = "增长率截位精算题",
                wrongCount = 2,
                lastSeenAt = now - 2 * 86_400_000L,
                overdueDays = 2,
                isDeepTutorSync = true,
            ),
        )
        val plan = TaskOrchestratorEngine.orchestrate(
            OrchestrationContext(
                nowWallMs = now,
                todayKey = "2026-12-07",
                hourOfDay = 15, // Afternoon mixed slot 14-17
                policy = SchedulePolicy(ebbinghausEnabled = true, boostDeepTutorWhenOnline = true),
                rules = GovernanceRules.DEFAULT_RULES.associateBy { it.key },
                energyMode = EnergyMode.NORMAL_SPRINT,
                campaignName = "2026省考冲刺",
                campaignTask3d = "完成资料分析20题",
                tomorrowFirstStep = "翻开P18",
                todayCoreMin = 30,
                dueReviews = reviews,
                tailscaleOnline = true,
            ),
        )

        assertEquals(TaskSourceKind.EBBINGHAUS_REVIEW, plan.primaryTask.source)
        assertEquals("review_dt_q", plan.primaryTask.id)
        assertTrue(plan.primaryTask.title.contains("DeepTutor"))
        assertEquals(DispatchActionKind.LAUNCH_QUIZ_REVIEW, plan.primaryTask.actionKind)
    }

    @Test
    fun orchestratorRespectsWorkdayExemptionAndGovernanceRedlineRules() {
        val now = 1_765_100_000_000L
        val rules = GovernanceRules.DEFAULT_RULES.associateBy { it.key }
        val customRules = rules + (
            GovernanceRules.KEY_GREY_REDLINE_MIN to GovernanceRuleEntry(
                key = GovernanceRules.KEY_GREY_REDLINE_MIN,
                valueStr = "50",
                minBound = 15,
                maxBound = 300,
                description = "test",
            )
        )

        // Workday mode during 09:00-18:00 exempts grey zone leak
        val workdayPlan = TaskOrchestratorEngine.orchestrate(
            OrchestrationContext(
                nowWallMs = now,
                todayKey = "2026-12-07",
                hourOfDay = 10,
                policy = SchedulePolicy(),
                rules = customRules,
                energyMode = EnergyMode.ERRAND_WORKDAY,
                campaignName = "求职+备考",
                campaignTask3d = "投递3家后端岗位",
                tomorrowFirstStep = "修改简历项目经历",
                todayCoreMin = 15,
                todayGreyMin = 55,
            ),
        )
        assertFalse(workdayPlan.primaryTask.source == TaskSourceKind.REDLINE_INTERCEPT)

        // Normal mode triggers dynamic RULE_02 redline at 55 >= 50
        val normalPlan = TaskOrchestratorEngine.orchestrate(
            OrchestrationContext(
                nowWallMs = now,
                todayKey = "2026-12-07",
                hourOfDay = 10,
                policy = SchedulePolicy(),
                rules = customRules,
                energyMode = EnergyMode.NORMAL_SPRINT,
                campaignName = "求职+备考",
                campaignTask3d = "投递3家后端岗位",
                tomorrowFirstStep = "修改简历项目经历",
                todayCoreMin = 15,
                todayGreyMin = 55,
            ),
        )
        assertEquals(TaskSourceKind.REDLINE_INTERCEPT, normalPlan.primaryTask.source)
        assertTrue(normalPlan.primaryTask.matchedRuleReason.contains("50m"))
        assertTrue(normalPlan.shouldForceFullscreenModal)
    }

    @Test
    fun orchestratorIncludesCustomRecurringTaskAndEnforcesHybridAbModalPolicy() {
        val now = 1_765_100_000_000L
        val custom = CustomRecurringTask(
            id = "usr_fenbi",
            title = "每日粉笔模考复盘",
            firstStep = "打开粉笔App错题本看前5道",
            targetMin = 20,
            preferredTrack = TimeSlotTrack.MIXED_REVIEW_REAL,
            targetAppPkg = "com.fenbi.android.servant",
            targetAppLabel = "粉笔",
            enabled = true,
            lastCompletedDay = "",
        )
        val calmHybrid = TaskOrchestratorEngine.orchestrate(
            OrchestrationContext(
                nowWallMs = now,
                todayKey = "2026-12-07",
                hourOfDay = 15,
                policy = SchedulePolicy(intensityMode = DispatchIntensityMode.HYBRID_AB),
                rules = GovernanceRules.DEFAULT_RULES.associateBy { it.key },
                energyMode = EnergyMode.NORMAL_SPRINT,
                campaignName = "备考",
                campaignTask3d = "主战役",
                tomorrowFirstStep = "起手",
                todayCoreMin = 40,
                customTasks = listOf(custom),
            ),
        )
        assertEquals(TaskSourceKind.CUSTOM_RECURRING, calmHybrid.primaryTask.source)
        assertEquals(DispatchActionKind.OPEN_CUSTOM_APP_LOCK, calmHybrid.primaryTask.actionKind)
        // Calm progress in HYBRID_AB keeps home command bar active without forcing fullscreen modal
        assertFalse(calmHybrid.shouldForceFullscreenModal)

        // Strict A forces fullscreen modal on the exact same context
        val strictA = TaskOrchestratorEngine.orchestrate(
            OrchestrationContext(
                nowWallMs = now,
                todayKey = "2026-12-07",
                hourOfDay = 15,
                policy = SchedulePolicy(intensityMode = DispatchIntensityMode.STRICT_FULLSCREEN),
                rules = GovernanceRules.DEFAULT_RULES.associateBy { it.key },
                energyMode = EnergyMode.NORMAL_SPRINT,
                campaignName = "备考",
                campaignTask3d = "主战役",
                tomorrowFirstStep = "起手",
                todayCoreMin = 40,
                customTasks = listOf(custom),
            ),
        )
        assertTrue(strictA.shouldForceFullscreenModal)

        // Midday buffer suppresses routine tasks, but urgent 24h real task penetrates
        val urgentMidday = TaskOrchestratorEngine.orchestrate(
            OrchestrationContext(
                nowWallMs = now,
                todayKey = "2026-12-07",
                hourOfDay = 12,
                policy = SchedulePolicy(intensityMode = DispatchIntensityMode.HYBRID_AB),
                rules = GovernanceRules.DEFAULT_RULES.associateBy { it.key },
                energyMode = EnergyMode.LOW_BATTERY,
                campaignName = "备考",
                campaignTask3d = "主战役",
                tomorrowFirstStep = "起手",
                todayCoreMin = 25,
                urgentRealTasks = listOf(
                    RealWorldTaskRow("r1", "带家人医院复诊", "装好医保卡放玄关", now + 5 * 3600_000L, "今天17:00", "open", 1, "medical", now, now),
                ),
            ),
        )
        assertEquals(TaskSourceKind.REAL_WORLD_URGENT, urgentMidday.primaryTask.source)
        assertTrue(urgentMidday.shouldForceFullscreenModal)
    }

    @Test
    fun geminiBridgeParserAppliesSchedulePatchAndCustomTaskSources() {
        val text = """
            好的，今天按你减压后的节奏走：
            【调度设定】模式=A | 上午=8-11 | 午后=14-17 | 晚间=21 | 艾宾浩斯=开 | DeepTutor置顶=开
            【任务源】标题=每日DeepTutor算法复盘 | 起手=打开题库复盘昨天错题2道 | 时长=20 | 时段=午后 | 应用=DeepTutor
        """.trimIndent()

        val parsed = GeminiBridgeParser.parseSharedText(text, nowWallMs = 1_765_100_000_000L)
        assertNotNull(parsed.schedulePatch)
        val updated = parsed.schedulePatch!!.applyTo(SchedulePolicy())
        assertEquals(DispatchIntensityMode.STRICT_FULLSCREEN, updated.intensityMode)
        assertEquals(8, updated.morningStart)
        assertEquals(11, updated.morningEnd)
        assertEquals(14, updated.afternoonStart)
        assertEquals(17, updated.afternoonEnd)
        assertTrue(updated.ebbinghausEnabled)
        assertTrue(updated.boostDeepTutorWhenOnline)

        assertEquals(1, parsed.customTasks.size)
        assertEquals("每日DeepTutor算法复盘", parsed.customTasks[0].title)
        assertEquals(20, parsed.customTasks[0].targetMin)
        assertEquals(TimeSlotTrack.MIXED_REVIEW_REAL, parsed.customTasks[0].preferredTrack)
        assertEquals("DeepTutor", parsed.customTasks[0].targetAppLabel)
    }
}
