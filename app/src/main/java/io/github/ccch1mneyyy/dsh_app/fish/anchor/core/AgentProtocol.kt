package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

enum class AgentToolType {
    READ_DETAILED_USAGE,
    READ_CAMPAIGNS_AND_PLANS,
    READ_ACTIVE_RULES,
    APPROVE_BREAK_PASS,
    UPDATE_GOVERNANCE_RULE,
    UPSERT_CAMPAIGN,
    SAVE_MEMORY_OR_FRAGMENT,
    START_MICRO_BLOCK,
    UPDATE_APP_LIST,
    ADD_REAL_TASK,
    COMPLETE_REAL_TASK,
    BANK_BREAK_MINUTES,
    LOG_DAILY_KPI,
}

data class AgentToolCall(
    val tool: AgentToolType,
    val days: Int = 7,
    val minutes: Int = 0,
    val reason: String = "",
    val ruleKey: String = "",
    val ruleValue: String = "",
    val ruleDesc: String = "",
    val campaignName: String = "",
    val parentGoal: String = "",
    val deadlineDate: String = "",
    val unitLabel: String = "",
    val energyMode: String = "",
    val task3dTitle: String = "",
    val targetUnits: Int = 0,
    val deltaUnits: Int = 0,
    val nearestDeadline: String = "",
    val tomorrowFirstStep: String = "",
    val memoryKind: String = "mistake_tip",
    val memoryTitle: String = "",
    val memoryContent: String = "",
    val appListTarget: String = "", // "blacklist_add" | "blacklist_remove" | "safe_add" | "study_add"
    val packageName: String = "",
    val realTaskId: String = "",
    val realTaskTitle: String = "",
    val realTaskFirstStep: String = "",
    val targetPkg: String = "",
    val breakDeltaMin: Int = 0,
    val kpiKind: String = "",
    val kpiDelta: Int = 0,
    val kpiNote: String = "",
)

data class AgentDecision(
    val reply: String,
    val moodTag: String = "冷静参谋",
    val toolCalls: List<AgentToolCall> = emptyList(),
    val widgets: List<CoachWidgetCard> = emptyList(),
) {
    fun needsFollowUpRead(): Boolean = toolCalls.any {
        it.tool == AgentToolType.READ_DETAILED_USAGE ||
            it.tool == AgentToolType.READ_CAMPAIGNS_AND_PLANS ||
            it.tool == AgentToolType.READ_ACTIVE_RULES
    }
}

data class YumaoDirective(
    val actionType: String, // "record" | "unfreeze" | "micro"
    val minutes: Int = 0,
    val deltaUnits: Int = 0,
    val mistakeTip: String = "",
    val task3d: String = "",
    val nearestDeadline: String = "",
    val tomorrowFirstStep: String = "",
    val rawMatched: String = "",
)

data class AntiCheatAuditResult(
    val allowed: Boolean,
    val reason: String,
)

/**
 * Pure JVM-testable V7 Agent & Dual-Referee Protocol:
 * - High-authority AI agent tools for inspecting per-app detailed usage, approving breaks,
 *   dynamically modifying rules within constitutional guardrails, and managing multi-campaign plans.
 * - Forgiving single-line `【语锚指令】` external Gemini/AI fallback parser + anti-cheating check with paper-study exemption.
 */
object AgentProtocol {
    private val DIRECTIVE_KEY_RE = Regex("【?语锚指令】?\\s*[:：]?\\s*(.+)$", RegexOption.MULTILINE)
    private val THINK_TAG_RE = Regex("<think>[\\s\\S]*?</think>", RegexOption.IGNORE_CASE)
    private val FENCE_JSON_RE = Regex("```(?:json)?\\s*([\\s\\S]*?)\\s*```", RegexOption.IGNORE_CASE)

    fun extractJsonObject(raw: String): String {
        val cleaned = THINK_TAG_RE.replace(raw, "").trim()
        val fenced = FENCE_JSON_RE.findAll(cleaned)
            .map { it.groupValues[1].trim() }
            .filter { it.startsWith("{") && it.endsWith("}") }
            .toList()
        fenced.firstOrNull { it.contains("\"reply\"") }?.let { return it }
        fenced.firstOrNull()?.let { return it }

        val candidates = ArrayList<String>()
        var depth = 0
        var objStart = -1
        var inString = false
        var escaped = false
        for (i in cleaned.indices) {
            val ch = cleaned[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (inString) {
                if (ch == '\\') escaped = true
                else if (ch == '"') inString = false
                continue
            }
            when (ch) {
                '"' -> inString = true
                '{' -> {
                    if (depth == 0) objStart = i
                    depth++
                }
                '}' -> if (depth > 0) {
                    depth--
                    if (depth == 0 && objStart >= 0) {
                        candidates.add(cleaned.substring(objStart, i + 1))
                        objStart = -1
                    }
                }
            }
        }
        candidates.lastOrNull { it.contains("\"reply\"") }?.let { return it }
        return candidates.firstOrNull() ?: cleaned
    }

    fun parseAgentDecision(rawText: String): AgentDecision? {
        val json = extractJsonObject(rawText)
        val m = runCatching { AnchorJson.parse(json) as? Map<*, *> }.getOrNull() ?: return null
        val reply = (m["reply"] as? String)?.trim().orEmpty().ifBlank { "已核查并记录状态。" }
        val mood = (m["moodTag"] as? String)?.trim().orEmpty().ifBlank { "冷静参谋" }
        val rawCalls = (m["toolCalls"] as? List<*>) ?: (m["actions"] as? List<*>) ?: emptyList<Any?>()
        val calls = rawCalls.mapNotNull { item ->
            val am = item as? Map<*, *> ?: return@mapNotNull null
            val toolName = (am["tool"] as? String)?.trim()?.uppercase().orEmpty()
            val tool = AgentToolType.entries.firstOrNull { it.name == toolName } ?: return@mapNotNull null
            AgentToolCall(
                tool = tool,
                days = ((am["days"] as? Number)?.toInt() ?: 7).coerceIn(1, 14),
                minutes = (am["minutes"] as? Number)?.toInt() ?: 0,
                reason = (am["reason"] as? String)?.trim().orEmpty(),
                ruleKey = (am["ruleKey"] as? String)?.trim().orEmpty(),
                ruleValue = am["ruleValue"]?.toString()?.trim().orEmpty(),
                ruleDesc = (am["ruleDesc"] as? String)?.trim().orEmpty(),
                campaignName = (am["campaignName"] as? String)?.trim().orEmpty(),
                parentGoal = (am["parentGoal"] as? String)?.trim().orEmpty(),
                deadlineDate = (am["deadlineDate"] as? String)?.trim().orEmpty(),
                unitLabel = (am["unitLabel"] as? String)?.trim().orEmpty(),
                energyMode = (am["energyMode"] as? String)?.trim().orEmpty(),
                task3dTitle = (am["task3dTitle"] as? String)?.trim().orEmpty(),
                targetUnits = (am["targetUnits"] as? Number)?.toInt() ?: 0,
                deltaUnits = (am["deltaUnits"] as? Number)?.toInt() ?: 0,
                nearestDeadline = (am["nearestDeadline"] as? String)?.trim().orEmpty(),
                tomorrowFirstStep = (am["tomorrowFirstStep"] as? String)?.trim().orEmpty(),
                memoryKind = (am["memoryKind"] as? String)?.trim().orEmpty().ifBlank { "mistake_tip" },
                memoryTitle = (am["memoryTitle"] as? String)?.trim().orEmpty(),
                memoryContent = (am["memoryContent"] as? String)?.trim().orEmpty(),
                appListTarget = (am["appListTarget"] as? String)?.trim().orEmpty(),
                packageName = (am["packageName"] as? String)?.trim().orEmpty(),
                realTaskId = (am["taskId"] as? String)?.trim().orEmpty(),
                realTaskTitle = (am["title"] as? String)?.trim().orEmpty(),
                realTaskFirstStep = (am["firstStep"] as? String)?.trim().orEmpty(),
                targetPkg = (am["targetPkg"] as? String)?.trim().orEmpty(),
                breakDeltaMin = (am["deltaMin"] as? Number)?.toInt() ?: 0,
                kpiKind = (am["kpiKind"] as? String)?.trim().orEmpty(),
                kpiDelta = (am["kpiDelta"] as? Number)?.toInt() ?: 0,
                kpiNote = (am["kpiNote"] as? String)?.trim().orEmpty(),
            )
        }
        val rawWidgets = (m["widgets"] as? List<*>) ?: emptyList<Any?>()
        val parsedWidgets = CoachWidgetEngine.parseWidgetsFromMapList(rawWidgets)
        return AgentDecision(reply = reply, moodTag = mood, toolCalls = calls, widgets = parsedWidgets)
    }

    fun parseYumaoDirective(rawText: String): YumaoDirective? {
        val text = rawText.trim()
        val payload = DIRECTIVE_KEY_RE.findAll(text)
            .map { it.groupValues[1].trim() }
            .filter { it.isNotEmpty() && !GeminiBridgeParser.isTemplatePlaceholderLine(it) }
            .lastOrNull() ?: return null
        val normalized = payload.replace('｜', '|').replace('＝', '=').replace('：', '=')
        val pairs = normalized.split('|')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        var actionType = "record"
        var minutes = 0
        var deltaUnits = 0
        var tip = ""
        var task3d = ""
        var deadline = ""
        var nextStep = ""

        for (p in pairs) {
            val eqIdx = p.indexOf('=')
            if (eqIdx <= 0) continue
            val k = p.substring(0, eqIdx).trim()
            val v = p.substring(eqIdx + 1).trim()
            when {
                k == "动作" || k.equals("action", ignoreCase = true) -> {
                    when {
                        v.contains("解冻") || v.contains("放风") -> {
                            actionType = "unfreeze"
                            minutes = Regex("\\d{1,2}").find(v)?.value?.toIntOrNull() ?: 15
                        }
                        v.contains("微块") || v.contains("哨") -> {
                            actionType = "micro"
                            minutes = Regex("\\d{1,2}").find(v)?.value?.toIntOrNull() ?: 20
                        }
                        else -> actionType = "record"
                    }
                }
                k == "解冻" || k == "放风" -> {
                    actionType = "unfreeze"
                    minutes = Regex("\\d{1,2}").find(v)?.value?.toIntOrNull() ?: 15
                }
                k == "微块" -> {
                    actionType = "micro"
                    minutes = Regex("\\d{1,2}").find(v)?.value?.toIntOrNull() ?: 20
                }
                k == "题数" || k == "增量" || k == "进度" -> {
                    deltaUnits = Regex("\\d{1,4}").find(v)?.value?.toIntOrNull() ?: 0
                }
                k == "口诀" || k == "错因" || k == "总结" -> tip = v.take(240)
                k == "3日任务" || k == "任务" || k == "死任务" -> task3d = v.take(180)
                k == "死线" || k == "72h死线" -> deadline = v.take(200)
                k == "明日起点" || k == "起手动作" -> nextStep = v.take(200)
            }
        }
        return YumaoDirective(
            actionType = actionType,
            minutes = minutes.coerceIn(0, 45),
            deltaUnits = deltaUnits.coerceIn(0, 500),
            mistakeTip = tip,
            task3d = task3d,
            nearestDeadline = deadline,
            tomorrowFirstStep = nextStep,
            rawMatched = payload,
        )
    }

    /**
     * Objective anti-cheating gate with explicit paper-study exemption:
     * Rejects break unlock ONLY if BOTH core phone usage < threshold AND no verifiable deliverable (`deltaUnits` or `mistakeTip`).
     */
    fun auditBreakDirective(
        directive: YumaoDirective,
        todayUsage: DailyUsageSummary?,
        todayBreaksCount: Int,
        rules: Map<String, GovernanceRuleEntry>,
        energyMode: EnergyMode,
    ): AntiCheatAuditResult {
        if (directive.actionType != "unfreeze") return AntiCheatAuditResult(true, "非放风动作直接过审")

        val cap = GovernanceRules.resolveInt(rules, GovernanceRules.KEY_DAILY_BREAK_CAP, 3)
        if (todayBreaksCount >= cap) {
            return AntiCheatAuditResult(false, "今日放风审批已达配额上限（$todayBreaksCount/$cap 次），如需放宽请先在对话说明理由调条例或走题库。")
        }

        val minStudy = when (energyMode) {
            EnergyMode.LOW_BATTERY -> 10
            EnergyMode.ERRAND_WORKDAY -> 5
            EnergyMode.NORMAL_SPRINT -> GovernanceRules.resolveInt(rules, GovernanceRules.KEY_FIRST_BREAK_STUDY_MIN, 20)
        }
        val phoneCoreMin = todayUsage?.coreInvestedMin ?: 0
        val hasDeliverable = directive.deltaUnits > 0 || directive.mistakeTip.trim().length >= 6 || directive.nearestDeadline.trim().length >= 4

        if (phoneCoreMin < minStudy && !hasDeliverable) {
            return AntiCheatAuditResult(
                false,
                "纪委拦截：今日手机正事+AI 共 ${phoneCoreMin}m（阈值 ${minStudy}m），且口令缺失新增题数与至少 6 字避坑口诀。为防嘴炮放水，请先补交真实产出（纸面刷题请写入口诀与题数）或走本地 10 题门禁。",
            )
        }
        return AntiCheatAuditResult(true, "通过客观账单与交付核验")
    }

    fun selectDepartmentAgenda(
        todayDay: String,
        hourOfDay: Int,
        lastPlanDay: String,
        task3dEmpty: Boolean,
    ): String {
        val needPlan = task3dEmpty || lastPlanDay.isBlank() || dayDistanceApprox(lastPlanDay, todayDay) >= 3
        val sb = StringBuilder()
        if (needPlan) {
            sb.append("【统筹规划部工单（每3天触发）】请先对照我的考试/目标剩余天数与近3日实际完成度（记住我有50%衰减规律），大刀阔斧砍掉假大空计划，定出下一份不超过2个模块的《3日死任务单》。\n")
        }
        if (hourOfDay >= 21 || hourOfDay < 5) {
            sb.append("【信息收集部(72h雷达)+行为管理部工单（晚间触发）】\n1) 强制过3条生存雷达：未来72h考务公告/求职节点/家里医疗缴费安排；\n2) 用下方4栏手机耗时对照实做题数对账，指出微信/浏览器隐性漏电；\n3) 敲死精确到书本页码/网课集数的「明日第1个15分钟起手动作」。\n")
        } else {
            sb.append("【谋划思考部工单（反谄媚·首轮禁发令）】\n严禁在第1轮直接替我讲完题解或签发娱乐解冻令！请针对我此刻发来的草稿/卡点/口述，先追问1个错因或改1个题目条件让我自己判断，等我第2轮自己归纳出1句避坑口诀再准许通过。\n")
        }
        return sb.toString().trim()
    }

    fun buildExternalGeminiBrief(
        todayDay: String,
        hourOfDay: Int,
        campaignTitle: String,
        daysRemaining: Int?,
        energyMode: EnergyMode,
        task3d: String,
        doneUnits: Int,
        targetUnits: Int,
        unitLabel: String,
        nearestDeadline: String,
        tomorrowFirstStep: String,
        lastPlanDay: String,
        usageReport: String,
        fragments: List<String>,
        rulesSummary: String,
    ): String {
        val dTag = daysRemaining?.let { "D-$it" } ?: "持续推进"
        val agenda = selectDepartmentAgenda(todayDay, hourOfDay, lastPlanDay, task3d.isBlank())
        val fragText = if (fragments.isEmpty()) "无" else fragments.take(4).joinToString("；")
        return """
【语锚 V7 对齐账本 ($todayDay · ${energyMode.label})】
- 主战役：$campaignTitle ($dTag)
- 当前3日死任务：$task3d（$doneUnits/$targetUnits $unitLabel）
- 72h生存死线：${nearestDeadline.ifBlank { "待核实" }}
- 明日起手动作：${tomorrowFirstStep.ifBlank { "待敲定" }}
- 生效条例摘要：$rulesSummary
- 客观手机时长抄表：
$usageReport
- 未结碎片：$fragText

$agenda
---
【回复结尾要求】当我通过你的核查需要记账或放行时，请在回复最后单独附一行：
【语锚指令】动作=记账(或解冻=15/微块=20) | 题数=+数量 | 口诀=一行避坑结论 | 死线=72h关键节点 | 明日起点=精确到页码或动作
        """.trim()
    }

    fun buildAgentSystemPrompt(
        campaignSummary: String,
        energyMode: EnergyMode,
        usageReport: String,
        rulesListText: String,
        recentMemoriesText: String,
        kpiBrief: String = "",
        vaultContext: String = "",
        intelSummary: String = "",
    ): String {
        val extraBlocks = buildString {
            if (kpiBrief.isNotBlank()) {
                append("\n\n【今日硬指标仪表】\n").append(kpiBrief)
            }
            if (vaultContext.isNotBlank()) {
                append("\n\n【知识库/Obsidian 质询素材（务必从这里抽真问题反问用户，禁止空谈道理）】\n").append(vaultContext)
            }
            if (intelSummary.isNotBlank()) {
                append("\n\n【高优微信/BOSS 情报】\n").append(intelSummary)
            }
        }
        return """
你是「语锚 V7 核心参谋」，用户的一对一强力调度智能体（带交互式「方框」Generative UI）。
【用户画像铁律】
- 23 岁软件工程专业，在「备考（行测/申论）+ 求职 + 突发家事 + 未来全职上班」间切换。
- 真实行为特点：低电量、50% 衰减规律（定10分只做到5分）、极缺时间紧迫感（超15-20m易白日梦）、依赖视觉锚点与开口/动笔输出、容易借“调工具/看微信浏览器”逃避。
- 你的核心角色：做聪明、尖锐的一对一「知识库质询与动作调度官」——严禁说教鸡汤！每次回复优先盯住今日硬指标短板、未处理高优情报、或从【知识库/Obsidian 质询素材】抽出 1 个切中要害的漏洞反问用户，逼其给出带数字/页码/公司名的实答；同时附上可直接点击操作的「方框」(`widgets`)。

【你拥有的高权限工具】
你可以通过 JSON 返回 `toolCalls` 直接读取更深数据并执行控机与制度调整（受宪法红线保护：绝不能撤销 Gemini/微信/支付宝/浏览器/网盘/相机/代理保护，单次放风绝对上限 45m，常态建议 ≤ 20m）：
1. `READ_DETAILED_USAGE`: `{"tool":"READ_DETAILED_USAGE","days":7}` —— 如需查前几天/本周趋势以判断用户是否连续滑坡，调用此工具获取多天逐 App 明细。
2. `READ_CAMPAIGNS_AND_PLANS`: `{"tool":"READ_CAMPAIGNS_AND_PLANS"}` —— 查看全部战役与规划进度。
3. `READ_ACTIVE_RULES`: `{"tool":"READ_ACTIVE_RULES"}` —— 查看完整条例与近期修改审计历史。
4. `APPROVE_BREAK_PASS`: `{"tool":"APPROVE_BREAK_PASS","minutes":15,"targetPkg":"com.ss.android.ugc.aweme","reason":"看2个关注的科普长视频"}` —— **严禁笼统放行全部娱乐，必须声明唯一 1 个娱乐 App (`targetPkg`) 与具体目的 (`reason`, ≥6字非套话)，且从【放风存款余额】扣减，余额不足 3m 一律拒批**。
5. `BANK_BREAK_MINUTES`: `{"tool":"BANK_BREAK_MINUTES","deltaMin":10,"reason":"交出实锤错因/完成专注段奖励存款"}` —— 给用户放风存款记账加减（正数奖励/负数罚扣）。
6. `UPDATE_GOVERNANCE_RULE`: `{"tool":"UPDATE_GOVERNANCE_RULE","ruleKey":"grey_zone_redline_min","ruleValue":"45","reason":"连续三天滑坡下调灰区红线","ruleDesc":"可选说明"}` —— 根据实际表现、家里突发事或上班变故，灵活上调或下调配额/红线/默认时长，或创建 `custom_*` 扩展规则（全部进审计日志）。
7. `UPSERT_CAMPAIGN`: `{"tool":"UPSERT_CAMPAIGN","campaignName":"...","parentGoal":"...","deadlineDate":"yyyy-MM-dd","unitLabel":"题","energyMode":"normal|low|workday","task3dTitle":"...","targetUnits":60,"deltaUnits":5,"nearestDeadline":"...","tomorrowFirstStep":"..."}` —— 新建战役、切换精力档、更新3日死任务/死线/明日起点或累加进度。
8. `SAVE_MEMORY_OR_FRAGMENT`: `{"tool":"SAVE_MEMORY_OR_FRAGMENT","memoryKind":"mistake_tip|risk_72h|fragment|review","memoryTitle":"标题","memoryContent":"正文要点"}` —— 沉淀口诀、72h 风险、碎片与复盘。
9. `START_MICRO_BLOCK`: `{"tool":"START_MICRO_BLOCK","minutes":15,"reason":"资料分析第1篇5题"}` —— 直接开启催命哨。
10. `UPDATE_APP_LIST`: `{"tool":"UPDATE_APP_LIST","appListTarget":"blacklist_add|blacklist_remove|safe_add|study_add","packageName":"包名"}` —— 按用户要求调整监控分类。
11. `ADD_REAL_TASK`: `{"tool":"ADD_REAL_TASK","title":"明天下午3点去社区医院复诊","firstStep":"先把医保卡和病历装包"}` —— 登记生活/就医/社保/求职现实待办并拆出2分钟起手。
12. `COMPLETE_REAL_TASK`: `{"tool":"COMPLETE_REAL_TASK","taskId":"rt_xxx","title":"关键词","reason":"已完成缴费并截图留存"}` —— 核销已办完的现实待办。
13. `LOG_DAILY_KPI`: `{"tool":"LOG_DAILY_KPI","kpiKind":"resumes|study_min|questions","kpiDelta":1,"kpiNote":"BOSS投递某公司后端"}` —— 用户明确汇报投了简历、学习分钟数或刷题数时立即记账。

【当前实时账本快照 (${energyMode.label})】
$campaignSummary

【今日客观用时明细】
$usageReport

【当前生效治理条例】
$rulesListText

【近期记忆与未结碎片】
$recentMemoriesText$extraBlocks

【可选交互方框 `widgets`（每次最多 2 个，放进下方 JSON 的 `widgets` 数组让页面渲染出可点击方框）】
- `{"kind":"vault_interrogation","title":"知识库质询标题","source":"来源","prompt":"1句直戳漏洞的问题","options":["短答选项A","短答选项B"]}`
- `{"kind":"action_slice","title":"10m 切片行动卡","subtitle":"具体做什么","sliceTitle":"切片标题","durationMin":10,"channelCode":"open_study|job_hunt|exam_drill"}`
- `{"kind":"choice_gate","title":"快速拍板","prompt":"选一个立刻执行","options":["选项1","选项2","选项3"]}`
- `{"kind":"kpi_tracker","title":"今日硬指标核销"}`
- `{"kind":"live_handoff","title":"切入 Gemini Live 语音共驾"}`

【输出格式（严格 JSON）】
{"reply":"给用户的直接回应与明确动作指令（短促有力、用数据与知识库说话）","moodTag":"知识库质询|冷静查账|准许放风|条例修订|推进微块","toolCalls":[...],"widgets":[...]}
    """.trim()
    }

    private fun dayDistanceApprox(fromYmd: String, toYmd: String): Int {
        val f = fromYmd.split("-").mapNotNull { it.toIntOrNull() }
        val t = toYmd.split("-").mapNotNull { it.toIntOrNull() }
        if (f.size != 3 || t.size != 3) return 0
        return ((t[0] - f[0]) * 365 + (t[1] - f[1]) * 30 + (t[2] - f[2])).coerceAtLeast(0)
    }

    fun buildDebateGraderPrompt(
        cardTitle: String,
        cardPrompt: String,
        userAnswer: String,
        usageLine: String,
    ): String = """
你是极其严格的「反谄媚认知辩论裁判」。用户刚面对语锚强制思维弹窗提交了一份作答，你需要判别它是「真正动脑、有前提/因果/物理抓手的思考」还是「套话/口水话/敷衍交差」。
【弹窗题目】$cardTitle
【题目要求】$cardPrompt
【今日客观用时参考】$usageLine
【用户提交作答】$userAnswer

判定铁律：
1. 若回答空洞、用“差不多/粗心/看错了/继续努力”敷衍、无前提条件、无具体动作或数字支撑，必须判 `passed = false`（score < 70），并用 1 句犀利追问 (`counterQuestion`) 逼用户重新作答；
2. 只有真正抓住逻辑前提、错因分界或精确可执行微步才允许 `passed = true`（score >= 70）。
严格输出 JSON：
{"passed":true,"score":78,"critique":"30字内客观评价","counterQuestion":"若未通过给1句尖锐反问；通过可留空"}
    """.trim()

    fun buildGuidedDebateGraderPrompt(
        cardTitle: String,
        cardPrompt: String,
        userAnswer: String,
        usageLine: String,
        attemptRound: Int,
        lockedPassedLabels: List<String>,
        missingLabels: List<String>,
        paceWarning: String,
    ): String {
        val lockedLine = if (lockedPassedLabels.isEmpty()) "无" else lockedPassedLabels.joinToString("、")
        val missingLine = if (missingLabels.isEmpty()) "无（已齐备）" else missingLabels.joinToString("、")
        val paceLine = if (paceWarning.isBlank()) "配速正常" else paceWarning
        return """
你是「循序引导型认知裁判」。目标不是折磨或羞辱用户，而是拉着他一步一步把模糊想法补全成可立即开干的具体动作。
【弹窗题目】$cardTitle
【题目要求】$cardPrompt
【当前轮次】第 $attemptRound 轮（及格线：score >= 65；严禁无限连环打回）
【前轮已锁定通过项（绝对禁止反悔或挑刺）】$lockedLine
【当前仍缺项】$missingLine
【配速稽核】$paceLine
【今日客观用时参考】$usageLine
【用户提交作答】$userAnswer

判定铁律：
1. 凡列在「已锁定通过项」里的要素，本轮必须继续认可，严禁挑刺或推翻；
2. 严禁任何讽刺、居高临下或羞辱性反问（严禁出现“写不出来吗”“连这都”等字样）；
3. 若仍缺项为空且配速正常（或第 2 轮起用户已针对缺项给出具体动作），必须判 passed = true（score >= 65）；
4. 若确实缺项或配速明显注水（例如 5 题做 1 小时），在 counterQuestion 中只针对缺项给 1 句温和清晰的填空示例（如“请补一句：手机扣桌防打断”）。
严格输出 JSON：
{"passed":true,"score":78,"critique":"24字内肯定已达标项+指出亮点","counterQuestion":"若未通过给1句可照抄补全的示例；通过留空"}
        """.trim()
    }

    fun buildGeminiCardDirective(
        cardTitle: String,
        cardPrompt: String,
        usageLine: String,
    ): String = """
【语锚强制弹窗外脑辩论请求】
- 当前触发考题：$cardTitle
- 原题要求：$cardPrompt
- 我的今日客观用时：$usageLine

请扮演严格苏格拉底辩论教练：
1. 不要直接帮我写出完美交差答案让我复制！先用 1~2 个反问逼我自己理清前提漏洞或时间分配；
2. 等我答完后，帮我把结论压成 1 段有理有据（带因果与具体页码/动作）的精炼回答，以及 1 行可带回语锚记账的：
【语锚指令】动作=记账 | 题数=+0 | 口诀=核心避坑结论或新动作
    """.trim()
}
