package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import android.view.WindowInsetsController
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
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

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setupLightSystemBars()
        webView = WebView(this).apply {
            setBackgroundColor(Color.parseColor("#F5F6F8"))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = true
            settings.cacheMode = WebSettings.LOAD_NO_CACHE
            settings.textZoom = 100
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    handleIncomingIntent(intent)
                }
            }
            addJavascriptInterface(NextJsBridge(), "NextBridge")
        }
        setContentView(webView)
        webView.loadUrl("file:///android_asset/next/index.html")
        ServiceRevivalCoordinator.reviveAllBackgroundMonitors(this, "launch")
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        ServiceRevivalCoordinator.reviveAllBackgroundMonitors(this, "resume")
        bgExec.execute {
            MatterSchedulerEngine.recomputeAllDecay(applicationContext)
            emitAsync("refresh", buildFullStateMap())
        }
    }

    override fun onDestroy() {
        bgExec.shutdownNow()
        webView.destroy()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_PICK_IMAGE && resultCode == RESULT_OK) {
            val uri: Uri = data?.data ?: return
            bgExec.execute {
                val fp = ScreenshotHandoffHelper.inspectUri(applicationContext, uri)
                if (fp == null) {
                    emitAsync("screenshot", mapOf("ok" to false, "reason" to "无法读取所选图片"))
                    return@execute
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
        window.statusBarColor = Color.parseColor("#C7DDF2")
        window.navigationBarColor = Color.parseColor("#F5F6F8")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.setSystemBarsAppearance(
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
            )
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility =
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
                    (if (Build.VERSION.SDK_INT >= 26) View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0)
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val shared = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
            if (shared.isNotEmpty()) {
                bgExec.execute {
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
        val json = AnchorJson.encode(payload)
        runOnUiThread {
            if (!isDestroyed) {
                webView.evaluateJavascript("window.__onNextAsync && window.__onNextAsync('${event}', $json);", null)
            }
        }
    }

    private fun buildFullStateMap(): Map<String, Any?> {
        val ctx = applicationContext
        val now = System.currentTimeMillis()
        val db = NextDb.get(ctx)
        val policy = RuntimePolicyStore.load(ctx)
        val modality = NextPrefs.timeModality(ctx)
        val mainlines = db.listMatters(lane = "MAINLINE", includeDone = false)
        val chores = db.listMatters(lane = "CHORE", includeDone = false)
        val flaws = db.listFragments(source = "echo_flaw", onlyUnresolved = true, limit = 6)
        val inbox = db.listFragments(onlyInbox = true, limit = 20)
        val latestMap = mainlines.associate { m ->
            m.id to db.listFragments(matterId = m.id, limit = 1).firstOrNull()?.toMap()
        }
        val usage = UsageStatsCollector.collectToday(ctx, now)
        val rec = MatterSchedulerEngine.recommendFocus(
            timeMode = modality,
            mainlines = mainlines,
            chores = chores,
            unresolvedFlaws = flaws,
            isChoreSlotDue = MatterSchedulerEngine.isChoreSlotDueNow(ctx, now),
            nowMs = now,
        )
        val slot = db.getActiveSlot()
        val (shizukuOk, shizukuCode) = ShizukuProbeClient.checkStatus()
        val pm = getSystemService(POWER_SERVICE) as? PowerManager
        val batteryOk = Build.VERSION.SDK_INT < 23 || pm?.isIgnoringBatteryOptimizations(packageName) == true
        val dayMode = RuntimePolicyStore.currentDayMode(ctx, now)

        val studyMin = usage.studyMin + usage.aiMin
        val commMin = usage.topApps.filter { it.pkg in setOf("com.tencent.mm", "com.tencent.mobileqq") }.sumOf { it.foregroundMin }
        val hybridMin = usage.topApps.filter { it.bucket == UsageBucket.L35_GREY_ZONE && it.pkg !in setOf("com.tencent.mm", "com.tencent.mobileqq") }.sumOf { it.foregroundMin }
        val entMin = usage.entertainmentMin

        return linkedMapOf(
            "nowMs" to now,
            "timeModality" to modality.code,
            "timeModalityLabel" to modality.label,
            "dayModeLabel" to "${dayMode.modeLabel} · ${dayMode.windowLabel}",
            "breakBankMin" to NextPrefs.breakBankMin(ctx),
            "liveOnline" to AnchorLiveNotifListener.liveNotificationActive,
            "liveScreenShare" to AnchorLiveNotifListener.notifScreenShareActive,
            "recommendation" to rec.toMap(),
            "activeSlot" to slot.toMap(),
            "mainlines" to mainlines.map { m ->
                val map = m.toMap().toMutableMap()
                map["decayTone"] = MatterSchedulerEngine.decayTone(m.decayScore)
                map["latestFragment"] = latestMap[m.id]
                map["idleDays"] = (((now - m.lastTouchedMs).coerceAtLeast(0L) / MatterSchedulerEngine.DAY_MS) * 10).toInt() / 10.0
                map
            },
            "toolModSharePct" to db.countWeeklyToolModSharePct(),
            "chores" to chores.map { it.toMap() },
            "inboxCount" to inbox.size,
            "inboxFragments" to inbox.map { it.toMap() },
            "pingpong" to db.listTodayPingPong().map { it.toMap() },
            "usage" to linkedMapOf(
                "studyMin" to studyMin,
                "commMin" to commMin,
                "hybridMin" to hybridMin,
                "entMin" to entMin,
                "totalMin" to (studyMin + commMin + hybridMin + entMin),
                "topApps" to usage.topApps.take(8).map {
                    linkedMapOf("pkg" to it.pkg, "label" to it.appLabel, "min" to it.foregroundMin, "bucket" to it.bucket.name)
                },
            ),
            "guard" to linkedMapOf(
                "shizukuFreezeEnabled" to NextPrefs.shizukuFreezeEnabled(ctx),
                "freezeTargetCount" to EntertainmentFreezeController.getFreezeTargets(ctx).size,
                "freezeStatus" to EntertainmentFreezeController.lastStatus,
                "hybridCount" to NextPrefs.bufferHybridPackages(ctx).size,
                "bufferUsed" to NextPrefs.bufferPassesUsedToday(ctx, NextDb.todayKey(now)),
                "bufferCap" to policy.threeTier.bufferDailyMaxPasses,
                "choreSlotTime" to "%02d:%02d".format(policy.choreSlotMinute / 60, policy.choreSlotMinute % 60),
                "gmailForwardingEnabled" to policy.gmailForwardingEnabled,
                "externalIngest" to policy.externalIngest.toMap(),
                "hasAgentRKey" to NextPrefs.agentRApiKey(ctx).isNotBlank(),
                "deepSeekBaseUrl" to NextPrefs.deepSeekBaseUrl(ctx),
                "deepSeekModel" to NextPrefs.deepSeekModel(ctx),
                "hasDeepSeekKey" to NextPrefs.deepSeekApiKey(ctx).isNotBlank(),
            ),
            "health" to linkedMapOf(
                "a11y" to AnchorA11yService.isEnabledInSettings(ctx),
                "notif" to AnchorLiveNotifListener.isPermissionGranted(ctx),
                "usage" to UsageStatsCollector.hasPermission(ctx),
                "overlay" to LiveSoftKeepaliveBanner.canRender(ctx),
                "shizuku" to shizukuOk,
                "shizukuCode" to shizukuCode,
                "battery" to batteryOk,
            ),
            "lastGeminiReply" to NextPrefs.lastGeminiReply(ctx),
        )
    }

    inner class NextJsBridge {
        @JavascriptInterface
        fun getStateJson(): String = AnchorJson.encode(buildFullStateMap())

        @JavascriptInterface
        fun setTimeModality(code: String) {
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
        fun startSlice(matterId: String, title: String, durationMin: Int, slotMode: String, boundPkg: String, verifyHint: String) {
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
        fun abortSlice() {
            MicroBlockService.stopToIdle(applicationContext)
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to "已收起当前切片"))
        }

        @JavascriptInterface
        fun launchLive() {
            bgExec.execute {
                val (ok, msg) = DeepSeekPingPongEngine.launchFullAmmoLive(applicationContext)
                emitAsync("toast", mapOf("message" to msg, "ok" to ok))
            }
        }

        @JavascriptInterface
        fun harvestGeminiReply(): String = AnchorA11yService.harvestNow(applicationContext)

        @JavascriptInterface
        fun pickScreenshot() {
            runOnUiThread {
                val intent = Intent(Intent.ACTION_PICK).apply { type = "image/*" }
                runCatching { startActivityForResult(intent, REQ_PICK_IMAGE) }
            }
        }

        @JavascriptInterface
        fun clearScreenshot() {
            selectedShot = null
            emitAsync("screenshot", mapOf("ok" to false, "reason" to "已移除截图"))
        }

        @JavascriptInterface
        fun submitVerdict(userText: String) {
            bgExec.execute {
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
            bgExec.execute {
                DeepSeekPingPongEngine.sendPingPong(applicationContext, userText)
                emitAsync("refresh", buildFullStateMap())
            }
        }

        @JavascriptInterface
        fun importPlanJson(raw: String) {
            bgExec.execute {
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
            val existing = NextDb.get(applicationContext).getMatter(id)
            val quota = ((m["weeklyQuotaPct"] as? Number)?.toInt() ?: existing?.weeklyQuotaPct ?: 0)
            val dueHours = (m["dueInHours"] as? Number)?.toLong() ?: -1L
            val dueMs = when {
                dueHours > 0L -> now + dueHours * 3_600_000L
                dueHours == 0L -> 0L
                else -> existing?.dueMs ?: 0L
            }
            return try {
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
                AnchorJson.encode(mapOf("ok" to false, "message" to (e.message ?: "已达主线 3 条上限")))
            }
        }

        @JavascriptInterface
        fun completeMatter(id: String) {
            NextDb.get(applicationContext).setMatterStatus(id, "DONE")
            MatterSchedulerEngine.recomputeAllDecay(applicationContext)
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to "已完成归档"))
        }

        @JavascriptInterface
        fun quickAddChore(title: String) {
            val clean = title.trim()
            if (clean.isEmpty()) return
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
        fun getMatterFragmentsJson(matterId: String): String {
            val db = NextDb.get(applicationContext)
            val rows = if (matterId == "INBOX") db.listFragments(onlyInbox = true) else db.listFragments(matterId = matterId)
            return AnchorJson.encode(rows.map { it.toMap() })
        }

        @JavascriptInterface
        fun addFragmentNote(matterId: String, summary: String) {
            val clean = summary.trim()
            if (clean.isEmpty()) return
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
        fun reassignFragment(fragmentId: String, matterId: String) {
            NextDb.get(applicationContext).reassignFragment(fragmentId, matterId.takeIf { it.isNotBlank() && it != "INBOX" })
            MatterSchedulerEngine.recomputeAllDecay(applicationContext)
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface
        fun resolveFragment(fragmentId: String) {
            NextDb.get(applicationContext).markFragmentResolved(fragmentId, true)
            MatterSchedulerEngine.recomputeAllDecay(applicationContext)
            emitAsync("refresh", buildFullStateMap())
        }

        @JavascriptInterface
        fun saveAgentRConfig(json: String) {
            val m = runCatching { AnchorJson.parse(json) as? Map<*, *> }.getOrNull() ?: return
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
        fun toggleGmailForwarding(enabled: Boolean) {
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
            bgExec.execute {
                val res = AgentRApiClient.syncNow(applicationContext, manual = true)
                emitAsync("syncResult", res.toMap())
                emitAsync("toast", mapOf("message" to res.message, "ok" to res.ok))
                emitAsync("refresh", buildFullStateMap())
            }
        }

        @JavascriptInterface
        fun saveDeepSeekConfig(baseUrl: String, apiKey: String, model: String) {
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
            bgExec.execute {
                val key = if (apiKey == "***KEEP***" || apiKey.isBlank()) NextPrefs.deepSeekApiKey(applicationContext) else apiKey
                val (ok, list) = DeepSeekPingPongEngine.fetchModels(applicationContext, baseUrl, key)
                emitAsync("modelsResult", mapOf("ok" to ok, "models" to list))
            }
        }

        @JavascriptInterface
        fun saveChoreSlotTime(hhmm: String) {
            val parts = hhmm.split(':')
            val h = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(6, 23) ?: return
            val min = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
            val cur = RuntimePolicyStore.load(applicationContext)
            RuntimePolicyStore.save(applicationContext, cur.copy(choreSlotMinute = h * 60 + min), "user", "修改杂事清淤时段")
            RefreezeAlarmReceiver.scheduleDailyChoreSlotAlarm(applicationContext)
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to "清淤槽已设为 %02d:%02d".format(h, min)))
        }

        @JavascriptInterface
        fun toggleFreeze(enabled: Boolean) {
            NextPrefs.setShizukuFreezeEnabled(applicationContext, enabled)
            if (enabled) EntertainmentFreezeController.freezeBlacklist(applicationContext, "user_on")
            else EntertainmentFreezeController.unfreezeAll(applicationContext, "user_off")
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to if (enabled) "已开启黑名单冻结" else "已切回伴侣模式"))
        }

        @JavascriptInterface
        fun redeemHybridPass(minutes: Int) {
            val pkg = NextPrefs.bufferHybridPackages(applicationContext).firstOrNull() ?: return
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
                return
            }
            NextPrefs.addBreakBankMin(applicationContext, -quote.bankCostMin)
            EntertainmentFreezeController.grantSingleAppPass(applicationContext, pkg, quote.grantedPassMin, quote.cooldownAfterMin)
            emitAsync("refresh", buildFullStateMap())
            emitAsync("toast", mapOf("message" to "已兑换 ${quote.grantedPassMin}m（扣 ${quote.bankCostMin}m 银行）"))
        }

        @JavascriptInterface
        fun openPermissionSetting(kind: String) {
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
    }
}
