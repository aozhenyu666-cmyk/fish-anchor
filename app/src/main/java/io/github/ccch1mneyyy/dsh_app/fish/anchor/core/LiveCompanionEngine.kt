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

enum class LiveKeepaliveAction {
    NONE,
    SPEAK_ACOUSTIC,
    HEADSET_WHISPER,
    MUTED_REMINDER,
}

data class LiveKeepaliveOutcome(
    val action: LiveKeepaliveAction,
    val prompt: String = "",
)

data class LiveQuotaSnapshot(
    val todayLiveSec: Int,
    val todayGeminiTextUsedSec: Int,
    val earnedTextSec: Int,
    val remainingTextSec: Int,
    val blocked: Boolean,
)

enum class DraftBatonPhase(val code: String, val label: String) {
    LIVE_ACTIVE("live_active", "Live 伴航中"),
    DRAFTING_ALLOWED("drafting_allowed", "文字备稿窗"),
    SOFT_HANDOFF_WARNING("soft_warning", "即将交棒 Live"),
    BATON_DUE("baton_due", "备稿满 4m · 请转 Live"),
}

data class DraftBatonDecision(
    val phase: DraftBatonPhase,
    val textStreakSec: Int,
    val remainingDraftSec: Int,
    val shouldSoftNudge: Boolean,
    val shouldForceLiveHandoff: Boolean,
    val headline: String,
    val actionHint: String,
)

data class StrictVisionLiveVerdict(
    val cameraMissing: Boolean,
    val shouldAlert: Boolean,
    val cameraOfflineSec: Int,
    val capsuleTag: String,
    val alertPrompt: String,
)

/**
 * Pure JVM-testable Gemini Live companion & keepalive engine:
 * - Multi-signal fusion for determining true Live presence.
 * - 90s silence anti-drop heartbeat (speaker keepalive phrase vs headset whisper).
 * - 2:1 Live-to-Text quota economy (every 2m Live unlocks 1m Gemini text chat, plus 3m daily cold-start grace).
 * - V26.9.6 Draft-to-Live Baton: lets smart text model draft for 4m, softly nudges at 3m30s, then hands baton to Live.
 */
object LiveCompanionEngine {
    const val DEFAULT_HEARTBEAT_PHRASE = "还在，继续。"
    const val DEFAULT_SILENCE_INTERVAL_SEC = 90
    const val DEFAULT_KEEPALIVE_INTERVAL_SEC = 80
    const val MUTED_REMINDER_COOLDOWN_MS = 120_000L
    const val DAILY_COLD_START_TEXT_GRACE_SEC = 180
    const val DROPPED_ALERT_THRESHOLD_SEC = 180
    const val DEFAULT_DRAFT_WINDOW_SEC = 240
    const val DEFAULT_SOFT_WARN_SEC = 210
    const val DEFAULT_DAILY_TEXT_CAP_SEC = 18 * 60
    const val MIN_LIVE_SEC_TO_RESET_TEXT_ROUND = 60
    const val MAX_REPLY_WAIT_EXT_PER_ROUND = 1
    const val REPLY_WAIT_GRACE_SEC = 120

    const val LIVE_SIX_CARD_PINGPONG_PROMPT =
        "接下来用六牌单发乒乓带我过当前画面，不许闲聊。牌组：1精简、2预判、3联想、4提问、5归入体系、6闭眼回想。" +
            "死规矩三条：第一，每次只抽1张牌针对眼前内容问1句，回复不超2句；" +
            "第二，等我15秒答完先戳穿1个漏洞再抛下一牌，严禁顺着我敷衍或替我作答；" +
            "第三，打满3到6张牌立刻催我动手。回复收到并直接出第1张牌。"

    fun shouldResetTextRoundOnLive(
        continuousLiveSec: Int,
        minRequiredSec: Int = MIN_LIVE_SEC_TO_RESET_TEXT_ROUND,
    ): Boolean = continuousLiveSec >= minRequiredSec.coerceIn(15, 300)

    fun evaluateReplyWaitExtension(extensionsUsedInRound: Int): Pair<Boolean, Int> {
        return if (extensionsUsedInRound < MAX_REPLY_WAIT_EXT_PER_ROUND) {
            true to REPLY_WAIT_GRACE_SEC
        } else {
            false to 0
        }
    }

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

    fun evaluateLiveKeepalive(
        nowMs: Long,
        liveOnline: Boolean,
        liveMuted: Boolean,
        geminiSpeakingNow: Boolean,
        lastVoiceOrAudioActiveMs: Long,
        lastHeartbeatMs: Long,
        headsetConnected: Boolean,
        intervalSec: Int = DEFAULT_KEEPALIVE_INTERVAL_SEC,
    ): LiveKeepaliveOutcome {
        if (!liveOnline || lastVoiceOrAudioActiveMs <= 0L || geminiSpeakingNow) {
            return LiveKeepaliveOutcome(LiveKeepaliveAction.NONE)
        }
        val intervalMs = intervalSec.coerceIn(45, 180) * 1000L
        if (nowMs - lastVoiceOrAudioActiveMs < intervalMs) {
            return LiveKeepaliveOutcome(LiveKeepaliveAction.NONE)
        }
        if (liveMuted) {
            if (lastHeartbeatMs > 0L && (nowMs - lastHeartbeatMs) < MUTED_REMINDER_COOLDOWN_MS) {
                return LiveKeepaliveOutcome(LiveKeepaliveAction.NONE)
            }
            return LiveKeepaliveOutcome(
                LiveKeepaliveAction.MUTED_REMINDER,
                "Gemini Live 当前已静音，请取消静音或说句话防超时断开。",
            )
        }
        if (lastHeartbeatMs > 0L && (nowMs - lastHeartbeatMs) < intervalMs) {
            return LiveKeepaliveOutcome(LiveKeepaliveAction.NONE)
        }
        return if (headsetConnected) {
            LiveKeepaliveOutcome(
                LiveKeepaliveAction.HEADSET_WHISPER,
                "静默已超八十秒，顺口说句继续，防 Live 超时断开。",
            )
        } else {
            LiveKeepaliveOutcome(LiveKeepaliveAction.SPEAK_ACOUSTIC, DEFAULT_HEARTBEAT_PHRASE)
        }
    }

    fun computeTextQuota(
        todayLiveSec: Int,
        todayGeminiTextUsedSec: Int,
        ratioLiveToText: Int = 2,
        coldStartGraceSec: Int = DAILY_COLD_START_TEXT_GRACE_SEC,
        verifiedSlotsToday: Int = 0,
        bonusSecPerVerifiedSlot: Int = 0,
        maxDailyEarnedCapSec: Int = 24 * 3600,
    ): LiveQuotaSnapshot {
        val ratio = ratioLiveToText.coerceIn(1, 12)
        val liveSafe = todayLiveSec.coerceAtLeast(0)
        val textSafe = todayGeminiTextUsedSec.coerceAtLeast(0)
        val bonus = verifiedSlotsToday.coerceAtLeast(0) * bonusSecPerVerifiedSlot.coerceAtLeast(0)
        val earned = (liveSafe / ratio + coldStartGraceSec + bonus)
            .coerceAtMost(maxDailyEarnedCapSec.coerceAtLeast(coldStartGraceSec))
        val remaining = (earned - textSafe).coerceAtLeast(0)
        return LiveQuotaSnapshot(
            todayLiveSec = liveSafe,
            todayGeminiTextUsedSec = textSafe,
            earnedTextSec = earned,
            remainingTextSec = remaining,
            blocked = remaining <= 0,
        )
    }

    /**
     * V26.9.0 Live-vs-Text gate: keeps Gemini Live open while throttling pure text-chat abuse.
     * Supports 10:1 / 5:1 / 3:1 Live-to-Text ratios + verified-slice text bonus (+2m/slot, capped).
     */
    fun evaluateTextModeGate(
        todayLiveSec: Int,
        todayGeminiTextUsedSec: Int,
        verifiedSlotsToday: Int,
        ratioLiveToText: Int = 5,
        enabled: Boolean = true,
        coldStartGraceSec: Int = DAILY_COLD_START_TEXT_GRACE_SEC,
        bonusSecPerSlot: Int = 120,
    ): LiveQuotaSnapshot {
        val base = computeTextQuota(
            todayLiveSec = todayLiveSec,
            todayGeminiTextUsedSec = todayGeminiTextUsedSec,
            ratioLiveToText = ratioLiveToText,
            coldStartGraceSec = coldStartGraceSec,
            verifiedSlotsToday = verifiedSlotsToday,
            bonusSecPerVerifiedSlot = bonusSecPerSlot,
            maxDailyEarnedCapSec = DEFAULT_DAILY_TEXT_CAP_SEC,
        )
        return base.copy(blocked = enabled && base.remainingTextSec <= 0)
    }

    /**
     * V26.9.6 Draft-to-Live Baton:
     * Recognizes that text Gemini is smart & low-friction for drafting instructions,
     * while Gemini Live carries higher cognitive intensity. Allows a 4m drafting runway,
     * whispers a soft handoff nudge at 3m30s, and hands the baton to Live at 4m00s.
     */
    fun evaluateDraftToLiveBaton(
        liveOnline: Boolean,
        continuousTextStreakSec: Int,
        draftWindowSec: Int = DEFAULT_DRAFT_WINDOW_SEC,
        softWarnSec: Int = DEFAULT_SOFT_WARN_SEC,
        enabled: Boolean = true,
    ): DraftBatonDecision {
        val streak = continuousTextStreakSec.coerceAtLeast(0)
        if (liveOnline) {
            return DraftBatonDecision(
                phase = DraftBatonPhase.LIVE_ACTIVE,
                textStreakSec = 0,
                remainingDraftSec = draftWindowSec,
                shouldSoftNudge = false,
                shouldForceLiveHandoff = false,
                headline = "Live 伴航在线 · 已重置文字备稿计时",
                actionHint = "正在语音实操中，当前不计入文字滞留。",
            )
        }
        val win = draftWindowSec.coerceIn(120, 600)
        val warn = softWarnSec.coerceIn(60, win - 15)
        if (!enabled) {
            return DraftBatonDecision(
                phase = DraftBatonPhase.DRAFTING_ALLOWED,
                textStreakSec = streak,
                remainingDraftSec = (win - streak).coerceAtLeast(0),
                shouldSoftNudge = false,
                shouldForceLiveHandoff = false,
                headline = "文字备稿放行中",
                actionHint = "文字备稿交棒阀未开启，随时可切 Live。",
            )
        }
        val rem = (win - streak).coerceAtLeast(0)
        if (streak >= win) {
            return DraftBatonDecision(
                phase = DraftBatonPhase.BATON_DUE,
                textStreakSec = streak,
                remainingDraftSec = 0,
                shouldSoftNudge = false,
                shouldForceLiveHandoff = true,
                headline = "文字备稿已满 ${win / 60} 分钟 · 交棒进 Gemini Live",
                actionHint = "思路与命令已备好，切入 Live 实时语音过招；Live 接通后自动重置备稿窗。",
            )
        }
        if (streak >= warn) {
            return DraftBatonDecision(
                phase = DraftBatonPhase.SOFT_HANDOFF_WARNING,
                textStreakSec = streak,
                remainingDraftSec = rem,
                shouldSoftNudge = true,
                shouldForceLiveHandoff = false,
                headline = "备稿余 ${rem} 秒 · 准备转 Live",
                actionHint = "发完当前这条指令，直接点右下角 Live 开口过招。",
            )
        }
        return DraftBatonDecision(
            phase = DraftBatonPhase.DRAFTING_ALLOWED,
            textStreakSec = streak,
            remainingDraftSec = rem,
            shouldSoftNudge = false,
            shouldForceLiveHandoff = false,
            headline = "文字备稿窗（余 ${(rem + 59) / 60}m）",
            actionHint = "先用文字模型梳理思路与命令，到点再转 Live 实操。",
        )
    }

    const val STRICT_VISION_DROP_GRACE_SEC = 25
    const val STRICT_VISION_ALERT_COOLDOWN_MS = 90_000L

    fun evaluateStrictVisionCamera(
        strictCameraEnabled: Boolean,
        liveOnline: Boolean,
        cameraOrScreenActive: Boolean,
        cameraYieldActive: Boolean,
        cameraOfflineSec: Int,
        lastAlertWallMs: Long,
        nowWallMs: Long,
    ): StrictVisionLiveVerdict {
        if (!strictCameraEnabled || !liveOnline || cameraOrScreenActive || cameraYieldActive) {
            return StrictVisionLiveVerdict(
                cameraMissing = false,
                shouldAlert = false,
                cameraOfflineSec = 0,
                capsuleTag = "",
                alertPrompt = "",
            )
        }
        val offSec = cameraOfflineSec.coerceAtLeast(0)
        val cooledDown = lastAlertWallMs <= 0L || (nowWallMs - lastAlertWallMs) >= STRICT_VISION_ALERT_COOLDOWN_MS
        val shouldAlert = offSec >= STRICT_VISION_DROP_GRACE_SEC && cooledDown
        val tag = if (offSec >= 8) "📷画面断${offSec}s" else ""
        return StrictVisionLiveVerdict(
            cameraMissing = true,
            shouldAlert = shouldAlert,
            cameraOfflineSec = offSec,
            capsuleTag = tag,
            alertPrompt = "Gemini Live 摄像头画面已断开 ${offSec} 秒，请顺手点亮摄像头保持视觉伴航。",
        )
    }
}
