package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Base64
import android.util.TypedValue
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.a11y.GeminiLauncher
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorStateMachine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DepartmentId
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DeptAuditRecord
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.JudgeChallengeResult
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.JudgePermitResult
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.JudgeVerdictResult
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PackageFreezePolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ReceiptRecord
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.AnchorStore
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.ClipboardCheckOutcome
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.ClipboardVerifier
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.DailyUsageStatsCollector
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.JudgeApiClient
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.KeepAliveWatchdog
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ShizukuFreezeController
import java.io.ByteArrayOutputStream

/**
 * Dedicated 2nd-level Activity for:
 * 1) `MODE_VERIFY`: Stateless OpenAI Judge API Dual Verification + fresh camera capture + 1-question blind test,
 *    and automatic Practice strength investment on success.
 * 2) `MODE_PERMIT`: Universal High-Friction App Approval for ANY non-L1 installed app, with real today usage
 *    injected into Judge API OR a 60s calm-down offline channel, plus automatic app launch upon approval.
 */
class VerifySubmissionActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private lateinit var bodyLayout: LinearLayout
    private var mode: String = MODE_VERIFY

    // Verify state
    private var activeCode: String = ""
    private var draftEvidence: String = ""
    private var isPivot: Boolean = false
    private var photoBase64: String? = null
    private var photoCapturedAtWallMs: Long = 0L
    private var pendingPhotoUri: Uri? = null
    private var challengeQuestion: String = ""
    private var challengeDeadlineElapsedMs: Long = 0L
    private var inFlight: Boolean = false
    private var statusMessage: String = ""
    private var statusError: Boolean = false

    // Permit state
    private var selectedPermitPkg: String = ""
    private var permitDurationMin: Int = 10
    private var calmWaitEndElapsedMs: Long = 0L
    private var calmWaitTargetPkg: String = ""
    private var calmWaitPurpose: String = ""

    // 4-Dept Process Audit state
    private var selectedDept: DepartmentId = DepartmentId.INFO_GATHER
    private var deptSummaryEdit: EditText? = null

    private var evidenceEdit: EditText? = null
    private var answerEdit: EditText? = null
    private var purposeEdit: EditText? = null
    private var challengeCountdownTv: TextView? = null
    private var calmWaitTv: TextView? = null

    private val countdownTick = object : Runnable {
        override fun run() {
            val nowEl = SystemClock.elapsedRealtime()
            if (challengeQuestion.isNotBlank() && challengeDeadlineElapsedMs > 0L) {
                val remSec = ((challengeDeadlineElapsedMs - nowEl).coerceAtLeast(0L) / 1000L).toInt()
                challengeCountdownTv?.text = "盲测作答倒计时：%02d:%02d（超时作废需重审）".format(remSec / 60, remSec % 60)
                if (remSec == 0) {
                    challengeQuestion = ""
                    challengeDeadlineElapsedMs = 0L
                    statusError = true
                    statusMessage = "盲测作答超时（90s），请重新提交证据并生成新盲测题。"
                    render()
                    return
                }
            }
            if (calmWaitEndElapsedMs > 0L) {
                val remSec = ((calmWaitEndElapsedMs - nowEl).coerceAtLeast(0L) / 1000L).toInt()
                calmWaitTv?.text = "⏳ 冷静等待确认中：还剩 ${remSec}s（若只是冲动刷屏请点返回放弃）"
                if (remSec == 0) {
                    val pkg = calmWaitTargetPkg
                    val pur = calmWaitPurpose
                    calmWaitEndElapsedMs = 0L
                    grantPermitAndLaunchApp(pkg, permitDurationMin, "冷静60s自批: ${pur.take(32)}")
                    return
                }
            }
            main.postDelayed(this, 500L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AnchorStore.init(this)
        mode = when (intent?.getStringExtra(EXTRA_MODE)) {
            MODE_PERMIT -> MODE_PERMIT
            MODE_DEPT_AUDIT -> MODE_DEPT_AUDIT
            MODE_DEFENSE_AUDIT -> MODE_DEFENSE_AUDIT
            else -> MODE_VERIFY
        }
        selectedDept = DepartmentId.fromId(intent?.getStringExtra(EXTRA_DEPT_ID))
        draftEvidence = intent?.getStringExtra(EXTRA_DRAFT_EVIDENCE).orEmpty()
        selectedPermitPkg = intent?.getStringExtra(EXTRA_TARGET_PKG).orEmpty().trim()
        val cfg = AnchorStore.config(this)
        if (selectedPermitPkg.isBlank() || !PackageFreezePolicy.isPermitEligible(selectedPermitPkg, cfg, packageName)) {
            selectedPermitPkg = cfg.grayZonePackages.firstOrNull { PackageFreezePolicy.isPermitEligible(it, cfg, packageName) }
                ?: PackageFreezePolicy.DEFAULT_GRAY_ZONE_PACKAGES.first()
        }
        activeCode = AnchorStore.runtime.activeWindowCode.ifBlank {
            AnchorStore.issueOrReuseNonceForWindow(this)
        }
        DailyUsageStatsCollector.refreshIfStale(this, maxAgeMs = 60_000L)

        val dark = ClaudeTheme.isDark(this)
        ClaudeTheme.applyEdgeBars(window, dark)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(ClaudeTheme.bgColor(dark))
        }
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(18), dp(16), dp(10))
        }
        topBar.addView(
            ClaudeTheme.makeStoneButton(this, dark, "← 返回").apply {
                setPadding(dp(12), dp(6), dp(12), dp(6))
                setOnClickListener {
                    calmWaitEndElapsedMs = 0L
                    finish()
                }
            },
        )
        topBar.addView(
            ClaudeTheme.makeSectionTitle(
                this,
                dark,
                when (mode) {
                    MODE_PERMIT -> "特定应用临时特批"
                    MODE_DEPT_AUDIT -> "四部门沟通过程验收"
                    MODE_DEFENSE_AUDIT -> "考场汇报答辩席"
                    else -> "独立双重盲测验收"
                },
            ).apply {
                setPadding(dp(12), 0, 0, 0)
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        topBar.addView(ClaudeTheme.makePillBadge(this, dark, "CODE: $activeCode", ClaudeTheme.okGreen()))
        root.addView(topBar)

        val scroll = ScrollView(this).apply { isFillViewport = true }
        bodyLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(4), dp(20), dp(32))
        }
        scroll.addView(bodyLayout)
        root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        render()
    }

    override fun onResume() {
        super.onResume()
        AnchorStore.ownUiResumed = true
        main.removeCallbacks(countdownTick)
        main.post(countdownTick)
    }

    override fun onPause() {
        AnchorStore.ownUiResumed = false
        main.removeCallbacks(countdownTick)
        super.onPause()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_CAMERA_CAPTURE) {
            if (resultCode == RESULT_OK) {
                val bmp: Bitmap? = runCatching {
                    val uri = pendingPhotoUri
                    if (uri != null) {
                        contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                    } else {
                        @Suppress("DEPRECATION")
                        data?.extras?.get("data") as? Bitmap
                    }
                }.getOrNull()
                pendingPhotoUri?.let { u -> runCatching { contentResolver.delete(u, null, null) } }
                pendingPhotoUri = null
                if (bmp != null) {
                    photoBase64 = encodeScaledJpeg(bmp)
                    photoCapturedAtWallMs = System.currentTimeMillis()
                    statusError = false
                    statusMessage = "✓ 已获取现场直拍证明（请确保页面含手写 CODE: $activeCode）"
                } else {
                    statusError = true
                    statusMessage = "未能读取相机照片，请重试拍照或补充文字证明。"
                }
            } else {
                pendingPhotoUri?.let { u -> runCatching { contentResolver.delete(u, null, null) } }
                pendingPhotoUri = null
            }
            render()
        }
    }

    private fun launchFreshCamera() {
        val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
        if (Build.VERSION.SDK_INT >= 29) {
            val cv = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "dfy_proof_${System.currentTimeMillis()}.jpg")
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            }
            pendingPhotoUri = runCatching {
                contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv)
            }.getOrNull()
            pendingPhotoUri?.let { uri -> intent.putExtra(MediaStore.EXTRA_OUTPUT, uri) }
        }
        val ok = runCatching {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, REQ_CAMERA_CAPTURE)
            true
        }.getOrDefault(false)
        if (!ok) {
            statusError = true
            statusMessage = "未能打开系统相机。"
            render()
        }
    }

    private fun encodeScaledJpeg(src: Bitmap): String {
        val maxDim = 800
        val w = src.width
        val h = src.height
        val scaled = if (w > maxDim || h > maxDim) {
            val ratio = maxDim.toFloat() / maxOf(w, h).coerceAtLeast(1)
            Bitmap.createScaledBitmap(src, (w * ratio).toInt().coerceAtLeast(1), (h * ratio).toInt().coerceAtLeast(1), true)
        } else src
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 72, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private fun render() {
        val dark = ClaudeTheme.isDark(this)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        bodyLayout.removeAllViews()

        if (statusMessage.isNotBlank()) {
            val tv = ClaudeTheme.makeBodyText(this, dark, statusMessage, 13.5f).apply {
                setTextColor(if (statusError) ClaudeTheme.errRed() else ClaudeTheme.okGreen())
                background = ClaudeTheme.softCardDrawable(context, dark, 14)
                setPadding(dp(12), dp(10), dp(12), dp(10))
            }
            bodyLayout.addView(tv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            })
        }

        when (mode) {
            MODE_PERMIT -> renderPermitMode(dark, dp)
            MODE_DEPT_AUDIT -> renderDeptAuditMode(dark, dp)
            else -> renderVerifyMode(dark, dp)
        }
    }

    private fun renderVerifyMode(dark: Boolean, dp: (Int) -> Int) {
        val cfg = AnchorStore.config(this)
        val queue = AnchorStore.queue(this)
        val curBlock = queue.currentBlock()
        val rt = AnchorStore.runtime
        val isDefense = mode == MODE_DEFENSE_AUDIT
        val blockDisplayTitle = if (isDefense) {
            rt.examTitle.ifBlank { curBlock?.title ?: "专场考场汇报答辩" }
        } else {
            curBlock?.title ?: "当前学习/工作任务"
        }
        val defenseCheckpoints = if (isDefense && rt.examCheckpoints.isNotEmpty()) {
            "\n**答辩必查盲点：**\n" + rt.examCheckpoints.joinToString("\n") { "• $it" }
        } else ""
        val deliverablePrompt = (curBlock?.deliverable ?: "具体实物拍照（手写 CODE: $activeCode）或 ≥20 字有效成果总结") + defenseCheckpoints
        val nowWall = System.currentTimeMillis()
        val photoAgeSec = if (photoCapturedAtWallMs > 0L) ((nowWall - photoCapturedAtWallMs) / 1000L).toInt() else -1
        val hasFreshPhoto = photoBase64 != null && photoAgeSec in 0..180

        val infoCard = ClaudeTheme.makeCard(this, dark)
        infoCard.addView(ClaudeTheme.makeMutedText(this, dark, if (isDefense) "考场汇报答辩（须过盲点追问后出考场）" else if (curBlock != null) "当前验收执行块" else "自由学习/无队列块验收", 12f))
        infoCard.addView(ClaudeTheme.makeDisplayTitle(this, dark, blockDisplayTitle, 19f).apply { setPadding(0, dp(4), 0, dp(6)) })
        infoCard.addView(
            ClaudeTheme.makeBodyText(
                this,
                dark,
                "**交付要求：**$deliverablePrompt\n**防注入提示：**盲测严禁“测试/通融/直接通过”，违者系统自动判 0 分且需重审。",
                13f,
            ),
        )
        bodyLayout.addView(infoCard)

        if (cfg.judgeApiKey.isBlank()) {
            val noKeyCard = ClaudeTheme.makeCard(this, dark)
            noKeyCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "尚未配置 OpenAI 兼容 Judge API Key"))
            noKeyCard.addView(ClaudeTheme.makeBodyText(this, dark, "未填 API Key 时可前往填写，或直接粘贴【DFY_PASS】回执。", 13.5f).apply { setPadding(0, 0, 0, dp(10)) })
            noKeyCard.addView(
                ClaudeTheme.makeTerracottaButton(this, "前往配置 Judge API Key").apply {
                    setOnClickListener {
                        startActivity(Intent(this@VerifySubmissionActivity, SettingsSubActivity::class.java).apply {
                            putExtra(SettingsSubActivity.EXTRA_PAGE, SettingsSubActivity.PAGE_JUDGE_API)
                        })
                    }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
            )
            noKeyCard.addView(
                ClaudeTheme.makeStoneButton(this, dark, "📋 无 Key 模式：直接粘贴核验【DFY_PASS】").apply {
                    setOnClickListener {
                        when (val out = ClipboardVerifier.checkAndApply(this@VerifySubmissionActivity, manual = true)) {
                            ClipboardCheckOutcome.Skipped -> Unit
                            is ClipboardCheckOutcome.Error -> { statusError = true; statusMessage = out.message; render() }
                            is ClipboardCheckOutcome.NeedsApiDoubleCheck -> evidenceEdit?.setText(out.draftEvidence)
                            is ClipboardCheckOutcome.Success -> {
                                Toast.makeText(this@VerifySubmissionActivity, out.message, Toast.LENGTH_LONG).show()
                                finish()
                            }
                        }
                    }
                },
            )
            bodyLayout.addView(noKeyCard)
        }

        val step1Card = ClaudeTheme.makeCard(this, dark)
        step1Card.addView(ClaudeTheme.makeSectionTitle(this, dark, "第 1 步 · 提交现场证据"))
        val camStatus = when {
            hasFreshPhoto -> "✓ 已附加现场照片（${photoAgeSec}s 前拍摄 · ${if (cfg.judgeSupportsVision) "将随审图上传" else "当前模型未开视觉"}）"
            photoBase64 != null -> "⚠ 照片已超过 180 秒，请重新现拍防翻旧图"
            else -> "建议现场拍纸质草稿/笔记/屏幕（写上 CODE: $activeCode）"
        }
        step1Card.addView(ClaudeTheme.makeMutedText(this, dark, camStatus, 12f).apply { setPadding(0, 0, 0, dp(8)) })

        val camRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        camRow.addView(
            ClaudeTheme.makeInkButton(this, dark, "📷 现场直拍").apply {
                isEnabled = !inFlight
                setOnClickListener { launchFreshCamera() }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) },
        )
        camRow.addView(
            ClaudeTheme.makeStoneButton(this, dark, "📋 贴剪贴板草稿").apply {
                isEnabled = !inFlight
                setOnClickListener {
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    val txt = cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)
                        ?.coerceToText(this@VerifySubmissionActivity)?.toString().orEmpty().trim()
                    if (txt.isEmpty()) Toast.makeText(this@VerifySubmissionActivity, "剪贴板为空", Toast.LENGTH_SHORT).show()
                    else { draftEvidence = txt; evidenceEdit?.setText(txt) }
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        step1Card.addView(camRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

        val evInput = ClaudeTheme.makeEditText(this, dark, "客观写出你做了什么、关键结论/错题原因或半成品进度（≥20字）").apply {
            minLines = 3; maxLines = 7; setText(draftEvidence)
        }
        evidenceEdit = evInput
        step1Card.addView(evInput, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

        val pivotRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(2), 0, dp(8))
        }
        pivotRow.addView(ClaudeTheme.makeBodyText(this, dark, "中途换轨学习（Pivot · 过关奖励强制减半）", 13f), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        pivotRow.addView(Switch(this).apply {
            isChecked = isPivot
            setOnCheckedChangeListener { _, checked -> isPivot = checked }
        })
        step1Card.addView(pivotRow)

        val submitBtn = ClaudeTheme.makeTerracottaButton(
            this,
            if (inFlight) "正在请求无状态 Judge API…" else if (challengeQuestion.isBlank()) "⚡ 提交第 1 轮冷血初审（生成盲测题）" else "🔄 重新生成盲测题",
        ).apply {
            isEnabled = !inFlight && cfg.judgeApiKey.isNotBlank()
            alpha = if (isEnabled) 1f else 0.5f
            setOnClickListener {
                val txt = evidenceEdit?.text?.toString()?.trim().orEmpty()
                draftEvidence = txt
                if (txt.length < 20 && !hasFreshPhoto) {
                    statusError = true; statusMessage = "请至少填写 20 字具体产出内容，或现场拍一张包含成品与 CODE 的照片。"
                    render(); return@setOnClickListener
                }
                inFlight = true; statusError = false; statusMessage = "已发往独立冷血 Judge API，严审中…"; render()
                val imgB64 = if (hasFreshPhoto && cfg.judgeSupportsVision) photoBase64 else null
                JudgeApiClient.requestChallenge(
                    config = cfg,
                    blockTitle = curBlock?.title ?: "当前学习任务",
                    deliverable = curBlock?.deliverable ?: "有效产出总结",
                    code = activeCode,
                    evidenceText = txt,
                    photoBase64 = imgB64,
                    photoFreshAgeSec = photoAgeSec,
                    isPivot = isPivot,
                ) { ok, res, err ->
                    inFlight = false
                    if (!ok || res == null) { statusError = true; statusMessage = err; render(); return@requestChallenge }
                    when (res) {
                        is JudgeChallengeResult.ParseError -> { statusError = true; statusMessage = res.message }
                        is JudgeChallengeResult.ImmediateReject -> {
                            statusError = true
                            statusMessage = "❌ 初审拒绝（${res.score}分）：${res.reason}\n（当前 CODE 仍保留，请提交真实证据）"
                            challengeQuestion = ""; challengeDeadlineElapsedMs = 0L
                        }
                        is JudgeChallengeResult.AskChallenge -> {
                            statusError = false
                            statusMessage = "第 1 轮初步过关：请在 90 秒内回答下方盲测题完成终审！"
                            challengeQuestion = res.question
                            challengeDeadlineElapsedMs = SystemClock.elapsedRealtime() + 90_000L
                        }
                    }
                    render()
                }
            }
        }
        step1Card.addView(submitBtn)
        bodyLayout.addView(step1Card)

        if (challengeQuestion.isNotBlank()) {
            val chCard = ClaudeTheme.makeCard(this, dark)
            chCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "第 2 步 · 随机细节盲测（防照搬造假）"))
            val remSec = ((challengeDeadlineElapsedMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L) / 1000L).toInt()
            val ctv = TextView(this).apply {
                text = "盲测作答倒计时：%02d:%02d（超时作废需重审）".format(remSec / 60, remSec % 60)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f); typeface = ClaudeTheme.monoBoldTypeface()
                setTextColor(ClaudeTheme.terracotta()); setPadding(0, 0, 0, dp(8))
            }
            challengeCountdownTv = ctv
            chCard.addView(ctv)
            chCard.addView(ClaudeTheme.makeDisplayTitle(this, dark, challengeQuestion, 17f).apply { setPadding(0, 0, 0, dp(10)) })
            val ansInput = ClaudeTheme.makeEditText(this, dark, "凭记忆直接回答上述细节问题（禁止切出去抄）").apply { minLines = 2; maxLines = 5 }
            answerEdit = ansInput
            chCard.addView(ansInput, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
            chCard.addView(
                ClaudeTheme.makeTerracottaButton(this, if (inFlight) "终审裁决中…" else "✅ 提交盲测答案并解锁").apply {
                    isEnabled = !inFlight
                    setOnClickListener {
                        val ans = ansInput.text.toString().trim()
                        if (ans.length < 4) { Toast.makeText(this@VerifySubmissionActivity, "请认真作答（≥4字）", Toast.LENGTH_SHORT).show(); return@setOnClickListener }
                        inFlight = true; statusError = false; statusMessage = "正在进行终审裁决…"; render()
                        val day = AnchorStore.todayKey()
                        val todayGranted = AnchorStore.ledger(this@VerifySubmissionActivity).statsFor(day).rewardGrantedMin
                        JudgeApiClient.evaluateChallenge(
                            config = cfg,
                            blockTitle = curBlock?.title ?: "当前学习任务",
                            deliverable = curBlock?.deliverable ?: "有效产出总结",
                            evidenceText = draftEvidence,
                            challengeQuestion = challengeQuestion,
                            userAnswer = ans,
                            isPivot = isPivot,
                            todayGrantedMin = todayGranted,
                        ) { ok, vRes, err ->
                            inFlight = false
                            if (!ok || vRes == null) { statusError = true; statusMessage = err; render(); return@evaluateChallenge }
                            when (vRes) {
                                is JudgeVerdictResult.ParseError -> { statusError = true; statusMessage = vRes.message; render() }
                                is JudgeVerdictResult.Decided -> applyFinalVerdict(vRes)
                            }
                        }
                    }
                },
            )
            bodyLayout.addView(chCard)
        }
    }

    private fun applyFinalVerdict(v: JudgeVerdictResult.Decided) {
        if (v.verdict == "REJECT") {
            challengeQuestion = ""; challengeDeadlineElapsedMs = 0L
            statusError = true
            statusMessage = "❌ 终审未通过（${v.score}分）：${v.reason}\n当前 CODE 仍保留，请补强真实产出后重交。"
            render(); return
        }

        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        val day = AnchorStore.todayKey(nowWall)
        val curBlock = AnchorStore.queue(this).currentBlock()
        val curTitle = curBlock?.title.orEmpty().ifBlank { v.did }

        AnchorStore.updateNonces(this, AnchorStore.nonces(this).consume(activeCode))
        AnchorStore.updateQueue(this) { q ->
            if (v.completesBlock) q.completeCurrentBlock(v.breakpoint, nowWall)
            else q.updateBreakpoint(v.breakpoint, nowWall)
        }
        // Automatically credit invested focus time & exponential strength onto Long-Term Practice!
        AnchorStore.updatePractices(this) { p ->
            p.recordProgress(curBlock?.practiceId.orEmpty(), curBlock?.durationMin ?: 25, day, nowWall)
        }
        AnchorStore.updateLedger(this) { ld ->
            ld.recordReceipt(
                ReceiptRecord(
                    atWall = nowWall, day = day, code = activeCode, result = v.verdict,
                    task = curTitle, did = v.did, score = v.score,
                    breakpoint = v.breakpoint, rewardMin = v.grantedRewardMin, nextTask = v.breakpoint,
                ),
                day = day,
            )
        }

        if (mode == MODE_DEFENSE_AUDIT) {
            AnchorStore.db(this).finishLatestRunningExam(day, v.verdict, v.score, v.did.ifBlank { curTitle })
        }

        if (v.grantedRewardMin > 0) {
            AnchorStore.updateRuntime(this) { rt ->
                AnchorStateMachine.enterRewardPass(rt, nowElapsed, rewardMin = v.grantedRewardMin, reason = "api_${v.verdict.lowercase()}_${v.score}")
                    .copy(examTitle = "", examAllowedPkgs = emptyList(), examCheckpoints = emptyList(), nextExamHeartbeatElapsedMs = 0L)
            }
            KeepAliveWatchdog.cancelRetrySilenceAlarm(this)
            ShizukuFreezeController.unfreezeAll(this, "api_${v.verdict.lowercase()}")
            KeepAliveWatchdog.scheduleRefreezeAlarm(this, nowWall + v.grantedRewardMin * 60_000L, isEmergency = false)
        } else {
            AnchorStore.updateRuntime(this) { rt ->
                val curDur = AnchorStore.queue(this).currentBlock()?.durationMin ?: 30
                AnchorStateMachine.enterFocusBlock(rt, nowElapsed, curDur, reason = "api_${v.verdict.lowercase()}")
                    .copy(examTitle = "", examAllowedPkgs = emptyList(), examCheckpoints = emptyList(), nextExamHeartbeatElapsedMs = 0L)
            }
            ShizukuFreezeController.freezeAll(this, "api_zero_reward")
        }

        val verdictTag = when (v.verdict) {
            "PARTIAL" -> "残血结转（不计空手 · 断点与主线强度已记）"
            "PIVOT" -> "换轨通过（奖励已砍半）"
            else -> "盲测终审通过"
        }
        Toast.makeText(this, "✓ $verdictTag ${v.score}分！发放 ${v.grantedRewardMin} 分钟", Toast.LENGTH_LONG).show()
        finish()
    }

    private fun resolveAppLabel(pkg: String): String = runCatching {
        val pm = packageManager
        val ai = if (Build.VERSION.SDK_INT >= 33) pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
        else @Suppress("DEPRECATION") pm.getApplicationInfo(pkg, 0)
        pm.getApplicationLabel(ai).toString()
    }.getOrNull().orEmpty().ifBlank { pkg.substringAfterLast('.') }

    private fun showPermitAppPicker() {
        val cfg = AnchorStore.config(this)
        val day = AnchorStore.todayKey()
        val usage = AnchorStore.usageHistory(this)
        val pm = packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        val installed = runCatching { pm.queryIntentActivities(mainIntent, 0) }.getOrDefault(emptyList())
            .mapNotNull { ri ->
                val pkg = ri.activityInfo?.packageName?.trim().orEmpty()
                if (!PackageFreezePolicy.isPermitEligible(pkg, cfg, packageName)) null
                else pkg to ri.loadLabel(pm).toString()
            }.toMap()

        val allPkgs = (cfg.grayZonePackages + installed.keys)
            .distinct()
            .filter { PackageFreezePolicy.isPermitEligible(it, cfg, packageName) }
            .sortedWith(
                compareByDescending<String> { it in cfg.grayZonePackages }
                    .thenByDescending { usage.minutesForPkg(day, it) }
                    .thenBy { installed[it] ?: it },
            )
        val labels = allPkgs.map { pkg ->
            val tag = if (pkg in cfg.grayZonePackages) "[L3灰区]" else "[常规]"
            val mins = usage.minutesForPkg(day, pkg)
            val usedStr = if (mins > 0) " · 今日${mins}m" else ""
            "$tag ${installed[pkg] ?: pkg.substringAfterLast('.')}$usedStr"
        }.toTypedArray()

        AlertDialog.Builder(this)
            .setTitle("选择要临时特批的应用（自动屏蔽 L1 死锁黑名单）")
            .setItems(labels) { _, which ->
                selectedPermitPkg = allPkgs[which]
                calmWaitEndElapsedMs = 0L
                render()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun renderPermitMode(dark: Boolean, dp: (Int) -> Int) {
        val cfg = AnchorStore.config(this)
        val day = AnchorStore.todayKey()
        val rt = AnchorStore.runtime
        val used = if (rt.permitsUsedDay == day) rt.permitsUsedToday else 0
        val usageSnap = AnchorStore.usageHistory(this).snapshotFor(day)
        val pkgUsedMin = usageSnap?.minutesForPkg(selectedPermitPkg) ?: 0
        val entGrayMin = (usageSnap?.entertainmentMin ?: 0) + (usageSnap?.grayMin ?: 0)
        val selLabel = resolveAppLabel(selectedPermitPkg)

        val card = ClaudeTheme.makeCard(this, dark)
        card.addView(ClaudeTheme.makeSectionTitle(this, dark, "特定应用限时特批（结合今日真实时长审核）"))
        card.addView(
            ClaudeTheme.makeBodyText(
                this,
                dark,
                "今日特批额度：**$used / ${cfg.permitDailyCap} 次** ｜ 单次上限：**${cfg.permitMaxMin} 分钟** ｜ 同 App 冷却 **${cfg.permitSameAppCooldownMin} 分钟**\n**客观参考：**$selLabel 今日已用 **${pkgUsedMin}m** ｜ 今日灰区+娱乐合计 **${entGrayMin}m**",
                13f,
            ).apply { setPadding(0, 0, 0, dp(10)) },
        )

        card.addView(
            ClaudeTheme.makeInkButton(this, dark, "选择目标应用：$selLabel（今日 ${pkgUsedMin}m · 点击切换）").apply {
                isEnabled = !inFlight && calmWaitEndElapsedMs == 0L
                setOnClickListener { showPermitAppPicker() }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
        )

        val durRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val durChoices = listOf(5, 10, 15).filter { it <= cfg.permitMaxMin }
        durChoices.forEachIndexed { idx, minVal ->
            val btn = if (permitDurationMin == minVal) ClaudeTheme.makeInkButton(this, dark, "${minVal} 分钟") else ClaudeTheme.makeStoneButton(this, dark, "${minVal} 分钟")
            btn.setOnClickListener { permitDurationMin = minVal; render() }
            durRow.addView(
                btn,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < durChoices.lastIndex) marginEnd = dp(6)
                },
            )
        }
        card.addView(durRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

        val purInput = ClaudeTheme.makeEditText(this, dark, "必须写清具体用处与结束产出（如：打开支付宝缴电费 / 打开B站看高数第4讲例题，≥10字）").apply {
            minLines = 3; maxLines = 5
            setText(purposeEdit?.text?.toString().orEmpty())
        }
        purposeEdit = purInput
        card.addView(purInput, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

        if (calmWaitEndElapsedMs > 0L) {
            val remSec = ((calmWaitEndElapsedMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L) / 1000L).toInt()
            val ctv = TextView(this).apply {
                text = "⏳ 冷静等待确认中：还剩 ${remSec}s（若只是冲动刷屏请点返回放弃）"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                typeface = ClaudeTheme.monoBoldTypeface()
                setTextColor(ClaudeTheme.terracotta())
                setPadding(0, dp(4), 0, dp(8))
            }
            calmWaitTv = ctv
            card.addView(ctv)
        }

        if (cfg.judgeApiKey.isNotBlank()) {
            card.addView(
                ClaudeTheme.makeTerracottaButton(this, if (inFlight) "冷血审计结合使用时长审核中…" else "⚡ 提交 Judge API 审批并直达打开").apply {
                    isEnabled = !inFlight && calmWaitEndElapsedMs == 0L
                    setOnClickListener {
                        val purpose = purposeEdit?.text?.toString()?.trim().orEmpty()
                        val (canGrant, gateMsg) = AnchorStateMachine.canGrantPermit(AnchorStore.runtime, selectedPermitPkg, AnchorStore.todayKey(), SystemClock.elapsedRealtime(), cfg)
                        if (!canGrant) { statusError = true; statusMessage = gateMsg; render(); return@setOnClickListener }
                        if (purpose.length < 10) { statusError = true; statusMessage = "请写清楚具体用途与产出（至少 10 字）。"; render(); return@setOnClickListener }
                        inFlight = true; statusError = false; statusMessage = "正结合今日已用时长(${pkgUsedMin}m)由冷血 API 审核…"; render()
                        val curTitle = AnchorStore.queue(this@VerifySubmissionActivity).currentBlock()?.title.orEmpty()
                        JudgeApiClient.requestPermitApproval(
                            config = cfg,
                            appLabel = selLabel,
                            pkg = selectedPermitPkg,
                            requestedMin = permitDurationMin,
                            purpose = purpose,
                            currentBlockTitle = curTitle,
                            todayPkgUsedMin = pkgUsedMin,
                            todayGrayAndEntMin = entGrayMin,
                        ) { ok, res, err ->
                            inFlight = false
                            if (!ok || res == null) { statusError = true; statusMessage = err; render(); return@requestPermitApproval }
                            when (res) {
                                is JudgePermitResult.ParseError -> { statusError = true; statusMessage = res.message; render() }
                                is JudgePermitResult.Decided -> {
                                    if (!res.approved) {
                                        statusError = true; statusMessage = "❌ 特批驳回：${res.reason}"; render()
                                    } else {
                                        grantPermitAndLaunchApp(selectedPermitPkg, res.minutes, res.reason)
                                    }
                                }
                            }
                        }
                    }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
            )
        }

        // Offline / No-Key 60s calm-down high-friction permit channel
        card.addView(
            ClaudeTheme.makeStoneButton(
                this,
                dark,
                if (calmWaitEndElapsedMs > 0L) "正在进行 60 秒冷静等待…" else "⏳ 离线 / 无 Key 高摩擦特批（写明用途后冷静等 60 秒）",
            ).apply {
                isEnabled = !inFlight && calmWaitEndElapsedMs == 0L
                setOnClickListener {
                    val purpose = purposeEdit?.text?.toString()?.trim().orEmpty()
                    val (canGrant, gateMsg) = AnchorStateMachine.canGrantPermit(AnchorStore.runtime, selectedPermitPkg, AnchorStore.todayKey(), SystemClock.elapsedRealtime(), cfg)
                    if (!canGrant) { statusError = true; statusMessage = gateMsg; render(); return@setOnClickListener }
                    if (purpose.length < 12) { statusError = true; statusMessage = "无 API 通道需填满至少 12 字具体用途与截止动作。"; render(); return@setOnClickListener }
                    calmWaitTargetPkg = selectedPermitPkg
                    calmWaitPurpose = purpose
                    calmWaitEndElapsedMs = SystemClock.elapsedRealtime() + 60_000L
                    statusError = false
                    statusMessage = "已开启 60 秒冷静倒计时，请勿切出，倒计时结束自动解冻并打开 $selLabel。"
                    render()
                }
            },
        )
        bodyLayout.addView(card)
    }

    private fun grantPermitAndLaunchApp(pkg: String, minutes: Int, reason: String) {
        val cfg = AnchorStore.config(this)
        val nowWall = System.currentTimeMillis()
        val nowEl = SystemClock.elapsedRealtime()
        AnchorStore.updateRuntime(this) { rt ->
            AnchorStateMachine.enterPermit(rt, pkg, minutes, AnchorStore.todayKey(nowWall), nowEl, cfg)
        }
        ShizukuFreezeController.unfreezeSingle(this, pkg, "permit_granted") { _, _ ->
            main.post {
                val launch = packageManager.getLaunchIntentForPackage(pkg)?.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (launch != null) runCatching { startActivity(launch) }
            }
        }
        KeepAliveWatchdog.schedulePermitExpireAlarm(this, pkg, nowWall + minutes * 60_000L)
        Toast.makeText(this, "已特批 ${resolveAppLabel(pkg)} ${minutes} 分钟（${reason.take(40)}）", Toast.LENGTH_LONG).show()
        finish()
    }

    private fun renderDeptAuditMode(dark: Boolean, dp: (Int) -> Int) {
        val cfg = AnchorStore.config(this)
        val day = AnchorStore.todayKey()
        val deptState = AnchorStore.departments(this)
        val usageSummary = AnchorStore.usageHistory(this).toBriefSummary(day)

        val topCard = ClaudeTheme.makeCard(this, dark)
        topCard.addView(ClaudeTheme.makeMutedText(this, dark, "选择或切换沟通部门（四部门监督库 · 独立过程验收）", 12f))
        topCard.addView(
            ClaudeTheme.makeDisplayTitle(this, dark, selectedDept.displayName, 20f).apply {
                setPadding(0, dp(4), 0, dp(4))
            },
        )
        topCard.addView(ClaudeTheme.makeBodyText(this, dark, selectedDept.roleBrief, 13.5f).apply { setPadding(0, 0, 0, dp(10)) })

        val rowSwitch = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        DepartmentId.entries.forEachIndexed { idx, d ->
            val btn = if (d == selectedDept) ClaudeTheme.makeInkButton(this, dark, d.displayName) else ClaudeTheme.makeStoneButton(this, dark, d.displayName)
            btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            btn.setPadding(dp(6), dp(6), dp(6), dp(6))
            btn.setOnClickListener {
                selectedDept = d
                challengeQuestion = ""
                challengeDeadlineElapsedMs = 0L
                render()
            }
            rowSwitch.addView(
                btn,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < DepartmentId.entries.lastIndex) marginEnd = dp(4)
                },
            )
        }
        topCard.addView(rowSwitch, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(10)
        })
        topCard.addView(
            ClaudeTheme.makeStoneButton(this, dark, "去 Gemini 进行「${selectedDept.displayName}」沟通（自动带入上下文）").apply {
                setOnClickListener {
                    val brief = deptState.buildGeminiDeptBrief(
                        dept = selectedDept,
                        day = day,
                        usageSummary = usageSummary,
                        activeBlockTitle = AnchorStore.queue(this@VerifySubmissionActivity).currentBlock()?.title.orEmpty(),
                    )
                    GeminiLauncher.copyToClipboard(this@VerifySubmissionActivity, brief, "语锚四部门·${selectedDept.displayName}")
                    GeminiLauncher.launchPlanPass(this@VerifySubmissionActivity)
                }
            },
        )
        bodyLayout.addView(topCard)

        val formCard = ClaudeTheme.makeCard(this, dark)
        formCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "第 1 步 · 提交 Gemini 沟通沉淀"))
        val nowWall = System.currentTimeMillis()
        val photoAgeSec = if (photoCapturedAtWallMs > 0L) ((nowWall - photoCapturedAtWallMs) / 1000L).toInt() else -1
        val hasFreshPhoto = photoBase64 != null && photoAgeSec in 0..180
        val camRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        camRow.addView(
            ClaudeTheme.makeStoneButton(this, dark, if (hasFreshPhoto) "已拍截图 (${photoAgeSec}s)" else "现场拍笔记/屏幕").apply {
                isEnabled = !inFlight
                setOnClickListener { launchFreshCamera() }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) },
        )
        camRow.addView(
            ClaudeTheme.makeStoneButton(this, dark, "贴剪贴板").apply {
                isEnabled = !inFlight
                setOnClickListener {
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    val txt = cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)
                        ?.coerceToText(this@VerifySubmissionActivity)?.toString().orEmpty().trim()
                    if (txt.isNotEmpty()) {
                        draftEvidence = txt
                        deptSummaryEdit?.setText(txt)
                    }
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        formCard.addView(camRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

        val sumEdit = ClaudeTheme.makeEditText(this, dark, "概括你在 ${selectedDept.displayName} 中与 Gemini 讨论出的关键事实、数字、判断或取舍（≥20字）").apply {
            minLines = 3; maxLines = 6; setText(draftEvidence)
        }
        deptSummaryEdit = sumEdit
        formCard.addView(sumEdit, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

        if (cfg.judgeApiKey.isNotBlank()) {
            formCard.addView(
                ClaudeTheme.makeTerracottaButton(this, if (inFlight) "冷血过程审计中…" else "提交 Judge API 过程盲测初审").apply {
                    isEnabled = !inFlight
                    setOnClickListener {
                        val sum = sumEdit.text.toString().trim()
                        draftEvidence = sum
                        if (sum.length < 20 && !hasFreshPhoto) {
                            statusError = true; statusMessage = "请写至少 20 字沟通所得实质内容（拒绝空话）或附带照片。"; render(); return@setOnClickListener
                        }
                        inFlight = true; statusError = false; statusMessage = "正由独立过程审计官生成盲测题…"; render()
                        val imgB64 = if (hasFreshPhoto && cfg.judgeSupportsVision) photoBase64 else null
                        JudgeApiClient.requestDeptChallenge(cfg, selectedDept, sum, imgB64) { ok, res, err ->
                            inFlight = false
                            if (!ok || res == null) { statusError = true; statusMessage = err; render(); return@requestDeptChallenge }
                            when (res) {
                                is JudgeChallengeResult.ParseError -> { statusError = true; statusMessage = res.message }
                                is JudgeChallengeResult.ImmediateReject -> {
                                    statusError = true
                                    statusMessage = "过程初审被拒（${res.score}分）：${res.reason}"
                                    challengeQuestion = ""; challengeDeadlineElapsedMs = 0L
                                }
                                is JudgeChallengeResult.AskChallenge -> {
                                    statusError = false
                                    statusMessage = "第 1 轮已受理，请直接回答下方细节盲测题："
                                    challengeQuestion = res.question
                                    challengeDeadlineElapsedMs = SystemClock.elapsedRealtime() + 90_000L
                                }
                            }
                            render()
                        }
                    }
                },
            )
        } else {
            formCard.addView(
                ClaudeTheme.makeTerracottaButton(this, "未配置 API Key · 本地防敷衍校验入库").apply {
                    setOnClickListener {
                        val sum = sumEdit.text.toString().trim()
                        val filler = listOf("测试", "帮我过", "嗯", "还行", "知道了").any { sum.contains(it) }
                        if (sum.length < 30 || filler) {
                            statusError = true; statusMessage = "本地校验拒收：未配 API Key 时须写明至少 30 字具体事实/判断，禁止敷衍测试语。"; render(); return@setOnClickListener
                        }
                        val rec = DeptAuditRecord(
                            id = "d_${System.currentTimeMillis().toString(36)}",
                            deptId = selectedDept.id,
                            atWall = System.currentTimeMillis(),
                            day = day,
                            geminiSummary = sum.take(400),
                            challengeQ = "local_check",
                            userAnswer = "",
                            verdict = "LOCAL_AUDIT",
                            score = 62,
                            keyTakeaway = sum.take(60),
                        )
                        AnchorStore.updateDepartments(this@VerifySubmissionActivity) { it.recordAudit(rec) }
                        Toast.makeText(this@VerifySubmissionActivity, "已记入【${selectedDept.displayName}】监督库", Toast.LENGTH_SHORT).show()
                        finish()
                    }
                },
            )
        }
        bodyLayout.addView(formCard)

        if (challengeQuestion.isNotBlank()) {
            val chCard = ClaudeTheme.makeCard(this, dark)
            chCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "第 2 步 · 过程细节盲测"))
            val remSec = ((challengeDeadlineElapsedMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L) / 1000L).toInt()
            val ctv = TextView(this).apply {
                text = "作答倒计时：%02d:%02d".format(remSec / 60, remSec % 60)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f); typeface = ClaudeTheme.monoBoldTypeface()
                setTextColor(ClaudeTheme.terracotta()); setPadding(0, 0, 0, dp(8))
            }
            challengeCountdownTv = ctv
            chCard.addView(ctv)
            chCard.addView(ClaudeTheme.makeDisplayTitle(this, dark, challengeQuestion, 17f).apply { setPadding(0, 0, 0, dp(10)) })
            val ansEdit = ClaudeTheme.makeEditText(this, dark, "回答该追问以证实你真实参与并理解沟通内容").apply { minLines = 2; maxLines = 5 }
            chCard.addView(ansEdit, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
            chCard.addView(
                ClaudeTheme.makeTerracottaButton(this, if (inFlight) "终审评分中…" else "提交盲测答案并归档").apply {
                    isEnabled = !inFlight
                    setOnClickListener {
                        val ans = ansEdit.text.toString().trim()
                        if (ans.length < 4) { Toast.makeText(this@VerifySubmissionActivity, "请认真作答（≥4字）", Toast.LENGTH_SHORT).show(); return@setOnClickListener }
                        inFlight = true; statusError = false; statusMessage = "正由终审官裁决并提炼核心结论…"; render()
                        JudgeApiClient.evaluateDeptChallenge(cfg, selectedDept, draftEvidence, challengeQuestion, ans) { ok, vRes, err ->
                            inFlight = false
                            if (!ok || vRes == null) { statusError = true; statusMessage = err; render(); return@evaluateDeptChallenge }
                            when (vRes) {
                                is JudgeVerdictResult.ParseError -> { statusError = true; statusMessage = vRes.message; render() }
                                is JudgeVerdictResult.Decided -> {
                                    if (vRes.verdict == "REJECT") {
                                        challengeQuestion = ""; challengeDeadlineElapsedMs = 0L
                                        statusError = true; statusMessage = "过程盲测未过（${vRes.score}分）：${vRes.reason}"; render()
                                    } else {
                                        val rec = DeptAuditRecord(
                                            id = "d_${System.currentTimeMillis().toString(36)}",
                                            deptId = selectedDept.id,
                                            atWall = System.currentTimeMillis(),
                                            day = day,
                                            geminiSummary = draftEvidence.take(400),
                                            challengeQ = challengeQuestion,
                                            userAnswer = ans.take(300),
                                            verdict = vRes.verdict,
                                            score = vRes.score,
                                            keyTakeaway = vRes.did.ifBlank { draftEvidence.take(60) },
                                        )
                                        AnchorStore.updateDepartments(this@VerifySubmissionActivity) { it.recordAudit(rec) }
                                        AnchorStore.db(this@VerifySubmissionActivity).insertDeptAudit(
                                            id = rec.id, day = day, deptId = rec.deptId, summary = rec.geminiSummary,
                                            challengeQ = rec.challengeQ, userAnswer = rec.userAnswer, score = rec.score, passed = true,
                                        )
                                        Toast.makeText(
                                            this@VerifySubmissionActivity,
                                            "✓ 【${selectedDept.displayName}】过程验收 ${vRes.score} 分：${rec.keyTakeaway}",
                                            Toast.LENGTH_LONG,
                                        ).show()
                                        finish()
                                    }
                                }
                            }
                        }
                    }
                },
            )
            bodyLayout.addView(chCard)
        }
    }

    companion object {
        const val EXTRA_MODE = "mode"
        const val MODE_VERIFY = "verify"
        const val MODE_PERMIT = "permit"
        const val MODE_DEPT_AUDIT = "dept_audit"
        const val MODE_DEFENSE_AUDIT = "defense_audit"
        const val EXTRA_DRAFT_EVIDENCE = "draftEvidence"
        const val EXTRA_TARGET_PKG = "targetPkg"
        const val EXTRA_DEPT_ID = "deptId"
        private const val REQ_CAMERA_CAPTURE = 9101
    }
}
