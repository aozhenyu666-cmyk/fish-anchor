package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import java.util.Calendar
import java.util.TimeZone

data class RealWorldTaskRow(
    val id: String,
    val title: String,
    val firstStep: String,
    val dueWallMs: Long,
    val dueLabel: String,
    val status: String, // "open" | "done" | "dropped"
    val deferCount: Int,
    val category: String,
    val createdAt: Long,
    val updatedAt: Long,
)

data class ParsedRealTask(
    val title: String,
    val firstStep: String,
    val dueWallMs: Long,
    val dueLabel: String,
    val category: String,
)

/**
 * Pure JVM-testable anti-neglect engine for messy real-world errands, medical/family tasks,
 * and deadlines:
 * - Zero blank-page friction: 1 sentence parses due time + auto-splits a 2-minute physical starter.
 * - Priority queue surfaces the single most urgent open task (by dueWallMs ASC, deferCount DESC).
 * - Flags 3-strike zombie tasks (`deferCount >= 2`) for forced micro-start or strategic drop.
 */
object RealWorldTaskEngine {
    private val TZ_SHANGHAI: TimeZone = TimeZone.getTimeZone("Asia/Shanghai")
    private val MONTH_DAY_RE = Regex("(\\d{1,2})\\s*月\\s*(\\d{1,2})\\s*[日号]?")
    private val TIME_RE = Regex("(\\d{1,2})\\s*[:：点]\\s*(\\d{1,2})?")
    private val WEEKDAY_RE = Regex("(?:周|星期)([一二三四五六日天])")

    fun parseNaturalInput(
        rawInput: String,
        nowWallMs: Long = System.currentTimeMillis(),
    ): ParsedRealTask {
        val raw = rawInput.trim().replace('\n', ' ')
        val title = raw.ifBlank { "未命名现实待办" }.take(60)
        val cal = Calendar.getInstance(TZ_SHANGHAI).apply { timeInMillis = nowWallMs }

        var matchedDate = false
        var dayLabelPrefix = ""

        val mdMatch = MONTH_DAY_RE.find(raw)
        if (mdMatch != null) {
            val mon = mdMatch.groupValues[1].toIntOrNull()?.coerceIn(1, 12)
            val dom = mdMatch.groupValues[2].toIntOrNull()?.coerceIn(1, 31)
            if (mon != null && dom != null) {
                cal.set(Calendar.MONTH, mon - 1)
                cal.set(Calendar.DAY_OF_MONTH, dom)
                if (cal.timeInMillis < nowWallMs - 12 * 3600_000L) {
                    cal.add(Calendar.YEAR, 1)
                }
                dayLabelPrefix = "${mon}月${dom}日"
                matchedDate = true
            }
        } else if (raw.contains("后天")) {
            cal.add(Calendar.DAY_OF_MONTH, 2)
            dayLabelPrefix = "后天"
            matchedDate = true
        } else if (raw.contains("明天") || raw.contains("明早") || raw.contains("明晚")) {
            cal.add(Calendar.DAY_OF_MONTH, 1)
            dayLabelPrefix = "明天"
            matchedDate = true
        } else if (raw.contains("今天") || raw.contains("今晚")) {
            dayLabelPrefix = "今天"
            matchedDate = true
        } else {
            val wdMatch = WEEKDAY_RE.find(raw)
            if (wdMatch != null) {
                val targetDow = when (wdMatch.groupValues[1]) {
                    "一" -> Calendar.MONDAY
                    "二" -> Calendar.TUESDAY
                    "三" -> Calendar.WEDNESDAY
                    "四" -> Calendar.THURSDAY
                    "五" -> Calendar.FRIDAY
                    "六" -> Calendar.SATURDAY
                    else -> Calendar.SUNDAY
                }
                val curDow = cal.get(Calendar.DAY_OF_WEEK)
                var delta = targetDow - curDow
                if (delta < 0) delta += 7
                if (delta == 0 && cal.get(Calendar.HOUR_OF_DAY) >= 20) delta = 7
                cal.add(Calendar.DAY_OF_MONTH, delta)
                dayLabelPrefix = "周${wdMatch.groupValues[1]}"
                matchedDate = true
            }
        }

        val timeMatch = TIME_RE.find(raw)
        val hasPmHint = raw.contains("下午") || raw.contains("晚上") || raw.contains("今晚") || raw.contains("明晚")
        val hasAmHint = raw.contains("早上") || raw.contains("明早") || raw.contains("上午")
        val dueLabel: String
        val dueWallMs: Long

        if (timeMatch != null) {
            var hr = (timeMatch.groupValues[1].toIntOrNull() ?: 18).coerceIn(0, 23)
            val min = (timeMatch.groupValues[2].toIntOrNull() ?: 0).coerceIn(0, 59)
            if (hasPmHint && hr in 1..11) hr += 12
            if (!hasAmHint && !hasPmHint && hr in 1..6 && matchedDate) {
                // Ambiguous 1..6 without morning tag after midday is safer kept as-is unless evening
            }
            cal.set(Calendar.HOUR_OF_DAY, hr)
            cal.set(Calendar.MINUTE, min)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            if (!matchedDate && cal.timeInMillis <= nowWallMs) {
                cal.add(Calendar.DAY_OF_MONTH, 1)
                dayLabelPrefix = "明天"
            } else if (!matchedDate) {
                dayLabelPrefix = "今天"
            }
            val hhmm = "%02d:%02d".format(hr, min)
            dueLabel = "$dayLabelPrefix $hhmm".trim()
            dueWallMs = cal.timeInMillis
        } else if (matchedDate) {
            val defaultHr = when {
                raw.contains("明早") || raw.contains("早") || raw.contains("上午") -> 9
                raw.contains("下午") -> 15
                raw.contains("今晚") || raw.contains("晚上") || raw.contains("明晚") -> 20
                else -> 18
            }
            cal.set(Calendar.HOUR_OF_DAY, defaultHr)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            if (cal.timeInMillis <= nowWallMs + 30 * 60_000L && dayLabelPrefix == "今天") {
                cal.timeInMillis = nowWallMs + 2 * 3600_000L
            }
            dueLabel = "$dayLabelPrefix %02d:00".format(cal.get(Calendar.HOUR_OF_DAY))
            dueWallMs = cal.timeInMillis
        } else {
            dueWallMs = nowWallMs + 24 * 3600_000L
            dueLabel = "24h内确认"
        }

        val category = inferCategory(title)
        val firstStep = defaultFirstStep(title)
        return ParsedRealTask(
            title = title,
            firstStep = firstStep,
            dueWallMs = dueWallMs,
            dueLabel = dueLabel,
            category = category,
        )
    }

    fun inferCategory(title: String): String = when {
        title.containsAny("医院", "复诊", "体检", "配药", "吃药", "就医", "挂号", "牙科") -> "medical"
        title.containsAny("面试", "简历", "投递", "网申", "笔试", "报名", "准考证", "职位") -> "career"
        title.containsAny("社保", "缴费", "水电", "房租", "银行", "快递", "报修", "买菜", "做饭", "采购") -> "errand"
        else -> "life"
    }

    fun defaultFirstStep(title: String): String = when {
        title.containsAny("医院", "复诊", "体检", "就医", "挂号", "配药") ->
            "先把医保卡、身份证、病历袋装进出门包，确认挂号时段"
        title.containsAny("社保", "缴费", "水电", "报名", "网申", "准考证", "官网") ->
            "花2分钟打开对应官网/小程序确认截止时间与所需材料"
        title.containsAny("买菜", "做饭", "采购", "超市") ->
            "在便签写3样必买食材，把环保袋挂到门把手上"
        title.containsAny("面试", "简历", "投递") ->
            "打开简历改完最靠前1条量化描述，再顺手投出1个意向岗"
        else ->
            "花2分钟做物理起手：拿出相关物品或发出1条确认消息"
    }

    fun pickTopUrgentTask(tasks: List<RealWorldTaskRow>, nowWallMs: Long = System.currentTimeMillis()): RealWorldTaskRow? =
        tasks.asSequence()
            .filter { it.status == "open" }
            .sortedWith(compareBy<RealWorldTaskRow> { it.dueWallMs }.thenByDescending { it.deferCount })
            .firstOrNull()

    fun formatUrgencyTag(task: RealWorldTaskRow, nowWallMs: Long = System.currentTimeMillis()): String {
        val diffMs = task.dueWallMs - nowWallMs
        if (diffMs <= 0L) return "已超期"
        val hrs = (diffMs / 3600_000L).toInt()
        if (hrs < 24) return "剩${hrs.coerceAtLeast(1)}h"
        val days = ((diffMs + 43_200_000L) / 86_400_000L).toInt().coerceAtLeast(1)
        return "剩${days}天"
    }

    fun isThreeStrikeZombie(task: RealWorldTaskRow): Boolean = task.deferCount >= 2

    private fun String.containsAny(vararg needles: String): Boolean = needles.any { this.contains(it) }
}
