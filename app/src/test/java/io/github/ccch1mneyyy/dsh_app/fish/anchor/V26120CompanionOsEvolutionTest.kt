package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.Calendar
import java.util.TimeZone

class V26120CompanionOsEvolutionTest {

    private fun resolveAppDir(): File {
        val candidates = listOf(File("app"), File("."))
        return candidates.first { File(it, "src/main/assets").isDirectory }
    }

    @Test
    fun cognitiveChallengeShufflesOutOfIndexZeroAndProducesCounterfactualFollowUp() {
        val drill = ThinkingGymEngine.SEED_DRILLS.first { it.id == "tg_l0_02" }
        assertEquals(0, drill.step2CorrectIndex)
        val shuffled = CognitiveChallengeEngine.shuffleStep2Choices(drill, sessionSeed = 20261219L)
        assertEquals(drill.step2Choices.size, shuffled.shuffledChoices.size)
        assertNotEquals("Must break hardcoded index-0 answer position", 0, shuffled.correctShuffledIndex)
        assertEquals(drill.step2Choices[0], shuffled.shuffledChoices[shuffled.correctShuffledIndex])

        val wrongPoke = CognitiveChallengeEngine.buildChoicePokeFeedback(drill, drill.step2Choices[1], isCorrect = false)
        assertTrue(wrongPoke.contains("挑刺"))
        val cfWrong = CognitiveChallengeEngine.buildLocalCounterfactualFollowUp(
            drill = drill,
            userPickedText = drill.step2Choices[1],
            userReasoning = "",
            isChoiceCorrect = false,
        )
        assertTrue(cfWrong.followUpQuestion.contains("翻倍") || cfWrong.followUpQuestion.contains("原地"))
        val cfRight = CognitiveChallengeEngine.buildLocalCounterfactualFollowUp(
            drill = drill,
            userPickedText = drill.step2Choices[0],
            userReasoning = "提前定死3样食材直奔对应摊位10分钟收工",
            isChoiceCorrect = true,
        )
        assertNotEquals(cfWrong.followUpQuestion, cfRight.followUpQuestion)
        val echo = CognitiveChallengeEngine.buildEchoDraftFromVerdict(drill, "直奔摊位", drill.defaultIfThenRule, false, cfRight.followUpQuestion)
        assertEquals("cognitive", echo.originType)
        assertEquals(4, echo.priority)
    }

    @Test
    fun dayModeTruthIsSingleSourceAndOverridesSyncWorkdayWeekend() {
        val tz = TimeZone.getTimeZone("Asia/Shanghai")
        // 2026-12-21 Monday 10:00 (busy workday)
        val monBusy = Calendar.getInstance(tz).apply { set(2026, 11, 21, 10, 0, 0) }.timeInMillis
        val base = RuntimePolicyConfig()
        val snapMon = DayModeTruthEngine.resolve(base, monBusy)
        assertTrue(snapMon.isWorkday)
        assertTrue(snapMon.isBusyWindow)
        assertTrue(snapMon.isRedeemBusyRate)

        val forcedWeekend = base.copy(dayModeTruth = base.dayModeTruth.copy(mode = DayModeOverride.FORCE_WEEKEND))
        val snapForced = DayModeTruthEngine.resolve(forcedWeekend, monBusy)
        assertTrue(snapForced.isWeekend)
        assertFalse(snapForced.isRedeemBusyRate)
    }

    @Test
    fun threeTierLockBlocksRealCumulativeCapHopBypassAndEnforcesAntiStackingRedemption() {
        val tz = TimeZone.getTimeZone("Asia/Shanghai")
        val monBusy = Calendar.getInstance(tz).apply { set(2026, 11, 21, 10, 0, 0) }.timeInMillis
        val policy = RuntimePolicyConfig()
        val dayMode = DayModeTruthEngine.resolve(policy, monBusy)

        // Camera U0.1 beats everything
        val camDec = ThreeTierLockEngine.evaluate(
            ThreeTierLockInput(
                frontPackage = "com.ss.android.ugc.aweme",
                cameraHardwareInUse = true,
                isEntertainmentBlacklist = true,
                dayMode = dayMode,
                policy = policy,
                entTotalTodaySec = 9999,
                nowMs = monBusy,
            ),
        )
        assertEquals(ThreeTierDecisionKind.ALLOW, camDec.kind)

        // Real UsageStats cap exceeded blocks even with an active pass!
        val capDec = ThreeTierLockEngine.evaluate(
            ThreeTierLockInput(
                frontPackage = "com.ss.android.ugc.aweme",
                isEntertainmentBlacklist = true,
                dayMode = dayMode,
                policy = policy,
                entTotalTodaySec = 15 * 60,
                activePassPkg = "com.ss.android.ugc.aweme",
                activePassUntilMs = monBusy + 60_000L,
                nowMs = monBusy,
            ),
        )
        assertEquals(ThreeTierDecisionKind.HARD_BLOCK_CAP_EXCEEDED, capDec.kind)
        assertTrue(capDec.bypassCircuitBreaker)

        // 10m rolling hop bypass blocks fragmented peeking
        val hopDec = ThreeTierLockEngine.evaluate(
            ThreeTierLockInput(
                frontPackage = "tv.danmaku.bili",
                isEntertainmentBlacklist = true,
                dayMode = dayMode,
                policy = policy,
                entTotalTodaySec = 120,
                rolling10mEntHopSec = 95,
                nowMs = monBusy,
            ),
        )
        assertEquals(ThreeTierDecisionKind.HARD_BLOCK_HOP_BYPASS, hopDec.kind)
        assertTrue(hopDec.bypassCircuitBreaker)

        // Busy redemption costs 2:1 (5m pass = 10m bank) vs Weekend idle 1:1 (5m pass = 5m bank)
        val qBusy = RewardRedemptionEngine.quote(5, 10, dayMode, policy, entTotalTodaySec = 0, globalRedeemCooldownUntilMs = 0L, nowMs = monBusy)
        assertTrue(qBusy.allowed)
        assertEquals(10, qBusy.bankCostMin)

        val qBlockedCd = RewardRedemptionEngine.quote(5, 50, dayMode, policy, entTotalTodaySec = 0, globalRedeemCooldownUntilMs = monBusy + 600_000L, nowMs = monBusy)
        assertFalse(qBlockedCd.allowed)
        assertTrue(qBlockedCd.rejectReason.contains("停滞期"))

        val wknd = DayModeTruthEngine.resolve(policy.copy(dayModeTruth = policy.dayModeTruth.copy(mode = DayModeOverride.FORCE_WEEKEND)), monBusy)
        val qIdle = RewardRedemptionEngine.quote(5, 5, wknd, policy, entTotalTodaySec = 0, globalRedeemCooldownUntilMs = 0L, nowMs = monBusy)
        assertTrue(qIdle.allowed)
        assertEquals(5, qIdle.bankCostMin)
    }

    @Test
    fun scheduleInterrogationReplanEchoIndexAndEvolutionBriefWorkEndToEnd() {
        val draftVague = ScheduleBlockRow("b1", "2026-12-21", 540, 565, "学习")
        val v = ScheduleStateMachineEngine.interrogateScheduleDraft(draftVague, emptyList())
        assertFalse(v.passed)
        assertTrue(v.issues.size >= 2)

        val replanned = ScheduleStateMachineEngine.replanRemainingBlocks(
            listOf(
                ScheduleBlockRow("b1", "2026-12-21", 540, 565, "资料分析P14前5题", status = ScheduleBlockStatus.PLANNED),
                ScheduleBlockRow("b2", "2026-12-21", 570, 595, "言语成语10题", status = ScheduleBlockStatus.PLANNED),
            ),
            anchorMin = 600,
        )
        assertEquals(600, replanned[0].startMin)
        assertEquals(ScheduleBlockStatus.RESCHEDULED, replanned[0].status)

        val idx = listOf(
            ObsidianIndexRow("u1", "a.md", "资料分析基期坑点", "公考,资料分析", "省考", "基期 增长率 下降", "下降分母用1-r", 100L),
            ObsidianIndexRow("u2", "b.md", "早间起手反思", "反思", "习惯", "起手 启动", "定死页码", 200L),
        )
        val hits = ObsidianIndexEngine.rankRelated(idx, "资料分析 基期")
        assertEquals("u1", hits.first().docUri)

        val prop = PredictionEvolutionEngine.computeDailyTuningProposal(
            recentBlocks = listOf(
                ScheduleBlockRow("1", "2026-12-20", 540, 570, "A", expectedMin = 30, status = ScheduleBlockStatus.MISSED),
                ScheduleBlockRow("2", "2026-12-20", 600, 630, "B", expectedMin = 30, status = ScheduleBlockStatus.RESCHEDULED),
                ScheduleBlockRow("3", "2026-12-20", 660, 690, "C", expectedMin = 30, status = ScheduleBlockStatus.VERIFIED, actualMin = 35),
            ),
            bypassIncidentsCount = 4,
            currentPolicy = RuntimePolicyConfig(version = 3, defaultBlockMin = 25),
        )
        assertTrue(prop.shouldApply)
        assertEquals(4, prop.patchedPolicy.version)
        assertEquals(20, prop.patchedPolicy.defaultBlockMin)

        val brief = PredictionEvolutionEngine.buildOptimizationBriefMarkdown(
            dayKey = "2026-12-21",
            appVersion = "26.13.1-fish-anchor",
            policy = prop.patchedPolicy,
            healthMap = mapOf("a11yAlive" to true),
            incidents = listOf(DiagnosticIncidentRow("i1", "a11y_drop", "watchdog", "{}", "26.12.0", 1L)),
            tuningLogs = emptyList(),
        )
        assertTrue(brief.contains("optimization_brief.md"))
        assertTrue(brief.contains("a11y_drop"))
    }

    @Test
    fun allNewShellAssetsAreStrictlyOfflineAndContainZeroAccountingWording() {
        val assets = File(resolveAppDir(), "src/main/assets")
        val checkFiles = listOf(
            "cockpit/index.html",
            "cockpit/cungen_shell.css",
            "cockpit/cungen_shell.js",
            "shared/porcelain_tokens.css",
        )
        val forbidden = listOf("http://", "https://", "记一笔支出", "净资产", "欠款", "周期账单", "记账")
        for (rel in checkFiles) {
            val txt = File(assets, rel).readText(Charsets.UTF_8)
            for (bad in forbidden) {
                assertFalse("Forbidden token '$bad' found in $rel", txt.contains(bad))
            }
        }
        val html = File(assets, "cockpit/index.html").readText(Charsets.UTF_8)
        assertTrue(html.contains("cungen_shell.js"))
        assertTrue(html.contains("cg-dock-pill"))
    }
}
