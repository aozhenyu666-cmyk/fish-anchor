package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Innovation #3: Multi-Modal Reward Wheel (active self-initiation rewarded with break bank minutes).
 * Rotates dynamically across high-value friction reducers rather than showing one rigid prompt.
 */
enum class RewardModalKind(
    val code: String,
    val title: String,
    val subtitle: String,
    val rewardMin: Int,
) {
    PLAN_SLICE_EDIT(
        code = "plan_slice",
        title = "切片建单 · 拆出一个 10 分钟微行动",
        subtitle = "把眼下模糊的大事切成一个具体 10m 积木，立刻入账 +3m",
        rewardMin = 3,
    ),
    INFO_RADAR_CAPTURE(
        code = "info_radar",
        title = "盲区情报补齐 · 堵住一个未核实的坑",
        subtitle = "补记一条考务/求职/家里社保就医的精确参数（日期/电话/窗口），奖 +4m",
        rewardMin = 4,
    ),
    ONE_BOX_VERIFY(
        code = "one_box_verify",
        title = "10 分钟极简硬验收",
        subtitle = "回答上方提示问题写一段真实进度（或附图），入账 +4m",
        rewardMin = 4,
    ),
    PROACTIVE_QA(
        code = "proactive_qa",
        title = "外脑昨日追问作答",
        subtitle = "1 句话回答昨天卡住的尖锐追问，自动写入长期档案并奖 +3m",
        rewardMin = 3,
    ),
    FORCE_GEMINI_HANDOFF(
        code = "force_gemini",
        title = "带 3 天真实流水直连 Gemini 对齐",
        subtitle = "当思想打结时直接带完整上下文切过去对话或开随行视界",
        rewardMin = 2,
    ),
    ;

    companion object {
        fun fromCode(raw: String?): RewardModalKind =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: ONE_BOX_VERIFY
    }
}

data class RewardWheelContext(
    val openSliceCount: Int,
    val openProactiveQuestionsCount: Int,
    val minutesSinceLastVerify: Int,
    val minutesSinceLastGemini: Int,
    val rollSeed: Int,
)

/**
 * Transparent editable 10m/20m schedule slice block (Innovation #7).
 */
data class PlanSliceRow(
    val id: String,
    val day: String,
    val title: String,
    val durationMin: Int = 10,
    val workProfileCode: String = WorkProfile.GENERAL_STUDY.code,
    val status: String = "open", // "open" | "done"
    val orderIndex: Int = 0,
    val linkedStarNodeId: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

enum class StarNodeStatus(val code: String, val label: String) {
    PENDING("pending", "未启动"),
    IN_PROGRESS("in_progress", "推进中"),
    ENGRAVED("engraved", "已镌刻"),
    ;

    companion object {
        fun fromCode(raw: String?): StarNodeStatus =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: PENDING
    }
}

/**
 * 「万世铭」long-term constellation node (Innovation #10).
 */
data class StarNode(
    val id: String,
    val title: String,
    val ringLayer: Int, // 0 = Polaris center, 1 = mid-term orbits, 2 = actionable nodes
    val angleDeg: Float,
    val radiusRatio: Float, // 0f .. 0.42f of min(width, height)
    val status: StarNodeStatus,
    val verifiedCount: Int = 0,
    val liveMinutes: Int = 0,
    val obsidianPath: String = "",
    val parentId: String = "",
)

data class StarScreenPoint(
    val node: StarNode,
    val x: Float,
    val y: Float,
)

data class PeriodChartStats(
    val periodPrefix: String,
    val hourlyStudyMin: List<Int>,
    val hourlyGreyMin: List<Int>,
    val studyMin: Int,
    val liveMin: Int,
    val entMin: Int,
)

object RewardWheelAndSlices {
    fun aggregatePeriodStats(
        prefix: String,
        days: List<DailyUsageSummary>,
        todayKey: String,
        todayLiveMin: Int,
    ): PeriodChartStats {
        val matched = days.filter { it.day.startsWith(prefix) }
        val hStudy = IntArray(24)
        val hGrey = IntArray(24)
        var sMin = 0
        var eMin = 0
        for (d in matched) {
            sMin += d.studyMin
            eMin += d.entertainmentMin
            for (h in 0 until 24) {
                hStudy[h] += d.hourlyStudyMin.getOrElse(h) { 0 }
                hGrey[h] += d.hourlyGreyMin.getOrElse(h) { 0 }
            }
        }
        val live = if (todayKey.startsWith(prefix)) todayLiveMin.coerceAtLeast(0) else 0
        return PeriodChartStats(
            periodPrefix = prefix,
            hourlyStudyMin = hStudy.toList(),
            hourlyGreyMin = hGrey.toList(),
            studyMin = sMin,
            liveMin = live,
            entMin = eMin,
        )
    }
    fun pickNextRewardModal(ctx: RewardWheelContext): RewardModalKind {
        if (ctx.openProactiveQuestionsCount > 0 && ctx.rollSeed.mod(3) == 0) {
            return RewardModalKind.PROACTIVE_QA
        }
        if (ctx.openSliceCount <= 0) {
            return RewardModalKind.PLAN_SLICE_EDIT
        }
        if (ctx.minutesSinceLastVerify >= 12) {
            return RewardModalKind.ONE_BOX_VERIFY
        }
        if (ctx.minutesSinceLastGemini >= 90 && ctx.rollSeed.mod(4) == 1) {
            return RewardModalKind.FORCE_GEMINI_HANDOFF
        }
        val pool = listOf(
            RewardModalKind.INFO_RADAR_CAPTURE,
            RewardModalKind.PLAN_SLICE_EDIT,
            RewardModalKind.ONE_BOX_VERIFY,
            RewardModalKind.FORCE_GEMINI_HANDOFF,
        )
        return pool[ctx.rollSeed.mod(pool.size).let { if (it < 0) -it else it }]
    }

    /**
     * One-tap knife split: turns a vague N-minute task into concrete 10m slices (or up to 6 slices max).
     */
    fun splitInto10mSlices(
        baseTitle: String,
        totalMinutes: Int,
        day: String,
        profile: WorkProfile = WorkProfile.GENERAL_STUDY,
        linkedStarNodeId: String = "",
        nowWallMs: Long = System.currentTimeMillis(),
    ): List<PlanSliceRow> {
        val clean = baseTitle.trim().ifBlank { "核心推进" }
        val count = ((totalMinutes.coerceIn(10, 60) + 9) / 10).coerceIn(1, 6)
        if (count == 1) {
            return listOf(
                PlanSliceRow(
                    id = "sl_${nowWallMs.toString(36)}_0",
                    day = day,
                    title = clean,
                    durationMin = 10,
                    workProfileCode = profile.code,
                    orderIndex = 0,
                    linkedStarNodeId = linkedStarNodeId,
                    createdAt = nowWallMs,
                ),
            )
        }
        return (0 until count).map { i ->
            PlanSliceRow(
                id = "sl_${nowWallMs.toString(36)}_$i",
                day = day,
                title = "$clean (${i + 1}/$count)",
                durationMin = 10,
                workProfileCode = profile.code,
                orderIndex = i,
                linkedStarNodeId = linkedStarNodeId,
                createdAt = nowWallMs + i,
            )
        }
    }

    val DEFAULT_STAR_NODES: List<StarNode> = listOf(
        StarNode(
            id = "star_polaris",
            title = "主线稳盘 · 长期秩序",
            ringLayer = 0,
            angleDeg = 0f,
            radiusRatio = 0f,
            status = StarNodeStatus.IN_PROGRESS,
            verifiedCount = 3,
            liveMinutes = 60,
            obsidianPath = "00_Index.md",
            parentId = "",
        ),
        StarNode(
            id = "star_exam",
            title = "省考行测 75%+ 航道",
            ringLayer = 1,
            angleDeg = 28f,
            radiusRatio = 0.22f,
            status = StarNodeStatus.IN_PROGRESS,
            verifiedCount = 2,
            liveMinutes = 35,
            obsidianPath = "05_Projects_And_Plans/",
            parentId = "star_polaris",
        ),
        StarNode(
            id = "star_career",
            title = "软工简历与面试攻坚",
            ringLayer = 1,
            angleDeg = 148f,
            radiusRatio = 0.24f,
            status = StarNodeStatus.PENDING,
            verifiedCount = 0,
            liveMinutes = 15,
            obsidianPath = "05_Projects_And_Plans/",
            parentId = "star_polaris",
        ),
        StarNode(
            id = "star_life",
            title = "现实兜底 · 社保医疗雷达",
            ringLayer = 1,
            angleDeg = 266f,
            radiusRatio = 0.23f,
            status = StarNodeStatus.IN_PROGRESS,
            verifiedCount = 1,
            liveMinutes = 20,
            obsidianPath = "01_Inbox_Raw/",
            parentId = "star_polaris",
        ),
        StarNode(
            id = "star_data_analysis",
            title = "资料分析基期与乘积专题",
            ringLayer = 2,
            angleDeg = 8f,
            radiusRatio = 0.39f,
            status = StarNodeStatus.ENGRAVED,
            verifiedCount = 5,
            liveMinutes = 40,
            obsidianPath = "Yumao_Ledger/",
            parentId = "star_exam",
        ),
        StarNode(
            id = "star_verbal",
            title = "言语高频成语错题本",
            ringLayer = 2,
            angleDeg = 54f,
            radiusRatio = 0.40f,
            status = StarNodeStatus.IN_PROGRESS,
            verifiedCount = 1,
            liveMinutes = 10,
            obsidianPath = "Yumao_Ledger/",
            parentId = "star_exam",
        ),
        StarNode(
            id = "star_resume_v1",
            title = "1 页实战简历终稿定版",
            ringLayer = 2,
            angleDeg = 172f,
            radiusRatio = 0.40f,
            status = StarNodeStatus.PENDING,
            verifiedCount = 0,
            liveMinutes = 0,
            obsidianPath = "Yumao_Ledger/",
            parentId = "star_career",
        ),
        StarNode(
            id = "star_mom_social",
            title = "妈妈社保年限核实办结",
            ringLayer = 2,
            angleDeg = 284f,
            radiusRatio = 0.39f,
            status = StarNodeStatus.IN_PROGRESS,
            verifiedCount = 1,
            liveMinutes = 15,
            obsidianPath = "01_Inbox_Raw/",
            parentId = "star_life",
        ),
    )

    fun computeConstellationLayout(
        nodes: List<StarNode>,
        canvasWidth: Float,
        canvasHeight: Float,
    ): List<StarScreenPoint> {
        val cx = canvasWidth / 2f
        val cy = canvasHeight / 2f
        val baseR = minOf(canvasWidth, canvasHeight).coerceAtLeast(100f)
        return nodes.map { n ->
            if (n.radiusRatio <= 0.001f) {
                StarScreenPoint(n, cx, cy)
            } else {
                val rad = n.angleDeg * (PI / 180.0)
                val r = baseR * n.radiusRatio
                StarScreenPoint(
                    node = n,
                    x = (cx + cos(rad) * r).toFloat(),
                    y = (cy + sin(rad) * r).toFloat(),
                )
            }
        }
    }
}
