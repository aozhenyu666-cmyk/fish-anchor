package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ArbiterContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ArbiterDecisionKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CompanionMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayLifecycleEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayPhase
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FocusArbiterEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiNotifSignalParser
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveFrameworkState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ShizukuLiveDumpParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V122RealDeviceLiveAndProjectionTest {

    @Test
    fun `shizuku parser detects Android 16 screen share despite ignore PROJECT_MEDIA and historical camera`() {
        val realDump = """
            === MEDIA_PROJECTION ===
            MEDIA PROJECTION MANAGER (dumpsys media_projection)
            Media Projection:
            (com.google.android.googlequicksearchbox, uid=10344): TYPE_SCREEN_CAPTURE
            === DISPLAY_VIRTUAL ===
              DisplayDeviceInfo{"ScreenRecorder": uniqueId="virtual:com.google.android.googlequicksearchbox,10344,ScreenRecorder,2", 768 x 1707, owner com.google.android.googlequicksearchbox (uid 10344), state ON}
            === CAMERA ===
            Active Camera Clients:
            []
              12-08 16:21:14 : CONNECT device 0 client for package com.google.android.googlequicksearchbox (PID 12741)
              12-08 16:21:22 : DISCONNECT device 0 client for package com.google.android.googlequicksearchbox (PID 12741)
            === AUDIO ===
            12-08 16:25:42:267 requestAudioFocus() from uid/pid 10344/24034 AA=USAGE_ASSISTANT/CONTENT_TYPE_SPEECH callingPack=com.google.android.googlequicksearchbox
            === FGS ===
              * ServiceRecord{482411e u0 com.google.android.googlequicksearchbox/com.google.android.apps.search.assistant.surfaces.voice.robin.ui.conversationmode.service.LiveService c:com.google.android.googlequicksearchbox}
                isForeground=true foregroundId=100 types=0x000000E0 foregroundNoti=Notification(channel=convmode_notification_channel_id shortcut=null)
            === APPOPS ===
            === com.google.android.apps.bard ===
            Uid mode: RECORD_AUDIO: ignore
            Uid mode: CAMERA: ignore
            No operations. Default mode: ignore
            === com.google.android.googlequicksearchbox ===
            Uid mode: RECORD_AUDIO: foreground
            RECORD_AUDIO: allow; time=+32s109ms ago (running)
            Uid mode: CAMERA: foreground
            CAMERA: allow; time=+47s878ms ago; duration=+8s901ms
            PROJECT_MEDIA: ignore; rejectTime=+40s553ms ago
        """.trimIndent()

        val res = ShizukuLiveDumpParser.parse(realDump)
        assertTrue(res.available)
        assertTrue(res.screenRunning)
        assertTrue(res.micRunning)
        assertTrue(res.fgsLiveRunning)
        assertFalse(res.cameraRunning)
        assertEquals(ProtectedAppPolicy.GOOGLE_LIVE_HOST_PACKAGE, res.matchedPackage)
        assertTrue(res.sourceSummary.contains("mp"))
        assertTrue(res.sourceSummary.contains("vdisp"))
        assertTrue(res.sourceSummary.contains("fgs"))
    }

    @Test
    fun `shizuku parser distinguishes camera-only Guided Vision without falsely marking screen share`() {
        val camOnlyDump = """
            === MEDIA_PROJECTION ===
            MEDIA PROJECTION MANAGER (dumpsys media_projection)
            Media Projection:
            null
            === DISPLAY_VIRTUAL ===
              DisplayDeviceInfo{"内置屏幕": uniqueId="local:4630946650788219011", state ON}
            === CAMERA ===
            Active Camera Clients:
            (Camera ID: 0, Cost: 100, PID: 12741, Score: 0, State: 2, Client Package Name: com.google.android.googlequicksearchbox)
            === AUDIO ===
            === FGS ===
              * ServiceRecord{482411e u0 com.google.android.googlequicksearchbox/com.google.android.apps.search.assistant.surfaces.voice.robin.ui.conversationmode.service.LiveService}
                isForeground=true foregroundId=100 types=0x000000E0 foregroundNoti=Notification(channel=convmode_notification_channel_id)
            === APPOPS ===
            === com.google.android.googlequicksearchbox ===
            RECORD_AUDIO: allow; time=+5s ago (running)
            CAMERA: allow; time=+4s ago (running)
            PROJECT_MEDIA: ignore; rejectTime=+33s ago
        """.trimIndent()

        val res = ShizukuLiveDumpParser.parse(camOnlyDump)
        assertTrue(res.available)
        assertFalse(res.screenRunning)
        assertTrue(res.cameraRunning)
        assertTrue(res.micRunning)
        assertTrue(res.fgsLiveRunning)
    }

    @Test
    fun `shizuku parser returns all false when Live is completely off`() {
        val offDump = """
            === MEDIA_PROJECTION ===
            Media Projection:
            null
            === DISPLAY_VIRTUAL ===
            === CAMERA ===
            Active Camera Clients:
            []
            === AUDIO ===
            12-08 16:20:35:378 abandonAudioFocus() callingPack=com.google.android.googlequicksearchbox
            === FGS ===
            === APPOPS ===
            === com.google.android.googlequicksearchbox ===
            Uid mode: RECORD_AUDIO: foreground
            RECORD_AUDIO: allow; time=+2m ago; duration=+40s
            CAMERA: allow; time=+5m ago; duration=+8s
            PROJECT_MEDIA: ignore
        """.trimIndent()

        val res = ShizukuLiveDumpParser.parse(offDump)
        assertTrue(res.available)
        assertFalse(res.screenRunning)
        assertFalse(res.cameraRunning)
        assertFalse(res.micRunning)
        assertFalse(res.fgsLiveRunning)
    }

    @Test
    fun `notification parser reads Android 16 hidden extras even when text stays 正在听`() {
        val shareSig = GeminiNotifSignalParser.parse(
            pkg = ProtectedAppPolicy.GOOGLE_LIVE_HOST_PACKAGE,
            channelId = GeminiNotifSignalParser.LIVE_CHANNEL_ID,
            category = "call",
            isOngoing = true,
            title = "使用 Gemini Live",
            text = "正在听…",
            actionTitles = listOf("挂断", "静音", "屏幕"),
            isScreenShareLiveUpdateExtra = true,
            callIsVideoExtra = false,
        )
        assertTrue(shareSig.liveActive)
        assertTrue(shareSig.screenShareActive)
        assertFalse(shareSig.cameraActive)

        val videoSig = GeminiNotifSignalParser.parse(
            pkg = ProtectedAppPolicy.GOOGLE_LIVE_HOST_PACKAGE,
            channelId = GeminiNotifSignalParser.LIVE_CHANNEL_ID,
            category = "call",
            isOngoing = true,
            title = "使用 Gemini Live",
            text = "正在听…",
            actionTitles = listOf("挂断", "静音", "屏幕"),
            isScreenShareLiveUpdateExtra = false,
            callIsVideoExtra = true,
        )
        assertTrue(videoSig.liveActive)
        assertFalse(videoSig.screenShareActive)
        assertTrue(videoSig.cameraActive)

        val endedSig = GeminiNotifSignalParser.parse(
            pkg = ProtectedAppPolicy.GOOGLE_LIVE_HOST_PACKAGE,
            channelId = GeminiNotifSignalParser.LIVE_CHANNEL_ID,
            category = "call",
            isOngoing = false,
            title = "Gemini Live",
            text = "通话已结束",
            actionTitles = emptyList(),
            isScreenShareLiveUpdateExtra = false,
            callIsVideoExtra = false,
        )
        assertFalse(endedSig.liveActive)
        assertFalse(endedSig.screenShareActive)
    }

    @Test
    fun `live signal online takes precedence over gemini foreground text mode`() {
        val liveInsideGemini = DayLifecycleEngine.evaluateLiveFrameworkState(
            liveSignalOnline = true,
            frontPackage = ProtectedAppPolicy.GOOGLE_LIVE_HOST_PACKAGE,
            dayPhase = DayPhase.ACTIVE_FLOW,
            playingMediaPkg = "",
            playingMediaTitle = "",
            audioMediaActive = false,
            inPhoneCall = false,
            studyWorkPackages = emptyList(),
            activePassPkg = "",
            activePassUntilMs = 0L,
            manualYieldUntilMs = 0L,
            lastMediaYieldMs = 0L,
            nowMs = 100_000L,
        )
        assertEquals(LiveFrameworkState.LIVE_ONLINE, liveInsideGemini.state)

        val textInsideGemini = DayLifecycleEngine.evaluateLiveFrameworkState(
            liveSignalOnline = false,
            frontPackage = ProtectedAppPolicy.GEMINI_PACKAGE,
            dayPhase = DayPhase.ACTIVE_FLOW,
            playingMediaPkg = "",
            playingMediaTitle = "",
            audioMediaActive = false,
            inPhoneCall = false,
            studyWorkPackages = emptyList(),
            activePassPkg = "",
            activePassUntilMs = 0L,
            manualYieldUntilMs = 0L,
            lastMediaYieldMs = 0L,
            nowMs = 100_000L,
        )
        assertEquals(LiveFrameworkState.TEXT_BRAIN_ACTIVE, textInsideGemini.state)
    }

    @Test
    fun `screen share mode gate allows Gemini text, allows other apps with screen share, and catches back without share`() {
        val now = 200_000L

        // 1. In Gemini text app even without screen share -> ALLOW (constitutional baseline)
        val inGeminiText = FocusArbiterEngine.arbitrate(
            ArbiterContext(
                frontPackage = ProtectedAppPolicy.GEMINI_PACKAGE,
                companionMode = CompanionMode.SCREEN_SHARE,
                companionEnforced = true,
                screenShareActive = false,
                lastCompanionSeenMs = now - 30_000L,
                nowMs = now,
            ),
        )
        assertEquals(ArbiterDecisionKind.ALLOW, inGeminiText.kind)

        // 2. In another study app WITH active screen share -> ALLOW
        val studyWithShare = FocusArbiterEngine.arbitrate(
            ArbiterContext(
                frontPackage = "com.fenbi.android.servant",
                companionMode = CompanionMode.SCREEN_SHARE,
                companionEnforced = true,
                screenShareActive = true,
                lastCompanionSeenMs = now,
                nowMs = now,
            ),
        )
        assertTrue(studyWithShare.companionSatisfied)
        assertEquals(ArbiterDecisionKind.ALLOW, studyWithShare.kind)

        // 3. In another app WITHOUT screen share for >8s -> SHOW_EXIT_CATCH_BACK
        val studyWithoutShare = FocusArbiterEngine.arbitrate(
            ArbiterContext(
                frontPackage = "com.fenbi.android.servant",
                companionMode = CompanionMode.SCREEN_SHARE,
                companionEnforced = true,
                catchBack8sEnabled = true,
                screenShareActive = false,
                lastCompanionSeenMs = now - 10_000L,
                nowMs = now,
            ),
        )
        assertFalse(studyWithoutShare.companionSatisfied)
        assertEquals(ArbiterDecisionKind.SHOW_EXIT_CATCH_BACK, studyWithoutShare.kind)

        // 4. Timed pass or study media yield -> ALLOW
        val timedPass = FocusArbiterEngine.arbitrate(
            ArbiterContext(
                frontPackage = "com.fenbi.android.servant",
                companionMode = CompanionMode.SCREEN_SHARE,
                companionEnforced = true,
                screenShareActive = false,
                activePassPkg = "com.fenbi.android.servant",
                activePassUntilMs = now + 120_000L,
                lastCompanionSeenMs = now - 30_000L,
                nowMs = now,
            ),
        )
        assertEquals(ArbiterDecisionKind.ALLOW, timedPass.kind)

        val mediaYield = FocusArbiterEngine.arbitrate(
            ArbiterContext(
                frontPackage = "com.fenbi.android.servant",
                companionMode = CompanionMode.SCREEN_SHARE,
                companionEnforced = true,
                screenShareActive = false,
                mediaMutualYieldActive = true,
                lastCompanionSeenMs = now - 30_000L,
                nowMs = now,
            ),
        )
        assertEquals(ArbiterDecisionKind.ALLOW, mediaYield.kind)
    }
}
