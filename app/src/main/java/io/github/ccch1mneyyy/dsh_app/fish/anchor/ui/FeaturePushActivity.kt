package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AccountabilityEscalator
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AgentProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AntiFluffValidator
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BreakBankPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DailyUsageSummary
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchOutcome
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EnergyMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FeaturePushStage
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiBridgeParser
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GovernanceRules
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.CampaignRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.EntertainmentFreezeController
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.GeminiLiveProbe
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.MicroBlockService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.RefreezeAlarmReceiver
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TailscaleBridgeClient
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.UsageStatsCollector
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoApiAgent

/**
 * Boutique Zero-Initiative Feature-Push Screen:
 * Actively puts Fish Anchor's 5 core consoles (Focus Dial Launchpad, Gemini Live Voice Stage,
 * Single-App Break Bank Vault, 24h Rhythm Chart Studio, Evening Settlement) directly in front of the user.
 */
class FeaturePushActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private lateinit var stage: FeaturePushStage
    private var previewMode = false
    private var rhythmAttemptRound = 0
    private var debriefMode = false
    private var depositBonusMin = 0
    private var authorizedExit = false
    private var appliedThemeSig = ""
    private var feedbackTv: TextView? = null
    private var snoozeReasonSource: (() -> String)? = null
    private var todaySumCache: DailyUsageSummary? = null
    private var openedAtWallMs = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        openedAtWallMs = System.currentTimeMillis()
        appliedThemeSig = ClaudeTheme.activeThemeSignature(this)
        stage = FeaturePushStage.fromCode(intent?.getStringExtra(EXTRA_STAGE))
        previewMode = intent?.getBooleanExtra(EXTRA_PREVIEW_MODE, false) == true
        debriefMode = intent?.getBooleanExtra(EXTRA_DEBRIEF_MODE, false) == true
        depositBonusMin = intent?.getIntExtra(EXTRA_DEPOSIT_BONUS_MIN, 0) ?: 0
        val triggerReason = intent?.getStringExtra(EXTRA_TRIGGER_REASON).orEmpty().trim()
        setFinishOnTouchOutside(previewMode)

        if (!previewMode) {
            RefreezeAlarmReceiver.cancelPopupNotification(this)
            YumaoPrefs.setPendingFeatureStage(this, "")
            YumaoPrefs.setLastPopupDispatchedWallMs(this, 0L)
        }

        val dark = ClaudeTheme.isDark(this)
        ClaudeTheme.applyEdgeBars(window, dark)
        @Suppress("DEPRECATION")
        window.statusBarColor = ClaudeTheme.claudeParchmentBg()
        @Suppress("DEPRECATION")
        window.navigationBarColor = ClaudeTheme.claudeParchmentBg()

        val db = YumaoDb.get(this)
        val rules = db.rulesMap()
        val campaign = db.activeCampaign()
        UsageStatsCollector.refreshAsyncIfStale(this, maxAgeMs = 30_000L)
        val todaySum = db.summarizeDays(1).firstOrNull()
        todaySumCache = todaySum
        val targetMin = GovernanceRules.resolveInt(rules, GovernanceRules.KEY_DAILY_STUDY_TARGET_MIN, 390)

        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val root = ScrollView(this).apply {
            setBackgroundColor(ClaudeTheme.claudeParchmentBg())
            isFillViewport = true
            clipChildren = false
            clipToPadding = false
        }
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(dp(18), dp(22), dp(18), dp(24))
        }
        val box = ClaudeTheme.makeClaudeEditorialCard(this, topAccentColor = ClaudeTheme.claudeTerracotta())

        if (previewMode) {
            box.addView(
                ClaudeTheme.makePillBadge(this, dark, "功能推面预览 · 返回键退出", ClaudeTheme.claudeTerracotta()).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                        .apply { bottomMargin = dp(8) }
                },
            )
        } else if (triggerReason.isNotEmpty()) {
            val badge = ClaudeTheme.makePillBadge(this, dark, "主动推送 · $triggerReason", ClaudeTheme.claudeTerracotta()).apply {
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { bottomMargin = dp(8) }
            }
            box.addView(badge)
        }

        val fbTv = ClaudeTheme.makeClaudeBody(this, "", 13.5f).apply {
            visibility = View.GONE
            setTextColor(ClaudeTheme.errRed())
            setPadding(dp(4), dp(4), dp(4), dp(8))
        }
        feedbackTv = fbTv

        when (stage) {
            FeaturePushStage.FOCUS_LAUNCHPAD -> buildFocusLaunchpad(box, dark, dp, campaign)
            FeaturePushStage.GEMINI_VOICE_STAGE -> buildGeminiVoiceStage(box, dark, dp, campaign, todaySum)
            FeaturePushStage.BREAK_BANK_VAULT -> buildBreakBankVault(box, dark, dp, db, rules)
            FeaturePushStage.USAGE_RHYTHM_STUDIO -> buildUsageRhythmStudio(box, dark, dp, todaySum, targetMin)
            FeaturePushStage.EVENING_SETTLEMENT -> buildEveningSettlement(box, dark, dp, db, campaign, todaySum)
        }

        if (MotionKit.areAnimationsEnabled(this)) {
            box.alpha = 0f
            box.translationY = dp(18).toFloat()
            box.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(240L)
                .setInterpolator(MotionKit.EASE_OUT_EXPO)
                .start()
            val innerStagger = (0 until minOf(box.childCount, 5)).map { box.getChildAt(it) }
            MotionKit.staggerEnter(innerStagger, baseDelayMs = 45L, stepMs = 24L, slideDp = 8)
        }

        wrap.addView(box)
        root.addView(wrap)
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService.ownUiResumed = true
        if (appliedThemeSig != ClaudeTheme.activeThemeSignature(this)) {
            recreate()
        }
    }

    override fun onPause() {
        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService.ownUiResumed = false
        super.onPause()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (previewMode) return
        if (!authorizedExit && !isFinishing) {
            val outcome = AccountabilityEscalator.onPopupEscapedOrIgnored(YumaoPrefs.unansweredPopupStreak(this))
            YumaoPrefs.setUnansweredPopupStreak(this, outcome.nextStreak)
            if (outcome.breakBankPenaltyMin > 0) {
                YumaoPrefs.addBreakBankMinutes(this, -outcome.breakBankPenaltyMin)
            }
            if (outcome.tightenBlacklist) {
                EntertainmentFreezeController.freezeBlacklist(this, "feature_push_escape_${outcome.nextStreak}")
            }
            YumaoDb.get(this).saveMemory(
                kind = "fragment",
                title = "⚠️ ${outcome.tier.label} (${stage.label})",
                content = outcome.bannerMessage,
            )
            val elapsedSec = ((System.currentTimeMillis() - openedAtWallMs) / 1000L).toInt().coerceAtLeast(1)
            YumaoDb.get(this).logDispatchEvent(
                channel = "feature_push",
                target = stage.label,
                outcome = if (outcome.breakBankPenaltyMin > 0) DispatchOutcome.PENALIZED else DispatchOutcome.ESCAPED,
                durationSec = elapsedSec,
                bankDeltaMin = -outcome.breakBankPenaltyMin,
                verdictText = outcome.bannerMessage,
            )
            RefreezeAlarmReceiver.scheduleNextProactivePopup(this, overrideDelayMin = outcome.retryDelayMin)
        }
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (previewMode) {
            authorizedExit = true
            finish()
            return
        }
        Toast.makeText(this, "请选一个开局动作，或点下方「急事延后」", Toast.LENGTH_SHORT).show()
    }

    private fun markFulfilled(
        outcome: DispatchOutcome = DispatchOutcome.COMPLETED,
        bankDeltaMin: Int = 0,
        note: String = stage.subtitle,
    ) {
        if (previewMode) return
        val now = System.currentTimeMillis()
        val elapsedSec = ((now - openedAtWallMs) / 1000L).toInt().coerceAtLeast(1)
        YumaoDb.get(this).logDispatchEvent(
            channel = "feature_push",
            target = stage.label,
            outcome = outcome,
            durationSec = elapsedSec,
            bankDeltaMin = bankDeltaMin,
            verdictText = note,
            nowWallMs = now,
        )
        YumaoPrefs.setUnansweredPopupStreak(this, 0)
        YumaoPrefs.setLastPopupDispatchedWallMs(this, 0L)
        YumaoPrefs.updateDriftAnchor(
            this,
            now,
            todaySumCache?.coreInvestedMin ?: 0,
            todaySumCache?.unlockCount ?: 0,
        )
    }

    private fun showInlineError(msg: String, shakeTarget: View? = null) {
        feedbackTv?.let {
            it.visibility = View.VISIBLE
            it.text = msg
            MotionKit.shakeError(it)
        } ?: Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
        if (shakeTarget != null) MotionKit.shakeError(shakeTarget)
    }

    private fun makeSnoozeButton(dark: Boolean): Button {
        val used = YumaoPrefs.todaySnoozeCount(this)
        val lbl = if (used < AccountabilityEscalator.FREE_SNOOZE_DAILY_CAP) {
            "急事延后 20m"
        } else {
            "超额延后 (-${AccountabilityEscalator.EXTRA_SNOOZE_PENALTY_MIN}m)"
        }
        return ClaudeTheme.makeStoneButton(this, dark, lbl).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setOnClickListener {
                val reason = snoozeReasonSource?.invoke().orEmpty()
                val decision = AccountabilityEscalator.evaluateSnoozeRequest(used, reason)
                if (!decision.allowed) {
                    showInlineError(decision.message)
                    return@setOnClickListener
                }
                if (previewMode) {
                    Toast.makeText(this@FeaturePushActivity, "预览模式：${decision.message}", Toast.LENGTH_SHORT).show()
                    authorizedExit = true
                    finish()
                    return@setOnClickListener
                }
                YumaoPrefs.incrementTodaySnoozeCount(this@FeaturePushActivity)
                if (decision.penaltyMin > 0) {
                    YumaoPrefs.addBreakBankMinutes(this@FeaturePushActivity, -decision.penaltyMin)
                }
                val elapsedSec = ((System.currentTimeMillis() - openedAtWallMs) / 1000L).toInt().coerceAtLeast(1)
                YumaoDb.get(this@FeaturePushActivity).logDispatchEvent(
                    channel = "feature_push",
                    target = stage.label,
                    outcome = DispatchOutcome.SNOOZED,
                    durationSec = elapsedSec,
                    bankDeltaMin = -decision.penaltyMin,
                    verdictText = reason.ifBlank { decision.message },
                )
                YumaoPrefs.setUnansweredPopupStreak(this@FeaturePushActivity, 0)
                RefreezeAlarmReceiver.scheduleNextProactivePopup(this@FeaturePushActivity, overrideDelayMin = decision.delayMin)
                Toast.makeText(this@FeaturePushActivity, decision.message, Toast.LENGTH_LONG).show()
                authorizedExit = true
                finish()
            }
        }
    }

    // 1. FOCUS_LAUNCHPAD: Zen dial + 15m/20m/45m pills + 1-tap start
    private fun buildFocusLaunchpad(
        box: LinearLayout,
        dark: Boolean,
        dp: (Int) -> Int,
        campaign: CampaignRow,
    ) {
        box.addView(ClaudeTheme.makeClaudeEyebrow(this, "FOCUS LAUNCHPAD · 专注局启动台").apply { setPadding(0, 0, 0, dp(4)) })
        box.addView(ClaudeTheme.makeClaudeSerifTitle(this, campaign.task3dTitle.ifBlank { campaign.name }, 21f).apply { setPadding(0, 0, 0, dp(10)) })

        val dial = FocusDialView(this, dark)
        val defaultMin = when (campaign.energyMode) {
            EnergyMode.LOW_BATTERY -> 15
            EnergyMode.ERRAND_WORKDAY -> 20
            EnergyMode.NORMAL_SPRINT -> 45
        }
        var selectedMin = defaultMin
        dial.setDurationMinutes(selectedMin, animate = false)
        box.addView(
            dial,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(12)
            },
        )

        val options = listOf(15 to "15m 残血", 20 to "20m 催命哨", 45 to "45m 专注局")
        val chipRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val btns = ArrayList<Pair<Int, Button>>()
        fun stylePills() {
            btns.forEach { (mins, b) ->
                val active = mins == selectedMin
                b.background = ClaudeTheme.buttonBackground(
                    this,
                    if (active) ClaudeTheme.primaryCtaFill(dark) else ClaudeTheme.softPillColor(dark),
                    ClaudeTheme.rippleTintColor(dark),
                    if (active) Color.TRANSPARENT else ClaudeTheme.buttonBorderColor(dark),
                    radiusDp = 999,
                )
                b.setTextColor(if (active) ClaudeTheme.primaryCtaInk(dark) else ClaudeTheme.inkPrimary(dark))
            }
        }
        options.forEachIndexed { idx, (mins, lbl) ->
            val btn = ClaudeTheme.makeStoneButton(this, dark, lbl).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setPadding(dp(6), dp(8), dp(6), dp(8))
                setOnClickListener {
                    selectedMin = mins
                    dial.setDurationMinutes(mins, animate = true)
                    stylePills()
                }
            }
            btns.add(mins to btn)
            chipRow.addView(
                btn,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < options.lastIndex) marginEnd = dp(6)
                },
            )
        }
        stylePills()
        box.addView(chipRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

        val prefillGoal = campaign.tomorrowFirstStep.ifBlank { campaign.task3dTitle }.take(36)
        val goalEt = ClaudeTheme.makeEditText(this, dark, "这局唯一要啃下的动作（如：做资料分析P14前5题）").apply {
            setText(prefillGoal)
            minLines = 2
        }
        snoozeReasonSource = { goalEt.text.toString() }
        box.addView(goalEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        box.addView(feedbackTv)

        box.addView(
            ClaudeTheme.makeTerracottaButton(this, "立刻开局专注").apply {
                setOnClickListener {
                    val goal = goalEt.text.toString().trim().ifBlank { prefillGoal.ifBlank { "专注推进" } }
                    if (previewMode) {
                        Toast.makeText(this@FeaturePushActivity, "预览模式：将启动 ${selectedMin}m「$goal」", Toast.LENGTH_SHORT).show()
                        authorizedExit = true
                        finish()
                        return@setOnClickListener
                    }
                    YumaoPrefs.markMorningKickoffDoneToday(this@FeaturePushActivity)
                    markFulfilled(DispatchOutcome.LOCKED_IN, note = "从启动台转入 ${selectedMin}m 锁机：$goal")
                    RefreezeAlarmReceiver.scheduleNextProactivePopup(this@FeaturePushActivity)
                    authorizedExit = true
                    startActivity(
                        Intent(this@FeaturePushActivity, FocusLockActivity::class.java).apply {
                            putExtra(FocusLockActivity.EXTRA_START_DURATION_MIN, selectedMin)
                            putExtra(FocusLockActivity.EXTRA_GOAL_LABEL, goal)
                            putExtra(FocusLockActivity.EXTRA_VERDICT_SCRIPT, "已开启${selectedMin}分钟专注锁机，死守目标：$goal。")
                        },
                    )
                    finish()
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
        )

        val secondary = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        secondary.addView(
            ClaudeTheme.makeStoneButton(this, dark, "换去 Gemini 聊聊").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setOnClickListener {
                    if (previewMode) {
                        Toast.makeText(this@FeaturePushActivity, "预览模式：将复制账本打开 Gemini", Toast.LENGTH_SHORT).show()
                        authorizedExit = true
                        finish()
                        return@setOnClickListener
                    }
                    markFulfilled()
                    val (_, msg) = GeminiLiveProbe.launchGeminiApp(this@FeaturePushActivity, copyBriefFirst = true)
                    Toast.makeText(this@FeaturePushActivity, msg, Toast.LENGTH_LONG).show()
                    authorizedExit = true
                    finish()
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.1f).apply { marginEnd = dp(6) },
        )
        secondary.addView(makeSnoozeButton(dark), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.9f))
        box.addView(secondary)
    }

    // 2. GEMINI_VOICE_STAGE: Organic voice wave + real probe status + 3 topic cards
    private fun buildGeminiVoiceStage(
        box: LinearLayout,
        dark: Boolean,
        dp: (Int) -> Int,
        campaign: CampaignRow,
        todaySum: DailyUsageSummary?,
    ) {
        val snap = GeminiLiveProbe.collectSnapshotSync(this)
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = ClaudeTheme.softCardDrawable(this@FeaturePushActivity, dark, 16)
            setPadding(dp(14), dp(14), dp(14), dp(14))
        }
        hero.addView(VoiceWaveView(this, dark))
        val statusText = "${snap.health.label} · 今日已聊 ${snap.usage.todayMin}m"
        hero.addView(
            ClaudeTheme.makeMutedText(this, dark, statusText, 12f).apply {
                typeface = ClaudeTheme.monoBoldTypeface()
                setTextColor(if (snap.health.isHealthy) ClaudeTheme.signalAccent() else ClaudeTheme.warnAmber())
                setPadding(0, dp(6), 0, 0)
            },
        )
        box.addView(hero, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })

        if (debriefMode) {
            val debriefCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = ClaudeTheme.softCardDrawable(this@FeaturePushActivity, dark, 14)
                setPadding(dp(12), dp(12), dp(12), dp(12))
            }
            debriefCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "刚聊完 Gemini · 10 秒落账防忘"))
            val debriefEt = ClaudeTheme.makeEditText(this, dark, "语音输入一句刚聊出的结论（或点下方直接粘贴剪贴板【语锚指令/推面】）").apply {
                minLines = 2
            }
            snoozeReasonSource = { debriefEt.text.toString() }
            debriefCard.addView(debriefEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
            val dRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            dRow.addView(
                ClaudeTheme.makeTerracottaButton(this, "记入结论并同步").apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    setOnClickListener {
                        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val clip = if (cm != null && cm.hasPrimaryClip()) cm.primaryClip?.getItemAt(0)?.coerceToText(this@FeaturePushActivity)?.toString().orEmpty().trim() else ""
                        val raw = debriefEt.text.toString().trim().ifBlank { clip }
                        if (raw.length < 4) {
                            showInlineError("请语音说一句结论（≥4字）或先在 Gemini 复制回复再点此按钮。", debriefEt)
                            return@setOnClickListener
                        }
                        if (!previewMode) {
                            val parsed = GeminiBridgeParser.parseSharedText(raw)
                            if (parsed.directive != null) YumaoApiAgent.executeDirective(this@FeaturePushActivity, parsed.directive)
                            if (parsed.queuedPushes.isNotEmpty()) YumaoPrefs.enqueueAiPushes(this@FeaturePushActivity, parsed.queuedPushes)
                            YumaoDb.get(this@FeaturePushActivity).saveMemory("unlock_gemini", "Gemini Live 10秒落账", raw.take(300))
                            TailscaleBridgeClient.autoSyncIfEnabled(this@FeaturePushActivity)
                            markFulfilled()
                        }
                        Toast.makeText(this@FeaturePushActivity, "已把 Gemini 结论落入语锚账本！", Toast.LENGTH_SHORT).show()
                        authorizedExit = true
                        finish()
                    }
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f).apply { marginEnd = dp(6) },
            )
            dRow.addView(
                ClaudeTheme.makeStoneButton(this, dark, "仅随手查资料").apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    setOnClickListener {
                        if (!previewMode) markFulfilled()
                        authorizedExit = true
                        finish()
                    }
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f),
            )
            debriefCard.addView(dRow)
            box.addView(debriefCard, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })
        }

        box.addView(ClaudeTheme.makeClaudeSerifTitle(this, "带今日实测数据，开口说 3 分钟", 21f).apply { setPadding(0, 0, 0, dp(4)) })
        box.addView(
            ClaudeTheme.makeMutedText(
                this,
                dark,
                "别独自憋在脑子里空转，挑下面任一主题一键带入 Gemini Live（聊完复制【语锚指令】自动记账）：",
                12.5f,
            ).apply { setPadding(0, 0, 0, dp(10)) },
        )

        val topics = listOf(
            Triple("01", "口述刚才卡壳的题/概念", "请用苏格拉底追问帮我拆透这个知识点，不要直接给长篇总结，一次只问我一个关键问题。"),
            Triple("02", "让 Gemini 盘查今日 72h 防爆雷", "请对照我的未结现实事务（${campaign.nearestDeadline.ifBlank { "无登记死线" }}）和今日用时，帮我核查有没有遗漏节点。"),
            Triple("03", "5 分钟语音梳理求职/申论思路", "我先口述一下接下来 20 分钟要改的简历/申论结构，请你帮我压缩成一个能在桌前立刻动手的物理清单。"),
        )
        topics.forEachIndexed { idx, (num, title, promptNote) ->
            if (idx > 0) box.addView(ClaudeTheme.makeHairlineDivider(this, dark))
            box.addView(
                ClaudeTheme.makeIndexedRowItem(this, dark, num, title, "一键复制题本 + 今日用时跳转 Gemini", "出发") {
                    if (previewMode) {
                        Toast.makeText(this@FeaturePushActivity, "预览模式：将带入主题「$title」跳转 Gemini", Toast.LENGTH_SHORT).show()
                        authorizedExit = true
                        finish()
                        return@makeIndexedRowItem
                    }
                    val usageLine = todaySum?.toBriefLine() ?: "暂无当日用时"
                    val directive = AgentProtocol.buildGeminiCardDirective(title, promptNote, usageLine)
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("语锚 Gemini 主题", directive))
                    markFulfilled()
                    val (_, msg) = GeminiLiveProbe.launchGeminiApp(this@FeaturePushActivity, copyBriefFirst = false)
                    Toast.makeText(this@FeaturePushActivity, "已复制主题开场白 · $msg", Toast.LENGTH_LONG).show()
                    authorizedExit = true
                    finish()
                },
            )
        }
        box.addView(View(this).apply { minimumHeight = dp(10) })
        box.addView(feedbackTv)
        box.addView(
            ClaudeTheme.makeTerracottaButton(this, "带今日完整账本进 Gemini Live").apply {
                setOnClickListener {
                    if (previewMode) {
                        Toast.makeText(this@FeaturePushActivity, "预览模式：将复制完整工单启动 Gemini", Toast.LENGTH_SHORT).show()
                        authorizedExit = true
                        finish()
                        return@setOnClickListener
                    }
                    markFulfilled()
                    val (_, msg) = GeminiLiveProbe.launchGeminiApp(this@FeaturePushActivity, copyBriefFirst = true)
                    Toast.makeText(this@FeaturePushActivity, msg, Toast.LENGTH_LONG).show()
                    authorizedExit = true
                    finish()
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
        )

        val secondary = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        secondary.addView(
            ClaudeTheme.makeStoneButton(this, dark, "链路体检面板").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setOnClickListener {
                    authorizedExit = true
                    startActivity(Intent(this@FeaturePushActivity, ToolHubActivity::class.java).apply {
                        putExtra(ToolHubActivity.EXTRA_PAGE, ToolHubActivity.PAGE_GEMINI_LIVE)
                    })
                    finish()
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) },
        )
        secondary.addView(makeSnoozeButton(dark), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        box.addView(secondary)
    }

    // 3. BREAK_BANK_VAULT: Rolling bank balance hero + inline Single-App withdrawal counter
    private fun buildBreakBankVault(
        box: LinearLayout,
        dark: Boolean,
        dp: (Int) -> Int,
        db: YumaoDb,
        rules: Map<String, io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GovernanceRuleEntry>,
    ) {
        val bal = YumaoPrefs.breakBankBalanceMin(this)
        val maxRule = GovernanceRules.resolveInt(rules, GovernanceRules.KEY_MAX_BREAK_MIN, 20).coerceIn(5, 45)
        if (depositBonusMin > 0) {
            box.addView(
                ClaudeTheme.makePillBadge(this, dark, "刚刚完工入账 +${depositBonusMin}m 放风存款", ClaudeTheme.okGreen()).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                        .apply { bottomMargin = dp(8) }
                },
            )
        }
        box.addView(ClaudeTheme.makeClaudeEyebrow(this, "BREAK BANK VAULT · 放风金库柜台").apply { setPadding(0, 0, 0, dp(4)) })

        val vaultHero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = ClaudeTheme.softCardDrawable(this@FeaturePushActivity, dark, 16)
            setPadding(dp(14), dp(14), dp(14), dp(14))
        }
        val numTv = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f)
            typeface = ClaudeTheme.monoBoldTypeface()
            setTextColor(ClaudeTheme.signalAccent())
        }
        MotionKit.animateNumberCounter(numTv, bal, suffix = " min", durationMs = 360L)
        vaultHero.addView(numTv)
        vaultHero.addView(ClaudeTheme.makeMutedText(this, dark, "当前可用放风存款（上限 ${BreakBankPolicy.MAX_BANK_CAP_MIN}m · 满 ${BreakBankPolicy.MIN_WITHDRAW_MIN}m 起兑）", 12f).apply {
            setPadding(0, dp(2), 0, dp(10))
        })
        // Linear cap progress track
        val track = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = GradientDrawable().apply {
                cornerRadius = dp(99).toFloat()
                setColor(ClaudeTheme.hairlineColor(dark))
            }
        }
        val ratio = (bal.toFloat() / BreakBankPolicy.MAX_BANK_CAP_MIN.toFloat()).coerceIn(0.03f, 1f)
        val fillView = View(this).apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(99).toFloat()
                setColor(ClaudeTheme.signalAccent())
            }
        }
        track.addView(fillView, LinearLayout.LayoutParams(0, dp(6), ratio))
        if (ratio < 1f) {
            track.addView(View(this), LinearLayout.LayoutParams(0, dp(6), (1f - ratio).coerceAtLeast(0.01f)))
        }
        vaultHero.addView(track, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(6)))
        box.addView(vaultHero, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })

        val blacklist = YumaoPrefs.blacklistPackages(this)
        if (bal >= BreakBankPolicy.MIN_WITHDRAW_MIN && blacklist.isNotEmpty()) {
            val pm = packageManager
            val appPairs = blacklist.map { pkg ->
                val lbl = runCatching {
                    val ai = if (Build.VERSION.SDK_INT >= 33) pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
                    else @Suppress("DEPRECATION") pm.getApplicationInfo(pkg, 0)
                    pm.getApplicationLabel(ai).toString()
                }.getOrNull().orEmpty().ifBlank { pkg.substringAfterLast('.') }
                pkg to lbl
            }
            var selectedIdx = 0
            val appBtn = ClaudeTheme.makeStoneButton(this, dark, "唯一允许 App：${appPairs[0].second}  ›").apply {
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                setOnClickListener {
                    ClaudeTheme.makeBottomSheetDialog(this@FeaturePushActivity, "选择唯一允许的 App") { col, dialog ->
                        appPairs.forEachIndexed { idx, pair ->
                            col.addView(
                                ClaudeTheme.makeIndexedRowItem(
                                    this@FeaturePushActivity,
                                    dark,
                                    "%02d".format(idx + 1),
                                    pair.second,
                                    pair.first,
                                    if (idx == selectedIdx) "●" else "›",
                                ) {
                                    selectedIdx = idx
                                    text = "唯一允许 App：${pair.second}  ›"
                                    dialog.dismiss()
                                },
                            )
                        }
                    }.show()
                }
            }
            box.addView(appBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

            val purposeEt = ClaudeTheme.makeEditText(this, dark, "声明具体目的（例：看1集历史纪录片 / 打1局排位，禁写随便刷）").apply {
                minLines = 2
            }
            snoozeReasonSource = { purposeEt.text.toString() }
            box.addView(purposeEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

            val durOptions = listOf(5, 10, 15, 20).filter { it <= minOf(bal, maxRule) }.ifEmpty { listOf(5) }
            var selectedDur = durOptions.last().coerceAtMost(15)
            val durRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val durBtns = ArrayList<Pair<Int, Button>>()
            fun styleDur() {
                durBtns.forEach { (mins, b) ->
                    val act = mins == selectedDur
                    b.background = ClaudeTheme.buttonBackground(
                        this,
                        if (act) ClaudeTheme.primaryCtaFill(dark) else ClaudeTheme.softPillColor(dark),
                        ClaudeTheme.rippleTintColor(dark),
                        if (act) Color.TRANSPARENT else ClaudeTheme.buttonBorderColor(dark),
                        radiusDp = 999,
                    )
                    b.setTextColor(if (act) ClaudeTheme.primaryCtaInk(dark) else ClaudeTheme.inkPrimary(dark))
                }
            }
            durOptions.forEachIndexed { idx, mins ->
                val b = ClaudeTheme.makeStoneButton(this, dark, "${mins}m").apply {
                    setPadding(dp(8), dp(7), dp(8), dp(7))
                    setOnClickListener { selectedDur = mins; styleDur() }
                }
                durBtns.add(mins to b)
                durRow.addView(b, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < durOptions.lastIndex) marginEnd = dp(6)
                })
            }
            styleDur()
            box.addView(durRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
            box.addView(feedbackTv)

            box.addView(
                ClaudeTheme.makeTerracottaButton(this, "核验并开启单 App 放风").apply {
                    setOnClickListener {
                        val (pkg, lbl) = appPairs[selectedIdx]
                        val purpose = purposeEt.text.toString().trim()
                        val check = BreakBankPolicy.evaluateWithdrawal(bal, selectedDur, maxRule, pkg, purpose)
                        if (!check.allowed) {
                            showInlineError(check.reason, purposeEt)
                            return@setOnClickListener
                        }
                        if (previewMode) {
                            Toast.makeText(this@FeaturePushActivity, "预览模式：核验通过，将放风 $lbl ${check.grantedMin}m", Toast.LENGTH_SHORT).show()
                            authorizedExit = true
                            finish()
                            return@setOnClickListener
                        }
                        YumaoPrefs.setBreakBankBalanceMin(this@FeaturePushActivity, check.remainingBankMin)
                        EntertainmentFreezeController.tempUnfreezeSingleAppForMinutes(
                            context = this@FeaturePushActivity,
                            targetPkg = pkg,
                            targetLabel = lbl,
                            minutes = check.grantedMin,
                            purpose = purpose,
                        )
                        db.saveMemory("unlock_gemini", "柜台放风 ${check.grantedMin}m -> $lbl", "目的：$purpose（余 ${check.remainingBankMin}m）")
                        markFulfilled()
                        Toast.makeText(this@FeaturePushActivity, "已放风 $lbl ${check.grantedMin}m，禁止切其他娱乐 App", Toast.LENGTH_LONG).show()
                        authorizedExit = true
                        finish()
                    }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
            )
        } else {
            box.addView(
                ClaudeTheme.makeClaudeBody(
                    this,
                    "攒放风攻略：完成 1 个 15–20m 微块 (+5m) · 完成 1 局 45m 专注 (+15m) · 思考弹窗过关 (+3m)。",
                    14f,
                ).apply { setPadding(0, 0, 0, dp(10)) },
            )
            box.addView(feedbackTv)
        }

        val secondary = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        secondary.addView(
            ClaudeTheme.makeStoneButton(this, dark, "不放风 · 再开 20m 专注").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setOnClickListener {
                    if (!previewMode) {
                        val goal = db.activeCampaign().task3dTitle.ifBlank { "继续专注微块" }.take(24)
                        MicroBlockService.startOrResume(this@FeaturePushActivity, 20, goal)
                        markFulfilled()
                        RefreezeAlarmReceiver.scheduleNextProactivePopup(this@FeaturePushActivity)
                    }
                    Toast.makeText(this@FeaturePushActivity, "已开启 20m 专注，继续攒存款！", Toast.LENGTH_SHORT).show()
                    authorizedExit = true
                    finish()
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.15f).apply { marginEnd = dp(6) },
        )
        secondary.addView(makeSnoozeButton(dark), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.85f))
        box.addView(secondary)
    }

    // 4. USAGE_RHYTHM_STUDIO: 24h Canvas bar chart + KPI strip + direct focus/reflection action
    private fun buildUsageRhythmStudio(
        box: LinearLayout,
        dark: Boolean,
        dp: (Int) -> Int,
        todaySum: DailyUsageSummary?,
        targetMin: Int,
    ) {
        box.addView(ClaudeTheme.makeClaudeEyebrow(this, "24H RHYTHM STUDIO · 今日节律全景").apply { setPadding(0, 0, 0, dp(4)) })
        box.addView(ClaudeTheme.makeClaudeSerifTitle(this, "今日用时实测分布（08h–22h）", 20.5f).apply { setPadding(0, 0, 0, dp(10)) })

        val chartWrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = ClaudeTheme.softCardDrawable(this@FeaturePushActivity, dark, 16)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        val chart = HourlyRhythmChartView(this, dark)
        val studyH = todaySum?.hourlyStudyMin ?: List(24) { if (it in listOf(9, 10, 15)) 25 else 0 }
        val greyH = todaySum?.hourlyGreyMin ?: List(24) { if (it in listOf(12, 16)) 12 else 0 }
        chart.setData(studyH, greyH, animate = true)
        chartWrap.addView(chart, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(116)))
        chartWrap.addView(
            ClaudeTheme.makeMutedText(
                this,
                dark,
                if (todaySum != null) "深绿柱 = 正事+AI投入  ｜  琥珀柱 = 微信/浏览器灰区" else "预览示例波形（开启使用情况访问后显示真实小时柱图）",
                11.5f,
            ).apply { setPadding(dp(4), dp(6), 0, 0) },
        )
        box.addView(chartWrap, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

        val core = todaySum?.coreInvestedMin ?: 0
        val grey = todaySum?.effectiveGreyZoneMin ?: 0
        val unlocks = todaySum?.unlockCount ?: 0
        val longest = todaySum?.longestStudyBlockMin ?: 0

        fun kpiTile(label: String, value: String, color: Int): LinearLayout =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = ClaudeTheme.softCardDrawable(this@FeaturePushActivity, dark, 12)
                setPadding(dp(10), dp(8), dp(10), dp(8))
                addView(ClaudeTheme.makeMutedText(this@FeaturePushActivity, dark, label, 11f))
                addView(TextView(this@FeaturePushActivity).apply {
                    text = value
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    typeface = ClaudeTheme.monoBoldTypeface()
                    setTextColor(color)
                    setPadding(0, dp(2), 0, 0)
                })
            }

        val kpiRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        kpiRow.addView(kpiTile("正事+AI", "${core}/${targetMin}m", ClaudeTheme.signalAccent()), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
        kpiRow.addView(kpiTile("灰区漏电", "${grey}m", if (grey >= 25) ClaudeTheme.warnAmber() else ClaudeTheme.inkPrimary(dark)), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
        kpiRow.addView(kpiTile("解锁/最长块", "${unlocks}次/${longest}m", ClaudeTheme.inkPrimary(dark)), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        box.addView(kpiRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

        val noteEt = ClaudeTheme.makeEditText(this, dark, "可选：写 1 句真实节奏自查（≥14字，含原因+下一步动作，通过记 +3m 存款）").apply {
            minLines = 2
        }
        snoozeReasonSource = { noteEt.text.toString() }
        box.addView(noteEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        box.addView(feedbackTv)

        box.addView(
            ClaudeTheme.makeTerracottaButton(this, "立刻开 20m 拉回专注节奏").apply {
                setOnClickListener {
                    val goal = noteEt.text.toString().trim().take(24)
                        .ifBlank { YumaoDb.get(this@FeaturePushActivity).activeCampaign().task3dTitle.take(24).ifBlank { "拉回专注节奏" } }
                    if (!previewMode) {
                        MicroBlockService.startOrResume(this@FeaturePushActivity, 20, goal)
                        markFulfilled()
                        RefreezeAlarmReceiver.scheduleNextProactivePopup(this@FeaturePushActivity)
                    }
                    Toast.makeText(this@FeaturePushActivity, "已开启 20m 专注：$goal", Toast.LENGTH_SHORT).show()
                    authorizedExit = true
                    finish()
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
        )

        val secondary = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        secondary.addView(
            ClaudeTheme.makeStoneButton(this, dark, "交自查过关 (+3m)").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setOnClickListener {
                    val ans = noteEt.text.toString().trim()
                    val check = AntiFluffValidator.validate(ans, minChars = 14)
                    if (!check.passed) {
                        rhythmAttemptRound += 1
                        val (allowPass, msg) = AntiFluffValidator.friendlyAntiDeadlockGuidance(
                            baseReason = check.reason,
                            attemptRound = rhythmAttemptRound,
                            fallbackTemplate = "因为刚才走神刷视频，已做完第X页前3题，下一步先开10m专注",
                        )
                        if (!allowPass) {
                            showInlineError(msg, noteEt)
                            return@setOnClickListener
                        }
                        Toast.makeText(this@FeaturePushActivity, msg, Toast.LENGTH_LONG).show()
                    }
                    if (!previewMode) {
                        val bal = YumaoPrefs.addBreakBankMinutes(this@FeaturePushActivity, BreakBankPolicy.REWARD_POPUP_THINK_MIN)
                        YumaoDb.get(this@FeaturePushActivity).saveMemory("review", "节律全景自查 (+3m)", "$ans (余${bal}m)")
                        markFulfilled()
                        RefreezeAlarmReceiver.scheduleNextProactivePopup(this@FeaturePushActivity)
                    }
                    Toast.makeText(this@FeaturePushActivity, "✓ 节奏自查已入账 +3m", Toast.LENGTH_SHORT).show()
                    authorizedExit = true
                    finish()
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.1f).apply { marginEnd = dp(6) },
        )
        secondary.addView(makeSnoozeButton(dark), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.9f))
        box.addView(secondary)
    }

    // 5. EVENING_SETTLEMENT: Tomorrow energy mode + first 15m anchor + optional real task capture
    private fun buildEveningSettlement(
        box: LinearLayout,
        dark: Boolean,
        dp: (Int) -> Int,
        db: YumaoDb,
        campaign: CampaignRow,
        todaySum: DailyUsageSummary?,
    ) {
        val openRealCount = db.listOpenRealTasks(20).size
        box.addView(ClaudeTheme.makeClaudeEyebrow(this, "DAILY CLOSING · 晚间封账与明日锚定").apply { setPadding(0, 0, 0, dp(4)) })
        box.addView(ClaudeTheme.makeClaudeSerifTitle(this, "花 30 秒锁好明早第 1 步", 21f).apply { setPadding(0, 0, 0, dp(6)) })

        val summaryLine = if (todaySum != null) {
            "今日实测：${todaySum.toBriefLine()} ｜ 积压现实事 $openRealCount 项"
        } else {
            "今日战线：${campaign.name}（${campaign.doneUnits}/${campaign.targetUnits}${campaign.unitLabel}）｜ 积压现实事 $openRealCount 项"
        }
        box.addView(
            ClaudeTheme.makeClaudeBody(this, summaryLine, 14f).apply {
                background = ClaudeTheme.softCardDrawable(this@FeaturePushActivity, dark, 12)
                setPadding(dp(12), dp(9), dp(12), dp(9))
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) },
        )

        box.addView(ClaudeTheme.makeClaudeEyebrow(this, "明天预期精力档位").apply { setPadding(0, 0, 0, dp(5)) })
        var pickedMode = campaign.energyMode
        val modeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val modeBtns = ArrayList<Pair<EnergyMode, Button>>()
        fun styleModes() {
            modeBtns.forEach { (m, b) ->
                val act = m == pickedMode
                b.background = ClaudeTheme.buttonBackground(
                    this,
                    if (act) ClaudeTheme.primaryCtaFill(dark) else ClaudeTheme.softPillColor(dark),
                    ClaudeTheme.rippleTintColor(dark),
                    if (act) Color.TRANSPARENT else ClaudeTheme.buttonBorderColor(dark),
                    radiusDp = 999,
                )
                b.setTextColor(if (act) ClaudeTheme.primaryCtaInk(dark) else ClaudeTheme.inkPrimary(dark))
            }
        }
        EnergyMode.entries.forEachIndexed { idx, m ->
            val b = ClaudeTheme.makeStoneButton(this, dark, m.label).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(dp(6), dp(7), dp(6), dp(7))
                setOnClickListener { pickedMode = m; styleModes() }
            }
            modeBtns.add(m to b)
            modeRow.addView(b, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx < EnergyMode.entries.lastIndex) marginEnd = dp(6)
            })
        }
        styleModes()
        box.addView(modeRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

        val stepEt = ClaudeTheme.makeEditText(this, dark, "明早坐下第 1 个 15m 物理起手动作（例：翻开P18资料分析做前5题）").apply {
            setText(campaign.tomorrowFirstStep)
            minLines = 2
        }
        snoozeReasonSource = { stepEt.text.toString() }
        box.addView(stepEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

        val realEt = ClaudeTheme.makeEditText(this, dark, "可选：明天顺手要办的 1 件现实杂事（如：明早9点缴电费/带爸复诊）")
        box.addView(realEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        box.addView(feedbackTv)

        box.addView(
            ClaudeTheme.makeTerracottaButton(this, "封账过夜 · 锁明早起手 (+5m 存款)").apply {
                setOnClickListener {
                    val step = stepEt.text.toString().trim()
                    if (step.length < 6) {
                        showInlineError("请至少写 6 字具体的明早物理起手动作（如“翻开粉笔P18做前5题”）。", stepEt)
                        return@setOnClickListener
                    }
                    val realLine = realEt.text.toString().trim()
                    if (previewMode) {
                        Toast.makeText(this@FeaturePushActivity, "预览模式：将封账并切明日档位「${pickedMode.label}」", Toast.LENGTH_SHORT).show()
                        authorizedExit = true
                        finish()
                        return@setOnClickListener
                    }
                    db.upsertCampaign(
                        campaign.copy(
                            energyMode = pickedMode,
                            tomorrowFirstStep = step.take(200),
                            lastReviewDay = YumaoDb.todayKey(),
                        ),
                        makeActive = true,
                    )
                    if (realLine.isNotEmpty()) {
                        db.addRealWorldTask(realLine)
                    }
                    val newBal = YumaoPrefs.addBreakBankMinutes(this@FeaturePushActivity, 5)
                    db.saveMemory("review", "晚间封账 (${pickedMode.label})", "明早起手：$step" + if (realLine.isNotEmpty()) "｜现实：$realLine" else "")
                    db.appendChatMessage(
                        role = "assistant",
                        content = "🌙 晚间封账完成（明日档位：${pickedMode.label}）：明早第 1 步已锁定「$step」（+5m 存款，余 ${newBal}m）",
                        toolBadges = listOf("🌙 晚间封账", "🏦 +5m存款"),
                        moodTag = "晚间封账",
                    )
                    YumaoPrefs.markEveningSettlementDoneToday(this@FeaturePushActivity)
                    markFulfilled()
                    TailscaleBridgeClient.autoSyncIfEnabled(this@FeaturePushActivity)
                    RefreezeAlarmReceiver.scheduleNextProactivePopup(this@FeaturePushActivity)
                    Toast.makeText(this@FeaturePushActivity, "封账成功 (+5m 存款)，晚安！", Toast.LENGTH_LONG).show()
                    authorizedExit = true
                    finish()
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
        )

        val secondary = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        secondary.addView(makeSnoozeButton(dark), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        box.addView(secondary)
    }

    companion object {
        const val EXTRA_STAGE = "feature_stage"
        const val EXTRA_TRIGGER_REASON = "trigger_reason"
        const val EXTRA_PREVIEW_MODE = "preview_mode"
        const val EXTRA_DEPOSIT_BONUS_MIN = "deposit_bonus_min"
        const val EXTRA_DEBRIEF_MODE = "debrief_mode"
    }
}
