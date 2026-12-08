package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ChallengeTaintEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CheckSeverity
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayPhase
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DefensiveLockDecision
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EscalationContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EscalationStage
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiBridgeParser
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiNotifSignalParser
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GuidedVisionButtonState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveTruthArbiter
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveEscalatorEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SelfCheckDoctorEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SelfCheckSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V131SelfCheckAndUiAuditTest {

    @Test
    fun `ghost Gemini Live paused or stale notifications are rejected by parser and hardware cross-truth`() {
        val pausedNotif = GeminiNotifSignalParser.parse(
            pkg = ProtectedAppPolicy.GOOGLE_LIVE_HOST_PACKAGE,
            channelId = GeminiNotifSignalParser.LIVE_CHANNEL_ID,
            category = "call",
            isOngoing = true,
            title = "Gemini Live",
            text = "已暂停 · 点击继续对话",
            actionTitles = listOf("继续", "关闭"),
            isScreenShareLiveUpdateExtra = false,
            callIsVideoExtra = false,
        )
        assertFalse(pausedNotif.liveActive)

        // Even if notification text stayed "正在听…" after swipe-away, hardware cross-truth kills ghost Live
        val offByGuidedButton = LiveTruthArbiter.resolveHardwareVerifiedLive(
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
            guidedVisionButtonState = GuidedVisionButtonState.READY_OFF,
            idleWithoutHardwareSec = 2,
        )
        assertFalse(offByGuidedButton.liveOnline)
        assertTrue(offByGuidedButton.ghostNotificationSuspected)

        val offBy10sNoHw = LiveTruthArbiter.resolveHardwareVerifiedLive(
            kernelMicActive = false,
            kernelCameraActive = false,
            kernelScreenActive = false,
            kernelFgsLiveActive = true,
            shizukuKernelUsed = true,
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
            idleWithoutHardwareSec = 10,
        )
        assertFalse(offBy10sNoHw.liveOnline)
        assertTrue(offBy10sNoHw.ghostNotificationSuspected)
    }

    @Test
    fun `harvester strictly ignores template placeholder prompts and parses real reply with challenge code`() {
        val corruptedCopyPastePrompt = """
            【语锚 V12 调度现场】
            请直接给结论，并在回复末单独输出 1 行供语锚自动收割：
            【语锚调度】模式=专注(或网课互斥/残血/外出/放风/封账) | 放行=无(或 应用名:时长m) | 焦点=12字以内动作 | 拉回=时长m | 验收=结束后1句追问 | 明日=可选明早第1步
        """.trimIndent()
        assertNull(GeminiBridgeParser.parseDispatchOrder(corruptedCopyPastePrompt))
        assertEquals("", GeminiBridgeParser.sanitizeCorruptedAnchor("12字以内动作"))
        assertEquals("", GeminiBridgeParser.sanitizeCorruptedAnchor("专注(或网课互斥"))

        val mixedRealReply = """
            【语锚调度】模式=专注 | 放行=无 | 焦点=12字以内动作 | 拉回=15m | 验收=一句具体追问
            好的，我已核验你的草稿截图！请立刻开始下一轮：
            【语锚调度】模式=专注 | 放行=无 | 焦点=资料分析P18做5题 | 拉回=15m | 验收=报出乘积公式分母 | 码=K-9A7B
        """.trimIndent()
        val parsed = GeminiBridgeParser.parseDispatchOrder(mixedRealReply, 123_000L)
        assertNotNull(parsed)
        assertEquals("资料分析P18做5题", parsed!!.focusAnchor12)
        assertEquals("K-9A7B", parsed.challengeCode)
    }

    @Test
    fun `fast-test 1-minute escalation works deterministically for quick real-device verification`() {
        val t0 = 1_765_100_000_000L
        val dec = ProactiveEscalatorEngine.evaluateEscalation(
            EscalationContext(
                isStudyWindow = true,
                hasActiveFocusSlice = false,
                hasLegalYield = false,
                idleSinceWallMs = t0 - 65_000L,
                nowWallMs = t0,
                idleThresholdMin = 1,
                stage2DelayMin = 1,
                stage3DelayMin = 2,
            ),
        )
        assertEquals(EscalationStage.STAGE_1_TAKEOVER, dec.stage)
        assertTrue(dec.shouldLaunchTakeover)
    }

    @Test
    fun `self-check diagnostic doctor emits actionable PASS WARN FAIL items and markdown report`() {
        val now = 1_765_100_000_000L
        val report = SelfCheckDoctorEngine.evaluate(
            SelfCheckSnapshot(
                versionName = "13.1.0-fish-anchor",
                versionCode = 2612082240L,
                nowWallMs = now,
                dayPhase = DayPhase.ACTIVE_FLOW,
                wartimeOverrideActive = true,
                lockDecision = DefensiveLockDecision(
                    shouldKeepLocked = true,
                    inStudyWindow = true,
                    quotaMet = false,
                    currentUnits = 0,
                    targetUnits = 2,
                    statusBadge = "锁",
                    reason = "战时强锁已接管",
                ),
                a11yEnabled = true,
                watchdogAlive = true,
                a11yGuardSwitchOn = true,
                frontPackage = "com.fenbi.android.servant",
                detectedImeCount = 2,
                detectedOrganPackages = listOf("com.android.gallery"),
                leakedThirdPartyOrganPackages = emptyList(),
                shizukuReady = true,
                shizukuStatus = "在线",
                notifListenerGranted = true,
                notifListenerConnected = true,
                rawGeminiNotifications = listOf("com.google.android.googlequicksearchbox | title=Gemini Live | text=正在听"),
                liveTruthVerdict = LiveTruthArbiter.resolveHardwareVerifiedLive(
                    kernelMicActive = false,
                    kernelCameraActive = false,
                    kernelScreenActive = false,
                    kernelFgsLiveActive = true,
                    shizukuKernelUsed = true,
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
                    guidedVisionButtonState = GuidedVisionButtonState.READY_OFF,
                    idleWithoutHardwareSec = 12,
                ),
                guidedVisionState = GuidedVisionButtonState.READY_OFF,
                apiConfigured = false,
                apiModel = "deepseek-chat",
                apiProbeOk = null,
                apiProbeNote = "未实测",
                overlayReady = true,
                exactAlarmReady = true,
                batteryIgnored = true,
                escalationStageLevel = 1,
                idleMinutes = 16,
                fastTestEnabled = true,
                corruptedAnchorDetected = false,
                corruptedContractDetected = false,
                pinnedFocusAnchor = "资料分析第2组",
                safBound = true,
                obsidianSyncStatus = "22:35 · 本地[写入成功]",
            ),
        )
        assertTrue(report.failCount >= 1)
        assertTrue(report.items.any { it.id == "gemini_live_truth" && it.severity == CheckSeverity.FAIL })
        assertTrue(report.markdownReport.contains("语锚全链路真机自检体检报告"))
        assertTrue(report.markdownReport.contains("13.1.0-fish-anchor"))
    }

    @Test
    fun `source-level UI and security hygiene audit passes zero overlap and zero third-party organ leak`() {
        val base = listOf(
            File("app/src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor"),
            File("src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor"),
        ).firstOrNull { it.exists() }
        assertNotNull("Source directory must exist for static UI audit", base)
        val root = base!!

        val themeSrc = File(root, "ui/ClaudeTheme.kt").readText()
        assertFalse(
            "PorcelainCardDrawable must draw strictly inside bounds (no negative left shadow overflow)",
            themeSrc.contains("bodyRect.left - 1.5f"),
        )
        assertTrue("makePillBadge must enforce maxLines = 1", themeSrc.contains("maxLines = 1"))
        assertTrue("makePillBadge/buttons must truncate cleanly", themeSrc.contains("TruncateAt.END"))

        val overlaySrc = File(root, "overlay/WindowOverlayGuard.kt").readText()
        assertTrue("Floating capsule must auto-hide inside own UI", overlaySrc.contains("AnchorA11yService.ownUiResumed"))

        val a11ySrc = File(root, "service/AnchorA11yService.kt").readText()
        assertTrue("Dynamic organ immunity must restrict to system apps", a11ySrc.contains("FLAG_SYSTEM"))

        val probeSrc = File(root, "service/GeminiLiveProbe.kt").readText()
        assertFalse(
            "Outgoing Gemini brief must not emit raw template placeholder line",
            probeSrc.contains("【语锚调度】模式=专注(或"),
        )
    }
}
