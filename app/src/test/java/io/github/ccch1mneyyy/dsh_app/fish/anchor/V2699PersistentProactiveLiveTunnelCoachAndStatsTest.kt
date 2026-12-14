package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class V2699PersistentProactiveLiveTunnelCoachAndStatsTest {

    private fun resolveAppDir(): File {
        val candidates = listOf(File("app"), File("."))
        return candidates.first { File(it, "src/main/assets").isDirectory }
    }

    @Test
    fun persistentActiveGovernorNeverSilencesDaytimeWhileKeepingRestQuiet() {
        val now = 2_000_000_000L
        val daytimeStreak = GovernorInput(
            priority = DispatchPriority.P3_AMBIENT_NUDGE,
            sourceTag = "proactive_push_deck",
            nowWallMs = now,
            lastAnyProactiveWallMs = now - 16 * 60_000L,
            proactiveCountToday = 10,
            dailyCap = GlobalDispatchGovernorEngine.PERSISTENT_DAILY_CAP,
            minGapMinutes = GlobalDispatchGovernorEngine.PERSISTENT_MIN_GAP_MIN,
            unansweredPopupStreak = 7,
            persistentActiveMode = true,
        )
        val dayRes = GlobalDispatchGovernorEngine.evaluate(daytimeStreak)
        assertTrue("Daytime persistent mode must allow P3 despite streak=7 and count=10", dayRes.allowed)
        assertEquals("ok", dayRes.reasonCode)

        val shortCooldown = GlobalDispatchGovernorEngine.evaluate(
            daytimeStreak.copy(lastAnyProactiveWallMs = now - 5 * 60_000L),
        )
        assertFalse(shortCooldown.allowed)
        assertEquals(10, shortCooldown.cooldownRemainingMin)

        val nightCurfew = GlobalDispatchGovernorEngine.evaluate(
            daytimeStreak.copy(curfewStage = NightCurfewStage.NIGHT_HARD_CURFEW),
        )
        assertFalse("Rest / night curfew must stay silent", nightCurfew.allowed)
        assertEquals("night_curfew", nightCurfew.reasonCode)

        val breakPass = GlobalDispatchGovernorEngine.evaluate(
            daytimeStreak.copy(breakPassActive = true),
        )
        assertFalse("Break pass must stay silent", breakPass.allowed)
        assertEquals("break_pass", breakPass.reasonCode)
    }

    @Test
    fun replyWaitExtensionAllowsOncePerRoundAndLiveSixCardPromptExists() {
        assertEquals(true to 120, LiveCompanionEngine.evaluateReplyWaitExtension(0))
        assertEquals(false to 0, LiveCompanionEngine.evaluateReplyWaitExtension(1))
        assertEquals(false to 0, LiveCompanionEngine.evaluateReplyWaitExtension(2))
        assertTrue(LiveCompanionEngine.LIVE_SIX_CARD_PINGPONG_PROMPT.contains("1精简"))
        assertTrue(LiveCompanionEngine.LIVE_SIX_CARD_PINGPONG_PROMPT.contains("6闭眼回想"))
    }

    @Test
    fun missionAppTunnelRedirectsOffTrackWhileExemptingSystemAndInters() {
        val now = 3_000_000_000L
        val onBoss = MissionAppTunnelEngine.evaluateTunnel(
            MissionTunnelInput(
                frontPackage = "com.hpbr.bosszhipin",
                channelCode = "job_hunt",
                activeUntilWallMs = now + 20 * 60_000L,
                nowMs = now,
            ),
        )
        assertTrue(onBoss.active)
        assertFalse(onBoss.shouldRedirect)

        val driftedToOtherApp = MissionAppTunnelEngine.evaluateTunnel(
            MissionTunnelInput(
                frontPackage = "com.fenbi.android.servant",
                channelCode = "job_hunt",
                activeUntilWallMs = now + 20 * 60_000L,
                nowMs = now,
            ),
        )
        assertTrue(driftedToOtherApp.shouldRedirect)
        assertEquals("com.hpbr.bosszhipin", driftedToOtherApp.targetPackage)
        assertEquals("BOSS直聘", driftedToOtherApp.targetAppName)

        val onCamera = MissionAppTunnelEngine.evaluateTunnel(
            MissionTunnelInput(
                frontPackage = "com.android.camera",
                channelCode = "job_hunt",
                activeUntilWallMs = now + 20 * 60_000L,
                nowMs = now,
            ),
        )
        assertFalse("Camera must always be exempt in mission tunnel", onCamera.shouldRedirect)

        val onGemini = MissionAppTunnelEngine.evaluateTunnel(
            MissionTunnelInput(
                frontPackage = "com.google.android.apps.bard",
                channelCode = "job_hunt",
                activeUntilWallMs = now + 20 * 60_000L,
                nowMs = now,
                isGeminiOrHelper = true,
            ),
        )
        assertFalse("Gemini must be exempt in mission tunnel", onGemini.shouldRedirect)

        assertEquals(MissionChannelPreset.JOB_HUNT, MissionAppTunnelEngine.inferChannelFromText("投递 5 个 BOSS直聘后端岗"))
        assertEquals(MissionChannelPreset.EXAM_DRILL, MissionAppTunnelEngine.inferChannelFromText("完成粉笔资料分析 10 题"))
        assertEquals(MissionChannelPreset.DEEP_REVIEW, MissionAppTunnelEngine.inferChannelFromText("Obsidian 整理今日复盘"))
        assertEquals(MissionChannelPreset.OPEN_STUDY, MissionAppTunnelEngine.inferChannelFromText("去楼下买一瓶水"))
    }

    @Test
    fun verificationAbilityStatsComputesTrendAccuracyAndEmptySafely() {
        val now = 4_000_000_000L
        val empty = VerificationAbilityStatsEngine.evaluate(emptyList(), 0, 0, now)
        assertEquals(0, empty.slots7d)
        assertEquals(0, empty.slots30d)
        assertEquals("平稳", empty.trendLabel)
        assertEquals(0, empty.quizAccuracyPct)

        val dayMs = 86_400_000L
        val units = listOf(
            VerificationUnitRow(1, "2026-12-14", "1", "连刷6题快通", "", "", 10, 4, now - 1 * dayMs),
            VerificationUnitRow(2, "2026-12-13", "1", "资料分析拍照", "content://1", "abc123", 15, 5, now - 2 * dayMs),
            VerificationUnitRow(3, "2026-12-12", "1", "手推笔记", "content://2", "def456", 15, 5, now - 3 * dayMs),
            VerificationUnitRow(4, "2026-12-01", "1", "早期任务", "", "", 10, 4, now - 13 * dayMs),
        )
        val report = VerificationAbilityStatsEngine.evaluate(units, quizAttempts = 20, quizWrong = 4, nowWallMs = now)
        assertEquals(3, report.slots7d)
        assertEquals(4, report.slots30d)
        assertEquals(3, report.activeDays7d)
        assertEquals("上升", report.trendLabel)
        assertEquals(50, report.photoProofRatioPct)
        assertEquals(1, report.fastQuizSlots30d)
        assertEquals(80, report.quizAccuracyPct)
        assertEquals(18, report.totalBankAwardMin30d)
    }

    @Test
    fun aiCoachAndSanctuaryHtmlAssetsMatchEditorialAndOfflineRules() {
        val assets = File(resolveAppDir(), "src/main/assets")
        val aiHtml = File(assets, "aicoach/index.html").readText()
        val aiCss = File(assets, "aicoach/aicoach.css").readText()
        val aiJs = File(assets, "aicoach/aicoach.js").readText()
        val sanHtml = File(assets, "sanctuary/index.html").readText()
        val sanJs = File(assets, "sanctuary/sanctuary.js").readText()

        assertFalse(aiHtml.contains("http://"))
        assertFalse(aiHtml.contains("https://"))
        assertFalse(aiHtml.contains("\uD83C\uDFA4")) // mic emoji removed
        assertFalse(aiHtml.contains("⚙"))
        assertTrue(aiCss.contains("#F5F3EE"))
        assertTrue(aiCss.contains("#C96442"))
        assertTrue(aiCss.contains("Noto Serif CJK SC"))
        assertTrue(aiCss.contains("min-height: 44px"))
        assertTrue(aiJs.contains("六牌单发乒乓教练"))
        assertTrue(aiJs.contains("openApiConfigInMode"))
        assertTrue(aiJs.contains("activateMissionTunnelFromAi"))

        assertTrue(sanHtml.contains("persistentProactiveBtn"))
        assertTrue(sanHtml.contains("tunnel_job_hunt"))
        assertTrue(sanJs.contains("onTogglePersistentProactive"))
        assertTrue(sanJs.contains("onSetMissionTunnel"))
    }
}
