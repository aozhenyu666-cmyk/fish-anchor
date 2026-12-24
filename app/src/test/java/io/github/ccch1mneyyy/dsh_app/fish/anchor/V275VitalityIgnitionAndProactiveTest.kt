package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.*
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextPrefs
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class V275VitalityIgnitionAndProactiveTest {
    private fun appDir(): File =
        listOf(File("app"), File(".")).first { File(it, "src/main/AndroidManifest.xml").exists() }

    private fun srcRoot(): File =
        File(appDir(), "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor")

    @Test
    fun t1_fourCylinderIgnitionAndOffscreenA11yHeal() {
        val manifest = File(appDir(), "src/main/AndroidManifest.xml").readText(Charsets.UTF_8)
        assertTrue(manifest.contains("ACTION_A11Y_HEARTBEAT"))
        assertTrue(manifest.contains("ACTION_GUARDIAN_REVIVE"))

        val jobSrc = File(srcRoot(), "service/YumaoKeepAliveJobService.kt").readText(Charsets.UTF_8)
        assertTrue(jobSrc.contains("attemptAutoHealIfCooledDown"))
        assertTrue(jobSrc.contains("scheduleA11yHeartbeatAlarm"))

        val healerSrc = File(srcRoot(), "service/A11ySelfHealer.kt").readText(Charsets.UTF_8)
        assertTrue(healerSrc.contains("1_200L"))
        assertTrue(healerSrc.contains("2_500L"))
        assertTrue(healerSrc.contains("streak >= 2"))

        val guardSrc = File(srcRoot(), "service/AnchorGuardianService.kt").readText(Charsets.UTF_8)
        assertTrue(guardSrc.contains("if (NextPrefs.a11yGuardEnabled(app) && !a11yHealthy)"))
        assertTrue(guardSrc.contains("onTaskRemoved"))
    }

    @Test
    fun t2_strictDefaultClassifyClosesShoppingAndUnclassifiedLoophole() {
        val policy = RuntimePolicyConfig()
        assertTrue(policy.defaultStrictClassify)
        listOf("com.taobao.idlefish", "com.taobao.taobao", "com.xunmeng.pinduoduo", "com.jingdong.app.mall").forEach {
            assertTrue("$it must default to grey zone", ProtectedAppPolicy.isSlipperyGreyPackage(it))
            assertTrue("$it must default in hybrid buffer", it in NextPrefs.DEFAULT_HYBRID_BUFFER_PACKAGES)
        }
        val mode = DayModeTruthEngine.resolve(policy, TestClock.buildPresetEpochMs(1, 10, 0))
        val unclass = ThreeTierLockEngine.evaluate(
            ThreeTierLockInput("com.random.distraction.app", dayMode = mode, policy = policy, isUnclassifiedThirdParty = true),
        )
        assertEquals(LockTier.BUFFER_TIMED, unclass.tier)
        // Constitutional exemptions remain untouched
        assertTrue(ProtectedAppPolicy.isConstitutionalProtected("com.tencent.mm"))
        assertTrue(ProtectedAppPolicy.isConstitutionalProtected("com.eg.android.AlipayGphone"))
        assertTrue(ProtectedAppPolicy.isConstitutionalProtected("com.vivo.camera"))
        assertTrue(ProtectedAppPolicy.isConstitutionalProtected("com.google.android.apps.bard"))
    }

    @Test
    fun t3_largeReservoirNarrowGateComboRewardsAndVitality() {
        assertEquals(240, NextPrefs.BANK_MAX_MIN)
        assertEquals(20, NextPrefs.BANK_DEFAULT_MIN)
        assertEquals(7, HardVerificationEngine.MIN_ELAPSED_WALL_MIN)
        assertEquals(4, MicroPingCheckinEngine.REWARD_POINTS)

        val p = RuntimePolicyConfig()
        assertEquals(180, p.threeTier.workdayEntDailyHardCapMin)
        assertEquals(240, p.threeTier.weekendEntDailyHardCapMin)
        assertEquals(90, p.threeTier.highDopamineDailyCapMin)
        assertEquals(1.5, p.redemption.busyCostMultiplier, 0.001)
        assertEquals(15, p.redemption.busySinglePassMaxMin)
        assertEquals(35, p.redemption.idleSinglePassMaxMin)
        assertEquals(45, p.redemption.weekendSinglePassMaxMin)

        // High-dopamine sub-pool cap blocks Douyin while preserving remaining total reservoir
        val mon1900 = TestClock.buildPresetEpochMs(1, 19, 0)
        val idle = DayModeTruthEngine.resolve(p, mon1900)
        val hdBlocked = RewardRedemptionEngine.quote(15, 200, idle, p, entTotalTodaySec = 95 * 60, 0L, mon1900, isHighDopaminePkg = true, highDopamineTodaySec = 90 * 60)
        assertFalse(hdBlocked.allowed)
        val longVidAllowed = RewardRedemptionEngine.quote(35, 200, idle, p, entTotalTodaySec = 95 * 60, 0L, mon1900, isHighDopaminePkg = false, dailyQuotaMet = true)
        assertTrue(longVidAllowed.allowed)
        assertEquals(35, longVidAllowed.grantedPassMin)
        val winClamped = RewardRedemptionEngine.quote(35, 200, idle, p, entTotalTodaySec = 95 * 60, 0L, mon1900, isHighDopaminePkg = false, dailyQuotaMet = false)
        assertTrue(winClamped.allowed)
        assertEquals(10, winClamped.grantedPassMin)

        // Reward ladder + 1.25x combo from 2nd full block + CONVERGE_5M +10
        assertEquals(15, ConvergentVerdictEngine.passBonusForDuration(8, 0))
        assertEquals(25, ConvergentVerdictEngine.passBonusForDuration(15, 0))
        assertEquals(55, ConvergentVerdictEngine.passBonusForDuration(30, 0))
        assertEquals(90, ConvergentVerdictEngine.passBonusForDuration(45, 0))
        assertEquals(32, ConvergentVerdictEngine.passBonusForDuration(15, 1))
        val c5 = ConvergentVerdictEngine.reconcile(
            ConvergentVerdictEngine.parseTag("[YUMAO_VERDICT|TIER=PASS|RULE=修补完|NEXT=继续]")!!,
            0, isFullSlot = false, isNightNoReward = false, isConverge5m = true,
        )
        assertEquals(10, c5.bankDeltaMin)

        // Vitality dual-track deltas & 3/6/8 slot mapping
        val (m0, b0) = VitalityAndEnergyEngine.initialMorning(true)
        assertEquals(95, m0); assertEquals(90, b0)
        assertEquals(85 to 90, VitalityAndEnergyEngine.initialMorning(false))
        listOf("ui/EnforcerGateActivity.kt", "core/GeminiTriggerPacketEngine.kt", "service/ObsidianSafSyncService.kt").forEach { rel ->
            assertFalse("$rel must not hardcode /120", File(srcRoot(), rel).readText(Charsets.UTF_8).contains("/120"))
        }
        assertEquals(83 to 90, VitalityAndEnergyEngine.applyDelta(m0, b0, "DEEP_SLICE"))
        assertEquals(80 to 90, VitalityAndEnergyEngine.applyDelta(m0, b0, "GREY_SLIP_15M"))
        assertEquals(100 to 90, VitalityAndEnergyEngine.applyDelta(90, 90, "MEDITATION"))
        assertEquals(88 to 92, VitalityAndEnergyEngine.applyDelta(70, 80, "L0_RECOVERY"))
        assertEquals(75 to 80, VitalityAndEnergyEngine.applyDelta(50, 60, "MIDDAY_REST"))
        assertEquals(90 to 78, VitalityAndEnergyEngine.applyDelta(90, 90, "SCREEN_ON_15M"))
        assertEquals(8, VitalityAndEnergyEngine.recommendFromMental(80).targetSlots)
        assertEquals(6, VitalityAndEnergyEngine.recommendFromMental(50).targetSlots)
        assertEquals(3, VitalityAndEnergyEngine.recommendFromMental(20).targetSlots)
        assertTrue(VitalityAndEnergyEngine.recommendFromMental(20).recommendVoiceOnly)
    }

    @Test
    fun t4_voiceSpeakerAndForcedMeditationExist() {
        val voice = File(srcRoot(), "service/YumaoVoiceSpeaker.kt").readText(Charsets.UTF_8)
        assertFalse(voice.contains("TelemetryBlackbox"))
        assertTrue(voice.contains("0.90f"))
        val med = File(srcRoot(), "service/MeditationCuePlayer.kt").readText(Charsets.UTF_8)
        assertTrue(med.contains("0.68") && med.contains("0.72") && med.contains("0.55"))
        val gate = File(srcRoot(), "ui/EnforcerGateActivity.kt").readText(Charsets.UTF_8)
        assertTrue(gate.contains("MODE_FORCED_MEDITATION"))
    }

    @Test
    fun t5_proactiveServeAndRelaxedIdleLive() {
        assertFalse(RuntimePolicyConfig().allDayStudyLiveEnforce)
        val gate = File(srcRoot(), "ui/EnforcerGateActivity.kt").readText(Charsets.UTF_8)
        assertTrue(gate.contains("MODE_UNLOCK_SERVE"))
        val guard = File(srcRoot(), "service/AnchorGuardianService.kt").readText(Charsets.UTF_8)
        assertTrue(guard.contains("BioCognitiveCoordinator.onSensoryTick"))
    }

    @Test
    fun t6_scoutDedupQuizExplainAndNoBannedCopy() {
        assertEquals(NextDb.normalizeScoutKey("待查： 岗位硬要求？"), NextDb.normalizeScoutKey("待查:岗位硬要求"))
        val html = File(appDir(), "src/main/assets/next/index.html").readText(Charsets.UTF_8)
        assertTrue(html.contains("""id="quizExplain""""))
        listOf("index.html", "app.js").forEach { n ->
            val txt = File(appDir(), "src/main/assets/next/$n").readText(Charsets.UTF_8)
            assertFalse("$n contains banned 峰价", txt.contains("峰价"))
            assertFalse("$n contains banned 谷价", txt.contains("谷价"))
        }
    }
}
