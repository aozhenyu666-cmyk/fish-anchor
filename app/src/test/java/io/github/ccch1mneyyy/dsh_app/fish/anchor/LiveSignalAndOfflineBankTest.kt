package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveCheckMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveSignalsSnapshot
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.OfflineSeedBank
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ShizukuDumpsysParser
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SilenceHeartbeatAction
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SilenceKeepalivePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveSignalAndOfflineBankTest {
    @Test
    fun `shizuku dumpsys parser detects active mic and projection`() {
        val dump = """
            === MEDIA_PROJECTION ===
            mProjectionGrant=android.media.projection.IMediaProjection@123 package=com.google.android.apps.bard
            === AUDIO ===
            AudioRecording package=com.google.android.apps.bard REC_ACTIVE
        """.trimIndent()
        val res = ShizukuDumpsysParser.parse(dump, probedAtElapsedMs = 1_000L)
        assertTrue(res.available)
        assertTrue(res.screenRunning)
        assertTrue(res.micRunning)
    }

    @Test
    fun `visual live check mode requires screen or camera`() {
        val voiceOnly = LiveSignalsSnapshot(micRecording = true, voicePlayback = true, inGeminiPkg = true)
        assertTrue(voiceOnly.satisfiedFor(LiveCheckMode.ANY_LIVE))
        assertFalse(voiceOnly.satisfiedFor(LiveCheckMode.VISUAL_LIVE))

        val screen = voiceOnly.copy(virtualDisplayActive = true)
        assertTrue(screen.satisfiedFor(LiveCheckMode.VISUAL_LIVE))
    }

    @Test
    fun `silence keepalive fires only when online and idle past threshold`() {
        val cfg = AnchorConfig(silenceKeepaliveEnabled = true, silenceKeepaliveIntervalSec = 95)
        val snap = LiveSignalsSnapshot(micRecording = true, voicePlayback = true, headsetConnected = false)
        val noneYet = SilenceKeepalivePolicy.decideHeartbeat(
            nowMs = 50_000L,
            cfg = cfg,
            state = AnchorState.GEMINI_LIVE_WATCH,
            liveOnline = true,
            signals = snap,
            lastVoiceActivityMs = 10_000L,
            lastHeartbeatMs = 0L,
        )
        assertEquals(SilenceHeartbeatAction.NONE, noneYet)

        val speak = SilenceKeepalivePolicy.decideHeartbeat(
            nowMs = 120_000L,
            cfg = cfg,
            state = AnchorState.GEMINI_LIVE_WATCH,
            liveOnline = true,
            signals = snap,
            lastVoiceActivityMs = 10_000L,
            lastHeartbeatMs = 0L,
        )
        assertTrue(speak is SilenceHeartbeatAction.SPEAK_KEEPALIVE_TO_MIC)
    }

    @Test
    fun `offline seed bank has 18 questions and grades accurately`() {
        assertEquals(18, OfflineSeedBank.QUESTIONS.size)
        val q1 = OfflineSeedBank.QUESTIONS.first()
        assertTrue(OfflineSeedBank.grade(q1.id, q1.answer).correct)
        assertFalse(OfflineSeedBank.grade(q1.id, "Z").correct)
    }
}
