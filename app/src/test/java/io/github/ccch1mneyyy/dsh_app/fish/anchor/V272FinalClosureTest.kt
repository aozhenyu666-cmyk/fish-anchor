package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ConvergentVerdictEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayModeTruthEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchGovernor
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DraftBatonPhase
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DualModeStrategistEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiTriggerContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiTriggerPacketEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiTriggerScenario
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveCompanionEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveHandoff
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LockTier
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MicroPingCheckinEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MicroPingVerifyInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ObsidianIndexEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RewardRedemptionEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RuntimePolicyConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ThreeTierDecisionKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ThreeTierLockEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ThreeTierLockInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Calendar
import java.util.TimeZone

class V272FinalClosureTest {
    private fun appDir(): File =
        listOf(File("app"), File(".")).first { File(it, "src/main/AndroidManifest.xml").exists() }

    private fun srcRoot(): File =
        File(appDir(), "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor")

    @Test
    fun liveHandoffAndDraftBatonWorkWithoutLegacyHeartbeatTts() {
        val h = LiveHandoff("[MK]", 1_000L)
        assertEquals(LiveHandoff.Action.WAIT, h.decide(1_500L, LiveHandoff.ViewState(1, draft = true)))
        assertEquals(LiveHandoff.Action.WAIT, h.decide(2_000L, LiveHandoff.ViewState(1, posted = true, emptyComposer = true, liveButtons = 1)))
        assertEquals(LiveHandoff.Action.CLICK_ONCE, h.decide(2_400L, LiveHandoff.ViewState(1, posted = true, emptyComposer = true, liveButtons = 1)))

        val quota = LiveCompanionEngine.computeTextQuota(todayLiveSec = 600, todayGeminiTextUsedSec = 120)
        assertEquals(480, quota.earnedTextSec)
        assertFalse(quota.blocked)

        assertEquals(DraftBatonPhase.SOFT_HANDOFF_WARNING, LiveCompanionEngine.evaluateDraftToLiveBaton(false, 215).phase)
        assertEquals(DraftBatonPhase.BATON_DUE, LiveCompanionEngine.evaluateDraftToLiveBaton(false, 240).phase)
        assertEquals(DraftBatonPhase.LIVE_ACTIVE, LiveCompanionEngine.evaluateDraftToLiveBaton(true, 300).phase)

        val lceFile = File(srcRoot(), "core/LiveCompanionEngine.kt").readText(Charsets.UTF_8)
        assertFalse("Legacy fake heartbeat phrase must never return", lceFile.contains("还在，继续"))
    }

    @Test
    fun fiveGeminiTriggerScenariosInjectContextCleanly() {
        GeminiTriggerScenario.entries.forEach { sc ->
            val pkt = GeminiTriggerPacketEngine.buildPacket(
                sc,
                GeminiTriggerContext("2026-12-20", "找工作", "标出3条硬要求", 15, "先看证据"),
            )
            assertTrue(pkt.contains("找工作"))
            assertFalse("No PC MCP assumption", pkt.contains("brain_dispatch_phone"))
        }
    }

    @Test
    fun microPingBlocksFluffCreditsTwoPtsAndJittersWithinRange() {
        val fluff = MicroPingCheckinEngine.verifyAndCredit(MicroPingVerifyInput("在学了", emptyList(), 0, 0L, 1000L))
        assertFalse(fluff.passed)
        assertEquals(0, fluff.earnedPoints)

        val good = MicroPingCheckinEngine.verifyAndCredit(MicroPingVerifyInput("刚改完后端简历第2段并投了3家公司", emptyList(), 0, 0L, 10_000_000L))
        assertTrue(good.passed)
        assertEquals(4, good.earnedPoints)

        val capped = MicroPingCheckinEngine.verifyAndCredit(MicroPingVerifyInput("又做了资料分析第15页的4道题", emptyList(), 4, 0L, 10_000_000L))
        assertEquals(0, capped.earnedPoints)

        (0..20).forEach { idx ->
            val d = MicroPingCheckinEngine.nextJitterDelayMin("2026-12-20", idx)
            assertTrue("jitter=$d out of 12..22", d in 12..22)
        }
    }

    @Test
    fun fourTierAppClassificationProtectsWechatAndEnforcesDiaryAndRates() {
        val policy = RuntimePolicyConfig()
        val cal2030 = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply {
            set(2026, Calendar.DECEMBER, 21, 20, 30, 0) // Mon 20:30 busy
        }
        val mode = DayModeTruthEngine.resolve(policy, cal2030.timeInMillis)
        assertTrue("20:30 must be in 20:00-22:00 evening study window", mode.isBusyWindow)
        assertEquals(180, policy.threeTier.workdayEntDailyHardCapMin)

        val wechat = ThreeTierLockEngine.evaluate(
            ThreeTierLockInput("com.tencent.mm", isUtilityGentle = true, dayMode = mode, policy = policy),
        )
        assertEquals(LockTier.UTILITY_GENTLE, wechat.tier)
        assertFalse(wechat.shouldKickHome)

        val bili = ThreeTierLockEngine.evaluate(
            ThreeTierLockInput("tv.danmaku.bili", isBufferUtility = true, dayMode = mode, policy = policy),
        )
        assertEquals(LockTier.BUFFER_TIMED, bili.tier)

        val diaryBlocked = ThreeTierLockEngine.evaluate(
            ThreeTierLockInput("com.ss.android.ugc.aweme", isEntertainmentBlacklist = true, diaryCheckinBlocked = true, dayMode = mode, policy = policy),
        )
        assertEquals(ThreeTierDecisionKind.HARD_BLOCK_DIARY_PENDING, diaryBlocked.kind)

        val blockedRedeem = RewardRedemptionEngine.quote(5, 50, mode, policy, 0, 0L, cal2030.timeInMillis, diaryRequiredPending = true)
        assertFalse(blockedRedeem.allowed)

        assertTrue(ProtectedAppPolicy.isSlipperyGreyPackage("com.baidu.tieba"))
        assertTrue(ProtectedAppPolicy.isUtilityGentlePackage("com.tencent.mm"))
        assertFalse(DispatchGovernor.isDiaryCheckinRequiredNow(cal2030.timeInMillis, false, 22 * 60))
    }

    @Test
    fun tieredThreeBallBrakeAndBossPointsAndObsidianMarkdown() {
        assertFalse(DualModeStrategistEngine.shouldRequireThreeBallBrake(10, "改写第2段", 0))
        assertTrue(DualModeStrategistEngine.shouldRequireThreeBallBrake(15, "改写第2段", 0))
        assertTrue(DualModeStrategistEngine.shouldRequireThreeBallBrake(10, "", 0))
        assertTrue(DualModeStrategistEngine.shouldRequireThreeBallBrake(10, "改写第2段", 1))

        assertEquals(25, ConvergentVerdictEngine.passBonusForDuration(15))
        assertEquals(90, ConvergentVerdictEngine.passBonusForDuration(45))

        val lm = ObsidianIndexEngine.buildLivingMemoryMarkdown(
            "2026-12-20",
            listOf("找工作｜拆JD"),
            listOf("注意反例"),
            listOf("半截就开跑"),
        )
        assertTrue("living_memory must be <= 30 lines", lm.lines().size <= 30)

        val dm = ObsidianIndexEngine.buildDiaryNoteMarkdown(
            "2026-12-20",
            "22:05",
            "今天拆完两个后端岗位JD并更新了简历第2段项目指标。",
            "Yumao_Inbox/assets/2026-12-20_2205.jpg",
            listOf("[FULL_10M PASS] 找工作"),
            "学习 45m",
        )
        assertTrue(dm.contains("![[Yumao_Inbox/assets/2026-12-20_2205.jpg]]"))
        assertTrue(dm.contains("status: pending_overseer"))
    }
}
