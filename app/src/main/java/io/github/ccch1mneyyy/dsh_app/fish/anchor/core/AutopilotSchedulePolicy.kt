package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

data class AutopilotTrigger(
    val preset: PlaybookPreset,
    val slotId: String,
    val slotMinute: Int,
    val effectiveMinutes: Int,
    val downshifted: Boolean,
    val wakeAction: String,
)

/**
 * Pure JVM-testable zero-willpower full-day schedule autopilot engine.
 * Evaluates scheduled PlaybookPresets (`startTime` = HH:mm) against current minuteOfDay,
 * and auto-downshifts duration to 15m warm-up if earlier slot(s) today were missed.
 */
object AutopilotSchedulePolicy {
    private val HHMM_RE = Regex("^([01]?\\d|2[0-3]):([0-5]\\d)$")
    private const val TRIGGER_GRACE_MIN = 45
    private const val COOLDOWN_MS = 60_000L

    fun parseMinuteOfDay(hhmm: String?): Int? {
        val clean = hhmm?.trim().orEmpty()
        val m = HHMM_RE.matchEntire(clean) ?: return null
        val h = m.groupValues[1].toIntOrNull() ?: return null
        val min = m.groupValues[2].toIntOrNull() ?: return null
        return h * 60 + min
    }

    fun formatMinuteOfDay(minuteOfDay: Int): String {
        val m = minuteOfDay.coerceIn(0, 1439)
        return "%02d:%02d".format(m / 60, m % 60)
    }

    fun slotKeyFor(preset: PlaybookPreset): String =
        "${preset.id}@${preset.startTime.trim()}"

    fun evaluateScheduledSlot(
        playbooks: List<PlaybookPreset>,
        config: AnchorConfig,
        runtime: AnchorRuntimeState,
        minuteOfDay: Int,
        nowElapsedMs: Long,
    ): AutopilotTrigger? {
        if (!config.lockEnabled || !config.autopilotScheduleEnabled) return null
        if (runtime.state != AnchorState.IDLE_STANDBY) return null
        if (runtime.pendingWakeProofTitle.isNotBlank()) return null
        if (nowElapsedMs > 0L && runtime.autopilotLastTriggeredElapsedMs > 0L &&
            nowElapsedMs - runtime.autopilotLastTriggeredElapsedMs < COOLDOWN_MS
        ) {
            return null
        }

        val scheduled = playbooks.mapNotNull { preset ->
            val slotMin = parseMinuteOfDay(preset.startTime) ?: return@mapNotNull null
            preset to slotMin
        }.sortedBy { it.second }

        val candidate = scheduled.lastOrNull { (preset, slotMin) ->
            val diff = minuteOfDay - slotMin
            diff in 0..TRIGGER_GRACE_MIN && slotKeyFor(preset) !in runtime.triggeredAutopilotSlotIds
        } ?: return null

        val (preset, slotMin) = candidate
        val downshifted = runtime.missedSlotsToday > 0
        val effectiveMin = if (downshifted) {
            15.coerceAtMost(preset.defaultMin.coerceAtLeast(15))
        } else {
            preset.defaultMin.coerceIn(10, config.normalized().examHardCapMin)
        }
        val wake = preset.wakeAction.ifBlank {
            "离开屏幕坐到桌面/书桌前，写出此刻要推进的第 1 个最小物理动作"
        }
        return AutopilotTrigger(
            preset = preset,
            slotId = slotKeyFor(preset),
            slotMinute = slotMin,
            effectiveMinutes = effectiveMin,
            downshifted = downshifted,
            wakeAction = wake,
        )
    }

    fun nextScheduledSlot(
        playbooks: List<PlaybookPreset>,
        minuteOfDay: Int,
    ): Pair<PlaybookPreset, Int>? = playbooks.mapNotNull { p ->
        parseMinuteOfDay(p.startTime)?.let { m -> p to m }
    }.filter { it.second > minuteOfDay }
        .minByOrNull { it.second }
}
