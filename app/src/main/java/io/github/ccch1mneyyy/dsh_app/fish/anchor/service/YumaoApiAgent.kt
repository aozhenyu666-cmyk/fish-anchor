package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AgentDecision
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AgentProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AgentToolCall
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AgentToolType
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorJson
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ApiProviderPresets
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BreakBankPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EnergyMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GovernanceRules
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.YumaoDirective
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.CampaignRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.Executors

/**
 * V7 High-Authority OpenAI-compatible API Agent + External Gemini Handoff & Directive Executor.
 */
object YumaoApiAgent {
    private val exec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "YumaoApiAgentWorker").apply { isDaemon = true }
    }

    @Volatile var lastApiProbeOk: Boolean? = null
        private set
    @Volatile var lastApiProbeLatencyMs: Int? = null
        private set
    @Volatile var lastApiProbeNote: String = "未实测"
        private set

    fun testApiConnectionAsync(
        context: Context,
        onResult: (ok: Boolean, latencyMs: Int, detail: String) -> Unit,
    ) {
        val app = context.applicationContext ?: context
        val key = YumaoPrefs.apiKey(app).trim()
        if (key.isEmpty()) {
            lastApiProbeOk = false
            lastApiProbeLatencyMs = null
            lastApiProbeNote = "未填写 API Key"
            onResult(false, 0, lastApiProbeNote)
            return
        }
        val baseUrl = YumaoPrefs.apiBaseUrl(app)
        val model = YumaoPrefs.apiModel(app)
        exec.execute {
            val t0 = System.currentTimeMillis()
            val (ok, raw, err) = callChatCompletions(
                baseUrl = baseUrl,
                apiKey = key,
                model = model,
                messages = listOf(mapOf("role" to "user", "content" to "只回复OK")),
            )
            val rtt = (System.currentTimeMillis() - t0).toInt().coerceAtLeast(1)
            lastApiProbeOk = ok
            lastApiProbeLatencyMs = if (ok) rtt else null
            lastApiProbeNote = if (ok) "连通成功 · ${rtt}ms (${model}) · 回执:${raw.take(16)}" else "失败(${rtt}ms): $err"
            onResult(ok, rtt, lastApiProbeNote)
        }
    }

    fun sendUserMessage(
        context: Context,
        userText: String,
        onComplete: (ok: Boolean, statusNote: String) -> Unit,
    ) {
        val app = context.applicationContext ?: context
        val trimmed = userText.trim()
        if (trimmed.isEmpty()) {
            onComplete(false, "输入为空")
            return
        }
        val db = YumaoDb.get(app)
        db.appendChatMessage(role = "user", content = trimmed)

        // If user pasted a direct 【语锚指令】 in chat, handle it locally immediately without requiring API!
        val inlineDir = AgentProtocol.parseYumaoDirective(trimmed)
        if (inlineDir != null) {
            val (ok, summary, badges) = executeDirective(app, inlineDir)
            db.appendChatMessage(
                role = "assistant",
                content = summary,
                toolBadges = badges,
                moodTag = if (ok) "本地核销" else "纪委拦截",
            )
            onComplete(ok, summary)
            return
        }

        val apiKey = YumaoPrefs.apiKey(app)
        if (apiKey.isBlank()) {
            val msg = "当前未配置模型 API，已将消息记入本地记录；你可以点顶部「⚙️ 配置与测活 API」填入 DeepSeek / 硅基流动 / Gemini Key 后直接在此原生对话调度，也可点底部「进 Gemini」。"
            db.appendChatMessage(role = "assistant", content = msg, moodTag = "离线模式")
            onComplete(false, msg)
            return
        }

        exec.execute {
            runCatching {
                UsageStatsCollector.collectRecentDaysSync(app, daysBack = 1)
                val sysPrompt = buildSystemPrompt(app)
                val history = db.recentChatMessages(16).map { msg ->
                    val r = if (msg.role == "user") "user" else "assistant"
                    mapOf("role" to r, "content" to msg.content)
                }

                val messages1 = ArrayList<Map<String, String>>().apply {
                    add(mapOf("role" to "system", "content" to sysPrompt))
                    addAll(history)
                }
                val (ok1, raw1, err1) = callChatCompletions(
                    baseUrl = YumaoPrefs.apiBaseUrl(app),
                    apiKey = apiKey,
                    model = YumaoPrefs.apiModel(app),
                    messages = messages1,
                )
                if (!ok1) {
                    db.appendChatMessage(
                        role = "assistant",
                        content = "API 请求失败：$err1\n（本地统计、催命哨与外接 Gemini 口令导入仍可正常使用）",
                        moodTag = "连接异常",
                    )
                    onComplete(false, err1)
                    return@runCatching
                }

                val dec1 = AgentProtocol.parseAgentDecision(raw1)
                if (dec1 == null) {
                    db.appendChatMessage(role = "assistant", content = raw1.take(1800), moodTag = "纯文本回复")
                    onComplete(true, "已收到回复")
                    return@runCatching
                }

                // Follow-up round ONLY if AI requested deep read tools (`READ_DETAILED_USAGE`, etc.)
                val finalDec: AgentDecision
                val extraReadBadges = ArrayList<String>()
                if (dec1.needsFollowUpRead()) {
                    val toolOutputs = executeReadTools(app, dec1.toolCalls, extraReadBadges)
                    val messages2 = ArrayList(messages1).apply {
                        add(mapOf("role" to "assistant", "content" to raw1))
                        add(
                            mapOf(
                                "role" to "user",
                                "content" to "【工具读取结果回执】\n$toolOutputs\n请基于以上真实明细给出最终结论和严格 JSON（不要再发 READ_ 工具调用）。",
                            ),
                        )
                    }
                    val (ok2, raw2, _) = callChatCompletions(
                        baseUrl = YumaoPrefs.apiBaseUrl(app),
                        apiKey = apiKey,
                        model = YumaoPrefs.apiModel(app),
                        messages = messages2,
                    )
                    finalDec = if (ok2) {
                        AgentProtocol.parseAgentDecision(raw2) ?: AgentDecision(reply = raw2.take(1800))
                    } else {
                        dec1
                    }
                } else {
                    finalDec = dec1
                }

                val writeBadges = executeWriteTools(app, finalDec.toolCalls)
                val allBadges = (extraReadBadges + writeBadges).distinct()
                db.appendChatMessage(
                    role = "assistant",
                    content = finalDec.reply,
                    toolBadges = allBadges,
                    moodTag = finalDec.moodTag,
                )
                onComplete(true, finalDec.reply)
            }.onFailure { t ->
                val err = t.message ?: t.javaClass.simpleName
                db.appendChatMessage(role = "assistant", content = "对话处理异常：$err", moodTag = "异常降级")
                onComplete(false, err)
            }
        }
    }

    private fun buildSystemPrompt(app: Context): String {
        val db = YumaoDb.get(app)
        val c = db.activeCampaign()
        val dTag = c.daysRemaining()?.let { "D-$it" } ?: "持续"
        val campaignSummary = buildString {
            append("- 激活战役：${c.name} ($dTag ｜ 目标日期 ${c.deadlineDate})\n")
            append("- 长期北极星：${c.parentGoal}\n")
            append("- 当前3日死任务：${c.task3dTitle}（进度 ${c.doneUnits}/${c.targetUnits} ${c.unitLabel}）\n")
            append("- 72h 最近死线：${c.nearestDeadline}\n")
            append("- 明日15m起点：${c.tomorrowFirstStep}\n")
            append("- 🏦 放风存款余额：${YumaoPrefs.breakBankBalanceMin(app)}m（仅限单App申报支取，不可无存款放风）\n")
            val activeBreakPkg = YumaoPrefs.activeBreakPkg(app)
            if (activeBreakPkg.isNotBlank() && YumaoPrefs.tempUnfreezeUntilWallMs(app) > System.currentTimeMillis()) {
                append("- 🔓 正在放风：${YumaoPrefs.activeBreakLabel(app)}（${YumaoPrefs.activeBreakPurpose(app)}）\n")
            }
            append("- 今日已审批放风次数：${db.countTodayBreaks()} 次")
        }
        val usageReport = UsageStatsCollector.buildDetailedReportForAgent(app, days = 1)
        val rulesText = db.listRules().joinToString("\n") { r ->
            val bound = if (r.minBound != null && r.maxBound != null) " [${r.minBound}..${r.maxBound}]" else ""
            "• ${r.key}=${r.valueStr}$bound (${r.description})"
        }
        val realBrief = db.buildRealTasksBriefForAgent()
        val memoriesText = buildString {
            append("【未结现实事务（务必盯防拖延或遗忘）】\n").append(realBrief).append("\n\n")
            val memLines = db.listMemories(limit = 12).joinToString("\n") { m ->
                val st = if (m.resolved) "已结" else "待办"
                "• [${m.kind}/$st] ${m.title}：${m.content.take(100)}"
            }.ifBlank { "暂无历史记忆" }
            append(memLines)
        }

        return AgentProtocol.buildAgentSystemPrompt(
            campaignSummary = campaignSummary,
            energyMode = c.energyMode,
            usageReport = usageReport,
            rulesListText = rulesText,
            recentMemoriesText = memoriesText,
        )
    }

    private fun executeReadTools(
        app: Context,
        calls: List<AgentToolCall>,
        badgesOut: MutableList<String>,
    ): String {
        val db = YumaoDb.get(app)
        val sb = StringBuilder()
        for (call in calls) {
            when (call.tool) {
                AgentToolType.READ_DETAILED_USAGE -> {
                    badgesOut.add("📊 读取近${call.days}天分App用时")
                    sb.append(UsageStatsCollector.buildDetailedReportForAgent(app, call.days)).append("\n\n")
                }
                AgentToolType.READ_CAMPAIGNS_AND_PLANS -> {
                    badgesOut.add("🗺️ 读取全部战役与规划")
                    db.listCampaigns().forEach { c ->
                        sb.append("• [${if (c.isActive) "激活" else "待命"}] ${c.name} | 死线=${c.deadlineDate} | 3日任务=${c.task3dTitle} (${c.doneUnits}/${c.targetUnits}${c.unitLabel}) | 明日起点=${c.tomorrowFirstStep}\n")
                    }
                    sb.append("\n")
                }
                AgentToolType.READ_ACTIVE_RULES -> {
                    badgesOut.add("📜 读取条例与变更审计")
                    db.listRules().forEach { r ->
                        sb.append("• ${r.key}=${r.valueStr} (${r.description})\n")
                    }
                    db.listRuleAuditLogs(8).forEach { a ->
                        sb.append("  审计: ${a.ruleKey} ${a.oldValue}->${a.newValue} (${a.actor}: ${a.reason})\n")
                    }
                    sb.append("\n")
                }
                else -> Unit
            }
        }
        return sb.toString().ifBlank { "无读取明细" }
    }

    private fun executeWriteTools(app: Context, calls: List<AgentToolCall>): List<String> {
        val db = YumaoDb.get(app)
        val badges = ArrayList<String>()

        // Apply governance rule updates BEFORE break approval so adjusted caps/limits take effect immediately
        val ordered = calls.sortedBy { if (it.tool == AgentToolType.UPDATE_GOVERNANCE_RULE) 0 else 1 }

        for (call in ordered) {
            val rules = db.rulesMap()
            when (call.tool) {
                AgentToolType.APPROVE_BREAK_PASS -> {
                    val cap = GovernanceRules.resolveInt(rules, GovernanceRules.KEY_DAILY_BREAK_CAP, 3)
                    val usedBreaks = db.countTodayBreaks()
                    if (usedBreaks >= cap) {
                        badges.add("🚫 达今日放风上限($usedBreaks/$cap)")
                    } else {
                        val maxRule = GovernanceRules.resolveInt(rules, GovernanceRules.KEY_MAX_BREAK_MIN, 20).coerceIn(5, 45)
                        val defaultMin = GovernanceRules.resolveInt(rules, GovernanceRules.KEY_DEFAULT_BREAK_MIN, 15)
                        val reqMin = if (call.minutes > 0) call.minutes else defaultMin
                        val bal = YumaoPrefs.breakBankBalanceMin(app)
                        val resolvedPair = resolveSingleBlacklistTarget(app, call.targetPkg, call.reason)
                        val check = BreakBankPolicy.evaluateWithdrawal(
                            currentBalance = bal,
                            requestedMin = reqMin,
                            maxSingleBreakMin = maxRule,
                            targetPkg = resolvedPair?.first.orEmpty(),
                            rawPurpose = call.reason,
                        )
                        if (!check.allowed) {
                            badges.add("🛡️ 拒批：${check.reason.take(32)}")
                        } else {
                            val (pkg, label) = resolvedPair!!
                            YumaoPrefs.setBreakBankBalanceMin(app, check.remainingBankMin)
                            EntertainmentFreezeController.tempUnfreezeSingleAppForMinutes(
                                context = app,
                                targetPkg = pkg,
                                targetLabel = label,
                                minutes = check.grantedMin,
                                purpose = call.reason,
                            )
                            db.saveMemory(
                                kind = "unlock_gemini",
                                title = "放风 ${check.grantedMin}m -> $label (余${check.remainingBankMin}m)",
                                content = call.reason,
                            )
                            badges.add("🔓 单App放风 $label ${check.grantedMin}m（余${check.remainingBankMin}m）")
                        }
                    }
                }
                AgentToolType.BANK_BREAK_MINUTES -> {
                    val delta = call.breakDeltaMin.coerceIn(-30, 30)
                    val newBal = YumaoPrefs.addBreakBankMinutes(app, delta)
                    val sign = if (delta >= 0) "+$delta" else "$delta"
                    badges.add("🏦 放风存款 ${sign}m（余额 ${newBal}m）")
                }
                AgentToolType.UPDATE_GOVERNANCE_RULE -> {
                    val (ok, msg) = db.updateRuleWithAudit(
                        ruleKey = call.ruleKey,
                        newValue = call.ruleValue,
                        actor = "api_agent",
                        reason = call.reason.ifBlank { "对话动态调整" },
                        description = call.ruleDesc,
                    )
                    badges.add(if (ok) "⚖️ 调条例 ${call.ruleKey}=${call.ruleValue}" else "🛡️ 护栏拦截：${msg.take(28)}")
                }
                AgentToolType.UPSERT_CAMPAIGN -> {
                    val cur = db.activeCampaign()
                    val nextMode = if (call.energyMode.isNotBlank()) EnergyMode.fromCode(call.energyMode) else cur.energyMode
                    val nextTarget = if (call.targetUnits > 0) call.targetUnits else cur.targetUnits
                    val nextDone = (cur.doneUnits + call.deltaUnits.coerceAtLeast(0)).coerceAtLeast(0)
                    val nextRow = CampaignRow(
                        id = if (call.campaignName.isNotBlank() && call.campaignName != cur.name) {
                            "camp_${System.currentTimeMillis().toString(36)}"
                        } else cur.id,
                        parentGoal = call.parentGoal.ifBlank { cur.parentGoal },
                        name = call.campaignName.ifBlank { cur.name },
                        deadlineDate = call.deadlineDate.ifBlank { cur.deadlineDate },
                        unitLabel = call.unitLabel.ifBlank { cur.unitLabel },
                        energyMode = nextMode,
                        task3dTitle = call.task3dTitle.ifBlank { cur.task3dTitle },
                        targetUnits = nextTarget,
                        doneUnits = if (call.campaignName.isNotBlank() && call.campaignName != cur.name) 0 else nextDone,
                        nearestDeadline = call.nearestDeadline.ifBlank { cur.nearestDeadline },
                        tomorrowFirstStep = call.tomorrowFirstStep.ifBlank { cur.tomorrowFirstStep },
                        lastPlanDay = if (call.task3dTitle.isNotBlank()) YumaoDb.todayKey() else cur.lastPlanDay,
                        lastReviewDay = cur.lastReviewDay,
                        isActive = true,
                        updatedAt = System.currentTimeMillis(),
                    )
                    db.upsertCampaign(nextRow, makeActive = true)
                    badges.add("🗺️ 更新战役与死任务")
                }
                AgentToolType.SAVE_MEMORY_OR_FRAGMENT -> {
                    val title = call.memoryTitle.ifBlank { call.memoryContent.take(24) }
                    if (title.isNotBlank()) {
                        db.saveMemory(
                            kind = call.memoryKind,
                            title = title,
                            content = call.memoryContent.ifBlank { title },
                            deltaUnits = call.deltaUnits,
                        )
                        badges.add("📝 存入${call.memoryKind}")
                    }
                }
                AgentToolType.START_MICRO_BLOCK -> {
                    val defMin = GovernanceRules.resolveInt(rules, GovernanceRules.KEY_MICRO_DEFAULT_MIN, 20)
                    val mins = (if (call.minutes > 0) call.minutes else defMin).coerceIn(5, 45)
                    val label = call.reason.ifBlank { db.activeCampaign().task3dTitle.take(24) }
                    val (started, _) = MicroBlockService.startOrResume(app, mins, label)
                    badges.add(if (started) "⏱️ 启动 ${mins}m 催命哨" else "⏱️ 延续当前催命哨")
                }
                AgentToolType.UPDATE_APP_LIST -> {
                    val pkg = call.packageName.trim()
                    if (pkg.isNotEmpty()) {
                        when (call.appListTarget.lowercase()) {
                            "blacklist_add" -> {
                                if (ProtectedAppPolicy.isConstitutionalProtected(pkg, app.packageName, YumaoPrefs.extraSafePackages(app))) {
                                    badges.add("🛡️ 禁止冻结保护应用 $pkg")
                                } else {
                                    YumaoPrefs.setBlacklistPackages(app, YumaoPrefs.blacklistPackages(app) + pkg)
                                    EntertainmentFreezeController.freezeBlacklist(app, "agent_add")
                                    badges.add("🔒 加黑名单 $pkg")
                                }
                            }
                            "blacklist_remove" -> {
                                YumaoPrefs.setBlacklistPackages(app, YumaoPrefs.blacklistPackages(app).filterNot { it == pkg })
                                EntertainmentFreezeController.unfreezeAllForRecovery(app, "agent_remove_$pkg")
                                badges.add("✓ 移出黑名单 $pkg")
                            }
                            "safe_add" -> {
                                YumaoPrefs.setExtraSafePackages(app, YumaoPrefs.extraSafePackages(app) + pkg)
                                badges.add("🛡️ 加保护白名单 $pkg")
                            }
                            "study_add" -> {
                                YumaoPrefs.setStudyToolPackages(app, YumaoPrefs.studyToolPackages(app) + pkg)
                                badges.add("📚 加正事工具 $pkg")
                            }
                        }
                    }
                }
                AgentToolType.ADD_REAL_TASK -> {
                    val rawTitle = call.realTaskTitle.ifBlank { call.reason }.trim()
                    if (rawTitle.isNotEmpty()) {
                        val row = db.addRealWorldTask(rawInput = rawTitle, firstStepOverride = call.realTaskFirstStep)
                        badges.add("📌 登记现实事(${row.dueLabel})")
                    }
                }
                AgentToolType.COMPLETE_REAL_TASK -> {
                    val openList = db.listOpenRealTasks(20)
                    val matched = openList.firstOrNull { it.id == call.realTaskId }
                        ?: openList.firstOrNull {
                            call.realTaskTitle.isNotBlank() && it.title.contains(call.realTaskTitle, ignoreCase = true)
                        }
                    if (matched != null) {
                        db.completeRealWorldTask(matched.id, call.reason.ifBlank { "Agent核销" })
                        badges.add("✅ 销账现实事：${matched.title.take(12)}")
                    }
                }
                else -> Unit
            }
        }
        return badges
    }

    fun executeDirective(context: Context, directive: YumaoDirective): Triple<Boolean, String, List<String>> {
        val app = context.applicationContext ?: context
        val db = YumaoDb.get(app)
        val rules = db.rulesMap()
        val cur = db.activeCampaign()
        val badges = ArrayList<String>()

        if (directive.actionType == "unfreeze") {
            val summary = UsageStatsCollector.collectRecentDaysSync(app, daysBack = 0)
                ?: db.summarizeDays(1).firstOrNull()
            val audit = AgentProtocol.auditBreakDirective(
                directive = directive,
                todayUsage = summary,
                todayBreaksCount = db.countTodayBreaks(),
                rules = rules,
                energyMode = cur.energyMode,
            )
            if (!audit.allowed) {
                return Triple(false, audit.reason, listOf("🚫 纪委防嘴炮拦截"))
            }
        }

        // Update campaign progress / dead-task / deadline / starter step
        if (directive.deltaUnits > 0 || directive.task3d.isNotBlank() ||
            directive.nearestDeadline.isNotBlank() || directive.tomorrowFirstStep.isNotBlank()
        ) {
            val next = cur.copy(
                doneUnits = cur.doneUnits + directive.deltaUnits,
                task3dTitle = directive.task3d.ifBlank { cur.task3dTitle },
                nearestDeadline = directive.nearestDeadline.ifBlank { cur.nearestDeadline },
                tomorrowFirstStep = directive.tomorrowFirstStep.ifBlank { cur.tomorrowFirstStep },
                lastPlanDay = if (directive.task3d.isNotBlank()) YumaoDb.todayKey() else cur.lastPlanDay,
                lastReviewDay = YumaoDb.todayKey(),
            )
            db.upsertCampaign(next, makeActive = true)
            if (directive.deltaUnits > 0) badges.add("+${directive.deltaUnits}${cur.unitLabel}")
            if (directive.task3d.isNotBlank()) badges.add("🗺️ 更新3日死任务")
            if (directive.tomorrowFirstStep.isNotBlank()) badges.add("📍 更新明日起点")
        }

        if (directive.mistakeTip.isNotBlank()) {
            db.saveMemory(
                kind = "mistake_tip",
                title = "口诀：${directive.mistakeTip.take(28)}",
                content = directive.mistakeTip,
                deltaUnits = directive.deltaUnits,
            )
            badges.add("📝 记入口诀")
        }

        val actionMsg = when (directive.actionType) {
            "unfreeze" -> {
                val maxRule = GovernanceRules.resolveInt(rules, GovernanceRules.KEY_MAX_BREAK_MIN, 20).coerceIn(5, 45)
                val dur = (if (directive.minutes > 0) directive.minutes else 15).coerceIn(1, maxRule)
                val (ready, code) = EntertainmentFreezeController.isShizukuReady()
                if (!ready) {
                    badges.add("⚠️ Shizuku离线($code)")
                    "口令数据已记账，但当前 Shizuku 未激活（$code），请先点总库激活 Shizuku 再解锁娱乐软件。"
                } else {
                    EntertainmentFreezeController.tempUnfreezeForMinutes(app, dur, "directive_unfreeze")
                    db.saveMemory("unlock_gemini", "外部AI口令放风 ${dur}m", directive.mistakeTip.ifBlank { directive.rawMatched })
                    badges.add("🔓 放风 ${dur}m")
                    "核验通过！已临时放风 $dur 分钟（闹钟到点自动重新灰显挂起），进度已同步记入账本。"
                }
            }
            "micro" -> {
                val dur = directive.minutes.coerceIn(5, 45)
                val (started, _) = MicroBlockService.startOrResume(app, dur, cur.task3dTitle.take(24))
                badges.add(if (started) "⏱️ 启动 ${dur}m 催命哨" else "⏱️ 延续当前催命哨")
                "已同步口令并运行 ${dur} 分钟催命哨，到点响铃交差。"
            }
            else -> "已将本次复盘与口令变更记入本地 SQLite 账本。"
        }
        return Triple(true, actionMsg, badges)
    }

    fun copyExternalBriefAndLaunchGemini(context: Context): Pair<Boolean, String> {
        val app = context.applicationContext ?: context
        val db = YumaoDb.get(app)
        val c = db.activeCampaign()
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai"))
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val today = YumaoDb.todayKey(cal.timeInMillis)
        val usageReport = UsageStatsCollector.buildDetailedReportForAgent(app, days = 1)
        val frags = (
            db.listOpenRealTasks(4).map { "现实事[${it.dueLabel}]：${it.title}" } +
                db.listMemories(kindFilter = "fragment", limit = 4)
                    .filterNot { it.resolved }
                    .map { it.title }
            )
        val rulesMap = db.rulesMap()
        val rulesSummary = "🏦放风存款=${YumaoPrefs.breakBankBalanceMin(app)}m, 首轮门槛正事+AI>=${GovernanceRules.resolveInt(rulesMap, GovernanceRules.KEY_FIRST_BREAK_STUDY_MIN, 20)}m, 灰区红线${GovernanceRules.resolveInt(rulesMap, GovernanceRules.KEY_GREY_REDLINE_MIN, 60)}m, 上限${GovernanceRules.resolveInt(rulesMap, GovernanceRules.KEY_MAX_BREAK_MIN, 20)}m"

        val brief = AgentProtocol.buildExternalGeminiBrief(
            todayDay = today,
            hourOfDay = hour,
            campaignTitle = c.name,
            daysRemaining = c.daysRemaining(),
            energyMode = c.energyMode,
            task3d = c.task3dTitle,
            doneUnits = c.doneUnits,
            targetUnits = c.targetUnits,
            unitLabel = c.unitLabel,
            nearestDeadline = c.nearestDeadline,
            tomorrowFirstStep = c.tomorrowFirstStep,
            lastPlanDay = c.lastPlanDay,
            usageReport = usageReport,
            fragments = frags,
            rulesSummary = rulesSummary,
        )

        val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("语锚账本与工单", brief))

        val pm = app.packageManager
        val intent = pm.getLaunchIntentForPackage(ProtectedAppPolicy.GEMINI_PACKAGE)
            ?: pm.getLaunchIntentForPackage(ProtectedAppPolicy.GOOGLE_LIVE_HOST_PACKAGE)
        return if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { app.startActivity(intent) }
            true to "已复制账本与时段工单到剪贴板，正跳转 Gemini（可点右下角开 Live）"
        } else {
            false to "已复制账本与工单到剪贴板，但未检测到 Gemini App（可贴入任意 AI，回来点「粘贴导入」）"
        }
    }

    fun fetchModelsAsync(context: Context, baseUrl: String, apiKey: String, onDone: (Boolean, List<String>, String) -> Unit) {
        exec.execute {
            val endpoint = ApiProviderPresets.buildModelsEndpoint(baseUrl)
            val result = runCatching {
                val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10_000
                    readTimeout = 12_000
                    setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
                }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val raw = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText() }.orEmpty()
                if (code !in 200..299) {
                    Triple(false, emptyList<String>(), "HTTP $code: ${raw.take(120)}")
                } else {
                    val models = ApiProviderPresets.parseModelsListResponse(raw)
                    if (models.isEmpty()) Triple(false, emptyList(), "未解析到模型列表")
                    else {
                        YumaoPrefs.setCachedModelList(context, models)
                        Triple(true, models, "已拉取 ${models.size} 个模型")
                    }
                }
            }.getOrElse { t ->
                Triple(false, emptyList(), "网络错误：${t.message ?: t.javaClass.simpleName}")
            }
            onDone(result.first, result.second, result.third)
        }
    }

    fun callChatCompletions(
        baseUrl: String,
        apiKey: String,
        model: String,
        messages: List<Map<String, String>>,
    ): Triple<Boolean, String, String> {
        var cleanBase = baseUrl.trim().trimEnd('/')
        if (cleanBase.isEmpty()) cleanBase = "https://api.deepseek.com/v1"
        val endpoint = if (cleanBase.endsWith("/chat/completions")) cleanBase else "$cleanBase/chat/completions"

        return runCatching {
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 45_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
            }
            val payload = AnchorJson.encode(
                linkedMapOf(
                    "model" to model.trim().ifBlank { "deepseek-chat" },
                    "temperature" to 0.35,
                    "messages" to messages,
                ),
            )
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText() }.orEmpty()
            if (code !in 200..299) {
                return@runCatching Triple(false, "", "HTTP $code: ${raw.take(160)}")
            }
            val parsed = AnchorJson.parse(raw) as? Map<*, *>
            val choices = parsed?.get("choices") as? List<*>
            val msgMap = (choices?.firstOrNull() as? Map<*, *>)?.get("message") as? Map<*, *>
            val content = (msgMap?.get("content") as? String)?.trim().orEmpty()
            if (content.isEmpty()) {
                Triple(false, "", "模型返回内容为空")
            } else {
                Triple(true, content, "")
            }
        }.getOrElse { t ->
            Triple(false, "", "${t.javaClass.simpleName}: ${t.message}")
        }
    }

    /**
     * Two-stage popup answer grader:
     * 1) Deterministic local AntiFluffValidator gate (offline instant block of clichés / spam / copy-paste).
     * 2) Optional strict 1-round AI debate check if API Key is configured; falls back gracefully offline.
     */
    fun gradePopupSubmission(
        context: Context,
        cardTitle: String,
        cardPrompt: String,
        userAnswer: String,
        minChars: Int,
        commitScheduleStep: Boolean = false,
        offlineStudyDeclared: Boolean = false,
        onDone: (passed: Boolean, feedback: String) -> Unit,
    ) {
        val app = context.applicationContext ?: context
        val db = YumaoDb.get(app)
        val todaySum = db.summarizeDays(1).firstOrNull()
        val recentAnswers = db.listMemories(limit = 10).map { it.content }
        val local = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AntiFluffValidator.validate(
            rawInput = userAnswer,
            recentSubmissions = recentAnswers,
            minChars = minChars,
            todayCoreMin = todaySum?.coreInvestedMin,
            todayDistractionMin = todaySum?.let { it.effectiveGreyZoneMin + it.entertainmentMin },
            offlineStudyDeclared = offlineStudyDeclared,
        )
        if (!local.passed) {
            onDone(false, local.reason)
            return
        }

        val apiKey = YumaoPrefs.apiKey(app)
        if (apiKey.isBlank()) {
            finalizePopupAcceptance(app, db, cardTitle, userAnswer, commitScheduleStep, "离线反敷衍验收通过（评分参考 ${local.scoreHint}）")
            onDone(true, "✓ 已通过本地反敷衍校验并记入档案")
            return
        }

        exec.execute {
            val todayLine = db.summarizeDays(1).firstOrNull()?.toBriefLine() ?: "暂无当日用时"
            val prompt = AgentProtocol.buildDebateGraderPrompt(cardTitle, cardPrompt, userAnswer, todayLine)
            val (ok, raw, _) = callChatCompletions(
                baseUrl = YumaoPrefs.apiBaseUrl(app),
                apiKey = apiKey,
                model = YumaoPrefs.apiModel(app),
                messages = listOf(
                    mapOf("role" to "system", "content" to "你是严格的反谄媚辩论裁判，只输出严格 JSON。"),
                    mapOf("role" to "user", "content" to prompt),
                ),
            )
            if (!ok) {
                finalizePopupAcceptance(app, db, cardTitle, userAnswer, commitScheduleStep, "本地验收通过（API 暂不可用已自动降级放行）")
                onDone(true, "✓ 本地校验已通过（API 网络降级放行）")
                return@execute
            }

            val parsed = runCatching { AnchorJson.parse(AgentProtocol.extractJsonObject(raw)) as? Map<*, *> }.getOrNull()
            if (parsed == null) {
                finalizePopupAcceptance(app, db, cardTitle, userAnswer, commitScheduleStep, "本地验收通过")
                onDone(true, "✓ 已记录思考产出")
                return@execute
            }

            val score = (parsed["score"] as? Number)?.toInt() ?: local.scoreHint
            val passed = (parsed["passed"] as? Boolean ?: (score >= 70)) && score >= 70
            val critique = (parsed["critique"] as? String)?.trim().orEmpty()
            val counterQ = (parsed["counterQuestion"] as? String)?.trim().orEmpty()
            if (!passed) {
                val msg = "🤖 辩论裁判打回（${score}分）：${critique.ifBlank { "论证仍显笼统" }}\n\n👉 追问：${counterQ.ifBlank { "请补充一个具体反例、数字条件或精确执行动作。" }}"
                onDone(false, msg)
            } else {
                finalizePopupAcceptance(app, db, cardTitle, userAnswer, commitScheduleStep, "AI辩论裁判 ${score}分通过：$critique")
                onDone(true, "✓ ${score}分过关！$critique")
            }
        }
    }

    private fun finalizePopupAcceptance(
        app: Context,
        db: YumaoDb,
        cardTitle: String,
        userAnswer: String,
        commitScheduleStep: Boolean,
        note: String,
    ) {
        val newBal = YumaoPrefs.addBreakBankMinutes(app, BreakBankPolicy.REWARD_POPUP_THINK_MIN)
        db.saveMemory(
            kind = "review",
            title = "突击弹窗验收：$cardTitle (+${BreakBankPolicy.REWARD_POPUP_THINK_MIN}m存款)",
            content = "${userAnswer.trim()} | [$note | 存款余 ${newBal}m]",
        )
        db.appendChatMessage(
            role = "assistant",
            content = "⚡ 主动思考弹窗已验收 [$cardTitle]：$userAnswer（+${BreakBankPolicy.REWARD_POPUP_THINK_MIN}m 放风存款，余 ${newBal}m）",
            toolBadges = listOf("📝 已记入复盘", "🏦 +${BreakBankPolicy.REWARD_POPUP_THINK_MIN}m存款"),
            moodTag = "主动突击",
        )
        if (commitScheduleStep) {
            val cur = db.activeCampaign()
            db.upsertCampaign(
                cur.copy(tomorrowFirstStep = userAnswer.trim().take(200)),
                makeActive = true,
            )
        }
    }

    private fun resolveSingleBlacklistTarget(
        app: Context,
        rawPkgOrHint: String,
        rawReason: String,
    ): Pair<String, String>? {
        val bl = YumaoPrefs.blacklistPackages(app)
        if (bl.isEmpty()) return null
        val pm = app.packageManager
        val labeled = bl.map { pkg ->
            val lbl = runCatching {
                val ai = if (android.os.Build.VERSION.SDK_INT >= 33) {
                    pm.getApplicationInfo(pkg, android.content.pm.PackageManager.ApplicationInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getApplicationInfo(pkg, 0)
                }
                pm.getApplicationLabel(ai).toString()
            }.getOrNull().orEmpty().ifBlank { pkg.substringAfterLast('.') }
            pkg to lbl
        }
        val query = rawPkgOrHint.trim()
        if (query.isNotEmpty()) {
            labeled.firstOrNull { (pkg, lbl) ->
                pkg.equals(query, ignoreCase = true) ||
                    pkg.contains(query, ignoreCase = true) ||
                    lbl.contains(query, ignoreCase = true)
            }?.let { return it }
        }
        if (rawReason.isNotBlank()) {
            labeled.firstOrNull { (pkg, lbl) ->
                rawReason.contains(lbl, ignoreCase = true) ||
                    rawReason.contains(pkg.substringAfterLast('.'), ignoreCase = true)
            }?.let { return it }
        }
        return null
    }

    // ==================== V13 Weak White-Box Secretary Helpers ====================

    fun parseGeminiReplyToRelaySlicesAsync(
        context: Context,
        rawText: String,
        onResult: (List<io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ParsedRelaySlice>, String) -> Unit,
    ) {
        val app = context.applicationContext ?: context
        val clean = rawText.trim()
        if (clean.isEmpty()) {
            onResult(emptyList(), "输入为空")
            return
        }
        val directJson = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RelayQueueAndNegotiator.parseWeakApiSlices(clean)
        if (directJson.isNotEmpty()) {
            onResult(directJson, "已直接解析 JSON 接力切片 ${directJson.size} 块")
            return
        }
        val apiKey = YumaoPrefs.apiKey(app)
        if (apiKey.isBlank()) {
            val fallback = clean.lines()
                .map { it.trim().removePrefix("-").removePrefix("•").replace(Regex("^\\d+[.、)）]\\s*"), "").trim() }
                .filter { it.length >= 4 }
                .take(5)
                .map {
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ParsedRelaySlice(
                        title = it.take(28),
                        durationMin = 15,
                        profileCode = "general_study",
                        proofSpec = "完成15m并交图",
                    )
                }
            onResult(fallback, if (fallback.isNotEmpty()) "离线规则切出 ${fallback.size} 块切片" else "未配置弱API且无法识别切片")
            return
        }
        exec.execute {
            val prompt = "把下面这段排班/对话拆解为严格的 JSON 数组（不要输出多余文字），每项包含字段：title(<=20字), durationMin(10或15), profileCode(drill_exam或writing_research或general_study), proofSpec(验收动作)：\n$clean"
            val (ok, raw, err) = callChatCompletions(
                baseUrl = YumaoPrefs.apiBaseUrl(app),
                apiKey = apiKey,
                model = YumaoPrefs.apiModel(app),
                messages = listOf(
                    mapOf("role" to "system", "content" to "你是弱白盒结构化秘书，只返回严格 JSON 数组。"),
                    mapOf("role" to "user", "content" to prompt),
                ),
            )
            if (!ok) {
                onResult(emptyList(), "弱API解析失败：$err")
                return@execute
            }
            val parsed = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RelayQueueAndNegotiator.parseWeakApiSlices(raw)
            onResult(parsed, if (parsed.isNotEmpty()) "弱API提炼出 ${parsed.size} 块可执行切片" else "未提取到有效切片")
        }
    }

    fun autoTagInboxFragmentAsync(
        context: Context,
        rawText: String,
        onDone: (io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ParsedInboxTag?) -> Unit,
    ) {
        val app = context.applicationContext ?: context
        val apiKey = YumaoPrefs.apiKey(app)
        if (apiKey.isBlank()) {
            onDone(null)
            return
        }
        exec.execute {
            val prompt = "为这条碎碎念输出严格 JSON 对象：{categoryCode:\"study|work|thought|real_life\", summary:\"...\", isRisk72h:true/false, firstStep:\"2分钟动作\"}：\n$rawText"
            val (ok, raw, _) = callChatCompletions(
                baseUrl = YumaoPrefs.apiBaseUrl(app),
                apiKey = apiKey,
                model = YumaoPrefs.apiModel(app),
                messages = listOf(
                    mapOf("role" to "system", "content" to "只输出严格 JSON 对象，勿添废话。"),
                    mapOf("role" to "user", "content" to prompt),
                ),
            )
            val parsed = if (ok) io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RelayQueueAndNegotiator.parseWeakApiInboxTag(raw) else null
            onDone(parsed)
        }
    }

    fun generateDynamicVariantClozeAsync(
        context: Context,
        topicOrMistake: String,
        onResult: (io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ParsedVariantCloze) -> Unit,
    ) {
        val app = context.applicationContext ?: context
        val apiKey = YumaoPrefs.apiKey(app)
        val topic = topicOrMistake.trim().ifBlank { "资料分析基期与现期辨析" }
        val offlineFallback = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ParsedVariantCloze(
            question = "【变式核验 · $topic】如果把题干条件从「同比增长」改为「环比下降」，公式分母中的 1+r 应当改成什么？（写出具体式子或关键词）",
            expectedAnswer = "1-r",
            hint = "注意下降时增长率为负",
            explanation = "基期量 = 现期量 / (1 - 下降率)，防套话只认精确运算表达。",
        )
        if (apiKey.isBlank()) {
            onResult(offlineFallback)
            return
        }
        exec.execute {
            val prompt = "围绕「$topic」出 1 道极短的反套话变式填空题，输出严格 JSON：{question:\"...\", expectedAnswer:\"唯一短关键词\", hint:\"...\", explanation:\"...\"}："
            val (ok, raw, _) = callChatCompletions(
                baseUrl = YumaoPrefs.apiBaseUrl(app),
                apiKey = apiKey,
                model = YumaoPrefs.apiModel(app),
                messages = listOf(
                    mapOf("role" to "system", "content" to "你是严格出题秘书，只输出严格 JSON。"),
                    mapOf("role" to "user", "content" to prompt),
                ),
            )
            val parsed = if (ok) io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RelayQueueAndNegotiator.parseWeakApiVariantCloze(raw) else null
            onResult(parsed ?: offlineFallback)
        }
    }
}
