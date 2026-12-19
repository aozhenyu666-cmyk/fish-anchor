package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ThinkingPractice

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognizerIntent
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ActiveBackpressureEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AiDriftValveEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorJson
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AvoidanceFlexAndChiefOfStaffEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BackpressureStage
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CognitiveWarmupEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayJournalNote
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DeepSeekCounselEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchOutcome
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EnergyAndBreakpointEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EnergyBand
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FlexOpKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FsrsCognitiveAsset
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FsrsRating
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiBridgeParser
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GymAttemptCategory
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HierarchicalHorizonEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HeadsetMistakeSnippet
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LateralPivotTarget
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LegalNegotiationOp
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LegoBlockSchedulerEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MemoryAssetKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MultiHorizonDagEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NegotiationRequest
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.OfflineSeedBank
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RealWorldTaskEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RelayQueueAndNegotiator
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryCardKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.EntertainmentFreezeController
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryEnforcementMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuarySpotlightCard
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryWheelContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryWheelEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.StrictEnforcementEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TaskBreakpointSnapshot
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ThinkingDrillItem
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ThinkingGymEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ThinkingTier
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedFsrsMemoryEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.WeekPlanRecord
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.WindowOverlayGuard
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.GeminiLiveProbe
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.MicroBlockService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.RefreezeAlarmReceiver
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ScreenshotHandoffHelper
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TailscaleBridgeClient
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.UsageStatsCollector
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoApiAgent
import java.util.concurrent.Executors
import kotlin.math.max

/**
 * V18.0.0 「时之轮 · 随机交互与结果圣殿」全屏统一主弹面 Activity。
 *
 * 将早晚巡检、主动抽查、S1-S3 强接管、黑名单踢出、专注期桌面收拢、Live 伴航断线全数收归此单页：
 * - 随机轮转 10+ 种可直编/直查结果卡片，也可由顶部模块化胶囊条一键切入指定卡片；
 * - 零全屏模糊、全异步 状态构建、不卡豆包输入法；
 * - 暂停试做需先通过渐进多击阻尼（不再允许 1 键误触跳过）。
 */
class FocusSanctuaryActivity : Activity() {

    private lateinit var webView: WebView
    private var webReady = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private val bgExec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "YumaoSanctuaryBg").apply { isDaemon = true }
    }

    @Volatile private var mandatoryTakeover = false
    @Volatile private var stageLevel = 0
    @Volatile private var takeoverReason = ""
    @Volatile private var blockedPkg = ""
    @Volatile private var forcedCardCode = ""
    @Volatile private var seedOffset = System.currentTimeMillis()
    @Volatile private var currentCard: SanctuarySpotlightCard? = null
    @Volatile private var currentQuiz: OfflineSeedBank.SeedQuestion? = null
    @Volatile private var lastPushedHash = 0
    @Volatile private var lastTelemetryExposedCode = ""
    @Volatile private var lastUserInteractionWallMs = System.currentTimeMillis()
    @Volatile private var lastFiredStallTier = 0
    @Volatile private var warmupOffset = 0
    @Volatile private var lastBackpressureDebtTicks = 0
    @Volatile private var lastSpokenBpStage = 0
    @Volatile private var currentDrill: ThinkingDrillItem? = null
    @Volatile private var currentDrillShuffled: io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ShuffledDrillView? = null
    @Volatile private var currentDrillSeed = 0L
    @Volatile private var currentDrillShownMs = 0L
    @Volatile private var drillScaffoldMode = false
    @Volatile private var awaitingFreshVariant = false
    @Volatile private var drillPasteSuspected = false
    @Volatile private var lastThinkingVerdictMap: Map<String, Any?>? = null
    @Volatile private var lastCounterfactualMap: Map<String, Any?>? = null
    @Volatile private var pendingSpeechField = "warmupWhatIfIn"
    @Volatile private var lastHeadsetProactiveNudgeMs = 0L
    private val recentDrillAnswers = ArrayList<String>()
    private val recentSeenDrillIds = ArrayDeque<String>()

    private fun recordAndLoadNewDrill(db: YumaoDb, tier: ThinkingTier, now: Long): io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ShuffledDrillView {
        val excl = recentSeenDrillIds.toSet()
        val picked = db.pickNextThinkingDrillExcluding(tier, excl)
        currentDrill = picked
        currentDrillSeed = now + picked.id.hashCode()
        val shuffled = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CognitiveChallengeEngine.shuffleStep2Choices(picked, currentDrillSeed)
        currentDrillShuffled = shuffled
        currentDrillShownMs = now
        drillScaffoldMode = false
        drillPasteSuspected = false
        lastThinkingVerdictMap = null
        lastCounterfactualMap = null
        if (recentSeenDrillIds.size >= 15) recentSeenDrillIds.removeFirst()
        recentSeenDrillIds.addLast(picked.id)
        db.touchThinkingDrillShown(picked.id)
        return shuffled
    }

    private fun ensureCurrentShuffled(db: YumaoDb, tier: ThinkingTier, now: Long): io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ShuffledDrillView {
        val existing = currentDrillShuffled
        if (existing != null && currentDrill?.id == existing.drill.id) return existing
        val d = currentDrill ?: return recordAndLoadNewDrill(db, tier, now)
        val shuffled = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CognitiveChallengeEngine.shuffleStep2Choices(d, now + d.id.hashCode())
        currentDrillShuffled = shuffled
        return shuffled
    }

    private val tickerRunnable = object : Runnable {
        override fun run() {
            if (isShowing) {
                val now = System.currentTimeMillis()
                val app = applicationContext ?: this@FocusSanctuaryActivity
                val microRunning = YumaoPrefs.microBlockEndWallMs(app) > now
                if (!microRunning) {
                    val stallSec = ((now - lastUserInteractionWallMs) / 1000L).toInt().coerceAtLeast(0)
                    val inThinkingCard = currentCard?.kind == SanctuaryCardKind.COGNITIVE_WARMUP
                    val strictOrMandatory = mandatoryTakeover ||
                        YumaoPrefs.sanctuaryMode(app) == SanctuaryEnforcementMode.STRICT_PORTAL ||
                        inThinkingCard
                    val bp = ActiveBackpressureEngine.evaluateStall(
                        stallSec = stallSec,
                        alreadyDeductedDebtTicks = lastBackpressureDebtTicks,
                        currentBankMin = YumaoPrefs.breakBankBalanceMin(app),
                        isMandatoryContext = strictOrMandatory,
                    )
                    if (bp.bankDebtDeltaMin < 0) {
                        lastBackpressureDebtTicks = bp.totalDebtTicksNow
                        val nextBal = YumaoPrefs.applyBackpressureDebtMinutes(app, bp.bankDebtDeltaMin)
                        bgExec.execute {
                            runCatching {
                                YumaoDb.get(app).logDispatchEvent(
                                    channel = "active_backpressure_debt",
                                    target = "sanctuary_stall_${stallSec}s",
                                    outcome = DispatchOutcome.PENALIZED,
                                    durationSec = stallSec,
                                    bankDeltaMin = bp.bankDebtDeltaMin,
                                    verdictText = "静止空转满 ${stallSec}s 主动倒逼扣 ${bp.bankDebtDeltaMin}m（余 ${nextBal}m）",
                                    nowWallMs = now,
                                )
                            }
                        }
                        Toast.makeText(
                            this@FocusSanctuaryActivity,
                            "已空转 ${stallSec}s 倒逼扣 ${bp.bankDebtDeltaMin}m（当前余额 ${nextBal}m）",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                    if (bp.speakPromptAloud && bp.stage.level > lastSpokenBpStage) {
                        lastSpokenBpStage = bp.stage.level
                        if (bp.stage == BackpressureStage.STAGE1_ZERO_TYPING_VOICE) {
                            io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoVoiceSpeaker.speakPrivateHeadsetCoach(
                                app,
                                "已卡四十五秒，别硬打字憋着，直接点二选一或语音口述一句因果。",
                                forceSpeakerIfStrict = true,
                            )
                        }
                    }
                    val tier = StrictEnforcementEngine.evaluateStallTier(stallSec, strictOrMandatory)
                    if (tier > lastFiredStallTier) {
                        lastFiredStallTier = tier
                        when (tier) {
                            1 -> io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoVoiceSpeaker.triggerAlertFeedback(
                                app,
                                longArrayOf(0L, 140L),
                                toneLevel = 1,
                            )
                            2 -> {
                                io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoVoiceSpeaker.triggerAlertFeedback(
                                    app,
                                    longArrayOf(0L, 220L, 90L, 220L),
                                    toneLevel = 2,
                                )
                                if (io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoVoiceSpeaker.isHeadsetConnected(app)) {
                                    io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoVoiceSpeaker.speakPrivateHeadsetCoach(
                                        app,
                                        "圣殿静止六十秒，请立即选一块积木或用语音口述打破发呆。",
                                    )
                                } else {
                                    val noPlan = runCatching { YumaoDb.get(app).listTodaySlices().none { it.status != "done" } }.getOrDefault(false)
                                    val cue = if (noPlan) {
                                        io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AcousticCueKind.MORNING_NO_PLAN
                                    } else {
                                        io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AcousticCueKind.POPUP_STALL_45S
                                    }
                                    io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoVoiceSpeaker.speakAcousticToGeminiLive(app, cue)
                                }
                            }
                            3 -> {
                                io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoVoiceSpeaker.triggerAlertFeedback(
                                    app,
                                    longArrayOf(0L, 360L, 100L, 360L, 100L, 360L),
                                    toneLevel = 3,
                                )
                                io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoVoiceSpeaker.speakPrivateHeadsetCoach(
                                    app,
                                    "已僵持两分钟，先完成眼前一步思维健身房再出发。",
                                    forceSpeakerIfStrict = true,
                                )
                                forcedCardCode = SanctuaryCardKind.COGNITIVE_WARMUP.code
                                lastPushedHash = 0
                                pushStateAsync(shuffle = true)
                            }
                        }
                    }
                }
                pushStateAsync(shuffle = false)
                mainHandler.postDelayed(this, 2_000L)
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        ClaudeTheme.applyLightStatusBar(this, "#F5F6F8", true)

        applyIntentExtras(intent)

        webView = WebView(this).apply {
            ClaudeTheme.configurePorcelainWebView(this, dark = false, allowFileAccess = false)
            addJavascriptInterface(SanctuaryBridge(), "SanctuaryBridge")
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: android.webkit.WebResourceRequest?): Boolean {
                    val u = request?.url?.toString().orEmpty()
                    return !u.startsWith("file:///android_asset/")
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    webReady = true
                    lastPushedHash = 0
                    pushStateAsync(shuffle = true)
                }
            }
            loadUrl("file:///android_asset/sanctuary/index.html")
        }

        setContentView(
            webView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (intent != null) {
            setIntent(intent)
            applyIntentExtras(intent)
            lastPushedHash = 0
            pushStateAsync(shuffle = true)
        }
    }

    private fun applyIntentExtras(src: Intent?) {
        if (src == null) return
        mandatoryTakeover = src.getBooleanExtra(EXTRA_MANDATORY_TAKEOVER, false) ||
            YumaoPrefs.mandatoryTakeoverPending(this)
        stageLevel = src.getIntExtra(EXTRA_STAGE_LEVEL, YumaoPrefs.escalationStage(this))
        takeoverReason = src.getStringExtra(EXTRA_REASON).orEmpty()
        blockedPkg = src.getStringExtra(EXTRA_BLOCKED_PKG).orEmpty()
        forcedCardCode = src.getStringExtra(EXTRA_FORCE_CARD_CODE).orEmpty().trim()
        lastUserInteractionWallMs = System.currentTimeMillis()
        lastFiredStallTier = 0
        lastBackpressureDebtTicks = 0
        lastSpokenBpStage = 0
    }

    override fun onResume() {
        super.onResume()
        isShowing = true
        lastUserInteractionWallMs = System.currentTimeMillis()
        lastFiredStallTier = 0
        lastBackpressureDebtTicks = 0
        lastSpokenBpStage = 0
        AnchorA11yService.sanctuaryResumed = true
        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TelemetryBlackbox.markScreenEnter(this, "sanctuary", if (mandatoryTakeover) "takeover" else "normal")
        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ServiceRevivalCoordinator.reviveAllBackgroundMonitors(this, "sanctuary")
        WindowOverlayGuard.dismissGuardLockOverlays()
        lastPushedHash = 0
        pushStateAsync(shuffle = false)
        mainHandler.removeCallbacks(tickerRunnable)
        mainHandler.post(tickerRunnable)
        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TailscaleBridgeClient.syncIfStaleOnResume(this) {
            mainHandler.post { pushStateAsync(shuffle = false) }
        }
        YumaoApiAgent.prefetchThinkingDrillsIfNeededAsync(
            this,
            ThinkingTier.fromCode(YumaoPrefs.currentThinkingTierCode(this)),
        ) {}
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_SPEECH_INPUT && resultCode == RESULT_OK) {
            val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()?.trim().orEmpty()
            if (spoken.isNotEmpty()) {
                val fieldJson = AnchorJson.encode(pendingSpeechField)
                val textJson = AnchorJson.encode(spoken)
                mainHandler.post {
                    if (webReady && !isDestroyed) {
                        webView.evaluateJavascript("window.onSanctuaryVoiceText($fieldJson, $textJson)", null)
                    }
                }
            }
        }
    }

    override fun onPause() {
        isShowing = false
        AnchorA11yService.sanctuaryResumed = false
        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TelemetryBlackbox.recordScreenExit(this, "sanctuary", "leave", lastTelemetryExposedCode)
        mainHandler.removeCallbacks(tickerRunnable)
        super.onPause()
    }

    override fun onDestroy() {
        isShowing = false
        AnchorA11yService.sanctuaryResumed = false
        mainHandler.removeCallbacksAndMessages(null)
        bgExec.shutdownNow()
        runCatching { webView.destroy() }
        super.onDestroy()
    }

    @Volatile private var userShuffleRequested = false

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (mandatoryTakeover && YumaoPrefs.mandatoryTakeoverPending(this)) {
            Toast.makeText(this, "S${max(1, stageLevel)} 强接管待解除：点圆盘中心直接开跑 10m", Toast.LENGTH_SHORT).show()
            return
        }
        super.onBackPressed()
    }

    private fun pushStateAsync(shuffle: Boolean) {
        if (isFinishing || isDestroyed || bgExec.isShutdown) return
        val app = applicationContext ?: this
        if (shuffle) {
            seedOffset = System.currentTimeMillis()
        }
        runCatching {
            bgExec.execute {
                runCatching {
                    val now = System.currentTimeMillis()
                    val db = YumaoDb.get(app)
                    val todayKey = YumaoDb.todayKey(now)
                    val todayLocal = HierarchicalHorizonEngine.parseDayOrToday(todayKey)
                    val wkKey = HierarchicalHorizonEngine.isoWeekKey(todayLocal)
                    val slices = db.listTodaySlices(todayKey)
                    val openSlices = slices.filter { it.status != "done" }
                    val doneSlices = db.countTodayVerificationUnits(todayKey).first.coerceAtLeast(slices.count { it.status == "done" })
                    val activeSlice = slices.firstOrNull { it.status == "running" } ?: openSlices.firstOrNull()
                    val tracks = YumaoPrefs.longHorizonTracks(app)
                    val activeTrack = tracks.firstOrNull { it.id == YumaoPrefs.activeHorizonTrackId(app) } ?: tracks.firstOrNull()

                    UsageStatsCollector.refreshAsyncIfStale(app, maxAgeMs = 30_000L)
                    val usage = db.summarizeDays(3).firstOrNull { it.day == todayKey }
                    val chState = YumaoPrefs.activeChallengeState(app)
                    val usageGranted = UsageStatsCollector.hasUsageStatsAccess(app)
                    val real72h = db.listOpenRealTasks(8)
                    val weekRec = YumaoPrefs.weekPlanFor(app, wkKey)
                    val dayJournal = YumaoPrefs.dayJournalFor(app, todayKey)
                    val harvestRaw = YumaoPrefs.lastHarvestedRawText(app)
                    val compiled = DeepSeekCounselEngine.decodeCompiledHarvest(YumaoPrefs.lastCompiledHarvestJson(app))
                    val hasPendingHarvest = harvestRaw.isNotBlank() || compiled != null
                    val harvestSummary = compiled?.summary?.ifBlank { harvestRaw.take(48) } ?: harvestRaw.take(48)

                    val quiz: OfflineSeedBank.SeedQuestion? = if (shuffle || currentQuiz == null) {
                        runCatching { db.pickNextQuizQuestion(emptySet()) }.getOrNull()
                    } else {
                        currentQuiz
                    }
                    currentQuiz = quiz
                    val qCorrectIdx = ((quiz?.answer?.trim()?.uppercase()?.firstOrNull() ?: 'A') - 'A')
                        .coerceIn(0, ((quiz?.options?.size ?: 1) - 1).coerceAtLeast(0))

                    val (hw, _) = GeminiLiveProbe.resolveLiveEvaluationSync(app, packageName, now)
                    val liveOn = hw.effectiveMicOrVoice || hw.effectiveScreenShare || hw.effectiveCamera ||
                        AnchorA11yService.latestLiveOnline || AnchorA11yService.latestGuidedVisionOverlay

                    val recent = YumaoPrefs.recentSanctuaryCardCodes(app)
                    val anchor12 = YumaoPrefs.pinnedFocusAnchor12(app).ifBlank {
                        activeSlice?.title ?: "此刻专心攻克眼下 1 小步"
                    }

                    val dueRecall = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SpacedRecallQueueEngine.pickDueItem(
                        YumaoPrefs.spacedRecallQueue(app),
                        now,
                    )

                    val warmupItem = CognitiveWarmupEngine.pickDailyWarmup(todayKey, warmupOffset)
                    val warmupDone = YumaoPrefs.lastWarmupDoneDay(app) == todayKey
                    val energyBand = EnergyBand.fromCode(YumaoPrefs.energyBandCode(app))
                    val adaptivePlan = EnergyAndBreakpointEngine.recommendAdaptivePlan(
                        band = energyBand,
                        baseTargetSlots = YumaoPrefs.dailyTargetSlots(app),
                    )
                    val recoveryVerdict = EnergyAndBreakpointEngine.evaluateRecoveryWindow(
                        recoveryUntilWallMs = YumaoPrefs.l0RecoveryUntilWallMs(app),
                        nowWallMs = now,
                    )
                    val bpSnap = EnergyAndBreakpointEngine.decodeBreakpoint(YumaoPrefs.lastBreakpointJson(app))
                    val thinkingTier = ThinkingTier.fromCode(YumaoPrefs.currentThinkingTierCode(app))
                    val activeShuffled = if (currentDrill == null || shuffle) {
                        if (shuffle) awaitingFreshVariant = false
                        recordAndLoadNewDrill(db, thinkingTier, now)
                    } else {
                        ensureCurrentShuffled(db, thinkingTier, now)
                    }
                    val activeDrill = activeShuffled.drill
                    if (currentDrillShownMs <= 0L) currentDrillShownMs = now

                    val aiStreakSec = YumaoPrefs.aiUnverifiedStreakSec(app)
                    val shanghaiCal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Shanghai")).apply {
                        timeInMillis = now
                    }
                    val hourOfDay = shanghaiCal.get(java.util.Calendar.HOUR_OF_DAY)
                    val inBreakPass = YumaoPrefs.tempUnfreezeUntilWallMs(app) > now
                    val aiValveDecision = AiDriftValveEngine.evaluate(
                        aiUnverifiedStreakSec = aiStreakSec,
                        enabled = YumaoPrefs.aiDriftValveEnabled(app),
                        inBreakPass = inBreakPass,
                        inBedtimeOrMidday = hourOfDay >= 23 || hourOfDay < 6,
                        inL0Recovery = recoveryVerdict.active,
                        lastResolvedWallMs = YumaoPrefs.lastAiValveResolvedWallMs(app),
                        nowWallMs = now,
                        extensionsUsedToday = YumaoPrefs.aiValveExtensionsUsedToday(app, todayKey),
                    )

                    val effectiveForce = if (shuffle) forcedCardCode else ""
                    val card = if (shuffle || currentCard == null) {
                        val picked = SanctuaryWheelEngine.pickNextSpotlightCard(
                            SanctuaryWheelContext(
                                focusAnchor12 = anchor12,
                                activeTrackTitle = activeTrack?.title.orEmpty(),
                                currentSliceTitle = activeSlice?.title.orEmpty(),
                                liveConnected = liveOn,
                                escalationStage = if (mandatoryTakeover) max(1, stageLevel) else YumaoPrefs.escalationStage(app),
                                todayCompletedSlices = doneSlices,
                                dailyTargetSlots = YumaoPrefs.dailyTargetSlots(app),
                                breakBankMin = YumaoPrefs.breakBankBalanceMin(app),
                                openFragmentCount = db.listMemories(kindFilter = "fragment", limit = 30).count { !it.resolved },
                                quizQuestionTitle = quiz?.stem.orEmpty(),
                                quizChoices = quiz?.options.orEmpty(),
                                quizCorrectIndex = qCorrectIdx,
                                quizExplain = quiz?.analysis.orEmpty(),
                                recentCardCodes = recent,
                                seed = seedOffset,
                                openSliceCount = openSlices.size,
                                weekOneThing = weekRec?.focusOneThing.orEmpty(),
                                todayPlanNote = weekRec?.dayNotes?.get(todayKey).orEmpty(),
                                breakpoint10s = bpSnap?.toDisplayLine() ?: activeTrack?.lastBreakpoint10s.orEmpty(),
                                urgentRealTaskCount = real72h.size,
                                urgentRealTaskTitle = real72h.firstOrNull()?.title.orEmpty(),
                                studyMin = usage?.studyMin ?: 0,
                                aiMin = usage?.aiMin ?: 0,
                                greyMin = usage?.effectiveGreyZoneMin ?: 0,
                                entMin = usage?.entertainmentMin ?: 0,
                                hasPendingHarvestOrCompiled = hasPendingHarvest,
                                pendingHarvestSummary = harvestSummary,
                                todayEnergyScore = dayJournal?.energyScore ?: 3,
                                todayJournalSummary = dayJournal?.summaryLine.orEmpty(),
                                forceKindCode = effectiveForce,
                                dueSpacedRecall = dueRecall,
                                userRequestedShuffle = shuffle && userShuffleRequested,
                                warmupCase = warmupItem,
                                warmupDoneToday = warmupDone,
                                aiValveDue = aiValveDecision.shouldTrigger,
                                aiUnverifiedStreakMin = aiValveDecision.streakMin,
                            ),
                        )
                        if (shuffle) {
                            forcedCardCode = ""
                            userShuffleRequested = false
                        }
                        YumaoPrefs.pushRecentSanctuaryCardCode(app, picked.kind.code)
                        currentCard = picked
                        picked
                    } else {
                        currentCard!!
                    }
                    if (card.kind.code != lastTelemetryExposedCode) {
                        lastTelemetryExposedCode = card.kind.code
                        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TelemetryBlackbox.recordEvent(
                            app,
                            "sanctuary_expose_${card.kind.code}",
                        )
                    }

                    val microEnd = YumaoPrefs.microBlockEndWallMs(app)
                    val remSec = if (microEnd > now) ((microEnd - now) / 1000L).toInt() else 0
                    val lastVerWall = db.lastVerificationWallMs()
                    val freshRecentImg = ScreenshotHandoffHelper.hasFreshImageQuick(app)
                    val dsKeySet = YumaoPrefs.apiKey(app).isNotBlank()

                    val skillStats = YumaoPrefs.skillMasteryStatsMap(app)
                    val activeSkill = ThinkingGymEngine.resolveSkillForDrill(activeDrill)
                    val activeMove = ThinkingGymEngine.resolveMoveForDrill(activeDrill)
                    val isWarmupCard = card.kind == SanctuaryCardKind.COGNITIVE_WARMUP
                    val cardTitleOut = if (isWarmupCard) {
                        "六骰子乒乓教练 · ${activeMove.code} ${activeMove.shortLabel} × ${activeSkill.code} ${activeSkill.shortLabel}"
                    } else {
                        card.title
                    }
                    val cardSubtitleOut = if (isWarmupCard) {
                        "${activeDrill.domain}（${activeDrill.dimension}）· 每拍只答 1 个小问题"
                    } else {
                        card.subtitle
                    }
                    val headsetOnNow = io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoVoiceSpeaker.isHeadsetConnected(app)
                    val headsetCoachOnNow = YumaoPrefs.headsetPrivateCoachEnabled(app)
                    if (headsetOnNow && headsetCoachOnNow && (now - lastHeadsetProactiveNudgeMs) >= 90_000L) {
                        lastHeadsetProactiveNudgeMs = now
                        val promptSpeech = if (isWarmupCard) {
                            "耳机教练已就位。${activeMove.shortLabel}训练：${activeDrill.step1FactPrompt}"
                        } else {
                            "耳机同步：当前停点${anchor12.take(18)}，现在翻开手头第一页开始。"
                        }
                        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoVoiceSpeaker.speakPrivateHeadsetCoach(
                            app,
                            promptSpeech,
                            forceSpeakerIfStrict = false,
                        )
                    }

                    val payload = linkedMapOf<String, Any?>(
                        "focusAnchor12" to anchor12,
                        "sanctuaryMode" to YumaoPrefs.sanctuaryMode(app).code,
                        "sanctuaryModeLabel" to YumaoPrefs.sanctuaryMode(app).label,
                        "mandatoryTakeover" to (mandatoryTakeover && YumaoPrefs.mandatoryTakeoverPending(app)),
                        "takeoverReason" to takeoverReason.ifBlank {
                            if (blockedPkg.isNotBlank()) "已从[$blockedPkg]拉回时之轮正面入口，点圆盘中心直接开跑 10m。"
                            else "主动强接管待解除，直接点右侧红钮或圆盘中心开跑即可解除。"
                        },
                        "blockedPkg" to blockedPkg,
                        "liveConnected" to liveOn,
                        "liveLabel" to if (liveOn) "Live 伴航在线" else "Live 离线 · 点此唤起",
                        "microBlockRemainingSec" to remSec,
                        "todayCompletedSlices" to doneSlices,
                        "dailyTargetSlots" to YumaoPrefs.dailyTargetSlots(app),
                        "breakBankMin" to YumaoPrefs.breakBankBalanceMin(app),
                        "card" to mapOf(
                            "kind" to card.kind.code,
                            "badge" to card.kind.badge,
                            "colorHex" to card.kind.colorHex,
                            "title" to cardTitleOut,
                            "subtitle" to cardSubtitleOut,
                            "primaryActionLabel" to card.primaryActionLabel,
                            "suggestedMinutes" to card.suggestedMinutes,
                            "quizChoices" to card.quizChoices,
                            "quizCorrectIndex" to card.quizCorrectIndex,
                            "quizExplain" to card.quizExplain,
                        ),
                        "safeApps" to buildSafeDockEntries(app),
                        "quickBricks" to LegoBlockSchedulerEngine.DEFAULT_BRICKS.take(6).map { b ->
                            mapOf("id" to b.id, "title" to b.title, "slotsCount" to b.slotsCount)
                        },
                        "openSlices" to openSlices.take(6).map { sl ->
                            mapOf("id" to sl.id, "title" to sl.title, "durationMin" to sl.durationMin)
                        },
                        "horizonEdit" to mapOf(
                            "weekKey" to wkKey,
                            "todayKey" to todayKey,
                            "weekOneThing" to (weekRec?.focusOneThing.orEmpty()),
                            "todayPlanNote" to (weekRec?.dayNotes?.get(todayKey).orEmpty()),
                            "breakpoint10s" to (activeTrack?.lastBreakpoint10s.orEmpty()),
                        ),
                        "latches" to mapOf(
                            "timeWallOk" to (lastVerWall <= 0L || (now - lastVerWall) >= 9 * 60_000L),
                            "freshPicOk" to freshRecentImg,
                            "deepSeekReady" to dsKeySet,
                        ),
                        "fourBuckets" to mapOf(
                            "studyMin" to (usage?.studyMin ?: 0),
                            "aiMin" to (usage?.aiMin ?: 0),
                            "greyMin" to (usage?.effectiveGreyZoneMin ?: 0),
                            "entMin" to (usage?.entertainmentMin ?: 0),
                        ),
                        "realTasks" to real72h.take(4).map { rt ->
                            mapOf("id" to rt.id, "title" to rt.title, "dueLabel" to rt.dueLabel, "firstStep" to rt.firstStep)
                        },
                        "journal" to mapOf(
                            "energyScore" to (dayJournal?.energyScore ?: 3),
                            "summaryLine" to (dayJournal?.summaryLine.orEmpty()),
                            "tomorrowFirst10s" to YumaoPrefs.lastTomorrowFirst10s(app),
                        ),
                        "pendingHarvest" to mapOf(
                            "hasAny" to hasPendingHarvest,
                            "hasCompiled" to (compiled != null),
                            "summary" to harvestSummary,
                        ),
                        "moduleKinds" to SanctuaryCardKind.entries.map {
                            mapOf("code" to it.code, "label" to it.badge, "group" to it.groupCode)
                        },
                        "warmupCase" to mapOf(
                            "id" to warmupItem.id,
                            "domainBadge" to warmupItem.domainBadge,
                            "scenario" to warmupItem.scenario,
                            "question" to warmupItem.question,
                            "choices" to warmupItem.choices,
                            "correctIndex" to warmupItem.correctIndex,
                            "causalPrompt" to warmupItem.causalPrompt,
                            "doneToday" to warmupDone,
                        ),
                        "headsetConnected" to io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoVoiceSpeaker.isHeadsetConnected(app),
                        "geminiSkills" to io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiSkillKind.entries.map {
                            mapOf("code" to it.code, "title" to it.title, "badge" to it.badge)
                        },
                        "dueSpacedRecallId" to (dueRecall?.id.orEmpty()),
                        "pcBridgeReady" to io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TailscaleBridgeProtocol.normalizeHost(YumaoPrefs.tailscaleBridgeConfig(app).host).isNotEmpty(),
                        "usageStatsGranted" to usageGranted,
                        "activeChallengeTainted" to (chState?.status == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ChallengeCodeStatus.TAINTED),
                        "challengeOffenderPkg" to (chState?.taintOffenderPkg.orEmpty()),
                        "pauseQuiz" to quiz?.let { q ->
                            val corrIdx = ((q.answer.trim().uppercase().firstOrNull() ?: 'A') - 'A')
                                .coerceIn(0, (q.options.size - 1).coerceAtLeast(0))
                            mapOf(
                                "stem" to q.stem,
                                "options" to q.options.take(4),
                                "correctIndex" to corrIdx,
                                "explain" to q.analysis,
                            )
                        },
                        "stallTier" to StrictEnforcementEngine.evaluateStallTier(
                            ((now - lastUserInteractionWallMs) / 1000L).toInt().coerceAtLeast(0),
                            mandatoryTakeover || YumaoPrefs.sanctuaryMode(app) == SanctuaryEnforcementMode.STRICT_PORTAL,
                        ),
                        "energyBand" to mapOf(
                            "code" to energyBand.code,
                            "label" to energyBand.label,
                            "recommendedSliceMin" to adaptivePlan.recommendedSliceMin,
                            "scaledTargetSlots" to adaptivePlan.scaledTargetSlots,
                            "hint" to adaptivePlan.hint,
                        ),
                        "l0Recovery" to mapOf(
                            "active" to recoveryVerdict.active,
                            "remainingSec" to recoveryVerdict.remainingSec,
                            "reason" to recoveryVerdict.reason,
                            "canActivate" to EnergyAndBreakpointEngine.canActivateL0Recovery(doneSlices, energyBand == EnergyBand.LOW_1_3),
                        ),
                        "pinnedBreakpoint" to mapOf(
                            "line" to (bpSnap?.toDisplayLine() ?: activeTrack?.lastBreakpoint10s.orEmpty().ifBlank { "先翻开手头第 1 页做 1 题" }),
                            "exactLocation" to (bpSnap?.exactLocation.orEmpty()),
                            "next10sAction" to (bpSnap?.next10sAction.orEmpty()),
                        ),
                        "activeSliceProofSpec" to YumaoPrefs.activeSliceProofSpec(app),
                    )
                    val gymDoneToday = YumaoPrefs.todayThinkingGymDoneCount(app, todayKey)
                    val floorStatus = AvoidanceFlexAndChiefOfStaffEngine.evaluateDailyFloor(gymDoneToday, doneSlices)
                    val floorDays = db.listFloorKeptDays(90)
                    var streakDays = 0
                    var cursorDay = if (todayKey in floorDays) todayLocal else todayLocal.minusDays(1)
                    while (cursorDay.toString() in floorDays && streakDays < 90) {
                        streakDays++
                        cursorDay = cursorDay.minusDays(1)
                    }
                    val fsrsSum = db.countFsrsAssetsSummary()
                    val gymStats = db.getThinkingStatsSummary(7)
                    val flexUsed = YumaoPrefs.todayFlexUsedCount(app, todayKey)
                    val zeroFloorDays = db.countConsecutiveZeroFloorDays(todayKey)
                    val evoSnap = AvoidanceFlexAndChiefOfStaffEngine.buildEvolutionSnapshot(
                        floorStatus = floorStatus,
                        streakDays = streakDays,
                        thinkingTierCode = thinkingTier.code,
                        totalGymSessions = gymStats.first,
                        independentGymPasses = gymStats.second,
                        ifThenRuleCount = fsrsSum.third,
                        fsrsMasteredCount = (fsrsSum.first - fsrsSum.second).coerceAtLeast(0),
                        dueReviewCount = fsrsSum.second,
                        flexUsedToday = flexUsed,
                        consecutiveZeroFloorDays = zeroFloorDays,
                    )
                    val recent7dSlots = db.countVerifiedSlotsByDay(7).values.sum()
                    val laggingTracks = MultiHorizonDagEngine.findLaggingTracksOverThreshold(tracks, recent7dSlots, todayKey)
                    val maxAvoidTrack = tracks.maxByOrNull { db.countConsecutiveDaysAvoided(it.title, todayKey) }
                    val maxAvoidDays = maxAvoidTrack?.let { db.countConsecutiveDaysAvoided(it.title, todayKey) } ?: 0
                    val chiefTrigger = AvoidanceFlexAndChiefOfStaffEngine.evaluateChiefOfStaffTrigger(
                        hourOfDay = hourOfDay,
                        openSlicesCount = openSlices.size,
                        eveningSettledToday = dayJournal != null && dayJournal.summaryLine.isNotBlank(),
                        tomorrowFirstStep = YumaoPrefs.lastTomorrowFirst10s(app),
                        maxTrackLagPct = laggingTracks.maxOfOrNull { it.second } ?: 0,
                        repeatedAvoidedTrackTitle = maxAvoidTrack?.title ?: activeTrack?.title.orEmpty(),
                        consecutiveDaysAvoided = maxAvoidDays,
                    )
                    val stallSecNow = if (microEnd > now) 0 else ((now - lastUserInteractionWallMs) / 1000L).toInt().coerceAtLeast(0)
                    val bpVerdict = ActiveBackpressureEngine.evaluateStall(
                        stallSec = stallSecNow,
                        alreadyDeductedDebtTicks = lastBackpressureDebtTicks,
                        currentBankMin = YumaoPrefs.breakBankBalanceMin(app),
                        isMandatoryContext = mandatoryTakeover ||
                            YumaoPrefs.sanctuaryMode(app) == SanctuaryEnforcementMode.STRICT_PORTAL ||
                            card.kind == SanctuaryCardKind.COGNITIVE_WARMUP,
                    )
                    payload["evolutionSnapshot"] = mapOf(
                        "floorKept" to evoSnap.floorKept,
                        "floorHeadline" to floorStatus.headline,
                        "streakDays" to evoSnap.streakDays,
                        "thinkingTierCode" to evoSnap.thinkingTierCode,
                        "tierLabel" to thinkingTier.label,
                        "independentPassRatePct" to evoSnap.independentPassRatePct,
                        "ifThenRuleCount" to evoSnap.ifThenRuleCount,
                        "fsrsMasteredCount" to evoSnap.fsrsMasteredCount,
                        "dueReviewCount" to evoSnap.dueReviewCount,
                        "flexRemainingToday" to evoSnap.flexRemainingToday,
                        "consecutiveZeroFloorDays" to evoSnap.consecutiveZeroFloorDays,
                        "softwareCeilingAlert" to evoSnap.softwareCeilingAlert,
                    )
                    payload["chiefOfStaff"] = mapOf(
                        "triggered" to chiefTrigger.triggered,
                        "kind" to chiefTrigger.kind.code,
                        "targetTrackTitle" to chiefTrigger.targetTrackTitle,
                        "headline" to chiefTrigger.headline,
                    )
                    val quotaRatioNow = YumaoPrefs.geminiLiveToTextRatio(app)
                    val quotaEval = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveCompanionEngine.evaluateTextModeGate(
                        todayLiveSec = YumaoPrefs.todayLiveOnlineSec(app),
                        todayGeminiTextUsedSec = YumaoPrefs.todayGeminiTextUsedSec(app),
                        verifiedSlotsToday = doneSlices,
                        ratioLiveToText = quotaRatioNow,
                        enabled = YumaoPrefs.geminiTextQuotaGuardEnabled(app),
                    )
                    val draftStreakNow = YumaoPrefs.continuousGeminiTextStreakSec(app)
                    val draftBaton = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveCompanionEngine.evaluateDraftToLiveBaton(
                        liveOnline = liveOn,
                        continuousTextStreakSec = draftStreakNow,
                        enabled = YumaoPrefs.geminiTextQuotaGuardEnabled(app),
                    )
                    payload["aiValve"] = mapOf(
                        "due" to (aiValveDecision.shouldTrigger || quotaEval.blocked || draftBaton.shouldForceLiveHandoff),
                        "streakMin" to aiValveDecision.streakMin,
                        "reason" to if (draftBaton.shouldForceLiveHandoff) draftBaton.actionHint else aiValveDecision.reason,
                        "freeExtensionAvailable" to aiValveDecision.freeExtensionAvailable,
                        "extensionsUsedToday" to YumaoPrefs.aiValveExtensionsUsedToday(app, todayKey),
                        "lastContextSnippet" to harvestRaw.take(120),
                        "draftStreakSec" to draftStreakNow,
                        "draftRemainingSec" to draftBaton.remainingDraftSec,
                        "draftBatonDue" to draftBaton.shouldForceLiveHandoff,
                        "draftHeadline" to draftBaton.headline,
                        "liveTextQuota" to mapOf(
                            "enabled" to YumaoPrefs.geminiTextQuotaGuardEnabled(app),
                            "ratio" to quotaRatioNow,
                            "liveMin" to (quotaEval.todayLiveSec / 60),
                            "usedTextMin" to (quotaEval.todayGeminiTextUsedSec / 60),
                            "earnedTextMin" to (quotaEval.earnedTextSec / 60),
                            "remainingTextMin" to (quotaEval.remainingTextSec / 60),
                            "blocked" to quotaEval.blocked,
                        ),
                    )
                    payload["headsetCoachEnabled"] = headsetCoachOnNow
                    val skillList = ThinkingGymEngine.buildSkillMasteryList(skillStats)
                    val weakestSkill = skillList.minByOrNull { it.independentPasses * 10 + it.totalAttempts }?.skill ?: activeSkill
                    val psSnapshot = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PersonalStateSnapshot(
                        activeTrack = activeTrack?.title?.ifBlank { "考编 / 求职" } ?: "考编 / 求职",
                        stageGoal = activeTrack?.currentReadyMilestone()?.title?.ifBlank { weekRec?.focusOneThing.orEmpty() }?.ifBlank { "稳步推进主线" } ?: "稳步推进主线",
                        currentTask = openSlices.firstOrNull()?.title?.ifBlank { anchor12 } ?: anchor12,
                        breakpoint10s = (bpSnap?.toDisplayLine() ?: activeTrack?.lastBreakpoint10s.orEmpty().ifBlank { "先翻开手头第 1 页" }),
                        energyScore = dayJournal?.energyScore ?: 3,
                        currentMode = if (microEnd > now) "专注推进" else if (card.kind == SanctuaryCardKind.COGNITIVE_WARMUP) "思维训练" else "待命起步",
                        recentWeakness = "${weakestSkill.code} ${weakestSkill.shortLabel}",
                        nextRecall = dueRecall?.topic?.ifBlank { "待定变式复测" } ?: if (fsrsSum.second > 0) "今日 ${fsrsSum.second} 条 FSRS 到期" else "暂无到期复测",
                    )
                    payload["personalState8"] = psSnapshot.toMap()
                    val curfewPolicy = YumaoPrefs.nightCurfewPolicy(app).normalized()
                    val minuteNow = shanghaiCal.get(java.util.Calendar.MINUTE)
                    val dayOfWeekNow = shanghaiCal.get(java.util.Calendar.DAY_OF_WEEK)
                    val curfewStage = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine.resolveStage(
                        hourOfDay = hourOfDay,
                        minuteOfHour = minuteNow,
                        policy = curfewPolicy,
                        dayOfWeek = dayOfWeekNow,
                    )
                    val weekendNightExemptNow = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine.isWeekendNightExempt(
                        dayOfWeek = dayOfWeekNow,
                        hourOfDay = hourOfDay,
                        minuteOfHour = minuteNow,
                        policy = curfewPolicy,
                    )
                    val pauseVerdict = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine.evaluateTrialPauseRequest(
                        sanctuaryMode = YumaoPrefs.sanctuaryMode(app),
                        curfewStage = curfewStage,
                        mandatoryTakeoverPending = mandatoryTakeover && YumaoPrefs.mandatoryTakeoverPending(app),
                        pausesUsedToday = YumaoPrefs.todayTrialPauseCount(app, todayKey),
                        lastPauseWallMs = YumaoPrefs.lastTrialPauseWallMs(app),
                        nowMs = now,
                    )
                    payload["nightCurfew"] = mapOf(
                        "stage" to curfewStage.code,
                        "stageLabel" to curfewStage.label,
                        "isNightHardCurfew" to (curfewStage == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewStage.NIGHT_HARD_CURFEW),
                        "windDownTime" to curfewPolicy.formatMinuteOfDay(curfewPolicy.windDownStartMinuteOfDay),
                        "hardLockTime" to curfewPolicy.formatMinuteOfDay(curfewPolicy.hardLockStartMinuteOfDay),
                        "hardLockMinuteOfDay" to curfewPolicy.hardLockStartMinuteOfDay,
                        "wakeTime" to curfewPolicy.formatMinuteOfDay(curfewPolicy.wakeEndMinuteOfDay),
                        "exemptFriSatNights" to curfewPolicy.exemptFriSatNights,
                        "isWeekendNightExemptNow" to weekendNightExemptNow,
                    )
                    payload["trialPauseStatus"] = mapOf(
                        "allowed" to pauseVerdict.allowed,
                        "durationMin" to pauseVerdict.durationMin,
                        "requiredQuizCount" to pauseVerdict.requiredQuizCount,
                        "usedToday" to YumaoPrefs.todayTrialPauseCount(app, todayKey),
                        "maxPerDay" to io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine.MAX_TRIAL_PAUSES_PER_DAY,
                        "reason" to pauseVerdict.reason,
                    )
                    payload["tier2Budget"] = mapOf(
                        "usedToday" to YumaoPrefs.todayTier2PassCount(app, todayKey),
                        "maxPerDay" to io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine.MAX_TIER2_FREE_PASSES_PER_DAY,
                    )
                    val missionCodeNow = YumaoPrefs.activeMissionChannelCode(app)
                    val missionUntilNow = YumaoPrefs.activeMissionUntilWallMs(app)
                    val missionPresetNow = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MissionChannelPreset.fromCode(missionCodeNow)
                    val missionActiveNow = missionPresetNow != io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MissionChannelPreset.OPEN_STUDY &&
                        (missionUntilNow > now || YumaoPrefs.microBlockEndWallMs(app) > now)
                    val missionRemMin = if (missionActiveNow && missionUntilNow > now) {
                        ((missionUntilNow - now + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
                    } else 0
                    val verifReport = db.summarizeVerificationAbility(now)
                    val logicalDayNow = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayLifecycleEngine.logicalDayKey(now)
                    val antiUninstallOn = YumaoPrefs.antiUninstallEnabled(app)
                    val shizukuFreezeOn = YumaoPrefs.shizukuFreezeEnabled(app)
                    val shizukuOnlineNow = io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ShizukuProbeClient.checkStatus().first
                    val a11yAliveNow = AnchorA11yService.instance != null
                    val sanctuaryOffNow = YumaoPrefs.sanctuaryMode(app) == SanctuaryEnforcementMode.OFF
                    val antiBypassVerdict = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AntiBypassHealthEngine.evaluate(
                        io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AntiBypassCheckInput(
                            antiUninstallEnabled = antiUninstallOn,
                            shizukuFreezeEnabled = shizukuFreezeOn,
                            shizukuOnline = shizukuOnlineNow,
                            a11yAlive = a11yAliveNow,
                            sanctuaryOff = sanctuaryOffNow,
                            disabledSinceWallMs = YumaoPrefs.antiBypassDisabledSinceWallMs(app),
                            lastReminderWallMs = YumaoPrefs.lastAntiBypassReminderWallMs(app),
                            nowWallMs = now,
                            curfewStage = curfewStage,
                            activeFocusRunning = microEnd > now,
                            activeBreakRunning = YumaoPrefs.tempUnfreezeUntilWallMs(app) > now,
                        ),
                    )
                    val morningCfg = YumaoPrefs.morningRitualConfig(app).normalized()
                    val morningDone = YumaoPrefs.morningRitualDoneLogicalDay(app) == logicalDayNow
                    val morningDec = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MorningMetacognitionEngine.evaluateDue(
                        hourOfDay = hourOfDay,
                        minuteOfHour = minuteNow,
                        doneToday = morningDone,
                        lastPromptWallMs = 0L,
                        nowWallMs = now,
                        config = morningCfg,
                    )
                    val inboxAll = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.WechatNotifAggregatorEngine.decodeList(
                        YumaoPrefs.aggregatedNotifInboxJson(app),
                    )
                    val inboxSummary = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.WechatNotifAggregatorEngine.summarize(inboxAll)
                    val hourBucketNow = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MicroPingCheckinEngine.hourBucketKey(now)
                    payload["systemSafety"] = mapOf(
                        "deviceAdminActive" to io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoDeviceAdminReceiver.isAdminActive(app),
                        "antiUninstallEnabled" to antiUninstallOn,
                        "shizukuFreezeEnabled" to shizukuFreezeOn,
                        "shizukuOnline" to shizukuOnlineNow,
                        "antiBypassAllArmed" to antiBypassVerdict.allArmed,
                        "antiBypassMissing" to antiBypassVerdict.missingLabels.joinToString(" / "),
                        "antiBypassOffMin" to antiBypassVerdict.offMinutes,
                        "halfArmedShizukuOffline" to antiBypassVerdict.halfArmedShizukuOffline,
                        "strictVisionCameraEnabled" to YumaoPrefs.strictVisionCameraEnabled(app),
                        "cameraOrScreenActive" to AnchorA11yService.latestCameraOrScreenActive,
                        "emergencyRelaxUsedToday" to YumaoPrefs.todayEmergencyRelaxCount(app, todayKey),
                        "emergencyRelaxMax" to io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine.MAX_EMERGENCY_RELAX_PER_DAY,
                        "microPing10mEnabled" to YumaoPrefs.microPing10mEnabled(app),
                        "microPingHourlyCount" to YumaoPrefs.microPingHourlyEarnedCount(app, hourBucketNow),
                        "unreadHighIntelCount" to inboxSummary.unreadHighCount,
                        "morningRitualDoneToday" to morningDone,
                        "morningRitualDeadline" to morningCfg.formatDeadline(),
                        "morningRitualDeadlineMin" to morningCfg.deadlineMinuteOfDay,
                        "morningRitualDueNow" to morningDec.dueNow,
                        "morningRitualOverdue" to morningDec.overdue,
                        "morningRitualHeadline" to morningDec.headline,
                        "dailyAutostartRefreshedToday" to (YumaoPrefs.lastDailyAutostartRefreshDay(app) == logicalDayNow),
                        "dailyAutostartSummary" to YumaoPrefs.lastDailyAutostartRefreshSummary(app),
                        "systemToolsExempt" to YumaoPrefs.systemToolsAlwaysExempt(app),
                        "persistentProactiveEnabled" to YumaoPrefs.persistentProactiveEnabled(app),
                        "proactiveTodayCount" to YumaoPrefs.todayGlobalProactiveCount(app, todayKey),
                        "proactiveDailyCap" to if (YumaoPrefs.persistentProactiveEnabled(app)) io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GlobalDispatchGovernorEngine.PERSISTENT_DAILY_CAP else io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GlobalDispatchGovernorEngine.DEFAULT_DAILY_CAP,
                        "unansweredStreak" to YumaoPrefs.unansweredPopupStreak(app),
                        "missionChannelCode" to if (missionActiveNow) missionPresetNow.code else "open_study",
                        "missionChannelLabel" to if (missionActiveNow) missionPresetNow.label else "默认全学习白名单",
                        "missionRemainingMin" to missionRemMin,
                        "verificationStatsSummary" to verifReport.summaryLine,
                    )
                    val yestKey = YumaoDb.todayKey(now - 86_400_000L)
                    val todayOpenTop = runCatching { db.listTodaySlices(todayKey).firstOrNull { it.status != "done" }?.title.orEmpty() }.getOrDefault("")
                    val yestOpenTop = runCatching { db.listTodaySlices(yestKey).firstOrNull { it.status != "done" }?.title.orEmpty() }.getOrDefault("")
                    val urgentRealTop = runCatching { db.listOpenRealTasks(3).firstOrNull()?.title.orEmpty() }.getOrDefault("")
                    val campNow = runCatching { db.activeCampaign() }.getOrNull()
                    val dayCounts7 = runCatching { db.countVerifiedSlotsByDay(7) }.getOrDefault(emptyMap())
                    val todayVerifCnt = dayCounts7[todayKey] ?: 0
                    val rolling7dCnt = dayCounts7.values.sum()
                    var gapDaysNow = 0
                    if (todayVerifCnt == 0) {
                        gapDaysNow = 7
                        for (d in 1..6) {
                            val dk = YumaoDb.todayKey(now - d * 86_400_000L)
                            if ((dayCounts7[dk] ?: 0) > 0) {
                                gapDaysNow = d
                                break
                            }
                        }
                    }
                    val continuityBaton = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LongTermContinuityEngine.computeDailyBaton(
                        io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LongTermContinuityEngine.BatonInput(
                            activeCampaignTitle = campNow?.name.orEmpty().ifBlank { "主线战役" },
                            yesterdayUnfinishedTitle = yestOpenTop.ifBlank { campNow?.tomorrowFirstStep.orEmpty() },
                            todayOpenTopTitle = todayOpenTop,
                            urgentRealTaskTitle = urgentRealTop,
                            pinnedBreakpoint12 = YumaoPrefs.pinnedFocusAnchor12(app),
                            verifiedSlotsToday = todayVerifCnt,
                            rolling7dVerifiedSlots = rolling7dCnt,
                            daysSinceLastVerified = gapDaysNow,
                        ),
                    )
                    val adaptiveCadence = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AdaptiveNudgeCadenceEngine.evaluate(
                        io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AdaptiveNudgeCadenceEngine.CadenceInput(
                            unansweredStreak = YumaoPrefs.unansweredPopupStreak(app),
                            daysSinceLastVerified = gapDaysNow,
                            energyScore = dayJournal?.energyScore ?: 3,
                            breakBankMin = YumaoPrefs.breakBankBalanceMin(app),
                            hourOfDay = hourOfDay,
                            liveOnline = liveOn,
                            activeFocusRunning = microEnd > now,
                            curfewHardActive = curfewStage == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewStage.NIGHT_HARD_CURFEW,
                        ),
                    )
                    payload["continuityBaton"] = continuityBaton.toMap()
                    payload["adaptiveCadence"] = adaptiveCadence.toMap()
                    payload["skillMastery"] = skillList.map { sk ->
                        mapOf(
                            "code" to sk.skill.code,
                            "shortLabel" to sk.skill.shortLabel,
                            "coreRule" to sk.skill.coreRule,
                            "total" to sk.totalAttempts,
                            "independent" to sk.independentPasses,
                            "levelLabel" to sk.levelLabel,
                        )
                    }
                    payload["dailyKpi"] = YumaoApiAgent.collectLiveKpiSnapshot(app).toMap()
                    payload["thinkingGym"] = mapOf(
                        "tierCode" to activeDrill.tier.code,
                        "tierLabel" to activeDrill.tier.label,
                        "minSec" to activeDrill.tier.minSec,
                        "maxSec" to activeDrill.tier.maxSec,
                        "elapsedSec" to ((now - currentDrillShownMs) / 1000L).toInt().coerceAtLeast(0),
                        "scaffoldMode" to drillScaffoldMode,
                        "awaitingFreshVariant" to awaitingFreshVariant,
                        "activeSkillCode" to activeSkill.code,
                        "activeSkillLabel" to activeSkill.shortLabel,
                        "activeSkillRule" to activeSkill.coreRule,
                        "activeMoveCode" to activeMove.code,
                        "activeMoveLabel" to activeMove.shortLabel,
                        "activeMovePrompt" to activeMove.focusPrompt,
                        "drill" to mapOf(
                            "id" to activeDrill.id,
                            "dimension" to activeDrill.dimension,
                            "domain" to activeDrill.domain,
                            "shortMaterial" to activeDrill.shortMaterial,
                            "step1FactPrompt" to activeDrill.step1FactPrompt,
                            "step2Choices" to activeShuffled.shuffledChoices,
                            "step2CorrectIndex" to activeShuffled.correctShuffledIndex,
                            "step3WhatIfPrompt" to activeDrill.step3WhatIfPrompt,
                            "scaffoldStepAHint" to activeDrill.scaffoldStepAHint,
                            "scaffoldStepBChoices" to activeDrill.scaffoldStepBChoices,
                            "defaultIfThenRule" to activeDrill.defaultIfThenRule,
                            "standardBreakdown" to activeDrill.standardBreakdown,
                        ),
                        "counterfactual" to lastCounterfactualMap,
                        "lastVerdict" to lastThinkingVerdictMap,
                        "backpressure" to mapOf(
                            "stageLevel" to bpVerdict.stage.level,
                            "collapseTypingToBinaryVoice" to bpVerdict.collapseTypingToBinaryVoice,
                            "showGeminiLiveRescueBtn" to bpVerdict.showGeminiLiveRescueBtn,
                            "statusBanner" to bpVerdict.statusBanner,
                            "bankMin" to YumaoPrefs.breakBankBalanceMin(app),
                        ),
                    )
                    val json = AnchorJson.encode(payload)
                    val h = json.hashCode()
                    if (h == lastPushedHash) return@runCatching
                    lastPushedHash = h
                    mainHandler.post {
                        if (webReady && !isDestroyed) {
                            webView.evaluateJavascript("window.renderSanctuaryState($json)", null)
                        }
                    }
                }
            }
        }
    }

    private fun buildSafeDockEntries(app: Context): List<Map<String, String>> {
        val pm = app.packageManager
        val out = mutableListOf<Map<String, String>>()
        val seen = HashSet<String>()
        if (pm.getLaunchIntentForPackage("com.google.android.apps.bard") != null) {
            out.add(mapOf("pkg" to "com.google.android.apps.bard", "label" to "Gemini", "tag" to "外脑"))
            seen.add("com.google.android.apps.bard")
        }
        out.add(mapOf("pkg" to app.packageName, "label" to "主驾驶舱", "tag" to "规划"))
        seen.add(app.packageName)

        val candidates = (YumaoPrefs.studyToolPackages(app) + YumaoPrefs.extraSafePackages(app))
            .filter { it.isNotBlank() && it !in seen && it !in ProtectedAppPolicy.GEMINI_PACKAGES }
            .distinct()
        for (pkg in candidates) {
            if (out.size >= 7) break
            // Strictly render ONLY genuinely installed, launchable apps (fixes ghost solar/leo/zhenti buttons!)
            if (pm.getLaunchIntentForPackage(pkg) == null) continue
            val label = runCatching {
                val ai = pm.getApplicationInfo(pkg, 0)
                pm.getApplicationLabel(ai).toString().trim()
            }.getOrNull().orEmpty()
            if (label.isBlank()) continue
            seen.add(pkg)
            out.add(
                mapOf(
                    "pkg" to pkg,
                    "label" to label.take(12),
                    "tag" to "白名单",
                ),
            )
        }
        out.add(mapOf("pkg" to "__manage_whitelist__", "label" to "管理白名单", "tag" to "自选"))
        return out.take(8)
    }

    inner class SanctuaryBridge {
        @JavascriptInterface
        fun hapticTick() {
            mainHandler.post {
                runCatching {
                    window?.decorView?.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                }
            }
        }

        @JavascriptInterface
        fun negotiateIcebreaker(utterance: String) {
            val app = applicationContext ?: this@FocusSanctuaryActivity
            YumaoApiAgent.negotiateSanctuaryIcebreakerAsync(
                context = app,
                userUtterance = utterance,
            ) { res ->
                if (res.action != "reject" && res.anchor12.isNotBlank()) {
                    YumaoPrefs.setPinnedFocusAnchor12(app, res.anchor12.take(12))
                }
                val json = AnchorJson.encode(
                    linkedMapOf(
                        "action" to res.action,
                        "anchor12" to res.anchor12,
                        "minutes" to res.minutes,
                        "reason" to res.reason,
                        "fromApi" to res.fromApi,
                    ),
                )
                mainHandler.post {
                    if (webReady && !isDestroyed) {
                        webView.evaluateJavascript("window.onNegotiateResult($json)", null)
                    }
                }
            }
        }

        @JavascriptInterface
        fun notifyUserInteraction() {
            lastUserInteractionWallMs = System.currentTimeMillis()
            lastFiredStallTier = 0
            lastBackpressureDebtTicks = 0
            lastSpokenBpStage = 0
        }

        @JavascriptInterface
        fun submitWarmupCase(chosenIndex: Int, reasonText: String) {
            notifyUserInteraction()
            val app = applicationContext ?: this@FocusSanctuaryActivity
            bgExec.execute {
                runCatching {
                    val today = YumaoDb.todayKey()
                    val caseItem = CognitiveWarmupEngine.pickDailyWarmup(today, warmupOffset)
                    val verdict = CognitiveWarmupEngine.evaluateWarmupSubmission(caseItem, chosenIndex, reasonText)
                    if (verdict.accepted) {
                        YumaoPrefs.setLastWarmupDoneDay(app, today)
                        if (verdict.bonusBankMin > 0) {
                            YumaoPrefs.addBreakBankMinutes(app, verdict.bonusBankMin)
                        }
                        YumaoDb.get(app).logDispatchEvent(
                            channel = "cognitive_warmup",
                            target = caseItem.domainBadge,
                            outcome = DispatchOutcome.COMPLETED,
                            durationSec = 60,
                            bankDeltaMin = verdict.bonusBankMin,
                            verdictText = "前额叶热身通关：${reasonText.take(40)}",
                        )
                        warmupOffset += 1
                    } else {
                        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoVoiceSpeaker.triggerAlertFeedback(
                            app,
                            longArrayOf(0L, 120L, 60L, 120L),
                            toneLevel = 1,
                        )
                    }
                    val json = AnchorJson.encode(
                        linkedMapOf(
                            "accepted" to verdict.accepted,
                            "isChoiceCorrect" to verdict.isChoiceCorrect,
                            "bonusBankMin" to verdict.bonusBankMin,
                            "feedbackHeadline" to verdict.feedbackHeadline,
                            "breakdownText" to verdict.breakdownText,
                            "geminiFollowUpBrief" to verdict.geminiFollowUpBrief,
                        ),
                    )
                    mainHandler.post {
                        if (webReady && !isDestroyed) {
                            webView.evaluateJavascript("window.onWarmupResult($json)", null)
                        }
                        if (verdict.accepted) {
                            lastPushedHash = 0
                            pushStateAsync(shuffle = false)
                        }
                    }
                }
            }
        }

        @JavascriptInterface
        fun sendWarmupToGemini(briefText: String) {
            notifyUserInteraction()
            val app = applicationContext ?: this@FocusSanctuaryActivity
            mainHandler.post {
                YumaoPrefs.armTextBriefGraceWindow(app, 90)
                val (_, msg) = GeminiLiveProbe.copyContextAndLaunchGemini(app, extraScenario = briefText)
                Toast.makeText(this@FocusSanctuaryActivity, "已把热身推演题带给 Gemini：$msg", Toast.LENGTH_SHORT).show()
            }
        }

        @JavascriptInterface
        fun speakHeadsetPrompt(text: String) {
            notifyUserInteraction()
            val app = applicationContext ?: this@FocusSanctuaryActivity
            val clean = text.trim()
            if (clean.isEmpty()) return
            val spoken = io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoVoiceSpeaker.speakPrivateHeadsetCoach(
                app,
                clean,
                forceSpeakerIfStrict = true,
            )
            mainHandler.post {
                val msg = if (spoken) "已语音播报提示" else "未检测到语音引擎，可先查看文字提示"
                val tone = if (spoken) "info" else "warn"
                webView.evaluateJavascript("window.__sanctuaryBanner && window.__sanctuaryBanner(${org.json.JSONObject.quote(msg)}, '$tone');", null)
            }
        }

        @JavascriptInterface
        fun toggleHeadsetCoach(): Boolean {
            notifyUserInteraction()
            val app = applicationContext ?: this@FocusSanctuaryActivity
            val next = !YumaoPrefs.headsetPrivateCoachEnabled(app)
            YumaoPrefs.setHeadsetPrivateCoachEnabled(app, next)
            if (next) {
                io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoVoiceSpeaker.speakPrivateHeadsetCoach(
                    app,
                    "耳机主动领航已开启，之后卡壳或切题会主动语音提醒你。",
                    forceSpeakerIfStrict = true,
                )
            }
            mainHandler.post {
                Toast.makeText(
                    this@FocusSanctuaryActivity,
                    if (next) "🎧 耳机主动领航：已开启" else "耳机主动领航：已静音关闭",
                    Toast.LENGTH_SHORT,
                ).show()
            }
            lastPushedHash = 0
            pushStateAsync(shuffle = false)
            return next
        }

        @JavascriptInterface
        fun playHeadsetBriefing() {
            notifyUserInteraction()
            val app = applicationContext ?: this@FocusSanctuaryActivity
            bgExec.execute {
                runCatching {
                    val db = YumaoDb.get(app)
                    val today = YumaoDb.todayKey()
                    val usage = db.summarizeDays(3).firstOrNull { it.day == today }
                    val realTasks = db.listOpenRealTasks(4).map { "[${it.dueLabel}] ${it.title}" }
                    val wrongList = db.listQuizQuestionsPaged(mistakesOnly = true, offset = 0, limit = 2).first
                        .map { q -> HeadsetMistakeSnippet(q.topic, q.stem, q.answer, q.analysis) }
                    val fsrsDue = db.listDueFsrsAssets(System.currentTimeMillis(), 4)
                        .ifEmpty { db.listAllFsrsAssets(4) }
                    val dueRules = fsrsDue.mapNotNull { a ->
                        val rule = a.ifThenRule.trim().ifBlank { a.topic }
                        if (rule.isNotEmpty()) "${a.topic}：$rule" else null
                    }
                    val segs = CognitiveWarmupEngine.buildHeadsetAudioBriefingScript(
                        studyMin = usage?.studyMin ?: 0,
                        aiMin = usage?.aiMin ?: 0,
                        greyMin = usage?.effectiveGreyZoneMin ?: 0,
                        entMin = usage?.entertainmentMin ?: 0,
                        verifiedSlots = db.countTodayVerificationUnits(today).first,
                        targetSlots = YumaoPrefs.dailyTargetSlots(app),
                        openRealTasks = realTasks,
                        recentMistakes = wrongList,
                        tomorrowFirst10s = YumaoPrefs.lastTomorrowFirst10s(app),
                        dueIfThenRules = dueRules,
                    )
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoVoiceSpeaker.speakBriefingSegments(app, segs)
                    mainHandler.post {
                        Toast.makeText(this@FocusSanctuaryActivity, "🎧 已开启耳机私密复盘 + 错题抽考电台（再点「静音」可停）", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        @JavascriptInterface
        fun stopHeadsetBriefing() {
            io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoVoiceSpeaker.stop()
            mainHandler.post {
                Toast.makeText(this@FocusSanctuaryActivity, "已静音停止语音播报", Toast.LENGTH_SHORT).show()
            }
        }

        @JavascriptInterface
        fun sendGeminiSkill(skillCode: String) {
            notifyUserInteraction()
            val app = applicationContext ?: this@FocusSanctuaryActivity
            bgExec.execute {
                runCatching {
                    val db = YumaoDb.get(app)
                    val today = YumaoDb.todayKey()
                    val usage = db.summarizeDays(3).firstOrNull { it.day == today }
                    val openCount = db.listTodaySlices(today).count { it.status != "done" }
                    val urgent = db.listOpenRealTasks(1).firstOrNull()?.title.orEmpty()
                    val anchor = YumaoPrefs.pinnedFocusAnchor12(app)
                    val kind = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiSkillKind.fromCode(skillCode)
                    val packet = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiSkillFirmware.buildSkillPrompt(
                        kind = kind,
                        focusAnchor12 = anchor,
                        studyMinToday = usage?.studyMin ?: 0,
                        openSlicesCount = openCount,
                        urgentRealTaskTitle = urgent,
                    )
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TelemetryBlackbox.recordEvent(app, "gemini_skill_${kind.code}")
                    mainHandler.post {
                        YumaoPrefs.armTextBriefGraceWindow(app, 90)
                        val (_, msg) = GeminiLiveProbe.copyContextAndLaunchGemini(app, extraScenario = packet)
                        Toast.makeText(this@FocusSanctuaryActivity, "已注入「${kind.badge}」Skill 并跳转 Gemini：$msg", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        @JavascriptInterface
        fun shuffleCard() {
            notifyUserInteraction()
            forcedCardCode = ""
            userShuffleRequested = true
            lastPushedHash = 0
            pushStateAsync(shuffle = true)
        }

        @JavascriptInterface
        fun openThinkingGraphFlow(moveCode: String) {
            notifyUserInteraction()
            mainHandler.post {
                AnchorA11yService.armOwnTransitionGrace(2_200L)
                val host = this@FocusSanctuaryActivity
                val drill = currentDrill
                val anchor = drill?.shortMaterial.orEmpty().ifBlank { YumaoPrefs.activeSliceProofSpec(host) }
                val scope = ThinkingPractice.key("sanctuary", YumaoPrefs.activeFocusSliceId(host),
                    drill?.id.orEmpty(), anchor)
                startActivity(ThinkingGraphActivity.taskIntent(host, "sanctuary", anchor, scope,
                    moveCode.trim().ifBlank { "M1" }))
            }
        }

        @JavascriptInterface
        fun selectCardKind(kindCode: String) {
            forcedCardCode = kindCode.trim()
            userShuffleRequested = false
            if (forcedCardCode == SanctuaryCardKind.COGNITIVE_WARMUP.code) {
                currentDrillShownMs = System.currentTimeMillis()
                notifyUserInteraction()
            }
            lastPushedHash = 0
            pushStateAsync(shuffle = true)
        }

        @JavascriptInterface
        fun recordQuizAnswer(correct: Boolean) {
            val q = currentQuiz ?: return
            bgExec.execute {
                runCatching {
                    YumaoDb.get(applicationContext).recordQuizAttempt(q.id, correct)
                    if (correct) {
                        YumaoPrefs.addBreakBankMinutes(applicationContext, 1)
                    }
                }
            }
        }

        @JavascriptInterface
        fun quickAddBrick(brickId: String) {
            val app = applicationContext ?: this@FocusSanctuaryActivity
            io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TelemetryBlackbox.recordEvent(app, "sanctuary_action_lego_queue_edit")
            bgExec.execute {
                runCatching {
                    val all = LegoBlockSchedulerEngine.DEFAULT_BRICKS + YumaoPrefs.customActionBricks(app)
                    val brick = all.firstOrNull { it.id == brickId } ?: return@runCatching
                    val db = YumaoDb.get(app)
                    val today = YumaoDb.todayKey()
                    val nextQ = LegoBlockSchedulerEngine.appendBrickToQueue(db.listPlanSlices(today), brick, today)
                    db.replaceTodaySlices(nextQ, today)
                    YumaoPrefs.setPinnedFocusAnchor12(app, brick.title.take(12))
                    mainHandler.post {
                        Toast.makeText(this@FocusSanctuaryActivity, "已拼入积木：${brick.title}", Toast.LENGTH_SHORT).show()
                        lastPushedHash = 0
                        pushStateAsync(shuffle = false)
                    }
                }
            }
        }

        @JavascriptInterface
        fun quickDownscaleSlice(sliceId: String) {
            val app = applicationContext ?: this@FocusSanctuaryActivity
            bgExec.execute {
                runCatching {
                    val db = YumaoDb.get(app)
                    val today = YumaoDb.todayKey()
                    val res = RelayQueueAndNegotiator.negotiatePlan(
                        db.listPlanSlices(today),
                        NegotiationRequest(op = LegalNegotiationOp.DOWNSCALE_MICRO, targetSliceId = sliceId),
                    )
                    if (res.allowed) {
                        db.replaceTodaySlices(res.updatedSlices, today)
                        mainHandler.post {
                            Toast.makeText(this@FocusSanctuaryActivity, res.reason, Toast.LENGTH_SHORT).show()
                            lastPushedHash = 0
                            pushStateAsync(shuffle = false)
                        }
                    }
                }
            }
        }

        @JavascriptInterface
        fun quickStartSlice(sliceId: String) {
            val app = applicationContext ?: this@FocusSanctuaryActivity
            bgExec.execute {
                runCatching {
                    val db = YumaoDb.get(app)
                    val sl = db.listTodaySlices().firstOrNull { it.id == sliceId } ?: return@runCatching
                    YumaoPrefs.setPinnedFocusAnchor12(app, sl.title.take(12))
                    YumaoPrefs.setActiveFocusSliceId(app, sl.id)
                    YumaoPrefs.setMandatoryTakeoverPending(app, false)
                    YumaoPrefs.clearEscalationState(app, System.currentTimeMillis())
                    mandatoryTakeover = false
                    mainHandler.post {
                        MicroBlockService.startOrResume(this@FocusSanctuaryActivity, sl.durationMin.coerceIn(10, 25), sl.title)
                        Toast.makeText(this@FocusSanctuaryActivity, "已启动切片：${sl.title}", Toast.LENGTH_SHORT).show()
                        lastPushedHash = 0
                        pushStateAsync(shuffle = false)
                    }
                }
            }
        }

        @JavascriptInterface
        fun enqueueSliceNext(sliceId: String) {
            val app = applicationContext ?: this@FocusSanctuaryActivity
            bgExec.execute {
                runCatching {
                    val db = YumaoDb.get(app)
                    val today = YumaoDb.todayKey()
                    val all = db.listTodaySlices(today)
                    val chosen = all.firstOrNull { it.id == sliceId } ?: return@runCatching
                    val activeId = YumaoPrefs.activeFocusSliceId(app)
                    val active = all.firstOrNull { it.id == activeId || it.status == "running" }
                    val rest = all.filter { it.id != chosen.id && it.id != active?.id }
                    val reordered = buildList {
                        if (active != null) add(active)
                        add(chosen)
                        addAll(rest)
                    }
                    db.replaceTodaySlices(reordered, today)
                    mainHandler.post {
                        Toast.makeText(this@FocusSanctuaryActivity, "已排到下一块（未打断当前倒计时）：${chosen.title}", Toast.LENGTH_SHORT).show()
                        lastPushedHash = 0
                        pushStateAsync(shuffle = false)
                    }
                }
            }
        }

        @JavascriptInterface
        fun quickReleaseTakeover(minutes: Int) {
            val app = applicationContext ?: this@FocusSanctuaryActivity
            val cleanMin = minutes.coerceIn(5, 30)
            val now = System.currentTimeMillis()
            notifyUserInteraction()
            bgExec.execute {
                runCatching {
                    val db = YumaoDb.get(app)
                    val openSlices = db.listTodaySlices().filter { it.status != "done" }
                    val rawAnchor = YumaoPrefs.pinnedFocusAnchor12(app)
                    val validation = StrictEnforcementEngine.validateConcretePlanAnchor(
                        rawAnchor = rawAnchor,
                        openSliceTitles = openSlices.map { it.title },
                    )
                    val strictOrMandatory = mandatoryTakeover ||
                        YumaoPrefs.mandatoryTakeoverPending(app) ||
                        YumaoPrefs.sanctuaryMode(app) == SanctuaryEnforcementMode.STRICT_PORTAL
                    if (strictOrMandatory && !validation.valid) {
                        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoVoiceSpeaker.triggerAlertFeedback(
                            app,
                            longArrayOf(0L, 140L, 60L, 140L),
                            toneLevel = 1,
                        )
                        forcedCardCode = if (openSlices.isEmpty()) SanctuaryCardKind.LEGO_QUEUE_EDIT.code else SanctuaryCardKind.COGNITIVE_WARMUP.code
                        mainHandler.post {
                            Toast.makeText(this@FocusSanctuaryActivity, validation.reason, Toast.LENGTH_LONG).show()
                            lastPushedHash = 0
                            pushStateAsync(shuffle = true)
                        }
                        return@runCatching
                    }
                    val anchor = validation.normalizedAnchor.ifBlank { openSlices.firstOrNull()?.title.orEmpty() }.ifBlank { "10m 专心起手" }
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TelemetryBlackbox.recordEvent(app, "sanctuary_action_quick_release")
                    YumaoPrefs.setMandatoryTakeoverPending(app, false)
                    YumaoPrefs.setUnansweredPopupStreak(app, 0)
                    YumaoPrefs.clearEscalationState(app, now)
                    RefreezeAlarmReceiver.cancelEscalationTick(app)
                    mandatoryTakeover = false
                    blockedPkg = ""
                    db.logDispatchEvent(
                        channel = "sanctuary_wheel",
                        target = "quick_release (${cleanMin}m)",
                        outcome = DispatchOutcome.COMPLETED,
                        durationSec = 10,
                        bankDeltaMin = 0,
                        verdictText = "锚定「$anchor」并解除强接管启动 ${cleanMin}m",
                        nowWallMs = now,
                    )
                    mainHandler.post {
                        MicroBlockService.startOrResume(this@FocusSanctuaryActivity, cleanMin, anchor)
                        Toast.makeText(this@FocusSanctuaryActivity, "已解除接管并开跑 ${cleanMin}m：$anchor", Toast.LENGTH_SHORT).show()
                        lastPushedHash = 0
                        pushStateAsync(shuffle = false)
                    }
                }
            }
        }

        @JavascriptInterface
        fun recordSpacedRecallAnswer(itemId: String, correct: Boolean) {
            val app = applicationContext ?: this@FocusSanctuaryActivity
            val now = System.currentTimeMillis()
            bgExec.execute {
                runCatching {
                    val cur = YumaoPrefs.spacedRecallQueue(app)
                    val (nextList, updated) = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SpacedRecallQueueEngine.recordAttempt(
                        items = cur,
                        itemId = itemId,
                        correct = correct,
                        nowMs = now,
                    )
                    YumaoPrefs.saveSpacedRecallQueue(app, nextList)
                    val db = YumaoDb.get(app)
                    val today = YumaoDb.todayKey(now)
                    when {
                        correct -> {
                            YumaoPrefs.addBreakBankMinutes(app, 2)
                            db.logDispatchEvent(
                                channel = "spaced_recall_mastered",
                                target = updated?.topic ?: "回马枪复核",
                                outcome = DispatchOutcome.COMPLETED,
                                durationSec = 15,
                                bankDeltaMin = 2,
                                verdictText = "2h 回马枪复核通过（+2m）",
                                nowWallMs = now,
                            )
                        }
                        updated?.status == "fake_mastery" -> {
                            db.saveMemory("fake_mastery", "伪掌握预警：${updated.topic}", "题干：${updated.stem}")
                            val q = db.listTodaySlices(today)
                            val remedial = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ActionBrickTemplate(
                                id = "remed_${now.toString(36)}",
                                categoryCode = "study",
                                categoryLabel = "伪掌握重修",
                                title = "重修：${updated.topic.take(12)}",
                                slotsCount = 1,
                                profileCode = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.WorkProfile.GENERAL_STUDY.code,
                                proofHint = "手写重做该题并拍草稿",
                            )
                            db.replaceTodaySlices(LegoBlockSchedulerEngine.appendBrickToQueue(q, remedial, today), today)
                        }
                    }
                    mainHandler.post {
                        val msg = when {
                            correct -> "2h 回马枪复核过关！知识巩固 +2m"
                            updated?.status == "fake_mastery" -> "连续 2 次复核未过，已标「伪掌握」并排入今日重修切片"
                            else -> "暂未答出，已安排 30 分钟后再次回马枪抽考"
                        }
                        Toast.makeText(this@FocusSanctuaryActivity, msg, Toast.LENGTH_LONG).show()
                        lastPushedHash = 0
                        pushStateAsync(shuffle = false)
                    }
                }
            }
        }

        @JavascriptInterface
        fun saveHorizonQuickEdit(jsonStr: String) {
            val app = applicationContext ?: this@FocusSanctuaryActivity
            io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TelemetryBlackbox.recordEvent(app, "sanctuary_action_horizon_edit")
            bgExec.execute {
                runCatching {
                    val m = AnchorJson.parse(jsonStr) as? Map<*, *> ?: return@runCatching
                    val today = YumaoDb.todayKey()
                    val wk = HierarchicalHorizonEngine.isoWeekKey(HierarchicalHorizonEngine.parseDayOrToday(today))
                    val weekOne = (m["weekOneThing"] as? String).orEmpty().trim()
                    val dayNote = (m["todayPlanNote"] as? String).orEmpty().trim()
                    val bp = (m["breakpoint10s"] as? String).orEmpty().trim()

                    val prevWp = YumaoPrefs.weekPlanFor(app, wk) ?: WeekPlanRecord(weekKey = wk)
                    val nextDayMap = prevWp.dayNotes.toMutableMap()
                    if (dayNote.isNotEmpty()) nextDayMap[today] = dayNote
                    YumaoPrefs.saveWeekPlan(
                        app,
                        prevWp.copy(
                            focusOneThing = if (weekOne.isNotEmpty()) weekOne else prevWp.focusOneThing,
                            dayNotes = nextDayMap,
                        ),
                    )
                    if (bp.isNotEmpty()) {
                        val tracks = YumaoPrefs.longHorizonTracks(app)
                        val activeId = YumaoPrefs.activeHorizonTrackId(app)
                        YumaoPrefs.saveLongHorizonTracks(
                            app,
                            tracks.map { t -> if (t.id == activeId) t.copy(lastBreakpoint10s = bp) else t },
                        )
                        YumaoPrefs.setPinnedFocusAnchor12(app, bp.take(12))
                    }
                    mainHandler.post {
                        Toast.makeText(this@FocusSanctuaryActivity, "已保存本周/今日焦点与 10 秒断点", Toast.LENGTH_SHORT).show()
                        lastPushedHash = 0
                        pushStateAsync(shuffle = false)
                    }
                }
            }
        }

        @JavascriptInterface
        fun saveDayJournalQuick(energyScore: Int, summaryLine: String, tomorrowStep: String) {
            val app = applicationContext ?: this@FocusSanctuaryActivity
            io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TelemetryBlackbox.recordEvent(app, "sanctuary_action_day_journal_result")
            bgExec.execute {
                runCatching {
                    val today = YumaoDb.todayKey()
                    val prev = YumaoPrefs.dayJournalFor(app, today)
                    val cleanScore = energyScore.coerceIn(1, 5)
                    val cleanSummary = summaryLine.trim().ifBlank { prev?.summaryLine.orEmpty() }
                    val cleanTomorrow = tomorrowStep.trim()
                    YumaoPrefs.saveDayJournal(
                        app,
                        DayJournalNote(
                            dayKey = today,
                            focusLine = prev?.focusLine?.ifBlank { YumaoPrefs.pinnedFocusAnchor12(app) } ?: YumaoPrefs.pinnedFocusAnchor12(app),
                            energyScore = cleanScore,
                            summaryLine = cleanSummary,
                        ),
                    )
                    if (cleanTomorrow.isNotEmpty()) {
                        YumaoPrefs.setLastTomorrowFirst10s(app, cleanTomorrow)
                    }
                    mainHandler.post {
                        Toast.makeText(this@FocusSanctuaryActivity, "已保存今日精力 ($cleanScore/5) 与复盘", Toast.LENGTH_SHORT).show()
                        lastPushedHash = 0
                        pushStateAsync(shuffle = false)
                    }
                }
            }
        }

        @JavascriptInterface
        fun completeRealTaskQuick(taskId: String) {
            val app = applicationContext ?: this@FocusSanctuaryActivity
            bgExec.execute {
                runCatching {
                    YumaoDb.get(app).completeRealWorldTask(taskId)
                    mainHandler.post {
                        Toast.makeText(this@FocusSanctuaryActivity, "已销账一项 72h 硬死线", Toast.LENGTH_SHORT).show()
                        lastPushedHash = 0
                        pushStateAsync(shuffle = false)
                    }
                }
            }
        }

        @JavascriptInterface
        fun addRealTaskQuick(rawInput: String) {
            val clean = rawInput.trim()
            if (clean.length < 3) return
            val app = applicationContext ?: this@FocusSanctuaryActivity
            bgExec.execute {
                runCatching {
                    YumaoDb.get(app).addRealWorldTask(rawInput = clean)
                    mainHandler.post {
                        Toast.makeText(this@FocusSanctuaryActivity, "已挂入 72h 排雷雷达", Toast.LENGTH_SHORT).show()
                        lastPushedHash = 0
                        pushStateAsync(shuffle = false)
                    }
                }
            }
        }

        @JavascriptInterface
        fun applyHarvestQuick() {
            val app = applicationContext ?: this@FocusSanctuaryActivity
            io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TelemetryBlackbox.recordEvent(app, "sanctuary_action_gemini_harvest_exec")
            bgExec.execute {
                runCatching {
                    val compiled = DeepSeekCounselEngine.decodeCompiledHarvest(YumaoPrefs.lastCompiledHarvestJson(app))
                    if (compiled != null) {
                        val db = YumaoDb.get(app)
                        val today = YumaoDb.todayKey()
                        var q = db.listPlanSlices(today)
                        for (sl in compiled.slices) {
                            q = LegoBlockSchedulerEngine.appendBrickToQueue(
                                q,
                                io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ActionBrickTemplate(
                                    id = "ds_${System.currentTimeMillis().toString(36)}_${sl.title.hashCode()}",
                                    categoryCode = "study",
                                    categoryLabel = "DS编译",
                                    title = sl.title,
                                    slotsCount = 1,
                                    profileCode = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.WorkProfile.GENERAL_STUDY.code,
                                    proofHint = sl.proofSpec,
                                ),
                                today,
                            )
                        }
                        if (compiled.slices.isNotEmpty()) db.replaceTodaySlices(q, today)
                        YumaoPrefs.setLastCompiledHarvestJson(app, "")
                    } else {
                        val order = GeminiBridgeParser.decodeDispatchOrder(YumaoPrefs.lastHarvestedOrderJson(app))
                            ?: AnchorA11yService.pendingHarvestedOrder
                        if (order != null) {
                            WindowOverlayGuard.applyHarvestedOrder(app, order)
                            YumaoPrefs.clearLastHarvestedSnapshot(app)
                        }
                    }
                    mainHandler.post {
                        Toast.makeText(this@FocusSanctuaryActivity, "已采纳外脑/编译结果并生效", Toast.LENGTH_SHORT).show()
                        lastPushedHash = 0
                        pushStateAsync(shuffle = false)
                    }
                }
            }
        }

        @JavascriptInterface
        fun openVerifyScreen() {
            AnchorA11yService.armOwnTransitionGrace(2_200L)
            mainHandler.post {
                runCatching { startActivity(Intent(this@FocusSanctuaryActivity, VerificationSubmitActivity::class.java)) }
            }
        }

        @JavascriptInterface
        fun openQuizStudioFromSanctuary() {
            notifyUserInteraction()
            AnchorA11yService.armOwnTransitionGrace(2_200L)
            mainHandler.post {
                runCatching {
                    startActivity(
                        Intent(this@FocusSanctuaryActivity, QuizStudioActivity::class.java).apply {
                            putExtra(QuizStudioActivity.EXTRA_MISTAKES_ONLY, false)
                        },
                    )
                }
            }
        }

        @JavascriptInterface
        fun openQuizSprintVerify(targetCount: Int) {
            notifyUserInteraction()
            mainHandler.post {
                QuizGateActivity.launchVerifySprint(
                    this@FocusSanctuaryActivity,
                    targetCount = targetCount.coerceIn(3, 30),
                    anchorTitle = YumaoPrefs.pinnedFocusAnchor12(this@FocusSanctuaryActivity),
                )
            }
        }

        @JavascriptInterface
        fun openStepPlanBuilder() {
            notifyUserInteraction()
            mainHandler.post { PlanBuilderActivity.launch(this@FocusSanctuaryActivity) }
        }

        @JavascriptInterface
        fun deactivateDeviceAdminNow() {
            val app = applicationContext ?: this@FocusSanctuaryActivity
            val nowMs = System.currentTimeMillis()
            val dec = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AntiUninstallBrakeEngine.evaluateDisarmAttempt(
                antiUninstallEnabled = YumaoPrefs.antiUninstallEnabled(app),
                maintenanceWindowActive = YumaoPrefs.isMaintenanceWindowActive(app, nowMs),
                brakeReadyAtMs = YumaoPrefs.antiUninstallBrakeReadyAtWallMs(app),
                nowMs = nowMs,
            )
            YumaoPrefs.setAntiUninstallBrakeReadyAtWallMs(app, dec.nextReadyAtMs)
            if (!dec.allowDisarmNow) {
                mainHandler.post {
                    android.app.AlertDialog.Builder(this@FocusSanctuaryActivity)
                        .setTitle("10 分钟防冲动冷静刹车")
                        .setMessage(dec.message)
                        .setPositiveButton("改领 10m 放风") { _, _ -> openQuickPlayPassSheet() }
                        .setNeutralButton("取消停用（回专注）") { _, _ ->
                            YumaoPrefs.setAntiUninstallBrakeReadyAtWallMs(app, 0L)
                            Toast.makeText(this@FocusSanctuaryActivity, "✓ 已取消停用，防卸载保持开启", Toast.LENGTH_SHORT).show()
                        }
                        .setNegativeButton("继续等待", null)
                        .show()
                }
                return
            }
            YumaoPrefs.setAntiUninstallEnabled(app, false)
            val ok = io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoDeviceAdminReceiver.deactivateNow(app)
            mainHandler.post {
                Toast.makeText(
                    this@FocusSanctuaryActivity,
                    if (ok) "已解除防卸载与设备管理器，现在可随时自由停用或卸载" else "防卸载开关已关闭（若系统未自动退订请在系统设备管理中点停用）",
                    Toast.LENGTH_LONG,
                ).show()
                lastPushedHash = 0
                pushStateAsync(shuffle = false)
            }
        }

        @JavascriptInterface
        fun emergencyUnfreezeAllNow() {
            val app = applicationContext ?: this@FocusSanctuaryActivity
            io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TelemetryBlackbox.recordTrace(app, "sanctuary", "emergency_unfreeze_all")
            EntertainmentFreezeController.healConstitutionalAndImeUnsuspendAsync(app)
            EntertainmentFreezeController.unfreezeAllForRecovery(app, "user_emergency_recover") { ok, msg ->
                mainHandler.post {
                    Toast.makeText(this@FocusSanctuaryActivity, if (ok) "已应急恢复全部冻结应用（含相机/扫码/输入法）" else msg, Toast.LENGTH_LONG).show()
                    lastPushedHash = 0
                    pushStateAsync(shuffle = false)
                }
            }
        }

        @JavascriptInterface
        fun toggleSystemToolsExempt() {
            val app = applicationContext ?: this@FocusSanctuaryActivity
            val next = !YumaoPrefs.systemToolsAlwaysExempt(app)
            YumaoPrefs.setSystemToolsAlwaysExempt(app, next)
            mainHandler.post {
                Toast.makeText(this@FocusSanctuaryActivity, if (next) "已开启：系统工具/相机/扫码全免检" else "已关闭系统工具全免检", Toast.LENGTH_SHORT).show()
                lastPushedHash = 0
                pushStateAsync(shuffle = false)
            }
        }

        @JavascriptInterface
        fun openMissionTunnelPreset(channelCode: String, durationMin: Int) {
            val app = applicationContext ?: this@FocusSanctuaryActivity
            val preset = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MissionChannelPreset.fromCode(channelCode)
            val now = System.currentTimeMillis()
            if (preset == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MissionChannelPreset.OPEN_STUDY) {
                YumaoPrefs.clearActiveMissionTunnel(app)
                mainHandler.post {
                    Toast.makeText(this@FocusSanctuaryActivity, "已切回：默认全学习白名单", Toast.LENGTH_SHORT).show()
                    lastPushedHash = 0
                    pushStateAsync(shuffle = false)
                }
                return
            }
            val safeMin = durationMin.coerceIn(10, 90)
            YumaoPrefs.setActiveMissionTunnel(app, preset.code, emptyList(), now + safeMin * 60_000L)
            mainHandler.post {
                Toast.makeText(this@FocusSanctuaryActivity, "已锁定「${preset.label}」${safeMin}m · 仅放行 ${preset.primaryAppName} 等", Toast.LENGTH_LONG).show()
                lastPushedHash = 0
                pushStateAsync(shuffle = false)
                if (preset.primaryPkg.isNotBlank()) {
                    val launchIntent = runCatching { app.packageManager.getLaunchIntentForPackage(preset.primaryPkg) }.getOrNull()
                    if (launchIntent != null) {
                        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        runCatching { startActivity(launchIntent) }
                    }
                }
            }
        }

        @JavascriptInterface
        fun reviveBackgroundMonitorsNow() {
            val app = applicationContext ?: this@FocusSanctuaryActivity
            io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ServiceRevivalCoordinator.reviveAllBackgroundMonitors(
                app,
                sourceTag = "manual_button",
                force = true,
            ) { msg ->
                mainHandler.post {
                    Toast.makeText(this@FocusSanctuaryActivity, msg, Toast.LENGTH_LONG).show()
                }
            }
        }

        @JavascriptInterface
        fun togglePersistentProactive() {
            val app = applicationContext ?: this@FocusSanctuaryActivity
            val next = !YumaoPrefs.persistentProactiveEnabled(app)
            YumaoPrefs.setPersistentProactiveEnabled(app, next)
            if (next) {
                YumaoPrefs.setUnansweredPopupStreak(app, 0)
                YumaoPrefs.setGlobalSchedulerMutedUntilWallMs(app, 0L)
            }
            mainHandler.post {
                Toast.makeText(
                    this@FocusSanctuaryActivity,
                    if (next) "已开启：非休息时段永不冷却（持续主动唤醒）" else "已切回普通防逆反冷却模式",
                    Toast.LENGTH_SHORT,
                ).show()
                lastPushedHash = 0
                pushStateAsync(shuffle = false)
            }
        }

        @JavascriptInterface
        fun resetProactiveStreakAndWakeNow() {
            val app = applicationContext ?: this@FocusSanctuaryActivity
            YumaoPrefs.setUnansweredPopupStreak(app, 0)
            YumaoPrefs.resetGlobalProactiveCooldown(app)
            YumaoPrefs.setPersistentProactiveEnabled(app, true)
            mainHandler.post {
                Toast.makeText(this@FocusSanctuaryActivity, "已清零未配合连击并解除静音冷却，主动调度立刻恢复", Toast.LENGTH_SHORT).show()
                lastPushedHash = 0
                pushStateAsync(shuffle = false)
            }
        }

        @JavascriptInterface
        fun toggleAntiUninstallGuard() {
            val app = applicationContext ?: this@FocusSanctuaryActivity
            val next = !YumaoPrefs.antiUninstallEnabled(app)
            if (!next) {
                val nowMs = System.currentTimeMillis()
                val dec = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AntiUninstallBrakeEngine.evaluateDisarmAttempt(
                    antiUninstallEnabled = true,
                    maintenanceWindowActive = YumaoPrefs.isMaintenanceWindowActive(app, nowMs),
                    brakeReadyAtMs = YumaoPrefs.antiUninstallBrakeReadyAtWallMs(app),
                    nowMs = nowMs,
                )
                YumaoPrefs.setAntiUninstallBrakeReadyAtWallMs(app, dec.nextReadyAtMs)
                if (!dec.allowDisarmNow) {
                    mainHandler.post {
                        android.app.AlertDialog.Builder(this@FocusSanctuaryActivity)
                            .setTitle("10 分钟防冲动冷静刹车")
                            .setMessage(dec.message)
                            .setPositiveButton("改领 10m 放风") { _, _ -> openQuickPlayPassSheet() }
                            .setNeutralButton("取消停用") { _, _ ->
                                YumaoPrefs.setAntiUninstallBrakeReadyAtWallMs(app, 0L)
                                Toast.makeText(this@FocusSanctuaryActivity, "✓ 已取消停用，防卸载保持开启", Toast.LENGTH_SHORT).show()
                            }
                            .setNegativeButton("继续等待", null)
                            .show()
                    }
                    return
                }
            }
            YumaoPrefs.setAntiUninstallEnabled(app, next)
            YumaoPrefs.setAntiUninstallBrakeReadyAtWallMs(app, 0L)
            if (!next) {
                YumaoPrefs.setAntiBypassDisabledSinceWallMs(app, System.currentTimeMillis())
                io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoDeviceAdminReceiver.deactivateNow(app)
            } else if (YumaoPrefs.shizukuFreezeEnabled(app)) {
                YumaoPrefs.setAntiBypassDisabledSinceWallMs(app, 0L)
            }
            mainHandler.post {
                Toast.makeText(this@FocusSanctuaryActivity, if (next) "已开启防卸载保护（停用需 10m 冷静刹车）" else "已关闭防卸载保护，可随时卸载", Toast.LENGTH_SHORT).show()
                lastPushedHash = 0
                pushStateAsync(shuffle = false)
            }
        }

        @JavascriptInterface
        fun openQuickPlayPassSheet() {
            notifyUserInteraction()
            val app = applicationContext ?: this@FocusSanctuaryActivity
            val bal = YumaoPrefs.breakBankBalanceMin(app)
            val options = listOf(
                "tv.danmaku.bili" to "B站",
                "com.baidu.tieba" to "百度贴吧",
                "com.xingin.xhs" to "小红书",
                "com.ss.android.ugc.aweme" to "抖音",
            )
            val installed = options.filter { (pkg, _) ->
                runCatching { packageManager.getLaunchIntentForPackage(pkg) != null }.getOrDefault(false)
            }.ifEmpty { options }
            mainHandler.post {
                if (bal < io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BreakBankPolicy.MIN_WITHDRAW_MIN) {
                    Toast.makeText(
                        this@FocusSanctuaryActivity,
                        "放风余额仅 ${bal}m（满 ${io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BreakBankPolicy.MIN_WITHDRAW_MIN}m 可领），先完成 1 块 10m 微步或去统筹台回复攒 +1m",
                        Toast.LENGTH_LONG,
                    ).show()
                    return@post
                }
                val grantMin = minOf(10, bal)
                var chosenIdx = 0
                android.app.AlertDialog.Builder(this@FocusSanctuaryActivity)
                    .setTitle("领 ${grantMin}m 正当放风短票（余额 ${bal}m）")
                    .setSingleChoiceItems(installed.map { "${it.second}（到点自动收回 · 单应用放行）" }.toTypedArray(), 0) { _, which ->
                        chosenIdx = which
                    }
                    .setPositiveButton("扣 ${grantMin}m 并打开") { _, _ ->
                        val (pkg, label) = installed[chosenIdx]
                        EntertainmentFreezeController.grantTimedPassForApp(
                            context = app,
                            targetPkg = pkg,
                            targetLabel = label,
                            minutes = grantMin,
                            passType = "legit_play",
                            purpose = "正当放风:${label}",
                        ) { ok, msg ->
                            mainHandler.post {
                                if (ok) {
                                    YumaoPrefs.addBreakBankMinutes(app, -grantMin)
                                    YumaoPrefs.resetConsecutiveLockHits(app)
                                    Toast.makeText(this@FocusSanctuaryActivity, "✓ 已发 $label ${grantMin}m 无罪放风票，到点自动锁回", Toast.LENGTH_LONG).show()
                                    val li = runCatching { packageManager.getLaunchIntentForPackage(pkg) }.getOrNull()
                                    if (li != null) {
                                        li.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                                        runCatching { startActivity(li) }
                                    }
                                } else {
                                    Toast.makeText(this@FocusSanctuaryActivity, msg, Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    }
                    .setNegativeButton("暂不放风", null)
                    .show()
            }
        }

        @JavascriptInterface
        fun armAllAntiBypassShieldsNow() {
            val app = applicationContext ?: this@FocusSanctuaryActivity
            YumaoPrefs.setAntiUninstallEnabled(app, true)
            YumaoPrefs.setShizukuFreezeEnabled(app, true)
            YumaoPrefs.setA11yGuardEnabled(app, true)
            YumaoPrefs.setAntiBypassDisabledSinceWallMs(app, 0L)
            if (YumaoPrefs.sanctuaryMode(app) == SanctuaryEnforcementMode.OFF) {
                YumaoPrefs.setSanctuaryMode(app, SanctuaryEnforcementMode.TRIAL_SOFT)
            }
            EntertainmentFreezeController.freezeBlacklist(app, "sanctuary_arm_all") { freezeOk, freezeMsg ->
                mainHandler.post {
                    val tail = if (freezeOk) "黑名单已冻结" else "（$freezeMsg）"
                    Toast.makeText(this@FocusSanctuaryActivity, "已开启防绕过双锁：防卸载 + Shizuku硬冻结 $tail", Toast.LENGTH_LONG).show()
                    lastPushedHash = 0
                    pushStateAsync(shuffle = false)
                }
            }
        }

        @JavascriptInterface
        fun toggleShizukuFreezeGuard() {
            val app = applicationContext ?: this@FocusSanctuaryActivity
            val next = !YumaoPrefs.shizukuFreezeEnabled(app)
            YumaoPrefs.setShizukuFreezeEnabled(app, next)
            if (next) {
                if (YumaoPrefs.antiUninstallEnabled(app)) {
                    YumaoPrefs.setAntiBypassDisabledSinceWallMs(app, 0L)
                }
                EntertainmentFreezeController.freezeBlacklist(app, "sanctuary_switch_on") { _, msg ->
                    mainHandler.post {
                        Toast.makeText(this@FocusSanctuaryActivity, msg, Toast.LENGTH_SHORT).show()
                        lastPushedHash = 0
                        pushStateAsync(shuffle = false)
                    }
                }
            } else {
                YumaoPrefs.setAntiBypassDisabledSinceWallMs(app, System.currentTimeMillis())
                EntertainmentFreezeController.unfreezeAllForRecovery(app, "sanctuary_switch_off") { _, msg ->
                    mainHandler.post {
                        Toast.makeText(this@FocusSanctuaryActivity, "已关闭娱乐硬冻结：$msg", Toast.LENGTH_SHORT).show()
                        lastPushedHash = 0
                        pushStateAsync(shuffle = false)
                    }
                }
            }
        }

        @JavascriptInterface
        fun setSleepCurfewPreset(hardLockMinOfDay: Int, exemptFriSat: Boolean) {
            val app = applicationContext ?: this@FocusSanctuaryActivity
            val cur = YumaoPrefs.nightCurfewPolicy(app).normalized()
            val hl = hardLockMinOfDay.coerceIn(22 * 60 + 30, 23 * 60 + 59)
            val wd = (hl - 60).coerceIn(21 * 60, hl - 15)
            val next = cur.copy(
                enabled = true,
                windDownStartMinuteOfDay = wd,
                hardLockStartMinuteOfDay = hl,
                exemptFriSatNights = exemptFriSat,
            ).normalized()
            YumaoPrefs.saveNightCurfewPolicy(app, next)
            RefreezeAlarmReceiver.scheduleNightCurfewAlarms(app)
            mainHandler.post {
                val wk = if (next.exemptFriSatNights) "周五/六晚豁免 · 周日晚起照常锁" else "每晚全部执行"
                Toast.makeText(
                    this@FocusSanctuaryActivity,
                    "已锁定硬睡线 ${next.formatMinuteOfDay(next.hardLockStartMinuteOfDay)}（$wk）",
                    Toast.LENGTH_LONG,
                ).show()
                lastPushedHash = 0
                pushStateAsync(shuffle = false)
            }
        }

        @JavascriptInterface
        fun openMorningMetacognitionRitual() {
            notifyUserInteraction()
            mainHandler.post { MorningRitualActivity.launch(this@FocusSanctuaryActivity) }
        }

        @JavascriptInterface
        fun setMorningRitualDeadline(minOfDay: Int) {
            val app = applicationContext ?: this@FocusSanctuaryActivity
            val cur = YumaoPrefs.morningRitualConfig(app)
            val next = cur.copy(enabled = true, deadlineMinuteOfDay = minOfDay).normalized()
            YumaoPrefs.saveMorningRitualConfig(app, next)
            RefreezeAlarmReceiver.scheduleMorningRitualAlarms(app)
            mainHandler.post {
                Toast.makeText(this@FocusSanctuaryActivity, "晨间元认知截点已设为每日 ${next.formatDeadline()} 前", Toast.LENGTH_SHORT).show()
                lastPushedHash = 0
                pushStateAsync(shuffle = false)
            }
        }

        @JavascriptInterface
        fun openOemAutostartSettings() {
            val candidates = listOf(
                android.content.ComponentName("com.iqoo.powersaving", "com.iqoo.powersaving.PowerSavingManagerActivity"),
                android.content.ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
                android.content.ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.PurviewTabActivity"),
                android.content.ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager"),
            )
            var launched = false
            for (cn in candidates) {
                if (runCatching {
                        startActivity(Intent().setComponent(cn).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }.isSuccess
                ) {
                    launched = true
                    break
                }
            }
            if (!launched) {
                RefreezeAlarmReceiver.openAppDetailsSettings(this@FocusSanctuaryActivity)
                mainHandler.post {
                    Toast.makeText(this@FocusSanctuaryActivity, "请在应用详情 -> 耗电/权限中开启「自启动 + 允许后台高耗电」", Toast.LENGTH_LONG).show()
                }
            }
        }

        @JavascriptInterface
        fun openPlanningIntelHub() {
            notifyUserInteraction()
            mainHandler.post { PlanningIntelHubActivity.launch(this@FocusSanctuaryActivity) }
        }

        @JavascriptInterface
        fun openScoutingPulseSheet() {
            notifyUserInteraction()
            val app = applicationContext ?: this@FocusSanctuaryActivity
            val nowMs = System.currentTimeMillis()
            val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Shanghai")).apply {
                timeInMillis = nowMs
            }
            val usedToday = YumaoPrefs.scoutingPulsesUsedToday(app)
            val nextAllowedMs = YumaoPrefs.scoutingNextAllowedWallMs(app)
            val focusRunning = YumaoPrefs.microBlockEndWallMs(app) > nowMs
            val candidateApps = listOf(
                "com.xingin.xhs" to "小红书（职人/内推）",
                "com.ss.android.ugc.aweme" to "抖音（行测/岗位速览）",
                "tv.danmaku.bili" to "B站（资料分析/精讲）",
            )
            val probeDec = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ScoutingPulseEngine.evaluatePulseRequest(
                pkg = candidateApps.first().first,
                hourOfDay = cal.get(java.util.Calendar.HOUR_OF_DAY),
                minuteOfHour = cal.get(java.util.Calendar.MINUTE),
                nowMs = nowMs,
                usedToday = usedToday,
                nextAllowedWallMs = nextAllowedMs,
                focusSliceRunning = focusRunning,
            )
            mainHandler.post {
                if (!probeDec.allowed) {
                    Toast.makeText(this@FocusSanctuaryActivity, probeDec.reason, Toast.LENGTH_LONG).show()
                    return@post
                }
                var chosenPkgIdx = 0
                val keywords = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ScoutingPulseEngine.PRESET_KEYWORDS
                var chosenKwIdx = 0
                android.app.AlertDialog.Builder(this@FocusSanctuaryActivity)
                    .setTitle(probeDec.badgeText)
                    .setSingleChoiceItems(candidateApps.map { it.second }.toTypedArray(), 0) { _, which ->
                        chosenPkgIdx = which
                    }
                    .setPositiveButton("复制词条并开 ${probeDec.pulseMinutes}m") { _, _ ->
                        val (pkg, rawLabel) = candidateApps[chosenPkgIdx]
                        val appLabel = rawLabel.substringBefore("（")
                        val kw = keywords[chosenKwIdx]
                        runCatching {
                            (app.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager)
                                ?.setPrimaryClip(android.content.ClipData.newPlainText("职人侦察词条", kw))
                        }
                        YumaoPrefs.setActiveScoutingKeyword(app, kw)
                        YumaoPrefs.incrementScoutingPulsesUsedToday(app, 1)
                        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TelemetryBlackbox.recordTrace(
                            app,
                            "scouting",
                            "pulse_start",
                            "$appLabel|$kw",
                        )
                        EntertainmentFreezeController.grantTimedPassForApp(
                            context = app,
                            targetPkg = pkg,
                            targetLabel = appLabel,
                            minutes = probeDec.pulseMinutes,
                            passType = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ScoutingPulseEngine.PASS_TYPE_SCOUTING,
                            purpose = "侦察脉冲:$kw",
                        ) { ok, msg ->
                            mainHandler.post {
                                if (ok) {
                                    YumaoPrefs.resetConsecutiveLockHits(app)
                                    Toast.makeText(
                                        this@FocusSanctuaryActivity,
                                        "已复制「$kw」，进 $appLabel 点搜索粘贴（${probeDec.pulseMinutes}m 后收回）",
                                        Toast.LENGTH_LONG,
                                    ).show()
                                    val launchIntent = runCatching {
                                        packageManager.getLaunchIntentForPackage(pkg)
                                    }.getOrNull()
                                    if (launchIntent != null) {
                                        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                                        runCatching { startActivity(launchIntent) }
                                    }
                                } else {
                                    Toast.makeText(this@FocusSanctuaryActivity, msg, Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    }
                    .setNeutralButton("换搜词") { _, _ ->
                        chosenKwIdx = (chosenKwIdx + 1) % keywords.size
                        android.app.AlertDialog.Builder(this@FocusSanctuaryActivity)
                            .setTitle("选择侦察搜索词（${probeDec.pulseMinutes}m 脉冲）")
                            .setItems(keywords.toTypedArray()) { _, kwWhich ->
                                val (pkg, rawLabel) = candidateApps[chosenPkgIdx]
                                val appLabel = rawLabel.substringBefore("（")
                                val kw = keywords[kwWhich]
                                runCatching {
                                    (app.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager)
                                        ?.setPrimaryClip(android.content.ClipData.newPlainText("职人侦察词条", kw))
                                }
                                YumaoPrefs.setActiveScoutingKeyword(app, kw)
                                YumaoPrefs.incrementScoutingPulsesUsedToday(app, 1)
                                EntertainmentFreezeController.grantTimedPassForApp(
                                    context = app,
                                    targetPkg = pkg,
                                    targetLabel = appLabel,
                                    minutes = probeDec.pulseMinutes,
                                    passType = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ScoutingPulseEngine.PASS_TYPE_SCOUTING,
                                    purpose = "侦察脉冲:$kw",
                                ) { ok, msg ->
                                    mainHandler.post {
                                        if (ok) {
                                            YumaoPrefs.resetConsecutiveLockHits(app)
                                            Toast.makeText(
                                                this@FocusSanctuaryActivity,
                                                "已复制「$kw」，进 $appLabel 直接粘贴搜索",
                                                Toast.LENGTH_LONG,
                                            ).show()
                                            packageManager.getLaunchIntentForPackage(pkg)?.let {
                                                it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                                                runCatching { startActivity(it) }
                                            }
                                        } else {
                                            Toast.makeText(this@FocusSanctuaryActivity, msg, Toast.LENGTH_LONG).show()
                                        }
                                    }
                                }
                            }
                            .setNegativeButton("取消", null)
                            .show()
                    }
                    .setNegativeButton("取消", null)
                    .show()
            }
        }

        @JavascriptInterface
        fun openAiCoachStudio(proactiveInterrogate: Boolean, initialPrompt: String) {
            notifyUserInteraction()
            AnchorA11yService.armOwnTransitionGrace(2_500L)
            mainHandler.post {
                startActivity(
                    Intent(this@FocusSanctuaryActivity, ApiCoachActivity::class.java).apply {
                        if (proactiveInterrogate) putExtra(ApiCoachActivity.EXTRA_PROACTIVE_INTERROGATE, true)
                        if (initialPrompt.isNotBlank()) putExtra(ApiCoachActivity.EXTRA_INITIAL_PROMPT, initialPrompt.trim().take(240))
                    },
                )
            }
        }

        @JavascriptInterface
        fun logDailyKpiFromSanctuary(kind: String, delta: Int) {
            notifyUserInteraction()
            val app = applicationContext ?: this@FocusSanctuaryActivity
            val safeDelta = delta.coerceIn(1, 180)
            val msg = when (kind.trim().lowercase()) {
                "resumes", "resume" -> {
                    val v = YumaoPrefs.addDailyResumesSent(app, safeDelta)
                    "✓ 今日投递简历 +$safeDelta（共 $v 份）"
                }
                "questions", "quiz" -> {
                    val v = YumaoPrefs.addDailyQuestionsSolved(app, safeDelta)
                    "✓ 今日刷题 +$safeDelta（共 $v 题）"
                }
                else -> {
                    val v = YumaoPrefs.addDailyManualStudyMin(app, safeDelta)
                    "✓ 今日学习 +${safeDelta}m（手工计 ${v}m）"
                }
            }
            YumaoPrefs.setLastProductiveProgressWallMs(app, System.currentTimeMillis())
            bgExec.execute {
                io.github.ccch1mneyyy.dsh_app.fish.anchor.service.LifeLedgerExporter.autoExportTodayAsync(app)
            }
            mainHandler.post {
                Toast.makeText(this@FocusSanctuaryActivity, msg, Toast.LENGTH_SHORT).show()
                lastPushedHash = 0
                pushStateAsync(shuffle = false)
            }
        }

        @JavascriptInterface
        fun toggleMicroPing10m() {
            val app = applicationContext ?: this@FocusSanctuaryActivity
            val next = !YumaoPrefs.microPing10mEnabled(app)
            YumaoPrefs.setMicroPing10mEnabled(app, next)
            RefreezeAlarmReceiver.scheduleNextMicroPing10m(app)
            mainHandler.post {
                Toast.makeText(
                    this@FocusSanctuaryActivity,
                    if (next) "已开启 10m 微步呼叫（回 1 句攒 +1m，专注与 Live 期自动静音）" else "已关闭每 10m 微步呼叫",
                    Toast.LENGTH_LONG,
                ).show()
                lastPushedHash = 0
                pushStateAsync(shuffle = false)
            }
        }

        @JavascriptInterface
        fun refreshDailyAutostartNow() {
            val app = applicationContext ?: this@FocusSanctuaryActivity
            bgExec.execute {
                val summary = RefreezeAlarmReceiver.performDailyAutostartRefresh(app, "manual_sanctuary", force = true)
                mainHandler.post {
                    Toast.makeText(this@FocusSanctuaryActivity, summary, Toast.LENGTH_LONG).show()
                    lastPushedHash = 0
                    pushStateAsync(shuffle = false)
                }
            }
        }

        @JavascriptInterface
        fun toggleStrictVisionCameraMode() {
            val app = applicationContext ?: this@FocusSanctuaryActivity
            val next = !YumaoPrefs.strictVisionCameraEnabled(app)
            YumaoPrefs.setStrictVisionCameraEnabled(app, next)
            if (!next) {
                AnchorA11yService.strictVisionCameraOfflineSec = 0
            }
            mainHandler.post {
                Toast.makeText(
                    this@FocusSanctuaryActivity,
                    if (next) "已开启严格视觉 Live：摄像头/屏幕共享断开 25s 将提醒" else "已切回普通 Live 伴航（允许纯语音）",
                    Toast.LENGTH_LONG,
                ).show()
                lastPushedHash = 0
                pushStateAsync(shuffle = false)
            }
        }

        @JavascriptInterface
        fun openShizukuAppNow() {
            val app = applicationContext ?: this@FocusSanctuaryActivity
            val launch = runCatching {
                app.packageManager.getLaunchIntentForPackage(
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy.SHIZUKU_PACKAGE,
                )
            }.getOrNull()
            mainHandler.post {
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    AnchorA11yService.armOwnTransitionGrace(3_500L)
                    runCatching { startActivity(launch) }
                    Toast.makeText(this@FocusSanctuaryActivity, "正在打开 Shizuku，启动服务后切回即可生效硬冻结", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(this@FocusSanctuaryActivity, "未检测到已安装的 Shizuku App", Toast.LENGTH_SHORT).show()
                }
            }
        }

        @JavascriptInterface
        fun pauseAllGuardFor30m() {
            val app = applicationContext ?: this@FocusSanctuaryActivity
            val now = System.currentTimeMillis()
            val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = now }
            val today = YumaoDb.todayKey(now)
            val curfewStage = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine.resolveStage(
                cal.get(java.util.Calendar.HOUR_OF_DAY),
                cal.get(java.util.Calendar.MINUTE),
                YumaoPrefs.nightCurfewPolicy(app),
                dayOfWeek = cal.get(java.util.Calendar.DAY_OF_WEEK),
            )
            val relaxVerdict = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine.evaluateEmergencyRelaxRequest(
                curfewStage = curfewStage,
                usedToday = YumaoPrefs.todayEmergencyRelaxCount(app, today),
                lastUsedWallMs = YumaoPrefs.lastEmergencyRelaxWallMs(app),
                nowMs = now,
            )
            if (!relaxVerdict.allowed) {
                mainHandler.post {
                    Toast.makeText(this@FocusSanctuaryActivity, relaxVerdict.reason, Toast.LENGTH_LONG).show()
                    lastPushedHash = 0
                    pushStateAsync(shuffle = false)
                }
                return
            }
            YumaoPrefs.recordEmergencyRelaxUsed(app, today, now)
            val until = now + 1 * 60_000L
            io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TelemetryBlackbox.recordTrace(
                app,
                "sanctuary",
                "emergency_1m_relax",
                if (YumaoPrefs.shizukuFreezeEnabled(app)) "freeze_on_kept" else "companion",
            )
            YumaoPrefs.setGlobalSchedulerMutedUntilWallMs(app, until)
            YumaoPrefs.setSanctuaryTrialPausedForMinutes(app, 1, now)
            mainHandler.post {
                Toast.makeText(this@FocusSanctuaryActivity, relaxVerdict.reason, Toast.LENGTH_LONG).show()
                finish()
            }
        }

        @JavascriptInterface
        fun fireGeminiAudit() {
            val app = applicationContext ?: this@FocusSanctuaryActivity
            mainHandler.post {
                YumaoPrefs.armTextBriefGraceWindow(app, 60)
                val (_, msg) = GeminiLiveProbe.dispatchToGeminiViaRouter(
                    app,
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ContextRouterKind.BEHAVIOR_AUDIT,
                    attachLatestScreenshot = false,
                )
                Toast.makeText(this@FocusSanctuaryActivity, msg, Toast.LENGTH_SHORT).show()
            }
        }

        @JavascriptInterface
        fun executeSpotlightAction(kindCode: String, minutes: Int, extraText: String) {
            val app = applicationContext ?: this@FocusSanctuaryActivity
            io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TelemetryBlackbox.recordEvent(app, "sanctuary_action_${kindCode.trim()}")
            io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TelemetryBlackbox.recordTrace(
                app,
                "sanctuary",
                "spotlight_${kindCode.trim()}",
                "min=$minutes ${extraText.trim().take(40)}".trim(),
            )
            if (kindCode == SanctuaryCardKind.VERIFY_RESULT_CHECK.code) {
                openVerifyScreen()
                return
            }
            if (kindCode == SanctuaryCardKind.FOUR_BUCKET_RESULT.code) {
                fireGeminiAudit()
                return
            }
            if (kindCode == SanctuaryCardKind.GEMINI_HARVEST_EXEC.code) {
                applyHarvestQuick()
                return
            }
            if (kindCode == SanctuaryCardKind.GEMINI_PLAN_COBUILD.code) {
                notifyUserInteraction()
                bgExec.execute {
                    runCatching {
                        val db = YumaoDb.get(app)
                        val today = YumaoDb.todayKey()
                        var q = db.listPlanSlices(today)
                        if (q.none { it.status != "done" }) {
                            val defaults = LegoBlockSchedulerEngine.DEFAULT_BRICKS.take(3)
                            for (bk in defaults) {
                                q = LegoBlockSchedulerEngine.appendBrickToQueue(q, bk, today)
                            }
                            db.replaceTodaySlices(q, today)
                        }
                        val firstOpen = q.firstOrNull { it.status != "done" }
                        val targetTitle = firstOpen?.title ?: YumaoPrefs.pinnedFocusAnchor12(app).ifBlank { "10m 最小起手" }
                        YumaoPrefs.setPinnedFocusAnchor12(app, targetTitle.take(12))
                        YumaoPrefs.setMandatoryTakeoverPending(app, false)
                        YumaoPrefs.clearEscalationState(app, System.currentTimeMillis())
                        mainHandler.post {
                            MicroBlockService.startOrResume(this@FocusSanctuaryActivity, 10, targetTitle)
                            Toast.makeText(this@FocusSanctuaryActivity, "已一键生成今日 3 块破冰计划并启动第 1 块：${targetTitle.take(12)}", Toast.LENGTH_SHORT).show()
                            lastPushedHash = 0
                            pushStateAsync(shuffle = false)
                        }
                    }
                }
                return
            }
            val cleanMin = minutes.coerceIn(5, 30)
            val anchor = YumaoPrefs.pinnedFocusAnchor12(app).ifBlank { "时之轮启动专注" }
            val now = System.currentTimeMillis()
            bgExec.execute {
                runCatching {
                    val db = YumaoDb.get(app)
                    if (kindCode == SanctuaryCardKind.ONE_THOUGHT_HARVEST.code && extraText.trim().length >= 4) {
                        db.saveMemory(
                            kind = "fragment",
                            title = "时之轮碎碎念 · 立刻转念",
                            content = extraText.trim(),
                        )
                        YumaoPrefs.addBreakBankMinutes(app, 1)
                        YumaoApiAgent.triageFragmentToDepartmentAsync(app, extraText.trim())
                    }
                    YumaoPrefs.setMandatoryTakeoverPending(app, false)
                    YumaoPrefs.setUnansweredPopupStreak(app, 0)
                    YumaoPrefs.clearEscalationState(app, now)
                    RefreezeAlarmReceiver.cancelEscalationTick(app)
                    mandatoryTakeover = false
                    blockedPkg = ""
                    db.logDispatchEvent(
                        channel = "sanctuary_wheel",
                        target = "$kindCode ($cleanMin m)",
                        outcome = DispatchOutcome.COMPLETED,
                        durationSec = 10,
                        bankDeltaMin = if (kindCode == SanctuaryCardKind.ONE_THOUGHT_HARVEST.code) 1 else 0,
                        verdictText = "时之轮正向启动 $cleanMin 分钟：$anchor",
                        nowWallMs = now,
                    )
                    mainHandler.post {
                        MicroBlockService.startOrResume(this@FocusSanctuaryActivity, cleanMin, anchor)
                        if (kindCode == SanctuaryCardKind.GEMINI_LIVE_BRIDGE.code) {
                            YumaoPrefs.armConnectingProtectWindow(this@FocusSanctuaryActivity, 25)
                            val (_, msg) = AnchorA11yService.triggerGuidedVisionShortcut(this@FocusSanctuaryActivity)
                            Toast.makeText(this@FocusSanctuaryActivity, msg, Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(this@FocusSanctuaryActivity, "时之轮已转起 ${cleanMin}m · 接管已解除", Toast.LENGTH_SHORT).show()
                        }
                        lastPushedHash = 0
                        pushStateAsync(shuffle = false)
                    }
                }
            }
        }

        @JavascriptInterface
        fun openUsageAccess() {
            mainHandler.post {
                UsageStatsCollector.openUsageAccessSettings(this@FocusSanctuaryActivity)
            }
        }

        @JavascriptInterface
        fun syncPcHubNow() {
            mainHandler.post {
                Toast.makeText(this@FocusSanctuaryActivity, "正在同步电脑指令与题库…", Toast.LENGTH_SHORT).show()
                TailscaleBridgeClient.syncToObsidianPcAsync(this@FocusSanctuaryActivity) { _, msg ->
                    mainHandler.post {
                        Toast.makeText(this@FocusSanctuaryActivity, msg, Toast.LENGTH_LONG).show()
                        lastPushedHash = 0
                        pushStateAsync(shuffle = false)
                    }
                }
            }
        }

        @JavascriptInterface
        fun clearTaintedChallenge() {
            val app = applicationContext ?: this@FocusSanctuaryActivity
            bgExec.execute {
                val ch = YumaoPrefs.activeChallengeState(app)
                if (ch != null) {
                    YumaoDb.get(app).logDispatchEvent(
                        channel = "sanctuary_wheel",
                        target = "污染断点清理 (${ch.taintOffenderPkg})",
                        outcome = DispatchOutcome.PENALIZED,
                        durationSec = 0,
                        bankDeltaMin = 0,
                        verdictText = "手动清理污染挑战码 ${ch.code} 并重开干净 10m",
                    )
                }
                YumaoPrefs.setActiveChallengeState(app, null)
                YumaoPrefs.clearEscalationState(app, System.currentTimeMillis())
                mainHandler.post {
                    val anchor = YumaoPrefs.pinnedFocusAnchor12(app).ifBlank { "10m 最小起手" }
                    MicroBlockService.startOrResume(this@FocusSanctuaryActivity, 10, anchor)
                    Toast.makeText(this@FocusSanctuaryActivity, "已清理污染挑战码并重启干净 10m", Toast.LENGTH_LONG).show()
                    lastPushedHash = 0
                    pushStateAsync(shuffle = false)
                }
            }
        }

        @JavascriptInterface
        fun launchSafeApp(pkg: String) {
            mainHandler.post {
                val target = pkg.trim()
                if (mandatoryTakeover && YumaoPrefs.mandatoryTakeoverPending(this@FocusSanctuaryActivity) &&
                    target !in ProtectedAppPolicy.GEMINI_PACKAGES && target != packageName
                ) {
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoVoiceSpeaker.triggerAlertFeedback(
                        this@FocusSanctuaryActivity,
                        longArrayOf(0L, 120L, 60L, 120L),
                        toneLevel = 1,
                    )
                    Toast.makeText(this@FocusSanctuaryActivity, "强接管未解除：请先选积木/热身并点圆心开跑，暂不可外跳 App", Toast.LENGTH_LONG).show()
                    return@post
                }
                if (target == "__manage_whitelist__") {
                    if (mandatoryTakeover && YumaoPrefs.mandatoryTakeoverPending(this@FocusSanctuaryActivity)) {
                        Toast.makeText(this@FocusSanctuaryActivity, "请先点圆盘中心开跑 10m 解除接管", Toast.LENGTH_SHORT).show()
                        return@post
                    }
                    startActivity(
                        Intent(this@FocusSanctuaryActivity, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                            putExtra(MainActivity.EXTRA_OPEN_SHEET, "whitelist")
                        },
                    )
                    finish()
                    return@post
                }
                if (target.isEmpty() || target == packageName) {
                    returnToCockpit()
                    return@post
                }
                AnchorA11yService.armOwnTransitionGrace(1_800L)
                if (target in ProtectedAppPolicy.GEMINI_PACKAGES) {
                    YumaoPrefs.armConnectingProtectWindow(this@FocusSanctuaryActivity, 25)
                }
                val launch = packageManager.getLaunchIntentForPackage(target)
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { startActivity(launch) }
                        .onFailure { Toast.makeText(this@FocusSanctuaryActivity, "无法打开 $target", Toast.LENGTH_SHORT).show() }
                } else {
                    Toast.makeText(this@FocusSanctuaryActivity, "未安装或无启动入口：$target", Toast.LENGTH_SHORT).show()
                }
            }
        }

        @JavascriptInterface
        fun openGeminiLive() {
            mainHandler.post {
                val now = System.currentTimeMillis()
                YumaoPrefs.armConnectingProtectWindow(this@FocusSanctuaryActivity, 25)
                YumaoPrefs.setGeminiRescueGraceUntilMs(this@FocusSanctuaryActivity, now + 6 * 60_000L)
                YumaoPrefs.setAiUnverifiedStreakSec(this@FocusSanctuaryActivity, 0)
                YumaoPrefs.resetContinuousGeminiTextStreakSec(this@FocusSanctuaryActivity)
                val (_, msg) = AnchorA11yService.triggerGuidedVisionShortcut(this@FocusSanctuaryActivity)
                Toast.makeText(this@FocusSanctuaryActivity, msg, Toast.LENGTH_SHORT).show()
            }
        }

        @JavascriptInterface
        fun nextPauseQuizQuestion() {
            notifyUserInteraction()
            val app = applicationContext ?: this@FocusSanctuaryActivity
            bgExec.execute {
                val exclude = currentQuiz?.id?.let { setOf(it) } ?: emptySet()
                currentQuiz = runCatching { YumaoDb.get(app).pickNextQuizQuestion(exclude) }.getOrNull()
                mainHandler.post {
                    lastPushedHash = 0
                    pushStateAsync(shuffle = false)
                }
            }
        }

        @JavascriptInterface
        fun pauseTrialFor15m() {
            confirmTrialPauseAfterQuiz()
        }

        @JavascriptInterface
        fun requestTrialPauseConfirmed() {
            confirmTrialPauseAfterQuiz()
        }

        @JavascriptInterface
        fun confirmTrialPauseAfterQuiz() {
            mainHandler.post {
                val now = System.currentTimeMillis()
                val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = now }
                val curfewStage = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine.resolveStage(
                    cal.get(java.util.Calendar.HOUR_OF_DAY),
                    cal.get(java.util.Calendar.MINUTE),
                    YumaoPrefs.nightCurfewPolicy(this@FocusSanctuaryActivity),
                    dayOfWeek = cal.get(java.util.Calendar.DAY_OF_WEEK),
                )
                val today = YumaoDb.todayKey(now)
                val verdict = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine.evaluateTrialPauseRequest(
                    sanctuaryMode = YumaoPrefs.sanctuaryMode(this@FocusSanctuaryActivity),
                    curfewStage = curfewStage,
                    mandatoryTakeoverPending = mandatoryTakeover && YumaoPrefs.mandatoryTakeoverPending(this@FocusSanctuaryActivity),
                    pausesUsedToday = YumaoPrefs.todayTrialPauseCount(this@FocusSanctuaryActivity, today),
                    lastPauseWallMs = YumaoPrefs.lastTrialPauseWallMs(this@FocusSanctuaryActivity),
                    nowMs = now,
                )
                if (!verdict.allowed) {
                    Toast.makeText(this@FocusSanctuaryActivity, verdict.reason, Toast.LENGTH_LONG).show()
                    lastPushedHash = 0
                    pushStateAsync(shuffle = false)
                    return@post
                }
                YumaoPrefs.incrementTodayTrialPauseCount(this@FocusSanctuaryActivity, today, now)
                YumaoPrefs.setSanctuaryTrialPausedForMinutes(this@FocusSanctuaryActivity, 1, now)
                Toast.makeText(
                    this@FocusSanctuaryActivity,
                    "已暂停生活工具拦截 1 分钟（今日余 ${verdict.remainingAfter} 次 · 核心娱乐依旧受锁）",
                    Toast.LENGTH_LONG,
                ).show()
                AnchorA11yService.armOwnTransitionGrace(1_800L)
                finish()
            }
        }

        @JavascriptInterface
        fun setEnergyBand(bandCode: String) {
            notifyUserInteraction()
            val app = applicationContext ?: this@FocusSanctuaryActivity
            val band = EnergyBand.fromCode(bandCode)
            YumaoPrefs.setEnergyBandCode(app, band.code)
            mainHandler.post {
                Toast.makeText(this@FocusSanctuaryActivity, "精力档位已切至「${band.label}」", Toast.LENGTH_SHORT).show()
                lastPushedHash = 0
                pushStateAsync(shuffle = false)
            }
        }

        @JavascriptInterface
        fun activateL0Recovery() {
            notifyUserInteraction()
            val app = applicationContext ?: this@FocusSanctuaryActivity
            val now = System.currentTimeMillis()
            bgExec.execute {
                val today = YumaoDb.todayKey(now)
                val doneSlots = YumaoDb.get(app).countTodayVerificationUnits(today).first
                val band = EnergyBand.fromCode(YumaoPrefs.energyBandCode(app))
                if (!EnergyAndBreakpointEngine.canActivateL0Recovery(doneSlots, band == EnergyBand.LOW_1_3)) {
                    mainHandler.post {
                        Toast.makeText(this@FocusSanctuaryActivity, "完成 2 槽硬验收或切「低电 1-3」后可开 1 分钟放松恢复期", Toast.LENGTH_LONG).show()
                    }
                    return@execute
                }
                YumaoPrefs.setL0RecoveryUntilWallMs(app, now + 60_000L)
                YumaoDb.get(app).logDispatchEvent(
                    channel = "l0_recovery_window",
                    target = band.code,
                    outcome = DispatchOutcome.COMPLETED,
                    durationSec = 60,
                    bankDeltaMin = 0,
                    verdictText = "开启 1 分钟 L0 无罪放松期",
                    nowWallMs = now,
                )
                mainHandler.post {
                    Toast.makeText(this@FocusSanctuaryActivity, "已开启 1 分钟无罪恢复期，到点自动恢复调度", Toast.LENGTH_SHORT).show()
                    lastPushedHash = 0
                    pushStateAsync(shuffle = false)
                }
            }
        }

        @JavascriptInterface
        fun savePinnedBreakpoint(exactLocation: String, next10sAction: String) {
            notifyUserInteraction()
            val app = applicationContext ?: this@FocusSanctuaryActivity
            val loc = exactLocation.trim()
            val act = next10sAction.trim()
            if (loc.length < 2 && act.length < 2) {
                mainHandler.post {
                    Toast.makeText(this@FocusSanctuaryActivity, "请至少写清页码题号或下一拍 10s 动作", Toast.LENGTH_SHORT).show()
                }
                return
            }
            val now = System.currentTimeMillis()
            val snap = TaskBreakpointSnapshot(
                taskTitle = YumaoPrefs.pinnedFocusAnchor12(app).ifBlank { "当前任务" },
                exactLocation = loc,
                next10sAction = act,
                savedAtWallMs = now,
            )
            YumaoPrefs.setLastBreakpointJson(app, EnergyAndBreakpointEngine.encodeBreakpoint(snap))
            YumaoPrefs.setPinnedFocusAnchor12(app, snap.toDisplayLine().take(12))
            YumaoPrefs.setLastProductiveProgressWallMs(app, now)
            val slicePaused = YumaoPrefs.microBlockEndWallMs(app) > now
            if (slicePaused) {
                MicroBlockService.stop(app)
                YumaoPrefs.clearMicroBlockState(app)
                RefreezeAlarmReceiver.cancelMicroBlockAlarm(app)
            }
            YumaoPrefs.setL0RecoveryUntilWallMs(app, now + 3 * 60_000L)
            io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TelemetryBlackbox.recordTrace(
                app,
                "sanctuary",
                if (slicePaused) "breakpoint_pause_3m" else "breakpoint_saved",
                loc,
            )
            val toastLine = if (slicePaused) {
                "✓ 断点已保存并暂停当前计时（3m 喘息窗）"
            } else {
                "断点已钉牢：${snap.toDisplayLine()}"
            }
            mainHandler.post {
                Toast.makeText(this@FocusSanctuaryActivity, toastLine, Toast.LENGTH_SHORT).show()
                lastPushedHash = 0
                pushStateAsync(shuffle = false)
            }
        }

        @JavascriptInterface
        fun applyFlexDownscale() {
            notifyUserInteraction()
            val app = applicationContext ?: this@FocusSanctuaryActivity
            val now = System.currentTimeMillis()
            bgExec.execute {
                runCatching {
                    val db = YumaoDb.get(app)
                    val today = YumaoDb.todayKey(now)
                    val tracks = YumaoPrefs.longHorizonTracks(app)
                    val activeTrack = tracks.firstOrNull { it.id == YumaoPrefs.activeHorizonTrackId(app) } ?: tracks.firstOrNull()
                    val openSlices = db.listPlanSlices(today).filter { it.status != "done" }
                    val targetSlice = openSlices.firstOrNull()
                    val trackKey = activeTrack?.title ?: targetSlice?.title ?: "主线推进"
                    val avoidDays = db.countConsecutiveDaysAvoided(trackKey, today)
                    val flexUsed = YumaoPrefs.todayFlexUsedCount(app, today)
                    val decision = AvoidanceFlexAndChiefOfStaffEngine.evaluateFlexRequest(
                        op = FlexOpKind.DOWNSCALE_HALF,
                        currentSliceMin = targetSlice?.durationMin ?: 15,
                        flexUsedToday = flexUsed,
                        consecutiveDaysAvoidedSameTrack = avoidDays,
                    )
                    if (!decision.allowed) {
                        mainHandler.post {
                            Toast.makeText(this@FocusSanctuaryActivity, decision.reason, Toast.LENGTH_LONG).show()
                        }
                        return@runCatching
                    }
                    YumaoPrefs.incrementTodayFlexUsedCount(app, today)
                    db.logAvoidanceFlex(today, trackKey, FlexOpKind.DOWNSCALE_HALF.code, targetSlice?.id.orEmpty())
                    val nextSlices = if (targetSlice != null) {
                        db.listPlanSlices(today).map { sl ->
                            if (sl.id == targetSlice.id) sl.copy(durationMin = decision.newDurationMin) else sl
                        }
                    } else null
                    if (nextSlices != null) db.replaceTodaySlices(nextSlices, today)
                    val anchor = targetSlice?.title?.take(12) ?: YumaoPrefs.pinnedFocusAnchor12(app).ifBlank { "5m 破冰起手" }
                    YumaoPrefs.setPinnedFocusAnchor12(app, anchor)
                    YumaoPrefs.setMandatoryTakeoverPending(app, false)
                    YumaoPrefs.clearEscalationState(app, now)
                    mandatoryTakeover = false
                    mainHandler.post {
                        MicroBlockService.startOrResume(this@FocusSanctuaryActivity, decision.newDurationMin, anchor)
                        Toast.makeText(this@FocusSanctuaryActivity, decision.reason, Toast.LENGTH_LONG).show()
                        lastPushedHash = 0
                        pushStateAsync(shuffle = false)
                    }
                }
            }
        }

        @JavascriptInterface
        fun applyFlexLateralPivot(targetCode: String) {
            notifyUserInteraction()
            val app = applicationContext ?: this@FocusSanctuaryActivity
            val now = System.currentTimeMillis()
            bgExec.execute {
                runCatching {
                    val db = YumaoDb.get(app)
                    val today = YumaoDb.todayKey(now)
                    val tracks = YumaoPrefs.longHorizonTracks(app)
                    val activeTrack = tracks.firstOrNull { it.id == YumaoPrefs.activeHorizonTrackId(app) } ?: tracks.firstOrNull()
                    val trackKey = activeTrack?.title ?: YumaoPrefs.pinnedFocusAnchor12(app).ifBlank { "主线推进" }
                    val avoidDays = db.countConsecutiveDaysAvoided(trackKey, today)
                    val target = LateralPivotTarget.fromCode(targetCode)
                    val decision = AvoidanceFlexAndChiefOfStaffEngine.evaluateFlexRequest(
                        op = FlexOpKind.LATERAL_PIVOT,
                        currentSliceMin = 15,
                        flexUsedToday = YumaoPrefs.todayFlexUsedCount(app, today),
                        consecutiveDaysAvoidedSameTrack = avoidDays,
                        pivotTarget = target,
                    )
                    if (!decision.allowed) {
                        mainHandler.post {
                            Toast.makeText(this@FocusSanctuaryActivity, decision.reason, Toast.LENGTH_LONG).show()
                        }
                        return@runCatching
                    }
                    YumaoPrefs.incrementTodayFlexUsedCount(app, today)
                    db.logAvoidanceFlex(today, trackKey, FlexOpKind.LATERAL_PIVOT.code, target.code)
                    YumaoPrefs.setPinnedFocusAnchor12(app, target.label.take(12))
                    YumaoPrefs.setMandatoryTakeoverPending(app, false)
                    mandatoryTakeover = false
                    mainHandler.post {
                        Toast.makeText(this@FocusSanctuaryActivity, decision.reason, Toast.LENGTH_LONG).show()
                        when (target) {
                            LateralPivotTarget.THINKING_GYM -> selectCardKind(SanctuaryCardKind.COGNITIVE_WARMUP.code)
                            LateralPivotTarget.PHOTO_MISTAKE_SCAN -> {
                                startActivity(Intent(this@FocusSanctuaryActivity, QuizStudioActivity::class.java))
                            }
                            LateralPivotTarget.HEADSET_REVIEW -> playHeadsetBriefing()
                            LateralPivotTarget.REAL_TASK_5M -> selectCardKind(SanctuaryCardKind.ONE_THOUGHT_HARVEST.code)
                        }
                    }
                }
            }
        }

        @JavascriptInterface
        fun fireChiefOfStaffReplan() {
            notifyUserInteraction()
            val app = applicationContext ?: this@FocusSanctuaryActivity
            bgExec.execute {
                val (_, msg) = GeminiLiveProbe.launchBrainOsTrigger(
                    app,
                    scenarioCode = "chief_of_staff_replan",
                    extraNote = "请按刚性脊柱×弹性关节原则梳理我今天切片/长周期轨道并出 A/B 拍板方案",
                )
                mainHandler.post {
                    Toast.makeText(this@FocusSanctuaryActivity, msg, Toast.LENGTH_LONG).show()
                }
            }
        }

        @JavascriptInterface
        fun startSanctuaryVoiceInput(targetField: String) {
            notifyUserInteraction()
            pendingSpeechField = targetField.ifBlank { "warmupWhatIfIn" }
            mainHandler.post {
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
                    putExtra(RecognizerIntent.EXTRA_PROMPT, "大白话口述 1 句原因或动作即可")
                }
                val started = runCatching {
                    @Suppress("DEPRECATION")
                    startActivityForResult(intent, REQ_SPEECH_INPUT)
                }.isSuccess
                if (!started) {
                    Toast.makeText(this@FocusSanctuaryActivity, "当前设备未检测到系统语音识别服务，可直接点键盘麦克风输入", Toast.LENGTH_SHORT).show()
                }
            }
        }

        @JavascriptInterface
        fun markThinkingPasteDetected() {
            drillPasteSuspected = true
            mainHandler.post {
                Toast.makeText(this@FocusSanctuaryActivity, "禁止粘贴外部文本！请用自己的话写出思路", Toast.LENGTH_SHORT).show()
            }
        }

        @JavascriptInterface
        fun submitThinkingDrill(
            chosenStep2Index: Int,
            whatIfAnswer: String,
            ifThenDraft: String,
            clientPasteFlag: Boolean,
        ) {
            notifyUserInteraction()
            val app = applicationContext ?: this@FocusSanctuaryActivity
            val now = System.currentTimeMillis()
            bgExec.execute {
                runCatching {
                    val db = YumaoDb.get(app)
                    val today = YumaoDb.todayKey(now)
                    val tier = ThinkingTier.fromCode(YumaoPrefs.currentThinkingTierCode(app))
                    val shufView = ensureCurrentShuffled(db, tier, now)
                    val rawDrill = shufView.drill
                    // Remap shuffled index back to original index so ThinkingGymEngine checks against ground truth accurately
                    val mappedOrigIndex = if (chosenStep2Index in shufView.permutation.indices) {
                        shufView.permutation[chosenStep2Index]
                    } else chosenStep2Index
                    val drill = rawDrill
                    val shownAt = if (currentDrillShownMs > 0L) currentDrillShownMs else now - 15_000L
                    val elapsedSec = ((now - shownAt) / 1000L).toInt().coerceAtLeast(1)
                    val pasted = drillPasteSuspected || clientPasteFlag
                    val history = YumaoPrefs.recentThinkingPassHistory(app)
                    // CRITICAL FIX: only treat as scaffold-assisted if scaffold was actually used ON THIS drill!
                    // Previously `drillScaffoldMode || awaitingFreshVariant` permanently trapped retries in GENUINE_MISCONCEPTION.
                    val verdict = ThinkingGymEngine.evaluateDrillAttempt(
                        drill = drill,
                        chosenStep2Index = mappedOrigIndex,
                        whatIfAnswer = whatIfAnswer,
                        ifThenDraft = ifThenDraft,
                        elapsedSec = elapsedSec,
                        usedScaffold = drillScaffoldMode,
                        pastedSuspected = pasted,
                        recentSubmissions = recentDrillAnswers.takeLast(6),
                        recentIndependentResults = history,
                    )
                    val pickedText = shufView.shuffledChoices.getOrElse(chosenStep2Index) { "" }
                    val cfLocal = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CognitiveChallengeEngine.buildLocalCounterfactualFollowUp(
                        drill = drill,
                        userPickedText = pickedText,
                        userReasoning = whatIfAnswer,
                        isChoiceCorrect = mappedOrigIndex == drill.step2CorrectIndex,
                    )
                    lastCounterfactualMap = mapOf(
                        "drillId" to cfLocal.drillId,
                        "flawDiagnosis" to cfLocal.flawDiagnosis,
                        "followUpQuestion" to cfLocal.followUpQuestion,
                        "variableShiftTag" to cfLocal.variableShiftTag,
                        "hintAnchor" to cfLocal.hintAnchor,
                        "isAiGenerated" to false,
                    )
                    // Always persist real outcome/correction into Echo Queue for automatic next-day priming
                    val echoDraft = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CognitiveChallengeEngine.buildEchoDraftFromVerdict(
                        drill = drill,
                        userReasoning = whatIfAnswer,
                        extractedRule = verdict.extractedIfThenRule,
                        passedIndependently = verdict.category == GymAttemptCategory.INDEPENDENT_PASS,
                        followUpQuestion = cfLocal.followUpQuestion,
                    )
                    db.upsertEchoItem(
                        io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EchoQueueItem(
                            id = "echo_cg_${drill.id}_${now % 100000}",
                            originType = echoDraft.originType,
                            topicTags = echoDraft.topicTags,
                            correctionRule = echoDraft.correctionRule,
                            followUpQuestion = echoDraft.followUpQuestion,
                            priority = echoDraft.priority,
                            createdMs = now,
                        ),
                    )
                    drillPasteSuspected = false
                    if (whatIfAnswer.trim().length >= 6) {
                        recentDrillAnswers.add(whatIfAnswer.trim())
                        if (recentDrillAnswers.size > 12) recentDrillAnswers.removeAt(0)
                    }
                    when (verdict.category) {
                        GymAttemptCategory.INDEPENDENT_PASS -> {
                            val countsAsIndependent = !drillScaffoldMode && !awaitingFreshVariant
                            val bonus = if (awaitingFreshVariant) 0 else verdict.bonusBankMin
                            if (bonus > 0) YumaoPrefs.addBreakBankMinutes(app, bonus)
                            if (countsAsIndependent) {
                                YumaoPrefs.appendThinkingPassHistory(app, true)
                                YumaoPrefs.setCurrentThinkingTierCode(app, verdict.nextTier.code)
                            }
                            YumaoPrefs.incrementTodayThinkingGymDoneCount(app, today)
                            YumaoPrefs.setLastWarmupDoneDay(app, today)
                            YumaoPrefs.setLastProductiveProgressWallMs(app, now)
                            val activeSkillCode = ThinkingGymEngine.resolveSkillForDrill(drill).code
                            YumaoPrefs.recordSkillPractice(app, activeSkillCode, countsAsIndependent)
                            db.markThinkingDrillUsed(drill.id)
                            db.logThinkingSession(
                                dayKey = today,
                                mode = if (awaitingFreshVariant) "variant_retest" else "independent",
                                tier = drill.tier.code,
                                elapsedSec = elapsedSec,
                                timingVerdict = verdict.timingVerdict.name,
                                scaffoldUsed = awaitingFreshVariant,
                                independentPass = countsAsIndependent,
                            )
                            val fsrsId = "fsrs_ifthen_${drill.id}_${now / 86_400_000L}"
                            val seededAsset = FsrsCognitiveAsset(
                                id = fsrsId,
                                kind = MemoryAssetKind.THINKING_IF_THEN,
                                topic = "${drill.domain}·${drill.dimension}",
                                promptStem = drill.step1FactPrompt,
                                variantQuestion = drill.step3WhatIfPrompt,
                                expectedAnswer = verdict.extractedIfThenRule,
                                ifThenRule = verdict.extractedIfThenRule,
                                stabilityHours = 2.0,
                                nextDueWallMs = now + 2 * UnifiedFsrsMemoryEngine.HOUR_MS,
                                createdAtWallMs = now,
                            )
                            db.upsertFsrsAsset(
                                UnifiedFsrsMemoryEngine.scheduleNext(
                                    seededAsset,
                                    if (countsAsIndependent) FsrsRating.GOOD else FsrsRating.HARD,
                                    now,
                                ),
                            )
                            db.logDispatchEvent(
                                channel = "thinking_gym",
                                target = drill.tier.code,
                                outcome = DispatchOutcome.COMPLETED,
                                durationSec = elapsedSec,
                                bankDeltaMin = bonus,
                                verdictText = "思维过关 (${drill.tier.label})：${verdict.extractedIfThenRule.take(40)}",
                                nowWallMs = now,
                            )
                            awaitingFreshVariant = false
                            drillScaffoldMode = false
                            currentDrill = null
                        }
                        GymAttemptCategory.GENUINE_MISCONCEPTION -> {
                            YumaoPrefs.appendThinkingPassHistory(app, false)
                            YumaoPrefs.setCurrentThinkingTierCode(app, verdict.nextTier.code)
                            val missSkillCode = ThinkingGymEngine.resolveSkillForDrill(drill).code
                            YumaoPrefs.recordSkillPractice(app, missSkillCode, false)
                            drillScaffoldMode = true
                            db.logThinkingSession(
                                dayKey = today,
                                mode = "misconception",
                                tier = drill.tier.code,
                                elapsedSec = elapsedSec,
                                timingVerdict = verdict.timingVerdict.name,
                                scaffoldUsed = true,
                                independentPass = false,
                            )
                        }
                        GymAttemptCategory.BLUFF_OR_RUSH -> {
                            io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoVoiceSpeaker.triggerAlertFeedback(
                                app,
                                longArrayOf(0L, 140L, 70L, 140L),
                                toneLevel = 2,
                            )
                            db.logThinkingSession(
                                dayKey = today,
                                mode = "bluff_reject",
                                tier = drill.tier.code,
                                elapsedSec = elapsedSec,
                                timingVerdict = verdict.timingVerdict.name,
                                scaffoldUsed = false,
                                independentPass = false,
                            )
                        }
                    }
                    lastThinkingVerdictMap = mapOf(
                        "category" to verdict.category.name,
                        "timingLabel" to verdict.timingVerdict.label,
                        "bonusBankMin" to if (awaitingFreshVariant) 0 else verdict.bonusBankMin,
                        "headline" to verdict.headline,
                        "detailFeedback" to verdict.detailFeedback,
                        "extractedIfThenRule" to verdict.extractedIfThenRule,
                        "nextTierLabel" to verdict.nextTier.label,
                        "counterfactual" to lastCounterfactualMap,
                    )
                    val vJson = AnchorJson.encode(lastThinkingVerdictMap!!)
                    mainHandler.post {
                        if (webReady && !isDestroyed) {
                            webView.evaluateJavascript("window.onThinkingDrillVerdict($vJson)", null)
                        }
                        lastPushedHash = 0
                        pushStateAsync(shuffle = false)
                    }
                }
            }
        }

        @JavascriptInterface
        fun requestCounterfactualFollowUp(chosenIdx: Int, userReasoning: String) {
            notifyUserInteraction()
            val app = applicationContext ?: this@FocusSanctuaryActivity
            val now = System.currentTimeMillis()
            bgExec.execute {
                val db = YumaoDb.get(app)
                val tier = ThinkingTier.fromCode(YumaoPrefs.currentThinkingTierCode(app))
                val shuf = ensureCurrentShuffled(db, tier, now)
                val drill = shuf.drill
                val pickedText = shuf.shuffledChoices.getOrElse(chosenIdx) { "" }
                val localCf = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CognitiveChallengeEngine.buildLocalCounterfactualFollowUp(
                    drill = drill,
                    userPickedText = pickedText,
                    userReasoning = userReasoning,
                    isChoiceCorrect = chosenIdx == shuf.correctShuffledIndex,
                )
                lastCounterfactualMap = mapOf(
                    "drillId" to localCf.drillId,
                    "flawDiagnosis" to localCf.flawDiagnosis,
                    "followUpQuestion" to localCf.followUpQuestion,
                    "variableShiftTag" to localCf.variableShiftTag,
                    "hintAnchor" to localCf.hintAnchor,
                    "isAiGenerated" to false,
                )
                val cfJson = AnchorJson.encode(lastCounterfactualMap!!)
                mainHandler.post {
                    if (webReady && !isDestroyed) {
                        webView.evaluateJavascript("window.onCounterfactualReady && window.onCounterfactualReady($cfJson)", null)
                    }
                }
            }
        }

        @JavascriptInterface
        fun completeScaffoldAndLoadVariant(chosenScaffoldIndex: Int) {
            notifyUserInteraction()
            val app = applicationContext ?: this@FocusSanctuaryActivity
            val now = System.currentTimeMillis()
            bgExec.execute {
                val db = YumaoDb.get(app)
                val tier = ThinkingTier.fromCode(YumaoPrefs.currentThinkingTierCode(app))
                val drill = currentDrill ?: db.pickNextThinkingDrill(tier, "")
                if (chosenScaffoldIndex != drill.scaffoldStepBCorrectIndex) {
                    mainHandler.post {
                        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoVoiceSpeaker.triggerAlertFeedback(
                            app,
                            longArrayOf(0L, 120L, 60L, 120L),
                            toneLevel = 1,
                        )
                        Toast.makeText(this@FocusSanctuaryActivity, "请再看拆解提示：${drill.scaffoldStepAHint}", Toast.LENGTH_LONG).show()
                    }
                    return@execute
                }
                db.upsertFsrsAsset(
                    FsrsCognitiveAsset(
                        id = "fsrs_scaffold_${drill.id}_${now / 86_400_000L}",
                        kind = MemoryAssetKind.THINKING_IF_THEN,
                        topic = "${drill.domain}·补底",
                        promptStem = drill.step1FactPrompt,
                        variantQuestion = drill.step3WhatIfPrompt,
                        expectedAnswer = drill.defaultIfThenRule,
                        ifThenRule = drill.defaultIfThenRule,
                        stabilityHours = 2.0,
                        nextDueWallMs = now + 2 * UnifiedFsrsMemoryEngine.HOUR_MS,
                        createdAtWallMs = now,
                    ),
                )
                drillScaffoldMode = false
                awaitingFreshVariant = true
                recordAndLoadNewDrill(db, drill.tier, now)
                mainHandler.post {
                    webView.evaluateJavascript("window.__sanctuaryBanner && window.__sanctuaryBanner('已看懂扶梯提示（+0m），请独立完成 1 道新变式题', 'ok');", null)
                    lastPushedHash = 0
                    pushStateAsync(shuffle = false)
                }
            }
        }

        @JavascriptInterface
        fun submitAiLandingCompression(rawInput: String) {
            notifyUserInteraction()
            val app = applicationContext ?: this@FocusSanctuaryActivity
            val now = System.currentTimeMillis()
            val res = AiDriftValveEngine.validateLandingCompression(rawInput)
            if (!res.accepted) {
                mainHandler.post {
                    Toast.makeText(this@FocusSanctuaryActivity, res.reason, Toast.LENGTH_LONG).show()
                }
                return
            }
            bgExec.execute {
                val db = YumaoDb.get(app)
                YumaoPrefs.setAiUnverifiedStreakSec(app, 0)
                YumaoPrefs.setLastAiValveResolvedWallMs(app, now)
                YumaoPrefs.setLastProductiveProgressWallMs(app, now)
                if (res.mode == "if_then_rule") {
                    db.upsertFsrsAsset(
                        FsrsCognitiveAsset(
                            id = "fsrs_aivalve_${now.toString(36)}",
                            kind = MemoryAssetKind.THINKING_IF_THEN,
                            topic = "AI共脑提炼",
                            promptStem = "从连续 AI 共脑中压缩的决策规则",
                            variantQuestion = "下一次遇到同样卡点应优先执行哪步动作？",
                            expectedAnswer = res.normalizedOutput,
                            ifThenRule = res.normalizedOutput,
                            stabilityHours = 2.0,
                            nextDueWallMs = now + 2 * UnifiedFsrsMemoryEngine.HOUR_MS,
                            createdAtWallMs = now,
                        ),
                    )
                } else {
                    YumaoPrefs.setPinnedFocusAnchor12(app, res.normalizedOutput.take(12))
                }
                db.logDispatchEvent(
                    channel = "ai_drift_valve",
                    target = res.mode,
                    outcome = DispatchOutcome.COMPLETED,
                    durationSec = 30,
                    bankDeltaMin = 0,
                    verdictText = "AI 20m 落地压缩成功：${res.normalizedOutput.take(40)}",
                    nowWallMs = now,
                )
                mainHandler.post {
                    Toast.makeText(this@FocusSanctuaryActivity, res.reason, Toast.LENGTH_LONG).show()
                    if (res.mode == "action_slice_10m") {
                        MicroBlockService.startOrResume(this@FocusSanctuaryActivity, 10, res.normalizedOutput.take(12))
                    }
                    forcedCardCode = SanctuaryCardKind.WHEEL_IGNITE.code
                    lastPushedHash = 0
                    pushStateAsync(shuffle = true)
                }
            }
        }

        @JavascriptInterface
        fun extendAiValve15m() {
            notifyUserInteraction()
            val app = applicationContext ?: this@FocusSanctuaryActivity
            val now = System.currentTimeMillis()
            val today = YumaoDb.todayKey(now)
            if (YumaoPrefs.aiValveExtensionsUsedToday(app, today) >= AiDriftValveEngine.MAX_FREE_EXTENSIONS_PER_DAY) {
                mainHandler.post {
                    Toast.makeText(this@FocusSanctuaryActivity, "今日仅允许应急文字延长 1 次，请切回 Gemini Live 或压成 IF-THEN！", Toast.LENGTH_LONG).show()
                }
                return
            }
            YumaoPrefs.incrementAiValveExtensionsToday(app, today)
            YumaoPrefs.setAiUnverifiedStreakSec(app, 15 * 60)
            YumaoPrefs.armTextBriefGraceWindow(app, 60)
            YumaoPrefs.resetContinuousGeminiTextStreakSec(app)
            YumaoPrefs.setLastAiValveResolvedWallMs(app, now)
            mainHandler.post {
                Toast.makeText(this@FocusSanctuaryActivity, "已应急延续 1 分钟，请尽快转入 Gemini Live", Toast.LENGTH_LONG).show()
                lastPushedHash = 0
                pushStateAsync(shuffle = false)
            }
        }

        @JavascriptInterface
        fun validateAndStartSliceWithProof(sliceId: String, proofSpec: String) {
            notifyUserInteraction()
            val app = applicationContext ?: this@FocusSanctuaryActivity
            bgExec.execute {
                runCatching {
                    val db = YumaoDb.get(app)
                    val sl = db.listTodaySlices().firstOrNull { it.id == sliceId } ?: return@runCatching
                    val effectiveSpec = proofSpec.trim()
                    val check = StrictEnforcementEngine.validateSliceProofSpec(effectiveSpec, sl.title)
                    if (!check.valid) {
                        mainHandler.post {
                            Toast.makeText(this@FocusSanctuaryActivity, check.reason, Toast.LENGTH_LONG).show()
                        }
                        return@runCatching
                    }
                    YumaoPrefs.setActiveSliceProofSpec(app, check.normalizedAnchor)
                    YumaoPrefs.setPinnedFocusAnchor12(app, sl.title.take(12))
                    YumaoPrefs.setActiveFocusSliceId(app, sl.id)
                    YumaoPrefs.setMandatoryTakeoverPending(app, false)
                    YumaoPrefs.clearEscalationState(app, System.currentTimeMillis())
                    mandatoryTakeover = false
                    mainHandler.post {
                        MicroBlockService.startOrResume(this@FocusSanctuaryActivity, sl.durationMin.coerceIn(10, 25), sl.title)
                        Toast.makeText(this@FocusSanctuaryActivity, "切片已起跑 · ${check.reason}", Toast.LENGTH_SHORT).show()
                        lastPushedHash = 0
                        pushStateAsync(shuffle = false)
                    }
                }
            }
        }

        @JavascriptInterface
        fun completeRealTaskWithEvidence(taskId: String, evidenceText: String) {
            notifyUserInteraction()
            val app = applicationContext ?: this@FocusSanctuaryActivity
            val (ok, reason) = RealWorldTaskEngine.validateFirstHandClosure(evidenceText)
            if (!ok) {
                mainHandler.post {
                    Toast.makeText(this@FocusSanctuaryActivity, reason, Toast.LENGTH_LONG).show()
                }
                return
            }
            bgExec.execute {
                runCatching {
                    val db = YumaoDb.get(app)
                    db.completeRealWorldTask(taskId)
                    db.saveMemory(
                        kind = "real_world_evidence",
                        title = "72h 一手核实销账",
                        content = evidenceText.trim(),
                    )
                    mainHandler.post {
                        Toast.makeText(this@FocusSanctuaryActivity, "一手核实已留档并销账：$reason", Toast.LENGTH_SHORT).show()
                        lastPushedHash = 0
                        pushStateAsync(shuffle = false)
                    }
                }
            }
        }

        @JavascriptInterface
        fun saveTomorrowFromCurfew(tomorrowAction: String) {
            notifyUserInteraction()
            val app = applicationContext ?: this@FocusSanctuaryActivity
            val clean = tomorrowAction.trim().take(60)
            if (clean.length < 4) {
                mainHandler.post {
                    Toast.makeText(this@FocusSanctuaryActivity, "写清明早具体翻开哪页/做哪 1 步（≥4字）", Toast.LENGTH_SHORT).show()
                }
                return
            }
            bgExec.execute {
                val db = YumaoDb.get(app)
                val camp = db.activeCampaign()
                db.upsertCampaign(camp.copy(tomorrowFirstStep = clean), makeActive = true)
                YumaoPrefs.setLastTomorrowFirst10s(app, clean)
                YumaoPrefs.setPinnedFocusAnchor12(app, clean.take(12))
                mainHandler.post {
                    Toast.makeText(this@FocusSanctuaryActivity, "已锁明早第 1 步：「$clean」· 安心去睡吧", Toast.LENGTH_LONG).show()
                    lastPushedHash = 0
                    pushStateAsync(shuffle = false)
                }
            }
        }

        @JavascriptInterface
        fun returnToCockpit() {
            mainHandler.post {
                if (mandatoryTakeover && YumaoPrefs.mandatoryTakeoverPending(this@FocusSanctuaryActivity)) {
                    Toast.makeText(this@FocusSanctuaryActivity, "强接管待解除：点圆盘中心直接开跑 10m", Toast.LENGTH_SHORT).show()
                    return@post
                }
                AnchorA11yService.armOwnTransitionGrace(2_200L)
                startActivity(
                    Intent(this@FocusSanctuaryActivity, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                    },
                )
                finish()
            }
        }
    }

    companion object {
        @Volatile var isShowing: Boolean = false
        private const val REQ_SPEECH_INPUT = 8205
        const val EXTRA_MANDATORY_TAKEOVER = "mandatory_takeover"
        const val EXTRA_STAGE_LEVEL = "stage_level"
        const val EXTRA_REASON = "reason"
        const val EXTRA_BLOCKED_PKG = "blocked_pkg"
        const val EXTRA_FORCE_CARD_CODE = "force_card_code"

        fun launchMandatoryTakeover(context: Context, stageLevel: Int, reason: String) {
            val app = context.applicationContext ?: context
            if (io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorLiveSignalSensor.isCameraOrQrProtectedSession(
                    AnchorA11yService.latestFrontPackage,
                    blacklistPackages = YumaoPrefs.blacklistPackages(app),
                )
            ) return
            val i = Intent(app, FocusSanctuaryActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(EXTRA_MANDATORY_TAKEOVER, true)
                putExtra(EXTRA_STAGE_LEVEL, stageLevel)
                putExtra(EXTRA_REASON, reason)
                putExtra(EXTRA_FORCE_CARD_CODE, SanctuaryCardKind.LOW_RESISTANCE_RESET.code)
            }
            runCatching { app.startActivity(i) }
        }

        fun launchPortalPullback(context: Context, blockedPkg: String, reason: String) {
            val app = context.applicationContext ?: context
            if (io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorLiveSignalSensor.isCameraOrQrProtectedSession(
                    AnchorA11yService.latestFrontPackage,
                    blacklistPackages = YumaoPrefs.blacklistPackages(app),
                )
            ) return
            val i = Intent(app, FocusSanctuaryActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(EXTRA_MANDATORY_TAKEOVER, false)
                putExtra(EXTRA_BLOCKED_PKG, blockedPkg)
                putExtra(EXTRA_REASON, reason)
                putExtra(EXTRA_FORCE_CARD_CODE, SanctuaryCardKind.WHEEL_IGNITE.code)
            }
            runCatching { app.startActivity(i) }
        }

        fun launchDesktopReclaim(context: Context, reason: String) {
            val app = context.applicationContext ?: context
            if (io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorLiveSignalSensor.isCameraOrQrProtectedSession(
                    AnchorA11yService.latestFrontPackage,
                    blacklistPackages = YumaoPrefs.blacklistPackages(app),
                )
            ) return
            val i = Intent(app, FocusSanctuaryActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(EXTRA_MANDATORY_TAKEOVER, false)
                putExtra(EXTRA_REASON, reason)
            }
            runCatching { app.startActivity(i) }
        }

        fun launchLivePullback(context: Context, reason: String, offlineSec: Int) {
            val app = context.applicationContext ?: context
            if (io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorLiveSignalSensor.isCameraOrQrProtectedSession(
                    AnchorA11yService.latestFrontPackage,
                    blacklistPackages = YumaoPrefs.blacklistPackages(app),
                )
            ) return
            val i = Intent(app, FocusSanctuaryActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(EXTRA_MANDATORY_TAKEOVER, false)
                putExtra(EXTRA_REASON, "Live 已断线 ${offlineSec}s：$reason")
                putExtra(EXTRA_FORCE_CARD_CODE, SanctuaryCardKind.GEMINI_LIVE_BRIDGE.code)
            }
            runCatching { app.startActivity(i) }
        }

        fun launchWithCard(context: Context, cardCode: String, reason: String) {
            val app = context.applicationContext ?: context
            if (io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorLiveSignalSensor.isCameraOrQrProtectedSession(
                    AnchorA11yService.latestFrontPackage,
                    blacklistPackages = YumaoPrefs.blacklistPackages(app),
                )
            ) return
            val i = Intent(app, FocusSanctuaryActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(EXTRA_MANDATORY_TAKEOVER, false)
                putExtra(EXTRA_FORCE_CARD_CODE, cardCode)
                putExtra(EXTRA_REASON, reason)
            }
            runCatching { app.startActivity(i) }
        }

        fun launchManual(context: Context) {
            val app = context.applicationContext ?: context
            val i = Intent(app, FocusSanctuaryActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(EXTRA_MANDATORY_TAKEOVER, false)
            }
            runCatching { app.startActivity(i) }
        }
    }
}
