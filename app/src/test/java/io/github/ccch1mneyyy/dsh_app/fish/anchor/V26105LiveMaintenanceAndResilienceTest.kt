package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AcousticCueKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AcousticGateInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AcousticLiveBridgeEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiNotifSignalParser
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveCompanionEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveKeepaliveAction
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LivePresenceEnforcerEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ShizukuProbeClient
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V26105LiveMaintenanceAndResilienceTest {

    @Test
    fun `notification parser detects resumable pause without ghost live and senses mute state`() {
        val paused = GeminiNotifSignalParser.parse(
            pkg = ProtectedAppPolicy.GOOGLE_LIVE_HOST_PACKAGE,
            channelId = GeminiNotifSignalParser.LIVE_CHANNEL_ID,
            category = "call",
            isOngoing = true,
            title = "Gemini Live",
            text = "已暂停 · 点击继续",
            actionTitles = listOf("继续", "挂断"),
            isScreenShareLiveUpdateExtra = false,
            callIsVideoExtra = false,
        )
        assertFalse(paused.liveActive)
        assertTrue(paused.pausedResumable)

        val ended = GeminiNotifSignalParser.parse(
            pkg = ProtectedAppPolicy.GOOGLE_LIVE_HOST_PACKAGE,
            channelId = GeminiNotifSignalParser.LIVE_CHANNEL_ID,
            category = "call",
            isOngoing = true,
            title = "Gemini Live",
            text = "Live 已结束",
            actionTitles = emptyList(),
            isScreenShareLiveUpdateExtra = false,
            callIsVideoExtra = false,
        )
        assertFalse(ended.liveActive)
        assertFalse(ended.pausedResumable)

        val muted = GeminiNotifSignalParser.parse(
            pkg = ProtectedAppPolicy.GOOGLE_LIVE_HOST_PACKAGE,
            channelId = GeminiNotifSignalParser.LIVE_CHANNEL_ID,
            category = "call",
            isOngoing = true,
            title = "Gemini Live",
            text = "正在听…",
            actionTitles = listOf("取消静音", "屏幕", "挂断"),
            isScreenShareLiveUpdateExtra = false,
            callIsVideoExtra = false,
        )
        assertTrue(muted.liveActive)
        assertTrue(muted.muted)
        assertFalse(muted.pausedResumable)
    }

    @Test
    fun `acoustic keepalive allows 75s cooldown while other cue kinds keep 90s and 180s`() {
        val now = 1_000_000L
        val keepaliveBase = AcousticGateInput(
            enabled = true,
            screenInteractive = true,
            keyguardLocked = false,
            liveHardwareOnline = true,
            headsetConnected = false,
            inPhoneCall = false,
            mediaVolumeZero = false,
            nowMs = now,
            lastGlobalSpeakMs = now - 76_000L,
            lastSameKindSpeakMs = now - 76_000L,
            kind = AcousticCueKind.LIVE_KEEPALIVE,
            focusAnchor = "行测资料分析",
        )
        assertTrue(AcousticLiveBridgeEngine.evaluate(keepaliveBase).allowSpeak)
        assertFalse(AcousticLiveBridgeEngine.evaluate(keepaliveBase.copy(lastGlobalSpeakMs = now - 60_000L)).allowSpeak)

        val driftBlockedAt120s = AcousticLiveBridgeEngine.evaluate(
            keepaliveBase.copy(
                kind = AcousticCueKind.DRIFT_ESCAPE,
                lastGlobalSpeakMs = now - 100_000L,
                lastSameKindSpeakMs = now - 120_000L,
            ),
        )
        assertFalse(driftBlockedAt120s.allowSpeak)
        assertEquals("acoustic_skip_cooldown", driftBlockedAt120s.skipCode)
    }

    @Test
    fun `live keepalive evaluator avoids interrupting Gemini, supports headset whisper and muted warn`() {
        val now = 2_000_000L
        val aiSpeaking = LiveCompanionEngine.evaluateLiveKeepalive(
            nowMs = now,
            liveOnline = true,
            liveMuted = false,
            geminiSpeakingNow = true,
            lastVoiceOrAudioActiveMs = now - 95_000L,
            lastHeartbeatMs = 0L,
            headsetConnected = false,
        )
        assertEquals(LiveKeepaliveAction.NONE, aiSpeaking.action)

        val muted = LiveCompanionEngine.evaluateLiveKeepalive(
            nowMs = now,
            liveOnline = true,
            liveMuted = true,
            geminiSpeakingNow = false,
            lastVoiceOrAudioActiveMs = now - 85_000L,
            lastHeartbeatMs = 0L,
            headsetConnected = true,
        )
        assertEquals(LiveKeepaliveAction.MUTED_REMINDER, muted.action)

        val headset = LiveCompanionEngine.evaluateLiveKeepalive(
            nowMs = now,
            liveOnline = true,
            liveMuted = false,
            geminiSpeakingNow = false,
            lastVoiceOrAudioActiveMs = now - 85_000L,
            lastHeartbeatMs = 0L,
            headsetConnected = true,
        )
        assertEquals(LiveKeepaliveAction.HEADSET_WHISPER, headset.action)

        val speaker = LiveCompanionEngine.evaluateLiveKeepalive(
            nowMs = now,
            liveOnline = true,
            liveMuted = false,
            geminiSpeakingNow = false,
            lastVoiceOrAudioActiveMs = now - 85_000L,
            lastHeartbeatMs = 0L,
            headsetConnected = false,
        )
        assertEquals(LiveKeepaliveAction.SPEAK_ACOUSTIC, speaker.action)
    }

    @Test
    fun `drop classifier exempts vpn, screen off, post unlock, and google idle pause from false strikes`() {
        assertEquals(false to "legal_yield", LivePresenceEnforcerEngine.classifyDropReason(true, true, 30, false, false))
        assertEquals(false to "screen_off", LivePresenceEnforcerEngine.classifyDropReason(false, false, 30, false, false))
        assertEquals(false to "post_unlock", LivePresenceEnforcerEngine.classifyDropReason(false, true, 4, false, false))
        assertEquals(false to "vpn_or_net_drop", LivePresenceEnforcerEngine.classifyDropReason(false, true, 30, true, false))
        assertEquals(false to "google_idle_pause", LivePresenceEnforcerEngine.classifyDropReason(false, true, 30, false, true))
        assertEquals(true to "manual_close", LivePresenceEnforcerEngine.classifyDropReason(false, true, 30, false, false))
    }

    @Test
    fun `shizuku keepalive script covers GMS, VPN host, START_FOREGROUND, and deviceidle`() {
        val script = ShizukuProbeClient.buildLiveKeepaliveShellScript(
            targetPackages = listOf(
                ProtectedAppPolicy.GOOGLE_LIVE_HOST_PACKAGE,
                ProtectedAppPolicy.GEMINI_PACKAGE,
                "com.google.android.gms",
                "com.github.kr328.clash",
            ),
            ownPackage = ProtectedAppPolicy.OWN_PACKAGE,
        )
        assertTrue(script.contains("com.google.android.gms"))
        assertTrue(script.contains("com.github.kr328.clash"))
        assertTrue(script.contains("START_FOREGROUND allow"))
        assertTrue(script.contains("dumpsys deviceidle whitelist +com.google.android.gms"))
        assertTrue(script.contains("KEEPALIVE_OK"))
    }

    @Test
    fun `daily text quota caps at 18m, Live needs 60s to reset text round, and plan builder auto-exports`() {
        val capped = LiveCompanionEngine.evaluateTextModeGate(
            todayLiveSec = 10 * 3600,
            todayGeminiTextUsedSec = 17 * 60,
            verifiedSlotsToday = 5,
            ratioLiveToText = 3,
            enabled = true,
        )
        assertEquals(18 * 60, capped.earnedTextSec)
        assertEquals(60, capped.remainingTextSec)
        assertFalse(capped.blocked)

        assertFalse(LiveCompanionEngine.shouldResetTextRoundOnLive(58))
        assertTrue(LiveCompanionEngine.shouldResetTextRoundOnLive(60))

        val appDir = if (File("app").isDirectory) File("app") else File(".")
        val planSrc = File(appDir, "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/ui/PlanBuilderActivity.kt").readText()
        assertTrue(planSrc.contains("LifeLedgerExporter.autoExportTodayAsync(app)"))
    }
}
