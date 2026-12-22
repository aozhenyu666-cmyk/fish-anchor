package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextPrefs

/**
 * Distilled 5-scenario Gemini Live Trigger Packet Engine.
 * Removes legacy assumptions about phone Gemini calling PC MCP tools directly.
 */
enum class GeminiTriggerScenario(
    val code: String, val label: String, val shortTag: String,
) {
    FIXED_PLAN_IGNITE("fixed_plan_ignite", "固定计划点火", "点火"),
    STUCK_UNBLOCK("stuck_unblock", "卡壳拆骨", "拆骨"),
    SCREEN_SHARE_STUDY("screen_share_study", "共享屏伴学", "伴学"),
    BOSS_MISTAKE_DRILL("boss_mistake_drill", "Boss 错题炼题", "炼题"),
    EVENING_RECONCILE("evening_reconcile", "晚间对账收口", "收口"),
    ;

    companion object {
        fun fromCode(raw: String?): GeminiTriggerScenario = when (raw?.trim()?.uppercase()) {
            "IGNITE", "FIXED_PLAN_IGNITE", "MORNING_OPEN" -> FIXED_PLAN_IGNITE
            "DESK_PEN", "STUCK_UNBLOCK", "THINKING_WARGAME" -> STUCK_UNBLOCK
            "GREY_SCREEN", "SCREEN_SHARE_STUDY", "OUTDOOR_VOICE" -> SCREEN_SHARE_STUDY
            "BOSS_MISTAKE_DRILL", "MISTAKE_DRILL" -> BOSS_MISTAKE_DRILL
            "WRAP_UP", "EVENING_RECONCILE", "EVENING_VERDICT" -> EVENING_RECONCILE
            else -> FIXED_PLAN_IGNITE
        }
    }
}

data class GeminiTriggerContext(
    val dayKey: String, val mainlineTitle: String, val nextStepBookmark: String, val durationMin: Int = 15,
    val dueFsrsHint: String = "", val livingMemorySnippet: String = "", val noteSnippet: String = "", val todayStudyMin: Int = 0,
    val todayEntMin: Int = 0, val breakBankMin: Int = 0, val extraDraft: String = "",
)

object GeminiTriggerPacketEngine {
    fun buildPacket(scenario: GeminiTriggerScenario, ctx: GeminiTriggerContext): String = buildString {
        appendLine("【伴生·${scenario.label} (${ctx.dayKey})】")
        appendLine("主线：${ctx.mainlineTitle.ifBlank { "找工作" }}（${ctx.durationMin}m）")
        if (ctx.nextStepBookmark.isNotBlank()) appendLine("停手书签：${ctx.nextStepBookmark.take(90)}")
        if (ctx.dueFsrsHint.isNotBlank()) appendLine("到期盲区：${ctx.dueFsrsHint.take(90)}")
        if (ctx.noteSnippet.isNotBlank()) appendLine("关联摘要：${ctx.noteSnippet.take(120)}")
        if (ctx.livingMemorySnippet.isNotBlank()) {
            appendLine("活记忆：")
            appendLine(ctx.livingMemorySnippet.lines().take(12).joinToString("\n"))
        }
        appendLine("今日客观：学习 ${ctx.todayStudyMin}m · 娱乐 ${ctx.todayEntMin}m · 积分 ${ctx.breakBankMin}/${NextPrefs.BANK_MAX_MIN}")
        if (ctx.extraDraft.isNotBlank()) appendLine("现场补充：${ctx.extraDraft.take(160)}")
        appendLine()
        append(
            when (scenario) {
                GeminiTriggerScenario.FIXED_PLAN_IGNITE ->
                    "规则：不念鸡汤。先问我 1 个最易动手的 2 分钟动作，回复 ≤2 句，逼我立刻打开目标工具落桌。"
                GeminiTriggerScenario.STUCK_UNBLOCK ->
                    "规则：用六牌单发乒乓带我破卡点（1精简/2预判/3联想/4提问/5建网/6回想）。每次只问 1 句并戳 1 个漏洞，3 轮内催我写下丑陋初稿。"
                GeminiTriggerScenario.SCREEN_SHARE_STUDY ->
                    "规则：盯住我共享的画面或草图。如果我停在推荐流/评论区超 10 秒立刻点醒退出；针对当前内容每次只追问 1 个关键依据。"
                GeminiTriggerScenario.BOSS_MISTAKE_DRILL ->
                    "规则：扮演严肃面试官或阅卷 Boss，就我的薄弱点连出 2 刀反例追问，不许顺着敷衍；最后给 1 句可复用的避坑口诀。"
                GeminiTriggerScenario.EVENING_RECONCILE ->
                    "规则：对照今日客观用时帮我收口：压出 1 句今日真实收获、1 条明早坐下立刻能干的首步书签，方便我 22:00 完成图文日记打卡。"
            },
        )
    }.trim().take(2200)
}
