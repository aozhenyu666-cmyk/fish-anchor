package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchOutcome
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GovernanceRules
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.OfflineSeedBank
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.EntertainmentFreezeController
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoVoiceSpeaker

/**
 * Pure-local high-friction Quiz Gate (RULE_07):
 * - Pre-checks Shizuku online BEFORE solving so user never solves 10 questions only to fail unfreezing.
 * - Requires N consecutive/accumulated correct answers (default 10; wrong answers do NOT increment).
 * - Enforces per-question cooldown (default 3s) to block blind tapping.
 */
class QuizGateActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private lateinit var rootCol: LinearLayout

    private var targetCorrect = 10
    private var cooldownSec = 3
    private var defaultBreakMin = 15
    private var reviewOnlyMode = false
    private var openedWallMs = 0L
    private var solvedCount = 0
    private var currentCooldown = 0
    private val seenIds = HashSet<String>()
    private var currentQ: OfflineSeedBank.SeedQuestion? = null
    private val optionButtons = ArrayList<Button>()
    private var cooldownLabel: TextView? = null
    private var feedbackLabel: TextView? = null
    private var nextQuestionBtn: Button? = null

    private val cooldownTicker = object : Runnable {
        override fun run() {
            if (currentCooldown > 0) {
                currentCooldown--
                updateCooldownUi()
                if (currentCooldown > 0) {
                    main.postDelayed(this, 1000L)
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dark = ClaudeTheme.isDark(this)
        ClaudeTheme.applyEdgeBars(window, dark)

        val db = YumaoDb.get(this)
        val rules = db.rulesMap()
        openedWallMs = System.currentTimeMillis()
        reviewOnlyMode = intent?.getBooleanExtra(EXTRA_REVIEW_ONLY, false) == true
        val reqTarget = intent?.getIntExtra(EXTRA_TARGET_COUNT, 0) ?: 0
        targetCorrect = if (reqTarget > 0) {
            reqTarget.coerceIn(1, 20)
        } else if (reviewOnlyMode) {
            3
        } else {
            GovernanceRules.resolveInt(rules, GovernanceRules.KEY_QUIZ_TARGET_COUNT, 10)
        }
        cooldownSec = GovernanceRules.resolveInt(rules, GovernanceRules.KEY_QUIZ_COOLDOWN_SEC, 3)
        defaultBreakMin = GovernanceRules.resolveInt(rules, GovernanceRules.KEY_DEFAULT_BREAK_MIN, 15)

        val scroll = ScrollView(this).apply {
            setBackgroundColor(ClaudeTheme.bgColor(dark))
            isFillViewport = true
        }
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        rootCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(22), dp(18), dp(28))
        }
        scroll.addView(rootCol)
        setContentView(scroll)
        renderCurrentState()
    }

    override fun onResume() {
        super.onResume()
        if (currentQ == null) renderCurrentState()
    }

    override fun onDestroy() {
        main.removeCallbacks(cooldownTicker)
        super.onDestroy()
    }

    private fun renderCurrentState() {
        rootCol.removeAllViews()
        optionButtons.clear()
        main.removeCallbacks(cooldownTicker)
        val dark = ClaudeTheme.isDark(this)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(14))
        }
        topBar.addView(
            ClaudeTheme.makeStoneButton(this, dark, "← 返回").apply {
                setOnClickListener { finish() }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(10)
            },
        )
        topBar.addView(
            ClaudeTheme.makeDisplayTitle(
                this,
                dark,
                if (reviewOnlyMode) "艾宾浩斯 · 到期错题复习" else "本地题库硬门禁",
                20f,
            ),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        rootCol.addView(topBar)

        // Pre-flight Shizuku alive guard ONLY for entertainment unfreeze gate (not review-only mode)
        if (!reviewOnlyMode) {
            val (ready, statusCode) = EntertainmentFreezeController.isShizukuReady()
            if (!ready) {
                val guardCard = ClaudeTheme.makeCard(this, dark)
                guardCard.addView(ClaudeTheme.makePillBadge(this, dark, "前置防呆 · Shizuku 未在线", ClaudeTheme.warnAmber()))
                guardCard.addView(
                    ClaudeTheme.makeDisplayTitle(this, dark, "请先激活 Shizuku 再刷题解锁", 19f)
                        .apply { setPadding(0, dp(10), 0, dp(8)) },
                )
                guardCard.addView(
                    ClaudeTheme.makeBodyText(
                        this,
                        dark,
                        "检测到当前状态为 `$statusCode`（常见于手机重启后）。为避免你答对 $targetCorrect 题后却解冻失败，请先打开 Shizuku 激活并授权，再回来作答。",
                        14f,
                    ).apply { setPadding(0, 0, 0, dp(14)) },
                )
                guardCard.addView(
                    ClaudeTheme.makeTerracottaButton(this, "打开 Shizuku 去激活").apply {
                        setOnClickListener {
                            if (!EntertainmentFreezeController.openShizukuApp(this@QuizGateActivity)) {
                                Toast.makeText(this@QuizGateActivity, "未检测到 Shizuku App", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(8)
                    },
                )
                guardCard.addView(
                    ClaudeTheme.makeStoneButton(this, dark, "我已激活，重新检测").apply {
                        setOnClickListener { renderCurrentState() }
                    },
                )
                rootCol.addView(guardCard)
                return
            }
        }

        val q = YumaoDb.get(this).pickNextQuizQuestion(seenIds)
        currentQ = q
        seenIds.add(q.id)

        val infoCard = ClaudeTheme.makeCard(this, dark)
        val badgeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(10))
        }
        badgeRow.addView(
            ClaudeTheme.makePillBadge(this, dark, "进度 $solvedCount / $targetCorrect 题", ClaudeTheme.terracotta())
                .apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                        .apply { marginEnd = dp(8) }
                },
        )
        badgeRow.addView(ClaudeTheme.makePillBadge(this, dark, q.topic, ClaudeTheme.okGreen()))
        infoCard.addView(badgeRow)

        infoCard.addView(
            ClaudeTheme.makeMutedText(
                this,
                dark,
                if (reviewOnlyMode) {
                    "答对 $targetCorrect 题到期复习或 DeepTutor 错题，完成巩固并奖励 +5m 放风存款（不解冻娱乐）。"
                } else {
                    "答对 $targetCorrect 题后解冻娱乐黑名单 $defaultBreakMin 分钟，闹钟到点自动复冻（答错不计数）。"
                },
                12.5f,
            ).apply { setPadding(0, 0, 0, dp(10)) },
        )

        val cdTv = ClaudeTheme.makePillBadge(this, dark, "防盲点冷却 ${cooldownSec}s…", ClaudeTheme.warnAmber())
        cooldownLabel = cdTv
        infoCard.addView(cdTv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(12)
        })

        infoCard.addView(
            ClaudeTheme.makeBodyText(this, dark, q.stem, 15.5f).apply {
                setPadding(0, 0, 0, dp(14))
            },
        )

        val letters = listOf("A", "B", "C", "D", "E", "F")
        q.options.forEachIndexed { idx, optText ->
            val letter = letters.getOrElse(idx) { "${idx + 1}" }
            val btn = ClaudeTheme.makeStoneButton(this, dark, "$letter. $optText").apply {
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setOnClickListener { handleAnswer(letter, q) }
            }
            optionButtons.add(btn)
            infoCard.addView(
                btn,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(8)
                },
            )
        }

        val fbTv = ClaudeTheme.makeBodyText(this, dark, "", 13.5f).apply {
            setPadding(0, dp(8), 0, dp(8))
        }
        feedbackLabel = fbTv
        infoCard.addView(fbTv)

        val nextBtn = ClaudeTheme.makeTerracottaButton(this, "下一题").apply {
            visibility = android.view.View.GONE
            setOnClickListener { renderCurrentState() }
        }
        nextQuestionBtn = nextBtn
        infoCard.addView(nextBtn)

        rootCol.addView(infoCard)

        currentCooldown = cooldownSec
        updateCooldownUi()
        if (currentCooldown > 0) {
            main.postDelayed(cooldownTicker, 1000L)
        }
    }

    private fun updateCooldownUi() {
        val ready = currentCooldown <= 0
        cooldownLabel?.text = if (ready) "✓ 冷静期已过，请认真作答" else "⏳ 防盲点冷静阅读：${currentCooldown}s"
        for (btn in optionButtons) {
            btn.isEnabled = ready
            btn.alpha = if (ready) 1f else 0.45f
        }
    }

    private fun handleAnswer(selectedLetter: String, q: OfflineSeedBank.SeedQuestion) {
        if (currentCooldown > 0) return
        for (btn in optionButtons) {
            btn.isEnabled = false
        }
        val correct = selectedLetter.equals(q.answer.trim().take(1), ignoreCase = true)
        val db = YumaoDb.get(this)
        db.recordQuizAttempt(q.id, correct)

        if (correct) {
            solvedCount++
            feedbackLabel?.setTextColor(ClaudeTheme.okGreen())
            feedbackLabel?.text = "✓ 回答正确！（$solvedCount/$targetCorrect）\n解析：${q.analysis}"
            if (solvedCount >= targetCorrect) {
                val elapsedSec = ((System.currentTimeMillis() - openedWallMs) / 1000L).toInt().coerceAtLeast(1)
                if (reviewOnlyMode) {
                    val newBal = YumaoPrefs.addBreakBankMinutes(this, 5)
                    db.logDispatchEvent(
                        channel = "ebbinghaus_review",
                        target = "到期错题复刷 ${targetCorrect} 题",
                        outcome = DispatchOutcome.COMPLETED,
                        durationSec = elapsedSec,
                        bankDeltaMin = 5,
                        verdictText = "艾宾浩斯/DeepTutor 复习通关（+5m存款）",
                    )
                    db.saveMemory(
                        kind = "review",
                        title = "到期错题巩固 +5m (${q.topic})",
                        content = "完成 $targetCorrect 题复刷，放风存款余额增至 ${newBal}m。",
                    )
                    YumaoVoiceSpeaker.speak(this, "到期错题复习过关！放风金库入账5分钟。")
                    Toast.makeText(this, "复习过关！入账 +5m 放风存款（余 ${newBal}m）", Toast.LENGTH_LONG).show()
                    finish()
                    return
                }
                EntertainmentFreezeController.tempUnfreezeForMinutes(this, defaultBreakMin, "quiz_gate_$targetCorrect") { ok, msg ->
                    db.logDispatchEvent(
                        channel = "quiz_gate",
                        target = "硬门禁刷题 ${targetCorrect} 题",
                        outcome = DispatchOutcome.COMPLETED,
                        durationSec = elapsedSec,
                        verdictText = msg,
                    )
                    db.saveMemory(
                        kind = "unlock_quiz",
                        title = "本地题库答对 ${targetCorrect} 题放风 ${defaultBreakMin}m",
                        content = msg,
                    )
                    main.post {
                        Toast.makeText(
                            this@QuizGateActivity,
                            if (ok) "通关！已临时放风 $defaultBreakMin 分钟，闹钟到点自动复冻" else msg,
                            Toast.LENGTH_LONG,
                        ).show()
                        finish()
                    }
                }
                return
            }
        } else {
            feedbackLabel?.setTextColor(Color.parseColor("#B83227"))
            feedbackLabel?.text = "✗ 答错了（进度仍为 $solvedCount/$targetCorrect），正确答案：${q.answer}\n解析：${q.analysis}"
        }
        nextQuestionBtn?.visibility = android.view.View.VISIBLE
    }

    companion object {
        const val EXTRA_REVIEW_ONLY = "review_only"
        const val EXTRA_TARGET_COUNT = "target_count"
    }
}
