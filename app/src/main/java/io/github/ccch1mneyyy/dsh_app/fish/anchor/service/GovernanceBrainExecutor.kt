package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import io.github.ccch1mneyyy.dsh_app.fish.anchor.a11y.AnchorA11yService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.a11y.GeminiLauncher
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorStateMachine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AutopilotTrigger
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BrainDecision
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BrainToolCall
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BrainToolType
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DepartmentId
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DeptAuditRecord
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DynamicModalSpec
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GovernanceProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ModalOption
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PlanBlock
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PlaybookPreset
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PracticeTrack
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.AnchorStore
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.AnchorLockActivity
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.ProactivePromptActivity
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.VerifySubmissionActivity

/**
 * Executes V6.0 Governance Brain decisions directly against OS controls, SQLite DB,
 * Exam/Defense state machine, Dynamic Proactive Modals, and C-Route Gemini escalation.
 */
object GovernanceBrainExecutor {
    private val main = Handler(Looper.getMainLooper())

    fun submitToBrain(
        context: Context,
        userInput: String,
        photoBase64: String? = null,
        forceAppGemini: Boolean = false,
        onComplete: (reply: String, executedBadges: List<String>, errorMsg: String) -> Unit,
    ) {
        val app = context.applicationContext ?: context
        AnchorStore.init(app)
        val cfg = AnchorStore.config(app)
        val day = AnchorStore.todayKey()
        val rt = AnchorStore.runtime
        val db = AnchorStore.db(app)
        val usageSummary = AnchorStore.usageHistory(app).toBriefSummary(day)
        val dbSnap = db.buildBrainContextSnapshot(day)

        val historyText = db.recentBrainMessages(8)
            .joinToString("\n") { msg -> "${msg.role}: ${msg.content.take(120)}" }

        if (!forceAppGemini) {
            db.appendBrainMessage(day = day, role = "user", content = userInput)
        }

        if (forceAppGemini) {
            val brief = buildGeminiEscalationBrief(dbSnap, usageSummary, userInput)
            GeminiLauncher.copyToClipboard(app, brief, "语锚中枢外援·Gemini")
            db.logTelemetry(day, "escalate_app_gemini", "", userInput.take(120))
            db.appendBrainMessage(day = day, role = "user", content = "[C线交 Gemini] $userInput")
            val msg = "已按 4 道交互夹具打包上下文并复制，正在拉起官方 Gemini 拆解。"
            val badges = listOf("C线已转交官方Gemini")
            db.appendBrainMessage(day = day, role = "assistant", content = msg, badges = badges, quickActions = listOf("导入【DFY_PRESET】", "开考 2h"))
            GeminiLauncher.launchPlanPass(app) { launched ->
                onComplete(
                    msg,
                    badges,
                    if (launched) "" else "请在桌面手动打开 Gemini 粘贴",
                )
            }
            return
        }

        if (cfg.judgeApiKey.isBlank()) {
            val fallback = GovernanceProtocol.offlineFallbackDecision(userInput, cfg)
            val badges = executeDecision(app, fallback)
            db.appendBrainMessage(day = day, role = "assistant", content = fallback.reply, badges = badges, quickActions = listOf("残血 15m", "开考 2h", "主动巡检"))
            onComplete(fallback.reply, badges, "")
            return
        }

        val sysPrompt = GovernanceProtocol.buildBrainSystemPrompt(cfg)
        val uPrompt = GovernanceProtocol.buildBrainUserPrompt(
            userInput = userInput,
            dbSnapshot = dbSnap,
            runtimeStateLabel = "${rt.state.label} (${rt.examTitle})",
            usageSummary = usageSummary,
            recentChatHistory = historyText,
        )
        JudgeApiClient.callGovernanceBrain(cfg, sysPrompt, uPrompt, photoBase64) { ok, decision, _, err ->
            val resolved = if (ok && decision != null) decision else GovernanceProtocol.offlineFallbackDecision(userInput, cfg)
            val badges = executeDecision(app, resolved)
            val finalReply = if (ok) resolved.reply else "${resolved.reply}\n（离线降级：$err）"
            db.appendBrainMessage(day = day, role = "assistant", content = finalReply, badges = badges, quickActions = listOf("残血 15m", "开考 2h", "主动巡检"))
            onComplete(resolved.reply, badges, if (ok) "" else "在线大脑降级为离线判定（$err）")
        }
    }

    fun ensureProactiveHubCheckIn(context: Context): Boolean {
        val app = context.applicationContext ?: context
        AnchorStore.init(app)
        val db = AnchorStore.db(app)
        val nowWall = System.currentTimeMillis()
        val lastAt = db.latestBrainMessageWallMs()
        if (lastAt > 0L && (nowWall - lastAt) < 20 * 60_000L) return false

        val day = AnchorStore.todayKey(nowWall)
        val rt = AnchorStore.runtime
        val activeTask = rt.examTitle.ifBlank { AnchorStore.queue(app).currentBlock()?.title.orEmpty() }
        val risks = db.listMemories(4).map { m ->
            if (m.dueDate.isNotBlank()) "${m.title}(${m.dueDate})" else m.title
        }
        val usageSummary = AnchorStore.usageHistory(app).toBriefSummary(day)
        val (msg, quick) = GovernanceProtocol.buildProactiveOpeningMessage(
            day = day,
            stateLabel = rt.state.label,
            usageSummary = usageSummary,
            activeTaskTitle = activeTask,
            riskMemories = risks,
            minuteOfDay = AnchorStore.minuteOfDay(nowWall),
        )
        db.appendBrainMessage(day = day, role = "proactive", content = msg, badges = listOf("主动开场巡检"), quickActions = quick, createdAt = nowWall)
        return true
    }

    fun startPlaybookPreset(context: Context, preset: PlaybookPreset): String {
        val app = context.applicationContext ?: context
        AnchorStore.init(app)
        val cfg = AnchorStore.config(app)
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowWall = System.currentTimeMillis()
        val day = AnchorStore.todayKey(nowWall)

        return if (preset.mode == "EXAM_SESSION") {
            AnchorStore.updateQueue(app) { q -> q.replaceWithPlan(preset.blocks, nowWall) }
            AnchorStore.updateRuntime(app) { rt ->
                AnchorStateMachine.enterExamSession(
                    runtime = rt,
                    nowElapsedMs = nowElapsed,
                    minutes = preset.defaultMin,
                    title = preset.name,
                    allowedPkgs = emptyList(),
                    checkpoints = preset.checkpoints,
                    config = cfg,
                    reason = "preset_${preset.id}",
                )
            }
            AnchorStore.db(app).insertExamSession(
                id = "ex_${nowWall.toString(36)}",
                day = day,
                title = preset.name,
                mode = preset.mode,
                targetMin = preset.defaultMin,
                allowedPkgs = emptyList(),
                checkpoints = preset.checkpoints,
                startedAt = nowWall,
            )
            ShizukuFreezeController.freezeAll(app, "preset_${preset.id}")
            val outMsg = "已直接开考「${preset.name}」(${preset.defaultMin}m · 到点自动答辩)"
            AnchorStore.db(app).appendBrainMessage(day, "assistant", outMsg, badges = listOf("✓ 开启 ${preset.defaultMin}m 考场"))
            outMsg
        } else {
            val nextQueue = AnchorStore.updateQueue(app) { q -> q.replaceWithPlan(preset.blocks, nowWall) }
            val firstMin = nextQueue.currentBlock()?.durationMin ?: preset.defaultMin
            AnchorStore.updateRuntime(app) { rt ->
                AnchorStateMachine.enterFocusBlock(rt, nowElapsed, firstMin, reason = "preset_${preset.id}")
            }
            if (preset.mode == "ERRAND") {
                val rtNow = AnchorStore.runtime
                val targetErrandPkg = if (rtNow.activePermitPkg.isBlank()) "com.tencent.mm" else rtNow.activePermitPkg
                val (allowed, _) = AnchorStateMachine.canGrantPermit(rtNow, targetErrandPkg, day, nowElapsed, cfg)
                if (allowed) {
                    val dur = firstMin.coerceIn(5, cfg.permitMaxMin)
                    AnchorStore.updateRuntime(app) { rt ->
                        AnchorStateMachine.enterPermit(rt, targetErrandPkg, dur, day, nowElapsed, cfg)
                    }
                    ShizukuFreezeController.unfreezeSingle(app, targetErrandPkg, "errand_preset")
                    KeepAliveWatchdog.schedulePermitExpireAlarm(app, targetErrandPkg, nowWall + dur * 60_000L)
                }
            }
            ShizukuFreezeController.freezeAll(app, "preset_${preset.id}")
            val outMsg = "已启动「${preset.name}」(${firstMin}m 微块)"
            AnchorStore.db(app).appendBrainMessage(day, "assistant", outMsg, badges = listOf("✓ 启动 ${firstMin}m 预设模板"))
            outMsg
        }
    }

    fun triggerAutopilotSlot(context: Context, trigger: AutopilotTrigger): String {
        val app = context.applicationContext ?: context
        AnchorStore.init(app)
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowWall = System.currentTimeMillis()
        val day = AnchorStore.todayKey(nowWall)

        val effectivePreset = if (trigger.downshifted) {
            trigger.preset.copy(
                mode = "FOCUS_BLOCK",
                defaultMin = trigger.effectiveMinutes,
                blocks = listOf(
                    PlanBlock(
                        id = "warm_${trigger.preset.id}",
                        title = "保底降档热身：${trigger.preset.name}",
                        durationMin = trigger.effectiveMinutes,
                        deliverable = "先完成 ${trigger.effectiveMinutes}m 物理起步即可，绝不摆烂废天",
                        rewardMin = 5,
                    ),
                ),
            )
        } else {
            trigger.preset.copy(defaultMin = trigger.effectiveMinutes)
        }
        val startSummary = startPlaybookPreset(app, effectivePreset)
        val modalTitle = if (trigger.downshifted) {
            "自动保底降档启动：${trigger.preset.name}（15m 热身）"
        } else {
            "到点自动拉起：${trigger.preset.name}（${trigger.preset.startTime}）"
        }
        AnchorStore.updateRuntime(app) { rt ->
            rt.copy(
                autopilotDayKey = day,
                triggeredAutopilotSlotIds = (rt.triggeredAutopilotSlotIds + trigger.slotId).distinct().takeLast(32),
                pendingWakeProofTitle = modalTitle,
                wakeProofAttempts = 1,
                wakeProofRepromptElapsedMs = nowElapsed + AnchorStateMachine.WAKE_PROOF_REPROMPT_MS,
                autopilotLastTriggeredElapsedMs = nowElapsed,
                lastReason = "autopilot_${trigger.preset.id}",
            )
        }
        val modal = buildWakeProofModal(
            title = modalTitle,
            wakeAction = trigger.wakeAction,
            attempt = 1,
            downshifted = trigger.downshifted,
            durationMin = trigger.effectiveMinutes,
        )
        AnchorStore.db(app).appendBrainMessage(
            day = day,
            role = "proactive",
            content = "⏰ 全天自动排班触发「${trigger.preset.name}」(${trigger.effectiveMinutes}m)：${trigger.wakeAction}",
            badges = listOf(if (trigger.downshifted) "⚡ 自动降档15m保底" else "⏰ 到点自动开跑"),
        )
        launchPopupActivity(app, modal)
        return startSummary
    }

    fun buildWakeProofModal(
        title: String,
        wakeAction: String,
        attempt: Int,
        downshifted: Boolean,
        durationMin: Int,
    ): DynamicModalSpec = DynamicModalSpec(
        modalKind = DynamicModalSpec.KIND_PROACTIVE_PROBE,
        badge = if (downshifted) "全天排班 · 15m降档保底 ($attempt/${AnchorStateMachine.MAX_WAKE_PROOF_ATTEMPTS})" else "全天排班 · 物理唤醒确认 ($attempt/${AnchorStateMachine.MAX_WAKE_PROOF_ATTEMPTS})",
        title = title,
        body = "【物理起手动作（${durationMin}m）】\n$wakeAction\n\n未点确认前每 5 分钟重弹提醒（满 3 次未起手记为本段爽约，下段自动降档 15m 保底）。",
        options = listOf(
            ModalOption("confirm_wake", "✓ 我已完成起手动作，开始计时", "confirm_wake"),
            ModalOption("brick_10", "🧱 状态太差！先变砖 10 分钟清脑", "brick_10"),
        ),
        inputHint = "可选：写 1 句话记录你刚翻开的页码或物理动作",
        requireInput = false,
        lockDismissSec = 6,
    )

    fun runAutonomousPatrol(context: Context, openFloatingModal: Boolean = true, onDone: ((launchedDynamic: Boolean) -> Unit)? = null) {
        val app = context.applicationContext ?: context
        AnchorStore.init(app)
        val cfg = AnchorStore.config(app)
        val day = AnchorStore.todayKey()
        if (!cfg.autonomousBrainEnabled || cfg.judgeApiKey.isBlank()) {
            val rt = AnchorStore.runtime
            val (msg, quick) = GovernanceProtocol.buildProactiveOpeningMessage(
                day = day,
                stateLabel = rt.state.label,
                usageSummary = AnchorStore.usageHistory(app).toBriefSummary(day),
                activeTaskTitle = rt.examTitle.ifBlank { AnchorStore.queue(app).currentBlock()?.title.orEmpty() },
                riskMemories = AnchorStore.db(app).listMemories(3).map { it.title },
                minuteOfDay = AnchorStore.minuteOfDay(),
            )
            AnchorStore.db(app).appendBrainMessage(day, "proactive", msg, badges = listOf("本地主动巡检"), quickActions = quick)
            if (openFloatingModal) launchPopupActivity(app, null)
            onDone?.invoke(false)
            return
        }
        val rt = AnchorStore.runtime
        val dbSnap = AnchorStore.db(app).buildBrainContextSnapshot(day)
        val usageSummary = AnchorStore.usageHistory(app).toBriefSummary(day)
        val prompt = GovernanceProtocol.buildPatrolUserPrompt(
            dbSnapshot = dbSnap,
            runtimeStateLabel = rt.state.label,
            usageSummary = usageSummary,
            consecutiveSkips = rt.consecutiveModalSkips,
        )
        JudgeApiClient.callGovernanceBrain(cfg, GovernanceProtocol.buildBrainSystemPrompt(cfg), prompt) { ok, decision, _, _ ->
            if (!ok || decision == null || decision.actions.isEmpty()) {
                if (openFloatingModal) launchPopupActivity(app, null)
                onDone?.invoke(false)
                return@callGovernanceBrain
            }
            val effectiveDecision = if (openFloatingModal) {
                decision
            } else {
                decision.copy(actions = decision.actions.filter { it.tool != BrainToolType.PUSH_DYNAMIC_MODAL })
            }
            val badges = executeDecision(app, effectiveDecision)
            val modalBody = decision.actions.firstOrNull { it.modalSpec != null }?.modalSpec?.body.orEmpty()
            val textToLog = if (modalBody.isNotBlank()) "${decision.reply}\n$modalBody" else decision.reply
            AnchorStore.db(app).appendBrainMessage(day, "proactive", textToLog, badges = badges, quickActions = listOf("残血 15m", "开考 2h", "杂事 20m"))
            onDone?.invoke(true)
        }
    }

    fun executeDecision(context: Context, decision: BrainDecision): List<String> {
        val app = context.applicationContext ?: context
        val badges = ArrayList<String>()
        for (raw in decision.actions) {
            val call = GovernanceProtocol.clampToolCall(raw, AnchorStore.config(app))
            val badge = executeSingleTool(app, call)
            if (badge.isNotBlank()) badges.add(badge)
        }
        if (badges.isEmpty()) badges.add("✓ 中枢已应答")
        return badges
    }

    private fun executeSingleTool(app: Context, call: BrainToolCall): String {
        val cfg = AnchorStore.config(app)
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowWall = System.currentTimeMillis()
        val day = AnchorStore.todayKey(nowWall)

        return when (call.tool) {
            BrainToolType.START_EXAM_SESSION -> {
                val mins = if (call.minutes > 0) call.minutes else cfg.examDefaultMin
                AnchorStore.updateRuntime(app) { rt ->
                    AnchorStateMachine.enterExamSession(
                        runtime = rt,
                        nowElapsedMs = nowElapsed,
                        minutes = mins,
                        title = call.title,
                        allowedPkgs = call.allowedPkgs,
                        checkpoints = call.checkpoints,
                        config = cfg,
                        reason = "brain_start_exam",
                    )
                }
                AnchorStore.db(app).insertExamSession(
                    id = "ex_${nowWall.toString(36)}",
                    day = day,
                    title = call.title,
                    mode = "EXAM_SESSION",
                    targetMin = mins,
                    allowedPkgs = call.allowedPkgs,
                    checkpoints = call.checkpoints,
                    startedAt = nowWall,
                )
                ShizukuFreezeController.freezeAll(app, "brain_exam_${mins}m")
                "✓ 开启 ${mins}m 考场：${call.title}"
            }

            BrainToolType.BRICK_SCREEN -> {
                val mins = call.minutes.coerceIn(3, cfg.pureBrickMaxMin)
                AnchorStore.updateRuntime(app) { rt ->
                    AnchorStateMachine.enterPureBrick(rt, nowElapsed, mins, cfg, reason = call.reason)
                }
                ShizukuFreezeController.freezeAll(app, "brain_brick_${mins}m")
                AnchorStore.db(app).logTelemetry(day, "brain_brick", "", "${mins}m: ${call.reason}")
                launchLockScreen(app, call.reason)
                "✓ 强制变砖 ${mins}m：${call.reason}"
            }

            BrainToolType.GRANT_TEMP_APP -> {
                val pkg = call.targetPkg.trim()
                val (ok, msg) = AnchorStateMachine.canGrantPermit(AnchorStore.runtime, pkg, day, nowElapsed, cfg)
                if (!ok) return "⚠ 放行拒绝：$msg"
                val mins = call.minutes.coerceIn(1, cfg.permitMaxMin)
                AnchorStore.updateRuntime(app) { rt ->
                    AnchorStateMachine.enterPermit(rt, pkg, mins, day, nowElapsed, cfg)
                }
                ShizukuFreezeController.unfreezeSingle(app, pkg, "brain_grant_${mins}m")
                KeepAliveWatchdog.schedulePermitExpireAlarm(app, pkg, nowWall + mins * 60_000L)
                AnchorStore.db(app).logTelemetry(day, "brain_permit", pkg, "${mins}m: ${call.reason}")
                "✓ 放行 ${pkg.substringAfterLast('.')} ${mins}m"
            }

            BrainToolType.START_DEFENSE_AUDIT -> {
                AnchorStore.updateRuntime(app) { rt ->
                    AnchorStateMachine.enterDefenseAudit(rt, nowElapsed, reason = "brain_defense_audit")
                }
                val intent = Intent(app, VerifySubmissionActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    putExtra(VerifySubmissionActivity.EXTRA_MODE, VerifySubmissionActivity.MODE_DEFENSE_AUDIT)
                }
                launchSafe(app, intent)
                "✓ 已拉起汇报答辩席"
            }

            BrainToolType.PUSH_DYNAMIC_MODAL -> {
                val spec = call.modalSpec ?: return ""
                launchPopupActivity(app, spec)
                "✓ 推送动态主动浮窗"
            }

            BrainToolType.ESCALATE_GEMINI -> {
                if (call.escalationMode == "app" || (cfg.judgeApiKey.isBlank() && cfg.escalationApiKey.isBlank())) {
                    val brief = buildGeminiEscalationBrief(
                        AnchorStore.db(app).buildBrainContextSnapshot(day),
                        AnchorStore.usageHistory(app).toBriefSummary(day),
                        call.question,
                    )
                    GeminiLauncher.copyToClipboard(app, brief, "语锚中枢外援·Gemini")
                    GeminiLauncher.launchPlanPass(app)
                    "✓ C线已打包推给官方 Gemini App"
                } else {
                    val brief = AnchorStore.db(app).buildBrainContextSnapshot(day) + "\n" + AnchorStore.usageHistory(app).toBriefSummary(day)
                    JudgeApiClient.callEscalationReasoner(cfg, brief, call.question) { ok, summary, tasks, err ->
                        main.post {
                            val modal = if (ok) {
                                DynamicModalSpec(
                                    modalKind = DynamicModalSpec.KIND_GEMINI_RELAY,
                                    badge = "C线外援 · Gemini 强推理回传",
                                    title = "复杂问题已拆解完成",
                                    body = summary + if (tasks.isNotEmpty()) "\n\n拆出的最小微动作：\n" + tasks.joinToString("\n") { "• $it" } else "",
                                    options = listOf(
                                        ModalOption("enqueue_tasks", "导入队列并直接开考 2h", "exam_2h"),
                                        ModalOption("low_start", "先跑 15m 残血第 1 步", "low_15"),
                                        ModalOption("open_gemini_app", "拉起官方 Gemini 深聊", "open_gemini"),
                                    ),
                                    inputHint = tasks.joinToString("；"),
                                    lockDismissSec = 6,
                                    geminiPrompt = call.question,
                                )
                            } else {
                                DynamicModalSpec(
                                    modalKind = DynamicModalSpec.KIND_GEMINI_RELAY,
                                    badge = "C线外援 · 自动切官方 App",
                                    title = "API 外援暂不可用，请交官方 Gemini",
                                    body = "原因：$err\n点击下方按钮可自动带上下文跳去官方 Gemini App。",
                                    options = listOf(ModalOption("open_gemini_app", "带上下文去官方 Gemini", "open_gemini")),
                                    lockDismissSec = 4,
                                    geminiPrompt = call.question,
                                )
                            }
                            launchPopupActivity(app, modal)
                        }
                    }
                    "✓ C线正调强推理分析中（完成后自动弹窗）"
                }
            }

            BrainToolType.DB_UPSERT_MEMORY -> {
                val id = "mem_${nowWall.toString(36)}"
                AnchorStore.db(app).upsertMemory(
                    id = id,
                    category = call.memoryCategory.ifBlank { "brain_note" },
                    title = call.title.ifBlank { "中枢记录" },
                    content = call.reason.ifBlank { call.question },
                    dueDate = call.memoryDueDate,
                    importance = if (call.memoryDueDate.isNotBlank()) 5 else 3,
                )
                "✓ 已沉淀进 SQLite 记忆库"
            }

            BrainToolType.ADD_TASKS -> {
                val blocks = call.tasks.ifEmpty {
                    val t = call.title.ifBlank { call.reason }.ifBlank { return "" }
                    val dur = if (call.minutes > 0) call.minutes.coerceIn(10, 120) else 15
                    listOf(PlanBlock("blk_${nowWall.toString(36)}", t.take(80), dur, "提交真实产出截图或要点", 10))
                }
                AnchorStore.updateQueue(app) { q ->
                    if (q.hasActivePlan()) q.copy(blocks = q.blocks + blocks, updatedAtWall = nowWall)
                    else q.replaceWithPlan(blocks, nowWall)
                }
                "✓ 已写入 ${blocks.size} 个任务到执行轨"
            }

            BrainToolType.COMPLETE_CURRENT_TASK -> {
                val bp = call.reason.ifBlank { "中枢口头结单" }
                AnchorStore.updateQueue(app) { q -> q.completeCurrentBlock(bp, nowWall) }
                "✓ 已完成当前任务并记录断点"
            }

            BrainToolType.LOG_PRACTICE -> {
                val title = call.title.ifBlank { return "" }
                val wake = call.memoryDueDate.trim()
                val track = PracticeTrack(
                    id = "prac_${nowWall.toString(36)}",
                    domain = call.memoryCategory.ifBlank { "主线" },
                    title = title.take(60),
                    nextAction = call.reason.ifBlank { title }.take(120),
                    status = if (wake.isNotBlank()) PracticeTrack.STATUS_PARKED else PracticeTrack.STATUS_ACTIVE,
                    wakeDate = wake,
                    updatedAtWall = nowWall,
                )
                AnchorStore.updatePractices(app) { s -> s.upsert(track) }
                "✓ 已记入长期主线：${track.title}"
            }

            BrainToolType.LOG_DEPT_AUDIT -> {
                val dept = DepartmentId.fromId(call.memoryCategory)
                val takeaway = call.title.ifBlank { call.reason }.ifBlank { "中枢过程记录" }
                val rec = DeptAuditRecord(
                    id = "d_${nowWall.toString(36)}",
                    deptId = dept.id,
                    atWall = nowWall,
                    day = day,
                    geminiSummary = call.reason.ifBlank { takeaway }.take(400),
                    challengeQ = "中枢直录",
                    userAnswer = takeaway.take(120),
                    verdict = "PASS",
                    score = 78,
                    keyTakeaway = takeaway.take(60),
                )
                AnchorStore.updateDepartments(app) { it.recordAudit(rec) }
                AnchorStore.db(app).insertDeptAudit(
                    id = rec.id, day = day, deptId = rec.deptId, summary = rec.geminiSummary,
                    challengeQ = rec.challengeQ, userAnswer = rec.userAnswer, score = rec.score, passed = true,
                )
                "✓ 已记入【${dept.displayName}】监督库"
            }

            BrainToolType.REPLY_ONLY -> if (call.reason.isNotBlank()) call.reason else ""
        }
    }

    fun launchPopupActivity(context: Context, spec: DynamicModalSpec?) {
        val app = context.applicationContext ?: context
        if (spec != null) {
            val json = spec.toJson()
            AnchorStore.updateRuntime(app) { rt -> rt.copy(pendingModalJson = json) }
        }
        val intent = Intent(app, ProactivePromptActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (spec != null) putExtra(ProactivePromptActivity.EXTRA_DYNAMIC_MODAL_JSON, spec.toJson())
        }
        launchSafe(app, intent)
    }

    private fun launchLockScreen(app: Context, reason: String) {
        val intent = Intent(app, AnchorLockActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            putExtra("reason", reason)
        }
        launchSafe(app, intent)
    }

    private fun launchSafe(app: Context, intent: Intent) {
        val a11yOk = AnchorA11yService.instance?.launchIntent(intent) == true
        if (!a11yOk) runCatching { app.startActivity(intent) }
    }

    fun buildGeminiEscalationBrief(dbSnap: String, usageSummary: String, question: String): String = """
【语锚中枢 × Gemini 协作防火墙 · 严格按 4 道夹具执行】
1. 前端边界：不要给我长篇空话或大计划报告，先帮我把问题钉死在 2~3 个可检验的具体条件内。
2. 过程抗退化：单回合不要超过 180 字，必须用 1 个让我先盲猜“改掉条件会怎样”的问题逼我动脑。
3. 后端排雷：直接点破我刚才想法里最危险的 1 个隐藏前提或错觉。
4. 全局蒸馏：最后只保留 3 个 ≤15 分钟可直接执行的物理微动作 + 1 条 IF-THEN 规避规则（如需转为长期模板，请按【DFY_PRESET】格式输出）。

[SQLite 个人数据库近况]
$dbSnap

[今日真实耗时]
$usageSummary

[本次需要你接手分析的难题]
$question
    """.trim()
}
