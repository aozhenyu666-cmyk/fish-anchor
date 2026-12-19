package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.app.Activity
import android.app.KeyguardManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveCompanionEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PorcelainTokens
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.A11ySelfHealer
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorLiveNotifListener
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorLiveSignalSensor
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.GeminiLiveProbe
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.LifeLedgerExporter
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.MicroBlockService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.RefreezeAlarmReceiver
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TelemetryBlackbox

/**
 * V15 Full-Screen Hard Gate Activity:
 * - Wakes / shows over lock screen, blocks Back key, zero add-to-whitelist leak.
 * - MODE_LIVE_REQUIRED: enforces Gemini Live presence; closes automatically within 1s on reconnect.
 * - MODE_HARD_BLOCK: full-screen entertainment block gate (leads to 15m verification or Live).
 * - MODE_A11Y_REPAIR_REQUIRED: offline soft-restart gate when OriginOS unbinds AccessibilityService; closes automatically once rebound.
 * - MODE_IDLE_ICEBREAKER: 15m study-window idle takeover showing the active horizon track's 10s breakpoint & 1-tap 10m brick start.
 */
class LiveEnforcerGateActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private var gateMode: String = MODE_LIVE_REQUIRED
    private var reasonText: String = ""
    private var offlineSec: Int = 0
    private var strikesIn10m: Int = 0
    private var blockedLabel: String = ""
    private var stageLevel: Int = 1

    private lateinit var badgeTv: TextView
    private lateinit var titleTv: TextView
    private lateinit var anchorTitleTv: TextView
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
                val liveOn = hw.effectiveMicOrVoice || hw.effectiveScreenShare || hw.effectiveCamera ||
                    AnchorA11yService.latestGuidedVisionOverlay || AnchorA11yService.latestGeminiFullscreenLiveUi
                if (liveOn) {
                    TelemetryBlackbox.recordTrace(this@LiveEnforcerGateActivity, "live_gate", "live_reconnected", "offline=${offlineSec}s")
                    Toast.makeText(this@LiveEnforcerGateActivity, "Gemini Live 已恢复在线，门禁自动解除", Toast.LENGTH_SHORT).show()
                    finish()
                    return
                }
                offlineSec += 1
                metaTv.text = buildMetaSummary(now)
            } else if (gateMode == MODE_A11Y_REPAIR_REQUIRED) {
                if (AnchorA11yService.instance != null) {
                    Toast.makeText(this@LiveEnforcerGateActivity, "无障碍防线已重绑恢复，门禁解除", Toast.LENGTH_SHORT).show()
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
        ClaudeTheme.applyLightStatusBar(this, "#F5F6F8", true)
        configureLockScreenFlags()
        readExtras(intent)
        buildPorcelainGateUi()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (intent != null) {
            setIntent(intent)
            readExtras(intent)
            buildPorcelainGateUi()
        }
    }

    override fun onResume() {
        super.onResume()
        isShowing = true
        AnchorA11yService.ownUiResumed = true
        TelemetryBlackbox.markScreenEnter(this, "live_gate", gateMode)
        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ServiceRevivalCoordinator.reviveAllBackgroundMonitors(this, "live_gate")
        main.removeCallbacks(ticker)
        main.postDelayed(ticker, 1_000L)
    }

    override fun onPause() {
        isShowing = false
        AnchorA11yService.ownUiResumed = false
        TelemetryBlackbox.recordScreenExit(this, "live_gate", "leave", "mode=$gateMode offline=${offlineSec}s")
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
            when (gateMode) {
                MODE_A11Y_REPAIR_REQUIRED -> "检测到无障碍守门暂时掉线，必须先修复恢复再继续使用娱乐应用"
                MODE_IDLE_ICEBREAKER -> "学习时段检测到长时间空转发呆，请立刻接起 10 秒断点开启 10m 微步破冰"
                MODE_HARD_BLOCK -> "当前处于专注/防守时段，禁止打开娱乐红区"
                else -> "检测到 Gemini Live 已被关闭，请立即重开维持伴航"
            }
        }
        offlineSec = i?.getIntExtra(EXTRA_OFFLINE_SEC, 5) ?: 5
        strikesIn10m = i?.getIntExtra(EXTRA_STRIKES_10M, 0) ?: 0
        blockedLabel = i?.getStringExtra(EXTRA_BLOCKED_LABEL).orEmpty().ifBlank { "受限应用" }
        stageLevel = i?.getIntExtra(EXTRA_STAGE_LEVEL, 1) ?: 1
    }

    private fun buildPorcelainGateUi() {
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(Color.parseColor("#F5F3EE"))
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
                setColor(Color.parseColor("#FCFBF8"))
                setStroke(dp(1), Color.parseColor("#E3DED3"))
            }
            elevation = dp(8).toFloat()
        }

        badgeTv = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(12), dp(5), dp(12), dp(5))
            setTextColor(Color.parseColor("#C96442"))
            background = GradientDrawable().apply {
                cornerRadius = dp(999).toFloat()
                setColor(Color.parseColor("#FDF2EC"))
            }
        }
        card.addView(badgeTv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14) })

        titleTv = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f)
            typeface = ClaudeTheme.thickTitleTypeface()
            setTextColor(Color.parseColor("#1C1917"))
            setLineSpacing(0f, 1.24f)
        }
        card.addView(titleTv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

        val tracks = YumaoPrefs.longHorizonTracks(this)
        val activeTrack = tracks.firstOrNull { it.id == YumaoPrefs.activeHorizonTrackId(this) } ?: tracks.firstOrNull()
        val readyNode = activeTrack?.currentReadyMilestone()
        val anchor12 = YumaoPrefs.pinnedFocusAnchor12(this)
            .ifBlank { readyNode?.title?.take(12).orEmpty() }
            .ifBlank { "先回到随行视界定好此刻第一步" }
        val breakpoint10s = activeTrack?.lastBreakpoint10s.orEmpty()

        val anchorBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(Color.parseColor("#F4F6FA"))
            }
        }
        anchorTitleTv = TextView(this).apply {
            text = if (gateMode == MODE_IDLE_ICEBREAKER && breakpoint10s.isNotBlank()) {
                "10秒断点续接 · $breakpoint10s"
            } else {
                "此刻焦点 · $anchor12"
            }
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#141923"))
        }
        anchorBox.addView(anchorTitleTv)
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

        yieldPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(0, dp(12), 0, 0)
        }

        when (gateMode) {
            MODE_A11Y_REPAIR_REQUIRED -> {
                val restartBtn = buildPorcelainActionButton(
                    text = "一键离线软重启无障碍防线",
                    bgHex = "#141923",
                    fgHex = "#FFFFFF",
                    heightDp = 54,
                ) {
                    A11ySelfHealer.attemptSoftRestartA11y(this, "a11y_repair_gate") { ok, msg ->
                        Toast.makeText(this@LiveEnforcerGateActivity, msg, Toast.LENGTH_LONG).show()
                        if (ok) finish()
                    }
                }
                card.addView(restartBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })

                val jumpBtn = buildPorcelainActionButton(
                    text = "跳系统无障碍页手动开「语锚」开关",
                    bgHex = "#EEF3FC",
                    fgHex = "#2457D6",
                    heightDp = 46,
                ) {
                    runCatching {
                        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        })
                    }
                }
                card.addView(jumpBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            }
            MODE_IDLE_ICEBREAKER -> {
                val startBrickBtn = buildPorcelainActionButton(
                    text = "立刻开启 10m 低阻破冰切片（接 10s 断点）",
                    bgHex = "#141923",
                    fgHex = "#FFFFFF",
                    heightDp = 54,
                ) {
                    val iceAnchor = anchor12.ifBlank { "10m 低阻破冰微步" }
                    YumaoPrefs.setPinnedFocusAnchor12(this, iceAnchor)
                    MicroBlockService.startOrResume(this, 10, iceAnchor)
                    RefreezeAlarmReceiver.scheduleStillWorkingCheckAlarm(this, iceAnchor)
                    YumaoPrefs.clearEscalationState(this)
                    RefreezeAlarmReceiver.cancelEscalationTick(this)
                    Toast.makeText(this, "🚀 10m 破冰已点火（5分钟后回马枪复核）：$iceAnchor", Toast.LENGTH_LONG).show()
                    finish()
                }
                card.addView(startBrickBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })

                val geminiConsultBtn = buildPorcelainActionButton(
                    text = "带排班单跳 Gemini 咨询调整（90s保护）",
                    bgHex = "#EEF3FC",
                    fgHex = "#2457D6",
                    heightDp = 46,
                ) {
                    YumaoPrefs.armTextBriefGraceWindow(this, 90)
                    GeminiLiveProbe.copyContextAndLaunchGemini(this, "学习窗空转触发 S$stageLevel 破冰接管 · 请按 10s 断点重排接下来 30m 微步")
                    finish()
                }
                card.addView(geminiConsultBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            }
            else -> {
                val primaryLabel = when {
                    gateMode == MODE_LIVE_REQUIRED && AnchorLiveNotifListener.pausedResumeAvailable ->
                        "⚡ 一键无损续连暂停中的 Gemini Live"
                    gateMode == MODE_LIVE_REQUIRED ->
                        "立刻重开 Gemini Live / 随行视界"
                    else ->
                        "回到正轨 · 唤起随行视界"
                }
                val primaryBtn = buildPorcelainActionButton(
                    text = primaryLabel,
                    bgHex = "#1C1917",
                    fgHex = "#FFFFFF",
                    heightDp = 54,
                ) {
                    YumaoPrefs.armConnectingProtectWindow(this, 25)
                    val (_, msg) = AnchorA11yService.triggerGuidedVisionShortcut(this)
                    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                    finish()
                }
                card.addView(primaryBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

                if (gateMode == MODE_LIVE_REQUIRED) {
                    val pingPongLiveBtn = buildPorcelainActionButton(
                        text = "复制六牌乒乓口令 + 进 Gemini Live",
                        bgHex = "#C96442",
                        fgHex = "#FFFFFF",
                        heightDp = 48,
                    ) {
                        runCatching {
                            (getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                                ?.setPrimaryClip(ClipData.newPlainText("语锚六牌乒乓口令", LiveCompanionEngine.LIVE_SIX_CARD_PINGPONG_PROMPT))
                        }
                        YumaoPrefs.armConnectingProtectWindow(this, 25)
                        val (_, msg) = AnchorA11yService.triggerGuidedVisionShortcut(this)
                        Toast.makeText(this, "已复制六牌单发乒乓口令 · $msg", Toast.LENGTH_LONG).show()
                        finish()
                    }
                    card.addView(pingPongLiveBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
                }

                if (gateMode == MODE_HARD_BLOCK) {
                    val verifyBtn = buildPorcelainActionButton(
                        text = "去 15m 硬件拍照验收 · 完成后解锁提现",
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

                val yieldToggle = buildPorcelainActionButton(
                    text = if (gateMode == MODE_LIVE_REQUIRED) "合法请假（看网课 / 接电话 / 等长回复 / 报备）" else "需与 Gemini 书面说明并申请裁决",
                    bgHex = "#EFECE4",
                    fgHex = "#57534E",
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

                yieldPanel.addView(buildReplyWaitYieldRow())
                yieldPanel.addView(buildYieldRow("正在学习软件看网课（静音让行 30 分钟）", 30, "网课学习静音让行"))
                yieldPanel.addView(buildYieldRow("接电话 / 现实紧急沟通（让行 15 分钟）", 15, "现实通话沟通让行"))
                yieldPanel.addView(buildYieldRow("去 Gemini 文字页粘贴指令（60 秒保护窗 · 10m 限 1 次）", -1, "文字沟通"))
                card.addView(yieldPanel, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            }
        }

        val safetyHint = TextView(this).apply {
            text = "无忽略跳过按钮 · 权限/名单仅限私下「语锚 → 防线」配置（长按此行回语锚）"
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

    private fun buildReplyWaitYieldRow(): View {
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val used = YumaoPrefs.replyWaitExtUsedInRound(this)
        val label = if (used < LiveCompanionEngine.MAX_REPLY_WAIT_EXT_PER_ROUND) {
            "正在等 Gemini 长回复（+2m 防打断 · 本轮限 1 次）"
        } else {
            "本轮等待长回复（+2m）次数已用完 · 请切入 Live"
        }
        return buildPorcelainActionButton(label, "#FDF2EC", "#9A3D22", 44) {
            val (allowed, addSec) = LiveCompanionEngine.evaluateReplyWaitExtension(YumaoPrefs.replyWaitExtUsedInRound(this))
            if (allowed) {
                YumaoPrefs.incrementReplyWaitExtUsedInRound(this)
                YumaoPrefs.armTextBriefGraceWindow(this, addSec)
                YumaoDb.get(this).saveMemory("system_audit", "Gemini 长回复防打断 +2m", "本轮限 1 次放行")
                Toast.makeText(this, "已放行 +2 分钟等待 Gemini 回复，到点再转 Live", Toast.LENGTH_LONG).show()
                finish()
            } else {
                Toast.makeText(this, "本轮 +2 分钟等待机会已用完，请直接启动 Gemini Live", Toast.LENGTH_LONG).show()
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            }
        }
    }

    private fun buildYieldRow(label: String, minutes: Int, reasonTag: String): View {
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        return buildPorcelainActionButton(label, "#EFF8F3", "#18794E", 42) {
            val now = System.currentTimeMillis()
            if (minutes < 0) {
                val prevAt = lastTextBriefYieldWallMs
                if (prevAt > 0L && (now - prevAt) < 600_000L) {
                    val waitSec = ((600_000L - (now - prevAt) + 999L) / 1000L).toInt().coerceAtLeast(1)
                    Toast.makeText(this, "10 分钟内已用过 1 次文字保护窗（还需等 ${waitSec}s），请直接开启 Gemini Live", Toast.LENGTH_LONG).show()
                    return@buildPorcelainActionButton
                }
                lastTextBriefYieldWallMs = now
                TelemetryBlackbox.recordTrace(this, "live_gate", "yield_text_60s")
                YumaoPrefs.armTextBriefGraceWindow(this, 60)
                GeminiLiveProbe.copyContextAndLaunchGemini(this, "从 Live 门禁请假进入文字粘贴指令（限60秒）")
            } else {
                TelemetryBlackbox.recordTrace(this, "live_gate", "yield_${minutes}m", reasonTag)
                YumaoPrefs.setManualYieldUntilWallMs(this, now + minutes * 60_000L)
                YumaoDb.get(this).saveMemory("system_audit", "Live 合法请假 ${minutes}m", reasonTag)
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
        return when (gateMode) {
            MODE_A11Y_REPAIR_REQUIRED -> "$reasonText\n掉线触发拦截应用「$blockedLabel」· 恢复无障碍后 1 秒自动关闭"
            MODE_IDLE_ICEBREAKER -> "$reasonText\n空转升级 S$stageLevel · 放风存款 ${bal}m"
            else -> "$reasonText\n不重开 Live 将一直锁留本页 · 已离线 ${offlineSec}s · 10m 内关断 ${recentStrikes} 次（2 次扣 5m / 3 次冷静锁 180s）· 存款 ${bal}m"
        }
    }

    private fun refreshStaticLabels() {
        val now = System.currentTimeMillis()
        when (gateMode) {
            MODE_A11Y_REPAIR_REQUIRED -> {
                badgeTv.text = "USAGE 兜底 · 无障碍修复必过门禁"
                titleTv.text = "无障碍防线暂离线\n先一键重启恢复再进「$blockedLabel」"
            }
            MODE_IDLE_ICEBREAKER -> {
                badgeTv.text = "S$stageLevel 学习窗空转破冰接管"
                titleTv.text = "停止干坐发呆\n接住断点立刻跑 10 分钟"
            }
            MODE_HARD_BLOCK -> {
                badgeTv.text = "娱乐红区全屏铁闸"
                titleTv.text = "「$blockedLabel」已拦截\n专心期间禁止刷娱乐"
            }
            else -> {
                badgeTv.text = "GEMINI LIVE 铁律强守门"
                titleTv.text = "Gemini Live 已断开\n不许溜号，先接通随行伴航"
            }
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
        const val EXTRA_STAGE_LEVEL = "stage_level"

        const val MODE_LIVE_REQUIRED = "live_required"
        const val MODE_HARD_BLOCK = "hard_block"
        const val MODE_A11Y_REPAIR_REQUIRED = "a11y_repair_required"
        const val MODE_IDLE_ICEBREAKER = "idle_icebreaker"

        @Volatile var isShowing: Boolean = false
            private set

        @Volatile var lastTextBriefYieldWallMs: Long = 0L
            private set

        fun launchLiveRequired(
            context: Context,
            reason: String,
            offlineSec: Int,
            strikesIn10m: Int,
            cooldownSec: Int,
        ) {
            val app = context.applicationContext ?: context
            if (AnchorLiveSignalSensor.isCameraOrQrProtectedSession(
                    AnchorA11yService.latestFrontPackage,
                    blacklistPackages = YumaoPrefs.blacklistPackages(app),
                )
            ) return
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
            if (AnchorLiveSignalSensor.isCameraOrQrProtectedSession(
                    AnchorA11yService.latestFrontPackage,
                    blacklistPackages = YumaoPrefs.blacklistPackages(app),
                )
            ) return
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

        fun launchA11yRepairRequired(
            context: Context,
            blockedAppLabel: String,
        ) {
            val app = context.applicationContext ?: context
            if (AnchorLiveSignalSensor.isCameraOrQrProtectedSession(
                    AnchorA11yService.latestFrontPackage,
                    blacklistPackages = YumaoPrefs.blacklistPackages(app),
                )
            ) return
            runCatching {
                app.startActivity(
                    Intent(app, LiveEnforcerGateActivity::class.java).apply {
                        addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT,
                        )
                        putExtra(EXTRA_GATE_MODE, MODE_A11Y_REPAIR_REQUIRED)
                        putExtra(EXTRA_BLOCKED_LABEL, blockedAppLabel.ifBlank { "受限应用" })
                    },
                )
            }
        }

        fun launchIdleIcebreaker(
            context: Context,
            stageLevel: Int,
            reason: String,
        ) {
            val app = context.applicationContext ?: context
            if (AnchorLiveSignalSensor.isCameraOrQrProtectedSession(
                    AnchorA11yService.latestFrontPackage,
                    blacklistPackages = YumaoPrefs.blacklistPackages(app),
                )
            ) return
            runCatching {
                app.startActivity(
                    Intent(app, LiveEnforcerGateActivity::class.java).apply {
                        addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT,
                        )
                        putExtra(EXTRA_GATE_MODE, MODE_IDLE_ICEBREAKER)
                        putExtra(EXTRA_STAGE_LEVEL, stageLevel)
                        putExtra(EXTRA_REASON, reason)
                    },
                )
            }
        }
    }
}
