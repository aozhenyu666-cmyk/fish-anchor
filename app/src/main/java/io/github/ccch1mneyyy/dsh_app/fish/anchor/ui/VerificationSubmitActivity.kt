package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ThinkingPractice

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.R
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ActiveBackpressureEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AdversarialProbe
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AntiFluffValidator
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ChallengeCodeStatus
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ChallengeTaintEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchOutcome
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DualJudgeRouletteEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EnergyAndBreakpointEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FsrsCognitiveAsset
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiReceiptValidationResult
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiTriggerScenario
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GymAttemptCategory
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HardVerificationEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LedgerCategory
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LedgerEntryType
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MemoryAssetKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.OneBoxVerificationInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.OneBoxVerificationResult
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PlanSliceRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PorcelainTokens
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProofOfThoughtVerifierEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.QuizSprintVerificationEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryEnforcementMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.Stage1EntryInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.Stage2Verdict
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.StarNode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.StarNodeStatus
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.StrictEnforcementEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TaskBreakpointSnapshot
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedFsrsMemoryEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.VerificationUpgradeEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.VerifyFailureVerdict
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.VerifyStage
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.VerifyTaskTemplate
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.VisualProofQualityResult
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.WindowOverlayGuard
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorLiveSignalSensor
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.GeminiLiveProbe
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.LifeLedgerExporter
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.MediaReadAccess
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.MicroBlockService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.RefreezeAlarmReceiver
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ScreenshotHandoffHelper
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TelemetryBlackbox
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoApiAgent
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoVoiceSpeaker
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.Calendar
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.Executors

/**
 * V26.9.0 4-Step Paged Hard Verification Wizard:
 * Step 0 (选通道) -> Step 1 (交实据) -> Step 2 (冷裁判) -> Step 3 (协同/止损).
 * Replaces the single overcrowded 2064-line vertical scroll page with animated step transitions,
 * Android 14/15 Photo Picker + partial media support, and 3-tier cold referee cascade.
 */
class VerificationSubmitActivity : Activity() {
    private var appliedThemeSig = ""
    private var pickedUri: Uri? = null
    private var pickedSha256: String = ""
    private var pickedAHash: String = ""
    private var pickedModifiedWallMs: Long = 0L
    private var pickedVisualQuality: VisualProofQualityResult? = null
    private var pendingCameraUri: Uri? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var selectedCategory: LedgerCategory = LedgerCategory.STUDY
    private var selectedStarId: String = ""
    private var promptSeed: Int = 0
    private var verifiedTodayCount: Int = 0
    private var activeSliceProofSpec: String = ""
    private var taskTemplate: VerifyTaskTemplate = VerifyTaskTemplate.QUIZ_PAPER
    private var lastRejectedBodyText: String = ""
    private var dsRejectCount: Int = 0
    private var geminiVerifiedReceipt: GeminiReceiptValidationResult? = null
    private var submittingAsync: Boolean = false
    private var pickingImageAsync: Boolean = false
    private var currentHandwrittenNonce: String = ""
    private var currentVerifyStage: VerifyStage = VerifyStage.STAGE1_ARTIFACT
    private var currentProbe: AdversarialProbe? = null
    private var rubricRetries = 0
    private var stage2StartWallMs: Long = 0L
    private var stage2ElapsedSec: Int = 0
    private var usedScaffoldInSession: Boolean = false
    private var lastSubmittedBodyClean: String = ""
    private var backpressureStartWallMs: Long = System.currentTimeMillis()
    private var backpressureDebtTicksDeducted: Int = 0
    private var lastSpokenBackpressureStage: Int = 0
    private var lastStage2TimerRender: String = ""
    private var lastBackpressureBannerRender: String = ""
    private var voiceTargetIsStage2: Boolean = false
    private var currentStepIndex: Int = 0

    private val bgExec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "YumaoVerifyBg").apply { isDaemon = true }
    }
    private val starViews = ArrayList<Pair<String, TextView>>()
    private val catViews = ArrayList<Pair<LedgerCategory, TextView>>()
    private val stepChipViews = ArrayList<TextView>()
    private val stepPages = ArrayList<LinearLayout>()
    private lateinit var wizardScroll: ScrollView
    private lateinit var stepFrame: FrameLayout
    private lateinit var prevStepBtn: TextView
    private lateinit var nextStepBtn: TextView

    private lateinit var latch1Tv: TextView
    private lateinit var latch2Tv: TextView
    private lateinit var latch3Tv: TextView
    private lateinit var bodyEt: NoPasteEditText
    private lateinit var breakpointEt: NoPasteEditText
    private lateinit var auditCol: LinearLayout
    private lateinit var auditEt: NoPasteEditText
    private lateinit var stage2Box: LinearLayout
    private lateinit var stage2TitleTv: TextView
    private lateinit var stage2RouteBadgeTv: TextView
    private lateinit var stage2QuestionTv: TextView
    private lateinit var stage2TimerTv: TextView
    private lateinit var stage2Et: NoPasteEditText
    private lateinit var stage2FeedbackTv: TextView
    private lateinit var stage2OfflineRescueBox: LinearLayout
    private lateinit var stage2SubmitBtn: TextView
    private lateinit var scaffoldBox: LinearLayout
    private lateinit var scaffoldHintTv: TextView
    private lateinit var scaffoldChoicesCol: LinearLayout
    private lateinit var scaffoldNextBtn: TextView
    private lateinit var backpressureBannerTv: TextView
    private lateinit var backpressureBinaryRow: LinearLayout
    private lateinit var backpressureLiveBtn: TextView
    private lateinit var primarySubmitBtn: TextView
    private lateinit var previewIv: ImageView
    private lateinit var picInfoTv: TextView
    private lateinit var step1FeedbackTv: TextView
    private lateinit var step3FeedbackTv: TextView
    private lateinit var honestStopBtn: View
    private lateinit var stampBadge: TextView

    private var boundFocusId = ""
    private var boundChallenge = ""
    private var committed = false
    private fun practiceScope() = ThinkingPractice.key("verify", boundFocusId, boundChallenge, activeSliceProofSpec)
    private var snapshotLastWall = 0L

    private val stage2AndBackpressureTicker = object : Runnable {
        override fun run() {
            if (isDestroyed || isFinishing) return
            val now = System.currentTimeMillis()
            if (currentVerifyStage == VerifyStage.STAGE2_ADVERSARIAL_PROBE || currentVerifyStage == VerifyStage.FRESH_VARIANT_RETEST) {
                stage2ElapsedSec = ((now - stage2StartWallMs) / 1000L).toInt().coerceAtLeast(0)
                val minThink = (currentProbe?.minThinkSec ?: ProofOfThoughtVerifierEngine.MIN_STAGE2_THINK_SEC)
                val nextTimerText = if (stage2ElapsedSec < minThink) {
                    "已沉思 ${stage2ElapsedSec}s / 须满 ${minThink}s 交卷"
                } else {
                    "已沉思 ${stage2ElapsedSec}s · 已达标可交卷（禁粘贴）"
                }
                if (nextTimerText != lastStage2TimerRender) {
                    lastStage2TimerRender = nextTimerText
                    if (::stage2TimerTv.isInitialized) {
                        stage2TimerTv.text = nextTimerText
                        stage2TimerTv.setTextColor(if (stage2ElapsedSec < minThink) ClaudeTheme.warnAmber() else ClaudeTheme.signalAccent())
                    }
                    if (::stage2SubmitBtn.isInitialized) {
                        stage2SubmitBtn.text = if (stage2ElapsedSec < minThink) {
                            "沉思推演中 (${minThink - stage2ElapsedSec}s)…"
                        } else {
                            "提交冷裁判证明"
                        }
                    }
                }
            }
            if (!::bodyEt.isInitialized || submittingAsync || committed) {
                backpressureStartWallMs = now
                mainHandler.postDelayed(this, 1000L)
                return
            }
            val stallSec = ((now - backpressureStartWallMs) / 1000L).toInt().coerceAtLeast(0)
            val mandatory = YumaoPrefs.pendingVerifyRequired(this@VerificationSubmitActivity) ||
                YumaoPrefs.sanctuaryMode(this@VerificationSubmitActivity) == SanctuaryEnforcementMode.STRICT_PORTAL
            val bp = ActiveBackpressureEngine.evaluateStall(
                stallSec = stallSec,
                alreadyDeductedDebtTicks = backpressureDebtTicksDeducted,
                currentBankMin = YumaoPrefs.breakBankBalanceMin(this@VerificationSubmitActivity),
                isMandatoryContext = mandatory,
            )
            if (bp.bankDebtDeltaMin < 0) {
                backpressureDebtTicksDeducted = bp.totalDebtTicksNow
                YumaoPrefs.applyBackpressureDebtMinutes(this@VerificationSubmitActivity, bp.bankDebtDeltaMin)
                YumaoVoiceSpeaker.triggerAlertFeedback(this@VerificationSubmitActivity, longArrayOf(0L, 180L, 90L, 180L), toneLevel = 2)
            }
            if (::backpressureBannerTv.isInitialized && stallSec >= ActiveBackpressureEngine.STAGE1_ZERO_TYPING_SEC) {
                if (lastBackpressureBannerRender != bp.statusBanner) {
                    lastBackpressureBannerRender = bp.statusBanner
                    backpressureBannerTv.visibility = View.VISIBLE
                    backpressureBannerTv.text = bp.statusBanner
                }
            }
            if (::backpressureBinaryRow.isInitialized && bp.collapseTypingToBinaryVoice) {
                backpressureBinaryRow.visibility = View.VISIBLE
            }
            if (::backpressureLiveBtn.isInitialized) {
                backpressureLiveBtn.visibility = if (bp.showGeminiLiveRescueBtn) View.VISIBLE else View.GONE
            }
            if (bp.stage.level > lastSpokenBackpressureStage && bp.speakPromptAloud) {
                lastSpokenBackpressureStage = bp.stage.level
                val spoken = if (currentProbe != null) {
                    "已卡住${stallSec}秒，先听题：${currentProbe!!.question.take(80)}。直接点麦克风说一句大白话。"
                } else {
                    "已卡住${stallSec}秒，别硬憋长字，点二选一或直接按麦克风说一句你刚才做了什么。"
                }
                YumaoVoiceSpeaker.speakPrivateHeadsetCoach(this@VerificationSubmitActivity, spoken, forceSpeakerIfStrict = true)
            }
            mainHandler.postDelayed(this, 1_000L)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_PENDING_CAMERA_URI, pendingCameraUri?.toString().orEmpty())
        outState.putInt(KEY_STEP_INDEX, currentStepIndex)
        outState.putString(KEY_BOUND_CHALLENGE, boundChallenge)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedInstanceState?.let {
            val rawUri = it.getString(KEY_PENDING_CAMERA_URI).orEmpty()
            if (rawUri.isNotEmpty()) pendingCameraUri = Uri.parse(rawUri)
            currentStepIndex = it.getInt(KEY_STEP_INDEX, 0).coerceIn(0, 3)
            boundChallenge = it.getString(KEY_BOUND_CHALLENGE).orEmpty()
        }
        ClaudeTheme.isDark(this)
        appliedThemeSig = ClaudeTheme.activeThemeSignature(this)
        ClaudeTheme.applyLightStatusBar(this, "#F5F6F8", true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        promptSeed = (System.currentTimeMillis() / 1000L).toInt()

        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        wizardScroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#F6F3EC"))
            isFillViewport = true
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(24))
        }

        // Top Bar
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(10))
        }
        topBar.addView(
            ClaudeTheme.makeGhostChip(this, false, "返回") { handleBackAttempt() },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(10)
            },
        )
        topBar.addView(
            ClaudeTheme.makeDisplayTitle(this, false, "硬验收向导", 19.5f),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        topBar.addView(ClaudeTheme.makeCeramicIconWell(this, R.drawable.ic_v10_verify, ClaudeTheme.signalAccent()))
        root.addView(topBar)

        setContentView(android.widget.ProgressBar(this))
        val activeSliceId = YumaoPrefs.activeFocusSliceId(this)
        boundFocusId = activeSliceId
        bgExec.execute {
            runCatching {
                val store = YumaoDb.get(applicationContext)
                val nodes = store.listStarNodes().filter { it.ringLayer >= 1 }
                val wall = store.lastVerificationWallMs()
                val questions = store.listOpenProactiveQuestions(3).map { it.questionText }
                val slice = store.listTodaySlices().firstOrNull { it.id == activeSliceId && it.status == "open" }
                val count = store.countTodayVerificationUnits().first
                val badge = runCatching { recommendationBadge(store, System.currentTimeMillis()) }.getOrNull()
                val abilityStats = runCatching { store.summarizeVerificationAbility(System.currentTimeMillis()) }.getOrNull()
                mainHandler.post {
                    if (isDestroyed || isFinishing) return@post
                    if (YumaoPrefs.activeFocusSliceId(this) != activeSliceId) { recreate(); return@post }
                    snapshotLastWall = wall
                    verifiedTodayCount = count
                    renderVerificationWizard(wizardScroll, root, store, nodes, wall, questions, slice, activeSliceId, badge, abilityStats)
                }
            }.onFailure {
                mainHandler.post {
                    if (!isDestroyed && !isFinishing) {
                        Toast.makeText(this, "读取任务失败，已保留原任务，请重新打开", Toast.LENGTH_LONG).show()
                        finish()
                    }
                }
            }
        }
    }

    private fun recommendationBadge(db: YumaoDb, now: Long): String {
        val today = YumaoDb.todayKey(now)
        val completed = db.listDispatchLogs(limit = 300, days = 2).mapNotNull { log ->
            if (log.outcome != DispatchOutcome.COMPLETED) null
            else DualJudgeRouletteEngine.fromLog(log.channel)?.let { log.day to it }
        }
        val totals = completed.filter { it.first == today }.groupingBy { it.second }.eachCount()
        val time = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = now }
        val hour = time.get(Calendar.HOUR_OF_DAY)
        val minute = time.get(Calendar.MINUTE)
        val stage = NightCurfewAndBudgetEngine.resolveStage(
            hour,
            minute,
            YumaoPrefs.nightCurfewPolicy(this),
            dayOfWeek = time.get(Calendar.DAY_OF_WEEK),
        )
        return DualJudgeRouletteEngine.recommend(
            DualJudgeRouletteEngine.Context(
                completedToday = totals,
                recent = completed.take(6).map { it.second },
                pcOnline = now - YumaoPrefs.lastBridgeSyncWallMs(this) in 0L..300_000L,
                geminiOnline = (AnchorA11yService.latestLiveOnline || AnchorA11yService.latestGeminiFloatingLive) &&
                    hour * 60 + minute < 22 * 60 + 30,
                stage = stage,
                seed = (today + "|" + boundFocusId + "|" + totals.values.sum()).hashCode().toLong(),
            ),
        ).badge
    }

    private fun makeWarmLinenCard(accentColor: Int = ClaudeTheme.signalAccent()): LinearLayout =
        ClaudeTheme.makePorcelainCard(this, topAccentColor = accentColor).apply {
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FCFBF8"))
                cornerRadius = ClaudeTheme.dp(this@VerificationSubmitActivity, 18).toFloat()
                setStroke(ClaudeTheme.dp(this@VerificationSubmitActivity, 1), Color.parseColor("#E2DCD0"))
            }
        }

    private fun renderVerificationWizard(
        scroll: ScrollView,
        root: LinearLayout,
        db: YumaoDb,
        starNodes: List<StarNode>,
        lastMs: Long,
        openQs: List<String>,
        activeSlice: PlanSliceRow?,
        activeSliceId: String,
        recommendedBadge: String? = null,
        abilityReport: io.github.ccch1mneyyy.dsh_app.fish.anchor.core.VerificationAbilityReport? = null,
    ) {
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val now = System.currentTimeMillis()
        backpressureStartWallMs = now
        val reqStar = intent?.getStringExtra(EXTRA_TARGET_STAR_ID).orEmpty().trim()
        val prefStar = YumaoPrefs.activeFocusSliceStarNodeId(this)
        selectedStarId = reqStar.ifBlank { prefStar }
            .takeIf { id -> starNodes.any { it.id == id } }
            ?: starNodes.firstOrNull()?.id.orEmpty()
        val elapsedMin = if (lastMs > 0L) ((now - lastMs) / 60_000L).toInt() else 99
        val wallOk = lastMs == 0L || elapsedMin >= HardVerificationEngine.MIN_ELAPSED_WALL_MIN
        val chosenQuestion = HardVerificationEngine.pickPromptQuestion(promptSeed, openQs)

        val focusAnchor = YumaoPrefs.pinnedFocusAnchor12(this).ifBlank { "当前 10m 推进" }
        activeSliceProofSpec = YumaoPrefs.activeSliceProofSpec(this).ifBlank { activeSlice?.title.orEmpty() }.ifBlank { focusAnchor }
        currentHandwrittenNonce = ProofOfThoughtVerifierEngine.generateLiveHandwrittenNonce(now)
        YumaoPrefs.setActiveVerificationHandwrittenNonce(this, currentHandwrittenNonce)
        taskTemplate = VerificationUpgradeEngine.inferTemplate(focusAnchor, selectedCategory, verifiedTodayCount)

        val existing = YumaoPrefs.activeChallengeState(this)
        if (existing == null || (existing.status != ChallengeCodeStatus.TAINTED &&
                !io.github.ccch1mneyyy.dsh_app.fish.anchor.core.StudySettlement.matches(existing.code, existing, activeSliceId))) {
            YumaoPrefs.setActiveChallengeState(
                this,
                ChallengeTaintEngine.issueChallengeCode(
                    sliceId = activeSliceId.ifBlank { "manual" },
                    sliceTitle = focusAnchor,
                    nowWallMs = now,
                ),
            )
        }

        val activeChallenge = YumaoPrefs.activeChallengeState(this)
        boundChallenge = activeChallenge?.code.orEmpty()
        val challengePillText = when {
            activeChallenge == null -> "待签发挑战码"
            activeChallenge.status == ChallengeCodeStatus.TAINTED -> "挑战码 ${activeChallenge.code} 已污染 (${activeChallenge.taintOffenderPkg})"
            else -> "挑战码 ${activeChallenge.code} 有效"
        }
        val challengePillColor = when {
            activeChallenge == null -> ClaudeTheme.inkMuted(false)
            activeChallenge.status == ChallengeCodeStatus.TAINTED -> ClaudeTheme.vermilion()
            else -> ClaudeTheme.sapphire()
        }

        // Top 4-Step Segmented Wizard Strip
        val stepStrip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(Color.parseColor("#EDE7DC"))
            }
        }
        stepChipViews.clear()
        val stepTitles = listOf("1·选通道", "2·交实据", "3·冷裁判", "4·协同")
        stepTitles.forEachIndexed { idx, label ->
            val chip = TextView(this).apply {
                text = label
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = ClaudeTheme.thickTitleTypeface()
                setPadding(dp(4), dp(8), dp(4), dp(8))
                setOnClickListener { switchToStep(idx, animate = true) }
            }
            stepChipViews.add(chip)
            stepStrip.addView(
                chip,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < stepTitles.lastIndex) marginEnd = dp(3)
                },
            )
        }
        root.addView(
            stepStrip,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            },
        )

        stepFrame = FrameLayout(this)
        stepPages.clear()

        // ==================== STEP 0: 1·选通道 ====================
        val page0 = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val card1 = makeWarmLinenCard(ClaudeTheme.signalAccent())
        card1.addView(ClaudeTheme.makeEyebrow(this, false, "CARD 1 · 本轮目标与三轨核销通道"))
        card1.addView(
            ClaudeTheme.makeDisplayTitle(this, false, activeSliceProofSpec.take(32), 18.5f).apply {
                setPadding(0, dp(4), 0, dp(8))
            },
        )
        card1.addView(
            ClaudeTheme.makePillBadge(
                this,
                false,
                if (wallOk) "9m 间隔已就绪 · $challengePillText" else "距上次 ${elapsedMin}m（满 9m 才发奖）· $challengePillText",
                if (activeChallenge?.status == ChallengeCodeStatus.TAINTED) challengePillColor else if (wallOk) ClaudeTheme.signalAccent() else ClaudeTheme.warnAmber(),
            ),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            },
        )
        val trackCounts = YumaoPrefs.todayVerificationTrackCounts(this, YumaoDb.todayKey(now))
        card1.addView(
            ClaudeTheme.makeMutedText(
                this,
                false,
                "今日四轨统计：执行 ${trackCounts["exec"] ?: 0} · 理解 ${trackCounts["understand"] ?: 0} · 独立闭卷 ${trackCounts["independent"] ?: 0} · 迁移 ${trackCounts["transfer"] ?: 0}",
                11.5f,
            ),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            },
        )

        if (!recommendedBadge.isNullOrBlank()) {
            val recBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = GradientDrawable().apply {
                    cornerRadius = dp(12).toFloat()
                    setColor(Color.parseColor("#EEF4FF"))
                }
                setPadding(dp(11), dp(8), dp(11), dp(8))
            }
            recBox.addView(
                ClaudeTheme.makeBodyText(this, false, recommendedBadge, 12.5f).apply {
                    setTextColor(ClaudeTheme.sapphire())
                    typeface = ClaudeTheme.thickTitleTypeface()
                },
            )
            card1.addView(
                recBox,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(10)
                },
            )
        }

        if (activeChallenge?.status == ChallengeCodeStatus.TAINTED) {
            val taintBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat()
                    setColor(Color.parseColor("#FFF1F2"))
                    setStroke(dp(1), ClaudeTheme.vermilion())
                }
                setPadding(dp(12), dp(10), dp(12), dp(10))
            }
            taintBox.addView(ClaudeTheme.makeBodyText(this, false, "拦截通知：本轮切片越界停留「${activeChallenge.taintOffenderPkg}」≥20s，挑战码已污染，不可计入有效验收槽或解防御锁。", 12.5f).apply {
                setTextColor(ClaudeTheme.vermilion())
            })
            taintBox.addView(
                ClaudeTheme.makeGhostChip(this, false, "归档污染断点 · 重开干净 10m") {
                    YumaoDb.persistAsync {
                        db.logDispatchEvent(
                            channel = "one_box_verify_10m",
                            target = "污染断点：${activeChallenge.taintOffenderPkg}",
                            outcome = DispatchOutcome.PENALIZED,
                            durationSec = 0,
                            bankDeltaMin = 0,
                            verdictText = "挑战码 ${activeChallenge.code} 已污染归档，重开干净 10m",
                        )
                    }
                    YumaoPrefs.setActiveChallengeState(this, null)
                    YumaoPrefs.clearEscalationState(this, System.currentTimeMillis())
                    MicroBlockService.startOrResume(this, 10, focusAnchor)
                    Toast.makeText(this, "已归档污染断点，重开干净 10m 计时", Toast.LENGTH_LONG).show()
                    finish()
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(6)
                },
            )
            card1.addView(
                taintBox,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(10)
                },
            )
        }

        card1.addView(
            ClaudeTheme.makeTerracottaButton(this, "📝 交图/口述进冷裁判（+4m 独立验证）→").apply {
                setOnClickListener { switchToStep(1, animate = true) }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            },
        )
        card1.addView(
            ClaudeTheme.makeStoneButton(this, false, "⚡ 连刷 6 题秒核销（执行验收 · ≥67%）").apply {
                setOnClickListener {
                    AnchorA11yService.armOwnTransitionGrace(2_200L)
                    startActivityForResult(
                        Intent(this@VerificationSubmitActivity, QuizGateActivity::class.java).apply {
                            putExtra(QuizGateActivity.EXTRA_VERIFY_SPRINT, true)
                            putExtra(QuizGateActivity.EXTRA_TARGET_COUNT, QuizSprintVerificationEngine.DEFAULT_VERIFY_TARGET)
                            putExtra(QuizGateActivity.EXTRA_SPRINT_ANCHOR, activeSliceProofSpec.take(36))
                        },
                        REQ_QUIZ_SPRINT_VERIFY,
                    )
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            },
        )
        card1.addView(
            ClaudeTheme.makeStoneButton(this, false, "六思考 · 先自问，再回来交实据").apply {
                setOnClickListener {
                    AnchorA11yService.armOwnTransitionGrace(2_200L)
                    startActivityForResult(
                        ThinkingGraphActivity.taskIntent(this@VerificationSubmitActivity,
                            "verify", activeSliceProofSpec, practiceScope()), REQ_THINKING,
                    )
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            },
        )
        card1.addView(
            ClaudeTheme.makeMutedText(this, false, "刷 6 题只记录「执行过关」；真正掌握并防错，仍建议走第 2 步交实据过冷裁判（或次日 FSRS 闭卷抽测）。", 11.5f),
        )
        page0.addView(card1)
        stepPages.add(page0)

        // ==================== STEP 1: 2·交实据 ====================
        val page1 = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val card2 = makeWarmLinenCard(ClaudeTheme.sapphire())
        card2.addView(ClaudeTheme.makeEyebrow(this, false, "CARD 2 · 纸笔 / 真实成果实据留证"))
        card2.addView(
            ClaudeTheme.makeMutedText(
                this,
                false,
                "纸笔暗号：$currentHandwrittenNonce（写角落拍照防老图）· 选图 + 简短实据后进冷裁判。",
                12f,
            ),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            },
        )

        // Mechanical Tri-Latch Bar
        val latchRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun mkLatch(label: String): TextView = TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = ClaudeTheme.thickTitleTypeface()
            setPadding(dp(6), dp(6), dp(6), dp(6))
        }
        latch1Tv = mkLatch("9m 间隔")
        latch2Tv = mkLatch("实据图")
        latch3Tv = mkLatch("裁判通道")
        listOf(latch1Tv, latch2Tv, latch3Tv).forEachIndexed { idx, tv ->
            latchRow.addView(
                tv,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < 2) marginEnd = dp(6)
                },
            )
        }
        refreshTriLatches()
        card2.addView(
            latchRow,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            },
        )

        // Clean 2x2 Media Capture Grid (Zero Truncation)
        val picGridRow1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        picGridRow1.addView(
            ClaudeTheme.makeStoneButton(this, false, "📷 页内直拍书桌").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setOnClickListener { launchInAppCameraCapture() }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) },
        )
        picGridRow1.addView(
            ClaudeTheme.makeStoneButton(this, false, "🖼️ 抓近20m截图").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setOnClickListener { triggerGrabLatestScreenshot() }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        card2.addView(
            picGridRow1,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(6)
            },
        )

        val picGridRow2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        picGridRow2.addView(
            ClaudeTheme.makeStoneButton(this, false, "📂 相册直选(免权)").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setOnClickListener { launchSystemPhotoPicker() }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) },
        )
        picGridRow2.addView(
            ClaudeTheme.makeStoneButton(this, false, "🎤 语音口述").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setOnClickListener { launchSpeechDictation(forStage2 = false) }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        card2.addView(
            picGridRow2,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(6)
            },
        )

        picInfoTv = ClaudeTheme.makeMutedText(this, false, "未选择截图（无图连续 2 次或 20% 概率触发抽查）", 11.5f).apply {
            setPadding(dp(2), 0, dp(2), dp(6))
        }
        card2.addView(picInfoTv)

        previewIv = ImageView(this).apply {
            visibility = View.GONE
            adjustViewBounds = true
            maxHeight = dp(160)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        card2.addView(
            previewIv,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            },
        )

        bodyEt = ClaudeTheme.makeNoPasteEditText(this, false, "写明页码/题号/算式/错因（≥10字，附图仍须≥8字 · 禁粘贴）").apply {
            minLines = 3
            val prefill = intent?.getStringExtra(EXTRA_PREFILL_NOTE).orEmpty().trim()
            if (prefill.isNotEmpty()) setText(prefill)
        }
        card2.addView(
            bodyEt,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(6)
            },
        )

        val liveBluffTv = ClaudeTheme.makeMutedText(this, false, "待填硬事实：含数字/页码/题型（附图仍须 ≥8 字）", 11.5f).apply {
            setPadding(dp(2), 0, dp(2), dp(8))
        }
        card2.addView(liveBluffTv)
        var bluffDebounceRun: Runnable? = null
        bodyEt.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                backpressureStartWallMs = System.currentTimeMillis()
                val txt = s?.toString().orEmpty().trim()
                bluffDebounceRun?.let { mainHandler.removeCallbacks(it) }
                val r = Runnable {
                    if (isDestroyed || isFinishing) return@Runnable
                    if (txt.isEmpty()) {
                        liveBluffTv.text = "待填硬事实：含数字/页码/题型（附图仍须 ≥8 字）"
                        liveBluffTv.setTextColor(ClaudeTheme.inkMuted(false))
                    } else {
                        val err = AntiFluffValidator.detectVerificationBluff(txt)
                        val needLen = if (pickedSha256.isNotEmpty()) 8 else 10
                        if (err != null) {
                            liveBluffTv.text = "待补齐：$err · 例：已做完资料P14第1-5题并写出1行错因"
                            liveBluffTv.setTextColor(ClaudeTheme.vermilion())
                        } else if (txt.length < needLen) {
                            liveBluffTv.text = "已含硬事实，再补到 ${txt.length}/$needLen 字即可进冷裁判"
                            liveBluffTv.setTextColor(ClaudeTheme.warnAmber())
                        } else {
                            liveBluffTv.text = "✓ Step 2 实据达标 (${txt.length}字 · 下一步过冷裁判)"
                            liveBluffTv.setTextColor(ClaudeTheme.signalAccent())
                        }
                    }
                }
                bluffDebounceRun = r
                mainHandler.postDelayed(r, 260L)
            }
        })

        // Collapsible Metadata Accordion (Category / Breakpoint / Star Node)
        var metaOpen = false
        val metaBody = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(0, dp(6), 0, dp(4))
        }
        val metaToggle = ClaudeTheme.makeGhostChip(this, false, "▸ 调整分类 / 下步停点 / 星图节点") {}
        metaToggle.setOnClickListener {
            metaOpen = !metaOpen
            metaBody.visibility = if (metaOpen) View.VISIBLE else View.GONE
            metaToggle.text = if (metaOpen) "▾ 收起分类与星图节点" else "▸ 调整分类 / 下步停点 / 星图节点"
        }
        card2.addView(
            metaToggle,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            },
        )

        val catRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        LedgerCategory.entries.forEach { cat ->
            val tv = TextView(this).apply {
                text = cat.label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = ClaudeTheme.thickTitleTypeface()
                setPadding(dp(11), dp(6), dp(11), dp(6))
                setOnClickListener {
                    selectedCategory = cat
                    refreshCats()
                }
            }
            catViews.add(cat to tv)
            catRow.addView(
                tv,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = dp(6)
                },
            )
        }
        refreshCats()
        metaBody.addView(catRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

        breakpointEt = ClaudeTheme.makeNoPasteEditText(this, false, "下 1 步原停点（例：资料P15第6题起）").apply { minLines = 1 }
        metaBody.addView(breakpointEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

        metaBody.addView(ClaudeTheme.makeEyebrow(this, false, "关联「万世铭」星图节点").apply { setPadding(0, 0, 0, dp(6)) })
        val starRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun addStarChip(n: StarNode) {
            val tv = TextView(this).apply {
                text = n.title.take(10)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                typeface = ClaudeTheme.thickTitleTypeface()
                setPadding(dp(10), dp(5), dp(10), dp(5))
                setOnClickListener {
                    selectedStarId = n.id
                    refreshStarChips()
                }
            }
            starViews.add(n.id to tv)
            starRow.addView(tv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) })
        }
        starNodes.forEach { addStarChip(it) }
        starRow.addView(ClaudeTheme.makeGhostChip(this, false, "＋ 新增节点") {
            val field = EditText(this).apply { hint = "想积累哪项能力？" }
            AlertDialog.Builder(this).setTitle("新增星图节点").setView(field)
                .setNegativeButton("取消", null).setPositiveButton("保存") { _, _ ->
                    val name = field.text.toString().trim().take(32)
                    if (name.isNotBlank()) {
                        val node = StarNode(
                            UUID.randomUUID().toString(),
                            name,
                            2,
                            (starViews.size * 137.5f) % 360,
                            0.36f,
                            StarNodeStatus.IN_PROGRESS,
                        )
                        YumaoDb.persistAsync {
                            val ok = runCatching { db.upsertStarNode(node) }.isSuccess
                            mainHandler.post {
                                if (!isFinishing && !isDestroyed && ok) {
                                    selectedStarId = node.id
                                    addStarChip(node)
                                    refreshStarChips()
                                }
                            }
                        }
                    }
                }.show()
        })
        refreshStarChips()
        metaBody.addView(
            HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
                addView(starRow)
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
        )
        card2.addView(metaBody)

        // Inline Random Audit Container
        auditCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(10), dp(8), dp(10), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(Color.parseColor(PorcelainTokens.WARN_AMBER_SOFT))
            }
        }
        val auditPromptTv = ClaudeTheme.makeBodyText(this, false, "**随机抽查触发**：请补拍 1 张近 20m 图，或在此写明 1 个具体数字/页码/错因（≥8字）：", 12.5f)
        auditCol.addView(auditPromptTv)
        auditEt = ClaudeTheme.makeNoPasteEditText(this, false, "例：资料分析P18第3题乘积公式分母看反")
        auditCol.addView(auditEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) })
        auditCol.addView(
            ClaudeTheme.makeGhostChip(this, false, "出 1 道变式填空检验") {
                val topic = bodyEt.text.toString().trim().ifBlank { chosenQuestion }
                YumaoApiAgent.generateDynamicVariantClozeAsync(this@VerificationSubmitActivity, topic) { cloze ->
                    bodyEt.post {
                        auditPromptTv.text = "${cloze.question}\n（提示：${cloze.hint}）"
                        auditEt.hint = "写出精确公式/关键词即可"
                    }
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) },
        )
        card2.addView(
            auditCol,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
        )

        step1FeedbackTv = ClaudeTheme.makeBodyText(this, false, "", 13f).apply {
            visibility = View.GONE
            setTextColor(ClaudeTheme.vermilion())
            setPadding(dp(4), dp(4), dp(4), dp(8))
        }
        card2.addView(step1FeedbackTv)

        primarySubmitBtn = ClaudeTheme.makeTerracottaButton(this, "进入第 3 步 · 冷裁判反考 →").apply {
            setOnClickListener { submitOneBox() }
        }
        card2.addView(primarySubmitBtn)
        page1.addView(card2)
        stepPages.add(page1)

        // ==================== STEP 2: 3·冷裁判 ====================
        val page2 = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        stage2Box = makeWarmLinenCard(ClaudeTheme.sapphire())
        val s2Head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        stage2TitleTv = ClaudeTheme.makeEyebrow(this, false, "STEP 3 · 冷裁判现场反考")
        s2Head.addView(stage2TitleTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        stage2RouteBadgeTv = ClaudeTheme.makePillBadge(this, false, resolveJudgeRouteLabel(), ClaudeTheme.sapphire())
        s2Head.addView(stage2RouteBadgeTv)
        stage2Box.addView(s2Head, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(4) })

        stage2TimerTv = ClaudeTheme.makeMutedText(this, false, "已沉思 0s / 须满 12s 交卷", 12f).apply {
            setPadding(0, dp(2), 0, dp(6))
        }
        stage2Box.addView(stage2TimerTv)

        stage2QuestionTv = ClaudeTheme.makeBodyText(this, false, "请先在第 2 步提交实据后进入本步生成反考题（也可下方直接用本地兜底题热身）。", 14.5f).apply {
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor("#F5F7FC"))
                setStroke(dp(1), Color.parseColor("#D6E0F5"))
            }
        }
        stage2Box.addView(stage2QuestionTv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

        // Backpressure Banner & 45s Binary Collapse (only visible on stall)
        backpressureBannerTv = ClaudeTheme.makeBodyText(this, false, "", 12f).apply {
            visibility = View.GONE
            setTextColor(ClaudeTheme.vermilion())
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor("#FFF1F2"))
                setStroke(dp(1), ClaudeTheme.vermilion())
            }
        }
        stage2Box.addView(backpressureBannerTv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })

        backpressureBinaryRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            visibility = View.GONE
        }
        backpressureBinaryRow.addView(
            ClaudeTheme.makeGhostChip(this, false, "A·我确定依据") {
                insertStarterIdempotent(stage2Et, "我确认的依据是")
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(4) },
        )
        backpressureBinaryRow.addView(
            ClaudeTheme.makeGhostChip(this, false, "B·卡住拆步") {
                insertStarterIdempotent(stage2Et, "我还不能确定的是")
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(4) },
        )
        backpressureLiveBtn = ClaudeTheme.makeGhostChip(this, false, "拉 Live 带练") {
            val qText = currentProbe?.question ?: activeSliceProofSpec
            GeminiLiveProbe.copyContextAndLaunchGemini(
                this@VerificationSubmitActivity,
                extraScenario = "【90s 装死救援带练】我卡在：$qText。请只用 2 句话一步步带我推，不要直接给答案！",
            )
        }.apply { visibility = View.GONE }
        backpressureBinaryRow.addView(backpressureLiveBtn)
        stage2Box.addView(backpressureBinaryRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })

        stage2Et = ClaudeTheme.makeNoPasteEditText(this, false, "用大白话写清因果变化（禁粘贴 · 支持语音直说）").apply {
            minLines = 3
        }
        stage2Et.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) { backpressureStartWallMs = System.currentTimeMillis() }
        })
        stage2Box.addView(stage2Et, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

        // 2-Row Full-Label Idempotent Starter Chips (NO ellipsis, NO 4x duplication!)
        val starterRow1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(
            "因为条件变化" to "因为条件变化，导致",
            "如果反推前提" to "如果反推前提，",
        ).forEachIndexed { idx, (label, starter) ->
            starterRow1.addView(
                ClaudeTheme.makeGhostChip(this, false, "+ $label") {
                    insertStarterIdempotent(stage2Et, starter)
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { if (idx == 0) marginEnd = dp(6) },
            )
        }
        stage2Box.addView(starterRow1, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })

        val starterRow2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(
            "错因卡点在" to "错因卡在没看清",
            "对比另一选项" to "之所以不选另一项是因为",
        ).forEachIndexed { idx, (label, starter) ->
            starterRow2.addView(
                ClaudeTheme.makeGhostChip(this, false, "+ $label") {
                    insertStarterIdempotent(stage2Et, starter)
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { if (idx == 0) marginEnd = dp(6) },
            )
        }
        stage2Box.addView(starterRow2, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

        val stage2DemoBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(Color.parseColor("#F4F7FF"))
                setStroke(dp(1), Color.parseColor("#C7D7FE"))
            }
            addView(
                ClaudeTheme.makeBodyText(
                    this@VerificationSubmitActivity,
                    false,
                    "合格 3 要素：主体不串行 + 写清因果（因为谁 > 谁 / 前提变了啥）+ 给出范围或下一步动作。\n示范：「分子是异地业务量(23.2%)，分母是全国业务量(21.5%，不是收入)。因为 a>b，比重同比上升且小于 1.7 个百分点。」",
                    12f,
                ),
            )
        }

        val s2HelperRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        s2HelperRow.addView(
            ClaudeTheme.makeGhostChip(this, false, "🎤 语音回答") { launchSpeechDictation(forStage2 = true) },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(4) },
        )
        s2HelperRow.addView(
            ClaudeTheme.makeGhostChip(this, false, "💡 看合格示范") {
                stage2DemoBox.visibility = if (stage2DemoBox.visibility == View.VISIBLE) View.GONE else View.VISIBLE
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(4) },
        )
        s2HelperRow.addView(
            ClaudeTheme.makeGhostChip(this, false, "⚡ 本机秒审") { submitStage2LocalInstant() },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        stage2Box.addView(s2HelperRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        stage2Box.addView(stage2DemoBox, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

        // Inline feedback RIGHT ABOVE submit button so it is never hidden offscreen!
        stage2FeedbackTv = ClaudeTheme.makeBodyText(this, false, "", 13f).apply {
            visibility = View.GONE
            setTextColor(ClaudeTheme.vermilion())
            setPadding(dp(6), dp(6), dp(6), dp(8))
        }
        stage2Box.addView(stage2FeedbackTv)

        stage2OfflineRescueBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor("#FDF2EC"))
                setStroke(dp(1), Color.parseColor("#F5CFC4"))
            }
        }
        stage2OfflineRescueBox.addView(
            ClaudeTheme.makeBodyText(
                this,
                false,
                "模型 API 当前离线或鉴权失败，无法做云端语义复核 · 可直接选下面任一路径完成本轮闭环：",
                12.5f,
            ).apply {
                setTextColor(Color.parseColor("#9A3D22"))
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            },
        )
        stage2OfflineRescueBox.addView(
            ClaudeTheme.makeTerracottaButton(this, "⚡ 改走连刷 6 题快通秒核销（零网络）").apply {
                setOnClickListener {
                    AnchorA11yService.armOwnTransitionGrace(2_200L)
                    @Suppress("DEPRECATION")
                    startActivityForResult(
                        Intent(this@VerificationSubmitActivity, QuizGateActivity::class.java).apply {
                            putExtra(QuizGateActivity.EXTRA_VERIFY_SPRINT, true)
                            putExtra(QuizGateActivity.EXTRA_TARGET_COUNT, QuizSprintVerificationEngine.DEFAULT_VERIFY_TARGET)
                            putExtra(QuizGateActivity.EXTRA_SPRINT_ANCHOR, activeSliceProofSpec.take(40))
                        },
                        REQ_QUIZ_SPRINT_VERIFY,
                    )
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(6)
            },
        )
        stage2OfflineRescueBox.addView(
            ClaudeTheme.makeStoneButton(this, false, "📌 留档原答待复核 · 先核销本轮执行").apply {
                setOnClickListener {
                    val probe = currentProbe ?: return@setOnClickListener
                    val answerClean = stage2Et.text.toString().trim()
                    val elapsedNow = ((System.currentTimeMillis() - stage2StartWallMs) / 1000L).toInt().coerceAtLeast(stage2ElapsedSec)
                    if (stage2Et.pastedSuspected) {
                        Toast.makeText(this@VerificationSubmitActivity, "检测到粘贴：请手动重写或语音口述后再留档核销", Toast.LENGTH_LONG).show()
                        return@setOnClickListener
                    }
                    if (answerClean.length < 18) {
                        Toast.makeText(this@VerificationSubmitActivity, "请至少写出 18 字推导过程再留档核销（当前 ${answerClean.length} 字）", Toast.LENGTH_LONG).show()
                        return@setOnClickListener
                    }
                    if (elapsedNow < ProofOfThoughtVerifierEngine.MIN_STAGE2_THINK_SEC) {
                        Toast.makeText(
                            this@VerificationSubmitActivity,
                            "思考未满 ${ProofOfThoughtVerifierEngine.MIN_STAGE2_THINK_SEC}s（当前 ${elapsedNow}s），稍后再交",
                            Toast.LENGTH_SHORT,
                        ).show()
                        return@setOnClickListener
                    }
                    val app = applicationContext ?: this@VerificationSubmitActivity
                    YumaoDb.persistAsync {
                        runCatching {
                            YumaoDb.get(app).saveMemory(
                                kind = "pending_semantic_audit",
                                title = "离线待复审：${probe.skillCode}",
                                content = "题：${probe.question.take(120)}\n答：${answerClean.take(360)}",
                            )
                        }
                    }
                    TelemetryBlackbox.recordTrace(this@VerificationSubmitActivity, "verify", "stage2_offline_exec_pass", probe.skillCode, elapsedNow)
                    val nowDone = System.currentTimeMillis()
                    val calDone = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = nowDone }
                    val curfewStage = NightCurfewAndBudgetEngine.resolveStage(
                        calDone.get(Calendar.HOUR_OF_DAY),
                        calDone.get(Calendar.MINUTE),
                        YumaoPrefs.nightCurfewPolicy(this@VerificationSubmitActivity),
                        dayOfWeek = calDone.get(Calendar.DAY_OF_WEEK),
                    )
                    val bonusMin = if (curfewStage == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewStage.DAYTIME) 2 else 0
                    commitVerifiedUnit(
                        res = OneBoxVerificationResult(
                            passed = true,
                            needsRandomAudit = false,
                            auditPrompt = "",
                            bonusBankMin = bonusMin,
                            reason = "API 离线降级：实据与手写推导已留档待复审，先核销本轮执行",
                        ),
                        hasPic = pickedUri != null,
                        bodyClean = lastSubmittedBodyClean.ifBlank { bodyEt.text.toString().trim() },
                        now = nowDone,
                        trackCode = "exec",
                    )
                }
            },
        )
        stage2Box.addView(stage2OfflineRescueBox, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

        stage2SubmitBtn = ClaudeTheme.makeTerracottaButton(this, "提交冷裁判证明").apply {
            setOnClickListener { submitStage2Probe() }
        }
        stage2Box.addView(stage2SubmitBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })

        scaffoldBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor("#FFFBEB"))
                setStroke(dp(1), ClaudeTheme.warnAmber())
            }
        }
        scaffoldHintTv = ClaudeTheme.makeBodyText(this, false, "", 12.5f)
        scaffoldBox.addView(scaffoldHintTv)
        scaffoldChoicesCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(6), 0, dp(6))
        }
        scaffoldBox.addView(scaffoldChoicesCol)
        scaffoldNextBtn = ClaudeTheme.makeStoneButton(this, false, "看懂了 · 抽 1 道新变式独立重考").apply {
            setOnClickListener { loadFreshVariantRetest() }
        }
        scaffoldBox.addView(scaffoldNextBtn)
        stage2Box.addView(scaffoldBox, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
        page2.addView(stage2Box)
        stepPages.add(page2)

        // ==================== STEP 3: 4·协同/止损 ====================
        val page3 = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val card3 = makeWarmLinenCard(ClaudeTheme.inkMuted(false))
        card3.addView(ClaudeTheme.makeEyebrow(this, false, "CARD 3 · 外部协同批改与诚实止损"))
        card3.addView(
            ClaudeTheme.makeMutedText(
                this,
                false,
                "需要 Gemini 核对桌面照片或处理连续失败时在此操作；收到 [YUMAO_PASS|CODE=...] 回执点右侧核销即可。",
                12f,
            ),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(6)
                bottomMargin = dp(10)
            },
        )

        val geminiRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        geminiRow.addView(
            ClaudeTheme.makeStoneButton(this, false, "@BrainOS 拍图远程审").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setOnClickListener { triggerGeminiRemoteVerify(activeSliceId) }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) },
        )
        geminiRow.addView(
            ClaudeTheme.makeStoneButton(this, false, "✅ 核销 Gemini 回执").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setOnClickListener { handleGeminiReceiptClaim() }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        card3.addView(geminiRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

        val usedStops = YumaoPrefs.todayHonestStopCount(this, YumaoDb.todayKey(now))
        val remStops = (StrictEnforcementEngine.MAX_HONEST_STOPS_PER_DAY - usedStops).coerceAtLeast(0)
        honestStopBtn = ClaudeTheme.makeStoneButton(this, false, "🛑 诚实止损归档（0 奖励 · 今日余 $remStops/${StrictEnforcementEngine.MAX_HONEST_STOPS_PER_DAY} 次）").apply {
            setOnClickListener { performHonestStopAndRestart() }
        }
        card3.addView(honestStopBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

        step3FeedbackTv = ClaudeTheme.makeBodyText(this, false, "", 13f).apply {
            visibility = View.GONE
            setTextColor(ClaudeTheme.vermilion())
            setPadding(dp(4), dp(4), dp(4), dp(6))
        }
        card3.addView(step3FeedbackTv)
        page3.addView(card3)
        stepPages.add(page3)

        stepPages.forEach { p ->
            p.visibility = View.GONE
            stepFrame.addView(p, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        }
        root.addView(stepFrame, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        stampBadge = TextView(this).apply {
            visibility = View.GONE
            text = "硬验收盖章通过 +4m"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = ClaudeTheme.thickTitleTypeface()
            setTextColor(ClaudeTheme.signalAccent())
            setPadding(dp(16), dp(8), dp(16), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor(PorcelainTokens.SIGNAL_SAGE_SOFT))
                setStroke(dp(2), ClaudeTheme.signalAccent())
            }
        }
        root.addView(
            stampBadge,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = dp(10)
            },
        )

        if (abilityReport != null) {
            val statsStrip = makeWarmLinenCard(ClaudeTheme.inkMuted(false)).apply {
                setPadding(dp(12), dp(10), dp(12), dp(10))
                addView(
                    ClaudeTheme.makeEyebrow(this@VerificationSubmitActivity, false, "30 天验收能力长期统计 · 趋势：${abilityReport.trendLabel}"),
                )
                addView(
                    ClaudeTheme.makeBodyText(
                        this@VerificationSubmitActivity,
                        false,
                        abilityReport.summaryLine + "\n近 30 天共核销赚取 ${abilityReport.totalBankAwardMin30d}m · 6题快通 ${abilityReport.fastQuizSlots30d} 格",
                        12f,
                    ),
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = dp(4)
                    },
                )
            }
            root.addView(
                statsStrip,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(10)
                },
            )
        }

        // Bottom Prev / Next Pager Row
        val navBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(12), 0, 0)
        }
        prevStepBtn = ClaudeTheme.makeGhostChip(this, false, "← 上一步") {
            if (currentStepIndex > 0) switchToStep(currentStepIndex - 1, animate = true)
        }
        nextStepBtn = ClaudeTheme.makeGhostChip(this, false, "下一步 →") {
            if (currentStepIndex < stepPages.lastIndex) switchToStep(currentStepIndex + 1, animate = true)
        }
        navBar.addView(prevStepBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) })
        navBar.addView(nextStepBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(navBar)

        scroll.addView(root)
        setContentView(scroll)
        switchToStep(currentStepIndex, animate = false)
    }

    private fun resolveJudgeRouteLabel(): String {
        val pcSet = YumaoPrefs.tailscaleBridgeConfig(this).host.isNotBlank()
        val apiSet = YumaoPrefs.apiKey(this).isNotBlank()
        if ((!pcSet && !apiSet) || YumaoApiAgent.lastApiProbeOk == false) {
            return "⚠️ API 未连通 · 支持 6 题快通/离线留档核销"
        }
        return when {
            pcSet && apiSet -> "PC冷裁判 + API双保险"
            pcSet -> "PC语义冷裁判"
            else -> "手机API语义裁判"
        }
    }

    private fun insertStarterIdempotent(et: EditText, starter: String) {
        val cur = et.text.toString()
        backpressureStartWallMs = System.currentTimeMillis()
        if (cur.contains(starter)) {
            et.requestFocus()
            et.setSelection(cur.length)
            Toast.makeText(this, "该引导词已在框内，请直接续写具体理由", Toast.LENGTH_SHORT).show()
            return
        }
        val next = if (cur.isBlank()) starter else "$cur $starter"
        et.setText(next)
        et.setSelection(next.length)
        Toast.makeText(this, "已填入引导词，请继续写出理由", Toast.LENGTH_SHORT).show()
    }

    private fun isReducedMotionEnabled(): Boolean = runCatching {
        Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }.getOrDefault(false)

    private fun switchToStep(targetIdx: Int, animate: Boolean) {
        if (stepPages.isEmpty()) return
        val clamped = targetIdx.coerceIn(0, stepPages.lastIndex)
        val prevIdx = currentStepIndex
        currentStepIndex = clamped

        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        stepChipViews.forEachIndexed { idx, tv ->
            val active = idx == clamped
            tv.setTextColor(if (active) Color.WHITE else ClaudeTheme.inkBody(false))
            tv.background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(if (active) ClaudeTheme.obsidianInk() else Color.TRANSPARENT)
            }
        }

        stepPages.forEachIndexed { idx, page ->
            if (idx == clamped) {
                page.visibility = View.VISIBLE
                if (animate && !isReducedMotionEnabled() && idx != prevIdx) {
                    val dir = if (idx > prevIdx) 1f else -1f
                    page.translationX = dir * dp(26).toFloat()
                    page.alpha = 0.25f
                    page.animate().translationX(0f).alpha(1f).setDuration(200L).start()
                } else {
                    page.translationX = 0f
                    page.alpha = 1f
                }
            } else {
                page.visibility = View.GONE
            }
        }

        if (::prevStepBtn.isInitialized) {
            prevStepBtn.visibility = if (clamped > 0) View.VISIBLE else View.INVISIBLE
            nextStepBtn.visibility = if (clamped < stepPages.lastIndex) View.VISIBLE else View.INVISIBLE
        }
        if (::wizardScroll.isInitialized) {
            wizardScroll.post { wizardScroll.smoothScrollTo(0, 0) }
        }
    }

    private fun activeFeedbackTv(): TextView = when (currentStepIndex) {
        2 -> if (::stage2FeedbackTv.isInitialized) stage2FeedbackTv else step1FeedbackTv
        3 -> if (::step3FeedbackTv.isInitialized) step3FeedbackTv else step1FeedbackTv
        else -> step1FeedbackTv
    }

    private fun showFeedback(msg: String, isError: Boolean = true, stepOverride: Int? = null) {
        val tv = when (stepOverride ?: currentStepIndex) {
            2 -> if (::stage2FeedbackTv.isInitialized) stage2FeedbackTv else step1FeedbackTv
            3 -> if (::step3FeedbackTv.isInitialized) step3FeedbackTv else step1FeedbackTv
            else -> step1FeedbackTv
        }
        tv.visibility = View.VISIBLE
        tv.setTextColor(if (isError) ClaudeTheme.vermilion() else ClaudeTheme.signalAccent())
        tv.text = msg
        if (isError) MotionKit.shakeError(tv)
    }

    private fun hideAllFeedback() {
        if (::step1FeedbackTv.isInitialized) step1FeedbackTv.visibility = View.GONE
        if (::stage2FeedbackTv.isInitialized) stage2FeedbackTv.visibility = View.GONE
        if (::step3FeedbackTv.isInitialized) step3FeedbackTv.visibility = View.GONE
    }

    private fun triggerGrabLatestScreenshot() {
        if (pickingImageAsync) return
        val access = ScreenshotHandoffHelper.checkMediaReadAccess(this)
        if (access == MediaReadAccess.DENIED) {
            YumaoPrefs.armConnectingProtectWindow(this, 30)
            requestPermissions(ScreenshotHandoffHelper.requiredMediaPermissions(), REQ_READ_MEDIA_PERM)
            Toast.makeText(this, "请在弹窗中选择「全部允许」以便一键抓最近 20m 截图", Toast.LENGTH_LONG).show()
            return
        }
        fetchLatestScreenshotAsync(access == MediaReadAccess.PARTIAL)
    }

    private fun fetchLatestScreenshotAsync(isPartialPerm: Boolean = false) {
        if (pickingImageAsync) return
        pickingImageAsync = true
        picInfoTv.text = "正在后台校验最近 20m 截图纹理…"
        picInfoTv.setTextColor(ClaudeTheme.inkMuted(false))
        bgExec.execute {
            val fresh = ScreenshotHandoffHelper.queryLatestFreshImage(this@VerificationSubmitActivity)
            val bmp = fresh?.let {
                runCatching {
                    contentResolver.openInputStream(it.uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, BitmapFactory.Options().apply { inSampleSize = 4 })
                    }
                }.getOrNull()
            }
            mainHandler.post {
                pickingImageAsync = false
                if (isDestroyed || isFinishing) return@post
                if (fresh == null) {
                    if (isPartialPerm) {
                        picInfoTv.text = "当前仅授「部分照片」权限，系统不返回新截图：请点下方「📂 相册直选(免权)」，或去系统权限改为「全部允许」。"
                        picInfoTv.setTextColor(ClaudeTheme.warnAmber())
                    } else {
                        picInfoTv.text = "近 20 分钟内未发现新截图，可先截屏或点「相册直选(免权)」"
                        picInfoTv.setTextColor(ClaudeTheme.warnAmber())
                    }
                    Toast.makeText(this@VerificationSubmitActivity, picInfoTv.text, Toast.LENGTH_LONG).show()
                    return@post
                }
                pickedUri = fresh.uri
                pickedSha256 = fresh.sha256
                pickedAHash = fresh.aHash
                pickedModifiedWallMs = fresh.modifiedWallMs
                pickedVisualQuality = fresh.visualQuality
                if (bmp != null) {
                    previewIv.setImageBitmap(bmp)
                    previewIv.visibility = View.VISIBLE
                }
                auditCol.visibility = View.GONE
                val vq = fresh.visualQuality
                if (vq != null && !vq.usable) {
                    picInfoTv.text = "纹理拦截：${vq.rejectReason}"
                    picInfoTv.setTextColor(ClaudeTheme.vermilion())
                } else {
                    val tag = vq?.qualityLabel ?: fresh.aHash.take(8)
                    picInfoTv.text = "已抓最新图：${fresh.displayName} (${fresh.sizeKb}KB · $tag)"
                    picInfoTv.setTextColor(ClaudeTheme.signalAccent())
                }
                refreshTriLatches()
                hideAllFeedback()
            }
        }
    }

    private fun launchSystemPhotoPicker() {
        YumaoPrefs.armConnectingProtectWindow(this, 45)
        val pick = ScreenshotHandoffHelper.buildPhotoPickerIntent()
        runCatching { startActivityForResult(pick, REQ_PICK_IMAGE) }.onFailure {
            val fallback = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "image/*"
            }
            runCatching { startActivityForResult(fallback, REQ_PICK_IMAGE) }.onFailure {
                Toast.makeText(this, "未检测到系统相册选择器", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun triggerGeminiRemoteVerify(activeSliceId: String) {
        YumaoPrefs.armConnectingProtectWindow(this, 60)
        val focusAnchor = intent.getStringExtra(EXTRA_PREFILL_NOTE).orEmpty()
            .ifBlank { YumaoPrefs.pinnedFocusAnchor12(this) }
            .ifBlank { "10m硬核聚焦" }
        val ch = YumaoPrefs.activeChallengeState(this)
            ?: ChallengeTaintEngine.issueChallengeCode(
                sliceId = activeSliceId.ifBlank { "manual" },
                sliceTitle = focusAnchor,
            ).also { YumaoPrefs.setActiveChallengeState(this, it) }
        val draftNote = if (::bodyEt.isInitialized) bodyEt.text.toString().trim() else ""
        val proofSpec = activeSliceProofSpec.ifBlank { taskTemplate.guidance }
        Toast.makeText(this, "正在整理最近图片与简报发送给 Gemini…", Toast.LENGTH_SHORT).show()
        bgExec.execute {
            val targetUri = pickedUri ?: ScreenshotHandoffHelper.queryLatestFreshImage(this@VerificationSubmitActivity)?.uri
            val brief = GeminiLiveProbe.buildBrainOsTriggerPacketSync(
                context = this@VerificationSubmitActivity,
                scenario = GeminiTriggerScenario.REMOTE_VERIFY_PHOTO,
                userDraftNote = draftNote,
                challengeCode = ch.code,
                proofSpec = proofSpec,
            )
            mainHandler.post {
                if (isDestroyed || isFinishing) return@post
                YumaoPrefs.armTextBriefGraceWindow(this@VerificationSubmitActivity, 90)
                val (_, msg) = ScreenshotHandoffHelper.sendToGeminiMultimodal(
                    this@VerificationSubmitActivity,
                    brief,
                    targetUri,
                )
                Toast.makeText(this@VerificationSubmitActivity, msg, Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_READ_MEDIA_PERM) {
            val access = ScreenshotHandoffHelper.checkMediaReadAccess(this)
            if (access != MediaReadAccess.DENIED) {
                fetchLatestScreenshotAsync(isPartialPerm = access == MediaReadAccess.PARTIAL)
            } else {
                picInfoTv.text = "相册权限未授予，请点下方「📂 相册直选(免权)」直接挑图"
                picInfoTv.setTextColor(ClaudeTheme.warnAmber())
                Toast.makeText(this, "可直接使用免权限「相册直选」挑图", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun refreshTriLatches() {
        val now = System.currentTimeMillis()
        val lastWall = snapshotLastWall
        val timeOk = lastWall <= 0L || (now - lastWall) >= 9 * 60_000L
        val picOk = pickedSha256.isNotEmpty() && (pickedVisualQuality?.usable != false)
        val pcConfigured = YumaoPrefs.tailscaleBridgeConfig(this).host.isNotBlank()
        val dsOk = pcConfigured ||
            YumaoPrefs.apiKey(this).isNotBlank() ||
            YumaoPrefs.apiVisionBaseUrl(this).isNotBlank() ||
            geminiVerifiedReceipt?.valid == true
        fun styleLatch(tv: TextView, ok: Boolean, title: String) {
            val prevText = tv.text?.toString().orEmpty()
            val nextText = if (ok) "✓ $title" else "待 · $title"
            tv.text = nextText
            tv.setTextColor(Color.parseColor(if (ok) "#0D8A6A" else "#5A6478"))
            tv.background = GradientDrawable().apply {
                cornerRadius = ClaudeTheme.dp(this@VerificationSubmitActivity, 10).toFloat()
                setColor(Color.parseColor(if (ok) "#ECF8F4" else "#F2F5FA"))
                if (ok) setStroke(ClaudeTheme.dp(this@VerificationSubmitActivity, 1), Color.parseColor("#6EE7B7"))
            }
            if (ok && !prevText.startsWith("✓")) {
                tv.animate().scaleX(1.06f).scaleY(1.06f).setDuration(140L).withEndAction {
                    tv.animate().scaleX(1f).scaleY(1f).setDuration(140L).start()
                }.start()
            }
        }
        styleLatch(latch1Tv, timeOk, "9m 间隔")
        styleLatch(latch2Tv, picOk, if (picOk) "清晰图戳" else "实据图")
        val visReady = YumaoPrefs.apiVisionBaseUrl(this).isNotBlank() && YumaoPrefs.apiVisionModel(this).isNotBlank()
        styleLatch(
            latch3Tv,
            dsOk,
            when {
                geminiVerifiedReceipt?.valid == true -> "Gem严审已过"
                visReady -> "真视觉通道"
                pcConfigured -> "PC冷裁判"
                YumaoPrefs.apiKey(this).isNotBlank() -> "API语义审"
                else -> "本机兜底"
            },
        )
    }

    private fun launchInAppCameraCapture() {
        val hw = AnchorLiveSignalSensor.collectCachedFast(this)
        if (hw.cameraBusy || hw.effectiveCamera) {
            Toast.makeText(
                this,
                "检测到 Gemini Live 正在占用摄像头硬件，请先关闭 Live 画面再拍照或改用「抓近20m截图」",
                Toast.LENGTH_LONG,
            ).show()
        }
        AnchorA11yService.armOwnTransitionGrace(4_000L)
        WindowOverlayGuard.dismissCapsule()
        val outUri = ScreenshotHandoffHelper.createCameraCaptureUri(this)
        pendingCameraUri = outUri
        YumaoPrefs.armConnectingProtectWindow(this, 45)
        val camIntent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
            if (outUri != null) {
                putExtra(MediaStore.EXTRA_OUTPUT, outUri)
                clipData = ClipData.newRawUri("yumao_proof", outUri)
                addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        runCatching { startActivityForResult(camIntent, REQ_CAPTURE_CAMERA) }.onFailure {
            Toast.makeText(this, "未检测到系统相机，可点「抓近20m截图」或「相册直选(免权)」", Toast.LENGTH_SHORT).show()
        }
    }

    private fun handleGeminiReceiptClaim() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clipText = cm?.primaryClip?.let { clip ->
            if (clip.itemCount > 0) clip.getItemAt(0).coerceToText(this)?.toString().orEmpty() else ""
        }.orEmpty()
        if (clipText.contains("YUMAO_PASS", ignoreCase = true) || clipText.contains("YUMAO_FAIL", ignoreCase = true)) {
            applyGeminiReceiptText(clipText)
            return
        }
        val et = EditText(this).apply {
            hint = "粘贴含 [YUMAO_PASS|CODE=K-XXXX|...] 的 Gemini 回复"
            setText(clipText.take(400))
        }
        AlertDialog.Builder(this)
            .setTitle("核销 Gemini 严审回执")
            .setView(et)
            .setPositiveButton("验证回执") { _, _ ->
                applyGeminiReceiptText(et.text.toString())
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun applyGeminiReceiptText(raw: String) {
        val activeCh = YumaoPrefs.activeChallengeState(this)
        val burned = YumaoPrefs.burnedChallengeCodes(this)
        val r = VerificationUpgradeEngine.parseAndVerifyGeminiReceipt(
            rawText = raw,
            activeChallenge = activeCh,
            burnedCodes = burned,
            nowWallMs = System.currentTimeMillis(),
        )
        if (!r.valid) {
            showFeedback("Gemini 回执核验失败：${r.reason}", isError = true, stepOverride = 3)
            return
        }
        geminiVerifiedReceipt = r
        auditCol.visibility = View.GONE
        showFeedback("已核销 Gemini 挑战码 ${r.code}（评分 ${r.score}）！请回第 2 步补一句描述后点交卷即可通关。", isError = false, stepOverride = 3)
        if (::bodyEt.isInitialized && bodyEt.text.toString().trim().length < 4) {
            bodyEt.setText("Gemini已核验${r.code}：完成$activeSliceProofSpec")
        }
        refreshTriLatches()
        switchToStep(1, animate = true)
    }

    private fun refreshCats() {
        catViews.forEach { (cat, tv) ->
            val active = cat == selectedCategory
            tv.setTextColor(if (active) Color.WHITE else ClaudeTheme.inkPrimary(false))
            tv.background = ClaudeTheme.buttonBackground(
                this,
                if (active) ClaudeTheme.signalAccent() else ClaudeTheme.softPillColor(false),
                ClaudeTheme.rippleTintColor(false),
                radiusDp = 999,
            )
        }
    }

    private fun refreshStarChips() {
        starViews.forEach { (id, tv) ->
            val active = id == selectedStarId
            tv.setTextColor(if (active) Color.WHITE else ClaudeTheme.inkBody(false))
            tv.background = ClaudeTheme.buttonBackground(
                this,
                if (active) ClaudeTheme.sapphire() else ClaudeTheme.softPillColor(false),
                ClaudeTheme.rippleTintColor(false),
                radiusDp = 999,
            )
        }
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
        TelemetryBlackbox.markScreenEnter(this, "verify", "step=$currentStepIndex")
        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ServiceRevivalCoordinator.reviveAllBackgroundMonitors(this, "verify_submit")
        WindowOverlayGuard.dismissCapsule()
        WindowOverlayGuard.dismissInterceptOverlays()
        mainHandler.removeCallbacks(stage2AndBackpressureTicker)
        mainHandler.postDelayed(stage2AndBackpressureTicker, 1_000L)
        if (appliedThemeSig != ClaudeTheme.activeThemeSignature(this)) {
            recreate()
        }
    }

    override fun onPause() {
        mainHandler.removeCallbacks(stage2AndBackpressureTicker)
        AnchorA11yService.ownUiResumed = false
        TelemetryBlackbox.recordScreenExit(
            this,
            "verify",
            if (committed) "passed" else "abandoned",
            "step=$currentStepIndex retries=$rubricRetries",
        )
        if (pendingCameraUri == null) {
            WindowOverlayGuard.showOrUpdateCapsule(this)
        }
        super.onPause()
    }

    override fun onStop() {
        AnchorA11yService.verificationOrQuizShowing = false
        super.onStop()
    }

    override fun onDestroy() {
        AnchorA11yService.verificationOrQuizShowing = false
        mainHandler.removeCallbacksAndMessages(null)
        bgExec.shutdownNow()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (!handleBackAttempt()) return
        super.onBackPressed()
    }

    private fun handleBackAttempt(): Boolean {
        val strict = YumaoPrefs.sanctuaryMode(this) == SanctuaryEnforcementMode.STRICT_PORTAL
        if (!::honestStopBtn.isInitialized) { finish(); return true }
        if (strict && YumaoPrefs.pendingVerifyRequired(this)) {
            YumaoVoiceSpeaker.triggerAlertFeedback(this, longArrayOf(0L, 140L, 70L, 140L), toneLevel = 1)
            switchToStep(3, animate = true)
            showFeedback("严格模式待核销：不可直接划走！请完成硬验收，或点击「诚实止损归档」。", isError = true, stepOverride = 3)
            Toast.makeText(this, "严格模式待核销：请交实据或诚实止损", Toast.LENGTH_LONG).show()
            return false
        }
        finish()
        return true
    }

    private fun performHonestStopAndRestart() {
        val now = System.currentTimeMillis()
        val today = YumaoDb.todayKey(now)
        val used = YumaoPrefs.todayHonestStopCount(this, today)
        if (!ProofOfThoughtVerifierEngine.canUseHonestStop(used)) {
            YumaoVoiceSpeaker.triggerAlertFeedback(this, longArrayOf(0L, 260L, 90L, 260L), toneLevel = 2)
            showFeedback("今日「诚实止损」已达 ${StrictEnforcementEngine.MAX_HONEST_STOPS_PER_DAY} 次硬上限！请回到第 3 步完成冷裁判或点第 1 步「连刷 6 题快通」。", isError = true, stepOverride = 3)
            Toast.makeText(this, "今日诚实止损已满 2 次，不可再用", Toast.LENGTH_LONG).show()
            return
        }
        YumaoPrefs.incrementTodayHonestStopCount(this, today)
        val db = YumaoDb.get(this)
        val curAnchor = YumaoPrefs.pinnedFocusAnchor12(this).ifBlank { "降阶 10m 起手" }
        YumaoDb.persistAsync {
            db.logDispatchEvent(
                channel = "one_box_verify_10m",
                target = "诚实止损归档 (${used + 1}/${StrictEnforcementEngine.MAX_HONEST_STOPS_PER_DAY}) · ${curAnchor.take(16)}",
                outcome = DispatchOutcome.PENALIZED,
                durationSec = 0,
                bankDeltaMin = 0,
                verdictText = "放弃本轮空白核销（0 奖励）并切回 10m 重启",
                nowWallMs = now,
            )
        }
        YumaoPrefs.setPendingVerifyRequired(this, false)
        YumaoPrefs.setPendingVerifyRewardMin(this, 0)
        YumaoPrefs.setConsecutiveVerifyFailCount(this, 0)
        YumaoPrefs.setActiveChallengeState(this, null)
        YumaoPrefs.clearEscalationState(this, now)
        MicroBlockService.stop(this)
        Toast.makeText(this, "已记红账归档（余 ${StrictEnforcementEngine.MAX_HONEST_STOPS_PER_DAY - used - 1} 次），请重新设定具体 10m 动作！", Toast.LENGTH_LONG).show()
        finish()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_THINKING) {
            // A practice return can only supply a clue. Never write into the evidence field or consume a challenge.
            val own = data?.getStringExtra("own_question").orEmpty().take(100)
            val valid = boundFocusId == YumaoPrefs.activeFocusSliceId(this) &&
                io.github.ccch1mneyyy.dsh_app.fish.anchor.core.StudySettlement.matches(
                    boundChallenge, YumaoPrefs.activeChallengeState(this), boundFocusId)
            if (resultCode == RESULT_OK && own.isNotBlank() && ::step1FeedbackTv.isInitialized &&
                currentStepIndex in 0..1 && ThinkingPractice.canReturn(data?.getStringExtra("practice_scope").orEmpty(),
                    practiceScope(), !valid, committed)) {
                switchToStep(1, animate = true)
                showFeedback("你刚问「$own」\n现在能拿出哪一条原始记录作证？", isError = false, stepOverride = 1)
            }
            return
        }
        if (requestCode == REQ_QUIZ_SPRINT_VERIFY) {
            if (resultCode == RESULT_OK) {
                setResult(RESULT_OK)
                finish()
                return
            }
            backpressureStartWallMs = System.currentTimeMillis()
            return
        }
        if (resultCode != RESULT_OK) {
            if (requestCode == REQ_CAPTURE_CAMERA) {
                pendingCameraUri = null
                if (::picInfoTv.isInitialized) {
                    picInfoTv.text = "已取消拍照，可重新拍照或点「相册直选(免权)」"
                    picInfoTv.setTextColor(ClaudeTheme.inkMuted(false))
                }
            }
            return
        }
        if (requestCode == REQ_SPEECH_INPUT) {
            val spoken = data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim().orEmpty()
            if (spoken.isNotEmpty()) {
                val targetEt = if (voiceTargetIsStage2 && ::stage2Et.isInitialized) stage2Et else bodyEt
                val cur = targetEt.text.toString().trim()
                val next = if (cur.isEmpty()) spoken else "$cur $spoken"
                targetEt.setText(next)
                targetEt.setSelection(next.length)
                backpressureStartWallMs = System.currentTimeMillis()
            }
            return
        }
        if (requestCode == REQ_CAPTURE_CAMERA) {
            val uri = pendingCameraUri ?: data?.data
            pendingCameraUri = null
            @Suppress("DEPRECATION")
            val thumb = data?.extras?.get("data") as? Bitmap
            picInfoTv.text = "正在后台校验直拍照片清晰度与 SHA-256…"
            picInfoTv.setTextColor(ClaudeTheme.inkMuted(false))
            bgExec.execute {
                var handled = false
                if (uri != null) {
                    val proof = ScreenshotHandoffHelper.computeProofForUri(this@VerificationSubmitActivity, uri, "页内直拍", System.currentTimeMillis())
                    if (proof != null) {
                        val bmp = contentResolver.openInputStream(uri)?.use { stream ->
                            BitmapFactory.decodeStream(stream, null, BitmapFactory.Options().apply { inSampleSize = 4 })
                        }
                        if (bmp != null) {
                            mainHandler.post {
                                if (!isDestroyed && !isFinishing) {
                                    applyPickedImageBitmap(uri, proof.sizeKb, proof.sha256, proof.modifiedWallMs, bmp, "页内直拍", proof.aHash, proof.visualQuality)
                                }
                            }
                            handled = true
                        }
                    }
                }
                if (!handled && thumb != null) {
                    val baos = ByteArrayOutputStream()
                    thumb.compress(Bitmap.CompressFormat.JPEG, 90, baos)
                    val bytes = baos.toByteArray()
                    val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
                    val aHash = computeAHash(thumb)
                    val vq = ScreenshotHandoffHelper.evaluateBitmapVisualQuality(thumb)
                    mainHandler.post {
                        if (!isDestroyed && !isFinishing) {
                            applyPickedImageBitmap(uri, (bytes.size / 1024).coerceAtLeast(1), sha, System.currentTimeMillis(), thumb, "页内直拍", aHash, vq)
                        }
                    }
                    handled = true
                }
                if (!handled) {
                    val recovered = ScreenshotHandoffHelper.queryLatestYumaoCameraCapture(this@VerificationSubmitActivity)
                    if (recovered != null) {
                        val bmp = contentResolver.openInputStream(recovered.uri)?.use { stream ->
                            BitmapFactory.decodeStream(stream, null, BitmapFactory.Options().apply { inSampleSize = 4 })
                        }
                        if (bmp != null) {
                            mainHandler.post {
                                if (!isDestroyed && !isFinishing) {
                                    applyPickedImageBitmap(recovered.uri, recovered.sizeKb, recovered.sha256, recovered.modifiedWallMs, bmp, "页内直拍", recovered.aHash, recovered.visualQuality)
                                }
                            }
                            handled = true
                        }
                    }
                }
                if (!handled) {
                    mainHandler.post {
                        if (!isDestroyed && !isFinishing) {
                            picInfoTv.text = "未能读取相机照片，请点「相册直选(免权)」直接选取刚拍照片"
                            picInfoTv.setTextColor(ClaudeTheme.vermilion())
                        }
                    }
                }
            }
            return
        }
        if (requestCode != REQ_PICK_IMAGE) return
        val uri = data?.data ?: return
        picInfoTv.text = "正在后台解码图片与指纹校验…"
        picInfoTv.setTextColor(ClaudeTheme.inkMuted(false))
        bgExec.execute {
            val proof = ScreenshotHandoffHelper.computeProofForUri(this@VerificationSubmitActivity, uri, "相册选图", System.currentTimeMillis())
            if (proof == null) {
                mainHandler.post {
                    if (!isDestroyed && !isFinishing) {
                        picInfoTv.text = "所选图片不可读取或文件为空，请换一张图"
                        picInfoTv.setTextColor(ClaudeTheme.vermilion())
                    }
                }
                return@execute
            }
            val modifiedMs = runCatching {
                contentResolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_LAST_MODIFIED), null, null, null)?.use { c ->
                    if (c.moveToFirst() && !c.isNull(0)) ScreenshotHandoffHelper.normalizeMediaTimestampWallMs(c.getLong(0)) else proof.modifiedWallMs
                } ?: proof.modifiedWallMs
            }.getOrDefault(proof.modifiedWallMs)
            val bmp = runCatching {
                contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, BitmapFactory.Options().apply { inSampleSize = 4 })
                }
            }.getOrNull()
            if (bmp == null) {
                mainHandler.post {
                    if (!isDestroyed && !isFinishing) {
                        picInfoTv.text = "图片解码失败，请换一张截图"
                        picInfoTv.setTextColor(ClaudeTheme.vermilion())
                    }
                }
                return@execute
            }
            mainHandler.post {
                if (!isDestroyed && !isFinishing) {
                    applyPickedImageBitmap(uri, proof.sizeKb, proof.sha256, modifiedMs, bmp, "相册选图", proof.aHash, proof.visualQuality)
                }
            }
        }
    }

    private fun applyPickedImageBitmap(
        uri: Uri?,
        sizeKb: Int,
        sha: String,
        modifiedMs: Long,
        bmp: Bitmap,
        sourceTag: String,
        precomputedAHash: String? = null,
        precomputedVq: VisualProofQualityResult? = null,
    ) {
        val aHash = precomputedAHash ?: computeAHash(bmp)
        val vq = precomputedVq ?: ScreenshotHandoffHelper.evaluateBitmapVisualQuality(bmp)
        pickedUri = uri
        pickedSha256 = sha
        pickedAHash = aHash
        pickedModifiedWallMs = modifiedMs
        pickedVisualQuality = vq
        previewIv.setImageBitmap(bmp)
        previewIv.visibility = View.VISIBLE
        auditCol.visibility = View.GONE
        if (!vq.usable) {
            picInfoTv.text = "纹理拦截：${vq.rejectReason}"
            picInfoTv.setTextColor(ClaudeTheme.vermilion())
        } else {
            picInfoTv.text = "$sourceTag 就绪 (${sizeKb}KB · ${vq.qualityLabel})"
            picInfoTv.setTextColor(ClaudeTheme.signalAccent())
        }
        refreshTriLatches()
        hideAllFeedback()
    }

    private fun computeAHash(bmp: Bitmap): String {
        val small = Bitmap.createScaledBitmap(bmp, 8, 8, true)
        val pixels = IntArray(64)
        var idx = 0
        for (y in 0 until 8) {
            for (x in 0 until 8) {
                val px = small.getPixel(x, y)
                pixels[idx++] = (Color.red(px) * 30 + Color.green(px) * 59 + Color.blue(px) * 11) / 100
            }
        }
        return HardVerificationEngine.compute64BitAHashFromGrayscale8x8(pixels)
    }

    private fun launchSpeechDictation(forStage2: Boolean) {
        voiceTargetIsStage2 = forStage2
        backpressureStartWallMs = System.currentTimeMillis()
        YumaoPrefs.armConnectingProtectWindow(this, 30)
        val intent = Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
            putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, if (forStage2) "用大白话口述 Stage 2 因果推导" else "用大白话口述你刚才做了哪页哪题")
        }
        runCatching { startActivityForResult(intent, REQ_SPEECH_INPUT) }.onFailure {
            Toast.makeText(this, "未找到系统语音识别组件，请直接使用豆包输入法语音键", Toast.LENGTH_LONG).show()
        }
    }

    private fun submitOneBox() {
        if (submittingAsync) return
        val now = System.currentTimeMillis()
        backpressureStartWallMs = now
        val bodyClean = bodyEt.text.toString().trim()
        val auditAnswerSnapshot = auditEt.text.toString()
        val pastedAny = bodyEt.pastedSuspected || auditEt.pastedSuspected
        val geminiReceipt = geminiVerifiedReceipt
        val hasPic = pickedSha256.isNotEmpty()
        val strictModeNow = YumaoPrefs.sanctuaryMode(this) == SanctuaryEnforcementMode.STRICT_PORTAL
        val prevFails = YumaoPrefs.consecutiveVerifyFailCount(this)
        if (strictModeNow && prevFails >= 2 && !hasPic && geminiReceipt?.valid != true) {
            val verdict = StrictEnforcementEngine.evaluateVerifyFailure(prevFails + 1, strictModeNow)
            applyStrictFailureVerdict(verdict, "连续失败已锁纯文字通道：请点上方「页内直拍书桌」或核销 @BrainOS 严审回执。", stepOverride = 1)
            return
        }
        if (dsRejectCount > 0 && geminiReceipt == null) {
            if (!VerificationUpgradeEngine.isSubstantiveFollowUpRevision(lastRejectedBodyText, bodyClean)) {
                val nextFails = prevFails + 1
                YumaoPrefs.setConsecutiveVerifyFailCount(this, nextFails)
                val verdict = StrictEnforcementEngine.evaluateVerifyFailure(nextFails, strictModeNow)
                applyStrictFailureVerdict(verdict, "禁止原样连点白嫖：请补充具体数字/公式/错因（新增 ≥6 字不同字符），或改交图/刷 6 题快通。", stepOverride = 1)
                return
            }
        }
        submittingAsync = true
        showFeedback("正在校验指纹与入场条件…", isError = false, stepOverride = 1)
        val app = applicationContext ?: this
        bgExec.execute {
            val db = YumaoDb.get(app)
            val activeCh = YumaoPrefs.activeChallengeState(app)
            val recentNotes = db.listVerificationUnits(1, 8).map { it.noteText }
            val oneBoxInput = OneBoxVerificationInput(
                bodyText = bodyClean,
                category = selectedCategory,
                hasScreenshot = hasPic,
                screenshotSha256 = pickedSha256,
                screenshotAHash = pickedAHash,
                screenshotModifiedWallMs = pickedModifiedWallMs,
                recentSha256s = db.listRecentScreenshotHashes(limit = 20),
                recentAHashes = db.listRecentVerificationAHashes(limit = 12),
                lastVerifyWallMs = db.lastVerificationWallMs(),
                consecutiveTextOnlyCount = YumaoPrefs.consecutiveTextOnlyVerifyCount(app),
                rollSeed = promptSeed,
                randomAuditAnswer = auditAnswerSnapshot,
                nowWallMs = now,
                recent10mEntertainmentMin = (activeCh?.unauthorizedSec ?: 0) / 60,
                recentBodyTexts = recentNotes,
                challengeTainted = (activeCh?.status == ChallengeCodeStatus.TAINTED),
                challengeOffenderPkg = activeCh?.taintOffenderPkg.orEmpty(),
                visualQualityPassed = pickedVisualQuality?.usable ?: true,
                visualRejectReason = pickedVisualQuality?.rejectReason.orEmpty(),
                firstSlotIcebreaker = (verifiedTodayCount == 0),
                geminiReceiptVerified = (geminiReceipt?.valid == true),
            )
            val geminiRes = if (geminiReceipt != null && geminiReceipt.valid) {
                HardVerificationEngine.validateOneBox(oneBoxInput)
            } else null
            val stage1 = if (geminiRes == null) {
                ProofOfThoughtVerifierEngine.validateStage1Entry(
                    Stage1EntryInput(
                        oneBoxInput = oneBoxInput,
                        sliceProofSpec = activeSliceProofSpec,
                        pastedSuspected = pastedAny,
                        expectedHandwrittenNonce = currentHandwrittenNonce,
                    ),
                )
            } else null

            mainHandler.post {
                submittingAsync = false
                if (isDestroyed || isFinishing) return@post
                if (geminiRes != null && geminiReceipt != null) {
                    if (!geminiRes.passed) {
                        val nextFails = prevFails + 1
                        YumaoPrefs.setConsecutiveVerifyFailCount(this@VerificationSubmitActivity, nextFails)
                        applyStrictFailureVerdict(StrictEnforcementEngine.evaluateVerifyFailure(nextFails, strictModeNow), geminiRes.reason, stepOverride = 1)
                        return@post
                    }
                    commitVerifiedUnit(geminiRes, hasPic, bodyClean, System.currentTimeMillis(), trackCode = "exec")
                    return@post
                }
                if (stage1 != null && !stage1.proceedToStage2) {
                    bodyEt.resetPasteFlag()
                    auditEt.resetPasteFlag()
                    val nextFails = YumaoPrefs.consecutiveVerifyFailCount(this@VerificationSubmitActivity) + 1
                    YumaoPrefs.setConsecutiveVerifyFailCount(this@VerificationSubmitActivity, nextFails)
                    val verdict = StrictEnforcementEngine.evaluateVerifyFailure(nextFails, strictModeNow)
                    TelemetryBlackbox.recordTrace(this@VerificationSubmitActivity, "verify", "stage1_reject", stage1.rejectReason)
                    applyStrictFailureVerdict(verdict, stage1.rejectReason, stepOverride = 1)
                    return@post
                }
                lastSubmittedBodyClean = bodyClean
                enterStage2Probe(bodyClean, isFreshVariant = false)
            }
        }
    }

    private fun submitStage2LocalInstant() {
        if (currentProbe == null) {
            enterStage2Probe(lastSubmittedBodyClean.ifBlank { activeSliceProofSpec }, isFreshVariant = false)
            return
        }
        val probe = currentProbe ?: return
        if (submittingAsync) return
        val answer = stage2Et.text.toString()
        val elapsed = ((System.currentTimeMillis() - stage2StartWallMs) / 1000L).toInt().coerceAtLeast(stage2ElapsedSec)
        val pasted = stage2Et.pastedSuspected
        val strictModeNow = YumaoPrefs.sanctuaryMode(this) == SanctuaryEnforcementMode.STRICT_PORTAL
        val verdict = ProofOfThoughtVerifierEngine.evaluateStage2ProbeAnswer(
            probe = probe,
            userAnswer = answer,
            elapsedSec = elapsed,
            pastedSuspected = pasted,
            usedScaffoldPreviously = usedScaffoldInSession,
            strictMode = strictModeNow,
        )
        handleStage2VerdictOnUi(probe, verdict, elapsed, System.currentTimeMillis())
    }

    private fun enterStage2Probe(bodyClean: String, isFreshVariant: Boolean) {
        submittingAsync = true
        switchToStep(2, animate = true)
        showFeedback(if (isFreshVariant) "正在抽取 1 道同阶新变式独立重考…" else "Step 2 实据达标 · 正在生成现场反考追问…", isError = false, stepOverride = 2)
        YumaoApiAgent.generateAdversarialProbeAsync(
            context = this,
            noteText = bodyClean,
            imageUri = pickedUri,
            proofSpec = activeSliceProofSpec,
            expectedHandwrittenNonce = currentHandwrittenNonce,
        ) { probe ->
            mainHandler.post {
                submittingAsync = false
                if (isDestroyed || isFinishing) return@post
                currentProbe = probe
                rubricRetries = 0
                currentVerifyStage = if (isFreshVariant) VerifyStage.FRESH_VARIANT_RETEST else VerifyStage.STAGE2_ADVERSARIAL_PROBE
                stage2StartWallMs = System.currentTimeMillis()
                stage2ElapsedSec = 0
                backpressureStartWallMs = stage2StartWallMs
                lastSpokenBackpressureStage = 0
                scaffoldBox.visibility = View.GONE
                stage2OfflineRescueBox.visibility = View.GONE
                stage2Et.setText("")
                stage2Et.resetPasteFlag()
                val tag = if (probe.isOfflineFallback) "本机硬题" else "AI追问"
                stage2TitleTv.text = if (isFreshVariant) "STEP 3 · 新变式独立重考（$tag）" else "STEP 3 · 冷裁判反考证明（$tag）"
                stage2RouteBadgeTv.text = resolveJudgeRouteLabel()
                stage2QuestionTv.text = probe.question
                hideAllFeedback()
                stage2Et.requestFocus()
            }
        }
    }

    private fun submitStage2Probe() {
        val probe = currentProbe ?: run {
            enterStage2Probe(lastSubmittedBodyClean.ifBlank { activeSliceProofSpec }, isFreshVariant = false)
            return
        }
        if (submittingAsync) return
        val answer = stage2Et.text.toString()
        val elapsed = ((System.currentTimeMillis() - stage2StartWallMs) / 1000L).toInt().coerceAtLeast(stage2ElapsedSec)
        val pasted = stage2Et.pastedSuspected
        val strictModeNow = YumaoPrefs.sanctuaryMode(this) == SanctuaryEnforcementMode.STRICT_PORTAL
        submittingAsync = true
        showFeedback("冷裁判正在按 R1-R4 标准审阅（PC → 手机 API → 本机三层兜底）…", isError = false, stepOverride = 2)

        YumaoApiAgent.gradeAdversarialProbeAsync(
            context = this,
            probe = probe,
            userAnswer = answer,
            elapsedSec = elapsed,
            pastedSuspected = pasted,
            usedScaffoldPreviously = usedScaffoldInSession,
            strictMode = strictModeNow,
            attempts = rubricRetries,
        ) { verdict ->
            mainHandler.post {
                submittingAsync = false
                if (isDestroyed || isFinishing || currentProbe !== probe) return@post
                if (answer != stage2Et.text.toString()) {
                    hideAllFeedback()
                    return@post
                }
                handleStage2VerdictOnUi(probe, verdict, elapsed, System.currentTimeMillis())
            }
        }
    }

    private fun handleStage2VerdictOnUi(
        probe: AdversarialProbe,
        verdict: Stage2Verdict,
        elapsed: Int,
        now: Long,
    ) {
        stage2Et.resetPasteFlag()
        if (committed || boundFocusId != YumaoPrefs.activeFocusSliceId(this) ||
            boundChallenge != YumaoPrefs.activeChallengeState(this)?.code) {
            Toast.makeText(this, "此轮已处理或焦点已变化，请核对当前任务", Toast.LENGTH_LONG).show()
            return
        }
        if (!verdict.needsEvidence && verdict.retryCount > 0) {
            rubricRetries = verdict.retryCount
            usedScaffoldInSession = true
        }
        if (verdict.needsEvidence || (verdict.retryCount == 1 && verdict.defectCodes.isNotEmpty())) {
            backpressureStartWallMs = now
            stage2OfflineRescueBox.visibility = if (verdict.needsEvidence) View.VISIBLE else View.GONE
            val defectMap = mapOf(
                "R1_DRIFT" to "跑题/漏前提",
                "R2_BUZZWORD" to "空泛套话",
                "R3_LOGIC_GAP" to "因果断层",
                "R4_UNVERIFIED" to "缺核验依据",
            )
            val defectLabels = verdict.defectCodes.mapNotNull { defectMap[it] }.distinct()
            val claritySuffix = buildString {
                if (defectLabels.isNotEmpty()) {
                    append("\n判定卡点：").append(defectLabels.joinToString(" · "))
                }
                append("\n通过写法：具体前提/数字 + 因为…所以… + 1 个可核对动作/结果")
            }
            TelemetryBlackbox.recordTrace(
                this,
                "verify",
                if (verdict.needsEvidence) "stage2_needs_evidence" else "stage2_retry_${verdict.retryCount}",
                defectLabels.joinToString(",").ifBlank { verdict.feedback },
                elapsed,
            )
            showFeedback("${verdict.feedback}$claritySuffix", isError = !verdict.needsEvidence, stepOverride = 2)
            return
        } else {
            stage2OfflineRescueBox.visibility = View.GONE
        }
        val db = YumaoDb.get(this)
        val today = YumaoDb.todayKey(now)
        val strictModeNow = YumaoPrefs.sanctuaryMode(this) == SanctuaryEnforcementMode.STRICT_PORTAL
        when (verdict.category) {
            GymAttemptCategory.INDEPENDENT_PASS -> {
                TelemetryBlackbox.recordTrace(this, "verify", "stage2_pass", probe.skillCode, elapsed)
                val ruleText = verdict.extractedIfThenRule.ifBlank { "IF 验收反考 -> THEN 先圈死边界前提" }
                val stabilityH = if (usedScaffoldInSession) 24.0 else 48.0
                val newAsset = FsrsCognitiveAsset(
                    id = "fsrs_v23_${now}",
                    kind = MemoryAssetKind.VERIFY_WEAKNESS,
                    topic = probe.sourceTopic.ifBlank { activeSliceProofSpec.take(16) },
                    promptStem = probe.question.take(180),
                    variantQuestion = probe.question.take(180),
                    expectedAnswer = probe.expectedAnchors.take(3).joinToString(","),
                    ifThenRule = ruleText,
                    stabilityHours = stabilityH,
                    difficulty = if (usedScaffoldInSession) 5.5 else 4.8,
                    reps = 1,
                    lapses = 0,
                    nextDueWallMs = now + stabilityH.toLong() * UnifiedFsrsMemoryEngine.HOUR_MS,
                    createdAtWallMs = now,
                )
                YumaoDb.persistAsync {
                    runCatching {
                        db.upsertFsrsAsset(newAsset)
                        db.logThinkingSession(
                            dayKey = today,
                            mode = "verify_stage2",
                            tier = if (usedScaffoldInSession) "L1_REFLEX" else "L2_MULTIFACTOR",
                            elapsedSec = elapsed,
                            timingVerdict = "ON_PACE",
                            scaffoldUsed = usedScaffoldInSession,
                            independentPass = !usedScaffoldInSession,
                        )
                    }
                }
                val fakeOneBox = OneBoxVerificationResult(
                    passed = true,
                    needsRandomAudit = false,
                    auditPrompt = "",
                    bonusBankMin = if (usedScaffoldInSession) minOf(2, verdict.bonusBankMin) else verdict.bonusBankMin,
                    reason = verdict.feedback,
                )
                val track = if (usedScaffoldInSession) "understand" else "independent"
                commitVerifiedUnit(
                    fakeOneBox,
                    pickedSha256.isNotEmpty(),
                    lastSubmittedBodyClean.ifBlank { bodyEt.text.toString().trim() },
                    now,
                    trackCode = track,
                )
            }
            GymAttemptCategory.GENUINE_MISCONCEPTION -> {
                if (verdict.downshiftChoices.isEmpty()) {
                    val ruleText = verdict.extractedIfThenRule.ifBlank { "IF ${probe.sourceTopic} 卡住 -> THEN ${probe.scaffoldHint.take(50)}" }
                    val missAsset = FsrsCognitiveAsset(
                        id = "fsrs_miss_${now}",
                        kind = MemoryAssetKind.VERIFY_WEAKNESS,
                        topic = probe.sourceTopic.ifBlank { activeSliceProofSpec.take(16) },
                        promptStem = probe.question.take(180),
                        variantQuestion = probe.question.take(180),
                        expectedAnswer = probe.expectedAnchors.take(3).joinToString(","),
                        ifThenRule = ruleText,
                        stabilityHours = 2.0,
                        difficulty = 6.2,
                        reps = 0,
                        lapses = 1,
                        nextDueWallMs = now + 2 * UnifiedFsrsMemoryEngine.HOUR_MS,
                        createdAtWallMs = now,
                    )
                    YumaoDb.persistAsync {
                        runCatching {
                            db.upsertFsrsAsset(missAsset)
                            db.logThinkingSession(
                                dayKey = today,
                                mode = "verify_stage2",
                                tier = "L1_REFLEX",
                                elapsedSec = elapsed,
                                timingVerdict = "SCAFFOLD_NEEDED",
                                scaffoldUsed = true,
                                independentPass = false,
                            )
                        }
                    }
                }
                currentVerifyStage = VerifyStage.SCAFFOLD_RECOVERY
                scaffoldBox.visibility = View.VISIBLE
                scaffoldHintTv.text = verdict.feedback + "\n提示：" + probe.scaffoldHint
                backpressureStartWallMs = now
                scaffoldChoicesCol.removeAllViews()
                val stepChoices = verdict.downshiftChoices.ifEmpty { probe.scaffoldChoices }
                stepChoices.forEachIndexed { idx, ch ->
                    val btn = ClaudeTheme.makeGhostChip(this, false, "${idx + 1}. $ch") {
                        if (verdict.downshiftChoices.isNotEmpty() || idx == probe.scaffoldCorrectIndex) {
                            Toast.makeText(this, "✓ 已确认切入方向！请点下方按钮独立过 1 道新变式", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(this, "再看一眼提示：${probe.scaffoldHint}", Toast.LENGTH_LONG).show()
                        }
                    }
                    scaffoldChoicesCol.addView(btn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = ClaudeTheme.dp(this@VerificationSubmitActivity, 4) })
                }
                hideAllFeedback()
                if (::wizardScroll.isInitialized) {
                    wizardScroll.post { wizardScroll.smoothScrollTo(0, scaffoldBox.top) }
                }
            }
            GymAttemptCategory.BLUFF_OR_RUSH -> {
                val nextFails = YumaoPrefs.consecutiveVerifyFailCount(this) + 1
                YumaoPrefs.setConsecutiveVerifyFailCount(this, nextFails)
                val sv = StrictEnforcementEngine.evaluateVerifyFailure(nextFails, strictModeNow)
                applyStrictFailureVerdict(sv, verdict.feedback, stepOverride = 2)
            }
        }
    }

    private fun loadFreshVariantRetest() {
        usedScaffoldInSession = true
        promptSeed += 17
        val topic = lastSubmittedBodyClean.ifBlank { activeSliceProofSpec }
        enterStage2Probe(topic, isFreshVariant = true)
    }

    private fun commitVerifiedUnit(
        res: OneBoxVerificationResult,
        hasPic: Boolean,
        bodyClean: String,
        now: Long,
        trackCode: String = "independent",
    ) {
        val app = applicationContext ?: this
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = now }
        val period = if (cal.get(Calendar.HOUR_OF_DAY) < 14) "am" else "pm"
        val auditClean = auditEt.text.toString().trim()
        val picUriStr = pickedUri?.toString().orEmpty()
        val picShaSnap = pickedSha256
        val picAHashSnap = pickedAHash
        val activeSliceId = YumaoPrefs.activeFocusSliceId(this)
        val starIdSnap = selectedStarId
        val catSnap = selectedCategory
        val proofSpecSnap = activeSliceProofSpec
        val gemNext = geminiVerifiedReceipt?.nextAnchor12.orEmpty().trim()
        val bpText = gemNext.ifBlank { breakpointEt.text.toString().trim() }.ifBlank { bodyClean.take(48) }

        if (committed) return
        if (boundFocusId != activeSliceId || !YumaoPrefs.consumeStudyChallenge(this, boundChallenge, boundFocusId, now)) {
            Toast.makeText(this, "任务或挑战已变化，本次未重复结算。请返回当前任务核对。", Toast.LENGTH_LONG).show()
            return
        }
        committed = true
        mainHandler.removeCallbacks(stage2AndBackpressureTicker)
        MicroBlockService.stop(this)
        YumaoPrefs.advanceActiveHorizonSlots(this, deltaSlots = 1, newBreakpoint10s = bpText.take(48))
        YumaoPrefs.recordVerificationVisualType(this, hasScreenshot = hasPic)
        YumaoPrefs.recordVerificationTrackCount(this, YumaoDb.todayKey(now), trackCode)
        YumaoPrefs.resetConsecutiveLockHits(this)
        YumaoPrefs.setSilentFlipUntilWallMs(this, 0L)
        YumaoPrefs.clearEscalationState(this, now)
        RefreezeAlarmReceiver.cancelEscalationTick(this)

        val actualAward = res.bonusBankMin + YumaoPrefs.pendingVerifyRewardMin(this)
        YumaoPrefs.setPendingVerifyRequired(this, false)
        YumaoPrefs.setPendingVerifyRewardMin(this, 0)
        YumaoPrefs.setConsecutiveVerifyFailCount(this, 0)
        YumaoPrefs.setAiUnverifiedStreakSec(this, 0)
        YumaoPrefs.setLastProductiveProgressWallMs(this, now)
        YumaoPrefs.setMandatoryTakeoverPending(this, false)
        YumaoPrefs.setL0RecoveryUntilWallMs(this, now + 3 * 60_000L)
        YumaoPrefs.setActiveSliceProofSpec(this, "")
        val bpSnap = TaskBreakpointSnapshot(
            taskTitle = proofSpecSnap.ifBlank { bodyClean.take(24) },
            exactLocation = bodyClean.take(48),
            next10sAction = bpText,
            savedAtWallMs = now,
        )
        YumaoPrefs.setLastBreakpointJson(this, EnergyAndBreakpointEngine.encodeBreakpoint(bpSnap))
        YumaoVoiceSpeaker.triggerAlertFeedback(this, longArrayOf(0L, 65L, 45L, 85L), toneLevel = 1)
        val (newBal, finalAward) = YumaoPrefs.creditStudy(this, actualAward, now)
        val finalChNote = if (finalAward == 0) " · 本次仅记学习" else " · 实际入账 +${finalAward}m"
        if (activeSliceId.isNotBlank() && YumaoPrefs.activeFocusSliceId(this) == activeSliceId) {
            YumaoPrefs.setActiveFocusSliceId(this, "")
            YumaoPrefs.setActiveFocusSliceStarNodeId(this, "")
        }
        if (finalAward > 0) YumaoPrefs.addTodayEarnedTokenMin(this, YumaoDb.todayKey(now), finalAward)
        if (gemNext.isNotEmpty()) YumaoPrefs.setPinnedFocusAnchor12(this, gemNext.take(12))

        YumaoDb.persistAsync {
            runCatching {
                val db = YumaoDb.get(app)
                db.recordVerificationUnit(
                    period = period,
                    noteText = bodyClean,
                    screenshotUri = picUriStr,
                    screenshotHash = picShaSnap,
                    unitMinutes = 10,
                    bankAwardMin = finalAward,
                    nowWallMs = now,
                )
                db.insertLifeLedgerEntry(
                    entryType = LedgerEntryType.VERIFY_10M,
                    category = catSnap,
                    title = bodyClean.take(44),
                    doneSlot = bodyClean,
                    thoughtSlot = auditClean.ifBlank { "四轨标记：$trackCode" },
                    nextSlot = "",
                    screenshotUri = picUriStr,
                    screenshotAHash = picAHashSnap,
                    durationMin = 10,
                    nowWallMs = now,
                )
                db.incrementStarNodeOnVerification(nodeId = starIdSnap, addLiveMin = 10)
                if (activeSliceId.isNotBlank()) {
                    db.markPlanSliceDone(activeSliceId, true)
                } else {
                    val firstOpen = db.listTodaySlices().firstOrNull { it.status == "open" }
                    if (firstOpen != null) db.markPlanSliceDone(firstOpen.id, true)
                }
                val nextOpen = db.listTodaySlices().firstOrNull { it.status == "open" }
                if (gemNext.isEmpty()) {
                    YumaoPrefs.setPinnedFocusAnchor12(app, nextOpen?.title?.take(12) ?: "今日队列已清零")
                }
                db.logDispatchEvent(
                    channel = "one_box_verify_10m",
                    target = "${catSnap.tag} · $trackCode · ${bodyClean.take(20)}",
                    outcome = DispatchOutcome.COMPLETED,
                    durationSec = 600,
                    bankDeltaMin = finalAward,
                    verdictText = "$bodyClean$finalChNote",
                    nowWallMs = now,
                )
                io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ArbiterRuntimeCache.invalidateAndRefreshAsync(app)
                LifeLedgerExporter.autoExportTodayAsync(app)
            }
        }
        WindowOverlayGuard.showOrUpdateCapsule(this)

        hideAllFeedback()
        MotionKit.animateStampSlam(stampBadge)
        Toast.makeText(this, "验收通过$finalChNote（余额 ${newBal}m）", Toast.LENGTH_LONG).show()
        setResult(RESULT_OK)
        bodyEt.postDelayed({ if (!isFinishing) finish() }, 550L)
    }

    private fun applyStrictFailureVerdict(
        verdict: VerifyFailureVerdict,
        detailMsg: String,
        stepOverride: Int? = null,
    ) {
        val app = applicationContext ?: this
        YumaoVoiceSpeaker.triggerAlertFeedback(this, verdict.vibratePatternMs, verdict.toneLevel)
        if (verdict.bankPenaltyMin > 0) {
            val newBal = YumaoPrefs.addBreakBankMinutes(this, -verdict.bankPenaltyMin)
            YumaoDb.persistAsync {
                runCatching {
                    YumaoDb.get(app).saveMemory(
                        kind = "system_audit",
                        title = "⚠️ 连续 ${verdict.consecutiveFails} 次验收未过扣 -${verdict.bankPenaltyMin}m",
                        content = "$detailMsg（余额 ${newBal}m）",
                    )
                }
            }
        }
        if (verdict.toneLevel >= 2) {
            YumaoVoiceSpeaker.speakPrivateHeadsetCoach(
                this,
                "连续第 ${verdict.consecutiveFails} 次验收未通过，请直接拍草稿纸或切第 4 步诚实止损重开十分钟。",
                forceSpeakerIfStrict = YumaoPrefs.sanctuaryMode(this) == SanctuaryEnforcementMode.STRICT_PORTAL,
            )
        }
        val guidance = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TieredVerificationEngine.evaluateRejection(
            consecutiveRejects = verdict.consecutiveFails,
            rawText = if (::bodyEt.isInitialized) bodyEt.text?.toString().orEmpty() else "",
            rawReason = detailMsg,
        )
        val displayMsg = buildString {
            append(guidance.gentleMessage)
            append("\n示例：")
            append(guidance.copyableTemplate)
            if (guidance.fallbackUnlocked) append("\n\n（点此打开「阶梯快通」：勾选 + 1 句/拍图直接过）")
        }
        showFeedback(displayMsg, isError = false, stepOverride = stepOverride)
        val targetTv = when (stepOverride ?: currentStepIndex) {
            2 -> if (::stage2FeedbackTv.isInitialized) stage2FeedbackTv else step1FeedbackTv
            3 -> if (::step3FeedbackTv.isInitialized) step3FeedbackTv else step1FeedbackTv
            else -> step1FeedbackTv
        }
        targetTv.setTextColor(android.graphics.Color.parseColor("#B45309"))
        targetTv.background = android.graphics.drawable.GradientDrawable().apply {
            cornerRadius = ClaudeTheme.dp(this@VerificationSubmitActivity, 14).toFloat()
            setColor(android.graphics.Color.parseColor("#FFF7E8"))
        }
        val padH = ClaudeTheme.dp(this, 12)
        val padV = ClaudeTheme.dp(this, 10)
        targetTv.setPadding(padH, padV, padH, padV)
        targetTv.setOnClickListener {
            if (guidance.fallbackUnlocked) {
                openVerificationTieredFallbackSheet(guidance)
            } else if (::bodyEt.isInitialized) {
                bodyEt.setText(guidance.copyableTemplate)
                Toast.makeText(this, "已填入参考句，按真实情况微调后提交", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun openVerificationTieredFallbackSheet(guidance: io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TieredVerdictGuidance) {
        val hasPicNow = pickedSha256.isNotEmpty()
        ClaudeTheme.makeBottomSheetDialog(
            this,
            title = "阶梯快通验收",
            subtitle = "连续卡住 ${guidance.consecutiveRejects} 次，勾选至少 2 项并留 1 句说明或已选图即可完成本轮。",
        ) { col, dialog ->
            val checks = guidance.fallbackChecklist.map { label ->
                android.widget.CheckBox(this).apply {
                    text = label
                    setTextColor(ClaudeTheme.inkPrimary(false))
                    textSize = 14f
                    col.addView(this)
                }
            }
            val noteEt = ClaudeTheme.makeEditText(this, false, "1 句简述（如：完成资料分析前 3 题）").apply {
                if (::bodyEt.isInitialized) setText(bodyEt.text?.toString()?.take(60).orEmpty())
            }
            col.addView(noteEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = ClaudeTheme.dp(this@VerificationSubmitActivity, 8)
                bottomMargin = ClaudeTheme.dp(this@VerificationSubmitActivity, 12)
            })
            col.addView(ClaudeTheme.makeTerracottaButton(this, "确认通过（阶梯快通 +1m）").apply {
                setOnClickListener {
                    val checkedCnt = checks.count { it.isChecked }
                    val note = noteEt.text?.toString().orEmpty().trim()
                    if (io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TieredVerificationEngine.canPassViaTieredFallback(
                            fallbackUnlocked = true,
                            checkedCount = checkedCnt,
                            hasShortNoteOrPhoto = hasPicNow || note.length >= 2,
                        )
                    ) {
                        val app = applicationContext ?: this@VerificationSubmitActivity
                        YumaoPrefs.setConsecutiveVerifyFailCount(app, 0)
                        YumaoPrefs.addBreakBankMinutes(app, 1)
                        YumaoDb.persistAsync {
                            runCatching {
                                YumaoDb.get(app).saveMemory(
                                    kind = "verification_fallback",
                                    title = "阶梯快通验收完成",
                                    content = "勾选 $checkedCnt 项 · ${if (hasPicNow) "已附照片 · " else ""}$note",
                                )
                            }
                        }
                        dialog.dismiss()
                        Toast.makeText(this@VerificationSubmitActivity, "已通过阶梯快通验收（+1m）", Toast.LENGTH_SHORT).show()
                        finish()
                    } else {
                        Toast.makeText(this@VerificationSubmitActivity, "请至少勾选 2 项并补 2 字说明或选一张图", Toast.LENGTH_SHORT).show()
                    }
                }
            })
        }.show()
    }

    companion object {
        private const val REQ_PICK_IMAGE = 8101
        private const val REQ_READ_MEDIA_PERM = 8102
        private const val REQ_CAPTURE_CAMERA = 8103
        private const val REQ_SPEECH_INPUT = 8104
        private const val REQ_THINKING = 8106
        private const val REQ_QUIZ_SPRINT_VERIFY = 8105
        private const val KEY_PENDING_CAMERA_URI = "v269_pending_camera_uri"
        private const val KEY_STEP_INDEX = "v269_step_idx"
        private const val KEY_BOUND_CHALLENGE = "v269_bound_challenge"
        const val EXTRA_PREFILL_NOTE = "prefill_note"
        const val EXTRA_TARGET_STAR_ID = "target_star_id"
    }
}
