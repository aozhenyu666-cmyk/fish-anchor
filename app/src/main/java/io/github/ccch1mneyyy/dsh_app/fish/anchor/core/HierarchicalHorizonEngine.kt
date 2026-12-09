package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.IsoFields
import java.time.temporal.TemporalAdjusters

/**
 * V16.0.0 「年 → 月 → 周 → 日」四层逐级收敛规划引擎 —— 纯 JVM（java.time）。
 *
 * 借鉴 GitHub WeekToDo / ActivityWatch 设计思想：
 * - 每一层只展示当前缩放尺度必需的信息与指标，屏蔽其余噪声（Progressive Convergence）；
 * - 支持真实公历跨年、跨月、ISO 周（YYYY-Www）与具体日期（YYYY-MM-DD）钻取；
 * - 历史完成槽位（from SQLite `countVerifiedSlotsByDay`）直接向上聚合出周、月、年热力与完成度。
 */
data class QuarterGoalItem(
    val id: String,
    val quarter: Int, // 1..4
    val title: String,
    val metricNote: String,
    val done: Boolean = false,
)

data class WeekPlanRecord(
    val weekKey: String, // e.g. "2026-W50"
    val focusOneThing: String = "",
    val reviewWin: String = "",
    val reviewBlocker: String = "",
    val dayNotes: Map<String, String> = emptyMap(), // ISO date -> plan text
)

data class DayJournalNote(
    val dayKey: String,
    val focusLine: String = "",
    val energyScore: Int = 3, // 1..5
    val summaryLine: String = "",
)

data class MonthBucketSummary(
    val monthKey: String, // YYYY-MM
    val monthNumber: Int,
    val verifiedSlots: Int,
    val activeDays: Int,
    val completionPct: Int,
)

data class YearViewModel(
    val year: Int,
    val yearVisionGoals: List<String>,
    val quarterGoals: List<QuarterGoalItem>,
    val months: List<MonthBucketSummary>,
    val totalVerifiedSlots: Int,
    val activeDays: Int,
    val activeTracksCount: Int,
)

data class MonthCalendarCell(
    val dayKey: String,
    val dayOfMonth: Int,
    val inCurrentMonth: Boolean,
    val weekKey: String,
    val verifiedSlots: Int,
    val targetSlots: Int,
    val hasPlanOrJournal: Boolean,
    val isToday: Boolean,
)

data class MonthWeekBand(
    val weekKey: String,
    val label: String,
    val verifiedSlots: Int,
    val activeDays: Int,
    val focusOneThing: String,
)

data class MonthViewModel(
    val monthKey: String,
    val year: Int,
    val month: Int,
    val monthTotalSlots: Int,
    val monthActiveDays: Int,
    val cells: List<MonthCalendarCell>,
    val weekBands: List<MonthWeekBand>,
)

data class WeekDayColumn(
    val dayKey: String,
    val dayOfWeekShort: String,
    val dayOfMonth: Int,
    val planNote: String,
    val verifiedSlots: Int,
    val targetSlots: Int,
    val isToday: Boolean,
)

data class WeekViewModel(
    val weekKey: String,
    val rangeLabel: String,
    val focusOneThing: String,
    val reviewWin: String,
    val reviewBlocker: String,
    val totalVerifiedSlots: Int,
    val weeklyTargetSlots: Int,
    val days: List<WeekDayColumn>,
)

object HierarchicalHorizonEngine {
    private val DATE_FMT = DateTimeFormatter.ISO_LOCAL_DATE

    fun parseDayOrToday(raw: String?, today: LocalDate = LocalDate.now()): LocalDate =
        runCatching { LocalDate.parse(raw.orEmpty().trim(), DATE_FMT) }.getOrDefault(today)

    fun parseMonthOrCurrent(raw: String?, today: LocalDate = LocalDate.now()): YearMonth =
        runCatching { YearMonth.parse(raw.orEmpty().trim()) }.getOrDefault(YearMonth.from(today))

    fun isoWeekKey(date: LocalDate): String {
        val weekYear = date.get(IsoFields.WEEK_BASED_YEAR)
        val week = date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)
        return "%04d-W%02d".format(weekYear, week)
    }

    fun weekStartMonday(weekKey: String, fallback: LocalDate = LocalDate.now()): LocalDate {
        val parts = weekKey.trim().split("-W")
        if (parts.size == 2) {
            val wy = parts[0].toIntOrNull()
            val w = parts[1].toIntOrNull()
            if (wy != null && w != null && w in 1..53) {
                return runCatching {
                    LocalDate.of(wy, 1, 4)
                        .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                        .plusWeeks((w - 1).toLong())
                }.getOrElse { fallback.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) }
            }
        }
        return fallback.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    }

    fun shiftWeekKey(weekKey: String, deltaWeeks: Long, fallback: LocalDate = LocalDate.now()): String {
        val start = weekStartMonday(weekKey, fallback)
        return isoWeekKey(start.plusWeeks(deltaWeeks))
    }

    fun shiftMonthKey(monthKey: String, deltaMonths: Long, today: LocalDate = LocalDate.now()): String {
        return parseMonthOrCurrent(monthKey, today).plusMonths(deltaMonths).toString()
    }

    fun buildYearViewModel(
        year: Int,
        yearVisionGoals: List<String>,
        quarterGoals: List<QuarterGoalItem>,
        dailySlotCounts: Map<String, Int>,
        dailyTargetSlots: Int,
        activeTracksCount: Int,
    ): YearViewModel {
        val targetPerMonth = (dailyTargetSlots.coerceAtLeast(1) * 26).coerceAtLeast(20)
        val months = (1..12).map { m ->
            val ym = YearMonth.of(year, m)
            val prefix = "$ym-"
            var sum = 0
            var active = 0
            for ((k, v) in dailySlotCounts) {
                if (k.startsWith(prefix) && v > 0) {
                    sum += v
                    active += 1
                }
            }
            MonthBucketSummary(
                monthKey = ym.toString(),
                monthNumber = m,
                verifiedSlots = sum,
                activeDays = active,
                completionPct = ((sum * 100) / targetPerMonth).coerceIn(0, 100),
            )
        }
        return YearViewModel(
            year = year,
            yearVisionGoals = yearVisionGoals,
            quarterGoals = quarterGoals,
            months = months,
            totalVerifiedSlots = months.sumOf { it.verifiedSlots },
            activeDays = months.sumOf { it.activeDays },
            activeTracksCount = activeTracksCount,
        )
    }

    fun buildMonthViewModel(
        monthKey: String,
        today: LocalDate,
        dailySlotCounts: Map<String, Int>,
        dailyTargetSlots: Int,
        weekPlans: Map<String, WeekPlanRecord>,
        dayJournals: Map<String, DayJournalNote>,
    ): MonthViewModel {
        val ym = parseMonthOrCurrent(monthKey, today)
        val firstDay = ym.atDay(1)
        val gridStart = firstDay.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val target = dailyTargetSlots.coerceAtLeast(1)
        val todayStr = today.format(DATE_FMT)

        val cells = (0 until 42).map { offset ->
            val d = gridStart.plusDays(offset.toLong())
            val key = d.format(DATE_FMT)
            val wk = isoWeekKey(d)
            val count = dailySlotCounts[key] ?: 0
            val wp = weekPlans[wk]
            val hasNote = !(wp?.dayNotes?.get(key).isNullOrBlank()) || dayJournals.containsKey(key)
            MonthCalendarCell(
                dayKey = key,
                dayOfMonth = d.dayOfMonth,
                inCurrentMonth = d.monthValue == ym.monthValue && d.year == ym.year,
                weekKey = wk,
                verifiedSlots = count,
                targetSlots = target,
                hasPlanOrJournal = hasNote,
                isToday = key == todayStr,
            )
        }

        val weekKeysInMonth = cells
            .filter { it.inCurrentMonth }
            .map { it.weekKey }
            .distinct()

        val bands = weekKeysInMonth.map { wk ->
            val mon = weekStartMonday(wk, today)
            var sum = 0
            var act = 0
            for (i in 0..6) {
                val c = dailySlotCounts[mon.plusDays(i.toLong()).format(DATE_FMT)] ?: 0
                sum += c
                if (c > 0) act += 1
            }
            val end = mon.plusDays(6)
            MonthWeekBand(
                weekKey = wk,
                label = "$wk (${mon.monthValue}/${mon.dayOfMonth}-${end.monthValue}/${end.dayOfMonth})",
                verifiedSlots = sum,
                activeDays = act,
                focusOneThing = weekPlans[wk]?.focusOneThing.orEmpty(),
            )
        }

        val monthPrefix = "$ym-"
        var mSum = 0
        var mAct = 0
        for ((k, v) in dailySlotCounts) {
            if (k.startsWith(monthPrefix) && v > 0) {
                mSum += v
                mAct += 1
            }
        }

        return MonthViewModel(
            monthKey = ym.toString(),
            year = ym.year,
            month = ym.monthValue,
            monthTotalSlots = mSum,
            monthActiveDays = mAct,
            cells = cells,
            weekBands = bands,
        )
    }

    fun buildWeekViewModel(
        weekKey: String,
        today: LocalDate,
        dailySlotCounts: Map<String, Int>,
        dailyTargetSlots: Int,
        record: WeekPlanRecord?,
    ): WeekViewModel {
        val mon = weekStartMonday(weekKey, today)
        val sun = mon.plusDays(6)
        val todayStr = today.format(DATE_FMT)
        val target = dailyTargetSlots.coerceAtLeast(1)
        val labels = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
        val cols = (0..6).map { i ->
            val d = mon.plusDays(i.toLong())
            val key = d.format(DATE_FMT)
            WeekDayColumn(
                dayKey = key,
                dayOfWeekShort = labels[i],
                dayOfMonth = d.dayOfMonth,
                planNote = record?.dayNotes?.get(key).orEmpty(),
                verifiedSlots = dailySlotCounts[key] ?: 0,
                targetSlots = target,
                isToday = key == todayStr,
            )
        }
        return WeekViewModel(
            weekKey = isoWeekKey(mon),
            rangeLabel = "${mon.monthValue}.${mon.dayOfMonth} — ${sun.monthValue}.${sun.dayOfMonth}",
            focusOneThing = record?.focusOneThing.orEmpty(),
            reviewWin = record?.reviewWin.orEmpty(),
            reviewBlocker = record?.reviewBlocker.orEmpty(),
            totalVerifiedSlots = cols.sumOf { it.verifiedSlots },
            weeklyTargetSlots = target * 6,
            days = cols,
        )
    }

    fun encodeQuarterGoals(list: List<QuarterGoalItem>): String {
        val raw = list.map {
            mapOf(
                "id" to it.id,
                "quarter" to it.quarter,
                "title" to it.title,
                "metricNote" to it.metricNote,
                "done" to it.done,
            )
        }
        return AnchorJson.encode(raw)
    }

    fun decodeQuarterGoals(json: String?): List<QuarterGoalItem> {
        if (json.isNullOrBlank()) return emptyList()
        val list = runCatching { AnchorJson.parse(json) as? List<*> }.getOrNull() ?: return emptyList()
        return list.mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            val title = (m["title"] as? String).orEmpty().trim()
            if (title.isEmpty()) return@mapNotNull null
            QuarterGoalItem(
                id = (m["id"] as? String).orEmpty().ifBlank { "q_${title.hashCode()}" },
                quarter = ((m["quarter"] as? Number)?.toInt() ?: 1).coerceIn(1, 4),
                title = title,
                metricNote = (m["metricNote"] as? String).orEmpty(),
                done = (m["done"] as? Boolean) ?: false,
            )
        }
    }

    fun encodeWeekPlans(map: Map<String, WeekPlanRecord>): String {
        val raw = map.mapValues { (_, r) ->
            mapOf(
                "weekKey" to r.weekKey,
                "focusOneThing" to r.focusOneThing,
                "reviewWin" to r.reviewWin,
                "reviewBlocker" to r.reviewBlocker,
                "dayNotes" to r.dayNotes,
            )
        }
        return AnchorJson.encode(raw)
    }

    fun decodeWeekPlans(json: String?): MutableMap<String, WeekPlanRecord> {
        val out = linkedMapOf<String, WeekPlanRecord>()
        if (json.isNullOrBlank()) return out
        val raw = runCatching { AnchorJson.parse(json) as? Map<*, *> }.getOrNull() ?: return out
        for ((k, v) in raw) {
            val wk = (k as? String).orEmpty().trim()
            val m = v as? Map<*, *> ?: continue
            if (wk.isEmpty()) continue
            val dn = linkedMapOf<String, String>()
            val rawNotes = m["dayNotes"] as? Map<*, *>
            if (rawNotes != null) {
                for ((dk, dv) in rawNotes) {
                    val dStr = (dk as? String).orEmpty()
                    val vStr = (dv as? String).orEmpty()
                    if (dStr.isNotEmpty() && vStr.isNotBlank()) dn[dStr] = vStr
                }
            }
            out[wk] = WeekPlanRecord(
                weekKey = wk,
                focusOneThing = (m["focusOneThing"] as? String).orEmpty(),
                reviewWin = (m["reviewWin"] as? String).orEmpty(),
                reviewBlocker = (m["reviewBlocker"] as? String).orEmpty(),
                dayNotes = dn,
            )
        }
        return out
    }

    fun encodeDayJournals(map: Map<String, DayJournalNote>): String {
        val raw = map.mapValues { (_, n) ->
            mapOf(
                "dayKey" to n.dayKey,
                "focusLine" to n.focusLine,
                "energyScore" to n.energyScore,
                "summaryLine" to n.summaryLine,
            )
        }
        return AnchorJson.encode(raw)
    }

    fun decodeDayJournals(json: String?): MutableMap<String, DayJournalNote> {
        val out = linkedMapOf<String, DayJournalNote>()
        if (json.isNullOrBlank()) return out
        val raw = runCatching { AnchorJson.parse(json) as? Map<*, *> }.getOrNull() ?: return out
        for ((k, v) in raw) {
            val dk = (k as? String).orEmpty().trim()
            val m = v as? Map<*, *> ?: continue
            if (dk.isEmpty()) continue
            out[dk] = DayJournalNote(
                dayKey = dk,
                focusLine = (m["focusLine"] as? String).orEmpty(),
                energyScore = ((m["energyScore"] as? Number)?.toInt() ?: 3).coerceIn(1, 5),
                summaryLine = (m["summaryLine"] as? String).orEmpty(),
            )
        }
        return out
    }
}
