package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import java.util.Calendar
import java.util.TimeZone

data class GovernorDecision(
    val allowed: Boolean, val reason: String, val gateMode: String = "",
)

/**
 * Pure-JVM unified trigger governor for Companion Next v27.1:
 * Coordinates Live drop gate (15s/30s), silent single-app fence (15s), 15m idle icebreaker,
 * night double-stage curfew (22:30 warn / 23:30 lock, Fri/Sat exempt), and legal grace windows.
 */
@Deprecated("Frozen/Retired in v28.2 — replaced by BioCognitiveCoordinator")
object DispatchGovernor {
    const val INIT_CONNECT_GRACE_SEC = 25
    const val NET_DROP_GRACE_SEC = 12
    const val IDLE_ICEBREAKER_MS = 15 * 60_000L
    const val ICEBREAKER_THROTTLE_MS = 10 * 60_000L
    private val SHANGHAI_TZ: TimeZone = TimeZone.getTimeZone("Asia/Shanghai")

    fun isWindDownOrCurfew(dayMode: DayModeSnapshot, nowMs: Long): Boolean {
        if (dayMode.isCurfewExemptNight) return false
        val cal = Calendar.getInstance(SHANGHAI_TZ).apply { timeInMillis = nowMs }
        val min = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return min >= 22 * 60 + 30 || min < 6 * 60 + 30
    }

    fun isHardCurfewLock(dayMode: DayModeSnapshot, nowMs: Long, enabled: Boolean): Boolean {
        if (!enabled || dayMode.isCurfewExemptNight) return false
        return dayMode.isNightCurfewWindow
    }

    /** True after diaryCheckinMinute (default 22:00) until today's independent photo+text diary is saved. */
    fun isDiaryCheckinRequiredNow(nowMs: Long, diaryDoneToday: Boolean, checkinMinute: Int = 22 * 60): Boolean {
        if (diaryDoneToday) return false
        val cal = Calendar.getInstance(SHANGHAI_TZ).apply { timeInMillis = nowMs }
        val min = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return min >= checkinMinute.coerceIn(19 * 60, 23 * 60 + 50)
    }

    fun shouldTriggerLiveGate(
        offlineSec: Int,
        thresholdSec: Int,
        inPhoneCall: Boolean,
        cameraInUse: Boolean,
        screenOff: Boolean,
        elapsedSinceStartSec: Int,
        elapsedSinceNetDropSec: Int,
    ): GovernorDecision {
        val safeThresh = if (thresholdSec >= 25) 30 else 15
        return when {
            screenOff -> GovernorDecision(false, "息屏豁免")
            inPhoneCall -> GovernorDecision(false, "通话豁免")
            cameraInUse -> GovernorDecision(false, "相机/扫码豁免")
            elapsedSinceStartSec in 0 until INIT_CONNECT_GRACE_SEC ->
                GovernorDecision(false, "初连缓冲 window（${INIT_CONNECT_GRACE_SEC}s）")
            elapsedSinceNetDropSec in 0 until NET_DROP_GRACE_SEC ->
                GovernorDecision(false, "切网/VPN 宽限（${NET_DROP_GRACE_SEC}s）")
            offlineSec < safeThresh ->
                GovernorDecision(false, "顶部倒数缓冲（${offlineSec}/${safeThresh}s）")
            else -> GovernorDecision(true, "硬件确认 Live 离线满 ${offlineSec}s", gateMode = "LIVE_REQUIRED")
        }
    }

    fun shouldTriggerSilentFence(
        outOfTargetSec: Int,
        thresholdSec: Int,
        inPhoneCall: Boolean,
        cameraInUse: Boolean,
        screenOff: Boolean,
    ): GovernorDecision {
        val safeThresh = if (thresholdSec >= 25) 30 else 15
        return when {
            screenOff -> GovernorDecision(false, "息屏豁免")
            inPhoneCall -> GovernorDecision(false, "通话豁免")
            cameraInUse -> GovernorDecision(false, "相机/扫码豁免")
            outOfTargetSec < safeThresh -> GovernorDecision(false, "切出倒数（${outOfTargetSec}/${safeThresh}s）")
            else -> GovernorDecision(true, "离开绑定目标 App 满 ${outOfTargetSec}s", gateMode = "SILENT_FENCE")
        }
    }

    /** Triggers 15m idle icebreaker ONLY for MAINLINE matters with decay >= 50 (never chores, zero 60m snooze). */
    fun shouldTriggerIdleIcebreaker(
        nowMs: Long,
        lastActivityMs: Long,
        slotRunning: Boolean,
        inWorkWindow: Boolean,
        topMainlineDecayScore: Double,
        lastIcebreakerMs: Long,
        screenOff: Boolean,
    ): GovernorDecision {
        return when {
            screenOff -> GovernorDecision(false, "息屏中")
            slotRunning -> GovernorDecision(false, "切片执行中")
            !inWorkWindow -> GovernorDecision(false, "非工作窗口")
            topMainlineDecayScore < 50.0 -> GovernorDecision(false, "无衰减≥50高优主线")
            lastActivityMs <= 0L || (nowMs - lastActivityMs) < IDLE_ICEBREAKER_MS -> GovernorDecision(false, "未达 15m 空转")
            lastIcebreakerMs > 0L && (nowMs - lastIcebreakerMs) < ICEBREAKER_THROTTLE_MS -> GovernorDecision(false, "破冰节流中")
            else -> GovernorDecision(true, "工作窗空转超 15m 且主线衰减 ${topMainlineDecayScore}", gateMode = "IDLE_ICEBREAKER")
        }
    }
}
