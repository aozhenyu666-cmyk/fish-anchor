package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.R
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ChallengeCodeStatus
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ChallengeTaintEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchOutcome
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiReceiptValidationResult
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiSkillFirmware
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiTriggerScenario
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HardVerificationEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LedgerCategory
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LedgerEntryType
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.OneBoxVerificationInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PorcelainTokens
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryEnforcementMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.StrictEnforcementEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.VerificationUpgradeEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.VerifyTaskTemplate
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.VisualProofQualityResult
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.WindowOverlayGuard
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorLiveSignalSensor
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.GeminiLiveProbe
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.LifeLedgerExporter
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.MicroBlockService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ScreenshotHandoffHelper
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.UsageStatsCollector
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoApiAgent
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoVoiceSpeaker
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.Executors

/**
 * V19.1 Porcelain Hard Verification Desk:
 * - Zero blind free-pass: rejects repeat submissions, empty/wall/dark bluff photos, tainted challenge codes, and parrot text.
 * - Task-aware low-friction templates (First-Slot Icebreaker / Quiz Paper / Course / Real Receipt).
 * - In-app MediaStore camera capture (`ACTION_IMAGE_CAPTURE`) without leaving to system gallery/camera distractions.
 * - Bidirectional Gemini verification protocol (`[YUMAO_PASS|CODE=K-XXXX|SCORE=88|NEXT=...]`) + 2h Spaced Recall Callback.
 */
class VerificationSubmitActivity : Activity() {
    private var appliedThemeSig = ""
    private var pickedUri: Uri? = null
    private var pickedSha256: String = ""
    private var pickedAHash: String = ""
    private var pickedModifiedWallMs: Long = 0L
    private var pickedVisualQuality: VisualProofQualityResult? = null
    private var pendingCameraUri: Uri? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var selectedCategory: LedgerCategory = LedgerCategory.STUDY
    private var selectedStarId: String = ""
    private var promptSeed: Int = 0
    private var verifiedTodayCount: Int = 0
    private var activeSliceProofSpec: String = ""
    private var taskTemplate: VerifyTaskTemplate = VerifyTaskTemplate.QUIZ_PAPER
    private var lastRejectedBodyText: String = ""
    private var dsRejectCount: Int = 0
    private var geminiVerifiedReceipt: GeminiReceiptValidationResult? = null
    private var submittingAsync: Boolean = false
    private var pickingImageAsync: Boolean = false
    private val bgExec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "YumaoVerifyBg").apply { isDaemon = true }
    }
    private val starViews = ArrayList<Pair<String, TextView>>()

    private lateinit var latch1Tv: TextView
    private lateinit var latch2Tv: TextView
    private lateinit var latch3Tv: TextView
    private lateinit var bodyEt: NoPasteEditText
    private lateinit var auditCol: LinearLayout
    private lateinit var auditEt: NoPasteEditText
    private lateinit var previewIv: ImageView
    private lateinit var picInfoTv: TextView
    private lateinit var feedbackTv: TextView
    private lateinit var honestStopBtn: View
    private lateinit var stampBadge: TextView
    private val catViews = ArrayList<Pair<LedgerCategory, TextView>>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ClaudeTheme.isDark(this)
        appliedThemeSig = ClaudeTheme.activeThemeSignature(this)
        ClaudeTheme.applyEdgeBars(window, false)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        promptSeed = (System.currentTimeMillis() / 1000L).toInt()

        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val scroll = ScrollView(this).apply {
            background = ClaudeTheme.canvasGradientDrawable()
            isFillViewport = true
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(28))
        }

        // Top Bar
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(12))
        }
        topBar.addView(
            ClaudeTheme.makeGhostChip(this, false, "返回") { handleBackAttempt() },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(10)
            },
        )
        topBar.addView(
            ClaudeTheme.makeDisplayTitle(this, false, "10m 极简硬验收台", 19.5f),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        topBar.addView(ClaudeTheme.makeCeramicIconWell(this, R.drawable.ic_v10_verify, ClaudeTheme.signalAccent()))
        root.addView(topBar)

        val db = YumaoDb.get(this)
        val now = System.currentTimeMillis()
        val starNodes = db.listStarNodes().filter { it.ringLayer >= 1 }
        val reqStar = intent?.getStringExtra(EXTRA_TARGET_STAR_ID).orEmpty().trim()
        val prefStar = YumaoPrefs.activeFocusSliceStarNodeId(this)
        selectedStarId = reqStar.ifBlank { prefStar }
            .takeIf { id -> starNodes.any { it.id == id } }
            ?: starNodes.firstOrNull()?.id.orEmpty()
        val lastMs = db.lastVerificationWallMs()
        val elapsedMin = if (lastMs > 0L) ((now - lastMs) / 60_000L).toInt() else 99
        val wallOk = lastMs == 0L || elapsedMin >= HardVerificationEngine.MIN_ELAPSED_WALL_MIN
        val openQs = db.listOpenProactiveQuestions(3).map { it.questionText }
        val chosenQuestion = HardVerificationEngine.pickPromptQuestion(promptSeed, openQs)

        val focusAnchor = YumaoPrefs.pinnedFocusAnchor12(this).ifBlank { "当前 10m 推进" }
        val activeSliceId = YumaoPrefs.activeFocusSliceId(this)
        val activeSlice = db.listTodaySlices().firstOrNull {
            (activeSliceId.isNotBlank() && it.id == activeSliceId) || it.status == "open"
        }
        activeSliceProofSpec = activeSlice?.title.orEmpty().ifBlank { focusAnchor }
        verifiedTodayCount = db.countTodayVerificationUnits().first
        taskTemplate = VerificationUpgradeEngine.inferTemplate(focusAnchor, selectedCategory, verifiedTodayCount)

        if (YumaoPrefs.activeChallengeState(this) == null) {
            YumaoPrefs.setActiveChallengeState(
                this,
                ChallengeTaintEngine.issueChallengeCode(
                    sliceId = activeSlice?.id ?: "manual",
                    sliceTitle = focusAnchor,
                    nowWallMs = now,
                ),
            )
        }

        val card = ClaudeTheme.makePorcelainCard(this, topAccentColor = ClaudeTheme.signalAccent())
        val activeChallenge = YumaoPrefs.activeChallengeState(this)
        val challengePillText = when {
            activeChallenge == null -> "待签发挑战码"
            activeChallenge.status == ChallengeCodeStatus.TAINTED -> "挑战码 ${activeChallenge.code} 已污染 (${activeChallenge.taintOffenderPkg})"
            else -> "挑战码 ${activeChallenge.code} 干净有效"
        }
        val challengePillColor = when {
            activeChallenge == null -> ClaudeTheme.inkMuted(false)
            activeChallenge.status == ChallengeCodeStatus.TAINTED -> ClaudeTheme.vermilion()
            else -> ClaudeTheme.sapphire()
        }
        card.addView(
            ClaudeTheme.makePillBadge(
                this,
                false,
                if (wallOk) "9m 时间墙就绪 · $challengePillText" else "距上次 ${elapsedMin}m（满 9m 可交）· $challengePillText",
                if (activeChallenge?.status == ChallengeCodeStatus.TAINTED) challengePillColor else if (wallOk) ClaudeTheme.signalAccent() else ClaudeTheme.warnAmber(),
            ),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            },
        )

        if (activeChallenge?.status == ChallengeCodeStatus.TAINTED) {
            val taintBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat()
                    setColor(Color.parseColor("#FFF1F2"))
                    setStroke(dp(1), ClaudeTheme.vermilion())
                }
                setPadding(dp(12), dp(10), dp(12), dp(10))
            }
            taintBox.addView(ClaudeTheme.makeBodyText(this, false, "拦截通知：本轮切片越界停留「${activeChallenge.taintOffenderPkg}」≥20s，挑战码已污染，不可计入有效验收槽或解防御锁。", 12.5f).apply {
                setTextColor(ClaudeTheme.vermilion())
            })
            taintBox.addView(
                ClaudeTheme.makeGhostChip(this, false, "归档污染断点 · 重开干净 10m") {
                    db.logDispatchEvent(
                        channel = "one_box_verify_10m",
                        target = "污染断点：${activeChallenge.taintOffenderPkg}",
                        outcome = DispatchOutcome.PENALIZED,
                        durationSec = 0,
                        bankDeltaMin = 0,
                        verdictText = "挑战码 ${activeChallenge.code} 已污染归档，重开干净 10m",
                    )
                    YumaoPrefs.setActiveChallengeState(this, null)
                    YumaoPrefs.clearEscalationState(this, System.currentTimeMillis())
                    MicroBlockService.startOrResume(this, 10, focusAnchor)
                    Toast.makeText(this, "已归档污染断点，重开干净 10m 计时", Toast.LENGTH_LONG).show()
                    finish()
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(6)
                },
            )
            card.addView(
                taintBox,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(10)
                },
            )
        }

        // Unified Sharp Task Target + 3 Anti-Bluff Hard Gates (eliminates redundant wordy boxes)
        val tplBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(Color.parseColor("#EEF4FF"))
            }
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        tplBox.addView(ClaudeTheme.makeEyebrow(this, false, "此刻唯一靶标 · ${activeSliceProofSpec.take(26)} (${taskTemplate.badge})"))
        tplBox.addView(
            ClaudeTheme.makeBodyText(
                this,
                false,
                "硬门槛三选一：① 写出具体页码/题号/公式/错因（禁「已完成/和AI交流」空话）；② 页内直拍草稿纸（仅需 ≥4 字）；③ 核销 Gemini 挑战码 $chosenQuestion",
                12.5f,
            ),
        )
        card.addView(
            tplBox,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            },
        )

        // Mechanical Tri-Latch Verification Bar (Zero Abstract Decor)
        val latchRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun mkLatch(label: String): TextView = TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = ClaudeTheme.thickTitleTypeface()
            setPadding(dp(6), dp(6), dp(6), dp(6))
        }
        latch1Tv = mkLatch("9m 时间墙")
        latch2Tv = mkLatch("20m 图戳+aHash")
        latch3Tv = mkLatch("DS 多模态快审")
        listOf(latch1Tv, latch2Tv, latch3Tv).forEachIndexed { idx, tv ->
            latchRow.addView(
                tv,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < 2) marginEnd = dp(6)
                },
            )
        }
        refreshTriLatches()
        card.addView(
            latchRow,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            },
        )

        // 1-Tap Category Pills
        val catRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        LedgerCategory.entries.forEach { cat ->
            val tv = TextView(this).apply {
                text = cat.label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = ClaudeTheme.thickTitleTypeface()
                setPadding(dp(11), dp(6), dp(11), dp(6))
                setOnClickListener {
                    selectedCategory = cat
                    refreshCats()
                }
            }
            catViews.add(cat to tv)
            catRow.addView(
                tv,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = dp(6)
                },
            )
        }
        refreshCats()
        card.addView(
            catRow,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            },
        )

        // Single Low-Friction Anti-Paste Input Box (Doubao voice dictation preserved + 260ms debounced local hint)
        bodyEt = ClaudeTheme.makeNoPasteEditText(this, false, "写明页码/题号/算式/错因（支持豆包语音 · ≥10字；附图仅需 ≥4字）").apply {
            minLines = 3
            val prefill = intent?.getStringExtra(EXTRA_PREFILL_NOTE).orEmpty().trim()
            if (prefill.isNotEmpty()) setText(prefill)
        }
        card.addView(
            bodyEt,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(6)
            },
        )
        val liveBluffTv = ClaudeTheme.makeMutedText(this, false, "待填硬事实：含数字/页码/题型或直拍草稿纸即可通关", 11.5f).apply {
            setPadding(dp(2), 0, dp(2), dp(8))
        }
        card.addView(liveBluffTv)
        var bluffDebounceRun: Runnable? = null
        bodyEt.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                val txt = s?.toString().orEmpty().trim()
                bluffDebounceRun?.let { mainHandler.removeCallbacks(it) }
                val r = Runnable {
                    if (isDestroyed || isFinishing) return@Runnable
                    if (txt.isEmpty()) {
                        liveBluffTv.text = "待填硬事实：含数字/页码/题型或直拍草稿纸即可通关"
                        liveBluffTv.setTextColor(ClaudeTheme.inkMuted(false))
                    } else if (pickedSha256.isNotEmpty() && txt.length >= 4) {
                        liveBluffTv.text = "✓ 已附清晰图 + 简述 (${txt.length}字)"
                        liveBluffTv.setTextColor(ClaudeTheme.signalAccent())
                    } else {
                        val err = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AntiFluffValidator.detectVerificationBluff(txt)
                        if (err != null) {
                            liveBluffTv.text = "会被拦截：$err"
                            liveBluffTv.setTextColor(ClaudeTheme.vermilion())
                        } else if (txt.length < 10) {
                            liveBluffTv.text = "已含硬事实，再补到 ${txt.length}/10 字即可"
                            liveBluffTv.setTextColor(ClaudeTheme.warnAmber())
                        } else {
                            liveBluffTv.text = "✓ 本地硬事实检查达标 (${txt.length}字)"
                            liveBluffTv.setTextColor(ClaudeTheme.signalAccent())
                        }
                    }
                }
                bluffDebounceRun = r
                mainHandler.postDelayed(r, 260L)
            }
        })

        // Inline Hidden Random Audit Reveal Container
        auditCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(10), dp(8), dp(10), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(Color.parseColor(PorcelainTokens.WARN_AMBER_SOFT))
            }
        }
        val auditPromptTv = ClaudeTheme.makeBodyText(this, false, "**随机抽查 / 变式核验**：请补拍 1 张近 20 分钟图，或在此写明 1 个具体数字/页码/错因（≥8字）：", 12.5f)
        auditCol.addView(auditPromptTv)
        auditEt = ClaudeTheme.makeNoPasteEditText(this, false, "例：资料分析P18第3题乘积公式分母看反")
        auditCol.addView(auditEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) })
        auditCol.addView(
            ClaudeTheme.makeGhostChip(this, false, "让弱API出 1 道变式填空检验") {
                val topic = bodyEt.text.toString().trim().ifBlank { chosenQuestion }
                YumaoApiAgent.generateDynamicVariantClozeAsync(this@VerificationSubmitActivity, topic) { cloze ->
                    bodyEt.post {
                        auditPromptTv.text = "${cloze.question}\n（提示：${cloze.hint}）"
                        auditEt.hint = "写出精确公式/关键词即可"
                    }
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) },
        )
        card.addView(
            auditCol,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            },
        )

        val autoPicRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        autoPicRow.addView(
            ClaudeTheme.makeStoneButton(this, false, "页内直拍书桌").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setOnClickListener { launchInAppCameraCapture() }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(5) },
        )
        autoPicRow.addView(
            ClaudeTheme.makeStoneButton(this, false, "抓近20m截图").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setOnClickListener {
                    if (pickingImageAsync) return@setOnClickListener
                    if (!ScreenshotHandoffHelper.hasImageReadPermission(this@VerificationSubmitActivity)) {
                        val perm = if (android.os.Build.VERSION.SDK_INT >= 33) {
                            android.Manifest.permission.READ_MEDIA_IMAGES
                        } else {
                            android.Manifest.permission.READ_EXTERNAL_STORAGE
                        }
                        requestPermissions(arrayOf(perm), 8102)
                        Toast.makeText(this@VerificationSubmitActivity, "请先授予相册读取权限，或点左侧页内直拍", Toast.LENGTH_LONG).show()
                        return@setOnClickListener
                    }
                    pickingImageAsync = true
                    picInfoTv.text = "正在后台校验最近 20m 截图纹理…"
                    picInfoTv.setTextColor(ClaudeTheme.inkMuted(false))
                    bgExec.execute {
                        val fresh = ScreenshotHandoffHelper.queryLatestFreshImage(this@VerificationSubmitActivity)
                        val bmp = fresh?.let {
                            runCatching {
                                contentResolver.openInputStream(it.uri)?.use { stream ->
                                    BitmapFactory.decodeStream(stream, null, BitmapFactory.Options().apply { inSampleSize = 4 })
                                }
                            }.getOrNull()
                        }
                        mainHandler.post {
                            pickingImageAsync = false
                            if (isDestroyed || isFinishing) return@post
                            if (fresh == null) {
                                picInfoTv.text = "近 20 分钟内未发现新截图"
                                Toast.makeText(this@VerificationSubmitActivity, "近 20 分钟内未发现新截图", Toast.LENGTH_SHORT).show()
                                return@post
                            }
                            pickedUri = fresh.uri
                            pickedSha256 = fresh.sha256
                            pickedAHash = fresh.aHash
                            pickedModifiedWallMs = fresh.modifiedWallMs
                            pickedVisualQuality = fresh.visualQuality
                            if (bmp != null) {
                                previewIv.setImageBitmap(bmp)
                                previewIv.visibility = View.VISIBLE
                            }
                            auditCol.visibility = View.GONE
                            val vq = fresh.visualQuality
                            if (vq != null && !vq.usable) {
                                picInfoTv.text = "纹理拦截：${vq.rejectReason}"
                                picInfoTv.setTextColor(ClaudeTheme.vermilion())
                            } else {
                                val tag = vq?.qualityLabel ?: fresh.aHash.take(8)
                                picInfoTv.text = "已抓最新图：${fresh.displayName} (${fresh.sizeKb}KB · $tag)"
                                picInfoTv.setTextColor(ClaudeTheme.signalAccent())
                            }
                            refreshTriLatches()
                            feedbackTv.visibility = View.GONE
                        }
                    }
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(5) },
        )
        autoPicRow.addView(
            ClaudeTheme.makeStoneButton(this, false, "相册选图").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setOnClickListener {
                    YumaoPrefs.armConnectingProtectWindow(this@VerificationSubmitActivity, 45)
                    val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "image/*"
                    }
                    runCatching { startActivityForResult(pick, REQ_PICK_IMAGE) }.onFailure {
                        Toast.makeText(this@VerificationSubmitActivity, "未检测到文件选择器", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.85f),
        )
        card.addView(
            autoPicRow,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(6)
            },
        )

        picInfoTv = ClaudeTheme.makeMutedText(this, false, "未选择截图（无图连续 2 次或 20% 概率触发抽查）", 11.5f).apply {
            setPadding(dp(2), 0, dp(2), dp(8))
        }
        card.addView(picInfoTv)

        previewIv = ImageView(this).apply {
            visibility = View.GONE
            adjustViewBounds = true
            maxHeight = dp(170)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        card.addView(
            previewIv,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            },
        )

        feedbackTv = ClaudeTheme.makeBodyText(this, false, "", 13f).apply {
            visibility = View.GONE
            setTextColor(ClaudeTheme.vermilion())
            setPadding(dp(2), 0, dp(2), dp(8))
        }
        card.addView(feedbackTv)

        stampBadge = TextView(this).apply {
            visibility = View.GONE
            text = "硬验收盖章通过 +4m"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = ClaudeTheme.thickTitleTypeface()
            setTextColor(ClaudeTheme.signalAccent())
            setPadding(dp(16), dp(8), dp(16), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor(PorcelainTokens.SIGNAL_SAGE_SOFT))
                setStroke(dp(2), ClaudeTheme.signalAccent())
            }
        }
        card.addView(
            stampBadge,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(10)
            },
        )

        if (starNodes.isNotEmpty()) {
            card.addView(ClaudeTheme.makeEyebrow(this, false, "关联「万世铭」星图节点（通过即自动加 1 格镌刻度）").apply {
                setPadding(0, 0, 0, dp(6))
            })
            val starRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            starNodes.forEach { n ->
                val tv = TextView(this).apply {
                    text = n.title.take(10)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    typeface = ClaudeTheme.thickTitleTypeface()
                    setPadding(dp(10), dp(5), dp(10), dp(5))
                    setOnClickListener {
                        selectedStarId = n.id
                        refreshStarChips()
                    }
                }
                starViews.add(n.id to tv)
                starRow.addView(
                    tv,
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        marginEnd = dp(6)
                    },
                )
            }
            refreshStarChips()
            card.addView(
                HorizontalScrollView(this).apply {
                    isHorizontalScrollBarEnabled = false
                    addView(starRow)
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(12)
                },
            )
        }

        card.addView(
            ClaudeTheme.makeTerracottaButton(this, "提交 10m 硬验收 (+4m & 点亮星图)").apply {
                setOnClickListener { submitOneBox() }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
        )
        val geminiRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        geminiRow.addView(
            ClaudeTheme.makeStoneButton(this, false, "@BrainOS 拍图远程审").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setOnClickListener {
                    YumaoPrefs.armConnectingProtectWindow(this@VerificationSubmitActivity, 60)
                    val focusAnchor = intent.getStringExtra(EXTRA_PREFILL_NOTE).orEmpty()
                        .ifBlank { YumaoPrefs.pinnedFocusAnchor12(this@VerificationSubmitActivity) }
                        .ifBlank { "10m硬核聚焦" }
                    val ch = YumaoPrefs.activeChallengeState(this@VerificationSubmitActivity)
                        ?: ChallengeTaintEngine.issueChallengeCode(
                            sliceId = activeSliceId.ifBlank { "manual" },
                            sliceTitle = focusAnchor,
                        ).also { YumaoPrefs.setActiveChallengeState(this@VerificationSubmitActivity, it) }
                    val brief = GeminiLiveProbe.buildBrainOsTriggerPacketSync(
                        context = this@VerificationSubmitActivity,
                        scenario = GeminiTriggerScenario.REMOTE_VERIFY_PHOTO,
                        userDraftNote = bodyEt.text.toString().trim(),
                        challengeCode = ch.code,
                        proofSpec = activeSliceProofSpec.ifBlank { taskTemplate.guidance },
                    )
                    YumaoPrefs.armTextBriefGraceWindow(this@VerificationSubmitActivity, 90)
                    val targetUri = pickedUri ?: ScreenshotHandoffHelper.queryLatestFreshImage(this@VerificationSubmitActivity)?.uri
                    val (_, msg) = ScreenshotHandoffHelper.sendToGeminiMultimodal(
                        this@VerificationSubmitActivity,
                        brief,
                        targetUri,
                    )
                    Toast.makeText(this@VerificationSubmitActivity, msg, Toast.LENGTH_LONG).show()
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) },
        )
        geminiRow.addView(
            ClaudeTheme.makeStoneButton(this, false, "核销 Gemini 回执码").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setOnClickListener { handleGeminiReceiptClaim() }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        card.addView(geminiRow)

        val needHonest = YumaoPrefs.consecutiveVerifyFailCount(this) >= 2 ||
            (YumaoPrefs.pendingVerifyRequired(this) && YumaoPrefs.sanctuaryMode(this) == SanctuaryEnforcementMode.STRICT_PORTAL)
        honestStopBtn = ClaudeTheme.makeGhostChip(this, false, "诚实止损归档（0奖励 · 记红账并重开 10m）") {
            performHonestStopAndRestart()
        }.apply {
            visibility = if (needHonest) View.VISIBLE else View.GONE
        }
        card.addView(
            honestStopBtn,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = dp(8)
            },
        )

        root.addView(card)
        scroll.addView(root)
        setContentView(scroll)
    }

    private fun refreshTriLatches() {
        val db = YumaoDb.get(this)
        val now = System.currentTimeMillis()
        val lastWall = db.lastVerificationWallMs()
        val timeOk = lastWall <= 0L || (now - lastWall) >= 9 * 60_000L
        val picOk = pickedSha256.isNotEmpty() && (pickedVisualQuality?.usable != false)
        val dsOk = YumaoPrefs.apiKey(this).isNotBlank() ||
            YumaoPrefs.apiVisionBaseUrl(this).isNotBlank() ||
            geminiVerifiedReceipt?.valid == true
        fun styleLatch(tv: TextView, ok: Boolean, title: String) {
            val prevText = tv.text?.toString().orEmpty()
            val nextText = if (ok) "已开 · $title" else "待办 · $title"
            tv.text = nextText
            tv.setTextColor(Color.parseColor(if (ok) "#0D8A6A" else "#5A6478"))
            tv.background = GradientDrawable().apply {
                cornerRadius = ClaudeTheme.dp(this@VerificationSubmitActivity, 10).toFloat()
                setColor(Color.parseColor(if (ok) "#ECF8F4" else "#F2F5FA"))
                if (ok) setStroke(ClaudeTheme.dp(this@VerificationSubmitActivity, 1), Color.parseColor("#6EE7B7"))
            }
            if (ok && !prevText.startsWith("已开")) {
                tv.animate().scaleX(1.06f).scaleY(1.06f).setDuration(140L).withEndAction {
                    tv.animate().scaleX(1f).scaleY(1f).setDuration(140L).start()
                }.start()
            }
        }
        styleLatch(latch1Tv, timeOk, "9m 时间墙")
        styleLatch(latch2Tv, picOk, if (picOk) "清晰图戳" else "20m 纹理图")
        val visReady = YumaoPrefs.apiVisionBaseUrl(this).isNotBlank() && YumaoPrefs.apiVisionModel(this).isNotBlank()
        styleLatch(
            latch3Tv,
            dsOk,
            when {
                geminiVerifiedReceipt?.valid == true -> "Gem严审已过"
                visReady -> "真视觉通道"
                YumaoPrefs.apiKey(this).isNotBlank() -> "DS文本审"
                else -> "离线硬核"
            },
        )
    }

    private fun launchInAppCameraCapture() {
        val hw = AnchorLiveSignalSensor.collectCachedFast(this)
        if (hw.cameraBusy || hw.effectiveCamera) {
            Toast.makeText(
                this,
                "检测到 Gemini Live 正在占用摄像头硬件，请先关闭 Live 画面再拍照或改用「抓近20m截图」",
                Toast.LENGTH_LONG,
            ).show()
        }
        WindowOverlayGuard.dismissCapsule()
        val outUri = ScreenshotHandoffHelper.createCameraCaptureUri(this)
        pendingCameraUri = outUri
        YumaoPrefs.armConnectingProtectWindow(this, 45)
        val camIntent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
            if (outUri != null) {
                putExtra(MediaStore.EXTRA_OUTPUT, outUri)
                clipData = ClipData.newRawUri("yumao_proof", outUri)
                addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        runCatching { startActivityForResult(camIntent, REQ_CAPTURE_CAMERA) }.onFailure {
            Toast.makeText(this, "未检测到系统相机，可点右侧抓截图或相册选图", Toast.LENGTH_SHORT).show()
        }
    }

    private fun handleGeminiReceiptClaim() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clipText = cm?.primaryClip?.let { clip ->
            if (clip.itemCount > 0) clip.getItemAt(0).coerceToText(this)?.toString().orEmpty() else ""
        }.orEmpty()
        if (clipText.contains("YUMAO_PASS", ignoreCase = true) || clipText.contains("YUMAO_FAIL", ignoreCase = true)) {
            applyGeminiReceiptText(clipText)
            return
        }
        val et = EditText(this).apply {
            hint = "粘贴含 [YUMAO_PASS|CODE=K-XXXX|...] 的 Gemini 回复"
            setText(clipText.take(400))
        }
        AlertDialog.Builder(this)
            .setTitle("核销 Gemini 严审回执")
            .setView(et)
            .setPositiveButton("验证回执") { _, _ ->
                applyGeminiReceiptText(et.text.toString())
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun applyGeminiReceiptText(raw: String) {
        val activeCh = YumaoPrefs.activeChallengeState(this)
        val burned = YumaoPrefs.burnedChallengeCodes(this)
        val r = VerificationUpgradeEngine.parseAndVerifyGeminiReceipt(
            rawText = raw,
            activeChallenge = activeCh,
            burnedCodes = burned,
            nowWallMs = System.currentTimeMillis(),
        )
        if (!r.valid) {
            feedbackTv.visibility = View.VISIBLE
            feedbackTv.setTextColor(ClaudeTheme.vermilion())
            feedbackTv.text = "Gemini 回执核验失败：${r.reason}"
            MotionKit.shakeError(feedbackTv)
            return
        }
        geminiVerifiedReceipt = r
        auditCol.visibility = View.GONE
        feedbackTv.visibility = View.VISIBLE
        feedbackTv.setTextColor(ClaudeTheme.signalAccent())
        feedbackTv.text = "已核销 Gemini 挑战码 ${r.code}（评分 ${r.score}）！直接点上方提交即可通关。"
        if (bodyEt.text.toString().trim().length < 4) {
            bodyEt.setText("Gemini已核验${r.code}：完成$activeSliceProofSpec")
        }
        refreshTriLatches()
    }

    private fun refreshCats() {
        catViews.forEach { (cat, tv) ->
            val active = cat == selectedCategory
            tv.setTextColor(if (active) Color.WHITE else ClaudeTheme.inkPrimary(false))
            tv.background = ClaudeTheme.buttonBackground(
                this,
                if (active) ClaudeTheme.signalAccent() else ClaudeTheme.softPillColor(false),
                ClaudeTheme.rippleTintColor(false),
                radiusDp = 999,
            )
        }
    }

    private fun refreshStarChips() {
        starViews.forEach { (id, tv) ->
            val active = id == selectedStarId
            tv.setTextColor(if (active) Color.WHITE else ClaudeTheme.inkBody(false))
            tv.background = ClaudeTheme.buttonBackground(
                this,
                if (active) ClaudeTheme.sapphire() else ClaudeTheme.softPillColor(false),
                ClaudeTheme.rippleTintColor(false),
                radiusDp = 999,
            )
        }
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
        WindowOverlayGuard.dismissInterceptOverlays()
        if (appliedThemeSig != ClaudeTheme.activeThemeSignature(this)) {
            recreate()
        }
    }

    override fun onPause() {
        AnchorA11yService.ownUiResumed = false
        WindowOverlayGuard.showOrUpdateCapsule(this)
        super.onPause()
    }

    override fun onStop() {
        AnchorA11yService.verificationOrQuizShowing = false
        super.onStop()
    }

    override fun onDestroy() {
        AnchorA11yService.verificationOrQuizShowing = false
        mainHandler.removeCallbacksAndMessages(null)
        bgExec.shutdownNow()
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (!handleBackAttempt()) return
        super.onBackPressed()
    }

    private fun handleBackAttempt(): Boolean {
        val strict = YumaoPrefs.sanctuaryMode(this) == SanctuaryEnforcementMode.STRICT_PORTAL
        if (strict && YumaoPrefs.pendingVerifyRequired(this)) {
            YumaoVoiceSpeaker.triggerAlertFeedback(this, longArrayOf(0L, 140L, 70L, 140L), toneLevel = 1)
            honestStopBtn.visibility = View.VISIBLE
            feedbackTv.visibility = View.VISIBLE
            feedbackTv.setTextColor(ClaudeTheme.vermilion())
            feedbackTv.text = "严格模式待核销：不可直接划走！请完成硬验收，或点底部「诚实止损归档」。"
            Toast.makeText(this, "严格模式待核销：请交图/核销回执，或诚实止损", Toast.LENGTH_LONG).show()
            return false
        }
        finish()
        return true
    }

    private fun performHonestStopAndRestart() {
        val now = System.currentTimeMillis()
        val db = YumaoDb.get(this)
        val curAnchor = YumaoPrefs.pinnedFocusAnchor12(this).ifBlank { "降阶 10m 起手" }
        db.logDispatchEvent(
            channel = "one_box_verify_10m",
            target = "诚实止损归档 · ${curAnchor.take(18)}",
            outcome = DispatchOutcome.PENALIZED,
            durationSec = 0,
            bankDeltaMin = 0,
            verdictText = "放弃本轮空白核销（0 奖励）并切回 10m 重启",
            nowWallMs = now,
        )
        YumaoPrefs.setPendingVerifyRequired(this, false)
        YumaoPrefs.setPendingVerifyRewardMin(this, 0)
        YumaoPrefs.setConsecutiveVerifyFailCount(this, 0)
        YumaoPrefs.setActiveChallengeState(this, null)
        YumaoPrefs.clearEscalationState(this, now)
        MicroBlockService.stop(this)
        Toast.makeText(this, "已记红账归档（0奖励），请重新设定具体 10m 动作！", Toast.LENGTH_LONG).show()
        finish()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        if (requestCode == REQ_CAPTURE_CAMERA) {
            val uri = pendingCameraUri ?: data?.data
            @Suppress("DEPRECATION")
            val thumb = data?.extras?.get("data") as? Bitmap
            picInfoTv.text = "正在后台校验直拍照片清晰度与 SHA-256…"
            picInfoTv.setTextColor(ClaudeTheme.inkMuted(false))
            bgExec.execute {
                var handled = false
                if (uri != null) {
                    handled = runCatching {
                        val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching false
                        if (bytes.isEmpty()) return@runCatching false
                        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = 4 })
                            ?: return@runCatching false
                        val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
                        val aHash = computeAHash(bmp)
                        val vq = ScreenshotHandoffHelper.evaluateBitmapVisualQuality(bmp)
                        mainHandler.post {
                            if (!isDestroyed && !isFinishing) {
                                applyPickedImageBitmap(uri, bytes.size / 1024, sha, System.currentTimeMillis(), bmp, "页内直拍", aHash, vq)
                            }
                        }
                        true
                    }.getOrDefault(false)
                }
                if (!handled && thumb != null) {
                    val baos = ByteArrayOutputStream()
                    thumb.compress(Bitmap.CompressFormat.JPEG, 90, baos)
                    val bytes = baos.toByteArray()
                    val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
                    val aHash = computeAHash(thumb)
                    val vq = ScreenshotHandoffHelper.evaluateBitmapVisualQuality(thumb)
                    mainHandler.post {
                        if (!isDestroyed && !isFinishing) {
                            applyPickedImageBitmap(pendingCameraUri, (bytes.size / 1024).coerceAtLeast(1), sha, System.currentTimeMillis(), thumb, "页内直拍", aHash, vq)
                        }
                    }
                }
            }
            return
        }
        if (requestCode != REQ_PICK_IMAGE) return
        val uri = data?.data ?: return
        picInfoTv.text = "正在后台解码图片与指纹校验…"
        picInfoTv.setTextColor(ClaudeTheme.inkMuted(false))
        bgExec.execute {
            runCatching {
                val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@execute
                val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
                val modifiedMs = runCatching {
                    contentResolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_LAST_MODIFIED), null, null, null)?.use { c ->
                        if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else 0L
                    } ?: 0L
                }.getOrDefault(0L)
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = 4 }) ?: return@execute
                val aHash = computeAHash(bmp)
                val vq = ScreenshotHandoffHelper.evaluateBitmapVisualQuality(bmp)
                mainHandler.post {
                    if (!isDestroyed && !isFinishing) {
                        applyPickedImageBitmap(uri, (bytes.size / 1024).coerceAtLeast(1), sha, modifiedMs, bmp, "相册选图", aHash, vq)
                    }
                }
            }
        }
    }

    private fun applyPickedImageBitmap(
        uri: Uri?,
        sizeKb: Int,
        sha: String,
        modifiedMs: Long,
        bmp: Bitmap,
        sourceTag: String,
        precomputedAHash: String? = null,
        precomputedVq: VisualProofQualityResult? = null,
    ) {
        val aHash = precomputedAHash ?: computeAHash(bmp)
        val vq = precomputedVq ?: ScreenshotHandoffHelper.evaluateBitmapVisualQuality(bmp)
        pickedUri = uri
        pickedSha256 = sha
        pickedAHash = aHash
        pickedModifiedWallMs = modifiedMs
        pickedVisualQuality = vq
        previewIv.setImageBitmap(bmp)
        previewIv.visibility = View.VISIBLE
        auditCol.visibility = View.GONE
        if (!vq.usable) {
            picInfoTv.text = "纹理拦截：${vq.rejectReason}"
            picInfoTv.setTextColor(ClaudeTheme.vermilion())
        } else {
            picInfoTv.text = "$sourceTag 就绪 (${sizeKb}KB · ${vq.qualityLabel})"
            picInfoTv.setTextColor(ClaudeTheme.signalAccent())
        }
        refreshTriLatches()
        feedbackTv.visibility = View.GONE
    }

    private fun computeAHash(bmp: Bitmap): String {
        val small = Bitmap.createScaledBitmap(bmp, 8, 8, true)
        val pixels = IntArray(64)
        var idx = 0
        for (y in 0 until 8) {
            for (x in 0 until 8) {
                val px = small.getPixel(x, y)
                pixels[idx++] = (Color.red(px) * 30 + Color.green(px) * 59 + Color.blue(px) * 11) / 100
            }
        }
        return HardVerificationEngine.compute64BitAHashFromGrayscale8x8(pixels)
    }

    private fun submitOneBox() {
        if (submittingAsync) return
        val db = YumaoDb.get(this)
        val now = System.currentTimeMillis()
        val starNodes = db.listStarNodes().filter { it.ringLayer >= 1 }
        val reqStar = intent?.getStringExtra(EXTRA_TARGET_STAR_ID).orEmpty().trim()
        val prefStar = YumaoPrefs.activeFocusSliceStarNodeId(this)
        selectedStarId = reqStar.ifBlank { prefStar }
            .takeIf { id -> starNodes.any { it.id == id } }
            ?: starNodes.firstOrNull()?.id.orEmpty()
        val bodyClean = bodyEt.text.toString().trim()
        val geminiReceipt = geminiVerifiedReceipt
        val hasPic = pickedSha256.isNotEmpty()
        val strictModeNow = YumaoPrefs.sanctuaryMode(this) == SanctuaryEnforcementMode.STRICT_PORTAL
        val prevFails = YumaoPrefs.consecutiveVerifyFailCount(this)
        if (strictModeNow && prevFails >= 2 && !hasPic && geminiReceipt?.valid != true) {
            val verdict = StrictEnforcementEngine.evaluateVerifyFailure(prevFails + 1, strictModeNow)
            applyStrictFailureVerdict(verdict, "连续失败已锁纯文字通道：请点上方「页内直拍书桌」或核销 @BrainOS 严审回执。")
            return
        }
        if (dsRejectCount > 0 && geminiReceipt == null) {
            if (!VerificationUpgradeEngine.isSubstantiveFollowUpRevision(lastRejectedBodyText, bodyClean)) {
                val nextFails = prevFails + 1
                YumaoPrefs.setConsecutiveVerifyFailCount(this, nextFails)
                val verdict = StrictEnforcementEngine.evaluateVerifyFailure(nextFails, strictModeNow)
                applyStrictFailureVerdict(verdict, "禁止原样连点白嫖：请补充具体数字/公式/错因（新增 ≥6 字不同字符），或改交图/Gemini 严审。")
                return
            }
        }
        val activeCh = YumaoPrefs.activeChallengeState(this)
        val recentNotes = db.listVerificationUnits(1, 8).map { it.noteText }
        val res = HardVerificationEngine.validateOneBox(
            OneBoxVerificationInput(
                bodyText = bodyClean,
                category = selectedCategory,
                hasScreenshot = hasPic,
                screenshotSha256 = pickedSha256,
                screenshotAHash = pickedAHash,
                screenshotModifiedWallMs = pickedModifiedWallMs,
                recentSha256s = db.listRecentScreenshotHashes(limit = 20),
                recentAHashes = db.listRecentVerificationAHashes(limit = 12),
                lastVerifyWallMs = db.lastVerificationWallMs(),
                consecutiveTextOnlyCount = YumaoPrefs.consecutiveTextOnlyVerifyCount(this),
                rollSeed = promptSeed,
                randomAuditAnswer = auditEt.text.toString(),
                nowWallMs = now,
                recent10mEntertainmentMin = (activeCh?.unauthorizedSec ?: 0) / 60,
                recentBodyTexts = recentNotes,
                challengeTainted = (activeCh?.status == ChallengeCodeStatus.TAINTED),
                challengeOffenderPkg = activeCh?.taintOffenderPkg.orEmpty(),
                visualQualityPassed = pickedVisualQuality?.usable ?: true,
                visualRejectReason = pickedVisualQuality?.rejectReason.orEmpty(),
                firstSlotIcebreaker = (verifiedTodayCount == 0),
                geminiReceiptVerified = (geminiReceipt?.valid == true),
            ),
        )

        if (!res.passed) {
            val nextFails = YumaoPrefs.consecutiveVerifyFailCount(this) + 1
            YumaoPrefs.setConsecutiveVerifyFailCount(this, nextFails)
            val verdict = StrictEnforcementEngine.evaluateVerifyFailure(nextFails, strictModeNow)
            applyStrictFailureVerdict(verdict, res.reason)
            if (res.needsRandomAudit) {
                auditCol.visibility = View.VISIBLE
                auditEt.requestFocus()
            }
            return
        }

        if (geminiReceipt != null && geminiReceipt.valid) {
            val nextNote = if (geminiReceipt.nextAnchor12.isNotBlank()) " · 下一棒=${geminiReceipt.nextAnchor12}" else ""
            commitVerifiedUnit(res, hasPic, bodyClean, now, " · Gemini严审(${geminiReceipt.score}分)$nextNote")
            return
        }

        val hasAnyApi = YumaoPrefs.apiKey(this).isNotBlank() ||
            (YumaoPrefs.apiVisionBaseUrl(this).isNotBlank() && YumaoPrefs.apiVisionApiKey(this).isNotBlank())
        if (hasAnyApi) {
            submittingAsync = true
            feedbackTv.visibility = View.VISIBLE
            feedbackTv.setTextColor(ClaudeTheme.inkBody(false))
            feedbackTv.text = if (hasPic) "视觉/多模态反套话严审中 (≤8s)..." else "反套话严格核验中 (≤8s)..."
            val picUsable = hasPic && (pickedVisualQuality?.usable != false)
            YumaoApiAgent.verifyMultimodalSubmissionAsync(
                context = this,
                noteText = bodyClean,
                imageUri = pickedUri,
                proofSpec = activeSliceProofSpec,
                recent10mUsageSummary = "",
                recentVerifiedNotes = recentNotes.take(2),
                visualSignalHint = pickedVisualQuality?.qualityLabel.orEmpty(),
                hasLocalVerifiedImage = picUsable,
            ) { outcome ->
                bodyEt.post {
                    submittingAsync = false
                    if (!outcome.passed) {
                        dsRejectCount += 1
                        lastRejectedBodyText = bodyClean
                        val nextFails = YumaoPrefs.consecutiveVerifyFailCount(this) + 1
                        YumaoPrefs.setConsecutiveVerifyFailCount(this, nextFails)
                        val verdict = StrictEnforcementEngine.evaluateVerifyFailure(nextFails, strictModeNow)
                        val q = outcome.followUpQuestion.ifBlank { "请补充 1 个刚才做题/实干的具体数字或公式细节" }
                        applyStrictFailureVerdict(verdict, "严格审回 (${outcome.score}分)：${outcome.critique}\n追问：$q")
                        if (dsRejectCount >= 2) {
                            auditCol.visibility = View.VISIBLE
                        }
                    } else {
                        val tag = buildString {
                            if (outcome.fromApi) append(" · DS ${outcome.score}分")
                            if (outcome.visionUsed) append("[真视觉图审]")
                            else if (picUsable) append("[纹理门禁+文本审]")
                            if (outcome.sparkQuiz != null) append(" · 已排入2h回马枪抽考")
                        }
                        commitVerifiedUnit(res, hasPic, bodyClean, now, tag)
                    }
                }
            }
            return
        }
        commitVerifiedUnit(res, hasPic, bodyClean, now, "")
    }

    private fun commitVerifiedUnit(
        res: io.github.ccch1mneyyy.dsh_app.fish.anchor.core.OneBoxVerificationResult,
        hasPic: Boolean,
        bodyClean: String,
        now: Long,
        dsTag: String,
    ) {
        val db = YumaoDb.get(this)
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = now }
        val period = if (cal.get(Calendar.HOUR_OF_DAY) < 14) "am" else "pm"
        val auditClean = auditEt.text.toString().trim()

        db.recordVerificationUnit(
            period = period,
            noteText = bodyClean,
            screenshotUri = pickedUri?.toString().orEmpty(),
            screenshotHash = pickedSha256,
            unitMinutes = 10,
            bankAwardMin = res.bonusBankMin,
            nowWallMs = now,
        )
        db.insertLifeLedgerEntry(
            entryType = LedgerEntryType.VERIFY_10M,
            category = selectedCategory,
            title = bodyClean.take(44),
            doneSlot = bodyClean,
            thoughtSlot = auditClean,
            nextSlot = "",
            screenshotUri = pickedUri?.toString().orEmpty(),
            screenshotAHash = pickedAHash,
            durationMin = 10,
            nowWallMs = now,
        )
        db.incrementStarNodeOnVerification(nodeId = selectedStarId, addLiveMin = 10)
        YumaoPrefs.advanceActiveHorizonSlots(this, deltaSlots = 1, newBreakpoint10s = bodyClean.take(48))
        val activeSliceId = YumaoPrefs.activeFocusSliceId(this)
        if (activeSliceId.isNotBlank()) {
            db.markPlanSliceDone(activeSliceId, true)
            YumaoPrefs.setActiveFocusSliceId(this, "")
            YumaoPrefs.setActiveFocusSliceStarNodeId(this, "")
        } else {
            val firstOpen = db.listTodaySlices().firstOrNull { it.status == "open" }
            if (firstOpen != null) {
                db.markPlanSliceDone(firstOpen.id, true)
            }
        }
        // Stop finished countdown timer cleanly on checkout so it never keeps spinning idle
        MicroBlockService.stop(this)
        val nextOpen = db.listTodaySlices().firstOrNull { it.status == "open" }
        val gemNext = geminiVerifiedReceipt?.nextAnchor12.orEmpty().trim()
        if (gemNext.isNotEmpty()) {
            YumaoPrefs.setPinnedFocusAnchor12(this, gemNext.take(12))
        } else if (nextOpen != null) {
            YumaoPrefs.setPinnedFocusAnchor12(this, nextOpen.title.take(12))
        }
        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ArbiterRuntimeCache.invalidateAndRefreshAsync(this)
        YumaoPrefs.recordVerificationVisualType(this, hasScreenshot = hasPic)
        YumaoPrefs.resetConsecutiveLockHits(this)
        YumaoPrefs.setSilentFlipUntilWallMs(this, 0L)
        YumaoPrefs.clearEscalationState(this, now)
        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.RefreezeAlarmReceiver.cancelEscalationTick(this)

        var challengeNote = ""
        var actualAward = res.bonusBankMin + YumaoPrefs.pendingVerifyRewardMin(this)
        YumaoPrefs.setPendingVerifyRequired(this, false)
        YumaoPrefs.setPendingVerifyRewardMin(this, 0)
        YumaoPrefs.setConsecutiveVerifyFailCount(this, 0)
        YumaoVoiceSpeaker.triggerAlertFeedback(this, longArrayOf(0L, 65L, 45L, 85L), toneLevel = 1)
        val chState = YumaoPrefs.activeChallengeState(this)
        if (chState != null) {
            val burned = YumaoPrefs.burnedChallengeCodes(this)
            val chRes = ChallengeTaintEngine.validateAndBurnCode(chState, chState.code, burned, now)
            if (chRes.valid && chRes.bonusEligible) {
                YumaoPrefs.markChallengeCodeBurned(this, chState.code)
                YumaoPrefs.setActiveChallengeState(this, null)
                challengeNote = "｜挑战码 ${chState.code} 干净核销"
            } else {
                actualAward = 0
                YumaoPrefs.setActiveChallengeState(this, null)
                challengeNote = "｜⚠️ ${chRes.reason}"
            }
        }
        val newBal = if (actualAward > 0) YumaoPrefs.addBreakBankMinutes(this, actualAward) else YumaoPrefs.breakBankBalanceMin(this)
        if (actualAward > 0) YumaoPrefs.addTodayEarnedTokenMin(this, YumaoDb.todayKey(now), actualAward)
        db.logDispatchEvent(
            channel = "one_box_verify_10m",
            target = "${selectedCategory.tag} · ${bodyClean.take(24)}",
            outcome = DispatchOutcome.COMPLETED,
            durationSec = 600,
            bankDeltaMin = actualAward,
            verdictText = "$bodyClean$challengeNote",
            nowWallMs = now,
        )
        LifeLedgerExporter.autoExportTodayAsync(this)
        WindowOverlayGuard.showOrUpdateCapsule(this)

        feedbackTv.visibility = View.GONE
        MotionKit.animateStampSlam(stampBadge)
        Toast.makeText(this, "${res.reason}$challengeNote$dsTag（存款余 ${newBal}m）", Toast.LENGTH_LONG).show()
        setResult(RESULT_OK)
        bodyEt.postDelayed({ if (!isFinishing) finish() }, 550L)
    }

    private fun applyStrictFailureVerdict(
        verdict: io.github.ccch1mneyyy.dsh_app.fish.anchor.core.VerifyFailureVerdict,
        detailMsg: String,
    ) {
        YumaoVoiceSpeaker.triggerAlertFeedback(this, verdict.vibratePatternMs, verdict.toneLevel)
        if (verdict.bankPenaltyMin > 0) {
            val newBal = YumaoPrefs.addBreakBankMinutes(this, -verdict.bankPenaltyMin)
            YumaoDb.get(this).saveMemory(
                kind = "system_audit",
                title = "⚠️ 连续 ${verdict.consecutiveFails} 次验收未过扣 -${verdict.bankPenaltyMin}m",
                content = "$detailMsg（余额 ${newBal}m）",
            )
        }
        if (verdict.allowHonestStop) {
            honestStopBtn.visibility = View.VISIBLE
        }
        if (verdict.toneLevel >= 2) {
            YumaoVoiceSpeaker.speakPrivateHeadsetCoach(
                this,
                "连续第 ${verdict.consecutiveFails} 次验收未通过，请直接拍草稿纸或点诚实止损重开十分钟。",
                forceSpeakerIfStrict = YumaoPrefs.sanctuaryMode(this) == SanctuaryEnforcementMode.STRICT_PORTAL,
            )
        }
        feedbackTv.visibility = View.VISIBLE
        feedbackTv.setTextColor(ClaudeTheme.vermilion())
        feedbackTv.text = "$detailMsg\n${verdict.bannerMessage}"
        MotionKit.shakeError(feedbackTv)
    }

    companion object {
        private const val REQ_PICK_IMAGE = 8101
        private const val REQ_CAPTURE_CAMERA = 8103
        const val EXTRA_PREFILL_NOTE = "prefill_note"
        const val EXTRA_TARGET_STAR_ID = "target_star_id"
    }
}
