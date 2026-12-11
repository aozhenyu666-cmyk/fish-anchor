package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorJson
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CognitiveWarmupEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayJournalNote
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DeepSeekCounselEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchOutcome
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiBridgeParser
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HierarchicalHorizonEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HeadsetMistakeSnippet
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LegalNegotiationOp
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LegoBlockSchedulerEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NegotiationRequest
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.OfflineSeedBank
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RelayQueueAndNegotiator
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryCardKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryEnforcementMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuarySpotlightCard
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryWheelContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryWheelEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.StrictEnforcementEngine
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

    private val tickerRunnable = object : Runnable {
        override fun run() {
            if (isShowing) {
                val now = System.currentTimeMillis()
                val app = applicationContext ?: this@FocusSanctuaryActivity
                val microRunning = YumaoPrefs.microBlockEndWallMs(app) > now
                if (!microRunning) {
                    val stallSec = ((now - lastUserInteractionWallMs) / 1000L).toInt().coerceAtLeast(0)
                    val strictOrMandatory = mandatoryTakeover || YumaoPrefs.sanctuaryMode(app) == SanctuaryEnforcementMode.STRICT_PORTAL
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
                                        "圣殿静止六十秒，请立即选一块积木或做一题思维热身打破发呆。",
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
                                val newBal = YumaoPrefs.addBreakBankMinutes(app, -2)
                                YumaoDb.get(app).saveMemory(
                                    kind = "system_audit",
                                    title = "⚠️ 圣殿僵持超 120s 声震扣款 -2m",
                                    content = "强制切回前额叶思维热身卡（余额 ${newBal}m）。",
                                )
                                io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoVoiceSpeaker.speakPrivateHeadsetCoach(
                                    app,
                                    "已僵持两分钟，扣减两分钟存款，先完成眼前一题思维热身再出发。",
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
        window.statusBarColor = Color.parseColor("#EEF1F6")
        window.navigationBarColor = Color.parseColor("#EEF1F6")

        applyIntentExtras(intent)

        webView = WebView(this).apply {
            setBackgroundColor(Color.parseColor("#EEF1F6"))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = false
            settings.cacheMode = WebSettings.LOAD_NO_CACHE
            settings.allowFileAccess = true
            addJavascriptInterface(SanctuaryBridge(), "SanctuaryBridge")
            webViewClient = object : WebViewClient() {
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
    }

    override fun onResume() {
        super.onResume()
        isShowing = true
        lastUserInteractionWallMs = System.currentTimeMillis()
        lastFiredStallTier = 0
        AnchorA11yService.sanctuaryResumed = true
        WindowOverlayGuard.dismissGuardLockOverlays()
        mainHandler.removeCallbacks(tickerRunnable)
        mainHandler.post(tickerRunnable)
        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TailscaleBridgeClient.syncIfStaleOnResume(this) {
            mainHandler.post { pushStateAsync(shuffle = false) }
        }
    }

    override fun onPause() {
        isShowing = false
        AnchorA11yService.sanctuaryResumed = false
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
                                breakpoint10s = activeTrack?.lastBreakpoint10s.orEmpty(),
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
                    val freshRecentImg = ScreenshotHandoffHelper.queryLatestFreshImage(app) != null
                    val dsKeySet = YumaoPrefs.apiKey(app).isNotBlank()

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
                            "title" to card.title,
                            "subtitle" to card.subtitle,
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
                    "label" to label.take(8),
                    "tag" to "已装白名单",
                ),
            )
        }
        out.add(mapOf("pkg" to "__manage_whitelist__", "label" to "+ 管白名单", "tag" to "自选App"))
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
        fun selectCardKind(kindCode: String) {
            forcedCardCode = kindCode.trim()
            userShuffleRequested = false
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
            mainHandler.post {
                runCatching { startActivity(Intent(this@FocusSanctuaryActivity, VerificationSubmitActivity::class.java)) }
            }
        }

        @JavascriptInterface
        fun openQuizStudioFromSanctuary() {
            notifyUserInteraction()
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
        fun fireGeminiAudit() {
            val app = applicationContext ?: this@FocusSanctuaryActivity
            mainHandler.post {
                YumaoPrefs.armTextBriefGraceWindow(app, 90)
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
                YumaoPrefs.armConnectingProtectWindow(this@FocusSanctuaryActivity, 25)
                val (_, msg) = AnchorA11yService.triggerGuidedVisionShortcut(this@FocusSanctuaryActivity)
                Toast.makeText(this@FocusSanctuaryActivity, msg, Toast.LENGTH_SHORT).show()
            }
        }

        @JavascriptInterface
        fun pauseTrialFor15m() {
            requestTrialPauseConfirmed()
        }

        @JavascriptInterface
        fun requestTrialPauseConfirmed() {
            mainHandler.post {
                if (mandatoryTakeover && YumaoPrefs.mandatoryTakeoverPending(this@FocusSanctuaryActivity)) {
                    Toast.makeText(this@FocusSanctuaryActivity, "强接管待解除不可直接跳过，点圆盘中心直接开跑", Toast.LENGTH_SHORT).show()
                    return@post
                }
                YumaoPrefs.setSanctuaryTrialPausedForMinutes(this@FocusSanctuaryActivity, 15)
                Toast.makeText(this@FocusSanctuaryActivity, "已通过多击阻尼确认：暂停试做 15 分钟", Toast.LENGTH_SHORT).show()
                finish()
            }
        }

        @JavascriptInterface
        fun returnToCockpit() {
            mainHandler.post {
                if (mandatoryTakeover && YumaoPrefs.mandatoryTakeoverPending(this@FocusSanctuaryActivity)) {
                    Toast.makeText(this@FocusSanctuaryActivity, "强接管待解除：点圆盘中心直接开跑 10m", Toast.LENGTH_SHORT).show()
                    return@post
                }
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
        const val EXTRA_MANDATORY_TAKEOVER = "mandatory_takeover"
        const val EXTRA_STAGE_LEVEL = "stage_level"
        const val EXTRA_REASON = "reason"
        const val EXTRA_BLOCKED_PKG = "blocked_pkg"
        const val EXTRA_FORCE_CARD_CODE = "force_card_code"

        fun launchMandatoryTakeover(context: Context, stageLevel: Int, reason: String) {
            val app = context.applicationContext ?: context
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
            val i = Intent(app, FocusSanctuaryActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(EXTRA_MANDATORY_TAKEOVER, false)
                putExtra(EXTRA_REASON, reason)
            }
            runCatching { app.startActivity(i) }
        }

        fun launchLivePullback(context: Context, reason: String, offlineSec: Int) {
            val app = context.applicationContext ?: context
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
