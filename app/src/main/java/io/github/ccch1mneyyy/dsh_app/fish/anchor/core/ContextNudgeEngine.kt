package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Core Memory block (max 30 lines total, replace-only overwrite) +
 * diagnostic non-reactance nudge engine (SILENT when on track; Fact + Goal + Low-friction Step when drifting).
 */
data class CoreMemoryBlock(
    val human: List<String> = listOf("拿到半截易开跑，捧着手机易滑走"),
    val goal: List<String> = listOf("当前 30 天头号主线：拿到真实面试邀约"),
    val patterns: List<String> = listOf("先写 1 句对象和卡点，再开跑 15m"),
) {
    val totalLines: Int get() = human.size + goal.size + patterns.size

    fun toPromptText(): String = buildString {
        if (human.isNotEmpty()) appendLine("【个人规律】" + human.joinToString("；"))
        if (goal.isNotEmpty()) appendLine("【当前目标】" + goal.joinToString("；"))
        if (patterns.isNotEmpty()) appendLine("【有效口诀】" + patterns.joinToString("；"))
    }.trim()

    fun toMap(): Map<String, Any?> = linkedMapOf(
        "human" to human,
        "goal" to goal,
        "patterns" to patterns,
        "totalLines" to totalLines,
        "maxLines" to MAX_TOTAL_LINES,
    )

    companion object {
        const val MAX_TOTAL_LINES = 30
        const val MAX_SLOT_LINES = 10

        fun fromRawJson(raw: String?): CoreMemoryBlock {
            if (raw.isNullOrBlank()) return CoreMemoryBlock()
            val m = runCatching { AnchorJson.parse(raw) as? Map<*, *> }.getOrNull() ?: return CoreMemoryBlock()
            fun lines(key: String, fallback: List<String>): List<String> {
                val arr = (m[key] as? List<*>)?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() }?.take(64) }
                return if (arr != null) arr.take(MAX_SLOT_LINES) else fallback
            }
            return clamp(CoreMemoryBlock(
                human = lines("human", CoreMemoryBlock().human),
                goal = lines("goal", CoreMemoryBlock().goal),
                patterns = lines("patterns", CoreMemoryBlock().patterns),
            ))
        }

        fun toJson(block: CoreMemoryBlock): String = AnchorJson.encode(clamp(block).toMap())

        fun clamp(block: CoreMemoryBlock): CoreMemoryBlock {
            val h = cleanLines(block.human)
            val g = cleanLines(block.goal)
            val p = cleanLines(block.patterns)
            var rem = MAX_TOTAL_LINES
            val hC = h.take(rem); rem -= hC.size
            val gC = g.take(rem); rem -= gC.size
            val pC = p.take(rem)
            return CoreMemoryBlock(hC, gC, pC)
        }

        fun replaceSlot(current: CoreMemoryBlock, slot: String, newLines: List<String>): CoreMemoryBlock {
            val cleaned = cleanLines(newLines)
            return clamp(when (slot.lowercase()) {
                "human" -> current.copy(human = cleaned)
                "goal" -> current.copy(goal = cleaned)
                "patterns" -> current.copy(patterns = cleaned)
                else -> current
            })
        }

        private fun cleanLines(lines: List<String>): List<String> =
            lines.map { it.trim().take(64) }.filter { it.isNotEmpty() }.take(MAX_SLOT_LINES)
    }
}

data class SensorSnapshot(
    val greySwitchCount45m: Int = 0,
    val idleMinInStudy: Int = 0,
    val completedSlotsToday: Int = 0,
    val targetSlotsToday: Int = 6,
    val topMainlineTitle: String = "",
    val topMainlineNextStep: String = "",
    val topMainlineIdleDays: Double = 0.0,
    val batteryPct: Int = 100,
    val isCharging: Boolean = false,
)

data class DiagnosticNudge(
    val kind: String, // "SILENT" | "LOW_BATTERY" | "NUDGE"
    val observation: String = "",
    val goal: String = "",
    val stepLabel: String = "",
    val actionCode: String = "",
) {
    fun formatCompact(): String = when (kind) {
        "SILENT" -> ""
        "LOW_BATTERY" -> "【观察】$observation\n【台阶】$stepLabel"
        else -> "【观察】$observation\n【目标】$goal\n【台阶】$stepLabel"
    }
}

object ContextNudgeEngine {
    fun evaluate(snap: SensorSnapshot, mem: CoreMemoryBlock): DiagnosticNudge {
        if (!snap.isCharging && snap.batteryPct in 1..15) {
            return DiagnosticNudge(
                kind = "LOW_BATTERY",
                observation = "电量仅 ${snap.batteryPct}% 且未插电，不硬催正事",
                goal = mem.goal.firstOrNull().orEmpty().ifBlank { "先保住状态与收口" },
                stepLabel = "留 1 句停手书签，进 20m 离屏充电槽",
                actionCode = "CHARGE_REST",
            )
        }
        val mainTitle = snap.topMainlineTitle.ifBlank { "当前主线" }
        val stepHint = snap.topMainlineNextStep.ifBlank { "只打开目标页挑 1 个错" }.take(20)
        val goalLine = mem.goal.firstOrNull().orEmpty().ifBlank { "你设定的头号主线：$mainTitle" }

        val highChurn = snap.greySwitchCount45m >= 6
        val idleTooLong = snap.idleMinInStudy >= 15
        val staleMainline = snap.topMainlineIdleDays >= 2.0 && snap.completedSlotsToday < snap.targetSlotsToday

        if (!highChurn && !idleTooLong && !staleMainline) {
            return DiagnosticNudge(kind = "SILENT")
        }

        val obs = when {
            highChurn -> "过去 45 分切屏 ${snap.greySwitchCount45m} 次，今日已完成 ${snap.completedSlotsToday}/${snap.targetSlotsToday} 槽"
            idleTooLong -> "学习时段已空转 ${snap.idleMinInStudy} 分，今日 ${snap.completedSlotsToday}/${snap.targetSlotsToday} 槽"
            else -> "「$mainTitle」已停滞 ${"%.1f".format(snap.topMainlineIdleDays)} 天，今日 ${snap.completedSlotsToday}/${snap.targetSlotsToday} 槽"
        }
        return DiagnosticNudge(
            kind = "NUDGE",
            observation = obs,
            goal = goalLine,
            stepLabel = "先干 3m：$stepHint，或开语音理线 2m",
            actionCode = "MICRO_3M",
        )
    }
}
