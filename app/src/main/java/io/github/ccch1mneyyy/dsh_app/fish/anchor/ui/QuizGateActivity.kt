package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ChallengeCodeStatus
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ChallengeTaintEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchOutcome
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FsrsCognitiveAsset
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GovernanceRules
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LedgerCategory
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LedgerEntryType
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MemoryAssetKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.OfflineSeedBank
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.QuizSprintDraft
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.QuizSprintVerificationEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedFsrsMemoryEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.WindowOverlayGuard
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ArbiterRuntimeCache
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.EntertainmentFreezeController
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.LifeLedgerExporter
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.MicroBlockService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoVoiceSpeaker
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.Executors

/**
 * Pure-local high-friction Quiz Gate + V25.0 Continuous Pre-Completion Verify Sprint:
 * - Zero-lag pure local offline question pool (supports unlimited continuous brushing!).
 * - When launched in `EXTRA_VERIFY_SPRINT` mode: reaching `targetCorrect` (default 6) unlocks
 *   1-tap verified slice settlement, OR lets user keep brushing extra questions (+1m per 3 extra, daytime capped).
 */
class QuizGateActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private val bgExec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "YumaoQuizGateBg").apply { isDaemon = true }
    }
    private lateinit var rootCol: LinearLayout

    private var targetCorrect = 10
    private var cooldownSec = 3
    private var defaultBreakMin = 15
    private var reviewOnlyMode = false
    private var verifySprintMode = false
    private var sprintAnchor = ""
    private var sprintSettled = false
    private var activeTopicFilter = ""
    private var mistakesOnlyFilter = false
    private var retryOnlyFilter = false
    private var passTargetPkg = ""
    private var passTargetLabel = ""
    private var passTargetMinutes = 0
    private var openedWallMs = 0L
    private var solvedCount = 0
    private var wrongCount = 0
    private var currentCooldown = 0
    private var quizFontSp = 15.5f
    private val seenIds = HashSet<String>()
    private val retryIds = LinkedHashSet<String>()
    private var currentQ: OfflineSeedBank.SeedQuestion? = null
    private var preserveCurrentQuestionOnce = false
    private var restoredDraftNotice = ""
    private val optionButtons = ArrayList<View>()
    private var cooldownLabel: TextView? = null
    private var feedbackLabel: TextView? = null
    private var skipQuestionBtn: View? = null
    private var nextQuestionBtn: Button? = null
    private var settleNowBtn: View? = null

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
        ClaudeTheme.applyLightStatusBar(this, "#F5F6F8", true)

        val db = YumaoDb.get(this)
        val rules = db.rulesMap()
        openedWallMs = System.currentTimeMillis()
        reviewOnlyMode = intent?.getBooleanExtra(EXTRA_REVIEW_ONLY, false) == true
        verifySprintMode = intent?.getBooleanExtra(EXTRA_VERIFY_SPRINT, false) == true
        sprintAnchor = intent?.getStringExtra(EXTRA_SPRINT_ANCHOR).orEmpty().trim()
        val reqTarget = intent?.getIntExtra(EXTRA_TARGET_COUNT, 0) ?: 0
        targetCorrect = when {
            reqTarget > 0 -> reqTarget.coerceIn(1, 30)
            verifySprintMode -> QuizSprintVerificationEngine.DEFAULT_VERIFY_TARGET
            reviewOnlyMode -> 3
            else -> GovernanceRules.resolveInt(rules, GovernanceRules.KEY_QUIZ_TARGET_COUNT, 10)
        }
        cooldownSec = if (verifySprintMode) {
            QuizSprintVerificationEngine.MIN_READ_COOLDOWN_SEC
        } else {
            GovernanceRules.resolveInt(rules, GovernanceRules.KEY_QUIZ_COOLDOWN_SEC, 3)
        }
        defaultBreakMin = GovernanceRules.resolveInt(rules, GovernanceRules.KEY_DEFAULT_BREAK_MIN, 15)
        passTargetPkg = intent?.getStringExtra(EXTRA_PASS_TARGET_PKG).orEmpty().trim()
        passTargetLabel = intent?.getStringExtra(EXTRA_PASS_TARGET_LABEL).orEmpty().trim()
        passTargetMinutes = (intent?.getIntExtra(EXTRA_PASS_MINUTES, 0) ?: 0).coerceIn(0, 45)

        if (verifySprintMode) {
            val nowMs = System.currentTimeMillis()
            val draft = QuizSprintVerificationEngine.decodeDraft(YumaoPrefs.quizSprintDraftJson(this))
            if (QuizSprintVerificationEngine.isDraftValid(draft, nowMs) && draft != null) {
                solvedCount = draft.solvedCount
                wrongCount = draft.wrongCount
                if (draft.openedWallMs > 0L) openedWallMs = draft.openedWallMs
                seenIds.addAll(draft.seenIds)
                retryIds.addAll(draft.retryIds)
                activeTopicFilter = draft.topicFilter
                mistakesOnlyFilter = draft.mistakesOnly
                if (draft.currentQuestionId.isNotBlank()) {
                    currentQ = runCatching { db.findQuizQuestionById(draft.currentQuestionId) }.getOrNull()
                    if (currentQ != null) preserveCurrentQuestionOnce = true
                }
                restoredDraftNotice = "已自动续接进度：已对 $solvedCount/$targetCorrect 题（待重练 ${retryIds.size} 题）"
            }
        }

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#F4F1EA"))
            isFillViewport = true
            clipChildren = false
            clipToPadding = false
        }
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        rootCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(dp(16), dp(20), dp(16), dp(28))
        }
        scroll.addView(rootCol)
        setContentView(scroll)
        renderCurrentState()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (verifySprintMode && !sprintSettled && solvedCount > 0) {
            persistSprintDraft()
            Toast.makeText(this, "已保留当前连刷进度（$solvedCount/$targetCorrect）", Toast.LENGTH_SHORT).show()
            return
        }
        if (intent != null) setIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        AnchorA11yService.verificationOrQuizShowing = true
        AnchorA11yService.ownUiResumed = true
    }

    override fun onResume() {
        super.onResume()
        AnchorA11yService.verificationOrQuizShowing = true
        AnchorA11yService.ownUiResumed = true
        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TelemetryBlackbox.markScreenEnter(
            this,
            "quiz_gate",
            if (verifySprintMode) "sprint_${targetCorrect}" else "gate_${targetCorrect}",
        )
        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ServiceRevivalCoordinator.reviveAllBackgroundMonitors(this, "quiz_gate")
        if (currentQ == null) renderCurrentState()
    }

    override fun onPause() {
        AnchorA11yService.ownUiResumed = false
        persistSprintDraft()
        val outcome = if (sprintSettled || solvedCount >= targetCorrect) "completed" else "abandoned"
        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TelemetryBlackbox.recordScreenExit(
            this,
            "quiz_gate",
            outcome,
            "ok=$solvedCount/$targetCorrect wrong=$wrongCount",
        )
        super.onPause()
    }

    override fun onStop() {
        AnchorA11yService.verificationOrQuizShowing = false
        persistSprintDraft()
        super.onStop()
    }

    private fun persistSprintDraft() {
        if (!verifySprintMode || sprintSettled) return
        val draft = QuizSprintDraft(
            solvedCount = solvedCount,
            wrongCount = wrongCount,
            targetCorrect = targetCorrect,
            openedWallMs = openedWallMs,
            updatedWallMs = System.currentTimeMillis(),
            seenIds = seenIds.toList(),
            retryIds = retryIds.toList(),
            currentQuestionId = currentQ?.id.orEmpty(),
            topicFilter = activeTopicFilter,
            mistakesOnly = mistakesOnlyFilter,
        )
        YumaoPrefs.setQuizSprintDraftJson(this, QuizSprintVerificationEngine.encodeDraft(draft))
    }

    private fun clearSprintDraft() {
        YumaoPrefs.setQuizSprintDraftJson(this, "")
    }

    private fun resetSprintProgress() {
        solvedCount = 0
        wrongCount = 0
        seenIds.clear()
        retryIds.clear()
        retryOnlyFilter = false
        restoredDraftNotice = ""
        openedWallMs = System.currentTimeMillis()
        currentQ = null
        preserveCurrentQuestionOnce = false
        clearSprintDraft()
        Toast.makeText(this, "已清零重开本轮刷题", Toast.LENGTH_SHORT).show()
        renderCurrentState()
    }

    override fun onDestroy() {
        main.removeCallbacks(cooldownTicker)
        AnchorA11yService.verificationOrQuizShowing = false
        bgExec.shutdownNow()
        super.onDestroy()
    }

    private fun currentCurfewStage(): io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewStage {
        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = now }
        return NightCurfewAndBudgetEngine.resolveStage(
            cal.get(Calendar.HOUR_OF_DAY),
            cal.get(Calendar.MINUTE),
            YumaoPrefs.nightCurfewPolicy(this),
            dayOfWeek = cal.get(Calendar.DAY_OF_WEEK),
        )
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
            setPadding(0, 0, 0, dp(12))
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
                when {
                    verifySprintMode -> "连刷快通验收"
                    reviewOnlyMode -> "艾宾浩斯 · 到期错题"
                    else -> "本地题库硬门禁"
                },
                18.5f,
            ),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        val fontBtn = ClaudeTheme.makeGhostChip(this, false, "字号 A+/A-") {
            quizFontSp = when {
                quizFontSp < 17f -> 17.5f
                quizFontSp < 19f -> 19.5f
                else -> 15.5f
            }
            preserveCurrentQuestionOnce = true
            renderCurrentState()
        }
        topBar.addView(fontBtn)
        rootCol.addView(topBar)

        if (verifySprintMode) {
            val filterScroll = android.widget.HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
            }
            val filterRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, 0, 0, dp(10))
            }
            val chipSpecs = listOf(
                Triple("全部随机", "", false),
                Triple("资料分析", "资料分析", false),
                Triple("判断推理", "判断推理", false),
                Triple("言语理解", "言语理解", false),
                Triple("数量常识", "数量常识", false),
                Triple("专刷错题", "", true),
            )
            chipSpecs.forEach { (label, topicVal, mistFlag) ->
                val isSelected = !retryOnlyFilter && if (mistFlag) mistakesOnlyFilter else (!mistakesOnlyFilter && activeTopicFilter == topicVal)
                val chip = TextView(this).apply {
                    text = label
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    typeface = ClaudeTheme.thickTitleTypeface()
                    setTextColor(if (isSelected) Color.WHITE else Color.parseColor("#1C1917"))
                    setPadding(dp(11), dp(6), dp(11), dp(6))
                    background = GradientDrawable().apply {
                        cornerRadius = dp(999).toFloat()
                        setColor(if (isSelected) Color.parseColor("#254EDB") else Color.parseColor("#EFECE4"))
                        if (!isSelected) setStroke(dp(1), Color.parseColor("#DDD6C8"))
                    }
                    setOnClickListener {
                        retryOnlyFilter = false
                        activeTopicFilter = topicVal
                        mistakesOnlyFilter = mistFlag
                        preserveCurrentQuestionOnce = false
                        persistSprintDraft()
                        renderCurrentState()
                    }
                }
                filterRow.addView(
                    chip,
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        marginEnd = dp(6)
                    },
                )
            }
            val retryChip = TextView(this).apply {
                text = "待重练 (${retryIds.size})"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = ClaudeTheme.thickTitleTypeface()
                setTextColor(if (retryOnlyFilter) Color.WHITE else Color.parseColor("#B91C1C"))
                setPadding(dp(11), dp(6), dp(11), dp(6))
                background = GradientDrawable().apply {
                    cornerRadius = dp(999).toFloat()
                    setColor(if (retryOnlyFilter) Color.parseColor("#C96442") else Color.parseColor("#FFF3F2"))
                    if (!retryOnlyFilter) setStroke(dp(1), Color.parseColor("#FECACA"))
                }
                setOnClickListener {
                    if (retryIds.isEmpty()) {
                        Toast.makeText(this@QuizGateActivity, "暂无待重练题目（点跳过或答错的题会自动加入这里）", Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                    retryOnlyFilter = !retryOnlyFilter
                    preserveCurrentQuestionOnce = false
                    renderCurrentState()
                }
            }
            filterRow.addView(
                retryChip,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = dp(6)
                },
            )
            if (solvedCount > 0 || wrongCount > 0 || retryIds.isNotEmpty()) {
                val resetChip = TextView(this).apply {
                    text = "清零重开"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    typeface = ClaudeTheme.thickTitleTypeface()
                    setTextColor(Color.parseColor("#57534E"))
                    setPadding(dp(11), dp(6), dp(11), dp(6))
                    background = GradientDrawable().apply {
                        cornerRadius = dp(999).toFloat()
                        setColor(Color.parseColor("#EFECE4"))
                        setStroke(dp(1), Color.parseColor("#DDD6C8"))
                    }
                    setOnClickListener { resetSprintProgress() }
                }
                filterRow.addView(resetChip)
            }
            filterScroll.addView(filterRow)
            rootCol.addView(filterScroll)
        }

        val (shizukuReady, _) = EntertainmentFreezeController.isShizukuReady()

        val db = YumaoDb.get(this)
        val preserved = if (preserveCurrentQuestionOnce) currentQ else null
        preserveCurrentQuestionOnce = false
        val q = when {
            preserved != null -> preserved
            verifySprintMode && retryOnlyFilter && retryIds.isNotEmpty() -> {
                retryIds.firstNotNullOfOrNull { runCatching { db.findQuizQuestionById(it) }.getOrNull() }
                    ?: db.pickNextQuizQuestion(excludeIds = seenIds, topicFilter = activeTopicFilter, mistakesOnly = mistakesOnlyFilter)
            }
            else -> db.pickNextQuizQuestion(
                excludeIds = seenIds,
                topicFilter = if (verifySprintMode) activeTopicFilter else "",
                mistakesOnly = if (verifySprintMode) mistakesOnlyFilter else false,
            )
        }
        currentQ = q
        seenIds.add(q.id)
        persistSprintDraft()

        val infoCard = ClaudeTheme.makePorcelainCard(this).apply {
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FCFBF8"))
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1), Color.parseColor("#E2DCD0"))
            }
        }
        val badgeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(10))
        }
        val progressText = if (verifySprintMode) {
            "连刷 $solvedCount/$targetCorrect 题 · 错$wrongCount"
        } else {
            "进度 $solvedCount / $targetCorrect 题"
        }
        badgeRow.addView(
            ClaudeTheme.makePillBadge(this, false, progressText, Color.parseColor("#254EDB")).apply {
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { marginEnd = dp(8) }
            },
        )
        badgeRow.addView(ClaudeTheme.makePillBadge(this, false, q.topic, Color.parseColor("#166534")))
        infoCard.addView(badgeRow)

        val sprintProg = if (verifySprintMode) {
            val elapsed = ((System.currentTimeMillis() - openedWallMs) / 1000L).toInt().coerceAtLeast(0)
            QuizSprintVerificationEngine.evaluateProgress(
                solvedCount = solvedCount,
                wrongCount = wrongCount,
                targetCount = targetCorrect,
                elapsedSec = elapsed,
                curfewStage = currentCurfewStage(),
            )
        } else null

        infoCard.addView(
            ClaudeTheme.makeMutedText(
                this,
                false,
                when {
                    sprintProg != null -> {
                        val prefix = if (restoredDraftNotice.isNotBlank()) "$restoredDraftNotice\n" else ""
                        "$prefix${sprintProg.statusLine}"
                    }
                    reviewOnlyMode -> "答对 $targetCorrect 题到期错题，巩固记忆并奖励 +5m 放风存款（不解冻娱乐）。"
                    passTargetPkg.isNotBlank() && passTargetMinutes > 0 ->
                        "答对 $targetCorrect 题后立即放行单应用「${passTargetLabel.ifBlank { passTargetPkg }}」$passTargetMinutes 分钟，到点强制收回。"
                    shizukuReady -> "答对 $targetCorrect 题后解冻娱乐黑名单 $defaultBreakMin 分钟，闹钟到点自动复冻。"
                    else -> "无障碍伴航模式：答对 $targetCorrect 题直接奖励 +${defaultBreakMin}m 放风存款并清零连续撞锁。"
                },
                12.5f,
            ).apply { setPadding(0, 0, 0, dp(10)) },
        )

        if (sprintProg != null && sprintProg.canSettleNow) {
            val topSettle = ClaudeTheme.makeTerracottaButton(
                this,
                if (sprintProg.nightCurfewNoReward) {
                    "✅ 立即核销本轮（已对 ${sprintProg.solvedCount} 题 · 夜间仅记槽）"
                } else {
                    "✅ 立即核销本轮切片（已对 ${sprintProg.solvedCount} 题 · +${sprintProg.projectedBankMin}m）"
                },
            ).apply {
                setOnClickListener { settleVerifySprintNow() }
            }
            settleNowBtn = topSettle
            infoCard.addView(
                topSettle,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(10)
                },
            )
        } else {
            settleNowBtn = null
        }

        val cdTv = ClaudeTheme.makePillBadge(this, false, "防盲点冷却 ${cooldownSec}s…", ClaudeTheme.warnAmber())
        cooldownLabel = cdTv
        infoCard.addView(cdTv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(10)
        })

        // Dedicated nested scrollable container for long stems (Warm Linen subtle box)
        val stemBox = GradientDrawable().apply {
            setColor(Color.parseColor("#EFECE4"))
            cornerRadius = dp(14).toFloat()
            setStroke(dp(1).coerceAtLeast(1), Color.parseColor("#DFD9CC"))
        }
        val stemScroll = ScrollView(this).apply {
            background = stemBox
            isNestedScrollingEnabled = true
            setPadding(dp(14), dp(12), dp(14), dp(12))
            addView(
                TextView(this@QuizGateActivity).apply {
                    text = q.stem
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, quizFontSp)
                    setTextColor(Color.parseColor("#1C1917"))
                    setLineSpacing(dp(4).toFloat(), 1.15f)
                },
            )
        }
        infoCard.addView(
            stemScroll,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(200)).apply {
                bottomMargin = dp(12)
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
                    Color.parseColor("#F4F1EA"),
                    ClaudeTheme.rippleTintColor(dark),
                    Color.parseColor("#DDD6C8"),
                )
                setPadding(dp(13), dp(11), dp(13), dp(11))
                setOnClickListener { handleAnswer(letter, q) }
            }
            val letterBadge = TextView(this).apply {
                text = letter
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = ClaudeTheme.thickTitleTypeface()
                setTextColor(Color.parseColor("#1C1917"))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#E5DFD3"))
                    cornerRadius = dp(99).toFloat()
                }
            }
            val optBody = TextView(this).apply {
                text = optText
                isSingleLine = false
                maxLines = 16
                ellipsize = null
                setTextSize(TypedValue.COMPLEX_UNIT_SP, (quizFontSp - 1f).coerceAtLeast(14f))
                setTextColor(Color.parseColor("#1C1917"))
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
                    bottomMargin = dp(8)
                },
            )
        }

        val fbTv = ClaudeTheme.makeBodyText(this, dark, "", 13.5f).apply {
            setPadding(0, dp(8), 0, dp(8))
        }
        feedbackLabel = fbTv
        infoCard.addView(fbTv)

        if (verifySprintMode) {
            val skipBtn = ClaudeTheme.makeStoneButton(this, dark, "暂跳过此题 · 加入待重练").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setOnClickListener {
                    retryIds.add(q.id)
                    restoredDraftNotice = ""
                    preserveCurrentQuestionOnce = false
                    persistSprintDraft()
                    Toast.makeText(this@QuizGateActivity, "已放入「待重练 (${retryIds.size})」，进度不丢", Toast.LENGTH_SHORT).show()
                    renderCurrentState()
                }
            }
            skipQuestionBtn = skipBtn
            infoCard.addView(
                skipBtn,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(8)
                },
            )
        } else {
            skipQuestionBtn = null
        }

        val nextBtn = ClaudeTheme.makeTerracottaButton(this, "下一题 →").apply {
            visibility = View.GONE
            setOnClickListener {
                restoredDraftNotice = ""
                preserveCurrentQuestionOnce = false
                renderCurrentState()
            }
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
        cooldownLabel?.text = if (ready) "可立即作答（无需等AI）" else "防盲点冷静阅读：${currentCooldown}s"
        for (btn in optionButtons) {
            btn.isEnabled = ready
            btn.alpha = if (ready) 1f else 0.48f
        }
    }

    private fun settleVerifySprintNow() {
        if (sprintSettled) return
        val now = System.currentTimeMillis()
        val elapsedSec = ((now - openedWallMs) / 1000L).toInt().coerceAtLeast(1)
        val stage = currentCurfewStage()
        val verdict = QuizSprintVerificationEngine.evaluateSettle(
            solvedCount = solvedCount,
            wrongCount = wrongCount,
            targetCount = targetCorrect,
            elapsedSec = elapsedSec,
            curfewStage = stage,
        )
        if (!verdict.allowed) {
            Toast.makeText(this, verdict.summaryLine, Toast.LENGTH_SHORT).show()
            return
        }
        val accuracyBlock = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.StudySettlement
            .sprintSettleBlockReason(solvedCount, wrongCount)
        if (accuracyBlock != null) {
            Toast.makeText(this, accuracyBlock, Toast.LENGTH_LONG).show()
            return
        }
        sprintSettled = true
        clearSprintDraft()
        settleNowBtn?.isEnabled = false
        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TelemetryBlackbox.recordTrace(
            this,
            "quiz_gate",
            "sprint_settled",
            "ok=$solvedCount wrong=$wrongCount",
            elapsedSec,
        )
        val anchorLabel = sprintAnchor.ifBlank { YumaoPrefs.pinnedFocusAnchor12(this) }.ifBlank { "连刷快通切片" }

        var challengeTainted = false
        var challengeNote = ""
        val chState = YumaoPrefs.activeChallengeState(this)
        if (chState != null) {
            if (chState.status == ChallengeCodeStatus.TAINTED) {
                challengeTainted = true
                YumaoPrefs.setActiveChallengeState(this, null)
                challengeNote = "｜⚠️ 挑战码 ${chState.code} 已污染（0 存款）"
            } else {
                val burned = YumaoPrefs.burnedChallengeCodes(this)
                val chRes = ChallengeTaintEngine.validateAndBurnCode(chState, chState.code, burned, now)
                if (chRes.valid && chRes.bonusEligible) {
                    YumaoPrefs.markChallengeCodeBurned(this, chState.code)
                    YumaoPrefs.setActiveChallengeState(this, null)
                    challengeNote = "｜挑战码 ${chState.code} 核销"
                } else {
                    challengeTainted = true
                    YumaoPrefs.setActiveChallengeState(this, null)
                    challengeNote = "｜⚠️ ${chRes.reason}"
                }
            }
        }

        val requestedAward = if (challengeTainted) 0 else verdict.bankAwardMin
        val (newBal, awardMin) = YumaoPrefs.creditStudy(this, requestedAward, now)
        if (awardMin > 0) YumaoPrefs.addTodayEarnedTokenMin(this, YumaoDb.todayKey(now), awardMin)

        YumaoPrefs.setPendingVerifyRequired(this, false)
        YumaoPrefs.setPendingVerifyRewardMin(this, 0)
        YumaoPrefs.setConsecutiveVerifyFailCount(this, 0)
        YumaoPrefs.setAiUnverifiedStreakSec(this, 0)
        YumaoPrefs.setLastProductiveProgressWallMs(this, now)
        YumaoPrefs.setMandatoryTakeoverPending(this, false)
        YumaoPrefs.setL0RecoveryUntilWallMs(this, now + 3 * 60_000L)
        YumaoPrefs.setActiveSliceProofSpec(this, "")
        YumaoPrefs.resetConsecutiveLockHits(this)
        YumaoPrefs.setSilentFlipUntilWallMs(this, 0L)
        YumaoPrefs.clearEscalationState(this, now)
        YumaoPrefs.advanceActiveHorizonSlots(this, deltaSlots = verdict.verifiedSlotsAwarded, newBreakpoint10s = "连刷过关：${anchorLabel.take(24)}")
        YumaoPrefs.recordVerificationTrackCount(this, YumaoDb.todayKey(now), "exec")
        MicroBlockService.stop(this)

        val rewardLabel = when {
            challengeTainted -> "挑战码异常（0 存款）"
            awardMin > 0 -> "+${awardMin}m 存款"
            else -> "夜间或9m间隔内只记槽（0 存款）"
        }
        val summaryNote = "连刷对 $solvedCount 题（错 $wrongCount 题）：$rewardLabel$challengeNote"

        val app = applicationContext ?: this
        YumaoDb.persistAsync {
            runCatching {
                val db = YumaoDb.get(app)
                val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = now }
                val period = if (cal.get(Calendar.HOUR_OF_DAY) < 14) "am" else "pm"
                db.recordVerificationUnit(
                    period = period,
                    noteText = summaryNote,
                    screenshotUri = "",
                    screenshotHash = "",
                    unitMinutes = 10,
                    bankAwardMin = awardMin,
                    nowWallMs = now,
                )
                db.insertLifeLedgerEntry(
                    entryType = LedgerEntryType.VERIFY_10M,
                    category = LedgerCategory.STUDY,
                    title = "连刷${solvedCount}题核销 · $anchorLabel".take(44),
                    doneSlot = summaryNote,
                    thoughtSlot = "零卡顿本地连刷快通（${elapsedSec}s）",
                    nextSlot = "",
                    durationMin = 10,
                    nowWallMs = now,
                )
                val activeSliceId = YumaoPrefs.activeFocusSliceId(app)
                val savedSliceStarId = YumaoPrefs.activeFocusSliceStarNodeId(app)
                if (activeSliceId.isNotBlank()) {
                    db.markPlanSliceDone(activeSliceId, true)
                    YumaoPrefs.setActiveFocusSliceId(app, "")
                    YumaoPrefs.setActiveFocusSliceStarNodeId(app, "")
                } else {
                    val firstOpen = db.listTodaySlices().firstOrNull { it.status == "open" }
                    if (firstOpen != null) db.markPlanSliceDone(firstOpen.id, true)
                }
                val nextOpen = db.listTodaySlices().firstOrNull { it.status == "open" }
                YumaoPrefs.setPinnedFocusAnchor12(app, nextOpen?.title?.take(12) ?: "今日队列已清零")
                YumaoPrefs.setLastBreakpointJson(
                    app,
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EnergyAndBreakpointEngine.encodeBreakpoint(
                        io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TaskBreakpointSnapshot(
                            taskTitle = anchorLabel,
                            exactLocation = "连刷完成 ${solvedCount} 题",
                            next10sAction = nextOpen?.title ?: "今日队列已清零，可收工或新建 1 块",
                            savedAtWallMs = now,
                        ),
                    ),
                )
                val starNodes = db.listStarNodes().filter { it.ringLayer >= 1 }
                val targetStarId = savedSliceStarId.ifBlank { starNodes.firstOrNull()?.id.orEmpty() }
                if (targetStarId.isNotBlank()) {
                    db.incrementStarNodeOnVerification(nodeId = targetStarId, addLiveMin = 10)
                }
                db.logDispatchEvent(
                    channel = "verify_quiz_sprint",
                    target = "${solvedCount}题 · $anchorLabel",
                    outcome = DispatchOutcome.COMPLETED,
                    durationSec = elapsedSec,
                    bankDeltaMin = awardMin,
                    verdictText = summaryNote,
                    nowWallMs = now,
                )
                ArbiterRuntimeCache.invalidateAndRefreshAsync(app)
                LifeLedgerExporter.autoExportTodayAsync(app)
            }
        }

        WindowOverlayGuard.showOrUpdateCapsule(this)
        YumaoVoiceSpeaker.triggerAlertFeedback(this, longArrayOf(0L, 65L, 45L, 85L), toneLevel = 1)
        Toast.makeText(this, "✓ 本轮已核销并存断点（3m 喘息窗）· $summaryNote（余额 ${newBal}m）", Toast.LENGTH_LONG).show()
        setResult(RESULT_OK)
        finish()
    }

    private fun handleAnswer(selectedLetter: String, q: OfflineSeedBank.SeedQuestion) {
        if (currentCooldown > 0) return
        for (btn in optionButtons) {
            btn.isEnabled = false
        }
        skipQuestionBtn?.visibility = View.GONE
        restoredDraftNotice = ""
        val correct = selectedLetter.equals(q.answer.trim().take(1), ignoreCase = true)
        val app = applicationContext ?: this
        YumaoDb.persistAsync {
            runCatching {
                val db = YumaoDb.get(app)
                db.recordQuizAttempt(q.id, correct)
                if (!correct && verifySprintMode) {
                    val now = System.currentTimeMillis()
                    db.upsertFsrsAsset(
                        FsrsCognitiveAsset(
                            id = "fsrs_sprint_${q.id}",
                            kind = MemoryAssetKind.QUIZ_WRONG,
                            topic = q.topic.take(18),
                            promptStem = q.stem.take(160),
                            variantQuestion = q.stem.take(160),
                            expectedAnswer = "${q.answer} · ${q.analysis.take(80)}",
                            ifThenRule = "IF 遇到[${q.topic}] -> THEN 注意 ${q.analysis.take(50)}",
                            stabilityHours = 2.0,
                            difficulty = 5.5,
                            reps = 0,
                            lapses = 1,
                            nextDueWallMs = now + 2 * UnifiedFsrsMemoryEngine.HOUR_MS,
                            createdAtWallMs = now,
                        ),
                    )
                }
            }
        }

        if (correct) {
            solvedCount++
            retryIds.remove(q.id)
            if (retryIds.isEmpty()) retryOnlyFilter = false
            persistSprintDraft()
            if (verifySprintMode) {
                val elapsed = ((System.currentTimeMillis() - openedWallMs) / 1000L).toInt().coerceAtLeast(0)
                val prog = QuizSprintVerificationEngine.evaluateProgress(
                    solvedCount = solvedCount,
                    wrongCount = wrongCount,
                    targetCount = targetCorrect,
                    elapsedSec = elapsed,
                    curfewStage = currentCurfewStage(),
                )
                feedbackLabel?.setTextColor(Color.parseColor("#166534"))
                feedbackLabel?.text = "✓ 答对 $solvedCount 题，错 $wrongCount 题\n解析：${q.analysis}"
                if (prog.canSettleNow) {
                    nextQuestionBtn?.text = "🔥 已达标 (${solvedCount} 题) · 继续多刷一题 →"
                    // Surface or refresh top settle button immediately on this screen too
                    if (settleNowBtn == null) {
                        val b = ClaudeTheme.makeGhostChip(
                            this,
                            false,
                            "保存练习 · 返回",
                        ) {
                            settleVerifySprintNow()
                        }
                        settleNowBtn = b
                        rootCol.addView(b, 1)
                    }
                } else {
                    nextQuestionBtn?.text = "下一题 (${solvedCount}/$targetCorrect) →"
                }
                nextQuestionBtn?.visibility = View.VISIBLE
                return
            }

            feedbackLabel?.setTextColor(ClaudeTheme.okGreen())
            feedbackLabel?.text = "回答正确！（$solvedCount/$targetCorrect）\n解析：${q.analysis}"
            if (solvedCount >= targetCorrect) {
                val db = YumaoDb.get(this)
                val nowDone = System.currentTimeMillis()
                val elapsedSec = ((nowDone - openedWallMs) / 1000L).toInt().coerceAtLeast(1)
                val daytimeRewardAllowed = currentCurfewStage() == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewStage.DAYTIME
                if (reviewOnlyMode) {
                    val reqAward = if (daytimeRewardAllowed) 5 else 0
                    val (newBal, actualAward) = if (reqAward > 0) YumaoPrefs.creditStudy(this, reqAward, nowDone) else (YumaoPrefs.breakBankBalanceMin(this) to 0)
                    db.logDispatchEvent(
                        channel = "ebbinghaus_review",
                        target = "到期错题复刷 ${targetCorrect} 题",
                        outcome = DispatchOutcome.COMPLETED,
                        durationSec = elapsedSec,
                        bankDeltaMin = actualAward,
                        verdictText = if (daytimeRewardAllowed) "艾宾浩斯/DeepTutor 复习通关（+${actualAward}m存款）" else "夜间收敛期复习通关（0存款仅记学习）",
                    )
                    db.saveMemory(
                        kind = "review",
                        title = if (actualAward > 0) "到期错题巩固 +${actualAward}m (${q.topic})" else "夜间错题巩固 0m (${q.topic})",
                        content = "完成 $targetCorrect 题复刷，放风存款余额 ${newBal}m。",
                    )
                    val toastMsg = if (actualAward > 0) {
                        YumaoVoiceSpeaker.speak(this, "到期错题复习过关！放风金库入账${actualAward}分钟。")
                        "复习过关！入账 +${actualAward}m 放风存款（余 ${newBal}m）"
                    } else {
                        "复习过关！夜间收敛期仅记学习不发存款（余 ${newBal}m）"
                    }
                    Toast.makeText(this, toastMsg, Toast.LENGTH_LONG).show()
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
                    val calPass = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = nowPass }
                    val curfewStagePass = NightCurfewAndBudgetEngine.resolveStage(
                        calPass.get(Calendar.HOUR_OF_DAY),
                        calPass.get(Calendar.MINUTE),
                        YumaoPrefs.nightCurfewPolicy(this),
                        dayOfWeek = calPass.get(Calendar.DAY_OF_WEEK),
                    )
                    val verdict = NightCurfewAndBudgetEngine.evaluateTier2PassRequest(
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
                    EntertainmentFreezeController.grantTimedPassForApp(
                        this,
                        passTargetPkg,
                        label,
                        grantedMin,
                        "quiz_single_pass",
                        "刷满${targetCorrect}题换取",
                    ) { ok, msg ->
                        if (ok) {
                            YumaoPrefs.incrementTodayTier2PassCount(this, YumaoDb.todayKey(nowPass))
                            YumaoPrefs.setWave2ExtensionsUsedForPass(this, 0)
                            YumaoPrefs.resetConsecutiveLockHits(this)
                            YumaoPrefs.setSilentFlipUntilWallMs(this, 0L)
                        }
                        db.logDispatchEvent(
                            channel = "quiz_gate",
                            target = "刷${targetCorrect}题单放行 $label ${grantedMin}m",
                            outcome = if (ok) DispatchOutcome.COMPLETED else DispatchOutcome.OVERRIDDEN,
                            durationSec = elapsedSec,
                            verdictText = msg,
                        )
                        main.post {
                            Toast.makeText(
                                this@QuizGateActivity,
                                if (ok) "通关！已放行「$label」${grantedMin}分钟（余${(verdict.remainingFreeToday - 1).coerceAtLeast(0)}次）" else msg,
                                Toast.LENGTH_LONG,
                            ).show()
                            if (ok) {
                                val launch = packageManager.getLaunchIntentForPackage(passTargetPkg)?.apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                if (launch != null) runCatching { startActivity(launch) }
                            }
                            finish()
                        }
                    }
                    return
                }
                if (!daytimeRewardAllowed) {
                    YumaoPrefs.resetConsecutiveLockHits(this)
                    YumaoPrefs.setSilentFlipUntilWallMs(this, 0L)
                    db.logDispatchEvent(
                        channel = "quiz_gate",
                        target = "夜间刷题 ${targetCorrect} 题",
                        outcome = DispatchOutcome.COMPLETED,
                        durationSec = elapsedSec,
                        bankDeltaMin = 0,
                        verdictText = "22:30 夜间收敛期：仅记学习，0 放风存款且不解冻娱乐",
                    )
                    Toast.makeText(this, "通关！夜间收敛期仅记学习，0 放风奖励", Toast.LENGTH_LONG).show()
                    finish()
                    return
                }
                val (shizukuOnline, _) = EntertainmentFreezeController.isShizukuReady()
                if (shizukuOnline && YumaoPrefs.shizukuFreezeEnabled(this)) {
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
                    val (newBal, awarded) = YumaoPrefs.creditStudy(this, defaultBreakMin, nowDone)
                    YumaoPrefs.resetConsecutiveLockHits(this)
                    YumaoPrefs.setSilentFlipUntilWallMs(this, 0L)
                    db.logDispatchEvent(
                        channel = "quiz_gate",
                        target = "无障碍伴航刷题 ${targetCorrect} 题",
                        outcome = DispatchOutcome.COMPLETED,
                        durationSec = elapsedSec,
                        bankDeltaMin = awarded,
                        verdictText = "无障碍伴航通关奖 +${awarded}m",
                    )
                    db.saveMemory(
                        kind = "unlock_quiz",
                        title = "本地题库答对 ${targetCorrect} 题奖 +${awarded}m",
                        content = "放风存款增至 ${newBal}m，已重置撞锁记录。",
                    )
                    val tip = if (awarded > 0) "通关！放风存款入账 +${awarded}m（余 ${newBal}m）" else "通关！9分钟冷却期内仅记学习（余 ${newBal}m）"
                    Toast.makeText(this, tip, Toast.LENGTH_LONG).show()
                    finish()
                }
                return
            }
        } else {
            wrongCount++
            if (verifySprintMode) {
                retryIds.add(q.id)
                persistSprintDraft()
            }
            feedbackLabel?.setTextColor(ClaudeTheme.vermilion())
            feedbackLabel?.text = if (verifySprintMode) {
                "答错了（已记入 FSRS · 当前仍对 $solvedCount/$targetCorrect 题），正确答案：${q.answer}\n解析：${q.analysis}"
            } else {
                "答错了（进度仍为 $solvedCount/$targetCorrect），正确答案：${q.answer}\n解析：${q.analysis}"
            }
            if (passTargetPkg.isNotBlank() || verifySprintMode) {
                nextQuestionBtn?.text = "换一道新题继续挑战 →"
            }
        }
        nextQuestionBtn?.visibility = View.VISIBLE
    }

    companion object {
        const val EXTRA_REVIEW_ONLY = "review_only"
        const val EXTRA_TARGET_COUNT = "target_count"
        const val EXTRA_PASS_TARGET_PKG = "pass_target_pkg"
        const val EXTRA_PASS_TARGET_LABEL = "pass_target_label"
        const val EXTRA_PASS_MINUTES = "pass_minutes"
        const val EXTRA_VERIFY_SPRINT = "verify_sprint"
        const val EXTRA_SPRINT_ANCHOR = "sprint_anchor"

        fun launchVerifySprint(
            context: Context,
            targetCount: Int = QuizSprintVerificationEngine.DEFAULT_VERIFY_TARGET,
            anchorTitle: String = "",
        ) {
            AnchorA11yService.armOwnTransitionGrace(2_200L)
            context.startActivity(
                Intent(context, QuizGateActivity::class.java).apply {
                    if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    putExtra(EXTRA_VERIFY_SPRINT, true)
                    putExtra(EXTRA_TARGET_COUNT, targetCount.coerceIn(3, 30))
                    putExtra(EXTRA_SPRINT_ANCHOR, anchorTitle.take(40))
                },
            )
        }
    }
}
