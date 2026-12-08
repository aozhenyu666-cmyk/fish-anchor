package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.app.Activity
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DefensiveVerificationEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchOutcome
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.EntertainmentFreezeController
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoVoiceSpeaker
import java.security.MessageDigest
import java.util.Calendar
import java.util.TimeZone

/**
 * Zero-permission 10-minute Verification Desk:
 * - Accepts a short writing/communication note OR a screenshot picked via Android Storage Access Framework (`ACTION_OPEN_DOCUMENT`).
 * - Computes SHA-256 on the image bytes to reject re-submitting the exact same old screenshot.
 * - Updates daily AM/PM verification unit counts, awards +4~5m break bank, and evaluates DefensiveLock exit cleanly.
 */
class VerificationSubmitActivity : Activity() {
    private var appliedThemeSig = ""
    private var pickedUri: Uri? = null
    private var pickedHash: String = ""

    private lateinit var lockStatusPill: TextView
    private lateinit var noteEt: EditText
    private lateinit var previewIv: ImageView
    private lateinit var screenshotInfoTv: TextView
    private lateinit var feedbackTv: TextView
    private lateinit var shareGeminiBtn: View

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
            setPadding(dp(18), dp(20), dp(18), dp(28))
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
            ClaudeTheme.makeDisplayTitle(this, dark, "10m 编写与截图验收台", 19.5f),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        root.addView(topBar)

        val decision = EntertainmentFreezeController.evaluateCurrentDefensiveLock(this)
        val card = ClaudeTheme.makeCard(this, dark)
        lockStatusPill = ClaudeTheme.makePillBadge(
            this,
            dark,
            "${decision.statusBadge} · ${decision.reason.take(28)}",
            if (decision.shouldKeepLocked) ClaudeTheme.warnAmber() else ClaudeTheme.okGreen(),
        )
        card.addView(
            lockStatusPill,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(10) },
        )

        card.addView(
            ClaudeTheme.makeBodyText(
                this,
                dark,
                "不必死卡学习软件：你可以用 **截图 + 4字简述**（奖 +5m 存款），也可以直接写 **≥10 字编写进度 / 刚才交流的核心话语**（奖 +4m 存款）。每个单位计作 1 格 10 分钟验收。",
                13.5f,
            ).apply { setPadding(0, 0, 0, dp(10)) },
        )

        noteEt = ClaudeTheme.makeEditText(
            this,
            dark,
            "写下你刚才 10m 写的/交流的一句话（选图后写≥4字，纯文字写≥10字）",
        ).apply {
            minLines = 3
            val prefill = intent?.getStringExtra(EXTRA_PREFILL_NOTE).orEmpty().trim()
            if (prefill.isNotEmpty()) setText(prefill)
        }
        card.addView(
            noteEt,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(10) },
        )

        card.addView(
            ClaudeTheme.makeStoneButton(this, dark, "🖼 选取截图 / 纸笔拍照作为验收证据（零权限直选）").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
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
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(8) },
        )

        screenshotInfoTv = ClaudeTheme.makeMutedText(this, dark, "未选择截图（可选：也可纯靠编写/交流一句话提交）", 12f).apply {
            setPadding(dp(2), 0, dp(2), dp(8))
        }
        card.addView(screenshotInfoTv)

        previewIv = ImageView(this).apply {
            visibility = View.GONE
            adjustViewBounds = true
            maxHeight = dp(200)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        card.addView(
            previewIv,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(10) },
        )

        feedbackTv = ClaudeTheme.makeBodyText(this, dark, "", 13f).apply {
            visibility = View.GONE
            setTextColor(ClaudeTheme.errRed())
            setPadding(dp(2), 0, dp(2), dp(8))
        }
        card.addView(feedbackTv)

        card.addView(
            ClaudeTheme.makeTerracottaButton(this, "✅ 提交 10 分钟验收单位 (+4~5m 放风)").apply {
                setOnClickListener { submitVerification() }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(8) },
        )

        shareGeminiBtn = ClaudeTheme.makeStoneButton(this, dark, "🤖 带截图和笔记发给 Gemini 验货").apply {
            visibility = View.GONE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setOnClickListener { sharePickedImageToGemini() }
        }
        card.addView(shareGeminiBtn)

        root.addView(card)
        scroll.addView(root)
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        if (appliedThemeSig != ClaudeTheme.activeThemeSignature(this)) {
            recreate()
        }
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
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
                .joinToString("") { "%02x".format(it) }
            val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            pickedUri = uri
            pickedHash = digest
            if (bmp != null) {
                previewIv.setImageBitmap(bmp)
                previewIv.visibility = View.VISIBLE
            }
            shareGeminiBtn.visibility = View.VISIBLE
            screenshotInfoTv.text = "● 已挂接图片 (${bytes.size / 1024}KB · 指纹 ${digest.take(10)}…)"
            screenshotInfoTv.setTextColor(ClaudeTheme.okGreen())
            feedbackTv.visibility = View.GONE
        }.onFailure { t ->
            Toast.makeText(this, "图片读取失败：${t.message?.take(40)}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun submitVerification() {
        val db = YumaoDb.get(this)
        val recentHashes = db.listRecentScreenshotHashes(limit = 12)
        val note = noteEt.text.toString().trim()
        val res = DefensiveVerificationEngine.validateVerificationEvidence(note, pickedHash, recentHashes)
        if (!res.passed) {
            feedbackTv.visibility = View.VISIBLE
            feedbackTv.text = res.reason
            MotionKit.shakeError(feedbackTv)
            return
        }

        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = now }
        val period = if (cal.get(Calendar.HOUR_OF_DAY) < 14) "am" else "pm"
        db.recordVerificationUnit(
            period = period,
            noteText = note,
            screenshotUri = pickedUri?.toString().orEmpty(),
            screenshotHash = pickedHash,
            unitMinutes = 10,
            bankAwardMin = res.bonusBankMin,
            nowWallMs = now,
        )
        val newBal = YumaoPrefs.addBreakBankMinutes(this, res.bonusBankMin)
        db.logDispatchEvent(
            channel = "verification_10m",
            target = if (res.hasScreenshot) "截图+简述验收" else "编写/交流验收",
            outcome = DispatchOutcome.COMPLETED,
            durationSec = 600,
            bankDeltaMin = res.bonusBankMin,
            verdictText = note,
            nowWallMs = now,
        )
        db.saveMemory(
            kind = "review",
            title = if (res.hasScreenshot) "📸 10m截图验收 (+${res.bonusBankMin}m)" else "✍️ 10m编写验收 (+${res.bonusBankMin}m)",
            content = note,
        )
        db.appendChatMessage(
            role = "assistant",
            content = "${res.reason}｜记录：$note（当前放风余额 ${newBal}m）",
            toolBadges = listOf("📸 10m验收过关", "+${res.bonusBankMin}m存款"),
            moodTag = "证据验收",
        )

        val nextDecision = EntertainmentFreezeController.evaluateCurrentDefensiveLock(this)
        val extraMsg = if (!nextDecision.shouldKeepLocked) {
            " 今日保底已过线，非学习段防御锁已解除！"
        } else {
            " ${nextDecision.statusBadge}"
        }
        YumaoVoiceSpeaker.speak(this, "10分钟验收过关，放风金库入账${res.bonusBankMin}分钟。")
        Toast.makeText(this, "验收成功 (+${res.bonusBankMin}m)。$extraMsg", Toast.LENGTH_LONG).show()
        setResult(RESULT_OK)
        finish()
    }

    private fun sharePickedImageToGemini() {
        val uri = pickedUri ?: return
        val note = noteEt.text.toString().trim().ifBlank { "这是我刚才 10 分钟的实做截图，请帮我挑刺验收并输出下一步。" }
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, note)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (packageManager.getLaunchIntentForPackage(ProtectedAppPolicy.GEMINI_PACKAGE) != null) {
                setPackage(ProtectedAppPolicy.GEMINI_PACKAGE)
            }
        }
        runCatching {
            startActivity(Intent.createChooser(sendIntent, "把截图和进度发给 Gemini"))
        }.onFailure {
            Toast.makeText(this, "无法直接唤起带图分享，请先在下方直接提交本机验收", Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        private const val REQ_PICK_IMAGE = 8101
        const val EXTRA_PREFILL_NOTE = "prefill_note"
    }
}
