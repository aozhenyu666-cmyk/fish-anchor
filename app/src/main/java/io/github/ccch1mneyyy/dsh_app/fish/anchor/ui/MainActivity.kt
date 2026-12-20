package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import android.view.View
import android.view.WindowInsetsController
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import io.github.ccch1mneyyy.dsh_app.fish.anchor.YumaoApplication
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorJson
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ConvergentVerdictEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchGovernor
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HardVerificationEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MatterSchedulerEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PhysicalProofInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.QuizSprintEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RewardRedemptionEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RuntimePolicyConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.FragmentRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.MatterRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.TimeModality
import io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.LiveSoftKeepaliveBanner
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.Agent2ApiClient
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorGuardianService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorLiveNotifListener
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.EntertainmentFreezeController
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.HomeWifiHookMonitor
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.LiveHardwareSensor
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.MicroBlockService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ObsidianSafSyncService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.RefreezeAlarmReceiver
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ScreenshotFingerprint
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ScreenshotHandoffHelper
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ServiceRevivalCoordinator
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ShizukuProbeClient
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.UsageStatsCollector
import java.util.UUID
import java.util.concurrent.Executors

/**
 * Companion Next v27.1 single-activity WebView host (`assets/next/index.html`).
 * Strictly 2 Activities total (`MainActivity` + `EnforcerGateActivity`), 1 WebView, 3 Tabs, 4 SQLite tables.
 */
class MainActivity : Activity() {
    private lateinit var webView: WebView
    private val bgExec = Executors.newFixedThreadPool(3)
    @Volatile private var selectedShot: ScreenshotFingerprint? = null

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

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestNotificationPermissionIfNeeded()
        webView = WebView(this).apply {
            setBackgroundColor(Color.parseColor("#F5F6F8"))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.cacheMode = WebSettings.LOAD_NO_CACHE
            settings.textZoom = 100
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(cm: ConsoleMessage?): Boolean {
                    if (cm?.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                        Log.e("CompanionNextWeb", "${cm.message()} @${cm.lineNumber()}")
                    }
                    return super.onConsoleMessage(cm)
                }
            }
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    handleIncomingIntent(intent)
                }

                override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                    if (!isFinishing && !isDestroyed) runCatching { view?.loadUrl("file:///android_asset/next/index.html") }
                    return true
                }
            }
            addJavascriptInterface(NextJsBridge(), "NextBridge")
        }
        setContentView(webView)
        setupLightSystemBars()
        runCatching { webView.loadUrl("file:///android_asset/next/index.html") }
            .onFailure { YumaoApplication.recordThrowable(applicationContext, "webview_load", it) }
        runCatching { AnchorGuardianService.startIfEnabled(this) }
        runCatching { ServiceRevivalCoordinator.reviveAllBackgroundMonitors(this, "launch") }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33) {
            runCatching {
                if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIF_PERM)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        NextPrefs.setLastUserActivityMs(applicationContext, System.currentTimeMillis())
        runCatching { ServiceRevivalCoordinator.reviveAllBackgroundMonitors(this, "resume") }
        runBg("resume_refresh") {
            runCatching { MatterSchedulerEngine.recomputeAllDecay(applicationContext) }
            emitAsync("refresh", buildFullStateMap())
        }
    }

    override fun onDestroy() {
        runCatching { bgExec.shutdownNow() }
        if (::webView.isInitialized) runCatching { webView.destroy() }
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri: Uri = data?.data ?: return
        when (requestCode) {
            REQ_PICK_IMAGE -> runBg("pick_image") {
                val fp = ScreenshotHandoffHelper.inspectUri(applicationContext, uri)
                if (fp == null) {
                    emitAsync("screenshot", mapOf("ok" to false, "reason" to "无法读取所选图片"))
                    return@runBg
                }
                val isConverge5m = NextDb.get(applicationContext).getActiveSlot().tierKind == "CONVERGE_5M"
                val proof = HardVerificationEngine.validatePhysicalProof(
                    PhysicalProofInput(
                        hasScreenshot = true,
                        screenshotSha256 = fp.sha256,
                        screenshotAHash = fp.aHash64,
                        screenshotModifiedWallMs = fp.modifiedWallMs,
                        recentSha256s = NextPrefs.recentSha256s(applicationContext),
                        recentAHashes = NextPrefs.recentAHashes(applicationContext),
                        lastVerifyWallMs = NextPrefs.lastVerifyWallMs(applicationContext),
                        enforceCooldownWall = !isConverge5m,
                    ),
                )
                if (proof.passed) {
                    selectedShot = fp
                    emitAsync("screenshot", mapOf("ok" to true, "name" to fp.displayName, "reason" to proof.reason))
                } else {
                    selectedShot = null
                    emitAsync("screenshot", mapOf("ok" to false, "reason" to proof.reason))
                }
            }
            REQ_PICK_OBSIDIAN_TREE -> runBg("bind_obsidian") {
                val (ok, msg) = ObsidianSafSyncService.bindTreeUri(applicationContext, uri, data.flags)
                emitAsync("toast", mapOf("message" to msg, "ok" to ok))
                emitAsync("refresh", buildFullStateMap())
            }
        }
    }

    private fun setupLightSystemBars() {
        if (isFinishing || isDestroyed) return
        runCatching {
            val w = window ?: return
            @Suppress("DEPRECATION") w.statusBarColor = Color.parseColor("#C7DDF2")
            @Suppress("DEPRECATION") w.navigationBarColor = Color.parseColor("#F5F6F8")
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
        if (intent.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val shared = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
            if (shared.isNotEmpty()) {
                runBg("share_ingest") {
                    NextDb.get(applicationContext).insertFragmentIgnoreDup(
                        FragmentRow(
                            id = "sh_${UUID.randomUUID().toString().take(8)}",
                            matterId = null,
                            source = "user_note",
                            externalUid = "share_${shared.hashCode()}",
                            summary = shared.take(90),
                            rawContent = shared,
                            syncState = "PENDING_AI",
                            createdMs = System.currentTimeMillis(),
                        ),
                    )
                    emitAsync("toast", mapOf("message" to "已收编进待归类队列（Wi-Fi 低频自动挂载）"))
                    emitAsync("refresh", buildFullStateMap())
                }
            }
            return
        }
        val tab = intent.getStringExtra("open_tab").orEmpty()
        if (tab.isNotBlank()) {
            emitAsync("navigate", mapOf("tab" to tab))
        }
    }

    private fun emitAsync(event: String, payload: Any?) {
        val safeEv = AnchorJson.encode(event)
        val json = runCatching { AnchorJson.encode(payload) }.getOrDefault("null")
        runOnUiThread {
            if (!isFinishing && !isDestroyed && ::webView.isInitialized) {
                runCatching { webView.evaluateJavascript("window.__onNextAsync && window.__onNextAsync($safeEv, $json);", null) }
            }
        }
    }

    private fun buildFullStateMap(): Map<String, Any?> {
        val ctx = applicationContext
        val now = System.currentTimeMillis()
        val policy = runCatching { RuntimePolicyStore.load(ctx) }.getOrDefault(RuntimePolicyConfig())
        val modality = runCatching { NextPrefs.timeModality(ctx) }.getOrDefault(TimeModality.WORK)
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

        return linkedMapOf(
            "nowMs" to now,
            "timeModality" to modality.code,
            "timeModalityLabel" to modality.label,
            "dayModeLabel" to if (dayMode != null) "${dayMode.modeLabel} · ${dayMode.windowLabel}" else "工作日模式",
            "breakBankMin" to runCatching { NextPrefs.breakBankMin(ctx) }.getOrDefault(NextPrefs.BANK_DEFAULT_MIN),
            "breakBankMaxMin" to NextPrefs.BANK_MAX_MIN,
            "liveOnline" to liveSnap.liveOnline,
            "liveGhostSuspected" to liveSnap.ghostNotifSuspected,
            "liveReason" to liveSnap.reason,
            "ultraCleanHints" to NextPrefs.ultraCleanHintsEnabled(ctx),
            "homeHookActive" to (now < NextPrefs.homeHookUntilMs(ctx)),
            "outdoorBookmark" to NextPrefs.outdoorBookmark(ctx),
            "todayDoneCount" to achievements.size,
            "achievements" to achievements.map { it.toMap() },
            "dueFsrsCount" to dueFsrs.size,
            "topNoteTitle" to topNote?.title.orEmpty(),
            "topFsrsHint" to dueFsrs.firstOrNull()?.summary.orEmpty(),
            "recommendation" to (rec?.toMap() ?: emptyMap<String, Any?>()),
            "activeSlot" to (slot?.toMap() ?: emptyMap<String, Any?>()),
            "mainlines" to mainlines.map { m ->
                val map = m.toMap().toMutableMap()
                map["decayTone"] = MatterSchedulerEngine.decayTone(m.decayScore)
                map["latestFragment"] = db?.listFragments(matterId = m.id, limit = 1)?.firstOrNull()?.toMap()
                map["idleDays"] = (((now - m.lastTouchedMs).coerceAtLeast(0L) / MatterSchedulerEngine.DAY_MS) * 10).toInt() / 10.0
                map
            },
            "toolModSharePct" to runCatching { db?.countWeeklyToolModSharePct() ?: 0 }.getOrDefault(0),
            "chores" to chores.map { it.toMap() },
            "inboxCount" to inbox.size,
            "activeSessionId" to activeSid,
            "chatSessions" to sessions.map { it.toMap() },
            "sessionMessages" to activeMsgs.map { it.toMap() },
            "usage" to runCatching { UsageStatsCollector.resolveSplitUsageMap(ctx, now) }.getOrDefault(emptyMap<String, Any?>()),
            "guard" to linkedMapOf(
                "shizukuFreezeEnabled" to NextPrefs.shizukuFreezeEnabled(ctx),
                "freezeTargetCount" to runCatching { EntertainmentFreezeController.getFreezeTargets(ctx).size }.getOrDefault(0),
                "freezeStatus" to EntertainmentFreezeController.lastStatus,
                "bufferUsed" to NextPrefs.bufferPassesUsedToday(ctx, NextDb.todayKey(now)),
                "bufferCap" to policy.threeTier.bufferDailyMaxPasses,
                "choreSlotTime" to "%02d:%02d".format(policy.choreSlotMinute / 60, policy.choreSlotMinute % 60),
                "liveDropThresholdSec" to policy.liveDropThresholdSec,
                "homeWifiSsid" to policy.homeWifiSsid,
                "nightCurfewEnabled" to policy.nightCurfewEnabled,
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
            ),
            "health" to linkedMapOf(
                "a11y" to runCatching { AnchorA11yService.isEnabledInSettings(ctx) }.getOrDefault(false),
                "notif" to runCatching { AnchorLiveNotifListener.isPermissionGranted(ctx) }.getOrDefault(false),
                "usage" to runCatching { UsageStatsCollector.hasPermission(ctx) }.getOrDefault(false),
                "overlay" to runCatching { LiveSoftKeepaliveBanner.canRender(ctx) }.getOrDefault(false),
                "shizuku" to shizukuOk,
                "shizukuCode" to shizukuCode,
                "battery" to batteryOk,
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

        @JavascriptInterface fun setTimeModality(code: String) = safe("setModality") {
            val mode = TimeModality.fromCode(code)
            NextPrefs.setTimeModality(applicationContext, mode)
            if (mode == TimeModality.LEISURE) EntertainmentFreezeController.unfreezeAll(applicationContext, "switch_leisure")
            else EntertainmentFreezeController.freezeBlacklist(applicationContext, "switch_${mode.code.lowercase()}")
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to "已切为${mode.label}"))
        }

        @JavascriptInterface
        fun startSliceWithPosture(matterId: String, title: String, durationMin: Int, postureMode: String, tierKind: String, boundPkg: String) = safe("startSlice") {
            val safeDur = durationMin.coerceIn(2, 30)
            val safeTier = if (safeDur < 5 && tierKind == "FULL_10M") "MICRO_3M" else tierKind.ifBlank { if (safeDur >= 10) "FULL_10M" else "MICRO_3M" }
            val safePosture = postureMode.takeIf { it in setOf("LIVE_DESK", "OUTDOOR_VOICE", "SILENT_SINGLE_APP", "CHORE_BATCH") } ?: "LIVE_DESK"
            val db = NextDb.get(applicationContext)
            val now = System.currentTimeMillis()
            val end = now + safeDur * 60_000L
            db.upsertActiveSlot(
                db.getActiveSlot().copy(
                    matterId = matterId.takeIf { it.isNotBlank() },
                    slotMode = if (safePosture == "CHORE_BATCH") "CHORE_BATCH" else "MAINLINE_SLICE",
                    postureMode = safePosture,
                    tierKind = safeTier,
                    title = title.ifBlank { "专注切片" },
                    boundPkg = boundPkg,
                    durationMin = safeDur,
                    status = "RUNNING",
                    retryCount = 0,
                    verdictTier = "",
                    startedMs = now,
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
            runOnUiThread { runCatching { startActivityForResult(Intent(Intent.ACTION_PICK).apply { type = "image/*" }, REQ_PICK_IMAGE) } }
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
                if (slot.tierKind != "CONVERGE_5M") {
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
                    selectedShot = null
                }
                if (verdict.tier.name == "PASS" && RuntimePolicyStore.load(applicationContext).obsidianSync.autoWriteOnPass) {
                    ObsidianSafSyncService.writeToInbox(
                        applicationContext,
                        "PASS_${slot.title.take(10)}",
                        slot.title.ifBlank { "主线推进" },
                        listOf("pass-receipt"),
                        "口诀：${verdict.rule}\n\n下一棒书签：$bm\n\n汇报：$userText",
                        slot.matterId,
                    )
                }
                val payload = verdict.toMap().toMutableMap()
                payload["breakBankMin"] = newBank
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
                qs.forEach { q ->
                    db.insertFragmentIgnoreDup(FragmentRow(id = "sc_${UUID.randomUUID().toString().take(8)}", matterId = matterId, source = "user_note", summary = "待查：$q", rawContent = q, createdMs = System.currentTimeMillis()))
                }
                emitAsync("scoutResult", mapOf("matterId" to matterId, "questions" to qs))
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
                NextDb.get(applicationContext).upsertMatter(
                    MatterRow(id, lane, cat, title, m["stage"]?.toString() ?: ex?.stage.orEmpty(), m["nextStep"]?.toString() ?: ex?.nextStep.orEmpty(), m["boundPkg"]?.toString() ?: ex?.boundPkg.orEmpty(), dueMs, ex?.lastTouchedMs ?: now, ex?.decayScore ?: 0.0, ex?.progressSlots ?: 0, if (cat == "TOOL_MOD") quota.coerceIn(0, 15) else quota.coerceIn(0, 100), ex?.failStreak ?: 0, ex?.dossierJson ?: "{}", ex?.ladderJson ?: "{}", ex?.status ?: "ACTIVE", ex?.createdMs ?: now, now),
                )
                MatterSchedulerEngine.recomputeAllDecay(applicationContext, now)
                emitAsync("refresh", buildFullStateMap())
                AnchorJson.encode(mapOf("ok" to true, "id" to id))
            } catch (e: Throwable) {
                AnchorJson.encode(mapOf("ok" to false, "message" to (e.message ?: "已达主线 3 条上限")))
            }
        }

        @JavascriptInterface fun completeMatter(id: String) = safe("completeMatter") {
            NextDb.get(applicationContext).setMatterStatus(id, "DONE")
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
                activeModel = m["activeModel"]?.toString() ?: cur.agent2Api.activeModel,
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
            RuntimePolicyStore.save(applicationContext, cur.copy(agent2Api = nextA2, backupApi = nextBk), "user", "更新 Agent2API 与备用网关配置")
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to "网关配置已保存"))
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
                runCatching { startActivityForResult(i, REQ_PICK_OBSIDIAN_TREE) }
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

        @JavascriptInterface fun listInstalledAppsJson(): String = runCatching {
            val pm = packageManager
            val blk = NextPrefs.blacklistPackages(applicationContext).toSet()
            val hyb = NextPrefs.bufferHybridPackages(applicationContext).toSet()
            val stu = NextPrefs.studyToolPackages(applicationContext).toSet()
            val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
                .filter { (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 && !ProtectedAppPolicy.isConstitutionalProtected(it.packageName, packageName) }
                .map {
                    val tier = when { it.packageName in blk -> "BLACK"; it.packageName in hyb -> "HYBRID"; it.packageName in stu -> "STUDY"; else -> "NONE" }
                    linkedMapOf("pkg" to it.packageName, "label" to pm.getApplicationLabel(it).toString(), "tier" to tier)
                }
                .sortedBy { it["label"].toString() }
                .take(120)
            AnchorJson.encode(apps)
        }.getOrDefault("[]")

        @JavascriptInterface fun saveAppTiers(blackJson: String, hybridJson: String, studyJson: String) = safe("saveTiers") {
            fun parse(s: String) = (runCatching { AnchorJson.parse(s) as? List<*> }.getOrNull().orEmpty()).mapNotNull { it?.toString() }
            NextPrefs.setBlacklistPackages(applicationContext, parse(blackJson))
            NextPrefs.setBufferHybridPackages(applicationContext, parse(hybridJson))
            NextPrefs.setStudyToolPackages(applicationContext, parse(studyJson))
            EntertainmentFreezeController.freezeBlacklist(applicationContext, "tiers_updated")
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to "App 三档已保存并生效"))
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
            val q = RewardRedemptionEngine.quote(minutes.coerceIn(2, 8), NextPrefs.breakBankMin(applicationContext), RuntimePolicyStore.currentDayMode(applicationContext), RuntimePolicyStore.load(applicationContext), UsageStatsCollector.getTodayTotalEntertainmentSec(applicationContext), NextPrefs.globalRedeemCooldownUntilMs(applicationContext))
            if (!q.allowed) { emitAsync("toast", mapOf("message" to q.rejectReason, "ok" to false)); return@safe }
            NextPrefs.addBreakBankMin(applicationContext, -q.bankCostMin)
            EntertainmentFreezeController.grantSingleAppPass(applicationContext, pkg, q.grantedPassMin, q.cooldownAfterMin)
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to "已兑换 ${q.grantedPassMin}m"))
        }

        @JavascriptInterface fun openPermissionSetting(kind: String) = safe("openPerm") {
            runOnUiThread {
                val intent = when (kind) {
                    "a11y" -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    "notif" -> Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                    "usage" -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                    "overlay" -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                    "shizuku" -> { if (!EntertainmentFreezeController.openShizukuApp(this@MainActivity)) ShizukuProbeClient.requestPermission(); return@runOnUiThread }
                    else -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
                }
                runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
        }
    }

    companion object {
        private const val REQ_PICK_IMAGE = 9201
        private const val REQ_NOTIF_PERM = 9202
        private const val REQ_PICK_OBSIDIAN_TREE = 9203
    }
}
