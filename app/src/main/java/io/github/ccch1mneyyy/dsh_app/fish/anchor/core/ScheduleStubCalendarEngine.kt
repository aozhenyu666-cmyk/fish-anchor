package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Pure JVM-testable Cungen-inspired Schedule & Daily Stub Calendar Engine:
 * - Produces a 42-cell Monday-first calendar grid with per-day intensity levels (0..4).
 * - Produces 4 vertical Fan Stub cards (`今日实干存根` / `本周硬验存根` / `放风金库存根` / `72h死线存根`)
 *   plus precision-ruler progress percentage for the crimson needle.
 * - Produces chronological perforated daily stubs (`已验` / `实干` / `待办` / `手账` / `用时`)
 *   so every single day's real work is crystal clear.
 * - Produces clean Month Summary + Upcoming Agenda ("接下来要办 · 周期与死线")
 *   without redundantly dumping every historical day below the calendar.
 */
object ScheduleStubCalendarEngine {

    data class CalendarDayCell(
        val dayKey: String,
        val dayNum: Int,
        val inMonth: Boolean,
        val isToday: Boolean,
        val coreMin: Int,
        val verifiedSlots: Int,
        val greyEntMin: Int,
        val intensityLevel: Int,
        val badgeText: String,
    ) {
        fun toMap(): Map<String, Any?> = linkedMapOf(
            "dayKey" to dayKey,
            "dayNum" to dayNum,
            "inMonth" to inMonth,
            "isToday" to isToday,
            "coreMin" to coreMin,
            "verifiedSlots" to verifiedSlots,
            "greyEntMin" to greyEntMin,
            "intensityLevel" to intensityLevel,
            "badgeText" to badgeText,
        )
    }

    data class MonthSummary(
        val year: Int,
        val month: Int,
        val label: String,
        val activeDays: Int,
        val totalCoreMin: Int,
        val totalVerifiedSlots: Int,
        val totalGreyEntMin: Int,
        val breakBankMin: Int,
    ) {
        fun toMap(): Map<String, Any?> = linkedMapOf(
            "year" to year,
            "month" to month,
            "label" to label,
            "activeDays" to activeDays,
            "totalCoreMin" to totalCoreMin,
            "totalVerifiedSlots" to totalVerifiedSlots,
            "totalGreyEntMin" to totalGreyEntMin,
            "breakBankMin" to breakBankMin,
        )
    }

    data class UpcomingAgendaItem(
        val id: String,
        val kind: String,
        val title: String,
        val dueLabel: String,
        val firstStep: String,
        val durationMin: Int,
        val stamp: String,
    ) {
        fun toMap(): Map<String, Any?> = linkedMapOf(
            "id" to id,
            "kind" to kind,
            "title" to title,
            "dueLabel" to dueLabel,
            "firstStep" to firstStep,
            "durationMin" to durationMin,
            "stamp" to stamp,
        )
    }

    data class DayStubItem(
        val id: String,
        val serialNo: String,
        val timeLabel: String,
        val stamp: String,
        val title: String,
        val detail: String,
        val minutes: Int,
        val accentTone: String,
        val sortKeyMs: Long,
    ) {
        fun toMap(): Map<String, Any?> = linkedMapOf(
            "id" to id,
            "serialNo" to serialNo,
            "timeLabel" to timeLabel,
            "stamp" to stamp,
            "title" to title,
            "detail" to detail,
            "minutes" to minutes,
            "accentTone" to accentTone,
        )
    }

    data class FanStubCard(
        val serial: String,
        val kicker: String,
        val value: String,
        val unit: String,
        val sub: String,
        val stamp: String,
        val tone: String,
    ) {
        fun toMap(): Map<String, Any?> = linkedMapOf(
            "serial" to serial,
            "kicker" to kicker,
            "value" to value,
            "unit" to unit,
            "sub" to sub,
            "stamp" to stamp,
            "tone" to tone,
        )
    }

    data class CalendarMonthPayload(
        val year: Int,
        val month: Int,
        val todayKey: String,
        val selectedDayKey: String,
        val cells: List<CalendarDayCell>,
        val monthSummary: MonthSummary,
        val upcomingAgenda: List<UpcomingAgendaItem>,
        val selectedDayStubs: List<DayStubItem>,
        val fanCards: List<FanStubCard>,
        val todayProgressPct: Int,
        val selectedDayCoreMin: Int,
        val selectedDayVerifiedSlots: Int,
        val selectedDayGreyEntMin: Int,
    ) {
        fun toMap(): Map<String, Any?> = linkedMapOf(
            "year" to year,
            "month" to month,
            "todayKey" to todayKey,
            "selectedDayKey" to selectedDayKey,
            "cells" to cells.map { it.toMap() },
            "monthSummary" to monthSummary.toMap(),
            "upcomingAgenda" to upcomingAgenda.map { it.toMap() },
            "selectedDayStubs" to selectedDayStubs.map { it.toMap() },
            "fanCards" to fanCards.map { it.toMap() },
            "todayProgressPct" to todayProgressPct,
            "selectedDayCoreMin" to selectedDayCoreMin,
            "selectedDayVerifiedSlots" to selectedDayVerifiedSlots,
            "selectedDayGreyEntMin" to selectedDayGreyEntMin,
        )
    }

    fun buildMonthPayload(
        year: Int,
        month: Int,
        todayKey: String,
        selectedDayKey: String,
        dailySummaries: List<DailyUsageSummary>,
        verifiedSlotsByDay: Map<String, Int>,
        selectedDaySlices: List<PlanSliceRow>,
        selectedDayVerifications: List<VerificationUnitRow>,
        selectedDayLedger: List<LifeLedgerEntry>,
        selectedDayApps: List<AppDailyUsage>,
        openRealTasks: List<RealWorldTaskRow>,
        recurringTasks: List<CustomRecurringTask>,
        breakBankMin: Int,
        weekDoneSlots: Int,
        targetSlotsPerDay: Int = 8,
    ): CalendarMonthPayload {
        val safeMonth = month.coerceIn(1, 12)
        val safeYear = year.coerceIn(2020, 2099)
        val tz = TimeZone.getTimeZone("Asia/Shanghai")
        val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }
        val hhmmFmt = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = tz }

        val summaryByDay = dailySummaries.associateBy { it.day }
        val monthPrefix = String.format(Locale.US, "%04d-%02d-", safeYear, safeMonth)

        val cal = Calendar.getInstance(tz).apply {
            clear()
            set(safeYear, safeMonth - 1, 1, 12, 0, 0)
        }
        // Monday-first offset: Calendar.MONDAY(2) -> 0 ... Calendar.SUNDAY(1) -> 6
        val firstDow = cal.get(Calendar.DAY_OF_WEEK)
        val mondayOffset = if (firstDow == Calendar.SUNDAY) 6 else (firstDow - Calendar.MONDAY)
        cal.add(Calendar.DAY_OF_MONTH, -mondayOffset)

        val cells = ArrayList<CalendarDayCell>(42)
        var activeDays = 0
        var totalCoreMin = 0
        var totalVerifiedSlots = 0
        var totalGreyEntMin = 0

        for (i in 0 until 42) {
            val dKey = dayFmt.format(cal.time)
            val dNum = cal.get(Calendar.DAY_OF_MONTH)
            val inMonth = dKey.startsWith(monthPrefix)
            val sum = summaryByDay[dKey]
            val coreMin = sum?.coreInvestedMin ?: 0
            val greyEntMin = (sum?.effectiveGreyZoneMin ?: 0) + (sum?.entertainmentMin ?: 0)
            val vSlots = verifiedSlotsByDay[dKey] ?: 0
            val intensity = computeIntensity(coreMin, vSlots, greyEntMin)
            val badge = when {
                vSlots > 0 -> "${vSlots}验"
                coreMin > 0 -> "${coreMin}m"
                greyEntMin >= 30 -> "偏${greyEntMin}m"
                else -> ""
            }
            if (inMonth) {
                if (coreMin > 0 || vSlots > 0) activeDays++
                totalCoreMin += coreMin
                totalVerifiedSlots += vSlots
                totalGreyEntMin += greyEntMin
            }
            cells.add(
                CalendarDayCell(
                    dayKey = dKey,
                    dayNum = dNum,
                    inMonth = inMonth,
                    isToday = dKey == todayKey,
                    coreMin = coreMin,
                    verifiedSlots = vSlots,
                    greyEntMin = greyEntMin,
                    intensityLevel = intensity,
                    badgeText = badge,
                ),
            )
            cal.add(Calendar.DAY_OF_MONTH, 1)
        }

        val monthSummary = MonthSummary(
            year = safeYear,
            month = safeMonth,
            label = "${safeMonth}月",
            activeDays = activeDays,
            totalCoreMin = totalCoreMin,
            totalVerifiedSlots = totalVerifiedSlots,
            totalGreyEntMin = totalGreyEntMin,
            breakBankMin = breakBankMin,
        )

        val upcomingAgenda = ArrayList<UpcomingAgendaItem>(6)
        openRealTasks.filter { it.status == "open" }.sortedBy { it.dueWallMs }.take(4).forEach { rt ->
            upcomingAgenda.add(
                UpcomingAgendaItem(
                    id = rt.id,
                    kind = "deadline",
                    title = rt.title,
                    dueLabel = rt.dueLabel.ifBlank { "72h内" },
                    firstStep = rt.firstStep.ifBlank { "先推进最小第一步" },
                    durationMin = 15,
                    stamp = "急办",
                ),
            )
        }
        recurringTasks.filter { it.enabled && it.lastCompletedDay != todayKey }.take(6 - upcomingAgenda.size).forEach { ct ->
            upcomingAgenda.add(
                UpcomingAgendaItem(
                    id = ct.id,
                    kind = "recurring",
                    title = ct.title,
                    dueLabel = "每日例行",
                    firstStep = ct.firstStep.ifBlank { "完成 ${ct.targetMin}m 打卡" },
                    durationMin = ct.targetMin.coerceIn(5, 60),
                    stamp = "周期",
                ),
            )
        }

        val rawStubs = ArrayList<DayStubItem>()
        selectedDayVerifications.filter { it.day == selectedDayKey }.forEach { v ->
            val timeStr = if (v.createdAt > 0L) hhmmFmt.format(Date(v.createdAt)) else v.period.uppercase(Locale.US)
            rawStubs.add(
                DayStubItem(
                    id = "ver_${v.id}",
                    serialNo = "",
                    timeLabel = timeStr,
                    stamp = "已验",
                    title = v.noteText.trim().ifBlank { "硬验收达标存根" }.take(42),
                    detail = "核定 ${v.unitMinutes}m 产出 · 入库 +${v.bankAwardMin}m 放风",
                    minutes = v.unitMinutes,
                    accentTone = "sage",
                    sortKeyMs = v.createdAt.takeIf { it > 0L } ?: 1_000L,
                ),
            )
        }
        selectedDaySlices.filter { it.day == selectedDayKey }.forEachIndexed { idx, sl ->
            val isDone = sl.status == "done"
            val timeStr = if (sl.createdAt > 0L) hhmmFmt.format(Date(sl.createdAt)) else String.format(Locale.US, "槽%d", idx + 1)
            rawStubs.add(
                DayStubItem(
                    id = "sl_${sl.id}",
                    serialNo = "",
                    timeLabel = timeStr,
                    stamp = if (isDone) "实干" else "待办",
                    title = sl.title.take(44),
                    detail = if (isDone) "计划切片已完成 (${sl.durationMin}m)" else "当前排程待启动 (${sl.durationMin}m)",
                    minutes = sl.durationMin,
                    accentTone = if (isDone) "sage" else "terracotta",
                    sortKeyMs = sl.createdAt.takeIf { it > 0L } ?: (2_000L + idx),
                ),
            )
        }
        selectedDayLedger.filter { it.day == selectedDayKey }.take(8).forEach { le ->
            val detailParts = listOfNotNull(
                le.doneSlot.takeIf { it.isNotBlank() }?.let { "完成：$it" },
                le.nextSlot.takeIf { it.isNotBlank() }?.let { "接力：$it" },
            )
            rawStubs.add(
                DayStubItem(
                    id = "led_${le.id}",
                    serialNo = "",
                    timeLabel = "手账",
                    stamp = "手账",
                    title = le.title.take(42),
                    detail = detailParts.joinToString(" · ").ifBlank { le.thoughtSlot.take(54) },
                    minutes = 0,
                    accentTone = "amber",
                    sortKeyMs = 50_000L,
                ),
            )
        }
        val activeApps = selectedDayApps.filter { it.foregroundMin > 0 }.sortedByDescending { it.foregroundMin }.take(5)
        if (activeApps.isNotEmpty()) {
            val totalAppMin = activeApps.sumOf { it.foregroundMin }
            val topDesc = activeApps.joinToString(" · ") { "${it.appLabel} ${it.foregroundMin}m" }
            val hasEnt = activeApps.any { it.bucket == UsageBucket.L4_ENTERTAINMENT || it.bucket == UsageBucket.L35_GREY_ZONE }
            rawStubs.add(
                DayStubItem(
                    id = "app_sum_$selectedDayKey",
                    serialNo = "",
                    timeLabel = "全天",
                    stamp = "用时",
                    title = "屏幕轨迹 · 前 ${activeApps.size} 高频应用",
                    detail = topDesc,
                    minutes = totalAppMin,
                    accentTone = if (hasEnt) "amber" else "ink",
                    sortKeyMs = Long.MAX_VALUE - 1L,
                ),
            )
        }

        val sortedStubs = rawStubs.sortedBy { it.sortKeyMs }.mapIndexed { idx, item ->
            item.copy(serialNo = String.format(Locale.US, "STUB-%02d", idx + 1))
        }

        val todaySum = summaryByDay[todayKey]
        val todayCoreMin = todaySum?.coreInvestedMin ?: 0
        val todayVerified = verifiedSlotsByDay[todayKey] ?: 0
        val selSum = summaryByDay[selectedDayKey]
        val selCoreMin = selSum?.coreInvestedMin ?: 0
        val selVerified = verifiedSlotsByDay[selectedDayKey] ?: 0
        val selGreyEntMin = (selSum?.effectiveGreyZoneMin ?: 0) + (selSum?.entertainmentMin ?: 0)

        val slotPct = ((todayVerified * 100) / targetSlotsPerDay.coerceAtLeast(1)).coerceIn(0, 100)
        val corePct = ((todayCoreMin * 100) / 120).coerceIn(0, 100)
        val todayProgressPct = maxOf(slotPct, ((slotPct + corePct) / 2)).coerceIn(0, 100)

        val fanCards = listOf(
            FanStubCard(
                serial = "NO.01",
                kicker = "今日实干存根",
                value = "$todayCoreMin",
                unit = "m",
                sub = "已核验 $todayVerified/$targetSlotsPerDay 槽",
                stamp = if (todayVerified > 0) "已落盘" else "待开票",
                tone = "terracotta",
            ),
            FanStubCard(
                serial = "NO.02",
                kicker = "本周硬验存根",
                value = "$weekDoneSlots",
                unit = "槽",
                sub = "本月累计 $totalVerifiedSlots 槽 · ${activeDays}天",
                stamp = if (weekDoneSlots >= 10) "稳定" else "蓄力",
                tone = "sage",
            ),
            FanStubCard(
                serial = "NO.03",
                kicker = "放风金库存根",
                value = "$breakBankMin",
                unit = "m",
                sub = "满 5m 可无罪支取放风",
                stamp = if (breakBankMin >= 5) "可兑" else "待攒",
                tone = "amber",
            ),
            FanStubCard(
                serial = "NO.04",
                kicker = "72h死线存根",
                value = "${openRealTasks.count { it.status == "open" }}",
                unit = "件",
                sub = openRealTasks.firstOrNull { it.status == "open" }?.title?.take(14) ?: "暂无紧迫死线",
                stamp = if (openRealTasks.any { it.status == "open" }) "急办" else "清零",
                tone = "ink",
            ),
        )

        return CalendarMonthPayload(
            year = safeYear,
            month = safeMonth,
            todayKey = todayKey,
            selectedDayKey = selectedDayKey,
            cells = cells,
            monthSummary = monthSummary,
            upcomingAgenda = upcomingAgenda,
            selectedDayStubs = sortedStubs,
            fanCards = fanCards,
            todayProgressPct = todayProgressPct,
            selectedDayCoreMin = selCoreMin,
            selectedDayVerifiedSlots = selVerified,
            selectedDayGreyEntMin = selGreyEntMin,
        )
    }

    private fun computeIntensity(coreMin: Int, verifiedSlots: Int, greyEntMin: Int): Int {
        val score = verifiedSlots * 2 + (coreMin / 30)
        return when {
            score >= 6 -> 4
            score >= 4 -> 3
            score >= 2 -> 2
            score >= 1 || coreMin > 0 -> 1
            greyEntMin >= 30 -> 1
            else -> 0
        }
    }
}
