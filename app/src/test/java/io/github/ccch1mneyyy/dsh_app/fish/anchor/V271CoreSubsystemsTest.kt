package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayModeSnapshot
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchGovernor
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ObsidianIndexEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.QuizSprintEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.Stage2RubricNormalizer
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.Agent2ApiClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Calendar
import java.util.TimeZone

class V271CoreSubsystemsTest {
    private fun appDir(): File =
        listOf(File("app"), File(".")).first { File(it, "src/main/AndroidManifest.xml").exists() }

    private fun srcRoot(): File =
        File(appDir(), "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor")

    @Test
    fun workBuddy400ChannelBlockTriggersCircuitBreakerImmediately() {
        assertTrue(Agent2ApiClient.isWorkBuddyChannelBlocked(400, """{"error":"unapproved channel 11-128"}"""))
        assertTrue(Agent2ApiClient.isWorkBuddyChannelBlocked(400, "code: channel_not_allowed"))
        assertTrue(Agent2ApiClient.isWorkBuddyChannelBlocked(400, "unsupported channel for account"))
        assertFalse(Agent2ApiClient.isWorkBuddyChannelBlocked(429, "unapproved channel"))
        assertFalse(Agent2ApiClient.isWorkBuddyChannelBlocked(400, "invalid max_tokens parameter"))
        assertEquals("http://100.64.0.9:3065/v1", Agent2ApiClient.normalizeProxyBaseUrl("100.64.0.9:3065"))
    }

    @Test
    fun stage2RubricStripsTargetEchoRejects12CharBluffAndStripsCodeFences() {
        val bluff = Stage2RubricNormalizer.validateOfflineSubstantiveEvidence(
            targetTitle = "资料分析提速训练",
            userReport = "资料分析提速训练 认真学习了",
            hasFreshScreenshot = false,
        )
        assertFalse("Must reject title echo padding under 15 substantive chars", bluff.ok)

        val validText = Stage2RubricNormalizer.validateOfflineSubstantiveEvidence(
            targetTitle = "资料分析提速训练",
            userReport = "资料分析提速训练 完成第14页全部10题并修正了基期换算误差",
            hasFreshScreenshot = false,
        )
        assertTrue(validText.ok)

        val validShot = Stage2RubricNormalizer.validateOfflineSubstantiveEvidence("资料分析", "ok", hasFreshScreenshot = true)
        assertTrue(validShot.ok)

        val rawJson = "```json\n{\"prompt\":\"测试\",\"answer\":\"A\"}\n```"
        assertEquals("{\"prompt\":\"测试\",\"answer\":\"A\"}", Stage2RubricNormalizer.extractFirstJson(rawJson))
    }

    @Test
    fun quizSprintEnforcesFourOfSixAndZeroBankOnCurfew() {
        val pass = QuizSprintEngine.evaluateSprint(4, 2, nightCurfewNoReward = false)
        assertTrue(pass.passed)
        assertEquals(3, pass.bankAwardMin)

        val passCurfew = QuizSprintEngine.evaluateSprint(6, 0, nightCurfewNoReward = true)
        assertTrue(passCurfew.passed)
        assertEquals(0, passCurfew.bankAwardMin)

        val fail = QuizSprintEngine.evaluateSprint(3, 3, nightCurfewNoReward = false)
        assertFalse(fail.passed)
        assertEquals(0, fail.bankAwardMin)

        val items = QuizSprintEngine.parseQuizPackJson("```json\n[{\"stem\":\"1+1=?\",\"options\":[\"1\",\"2\"],\"answer\":\"B\"}]\n```")
        assertEquals(1, items.size)
        assertEquals(1, items[0].answerIdx)
    }

    @Test
    fun obsidianIndexerMatchesTop2AndBuildsYamlFrontmatter() {
        val r1 = ObsidianIndexEngine.indexMarkdown("u1", "公考/资料分析.md", "---\ntitle: 资料分析速算\ntags: [公考, 资料]\n---\n\n基期估算优先截位直除", 100L)
        val r2 = ObsidianIndexEngine.indexMarkdown("u2", "求职/简历.md", "---\ntitle: 后端简历修改\ntags: [求职]\n---\n\n量化并发 QPS 与索引优化指标", 200L)
        val r3 = ObsidianIndexEngine.indexMarkdown("u3", "公考/申论.md", "# 资料对比分析\n概括题只摘核心主语", 300L)

        val top = ObsidianIndexEngine.findTopRelated(listOf(r1, r2, r3), "资料分析 截位", limit = 2)
        assertEquals(2, top.size)
        assertEquals("资料分析速算", top[0].title)

        val md = ObsidianIndexEngine.buildInboxNoteMarkdown("复盘测试", "review", listOf("pass-receipt"), "口诀：先看分母", "2026-12-20")
        assertTrue(md.startsWith("---\n"))
        assertTrue(md.contains("status: pending_overseer"))
        assertTrue(md.contains("tags: [pass-receipt, companion-next]"))
    }

    @Test
    fun dispatchGovernorRespectsThresholdsGraceWindowsAndWeekendExemption() {
        assertFalse(DispatchGovernor.shouldTriggerLiveGate(20, 15, false, false, false, 10, 30).allowed) // 25s init grace
        assertFalse(DispatchGovernor.shouldTriggerLiveGate(20, 15, false, false, false, 60, 5).allowed) // 12s net grace
        assertFalse(DispatchGovernor.shouldTriggerLiveGate(14, 15, false, false, false, 60, 30).allowed)
        assertTrue(DispatchGovernor.shouldTriggerLiveGate(15, 15, false, false, false, 60, 30).allowed)
        assertFalse(DispatchGovernor.shouldTriggerLiveGate(25, 30, false, false, false, 60, 30).allowed)
        assertTrue(DispatchGovernor.shouldTriggerLiveGate(30, 30, false, false, false, 60, 30).allowed)

        assertFalse(DispatchGovernor.shouldTriggerIdleIcebreaker(20 * 60_000L, 0L, false, true, 65.0, 0L, false).allowed)
        assertFalse(DispatchGovernor.shouldTriggerIdleIcebreaker(20 * 60_000L, 1_000L, false, true, 49.0, 0L, false).allowed)
        assertTrue(DispatchGovernor.shouldTriggerIdleIcebreaker(20 * 60_000L, 1_000L, false, true, 50.0, 0L, false).allowed)

        val calFri = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply {
            set(2026, Calendar.DECEMBER, 18, 23, 45, 0)
        }
        val friMode = DayModeSnapshot(
            isoDayOfWeek = 5,
            minuteOfDay = 23 * 60 + 45,
            isWeekend = false,
            isBusyWindow = false,
            isNightCurfewWindow = true,
            isCurfewExemptNight = true,
            overrideActive = false,
            modeLabel = "工作日",
            windowLabel = "晚间",
        )
        assertFalse(DispatchGovernor.isWindDownOrCurfew(friMode, calFri.timeInMillis))
        assertFalse(DispatchGovernor.isHardCurfewLock(friMode, calFri.timeInMillis, enabled = true))

        val thuMode = friMode.copy(isoDayOfWeek = 4, isCurfewExemptNight = false)
        assertTrue(DispatchGovernor.isHardCurfewLock(thuMode, calFri.timeInMillis, enabled = true))
    }

    @Test
    fun structuralGuardrailsHoldForV271() {
        assertFalse("AgentRApiClient.kt must be deleted", File(srcRoot(), "service/AgentRApiClient.kt").exists())
        assertFalse("BlockGateActivity.kt must be deleted", File(srcRoot(), "ui/BlockGateActivity.kt").exists())
        assertTrue("EnforcerGateActivity.kt must exist", File(srcRoot(), "ui/EnforcerGateActivity.kt").exists())

        val manifest = File(appDir(), "src/main/AndroidManifest.xml").readText(Charsets.UTF_8)
        val activityCount = Regex("""<activity\b""").findAll(manifest).count()
        assertEquals("Exactly 2 native Activities allowed", 2, activityCount)

        val ktLines = srcRoot().walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .sumOf { it.readLines(Charsets.UTF_8).size }
        assertTrue("Production Kotlin line count ($ktLines) must stay <= 20500 (v28.3 orchestrator + multi-model)", ktLines <= 20_500)

        val nextDir = File(appDir(), "src/main/assets/next")
        listOf("tokens.css", "components.css", "index.html", "app.js").forEach { name ->
            val txt = File(nextDir, name).readText(Charsets.UTF_8)
            assertFalse("$name must not contain !important", txt.contains("!important", ignoreCase = true))
            assertFalse("$name must not contain #F4F1EA", txt.contains("#F4F1EA", ignoreCase = true))
        }
    }
}
