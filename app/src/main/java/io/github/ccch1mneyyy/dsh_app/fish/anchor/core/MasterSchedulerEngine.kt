package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import java.util.Calendar
import java.util.TimeZone

data class ScheduleBlock(
    val title: String, val nextStep: String, val durationMin: Int = 15,
    val posture: String = "LIVE_DESK", val needGemini: Boolean = false,
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "title" to title, "next_step" to nextStep, "nextStep" to nextStep,
        "duration_min" to durationMin, "durationMin" to durationMin,
        "posture" to posture, "need_gemini" to needGemini,
    )
}

data class WorldStateSnapshot(
    val nowMs: Long, val dayKey: String, val dayMode: DayModeSnapshot,
    val batteryPct: Int = 100, val isCharging: Boolean = false, val isOutdoor: Boolean = false,
    val mentalEnergy: Int = 90, val bodyVitality: Int = 90, val l0RecoveryActive: Boolean = false,
    val bankMin: Int = 20, val todayEntUsedMin: Int = 0, val windowCapMin: Int = 15, val windowCapRemainMin: Int = 15,
    val highDopamineUsedMin: Int = 0, val greySwitchCount45m: Int = 0, val continuousScreenOnMin: Int = 0,
    val minutesSinceLastVerify: Int = 0, val topMainlineId: String = "", val topMainlineTitle: String = "",
    val topMainlineNextStep: String = "", val topMainlineStage: String = "", val topMainlineFailStreak: Int = 0,
    val todayAutoCapturedJobs: List<String> = emptyList(), val pendingParkingLotCount: Int = 0,
    val dailyGoalReached: Boolean = false, val coreMemory: CoreMemoryBlock = CoreMemoryBlock(),
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "dayKey" to dayKey, "windowLabel" to dayMode.windowLabel, "isWeekend" to dayMode.isWeekend,
        "isBusyWindow" to dayMode.isBusyWindow, "batteryPct" to batteryPct, "isCharging" to isCharging,
        "isOutdoor" to isOutdoor, "mentalEnergy" to mentalEnergy, "bodyVitality" to bodyVitality,
        "l0RecoveryActive" to l0RecoveryActive, "bankMin" to bankMin, "todayEntUsedMin" to todayEntUsedMin,
        "windowCapMin" to windowCapMin, "windowCapRemainMin" to windowCapRemainMin,
        "highDopamineUsedMin" to highDopamineUsedMin, "greySwitchCount45m" to greySwitchCount45m,
        "continuousScreenOnMin" to continuousScreenOnMin, "minutesSinceLastVerify" to minutesSinceLastVerify,
        "topMainlineTitle" to topMainlineTitle, "topMainlineNextStep" to topMainlineNextStep,
        "topMainlineFailStreak" to topMainlineFailStreak, "todayAutoCapturedJobs" to todayAutoCapturedJobs,
        "pendingParkingLotCount" to pendingParkingLotCount, "dailyGoalReached" to dailyGoalReached,
    )

    fun toCompactPromptText(): String = buildString {
        val kind = if (dayMode.isWeekend) "周末" else if (dayMode.isBusyWindow) "学习时段" else "放松时段"
        append("$kind(${dayMode.windowLabel}) | 电${batteryPct}%${if (isCharging) "充" else ""}${if (isOutdoor) "|户外" else ""}")
        append(" | 脑${mentalEnergy}/活${bodyVitality}${if (l0RecoveryActive) "(L0)" else ""}")
        append(" | 银行${bankMin} 分仓${todayEntUsedMin}/${windowCapMin}m")
        append(" | 切灰${greySwitchCount45m}次 亮${continuousScreenOnMin}m")
        if (topMainlineTitle.isNotBlank()) append(" | 主线「${topMainlineTitle}」停点:${topMainlineNextStep.ifBlank { topMainlineStage }}")
        if (todayAutoCapturedJobs.isNotEmpty()) append(" | 今日抓账:${todayAutoCapturedJobs.take(2).joinToString(";")}")
        if (pendingParkingLotCount > 0) append(" | 暂存${pendingParkingLotCount}条")
    }.take(280)
}

data class StateGateDecision(val kind: String, val priority: Int, val reason: String)
data class IntentTriageResult(val parked: Boolean, val parkedSummary: String = "", val reply: String = "")
data class MiddayCue(val kind: String, val minutes: Int, val headline: String, val reply: String, val cardLabel: String, val cardAction: String, val cardValue: String)

/** Layer 0/2/3/5 pure JVM master scheduler uniting WorldStateSnapshot, state gates, triage, window caps & elastic blocks. */
@Deprecated("Frozen/Retired in v28.2 — replaced by BioCognitiveCoordinator")
object MasterSchedulerEngine {
    private val SHANGHAI_TZ = TimeZone.getTimeZone("Asia/Shanghai")
    private val IMPULSE_RE = Regex("(改\\s*ai|改代码|改\\s*ui|重构|换工具|新开源|skydive|openclaw|加功能|优化一下app|买东西|逛淘宝|刷会)", RegexOption.IGNORE_CASE)
    private val CORE_EXEMPT_RE = Regex("(面试|简历|投递|岗位|做题|复盘)")
    private val OUTDOOR_RE = Regex("(骑车|骑行|出门|外出|去爷爷|去奶奶|去外公|去外婆|散步|买菜|开车|坐地铁|通勤)")
    private val INTERVIEW_RE = Regex("(面试|笔试|约面|hr面|一面|二面)", RegexOption.IGNORE_CASE)
    private val HOUR_RE = Regex("(\\d+(?:\\.\\d+)?)\\s*(?:个)?(?:小时|h)", RegexOption.IGNORE_CASE)
    private val MIN_RE = Regex("(\\d+)\\s*(?:分钟|分|min|m)(?![a-z])", RegexOption.IGNORE_CASE)

    fun detectMiddayScheduleCue(userText: String): MiddayCue? {
        val clean = userText.trim()
        if (clean.isEmpty()) return null
        if (INTERVIEW_RE.containsMatchIn(clean)) {
            val payload = AnchorJson.encode(listOf(ScheduleBlock("面试应急准备", "过一遍高频自我介绍+项目亮点与2个反问", 25, "LIVE_DESK", true).toMap()))
            return MiddayCue("URGENT_INTERVIEW", 25, "面试应急块", "检测到临时面试安排，建议立刻插入 25m 面试准备块，其他次要任务顺延。", "写入 25m 面试块", "REPLACE_PLAN_BLOCKS", payload)
        }
        if (OUTDOOR_RE.containsMatchIn(clean)) {
            val hourMin = HOUR_RE.find(clean)?.groupValues?.get(1)?.toDoubleOrNull()?.let { (it * 60).toInt() }
            val minVal = MIN_RE.find(clean)?.groupValues?.get(1)?.toIntOrNull()
            val mins = (hourMin ?: minVal ?: 40).coerceIn(15, 120)
            return MiddayCue("OUTDOOR_PAUSE", mins, "户外免看屏", "路上注意安全，已为你备好 ${mins}m 户外免看屏静音窗，到点自动切回主线。", "开启 ${mins}m 户外窗", "ENTER_OUTDOOR_PAUSE", mins.toString())
        }
        return null
    }

    fun windowCumulativeCapMin(dayMode: DayModeSnapshot, minuteOfDay: Int, dailyGoalReached: Boolean, cfg: ThreeTierGuardConfig): Int {
        if (dayMode.isNightCurfewWindow) return 0
        if (dayMode.isWeekend) return when { minuteOfDay < 12 * 60 -> 45; minuteOfDay < 18 * 60 -> 120; else -> cfg.weekendEntDailyHardCapMin }
        if (dailyGoalReached) return cfg.workdayEntDailyHardCapMin
        return when {
            minuteOfDay < 6 * 60 + 30 -> 0
            minuteOfDay < 12 * 60 -> 15
            minuteOfDay < 18 * 60 -> 60
            minuteOfDay < 20 * 60 -> 105
            minuteOfDay < 23 * 60 + 30 -> cfg.workdayEntDailyHardCapMin
            else -> 0
        }
    }

    fun evaluateStateGate(snap: WorldStateSnapshot, slotRunning: Boolean, nightCurfewEnabled: Boolean): StateGateDecision = when {
        nightCurfewEnabled && snap.dayMode.isNightCurfewWindow -> StateGateDecision("NIGHT_CURFEW", 1, "深夜护眠锁已生效")
        !snap.isCharging && snap.batteryPct in 1..15 -> StateGateDecision("LOW_BATTERY", 1, "电量 ${snap.batteryPct}%，留书签进 20m 离屏充电槽")
        !slotRunning && snap.continuousScreenOnMin >= 40 -> StateGateDecision("CONTINUOUS_SCREEN_OFF", 1, "连续亮屏 ${snap.continuousScreenOnMin}m，强制离屏或静心 120s")
        !slotRunning && !snap.l0RecoveryActive && snap.greySwitchCount45m >= 6 -> StateGateDecision("FORCED_MEDITATION", 2, "45m 灰区切屏 ${snap.greySwitchCount45m} 次，强制 90s 静心")
        snap.l0RecoveryActive || snap.mentalEnergy < 25 -> StateGateDecision("L0_RECOVERY", 3, "低脑力无罪恢复 10m")
        snap.topMainlineFailStreak >= 2 -> StateGateDecision("STUCK_MORPH", 4, "连续卡壳 ${snap.topMainlineFailStreak} 次，转变形菜单")
        snap.isOutdoor -> StateGateDecision("OUTDOOR_VOICE_ONLY", 4, "户外态禁看屏催促")
        else -> StateGateDecision("READY_TO_SERVE", 5, "状态就绪")
    }

    fun triageIntent(userText: String, snap: WorldStateSnapshot, nextCount: Int = snap.pendingParkingLotCount + 1): IntentTriageResult {
        val clean = userText.trim()
        if (clean.isEmpty()) return IntentTriageResult(false)
        val inStudy = !snap.dayMode.isWeekend && snap.dayMode.isBusyWindow
        if (!inStudy || CORE_EXEMPT_RE.containsMatchIn(clean) || !IMPULSE_RE.containsMatchIn(clean)) {
            return IntentTriageResult(false)
        }
        val backTarget = snap.topMainlineNextStep.ifBlank { snap.topMainlineTitle.ifBlank { "当前主线" } }
        return IntentTriageResult(
            parked = true,
            parkedSummary = clean.take(90),
            reply = "收进今晚 21:30 暂存箱了（今日已存 ${nextCount} 条），保证不丢。现在是学习时段，不批改工具，退回「$backTarget」。",
        )
    }

    fun parseBlocks(raw: Any?): List<ScheduleBlock> {
        val list = raw as? List<*> ?: return emptyList()
        return list.mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            val title = m["title"]?.toString()?.trim().orEmpty()
            val step = (m["next_step"] ?: m["nextStep"])?.toString()?.trim().orEmpty().ifBlank { title }
            if (title.isBlank() && step.isBlank()) return@mapNotNull null
            val dur = ((m["duration_min"] ?: m["durationMin"]) as? Number)?.toInt()?.coerceIn(3, 45) ?: 15
            val pos = m["posture"]?.toString()?.trim()?.uppercase()?.takeIf { it in setOf("LIVE_DESK", "OUTDOOR_VOICE", "SILENT_SINGLE_APP") } ?: "LIVE_DESK"
            val needGem = (m["need_gemini"] ?: m["needGemini"]) as? Boolean ?: false
            ScheduleBlock(title.ifBlank { step.take(18) }.take(24), step.take(40), dur, pos, needGem)
        }.take(3)
    }

    fun buildDefaultElasticBlocks(snap: WorldStateSnapshot): List<ScheduleBlock> {
        val dur = VitalityAndEnergyEngine.recommendFromMental(snap.mentalEnergy).defaultSliceMin.coerceIn(10, 25)
        val hasInterview = snap.todayAutoCapturedJobs.any { it.contains("面试") || it.contains("笔试") }
        val main = snap.topMainlineTitle.ifBlank { "找工作" }
        val b1 = ScheduleBlock(
            title = if (hasInterview) "${main} · 面试预演" else "${main} · 精准投递",
            nextStep = if (hasInterview) "针对已约面试过 3 道必考追问" else snap.topMainlineNextStep.ifBlank { "筛并投递 3 个匹配目标岗" },
            durationMin = dur, posture = if (hasInterview) "LIVE_DESK" else "SILENT_SINGLE_APP", needGemini = hasInterview,
        )
        val b2 = ScheduleBlock("${main} · 改写强化", "用 Gemini 拷打项目 1 段量化数据", dur, "LIVE_DESK", true)
        val b3 = ScheduleBlock("错因回炉", "复盘今日 1 条卡点或补 6 题快通", dur.coerceAtMost(15), "SILENT_SINGLE_APP", false)
        return listOf(b1, b2, b3)
    }

    fun applyBlocksToLadder(existingLadderJson: String, fallbackNextStep: String, blocks: List<ScheduleBlock>, replaceAll: Boolean): String {
        val clean = blocks.filter { it.nextStep.isNotBlank() || it.title.isNotBlank() }
        if (clean.isEmpty()) return LegoBlockScheduler.encodeLadder(LegoBlockScheduler.parseLadder(existingLadderJson, fallbackNextStep))
        val newNodes = clean.mapIndexed { i, b -> StepNode("blk_${i + 1}_${b.title.hashCode() and 0xfff}", b.nextStep.ifBlank { b.title }.take(40), if (i == 0) "ready" else "waiting") }
        if (replaceAll) return LegoBlockScheduler.encodeLadder(newNodes)
        val cur = LegoBlockScheduler.parseLadder(existingLadderJson, fallbackNextStep)
        val done = cur.filter { it.state == "done" }
        val rest = cur.filterNot { it.state == "done" }.map { it.copy(state = "waiting") }
        return LegoBlockScheduler.encodeLadder(done + newNodes + rest)
    }

    fun computeEvening2130DueMs(nowMs: Long): Long {
        val cal = Calendar.getInstance(SHANGHAI_TZ).apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 21); set(Calendar.MINUTE, 30); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= nowMs) add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }
}
