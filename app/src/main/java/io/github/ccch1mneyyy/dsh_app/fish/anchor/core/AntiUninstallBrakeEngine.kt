package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * DetoxDroid-style 10-minute Emergency Brake for Anti-Uninstall / DeviceAdmin disarming.
 *
 * Replaces instant 0.2s rage-disarm inside FocusSanctuaryActivity while keeping an honest,
 * transparent exit hatch (never permanent bricking or malware lockout):
 *  - Disarmed: instant toggle / no friction.
 *  - Armed + no pending brake: starts a 10-minute cooling-off countdown.
 *  - Cooling: blocks instant disable, returns exact remaining countdown (`分秒`).
 *  - Ready window (10m..15m): allows clean deactivation on explicit second confirmation.
 *  - Expired (>15m): safely resets and requires a fresh 10-minute countdown.
 */
object AntiUninstallBrakeEngine {
    const val COOLING_DELAY_MS: Long = 10L * 60_000L
    const val CONFIRM_WINDOW_MS: Long = 5L * 60_000L

    enum class Status {
        DISARMED,
        ARMED_IDLE,
        COOLING,
        READY_TO_DISARM,
        EXPIRED_RESET,
    }

    data class BrakeDecision(
        val status: Status,
        val allowDisarmNow: Boolean,
        val nextReadyAtMs: Long,
        val remainingSec: Int,
        val message: String,
    )

    fun evaluateDisarmAttempt(
        antiUninstallEnabled: Boolean,
        maintenanceWindowActive: Boolean,
        brakeReadyAtMs: Long,
        nowMs: Long,
    ): BrakeDecision {
        if (!antiUninstallEnabled || maintenanceWindowActive) {
            return BrakeDecision(
                status = Status.DISARMED,
                allowDisarmNow = true,
                nextReadyAtMs = 0L,
                remainingSec = 0,
                message = if (maintenanceWindowActive) "处于维护窗内，允许停用防卸载" else "防卸载未开启",
            )
        }
        if (brakeReadyAtMs <= 0L) {
            val readyAt = nowMs + COOLING_DELAY_MS
            val remSec = (COOLING_DELAY_MS / 1000L).toInt()
            return BrakeDecision(
                status = Status.ARMED_IDLE,
                allowDisarmNow = false,
                nextReadyAtMs = readyAt,
                remainingSec = remSec,
                message = "已启动 10 分钟防冲动冷静刹车（10:00 后可确认停用）。若只想休息，建议点「领 10m 正当放风」而非卸载。",
            )
        }
        if (nowMs < brakeReadyAtMs) {
            val remSec = ((brakeReadyAtMs - nowMs + 999L) / 1000L).toInt().coerceAtLeast(1)
            val mm = remSec / 60
            val ss = remSec % 60
            val formatted = "${mm}分${ss.toString().padStart(2, '0')}秒"
            return BrakeDecision(
                status = Status.COOLING,
                allowDisarmNow = false,
                nextReadyAtMs = brakeReadyAtMs,
                remainingSec = remSec,
                message = "防卸载冷静刹车倒计时中（剩 $formatted）。冲动期请先去喝口水或领 10m 放风票。",
            )
        }
        if (nowMs <= brakeReadyAtMs + CONFIRM_WINDOW_MS) {
            return BrakeDecision(
                status = Status.READY_TO_DISARM,
                allowDisarmNow = true,
                nextReadyAtMs = 0L,
                remainingSec = 0,
                message = "10 分钟冷静期已满，已确认解除防卸载保护。",
            )
        }
        val restartAt = nowMs + COOLING_DELAY_MS
        return BrakeDecision(
            status = Status.EXPIRED_RESET,
            allowDisarmNow = false,
            nextReadyAtMs = restartAt,
            remainingSec = (COOLING_DELAY_MS / 1000L).toInt(),
            message = "上次冷静确认窗已过期，已重新启动 10 分钟防冲动冷静刹车。",
        )
    }
}
