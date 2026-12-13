package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ActiveBackpressureEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HeadsetCoachInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HeadsetCognitiveCoachEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewStage
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryEnforcementMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ThinkingGraphFlowEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedPolicyAction
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedPolicyInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedPopupPolicyEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V266ComprehensiveOptimizationsTest {

    @Test
    fun eveningWindDownEnforcesTier2FrictionEvenWithoutActiveDefenseWindow() {
        val decision = UnifiedPopupPolicyEngine.evaluate(
            UnifiedPolicyInput(
                frontPackage = "com.ss.android.ugc.news",
                isTier2Utility = true,
                nightCurfewStage = NightCurfewStage.EVENING_WIND_DOWN,
                defensiveLockActive = false,
                focusSliceRunning = false,
                wartimeActive = false,
                sanctuaryMode = SanctuaryEnforcementMode.TRIAL_SOFT,
            ),
        )
        assertEquals(UnifiedPolicyAction.PROGRESSIVE_FRICTION_GATE, decision.action)
    }

    @Test
    fun thinkingGraphR2FilterAndTwoStrikeAutoScaffoldWorkCleanly() {
        // Attempt 0 with buzzword -> rejected with R2_BUZZWORD, not scaffolded yet
        val v0 = ThinkingGraphFlowEngine.validateStep2Response("M4", "不要太卷加油", attemptCount = 0)
        assertFalse(v0.accepted)
        assertFalse(v0.scaffoldDowngraded)

        // Attempt 2 -> auto-downgrades to 2-option scaffold
        val v2 = ThinkingGraphFlowEngine.validateStep2Response("M4", "努力", attemptCount = 2)
        assertFalse(v2.accepted)
        assertTrue(v2.scaffoldDowngraded)
        assertEquals(2, v2.scaffoldOptions.size)

        // Tapping a scaffold choice settles immediately
        val vScaffold = ThinkingGraphFlowEngine.validateStep2Response(
            moveCode = "M4",
            userText = "",
            selectedOption = v2.scaffoldOptions.first(),
            attemptCount = 2,
        )
        assertTrue(vScaffold.accepted)
        assertTrue(vScaffold.takeawayRule.contains("M4"))

        val ping = ThinkingGraphFlowEngine.buildPingPongFollowUp("M2", "基期比重差", "分母用错")
        assertTrue(ping.contains("反例"))
    }

    @Test
    fun headsetCognitiveCoachRespectsQuietCooldownAndTriggersFsrsRecall() {
        val now = 1_760_000_000_000L
        // Quiet curfew blocks speaking
        val curfewBlocked = HeadsetCognitiveCoachEngine.evaluate(
            HeadsetCoachInput(
                headsetConnected = true,
                coachEnabled = true,
                hourOfDay = 23,
                minuteOfHour = 10,
                nowWallMs = now,
                lastSpokenWallMs = 0L,
                focusSliceRunning = false,
                idleOrDriftMin = 20,
                dueFsrsTopic = "基期比重差",
                currentBreakpoint = "资料分析",
                todayDoneSlots = 1,
            ),
        )
        assertFalse(curfewBlocked.shouldSpeak)
        assertEquals("QUIET_CURFEW", curfewBlocked.reasonCode)

        // Cooldown blocks speaking within 15m
        val cooled = HeadsetCognitiveCoachEngine.evaluate(
            HeadsetCoachInput(
                headsetConnected = true,
                coachEnabled = true,
                hourOfDay = 15,
                minuteOfHour = 0,
                nowWallMs = now,
                lastSpokenWallMs = now - 5 * 60_000L,
                focusSliceRunning = false,
                idleOrDriftMin = 20,
                dueFsrsTopic = "基期比重差",
                currentBreakpoint = "资料分析",
                todayDoneSlots = 1,
            ),
        )
        assertFalse(cooled.shouldSpeak)
        assertEquals("COOLDOWN", cooled.reasonCode)

        // Due FSRS + idle triggers blind recall M6
        val recall = HeadsetCognitiveCoachEngine.evaluate(
            HeadsetCoachInput(
                headsetConnected = true,
                coachEnabled = true,
                hourOfDay = 15,
                minuteOfHour = 0,
                nowWallMs = now,
                lastSpokenWallMs = now - 20 * 60_000L,
                focusSliceRunning = false,
                idleOrDriftMin = 9,
                dueFsrsTopic = "基期比重差",
                currentBreakpoint = "资料分析",
                todayDoneSlots = 1,
            ),
        )
        assertTrue(recall.shouldSpeak)
        assertEquals("FSRS_BLIND_RECALL", recall.reasonCode)
        assertEquals("M6", recall.suggestedMove)
    }

    @Test
    fun originOsAntiTamperCatchesLauncherAndAutoStartKeywords() {
        assertTrue(
            ActiveBackpressureEngine.isSettingsTamperTarget(
                frontPkg = "com.bbk.launcher2",
                windowTexts = listOf("语锚", "移除", "取消"),
                maintenanceWindowActive = false,
            ),
        )
        assertTrue(
            ActiveBackpressureEngine.isSettingsTamperTarget(
                frontPkg = "com.iqoo.secure",
                windowTexts = listOf("语锚", "禁止自启动"),
                maintenanceWindowActive = false,
            ),
        )
        assertTrue(
            ActiveBackpressureEngine.isSettingsTamperTarget(
                frontPkg = "com.android.settings",
                windowTexts = listOf("语锚", "停止运行"),
                maintenanceWindowActive = false,
            ),
        )
    }
}
