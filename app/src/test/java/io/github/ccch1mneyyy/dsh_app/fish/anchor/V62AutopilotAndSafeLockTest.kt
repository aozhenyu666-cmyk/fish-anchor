package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorAction
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorRuntimeState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorStateMachine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorTickInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AutopilotSchedulePolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GovernanceProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveSignalsSnapshot
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PackageFreezePolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PlaybookPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V62AutopilotAndSafeLockTest {
    private val ownPkg = "io.github.ccch1mneyyy.dsh_app.fish.anchor"

    @Test
    fun `wechat and browsers are permanently excluded from default gray zone and protected from freeze`() {
        assertFalse("com.tencent.mm" in PackageFreezePolicy.DEFAULT_GRAY_ZONE_PACKAGES)
        assertFalse("com.android.browser" in PackageFreezePolicy.DEFAULT_GRAY_ZONE_PACKAGES)
        assertFalse("com.android.chrome" in PackageFreezePolicy.DEFAULT_GRAY_ZONE_PACKAGES)
        assertTrue("tv.danmaku.bili" in PackageFreezePolicy.DEFAULT_GRAY_ZONE_PACKAGES)

        // Even if an upgraded config still contains legacy com.tencent.mm in grayZonePackages, immunity protects it
        val legacyCfg = AnchorConfig(
            whitelistOnlyFreezeMode = true,
            grayZonePackages = listOf("tv.danmaku.bili", "com.tencent.mm", "com.android.browser"),
        )
        val targets = PackageFreezePolicy.allFreezeTargets(legacyCfg, ownPkg)
        assertFalse("com.tencent.mm" in targets)
        assertFalse("com.android.browser" in targets)
        assertTrue("tv.danmaku.bili" in targets)

        val whitelistTargets = PackageFreezePolicy.resolveWhitelistOnlyTargets(
            installedThirdPartyPkgs = listOf("com.tencent.mm", "com.eg.android.AlipayGphone", "com.example.game"),
            config = legacyCfg,
            ownPackage = ownPkg,
        )
        assertFalse("com.tencent.mm" in whitelistTargets)
        assertFalse("com.eg.android.AlipayGphone" in whitelistTargets)
        assertTrue("com.example.game" in whitelistTargets)

        assertFalse(PackageFreezePolicy.shouldAutoFreezeNewInstall("com.tencent.mm", legacyCfg, AnchorState.EXAM_SESSION, ownPkg))
        assertTrue("com.tencent.mm" in PackageFreezePolicy.allUnfreezeTargets(legacyCfg, ownPkg))
    }

    @Test
    fun `gemini preset protocol parses startTime and wakeAction fields`() {
        val raw = """
            【DFY_PRESET】
            [
              {
                "id": "morning_drill",
                "name": "早间数量专项",
                "mode": "EXAM_SESSION",
                "startTime": "9:30",
                "wakeAction": "打开平板第1页并倒水坐到书桌前",
                "defaultMin": 90,
                "blocks": [{"id": "b1", "title": "行测20题", "durationMin": 90, "deliverable": "拍草稿", "rewardMin": 10}],
                "checkpoints": ["口述1道错题陷阱"]
              }
            ]
        """.trimIndent()
        val parsed = GovernanceProtocol.parseGeminiPresetProtocol(raw)
        assertEquals(1, parsed.size)
        val p = parsed.first()
        assertEquals("09:30", p.startTime)
        assertEquals("打开平板第1页并倒水坐到书桌前", p.wakeAction)
        assertEquals(90, p.defaultMin)
    }

    @Test
    fun `autopilot schedule triggers at slot startTime and downshifts to 15m after missed slots`() {
        val cfg = AnchorConfig(lockEnabled = true, autopilotScheduleEnabled = true)
        val slots = listOf(
            PlaybookPreset(
                id = "slot_0930",
                name = "上午 2h 考场",
                mode = "EXAM_SESSION",
                defaultMin = 120,
                blocks = emptyList(),
                checkpoints = listOf("交出纸面笔记"),
                startTime = "09:30",
                wakeAction = "坐回书桌翻开真题本",
            ),
        )
        // Before 09:30 -> does not fire
        assertNull(AutopilotSchedulePolicy.evaluateScheduledSlot(slots, cfg, AnchorRuntimeState(), 9 * 60 + 29, 10_000L))

        // At 09:35 without prior misses -> triggers full 120m
        val normalTrigger = AutopilotSchedulePolicy.evaluateScheduledSlot(slots, cfg, AnchorRuntimeState(), 9 * 60 + 35, 20_000L)
        assertNotNull(normalTrigger)
        assertFalse(normalTrigger!!.downshifted)
        assertEquals(120, normalTrigger.effectiveMinutes)

        // Already triggered today -> deduplicated
        val alreadyTriggered = AnchorRuntimeState(triggeredAutopilotSlotIds = listOf(normalTrigger.slotId))
        assertNull(AutopilotSchedulePolicy.evaluateScheduledSlot(slots, cfg, alreadyTriggered, 9 * 60 + 40, 200_000L))

        // Earlier slot missed today -> downshifts to 15m warm-up
        val downshiftTrigger = AutopilotSchedulePolicy.evaluateScheduledSlot(
            slots,
            cfg,
            AnchorRuntimeState(missedSlotsToday = 1),
            9 * 60 + 35,
            30_000L,
        )
        assertNotNull(downshiftTrigger)
        assertTrue(downshiftTrigger!!.downshifted)
        assertEquals(15, downshiftTrigger.effectiveMinutes)
    }

    @Test
    fun `wake proof state machine reprompts every 5m up to 3 attempts then records missed slot`() {
        val cfg = AnchorConfig(lockEnabled = true)
        fun tickAt(rt: AnchorRuntimeState, elapsedMs: Long) = AnchorStateMachine.evaluateTick(
            AnchorTickInput(
                nowElapsedMs = elapsedMs,
                nowWallMs = 1_700_000_000_000L + elapsedMs,
                dtSec = 2,
                dayKey = "2026-12-05",
                minuteOfDay = 10 * 60,
                config = cfg,
                runtime = rt,
                signals = LiveSignalsSnapshot(screenOn = true, frontPackage = ownPkg, visibleAppPackages = setOf(ownPkg)),
                ownPackage = ownPkg,
                ownUiResumed = false,
                calibratorShowing = false,
            ),
        )

        var rt = AnchorRuntimeState(
            autopilotDayKey = "2026-12-05",
            pendingWakeProofTitle = "上午 2h 考场",
            wakeProofAttempts = 1,
            wakeProofRepromptElapsedMs = 300_000L,
        )

        val t1 = tickAt(rt, 300_001L)
        assertEquals(AnchorAction.REPROMPT_WAKE_PROOF, t1.action)
        assertEquals(2, t1.nextRuntime.wakeProofAttempts)
        rt = t1.nextRuntime

        val t2 = tickAt(rt, t1.nextRuntime.wakeProofRepromptElapsedMs + 1L)
        assertEquals(AnchorAction.REPROMPT_WAKE_PROOF, t2.action)
        assertEquals(3, t2.nextRuntime.wakeProofAttempts)
        rt = t2.nextRuntime

        val t3 = tickAt(rt, rt.wakeProofRepromptElapsedMs + 1L)
        assertEquals(AnchorAction.NONE, t3.action)
        assertEquals("", t3.nextRuntime.pendingWakeProofTitle)
        assertEquals(1, t3.nextRuntime.missedSlotsToday)
    }

    @Test
    fun `v62 anchor config defaults hide live clutter and persist safe lock flags`() {
        val def = AnchorConfig()
        assertFalse(def.showLiveControls)
        assertTrue(def.freezeOnlyDuringActiveSession)
        assertTrue(def.autopilotScheduleEnabled)

        val custom = def.copy(
            showLiveControls = true,
            freezeOnlyDuringActiveSession = false,
            autopilotScheduleEnabled = false,
        )
        val restored = AnchorConfig.fromJson(custom.toJson())
        assertTrue(restored.showLiveControls)
        assertFalse(restored.freezeOnlyDuringActiveSession)
        assertFalse(restored.autopilotScheduleEnabled)
    }
}
