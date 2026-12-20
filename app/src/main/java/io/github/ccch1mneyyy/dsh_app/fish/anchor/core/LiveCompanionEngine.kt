package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

enum class LiveSessionState(val label: String) {
    LIVE_ONLINE("Live 伴航在线"),
    CONNECTING("正在拉起 Live"),
    DROPPED_GRACE("Live 掉线提醒"),
    STANDBY("Live 待机"),
}

data class LiveQuotaSnapshot(
    val todayLiveSec: Int,
    val todayGeminiTextUsedSec: Int,
    val earnedTextSec: Int,
    val remainingTextSec: Int,
    val blocked: Boolean,
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "todayLiveSec" to todayLiveSec,
        "todayGeminiTextUsedSec" to todayGeminiTextUsedSec,
        "earnedTextSec" to earnedTextSec,
        "remainingTextSec" to remainingTextSec,
        "blocked" to blocked,
    )
}

enum class DraftBatonPhase(val code: String, val label: String) {
    LIVE_ACTIVE("live_active", "Live 伴航中"),
    DRAFTING_ALLOWED("drafting_allowed", "文字备稿窗"),
    SOFT_HANDOFF_WARNING("soft_warning", "即将交棒 Live"),
    BATON_DUE("baton_due", "备稿满 4m · 转 Live"),
}

data class DraftBatonDecision(
    val phase: DraftBatonPhase,
    val textStreakSec: Int,
    val remainingDraftSec: Int,
    val shouldSoftNudge: Boolean,
    val shouldForceLiveHandoff: Boolean,
    val headline: String,
    val actionHint: String,
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "phase" to phase.code,
        "label" to phase.label,
        "textStreakSec" to textStreakSec,
        "remainingDraftSec" to remainingDraftSec,
        "shouldSoftNudge" to shouldSoftNudge,
        "shouldForceLiveHandoff" to shouldForceLiveHandoff,
        "headline" to headline,
        "actionHint" to actionHint,
    )
}

/**
 * Pure JVM-testable Gemini Live vs Text Companion Engine (distilled from main v26.13.1).
 * Intentionally excludes legacy fake-heartbeat TTS auto-speak logic.
 */
object LiveCompanionEngine {
    const val DAILY_COLD_START_TEXT_GRACE_SEC = 180
    const val DROPPED_ALERT_THRESHOLD_SEC = 15
    const val DEFAULT_DRAFT_WINDOW_SEC = 240
    const val DEFAULT_SOFT_WARN_SEC = 210
    const val DEFAULT_DAILY_TEXT_CAP_SEC = 18 * 60
    const val MIN_LIVE_SEC_TO_RESET_TEXT_ROUND = 60

    fun shouldResetTextRoundOnLive(
        continuousLiveSec: Int,
        minRequiredSec: Int = MIN_LIVE_SEC_TO_RESET_TEXT_ROUND,
    ): Boolean = continuousLiveSec >= minRequiredSec.coerceIn(15, 300)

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
        thresholdSec: Int = DROPPED_ALERT_THRESHOLD_SEC,
    ): LiveSessionState {
        if (liveOnline) return LiveSessionState.LIVE_ONLINE
        if (nowMs < connectingUntilMs) return LiveSessionState.CONNECTING
        val dropMs = thresholdSec.coerceIn(15, 60) * 1000L
        val dropped = inStudyWindow && lastLiveSeenMs > 0L && (nowMs - lastLiveSeenMs) >= dropMs
        return if (dropped) LiveSessionState.DROPPED_GRACE else LiveSessionState.STANDBY
    }

    /** 2:1 Live-to-Text quota economy with 3m daily cold-start grace. */
    fun computeTextQuota(
        todayLiveSec: Int,
        todayGeminiTextUsedSec: Int,
        ratioLiveToText: Int = 2,
        coldStartGraceSec: Int = DAILY_COLD_START_TEXT_GRACE_SEC,
        verifiedSlotsToday: Int = 0,
        bonusSecPerVerifiedSlot: Int = 0,
        maxDailyEarnedCapSec: Int = DEFAULT_DAILY_TEXT_CAP_SEC,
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

    /** Draft-to-Live Baton: 4m drafting runway, soft nudge at 3m30s, handoff prompt at 4m00s. */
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
                headline = "Live 在线 · 已重置文字备稿",
                actionHint = "语音伴航中，不计文字滞留",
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
                headline = "文字备稿放行",
                actionHint = "随时可交棒转入 Live",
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
                headline = "文字备稿满 ${win / 60}m · 请转 Live",
                actionHint = "简报已就绪，切入 Live 开口过招",
            )
        }
        if (streak >= warn) {
            return DraftBatonDecision(
                phase = DraftBatonPhase.SOFT_HANDOFF_WARNING,
                textStreakSec = streak,
                remainingDraftSec = rem,
                shouldSoftNudge = true,
                shouldForceLiveHandoff = false,
                headline = "备稿余 ${rem}s · 准备转 Live",
                actionHint = "发完当前这条就切 Live 实操",
            )
        }
        return DraftBatonDecision(
            phase = DraftBatonPhase.DRAFTING_ALLOWED,
            textStreakSec = streak,
            remainingDraftSec = rem,
            shouldSoftNudge = false,
            shouldForceLiveHandoff = false,
            headline = "文字备稿窗（余 ${(rem + 59) / 60}m）",
            actionHint = "先用文字备稿，满 4m 交棒 Live",
        )
    }
}
