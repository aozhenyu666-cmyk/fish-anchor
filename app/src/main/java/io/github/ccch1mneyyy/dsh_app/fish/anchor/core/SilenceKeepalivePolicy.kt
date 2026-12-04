package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

sealed interface SilenceHeartbeatAction {
    data object NONE : SilenceHeartbeatAction
    data class SPEAK_KEEPALIVE_TO_MIC(val phrase: String) : SilenceHeartbeatAction
    data class HEADSET_NUDGE(val phrase: String) : SilenceHeartbeatAction
}

/**
 * Pure JVM-testable silence keepalive policy during GEMINI_LIVE_WATCH when Live is online.
 */
object SilenceKeepalivePolicy {
    fun decideHeartbeat(
        nowMs: Long,
        cfg: AnchorConfig,
        state: AnchorState,
        liveOnline: Boolean,
        signals: LiveSignalsSnapshot,
        lastVoiceActivityMs: Long,
        lastHeartbeatMs: Long,
    ): SilenceHeartbeatAction {
        val norm = cfg.normalized()
        if (!norm.silenceKeepaliveEnabled || state != AnchorState.GEMINI_LIVE_WATCH || !liveOnline) {
            return SilenceHeartbeatAction.NONE
        }
        val intervalMs = norm.silenceKeepaliveIntervalSec * 1000L
        val baselineVoice = if (lastVoiceActivityMs > 0L) lastVoiceActivityMs else return SilenceHeartbeatAction.NONE
        if (nowMs - baselineVoice < intervalMs) {
            return SilenceHeartbeatAction.NONE
        }
        if (lastHeartbeatMs > 0L && (nowMs - lastHeartbeatMs) < intervalMs) {
            return SilenceHeartbeatAction.NONE
        }
        val phrase = norm.silenceKeepalivePhrase.ifBlank { AnchorConfig.DEFAULT_SILENCE_KEEPALIVE_PHRASE }
        return if (signals.headsetConnected) {
            SilenceHeartbeatAction.HEADSET_NUDGE("静默提醒，轻声说句还在，防止 Live 自动挂断")
        } else {
            SilenceHeartbeatAction.SPEAK_KEEPALIVE_TO_MIC(phrase)
        }
    }
}
