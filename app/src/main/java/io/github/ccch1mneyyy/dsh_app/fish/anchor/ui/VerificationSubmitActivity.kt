package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.R
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ChallengeCodeStatus
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ChallengeTaintEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchOutcome
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DualJudgeRouletteEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiReceiptValidationResult
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiSkillFirmware
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiTriggerScenario
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HardVerificationEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LedgerCategory
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LedgerEntryType
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.OneBoxVerificationInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PorcelainTokens
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryEnforcementMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ActiveBackpressureEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AdversarialProbe
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EnergyAndBreakpointEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FsrsCognitiveAsset
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GymAttemptCategory
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MemoryAssetKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProofOfThoughtVerifierEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.StrictEnforcementEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TaskBreakpointSnapshot
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedFsrsMemoryEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.VerifyStage
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.VerificationUpgradeEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.VerifyTaskTemplate
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.VisualProofQualityResult
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.WindowOverlayGuard
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorLiveSignalSensor
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.GeminiLiveProbe
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.LifeLedgerExporter
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.MicroBlockService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ScreenshotHandoffHelper
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.UsageStatsCollector
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoApiAgent
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoVoiceSpeaker
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.Executors

/**
 * V19.1 Porcelain Hard Verification Desk:
 * - Zero blind free-pass: rejects repeat submissions, empty/wall/dark bluff photos, tainted challenge codes, and parrot text.
 * - Task-aware low-friction templates (First-Slot Icebreaker / Quiz Paper / Course / Real Receipt).
 * - In-app MediaStore camera capture (`ACTION_IMAGE_CAPTURE`) without leaving to system gallery/camera distractions.
 * - Bidirectional Gemini verification protocol (`[YUMAO_PASS|CODE=K-XXXX|SCORE=88|NEXT=...]`) + 2h Spaced Recall Callback.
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
    private val bgExec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "YumaoVerifyBg").apply { isDaemon = true }
    }
    private val starViews = ArrayList<Pair<String, TextView>>()

    private lateinit var latch1Tv: TextView
    private lateinit var latch2Tv: TextView
    private lateinit var latch3Tv: TextView
    private lateinit var bodyEt: NoPasteEditText
    private lateinit var breakpointEt: NoPasteEditText
    private lateinit var auditCol: LinearLayout
    private lateinit var auditEt: NoPasteEditText
    private lateinit var stage2Box: LinearLayout
    private lateinit var stage2TitleTv: TextView
    private lateinit var stage2QuestionTv: TextView
    private lateinit var stage2TimerTv: TextView
    private lateinit var stage2Et: NoPasteEditText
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
    private lateinit var feedbackTv: TextView
    private lateinit var honestStopBtn: View
    private lateinit var stampBadge: TextView
    private val catViews = ArrayList<Pair<LedgerCategory, TextView>>()

    private var boundFocusId = ""
    private var boundChallenge = ""
    private var committed = false
    private var snapshotLastWall = 0L

    private val stage2AndBackpressureTicker = object : Runnable {
        override fun run() {
            if (isDestroyed || isFinishing) return
            val now = System.currentTimeMillis()
            if (currentVerifyStage == VerifyStage.STAGE2_ADVERSARIAL_PROBE || currentVerifyStage == VerifyStage.FRESH_VARIANT_RETEST) {
                stage2ElapsedSec = ((now - stage2StartWallMs) / 1000L).toInt().coerceAtLeast(0)
                val minThink = (currentProbe?.minThinkSec ?: ProofOfThoughtVerifierEngine.MIN_STAGE2_THINK_SEC)
                val nextTimerText = if (stage2ElapsedSec < minThink) {
                    "正计时 ${stage2ElapsedSec}s / 须先沉思满 ${minThink}s 才可提交"
                } else {
                    "正计时 ${stage2ElapsedSec}s · 已满 ${minThink}s 可交卷（物理禁粘贴）"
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
                            "提交 Stage 2 反考证明"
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
                    "已卡住${stallSec}秒，别硬憋长字，点下面二选一或直接按麦克风说一句你刚才做了什么。"
                }
                YumaoVoiceSpeaker.speakPrivateHeadsetCoach(this@VerificationSubmitActivity, spoken, forceSpeakerIfStrict = true)
            }
            mainHandler.postDelayed(this, 1_000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ClaudeTheme.isDark(this)
        appliedThemeSig = ClaudeTheme.activeThemeSignature(this)
        ClaudeTheme.applyEdgeBars(window, false)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        promptSeed = (System.currentTimeMillis() / 1000L).toInt()

        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#F4F1EA"))
            isFillViewport = true
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(28))
        }

        // Top Bar
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(12))
        }
        topBar.addView(
            ClaudeTheme.makeGhostChip(this, false, "返回") { handleBackAttempt() },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(10)
            },
        )
        topBar.addView(
            ClaudeTheme.makeDisplayTitle(this, false, "10m 极简硬验收台", 19.5f),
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
                // Optional advice must not prevent opening the existing verification screen.
                val badge = runCatching { recommendationBadge(store, System.currentTimeMillis()) }.getOrNull()
                mainHandler.post {
                    if (isDestroyed || isFinishing) return@post
                    if (YumaoPrefs.activeFocusSliceId(this) != activeSliceId) { recreate(); return@post }
                    snapshotLastWall = wall
                    verifiedTodayCount = count
                    renderVerification(scroll, root, store, nodes, wall, questions, slice, activeSliceId, badge)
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
        val stage = NightCurfewAndBudgetEngine.resolveStage(hour, minute, YumaoPrefs.nightCurfewPolicy(this))
        return DualJudgeRouletteEngine.recommend(DualJudgeRouletteEngine.Context(
            completedToday = totals, recent = completed.take(6).map { it.second },
            pcOnline = now - YumaoPrefs.lastBridgeSyncWallMs(this) in 0L..300_000L,
            geminiOnline = (AnchorA11yService.latestLiveOnline || AnchorA11yService.latestGeminiFloatingLive) &&
                hour * 60 + minute < 22 * 60 + 30,
            stage = stage, seed = (today + "|" + boundFocusId + "|" + totals.values.sum()).hashCode().toLong(),
        )).badge
    }

    private fun renderVerification(
        scroll: ScrollView, root: LinearLayout, db: YumaoDb,
        starNodes: List<io.github.ccch1mneyyy.dsh_app.fish.anchor.core.StarNode>,
        lastMs: Long, openQs: List<String>,
        activeSlice: io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PlanSliceRow?, activeSliceId: String,
        recommendedBadge: String? = null,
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

        fun makeWarmLinenCard(accentColor: Int = ClaudeTheme.signalAccent()): LinearLayout =
            ClaudeTheme.makePorcelainCard(this, topAccentColor = accentColor).apply {
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#FCFBF8"))
                    cornerRadius = dp(18).toFloat()
                    setStroke(dp(1), Color.parseColor("#E2DCD0"))
                }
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

        // Card 1: Target Overview & Fast-Track Sprint
        val card1 = makeWarmLinenCard(ClaudeTheme.signalAccent())
        card1.addView(ClaudeTheme.makeEyebrow(this, false, "CARD 1 · 本轮验收目标与极简快通"))
        card1.addView(
            ClaudeTheme.makeDisplayTitle(this, false, activeSliceProofSpec.take(28), 18f).apply {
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
                    db.logDispatchEvent(
                        channel = "one_box_verify_10m",
                        target = "污染断点：${activeChallenge.taintOffenderPkg}",
                        outcome = DispatchOutcome.PENALIZED,
                        durationSec = 0,
                        bankDeltaMin = 0,
                        verdictText = "挑战码 ${activeChallenge.code} 已污染归档，重开干净 10m",
                    )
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
            ClaudeTheme.makeTerracottaButton(this, "🚀 M1 精简汇报 → 联动思考一步核销").apply {
                setOnClickListener {
                    AnchorA11yService.armOwnTransitionGrace(2_200L)
                    ThinkingGraphActivity.launch(this@VerificationSubmitActivity, "M1")
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(6)
            },
        )
        card1.addView(
            ClaudeTheme.makeStoneButton(this, false, "⚡ 连刷 6 题秒核销（= M6 回想 · 正确率 ≥67%）").apply {
                setOnClickListener {
                    AnchorA11yService.armOwnTransitionGrace(2_200L)
                    startActivityForResult(
                        Intent(this@VerificationSubmitActivity, QuizGateActivity::class.java).apply {
                            putExtra(QuizGateActivity.EXTRA_VERIFY_SPRINT, true)
                            putExtra(QuizGateActivity.EXTRA_TARGET_COUNT, io.github.ccch1mneyyy.dsh_app.fish.anchor.core.QuizSprintVerificationEngine.DEFAULT_VERIFY_TARGET)
                            putExtra(QuizGateActivity.EXTRA_SPRINT_ANCHOR, activeSliceProofSpec.take(36))
                        },
                        REQ_QUIZ_SPRINT_VERIFY,
                    )
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(6)
            },
        )
        card1.addView(
            ClaudeTheme.makeMutedText(this, false, "先核销执行切片拿正反馈；错题与待独立验证项会自动留给 FSRS 复测。", 11.5f),
        )
        root.addView(
            card1,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            },
        )

        // Card 2: Dual-Stage Proof-of-Thought Desk
        val card = makeWarmLinenCard(ClaudeTheme.sapphire())
        val stepHead = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        stepHead.addView(
            ClaudeTheme.makeEyebrow(this, false, "CARD 2 · 纸笔 / 真实成果双阶段验收"),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        stepHead.addView(
            ClaudeTheme.makePillBadge(this, false, "① 留证入场 → ② 反考过关", ClaudeTheme.sapphire()),
        )
        card.addView(
            stepHead,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(6)
            },
        )
        card.addView(
            ClaudeTheme.makeMutedText(
                this,
                false,
                "手写暗号：$currentHandwrittenNonce（纸笔拍照写角落）· 第 1 步入场仅作证，第 2 步口述/手写过反考（≥12s）发存款。",
                12f,
            ),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            },
        )

        // Mechanical Tri-Latch Verification Bar
        val latchRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun mkLatch(label: String): TextView = TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = ClaudeTheme.thickTitleTypeface()
            setPadding(dp(6), dp(6), dp(6), dp(6))
        }
        latch1Tv = mkLatch("9m 间隔")
        latch2Tv = mkLatch("近20分钟图")
        latch3Tv = mkLatch("PC冷裁判·本机兜底")
        listOf(latch1Tv, latch2Tv, latch3Tv).forEachIndexed { idx, tv ->
            latchRow.addView(
                tv,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < 2) marginEnd = dp(6)
                },
            )
        }
        refreshTriLatches()
        card.addView(
            latchRow,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            },
        )

        // 1-Tap Category Pills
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
        card.addView(
            catRow,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            },
        )

        // Single Low-Friction Anti-Paste Input Box (Doubao voice dictation preserved + 260ms debounced local hint)
        bodyEt = ClaudeTheme.makeNoPasteEditText(this, false, "写明页码/题号/算式/错因（≥10字，附图仍须≥8字 · 物理禁粘贴）").apply {
            minLines = 3
            val prefill = intent?.getStringExtra(EXTRA_PREFILL_NOTE).orEmpty().trim()
            if (prefill.isNotEmpty()) setText(prefill)
        }
        card.addView(
            bodyEt,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(6)
            },
        )
        val stage1VoiceRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        stage1VoiceRow.addView(
            ClaudeTheme.makeGhostChip(this, false, "🎤 语音口述交 Stage 1") {
                launchSpeechDictation(forStage2 = false)
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(8)
            },
        )
        breakpointEt = ClaudeTheme.makeNoPasteEditText(this, false, "下 1 步原停点（例：资料P15第6题起）").apply {
            minLines = 1
        }
        stage1VoiceRow.addView(
            breakpointEt,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        card.addView(
            stage1VoiceRow,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(6)
            },
        )
        val liveBluffTv = ClaudeTheme.makeMutedText(this, false, "待填硬事实：含数字/页码/题型（交卷后将触发 Stage 2 反考）", 11.5f).apply {
            setPadding(dp(2), 0, dp(2), dp(8))
        }
        card.addView(liveBluffTv)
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
                        val err = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AntiFluffValidator.detectVerificationBluff(txt)
                        val needLen = if (pickedSha256.isNotEmpty()) 8 else 10
                        if (err != null) {
                            liveBluffTv.text = "会被拦截：$err"
                            liveBluffTv.setTextColor(ClaudeTheme.vermilion())
                        } else if (txt.length < needLen) {
                            liveBluffTv.text = "已含硬事实，再补到 ${txt.length}/$needLen 字即可进 Stage 2"
                            liveBluffTv.setTextColor(ClaudeTheme.warnAmber())
                        } else {
                            liveBluffTv.text = "✓ Stage 1 入场达标 (${txt.length}字 · 下一步过 Stage 2 反考)"
                            liveBluffTv.setTextColor(ClaudeTheme.signalAccent())
                        }
                    }
                }
                bluffDebounceRun = r
                mainHandler.postDelayed(r, 260L)
            }
        })

        // Active Back-Pressure Banner & 45s Binary/Voice Collapse Rescue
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
        card.addView(
            backpressureBannerTv,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(6)
            },
        )
        backpressureBinaryRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            visibility = View.GONE
        }
        backpressureBinaryRow.addView(
            ClaudeTheme.makeGhostChip(this, false, "A·算对/有推进") {
                val targetEt = if (currentVerifyStage == VerifyStage.STAGE2_ADVERSARIAL_PROBE || currentVerifyStage == VerifyStage.FRESH_VARIANT_RETEST) stage2Et else bodyEt
                targetEt.text.insert(targetEt.selectionStart.coerceAtLeast(0), "我确认的依据是")
                backpressureStartWallMs = System.currentTimeMillis()
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(4) },
        )
        backpressureBinaryRow.addView(
            ClaudeTheme.makeGhostChip(this, false, "B·卡住需拆步") {
                val targetEt = if (currentVerifyStage == VerifyStage.STAGE2_ADVERSARIAL_PROBE || currentVerifyStage == VerifyStage.FRESH_VARIANT_RETEST) stage2Et else bodyEt
                targetEt.text.insert(targetEt.selectionStart.coerceAtLeast(0), "我还不能确定的是")
                backpressureStartWallMs = System.currentTimeMillis()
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
        backpressureBinaryRow.addView(
            backpressureLiveBtn,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT),
        )
        card.addView(
            backpressureBinaryRow,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            },
        )

        // Inline Hidden Random Audit Reveal Container
        auditCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(10), dp(8), dp(10), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(Color.parseColor(PorcelainTokens.WARN_AMBER_SOFT))
            }
        }
        val auditPromptTv = ClaudeTheme.makeBodyText(this, false, "**随机抽查 / 变式核验**：请补拍 1 张近 20 分钟图，或在此写明 1 个具体数字/页码/错因（≥8字）：", 12.5f)
        auditCol.addView(auditPromptTv)
        auditEt = ClaudeTheme.makeNoPasteEditText(this, false, "例：资料分析P18第3题乘积公式分母看反")
        auditCol.addView(auditEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) })
        auditCol.addView(
            ClaudeTheme.makeGhostChip(this, false, "让弱API出 1 道变式填空检验") {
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
        card.addView(
            auditCol,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            },
        )

        val autoPicRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        autoPicRow.addView(
            ClaudeTheme.makeStoneButton(this, false, "页内直拍书桌").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setOnClickListener { launchInAppCameraCapture() }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(5) },
        )
        autoPicRow.addView(
            ClaudeTheme.makeStoneButton(this, false, "抓近20m截图").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setOnClickListener {
                    if (pickingImageAsync) return@setOnClickListener
                    if (!ScreenshotHandoffHelper.hasImageReadPermission(this@VerificationSubmitActivity)) {
                        val perm = if (android.os.Build.VERSION.SDK_INT >= 33) {
                            android.Manifest.permission.READ_MEDIA_IMAGES
                        } else {
                            android.Manifest.permission.READ_EXTERNAL_STORAGE
                        }
                        requestPermissions(arrayOf(perm), 8102)
                        Toast.makeText(this@VerificationSubmitActivity, "请先授予相册读取权限，或点左侧页内直拍", Toast.LENGTH_LONG).show()
                        return@setOnClickListener
                    }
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
                                picInfoTv.text = "近 20 分钟内未发现新截图"
                                Toast.makeText(this@VerificationSubmitActivity, "近 20 分钟内未发现新截图", Toast.LENGTH_SHORT).show()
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
                            feedbackTv.visibility = View.GONE
                        }
                    }
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(5) },
        )
        autoPicRow.addView(
            ClaudeTheme.makeStoneButton(this, false, "相册选图").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setOnClickListener {
                    YumaoPrefs.armConnectingProtectWindow(this@VerificationSubmitActivity, 45)
                    val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "image/*"
                    }
                    runCatching { startActivityForResult(pick, REQ_PICK_IMAGE) }.onFailure {
                        Toast.makeText(this@VerificationSubmitActivity, "未检测到文件选择器", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.85f),
        )
        card.addView(
            autoPicRow,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(6)
            },
        )

        picInfoTv = ClaudeTheme.makeMutedText(this, false, "未选择截图（无图连续 2 次或 20% 概率触发抽查）", 11.5f).apply {
            setPadding(dp(2), 0, dp(2), dp(8))
        }
        card.addView(picInfoTv)

        previewIv = ImageView(this).apply {
            visibility = View.GONE
            adjustViewBounds = true
            maxHeight = dp(170)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        card.addView(
            previewIv,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            },
        )

        feedbackTv = ClaudeTheme.makeBodyText(this, false, "", 13f).apply {
            visibility = View.GONE
            setTextColor(ClaudeTheme.vermilion())
            setPadding(dp(2), 0, dp(2), dp(8))
        }
        card.addView(feedbackTv)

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
        card.addView(
            stampBadge,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(10)
            },
        )

        run {
            card.addView(ClaudeTheme.makeEyebrow(this, false, "关联「万世铭」星图节点（通过即自动加 1 格镌刻度）").apply {
                setPadding(0, 0, 0, dp(6))
            })
            val starRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            fun addStarChip(n: io.github.ccch1mneyyy.dsh_app.fish.anchor.core.StarNode) {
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
                starRow.addView(
                    tv,
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        marginEnd = dp(6)
                    },
                )
            }
            starNodes.forEach { addStarChip(it) }
            starRow.addView(ClaudeTheme.makeGhostChip(this, false, "＋ 新增节点") {
                val field = android.widget.EditText(this).apply { hint = "想积累哪项能力？" }
                android.app.AlertDialog.Builder(this).setTitle("新增星图节点").setView(field)
                    .setNegativeButton("取消", null).setPositiveButton("保存") { _, _ ->
                        val name = field.text.toString().trim().take(32)
                        if (name.isNotBlank()) {
                            val node = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.StarNode(
                                java.util.UUID.randomUUID().toString(), name, 2, (starViews.size * 137.5f) % 360, 0.36f,
                                io.github.ccch1mneyyy.dsh_app.fish.anchor.core.StarNodeStatus.IN_PROGRESS)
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
            card.addView(
                HorizontalScrollView(this).apply {
                    isHorizontalScrollBarEnabled = false
                    addView(starRow)
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(12)
                },
            )
        }

        primarySubmitBtn = ClaudeTheme.makeTerracottaButton(this, "Stage 1 · 交作业进现场反考").apply {
            setOnClickListener { submitOneBox() }
        }
        card.addView(
            primarySubmitBtn,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
        )

        // Stage 2 Adversarial Probe Panel (Mandatory Proof-of-Thought before releasing bank minutes!)
        stage2Box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(Color.parseColor("#F5F8FF"))
                setStroke(dp(2), ClaudeTheme.sapphire())
            }
        }
        stage2TitleTv = ClaudeTheme.makeEyebrow(this, false, "Stage 2 · 冷裁判现场反考（防糊弄必经闸）")
        stage2Box.addView(stage2TitleTv)
        stage2TimerTv = ClaudeTheme.makeMutedText(this, false, "正计时 0s / 须先沉思满 12s", 11.5f).apply {
            setPadding(0, dp(4), 0, dp(4))
        }
        stage2Box.addView(stage2TimerTv)
        stage2QuestionTv = ClaudeTheme.makeBodyText(this, false, "", 13.5f).apply {
            setPadding(0, dp(4), 0, dp(8))
        }
        stage2Box.addView(stage2QuestionTv)
        stage2Et = ClaudeTheme.makeNoPasteEditText(this, false, "用大白话写出推理/因果变化（禁粘贴 · 支持下方语音）").apply {
            minLines = 3
        }
        stage2Et.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) { backpressureStartWallMs = System.currentTimeMillis() }
        })
        stage2Box.addView(stage2Et, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
        val s2StarterRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(
            "＋因条件变化" to "因为条件变化，导致",
            "＋反推前提" to "如果反推前提，",
            "＋错因卡点" to "错因卡在没看清",
        ).forEachIndexed { idx, (label, starter) ->
            s2StarterRow.addView(
                ClaudeTheme.makeGhostChip(this, false, label) {
                    val cur = stage2Et.text.toString()
                    stage2Et.setText(if (cur.isBlank()) starter else "$cur $starter")
                    stage2Et.setSelection(stage2Et.text.length)
                    backpressureStartWallMs = System.currentTimeMillis()
                    Toast.makeText(this, "已填入引导词「$label」，请继续写原因", Toast.LENGTH_SHORT).show()
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < 2) marginEnd = dp(4)
                },
            )
        }
        stage2Box.addView(
            s2StarterRow,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(6)
            },
        )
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
            ClaudeTheme.makeGhostChip(this, false, "🎤 语音回答") {
                launchSpeechDictation(forStage2 = true)
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(4) },
        )
        s2HelperRow.addView(
            ClaudeTheme.makeGhostChip(this, false, "⚡ 本机秒审") {
                submitStage2LocalInstant()
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(4) },
        )
        s2HelperRow.addView(
            ClaudeTheme.makeGhostChip(this, false, "💡 看 1 句示范") {
                stage2DemoBox.visibility = if (stage2DemoBox.visibility == View.VISIBLE) View.GONE else View.VISIBLE
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        stage2Box.addView(
            s2HelperRow,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(6)
            },
        )
        stage2Box.addView(
            stage2DemoBox,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(6)
            },
        )
        stage2SubmitBtn = ClaudeTheme.makeTerracottaButton(this, "提交 Stage 2 反考证明").apply {
            setOnClickListener { submitStage2Probe() }
        }
        stage2Box.addView(
            stage2SubmitBtn,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(4)
            },
        )

        // Inline Scaffold Recovery Panel (0 bank, teaches missing step then requires fresh variant pass)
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
        stage2Box.addView(
            scaffoldBox,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) },
        )

        card.addView(
            stage2Box,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(4) },
        )
        root.addView(
            card,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            },
        )

        // Card 3: Collapsible External Collaboration & Emergency Drawer
        val needHonest = YumaoPrefs.consecutiveVerifyFailCount(this) >= 2 ||
            (YumaoPrefs.pendingVerifyRequired(this) && YumaoPrefs.sanctuaryMode(this) == SanctuaryEnforcementMode.STRICT_PORTAL)
        val card3 = makeWarmLinenCard(ClaudeTheme.inkMuted(false))
        var drawerOpen = needHonest || activeChallenge?.status == ChallengeCodeStatus.TAINTED
        val drawerBody = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (drawerOpen) View.VISIBLE else View.GONE
        }
        val drawerToggleBtn = TextView(this).apply {
            text = if (drawerOpen) "CARD 3 · 外部协同与应急操作（收起）▴" else "CARD 3 · 外部协同与应急（Gemini 远程审 / 回执码 / 诚实止损）▾"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = ClaudeTheme.thickTitleTypeface()
            setTextColor(ClaudeTheme.inkBody(false))
            setPadding(0, dp(2), 0, dp(4))
            setOnClickListener {
                drawerOpen = !drawerOpen
                drawerBody.visibility = if (drawerOpen) View.VISIBLE else View.GONE
                text = if (drawerOpen) "CARD 3 · 外部协同与应急操作（收起）▴" else "CARD 3 · 外部协同与应急（Gemini 远程审 / 回执码 / 诚实止损）▾"
            }
        }
        card3.addView(drawerToggleBtn)
        drawerBody.addView(
            ClaudeTheme.makeMutedText(
                this,
                false,
                "需要 Gemini 看书桌照片远程批改时点「拍图远程审」；收到含 [YUMAO_PASS|CODE=...] 回复后复制并点右侧「核销回执码」即可免 Stage 2 过关。",
                11.5f,
            ),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(6)
                bottomMargin = dp(8)
            },
        )

        val geminiRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        geminiRow.addView(
            ClaudeTheme.makeStoneButton(this, false, "@BrainOS 拍图远程审").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setOnClickListener {
                    YumaoPrefs.armConnectingProtectWindow(this@VerificationSubmitActivity, 60)
                    val focusAnchor = intent.getStringExtra(EXTRA_PREFILL_NOTE).orEmpty()
                        .ifBlank { YumaoPrefs.pinnedFocusAnchor12(this@VerificationSubmitActivity) }
                        .ifBlank { "10m硬核聚焦" }
                    val ch = YumaoPrefs.activeChallengeState(this@VerificationSubmitActivity)
                        ?: ChallengeTaintEngine.issueChallengeCode(
                            sliceId = activeSliceId.ifBlank { "manual" },
                            sliceTitle = focusAnchor,
                        ).also { YumaoPrefs.setActiveChallengeState(this@VerificationSubmitActivity, it) }
                    val brief = GeminiLiveProbe.buildBrainOsTriggerPacketSync(
                        context = this@VerificationSubmitActivity,
                        scenario = GeminiTriggerScenario.REMOTE_VERIFY_PHOTO,
                        userDraftNote = bodyEt.text.toString().trim(),
                        challengeCode = ch.code,
                        proofSpec = activeSliceProofSpec.ifBlank { taskTemplate.guidance },
                    )
                    YumaoPrefs.armTextBriefGraceWindow(this@VerificationSubmitActivity, 90)
                    val targetUri = pickedUri ?: ScreenshotHandoffHelper.queryLatestFreshImage(this@VerificationSubmitActivity)?.uri
                    val (_, msg) = ScreenshotHandoffHelper.sendToGeminiMultimodal(
                        this@VerificationSubmitActivity,
                        brief,
                        targetUri,
                    )
                    Toast.makeText(this@VerificationSubmitActivity, msg, Toast.LENGTH_LONG).show()
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) },
        )
        geminiRow.addView(
            ClaudeTheme.makeStoneButton(this, false, "核销 Gemini 回执码").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setOnClickListener { handleGeminiReceiptClaim() }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        drawerBody.addView(geminiRow)

        honestStopBtn = ClaudeTheme.makeGhostChip(this, false, "诚实止损归档（0奖励 · 记红账并重开 10m）") {
            performHonestStopAndRestart()
        }.apply {
            visibility = if (needHonest) View.VISIBLE else View.GONE
        }
        drawerBody.addView(
            honestStopBtn,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = dp(8)
            },
        )
        card3.addView(drawerBody)
        root.addView(card3)
        scroll.addView(root)
        setContentView(scroll)
    }

    private fun refreshTriLatches() {
        val now = System.currentTimeMillis()
        val lastWall = snapshotLastWall
        val timeOk = lastWall <= 0L || (now - lastWall) >= 9 * 60_000L
        val picOk = pickedSha256.isNotEmpty() && (pickedVisualQuality?.usable != false)
        val dsOk = YumaoPrefs.apiKey(this).isNotBlank() ||
            YumaoPrefs.apiVisionBaseUrl(this).isNotBlank() ||
            geminiVerifiedReceipt?.valid == true
        fun styleLatch(tv: TextView, ok: Boolean, title: String) {
            val prevText = tv.text?.toString().orEmpty()
            val nextText = if (ok) "已开 · $title" else "待办 · $title"
            tv.text = nextText
            tv.setTextColor(Color.parseColor(if (ok) "#0D8A6A" else "#5A6478"))
            tv.background = GradientDrawable().apply {
                cornerRadius = ClaudeTheme.dp(this@VerificationSubmitActivity, 10).toFloat()
                setColor(Color.parseColor(if (ok) "#ECF8F4" else "#F2F5FA"))
                if (ok) setStroke(ClaudeTheme.dp(this@VerificationSubmitActivity, 1), Color.parseColor("#6EE7B7"))
            }
            if (ok && !prevText.startsWith("已开")) {
                tv.animate().scaleX(1.06f).scaleY(1.06f).setDuration(140L).withEndAction {
                    tv.animate().scaleX(1f).scaleY(1f).setDuration(140L).start()
                }.start()
            }
        }
        styleLatch(latch1Tv, timeOk, "9m 间隔")
        styleLatch(latch2Tv, picOk, if (picOk) "清晰图戳" else "近20分钟图")
        val visReady = YumaoPrefs.apiVisionBaseUrl(this).isNotBlank() && YumaoPrefs.apiVisionModel(this).isNotBlank()
        styleLatch(
            latch3Tv,
            dsOk,
            when {
                geminiVerifiedReceipt?.valid == true -> "Gem严审已过"
                visReady -> "真视觉通道"
                YumaoPrefs.apiKey(this).isNotBlank() -> "PC·文本审"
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
            Toast.makeText(this, "未检测到系统相机，可点右侧抓截图或相册选图", Toast.LENGTH_SHORT).show()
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
            feedbackTv.visibility = View.VISIBLE
            feedbackTv.setTextColor(ClaudeTheme.vermilion())
            feedbackTv.text = "Gemini 回执核验失败：${r.reason}"
            MotionKit.shakeError(feedbackTv)
            return
        }
        geminiVerifiedReceipt = r
        auditCol.visibility = View.GONE
        feedbackTv.visibility = View.VISIBLE
        feedbackTv.setTextColor(ClaudeTheme.signalAccent())
        feedbackTv.text = "已核销 Gemini 挑战码 ${r.code}（评分 ${r.score}）！直接点上方提交即可通关。"
        if (bodyEt.text.toString().trim().length < 4) {
            bodyEt.setText("Gemini已核验${r.code}：完成$activeSliceProofSpec")
        }
        refreshTriLatches()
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
        WindowOverlayGuard.showOrUpdateCapsule(this)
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
            honestStopBtn.visibility = View.VISIBLE
            feedbackTv.visibility = View.VISIBLE
            feedbackTv.setTextColor(ClaudeTheme.vermilion())
            feedbackTv.text = "严格模式待核销：不可直接划走！请完成硬验收，或点底部「诚实止损归档」。"
            Toast.makeText(this, "严格模式待核销：请交图/核销回执，或诚实止损", Toast.LENGTH_LONG).show()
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
            feedbackTv.visibility = View.VISIBLE
            feedbackTv.setTextColor(ClaudeTheme.vermilion())
            feedbackTv.text = "今日「诚实止损」已达 ${StrictEnforcementEngine.MAX_HONEST_STOPS_PER_DAY} 次硬上限！禁止继续逃避，请完成当前 Stage 2 或点 2 秒二选一脚手架补课过关。"
            Toast.makeText(this, "今日诚实止损已满 2 次，不可再用", Toast.LENGTH_LONG).show()
            return
        }
        YumaoPrefs.incrementTodayHonestStopCount(this, today)
        val db = YumaoDb.get(this)
        val curAnchor = YumaoPrefs.pinnedFocusAnchor12(this).ifBlank { "降阶 10m 起手" }
        db.logDispatchEvent(
            channel = "one_box_verify_10m",
            target = "诚实止损归档 (${used + 1}/${StrictEnforcementEngine.MAX_HONEST_STOPS_PER_DAY}) · ${curAnchor.take(16)}",
            outcome = DispatchOutcome.PENALIZED,
            durationSec = 0,
            bankDeltaMin = 0,
            verdictText = "放弃本轮空白核销（0 奖励）并切回 10m 重启",
            nowWallMs = now,
        )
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
        if (requestCode == REQ_QUIZ_SPRINT_VERIFY) {
            if (resultCode == RESULT_OK) {
                setResult(RESULT_OK)
                finish()
                return
            }
            backpressureStartWallMs = System.currentTimeMillis()
            return
        }
        if (resultCode != RESULT_OK) return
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
            @Suppress("DEPRECATION")
            val thumb = data?.extras?.get("data") as? Bitmap
            picInfoTv.text = "正在后台校验直拍照片清晰度与 SHA-256…"
            picInfoTv.setTextColor(ClaudeTheme.inkMuted(false))
            bgExec.execute {
                var handled = false
                if (uri != null) {
                    handled = runCatching {
                        val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching false
                        if (bytes.isEmpty()) return@runCatching false
                        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = 4 })
                            ?: return@runCatching false
                        val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
                        val aHash = computeAHash(bmp)
                        val vq = ScreenshotHandoffHelper.evaluateBitmapVisualQuality(bmp)
                        mainHandler.post {
                            if (!isDestroyed && !isFinishing) {
                                applyPickedImageBitmap(uri, bytes.size / 1024, sha, System.currentTimeMillis(), bmp, "页内直拍", aHash, vq)
                            }
                        }
                        true
                    }.getOrDefault(false)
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
                            applyPickedImageBitmap(pendingCameraUri, (bytes.size / 1024).coerceAtLeast(1), sha, System.currentTimeMillis(), thumb, "页内直拍", aHash, vq)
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
            runCatching {
                val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@execute
                val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
                val modifiedMs = runCatching {
                    contentResolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_LAST_MODIFIED), null, null, null)?.use { c ->
                        if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else 0L
                    } ?: 0L
                }.getOrDefault(0L)
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = 4 }) ?: return@execute
                val aHash = computeAHash(bmp)
                val vq = ScreenshotHandoffHelper.evaluateBitmapVisualQuality(bmp)
                mainHandler.post {
                    if (!isDestroyed && !isFinishing) {
                        applyPickedImageBitmap(uri, (bytes.size / 1024).coerceAtLeast(1), sha, modifiedMs, bmp, "相册选图", aHash, vq)
                    }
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
        feedbackTv.visibility = View.GONE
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
            applyStrictFailureVerdict(verdict, "连续失败已锁纯文字通道：请点上方「页内直拍书桌」或核销 @BrainOS 严审回执。")
            return
        }
        if (dsRejectCount > 0 && geminiReceipt == null) {
            if (!VerificationUpgradeEngine.isSubstantiveFollowUpRevision(lastRejectedBodyText, bodyClean)) {
                val nextFails = prevFails + 1
                YumaoPrefs.setConsecutiveVerifyFailCount(this, nextFails)
                val verdict = StrictEnforcementEngine.evaluateVerifyFailure(nextFails, strictModeNow)
                applyStrictFailureVerdict(verdict, "禁止原样连点白嫖：请补充具体数字/公式/错因（新增 ≥6 字不同字符），或改交图/刷 6 题快通。")
                return
            }
        }
        submittingAsync = true
        feedbackTv.visibility = View.VISIBLE
        feedbackTv.setTextColor(ClaudeTheme.inkBody(false))
        feedbackTv.text = "正在校验指纹与入场条件…"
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
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.core.Stage1EntryInput(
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
                        applyStrictFailureVerdict(StrictEnforcementEngine.evaluateVerifyFailure(nextFails, strictModeNow), geminiRes.reason)
                        return@post
                    }
                    commitVerifiedUnit(geminiRes, hasPic, bodyClean, System.currentTimeMillis())
                    return@post
                }
                if (stage1 != null && !stage1.proceedToStage2) {
                    bodyEt.resetPasteFlag()
                    auditEt.resetPasteFlag()
                    val nextFails = YumaoPrefs.consecutiveVerifyFailCount(this@VerificationSubmitActivity) + 1
                    YumaoPrefs.setConsecutiveVerifyFailCount(this@VerificationSubmitActivity, nextFails)
                    val verdict = StrictEnforcementEngine.evaluateVerifyFailure(nextFails, strictModeNow)
                    applyStrictFailureVerdict(verdict, stage1.rejectReason)
                    return@post
                }
                lastSubmittedBodyClean = bodyClean
                usedScaffoldInSession = false
                enterStage2Probe(bodyClean, isFreshVariant = false)
            }
        }
    }

    private fun submitStage2LocalInstant() {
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
        feedbackTv.visibility = View.VISIBLE
        feedbackTv.setTextColor(ClaudeTheme.inkBody(false))
        feedbackTv.text = if (isFreshVariant) "Stage 2 · 正在抽取 1 道同阶新变式独立重考…" else "Stage 1 入场已过（0存款）· 正在生成 Stage 2 现场反考…"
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
                stage2Box.visibility = View.VISIBLE
                scaffoldBox.visibility = View.GONE
                stage2Et.setText("")
                stage2Et.resetPasteFlag()
                val tag = if (probe.isOfflineFallback) "离线本机硬题兜底" else "AI 针对刚交内容现场追问"
                stage2TitleTv.text = if (isFreshVariant) "Stage 2 新变式独立重考（$tag）" else "Stage 2 · 冷裁判反考证明（$tag）"
                stage2QuestionTv.text = probe.question
                feedbackTv.visibility = View.GONE
                stage2Et.requestFocus()
            }
        }
    }

    private fun submitStage2Probe() {
        val probe = currentProbe ?: return
        if (submittingAsync) return
        val answer = stage2Et.text.toString()
        val elapsed = ((System.currentTimeMillis() - stage2StartWallMs) / 1000L).toInt().coerceAtLeast(stage2ElapsedSec)
        val pasted = stage2Et.pastedSuspected
        val strictModeNow = YumaoPrefs.sanctuaryMode(this) == SanctuaryEnforcementMode.STRICT_PORTAL
        submittingAsync = true
        feedbackTv.visibility = View.VISIBLE
        feedbackTv.setTextColor(ClaudeTheme.inkBody(false))
        feedbackTv.text = "Stage 2 冷裁判审核推演中…"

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
            submittingAsync = false
            if (isDestroyed || isFinishing || currentProbe !== probe) return@gradeAdversarialProbeAsync
            if (answer != stage2Et.text.toString()) {
                feedbackTv.visibility = View.GONE
                return@gradeAdversarialProbeAsync
            }
            handleStage2VerdictOnUi(probe, verdict, elapsed, System.currentTimeMillis())
        }
    }

    private fun handleStage2VerdictOnUi(
        probe: AdversarialProbe,
        verdict: io.github.ccch1mneyyy.dsh_app.fish.anchor.core.Stage2Verdict,
        elapsed: Int,
        now: Long,
    ) {
        stage2Et.resetPasteFlag()
        if (committed || boundFocusId != YumaoPrefs.activeFocusSliceId(this) ||
            boundChallenge != YumaoPrefs.activeChallengeState(this)?.code) {
            Toast.makeText(this, "此轮已处理或焦点已变化，请核对当前任务", Toast.LENGTH_LONG).show()
            return
        }
        // Keep the input verbatim. Neither evidence gaps nor a first retry enter settlement.
        if (verdict.retryCount > 0) rubricRetries = verdict.retryCount
        if (verdict.needsEvidence || (verdict.retryCount == 1 && verdict.defectCodes.isNotEmpty())) {
            backpressureStartWallMs = now
            val msgOut = if (verdict.feedback.contains("无法核实") || verdict.feedback.contains("不可用") || verdict.feedback.contains("超时")) {
                "${verdict.feedback}\n💡 提示：电脑端语义裁判未配置密钥或暂不可达，已完整保留你的原答不扣分；可直接点「⚡ 本机秒审」或上方「连刷 6 题快通」。"
            } else {
                verdict.feedback
            }
            feedbackTv.text = msgOut
            feedbackTv.visibility = View.VISIBLE
            return
        }
        val db = YumaoDb.get(this)
        val today = YumaoDb.todayKey(now)
        val strictModeNow = YumaoPrefs.sanctuaryMode(this) == SanctuaryEnforcementMode.STRICT_PORTAL
        when (verdict.category) {
            GymAttemptCategory.INDEPENDENT_PASS -> {
                val ruleText = verdict.extractedIfThenRule.ifBlank { "IF 验收反考 -> THEN 先圈死边界前提" }
                val newAsset = FsrsCognitiveAsset(
                    id = "fsrs_v23_${now}",
                    kind = MemoryAssetKind.VERIFY_WEAKNESS,
                    topic = probe.sourceTopic.ifBlank { activeSliceProofSpec.take(16) },
                    promptStem = probe.question.take(180),
                    variantQuestion = probe.question.take(180),
                    expectedAnswer = probe.expectedAnchors.take(3).joinToString(","),
                    ifThenRule = ruleText,
                    stabilityHours = 48.0,
                    difficulty = 4.8,
                    reps = 1,
                    lapses = 0,
                    nextDueWallMs = now + 48 * UnifiedFsrsMemoryEngine.HOUR_MS,
                    createdAtWallMs = now,
                )
                YumaoDb.persistAsync {
                    runCatching {
                        db.upsertFsrsAsset(newAsset)
                        db.logThinkingSession(
                            dayKey = today,
                            mode = "verify_stage2",
                            tier = "L2_MULTIFACTOR",
                            elapsedSec = elapsed,
                            timingVerdict = "ON_PACE",
                            scaffoldUsed = usedScaffoldInSession,
                            independentPass = true,
                        )
                    }
                }
                val fakeOneBox = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.OneBoxVerificationResult(
                    passed = true,
                    needsRandomAudit = false,
                    auditPrompt = "",
                    bonusBankMin = verdict.bonusBankMin,
                    reason = verdict.feedback,
                )
                commitVerifiedUnit(
                    fakeOneBox,
                    pickedSha256.isNotEmpty(),
                    lastSubmittedBodyClean.ifBlank { bodyEt.text.toString().trim() },
                    now,
                )
            }
            GymAttemptCategory.GENUINE_MISCONCEPTION -> {
                // A scaffold after two confirmed failures is help, not a third failed review.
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
                feedbackTv.visibility = View.GONE
            }
            GymAttemptCategory.BLUFF_OR_RUSH -> {
                val nextFails = YumaoPrefs.consecutiveVerifyFailCount(this) + 1
                YumaoPrefs.setConsecutiveVerifyFailCount(this, nextFails)
                val sv = StrictEnforcementEngine.evaluateVerifyFailure(nextFails, strictModeNow)
                applyStrictFailureVerdict(sv, verdict.feedback)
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
        res: io.github.ccch1mneyyy.dsh_app.fish.anchor.core.OneBoxVerificationResult,
        hasPic: Boolean,
        bodyClean: String,
        now: Long,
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
        YumaoPrefs.resetConsecutiveLockHits(this)
        YumaoPrefs.setSilentFlipUntilWallMs(this, 0L)
        YumaoPrefs.clearEscalationState(this, now)
        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.RefreezeAlarmReceiver.cancelEscalationTick(this)

        val actualAward = res.bonusBankMin + YumaoPrefs.pendingVerifyRewardMin(this)
        YumaoPrefs.setPendingVerifyRequired(this, false)
        YumaoPrefs.setPendingVerifyRewardMin(this, 0)
        YumaoPrefs.setConsecutiveVerifyFailCount(this, 0)
        YumaoPrefs.setAiUnverifiedStreakSec(this, 0)
        YumaoPrefs.setLastProductiveProgressWallMs(this, now)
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
                    thoughtSlot = auditClean,
                    nextSlot = "",
                    screenshotUri = picUriStr,
                    screenshotAHash = picAHashSnap,
                    durationMin = 10,
                    nowWallMs = now,
                )
                db.incrementStarNodeOnVerification(nodeId = starIdSnap, addLiveMin = 10)
                if (activeSliceId.isNotBlank()) {
                    db.markPlanSliceDone(activeSliceId, true)
                }
                val nextOpen = db.listTodaySlices().firstOrNull { it.status == "open" }
                if (gemNext.isEmpty() && nextOpen != null && YumaoPrefs.activeFocusSliceId(app).isBlank()) {
                    YumaoPrefs.setPinnedFocusAnchor12(app, nextOpen.title.take(12))
                }
                db.logDispatchEvent(
                    channel = "one_box_verify_10m",
                    target = "${catSnap.tag} · ${bodyClean.take(24)}",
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

        feedbackTv.visibility = View.GONE
        MotionKit.animateStampSlam(stampBadge)
        Toast.makeText(this, "验收通过$finalChNote（余额 ${newBal}m）", Toast.LENGTH_LONG).show()
        setResult(RESULT_OK)
        bodyEt.postDelayed({ if (!isFinishing) finish() }, 550L)
    }

    private fun applyStrictFailureVerdict(
        verdict: io.github.ccch1mneyyy.dsh_app.fish.anchor.core.VerifyFailureVerdict,
        detailMsg: String,
    ) {
        YumaoVoiceSpeaker.triggerAlertFeedback(this, verdict.vibratePatternMs, verdict.toneLevel)
        if (verdict.bankPenaltyMin > 0) {
            val newBal = YumaoPrefs.addBreakBankMinutes(this, -verdict.bankPenaltyMin)
            YumaoDb.get(this).saveMemory(
                kind = "system_audit",
                title = "⚠️ 连续 ${verdict.consecutiveFails} 次验收未过扣 -${verdict.bankPenaltyMin}m",
                content = "$detailMsg（余额 ${newBal}m）",
            )
        }
        if (verdict.allowHonestStop) {
            honestStopBtn.visibility = View.VISIBLE
        }
        if (verdict.toneLevel >= 2) {
            YumaoVoiceSpeaker.speakPrivateHeadsetCoach(
                this,
                "连续第 ${verdict.consecutiveFails} 次验收未通过，请直接拍草稿纸或点诚实止损重开十分钟。",
                forceSpeakerIfStrict = YumaoPrefs.sanctuaryMode(this) == SanctuaryEnforcementMode.STRICT_PORTAL,
            )
        }
        feedbackTv.visibility = View.VISIBLE
        feedbackTv.setTextColor(ClaudeTheme.vermilion())
        feedbackTv.text = "$detailMsg\n${verdict.bannerMessage}"
        MotionKit.shakeError(feedbackTv)
    }

    companion object {
        private const val REQ_PICK_IMAGE = 8101
        private const val REQ_CAPTURE_CAMERA = 8103
        private const val REQ_SPEECH_INPUT = 8104
        private const val REQ_QUIZ_SPRINT_VERIFY = 8105
        const val EXTRA_PREFILL_NOTE = "prefill_note"
        const val EXTRA_TARGET_STAR_ID = "target_star_id"
    }
}
