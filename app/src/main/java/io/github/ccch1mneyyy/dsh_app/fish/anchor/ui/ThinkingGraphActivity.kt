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
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorJson
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ChallengeCodeStatus
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FsrsCognitiveAsset
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MemoryAssetKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.QuizSprintVerificationEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SparringCase
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SparringCoachEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.StarNode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.StarNodeStatus
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TailscaleBridgeProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ThinkingGraphFlowEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.V26OfflineAssetLoader
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.WindowOverlayGuard
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoApiAgent
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoVoiceSpeaker
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.Executors

/**
 * Interactive SOTA 6-Action Thinking Graph Activity (M1 Distill -> Dynamic M2-M6 -> Settle into FSRS/StarNodes/Obsidian).
 */
class ThinkingGraphActivity : Activity() {

    private lateinit var webView: WebView
    private var webReady = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private val bgExec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "YumaoThinkingGraphBg").apply { isDaemon = true }
    }
    @Volatile private var pendingVoiceTarget = "step1"
    @Volatile private var initialMoveExtra = "M1"
    @Volatile private var cachedCases: List<SparringCase> = emptyList()
    // Accessed only on bgExec. One issued round can produce at most one result.
    private var openCaseId: String? = null
    private var openGraphRound: Pair<String, String>? = null
    private val seenCaseIds = LinkedHashSet<String>()
    @Volatile private var sessionSparringRounds = 0

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        initialMoveExtra = intent?.getStringExtra(EXTRA_INITIAL_MOVE).orEmpty().ifBlank { "M1" }
        window.statusBarColor = Color.parseColor("#F4F1EA")

        webView = WebView(this).apply {
            ClaudeTheme.configurePorcelainWebView(this, dark = false, allowFileAccess = true, wideViewport = true)
            addJavascriptInterface(ThinkingFlowBridge(), "ThinkingFlowBridge")
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    webReady = true
                    pushInitialStateAsync()
                }
            }
        }
        setContentView(webView)
        webView.loadUrl("file:///android_asset/thinkingflow/index.html")
    }

    override fun onResume() {
        super.onResume()
        AnchorA11yService.ownUiResumed = true
        AnchorA11yService.verificationOrQuizShowing = true
        WindowOverlayGuard.dismissCapsule()
    }

    override fun onPause() {
        AnchorA11yService.verificationOrQuizShowing = false
        AnchorA11yService.ownUiResumed = false
        super.onPause()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        bgExec.shutdownNow()
        runCatching { webView.destroy() }
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_SPEECH_FLOW && resultCode == RESULT_OK) {
            val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty().trim()
            if (spoken.isNotEmpty() && webReady) {
                val safeTarget = AnchorJson.encode(pendingVoiceTarget)
                val safeText = AnchorJson.encode(spoken)
                mainHandler.post {
                    webView.evaluateJavascript("window.onThinkingFlowVoiceText($safeTarget, $safeText)", null)
                }
            }
        }
    }

    private fun ensureUnifiedCasesLoaded(app: Context): List<SparringCase> {
        val cur = cachedCases
        if (cur.isNotEmpty()) return cur
        val streetJson = runCatching {
            app.assets.open("quiz/street_smart_cases_v268.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrDefault("")
        val drillsJson = runCatching {
            app.assets.open("quiz/thinking_drills_v26.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrDefault("")
        val streetCases = SparringCoachEngine.parseStreetSmartCasesJson(streetJson)
        val drillCases = V26OfflineAssetLoader.parseThinkingDrillsJson(drillsJson)
        val unified = SparringCoachEngine.buildUnifiedCaseLibrary(streetCases, drillCases)
        cachedCases = unified
        return unified
    }

    private fun pushInitialStateAsync() {
        val app = applicationContext ?: this
        bgExec.execute {
            runCatching {
                val cases = ensureUnifiedCasesLoaded(app)
                val firstCase = SparringCoachEngine.pickNextCase(
                    allCases = cases,
                    domainFilter = "全部",
                    moveFilter = if (initialMoveExtra in listOf("M1", "M2", "M3", "M4", "M5", "M6")) initialMoveExtra else "",
                    seenIds = seenCaseIds,
                    seed = System.currentTimeMillis(),
                )
                openCaseId = firstCase?.id
                if (firstCase != null) seenCaseIds.add(firstCase.id)
                val tracks = YumaoPrefs.longHorizonTracks(app)
                val track = tracks.firstOrNull { it.active } ?: tracks.firstOrNull()
                val counts = YumaoPrefs.todayThinkingGraphCounts(app)
                val initPayload = linkedMapOf<String, Any?>(
                    "trackTitle" to (track?.title?.ifBlank { "当前主线" } ?: "当前主线"),
                    "targetAnchor" to YumaoPrefs.pinnedFocusAnchor12(app).ifBlank { "先完成 1 组 10m 动作并汇报" },
                    "headsetCoachEnabled" to YumaoPrefs.headsetPrivateCoachEnabled(app),
                    "countsToday" to counts,
                    "initialMove" to initialMoveExtra,
                    "totalCases" to cases.size,
                    "sparringRoundsToday" to sessionSparringRounds,
                    "sparringCase" to firstCase?.let { c ->
                        linkedMapOf<String, Any?>(
                            "id" to c.id,
                            "domain" to c.domain,
                            "moveCode" to c.moveCode,
                            "title" to c.title,
                            "scene" to c.scene,
                            "beat1Question" to c.beat1Question,
                            "beat1Options" to c.beat1Options,
                            "beat1CorrectIndex" to c.beat1CorrectIndex,
                            "coachPushbackOnWrong" to c.coachPushbackOnWrong,
                            "coachPushbackOnRight" to c.coachPushbackOnRight,
                            "beat2MoveLabel" to c.beat2MoveLabel,
                            "beat2Question" to c.beat2Question,
                            "beat2Options" to c.beat2Options,
                            "beat2CorrectIndex" to c.beat2CorrectIndex,
                            "xrayMechanism" to c.xrayMechanism,
                            "actionCue" to c.actionCue,
                        )
                    },
                )
                val json = AnchorJson.encode(initPayload)
                mainHandler.post {
                    if (webReady && !isDestroyed) {
                        webView.evaluateJavascript("window.renderThinkingFlowInit($json)", null)
                    }
                }
            }
        }
    }

    private fun tryFetchPcOrAiStep2(
        app: Context,
        targetMove: String,
        step1Text: String,
        pastMemoryText: String,
        trackTitle: String,
    ): Map<String, Any?>? {
        val (pcCode, pcRaw) = io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TailscaleBridgeClient.postBridgeJsonSync(
            context = app,
            path = "/api/thinking/graph-next",
            payload = mapOf(
                "step1_distill" to step1Text,
                "target_move" to targetMove,
                "past_memory" to pastMemoryText,
                "track_title" to trackTitle,
            ),
            connectTimeoutMs = 2_200,
            readTimeoutMs = 3_600,
        )
        if (pcCode in 200..299) {
            val pcParsed = runCatching { AnchorJson.parse(pcRaw) as? Map<*, *> }.getOrNull()
            if (pcParsed != null && (pcParsed["ok"] as? Boolean == true) && (pcParsed["ai_generated"] as? Boolean == true)) {
                val prompt = (pcParsed["prompt"] as? String).orEmpty().trim()
                if (prompt.isNotEmpty()) {
                    return mapOf(
                        "prompt" to prompt,
                        "hint" to (pcParsed["hint"] as? String).orEmpty(),
                        "choices" to ((pcParsed["choices"] as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList<String>()),
                        "aiGenerated" to true,
                    )
                }
            }
        }

        val apiKey = YumaoPrefs.apiKey(app).trim()
        if (apiKey.isNotEmpty()) {
            val sysPrompt = "你是 SOTA 认知教练（只输出严格 JSON）。根据用户刚才 10m 的精简汇报，针对思维动作 $targetMove 生成 1 个精准追问。" +
                "格式：{\"prompt\":\"不超过60字的精准追问\",\"hint\":\"25字内提示\",\"choices\":[\"选项1\",\"选项2\",\"选项3\"]}"
            val userMsg = "动作=$targetMove\n主线=$trackTitle\nM1精简=$step1Text\n" +
                if (pastMemoryText.isNotBlank()) "旧记忆=$pastMemoryText" else ""
            val (ok, raw, _) = YumaoApiAgent.callChatCompletions(
                baseUrl = YumaoPrefs.apiBaseUrl(app),
                apiKey = apiKey,
                model = YumaoPrefs.apiModel(app),
                messages = listOf(
                    mapOf("role" to "system", "content" to sysPrompt),
                    mapOf("role" to "user", "content" to userMsg),
                ),
                temperature = 0.35,
            )
            if (ok) {
                val obj = Regex("\\{[\\s\\S]*\\}").find(raw)?.value
                    ?.let { runCatching { AnchorJson.parse(it) as? Map<*, *> }.getOrNull() }
                val prompt = (obj?.get("prompt") as? String).orEmpty().trim()
                if (prompt.isNotEmpty()) {
                    return mapOf(
                        "prompt" to prompt,
                        "hint" to (obj?.get("hint") as? String).orEmpty(),
                        "choices" to ((obj?.get("choices") as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList<String>()),
                        "aiGenerated" to true,
                    )
                }
            }
        }
        return null
    }

    private inner class ThinkingFlowBridge {
        @JavascriptInterface
        fun goBack() {
            mainHandler.post { finish() }
        }

        @JavascriptInterface
        fun openQuizSprint() {
            mainHandler.post {
                QuizGateActivity.launchVerifySprint(
                    this@ThinkingGraphActivity,
                    targetCount = QuizSprintVerificationEngine.DEFAULT_VERIFY_TARGET,
                    anchorTitle = YumaoPrefs.pinnedFocusAnchor12(this@ThinkingGraphActivity),
                )
            }
        }

        @JavascriptInterface
        fun toggleHeadsetCoach(): Boolean {
            val app = applicationContext ?: this@ThinkingGraphActivity
            val next = !YumaoPrefs.headsetPrivateCoachEnabled(app)
            YumaoPrefs.setHeadsetPrivateCoachEnabled(app, next)
            if (next) {
                YumaoVoiceSpeaker.speakPrivateHeadsetCoach(app, "六思考耳机主动引导已开启。", forceSpeakerIfStrict = true)
            }
            mainHandler.post {
                Toast.makeText(
                    this@ThinkingGraphActivity,
                    if (next) "🎧 耳机主动播报：已开" else "耳机主动播报：已关",
                    Toast.LENGTH_SHORT,
                ).show()
            }
            return next
        }

        @JavascriptInterface
        fun speakPrompt(text: String) {
            val clean = text.trim()
            if (clean.isEmpty()) return
            YumaoVoiceSpeaker.speakPrivateHeadsetCoach(applicationContext ?: this@ThinkingGraphActivity, clean, forceSpeakerIfStrict = true)
        }

        @JavascriptInterface
        fun startVoiceInput(target: String) {
            pendingVoiceTarget = target.trim().ifBlank { "step1" }
            mainHandler.post {
                AnchorA11yService.armOwnTransitionGrace(10_000L)
                YumaoPrefs.armConnectingProtectWindow(this@ThinkingGraphActivity, 30)
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
                    putExtra(RecognizerIntent.EXTRA_PROMPT, if (pendingVoiceTarget == "step1") "口述 M1 精简汇报" else "口述你的联动回答")
                }
                val ok = runCatching {
                    startActivityForResult(intent, REQ_SPEECH_FLOW)
                    true
                }.getOrDefault(false)
                if (!ok) {
                    Toast.makeText(this@ThinkingGraphActivity, "未检测到系统语音识别，请用输入法语音键", Toast.LENGTH_SHORT).show()
                }
            }
        }

        @JavascriptInterface
        fun submitStep1Distill(rawText: String, preferredMove: String) {
            val app = applicationContext ?: this@ThinkingGraphActivity
            val v = ThinkingGraphFlowEngine.validateStep1Distill(rawText)
            if (!v.accepted) {
                val safeReason = AnchorJson.encode(v.reason)
                mainHandler.post {
                    if (webReady && !isDestroyed) webView.evaluateJavascript("window.onStep1Rejected($safeReason)", null)
                }
                return
            }
            bgExec.execute {
                val db = YumaoDb.get(app)
                val dueList = db.listDueFsrsAssets(System.currentTimeMillis(), 2)
                val memories = db.listMemories(limit = 6)
                val counts = YumaoPrefs.todayThinkingGraphCounts(app)
                val prefNorm = preferredMove.trim().uppercase()
                val recMove = if (prefNorm in listOf("M2", "M3", "M4", "M5", "M6")) {
                    prefNorm
                } else {
                    ThinkingGraphFlowEngine.recommendNextMove(
                        hasDueFsrs = dueList.isNotEmpty(),
                        hasPastMemory = memories.isNotEmpty(),
                        countsToday = counts,
                        seed = System.currentTimeMillis(),
                    )
                }
                val safeMove = AnchorJson.encode(recMove)
                val safeClean = AnchorJson.encode(v.cleanSummary)
                mainHandler.post {
                    if (webReady && !isDestroyed) {
                        webView.evaluateJavascript("window.onStep1Accepted($safeMove, $safeClean)", null)
                    }
                }
            }
        }

        @JavascriptInterface
        fun loadNextSparringCase(domainFilter: String, moveFilter: String) {
            val app = applicationContext ?: this@ThinkingGraphActivity
            bgExec.execute {
                val cases = ensureUnifiedCasesLoaded(app)
                val picked = SparringCoachEngine.pickNextCase(
                    allCases = cases,
                    domainFilter = domainFilter,
                    moveFilter = moveFilter,
                    seenIds = seenCaseIds,
                    seed = System.currentTimeMillis(),
                ) ?: return@execute
                seenCaseIds.add(picked.id)
                openCaseId = picked.id
                if (seenCaseIds.size >= cases.size) {
                    seenCaseIds.clear()
                    seenCaseIds.add(picked.id)
                }
                if (YumaoPrefs.headsetPrivateCoachEnabled(app)) {
                    YumaoVoiceSpeaker.speakPrivateHeadsetCoach(app, "${picked.title}。${picked.beat1Question}", forceSpeakerIfStrict = false)
                }
                val json = AnchorJson.encode(
                    linkedMapOf<String, Any?>(
                        "id" to picked.id,
                        "domain" to picked.domain,
                        "moveCode" to picked.moveCode,
                        "title" to picked.title,
                        "scene" to picked.scene,
                        "beat1Question" to picked.beat1Question,
                        "beat1Options" to picked.beat1Options,
                        "beat1CorrectIndex" to picked.beat1CorrectIndex,
                        "coachPushbackOnWrong" to picked.coachPushbackOnWrong,
                        "coachPushbackOnRight" to picked.coachPushbackOnRight,
                        "beat2MoveLabel" to picked.beat2MoveLabel,
                        "beat2Question" to picked.beat2Question,
                        "beat2Options" to picked.beat2Options,
                        "beat2CorrectIndex" to picked.beat2CorrectIndex,
                        "xrayMechanism" to picked.xrayMechanism,
                        "actionCue" to picked.actionCue,
                    ),
                )
                mainHandler.post {
                    if (webReady && !isDestroyed) {
                        webView.evaluateJavascript("window.onSparringCaseLoaded($json)", null)
                    }
                }
            }
        }

        @JavascriptInterface
        fun recordSparringOutcome(caseId: String, beat1Pick: Int, beat2Pick: Int) {
            val app = applicationContext ?: this@ThinkingGraphActivity
            bgExec.execute {
                val cases = ensureUnifiedCasesLoaded(app)
                val caseObj = cases.firstOrNull { it.id == caseId } ?: return@execute
                if (caseId != openCaseId || beat1Pick !in caseObj.beat1Options.indices ||
                    beat2Pick !in caseObj.beat2Options.indices) return@execute
                openCaseId = null
                val out = SparringCoachEngine.evaluateSparringMatch(caseObj, beat1Pick, beat2Pick)
                val now = System.currentTimeMillis()
                val today = YumaoDb.todayKey(now)
                val db = YumaoDb.get(app)
                val countsAfter = YumaoPrefs.incrementThinkingGraphCount(app, caseObj.moveCode, today)
                sessionSparringRounds += 1

                db.insertGraphCardOnce(
                    FsrsCognitiveAsset(
                        id = "spar_${caseObj.id}",
                        kind = MemoryAssetKind.THINKING_IF_THEN,
                        topic = caseObj.title.take(44),
                        promptStem = caseObj.scene.take(120),
                        variantQuestion = "「${caseObj.scene.take(92)}」${caseObj.beat2Question.take(80)}",
                        expectedAnswer = caseObj.actionCue.take(150),
                        ifThenRule = out.takeawayRule,
                        nextDueWallMs = now + out.nextFsrsHours * 3_600_000L,
                        createdAtWallMs = now,
                    ),
                )
                // Recognition practice never clears a pending proof or changes the bank.
                val creditedToast = if (sessionSparringRounds % 3 == 0) {
                    ThinkingGraphFlowEngine.transferPrompt(caseObj.moveCode)
                } else ""
                val payloadJson = AnchorJson.encode(
                    linkedMapOf<String, Any?>(
                        "caseId" to out.caseId,
                        "beat1Correct" to out.beat1Correct,
                        "beat2Correct" to out.beat2Correct,
                        "score" to out.score,
                        "coachVerdictTitle" to out.coachVerdictTitle,
                        "coachFeedbackLine" to out.coachFeedbackLine,
                        "takeawayRule" to out.takeawayRule,
                        "sparringRoundsToday" to sessionSparringRounds,
                        "countsToday" to countsAfter,
                        "creditedSlotToast" to creditedToast,
                    ),
                )
                mainHandler.post {
                    if (webReady && !isDestroyed) {
                        webView.evaluateJavascript("window.onSparringOutcomeRecorded($payloadJson)", null)
                    }
                }
            }
        }

        @JavascriptInterface
        fun requestStep2ForMove(targetMove: String, step1Text: String) {
            val app = applicationContext ?: this@ThinkingGraphActivity
            bgExec.execute {
                val now = System.currentTimeMillis()
                val db = YumaoDb.get(app)
                val tracks = YumaoPrefs.longHorizonTracks(app)
                val track = tracks.firstOrNull { it.active } ?: tracks.firstOrNull()
                val trackTitle = track?.title.orEmpty()
                val pastMem = db.listMemories(limit = 8).firstOrNull {
                    it.content.isNotBlank() && it.content != step1Text
                }
                val dueFsrs = db.listDueFsrsAssets(now, 1).firstOrNull()
                    ?: db.listAllFsrsAssets(4).firstOrNull()
                val starNames = db.listStarNodes().map { it.title }
                val baseSpec = ThinkingGraphFlowEngine.buildOfflineStep2(
                    targetMove = targetMove,
                    step1Text = step1Text,
                    trackTitle = trackTitle,
                    pastMemoryTitle = pastMem?.title.orEmpty(),
                    pastMemoryBody = pastMem?.content.orEmpty(),
                    dueRecallTopic = dueFsrs?.topic.orEmpty(),
                    dueRecallAnswer = (dueFsrs?.ifThenRule?.ifBlank { dueFsrs.expectedAnswer }).orEmpty(),
                    starNodes = starNames,
                )
                val liveAi = tryFetchPcOrAiStep2(
                    app = app,
                    targetMove = baseSpec.moveCode,
                    step1Text = step1Text,
                    pastMemoryText = pastMem?.content.orEmpty(),
                    trackTitle = trackTitle,
                )
                val finalSpec = if (liveAi != null) {
                    val liveChoices = (liveAi["choices"] as? List<*>)?.mapNotNull { it?.toString() }.orEmpty()
                    baseSpec.copy(
                        prompt = (liveAi["prompt"] as? String)?.ifBlank { baseSpec.prompt } ?: baseSpec.prompt,
                        hint = (liveAi["hint"] as? String)?.ifBlank { baseSpec.hint } ?: baseSpec.hint,
                        choices = if (liveChoices.size >= 2) liveChoices else baseSpec.choices,
                        aiGenerated = true,
                    )
                } else {
                    baseSpec
                }
                openGraphRound = finalSpec.moveCode to step1Text
                if (YumaoPrefs.headsetPrivateCoachEnabled(app) && YumaoVoiceSpeaker.isHeadsetConnected(app)) {
                    YumaoVoiceSpeaker.speakPrivateHeadsetCoach(app, "${finalSpec.moveLabel}：${finalSpec.prompt}")
                }
                val map = linkedMapOf<String, Any?>(
                    "moveCode" to finalSpec.moveCode,
                    "moveLabel" to finalSpec.moveLabel,
                    "sotaTag" to finalSpec.sotaTag,
                    "prompt" to finalSpec.prompt,
                    "hint" to finalSpec.hint,
                    "choices" to finalSpec.choices,
                    "referenceCardTitle" to finalSpec.referenceCardTitle,
                    "referenceCardBody" to finalSpec.referenceCardBody,
                    "isRecallMasked" to finalSpec.isRecallMasked,
                    "aiGenerated" to finalSpec.aiGenerated,
                )
                val json = AnchorJson.encode(map)
                mainHandler.post {
                    if (webReady && !isDestroyed) {
                        webView.evaluateJavascript("window.onStep2SpecLoaded($json)", null)
                    }
                }
            }
        }

        @JavascriptInterface
        fun requestPingPongFollowUp(moveCode: String, step1Text: String, currentReply: String) {
            val app = applicationContext ?: this@ThinkingGraphActivity
            bgExec.execute {
                val aiQuestion = tryFetchPcOrAiStep2(
                    app = app,
                    targetMove = moveCode,
                    step1Text = "M1:${step1Text.take(100)} | 用户初答:${currentReply.take(80)}",
                    pastMemoryText = "",
                    trackTitle = YumaoPrefs.pinnedFocusAnchor12(app),
                )?.get("prompt")?.toString()?.trim().orEmpty()
                val finalPrompt = aiQuestion.ifBlank {
                    ThinkingGraphFlowEngine.buildPingPongFollowUp(moveCode, step1Text, currentReply)
                }
                if (YumaoPrefs.headsetPrivateCoachEnabled(app)) {
                    YumaoVoiceSpeaker.speakPrivateHeadsetCoach(app, finalPrompt, forceSpeakerIfStrict = false)
                }
                val encoded = AnchorJson.encode(finalPrompt)
                mainHandler.post {
                    if (webReady && !isDestroyed) {
                        webView.evaluateJavascript("window.onThinkingPingPongReply($encoded)", null)
                    }
                }
            }
        }

        @JavascriptInterface
        fun submitStep2AndSettle(
            moveCode: String,
            step1Text: String,
            step2Text: String,
            pickedChoice: String,
            newStarNodeName: String,
            attemptCount: Int,
            recallAssisted: Boolean,
        ) {
            val app = applicationContext ?: this@ThinkingGraphActivity
            val v = ThinkingGraphFlowEngine.validateStep2Response(
                moveCode, step2Text, pickedChoice, attemptCount, recallAssisted,
            )
            if (!v.accepted) {
                val errJson = AnchorJson.encode(
                    linkedMapOf<String, Any?>(
                        "accepted" to false,
                        "reason" to v.reason,
                        "defectCode" to v.defectCode,
                        "scaffoldDowngraded" to v.scaffoldDowngraded,
                        "scaffoldPrompt" to v.scaffoldPrompt,
                        "scaffoldOptions" to v.scaffoldOptions,
                    ),
                )
                mainHandler.post {
                    if (webReady && !isDestroyed) webView.evaluateJavascript("window.onStep2Verdict($errJson)", null)
                }
                return
            }
            bgExec.execute {
                if (openGraphRound != (moveCode to step1Text)) return@execute
                openGraphRound = null
                val pendingProof = YumaoPrefs.pendingVerifyRequired(app)
                val tainted = YumaoPrefs.activeChallengeState(app)?.status == ChallengeCodeStatus.TAINTED
                val standalone = ThinkingGraphFlowEngine.allowsStandaloneCredit(v, step1Text, pendingProof, tainted)
                val capture = ThinkingGraphFlowEngine.capture(moveCode, step1Text, v.takeawayRule)
                val cardId = ThinkingGraphFlowEngine.captureId(capture)
                val reviewPrompt = ThinkingGraphFlowEngine.transferPrompt(moveCode)
                val response = step2Text.trim().ifBlank { v.takeawayRule }
                val now = System.currentTimeMillis()
                val db = YumaoDb.get(app)
                val today = YumaoDb.todayKey(now)
                val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = now }
                val curfew = NightCurfewAndBudgetEngine.resolveStage(
                    hourOfDay = cal.get(Calendar.HOUR_OF_DAY),
                    minuteOfHour = cal.get(Calendar.MINUTE),
                    policy = YumaoPrefs.nightCurfewPolicy(app).normalized(),
                )
                val lastVerWall = db.lastVerificationWallMs()
                val cooldownOk = lastVerWall <= 0L || (now - lastVerWall) >= 9 * 60_000L
                val fresh = db.insertGraphCardOnce(
                    FsrsCognitiveAsset(
                        id = if (standalone) cardId else "practice_$cardId",
                        kind = MemoryAssetKind.THINKING_IF_THEN,
                        topic = step1Text.trim().take(44),
                        promptStem = step1Text.trim().take(120),
                        variantQuestion = "围绕「${step1Text.trim().take(36)}」，$reviewPrompt",
                        expectedAnswer = response.take(150),
                        ifThenRule = v.takeawayRule,
                        nextDueWallMs = now + 2 * 3_600_000L,
                        createdAtWallMs = now,
                    ),
                )
                val credit = standalone && fresh
                val awardMin = if (credit && cooldownOk) YumaoPrefs.creditStudy(app, 4, now).second else 0
                if (credit) {
                    val period = if (cal.get(Calendar.HOUR_OF_DAY) < 14) "am" else "pm"

                    db.recordVerificationUnit(
                        period = period,
                        noteText = "[M1→$moveCode] ${step1Text.take(80)} ｜ ${v.takeawayRule.take(120)}",
                        unitMinutes = 10,
                        bankAwardMin = awardMin,
                        nowWallMs = now,
                    )
                }
                db.saveMemory(
                    kind = "thinking_graph",
                    title = v.takeawayRule.take(40),
                    content = "M1精简：${step1Text.trim()}\n$moveCode 联动：$response",
                )
                if (credit && moveCode.equals("M5", ignoreCase = true)) {
                    val customNode = newStarNodeName.trim().take(36)
                    if (customNode.isNotEmpty()) {
                        val existing = db.listStarNodes().firstOrNull { it.title.equals(customNode, ignoreCase = true) }
                        if (existing != null) {
                            db.incrementStarNodeOnVerification(existing.id, 10)
                        } else {
                            db.upsertStarNode(
                                StarNode(
                                    id = "star_${now.toString(36)}",
                                    title = customNode,
                                    ringLayer = 2,
                                    angleDeg = ((now % 360).toFloat()),
                                    radiusRatio = 0.65f,
                                    status = StarNodeStatus.IN_PROGRESS,
                                    verifiedCount = 1,
                                    liveMinutes = 10,
                                ),
                            )
                        }
                    } else {
                        val matchedNode = db.listStarNodes().firstOrNull { it.title == pickedChoice }?.id.orEmpty()
                        if (matchedNode.isNotEmpty()) {
                            db.incrementStarNodeOnVerification(matchedNode, 10)
                        }
                    }
                }
                YumaoPrefs.incrementThinkingGraphCount(app, "M1", today)
                val countsAfter = YumaoPrefs.incrementThinkingGraphCount(app, moveCode, today)

                val bankText = when {
                    !fresh -> "已有相同复测卡，保留原进度，不重复计奖。$reviewPrompt"
                    pendingProof || tainted -> "练习已存，当前任务仍需单独验收。$reviewPrompt"
                    !credit -> "已存本机复测，不计验收槽。$reviewPrompt"
                    awardMin > 0 -> "+1 验收槽 · +${awardMin}m 放风存款（已存本机复测，电脑同步待确认）"
                    curfew != io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewStage.DAYTIME -> "+1 验收槽（22:30 后 0m 放风奖励，已入 FSRS 复测）"
                    else -> "+1 验收槽（本轮无新增存款，已入 FSRS 复测）"
                }
                val outJson = AnchorJson.encode(
                    linkedMapOf<String, Any?>(
                        "accepted" to true,
                        "headline" to if (!credit) "已记录练习" else "✓ M1 精简 → $moveCode 联动过关",
                        "takeawayRule" to v.takeawayRule,
                        "bankNote" to bankText,
                        "countsToday" to countsAfter,
                    ),
                )
                mainHandler.post {
                    if (webReady && !isDestroyed) {
                        webView.evaluateJavascript("window.onStep2Verdict($outJson)", null)
                    }
                }
                // Finish locally before best-effort network I/O. A scaffold is not the user's own claim.
                if (standalone) syncExec.execute {
                    // Replayed captures can repair a missed upload. Never rewind the current task on a replay.
                    if (fresh) runCatching {
                        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TailscaleBridgeClient.postBridgeJsonSync(
                            context = app,
                            path = "/api/state/update",
                            payload = mapOf(
                                "breakpoint_10s" to "$reviewPrompt 主题：${step1Text.trim().take(48)}",
                                "current_mode" to "thinking_$moveCode",
                            ),
                            connectTimeoutMs = 3_500,
                            readTimeoutMs = 4_000,
                        )

                    }
                    runCatching {
                        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TailscaleBridgeClient.postBridgeJsonSync(
                            context = app,
                            path = "/api/inbox/distill-capture",
                            payload = capture,
                            connectTimeoutMs = 4_000,
                            readTimeoutMs = 5_000,
                        )
                    }
                }
            }
        }
    }

    companion object {
        private val syncExec = Executors.newSingleThreadExecutor { r ->
            Thread(r, "YumaoGraphSync").apply { isDaemon = true }
        }

        const val EXTRA_INITIAL_MOVE = "initial_move"
        private const val REQ_SPEECH_FLOW = 9411

        fun launch(context: Context, initialMoveCode: String = "M1") {
            val i = Intent(context, ThinkingGraphActivity::class.java).apply {
                putExtra(EXTRA_INITIAL_MOVE, initialMoveCode)
                if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(i)
        }
    }
}
