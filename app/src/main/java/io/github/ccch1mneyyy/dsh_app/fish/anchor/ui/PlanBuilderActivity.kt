package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognizerIntent
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorJson
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CompiledInteractivePlan
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchOutcome
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EnergyAndBreakpointEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MissionAppTunnelEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MissionChannelPreset
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PlanBuilderEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TaskBreakpointSnapshot
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.WindowOverlayGuard
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.LifeLedgerExporter
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.MicroBlockService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.RefreezeAlarmReceiver
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ScreenshotHandoffHelper
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TelemetryBlackbox
import java.util.concurrent.Executors

/**
 * 4-Page Step-by-Step Interactive Plan Builder Activity (Claude Editorial Serif):
 * 1) Concrete Deliverable -> 2) Trap Pre-mortem -> 3) <=10s First Step & Verify Mode -> 4) Execute / Trigger Gemini.
 */
class PlanBuilderActivity : Activity() {
    private lateinit var webView: WebView
    private val mainHandler = Handler(Looper.getMainLooper())
    private val bgExec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "YumaoPlanBuilderBg").apply { isDaemon = true }
    }
    @Volatile private var webReady = false
    @Volatile private var pendingVoiceTarget = "deliverable"
    @Volatile private var planCommitted = false

    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ClaudeTheme.applyEdgeBars(window, dark = false)
        window.statusBarColor = Color.parseColor("#F5F3EE")

        webView = WebView(this).apply {
            ClaudeTheme.configurePorcelainWebView(this, dark = false, allowFileAccess = false, wideViewport = true)
            addJavascriptInterface(PlanBuilderBridge(), "PlanBuilderBridge")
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
        webView.loadUrl("file:///android_asset/planbuilder/index.html")
    }

    override fun onResume() {
        super.onResume()
        AnchorA11yService.ownUiResumed = true
        AnchorA11yService.verificationOrQuizShowing = true
        TelemetryBlackbox.markScreenEnter(this, "plan_builder")
        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ServiceRevivalCoordinator.reviveAllBackgroundMonitors(this, "plan_builder")
        WindowOverlayGuard.dismissCapsule()
    }

    override fun onPause() {
        AnchorA11yService.verificationOrQuizShowing = false
        AnchorA11yService.ownUiResumed = false
        TelemetryBlackbox.recordScreenExit(this, "plan_builder", if (planCommitted) "committed" else "abandoned")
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
        if (requestCode == REQ_SPEECH_PLAN && resultCode == RESULT_OK) {
            val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty().trim()
            if (spoken.isNotEmpty() && webReady) {
                val targetJson = AnchorJson.encode(pendingVoiceTarget)
                val textJson = AnchorJson.encode(spoken)
                mainHandler.post {
                    webView.evaluateJavascript("window.onBuilderVoiceResult($targetJson, $textJson)", null)
                }
            }
        }
    }

    private fun persistPlan(app: Context, draftJson: String): CompiledInteractivePlan {
        val now = System.currentTimeMillis()
        val today = YumaoDb.todayKey(now)
        val input = PlanBuilderEngine.decodeDraftInput(draftJson)
        val plan = PlanBuilderEngine.compilePlan(input, today, now)

        val db = YumaoDb.get(app)
        val existingOpen = db.listTodaySlices(today).filter { it.status == "open" && !it.id.startsWith("pb_") }
        val existingDone = db.listTodaySlices(today).filter { it.status == "done" }
        val combined = (plan.slices + existingOpen + existingDone).mapIndexed { idx, row -> row.copy(orderIndex = idx) }
        db.replaceTodaySlices(combined, today)

        YumaoPrefs.setPinnedFocusAnchor12(app, plan.anchor12)
        YumaoPrefs.setActiveSliceProofSpec(app, "${plan.deliverable}（${plan.verifyModeLabel}）".take(60))
        val bp = TaskBreakpointSnapshot(
            taskTitle = plan.anchor12,
            exactLocation = plan.breakpointLocation,
            next10sAction = plan.first10sAction,
            savedAtWallMs = now,
        )
        YumaoPrefs.setLastBreakpointJson(app, EnergyAndBreakpointEngine.encodeBreakpoint(bp))
        YumaoPrefs.setMandatoryTakeoverPending(app, false)
        YumaoPrefs.setUnansweredPopupStreak(app, 0)
        YumaoPrefs.clearEscalationState(app, now)
        RefreezeAlarmReceiver.cancelEscalationTick(app)
        val inferredTunnel = MissionAppTunnelEngine.inferChannelFromText(plan.deliverable)
        if (inferredTunnel != MissionChannelPreset.OPEN_STUDY) {
            YumaoPrefs.setActiveMissionTunnel(app, inferredTunnel.code, emptyList(), now + 25 * 60_000L)
        } else {
            YumaoPrefs.clearActiveMissionTunnel(app)
        }

        db.saveMemory(
            kind = "plan_builder",
            title = "4步互动计划：${plan.anchor12}",
            content = "${plan.deliverable}\n红线：${plan.ifThenRule}\n第10秒动作：${plan.first10sAction}",
        )
        db.logDispatchEvent(
            channel = "plan_builder_4step",
            target = plan.anchor12,
            outcome = DispatchOutcome.COMPLETED,
            verdictText = "生成 ${plan.slices.size} 块积木 + 1 条 IF-THEN 止损",
            nowWallMs = now,
        )
        LifeLedgerExporter.autoExportTodayAsync(app)
        return plan
    }

    inner class PlanBuilderBridge {
        @JavascriptInterface
        fun compilePreview(draftJson: String): String {
            val input = PlanBuilderEngine.decodeDraftInput(draftJson)
            val plan = PlanBuilderEngine.compilePlan(input, YumaoDb.todayKey())
            return AnchorJson.encode(
                linkedMapOf<String, Any?>(
                    "deliverable" to plan.deliverable,
                    "anchor12" to plan.anchor12,
                    "ifThenRule" to plan.ifThenRule,
                    "verifyModeLabel" to plan.verifyModeLabel,
                    "slices" to plan.slices.map { sl ->
                        mapOf("title" to sl.title, "durationMin" to sl.durationMin)
                    },
                    "geminiTriggerBrief" to plan.geminiTriggerBrief,
                ),
            )
        }

        @JavascriptInterface
        fun commitAndStartSlice(draftJson: String) {
            val app = applicationContext ?: this@PlanBuilderActivity
            bgExec.execute {
                val plan = persistPlan(app, draftJson)
                planCommitted = true
                TelemetryBlackbox.recordTrace(app, "plan_builder", "commit_start", plan.anchor12)
                mainHandler.post {
                    val inferredTunnel = MissionAppTunnelEngine.inferChannelFromText(plan.deliverable)
                    val tunnelMsg = if (inferredTunnel != MissionChannelPreset.OPEN_STUDY) {
                        " · 已开启「${inferredTunnel.label}」"
                    } else ""
                    MicroBlockService.startOrResume(this@PlanBuilderActivity, 10, plan.first10sAction.take(36))
                    Toast.makeText(this@PlanBuilderActivity, "已写入 3 块计划并开转第 1 块 10m 起手哨$tunnelMsg", Toast.LENGTH_LONG).show()
                    finish()
                }
            }
        }

        @JavascriptInterface
        fun commitAndLaunchGemini(draftJson: String) {
            val app = applicationContext ?: this@PlanBuilderActivity
            bgExec.execute {
                val plan = persistPlan(app, draftJson)
                planCommitted = true
                TelemetryBlackbox.recordTrace(app, "plan_builder", "commit_gemini", plan.anchor12)
                mainHandler.post {
                    YumaoPrefs.armTextBriefGraceWindow(app, 60)
                    YumaoPrefs.armConnectingProtectWindow(app, 25)
                    val (_, msg) = ScreenshotHandoffHelper.sendToGeminiMultimodal(app, plan.geminiTriggerBrief, null)
                    Toast.makeText(this@PlanBuilderActivity, "计划已写入 · $msg", Toast.LENGTH_LONG).show()
                    finish()
                }
            }
        }

        @JavascriptInterface
        fun startVoiceInput(fieldId: String) {
            pendingVoiceTarget = fieldId
            mainHandler.post {
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
                    putExtra(RecognizerIntent.EXTRA_PROMPT, if (fieldId == "deliverable") "口述今天要交出的具体成果" else "口述 10 秒内手碰得到的第一步")
                }
                runCatching {
                    @Suppress("DEPRECATION")
                    startActivityForResult(intent, REQ_SPEECH_PLAN)
                }.onFailure {
                    Toast.makeText(this@PlanBuilderActivity, "系统未提供语音识别弹窗，请用豆包输入法语音输入", Toast.LENGTH_SHORT).show()
                }
            }
        }

        @JavascriptInterface
        fun closeBuilder() {
            mainHandler.post { finish() }
        }
    }

    companion object {
        private const val REQ_SPEECH_PLAN = 8901

        fun launch(context: Context) {
            AnchorA11yService.armOwnTransitionGrace(2_200L)
            context.startActivity(
                Intent(context, PlanBuilderActivity::class.java).apply {
                    if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
            )
        }
    }
}
