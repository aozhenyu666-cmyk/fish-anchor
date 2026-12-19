package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognizerIntent
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorJson
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ApiProviderPresets
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CoachWidgetEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ContextRouterKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DailyKpiAndVaultEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchOutcome
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiSkillFirmware
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiSkillKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MicroPingCheckinEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MicroPingVerifyInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MissionAppTunnelEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MissionChannelPreset
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PlanSliceRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.QuizDocumentParserEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TailscaleBridgeProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TelemetryBlackboxEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.WechatNotifAggregatorEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.WorkProfile
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.WindowOverlayGuard
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.GeminiLiveProbe
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.LifeLedgerExporter
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.MicroBlockService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ScreenshotHandoffHelper
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.UsageStatsCollector
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoApiAgent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Executors

/**
 * V19.0 RikkaHub-Inspired Local AI Studio Activity:
 * - Multi-provider presets + live `/models` discovery + RTT latency probe.
 * - Offline Markdown / LaTeX / <think> accordion rendering in local WebView (`assets/aicoach/`).
 * - Zero-typing attachment chips (today 24h ledger, latest screenshot note, 72h deadines, Gemini Skills).
 * - Per-message execution bar (`+10m slice`, `+72h real task`, `+Obsidian`).
 */
class ApiCoachActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private val bgExec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "YumaoAiStudioBg").apply { isDaemon = true }
    }
    private lateinit var webView: WebView
    private var webReady = false
    @Volatile private var sending = false
    @Volatile private var fetchedModels: List<String> = emptyList()

    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ClaudeTheme.isDark(this)
        ClaudeTheme.applyEdgeBars(window, false)
        window.statusBarColor = Color.parseColor("#F5F3EE")

        webView = WebView(this).apply {
            ClaudeTheme.configurePorcelainWebView(this, dark = false, allowFileAccess = true)
            addJavascriptInterface(AiStudioBridge(), "AiStudioBridge")
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    webReady = true
                    pushStateAsync()
                }
            }
            loadUrl("file:///android_asset/aicoach/index.html")
        }
        setContentView(webView)
        if (fetchedModels.isEmpty()) {
            fetchedModels = YumaoPrefs.cachedModelList(this)
        }
        handleIncomingMistakeCritique(intent)
        handleIncomingCoachExtras(intent)
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingMistakeCritique(intent)
        handleIncomingCoachExtras(intent)
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_SPEECH_STUDIO && resultCode == RESULT_OK) {
            val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim().orEmpty()
            if (spoken.isNotEmpty() && webReady && !isDestroyed) {
                val enc = AnchorJson.encode(spoken)
                main.post { webView.evaluateJavascript("window.onAiStudioVoiceText($enc)", null) }
            }
        }
    }

    private fun handleIncomingMistakeCritique(incoming: Intent?) {
        val prompt = incoming?.getStringExtra(EXTRA_MISTAKE_CRITIQUE_PROMPT)?.trim().orEmpty()
        if (prompt.isEmpty()) return
        incoming?.removeExtra(EXTRA_MISTAKE_CRITIQUE_PROMPT)
        val app = applicationContext ?: this
        bgExec.execute {
            runCatching {
                YumaoDb.get(app).appendChatMessage(
                    role = "assistant",
                    content = prompt,
                    moodTag = "错题深度追问",
                )
            }
            pushStateAsync()
        }
    }

    private fun handleIncomingCoachExtras(incoming: Intent?) {
        val proactive = incoming?.getBooleanExtra(EXTRA_PROACTIVE_INTERROGATE, false) == true
        val initialPrompt = incoming?.getStringExtra(EXTRA_INITIAL_PROMPT)?.trim().orEmpty()
        if (proactive) {
            incoming?.removeExtra(EXTRA_PROACTIVE_INTERROGATE)
            sending = true
            pushStateAsync()
            YumaoApiAgent.triggerProactiveInterrogationAsync(this) { _, _ ->
                sending = false
                pushStateAsync()
            }
            return
        }
        if (initialPrompt.isNotEmpty()) {
            incoming?.removeExtra(EXTRA_INITIAL_PROMPT)
            AiStudioBridge().sendStudioMessage(initialPrompt, attachLedger = true, attachImage = false, attachDeadlines = true)
        }
    }

    override fun onResume() {
        super.onResume()
        AnchorA11yService.ownUiResumed = true
        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TelemetryBlackbox.markScreenEnter(this, "ai_coach")
        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ServiceRevivalCoordinator.reviveAllBackgroundMonitors(this, "api_coach")
        WindowOverlayGuard.dismissCapsule()
        pushStateAsync()
    }

    override fun onPause() {
        AnchorA11yService.ownUiResumed = false
        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TelemetryBlackbox.recordScreenExit(this, "ai_coach", "leave")
        WindowOverlayGuard.showOrUpdateCapsule(this)
        super.onPause()
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        bgExec.shutdownNow()
        runCatching { webView.destroy() }
        super.onDestroy()
    }

    private fun pushStateAsync() {
        if (isFinishing || isDestroyed || bgExec.isShutdown) return
        val app = applicationContext ?: this
        bgExec.execute {
            runCatching {
                val db = YumaoDb.get(app)
                val fmt = SimpleDateFormat("HH:mm", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("Asia/Shanghai")
                }
                val widgetsMap = YumaoPrefs.coachWidgetsMap(app)
                val msgs = db.recentChatMessages(36).map { m ->
                    val wList = widgetsMap[m.id].orEmpty()
                    linkedMapOf<String, Any?>(
                        "id" to m.id,
                        "role" to m.role,
                        "content" to m.content,
                        "moodTag" to m.moodTag,
                        "toolBadges" to m.toolBadges,
                        "widgets" to CoachWidgetEngine.toMaps(wList),
                        "timeText" to fmt.format(Date(m.createdAt)),
                    )
                }
                val kpiSnap = YumaoApiAgent.collectLiveKpiSnapshot(app)
                val kpiMap = LinkedHashMap<String, Any?>(kpiSnap.toMap()).apply {
                    put("bankMin", YumaoPrefs.breakBankBalanceMin(app))
                }
                val vaultSyncedCnt = DailyKpiAndVaultEngine.decodeVaultCards(YumaoPrefs.cachedVaultCardsJson(app)).size
                val unreadHighIntel = WechatNotifAggregatorEngine.summarize(
                    WechatNotifAggregatorEngine.decodeList(YumaoPrefs.aggregatedNotifInboxJson(app)),
                ).unreadHighCount
                val key = YumaoPrefs.apiKey(app)
                val vKey = YumaoPrefs.apiVisionApiKey(app)
                val baseUrlNow = YumaoPrefs.apiBaseUrl(app)
                val tsCfg = YumaoPrefs.tailscaleBridgeConfig(app)
                val pcHostNow = TailscaleBridgeProtocol.normalizeHost(tsCfg.host)
                val freshImg = ScreenshotHandoffHelper.queryLatestFreshImage(app) != null
                val payload = linkedMapOf<String, Any?>(
                    "configured" to key.isNotBlank(),
                    "keyMask" to TelemetryBlackboxEngine.maskToken(key),
                    "baseUrl" to baseUrlNow,
                    "isPcRelay" to ApiProviderPresets.isPcRelayBaseUrl(baseUrlNow, pcHostNow),
                    "pcHost" to pcHostNow,
                    "pcBridgeReady" to (pcHostNow.isNotEmpty() && tsCfg.authToken.isNotBlank()),
                    "model" to YumaoPrefs.apiModel(app),
                    "fallbackModel" to YumaoPrefs.apiFallbackModel(app),
                    "visionBaseUrl" to YumaoPrefs.apiVisionBaseUrl(app),
                    "visionKeyMask" to if (vKey.isNotBlank()) TelemetryBlackboxEngine.maskToken(vKey) else "",
                    "visionModel" to YumaoPrefs.apiVisionModel(app),
                    "temperature" to YumaoPrefs.apiTemperature(app),
                    "maxContextMsgs" to YumaoPrefs.apiMaxContextMsgs(app),
                    "probeOk" to (YumaoApiAgent.lastApiProbeLatencyMs != null),
                    "probeNote" to YumaoApiAgent.lastApiProbeNote,
                    "sending" to sending,
                    "freshImageAvailable" to freshImg,
                    "dailyKpi" to kpiMap,
                    "vaultSyncedCount" to vaultSyncedCnt,
                    "unreadHighIntelCount" to unreadHighIntel,
                    "triage" to YumaoApiAgent.buildLiveContextTriage(app).toMap(),
                    "fetchedModels" to fetchedModels,
                    "presets" to ApiProviderPresets.PRESETS.map { p ->
                        linkedMapOf(
                            "id" to p.id,
                            "name" to p.name,
                            "baseUrl" to p.baseUrl,
                            "defaultModel" to p.defaultModel,
                        )
                    },
                    "skills" to GeminiSkillKind.entries.map { sk ->
                        linkedMapOf(
                            "code" to sk.code,
                            "title" to sk.title,
                            "badge" to sk.badge,
                            "summary" to sk.summary,
                        )
                    },
                    "messages" to msgs,
                )
                val json = AnchorJson.encode(payload)
                main.post {
                    if (webReady && !isDestroyed) {
                        webView.evaluateJavascript("window.renderStudioState($json)", null)
                    }
                }
            }
        }
    }

    private inner class AiStudioBridge {
        @JavascriptInterface
        fun goBack() {
            main.post { finish() }
        }

        @JavascriptInterface
        fun sendStudioMessage(
            rawText: String,
            attachLedger: Boolean,
            attachImage: Boolean,
            attachDeadlines: Boolean,
        ) {
            if (sending) return
            val clean = rawText.trim()
            if (clean.isEmpty()) return
            val app = applicationContext ?: this@ApiCoachActivity
            sending = true
            pushStateAsync()
            bgExec.execute {
                val sb = StringBuilder(clean)
                if (attachLedger) {
                    val today = YumaoDb.todayKey()
                    val summary = UsageStatsCollector.collectRecentDaysSync(app, daysBack = 0)
                        ?: YumaoDb.get(app).summarizeDays(3).firstOrNull { it.day == today }
                    if (summary != null) {
                        sb.append("\n\n[附带今日真实用时] ").append(summary.toBriefLine())
                    }
                }
                if (attachDeadlines) {
                    val urgent = YumaoDb.get(app).listOpenRealTasks(5)
                    if (urgent.isNotEmpty()) {
                        sb.append("\n\n[附带 72h 现实死线]")
                        urgent.forEach { rt ->
                            sb.append("\n- [").append(rt.dueLabel).append("] ").append(rt.title)
                                .append("（首步：").append(rt.firstStep).append("）")
                        }
                    }
                }
                if (attachImage) {
                    val proof = ScreenshotHandoffHelper.queryLatestFreshImage(app)
                    val b64 = YumaoApiAgent.encodeUriToJpegBase64(app, proof?.uri)
                    if (proof != null && !b64.isNullOrBlank()) {
                        val (vOk, vRaw, _) = YumaoApiAgent.callDeepSeekJson(
                            app = app,
                            systemStaticPrompt = "用一句话客观提取这张学习/题干照片里的核心文字、页码或卡点，仅输出 JSON {\"visionNote\":\"...\"}",
                            userText = "请读取图片要点，供下一轮参谋对话直接使用",
                            imageBase64Jpeg = b64,
                            maxTokens = 180,
                            readTimeoutMs = 8_000,
                        )
                        val note = if (vOk) {
                            val parsed = runCatching { AnchorJson.parse(vRaw) as? Map<*, *> }.getOrNull()
                            (parsed?.get("visionNote") as? String).orEmpty().ifBlank { vRaw.take(120) }
                        } else {
                            "已附最新书桌/题图文件(${proof.displayName.ifBlank { "screenshot" }})"
                        }
                        sb.append("\n\n[附带最新截图视觉线索] ").append(note)
                    }
                }
                YumaoApiAgent.sendUserMessage(app, sb.toString()) { ok, note ->
                    sending = false
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TelemetryBlackbox.recordTrace(
                        app,
                        "ai_coach",
                        if (ok) "reply_ok" else "reply_fail",
                        note.take(45),
                    )
                    pushStateAsync()
                }
            }
        }

        @JavascriptInterface
        fun saveAndTestApi(baseUrl: String, apiKey: String, model: String) {
            val app = applicationContext ?: this@ApiCoachActivity
            val cfg = YumaoPrefs.tailscaleBridgeConfig(app)
            val pcHost = TailscaleBridgeProtocol.normalizeHost(cfg.host)
            val isRelay = ApiProviderPresets.isPcRelayBaseUrl(baseUrl, pcHost)
            val trimmedInputKey = apiKey.trim()
            val effectiveKey = when {
                isRelay && cfg.authToken.trim().isNotEmpty() -> cfg.authToken.trim()
                trimmedInputKey.isNotEmpty() -> trimmedInputKey
                else -> YumaoPrefs.apiKey(app)
            }
            YumaoPrefs.saveApiConfig(app, baseUrl, effectiveKey, model)
            pushStateAsync()
            // If user pasted an Agent2API Gateway Key directly while using PC /api/ai, auto-sync it to PC /api/ai/config first
            if (isRelay && trimmedInputKey.isNotEmpty() && trimmedInputKey != cfg.authToken.trim() && pcHost.isNotEmpty() && cfg.authToken.trim().isNotEmpty()) {
                bgExec.execute {
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TailscaleBridgeClient.postBridgeJsonSync(
                        context = app,
                        path = "/api/ai/config",
                        payload = mapOf("agent2api_api_key" to trimmedInputKey, "primary_mode" to "agent2api"),
                        connectTimeoutMs = 6_000,
                        readTimeoutMs = 8_000,
                    )
                    YumaoApiAgent.testApiConnectionAsync(app) { _, _, detail ->
                        main.post {
                            Toast.makeText(this@ApiCoachActivity, "已自动同步网关 Key 并测活：$detail", Toast.LENGTH_LONG).show()
                            pushStateAsync()
                        }
                    }
                }
                return
            }
            YumaoApiAgent.testApiConnectionAsync(app) { ok, _, detail ->
                val hint = if (!ok && (detail.contains("401") || detail.contains("model_api_key_required"))) {
                    "401 鉴权失败：若是电脑中枢请在上方补填网关 Key；若用直连请切换「直连第三方 API」填入有效 sk- Key"
                } else detail
                main.post {
                    Toast.makeText(this@ApiCoachActivity, hint, Toast.LENGTH_LONG).show()
                    pushStateAsync()
                }
            }
        }

        @JavascriptInterface
        fun savePcAgent2ApiGatewayKey(gatewayKey: String) {
            val app = applicationContext ?: this@ApiCoachActivity
            val cleanGwKey = gatewayKey.trim()
            if (cleanGwKey.isEmpty()) {
                main.post { Toast.makeText(this@ApiCoachActivity, "请先粘贴电脑 Agent2API「网关 Key」页生成的密钥", Toast.LENGTH_SHORT).show() }
                return
            }
            val cfg = YumaoPrefs.tailscaleBridgeConfig(app)
            val host = TailscaleBridgeProtocol.normalizeHost(cfg.host)
            val tok = cfg.authToken.trim()
            if (host.isEmpty() || tok.isEmpty()) {
                main.post { Toast.makeText(this@ApiCoachActivity, "请先在首页「配中枢」完成电脑配对", Toast.LENGTH_LONG).show() }
                return
            }
            bgExec.execute {
                val res = io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TailscaleBridgeClient.postBridgeJsonSync(
                    context = app,
                    path = "/api/ai/config",
                    payload = mapOf("agent2api_api_key" to cleanGwKey, "primary_mode" to "agent2api"),
                    connectTimeoutMs = 8_000,
                    readTimeoutMs = 10_000,
                )
                main.post {
                    if (res.first in 200..299) {
                        Toast.makeText(this@ApiCoachActivity, "✓ 已写入电脑 Agent2API 网关 Key，正切换测活…", Toast.LENGTH_SHORT).show()
                        applyPcAgent2ApiRelayPreset()
                    } else {
                        Toast.makeText(this@ApiCoachActivity, "写入电脑网关 Key 失败 (${res.first})：${res.second.take(100)}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }

        @JavascriptInterface
        fun saveFallbackModel(model: String) {
            val app = applicationContext ?: this@ApiCoachActivity
            YumaoPrefs.setApiFallbackModel(app, model)
            main.post {
                val clean = model.trim()
                Toast.makeText(
                    this@ApiCoachActivity,
                    if (clean.isNotEmpty()) "✓ 备用模型已设为：$clean" else "已清空备用模型",
                    Toast.LENGTH_SHORT,
                ).show()
                pushStateAsync()
            }
        }

        @JavascriptInterface
        fun openQuizStudioPage() {
            main.post {
                startActivity(Intent(this@ApiCoachActivity, QuizStudioActivity::class.java))
            }
        }

        @JavascriptInterface
        fun launchLive6DScreenCoachFromCoach() {
            val app = applicationContext ?: this@ApiCoachActivity
            val db = YumaoDb.get(app)
            val topSlice = runCatching {
                db.listTodaySlices().firstOrNull { it.status != "done" }?.title.orEmpty()
            }.getOrDefault("")
            val anchor = topSlice.ifBlank { YumaoPrefs.pinnedFocusAnchor12(app) }.ifBlank { "今天主线首槽" }
            val prompt = GeminiSkillFirmware.buildSkillPrompt(
                kind = GeminiSkillKind.LIVE_6D_SCREEN_COACH,
                focusAnchor12 = anchor,
                studyMinToday = runCatching { db.summarizeDays(1).firstOrNull()?.studyMin ?: 0 }.getOrDefault(0),
                openSlicesCount = runCatching { db.listTodaySlices().count { it.status != "done" } }.getOrDefault(0),
                urgentRealTaskTitle = runCatching { db.listOpenRealTasks(1).firstOrNull()?.title.orEmpty() }.getOrDefault(""),
            )
            main.post {
                YumaoPrefs.armTextBriefGraceWindow(app, 60)
                YumaoPrefs.armConnectingProtectWindow(app, 30)
                val (_, msg) = ScreenshotHandoffHelper.sendToGeminiMultimodal(app, prompt, null)
                Toast.makeText(this@ApiCoachActivity, "$msg（收到“已就位”后再开 Live 共享屏幕）", Toast.LENGTH_LONG).show()
            }
        }

        @JavascriptInterface
        fun copyMarkdownCard(rawText: String) {
            val app = applicationContext ?: this@ApiCoachActivity
            val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("Asia/Shanghai")
            }.format(Date())
            val body = rawText.trim()
            if (body.isEmpty()) return
            val md = buildString {
                appendLine("---")
                appendLine("title: \"$dateStr · 语锚参谋沉淀卡\"")
                appendLine("status: pending_overseer")
                appendLine("created: \"$dateStr\"")
                appendLine("tags: [yumao-coach, live-summary]")
                appendLine("---")
                appendLine()
                appendLine(body)
            }
            main.post {
                runCatching {
                    val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("语锚MD卡片", md))
                }
                Toast.makeText(this@ApiCoachActivity, "✓ 已复制 Markdown 知识卡片（可直接粘入 Obsidian 待审区）", Toast.LENGTH_SHORT).show()
            }
        }

        @JavascriptInterface
        fun applyPcAgent2ApiRelayPreset() {
            val app = applicationContext ?: this@ApiCoachActivity
            val cfg = YumaoPrefs.tailscaleBridgeConfig(app)
            val host = TailscaleBridgeProtocol.normalizeHost(cfg.host)
            val tok = cfg.authToken.trim()
            if (host.isEmpty() || tok.isEmpty()) {
                main.post {
                    Toast.makeText(this@ApiCoachActivity, "请先在主台「配中枢」粘贴配对三元组（主机与Token）", Toast.LENGTH_LONG).show()
                }
                return
            }
            val relayBase = TailscaleBridgeProtocol.aiRelayBaseUrl(cfg)
            YumaoPrefs.saveApiConfig(app, relayBase, tok, "deepseek-v4.1-flash")
            YumaoPrefs.setApiFallbackModel(app, "glm-5.3-flash")
            pushStateAsync()
            YumaoApiAgent.fetchModelsAsync(app, relayBase, tok) { ok, list, _ ->
                if (ok && list.isNotEmpty()) {
                    fetchedModels = list
                    val json = AnchorJson.encode(list)
                    main.post {
                        if (webReady && !isDestroyed) {
                            webView.evaluateJavascript("window.onModelsFetched($json)", null)
                        }
                    }
                }
                YumaoApiAgent.testApiConnectionAsync(app) { _, _, detail ->
                    main.post {
                        Toast.makeText(this@ApiCoachActivity, "已接电脑 Agent2API 熔断网关 ($detail)", Toast.LENGTH_LONG).show()
                        pushStateAsync()
                    }
                }
            }
        }

        @JavascriptInterface
        fun saveVisionConfig(baseUrl: String, apiKey: String, model: String) {
            val app = applicationContext ?: this@ApiCoachActivity
            YumaoPrefs.setApiVisionBaseUrl(app, baseUrl)
            if (apiKey.trim().isNotEmpty()) {
                YumaoPrefs.setApiVisionApiKey(app, apiKey.trim())
            }
            YumaoPrefs.setApiVisionModel(app, model)
            main.post {
                val hint = if (YumaoPrefs.apiVisionBaseUrl(app).isNotBlank() && YumaoPrefs.apiVisionModel(app).isNotBlank()) {
                    "✓ 视觉专审通道已保存：${YumaoPrefs.apiVisionModel(app)}"
                } else {
                    "已清空视觉专审通道（恢复共用主模型）"
                }
                Toast.makeText(this@ApiCoachActivity, hint, Toast.LENGTH_SHORT).show()
                pushStateAsync()
            }
        }

        @JavascriptInterface
        fun saveModelParams(tempStr: String, maxCtx: Int) {
            val app = applicationContext ?: this@ApiCoachActivity
            val temp = (tempStr.toFloatOrNull() ?: 0.65f).coerceIn(0.0f, 1.5f)
            val ctxLimit = maxCtx.coerceIn(4, 32)
            YumaoPrefs.setApiTemperature(app, temp)
            YumaoPrefs.setApiMaxContextMsgs(app, ctxLimit)
            main.post {
                Toast.makeText(this@ApiCoachActivity, "✓ 模型参数已保存：temp=${"%.2f".format(temp)} · ctx=${ctxLimit}条", Toast.LENGTH_SHORT).show()
                pushStateAsync()
            }
        }

        @JavascriptInterface
        fun fetchModelsNow(baseUrl: String, apiKey: String) {
            val app = applicationContext ?: this@ApiCoachActivity
            val effectiveKey = apiKey.trim().ifBlank { YumaoPrefs.apiKey(app) }
            YumaoApiAgent.fetchModelsAsync(app, baseUrl, effectiveKey) { ok, list, note ->
                main.post {
                    if (ok && list.isNotEmpty()) {
                        fetchedModels = list
                        val json = AnchorJson.encode(list)
                        if (webReady && !isDestroyed) {
                            webView.evaluateJavascript("window.onModelsFetched($json)", null)
                        }
                    }
                    Toast.makeText(this@ApiCoachActivity, note, Toast.LENGTH_SHORT).show()
                }
            }
        }

        @JavascriptInterface
        fun activateMissionTunnelFromAi(channelCode: String, durationMin: Int) {
            val app = applicationContext ?: this@ApiCoachActivity
            val preset = MissionChannelPreset.fromCode(channelCode)
            val now = System.currentTimeMillis()
            if (preset == MissionChannelPreset.OPEN_STUDY) {
                YumaoPrefs.clearActiveMissionTunnel(app)
                main.post {
                    Toast.makeText(this@ApiCoachActivity, "已恢复默认全学习白名单", Toast.LENGTH_SHORT).show()
                }
                return
            }
            val safeMin = durationMin.coerceIn(10, 90)
            YumaoPrefs.setActiveMissionTunnel(app, preset.code, emptyList(), now + safeMin * 60_000L)
            main.post {
                Toast.makeText(this@ApiCoachActivity, "已开启「${preset.label}」${safeMin}m · 仅允许 ${preset.primaryAppName} 等", Toast.LENGTH_LONG).show()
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
        fun convertMessageToSlices(rawContent: String) {
            val app = applicationContext ?: this@ApiCoachActivity
            YumaoApiAgent.parseGeminiReplyToRelaySlicesAsync(app, rawContent) { parsed, note ->
                main.post {
                    var finalNote = note
                    if (parsed.isNotEmpty()) {
                        val nowTs = System.currentTimeMillis()
                        val day = YumaoDb.todayKey(nowTs)
                        val rows = parsed.mapIndexed { idx, p ->
                            PlanSliceRow(
                                id = "sl_ai_${nowTs.toString(36)}_$idx",
                                day = day,
                                title = p.title,
                                durationMin = p.durationMin,
                                workProfileCode = p.profileCode,
                                orderIndex = idx,
                                createdAt = nowTs + idx,
                            )
                        }
                        YumaoDb.get(app).replaceTodaySlices(rows, day)
                        val inferred = MissionAppTunnelEngine.inferChannelFromText(rawContent)
                        if (inferred != MissionChannelPreset.OPEN_STUDY) {
                            YumaoPrefs.setActiveMissionTunnel(app, inferred.code, emptyList(), nowTs + 25 * 60_000L)
                            finalNote = "$note · 已绑定「${inferred.label}」"
                        }
                    }
                    Toast.makeText(this@ApiCoachActivity, finalNote, Toast.LENGTH_LONG).show()
                }
            }
        }

        @JavascriptInterface
        fun saveMessageAsRealTask(rawContent: String) {
            val app = applicationContext ?: this@ApiCoachActivity
            val clean = rawContent.lineSequence().firstOrNull { it.isNotBlank() }?.take(80).orEmpty()
            if (clean.isBlank()) return
            bgExec.execute {
                runCatching { YumaoDb.get(app).addRealWorldTask(rawInput = clean) }
                main.post { Toast.makeText(this@ApiCoachActivity, "✓ 已挂入 72h 现实排雷雷达", Toast.LENGTH_SHORT).show() }
            }
        }

        @JavascriptInterface
        fun saveMessageToObsidian(rawContent: String) {
            val app = applicationContext ?: this@ApiCoachActivity
            bgExec.execute {
                YumaoDb.get(app).saveMemory("ai_studio_note", "AI 参谋工作室沉淀", rawContent.take(1500))
                LifeLedgerExporter.autoExportTodayAsync(app) { status ->
                    main.post { Toast.makeText(this@ApiCoachActivity, "✓ 已存 Obsidian：$status", Toast.LENGTH_SHORT).show() }
                }
            }
        }

        @JavascriptInterface
        fun saveMessageAsMistakeCard(rawContent: String) {
            val app = applicationContext ?: this@ApiCoachActivity
            val clean = rawContent.trim()
            if (clean.length < 10) return
            bgExec.execute {
                val parsed = QuizDocumentParserEngine.parseRawText(clean, "AI参谋错题提炼")
                val cards = if (parsed.questions.isNotEmpty()) {
                    parsed.questions
                } else {
                    QuizDocumentParserEngine.parseMistakeNoteBlocks("错题归纳：$clean", "AI参谋错题提炼")
                }
                if (cards.isNotEmpty()) {
                    YumaoDb.get(app).upsertQuizQuestions("AI参谋错题提炼", cards)
                }
                val count = cards.size
                main.post {
                    Toast.makeText(
                        this@ApiCoachActivity,
                        if (count > 0) "✓ 已生成 $count 张错题卡写入题库工坊" else "未能提取有效错题内容（至少12字）",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }

        @JavascriptInterface
        fun copyText(raw: String) {
            main.post {
                runCatching {
                    (getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                        ?.setPrimaryClip(ClipData.newPlainText("语锚 AI 参谋", raw))
                    Toast.makeText(this@ApiCoachActivity, "已复制到剪贴板", Toast.LENGTH_SHORT).show()
                }
            }
        }

        @JavascriptInterface
        fun launchSkillExternal(code: String) {
            val app = applicationContext ?: this@ApiCoachActivity
            bgExec.execute {
                val db = YumaoDb.get(app)
                val today = YumaoDb.todayKey()
                val usage = db.summarizeDays(3).firstOrNull { it.day == today }
                val openCount = db.listTodaySlices(today).count { it.status != "done" }
                val urgent = db.listOpenRealTasks(1).firstOrNull()?.title.orEmpty()
                val kind = GeminiSkillKind.fromCode(code)
                val prompt = GeminiSkillFirmware.buildSkillPrompt(
                    kind = kind,
                    focusAnchor12 = YumaoPrefs.pinnedFocusAnchor12(app),
                    studyMinToday = usage?.studyMin ?: 0,
                    openSlicesCount = openCount,
                    urgentRealTaskTitle = urgent,
                )
                main.post {
                    YumaoPrefs.armTextBriefGraceWindow(app, 90)
                    GeminiLiveProbe.copyContextAndLaunchGemini(app, extraScenario = prompt)
                    Toast.makeText(this@ApiCoachActivity, "已注入「${kind.badge}」Skill 并唤起 Gemini", Toast.LENGTH_SHORT).show()
                }
            }
        }

        @JavascriptInterface
        fun startVoiceInput() {
            main.post {
                YumaoPrefs.armConnectingProtectWindow(this@ApiCoachActivity, 30)
                AnchorA11yService.armOwnTransitionGrace(3_500L)
                runCatching {
                    @Suppress("DEPRECATION")
                    startActivityForResult(
                        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
                            putExtra(RecognizerIntent.EXTRA_PROMPT, "说出你的问题或思考…")
                        },
                        REQ_SPEECH_STUDIO,
                    )
                }.onFailure {
                    Toast.makeText(this@ApiCoachActivity, "未检测到系统语音识别器，可用豆包输入法语音输入", Toast.LENGTH_SHORT).show()
                }
            }
        }

        @JavascriptInterface
        fun jumpExternalGemini() {
            main.post {
                YumaoPrefs.armTextBriefGraceWindow(this@ApiCoachActivity, 90)
                GeminiLiveProbe.dispatchToGeminiViaRouter(this@ApiCoachActivity, ContextRouterKind.SCHEDULE_DISPATCH)
            }
        }

        @JavascriptInterface
        fun triggerProactiveInterrogation(topic: String) {
            if (sending) return
            val app = applicationContext ?: this@ApiCoachActivity
            sending = true
            pushStateAsync()
            YumaoApiAgent.triggerProactiveInterrogationAsync(app, topic) { _, _ ->
                sending = false
                pushStateAsync()
            }
        }

        @JavascriptInterface
        fun logDailyKpiFromCoach(kind: String, delta: Int, note: String) {
            val app = applicationContext ?: this@ApiCoachActivity
            val safeDelta = delta.coerceIn(1, 180)
            val toastMsg = when (kind.trim().lowercase()) {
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
                if (note.isNotBlank()) {
                    YumaoDb.get(app).saveMemory("daily_kpi", "指标记录：$kind+$safeDelta", note.take(160), deltaUnits = safeDelta)
                }
                LifeLedgerExporter.autoExportTodayAsync(app)
                pushStateAsync()
            }
            main.post { Toast.makeText(this@ApiCoachActivity, toastMsg, Toast.LENGTH_SHORT).show() }
        }

        @JavascriptInterface
        fun submitVaultAnswerFromWidget(cardId: String, source: String, question: String, answer: String) {
            val clean = answer.trim()
            if (clean.isEmpty()) {
                main.post { Toast.makeText(this@ApiCoachActivity, "请先写一句具体实答，禁止交白卷", Toast.LENGTH_SHORT).show() }
                return
            }
            val app = applicationContext ?: this@ApiCoachActivity
            val now = System.currentTimeMillis()
            val bucket = MicroPingCheckinEngine.hourBucketKey(now)
            val verdict = MicroPingCheckinEngine.verifyAndCredit(
                MicroPingVerifyInput(
                    rawReply = clean,
                    recentReplies = YumaoPrefs.recentMicroPingReplies(app),
                    hourlyEarnedCount = YumaoPrefs.microPingHourlyEarnedCount(app, bucket),
                    lastEarnedWallMs = YumaoPrefs.lastMicroPingEarnedWallMs(app),
                    nowWallMs = now,
                    fromIntelHandled = false,
                ),
            )
            if (verdict.passed) {
                YumaoPrefs.pushRecentMicroPingReply(app, verdict.normalizedReply)
                YumaoPrefs.setLastProductiveProgressWallMs(app, now)
                if (verdict.earnedMin > 0) {
                    YumaoPrefs.recordMicroPingEarned(app, bucket, verdict.hourlyEarnedAfter, now)
                    YumaoPrefs.addBreakBankMinutes(app, verdict.earnedMin)
                }
                val srcTag = source.ifBlank { cardId }.take(28)
                main.post {
                    if (verdict.earnedMin > 0) {
                        Toast.makeText(this@ApiCoachActivity, "✓ 实答合格 +${verdict.earnedMin}m，已回传参谋追评", Toast.LENGTH_SHORT).show()
                    }
                }
                sendStudioMessage(
                    "[回复知识库质询 · $srcTag] 问题：${question.take(90)}\n我的实答：$clean",
                    attachLedger = false,
                    attachImage = false,
                    attachDeadlines = false,
                )
            } else {
                main.post { Toast.makeText(this@ApiCoachActivity, verdict.reason, Toast.LENGTH_LONG).show() }
            }
        }

        @JavascriptInterface
        fun executeWidgetSliceAction(title: String, durationMin: Int, channelCode: String, startNow: Boolean) {
            val cleanTitle = title.trim().ifBlank { "10m 最小物理重启" }
            val safeMin = durationMin.coerceIn(5, 60)
            val app = applicationContext ?: this@ApiCoachActivity
            val now = System.currentTimeMillis()
            val today = YumaoDb.todayKey(now)
            val preset = MissionChannelPreset.fromCode(channelCode)
            bgExec.execute {
                val db = YumaoDb.get(app)
                val cur = db.listTodaySlices(today).filter { it.status != "done" }
                val newRow = PlanSliceRow(
                    id = "sl_w_${now.toString(36)}",
                    day = today,
                    title = cleanTitle.take(48),
                    durationMin = safeMin,
                    workProfileCode = WorkProfile.GENERAL_STUDY.code,
                    status = "open",
                    orderIndex = 0,
                    createdAt = now,
                )
                val updated = listOf(newRow) + cur.filter { it.title != newRow.title }
                db.replaceTodaySlices(updated.mapIndexed { idx, r -> r.copy(orderIndex = idx) }, today)
                YumaoPrefs.setPinnedFocusAnchor12(app, cleanTitle.take(12))
                if (preset != MissionChannelPreset.OPEN_STUDY) {
                    YumaoPrefs.setActiveMissionTunnel(app, preset.code, emptyList(), now + safeMin * 60_000L)
                }
                if (startNow) {
                    MicroBlockService.startOrResume(app, safeMin, cleanTitle.take(28))
                }
                main.post {
                    val note = if (startNow) "✓ 已置顶并开启 ${safeMin}m 切片：$cleanTitle" else "✓ 已锁定到今天第 1 槽：$cleanTitle"
                    Toast.makeText(this@ApiCoachActivity, note, Toast.LENGTH_LONG).show()
                }
            }
        }

        @JavascriptInterface
        fun handleIntelFromWidget(itemId: String, action: String) {
            val app = applicationContext ?: this@ApiCoachActivity
            val inbox = WechatNotifAggregatorEngine.decodeList(YumaoPrefs.aggregatedNotifInboxJson(app)).toMutableList()
            val idx = inbox.indexOfFirst { it.id == itemId }
            if (idx < 0) {
                main.post { Toast.makeText(this@ApiCoachActivity, "该消息已清理", Toast.LENGTH_SHORT).show() }
                return
            }
            val item = inbox[idx]
            val now = System.currentTimeMillis()
            val today = YumaoDb.todayKey(now)
            inbox[idx] = item.copy(handled = true)
            YumaoPrefs.setAggregatedNotifInboxJson(app, WechatNotifAggregatorEngine.encodeList(inbox))
            if (action == "to_slice") {
                val sliceTitle = "回${item.appLabel}(${item.sender.take(6)})：${item.body.take(14)}"
                bgExec.execute {
                    val db = YumaoDb.get(app)
                    val cur = db.listTodaySlices(today).filter { it.status != "done" }
                    val row = PlanSliceRow(
                        id = "sl_in_${now.toString(36)}",
                        day = today,
                        title = sliceTitle,
                        durationMin = 10,
                        workProfileCode = WorkProfile.GENERAL_STUDY.code,
                        status = "open",
                        orderIndex = 0,
                        createdAt = now,
                    )
                    db.replaceTodaySlices((listOf(row) + cur).mapIndexed { i, r -> r.copy(orderIndex = i) }, today)
                    pushStateAsync()
                }
                main.post { Toast.makeText(this@ApiCoachActivity, "✓ 已转为 10m 切片：$sliceTitle", Toast.LENGTH_SHORT).show() }
            } else {
                YumaoPrefs.setLastProductiveProgressWallMs(app, now)
                bgExec.execute {
                    YumaoDb.get(app).logDispatchEvent(
                        channel = "coach_intel_done",
                        target = item.sender.take(24),
                        outcome = DispatchOutcome.COMPLETED,
                        bankDeltaMin = 0,
                        verdictText = "在参谋方框标为已处理",
                        nowWallMs = now,
                    )
                    pushStateAsync()
                }
                main.post { Toast.makeText(this@ApiCoachActivity, "✓ 已标记处理：${item.sender}", Toast.LENGTH_SHORT).show() }
            }
        }

        @JavascriptInterface
        fun openPlanningHubFromCoach() {
            main.post { PlanningIntelHubActivity.launch(this@ApiCoachActivity) }
        }

        @JavascriptInterface
        fun escalateDossierToGemini(mode: String, userNote: String) {
            val app = applicationContext ?: this@ApiCoachActivity
            val triage = YumaoApiAgent.buildLiveContextTriage(app, userNote)
            val fullBrief = if (mode == "gemini_live_6d") {
                val db = YumaoDb.get(app)
                val today = YumaoDb.todayKey()
                val openSlices = runCatching { db.listTodaySlices(today).filter { it.status != "done" } }.getOrDefault(emptyList())
                val urgent = runCatching { db.listOpenRealTasks(1).firstOrNull()?.title.orEmpty() }.getOrDefault("")
                val anchor = openSlices.firstOrNull()?.title.orEmpty().ifBlank { YumaoPrefs.pinnedFocusAnchor12(app) }.ifBlank { "今天主线首槽" }
                val skill = GeminiSkillFirmware.buildSkillPrompt(
                    kind = GeminiSkillKind.LIVE_6D_SCREEN_COACH,
                    focusAnchor12 = anchor.take(12),
                    studyMinToday = YumaoApiAgent.collectLiveKpiSnapshot(app).studyMin,
                    openSlicesCount = openSlices.size,
                    urgentRealTaskTitle = urgent,
                )
                "${triage.geminiHandoffDossier}\n\n$skill"
            } else {
                triage.geminiHandoffDossier
            }
            main.post {
                YumaoPrefs.armTextBriefGraceWindow(app, 60)
                YumaoPrefs.armConnectingProtectWindow(app, 30)
                val (_, msg) = ScreenshotHandoffHelper.sendToGeminiMultimodal(app, fullBrief, null)
                Toast.makeText(this@ApiCoachActivity, "$msg（已交接完整态势）", Toast.LENGTH_LONG).show()
            }
        }
    }

    companion object {
        const val EXTRA_MISTAKE_CRITIQUE_PROMPT = "mistake_critique_prompt"
        const val EXTRA_PROACTIVE_INTERROGATE = "proactive_interrogate"
        const val EXTRA_INITIAL_PROMPT = "initial_prompt"
        private const val REQ_SPEECH_STUDIO = 9412
    }
}
