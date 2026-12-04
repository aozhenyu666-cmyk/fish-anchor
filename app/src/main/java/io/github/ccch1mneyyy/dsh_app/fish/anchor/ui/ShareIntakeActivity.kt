package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.a11y.GeminiLauncher
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.AnchorStore
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorKeeperService

class ShareIntakeActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AnchorStore.init(this)
        val dark = ClaudeTheme.isDark(this)
        ClaudeTheme.applyEdgeBars(window, dark)

        val sharedText = extractSharedText(intent)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }

        val root = ScrollView(this).apply {
            setBackgroundColor(ClaudeTheme.bgColor(dark))
        }
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = dp(20)
            setPadding(p, dp(36), p, p)
        }
        val card = ClaudeTheme.makeCard(this, dark)
        card.addView(ClaudeTheme.makeDisplayTitle(this, dark, "存入「语锚·静默」靶子仓", 20f).apply {
            setPadding(0, 0, 0, dp(6))
        })
        card.addView(ClaudeTheme.makeMutedText(this, dark, "直接粘贴或分享笔记、错题、临时念头，下次进 Gemini 自动带料打包。").apply {
            setPadding(0, 0, 0, dp(12))
        })

        val edit = ClaudeTheme.makeEditText(this, dark, "输入要带进 Gemini 的材料...").apply {
            setText(sharedText)
            minLines = 5
            maxLines = 12
        }
        card.addView(edit)

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(14), 0, 0)
        }
        val saveBtn = ClaudeTheme.makeStoneButton(this, dark, "置顶存入").apply {
            setOnClickListener {
                val added = AnchorStore.addFragments(this@ShareIntakeActivity, edit.text.toString(), source = "share", pinFirst = true)
                AnchorKeeperService.ensureRunning(this@ShareIntakeActivity)
                Toast.makeText(this@ShareIntakeActivity, "已收入 $added 条靶子", Toast.LENGTH_SHORT).show()
                finish()
            }
        }
        val launchBtn = ClaudeTheme.makeTerracottaButton(this, "存入并进 Gemini").apply {
            setOnClickListener {
                AnchorStore.addFragments(this@ShareIntakeActivity, edit.text.toString(), source = "share", pinFirst = true)
                AnchorKeeperService.ensureRunning(this@ShareIntakeActivity)
                GeminiLauncher.launchPlanPass(this@ShareIntakeActivity)
                finish()
            }
        }
        row.addView(saveBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(10) })
        row.addView(launchBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.35f))
        card.addView(row)

        wrap.addView(card)
        wrap.addView(TextView(this).apply {
            text = "关闭"
            textSize = 14f
            typeface = ClaudeTheme.thickTitleTypeface()
            setTextColor(ClaudeTheme.inkMuted(dark))
            setPadding(dp(8), dp(8), dp(8), dp(8))
            setOnClickListener { finish() }
        })
        root.addView(wrap)
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        AnchorStore.ownUiResumed = true
    }

    override fun onPause() {
        AnchorStore.ownUiResumed = false
        super.onPause()
    }

    private fun extractSharedText(intent: Intent?): String {
        if (intent == null) return ""
        val parts = ArrayList<String>()
        intent.getStringExtra(Intent.EXTRA_SUBJECT)?.trim()?.takeIf { it.isNotEmpty() }?.let(parts::add)
        intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()?.takeIf { it.isNotEmpty() }?.let(parts::add)
        intent.getStringArrayListExtra(Intent.EXTRA_TEXT)?.forEach {
            it?.trim()?.takeIf { s -> s.isNotEmpty() }?.let(parts::add)
        }
        return parts.joinToString("\n")
    }
}
