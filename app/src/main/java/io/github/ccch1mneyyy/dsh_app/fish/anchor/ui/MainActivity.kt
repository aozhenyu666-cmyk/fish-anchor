package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.a11y.AnchorA11yService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.a11y.GeminiLauncher
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorLedger
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorStateMachine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ApiProviderPresets
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DagScheduler
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FreeWindowPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GovernanceProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PracticeTrack
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TimeWindowRange
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.AnchorStore
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.ClipboardCheckOutcome
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.ClipboardVerifier
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorKeeperService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.DailyUsageStatsCollector
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.DeviceAuthorityController
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.GovernanceBrainExecutor
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.KeepAliveWatchdog
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.LiveSignalEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ShizukuFreezeController
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * V6.1 Full-Screen Spacious AI Cockpit + Template Library + Control Center:
 * - Tab 0 (`主控台`): Compact horizontal functional badge strip (`功能简略标识`),
 *   full-height cumulative SQLite chat stream with automatic proactive check-in,
 *   and fixed bottom composer bar.
 * - Tab 1 (`模板与库`): Presets (`预设模板`), DAG Execution Queue, Long-Term Practices, Inbox & Memories.
 * - Tab 2 (`控制中心`): Fast non-blocking settings & Cherry-Studio style API/Model picker.
 */
class MainActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private var activeTab = 0 // 0=主控台, 1=模板与库, 2=控制中心
    private var trackSubTab = 0 // 0=预设模板, 1=执行轨, 2=长期主线, 3=碎片/记忆

    private lateinit var rootLayout: LinearLayout
    private lateinit var contentHost: FrameLayout
    private lateinit var tabBar: LinearLayout
    private lateinit var headerBadge: TextView

    // Tab 0 persistent references so sending messages never destroys the bottom EditText
    private var chatListContainer: LinearLayout? = null
    private var chatScrollView: ScrollView? = null
    private var badgeStripRow: LinearLayout? = null
    private var cockpitInputEdit: EditText? = null
    private var sendBtnRef: TextView? = null
    private var brainInFlight: Boolean = false
    private val msgTimeFmt = SimpleDateFormat("HH:mm", Locale.US)

    private val storeListener: () -> Unit = {
        main.post {
            if (!isFinishing && AnchorStore.ownUiResumed) {
                refreshHeaderBadge()
                if (activeTab == 0) refreshBadgeStrip()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AnchorStore.init(this)
        AnchorKeeperService.ensureRunning(this)
        KeepAliveWatchdog.schedule(this)

        val dark = ClaudeTheme.isDark(this)
        ClaudeTheme.applyEdgeBars(window, dark)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }

        rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(ClaudeTheme.bgColor(dark))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(12), dp(18), dp(8))
        }
        header.addView(
            ClaudeTheme.makeDisplayTitle(this, dark, "语锚中枢", 20f),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        headerBadge = ClaudeTheme.makePillBadge(this, dark, "待命", ClaudeTheme.terracotta())
        header.addView(headerBadge)
        rootLayout.addView(header)

        tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(16), 0, dp(16), dp(8))
        }
        rootLayout.addView(tabBar)

        contentHost = FrameLayout(this)
        rootLayout.addView(contentHost, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        setContentView(rootLayout)
        renderTabs()
    }

    override fun onResume() {
        super.onResume()
        AnchorStore.ownUiResumed = true
        AnchorStore.addListener(storeListener)
        refreshHeaderBadge()
        if (activeTab == 0 && chatListContainer != null) {
            refreshBadgeStrip()
            refreshChatMessages()
        } else {
            renderTabs()
        }
    }

    override fun onPause() {
        AnchorStore.ownUiResumed = false
        AnchorStore.removeListener(storeListener)
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && AnchorStore.shouldAutoCheckClipboardOnReturn()) {
            main.postDelayed({
                if (!isFinishing && AnchorStore.ownUiResumed) {
                    verifyClipboard(manual = false)
                }
            }, 250L)
        }
    }

    private fun refreshHeaderBadge() {
        val cfg = AnchorStore.config(this)
        val rt = AnchorStore.runtime
        val dark = ClaudeTheme.isDark(this)
        val label = when {
            !cfg.lockEnabled -> "锁机已关"
            rt.state == AnchorState.FREE_WINDOW -> "放风绿洲"
            rt.state == AnchorState.EXAM_SESSION -> "考场 ${AnchorLedger.formatDuration(AnchorStateMachine.stateRemainingSec(rt, SystemClock.elapsedRealtime()))}"
            rt.state == AnchorState.DEFENSE_AUDIT -> "汇报答辩"
            rt.state == AnchorState.REWARD_PASS -> "解冻 ${AnchorLedger.formatDuration(AnchorStateMachine.stateRemainingSec(rt, SystemClock.elapsedRealtime()))}"
            rt.state == AnchorState.EMERGENCY_3M -> "应急放行"
            cfg.pureBrickMode -> "纯变砖"
            else -> rt.state.label
        }
        val color = when {
            !cfg.lockEnabled -> ClaudeTheme.inkMuted(dark)
            rt.state == AnchorState.FREE_WINDOW || rt.state == AnchorState.REWARD_PASS -> ClaudeTheme.okGreen()
            cfg.pureBrickMode -> ClaudeTheme.errRed()
            else -> ClaudeTheme.terracotta()
        }
        headerBadge.text = label
        headerBadge.setTextColor(color)
        headerBadge.background = ClaudeTheme.badgeDrawable(this, color, dark)
    }

    private fun renderTabs() {
        val dark = ClaudeTheme.isDark(this)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        tabBar.removeAllViews()
        val titles = listOf("主控台", "模板与库", "控制中心")
        titles.forEachIndexed { idx, name ->
            val selected = idx == activeTab
            val btn = if (selected) ClaudeTheme.makeInkButton(this, dark, name) else ClaudeTheme.makeStoneButton(this, dark, name)
            btn.apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setPadding(dp(8), dp(7), dp(8), dp(7))
                setOnClickListener { activeTab = idx; renderTabs() }
            }
            tabBar.addView(
                btn,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < titles.lastIndex) marginEnd = dp(8)
                },
            )
        }

        contentHost.removeAllViews()
        chatListContainer = null
        chatScrollView = null
        badgeStripRow = null
        cockpitInputEdit = null
        sendBtnRef = null

        if (activeTab == 0) {
            renderCockpitTab(dark, dp)
        } else {
            val scroll = ScrollView(this).apply { isFillViewport = true }
            val body = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(18), dp(4), dp(18), dp(36))
            }
            if (activeTab == 1) {
                renderTracksTab(body, dark, dp)
            } else {
                renderHubTab(body, dark, dp)
            }
            scroll.addView(body)
            contentHost.addView(scroll, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        }
        refreshHeaderBadge()
    }

    // ==================== Tab 0: Full-Screen Spacious AI Cockpit ====================

    private fun renderCockpitTab(dark: Boolean, dp: (Int) -> Int) {
        val rootCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        // Optional compact permissions bar if missing
        val cfg = AnchorStore.config(this)
        val a11yOk = AnchorA11yService.isConnected(this)
        val shizukuOk = LiveSignalEngine.isShizukuPermissionGranted()
        if (!a11yOk || (cfg.shizukuFreezeEnabled && !shizukuOk)) {
            val permBar = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundColor(ClaudeTheme.softPillColor(dark))
                setPadding(dp(16), dp(6), dp(16), dp(6))
            }
            val missingTxt = buildString {
                if (!a11yOk) append("无障碍未开 ")
                if (cfg.shizukuFreezeEnabled && !shizukuOk) append("Shizuku未授权")
            }.trim()
            permBar.addView(
                ClaudeTheme.makeMutedText(this, dark, "⚠ 权限待补：$missingTxt", 12f).apply { setTextColor(ClaudeTheme.errRed()) },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
            )
            permBar.addView(
                ClaudeTheme.makeMutedText(this, dark, "去开启 ›", 12f).apply {
                    setTextColor(ClaudeTheme.terracotta())
                    setOnClickListener {
                        if (!a11yOk) runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                        else LiveSignalEngine.requestShizukuPermission()
                    }
                },
            )
            rootCol.addView(permBar)
        }

        // 1. Compact Functional Badge Strip (`功能简略标识`)
        val stripScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(dp(14), dp(2), dp(14), dp(8))
        }
        val stripRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        badgeStripRow = stripRow
        stripScroll.addView(stripRow)
        rootCol.addView(stripScroll)
        refreshBadgeStrip()
        rootCol.addView(ClaudeTheme.makeHairlineDivider(this, dark))

        // 2. Expansive Cumulative Chat Stream (fills middle screen!)
        val cScroll = ScrollView(this).apply {
            isFillViewport = true
        }
        val cList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(16))
        }
        cScroll.addView(cList)
        chatScrollView = cScroll
        chatListContainer = cList
        rootCol.addView(cScroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        // Ensure automatic proactive check-in exists whenever idle
        GovernanceBrainExecutor.ensureProactiveHubCheckIn(this)
        refreshChatMessages()

        // 3. Pinned Bottom Composer Bar
        rootCol.addView(ClaudeTheme.makeHairlineDivider(this, dark))
        val composer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(ClaudeTheme.cardColor(dark))
            setPadding(dp(14), dp(10), dp(14), dp(12))
        }
        val inputEd = ClaudeTheme.makeEditText(this, dark, "对中枢说话：报现状、加任务、申请放行、交汇报…").apply {
            minLines = 1
            maxLines = 4
        }
        cockpitInputEdit = inputEd
        composer.addView(inputEd, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(8)
        })

        val actionBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val sendBtn = ClaudeTheme.makeTerracottaButton(this, if (brainInFlight) "调度中…" else "发送执行").apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            isEnabled = !brainInFlight
            setOnClickListener {
                val txt = inputEd.text.toString().trim()
                if (txt.isEmpty()) {
                    Toast.makeText(this@MainActivity, "先写一句话，或点上方快捷标识", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                inputEd.setText("")
                dispatchToBrain(txt, forceAppGemini = false)
            }
        }
        sendBtnRef = sendBtn
        actionBar.addView(sendBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.15f).apply { marginEnd = dp(8) })

        actionBar.addView(
            ClaudeTheme.makeInkButton(this, dark, "C线 Gemini").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setPadding(dp(10), dp(8), dp(10), dp(8))
                setOnClickListener {
                    val txt = inputEd.text.toString().trim().ifBlank { "结合我今日状态与数据库，给我下一步最小微动作与盲点预警。" }
                    inputEd.setText("")
                    dispatchToBrain(txt, forceAppGemini = true)
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.95f).apply { marginEnd = dp(8) },
        )

        actionBar.addView(
            ClaudeTheme.makeStoneButton(this, dark, "粘协议").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setPadding(dp(10), dp(8), dp(10), dp(8))
                setOnClickListener { verifyClipboard(manual = true) }
            },
        )
        composer.addView(actionBar)
        rootCol.addView(composer)

        contentHost.addView(rootCol, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
    }

    private fun refreshBadgeStrip() {
        val row = badgeStripRow ?: return
        val dark = ClaudeTheme.isDark(this)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val cfg = AnchorStore.config(this)
        val rt = AnchorStore.runtime
        val day = AnchorStore.todayKey()
        val nowElapsed = SystemClock.elapsedRealtime()
        val usageToday = DailyUsageStatsCollector.refreshIfStale(this, maxAgeMs = 60_000L)
            ?: AnchorStore.usageHistory(this).snapshotFor(day)
        val presets = AnchorStore.db(this).listPlaybooks()
        val auth = DeviceAuthorityController.authorityBadge(this)

        row.removeAllViews()
        fun addBadge(label: String, accentColor: Int? = null, onClick: () -> Unit) {
            val tv = ClaudeTheme.makePillBadge(
                this,
                dark,
                label,
                accentColor ?: ClaudeTheme.inkPrimary(dark),
            ).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setPadding(dp(10), dp(5), dp(10), dp(5))
                isClickable = true
                setOnClickListener { onClick() }
            }
            row.addView(tv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(7)
            })
        }

        addBadge("🔓 全部解冻", ClaudeTheme.okGreen()) {
            AlertDialog.Builder(this)
                .setTitle("一键全部解冻并恢复待命？")
                .setMessage("将退出当前锁机/考场倒计时，并调用已授权通道立即解冻全部受控及第三方应用。")
                .setPositiveButton("立即解冻") { _, _ ->
                    ShizukuFreezeController.emergencyUnfreezeEverything(this, "hub_badge_unlock") { _, msg ->
                        main.post {
                            Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
                            refreshBadgeStrip(); refreshChatMessages(); refreshHeaderBadge()
                        }
                    }
                }
                .setNegativeButton("取消", null)
                .show()
        }

        val stateBadge = when (rt.state) {
            AnchorState.EXAM_SESSION -> "🎯 考场 ${AnchorLedger.formatDuration(AnchorStateMachine.stateRemainingSec(rt, nowElapsed))}"
            AnchorState.DEFENSE_AUDIT -> "🎓 待汇报答辩"
            AnchorState.FREE_WINDOW -> "🟢 放风绿洲"
            else -> "🔒 ${rt.state.label}"
        }
        addBadge(stateBadge, ClaudeTheme.terracotta()) {
            if (rt.state == AnchorState.EXAM_SESSION || rt.state == AnchorState.DEFENSE_AUDIT) {
                startActivity(Intent(this, VerifySubmissionActivity::class.java).apply {
                    putExtra(VerifySubmissionActivity.EXTRA_MODE, VerifySubmissionActivity.MODE_DEFENSE_AUDIT)
                })
            } else {
                startActivity(Intent(this, AnchorLockActivity::class.java))
            }
        }

        addBadge("⚡ $auth", if (auth == "Device Owner") ClaudeTheme.okGreen() else null) {
            startActivity(Intent(this, SettingsSubActivity::class.java).apply {
                putExtra(SettingsSubActivity.EXTRA_PAGE, SettingsSubActivity.PAGE_APPS)
            })
        }

        val apiLabel = if (cfg.judgeApiKey.isNotBlank()) "🤖 ${cfg.judgeApiModel.take(14)}" else "🤖 待配API"
        addBadge(apiLabel, if (cfg.judgeApiKey.isBlank()) ClaudeTheme.warnAmber() else null) {
            startActivity(Intent(this, SettingsSubActivity::class.java).apply {
                putExtra(SettingsSubActivity.EXTRA_PAGE, SettingsSubActivity.PAGE_JUDGE_API)
            })
        }

        addBadge("🔍 主动巡检", ClaudeTheme.terracotta()) {
            Toast.makeText(this, "中枢正在分析数据库并推送建议…", Toast.LENGTH_SHORT).show()
            GovernanceBrainExecutor.runAutonomousPatrol(this, openFloatingModal = false) {
                main.post { refreshChatMessages() }
            }
        }

        addBadge("🎯 开考2h") {
            val p = presets.getOrNull(0) ?: GovernanceProtocol.DEFAULT_PLAYBOOKS[0]
            GovernanceBrainExecutor.startPlaybookPreset(this, p)
            refreshBadgeStrip(); refreshChatMessages(); refreshHeaderBadge()
        }
        addBadge("🔥 残血15m") {
            val p = presets.getOrNull(1) ?: GovernanceProtocol.DEFAULT_PLAYBOOKS[1]
            GovernanceBrainExecutor.startPlaybookPreset(this, p)
            refreshBadgeStrip(); refreshChatMessages(); refreshHeaderBadge()
        }
        addBadge("🧹 杂事20m") {
            val p = presets.getOrNull(2) ?: GovernanceProtocol.DEFAULT_PLAYBOOKS[2]
            GovernanceBrainExecutor.startPlaybookPreset(this, p)
            refreshBadgeStrip(); refreshChatMessages(); refreshHeaderBadge()
        }
        addBadge("📋 验收") {
            val mode = if (rt.state == AnchorState.EXAM_SESSION || rt.state == AnchorState.DEFENSE_AUDIT) {
                VerifySubmissionActivity.MODE_DEFENSE_AUDIT
            } else VerifySubmissionActivity.MODE_VERIFY
            startActivity(Intent(this, VerifySubmissionActivity::class.java).apply {
                putExtra(VerifySubmissionActivity.EXTRA_MODE, mode)
            })
        }
        addBadge("🔑 特批应用") {
            startActivity(Intent(this, VerifySubmissionActivity::class.java).apply {
                putExtra(VerifySubmissionActivity.EXTRA_MODE, VerifySubmissionActivity.MODE_PERMIT)
            })
        }
        val nextSlot = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AutopilotSchedulePolicy.nextScheduledSlot(presets, AnchorStore.minuteOfDay())
        val autoLabel = when {
            !cfg.autopilotScheduleEnabled -> "⏰ 自动排班:关"
            nextSlot != null -> "⏰ 下一段 ${nextSlot.first.startTime}"
            else -> "⏰ 自动排班:开"
        }
        addBadge(autoLabel) {
            activeTab = 1
            trackSubTab = 0
            renderTabs()
        }
        val usageStr = if (usageToday != null) "📊 工具${usageToday.studyMin}m·娱${usageToday.entertainmentMin}m" else "📊 时长"
        addBadge(usageStr) {
            startActivity(Intent(this, SettingsSubActivity::class.java).apply {
                putExtra(SettingsSubActivity.EXTRA_PAGE, SettingsSubActivity.PAGE_USAGE)
            })
        }
    }

    private fun dispatchToBrain(userInput: String, forceAppGemini: Boolean) {
        if (brainInFlight) return
        brainInFlight = true
        sendBtnRef?.isEnabled = false
        sendBtnRef?.text = "思考中…"
        refreshChatMessages()
        GovernanceBrainExecutor.submitToBrain(this, userInput, forceAppGemini = forceAppGemini) { _, _, err ->
            main.post {
                brainInFlight = false
                sendBtnRef?.isEnabled = true
                sendBtnRef?.text = "发送执行"
                if (err.isNotBlank()) Toast.makeText(this, err, Toast.LENGTH_SHORT).show()
                refreshBadgeStrip()
                refreshChatMessages()
                refreshHeaderBadge()
            }
        }
    }

    private fun refreshChatMessages() {
        val list = chatListContainer ?: return
        val dark = ClaudeTheme.isDark(this)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val msgs = AnchorStore.db(this).recentBrainMessages(45)

        list.removeAllViews()
        msgs.forEachIndexed { idx, m ->
            val isUser = m.role == "user"
            val bubble = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = if (isUser) ClaudeTheme.softCardDrawable(context, dark, 16) else ClaudeTheme.cardDrawable(context, dark, 18)
                setPadding(dp(14), dp(12), dp(14), dp(12))
            }

            val roleName = when (m.role) {
                "user" -> "我"
                "proactive" -> "语锚主动巡检"
                else -> "语锚中枢"
            }
            val meta = "$roleName · ${msgTimeFmt.format(Date(m.createdAt))}"
            bubble.addView(
                ClaudeTheme.makeMutedText(this, dark, meta, 11f).apply {
                    if (m.role == "proactive") setTextColor(ClaudeTheme.terracotta())
                    setPadding(0, 0, 0, dp(4))
                },
            )
            bubble.addView(ClaudeTheme.makeBodyText(this, dark, m.content, 14f))

            if (m.badges.isNotEmpty()) {
                bubble.addView(
                    ClaudeTheme.makeMutedText(this, dark, m.badges.joinToString("  "), 11.5f).apply {
                        setTextColor(ClaudeTheme.okGreen())
                        setPadding(0, dp(6), 0, 0)
                    },
                )
            }

            if (idx == msgs.lastIndex && !isUser && m.quickActions.isNotEmpty()) {
                val qScroll = HorizontalScrollView(this).apply {
                    isHorizontalScrollBarEnabled = false
                    setPadding(0, dp(8), 0, 0)
                }
                val qRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                for (qLabel in m.quickActions) {
                    qRow.addView(
                        ClaudeTheme.makeStoneButton(this, dark, qLabel).apply {
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                            setPadding(dp(10), dp(5), dp(10), dp(5))
                            setOnClickListener { handleQuickChip(qLabel) }
                        },
                        LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                            marginEnd = dp(6)
                        },
                    )
                }
                qScroll.addView(qRow)
                bubble.addView(qScroll)
            }

            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
                if (isUser) marginStart = dp(36) else marginEnd = dp(20)
            }
            list.addView(bubble, lp)
        }

        chatScrollView?.post {
            chatScrollView?.fullScroll(View.FOCUS_DOWN)
        }
    }

    private fun handleQuickChip(label: String) {
        val presets = AnchorStore.db(this).listPlaybooks()
        when {
            label.contains("考") || label.contains("2h") -> {
                val p = presets.getOrNull(0) ?: GovernanceProtocol.DEFAULT_PLAYBOOKS[0]
                GovernanceBrainExecutor.startPlaybookPreset(this, p)
                refreshBadgeStrip(); refreshChatMessages(); refreshHeaderBadge()
            }
            label.contains("残血") || label.contains("15m") -> {
                val p = presets.getOrNull(1) ?: GovernanceProtocol.DEFAULT_PLAYBOOKS[1]
                GovernanceBrainExecutor.startPlaybookPreset(this, p)
                refreshBadgeStrip(); refreshChatMessages(); refreshHeaderBadge()
            }
            label.contains("杂事") || label.contains("20m") -> {
                val p = presets.getOrNull(2) ?: GovernanceProtocol.DEFAULT_PLAYBOOKS[2]
                GovernanceBrainExecutor.startPlaybookPreset(this, p)
                refreshBadgeStrip(); refreshChatMessages(); refreshHeaderBadge()
            }
            label.contains("巡检") -> {
                GovernanceBrainExecutor.runAutonomousPatrol(this, openFloatingModal = false) {
                    main.post { refreshChatMessages() }
                }
            }
            label.contains("答辩") || label.contains("交卷") -> {
                startActivity(Intent(this, VerifySubmissionActivity::class.java).apply {
                    putExtra(VerifySubmissionActivity.EXTRA_MODE, VerifySubmissionActivity.MODE_DEFENSE_AUDIT)
                })
            }
            label.contains("导入") -> verifyClipboard(manual = true)
            else -> dispatchToBrain(label, forceAppGemini = false)
        }
    }

    // ==================== Tab 1: Templates & Library ====================

    private fun renderTracksTab(body: LinearLayout, dark: Boolean, dp: (Int) -> Int) {
        val cfg = AnchorStore.config(this)
        val subRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val subTitles = if (cfg.showPracticeTab) listOf("预设模板", "执行轨", "长期主线", "碎片/记忆") else listOf("预设模板", "执行轨", "碎片/记忆")
        if (trackSubTab >= subTitles.size) trackSubTab = 0
        subTitles.forEachIndexed { i, title ->
            val btn = if (trackSubTab == i) ClaudeTheme.makeInkButton(this, dark, title) else ClaudeTheme.makeStoneButton(this, dark, title)
            btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            btn.setPadding(dp(6), dp(6), dp(6), dp(6))
            btn.setOnClickListener { trackSubTab = i; renderTabs() }
            subRow.addView(btn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (i < subTitles.lastIndex) marginEnd = dp(6)
            })
        }
        body.addView(subRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14) })

        when {
            trackSubTab == 0 -> renderPlaybooksSection(body, dark, dp)
            trackSubTab == 1 -> renderDagQueueSection(body, dark, dp)
            cfg.showPracticeTab && trackSubTab == 2 -> renderPracticeSection(body, dark, dp)
            else -> renderInboxSection(body, dark, dp)
        }
    }

    private fun renderPlaybooksSection(body: LinearLayout, dark: Boolean, dp: (Int) -> Int) {
        val presets = AnchorStore.db(this).listPlaybooks()
        val toolRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        toolRow.addView(
            ClaudeTheme.makeTerracottaButton(this, "复制 Gemini 模板生成词").apply {
                setOnClickListener {
                    GeminiLauncher.copyToClipboard(this@MainActivity, GovernanceProtocol.buildGeminiPresetPrompt(), "语锚【DFY_PRESET】提示词")
                    Toast.makeText(this@MainActivity, "已复制提示词，发给 Gemini 生成后回点「导入模板」", Toast.LENGTH_LONG).show()
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) },
        )
        toolRow.addView(
            ClaudeTheme.makeStoneButton(this, dark, "导入【DFY_PRESET】").apply {
                setOnClickListener {
                    val clip = ClipboardVerifier.readClipboardText(this@MainActivity)
                    val imported = GovernanceProtocol.parseGeminiPresetProtocol(clip)
                    if (imported.isEmpty()) {
                        Toast.makeText(this@MainActivity, "剪贴板未检测到有效【DFY_PRESET】预设模板", Toast.LENGTH_SHORT).show()
                    } else {
                        imported.forEach { AnchorStore.db(this@MainActivity).upsertPlaybook(it, isDefault = false) }
                        Toast.makeText(this@MainActivity, "已导入 ${imported.size} 套通用模板并写入 SQLite", Toast.LENGTH_LONG).show()
                        renderTabs()
                    }
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.9f),
        )
        body.addView(toolRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14) })

        for (p in presets) {
            val c = ClaudeTheme.makeCard(this, dark)
            val timeTag = if (p.startTime.isNotBlank()) "⏰ ${p.startTime} 自动拉起" else "手动随时启动"
            c.addView(ClaudeTheme.makeMutedText(this, dark, "$timeTag · ${p.mode} · 默认 ${p.defaultMin} 分钟", 12f))
            c.addView(ClaudeTheme.makeDisplayTitle(this, dark, p.name, 18f).apply { setPadding(0, dp(4), 0, dp(4)) })
            if (p.wakeAction.isNotBlank()) {
                c.addView(ClaudeTheme.makeBodyText(this, dark, "起手动作：${p.wakeAction}", 12.5f).apply { setPadding(0, 0, 0, dp(4)) })
            }
            if (p.checkpoints.isNotEmpty()) {
                c.addView(ClaudeTheme.makeBodyText(this, dark, "答辩必查：" + p.checkpoints.joinToString("；"), 12.5f).apply { setPadding(0, 0, 0, dp(10)) })
            }
            c.addView(
                ClaudeTheme.makeInkButton(this, dark, "一键按此模式启动").apply {
                    setOnClickListener {
                        val msg = GovernanceBrainExecutor.startPlaybookPreset(this@MainActivity, p)
                        Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
                        activeTab = 0
                        renderTabs()
                    }
                },
            )
            body.addView(c)
        }
    }

    private fun renderDagQueueSection(body: LinearLayout, dark: Boolean, dp: (Int) -> Int) {
        val queue = AnchorStore.queue(this)
        val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        btnRow.addView(
            ClaudeTheme.makeTerracottaButton(this, "复制计划简报").apply {
                setOnClickListener {
                    val brief = AnchorStore.buildPlanBrief(this@MainActivity)
                    GeminiLauncher.copyToClipboard(this@MainActivity, brief, "语锚【DFY_BRIEF 定计划】")
                    Toast.makeText(this@MainActivity, "已注入主线与今日时长，请贴入 Gemini", Toast.LENGTH_LONG).show()
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) },
        )
        btnRow.addView(
            ClaudeTheme.makeStoneButton(this, dark, "导入计划").apply {
                setOnClickListener { verifyClipboard(manual = true) }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        body.addView(btnRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14) })

        val ready = queue.readyBlocks()
        val waiting = queue.waitingBlocks()
        val listCard = ClaudeTheme.makeCard(this, dark)
        listCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "可执行 Ready（${ready.size}）"))
        if (ready.isEmpty()) {
            listCard.addView(ClaudeTheme.makeMutedText(this, dark, "暂无排期块，可在主控台直接对中枢说「加任务…」或点「复制计划简报」。"))
        } else {
            ready.forEach { b ->
                val unlocks = DagScheduler.unlocksCount(b.id, queue.blocks)
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = ClaudeTheme.softCardDrawable(context, dark, 14)
                    setPadding(dp(14), dp(12), dp(14), dp(12))
                }
                val head = if (b.id == queue.currentBlock()?.id) "当前 · ${b.title}" else b.title
                row.addView(ClaudeTheme.makeBodyText(this, dark, "**$head**  (${b.durationMin}m / 奖${b.rewardMin}m${if (unlocks > 0) " / 解锁$unlocks" else ""})", 13.5f))
                row.addView(ClaudeTheme.makeMutedText(this, dark, "交付：${b.deliverable}", 12f).apply { setPadding(0, dp(4), 0, dp(8)) })
                row.addView(
                    ClaudeTheme.makeStoneButton(this, dark, "放弃此块").apply {
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                        setPadding(dp(10), dp(4), dp(10), dp(4))
                        setOnClickListener {
                            AnchorStore.updateQueue(this@MainActivity) { q -> q.dropBlock(b.id, System.currentTimeMillis()) }
                            renderTabs()
                        }
                    },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT),
                )
                listCard.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
            }
        }
        if (waiting.isNotEmpty()) {
            listCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "阻塞等待（${waiting.size}）").apply { setPadding(0, dp(8), 0, dp(4)) })
            waiting.forEach { b ->
                listCard.addView(ClaudeTheme.makeMutedText(this, dark, "等待前置（${b.dependsOn.joinToString(", ")}）：${b.title}", 12.5f).apply {
                    setPadding(0, 0, 0, dp(4))
                })
            }
        }
        body.addView(listCard)
    }

    private fun renderPracticeSection(body: LinearLayout, dark: Boolean, dp: (Int) -> Int) {
        val day = AnchorStore.todayKey()
        val pState = AnchorStore.practices(this)
        body.addView(
            ClaudeTheme.makeTerracottaButton(this, "+ 新建长期主线或挂起备忘").apply {
                setOnClickListener { showAddPracticeDialog() }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14) },
        )

        val listCard = ClaudeTheme.makeCard(this, dark)
        val tracks = pState.tracks
        if (tracks.isEmpty()) {
            listCard.addView(ClaudeTheme.makeMutedText(this, dark, "暂无长期主线，可点上方按钮添加，或在主控台对中枢口述。"))
        } else {
            tracks.forEach { t ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = ClaudeTheme.softCardDrawable(context, dark, 14)
                    setPadding(dp(14), dp(12), dp(14), dp(12))
                }
                val stBadge = when (t.status) {
                    PracticeTrack.STATUS_ACTIVE -> "进行中"
                    PracticeTrack.STATUS_PARKED -> "挂起至 ${t.wakeDate.ifBlank { "未定" }}${if (t.wakeDate.isNotBlank() && t.wakeDate <= day) " (今日唤醒)" else ""}"
                    else -> "已完结"
                }
                row.addView(ClaudeTheme.makeBodyText(this, dark, "**[${t.domain}] ${t.title}** · $stBadge", 13.5f))
                row.addView(ClaudeTheme.makeMutedText(this, dark, "下一步：${t.nextAction}\n强度 ${t.strengthScore}% · 累计 ${t.totalInvestedMin}m / 周目标 ${t.weeklyTargetMin}m", 12f).apply { setPadding(0, dp(4), 0, dp(8)) })
                val ops = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                ops.addView(
                    ClaudeTheme.makeStoneButton(this, dark, if (t.status == PracticeTrack.STATUS_ACTIVE) "挂起" else "激活").apply {
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f); setPadding(dp(8), dp(4), dp(8), dp(4))
                        setOnClickListener {
                            val nextSt = if (t.status == PracticeTrack.STATUS_ACTIVE) PracticeTrack.STATUS_PARKED else PracticeTrack.STATUS_ACTIVE
                            AnchorStore.updatePractices(this@MainActivity) { s -> s.setStatus(t.id, nextSt, System.currentTimeMillis(), wakeDate = day) }
                            renderTabs()
                        }
                    },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) },
                )
                ops.addView(
                    ClaudeTheme.makeStoneButton(this, dark, "完结").apply {
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f); setPadding(dp(8), dp(4), dp(8), dp(4))
                        setOnClickListener {
                            AnchorStore.updatePractices(this@MainActivity) { s -> s.setStatus(t.id, PracticeTrack.STATUS_DONE, System.currentTimeMillis()) }
                            renderTabs()
                        }
                    },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) },
                )
                ops.addView(
                    ClaudeTheme.makeStoneButton(this, dark, "删").apply {
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f); setPadding(dp(8), dp(4), dp(8), dp(4))
                        setOnClickListener {
                            AnchorStore.updatePractices(this@MainActivity) { s -> s.delete(t.id) }
                            renderTabs()
                        }
                    },
                )
                row.addView(ops)
                listCard.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
            }
        }
        body.addView(listCard)
    }

    private fun renderInboxSection(body: LinearLayout, dark: Boolean, dp: (Int) -> Int) {
        val addCard = ClaudeTheme.makeCard(this, dark)
        val input = ClaudeTheme.makeEditText(this, dark, "随手记一条碎片靶子...").apply { minLines = 2; maxLines = 4 }
        addCard.addView(input, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        addCard.addView(ClaudeTheme.makeTerracottaButton(this, "置顶存入").apply {
            setOnClickListener {
                val txt = input.text.toString().trim()
                if (txt.isEmpty()) return@setOnClickListener
                val added = AnchorStore.addFragments(this@MainActivity, txt, source = "manual", pinFirst = true)
                input.setText("")
                Toast.makeText(this@MainActivity, "已存入 $added 条", Toast.LENGTH_SHORT).show()
                renderTabs()
            }
        })
        body.addView(addCard)

        val mems = AnchorStore.db(this).listMemories(10)
        if (mems.isNotEmpty()) {
            val memCard = ClaudeTheme.makeCard(this, dark)
            memCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "SQLite 中枢记忆与风险预警（${mems.size}）"))
            mems.forEach { m ->
                val due = if (m.dueDate.isNotBlank()) " · 截止 ${m.dueDate}" else ""
                memCard.addView(ClaudeTheme.makeBodyText(this, dark, "**[${m.category}] ${m.title}$due**：${m.content}", 13f).apply {
                    setPadding(0, 0, 0, dp(6))
                })
            }
            body.addView(memCard)
        }

        val frags = AnchorStore.openFragmentsSorted(this)
        val fragCard = ClaudeTheme.makeCard(this, dark)
        fragCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "待消化碎片（${frags.size}）"))
        if (frags.isEmpty()) {
            fragCard.addView(ClaudeTheme.makeMutedText(this, dark, "暂无待办；也支持任意 App「分享」导入。"))
        } else {
            frags.take(15).forEach { item ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = ClaudeTheme.softCardDrawable(context, dark, 14)
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                }
                row.addView(ClaudeTheme.makeBodyText(this, dark, "${if (item.pinned) "📌 " else ""}${item.text}", 13.5f).apply { setPadding(0, 0, 0, dp(6)) })
                val btns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                btns.addView(ClaudeTheme.makeStoneButton(this, dark, if (item.pinned) "取消置顶" else "置顶").apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f); setPadding(dp(8), dp(4), dp(8), dp(4))
                    setOnClickListener { AnchorStore.togglePin(this@MainActivity, item.id); renderTabs() }
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) })
                btns.addView(ClaudeTheme.makeStoneButton(this, dark, "完成").apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f); setPadding(dp(8), dp(4), dp(8), dp(4))
                    setOnClickListener { AnchorStore.markFragmentDone(this@MainActivity, item.id, true); renderTabs() }
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) })
                btns.addView(ClaudeTheme.makeStoneButton(this, dark, "删").apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f); setPadding(dp(8), dp(4), dp(8), dp(4))
                    setOnClickListener { AnchorStore.deleteFragment(this@MainActivity, item.id); renderTabs() }
                })
                row.addView(btns)
                fragCard.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
            }
        }
        body.addView(fragCard)
    }

    // ==================== Tab 2: Control Center ====================

    private fun renderHubTab(body: LinearLayout, dark: Boolean, dp: (Int) -> Int) {
        val cfg = AnchorStore.config(this)
        val ledger = AnchorStore.ledger(this)
        val deptState = AnchorStore.departments(this)
        val day = AnchorStore.todayKey()
        val st = ledger.statsFor(day)
        val apiOk = cfg.judgeApiKey.isNotBlank()
        val presetName = ApiProviderPresets.findByBaseUrl(cfg.judgeApiBaseUrl)?.name ?: "自定义接口"

        fun openSub(page: String) {
            startActivity(Intent(this, SettingsSubActivity::class.java).apply {
                putExtra(SettingsSubActivity.EXTRA_PAGE, page)
            })
        }

        body.addView(ClaudeTheme.makeEyebrow(this, dark, "核心管控与模型接口"))
        val coreGroup = ClaudeTheme.makeCard(this, dark).apply {
            setPadding(dp(16), dp(6), dp(16), dp(6))
        }
        coreGroup.addView(
            ClaudeTheme.makeActionRowItem(
                this,
                dark,
                "AI 服务商与自选模型（Judge API）",
                if (apiOk) "$presetName · ${cfg.judgeApiModel}" else "点击一键选服务商并拉取模型列表",
                if (apiOk) "已连接" else "待配",
            ) { openSub(SettingsSubActivity.PAGE_JUDGE_API) },
        )
        coreGroup.addView(ClaudeTheme.makeHairlineDivider(this, dark))
        coreGroup.addView(
            ClaudeTheme.makeActionRowItem(
                this,
                dark,
                "最高权限、防卸载与三层应用管控",
                "当前权限 ${DeviceAuthorityController.authorityBadge(this)} · 白名单全冻${if (cfg.whitelistOnlyFreezeMode) "开" else "关"}",
            ) { openSub(SettingsSubActivity.PAGE_APPS) },
        )
        coreGroup.addView(ClaudeTheme.makeHairlineDivider(this, dark))
        coreGroup.addView(
            ClaudeTheme.makeActionRowItem(
                this,
                dark,
                "节律、放风绿洲与主动浮窗",
                "放风 ${TimeWindowRange.formatList(cfg.freeWindows)} · 非锁机弹窗${if (cfg.proactivePopupEnabled) "开" else "关"}",
            ) { openSub(SettingsSubActivity.PAGE_RHYTHM) },
        )
        body.addView(coreGroup)

        body.addView(ClaudeTheme.makeEyebrow(this, dark, "数据统计与过程监督"))
        val dataGroup = ClaudeTheme.makeCard(this, dark).apply {
            setPadding(dp(16), dp(6), dp(16), dp(6))
        }
        dataGroup.addView(
            ClaudeTheme.makeActionRowItem(
                this,
                dark,
                "手机时长与 7 天时间损益",
                "自动异步采集 UsageEvents 前台会话并联动主线",
            ) { openSub(SettingsSubActivity.PAGE_USAGE) },
        )
        dataGroup.addView(ClaudeTheme.makeHairlineDivider(this, dark))
        dataGroup.addView(
            ClaudeTheme.makeActionRowItem(
                this,
                dark,
                "四部门监督库",
                "信息收集 · 模块思考 · 统筹规划 · 行为管理（累计 ${deptState.records.size} 条）",
            ) { openSub(SettingsSubActivity.PAGE_DEPARTMENTS) },
        )
        dataGroup.addView(ClaudeTheme.makeHairlineDivider(this, dark))
        dataGroup.addView(
            ClaudeTheme.makeActionRowItem(
                this,
                dark,
                "SQLite 6表账本与 Obsidian 日报",
                "今日过关 ${st.passedCount} 次 (+${st.rewardGrantedMin}m) · 救急 ${st.emergencyCount} 次",
            ) { openSub(SettingsSubActivity.PAGE_LEDGER) },
        )
        dataGroup.addView(ClaudeTheme.makeHairlineDivider(this, dark))
        dataGroup.addView(
            ClaudeTheme.makeActionRowItem(
                this,
                dark,
                "高级与低频工具箱",
                "权限体检、Shizuku 自愈、Tailscale 预留",
            ) { openSub(SettingsSubActivity.PAGE_ADVANCED) },
        )
        body.addView(dataGroup)
    }

    private fun showAddPracticeDialog() {
        val dark = ClaudeTheme.isDark(this)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(10), dp(18), dp(6)) }
        val domEdit = ClaudeTheme.makeEditText(this, dark, "领域（如：公考 / 项目 / 家务）")
        val titleEdit = ClaudeTheme.makeEditText(this, dark, "主线标题")
        val nextEdit = ClaudeTheme.makeEditText(this, dark, "物理下一步")
        val wakeEdit = ClaudeTheme.makeEditText(this, dark, "可选：挂起唤醒日 yyyy-MM-dd（留空=激活）")
        box.addView(domEdit, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        box.addView(titleEdit, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        box.addView(nextEdit, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        box.addView(wakeEdit)

        AlertDialog.Builder(this)
            .setTitle("新建长期主线 (Practice)")
            .setView(box)
            .setPositiveButton("保存") { _, _ ->
                val title = titleEdit.text.toString().trim()
                if (title.isEmpty()) return@setPositiveButton
                val wake = wakeEdit.text.toString().trim()
                val nowWall = System.currentTimeMillis()
                val track = PracticeTrack(
                    id = "prac_${nowWall.toString(36)}",
                    domain = domEdit.text.toString().trim().ifBlank { "主线" },
                    title = title,
                    nextAction = nextEdit.text.toString().trim().ifBlank { title },
                    status = if (wake.isNotBlank()) PracticeTrack.STATUS_PARKED else PracticeTrack.STATUS_ACTIVE,
                    wakeDate = wake,
                    updatedAtWall = nowWall,
                )
                AnchorStore.updatePractices(this) { s -> s.upsert(track) }
                renderTabs()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun verifyClipboard(manual: Boolean) {
        when (val outcome = ClipboardVerifier.checkAndApply(this, manual)) {
            ClipboardCheckOutcome.Skipped -> Unit
            is ClipboardCheckOutcome.Error -> {
                AnchorStore.db(this).appendBrainMessage(AnchorStore.todayKey(), "assistant", "⚠ 协议导入失败：${outcome.message}")
                if (activeTab == 0) refreshChatMessages() else Toast.makeText(this, outcome.message, Toast.LENGTH_LONG).show()
            }
            is ClipboardCheckOutcome.NeedsApiDoubleCheck -> {
                startActivity(Intent(this, VerifySubmissionActivity::class.java).apply {
                    putExtra(VerifySubmissionActivity.EXTRA_MODE, VerifySubmissionActivity.MODE_VERIFY)
                    putExtra(VerifySubmissionActivity.EXTRA_DRAFT_EVIDENCE, outcome.draftEvidence)
                })
            }
            is ClipboardCheckOutcome.Success -> {
                AnchorStore.db(this).appendBrainMessage(AnchorStore.todayKey(), "assistant", "✓ ${outcome.message}", badges = listOf("协议已生效"))
                if (activeTab == 0) {
                    refreshBadgeStrip(); refreshChatMessages(); refreshHeaderBadge()
                } else {
                    renderTabs()
                }
            }
        }
    }
}
