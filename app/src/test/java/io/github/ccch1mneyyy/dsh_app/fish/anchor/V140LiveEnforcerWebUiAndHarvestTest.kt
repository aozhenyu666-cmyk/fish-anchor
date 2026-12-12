package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AppTier
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AppTierGuardEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ArbiterContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ArbiterDecisionKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayPhase
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FocusArbiterEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiBridgeParser
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GuidedVisionButtonState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveEnforcerConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveGateContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LivePresenceEnforcerEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveTruthArbiter
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V140LiveEnforcerWebUiAndHarvestTest {

    @Test
    fun `live enforcer gates over WeChat and study after 5s and tracks manual close strikes`() {
        val now = 1_765_200_000_000L
        val cfg = LiveEnforcerConfig(enabled = true, graceSec = 5, enforceOverWeChat = true, enforceOverStudy = true)

        // Within 5s grace -> allow briefly
        val beforeGrace = LivePresenceEnforcerEngine.evaluateLiveGate(
            LiveGateContext(
                frontPackage = "com.tencent.mm",
                config = cfg,
                liveHardwareOnline = false,
                offlineSec = 3,
                nowMs = now,
            ),
        )
        assertFalse(beforeGrace.shouldShowGate)

        // At 5s offline -> penetrates WeChat and Study apps
        val gateWeChat = LivePresenceEnforcerEngine.evaluateLiveGate(
            LiveGateContext(
                frontPackage = "com.tencent.mm",
                config = cfg,
                liveHardwareOnline = false,
                offlineSec = 5,
                nowMs = now,
            ),
        )
        assertTrue(gateWeChat.shouldShowGate)

        val gateStudy = LivePresenceEnforcerEngine.evaluateLiveGate(
            LiveGateContext(
                frontPackage = "com.fenbi.android.servant",
                config = cfg,
                liveHardwareOnline = false,
                offlineSec = 6,
                isStudyPackage = true,
                nowMs = now,
            ),
        )
        assertTrue(gateStudy.shouldShowGate)

        // Authorized study media yields, and keeps 30s post-pause grace before re-arming
        val mediaYield = LivePresenceEnforcerEngine.evaluateLiveGate(
            LiveGateContext(
                frontPackage = "com.fenbi.android.servant",
                config = cfg,
                liveHardwareOnline = false,
                offlineSec = 20,
                authorizedStudyMediaPlaying = true,
                nowMs = now,
            ),
        )
        assertFalse(mediaYield.shouldShowGate)

        val paused10sAgo = LivePresenceEnforcerEngine.evaluateLiveGate(
            LiveGateContext(
                frontPackage = "com.fenbi.android.servant",
                config = cfg,
                liveHardwareOnline = false,
                offlineSec = 20,
                authorizedStudyMediaPlaying = false,
                mediaPausedAtMs = now - 10_000L,
                nowMs = now,
            ),
        )
        assertFalse(paused10sAgo.shouldShowGate)

        val paused35sAgo = LivePresenceEnforcerEngine.evaluateLiveGate(
            LiveGateContext(
                frontPackage = "com.fenbi.android.servant",
                config = cfg,
                liveHardwareOnline = false,
                offlineSec = 20,
                authorizedStudyMediaPlaying = false,
                mediaPausedAtMs = now - 35_000L,
                nowMs = now,
            ),
        )
        assertTrue(paused35sAgo.shouldShowGate)

        // Manual close strike escalation in 10m window: 1st = 0, 2nd = -5m + audit, 3rd = 180s cooldown
        val s1 = LivePresenceEnforcerEngine.recordManualClose(emptyList(), now - 120_000L, cfg)
        assertEquals(1, s1.recentManualKills)
        assertEquals(0, s1.bankPenaltyMin)

        val s2 = LivePresenceEnforcerEngine.recordManualClose(s1.updatedTimestamps, now - 60_000L, cfg)
        assertEquals(2, s2.recentManualKills)
        assertEquals(5, s2.bankPenaltyMin)
        assertTrue(s2.geminiAuditLine.contains("手动关断"))

        val s3 = LivePresenceEnforcerEngine.recordManualClose(s2.updatedTimestamps, now, cfg)
        assertEquals(3, s3.recentManualKills)
        assertEquals(180, s3.triggerCooldownSec)
    }

    @Test
    fun `3-second recording drop immediately kills stale live notification`() {
        val dropped = LiveTruthArbiter.resolveHardwareVerifiedLive(
            kernelMicActive = false,
            kernelCameraActive = false,
            kernelScreenActive = false,
            kernelFgsLiveActive = true,
            shizukuKernelUsed = false,
            micRecording = false,
            voicePlayback = false,
            audioInComm = false,
            cameraBusy = false,
            virtualDisplayActive = false,
            a11yShareChip = false,
            a11yGeminiOverlay = false,
            notifLiveActive = true,
            notifScreenShareActive = false,
            notifCameraActive = false,
            guidedVisionButtonState = GuidedVisionButtonState.ABSENT,
            idleWithoutHardwareSec = 3,
            recordingDropObserved = true,
        )
        assertFalse(dropped.liveOnline)
        assertTrue(dropped.ghostNotificationSuspected)
        assertTrue(dropped.diagnosticReason.contains("3秒内确认"))
    }

    @Test
    fun `harvester parses multiline bold markdown dispatch block and falls back to natural reply`() {
        val multilineMd = """
            好的，我看到你上午效率不错！先做这一步：
            **【语锚调度】**
            - 模式：专注
            - 放行：无
            - **焦点**：行测资料P20做5题
            - 拉回：15m
            - 验收：说出基期比重差公式
            - 码：K-7X2P
        """.trimIndent()
        val parsed = GeminiBridgeParser.parseDispatchOrder(multilineMd, 123456L)
        assertNotNull(parsed)
        assertEquals("专注", parsed!!.mode)
        assertEquals("行测资料P20做5题", parsed.focusAnchor12)
        assertEquals(15, parsed.pullbackAfterMin)
        assertEquals("K-7X2P", parsed.challengeCode)

        val naturalOnly = """
            【语锚 V12 调度现场 (2026-12-09 · P2)】
            • 客观4栏用时：学习10m
            格式约定：请输出一行
            向 Gemini 提问
            别再刷手机了，立刻打开粉笔做第 2 组 5 道增长率题，15 分钟后截图回传。
            Gemini 可能会犯错
        """.trimIndent()
        val natural = GeminiBridgeParser.extractLatestGeminiNaturalReply(naturalOnly)
        assertTrue(natural.contains("粉笔做第 2 组"))
        assertFalse(natural.contains("客观4栏用时"))
        assertFalse(natural.contains("Gemini 可能会犯错"))
    }

    @Test
    fun `v14 architecture and porcelain webview assets pass static audit`() {
        val moduleRoot = listOf(File("app"), File(".")).first { File(it, "src/main/AndroidManifest.xml").exists() }

        val html = File(moduleRoot, "src/main/assets/cockpit/index.html").readText()
        val css = File(moduleRoot, "src/main/assets/cockpit/styles.css").readText()
        val js = File(moduleRoot, "src/main/assets/cockpit/app.js").readText()
        assertFalse("WebView HTML must be 100% offline with zero http/https links", html.contains("http://") || html.contains("https://"))
        assertTrue("Porcelain canvas must use warm linen #F4F1EA or legacy #EEF1F6", css.contains("#F4F1EA") || css.contains("#EEF1F6"))
        assertTrue("Porcelain cards must have explicit 14px gap", css.contains("gap: 14px;"))
        assertTrue("JS must expose window.renderState bridge", js.contains("window.renderState"))

        val a11ySrc = File(moduleRoot, "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/service/AnchorA11yService.kt").readText()
        assertTrue("Harvest traversal must support depth 32 and reverse bottom-up order", a11ySrc.contains("depth > 32") && a11ySrc.contains("downTo 0"))

        val mainSrc = File(moduleRoot, "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/ui/MainActivity.kt").readText()
        assertTrue("Tier picker must include system app toggle", mainSrc.contains("显示系统应用"))

        val manifest = File(moduleRoot, "src/main/AndroidManifest.xml").readText()
        assertTrue("Manifest must register LiveEnforcerGateActivity", manifest.contains("LiveEnforcerGateActivity"))

        val gateSrc = File(moduleRoot, "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/ui/LiveEnforcerGateActivity.kt").readText()
        assertFalse("Full-screen gate must not contain add-to-whitelist shortcut button", gateSrc.contains("加入白名单"))
    }

    @Test
    fun `gemini launcher helpers and connecting protect window are exempt from lock and live gate`() {
        val now = 1_765_300_000_000L

        // 1. Known Gemini helper/voice packages classify as Layer 0 constitutional never-block
        listOf(
            "com.google.android.tts",
            "com.google.android.apps.googleassistant",
            "com.vivo.appfilter",
        ).forEach { pkg ->
            assertEquals(
                AppTier.CONSTITUTIONAL_NEVER_BLOCK,
                AppTierGuardEngine.classifyPackage(pkg),
            )
        }

        // 2. Unknown third-party Gemini launcher service during 25s connecting window must ALLOW,
        //    while Tier 3 entertainment app remains strictly blocked.
        val helperDuringConnect = FocusArbiterEngine.arbitrate(
            ArbiterContext(
                frontPackage = "com.custom.gemini.launcherservice",
                defensiveLockActive = true,
                connectingProtectUntilMs = now + 20_000L,
                nowMs = now,
            ),
        )
        assertEquals(ArbiterDecisionKind.ALLOW, helperDuringConnect.kind)

        val tiktokDuringConnect = FocusArbiterEngine.arbitrate(
            ArbiterContext(
                frontPackage = "com.ss.android.ugc.aweme",
                defensiveLockActive = true,
                connectingProtectUntilMs = now + 20_000L,
                nowMs = now,
            ),
        )
        assertEquals(ArbiterDecisionKind.SHOW_HARD_BRICK_BLOCK, tiktokDuringConnect.kind)

        // 3. LivePresenceEnforcerEngine exempts Gemini helper/launcher packages while still gating WeChat
        val liveGateOnHelper = LivePresenceEnforcerEngine.evaluateLiveGate(
            LiveGateContext(
                frontPackage = "com.custom.gemini.launcherservice",
                config = LiveEnforcerConfig(enabled = true, graceSec = 5),
                liveHardwareOnline = false,
                offlineSec = 12,
                isGeminiHelperPackage = true,
                nowMs = now,
            ),
        )
        assertFalse(liveGateOnHelper.shouldShowGate)

        val liveGateOnWeChat = LivePresenceEnforcerEngine.evaluateLiveGate(
            LiveGateContext(
                frontPackage = "com.tencent.mm",
                config = LiveEnforcerConfig(enabled = true, graceSec = 5, enforceOverWeChat = true),
                liveHardwareOnline = false,
                offlineSec = 12,
                isGeminiHelperPackage = false,
                nowMs = now,
            ),
        )
        assertTrue(liveGateOnWeChat.shouldShowGate)
    }
}
