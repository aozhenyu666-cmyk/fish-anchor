package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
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
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ContextRouterKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchOutcome
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HardVerificationEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LedgerCategory
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LedgerEntryType
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.OneBoxVerificationInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PorcelainTokens
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.WindowOverlayGuard
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.EntertainmentFreezeController
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.GeminiLiveProbe
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.LifeLedgerExporter
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ScreenshotHandoffHelper
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoApiAgent
import java.security.MessageDigest
import java.util.Calendar
import java.util.TimeZone

/**
 * V10 Porcelain 1-Box Hard Verification Desk:
 * - Zero emoji, porcelain thick-card aesthetics.
 * - Top highlighted random/Gemini question prompt + single low-friction text input box + 1-tap category pill.
 * - Optional fresh (<=20m) screenshot with SHA-256 & 64-bit aHash distance check.
 * - Variable-ratio random audit reveal + celebratory Stamp Slam haptic seal on pass.
 */
class VerificationSubmitActivity : Activity() {
    private var appliedThemeSig = ""
    private var pickedUri: Uri? = null
    private var pickedSha256: String = ""
    private var pickedAHash: String = ""
    private var pickedModifiedWallMs: Long = 0L
    private var selectedCategory: LedgerCategory = LedgerCategory.STUDY
    private var selectedStarId: String = ""
    private var promptSeed: Int = 0
    private var deepSeekFollowUpDone: Boolean = false
    private var submittingAsync: Boolean = false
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
            ClaudeTheme.makeGhostChip(this, false, "返回") { finish() },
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

        val card = ClaudeTheme.makePorcelainCard(this, topAccentColor = ClaudeTheme.signalAccent())
        val activeChallenge = YumaoPrefs.activeChallengeState(this)
        val challengePillText = when {
            activeChallenge == null -> "未绑挑战码（自由提交）"
            activeChallenge.status == ChallengeCodeStatus.TAINTED -> "⚠️ 挑战码 ${activeChallenge.code} 已污染 (${activeChallenge.taintOffenderPkg})"
            else -> "🛡 挑战码 ${activeChallenge.code} 干净有效"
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
                bottomMargin = dp(10)
            },
        )

        // Top Guiding Question Banner
        val qBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = ClaudeTheme.mistTintedDrawable(this@VerificationSubmitActivity, 14)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        qBox.addView(ClaudeTheme.makeEyebrow(this, false, "提示问题（顺着写 1 段真实进度即可）"))
        qBox.addView(ClaudeTheme.makeBodyText(this, false, chosenQuestion, 14f))
        card.addView(
            qBox,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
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

        // Single Low-Friction Anti-Paste Input Box (Doubao voice dictation preserved)
        bodyEt = ClaudeTheme.makeNoPasteEditText(this, false, "写 1 段话（禁粘贴 · 可直接用豆包语音口述 ≥10字；附图仅需 ≥4字）").apply {
            minLines = 3
            val prefill = intent?.getStringExtra(EXTRA_PREFILL_NOTE).orEmpty().trim()
            if (prefill.isNotEmpty()) setText(prefill)
        }
        card.addView(
            bodyEt,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            },
        )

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
            ClaudeTheme.makeStoneButton(this, false, "自动抓近20m最新截图").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setOnClickListener {
                    if (!ScreenshotHandoffHelper.hasImageReadPermission(this@VerificationSubmitActivity)) {
                        val perm = if (android.os.Build.VERSION.SDK_INT >= 33) {
                            android.Manifest.permission.READ_MEDIA_IMAGES
                        } else {
                            android.Manifest.permission.READ_EXTERNAL_STORAGE
                        }
                        requestPermissions(arrayOf(perm), 8102)
                        Toast.makeText(this@VerificationSubmitActivity, "请先授予相册读取权限，或点右侧手动选图", Toast.LENGTH_LONG).show()
                        return@setOnClickListener
                    }
                    val fresh = ScreenshotHandoffHelper.queryLatestFreshImage(this@VerificationSubmitActivity)
                    if (fresh == null) {
                        Toast.makeText(this@VerificationSubmitActivity, "近 20 分钟内未发现新截图", Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                    pickedUri = fresh.uri
                    pickedSha256 = fresh.sha256
                    pickedAHash = fresh.aHash
                    pickedModifiedWallMs = fresh.modifiedWallMs
                    runCatching {
                        contentResolver.openInputStream(fresh.uri)?.use { stream ->
                            BitmapFactory.decodeStream(stream, null, BitmapFactory.Options().apply { inSampleSize = 4 })
                        }
                    }.getOrNull()?.let { bmp ->
                        previewIv.setImageBitmap(bmp)
                        previewIv.visibility = View.VISIBLE
                    }
                    auditCol.visibility = View.GONE
                    picInfoTv.text = "已自动抓取：${fresh.displayName} (${fresh.sizeKb}KB · ${fresh.aHash.take(8).ifBlank { fresh.sha256.take(8) }})"
                    picInfoTv.setTextColor(ClaudeTheme.signalAccent())
                    feedbackTv.visibility = View.GONE
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.15f).apply { marginEnd = dp(6) },
        )
        autoPicRow.addView(
            ClaudeTheme.makeStoneButton(this, false, "手动相册选图").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setOnClickListener {
                    val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "image/*"
                    }
                    runCatching { startActivityForResult(pick, REQ_PICK_IMAGE) }.onFailure {
                        Toast.makeText(this@VerificationSubmitActivity, "未检测到文件选择器", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.9f),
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
        card.addView(
            ClaudeTheme.makeStoneButton(this, false, "1 键交图 + 简报直投 Gemini (ACTION_SEND)").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setOnClickListener {
                    val note = bodyEt.text.toString().trim()
                    val brief = GeminiLiveProbe.buildTargetedBriefSync(
                        this@VerificationSubmitActivity,
                        ContextRouterKind.VERIFY_15M,
                        extraNote = note,
                    )
                    val targetUri = pickedUri ?: ScreenshotHandoffHelper.queryLatestFreshImage(this@VerificationSubmitActivity)?.uri
                    val (_, msg) = ScreenshotHandoffHelper.sendToGeminiMultimodal(
                        this@VerificationSubmitActivity,
                        brief,
                        targetUri,
                    )
                    Toast.makeText(this@VerificationSubmitActivity, msg, Toast.LENGTH_LONG).show()
                }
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
        val picOk = pickedSha256.isNotEmpty()
        val dsOk = YumaoPrefs.apiKey(this).isNotBlank()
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
        styleLatch(latch2Tv, picOk, "20m 图戳")
        styleLatch(latch3Tv, dsOk, if (dsOk) "DS视觉就绪" else "离线核销")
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

    override fun onResume() {
        super.onResume()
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

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_PICK_IMAGE || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        runCatching {
            val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return
            val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            val modifiedMs = runCatching {
                contentResolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_LAST_MODIFIED), null, null, null)?.use { c ->
                    if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else 0L
                } ?: 0L
            }.getOrDefault(0L)
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = 4 })
            val aHash = if (bmp != null) computeAHash(bmp) else ""
            pickedUri = uri
            pickedSha256 = sha
            pickedAHash = aHash
            pickedModifiedWallMs = modifiedMs
            if (bmp != null) {
                previewIv.setImageBitmap(bmp)
                previewIv.visibility = View.VISIBLE
            }
            auditCol.visibility = View.GONE
            picInfoTv.text = "已挂载最新图 (${bytes.size / 1024}KB · ${aHash.take(8).ifBlank { sha.take(8) }})"
            picInfoTv.setTextColor(ClaudeTheme.signalAccent())
            refreshTriLatches()
            feedbackTv.visibility = View.GONE
        }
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
        val hasPic = pickedSha256.isNotEmpty()
        val res = HardVerificationEngine.validateOneBox(
            OneBoxVerificationInput(
                bodyText = bodyEt.text.toString(),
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
            ),
        )

        if (!res.passed) {
            feedbackTv.visibility = View.VISIBLE
            feedbackTv.text = res.reason
            if (res.needsRandomAudit) {
                auditCol.visibility = View.VISIBLE
                auditEt.requestFocus()
            }
            MotionKit.shakeError(feedbackTv)
            return
        }

        val bodyClean = bodyEt.text.toString().trim()
        if (YumaoPrefs.apiKey(this).isNotBlank() && !deepSeekFollowUpDone) {
            submittingAsync = true
            feedbackTv.visibility = View.VISIBLE
            feedbackTv.text = if (hasPic) "DeepSeek 多模态图审校验中 (≤6s)..." else "DeepSeek 反套话快审中 (≤6s)..."
            YumaoApiAgent.verifyMultimodalSubmissionAsync(this, bodyClean, pickedUri) { outcome ->
                bodyEt.post {
                    submittingAsync = false
                    if (!outcome.passed && outcome.fromApi) {
                        deepSeekFollowUpDone = true
                        feedbackTv.visibility = View.VISIBLE
                        val q = outcome.followUpQuestion.ifBlank { "请补充 1 个刚才做题/实干的具体数字或公式细节" }
                        feedbackTv.text = "DS 反套话打回 (${outcome.score}分)：${outcome.critique}\n追问：$q（补充后再点提交即可）"
                        MotionKit.shakeError(feedbackTv)
                    } else {
                        val tag = buildString {
                            if (outcome.fromApi) append(" · DS ${outcome.score}分")
                            if (outcome.visionUsed) append("[视觉图审]")
                            if (outcome.sparkQuiz != null) append(" · 已生成1道时之轮变式题")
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
        runCatching {
            val dayKey = YumaoDb.todayKey(now)
            val prevJournal = YumaoPrefs.dayJournalFor(this, dayKey)
            if (prevJournal == null || prevJournal.focusLine.isBlank()) {
                YumaoPrefs.saveDayJournal(
                    this,
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayJournalNote(
                        dayKey = dayKey,
                        focusLine = bodyClean.take(44),
                        energyScore = prevJournal?.energyScore ?: 4,
                        summaryLine = prevJournal?.summaryLine.orEmpty(),
                    ),
                )
            }
        }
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
        val nextOpen = db.listTodaySlices().firstOrNull { it.status == "open" }
        if (nextOpen != null) {
            YumaoPrefs.setPinnedFocusAnchor12(this, nextOpen.title.take(12))
        }
        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ArbiterRuntimeCache.invalidateAndRefreshAsync(this)
        YumaoPrefs.recordVerificationVisualType(this, hasScreenshot = hasPic)
        YumaoPrefs.resetConsecutiveLockHits(this)
        YumaoPrefs.setSilentFlipUntilWallMs(this, 0L)
        YumaoPrefs.clearEscalationState(this, now)
        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.RefreezeAlarmReceiver.cancelEscalationTick(this)

        var challengeNote = ""
        var actualAward = res.bonusBankMin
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

    companion object {
        private const val REQ_PICK_IMAGE = 8101
        const val EXTRA_PREFILL_NOTE = "prefill_note"
        const val EXTRA_TARGET_STAR_ID = "target_star_id"
    }
}
