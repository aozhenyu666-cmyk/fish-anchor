package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorAction
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorRuntimeState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorStateMachine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorTickInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BrainToolCall
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BrainToolType
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DynamicModalSpec
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GovernanceProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveSignalsSnapshot
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MaintenanceWindowPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ModalOption
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PackageFreezePolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SafeForegroundPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V60GovernanceHubTest {
    private val cfg = AnchorConfig(
        whitelistOnlyFreezeMode = true,
        autoFreezeNewInstalls = true,
        examDefaultMin = 120,
        examHardCapMin = 300,
        examHeartbeatIntervalMin = 25,
        pureBrickMaxMin = 30,
    )
    private val ownPkg = "io.github.ccch1mneyyy.dsh_app.fish.anchor"

    @Test
    fun `whitelist only freeze excludes tools, system, and permitted exam packages while catching new installs`() {
        val installed = listOf(
            "com.example.randomgame",
            "com.ss.android.ugc.aweme",
            "md.obsidian",
            "tv.danmaku.bili",
            "com.tencent.mm",
            "com.android.phone",
            "com.google.android.apps.bard",
        )
        val targets = PackageFreezePolicy.resolveWhitelistOnlyTargets(
            installedThirdPartyPkgs = installed,
            config = cfg,
            ownPackage = ownPkg,
            activePermitPkg = "com.tencent.mm",
            extraExamAllowed = listOf("tv.danmaku.bili"),
        )
        assertTrue("com.example.randomgame" in targets)
        assertTrue("com.ss.android.ugc.aweme" in targets)
        assertFalse("md.obsidian" in targets)
        assertFalse("com.tencent.mm" in targets)
        assertFalse("tv.danmaku.bili" in targets)
        assertFalse("com.android.phone" in targets)
        assertFalse("com.google.android.apps.bard" in targets)

        // New install or reinstall during exam/focus must freeze immediately
        assertTrue(PackageFreezePolicy.shouldAutoFreezeNewInstall("com.new.game", cfg, AnchorState.EXAM_SESSION, ownPkg))
        assertFalse(PackageFreezePolicy.shouldAutoFreezeNewInstall("com.new.game", cfg, AnchorState.FREE_WINDOW, ownPkg))
        assertFalse(PackageFreezePolicy.shouldAutoFreezeNewInstall("md.obsidian", cfg, AnchorState.EXAM_SESSION, ownPkg))
    }

    @Test
    fun `hard safety cage clamps brick, exam 2h default to 5h cap, and rejects L1 permits`() {
        val brick = GovernanceProtocol.clampToolCall(
            BrainToolCall(BrainToolType.BRICK_SCREEN, minutes = 999),
            cfg,
        )
        assertEquals(30, brick.minutes)

        val examDefault = GovernanceProtocol.clampToolCall(
            BrainToolCall(BrainToolType.START_EXAM_SESSION, minutes = 0, title = "申论专场"),
            cfg,
        )
        assertEquals(120, examDefault.minutes)

        val examCapped = GovernanceProtocol.clampToolCall(
            BrainToolCall(BrainToolType.START_EXAM_SESSION, minutes = 600),
            cfg,
        )
        assertEquals(300, examCapped.minutes)

        val rejectedL1 = GovernanceProtocol.clampToolCall(
            BrainToolCall(BrainToolType.GRANT_TEMP_APP, targetPkg = "com.ss.android.ugc.aweme", minutes = 10),
            cfg,
        )
        assertEquals(BrainToolType.REPLY_ONLY, rejectedL1.tool)
    }

    @Test
    fun `governance protocol parses brain json, dfy preset import, and dynamic modal schema roundtrip`() {
        val rawBrain = """
            ```json
            {
              "reply": "立刻进入 2 小时考场封场。",
              "moodTag": "考场督战",
              "actions": [
                {"tool": "START_EXAM_SESSION", "minutes": 120, "title": "行测资料分析专项", "checkpoints": ["做满30题"]},
                {"tool": "DB_UPSERT_MEMORY", "memoryCategory": "risk_deadline", "title": "社保核查", "reason": "确认缴费年限", "memoryDueDate": "2026-12-10"}
              ]
            }
            ```
        """.trimIndent()
        val dec = GovernanceProtocol.parseBrainDecision(rawBrain, cfg)
        assertNotNull(dec)
        assertEquals(2, dec!!.actions.size)
        assertEquals(120, dec.actions[0].minutes)
        assertEquals(BrainToolType.DB_UPSERT_MEMORY, dec.actions[1].tool)

        val presetRaw = """
            【DFY_PRESET】
            [
              {
                "id": "my_morning",
                "name": "早间行测2h",
                "mode": "EXAM_SESSION",
                "defaultMin": 120,
                "blocks": [{"id":"b1","title":"资料分析20题","durationMin":60,"deliverable":"拍照","rewardMin":10}],
                "checkpoints": ["回答反例"]
              }
            ]
        """.trimIndent()
        val presets = GovernanceProtocol.parseGeminiPresetProtocol(presetRaw)
        assertEquals(1, presets.size)
        assertEquals("my_morning", presets[0].id)
        assertEquals(120, presets[0].defaultMin)

        val modal = DynamicModalSpec(
            modalKind = DynamicModalSpec.KIND_EXAM_HEARTBEAT,
            badge = "考场心跳",
            title = "还在状态内吗",
            body = "选一项继续",
            options = listOf(ModalOption("keep", "继续", "keep_exam")),
            lockDismissSec = 8,
        )
        val decodedModal = DynamicModalSpec.fromJson(modal.toJson())
        assertNotNull(decodedModal)
        assertEquals(DynamicModalSpec.KIND_EXAM_HEARTBEAT, decodedModal!!.modalKind)
        assertEquals("keep_exam", decodedModal.options.first().actionHint)
    }

    @Test
    fun `exam session triggers periodic heartbeat and auto transitions to defense audit on expiry`() {
        val started = AnchorStateMachine.enterExamSession(
            runtime = AnchorRuntimeState(),
            nowElapsedMs = 10_000L,
            minutes = 120,
            title = "两小时真题封场",
            allowedPkgs = listOf("com.tencent.mm"),
            checkpoints = listOf("交出答题纸照片"),
            config = cfg,
        )
        assertEquals(AnchorState.EXAM_SESSION, started.state)

        // Allowed package inside exam works; entertainment is blocked
        assertTrue(
            SafeForegroundPolicy.evaluateVisiblePackages(
                listOf("com.tencent.mm"),
                AnchorState.EXAM_SESSION,
                cfg,
                ownPkg,
                extraAllowedPkgs = started.examAllowedPkgs,
            ).allowed,
        )
        assertFalse(
            SafeForegroundPolicy.evaluateVisiblePackages(
                listOf("com.ss.android.ugc.aweme"),
                AnchorState.EXAM_SESSION,
                cfg,
                ownPkg,
            ).allowed,
        )

        // Heartbeat fires after 25m
        val hbTick = AnchorStateMachine.evaluateTick(
            AnchorTickInput(
                nowElapsedMs = 10_000L + 25 * 60_000L,
                nowWallMs = 1_700_000_000_000L,
                dtSec = 2,
                dayKey = "2026-12-05",
                minuteOfDay = 10 * 60,
                config = cfg.copy(randomSilenceEnabled = false, proactivePopupEnabled = false),
                runtime = started,
                signals = LiveSignalsSnapshot(screenOn = true, frontPackage = "md.obsidian"),
                ownPackage = ownPkg,
                ownUiResumed = false,
                calibratorShowing = false,
            ),
        )
        assertEquals(AnchorAction.SHOW_EXAM_HEARTBEAT, hbTick.action)

        // Expiry transitions to DEFENSE_AUDIT & fires START_DEFENSE_AUDIT
        val endTick = AnchorStateMachine.evaluateTick(
            AnchorTickInput(
                nowElapsedMs = 10_000L + 120 * 60_000L + 1_000L,
                nowWallMs = 1_700_000_000_000L,
                dtSec = 2,
                dayKey = "2026-12-05",
                minuteOfDay = 12 * 60,
                config = cfg.copy(randomSilenceEnabled = false, proactivePopupEnabled = false),
                runtime = hbTick.nextRuntime,
                signals = LiveSignalsSnapshot(screenOn = true),
                ownPackage = ownPkg,
                ownUiResumed = false,
                calibratorShowing = false,
            ),
        )
        assertEquals(AnchorState.DEFENSE_AUDIT, endTick.nextRuntime.state)
        assertEquals(AnchorAction.START_DEFENSE_AUDIT, endTick.action)
    }

    @Test
    fun `maintenance window protects V6 high-privilege fields outside allowed hours`() {
        val sealedCfg = cfg.copy(onboardingSealed = true, whitelistOnlyFreezeMode = true, deviceOwnerUninstallBlock = true)
        val (enforced, blocked) = MaintenanceWindowPolicy.enforceProtectedUpdate(
            oldCfg = sealedCfg,
            newCfg = sealedCfg.copy(
                whitelistOnlyFreezeMode = false,
                deviceOwnerUninstallBlock = false,
                examHardCapMin = 60,
                autonomousBrainEnabled = false,
            ),
            minuteOfDay = 15 * 60,
        )
        assertTrue(blocked)
        assertTrue(enforced.whitelistOnlyFreezeMode)
        assertTrue(enforced.deviceOwnerUninstallBlock)
        assertEquals(300, enforced.examHardCapMin)
        assertFalse(enforced.autonomousBrainEnabled)
    }
}
