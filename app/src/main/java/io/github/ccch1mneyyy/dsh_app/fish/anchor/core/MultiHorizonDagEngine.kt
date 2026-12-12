package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * V15 Module 2: Year -> Month -> NextTodo Sequential DAG -> Day Multi-Horizon Tracker.
 * Inspired by:
 * - `JunieXD/NextTodo`: sequential dependency rail where only the current actionable (`ready`) node
 *   is surfaced and downstream nodes stay `waiting` until prerequisites complete, eliminating list overwhelm.
 * - `Super Productivity` & `Tally`: empirical 7-day slot pace forecasting + 12-month & 28-day heatmaps.
 * - Flexible adaptation: user can freely adjust target slots, deadlines (+/- days), hill position,
 *   active/paused toggles, or ask Gemini to trim 30% scope at any time.
 */
data class YearVisionGoal(
    val id: String,
    val year: String, // "2026"
    val title: String,
    val annualTargetSlots: Int,
    val note: String = "",
)

data class HorizonMilestoneNode(
    val id: String,
    val title: String,
    val targetSlots: Int,
    val completedSlots: Int = 0,
    val status: String = "waiting", // "done" | "ready" | "waiting"
)

data class HorizonTrackItem(
    val id: String,
    val yearGoalId: String = "yr_2026_core",
    val monthKey: String = "2026-12",
    val title: String,
    val kind: String = "primary", // "primary" | "secondary"
    val totalTargetSlots: Int,
    val completedSlots: Int,
    val deadlineDate: String, // "yyyy-MM-dd"
    val hillPos: Int = 35, // 0..100
    val lastBreakpoint10s: String = "",
    val bottleneckNote: String = "",
    val active: Boolean = true,
    val milestones: List<HorizonMilestoneNode> = emptyList(),
) {
    val remainingSlots: Int get() = (totalTargetSlots - completedSlots).coerceAtLeast(0)
    val progressPct: Int
        get() = if (totalTargetSlots <= 0) 100 else ((completedSlots * 100.0) / totalTargetSlots).roundToInt().coerceIn(0, 100)
    val hillZoneLabel: String
        get() = if (hillPos <= 50) "上坡破盲区 ${hillPos}%" else "下坡猛推量 ${hillPos}%"

    fun currentReadyMilestone(): HorizonMilestoneNode? =
        milestones.firstOrNull { it.status == "ready" } ?: milestones.firstOrNull { it.status != "done" }
}

enum class CatchUpStrategyKind(val code: String, val label: String) {
    SPREAD_7D("spread_7d", "差额均摊未来7天"),
    PAUSE_SECONDARY("pause_secondary", "冻结副线保主线"),
    TRIM_WITH_GEMINI("trim_gemini", "咨询 Gemini 砍低ROI枝节"),
    ;

    companion object {
        fun fromCode(raw: String?): CatchUpStrategyKind =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: SPREAD_7D
    }
}

data class HorizonPaceForecast(
    val trackId: String,
    val remainingSlots: Int,
    val daysUntilDeadline: Int,
    val requiredDailySlots: Double,
    val actualDailyPace7d: Double,
    val predictedFinishDate: String,
    val slipDays: Int,
    val statusCode: String, // "on_track" | "slight_lag" | "red_lag" | "done"
    val statusLabel: String,
    val summaryLine: String,
)

data class CatchUpApplyResult(
    val updatedTracks: List<HorizonTrackItem>,
    val suggestedExtraSlotsToday: Int,
    val geminiBrief: String,
    val message: String,
)

data class HorizonCalendarSummary(
    val year: String,
    val yearDoneSlots: Int,
    val annualTargetSlots: Int,
    val yearProgressPct: Int,
    val monthlySlots: List<Int>, // 12 entries Jan..Dec
    val recent28dCells: List<Pair<String, Int>>, // Pair(yyyy-MM-dd, level 0..4)
    val recent28dSlots: List<Int>,
)

data class GitHubHeatmapCell(
    val dayKey: String,
    val slots: Int,
    val level: Int, // 0..4
)

object MultiHorizonDagEngine {

    fun defaultYearVisions(yearStr: String = "2026"): List<YearVisionGoal> = listOf(
        YearVisionGoal(
            id = "yr_${yearStr}_core",
            year = yearStr,
            title = "${yearStr} 考公上岸 + 软工春招突围",
            annualTargetSlots = 1800,
            note = "允许按月弹性重算，不靠死板意志力硬撑",
        ),
    )

    fun recomputeDagStatuses(nodes: List<HorizonMilestoneNode>): List<HorizonMilestoneNode> {
        var foundReady = false
        return nodes.map { node ->
            val safeTarget = node.targetSlots.coerceAtLeast(1)
            val safeDone = node.completedSlots.coerceIn(0, safeTarget)
            val status = when {
                safeDone >= safeTarget -> "done"
                !foundReady -> {
                    foundReady = true
                    "ready"
                }
                else -> "waiting"
            }
            node.copy(targetSlots = safeTarget, completedSlots = safeDone, status = status)
        }
    }

    fun defaultTracks(todayDateStr: String = "2026-12-09"): List<HorizonTrackItem> {
        val base = runCatching { LocalDate.parse(todayDateStr) }.getOrElse { LocalDate.of(2026, 12, 9) }
        val ym = todayDateStr.take(7).ifBlank { "2026-12" }
        val yr = todayDateStr.take(4).ifBlank { "2026" }
        val yrId = "yr_${yr}_core"
        return listOf(
            HorizonTrackItem(
                id = "hz_exam_core",
                yearGoalId = yrId,
                monthKey = ym,
                title = "行测资料+言语+判断专项通关",
                kind = "primary",
                totalTargetSlots = 90,
                completedSlots = 18,
                deadlineDate = base.plusDays(14).toString(),
                hillPos = 38,
                lastBreakpoint10s = "资料分析 P14 第1篇做完前5题，下接 P15 基期比重",
                bottleneckNote = "乘积增长率与基期比重差分母易混",
                active = true,
                milestones = recomputeDagStatuses(
                    listOf(
                        HorizonMilestoneNode("m1", "① 资料分析高频公式与基期套刷", 30, 18),
                        HorizonMilestoneNode("m2", "② 言语理解实词成语辨析 200 题", 30, 0),
                        HorizonMilestoneNode("m3", "③ 判断推理图推削弱限时模考", 30, 0),
                    ),
                ),
            ),
            HorizonTrackItem(
                id = "hz_essay_frame",
                yearGoalId = yrId,
                monthKey = ym,
                title = "申论小题归纳与大作文骨架",
                kind = "primary",
                totalTargetSlots = 48,
                completedSlots = 8,
                deadlineDate = base.plusDays(18).toString(),
                hillPos = 26,
                lastBreakpoint10s = "单一概括题第3套材料圈词停在第4段",
                bottleneckNote = "对策词前置提炼速度偏慢",
                active = true,
                milestones = recomputeDagStatuses(
                    listOf(
                        HorizonMilestoneNode("e1", "① 概括/对策小题 10 篇手写卡框", 24, 8),
                        HorizonMilestoneNode("e2", "② 大作文 5 大主题总论点骨架", 24, 0),
                    ),
                ),
            ),
            HorizonTrackItem(
                id = "hz_career_spring",
                yearGoalId = yrId,
                monthKey = ym,
                title = "软工实战简历定稿与岗位投递",
                kind = "secondary",
                totalTargetSlots = 32,
                completedSlots = 12,
                deadlineDate = base.plusDays(21).toString(),
                hillPos = 62,
                lastBreakpoint10s = "Android 并发与离线缓存项目压缩至 2 条量化指标",
                bottleneckNote = "待筛出首批 15 家高回复率目标岗",
                active = true,
                milestones = recomputeDagStatuses(
                    listOf(
                        HorizonMilestoneNode("c1", "① 一页核心项目简历量化定稿", 16, 12),
                        HorizonMilestoneNode("c2", "② 高频八股+投递 15 岗复盘", 16, 0),
                    ),
                ),
            ),
        )
    }

    fun forecastTrack(
        track: HorizonTrackItem,
        recent7dVerifiedSlots: Int,
        todayDateStr: String,
        observedDays: Int = 7,
    ): HorizonPaceForecast {
        val today = runCatching { LocalDate.parse(todayDateStr) }.getOrElse { LocalDate.of(2026, 12, 9) }
        val deadline = runCatching { LocalDate.parse(track.deadlineDate) }.getOrElse { today.plusDays(14) }
        val daysLeft = ChronoUnit.DAYS.between(today, deadline).toInt().coerceAtLeast(1)
        val rem = track.remainingSlots

        if (rem <= 0) {
            return HorizonPaceForecast(
                trackId = track.id,
                remainingSlots = 0,
                daysUntilDeadline = daysLeft,
                requiredDailySlots = 0.0,
                actualDailyPace7d = recent7dVerifiedSlots.toDouble() / observedDays.coerceAtLeast(1),
                predictedFinishDate = today.toString(),
                slipDays = 0,
                statusCode = "done",
                statusLabel = "已通关",
                summaryLine = "全部 ${track.totalTargetSlots} 槽已完工交付。",
            )
        }

        val denomDays = observedDays.coerceIn(1, 14)
        val rawPace = recent7dVerifiedSlots.coerceAtLeast(0).toDouble() / denomDays.toDouble()
        val reqDaily = rem.toDouble() / daysLeft.toDouble()

        val effectivePace = if (rawPace < 0.25) 0.25 else rawPace
        val estDaysNeeded = ceil(rem.toDouble() / effectivePace).toLong().coerceIn(1L, 365L)
        val predictedDate = today.plusDays(estDaysNeeded)
        val slip = ChronoUnit.DAYS.between(deadline, predictedDate).toInt()

        val (code, label) = when {
            rawPace < 0.3 -> "red_lag" to "红灯停滞"
            slip <= 0 -> "on_track" to "稳步推进"
            slip <= 3 -> "slight_lag" to "轻度滞后 ${slip}天"
            else -> "red_lag" to "红灯滞后 ${slip}天"
        }

        val reqFmt = ((reqDaily * 10.0).roundToInt() / 10.0)
        val paceFmt = ((rawPace * 10.0).roundToInt() / 10.0)
        val summary = if (rawPace < 0.3) {
            "距死线剩 ${daysLeft} 天（需日均 ${reqFmt} 槽），近7天实证日均仅 ${paceFmt} 槽，建议先拼 1 块破冰积木或适度调松死线。"
        } else if (slip <= 0) {
            "近7天实证日均 ${paceFmt} 槽 ≥ 死线所需 ${reqFmt} 槽，预计 ${predictedDate} 准时/提前完工。"
        } else {
            "近7天日均 ${paceFmt} 槽 < 所需 ${reqFmt} 槽，预计 ${predictedDate} 完工（滞后 ${slip} 天，可弹性顺延或咨询 Gemini 砍枝节）。"
        }

        return HorizonPaceForecast(
            trackId = track.id,
            remainingSlots = rem,
            daysUntilDeadline = daysLeft,
            requiredDailySlots = reqFmt,
            actualDailyPace7d = paceFmt,
            predictedFinishDate = predictedDate.toString(),
            slipDays = slip.coerceAtLeast(0),
            statusCode = code,
            statusLabel = label,
            summaryLine = summary,
        )
    }

    fun advanceTrackAndDagSlot(
        tracks: List<HorizonTrackItem>,
        activeTrackId: String,
        deltaSlots: Int = 1,
        newBreakpoint10s: String = "",
    ): List<HorizonTrackItem> {
        if (tracks.isEmpty() || deltaSlots <= 0) return tracks
        val targetIdx = tracks.indexOfFirst { it.id == activeTrackId && it.active }
            .takeIf { it >= 0 }
            ?: tracks.indexOfFirst { it.active }
            .takeIf { it >= 0 } ?: 0
        return tracks.mapIndexed { idx, item ->
            if (idx != targetIdx) {
                item
            } else {
                val nextDone = (item.completedSlots + deltaSlots).coerceAtMost(item.totalTargetSlots)
                val nextHill = ((nextDone.toDouble() / item.totalTargetSlots.coerceAtLeast(1)) * 100.0)
                    .roundToInt().coerceIn(item.hillPos.coerceAtMost(95), 100)
                val nextNodes = advanceDagNodes(item.milestones, deltaSlots)
                item.copy(
                    completedSlots = nextDone,
                    hillPos = if (nextDone >= item.totalTargetSlots) 100 else nextHill,
                    lastBreakpoint10s = newBreakpoint10s.trim().ifBlank { item.lastBreakpoint10s },
                    milestones = nextNodes,
                )
            }
        }
    }

    private fun advanceDagNodes(nodes: List<HorizonMilestoneNode>, delta: Int): List<HorizonMilestoneNode> {
        if (nodes.isEmpty() || delta <= 0) return nodes
        var rem = delta
        val mutable = nodes.toMutableList()
        for (i in mutable.indices) {
            if (rem <= 0) break
            val cur = mutable[i]
            val space = (cur.targetSlots - cur.completedSlots).coerceAtLeast(0)
            if (space > 0) {
                val add = minOf(space, rem)
                mutable[i] = cur.copy(completedSlots = cur.completedSlots + add)
                rem -= add
            }
        }
        return recomputeDagStatuses(mutable)
    }

    fun adjustTrackFlexibly(
        tracks: List<HorizonTrackItem>,
        trackId: String,
        deltaTargetSlots: Int = 0,
        shiftDeadlineDays: Int = 0,
        newTitle: String? = null,
        newBreakpoint10s: String? = null,
        newBottleneck: String? = null,
        toggleActive: Boolean = false,
        newHillPos: Int? = null,
    ): List<HorizonTrackItem> = tracks.map { t ->
        if (t.id != trackId) {
            t
        } else {
            val nextTotal = (t.totalTargetSlots + deltaTargetSlots).coerceIn(maxOf(4, t.completedSlots), 1000)
            val nextDeadline = if (shiftDeadlineDays != 0) {
                runCatching { LocalDate.parse(t.deadlineDate).plusDays(shiftDeadlineDays.toLong()).toString() }
                    .getOrDefault(t.deadlineDate)
            } else {
                t.deadlineDate
            }
            t.copy(
                title = newTitle?.trim()?.take(48)?.ifBlank { t.title } ?: t.title,
                totalTargetSlots = nextTotal,
                deadlineDate = nextDeadline,
                lastBreakpoint10s = newBreakpoint10s?.trim()?.take(120) ?: t.lastBreakpoint10s,
                bottleneckNote = newBottleneck?.trim()?.take(120) ?: t.bottleneckNote,
                active = if (toggleActive) !t.active else t.active,
                hillPos = newHillPos?.coerceIn(0, 100) ?: t.hillPos,
            )
        }
    }

    fun applyCatchUpStrategy(
        tracks: List<HorizonTrackItem>,
        targetTrackId: String,
        strategy: CatchUpStrategyKind,
        recent7dVerifiedSlots: Int,
        todayDateStr: String,
    ): CatchUpApplyResult {
        val target = tracks.firstOrNull { it.id == targetTrackId } ?: tracks.firstOrNull()
            ?: return CatchUpApplyResult(tracks, 0, "", "暂无长期推进轨。")
        val forecast = forecastTrack(target, recent7dVerifiedSlots, todayDateStr)

        return when (strategy) {
            CatchUpStrategyKind.SPREAD_7D -> {
                val extraPerDay = ceil((forecast.requiredDailySlots - forecast.actualDailyPace7d).coerceAtLeast(1.0))
                    .toInt().coerceIn(1, 4)
                CatchUpApplyResult(
                    updatedTracks = tracks,
                    suggestedExtraSlotsToday = extraPerDay,
                    geminiBrief = "",
                    message = "已测算未来7天弹性追赶：今天先在《${target.title}》补排 ${extraPerDay} 槽（${extraPerDay * 15}m）积木即可。",
                )
            }
            CatchUpStrategyKind.PAUSE_SECONDARY -> {
                var pausedCount = 0
                val next = tracks.map { t ->
                    if (t.id != target.id && t.kind == "secondary" && t.active) {
                        pausedCount++
                        t.copy(active = false)
                    } else if (t.id == target.id) {
                        t.copy(active = true)
                    } else {
                        t
                    }
                }
                val msg = if (pausedCount > 0) {
                    "已先冻结 ${pausedCount} 条副线轨道，火力集中保主线《${target.title}》（随时可恢复）。"
                } else {
                    "已将《${target.title}》置顶为主攻轨道。"
                }
                CatchUpApplyResult(next, 2, "", msg)
            }
            CatchUpStrategyKind.TRIM_WITH_GEMINI -> {
                val brief = buildHorizonTrimBrief(target, forecast, todayDateStr)
                CatchUpApplyResult(
                    updatedTracks = tracks,
                    suggestedExtraSlotsToday = 0,
                    geminiBrief = brief,
                    message = "已生成《长期日程咨询与砍范围校准单》，正切 Gemini 帮你重新定标。",
                )
            }
        }
    }

    fun buildHorizonTrimBrief(
        track: HorizonTrackItem,
        forecast: HorizonPaceForecast,
        todayDateStr: String,
    ): String {
        val readyNode = track.currentReadyMilestone()
        val dagLine = if (readyNode != null) {
            "${readyNode.title}（${readyNode.completedSlots}/${readyNode.targetSlots}槽）"
        } else {
            "全轨推进"
        }
        return """
【语锚 V15 · 年-月-日长期推进轨咨询校准单 ($todayDateStr)】
• 轨道：《${track.title}》(${track.monthKey} · ${track.hillZoneLabel})
• NextTodo 当前唯一步骤：$dagLine
• 槽位账本：已完成 ${track.completedSlots}/${track.totalTargetSlots} 槽（剩 ${track.remainingSlots} 槽）
• 实证配速：死线 ${track.deadlineDate}（剩 ${forecast.daysUntilDeadline} 天，需日均 ${forecast.requiredDailySlots} 槽）｜近7天实证日均 ${forecast.actualDailyPace7d} 槽 → ${forecast.statusLabel}（预计 ${forecast.predictedFinishDate}）
• 上次 10 秒断点：${track.lastBreakpoint10s.ifBlank { "尚未锚定" }}
• 卡点盲区：${track.bottleneckNote.ifBlank { "待定位" }}

请用《实证基准率与反事实剃刀》帮我弹性调整（我有 50% 衰减规律，绝不硬扛）：
1. 这条轨道该「减掉 30% 低 ROI 范围」还是「死线合理延后 X 天」？给我明确减法建议；
2. 结合我的「10秒断点」，拆出今天就能拼进 15–25 槽排班里的 2 块 15m 微步积木；
3. 文末另起一行附：
【语锚调度】模式=专注 | 放行=无 | 焦点=精确到页码的12字动作 | 拉回=15 | 验收=做完后1句核查问题
        """.trim()
    }

    fun buildMonthlyAndHeatmapSummary(
        yearStr: String,
        todayDateStr: String,
        slotsByDay: Map<String, Int>,
        annualTargetSlots: Int = 1800,
    ): HorizonCalendarSummary {
        val monthly = IntArray(12)
        var yearTotal = 0
        slotsByDay.forEach { (day, cnt) ->
            if (day.startsWith("$yearStr-")) {
                yearTotal += cnt.coerceAtLeast(0)
                val mm = day.substring(5, 7).toIntOrNull()
                if (mm != null && mm in 1..12) {
                    monthly[mm - 1] += cnt.coerceAtLeast(0)
                }
            }
        }
        val today = runCatching { LocalDate.parse(todayDateStr) }.getOrElse { LocalDate.of(2026, 12, 9) }
        val heatCells = ArrayList<Pair<String, Int>>(28)
        val heatCounts = ArrayList<Int>(28)
        for (offset in 27 downTo 0) {
            val d = today.minusDays(offset.toLong()).toString()
            val c = slotsByDay[d] ?: 0
            val lvl = when {
                c <= 0 -> 0
                c <= 3 -> 1
                c <= 8 -> 2
                c <= 14 -> 3
                else -> 4
            }
            heatCells.add(d to lvl)
            heatCounts.add(c)
        }
        val safeTarget = annualTargetSlots.coerceAtLeast(1)
        val pct = ((yearTotal * 100.0) / safeTarget).roundToInt().coerceIn(0, 100)
        return HorizonCalendarSummary(
            year = yearStr,
            yearDoneSlots = yearTotal,
            annualTargetSlots = safeTarget,
            yearProgressPct = pct,
            monthlySlots = monthly.toList(),
            recent28dCells = heatCells,
            recent28dSlots = heatCounts,
        )
    }

    fun encodeYearVisions(list: List<YearVisionGoal>): String = AnchorJson.encode(
        list.take(6).map { g ->
            linkedMapOf(
                "id" to g.id,
                "year" to g.year,
                "title" to g.title,
                "annualTargetSlots" to g.annualTargetSlots.coerceIn(50, 10000),
                "note" to g.note,
            )
        },
    )

    fun decodeYearVisions(json: String?, fallbackYear: String = "2026"): List<YearVisionGoal> {
        if (json.isNullOrBlank()) return defaultYearVisions(fallbackYear)
        val parsed = runCatching { AnchorJson.parse(json) as? List<*> }.getOrNull() ?: return defaultYearVisions(fallbackYear)
        val out = parsed.mapNotNull { elem ->
            val m = elem as? Map<*, *> ?: return@mapNotNull null
            val id = m["id"]?.toString()?.trim().orEmpty()
            val title = m["title"]?.toString()?.trim().orEmpty()
            if (id.isEmpty() || title.isEmpty()) return@mapNotNull null
            YearVisionGoal(
                id = id,
                year = m["year"]?.toString()?.ifBlank { fallbackYear } ?: fallbackYear,
                title = title.take(60),
                annualTargetSlots = ((m["annualTargetSlots"] as? Number)?.toInt() ?: 1800).coerceIn(50, 10000),
                note = m["note"]?.toString()?.take(120).orEmpty(),
            )
        }
        return out.ifEmpty { defaultYearVisions(fallbackYear) }
    }

    fun encodeTracks(list: List<HorizonTrackItem>): String = AnchorJson.encode(
        list.take(12).map { t ->
            linkedMapOf(
                "id" to t.id,
                "yearGoalId" to t.yearGoalId,
                "monthKey" to t.monthKey,
                "title" to t.title,
                "kind" to t.kind,
                "totalTargetSlots" to t.totalTargetSlots.coerceIn(1, 2000),
                "completedSlots" to t.completedSlots.coerceAtLeast(0),
                "deadlineDate" to t.deadlineDate,
                "hillPos" to t.hillPos.coerceIn(0, 100),
                "lastBreakpoint10s" to t.lastBreakpoint10s,
                "bottleneckNote" to t.bottleneckNote,
                "active" to t.active,
                "milestones" to t.milestones.map { m ->
                    linkedMapOf(
                        "id" to m.id,
                        "title" to m.title,
                        "targetSlots" to m.targetSlots,
                        "completedSlots" to m.completedSlots,
                        "status" to m.status,
                    )
                },
            )
        },
    )

    fun decodeTracks(json: String?, fallbackToday: String = "2026-12-09"): List<HorizonTrackItem> {
        if (json.isNullOrBlank()) return defaultTracks(fallbackToday)
        val parsed = runCatching { AnchorJson.parse(json) as? List<*> }.getOrNull() ?: return defaultTracks(fallbackToday)
        val list = parsed.mapNotNull { elem ->
            val m = elem as? Map<*, *> ?: return@mapNotNull null
            val id = m["id"]?.toString()?.trim().orEmpty()
            val title = m["title"]?.toString()?.trim().orEmpty()
            if (id.isEmpty() || title.isEmpty()) return@mapNotNull null
            val total = ((m["totalTargetSlots"] as? Number)?.toInt() ?: 40).coerceIn(1, 2000)
            val done = ((m["completedSlots"] as? Number)?.toInt() ?: 0).coerceIn(0, total)
            val rawNodes = (m["milestones"] as? List<*>)?.mapNotNull { nItem ->
                val nm = nItem as? Map<*, *> ?: return@mapNotNull null
                val nid = nm["id"]?.toString()?.trim().orEmpty().ifBlank { "node_${id.take(4)}" }
                val nt = nm["title"]?.toString()?.trim().orEmpty()
                if (nt.isEmpty()) return@mapNotNull null
                HorizonMilestoneNode(
                    id = nid,
                    title = nt.take(48),
                    targetSlots = ((nm["targetSlots"] as? Number)?.toInt() ?: 10).coerceAtLeast(1),
                    completedSlots = ((nm["completedSlots"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                    status = nm["status"]?.toString() ?: "waiting",
                )
            }.orEmpty()
            val cleanNodes = if (rawNodes.isNotEmpty()) {
                recomputeDagStatuses(rawNodes)
            } else {
                recomputeDagStatuses(listOf(HorizonMilestoneNode("${id}_m1", "$title 核心阶段", total, done)))
            }
            HorizonTrackItem(
                id = id,
                yearGoalId = m["yearGoalId"]?.toString()?.ifBlank { "yr_2026_core" } ?: "yr_2026_core",
                monthKey = m["monthKey"]?.toString()?.ifBlank { fallbackToday.take(7) } ?: fallbackToday.take(7),
                title = title.take(48),
                kind = m["kind"]?.toString()?.ifBlank { "primary" } ?: "primary",
                totalTargetSlots = total,
                completedSlots = done,
                deadlineDate = m["deadlineDate"]?.toString()?.take(16).orEmpty(),
                hillPos = ((m["hillPos"] as? Number)?.toInt() ?: 30).coerceIn(0, 100),
                lastBreakpoint10s = m["lastBreakpoint10s"]?.toString()?.take(120).orEmpty(),
                bottleneckNote = m["bottleneckNote"]?.toString()?.take(120).orEmpty(),
                active = (m["active"] as? Boolean) ?: true,
                milestones = cleanNodes,
            )
        }
        return list.ifEmpty { defaultTracks(fallbackToday) }
    }

    /**
     * V22.2 GitHub-style 12-week contribution heatmap grid (Monday-to-Sunday columns x N weeks).
     */
    fun buildGitHubContributionGrid(
        dailySlotCounts: Map<String, Int>,
        todayDateStr: String,
        weeks: Int = 12,
        floorKeptDays: Set<String> = emptySet(),
    ): List<GitHubHeatmapCell> {
        val safeWeeks = weeks.coerceIn(4, 26)
        val today = runCatching { LocalDate.parse(todayDateStr) }.getOrElse { LocalDate.now() }
        val thisMonday = today.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
        val gridStart = thisMonday.minusWeeks((safeWeeks - 1).toLong())
        val totalDays = safeWeeks * 7
        val out = ArrayList<GitHubHeatmapCell>(totalDays)
        for (i in 0 until totalDays) {
            val d = gridStart.plusDays(i.toLong())
            val key = d.toString()
            val c = (dailySlotCounts[key] ?: 0).coerceAtLeast(0)
            val floorKept = key in floorKeptDays
            val lvl = when {
                c <= 0 && !floorKept -> 0
                c <= 2 || (floorKept && c < 3) -> 1
                c <= 5 -> 2
                c <= 9 -> 3
                else -> 4
            }
            out += GitHubHeatmapCell(dayKey = key, slots = if (c == 0 && floorKept) 1 else c, level = lvl)
        }
        return out
    }

    /**
     * Finds active tracks whose pace gap exceeds `thresholdPct` (default 20%) so Chief-of-Staff
     * can replace intimidating red warnings with a 1-tap A/B re-plan card.
     */
    fun findLaggingTracksOverThreshold(
        tracks: List<HorizonTrackItem>,
        recent7dVerifiedSlots: Int,
        todayDateStr: String,
        thresholdPct: Int = AvoidanceFlexAndChiefOfStaffEngine.TRACK_LAG_REPLAN_THRESHOLD_PCT,
    ): List<Pair<HorizonTrackItem, Int>> {
        return tracks.filter { it.active && it.remainingSlots > 0 }.mapNotNull { t ->
            val fc = forecastTrack(t, recent7dVerifiedSlots, todayDateStr)
            if (fc.requiredDailySlots <= 0.0) null
            else {
                val lagPct = (((fc.requiredDailySlots - fc.actualDailyPace7d) / fc.requiredDailySlots) * 100.0)
                    .toInt()
                    .coerceIn(0, 100)
                if (lagPct > thresholdPct) t to lagPct else null
            }
        }.sortedByDescending { it.second }
    }

    fun addMilestoneToTrack(
        tracks: List<HorizonTrackItem>,
        trackId: String,
        title: String,
        targetSlots: Int,
        newId: String = "ms_${System.currentTimeMillis().toString(36)}",
    ): List<HorizonTrackItem> {
        val cleanTitle = title.trim().take(48)
        if (cleanTitle.isEmpty()) return tracks
        val safeSlots = targetSlots.coerceIn(1, 300)
        return tracks.map { t ->
            if (t.id != trackId) t
            else {
                val nextNodes = recomputeDagStatuses(
                    t.milestones + HorizonMilestoneNode(id = newId, title = cleanTitle, targetSlots = safeSlots, completedSlots = 0),
                )
                val sumTarget = nextNodes.sumOf { it.targetSlots }.coerceAtLeast(1)
                val sumDone = nextNodes.sumOf { it.completedSlots }.coerceIn(0, sumTarget)
                t.copy(totalTargetSlots = sumTarget, completedSlots = sumDone, milestones = nextNodes)
            }
        }
    }

    fun updateMilestoneInTrack(
        tracks: List<HorizonTrackItem>,
        trackId: String,
        milestoneId: String,
        newTitle: String? = null,
        newTargetSlots: Int? = null,
        deltaDoneSlots: Int = 0,
    ): List<HorizonTrackItem> = tracks.map { t ->
        if (t.id != trackId) t
        else {
            val updated = t.milestones.map { m ->
                if (m.id != milestoneId) m
                else {
                    val nextTitle = newTitle?.trim()?.take(48)?.ifBlank { m.title } ?: m.title
                    val nextTarget = (newTargetSlots ?: m.targetSlots).coerceIn(1, 300)
                    val nextDone = (m.completedSlots + deltaDoneSlots).coerceIn(0, nextTarget)
                    m.copy(title = nextTitle, targetSlots = nextTarget, completedSlots = nextDone)
                }
            }
            val nextNodes = recomputeDagStatuses(updated)
            val sumTarget = nextNodes.sumOf { it.targetSlots }.coerceAtLeast(1)
            val sumDone = nextNodes.sumOf { it.completedSlots }.coerceIn(0, sumTarget)
            t.copy(totalTargetSlots = sumTarget, completedSlots = sumDone, milestones = nextNodes)
        }
    }

    fun deleteMilestoneFromTrack(
        tracks: List<HorizonTrackItem>,
        trackId: String,
        milestoneId: String,
    ): List<HorizonTrackItem> = tracks.map { t ->
        if (t.id != trackId) t
        else {
            val filtered = t.milestones.filterNot { it.id == milestoneId }
            if (filtered.isEmpty()) t
            else {
                val nextNodes = recomputeDagStatuses(filtered)
                val sumTarget = nextNodes.sumOf { it.targetSlots }.coerceAtLeast(1)
                val sumDone = nextNodes.sumOf { it.completedSlots }.coerceIn(0, sumTarget)
                t.copy(totalTargetSlots = sumTarget, completedSlots = sumDone, milestones = nextNodes)
            }
        }
    }

    fun moveMilestoneInTrack(
        tracks: List<HorizonTrackItem>,
        trackId: String,
        milestoneId: String,
        direction: Int, // -1 = up, +1 = down
    ): List<HorizonTrackItem> = tracks.map { t ->
        if (t.id != trackId) t
        else {
            val mutable = t.milestones.toMutableList()
            val idx = mutable.indexOfFirst { it.id == milestoneId }
            if (idx < 0) return@map t
            val swapIdx = (idx + if (direction < 0) -1 else 1)
            if (swapIdx !in mutable.indices) return@map t
            val tmp = mutable[idx]
            mutable[idx] = mutable[swapIdx]
            mutable[swapIdx] = tmp
            t.copy(milestones = recomputeDagStatuses(mutable))
        }
    }
}
