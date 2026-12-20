package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs

data class BrickConfig(
    val enabled: Boolean = true,
    val continuousScreenOnMin: Int = 45,
    val screenOffResetMin: Int = 10,
    val brickDurationMin: Int = 12,
    val postSliceInterval: Int = 2,
    val postSliceRandomPct: Int = 40,
    val daytimeQuietSlotEnabled: Boolean = true,
    val emergencySec: Int = 60,
)

data class BrickStateSnapshot(
    val active: Boolean = false,
    val endsMs: Long = 0L,
    val emergencyUsed: Boolean = false,
    val emergencyEndsMs: Long = 0L,
    val reason: String = "",
    val continuousScreenOnSec: Int = 0,
    val pendingAfterSlice: Boolean = false,
)

data class BrickTriggerDecision(
    val shouldTrigger: Boolean,
    val deferAfterSlice: Boolean = false,
    val shouldAdvanceWarn: Boolean = false,
    val triggerKind: String = "", // SCREEN_ON_OVERLOAD | POST_SLICE_RANDOM | DAYTIME_QUIET
    val durationMin: Int = 12,
    val reason: String = "",
)

/**
 * Pure-JVM state machine for forced silent offscreen brick (`MODE_OFFSCREEN_BRICK`)
 * plus one deterministic-random daytime quiet window to break constant phone-in-hand loops.
 * Each brick allows exactly ONE 60-second emergency hatch before re-locking automatically.
 */
object OffscreenBrickEngine {
    private val SHANGHAI_TZ: TimeZone = TimeZone.getTimeZone("Asia/Shanghai")

    /** Returns the minute-of-day (e.g. 10:15..11:30 or 15:30..17:15) for today's random quiet slot. */
    fun computeDaytimeQuietMinute(dayKey: String): Int {
        val h = abs(dayKey.hashCode())
        val isMorning = (h % 2) == 0
        return if (isMorning) {
            10 * 60 + 15 + (h % 76) // 10:15 .. 11:30
        } else {
            15 * 60 + 30 + (h % 106) // 15:30 .. 17:15
        }
    }

    fun shouldTriggerAfterSlice(completedSlicesToday: Int, rollPct: Int, cfg: BrickConfig): Boolean {
        if (!cfg.enabled || cfg.postSliceInterval <= 0) return false
        if (completedSlicesToday <= 0 || completedSlicesToday % cfg.postSliceInterval != 0) return false
        return rollPct.coerceIn(0, 99) < cfg.postSliceRandomPct.coerceIn(0, 100)
    }

    fun isBlockedNow(state: BrickStateSnapshot, nowMs: Long): Boolean {
        if (!state.active || nowMs >= state.endsMs) return false
        if (state.emergencyEndsMs > 0L && nowMs < state.emergencyEndsMs) return false
        return true
    }

    fun isEmergencyButtonEnabled(state: BrickStateSnapshot): Boolean =
        state.active && !state.emergencyUsed

    fun activateBrick(
        nowMs: Long,
        durationMs: Long,
        reason: String,
    ): BrickStateSnapshot = BrickStateSnapshot(
        active = true,
        endsMs = nowMs + durationMs.coerceAtLeast(3_000L),
        emergencyUsed = false,
        emergencyEndsMs = 0L,
        reason = reason,
        continuousScreenOnSec = 0,
        pendingAfterSlice = false,
    )

    /** Grants the single 60s emergency hatch; returns null if already used or not active. */
    fun useEmergencyHatch(
        state: BrickStateSnapshot,
        nowMs: Long,
        emergencyDurationMs: Long = 60_000L,
    ): BrickStateSnapshot? {
        if (!state.active || state.emergencyUsed || nowMs >= state.endsMs) return null
        return state.copy(
            emergencyUsed = true,
            emergencyEndsMs = nowMs + emergencyDurationMs.coerceAtLeast(3_000L),
        )
    }

    fun evaluateTick(
        cfg: BrickConfig,
        state: BrickStateSnapshot,
        nowMs: Long,
        dayKey: String,
        daytimeQuietDoneToday: Boolean,
        sliceRunning: Boolean,
        inPhoneCall: Boolean,
        cameraInUse: Boolean,
        isLeisureMode: Boolean,
    ): BrickTriggerDecision {
        if (!cfg.enabled || state.active || isLeisureMode) {
            return BrickTriggerDecision(false)
        }
        val busyProtected = sliceRunning || inPhoneCall || cameraInUse

        // 1) Deferred brick waiting for slice/call end
        if (state.pendingAfterSlice) {
            return if (busyProtected) {
                BrickTriggerDecision(false, deferAfterSlice = true)
            } else {
                BrickTriggerDecision(
                    shouldTrigger = true,
                    triggerKind = "POST_SLICE_RANDOM",
                    durationMin = cfg.brickDurationMin.coerceIn(5, 25),
                    reason = "刚结束屏幕任务，进入强制离屏变砖护眼休息",
                )
            }
        }

        // 2) Continuous screen-on overload (>= 45m default)
        val screenLimitSec = cfg.continuousScreenOnMin.coerceIn(15, 120) * 60
        if (state.continuousScreenOnSec >= screenLimitSec) {
            return if (busyProtected) {
                BrickTriggerDecision(false, deferAfterSlice = true, reason = "连续亮屏已达阈值，当前任务结束后接上变砖")
            } else {
                BrickTriggerDecision(
                    shouldTrigger = true,
                    triggerKind = "SCREEN_ON_OVERLOAD",
                    durationMin = cfg.brickDurationMin.coerceIn(5, 25),
                    reason = "连续亮屏满 ${cfg.continuousScreenOnMin}m，强制静默变砖离屏",
                )
            }
        }

        // 3) Daytime random quiet window (1x/day, 60s advance warning)
        if (cfg.daytimeQuietSlotEnabled && !daytimeQuietDoneToday) {
            val cal = Calendar.getInstance(SHANGHAI_TZ).apply { timeInMillis = nowMs }
            val curMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
            val quietMin = computeDaytimeQuietMinute(dayKey)
            val diffMin = curMin - quietMin
            if (diffMin == -1 && cal.get(Calendar.SECOND) >= 0) {
                return BrickTriggerDecision(
                    shouldTrigger = false,
                    shouldAdvanceWarn = true,
                    triggerKind = "DAYTIME_QUIET",
                    durationMin = 10,
                    reason = "随机静默离屏将在 1 分钟内开始，请先放下手头刷屏",
                )
            }
            if (diffMin in 0..8) {
                return if (busyProtected) {
                    BrickTriggerDecision(false, deferAfterSlice = true)
                } else {
                    BrickTriggerDecision(
                        shouldTrigger = true,
                        triggerKind = "DAYTIME_QUIET",
                        durationMin = 10,
                        reason = "白天随机静默时间已到，手机扣放桌面 10 分钟",
                    )
                }
            }
        }

        return BrickTriggerDecision(false)
    }

    fun formatRemainingClock(remainingMs: Long): String {
        val totalSec = (remainingMs / 1000L).coerceAtLeast(0L)
        return "%02d:%02d".format(totalSec / 60L, totalSec % 60L)
    }
}
