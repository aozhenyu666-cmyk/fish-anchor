package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

enum class DispatchIntensityMode(
    val code: String,
    val label: String,
    val hint: String,
) {
    STRICT_FULLSCREEN(
        code = "strict_a",
        label = "A · 强调度全屏",
        hint = "每次进应用命中任务即弹全屏发令单",
    ),
    HYBRID_AB(
        code = "hybrid_ab",
        label = "AB · 智能双轨",
        hint = "首页置顶指挥栏常驻接管；红线/死线/晚间强弹发令单",
    ),
    GENTLE_BANNER(
        code = "gentle_b",
        label = "B · 温和指挥栏",
        hint = "仅首页置顶指挥栏 + 极端红线与晚间封账弹窗",
    ),
    ;

    companion object {
        fun fromCode(raw: String?): DispatchIntensityMode {
            val s = raw?.trim()?.lowercase().orEmpty()
            return when {
                s == "strict_a" || s == "a" || s.contains("严格") || s.contains("全屏") -> STRICT_FULLSCREEN
                s == "gentle_b" || s == "b" || s.contains("温和") -> GENTLE_BANNER
                else -> HYBRID_AB
            }
        }
    }
}

enum class TimeSlotTrack(val code: String, val label: String) {
    CAMPAIGN_SPRINT("campaign", "主战役攻坚"),
    MIDDAY_BUFFER("buffer", "午间低打扰缓冲"),
    MIXED_REVIEW_REAL("mixed", "战役+错题复习+杂务"),
    EVENING_CLEANUP("cleanup", "碎片清淤+补漏"),
    NIGHT_SETTLE("settle", "晚间封账锚定"),
    QUIET_SLEEP("quiet", "夜间护眼静默"),
    ;

    companion object {
        fun fromCode(raw: String?): TimeSlotTrack {
            val s = raw?.trim()?.lowercase().orEmpty()
            return when {
                s == "campaign" || s.contains("上午") || s.contains("攻坚") || s.contains("战役") -> CAMPAIGN_SPRINT
                s == "buffer" || s.contains("午休") || s.contains("缓冲") -> MIDDAY_BUFFER
                s == "cleanup" || s.contains("傍晚") || s.contains("清淤") || s.contains("碎片") -> EVENING_CLEANUP
                s == "settle" || s.contains("晚间") || s.contains("封账") -> NIGHT_SETTLE
                s == "quiet" || s.contains("睡") || s.contains("静默") -> QUIET_SLEEP
                else -> MIXED_REVIEW_REAL
            }
        }
    }
}

data class TimeSlotRule(
    val startHour: Int,
    val endHour: Int,
    val track: TimeSlotTrack,
    val label: String,
) {
    fun matchesHour(hour: Int): Boolean {
        val h = ((hour % 24) + 24) % 24
        val s = ((startHour % 24) + 24) % 24
        val e = ((endHour % 24) + 24) % 24
        if (s == e) return true
        return if (s < e) h in s until e else (h >= s || h < e)
    }
}

data class SchedulePolicy(
    val intensityMode: DispatchIntensityMode = DispatchIntensityMode.HYBRID_AB,
    val morningStart: Int = 8,
    val morningEnd: Int = 11,
    val afternoonStart: Int = 14,
    val afternoonEnd: Int = 17,
    val eveningSettleStart: Int = 21,
    val sleepStart: Int = 23,
    val ebbinghausEnabled: Boolean = true,
    val boostDeepTutorWhenOnline: Boolean = true,
    val allowGeminiOverride: Boolean = true,
) {
    fun normalized(): SchedulePolicy {
        val ms = morningStart.coerceIn(5, 11)
        val me = morningEnd.coerceIn(ms + 1, 13)
        val asH = afternoonStart.coerceIn(me, 17)
        val ae = afternoonEnd.coerceIn(asH + 1, 20)
        val es = eveningSettleStart.coerceIn(ae, 22)
        val ss = sleepStart.coerceIn(es + 1, 23)
        return copy(
            morningStart = ms,
            morningEnd = me,
            afternoonStart = asH,
            afternoonEnd = ae,
            eveningSettleStart = es,
            sleepStart = ss,
        )
    }

    fun resolveActiveSlot(hourOfDay: Int): TimeSlotRule {
        val p = normalized()
        val h = ((hourOfDay % 24) + 24) % 24
        return when {
            h in p.morningStart until p.morningEnd -> TimeSlotRule(
                p.morningStart,
                p.morningEnd,
                TimeSlotTrack.CAMPAIGN_SPRINT,
                "${"%02d".format(p.morningStart)}:00–${"%02d".format(p.morningEnd)}:00 上午攻坚轨",
            )
            h in p.morningEnd until p.afternoonStart -> TimeSlotRule(
                p.morningEnd,
                p.afternoonStart,
                TimeSlotTrack.MIDDAY_BUFFER,
                "${"%02d".format(p.morningEnd)}:00–${"%02d".format(p.afternoonStart)}:00 午间缓冲轨",
            )
            h in p.afternoonStart until p.afternoonEnd -> TimeSlotRule(
                p.afternoonStart,
                p.afternoonEnd,
                TimeSlotTrack.MIXED_REVIEW_REAL,
                "${"%02d".format(p.afternoonStart)}:00–${"%02d".format(p.afternoonEnd)}:00 午后交替轨",
            )
            h in p.afternoonEnd until p.eveningSettleStart -> TimeSlotRule(
                p.afternoonEnd,
                p.eveningSettleStart,
                TimeSlotTrack.EVENING_CLEANUP,
                "${"%02d".format(p.afternoonEnd)}:00–${"%02d".format(p.eveningSettleStart)}:00 傍晚清淤与补漏轨",
            )
            h in p.eveningSettleStart until p.sleepStart -> TimeSlotRule(
                p.eveningSettleStart,
                p.sleepStart,
                TimeSlotTrack.NIGHT_SETTLE,
                "${"%02d".format(p.eveningSettleStart)}:00–${"%02d".format(p.sleepStart)}:00 晚间封账轨",
            )
            else -> TimeSlotRule(
                p.sleepStart,
                p.morningStart,
                TimeSlotTrack.QUIET_SLEEP,
                "${"%02d".format(p.sleepStart)}:00–${"%02d".format(p.morningStart)}:00 夜间护眼静默",
            )
        }
    }

    companion object {
        fun encode(policy: SchedulePolicy): String {
            val p = policy.normalized()
            return AnchorJson.encode(
                linkedMapOf<String, Any?>(
                    "intensityMode" to p.intensityMode.code,
                    "morningStart" to p.morningStart,
                    "morningEnd" to p.morningEnd,
                    "afternoonStart" to p.afternoonStart,
                    "afternoonEnd" to p.afternoonEnd,
                    "eveningSettleStart" to p.eveningSettleStart,
                    "sleepStart" to p.sleepStart,
                    "ebbinghausEnabled" to p.ebbinghausEnabled,
                    "boostDeepTutorWhenOnline" to p.boostDeepTutorWhenOnline,
                    "allowGeminiOverride" to p.allowGeminiOverride,
                ),
            )
        }

        fun decode(json: String?): SchedulePolicy {
            if (json.isNullOrBlank()) return SchedulePolicy()
            val m = runCatching { AnchorJson.parse(json) as? Map<*, *> }.getOrNull() ?: return SchedulePolicy()
            return SchedulePolicy(
                intensityMode = DispatchIntensityMode.fromCode(m["intensityMode"] as? String),
                morningStart = (m["morningStart"] as? Number)?.toInt() ?: 8,
                morningEnd = (m["morningEnd"] as? Number)?.toInt() ?: 11,
                afternoonStart = (m["afternoonStart"] as? Number)?.toInt() ?: 14,
                afternoonEnd = (m["afternoonEnd"] as? Number)?.toInt() ?: 17,
                eveningSettleStart = (m["eveningSettleStart"] as? Number)?.toInt() ?: 21,
                sleepStart = (m["sleepStart"] as? Number)?.toInt() ?: 23,
                ebbinghausEnabled = (m["ebbinghausEnabled"] as? Boolean) ?: true,
                boostDeepTutorWhenOnline = (m["boostDeepTutorWhenOnline"] as? Boolean) ?: true,
                allowGeminiOverride = (m["allowGeminiOverride"] as? Boolean) ?: true,
            ).normalized()
        }
    }
}

data class CustomRecurringTask(
    val id: String,
    val title: String,
    val firstStep: String,
    val targetMin: Int = 15,
    val preferredTrack: TimeSlotTrack = TimeSlotTrack.MIXED_REVIEW_REAL,
    val targetAppPkg: String = "",
    val targetAppLabel: String = "",
    val enabled: Boolean = true,
    val lastCompletedDay: String = "",
)

data class DueReviewItem(
    val id: String,
    val bankName: String,
    val topic: String,
    val stemPreview: String,
    val wrongCount: Int,
    val lastSeenAt: Long,
    val overdueDays: Int,
    val isDeepTutorSync: Boolean,
)

data class StaleFragmentItem(
    val id: String,
    val title: String,
    val ageHours: Int,
)

enum class TaskSourceKind(val shortLabel: String) {
    ACTIVE_LOCK("在局锁机"),
    REDLINE_INTERCEPT("红线纠偏"),
    EVENING_SETTLE("晚间封账"),
    AI_EXTERNAL_QUEUE("外脑活卡片"),
    REAL_WORLD_URGENT("现实死线"),
    EBBINGHAUS_REVIEW("到期复习"),
    CUSTOM_RECURRING("固定任务源"),
    FRAGMENT_CLEANUP("碎片清淤"),
    CAMPAIGN_SLICE("主战役切片"),
}

enum class DispatchActionKind {
    RESUME_ACTIVE_LOCK,
    ENTER_FOCUS_LOCK,
    LAUNCH_QUIZ_REVIEW,
    OPEN_DEEPTUTOR_WEB,
    OPEN_CUSTOM_APP_LOCK,
    OPEN_GEMINI_BRIEF,
    OPEN_EVENING_SETTLE,
    CONSUME_AI_PUSH,
    RESOLVE_FRAGMENT,
}

data class AssembledTaskPackage(
    val id: String,
    val source: TaskSourceKind,
    val title: String,
    val firstStep: String,
    val recommendedMin: Int,
    val score: Int,
    val matchedRuleReason: String,
    val spokenScript: String,
    val actionKind: DispatchActionKind,
    val autoFreezeEntertainment: Boolean,
    val targetAppPkg: String = "",
    val targetRefId: String = "",
)

data class OrchestrationContext(
    val nowWallMs: Long,
    val todayKey: String,
    val hourOfDay: Int,
    val policy: SchedulePolicy,
    val rules: Map<String, GovernanceRuleEntry>,
    val energyMode: EnergyMode,
    val campaignName: String,
    val campaignTask3d: String,
    val tomorrowFirstStep: String,
    val activeMicroBlockRemainingMin: Int = 0,
    val activeMicroBlockLabel: String = "",
    val todayCoreMin: Int = 0,
    val todayGreyMin: Int = 0,
    val todayEntMin: Int = 0,
    val breakBankMin: Int = 0,
    val unansweredStreak: Int = 0,
    val eveningSettledToday: Boolean = false,
    val queuedAiPushCount: Int = 0,
    val queuedAiTopTitle: String = "",
    val urgentRealTasks: List<RealWorldTaskRow> = emptyList(),
    val dueReviews: List<DueReviewItem> = emptyList(),
    val customTasks: List<CustomRecurringTask> = emptyList(),
    val staleFragments: List<StaleFragmentItem> = emptyList(),
    val tailscaleOnline: Boolean = false,
)

data class OrchestrationPlan(
    val activeSlot: TimeSlotRule,
    val primaryTask: AssembledTaskPackage,
    val lowBatteryFallback: AssembledTaskPackage,
    val alternateTask: AssembledTaskPackage,
    val shouldForceFullscreenModal: Boolean,
    val evidenceLine: String,
)

/**
 * Pure JVM-testable rule-driven multi-source Task Orchestrator:
 * - Reads GovernanceRules, SchedulePolicy (time-slot tracks & intensity mode), EnergyMode,
 *   and 6 live task/memory sources (campaign, urgent real-world tasks, Ebbinghaus/DeepTutor reviews,
 *   custom recurring sources, stale 48h fragments, and AI queued pushes).
 * - Outputs a primary assembled mission, a zero-friction low-battery fallback, and an alternate track.
 */
object TaskOrchestratorEngine {

    fun isDueForEbbinghaus(
        wrongCount: Int,
        lastSeenAt: Long,
        nowWallMs: Long = System.currentTimeMillis(),
    ): Pair<Boolean, Int> {
        if (lastSeenAt <= 0L) {
            return (wrongCount > 0) to 1
        }
        val elapsedDays = ((nowWallMs - lastSeenAt).coerceAtLeast(0L) / 86_400_000L).toInt()
        val intervalDays = when {
            wrongCount >= 2 -> 1
            wrongCount == 1 -> 3
            else -> 7
        }
        return (elapsedDays >= intervalDays) to elapsedDays
    }

    fun orchestrate(ctx: OrchestrationContext): OrchestrationPlan {
        val policy = ctx.policy.normalized()
        val activeSlot = policy.resolveActiveSlot(ctx.hourOfDay)

        val greyWarnMin = GovernanceRules.resolveInt(ctx.rules, GovernanceRules.KEY_GREY_WARN_MIN, 45)
        val greyRedlineMin = GovernanceRules.resolveInt(ctx.rules, GovernanceRules.KEY_GREY_REDLINE_MIN, 60)
        val workdayStart = GovernanceRules.resolveInt(ctx.rules, GovernanceRules.KEY_WORKDAY_EXEMPT_START, 9)
        val workdayEnd = GovernanceRules.resolveInt(ctx.rules, GovernanceRules.KEY_WORKDAY_EXEMPT_END, 18)
        val defaultMicroMin = GovernanceRules.resolveInt(ctx.rules, GovernanceRules.KEY_MICRO_DEFAULT_MIN, 20)

        val inWorkdayExempt = ctx.energyMode == EnergyMode.ERRAND_WORKDAY &&
            ctx.hourOfDay in workdayStart until workdayEnd
        val streakPart = if (ctx.unansweredStreak > 0) " · 连逃 ${ctx.unansweredStreak}" else ""
        val tsPart = if (ctx.tailscaleOnline) " · 电脑在线" else ""
        val evidenceLine =
            "${activeSlot.label} · ${ctx.energyMode.label} · 正事${ctx.todayCoreMin}m/灰区${ctx.todayGreyMin}m/娱乐${ctx.todayEntMin}m$streakPart$tsPart"

        val candidates = ArrayList<AssembledTaskPackage>()
        val anchorTitle = ctx.campaignTask3d.ifBlank { ctx.campaignName }.ifBlank { "主战役核心推进" }
        val anchorStep = ctx.tomorrowFirstStep.ifBlank { anchorTitle }

        // 1. Active Running Focus Lock
        if (ctx.activeMicroBlockRemainingMin > 0) {
            val runningName = ctx.activeMicroBlockLabel.ifBlank { anchorTitle }
            candidates.add(
                AssembledTaskPackage(
                    id = "active_lock",
                    source = TaskSourceKind.ACTIVE_LOCK,
                    title = "继续守住「$runningName」（剩 ${ctx.activeMicroBlockRemainingMin}m）",
                    firstStep = "立刻切回专注锁机页，完成剩余 ${ctx.activeMicroBlockRemainingMin} 分钟倒计时",
                    recommendedMin = ctx.activeMicroBlockRemainingMin,
                    score = 1000,
                    matchedRuleReason = "规则命中：锁机计时仍在运行中（剩 ${ctx.activeMicroBlockRemainingMin}m）",
                    spokenScript = "当前「$runningName」还在锁机计时中，只剩${ctx.activeMicroBlockRemainingMin}分钟，直接回到锁机页做完它。",
                    actionKind = DispatchActionKind.RESUME_ACTIVE_LOCK,
                    autoFreezeEntertainment = false,
                ),
            )
        }

        // 2. Evening Settlement Window
        if (activeSlot.track == TimeSlotTrack.NIGHT_SETTLE && !ctx.eveningSettledToday) {
            candidates.add(
                AssembledTaskPackage(
                    id = "evening_settle",
                    source = TaskSourceKind.EVENING_SETTLE,
                    title = "21:00+ 晚间封账与明日第 1 步锁死",
                    firstStep = "花 30 秒核对今日用时，设定明早开局 15 分钟物理动作",
                    recommendedMin = 5,
                    score = 940,
                    matchedRuleReason = "时段命中：${activeSlot.label}，且今日尚未完成晚间封账",
                    spokenScript = "现在处于晚间封账时段，今天还没收口。花30秒把明早第一步起手锁死。",
                    actionKind = DispatchActionKind.OPEN_EVENING_SETTLE,
                    autoFreezeEntertainment = false,
                ),
            )
        }

        // 3. Governance Rules Redline / Unanswered Streak / Excessive Entertainment
        val greyRedlineHit = !inWorkdayExempt && ctx.todayGreyMin >= greyRedlineMin
        val greyWarnHit = !inWorkdayExempt && ctx.todayGreyMin >= greyWarnMin
        if (ctx.unansweredStreak >= 2 || ctx.todayEntMin >= 20 || greyRedlineHit) {
            val reasonTag = when {
                ctx.unansweredStreak >= 2 -> "连逃阈值 ≥2（当前连逃 ${ctx.unansweredStreak} 次）"
                ctx.todayEntMin >= 20 -> "当日娱乐 ${ctx.todayEntMin}m ≥20m 截停线"
                else -> "RULE_02 灰区红线 ${greyRedlineMin}m（实测 ${ctx.todayGreyMin}m）"
            }
            candidates.add(
                AssembledTaskPackage(
                    id = "redline_intercept",
                    source = TaskSourceKind.REDLINE_INTERCEPT,
                    title = "红牌截停：冻黑名单并锁机 15m「$anchorStep」",
                    firstStep = "暂停刷屏，立刻进 15m 锁机做：$anchorStep",
                    recommendedMin = 15,
                    score = 910,
                    matchedRuleReason = "红线命中：$reasonTag" + if (inWorkdayExempt) "" else " · 当前未在白班豁免",
                    spokenScript = "注意，触发红牌截停，原因是$reasonTag。现在冻结娱乐软件，先锁机15分钟做$anchorStep。",
                    actionKind = DispatchActionKind.ENTER_FOCUS_LOCK,
                    autoFreezeEntertainment = true,
                ),
            )
        }

        // 4. Real-World Urgent Task (24h window penetrates even midday buffer)
        val topReal = RealWorldTaskEngine.pickTopUrgentTask(ctx.urgentRealTasks, ctx.nowWallMs)
        if (topReal != null) {
            val is24h = topReal.dueWallMs <= ctx.nowWallMs + 24 * 3600_000L
            val isHighDefer = topReal.deferCount >= 2
            var realScore = when {
                is24h -> 880
                isHighDefer -> 760
                else -> 640
            }
            if (activeSlot.track == TimeSlotTrack.MIXED_REVIEW_REAL || activeSlot.track == TimeSlotTrack.EVENING_CLEANUP) {
                realScore += 45
            }
            if (is24h && activeSlot.track == TimeSlotTrack.MIDDAY_BUFFER) {
                realScore += 40
            }
            val urgTag = RealWorldTaskEngine.formatUrgencyTag(topReal, ctx.nowWallMs)
            candidates.add(
                AssembledTaskPackage(
                    id = "real_${topReal.id}",
                    source = TaskSourceKind.REAL_WORLD_URGENT,
                    title = "现实死线 [$urgTag]：${topReal.title}",
                    firstStep = topReal.firstStep.ifBlank { topReal.title },
                    recommendedMin = 15,
                    score = realScore,
                    matchedRuleReason = "现实防爆雷：$urgTag · 已拖 ${topReal.deferCount} 次（优先级穿透）",
                    spokenScript = "先排掉现实雷区：${topReal.title}，$urgTag。第一步物理动作是${topReal.firstStep.ifBlank { topReal.title }}。",
                    actionKind = DispatchActionKind.ENTER_FOCUS_LOCK,
                    autoFreezeEntertainment = true,
                    targetRefId = topReal.id,
                ),
            )
        }

        // 5. Ebbinghaus + DeepTutor Online Priority Review
        if (policy.ebbinghausEnabled && ctx.dueReviews.isNotEmpty()) {
            val sortedReviews = ctx.dueReviews.sortedWith(
                compareByDescending<DueReviewItem> {
                    it.isDeepTutorSync && ctx.tailscaleOnline && policy.boostDeepTutorWhenOnline
                }
                    .thenByDescending { it.wrongCount }
                    .thenByDescending { it.overdueDays },
            )
            val topRev = sortedReviews.first()
            var revScore = 700
            if (activeSlot.track == TimeSlotTrack.MIXED_REVIEW_REAL || activeSlot.track == TimeSlotTrack.EVENING_CLEANUP) {
                revScore += 65
            }
            val deepBoostActive = topRev.isDeepTutorSync && ctx.tailscaleOnline && policy.boostDeepTutorWhenOnline
            if (deepBoostActive) {
                revScore += 110
            }
            if (topRev.wrongCount >= 2) {
                revScore += 45
            }
            val sourceTag = if (deepBoostActive) "Tailscale 在线 · DeepTutor 置顶题" else "艾宾浩斯到期复习（错${topRev.wrongCount}次）"
            val actKind = if (deepBoostActive && topRev.bankName == "deeptutor_web") {
                DispatchActionKind.OPEN_DEEPTUTOR_WEB
            } else {
                DispatchActionKind.LAUNCH_QUIZ_REVIEW
            }
            candidates.add(
                AssembledTaskPackage(
                    id = "review_${topRev.id}",
                    source = TaskSourceKind.EBBINGHAUS_REVIEW,
                    title = if (deepBoostActive) "DeepTutor 优先复习：${topRev.topic}" else "到期错题复刷：${topRev.topic}（+${ctx.dueReviews.size}题待清）",
                    firstStep = topRev.stemPreview.ifBlank { "连续答对 3 道到期错题并查看解析" }.take(46),
                    recommendedMin = 10,
                    score = revScore,
                    matchedRuleReason = "$sourceTag · 间隔 ${topRev.overdueDays} 天 · 当前时段 ${activeSlot.track.label}",
                    spokenScript = if (deepBoostActive) {
                        "检测到电脑端 DeepTutor 在线，已把同步错题「${topRev.topic}」置顶，立刻复刷3道题。"
                    } else {
                        "艾宾浩斯曲线到期了，${topRev.topic}之前错过${topRev.wrongCount}次，花5到10分钟刷3题巩固一下。"
                    },
                    actionKind = actKind,
                    autoFreezeEntertainment = false,
                    targetRefId = topRev.id,
                ),
            )
        }

        // 6. Queued Gemini / PC External Pushes
        if (ctx.queuedAiPushCount > 0) {
            val topTitle = ctx.queuedAiTopTitle.ifBlank { "Gemini / 电脑端定制追问" }
            candidates.add(
                AssembledTaskPackage(
                    id = "ai_queue",
                    source = TaskSourceKind.AI_EXTERNAL_QUEUE,
                    title = "外脑定制推面（${ctx.queuedAiPushCount} 张）：$topTitle",
                    firstStep = "接住「$topTitle」追问并给出 1 句真实物理结论",
                    recommendedMin = 10,
                    score = 840,
                    matchedRuleReason = "外脑队列：Gemini/电脑端仍有 ${ctx.queuedAiPushCount} 张活卡片待消费",
                    spokenScript = "外脑队列里还有${ctx.queuedAiPushCount}张定制卡片，先接住「$topTitle」。",
                    actionKind = DispatchActionKind.CONSUME_AI_PUSH,
                    autoFreezeEntertainment = false,
                ),
            )
        }

        // 7. User / Gemini Custom Recurring Task Sources
        val activeCustom = ctx.customTasks.filter { it.enabled && it.lastCompletedDay != ctx.todayKey }
        for (task in activeCustom) {
            var cScore = 685
            if (task.preferredTrack == activeSlot.track) cScore += 95
            if (task.targetAppPkg.isNotBlank()) cScore += 30
            val act = if (task.targetAppPkg.isNotBlank()) {
                DispatchActionKind.OPEN_CUSTOM_APP_LOCK
            } else {
                DispatchActionKind.ENTER_FOCUS_LOCK
            }
            val appNote = if (task.targetAppLabel.isNotBlank()) "（打开 ${task.targetAppLabel}）" else ""
            candidates.add(
                AssembledTaskPackage(
                    id = "custom_${task.id}",
                    source = TaskSourceKind.CUSTOM_RECURRING,
                    title = "自定任务：${task.title}$appNote",
                    firstStep = task.firstStep.ifBlank { task.title },
                    recommendedMin = task.targetMin.coerceIn(5, 60),
                    score = cScore,
                    matchedRuleReason = "固定任务源命中（${task.preferredTrack.label}）：今日尚未打卡",
                    spokenScript = "轮到你的自定任务「${task.title}」，第一步：${task.firstStep.ifBlank { task.title }}。",
                    actionKind = act,
                    autoFreezeEntertainment = true,
                    targetAppPkg = task.targetAppPkg,
                    targetRefId = task.id,
                ),
            )
        }

        // 8. 48h Stale Unresolved Fragments
        if (ctx.staleFragments.isNotEmpty()) {
            val topFrag = ctx.staleFragments.first()
            var fScore = 610
            if (activeSlot.track == TimeSlotTrack.EVENING_CLEANUP) fScore += 105
            candidates.add(
                AssembledTaskPackage(
                    id = "frag_${topFrag.id}",
                    source = TaskSourceKind.FRAGMENT_CLEANUP,
                    title = "48h 碎片清淤（积压 ${ctx.staleFragments.size} 条）：${topFrag.title.take(20)}",
                    firstStep = "花 3 分钟确认推进或战略放弃「${topFrag.title.take(18)}」",
                    recommendedMin = 10,
                    score = fScore,
                    matchedRuleReason = "清淤机制：碎片已停留 ${topFrag.ageHours}h 未闭环" + if (greyWarnHit) " · 灰区已过黄灯" else "",
                    spokenScript = "有${ctx.staleFragments.size}条碎片挂了超过48小时，花3分钟把「${topFrag.title.take(16)}」清掉或转化成死任务。",
                    actionKind = DispatchActionKind.RESOLVE_FRAGMENT,
                    autoFreezeEntertainment = false,
                    targetRefId = topFrag.id,
                ),
            )
        }

        // 9. Bedrock Campaign Slice (Adapted by EnergyMode & TimeSlotTrack)
        val campMin = when (ctx.energyMode) {
            EnergyMode.LOW_BATTERY, EnergyMode.ERRAND_WORKDAY -> 15
            EnergyMode.NORMAL_SPRINT -> if (ctx.todayCoreMin >= 25) 45 else defaultMicroMin.coerceIn(15, 30)
        }
        var campScore = 720
        when (activeSlot.track) {
            TimeSlotTrack.CAMPAIGN_SPRINT -> campScore += 115
            TimeSlotTrack.MIXED_REVIEW_REAL -> campScore += 45
            TimeSlotTrack.MIDDAY_BUFFER, TimeSlotTrack.QUIET_SLEEP -> campScore -= 130
            else -> Unit
        }
        if (ctx.todayCoreMin == 0 && activeSlot.track != TimeSlotTrack.QUIET_SLEEP) {
            campScore += 60
        }
        val energyHint = if (ctx.energyMode == EnergyMode.LOW_BATTERY) "残血自动切 ${campMin}m 微步" else "正常推进 ${campMin}m"
        candidates.add(
            AssembledTaskPackage(
                id = "campaign_slice",
                source = TaskSourceKind.CAMPAIGN_SLICE,
                title = "主战役 ${campMin}m 切片：$anchorTitle",
                firstStep = anchorStep,
                recommendedMin = campMin,
                score = campScore,
                matchedRuleReason = "时段=${activeSlot.label} · 精力=${ctx.energyMode.label}（$energyHint）",
                spokenScript = if (ctx.energyMode == EnergyMode.LOW_BATTERY) {
                    "现在是残血保底档，不用硬扛大计划，锁定${campMin}分钟微步只做：$anchorStep。"
                } else {
                    "当前处于${activeSlot.label}，调集主战役「$anchorTitle」，直接进${campMin}分钟锁机，第一步：$anchorStep。"
                },
                actionKind = DispatchActionKind.ENTER_FOCUS_LOCK,
                autoFreezeEntertainment = true,
            ),
        )

        val sorted = candidates.sortedByDescending { it.score }
        val primary = sorted.first()

        // Low-Battery / Frictionless Fallback (<=10m)
        val fallback = if (policy.ebbinghausEnabled && ctx.dueReviews.isNotEmpty() && primary.source != TaskSourceKind.EBBINGHAUS_REVIEW) {
            val rev = ctx.dueReviews.first()
            AssembledTaskPackage(
                id = "fallback_quiz",
                source = TaskSourceKind.EBBINGHAUS_REVIEW,
                title = "极简降档：刷 3 道到期错题 (${rev.topic})",
                firstStep = "先不动大部头，答对 3 道题热身并赚 +5m 存款",
                recommendedMin = 5,
                score = 500,
                matchedRuleReason = "残血降档策略：用 3 题最小摩擦打破启动阻力",
                spokenScript = "实在不想动大任务，先降档刷3道到期错题热身。",
                actionKind = DispatchActionKind.LAUNCH_QUIZ_REVIEW,
                autoFreezeEntertainment = false,
                targetRefId = rev.id,
            )
        } else {
            AssembledTaskPackage(
                id = "fallback_10m",
                source = primary.source,
                title = "极简降档 10m：${primary.firstStep.take(22)}",
                firstStep = "只要求坚持 10 分钟物理破冰：${primary.firstStep}",
                recommendedMin = 10,
                score = 500,
                matchedRuleReason = "残血降档策略：把门槛压到 10 分钟内立刻起手",
                spokenScript = "已自动降档为10分钟微步破冰：${primary.firstStep}。",
                actionKind = DispatchActionKind.ENTER_FOCUS_LOCK,
                autoFreezeEntertainment = false,
            )
        }

        // Alternate Track Option
        val alternate = sorted.firstOrNull { it.id != primary.id && it.source != primary.source }
            ?: AssembledTaskPackage(
                id = "alt_gemini",
                source = TaskSourceKind.AI_EXTERNAL_QUEUE,
                title = "换轨：带今日账本进 Gemini 语音拆解 3 分钟",
                firstStep = "复制最新用时工单与死线，开口对账卡点",
                recommendedMin = 5,
                score = 400,
                matchedRuleReason = "备选换轨：外脑语音脱困",
                spokenScript = "若当前任务卡住，换去 Gemini 语音拆解3分钟再回来。",
                actionKind = DispatchActionKind.OPEN_GEMINI_BRIEF,
                autoFreezeEntertainment = false,
            )

        // Strictness / Fullscreen Modal Decision obeying SchedulePolicy + TimeSlot
        val shouldForceModal = when (activeSlot.track) {
            TimeSlotTrack.QUIET_SLEEP -> primary.source == TaskSourceKind.ACTIVE_LOCK
            TimeSlotTrack.MIDDAY_BUFFER -> primary.source in setOf(
                TaskSourceKind.ACTIVE_LOCK,
                TaskSourceKind.REDLINE_INTERCEPT,
                TaskSourceKind.REAL_WORLD_URGENT,
            )
            else -> when (policy.intensityMode) {
                DispatchIntensityMode.STRICT_FULLSCREEN -> true
                DispatchIntensityMode.HYBRID_AB -> primary.source in setOf(
                    TaskSourceKind.ACTIVE_LOCK,
                    TaskSourceKind.REDLINE_INTERCEPT,
                    TaskSourceKind.EVENING_SETTLE,
                    TaskSourceKind.REAL_WORLD_URGENT,
                    TaskSourceKind.AI_EXTERNAL_QUEUE,
                ) || ctx.todayCoreMin == 0
                DispatchIntensityMode.GENTLE_BANNER -> primary.source in setOf(
                    TaskSourceKind.ACTIVE_LOCK,
                    TaskSourceKind.REDLINE_INTERCEPT,
                    TaskSourceKind.EVENING_SETTLE,
                )
            }
        }

        return OrchestrationPlan(
            activeSlot = activeSlot,
            primaryTask = primary,
            lowBatteryFallback = fallback,
            alternateTask = alternate,
            shouldForceFullscreenModal = shouldForceModal,
            evidenceLine = evidenceLine,
        )
    }
}
