package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PorcelainTokens
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorLiveSignalSensor
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.GeminiLiveProbe
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.LifeLedgerExporter

/**
 * V14 Full-Screen Hard Gate Activity (Morninggate / AlarmClockXtreme style):
 * - Wakes / shows over lock screen, blocks Back key, no "Add to whitelist" leak.
 * - MODE_LIVE_REQUIRED: enforces Gemini Live presence; polls hardware signals every 1s
 *   and automatically closes once Live comes back online!
 * - MODE_HARD_BLOCK: full-screen entertainment block gate (leads to 15m verification or Live).
 */
class LiveEnforcerGateActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private var gateMode: String = MODE_LIVE_REQUIRED
    private var reasonText: String = ""
    private var offlineSec: Int = 0
    private var strikesIn10m: Int = 0
    private var blockedLabel: String = ""

    private lateinit var badgeTv: TextView
    private lateinit var titleTv: TextView
    private lateinit var metaTv: TextView
    private lateinit var cooldownBox: LinearLayout
    private lateinit var cooldownTimerTv: TextView
    private lateinit var yieldPanel: LinearLayout
    private var yieldPanelVisible = false

    private val ticker = object : Runnable {
        override fun run() {
            val now = System.currentTimeMillis()
            if (gateMode == MODE_LIVE_REQUIRED) {
                val hw = AnchorLiveSignalSensor.collectSync(this@LiveEnforcerGateActivity)
                val liveOn = hw.effectiveMicOrVoice || hw.effectiveScreenShare || hw.effectiveCamera || AnchorA11yService.latestGuidedVisionOverlay
                if (liveOn) {
                    Toast.makeText(this@LiveEnforcerGateActivity, "✅ Gemini Live 已恢复在线，门禁自动解除", Toast.LENGTH_SHORT).show()
                    finish()
                    return
                }
                offlineSec += 1
                metaTv.text = buildMetaSummary(now)
            }
            val cdUntil = YumaoPrefs.liveCooldownUntilWallMs(this@LiveEnforcerGateActivity)
            if (cdUntil > now) {
                val rem = ((cdUntil - now + 999L) / 1000L).toInt().coerceAtLeast(1)
                cooldownBox.visibility = View.VISIBLE
                cooldownTimerTv.text = "%02d:%02d".format(rem / 60, rem % 60)
            } else {
                cooldownBox.visibility = View.GONE
            }
            main.postDelayed(this, 1_000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ClaudeTheme.isDark(this)
        ClaudeTheme.applyEdgeBars(window, false)
        configureLockScreenFlags()
        readExtras(intent)
        buildPorcelainGateUi()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (intent != null) {
            setIntent(intent)
            readExtras(intent)
            refreshStaticLabels()
        }
    }

    override fun onResume() {
        super.onResume()
        isShowing = true
        AnchorA11yService.ownUiResumed = true
        main.removeCallbacks(ticker)
        main.postDelayed(ticker, 1_000L)
    }

    override fun onPause() {
        isShowing = false
        AnchorA11yService.ownUiResumed = false
        main.removeCallbacks(ticker)
        super.onPause()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // Hard full-screen gate: disable hardware/gesture back escape
    }

    private fun configureLockScreenFlags() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            runCatching {
                val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                km?.requestDismissKeyguard(this, null)
            }
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun readExtras(i: Intent?) {
        gateMode = i?.getStringExtra(EXTRA_GATE_MODE) ?: MODE_LIVE_REQUIRED
        reasonText = i?.getStringExtra(EXTRA_REASON).orEmpty().ifBlank {
            if (gateMode == MODE_LIVE_REQUIRED) "检测到 Gemini Live 已被关闭，请立即重开维持伴航" else "当前处于专注/防守时段，禁止打开娱乐红区"
        }
        offlineSec = i?.getIntExtra(EXTRA_OFFLINE_SEC, 5) ?: 5
        strikesIn10m = i?.getIntExtra(EXTRA_STRIKES_10M, 0) ?: 0
        blockedLabel = i?.getStringExtra(EXTRA_BLOCKED_LABEL).orEmpty().ifBlank { "受限应用" }
    }

    private fun buildPorcelainGateUi() {
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(Color.parseColor("#EEF1F6"))
        }
        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(42), dp(20), dp(36))
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(24), dp(22), dp(22))
            background = GradientDrawable().apply {
                cornerRadius = dp(24).toFloat()
                setColor(Color.WHITE)
                setStroke(dp(1), Color.parseColor("#E3E8F0"))
            }
            elevation = dp(10).toFloat()
        }

        badgeTv = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(12), dp(5), dp(12), dp(5))
            setTextColor(Color.parseColor(PorcelainTokens.SIGNAL_VERMILION))
            background = GradientDrawable().apply {
                cornerRadius = dp(999).toFloat()
                setColor(Color.parseColor("#FDF1EC"))
            }
        }
        card.addView(badgeTv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14) })

        titleTv = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#141923"))
            setLineSpacing(0f, 1.22f)
        }
        card.addView(titleTv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

        val anchor12 = YumaoPrefs.pinnedFocusAnchor12(this).ifBlank { "先回到随行视界定好此刻第一步" }
        val anchorBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(Color.parseColor("#F4F6FA"))
            }
        }
        anchorBox.addView(TextView(this).apply {
            text = "此刻焦点 · $anchor12"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#141923"))
        })
        metaTv = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(Color.parseColor("#5B6576"))
            setLineSpacing(0f, 1.35f)
            setPadding(0, dp(4), 0, 0)
        }
        anchorBox.addView(metaTv)
        card.addView(anchorBox, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(16) })

        cooldownBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(Color.parseColor("#FDF1EC"))
                setStroke(dp(1), Color.parseColor("#F5CFC4"))
            }
            visibility = View.GONE
        }
        cooldownTimerTv = TextView(this).apply {
            text = "03:00"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setTextColor(Color.parseColor(PorcelainTokens.SIGNAL_VERMILION))
        }
        cooldownBox.addView(cooldownTimerTv)
        cooldownBox.addView(TextView(this).apply {
            text = "10 分钟内多次手动关断 Live · 重开 Gemini Live 即可立刻破除冷静锁"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(Color.parseColor("#9A3D22"))
            setPadding(0, dp(4), 0, 0)
        })
        card.addView(cooldownBox, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(16) })

        // Giant Primary Obsidian Button
        val primaryBtn = buildPorcelainActionButton(
            text = if (gateMode == MODE_LIVE_REQUIRED) "立刻重开 Gemini Live / 随行视界" else "回到正轨 · 唤起随行视界",
            bgHex = "#141923",
            fgHex = "#FFFFFF",
            heightDp = 54,
        ) {
            YumaoPrefs.armConnectingProtectWindow(this, 25)
            val (_, msg) = AnchorA11yService.triggerGuidedVisionShortcut(this)
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            finish()
        }
        card.addView(primaryBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })

        if (gateMode == MODE_HARD_BLOCK) {
            val verifyBtn = buildPorcelainActionButton(
                text = "去 15m 硬件拍照验收 · 完成后领放风",
                bgHex = "#EEF3FC",
                fgHex = "#2457D6",
                heightDp = 46,
            ) {
                runCatching {
                    startActivity(Intent(this, VerificationSubmitActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    })
                }
                finish()
            }
            card.addView(verifyBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })
        }

        // Secondary Legal Yield (2-step reason, NO "add to whitelist" shortcut!)
        val yieldToggle = buildPorcelainActionButton(
            text = if (gateMode == MODE_LIVE_REQUIRED) "合法请假（看网课 / 接电话 / 交报备）" else "需与 Gemini 书面说明并申请裁决",
            bgHex = "#F4F6FA",
            fgHex = "#4B5565",
            heightDp = 44,
        ) {
            if (gateMode == MODE_HARD_BLOCK) {
                YumaoPrefs.armTextBriefGraceWindow(this, 90)
                GeminiLiveProbe.copyContextAndLaunchGemini(this, "在强拦截页请求对「$blockedLabel」裁决")
                finish()
            } else {
                yieldPanelVisible = !yieldPanelVisible
                yieldPanel.visibility = if (yieldPanelVisible) View.VISIBLE else View.GONE
            }
        }
        card.addView(yieldToggle, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        yieldPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(0, dp(12), 0, 0)
        }
        yieldPanel.addView(buildYieldRow("正在学习软件看网课（静音让行 30 分钟）", 30, "网课学习静音让行"))
        yieldPanel.addView(buildYieldRow("接电话 / 现实紧急沟通（让行 15 分钟）", 15, "现实通话沟通让行"))
        yieldPanel.addView(buildYieldRow("去 Gemini 文字主页写说明（90 秒保护窗）", -1, "文字沟通"))
        card.addView(yieldPanel, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        // 3-second safety press on footer to open FishAnchor 防线 settings (NEVER exposes whitelist addition directly)
        val safetyHint = TextView(this).apply {
            text = "无忽略跳过按钮 · 白名单只能在私下「语锚 → 防线」调整（长按此行进语锚主页）"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTextColor(Color.parseColor("#8A94A6"))
            setPadding(dp(8), dp(18), dp(8), dp(4))
            setOnLongClickListener {
                startActivity(Intent(this@LiveEnforcerGateActivity, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                })
                finish()
                true
            }
        }
        outer.addView(card)
        outer.addView(safetyHint)
        scroll.addView(outer)
        setContentView(scroll)
        refreshStaticLabels()
    }

    private fun buildYieldRow(label: String, minutes: Int, reasonTag: String): View {
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        return buildPorcelainActionButton(label, "#EFF8F3", "#18794E", 42) {
            if (minutes < 0) {
                YumaoPrefs.armTextBriefGraceWindow(this, 90)
                GeminiLiveProbe.copyContextAndLaunchGemini(this, "从 Live 门禁请假进入文字沟通")
            } else {
                val now = System.currentTimeMillis()
                YumaoPrefs.setManualYieldUntilWallMs(this, now + minutes * 60_000L)
                YumaoDb.get(this).saveMemory("fragment", "Live 合法请假 ${minutes}m", reasonTag)
                LifeLedgerExporter.autoExportTodayAsync(this)
                Toast.makeText(this, "已登记合法让行 ${minutes}m：$reasonTag", Toast.LENGTH_SHORT).show()
            }
            finish()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            }
        }
    }

    private fun buildPorcelainActionButton(
        text: String,
        bgHex: String,
        fgHex: String,
        heightDp: Int,
        onClick: () -> Unit,
    ): TextView {
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        return TextView(this).apply {
            this.text = text
            gravity = Gravity.CENTER
            minHeight = dp(heightDp)
            setPadding(dp(16), dp(11), dp(16), dp(11))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor(fgHex))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(Color.parseColor(bgHex))
            }
            setOnClickListener { onClick() }
        }
    }

    private fun buildMetaSummary(now: Long): String {
        val bal = YumaoPrefs.breakBankBalanceMin(this)
        val recentStrikes = YumaoPrefs.liveManualCloseTimestamps(this).count { it >= now - 600_000L }.coerceAtLeast(strikesIn10m)
        return "$reasonText\n已离线 ${offlineSec}s · 10m内关断 ${recentStrikes}次 · 放风存款 ${bal}m"
    }

    private fun refreshStaticLabels() {
        val now = System.currentTimeMillis()
        if (gateMode == MODE_LIVE_REQUIRED) {
            badgeTv.text = "● GEMINI LIVE 铁律强守门"
            titleTv.text = "Gemini Live 已断开\n不许溜号，先接通随行伴航"
        } else {
            badgeTv.text = "● 娱乐红区全屏铁闸"
            titleTv.text = "「$blockedLabel」已拦截\n专心期间禁止刷娱乐"
        }
        metaTv.text = buildMetaSummary(now)
    }

    companion object {
        const val EXTRA_GATE_MODE = "gate_mode"
        const val EXTRA_REASON = "gate_reason"
        const val EXTRA_OFFLINE_SEC = "offline_sec"
        const val EXTRA_STRIKES_10M = "strikes_10m"
        const val EXTRA_COOLDOWN_SEC = "cooldown_sec"
        const val EXTRA_BLOCKED_LABEL = "blocked_label"

        const val MODE_LIVE_REQUIRED = "live_required"
        const val MODE_HARD_BLOCK = "hard_block"

        @Volatile var isShowing: Boolean = false
            private set

        fun launchLiveRequired(
            context: Context,
            reason: String,
            offlineSec: Int,
            strikesIn10m: Int,
            cooldownSec: Int,
        ) {
            val app = context.applicationContext ?: context
            runCatching {
                app.startActivity(
                    Intent(app, LiveEnforcerGateActivity::class.java).apply {
                        addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT,
                        )
                        putExtra(EXTRA_GATE_MODE, MODE_LIVE_REQUIRED)
                        putExtra(EXTRA_REASON, reason)
                        putExtra(EXTRA_OFFLINE_SEC, offlineSec)
                        putExtra(EXTRA_STRIKES_10M, strikesIn10m)
                        putExtra(EXTRA_COOLDOWN_SEC, cooldownSec)
                    },
                )
            }
        }

        fun launchHardBlock(
            context: Context,
            blockedLabel: String,
            reason: String,
        ) {
            val app = context.applicationContext ?: context
            runCatching {
                app.startActivity(
                    Intent(app, LiveEnforcerGateActivity::class.java).apply {
                        addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT,
                        )
                        putExtra(EXTRA_GATE_MODE, MODE_HARD_BLOCK)
                        putExtra(EXTRA_BLOCKED_LABEL, blockedLabel)
                        putExtra(EXTRA_REASON, reason)
                    },
                )
            }
        }
    }
}
