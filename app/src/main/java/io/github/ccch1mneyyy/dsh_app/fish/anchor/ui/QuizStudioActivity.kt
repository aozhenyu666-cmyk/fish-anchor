package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorJson
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FsrsRating
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.OfflineSeedBank
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.QuizDocumentParserEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedFsrsMemoryEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.WindowOverlayGuard
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorLiveSignalSensor
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.LifeLedgerExporter
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.QuizBankImportHelper
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ScreenshotHandoffHelper
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TailscaleBridgeClient
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoApiAgent
import java.util.concurrent.Executors

/**
 * V21.2 独立「题库与错题工坊」二级专页:
 * - 3 Tab 洁净架构：`导入与清洗` / `错题本(分页)` / `题库总览`
 * - 支持 PDF / TXT / MD / JSON 选文件直读预览 + 一键试解析 + 主/备 API 智能清洗导入
 * - 支持错题检索、分页翻页、AI 深度追问错因、标已掌握与一键开刷
 */
class QuizStudioActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private val bgExec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "YumaoQuizStudioBg").apply { isDaemon = true }
    }
    private lateinit var webView: WebView
    private var webReady = false

    private var bankFilter: String = ""
    private var mistakesOnly: Boolean = false
    private var searchQuery: String = ""
    private var pageIndex: Int = 0
    private val pageSize: Int = 8
    private var workingBusy: Boolean = false
    private var pendingMistakeCameraUri: Uri? = null
    private var lastPhotoScanNote: String = ""

    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ClaudeTheme.isDark(this)
        ClaudeTheme.applyLightStatusBar(this, "#F5F6F8", true)

        val initMistakes = intent?.getBooleanExtra(EXTRA_MISTAKES_ONLY, false) == true
        mistakesOnly = initMistakes

        webView = WebView(this).apply {
            ClaudeTheme.configurePorcelainWebView(this, dark = false, allowFileAccess = true)
            addJavascriptInterface(QuizStudioBridge(), "QuizStudioBridge")
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    webReady = true
                    pushStateAsync()
                }
            }
            loadUrl("file:///android_asset/quizstudio/index.html")
        }
        setContentView(webView)
    }

    override fun onStart() {
        super.onStart()
        AnchorA11yService.verificationOrQuizShowing = true
        AnchorA11yService.ownUiResumed = true
    }

    override fun onResume() {
        super.onResume()
        AnchorA11yService.verificationOrQuizShowing = true
        AnchorA11yService.ownUiResumed = true
        WindowOverlayGuard.dismissCapsule()
        pushStateAsync()
    }

    override fun onPause() {
        AnchorA11yService.ownUiResumed = false
        if (pendingMistakeCameraUri == null) {
            WindowOverlayGuard.showOrUpdateCapsule(this)
        }
        super.onPause()
    }

    override fun onStop() {
        AnchorA11yService.verificationOrQuizShowing = false
        super.onStop()
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        bgExec.shutdownNow()
        runCatching { webView.destroy() }
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) {
            if (requestCode == REQ_CAPTURE_MISTAKE_PHOTO) pendingMistakeCameraUri = null
            return
        }
        if (requestCode == REQ_PICK_DOC) {
            val uri = data?.data ?: return
            loadUriTextIntoComposerAsync(uri)
        } else if (requestCode == REQ_CAPTURE_MISTAKE_PHOTO) {
            val uri = pendingMistakeCameraUri ?: data?.data
            pendingMistakeCameraUri = null
            if (uri != null) scanMistakePhotoIntoFsrs(uri)
        } else if (requestCode == REQ_PICK_MISTAKE_PHOTO) {
            val uri = data?.data ?: return
            scanMistakePhotoIntoFsrs(uri)
        }
    }

    private fun scanMistakePhotoIntoFsrs(uri: Uri) {
        workingBusy = true
        lastPhotoScanNote = "正在视觉识别错题、提炼 IF-THEN 与出变式题…"
        pushStateAsync()
        YumaoApiAgent.extractPhotoMistakeAndVariantAsync(this, uri, "拍照秒扫错题本") { ok, msg, asset ->
            main.post {
                workingBusy = false
                lastPhotoScanNote = if (ok && asset != null) {
                    "✓ $msg｜规则：${asset.ifThenRule}｜变式：${asset.variantQuestion}"
                } else {
                    "⚠️ $msg"
                }
                Toast.makeText(this@QuizStudioActivity, msg, Toast.LENGTH_LONG).show()
                pushStateAsync()
            }
        }
    }

    private fun loadUriTextIntoComposerAsync(uri: Uri) {
        val app = applicationContext ?: this
        workingBusy = true
        pushStateAsync()
        bgExec.execute {
            val (bankTitle, text, isPdf) = runCatching {
                QuizBankImportHelper.readDocumentTextSync(app, uri)
            }.getOrElse {
                Triple("导入题库", "", false)
            }
            workingBusy = false
            val jsTitle = AnchorJson.encode(bankTitle)
            val jsText = AnchorJson.encode(text.take(24_000))
            val note = when {
                text.isBlank() && isPdf -> "PDF 未抽取出文字（可能是纯图片扫描件）"
                text.isBlank() -> "读取文件为空"
                else -> "已读取 ${text.length} 字（来自 $bankTitle），可先点「本地试解析」或直接入库"
            }
            main.post {
                if (webReady && !isDestroyed) {
                    webView.evaluateJavascript("window.onFileLoaded($jsTitle, $jsText)", null)
                }
                Toast.makeText(this@QuizStudioActivity, note, Toast.LENGTH_LONG).show()
                pushStateAsync()
            }
        }
    }

    private fun pushStateAsync() {
        if (isFinishing || isDestroyed || bgExec.isShutdown) return
        val app = applicationContext ?: this
        bgExec.execute {
            runCatching {
                val db = YumaoDb.get(app)
                val banks = db.listQuizBanksSummary()
                val totalAll = banks.sumOf { it.totalCount }
                val totalMistakes = banks.sumOf { it.mistakeCount }
                val (rows, matchedTotal) = db.listQuizQuestionsPaged(
                    bankFilter = bankFilter,
                    mistakesOnly = mistakesOnly,
                    query = searchQuery,
                    offset = pageIndex * pageSize,
                    limit = pageSize,
                )
                val totalPages = ((matchedTotal + pageSize - 1) / pageSize).coerceAtLeast(1)
                if (pageIndex >= totalPages) pageIndex = totalPages - 1
                val (fsrsTotal, fsrsDue, ifThenCount) = db.countFsrsAssetsSummary()
                val fsrsRows = db.listAllFsrsAssets(40)
                val now = System.currentTimeMillis()

                val payload = linkedMapOf<String, Any?>(
                    "busy" to workingBusy,
                    "apiConfigured" to YumaoPrefs.apiKey(app).isNotBlank(),
                    "apiModel" to YumaoPrefs.apiModel(app),
                    "apiFallbackModel" to YumaoPrefs.apiFallbackModel(app),
                    "totalAll" to totalAll,
                    "totalMistakes" to totalMistakes,
                    "bankFilter" to bankFilter,
                    "mistakesOnly" to mistakesOnly,
                    "searchQuery" to searchQuery,
                    "pageIndex" to pageIndex,
                    "totalPages" to totalPages,
                    "matchedTotal" to matchedTotal,
                    "pcQuizTotal" to YumaoPrefs.lastKnownPcQuizTotal(app),
                    "lastPhotoScanNote" to lastPhotoScanNote,
                    "fsrsTotal" to fsrsTotal,
                    "fsrsDue" to fsrsDue,
                    "ifThenCount" to ifThenCount,
                    "fsrsAssets" to fsrsRows.map { a ->
                        linkedMapOf(
                            "id" to a.id,
                            "kindLabel" to a.kind.label,
                            "topic" to a.topic,
                            "promptStem" to a.promptStem,
                            "variantQuestion" to a.variantQuestion,
                            "expectedAnswer" to a.expectedAnswer,
                            "ifThenRule" to a.ifThenRule,
                            "stabilityHours" to a.stabilityHours.toInt(),
                            "reps" to a.reps,
                            "dueNow" to (a.nextDueWallMs <= now),
                        )
                    },
                    "banks" to banks.map { b ->
                        linkedMapOf(
                            "bankName" to b.bankName,
                            "totalCount" to b.totalCount,
                            "mistakeCount" to b.mistakeCount,
                        )
                    },
                    "rows" to rows.map { r ->
                        linkedMapOf(
                            "id" to r.id,
                            "bankName" to r.bankName,
                            "topic" to r.topic,
                            "stem" to r.stem,
                            "options" to r.options,
                            "answer" to r.answer,
                            "analysis" to r.analysis,
                            "wrongCount" to r.wrongCount,
                        )
                    },
                )
                val json = AnchorJson.encode(payload)
                main.post {
                    if (webReady && !isDestroyed) {
                        webView.evaluateJavascript("window.renderQuizStudioState($json)", null)
                    }
                }
            }
        }
    }

    private inner class QuizStudioBridge {
        @JavascriptInterface
        fun goBack() {
            main.post { finish() }
        }

        @JavascriptInterface
        fun pickDocumentFile() {
            main.post {
                runCatching {
                    val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "*/*"
                        putExtra(
                            Intent.EXTRA_MIME_TYPES,
                            arrayOf("application/pdf", "text/plain", "text/markdown", "application/json"),
                        )
                    }
                    startActivityForResult(i, REQ_PICK_DOC)
                }.onFailure {
                    Toast.makeText(this@QuizStudioActivity, "无法打开文件选择器：${it.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }

        @JavascriptInterface
        fun previewLocalParse(bankName: String, rawText: String) {
            val out = QuizDocumentParserEngine.parseRawText(
                rawText,
                bankName.trim().ifBlank { "手动导入题库" },
            )
            val previewObj = linkedMapOf<String, Any?>(
                "count" to out.questions.size,
                "skipped" to out.skippedCount,
                "diagnostic" to out.diagnostic,
                "samples" to out.questions.take(3).map { q ->
                    linkedMapOf("stem" to q.stem.take(90), "answer" to q.answer, "optCount" to q.options.size)
                },
            )
            val json = AnchorJson.encode(previewObj)
            main.post {
                if (webReady && !isDestroyed) {
                    webView.evaluateJavascript("window.onParsePreview($json)", null)
                }
            }
        }

        @JavascriptInterface
        fun commitLocalImport(bankName: String, rawText: String) {
            val app = applicationContext ?: this@QuizStudioActivity
            val cleanBank = bankName.trim().ifBlank { "手动导入题库" }
            val out = QuizDocumentParserEngine.parseRawText(rawText, cleanBank)
            if (out.questions.isEmpty()) {
                main.post {
                    Toast.makeText(
                        this@QuizStudioActivity,
                        "未识别到题目（${out.diagnostic}），可点「API 智能清洗入库」",
                        Toast.LENGTH_LONG,
                    ).show()
                }
                return
            }
            bgExec.execute {
                YumaoDb.get(app).upsertQuizQuestions(out.bankName, out.questions)
                LifeLedgerExporter.autoExportTodayAsync(app)
                main.post {
                    Toast.makeText(
                        this@QuizStudioActivity,
                        "✓ 已入库 ${out.questions.size} 道题到「${out.bankName}」",
                        Toast.LENGTH_LONG,
                    ).show()
                    pushStateAsync()
                }
            }
        }

        @JavascriptInterface
        fun importViaApiCleaning(bankName: String, rawText: String) {
            val app = applicationContext ?: this@QuizStudioActivity
            if (YumaoPrefs.apiKey(app).isBlank()) {
                main.post {
                    Toast.makeText(this@QuizStudioActivity, "请先在「AI参谋 → API配置」填入 API Key", Toast.LENGTH_LONG).show()
                }
                return
            }
            val cleanBank = bankName.trim().ifBlank { "API清洗题库" }
            val chunks = QuizDocumentParserEngine.chunkRawTextForApiCleaning(rawText, 3000)
            if (chunks.isEmpty()) return
            workingBusy = true
            pushStateAsync()
            bgExec.execute {
                val collected = ArrayList<OfflineSeedBank.SeedQuestion>()
                for (chunk in chunks.take(3)) {
                    collected.addAll(YumaoApiAgent.extractQuizzesFromRawTextSync(app, chunk, cleanBank))
                }
                workingBusy = false
                if (collected.isNotEmpty()) {
                    YumaoDb.get(app).upsertQuizQuestions(cleanBank, collected)
                    LifeLedgerExporter.autoExportTodayAsync(app)
                }
                main.post {
                    val msg = if (collected.isNotEmpty()) {
                        "✓ API 智能清洗并导入 ${collected.size} 题到「$cleanBank」"
                    } else {
                        "API 未抽取出标准选择题（请检查模型是否可用或先点本地试解析）"
                    }
                    Toast.makeText(this@QuizStudioActivity, msg, Toast.LENGTH_LONG).show()
                    pushStateAsync()
                }
            }
        }

        @JavascriptInterface
        fun setFilter(bank: String, onlyMistakes: Boolean, query: String, page: Int) {
            bankFilter = bank.trim()
            mistakesOnly = onlyMistakes
            searchQuery = query.trim()
            pageIndex = page.coerceAtLeast(0)
            pushStateAsync()
        }

        @JavascriptInterface
        fun markMastered(id: String) {
            val app = applicationContext ?: this@QuizStudioActivity
            bgExec.execute {
                YumaoDb.get(app).resetQuizWrongCount(id)
                LifeLedgerExporter.autoExportTodayAsync(app)
                main.post {
                    Toast.makeText(this@QuizStudioActivity, "✓ 已移出错题重点（错题计数归零）", Toast.LENGTH_SHORT).show()
                    pushStateAsync()
                }
            }
        }

        @JavascriptInterface
        fun deleteQuestion(id: String) {
            val app = applicationContext ?: this@QuizStudioActivity
            bgExec.execute {
                YumaoDb.get(app).deleteQuizQuestion(id)
                main.post {
                    Toast.makeText(this@QuizStudioActivity, "已删除该题", Toast.LENGTH_SHORT).show()
                    pushStateAsync()
                }
            }
        }

        @JavascriptInterface
        fun deleteBank(bankName: String) {
            val app = applicationContext ?: this@QuizStudioActivity
            bgExec.execute {
                YumaoDb.get(app).deleteQuizBank(bankName)
                if (bankFilter == bankName) bankFilter = ""
                main.post {
                    Toast.makeText(this@QuizStudioActivity, "已删除题库「$bankName」", Toast.LENGTH_SHORT).show()
                    pushStateAsync()
                }
            }
        }

        @JavascriptInterface
        fun critiqueInApiCoach(id: String) {
            val app = applicationContext ?: this@QuizStudioActivity
            bgExec.execute {
                val (rows, _) = YumaoDb.get(app).listQuizQuestionsPaged(query = "", offset = 0, limit = 40)
                val q = rows.firstOrNull { it.id == id }
                val prompt = if (q != null) {
                    val opts = q.options.mapIndexed { i, o -> "${'A' + i}. $o" }.joinToString("\n")
                    "【题库错题深度追问】这题我之前错了 ${q.wrongCount} 次，请先问我卡在哪一步再拆解正确逻辑：\n\n【${q.topic}】${q.stem}\n$opts\n参考答案：${q.answer}\n原解析：${q.analysis}"
                } else {
                    "请追问我刚才卡壳的一道错题。"
                }
                main.post {
                    startActivity(
                        Intent(this@QuizStudioActivity, ApiCoachActivity::class.java).apply {
                            putExtra(ApiCoachActivity.EXTRA_MISTAKE_CRITIQUE_PROMPT, prompt)
                        },
                    )
                }
            }
        }

        @JavascriptInterface
        fun syncPcQuizBank() {
            val app = applicationContext ?: this@QuizStudioActivity
            main.post {
                workingBusy = true
                lastPhotoScanNote = "正在从电脑千题库增量拉取真题…"
                pushStateAsync()
            }
            TailscaleBridgeClient.syncFullQuizBankFromPcAsync(
                context = app,
                resetCursor = false,
                onProgress = { imported, total ->
                    main.post {
                        lastPhotoScanNote = "已拉取 $imported 题（PC 共 $total 题）…"
                        pushStateAsync()
                    }
                },
                onDone = { _, msg ->
                    main.post {
                        workingBusy = false
                        lastPhotoScanNote = msg
                        Toast.makeText(this@QuizStudioActivity, msg, Toast.LENGTH_LONG).show()
                        pushStateAsync()
                    }
                },
            )
        }

        @JavascriptInterface
        fun startPracticeDrill() {
            main.post {
                startActivity(
                    Intent(this@QuizStudioActivity, QuizGateActivity::class.java).apply {
                        putExtra(QuizGateActivity.EXTRA_REVIEW_ONLY, true)
                        putExtra(QuizGateActivity.EXTRA_TARGET_COUNT, 3)
                    },
                )
            }
        }

        @JavascriptInterface
        fun captureMistakePhoto() {
            main.post {
                val hw = AnchorLiveSignalSensor.collectCachedFast(this@QuizStudioActivity)
                if (hw.cameraBusy || hw.effectiveCamera) {
                    Toast.makeText(this@QuizStudioActivity, "检测到 Live 正在用摄像头，建议先关 Live 画面或点右侧选相册图", Toast.LENGTH_LONG).show()
                }
                AnchorA11yService.armOwnTransitionGrace(4_000L)
                WindowOverlayGuard.dismissCapsule()
                val outUri = ScreenshotHandoffHelper.createCameraCaptureUri(this@QuizStudioActivity)
                pendingMistakeCameraUri = outUri
                YumaoPrefs.armConnectingProtectWindow(this@QuizStudioActivity, 45)
                val camIntent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                    if (outUri != null) {
                        putExtra(MediaStore.EXTRA_OUTPUT, outUri)
                        clipData = ClipData.newRawUri("yumao_mistake", outUri)
                        addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                }
                runCatching { startActivityForResult(camIntent, REQ_CAPTURE_MISTAKE_PHOTO) }.onFailure {
                    Toast.makeText(this@QuizStudioActivity, "未检测到相机，请点右侧选图", Toast.LENGTH_SHORT).show()
                }
            }
        }

        @JavascriptInterface
        fun pickMistakePhoto() {
            main.post {
                YumaoPrefs.armConnectingProtectWindow(this@QuizStudioActivity, 45)
                val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "image/*"
                }
                runCatching { startActivityForResult(pick, REQ_PICK_MISTAKE_PHOTO) }.onFailure {
                    Toast.makeText(this@QuizStudioActivity, "未检测到相册选择器", Toast.LENGTH_SHORT).show()
                }
            }
        }

        @JavascriptInterface
        fun reviewFsrsAsset(id: String, gradeCode: String) {
            val app = applicationContext ?: this@QuizStudioActivity
            bgExec.execute {
                val db = YumaoDb.get(app)
                val item = db.listAllFsrsAssets(100).firstOrNull { it.id == id } ?: return@execute
                val rating = when (gradeCode.lowercase()) {
                    "again" -> FsrsRating.AGAIN
                    "hard" -> FsrsRating.HARD
                    "easy" -> FsrsRating.EASY
                    else -> FsrsRating.GOOD
                }
                val updated = UnifiedFsrsMemoryEngine.scheduleNext(item, rating, System.currentTimeMillis())
                db.upsertFsrsAsset(updated)
                main.post {
                    Toast.makeText(this@QuizStudioActivity, "FSRS 已排期：下次约 ${updated.stabilityHours.toInt()} 小时后回马枪", Toast.LENGTH_SHORT).show()
                    pushStateAsync()
                }
            }
        }
    }

    companion object {
        private const val REQ_PICK_DOC = 8301
        private const val REQ_CAPTURE_MISTAKE_PHOTO = 8302
        private const val REQ_PICK_MISTAKE_PHOTO = 8303
        const val EXTRA_MISTAKES_ONLY = "mistakes_only"
    }
}
