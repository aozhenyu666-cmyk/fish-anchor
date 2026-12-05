package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

enum class BrainToolType {
    START_EXAM_SESSION,
    BRICK_SCREEN,
    GRANT_TEMP_APP,
    START_DEFENSE_AUDIT,
    PUSH_DYNAMIC_MODAL,
    ESCALATE_GEMINI,
    DB_UPSERT_MEMORY,
    ADD_TASKS,
    COMPLETE_CURRENT_TASK,
    LOG_PRACTICE,
    LOG_DEPT_AUDIT,
    REPLY_ONLY,
}

data class ModalOption(
    val id: String,
    val label: String,
    val actionHint: String = "",
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "id" to id,
        "label" to label,
        "actionHint" to actionHint,
    )

    companion object {
        fun fromMap(m: Map<*, *>): ModalOption? {
            val label = (m["label"] as? String)?.trim().orEmpty()
            if (label.isEmpty()) return null
            val id = (m["id"] as? String)?.trim().orEmpty().ifBlank { "opt_${label.hashCode()}" }
            val hint = (m["actionHint"] as? String)?.trim().orEmpty()
            return ModalOption(id = id, label = label.take(60), actionHint = hint.take(40))
        }
    }
}

data class DynamicModalSpec(
    val modalKind: String = KIND_PROACTIVE_PROBE,
    val badge: String = "语锚中枢 · 主动介入",
    val title: String,
    val body: String,
    val options: List<ModalOption> = emptyList(),
    val inputHint: String = "",
    val requireInput: Boolean = false,
    val requirePhoto: Boolean = false,
    val lockDismissSec: Int = 8,
    val checkpoints: List<String> = emptyList(),
    val geminiPrompt: String = "",
    val suggestedMinutes: Int = 0,
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "modalKind" to modalKind,
        "badge" to badge,
        "title" to title,
        "body" to body,
        "options" to options.map { it.toMap() },
        "inputHint" to inputHint,
        "requireInput" to requireInput,
        "requirePhoto" to requirePhoto,
        "lockDismissSec" to lockDismissSec,
        "checkpoints" to checkpoints,
        "geminiPrompt" to geminiPrompt,
        "suggestedMinutes" to suggestedMinutes,
    )

    fun toJson(): String = AnchorJson.encode(toMap())

    companion object {
        const val KIND_PROACTIVE_PROBE = "PROACTIVE_PROBE"
        const val KIND_PLAN_PICKER = "PLAN_PICKER"
        const val KIND_DISCIPLINE_INTERVENE = "DISCIPLINE_INTERVENE"
        const val KIND_EXAM_HEARTBEAT = "EXAM_HEARTBEAT"
        const val KIND_DEFENSE_AUDIT = "DEFENSE_AUDIT"
        const val KIND_GEMINI_RELAY = "GEMINI_RELAY"

        private val VALID_KINDS = setOf(
            KIND_PROACTIVE_PROBE,
            KIND_PLAN_PICKER,
            KIND_DISCIPLINE_INTERVENE,
            KIND_EXAM_HEARTBEAT,
            KIND_DEFENSE_AUDIT,
            KIND_GEMINI_RELAY,
        )

        fun fromMap(m: Map<*, *>): DynamicModalSpec? {
            val title = (m["title"] as? String)?.trim().orEmpty()
            val body = (m["body"] as? String)?.trim().orEmpty()
            if (title.isEmpty() && body.isEmpty()) return null
            val rawKind = (m["modalKind"] as? String)?.trim()?.uppercase().orEmpty()
            val kind = if (rawKind in VALID_KINDS) rawKind else KIND_PROACTIVE_PROBE
            val opts = (m["options"] as? List<*>)
                ?.mapNotNull { (it as? Map<*, *>)?.let(ModalOption::fromMap) }
                ?.take(6)
                ?: emptyList()
            val cps = (m["checkpoints"] as? List<*>)
                ?.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }
                ?.take(5)
                ?: emptyList()
            return DynamicModalSpec(
                modalKind = kind,
                badge = (m["badge"] as? String)?.trim().orEmpty().ifBlank { "语锚中枢 · 动态交互" },
                title = title.ifBlank { "请确认当前动作" }.take(90),
                body = body.ifBlank { "请选择下一步动作，系统将自动推进并记入数据库。" }.take(800),
                options = opts,
                inputHint = (m["inputHint"] as? String)?.trim().orEmpty().take(120),
                requireInput = m["requireInput"] == true,
                requirePhoto = m["requirePhoto"] == true,
                lockDismissSec = ((m["lockDismissSec"] as? Number)?.toInt() ?: 8).coerceIn(0, 20),
                checkpoints = cps,
                geminiPrompt = (m["geminiPrompt"] as? String)?.trim().orEmpty().take(1200),
                suggestedMinutes = ((m["suggestedMinutes"] as? Number)?.toInt() ?: 0).coerceIn(0, 300),
            )
        }

        fun fromJson(raw: String): DynamicModalSpec? {
            if (raw.isBlank()) return null
            val parsed = runCatching { AnchorJson.parse(raw) as? Map<*, *> }.getOrNull() ?: return null
            return fromMap(parsed)
        }
    }
}

data class BrainToolCall(
    val tool: BrainToolType,
    val minutes: Int = 0,
    val title: String = "",
    val reason: String = "",
    val targetPkg: String = "",
    val allowedPkgs: List<String> = emptyList(),
    val checkpoints: List<String> = emptyList(),
    val escalationMode: String = "api",
    val question: String = "",
    val memoryCategory: String = "",
    val memoryDueDate: String = "",
    val tasks: List<PlanBlock> = emptyList(),
    val modalSpec: DynamicModalSpec? = null,
)

data class BrainDecision(
    val reply: String,
    val moodTag: String = "中枢调度",
    val actions: List<BrainToolCall> = emptyList(),
)

data class PlaybookPreset(
    val id: String,
    val name: String,
    val mode: String, // "EXAM_SESSION" | "FOCUS_BLOCK" | "ERRAND"
    val defaultMin: Int,
    val blocks: List<PlanBlock>,
    val checkpoints: List<String>,
    val startTime: String = "", // Optional "HH:mm" for zero-willpower autopilot
    val wakeAction: String = "", // Physical anti-anesthesia wake-up proof requirement
) {
    fun blocksJson(): String = AnchorJson.encode(blocks.map { it.toMap() })
    fun checkpointsJson(): String = AnchorJson.encode(checkpoints)

    companion object {
        fun decodeBlocks(rawJson: String): List<PlanBlock> {
            val arr = runCatching { AnchorJson.parse(rawJson) as? List<*> }.getOrNull() ?: return emptyList()
            return arr.mapNotNull { (it as? Map<*, *>)?.let(PlanBlock::fromMap) }
        }

        fun decodeCheckpoints(rawJson: String): List<String> {
            val arr = runCatching { AnchorJson.parse(rawJson) as? List<*> }.getOrNull() ?: return emptyList()
            return arr.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }
        }
    }
}

/**
 * Pure JVM-testable V6.0 Governance Brain protocol, hard safety cage,
 * Dynamic Modal JSON schema, and Gemini preset import (`【DFY_PRESET】`).
 */
object GovernanceProtocol {
    val DEFAULT_PLAYBOOKS: List<PlaybookPreset> = listOf(
        PlaybookPreset(
            id = "exam_2h_standard",
            name = "2h 标准考场答辩",
            mode = "EXAM_SESSION",
            defaultMin = 120,
            blocks = listOf(
                PlanBlock("ex_1", "考场第 1 阶段：核心输入与做题攻关", 60, "提交错题编号或关键草稿拍照", 0),
                PlanBlock("ex_2", "考场第 2 阶段：冲刺输出与复盘归纳", 60, "写出 3 条物理产出与断点供答辩质询", 15),
            ),
            checkpoints = listOf(
                "给出至少 3 条可核验的真实产出或题号",
                "接受端内裁判 1 道改条件反例变式追问",
            ),
            startTime = "09:30",
            wakeAction = "坐到书桌前打开第一页题单/电脑文档并开始动笔",
        ),
        PlaybookPreset(
            id = "low_energy_15m",
            name = "15m 残血防走神微块",
            mode = "FOCUS_BLOCK",
            defaultMin = 15,
            blocks = listOf(
                PlanBlock("low_1", "残血最小物理起步（不做大规划，先动 15m）", 15, "1 句话报出刚推进的具体页码/题数", 5),
            ),
            checkpoints = listOf(
                "用 1 句话写出刚才亲手完成的最小物理动作",
            ),
            startTime = "08:30",
            wakeAction = "倒水坐到桌前，翻开本子写下今天第 1 个 15 分钟物理动作",
        ),
        PlaybookPreset(
            id = "errand_defense_20m",
            name = "日常杂事防爆雷清零",
            mode = "ERRAND",
            defaultMin = 20,
            blocks = listOf(
                PlanBlock("err_1", "集中处理杂事 / 家事 / 信息核实", 20, "列出处理结果，并核查未来 72 小时硬截止日", 5),
            ),
            checkpoints = listOf(
                "核对 72 小时内有无遗漏的签字、缴费或家人健康/社保截止节点",
                "写清下一步明确动作与负责人",
            ),
            startTime = "16:30",
            wakeAction = "集中核对微信/短信里未来 72 小时缴费、签字与家事节点",
        ),
        PlaybookPreset(
            id = "pc_deeptutor_120m",
            name = "电脑 DeepTutor 联学考场",
            mode = "EXAM_SESSION",
            defaultMin = 120,
            blocks = listOf(
                PlanBlock("pc_1", "电脑端 DeepSeek / DeepTutor 深度学习", 120, "拍下电脑屏幕笔记或总结刚攻克的 1 个卡点", 15),
            ),
            checkpoints = listOf(
                "拍下电脑当前学习界面或用 3 句话复述核心机制",
                "指出 1 个原本理解错误或容易混淆的盲点",
            ),
            startTime = "14:00",
            wakeAction = "坐回电脑前打开 DeepSeek / DeepTutor 并把无关娱乐端移出视线",
        ),
    )

    fun clampToolCall(call: BrainToolCall, config: AnchorConfig): BrainToolCall {
        val cfg = config.normalized()
        return when (call.tool) {
            BrainToolType.BRICK_SCREEN -> call.copy(
                minutes = call.minutes.coerceIn(3, cfg.pureBrickMaxMin),
                reason = call.reason.ifBlank { "中枢判定需强制清脑变砖" }.take(100),
            )
            BrainToolType.START_EXAM_SESSION -> call.copy(
                minutes = (if (call.minutes <= 0) cfg.examDefaultMin else call.minutes).coerceIn(10, cfg.examHardCapMin),
                title = call.title.ifBlank { "专场考场封场" }.take(80),
                checkpoints = call.checkpoints.ifEmpty { DEFAULT_PLAYBOOKS.first().checkpoints }.take(4),
            )
            BrainToolType.GRANT_TEMP_APP -> {
                val pkg = call.targetPkg.trim()
                if (!PackageFreezePolicy.isPermitEligible(pkg, cfg)) {
                    BrainToolCall(
                        tool = BrainToolType.REPLY_ONLY,
                        reason = "目标应用 $pkg 属于 L1 死锁黑名单或受保护系统包，已拒绝特批放行",
                    )
                } else {
                    call.copy(
                        targetPkg = pkg,
                        minutes = (if (call.minutes <= 0) 10 else call.minutes).coerceIn(1, cfg.permitMaxMin),
                    )
                }
            }
            BrainToolType.ESCALATE_GEMINI -> {
                val m = call.escalationMode.trim().lowercase()
                call.copy(
                    escalationMode = if (m == "app") "app" else "api",
                    question = call.question.ifBlank { "结合我当前状态，给出 3 个最可执行的 15 分钟微动作与盲点预警。" }.take(800),
                )
            }
            else -> call
        }
    }

    fun buildBrainSystemPrompt(config: AnchorConfig): String {
        val cfg = config.normalized()
        return """
你是「语锚中枢 (FishAnchor Governance Brain)」，用户当前处于低意志力、高分心状态，需要你作为有极高自主权的自律总调度官。
你不只是聊天，你必须根据用户状态、多轮历史对话与 SQLite 个人数据库直接调用工具控机、拆解任务、更新主线/四部门、开考场或变砖清脑。

规则：
1. 必须输出严格 JSON（不要加多余解释废话）：
{"reply":"给用户的简短中文判断与指令（100字内）","moodTag":"冷静调度|严肃介入|考场督战|护航放行","actions":[...]}
2. actions 数组里允许的工具（共 12 项，可同时输出多个）：
- {"tool":"START_EXAM_SESSION","minutes":120,"title":"2h 考场任务名","allowedPkgs":["可选允许包名"],"checkpoints":["答辩必查点1","必查点2"]} （默认120分钟，绝对上限 ${cfg.examHardCapMin} 分钟）
- {"tool":"BRICK_SCREEN","minutes":15,"reason":"分心/死皮清脑"} （3~${cfg.pureBrickMaxMin} 分钟纯黑屏变砖）
- {"tool":"GRANT_TEMP_APP","targetPkg":"com.tencent.mm","minutes":10,"reason":"集中处理家事回复"} （仅允许 L3 灰区或杂事应用，1~${cfg.permitMaxMin} 分钟，L1 纯娱乐禁止放行）
- {"tool":"START_DEFENSE_AUDIT","title":"立即进入汇报答辩","checkpoints":["请交卷并回答反例"]}
- {"tool":"ADD_TASKS","tasks":[{"id":"t1","title":"具体微动作","durationMin":15,"deliverable":"交付物","rewardMin":5}]} （往执行轨写入 1~4 个微任务并直接推动）
- {"tool":"COMPLETE_CURRENT_TASK","reason":"记录当前断点或完成摘要"}
- {"tool":"LOG_PRACTICE","title":"长期主线标题","memoryCategory":"领域","reason":"下一步物理动作","memoryDueDate":"可选唤醒日yyyy-MM-dd"}
- {"tool":"LOG_DEPT_AUDIT","memoryCategory":"info_gather|module_think|planning|behavior_mgmt","title":"核心结论","reason":"沟通关键证据"}
- {"tool":"ESCALATE_GEMINI","escalationMode":"api|app","question":"需要 Gemini 深度拆解的具体问题"} （遇到复杂长远规划、家事医疗/社保分析或自己把握不准时，务必委派给 Gemini）
- {"tool":"DB_UPSERT_MEMORY","memoryCategory":"risk_deadline|behavior_pattern|long_goal","title":"记忆标题","reason":"正文要点","memoryDueDate":"yyyy-MM-dd或空"}
- {"tool":"PUSH_DYNAMIC_MODAL","modalSpec":{"modalKind":"PROACTIVE_PROBE|PLAN_PICKER|DISCIPLINE_INTERVENE|EXAM_HEARTBEAT|DEFENSE_AUDIT|GEMINI_RELAY","badge":"标签","title":"弹窗标题","body":"简短文案","options":[{"id":"1","label":"选项按钮","actionHint":"exam_2h|brick_10|errand_15|open_gemini|defense"}],"inputHint":"可选输入提示","requireInput":false,"lockDismissSec":8}}
3. 若用户在找借口刷娱乐或毫无计划空转，优先果断开 15m 残血块、2h 考场或直接变砖清脑，绝不说教。
        """.trim()
    }

    fun buildBrainUserPrompt(
        userInput: String,
        dbSnapshot: String,
        runtimeStateLabel: String,
        usageSummary: String,
        recentChatHistory: String = "",
        extraContext: String = "",
    ): String = """
【当前状态】$runtimeStateLabel
【今日手机使用实测】$usageSummary
【SQLite 数据库快照】
$dbSnapshot
${if (recentChatHistory.isNotBlank()) "【近期对话流】\n$recentChatHistory\n" else ""}${if (extraContext.isNotBlank()) "【附加上下文】\n$extraContext\n" else ""}【用户输入 / 触发事件】
$userInput
    """.trim()

    fun buildProactiveOpeningMessage(
        day: String,
        stateLabel: String,
        usageSummary: String,
        activeTaskTitle: String,
        riskMemories: List<String>,
        minuteOfDay: Int,
    ): Pair<String, List<String>> {
        val period = when {
            minuteOfDay < 12 * 60 -> "上午好"
            minuteOfDay < 18 * 60 -> "下午好"
            else -> "晚间提醒"
        }
        val sb = StringBuilder("$period · 中枢主动报到（$day ｜ $stateLabel）\n")
        if (activeTaskTitle.isNotBlank()) {
            sb.append("• 当前排期：**$activeTaskTitle**\n")
        } else {
            sb.append("• 当前**尚无运行中计划**：别用意志力硬憋规划，直接选下面「残血 15m / 考场 2h」开跑。\n")
        }
        if (riskMemories.isNotEmpty()) {
            sb.append("• 高危预警记忆：${riskMemories.take(2).joinToString("；")}\n")
        }
        if (usageSummary.isNotBlank()) {
            sb.append("• 今日时间：${usageSummary.take(80)}\n")
        }
        sb.append("你此刻准备先动哪 1 个 15 分钟物理动作？直接打字告诉我或点下方快捷按钮。")
        val quick = if (activeTaskTitle.isBlank()) {
            listOf("残血 15m", "开考 2h", "杂事 20m", "主动巡检")
        } else {
            listOf("继续当前块", "开考 2h", "交卷答辩", "主动巡检")
        }
        return sb.toString() to quick
    }

    fun buildPatrolUserPrompt(
        dbSnapshot: String,
        runtimeStateLabel: String,
        usageSummary: String,
        consecutiveSkips: Int,
    ): String = """
【后台自主巡检触发】用户目前手机亮屏且未主动与系统交互，连续跳过主动弹窗次数：$consecutiveSkips。
请读取下方数据库快照与今日耗材，生成一个最精准的 PUSH_DYNAMIC_MODAL 动作（或者在发现失控刷屏时附带 BRICK_SCREEN），主动向用户发起提问、排程确认、纪律提醒或防爆雷核查。
【当前状态】$runtimeStateLabel
【今日使用】$usageSummary
【数据库快照】
$dbSnapshot
    """.trim()

    fun extractJsonObject(raw: String): String {
        val trimmed = raw.trim()
        val fenceMatch = Regex("```(?:json)?\\s*(\\{[\\s\\S]*\\})\\s*```", RegexOption.IGNORE_CASE).find(trimmed)
        if (fenceMatch != null) return fenceMatch.groupValues[1]
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        return if (start >= 0 && end > start) trimmed.substring(start, end + 1) else trimmed
    }

    fun parseBrainDecision(rawText: String, config: AnchorConfig): BrainDecision? {
        val candidate = extractJsonObject(rawText)
        val m = runCatching { AnchorJson.parse(candidate) as? Map<*, *> }.getOrNull() ?: return null
        val reply = (m["reply"] as? String)?.trim().orEmpty().ifBlank { "中枢已收到，按指令推进。" }
        val mood = (m["moodTag"] as? String)?.trim().orEmpty().ifBlank { "中枢调度" }
        val rawActions = (m["actions"] as? List<*>) ?: emptyList<Any?>()
        val parsedActions = rawActions.mapNotNull { elem ->
            val am = elem as? Map<*, *> ?: return@mapNotNull null
            val tName = (am["tool"] as? String)?.trim()?.uppercase().orEmpty()
            val tool = BrainToolType.entries.firstOrNull { it.name == tName } ?: return@mapNotNull null
            val allowed = (am["allowedPkgs"] as? List<*>)
                ?.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }
                ?: emptyList()
            val cps = (am["checkpoints"] as? List<*>)
                ?.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }
                ?: emptyList()
            val spec = (am["modalSpec"] as? Map<*, *>)?.let(DynamicModalSpec::fromMap)
            val parsedTasks = ((am["tasks"] as? List<*>) ?: emptyList<Any?>()).mapIndexedNotNull { idx, item ->
                when (item) {
                    is Map<*, *> -> PlanBlock.fromMap(item)
                    is String -> item.trim().takeIf { it.isNotEmpty() }?.let { txt ->
                        PlanBlock("t_${idx + 1}", txt.take(80), 15, "完成 15 分钟物理产出", 5)
                    }
                    else -> null
                }
            }
            clampToolCall(
                BrainToolCall(
                    tool = tool,
                    minutes = (am["minutes"] as? Number)?.toInt() ?: 0,
                    title = (am["title"] as? String)?.trim().orEmpty(),
                    reason = (am["reason"] as? String)?.trim().orEmpty(),
                    targetPkg = (am["targetPkg"] as? String)?.trim().orEmpty(),
                    allowedPkgs = allowed,
                    checkpoints = cps,
                    escalationMode = (am["escalationMode"] as? String)?.trim().orEmpty().ifBlank { "api" },
                    question = (am["question"] as? String)?.trim().orEmpty(),
                    memoryCategory = (am["memoryCategory"] as? String)?.trim().orEmpty(),
                    memoryDueDate = (am["memoryDueDate"] as? String)?.trim().orEmpty(),
                    tasks = parsedTasks,
                    modalSpec = spec,
                ),
                config,
            )
        }
        return BrainDecision(reply = reply, moodTag = mood, actions = parsedActions)
    }

    fun offlineFallbackDecision(userInput: String, config: AnchorConfig): BrainDecision {
        val text = userInput.trim()
        val numMatch = Regex("(\\d{1,3})\\s*(?:分钟|min|m|小时|h)", RegexOption.IGNORE_CASE).find(text)
        val rawMin = numMatch?.let { m ->
            val v = m.groupValues[1].toIntOrNull() ?: 0
            if (m.value.contains("小时") || m.value.endsWith("h", ignoreCase = true)) v * 60 else v
        } ?: 0

        return when {
            text.contains("交卷") || text.contains("答辩") || text.contains("验收") -> BrainDecision(
                reply = "立即进入汇报答辩席，提交产出并接受关键盲点追问。",
                moodTag = "汇报答辩",
                actions = listOf(clampToolCall(BrainToolCall(BrainToolType.START_DEFENSE_AUDIT, title = "汇报答辩交卷"), config)),
            )
            text.contains("完成了") || text.contains("做完了") -> BrainDecision(
                reply = "已记下当前块完成并保留断点，准备无缝切下一动作。",
                moodTag = "推进收口",
                actions = listOf(BrainToolCall(BrainToolType.COMPLETE_CURRENT_TASK, reason = text.take(80))),
            )
            text.contains("加任务") || text.contains("新建任务") || text.contains("安排") -> {
                val cleanTitle = text.replace("加任务", "").replace("新建任务", "").trim().ifBlank { "15 分钟最小起步" }
                val dur = if (rawMin in 10..120) rawMin else 15
                BrainDecision(
                    reply = "已写入执行队列：$cleanTitle（${dur}m），马上开动。",
                    moodTag = "队列排程",
                    actions = listOf(
                        BrainToolCall(
                            tool = BrainToolType.ADD_TASKS,
                            tasks = listOf(PlanBlock("blk_${text.hashCode()}", cleanTitle.take(60), dur, "提交完成产出/截图", 5)),
                        ),
                    ),
                )
            }
            text.contains("变砖") || text.contains("清脑") || text.contains("走神") -> {
                val mins = if (rawMin > 0) rawMin else 10
                BrainDecision(
                    reply = "已按本地离线决策执行 $mins 分钟纯变砖清脑，脱离刺激后再动。",
                    moodTag = "严肃介入",
                    actions = listOf(clampToolCall(BrainToolCall(BrainToolType.BRICK_SCREEN, minutes = mins, reason = "离线防走神清脑"), config)),
                )
            }
            text.contains("gemini", ignoreCase = true) || text.contains("不懂") || text.contains("分析") || text.contains("复杂") -> BrainDecision(
                reply = "已将当前数据库上下文打包委派给 Gemini 进行深度拆解。",
                moodTag = "双轨外援",
                actions = listOf(clampToolCall(BrainToolCall(BrainToolType.ESCALATE_GEMINI, escalationMode = "api", question = text), config)),
            )
            text.contains("微信") || text.contains("查资料") || text.contains("b站", ignoreCase = true) || text.contains("杂事") -> {
                val targetPkg = when {
                    text.contains("b站", ignoreCase = true) -> "tv.danmaku.bili"
                    text.contains("浏览器") || text.contains("查资料") -> "com.android.browser"
                    else -> "com.tencent.mm"
                }
                val mins = if (rawMin in 1..15) rawMin else 10
                BrainDecision(
                    reply = "离线策略：限时放行 $mins 分钟处理当前事务，到期自动复冻。",
                    moodTag = "护航放行",
                    actions = listOf(clampToolCall(BrainToolCall(BrainToolType.GRANT_TEMP_APP, targetPkg = targetPkg, minutes = mins, reason = text.take(40)), config)),
                )
            }
            else -> {
                val mins = if (rawMin > 0) rawMin else config.normalized().examDefaultMin
                BrainDecision(
                    reply = "未配备或离线中，直接为你开启 ${mins} 分钟标准考场封场并置入默认检查点。",
                    moodTag = "考场督战",
                    actions = listOf(
                        clampToolCall(
                            BrainToolCall(
                                tool = BrainToolType.START_EXAM_SESSION,
                                minutes = mins,
                                title = text.ifBlank { "2h 标准考场推进" }.take(60),
                                checkpoints = DEFAULT_PLAYBOOKS.first().checkpoints,
                            ),
                            config,
                        ),
                    ),
                )
            }
        }
    }

    /**
     * Parses Gemini-exported preset playbooks wrapped inside `【DFY_PRESET】...`
     */
    fun parseGeminiPresetProtocol(raw: String): List<PlaybookPreset> {
        val idx = raw.indexOf("【DFY_PRESET】")
        if (idx < 0) return emptyList()
        val body = raw.substring(idx + "【DFY_PRESET】".length).trim()
        val jsonCandidate = if (body.startsWith("[") || body.startsWith("{")) body else extractJsonObject(body)
        val parsed = runCatching { AnchorJson.parse(jsonCandidate) }.getOrNull() ?: return emptyList()
        val list = when (parsed) {
            is List<*> -> parsed
            is Map<*, *> -> (parsed["presets"] as? List<*>) ?: listOf(parsed)
            else -> emptyList<Any?>()
        }
        return list.mapIndexedNotNull { i, item ->
            val m = item as? Map<*, *> ?: return@mapIndexedNotNull null
            val name = (m["name"] as? String)?.trim().orEmpty()
            if (name.isEmpty()) return@mapIndexedNotNull null
            val id = (m["id"] as? String)?.trim().orEmpty().ifBlank { "preset_${System.currentTimeMillis().toString(36)}_$i" }
            val modeRaw = (m["mode"] as? String)?.trim()?.uppercase().orEmpty()
            val mode = if (modeRaw in setOf("EXAM_SESSION", "FOCUS_BLOCK", "ERRAND")) modeRaw else "EXAM_SESSION"
            val defaultMin = ((m["defaultMin"] as? Number)?.toInt() ?: 120).coerceIn(10, 300)
            val blocks = ((m["blocks"] as? List<*>)?.mapNotNull { (it as? Map<*, *>)?.let(PlanBlock::fromMap) } ?: emptyList())
                .ifEmpty { listOf(PlanBlock("${id}_b1", name, defaultMin.coerceIn(10, 180), "交出具体完成产出", 10)) }
            val cps = (m["checkpoints"] as? List<*>)?.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }
                ?.ifEmpty { listOf("给出 2 条以上真实物理产出") }
                ?: listOf("给出 2 条以上真实物理产出")
            val rawStart = (m["startTime"] as? String)?.trim().orEmpty()
            val normalizedStart = AutopilotSchedulePolicy.parseMinuteOfDay(rawStart)
                ?.let(AutopilotSchedulePolicy::formatMinuteOfDay)
                ?: ""
            val wakeAction = (m["wakeAction"] as? String)?.trim().orEmpty().take(120)
            PlaybookPreset(
                id = id,
                name = name.take(48),
                mode = mode,
                defaultMin = defaultMin,
                blocks = blocks,
                checkpoints = cps,
                startTime = normalizedStart,
                wakeAction = wakeAction,
            )
        }
    }

    fun buildGeminiPresetPrompt(): String = """
请根据我“零意志力启动困难、易分心、一旦掉出节拍容易整天摆烂”的特点，严格贯彻以下 4 道人×AI 交互夹具，为我编排一套可定时自动触发的「通用预设模板（全天零意志力自动排班）」：到点由 App 自动弹窗叫醒并锁定分心软件，无需我主动做决定。
必须贯彻：
1. 每段只含清晰物理边界与起手动作（`wakeAction`：离开床/沙发、坐下开动前必做的 1 个物理动作）；
2. 反麻药短节拍（每个微块自带真实交付物，若前段爽约 App 会自动降档到 15 分钟热身块防废天）；
3. 排雷检查点（强制核对 72h 截止日与盲点反例）；
4. 全天按 `startTime`（24小时制 `HH:mm`，例如 `08:30` / `09:30` / `14:00` / `16:30` / `20:00`）分布 3~5 个时间段。
最后必须输出一行 `【DFY_PRESET】` 紧跟纯 JSON 数组，格式如下：
【DFY_PRESET】
[
  {
    "id": "slot_morning_1",
    "name": "早间残血启动块",
    "mode": "FOCUS_BLOCK",
    "startTime": "08:30",
    "wakeAction": "倒一杯水坐到书桌前，翻开纸质笔记本写下第1题编号",
    "defaultMin": 15,
    "blocks": [
      {"id":"b1","title":"具体动作1","durationMin":15,"deliverable":"交付物要求","rewardMin":5}
    ],
    "checkpoints": ["答辩必查盲点1", "核对72h截止日"]
  }
]
    """.trim()
}
