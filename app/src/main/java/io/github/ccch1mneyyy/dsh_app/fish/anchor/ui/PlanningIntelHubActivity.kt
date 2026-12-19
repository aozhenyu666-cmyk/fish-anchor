package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.RecognizerIntent
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AggregatedNotifItem
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorJson
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchOutcome
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LongTermContinuityEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MicroPingCheckinEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MicroPingVerifyInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PingPongSchedulerEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PlanSliceRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ScheduleStubCalendarEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.WechatNotifAggregatorEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.WorkProfile
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.WindowOverlayGuard
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorLiveNotifListener
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.LifeLedgerExporter
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.MicroBlockService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.RefreezeAlarmReceiver
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ScreenshotHandoffHelper
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ServiceRevivalCoordinator
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TelemetryBlackbox
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoApiAgent
import java.util.concurrent.Executors

/**
 * Unified Clean Planning & Information Hub (`PlanningIntelHubActivity`):
 * 1) 10-Min Micro-Ping Check-In (+1m Break Bank per valid reply, capped at 6m/hour, silent during Focus & Gemini Live)
 * 2) Information Collector (WeChat / BOSS Zhipin notification aggregation & group/marketing noise filtering)
 * 3) Chief Planning Department (Clean Top-3 slices + one-tap Gemini Live handoff)
 */
class PlanningIntelHubActivity : Activity() {
    private lateinit var webView: WebView
    private val mainHandler = Handler(Looper.getMainLooper())
    private val bgExec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "YumaoPlanningHubBg").apply { isDaemon = true }
    }
    @Volatile private var webReady = false
    @Volatile private var pendingVoiceField = "ping"
    @Volatile private var pingPongState = PingPongSchedulerEngine.startFresh()

    private fun persistPingPongDraft(app: Context, st: PingPongSchedulerEngine.SessionState) {
        val raw = AnchorJson.encode(
            linkedMapOf(
                "beat" to st.beat.name,
                "goalAnchor" to st.goalAnchor,
                "bottleneck" to st.bottleneck,
                "firstSlice" to st.firstSlice,
                "riskFallback" to st.riskFallback,
                "vagueNudgesInBeat" to st.vagueNudgesInBeat,
                "lastCoachNote" to st.lastCoachNote,
                "suggestedSliceMin" to st.suggestedSliceMin,
            ),
        )
        YumaoPrefs.setPingPongDraftJson(app, raw)
    }

    private fun restorePingPongDraft(app: Context): PingPongSchedulerEngine.SessionState {
        val raw = YumaoPrefs.pingPongDraftJson(app)
        if (raw.isBlank()) return PingPongSchedulerEngine.startFresh()
        val m = runCatching { AnchorJson.parse(raw) as? Map<*, *> }.getOrNull() ?: return PingPongSchedulerEngine.startFresh()
        val beatName = (m["beat"] as? String).orEmpty()
        val beat = PingPongSchedulerEngine.Beat.entries.firstOrNull { it.name == beatName }
            ?: PingPongSchedulerEngine.Beat.GOAL_ANCHOR
        return PingPongSchedulerEngine.SessionState(
            beat = beat,
            goalAnchor = (m["goalAnchor"] as? String).orEmpty(),
            bottleneck = (m["bottleneck"] as? String).orEmpty(),
            firstSlice = (m["firstSlice"] as? String).orEmpty(),
            riskFallback = (m["riskFallback"] as? String).orEmpty(),
            vagueNudgesInBeat = (m["vagueNudgesInBeat"] as? Number)?.toInt() ?: 0,
            lastCoachNote = (m["lastCoachNote"] as? String).orEmpty().ifBlank { "已恢复上次未完成的推演草稿，继续当前这一拍。" },
            suggestedSliceMin = ((m["suggestedSliceMin"] as? Number)?.toInt() ?: 15).coerceIn(10, 25),
        )
    }

    private fun computeContinuityBaton(app: Context, nowMs: Long): LongTermContinuityEngine.BatonRecommendation {
        val db = YumaoDb.get(app)
        val today = YumaoDb.todayKey(nowMs)
        val yesterday = YumaoDb.todayKey(nowMs - 86_400_000L)
        val todayOpen = runCatching { db.listTodaySlices(today).firstOrNull { it.status != "done" }?.title.orEmpty() }.getOrDefault("")
        val yestOpen = runCatching { db.listTodaySlices(yesterday).firstOrNull { it.status != "done" }?.title.orEmpty() }.getOrDefault("")
        val urgent = runCatching { db.listOpenRealTasks(5).firstOrNull()?.title.orEmpty() }.getOrDefault("")
        val campRow = runCatching { db.activeCampaign() }.getOrNull()
        val campTitle = campRow?.name.orEmpty().ifBlank { "主线战役" }
        val effectiveYest = yestOpen.ifBlank { campRow?.tomorrowFirstStep.orEmpty() }
        val dayCounts = runCatching { db.countVerifiedSlotsByDay(7) }.getOrDefault(emptyMap())
        val todayVerified = dayCounts[today] ?: 0
        val rolling7d = dayCounts.values.sum()
        var gapDays = 0
        if (todayVerified == 0) {
            gapDays = 7
            for (d in 1..6) {
                val dk = YumaoDb.todayKey(nowMs - d * 86_400_000L)
                if ((dayCounts[dk] ?: 0) > 0) {
                    gapDays = d
                    break
                }
            }
        }
        return LongTermContinuityEngine.computeDailyBaton(
            LongTermContinuityEngine.BatonInput(
                activeCampaignTitle = campTitle,
                yesterdayUnfinishedTitle = effectiveYest,
                todayOpenTopTitle = todayOpen,
                urgentRealTaskTitle = urgent,
                pinnedBreakpoint12 = YumaoPrefs.pinnedFocusAnchor12(app),
                verifiedSlotsToday = todayVerified,
                rolling7dVerifiedSlots = rolling7d,
                daysSinceLastVerified = gapDays,
            ),
        )
    }

    private fun serializePingPong(
        st: PingPongSchedulerEngine.SessionState,
        feedback: String = st.lastCoachNote,
    ): Map<String, Any?> = linkedMapOf(
        "beat" to st.beat.name,
        "beatIndex" to st.beat.index,
        "beatLabel" to st.beat.label,
        "question" to st.beat.question,
        "placeholder" to st.beat.placeholder,
        "goalAnchor" to st.goalAnchor,
        "bottleneck" to st.bottleneck,
        "firstSlice" to st.firstSlice,
        "riskFallback" to st.riskFallback,
        "suggestedSliceMin" to st.suggestedSliceMin,
        "vagueNudgesInBeat" to st.vagueNudgesInBeat,
        "feedback" to feedback,
        "quickChoices" to PingPongSchedulerEngine.quickChoicesFor(st.beat),
        "readySummary" to if (st.beat == PingPongSchedulerEngine.Beat.READY) {
            PingPongSchedulerEngine.buildReadySummary(st)
        } else "",
    )

    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ClaudeTheme.applyEdgeBars(window, dark = false)
        @Suppress("DEPRECATION")
        window.statusBarColor = Color.parseColor("#F6F4EE")

        webView = WebView(this).apply {
            ClaudeTheme.configurePorcelainWebView(this, dark = false, allowFileAccess = false, wideViewport = true)
            addJavascriptInterface(PlanningHubBridge(), "PlanningHubBridge")
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: android.webkit.WebResourceRequest?): Boolean {
                    val u = request?.url?.toString().orEmpty()
                    return !u.startsWith("file:///android_asset/")
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    webReady = true
                }
            }
        }
        setContentView(webView)
        pingPongState = restorePingPongDraft(applicationContext ?: this)
        webView.loadUrl("file:///android_asset/planninghub/index.html")
    }

    override fun onResume() {
        super.onResume()
        AnchorA11yService.ownUiResumed = true
        AnchorA11yService.verificationOrQuizShowing = true
        TelemetryBlackbox.markScreenEnter(this, "planning_hub")
        ServiceRevivalCoordinator.reviveAllBackgroundMonitors(this, "planning_hub")
        WindowOverlayGuard.dismissCapsule()
        if (webReady) {
            val stateJson = buildHubStateJson()
            mainHandler.post {
                webView.evaluateJavascript("window.onHubStateLoaded($stateJson)", null)
            }
        }
    }

    override fun onPause() {
        AnchorA11yService.verificationOrQuizShowing = false
        AnchorA11yService.ownUiResumed = false
        TelemetryBlackbox.recordScreenExit(this, "planning_hub", "paused")
        super.onPause()
    }

    override fun onDestroy() {
        AnchorA11yService.verificationOrQuizShowing = false
        mainHandler.removeCallbacksAndMessages(null)
        bgExec.shutdownNow()
        runCatching { webView.destroy() }
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_VOICE_HUB && resultCode == RESULT_OK) {
            val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty().trim()
            if (spoken.isNotEmpty() && webReady) {
                val fJson = AnchorJson.encode(pendingVoiceField)
                val tJson = AnchorJson.encode(spoken)
                mainHandler.post {
                    webView.evaluateJavascript("window.onHubVoiceResult($fJson, $tJson)", null)
                }
            }
        }
    }

    private fun serializeItems(items: List<AggregatedNotifItem>): List<Map<String, Any?>> =
        items.map {
            mapOf(
                "id" to it.id,
                "pkg" to it.pkg,
                "appLabel" to it.appLabel,
                "sender" to it.sender,
                "body" to it.body,
                "priority" to it.priority.code,
                "matchReason" to it.matchReason,
                "count" to it.count,
                "handled" to it.handled,
            )
        }

    private fun buildCalendarMonthPayload(
        app: Context,
        year: Int,
        month: Int,
        selectedDay: String,
    ): ScheduleStubCalendarEngine.CalendarMonthPayload {
        val db = YumaoDb.get(app)
        val now = System.currentTimeMillis()
        val today = YumaoDb.todayKey(now)
        val calNow = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = now }
        val safeYear = if (year in 2020..2099) year else calNow.get(java.util.Calendar.YEAR)
        val safeMonth = if (month in 1..12) month else (calNow.get(java.util.Calendar.MONTH) + 1)
        val safeSelected = if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(selectedDay)) selectedDay else today
        val summaries = runCatching { db.summarizeDays(45) }.getOrDefault(emptyList())
        val verifiedMap = runCatching { db.countVerifiedSlotsByDay(90) }.getOrDefault(emptyMap())
        val weekDone = runCatching { db.countRecentVerifiedSlots(7) }.getOrDefault(0)
        val daySlices = runCatching { db.listPlanSlices(safeSelected) }.getOrDefault(emptyList())
        val dayVerifications = runCatching { db.listVerificationUnits(35, 120) }.getOrDefault(emptyList())
        val dayLedger = runCatching { db.listLifeLedgerByPrefix(safeSelected) }.getOrDefault(emptyList())
        val dayApps = runCatching { db.listDayAppUsage(safeSelected) }.getOrDefault(emptyList())
        val realTasks = runCatching { db.listOpenRealTasks(12) }.getOrDefault(emptyList())
        val recurring = runCatching { db.listCustomTaskSources(true) }.getOrDefault(emptyList())
        return ScheduleStubCalendarEngine.buildMonthPayload(
            year = safeYear,
            month = safeMonth,
            todayKey = today,
            selectedDayKey = safeSelected,
            dailySummaries = summaries,
            verifiedSlotsByDay = verifiedMap,
            selectedDaySlices = daySlices,
            selectedDayVerifications = dayVerifications,
            selectedDayLedger = dayLedger,
            selectedDayApps = dayApps,
            openRealTasks = realTasks,
            recurringTasks = recurring,
            breakBankMin = YumaoPrefs.breakBankBalanceMin(app),
            weekDoneSlots = weekDone,
        )
    }

    private fun buildHubStateJson(): String {
        val app = applicationContext ?: this
        val now = System.currentTimeMillis()
        val today = YumaoDb.todayKey(now)
        val calNow = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = now }
        val bucket = MicroPingCheckinEngine.hourBucketKey(now)
        val inbox = WechatNotifAggregatorEngine.decodeList(YumaoPrefs.aggregatedNotifInboxJson(app))
        val summary = WechatNotifAggregatorEngine.summarize(inbox)
        val slices = runCatching {
            YumaoDb.get(app).listTodaySlices(today).filter { it.status != "done" }.take(5)
        }.getOrDefault(emptyList())

        return AnchorJson.encode(
            linkedMapOf<String, Any?>(
                "bankMin" to YumaoPrefs.breakBankBalanceMin(app),
                "hourlyEarned" to YumaoPrefs.microPingHourlyEarnedCount(app, bucket),
                "hourlyCap" to MicroPingCheckinEngine.MAX_EARNED_MIN_PER_HOUR,
                "pingEnabled" to YumaoPrefs.microPing10mEnabled(app),
                "notifListenerConnected" to AnchorLiveNotifListener.isPermissionGranted(app),
                "highItems" to serializeItems(summary.highItems),
                "normalItems" to serializeItems(summary.normalItems),
                "noiseItems" to serializeItems(summary.noiseItems),
                "unreadHighCount" to summary.unreadHighCount,
                "unreadNormalCount" to summary.unreadNormalCount,
                "noiseCount" to summary.noiseCount,
                "vipKeywords" to YumaoPrefs.intelVipKeywords(app).joinToString(", "),
                "dailyKpi" to YumaoApiAgent.collectLiveKpiSnapshot(app).toMap(),
                "slices" to slices.map { s ->
                    mapOf("id" to s.id, "title" to s.title, "durationMin" to s.durationMin)
                },
                "continuity" to computeContinuityBaton(app, now).toMap(),
                "calendar" to buildCalendarMonthPayload(
                    app = app,
                    year = calNow.get(java.util.Calendar.YEAR),
                    month = calNow.get(java.util.Calendar.MONTH) + 1,
                    selectedDay = today,
                ).toMap(),
                "triage" to YumaoApiAgent.buildLiveContextTriage(app).toMap(),
                "readiness" to linkedMapOf(
                    "pcConfigured" to YumaoPrefs.tailscaleBridgeConfig(app).host.isNotBlank(),
                    "aiKeyReady" to YumaoPrefs.apiKey(app).isNotBlank(),
                    "antiUninstallArmed" to YumaoPrefs.antiUninstallEnabled(app),
                    "liveGuardEnabled" to YumaoPrefs.strictLiveGuardEnabled(app),
                ),
            ),
        )
    }

    inner class PlanningHubBridge {
        @JavascriptInterface
        fun loadHubState(): String = buildHubStateJson()

        @JavascriptInterface
        fun submitMicroPing(replyText: String, fromIntelHandled: Boolean): String {
            val app = applicationContext ?: this@PlanningIntelHubActivity
            val now = System.currentTimeMillis()
            val bucket = MicroPingCheckinEngine.hourBucketKey(now)
            val curHourCount = YumaoPrefs.microPingHourlyEarnedCount(app, bucket)
            val verdict = MicroPingCheckinEngine.verifyAndCredit(
                MicroPingVerifyInput(
                    rawReply = replyText,
                    recentReplies = YumaoPrefs.recentMicroPingReplies(app),
                    hourlyEarnedCount = curHourCount,
                    lastEarnedWallMs = YumaoPrefs.lastMicroPingEarnedWallMs(app),
                    nowWallMs = now,
                    fromIntelHandled = fromIntelHandled,
                ),
            )
            if (verdict.passed) {
                YumaoPrefs.pushRecentMicroPingReply(app, verdict.normalizedReply)
                YumaoPrefs.setLastProductiveProgressWallMs(app, now)
                if (verdict.earnedMin > 0) {
                    YumaoPrefs.recordMicroPingEarned(app, bucket, verdict.hourlyEarnedAfter, now)
                    YumaoPrefs.addBreakBankMinutes(app, verdict.earnedMin)
                }
                bgExec.execute {
                    val db = YumaoDb.get(app)
                    db.saveMemory(
                        kind = "micro_ping",
                        title = "10m微步签收 (+${verdict.earnedMin}m)",
                        content = replyText.trim().take(240),
                    )
                    db.logDispatchEvent(
                        channel = "micro_ping_10m",
                        target = replyText.trim().take(40),
                        outcome = DispatchOutcome.COMPLETED,
                        bankDeltaMin = verdict.earnedMin,
                        verdictText = verdict.reason,
                        nowWallMs = now,
                    )
                    LifeLedgerExporter.autoExportTodayAsync(app)
                }
                TelemetryBlackbox.recordTrace(app, "planning_hub", "micro_ping_pass", "+${verdict.earnedMin}m")
            }
            return AnchorJson.encode(
                linkedMapOf<String, Any?>(
                    "passed" to verdict.passed,
                    "earnedMin" to verdict.earnedMin,
                    "reason" to verdict.reason,
                ),
            )
        }

        @JavascriptInterface
        fun toggleMicroPing10m(): String {
            val app = applicationContext ?: this@PlanningIntelHubActivity
            val next = !YumaoPrefs.microPing10mEnabled(app)
            YumaoPrefs.setMicroPing10mEnabled(app, next)
            RefreezeAlarmReceiver.scheduleNextMicroPing10m(app)
            return buildHubStateJson()
        }

        @JavascriptInterface
        fun handleIntelItem(itemId: String, action: String): String {
            val app = applicationContext ?: this@PlanningIntelHubActivity
            val inbox = WechatNotifAggregatorEngine.decodeList(YumaoPrefs.aggregatedNotifInboxJson(app)).toMutableList()
            val idx = inbox.indexOfFirst { it.id == itemId }
            if (idx < 0) {
                return AnchorJson.encode(mapOf("ok" to false, "message" to "消息不存在或已清理"))
            }
            val item = inbox[idx]
            val now = System.currentTimeMillis()
            val today = YumaoDb.todayKey(now)

            when (action) {
                "to_slice" -> {
                    inbox[idx] = item.copy(handled = true)
                    YumaoPrefs.setAggregatedNotifInboxJson(app, WechatNotifAggregatorEngine.encodeList(inbox))
                    val sliceTitle = "处理${item.appLabel}(${item.sender.take(8)})：${item.body.take(18)}"
                    val newRow = PlanSliceRow(
                        id = "intel_${now}",
                        day = today,
                        title = sliceTitle,
                        durationMin = 10,
                        workProfileCode = WorkProfile.GENERAL_STUDY.code,
                        status = "open",
                        orderIndex = 0,
                        createdAt = now,
                    )
                    val db = YumaoDb.get(app)
                    val open = db.listTodaySlices(today).filter { it.status != "done" }
                    val done = db.listTodaySlices(today).filter { it.status == "done" }
                    val combined = (listOf(newRow) + open + done).mapIndexed { i, r -> r.copy(orderIndex = i) }
                    db.replaceTodaySlices(combined, today)
                    YumaoPrefs.setPinnedFocusAnchor12(app, sliceTitle.take(12))
                    return AnchorJson.encode(mapOf("ok" to true, "message" to "已转为今日首位 10m 切片"))
                }
                "mark_done" -> {
                    inbox[idx] = item.copy(handled = true)
                    YumaoPrefs.setAggregatedNotifInboxJson(app, WechatNotifAggregatorEngine.encodeList(inbox))
                    val prefill = "已处理 ${item.sender} 消息：${item.body.take(24)}"
                    return AnchorJson.encode(mapOf("ok" to true, "prefillPing" to prefill))
                }
                "open_app" -> {
                    inbox[idx] = item.copy(handled = true)
                    YumaoPrefs.setAggregatedNotifInboxJson(app, WechatNotifAggregatorEngine.encodeList(inbox))
                    val launch = runCatching { app.packageManager.getLaunchIntentForPackage(item.pkg) }.getOrNull()
                    if (launch != null) {
                        AnchorA11yService.armOwnTransitionGrace(3_500L)
                        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        runCatching { startActivity(launch) }
                    }
                    return AnchorJson.encode(mapOf("ok" to true, "message" to "正在打开 ${item.appLabel}"))
                }
                else -> return AnchorJson.encode(mapOf("ok" to false, "message" to "未知操作"))
            }
        }

        @JavascriptInterface
        fun clearHandledIntel(): String {
            val app = applicationContext ?: this@PlanningIntelHubActivity
            val filtered = WechatNotifAggregatorEngine.decodeList(YumaoPrefs.aggregatedNotifInboxJson(app))
                .filterNot { it.handled }
            YumaoPrefs.setAggregatedNotifInboxJson(app, WechatNotifAggregatorEngine.encodeList(filtered))
            return buildHubStateJson()
        }

        @JavascriptInterface
        fun addQuickFragment(rawText: String): String {
            val app = applicationContext ?: this@PlanningIntelHubActivity
            val clean = rawText.trim()
            if (clean.length >= 3) {
                val db = YumaoDb.get(app)
                db.addRealWorldTask(clean)
                db.saveMemory(kind = "fragment", title = "情报快记", content = clean)
                LifeLedgerExporter.autoExportTodayAsync(app)
            }
            return buildHubStateJson()
        }

        @JavascriptInterface
        fun saveVipKeywords(csv: String): String {
            val app = applicationContext ?: this@PlanningIntelHubActivity
            YumaoPrefs.setIntelVipKeywords(app, csv)
            return buildHubStateJson()
        }

        @JavascriptInterface
        fun addQuickSlice(title: String, minutes: Int): String {
            val app = applicationContext ?: this@PlanningIntelHubActivity
            val now = System.currentTimeMillis()
            val today = YumaoDb.todayKey(now)
            val clean = title.trim()
            if (clean.length >= 3) {
                val db = YumaoDb.get(app)
                val open = db.listTodaySlices(today).filter { it.status != "done" }
                val done = db.listTodaySlices(today).filter { it.status == "done" }
                val row = PlanSliceRow(
                    id = "hub_${now}",
                    day = today,
                    title = clean.take(40),
                    durationMin = minutes.coerceIn(10, 25),
                    status = "open",
                    orderIndex = 0,
                    createdAt = now,
                )
                val combined = (listOf(row) + open + done).mapIndexed { i, r -> r.copy(orderIndex = i) }
                db.replaceTodaySlices(combined, today)
                YumaoPrefs.setPinnedFocusAnchor12(app, clean.take(12))
                LifeLedgerExporter.autoExportTodayAsync(app)
            }
            return buildHubStateJson()
        }

        @JavascriptInterface
        fun promoteSliceTop(sliceId: String): String {
            val app = applicationContext ?: this@PlanningIntelHubActivity
            val today = YumaoDb.todayKey()
            val db = YumaoDb.get(app)
            val open = db.listTodaySlices(today).filter { it.status != "done" }
            val target = open.firstOrNull { it.id == sliceId } ?: return buildHubStateJson()
            val rest = open.filterNot { it.id == sliceId }
            val done = db.listTodaySlices(today).filter { it.status == "done" }
            val combined = (listOf(target) + rest + done).mapIndexed { i, r -> r.copy(orderIndex = i) }
            db.replaceTodaySlices(combined, today)
            YumaoPrefs.setPinnedFocusAnchor12(app, target.title.take(12))
            return buildHubStateJson()
        }

        @JavascriptInterface
        fun shrinkSlice10m(sliceId: String): String {
            val app = applicationContext ?: this@PlanningIntelHubActivity
            val today = YumaoDb.todayKey()
            val db = YumaoDb.get(app)
            val all = db.listTodaySlices(today).map { s ->
                if (s.id == sliceId) s.copy(durationMin = 10) else s
            }
            db.replaceTodaySlices(all, today)
            return buildHubStateJson()
        }

        @JavascriptInterface
        fun startSlice10m(sliceId: String, title: String) {
            val app = applicationContext ?: this@PlanningIntelHubActivity
            mainHandler.post {
                val clean = title.trim().ifBlank { "统筹首槽 10m" }
                YumaoPrefs.setPinnedFocusAnchor12(app, clean.take(12))
                MicroBlockService.startOrResume(this@PlanningIntelHubActivity, 10, clean.take(36))
                Toast.makeText(this@PlanningIntelHubActivity, "已开启 10m 专注（10m 呼叫期间自动静音）", Toast.LENGTH_LONG).show()
                finish()
            }
        }

        @JavascriptInterface
        fun openNotifListenerSettings() {
            mainHandler.post {
                runCatching {
                    startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }.onFailure {
                    RefreezeAlarmReceiver.openAppDetailsSettings(this@PlanningIntelHubActivity)
                }
            }
        }

        @JavascriptInterface
        fun launchLive6DScreenCoach() {
            val app = applicationContext ?: this@PlanningIntelHubActivity
            val db = YumaoDb.get(app)
            val topSlice = runCatching {
                db.listTodaySlices().firstOrNull { it.status != "done" }?.title.orEmpty()
            }.getOrDefault("")
            val anchor = topSlice.ifBlank { YumaoPrefs.pinnedFocusAnchor12(app) }.ifBlank { "今天主线首槽" }
            val prompt = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiSkillFirmware.buildSkillPrompt(
                kind = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiSkillKind.LIVE_6D_SCREEN_COACH,
                focusAnchor12 = anchor,
                studyMinToday = runCatching { db.summarizeDays(1).firstOrNull()?.studyMin ?: 0 }.getOrDefault(0),
                openSlicesCount = runCatching { db.listTodaySlices().count { it.status != "done" } }.getOrDefault(0),
                urgentRealTaskTitle = runCatching { db.listOpenRealTasks(1).firstOrNull()?.title.orEmpty() }.getOrDefault(""),
            )
            mainHandler.post {
                YumaoPrefs.armTextBriefGraceWindow(app, 60)
                YumaoPrefs.armConnectingProtectWindow(app, 30)
                val (_, msg) = ScreenshotHandoffHelper.sendToGeminiMultimodal(app, prompt, null)
                Toast.makeText(this@PlanningIntelHubActivity, "$msg（收到“已就位”后再点开 Live 共享屏幕）", Toast.LENGTH_LONG).show()
                finish()
            }
        }

        @JavascriptInterface
        fun launchGeminiLiveWithHubBrief() {
            val app = applicationContext ?: this@PlanningIntelHubActivity
            val inbox = WechatNotifAggregatorEngine.decodeList(YumaoPrefs.aggregatedNotifInboxJson(app))
            val highLines = inbox.filter { it.priority == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.IntelPriority.HIGH && !it.handled }
                .take(3)
                .joinToString("；") { "${it.appLabel}-${it.sender}:${it.body.take(20)}" }
            val topSlice = YumaoDb.get(app).listTodaySlices().firstOrNull { it.status != "done" }?.title.orEmpty()
            val brief = buildString {
                append("【统筹与情报台 -> Gemini Live 接管】")
                if (topSlice.isNotBlank()) append("当前首槽：$topSlice。")
                if (highLines.isNotBlank()) append("高优消息：$highLines。")
                append("我即将点开 Live 实时处理或直接推进第 1 步，请直接推我开头。")
            }
            mainHandler.post {
                YumaoPrefs.armTextBriefGraceWindow(app, 60)
                YumaoPrefs.armConnectingProtectWindow(app, 30)
                val (_, msg) = ScreenshotHandoffHelper.sendToGeminiMultimodal(app, brief, null)
                Toast.makeText(this@PlanningIntelHubActivity, "$msg（Live 启动后自动静音 10m 呼叫）", Toast.LENGTH_LONG).show()
                finish()
            }
        }

        @JavascriptInterface
        fun startVoiceInput(field: String) {
            pendingVoiceField = field
            mainHandler.post {
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
                    putExtra(RecognizerIntent.EXTRA_PROMPT, "说出刚才完成的 1 件事或处理了哪条消息")
                }
                runCatching {
                    @Suppress("DEPRECATION")
                    startActivityForResult(intent, REQ_VOICE_HUB)
                }.onFailure {
                    Toast.makeText(this@PlanningIntelHubActivity, "请使用输入法语音输入", Toast.LENGTH_SHORT).show()
                }
            }
        }

        @JavascriptInterface
        fun closeHub() {
            mainHandler.post { finish() }
        }

        @JavascriptInterface
        fun logDailyKpi(kind: String, delta: Int): String {
            val app = applicationContext ?: this@PlanningIntelHubActivity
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
            bgExec.execute { LifeLedgerExporter.autoExportTodayAsync(app) }
            mainHandler.post { Toast.makeText(this@PlanningIntelHubActivity, msg, Toast.LENGTH_SHORT).show() }
            return buildHubStateJson()
        }

        @JavascriptInterface
        fun requestAiSmartReplan() {
            val app = applicationContext ?: this@PlanningIntelHubActivity
            YumaoApiAgent.replanTopSlicesWithAiAsync(app) { _, diagnosis, pairs ->
                val now = System.currentTimeMillis()
                val today = YumaoDb.todayKey(now)
                val db = YumaoDb.get(app)
                val done = db.listTodaySlices(today).filter { it.status == "done" }
                val newOpen = pairs.mapIndexed { idx, (title, mins) ->
                    PlanSliceRow(
                        id = "sl_ai_${now.toString(36)}_$idx",
                        day = today,
                        title = title.take(48),
                        durationMin = mins.coerceIn(10, 20),
                        workProfileCode = WorkProfile.GENERAL_STUDY.code,
                        status = "open",
                        orderIndex = idx,
                        createdAt = now + idx,
                    )
                }
                db.replaceTodaySlices(newOpen + done.mapIndexed { i, r -> r.copy(orderIndex = newOpen.size + i) }, today)
                pairs.firstOrNull()?.first?.take(12)?.let { YumaoPrefs.setPinnedFocusAnchor12(app, it) }
                val nextStateJson = buildHubStateJson()
                val diagJson = AnchorJson.encode(diagnosis)
                mainHandler.post {
                    if (webReady && !isDestroyed) {
                        webView.evaluateJavascript("window.onHubAiReplanResult($nextStateJson, $diagJson)", null)
                    }
                }
            }
        }

        @JavascriptInterface
        fun openAiCoachFromHub(proactiveInterrogate: Boolean, initialPrompt: String) {
            AnchorA11yService.armOwnTransitionGrace(2_500L)
            mainHandler.post {
                startActivity(
                    Intent(this@PlanningIntelHubActivity, ApiCoachActivity::class.java).apply {
                        if (proactiveInterrogate) putExtra(ApiCoachActivity.EXTRA_PROACTIVE_INTERROGATE, true)
                        if (initialPrompt.isNotBlank()) putExtra(ApiCoachActivity.EXTRA_INITIAL_PROMPT, initialPrompt.trim().take(240))
                    },
                )
            }
        }

        @JavascriptInterface
        fun pingPongGetState(): String = AnchorJson.encode(serializePingPong(pingPongState))

        @JavascriptInterface
        fun pingPongSubmit(rawInput: String): String {
            val res = PingPongSchedulerEngine.advance(pingPongState, rawInput)
            pingPongState = res.nextState
            persistPingPongDraft(applicationContext ?: this@PlanningIntelHubActivity, pingPongState)
            return AnchorJson.encode(
                serializePingPong(pingPongState, res.feedback).toMutableMap().apply {
                    put("acceptedBeat", res.acceptedBeat)
                },
            )
        }

        @JavascriptInterface
        fun pingPongStepBack(): String {
            pingPongState = PingPongSchedulerEngine.stepBack(pingPongState)
            persistPingPongDraft(applicationContext ?: this@PlanningIntelHubActivity, pingPongState)
            return AnchorJson.encode(serializePingPong(pingPongState))
        }

        @JavascriptInterface
        fun pingPongReset(): String {
            pingPongState = PingPongSchedulerEngine.startFresh()
            YumaoPrefs.setPingPongDraftJson(applicationContext ?: this@PlanningIntelHubActivity, "")
            return AnchorJson.encode(serializePingPong(pingPongState))
        }

        @JavascriptInterface
        fun startContinuityBaton(): String {
            val app = applicationContext ?: this@PlanningIntelHubActivity
            val now = System.currentTimeMillis()
            val today = YumaoDb.todayKey(now)
            val baton = computeContinuityBaton(app, now)
            val db = YumaoDb.get(app)
            if (baton.shouldAutoSeedTodayQueue) {
                val existing = db.listTodaySlices(today)
                val row = PlanSliceRow(
                    id = "sl_baton_${now.toString(36)}",
                    day = today,
                    title = baton.batonTitle.take(48),
                    durationMin = baton.durationMin.coerceIn(10, 20),
                    workProfileCode = WorkProfile.GENERAL_STUDY.code,
                    status = "open",
                    orderIndex = 0,
                    createdAt = now,
                )
                db.replaceTodaySlices(listOf(row) + existing.mapIndexed { i, r -> r.copy(orderIndex = i + 1) }, today)
            }
            YumaoPrefs.setPinnedFocusAnchor12(app, baton.batonTitle.take(12))
            mainHandler.post {
                MicroBlockService.startOrResume(app, baton.durationMin, baton.batonTitle)
                Toast.makeText(this@PlanningIntelHubActivity, "已接棒开跑 ${baton.durationMin}m：${baton.batonTitle}", Toast.LENGTH_SHORT).show()
                finish()
            }
            return AnchorJson.encode(mapOf("ok" to true))
        }

        @JavascriptInterface
        fun pingPongCommitToSlice(startNow: Boolean): String {
            val st = pingPongState
            if (st.beat != PingPongSchedulerEngine.Beat.READY) {
                return AnchorJson.encode(mapOf("ok" to false, "message" to "请先完成第 1–4 拍推演"))
            }
            val app = applicationContext ?: this@PlanningIntelHubActivity
            val now = System.currentTimeMillis()
            val today = YumaoDb.todayKey(now)
            val title = st.firstSlice.trim().take(48).ifBlank { st.goalAnchor.trim().take(48) }
            val dur = st.suggestedSliceMin.coerceIn(10, 25)
            val db = YumaoDb.get(app)
            val existing = db.listTodaySlices(today)
            val row = PlanSliceRow(
                id = "sl_pp_${now.toString(36)}",
                day = today,
                title = title,
                durationMin = dur,
                workProfileCode = WorkProfile.GENERAL_STUDY.code,
                status = "open",
                orderIndex = 0,
                createdAt = now,
            )
            val reordered = listOf(row) + existing.mapIndexed { idx, r -> r.copy(orderIndex = idx + 1) }
            db.replaceTodaySlices(reordered, today)
            db.saveMemory(
                kind = "ping_pong_plan",
                title = "🏓 乒乓推演 · ${st.goalAnchor.take(24)}",
                content = PingPongSchedulerEngine.buildReadySummary(st),
            )
            YumaoPrefs.setPinnedFocusAnchor12(app, title.take(12))
            pingPongState = PingPongSchedulerEngine.startFresh()
            YumaoPrefs.setPingPongDraftJson(app, "")
            if (startNow) {
                mainHandler.post {
                    MicroBlockService.startOrResume(app, dur, title)
                    Toast.makeText(this@PlanningIntelHubActivity, "已写入首槽并启动 ${dur}m 专注：$title", Toast.LENGTH_SHORT).show()
                    finish()
                }
            } else {
                mainHandler.post {
                    Toast.makeText(this@PlanningIntelHubActivity, "已写入今日首槽（${dur}m）", Toast.LENGTH_SHORT).show()
                }
            }
            return AnchorJson.encode(
                mapOf(
                    "ok" to true,
                    "message" to "已落盘今日首槽（${dur}m）",
                    "hubState" to buildHubStateJson(),
                    "pingPong" to serializePingPong(pingPongState),
                ),
            )
        }

        @JavascriptInterface
        fun pingPongLaunchLive() {
            val st = pingPongState
            val brief = if (st.goalAnchor.isNotBlank() || st.firstSlice.isNotBlank()) {
                PingPongSchedulerEngine.buildLiveHandoffBrief(st)
            } else {
                "【长期事务乒乓推演】我现在有一件事卡住了，请一次只问我 1 个问题（定靶心→揪卡点→压 15m 首步→防断线），别写长文。"
            }
            val app = applicationContext ?: this@PlanningIntelHubActivity
            mainHandler.post {
                YumaoPrefs.armTextBriefGraceWindow(app, 60)
                YumaoPrefs.armConnectingProtectWindow(app, 30)
                val (_, msg) = ScreenshotHandoffHelper.sendToGeminiMultimodal(app, brief, null)
                Toast.makeText(this@PlanningIntelHubActivity, msg, Toast.LENGTH_LONG).show()
                finish()
            }
        }

        @JavascriptInterface
        fun loadCalendarMonth(year: Int, month: Int, selectedDay: String): String {
            val app = applicationContext ?: this@PlanningIntelHubActivity
            return AnchorJson.encode(buildCalendarMonthPayload(app, year, month, selectedDay).toMap())
        }

        @JavascriptInterface
        fun loadContextTriage(userNote: String): String {
            val app = applicationContext ?: this@PlanningIntelHubActivity
            return AnchorJson.encode(YumaoApiAgent.buildLiveContextTriage(app, userNote).toMap())
        }

        @JavascriptInterface
        fun requestAiTriageAdvice(userNote: String) {
            val app = applicationContext ?: this@PlanningIntelHubActivity
            YumaoApiAgent.refineContextTriageWithAiAsync(app, userNote) { ok, advice, shouldEscalate ->
                val textJson = AnchorJson.encode(advice)
                mainHandler.post {
                    if (webReady && !isDestroyed) {
                        webView.evaluateJavascript(
                            "window.onHubTriageAiResult($ok, $textJson, $shouldEscalate)",
                            null,
                        )
                    }
                }
            }
        }

        @JavascriptInterface
        fun escalateTriageToGemini(mode: String, userNote: String): String {
            val app = applicationContext ?: this@PlanningIntelHubActivity
            val triage = YumaoApiAgent.buildLiveContextTriage(app, userNote)
            val fullBrief = if (mode == "gemini_live_6d") {
                val db = YumaoDb.get(app)
                val today = YumaoDb.todayKey()
                val openSlices = runCatching { db.listTodaySlices(today).filter { it.status != "done" } }.getOrDefault(emptyList())
                val urgent = runCatching { db.listOpenRealTasks(1).firstOrNull()?.title.orEmpty() }.getOrDefault("")
                val anchor = openSlices.firstOrNull()?.title.orEmpty().ifBlank { YumaoPrefs.pinnedFocusAnchor12(app) }.ifBlank { "今天主线首槽" }
                val skill = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiSkillFirmware.buildSkillPrompt(
                    kind = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiSkillKind.LIVE_6D_SCREEN_COACH,
                    focusAnchor12 = anchor.take(12),
                    studyMinToday = YumaoApiAgent.collectLiveKpiSnapshot(app).studyMin,
                    openSlicesCount = openSlices.size,
                    urgentRealTaskTitle = urgent,
                )
                "${triage.geminiHandoffDossier}\n\n$skill"
            } else {
                triage.geminiHandoffDossier
            }
            TelemetryBlackbox.recordEvent(app, "triage_escalate_${mode.take(20)}")
            mainHandler.post {
                YumaoPrefs.armTextBriefGraceWindow(app, 60)
                YumaoPrefs.armConnectingProtectWindow(app, 30)
                val (_, msg) = ScreenshotHandoffHelper.sendToGeminiMultimodal(app, fullBrief, null)
                Toast.makeText(
                    this@PlanningIntelHubActivity,
                    "$msg（已打包实据与盲区档案）",
                    Toast.LENGTH_LONG,
                ).show()
            }
            return AnchorJson.encode(mapOf("ok" to true, "mode" to mode))
        }
    }

    companion object {
        const val EXTRA_FROM_PING_ALARM = "extra_from_ping_alarm"
        private const val REQ_VOICE_HUB = 8921

        fun launch(context: Context) {
            AnchorA11yService.armOwnTransitionGrace(2_500L)
            context.startActivity(
                Intent(context, PlanningIntelHubActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
            )
        }
    }
}
