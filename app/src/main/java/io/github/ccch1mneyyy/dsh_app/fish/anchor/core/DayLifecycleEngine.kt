package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Six-phase 24-hour continuous lifecycle state machine (07:00 -> next-day 04:00 rollover -> 07:00).
 * Combines continuous relay ("What's Next?") + midday recalibration (countering 50% decay) +
 * evening wrap-up ("Finish Day") + bedtime late-night shield.
 */
enum class DayPhase(
    val code: String,
    val label: String,
    val shortTag: String,
    val subtitle: String,
) {
    MORNING_IGNITION(
        code = "morning_ignition",
        label = "P1 · 晨间点火",
        shortTag = "P1 点火",
        subtitle = "接住昨晚第 1 个起手动作并选定今日精力档",
    ),
    ACTIVE_FLOW(
        code = "active_flow",
        label = "P2 · 连续推进流",
        shortTag = "P2 推进",
        subtitle = "随行视界底层常驻 · 每段结束自动弹下一棒接力",
    ),
    MIDDAY_BUFFER(
        code = "midday_buffer",
        label = "P4a · 午间静音缓冲",
        shortTag = "P4 午休",
        subtitle = "12:00–13:45 低打扰缓冲，Live 退居热待命",
    ),
    MIDDAY_RECALIBRATE(
        code = "midday_recalibrate",
        label = "P4b · 午后半日重校准",
        shortTag = "P4 重算",
        subtitle = "用上午客观 4 栏抄表校准下午计划，专治 50% 衰减",
    ),
    EVENING_WRAP_UP(
        code = "evening_wrap_up",
        label = "P5 · 晚间封账与交接",
        shortTag = "P5 封账",
        subtitle = "复盘今日客观账本、定明早第 1 步并同步 Obsidian",
    ),
    BEDTIME_SHIELD(
        code = "bedtime_shield",
        label = "P6 · 夜间防熬夜静默",
        shortTag = "P6 护眠",
        subtitle = "23:00–07:00 休眠 Live 强制拉回，保留娱乐红区护眠锁",
    ),
    ;

    companion object {
        fun fromCode(raw: String?): DayPhase =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: ACTIVE_FLOW
    }
}

enum class UnlockTriggerKind(val label: String) {
    NONE("无需弹窗"),
    MORNING_IGNITION("晨间点火 · 接住昨晚起手动作"),
    IDLE_RETRO_CAPTURE("离屏归因 · 刚才去干嘛了"),
    MIDDAY_RECALIBRATE("午后重校准 · 防止死扛上午计划"),
    EVENING_WRAP_UP("晚间封账 · 锁定明早第一步"),
}

enum class LiveFrameworkState(val code: String, val label: String) {
    LIVE_ONLINE("live_online", "Live / 随行视界常驻中"),
    MEDIA_MUTUAL_YIELD("media_yield", "音视频互斥 · 自动让行"),
    YIELD_COOLDOWN("yield_cooldown", "停播 20s 冷却缓冲"),
    TEXT_BRAIN_ACTIVE("text_brain", "Gemini 文字主脑裁决中"),
    LIVE_PULLBACK_REQUIRED("pullback", "伴航已离线 · 待唤回"),
    NIGHT_OR_BUFFER_STANDBY("standby", "夜间 / 午休合法待命"),
    ;

    fun isSatisfiedForArbiter(): Boolean =
        this == LIVE_ONLINE ||
            this == MEDIA_MUTUAL_YIELD ||
            this == YIELD_COOLDOWN ||
            this == TEXT_BRAIN_ACTIVE ||
            this == NIGHT_OR_BUFFER_STANDBY
}

data class LiveStateEvaluation(
    val state: LiveFrameworkState,
    val yieldReason: String = "",
    val mediaYieldActiveNow: Boolean = false,
)

object DayLifecycleEngine {
    const val DEFAULT_ROLLOVER_HOUR = 4
    const val IDLE_RETRO_THRESHOLD_MIN = 35
    const val MEDIA_YIELD_COOLDOWN_MS = 20_000L

    fun logicalDayKey(nowMs: Long, rolloverHour: Int = DEFAULT_ROLLOVER_HOUR): String {
        val shiftedMs = nowMs - rolloverHour.coerceIn(0, 6) * 3600_000L
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("Asia/Shanghai")
        }
        return fmt.format(Date(shiftedMs))
    }

    fun resolveDayPhase(
        hourOfDay: Int,
        minuteOfHour: Int = 0,
        morningIgnitedToday: Boolean = false,
        middayRecalibratedToday: Boolean = false,
        eveningWrappedToday: Boolean = false,
    ): DayPhase {
        val totalMin = (hourOfDay.coerceIn(0, 23) * 60) + minuteOfHour.coerceIn(0, 59)
        return when {
            totalMin >= 23 * 60 || totalMin < 7 * 60 -> DayPhase.BEDTIME_SHIELD
            totalMin in (7 * 60)..(10 * 60 + 30) && !morningIgnitedToday -> DayPhase.MORNING_IGNITION
            totalMin in (12 * 60) until (13 * 60 + 45) -> DayPhase.MIDDAY_BUFFER
            totalMin in (13 * 60 + 45)..(15 * 60 + 30) && !middayRecalibratedToday -> DayPhase.MIDDAY_RECALIBRATE
            totalMin in (21 * 60) until (23 * 60) && !eveningWrappedToday -> DayPhase.EVENING_WRAP_UP
            else -> DayPhase.ACTIVE_FLOW
        }
    }

    fun evaluateUnlockTrigger(
        hourOfDay: Int,
        minuteOfHour: Int,
        morningIgnitedToday: Boolean,
        middayRecalibratedToday: Boolean,
        eveningWrappedToday: Boolean,
        screenOffDurationMin: Int,
        activeFocusRunning: Boolean,
        activeBreakRunning: Boolean,
        idleCooldownOk: Boolean,
    ): UnlockTriggerKind {
        if (activeFocusRunning || activeBreakRunning) return UnlockTriggerKind.NONE
        val phase = resolveDayPhase(
            hourOfDay = hourOfDay,
            minuteOfHour = minuteOfHour,
            morningIgnitedToday = morningIgnitedToday,
            middayRecalibratedToday = middayRecalibratedToday,
            eveningWrappedToday = eveningWrappedToday,
        )
        return when {
            phase == DayPhase.MORNING_IGNITION -> UnlockTriggerKind.MORNING_IGNITION
            phase == DayPhase.MIDDAY_RECALIBRATE -> UnlockTriggerKind.MIDDAY_RECALIBRATE
            phase == DayPhase.EVENING_WRAP_UP -> UnlockTriggerKind.EVENING_WRAP_UP
            phase == DayPhase.ACTIVE_FLOW &&
                screenOffDurationMin >= IDLE_RETRO_THRESHOLD_MIN &&
                idleCooldownOk -> UnlockTriggerKind.IDLE_RETRO_CAPTURE
            else -> UnlockTriggerKind.NONE
        }
    }

    /**
     * Option A Strict Audio Mutual Exclusion:
     * Live only yields automatically to:
     * 1) Phone / VoIP calls (`inPhoneCall`)
     * 2) Media playing inside configured Tier 1 `studyWorkPackages` OR active authorized `activePassPkg`
     * 3) Explicit user-declared `manualYieldUntilMs`
     * Unauthorized Tier 3 entertainment apps NEVER earn mutual-exclusion yield.
     */
    fun evaluateLiveFrameworkState(
        liveSignalOnline: Boolean,
        frontPackage: String?,
        dayPhase: DayPhase,
        playingMediaPkg: String,
        playingMediaTitle: String,
        audioMediaActive: Boolean,
        inPhoneCall: Boolean,
        studyWorkPackages: Collection<String>,
        activePassPkg: String,
        activePassUntilMs: Long,
        manualYieldUntilMs: Long,
        lastMediaYieldMs: Long,
        nowMs: Long,
    ): LiveStateEvaluation {
        val cleanFront = frontPackage?.trim().orEmpty()
        val frontInGemini = cleanFront in ProtectedAppPolicy.GEMINI_PACKAGES
        if (liveSignalOnline) {
            return LiveStateEvaluation(LiveFrameworkState.LIVE_ONLINE, "随行视界 / Live 在线伴航")
        }
        if (frontInGemini) {
            return LiveStateEvaluation(LiveFrameworkState.TEXT_BRAIN_ACTIVE, "Gemini 文字主脑前台裁决中")
        }

        val authorizedSet = HashSet<String>(studyWorkPackages.size + 2).apply {
            studyWorkPackages.forEach { add(it.trim()) }
            if (activePassPkg.isNotBlank() && nowMs < activePassUntilMs) {
                add(activePassPkg.trim())
            }
        }
        val cleanMediaPkg = playingMediaPkg.trim()
        val isAuthorizedMediaSession = cleanMediaPkg.isNotEmpty() && cleanMediaPkg in authorizedSet
        val isFallbackFrontMedia = cleanMediaPkg.isEmpty() && audioMediaActive && cleanFront in authorizedSet

        if (inPhoneCall) {
            return LiveStateEvaluation(
                state = LiveFrameworkState.MEDIA_MUTUAL_YIELD,
                yieldReason = "系统通话进行中 · Live 自动互斥休眠",
                mediaYieldActiveNow = true,
            )
        }
        if (nowMs < manualYieldUntilMs) {
            val remMin = ((manualYieldUntilMs - nowMs + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
            return LiveStateEvaluation(
                state = LiveFrameworkState.MEDIA_MUTUAL_YIELD,
                yieldReason = "已声明合法互斥让行（剩 ${remMin}m）",
                mediaYieldActiveNow = true,
            )
        }
        if (isAuthorizedMediaSession || isFallbackFrontMedia) {
            val titleHint = playingMediaTitle.trim().take(24).ifBlank { "学习/授权音视频" }
            return LiveStateEvaluation(
                state = LiveFrameworkState.MEDIA_MUTUAL_YIELD,
                yieldReason = "正在播放《$titleHint》· Live 自动让行",
                mediaYieldActiveNow = true,
            )
        }
        if (lastMediaYieldMs > 0L && (nowMs - lastMediaYieldMs) in 0L until MEDIA_YIELD_COOLDOWN_MS) {
            val remSec = ((MEDIA_YIELD_COOLDOWN_MS - (nowMs - lastMediaYieldMs) + 999L) / 1000L).toInt().coerceAtLeast(1)
            return LiveStateEvaluation(
                state = LiveFrameworkState.YIELD_COOLDOWN,
                yieldReason = "刚停播缓冲中（${remSec}s 后自动恢复伴航）",
                mediaYieldActiveNow = false,
            )
        }
        if (dayPhase == DayPhase.BEDTIME_SHIELD || dayPhase == DayPhase.MIDDAY_BUFFER) {
            return LiveStateEvaluation(
                state = LiveFrameworkState.NIGHT_OR_BUFFER_STANDBY,
                yieldReason = "${dayPhase.label} · 免占麦待命",
                mediaYieldActiveNow = false,
            )
        }
        return LiveStateEvaluation(
            state = LiveFrameworkState.LIVE_PULLBACK_REQUIRED,
            yieldReason = "随行视界未开启或已断开",
            mediaYieldActiveNow = false,
        )
    }
}
