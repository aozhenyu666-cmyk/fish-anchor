package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * V26.9.0 Pure-JVM Global Dispatch Governor Engine.
 *
 * Unifies the previously competing proactive schedulers (`ProactiveDepartmentScheduleEngine`,
 * `ProactiveRhythmEngine`, `AccountabilityEscalator`, `HeadsetCognitiveCoachEngine`, `FeaturePushDeck`)
 * under one shared priority + cooldown + quiet-window contract so popups never collide or spam.
 */
enum class DispatchPriority(val level: Int, val label: String) {
    P0_OBLIGATION(0, "硬核销/到期强义务"),
    P1_STATE_TRIGGER(1, "状态驱动唤醒"),
    P2_DRIFT_RESCUE(2, "漏电/空转拉回"),
    P3_AMBIENT_NUDGE(3, "例行轻提醒"),
}

enum class SchedulerCooperationMode(val code: String, val label: String) {
    NORMAL("normal", "正常节奏"),
    SOFT_REENTRY("soft_reentry", "低阻降档重连"),
    CONSERVE_SILENT("conserve_silent", "静默防逆反保护"),
}

data class GovernorInput(
    val priority: DispatchPriority,
    val sourceTag: String,
    val nowWallMs: Long,
    val lastAnyProactiveWallMs: Long,
    val proactiveCountToday: Int,
    val dailyCap: Int = GlobalDispatchGovernorEngine.DEFAULT_DAILY_CAP,
    val minGapMinutes: Int = GlobalDispatchGovernorEngine.DEFAULT_MIN_GAP_MIN,
    val focusSliceRunning: Boolean = false,
    val breakPassActive: Boolean = false,
    val geminiLiveOnline: Boolean = false,
    val ownUiActive: Boolean = false,
    val inL0Recovery: Boolean = false,
    val curfewStage: NightCurfewStage = NightCurfewStage.DAYTIME,
    val mutedUntilWallMs: Long = 0L,
    val unansweredPopupStreak: Int = 0,
    val persistentActiveMode: Boolean = false,
)

data class GovernorVerdict(
    val allowed: Boolean,
    val reasonCode: String,
    val reason: String,
    val cooldownRemainingMin: Int = 0,
    val cooperationMode: SchedulerCooperationMode = SchedulerCooperationMode.NORMAL,
)

object GlobalDispatchGovernorEngine {
    const val DEFAULT_MIN_GAP_MIN = 25
    const val DEFAULT_DAILY_CAP = 6
    const val PERSISTENT_MIN_GAP_MIN = 15
    const val PERSISTENT_DAILY_CAP = 36

    fun evaluate(input: GovernorInput): GovernorVerdict {
        val coopMode = when {
            input.unansweredPopupStreak >= 4 -> SchedulerCooperationMode.CONSERVE_SILENT
            input.unansweredPopupStreak in 2..3 -> SchedulerCooperationMode.SOFT_REENTRY
            else -> SchedulerCooperationMode.NORMAL
        }
        if (input.priority == DispatchPriority.P0_OBLIGATION) {
            return GovernorVerdict(
                allowed = true,
                reasonCode = "p0_obligation",
                reason = "P0 强义务直通 (${input.sourceTag})",
                cooperationMode = coopMode,
            )
        }

        if (input.ownUiActive) {
            return GovernorVerdict(false, "own_ui_active", "语锚交互界面前台操作中，免打扰", cooperationMode = coopMode)
        }
        if (input.focusSliceRunning) {
            return GovernorVerdict(false, "focus_running", "专注切片倒计时运行中，严禁主动打断", cooperationMode = coopMode)
        }
        if (input.breakPassActive) {
            return GovernorVerdict(false, "break_pass", "合法放风期内静默让行", cooperationMode = coopMode)
        }
        if (input.geminiLiveOnline) {
            return GovernorVerdict(false, "gemini_live_online", "Gemini Live 语音/伴航在线中，静默保护专注", cooperationMode = coopMode)
        }
        if (input.inL0Recovery) {
            return GovernorVerdict(false, "l0_recovery", "L0 无罪恢复窗内免催促", cooperationMode = coopMode)
        }
        if (input.curfewStage != NightCurfewStage.DAYTIME) {
            return GovernorVerdict(false, "night_curfew", "${input.curfewStage.label}已收拢夜间非必要打扰", cooperationMode = coopMode)
        }
        if (input.mutedUntilWallMs > input.nowWallMs) {
            val remMin = ((input.mutedUntilWallMs - input.nowWallMs + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
            return GovernorVerdict(false, "user_muted", "用户开启主动调度静音（余 ${remMin}m）", remMin, coopMode)
        }
        if (!input.persistentActiveMode) {
            if (coopMode == SchedulerCooperationMode.CONSERVE_SILENT) {
                return GovernorVerdict(
                    allowed = false,
                    reasonCode = "cooperation_silent",
                    reason = "连续未配合已达 ${input.unansweredPopupStreak} 次，暂停非 P0 催促防逆反",
                    cooperationMode = coopMode,
                )
            }
            if (coopMode == SchedulerCooperationMode.SOFT_REENTRY && input.priority == DispatchPriority.P3_AMBIENT_NUDGE) {
                return GovernorVerdict(
                    allowed = false,
                    reasonCode = "cooperation_soft_suppress_p3",
                    reason = "低阻重连档已屏蔽例行轻提醒，仅保留关键唤醒",
                    cooperationMode = coopMode,
                )
            }
        }

        val safeCap = if (input.persistentActiveMode) {
            input.dailyCap.coerceAtLeast(PERSISTENT_DAILY_CAP).coerceIn(1, 48)
        } else {
            input.dailyCap.coerceIn(1, 20)
        }
        if (input.proactiveCountToday >= safeCap) {
            return GovernorVerdict(false, "daily_cap_reached", "今日主动唤醒已达上限 (${input.proactiveCountToday}/$safeCap)", cooperationMode = coopMode)
        }

        val effectiveGapMin = when {
            input.persistentActiveMode -> input.minGapMinutes.coerceAtMost(PERSISTENT_MIN_GAP_MIN).coerceIn(5, 30)
            coopMode == SchedulerCooperationMode.SOFT_REENTRY -> (input.minGapMinutes * 2).coerceAtMost(50)
            else -> input.minGapMinutes
        }
        val gapMs = effectiveGapMin.coerceIn(5, 90) * 60_000L
        if (input.lastAnyProactiveWallMs > 0L && input.nowWallMs >= input.lastAnyProactiveWallMs) {
            val elapsed = input.nowWallMs - input.lastAnyProactiveWallMs
            if (elapsed < gapMs) {
                val remMin = ((gapMs - elapsed + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
                return GovernorVerdict(
                    allowed = false,
                    reasonCode = "global_cooldown",
                    reason = "全局调度冷却中（距上次触发不足 ${effectiveGapMin}m · 余 ${remMin}m）",
                    cooldownRemainingMin = remMin,
                    cooperationMode = coopMode,
                )
            }
        }

        return GovernorVerdict(
            allowed = true,
            reasonCode = "ok",
            reason = "全局调度总闸放行 (${input.sourceTag})",
            cooperationMode = coopMode,
        )
    }
}
