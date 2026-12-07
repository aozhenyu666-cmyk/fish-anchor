package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

enum class VerdictSeverity(val label: String) {
    IN_SESSION_GREEN("锁机进行中"),
    LOCKDOWN_RED("红牌裁决"),
    SETTLE_INDIGO("晚间封账"),
    ACTION_AMBER("主流程裁决"),
}

enum class VerdictPrimaryAction {
    RESUME_ACTIVE_LOCK,
    OPEN_EVENING_SETTLE,
    ENTER_LOCK_15M,
    ENTER_LOCK_45M,
    CONSUME_AI_PUSH,
    START_REAL_TASK_LOCK,
}

data class VerdictContext(
    val hourOfDay: Int,
    val activeMicroBlockRemainingMin: Int = 0,
    val activeMicroBlockLabel: String = "",
    val activeBreakRemainingMin: Int = 0,
    val todayCoreMin: Int = 0,
    val todayGreyMin: Int = 0,
    val todayEntMin: Int = 0,
    val breakBankMin: Int = 0,
    val unansweredStreak: Int = 0,
    val hasUrgentRealTask24h: Boolean = false,
    val urgentRealTaskTitle: String = "",
    val campaignTask3d: String = "",
    val tomorrowFirstStep: String = "",
    val eveningSettledToday: Boolean = false,
    val queuedAiPushCount: Int = 0,
)

data class ActiveVerdict(
    val severity: VerdictSeverity,
    val badge: String,
    val headline: String,
    val spokenScript: String,
    val evidenceLine: String,
    val primaryAction: VerdictPrimaryAction,
    val primaryButtonLabel: String,
    val recommendedLockMin: Int,
    val autoFreezeEntertainment: Boolean,
)

/**
 * Pure JVM opening-verdict decision engine:
 * Speaks bluntly on app entry / manual trigger, evaluates live telemetry & escapes,
 * and emits an immediate enforceable action into FocusLockActivity or Settlement.
 */
object ActiveVerdictEngine {
    fun judge(ctx: VerdictContext): ActiveVerdict {
        val streakPart = if (ctx.unansweredStreak > 0) " · 连逃 ${ctx.unansweredStreak}" else ""
        val evidenceLine =
            "今日正事 ${ctx.todayCoreMin}m · 灰区 ${ctx.todayGreyMin}m · 娱乐 ${ctx.todayEntMin}m · 放风余 ${ctx.breakBankMin}m$streakPart"
        val anchorTask = ctx.tomorrowFirstStep.ifBlank { ctx.campaignTask3d }.ifBlank { "当前主战役" }

        return when {
            ctx.activeMicroBlockRemainingMin > 0 -> {
                val label = ctx.activeMicroBlockLabel.ifBlank { anchorTask }
                ActiveVerdict(
                    severity = VerdictSeverity.IN_SESSION_GREEN,
                    badge = "● 专注锁机进行中 · 剩 ${ctx.activeMicroBlockRemainingMin} 分钟",
                    headline = "当前「$label」仍在锁机守卫中，请回到锁机页完成倒计时。",
                    spokenScript = "当前专注锁机还在运行，还剩${ctx.activeMicroBlockRemainingMin}分钟，目标是$label。别切走闲逛，立刻回到锁机页做完它。",
                    evidenceLine = evidenceLine,
                    primaryAction = VerdictPrimaryAction.RESUME_ACTIVE_LOCK,
                    primaryButtonLabel = "🔒 回到锁机页（剩 ${ctx.activeMicroBlockRemainingMin}m）",
                    recommendedLockMin = ctx.activeMicroBlockRemainingMin,
                    autoFreezeEntertainment = false,
                )
            }

            ctx.hourOfDay >= 21 && !ctx.eveningSettledToday -> ActiveVerdict(
                severity = VerdictSeverity.SETTLE_INDIGO,
                badge = "● 21:00+ 晚间封账裁决",
                headline = "今日只剩收口：用 30 秒封账，把明早第 1 个 15 分钟物理起手锁死。",
                spokenScript = "现在已经晚上${ctx.hourOfDay}点了，今天还没封账。用30秒核对今天用时，顺便把明天早上第一个15分钟起手动作锁死。",
                evidenceLine = evidenceLine,
                primaryAction = VerdictPrimaryAction.OPEN_EVENING_SETTLE,
                primaryButtonLabel = "🌙 立即晚间封账（30秒）",
                recommendedLockMin = 0,
                autoFreezeEntertainment = false,
            )

            ctx.unansweredStreak >= 2 || ctx.todayEntMin >= 20 || ctx.todayGreyMin >= 35 -> {
                val leakReason = when {
                    ctx.unansweredStreak >= 2 -> "已连续逃避 ${ctx.unansweredStreak} 次弹窗"
                    ctx.todayEntMin >= 20 -> "今日娱乐已消耗 ${ctx.todayEntMin} 分钟"
                    else -> "今日灰区漂移已达 ${ctx.todayGreyMin} 分钟"
                }
                ActiveVerdict(
                    severity = VerdictSeverity.LOCKDOWN_RED,
                    badge = "● 红牌截停 · 自动冻黑名单",
                    headline = "亮红牌：$leakReason。现在冻结娱乐黑名单，立刻进 15 分钟破冰锁机。",
                    spokenScript = "注意，亮红牌了。你$leakReason，再拖下去今天基本报废。我现在直接切入15分钟锁机并冻结娱乐软件，只做$anchorTask。",
                    evidenceLine = evidenceLine,
                    primaryAction = VerdictPrimaryAction.ENTER_LOCK_15M,
                    primaryButtonLabel = "🔒 执行红牌裁决 · 锁机 15 分钟",
                    recommendedLockMin = 15,
                    autoFreezeEntertainment = true,
                )
            }

            ctx.queuedAiPushCount > 0 -> ActiveVerdict(
                severity = VerdictSeverity.ACTION_AMBER,
                badge = "● 有 ${ctx.queuedAiPushCount} 张外脑待接卡片",
                headline = "Gemini 或电脑端给你留了 ${ctx.queuedAiPushCount} 张定制推面，先接住再开锁机局。",
                spokenScript = "你还有${ctx.queuedAiPushCount}张来自外脑或电脑端的定制推面没处理，先花20秒接住卡片，再直接转入专注锁机。",
                evidenceLine = evidenceLine,
                primaryAction = VerdictPrimaryAction.CONSUME_AI_PUSH,
                primaryButtonLabel = "✨ 先接住定制推面（${ctx.queuedAiPushCount} 张）",
                recommendedLockMin = 15,
                autoFreezeEntertainment = false,
            )

            ctx.hasUrgentRealTask24h -> {
                val realName = ctx.urgentRealTaskTitle.ifBlank { "24h 紧急现实事务" }
                ActiveVerdict(
                    severity = VerdictSeverity.ACTION_AMBER,
                    badge = "● 24h 现实事务防爆雷裁决",
                    headline = "先解决 24 小时内死线「$realName」，锁机 15 分钟把 2 分钟起手动作做完。",
                    spokenScript = "先清现实死线：$realName 已经进入24小时窗口了。现在锁机15分钟，先把第一步物理动作解决掉，不留后患。",
                    evidenceLine = evidenceLine,
                    primaryAction = VerdictPrimaryAction.START_REAL_TASK_LOCK,
                    primaryButtonLabel = "🔒 锁机 15m 解决现实死线",
                    recommendedLockMin = 15,
                    autoFreezeEntertainment = true,
                )
            }

            ctx.todayCoreMin < 20 -> ActiveVerdict(
                severity = VerdictSeverity.ACTION_AMBER,
                badge = "● 破冰起手裁决",
                headline = "今日正事仅 ${ctx.todayCoreMin}m，先锁机 15 分钟啃「$anchorTask」，赢下 +5m 放风存款。",
                spokenScript = "今天正事才${ctx.todayCoreMin}分钟，还没进入状态。别看手机了，先开15分钟破冰锁机，直接做$anchorTask。",
                evidenceLine = evidenceLine,
                primaryAction = VerdictPrimaryAction.ENTER_LOCK_15M,
                primaryButtonLabel = "🔒 开启 15 分钟破冰锁机",
                recommendedLockMin = 15,
                autoFreezeEntertainment = true,
            )

            else -> ActiveVerdict(
                severity = VerdictSeverity.ACTION_AMBER,
                badge = "● 深度推进裁决",
                headline = "状态在线（今日已投 ${ctx.todayCoreMin}m），直接进 45 分钟深度锁机局（每 10m 验收）。",
                spokenScript = "今天状态不错，正事已经投入${ctx.todayCoreMin}分钟。趁热打铁，开启45分钟深度锁机局，目标$anchorTask，每10分钟验收一次，完工奖15分钟放风。",
                evidenceLine = evidenceLine,
                primaryAction = VerdictPrimaryAction.ENTER_LOCK_45M,
                primaryButtonLabel = "🔒 开启 45 分钟深度锁机局",
                recommendedLockMin = 45,
                autoFreezeEntertainment = true,
            )
        }
    }
}
