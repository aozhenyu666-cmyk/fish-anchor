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
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.OfflineSeedBank
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryCardKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuarySpotlightCard
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryWheelContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryWheelEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.WindowOverlayGuard
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.GeminiLiveProbe
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.MicroBlockService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.RefreezeAlarmReceiver
import java.util.concurrent.Executors
import kotlin.math.max

/**
 * V16.0.0 「时之轮 · 正向锁机圣殿」专属入口 Activity。
 *
 * 与黑屏硬拦截不同：构建“只允许正向行动与白名单工具”的可视化旋转入场门，
 * 同时作为 S1/S2/S3 强接管防划走兜底终点页（零全屏模糊、全异步状态构建、不卡键盘）。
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
    @Volatile private var seedOffset = System.currentTimeMillis()
    @Volatile private var currentCard: SanctuarySpotlightCard? = null
    @Volatile private var currentQuiz: OfflineSeedBank.SeedQuestion? = null
    @Volatile private var lastPushedHash = 0

    private val tickerRunnable = object : Runnable {
        override fun run() {
            if (isShowing) {
                pushStateAsync(shuffle = false)
                mainHandler.postDelayed(this, 1_500L)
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
    }

    override fun onResume() {
        super.onResume()
        isShowing = true
        AnchorA11yService.sanctuaryResumed = true
        WindowOverlayGuard.dismissGuardLockOverlays()
        mainHandler.removeCallbacks(tickerRunnable)
        mainHandler.post(tickerRunnable)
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

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (mandatoryTakeover && YumaoPrefs.mandatoryTakeoverPending(this)) {
            Toast.makeText(this, "S${max(1, stageLevel)} 强接管未核销：先点 1 下时之轮开跑 10m", Toast.LENGTH_SHORT).show()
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
                val todayKey = YumaoDb.todayKey()
                val slices = db.listTodaySlices(todayKey)
                val doneSlices = slices.count { it.status == "done" }
                val activeSlice = slices.firstOrNull { it.status == "running" } ?: slices.firstOrNull { it.status != "done" }
                val tracks = YumaoPrefs.longHorizonTracks(app)
                val activeTrack = tracks.firstOrNull { it.id == YumaoPrefs.activeHorizonTrackId(app) } ?: tracks.firstOrNull()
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
                        ),
                    )
                    YumaoPrefs.pushRecentSanctuaryCardCode(app, picked.kind.code)
                    currentCard = picked
                    picked
                } else {
                    currentCard!!
                }

                val microEnd = YumaoPrefs.microBlockEndWallMs(app)
                val remSec = if (microEnd > now) ((microEnd - now) / 1000L).toInt() else 0

                val safeApps = buildSafeDockEntries(app)
                val mode = YumaoPrefs.sanctuaryMode(app)
                val payload = mapOf(
                    "focusAnchor12" to anchor12,
                    "sanctuaryMode" to mode.code,
                    "sanctuaryModeLabel" to mode.label,
                    "mandatoryTakeover" to (mandatoryTakeover && YumaoPrefs.mandatoryTakeoverPending(app)),
                    "takeoverReason" to takeoverReason.ifBlank {
                        if (blockedPkg.isNotBlank()) "已从[$blockedPkg]拉回时之轮正面入口，先拨 10m 起手再决定。"
                        else "主动强接管未核销，选 1 个动作立刻开转即可解除。"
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
                    "safeApps" to safeApps,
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
        out.add(mapOf("pkg" to "com.google.android.apps.bard", "label" to "Gemini", "tag" to "外脑"))
        out.add(mapOf("pkg" to app.packageName, "label" to "主驾驶舱", "tag" to "规划"))
        val studyAndSafe = (YumaoPrefs.studyToolPackages(app) + YumaoPrefs.lifeUtilityPackages(app))
            .filter { it != app.packageName && it !in ProtectedAppPolicy.GEMINI_PACKAGES }
            .distinct()
            .take(6)
        for (pkg in studyAndSafe) {
            val label = runCatching {
                val ai = pm.getApplicationInfo(pkg, 0)
                pm.getApplicationLabel(ai).toString()
            }.getOrDefault(pkg.substringAfterLast('.'))
            out.add(
                mapOf(
                    "pkg" to pkg,
                    "label" to label,
                    "tag" to if (pkg in YumaoPrefs.studyToolPackages(app)) "学习" else "工具",
                ),
            )
        }
        if (out.size < 6) {
            out.add(mapOf("pkg" to "com.android.settings", "label" to "系统设置", "tag" to "权限"))
        }
        return out.take(6)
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
            io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoApiAgent.negotiateSanctuaryIcebreakerAsync(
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
        fun shuffleCard() {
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
        fun executeSpotlightAction(kindCode: String, minutes: Int, extraText: String) {
            val app = applicationContext ?: this@FocusSanctuaryActivity
            val cleanMin = minutes.coerceIn(5, 30)
            val anchor = YumaoPrefs.pinnedFocusAnchor12(app).ifBlank { "时之轮启动专注" }
            val now = System.currentTimeMillis()
            bgExec.execute {
                val db = YumaoDb.get(app)
                if (kindCode == SanctuaryCardKind.ONE_THOUGHT_HARVEST.code && extraText.trim().length >= 4) {
                    db.saveMemory(
                        kind = "fragment",
                        title = "时之轮碎碎念 · 立刻转念",
                        content = extraText.trim(),
                    )
                    YumaoPrefs.addBreakBankMinutes(app, 1)
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoApiAgent.triageFragmentToDepartmentAsync(app, extraText.trim())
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
                    outcome = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchOutcome.COMPLETED,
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
                        Toast.makeText(this@FocusSanctuaryActivity, "时之轮已转起 ${cleanMin}m · 状态已核销", Toast.LENGTH_SHORT).show()
                    }
                    lastPushedHash = 0
                    pushStateAsync(shuffle = false)
                }
            }
        }

        @JavascriptInterface
        fun launchSafeApp(pkg: String) {
            mainHandler.post {
                val target = pkg.trim()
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
            mainHandler.post {
                if (mandatoryTakeover && YumaoPrefs.mandatoryTakeoverPending(this@FocusSanctuaryActivity)) {
                    Toast.makeText(this@FocusSanctuaryActivity, "强接管未核销不可直接跳过，先点 1 下时之轮", Toast.LENGTH_SHORT).show()
                    return@post
                }
                YumaoPrefs.setSanctuaryTrialPausedForMinutes(this@FocusSanctuaryActivity, 15)
                Toast.makeText(this@FocusSanctuaryActivity, "试做圣殿已暂停 15 分钟（期满自动恢复）", Toast.LENGTH_SHORT).show()
                finish()
            }
        }

        @JavascriptInterface
        fun returnToCockpit() {
            mainHandler.post {
                if (mandatoryTakeover && YumaoPrefs.mandatoryTakeoverPending(this@FocusSanctuaryActivity)) {
                    Toast.makeText(this@FocusSanctuaryActivity, "强接管未核销：先点 1 下时之轮开跑 10m", Toast.LENGTH_SHORT).show()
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

        fun launchMandatoryTakeover(context: Context, stageLevel: Int, reason: String) {
            val app = context.applicationContext ?: context
            val i = Intent(app, FocusSanctuaryActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(EXTRA_MANDATORY_TAKEOVER, true)
                putExtra(EXTRA_STAGE_LEVEL, stageLevel)
                putExtra(EXTRA_REASON, reason)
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
            }
            runCatching { app.startActivity(i) }
        }

        fun launchLivePullback(context: Context, reason: String, offlineSec: Int) {
            val app = context.applicationContext ?: context
            val i = Intent(app, FocusSanctuaryActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(EXTRA_MANDATORY_TAKEOVER, false)
                putExtra(EXTRA_REASON, "Live 已断线 ${offlineSec}s：$reason（点绿色伴航胶囊或开跑10m纸笔离线哨）")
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
