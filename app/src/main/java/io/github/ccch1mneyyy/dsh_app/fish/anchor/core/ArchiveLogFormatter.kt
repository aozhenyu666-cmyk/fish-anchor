package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * V15 Archive & Audit Log Clean-Up Engine:
 * - Translates raw developer English log identifiers (`cognitive_popup`, `focus_lock`, `gemini_harvest`,
 *   `ESCAPED`, `PENALIZED`, `COMPLETED`) into clear Chinese business categories (`学习切片` / `Gemini调度` / `违约审计`).
 * - Folds records by logical day with per-day net summary headers for the secondary history page.
 * - Filters system penalty/enforcement notes out of the user's personal `杂乱碎碎念仓` so thought fragments
 *   remain 100% pure user thoughts.
 */
data class LocalizedAuditRecord(
    val id: Long,
    val day: String,
    val timeHhmm: String,
    val categoryCode: String, // "slice" | "gemini" | "audit"
    val categoryLabel: String,
    val badgeLabel: String,
    val badgeTone: String, // "sage" | "sapphire" | "amber" | "vermilion"
    val title: String,
    val detail: String,
    val bankDeltaMin: Int,
)

data class DailyFoldedAuditGroup(
    val day: String,
    val sliceCount: Int,
    val geminiCount: Int,
    val auditCount: Int,
    val netBankDeltaMin: Int,
    val summaryHeader: String,
    val items: List<LocalizedAuditRecord>,
)

object ArchiveLogFormatter {

    val SYSTEM_POLLUTION_PREFIXES: List<String> = listOf(
        "⚠️",
        "防误锁熔断",
        "Live 合法请假",
        "主动弹窗急事延后",
        "手动关断 Gemini Live",
        "违规切入",
        "挑战码污染",
    )

    fun isPureUserFragment(title: String, kind: String = "fragment"): Boolean {
        if (!kind.equals("fragment", ignoreCase = true)) return false
        val clean = title.trim()
        if (clean.isEmpty()) return false
        return SYSTEM_POLLUTION_PREFIXES.none { clean.startsWith(it) || clean.contains("触发 180s 冷静锁") }
    }

    fun localizeDispatchRow(row: DispatchLogRow): LocalizedAuditRecord {
        val ch = row.channel.trim().lowercase()
        val hhmm = SimpleDateFormat("HH:mm", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("Asia/Shanghai")
        }.format(Date(row.createdAt))

        val (catCode, catLabel) = when {
            ch.contains("gemini") || ch.contains("harvest") || ch.contains("router") || ch.contains("import") ->
                "gemini" to "Gemini调度"
            ch.contains("focus") || ch.contains("micro") || ch.contains("verify") || ch.contains("slice") || ch.contains("brick") ->
                "slice" to "学习切片"
            row.outcome == DispatchOutcome.PENALIZED || row.outcome == DispatchOutcome.ESCAPED || ch.contains("gate") || ch.contains("lock") || ch.contains("a11y") ->
                "audit" to "违约审计"
            else ->
                "audit" to "认知抽查"
        }

        val channelZh = when {
            ch == "focus_lock" -> "专注切片"
            ch == "micro_block" -> "15m微块"
            ch == "gemini_harvest" -> "Gemini收割"
            ch == "gemini_smart_import" -> "智能导入"
            ch == "gemini_router" -> "定向触发"
            ch == "cognitive_popup" -> "思维抽查"
            ch == "verify_15m" || ch == "one_box_verify_10m" || ch == "verification" -> "硬验收核销"
            ch == "live_gate" -> "Live守门"
            ch == "a11y_heal" -> "无障碍自愈"
            ch == "break_refreeze" -> "放风复冻"
            else -> catLabel
        }

        val (badge, tone) = when (row.outcome) {
            DispatchOutcome.COMPLETED -> when (catCode) {
                "gemini" -> "已生效" to "sapphire"
                else -> "已完工" to "sage"
            }
            DispatchOutcome.SNOOZED -> "已顺延" to "amber"
            DispatchOutcome.ESCAPED -> "未交账追弹" to "amber"
            DispatchOutcome.PENALIZED -> "违约扣款" to "vermilion"
            DispatchOutcome.DISPATCHED -> "已派单" to "sapphire"
            DispatchOutcome.LOCKED_IN -> "已锁定" to "sapphire"
            DispatchOutcome.OVERRIDDEN -> "已改写" to "amber"
        }

        val cleanTarget = row.target.trim().ifBlank { channelZh }
        val displayTitle = if (cleanTarget.startsWith(channelZh)) cleanTarget else "$channelZh · $cleanTarget"

        return LocalizedAuditRecord(
            id = row.id,
            day = row.day,
            timeHhmm = hhmm,
            categoryCode = catCode,
            categoryLabel = catLabel,
            badgeLabel = badge,
            badgeTone = tone,
            title = displayTitle.take(48),
            detail = row.verdictText.trim().ifBlank { badge }.take(140),
            bankDeltaMin = row.bankDeltaMin,
        )
    }

    fun groupAndFoldByDay(
        rows: List<DispatchLogRow>,
        categoryFilter: String = "all",
    ): List<DailyFoldedAuditGroup> {
        val localized = rows.map { localizeDispatchRow(it) }
            .filter { categoryFilter == "all" || categoryFilter.isBlank() || it.categoryCode == categoryFilter }
        val byDay = localized.groupBy { it.day }
        return byDay.entries
            .sortedByDescending { it.key }
            .map { (day, list) ->
                val sliceCnt = list.count { it.categoryCode == "slice" }
                val gemCnt = list.count { it.categoryCode == "gemini" }
                val auditCnt = list.count { it.categoryCode == "audit" }
                val netBank = list.sumOf { it.bankDeltaMin }
                val bankStr = if (netBank >= 0) "+${netBank}m" else "${netBank}m"
                DailyFoldedAuditGroup(
                    day = day,
                    sliceCount = sliceCnt,
                    geminiCount = gemCnt,
                    auditCount = auditCnt,
                    netBankDeltaMin = netBank,
                    summaryHeader = "切片 ${sliceCnt} · Gemini ${gemCnt} · 审计 ${auditCnt} · 净变动 $bankStr",
                    items = list,
                )
            }
    }
}
