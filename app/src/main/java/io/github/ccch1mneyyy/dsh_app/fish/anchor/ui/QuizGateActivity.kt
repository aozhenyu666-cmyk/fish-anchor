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
import io.github.ccch1mneyyy.dsh_app.fish.anchor.R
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
    private var passTargetPkg = ""
    private var passTargetLabel = ""
    private var passTargetMinutes = 0
    private var openedWallMs = 0L
    private var solvedCount = 0
    private var currentCooldown = 0
    private var quizFontSp = 15.5f
    private val seenIds = HashSet<String>()
    private var currentQ: OfflineSeedBank.SeedQuestion? = null
    private val optionButtons = ArrayList<android.view.View>()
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
        passTargetPkg = intent?.getStringExtra(EXTRA_PASS_TARGET_PKG).orEmpty().trim()
        passTargetLabel = intent?.getStringExtra(EXTRA_PASS_TARGET_LABEL).orEmpty().trim()
        passTargetMinutes = (intent?.getIntExtra(EXTRA_PASS_MINUTES, 0) ?: 0).coerceIn(0, 45)

        val scroll = ScrollView(this).apply {
            background = ClaudeTheme.canvasGradientDrawable()
            isFillViewport = true
            clipChildren = false
            clipToPadding = false
        }
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        rootCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(dp(18), dp(22), dp(18), dp(28))
        }
        scroll.addView(rootCol)
        setContentView(scroll)
        renderCurrentState()
    }

    override fun onStart() {
        super.onStart()
        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService.verificationOrQuizShowing = true
        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService.ownUiResumed = true
    }

    override fun onResume() {
        super.onResume()
        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService.verificationOrQuizShowing = true
        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService.ownUiResumed = true
        if (currentQ == null) renderCurrentState()
    }

    override fun onPause() {
        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService.ownUiResumed = false
        super.onPause()
    }

    override fun onStop() {
        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService.verificationOrQuizShowing = false
        super.onStop()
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
            ClaudeTheme.makeStoneButton(this, false, "返回").apply {
                setOnClickListener { finish() }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(10)
            },
        )
        topBar.addView(
            ClaudeTheme.makeDisplayTitle(
                this,
                false,
                if (reviewOnlyMode) "艾宾浩斯 · 到期错题复习" else "本地题库硬门禁",
                19.5f,
            ),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        val fontBtn = ClaudeTheme.makeGhostChip(this, false, "字号 A+/A-") {
            quizFontSp = when {
                quizFontSp < 17f -> 17.5f
                quizFontSp < 19f -> 19.5f
                else -> 15.5f
            }
            renderCurrentState()
        }
        topBar.addView(fontBtn)
        rootCol.addView(topBar)

        val (shizukuReady, _) = EntertainmentFreezeController.isShizukuReady()

        val q = YumaoDb.get(this).pickNextQuizQuestion(seenIds)
        currentQ = q
        seenIds.add(q.id)

        val infoCard = ClaudeTheme.makePorcelainCard(this)
        val badgeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(10))
        }
        badgeRow.addView(
            ClaudeTheme.makePillBadge(this, false, "进度 $solvedCount / $targetCorrect 题", ClaudeTheme.sapphire())
                .apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                        .apply { marginEnd = dp(8) }
                },
        )
        badgeRow.addView(ClaudeTheme.makePillBadge(this, false, q.topic, ClaudeTheme.signalAccent()))
        infoCard.addView(badgeRow)

                infoCard.addView(
            ClaudeTheme.makeMutedText(
                this,
                false,
                when {
                    reviewOnlyMode -> "答对 $targetCorrect 题到期错题，巩固记忆并奖励 +5m 放风存款（不解冻娱乐）。"
                    passTargetPkg.isNotBlank() && passTargetMinutes > 0 ->
                        "答对 $targetCorrect 题后立即放行单应用「${passTargetLabel.ifBlank { passTargetPkg }}」$passTargetMinutes 分钟，到点强制收回。"
                    shizukuReady -> "答对 $targetCorrect 题后解冻娱乐黑名单 $defaultBreakMin 分钟，闹钟到点自动复冻。"
                    else -> "无障碍伴航模式：答对 $targetCorrect 题直接奖励 +$defaultBreakMin m 放风存款并清零连续撞锁。"
                },
                12.5f,
            ).apply { setPadding(0, 0, 0, dp(10)) },
        )

        val cdTv = ClaudeTheme.makePillBadge(this, false, "防盲点冷却 ${cooldownSec}s…", ClaudeTheme.warnAmber())
        cooldownLabel = cdTv
        infoCard.addView(cdTv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(12)
        })

        // Dedicated nested scrollable container for long civil-service stems (no clipping!)
        val stemBox = android.graphics.drawable.GradientDrawable().apply {
            setColor(Color.parseColor("#F5F7FB"))
            cornerRadius = dp(14).toFloat()
            setStroke(dp(1).coerceAtLeast(1), Color.parseColor("#E1E7F0"))
        }
        val stemScroll = ScrollView(this).apply {
            background = stemBox
            isNestedScrollingEnabled = true
            setPadding(dp(14), dp(12), dp(14), dp(12))
            addView(
                TextView(this@QuizGateActivity).apply {
                    text = q.stem
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, quizFontSp)
                    setTextColor(ClaudeTheme.inkPrimary(dark))
                    setLineSpacing(dp(4).toFloat(), 1.15f)
                },
            )
        }
        infoCard.addView(
            stemScroll,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(220)).apply {
                bottomMargin = dp(14)
            },
        )

        val letters = listOf("A", "B", "C", "D", "E", "F")
        q.options.forEachIndexed { idx, optText ->
            val letter = letters.getOrElse(idx) { "${idx + 1}" }
            val rowCard = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.TOP
                isClickable = true
                isFocusable = true
                background = ClaudeTheme.buttonBackground(
                    this@QuizGateActivity,
                    ClaudeTheme.softPillColor(dark),
                    ClaudeTheme.rippleTintColor(dark),
                    ClaudeTheme.buttonBorderColor(dark),
                )
                setPadding(dp(13), dp(12), dp(13), dp(12))
                setOnClickListener { handleAnswer(letter, q) }
            }
            val letterBadge = TextView(this).apply {
                text = letter
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = ClaudeTheme.thickTitleTypeface()
                setTextColor(ClaudeTheme.inkPrimary(dark))
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(Color.parseColor("#E3E9F3"))
                    cornerRadius = dp(99).toFloat()
                }
            }
            val optBody = TextView(this).apply {
                text = optText
                isSingleLine = false
                maxLines = 16
                ellipsize = null
                setTextSize(TypedValue.COMPLEX_UNIT_SP, (quizFontSp - 1f).coerceAtLeast(14f))
                setTextColor(ClaudeTheme.inkPrimary(dark))
                setLineSpacing(dp(3).toFloat(), 1.12f)
            }
            rowCard.addView(
                letterBadge,
                LinearLayout.LayoutParams(dp(24), dp(24)).apply {
                    marginEnd = dp(10)
                    topMargin = dp(2)
                },
            )
            rowCard.addView(
                optBody,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
            )
            optionButtons.add(rowCard)
            infoCard.addView(
                rowCard,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(9)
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
        cooldownLabel?.text = if (ready) "冷静期已过，请认真作答" else "防盲点冷静阅读：${currentCooldown}s"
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
            feedbackLabel?.text = "回答正确！（$solvedCount/$targetCorrect）\n解析：${q.analysis}"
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
                if (passTargetPkg == "com.yumao.companion_pause" && passTargetMinutes > 0) {
                    YumaoPrefs.setManualYieldUntilWallMs(
                        this,
                        System.currentTimeMillis() + passTargetMinutes * 60_000L,
                    )
                    YumaoPrefs.resetConsecutiveLockHits(this)
                    db.logDispatchEvent(
                        channel = "quiz_gate",
                        target = "刷${targetCorrect}题换${passTargetMinutes}m免抓回",
                        outcome = DispatchOutcome.COMPLETED,
                        durationSec = elapsedSec,
                        verdictText = "已开启 ${passTargetMinutes}m 互斥免抓回",
                    )
                    Toast.makeText(this, "通关！已暂缓 Gemini 抓回 $passTargetMinutes 分钟", Toast.LENGTH_LONG).show()
                    finish()
                    return
                }
                if (passTargetPkg.isNotBlank() && passTargetMinutes > 0) {
                    val nowPass = System.currentTimeMillis()
                    val calPass = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = nowPass }
                    val curfewStagePass = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine.resolveStage(
                        calPass.get(java.util.Calendar.HOUR_OF_DAY),
                        calPass.get(java.util.Calendar.MINUTE),
                        YumaoPrefs.nightCurfewPolicy(this),
                    )
                    val verdict = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine.evaluateTier2PassRequest(
                        curfewStage = curfewStagePass,
                        isBlacklist = passTargetPkg in YumaoPrefs.blacklistPackages(this),
                        isUtility = passTargetPkg in YumaoPrefs.lifeUtilityPackages(this),
                        requestKind = "quiz_pass",
                        freePassesUsedToday = YumaoPrefs.todayTier2PassCount(this, YumaoDb.todayKey(nowPass)),
                        windDownPassesUsedToday = YumaoPrefs.todayWindDownErrandCount(this, YumaoDb.todayKey(nowPass)),
                        sameAppLastPassEndMs = YumaoPrefs.lastTier2AppPassEndMs(this, passTargetPkg),
                        nowMs = nowPass,
                    )
                    if (!verdict.allowed) {
                        Toast.makeText(this, verdict.reason, Toast.LENGTH_LONG).show()
                        finish()
                        return
                    }
                    val grantedMin = passTargetMinutes.coerceAtMost(verdict.grantMinutes.coerceAtLeast(1))
                    val label = passTargetLabel.ifBlank { passTargetPkg.substringAfterLast('.') }
                    YumaoPrefs.incrementTodayTier2PassCount(this, YumaoDb.todayKey(nowPass))
                    YumaoPrefs.setWave2ExtensionsUsedForPass(this, 0)
                    YumaoPrefs.resetConsecutiveLockHits(this)
                    YumaoPrefs.setSilentFlipUntilWallMs(this, 0L)
                    EntertainmentFreezeController.grantTimedPassForApp(
                        this,
                        passTargetPkg,
                        label,
                        grantedMin,
                        "quiz_single_pass",
                        "刷满${targetCorrect}题换取",
                    ) { ok, msg ->
                        db.logDispatchEvent(
                            channel = "quiz_gate",
                            target = "刷${targetCorrect}题单放行 $label ${grantedMin}m",
                            outcome = DispatchOutcome.COMPLETED,
                            durationSec = elapsedSec,
                            verdictText = msg,
                        )
                        main.post {
                            Toast.makeText(
                                this@QuizGateActivity,
                                if (ok) "通关！已放行「$label」${grantedMin}分钟（余${verdict.remainingFreeToday}次）" else msg,
                                Toast.LENGTH_LONG,
                            ).show()
                            val launch = packageManager.getLaunchIntentForPackage(passTargetPkg)?.apply {
                                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            if (launch != null) runCatching { startActivity(launch) }
                            finish()
                        }
                    }
                    return
                }
                val (shizukuOnline, _) = EntertainmentFreezeController.isShizukuReady()
                if (shizukuOnline) {
                    EntertainmentFreezeController.tempUnfreezeForMinutes(this, defaultBreakMin, "quiz_gate_$targetCorrect") { ok, msg ->
                        YumaoPrefs.resetConsecutiveLockHits(this@QuizGateActivity)
                        YumaoPrefs.setSilentFlipUntilWallMs(this@QuizGateActivity, 0L)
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
                } else {
                    val newBal = YumaoPrefs.addBreakBankMinutes(this, defaultBreakMin)
                    YumaoPrefs.resetConsecutiveLockHits(this)
                    YumaoPrefs.setSilentFlipUntilWallMs(this, 0L)
                    db.logDispatchEvent(
                        channel = "quiz_gate",
                        target = "无障碍伴航刷题 ${targetCorrect} 题",
                        outcome = DispatchOutcome.COMPLETED,
                        durationSec = elapsedSec,
                        bankDeltaMin = defaultBreakMin,
                        verdictText = "无障碍伴航通关奖 +${defaultBreakMin}m",
                    )
                    db.saveMemory(
                        kind = "unlock_quiz",
                        title = "本地题库答对 ${targetCorrect} 题奖 +${defaultBreakMin}m",
                        content = "放风存款增至 ${newBal}m，已重置撞锁记录。",
                    )
                    Toast.makeText(this, "通关！放风存款入账 +${defaultBreakMin}m（余 ${newBal}m）", Toast.LENGTH_LONG).show()
                    finish()
                }
                return
            }
        } else {
            feedbackLabel?.setTextColor(ClaudeTheme.vermilion())
            feedbackLabel?.text = "答错了（进度仍为 $solvedCount/$targetCorrect），正确答案：${q.answer}\n解析：${q.analysis}"
            if (passTargetPkg.isNotBlank()) {
                nextQuestionBtn?.text = "换一道新题继续挑战"
            }
        }
        nextQuestionBtn?.visibility = android.view.View.VISIBLE
    }

    companion object {
        const val EXTRA_REVIEW_ONLY = "review_only"
        const val EXTRA_TARGET_COUNT = "target_count"
        const val EXTRA_PASS_TARGET_PKG = "pass_target_pkg"
        const val EXTRA_PASS_TARGET_LABEL = "pass_target_label"
        const val EXTRA_PASS_MINUTES = "pass_minutes"
    }
}
