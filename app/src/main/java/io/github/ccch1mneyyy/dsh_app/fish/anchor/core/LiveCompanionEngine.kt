package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

enum class LiveSessionState(val label: String) {
    LIVE_ONLINE("Live 伴航在线"),
    CONNECTING("正在拉起 Live"),
    DROPPED_GRACE("Live 掉线提醒"),
    STANDBY("Live 待机"),
}

sealed interface LiveHeartbeatDecision {
    data object NONE : LiveHeartbeatDecision
    data class SPEAK_SHORT_KEEPALIVE(val phrase: String) : LiveHeartbeatDecision
    data class HEADSET_WHISPER(val phrase: String) : LiveHeartbeatDecision
}

data class LiveQuotaSnapshot(
    val todayLiveSec: Int,
    val todayGeminiTextUsedSec: Int,
    val earnedTextSec: Int,
    val remainingTextSec: Int,
    val blocked: Boolean,
)

/**
 * Pure JVM-testable Gemini Live companion & keepalive engine:
 * - Multi-signal fusion for determining true Live presence.
 * - 90s silence anti-drop heartbeat (speaker keepalive phrase vs headset whisper).
 * - 2:1 Live-to-Text quota economy (every 2m Live unlocks 1m Gemini text chat, plus 3m daily cold-start grace).
 */
object LiveCompanionEngine {
    const val DEFAULT_HEARTBEAT_PHRASE = "还在，继续。"
    const val DEFAULT_SILENCE_INTERVAL_SEC = 90
    const val DAILY_COLD_START_TEXT_GRACE_SEC = 180
    const val DROPPED_ALERT_THRESHOLD_SEC = 180

    fun isLiveReallyOnline(
        audioInComm: Boolean,
        hasLiveNotification: Boolean,
        hasFloatingLiveOrShareChip: Boolean,
        geminiFrontAndLiveText: Boolean = false,
    ): Boolean {
        if (hasFloatingLiveOrShareChip) return true
        if (audioInComm && (hasLiveNotification || geminiFrontAndLiveText)) return true
        return false
    }

    fun resolveState(
        liveOnline: Boolean,
        inStudyWindow: Boolean,
        connectingUntilMs: Long,
        lastLiveSeenMs: Long,
        nowMs: Long,
    ): LiveSessionState {
        if (liveOnline) return LiveSessionState.LIVE_ONLINE
        if (nowMs < connectingUntilMs) return LiveSessionState.CONNECTING
        val droppedOverThreshold = inStudyWindow &&
            lastLiveSeenMs > 0L &&
            (nowMs - lastLiveSeenMs) >= DROPPED_ALERT_THRESHOLD_SEC * 1000L
        return if (droppedOverThreshold) LiveSessionState.DROPPED_GRACE else LiveSessionState.STANDBY
    }

    fun decideSilenceHeartbeat(
        nowMs: Long,
        liveOnline: Boolean,
        lastVoiceOrAudioActiveMs: Long,
        lastHeartbeatMs: Long,
        headsetConnected: Boolean,
        intervalSec: Int = DEFAULT_SILENCE_INTERVAL_SEC,
        phrase: String = DEFAULT_HEARTBEAT_PHRASE,
    ): LiveHeartbeatDecision {
        if (!liveOnline || lastVoiceOrAudioActiveMs <= 0L) return LiveHeartbeatDecision.NONE
        val intervalMs = intervalSec.coerceIn(45, 180) * 1000L
        if (nowMs - lastVoiceOrAudioActiveMs < intervalMs) return LiveHeartbeatDecision.NONE
        if (lastHeartbeatMs > 0L && (nowMs - lastHeartbeatMs) < intervalMs) return LiveHeartbeatDecision.NONE
        val cleanPhrase = phrase.trim().ifBlank { DEFAULT_HEARTBEAT_PHRASE }
        return if (headsetConnected) {
            LiveHeartbeatDecision.HEADSET_WHISPER("静默保活提醒，轻声说句还在，防止 Live 超时断开。")
        } else {
            LiveHeartbeatDecision.SPEAK_SHORT_KEEPALIVE(cleanPhrase)
        }
    }

    fun computeTextQuota(
        todayLiveSec: Int,
        todayGeminiTextUsedSec: Int,
        ratioLiveToText: Int = 2,
        coldStartGraceSec: Int = DAILY_COLD_START_TEXT_GRACE_SEC,
    ): LiveQuotaSnapshot {
        val ratio = ratioLiveToText.coerceIn(1, 5)
        val liveSafe = todayLiveSec.coerceAtLeast(0)
        val textSafe = todayGeminiTextUsedSec.coerceAtLeast(0)
        val earned = liveSafe / ratio + coldStartGraceSec
        val remaining = (earned - textSafe).coerceAtLeast(0)
        return LiveQuotaSnapshot(
            todayLiveSec = liveSafe,
            todayGeminiTextUsedSec = textSafe,
            earnedTextSec = earned,
            remainingTextSec = remaining,
            blocked = remaining <= 0,
        )
    }
}
