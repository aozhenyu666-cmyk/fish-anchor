package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import android.content.Context
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.FragmentRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.MatterRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.TimeModality
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.max
import kotlin.math.roundToInt

data class FocusRecommendation(
    val kind: String, // MAINLINE_SLICE | CHORE_BATCH | ECHO_FLAW | CHORE_QUICK | REST_SILENT
    val matterId: String? = null,
    val fragmentId: String? = null,
    val title: String,
    val subtitle: String,
    val durationMin: Int,
    val decayScore: Double = 0.0,
    val boundPkg: String = "",
    val verifyHint: String = "",
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "kind" to kind,
        "matterId" to matterId,
        "fragmentId" to fragmentId,
        "title" to title,
        "subtitle" to subtitle,
        "durationMin" to durationMin,
        "decayScore" to decayScore,
        "boundPkg" to boundPkg,
        "verifyHint" to verifyHint,
    )
}

/**
 * Companion Next multi-dimensional matter scheduler (pure JVM testable).
 * Decay formula matches 02_Step0_四表SQLite_DDL_衰减公式与AgentR接口契约.md:
 *   decay_score = clamp(0, 100, S_idle + U_due + Q_lag + B_intel - P_tool_cap)
 */
object MatterSchedulerEngine {
    const val DAY_MS = 86_400_000.0
    const val HOUR_MS = 3_600_000.0

    fun computeDecayScore(
        matter: MatterRow,
        nowMs: Long,
        isoDayOfWeek: Int,
        recentUnresolvedIntelCount: Int,
        weeklyToolModSharePct: Int,
    ): Double {
        if (matter.lane != "MAINLINE" || matter.status == "DONE") return 0.0

        // 1. S_idle [0..40]
        val d = max(0.0, (nowMs - matter.lastTouchedMs) / DAY_MS)
        val sIdle = when {
            d < 1.0 -> d * 8.0
            d < 2.0 -> 8.0 + (d - 1.0) * 12.0
            d < 3.0 -> 20.0 + (d - 2.0) * 12.0
            else -> (32.0 + (d - 3.0) * 4.0).coerceAtMost(40.0)
        }

        // 2. U_due [0..35]
        val uDue = if (matter.dueMs <= 0L) {
            0.0
        } else {
            val h = (matter.dueMs - nowMs) / HOUR_MS
            when {
                h <= 0.0 -> 35.0
                h <= 24.0 -> 26.0 + (1.0 - h / 24.0) * 9.0
                h <= 72.0 -> 12.0 + (1.0 - (h - 24.0) / 48.0) * 14.0
                h <= 168.0 -> (1.0 - (h - 72.0) / 96.0) * 12.0
                else -> 0.0
            }
        }

        // 3. Q_lag [0..15]
        val qLag = if (matter.weeklyQuotaPct <= 0) {
            0.0
        } else {
            val targetSlots = max(1, (15.0 * matter.weeklyQuotaPct / 100.0).roundToInt())
            val expectedSoFar = targetSlots * (isoDayOfWeek.coerceIn(1, 7) / 7.0)
            val lagRatio = ((expectedSoFar - matter.progressSlots) / targetSlots).coerceIn(0.0, 1.0)
            lagRatio * 15.0
        }

        // 4. B_intel [0..10]
        val bIntel = (recentUnresolvedIntelCount.coerceAtLeast(0) * 5.0).coerceAtMost(10.0)

        // 5. P_tool_cap [-30]
        val pToolCap = if (matter.category == "TOOL_MOD" && weeklyToolModSharePct > 15) 30.0 else 0.0

        val total = sIdle + uDue + qLag + bIntel - pToolCap
        return ((total.coerceIn(0.0, 100.0)) * 10.0).roundToInt() / 10.0
    }

    fun decayTone(score: Double): String = when {
        score >= 50.0 -> "terra"
        score >= 25.0 -> "blue"
        else -> "green"
    }

    fun recomputeAllDecay(context: Context, nowMs: Long = System.currentTimeMillis()): List<MatterRow> {
        val db = NextDb.get(context)
        val mainlines = db.listMatters(lane = "MAINLINE", includeDone = false)
        val toolShare = db.countWeeklyToolModSharePct()
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = nowMs }
        val isoDow = DayModeTruthEngine.calendarDowToIso(cal.get(Calendar.DAY_OF_WEEK))
        val since24h = nowMs - 86_400_000L

        val updated = mainlines.map { m ->
            val intelCnt = db.countRecentIntelForMatter(m.id, since24h)
            val score = computeDecayScore(
                matter = m,
                nowMs = nowMs,
                isoDayOfWeek = isoDow,
                recentUnresolvedIntelCount = intelCnt,
                weeklyToolModSharePct = toolShare,
            )
            db.updateMatterDecay(m.id, score, nowMs)
            m.copy(decayScore = score)
        }
        return updated.sortedWith(compareByDescending<MatterRow> { it.decayScore }.thenBy { if (it.dueMs > 0L) it.dueMs else Long.MAX_VALUE })
    }

    fun isChoreSlotDueNow(context: Context, nowMs: Long = System.currentTimeMillis()): Boolean {
        val policy = RuntimePolicyStore.load(context)
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = nowMs }
        val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return nowMin in policy.choreSlotMinute..(policy.choreSlotMinute + 30)
    }

    fun recommendFocus(
        timeMode: TimeModality,
        mainlines: List<MatterRow>,
        chores: List<MatterRow>,
        unresolvedFlaws: List<FragmentRow>,
        isChoreSlotDue: Boolean,
        nowMs: Long = System.currentTimeMillis(),
    ): FocusRecommendation {
        if (timeMode == TimeModality.LEISURE) {
            return FocusRecommendation(
                kind = "REST_SILENT",
                title = "纯娱乐放风时段",
                subtitle = "已彻底解冻，AI 闭嘴零打扰",
                durationMin = 0,
            )
        }
        if (timeMode == TimeModality.FRAGMENT) {
            val flaw = unresolvedFlaws.firstOrNull()
            if (flaw != null) {
                return FocusRecommendation(
                    kind = "ECHO_FLAW",
                    matterId = flaw.matterId,
                    fragmentId = flaw.id,
                    title = "复测 1 条盲区口诀",
                    subtitle = flaw.summary,
                    durationMin = 2,
                    verifyHint = "闭眼默念一遍，记住了就标已解决",
                )
            }
            val chore = chores.firstOrNull()
            if (chore != null) {
                return FocusRecommendation(
                    kind = "CHORE_QUICK",
                    matterId = chore.id,
                    title = chore.title,
                    subtitle = "碎片时间顺手清 1 件 2 分钟杂事",
                    durationMin = 2,
                )
            }
        }
        if (isChoreSlotDue && chores.isNotEmpty()) {
            return FocusRecommendation(
                kind = "CHORE_BATCH",
                title = "15 分钟杂事清淤槽",
                subtitle = "杂事池积压 ${chores.size} 件，现在一口气连刷清空",
                durationMin = 15,
            )
        }
        val top = mainlines.filter { it.status != "DONE" }.maxByOrNull { it.decayScore }
        if (top != null) {
            val idleDays = ((max(0.0, (nowMs - top.lastTouchedMs) / DAY_MS)) * 10).roundToInt() / 10.0
            val dueHint = if (top.dueMs > 0L) {
                val h = ((top.dueMs - nowMs) / HOUR_MS).roundToInt()
                if (h <= 0) "已逾期 · " else "死线 ${h}h · "
            } else {
                ""
            }
            return FocusRecommendation(
                kind = "MAINLINE_SLICE",
                matterId = top.id,
                title = top.title,
                subtitle = "${dueHint}停滞 ${idleDays} 天 · ${top.nextStep.ifBlank { top.stage.ifBlank { "推进 1 个最小物理动作" } }}",
                durationMin = 15,
                decayScore = top.decayScore,
                boundPkg = top.boundPkg,
                verifyHint = "交 1 张近 20 分钟新图，或口述本轮真实推进点",
            )
        }
        return FocusRecommendation(
            kind = "MAINLINE_SLICE",
            title = "先建立 1 条主线事务",
            subtitle = "前往「事务」页添加你的第 1 条核心大事件（最多 3 条）",
            durationMin = 10,
        )
    }
}
