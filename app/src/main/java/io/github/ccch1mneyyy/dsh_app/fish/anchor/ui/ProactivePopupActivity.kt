package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AgentProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AntiFluffValidator
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GovernanceRules
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveCard
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveCardEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveCardKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RealWorldTaskEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.MicroBlockService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.RefreezeAlarmReceiver
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.UsageStatsCollector
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoApiAgent

/**
 * Forced randomized proactive accountability & anti-fluff modal:
 * - Presents 5 rotating challenge modes (debate, usage mirror, schedule commit, 1-quiz logic, 72h radar).
 * - Blocks vague clichés, short answers, or copy-paste via AntiFluffValidator + optional AI Debate Grader.
 * - Includes 1-tap Gemini deep-dialogue escalation and a humane 20-minute real-errand snooze.
 */
class ProactivePopupActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private lateinit var card: ProactiveCard
    private lateinit var feedbackTv: TextView
    private lateinit var submitBtn: Button
    private var selectedQuizLetter: String = ""
    private var submitting = false
    private var authorizedExit = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setFinishOnTouchOutside(false)
        RefreezeAlarmReceiver.cancelPopupNotification(this)
        YumaoPrefs.setPendingProactivePopupWallMs(this, 0L)
        val dark = ClaudeTheme.isDark(this)
        ClaudeTheme.applyEdgeBars(window, dark)

        val db = YumaoDb.get(this)
        val rules = db.rulesMap()
        val c = db.activeCampaign()
        UsageStatsCollector.refreshAsyncIfStale(this, maxAgeMs = 30_000L)
        val todaySum = db.summarizeDays(1).firstOrNull()
        val targetMin = GovernanceRules.resolveInt(rules, GovernanceRules.KEY_DAILY_STUDY_TARGET_MIN, 390)
        val tips = db.listMemories(kindFilter = "mistake_tip", limit = 6).map { it.content }
        val frags = db.listMemories(kindFilter = "fragment", limit = 6).filterNot { it.resolved }.map { it.title }
        val quizQ = db.pickNextQuizQuestion(emptySet())
        val now = System.currentTimeMillis()
        val topReal = RealWorldTaskEngine.pickTopUrgentTask(db.listOpenRealTasks(20), now)
        val forceKind = intent?.getStringExtra(EXTRA_FORCE_KIND)
            ?.let { raw -> ProactiveCardKind.entries.firstOrNull { it.name == raw } }
        val triggerReason = intent?.getStringExtra(EXTRA_TRIGGER_REASON).orEmpty().trim()

        card = ProactiveCardEngine.pickRandomCard(
            rollSeed = (now / 1000L).toInt(),
            campaignName = c.name,
            task3d = c.task3dTitle,
            doneUnits = c.doneUnits,
            targetUnits = c.targetUnits,
            unitLabel = c.unitLabel,
            nearestDeadline = c.nearestDeadline,
            tomorrowFirstStep = c.tomorrowFirstStep,
            todaySummary = todaySum,
            dailyTargetMin = targetMin,
            recentMistakeTips = tips,
            unresolvedFragments = frags,
            quizQuestion = quizQ,
            urgentRealTask = topReal,
            nowWallMs = now,
            forceKind = forceKind,
            sessionGoal = YumaoPrefs.microBlockLabel(this),
            checkpointIndex = YumaoPrefs.sessionCheckpointsDone(this).coerceAtLeast(1),
        )

        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val root = ScrollView(this).apply {
            setBackgroundColor(ClaudeTheme.bgColor(dark))
            isFillViewport = true
        }
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(24), dp(18), dp(24))
        }

        val box = ClaudeTheme.makeCard(this, dark)
        if (triggerReason.isNotEmpty()) {
            box.addView(
                ClaudeTheme.makePillBadge(this, dark, "● $triggerReason", ClaudeTheme.warnAmber()).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                        .apply { bottomMargin = dp(8) }
                },
            )
        }
        box.addView(
            ClaudeTheme.makePillBadge(this, dark, card.badge, ClaudeTheme.signalAccent()).apply {
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { bottomMargin = dp(10) }
            },
        )
        box.addView(
            ClaudeTheme.makeDisplayTitle(this, dark, card.title, 20f).apply {
                setPadding(0, 0, 0, dp(10))
            },
        )
        box.addView(
            ClaudeTheme.makeBodyText(this, dark, card.body, 14f).apply {
                background = ClaudeTheme.softCardDrawable(this@ProactivePopupActivity, dark, 14)
                setPadding(dp(14), dp(12), dp(14), dp(12))
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(12) },
        )

        val quizButtons = ArrayList<Triple<String, String, Button>>()
        val qObj = card.quizQuestion
        if (card.kind == ProactiveCardKind.QUIZ_FLASH && qObj != null) {
            val letters = listOf("A", "B", "C", "D", "E", "F")
            qObj.options.forEachIndexed { idx, txt ->
                val letter = letters.getOrElse(idx) { "${idx + 1}" }
                val btn = ClaudeTheme.makeStoneButton(this, dark, "$letter. $txt").apply {
                    gravity = Gravity.START or Gravity.CENTER_VERTICAL
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                    setOnClickListener {
                        selectedQuizLetter = letter
                        quizButtons.forEach { (l, optTxt, b) ->
                            b.alpha = if (l == letter) 1f else 0.55f
                            b.text = if (l == letter) "✓ $l. $optTxt" else "$l. $optTxt"
                        }
                    }
                }
                quizButtons.add(Triple(letter, txt, btn))
                box.addView(
                    btn,
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                        .apply { bottomMargin = dp(6) },
                )
            }
        }

        val inputEt = ClaudeTheme.makeEditText(this, dark, card.inputHint).apply {
            minLines = 3
        }
        box.addView(
            inputEt,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = dp(6); bottomMargin = dp(6) },
        )

        val (initReady, initHint) = AntiFluffValidator.liveReadinessHint("", card.minChars)
        val readinessTv = ClaudeTheme.makeBodyText(this, dark, if (initReady) "● $initHint" else "○ $initHint", 12f).apply {
            typeface = ClaudeTheme.monoBoldTypeface()
            setTextColor(if (initReady) ClaudeTheme.okGreen() else ClaudeTheme.inkMuted(dark))
            setPadding(dp(4), 0, dp(4), dp(10))
        }
        box.addView(readinessTv)
        inputEt.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                val (ready, hint) = AntiFluffValidator.liveReadinessHint(s?.toString().orEmpty(), card.minChars)
                readinessTv.text = if (ready) "● $hint" else "○ $hint"
                readinessTv.setTextColor(if (ready) ClaudeTheme.okGreen() else ClaudeTheme.inkMuted(dark))
            }
        })

        feedbackTv = ClaudeTheme.makeBodyText(this, dark, "", 13f).apply {
            visibility = View.GONE
            setTextColor(ClaudeTheme.errRed())
            setPadding(dp(4), dp(4), dp(4), dp(10))
        }
        box.addView(feedbackTv)

        submitBtn = ClaudeTheme.makeTerracottaButton(this, "提交验收").apply {
            setOnClickListener { handleSubmit(inputEt, todaySum?.toBriefLine().orEmpty()) }
        }
        if (card.kind == ProactiveCardKind.REAL_TASK_PUSH && card.realTask != null) {
            val task = card.realTask!!
            submitBtn.visibility = View.GONE
            box.addView(
                ClaudeTheme.makeTerracottaButton(this, "立刻 2 分钟起手 · 15m").apply {
                    setOnClickListener {
                        MicroBlockService.startOrResume(this@ProactivePopupActivity, 15, "现实事：${task.title.take(16)}")
                        YumaoDb.get(this@ProactivePopupActivity).saveMemory(
                            kind = "fragment",
                            title = "启动现实事务：${task.title.take(24)}",
                            content = inputEt.text.toString().trim().ifBlank { task.firstStep },
                        )
                        RefreezeAlarmReceiver.scheduleNextProactivePopup(this@ProactivePopupActivity)
                        Toast.makeText(this@ProactivePopupActivity, "已启动 15m 专注：先做「${task.firstStep.take(18)}」", Toast.LENGTH_LONG).show()
                        authorizedExit = true
                        finish()
                    }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { bottomMargin = dp(8) },
            )
            box.addView(
                ClaudeTheme.makeStoneButton(this, dark, "已办完销账").apply {
                    setOnClickListener {
                        val note = inputEt.text.toString().trim()
                        if (note.length < 6) {
                            showErrorFeedback("请至少写 6 字完成实证（如“已缴清电费120元”或“已打包病历”）再销账。")
                            return@setOnClickListener
                        }
                        YumaoDb.get(this@ProactivePopupActivity).completeRealWorldTask(task.id, note)
                        RefreezeAlarmReceiver.scheduleNextProactivePopup(this@ProactivePopupActivity)
                        Toast.makeText(this@ProactivePopupActivity, "已销账现实事务", Toast.LENGTH_SHORT).show()
                        authorizedExit = true
                        finish()
                    }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { bottomMargin = dp(8) },
            )
            val realSecondaryRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            realSecondaryRow.addView(
                ClaudeTheme.makeStoneButton(this, dark, "明确改期").apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    setOnClickListener {
                        val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Shanghai")).apply {
                            timeInMillis = System.currentTimeMillis()
                        }
                        val nextDueMs: Long
                        val nextLabel: String
                        if (cal.get(java.util.Calendar.HOUR_OF_DAY) >= 19) {
                            cal.add(java.util.Calendar.DAY_OF_MONTH, 1)
                            cal.set(java.util.Calendar.HOUR_OF_DAY, 9)
                            cal.set(java.util.Calendar.MINUTE, 0)
                            cal.set(java.util.Calendar.SECOND, 0)
                            cal.set(java.util.Calendar.MILLISECOND, 0)
                            nextDueMs = cal.timeInMillis
                            nextLabel = "明早 09:00"
                        } else {
                            nextDueMs = System.currentTimeMillis() + 4 * 3600_000L
                            cal.timeInMillis = nextDueMs
                            nextLabel = "今天 %02d:%02d".format(cal.get(java.util.Calendar.HOUR_OF_DAY), cal.get(java.util.Calendar.MINUTE))
                        }
                        YumaoDb.get(this@ProactivePopupActivity).deferRealWorldTask(
                            task.id,
                            nextDueMs,
                            nextLabel,
                            inputEt.text.toString().trim().ifBlank { "弹窗明确改期" },
                        )
                        RefreezeAlarmReceiver.scheduleNextProactivePopup(this@ProactivePopupActivity)
                        Toast.makeText(this@ProactivePopupActivity, "已明确改期至 $nextLabel", Toast.LENGTH_SHORT).show()
                        authorizedExit = true
                        finish()
                    }
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) },
            )
            realSecondaryRow.addView(
                ClaudeTheme.makeStoneButton(this, dark, "战略放弃").apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    setOnClickListener {
                        YumaoDb.get(this@ProactivePopupActivity).dropRealWorldTask(task.id, "弹窗主动止损放弃")
                        RefreezeAlarmReceiver.scheduleNextProactivePopup(this@ProactivePopupActivity)
                        Toast.makeText(this@ProactivePopupActivity, "已战略放弃，释放工作记忆", Toast.LENGTH_SHORT).show()
                        authorizedExit = true
                        finish()
                    }
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
            )
            box.addView(
                realSecondaryRow,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { bottomMargin = dp(8) },
            )
        } else {
            box.addView(
                submitBtn,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { bottomMargin = dp(8) },
            )
        }

        if (card.kind == ProactiveCardKind.SCHEDULE_COMMIT) {
            box.addView(
                ClaudeTheme.makeInkButton(this, dark, "提交并启动 20m 专注").apply {
                    setOnClickListener {
                        handleSubmit(inputEt, todaySum?.toBriefLine().orEmpty(), launchMicroAfter = true)
                    }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { bottomMargin = dp(8) },
            )
        }

        val actionRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        if (card.kind == ProactiveCardKind.CHECKPOINT_10M) {
            actionRow.visibility = View.GONE
        }
        actionRow.addView(
            ClaudeTheme.makeStoneButton(this, dark, "进 Gemini 辩论").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setOnClickListener { launchGeminiDebate(todaySum?.toBriefLine().orEmpty()) }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.15f).apply { marginEnd = dp(6) },
        )
        actionRow.addView(
            ClaudeTheme.makeStoneButton(this, dark, "急事延后 20m").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setOnClickListener {
                    YumaoDb.get(this@ProactivePopupActivity).saveMemory(
                        kind = "fragment",
                        title = "主动弹窗急事顺延 20m (${card.title})",
                        content = "用户确认此刻正处理现实突发事，延后 20 分钟重弹。",
                    )
                    RefreezeAlarmReceiver.scheduleNextProactivePopup(this@ProactivePopupActivity, overrideDelayMin = 20)
                    Toast.makeText(this@ProactivePopupActivity, "已顺延 20 分钟重弹", Toast.LENGTH_SHORT).show()
                    authorizedExit = true
                    finish()
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.85f),
        )
        box.addView(actionRow)

        wrap.addView(box)
        root.addView(wrap)
        setContentView(root)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (!authorizedExit && !isFinishing) {
            YumaoDb.get(this).saveMemory(
                kind = "fragment",
                title = "主动弹窗未交账切走，10m 后追弹 (${card.title})",
                content = "用户未提交直接划回桌面，系统已安排 10 分钟后补弹。",
            )
            RefreezeAlarmReceiver.scheduleNextProactivePopup(this, overrideDelayMin = 10)
        }
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        Toast.makeText(this, "请提交 1 句真实思考（或点下方急事延后 20m）", Toast.LENGTH_SHORT).show()
    }

    private fun handleSubmit(
        inputEt: EditText,
        usageLine: String,
        launchMicroAfter: Boolean = false,
    ) {
        if (submitting) return
        val qObj = card.quizQuestion
        if (card.kind == ProactiveCardKind.QUIZ_FLASH && qObj != null) {
            if (selectedQuizLetter.isBlank()) {
                showErrorFeedback("请先点选 A/B/C/D 选项，再用一句话说明理由。")
                return
            }
            if (!selectedQuizLetter.equals(qObj.answer.trim().take(1), ignoreCase = true)) {
                YumaoDb.get(this).recordQuizAttempt(qObj.id, false)
                showErrorFeedback("选项不对（答案应为 ${qObj.answer}）：请看完解析「${qObj.analysis}」，重新用大白话写出防踩坑理由再提交。")
                return
            }
            YumaoDb.get(this).recordQuizAttempt(qObj.id, true)
        }

        val answer = inputEt.text.toString().trim()
        if (card.kind == ProactiveCardKind.CHECKPOINT_10M) {
            val check = AntiFluffValidator.validate(answer, minChars = card.minChars)
            if (!check.passed) {
                showErrorFeedback(check.reason)
                return
            }
            val ckIdx = YumaoPrefs.sessionCheckpointsDone(this).coerceAtLeast(1)
            val db = YumaoDb.get(this)
            db.saveMemory(
                kind = "micro_block",
                title = "🎯 45m局 第${ckIdx}段 10m打点",
                content = answer,
            )
            db.appendChatMessage(
                role = "assistant",
                content = "🎯 第 $ckIdx 个 10m 打点过关：$answer（继续下一段！）",
                toolBadges = listOf("⏱ 10m验收过关"),
                moodTag = "专注局打点",
            )
            Toast.makeText(this, "✓ 第 $ckIdx 个 10m 打点过关，继续专注下一段！", Toast.LENGTH_SHORT).show()
            authorizedExit = true
            finish()
            return
        }
        submitting = true
        submitBtn.isEnabled = false
        submitBtn.text = "裁判核验中…"

        YumaoApiAgent.gradePopupSubmission(
            context = this,
            cardTitle = card.title,
            cardPrompt = card.body + "\n（参考用时：$usageLine）",
            userAnswer = answer,
            minChars = card.minChars,
            commitScheduleStep = (card.kind == ProactiveCardKind.SCHEDULE_COMMIT),
        ) { passed, feedback ->
            main.post {
                submitting = false
                submitBtn.isEnabled = true
                submitBtn.text = "提交验收"
                if (!passed) {
                    showErrorFeedback(feedback)
                } else {
                    if (launchMicroAfter) {
                        MicroBlockService.startOrResume(this@ProactivePopupActivity, 20, answer.take(24))
                    }
                    RefreezeAlarmReceiver.scheduleNextProactivePopup(this@ProactivePopupActivity)
                    Toast.makeText(this@ProactivePopupActivity, feedback, Toast.LENGTH_LONG).show()
                    authorizedExit = true
                    finish()
                }
            }
        }
    }

    private fun launchGeminiDebate(usageLine: String) {
        val brief = AgentProtocol.buildGeminiCardDirective(
            cardTitle = card.title,
            cardPrompt = card.body,
            usageLine = usageLine.ifBlank { "暂无当日统计" },
        )
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("语锚弹窗辩论题", brief))
        val pm = packageManager
        val intent = pm.getLaunchIntentForPackage(ProtectedAppPolicy.GEMINI_PACKAGE)
            ?: pm.getLaunchIntentForPackage(ProtectedAppPolicy.GOOGLE_LIVE_HOST_PACKAGE)
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { startActivity(intent) }
            Toast.makeText(this, "已复制弹窗题目去 Gemini 深聊，聊完回语锚贴入【语锚指令】", Toast.LENGTH_LONG).show()
            authorizedExit = true
            finish()
        } else {
            Toast.makeText(this, "已复制题目到剪贴板，但未检测到 Gemini App", Toast.LENGTH_LONG).show()
        }
    }

    private fun showErrorFeedback(msg: String) {
        feedbackTv.visibility = View.VISIBLE
        feedbackTv.text = msg
    }

    companion object {
        const val EXTRA_FORCE_KIND = "force_kind"
        const val EXTRA_TRIGGER_REASON = "trigger_reason"
    }
}
