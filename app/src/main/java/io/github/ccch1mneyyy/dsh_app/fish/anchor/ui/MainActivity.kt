package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.*
import android.content.pm.*
import android.graphics.Color
import android.net.Uri
import android.os.*
import android.provider.*
import android.util.Log
import android.view.*
import android.webkit.*
import io.github.ccch1mneyyy.dsh_app.fish.anchor.YumaoApplication
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.*
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.*
import io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.LiveSoftKeepaliveBanner
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.*
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.Executors

/**
 * Companion Next v27.1 single-activity WebView host (`assets/next/index.html`).
 * Strictly 2 Activities total (`MainActivity` + `EnforcerGateActivity`), 1 WebView, 3 Tabs, 4 SQLite tables.
 */
class MainActivity : Activity() {
    private var webView: WebView? = null
    private lateinit var webHost: android.widget.FrameLayout
    private val uiMain = Handler(Looper.getMainLooper())
    @Volatile private var awaitingActivityResult = false
    private val bgWebReleaseTask = Runnable { runCatching { releaseWebViewMemory() } }
    private val bgExec = Executors.newFixedThreadPool(3)
    @Volatile private var selectedShot: ScreenshotFingerprint? = null
    @Volatile private var selectedDiaryPhoto: ScreenshotFingerprint? = null
    @Volatile private var pendingCameraUri: Uri? = null
    private var lastHapticMs = 0L

    private fun runBg(tag: String, block: () -> Unit) {
        if (bgExec.isShutdown) return
        runCatching {
            bgExec.execute {
                runCatching(block).onFailure { t ->
                    YumaoApplication.recordThrowable(applicationContext, tag, t)
                }
            }
        }
    }

    private fun ensureWebViewAttached() {
        if (webView != null || !::webHost.isInitialized || isFinishing || isDestroyed) return
        val wv = WebView(this).apply {
            setBackgroundColor(Color.parseColor("#FAF8F4"))
            settings.apply { javaScriptEnabled = true; domStorageEnabled = true; allowFileAccess = false; allowContentAccess = false; cacheMode = WebSettings.LOAD_NO_CACHE; textZoom = 100 }
            webChromeClient = object : WebChromeClient() { override fun onConsoleMessage(cm: ConsoleMessage?): Boolean { if (cm?.messageLevel() == ConsoleMessage.MessageLevel.ERROR) Log.e("CompanionNextWeb", "${cm.message()} @${cm.lineNumber()}"); return super.onConsoleMessage(cm) } }
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) { handleIncomingIntent(intent) }
                override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean { if (!isFinishing && !isDestroyed) runCatching { view?.loadUrl("file:///android_asset/next/index.html") }; return true }
            }
            addJavascriptInterface(NextJsBridge(), "NextBridge")
        }
        webView = wv; webHost.addView(wv, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        runCatching { wv.loadUrl("file:///android_asset/next/index.html") }.onFailure { YumaoApplication.recordThrowable(applicationContext, "webview_load", it) }
    }

    private fun releaseWebViewMemory() {
        val wv = webView ?: return
        if (AnchorA11yService.ownUiResumed || awaitingActivityResult || isChangingConfigurations) return
        webView = null; runCatching { webHost.removeView(wv) }
        runCatching { wv.stopLoading(); wv.loadUrl("about:blank"); wv.clearHistory(); wv.removeAllViews(); wv.destroy() }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestNotificationPermissionIfNeeded()
        webHost = android.widget.FrameLayout(this).apply { setBackgroundColor(Color.parseColor("#FAF8F4")) }
        setContentView(webHost); setupLightSystemBars(); ensureWebViewAttached()
        runBg("seed_default_mainline") {
            runCatching { NextDb.get(applicationContext).purgeValidationErrorPollution() }
            runCatching { NextDb.get(applicationContext).seedDefaultMainlineIfEmpty() }
            runCatching { EntertainmentFreezeController.autoFreezeIfWorkMode(applicationContext, "launch") }
            runCatching { ObsidianSafSyncService.syncLivingMemoryMirror(applicationContext) }
        }
        runCatching { AnchorGuardianService.startIfEnabled(this) }; runCatching { ServiceRevivalCoordinator.reviveAllBackgroundMonitors(this, "launch") }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33) runCatching { if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIF_PERM) }
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onStart() { super.onStart(); uiMain.removeCallbacks(bgWebReleaseTask); ensureWebViewAttached() }

    override fun onResume() {
        super.onResume()
        uiMain.removeCallbacks(bgWebReleaseTask); awaitingActivityResult = false; ensureWebViewAttached()
        AnchorA11yService.ownUiResumed = true
        NextPrefs.setLastUserActivityMs(applicationContext, TestClock.nowMs(applicationContext))
        runCatching { GrayscaleDetoxController.restoreColorIfDisabled(applicationContext) }
        runCatching { ServiceRevivalCoordinator.reviveAllBackgroundMonitors(this, "resume") }
        runBg("resume_refresh") {
            runCatching { EntertainmentFreezeController.countActuallySuspendedBlacklist(applicationContext) }
            runCatching { MatterSchedulerEngine.recomputeAllDecay(applicationContext) }
            emitAsync("refresh", buildFullStateMap())
        }
    }

    override fun onPause() { AnchorA11yService.ownUiResumed = false; super.onPause() }

    override fun onStop() {
        if (!awaitingActivityResult && !isChangingConfigurations) { uiMain.removeCallbacks(bgWebReleaseTask); uiMain.postDelayed(bgWebReleaseTask, 45_000L) }
        super.onStop()
    }

    override fun onDestroy() {
        uiMain.removeCallbacks(bgWebReleaseTask); runCatching { bgExec.shutdownNow() }
        webView?.let { wv -> webView = null; runCatching { webHost.removeView(wv) }; runCatching { wv.stopLoading(); wv.removeAllViews(); wv.destroy() } }
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        awaitingActivityResult = false; ensureWebViewAttached()
        if (resultCode != RESULT_OK) {
            if (requestCode == REQ_DIARY_CAMERA) {
                pendingCameraUri?.let { runCatching { contentResolver.delete(it, null, null) } }
                pendingCameraUri = null
            }
            return
        }
        val uri: Uri? = if (requestCode == REQ_DIARY_CAMERA) pendingCameraUri ?: data?.data else data?.data
        if (uri == null) return
        when (requestCode) {
            REQ_PICK_IMAGE -> runBg("pick_image") {
                val fp = ScreenshotHandoffHelper.inspectUri(applicationContext, uri, includeCompressed = false)
                if (fp == null) {
                    emitAsync("screenshot", mapOf("ok" to false, "reason" to "无法读取所选图片"))
                    return@runBg
                }
                val isConverge5m = NextDb.get(applicationContext).getActiveSlot().tierKind == "CONVERGE_5M"
                val proof = HardVerificationEngine.validatePhysicalProof(
                    PhysicalProofInput(
                        hasScreenshot = true, screenshotSha256 = fp.sha256, screenshotAHash = fp.aHash64,
                        screenshotModifiedWallMs = fp.modifiedWallMs,
                        recentSha256s = NextPrefs.recentSha256s(applicationContext),
                        recentAHashes = NextPrefs.recentAHashes(applicationContext),
                        lastVerifyWallMs = NextPrefs.lastVerifyWallMs(applicationContext),
                        enforceCooldownWall = !isConverge5m,
                    ),
                )
                if (proof.passed) {
                    selectedShot = fp
                    emitAsync("screenshot", mapOf("ok" to true, "name" to fp.displayName, "thumb" to fp.thumbBase64, "reason" to proof.reason))
                } else {
                    selectedShot = null
                    emitAsync("screenshot", mapOf("ok" to false, "reason" to proof.reason))
                }
            }
            REQ_DIARY_PICK, REQ_DIARY_CAMERA -> runBg("pick_diary_photo") {
                val fp = ScreenshotHandoffHelper.inspectUri(applicationContext, uri, includeCompressed = true)
                if (fp == null || fp.jpegBytes == null) {
                    emitAsync("diaryPhoto", mapOf("ok" to false, "reason" to "无法读取照片"))
                    return@runBg
                }
                val dayKey = NextDb.todayKey()
                val verifyShas = NextPrefs.todayVerifySha256s(applicationContext, dayKey)
                val recentShas = NextPrefs.recentSha256s(applicationContext)
                if (fp.sha256 in verifyShas || fp.sha256 in recentShas) {
                    selectedDiaryPhoto = null
                    emitAsync("diaryPhoto", mapOf("ok" to false, "reason" to "日记图须为独立新图，不能复用白天验收图或历史图"))
                    return@runBg
                }
                selectedDiaryPhoto = fp
                emitAsync("diaryPhoto", mapOf("ok" to true, "name" to fp.displayName, "thumb" to fp.thumbBase64))
            }
            REQ_PICK_OBSIDIAN_TREE -> runBg("bind_obsidian") {
                val (ok, msg) = ObsidianSafSyncService.bindTreeUri(applicationContext, uri, data?.flags ?: 0)
                emitAsync("toast", mapOf("message" to msg, "ok" to ok))
                emitAsync("refresh", buildFullStateMap())
            }
        }
    }

    private fun setupLightSystemBars() {
        if (isFinishing || isDestroyed) return
        runCatching {
            val w = window ?: return
            @Suppress("DEPRECATION")
            w.statusBarColor = Color.parseColor("#DAE7F2")
            @Suppress("DEPRECATION")
            w.navigationBarColor = Color.parseColor("#FAF8F4")
            @Suppress("DEPRECATION")
            w.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                w.decorView.post {
                    if (isFinishing || isDestroyed) return@post
                    runCatching {
                        w.insetsController?.let { ic ->
                            val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                            ic.setSystemBarsAppearance(mask, mask)
                        }
                    }
                }
            }
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == Intent.ACTION_SEND) {
            val mime = intent.type.orEmpty()
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
            @Suppress("DEPRECATION")
            val imageUri: Uri? = if (mime.startsWith("image/")) intent.getParcelableExtra(Intent.EXTRA_STREAM) else null
            if (sharedText.isNotEmpty() || imageUri != null) {
                runBg("gemini_share_ingest") {
                    val res = BioCognitiveCoordinator.ingestGeminiShare(applicationContext, sharedText, imageUri)
                    emitAsync("toast", mapOf("message" to (res["message"]?.toString() ?: "已接回 Gemini 分享内容")))
                    emitAsync("refresh", buildFullStateMap())
                }
            }
            return
        }
        val tab = intent.getStringExtra("open_tab").orEmpty()
        if (tab.isNotBlank()) { emitAsync("navigate", mapOf("tab" to tab)) }
    }

    private fun emitAsync(event: String, payload: Any?) {
        val safeEv = AnchorJson.encode(event)
        val json = runCatching { AnchorJson.encode(payload) }.getOrDefault("null")
        runOnUiThread {
            if (!isFinishing && !isDestroyed) {
                webView?.let { wv -> runCatching { wv.evaluateJavascript("window.__onNextAsync && window.__onNextAsync($safeEv, $json);", null) } }
            }
        }
    }

    private fun buildFullStateMap(): Map<String, Any?> {
        val ctx = applicationContext
        val now = TestClock.nowMs(ctx)
        val policy = runCatching { RuntimePolicyStore.load(ctx) }.getOrDefault(RuntimePolicyConfig())
        val rawModality = runCatching { NextPrefs.timeModality(ctx) }.getOrDefault(TimeModality.WORK)
        val modality = if (rawModality == TimeModality.LEISURE) { NextPrefs.setTimeModality(ctx, TimeModality.WORK); TimeModality.WORK } else rawModality
        val db = runCatching { NextDb.get(ctx) }.getOrNull()
        val mainlines = runCatching { db?.listMatters(lane = "MAINLINE", includeDone = false).orEmpty() }.getOrDefault(emptyList())
        val chores = runCatching { db?.listMatters(lane = "CHORE", includeDone = false).orEmpty() }.getOrDefault(emptyList())
        val dueFsrs = runCatching { db?.listDueFsrsFragments(now, 12).orEmpty() }.getOrDefault(emptyList())
        val inbox = runCatching { db?.listFragments(onlyInbox = true, limit = 20).orEmpty() }.getOrDefault(emptyList())
        val achievements = runCatching { db?.listTodayAchievements().orEmpty() }.getOrDefault(emptyList())
        val slot = runCatching { db?.getActiveSlot() }.getOrNull()
        val rec = runCatching {
            MatterSchedulerEngine.recommendFocus(modality, mainlines, chores, dueFsrs, MatterSchedulerEngine.isChoreSlotDueNow(ctx, now), now)
        }.getOrNull()
        val topTitle = rec?.title.orEmpty().ifBlank { mainlines.firstOrNull()?.title.orEmpty() }
        val topNote = ObsidianSafSyncService.findRelatedNotes(ctx, topTitle, 1).firstOrNull()
        val liveSnap = runCatching { LiveHardwareSensor.sample(ctx, now) }.getOrDefault(LiveHardwareSensor.lastSnapshot)
        val (shizukuOk, shizukuCode) = runCatching { ShizukuProbeClient.checkStatus() }.getOrDefault(false to "shizuku_offline")
        val pm = runCatching { getSystemService(POWER_SERVICE) as? PowerManager }.getOrNull()
        val batteryOk = runCatching { pm?.isIgnoringBatteryOptimizations(packageName) == true }.getOrDefault(false)
        val dayMode = runCatching { RuntimePolicyStore.currentDayMode(ctx, now) }.getOrNull()
        val activeSid = NextPrefs.lastActiveSessionId(ctx).ifBlank {
            db?.listChatSessions(limit = 1)?.firstOrNull()?.sessionId ?: "default"
        }
        val sessions = runCatching { db?.listChatSessions(limit = 20).orEmpty() }.getOrDefault(emptyList())
        val activeMsgs = runCatching { db?.listSessionMessages(activeSid, 24).orEmpty() }.getOrDefault(emptyList())
        val todayKey = NextDb.todayKey(now)
        val diaryDoneToday = NextPrefs.diaryDoneDay(ctx) == todayKey
        val diaryPendingNow = DispatchGovernor.isDiaryCheckinRequiredNow(now, diaryDoneToday, policy.diaryCheckinMinute)
        val liveSec = NextPrefs.todayLiveSec(ctx, todayKey)
        val textSec = NextPrefs.todayGeminiTextSec(ctx, todayKey)
        val quota = LiveCompanionEngine.computeTextQuota(liveSec, textSec, verifiedSlotsToday = achievements.size)
        val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
        val adminOn = runCatching { dpm?.isAdminActive(ComponentName(ctx, YumaoDeviceAdminReceiver::class.java)) == true }.getOrDefault(false)
        val battI = runCatching { registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }.getOrNull()
        val battLv = battI?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, 100) ?: 100
        val battSc = (battI?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100) ?: 100).coerceAtLeast(1)
        val battPct = ((battLv * 100) / battSc).coerceIn(0, 100)
        val battSt = battI?.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = battSt == android.os.BatteryManager.BATTERY_STATUS_CHARGING || battSt == android.os.BatteryManager.BATTERY_STATUS_FULL
        val coreMem = NextPrefs.coreMemoryBlock(ctx)
        val pendingHarvest = runCatching { AnchorJson.parse(NextPrefs.pendingGeminiHarvestJson(ctx)) as? Map<*, *> }.getOrNull()
        val notifOk = runCatching { AnchorLiveNotifListener.isPermissionGranted(ctx) }.getOrDefault(false)
        val usageOk = runCatching { UsageStatsCollector.hasPermission(ctx) }.getOrDefault(false)
        val overlayOk = runCatching { LiveSoftKeepaliveBanner.canRender(ctx) }.getOrDefault(false)
        val a11ySettingsOn = runCatching { AnchorA11yService.isEnabledInSettings(ctx) }.getOrDefault(false)
        val a11yAlive = AnchorA11yService.instance != null
        val maintRemSec = ((NextPrefs.antiTamperMaintenanceUntilMs(ctx) - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L).toInt()
        val vit = VitalityAndEnergyEngine.snapshot(ctx, now)
        val effSlots = if (NextPrefs.manualSlotTierDay(ctx) == todayKey) policy.dailyTargetSlots else vit.targetSlots
        val quotaJourney = LegoBlockScheduler.computeQuota(achievements.size, effSlots)
        val entUsedSec = runCatching { UsageStatsCollector.getTodayTotalEntertainmentSec(ctx) }.getOrDefault(0)
        val hdUsedSec = runCatching { UsageStatsCollector.getTodayHighDopamineSec(ctx, now) }.getOrDefault(0)
        val entCapMin = if (dayMode?.isWeekend == true) policy.threeTier.weekendEntDailyHardCapMin else policy.threeTier.workdayEntDailyHardCapMin
        val isRelaxed = dayMode?.isWeekend == true || dayMode?.isBusyWindow == false || (policy.redemption.daytimeIdleAutoRelaxEnabled && achievements.size >= effSlots)
        val gateMaxMin = when { dayMode?.isWeekend == true -> policy.redemption.weekendSinglePassMaxMin; isRelaxed -> policy.redemption.idleSinglePassMaxMin; else -> policy.redemption.busySinglePassMaxMin }
        val healLogs = runCatching { AnchorJson.parse(NextPrefs.a11yHealLogsJson(ctx)) as? List<*> }.getOrNull().orEmpty()

        val ws = runCatching { Agent2ApiClient.buildWorldStateSnapshot(ctx, now) }.getOrNull()
        val pendingPark = runCatching { db?.listPendingParkingLot(20).orEmpty() }.getOrDefault(emptyList())
        val autoCaps = runCatching { db?.listTodayAutoCaptures(todayKey, 8).orEmpty() }.getOrDefault(emptyList())
        val winCapMin = ws?.windowCapMin ?: MasterSchedulerEngine.windowCumulativeCapMin(dayMode ?: DayModeTruthEngine.resolve(policy, now), dayMode?.minuteOfDay ?: 720, achievements.size >= effSlots, policy.threeTier.normalized())
        val winCapRemMin = (winCapMin - (entUsedSec / 60)).coerceAtLeast(0)

        return linkedMapOf(
            "nowMs" to now, "todayKey" to todayKey, "timeModality" to modality.code, "timeModalityLabel" to modality.label,
            "dayModeOverride" to policy.dayModeTruth.mode.code,
            "dayModeLabel" to if (dayMode != null) "${dayMode.modeLabel} · ${dayMode.windowLabel}" else "学习时段",
            "isWeekend" to (dayMode?.isWeekend == true),
            "worldState" to (ws?.toMap() ?: emptyMap<String, Any?>()),
            "parkingLot" to pendingPark.map { it.toMap() },
            "autoCaptures" to autoCaps.map { it.toMap() },
            "vitality" to vit.toMap(),
            "entBudget" to linkedMapOf(
                "bankMin" to runCatching { NextPrefs.breakBankMin(ctx) }.getOrDefault(NextPrefs.BANK_DEFAULT_MIN),
                "bankMax" to NextPrefs.BANK_MAX_MIN, "singleGateMaxMin" to gateMaxMin, "isRelaxed" to isRelaxed,
                "usedTodayMin" to entUsedSec / 60, "dailyCapMin" to entCapMin,
                "windowCapMin" to winCapMin, "windowCapRemainMin" to winCapRemMin,
                "highDopamineUsedMin" to hdUsedSec / 60, "highDopamineCapMin" to policy.threeTier.highDopamineDailyCapMin,
                "rateLabel" to if (isRelaxed) "放松时段 1:1" else "学习时段 1.5:1",
            ),
            "healLogs" to healLogs,
            "voiceSpeakerEnabled" to NextPrefs.voiceSpeakerEnabled(ctx),
            "battery" to linkedMapOf("pct" to battPct, "isCharging" to isCharging, "lowRestActive" to (!isCharging && battPct in 1..15)),
            "journeyQuota" to quotaJourney.toMap(),
            "pendingGeminiHarvest" to pendingHarvest,
            "coreMemory" to coreMem.toMap(),
            "breakBankMin" to runCatching { NextPrefs.breakBankMin(ctx) }.getOrDefault(NextPrefs.BANK_DEFAULT_MIN),
            "breakBankMaxMin" to NextPrefs.BANK_MAX_MIN, "liveOnline" to liveSnap.liveOnline,
            "liveGhostSuspected" to liveSnap.ghostNotifSuspected, "liveReason" to liveSnap.reason,
            "liveQuota" to quota.toMap(),
            "diaryDoneToday" to diaryDoneToday, "diaryPendingNow" to diaryPendingNow,
            "dailyPlanDoneToday" to (NextPrefs.dailyPlanDoneDay(ctx) == todayKey),
            "ultraCleanHints" to NextPrefs.ultraCleanHintsEnabled(ctx),
            "homeHookActive" to (now < NextPrefs.homeHookUntilMs(ctx)),
            "outdoorBookmark" to NextPrefs.outdoorBookmark(ctx),
            "todayDoneCount" to achievements.size,
            "achievements" to achievements.map { it.toMap() },
            "dueFsrsCount" to dueFsrs.size,
            "offlineQuizCount" to runCatching { OfflineQuizAssetsLoader.totalOfflineCount(ctx) }.getOrDefault(0),
            "topNoteTitle" to topNote?.title.orEmpty(),
            "topFsrsHint" to dueFsrs.firstOrNull()?.summary.orEmpty(),
            "recommendation" to (rec?.toMap() ?: emptyMap<String, Any?>()),
            "activeSlot" to (slot?.toMap() ?: emptyMap<String, Any?>()),
            "mainlines" to mainlines.map { m ->
                val map = m.toMap().toMutableMap()
                val steps = LegoBlockScheduler.parseLadder(m.ladderJson, m.nextStep.ifBlank { m.stage })
                val ready = LegoBlockScheduler.currentReadyStep(steps)
                map["decayTone"] = MatterSchedulerEngine.decayTone(m.decayScore)
                map["latestFragment"] = db?.listFragments(matterId = m.id, limit = 1)?.firstOrNull()?.toMap()
                map["idleDays"] = (((now - m.lastTouchedMs).coerceAtLeast(0L) / MatterSchedulerEngine.DAY_MS) * 10).toInt() / 10.0
                map["dossier"] = runCatching { AnchorJson.parse(m.dossierJson) as? Map<*, *> }.getOrNull() ?: emptyMap<String, Any?>()
                map["ladder"] = steps.map { it.toMap() }
                map["readyStep"] = ready?.toMap()
                map["waitingCount"] = steps.count { it.state == "waiting" }
                map
            },
            "toolModSharePct" to runCatching { db?.countWeeklyToolModSharePct() ?: 0 }.getOrDefault(0),
            "chores" to chores.map { it.toMap() },
            "inboxCount" to inbox.size, "activeSessionId" to activeSid,
            "chatSessions" to sessions.map { it.toMap() },
            "sessionMessages" to activeMsgs.map { it.toMap() },
            "usage" to runCatching { UsageStatsCollector.resolveSplitUsageMap(ctx, now) }.getOrDefault(emptyMap<String, Any?>()),
            "testMode" to linkedMapOf(
                "enabled" to TestClock.isTestMode(ctx),
                "speedMultiplier" to TestClock.speedMultiplier(ctx),
                "mockActive" to (NextPrefs.testMockBaseMs(ctx) > 0L),
                "brickActive" to (NextPrefs.brickEndsMs(ctx) > System.currentTimeMillis()),
                "quietMinute" to OffscreenBrickEngine.computeDaytimeQuietMinute(todayKey),
            ),
            "guard" to linkedMapOf(
                "shizukuFreezeEnabled" to NextPrefs.shizukuFreezeEnabled(ctx),
                "studyCount" to NextPrefs.studyToolPackages(ctx).size,
                "greyCount" to NextPrefs.bufferHybridPackages(ctx).size,
                "blackCount" to NextPrefs.blacklistPackages(ctx).size,
                "actualSuspendedCount" to NextPrefs.lastKnownSuspendedCount(ctx),
                "freezeTargetCount" to runCatching { EntertainmentFreezeController.getFreezeTargets(ctx).size }.getOrDefault(0),
                "freezeStatus" to EntertainmentFreezeController.lastStatus,
                "grayscaleStatus" to GrayscaleDetoxController.lastReason,
                "bufferUsed" to NextPrefs.bufferPassesUsedToday(ctx, todayKey),
                "bufferCap" to policy.threeTier.bufferDailyMaxPasses,
                "choreSlotTime" to "%02d:%02d".format(policy.choreSlotMinute / 60, policy.choreSlotMinute % 60),
                "liveDropThresholdSec" to policy.liveDropThresholdSec, "homeWifiSsid" to policy.homeWifiSsid,
                "nightCurfewEnabled" to policy.nightCurfewEnabled, "allDayStudyLiveEnforce" to policy.allDayStudyLiveEnforce,
                "grayscaleDetoxEnabled" to policy.grayscaleDetoxEnabled, "offscreenBrickEnabled" to policy.offscreenBrickEnabled,
                "brickThresholdMin" to policy.brickScreenOnThresholdMin, "brickDurationMin" to policy.brickDurationMin,
                "daytimeRandomQuietEnabled" to policy.daytimeRandomQuietEnabled, "dailyTargetSlots" to policy.dailyTargetSlots,
                "breathingGateEnabled" to policy.breathingGateEnabled,
                "settingsAntiTamperEnabled" to NextPrefs.settingsAntiTamperEnabled(ctx),
                "meditationSound" to NextPrefs.meditationSoundEnabled(ctx),
                "meditationHaptic" to NextPrefs.meditationHapticEnabled(ctx),
                "agent2Api" to policy.agent2Api.toMap(),
                "hasAgent2Key" to NextPrefs.agent2ApiKey(ctx).isNotBlank(),
                "agent2ChannelStatus" to NextPrefs.agent2ApiChannelStatus(ctx),
                "agent2LastMsg" to NextPrefs.agent2ApiLastMsg(ctx),
                "backupApi" to policy.backupApi.toMap(),
                "hasBackupKey" to NextPrefs.backupApiKey(ctx).isNotBlank(),
                "hasPcToken" to NextPrefs.pcHubToken(ctx).isNotBlank(),
                "obsidianBound" to NextPrefs.obsidianTreeUri(ctx).isNotBlank(),
                "obsidianCount" to ObsidianSafSyncService.indexCount(ctx),
                "obsidianStatus" to NextPrefs.obsidianLastWriteStatus(ctx),
                "policyVersion" to policy.version,
                "policyVersions" to RuntimePolicyStore.listHistoryVersions(ctx).take(20),
                "deviceAdminActive" to adminOn,
                "entDailyCapMin" to if (dayMode?.isWeekend == true) policy.threeTier.weekendEntDailyHardCapMin else policy.threeTier.workdayEntDailyHardCapMin,
                "busyRate" to policy.redemption.busyCostMultiplier,
            ),
            "bio" to runCatching { BioCognitiveCoordinator.buildBioSnapshot(ctx) }.getOrDefault(emptyMap<String, Any?>()),
            "health" to linkedMapOf(
                "a11y" to a11ySettingsOn, "a11yAlive" to a11yAlive,
                "secureWrite" to A11ySelfHealer.hasOfflineSecureWritePermission(ctx),
                "notif" to notifOk, "usage" to usageOk, "overlay" to overlayOk, "shizuku" to shizukuOk,
                "shizukuCode" to shizukuCode, "battery" to batteryOk, "deviceAdmin" to adminOn,
                "a11yGuardEnabled" to NextPrefs.a11yGuardEnabled(ctx),
                "antiTamperEnabled" to NextPrefs.settingsAntiTamperEnabled(ctx),
                "maintenanceRemainingSec" to maintRemSec,
                "lastA11yHealStatus" to NextPrefs.lastA11ySelfHealStatus(ctx),
                "guardianAlive" to AnchorGuardianService.isAliveRecent(ctx),
                "lastGuardianBeatMs" to NextPrefs.lastGuardianHeartbeatMs(ctx),
                "lastGuardianReviveReason" to NextPrefs.lastGuardianReviveReason(ctx),
                "lastFgsError" to NextPrefs.lastFgsError(ctx),
                "missingCount" to listOf(a11ySettingsOn && a11yAlive, notifOk, usageOk, overlayOk, batteryOk).count { !it },
            ),
            "lastGeminiReply" to NextPrefs.lastGeminiReply(ctx),
            "lastCrash" to YumaoApplication.readLastCrash(ctx),
        )
    }

    inner class NextJsBridge {
        private inline fun safe(tag: String, block: () -> Unit) {
            runCatching(block).onFailure { t ->
                YumaoApplication.recordThrowable(applicationContext, "bridge_$tag", t)
                emitAsync("toast", mapOf("message" to "操作异常：${t.javaClass.simpleName}", "ok" to false))
            }
        }

        @JavascriptInterface fun getStateJson(): String = runCatching { AnchorJson.encode(buildFullStateMap()) }.getOrDefault("{}")

        @JavascriptInterface fun copyLastCrash() = safe("copyLastCrash") {
            val txt = YumaoApplication.readLastCrash(applicationContext)
            if (txt.isBlank()) return@safe
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("伴生崩溃日志", txt))
            emitAsync("toast", mapOf("message" to "已复制崩溃日志"))
        }

        @JavascriptInterface fun clearLastCrash() = safe("clearLastCrash") {
            YumaoApplication.clearLastCrash(applicationContext)
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun setUltraCleanHints(on: Boolean) = safe("ultraClean") {
            NextPrefs.setUltraCleanHintsEnabled(applicationContext, on)
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun setDayModeOverride(code: String) = safe("setDayMode") {
            val mode = DayModeOverride.fromCode(code)
            RuntimePolicyStore.setDayModeOverride(applicationContext, mode, durationHours = 24)
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to "日模式：${mode.label}"))
        }

        @JavascriptInterface fun setTimeModality(code: String) = safe("setModality") {
            val req = TimeModality.fromCode(code)
            val mode = if (req == TimeModality.LEISURE) TimeModality.WORK else req
            NextPrefs.setTimeModality(applicationContext, mode)
            EntertainmentFreezeController.freezeBlacklist(applicationContext, "switch_${mode.code.lowercase()}")
            emitAsync("refresh", buildFullStateMap())
            val msg = if (req == TimeModality.LEISURE) "已由作息时钟自动切学习/放松，取消手动无限放风" else "已切为${mode.label}"
            emitAsync("toast", mapOf("message" to msg))
        }

        @JavascriptInterface
        fun startSliceWithPosture(matterId: String, title: String, durationMin: Int, postureMode: String, tierKind: String, boundPkg: String) = safe("startSlice") {
            val safeDur = durationMin.coerceIn(2, 60)
            val safeTier = if (safeDur < 5 && tierKind == "FULL_10M") "MICRO_3M" else tierKind.ifBlank { if (safeDur >= 10) "FULL_10M" else "MICRO_3M" }
            val safePosture = postureMode.takeIf { it in setOf("LIVE_DESK", "OUTDOOR_VOICE", "SILENT_SINGLE_APP", "CHORE_BATCH") } ?: "LIVE_DESK"
            val db = NextDb.get(applicationContext)
            val now = System.currentTimeMillis()
            val end = now + TestClock.scaleDurationMs(applicationContext, safeDur * 60_000L, minMs = 3_000L)
            NextPrefs.setLastProductiveWorkMs(applicationContext, TestClock.nowMs(applicationContext))
            db.upsertActiveSlot(
                db.getActiveSlot().copy(
                    matterId = matterId.takeIf { it.isNotBlank() },
                    slotMode = if (safePosture == "CHORE_BATCH") "CHORE_BATCH" else "MAINLINE_SLICE",
                    postureMode = safePosture, tierKind = safeTier,
                    title = title.ifBlank { "专注切片" },
                    boundPkg = boundPkg, durationMin = safeDur, status = "RUNNING", retryCount = 0, verdictTier = "", startedMs = now,
                    endsMs = end,
                ),
            )
            RefreezeAlarmReceiver.scheduleMicroBlockAlarm(applicationContext, end)
            MicroBlockService.startOrResume(applicationContext, matterId.takeIf { it.isNotBlank() }, "MAINLINE_SLICE", title, boundPkg, safeDur, "")
            if (safePosture == "LIVE_DESK") {
                runBg("auto_live") { Agent2ApiClient.launchLiveWithModality(applicationContext, "DESK_PEN") }
            }
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun saveMicro3mBookmark(bookmark: String) = safe("saveMicro3m") {
            val slot = NextDb.get(applicationContext).getActiveSlot()
            val (ok, msg) = ConvergentVerdictEngine.applyMicroSaveToDb(applicationContext, slot, bookmark)
            emitAsync("toast", mapOf("message" to msg, "ok" to ok))
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun finishOutdoorWithBookmark(bookmark: String) = safe("finishOutdoor") {
            if (bookmark.isNotBlank()) NextPrefs.setOutdoorBookmark(applicationContext, bookmark)
            HomeWifiHookMonitor.triggerManualReturnHook(applicationContext)
            emitAsync("toast", mapOf("message" to "已存路上书签，触发回屋落座钩子"))
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun openBoundApp(pkg: String) = safe("openBoundApp") {
            val target = pkg.ifBlank { NextDb.get(applicationContext).getActiveSlot().boundPkg }
            if (target.isBlank()) { emitAsync("toast", mapOf("message" to "未绑定目标 App")); return@safe }
            packageManager.getLaunchIntentForPackage(target)?.let {
                it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); runCatching { startActivity(it) }
            }
        }

        @JavascriptInterface fun abortSlice(reason: String) = safe("abortSlice") {
            val db = NextDb.get(applicationContext)
            val slot = db.getActiveSlot()
            if (!slot.matterId.isNullOrBlank()) {
                val st = db.bumpMatterFailStreak(slot.matterId)
                if (st >= 2) emitAsync("toast", mapOf("message" to "连续 2 次中断，主线已标 BLOCKED"))
            }
            MicroBlockService.stopToIdle(applicationContext)
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun launchLiveWithModality(code: String) {
            runBg("launchLive") {
                val (ok, msg) = Agent2ApiClient.launchLiveWithModality(applicationContext, code)
                emitAsync("toast", mapOf("message" to msg, "ok" to ok))
            }
        }

        @JavascriptInterface fun harvestGeminiReply(): String = runCatching { AnchorA11yService.harvestNow(applicationContext) }.getOrDefault("")
        @JavascriptInterface fun captureScreenText(): String = AnchorA11yService.captureCurrentScreenNow()
        @JavascriptInterface fun pickScreenshot() = safe("pickShot") {
            runOnUiThread { awaitingActivityResult = true; runCatching { startActivityForResult(Intent(Intent.ACTION_PICK).apply { type = "image/*" }, REQ_PICK_IMAGE) }.onFailure { awaitingActivityResult = false } }
        }

        @JavascriptInterface
        fun submitFullVerdict(userText: String, endBookmark: String) {
            runBg("submitVerdict") {
                val db = NextDb.get(applicationContext)
                val slot = db.getActiveSlot()
                val shot = selectedShot
                val bm = endBookmark.trim()
                if (slot.tierKind == "FULL_10M" && bm.length < 3) {
                    emitAsync("verdictResult", mapOf("tier" to "RETRY", "tip" to "整块交割必留 1 句下一棒书签（至少 3 字）"))
                    return@runBg
                }
                if (slot.tierKind != "CONVERGE_5M" && TestClock.speedMultiplier(applicationContext) < 60) {
                    val cdCheck = HardVerificationEngine.validatePhysicalProof(
                        PhysicalProofInput(hasScreenshot = false, lastVerifyWallMs = NextPrefs.lastVerifyWallMs(applicationContext), enforceCooldownWall = true),
                    )
                    if (!cdCheck.passed) {
                        emitAsync("verdictResult", mapOf("tier" to "RETRY", "tip" to cdCheck.reason))
                        return@runBg
                    }
                }
                val verdict = Agent2ApiClient.evaluateFullVerdict(applicationContext, slot, userText, shot != null)
                val newBank = ConvergentVerdictEngine.applyToDb(applicationContext, slot, verdict, bm)
                if (shot != null && verdict.tier.name != "RETRY") {
                    NextPrefs.appendScreenshotFingerprint(applicationContext, shot.sha256, shot.aHash64)
                    NextPrefs.appendTodayVerifySha256(applicationContext, NextDb.todayKey(), shot.sha256)
                    selectedShot = null
                }
                if (verdict.tier.name == "PASS") {
                    ObsidianSafSyncService.syncLivingMemoryMirror(applicationContext)
                    if (RuntimePolicyStore.load(applicationContext).obsidianSync.autoWriteOnPass) {
                        ObsidianSafSyncService.writeToInbox(
                            applicationContext,
                            "PASS_${slot.title.take(10)}",
                            slot.title.ifBlank { "主线推进" },
                            listOf("pass-receipt"),
                            "口诀：${verdict.rule}\n\n下一棒书签：$bm\n\n汇报：$userText",
                            slot.matterId,
                        )
                    }
                }
                val payload = verdict.toMap().toMutableMap()
                payload["breakBankMin"] = newBank
                val fullDone = NextPrefs.completedFullBlocksToday(applicationContext, NextDb.todayKey())
                val vit = VitalityAndEnergyEngine.snapshot(applicationContext)
                payload["completedFullToday"] = fullDone
                payload["mentalEnergy"] = vit.mentalEnergy
                payload["l0Eligible"] = VitalityAndEnergyEngine.shouldAutoUnlockL0(fullDone, vit.mentalEnergy)
                emitAsync("verdictResult", payload)
                emitAsync("refresh", buildFullStateMap())
            }
        }

        // ── Partitioned Chats ──────────────────────────────────────────────────
        @JavascriptInterface fun createChatSession(matterId: String, title: String): String {
            val sid = "s_${UUID.randomUUID().toString().take(8)}"
            NextDb.get(applicationContext).collapseOldSessionsExcept(sid)
            NextPrefs.setLastActiveSessionId(applicationContext, sid)
            emitAsync("chatSwitched", mapOf("sessionId" to sid, "matterId" to matterId, "title" to title))
            emitAsync("refresh", buildFullStateMap())
            return sid
        }

        @JavascriptInterface fun switchChatSession(sessionId: String) = safe("switchChat") {
            NextDb.get(applicationContext).collapseOldSessionsExcept(sessionId)
            NextPrefs.setLastActiveSessionId(applicationContext, sessionId)
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun sendPartitionedChat(sessionId: String, matterId: String, userText: String) {
            runBg("sendChat") {
                Agent2ApiClient.sendPartitionedPingPong(applicationContext, sessionId, matterId.takeIf { it.isNotBlank() }, userText)
                emitAsync("refresh", buildFullStateMap())
            }
        }

        @JavascriptInterface fun saveNoteToObsidian(title: String, body: String, matterId: String) {
            runBg("saveObsidian") {
                val (ok, msg) = ObsidianSafSyncService.writeToInbox(applicationContext, "摘录_${title.take(8)}", title, listOf("note-capture"), body, matterId.ifBlank { null })
                emitAsync("toast", mapOf("message" to msg, "ok" to ok))
                emitAsync("refresh", buildFullStateMap())
            }
        }

        // ── Quiz Sprint (N01), FSRS (N05), Scout (N06), Warmup (N07) ──────────
        @JavascriptInterface fun getQuizDeckJson(): String = AnchorJson.encode(Agent2ApiClient.loadQuizDeck(applicationContext).map { it.toMap() })
        @JavascriptInterface fun getQuizDeckByTrackJson(track: String): String = AnchorJson.encode(Agent2ApiClient.loadQuizDeck(applicationContext, track).map { it.toMap() })

        @JavascriptInterface fun syncPcQuizBank() {
            runBg("syncQuiz") {
                val (ok, msg) = Agent2ApiClient.pullPcQuizBank(applicationContext)
                emitAsync("toast", mapOf("message" to msg, "ok" to ok))
                emitAsync("quizDeck", Agent2ApiClient.loadQuizDeck(applicationContext).map { it.toMap() })
            }
        }

        @JavascriptInterface fun generateAiQuiz(topic: String) {
            runBg("genQuiz") {
                val (ok, msg) = Agent2ApiClient.generateAiQuizItems(applicationContext, topic.ifBlank { "公考与软工" })
                emitAsync("toast", mapOf("message" to msg, "ok" to ok))
                emitAsync("quizDeck", Agent2ApiClient.loadQuizDeck(applicationContext).map { it.toMap() })
            }
        }

        @JavascriptInterface fun settleQuizSprint(solved: Int, wrong: Int, wrongStemsJson: String, topic: String) = safe("settleQuiz") {
            val now = System.currentTimeMillis()
            val noReward = DispatchGovernor.isWindDownOrCurfew(RuntimePolicyStore.currentDayMode(applicationContext, now), now)
            val v = QuizSprintEngine.evaluateSprint(solved, wrong, noReward)
            val db = NextDb.get(applicationContext)
            if (v.bankAwardMin > 0) NextPrefs.addBreakBankMin(applicationContext, v.bankAwardMin)
            val wrongArr = runCatching { AnchorJson.parse(wrongStemsJson) as? List<*> }.getOrNull().orEmpty()
            wrongArr.forEach { st ->
                val txt = st?.toString()?.trim().orEmpty()
                if (txt.isNotBlank()) {
                    db.insertFragmentIgnoreDup(
                        FragmentRow(id = "qw_${UUID.randomUUID().toString().take(8)}", matterId = null, source = "quiz_wrong", summary = txt.take(120), rawContent = topic, dueMs = now + 86_400_000L, intervalDays = 1, createdMs = now),
                    )
                }
            }
            if (v.passed) {
                db.insertFragmentIgnoreDup(
                    FragmentRow(id = "sr_${UUID.randomUUID().toString().take(8)}", matterId = null, source = "slot_receipt", summary = "[6题快通] $solved/${solved + wrong} · $topic".take(120), rawContent = v.summary, isResolved = true, createdMs = now),
                )
            }
            emitAsync("quizResult", v.toMap())
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun getDueFsrsJson(): String =
            AnchorJson.encode(NextDb.get(applicationContext).listDueFsrsFragments(System.currentTimeMillis(), 15).map { it.toMap() })

        @JavascriptInterface fun rateFsrsCard(id: String, rating: String) = safe("rateFsrs") {
            NextDb.get(applicationContext).recordFsrsReview(id, rating)
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun runMatterScout(matterId: String) {
            runBg("scout") {
                val db = NextDb.get(applicationContext)
                val m = db.getMatter(matterId) ?: return@runBg
                val qs = Agent2ApiClient.generateThreeScoutQuestions(applicationContext, m)
                var added = 0
                qs.forEach { q ->
                    val sum = "待查：$q"
                    if (!db.hasNormalizedFragmentSummary(matterId, sum) && !db.hasFragmentSummary(matterId, sum)) {
                        db.insertFragmentIgnoreDup(FragmentRow(id = "sc_${UUID.randomUUID().toString().take(8)}", matterId = matterId, source = "user_note", summary = sum, rawContent = q, createdMs = System.currentTimeMillis()))
                        added++
                    }
                }
                emitAsync("scoutResult", mapOf("matterId" to matterId, "added" to added, "questions" to qs))
                emitAsync("toast", mapOf("message" to if (added > 0) "新增 $added 条待核线索" else "线索已存在，未重复灌入"))
                emitAsync("refresh", buildFullStateMap())
            }
        }

        @JavascriptInterface fun getWarmupCase(matterId: String) {
            runBg("warmup") {
                val m = matterId.takeIf { it.isNotBlank() }?.let { NextDb.get(applicationContext).getMatter(it) }
                    ?: NextDb.get(applicationContext).listMatters(lane = "MAINLINE").firstOrNull()
                emitAsync("warmupCase", Agent2ApiClient.generateWarmupCase(applicationContext, m))
            }
        }

        // ── Matters, Fragments & Chores ────────────────────────────────────────
        @JavascriptInterface fun saveMatter(json: String): String {
            val m = runCatching { AnchorJson.parse(json) as? Map<*, *> }.getOrNull() ?: return AnchorJson.encode(mapOf("ok" to false, "message" to "参数无效"))
            val title = m["title"]?.toString()?.trim().orEmpty()
            if (title.isBlank()) return AnchorJson.encode(mapOf("ok" to false, "message" to "标题不能为空"))
            val now = System.currentTimeMillis()
            val lane = if (m["lane"]?.toString().equals("CHORE", true)) "CHORE" else "MAINLINE"
            val cat = m["category"]?.toString()?.uppercase()?.takeIf { it in setOf("CORE_GOAL", "TOOL_MOD", "LIFE") } ?: "CORE_GOAL"
            val id = m["id"]?.toString()?.trim()?.takeIf { it.isNotBlank() } ?: "${if (lane == "CHORE") "c" else "m"}_${UUID.randomUUID().toString().take(8)}"
            return try {
                val ex = NextDb.get(applicationContext).getMatter(id)
                val quota = ((m["weeklyQuotaPct"] as? Number)?.toInt() ?: ex?.weeklyQuotaPct ?: 0)
                val dueH = (m["dueInHours"] as? Number)?.toLong() ?: -1L
                val dueMs = if (dueH > 0L) now + dueH * 3_600_000L else if (dueH == 0L) 0L else ex?.dueMs ?: 0L
                val savedRow = MatterRow(id, lane, cat, title, m["stage"]?.toString() ?: ex?.stage.orEmpty(), m["nextStep"]?.toString() ?: ex?.nextStep.orEmpty(), m["boundPkg"]?.toString() ?: ex?.boundPkg.orEmpty(), dueMs, ex?.lastTouchedMs ?: now, ex?.decayScore ?: 0.0, ex?.progressSlots ?: 0, if (cat == "TOOL_MOD") quota.coerceIn(0, 15) else quota.coerceIn(0, 100), ex?.failStreak ?: 0, ex?.dossierJson ?: "{}", ex?.ladderJson ?: "{}", ex?.status ?: "ACTIVE", ex?.createdMs ?: now, now)
                NextDb.get(applicationContext).upsertMatter(savedRow)
                runCatching { BioCognitiveCoordinator.syncMatterToProcessBoard(applicationContext, savedRow) }
                MatterSchedulerEngine.recomputeAllDecay(applicationContext, now)
                emitAsync("refresh", buildFullStateMap())
                AnchorJson.encode(mapOf("ok" to true, "id" to id))
            } catch (e: Throwable) { AnchorJson.encode(mapOf("ok" to false, "message" to (e.message ?: "已达主线 3 条上限"))) }
        }

        @JavascriptInterface fun completeMatter(id: String) = safe("completeMatter") {
            val db = NextDb.get(applicationContext)
            val m = db.getMatter(id)
            db.setMatterStatus(id, "DONE")
            if (m != null) runCatching { BioCognitiveCoordinator.syncMatterToProcessBoard(applicationContext, m, markDone = true) }
            MatterSchedulerEngine.recomputeAllDecay(applicationContext)
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun quickAddChore(title: String) = safe("quickChore") {
            val clean = title.trim(); if (clean.isEmpty()) return@safe
            val now = System.currentTimeMillis()
            NextDb.get(applicationContext).upsertMatter(MatterRow("c_${UUID.randomUUID().toString().take(8)}", "CHORE", "LIFE", clean, "待清淤", clean, lastTouchedMs = now, createdMs = now, updatedMs = now))
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to "已收入杂事池"))
        }

        @JavascriptInterface fun getMatterDetailJson(matterId: String): String = runCatching {
            val db = NextDb.get(applicationContext)
            val frags = if (matterId == "INBOX") db.listFragments(onlyInbox = true) else db.listFragments(matterId = matterId)
            val bookmarks = if (matterId == "INBOX") emptyList() else db.listBookmarkHistory(matterId, 8)
            AnchorJson.encode(linkedMapOf("fragments" to frags.map { it.toMap() }, "bookmarks" to bookmarks.map { it.toMap() }))
        }.getOrDefault("{}")

        @JavascriptInterface fun addFragmentNote(matterId: String, summary: String) = safe("addFrag") {
            val clean = summary.trim(); if (clean.isEmpty()) return@safe
            NextDb.get(applicationContext).insertFragmentIgnoreDup(FragmentRow("un_${UUID.randomUUID().toString().take(8)}", matterId.takeIf { it.isNotBlank() && it != "INBOX" }, "user_note", summary = clean.take(120), rawContent = clean, createdMs = System.currentTimeMillis()))
            MatterSchedulerEngine.recomputeAllDecay(applicationContext)
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun deleteFragment(fragmentId: String) = safe("delFrag") {
            NextDb.get(applicationContext).deleteFragment(fragmentId)
            MatterSchedulerEngine.recomputeAllDecay(applicationContext)
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun exportMatterToGemini(matterId: String) {
            runBg("exportGemini") {
                val db = NextDb.get(applicationContext)
                val m = db.getMatter(matterId) ?: return@runBg
                val frags = db.listFragments(matterId = matterId, onlyUnresolved = true, limit = 10)
                val (ok, msg) = Agent2ApiClient.launchMainlineIntoGemini(applicationContext, m, frags)
                emitAsync("toast", mapOf("message" to msg, "ok" to ok))
            }
        }

        @JavascriptInterface fun resolveFragment(fragmentId: String) = safe("resolveFrag") {
            NextDb.get(applicationContext).markFragmentResolved(fragmentId, true)
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun reassignFragment(fragmentId: String, matterId: String) = safe("reassignFrag") {
            NextDb.get(applicationContext).reassignFragment(fragmentId, matterId.takeIf { it.isNotBlank() && it != "INBOX" })
            MatterSchedulerEngine.recomputeAllDecay(applicationContext)
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to "碎片已归类"))
        }

        @JavascriptInterface fun importPlanJson(raw: String) = safe("importPlan") {
            val clean = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.Stage2RubricNormalizer.stripCodeFences(raw)
            val arr = runCatching { AnchorJson.parse(io.github.ccch1mneyyy.dsh_app.fish.anchor.core.Stage2RubricNormalizer.extractFirstJson(clean) ?: clean) as? List<*> }.getOrNull().orEmpty()
            var okCount = 0
            val db = NextDb.get(applicationContext)
            val now = System.currentTimeMillis()
            arr.forEach { item ->
                val m = item as? Map<*, *> ?: return@forEach
                val title = m["title"]?.toString()?.trim().orEmpty()
                if (title.isBlank()) return@forEach
                val stage = m["stage"]?.toString()?.trim().orEmpty()
                val next = (m["next_step"] ?: m["nextStep"])?.toString()?.trim().orEmpty()
                val ok = runCatching {
                    db.upsertMatter(MatterRow("m_${UUID.randomUUID().toString().take(8)}", "MAINLINE", "CORE_GOAL", title.take(24), stage, next, lastTouchedMs = now, createdMs = now, updatedMs = now))
                }.isSuccess
                if (ok) okCount++
            }
            MatterSchedulerEngine.recomputeAllDecay(applicationContext, now)
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to if (okCount > 0) "已导入 $okCount 条主线" else "未导入（请检查 JSON 或主线已满 3 条）"))
        }

        // ── Config: Agent2API, Obsidian SAF, App Tiers, Policy Rollback ────────
        @Volatile private var lastKnownClipText = ""

        @JavascriptInterface fun saveAgent2ApiConfig(json: String) = safe("saveA2") {
            val m = runCatching { AnchorJson.parse(json) as? Map<*, *> }.getOrNull() ?: return@safe
            val key = m["apiKey"]?.toString()
            if (key != null && key != "***KEEP***") NextPrefs.setAgent2ApiKey(applicationContext, key)
            val bkKey = m["backupApiKey"]?.toString()
            if (bkKey != null && bkKey != "***KEEP***") NextPrefs.setBackupApiKey(applicationContext, bkKey)
            val pcTok = m["pcHubToken"]?.toString()
            if (pcTok != null && pcTok != "***KEEP***") NextPrefs.setPcHubToken(applicationContext, pcTok)

            val cur = RuntimePolicyStore.load(applicationContext)
            val chainRaw = m["modelsChainCsv"]?.toString().orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
            val nextA2 = cur.agent2Api.copy(
                baseUrl = m["baseUrl"]?.toString() ?: cur.agent2Api.baseUrl,
                activeModel = m["activeModel"]?.toString()?.trim()?.ifBlank { cur.agent2Api.activeModel } ?: cur.agent2Api.activeModel,
                system2Model = m["system2Model"]?.toString()?.trim()?.ifBlank { cur.agent2Api.system2Model } ?: cur.agent2Api.system2Model,
                docModel = m["docModel"]?.toString()?.trim()?.ifBlank { cur.agent2Api.docModel } ?: cur.agent2Api.docModel,
                modelsChain = if (chainRaw.isNotEmpty()) chainRaw else cur.agent2Api.modelsChain,
                pcHubBaseUrl = m["pcHubBaseUrl"]?.toString() ?: cur.agent2Api.pcHubBaseUrl,
                pcVaultBriefEnabled = (m["pcVaultBriefEnabled"] as? Boolean) ?: cur.agent2Api.pcVaultBriefEnabled,
                pcSyncEnabled = (m["pcSyncEnabled"] as? Boolean) ?: cur.agent2Api.pcSyncEnabled,
                deepTutorUrl = m["deepTutorUrl"]?.toString() ?: cur.agent2Api.deepTutorUrl,
            )
            val nextBk = cur.backupApi.copy(
                enabled = (m["backupEnabled"] as? Boolean) ?: cur.backupApi.enabled,
                baseUrl = m["backupBaseUrl"]?.toString() ?: cur.backupApi.baseUrl,
                model = m["backupModel"]?.toString() ?: cur.backupApi.model,
            )
            RuntimePolicyStore.save(applicationContext, cur.copy(agent2Api = nextA2, backupApi = nextBk), "user", "更新 Agent2API 多模型分工与备用网关配置")
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to "网关与多模型分工已保存"))
        }

        @JavascriptInterface fun probeAgent2ApiModels(modelsCsv: String) {
            runBg("probeA2") {
                val list = modelsCsv.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                val res = Agent2ApiClient.probeModelsHealth(applicationContext, list)
                emitAsync("a2ProbeResult", mapOf("items" to res.map { it.toMap() }))
            }
        }

        @JavascriptInterface fun testAgent2ApiModels(baseUrl: String, apiKey: String) {
            runBg("testA2") {
                val (ok, msg, list) = Agent2ApiClient.testAndFetchModels(applicationContext, baseUrl, apiKey)
                emitAsync("a2ModelsResult", mapOf("ok" to ok, "message" to msg, "models" to list))
                emitAsync("refresh", buildFullStateMap())
            }
        }

        @JavascriptInterface fun syncPcWalletNow() {
            runBg("syncPc") {
                val (ok, msg) = Agent2ApiClient.syncSingleWalletWithPc(applicationContext)
                emitAsync("toast", mapOf("message" to msg, "ok" to ok))
                emitAsync("refresh", buildFullStateMap())
            }
        }

        @JavascriptInterface fun openDeepTutor5g() = safe("openDT") {
            val url = RuntimePolicyStore.load(applicationContext).agent2Api.deepTutorUrl
            if (url.isBlank()) { emitAsync("toast", mapOf("message" to "请先在「守卫」填写 DeepTutor 地址")); return@safe }
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }

        @JavascriptInterface fun pickObsidianFolder() = safe("pickObs") {
            runOnUiThread {
                val i = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                awaitingActivityResult = true; runCatching { startActivityForResult(i, REQ_PICK_OBSIDIAN_TREE) }.onFailure { awaitingActivityResult = false }
            }
        }

        @JavascriptInterface fun reindexObsidian() {
            runBg("reindexObs") {
                val (_, msg) = ObsidianSafSyncService.reindexVault(applicationContext)
                emitAsync("toast", mapOf("message" to msg))
                emitAsync("refresh", buildFullStateMap())
            }
        }

        @JavascriptInterface fun exportTodayReportToObsidian() {
            runBg("exportReport") {
                val (ok, msg) = ObsidianSafSyncService.exportTodayReport(applicationContext)
                emitAsync("toast", mapOf("message" to msg, "ok" to ok))
                emitAsync("refresh", buildFullStateMap())
            }
        }

        @JavascriptInterface fun saveChoreSlotTime(hhmm: String) = safe("saveChoreTime") {
            val parts = hhmm.trim().split(':')
            val h = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(6, 23) ?: 17
            val min = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 30
            val cur = RuntimePolicyStore.load(applicationContext)
            RuntimePolicyStore.save(applicationContext, cur.copy(choreSlotMinute = h * 60 + min), "user", "调整清淤槽时间")
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to "清淤槽设为 %02d:%02d".format(h, min)))
        }

        @JavascriptInterface fun saveGuardOptions(liveDropSec: Int, homeWifiSsid: String, nightCurfew: Boolean) = safe("guardOpts") {
            val cur = RuntimePolicyStore.load(applicationContext)
            RuntimePolicyStore.save(applicationContext, cur.copy(liveDropThresholdSec = if (liveDropSec >= 25) 30 else 15, homeWifiSsid = homeWifiSsid, nightCurfewEnabled = nightCurfew), "user", "更新围栏与宵禁设置")
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to "守卫选项已更新"))
        }

        @JavascriptInterface
        fun saveGuardOptionsV2(
            liveDropSec: Int,
            homeWifiSsid: String,
            nightCurfew: Boolean,
            allDayLive: Boolean,
            grayscaleDetox: Boolean,
            brickEnabled: Boolean,
            brickThresholdMin: Int,
            brickDurMin: Int,
            daytimeQuiet: Boolean,
        ) = safe("guardOptsV2") {
            val cur = RuntimePolicyStore.load(applicationContext)
            RuntimePolicyStore.save(
                applicationContext,
                cur.copy(
                    liveDropThresholdSec = if (liveDropSec >= 25) 30 else 15,
                    homeWifiSsid = homeWifiSsid, nightCurfewEnabled = nightCurfew, allDayStudyLiveEnforce = allDayLive,
                    grayscaleDetoxEnabled = grayscaleDetox, offscreenBrickEnabled = brickEnabled,
                    brickScreenOnThresholdMin = brickThresholdMin.coerceIn(15, 120),
                    brickDurationMin = brickDurMin.coerceIn(5, 25),
                    daytimeRandomQuietEnabled = daytimeQuiet,
                ),
                "user",
                "更新 v27.3 守卫与变砖设置",
            )
            if (!grayscaleDetox) GrayscaleDetoxController.setGrayscale(applicationContext, false, "用户关闭")
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to "守卫与变砖设置已保存"))
        }

        @JavascriptInterface fun triggerOffscreenBrickNow(durationMin: Int) = safe("brickNow") {
            val now = System.currentTimeMillis()
            val durMs = TestClock.scaleDurationMs(applicationContext, durationMin.coerceIn(1, 25) * 60_000L, minMs = 15_000L)
            val act = OffscreenBrickEngine.activateBrick(now, durMs, "手动开启静默离屏，手机扣放桌面休息。")
            NextPrefs.saveBrickSnapshot(applicationContext, act.endsMs, act.emergencyUsed, act.emergencyEndsMs, act.reason)
            GrayscaleDetoxController.setGrayscale(applicationContext, true, "手动变砖")
            EnforcerGateActivity.launchMode(applicationContext, EnforcerGateActivity.MODE_OFFSCREEN_BRICK, label = "强制离屏", reason = act.reason)
        }

        @JavascriptInterface fun listRedeemableAppsJson(): String = runCatching {
            val pm = packageManager
            val blk = NextPrefs.blacklistPackages(applicationContext)
            val hyb = NextPrefs.bufferHybridPackages(applicationContext)
            val items = (blk.map { it to "BLACK" } + hyb.map { it to "HYBRID" })
                .distinctBy { it.first }
                .filter { (pkg, _) -> pm.getLaunchIntentForPackage(pkg) != null }
                .map { (pkg, tier) ->
                    linkedMapOf("pkg" to pkg, "label" to UsageStatsCollector.resolveLabel(pm, pkg), "tier" to tier, "highDopamine" to ProtectedAppPolicy.isHighDopaminePackage(pkg))
                }
            AnchorJson.encode(items)
        }.getOrDefault("[]")

        @JavascriptInterface fun redeemAppPass(pkg: String, minutes: Int) = safe("redeemApp") {
            val target = pkg.trim()
            if (target.isBlank()) { emitAsync("toast", mapOf("message" to "请选择要兑换的 App", "ok" to false)); return@safe }
            val policy = RuntimePolicyStore.load(applicationContext)
            val now = TestClock.nowMs(applicationContext)
            val today = NextDb.todayKey(now)
            val diaryPending = target in NextPrefs.blacklistPackages(applicationContext) &&
                DispatchGovernor.isDiaryCheckinRequiredNow(now, NextPrefs.diaryDoneDay(applicationContext) == today, policy.diaryCheckinMinute)
            val hdPkg = ProtectedAppPolicy.isHighDopaminePackage(target)
            val q = RewardRedemptionEngine.quote(
                requestedPassMin = minutes.coerceIn(5, 45), currentBankMin = NextPrefs.breakBankMin(applicationContext),
                dayMode = RuntimePolicyStore.currentDayMode(applicationContext, now), policy = policy,
                entTotalTodaySec = UsageStatsCollector.getTodayTotalEntertainmentSec(applicationContext),
                globalRedeemCooldownUntilMs = NextPrefs.globalRedeemCooldownUntilMs(applicationContext), nowMs = now,
                diaryRequiredPending = diaryPending,
                dailyQuotaMet = NextPrefs.completedFullBlocksToday(applicationContext, today) >= policy.dailyTargetSlots,
                isHighDopaminePkg = hdPkg, highDopamineTodaySec = if (hdPkg) UsageStatsCollector.getTodayHighDopamineSec(applicationContext, now) else 0,
            )
            if (!q.allowed) { emitAsync("toast", mapOf("message" to q.rejectReason, "ok" to false)); return@safe }
            NextPrefs.addBreakBankMin(applicationContext, -q.bankCostMin)
            val label = UsageStatsCollector.resolveLabel(packageManager, target)
            EntertainmentFreezeController.grantSingleAppPass(applicationContext, target, q.grantedPassMin, q.cooldownAfterMin) { _, msg ->
                emitAsync("toast", mapOf("message" to "$label：$msg（扣 ${q.bankCostMin} 积分）", "ok" to true))
                emitAsync("refresh", buildFullStateMap())
            }
        }

        @JavascriptInterface fun setTestModeConfig(enabled: Boolean, speedMultiplier: Int, presetCode: String) = safe("testCfg") {
            NextPrefs.setTestModeEnabled(applicationContext, enabled)
            if (enabled) {
                NextPrefs.setTestSpeedMultiplier(applicationContext, if (speedMultiplier >= 60) 60 else 1)
                if (presetCode == "clear") {
                    NextPrefs.setTestMockClock(applicationContext, 0L, 0L)
                } else if (presetCode.isNotBlank()) {
                    val epoch = TestClock.presetToEpochMs(presetCode)
                    if (epoch > 0L) NextPrefs.setTestMockClock(applicationContext, epoch, System.currentTimeMillis())
                }
            }
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to if (!enabled) "已关闭 Test Mode 并复位 1x" else "Test Mode 已更新"))
        }

        @JavascriptInterface fun testIgniteAction(action: String) = safe("testIgnite") {
            val app = applicationContext
            when (action) {
                "freeze_now" -> {
                    EntertainmentFreezeController.autoFreezeIfWorkMode(app, "test_mode", throttleMs = 0L, force = true)
                    val susp = EntertainmentFreezeController.countActuallySuspendedBlacklist(app)
                    emitAsync("toast", mapOf("message" to "已触发冻结 · OS 已冻 $susp 个纯娱乐 App"))
                    emitAsync("refresh", buildFullStateMap())
                }
                "micro_ping" -> EnforcerGateActivity.launchMode(app, EnforcerGateActivity.MODE_MICRO_PING, label = "及时汇报", reason = "测试台：写具体对象或题号（有效 +2 分）")
                "blind_box" -> EnforcerGateActivity.launchMode(app, EnforcerGateActivity.MODE_RANDOM_BOX, label = "3 分钟清脑", reason = "测试台：随机盲盒演示", matterId = "MEDITATE_3M")
                "brick_demo" -> {
                    val now = System.currentTimeMillis()
                    val act = OffscreenBrickEngine.activateBrick(now, 15_000L, "测试台演示：15s 变砖 + 单次紧急口")
                    NextPrefs.saveBrickSnapshot(app, act.endsMs, act.emergencyUsed, act.emergencyEndsMs, act.reason)
                    EnforcerGateActivity.launchMode(app, EnforcerGateActivity.MODE_OFFSCREEN_BRICK, label = "强制离屏", reason = act.reason)
                }
                "diary_gate" -> EnforcerGateActivity.launchMode(app, EnforcerGateActivity.MODE_DIARY_CHECKIN, label = "今朝日记", reason = "测试台：22:00 独立图文日记门禁")
                "live_drop" -> EnforcerGateActivity.launchMode(app, EnforcerGateActivity.MODE_LIVE_REQUIRED, label = "Live 掉线测试", reason = "测试台：模拟硬件确认 Live 离线 15s")
                "export_gemini" -> {
                    val m = NextDb.get(app).listMatters(lane = "MAINLINE").firstOrNull()
                    if (m != null) exportMatterToGemini(m.id) else emitAsync("toast", mapOf("message" to "请先新建 1 条主线"))
                }
                "grayscale_demo" -> {
                    val next = !GrayscaleDetoxController.isGrayActive
                    GrayscaleDetoxController.setGrayscale(app, next, "测试台切换")
                    emitAsync("toast", mapOf("message" to GrayscaleDetoxController.lastReason))
                    emitAsync("refresh", buildFullStateMap())
                }
            }
        }

        @JavascriptInterface fun runTenPointSelfCheckJson(): String = runCatching {
            val app = applicationContext
            val db = NextDb.get(app)
            val js = runCatching { assets.open("next/app.js").bufferedReader(Charsets.UTF_8).use { it.readText() } }.getOrDefault("")
            val asyncEventsOk = listOf("quizDeck", "quizResult", "chatSwitched", "scoutResult").all { js.contains("\"$it\"") }
            val bridgeOk = listOf("setDayModeOverride", "deleteFragment", "exportMatterToGemini", "redeemAppPass", "runTenPointSelfCheckJson").all { js.contains(it) }
            val a11yOk = AnchorA11yService.isEnabledInSettings(app)
            val (shizukuOk, _) = ShizukuProbeClient.checkStatus()
            val suspCnt = EntertainmentFreezeController.countActuallySuspendedBlacklist(app)
            val dayMode = RuntimePolicyStore.currentDayMode(app)
            val quizCnt = OfflineQuizAssetsLoader.totalOfflineCount(app)
            val pollutionCnt = db.countValidationErrorPollution()
            val realMinSum = db.listMonthRealFocusMinutesByDay(NextDb.todayKey(TestClock.nowMs(app)).take(7)).values.sum()
            val brickOn = NextPrefs.brickEndsMs(app) > System.currentTimeMillis()
            val items = listOf(
                linkedMapOf("name" to "JS 桥接完整性", "ok" to bridgeOk, "detail" to if (bridgeOk) "关键桥接齐全" else "存在缺失调用"),
                linkedMapOf("name" to "4 大异步事件覆盖", "ok" to asyncEventsOk, "detail" to if (asyncEventsOk) "4/4 已接通" else "存在丢弃事件"),
                linkedMapOf("name" to "无障碍守卫活跃", "ok" to a11yOk, "detail" to if (a11yOk) "在线" else "未开启"),
                linkedMapOf("name" to "Shizuku 在线", "ok" to shizukuOk, "detail" to if (shizukuOk) "已授权" else "离线（伴侣模式兜底）"),
                linkedMapOf("name" to "实际已冻纯娱乐数", "ok" to (suspCnt > 0 || !shizukuOk), "detail" to "${suspCnt} 个已冻"),
                linkedMapOf("name" to "日模式覆盖源", "ok" to true, "detail" to "${dayMode.modeLabel}·${dayMode.windowLabel}"),
                linkedMapOf("name" to "离线大题库非空", "ok" to (quizCnt >= 600), "detail" to "${quizCnt} 题就绪"),
                linkedMapOf("name" to "报错污染库为 0", "ok" to (pollutionCnt == 0), "detail" to "${pollutionCnt} 条污染"),
                linkedMapOf("name" to "日历真实分钟源", "ok" to true, "detail" to "本月实计 ${realMinSum}m"),
                linkedMapOf("name" to "离屏变砖锁状态", "ok" to true, "detail" to if (brickOn) "变砖生效中" else "待机正常"),
            )
            AnchorJson.encode(items)
        }.getOrDefault("[]")

        @JavascriptInterface fun listInstalledAppsJson(): String = runCatching {
            val pm = packageManager
            val blk = NextPrefs.blacklistPackages(applicationContext).toSet()
            val hyb = NextPrefs.bufferHybridPackages(applicationContext).toSet()
            val stu = NextPrefs.studyToolPackages(applicationContext).toSet()
            val gen = NextPrefs.extraSafePackages(applicationContext).toSet()
            val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
                .filter { ai ->
                    val p = ai.packageName
                    val sysFlag = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                    val hasLaunch = pm.getLaunchIntentForPackage(p) != null
                    val explicit = p in blk || p in hyb
                    explicit || (!ProtectedAppPolicy.isConstitutionalProtected(p, packageName) && !ProtectedAppPolicy.isSystemFrameworkPackage(p, sysFlag, hasLaunch))
                }
                .map {
                    val tier = when { it.packageName in blk -> "BLACK"; it.packageName in hyb -> "HYBRID"; it.packageName in stu -> "STUDY"; it.packageName in gen -> "GENTLE"; else -> "NONE" }
                    linkedMapOf("pkg" to it.packageName, "label" to pm.getApplicationLabel(it).toString(), "tier" to tier)
                }
                .sortedBy { it["label"].toString() }
            AnchorJson.encode(apps)
        }.getOrDefault("[]")

        @JavascriptInterface fun saveAppTiers(blackJson: String, hybridJson: String, studyJson: String) =
            persistAppTiers(blackJson, hybridJson, studyJson, null)

        @JavascriptInterface fun saveAppTiersV2(blackJson: String, hybridJson: String, studyJson: String, gentleJson: String) =
            persistAppTiers(blackJson, hybridJson, studyJson, gentleJson)

        private fun persistAppTiers(blackJson: String, hybridJson: String, studyJson: String, gentleJson: String?) = safe("saveTiers") {
            fun parse(s: String) = (runCatching { AnchorJson.parse(s) as? List<*> }.getOrNull().orEmpty()).mapNotNull { it?.toString() }
            NextPrefs.setBlacklistPackages(applicationContext, parse(blackJson))
            NextPrefs.setBufferHybridPackages(applicationContext, parse(hybridJson))
            NextPrefs.setStudyToolPackages(applicationContext, parse(studyJson))
            if (gentleJson != null) NextPrefs.setExtraSafePackages(applicationContext, parse(gentleJson))
            EntertainmentFreezeController.freezeBlacklist(applicationContext, "tiers_updated")
            emitAsync("refresh", buildFullStateMap()); emitAsync("toast", mapOf("message" to "App 分级已保存并生效"))
        }

        @JavascriptInterface fun toggleFreeze(on: Boolean) = safe("freeze") {
            NextPrefs.setShizukuFreezeEnabled(applicationContext, on)
            if (on) EntertainmentFreezeController.freezeBlacklist(applicationContext, "user_on")
            else EntertainmentFreezeController.unfreezeAll(applicationContext, "user_off")
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun rollbackPolicyVersion(ver: Int) = safe("rollback") {
            val res = RuntimePolicyStore.rollbackToVersion(applicationContext, ver)
            emitAsync("toast", mapOf("message" to if (res != null) "已回滚策略至 v$ver" else "未找到该版本"))
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun redeemHybridPass(minutes: Int) = safe("redeem") {
            val pkg = NextPrefs.bufferHybridPackages(applicationContext).firstOrNull() ?: return@safe
            val policy = RuntimePolicyStore.load(applicationContext)
            val now = System.currentTimeMillis()
            val today = NextDb.todayKey(now)
            val diaryPending = DispatchGovernor.isDiaryCheckinRequiredNow(now, NextPrefs.diaryDoneDay(applicationContext) == today, policy.diaryCheckinMinute)
            val hdPkg = ProtectedAppPolicy.isHighDopaminePackage(pkg)
            val q = RewardRedemptionEngine.quote(minutes.coerceIn(5, 45), NextPrefs.breakBankMin(applicationContext), RuntimePolicyStore.currentDayMode(applicationContext), policy, UsageStatsCollector.getTodayTotalEntertainmentSec(applicationContext), NextPrefs.globalRedeemCooldownUntilMs(applicationContext), now, diaryPending, NextPrefs.completedFullBlocksToday(applicationContext, today) >= policy.dailyTargetSlots, hdPkg, if (hdPkg) UsageStatsCollector.getTodayHighDopamineSec(applicationContext, now) else 0)
            if (!q.allowed) { emitAsync("toast", mapOf("message" to q.rejectReason, "ok" to false)); return@safe }
            NextPrefs.addBreakBankMin(applicationContext, -q.bankCostMin)
            EntertainmentFreezeController.grantSingleAppPass(applicationContext, pkg, q.grantedPassMin, q.cooldownAfterMin)
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to "已兑换 ${q.grantedPassMin}m"))
        }

        @JavascriptInterface fun haptic(kind: String) {
            val now = System.currentTimeMillis()
            if (kind == "tick" && now - lastHapticMs < 32L) return
            lastHapticMs = now
            if (kind == "tick") {
                runOnUiThread {
                    runCatching {
                        webView?.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                    }
                }
            }
            runCatching {
                val vib = if (Build.VERSION.SDK_INT >= 31) {
                    (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                }
                val (ms, amp) = when (kind) {
                    "stamp" -> 42L to 220
                    "tap" -> 16L to 120
                    else -> 8L to 65
                }
                vib?.vibrate(VibrationEffect.createOneShot(ms, amp))
            }
        }

        @JavascriptInterface fun pickDiaryPhoto(useCamera: Boolean) = safe("pickDiary") {
            runOnUiThread {
                if (useCamera) {
                    val cv = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, "yumao_diary_${System.currentTimeMillis()}.jpg")
                        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    }
                    val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv)
                    pendingCameraUri = uri
                    val i = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                        if (uri != null) putExtra(MediaStore.EXTRA_OUTPUT, uri)
                        addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    awaitingActivityResult = true; runCatching { startActivityForResult(i, REQ_DIARY_CAMERA) }.onFailure { awaitingActivityResult = false }
                } else {
                    awaitingActivityResult = true; runCatching { startActivityForResult(Intent(Intent.ACTION_PICK).apply { type = "image/*" }, REQ_DIARY_PICK) }.onFailure { awaitingActivityResult = false }
                }
            }
        }

        @JavascriptInterface fun submitDailyDiary(text: String) {
            runBg("submitDiary") {
                val clean = text.trim()
                val nonWsLen = clean.replace(Regex("\\s+"), "").length
                val photo = selectedDiaryPhoto
                if (photo == null || photo.jpegBytes == null) {
                    emitAsync("diaryResult", mapOf("ok" to false, "message" to "请先拍 1 张或选 1 张独立新图"))
                    return@runBg
                }
                if (nonWsLen < 15) {
                    emitAsync("diaryResult", mapOf("ok" to false, "message" to "文字至少 15 字（当前 ${nonWsLen} 字）"))
                    return@runBg
                }
                val now = System.currentTimeMillis()
                val dayKey = NextDb.todayKey(now)
                val timeLbl = SimpleDateFormat("HHmm", Locale.US).apply { timeZone = TimeZone.getTimeZone("Asia/Shanghai") }.format(Date(now))
                val photoName = "${dayKey}_${timeLbl}.jpg"
                val (syncState, relPath, syncMsg) = ObsidianSafSyncService.syncDiaryEntryDualPath(applicationContext, dayKey, "${timeLbl.take(2)}:${timeLbl.takeLast(2)}", clean, photo.jpegBytes, photoName)
                val metaJson = AnchorJson.encode(linkedMapOf("photoFileName" to photoName, "text" to clean, "sha256" to photo.sha256))
                NextDb.get(applicationContext).insertFragmentIgnoreDup(
                    FragmentRow(
                        id = "dr_${UUID.randomUUID().toString().take(8)}",
                        matterId = null, source = "diary_entry", externalUid = "diary_$dayKey",
                        summary = clean.take(110),
                        rawContent = metaJson, isResolved = true, syncState = syncState, obsidianPath = relPath, createdMs = now,
                    ),
                )
                NextPrefs.appendScreenshotFingerprint(applicationContext, photo.sha256, photo.aHash64)
                NextPrefs.setDiaryDoneDay(applicationContext, dayKey)
                selectedDiaryPhoto = null
                emitAsync("diaryResult", mapOf("ok" to true, "message" to "已打卡 · $syncMsg"))
                emitAsync("refresh", buildFullStateMap())
            }
        }

        @JavascriptInterface fun getCalendarMonthJson(yearMonth: String): String = runCatching {
            val db = NextDb.get(applicationContext)
            val ym = yearMonth.takeIf { Regex("^\\d{4}-\\d{2}$").matches(it) } ?: NextDb.todayKey().take(7)
            val counts = db.listAchievementCountsByDay(ym)
            val diaries = db.listDiaryEntriesForMonth(ym).mapNotNull { it.externalUid?.removePrefix("diary_") }.toSet()
            val today = NextDb.todayKey()
            val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai"))
            val y = ym.take(4).toInt()
            val mo = ym.substring(5, 7).toInt()
            cal.set(y, mo - 1, 1, 12, 0, 0)
            val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
            val firstDow = ((cal.get(Calendar.DAY_OF_WEEK) + 5) % 7)
            var qualified = 0
            var streak = 0
            var countingStreak = true
            val days = ArrayList<Map<String, Any?>>()
            for (d in 1..daysInMonth) {
                val dk = "$ym-%02d".format(d)
                val cnt = counts[dk] ?: 0
                val hasDiary = dk in diaries
                if (cnt > 0 || hasDiary) qualified++
                val level = when { cnt >= 4 -> 3; cnt >= 2 -> 2; cnt >= 1 || hasDiary -> 1; else -> 0 }
                days.add(linkedMapOf("day" to d, "dayKey" to dk, "count" to cnt, "level" to level, "hasDiary" to hasDiary, "isToday" to (dk == today)))
            }
            for (i in days.size - 1 downTo 0) {
                val dm = days[i]
                if (dm["dayKey"].toString() > today) continue
                if (countingStreak && (dm["level"] as Int) > 0) streak++
                else if (dm["dayKey"].toString() < today) countingStreak = false
            }
            val realMinByDay = db.listMonthRealFocusMinutesByDay(ym)
            val usageMonthMin = realMinByDay.values.sum()
            AnchorJson.encode(linkedMapOf("yearMonth" to ym, "firstDowOffset" to firstDow, "days" to days, "streakDays" to streak, "qualifiedDays" to qualified, "totalRealMinutes" to usageMonthMin, "approxHours" to (usageMonthMin / 60)))
        }.getOrDefault("{}")

        @JavascriptInterface fun getDayDetailJson(dayKey: String): String = runCatching {
            val db = NextDb.get(applicationContext)
            val diary = db.getDiaryEntry(dayKey)
            val meta = diary?.rawContent?.let { runCatching { AnchorJson.parse(it) as? Map<*, *> }.getOrNull() }
            val photoName = meta?.get("photoFileName")?.toString().orEmpty()
            val thumb = if (photoName.isNotBlank()) ScreenshotHandoffHelper.readPrivateDiaryPhotoThumb(applicationContext, photoName) else ""
            val items = db.listDayTimeline(dayKey).map { it.toMap() }
            AnchorJson.encode(linkedMapOf("dayKey" to dayKey, "hasDiary" to (diary != null), "diaryText" to (meta?.get("text")?.toString() ?: diary?.summary.orEmpty()), "diaryThumb" to thumb, "syncState" to diary?.syncState.orEmpty(), "items" to items))
        }.getOrDefault("{}")

        @JavascriptInterface fun checkThreeBallBrake(matterId: String, durationMin: Int): String = runCatching {
            val m = matterId.takeIf { it.isNotBlank() }?.let { NextDb.get(applicationContext).getMatter(it) }
                ?: NextDb.get(applicationContext).listMatters(lane = "MAINLINE").firstOrNull()
            val need = DualModeStrategistEngine.shouldRequireThreeBallBrake(durationMin, m?.nextStep.orEmpty(), m?.failStreak ?: 0)
            val card = DualModeStrategistEngine.drawSixThinkingCard(m?.title ?: "找工作", m?.nextStep.orEmpty())
            AnchorJson.encode(linkedMapOf("required" to need, "matterId" to m?.id.orEmpty(), "matterTitle" to (m?.title ?: "找工作"), "nextStep" to m?.nextStep.orEmpty(), "card" to card.toMap()))
        }.getOrDefault("{\"required\":false}")

        @JavascriptInterface fun requestBossFollowUp(initialReport: String) {
            runBg("bossFollowUp") {
                val slot = NextDb.get(applicationContext).getActiveSlot()
                val q = Agent2ApiClient.generateBossFollowUp(applicationContext, slot, initialReport, selectedShot != null)
                emitAsync("bossChallenge", mapOf("question" to q))
            }
        }

        @JavascriptInterface fun submitBossDefenseVerdict(initialReport: String, bossQuestion: String, defenseAnswer: String, endBookmark: String) {
            runBg("bossDefense") {
                val db = NextDb.get(applicationContext)
                val slot = db.getActiveSlot()
                val bm = endBookmark.trim()
                if (slot.tierKind == "FULL_10M" && bm.length < 3) {
                    emitAsync("verdictResult", mapOf("tier" to "RETRY", "tip" to "整块交割必留下一棒书签（至少 3 字）"))
                    return@runBg
                }
                if (slot.tierKind != "CONVERGE_5M" && TestClock.speedMultiplier(applicationContext) < 60) {
                    val cdCheck = HardVerificationEngine.validatePhysicalProof(PhysicalProofInput(hasScreenshot = false, lastVerifyWallMs = NextPrefs.lastVerifyWallMs(applicationContext), enforceCooldownWall = true))
                    if (!cdCheck.passed) {
                        emitAsync("verdictResult", mapOf("tier" to "RETRY", "tip" to cdCheck.reason))
                        return@runBg
                    }
                }
                val verdict = Agent2ApiClient.evaluateBossFinalVerdict(applicationContext, slot, initialReport, bossQuestion, defenseAnswer, selectedShot != null)
                val newBank = ConvergentVerdictEngine.applyToDb(applicationContext, slot, verdict, bm)
                if (selectedShot != null && verdict.tier.name != "RETRY") {
                    NextPrefs.appendScreenshotFingerprint(applicationContext, selectedShot!!.sha256, selectedShot!!.aHash64)
                    NextPrefs.appendTodayVerifySha256(applicationContext, NextDb.todayKey(), selectedShot!!.sha256)
                    selectedShot = null
                }
                if (verdict.tier.name == "PASS") {
                    ObsidianSafSyncService.syncLivingMemoryMirror(applicationContext)
                    if (RuntimePolicyStore.load(applicationContext).obsidianSync.autoWriteOnPass) {
                        ObsidianSafSyncService.writeToInbox(applicationContext, "PASS_${slot.title.take(10)}", slot.title.ifBlank { "主线推进" }, listOf("boss-pass"), "口诀：${verdict.rule}\n\n追问：$bossQuestion\n\n答辩：$defenseAnswer\n\n下一棒：$bm", slot.matterId)
                    }
                }
                val payload = verdict.toMap().toMutableMap()
                payload["breakBankMin"] = newBank
                val fullDone = NextPrefs.completedFullBlocksToday(applicationContext, NextDb.todayKey())
                val vit = VitalityAndEnergyEngine.snapshot(applicationContext)
                payload["completedFullToday"] = fullDone
                payload["mentalEnergy"] = vit.mentalEnergy
                payload["l0Eligible"] = VitalityAndEnergyEngine.shouldAutoUnlockL0(fullDone, vit.mentalEnergy)
                emitAsync("verdictResult", payload)
                emitAsync("refresh", buildFullStateMap())
            }
        }

        @JavascriptInterface fun runDailyPlanRound(userText: String) {
            runBg("dailyPlan") {
                val res = Agent2ApiClient.runDailyPlanRound(applicationContext, userText)
                NextPrefs.setDailyPlanDoneDay(applicationContext, NextDb.todayKey())
                emitAsync("planRoundResult", res)
                emitAsync("refresh", buildFullStateMap())
            }
        }

        @JavascriptInterface fun submitMicroPing(reply: String) = safe("microPing") {
            val now = System.currentTimeMillis()
            val hk = MicroPingCheckinEngine.hourBucketKey(now)
            val v = MicroPingCheckinEngine.verifyAndCredit(
                MicroPingVerifyInput(
                    rawReply = reply,
                    recentReplies = NextPrefs.recentMicroPingReplies(applicationContext),
                    hourlyEarnedCount = NextPrefs.microPingHourlyEarned(applicationContext, hk),
                    lastEarnedWallMs = NextPrefs.microPingLastEarnedMs(applicationContext),
                    nowWallMs = now,
                ),
            )
            if (v.passed) {
                NextPrefs.appendMicroPingReply(applicationContext, v.normalizedReply)
                if (v.earnedPoints > 0) {
                    NextPrefs.addBreakBankMin(applicationContext, v.earnedPoints)
                    NextPrefs.setMicroPingHourlyEarned(applicationContext, hk, v.hourlyEarnedAfter, now)
                }
                NextDb.get(applicationContext).insertFragmentIgnoreDup(
                    FragmentRow("mp_${UUID.randomUUID().toString().take(8)}", null, "micro_ping", summary = "[汇报] ${v.normalizedReply}".take(120), rawContent = v.normalizedReply, isResolved = true, createdMs = now),
                )
            }
            emitAsync("toast", mapOf("message" to v.reason, "ok" to v.passed))
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun triggerScreenShareNow() {
            runBg("screenShare") {
                val (ok, msg) = AnchorA11yService.triggerScreenShareNow(applicationContext)
                emitAsync("toast", mapOf("message" to msg, "ok" to ok))
            }
        }

        @JavascriptInterface fun runGeminiProbe() {
            GeminiLiveProbe.probeAsync(applicationContext) { rep ->
                emitAsync("geminiProbe", rep.toMap())
            }
        }

        @JavascriptInterface fun getLivingMemoryText(): String =
            runCatching { ObsidianSafSyncService.buildCurrentLivingMemory(applicationContext) }.getOrDefault("")

        @JavascriptInterface fun toggleDeviceAdmin(enable: Boolean) = safe("devAdmin") {
            runOnUiThread {
                val cn = ComponentName(this@MainActivity, YumaoDeviceAdminReceiver::class.java)
                if (enable) {
                    val i = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                        putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, cn)
                        putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "确认相机/扫码/输入法零误杀后，启用防误删保护。")
                    }
                    runCatching { startActivity(i) }
                } else {
                    val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
                    runCatching { dpm?.removeActiveAdmin(cn) }
                    NextPrefs.setAntiUninstallConfirmed(applicationContext, false)
                    emitAsync("refresh", buildFullStateMap())
                }
            }
        }

        @JavascriptInterface fun openPermissionSetting(kind: String) = safe("openPerm") {
            runOnUiThread {
                val intent = when (kind) {
                    "a11y" -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    "notif" -> Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                    "usage" -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                    "overlay" -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                    "battery" -> Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
                    "shizuku" -> { if (!EntertainmentFreezeController.openShizukuApp(this@MainActivity)) ShizukuProbeClient.requestPermission(); return@runOnUiThread }
                    "admin" -> { toggleDeviceAdmin(true); return@runOnUiThread }
                    else -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
                }
                runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
        }

        // ── v27.4: Permissions, A11y Guard, Meditation, Fuzzy Search & Journey ─
        @JavascriptInterface fun grantAllPermissionsViaShizuku() {
            A11ySelfHealer.grantAllCorePermissionsViaShizuku(applicationContext) { ok, msg ->
                emitAsync("toast", mapOf("message" to msg, "ok" to ok))
                emitAsync("refresh", buildFullStateMap())
            }
        }

        @JavascriptInterface fun softRestartA11yNow() {
            A11ySelfHealer.attemptSoftRestartA11y(applicationContext, "manual") { ok, msg ->
                emitAsync("toast", mapOf("message" to msg, "ok" to ok))
                emitAsync("refresh", buildFullStateMap())
            }
        }

        @JavascriptInterface fun setA11yGuardEnabled(on: Boolean) = safe("a11yGuard") {
            NextPrefs.setA11yGuardEnabled(applicationContext, on)
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to if (on) "已开启无障碍防掉自愈" else "已关闭无障碍防掉自愈"))
        }

        @JavascriptInterface fun setSettingsAntiTamper(on: Boolean) = safe("antiTamper") {
            NextPrefs.setSettingsAntiTamperEnabled(applicationContext, on)
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to if (on) "已开启防强停/卸载拦截" else "已关闭防篡改拦截"))
        }

        @JavascriptInterface fun openMaintenanceWindow3m() = safe("maintWin") {
            NextPrefs.setAntiTamperMaintenanceUntilMs(applicationContext, System.currentTimeMillis() + 3 * 60_000L)
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to "已开启 3 分钟维护窗，可放心调整系统设置"))
        }

        @JavascriptInterface fun playMeditationCue(kind: String, soundOn: Boolean, hapticOn: Boolean) {
            MeditationCuePlayer.playCue(applicationContext, kind, soundOn, hapticOn)
        }

        @JavascriptInterface fun setKeepScreenOn(on: Boolean) {
            runOnUiThread {
                if (on) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else {
                    window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    MeditationCuePlayer.stopAll()
                }
            }
        }

        @JavascriptInterface fun setMeditationPrefs(soundOn: Boolean, hapticOn: Boolean) = safe("medPrefs") {
            NextPrefs.setMeditationSoundEnabled(applicationContext, soundOn)
            NextPrefs.setMeditationHapticEnabled(applicationContext, hapticOn)
        }

        @JavascriptInterface fun recordMeditationDone(durationSec: Int, presetName: String) = safe("medDone") {
            val min = (durationSec / 60).coerceAtLeast(1)
            VitalityAndEnergyEngine.applyEvent(applicationContext, "MEDITATION")
            NextDb.get(applicationContext).insertFragmentIgnoreDup(
                FragmentRow("med_${UUID.randomUUID().toString().take(8)}", null, "user_note", summary = "[MEDITATION] 静心入定 ${min}m（$presetName）", rawContent = "DURATION_MIN:$min", isResolved = true, createdMs = System.currentTimeMillis()),
            )
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to "状态已就位，脑力 +12 · 静心 ${min}m 已记录"))
        }

        @JavascriptInterface fun launchNativeForcedMeditation(durationSec: Int) = safe("forcedMed") {
            val d = durationSec.coerceIn(60, 300)
            NextPrefs.setMeditationLock(applicationContext, System.currentTimeMillis() + d * 1000L, false, 0L)
            EnforcerGateActivity.launchMode(applicationContext, EnforcerGateActivity.MODE_FORCED_MEDITATION, label = "强制静心", reason = "闭眼完成这轮呼吸调整，切出自动拉回", durationSec = d)
        }

        @JavascriptInterface fun activateL0Recovery10m() = safe("l0Rec") {
            VitalityAndEnergyEngine.startL0Recovery(applicationContext)
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to "已开启 10m 无罪恢复期（免扣积分 · 静音催促）"))
        }

        @JavascriptInterface fun setVoiceSpeakerEnabled(on: Boolean) = safe("voiceSpk") {
            NextPrefs.setVoiceSpeakerEnabled(applicationContext, on)
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun applyGeminiHarvest(action: String) = safe("geminiHarvest") {
            val parsed = runCatching { AnchorJson.parse(NextPrefs.pendingGeminiHarvestJson(applicationContext)) as? Map<*, *> }.getOrNull() ?: return@safe
            val sum = parsed["summary"]?.toString().orEmpty()
            val step = parsed["suggestedStep"]?.toString().orEmpty().ifBlank { sum.take(24) }
            val fp = parsed["fingerprint"]?.toString().orEmpty()
            val db = NextDb.get(applicationContext)
            val top = db.listMatters(lane = "MAINLINE").firstOrNull()
            when (action) {
                "step" -> if (top != null && step.isNotBlank()) {
                    val steps = LegoBlockScheduler.prependMicroStep(LegoBlockScheduler.parseLadder(top.ladderJson, top.nextStep), step)
                    db.upsertMatter(top.copy(nextStep = step, ladderJson = LegoBlockScheduler.encodeLadder(steps), updatedMs = System.currentTimeMillis()))
                    emitAsync("toast", mapOf("message" to "已落为今日方块：$step"))
                }
                "memory" -> if (sum.isNotBlank()) {
                    val curMem = NextPrefs.coreMemoryBlock(applicationContext)
                    NextPrefs.setCoreMemoryBlock(applicationContext, CoreMemoryBlock.clamp(curMem.copy(patterns = (listOf(sum.take(60)) + curMem.patterns).distinct())))
                    db.insertFragmentIgnoreDup(FragmentRow("gh_${UUID.randomUUID().toString().take(8)}", top?.id, "echo_flaw", summary = sum.take(90), rawContent = parsed["fullText"]?.toString().orEmpty(), dueMs = System.currentTimeMillis() + 86_400_000L, createdMs = System.currentTimeMillis()))
                    emitAsync("toast", mapOf("message" to "已存规律进记忆与复测池"))
                }
                "fragment" -> if (sum.isNotBlank()) {
                    db.insertFragmentIgnoreDup(FragmentRow("gh_${UUID.randomUUID().toString().take(8)}", top?.id, "user_note", summary = sum, rawContent = parsed["fullText"]?.toString().orEmpty(), createdMs = System.currentTimeMillis()))
                    emitAsync("toast", mapOf("message" to "已收入主线碎片"))
                }
            }
            if (fp.isNotBlank()) NextPrefs.setLastDismissedGeminiHash(applicationContext, fp)
            NextPrefs.setPendingGeminiHarvestJson(applicationContext, "")
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun setDailySlotTarget(slots: Int) = safe("slotTarget") {
            val tier = JourneySlotTier.fromSlots(slots)
            val cur = RuntimePolicyStore.load(applicationContext)
            NextPrefs.setManualSlotTierDay(applicationContext, NextDb.todayKey())
            RuntimePolicyStore.save(applicationContext, cur.copy(dailyTargetSlots = tier.slots), "user", "调整弹性槽位为 ${tier.label}")
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to "今日目标：${tier.label} · ${tier.slots} 槽"))
        }

        @JavascriptInterface fun saveMatterDossierAndLadder(matterId: String, dossierJson: String, ladderJson: String) = safe("dossierLadder") {
            val db = NextDb.get(applicationContext)
            val m = db.getMatter(matterId) ?: return@safe
            val steps = LegoBlockScheduler.parseLadder(ladderJson, m.nextStep)
            val ready = LegoBlockScheduler.currentReadyStep(steps)?.title ?: m.nextStep
            db.upsertMatter(m.copy(dossierJson = dossierJson.ifBlank { "{}" }, ladderJson = LegoBlockScheduler.encodeLadder(steps), nextStep = ready, updatedMs = System.currentTimeMillis()))
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to "简报与步骤链已保存"))
        }

        @JavascriptInterface fun advanceMatterReadyStep(matterId: String) = safe("advStep") {
            val db = NextDb.get(applicationContext)
            val m = db.getMatter(matterId) ?: return@safe
            val nextSteps = LegoBlockScheduler.advanceCurrentStep(LegoBlockScheduler.parseLadder(m.ladderJson, m.nextStep))
            val ready = LegoBlockScheduler.currentReadyStep(nextSteps)?.title.orEmpty()
            val updatedRow = m.copy(ladderJson = LegoBlockScheduler.encodeLadder(nextSteps), nextStep = ready.ifBlank { m.nextStep }, lastTouchedMs = System.currentTimeMillis(), updatedMs = System.currentTimeMillis())
            db.upsertMatter(updatedRow)
            runCatching { BioCognitiveCoordinator.syncMatterToProcessBoard(applicationContext, updatedRow) }
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to if (ready.isNotBlank()) "已推进至：$ready" else "全部步骤已完成"))
        }

        @JavascriptInterface fun morphStuckAction(matterId: String, mode: String) = safe("morphStuck") {
            val db = NextDb.get(applicationContext)
            val mainlines = db.listMatters(lane = "MAINLINE")
            val cur = matterId.takeIf { it.isNotBlank() }?.let { db.getMatter(it) } ?: mainlines.firstOrNull()
            when (mode) {
                "micro3m" -> {
                    val m = cur ?: return@safe
                    val microTitle = "挑错：${m.nextStep.ifBlank { m.title }.take(14)}"
                    val steps = LegoBlockScheduler.prependMicroStep(LegoBlockScheduler.parseLadder(m.ladderJson, m.nextStep), microTitle)
                    db.upsertMatter(m.copy(ladderJson = LegoBlockScheduler.encodeLadder(steps), nextStep = microTitle, updatedMs = System.currentTimeMillis()))
                    startSliceWithPosture(m.id, microTitle, 3, "SILENT_SINGLE_APP", "MICRO_3M", m.boundPkg)
                }
                "voice2m" -> {
                    runBg("morphVoice") {
                        val (_, msg) = Agent2ApiClient.launchLiveWithModality(applicationContext, "OUTDOOR")
                        emitAsync("toast", mapOf("message" to msg))
                    }
                }
                "switchNext" -> {
                    val alt = mainlines.firstOrNull { it.id != cur?.id } ?: cur
                    if (alt != null) {
                        db.touchMatterProgress(alt.id, nextStepOverride = null, addSlot = 0)
                        emitAsync("toast", mapOf("message" to "已切至次线：${alt.title}"))
                        emitAsync("refresh", buildFullStateMap())
                    }
                }
            }
        }

        @JavascriptInterface fun saveCoreMemoryBlock(humanText: String, goalText: String, patternsText: String) = safe("coreMem") {
            fun split(s: String) = s.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
            val next = CoreMemoryBlock.clamp(CoreMemoryBlock(split(humanText), split(goalText), split(patternsText)))
            NextPrefs.setCoreMemoryBlock(applicationContext, next)
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to "核心记忆已保存（${next.totalLines}/30 行）"))
        }

        @JavascriptInterface fun toggleQuickKeycap(key: String, on: Boolean) = safe("keycap") {
            val cur = RuntimePolicyStore.load(applicationContext)
            when (key) {
                "freeze" -> toggleFreeze(on)
                "breath8s" -> {
                    RuntimePolicyStore.save(applicationContext, cur.copy(breathingGateEnabled = on), "user", "切换 8 秒呼吸门")
                    emitAsync("refresh", buildFullStateMap())
                }
                "antitamper" -> setSettingsAntiTamper(on)
                "brick" -> {
                    RuntimePolicyStore.save(applicationContext, cur.copy(offscreenBrickEnabled = on), "user", "切换离屏变砖")
                    emitAsync("refresh", buildFullStateMap())
                }
            }
        }

        @JavascriptInterface fun applyPlanBlocksToMainline(blocksJson: String, replaceAll: Boolean) = safe("applyBlocks") {
            val trimmed = blocksJson.trim()
            val blocks = MasterSchedulerEngine.parseBlocks(runCatching { AnchorJson.parse(trimmed) }.getOrNull()).ifEmpty {
                if (trimmed.isNotEmpty() && !trimmed.startsWith("[") && !trimmed.startsWith("{")) listOf(ScheduleBlock(trimmed.take(24), trimmed.take(60), 15)) else emptyList()
            }
            if (blocks.isEmpty()) { emitAsync("toast", mapOf("message" to "暂无可落盘方块", "ok" to false)); return@safe }
            val db = NextDb.get(applicationContext)
            val top = db.listMatters(lane = "MAINLINE").firstOrNull() ?: return@safe
            val nextLadder = MasterSchedulerEngine.applyBlocksToLadder(top.ladderJson, top.nextStep, blocks, replaceAll)
            val ready = LegoBlockScheduler.currentReadyStep(LegoBlockScheduler.parseLadder(nextLadder, top.nextStep))?.title ?: blocks.first().nextStep
            db.upsertMatter(top.copy(ladderJson = nextLadder, nextStep = ready, updatedMs = System.currentTimeMillis()))
            db.insertFragmentIgnoreDup(FragmentRow("sl_${UUID.randomUUID().toString().take(8)}", top.id, "schedule_log", summary = "落盘 ${blocks.size} 块弹性方块", rawContent = blocksJson.take(1000), isResolved = true, createdMs = System.currentTimeMillis()))
            emitAsync("toast", mapOf("message" to "已落入今日步骤链（${blocks.size} 块）"))
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun launchBlockIntoGemini(title: String, nextStep: String) {
            runBg("blkGemini") {
                val extra = "当前方块：$title\n第一步：$nextStep\n请直接用 2-3 句短乒乓帮我推进并挑漏洞。"
                val (_, msg) = Agent2ApiClient.launchLiveWithModality(applicationContext, "DESK_PEN", extra, armHandoff = true)
                emitAsync("toast", mapOf("message" to msg))
            }
        }

        @JavascriptInterface fun resolveParkingLotItem(id: String, action: String) = safe("resolvePark") {
            val db = NextDb.get(applicationContext)
            if (action == "discard") db.deleteFragment(id)
            else {
                val row = db.listPendingParkingLot(50).firstOrNull { it.id == id }
                db.markFragmentResolved(id, true)
                if (row != null) {
                    val cur = NextPrefs.coreMemoryBlock(applicationContext)
                    NextPrefs.setCoreMemoryBlock(applicationContext, CoreMemoryBlock.clamp(cur.copy(patterns = (cur.patterns + "演进想法：${row.summary.take(36)}").distinct())))
                    runBg("pkObs") { ObsidianSafSyncService.writeToInbox(applicationContext, "暂存箱_${NextDb.todayKey()}", row.summary.take(24), listOf("parking-lot"), row.rawContent.ifBlank { row.summary }, row.matterId) }
                }
            }
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to if (action == "discard") "已作废暂存项" else "已转入记忆与笔记库"))
        }

        @JavascriptInterface fun executeChatActionCard(type: String, value: String, matterId: String) = safe("chatCard") {
            val db = NextDb.get(applicationContext)
            val m = matterId.takeIf { it.isNotBlank() }?.let { db.getMatter(it) } ?: db.listMatters(lane = "MAINLINE").firstOrNull()
            when (type.uppercase()) {
                "ADD_STEP" -> if (m != null && value.isNotBlank()) {
                    val steps = LegoBlockScheduler.prependMicroStep(LegoBlockScheduler.parseLadder(m.ladderJson, m.nextStep), value)
                    db.upsertMatter(m.copy(ladderJson = LegoBlockScheduler.encodeLadder(steps), nextStep = value.take(36), updatedMs = System.currentTimeMillis()))
                    emitAsync("toast", mapOf("message" to "已写入步骤链：$value"))
                    emitAsync("refresh", buildFullStateMap())
                }
                "REPLACE_PLAN_BLOCKS" -> applyPlanBlocksToMainline(value, replaceAll = false)
                "ENTER_OUTDOOR_PAUSE" -> {
                    val mins = value.filter { it.isDigit() }.toIntOrNull()?.coerceIn(10, 120) ?: 40
                    NextPrefs.setOutdoorPauseUntilMs(applicationContext, TestClock.nowMs(applicationContext) + mins * 60_000L)
                    NextPrefs.setTimeModality(applicationContext, TimeModality.FRAGMENT)
                    emitAsync("toast", mapOf("message" to "已切入户外免看屏窗 ${mins}m，到点自动恢复"))
                    emitAsync("refresh", buildFullStateMap())
                }
                "PARK_IDEA_2130" -> if (value.isNotBlank()) {
                    val now = System.currentTimeMillis()
                    db.insertFragmentIgnoreDup(FragmentRow("pk_${UUID.randomUUID().toString().take(8)}", m?.id, "parking_lot", summary = value.take(90), rawContent = value, dueMs = MasterSchedulerEngine.computeEvening2130DueMs(now), createdMs = now))
                    emitAsync("toast", mapOf("message" to "已收进今晚 21:30 暂存箱"))
                    emitAsync("refresh", buildFullStateMap())
                }
                "RETURN_MAINLINE" -> { emitAsync("navigate", mapOf("tab" to "p01")) }
                "SET_SLOTS" -> setDailySlotTarget(value.filter { it.isDigit() }.toIntOrNull() ?: 3)
                "OPEN_LIVE" -> launchLiveWithModality("DESK_PEN")
                else -> startSliceWithPosture(m?.id.orEmpty(), m?.title ?: "找工作", value.filter { it.isDigit() }.toIntOrNull()?.coerceIn(3, 45) ?: 10, "LIVE_DESK", if ((value.filter { it.isDigit() }.toIntOrNull() ?: 10) >= 10) "FULL_10M" else "MICRO_3M", m?.boundPkg.orEmpty())
            }
        }

        @JavascriptInterface fun globalFuzzySearchJson(query: String, category: String): String = runCatching {
            val db = NextDb.get(applicationContext)
            val docs = ArrayList<SearchDoc>()
            docs.addAll(GlobalFuzzySearchEngine.STATIC_SETTINGS_DOCS)
            val mem = NextPrefs.coreMemoryBlock(applicationContext)
            docs.add(SearchDoc("mem_core", "SETTING", "核心记忆内容", mem.toPromptText(), "sheet", "sheetCoreMemory"))
            db.listMatters(includeDone = true).forEach { m ->
                docs.add(SearchDoc("mat_${m.id}", "MATTER", m.title, "${m.stage} ${m.nextStep} ${m.dossierJson}", "matter", m.id))
            }
            db.listFragments(limit = 120).forEach { f ->
                docs.add(SearchDoc("frg_${f.id}", "FRAGMENT", f.summary.take(40), f.rawContent.take(120), if (!f.matterId.isNullOrBlank()) "matter" else "tab", f.matterId ?: "p02"))
            }
            db.listChatSessions(limit = 20).forEach { s ->
                val msgs = db.listSessionMessages(s.sessionId, 6).joinToString(" ") { it.content.take(60) }
                docs.add(SearchDoc("cht_${s.sessionId}", "CHAT", s.sessionTitle, msgs, "chat", s.sessionId))
            }
            ObsidianSafSyncService.findRelatedNotes(applicationContext, query.ifBlank { "求职" }, 10).forEach { n ->
                docs.add(SearchDoc("obs_${n.title.hashCode()}", "NOTE", n.title, n.summarySnippet.take(120), "sheet", "sheetEngine"))
            }
            val hits = GlobalFuzzySearchEngine.search(query, docs, category, limit = 30)
            AnchorJson.encode(hits.map { it.toMap() })
        }.getOrDefault("[]")

        // === v28.2 Bio-Mimetic Neural Bridge ===
        @JavascriptInterface fun getBioSnapshotJson(): String = runCatching {
            AnchorJson.encode(BioCognitiveCoordinator.buildBioSnapshot(applicationContext))
        }.getOrDefault("{}")

        @JavascriptInterface fun bioSendTurn(text: String, receiptPtr: String, attachedImageDesc: String) = runBg("bio_turn") {
            val res = BioCognitiveCoordinator.handleUserTurn(applicationContext, text, receiptPtr, attachedImageDesc)
            emitAsync("bioReply", res)
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun bioSendTurnV2(
            text: String,
            receiptPtr: String,
            modalityCode: String,
            forceSystem2: Boolean,
            attachedImageDesc: String,
        ) = runBg("bio_turn_v2") {
            val res = BioCognitiveCoordinator.handleUserTurn(applicationContext, text, receiptPtr, attachedImageDesc, modalityCode, forceSystem2)
            emitAsync("bioReply", res)
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun bioApplyDispatchAction(actionJson: String, approved: Boolean) = runBg("bio_act") {
            val res = BioCognitiveCoordinator.applyPendingDispatchAction(applicationContext, actionJson, approved)
            emitAsync("toast", mapOf("message" to (res["message"]?.toString() ?: "已处理")))
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun bioUpsertProcess(json: String) = runBg("bio_proc") {
            val m = runCatching { AnchorJson.parse(json) as? Map<*, *> }.getOrNull() ?: return@runBg
            val res = BioCognitiveCoordinator.upsertProcess(
                context = applicationContext,
                id = m["id"]?.toString().orEmpty(),
                title = m["title"]?.toString().orEmpty(),
                stateCode = m["state"]?.toString().orEmpty().ifBlank { "READY" },
                dependsOnId = m["dependsOnId"]?.toString().orEmpty(),
                deadlineMs = (m["deadlineMs"] as? Number)?.toLong() ?: 0L,
                energyCost = (m["energyCost"] as? Number)?.toInt() ?: 2,
                exitProofSpec = m["exitProofSpec"]?.toString().orEmpty(),
                windowRuleCode = m["windowRule"]?.toString().orEmpty(),
                contextTagCode = m["contextTag"]?.toString().orEmpty(),
                waitingFor = m["waitingFor"]?.toString().orEmpty(),
                followUpHours = (m["followUpHours"] as? Number)?.toInt() ?: 0,
            )
            emitAsync("toast", mapOf("message" to (res["message"]?.toString() ?: "已更新进程")))
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun bioIngestClue(rawClue: String, targetProcessId: String) = runBg("bio_clue") {
            val res = BioCognitiveCoordinator.ingestInboxClue(applicationContext, rawClue, targetProcessId)
            emitAsync("toast", mapOf("message" to (res["message"]?.toString() ?: "线索已归档")))
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun bioDistillDossier(processId: String) = runBg("bio_distill") {
            val res = BioCognitiveCoordinator.distillProcessDossier(applicationContext, processId)
            emitAsync("toast", mapOf("message" to (res["message"]?.toString() ?: "卷宗整理完成")))
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun bioHandoffGeminiWithMode(focusedQuestion: String, processId: String, modeCode: String) = safe("bio_gemini_mode") {
            val res = BioCognitiveCoordinator.handoffToGemini(applicationContext, focusedQuestion, processId, modeCode)
            emitAsync("toast", mapOf("message" to (res["message"]?.toString() ?: "已发起工单交接")))
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun bioUpdateProcessConstraints(processId: String, windowRule: String, contextTag: String, waitingFor: String, followUpHours: Int) = runBg("bio_constraints") {
            val res = BioCognitiveCoordinator.updateProcessConstraints(applicationContext, processId, windowRule, contextTag, waitingFor, followUpHours)
            emitAsync("toast", mapOf("message" to (res["message"]?.toString() ?: "已更新约束")))
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun bioUpdateProcessState(id: String, state: String, receiptPtr: String) = runBg("bio_proc_st") {
            val res = BioCognitiveCoordinator.updateProcessState(applicationContext, id, state, receiptPtr)
            emitAsync("toast", mapOf("message" to (res["message"]?.toString() ?: "已更新状态")))
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun bioRejectTraitDimension(dimension: String) = runBg("bio_rej_trait") {
            val res = BioCognitiveCoordinator.rejectTraitDimension(applicationContext, dimension)
            emitAsync("toast", mapOf("message" to (res["message"]?.toString() ?: "已加入墓碑")))
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun bioHandoffGeminiTicket(focusedQuestion: String, processId: String) = safe("bio_gemini_tk") {
            val res = BioCognitiveCoordinator.handoffToGemini(applicationContext, focusedQuestion, processId)
            emitAsync("toast", mapOf("message" to (res["message"]?.toString() ?: "已发起工单交接")))
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun bioSetPluginToggle(pluginId: String, enabled: Boolean) = safe("bio_plugin") {
            BioCognitiveCoordinator.setPluginEnabled(applicationContext, pluginId, enabled)
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun bioTriggerReconcile() = runBg("bio_reconcile") {
            val res = BioCognitiveCoordinator.triggerReconcileNow(applicationContext, driftLevel = 1)
            emitAsync("toast", mapOf("message" to (res["message"]?.toString() ?: "排程已校准")))
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun bioConfirmGeminiReturn(action: String) = runBg("bio_gm_confirm") {
            val res = BioCognitiveCoordinator.confirmPendingGeminiReturn(applicationContext, action)
            emitAsync("toast", mapOf("message" to (res["message"]?.toString() ?: "已处理")))
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun bioUndoLastReconcile() = runBg("bio_undo_rec") {
            val res = BioCognitiveCoordinator.undoLastAutoReconcile(applicationContext)
            emitAsync("toast", mapOf("message" to (res["message"]?.toString() ?: "已处理")))
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun bioRestoreColorNow() = safe("bio_color") {
            GrayscaleDetoxController.setGrayscale(applicationContext, false, "手动恢复彩色")
            emitAsync("toast", mapOf("message" to "已恢复系统彩色显示"))
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun bioGrantCurfewBypass30m() = safe("bio_bypass") {
            NextPrefs.setCurfewBypassUntilMs(applicationContext, System.currentTimeMillis() + 30 * 60_000L)
            NextPrefs.clearBrick(applicationContext)
            GrayscaleDetoxController.setGrayscale(applicationContext, false, "临时豁免30m")
            emitAsync("toast", mapOf("message" to "已开启 30 分钟豁免并恢复彩色"))
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun readClipboardText(): String = runCatching {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return ""
            val txt = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(applicationContext)?.toString()?.trim().orEmpty()
            if (txt.isNotEmpty() && txt != lastKnownClipText) lastKnownClipText = txt.take(600)
            txt.take(600)
        }.getOrDefault("")

        @JavascriptInterface fun bioSnoozeDmn(topic: String) = runBg("bio_snooze") {
            val res = BioCognitiveCoordinator.snoozeDmnTopic(applicationContext, topic)
            emitAsync("toast", mapOf("message" to (res["message"]?.toString() ?: "已降温")))
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun bioRunSleepConsolidation() = runBg("bio_sleep") {
            val res = BioCognitiveCoordinator.runSleepConsolidationNow(applicationContext)
            emitAsync("toast", mapOf("message" to (res["boardMsg"]?.toString() ?: "睡眠期巩固完成")))
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun bioSubmitReceipt(matterTitle: String, receiptSummary: String) = runBg("bio_receipt") {
            val res = BioCognitiveCoordinator.submitExternalReceipt(applicationContext, matterTitle, receiptSummary)
            val msg = res["message"]?.toString() ?: res["reason"]?.toString() ?: "已处理"
            emitAsync("toast", mapOf("message" to msg))
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun bioHandoffGemini(focusedQuestion: String) = safe("bio_gemini") {
            val res = BioCognitiveCoordinator.handoffToGemini(applicationContext, focusedQuestion)
            emitAsync("toast", mapOf("message" to (res["message"]?.toString() ?: "已发起交接")))
        }

        @JavascriptInterface fun bioAddTombstone(pattern: String, reason: String) = runBg("bio_tombstone") {
            val p = pattern.trim()
            if (p.isNotEmpty()) {
                CognitiveCoreDb.get(applicationContext).addTombstone("tb_${UUID.randomUUID().toString().take(8)}", p, reason.trim())
                emitAsync("toast", mapOf("message" to "已写入墓碑，永不复学：$p"))
                emitAsync("refresh", buildFullStateMap())
            }
        }

        @JavascriptInterface fun bioPinScene(sceneId: String, pinned: Boolean) = runBg("bio_pin") {
            CognitiveCoreDb.get(applicationContext).setScenePinned(sceneId, pinned)
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun bioClearParkingLot() = runBg("bio_clear_pk") {
            BioContractStore.clearParkingLot(applicationContext)
            emitAsync("toast", mapOf("message" to "已清空停车场"))
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface fun bioGetRecentDialogueStackJson(): String = runCatching {
            AnchorJson.encode(BioContractStore.readRecentDialogueStackRaw(applicationContext, 20))
        }.getOrDefault("[]")
    }

    companion object {
        private const val REQ_PICK_IMAGE = 9201
        private const val REQ_NOTIF_PERM = 9202
        private const val REQ_PICK_OBSIDIAN_TREE = 9203
        private const val REQ_DIARY_PICK = 9204
        private const val REQ_DIARY_CAMERA = 9205
    }
}
