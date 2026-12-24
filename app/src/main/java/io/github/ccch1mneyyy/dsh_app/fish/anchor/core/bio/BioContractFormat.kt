package io.github.ccch1mneyyy.dsh_app.fish.anchor.core.bio

import java.util.Calendar
import java.util.Locale

/**
 * Pure JVM formatter & invariant rules for the 4 v28.2 Bio-Mimetic contract artifacts:
 * 1. `ACTIVE_BOARD.md` (single auto-overwritten file, HARD CAP <= 25 lines)
 * 2. `PARKING_LOT.md` (F8 impulsive ideas, 1-line silent capture, unboxes after 21:30)
 * 3. `dialogue_stack.jsonl` (every turn logged; `progress = 0` whenever `receiptPtr` is blank!)
 * 4. `cognitive_core.sqlite` (9 tables, managed by CognitiveCoreDb)
 */
data class ActiveBoardCase(
    val title: String,
    val ageDays: Double,
    val hasReceipt: Boolean,
    val nextAction: String,
)

data class DialogueStackRecord(
    val ts: Long,
    val userText: String,
    val sensorySnapshot: String,
    val pragmaticTag: String,
    val tomSnapshot: String,
    val innerOs: String,
    val bubbles: List<String>,
    val receiptPtr: String,
    val progress: Int, // HARD RULE: 0 unless external collision receipt exists!
    val xrayJson: String = "{}",
)

object BioContractFormat {
    const val ACTIVE_BOARD_MAX_LINES = 25
    const val UNBOX_HOUR = 21
    const val UNBOX_MINUTE = 30

    /** Render the single auto-overwritten ACTIVE_BOARD.md, guaranteed <= 25 lines. */
    fun renderActiveBoard(
        anchor: String,
        blackboxFacts: List<String>,
        cases: List<ActiveBoardCase>,
        pendingReceipts: List<String>,
        updatedDate: String,
    ): String {
        val ranked = cases
            .map { it to BrainstemClockEngine.unresolvedWeight(it.ageDays, it.hasReceipt) }
            .filter { it.second > 0.0 }
            .sortedByDescending { it.second }

        val lines = mutableListOf<String>()
        lines.add("# 当前活战局 · $updatedDate")
        lines.add("## 唯一破局锚点")
        lines.add("- ${anchor.trim().ifBlank { "先补齐 1 个外部真实回执再动下一步" }.take(96)}")
        lines.add("## 已查黑盒底牌")
        if (blackboxFacts.isEmpty()) {
            lines.add("- 暂无新查底牌")
        } else {
            blackboxFacts.take(4).forEach { lines.add("- ${it.trim().take(80)}") }
        }
        lines.add("## 高压悬案（按未竟重量排序）")
        if (ranked.isEmpty()) {
            lines.add("- 当前无未竟悬案")
        } else {
            ranked.take(6).forEach { (c, w) ->
                val tag = String.format(Locale.US, "w=%.2f", w)
                lines.add("- [$tag] ${c.title.take(36)} → ${c.nextAction.ifBlank { "等外部回执" }.take(40)}")
            }
        }
        lines.add("## 待外部碰撞回执")
        if (pendingReceipts.isEmpty()) {
            lines.add("- 无待核销回执")
        } else {
            pendingReceipts.take(5).forEach { lines.add("- [ ] ${it.trim().take(72)}") }
        }
        return lines.take(ACTIVE_BOARD_MAX_LINES).joinToString("\n")
    }

    /** Hard check: count lines strictly <= 25. */
    fun enforceActiveBoardLineCap(markdown: String): String =
        markdown.lines().take(ACTIVE_BOARD_MAX_LINES).joinToString("\n")

    /** Parking lot unboxing window opens strictly at or after 21:30. */
    fun isUnboxWindowOpen(nowMs: Long): Boolean {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val mins = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return mins >= UNBOX_HOUR * 60 + UNBOX_MINUTE
    }

    fun formatParkingLine(idea: String, dateTime: String): String =
        "- [$dateTime] ${idea.replace('\n', ' ').trim().take(120)}"

    /** Rejects fake local progress: without an external collision receipt, progress is ALWAYS 0. */
    fun enforceReceiptProgress(receiptPtr: String): Int =
        if (receiptPtr.trim().isNotEmpty()) 1 else 0

    fun encodeDialogueStackJsonLine(rec: DialogueStackRecord): String {
        val safeProgress = enforceReceiptProgress(rec.receiptPtr)
        fun esc(s: String): String = buildString {
            append('"')
            s.forEach { ch ->
                when (ch) {
                    '\\' -> append("\\\\")
                    '"' -> append("\\\"")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> if (ch.code < 0x20) append("\\u%04x".format(ch.code)) else append(ch)
                }
            }
            append('"')
        }
        val bubblesJson = rec.bubbles.joinToString(",", "[", "]") { esc(it) }
        return """{"ts":${rec.ts},"userText":${esc(rec.userText)},"sensorySnapshot":${esc(rec.sensorySnapshot)},"pragmaticTag":${esc(rec.pragmaticTag)},"tomSnapshot":${esc(rec.tomSnapshot)},"innerOs":${esc(rec.innerOs)},"bubbles":$bubblesJson,"receiptPtr":${esc(rec.receiptPtr)},"progress":$safeProgress,"xray":${rec.xrayJson.ifBlank { "{}" }}}"""
    }
}
