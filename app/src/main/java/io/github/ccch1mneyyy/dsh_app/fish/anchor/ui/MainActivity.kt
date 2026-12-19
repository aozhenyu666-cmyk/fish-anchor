package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ActionBrickTemplate
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorJson
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AppTierGuardEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ArchiveLogFormatter
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AvoidanceFlexAndChiefOfStaffEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BreakBankPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CatchUpStrategyKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ChallengeCodeStatus
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CheckSeverity
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ContextRouterKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DeskAnchorConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchOutcome
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FeaturePushStage
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiBridgeParser
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiDispatchOrder
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiTriggerScenario
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HardVerificationEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HorizonMilestoneNode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HorizonTrackItem
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LedgerCategory
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LedgerEntryType
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LegalNegotiationOp
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LegoBlockSchedulerEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LifeLedgerModels
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MultiHorizonDagEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NegotiationRequest
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProofOfThoughtVerifierEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ThinkingTier
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoDeviceAdminReceiver
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveEscalatorEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SelfCheckReport
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.StabilityCheckInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.StabilityHealthEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TailscaleBridgeConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TailscaleBridgeProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.WorkProfile
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.WindowOverlayGuard
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.A11ySelfHealer
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorGuardianService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorLiveNotifListener
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ArbiterRuntimeCache
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.EntertainmentFreezeController
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.GeminiLiveProbe
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.LifeLedgerExporter
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.MicroBlockService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.QuizBankImportHelper
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.RefreezeAlarmReceiver
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.RuntimeSelfCheckRunner
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ScreenshotHandoffHelper
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ShizukuProbeClient
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TailscaleBridgeClient
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TelemetryBlackbox
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.UsageStatsCollector
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoApiAgent
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoKeepAliveJobService
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * V14 White Porcelain Local Offline WebView Cockpit + Kotlin Native Enforcement Bridge:
 * - Zero CDN/network asset dependencies: loads `file:///android_asset/cockpit/index.html`.
 * - Every porcelain tile has explicit `14px` gaps & layered elevation (matching white-tile benchmark).
 * - Deeply integrates Harvest Preview Card on return from Gemini, Full-Screen Live Gate,
 *   15m focus-period whitelist edit cooldown, and system-app toggle in private tier pickers.
 */
class MainActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private val uiJsonExec = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "YumaoCockpitJson").apply { isDaemon = true }
    }
    @Volatile private var uiPushInFlight = false
    @Volatile private var lastCockpitJsonHash = 0
    @Volatile private var selectedHorizonMonth = ""
    @Volatile private var selectedHorizonWeek = ""
    @Volatile private var selectedHorizonDay = ""
    @Volatile private var portalForceCardCode = ""
    @Volatile private var portalSeed = System.currentTimeMillis()
    @Volatile private var portalQuiz: io.github.ccch1mneyyy.dsh_app.fish.anchor.core.OfflineSeedBank.SeedQuestion? = null
    @Volatile private var portalCurrentCard: io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuarySpotlightCard? = null
    private lateinit var webView: WebView
    private var webReady = false
    private var nfcBindPending: Boolean = false
    private var nfcAdapter: NfcAdapter? = null

    private val telemetryTicker = object : Runnable {
        override fun run() {
            pushStateToWebView(force = false)
            main.postDelayed(this, 2_500L)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ClaudeTheme.isDark(this)
        requestNotificationPermissionIfNeeded()
        TelemetryBlackbox.recordEvent(this, "app_launch")

        if (YumaoPrefs.guardianEnabled(this)) {
            AnchorGuardianService.startIfEnabled(this)
        }
        YumaoKeepAliveJobService.schedulePersistedWatchdog(this)
        RefreezeAlarmReceiver.scheduleNightCurfewAlarms(this)

        if (YumaoPrefs.lastCleanupDoneVersion(this) < 1500) {
            Thread({
                runCatching {
                    val db = YumaoDb.get(applicationContext)
                    db.cleanupLegacyPollutedFragmentsAndColdLogs(keepDays = 30)
                    db.archiveExpiredOpenSlices(YumaoDb.todayKey())
                    YumaoPrefs.setLastCleanupDoneVersion(applicationContext, 1500)
                }
            }, "YumaoV15InitCleanup").apply { isDaemon = true }.start()
        }

        webView = WebView(this).apply {
            setBackgroundColor(Color.parseColor("#F4F1EA"))
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.textZoom = 100
            addJavascriptInterface(YumaoJsBridge(), "YumaoBridge")
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(cm: ConsoleMessage?): Boolean {
                    if (cm?.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                        android.util.Log.e("FishAnchorWeb", "${cm.message()} @${cm.lineNumber()}")
                        TelemetryBlackbox.recordWebError(this@MainActivity, "cockpit_console", "${cm.message()} @${cm.lineNumber()}")
                    }
                    return super.onConsoleMessage(cm)
                }
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val u = request?.url?.toString().orEmpty()
                    return !u.startsWith("file:///android_asset/")
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    webReady = true
                    pushStateToWebView()
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?,
                ) {
                    super.onReceivedError(view, request, error)
                    TelemetryBlackbox.recordWebError(
                        this@MainActivity,
                        "cockpit_webview",
                        "err=${error?.errorCode} desc=${error?.description} url=${request?.url}",
                    )
                }
            }
            loadUrl("file:///android_asset/cockpit/index.html")
        }
        setContentView(webView)
        applyPorcelainSystemBars()
        handleIncomingShareIntent(intent)
        handlePairingDeepLinkIntent(intent)
        handleOpenSheetIntent(intent)
        EntertainmentFreezeController.healConstitutionalAndImeUnsuspendAsync(this)
    }

    private fun handlePairingDeepLinkIntent(incoming: Intent?) {
        val data = incoming?.data ?: return
        if (incoming.action != Intent.ACTION_VIEW) return
        if (!data.scheme.equals("yumao", ignoreCase = true) || !data.host.equals("pair", ignoreCase = true)) return
        val rawUri = data.toString()
        Toast.makeText(this, "检测到电脑配对链接，正在一键联通…", Toast.LENGTH_SHORT).show()
        TailscaleBridgeClient.autoDiscoverAndPairPcAsync(this, rawUri) { _, msg ->
            main.post {
                Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
                pushStateToWebView(force = true)
            }
        }
    }

    private fun handleOpenSheetIntent(incoming: Intent?) {
        if (incoming?.getStringExtra(EXTRA_OPEN_SHEET) == "whitelist") {
            incoming.removeExtra(EXTRA_OPEN_SHEET)
            main.postDelayed({
                if (!isFinishing && !isDestroyed) {
                    handleNativeAction("pickStudyApps")
                }
            }, 250L)
        }
    }

    private fun applyPorcelainSystemBars() {
        ClaudeTheme.applyLightStatusBar(this, "#7E4D32", darkIcons = false)
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShareIntent(intent)
        handlePairingDeepLinkIntent(intent)
        handleOpenSheetIntent(intent)
        pushStateToWebView()
    }

    override fun onResume() {
        super.onResume()
        AnchorA11yService.ownUiResumed = true
        WindowOverlayGuard.dismissInterceptOverlays()
        WindowOverlayGuard.dismissCapsule()
        EntertainmentFreezeController.checkAndEnforceOverdueRefreeze(this)

        runCatching {
            val adapter = nfcAdapter ?: NfcAdapter.getDefaultAdapter(this).also { nfcAdapter = it }
            adapter?.enableReaderMode(
                this,
                { tag: Tag? ->
                    val uidHex = tag?.id?.joinToString("") { "%02X".format(it) }.orEmpty()
                    if (uidHex.isNotEmpty()) main.post { onNfcTagScanned(uidHex) }
                },
                NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or NfcAdapter.FLAG_READER_NFC_F or NfcAdapter.FLAG_READER_NFC_V,
                null,
            )
        }

        pushStateToWebView(force = true)
        UsageStatsCollector.refreshAsyncIfStale(this, maxAgeMs = 30_000L) {
            main.post { pushStateToWebView(force = true) }
        }
        TailscaleBridgeClient.syncIfStaleOnResume(this) {
            main.post { pushStateToWebView(force = true) }
        }
        TailscaleBridgeClient.ensureSseStreamRunning(this)
        val tsCfgNow = YumaoPrefs.tailscaleBridgeConfig(this)
        if (tsCfgNow.autoSyncEnabled &&
            TailscaleBridgeProtocol.normalizeHost(tsCfgNow.host).isNotEmpty() &&
            (System.currentTimeMillis() - YumaoPrefs.lastBridgeSyncWallMs(this)) >= 90_000L
        ) {
            TailscaleBridgeClient.syncToObsidianPcAsync(this) { ok, _ ->
                if (ok) main.post { pushStateToWebView(force = true) }
            }
        }
        TelemetryBlackbox.pushTodayToGitHubAsync(this, force = false)
        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoApiAgent.prefetchThinkingDrillsIfNeededAsync(
            this,
            ThinkingTier.fromCode(YumaoPrefs.currentThinkingTierCode(this)),
        ) {}
        main.removeCallbacks(telemetryTicker)
        main.postDelayed(telemetryTicker, 10_000L)
    }

    override fun onPause() {
        runCatching { nfcAdapter?.disableReaderMode(this) }
        main.removeCallbacks(telemetryTicker)
        AnchorA11yService.ownUiResumed = false
        if (YumaoPrefs.floatingCapsuleEnabled(this)) {
            WindowOverlayGuard.showOrUpdateCapsule(this)
        }
        super.onPause()
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        uiJsonExec.shutdownNow()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (this::webView.isInitialized && webReady) {
            webView.evaluateJavascript("window.handleAndroidBack && window.handleAndroidBack()") { res ->
                if (res == null || !res.contains("handled")) {
                    main.post {
                        if (webView.canGoBack()) webView.goBack() else finish()
                    }
                }
            }
        } else {
            super.onBackPressed()
        }
    }

    private fun pushStateToWebView(force: Boolean = false) {
        if (!this::webView.isInitialized || !webReady) return
        if (isFinishing || isDestroyed || uiJsonExec.isShutdown) return
        if (!force && uiPushInFlight) return
        uiPushInFlight = true
        runCatching {
            uiJsonExec.execute {
                try {
                    val json = buildCockpitStateJson()
                    val h = json.hashCode()
                    if (!force && h == lastCockpitJsonHash) return@execute
                    lastCockpitJsonHash = h
                    val safeArg = AnchorJson.encode(json)
                        .replace("\u2028", "\\u2028")
                        .replace("\u2029", "\\u2029")
                    val js = "window.renderState && window.renderState($safeArg);"
                    main.post {
                        if (this::webView.isInitialized && webReady && !isDestroyed) {
                            webView.evaluateJavascript(js, null)
                        }
                    }
                } catch (t: Throwable) {
                    android.util.Log.e("FishAnchor", "pushStateToWebView failed", t)
                } finally {
                    uiPushInFlight = false
                }
            }
        }.onFailure {
            uiPushInFlight = false
        }
    }

    private fun buildCockpitStateJson(): String {
        val now = System.currentTimeMillis()
        val (hw, eval) = GeminiLiveProbe.resolveLiveEvaluationSync(this, AnchorA11yService.latestFrontPackage, now)
        val liveActive = hw.effectiveMicOrVoice || hw.effectiveScreenShare || hw.effectiveCamera || AnchorA11yService.latestGuidedVisionOverlay
        AnchorA11yService.latestLiveOnline = liveActive
        AnchorA11yService.latestLiveFrameworkState = eval.state
        AnchorA11yService.latestLiveYieldReason = eval.yieldReason

        val db = YumaoDb.get(this)
        val todayRealKey = YumaoDb.todayKey(now)
        val usage = db.summarizeDays(3).firstOrNull { it.day == todayRealKey }
        val (vTotal, _, _) = db.countTodayVerificationUnits()
        val camp = db.activeCampaign()
        val anchor12 = YumaoPrefs.pinnedFocusAnchor12(this)
            .ifBlank { camp.tomorrowFirstStep.take(12) }
            .ifBlank { "定好今日第1个12字动作" }

        val liveSecTotal = YumaoPrefs.todayLiveOnlineSec(this)
        val microEnd = YumaoPrefs.microBlockEndWallMs(this)
        val focusRemSec = if (microEnd > now) ((microEnd - now) / 1000L).toInt() else 0
        val dayPhase = GeminiLiveProbe.resolveCurrentDayPhase(this, now)

        val strikes = YumaoPrefs.liveManualCloseTimestamps(this).count { it >= now - 600_000L }
        val cdUntil = YumaoPrefs.liveCooldownUntilWallMs(this)
        val cdRem = if (cdUntil > now) ((cdUntil - now + 999L) / 1000L).toInt() else 0

        val studyMin = usage?.studyMin ?: 0
        val heroScore = (25 + (liveSecTotal / 120) + (vTotal * 14) + (studyMin / 4) - (strikes * 8)).coerceIn(18, 99)

        val harvestOrderJson = YumaoPrefs.lastHarvestedOrderJson(this)
        val harvestOrder = GeminiBridgeParser.decodeDispatchOrder(harvestOrderJson)
            ?: AnchorA11yService.pendingHarvestedOrder
        val harvestRaw = YumaoPrefs.lastHarvestedRawText(this)
        val harvestChars = YumaoPrefs.lastHarvestedCharCount(this)
        val harvestAt = YumaoPrefs.lastHarvestedAtWallMs(this)
        val hasHarvest = (harvestRaw.isNotBlank() || harvestOrder != null) &&
            (harvestAt == 0L || (now - harvestAt) <= 12 * 3_600_000L)
        val timeFmt = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = TimeZone.getTimeZone("Asia/Shanghai") }
        val harvestOrderSummary = if (harvestOrder != null) {
            buildString {
                append("模式=").append(harvestOrder.mode)
                if (harvestOrder.focusAnchor12.isNotBlank()) append(" | 焦点=").append(harvestOrder.focusAnchor12)
                if (harvestOrder.allowAppQuery.isNotBlank()) append(" | 放行=").append(harvestOrder.allowAppQuery).append(":").append(harvestOrder.allowMinutes).append("m")
                if (harvestOrder.pullbackAfterMin > 0) append(" | 拉回=").append(harvestOrder.pullbackAfterMin).append("m")
                if (harvestOrder.challengeCode.isNotBlank()) append(" | 码=").append(harvestOrder.challengeCode)
            }
        } else ""

        val frags = db.listMemories(kindFilter = "fragment", limit = 16)
            .filter { !it.resolved && ArchiveLogFormatter.isPureUserFragment(it.title, it.kind) }
            .map { linkedMapOf("id" to it.id, "title" to it.title, "content" to it.content) }

        val todayKeyStr = YumaoDb.todayKey(now)
        val dailyTargetSlots = YumaoPrefs.dailyTargetSlots(this)
        val slotsPerPass = YumaoPrefs.slotsPerWithdrawPass(this)
        val bankBal = YumaoPrefs.breakBankBalanceMin(this)
        val vaultVerdict = LegoBlockSchedulerEngine.evaluateFlexibleSlotVaultGate(
            verifiedSlotsToday = vTotal,
            dailyTargetSlots = dailyTargetSlots,
            slotsPerPass = slotsPerPass,
            withdrawsUsedToday = YumaoPrefs.todayWithdrawPassesUsed(this, todayKeyStr),
            bankBalanceMin = bankBal,
        )

        val todaySlices = db.listPlanSlices(todayKeyStr).map { sl ->
            linkedMapOf(
                "id" to sl.id,
                "title" to sl.title,
                "durationMin" to sl.durationMin,
                "status" to sl.status,
                "workProfileCode" to sl.workProfileCode,
            )
        }

        val allBricks = (LegoBlockSchedulerEngine.DEFAULT_BRICKS + YumaoPrefs.customActionBricks(this)).map { b ->
            linkedMapOf(
                "id" to b.id,
                "categoryCode" to b.categoryCode,
                "categoryLabel" to b.categoryLabel,
                "title" to b.title,
                "slotsCount" to b.slotsCount,
                "totalMinutes" to b.totalMinutes,
                "proofHint" to b.proofHint,
            )
        }

        val recent7dSlots = db.countRecentVerifiedSlots(days = 7)
        val rawTracks = YumaoPrefs.longHorizonTracks(this)
        val serializedTracks = rawTracks.map { t ->
            val fc = MultiHorizonDagEngine.forecastTrack(t, recent7dSlots, todayKeyStr)
            linkedMapOf(
                "id" to t.id,
                "title" to t.title,
                "kind" to t.kind,
                "totalTargetSlots" to t.totalTargetSlots,
                "completedSlots" to t.completedSlots,
                "progressPct" to t.progressPct,
                "deadlineDate" to t.deadlineDate,
                "hillPos" to t.hillPos,
                "hillZoneLabel" to t.hillZoneLabel,
                "lastBreakpoint10s" to t.lastBreakpoint10s,
                "bottleneckNote" to t.bottleneckNote,
                "active" to t.active,
                "readyMilestoneTitle" to (t.currentReadyMilestone()?.title ?: ""),
                "milestones" to t.milestones.map { m ->
                    linkedMapOf(
                        "id" to m.id,
                        "title" to m.title,
                        "targetSlots" to m.targetSlots,
                        "completedSlots" to m.completedSlots,
                        "status" to m.status,
                    )
                },
                "forecast" to linkedMapOf(
                    "statusCode" to fc.statusCode,
                    "statusLabel" to fc.statusLabel,
                    "summaryLine" to fc.summaryLine,
                    "predictedFinishDate" to fc.predictedFinishDate,
                ),
            )
        }

        val yearVisions = YumaoPrefs.yearVisionGoals(this).map { g ->
            linkedMapOf(
                "id" to g.id,
                "year" to g.year,
                "title" to g.title,
                "annualTargetSlots" to g.annualTargetSlots,
                "note" to g.note,
            )
        }
        val primaryAnnualTarget = YumaoPrefs.yearVisionGoals(this).firstOrNull()?.annualTargetSlots ?: 1800
        val slotsByDayMap = db.countVerifiedSlotsByDay(400)
        val calSummary = MultiHorizonDagEngine.buildMonthlyAndHeatmapSummary(
            yearStr = todayKeyStr.take(4),
            todayDateStr = todayKeyStr,
            slotsByDay = slotsByDayMap,
            annualTargetSlots = primaryAnnualTarget,
        )
        val floorDaysSet = db.listFloorKeptDays(90)
        val githubGrid12w = MultiHorizonDagEngine.buildGitHubContributionGrid(
            dailySlotCounts = slotsByDayMap,
            todayDateStr = todayKeyStr,
            weeks = 12,
            floorKeptDays = floorDaysSet,
        )
        val todayLocal = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HierarchicalHorizonEngine.parseDayOrToday(todayKeyStr)
        val curMonthKey = selectedHorizonMonth.ifBlank { todayKeyStr.take(7) }
        val curWeekKey = selectedHorizonWeek.ifBlank {
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HierarchicalHorizonEngine.isoWeekKey(todayLocal)
        }
        val curDayKey = selectedHorizonDay.ifBlank { todayKeyStr }
        val quarterGoalsList = YumaoPrefs.quarterGoals(this)
        val allWeekPlansMap = YumaoPrefs.allWeekPlans(this)
        val allDayJournalsMap = YumaoPrefs.allDayJournals(this)
        val yearVm = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HierarchicalHorizonEngine.buildYearViewModel(
            year = todayLocal.year,
            yearVisionGoals = YumaoPrefs.yearVisionGoals(this).map { it.title },
            quarterGoals = quarterGoalsList,
            dailySlotCounts = slotsByDayMap,
            dailyTargetSlots = dailyTargetSlots,
            activeTracksCount = rawTracks.count { it.active },
        )
        val monthVm = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HierarchicalHorizonEngine.buildMonthViewModel(
            monthKey = curMonthKey,
            today = todayLocal,
            dailySlotCounts = slotsByDayMap,
            dailyTargetSlots = dailyTargetSlots,
            weekPlans = allWeekPlansMap,
            dayJournals = allDayJournalsMap,
        )
        val weekVm = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HierarchicalHorizonEngine.buildWeekViewModel(
            weekKey = curWeekKey,
            today = todayLocal,
            dailySlotCounts = slotsByDayMap,
            dailyTargetSlots = dailyTargetSlots,
            record = allWeekPlansMap[curWeekKey],
        )
        val daySummary = db.summarizeDays(30).firstOrNull { it.day == curDayKey }
        val dayJournal = allDayJournalsMap[curDayKey] ?: io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayJournalNote(curDayKey)
        val sanctuaryModeNow = YumaoPrefs.sanctuaryMode(this)
        val dsKeySet = YumaoPrefs.apiKey(this).isNotBlank()
        val lastVerWall = db.lastVerificationWallMs()
        val freshRecentImg = ScreenshotHandoffHelper.hasFreshImageQuick(this)
        val offSinceMs = AnchorA11yService.latestOfflineSinceWallMs
        val realOfflineSec = if (!liveActive && offSinceMs > 0L && now >= offSinceMs) {
            ((now - offSinceMs) / 1000L).toInt().coerceIn(0, 3600)
        } else {
            0
        }
        val liveGrace = YumaoPrefs.liveGateGraceSec(this)
        val kineticsSnap = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.KineticTelemetryCalculator.compute(
            liveOnline = liveActive,
            lastHeartbeatWallMs = YumaoPrefs.lastLiveHeartbeatWallMs(this),
            offlineSec = realOfflineSec,
            liveGraceSec = liveGrace,
            verifiedSlotsToday = vTotal,
            dailyTargetSlots = dailyTargetSlots,
            breakBankMin = bankBal,
            latchTimeWallOk = lastVerWall <= 0L || (now - lastVerWall) >= 9 * 60_000L,
            latchFreshPicOk = freshRecentImg,
            latchDeepSeekReady = dsKeySet,
            studyMin = studyMin,
            aiMin = usage?.aiMin ?: 0,
            greyMin = usage?.effectiveGreyZoneMin ?: 0,
            entMin = usage?.entertainmentMin ?: 0,
            nowMs = now,
        )
        val textQuotaRatio = YumaoPrefs.geminiLiveToTextRatio(this)
        val textQuotaGuardOn = YumaoPrefs.geminiTextQuotaGuardEnabled(this)
        val textQuota = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveCompanionEngine.evaluateTextModeGate(
            todayLiveSec = liveSecTotal,
            todayGeminiTextUsedSec = YumaoPrefs.todayGeminiTextUsedSec(this),
            verifiedSlotsToday = vTotal,
            ratioLiveToText = textQuotaRatio,
            enabled = textQuotaGuardOn,
        )
        val hStudy = usage?.hourlyStudyMin ?: List(24) { 0 }
        val hAi = usage?.hourlyAiMin ?: List(24) { 0 }
        val hGrey = usage?.hourlyGreyMin ?: List(24) { 0 }
        val hEnt = usage?.hourlyEntMin ?: List(24) { 0 }
        val hTotal = usage?.hourlyTotalMin ?: List(24) { 0 }
        val hourly24h = (0..23).map { hr ->
            val stCombined = hStudy.getOrElse(hr) { 0 }
            val ai = hAi.getOrElse(hr) { 0 }
            val st = (stCombined - ai).coerceAtLeast(0)
            val gr = hGrey.getOrElse(hr) { 0 }
            val en = hEnt.getOrElse(hr) { 0 }
            val rawTot = hTotal.getOrElse(hr) { 0 }
            val tot = maxOf(rawTot, st + ai + gr + en)
            val rem = (tot - st - ai - gr - en).coerceAtLeast(0)
            linkedMapOf(
                "h" to hr,
                "study" to st,
                "ai" to ai,
                "grey" to gr,
                "ent" to en,
                "other" to rem,
                "total" to tot,
            )
        }
        val todayTopApps = usage?.topApps?.take(8)?.map { appRow ->
            linkedMapOf(
                "pkg" to appRow.pkg,
                "label" to appRow.appLabel,
                "min" to appRow.foregroundMin,
                "bucket" to appRow.bucket.label,
            )
        }.orEmpty()
        val compiledBundle = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DeepSeekCounselEngine.decodeCompiledHarvest(
            YumaoPrefs.lastCompiledHarvestJson(this),
        )
        val circuitOpenUntil = YumaoPrefs.apiCircuitOpenUntilWallMs(this)
        val circuitRem = if (circuitOpenUntil > now && YumaoPrefs.apiConsecutiveFailCount(this) >= io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DeepSeekBudgetGuard.CIRCUIT_BREAKER_FAILS) {
            ((circuitOpenUntil - now + 999L) / 1000L).toInt()
        } else 0
        val milliCostToday = YumaoPrefs.apiDailyEstMilliCny(this, todayKeyStr)
        val calMap = linkedMapOf(
            "year" to calSummary.year,
            "yearDoneSlots" to calSummary.yearDoneSlots,
            "annualTargetSlots" to calSummary.annualTargetSlots,
            "yearProgressPct" to calSummary.yearProgressPct,
            "monthlySlots" to calSummary.monthlySlots,
            "recent28dCells" to calSummary.recent28dCells.map { (d, lvl) -> linkedMapOf("day" to d, "level" to lvl) },
            "recent28dSlots" to calSummary.recent28dSlots,
            "githubHeatmap12w" to githubGrid12w.map { c ->
                linkedMapOf("day" to c.dayKey, "slots" to c.slots, "level" to c.level)
            },
        )

        val real72h = db.listOpenRealTasks(10).map { rt ->
            linkedMapOf(
                "id" to rt.id,
                "title" to rt.title,
                "firstStep" to rt.firstStep,
                "dueLabel" to rt.dueLabel,
            )
        }

        val rows7d = db.listDispatchLogs(limit = 160, days = 7)
        val rowsToday = rows7d.filter { it.day == todayKeyStr }
        fun serializeFolded(list: List<io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchLogRow>) =
            ArchiveLogFormatter.groupAndFoldByDay(list).map { grp ->
                linkedMapOf(
                    "day" to grp.day,
                    "summaryHeader" to grp.summaryHeader,
                    "items" to grp.items.map { itRow ->
                        linkedMapOf(
                            "timeHhmm" to itRow.timeHhmm,
                            "categoryCode" to itRow.categoryCode,
                            "badgeLabel" to itRow.badgeLabel,
                            "badgeTone" to itRow.badgeTone,
                            "title" to itRow.title,
                            "detail" to itRow.detail,
                        )
                    },
                )
            }

        val activeCh = YumaoPrefs.activeChallengeState(this)
        val chMap = if (activeCh != null) {
            linkedMapOf(
                "code" to activeCh.code,
                "tainted" to (activeCh.status == ChallengeCodeStatus.TAINTED),
            )
        } else null

        val activePassUntil = YumaoPrefs.tempUnfreezeUntilWallMs(this)
        val activePassInfo = if (activePassUntil > now) {
            val remM = ((activePassUntil - now + 59_999L) / 60_000L).toInt()
            "${YumaoPrefs.activeBreakLabel(this).ifBlank { "放风通行证" }} (余 ${remM}m)"
        } else ""

        val pendingTierUntil = YumaoPrefs.pendingTierCooldownUntilWallMs(this)
        val pendingTierRem = if (pendingTierUntil > now) ((pendingTierUntil - now + 999L) / 1000L).toInt() else 0

        val blacklistAppsMeta = YumaoPrefs.blacklistPackages(this).take(14).map { pkg ->
            linkedMapOf("pkg" to pkg, "label" to resolveAppLabel(pkg))
        }
        val portalQuizItem = portalQuiz ?: runCatching { db.pickNextQuizQuestion(emptySet()) }.getOrNull().also { portalQuiz = it }
        val portalCorrectIdx = ((portalQuizItem?.answer?.trim()?.uppercase()?.firstOrNull() ?: 'A') - 'A')
            .coerceIn(0, ((portalQuizItem?.options?.size ?: 1) - 1).coerceAtLeast(0))
        val curTodaySlices = db.listTodaySlices(todayKeyStr)
        val curOpenSlices = curTodaySlices.filter { it.status != "done" }
        val primaryActiveTrack = rawTracks.firstOrNull { it.active } ?: rawTracks.firstOrNull()
        val shouldRecordPortalExposure = portalForceCardCode.isNotEmpty() || portalCurrentCard == null
        val targetKindCode = portalForceCardCode.ifBlank { portalCurrentCard?.kind?.code.orEmpty() }
        val portalWarmupCase = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CognitiveWarmupEngine.pickDailyWarmup(todayKeyStr)
        val warmupDoneToday = YumaoPrefs.lastWarmupDoneDay(this) == todayKeyStr
        val portalCard = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryWheelEngine.pickNextSpotlightCard(
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryWheelContext(
                focusAnchor12 = anchor12,
                activeTrackTitle = primaryActiveTrack?.title.orEmpty(),
                currentSliceTitle = curOpenSlices.firstOrNull()?.title.orEmpty(),
                liveConnected = liveActive,
                escalationStage = YumaoPrefs.escalationStage(this),
                todayCompletedSlices = vTotal,
                dailyTargetSlots = dailyTargetSlots,
                breakBankMin = bankBal,
                openFragmentCount = frags.size,
                quizQuestionTitle = portalQuizItem?.stem.orEmpty(),
                quizChoices = portalQuizItem?.options.orEmpty(),
                quizCorrectIndex = portalCorrectIdx,
                quizExplain = portalQuizItem?.analysis.orEmpty(),
                recentCardCodes = YumaoPrefs.recentSanctuaryCardCodes(this),
                seed = portalSeed,
                openSliceCount = curOpenSlices.size,
                weekOneThing = weekVm.focusOneThing,
                todayPlanNote = weekVm.days.firstOrNull { it.dayKey == todayKeyStr }?.planNote.orEmpty(),
                breakpoint10s = primaryActiveTrack?.lastBreakpoint10s.orEmpty(),
                urgentRealTaskCount = real72h.size,
                urgentRealTaskTitle = real72h.firstOrNull()?.get("title").orEmpty(),
                studyMin = studyMin,
                aiMin = usage?.aiMin ?: 0,
                greyMin = usage?.effectiveGreyZoneMin ?: 0,
                entMin = usage?.entertainmentMin ?: 0,
                hasPendingHarvestOrCompiled = hasHarvest || compiledBundle != null,
                pendingHarvestSummary = compiledBundle?.summary ?: harvestOrderSummary.ifBlank { harvestRaw.take(48) },
                todayEnergyScore = dayJournal.energyScore,
                todayJournalSummary = dayJournal.summaryLine,
                forceKindCode = targetKindCode,
                warmupCase = portalWarmupCase,
                warmupDoneToday = warmupDoneToday,
            ),
        )
        if (shouldRecordPortalExposure) {
            TelemetryBlackbox.recordEvent(this, "sanctuary_expose_${portalCard.kind.code}")
        }
        portalForceCardCode = ""
        portalCurrentCard = portalCard

        val todayVerifiedFeed = db.listVerificationUnits(1, 16)
            .filter { it.day == todayKeyStr }
            .map { v ->
                linkedMapOf(
                    "time" to timeFmt.format(Date(v.createdAt)),
                    "note" to v.noteText,
                    "mins" to v.unitMinutes,
                )
            }

        val (telEventsToday, telCrashesToday) = TelemetryBlackbox.getTodayQuickSummarySync(this)
        val telToken = YumaoPrefs.telemetryGithubToken(this)
        val bjCal = java.util.Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = now }
        val logicalDayKey = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayLifecycleEngine.logicalDayKey(now)
        val eveningBreakVerdict = LegoBlockSchedulerEngine.evaluateEveningGuiltFreeWindow(
            verifiedSlotsToday = vTotal,
            hourOfDay = bjCal.get(java.util.Calendar.HOUR_OF_DAY),
            minuteOfHour = bjCal.get(java.util.Calendar.MINUTE),
            targetSlots = YumaoPrefs.eveningGuiltFreeTargetSlots(this),
            alreadyClaimedToday = YumaoPrefs.eveningGuiltFreeClaimedDay(this) == logicalDayKey,
        )
        val tsCfg = YumaoPrefs.tailscaleBridgeConfig(this)
        val pcSnap = YumaoPrefs.lastPcActivitySnapshot(this)
        val pmSys = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batteryIgnored = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching { pmSys?.isIgnoringBatteryOptimizations(packageName) == true }.getOrDefault(false)
        } else {
            true
        }
        val exactAlarmReady = RefreezeAlarmReceiver.canScheduleExactAlarms(this)
        val guardianAlive = AnchorGuardianService.isRunning()
        val a11yAliveNow = (AnchorA11yService.instance != null)
        val offlineHealReady = A11ySelfHealer.hasOfflineSecureWritePermission(this)
        val lastSyncMs = YumaoPrefs.lastBridgeSyncWallMs(this)
        val sseLiveOrRecent = TailscaleBridgeClient.isSseConnected() ||
            (lastSyncMs > 0L && (now - lastSyncMs) < 15 * 60_000L)
        val stabilityReport = StabilityHealthEngine.evaluate(
            StabilityCheckInput(
                batteryOptimizationIgnored = batteryIgnored,
                exactAlarmGranted = exactAlarmReady,
                guardianServiceRunning = guardianAlive,
                a11yAlive = a11yAliveNow,
                a11yOfflineSelfHealReady = offlineHealReady,
                sseOrRecentPcSyncOk = sseLiveOrRecent,
            ),
        )
        val gymDoneToday = YumaoPrefs.todayThinkingGymDoneCount(this, todayKeyStr)
        val floorStatus = AvoidanceFlexAndChiefOfStaffEngine.evaluateDailyFloor(gymDoneToday, vTotal)
        var floorStreakDays = 0
        var streakCursor = if (todayKeyStr in floorDaysSet) todayLocal else todayLocal.minusDays(1)
        while (streakCursor.toString() in floorDaysSet && floorStreakDays < 90) {
            floorStreakDays++
            streakCursor = streakCursor.minusDays(1)
        }
        val activeTierObj = ThinkingTier.fromCode(YumaoPrefs.currentThinkingTierCode(this))
        val fsrsSummary = db.countFsrsAssetsSummary()
        val gymStats7d = db.getThinkingStatsSummary(7)
        val evoSnap = AvoidanceFlexAndChiefOfStaffEngine.buildEvolutionSnapshot(
            floorStatus = floorStatus,
            streakDays = floorStreakDays,
            thinkingTierCode = activeTierObj.code,
            totalGymSessions = gymStats7d.first,
            independentGymPasses = gymStats7d.second,
            ifThenRuleCount = fsrsSummary.third,
            fsrsMasteredCount = (fsrsSummary.first - fsrsSummary.second).coerceAtLeast(0),
            dueReviewCount = fsrsSummary.second,
            flexUsedToday = YumaoPrefs.todayFlexUsedCount(this, todayKeyStr),
            consecutiveZeroFloorDays = db.countConsecutiveZeroFloorDays(todayKeyStr),
        )
        val maintChallenge = YumaoPrefs.activeMaintenanceChallenge24(this).ifBlank {
            ProofOfThoughtVerifierEngine.generateMaintenanceChallenge24(now).also {
                YumaoPrefs.setActiveMaintenanceChallenge24(this, it)
            }
        }
        val delayedAt = YumaoPrefs.pendingDelayedUnlockWallMs(this)
        val skillMap = YumaoPrefs.skillMasteryStatsMap(this)
        val skillItems = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ThinkingGymEngine.buildSkillMasteryList(skillMap)
        val weakestSkill = skillItems.minByOrNull { it.independentPasses * 10 + it.totalAttempts }
        val curfewPolicy = YumaoPrefs.nightCurfewPolicy(this).normalized()
        val curfewStage = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine.resolveStage(
            bjCal.get(java.util.Calendar.HOUR_OF_DAY),
            bjCal.get(java.util.Calendar.MINUTE),
            curfewPolicy,
        )
        val psSnapV263 = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PersonalStateSnapshot(
            activeTrack = primaryActiveTrack?.title?.ifBlank { "考编 / 求职" } ?: "考编 / 求职",
            stageGoal = primaryActiveTrack?.currentReadyMilestone()?.title?.ifBlank { weekVm.focusOneThing }?.ifBlank { "稳步推进主线" } ?: "稳步推进主线",
            currentTask = curOpenSlices.firstOrNull()?.title?.ifBlank { anchor12 } ?: anchor12,
            breakpoint10s = primaryActiveTrack?.lastBreakpoint10s?.ifBlank { "先翻开手头第 1 页做第 1 题" } ?: "先翻开手头第 1 页做第 1 题",
            energyScore = dayJournal.energyScore,
            currentMode = if (focusRemSec > 0) "专注推进" else "待命起步",
            recentWeakness = weakestSkill?.let { "${it.skill.code} ${it.skill.shortLabel}" } ?: "S1 基准率与反事实",
            nextRecall = if (fsrsSummary.second > 0) "今日 ${fsrsSummary.second} 条 FSRS 到期复测" else "暂无到期复测",
        )
        val psRecV263 = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PersonalStateSchedulerEngine.computeRecommendation(
            state = psSnapV263,
            openSlicesCount = curOpenSlices.size,
            pendingVerify = YumaoPrefs.pendingVerifyRequired(this),
            dueFsrsCount = fsrsSummary.second,
            curfewStage = curfewStage,
            weakestSkill = weakestSkill?.skill ?: io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CognitiveSkillCode.S4_FIRST_PRINCIPLES,
        )
        val state = linkedMapOf<String, Any?>(
            "thinkingGraphCounts" to YumaoPrefs.todayThinkingGraphCounts(this, todayKeyStr),
            "headsetCoachEnabled" to YumaoPrefs.headsetPrivateCoachEnabled(this),
            "personalStateV263" to linkedMapOf(
                "state8" to psSnapV263.toMap(),
                "recommendation" to psRecV263.toMap(),
            ),
            "nightCurfew" to linkedMapOf(
                "enabled" to curfewPolicy.enabled,
                "stage" to curfewStage.code,
                "stageLabel" to curfewStage.label,
                "windDownTime" to curfewPolicy.formatMinuteOfDay(curfewPolicy.windDownStartMinuteOfDay),
                "hardLockTime" to curfewPolicy.formatMinuteOfDay(curfewPolicy.hardLockStartMinuteOfDay),
                "wakeTime" to curfewPolicy.formatMinuteOfDay(curfewPolicy.wakeEndMinuteOfDay),
                "lockWeChat" to curfewPolicy.lockWeChatInHardCurfew,
                "canModifyNow" to curfewPolicy.canModifyPolicyNow(
                    bjCal.get(java.util.Calendar.HOUR_OF_DAY),
                    YumaoPrefs.isMaintenanceWindowActive(this, now),
                ),
            ),
            "budgetSnapshot" to linkedMapOf(
                "trialPauseUsed" to YumaoPrefs.todayTrialPauseCount(this, todayKeyStr),
                "trialPauseMax" to io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine.MAX_TRIAL_PAUSES_PER_DAY,
                "tier2PassUsed" to YumaoPrefs.todayTier2PassCount(this, todayKeyStr),
                "tier2PassMax" to io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine.MAX_TIER2_FREE_PASSES_PER_DAY,
            ),
            "skillMasterySummary" to linkedMapOf(
                "weakestLabel" to (weakestSkill?.let { "${it.skill.code} ${it.skill.shortLabel}" } ?: "S1 基准率与反事实"),
                "items" to skillItems.map { sk ->
                    linkedMapOf(
                        "code" to sk.skill.code,
                        "shortLabel" to sk.skill.shortLabel,
                        "total" to sk.totalAttempts,
                        "independent" to sk.independentPasses,
                        "levelLabel" to sk.levelLabel,
                    )
                },
            ),
            "persistedJobScheduled" to YumaoKeepAliveJobService.isScheduled(this),
            "proactiveRhythmEnabled" to YumaoPrefs.proactiveRhythmEnabled(this),
            "todayProactiveRhythmCount" to YumaoPrefs.todayProactiveRhythmCount(this, todayKeyStr),
            "evolutionSnapshot" to linkedMapOf(
                "floorKept" to evoSnap.floorKept,
                "floorHeadline" to floorStatus.headline,
                "streakDays" to evoSnap.streakDays,
                "thinkingTierCode" to evoSnap.thinkingTierCode,
                "tierLabel" to activeTierObj.label,
                "independentPassRatePct" to evoSnap.independentPassRatePct,
                "ifThenRuleCount" to evoSnap.ifThenRuleCount,
                "fsrsMasteredCount" to evoSnap.fsrsMasteredCount,
                "dueReviewCount" to evoSnap.dueReviewCount,
                "flexRemainingToday" to evoSnap.flexRemainingToday,
                "consecutiveZeroFloorDays" to evoSnap.consecutiveZeroFloorDays,
                "softwareCeilingAlert" to evoSnap.softwareCeilingAlert,
            ),
            "antiTamper" to linkedMapOf(
                "deviceAdminActive" to YumaoDeviceAdminReceiver.isAdminActive(this),
                "maintenanceWindowActive" to YumaoPrefs.isMaintenanceWindowActive(this, now),
                "maintenanceRemainingMin" to ((YumaoPrefs.maintenanceWindowUntilWallMs(this) - now).coerceAtLeast(0L) / 60_000L).toInt(),
                "delayedUnlockScheduled" to (delayedAt > now),
                "challenge24" to maintChallenge,
            ),
            "simpleFlowMode" to YumaoPrefs.simpleFlowModeEnabled(this),
            "bjHour" to bjCal.get(java.util.Calendar.HOUR_OF_DAY),
            "pendingVerifyRequired" to YumaoPrefs.pendingVerifyRequired(this),
            "warmupDoneToday" to warmupDoneToday,
            "eveningBreak" to linkedMapOf(
                "canClaim" to eveningBreakVerdict.canClaim,
                "claimedToday" to eveningBreakVerdict.claimedToday,
                "verifiedSlots" to eveningBreakVerdict.verifiedSlots,
                "targetSlots" to eveningBreakVerdict.targetSlots,
                "grantMinutes" to eveningBreakVerdict.grantMinutes,
                "badge" to eveningBreakVerdict.badge,
                "reason" to eveningBreakVerdict.reason,
            ),
            "pcBridge" to linkedMapOf(
                "host" to tsCfg.host,
                "bridgePort" to tsCfg.obsidianBridgePort,
                "deepTutorWebPort" to tsCfg.deepTutorWebPort,
                "tokenSet" to tsCfg.authToken.isNotBlank(),
                "autoSync" to tsCfg.autoSyncEnabled,
                "deepTutorOnline" to YumaoPrefs.lastDeepTutorOnline(this),
                "lastSyncStatus" to YumaoPrefs.lastBridgeSyncStatus(this),
                "pcWorkMin" to (pcSnap?.workMinutes?.toInt() ?: 0),
                "pcEntMin" to (pcSnap?.entertainmentMinutes?.toInt() ?: 0),
                "pcActiveApp" to (pcSnap?.activeApp.orEmpty()),
                "dashboardUrl" to TailscaleBridgeProtocol.pcDashboardUrl(tsCfg),
                "unifiedBankSynced" to (YumaoPrefs.unifiedBankSyncedWallMs(this) > 0L),
                "syncedRestDayActive" to YumaoPrefs.isSyncedRestDayActiveToday(this, now),
                "pcQuizTotal" to YumaoPrefs.lastKnownPcQuizTotal(this),
                "pcWarmupDone" to YumaoPrefs.lastPcWarmupDoneToday(this, todayKeyStr),
            ),
            "telemetry" to linkedMapOf(
                "enabled" to YumaoPrefs.telemetryAutoPushEnabled(this),
                "repo" to YumaoPrefs.telemetryGithubRepo(this),
                "tokenConfigured" to telToken.isNotBlank(),
                "tokenMask" to io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TelemetryBlackboxEngine.maskToken(telToken),
                "lastPushStatus" to YumaoPrefs.lastTelemetryPushStatus(this),
                "todayEventsCount" to telEventsToday,
                "todayCrashesCount" to telCrashesToday,
            ),
            "desktopReclaimEnabled" to YumaoPrefs.desktopReclaimEnabled(this),
            "progressiveFrictionEnabled" to YumaoPrefs.progressiveFrictionEnabled(this),
            "frictionBaseTapCount" to YumaoPrefs.frictionBaseTapCount(this),
            "sanctuaryLauncherEnabled" to YumaoPrefs.sanctuaryLauncherAliasEnabled(this),
            "acousticBridgeEnabled" to YumaoPrefs.acousticBridgeEnabled(this),
            "acousticIndoorOnly" to YumaoPrefs.acousticIndoorOnly(this),
            "usageStatsGranted" to UsageStatsCollector.hasUsageStatsAccess(this),
            "activeChallengeTainted" to (activeCh?.status == ChallengeCodeStatus.TAINTED),
            "challengeOffenderPkg" to (activeCh?.taintOffenderPkg.orEmpty()),
            "quizBankCount" to db.quizBankCount(),
            "todayVerifiedFeed" to todayVerifiedFeed,
            "geminiSkills" to io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiSkillKind.entries.map {
                linkedMapOf("code" to it.code, "title" to it.title, "badge" to it.badge, "summary" to it.summary)
            },
            "capsuleEnabled" to YumaoPrefs.floatingCapsuleEnabled(this),
            "blacklistApps" to blacklistAppsMeta,
            "hourly24h" to hourly24h,
            "todayTopApps" to todayTopApps,
            "liveTextQuota" to linkedMapOf(
                "enabled" to textQuotaGuardOn,
                "ratio" to textQuotaRatio,
                "liveMin" to (textQuota.todayLiveSec / 60),
                "earnedMin" to (textQuota.earnedTextSec / 60),
                "usedMin" to (textQuota.todayGeminiTextUsedSec / 60),
                "remainingMin" to (textQuota.remainingTextSec / 60),
                "blocked" to textQuota.blocked,
            ),
            "schedulerGovernor" to run {
                val lastFire = YumaoPrefs.lastGlobalProactiveWallMs(this)
                val gapMs = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GlobalDispatchGovernorEngine.DEFAULT_MIN_GAP_MIN * 60_000L
                val cdRem = if (lastFire > 0L && now >= lastFire && (now - lastFire) < gapMs) {
                    ((gapMs - (now - lastFire) + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
                } else 0
                val mutedUntil = YumaoPrefs.globalSchedulerMutedUntilWallMs(this)
                val muteRem = if (mutedUntil > now) ((mutedUntil - now + 59_999L) / 60_000L).toInt().coerceAtLeast(1) else 0
                linkedMapOf(
                    "todayCount" to YumaoPrefs.todayGlobalProactiveCount(this, todayKeyStr),
                    "dailyCap" to io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GlobalDispatchGovernorEngine.DEFAULT_DAILY_CAP,
                    "cooldownRemMin" to cdRem,
                    "mutedRemMin" to muteRem,
                    "lastSource" to YumaoPrefs.lastGlobalProactiveSource(this),
                    "lastSummary" to YumaoPrefs.lastGlobalProactiveSummary(this),
                )
            },
            "verificationTracks" to YumaoPrefs.todayVerificationTrackCounts(this, todayKeyStr),
            "mediaPermissionState" to ScreenshotHandoffHelper.checkMediaReadAccess(this).code,
            "runtimeAnomalies" to buildList {
                val mediaAcc = ScreenshotHandoffHelper.checkMediaReadAccess(this@MainActivity)
                if (mediaAcc != io.github.ccch1mneyyy.dsh_app.fish.anchor.service.MediaReadAccess.FULL) {
                    add(
                        linkedMapOf(
                            "code" to "media_${mediaAcc.code}",
                            "label" to if (mediaAcc == io.github.ccch1mneyyy.dsh_app.fish.anchor.service.MediaReadAccess.PARTIAL) "截图仅部分允许" else "相册权限未开",
                            "act" to "requestMediaPerm",
                            "btn" to "一键补全",
                        ),
                    )
                }
                if (!AnchorA11yService.watchdogAlive) {
                    add(linkedMapOf("code" to "a11y_down", "label" to "无障碍守卫离线", "act" to "restartA11yNow", "btn" to "软重启"))
                }
                if (textQuota.blocked) {
                    add(linkedMapOf("code" to "gemini_text_cap", "label" to "Gemini纯打字配额已满(Live照常可用)", "act" to "openGeminiLiveHome", "btn" to "切Live"))
                }
                if (!dsKeySet && (now - YumaoPrefs.lastBridgeSyncWallMs(this@MainActivity)) !in 0L..300_000L) {
                    add(linkedMapOf("code" to "referee_offline", "label" to "PC与API冷裁判均离线(仅走本机)", "act" to "openAiCoachStudio", "btn" to "去配Key"))
                }
            },
            "sanctuaryPortal" to linkedMapOf(
                "card" to linkedMapOf(
                    "kind" to portalCard.kind.code,
                    "badge" to portalCard.kind.badge,
                    "colorHex" to portalCard.kind.colorHex,
                    "title" to portalCard.title,
                    "subtitle" to portalCard.subtitle,
                    "primaryActionLabel" to portalCard.primaryActionLabel,
                    "suggestedMinutes" to portalCard.suggestedMinutes,
                    "quizChoices" to portalCard.quizChoices,
                    "quizCorrectIndex" to portalCard.quizCorrectIndex,
                    "quizExplain" to portalCard.quizExplain,
                ),
                "moduleKinds" to io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryCardKind.entries.map {
                    linkedMapOf("code" to it.code, "label" to it.badge, "group" to it.groupCode)
                },
                "warmupCase" to linkedMapOf(
                    "id" to portalWarmupCase.id,
                    "domainBadge" to portalWarmupCase.domainBadge,
                    "scenario" to portalWarmupCase.scenario,
                    "question" to portalWarmupCase.question,
                    "choices" to portalWarmupCase.choices,
                    "correctIndex" to portalWarmupCase.correctIndex,
                    "causalPrompt" to portalWarmupCase.causalPrompt,
                ),
                "weekOneThing" to weekVm.focusOneThing,
                "todayPlanNote" to weekVm.days.firstOrNull { it.dayKey == todayKeyStr }?.planNote.orEmpty(),
                "breakpoint10s" to primaryActiveTrack?.lastBreakpoint10s.orEmpty(),
                "energyScore" to dayJournal.energyScore,
                "summaryLine" to dayJournal.summaryLine,
                "tomorrowFirst10s" to YumaoPrefs.lastTomorrowFirst10s(this),
            ),
            "heroScore" to heroScore,
            "currentPlan" to linkedMapOf(
                "today" to todayKeyStr,
                "week" to allWeekPlansMap[io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HierarchicalHorizonEngine.isoWeekKey(todayLocal)]?.focusOneThing.orEmpty(),
                "todayNote" to allWeekPlansMap[io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HierarchicalHorizonEngine.isoWeekKey(todayLocal)]?.dayNotes?.get(todayKeyStr).orEmpty(),
                "focus" to allDayJournalsMap[todayKeyStr]?.focusLine.orEmpty(),
                "energy" to (allDayJournalsMap[todayKeyStr]?.energyScore ?: 3),
                "trackId" to YumaoPrefs.activeHorizonTrackId(this),
                "sliceId" to YumaoPrefs.activeFocusSliceId(this),
                "rest" to (YumaoPrefs.isSyncedRestDayActiveToday(this) && !YumaoPrefs.isSyncedRestDayPausedToday(this)),
                "quarter" to quarterGoalsList.firstOrNull { !it.done && it.quarter == ((todayLocal.monthValue - 1) / 3 + 1) }?.title.orEmpty(),
            ),
            "anchor12" to anchor12,
            "dayPhaseLabel" to dayPhase.label,
            "liveOnline" to liveActive,
            "liveStateLabel" to eval.state.label,
            "liveYieldReason" to (hw.liveTruthReason.ifBlank { eval.yieldReason }),
            "liveTotalMin" to (liveSecTotal / 60),
            "liveTimerText" to "%02d:%02d".format(liveSecTotal / 60, liveSecTotal % 60),
            "activeSliceTitle" to YumaoPrefs.microBlockLabel(this),
            "activeSliceMin" to YumaoPrefs.microBlockDurationMin(this),
            "focusRemainingSec" to focusRemSec,
            "breakBankMin" to bankBal,
            "dailyTargetSlots" to dailyTargetSlots,
            "slotsPerPass" to slotsPerPass,
            "verificationsDone" to vTotal,
            "verificationsTarget" to dailyTargetSlots,
            "strikesIn10m" to strikes,
            "cooldownRemSec" to cdRem,
            "wartimeActive" to YumaoPrefs.isForceStudyOverrideActive(this, now),
            "strictLiveGuard" to YumaoPrefs.strictLiveGuardEnabled(this),
            "liveGraceSec" to YumaoPrefs.liveGateGraceSec(this),
            "enforceOverWeChat" to YumaoPrefs.liveGuardEnforceWeChat(this),
            "enforceOverStudy" to YumaoPrefs.liveGuardEnforceStudy(this),
            "fastTestEnabled" to YumaoPrefs.fastTestEscalationEnabled(this),
            "guardianRunning" to guardianAlive,
            "sseConnected" to TailscaleBridgeClient.isSseConnected(),
            "stability" to linkedMapOf(
                "readyCount" to stabilityReport.readyCount,
                "totalCount" to stabilityReport.totalCount,
                "scorePct" to stabilityReport.scorePct,
                "statusLabel" to stabilityReport.statusLabel,
                "items" to stabilityReport.items.map { item ->
                    linkedMapOf(
                        "key" to item.key,
                        "label" to item.label,
                        "ok" to item.ok,
                        "fixHint" to item.fixHint,
                    )
                },
            ),
            "a11yReady" to AnchorA11yService.isEnabledInSettings(this),
            "a11yServiceAlive" to (AnchorA11yService.instance != null),
            "a11yOfflinePermReady" to A11ySelfHealer.hasOfflineSecureWritePermission(this),
            "a11yHealStatus" to YumaoPrefs.lastA11ySelfHealStatus(this),
            "usageAccessReady" to UsageStatsCollector.hasUsageStatsAccess(this),
            "shizukuReady" to EntertainmentFreezeController.isShizukuReady().first,
            "overlayReady" to WindowOverlayGuard.canRenderOverlay(this),
            "notifReady" to AnchorLiveNotifListener.isPermissionGranted(this),
            "shizukuKeepaliveOk" to (YumaoPrefs.lastShizukuKeepaliveAppliedMs(this) > 0L),
            "blacklistCount" to YumaoPrefs.blacklistPackages(this).size,
            "studyCount" to YumaoPrefs.studyToolPackages(this).size,
            "utilityCount" to YumaoPrefs.lifeUtilityPackages(this).size,
            "extraSafeCount" to YumaoPrefs.extraSafePackages(this).size,
            "pendingTierCooldownSec" to pendingTierRem,
            "pendingTierSummary" to YumaoPrefs.pendingTierCooldownSummary(this),
            "studyMin" to studyMin,
            "aiMin" to (usage?.aiMin ?: 0),
            "greyMin" to (usage?.effectiveGreyZoneMin ?: 0),
            "entMin" to (usage?.entertainmentMin ?: 0),
            "obsidianStatus" to YumaoPrefs.lastObsidianAutoWriteStatus(this),
            "activePassInfo" to activePassInfo,
            "activeChallenge" to chMap,
            "vaultGate" to linkedMapOf(
                "verifiedSlotsToday" to vaultVerdict.verifiedSlotsToday,
                "dailyTargetSlots" to vaultVerdict.dailyTargetSlots,
                "slotsPerPass" to vaultVerdict.slotsPerPass,
                "withdrawsUsedToday" to vaultVerdict.withdrawsUsedToday,
                "remainingPasses" to vaultVerdict.remainingPasses,
                "slotsUntilNextPass" to vaultVerdict.slotsUntilNextPass,
                "fullDayMet" to vaultVerdict.fullDayMet,
                "canWithdraw" to vaultVerdict.canWithdraw,
                "statusBadge" to vaultVerdict.statusBadge,
                "reason" to vaultVerdict.reason,
                "matrixCells" to vaultVerdict.matrixCells,
            ),
            "harvest" to linkedMapOf(
                "hasContent" to hasHarvest,
                "hasOrder" to (harvestOrder != null),
                "charCount" to harvestChars,
                "preview" to harvestRaw,
                "orderSummary" to harvestOrderSummary,
                "capturedAtText" to if (harvestAt > 0L) timeFmt.format(Date(harvestAt)) else "就绪",
            ),
            "todaySlices" to todaySlices,
            "bricks" to allBricks,
            "yearVisions" to yearVisions,
            "horizonTracks" to serializedTracks,
            "horizonCalendar" to calMap,
            "realTasks72h" to real72h,
            "pureFragments" to frags,
            "foldedHistoryToday" to serializeFolded(rowsToday),
            "foldedHistory7d" to serializeFolded(rows7d),
            "sanctuaryMode" to sanctuaryModeNow.code,
            "sanctuaryModeLabel" to sanctuaryModeNow.label,
            "horizonYearModel" to linkedMapOf(
                "year" to yearVm.year,
                "totalVerifiedSlots" to yearVm.totalVerifiedSlots,
                "activeDays" to yearVm.activeDays,
                "months" to yearVm.months.map { mb ->
                    linkedMapOf(
                        "monthKey" to mb.monthKey,
                        "monthNumber" to mb.monthNumber,
                        "verifiedSlots" to mb.verifiedSlots,
                        "activeDays" to mb.activeDays,
                        "completionPct" to mb.completionPct,
                    )
                },
                "quarterGoals" to yearVm.quarterGoals.map { qg ->
                    linkedMapOf(
                        "id" to qg.id,
                        "quarter" to qg.quarter,
                        "title" to qg.title,
                        "metricNote" to qg.metricNote,
                        "done" to qg.done,
                    )
                },
            ),
            "horizonMonthModel" to linkedMapOf(
                "monthKey" to monthVm.monthKey,
                "monthTotalSlots" to monthVm.monthTotalSlots,
                "monthActiveDays" to monthVm.monthActiveDays,
                "cells" to monthVm.cells.map { c ->
                    linkedMapOf(
                        "dayKey" to c.dayKey,
                        "dayOfMonth" to c.dayOfMonth,
                        "inCurrentMonth" to c.inCurrentMonth,
                        "weekKey" to c.weekKey,
                        "verifiedSlots" to c.verifiedSlots,
                        "hasPlanOrJournal" to c.hasPlanOrJournal,
                        "isToday" to c.isToday,
                    )
                },
                "weekBands" to monthVm.weekBands.map { wb ->
                    linkedMapOf(
                        "weekKey" to wb.weekKey,
                        "label" to wb.label,
                        "verifiedSlots" to wb.verifiedSlots,
                        "focusOneThing" to wb.focusOneThing,
                    )
                },
            ),
            "horizonWeekModel" to linkedMapOf(
                "weekKey" to weekVm.weekKey,
                "rangeLabel" to weekVm.rangeLabel,
                "focusOneThing" to weekVm.focusOneThing,
                "reviewWin" to weekVm.reviewWin,
                "reviewBlocker" to weekVm.reviewBlocker,
                "totalVerifiedSlots" to weekVm.totalVerifiedSlots,
                "days" to weekVm.days.map { wd ->
                    linkedMapOf(
                        "dayKey" to wd.dayKey,
                        "dayOfWeekShort" to wd.dayOfWeekShort,
                        "dayOfMonth" to wd.dayOfMonth,
                        "planNote" to wd.planNote,
                        "verifiedSlots" to wd.verifiedSlots,
                        "isToday" to wd.isToday,
                    )
                },
            ),
            "horizonDayModel" to linkedMapOf(
                "dayKey" to curDayKey,
                "verifiedSlots" to (slotsByDayMap[curDayKey] ?: 0),
                "studyMin" to (daySummary?.studyMin ?: 0),
                "aiMin" to (daySummary?.aiMin ?: 0),
                "greyMin" to (daySummary?.effectiveGreyZoneMin ?: 0),
                "entMin" to (daySummary?.entertainmentMin ?: 0),
                "focusLine" to dayJournal.focusLine,
                "energyScore" to dayJournal.energyScore,
                "summaryLine" to dayJournal.summaryLine,
            ),
            "kinetics" to linkedMapOf(
                "liveKeepaliveRemSec" to kineticsSnap.liveKeepaliveRemSec,
                "liveKeepaliveWarn" to kineticsSnap.liveKeepaliveWarn,
                "liveOfflineSec" to kineticsSnap.liveOfflineSec,
                "liveGraceSec" to kineticsSnap.liveGraceSec,
                "quotaFluidPct" to kineticsSnap.quotaFluidPct,
                "latchTimeWallOk" to kineticsSnap.latchTimeWallOk,
                "latchFreshPicOk" to kineticsSnap.latchFreshPicOk,
                "latchDeepSeekReady" to kineticsSnap.latchDeepSeekReady,
                "ribbonStudyPct" to kineticsSnap.ribbonStudyPct,
                "ribbonAiPct" to kineticsSnap.ribbonAiPct,
                "ribbonGreyPct" to kineticsSnap.ribbonGreyPct,
                "ribbonEntPct" to kineticsSnap.ribbonEntPct,
            ),
            "deepSeek" to linkedMapOf(
                "configured" to dsKeySet,
                "baseUrl" to YumaoPrefs.apiBaseUrl(this),
                "model" to YumaoPrefs.apiModel(this),
                "fallbackModel" to YumaoPrefs.apiFallbackModel(this),
                "cachedModels" to YumaoPrefs.cachedModelList(this).take(80),
                "visionEnabled" to YumaoPrefs.apiVisionEnabled(this),
                "callsToday" to YumaoPrefs.apiDailyCallCount(this, todayKeyStr),
                "dailyCap" to io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DeepSeekBudgetGuard.DEFAULT_DAILY_CAP,
                "estCostText" to "¥%.3f".format(milliCostToday / 1000.0),
                "lastLatencyMs" to YumaoPrefs.apiLastLatencyMs(this),
                "circuitOpenRemSec" to circuitRem,
                "lastProbeNote" to YumaoApiAgent.lastApiProbeNote,
                "lastDayDigest" to YumaoPrefs.lastDayDigestSummary(this),
                "lastTomorrow10s" to YumaoPrefs.lastTomorrowFirst10s(this),
            ),
            "compiledHarvest" to compiledBundle?.let { cb ->
                linkedMapOf(
                    "summary" to cb.summary,
                    "weekOneThing" to cb.weekOneThing,
                    "deadline72h" to cb.deadline72h,
                    "breakpoint10s" to cb.breakpoint10s,
                    "fromApi" to cb.fromApi,
                    "slices" to cb.slices.map { sl ->
                        linkedMapOf("title" to sl.title, "durationMin" to sl.durationMin, "proofSpec" to sl.proofSpec)
                    },
                )
            },
        )
        return AnchorJson.encode(state)
    }

    inner class YumaoJsBridge {
        @JavascriptInterface
        fun saveDeepSeekConfig(jsonStr: String) {
            main.post {
                val m = runCatching { AnchorJson.parse(jsonStr) as? Map<*, *> }.getOrNull() ?: return@post
                val url = (m["baseUrl"] as? String).orEmpty().trim().ifBlank { "https://api.deepseek.com/v1" }
                val rawKey = (m["apiKey"] as? String).orEmpty().trim()
                val model = (m["model"] as? String).orEmpty().trim().ifBlank { "deepseek-chat" }
                val fallback = (m["fallbackModel"] as? String).orEmpty().trim()
                val vision = (m["visionEnabled"] as? Boolean) ?: true
                val finalKey = if (rawKey.isNotEmpty() && !rawKey.startsWith("***")) rawKey else YumaoPrefs.apiKey(this@MainActivity)
                YumaoPrefs.saveApiConfig(this@MainActivity, url, finalKey, model)
                if (m.containsKey("fallbackModel")) {
                    YumaoPrefs.setApiFallbackModel(this@MainActivity, fallback)
                }
                YumaoPrefs.setApiVisionEnabled(this@MainActivity, vision)
                YumaoPrefs.resetApiCircuit(this@MainActivity)
                Toast.makeText(this@MainActivity, "✓ API 配置已保存 ($model)", Toast.LENGTH_SHORT).show()
                pushStateToWebView(force = true)
            }
        }

        @JavascriptInterface
        fun fetchCockpitApiModels(baseUrl: String, apiKey: String) {
            val app = applicationContext ?: this@MainActivity
            val effectiveUrl = baseUrl.trim().ifBlank { YumaoPrefs.apiBaseUrl(app) }
            val effectiveKey = apiKey.trim().ifBlank { YumaoPrefs.apiKey(app) }
            YumaoApiAgent.fetchModelsAsync(app, effectiveUrl, effectiveKey) { ok, list, note ->
                main.post {
                    Toast.makeText(this@MainActivity, note, Toast.LENGTH_SHORT).show()
                    if (this@MainActivity::webView.isInitialized && webReady && !isDestroyed) {
                        val listArg = AnchorJson.encode(list)
                        val noteArg = AnchorJson.encode(note)
                        webView.evaluateJavascript("window.onCockpitModelsFetched && window.onCockpitModelsFetched($listArg, $noteArg, ${if (ok) "true" else "false"});", null)
                    }
                    pushStateToWebView(force = true)
                }
            }
        }

        @JavascriptInterface
        fun applyPcAgent2ApiRelayFromCockpit() {
            val app = applicationContext ?: this@MainActivity
            val cfg = YumaoPrefs.tailscaleBridgeConfig(app)
            val host = TailscaleBridgeProtocol.normalizeHost(cfg.host)
            val tok = cfg.authToken.trim()
            if (host.isEmpty() || tok.isEmpty()) {
                main.post {
                    Toast.makeText(this@MainActivity, "请先点击「配中枢」粘贴电脑配对三元组（Host + Token）", Toast.LENGTH_LONG).show()
                }
                return
            }
            val relayBase = TailscaleBridgeProtocol.aiRelayBaseUrl(cfg)
            YumaoPrefs.saveApiConfig(app, relayBase, tok, "gemini-3-flash")
            YumaoPrefs.setApiFallbackModel(app, "DeepSeek-V4-Pro")
            YumaoPrefs.resetApiCircuit(app)
            YumaoApiAgent.fetchModelsAsync(app, relayBase, tok) { ok, list, note ->
                main.post {
                    Toast.makeText(
                        this@MainActivity,
                        if (ok) "⚡ 已一键接入电脑 Agent2API（拉回 ${list.size} 个模型）" else "已切至电脑网关 ($note)",
                        Toast.LENGTH_LONG,
                    ).show()
                    if (this@MainActivity::webView.isInitialized && webReady && !isDestroyed) {
                        val listArg = AnchorJson.encode(list)
                        val noteArg = AnchorJson.encode(note)
                        webView.evaluateJavascript("window.onCockpitModelsFetched && window.onCockpitModelsFetched($listArg, $noteArg, ${if (ok) "true" else "false"});", null)
                    }
                    pushStateToWebView(force = true)
                }
            }
        }

        @JavascriptInterface
        fun pasteAndPairPcFromClipboard() {
            main.post {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                val clip = cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this@MainActivity)?.toString().orEmpty().trim()
                Toast.makeText(this@MainActivity, "正在自动探测电脑端点并拉取密钥/SSE/15题…", Toast.LENGTH_SHORT).show()
                TailscaleBridgeClient.autoDiscoverAndPairPcAsync(this@MainActivity, clip) { _, msg ->
                    main.post {
                        Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
                        pushStateToWebView(force = true)
                    }
                }
            }
        }

        @JavascriptInterface
        fun playHeadsetBriefingNow() {
            uiJsonExec.execute {
                runCatching {
                    val app = this@MainActivity
                    val db = YumaoDb.get(app)
                    val today = YumaoDb.todayKey()
                    val usage = db.summarizeDays(3).firstOrNull { it.day == today }
                    val realTasks = db.listOpenRealTasks(4).map { "[${it.dueLabel}] ${it.title}" }
                    val wrongList = db.listQuizQuestionsPaged(mistakesOnly = true, offset = 0, limit = 2).first
                        .map { q -> io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HeadsetMistakeSnippet(q.topic, q.stem, q.answer, q.analysis) }
                    val fsrsDue = db.listDueFsrsAssets(System.currentTimeMillis(), 4)
                        .ifEmpty { db.listAllFsrsAssets(4) }
                    val dueRules = fsrsDue.mapNotNull { a ->
                        val r = a.ifThenRule.trim().ifBlank { a.topic }
                        if (r.isNotEmpty()) "${a.topic}：$r" else null
                    }
                    val segs = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CognitiveWarmupEngine.buildHeadsetAudioBriefingScript(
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
                    main.post {
                        Toast.makeText(app, "🎧 已启动耳机私密复盘与错题抽考电台（再点即可静音）", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        @JavascriptInterface
        fun stopHeadsetBriefingNow() {
            io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoVoiceSpeaker.stop()
            main.post { Toast.makeText(this@MainActivity, "已停止语音播报", Toast.LENGTH_SHORT).show() }
        }

        @JavascriptInterface
        fun saveTomorrowFirst10sQuick(stepText: String) {
            val clean = stepText.trim()
            if (clean.length < 4) {
                main.post { Toast.makeText(this@MainActivity, "请写清明天坐桌前翻开的页码或具体动作（≥4字）", Toast.LENGTH_SHORT).show() }
                return
            }
            YumaoPrefs.setLastTomorrowFirst10s(this@MainActivity, clean.take(60))
            YumaoPrefs.setPinnedFocusAnchor12(this@MainActivity, clean.take(12))
            main.post {
                Toast.makeText(this@MainActivity, "✓ 已锁定明早 10 秒物理起手：$clean", Toast.LENGTH_SHORT).show()
                pushStateToWebView(force = true)
            }
        }

        @JavascriptInterface
        fun submitCognitiveWarmup(chosenIndex: Int, reasonText: String) {
            uiJsonExec.execute {
                runCatching {
                    val today = YumaoDb.todayKey()
                    val c = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CognitiveWarmupEngine.pickDailyWarmup(today)
                    val verdict = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CognitiveWarmupEngine.evaluateWarmupSubmission(c, chosenIndex, reasonText)
                    if (verdict.accepted) {
                        YumaoPrefs.setLastWarmupDoneDay(this@MainActivity, today)
                        if (verdict.bonusBankMin > 0) YumaoPrefs.addBreakBankMinutes(this@MainActivity, verdict.bonusBankMin)
                    } else {
                        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoVoiceSpeaker.triggerAlertFeedback(
                            this@MainActivity,
                            longArrayOf(0L, 120L, 60L, 120L),
                            toneLevel = 1,
                        )
                    }
                    val arg = AnchorJson.encode(
                        linkedMapOf(
                            "accepted" to verdict.accepted,
                            "isChoiceCorrect" to verdict.isChoiceCorrect,
                            "bonusBankMin" to verdict.bonusBankMin,
                            "feedbackHeadline" to verdict.feedbackHeadline,
                            "breakdownText" to verdict.breakdownText,
                            "geminiFollowUpBrief" to verdict.geminiFollowUpBrief,
                        ),
                    )
                    main.post {
                        if (this@MainActivity::webView.isInitialized && webReady && !isDestroyed) {
                            webView.evaluateJavascript("window.onCockpitWarmupResult && window.onCockpitWarmupResult($arg);", null)
                        }
                        if (verdict.accepted) pushStateToWebView(force = true)
                    }
                }
            }
        }

        @JavascriptInterface
        fun sendWarmupToGemini(briefText: String) {
            main.post {
                YumaoPrefs.armTextBriefGraceWindow(this@MainActivity, 90)
                val (_, msg) = ScreenshotHandoffHelper.sendToGeminiMultimodal(this@MainActivity, briefText.take(4000), null)
                Toast.makeText(this@MainActivity, "已把热身推演带给 Gemini：$msg", Toast.LENGTH_SHORT).show()
            }
        }

        @JavascriptInterface
        fun addHorizonMilestone(trackId: String, title: String, targetSlots: Int) {
            main.post {
                val cur = YumaoPrefs.longHorizonTracks(this@MainActivity)
                val next = MultiHorizonDagEngine.addMilestoneToTrack(cur, trackId, title, targetSlots)
                YumaoPrefs.saveLongHorizonTracks(this@MainActivity, next)
                Toast.makeText(this@MainActivity, "✓ 已新增长期节点：${title.take(18)}", Toast.LENGTH_SHORT).show()
                pushStateToWebView(force = true)
            }
        }

        @JavascriptInterface
        fun updateHorizonMilestoneJson(jsonStr: String) {
            main.post {
                val m = runCatching { AnchorJson.parse(jsonStr) as? Map<*, *> }.getOrNull() ?: return@post
                val trackId = (m["trackId"] as? String).orEmpty().trim()
                val milestoneId = (m["milestoneId"] as? String).orEmpty().trim()
                val newTitle = (m["newTitle"] as? String).orEmpty().trim()
                val targetSlots = (m["targetSlots"] as? Number)?.toInt() ?: 0
                val deltaDone = (m["deltaDone"] as? Number)?.toInt() ?: 0
                val moveDir = (m["moveDir"] as? Number)?.toInt() ?: 0
                var next = YumaoPrefs.longHorizonTracks(this@MainActivity)
                if (moveDir != 0) {
                    next = MultiHorizonDagEngine.moveMilestoneInTrack(next, trackId, milestoneId, moveDir)
                } else {
                    next = MultiHorizonDagEngine.updateMilestoneInTrack(
                        tracks = next,
                        trackId = trackId,
                        milestoneId = milestoneId,
                        newTitle = newTitle.takeIf { it.isNotBlank() },
                        newTargetSlots = targetSlots.takeIf { it > 0 },
                        deltaDoneSlots = deltaDone,
                    )
                }
                YumaoPrefs.saveLongHorizonTracks(this@MainActivity, next)
                pushStateToWebView(force = true)
            }
        }

        @JavascriptInterface
        fun deleteHorizonMilestone(trackId: String, milestoneId: String) {
            main.post {
                val cur = YumaoPrefs.longHorizonTracks(this@MainActivity)
                val next = MultiHorizonDagEngine.deleteMilestoneFromTrack(cur, trackId, milestoneId)
                YumaoPrefs.saveLongHorizonTracks(this@MainActivity, next)
                Toast.makeText(this@MainActivity, "已调整长期节点", Toast.LENGTH_SHORT).show()
                pushStateToWebView(force = true)
            }
        }

        @JavascriptInterface
        fun pushMilestoneToTodaySlice(title: String) {
            val clean = title.trim().replace(Regex("^[①②③④⑤⑥⑦⑧⑨⑩\\s]+"), "").take(24)
            if (clean.isBlank()) return
            uiJsonExec.execute {
                runCatching {
                    val db = YumaoDb.get(this@MainActivity)
                    val today = YumaoDb.todayKey()
                    val brick = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ActionBrickTemplate(
                        id = "ms_push_${System.currentTimeMillis().toString(36)}",
                        categoryCode = "study",
                        categoryLabel = "长期拆解",
                        title = clean,
                        slotsCount = 1,
                        profileCode = WorkProfile.GENERAL_STUDY.code,
                        proofHint = "完成该阶段前10分钟并拍草稿",
                    )
                    val nextQ = LegoBlockSchedulerEngine.appendBrickToQueue(db.listPlanSlices(today), brick, today)
                    db.replaceTodaySlices(nextQ, today)
                    YumaoPrefs.setPinnedFocusAnchor12(this@MainActivity, clean.take(12))
                    main.post {
                        Toast.makeText(this@MainActivity, "✓ 已推入今日积木并钉为焦点：$clean", Toast.LENGTH_SHORT).show()
                        pushStateToWebView(force = true)
                    }
                }
            }
        }

        @JavascriptInterface
        fun testDeepSeekNow() {
            YumaoApiAgent.testApiConnectionAsync(this@MainActivity) { _, _, detail ->
                main.post {
                    Toast.makeText(this@MainActivity, detail, Toast.LENGTH_LONG).show()
                    pushStateToWebView(force = true)
                }
            }
        }

        @JavascriptInterface
        fun compileHarvestWithDeepSeek(rawText: String) {
            val src = rawText.trim().ifBlank { YumaoPrefs.lastHarvestedRawText(this@MainActivity) }
            if (src.isBlank()) {
                main.post { Toast.makeText(this@MainActivity, "暂无待编译外脑文本", Toast.LENGTH_SHORT).show() }
                return
            }
            YumaoApiAgent.compileGeminiHarvestAsync(this@MainActivity, src) { bundle, note ->
                main.post {
                    Toast.makeText(this@MainActivity, note, Toast.LENGTH_SHORT).show()
                    if (bundle != null) {
                        YumaoPrefs.clearLastHarvestedSnapshot(this@MainActivity)
                    }
                    pushStateToWebView(force = true)
                }
            }
        }

        @JavascriptInterface
        fun applyCompiledHarvest() {
            main.post {
                val bundle = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DeepSeekCounselEngine.decodeCompiledHarvest(
                    YumaoPrefs.lastCompiledHarvestJson(this@MainActivity),
                ) ?: return@post
                val db = YumaoDb.get(this@MainActivity)
                val today = YumaoDb.todayKey()
                var queue = db.listPlanSlices(today)
                for (sl in bundle.slices) {
                    val brick = ActionBrickTemplate(
                        id = "ds_${System.currentTimeMillis().toString(36)}_${sl.title.hashCode()}",
                        categoryCode = "study",
                        categoryLabel = "DS编译",
                        title = sl.title,
                        slotsCount = 1,
                        profileCode = WorkProfile.GENERAL_STUDY.code,
                        proofHint = sl.proofSpec,
                    )
                    queue = LegoBlockSchedulerEngine.appendBrickToQueue(queue, brick, today)
                }
                if (bundle.slices.isNotEmpty()) {
                    db.replaceTodaySlices(queue, today)
                }
                if (bundle.weekOneThing.isNotBlank()) {
                    val todayLocal = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HierarchicalHorizonEngine.parseDayOrToday(today)
                    val wk = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HierarchicalHorizonEngine.isoWeekKey(todayLocal)
                    val curWp = YumaoPrefs.weekPlanFor(this@MainActivity, wk)
                        ?: io.github.ccch1mneyyy.dsh_app.fish.anchor.core.WeekPlanRecord(weekKey = wk)
                    YumaoPrefs.saveWeekPlan(this@MainActivity, curWp.copy(focusOneThing = bundle.weekOneThing))
                }
                if (bundle.deadline72h.isNotBlank()) {
                    db.addRealWorldTask(rawInput = bundle.deadline72h)
                }
                val firstAnchor = bundle.breakpoint10s.ifBlank { bundle.slices.firstOrNull()?.title.orEmpty() }
                if (firstAnchor.isNotBlank()) {
                    YumaoPrefs.setPinnedFocusAnchor12(this@MainActivity, firstAnchor.take(12))
                }
                YumaoPrefs.setLastCompiledHarvestJson(this@MainActivity, "")
                Toast.makeText(this@MainActivity, "✓ 已写入 ${bundle.slices.size} 块积木与周/死线提案", Toast.LENGTH_SHORT).show()
                pushStateToWebView(force = true)
            }
        }

        @JavascriptInterface
        fun dismissCompiledHarvest() {
            main.post {
                YumaoPrefs.setLastCompiledHarvestJson(this@MainActivity, "")
                pushStateToWebView(force = true)
            }
        }

        @JavascriptInterface
        fun runDeepSeekHorizonDigest(mode: String) {
            YumaoApiAgent.generateHorizonDigestAndWeekPlanAsync(this@MainActivity, mode) { _, note ->
                main.post {
                    Toast.makeText(this@MainActivity, note, Toast.LENGTH_LONG).show()
                    pushStateToWebView(force = true)
                }
            }
        }
        @JavascriptInterface
        fun requestInitialState() {
            main.post { pushStateToWebView(force = true) }
        }

        @JavascriptInterface
        fun openSanctuaryNow() {
            AnchorA11yService.armOwnTransitionGrace(2_200L)
            main.post { FocusSanctuaryActivity.launchManual(this@MainActivity) }
        }

        @JavascriptInterface
        fun openThinkingGraphFlow(initialMoveCode: String) {
            main.post {
                AnchorA11yService.armOwnTransitionGrace(2_200L)
                ThinkingGraphActivity.launch(this@MainActivity, initialMoveCode.trim().ifBlank { "M1" })
            }
        }

        @JavascriptInterface
        fun toggleHeadsetCoach() {
            val app = applicationContext ?: this@MainActivity
            val next = !YumaoPrefs.headsetPrivateCoachEnabled(app)
            YumaoPrefs.setHeadsetPrivateCoachEnabled(app, next)
            main.post {
                Toast.makeText(
                    this@MainActivity,
                    if (next) "🎧 耳机主动伴随陪练：已开启" else "耳机主动伴随陪练：已关闭",
                    Toast.LENGTH_SHORT,
                ).show()
                pushStateToWebView(force = true)
            }
        }

        @JavascriptInterface
        fun testHeadsetCoachNow() {
            val app = applicationContext ?: this@MainActivity
            val bp = YumaoPrefs.pinnedFocusAnchor12(app).ifBlank { "当前任务" }
            val spoken = io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoVoiceSpeaker.speakPrivateHeadsetCoach(
                app,
                "耳机教练已联通。现在用 1 句话口述你对「$bp」的核心判断。",
                forceSpeakerIfStrict = true,
            )
            main.post {
                Toast.makeText(
                    this@MainActivity,
                    if (spoken) "🔊 正在播报 1 句耳机追问示范" else "请调高媒体音量或确认系统 TTS 已就绪",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }

        @JavascriptInterface
        fun toggleGeminiTextQuotaGuard() {
            val app = applicationContext ?: this@MainActivity
            val next = !YumaoPrefs.geminiTextQuotaGuardEnabled(app)
            YumaoPrefs.setGeminiTextQuotaGuardEnabled(app, next)
            main.post {
                Toast.makeText(
                    this@MainActivity,
                    if (next) "已开启 Gemini 文字配额守卫（Live 语音照常畅通）" else "已关闭 Gemini 文字配额守卫",
                    Toast.LENGTH_SHORT,
                ).show()
                pushStateToWebView(force = true)
            }
        }

        @JavascriptInterface
        fun setGeminiLiveToTextRatio(ratio: Int) {
            val app = applicationContext ?: this@MainActivity
            YumaoPrefs.setGeminiLiveToTextRatio(app, ratio)
            val saved = YumaoPrefs.geminiLiveToTextRatio(app)
            main.post {
                Toast.makeText(this@MainActivity, "已切换 Live:文字 = ${saved}:1", Toast.LENGTH_SHORT).show()
                pushStateToWebView(force = true)
            }
        }

        @JavascriptInterface
        fun muteScheduler2h() {
            val app = applicationContext ?: this@MainActivity
            val until = System.currentTimeMillis() + 2 * 3600_000L
            YumaoPrefs.setGlobalSchedulerMutedUntilWallMs(app, until)
            main.post {
                Toast.makeText(this@MainActivity, "全局非紧急主动调度已静音 2 小时（硬核销除外）", Toast.LENGTH_SHORT).show()
                pushStateToWebView(force = true)
            }
        }

        @JavascriptInterface
        fun unmuteSchedulerNow() {
            val app = applicationContext ?: this@MainActivity
            YumaoPrefs.setGlobalSchedulerMutedUntilWallMs(app, 0L)
            main.post {
                Toast.makeText(this@MainActivity, "已恢复全局主动调度", Toast.LENGTH_SHORT).show()
                pushStateToWebView(force = true)
            }
        }

        @JavascriptInterface
        fun requestMediaReadPermissionNow() {
            main.post {
                YumaoPrefs.armConnectingProtectWindow(this@MainActivity, 30)
                requestPermissions(ScreenshotHandoffHelper.requiredMediaPermissions(), 7002)
            }
        }

        @JavascriptInterface
        fun openGeminiLiveFromHome() {
            main.post {
                val (ok, msg) = AnchorA11yService.triggerGuidedVisionShortcut(this@MainActivity)
                Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
                if (!ok) GeminiLiveProbe.copyContextAndLaunchGemini(this@MainActivity, "Home Live 起手")
            }
        }

        @JavascriptInterface
        fun openSanctuaryCard(cardCode: String) {
            AnchorA11yService.armOwnTransitionGrace(2_200L)
            main.post { FocusSanctuaryActivity.launchWithCard(this@MainActivity, cardCode.trim(), "从主驾驶舱直入") }
        }

        @JavascriptInterface
        fun runPc4LightDiagnostics() {
            TailscaleBridgeClient.probeFullStackDiagnosticsAsync(this@MainActivity) { res ->
                val json = AnchorJson.encode(res)
                main.post {
                    if (this@MainActivity::webView.isInitialized && webReady && !isDestroyed) {
                        webView.evaluateJavascript("window.onPcDiagnosticsResult && window.onPcDiagnosticsResult($json);", null)
                    }
                }
            }
        }

        @JavascriptInterface
        fun setNightCurfewHardLockHour(hourStr: String, minuteStr: String) {
            main.post {
                val now = System.currentTimeMillis()
                val bj = java.util.Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = now }
                val cur = YumaoPrefs.nightCurfewPolicy(this@MainActivity)
                if (!cur.canModifyPolicyNow(bj.get(java.util.Calendar.HOUR_OF_DAY), YumaoPrefs.isMaintenanceWindowActive(this@MainActivity, now))) {
                    Toast.makeText(this@MainActivity, "夜间 21:00 后禁止临时放宽护眠锁时间，请在下方开 15m 维护窗后再改！", Toast.LENGTH_LONG).show()
                    return@post
                }
                val h = (hourStr.toIntOrNull() ?: 23).coerceIn(21, 23)
                val m = (minuteStr.toIntOrNull() ?: 30).coerceIn(0, 59)
                val hardMin = h * 60 + m
                val wdMin = (hardMin - 60).coerceAtLeast(20 * 60)
                YumaoPrefs.saveNightCurfewPolicy(
                    this@MainActivity,
                    cur.copy(windDownStartMinuteOfDay = wdMin, hardLockStartMinuteOfDay = hardMin).normalized(),
                )
                RefreezeAlarmReceiver.scheduleNightCurfewAlarms(this@MainActivity, now)
                Toast.makeText(this@MainActivity, "✓ 晚间收敛 %02d:%02d / 深夜铁律 %02d:%02d 已更新".format(wdMin / 60, wdMin % 60, h, m), Toast.LENGTH_LONG).show()
                pushStateToWebView(force = true)
            }
        }

        @JavascriptInterface
        fun toggleNightWechatCurfew() {
            main.post {
                val now = System.currentTimeMillis()
                val bj = java.util.Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = now }
                val cur = YumaoPrefs.nightCurfewPolicy(this@MainActivity)
                if (cur.lockWeChatInHardCurfew && !cur.canModifyPolicyNow(bj.get(java.util.Calendar.HOUR_OF_DAY), YumaoPrefs.isMaintenanceWindowActive(this@MainActivity, now))) {
                    Toast.makeText(this@MainActivity, "21:00 后关闭深夜微信收敛须先开维护窗", Toast.LENGTH_LONG).show()
                    return@post
                }
                val next = cur.copy(lockWeChatInHardCurfew = !cur.lockWeChatInHardCurfew).normalized()
                YumaoPrefs.saveNightCurfewPolicy(this@MainActivity, next)
                Toast.makeText(this@MainActivity, if (next.lockWeChatInHardCurfew) "✓ 23:30 深夜铁律微信 5m 后收敛已开启" else "已允许深夜微信免收尾限制", Toast.LENGTH_SHORT).show()
                pushStateToWebView(force = true)
            }
        }

        @JavascriptInterface
        fun toggleProactiveRhythm() {
            main.post {
                val next = !YumaoPrefs.proactiveRhythmEnabled(this@MainActivity)
                YumaoPrefs.setProactiveRhythmEnabled(this@MainActivity, next)
                Toast.makeText(
                    this@MainActivity,
                    if (next) "✓ 主动节拍官已开启（解锁/停滞/到点主动递题）" else "已暂停主动递题弹窗",
                    Toast.LENGTH_SHORT,
                ).show()
                pushStateToWebView(force = true)
            }
        }

        @JavascriptInterface
        fun enableDeviceAdminProtection() {
            main.post {
                runCatching { startActivity(YumaoDeviceAdminReceiver.buildActivateIntent(this@MainActivity)) }
                    .onFailure { Toast.makeText(this@MainActivity, "无法打开设备管理器激活页面：${it.message}", Toast.LENGTH_SHORT).show() }
            }
        }

        @JavascriptInterface
        fun verifyMaintenanceChallengeAndOpenWindow(typed24: String) {
            main.post {
                val now = System.currentTimeMillis()
                val expected = YumaoPrefs.activeMaintenanceChallenge24(this@MainActivity)
                if (expected.length < 12 || typed24.trim() != expected) {
                    Toast.makeText(this@MainActivity, "24 位核验码不匹配，维护窗保持锁定（严禁粘贴）", Toast.LENGTH_LONG).show()
                    return@post
                }
                YumaoPrefs.setMaintenanceWindowUntilWallMs(this@MainActivity, now + 15 * 60_000L)
                YumaoPrefs.setPendingDelayedUnlockWallMs(this@MainActivity, 0L)
                val nextCode = ProofOfThoughtVerifierEngine.generateMaintenanceChallenge24(now + 1337L)
                YumaoPrefs.setActiveMaintenanceChallenge24(this@MainActivity, nextCode)
                Toast.makeText(this@MainActivity, "已开启 15 分钟安全维护窗（可修改防线或停用防卸载）", Toast.LENGTH_LONG).show()
                pushStateToWebView(force = true)
            }
        }

        @JavascriptInterface
        fun scheduleNextDayMaintenanceUnlock() {
            main.post {
                val cal = java.util.Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply {
                    timeInMillis = System.currentTimeMillis()
                    if (get(java.util.Calendar.HOUR_OF_DAY) >= 4) {
                        add(java.util.Calendar.DAY_OF_MONTH, 1)
                    }
                    set(java.util.Calendar.HOUR_OF_DAY, 4)
                    set(java.util.Calendar.MINUTE, 0)
                    set(java.util.Calendar.SECOND, 0)
                    set(java.util.Calendar.MILLISECOND, 0)
                }
                YumaoPrefs.setPendingDelayedUnlockWallMs(this@MainActivity, cal.timeInMillis)
                Toast.makeText(this@MainActivity, "已预约次日 04:00 自动开启 15 分钟维护窗，今晚先守住底线！", Toast.LENGTH_LONG).show()
                pushStateToWebView(force = true)
            }
        }

        @JavascriptInterface
        fun deactivateDeviceAdminNow() {
            main.post {
                if (!YumaoPrefs.isMaintenanceWindowActive(this@MainActivity)) {
                    Toast.makeText(this@MainActivity, "仅维护窗开启期间允许停用防卸载保护！请先输完 24 位码", Toast.LENGTH_LONG).show()
                    return@post
                }
                val ok = YumaoDeviceAdminReceiver.deactivateInMaintenanceWindow(this@MainActivity)
                Toast.makeText(this@MainActivity, if (ok) "已在维护窗内停用防卸载保护" else "停用失败或本就未激活", Toast.LENGTH_SHORT).show()
                pushStateToWebView(force = true)
            }
        }

        @JavascriptInterface
        fun setSanctuaryMode(modeCode: String) {
            main.post {
                val m = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryEnforcementMode.fromCode(modeCode)
                if (m == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryEnforcementMode.OFF &&
                    YumaoDeviceAdminReceiver.isAdminActive(this@MainActivity) &&
                    !YumaoPrefs.isMaintenanceWindowActive(this@MainActivity)
                ) {
                    Toast.makeText(this@MainActivity, "防卸载守护激活中：撤回「传统守卫」需先在下方解锁 15m 维护窗", Toast.LENGTH_LONG).show()
                    return@post
                }
                YumaoPrefs.setSanctuaryMode(this@MainActivity, m)
                if (m != io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryEnforcementMode.OFF) {
                    YumaoPrefs.setSanctuaryTrialPausedForMinutes(this@MainActivity, 0)
                }
                Toast.makeText(this@MainActivity, "时之轮圣殿模式已切换：${m.label}", Toast.LENGTH_SHORT).show()
                pushStateToWebView(force = true)
            }
        }

        @JavascriptInterface
        fun selectHorizonScope(jsonStr: String) {
            main.post {
                val m = runCatching { AnchorJson.parse(jsonStr) as? Map<*, *> }.getOrNull() ?: return@post
                val todayLocal = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HierarchicalHorizonEngine.parseDayOrToday(YumaoDb.todayKey())
                val curM = selectedHorizonMonth.ifBlank { YumaoDb.todayKey().take(7) }
                val curW = selectedHorizonWeek.ifBlank {
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HierarchicalHorizonEngine.isoWeekKey(todayLocal)
                }
                val curD = selectedHorizonDay.ifBlank { YumaoDb.todayKey() }
                (m["monthKey"] as? String)?.trim()?.takeIf { it.isNotEmpty() }?.let { selectedHorizonMonth = it }
                (m["weekKey"] as? String)?.trim()?.takeIf { it.isNotEmpty() }?.let { selectedHorizonWeek = it }
                (m["dayKey"] as? String)?.trim()?.takeIf { it.isNotEmpty() }?.let { selectedHorizonDay = it }
                val sm = (m["shiftMonth"] as? Number)?.toLong() ?: 0L
                if (sm != 0L) {
                    selectedHorizonMonth = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HierarchicalHorizonEngine.shiftMonthKey(curM, sm, todayLocal)
                }
                val sw = (m["shiftWeek"] as? Number)?.toLong() ?: 0L
                if (sw != 0L) {
                    selectedHorizonWeek = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HierarchicalHorizonEngine.shiftWeekKey(curW, sw, todayLocal)
                }
                val sd = (m["shiftDay"] as? Number)?.toLong() ?: 0L
                if (sd != 0L) {
                    selectedHorizonDay = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HierarchicalHorizonEngine.parseDayOrToday(curD, todayLocal).plusDays(sd).toString()
                }
                pushStateToWebView(force = true)
            }
        }

        @JavascriptInterface
        fun updateQuarterGoal(jsonStr: String) {
            main.post {
                val m = runCatching { AnchorJson.parse(jsonStr) as? Map<*, *> }.getOrNull() ?: return@post
                val op = (m["op"] as? String).orEmpty()
                val cur = YumaoPrefs.quarterGoals(this@MainActivity).toMutableList()
                if (op == "toggle") {
                    val targetId = (m["id"] as? String).orEmpty()
                    val next = cur.map { if (it.id == targetId) it.copy(done = !it.done) else it }
                    YumaoPrefs.saveQuarterGoals(this@MainActivity, next)
                } else if (op == "add") {
                    val title = (m["title"] as? String).orEmpty().trim()
                    if (title.isNotEmpty()) {
                        cur.add(
                            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.QuarterGoalItem(
                                id = "qg_${System.currentTimeMillis()}",
                                quarter = ((m["quarter"] as? Number)?.toInt() ?: 4).coerceIn(1, 4),
                                title = title,
                                metricNote = (m["metricNote"] as? String).orEmpty().trim(),
                                done = false,
                            ),
                        )
                        YumaoPrefs.saveQuarterGoals(this@MainActivity, cur)
                    }
                }
                pushStateToWebView(force = true)
            }
        }

        @JavascriptInterface
        fun updateWeekPlan(jsonStr: String) {
            main.post {
                val m = runCatching { AnchorJson.parse(jsonStr) as? Map<*, *> }.getOrNull() ?: return@post
                val wk = (m["weekKey"] as? String).orEmpty().trim().ifBlank {
                    selectedHorizonWeek.ifBlank {
                        io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HierarchicalHorizonEngine.isoWeekKey(
                            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HierarchicalHorizonEngine.parseDayOrToday(YumaoDb.todayKey()),
                        )
                    }
                }
                val cur = YumaoPrefs.weekPlanFor(this@MainActivity, wk)
                    ?: io.github.ccch1mneyyy.dsh_app.fish.anchor.core.WeekPlanRecord(weekKey = wk)
                val dayKey = (m["dayKey"] as? String).orEmpty().trim()
                val updated = if (dayKey.isNotEmpty()) {
                    val nextNotes = cur.dayNotes.toMutableMap()
                    val txt = (m["dayNote"] as? String).orEmpty().trim()
                    if (txt.isEmpty()) nextNotes.remove(dayKey) else nextNotes[dayKey] = txt
                    cur.copy(dayNotes = nextNotes)
                } else {
                    cur.copy(
                        focusOneThing = (m["focusOneThing"] as? String ?: cur.focusOneThing).trim(),
                        reviewWin = (m["reviewWin"] as? String ?: cur.reviewWin).trim(),
                        reviewBlocker = (m["reviewBlocker"] as? String ?: cur.reviewBlocker).trim(),
                    )
                }
                YumaoPrefs.saveWeekPlan(this@MainActivity, updated)
                pushStateToWebView(force = true)
            }
        }

        @JavascriptInterface
        fun saveDayJournal(jsonStr: String) {
            main.post {
                val m = runCatching { AnchorJson.parse(jsonStr) as? Map<*, *> }.getOrNull() ?: return@post
                val dk = (m["dayKey"] as? String).orEmpty().trim().ifBlank { selectedHorizonDay.ifBlank { YumaoDb.todayKey() } }
                YumaoPrefs.saveDayJournal(
                    this@MainActivity,
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayJournalNote(
                        dayKey = dk,
                        focusLine = (m["focusLine"] as? String).orEmpty().trim(),
                        energyScore = ((m["energyScore"] as? Number)?.toInt() ?: 3).coerceIn(1, 5),
                        summaryLine = (m["summaryLine"] as? String).orEmpty().trim(),
                    ),
                )
                Toast.makeText(this@MainActivity, "✓ 已保存 $dk 日记复盘", Toast.LENGTH_SHORT).show()
                pushStateToWebView(force = true)
            }
        }

        @JavascriptInterface
        fun setAnchor12(raw: String) {
            main.post {
                val clean = raw.trim().take(12)
                if (clean.isNotEmpty()) {
                    YumaoPrefs.setPinnedFocusAnchor12(this@MainActivity, clean)
                    Toast.makeText(this@MainActivity, "✓ 已钉住焦点：$clean", Toast.LENGTH_SHORT).show()
                    pushStateToWebView()
                }
            }
        }

        @JavascriptInterface
        fun startHomeInboxVoice() {
            main.post {
                val intent = Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
                    putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "说出 1 句灵感、任务或问题")
                }
                val ok = runCatching {
                    startActivityForResult(intent, REQ_SPEECH_HOME_INBOX)
                    true
                }.getOrDefault(false)
                if (!ok) {
                    Toast.makeText(this@MainActivity, "未找到系统语音输入服务，请直接打字或用输入法语音", Toast.LENGTH_SHORT).show()
                }
            }
        }

        @JavascriptInterface
        fun captureHomeInboxItem(rawText: String, route: String) {
            val clean = rawText.trim()
            if (clean.isEmpty()) {
                main.post { Toast.makeText(this@MainActivity, "请先输入或说出 1 句话", Toast.LENGTH_SHORT).show() }
                return
            }
            val app = applicationContext ?: this@MainActivity
            uiJsonExec.execute {
                runCatching {
                    val db = YumaoDb.get(app)
                    val today = YumaoDb.todayKey()
                    when (route.trim().lowercase()) {
                        "slice" -> {
                            val title = clean.take(24)
                            val brick = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ActionBrickTemplate(
                                id = "inbox_${System.currentTimeMillis().toString(36)}",
                                categoryCode = "study",
                                categoryLabel = "信息快捕",
                                title = title,
                                slotsCount = 1,
                                profileCode = WorkProfile.GENERAL_STUDY.code,
                                proofHint = "完成该 10m 动作并过验收",
                            )
                            val nextQ = LegoBlockSchedulerEngine.appendBrickToQueue(db.listPlanSlices(today), brick, today)
                            db.replaceTodaySlices(nextQ, today)
                            YumaoPrefs.setPinnedFocusAnchor12(app, title.take(12))
                            main.post {
                                Toast.makeText(this@MainActivity, "✓ 已写入今日切片并设为当前靶子：$title", Toast.LENGTH_SHORT).show()
                                pushStateToWebView(force = true)
                            }
                        }
                        "obsidian" -> {
                            db.saveMemory("fragment", clean.take(18), clean)
                            LifeLedgerExporter.autoExportTodayAsync(app)
                            val (pcCode, _) = TailscaleBridgeClient.postBridgeJsonSync(
                                context = app,
                                path = "/api/inbox/distill-capture",
                                payload = mapOf(
                                    "raw_text" to clean,
                                    "source_app" to "yumao_home_inbox",
                                    "topic" to "首页10秒快捕",
                                ),
                                connectTimeoutMs = 6_000,
                                readTimeoutMs = 8_000,
                            )
                            val syncedPc = pcCode in 200..299
                            main.post {
                                Toast.makeText(
                                    this@MainActivity,
                                    if (syncedPc) "✓ 已写入本机记忆并送达 PC Obsidian 待审区 (02_Staging_Review)" else "✓ 已暂存本机知识仓（联网同步电脑时自动入 Obsidian 待审区）",
                                    Toast.LENGTH_LONG,
                                ).show()
                                pushStateToWebView(force = true)
                            }
                        }
                        else -> {
                            db.saveMemory("fragment", clean.take(18), clean)
                            YumaoPrefs.addBreakBankMinutes(app, 1)
                            YumaoApiAgent.triageFragmentToDepartmentAsync(app, clean)
                            main.post {
                                Toast.makeText(this@MainActivity, "✓ 已存入「稍后思考 / 碎碎念仓」(+1m)", Toast.LENGTH_SHORT).show()
                                pushStateToWebView(force = true)
                            }
                        }
                    }
                }
            }
        }

        @JavascriptInterface
        fun addFragment(raw: String) {
            main.post {
                val clean = raw.trim()
                if (clean.isEmpty()) return@post
                YumaoDb.get(this@MainActivity).saveMemory("fragment", clean.take(16), clean)
                YumaoPrefs.addBreakBankMinutes(this@MainActivity, 1)
                YumaoApiAgent.triageFragmentToDepartmentAsync(applicationContext, clean)
                LifeLedgerExporter.autoExportTodayAsync(this@MainActivity)
                Toast.makeText(this@MainActivity, "✓ 已存入碎碎念仓 (+1m 放风存款)", Toast.LENGTH_SHORT).show()
                pushStateToWebView()
            }
        }

        @JavascriptInterface
        fun setLiveGraceSec(secStr: String) {
            main.post {
                val sec = secStr.toIntOrNull() ?: 5
                YumaoPrefs.setLiveGateGraceSec(this@MainActivity, sec)
                Toast.makeText(this@MainActivity, "Live 离线全屏抓回阈值已设为 ${sec}s", Toast.LENGTH_SHORT).show()
                pushStateToWebView()
            }
        }

        @JavascriptInterface
        fun startFocusSlice(minStr: String) {
            main.post {
                val mins = (minStr.toIntOrNull() ?: 15).coerceIn(5, 60)
                val anchor = YumaoPrefs.pinnedFocusAnchor12(this@MainActivity).ifBlank { "专注推进切片" }
                MicroBlockService.startOrResume(this@MainActivity, mins, anchor)
                EntertainmentFreezeController.freezeBlacklist(this@MainActivity, "focus_slice_${mins}m")
                Toast.makeText(this@MainActivity, "🚀 已开启 ${mins}m 专注切片：$anchor", Toast.LENGTH_SHORT).show()
                pushStateToWebView()
            }
        }

        @JavascriptInterface
        fun performAction(act: String) {
            main.post { handleNativeAction(act) }
        }

        @JavascriptInterface
        fun setDailyTargetSlots(slotsStr: String) {
            main.post {
                val n = (slotsStr.toIntOrNull() ?: 16).coerceIn(8, 28)
                YumaoPrefs.setDailyTargetSlots(this@MainActivity, n)
                Toast.makeText(this@MainActivity, "✓ 今日弹性目标设为 $n 槽（${n * 15}m）", Toast.LENGTH_SHORT).show()
                pushStateToWebView()
            }
        }

        @JavascriptInterface
        fun setSlotsPerPass(stepStr: String) {
            main.post {
                val step = (stepStr.toIntOrNull() ?: 3).coerceIn(1, 6)
                YumaoPrefs.setSlotsPerWithdrawPass(this@MainActivity, step)
                Toast.makeText(this@MainActivity, "✓ 验收金库解锁步长改为每 $step 槽", Toast.LENGTH_SHORT).show()
                pushStateToWebView()
            }
        }

        @JavascriptInterface
        fun addBrickToQueue(brickId: String) {
            main.post {
                val db = YumaoDb.get(this@MainActivity)
                val day = YumaoDb.todayKey()
                val all = LegoBlockSchedulerEngine.DEFAULT_BRICKS + YumaoPrefs.customActionBricks(this@MainActivity)
                val brick = all.firstOrNull { it.id == brickId } ?: return@post
                val next = LegoBlockSchedulerEngine.appendBrickToQueue(db.listPlanSlices(day), brick, day)
                db.replaceTodaySlices(next, day)
                Toast.makeText(this@MainActivity, "+ 已拼入「${brick.title}」(${brick.slotsCount}槽)", Toast.LENGTH_SHORT).show()
                pushStateToWebView()
            }
        }

        @JavascriptInterface
        fun createCustomBrick(jsonStr: String) {
            main.post {
                val m = runCatching { AnchorJson.parse(jsonStr) as? Map<*, *> }.getOrNull() ?: return@post
                val title = m["title"]?.toString()?.trim().orEmpty()
                if (title.isEmpty()) return@post
                val slots = ((m["slotsCount"] as? Number)?.toInt() ?: 1).coerceIn(1, 4)
                val proof = m["proofHint"]?.toString()?.trim().orEmpty().ifBlank { "交1张实拍或1句结论" }
                val brick = ActionBrickTemplate(
                    id = "custom_${System.currentTimeMillis().toString(36)}",
                    categoryCode = "custom",
                    categoryLabel = "自定积木",
                    title = title.take(36),
                    slotsCount = slots,
                    profileCode = WorkProfile.GENERAL_STUDY.code,
                    proofHint = proof.take(40),
                    isCustom = true,
                )
                val updated = listOf(brick) + YumaoPrefs.customActionBricks(this@MainActivity)
                YumaoPrefs.saveCustomActionBricks(this@MainActivity, updated)
                Toast.makeText(this@MainActivity, "✓ 已保存自定积木：${brick.title}", Toast.LENGTH_SHORT).show()
                pushStateToWebView()
            }
        }

        @JavascriptInterface
        fun startQueueSlice(sliceId: String) {
            main.post {
                val db = YumaoDb.get(this@MainActivity)
                val slice = db.listTodaySlices().firstOrNull { it.id == sliceId } ?: return@post
                if (slice.status != "open") return@post
                if (YumaoPrefs.pendingVerifyRequired(this@MainActivity) ||
                    YumaoPrefs.microBlockEndWallMs(this@MainActivity) > System.currentTimeMillis()) {
                    Toast.makeText(this@MainActivity, "已有进行中任务，请先完成或归档", Toast.LENGTH_SHORT).show()
                    return@post
                }
                val anchor = slice.title.take(12)
                YumaoPrefs.setActiveFocusSliceStarNodeId(this@MainActivity, slice.linkedStarNodeId)
                YumaoPrefs.setActiveSliceProofSpec(this@MainActivity, slice.title)
                YumaoPrefs.setPinnedFocusAnchor12(this@MainActivity, anchor)
                YumaoPrefs.setActiveFocusSliceId(this@MainActivity, slice.id)
                MicroBlockService.startOrResume(this@MainActivity, slice.durationMin, slice.title)
                EntertainmentFreezeController.freezeBlacklist(this@MainActivity, "queue_slice_${slice.id}")
                Toast.makeText(this@MainActivity, "🚀 已开跑 ${slice.durationMin}m：${slice.title}", Toast.LENGTH_SHORT).show()
                pushStateToWebView()
            }
        }

        @JavascriptInterface
        fun completeQueueSlice(sliceId: String) {
            main.post {
                val db = YumaoDb.get(this@MainActivity)
                val slice = db.listTodaySlices().firstOrNull { it.id == sliceId } ?: return@post
                db.markPlanSliceDone(sliceId, true)
                db.logDispatchEvent("slice", slice.title, DispatchOutcome.COMPLETED, durationSec = slice.durationMin * 60, verdictText = "在队列手动销账完工")
                pushStateToWebView()
            }
        }

        @JavascriptInterface
        fun deleteQueueSlice(sliceId: String) {
            main.post {
                YumaoDb.get(this@MainActivity).deletePlanSlice(sliceId)
                pushStateToWebView()
            }
        }

        @JavascriptInterface
        fun negotiateQueue(jsonStr: String) {
            main.post {
                val m = runCatching { AnchorJson.parse(jsonStr) as? Map<*, *> }.getOrNull() ?: return@post
                val opStr = m["op"]?.toString().orEmpty()
                val targetId = m["targetSliceId"]?.toString().orEmpty()
                val db = YumaoDb.get(this@MainActivity)
                val day = YumaoDb.todayKey()
                val list = db.listPlanSlices(day)
                val verdict = when (opStr) {
                    "swap_up" -> {
                        val idx = list.indexOfFirst { it.id == targetId && it.status == "open" }
                        val prevOpen = list.take(idx.coerceAtLeast(0)).lastOrNull { it.status == "open" }
                        if (prevOpen == null) {
                            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NegotiationVerdict(false, "已在队列最前", list)
                        } else {
                            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RelayQueueAndNegotiator.negotiatePlan(
                                list,
                                NegotiationRequest(LegalNegotiationOp.SWAP_ORDER, prevOpen.id, swapWithSliceId = targetId),
                            )
                        }
                    }
                    "downscale" -> io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RelayQueueAndNegotiator.negotiatePlan(
                        list,
                        NegotiationRequest(LegalNegotiationOp.DOWNSCALE_MICRO, targetId, downscaledMin = 10),
                    )
                    "substitute" -> io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RelayQueueAndNegotiator.negotiatePlan(
                        list,
                        NegotiationRequest(
                            LegalNegotiationOp.SUBSTITUTE_URGENT,
                            targetId,
                            urgentTitle = m["urgentTitle"]?.toString().orEmpty(),
                            urgentDeadline = m["urgentDeadline"]?.toString().orEmpty(),
                        ),
                    )
                    else -> return@post
                }
                if (verdict.allowed) {
                    db.replaceTodaySlices(verdict.updatedSlices, day)
                }
                Toast.makeText(this@MainActivity, verdict.reason, Toast.LENGTH_LONG).show()
                pushStateToWebView()
            }
        }

        @JavascriptInterface
        fun migrateSlices(action: String) {
            main.post {
                val db = YumaoDb.get(this@MainActivity)
                val day = YumaoDb.todayKey()
                val next = LegoBlockSchedulerEngine.migrateUnfinishedSlices(db.listPlanSlices(day), action, day)
                db.replaceTodaySlices(next, day)
                Toast.makeText(this@MainActivity, "✓ 已完成队列整理（${next.size} 块）", Toast.LENGTH_SHORT).show()
                pushStateToWebView()
            }
        }

        @JavascriptInterface
        fun updateHorizonTrack(jsonStr: String) {
            main.post {
                val m = runCatching { AnchorJson.parse(jsonStr) as? Map<*, *> }.getOrNull() ?: return@post
                val id = m["trackId"]?.toString().orEmpty()
                val deltaDone = (m["deltaDoneSlots"] as? Number)?.toInt() ?: 0
                var list = YumaoPrefs.longHorizonTracks(this@MainActivity)
                if (deltaDone > 0) {
                    list = MultiHorizonDagEngine.advanceTrackAndDagSlot(list, id, deltaDone)
                }
                list = MultiHorizonDagEngine.adjustTrackFlexibly(
                    tracks = list,
                    trackId = id,
                    deltaTargetSlots = (m["deltaTargetSlots"] as? Number)?.toInt() ?: 0,
                    shiftDeadlineDays = (m["shiftDeadlineDays"] as? Number)?.toInt() ?: 0,
                    newBreakpoint10s = m["lastBreakpoint10s"] as? String,
                    newBottleneck = m["bottleneckNote"] as? String,
                    toggleActive = (m["toggleActive"] as? Boolean) ?: false,
                )
                YumaoPrefs.saveLongHorizonTracks(this@MainActivity, list)
                YumaoPrefs.setActiveHorizonTrackId(this@MainActivity, id)
                pushStateToWebView()
            }
        }

        @JavascriptInterface
        fun createHorizonTrack(jsonStr: String) {
            main.post {
                val m = runCatching { AnchorJson.parse(jsonStr) as? Map<*, *> }.getOrNull() ?: return@post
                val title = m["title"]?.toString()?.trim().orEmpty()
                if (title.isEmpty()) return@post
                val total = ((m["totalTargetSlots"] as? Number)?.toInt() ?: 30).coerceIn(4, 500)
                val dl = m["deadlineDate"]?.toString()?.trim().orEmpty().ifBlank { "2026-12-31" }
                val bp = m["lastBreakpoint10s"]?.toString()?.trim().orEmpty()
                val id = "hz_${System.currentTimeMillis().toString(36)}"
                val node = HorizonMilestoneNode("${id}_m1", "① $title 起步段", total, 0, "ready")
                val item = HorizonTrackItem(
                    id = id,
                    monthKey = dl.take(7).ifBlank { YumaoDb.todayKey().take(7) },
                    title = title.take(40),
                    kind = "primary",
                    totalTargetSlots = total,
                    completedSlots = 0,
                    deadlineDate = dl,
                    hillPos = 25,
                    lastBreakpoint10s = bp,
                    milestones = listOf(node),
                )
                val updated = listOf(item) + YumaoPrefs.longHorizonTracks(this@MainActivity)
                YumaoPrefs.saveLongHorizonTracks(this@MainActivity, updated)
                YumaoPrefs.setActiveHorizonTrackId(this@MainActivity, id)
                Toast.makeText(this@MainActivity, "✓ 已创建长期轨道：${item.title}", Toast.LENGTH_SHORT).show()
                pushStateToWebView()
            }
        }

        @JavascriptInterface
        fun updateYearVision(jsonStr: String) {
            main.post {
                val m = runCatching { AnchorJson.parse(jsonStr) as? Map<*, *> }.getOrNull() ?: return@post
                val id = m["id"]?.toString().orEmpty()
                val title = m["title"]?.toString()?.trim().orEmpty()
                val slots = ((m["annualTargetSlots"] as? Number)?.toInt() ?: 1800).coerceIn(100, 6000)
                val cur = YumaoPrefs.yearVisionGoals(this@MainActivity).map { g ->
                    if (g.id == id || id.isBlank()) g.copy(title = title.ifBlank { g.title }, annualTargetSlots = slots) else g
                }
                YumaoPrefs.saveYearVisionGoals(this@MainActivity, cur)
                Toast.makeText(this@MainActivity, "✓ 年度目标已调整为 ${slots} 槽", Toast.LENGTH_SHORT).show()
                pushStateToWebView()
            }
        }

        @JavascriptInterface
        fun applyHorizonCatchUp(jsonStr: String) {
            main.post {
                val m = runCatching { AnchorJson.parse(jsonStr) as? Map<*, *> }.getOrNull() ?: return@post
                val trackId = m["trackId"]?.toString().orEmpty()
                val strategy = CatchUpStrategyKind.fromCode(m["strategy"]?.toString())
                val db = YumaoDb.get(this@MainActivity)
                val today = YumaoDb.todayKey()
                val res = MultiHorizonDagEngine.applyCatchUpStrategy(
                    tracks = YumaoPrefs.longHorizonTracks(this@MainActivity),
                    targetTrackId = trackId,
                    strategy = strategy,
                    recent7dVerifiedSlots = db.countRecentVerifiedSlots(7),
                    todayDateStr = today,
                )
                YumaoPrefs.saveLongHorizonTracks(this@MainActivity, res.updatedTracks)
                if (strategy == CatchUpStrategyKind.SPREAD_7D && res.suggestedExtraSlotsToday > 0) {
                    val tr = res.updatedTracks.firstOrNull { it.id == trackId }
                    val brick = ActionBrickTemplate(
                        id = "catchup_${System.currentTimeMillis().toString(36)}",
                        categoryCode = "drill",
                        categoryLabel = "追赶补槽",
                        title = "追赶：${tr?.title?.take(14) ?: "主线专项"}",
                        slotsCount = res.suggestedExtraSlotsToday.coerceIn(1, 3),
                        profileCode = WorkProfile.GENERAL_STUDY.code,
                        proofHint = "完成并交 15m 硬验收",
                    )
                    db.replaceTodaySlices(LegoBlockSchedulerEngine.appendBrickToQueue(db.listPlanSlices(today), brick, today), today)
                }
                if (res.geminiBrief.isNotBlank()) {
                    YumaoPrefs.armTextBriefGraceWindow(this@MainActivity, 90)
                    ScreenshotHandoffHelper.sendToGeminiMultimodal(this@MainActivity, res.geminiBrief, null)
                }
                Toast.makeText(this@MainActivity, res.message, Toast.LENGTH_LONG).show()
                pushStateToWebView()
            }
        }

        @JavascriptInterface
        fun fireGeminiRouter(routerCode: String) {
            main.post {
                YumaoPrefs.armTextBriefGraceWindow(this@MainActivity, 90)
                val kind = ContextRouterKind.fromCode(routerCode)
                val attachImg = kind == ContextRouterKind.VERIFY_15M
                val (_, msg) = GeminiLiveProbe.dispatchToGeminiViaRouter(this@MainActivity, kind, attachLatestScreenshot = attachImg)
                Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
            }
        }

        @JavascriptInterface
        fun fireBrainOsTrigger(scenarioCode: String) {
            main.post {
                val sc = GeminiTriggerScenario.fromCode(scenarioCode)
                val attachImg = sc == GeminiTriggerScenario.REMOTE_VERIFY_PHOTO
                val (_, msg) = GeminiLiveProbe.launchBrainOsTrigger(this@MainActivity, sc.code, attachLatestPhoto = attachImg)
                Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
            }
        }

        @JavascriptInterface
        fun getSmartImportDraftJson(): String {
            val clip = runCatching {
                (getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                    ?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this@MainActivity)?.toString().orEmpty()
            }.getOrDefault("")
            val harvested = YumaoPrefs.lastHarvestedRawText(this@MainActivity)
            val source = clip.ifBlank { harvested }
            val draft = GeminiBridgeParser.draftSmartImport(source)
            return AnchorJson.encode(
                linkedMapOf(
                    "mode" to draft.mode,
                    "focusAnchor12" to draft.focusAnchor12,
                    "pullbackMin" to draft.pullbackMin,
                    "allowAppQuery" to draft.allowAppQuery,
                    "allowMinutes" to draft.allowMinutes,
                    "verifyQuestion" to draft.verifyQuestion,
                    "tomorrowFirstStep" to draft.tomorrowFirstStep,
                    "challengeCode" to draft.challengeCode,
                    "sourceKind" to draft.sourceKind,
                    "rawPreview" to draft.rawPreview,
                ),
            )
        }

        @JavascriptInterface
        fun applySmartImportJson(jsonStr: String) {
            main.post {
                val m = runCatching { AnchorJson.parse(jsonStr) as? Map<*, *> }.getOrNull() ?: return@post
                val focus = m["focusAnchor12"]?.toString()?.trim().orEmpty().take(12)
                val mode = m["mode"]?.toString()?.trim().orEmpty().ifBlank { "专注" }
                val mins = ((m["pullbackMin"] as? Number)?.toInt() ?: 15).coerceIn(5, 60)
                val allowApp = m["allowAppQuery"]?.toString()?.trim().orEmpty()
                val verifyQ = m["verifyQuestion"]?.toString()?.trim().orEmpty()
                val code = m["challengeCode"]?.toString()?.trim().orEmpty()
                val startNow = (m["startNow"] as? Boolean) ?: false

                val order = GeminiDispatchOrder(
                    mode = mode,
                    allowAppQuery = allowApp,
                    allowMinutes = if (allowApp.isBlank()) 0 else mins.coerceAtMost(45),
                    focusAnchor12 = focus,
                    pullbackAfterMin = mins,
                    verifyQuestion = verifyQ,
                    tomorrowFirstStep = "",
                    rawLine = "智能导入：$mode | 焦点=$focus | 拉回=$mins",
                    harvestedAtMs = System.currentTimeMillis(),
                    challengeCode = code,
                )
                WindowOverlayGuard.applyHarvestedOrder(this@MainActivity, order)
                YumaoPrefs.clearLastHarvestedSnapshot(this@MainActivity)
                YumaoDb.get(this@MainActivity).logDispatchEvent(
                    channel = "gemini_smart_import",
                    target = focus.ifBlank { mode },
                    outcome = DispatchOutcome.COMPLETED,
                    verdictText = "智能导入生效 ($mode · ${mins}m)",
                )
                if (startNow) {
                    val label = focus.ifBlank { "智能导入切片" }
                    MicroBlockService.startOrResume(this@MainActivity, mins, label)
                    EntertainmentFreezeController.freezeBlacklist(this@MainActivity, "smart_import_start")
                }
                Toast.makeText(this@MainActivity, if (startNow) "✓ 已导入并立刻开跑 ${mins}m" else "✓ 智能导入已保存生效", Toast.LENGTH_SHORT).show()
                pushStateToWebView()
            }
        }

        @JavascriptInterface
        fun addRealTask72h(jsonStr: String) {
            main.post {
                val m = runCatching { AnchorJson.parse(jsonStr) as? Map<*, *> }.getOrNull() ?: return@post
                val raw = m["rawInput"]?.toString()?.trim().orEmpty()
                if (raw.isEmpty()) return@post
                val step = m["firstStep"]?.toString()?.trim().orEmpty()
                val row = YumaoDb.get(this@MainActivity).addRealWorldTask(raw, firstStepOverride = step)
                Toast.makeText(this@MainActivity, "✓ 已挂入 72h 雷达：${row.title}", Toast.LENGTH_SHORT).show()
                pushStateToWebView()
            }
        }

        @JavascriptInterface
        fun completeRealTask72h(taskId: String) {
            main.post {
                if (YumaoDb.get(this@MainActivity).completeRealWorldTask(taskId, "在四大部门工作舱销账完成")) {
                    Toast.makeText(this@MainActivity, "✓ 已销账 1 项 72h 现实事项", Toast.LENGTH_SHORT).show()
                    pushStateToWebView()
                }
            }
        }

        @JavascriptInterface
        fun setDesktopReclaimEnabled(enabledStr: String) {
            main.post {
                val en = enabledStr == "true" || enabledStr == "1"
                YumaoPrefs.setDesktopReclaimEnabled(this@MainActivity, en)
                Toast.makeText(this@MainActivity, if (en) "已开启专注期桌面自动收拢" else "已关闭桌面自动收拢", Toast.LENGTH_SHORT).show()
                pushStateToWebView(force = true)
            }
        }

        @JavascriptInterface
        fun setProgressiveFrictionEnabled(enabledStr: String) {
            main.post {
                val en = enabledStr == "true" || enabledStr == "1"
                YumaoPrefs.setProgressiveFrictionEnabled(this@MainActivity, en)
                Toast.makeText(this@MainActivity, if (en) "已开启点 App 连续渐进阻尼" else "已关闭渐进多击阻尼", Toast.LENGTH_SHORT).show()
                pushStateToWebView(force = true)
            }
        }

        @JavascriptInterface
        fun setFrictionBaseTapCount(countStr: String) {
            main.post {
                val cnt = (countStr.toIntOrNull() ?: 4).coerceIn(3, 8)
                YumaoPrefs.setFrictionBaseTapCount(this@MainActivity, cnt)
                Toast.makeText(this@MainActivity, "渐进确认基础点击次数已设为 $cnt 下", Toast.LENGTH_SHORT).show()
                pushStateToWebView(force = true)
            }
        }

        @JavascriptInterface
        fun toggleSanctuaryLauncherAlias() {
            main.post {
                val next = !YumaoPrefs.sanctuaryLauncherAliasEnabled(this@MainActivity)
                YumaoPrefs.setSanctuaryLauncherAliasEnabled(this@MainActivity, next)
                runCatching {
                    val cn = android.content.ComponentName(packageName, "$packageName.ui.SanctuaryHomeLauncherAlias")
                    val mode = if (next) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                    packageManager.setComponentEnabledSetting(cn, mode, PackageManager.DONT_KILL_APP)
                }
                Toast.makeText(
                    this@MainActivity,
                    if (next) "已启用时之轮专注桌面入口（请在系统默认桌面里选语锚）" else "已还原普通系统桌面",
                    Toast.LENGTH_LONG,
                ).show()
                if (next) {
                    runCatching { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
                }
                pushStateToWebView(force = true)
            }
        }

        @JavascriptInterface
        fun withdrawBreakForApp(pkg: String) {
            main.post {
                val cleanPkg = pkg.trim()
                if (cleanPkg.isEmpty()) return@post
                val db = YumaoDb.get(this@MainActivity)
                val day = YumaoDb.todayKey()
                val vTotal = db.countTodayVerificationUnits(day).first
                val bal = YumaoPrefs.breakBankBalanceMin(this@MainActivity)
                val verdict = LegoBlockSchedulerEngine.evaluateFlexibleSlotVaultGate(
                    verifiedSlotsToday = vTotal,
                    dailyTargetSlots = YumaoPrefs.dailyTargetSlots(this@MainActivity),
                    slotsPerPass = YumaoPrefs.slotsPerWithdrawPass(this@MainActivity),
                    withdrawsUsedToday = YumaoPrefs.todayWithdrawPassesUsed(this@MainActivity, day),
                    bankBalanceMin = bal,
                )
                if (!verdict.canWithdraw) {
                    Toast.makeText(this@MainActivity, verdict.reason, Toast.LENGTH_LONG).show()
                    return@post
                }
                if (verdict.remainingPasses <= 0 && bal <= 0) {
                    Toast.makeText(this@MainActivity, "放风余额不足 1 分钟", Toast.LENGTH_SHORT).show()
                    return@post
                }
                val grantMin = if (verdict.remainingPasses > 0) maxOf(10, minOf(15, bal)) else minOf(10, bal)
                val deductMin = minOf(grantMin, bal)
                val lbl = resolveAppLabel(cleanPkg)
                YumaoPrefs.incrementTodayWithdrawPassesUsed(this@MainActivity, day)
                YumaoPrefs.addBreakBankMinutes(this@MainActivity, -deductMin)
                YumaoPrefs.setMandatoryTakeoverPending(this@MainActivity, false)
                YumaoPrefs.clearEscalationState(this@MainActivity, System.currentTimeMillis())
                MicroBlockService.stop(this@MainActivity)
                EntertainmentFreezeController.grantTimedPassForApp(
                    this@MainActivity, cleanPkg, lbl, grantMin, "entertainment", "阶梯验收券单放风",
                ) { ok, detail ->
                    main.post {
                        if (ok) {
                            val li = packageManager.getLaunchIntentForPackage(cleanPkg)?.apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                            }
                            if (li != null) {
                                runCatching { startActivity(li) }
                            }
                            Toast.makeText(this@MainActivity, "已放行并直达「$lbl」${grantMin}m，到点自动收回", Toast.LENGTH_LONG).show()
                        } else {
                            Toast.makeText(this@MainActivity, detail, Toast.LENGTH_LONG).show()
                        }
                        pushStateToWebView(force = true)
                    }
                }
            }
        }

        @JavascriptInterface
        fun runSelfCheckJsonAsync() {
            RuntimeSelfCheckRunner.runDiagnosticAsync(this@MainActivity, pingApiIfConfigured = false) { report ->
                val payload = AnchorJson.encode(
                    linkedMapOf(
                        "versionName" to report.versionName,
                        "passCount" to report.passCount,
                        "warnCount" to report.warnCount,
                        "failCount" to report.failCount,
                        "markdownReport" to report.markdownReport,
                        "items" to report.items.map { it ->
                            linkedMapOf(
                                "title" to it.title,
                                "severity" to it.severity.tag,
                                "summary" to it.summary,
                                "fixHint" to it.fixHint,
                            )
                        },
                    ),
                )
                main.post {
                    if (this@MainActivity::webView.isInitialized && webReady && !isDestroyed) {
                        val arg = AnchorJson.encode(payload)
                        webView.evaluateJavascript("window.onSelfCheckResult && window.onSelfCheckResult($arg);", null)
                    }
                }
            }
        }

        @JavascriptInterface
        fun copyTextToClipboard(raw: String) {
            main.post {
                runCatching {
                    (getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                        ?.setPrimaryClip(ClipData.newPlainText("语锚自检报告", raw))
                    Toast.makeText(this@MainActivity, "已复制到剪贴板", Toast.LENGTH_SHORT).show()
                }
            }
        }

        @JavascriptInterface
        fun shufflePortalCard() {
            main.post {
                portalForceCardCode = ""
                portalSeed = System.currentTimeMillis()
                portalQuiz = runCatching { YumaoDb.get(this@MainActivity).pickNextQuizQuestion(emptySet()) }.getOrNull()
                portalCurrentCard = null
                pushStateToWebView(force = true)
            }
        }

        @JavascriptInterface
        fun selectPortalCard(code: String) {
            main.post {
                portalForceCardCode = code.trim()
                portalCurrentCard = null
                pushStateToWebView(force = true)
            }
        }

        @JavascriptInterface
        fun answerPortalQuiz(correctStr: String) {
            val q = portalQuiz ?: return
            val ok = correctStr == "true" || correctStr == "1"
            uiJsonExec.execute {
                runCatching {
                    YumaoDb.get(this@MainActivity).recordQuizAttempt(q.id, ok)
                    if (ok) YumaoPrefs.addBreakBankMinutes(this@MainActivity, 1)
                }
            }
        }

        @JavascriptInterface
        fun savePcFunnelQuickConfig(host: String, port: Int, token: String, autoSync: Boolean) {
            main.post {
                val cur = YumaoPrefs.tailscaleBridgeConfig(this@MainActivity)
                val rawPaste = when {
                    token.contains("http") || token.contains("主机") || token.contains("Token") || token.contains("：") || token.contains(":") -> token
                    host.contains("http") || host.contains("/mcp/") || host.contains("/ui/") -> host
                    else -> ""
                }
                val parsed = TailscaleBridgeProtocol.parseQuickPairingInput(
                    raw = rawPaste,
                    fallbackHost = host.ifBlank { cur.host },
                    fallbackPort = port,
                )
                val cleanHost = if (parsed.matchedTriadOrUrl) parsed.host else TailscaleBridgeProtocol.normalizeHost(host)
                val cleanPort = if (parsed.matchedTriadOrUrl) parsed.port else port.coerceIn(1, 65535)
                val cleanToken = (if (parsed.matchedTriadOrUrl) parsed.token else token.trim()).ifBlank { cur.authToken }
                val effectiveAuto = if (parsed.matchedTriadOrUrl) true else autoSync
                val next = cur.copy(
                    host = cleanHost,
                    obsidianBridgePort = cleanPort,
                    authToken = cleanToken,
                    autoSyncEnabled = effectiveAuto,
                )
                YumaoPrefs.saveTailscaleBridgeConfig(this@MainActivity, next)
                TailscaleBridgeClient.ensureSseStreamRunning(this@MainActivity)
                Toast.makeText(this@MainActivity, "✓ 已保存电脑中枢配置 ($cleanHost:${next.obsidianBridgePort})，正在同步…", Toast.LENGTH_SHORT).show()
                TailscaleBridgeClient.syncToObsidianPcAsync(this@MainActivity) { _, msg ->
                    main.post {
                        Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
                        pushStateToWebView(force = true)
                    }
                }
            }
        }

        @JavascriptInterface
        fun savePortalHorizonEdit(jsonStr: String) {
            main.post {
                val m = runCatching { AnchorJson.parse(jsonStr) as? Map<*, *> }.getOrNull() ?: return@post
                val today = YumaoDb.todayKey()
                val wk = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HierarchicalHorizonEngine.isoWeekKey(
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HierarchicalHorizonEngine.parseDayOrToday(today),
                )
                val weekOne = (m["weekOneThing"] as? String).orEmpty().trim()
                val dayNote = (m["todayPlanNote"] as? String).orEmpty().trim()
                val bp = (m["breakpoint10s"] as? String).orEmpty().trim()
                val prevWp = YumaoPrefs.weekPlanFor(this@MainActivity, wk)
                    ?: io.github.ccch1mneyyy.dsh_app.fish.anchor.core.WeekPlanRecord(weekKey = wk)
                val dayMap = prevWp.dayNotes.toMutableMap()
                if (dayNote.isNotEmpty()) dayMap[today] = dayNote
                YumaoPrefs.saveWeekPlan(
                    this@MainActivity,
                    prevWp.copy(focusOneThing = weekOne.ifBlank { prevWp.focusOneThing }, dayNotes = dayMap),
                )
                if (bp.isNotEmpty()) {
                    val tracks = YumaoPrefs.longHorizonTracks(this@MainActivity)
                    val activeId = YumaoPrefs.activeHorizonTrackId(this@MainActivity)
                    YumaoPrefs.saveLongHorizonTracks(
                        this@MainActivity,
                        tracks.map { t -> if (t.id == activeId) t.copy(lastBreakpoint10s = bp) else t },
                    )
                    YumaoPrefs.setPinnedFocusAnchor12(this@MainActivity, bp.take(12))
                }
                Toast.makeText(this@MainActivity, "已保存本周/今日焦点与断点", Toast.LENGTH_SHORT).show()
                pushStateToWebView(force = true)
            }
        }

        @JavascriptInterface
        fun savePortalJournal(jsonStr: String) {
            main.post {
                val m = runCatching { AnchorJson.parse(jsonStr) as? Map<*, *> }.getOrNull() ?: return@post
                val today = YumaoDb.todayKey()
                val sc = ((m["energyScore"] as? Number)?.toInt() ?: 3).coerceIn(1, 5)
                val sum = (m["summaryLine"] as? String).orEmpty().trim()
                val tom = (m["tomorrowFirst10s"] as? String).orEmpty().trim()
                val prev = YumaoPrefs.dayJournalFor(this@MainActivity, today)
                YumaoPrefs.saveDayJournal(
                    this@MainActivity,
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayJournalNote(
                        dayKey = today,
                        focusLine = prev?.focusLine?.ifBlank { YumaoPrefs.pinnedFocusAnchor12(this@MainActivity) } ?: YumaoPrefs.pinnedFocusAnchor12(this@MainActivity),
                        energyScore = sc,
                        summaryLine = if (m.containsKey("summaryLine")) sum else prev?.summaryLine.orEmpty(),
                    ),
                )
                if (tom.isNotEmpty()) YumaoPrefs.setLastTomorrowFirst10s(this@MainActivity, tom)
                Toast.makeText(this@MainActivity, "已保存精力评分 ($sc/5) 与今日复盘", Toast.LENGTH_SHORT).show()
                pushStateToWebView(force = true)
            }
        }

        @JavascriptInterface
        fun saveTelemetryConfig(repo: String, token: String, enabled: Boolean) {
            main.post {
                val validRepo = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TelemetryBlackboxEngine.validateRepoSlug(repo)
                if (validRepo == null) {
                    Toast.makeText(this@MainActivity, "私有仓格式应为 用户名/仓库名（例如 aozhenyu666-cmyk/fish-anchor-telemetry）", Toast.LENGTH_LONG).show()
                    return@post
                }
                YumaoPrefs.setTelemetryGithubRepo(this@MainActivity, validRepo)
                if (token.trim().isNotEmpty()) {
                    YumaoPrefs.setTelemetryGithubToken(this@MainActivity, token.trim())
                }
                YumaoPrefs.setTelemetryAutoPushEnabled(this@MainActivity, enabled)
                Toast.makeText(this@MainActivity, "✓ 私有仓黑匣子配置已保存", Toast.LENGTH_SHORT).show()
                pushStateToWebView(force = true)
            }
        }

        @JavascriptInterface
        fun pushTelemetryNow() {
            Toast.makeText(this@MainActivity, "正在打包今日数据并上传私有仓...", Toast.LENGTH_SHORT).show()
            TelemetryBlackbox.pushTodayToGitHubAsync(this@MainActivity, force = true) { ok, msg ->
                main.post {
                    Toast.makeText(this@MainActivity, (if (ok) "✓ " else "✗ ") + msg, Toast.LENGTH_LONG).show()
                    pushStateToWebView(force = true)
                }
            }
        }

        @JavascriptInterface
        fun setAcousticBridgeEnabled(enabledStr: String) {
            main.post {
                val en = enabledStr == "true" || enabledStr == "1"
                YumaoPrefs.setAcousticBridgeEnabled(this@MainActivity, en)
                Toast.makeText(this@MainActivity, if (en) "已开启声学桥（仅亮屏且无耳机且 Live 在线时）" else "已关闭声学外放唤醒", Toast.LENGTH_SHORT).show()
                pushStateToWebView(force = true)
            }
        }

        @JavascriptInterface
        fun drillAcousticBridge() {
            val res = io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoVoiceSpeaker.speakAcousticToGeminiLive(
                this@MainActivity,
                io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AcousticCueKind.SLICE_DUE_VERIFY,
            )
            main.post {
                Toast.makeText(
                    this@MainActivity,
                    if (res.allowSpeak) "✓ 已触发声学桥：${res.spokenDirective}" else "闸门拦截：${res.skipReason}",
                    Toast.LENGTH_LONG,
                ).show()
            }
        }

        @JavascriptInterface
        fun sendGeminiSkill(skillCode: String) {
            uiJsonExec.execute {
                runCatching {
                    val today = YumaoDb.todayKey()
                    val db = YumaoDb.get(this@MainActivity)
                    val usage = db.summarizeDays(3).firstOrNull { it.day == today }
                    val openCount = db.listTodaySlices(today).count { it.status != "done" }
                    val urgent = db.listOpenRealTasks(1).firstOrNull()?.title.orEmpty()
                    val anchor = YumaoPrefs.pinnedFocusAnchor12(this@MainActivity)
                    val kind = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiSkillKind.fromCode(skillCode)
                    val packet = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiSkillFirmware.buildSkillPrompt(
                        kind = kind,
                        focusAnchor12 = anchor,
                        studyMinToday = usage?.studyMin ?: 0,
                        openSlicesCount = openCount,
                        urgentRealTaskTitle = urgent,
                    )
                    TelemetryBlackbox.recordEvent(this@MainActivity, "gemini_skill_${kind.code}")
                    main.post {
                        YumaoPrefs.armTextBriefGraceWindow(this@MainActivity, 90)
                        val (_, msg) = GeminiLiveProbe.copyContextAndLaunchGemini(this@MainActivity, extraScenario = packet)
                        Toast.makeText(this@MainActivity, "已装载「${kind.badge}」Skill 并跳转 Gemini：$msg", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        @JavascriptInterface
        fun quickBootstrap3Slices() {
            uiJsonExec.execute {
                runCatching {
                    val db = YumaoDb.get(this@MainActivity)
                    val today = YumaoDb.todayKey()
                    var q = db.listPlanSlices(today)
                    if (q.none { it.status != "done" }) {
                        for (bk in LegoBlockSchedulerEngine.DEFAULT_BRICKS.take(3)) {
                            q = LegoBlockSchedulerEngine.appendBrickToQueue(q, bk, today)
                        }
                        db.replaceTodaySlices(q, today)
                    }
                    val firstOpen = q.firstOrNull { it.status != "done" }
                    val targetTitle = firstOpen?.title ?: "10m 最小起手"
                    YumaoPrefs.setPinnedFocusAnchor12(this@MainActivity, targetTitle.take(12))
                    main.post {
                        MicroBlockService.startOrResume(this@MainActivity, 10, targetTitle)
                        Toast.makeText(this@MainActivity, "✓ 已生成 3 块 10m 起手计划并开跑第 1 块", Toast.LENGTH_SHORT).show()
                        pushStateToWebView(force = true)
                    }
                }
            }
        }

        @JavascriptInterface
        fun copyTodayTelemetryJson() {
            uiJsonExec.execute {
                val (day, json) = TelemetryBlackbox.buildEnrichedTodayJsonSync(this@MainActivity)
                main.post {
                    runCatching {
                        (getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                            ?.setPrimaryClip(ClipData.newPlainText("FishAnchor Telemetry $day", json))
                        Toast.makeText(this@MainActivity, "✓ 已复制今日黑匣子 JSON ($day)", Toast.LENGTH_SHORT).show()
                    }
                    pushStateToWebView(force = true)
                }
            }
        }

        // ==================== V26.12.0 Companion OS Unified Bridge ====================

        @JavascriptInterface
        fun getCompanionOsSnapshotJson(selectedDayKey: String, monthKey: String): String {
            return runCatching {
                buildCompanionOsSnapshotJsonUnsafe(selectedDayKey, monthKey)
            }.getOrElse { ex ->
                TelemetryBlackbox.recordWebError(this@MainActivity, "cockpit_snapshot", ex.message ?: ex.javaClass.simpleName)
                AnchorJson.encode(
                    mapOf(
                        "todayKey" to YumaoDb.todayKey(),
                        "selectedDayKey" to selectedDayKey.ifBlank { YumaoDb.todayKey() },
                        "monthKey" to monthKey.ifBlank { YumaoDb.todayKey().take(7) },
                        "dayMode" to mapOf("modeLabel" to "安全降级", "windowLabel" to "默认", "minuteOfDay" to 720, "isWeekend" to false, "isBusyWindow" to false),
                        "blocks" to emptyList<Any>(),
                        "echoes" to emptyList<Any>(),
                        "inputQueue" to emptyList<Any>(),
                        "tuningLogs" to emptyList<Any>(),
                        "weekBars" to emptyList<Any>(),
                        "blacklistApps" to emptyList<Any>(),
                        "health" to emptyMap<String, Any>(),
                    ),
                )
            }
        }

        private fun buildCompanionOsSnapshotJsonUnsafe(selectedDayKey: String, monthKey: String): String {
            val app = applicationContext ?: this@MainActivity
            val db = YumaoDb.get(app)
            val now = System.currentTimeMillis()
            val today = YumaoDb.todayKey(now)
            val day = selectedDayKey.trim().ifBlank { today }
            val ym = monthKey.trim().ifBlank { day.take(7) }
            val policy = io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore.load(app)
            val dayMode = io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore.currentDayMode(app, now)
            val health = io.github.ccch1mneyyy.dsh_app.fish.anchor.service.SelfDiagnosticCollector.collectHealthMap(app)
            val blocksDay = db.listScheduleBlocksForDay(day)
            val recentBlocks = db.listRecentScheduleBlocks(35, now)
            val dayCounts = recentBlocks.filter { it.dayKey.startsWith(ym) }
                .groupingBy { it.dayKey }.eachCount()
            val blSet = YumaoPrefs.blacklistPackages(app).toSet()
            val todaySum = db.summarizeDays(1).firstOrNull()
            val entTodaySec = maxOf(
                io.github.ccch1mneyyy.dsh_app.fish.anchor.service.A11yUsageStopwatch.getTodayTotalEntertainmentSec(app, blSet, now),
                (todaySum?.entertainmentMin ?: 0) * 60,
            )
            val entCapMin = if (dayMode.isWeekend) policy.threeTier.weekendEntDailyHardCapMin else policy.threeTier.workdayEntDailyHardCapMin
            val cdUntil = YumaoPrefs.globalRedeemCooldownUntilWallMs(app)
            val cdRemMin = if (now < cdUntil) ((cdUntil - now + 59_999L) / 60_000L).toInt().coerceAtLeast(1) else 0
            val bankMin = YumaoPrefs.breakBankBalanceMin(app)
            val quote5 = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RewardRedemptionEngine.quote(
                requestedPassMin = 5,
                currentBankMin = bankMin,
                dayMode = dayMode,
                policy = policy,
                entTotalTodaySec = entTodaySec,
                globalRedeemCooldownUntilMs = cdUntil,
                nowMs = now,
            )
            val openEchoes = db.listOpenEchoItems(12)
            val inputQ = db.listInputQueue(limit = 20)
            val tuningLogs = db.listRecentPredictionTuningLogs(10)
            val incidents = db.listRecentDiagnosticIncidents(20)
            val missedCount = recentBlocks.count {
                it.status == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ScheduleBlockStatus.MISSED ||
                    it.status == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ScheduleBlockStatus.RESCHEDULED
            }
            val openTodayBlocks = db.listScheduleBlocksForDay(today).filter {
                it.status != io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ScheduleBlockStatus.VERIFIED
            }
            val sceneKind = when {
                dayMode.minuteOfDay < 11 * 60 -> "morning"
                dayMode.minuteOfDay >= 20 * 60 + 30 -> "evening"
                missedCount >= 2 -> "backlog"
                else -> "drill"
            }
            val sceneTpl = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ScheduleStateMachineEngine.buildDynamicSceneTemplate(
                kind = sceneKind,
                dayKey = today,
                dayMode = dayMode,
                openBlocks = openTodayBlocks,
                missedCount = missedCount,
                openEchoes = openEchoes,
                policy = policy,
            )
            val weekSums = db.summarizeDays(7)
            val weekBars = (0..6).map { offset ->
                val dk = YumaoDb.todayKey(now - (6 - offset) * 86_400_000L)
                val sm = weekSums.firstOrNull { it.day == dk }?.studyMin ?: 0
                mapOf("day" to dk, "min" to sm)
            }
            val blApps = blSet.take(8).map { pkg ->
                val lbl = runCatching {
                    packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
                }.getOrDefault(pkg.substringAfterLast('.'))
                mapOf("pkg" to pkg, "label" to lbl)
            }
            val payload = linkedMapOf<String, Any?>(
                "todayKey" to today,
                "selectedDayKey" to day,
                "monthKey" to ym,
                "dayMode" to dayMode.toMap(),
                "policy" to policy.toMap(),
                "policyHistory" to io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore.listHistoryVersions(app),
                "health" to health,
                "blocks" to blocksDay.map { it.toMap() },
                "dayCounts" to dayCounts,
                "echoes" to openEchoes.map { it.toMap() },
                "inputQueue" to inputQ.map { it.toMap() },
                "tuningLogs" to tuningLogs.map { it.toMap() },
                "incidentsCount" to incidents.size,
                "recentIncidents" to incidents.take(6).map { it.toMap() },
                "bankMin" to bankMin,
                "studyTodayMin" to (todaySum?.studyMin ?: 0),
                "entTodayMin" to (entTodaySec / 60),
                "entCapMin" to entCapMin,
                "globalCooldownRemMin" to cdRemMin,
                "redeemQuote5" to mapOf(
                    "allowed" to quote5.allowed,
                    "grantedMin" to quote5.grantedPassMin,
                    "costMin" to quote5.bankCostMin,
                    "rateLabel" to quote5.rateLabel,
                    "rejectReason" to quote5.rejectReason,
                ),
                "sceneTemplate" to sceneTpl.toMap(),
                "weekBars" to weekBars,
                "blacklistApps" to blApps,
                "apiConfigured" to YumaoPrefs.apiKey(app).isNotBlank(),
                "apiModel" to YumaoPrefs.apiModel(app),
                "obsidianBound" to YumaoPrefs.obsidianSafTreeUri(app).isNotBlank(),
                "obsidianIndexedCount" to db.listObsidianIndexRows(500).size,
                "doneTodayCount" to db.listScheduleBlocksForDay(today).count { it.status == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ScheduleBlockStatus.VERIFIED },
                "totalTodayCount" to db.listScheduleBlocksForDay(today).size,
                "verifiedUnitsToday" to db.countTodayVerificationUnits(today).first,
            )
            return AnchorJson.encode(payload)
        }

        @JavascriptInterface
        fun setDayModeOverrideV2612(modeCode: String): String {
            val app = applicationContext ?: this@MainActivity
            val mode = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayModeOverride.fromCode(modeCode)
            val saved = io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore.setDayModeOverride(app, mode, 24)
            runOnUiThread {
                Toast.makeText(this@MainActivity, "已切换唯一真相源：${mode.label}（v${saved.version}）", Toast.LENGTH_SHORT).show()
            }
            return AnchorJson.encode(io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore.currentDayMode(app).toMap())
        }

        @JavascriptInterface
        fun createScheduleBlockV2612(jsonPayload: String): String {
            val app = applicationContext ?: this@MainActivity
            val db = YumaoDb.get(app)
            val now = System.currentTimeMillis()
            val today = YumaoDb.todayKey(now)
            val m = runCatching { AnchorJson.parse(jsonPayload) as? Map<*, *> }.getOrNull() ?: emptyMap<Any?, Any?>()
            val startMin = ((m["startMin"] as? Number)?.toInt() ?: (9 * 60)).coerceIn(0, 23 * 60 + 40)
            val dur = ((m["expectedMin"] as? Number)?.toInt() ?: 25).coerceIn(10, 90)
            val row = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ScheduleBlockRow(
                id = (m["id"] as? String).orEmpty().ifBlank { "blk_${now}_${(100..999).random()}" },
                dayKey = (m["dayKey"] as? String).orEmpty().ifBlank { today },
                startMin = startMin,
                endMin = (startMin + dur).coerceAtMost(23 * 60 + 59),
                title = (m["title"] as? String).orEmpty().trim(),
                projectTag = (m["projectTag"] as? String).orEmpty().ifBlank { "主线" },
                targetPkg = (m["targetPkg"] as? String).orEmpty().trim(),
                expectedMin = dur,
                expectedOutcome = (m["expectedOutcome"] as? String).orEmpty().trim(),
                assumedRisk = (m["assumedRisk"] as? String).orEmpty().trim(),
                acceptanceCriteria = (m["acceptanceCriteria"] as? String).orEmpty().trim(),
                sourceQueueId = (m["sourceQueueId"] as? String).orEmpty().trim(),
                updatedMs = now,
            )
            val force = (m["forceConfirm"] as? Boolean) == true
            val existing = db.listScheduleBlocksForDay(row.dayKey)
            val verdict = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ScheduleStateMachineEngine.interrogateScheduleDraft(row, existing)
            if (!verdict.passed && !force) {
                return AnchorJson.encode(mapOf("saved" to false, "verdict" to verdict.toMap()))
            }
            db.upsertScheduleBlock(row)
            return AnchorJson.encode(mapOf("saved" to true, "block" to row.toMap(), "verdict" to verdict.toMap()))
        }

        @JavascriptInterface
        fun replanTodayBlocksV2612(): String {
            val app = applicationContext ?: this@MainActivity
            val db = YumaoDb.get(app)
            val now = System.currentTimeMillis()
            val today = YumaoDb.todayKey(now)
            val dm = io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore.currentDayMode(app, now)
            val cur = db.listScheduleBlocksForDay(today)
            val replanned = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ScheduleStateMachineEngine.replanRemainingBlocks(
                cur,
                anchorMin = dm.minuteOfDay + 5,
                nowMs = now,
            )
            replanned.forEach { db.upsertScheduleBlock(it) }
            return AnchorJson.encode(mapOf("ok" to true, "blocks" to replanned.map { it.toMap() }))
        }

        @JavascriptInterface
        fun setScheduleBlockStatusV2612(blockId: String, statusCode: String, actualMin: Int, actualOutcome: String, missReason: String): String {
            val app = applicationContext ?: this@MainActivity
            val db = YumaoDb.get(app)
            val now = System.currentTimeMillis()
            val today = YumaoDb.todayKey(now)
            val target = db.listRecentScheduleBlocks(30, now).firstOrNull { it.id == blockId }
                ?: return AnchorJson.encode(mapOf("ok" to false, "msg" to "未找到时段块"))
            val nextStatus = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ScheduleBlockStatus.fromCode(statusCode)
            val updated = target.copy(
                status = nextStatus,
                actualMin = actualMin.coerceAtLeast(0),
                actualOutcome = actualOutcome.trim(),
                missReason = missReason.trim(),
                updatedMs = now,
            )
            db.upsertScheduleBlock(updated)
            if (nextStatus == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ScheduleBlockStatus.MISSED ||
                nextStatus == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ScheduleBlockStatus.RESCHEDULED
            ) {
                db.upsertEchoItem(
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EchoQueueItem(
                        id = "echo_blk_${blockId}_${now % 10000}",
                        originType = "schedule",
                        topicTags = updated.projectTag,
                        correctionRule = "防再犯「${updated.title.take(22)}」：上次偏离原因=${missReason.ifBlank { "启动拖延" }}",
                        followUpQuestion = "下次把这块砍到 15m 怎么开场？",
                        priority = 4,
                        createdMs = now,
                    ),
                )
            } else if (nextStatus == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ScheduleBlockStatus.VERIFIED) {
                YumaoPrefs.addBreakBankMinutes(app, 3)
                YumaoDb.persistAsync {
                    LifeLedgerExporter.distillAndIndexNoteSync(
                        app,
                        title = updated.title,
                        projectTag = updated.projectTag,
                        tags = listOf(updated.projectTag, "verified"),
                        blocksSummary = listOf("${updated.timeRangeLabel()} ${updated.title}（预期${updated.expectedMin}m / 实际${updated.actualMin}m）"),
                        predictionDeltaNote = "预期 ${updated.expectedMin}m vs 实际 ${updated.actualMin}m：${updated.actualOutcome.ifBlank { "按验收完成" }}",
                        reflectionText = "",
                    )
                }
            }
            return AnchorJson.encode(mapOf("ok" to true, "day" to today))
        }

        @JavascriptInterface
        fun launchStudyAppForBlockV2612(blockId: String) {
            val app = applicationContext ?: this@MainActivity
            val db = YumaoDb.get(app)
            val target = db.listRecentScheduleBlocks(14).firstOrNull { it.id == blockId }
            val pkg = target?.targetPkg.orEmpty().trim()
            runOnUiThread {
                if (pkg.isNotBlank()) {
                    val li = packageManager.getLaunchIntentForPackage(pkg)?.apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    if (li != null) {
                        runCatching { startActivity(li) }
                        Toast.makeText(this@MainActivity, "已主动拉起 ${target?.title.orEmpty()}", Toast.LENGTH_SHORT).show()
                        return@runOnUiThread
                    }
                }
                startActivity(Intent(this@MainActivity, FocusSanctuaryActivity::class.java))
            }
        }

        @JavascriptInterface
        fun enqueueInputItemV2612(sourceType: String, rawText: String): String {
            val clean = rawText.trim()
            if (clean.isBlank()) return AnchorJson.encode(mapOf("ok" to false, "msg" to "内容为空"))
            val app = applicationContext ?: this@MainActivity
            val now = System.currentTimeMillis()
            val row = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.InputQueueRow(
                id = "iq_${now}_${(100..999).random()}",
                sourceType = sourceType.ifBlank { "manual" },
                rawContent = clean,
                targetDayKey = YumaoDb.todayKey(now),
                status = "pending",
                createdMs = now,
            )
            YumaoDb.get(app).upsertInputQueueItem(row)
            return AnchorJson.encode(mapOf("ok" to true, "item" to row.toMap()))
        }

        @JavascriptInterface
        fun triageInputItemV2612(queueId: String) {
            val app = applicationContext ?: this@MainActivity
            val db = YumaoDb.get(app)
            val row = db.listInputQueue(limit = 60).firstOrNull { it.id == queueId } ?: return
            YumaoApiAgent.parseInputQueueItemWithAiAsync(app, row.rawContent) { _, card, note ->
                val now = System.currentTimeMillis()
                db.upsertInputQueueItem(row.copy(extractedJson = AnchorJson.encode(card.toMap()), status = "converted"))
                val blk = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ScheduleBlockRow(
                    id = "blk_iq_${now}_${(10..99).random()}",
                    dayKey = card.dayKey,
                    startMin = (io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore.currentDayMode(app, now).minuteOfDay + 10).coerceAtMost(23 * 60),
                    endMin = (io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore.currentDayMode(app, now).minuteOfDay + 10 + card.expectedMin).coerceAtMost(23 * 60 + 55),
                    title = card.title,
                    projectTag = card.projectTag,
                    targetPkg = card.targetPkg,
                    expectedMin = card.expectedMin,
                    assumedRisk = card.assumedRisk,
                    acceptanceCriteria = card.acceptanceCriteria,
                    sourceQueueId = row.id,
                    updatedMs = now,
                )
                db.upsertScheduleBlock(blk)
                runOnUiThread {
                    Toast.makeText(this@MainActivity, "$note → 已生成时段卡「${card.title}」", Toast.LENGTH_LONG).show()
                    webView.evaluateJavascript("window.onCompanionRefreshNeeded && window.onCompanionRefreshNeeded()", null)
                }
            }
        }

        @JavascriptInterface
        fun digestEchoItemV2612(echoId: String) {
            YumaoDb.get(applicationContext ?: this@MainActivity).markEchoDigested(echoId)
        }

        @JavascriptInterface
        fun searchGlobalKnowledgeV2612(queryText: String): String {
            val app = applicationContext ?: this@MainActivity
            val db = YumaoDb.get(app)
            val notes = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ObsidianIndexEngine.rankRelated(
                db.listObsidianIndexRows(200),
                queryText,
                limit = 6,
            ).map { it.toMap() }
            val qLow = queryText.trim().lowercase()
            val blocks = db.listRecentScheduleBlocks(30).filter {
                qLow.isEmpty() || it.title.lowercase().contains(qLow) || it.projectTag.lowercase().contains(qLow)
            }.take(6).map { it.toMap() }
            val echoes = db.listOpenEchoItems(30).filter {
                qLow.isEmpty() || it.correctionRule.lowercase().contains(qLow) || it.topicTags.lowercase().contains(qLow)
            }.take(5).map { it.toMap() }
            return AnchorJson.encode(mapOf("notes" to notes, "blocks" to blocks, "echoes" to echoes))
        }

        @JavascriptInterface
        fun redeemRewardAppV2612(pkg: String, label: String, requestedMin: Int) {
            val app = applicationContext ?: this@MainActivity
            EntertainmentFreezeController.redeemAndLaunchApp(app, pkg, label, requestedMin) { ok, msg ->
                runOnUiThread {
                    Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
                    webView.evaluateJavascript("window.onCompanionRefreshNeeded && window.onCompanionRefreshNeeded()", null)
                }
            }
        }

        @JavascriptInterface
        fun rollbackHotPolicyV2612(): String {
            val app = applicationContext ?: this@MainActivity
            val restored = io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore.rollbackPrevious(app)
            val msg = if (restored != null) "已回滚并生成 v${restored.version}（${restored.changeReason}）" else "当前无更早历史版本可回滚"
            runOnUiThread { Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show() }
            return AnchorJson.encode(mapOf("ok" to (restored != null), "msg" to msg))
        }

        @JavascriptInterface
        fun updateHotPolicyBlockMinV2612(newMin: Int) {
            val app = applicationContext ?: this@MainActivity
            val cur = io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore.load(app)
            val saved = io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore.save(
                app,
                cur.copy(defaultBlockMin = newMin.coerceIn(10, 60)),
                updatedBy = "user",
                changeReason = "手动调整默认原子块时长 ${cur.defaultBlockMin}m → ${newMin}m",
            )
            runOnUiThread { Toast.makeText(this@MainActivity, "热配置已更新 v${saved.version}", Toast.LENGTH_SHORT).show() }
        }

        @JavascriptInterface
        fun runDailyEvolutionTuningV2612(): String {
            val app = applicationContext ?: this@MainActivity
            val db = YumaoDb.get(app)
            val now = System.currentTimeMillis()
            val cur = io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore.load(app)
            val recent = db.listRecentScheduleBlocks(7, now)
            val bypassCnt = db.listRecentDiagnosticIncidents(60).count { it.category == "lock_bypass" }
            val prop = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PredictionEvolutionEngine.computeDailyTuningProposal(recent, bypassCnt, cur)
            var afterVer = cur.version
            if (prop.shouldApply && cur.autoTuneEnabled) {
                val applied = io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore.save(
                    app,
                    prop.patchedPolicy,
                    updatedBy = "auto_tuner",
                    changeReason = prop.changeReason,
                )
                afterVer = applied.version
            }
            val logRow = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PredictionTuningRow(
                id = "tune_${now}",
                dayKey = YumaoDb.todayKey(now),
                domain = prop.domain,
                predictionJson = AnchorJson.encode(mapOf("defaultBlockMin" to cur.defaultBlockMin, "busyCdMin" to cur.redemption.busyGlobalCooldownMin)),
                actualJson = AnchorJson.encode(mapOf("bypassCount" to bypassCnt, "sampleBlocks" to recent.size)),
                deltaSummary = prop.deltaSummary,
                patchJson = prop.patchJson,
                configVerBefore = cur.version,
                configVerAfter = afterVer,
                applied = prop.shouldApply && cur.autoTuneEnabled,
                changeReason = prop.changeReason,
                createdMs = now,
            )
            db.insertPredictionTuningLog(logRow)
            return AnchorJson.encode(mapOf("ok" to true, "applied" to logRow.applied, "summary" to prop.changeReason, "ver" to afterVer))
        }

        @JavascriptInterface
        fun distillTodayToObsidianV2612(reflectionText: String, tomorrowFirstStep: String): String {
            val app = applicationContext ?: this@MainActivity
            val db = YumaoDb.get(app)
            val now = System.currentTimeMillis()
            val today = YumaoDb.todayKey(now)
            if (tomorrowFirstStep.trim().length >= 4) {
                db.upsertEchoItem(
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EchoQueueItem(
                        id = "echo_tmr_$today",
                        originType = "reflection",
                        topicTags = "明日首步",
                        correctionRule = "明早第 1 块：${tomorrowFirstStep.trim()}",
                        followUpQuestion = "醒来后前 90 秒立刻拉起哪一个学习工具？",
                        priority = 5,
                        createdMs = now,
                    ),
                )
            }
            val blocks = db.listScheduleBlocksForDay(today)
            val sumLines = blocks.map { "${it.timeRangeLabel()} [${it.status.label}] ${it.title}（${it.actualMin}/${it.expectedMin}m）" }
            val note = LifeLedgerExporter.distillAndIndexNoteSync(
                app,
                title = "${today}_伴生日结蒸馏",
                projectTag = "日结复盘",
                tags = listOf("daily", "reflection"),
                blocksSummary = sumLines,
                predictionDeltaNote = "今日完成 ${blocks.count { it.status == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ScheduleBlockStatus.VERIFIED }}/${blocks.size} 块",
                reflectionText = "偏离复盘：$reflectionText\n明日首步：$tomorrowFirstStep",
            )
            return AnchorJson.encode(mapOf("ok" to true, "msg" to note))
        }

        @JavascriptInterface
        fun exportOptimizationBriefV2612(): String {
            val app = applicationContext ?: this@MainActivity
            val (file, md) = io.github.ccch1mneyyy.dsh_app.fish.anchor.service.SelfDiagnosticCollector.exportOptimizationBrief(app)
            runOnUiThread {
                (getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                    ?.setPrimaryClip(ClipData.newPlainText("optimization_brief.md", md))
                Toast.makeText(this@MainActivity, "已生成并复制 optimization_brief.md（${file.name}）", Toast.LENGTH_LONG).show()
            }
            return AnchorJson.encode(mapOf("ok" to true, "path" to file.absolutePath, "length" to md.length))
        }

        @JavascriptInterface
        fun askSmartDispatcherV2612(userMsg: String) {
            val app = applicationContext ?: this@MainActivity
            YumaoApiAgent.runSmartDispatcherTurnAsync(app, userMsg) { reply, props, usedAi ->
                val resJson = AnchorJson.encode(
                    mapOf(
                        "reply" to reply,
                        "proposals" to props.map { it.toMap() },
                        "usedAi" to usedAi,
                    ),
                )
                runOnUiThread {
                    webView.evaluateJavascript("window.onCompanionAiReply && window.onCompanionAiReply($resJson)", null)
                }
            }
        }

        @JavascriptInterface
        fun executeAiProposalV2612(actionType: String, payloadJson: String) {
            val app = applicationContext ?: this@MainActivity
            val db = YumaoDb.get(app)
            val now = System.currentTimeMillis()
            val m = runCatching { AnchorJson.parse(payloadJson) as? Map<*, *> }.getOrNull() ?: emptyMap<Any?, Any?>()
            when (actionType.uppercase()) {
                "CREATE_BLOCK" -> {
                    val title = (m["title"] as? String).orEmpty().ifBlank { "AI 提案原子块" }
                    val dur = ((m["minutes"] as? Number)?.toInt() ?: 20).coerceIn(10, 60)
                    val curMin = io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore.currentDayMode(app, now).minuteOfDay + 5
                    db.upsertScheduleBlock(
                        io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ScheduleBlockRow(
                            id = "blk_ai_$now",
                            dayKey = YumaoDb.todayKey(now),
                            startMin = curMin.coerceAtMost(23 * 60),
                            endMin = (curMin + dur).coerceAtMost(23 * 60 + 55),
                            title = title,
                            expectedMin = dur,
                            acceptanceCriteria = "完成并提交验收记录",
                            updatedMs = now,
                        ),
                    )
                    runOnUiThread { Toast.makeText(this@MainActivity, "已创建：$title (${dur}m)", Toast.LENGTH_SHORT).show() }
                }
                "RESCHEDULE_TODAY" -> replanTodayBlocksV2612()
                "LAUNCH_STUDY_APP", "START_COGNITIVE_SPAR" -> runOnUiThread {
                    startActivity(Intent(this@MainActivity, FocusSanctuaryActivity::class.java))
                }
                "ADD_ECHO" -> {
                    val rule = (m["rule"] as? String).orEmpty().ifBlank { "AI 建议待验证修正" }
                    db.upsertEchoItem(
                        io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EchoQueueItem(
                            id = "echo_ai_$now",
                            originType = "cognitive",
                            topicTags = "参谋提案",
                            correctionRule = rule,
                            followUpQuestion = "下次遇同类场景先做哪 1 步？",
                            priority = 4,
                            createdMs = now,
                        ),
                    )
                }
                "DISTILL_OBSIDIAN" -> YumaoDb.persistAsync {
                    LifeLedgerExporter.distillAndIndexNoteSync(app, "AI对话即时蒸馏", "参谋", listOf("ai"), emptyList(), "主动触发蒸馏", (m["rule"] as? String).orEmpty())
                }
                "HANDOFF_GEMINI_LIVE" -> runOnUiThread {
                    GeminiLiveProbe.copyContextAndLaunchGemini(app, extraScenario = "六维读屏主线陪练")
                }
            }
            runOnUiThread {
                webView.evaluateJavascript("window.onCompanionRefreshNeeded && window.onCompanionRefreshNeeded()", null)
            }
        }

        @JavascriptInterface
        fun openHealthFixV2612(kind: String) {
            runOnUiThread {
                when (kind) {
                    "a11y" -> {
                        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.A11ySelfHealer.attemptSoftRestartA11y(this@MainActivity, "hub_manual") { ok, msg ->
                            Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
                            if (!ok) runCatching { startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                        }
                    }
                    "usage" -> UsageStatsCollector.openUsageAccessSettings(this@MainActivity)
                    "overlay" -> runCatching {
                        startActivity(Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:$packageName")))
                    }
                    "battery" -> runCatching {
                        startActivity(Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    }
                    "alarm" -> if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                        runCatching { startActivity(Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)) }
                    }
                    "shizuku" -> EntertainmentFreezeController.openShizukuApp(this@MainActivity)
                    "api" -> startActivity(Intent(this@MainActivity, ApiCoachActivity::class.java))
                    "obsidian" -> runCatching {
                        val i = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                        }
                        startActivityForResult(i, REQ_PICK_OBSIDIAN_TREE)
                    }
                }
            }
        }

        // ==================== V26.13.0 Direct Subpage & Trigger Bridges (Zero Fake Buttons) ====================

        @JavascriptInterface
        fun syncStatusBarToneV2613(bgHex: String, darkIcons: Boolean) {
            runOnUiThread {
                if (!isFinishing && !isDestroyed) {
                    ClaudeTheme.applyLightStatusBar(this@MainActivity, bgHex.ifBlank { "#F5F6F8" }, darkIcons)
                }
            }
        }

        @JavascriptInterface
        fun openPlanningHubV2613(deptCode: String) {
            runOnUiThread {
                runCatching {
                    val intent = Intent(this@MainActivity, PlanningIntelHubActivity::class.java).apply {
                        if (deptCode.isNotBlank()) putExtra("dept", deptCode.trim())
                    }
                    startActivity(intent)
                }.onFailure {
                    Toast.makeText(this@MainActivity, "打开四大部门失败：${it.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }

        @JavascriptInterface
        fun openVerificationV2613() {
            runOnUiThread {
                runCatching { startActivity(Intent(this@MainActivity, VerificationSubmitActivity::class.java)) }
            }
        }

        @JavascriptInterface
        fun openMorningRitualV2613() {
            runOnUiThread {
                runCatching { startActivity(Intent(this@MainActivity, MorningRitualActivity::class.java)) }
            }
        }

        @JavascriptInterface
        fun openAiCoachV2613() {
            runOnUiThread {
                runCatching { startActivity(Intent(this@MainActivity, ApiCoachActivity::class.java)) }
            }
        }

        @JavascriptInterface
        fun openQuizStudioV2613() {
            runOnUiThread {
                runCatching { startActivity(Intent(this@MainActivity, QuizStudioActivity::class.java)) }
            }
        }

        @JavascriptInterface
        fun openThinkingGraphV2613(moveCode: String) {
            runOnUiThread {
                ThinkingGraphActivity.launch(this@MainActivity, moveCode.trim().ifBlank { "M1" })
            }
        }

        @JavascriptInterface
        fun openToolHubV2613() {
            runOnUiThread {
                runCatching { startActivity(Intent(this@MainActivity, ToolHubActivity::class.java)) }
            }
        }

        @JavascriptInterface
        fun launchGeminiLiveCoachV2613() {
            runOnUiThread {
                YumaoPrefs.armConnectingProtectWindow(this@MainActivity, 25)
                val coachPrompt = "开启降维六维读屏主线陪练：每次只问 1 句（2~3 句短话内立刻停下等我），结合我当前主线任务纠偏，不要照念屏幕。"
                val (_, msg) = GeminiLiveProbe.copyContextAndLaunchGemini(this@MainActivity, extraScenario = coachPrompt)
                Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
            }
        }

        @JavascriptInterface
        fun listBrainOsTriggersV2613(): String {
            val arr = org.json.JSONArray()
            for (sc in GeminiTriggerScenario.values()) {
                arr.put(
                    org.json.JSONObject().apply {
                        put("code", sc.code)
                        put("label", sc.label)
                        put("desc", sc.desc)
                        put("tool", sc.suggestedTool)
                    },
                )
            }
            return arr.toString()
        }
    }

    private fun handleNativeAction(act: String) {
        when (act) {
            "applyHarvestOrder" -> {
                val order = GeminiBridgeParser.decodeDispatchOrder(YumaoPrefs.lastHarvestedOrderJson(this))
                    ?: AnchorA11yService.pendingHarvestedOrder
                if (order != null) {
                    WindowOverlayGuard.applyHarvestedOrder(this, order)
                    YumaoPrefs.clearLastHarvestedSnapshot(this)
                } else {
                    Toast.makeText(this, "未发现待执行指令", Toast.LENGTH_SHORT).show()
                }
                pushStateToWebView()
            }
            "promoteHarvestFocus" -> {
                val text = YumaoPrefs.lastHarvestedRawText(this).trim()
                val firstLine = text.lineSequence().firstOrNull { it.isNotBlank() }?.take(12).orEmpty()
                if (firstLine.isNotEmpty()) {
                    YumaoPrefs.setPinnedFocusAnchor12(this, firstLine)
                    YumaoPrefs.clearLastHarvestedSnapshot(this)
                    Toast.makeText(this, "✓ 已提取为此刻焦点：$firstLine", Toast.LENGTH_SHORT).show()
                }
                pushStateToWebView()
            }
            "saveHarvestObsidian" -> {
                val text = YumaoPrefs.lastHarvestedRawText(this).trim()
                if (text.isNotEmpty()) {
                    YumaoDb.get(this).saveMemory("gemini_note", "Gemini 收割沉淀", text)
                    LifeLedgerExporter.autoExportTodayAsync(this) { status ->
                        main.post {
                            Toast.makeText(this@MainActivity, "✓ 已存档案：$status", Toast.LENGTH_SHORT).show()
                            pushStateToWebView()
                        }
                    }
                    YumaoPrefs.clearLastHarvestedSnapshot(this)
                }
                pushStateToWebView()
            }
            "dismissHarvest" -> {
                YumaoPrefs.clearLastHarvestedSnapshot(this)
                AnchorA11yService.pendingHarvestedOrder = null
                pushStateToWebView()
            }
            "harvestClipboardNow" -> {
                val order = AnchorA11yService.harvestNow(this) ?: run {
                    val clip = (getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                        ?.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
                    val parsed = GeminiBridgeParser.parseDispatchOrder(clip)
                    if (clip.isNotBlank()) {
                        val natural = GeminiBridgeParser.extractLatestGeminiNaturalReply(clip).ifBlank { clip.take(400) }
                        YumaoPrefs.setLastHarvestedSnapshot(
                            this,
                            natural,
                            clip.length,
                            parsed?.let { GeminiBridgeParser.encodeDispatchOrder(it) }.orEmpty(),
                        )
                    }
                    parsed
                }
                if (order != null) {
                    Toast.makeText(this, "✓ 已捕获【语锚调度】，可直接点击采纳生效", Toast.LENGTH_SHORT).show()
                } else if (YumaoPrefs.lastHarvestedRawText(this).isNotBlank()) {
                    Toast.makeText(this, "✓ 已抓取回复原文进收割箱", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "剪贴板与无障碍缓存均为空，请先在 Gemini 回复点「复制」或切回重抓", Toast.LENGTH_LONG).show()
                }
                pushStateToWebView()
            }
            "launchLive" -> {
                YumaoPrefs.armConnectingProtectWindow(this, 25)
                val (_, msg) = AnchorA11yService.triggerGuidedVisionShortcut(this)
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            }
            "launchGeminiWithBrief" -> {
                YumaoPrefs.armTextBriefGraceWindow(this, 90)
                val (_, msg) = GeminiLiveProbe.copyContextAndLaunchGemini(this, "主动汇报今日客观4栏耗时并请求下一棒指令")
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            }
            "openVerify", "drillVerify" -> {
                AnchorA11yService.armOwnTransitionGrace(2_200L)
                startActivity(Intent(this, VerificationSubmitActivity::class.java))
            }
            "openBreakWithdraw" -> {
                showQuickBreakWithdrawSheet()
            }
            "drillLiveGate" -> {
                FocusSanctuaryActivity.launchLivePullback(
                    this,
                    reason = "真机全屏强门禁演练：关闭 Live 后统一由时之轮圣殿接管防偷溜",
                    offlineSec = 6,
                )
            }
            "drillCatchBackRing" -> {
                WindowOverlayGuard.showExitCatchBackOverlay(
                    this,
                    awaySec = 6,
                    mode = YumaoPrefs.companionMode(this),
                    reason = "8 秒收紧警戒环实景演练（关闭 Live 立刻抓回）",
                )
            }
            "drillFrictionGate" -> {
                val (spec, _) = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProgressiveFrictionEngine.evaluateAppAttempt(
                    pkg = "com.tencent.mm",
                    appLabel = "实景连击测试应用",
                    recentAttemptTimestamps = listOf(System.currentTimeMillis() - 30_000L),
                    nowMs = System.currentTimeMillis(),
                    baseTapCount = YumaoPrefs.frictionBaseTapCount(this),
                )
                WindowOverlayGuard.showProgressiveFrictionOverlay(
                    context = this,
                    targetPkg = "com.tencent.mm",
                    appLabel = "实景连击测试",
                    spec = spec,
                    isUtility = true,
                )
            }
            "toggleCapsuleNow" -> {
                val next = !YumaoPrefs.floatingCapsuleEnabled(this)
                YumaoPrefs.setFloatingCapsuleEnabled(this, next)
                if (next) WindowOverlayGuard.showOrUpdateCapsule(this) else WindowOverlayGuard.dismissCapsule()
                Toast.makeText(this, if (next) "已开启边缘随行胶囊（切出语锚即显示）" else "已关闭边缘随行胶囊", Toast.LENGTH_SHORT).show()
                pushStateToWebView(force = true)
            }
            "drillMorning" -> {
                if (WindowOverlayGuard.canRenderOverlay(this)) {
                    WindowOverlayGuard.showMorningIgnitionOverlay(this)
                } else {
                    startActivity(
                        Intent(this, FeaturePushActivity::class.java).apply {
                            putExtra(FeaturePushActivity.EXTRA_STAGE, FeaturePushStage.FOCUS_LAUNCHPAD.code)
                            putExtra(FeaturePushActivity.EXTRA_TRIGGER_REASON, "晨间点火 · 接住昨晚第 1 步并启动随行伴航")
                        },
                    )
                }
            }
            "openSelfCheck" -> showSelfCheckDiagnosticSheet(pingApi = false)
            "openToolHub" -> {
                AnchorA11yService.armOwnTransitionGrace(2_200L)
                startActivity(Intent(this, ToolHubActivity::class.java))
            }
            "runCleanupNow" -> {
                val db = YumaoDb.get(this)
                val (moved, prunedLogs, prunedAudits) = db.cleanupLegacyPollutedFragmentsAndColdLogs(keepDays = 30)
                val archived = db.archiveExpiredOpenSlices(YumaoDb.todayKey())
                Toast.makeText(this, "✓ 清淤完成：迁出系统杂音 $moved 条 · 清理冷日志 ${prunedLogs + prunedAudits} 条 · 归档过期切片 $archived 块", Toast.LENGTH_LONG).show()
                pushStateToWebView()
            }
            "consultSlotsGemini" -> {
                val db = YumaoDb.get(this)
                val day = YumaoDb.todayKey()
                val avg7d = db.countRecentVerifiedSlots(7).toDouble() / 7.0
                val brief = LegoBlockSchedulerEngine.buildConsultDailySlotsBrief(
                    verifiedSlots = db.countTodayVerificationUnits(day).first,
                    dailyTargetSlots = YumaoPrefs.dailyTargetSlots(this),
                    slotsPerPass = YumaoPrefs.slotsPerWithdrawPass(this),
                    openSlices = db.listPlanSlices(day).filter { it.status == "open" },
                    recent7dAvgSlots = avg7d,
                    todayDay = day,
                )
                YumaoPrefs.armTextBriefGraceWindow(this, 90)
                val (_, msg) = ScreenshotHandoffHelper.sendToGeminiMultimodal(this, brief, null)
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            }
            "grantA11ySelfHeal" -> {
                A11ySelfHealer.grantPermanentSelfHealViaShizuku(this) { _, msg ->
                    Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
                    pushStateToWebView()
                }
            }
            "restartA11yNow" -> {
                A11ySelfHealer.attemptSoftRestartA11y(this, "shield_manual") { _, msg ->
                    Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
                    pushStateToWebView()
                }
            }
            "revokeActivePassNow" -> {
                YumaoPrefs.setTempUnfreezeUntilWallMs(this, 0L)
                YumaoPrefs.clearActiveBreakDeclaration(this)
                RefreezeAlarmReceiver.cancelRefreezeAlarm(this)
                EntertainmentFreezeController.freezeBlacklist(this, "manual_revoke_pass") { _, msg ->
                    main.post { Toast.makeText(this@MainActivity, "已吊销放风并复冻：$msg", Toast.LENGTH_SHORT).show(); pushStateToWebView() }
                }
            }
            "drillIdleGate" -> {
                FocusSanctuaryActivity.launchMandatoryTakeover(
                    this,
                    stageLevel = 1,
                    reason = "15m 学习窗空转破冰接管演练：拨转时之轮立刻开跑 10 分钟",
                )
            }
            "toggleStrictLive" -> {
                val next = !YumaoPrefs.strictLiveGuardEnabled(this)
                YumaoPrefs.setStrictLiveGuardEnabled(this, next)
                YumaoPrefs.setCompanionEnforced(this, next)
                Toast.makeText(this, if (next) "✓ 已开启 Live 铁律全屏守门" else "已暂停 Live 铁律守门", Toast.LENGTH_SHORT).show()
                pushStateToWebView()
            }
            "toggleEnforceWeChat" -> {
                val next = !YumaoPrefs.liveGuardEnforceWeChat(this)
                YumaoPrefs.setLiveGuardEnforceWeChat(this, next)
                pushStateToWebView()
            }
            "toggleEnforceStudy" -> {
                val next = !YumaoPrefs.liveGuardEnforceStudy(this)
                YumaoPrefs.setLiveGuardEnforceStudy(this, next)
                pushStateToWebView()
            }
            "applyShizukuKeepalive" -> {
                ShizukuProbeClient.applyLiveKeepalivePolicy(this) { ok, msg ->
                    main.post {
                        Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
                        if (ok) pushStateToWebView()
                    }
                }
            }
            "pickExtraSafe" -> {
                showTierMultiPicker(
                    title = "第 0 层宪法永久免锁（含系统应用救回）",
                    currentSelection = YumaoPrefs.extraSafePackages(this),
                    allowSystemToggle = true,
                ) { next ->
                    YumaoPrefs.setExtraSafePackages(this, next)
                    EntertainmentFreezeController.unsuspendSpecificPackages(this, next, "extra_safe_save")
                    Toast.makeText(this, "✓ 已保存第 0 层免锁名单 (${next.size} 款)", Toast.LENGTH_SHORT).show()
                    pushStateToWebView()
                }
            }
            "pickStudyApps" -> {
                editTierWithFocusCooldown("一类学习工作白名单", YumaoPrefs.studyToolPackages(this), allowSystemToggle = true) { next ->
                    YumaoPrefs.setStudyToolPackages(this, next)
                    EntertainmentFreezeController.unsuspendSpecificPackages(this, next, "study_save")
                    pushStateToWebView()
                }
            }
            "pickUtilityApps" -> {
                editTierWithFocusCooldown("二类生活刚需限时", YumaoPrefs.lifeUtilityPackages(this), allowSystemToggle = false) { next ->
                    YumaoPrefs.setLifeUtilityPackages(this, next)
                    EntertainmentFreezeController.unsuspendSpecificPackages(this, next, "utility_save")
                    pushStateToWebView()
                }
            }
            "pickBlacklistApps" -> {
                showTierMultiPicker(
                    title = "三类纯娱乐红区黑名单",
                    currentSelection = YumaoPrefs.blacklistPackages(this),
                    excludeConstitutional = true,
                    allowSystemToggle = false,
                ) { next ->
                    val old = YumaoPrefs.blacklistPackages(this)
                    YumaoPrefs.setBlacklistPackages(this, next)
                    val removed = old.filterNot { it in next }
                    if (removed.isNotEmpty()) {
                        EntertainmentFreezeController.unsuspendSpecificPackages(this, removed, "removed_from_blacklist")
                    }
                    EntertainmentFreezeController.freezeBlacklist(this, "blacklist_updated")
                    pushStateToWebView()
                }
            }
            "freezeNow" -> {
                EntertainmentFreezeController.freezeBlacklist(this, "manual_freeze") { _, msg ->
                    main.post { Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show(); pushStateToWebView() }
                }
            }
            "unfreezeAll" -> {
                EntertainmentFreezeController.unfreezeAllForRecovery(this, "manual_recovery") { _, msg ->
                    main.post { Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show(); pushStateToWebView() }
                }
            }
            "jumpA11y" -> runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            "jumpShizuku" -> {
                if (!EntertainmentFreezeController.openShizukuApp(this)) {
                    Toast.makeText(this, "未检测到 Shizuku App，请先安装", Toast.LENGTH_SHORT).show()
                }
            }
            "jumpOverlay" -> runCatching {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            }
            "jumpNotif" -> runCatching { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
            "requestBatteryOptimizationWhitelist" -> {
                val okDirect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    runCatching {
                        startActivity(
                            Intent(
                                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                Uri.parse("package:$packageName"),
                            ),
                        )
                    }.isSuccess
                } else {
                    false
                }
                if (!okDirect) {
                    val okList = runCatching {
                        startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    }.isSuccess
                    if (!okList) {
                        RefreezeAlarmReceiver.openAppDetailsSettings(this)
                    }
                    Toast.makeText(this, "请将「语锚」设为无限制/允许后台高耗电", Toast.LENGTH_LONG).show()
                }
            }
            "openOemAutostartSettings" -> {
                val candidates = listOf(
                    ComponentName("com.iqoo.powersaving", "com.iqoo.powersaving.PowerSavingManagerActivity"),
                    ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
                    ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.PurviewTabActivity"),
                    ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager"),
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
                    RefreezeAlarmReceiver.openAppDetailsSettings(this)
                    Toast.makeText(this, "请在应用详情 -> 耗电/权限中开启「自启动 + 允许后台高耗电 + 锁后台」", Toast.LENGTH_LONG).show()
                }
            }
            "openExactAlarmSettings" -> {
                if (Build.VERSION.SDK_INT >= 31) {
                    RefreezeAlarmReceiver.openExactAlarmSettings(this)
                } else {
                    RefreezeAlarmReceiver.openAppDetailsSettings(this)
                }
            }
            "toggleWartime" -> {
                val now = System.currentTimeMillis()
                val active = YumaoPrefs.isForceStudyOverrideActive(this, now)
                YumaoPrefs.setForceStudyOverrideUntilWallMs(this, if (active) 0L else now + 2 * 3_600_000L)
                Toast.makeText(this, if (active) "已关闭战时 2h 强锁" else "🔥 已开启战时 2h 全天学习强锁", Toast.LENGTH_SHORT).show()
                pushStateToWebView()
            }
            "toggleFastTest" -> {
                val next = !YumaoPrefs.fastTestEscalationEnabled(this)
                YumaoPrefs.setFastTestEscalationEnabled(this, next)
                Toast.makeText(this, if (next) "⚡ 1m 极速真机测试已开启" else "已切回正常 15m 节律", Toast.LENGTH_SHORT).show()
                pushStateToWebView()
            }
            "bindObsidianFolder" -> {
                runCatching {
                    val i = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                    }
                    startActivityForResult(i, REQ_PICK_OBSIDIAN_TREE)
                }
            }
            "syncObsidianNow" -> {
                LifeLedgerExporter.autoExportTodayAsync(this) { status ->
                    main.post { Toast.makeText(this@MainActivity, status, Toast.LENGTH_LONG).show(); pushStateToWebView() }
                }
            }
            "importQuizDoc" -> {
                AnchorA11yService.armOwnTransitionGrace(2_200L)
                startActivity(Intent(this, QuizStudioActivity::class.java))
            }
            "openQuizStudio" -> {
                AnchorA11yService.armOwnTransitionGrace(2_200L)
                startActivity(Intent(this, QuizStudioActivity::class.java))
            }
            "openQuizSprintVerify" -> {
                QuizGateActivity.launchVerifySprint(
                    this,
                    targetCount = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.QuizSprintVerificationEngine.DEFAULT_VERIFY_TARGET,
                    anchorTitle = YumaoPrefs.pinnedFocusAnchor12(this),
                )
            }
            "drillProactiveRhythm" -> {
                WindowOverlayGuard.showProactiveRhythmOverlay(
                    context = this,
                    title = "⚡ 主动节拍官演练 · 先刷 6 题唤醒",
                    subtitle = "白天离屏 ≥10m 解锁或 35m 无推进时自动递题；支持一直多刷或到点直接核销。",
                    primaryLabel = "⚡ 立即连刷 6 题",
                    secondaryLabel = "▶ 开转 10m 切片",
                    targetQuizCount = 6,
                    isSliceClosure = false,
                )
            }
            "openAiCoachStudio" -> {
                AnchorA11yService.armOwnTransitionGrace(2_200L)
                startActivity(Intent(this, ApiCoachActivity::class.java))
            }
            "openApiMistakeCritique" -> {
                val q = runCatching { YumaoDb.get(this).pickNextQuizQuestion(emptySet()) }.getOrNull()
                val prompt = if (q != null) {
                    val opts = q.options.mapIndexed { idx, opt -> "${'A' + idx}. $opt" }.joinToString("\n")
                    "你怎么看这道题？请写出或语音说出你的解题思路、错因和选项排除逻辑，我来逐条给你深度追问批改：\n\n【${q.topic}】${q.stem}\n$opts"
                } else {
                    "你怎么看最近做错或卡壳的一道真题？请把题干和你的思路发给我，我来逐条给你深度追问批改。"
                }
                AnchorA11yService.armOwnTransitionGrace(2_200L)
                startActivity(
                    Intent(this, ApiCoachActivity::class.java).apply {
                        putExtra(ApiCoachActivity.EXTRA_MISTAKE_CRITIQUE_PROMPT, prompt)
                    },
                )
            }
            "toggleAcousticIndoorOnly" -> {
                val next = !YumaoPrefs.acousticIndoorOnly(this)
                YumaoPrefs.setAcousticIndoorOnly(this, next)
                Toast.makeText(
                    this,
                    if (next) "✓ 已开启仅居家 Wi-Fi 主动外放（户外通勤静音防社死）" else "已允许全时段主动语音外放",
                    Toast.LENGTH_SHORT,
                ).show()
                pushStateToWebView(force = true)
            }
            "clearTaintedChallenge" -> {
                val db = YumaoDb.get(this)
                val ch = YumaoPrefs.activeChallengeState(this)
                if (ch != null) {
                    db.logDispatchEvent(
                        channel = "cockpit_shield",
                        target = "污染断点清理 (${ch.taintOffenderPkg})",
                        outcome = DispatchOutcome.PENALIZED,
                        durationSec = 0,
                        bankDeltaMin = 0,
                        verdictText = "手动清理污染挑战码 ${ch.code} 并重开干净 10m",
                    )
                }
                YumaoPrefs.setActiveChallengeState(this, null)
                YumaoPrefs.clearEscalationState(this, System.currentTimeMillis())
                val anchor = YumaoPrefs.pinnedFocusAnchor12(this).ifBlank { "10m 最小起手" }
                MicroBlockService.startOrResume(this, 10, anchor)
                Toast.makeText(this, "✓ 已清除挑战码污染并重启干净 10m", Toast.LENGTH_LONG).show()
                pushStateToWebView(force = true)
            }
            "jumpUsageAccess" -> {
                UsageStatsCollector.openUsageAccessSettings(this)
            }
            "syncPcHubNow" -> {
                Toast.makeText(this, "正在双向同步电脑 BrainOS / 领下发指令…", Toast.LENGTH_SHORT).show()
                TailscaleBridgeClient.syncToObsidianPcAsync(this) { _, msg ->
                    main.post {
                        Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
                        pushStateToWebView(force = true)
                    }
                }
            }
            "openDeepTutorNow" -> {
                val (ok, msg) = TailscaleBridgeClient.openDeepTutorInBrowser(this)
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                if (!ok) handleNativeAction("openToolHub")
            }
            "openPcDashboardNow" -> {
                val (_, msg) = TailscaleBridgeClient.openPcDashboardInBrowser(this)
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            }
            "toggleSimpleFlowMode" -> {
                val next = !YumaoPrefs.simpleFlowModeEnabled(this)
                YumaoPrefs.setSimpleFlowModeEnabled(this, next)
                Toast.makeText(
                    this,
                    if (next) "✓ 已开启极简日常流（仅留焦点计时 + 今日3块 + 电脑同步）" else "已切回完整驾驶舱视图",
                    Toast.LENGTH_SHORT,
                ).show()
                pushStateToWebView(force = true)
            }
            "claimEveningGuiltFreeBreak" -> {
                val now = System.currentTimeMillis()
                val db = YumaoDb.get(this)
                val day = YumaoDb.todayKey(now)
                val vTotal = db.countTodayVerificationUnits(day).first
                val bjCal = java.util.Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = now }
                val logicalDay = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayLifecycleEngine.logicalDayKey(now)
                val verdict = LegoBlockSchedulerEngine.evaluateEveningGuiltFreeWindow(
                    verifiedSlotsToday = vTotal,
                    hourOfDay = bjCal.get(java.util.Calendar.HOUR_OF_DAY),
                    minuteOfHour = bjCal.get(java.util.Calendar.MINUTE),
                    targetSlots = YumaoPrefs.eveningGuiltFreeTargetSlots(this),
                    alreadyClaimedToday = YumaoPrefs.eveningGuiltFreeClaimedDay(this) == logicalDay,
                )
                if (!verdict.canClaim) {
                    Toast.makeText(this, verdict.reason, Toast.LENGTH_LONG).show()
                } else {
                    val mins = verdict.grantMinutes
                    val until = now + mins * 60_000L
                    YumaoPrefs.setEveningGuiltFreeClaimedDay(this, logicalDay)
                    YumaoPrefs.setMandatoryTakeoverPending(this, false)
                    YumaoPrefs.clearEscalationState(this, now)
                    MicroBlockService.stop(this)
                    YumaoPrefs.setTempUnfreezeUntilWallMs(this, until)
                    YumaoPrefs.setActiveBreakDeclaration(this, "*", "晚间整块无罪放风", "今日保底达标 · 整块放风 ${mins}m", now)
                    YumaoPrefs.setActivePassType(this, "entertainment")
                    RefreezeAlarmReceiver.scheduleRefreezeAlarm(this, until)
                    EntertainmentFreezeController.tempUnfreezeForMinutes(this, mins, "晚间整块无罪放风窗") { _, _ -> }
                    db.logDispatchEvent(
                        channel = "evening_break",
                        target = "晚间整块无罪放风 ${mins}m",
                        outcome = DispatchOutcome.COMPLETED,
                        durationSec = mins * 60,
                        verdictText = "保底 ${verdict.verifiedSlots}/${verdict.targetSlots} 槽达标，一次性解锁全应用 ${mins}m",
                    )
                    Toast.makeText(this, "🎉 已领取今晚 ${mins}m 无罪整块放风！全部娱乐已解冻、到点自动收回", Toast.LENGTH_LONG).show()
                    pushStateToWebView(force = true)
                }
            }
        }
    }

    private fun editTierWithFocusCooldown(
        label: String,
        currentSelection: List<String>,
        allowSystemToggle: Boolean,
        applyNow: (List<String>) -> Unit,
    ) {
        val now = System.currentTimeMillis()
        val inFocus = YumaoPrefs.microBlockEndWallMs(this) > now
        showTierMultiPicker(
            title = if (inFocus) "$label（专注期修改 15m 后生效）" else label,
            currentSelection = currentSelection,
            allowSystemToggle = allowSystemToggle,
        ) { next ->
            if (!inFocus) {
                applyNow(next)
                Toast.makeText(this, "✓ 已更新 $label", Toast.LENGTH_SHORT).show()
            } else {
                val applyAt = now + 15 * 60_000L
                YumaoPrefs.setPendingTierCooldown(this, applyAt, "$label (${next.size}款)")
                main.postDelayed({
                    YumaoPrefs.setPendingTierCooldown(this@MainActivity, 0L, "")
                    applyNow(next)
                    Toast.makeText(this@MainActivity, "✓ 15m 冷静期结束：$label 新名单已生效", Toast.LENGTH_LONG).show()
                }, 15 * 60_000L)
                Toast.makeText(this, "防冲动保护：专注期内修改将在 15 分钟后生效", Toast.LENGTH_LONG).show()
                pushStateToWebView()
            }
        }
    }

    private fun showQuickBreakWithdrawSheet() {
        val db = YumaoDb.get(this)
        val day = YumaoDb.todayKey()
        val vTotal = db.countTodayVerificationUnits(day).first
        val bal = YumaoPrefs.breakBankBalanceMin(this)
        val verdict = LegoBlockSchedulerEngine.evaluateFlexibleSlotVaultGate(
            verifiedSlotsToday = vTotal,
            dailyTargetSlots = YumaoPrefs.dailyTargetSlots(this),
            slotsPerPass = YumaoPrefs.slotsPerWithdrawPass(this),
            withdrawsUsedToday = YumaoPrefs.todayWithdrawPassesUsed(this, day),
            bankBalanceMin = bal,
        )
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        ClaudeTheme.makeBottomSheetDialog(
            this,
            "阶梯验收金库 · ${verdict.statusBadge}",
            "已验 ${verdict.verifiedSlotsToday}/${verdict.dailyTargetSlots} 槽（每 ${verdict.slotsPerPass} 槽解锁 1 券）｜存款 ${bal}m",
        ) { col, dialog ->
            if (!verdict.canWithdraw) {
                col.addView(ClaudeTheme.makeBodyText(this, false, verdict.reason, 13f).apply {
                    setPadding(0, 0, 0, dp(10))
                })
                col.addView(
                    ClaudeTheme.makeTerracottaButton(this, "立刻去交 10m 硬验收").apply {
                        setOnClickListener {
                            dialog.dismiss()
                            AnchorA11yService.armOwnTransitionGrace(2_200L)
                            startActivity(Intent(this@MainActivity, VerificationSubmitActivity::class.java))
                        }
                    },
                )
                return@makeBottomSheetDialog
            }
            val blacklist = YumaoPrefs.blacklistPackages(this)
            if (blacklist.isEmpty()) {
                col.addView(ClaudeTheme.makeBodyText(this, false, "黑名单为空，无需单独解冻。", 13f))
                return@makeBottomSheetDialog
            }
            val grantMin = if (verdict.remainingPasses > 0) maxOf(10, minOf(15, bal)) else minOf(10, bal)
            val deductMin = minOf(grantMin, bal)
            blacklist.take(12).forEach { pkg ->
                val lbl = resolveAppLabel(pkg)
                col.addView(
                    ClaudeTheme.makeStoneButton(this, false, "用1张券支取 ${grantMin}m 单放行「$lbl」").apply {
                        setOnClickListener {
                            dialog.dismiss()
                            YumaoPrefs.incrementTodayWithdrawPassesUsed(this@MainActivity, day)
                            YumaoPrefs.addBreakBankMinutes(this@MainActivity, -deductMin)
                            YumaoPrefs.setMandatoryTakeoverPending(this@MainActivity, false)
                            YumaoPrefs.clearEscalationState(this@MainActivity, System.currentTimeMillis())
                            MicroBlockService.stop(this@MainActivity)
                            EntertainmentFreezeController.grantTimedPassForApp(
                                this@MainActivity, pkg, lbl, grantMin, "entertainment", "阶梯验收券单放风",
                            ) { ok, detail ->
                                main.post {
                                    if (ok) {
                                        val li = packageManager.getLaunchIntentForPackage(pkg)?.apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                                        }
                                        if (li != null) {
                                            runCatching { startActivity(li) }
                                        }
                                        Toast.makeText(this@MainActivity, "已放行并直达「$lbl」${grantMin}m，到点自动复冻", Toast.LENGTH_LONG).show()
                                    } else {
                                        Toast.makeText(this@MainActivity, detail, Toast.LENGTH_LONG).show()
                                    }
                                    pushStateToWebView(force = true)
                                }
                            }
                        }
                    },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
                )
            }
        }.show()
    }

    private fun onNfcTagScanned(uidHex: String) {
        if (nfcBindPending || YumaoPrefs.deskAnchorNfcUid(this).isBlank()) {
            nfcBindPending = false
            YumaoPrefs.setDeskAnchorNfcUid(this, uidHex)
            Toast.makeText(this, "✓ 已绑定书桌 NFC 实体标签 ($uidHex)", Toast.LENGTH_LONG).show()
            pushStateToWebView()
            return
        }
        val cfg = DeskAnchorConfig(YumaoPrefs.deskAnchorNfcUid(this), YumaoPrefs.deskAnchorCodeToken(this))
        val dec = ProactiveEscalatorEngine.verifyNfcUnlock(cfg, uidHex)
        if (dec.unlocked) {
            val now = System.currentTimeMillis()
            val day = YumaoDb.todayKey(now)
            YumaoPrefs.clearEscalationState(this, now)
            RefreezeAlarmReceiver.cancelEscalationTick(this)
            YumaoPrefs.addBreakBankMinutes(this, dec.bonusMin)
            YumaoPrefs.addTodayEarnedTokenMin(this, day, dec.bonusMin)
            pushStateToWebView()
        }
        Toast.makeText(this, dec.reason, Toast.LENGTH_LONG).show()
    }

    private fun showTierMultiPicker(
        title: String,
        currentSelection: List<String>,
        excludeConstitutional: Boolean = false,
        allowSystemToggle: Boolean = true,
        onSaved: (List<String>) -> Unit,
    ) {
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val pm = packageManager
        val allInstalled = runCatching {
            if (Build.VERSION.SDK_INT >= 33) pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0))
            else @Suppress("DEPRECATION") pm.getInstalledApplications(0)
        }.getOrNull().orEmpty()
            .filter { it.packageName != packageName }
            .filterNot { excludeConstitutional && AppTierGuardEngine.isConstitutionalPackage(it.packageName, packageName) }
            .map { ai ->
                val isSys = (ai.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0
                val lbl = runCatching { pm.getApplicationLabel(ai).toString() }.getOrNull().orEmpty().ifBlank { ai.packageName }
                Pair(Triple(lbl, ai.packageName, "$lbl ${ai.packageName}".lowercase()), isSys)
            }
            .sortedBy { it.first.first.lowercase() }

        val curSet = currentSelection.toMutableSet()
        var filterSelectedOnly = false
        var showSystemApps = false
        var searchQuery = ""

        ClaudeTheme.makeBottomSheetDialog(this, title, "可搜索应用名或包名，已选 ${curSet.size} 款") { col, dialog ->
            val searchEt = ClaudeTheme.makeEditText(this, false, "搜索应用名称或包名（如 闲鱼 / 粉笔 / 系统相册）")
            col.addView(searchEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

            val filterRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            lateinit var allChip: TextView
            lateinit var selChip: TextView
            var sysChip: TextView? = null
            val listCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

            fun rebuildList() {
                listCol.removeAllViews()
                allChip.setTextColor(if (!filterSelectedOnly) Color.WHITE else ClaudeTheme.inkPrimary(false))
                allChip.background = ClaudeTheme.buttonBackground(this, if (!filterSelectedOnly) ClaudeTheme.sapphire() else ClaudeTheme.softPillColor(false), ClaudeTheme.rippleTintColor(false), radiusDp = 999)
                selChip.text = "仅看已选 (${curSet.size})"
                selChip.setTextColor(if (filterSelectedOnly) Color.WHITE else ClaudeTheme.inkPrimary(false))
                selChip.background = ClaudeTheme.buttonBackground(this, if (filterSelectedOnly) ClaudeTheme.signalAccent() else ClaudeTheme.softPillColor(false), ClaudeTheme.rippleTintColor(false), radiusDp = 999)
                sysChip?.let { sc ->
                    sc.text = if (showSystemApps) "显示系统应用:开" else "显示系统应用:关"
                    sc.setTextColor(if (showSystemApps) Color.WHITE else ClaudeTheme.inkPrimary(false))
                    sc.background = ClaudeTheme.buttonBackground(this, if (showSystemApps) ClaudeTheme.sapphire() else ClaudeTheme.softPillColor(false), ClaudeTheme.rippleTintColor(false), radiusDp = 999)
                }

                val q = searchQuery.trim().lowercase()
                val shown = allInstalled.filter { (triple, isSys) ->
                    val pkg = triple.second
                    val haystack = triple.third
                    (showSystemApps || !isSys || pkg in curSet) &&
                        (!filterSelectedOnly || pkg in curSet) &&
                        (q.isEmpty() || haystack.contains(q))
                }.take(80)

                if (shown.isEmpty()) {
                    listCol.addView(ClaudeTheme.makeMutedText(this, false, "未找到匹配的应用（若找系统组件请点上方「显示系统应用」）", 12f).apply { setPadding(dp(4), dp(12), dp(4), dp(12)) })
                    return
                }
                shown.forEach { (triple, isSys) ->
                    val (lbl, pkg, _) = triple
                    val checked = pkg in curSet
                    val row = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dp(10), dp(9), dp(10), dp(9))
                        background = GradientDrawable().apply {
                            cornerRadius = dp(12).toFloat()
                            setColor(if (checked) Color.parseColor("#EBF7F1") else Color.parseColor("#F6F7FA"))
                            setStroke(dp(1), Color.argb(if (checked) 56 else 18, 24, 28, 38))
                        }
                        setOnClickListener {
                            if (pkg in curSet) curSet.remove(pkg) else curSet.add(pkg)
                            rebuildList()
                        }
                    }
                    val txtCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                    val prefix = if (isSys) "[系统] " else ""
                    txtCol.addView(ClaudeTheme.makeBodyText(this, false, "**$prefix$lbl**", 13.5f))
                    txtCol.addView(ClaudeTheme.makeMutedText(this, false, pkg, 10.5f))
                    row.addView(txtCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    row.addView(ClaudeTheme.makePillBadge(this, false, if (checked) "已选" else "未选", if (checked) ClaudeTheme.signalAccent() else ClaudeTheme.inkMuted(false)))
                    listCol.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
                }
            }

            allChip = TextView(this).apply {
                text = "全部"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                typeface = ClaudeTheme.thickTitleTypeface()
                setPadding(dp(10), dp(5), dp(10), dp(5))
                setOnClickListener { filterSelectedOnly = false; rebuildList() }
            }
            selChip = TextView(this).apply {
                text = "仅看已选 (${curSet.size})"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                typeface = ClaudeTheme.thickTitleTypeface()
                setPadding(dp(10), dp(5), dp(10), dp(5))
                setOnClickListener { filterSelectedOnly = true; rebuildList() }
            }
            filterRow.addView(allChip, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) })
            filterRow.addView(selChip, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) })
            if (allowSystemToggle) {
                sysChip = TextView(this).apply {
                    text = "显示系统应用:关"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    typeface = ClaudeTheme.thickTitleTypeface()
                    setPadding(dp(10), dp(5), dp(10), dp(5))
                    setOnClickListener { showSystemApps = !showSystemApps; rebuildList() }
                }
                filterRow.addView(sysChip)
            }
            col.addView(filterRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

            val listScroll = ScrollView(this).apply { addView(listCol) }
            col.addView(listScroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(300)).apply { bottomMargin = dp(10) })

            searchEt.addTextChangedListener(
                object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                        searchQuery = s?.toString().orEmpty()
                        rebuildList()
                    }
                    override fun afterTextChanged(s: Editable?) = Unit
                },
            )
            rebuildList()

            col.addView(
                ClaudeTheme.makeTerracottaButton(this, "保存名单并生效").apply {
                    setOnClickListener {
                        dialog.dismiss()
                        onSaved(curSet.toList())
                    }
                },
            )
        }.show()
    }

    private fun handleIncomingShareIntent(incoming: Intent?) {
        if (incoming?.action != Intent.ACTION_SEND) return
        if (!incoming.type.orEmpty().startsWith("text/")) return
        val raw = incoming.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
        if (raw.isEmpty()) return
        incoming.action = Intent.ACTION_VIEW
        val db = YumaoDb.get(this)
        val qs = LifeLedgerModels.parseProactiveQuestionsFromText(raw)
        qs.forEach { db.addProactiveQuestion(it, "gemini_share") }
        val parsed = GeminiBridgeParser.parseSharedText(raw)
        val natural = GeminiBridgeParser.extractLatestGeminiNaturalReply(raw).ifBlank { raw.take(400) }
        YumaoPrefs.setLastHarvestedSnapshot(
            this,
            natural,
            raw.length,
            parsed.dispatchOrder?.let { GeminiBridgeParser.encodeDispatchOrder(it) }.orEmpty(),
        )
        if (parsed.dispatchOrder != null) {
            WindowOverlayGuard.showHarvestConfirmOverlay(this, parsed.dispatchOrder)
            pushStateToWebView()
            return
        }
        val guard = HardVerificationEngine.guardExternalDirective(parsed.directive, raw)
        if (guard.allowed) {
            parsed.directive?.let { YumaoApiAgent.executeDirective(this, it) }
            parsed.schedulePatch?.let { YumaoPrefs.saveSchedulePolicy(this, it.applyTo(YumaoPrefs.schedulePolicy(this))) }
            parsed.customTasks.forEach { db.upsertCustomTaskSource(it) }
            parsed.extractedRealTasks.forEach { db.addRealWorldTask(it) }
        }
        LifeLedgerExporter.autoExportTodayAsync(this)
        Toast.makeText(this, "✓ 已通过系统分享抓入收割箱 (${raw.length} 字)", Toast.LENGTH_LONG).show()
        pushStateToWebView()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_PICK_OBSIDIAN_TREE && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            val flags = (data.flags and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION))
                .let { if (it == 0) Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION else it }
            runCatching { contentResolver.takePersistableUriPermission(uri, flags) }
            YumaoPrefs.setObsidianSafTreeUri(this, uri.toString())
            LifeLedgerExporter.autoExportTodayAsync(this) { status ->
                main.post { Toast.makeText(this@MainActivity, status, Toast.LENGTH_LONG).show(); pushStateToWebView() }
            }
        } else if (requestCode == REQ_PICK_QUIZ_FILE && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            Toast.makeText(this, "正在解析导入题库文件…", Toast.LENGTH_SHORT).show()
            QuizBankImportHelper.importFromDocumentUriAsync(this, uri) { _, statusMsg ->
                main.post {
                    Toast.makeText(this@MainActivity, statusMsg, Toast.LENGTH_LONG).show()
                    pushStateToWebView(force = true)
                }
            }
        } else if (requestCode == REQ_SPEECH_HOME_INBOX && resultCode == RESULT_OK) {
            val spoken = data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull().orEmpty().trim()
            if (spoken.isNotEmpty() && webReady) {
                val safeJson = AnchorJson.encode(spoken)
                main.post {
                    webView.evaluateJavascript("window.onHomeInboxVoiceText && window.onHomeInboxVoiceText($safeJson)", null)
                }
            }
        }
    }

    private fun resolveAppLabel(pkg: String): String = runCatching {
        val ai = if (Build.VERSION.SDK_INT >= 33) packageManager.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
        else @Suppress("DEPRECATION") packageManager.getApplicationInfo(pkg, 0)
        packageManager.getApplicationLabel(ai).toString()
    }.getOrNull().orEmpty().ifBlank { pkg.substringAfterLast('.') }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 7001)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 7002) {
            val access = ScreenshotHandoffHelper.checkMediaReadAccess(this)
            Toast.makeText(
                this,
                when (access) {
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.service.MediaReadAccess.FULL -> "✓ 已授予全部相册权限，截图直抓已就绪"
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.service.MediaReadAccess.PARTIAL -> "已获部分照片权限（也可在验收向导用免权限相册直选）"
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.service.MediaReadAccess.DENIED -> "未授相册读取权：验收时请点「相册直选(免权)」"
                },
                Toast.LENGTH_LONG,
            ).show()
            pushStateToWebView(force = true)
        }
    }

    private fun showSelfCheckDiagnosticSheet(pingApi: Boolean) {
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        var latestReport: SelfCheckReport? = null
        ClaudeTheme.makeBottomSheetDialog(this, "语锚 v26.9 · 全链路真机自检仪", "自动核查底层状态、权限、配额与 Live 硬件信号") { col, dialog ->
            val summaryTv = ClaudeTheme.makePillBadge(this, false, "正在探测内核与硬件信号…", ClaudeTheme.sapphire())
            col.addView(summaryTv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

            val listCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            col.addView(listCol, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

            val copyBtn = ClaudeTheme.makeTerracottaButton(this, "复制完整诊断报告 (.md) 发给 AI").apply {
                isEnabled = false
                setOnClickListener {
                    val rep = latestReport ?: return@setOnClickListener
                    (getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                        ?.setPrimaryClip(ClipData.newPlainText("语锚自检报告", rep.markdownReport))
                    Toast.makeText(this@MainActivity, "已复制完整自检报告", Toast.LENGTH_LONG).show()
                }
            }
            col.addView(copyBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

            RuntimeSelfCheckRunner.runDiagnosticAsync(this, pingApiIfConfigured = pingApi) { report ->
                main.post {
                    if (!dialog.isShowing) return@post
                    latestReport = report
                    copyBtn.isEnabled = true
                    summaryTv.text = "PASS ${report.passCount} · WARN ${report.warnCount} · FAIL ${report.failCount} (${report.versionName})"
                    val sumColor = when {
                        report.failCount > 0 -> ClaudeTheme.vermilion()
                        report.warnCount > 0 -> ClaudeTheme.warnAmber()
                        else -> ClaudeTheme.signalAccent()
                    }
                    summaryTv.setTextColor(sumColor)
                    summaryTv.background = ClaudeTheme.badgeDrawable(this@MainActivity, sumColor, false)

                    listCol.removeAllViews()
                    report.items.forEachIndexed { idx, item ->
                        if (idx > 0) listCol.addView(ClaudeTheme.makeHairlineDivider(this@MainActivity, false))
                        val sevColor = when (item.severity) {
                            CheckSeverity.PASS -> ClaudeTheme.signalAccent()
                            CheckSeverity.WARN -> ClaudeTheme.warnAmber()
                            CheckSeverity.FAIL -> ClaudeTheme.vermilion()
                        }
                        val row = LinearLayout(this@MainActivity).apply {
                            orientation = LinearLayout.VERTICAL
                            setPadding(dp(2), dp(8), dp(2), dp(8))
                        }
                        val h = LinearLayout(this@MainActivity).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                        }
                        h.addView(
                            ClaudeTheme.makePillBadge(this@MainActivity, false, item.severity.tag, sevColor),
                            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) },
                        )
                        h.addView(
                            TextView(this@MainActivity).apply {
                                text = item.title
                                maxLines = 1
                                ellipsize = TextUtils.TruncateAt.END
                                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                                typeface = ClaudeTheme.thickTitleTypeface()
                                setTextColor(ClaudeTheme.inkPrimary(false))
                            },
                            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
                        )
                        row.addView(h)
                        row.addView(ClaudeTheme.makeBodyText(this@MainActivity, false, item.summary, 11.5f).apply { setPadding(0, dp(3), 0, 0) })
                        if (item.fixHint.isNotBlank()) {
                            row.addView(
                                ClaudeTheme.makeMutedText(this@MainActivity, false, "建议：${item.fixHint}", 11f).apply {
                                    setTextColor(sevColor)
                                    setPadding(0, dp(2), 0, 0)
                                },
                            )
                        }
                        listCol.addView(row)
                    }
                    pushStateToWebView()
                }
            }
        }.show()
    }

    companion object {
        const val EXTRA_OPEN_SHEET = "open_sheet"
        private const val REQ_PICK_OBSIDIAN_TREE = 9001
        private const val REQ_PICK_QUIZ_FILE = 9002
        private const val REQ_SPEECH_HOME_INBOX = 9003
    }
}
