package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.nfc.NfcAdapter
import android.nfc.Tag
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
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AccountabilityEscalator
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AgentProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AntiFluffValidator
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DailyUsageSummary
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DeskAnchorConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EscalationStage
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GovernanceRules
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PopupVisualArchetype
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveCard
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveCardEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveCardKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveEscalatorEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RealWorldTaskEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RealWorldTaskRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchOutcome
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.StructuredDebateJudgeEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.CampaignRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.EntertainmentFreezeController
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.MicroBlockService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.RefreezeAlarmReceiver
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.UsageStatsCollector
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoApiAgent
import java.util.Calendar
import java.util.TimeZone

/**
 * Forced randomized proactive accountability & anti-fluff modal:
 * - Renders 6 visually distinct purpose-built archetypes matching each card's cognitive role.
 * - Supports safe `EXTRA_PREVIEW_MODE` from ToolHub Gallery without writing DB or locking Back.
 * - Blocks vague clichés, short answers, or copy-paste via AntiFluffValidator + optional AI Debate Grader.
 */
class ProactivePopupActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private lateinit var card: ProactiveCard
    private lateinit var feedbackTv: TextView
    private lateinit var submitBtn: Button
    private lateinit var inputEt: NoPasteEditText
    private var escalationStageLevel: Int = 0
    private var selectedQuizLetter: String = ""
    private var submitting = false
    private var authorizedExit = false
    private var previewMode = false
    private var rescueMode = false
    private var rejectCount = 0
    private var offlineStudyDeclared = false
    private var selectedRescueReason = ""
    private var appliedThemeSig = ""
    private var debateBtnRef: Button? = null
    private var todaySummaryCache: DailyUsageSummary? = null
    private var openedAtWallMs = 0L
    private var nfcAdapter: NfcAdapter? = null
    private var debateAttemptRound = 0
    private val lockedSlotIds = mutableSetOf<String>()
    private var lastJudgeScore = 0
    private var dynamicPatchChipRow: LinearLayout? = null
    private var rubricBarRow: LinearLayout? = null
    private var paceWarnTv: TextView? = null
    private var rubricDarkFlag = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        openedAtWallMs = System.currentTimeMillis()
        appliedThemeSig = ClaudeTheme.activeThemeSignature(this)
        previewMode = intent?.getBooleanExtra(EXTRA_PREVIEW_MODE, false) == true
        rescueMode = intent?.getBooleanExtra(EXTRA_RESCUE_MODE, false) == true ||
            (!previewMode && YumaoPrefs.unansweredPopupStreak(this) >= 2)
        setFinishOnTouchOutside(previewMode)
        if (!previewMode) {
            RefreezeAlarmReceiver.cancelPopupNotification(this)
            YumaoPrefs.setPendingProactivePopupWallMs(this, 0L)
            YumaoPrefs.setLastPopupDispatchedWallMs(this, 0L)
        }
        val dark = false
        ClaudeTheme.applyLightStatusBar(this, "#F5F6F8", true)

        val db = YumaoDb.get(this)
        val rules = db.rulesMap()
        val campaign = db.activeCampaign()
        UsageStatsCollector.refreshAsyncIfStale(this, maxAgeMs = 30_000L)
        val todaySum = db.summarizeDays(1).firstOrNull()
        todaySummaryCache = todaySum
        val targetMin = GovernanceRules.resolveInt(rules, GovernanceRules.KEY_DAILY_STUDY_TARGET_MIN, 390)
        val tips = db.listMemories(kindFilter = "mistake_tip", limit = 6).map { it.content }
        val frags = db.listMemories(kindFilter = "fragment", limit = 6).filterNot { it.resolved }.map { it.title }
        val quizQ = db.pickNextQuizQuestion(emptySet())
        val now = System.currentTimeMillis()
        val forceKind = intent?.getStringExtra(EXTRA_FORCE_KIND)
            ?.let { raw -> ProactiveCardKind.entries.firstOrNull { it.name == raw } }
        var topReal = RealWorldTaskEngine.pickTopUrgentTask(db.listOpenRealTasks(20), now)
        if (previewMode && forceKind == ProactiveCardKind.REAL_TASK_PUSH && topReal == null) {
            topReal = RealWorldTaskRow(
                id = "preview_real_task",
                title = "明天下午3点陪家人去医院复诊",
                firstStep = "现在把医保卡和既往病历装进帆布袋放玄关",
                dueWallMs = now + 18 * 3600_000L,
                dueLabel = "明天 15:00",
                status = "open",
                deferCount = 2,
                category = "life",
                createdAt = now - 3600_000L,
                updatedAt = now,
            )
        }
        val triggerReason = intent?.getStringExtra(EXTRA_TRIGGER_REASON).orEmpty().trim()
        escalationStageLevel = intent?.getIntExtra(EXTRA_ESCALATION_STAGE, 0) ?: YumaoPrefs.escalationStage(this)

        val baseCard = ProactiveCardEngine.pickRandomCard(
            rollSeed = (now / 1000L).toInt(),
            campaignName = campaign.name,
            task3d = campaign.task3dTitle,
            doneUnits = campaign.doneUnits,
            targetUnits = campaign.targetUnits,
            unitLabel = campaign.unitLabel,
            nearestDeadline = campaign.nearestDeadline,
            tomorrowFirstStep = campaign.tomorrowFirstStep,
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
        val customBadge = intent?.getStringExtra(EXTRA_CUSTOM_BADGE).orEmpty().trim()
        val rawCustomTitle = intent?.getStringExtra(EXTRA_CUSTOM_TITLE).orEmpty().trim()
        val rawCustomBody = intent?.getStringExtra(EXTRA_CUSTOM_BODY).orEmpty().trim()
        val customIsStaleLegacy = rawCustomBody.contains("今日(12-11)")
        val customTitle = if (customIsStaleLegacy) "" else rawCustomTitle
        val customBody = if (customIsStaleLegacy) "" else rawCustomBody
        card = if (customTitle.isNotEmpty() || customBody.isNotEmpty()) {
            baseCard.copy(
                badge = customBadge.ifBlank { baseCard.badge },
                title = customTitle.ifBlank { baseCard.title },
                body = customBody.ifBlank { baseCard.body },
            )
        } else {
            baseCard
        }

        val archetype = ProactiveCardEngine.visualArchetypeFor(card.kind)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val root = ScrollView(this).apply {
            setBackgroundColor(ClaudeTheme.claudeParchmentBg())
            isFillViewport = true
        }
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            gravity = if (archetype == PopupVisualArchetype.PULSE_STRIP_10M) Gravity.BOTTOM else Gravity.CENTER_VERTICAL
            setPadding(
                dp(if (archetype == PopupVisualArchetype.PULSE_STRIP_10M) 14 else 18),
                dp(22),
                dp(if (archetype == PopupVisualArchetype.PULSE_STRIP_10M) 14 else 18),
                dp(if (archetype == PopupVisualArchetype.PULSE_STRIP_10M) 18 else 24),
            )
        }

        val box = ClaudeTheme.makeClaudeEditorialCard(
            this,
            topAccentColor = if (escalationStageLevel > 0) ClaudeTheme.claudeTerracotta() else ClaudeTheme.claudeInk(),
        )
        if (previewMode) {
            box.addView(
                ClaudeTheme.makePillBadge(this, dark, "00 · 视觉预览 · 返回键退出", ClaudeTheme.claudeTerracotta()).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                        .apply { bottomMargin = dp(8) }
                },
            )
        }
        if (escalationStageLevel > 0 && !previewMode) {
            val st = EscalationStage.fromLevel(escalationStageLevel)
            box.addView(
                ClaudeTheme.makePillBadge(this, dark, "升级 ${st.label} · 暂停空转", ClaudeTheme.claudeTerracotta()).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                        .apply { bottomMargin = dp(6) }
                },
            )
            box.addView(
                EscalationStageRailView(this).apply { setStage(st) },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
            )
        }
        if (triggerReason.isNotEmpty() && !previewMode) {
            box.addView(
                ClaudeTheme.makePillBadge(this, dark, "触发 · $triggerReason", ClaudeTheme.warnAmber()).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                        .apply { bottomMargin = dp(8) }
                },
            )
        }
        if (rescueMode) {
            attachRescueStrip(box, dark, dp)
        }

        inputEt = ClaudeTheme.makeNoPasteEditText(this, dark, "${card.inputHint}（禁粘贴，支持豆包语音直说）").apply {
            typeface = ClaudeTheme.claudeThickBodyTypeface()
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTextColor(ClaudeTheme.claudeInk())
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(Color.WHITE)
                setStroke(dp(1).coerceAtLeast(1), Color.parseColor("#DDD6C9"))
            }
            minLines = when (archetype) {
                PopupVisualArchetype.PULSE_STRIP_10M,
                PopupVisualArchetype.FLASHCARD_QUIZ,
                PopupVisualArchetype.TICKET_REAL_TASK -> 2
                else -> 3
            }
        }
        feedbackTv = ClaudeTheme.makeClaudeBody(this, "", 13.5f).apply {
            visibility = View.GONE
            setTextColor(ClaudeTheme.errRed())
            setPadding(dp(4), dp(4), dp(4), dp(8))
        }
        submitBtn = ClaudeTheme.makeTerracottaButton(
            this,
            when (archetype) {
                PopupVisualArchetype.PULSE_STRIP_10M -> "打点并继续专注"
                PopupVisualArchetype.FLASHCARD_QUIZ -> "核验选项与理由"
                else -> "提交验收"
            },
        ).apply {
            setOnClickListener { handleSubmit(inputEt, todaySum?.toBriefLine().orEmpty()) }
        }

        when (archetype) {
            PopupVisualArchetype.PULSE_STRIP_10M -> buildPulseStripLayout(box, dark, dp)
            PopupVisualArchetype.FLASHCARD_QUIZ -> buildFlashcardQuizLayout(box, dark, dp, todaySum)
            PopupVisualArchetype.TICKET_REAL_TASK -> buildTicketRealTaskLayout(box, dark, dp)
            PopupVisualArchetype.DASHBOARD_USAGE_MIRROR -> buildDashboardUsageLayout(box, dark, dp, todaySum, targetMin)
            PopupVisualArchetype.EDITORIAL_DEBATE -> buildEditorialDebateLayout(box, dark, dp, todaySum)
            PopupVisualArchetype.ANCHOR_SCHEDULE_RADAR -> buildAnchorScheduleRadarLayout(box, dark, dp, campaign, frags.size, todaySum)
        }

        // Gentle eye-comfortable spring/expo entrance animation + subtle child stagger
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
        io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.WindowOverlayGuard.dismissCapsule()
        if (appliedThemeSig != ClaudeTheme.activeThemeSignature(this)) {
            recreate()
            return
        }
        runCatching {
            val adapter = nfcAdapter ?: NfcAdapter.getDefaultAdapter(this).also { nfcAdapter = it }
            adapter?.enableReaderMode(
                this,
                { tag: Tag? ->
                    val uidHex = tag?.id?.joinToString("") { "%02X".format(it) }.orEmpty()
                    if (uidHex.isEmpty()) return@enableReaderMode
                    main.post { handlePhysicalDeskNfcTag(uidHex) }
                },
                NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or NfcAdapter.FLAG_READER_NFC_F or NfcAdapter.FLAG_READER_NFC_V,
                null,
            )
        }
    }

    override fun onPause() {
        runCatching { nfcAdapter?.disableReaderMode(this) }
        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService.ownUiResumed = false
        io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.WindowOverlayGuard.showOrUpdateCapsule(this)
        super.onPause()
    }

    private fun handlePhysicalDeskNfcTag(uidHex: String) {
        val cfg = DeskAnchorConfig(YumaoPrefs.deskAnchorNfcUid(this), YumaoPrefs.deskAnchorCodeToken(this))
        val res = ProactiveEscalatorEngine.verifyNfcUnlock(cfg, uidHex)
        if (!res.unlocked) {
            Toast.makeText(this, res.reason, Toast.LENGTH_SHORT).show()
            return
        }
        completePhysicalDeskCheckIn(res.bonusMin, res.reason)
    }

    private fun completePhysicalDeskCheckIn(bonusMin: Int, msg: String) {
        if (previewMode) {
            Toast.makeText(this, "预览模式：$msg", Toast.LENGTH_SHORT).show()
            authorizedExit = true
            finish()
            return
        }
        val now = System.currentTimeMillis()
        val day = YumaoDb.todayKey(now)
        YumaoPrefs.addBreakBankMinutes(this, bonusMin)
        YumaoPrefs.addTodayEarnedTokenMin(this, day, bonusMin)
        markAccountabilityFulfilled(bankDeltaMin = bonusMin)
        RefreezeAlarmReceiver.scheduleStillWorkingCheckAlarm(
            this,
            YumaoPrefs.pinnedFocusAnchor12(this).ifBlank { card.title },
            now,
        )
        RefreezeAlarmReceiver.scheduleNextProactivePopup(this)
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
        authorizedExit = true
        finish()
    }

    private fun attachRescueStrip(box: LinearLayout, dark: Boolean, dp: (Int) -> Int) {
        val rescueCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = ClaudeTheme.softCardDrawable(this@ProactivePopupActivity, dark, 14)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        val rescueBadge = ClaudeTheme.makePillBadge(
            this,
            dark,
            "破冰档 · 先打破卡死",
            ClaudeTheme.claudeTerracotta(),
        )
        rescueCard.addView(
            rescueBadge,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(6) },
        )
        MotionKit.startPulseBreath(rescueBadge, minAlpha = 0.72f, periodMs = 1600L)
        rescueCard.addView(
            ClaudeTheme.makeMutedText(
                this,
                dark,
                "连续未应答或卡顿，系统切入破冰档：点选 1 个真实卡因（或手写 ≥6 字具体起手动作），先开 10 分钟最小起手哨。",
                12f,
            ).apply { setPadding(0, 0, 0, dp(8)) },
        )
        val reasons = listOf("太累脑子转不动", "任务太大不想开头", "刚刷手机停不下", "现实杂事打断")
        val chipList = ArrayList<TextView>()
        fun styleRescueChips() {
            chipList.forEach { tv ->
                val chosen = tv.text.toString() == selectedRescueReason
                tv.background = ClaudeTheme.buttonBackground(
                    this@ProactivePopupActivity,
                    if (chosen) ClaudeTheme.primaryCtaFill(dark) else ClaudeTheme.cardColor(dark),
                    ClaudeTheme.rippleTintColor(dark),
                    radiusDp = 999,
                )
                tv.setTextColor(if (chosen) ClaudeTheme.primaryCtaInk(dark) else ClaudeTheme.inkPrimary(dark))
            }
        }
        val r1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val r2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        reasons.forEachIndexed { idx, r ->
            val chip = ClaudeTheme.makeGhostChip(this, dark, r) {
                selectedRescueReason = if (selectedRescueReason == r) "" else r
                styleRescueChips()
            }
            chipList.add(chip)
            val target = if (idx < 2) r1 else r2
            target.addView(
                chip,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx % 2 == 0) marginEnd = dp(6)
                },
            )
        }
        styleRescueChips()
        rescueCard.addView(r1, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
        rescueCard.addView(r2, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

        rescueCard.addView(
            ClaudeTheme.makeTerracottaButton(this, "破冰开 10m 最小起手哨").apply {
                setOnClickListener {
                    val note = inputEt.text.toString().trim()
                    if (selectedRescueReason.isBlank() && note.length < 4) {
                        showErrorFeedback("请至少点选上方 1 个卡因，或手写 ≥4 字眼前动作再开 10m 破冰哨。")
                        return@setOnClickListener
                    }
                    if (previewMode) {
                        Toast.makeText(this@ProactivePopupActivity, "预览模式：将启动 10m 破冰哨并清零连逃计数", Toast.LENGTH_SHORT).show()
                        authorizedExit = true
                        finish()
                        return@setOnClickListener
                    }
                    if (note.length >= 4) {
                        YumaoPrefs.setPinnedFocusAnchor12(this@ProactivePopupActivity, note.take(28))
                    }
                    val goalLabel = note.take(24).ifBlank { "破冰：${selectedRescueReason}" }
                    MicroBlockService.startOrResume(this@ProactivePopupActivity, 10, goalLabel)
                    YumaoDb.get(this@ProactivePopupActivity).saveMemory(
                        kind = "micro_block",
                        title = "破冰抢救启动 10m（${selectedRescueReason.ifBlank { "重写锚点" }}）",
                        content = note.ifBlank { selectedRescueReason },
                    )
                    markAccountabilityFulfilled()
                    RefreezeAlarmReceiver.scheduleNextProactivePopup(this@ProactivePopupActivity)
                    Toast.makeText(this@ProactivePopupActivity, "已启动 10m 破冰起手哨，调度已重对齐！", Toast.LENGTH_LONG).show()
                    authorizedExit = true
                    finish()
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
        )
        val realignRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        realignRow.addView(
            ClaudeTheme.makeStoneButton(this, dark, "顺停点先干 5m").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setOnClickListener {
                    if (previewMode) {
                        Toast.makeText(this@ProactivePopupActivity, "预览模式：顺停点启动 5m 低阻起步", Toast.LENGTH_SHORT).show()
                        authorizedExit = true
                        finish()
                        return@setOnClickListener
                    }
                    val anchorNow = YumaoPrefs.pinnedFocusAnchor12(this@ProactivePopupActivity).ifBlank { card.title }.take(24)
                    MicroBlockService.startOrResume(this@ProactivePopupActivity, 5, anchorNow)
                    markAccountabilityFulfilled()
                    RefreezeAlarmReceiver.scheduleNextProactivePopup(this@ProactivePopupActivity)
                    Toast.makeText(this@ProactivePopupActivity, "零负罪起步：顺着「$anchorNow」先干 5m！", Toast.LENGTH_LONG).show()
                    authorizedExit = true
                    finish()
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) },
        )
        realignRow.addView(
            ClaudeTheme.makeStoneButton(this, dark, "文字备稿 4m → Live").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setOnClickListener {
                    if (previewMode) {
                        Toast.makeText(this@ProactivePopupActivity, "预览模式：开 4m 文字备稿窗后进 Live", Toast.LENGTH_SHORT).show()
                        authorizedExit = true
                        finish()
                        return@setOnClickListener
                    }
                    YumaoPrefs.resetContinuousGeminiTextStreakSec(this@ProactivePopupActivity)
                    YumaoPrefs.armTextBriefGraceWindow(this@ProactivePopupActivity, 240)
                    markAccountabilityFulfilled()
                    RefreezeAlarmReceiver.scheduleNextProactivePopup(this@ProactivePopupActivity)
                    val anchorNow = YumaoPrefs.pinnedFocusAnchor12(this@ProactivePopupActivity).ifBlank { card.title }
                    val (_, launchMsg) = io.github.ccch1mneyyy.dsh_app.fish.anchor.service.GeminiLiveProbe
                        .copyContextAndLaunchGemini(this@ProactivePopupActivity, extraScenario = "【4m文字备稿→Live交棒】当前靶心：$anchorNow")
                    Toast.makeText(this@ProactivePopupActivity, launchMsg, Toast.LENGTH_LONG).show()
                    authorizedExit = true
                    finish()
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        rescueCard.addView(realignRow)
        rescueCard.addView(
            ClaudeTheme.makeStoneButton(this, dark, "一页一步建计划（4 步成型）").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setOnClickListener {
                    if (previewMode) {
                        Toast.makeText(this@ProactivePopupActivity, "预览模式：打开 4 步互动建计划", Toast.LENGTH_SHORT).show()
                        authorizedExit = true
                        finish()
                        return@setOnClickListener
                    }
                    markAccountabilityFulfilled()
                    PlanBuilderActivity.launch(this@ProactivePopupActivity)
                    authorizedExit = true
                    finish()
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) },
        )
        box.addView(
            rescueCard,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(12) },
        )
    }

    private fun attachOfflineStudyToggle(box: LinearLayout, dark: Boolean, dp: (Int) -> Int) {
        val chip = ClaudeTheme.makeGhostChip(this, dark, "○ 线下纸书/电脑学习（非手机统计）") {}
        fun renderToggle() {
            chip.text = if (offlineStudyDeclared) "● 已声明：线下纸书/电脑学习" else "○ 线下纸书/电脑学习（非手机统计）"
            chip.background = ClaudeTheme.buttonBackground(
                this,
                if (offlineStudyDeclared) ClaudeTheme.primaryCtaFill(dark) else ClaudeTheme.softPillColor(dark),
                ClaudeTheme.rippleTintColor(dark),
                radiusDp = 999,
            )
            chip.setTextColor(if (offlineStudyDeclared) ClaudeTheme.primaryCtaInk(dark) else ClaudeTheme.inkMuted(dark))
        }
        chip.setOnClickListener {
            offlineStudyDeclared = !offlineStudyDeclared
            renderToggle()
        }
        renderToggle()
        box.addView(
            chip,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(6) },
        )
    }

    private fun attachInputWithReadiness(box: LinearLayout, dark: Boolean, dp: (Int) -> Int) {
        box.addView(
            inputEt,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = dp(6); bottomMargin = dp(6) },
        )
        val (initReady, initHint) = AntiFluffValidator.liveReadinessHint("", card.minChars)
        val readinessTv = ClaudeTheme.makeBodyText(this, dark, if (initReady) "● $initHint" else "○ $initHint", 12f).apply {
            typeface = ClaudeTheme.monoBoldTypeface()
            setTextColor(if (initReady) ClaudeTheme.okGreen() else ClaudeTheme.inkMuted(dark))
            setPadding(dp(4), 0, dp(4), dp(8))
        }
        box.addView(readinessTv)
        var pendingHintRun: Runnable? = null
        inputEt.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                val txt = s?.toString().orEmpty()
                pendingHintRun?.let { main.removeCallbacks(it) }
                val r = Runnable {
                    if (!isDestroyed && !isFinishing) {
                        val (ready, hint) = AntiFluffValidator.liveReadinessHint(txt, card.minChars)
                        readinessTv.text = if (ready) "● $hint" else "○ $hint"
                        readinessTv.setTextColor(if (ready) ClaudeTheme.okGreen() else ClaudeTheme.inkMuted(dark))
                        if (card.kind == ProactiveCardKind.SCHEDULE_COMMIT) {
                            refreshLiveScheduleRubric(txt, rubricDarkFlag)
                        }
                    }
                }
                pendingHintRun = r
                main.postDelayed(r, 260L)
            }
        })
        box.addView(feedbackTv)
        val patchRow = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(0, dp(4), 0, dp(6))
        }
        dynamicPatchChipRow = patchRow
        box.addView(patchRow)
    }

    private fun appendGuidedSnippet(snippet: String, templateMode: Boolean = false) {
        val cur = inputEt.text?.toString().orEmpty().trim()
        val updated = when {
            templateMode && cur.isEmpty() -> snippet
            templateMode -> "$cur；\n$snippet"
            cur.isEmpty() -> snippet
            cur.contains(snippet) -> cur
            else -> "$cur；$snippet"
        }
        inputEt.setText(updated)
        inputEt.setSelection(updated.length)
        inputEt.requestFocus()
        if (card.kind == ProactiveCardKind.SCHEDULE_COMMIT) {
            refreshLiveScheduleRubric(updated, rubricDarkFlag)
        }
    }

    private fun refreshLiveScheduleRubric(rawText: String, dark: Boolean) {
        val row = rubricBarRow ?: return
        val lockedEnums = lockedSlotIds.mapNotNull { id ->
            StructuredDebateJudgeEngine.RubricSlotId.entries.firstOrNull { it.name == id }
        }.toSet()
        val eval = StructuredDebateJudgeEngine.evaluateScheduleRubric(rawText, lockedEnums)
        row.removeAllViews()
        val dp = { v: Int -> TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt() }
        eval.slots.forEachIndexed { idx, slot ->
            val tv = TextView(this).apply {
                text = (if (slot.passed) "✓ " else "○ ") + slot.id.shortLabel
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = ClaudeTheme.monoBoldTypeface()
                gravity = Gravity.CENTER
                setPadding(dp(6), dp(5), dp(6), dp(5))
                setTextColor(if (slot.passed) ClaudeTheme.okGreen() else ClaudeTheme.inkMuted(dark))
                background = GradientDrawable().apply {
                    cornerRadius = dp(8).toFloat()
                    setColor(if (slot.passed) Color.parseColor("#E9F5EE") else Color.parseColor("#F1EEE7"))
                    setStroke(dp(1), if (slot.passed) Color.parseColor("#9AD0B0") else Color.parseColor("#DDD7CC"))
                }
            }
            row.addView(
                tv,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < eval.slots.lastIndex) marginEnd = dp(4)
                },
            )
        }
        paceWarnTv?.let { ptv ->
            if (eval.paceAudit.suspicious) {
                ptv.visibility = View.VISIBLE
                ptv.text = "⚠️ " + eval.paceAudit.warning
            } else {
                ptv.visibility = View.GONE
            }
        }
    }

    private fun renderDynamicPatchChips(chips: List<String>, dark: Boolean) {
        val container = dynamicPatchChipRow ?: return
        container.removeAllViews()
        if (chips.isEmpty()) {
            container.visibility = View.GONE
            return
        }
        val dp = { v: Int -> TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt() }
        container.visibility = View.VISIBLE
        container.addView(
            ClaudeTheme.makeMutedText(this, dark, "👇 点下面任一快捷补丁直接追加到输入框：", 11.5f).apply {
                setPadding(dp(2), dp(2), dp(2), dp(4))
            },
        )
        chips.forEach { chipText ->
            container.addView(
                ClaudeTheme.makeGhostChip(this, dark, "+ $chipText") {
                    appendGuidedSnippet(chipText)
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(5)
                },
            )
        }
    }

    private fun handleSnoozeClick() {
        val used = YumaoPrefs.todaySnoozeCount(this)
        val decision = AccountabilityEscalator.evaluateSnoozeRequest(used, inputEt.text.toString())
        if (!decision.allowed) {
            showErrorFeedback(decision.message)
            return
        }
        if (previewMode) {
            Toast.makeText(this, "预览模式：${decision.message}", Toast.LENGTH_SHORT).show()
            authorizedExit = true
            finish()
            return
        }
        YumaoPrefs.incrementTodaySnoozeCount(this)
        if (decision.penaltyMin > 0) {
            YumaoPrefs.addBreakBankMinutes(this, -decision.penaltyMin)
        }
        YumaoPrefs.setUnansweredPopupStreak(this, 0)
        YumaoDb.get(this).saveMemory(
            kind = "fragment",
            title = "主动弹窗急事延后 ${decision.delayMin}m (${card.title})",
            content = inputEt.text.toString().trim().ifBlank { decision.message },
        )
        val elapsedSec = ((System.currentTimeMillis() - openedAtWallMs) / 1000L).toInt().coerceAtLeast(1)
        YumaoDb.get(this).logDispatchEvent(
            channel = "cognitive_popup",
            target = card.title,
            outcome = DispatchOutcome.SNOOZED,
            durationSec = elapsedSec,
            bankDeltaMin = -decision.penaltyMin,
            verdictText = inputEt.text.toString().trim().ifBlank { decision.message },
        )
        RefreezeAlarmReceiver.scheduleNextProactivePopup(this, overrideDelayMin = decision.delayMin)
        Toast.makeText(this, decision.message, Toast.LENGTH_LONG).show()
        authorizedExit = true
        finish()
    }

    private fun markAccountabilityFulfilled(bankDeltaMin: Int = 0) {
        if (previewMode) return
        val now = System.currentTimeMillis()
        val elapsedSec = ((now - openedAtWallMs) / 1000L).toInt().coerceAtLeast(1)
        YumaoDb.get(this).logDispatchEvent(
            channel = "cognitive_popup",
            target = card.title,
            outcome = DispatchOutcome.COMPLETED,
            durationSec = elapsedSec,
            bankDeltaMin = bankDeltaMin,
            verdictText = "通过思考/验收弹窗",
            nowWallMs = now,
        )
        YumaoPrefs.setUnansweredPopupStreak(this, 0)
        YumaoPrefs.setLastPopupDispatchedWallMs(this, 0L)
        YumaoPrefs.setMandatoryTakeoverPending(this, false)
        YumaoPrefs.clearEscalationState(this, now)
        RefreezeAlarmReceiver.cancelEscalationTick(this)
        if (escalationStageLevel > 0 || YumaoPrefs.microBlockEndWallMs(this) <= now) {
            RefreezeAlarmReceiver.scheduleStillWorkingCheckAlarm(
                this,
                YumaoPrefs.pinnedFocusAnchor12(this).ifBlank { card.title },
                now,
            )
        }
        YumaoPrefs.updateDriftAnchor(
            this,
            now,
            todaySummaryCache?.coreInvestedMin ?: 0,
            todaySummaryCache?.unlockCount ?: 0,
        )
    }

    private fun attachSecondaryDebateAndSnoozeRow(box: LinearLayout, dark: Boolean, dp: (Int) -> Int, usageLine: String) {
        val secondaryDrawer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        val toggleDrawerBtn = ClaudeTheme.makeGhostChip(this, dark, "更多处理方式（辩论 / 延后 / 打卡 / 协商） ▾") {
            val expand = secondaryDrawer.visibility != View.VISIBLE
            secondaryDrawer.visibility = if (expand) View.VISIBLE else View.GONE
        }.apply {
            setTextColor(ClaudeTheme.claudeMutedInk())
        }
        toggleDrawerBtn.setOnClickListener {
            val expand = secondaryDrawer.visibility != View.VISIBLE
            secondaryDrawer.visibility = if (expand) View.VISIBLE else View.GONE
            toggleDrawerBtn.text = if (expand) {
                "收起更多处理方式 ▴"
            } else {
                "更多处理方式（辩论 / 延后 / 打卡 / 协商） ▾"
            }
        }
        box.addView(
            toggleDrawerBtn,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) },
        )

        val actionRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val debateBtn = ClaudeTheme.makeStoneButton(this, dark, "进 Gemini 辩论").apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setOnClickListener { launchGeminiDebate(usageLine) }
        }
        debateBtnRef = debateBtn
        actionRow.addView(
            debateBtn,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.15f).apply { marginEnd = dp(6) },
        )
        val used = YumaoPrefs.todaySnoozeCount(this)
        val snoozeLabel = if (used < AccountabilityEscalator.FREE_SNOOZE_DAILY_CAP) {
            "急事延后 20m"
        } else {
            "超额延后 (-${AccountabilityEscalator.EXTRA_SNOOZE_PENALTY_MIN}m)"
        }
        actionRow.addView(
            ClaudeTheme.makeStoneButton(this, dark, snoozeLabel).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setOnClickListener { handleSnoozeClick() }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.85f),
        )
        secondaryDrawer.addView(actionRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })

        val v13Row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        v13Row.addView(
            ClaudeTheme.makeGhostChip(this, dark, "书桌码打卡 (+5m)") {
                val cfg = DeskAnchorConfig(YumaoPrefs.deskAnchorNfcUid(this), YumaoPrefs.deskAnchorCodeToken(this))
                val res = ProactiveEscalatorEngine.verifyDeskCodeAndPhoto(cfg, inputEt.text.toString(), hasFreshPhoto = false)
                if (res.unlocked) {
                    completePhysicalDeskCheckIn(res.bonusMin, res.reason)
                } else {
                    showErrorFeedback("在输入框填书桌码 ${cfg.deskCodeToken} 或将绑定 NFC 标签贴向手机背面即可打卡 +5m。")
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) },
        )
        v13Row.addView(
            ClaudeTheme.makeGhostChip(this, dark, "3种合法协商") {
                io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.WindowOverlayGuard.showBoundedNegotiatorOverlay(this)
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        secondaryDrawer.addView(v13Row)
        box.addView(secondaryDrawer)
    }

    private fun injectStarterPrefix(prefix: String) {
        val cur = inputEt.text?.toString().orEmpty()
        val updated = if (cur.startsWith(prefix)) cur else if (cur.isBlank()) prefix else "$prefix$cur"
        inputEt.setText(updated)
        inputEt.setSelection(updated.length)
        inputEt.requestFocus()
    }

    // 1. PULSE_STRIP_10M: Bottom sheet with 4-segment progress bar + 3 quick-status chips
    private fun buildPulseStripLayout(box: LinearLayout, dark: Boolean, dp: (Int) -> Int) {
        val handle = View(this).apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(99).toFloat()
                setColor(ClaudeTheme.hairlineColor(dark))
            }
        }
        box.addView(
            handle,
            LinearLayout.LayoutParams(dp(40), dp(4)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(12)
            },
        )
        val ckIdx = YumaoPrefs.sessionCheckpointsDone(this).coerceIn(1, 4)
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        headerRow.addView(
            ClaudeTheme.makeClaudeEyebrow(this, "SESSION 45M · CHECKPOINT $ckIdx/4").apply {
                setPadding(0, 0, 0, 0)
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        headerRow.addView(
            ClaudeTheme.makePillBadge(this, dark, "${ckIdx * 10}m 节点", ClaudeTheme.signalAccent()),
        )
        box.addView(headerRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

        // 4-segment 45m progress bar (10 / 20 / 30 / 45)
        val segRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (seg in 1..4) {
            val active = seg <= ckIdx
            val bar = View(this).apply {
                background = GradientDrawable().apply {
                    cornerRadius = dp(99).toFloat()
                    setColor(if (active) ClaudeTheme.signalAccent() else ClaudeTheme.softPillColor(dark))
                }
            }
            segRow.addView(
                bar,
                LinearLayout.LayoutParams(0, dp(6), 1f).apply {
                    if (seg < 4) marginEnd = dp(5)
                },
            )
        }
        box.addView(segRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })

        box.addView(ClaudeTheme.makeClaudeSerifTitle(this, card.title, 20.5f).apply { setPadding(0, 0, 0, dp(8)) })
        box.addView(ClaudeTheme.makeClaudeBody(this, card.body, 14.5f).apply { setPadding(0, 0, 0, dp(10)) })

        val quickChips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val starters = listOf("推进顺利：" to "顺利", "卡在细节：" to "卡壳", "刚走神拉回：" to "拉回")
        starters.forEachIndexed { idx, (prefix, lbl) ->
            quickChips.addView(
                ClaudeTheme.makeGhostChip(this, dark, "+ $lbl") { injectStarterPrefix(prefix) },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < starters.lastIndex) marginEnd = dp(6)
                },
            )
        }
        box.addView(quickChips, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })

        attachOfflineStudyToggle(box, dark, dp)
        attachInputWithReadiness(box, dark, dp)
        box.addView(submitBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }

    // 2. FLASHCARD_QUIZ: Open stem + option selector rows with letter badge
    private fun buildFlashcardQuizLayout(box: LinearLayout, dark: Boolean, dp: (Int) -> Int, todaySum: DailyUsageSummary?) {
        val qObj = card.quizQuestion
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topRow.addView(
            ClaudeTheme.makeClaudeEyebrow(this, "FLASH QUIZ · 1题讲理").apply { setPadding(0, 0, 0, 0) },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        topRow.addView(ClaudeTheme.makePillBadge(this, dark, qObj?.topic ?: "突击抽查", ClaudeTheme.claudeTerracotta()))
        box.addView(topRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
        box.addView(ClaudeTheme.makeHairlineDivider(this, dark))

        box.addView(
            ClaudeTheme.makeClaudeSerifTitle(this, card.title, 20.5f).apply {
                setPadding(0, dp(12), 0, dp(8))
            },
        )
        box.addView(
            ClaudeTheme.makeClaudeBody(this, card.body, 15.5f).apply {
                setLineSpacing(dp(6).toFloat(), 1.24f)
                setPadding(0, dp(2), 0, dp(14))
            },
        )

        if (qObj != null) {
            val letters = listOf("A", "B", "C", "D", "E", "F")
            data class OptionRowViews(val letter: String, val row: LinearLayout, val badge: TextView, val text: TextView)
            val optionRows = ArrayList<OptionRowViews>()

            fun refreshOptionHighlight() {
                val sig = ClaudeTheme.signalAccent()
                optionRows.forEach { opt ->
                    val chosen = opt.letter == selectedQuizLetter
                    opt.row.background = GradientDrawable().apply {
                        cornerRadius = dp(14).toFloat()
                        if (chosen) {
                            setColor(Color.argb(if (dark) 36 else 22, Color.red(sig), Color.green(sig), Color.blue(sig)))
                            setStroke(dp(2).coerceAtLeast(2), sig)
                        } else {
                            setColor(ClaudeTheme.softPillColor(dark))
                            setStroke(dp(1).coerceAtLeast(1), ClaudeTheme.buttonBorderColor(dark))
                        }
                    }
                    opt.badge.background = GradientDrawable().apply {
                        cornerRadius = dp(8).toFloat()
                        setColor(if (chosen) sig else ClaudeTheme.cardColor(dark))
                        if (!chosen) setStroke(dp(1).coerceAtLeast(1), ClaudeTheme.buttonBorderColor(dark))
                    }
                    opt.badge.setTextColor(if (chosen) ClaudeTheme.primaryCtaInk(dark) else ClaudeTheme.inkPrimary(dark))
                    opt.text.setTextColor(ClaudeTheme.inkPrimary(dark))
                }
            }

            qObj.options.forEachIndexed { idx, optTxt ->
                val letter = letters.getOrElse(idx) { "${idx + 1}" }
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    isClickable = true
                    isFocusable = true
                    setPadding(dp(10), dp(10), dp(12), dp(10))
                }
                MotionKit.attachSpringPress(row, 0.975f)
                val badge = TextView(this).apply {
                    text = letter
                    gravity = Gravity.CENTER
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    typeface = ClaudeTheme.monoBoldTypeface()
                }
                val txtTv = ClaudeTheme.makeClaudeBody(this, optTxt, 14.5f)
                row.addView(badge, LinearLayout.LayoutParams(dp(28), dp(28)).apply { marginEnd = dp(10) })
                row.addView(txtTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                val entry = OptionRowViews(letter, row, badge, txtTv)
                optionRows.add(entry)
                row.setOnClickListener {
                    selectedQuizLetter = letter
                    refreshOptionHighlight()
                }
                box.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
            }
            refreshOptionHighlight()
        }

        attachInputWithReadiness(box, dark, dp)
        box.addView(submitBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        attachSecondaryDebateAndSnoozeRow(box, dark, dp, todaySum?.toBriefLine().orEmpty())
    }

    // 3. TICKET_REAL_TASK: Left urgency rail + defer strike dots + highlighted 2-min starter + 2x2 actions
    private fun buildTicketRealTaskLayout(box: LinearLayout, dark: Boolean, dp: (Int) -> Int) {
        val task = card.realTask ?: return
        val now = System.currentTimeMillis()
        val urgency = RealWorldTaskEngine.formatUrgencyTag(task, now)
        val critical = RealWorldTaskEngine.isThreeStrikeZombie(task) || urgency == "已超期"
        val railColor = if (critical) ClaudeTheme.errRed() else ClaudeTheme.warnAmber()

        val ticketShell = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val rail = View(this).apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(99).toFloat()
                setColor(railColor)
            }
        }
        ticketShell.addView(rail, LinearLayout.LayoutParams(dp(4), LinearLayout.LayoutParams.MATCH_PARENT).apply { marginEnd = dp(12) })

        val mainCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val headRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        headRow.addView(
            ClaudeTheme.makePillBadge(this, dark, "$urgency · ${task.dueLabel}", railColor),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT),
        )
        headRow.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        val dots = buildString {
            val capped = task.deferCount.coerceIn(0, 3)
            repeat(capped) { append("● ") }
            repeat(3 - capped) { append("○ ") }
            append("已拖${task.deferCount}次")
        }
        headRow.addView(
            TextView(this).apply {
                text = dots
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                typeface = ClaudeTheme.monoBoldTypeface()
                setTextColor(if (critical) railColor else ClaudeTheme.inkMuted(dark))
            },
        )
        mainCol.addView(headRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        mainCol.addView(ClaudeTheme.makeClaudeSerifTitle(this, task.title, 21f).apply { setPadding(0, 0, 0, dp(10)) })

        val starterCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = ClaudeTheme.softCardDrawable(this@ProactivePopupActivity, dark, 14)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            addView(ClaudeTheme.makeClaudeEyebrow(this@ProactivePopupActivity, "NEXT PHYSICAL ACTION · 2 MIN").apply { setPadding(0, 0, 0, dp(3)) })
            addView(ClaudeTheme.makeClaudeBody(this@ProactivePopupActivity, task.firstStep, 14.5f))
        }
        mainCol.addView(starterCard, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        if (RealWorldTaskEngine.isThreeStrikeZombie(task)) {
            mainCol.addView(
                ClaudeTheme.makeMutedText(this, dark, "三次拖延摊牌：要么现在做完 2 分钟起手，要么点击「战略放弃」释放脑力。", 12f)
                    .apply { setTextColor(railColor); setPadding(0, 0, 0, dp(4)) },
            )
        }
        ticketShell.addView(mainCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        box.addView(ticketShell, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })

        attachInputWithReadiness(box, dark, dp)

        box.addView(
            ClaudeTheme.makeTerracottaButton(this, "立刻做 2 分钟起手 · 15m").apply {
                setOnClickListener {
                    if (previewMode) {
                        Toast.makeText(this@ProactivePopupActivity, "预览模式：将启动 15m 起手哨", Toast.LENGTH_SHORT).show()
                        authorizedExit = true
                        finish()
                        return@setOnClickListener
                    }
                    MicroBlockService.startOrResume(this@ProactivePopupActivity, 15, "现实事：${task.title.take(16)}")
                    YumaoDb.get(this@ProactivePopupActivity).saveMemory(
                        kind = "fragment",
                        title = "启动现实事务：${task.title.take(24)}",
                        content = inputEt.text.toString().trim().ifBlank { task.firstStep },
                    )
                    RefreezeAlarmReceiver.scheduleNextProactivePopup(this@ProactivePopupActivity)
                    markAccountabilityFulfilled()
                    Toast.makeText(this@ProactivePopupActivity, "已启动 15m 专注：先做「${task.firstStep.take(18)}」", Toast.LENGTH_LONG).show()
                    authorizedExit = true
                    finish()
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
        )

        val rowTop = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        rowTop.addView(
            ClaudeTheme.makeStoneButton(this, dark, "已办完销账").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setOnClickListener {
                    val note = inputEt.text.toString().trim()
                    if (note.length < 6) {
                        showErrorFeedback("请至少写 6 字完成实证（如“已缴清电费120元”或“已打包病历”）再销账。")
                        return@setOnClickListener
                    }
                    if (previewMode) {
                        Toast.makeText(this@ProactivePopupActivity, "预览模式：实证校验通过", Toast.LENGTH_SHORT).show()
                        authorizedExit = true
                        finish()
                        return@setOnClickListener
                    }
                    YumaoDb.get(this@ProactivePopupActivity).completeRealWorldTask(task.id, note)
                    markAccountabilityFulfilled()
                    RefreezeAlarmReceiver.scheduleNextProactivePopup(this@ProactivePopupActivity)
                    Toast.makeText(this@ProactivePopupActivity, "已销账现实事务", Toast.LENGTH_SHORT).show()
                    authorizedExit = true
                    finish()
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) },
        )
        rowTop.addView(
            ClaudeTheme.makeStoneButton(this, dark, "明确改期").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setOnClickListener {
                    if (previewMode) {
                        Toast.makeText(this@ProactivePopupActivity, "预览模式：将顺延至明早/4小时后", Toast.LENGTH_SHORT).show()
                        authorizedExit = true
                        finish()
                        return@setOnClickListener
                    }
                    val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply {
                        timeInMillis = System.currentTimeMillis()
                    }
                    val nextDueMs: Long
                    val nextLabel: String
                    if (cal.get(Calendar.HOUR_OF_DAY) >= 19) {
                        cal.add(Calendar.DAY_OF_MONTH, 1)
                        cal.set(Calendar.HOUR_OF_DAY, 9)
                        cal.set(Calendar.MINUTE, 0)
                        cal.set(Calendar.SECOND, 0)
                        cal.set(Calendar.MILLISECOND, 0)
                        nextDueMs = cal.timeInMillis
                        nextLabel = "明早 09:00"
                    } else {
                        nextDueMs = System.currentTimeMillis() + 4 * 3600_000L
                        cal.timeInMillis = nextDueMs
                        nextLabel = "今天 %02d:%02d".format(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
                    }
                    YumaoDb.get(this@ProactivePopupActivity).deferRealWorldTask(
                        task.id,
                        nextDueMs,
                        nextLabel,
                        inputEt.text.toString().trim().ifBlank { "弹窗明确改期" },
                    )
                    markAccountabilityFulfilled()
                    RefreezeAlarmReceiver.scheduleNextProactivePopup(this@ProactivePopupActivity)
                    Toast.makeText(this@ProactivePopupActivity, "已明确改期至 $nextLabel", Toast.LENGTH_SHORT).show()
                    authorizedExit = true
                    finish()
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        box.addView(rowTop, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })

        val rowBottom = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        rowBottom.addView(
            ClaudeTheme.makeStoneButton(this, dark, "战略放弃").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setOnClickListener {
                    if (previewMode) {
                        Toast.makeText(this@ProactivePopupActivity, "预览模式：战略放弃", Toast.LENGTH_SHORT).show()
                        authorizedExit = true
                        finish()
                        return@setOnClickListener
                    }
                    YumaoDb.get(this@ProactivePopupActivity).dropRealWorldTask(task.id, "弹窗主动止损放弃")
                    markAccountabilityFulfilled()
                    RefreezeAlarmReceiver.scheduleNextProactivePopup(this@ProactivePopupActivity)
                    Toast.makeText(this@ProactivePopupActivity, "已战略放弃，释放工作记忆", Toast.LENGTH_SHORT).show()
                    authorizedExit = true
                    finish()
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) },
        )
        rowBottom.addView(
            ClaudeTheme.makeStoneButton(
                this,
                dark,
                if (YumaoPrefs.todaySnoozeCount(this) < AccountabilityEscalator.FREE_SNOOZE_DAILY_CAP) "急事延后 20m"
                else "超额延后 (-${AccountabilityEscalator.EXTRA_SNOOZE_PENALTY_MIN}m)",
            ).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setOnClickListener { handleSnoozeClick() }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        box.addView(rowBottom)
    }

    // 4. DASHBOARD_USAGE_MIRROR: Clean 2x2 real-time telemetry grid + 1 punchy mirror question
    private fun buildDashboardUsageLayout(
        box: LinearLayout,
        dark: Boolean,
        dp: (Int) -> Int,
        todaySum: DailyUsageSummary?,
        targetMin: Int,
    ) {
        box.addView(ClaudeTheme.makeClaudeEyebrow(this, "TELEMETRY MIRROR · 用时审计").apply { setPadding(0, 0, 0, dp(4)) })
        box.addView(ClaudeTheme.makeClaudeSerifTitle(this, card.title, 21f).apply { setPadding(0, 0, 0, dp(10)) })

        val coreMin = todaySum?.coreInvestedMin ?: 0
        val greyMin = todaySum?.effectiveGreyZoneMin ?: 0
        val entMin = todaySum?.entertainmentMin ?: 0
        val unlocks = todaySum?.unlockCount ?: 0
        val longest = todaySum?.longestStudyBlockMin ?: 0
        val bankMin = YumaoPrefs.breakBankBalanceMin(this)

        fun makeMetricTile(label: String, mainVal: String, color: Int): LinearLayout =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = ClaudeTheme.softCardDrawable(this@ProactivePopupActivity, dark, 14)
                setPadding(dp(12), dp(10), dp(12), dp(10))
                addView(ClaudeTheme.makeMutedText(this@ProactivePopupActivity, dark, label, 11.5f))
                addView(
                    TextView(this@ProactivePopupActivity).apply {
                        text = mainVal
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                        typeface = ClaudeTheme.monoBoldTypeface()
                        setTextColor(color)
                        setPadding(0, dp(3), 0, 0)
                    },
                )
            }

        val gridTop = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        gridTop.addView(
            makeMetricTile("正事 + AI", "${coreMin}m / ${targetMin}m", ClaudeTheme.signalAccent()),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) },
        )
        gridTop.addView(
            makeMetricTile("灰区漏电", "${greyMin}m", if (greyMin >= 25) ClaudeTheme.warnAmber() else ClaudeTheme.inkPrimary(dark)),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        box.addView(gridTop, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

        val gridBottom = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        gridBottom.addView(
            makeMetricTile("纯娱乐 · 存款", "${entMin}m · ${bankMin}m", if (entMin > 0) ClaudeTheme.errRed() else ClaudeTheme.inkPrimary(dark)),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) },
        )
        gridBottom.addView(
            makeMetricTile("解锁 · 最长块", "${unlocks}次 · ${longest}m", ClaudeTheme.inkPrimary(dark)),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        box.addView(gridBottom, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

        val mirrorPrompt = if (todaySum != null) {
            "对照以上实测数字：刚才这 1 小时注意力到底流向了哪里？接下来 15m 怎么扭转？"
        } else {
            card.body
        }
        box.addView(ClaudeTheme.makeClaudeBody(this, mirrorPrompt, 14.5f).apply { setPadding(dp(2), 0, dp(2), dp(6)) })

        attachOfflineStudyToggle(box, dark, dp)
        attachInputWithReadiness(box, dark, dp)
        box.addView(submitBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        attachSecondaryDebateAndSnoozeRow(box, dark, dp, todaySum?.toBriefLine().orEmpty())
    }

    // 5. EDITORIAL_DEBATE: Vertical 3dp accent quote rail + 3 logic starter chips
    private fun buildEditorialDebateLayout(box: LinearLayout, dark: Boolean, dp: (Int) -> Int, todaySum: DailyUsageSummary?) {
        box.addView(ClaudeTheme.makeClaudeEyebrow(this, "SOCRATIC DEBATE · 反例拆解").apply { setPadding(0, 0, 0, dp(4)) })
        box.addView(ClaudeTheme.makeClaudeSerifTitle(this, card.title, 22f).apply { setPadding(0, 0, 0, dp(12)) })

        val quoteBlock = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val bar = View(this).apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(99).toFloat()
                setColor(ClaudeTheme.claudeTerracotta())
            }
        }
        quoteBlock.addView(bar, LinearLayout.LayoutParams(dp(3), LinearLayout.LayoutParams.MATCH_PARENT).apply { marginEnd = dp(12) })
        quoteBlock.addView(
            ClaudeTheme.makeClaudeBody(this, card.body, 15f).apply {
                setLineSpacing(dp(5).toFloat(), 1.24f)
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        box.addView(quoteBlock, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })

        val chipRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val starters = listOf("如果把前提改为…" to "改前提", "最容易踩的坑是…" to "踩坑点", "回到原始定义…" to "查定义")
        starters.forEachIndexed { idx, (prefix, lbl) ->
            chipRow.addView(
                ClaudeTheme.makeGhostChip(this, dark, "+ $lbl") { injectStarterPrefix(prefix) },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < starters.lastIndex) marginEnd = dp(6)
                },
            )
        }
        box.addView(chipRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })

        attachInputWithReadiness(box, dark, dp)
        box.addView(submitBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        attachSecondaryDebateAndSnoozeRow(box, dark, dp, todaySum?.toBriefLine().orEmpty())
    }

    // 6. ANCHOR_SCHEDULE_RADAR: Dual-column campaign strip + category chips (Radar) / 20m launch CTA (Schedule)
    private fun buildAnchorScheduleRadarLayout(
        box: LinearLayout,
        dark: Boolean,
        dp: (Int) -> Int,
        campaign: CampaignRow,
        openFragCount: Int,
        todaySum: DailyUsageSummary?,
    ) {
        val isSchedule = card.kind == ProactiveCardKind.SCHEDULE_COMMIT
        box.addView(
            ClaudeTheme.makeClaudeEyebrow(
                this,
                if (isSchedule) "MICRO SCHEDULE · 微排程锁定" else "RADAR 72H · 盲区防爆雷",
            ).apply { setPadding(0, 0, 0, dp(4)) },
        )
        box.addView(ClaudeTheme.makeClaudeSerifTitle(this, card.title, 21f).apply { setPadding(0, 0, 0, dp(10)) })

        val strip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = ClaudeTheme.softCardDrawable(this@ProactivePopupActivity, dark, 14)
            setPadding(dp(12), dp(9), dp(12), dp(9))
        }
        strip.addView(
            ClaudeTheme.makeMutedText(this, dark, "${campaign.name} · ${campaign.doneUnits}/${campaign.targetUnits}${campaign.unitLabel}", 12f),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        strip.addView(
            TextView(this).apply {
                text = if (isSchedule) (campaign.nearestDeadline.take(12).ifBlank { "聚焦微块" }) else "积压碎片 $openFragCount 条"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = ClaudeTheme.monoBoldTypeface()
                setTextColor(ClaudeTheme.signalAccent())
            },
        )
        box.addView(strip, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

        box.addView(ClaudeTheme.makeClaudeBody(this, card.body, 14.5f).apply { setPadding(dp(2), 0, dp(2), dp(8)) })

        if (isSchedule) {
            rubricDarkFlag = dark
            val bar = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            rubricBarRow = bar
            box.addView(bar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })

            val pWarn = TextView(this).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setTextColor(Color.parseColor("#B45309"))
                setPadding(dp(4), dp(2), dp(4), dp(6))
                visibility = View.GONE
            }
            paceWarnTv = pWarn
            box.addView(pWarn)

            val scafRow1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val scafA = listOf(
                StructuredDebateJudgeEngine.standardScheduleTemplate() to "套用标准格式",
                "验收：红笔标错因并拍照" to "+ 红笔标错因拍照",
                "验收：拍完成页码核验" to "+ 拍完成页码",
            )
            scafA.forEachIndexed { idx, (snippet, lbl) ->
                val isTpl = idx == 0
                scafRow1.addView(
                    ClaudeTheme.makeGhostChip(this, dark, lbl) { appendGuidedSnippet(snippet, templateMode = isTpl) },
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (idx < scafA.lastIndex) marginEnd = dp(5)
                    },
                )
            }
            box.addView(scafRow1, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(5) })

            val scafRow2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val scafB = listOf(
                "防打断：手机扣桌开专注锁" to "+ 防手机扣桌",
                "防打断：若犯困起身喝水站2m" to "+ 防困倦喝水",
                "防打断：先做完20m再领3m" to "+ 先干20m领3m",
            )
            scafB.forEachIndexed { idx, (snippet, lbl) ->
                scafRow2.addView(
                    ClaudeTheme.makeGhostChip(this, dark, lbl) { appendGuidedSnippet(snippet) },
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (idx < scafB.lastIndex) marginEnd = dp(5)
                    },
                )
            }
            box.addView(scafRow2, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
            refreshLiveScheduleRubric("", dark)
        } else {
            val cats = listOf("考务报名：" to "考务/准考证", "求职投递/回复：" to "求职/面试", "父母就医/缴费：" to "家人/缴费", "家务买菜/做饭：" to "买菜/家务")
            val r1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val r2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            cats.forEachIndexed { idx, (prefix, lbl) ->
                val targetRow = if (idx < 2) r1 else r2
                targetRow.addView(
                    ClaudeTheme.makeGhostChip(this, dark, "+ $lbl") { injectStarterPrefix(prefix) },
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (idx % 2 == 0) marginEnd = dp(6)
                    },
                )
            }
            box.addView(r1, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
            box.addView(r2, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
        }

        attachInputWithReadiness(box, dark, dp)

        if (isSchedule) {
            box.addView(
                ClaudeTheme.makeTerracottaButton(this, "提交并启动 20m 专注").apply {
                    setOnClickListener {
                        handleSubmit(inputEt, todaySum?.toBriefLine().orEmpty(), launchMicroAfter = true)
                    }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
            )
            box.addView(
                ClaudeTheme.makeStoneButton(this, dark, "仅提交微排程").apply {
                    setOnClickListener {
                        handleSubmit(inputEt, todaySum?.toBriefLine().orEmpty(), launchMicroAfter = false)
                    }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
            )
        } else {
            box.addView(submitBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        }
        attachSecondaryDebateAndSnoozeRow(box, dark, dp, todaySum?.toBriefLine().orEmpty())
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
                EntertainmentFreezeController.freezeBlacklist(this, "popup_escape_streak_${outcome.nextStreak}")
            }
            YumaoDb.get(this).saveMemory(
                kind = "system_audit",
                title = "⚠️ ${outcome.tier.label} (${card.title})",
                content = outcome.bannerMessage,
            )
            val elapsedSec = ((System.currentTimeMillis() - openedAtWallMs) / 1000L).toInt().coerceAtLeast(1)
            YumaoDb.get(this).logDispatchEvent(
                channel = "cognitive_popup",
                target = card.title,
                outcome = if (outcome.breakBankPenaltyMin > 0) DispatchOutcome.PENALIZED else DispatchOutcome.ESCAPED,
                durationSec = elapsedSec,
                bankDeltaMin = -outcome.breakBankPenaltyMin,
                verdictText = outcome.bannerMessage,
            )
            if (escalationStageLevel >= 1) {
                // V16.0.0 封堵 S1/S2/S3 划走绕过：强接管阶段未核销前划入后台，立刻标记待核销并在 360ms 后拉回时之轮圣殿
                YumaoPrefs.setMandatoryTakeoverPending(this, true)
                val appCtx = applicationContext ?: this
                val stage = escalationStageLevel
                val cardTitle = card.title
                window?.decorView?.postDelayed({
                    if (!YumaoPrefs.mandatoryTakeoverPending(appCtx)) return@postDelayed
                    if (io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService.ownUiResumed || FocusSanctuaryActivity.isShowing) return@postDelayed
                    FocusSanctuaryActivity.launchMandatoryTakeover(
                        context = appCtx,
                        stageLevel = stage,
                        reason = "S$stage 主动接管待解除（$cardTitle）：不可直接划走，点圆盘中心直接开跑 10m",
                    )
                }, 360L)
            }
            RefreezeAlarmReceiver.scheduleNextProactivePopup(this, overrideDelayMin = outcome.retryDelayMin)
        }
    }

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (previewMode) {
            authorizedExit = true
            finish()
            return
        }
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
                if (!previewMode) YumaoDb.get(this).recordQuizAttempt(qObj.id, false)
                showErrorFeedback("选项不对（答案应为 ${qObj.answer}）：请看完解析「${qObj.analysis}」，重新用大白话写出防踩坑理由再提交。")
                return
            }
            if (!previewMode) YumaoDb.get(this).recordQuizAttempt(qObj.id, true)
        }

        val answer = inputEt.text.toString().trim()
        if (card.kind == ProactiveCardKind.CHECKPOINT_10M) {
            val check = AntiFluffValidator.validate(
                rawInput = answer,
                minChars = card.minChars,
                todayCoreMin = todaySummaryCache?.coreInvestedMin,
                todayDistractionMin = todaySummaryCache?.let { it.effectiveGreyZoneMin + it.entertainmentMin },
                offlineStudyDeclared = offlineStudyDeclared,
            )
            if (!check.passed) {
                showErrorFeedback(check.reason)
                return
            }
            if (previewMode) {
                Toast.makeText(this, "✓ 预览校验通过（未记入正式记录）", Toast.LENGTH_SHORT).show()
                authorizedExit = true
                finish()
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
            markAccountabilityFulfilled()
            Toast.makeText(this, "✓ 第 $ckIdx 个 10m 打点过关，继续专注下一段！", Toast.LENGTH_SHORT).show()
            authorizedExit = true
            finish()
            return
        }

        if (previewMode) {
            val local = AntiFluffValidator.validate(
                rawInput = answer,
                minChars = card.minChars,
                todayCoreMin = todaySummaryCache?.coreInvestedMin,
                todayDistractionMin = todaySummaryCache?.let { it.effectiveGreyZoneMin + it.entertainmentMin },
                offlineStudyDeclared = offlineStudyDeclared,
            )
            if (!local.passed) {
                showErrorFeedback(local.reason)
                return
            }
            Toast.makeText(this, "✓ 预览校验通过（未写入正式账本）", Toast.LENGTH_SHORT).show()
            authorizedExit = true
            finish()
            return
        }

        submitting = true
        submitBtn.isEnabled = false
        submitBtn.text = "裁判核验中…"
        debateAttemptRound++

        YumaoApiAgent.gradePopupSubmissionGuided(
            context = this,
            cardTitle = card.title,
            cardPrompt = card.body + "\n（参考用时：$usageLine）",
            userAnswer = answer,
            minChars = card.minChars,
            commitScheduleStep = (card.kind == ProactiveCardKind.SCHEDULE_COMMIT),
            offlineStudyDeclared = offlineStudyDeclared,
            isScheduleCard = (card.kind == ProactiveCardKind.SCHEDULE_COMMIT),
            attemptRound = debateAttemptRound,
            lockedSlotIds = lockedSlotIds.toSet(),
            previousScore = lastJudgeScore,
        ) { verdict ->
            main.post {
                submitting = false
                submitBtn.isEnabled = true
                submitBtn.text = "提交验收"
                lockedSlotIds.addAll(verdict.lockedPassedSlotIds)
                lastJudgeScore = maxOf(lastJudgeScore, verdict.score)
                if (!verdict.passed) {
                    val feedback = verdict.summaryLine + "\n\n👉 补全指引：" + verdict.nextStepGuide
                    showErrorFeedback(feedback)
                    renderDynamicPatchChips(verdict.quickPatchChips, ClaudeTheme.isDark(this@ProactivePopupActivity))
                    if (card.kind == ProactiveCardKind.SCHEDULE_COMMIT) {
                        refreshLiveScheduleRubric(answer, rubricDarkFlag)
                    }
                } else {
                    renderDynamicPatchChips(emptyList(), false)
                    if (launchMicroAfter) {
                        val promisedTarget = verdict.targetSummary.ifBlank { answer.take(24) }
                        YumaoPrefs.setPinnedFocusAnchor12(this@ProactivePopupActivity, promisedTarget.take(12))
                        MicroBlockService.startOrResume(this@ProactivePopupActivity, 20, promisedTarget)
                        RefreezeAlarmReceiver.scheduleStillWorkingCheckAlarm(
                            this@ProactivePopupActivity,
                            promisedTarget.take(12),
                            System.currentTimeMillis(),
                        )
                    }
                    markAccountabilityFulfilled()
                    RefreezeAlarmReceiver.scheduleNextProactivePopup(this@ProactivePopupActivity)
                    Toast.makeText(this@ProactivePopupActivity, verdict.summaryLine, Toast.LENGTH_LONG).show()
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
        rejectCount++
        val guidance = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TieredVerificationEngine.evaluateRejection(
            consecutiveRejects = rejectCount,
            rawText = inputEt.text?.toString().orEmpty(),
            rawReason = msg,
        )
        feedbackTv.visibility = View.VISIBLE
        feedbackTv.setTextColor(android.graphics.Color.parseColor("#B45309"))
        feedbackTv.background = android.graphics.drawable.GradientDrawable().apply {
            cornerRadius = ClaudeTheme.dp(this@ProactivePopupActivity, 14).toFloat()
            setColor(android.graphics.Color.parseColor("#FFF7E8"))
        }
        feedbackTv.setPadding(
            ClaudeTheme.dp(this, 12),
            ClaudeTheme.dp(this, 10),
            ClaudeTheme.dp(this, 12),
            ClaudeTheme.dp(this, 10),
        )
        feedbackTv.text = "${guidance.gentleMessage}\n\n点此填入参考句：${guidance.copyableTemplate}"
        feedbackTv.setOnClickListener {
            inputEt.setText(guidance.copyableTemplate)
            inputEt.setSelection(guidance.copyableTemplate.length)
            Toast.makeText(this, "已填入参考句，按真实情况改几个字即可", Toast.LENGTH_SHORT).show()
        }
        MotionKit.shakeError(feedbackTv)
        if (guidance.fallbackUnlocked) {
            debateBtnRef?.let { btn ->
                btn.text = "阶梯快通（勾选 + 1句）"
                btn.setOnClickListener { showTieredFallbackSheet(guidance) }
                MotionKit.startPulseBreath(btn, minAlpha = 0.80f, periodMs = 1800L)
            }
        }
    }

    private fun showTieredFallbackSheet(guidance: io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TieredVerdictGuidance) {
        ClaudeTheme.makeBottomSheetDialog(
            this,
            title = "阶梯快通 · 防卡死通道",
            subtitle = "已连续卡住 ${guidance.consecutiveRejects} 次。勾选至少 2 项并留 1 句简述即可过关。",
        ) { col, dialog ->
            val checks = guidance.fallbackChecklist.map { label ->
                android.widget.CheckBox(this).apply {
                    text = label
                    setTextColor(ClaudeTheme.inkPrimary(false))
                    textSize = 14f
                    setPadding(
                        ClaudeTheme.dp(this@ProactivePopupActivity, 6),
                        ClaudeTheme.dp(this@ProactivePopupActivity, 8),
                        ClaudeTheme.dp(this@ProactivePopupActivity, 6),
                        ClaudeTheme.dp(this@ProactivePopupActivity, 8),
                    )
                    col.addView(this)
                }
            }
            val noteEt = ClaudeTheme.makeEditText(this, false, "1 句简短说明（如：准备先做第 1 题）").apply {
                setText(inputEt.text?.toString()?.take(40).orEmpty())
            }
            col.addView(noteEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = ClaudeTheme.dp(this@ProactivePopupActivity, 8)
                bottomMargin = ClaudeTheme.dp(this@ProactivePopupActivity, 12)
            })
            col.addView(ClaudeTheme.makeTerracottaButton(this, "确认通过并进入专注").apply {
                setOnClickListener {
                    val checkedCnt = checks.count { it.isChecked }
                    val note = noteEt.text?.toString().orEmpty().trim()
                    if (io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TieredVerificationEngine.canPassViaTieredFallback(
                            fallbackUnlocked = true,
                            checkedCount = checkedCnt,
                            hasShortNoteOrPhoto = note.length >= 2,
                        )
                    ) {
                        val app = applicationContext ?: this@ProactivePopupActivity
                        YumaoDb.persistAsync {
                            runCatching {
                                YumaoDb.get(app).saveMemory(
                                    kind = "verification_fallback",
                                    title = "阶梯快通完成",
                                    content = "勾选 $checkedCnt 项 · $note",
                                )
                            }
                        }
                        YumaoPrefs.setUnansweredPopupStreak(app, 0)
                        dialog.dismiss()
                        Toast.makeText(this@ProactivePopupActivity, "已通过阶梯快通，直接开跑吧", Toast.LENGTH_SHORT).show()
                        authorizedExit = true
                        finish()
                    } else {
                        Toast.makeText(this@ProactivePopupActivity, "请至少勾选 2 项并写 2 个字以上的简述", Toast.LENGTH_SHORT).show()
                    }
                }
            })
            col.addView(ClaudeTheme.makeStoneButton(this, false, "卡壳了？切 Gemini 语音理清").apply {
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = ClaudeTheme.dp(this@ProactivePopupActivity, 8)
                }
                setOnClickListener {
                    dialog.dismiss()
                    launchGeminiDebate("卡壳求助：请用 2 句短话帮我理清下一步最小物理动作。")
                }
            })
        }.show()
    }

    companion object {
        const val EXTRA_FORCE_KIND = "force_kind"
        const val EXTRA_TRIGGER_REASON = "trigger_reason"
        const val EXTRA_PREVIEW_MODE = "preview_mode"
        const val EXTRA_RESCUE_MODE = "rescue_mode"
        const val EXTRA_ESCALATION_STAGE = "escalation_stage"
        const val EXTRA_CUSTOM_BADGE = "custom_badge"
        const val EXTRA_CUSTOM_TITLE = "custom_title"
        const val EXTRA_CUSTOM_BODY = "custom_body"
    }
}
