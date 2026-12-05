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
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BrainDecision
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BrainToolCall
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BrainToolType
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DynamicModalSpec
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GovernanceProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ModalOption
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PlaybookPreset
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
        val usageSummary = AnchorStore.usageHistory(app).toBriefSummary(day)
        val dbSnap = AnchorStore.db(app).buildBrainContextSnapshot(day)

        if (forceAppGemini) {
            val brief = buildGeminiEscalationBrief(dbSnap, usageSummary, userInput)
            GeminiLauncher.copyToClipboard(app, brief, "语锚中枢外援·Gemini")
            AnchorStore.db(app).logTelemetry(day, "escalate_app_gemini", "", userInput.take(120))
            GeminiLauncher.launchPlanPass(app) { launched ->
                onComplete(
                    "已打包数据库上下文与问题，正在拉起官方 Gemini App 协同拆解。",
                    listOf("C线已转交官方Gemini"),
                    if (launched) "" else "请在桌面手动打开 Gemini 粘贴",
                )
            }
            return
        }

        if (cfg.judgeApiKey.isBlank()) {
            val fallback = GovernanceProtocol.offlineFallbackDecision(userInput, cfg)
            val badges = executeDecision(app, fallback)
            onComplete(fallback.reply, badges, "")
            return
        }

        val sysPrompt = GovernanceProtocol.buildBrainSystemPrompt(cfg)
        val uPrompt = GovernanceProtocol.buildBrainUserPrompt(
            userInput = userInput,
            dbSnapshot = dbSnap,
            runtimeStateLabel = "${rt.state.label} (${rt.examTitle})",
            usageSummary = usageSummary,
        )
        JudgeApiClient.callGovernanceBrain(cfg, sysPrompt, uPrompt, photoBase64) { ok, decision, _, err ->
            val resolved = if (ok && decision != null) decision else GovernanceProtocol.offlineFallbackDecision(userInput, cfg)
            val badges = executeDecision(app, resolved)
            onComplete(resolved.reply, badges, if (ok) "" else "在线大脑降级为离线判定（$err）")
        }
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
            "已直接开考「${preset.name}」(${preset.defaultMin}m · 到点自动答辩)"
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
            "已启动「${preset.name}」(${firstMin}m 微块)"
        }
    }

    fun runAutonomousPatrol(context: Context, onDone: ((launchedDynamic: Boolean) -> Unit)? = null) {
        val app = context.applicationContext ?: context
        AnchorStore.init(app)
        val cfg = AnchorStore.config(app)
        if (!cfg.autonomousBrainEnabled || cfg.judgeApiKey.isBlank()) {
            launchPopupActivity(app, null)
            onDone?.invoke(false)
            return
        }
        val day = AnchorStore.todayKey()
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
                launchPopupActivity(app, null)
                onDone?.invoke(false)
                return@callGovernanceBrain
            }
            executeDecision(app, decision)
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
【语锚中枢外援交接 · 请帮我彻底拆解此难题并只给 3~5 个 <=15分钟的原子动作】
请不要给我长篇空话计划报告，直接分析核心盲点，最后给出可直接按顺序执行的最小物理步骤（如要设为长期歌单，按【DFY_PRESET】输出）。

[SQLite 个人数据库近况]
$dbSnap

[今日真实耗时]
$usageSummary

[本次需要你接手分析的难题]
$question
    """.trim()
}
