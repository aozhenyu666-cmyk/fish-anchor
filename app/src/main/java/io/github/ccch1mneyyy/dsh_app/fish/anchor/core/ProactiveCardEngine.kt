package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import java.util.Calendar
import java.util.Random
import java.util.TimeZone

enum class ProactiveCardKind(val label: String) {
    DEBATE_CHALLENGE("辩论拆解"),
    USAGE_MIRROR("用时照妖镜"),
    SCHEDULE_COMMIT("微排程承诺"),
    QUIZ_FLASH("1题讲理突击"),
    RADAR_CHECK("72h 排雷核查"),
    REAL_TASK_PUSH("现实事务推进"),
    CHECKPOINT_10M("10m 短期目标验收"),
}

enum class PopupVisualArchetype(val label: String) {
    PULSE_STRIP_10M("极简局中脉冲底卡"),
    FLASHCARD_QUIZ("考编闪测答题卡"),
    TICKET_REAL_TASK("现实事务工单卡"),
    DASHBOARD_USAGE_MIRROR("用时照妖镜仪表盘"),
    EDITORIAL_DEBATE("苏格拉底辩论引号卡"),
    ANCHOR_SCHEDULE_RADAR("排程/72h雷达自查卡"),
}

data class ProactiveCard(
    val kind: ProactiveCardKind,
    val badge: String,
    val title: String,
    val body: String,
    val inputHint: String,
    val minChars: Int = 18,
    val quizQuestion: OfflineSeedBank.SeedQuestion? = null,
    val realTask: RealWorldTaskRow? = null,
)

/**
 * Pure JVM-testable randomized proactive card deck & schedule policy:
 * - Rotates randomly across 5 diverse cognitive/accountability cards so user never goes visually numb.
 * - Schedules within loose daytime hours (`proactive_active_start_hour`..`proactive_active_end_hour`),
 *   keeping gaps between `proactive_min_gap_min` and `proactive_max_gap_min`, while suppressing during
 *   active micro-blocks or temporary approved breaks.
 */
object ProactiveCardEngine {
    val RANDOM_POOL: List<ProactiveCardKind> =
        ProactiveCardKind.entries.filterNot { it == ProactiveCardKind.CHECKPOINT_10M }

    fun visualArchetypeFor(kind: ProactiveCardKind): PopupVisualArchetype = when (kind) {
        ProactiveCardKind.CHECKPOINT_10M -> PopupVisualArchetype.PULSE_STRIP_10M
        ProactiveCardKind.QUIZ_FLASH -> PopupVisualArchetype.FLASHCARD_QUIZ
        ProactiveCardKind.REAL_TASK_PUSH -> PopupVisualArchetype.TICKET_REAL_TASK
        ProactiveCardKind.USAGE_MIRROR -> PopupVisualArchetype.DASHBOARD_USAGE_MIRROR
        ProactiveCardKind.DEBATE_CHALLENGE -> PopupVisualArchetype.EDITORIAL_DEBATE
        ProactiveCardKind.SCHEDULE_COMMIT, ProactiveCardKind.RADAR_CHECK -> PopupVisualArchetype.ANCHOR_SCHEDULE_RADAR
    }

    private val DEBATE_PROMPTS: List<Pair<String, String>> = listOf(
        "反例攻击测试" to "选一个你今天刚看的题型/知识点：如果把题干里【时间范围、单位或主体前提】改动一个条件，原来的解法会在哪一步直接失效？请写出前提变化与结果偏转。",
        "5分钟大白话费曼验收" to "假设面前坐着完全不懂行测/编程的外行朋友，用【因为…但是…所以核心关键在于…】三句话讲清楚你最近卡壳的一个机制，禁止丢术语。",
        "识别伪懂幻觉" to "刚才做的材料或网课里，哪一个地方你第一反应觉得“我好像懂了”，但让你现在闭眼重做一遍可能卡住？写出那个卡死节点与防坑口诀。",
        "机会成本审视" to "过去 1 小时里，你的真实投入离今日 6.5h 总盘还有差距吗？如果接下来只有 1 个 20m 微块，做哪件事边际提分/求职收益最高，放弃哪件低价值杂念？",
        "第一性原理排查" to "别只背二级结论！挑一道近期错题：它的底层最原始定义或等量关系是什么？列出【如果直接用原始等式】vs【容易误套的二级公式】的区别。",
        "IF-THEN 行为触发器制定" to "针对你最容易发呆/摸鱼的时刻（如 16:00 犯困或买菜路上），给自己定一条极具体的触发规则：IF【遇到什么信号】，THEN【2分钟内做什么物理动作】。",
    )

    fun pickRandomCard(
        rollSeed: Int,
        campaignName: String,
        task3d: String,
        doneUnits: Int,
        targetUnits: Int,
        unitLabel: String,
        nearestDeadline: String,
        tomorrowFirstStep: String,
        todaySummary: DailyUsageSummary?,
        dailyTargetMin: Int,
        recentMistakeTips: List<String>,
        unresolvedFragments: List<String>,
        quizQuestion: OfflineSeedBank.SeedQuestion?,
        urgentRealTask: RealWorldTaskRow? = null,
        nowWallMs: Long = System.currentTimeMillis(),
        forceKind: ProactiveCardKind? = null,
        sessionGoal: String = "",
        checkpointIndex: Int = 1,
    ): ProactiveCard {
        val kinds = RANDOM_POOL
        val startIdx = ((rollSeed % kinds.size) + kinds.size) % kinds.size
        val candidate = when {
            forceKind != null -> forceKind
            urgentRealTask != null && urgentRealTask.dueWallMs <= nowWallMs + 24 * 3600_000L && (rollSeed and 1) == 0 ->
                ProactiveCardKind.REAL_TASK_PUSH
            else -> kinds[startIdx]
        }
        val chosenKind = when {
            candidate == ProactiveCardKind.QUIZ_FLASH && quizQuestion == null -> ProactiveCardKind.DEBATE_CHALLENGE
            candidate == ProactiveCardKind.REAL_TASK_PUSH && urgentRealTask == null -> ProactiveCardKind.RADAR_CHECK
            else -> candidate
        }

        return when (chosenKind) {
            ProactiveCardKind.DEBATE_CHALLENGE -> {
                val (promptTitle, promptBody) = DEBATE_PROMPTS[((rollSeed ushr 1) % DEBATE_PROMPTS.size + DEBATE_PROMPTS.size) % DEBATE_PROMPTS.size]
                val tipHint = recentMistakeTips.firstOrNull()?.let { "\n\n【可结合近期错因复盘】$it" }.orEmpty()
                ProactiveCard(
                    kind = ProactiveCardKind.DEBATE_CHALLENGE,
                    badge = "随机突击 · 思维辩论",
                    title = promptTitle,
                    body = "$promptBody$tipHint",
                    inputHint = "写出完整推理链（含前提/对比/具体例，禁写“粗心了/差不多”等空话，≥18字）",
                    minChars = 18,
                )
            }
            ProactiveCardKind.USAGE_MIRROR -> {
                val sum = todaySummary
                val body = if (sum != null) {
                    val gap = (dailyTargetMin - sum.coreInvestedMin).coerceAtLeast(0)
                    """
                    今日客观账本摊牌（距今日 ${dailyTargetMin}m 宽松目标还差 ${gap}m）：
                    • 正事投入：${sum.studyMin}m ｜ AI共脑：${sum.aiMin}m（最长连续块 ${sum.longestStudyBlockMin}m）
                    • 微信+浏览器灰区：${sum.effectiveGreyZoneMin}m ｜ 纯娱乐：${sum.entertainmentMin}m
                    • 解锁手机：${sum.unlockCount} 次 ｜ 切屏：${sum.appSwitchCount} 次
                    
                    【必须回答】面对这组实测数字，解释一下刚才这 1 小时注意力到底流向了哪里？接下来 15m 怎么扭转？
                    """.trimIndent()
                } else {
                    "今日尚缺使用统计数据（或正处于线下无屏推进中）。请写明：过去 45 分钟你在现实里具体推进了哪一页/哪件事？下一步打算接哪个 15m 动作？"
                }
                ProactiveCard(
                    kind = ProactiveCardKind.USAGE_MIRROR,
                    badge = "随机突击 · 用时照妖镜",
                    title = "手机真实用时与切屏审计",
                    body = body,
                    inputHint = "用事实对照用时回答：刚才卡在哪/漏电在哪 + 下个15m精确动作（≥18字）",
                    minChars = 18,
                )
            }
            ProactiveCardKind.SCHEDULE_COMMIT -> {
                ProactiveCard(
                    kind = ProactiveCardKind.SCHEDULE_COMMIT,
                    badge = "随机突击 · 阶段排程交底",
                    title = "此刻与下一微块微排程锁定",
                    body = "当前战役「$campaignName」（$doneUnits/$targetUnits$unitLabel）\n3日死任务：${task3d.ifBlank { "待定" }}\n原定起手：${tomorrowFirstStep.ifBlank { "待定" }}\n\n【日程提交要求】禁止写大而空的规划！写出你【接下来 20 分钟 + 今晚】各自精确到页码/集数/岗位的物理动作，以及最可能打断你的阻碍怎么防：",
                    inputHint = "例如：先开20m哨做资料分析P18前5题并写错因，因为今晚做饭所以求职延至明早…",
                    minChars = 18,
                )
            }
            ProactiveCardKind.QUIZ_FLASH -> {
                val q = quizQuestion!!
                ProactiveCard(
                    kind = ProactiveCardKind.QUIZ_FLASH,
                    badge = "随机突击 · 1题讲理突检 (${q.topic})",
                    title = "不能只蒙字母：选对并讲清排除理由",
                    body = q.stem,
                    inputHint = "选完选项后，用一句话写清【为什么选它 + 哪个干扰项错在哪】（≥14字）",
                    minChars = 14,
                    quizQuestion = q,
                )
            }
            ProactiveCardKind.RADAR_CHECK -> {
                val fragStr = if (unresolvedFragments.isEmpty()) "当前无积压碎片" else unresolvedFragments.take(3).joinToString("；")
                ProactiveCard(
                    kind = ProactiveCardKind.RADAR_CHECK,
                    badge = "随机突击 · 72h 防爆雷核查",
                    title = "信息盲区与现实死线扫描",
                    body = "当前登记 72h 死线：${nearestDeadline.ifBlank { "暂无" }}\n未结碎片：$fragStr\n\n【排雷必答】检查未来 72 小时内是否有【考务报名/准考证/简历回复/父母就医与缴费/买菜做饭】被你含糊拖着？写明核实结论与明确时间节点：",
                    inputHint = "写清至少 1 项 72h 节点状态（因为/截止时间/下一步物理动作，≥16字）",
                    minChars = 16,
                )
            }
            ProactiveCardKind.REAL_TASK_PUSH -> {
                val t = urgentRealTask!!
                val urgency = RealWorldTaskEngine.formatUrgencyTag(t, nowWallMs)
                val zombiePrefix = if (RealWorldTaskEngine.isThreeStrikeZombie(t)) {
                    "⚠️ 三次拖延摊牌：此事已推迟 ${t.deferCount} 次！要么立刻花 2 分钟做完起手动作，要么点击「战略放弃」彻底释放脑力，严禁继续挂着内耗。\n\n"
                } else ""
                ProactiveCard(
                    kind = ProactiveCardKind.REAL_TASK_PUSH,
                    badge = "现实事务推进 · $urgency（已拖 ${t.deferCount} 次）",
                    title = t.title,
                    body = "${zombiePrefix}• 预计节点：${t.dueLabel}\n• 建议 2 分钟最小物理起手：${t.firstStep}\n\n【现实防爆雷法则】面对生活杂务绝不靠“找个整块时间”。点下方「🚀 立刻干 2 分钟起手 + 开 15m 哨」直接动手，或写一句实证直接销账。",
                    inputHint = "写一句完成实证、或写此刻 2 分钟最小物理起手（≥6字即可）",
                    minChars = 6,
                    realTask = t,
                )
            }
            ProactiveCardKind.CHECKPOINT_10M -> {
                val safeIdx = checkpointIndex.coerceAtLeast(1)
                ProactiveCard(
                    kind = ProactiveCardKind.CHECKPOINT_10M,
                    badge = "45m专注局 · 第 $safeIdx 个 10m 验收",
                    title = "10分钟短期目标快速打点",
                    body = "本局 45m 目标：${sessionGoal.ifBlank { task3d.ifBlank { "当前任务" } }}\n\n【15秒防飘检验】过去 10 分钟你实际推进了哪一小步（具体题号/页码/段落/卡点）？不写长文，只报硬事实，马上继续下一段：",
                    inputHint = "例：刚盘完资料分析第2篇前4题，卡在基期比重公式（≥10字）",
                    minChars = 10,
                )
            }
        }
    }

    fun shouldSuppressPopup(
        nowWallMs: Long,
        microBlockEndWallMs: Long,
        tempBreakEndWallMs: Long,
        screenInteractive: Boolean,
        rules: Map<String, GovernanceRuleEntry>,
    ): Boolean {
        if (GovernanceRules.resolveInt(rules, GovernanceRules.KEY_PROACTIVE_ENABLED, 1) == 0) return true
        if (!screenInteractive) return true
        if (microBlockEndWallMs > nowWallMs) return true
        if (tempBreakEndWallMs > nowWallMs) return true
        val startH = GovernanceRules.resolveInt(rules, GovernanceRules.KEY_PROACTIVE_START_HOUR, 8).coerceIn(5, 12)
        val endH = GovernanceRules.resolveInt(rules, GovernanceRules.KEY_PROACTIVE_END_HOUR, 22).coerceIn(18, 23)
        val tz = TimeZone.getTimeZone("Asia/Shanghai")
        val hr = Calendar.getInstance(tz).apply { timeInMillis = nowWallMs }.get(Calendar.HOUR_OF_DAY)
        return hr !in startH until endH
    }

    fun computeNextPopupWallMs(
        nowWallMs: Long,
        rules: Map<String, GovernanceRuleEntry>,
        random: Random = Random(),
        overrideDelayMin: Int? = null,
    ): Long {
        val minGap = GovernanceRules.resolveInt(rules, GovernanceRules.KEY_PROACTIVE_MIN_GAP_MIN, 45).coerceIn(15, 180)
        val maxGap = GovernanceRules.resolveInt(rules, GovernanceRules.KEY_PROACTIVE_MAX_GAP_MIN, 85).coerceIn(minGap, 240)
        val startH = GovernanceRules.resolveInt(rules, GovernanceRules.KEY_PROACTIVE_START_HOUR, 8).coerceIn(5, 12)
        val endH = GovernanceRules.resolveInt(rules, GovernanceRules.KEY_PROACTIVE_END_HOUR, 22).coerceIn(startH + 1, 23)

        val gapMin = overrideDelayMin?.coerceIn(5, 120)
            ?: if (maxGap <= minGap) minGap else (minGap + random.nextInt(maxGap - minGap + 1))
        val candidateMs = nowWallMs + gapMin * 60_000L

        val tz = TimeZone.getTimeZone("Asia/Shanghai")
        val cal = Calendar.getInstance(tz).apply { timeInMillis = candidateMs }
        val hr = cal.get(Calendar.HOUR_OF_DAY)
        if (hr in startH until endH) return candidateMs

        // Roll cleanly to `startH` + 5..25m jitter on the appropriate day
        val jitterMin = 5 + random.nextInt(21)
        return Calendar.getInstance(tz).apply {
            timeInMillis = candidateMs
            if (hr >= endH) add(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, startH)
            set(Calendar.MINUTE, jitterMin)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
}
