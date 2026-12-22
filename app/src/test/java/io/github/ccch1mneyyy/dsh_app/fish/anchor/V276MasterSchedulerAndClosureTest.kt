package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.*
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorLiveNotifListener
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.EntertainmentFreezeController
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class V276MasterSchedulerAndClosureTest {
    private fun appDir(): File = listOf(File("app"), File(".")).first { File(it, "src/main/AndroidManifest.xml").exists() }
    private fun srcRoot(): File = File(appDir(), "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor")

    @Test
    fun systemFrameworkAndNoLauncherPackagesNeverMisblocked() {
        assertTrue(ProtectedAppPolicy.isSystemFrameworkPackage("com.vivo.doubleinstance", isSystemFlag = false, hasLauncherEntry = true))
        assertTrue(ProtectedAppPolicy.isSystemFrameworkPackage("com.android.systemui", isSystemFlag = true, hasLauncherEntry = false))
        assertTrue(ProtectedAppPolicy.isSystemFrameworkPackage("com.thirdparty.plugin", isSystemFlag = false, hasLauncherEntry = false))
        assertTrue(ProtectedAppPolicy.isSystemFrameworkPackage("com.thirdparty.sys", isSystemFlag = true, hasLauncherEntry = true))
        assertFalse(ProtectedAppPolicy.isSystemFrameworkPackage("com.ss.android.ugc.aweme", isSystemFlag = false, hasLauncherEntry = true))
    }

    @Test
    fun windowCumulativeCapAndSharedGreyReservoirWork() {
        val policy = RuntimePolicyConfig()
        val cfg = policy.threeTier.normalized()
        assertEquals(1, cfg.bufferDailyMaxPasses)
        assertEquals(180, cfg.bufferDailyCapMin)

        val mon0900 = DayModeTruthEngine.resolve(policy, TestClock.buildPresetEpochMs(1, 9, 0))
        val mon1400 = DayModeTruthEngine.resolve(policy, TestClock.buildPresetEpochMs(1, 14, 0))
        val mon1900 = DayModeTruthEngine.resolve(policy, TestClock.buildPresetEpochMs(1, 19, 0))
        val mon2030 = DayModeTruthEngine.resolve(policy, TestClock.buildPresetEpochMs(1, 20, 30))
        val sat1000 = DayModeTruthEngine.resolve(policy, TestClock.buildPresetEpochMs(6, 10, 0))
        val thu2345 = DayModeTruthEngine.resolve(policy, TestClock.buildPresetEpochMs(4, 23, 45))

        assertEquals(15, MasterSchedulerEngine.windowCumulativeCapMin(mon0900, mon0900.minuteOfDay, false, cfg))
        assertEquals(60, MasterSchedulerEngine.windowCumulativeCapMin(mon1400, mon1400.minuteOfDay, false, cfg))
        assertEquals(105, MasterSchedulerEngine.windowCumulativeCapMin(mon1900, mon1900.minuteOfDay, false, cfg))
        assertEquals(180, MasterSchedulerEngine.windowCumulativeCapMin(mon2030, mon2030.minuteOfDay, false, cfg))
        assertEquals(180, MasterSchedulerEngine.windowCumulativeCapMin(mon0900, mon0900.minuteOfDay, true, cfg))
        assertEquals(45, MasterSchedulerEngine.windowCumulativeCapMin(sat1000, sat1000.minuteOfDay, false, cfg))
        assertEquals(0, MasterSchedulerEngine.windowCumulativeCapMin(thu2345, thu2345.minuteOfDay, false, cfg))

        // Morning window cap blocks spending beyond 15m
        val blockedMorning = RewardRedemptionEngine.quote(15, 200, mon0900, policy, entTotalTodaySec = 15 * 60, 0L, mon0900.minuteOfDay.toLong())
        assertFalse(blockedMorning.allowed)
        // After 1 free pass, grey zone shares the 180m reservoir and opens redeem prompt instead of hard dead cap
        val greyAfterFree = ThreeTierLockEngine.evaluate(
            ThreeTierLockInput(
                frontPackage = "tv.danmaku.bili", isBufferUtility = true, dayMode = mon2030, policy = policy,
                pkgUsedTodaySec = 30 * 60, entTotalTodaySec = 30 * 60, bufferPassesUsedToday = 1,
            ),
        )
        assertEquals(ThreeTierDecisionKind.HARD_BLOCK_BLACKLIST, greyAfterFree.kind)
        assertEquals(LockTier.BUFFER_TIMED, greyAfterFree.tier)
        assertTrue(greyAfterFree.remainingCapSec == 150 * 60)
    }

    @Test
    fun impulseTriageParksToolModdingInto2130WhileCoreJobPasses() {
        val policy = RuntimePolicyConfig()
        val busy = DayModeTruthEngine.resolve(policy, TestClock.buildPresetEpochMs(1, 10, 0))
        val snap = WorldStateSnapshot(
            nowMs = 1_734_660_000_000L, dayKey = "2026-12-22", dayMode = busy,
            topMainlineTitle = "找工作", topMainlineNextStep = "投递 3 份后端岗", pendingParkingLotCount = 1,
        )
        val parked = MasterSchedulerEngine.triageIntent("我想重构一下app顺便改AI", snap)
        assertTrue(parked.parked)
        assertTrue(parked.reply.contains("21:30"))
        assertTrue(parked.reply.contains("今日已存 2 条"))

        val allowed = MasterSchedulerEngine.triageIntent("我要改简历项目二量化数据准备下午面试", snap)
        assertFalse(allowed.parked)
        assertEquals("READY_TO_SERVE", MasterSchedulerEngine.evaluateStateGate(snap, false, true).kind)
        assertEquals("FORCED_MEDITATION", MasterSchedulerEngine.evaluateStateGate(snap.copy(greySwitchCount45m = 6), false, true).kind)
        assertEquals("LOW_BATTERY", MasterSchedulerEngine.evaluateStateGate(snap.copy(batteryPct = 12, isCharging = false), false, true).kind)
    }

    @Test
    fun jobNotificationAutoCaptureMatchesAndMasks() {
        val hit = AnchorLiveNotifListener.matchJobAutoCapture("com.hpbr.bosszhipin", "面试邀约", "您好，邀请您面试高级后端工程师，请确认时间并准备自我介绍与项目经验详情")
        assertNotNull(hit)
        assertTrue(hit!!.isInterviewOrTest)
        assertTrue(hit.summary.length <= 48)
        assertNull(AnchorLiveNotifListener.matchJobAutoCapture("com.ss.android.ugc.aweme", "面试邀约", "短视频推送"))
    }

    @Test
    fun scheduleBlocksParseAndWriteCleanlyIntoLadder() {
        val raw = listOf(
            mapOf("title" to "精准投递", "next_step" to "投递 3 个目标岗", "duration_min" to 15),
            mapOf("title" to "简历拷打", "next_step" to "量化项目二指标", "duration_min" to 15, "need_gemini" to true),
        )
        val blocks = MasterSchedulerEngine.parseBlocks(raw)
        assertEquals(2, blocks.size)
        val ladderJson = MasterSchedulerEngine.applyBlocksToLadder("", "旧步骤", blocks, replaceAll = false)
        val steps = LegoBlockScheduler.parseLadder(ladderJson)
        assertEquals(1, steps.count { it.state == "ready" })
        assertEquals("投递 3 个目标岗", LegoBlockScheduler.currentReadyStep(steps)?.title)
    }

    @Test
    fun uiRemovedManualLeisureAndHasBigFishControls() {
        val html = File(appDir(), "src/main/assets/next/index.html").readText(Charsets.UTF_8)
        assertFalse(html.contains("""data-mode="LEISURE""""))
        assertTrue(html.contains("""id="btnOpenBigFishChat""""))
        assertTrue(html.contains("""id="btnOpenPlanFromP02""""))
        assertTrue(html.contains("""id="btnApplyAllPlanBlocks""""))
        assertTrue(html.contains("""id="parkingLotBar""""))
        assertTrue(html.contains("""data-atab="GENTLE""""))
        val a11y = File(srcRoot(), "service/AnchorA11yService.kt").readText(Charsets.UTF_8)
        assertTrue(a11y.contains("performGlobalAction(GLOBAL_ACTION_HOME)"))
        assertTrue(a11y.contains("isSystemFrameworkPackage"))
    }

    @Test
    fun passClampAllows35And45AndCapsAt60() {
        assertEquals(35, EntertainmentFreezeController.clampPassMinutes(35))
        assertEquals(45, EntertainmentFreezeController.clampPassMinutes(45))
        assertEquals(60, EntertainmentFreezeController.clampPassMinutes(90))
        assertEquals(1, EntertainmentFreezeController.clampPassMinutes(0))
    }

    @Test
    fun autoCaptureUidDedupesByDayNotPostTime() {
        val u1 = AnchorLiveNotifListener.buildAutoCaptureUid("com.hpbr.bosszhipin", "2026-12-22", "面试邀约  高级后端")
        val u2 = AnchorLiveNotifListener.buildAutoCaptureUid("com.hpbr.bosszhipin", "2026-12-22", "面试邀约 高级后端")
        val u3 = AnchorLiveNotifListener.buildAutoCaptureUid("com.hpbr.bosszhipin", "2026-12-23", "面试邀约 高级后端")
        assertEquals(u1, u2)
        assertNotEquals(u1, u3)
    }

    @Test
    fun offlineMiddayScheduleCueDetectsOutdoorAndInterview() {
        val outdoor = MasterSchedulerEngine.detectMiddayScheduleCue("骑车去爷爷奶奶家 40 分钟")
        assertNotNull(outdoor)
        assertEquals("OUTDOOR_PAUSE", outdoor!!.kind)
        assertEquals(40, outdoor.minutes)
        assertEquals("ENTER_OUTDOOR_PAUSE", outdoor.cardAction)

        val interview = MasterSchedulerEngine.detectMiddayScheduleCue("下午3点突然有个技术面试")
        assertNotNull(interview)
        assertEquals("URGENT_INTERVIEW", interview!!.kind)
        assertEquals("REPLACE_PLAN_BLOCKS", interview.cardAction)
        val parsed = MasterSchedulerEngine.parseBlocks(AnchorJson.parse(interview.cardValue))
        assertEquals(1, parsed.size)
        assertEquals(25, parsed.first().durationMin)
    }

    @Test
    fun phoenixKeepaliveMeshAndSafeSelfHealerWired() {
        val rx = File(srcRoot(), "service/RefreezeAlarmReceiver.kt").readText(Charsets.UTF_8)
        assertTrue(rx.contains("goAsync()"))
        assertTrue(rx.contains("setAlarmClockCompat(ctx, nowMs + 20 * 60_000L"))
        assertTrue(rx.contains("PARTIAL_WAKE_LOCK"))

        val healer = File(srcRoot(), "service/A11ySelfHealer.kt").readText(Charsets.UTF_8)
        assertTrue(healer.contains("enableOnlyViaSecureSettings"))
        assertTrue(healer.contains("PARTIAL_WAKE_LOCK"))
        assertTrue(healer.contains("SYSTEM_EXEMPT_FROM_HIBERNATION"))

        val app = File(srcRoot(), "YumaoApplication.kt").readText(Charsets.UTF_8)
        assertTrue(app.contains("scheduleGuardianRevive"))
        assertTrue(app.contains("app_cold_start"))

        val notif = File(srcRoot(), "service/AnchorLiveNotifListener.kt").readText(Charsets.UTF_8)
        assertTrue(notif.contains("ensureGuardianMeshAlive"))

        val a11y = File(srcRoot(), "service/AnchorA11yService.kt").readText(Charsets.UTF_8)
        assertTrue(a11y.contains("a11y_connected"))
        assertTrue(a11y.contains("a11y_watchdog"))
    }
}
