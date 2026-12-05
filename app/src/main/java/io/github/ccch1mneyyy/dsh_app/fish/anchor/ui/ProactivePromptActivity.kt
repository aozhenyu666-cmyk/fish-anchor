package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.a11y.GeminiLauncher
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorStateMachine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DepartmentId
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DynamicModalSpec
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GovernanceProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PopupCardType
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PopupDecision
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PracticeTrack
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactivePopupDeck
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.AnchorStore
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.DailyUsageStatsCollector
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.GovernanceBrainExecutor
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.KeepAliveWatchdog
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ShizukuFreezeController

/**
 * Schema-driven dynamic proactive modal card (shown proactively even when unlocked):
 * - Disables impulsive outer-scrim tap dismissal & enforces countdown friction on "稍后再说".
 * - Renders AI-pushed `DynamicModalSpec` (`PROACTIVE_PROBE`, `PLAN_PICKER`, `DISCIPLINE_INTERVENE`,
 *   `EXAM_HEARTBEAT`, `GEMINI_RELAY`) OR local fallback micro-cards (Practice / Dept / Usage / Inbox).
 */
class ProactivePromptActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private lateinit var cardBox: LinearLayout
    private var dismissBtn: TextView? = null
    private var dismissUnlockElapsedMs: Long = 0L

    private val dismissTicker = object : Runnable {
        override fun run() {
            val tv = dismissBtn ?: return
            val remSec = ((dismissUnlockElapsedMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L) / 1000L).toInt()
            if (remSec <= 0) {
                tv.text = "跳过本次（将记录防逃避计数）"
                tv.isEnabled = true
                tv.alpha = 0.85f
            } else {
                tv.text = "请先思考（${remSec}s 后可跳过）"
                tv.isEnabled = false
                tv.alpha = 0.45f
                main.postDelayed(this, 500L)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AnchorStore.init(this)
        DailyUsageStatsCollector.refreshIfStale(this, 60_000L)

        val dark = ClaudeTheme.isDark(this)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }

        val scrim = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#B8141413"))
            setPadding(dp(20), dp(40), dp(20), dp(40))
            // Outer scrim tap intentionally does NOT close the proactive modal (anti-impulse).
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = false
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER,
            )
        }
        cardBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = ClaudeTheme.cardDrawable(this@ProactivePromptActivity, dark, 22)
            setPadding(dp(20), dp(20), dp(20), dp(18))
            isClickable = true
            isFocusable = true
        }
        scroll.addView(cardBox)
        scrim.addView(scroll)
        setContentView(scrim)

        renderModal(dark, dp)
    }

    override fun onResume() {
        super.onResume()
        AnchorStore.ownUiResumed = true
    }

    override fun onPause() {
        AnchorStore.ownUiResumed = false
        super.onPause()
    }

    override fun onDestroy() {
        main.removeCallbacks(dismissTicker)
        super.onDestroy()
    }

    private fun renderModal(dark: Boolean, dp: (Int) -> Int) {
        val rawDynamic = intent?.getStringExtra(EXTRA_DYNAMIC_MODAL_JSON).orEmpty()
            .ifBlank { AnchorStore.runtime.pendingModalJson }
        val dynamicSpec = if (intent?.getStringExtra(EXTRA_FORCE_TYPE).isNullOrBlank()) {
            DynamicModalSpec.fromJson(rawDynamic)
        } else null

        cardBox.removeAllViews()
        var lockSec = 8

        if (dynamicSpec != null) {
            AnchorStore.updateRuntime(this) { it.copy(pendingModalJson = "") }
            lockSec = dynamicSpec.lockDismissSec.coerceIn(0, 20)
            renderDynamicSpec(dynamicSpec, dark, dp)
        } else {
            renderStaticDeckCard(dark, dp)
        }

        val day = AnchorStore.todayKey()
        dismissUnlockElapsedMs = SystemClock.elapsedRealtime() + lockSec * 1000L
        val skipTv = TextView(this).apply {
            text = if (lockSec > 0) "请先思考（${lockSec}s 后可跳过）" else "跳过本次"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = ClaudeTheme.thickBodyTypeface()
            setTextColor(ClaudeTheme.inkMuted(dark))
            gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, dp(2))
            setOnClickListener {
                AnchorStore.updateRuntime(this@ProactivePromptActivity) { rt ->
                    rt.copy(consecutiveModalSkips = rt.consecutiveModalSkips + 1, pendingModalJson = "")
                }
                AnchorStore.db(this@ProactivePromptActivity).logTelemetry(day, "modal_skip", "", "主动浮窗跳过")
                finish()
            }
        }
        dismissBtn = skipTv
        cardBox.addView(skipTv)
        main.removeCallbacks(dismissTicker)
        main.post(dismissTicker)
    }

    private fun markRespondedAndFinish(toastMsg: String) {
        AnchorStore.updateRuntime(this) { rt -> rt.copy(consecutiveModalSkips = 0, pendingModalJson = "") }
        Toast.makeText(this, toastMsg, Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun renderDynamicSpec(spec: DynamicModalSpec, dark: Boolean, dp: (Int) -> Int) {
        cardBox.addView(ClaudeTheme.makePillBadge(this, dark, spec.badge, ClaudeTheme.terracotta()).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
        })
        cardBox.addView(ClaudeTheme.makeDisplayTitle(this, dark, spec.title, 19f).apply { setPadding(0, 0, 0, dp(6)) })
        cardBox.addView(ClaudeTheme.makeBodyText(this, dark, spec.body, 13.5f).apply { setPadding(0, 0, 0, dp(12)) })

        val inputEdit = if (spec.requireInput || spec.inputHint.isNotBlank()) {
            ClaudeTheme.makeEditText(this, dark, spec.inputHint.ifBlank { "补充一句事实或卡点…" }).apply {
                minLines = 2
                maxLines = 4
            }.also { ed ->
                cardBox.addView(ed, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(10)
                })
            }
        } else null

        val day = AnchorStore.todayKey()
        val nowElapsed = SystemClock.elapsedRealtime()
        val cfg = AnchorStore.config(this)

        for (opt in spec.options) {
            cardBox.addView(
                ClaudeTheme.makeInkButton(this, dark, opt.label).apply {
                    setOnClickListener {
                        val txt = inputEdit?.text?.toString()?.trim().orEmpty()
                        if (spec.requireInput && txt.isBlank()) {
                            Toast.makeText(this@ProactivePromptActivity, "请先填写一行内容再提交", Toast.LENGTH_SHORT).show()
                            return@setOnClickListener
                        }
                        if (txt.isNotBlank()) {
                            AnchorStore.db(this@ProactivePromptActivity).logTelemetry(day, "modal_reply", opt.id, txt)
                        }
                        when (opt.actionHint.lowercase()) {
                            "exam_2h" -> {
                                val preset = GovernanceProtocol.DEFAULT_PLAYBOOKS.first()
                                val msg = GovernanceBrainExecutor.startPlaybookPreset(this@ProactivePromptActivity, preset)
                                markRespondedAndFinish(msg)
                            }
                            "low_15" -> {
                                val preset = GovernanceProtocol.DEFAULT_PLAYBOOKS[1]
                                val msg = GovernanceBrainExecutor.startPlaybookPreset(this@ProactivePromptActivity, preset)
                                markRespondedAndFinish(msg)
                            }
                            "errand_10", "errand_15" -> {
                                val pkg = "com.tencent.mm"
                                AnchorStore.updateRuntime(this@ProactivePromptActivity) { rt ->
                                    AnchorStateMachine.enterPermit(rt, pkg, 10, day, nowElapsed, cfg)
                                }
                                ShizukuFreezeController.unfreezeSingle(this@ProactivePromptActivity, pkg, "modal_errand")
                                KeepAliveWatchdog.schedulePermitExpireAlarm(this@ProactivePromptActivity, pkg, System.currentTimeMillis() + 10 * 60_000L)
                                markRespondedAndFinish("已放行微信 10m 处理杂事，到期复冻")
                            }
                            "brick_10" -> {
                                AnchorStore.updateRuntime(this@ProactivePromptActivity) { rt ->
                                    AnchorStateMachine.enterPureBrick(rt, nowElapsed, 10, cfg, "modal_brick_10")
                                }
                                ShizukuFreezeController.freezeAll(this@ProactivePromptActivity, "modal_brick_10")
                                startActivity(Intent(this@ProactivePromptActivity, AnchorLockActivity::class.java))
                                markRespondedAndFinish("已切入 10m 纯变砖收心")
                            }
                            "defense" -> {
                                AnchorStore.updateRuntime(this@ProactivePromptActivity) { rt ->
                                    AnchorStateMachine.enterDefenseAudit(rt, nowElapsed, "heartbeat_early_defense")
                                }
                                startActivity(Intent(this@ProactivePromptActivity, VerifySubmissionActivity::class.java).apply {
                                    putExtra(VerifySubmissionActivity.EXTRA_MODE, VerifySubmissionActivity.MODE_DEFENSE_AUDIT)
                                })
                                markRespondedAndFinish("进入汇报答辩席")
                            }
                            "open_gemini" -> {
                                val brief = GovernanceBrainExecutor.buildGeminiEscalationBrief(
                                    AnchorStore.db(this@ProactivePromptActivity).buildBrainContextSnapshot(day),
                                    AnchorStore.usageHistory(this@ProactivePromptActivity).toBriefSummary(day),
                                    spec.geminiPrompt.ifBlank { txt.ifBlank { spec.title } },
                                )
                                GeminiLauncher.copyToClipboard(this@ProactivePromptActivity, brief, "语锚中枢外援")
                                GeminiLauncher.launchPlanPass(this@ProactivePromptActivity)
                                markRespondedAndFinish("已复制上下文并拉起 Gemini")
                            }
                            "keep_exam" -> {
                                AnchorStore.db(this@ProactivePromptActivity).logTelemetry(day, "exam_heartbeat_ok", "", txt)
                                markRespondedAndFinish("考场心跳已确认，继续冲刺")
                            }
                            "confirm_wake" -> {
                                AnchorStore.updateRuntime(this@ProactivePromptActivity) { rt ->
                                    rt.copy(
                                        pendingWakeProofTitle = "",
                                        wakeProofAttempts = 0,
                                        wakeProofRepromptElapsedMs = 0L,
                                        lastReason = "wake_proof_confirmed",
                                    )
                                }
                                AnchorStore.db(this@ProactivePromptActivity).logTelemetry(day, "wake_proof_confirmed", "", txt)
                                markRespondedAndFinish("✓ 已确认物理起手动作，正式计时推进中")
                            }
                            else -> {
                                val feedback = txt.ifBlank { opt.label }
                                GovernanceBrainExecutor.submitToBrain(this@ProactivePromptActivity, "浮窗反馈[${spec.title}]: $feedback") { r, _, _ ->
                                    markRespondedAndFinish(r.take(50))
                                }
                            }
                        }
                    }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(8)
                },
            )
        }

        if (spec.options.isEmpty() || inputEdit != null) {
            cardBox.addView(
                ClaudeTheme.makeTerracottaButton(this, "提交并交由中枢推进").apply {
                    setOnClickListener {
                        val txt = inputEdit?.text?.toString()?.trim().orEmpty()
                        if (spec.requireInput && txt.length < 3) {
                            Toast.makeText(this@ProactivePromptActivity, "请至少写 3 个字再提交", Toast.LENGTH_SHORT).show()
                            return@setOnClickListener
                        }
                        GovernanceBrainExecutor.submitToBrain(
                            this@ProactivePromptActivity,
                            "浮窗提交[${spec.title}]: ${txt.ifBlank { "已确认" }}",
                        ) { reply, _, _ ->
                            markRespondedAndFinish(reply.take(50))
                        }
                    }
                },
            )
        }
    }

    private fun renderStaticDeckCard(dark: Boolean, dp: (Int) -> Int) {
        val nowWall = System.currentTimeMillis()
        val day = AnchorStore.todayKey(nowWall)
        val usageSnap = AnchorStore.usageHistory(this).snapshotFor(day)
        val practice = AnchorStore.practices(this)
        val deptState = AnchorStore.departments(this)
        val openFrags = AnchorStore.openFragmentsSorted(this)
        AnchorStore.flipRollSeed++

        val forced = intent?.getStringExtra(EXTRA_FORCE_TYPE)
        val decision = when (forced) {
            PopupCardType.LONG_TERM_PRACTICE.name -> PopupDecision(PopupCardType.LONG_TERM_PRACTICE, "manual_preview")
            PopupCardType.USAGE_AUDIT.name -> PopupDecision(PopupCardType.USAGE_AUDIT, "manual_preview")
            PopupCardType.DEPT_AUDIT.name -> PopupDecision(
                PopupCardType.DEPT_AUDIT,
                "manual_preview",
                deptTarget = deptState.rotationForRoll(AnchorStore.flipRollSeed),
            )
            else -> ProactivePopupDeck.chooseStandaloneProactiveCard(
                practiceState = practice,
                usageToday = usageSnap,
                openFragments = openFrags,
                deptState = deptState,
                dayKey = day,
                minuteOfDay = AnchorStore.minuteOfDay(nowWall),
                nowWall = nowWall,
                roll = AnchorStore.flipRollSeed + (nowWall / 60_000L).toInt(),
                lastUsageAuditDay = AnchorStore.lastUsageAuditDay,
                lastPracticePromptDay = AnchorStore.lastPracticePromptDay,
                lastDeptPromptDay = AnchorStore.lastDeptPromptDay,
            )
        }

        when (decision.type) {
            PopupCardType.LONG_TERM_PRACTICE -> {
                cardBox.addView(ClaudeTheme.makePillBadge(this, dark, "主动浮窗 · 长期规划", ClaudeTheme.terracotta()).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(10)
                    }
                })
                cardBox.addView(ClaudeTheme.makeDisplayTitle(this, dark, "补一条长期主线或唤醒备忘", 19f).apply { setPadding(0, 0, 0, dp(6)) })
                cardBox.addView(ClaudeTheme.makeMutedText(this, dark, "避免只顾短期执行块，花 20 秒写下一条长期推进方向。", 12.5f).apply { setPadding(0, 0, 0, dp(10)) })
                val domEdit = ClaudeTheme.makeEditText(this, dark, "领域（如：公考 / 编程 / 家务）")
                val titleEdit = ClaudeTheme.makeEditText(this, dark, "主线标题")
                val nextEdit = ClaudeTheme.makeEditText(this, dark, "下一步物理动作")
                val wakeEdit = ClaudeTheme.makeEditText(this, dark, "可选：唤醒日期 yyyy-MM-dd（留空即激活）")
                cardBox.addView(domEdit, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
                cardBox.addView(titleEdit, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
                cardBox.addView(nextEdit, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
                cardBox.addView(wakeEdit, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })
                cardBox.addView(ClaudeTheme.makeTerracottaButton(this, "提交并入库").apply {
                    setOnClickListener {
                        val t = titleEdit.text.toString().trim()
                        if (t.isEmpty()) { Toast.makeText(this@ProactivePromptActivity, "请先填写主线标题", Toast.LENGTH_SHORT).show(); return@setOnClickListener }
                        val wake = wakeEdit.text.toString().trim()
                        val nowW = System.currentTimeMillis()
                        AnchorStore.updatePractices(this@ProactivePromptActivity) { s ->
                            s.upsert(
                                PracticeTrack(
                                    id = "prac_${nowW.toString(36)}",
                                    domain = domEdit.text.toString().trim().ifBlank { "主线" },
                                    title = t,
                                    nextAction = nextEdit.text.toString().trim().ifBlank { t },
                                    status = if (wake.isNotBlank()) PracticeTrack.STATUS_PARKED else PracticeTrack.STATUS_ACTIVE,
                                    wakeDate = wake,
                                    updatedAtWall = nowW,
                                ),
                            )
                        }
                        AnchorStore.lastPracticePromptDay = day
                        AnchorStore.persistRuntimeNow(this@ProactivePromptActivity)
                        markRespondedAndFinish("已写入长期主线")
                    }
                })
            }

            PopupCardType.DEPT_AUDIT -> {
                val dept = decision.deptTarget ?: DepartmentId.INFO_GATHER
                cardBox.addView(ClaudeTheme.makePillBadge(this, dark, "四部门随机抽查 · ${dept.displayName}", ClaudeTheme.terracotta()).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(10)
                    }
                })
                cardBox.addView(ClaudeTheme.makeDisplayTitle(this, dark, dept.displayName, 20f).apply { setPadding(0, 0, 0, dp(6)) })
                cardBox.addView(ClaudeTheme.makeBodyText(this, dark, dept.roleBrief, 13.5f).apply { setPadding(0, 0, 0, dp(8)) })
                val prev = deptState.latestFor(dept)
                if (prev != null) {
                    cardBox.addView(ClaudeTheme.makeMutedText(this, dark, "上次结论（${prev.score}分）：${prev.keyTakeaway}", 12.5f).apply { setPadding(0, 0, 0, dp(10)) })
                }
                cardBox.addView(
                    ClaudeTheme.makeTerracottaButton(this, "去 Gemini 沟通并回传验收").apply {
                        setOnClickListener {
                            val brief = deptState.buildGeminiDeptBrief(
                                dept = dept,
                                day = day,
                                usageSummary = AnchorStore.usageHistory(this@ProactivePromptActivity).toBriefSummary(day),
                                activeBlockTitle = AnchorStore.queue(this@ProactivePromptActivity).currentBlock()?.title.orEmpty(),
                            )
                            GeminiLauncher.copyToClipboard(this@ProactivePromptActivity, brief, "语锚四部门·${dept.displayName}")
                            AnchorStore.lastDeptPromptDay = day
                            AnchorStore.persistRuntimeNow(this@ProactivePromptActivity)
                            GeminiLauncher.launchPlanPass(this@ProactivePromptActivity) { ok -> if (ok) finish() }
                        }
                    },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
                )
                cardBox.addView(
                    ClaudeTheme.makeInkButton(this, dark, "已聊完，直接提交过程盲测验收").apply {
                        setOnClickListener {
                            AnchorStore.lastDeptPromptDay = day
                            AnchorStore.persistRuntimeNow(this@ProactivePromptActivity)
                            startActivity(Intent(this@ProactivePromptActivity, VerifySubmissionActivity::class.java).apply {
                                putExtra(VerifySubmissionActivity.EXTRA_MODE, VerifySubmissionActivity.MODE_DEPT_AUDIT)
                                putExtra(VerifySubmissionActivity.EXTRA_DEPT_ID, dept.id)
                            })
                            finish()
                        }
                    },
                )
            }

            PopupCardType.USAGE_AUDIT -> {
                cardBox.addView(ClaudeTheme.makePillBadge(this, dark, "主动浮窗 · 今日时长对账", ClaudeTheme.terracotta()).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(10)
                    }
                })
                if (usageSnap != null) {
                    val topStr = usageSnap.topApps.take(5).joinToString("\n") { "• ${it.label} [${it.tier}] ${it.minutes}m" }
                    cardBox.addView(
                        ClaudeTheme.makeBodyText(
                            this,
                            dark,
                            "**今日总亮屏 ${usageSnap.totalScreenMin}m**（工具 ${usageSnap.studyMin}m · 灰区 ${usageSnap.grayMin}m · 娱乐 ${usageSnap.entertainmentMin}m）\n$topStr",
                            13.5f,
                        ).apply { setPadding(0, 0, 0, dp(12)) },
                    )
                }
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                fun tagBtn(label: String, tag: String) = ClaudeTheme.makeStoneButton(this, dark, label).apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    setOnClickListener {
                        AnchorStore.updateUsageHistory(this@ProactivePromptActivity) { h -> h.recordAttribution(day, tag) }
                        AnchorStore.lastUsageAuditDay = day
                        AnchorStore.persistRuntimeNow(this@ProactivePromptActivity)
                        markRespondedAndFinish("已定性：$tag")
                    }
                }
                row.addView(tagBtn("正常放风", "正常放风"), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
                row.addView(tagBtn("查资料超时", "查资料超时"), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
                row.addView(tagBtn("失控刷屏", "失控刷屏"), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                cardBox.addView(row)
            }

            PopupCardType.INBOX_TRIAGE -> {
                val item = decision.inboxTarget
                cardBox.addView(ClaudeTheme.makePillBadge(this, dark, "主动浮窗 · 消化碎片", ClaudeTheme.terracotta()).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(10)
                    }
                })
                if (item != null) {
                    cardBox.addView(ClaudeTheme.makeDisplayTitle(this, dark, item.text, 18f).apply { setPadding(0, 0, 0, dp(12)) })
                    val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                    row.addView(ClaudeTheme.makeStoneButton(this, dark, "升为主线").apply {
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                        setOnClickListener {
                            val nowW = System.currentTimeMillis()
                            AnchorStore.updatePractices(this@ProactivePromptActivity) { s ->
                                s.upsert(PracticeTrack("prac_${nowW.toString(36)}", "碎片升级", item.text.take(40), item.text, PracticeTrack.STATUS_ACTIVE, updatedAtWall = nowW))
                            }
                            AnchorStore.markFragmentDone(this@ProactivePromptActivity, item.id, true)
                            markRespondedAndFinish("已升为长期主线")
                        }
                    }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
                    row.addView(ClaudeTheme.makeStoneButton(this, dark, "去拆块").apply {
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                        setOnClickListener { GeminiLauncher.launchPlanPass(this@ProactivePromptActivity) { ok -> if (ok) finish() } }
                    }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
                    row.addView(ClaudeTheme.makeStoneButton(this, dark, "清理").apply {
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                        setOnClickListener {
                            AnchorStore.markFragmentDone(this@ProactivePromptActivity, item.id, true)
                            markRespondedAndFinish("已清理碎片")
                        }
                    }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    cardBox.addView(row)
                }
            }

            PopupCardType.TASK_FOCUS -> finish()
        }
    }

    companion object {
        const val EXTRA_FORCE_TYPE = "forceType"
        const val EXTRA_DYNAMIC_MODAL_JSON = "dynamicModalJson"
    }
}
