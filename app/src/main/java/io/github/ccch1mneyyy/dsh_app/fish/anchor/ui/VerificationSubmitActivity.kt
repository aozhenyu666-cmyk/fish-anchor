package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchOutcome
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HardVerificationEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HardVerificationInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LedgerCategory
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LedgerEntryType
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.WindowOverlayGuard
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.EntertainmentFreezeController
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.LifeLedgerExporter
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.UsageStatsCollector
import java.security.MessageDigest
import java.util.Calendar
import java.util.TimeZone

/**
 * V9 Anti-Fluff 10-minute 3-Slot Hard Verification Desk:
 * - Enforces 9-minute physical elapsed wall since last submission.
 * - Requires 3 structured slots (推进内容 / 卡点新念头 / 下步动作) + category tag.
 * - Validates visual proof via SHA-256 + timestamp freshness (<=20m) + 64-bit aHash distance (>=5).
 * - Writes unified `life_ledger_entries` + `verification_units` + triggers auto Obsidian export.
 */
class VerificationSubmitActivity : Activity() {
    private var appliedThemeSig = ""
    private var pickedUri: Uri? = null
    private var pickedSha256: String = ""
    private var pickedAHash: String = ""
    private var pickedModifiedWallMs: Long = 0L
    private var selectedCategory: LedgerCategory = LedgerCategory.STUDY

    private lateinit var doneEt: EditText
    private lateinit var thoughtEt: EditText
    private lateinit var nextEt: EditText
    private lateinit var previewIv: ImageView
    private lateinit var screenshotInfoTv: TextView
    private lateinit var feedbackTv: TextView
    private lateinit var shareGeminiBtn: View
    private val catViews = ArrayList<Pair<LedgerCategory, TextView>>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appliedThemeSig = ClaudeTheme.activeThemeSignature(this)
        val dark = ClaudeTheme.isDark(this)
        ClaudeTheme.applyEdgeBars(window, dark)

        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val scroll = ScrollView(this).apply {
            setBackgroundColor(ClaudeTheme.bgColor(dark))
            isFillViewport = true
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(28))
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(12))
        }
        topBar.addView(
            ClaudeTheme.makeGhostChip(this, dark, "‹ 返回") { finish() },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(10)
            },
        )
        topBar.addView(
            ClaudeTheme.makeDisplayTitle(this, dark, "10m 硬验收台", 19.5f),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        root.addView(topBar)

        val db = YumaoDb.get(this)
        val now = System.currentTimeMillis()
        val lastMs = db.lastVerificationWallMs()
        val elapsedMin = if (lastMs > 0L) ((now - lastMs) / 60_000L).toInt() else 99
        val wallOk = lastMs == 0L || elapsedMin >= HardVerificationEngine.MIN_ELAPSED_WALL_MIN
        val liveSec = YumaoPrefs.todayLiveOnlineSec(this)
        val decision = EntertainmentFreezeController.evaluateCurrentDefensiveLock(this)

        val card = ClaudeTheme.makeCard(this, dark)
        card.addView(
            ClaudeTheme.makePillBadge(
                this,
                dark,
                if (wallOk) "● 时间墙已就绪 · ${decision.statusBadge}" else "⏳ 距上次仅 ${elapsedMin}m（满9m可提交）",
                if (wallOk) ClaudeTheme.okGreen() else ClaudeTheme.warnAmber(),
            ),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(8) },
        )
        card.addView(
            ClaudeTheme.makeMutedText(
                this,
                dark,
                "每格过关奖 +4m 娱乐存款，同步记入【长期档案】并落盘 Obsidian。今日 Live 伴航 ${liveSec / 60}m。",
                12f,
            ).apply { setPadding(0, 0, 0, dp(10)) },
        )

        // Category pills
        val catRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        LedgerCategory.entries.forEach { cat ->
            val tv = TextView(this).apply {
                text = cat.label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = ClaudeTheme.thickTitleTypeface()
                setPadding(dp(10), dp(5), dp(10), dp(5))
                setOnClickListener {
                    selectedCategory = cat
                    refreshCatPills(dark)
                }
            }
            catViews.add(cat to tv)
            catRow.addView(tv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(6)
            })
        }
        refreshCatPills(dark)
        card.addView(catRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(12)
        })

        // Slot 1
        card.addView(ClaudeTheme.makeEyebrow(this, dark, "1. 刚具体推进了什么？（截图后≥4字 / 无图≥12字）"))
        doneEt = ClaudeTheme.makeEditText(this, dark, "例：资料分析P18做完6题，看懂基期比重差公式").apply {
            minLines = 2
            val prefill = intent?.getStringExtra(EXTRA_PREFILL_NOTE).orEmpty().trim()
            if (prefill.isNotEmpty()) setText(prefill)
        }
        card.addView(doneEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(10)
        })

        // Slot 2
        card.addView(ClaudeTheme.makeEyebrow(this, dark, "2. 冒出什么新念头或卡点？（自动入碎片库，可简写）"))
        thoughtEt = ClaudeTheme.makeEditText(this, dark, "例：分母增长率正负号老看错 / 需要查妈妈医保年限").apply {
            minLines = 2
        }
        card.addView(thoughtEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(10)
        })

        // Slot 3
        card.addView(ClaudeTheme.makeEyebrow(this, dark, "3. 下个 10 分钟唯一动手点？（≥4字，定死下一步）"))
        nextEt = ClaudeTheme.makeEditText(this, dark, "例：立刻刷第2篇5题并用红笔圈出比重字眼").apply {
            minLines = 1
        }
        card.addView(nextEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(12)
        })

        // Screenshot picker
        card.addView(
            ClaudeTheme.makeStoneButton(this, dark, "🖼 选取近20分钟内截图 / 纸笔拍照（校验指纹与时间戳）").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setOnClickListener {
                    val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "image/*"
                    }
                    runCatching { startActivityForResult(pick, REQ_PICK_IMAGE) }.onFailure {
                        Toast.makeText(this@VerificationSubmitActivity, "系统未提供图片选择器", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            },
        )

        screenshotInfoTv = ClaudeTheme.makeMutedText(this, dark, "未选截图（若无图且近15m无Live在线，需三槽实质文字≥28字）", 11.5f).apply {
            setPadding(dp(2), 0, dp(2), dp(8))
        }
        card.addView(screenshotInfoTv)

        previewIv = ImageView(this).apply {
            visibility = View.GONE
            adjustViewBounds = true
            maxHeight = dp(180)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        card.addView(previewIv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(10)
        })

        feedbackTv = ClaudeTheme.makeBodyText(this, dark, "", 13f).apply {
            visibility = View.GONE
            setTextColor(ClaudeTheme.errRed())
            setPadding(dp(2), 0, dp(2), dp(8))
        }
        card.addView(feedbackTv)

        card.addView(
            ClaudeTheme.makeTerracottaButton(this, "✅ 提交 10m 硬验收 (+4m 存款 & 入档案)").apply {
                setOnClickListener { submitVerification() }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            },
        )

        shareGeminiBtn = ClaudeTheme.makeStoneButton(this, dark, "🤖 带图和三槽记录发给 Gemini 挑刺").apply {
            visibility = View.GONE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setOnClickListener { sharePickedImageToGemini() }
        }
        card.addView(shareGeminiBtn)

        root.addView(card)
        scroll.addView(root)
        setContentView(scroll)
    }

    private fun refreshCatPills(dark: Boolean) {
        catViews.forEach { (cat, tv) ->
            val active = cat == selectedCategory
            tv.setTextColor(if (active) ClaudeTheme.primaryCtaInk(dark) else ClaudeTheme.inkPrimary(dark))
            tv.background = ClaudeTheme.buttonBackground(
                this,
                if (active) ClaudeTheme.signalAccent() else ClaudeTheme.softPillColor(dark),
                ClaudeTheme.rippleTintColor(dark),
                radiusDp = 999,
            )
        }
    }

    override fun onResume() {
        super.onResume()
        AnchorA11yService.ownUiResumed = true
        WindowOverlayGuard.dismissInterceptOverlays()
        if (appliedThemeSig != ClaudeTheme.activeThemeSignature(this)) {
            recreate()
        }
    }

    override fun onPause() {
        AnchorA11yService.ownUiResumed = false
        super.onPause()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_PICK_IMAGE || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        runCatching {
            val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
            if (bytes == null || bytes.isEmpty()) {
                Toast.makeText(this, "读取图片内容为空", Toast.LENGTH_SHORT).show()
                return
            }
            val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            val modifiedMs = queryModifiedMs(uri)
            val fullBmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = 4 })
            val aHash = if (fullBmp != null) computeAHash(fullBmp) else ""

            pickedUri = uri
            pickedSha256 = sha
            pickedAHash = aHash
            pickedModifiedWallMs = modifiedMs
            if (fullBmp != null) {
                previewIv.setImageBitmap(fullBmp)
                previewIv.visibility = View.VISIBLE
            }
            shareGeminiBtn.visibility = View.VISIBLE
            val timeTag = if (modifiedMs > 0L) {
                val minsAgo = ((System.currentTimeMillis() - modifiedMs) / 60_000L).coerceAtLeast(0L)
                " · 拍摄于 ${minsAgo}m 前"
            } else ""
            screenshotInfoTv.text = "● 已挂接图片 (${bytes.size / 1024}KB · 指纹 ${aHash.take(8).ifBlank { sha.take(8) }}$timeTag)"
            screenshotInfoTv.setTextColor(ClaudeTheme.okGreen())
            feedbackTv.visibility = View.GONE
        }.onFailure { t ->
            Toast.makeText(this, "图片读取失败：${t.message?.take(40)}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun queryModifiedMs(uri: Uri): Long = runCatching {
        contentResolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_LAST_MODIFIED), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else 0L
        } ?: 0L
    }.getOrDefault(0L)

    private fun computeAHash(bmp: Bitmap): String {
        val small = Bitmap.createScaledBitmap(bmp, 8, 8, true)
        val pixels = IntArray(64)
        var idx = 0
        for (y in 0 until 8) {
            for (x in 0 until 8) {
                val px = small.getPixel(x, y)
                val lum = (Color.red(px) * 30 + Color.green(px) * 59 + Color.blue(px) * 11) / 100
                pixels[idx++] = lum
            }
        }
        return HardVerificationEngine.compute64BitAHashFromGrayscale8x8(pixels)
    }

    private fun submitVerification() {
        val db = YumaoDb.get(this)
        val now = System.currentTimeMillis()
        val recentEntMin = runCatching {
            val sum = UsageStatsCollector.collectRecentDaysSync(this, 1)
            sum?.entertainmentMin ?: 0
        }.getOrDefault(0)

        val result = HardVerificationEngine.validate(
            HardVerificationInput(
                doneSlot = doneEt.text.toString(),
                thoughtSlot = thoughtEt.text.toString(),
                nextSlot = nextEt.text.toString(),
                hasScreenshot = pickedSha256.isNotEmpty(),
                screenshotSha256 = pickedSha256,
                screenshotAHash = pickedAHash,
                screenshotModifiedWallMs = pickedModifiedWallMs,
                recentSha256s = db.listRecentScreenshotHashes(limit = 20),
                recentAHashes = db.listRecentVerificationAHashes(limit = 12),
                lastVerifyWallMs = db.lastVerificationWallMs(),
                recent10mEntertainmentMin = if (recentEntMin >= 30) 3 else 0,
                recent15mLiveSec = YumaoPrefs.todayLiveOnlineSec(this),
                nowWallMs = now,
            ),
        )

        if (!result.passed) {
            feedbackTv.visibility = View.VISIBLE
            feedbackTv.text = result.reason
            MotionKit.shakeError(feedbackTv)
            return
        }

        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = now }
        val period = if (cal.get(Calendar.HOUR_OF_DAY) < 14) "am" else "pm"
        val doneClean = doneEt.text.toString().trim()
        val thoughtClean = thoughtEt.text.toString().trim()
        val nextClean = nextEt.text.toString().trim()

        db.recordVerificationUnit(
            period = period,
            noteText = result.combinedSummary,
            screenshotUri = pickedUri?.toString().orEmpty(),
            screenshotHash = pickedSha256,
            unitMinutes = 10,
            bankAwardMin = result.bonusBankMin,
            nowWallMs = now,
        )
        db.insertLifeLedgerEntry(
            entryType = LedgerEntryType.VERIFY_10M,
            category = selectedCategory,
            title = doneClean.take(48),
            doneSlot = doneClean,
            thoughtSlot = thoughtClean,
            nextSlot = nextClean,
            screenshotUri = pickedUri?.toString().orEmpty(),
            screenshotAHash = pickedAHash,
            durationMin = 10,
            nowWallMs = now,
        )
        if (thoughtClean.length >= 3) {
            db.saveMemory("fragment", "[${selectedCategory.label}] ${thoughtClean.take(30)}", thoughtClean)
        }
        val newBal = YumaoPrefs.addBreakBankMinutes(this, result.bonusBankMin)
        db.logDispatchEvent(
            channel = "hard_verification_10m",
            target = "${selectedCategory.tag} · ${doneClean.take(24)}",
            outcome = DispatchOutcome.COMPLETED,
            durationSec = 600,
            bankDeltaMin = result.bonusBankMin,
            verdictText = result.combinedSummary,
            nowWallMs = now,
        )
        LifeLedgerExporter.autoExportTodayAsync(this)
        WindowOverlayGuard.showOrUpdateCapsule(this)

        val lockDec = EntertainmentFreezeController.evaluateCurrentDefensiveLock(this)
        val statusMsg = if (!lockDec.shouldKeepLocked) {
            "今日保底已达标，非学习段解锁！(存款余 ${newBal}m)"
        } else {
            "过关 +${result.bonusBankMin}m 存款(余 ${newBal}m) · ${lockDec.statusBadge}"
        }
        Toast.makeText(this, statusMsg, Toast.LENGTH_LONG).show()
        setResult(RESULT_OK)
        finish()
    }

    private fun sharePickedImageToGemini() {
        val uri = pickedUri ?: return
        val msg = "这是我刚推进的 10 分钟实做进度：${doneEt.text}；卡点：${thoughtEt.text}。请挑刺并给出1个追问。"
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, msg)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (packageManager.getLaunchIntentForPackage(ProtectedAppPolicy.GEMINI_PACKAGE) != null) {
                setPackage(ProtectedAppPolicy.GEMINI_PACKAGE)
            }
        }
        runCatching {
            startActivity(Intent.createChooser(sendIntent, "带图发给 Gemini 验货"))
        }.onFailure {
            Toast.makeText(this, "无法直接唤起带图分享，请先直接提交硬验收", Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        private const val REQ_PICK_IMAGE = 8101
        const val EXTRA_PREFILL_NOTE = "prefill_note"
    }
}
