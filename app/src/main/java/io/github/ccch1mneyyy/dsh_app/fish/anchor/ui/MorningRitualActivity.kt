package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.MediaStore
import android.speech.RecognizerIntent
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorJson
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayLifecycleEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchOutcome
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EnergyAndBreakpointEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MorningMetacognitionEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MorningRitualSubmission
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MorningRitualVerdict
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PlanSliceRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TaskBreakpointSnapshot
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.WorkProfile
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.WindowOverlayGuard
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.LifeLedgerExporter
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.MicroBlockService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.RefreezeAlarmReceiver
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ScreenshotHandoffHelper
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ServiceRevivalCoordinator
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TelemetryBlackbox
import java.security.MessageDigest
import java.util.concurrent.Executors

/**
 * Morning Metacognition & Handwriting Plan Verification Ritual (<09:00):
 * 1) Guided 3-cycle breath regulation for attention re-aggregation
 * 2) Metacognitive scan + facing pending deadlines/avoidance traps
 * 3) Paper-pen handwriting photo capture & verification (or concrete typed plan)
 * 4) Instant slice enqueue + Obsidian memory sync + optional Live handoff
 */
class MorningRitualActivity : Activity() {
    private lateinit var webView: WebView
    private val mainHandler = Handler(Looper.getMainLooper())
    private val bgExec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "YumaoMorningRitualBg").apply { isDaemon = true }
    }
    @Volatile private var webReady = false
    @Volatile private var pendingCameraUri: Uri? = null
    @Volatile private var pendingVoiceTarget = "deliverable"
    @Volatile private var completedThisSession = false

    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ClaudeTheme.applyEdgeBars(window, dark = false)
        @Suppress("DEPRECATION")
        window.statusBarColor = Color.parseColor("#F5F3EE")

        webView = WebView(this).apply {
            ClaudeTheme.configurePorcelainWebView(this, dark = false, allowFileAccess = false, wideViewport = true)
            addJavascriptInterface(MorningRitualBridge(), "MorningRitualBridge")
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
        webView.loadUrl("file:///android_asset/morningritual/index.html")
    }

    override fun onResume() {
        super.onResume()
        AnchorA11yService.ownUiResumed = true
        AnchorA11yService.verificationOrQuizShowing = true
        TelemetryBlackbox.markScreenEnter(this, "morning_ritual")
        ServiceRevivalCoordinator.reviveAllBackgroundMonitors(this, "morning_ritual")
        WindowOverlayGuard.dismissCapsule()
    }

    override fun onPause() {
        AnchorA11yService.verificationOrQuizShowing = false
        AnchorA11yService.ownUiResumed = false
        TelemetryBlackbox.recordScreenExit(this, "morning_ritual", if (completedThisSession) "completed" else "paused")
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
        if (requestCode == REQ_SPEECH_MORNING && resultCode == RESULT_OK) {
            val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty().trim()
            if (spoken.isNotEmpty() && webReady) {
                val targetJson = AnchorJson.encode(pendingVoiceTarget)
                val textJson = AnchorJson.encode(spoken)
                mainHandler.post {
                    webView.evaluateJavascript("window.onMorningVoiceResult($targetJson, $textJson)", null)
                }
            }
            return
        }
        if ((requestCode == REQ_CAPTURE_HANDWRITING || requestCode == REQ_PICK_HANDWRITING) && resultCode == RESULT_OK) {
            val uri = data?.data ?: pendingCameraUri
            if (uri != null) {
                analyzeHandwritingUriAsync(uri)
            } else {
                Toast.makeText(this, "未拿到图片，请重试拍照或选择照片", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun analyzeHandwritingUriAsync(uri: Uri) {
        val app = applicationContext ?: this
        bgExec.execute {
            val resultMap = linkedMapOf<String, Any?>(
                "usable" to false,
                "rejectReason" to "照片读取失败，请重新拍摄。",
                "sha256" to "",
                "duplicate" to false,
                "qualityLabel" to "",
            )
            var decodedBmp: Bitmap? = null
            try {
                val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (bytes != null && bytes.isNotEmpty()) {
                    val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
                    val shaHex = digest.joinToString("") { "%02x".format(it) }
                    val opts = BitmapFactory.Options().apply {
                        inJustDecodeBounds = false
                        inSampleSize = if (bytes.size > 1_500_000) 4 else 2
                    }
                    decodedBmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                    val bmp = decodedBmp
                    if (bmp != null) {
                        val quality = ScreenshotHandoffHelper.evaluateBitmapVisualQuality(bmp)
                        val prevSha = YumaoPrefs.lastMorningPhotoSha256(app)
                        val isDup = prevSha.isNotBlank() && prevSha == shaHex
                        resultMap["usable"] = quality.usable && !isDup
                        resultMap["rejectReason"] = if (isDup) {
                            "检测到复用上次照片指纹，请重新现拍今日纸笔计划。"
                        } else {
                            quality.rejectReason
                        }
                        resultMap["sha256"] = shaHex
                        resultMap["duplicate"] = isDup
                        resultMap["qualityLabel"] = quality.qualityLabel
                    }
                }
            } catch (t: Throwable) {
                resultMap["rejectReason"] = "照片解析失败：${t.message ?: "未知异常"}"
            } finally {
                runCatching { decodedBmp?.recycle() }
            }
            val payloadJson = AnchorJson.encode(resultMap)
            mainHandler.post {
                if (webReady) {
                    webView.evaluateJavascript("window.onMorningPhotoAnalyzed($payloadJson)", null)
                }
            }
        }
    }

    private fun buildInitialContextJson(): String {
        val app = applicationContext ?: this
        val now = System.currentTimeMillis()
        val logicalDay = DayLifecycleEngine.logicalDayKey(now)
        val cfg = YumaoPrefs.morningRitualConfig(app)
        val db = YumaoDb.get(app)
        val camp = runCatching { db.activeCampaign() }.getOrNull()
        val urgent = runCatching { db.listOpenRealTasks(5).map { it.title } }.getOrDefault(emptyList())
        val openSlices = runCatching {
            db.listTodaySlices(YumaoDb.todayKey(now)).filter { it.status != "done" }.map { it.title }
        }.getOrDefault(emptyList())

        return AnchorJson.encode(
            linkedMapOf<String, Any?>(
                "deadline" to cfg.formatDeadline(),
                "breathCyclesRequired" to cfg.breathCyclesRequired,
                "doneToday" to (YumaoPrefs.morningRitualDoneLogicalDay(app) == logicalDay),
                "tomorrowFirstStep" to camp?.tomorrowFirstStep.orEmpty(),
                "urgentTasks" to urgent,
                "openSlices" to openSlices,
            ),
        )
    }

    private fun commitVerifiedRitual(sub: MorningRitualSubmission, verdict: MorningRitualVerdict) {
        val app = applicationContext ?: this
        val now = System.currentTimeMillis()
        val today = YumaoDb.todayKey(now)
        val logicalDay = DayLifecycleEngine.logicalDayKey(now)
        val alreadyDoneToday = YumaoPrefs.morningRitualDoneLogicalDay(app) == logicalDay

        YumaoPrefs.markMorningRitualDoneToday(app, logicalDay)
        YumaoPrefs.markMorningIgnitedToday(app, logicalDay)
        YumaoPrefs.markMorningKickoffDoneToday(app)
        YumaoPrefs.markDeptSlotTriggered(app, today, "dept_morning_plan")
        if (sub.photoSha256.isNotBlank()) {
            YumaoPrefs.setLastMorningPhotoSha256(app, sub.photoSha256)
        }

        val starterTitle = "晨间定锚：${sub.deliverable.trim().take(24)}"
        val starterRow = PlanSliceRow(
            id = "mr_${now}",
            day = today,
            title = starterTitle,
            durationMin = 10,
            workProfileCode = WorkProfile.GENERAL_STUDY.code,
            status = "open",
            orderIndex = 0,
            createdAt = now,
        )
        val db = YumaoDb.get(app)
        val existingOpen = db.listTodaySlices(today).filter { it.status == "open" && !it.id.startsWith("mr_") }
        val existingDone = db.listTodaySlices(today).filter { it.status == "done" }
        val combined = (listOf(starterRow) + existingOpen + existingDone).mapIndexed { idx, row -> row.copy(orderIndex = idx) }
        db.replaceTodaySlices(combined, today)

        YumaoPrefs.setPinnedFocusAnchor12(app, verdict.anchor12)
        YumaoPrefs.setActiveSliceProofSpec(app, "${sub.deliverable.trim()}（晨间元认知验收）".take(60))
        val first10s = sub.first10sAction.trim().ifBlank { "把手机侧放，翻开桌前第 1 项直接干 10 分钟" }
        val bp = TaskBreakpointSnapshot(
            taskTitle = verdict.anchor12,
            exactLocation = "晨间纸笔/首槽锚点",
            next10sAction = first10s,
            savedAtWallMs = now,
        )
        YumaoPrefs.setLastBreakpointJson(app, EnergyAndBreakpointEngine.encodeBreakpoint(bp))
        YumaoPrefs.setMandatoryTakeoverPending(app, false)
        YumaoPrefs.setUnansweredPopupStreak(app, 0)
        YumaoPrefs.clearEscalationState(app, now)
        RefreezeAlarmReceiver.cancelEscalationTick(app)

        if (!alreadyDoneToday && verdict.rewardMin > 0) {
            YumaoPrefs.addBreakBankMinutes(app, verdict.rewardMin)
        }

        db.saveMemory(
            kind = "morning_metacognition",
            title = "晨间元认知验收 · ${verdict.anchor12}",
            content = verdict.obsidianMarkdown,
            day = today,
        )
        db.logDispatchEvent(
            channel = "morning_ritual",
            target = verdict.anchor12,
            outcome = DispatchOutcome.COMPLETED,
            bankDeltaMin = if (!alreadyDoneToday) verdict.rewardMin else 0,
            verdictText = verdict.reason,
            nowWallMs = now,
        )
        LifeLedgerExporter.autoExportTodayAsync(app)
        TelemetryBlackbox.recordTrace(app, "morning_ritual", "verified_pass", verdict.anchor12)
        completedThisSession = true
    }

    inner class MorningRitualBridge {
        @JavascriptInterface
        fun loadInitialContext(): String = buildInitialContextJson()

        @JavascriptInterface
        fun vibrateBreathCue(phase: String) {
            runCatching {
                val ms = when (phase) {
                    "done" -> 120L
                    "hold" -> 50L
                    else -> 35L
                }
                val vib = if (Build.VERSION.SDK_INT >= 31) {
                    (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                }
                if (vib != null && vib.hasVibrator()) {
                    vib.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
                }
            }
        }

        @JavascriptInterface
        fun captureHandwritingPhoto() {
            val app = applicationContext ?: this@MorningRitualActivity
            mainHandler.post {
                AnchorA11yService.armOwnTransitionGrace(4_000L)
                WindowOverlayGuard.dismissCapsule()
                val outUri = ScreenshotHandoffHelper.createCameraCaptureUri(app)
                pendingCameraUri = outUri
                YumaoPrefs.armConnectingProtectWindow(app, 45)
                val camIntent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                    if (outUri != null) {
                        putExtra(MediaStore.EXTRA_OUTPUT, outUri)
                        clipData = ClipData.newRawUri("yumao_morning_hw", outUri)
                        addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                }
                runCatching {
                    @Suppress("DEPRECATION")
                    startActivityForResult(camIntent, REQ_CAPTURE_HANDWRITING)
                }.onFailure {
                    Toast.makeText(this@MorningRitualActivity, "无法调起系统相机，可改用「从相册选取」", Toast.LENGTH_SHORT).show()
                }
            }
        }

        @JavascriptInterface
        fun pickHandwritingPhoto() {
            val app = applicationContext ?: this@MorningRitualActivity
            mainHandler.post {
                AnchorA11yService.armOwnTransitionGrace(4_000L)
                YumaoPrefs.armConnectingProtectWindow(app, 45)
                runCatching {
                    @Suppress("DEPRECATION")
                    startActivityForResult(ScreenshotHandoffHelper.buildPhotoPickerIntent(), REQ_PICK_HANDWRITING)
                }.onFailure {
                    Toast.makeText(this@MorningRitualActivity, "无法打开照片选择器", Toast.LENGTH_SHORT).show()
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
                    putExtra(RecognizerIntent.EXTRA_PROMPT, "说出此刻最想躲的事或今天第 1 个实干动作")
                }
                runCatching {
                    @Suppress("DEPRECATION")
                    startActivityForResult(intent, REQ_SPEECH_MORNING)
                }.onFailure {
                    Toast.makeText(this@MorningRitualActivity, "系统未提供语音弹窗，请用输入法语音", Toast.LENGTH_SHORT).show()
                }
            }
        }

        @JavascriptInterface
        fun submitMorningRitual(payloadJson: String): String {
            val app = applicationContext ?: this@MorningRitualActivity
            val m = runCatching { AnchorJson.parse(payloadJson) as? Map<*, *> }.getOrNull() ?: emptyMap<Any?, Any?>()
            val prevSha = YumaoPrefs.lastMorningPhotoSha256(app)
            val incomingSha = (m["photoSha256"] as? String).orEmpty().trim()
            val isDup = (m["photoDuplicate"] as? Boolean) == true ||
                (incomingSha.isNotBlank() && prevSha.isNotBlank() && prevSha == incomingSha)
            val sub = MorningRitualSubmission(
                sleepStatus = (m["sleepStatus"] as? String).orEmpty(),
                clarityScore = (m["clarityScore"] as? Number)?.toInt() ?: 0,
                avoidedTopic = (m["avoidedTopic"] as? String).orEmpty(),
                trapCode = (m["trapCode"] as? String).orEmpty(),
                verifyMode = (m["verifyMode"] as? String).orEmpty().ifBlank { "handwriting_photo" },
                deliverable = (m["deliverable"] as? String).orEmpty(),
                first10sAction = (m["first10sAction"] as? String).orEmpty(),
                antiDriftRule = (m["antiDriftRule"] as? String).orEmpty(),
                photoQualityPassed = (m["photoQualityPassed"] as? Boolean) == true,
                photoQualityReason = (m["photoQualityReason"] as? String).orEmpty(),
                photoSha256 = incomingSha,
                photoDuplicate = isDup,
                breathCompletedSec = (m["breathCompletedSec"] as? Number)?.toInt() ?: 0,
            )
            val verdict = MorningMetacognitionEngine.validateSubmission(sub)
            if (verdict.passed) {
                commitVerifiedRitual(sub, verdict)
            }
            return AnchorJson.encode(
                linkedMapOf<String, Any?>(
                    "passed" to verdict.passed,
                    "reason" to verdict.reason,
                    "anchor12" to verdict.anchor12,
                    "geminiLiveBrief" to verdict.geminiLiveBrief,
                    "rewardMin" to verdict.rewardMin,
                ),
            )
        }

        @JavascriptInterface
        fun startFirst10mSlice(anchorTitle: String) {
            mainHandler.post {
                val clean = anchorTitle.trim().ifBlank {
                    YumaoPrefs.pinnedFocusAnchor12(this@MorningRitualActivity).ifBlank { "晨间第1步实干" }
                }
                MicroBlockService.startOrResume(this@MorningRitualActivity, 10, clean.take(36))
                Toast.makeText(this@MorningRitualActivity, "已锁定「${clean.take(16)}」· 开启第 1 块 10 分钟专注", Toast.LENGTH_LONG).show()
                finish()
            }
        }

        @JavascriptInterface
        fun launchGeminiLiveWithBrief(brief: String) {
            val app = applicationContext ?: this@MorningRitualActivity
            mainHandler.post {
                YumaoPrefs.armTextBriefGraceWindow(app, 60)
                YumaoPrefs.armConnectingProtectWindow(app, 30)
                val (_, msg) = ScreenshotHandoffHelper.sendToGeminiMultimodal(app, brief, null)
                Toast.makeText(this@MorningRitualActivity, "晨间简报已备好 · $msg（请点 Live 图标开麦）", Toast.LENGTH_LONG).show()
                finish()
            }
        }

        @JavascriptInterface
        fun closeRitual() {
            mainHandler.post { finish() }
        }
    }

    companion object {
        private const val REQ_CAPTURE_HANDWRITING = 8911
        private const val REQ_PICK_HANDWRITING = 8912
        private const val REQ_SPEECH_MORNING = 8913

        fun launch(context: Context) {
            AnchorA11yService.armOwnTransitionGrace(2_500L)
            context.startActivity(
                Intent(context, MorningRitualActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
            )
        }
    }
}
