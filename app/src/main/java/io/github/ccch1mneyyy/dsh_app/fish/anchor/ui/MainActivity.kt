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
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorJson
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AppTierGuardEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BreakBankPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CheckSeverity
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DeskAnchorConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FeaturePushStage
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiBridgeParser
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HardVerificationEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LedgerCategory
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LedgerEntryType
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LifeLedgerModels
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveEscalatorEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SelfCheckReport
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.WindowOverlayGuard
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorGuardianService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorLiveNotifListener
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.EntertainmentFreezeController
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.GeminiLiveProbe
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.LifeLedgerExporter
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.MicroBlockService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.RefreezeAlarmReceiver
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.RuntimeSelfCheckRunner
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ShizukuProbeClient
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.UsageStatsCollector
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoApiAgent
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
    private lateinit var webView: WebView
    private var webReady = false
    private var nfcBindPending: Boolean = false
    private var nfcAdapter: NfcAdapter? = null

    private val telemetryTicker = object : Runnable {
        override fun run() {
            pushStateToWebView()
            main.postDelayed(this, 1_500L)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ClaudeTheme.isDark(this)
        applyPorcelainSystemBars()
        requestNotificationPermissionIfNeeded()

        if (YumaoPrefs.guardianEnabled(this)) {
            AnchorGuardianService.startIfEnabled(this)
        }

        webView = WebView(this).apply {
            setBackgroundColor(Color.parseColor("#EEF1F6"))
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = true
            settings.textZoom = 100
            addJavascriptInterface(YumaoJsBridge(), "YumaoBridge")
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(cm: ConsoleMessage?): Boolean {
                    if (cm?.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                        android.util.Log.e("FishAnchorWeb", "${cm.message()} @${cm.lineNumber()}")
                    }
                    return super.onConsoleMessage(cm)
                }
            }
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    webReady = true
                    pushStateToWebView()
                }
            }
            loadUrl("file:///android_asset/cockpit/index.html")
        }
        setContentView(webView)
        handleIncomingShareIntent(intent)
    }

    private fun applyPorcelainSystemBars() {
        val bg = Color.parseColor("#EEF1F6")
        @Suppress("DEPRECATION")
        window.statusBarColor = bg
        @Suppress("DEPRECATION")
        window.navigationBarColor = bg
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShareIntent(intent)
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

        pushStateToWebView()
        main.removeCallbacks(telemetryTicker)
        main.postDelayed(telemetryTicker, 1_500L)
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

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (this::webView.isInitialized && webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }

    private fun pushStateToWebView() {
        if (!this::webView.isInitialized || !webReady) return
        val json = buildCockpitStateJson()
        val safeArg = AnchorJson.encode(json)
            .replace("\u2028", "\\u2028")
            .replace("\u2029", "\\u2029")
        val js = "window.renderState && window.renderState($safeArg);"
        webView.evaluateJavascript(js, null)
    }

    private fun buildCockpitStateJson(): String {
        val now = System.currentTimeMillis()
        val (hw, eval) = GeminiLiveProbe.resolveLiveEvaluationSync(this, AnchorA11yService.latestFrontPackage, now)
        val liveActive = hw.effectiveMicOrVoice || hw.effectiveScreenShare || hw.effectiveCamera || AnchorA11yService.latestGuidedVisionOverlay
        AnchorA11yService.latestLiveOnline = liveActive
        AnchorA11yService.latestLiveFrameworkState = eval.state
        AnchorA11yService.latestLiveYieldReason = eval.yieldReason

        val db = YumaoDb.get(this)
        val usage = db.summarizeDays(1).firstOrNull()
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

        val frags = db.listMemories(kindFilter = "fragment", limit = 10)
            .filterNot { it.resolved }
            .map { linkedMapOf("title" to it.title, "content" to it.content) }

        val logs = db.listDispatchLogs(limit = 12, days = 1).map { row ->
            val ts = timeFmt.format(Date(row.createdAt))
            linkedMapOf(
                "title" to "${row.channel} · ${row.target}",
                "sub" to "$ts · ${row.outcome.name} · ${row.verdictText.take(80)}",
            )
        }

        val pendingTierUntil = YumaoPrefs.pendingTierCooldownUntilWallMs(this)
        val pendingTierRem = if (pendingTierUntil > now) ((pendingTierUntil - now + 999L) / 1000L).toInt() else 0

        val state = linkedMapOf<String, Any?>(
            "heroScore" to heroScore,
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
            "breakBankMin" to YumaoPrefs.breakBankBalanceMin(this),
            "verificationsDone" to vTotal,
            "verificationsTarget" to 3,
            "strikesIn10m" to strikes,
            "cooldownRemSec" to cdRem,
            "wartimeActive" to YumaoPrefs.isForceStudyOverrideActive(this, now),
            "strictLiveGuard" to YumaoPrefs.strictLiveGuardEnabled(this),
            "liveGraceSec" to YumaoPrefs.liveGateGraceSec(this),
            "enforceOverWeChat" to YumaoPrefs.liveGuardEnforceWeChat(this),
            "enforceOverStudy" to YumaoPrefs.liveGuardEnforceStudy(this),
            "fastTestEnabled" to YumaoPrefs.fastTestEscalationEnabled(this),
            "a11yReady" to AnchorA11yService.isEnabledInSettings(this),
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
            "harvest" to linkedMapOf(
                "hasContent" to hasHarvest,
                "hasOrder" to (harvestOrder != null),
                "charCount" to harvestChars,
                "preview" to harvestRaw,
                "orderSummary" to harvestOrderSummary,
                "capturedAtText" to if (harvestAt > 0L) timeFmt.format(Date(harvestAt)) else "就绪",
            ),
            "fragments" to frags,
            "auditLogs" to logs,
        )
        return AnchorJson.encode(state)
    }

    inner class YumaoJsBridge {
        @JavascriptInterface
        fun requestInitialState() {
            main.post { pushStateToWebView() }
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
        fun addFragment(raw: String) {
            main.post {
                val clean = raw.trim()
                if (clean.isEmpty()) return@post
                YumaoDb.get(this@MainActivity).saveMemory("fragment", clean.take(16), clean)
                YumaoPrefs.addBreakBankMinutes(this@MainActivity, 1)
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
                startActivity(Intent(this, VerificationSubmitActivity::class.java))
            }
            "openBreakWithdraw" -> {
                showQuickBreakWithdrawSheet()
            }
            "drillLiveGate" -> {
                LiveEnforcerGateActivity.launchLiveRequired(
                    this,
                    reason = "真机全屏强门禁演练：关闭 Live 后即由此页死守防偷溜",
                    offlineSec = 6,
                    strikesIn10m = YumaoPrefs.liveManualCloseTimestamps(this).size,
                    cooldownSec = 0,
                )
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
            "openToolHub" -> startActivity(Intent(this, ToolHubActivity::class.java))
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
        val bal = YumaoPrefs.breakBankBalanceMin(this)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        ClaudeTheme.makeBottomSheetDialog(this, "单 App 报备放风金库", "当前可用放风存款：${bal} 分钟") { col, dialog ->
            if (bal < BreakBankPolicy.MIN_WITHDRAW_MIN) {
                col.addView(ClaudeTheme.makeBodyText(this, false, "余额不足 ${BreakBankPolicy.MIN_WITHDRAW_MIN}m，先完成 1 轮 15m 硬件验收或随行伴航即可入账。", 13f))
                return@makeBottomSheetDialog
            }
            val blacklist = YumaoPrefs.blacklistPackages(this)
            if (blacklist.isEmpty()) {
                col.addView(ClaudeTheme.makeBodyText(this, false, "黑名单为空，无需单独解冻。", 13f))
                return@makeBottomSheetDialog
            }
            val spend = minOf(10, bal)
            blacklist.take(12).forEach { pkg ->
                val lbl = resolveAppLabel(pkg)
                col.addView(
                    ClaudeTheme.makeStoneButton(this, false, "支取 ${spend}m 单放行「$lbl」").apply {
                        setOnClickListener {
                            dialog.dismiss()
                            YumaoPrefs.addBreakBankMinutes(this@MainActivity, -spend)
                            EntertainmentFreezeController.grantTimedPassForApp(
                                this@MainActivity, pkg, lbl, spend, "entertainment", "存款单放风",
                            )
                            Toast.makeText(this@MainActivity, "已单放行 $lbl ${spend}m，到点闹钟自动复冻", Toast.LENGTH_LONG).show()
                            pushStateToWebView()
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
            val text = runCatching {
                contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            }.getOrDefault("")
            val res = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LocalQuizImporter.importQuestions(text, "本地文件题库")
            if (res.questions.isNotEmpty()) {
                YumaoDb.get(this).upsertQuizQuestions(res.bankName, res.questions)
                Toast.makeText(this, "已导入 ${res.questions.size} 道题到「${res.bankName}」", Toast.LENGTH_LONG).show()
                pushStateToWebView()
            } else {
                Toast.makeText(this, "未在所选文件中识别到有效选择题", Toast.LENGTH_LONG).show()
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

    private fun showSelfCheckDiagnosticSheet(pingApi: Boolean) {
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        var latestReport: SelfCheckReport? = null
        ClaudeTheme.makeBottomSheetDialog(this, "语锚 v14.0 · 全链路真机自检仪", "自动核查底层状态与 Live 真实硬件信号") { col, dialog ->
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
        private const val REQ_PICK_OBSIDIAN_TREE = 9001
        private const val REQ_PICK_QUIZ_FILE = 9002
    }
}
