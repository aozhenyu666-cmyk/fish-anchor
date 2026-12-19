package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Persistent Schedule Block State Machine (`schedule_blocks`):
 * - Replaces one-shot static popups with durable block lifecycle
 * - Schedule interrogation before creating/editing blocks
 * - Dynamic replanning of remaining blocks on node check-ins
 * - Dynamic scene templates driven by real date, backlog, and Echo Queue
 */
enum class ScheduleBlockStatus(val code: String, val label: String) {
    PLANNED("planned", "待开跑"),
    ACTIVE("active", "进行中"),
    VERIFIED("verified", "已验收"),
    MISSED("missed", "未完成"),
    RESCHEDULED("rescheduled", "已顺延"),
    ;

    companion object {
        fun fromCode(raw: String?): ScheduleBlockStatus =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: PLANNED
    }
}

data class ScheduleBlockRow(
    val id: String,
    val dayKey: String,
    val startMin: Int,
    val endMin: Int,
    val title: String,
    val projectTag: String = "主线",
    val targetPkg: String = "",
    val expectedMin: Int = 25,
    val expectedOutcome: String = "",
    val assumedRisk: String = "",
    val acceptanceCriteria: String = "",
    val status: ScheduleBlockStatus = ScheduleBlockStatus.PLANNED,
    val actualMin: Int = 0,
    val actualOutcome: String = "",
    val missReason: String = "",
    val sourceQueueId: String = "",
    val updatedMs: Long = 0L,
) {
    fun timeRangeLabel(): String = "${fmtMin(startMin)}-${fmtMin(endMin)}"

    fun toMap(): Map<String, Any?> = mapOf(
        "id" to id,
        "dayKey" to dayKey,
        "startMin" to startMin,
        "endMin" to endMin,
        "timeRange" to timeRangeLabel(),
        "title" to title,
        "projectTag" to projectTag,
        "targetPkg" to targetPkg,
        "expectedMin" to expectedMin,
        "expectedOutcome" to expectedOutcome,
        "assumedRisk" to assumedRisk,
        "acceptanceCriteria" to acceptanceCriteria,
        "status" to status.code,
        "statusLabel" to status.label,
        "actualMin" to actualMin,
        "actualOutcome" to actualOutcome,
        "missReason" to missReason,
        "sourceQueueId" to sourceQueueId,
        "updatedMs" to updatedMs,
    )

    companion object {
        fun fmtMin(m: Int): String {
            val safe = m.coerceIn(0, 1439)
            return "%02d:%02d".format(safe / 60, safe % 60)
        }
    }
}

data class InterrogationVerdict(
    val passed: Boolean,
    val issues: List<String>,
    val sharpQuestion: String,
    val suggestedExpectedMin: Int,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "passed" to passed,
        "issues" to issues,
        "sharpQuestion" to sharpQuestion,
        "suggestedExpectedMin" to suggestedExpectedMin,
    )
}

data class DynamicSceneTemplate(
    val kind: String,
    val title: String,
    val subtitle: String,
    val checklist: List<String>,
    val suggestedActionLabel: String,
    val suggestedMinutes: Int,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "kind" to kind,
        "title" to title,
        "subtitle" to subtitle,
        "checklist" to checklist,
        "suggestedActionLabel" to suggestedActionLabel,
        "suggestedMinutes" to suggestedMinutes,
    )
}

object ScheduleStateMachineEngine {
    private val VAGUE_TITLE_RE = Regex("^(学习|看书|工作|刷题|复习|处理一下|做点事|努力|专注)[。！!.]*$")

    fun interrogateScheduleDraft(
        draft: ScheduleBlockRow,
        existingBlocks: List<ScheduleBlockRow>,
        historicalAvgRatio: Double = 1.0,
    ): InterrogationVerdict {
        val issues = ArrayList<String>()
        val title = draft.title.trim()
        val criteria = draft.acceptanceCriteria.trim()
        val risk = draft.assumedRisk.trim()
        val dur = (draft.endMin - draft.startMin).coerceAtLeast(draft.expectedMin)

        if (title.length < 4 || VAGUE_TITLE_RE.matches(title)) {
            issues.add("标题过虚：缺少具体页码/章节/产出物")
        }
        if (criteria.length < 6) {
            issues.add("缺硬验收标准：怎么判断这一块真做完了？")
        }
        if (risk.length < 4) {
            issues.add("缺打断预案：最可能把你拖走的干扰是什么？")
        }
        val overlap = existingBlocks.firstOrNull {
            it.id != draft.id &&
                it.dayKey == draft.dayKey &&
                it.status != ScheduleBlockStatus.VERIFIED &&
                it.startMin < draft.endMin && it.endMin > draft.startMin
        }
        if (overlap != null) {
            issues.add("与「${overlap.title} (${overlap.timeRangeLabel()})」时段重叠")
        }
        val adjustedMin = if (dur > 45) {
            issues.add("单块 ${dur}m 偏长，容易中途溃散；建议先拆为 20-30m 原子块")
            25
        } else {
            (dur * historicalAvgRatio.coerceIn(0.8, 1.8)).toInt().coerceIn(10, 60)
        }

        val question = when {
            issues.isEmpty() -> "排期结构完整！准备进入「$title」（预期 ${draft.expectedMin}m，验收：$criteria）。"
            issues.any { it.contains("重叠") } -> "先砍冲突：这档时段已经排了别的事，你要替换旧块还是顺延到空闲窗口？"
            issues.any { it.contains("标题过虚") } -> "别写大词——「$title」前 10 分钟手边打开第几页、产出什么？"
            issues.any { it.contains("验收标准") } -> "这块结束时你要拿出哪 1 个可数结果（题数/字数/提交数）才算过关？"
            else -> issues.first() + " —— 补 1 句再落库，免得排了白排。"
        }
        return InterrogationVerdict(
            passed = issues.isEmpty(),
            issues = issues,
            sharpQuestion = question,
            suggestedExpectedMin = adjustedMin,
        )
    }

    /**
     * Dynamically shifts remaining planned/rescheduled blocks forward from `anchorMin` after a check-in.
     */
    fun replanRemainingBlocks(
        blocks: List<ScheduleBlockRow>,
        anchorMin: Int,
        gapMin: Int = 5,
        nowMs: Long = System.currentTimeMillis(),
    ): List<ScheduleBlockRow> {
        var cursor = anchorMin.coerceIn(0, 23 * 60)
        val fixed = blocks.filter {
            it.status == ScheduleBlockStatus.VERIFIED || it.status == ScheduleBlockStatus.ACTIVE
        }
        val movable = blocks.filter {
            it.status != ScheduleBlockStatus.VERIFIED && it.status != ScheduleBlockStatus.ACTIVE
        }.sortedBy { it.startMin }

        val updated = ArrayList<ScheduleBlockRow>(blocks.size)
        updated.addAll(fixed)
        for (b in movable) {
            val dur = (b.endMin - b.startMin).coerceIn(10, 90)
            if (b.startMin >= cursor) {
                updated.add(b)
                cursor = (b.endMin + gapMin).coerceAtMost(23 * 60 + 50)
            } else {
                val newStart = cursor.coerceAtMost(23 * 60 + 40)
                val newEnd = (newStart + dur).coerceAtMost(23 * 60 + 59)
                updated.add(
                    b.copy(
                        startMin = newStart,
                        endMin = newEnd,
                        status = ScheduleBlockStatus.RESCHEDULED,
                        updatedMs = nowMs,
                    ),
                )
                cursor = (newEnd + gapMin).coerceAtMost(23 * 60 + 50)
            }
        }
        return updated.sortedBy { it.startMin }
    }

    fun buildDynamicSceneTemplate(
        kind: String,
        dayKey: String,
        dayMode: DayModeSnapshot,
        openBlocks: List<ScheduleBlockRow>,
        missedCount: Int,
        openEchoes: List<EchoQueueItem>,
        policy: RuntimePolicyConfig,
    ): DynamicSceneTemplate {
        val topEcho = openEchoes.firstOrNull()?.correctionRule?.take(42).orEmpty()
        val firstOpen = openBlocks.firstOrNull()?.title?.take(28).orEmpty()
        val blockMin = policy.defaultBlockMin
        return when (kind) {
            "morning" -> DynamicSceneTemplate(
                kind = "morning",
                title = "$dayKey · 早间 90s 定锚（${dayMode.modeLabel}）",
                subtitle = if (topEcho.isNotBlank()) "回响提醒：$topEcho" else "今日待推进 ${openBlocks.size} 块 · 积压未完 $missedCount 块",
                checklist = listOf(
                    "确认今日唯一必成首块：${firstOpen.ifBlank { "先建 1 个 20m 具体块" }}",
                    if (topEcho.isNotBlank()) "消化昨日回响：$topEcho" else "写 1 条今天最可能打断你的干扰与防法",
                    "立刻一键拉起对应学习工具开跑 ${minOf(blockMin, 20)}m",
                ),
                suggestedActionLabel = "完成早间定锚并拉起首块",
                suggestedMinutes = minOf(blockMin, 20),
            )
            "backlog" -> DynamicSceneTemplate(
                kind = "backlog",
                title = "积压清理（当前 $missedCount 块未完）",
                subtitle = "砍掉低价值拖延项，只留 1 个最小物理动作清淤",
                checklist = listOf(
                    "把超 2 天未动的块二选一：砍掉归档 或 压成 15m 起手",
                    "对照历史耗时，重排剩余 ${openBlocks.size} 个时段",
                    "从最容易拿反馈的 1 块立刻开跑",
                ),
                suggestedActionLabel = "动态重排今日时段",
                suggestedMinutes = 15,
            )
            "drill" -> DynamicSceneTemplate(
                kind = "drill",
                title = "认知挑刺 · ${dayMode.windowLabel}训练块",
                subtitle = "不背死题：选定判断后直接迎战变条件反问，修正自动入回响队列",
                checklist = listOf(
                    "第 1 拍：圈出硬约束并排除直觉噪声",
                    "第 2 拍：回答变条件反事实挑刺（≥6字）",
                    "第 3 拍：沉淀 1 条可复用规则进回响队列",
                ),
                suggestedActionLabel = "进入链式认知挑刺",
                suggestedMinutes = 10,
            )
            else -> DynamicSceneTemplate(
                kind = "evening",
                title = "$dayKey · 晚间 2m 预测—实际对比反思",
                subtitle = "已积压 $missedCount 块 · 把今天最意外的偏离变成明日自动修正",
                checklist = listOf(
                    "对比今日预计耗时 vs 实际完成（1 句说出最大偏离）",
                    "写下明早睁眼第 1 个 10 分钟物理动作（自动灌入明日首屏票根）",
                    "自动蒸馏今日日志与回响进本地 Obsidian 目录",
                ),
                suggestedActionLabel = "提交晚间对比并触发自迭代",
                suggestedMinutes = 5,
            )
        }
    }
}
