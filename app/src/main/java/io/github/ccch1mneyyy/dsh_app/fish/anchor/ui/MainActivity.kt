package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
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
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HardVerificationEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MatterSchedulerEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PhysicalProofInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RewardRedemptionEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UsageBucket
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.FragmentRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.MatterRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.TimeModality
import io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.LiveSoftKeepaliveBanner
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AgentRApiClient
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorGuardianService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorLiveNotifListener
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.DeepSeekPingPongEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.EntertainmentFreezeController
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.MicroBlockService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.RefreezeAlarmReceiver
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ScreenshotFingerprint
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ScreenshotHandoffHelper
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ServiceRevivalCoordinator
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ShizukuProbeClient
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.UsageStatsCollector
import java.util.UUID
import java.util.concurrent.Executors

/**
 * Companion Next single-activity WebView host (`assets/next/index.html`).
 * Replaces 14 legacy Activities and 8 fragmented WebView modules.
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
                    Log.e("CompanionNextWeb", "onRenderProcessGone didCrash=${detail?.didCrash()}")
                    if (!isFinishing && !isDestroyed) {
                        runCatching { view?.loadUrl("file:///android_asset/next/index.html") }
                    }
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
        runCatching { ServiceRevivalCoordinator.reviveAllBackgroundMonitors(this, "resume") }
        runBg("resume_refresh") {
            runCatching { MatterSchedulerEngine.recomputeAllDecay(applicationContext) }
            emitAsync("refresh", buildFullStateMap())
        }
    }

    override fun onDestroy() {
        runCatching { bgExec.shutdownNow() }
        if (::webView.isInitialized) {
            runCatching { webView.destroy() }
        }
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_PICK_IMAGE && resultCode == RESULT_OK) {
            val uri: Uri = data?.data ?: return
            runBg("pick_image") {
                val fp = ScreenshotHandoffHelper.inspectUri(applicationContext, uri)
                if (fp == null) {
                    emitAsync("screenshot", mapOf("ok" to false, "reason" to "无法读取所选图片"))
                    return@runBg
                }
                val proof = HardVerificationEngine.validatePhysicalProof(
                    PhysicalProofInput(
                        hasScreenshot = true,
                        screenshotSha256 = fp.sha256,
                        screenshotAHash = fp.aHash64,
                        screenshotModifiedWallMs = fp.modifiedWallMs,
                        recentSha256s = NextPrefs.recentSha256s(applicationContext),
                        recentAHashes = NextPrefs.recentAHashes(applicationContext),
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
        }
    }

    private fun setupLightSystemBars() {
        if (isFinishing || isDestroyed) return
        runCatching {
            val w = window ?: return
            @Suppress("DEPRECATION")
            w.statusBarColor = Color.parseColor("#C7DDF2")
            @Suppress("DEPRECATION")
            w.navigationBarColor = Color.parseColor("#F5F6F8")
            @Suppress("DEPRECATION")
            w.decorView.systemUiVisibility =
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                w.decorView.post {
                    if (isFinishing || isDestroyed) return@post
                    runCatching {
                        w.insetsController?.let { ic ->
                            val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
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
                            createdMs = System.currentTimeMillis(),
                        ),
                    )
                    val triaged = runCatching { DeepSeekPingPongEngine.triageInboxFragments(applicationContext) }.getOrDefault(0)
                    emitAsync("toast", mapOf("message" to if (triaged > 0) "已收编并自动挂载到主线" else "已收入待归类 INBOX"))
                    emitAsync("refresh", buildFullStateMap())
                }
            }
            return
        }
        val tab = intent.getStringExtra("open_tab").orEmpty()
        if (tab.isNotBlank()) {
            emitAsync("navigate", mapOf("tab" to tab, "softRecover" to intent.getBooleanExtra("live_soft_recover", false)))
        }
    }

    private fun emitAsync(event: String, payload: Any?) {
        val safeEv = AnchorJson.encode(event)
        val json = runCatching { AnchorJson.encode(payload) }.getOrDefault("null")
        runOnUiThread {
            if (!isFinishing && !isDestroyed && ::webView.isInitialized) {
                runCatching {
                    webView.evaluateJavascript("window.__onNextAsync && window.__onNextAsync($safeEv, $json);", null)
                }
            }
        }
    }

    private fun buildFullStateMap(): Map<String, Any?> {
        val ctx = applicationContext
        val now = System.currentTimeMillis()
        val policy = runCatching { RuntimePolicyStore.load(ctx) }
            .onFailure { YumaoApplication.recordThrowable(ctx, "state_policy", it) }
            .getOrDefault(io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RuntimePolicyConfig())
        val modality = runCatching { NextPrefs.timeModality(ctx) }.getOrDefault(TimeModality.WORK)
        val db = runCatching { NextDb.get(ctx) }
            .onFailure { YumaoApplication.recordThrowable(ctx, "state_db", it) }
            .getOrNull()
        val mainlines = runCatching { db?.listMatters(lane = "MAINLINE", includeDone = false).orEmpty() }.getOrDefault(emptyList())
        val chores = runCatching { db?.listMatters(lane = "CHORE", includeDone = false).orEmpty() }.getOrDefault(emptyList())
        val flaws = runCatching { db?.listFragments(source = "echo_flaw", onlyUnresolved = true, limit = 6).orEmpty() }.getOrDefault(emptyList())
        val inbox = runCatching { db?.listFragments(onlyInbox = true, limit = 20).orEmpty() }.getOrDefault(emptyList())
        val latestMap = mainlines.associate { m ->
            m.id to runCatching { db?.listFragments(matterId = m.id, limit = 1)?.firstOrNull()?.toMap() }.getOrNull()
        }
        val usage = runCatching { UsageStatsCollector.collectToday(ctx, now) }
            .onFailure { YumaoApplication.recordThrowable(ctx, "state_usage", it) }
            .getOrNull()
        val rec = runCatching {
            MatterSchedulerEngine.recommendFocus(
                timeMode = modality,
                mainlines = mainlines,
                chores = chores,
                unresolvedFlaws = flaws,
                isChoreSlotDue = MatterSchedulerEngine.isChoreSlotDueNow(ctx, now),
                nowMs = now,
            )
        }.getOrNull()
        val slot = runCatching { db?.getActiveSlot() }.getOrNull()
        val (shizukuOk, shizukuCode) = runCatching { ShizukuProbeClient.checkStatus() }.getOrDefault(false to "shizuku_offline")
        val pm = runCatching { getSystemService(POWER_SERVICE) as? PowerManager }.getOrNull()
        val batteryOk = runCatching { pm?.isIgnoringBatteryOptimizations(packageName) == true }.getOrDefault(false)
        val dayMode = runCatching { RuntimePolicyStore.currentDayMode(ctx, now) }.getOrNull()

        val studyMin = (usage?.studyMin ?: 0) + (usage?.aiMin ?: 0)
        val commMin = usage?.topApps?.filter { it.pkg in setOf("com.tencent.mm", "com.tencent.mobileqq") }?.sumOf { it.foregroundMin } ?: 0
        val hybridMin = usage?.topApps?.filter { it.bucket == UsageBucket.L35_GREY_ZONE && it.pkg !in setOf("com.tencent.mm", "com.tencent.mobileqq") }?.sumOf { it.foregroundMin } ?: 0
        val entMin = usage?.entertainmentMin ?: 0

        return linkedMapOf(
            "nowMs" to now,
            "timeModality" to modality.code,
            "timeModalityLabel" to modality.label,
            "dayModeLabel" to if (dayMode != null) "${dayMode.modeLabel} · ${dayMode.windowLabel}" else "工作日模式",
            "breakBankMin" to runCatching { NextPrefs.breakBankMin(ctx) }.getOrDefault(12),
            "liveOnline" to AnchorLiveNotifListener.liveNotificationActive,
            "liveScreenShare" to AnchorLiveNotifListener.notifScreenShareActive,
            "recommendation" to (rec?.toMap() ?: emptyMap<String, Any?>()),
            "activeSlot" to (slot?.toMap() ?: emptyMap<String, Any?>()),
            "mainlines" to mainlines.map { m ->
                val map = m.toMap().toMutableMap()
                map["decayTone"] = MatterSchedulerEngine.decayTone(m.decayScore)
                map["latestFragment"] = latestMap[m.id]
                map["idleDays"] = (((now - m.lastTouchedMs).coerceAtLeast(0L) / MatterSchedulerEngine.DAY_MS) * 10).toInt() / 10.0
                map
            },
            "toolModSharePct" to runCatching { db?.countWeeklyToolModSharePct() ?: 0 }.getOrDefault(0),
            "chores" to chores.map { it.toMap() },
            "inboxCount" to inbox.size,
            "inboxFragments" to inbox.map { it.toMap() },
            "pingpong" to runCatching { db?.listTodayPingPong().orEmpty().map { it.toMap() } }.getOrDefault(emptyList()),
            "usage" to linkedMapOf(
                "studyMin" to studyMin,
                "commMin" to commMin,
                "hybridMin" to hybridMin,
                "entMin" to entMin,
                "totalMin" to (studyMin + commMin + hybridMin + entMin),
                "topApps" to usage?.topApps.orEmpty().take(8).map {
                    linkedMapOf("pkg" to it.pkg, "label" to it.appLabel, "min" to it.foregroundMin, "bucket" to it.bucket.name)
                },
            ),
            "guard" to linkedMapOf(
                "shizukuFreezeEnabled" to runCatching { NextPrefs.shizukuFreezeEnabled(ctx) }.getOrDefault(true),
                "freezeTargetCount" to runCatching { EntertainmentFreezeController.getFreezeTargets(ctx).size }.getOrDefault(0),
                "freezeStatus" to EntertainmentFreezeController.lastStatus,
                "hybridCount" to runCatching { NextPrefs.bufferHybridPackages(ctx).size }.getOrDefault(0),
                "bufferUsed" to runCatching { NextPrefs.bufferPassesUsedToday(ctx, NextDb.todayKey(now)) }.getOrDefault(0),
                "bufferCap" to policy.threeTier.bufferDailyMaxPasses,
                "choreSlotTime" to "%02d:%02d".format(policy.choreSlotMinute / 60, policy.choreSlotMinute % 60),
                "gmailForwardingEnabled" to policy.gmailForwardingEnabled,
                "externalIngest" to policy.externalIngest.toMap(),
                "hasAgentRKey" to runCatching { NextPrefs.agentRApiKey(ctx).isNotBlank() }.getOrDefault(false),
                "deepSeekBaseUrl" to runCatching { NextPrefs.deepSeekBaseUrl(ctx) }.getOrDefault("https://api.deepseek.com/v1"),
                "deepSeekModel" to runCatching { NextPrefs.deepSeekModel(ctx) }.getOrDefault("deepseek-chat"),
                "hasDeepSeekKey" to runCatching { NextPrefs.deepSeekApiKey(ctx).isNotBlank() }.getOrDefault(false),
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
            "lastGeminiReply" to runCatching { NextPrefs.lastGeminiReply(ctx) }.getOrDefault(""),
            "lastCrash" to YumaoApplication.readLastCrash(ctx),
        )
    }

    inner class NextJsBridge {
        private inline fun safeBridge(tag: String, block: () -> Unit) {
            runCatching(block).onFailure { t ->
                YumaoApplication.recordThrowable(applicationContext, "bridge_$tag", t)
                emitAsync("toast", mapOf("message" to "操作异常：${t.javaClass.simpleName}", "ok" to false))
            }
        }

        @JavascriptInterface
        fun getStateJson(): String = runCatching {
            AnchorJson.encode(buildFullStateMap())
        }.onFailure {
            YumaoApplication.recordThrowable(applicationContext, "bridge_getStateJson", it)
        }.getOrDefault("{}")

        @JavascriptInterface
        fun clearLastCrash() = safeBridge("clearLastCrash") {
            YumaoApplication.clearLastCrash(applicationContext)
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to "已清除崩溃日志"))
        }

        @JavascriptInterface
        fun setTimeModality(code: String) = safeBridge("setTimeModality") {
            val mode = TimeModality.fromCode(code)
            NextPrefs.setTimeModality(applicationContext, mode)
            if (mode == TimeModality.LEISURE) {
                EntertainmentFreezeController.unfreezeAll(applicationContext, "switch_leisure")
            } else {
                EntertainmentFreezeController.freezeBlacklist(applicationContext, "switch_${mode.code.lowercase()}")
            }
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to "已切换为${mode.label}"))
        }

        @JavascriptInterface
        fun startSlice(matterId: String, title: String, durationMin: Int, slotMode: String, boundPkg: String, verifyHint: String) = safeBridge("startSlice") {
            val ends = MicroBlockService.startOrResume(
                context = applicationContext,
                matterId = matterId.takeIf { it.isNotBlank() },
                slotMode = slotMode.ifBlank { "MAINLINE_SLICE" },
                title = title,
                boundPkg = boundPkg,
                durationMin = durationMin.coerceIn(2, 25),
                verifyHint = verifyHint,
            )
            emitAsync("refresh", buildFullStateMap())
            emitAsync("sliceStarted", mapOf("endsMs" to ends))
        }

        @JavascriptInterface
        fun abortSlice() = safeBridge("abortSlice") {
            MicroBlockService.stopToIdle(applicationContext)
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to "已收起当前切片"))
        }

        @JavascriptInterface
        fun launchLive() {
            runBg("launchLive") {
                val (ok, msg) = DeepSeekPingPongEngine.launchFullAmmoLive(applicationContext)
                emitAsync("toast", mapOf("message" to msg, "ok" to ok))
            }
        }

        @JavascriptInterface
        fun harvestGeminiReply(): String = runCatching {
            AnchorA11yService.harvestNow(applicationContext)
        }.onFailure {
            YumaoApplication.recordThrowable(applicationContext, "bridge_harvest", it)
        }.getOrDefault("")

        @JavascriptInterface
        fun pickScreenshot() = safeBridge("pickScreenshot") {
            runOnUiThread {
                val intent = Intent(Intent.ACTION_PICK).apply { type = "image/*" }
                runCatching { startActivityForResult(intent, REQ_PICK_IMAGE) }
            }
        }

        @JavascriptInterface
        fun clearScreenshot() = safeBridge("clearScreenshot") {
            selectedShot = null
            emitAsync("screenshot", mapOf("ok" to false, "reason" to "已移除截图"))
        }

        @JavascriptInterface
        fun submitVerdict(userText: String) {
            runBg("submitVerdict") {
                val db = NextDb.get(applicationContext)
                val slot = db.getActiveSlot()
                val shot = selectedShot
                val verdict = DeepSeekPingPongEngine.evaluateVerdict(
                    context = applicationContext,
                    slot = slot,
                    userText = userText,
                    hasFreshScreenshot = shot != null,
                )
                val newBank = ConvergentVerdictEngine.applyToDb(applicationContext, slot, verdict)
                if (shot != null && verdict.tier.name != "RETRY") {
                    NextPrefs.appendScreenshotFingerprint(applicationContext, shot.sha256, shot.aHash64)
                    selectedShot = null
                }
                val payload = verdict.toMap().toMutableMap()
                payload["breakBankMin"] = newBank
                emitAsync("verdictResult", payload)
                emitAsync("refresh", buildFullStateMap())
            }
        }

        @JavascriptInterface
        fun sendPingPong(userText: String) {
            runBg("sendPingPong") {
                DeepSeekPingPongEngine.sendPingPong(applicationContext, userText)
                emitAsync("refresh", buildFullStateMap())
            }
        }

        @JavascriptInterface
        fun importPlanJson(raw: String) {
            runBg("importPlanJson") {
                val (ok, msg) = DeepSeekPingPongEngine.importExternalPlan(applicationContext, raw)
                emitAsync("toast", mapOf("message" to msg, "ok" to ok))
                emitAsync("refresh", buildFullStateMap())
            }
        }

        @JavascriptInterface
        fun saveMatter(json: String): String {
            val m = runCatching { AnchorJson.parse(json) as? Map<*, *> }.getOrNull()
                ?: return AnchorJson.encode(mapOf("ok" to false, "message" to "参数无效"))
            val title = m["title"]?.toString()?.trim().orEmpty()
            if (title.isBlank()) return AnchorJson.encode(mapOf("ok" to false, "message" to "标题不能为空"))
            val now = System.currentTimeMillis()
            val lane = if (m["lane"]?.toString().equals("CHORE", true)) "CHORE" else "MAINLINE"
            val cat = m["category"]?.toString()?.uppercase()?.takeIf { it in setOf("CORE_GOAL", "TOOL_MOD", "LIFE") } ?: "CORE_GOAL"
            val id = m["id"]?.toString()?.trim()?.takeIf { it.isNotBlank() }
                ?: "${if (lane == "CHORE") "c" else "m"}_${UUID.randomUUID().toString().take(8)}"
            return try {
                val existing = NextDb.get(applicationContext).getMatter(id)
                val quota = ((m["weeklyQuotaPct"] as? Number)?.toInt() ?: existing?.weeklyQuotaPct ?: 0)
                val dueHours = (m["dueInHours"] as? Number)?.toLong() ?: -1L
                val dueMs = when {
                    dueHours > 0L -> now + dueHours * 3_600_000L
                    dueHours == 0L -> 0L
                    else -> existing?.dueMs ?: 0L
                }
                NextDb.get(applicationContext).upsertMatter(
                    MatterRow(
                        id = id,
                        lane = lane,
                        category = cat,
                        title = title,
                        stage = m["stage"]?.toString() ?: existing?.stage.orEmpty(),
                        nextStep = m["nextStep"]?.toString() ?: existing?.nextStep.orEmpty(),
                        boundPkg = m["boundPkg"]?.toString() ?: existing?.boundPkg.orEmpty(),
                        dueMs = dueMs,
                        lastTouchedMs = existing?.lastTouchedMs ?: now,
                        decayScore = existing?.decayScore ?: 0.0,
                        progressSlots = existing?.progressSlots ?: 0,
                        weeklyQuotaPct = if (cat == "TOOL_MOD") quota.coerceIn(0, 15) else quota.coerceIn(0, 100),
                        status = m["status"]?.toString() ?: existing?.status ?: "ACTIVE",
                        createdMs = existing?.createdMs ?: now,
                        updatedMs = now,
                    ),
                )
                MatterSchedulerEngine.recomputeAllDecay(applicationContext, now)
                emitAsync("refresh", buildFullStateMap())
                AnchorJson.encode(mapOf("ok" to true, "id" to id))
            } catch (e: Throwable) {
                YumaoApplication.recordThrowable(applicationContext, "bridge_saveMatter", e)
                AnchorJson.encode(mapOf("ok" to false, "message" to (e.message ?: "已达主线 3 条上限")))
            }
        }

        @JavascriptInterface
        fun completeMatter(id: String) = safeBridge("completeMatter") {
            NextDb.get(applicationContext).setMatterStatus(id, "DONE")
            MatterSchedulerEngine.recomputeAllDecay(applicationContext)
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to "已完成归档"))
        }

        @JavascriptInterface
        fun quickAddChore(title: String) = safeBridge("quickAddChore") {
            val clean = title.trim()
            if (clean.isEmpty()) return@safeBridge
            val now = System.currentTimeMillis()
            NextDb.get(applicationContext).upsertMatter(
                MatterRow(
                    id = "c_${UUID.randomUUID().toString().take(8)}",
                    lane = "CHORE",
                    category = "LIFE",
                    title = clean,
                    stage = "待清淤",
                    nextStep = clean,
                    lastTouchedMs = now,
                    createdMs = now,
                    updatedMs = now,
                ),
            )
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to "已放入杂事池（工作时段静默）"))
        }

        @JavascriptInterface
        fun getMatterFragmentsJson(matterId: String): String = runCatching {
            val db = NextDb.get(applicationContext)
            val rows = if (matterId == "INBOX") db.listFragments(onlyInbox = true) else db.listFragments(matterId = matterId)
            AnchorJson.encode(rows.map { it.toMap() })
        }.onFailure {
            YumaoApplication.recordThrowable(applicationContext, "bridge_getMatterFragments", it)
        }.getOrDefault("[]")

        @JavascriptInterface
        fun addFragmentNote(matterId: String, summary: String) = safeBridge("addFragmentNote") {
            val clean = summary.trim()
            if (clean.isEmpty()) return@safeBridge
            NextDb.get(applicationContext).insertFragmentIgnoreDup(
                FragmentRow(
                    id = "un_${UUID.randomUUID().toString().take(8)}",
                    matterId = matterId.takeIf { it.isNotBlank() && it != "INBOX" },
                    source = "user_note",
                    summary = clean.take(120),
                    rawContent = clean,
                    createdMs = System.currentTimeMillis(),
                ),
            )
            MatterSchedulerEngine.recomputeAllDecay(applicationContext)
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to "已挂载到事务脉络"))
        }

        @JavascriptInterface
        fun reassignFragment(fragmentId: String, matterId: String) = safeBridge("reassignFragment") {
            NextDb.get(applicationContext).reassignFragment(fragmentId, matterId.takeIf { it.isNotBlank() && it != "INBOX" })
            MatterSchedulerEngine.recomputeAllDecay(applicationContext)
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface
        fun resolveFragment(fragmentId: String) = safeBridge("resolveFragment") {
            NextDb.get(applicationContext).markFragmentResolved(fragmentId, true)
            MatterSchedulerEngine.recomputeAllDecay(applicationContext)
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface
        fun saveAgentRConfig(json: String) = safeBridge("saveAgentRConfig") {
            val m = runCatching { AnchorJson.parse(json) as? Map<*, *> }.getOrNull() ?: return@safeBridge
            val curPolicy = RuntimePolicyStore.load(applicationContext)
            val cur = curPolicy.externalIngest
            val newKey = m["apiKey"]?.toString()
            if (newKey != null && newKey != "***KEEP***") {
                NextPrefs.setAgentRApiKey(applicationContext, newKey)
            }
            val gmailFlag = (m["gmailForwardingEnabled"] as? Boolean) ?: curPolicy.gmailForwardingEnabled
            val nextIngest = cur.copy(
                enabled = (m["enabled"] as? Boolean) ?: cur.enabled,
                gmailForwardingEnabled = gmailFlag,
                providerPreset = m["providerPreset"]?.toString() ?: cur.providerPreset,
                baseUrl = m["baseUrl"]?.toString() ?: cur.baseUrl,
                syncEndpoint = m["syncEndpoint"]?.toString() ?: cur.syncEndpoint,
                httpMethod = m["httpMethod"]?.toString() ?: cur.httpMethod,
                authType = m["authType"]?.toString() ?: cur.authType,
                authHeaderName = m["authHeaderName"]?.toString() ?: cur.authHeaderName,
                customHeadersJson = m["customHeadersJson"]?.toString() ?: cur.customHeadersJson,
                pollIntervalMin = (m["pollIntervalMin"] as? Number)?.toInt() ?: cur.pollIntervalMin,
                rateLimitPerHour = (m["rateLimitPerHour"] as? Number)?.toInt() ?: cur.rateLimitPerHour,
            )
            RuntimePolicyStore.save(
                applicationContext,
                curPolicy.copy(gmailForwardingEnabled = gmailFlag, externalIngest = nextIngest),
                updatedBy = "user",
                changeReason = "更新 Agent R API 与外部通道配置",
            )
            RefreezeAlarmReceiver.scheduleAgentRSyncAlarm(applicationContext)
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to "外部接口配置已保存"))
        }

        @JavascriptInterface
        fun toggleGmailForwarding(enabled: Boolean) = safeBridge("toggleGmailForwarding") {
            val curPolicy = RuntimePolicyStore.load(applicationContext)
            RuntimePolicyStore.save(
                applicationContext,
                curPolicy.copy(
                    gmailForwardingEnabled = enabled,
                    externalIngest = curPolicy.externalIngest.copy(gmailForwardingEnabled = enabled),
                ),
                updatedBy = "user",
                changeReason = "切换 Gmail 转发通道",
            )
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to if (enabled) "Gmail 转发通道已开启" else "Gmail 转发通道已关闭"))
        }

        @JavascriptInterface
        fun syncAgentRNow() {
            runBg("syncAgentRNow") {
                val res = AgentRApiClient.syncNow(applicationContext, manual = true)
                emitAsync("syncResult", res.toMap())
                emitAsync("toast", mapOf("message" to res.message, "ok" to res.ok))
                emitAsync("refresh", buildFullStateMap())
            }
        }

        @JavascriptInterface
        fun saveDeepSeekConfig(baseUrl: String, apiKey: String, model: String) = safeBridge("saveDeepSeekConfig") {
            NextPrefs.saveDeepSeekConfig(
                applicationContext,
                baseUrl = baseUrl,
                apiKey = if (apiKey == "***KEEP***") null else apiKey,
                model = model,
            )
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to "DeepSeek API 配置已保存"))
        }

        @JavascriptInterface
        fun fetchDeepSeekModels(baseUrl: String, apiKey: String) {
            runBg("fetchDeepSeekModels") {
                val key = if (apiKey == "***KEEP***" || apiKey.isBlank()) NextPrefs.deepSeekApiKey(applicationContext) else apiKey
                val (ok, list) = DeepSeekPingPongEngine.fetchModels(applicationContext, baseUrl, key)
                emitAsync("modelsResult", mapOf("ok" to ok, "models" to list))
            }
        }

        @JavascriptInterface
        fun saveChoreSlotTime(hhmm: String) = safeBridge("saveChoreSlotTime") {
            val parts = hhmm.split(':')
            val h = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(6, 23) ?: return@safeBridge
            val min = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
            val cur = RuntimePolicyStore.load(applicationContext)
            RuntimePolicyStore.save(applicationContext, cur.copy(choreSlotMinute = h * 60 + min), "user", "修改杂事清淤时段")
            RefreezeAlarmReceiver.scheduleDailyChoreSlotAlarm(applicationContext)
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to "清淤槽已设为 %02d:%02d".format(h, min)))
        }

        @JavascriptInterface
        fun toggleFreeze(enabled: Boolean) = safeBridge("toggleFreeze") {
            NextPrefs.setShizukuFreezeEnabled(applicationContext, enabled)
            if (enabled) EntertainmentFreezeController.freezeBlacklist(applicationContext, "user_on")
            else EntertainmentFreezeController.unfreezeAll(applicationContext, "user_off")
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to if (enabled) "已开启黑名单冻结" else "已切回伴侣模式"))
        }

        @JavascriptInterface
        fun redeemHybridPass(minutes: Int) = safeBridge("redeemHybridPass") {
            val pkg = NextPrefs.bufferHybridPackages(applicationContext).firstOrNull() ?: return@safeBridge
            val quote = RewardRedemptionEngine.quote(
                requestedPassMin = minutes.coerceIn(2, 8),
                currentBankMin = NextPrefs.breakBankMin(applicationContext),
                dayMode = RuntimePolicyStore.currentDayMode(applicationContext),
                policy = RuntimePolicyStore.load(applicationContext),
                entTotalTodaySec = UsageStatsCollector.getTodayTotalEntertainmentSec(applicationContext),
                globalRedeemCooldownUntilMs = NextPrefs.globalRedeemCooldownUntilMs(applicationContext),
            )
            if (!quote.allowed) {
                emitAsync("toast", mapOf("message" to quote.rejectReason, "ok" to false))
                return@safeBridge
            }
            NextPrefs.addBreakBankMin(applicationContext, -quote.bankCostMin)
            EntertainmentFreezeController.grantSingleAppPass(applicationContext, pkg, quote.grantedPassMin, quote.cooldownAfterMin)
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to "已兑换 ${quote.grantedPassMin}m（扣 ${quote.bankCostMin}m 银行）"))
        }

        @JavascriptInterface
        fun openPermissionSetting(kind: String) = safeBridge("openPermissionSetting") {
            runOnUiThread {
                val intent = when (kind) {
                    "a11y" -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    "notif" -> Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                    "usage" -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                    "overlay" -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                    "shizuku" -> {
                        if (!EntertainmentFreezeController.openShizukuApp(this@MainActivity)) {
                            ShizukuProbeClient.requestPermission()
                        }
                        return@runOnUiThread
                    }
                    else -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
                }
                runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
        }
    }

    companion object {
        private const val REQ_PICK_IMAGE = 9201
        private const val REQ_NOTIF_PERM = 9202
    }
}
