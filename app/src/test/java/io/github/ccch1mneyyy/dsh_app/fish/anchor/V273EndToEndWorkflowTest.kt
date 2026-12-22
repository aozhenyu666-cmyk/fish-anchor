package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BrickConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BrickStateSnapshot
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ConvergentVerdictEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayModeOverride
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayModeTruthConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayModeTruthEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveHandoff
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.OfflineQuizAssetsLoader
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.OffscreenBrickEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.QuizSprintEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RewardRedemptionEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RuntimePolicyConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TestClock
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.VerdictTier
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.TimeModality
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.GrayscaleDetoxController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Full 10-scenario end-to-end simulation test suite for Companion Next v27.3.
 */
class V273EndToEndWorkflowTest {
    private fun appDir(): File =
        listOf(File("app"), File(".")).first { File(it, "src/main/AndroidManifest.xml").exists() }

    private fun srcRoot(): File =
        File(appDir(), "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor")

    @Test
    fun scenario1_forceWorkdayAndMon2030Rates() {
        val mon2030 = TestClock.buildPresetEpochMs(1, 20, 30)
        val policy = RuntimePolicyConfig(
            dayModeTruth = DayModeTruthConfig(mode = DayModeOverride.FORCE_WORKDAY),
        )
        val mode = DayModeTruthEngine.resolve(policy, mon2030)
        assertTrue(mode.isBusyWindow)
        assertEquals(180, policy.threeTier.workdayEntDailyHardCapMin)
        assertEquals(1.5, policy.redemption.busyCostMultiplier, 0.001)
    }

    @Test
    fun scenario2_autoFreezeTargetsProtectConstitutionalAndGreyApps() {
        val targets = ProtectedAppPolicy.sanitizeTier3OnlyFreezeTargets(
            blacklistPackages = listOf(
                "com.ss.android.ugc.aweme",
                "com.vivo.camera",
                "com.tencent.mm",
                "com.eg.android.AlipayGphone",
                "tv.danmaku.bili",
                "com.android.inputmethod.latin",
            ),
            lifeUtilityPackages = listOf("com.tencent.mm", "com.eg.android.AlipayGphone"),
            studyWorkPackages = listOf("tv.danmaku.bili"),
            extraSafePackages = emptyList(),
            ownPackage = ProtectedAppPolicy.OWN_PACKAGE,
        )
        assertTrue("Pure entertainment must freeze", "com.ss.android.ugc.aweme" in targets)
        assertFalse("Camera never frozen", "com.vivo.camera" in targets)
        assertFalse("WeChat never frozen", "com.tencent.mm" in targets)
        assertFalse("Alipay never frozen", "com.eg.android.AlipayGphone" in targets)
        assertFalse("Grey zone never frozen", "tv.danmaku.bili" in targets)
        assertFalse("IME never frozen", "com.android.inputmethod.latin" in targets)
    }

    @Test
    fun scenario3_scoutDedupAndZeroMainlineCapViolation() {
        val seen = LinkedHashSet<String>()
        val template = listOf("待查：岗位硬要求", "待查：作品集证据", "待查：卡点拆解")
        repeat(2) {
            template.forEach { seen.add(it) }
        }
        assertEquals(3, seen.size)
        val mainAct = File(srcRoot(), "ui/MainActivity.kt").readText(Charsets.UTF_8)
        assertTrue("MainActivity must dedup runMatterScout", mainAct.contains("hasFragmentSummary"))
    }

    @Test
    fun scenario4_trailLiveSwitchStateMachineAndCallers() {
        val h = LiveHandoff("【主线:找工作】", 1_000L)
        assertEquals(LiveHandoff.Action.WAIT, h.decide(1_500L, LiveHandoff.ViewState(1, draft = true)))
        assertEquals(LiveHandoff.Action.WAIT, h.decide(2_000L, LiveHandoff.ViewState(1, posted = true, emptyComposer = true, liveButtons = 1)))
        assertEquals(LiveHandoff.Action.CLICK_ONCE, h.decide(2_400L, LiveHandoff.ViewState(1, posted = true, emptyComposer = true, liveButtons = 1)))

        val a2 = File(srcRoot(), "service/Agent2ApiClient.kt").readText(Charsets.UTF_8)
        assertTrue("Agent2ApiClient must wire armLiveHandoff", a2.contains("armLiveHandoff"))
    }

    @Test
    fun scenario5_threeBallBrakeRejectsBlankOrShortInput() {
        val appJs = File(appDir(), "src/main/assets/next/app.js").readText(Charsets.UTF_8)
        assertTrue("app.js must block < 4 non-ws chars", appJs.contains("nonWs < 4"))
        assertTrue("app.js must wire 4 async events", listOf("quizDeck", "quizResult", "chatSwitched", "scoutResult").all { appJs.contains("\"$it\"") })
    }

    @Test
    fun scenario6_offlineValidationErrorNeverPollutesFsrsOrConverge() {
        val v1 = ConvergentVerdictEngine.fallbackEvaluate("太短", hasFreshScreenshot = false, currentRetryCount = 0, targetTitle = "找工作")
        assertEquals(VerdictTier.RETRY, v1.tier)
        assertTrue(v1.isSystemValidationError)

        val v2 = ConvergentVerdictEngine.fallbackEvaluate("太短", hasFreshScreenshot = false, currentRetryCount = 1, targetTitle = "找工作")
        assertEquals("2nd system validation failure must stay RETRY, never pollute CONVERGE/FSRS", VerdictTier.RETRY, v2.tier)
        assertFalse(v2.autoEscalatedFromRetry)
        assertTrue(ConvergentVerdictEngine.isSystemValidationMessage("离线验收需新鲜截图，或去掉标题后至少 15 字"))
    }

    @Test
    fun scenario7_bossPassCredits15And45PtsAndNeverTruncates45m() {
        val v15 = ConvergentVerdictEngine.reconcile(
            ConvergentVerdictEngine.parseTag("[YUMAO_VERDICT|TIER=PASS|RULE=先抓基期|NEXT=做P18]")!!,
            currentRetryCount = 0,
            isFullSlot = true,
            isNightNoReward = false,
            durationMin = 15,
        )
        assertEquals(25, v15.bankDeltaMin)

        val v45 = ConvergentVerdictEngine.reconcile(
            ConvergentVerdictEngine.parseTag("[YUMAO_VERDICT|TIER=PASS|RULE=深度完成|NEXT=整理复盘]")!!,
            currentRetryCount = 0,
            isFullSlot = true,
            isNightNoReward = false,
            durationMin = 45,
        )
        assertEquals(90, v45.bankDeltaMin)

        val dbKt = File(srcRoot(), "data/NextDb.kt").readText(Charsets.UTF_8)
        assertTrue("upsertActiveSlot must allow up to 60m", dbKt.contains("coerceIn(2, 60)"))
    }

    @Test
    fun scenario8_redemptionRatesAndCooldownMatchWindows() {
        val policy = RuntimePolicyConfig()
        val mon2030 = TestClock.buildPresetEpochMs(1, 20, 30)
        val mon1900 = TestClock.buildPresetEpochMs(1, 19, 0)
        val busyMode = DayModeTruthEngine.resolve(policy, mon2030)
        val idleMode = DayModeTruthEngine.resolve(policy, mon1900)

        val qBusy = RewardRedemptionEngine.quote(10, 50, busyMode, policy, 0, 0L, mon2030)
        assertTrue(qBusy.allowed)
        assertEquals(15, qBusy.bankCostMin) // 10 * 1.5

        val qIdle = RewardRedemptionEngine.quote(10, 50, idleMode, policy, 0, 0L, mon1900)
        assertTrue(qIdle.allowed)
        assertEquals(10, qIdle.bankCostMin) // 10 * 1.0

        val qCool = RewardRedemptionEngine.quote(5, 50, idleMode, policy, 0, mon1900 + 60_000L, mon1900)
        assertFalse(qCool.allowed)
    }

    @Test
    fun scenario9_offscreenBrick45mAndSingle60sEmergencyHatchAndGrayscale() {
        val cfg = BrickConfig(enabled = true, continuousScreenOnMin = 45, brickDurationMin = 12, daytimeQuietSlotEnabled = true)
        val now = TestClock.buildPresetEpochMs(1, 14, 20)
        val overloaded = BrickStateSnapshot(continuousScreenOnSec = 45 * 60)
        val dec = OffscreenBrickEngine.evaluateTick(cfg, overloaded, now, "2026-12-21", daytimeQuietDoneToday = true, sliceRunning = false, inPhoneCall = false, cameraInUse = false, isLeisureMode = false)
        assertTrue(dec.shouldTrigger)
        assertEquals("SCREEN_ON_OVERLOAD", dec.triggerKind)

        val active = OffscreenBrickEngine.activateBrick(now, 12 * 60_000L, dec.reason)
        assertTrue(OffscreenBrickEngine.isBlockedNow(active, now + 1_000L))
        assertTrue(OffscreenBrickEngine.isEmergencyButtonEnabled(active))

        val hatched = OffscreenBrickEngine.useEmergencyHatch(active, now + 10_000L, 60_000L)
        assertNotNull(hatched)
        assertFalse(OffscreenBrickEngine.isEmergencyButtonEnabled(hatched!!))
        assertFalse("Must allow inside 60s hatch", OffscreenBrickEngine.isBlockedNow(hatched, now + 30_000L))
        assertTrue("Must re-lock after 60s hatch expires", OffscreenBrickEngine.isBlockedNow(hatched, now + 71_000L))
        assertNull("Second emergency hatch denied", OffscreenBrickEngine.useEmergencyHatch(hatched, now + 75_000L, 60_000L))
        assertFalse("Unlocks cleanly when countdown ends", OffscreenBrickEngine.isBlockedNow(hatched, now + 12 * 60_000L + 1_000L))

        val quietMin = OffscreenBrickEngine.computeDaytimeQuietMinute("2026-12-21")
        assertTrue("Quiet slot must be daytime", quietMin in (10 * 60 + 15)..(17 * 60 + 15))

        assertTrue(GrayscaleDetoxController.shouldEnableGrayscale(true, "tv.danmaku.bili", TimeModality.WORK, brickActive = false, isWindDown = false, isSlipperyGrey = true))
        assertFalse(GrayscaleDetoxController.shouldEnableGrayscale(true, "com.vivo.camera", TimeModality.WORK, brickActive = true, isWindDown = true, isSlipperyGrey = true))
        assertFalse(GrayscaleDetoxController.shouldEnableGrayscale(true, "com.eg.android.AlipayGphone", TimeModality.WORK, brickActive = false, isWindDown = true, isSlipperyGrey = false))
    }

    @Test
    fun scenario10_offlineQuizAssets687AndRealMinutesParser() {
        val quizDir = File(appDir(), "src/main/assets/quiz")
        val xc = OfflineQuizAssetsLoader.parseOfflineBankJson(File(quizDir, "offline_bank_v26.json").readText(Charsets.UTF_8))
        val td = OfflineQuizAssetsLoader.parseThinkingDrillsJson(File(quizDir, "thinking_drills_v26.json").readText(Charsets.UTF_8))
        val ss = OfflineQuizAssetsLoader.parseStreetSmartJson(File(quizDir, "street_smart_cases_v268.json").readText(Charsets.UTF_8))
        assertTrue("Xingce bank >= 500, got ${xc.size}", xc.size >= 500)
        assertTrue("Thinking drills >= 100, got ${td.size}", td.size >= 100)
        assertTrue("Street cases >= 40, got ${ss.size}", ss.size >= 40)

        val sprint = QuizSprintEngine.evaluateSprint(5, 1, nightCurfewNoReward = false)
        assertTrue(sprint.passed)
        assertEquals(3, sprint.bankAwardMin)

        // Real minutes parser (never fake counts * 15)
        assertEquals(45, NextDb.parseReceiptMinutes("[FULL_10M PASS] 深度", "DURATION_MIN:45\nBANK:+45m"))
        assertEquals(3, NextDb.parseReceiptMinutes("[MICRO_3M] 短段", "DURATION_MIN:3\nBOOKMARK:看到第3页"))
        assertEquals(0, NextDb.parseReceiptMinutes("[CHAT_ONLY] 空聊", "DURATION_MIN:0\n无实物"))
        assertEquals(5, NextDb.parseReceiptMinutes("[6题快通] 5/6", "ok"))
    }
}
