package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Pure JVM Obsidian 4-Department + Session Handoff Database Engine (V21.2):
 * Mirrors and upgrades the user's familiar Chinese vault layout (`汇报/谋划思考`、`汇报/统筹规划`、`汇报/信息收集`、`汇报/行为管理`、
 * `会话交接/最新交接卡`、`错题与题库/错题本汇总`) and emits a compact <=260-char handoff header for every Gemini dispatch.
 */
data class ObsidianDatabaseSnapshot(
    val day: String,
    val updatedIso: String,
    val campaignName: String,
    val parentGoal: String,
    val deadlineDate: String,
    val task3dTitle: String,
    val tomorrowFirstStep: String,
    val energyModeLabel: String,
    val weekOneThing: String,
    val focusAnchor12: String,
    val studyMin: Int,
    val aiMin: Int,
    val greyMin: Int,
    val entMin: Int,
    val liveMin: Int,
    val verifiedSlots: Int,
    val targetSlots: Int,
    val breakBankMin: Int,
    val starSummaries: List<String>,
    val openSlices: List<String>,
    val urgentRealTasks: List<String>,
    val fragments: List<String>,
    val recentDecisions: List<String>,
    val strategyNotes: List<String>,
    val mistakeItems: List<String>,
    val pcSummaryLine: String = "",
)

data class ObsidianDatabaseFile(
    val subDirs: List<String>,
    val fileName: String,
    val markdown: String,
)

object ObsidianVaultDatabaseEngine {

    fun buildVaultDatabaseFiles(s: ObsidianDatabaseSnapshot): List<ObsidianDatabaseFile> = listOf(
        ObsidianDatabaseFile(
            subDirs = listOf("语锚数据库", "汇报"),
            fileName = "谋划思考.md",
            markdown = buildStrategyThinkingMd(s),
        ),
        ObsidianDatabaseFile(
            subDirs = listOf("语锚数据库", "汇报"),
            fileName = "统筹规划.md",
            markdown = buildOverallPlanningMd(s),
        ),
        ObsidianDatabaseFile(
            subDirs = listOf("语锚数据库", "汇报"),
            fileName = "信息收集.md",
            markdown = buildInfoCollectionMd(s),
        ),
        ObsidianDatabaseFile(
            subDirs = listOf("语锚数据库", "汇报"),
            fileName = "行为管理.md",
            markdown = buildBehaviorMgmtMd(s),
        ),
        ObsidianDatabaseFile(
            subDirs = listOf("语锚数据库", "会话交接"),
            fileName = "最新交接卡.md",
            markdown = buildSessionHandoffMd(s),
        ),
        ObsidianDatabaseFile(
            subDirs = listOf("语锚数据库", "错题与题库"),
            fileName = "错题本汇总.md",
            markdown = buildMistakeSummaryMd(s),
        ),
    )

    fun buildCompactGeminiHandoffPrefix(s: ObsidianDatabaseSnapshot): String {
        val dec = s.recentDecisions.take(2).joinToString("；").ifBlank { "今日首轮" }.take(60)
        val urgent = s.urgentRealTasks.firstOrNull()?.take(36).orEmpty().ifBlank { "无" }
        val mistake = s.mistakeItems.firstOrNull()?.take(36).orEmpty().ifBlank { "无" }
        return "[交接库|${s.campaignName.take(12)}·本周:${s.weekOneThing.ifBlank { s.focusAnchor12 }.take(14)}] " +
            "上轮拍板:$dec｜最急72h:$urgent｜重点错题:$mistake"
    }

    private fun buildStrategyThinkingMd(s: ObsidianDatabaseSnapshot): String {
        val stars = if (s.starSummaries.isEmpty()) "- 暂无星图节点" else s.starSummaries.joinToString("\n") { "- $it" }
        val decs = if (s.recentDecisions.isEmpty()) "- 今日暂无外部决策沉淀" else s.recentDecisions.joinToString("\n") { "- $it" }
        val notes = if (s.strategyNotes.isEmpty()) "- 暂无新增谋划/复盘笔记" else s.strategyNotes.joinToString("\n") { "- $it" }
        return """
---
title: "汇报 · 谋划思考"
category: department-strategy
status: live_sync
updated: "${s.updatedIso}"
tags: [语锚数据库, 汇报, 谋划思考, 万世铭]
---

# 谋划思考部 · 长期战役与万世铭进度

- **主战役**：${s.campaignName}（目标日期 `${s.deadlineDate}`）
- **长期北极星**：${s.parentGoal}
- **近期 3 日硬仗**：${s.task3dTitle.ifBlank { "待定" }}

## 万世铭长周期节点
$stars

## 近期外脑拍板记录
$decs

## 谋划思考与工作室沉淀
$notes
        """.trim() + "\n"
    }

    private fun buildOverallPlanningMd(s: ObsidianDatabaseSnapshot): String {
        val slices = if (s.openSlices.isEmpty()) "- 当前无待跑切片（可直接让 Gemini 推 3 块 15m）" else s.openSlices.joinToString("\n") { "- [ ] $it" }
        return """
---
title: "汇报 · 统筹规划"
category: department-plan
status: live_sync
updated: "${s.updatedIso}"
tags: [语锚数据库, 汇报, 统筹规划]
---

# 统筹规划部 · 节奏与当前切片

- **今日逻辑日**：`${s.day}` · 精力档位 `${s.energyModeLabel}`
- **本周头等大事**：${s.weekOneThing.ifBlank { "待定" }}
- **此刻 12 字焦点**：`${s.focusAnchor12.ifBlank { "待定" }}`
- **明日默认第 1 步**：${s.tomorrowFirstStep.ifBlank { "待定" }}

## 当前待推进切片队列
$slices
        """.trim() + "\n"
    }

    private fun buildInfoCollectionMd(s: ObsidianDatabaseSnapshot): String {
        val urgent = if (s.urgentRealTasks.isEmpty()) "- 72h 现实硬死线已清空" else s.urgentRealTasks.joinToString("\n") { "- [ ] $it" }
        val frags = if (s.fragments.isEmpty()) "- 碎碎念收集箱已清空" else s.fragments.joinToString("\n") { "- $it" }
        return """
---
title: "汇报 · 信息收集"
category: department-inbox
status: live_sync
updated: "${s.updatedIso}"
tags: [语锚数据库, 汇报, 信息收集, 72h排雷]
---

# 信息收集部 · 72h 现实排雷与碎碎念

## 未结 72h 现实硬死线
$urgent

## 待清淤碎碎念 / 一手情报
$frags
        """.trim() + "\n"
    }

    private fun buildBehaviorMgmtMd(s: ObsidianDatabaseSnapshot): String {
        val pcLine = if (s.pcSummaryLine.isNotBlank()) "\n- **电脑端合账**：${s.pcSummaryLine}" else ""
        return """
---
title: "汇报 · 行为管理"
category: department-behavior
status: live_sync
updated: "${s.updatedIso}"
tags: [语锚数据库, 汇报, 行为管理]
---

# 行为管理部 · 客观 4 栏用时与防线账本 (${s.day})

- **有效学习**：`${s.studyMin}m`
- **Gemini 共脑**：`${s.aiMin}m`（Live 伴航 `${s.liveMin}m`）
- **灰区漏电**：`${s.greyMin}m`
- **红区娱乐**：`${s.entMin}m`
- **验收与放风金库**：已完成 `${s.verifiedSlots}/${s.targetSlots}` 槽 · 放风余 `${s.breakBankMin}m`$pcLine
        """.trim() + "\n"
    }

    private fun buildSessionHandoffMd(s: ObsidianDatabaseSnapshot): String {
        val slices = s.openSlices.take(3).joinToString(" → ").ifBlank { "暂无待跑切片" }
        val urgent = s.urgentRealTasks.take(2).joinToString("；").ifBlank { "暂无" }
        val decs = s.recentDecisions.take(3).joinToString("\n") { "- $it" }.ifBlank { "- 暂无" }
        return """
---
title: "会话交接 · 最新外脑接力卡"
category: session-handoff
status: live_sync
updated: "${s.updatedIso}"
tags: [语锚数据库, 会话交接, Gemini连续性]
---

# 最新会话交接卡（发给 Gemini 前自动携带）

- **时间与主线**：`${s.updatedIso}` ｜ 主战役「${s.campaignName}」｜ 焦点 `${s.focusAnchor12.ifBlank { "待定" }}`
- **今日客观实况**：学习 `${s.studyMin}m` · 娱乐 `${s.entMin}m` · Live `${s.liveMin}m` · 已验 `${s.verifiedSlots}/${s.targetSlots}` 槽 · 余额 `${s.breakBankMin}m`
- **当前接力队列**：$slices
- **72h 最急事务**：$urgent

## 最近拍板决定（防止对话碎片失忆）
$decs
        """.trim() + "\n"
    }

    private fun buildMistakeSummaryMd(s: ObsidianDatabaseSnapshot): String {
        val list = if (s.mistakeItems.isEmpty()) "- 暂无错题记录，可在语锚「题库与错题工坊」导入题库与错题。" else s.mistakeItems.joinToString("\n") { "- $it" }
        return """
---
title: "错题与题库 · 高频错题汇总"
category: mistake-bank
status: live_sync
updated: "${s.updatedIso}"
tags: [语锚数据库, 错题本]
---

# 本机高频错题汇总 (${s.day})

$list
        """.trim() + "\n"
    }
}
