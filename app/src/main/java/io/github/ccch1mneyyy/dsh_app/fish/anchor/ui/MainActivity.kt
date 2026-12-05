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
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.a11y.AnchorA11yService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.a11y.GeminiLauncher
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorLedger
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorStateMachine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ClipboardProtocol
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

/**
 * V5.5 Minimal Editorial 3-Tab Hub:
 * - Clean whitespace, hairline grouped navigation lists, reduced visual noise.
 * - Quiet Four-Department Supervision entry tucked into Control Center Group 2.
 */
class MainActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private var activeTab = 0 // 0=当下, 1=轨道, 2=控制中心
    private var trackSubTab = 0 // 0=执行轨, 1=长期主线, 2=碎片仓

    private lateinit var rootLayout: LinearLayout
    private lateinit var tabBody: LinearLayout
    private lateinit var tabBar: LinearLayout
    private lateinit var headerBadge: TextView
    private var lastFeedbackMsg: String = ""
    private var lastFeedbackErr: Boolean = false
    private var brainInFlight: Boolean = false
    private var brainBadges: List<String> = emptyList()

    private val storeListener: () -> Unit = {
        main.post {
            if (!isFinishing && AnchorStore.ownUiResumed) {
                refreshHeaderBadge()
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
            setPadding(dp(22), dp(24), dp(22), dp(14))
        }
        val titleCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titleCol.addView(ClaudeTheme.makeDisplayTitle(this, dark, "语锚 · 静默", 24f))
        header.addView(titleCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        headerBadge = ClaudeTheme.makePillBadge(this, dark, "底网硬锁", ClaudeTheme.terracotta())
        header.addView(headerBadge)
        rootLayout.addView(header)

        tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(20), 0, dp(20), dp(14))
        }
        rootLayout.addView(tabBar)

        val scroll = ScrollView(this).apply { isFillViewport = true }
        tabBody = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(4), dp(20), dp(36))
        }
        scroll.addView(tabBody)
        rootLayout.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        setContentView(rootLayout)
        renderTabs()
    }

    override fun onResume() {
        super.onResume()
        AnchorStore.ownUiResumed = true
        AnchorStore.addListener(storeListener)
        refreshHeaderBadge()
        renderTabs()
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
        val titles = listOf("中枢", "歌单与库", "控制中心")
        titles.forEachIndexed { idx, name ->
            val selected = idx == activeTab
            val btn = if (selected) ClaudeTheme.makeInkButton(this, dark, name) else ClaudeTheme.makeStoneButton(this, dark, name)
            btn.apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                setPadding(dp(10), dp(8), dp(10), dp(8))
                setOnClickListener { activeTab = idx; renderTabs() }
            }
            tabBar.addView(
                btn,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < titles.lastIndex) marginEnd = dp(8)
                },
            )
        }

        tabBody.removeAllViews()
        when (activeTab) {
            0 -> renderNowTab(dark, dp)
            1 -> renderTracksTab(dark, dp)
            else -> renderHubTab(dark, dp)
        }
        refreshHeaderBadge()
    }

    private fun renderNowTab(dark: Boolean, dp: (Int) -> Int) {
        val cfg = AnchorStore.config(this)
        val rt = AnchorStore.runtime
        val day = AnchorStore.todayKey()
        val nowWall = System.currentTimeMillis()
        val minOfDay = AnchorStore.minuteOfDay(nowWall)
        val ledger = AnchorStore.ledger(this)
        val queue = AnchorStore.queue(this)
        val st = ledger.statsFor(day)
        val nowElapsed = SystemClock.elapsedRealtime()
        val shizukuOk = LiveSignalEngine.isShizukuPermissionGranted()

        if (!AnchorA11yService.isConnected(this) || (cfg.shizukuFreezeEnabled && !shizukuOk)) {
            val warnCard = ClaudeTheme.makeCard(this, dark)
            warnCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "权限未就绪"))
            if (!AnchorA11yService.isConnected(this)) {
                warnCard.addView(
                    ClaudeTheme.makeTerracottaButton(this, "开启无障碍拦截").apply {
                        setOnClickListener { runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } }
                    },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
                )
            }
            if (cfg.shizukuFreezeEnabled && !shizukuOk) {
                warnCard.addView(ClaudeTheme.makeInkButton(this, dark, "授权 Shizuku 硬冻结").apply {
                    setOnClickListener {
                        val sent = LiveSignalEngine.requestShizukuPermission()
                        Toast.makeText(this@MainActivity, if (sent) "请在弹窗点允许" else "请先启动 Shizuku", Toast.LENGTH_SHORT).show()
                    }
                })
            }
            tabBody.addView(warnCard)
        }

        // 1. Top Unique Status Pod (Exam / Defense / Current Task + 1-Tap Presets)
        val statusCard = ClaudeTheme.makeCard(this, dark)
        val activeFree = FreeWindowPolicy.activeFreeWindow(minOfDay, cfg)
        val inNight = FreeWindowPolicy.isInNightHardLock(minOfDay, cfg)
        val authorityTag = DeviceAuthorityController.authorityBadge(this)
        val rhythmLine = when {
            rt.state == AnchorState.EXAM_SESSION -> {
                val remSec = AnchorStateMachine.stateRemainingSec(rt, nowElapsed)
                "考场封场中 · 剩余 **${AnchorLedger.formatDuration(remSec)}** · 权限 [$authorityTag]"
            }
            rt.state == AnchorState.DEFENSE_AUDIT -> "汇报答辩席待交卷 · 权限 [$authorityTag]"
            activeFree != null -> "放风绿洲（${activeFree.format()}）· 剩 ${FreeWindowPolicy.remainingMinutesInFreeWindow(minOfDay, cfg)}m"
            inNight -> "夜间硬死锁（${TimeWindowRange(cfg.nightHardLockStartMin, cfg.nightHardLockEndMin).format()}）"
            else -> {
                val nextFreeMin = FreeWindowPolicy.minutesUntilNextFreeWindow(minOfDay, cfg)
                if (nextFreeMin >= 0) "待命[$authorityTag] · 距下次放风 **${nextFreeMin} 分钟**" else "待命[$authorityTag]"
            }
        }
        statusCard.addView(ClaudeTheme.makeMutedText(this, dark, rhythmLine, 12f))

        val curBlock = queue.currentBlock()
        val heroTitle = when {
            rt.state == AnchorState.EXAM_SESSION -> rt.examTitle.ifBlank { "2h 考场封场推进" }
            rt.state == AnchorState.DEFENSE_AUDIT -> "等待交卷：${rt.examTitle.ifBlank { curBlock?.title ?: "汇报答辩" }}"
            curBlock != null -> curBlock.title
            else -> AnchorStore.openFragmentsSorted(this).firstOrNull()?.text ?: "无计划？点下方一键开考或直接向中枢开口"
        }
        statusCard.addView(ClaudeTheme.makeDisplayTitle(this, dark, heroTitle, 20f).apply { setPadding(0, dp(6), 0, dp(8)) })

        val activePermit = AnchorStateMachine.effectiveActivePermitPkg(rt, nowElapsed)
        if (activePermit.isNotBlank()) {
            val permLeft = ((rt.activePermitEndsElapsedMs - nowElapsed) / 1000L).toInt().coerceAtLeast(0)
            statusCard.addView(
                ClaudeTheme.makeBodyText(this, dark, "特批放行：${activePermit.substringAfterLast('.')} 剩 ${AnchorLedger.formatDuration(permLeft)}", 13f)
                    .apply { setTextColor(ClaudeTheme.terracotta()); setPadding(0, 0, 0, dp(4)) },
            )
        }
        val usageToday = DailyUsageStatsCollector.refreshIfStale(this, maxAgeMs = 60_000L)
            ?: AnchorStore.usageHistory(this).snapshotFor(day)
        val usageText = if (usageToday != null) {
            "今日屏幕：工具 ${usageToday.studyMin}m · 灰区 ${usageToday.grayMin}m · 娱乐 ${usageToday.entertainmentMin}m ｜ 过关 ${st.passedCount}次"
        } else {
            "今日过关 ${st.passedCount} 次（+${st.rewardGrantedMin}m）"
        }
        statusCard.addView(
            ClaudeTheme.makeMutedText(this, dark, "$usageText  ›", 12f).apply {
                setPadding(0, dp(2), 0, dp(10))
                setOnClickListener {
                    startActivity(Intent(this@MainActivity, SettingsSubActivity::class.java).apply {
                        putExtra(SettingsSubActivity.EXTRA_PAGE, SettingsSubActivity.PAGE_USAGE)
                    })
                }
            },
        )

        if (rt.state == AnchorState.EXAM_SESSION || rt.state == AnchorState.DEFENSE_AUDIT) {
            statusCard.addView(
                ClaudeTheme.makeTerracottaButton(
                    this,
                    if (rt.state == AnchorState.EXAM_SESSION) "📋 提前交卷 · 进入汇报答辩" else "🎓 立即进入汇报答辩席",
                ).apply {
                    setOnClickListener {
                        if (rt.state == AnchorState.EXAM_SESSION) {
                            AnchorStore.updateRuntime(this@MainActivity) { cur ->
                                AnchorStateMachine.enterDefenseAudit(cur, SystemClock.elapsedRealtime(), "manual_early_defense")
                            }
                        }
                        startActivity(Intent(this@MainActivity, VerifySubmissionActivity::class.java).apply {
                            putExtra(VerifySubmissionActivity.EXTRA_MODE, VerifySubmissionActivity.MODE_DEFENSE_AUDIT)
                        })
                    }
                },
            )
        } else {
            val presets = AnchorStore.db(this).listPlaybooks()
            val presetRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val labels = listOf("开考 2h", "残血 15m", "杂事 20m")
            labels.forEachIndexed { idx, lbl ->
                val p = presets.getOrNull(idx) ?: GovernanceProtocol.DEFAULT_PLAYBOOKS[idx]
                presetRow.addView(
                    ClaudeTheme.makeStoneButton(this, dark, lbl).apply {
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                        setPadding(dp(6), dp(9), dp(6), dp(9))
                        setOnClickListener {
                            val msg = GovernanceBrainExecutor.startPlaybookPreset(this@MainActivity, p)
                            lastFeedbackErr = false
                            lastFeedbackMsg = msg
                            renderTabs()
                        }
                    },
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (idx < labels.lastIndex) marginEnd = dp(6)
                    },
                )
            }
            statusCard.addView(presetRow)
        }
        tabBody.addView(statusCard)

        if (lastFeedbackMsg.isNotBlank()) {
            val fbCard = ClaudeTheme.makeCard(this, dark)
            fbCard.addView(
                ClaudeTheme.makeBodyText(this, dark, lastFeedbackMsg, 13.5f).apply {
                    setTextColor(if (lastFeedbackErr) ClaudeTheme.errRed() else ClaudeTheme.inkPrimary(dark))
                },
            )
            if (brainBadges.isNotEmpty()) {
                fbCard.addView(
                    ClaudeTheme.makeMutedText(this, dark, brainBadges.joinToString("\n"), 12f).apply {
                        setTextColor(ClaudeTheme.okGreen())
                        setPadding(0, dp(6), 0, 0)
                    },
                )
            }
            tabBody.addView(fbCard)
        }

        // 2. Bottom Unique Governance Brain Command / Input Port
        val brainCard = ClaudeTheme.makeCard(this, dark)
        brainCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "唯一中枢指令口"))
        brainCard.addView(
            ClaudeTheme.makeMutedText(
                this,
                dark,
                "发现状/卡点/突发杂事，中枢自主决定锁机、放行或开考；复杂难题走 C 线转交 Gemini 分析后推回给你。",
                12f,
            ).apply { setPadding(0, 0, 0, dp(8)) },
        )
        val brainEdit = ClaudeTheme.makeEditText(this, dark, "例：刚回家很分心先锁10m / 要用微信查社保10m / 帮我拆下这道难题…").apply {
            minLines = 2
            maxLines = 4
        }
        brainCard.addView(brainEdit, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

        val cmdRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        cmdRow.addView(
            ClaudeTheme.makeTerracottaButton(this, if (brainInFlight) "中枢执行中…" else "发给中枢自主执行").apply {
                isEnabled = !brainInFlight
                setOnClickListener {
                    val txt = brainEdit.text.toString().trim()
                    if (txt.isEmpty()) {
                        Toast.makeText(this@MainActivity, "先写一句话告诉中枢现状或指令", Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                    brainInFlight = true
                    renderTabs()
                    GovernanceBrainExecutor.submitToBrain(this@MainActivity, txt) { reply, badges, err ->
                        main.post {
                            brainInFlight = false
                            lastFeedbackErr = err.isNotBlank() && badges.isEmpty()
                            lastFeedbackMsg = if (err.isNotBlank()) "$reply\n($err)" else reply
                            brainBadges = badges
                            renderTabs()
                        }
                    }
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f).apply { marginEnd = dp(8) },
        )
        cmdRow.addView(
            ClaudeTheme.makeInkButton(this, dark, "C线交 Gemini").apply {
                isEnabled = !brainInFlight
                setOnClickListener {
                    val txt = brainEdit.text.toString().trim().ifBlank { "结合我今日状态与数据库，给我最直接的下一步动作与盲点预警。" }
                    GovernanceBrainExecutor.submitToBrain(this@MainActivity, txt, forceAppGemini = true) { reply, badges, err ->
                        main.post {
                            lastFeedbackErr = err.isNotBlank()
                            lastFeedbackMsg = reply
                            brainBadges = badges
                            renderTabs()
                        }
                    }
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.9f),
        )
        brainCard.addView(cmdRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

        val auxRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun auxBtn(label: String, onClick: () -> Unit) = ClaudeTheme.makeStoneButton(this, dark, label).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(dp(6), dp(8), dp(6), dp(8))
            setOnClickListener { onClick() }
        }
        auxRow.addView(
            auxBtn("拍照/双重验收") {
                startActivity(Intent(this@MainActivity, VerifySubmissionActivity::class.java).apply {
                    putExtra(VerifySubmissionActivity.EXTRA_MODE, VerifySubmissionActivity.MODE_VERIFY)
                })
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) },
        )
        auxRow.addView(
            auxBtn("特批单应用") {
                startActivity(Intent(this@MainActivity, VerifySubmissionActivity::class.java).apply {
                    putExtra(VerifySubmissionActivity.EXTRA_MODE, VerifySubmissionActivity.MODE_PERMIT)
                })
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) },
        )
        auxRow.addView(
            auxBtn("粘协议") { verifyClipboard(manual = true) },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f),
        )
        brainCard.addView(auxRow)
        tabBody.addView(brainCard)
    }

    private fun renderTracksTab(dark: Boolean, dp: (Int) -> Int) {
        val cfg = AnchorStore.config(this)
        val subRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val subTitles = if (cfg.showPracticeTab) listOf("通用歌单", "执行轨", "长期主线", "碎片/记忆") else listOf("通用歌单", "执行轨", "碎片/记忆")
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
        tabBody.addView(subRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14) })

        when {
            trackSubTab == 0 -> renderPlaybooksSection(dark, dp)
            trackSubTab == 1 -> renderDagQueueSection(dark, dp)
            cfg.showPracticeTab && trackSubTab == 2 -> renderPracticeSection(dark, dp)
            else -> renderInboxSection(dark, dp)
        }
    }

    private fun renderPlaybooksSection(dark: Boolean, dp: (Int) -> Int) {
        val presets = AnchorStore.db(this).listPlaybooks()
        val toolRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        toolRow.addView(
            ClaudeTheme.makeTerracottaButton(this, "复制 Gemini 歌单生成词").apply {
                setOnClickListener {
                    GeminiLauncher.copyToClipboard(this@MainActivity, GovernanceProtocol.buildGeminiPresetPrompt(), "语锚【DFY_PRESET】提示词")
                    Toast.makeText(this@MainActivity, "已复制提示词，发给 Gemini 生成后回点「导入歌单」", Toast.LENGTH_LONG).show()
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
                        Toast.makeText(this@MainActivity, "剪贴板未检测到有效【DFY_PRESET】歌单", Toast.LENGTH_SHORT).show()
                    } else {
                        imported.forEach { AnchorStore.db(this@MainActivity).upsertPlaybook(it, isDefault = false) }
                        Toast.makeText(this@MainActivity, "已导入 ${imported.size} 套通用歌单并写入 SQLite", Toast.LENGTH_LONG).show()
                        renderTabs()
                    }
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.9f),
        )
        tabBody.addView(toolRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14) })

        for (p in presets) {
            val c = ClaudeTheme.makeCard(this, dark)
            c.addView(ClaudeTheme.makeMutedText(this, dark, "${p.mode} · 默认 ${p.defaultMin} 分钟", 12f))
            c.addView(ClaudeTheme.makeDisplayTitle(this, dark, p.name, 18f).apply { setPadding(0, dp(4), 0, dp(6)) })
            if (p.checkpoints.isNotEmpty()) {
                c.addView(ClaudeTheme.makeBodyText(this, dark, "答辩必查：" + p.checkpoints.joinToString("；"), 12.5f).apply { setPadding(0, 0, 0, dp(10)) })
            }
            c.addView(
                ClaudeTheme.makeInkButton(this, dark, "一键按此模式启动").apply {
                    setOnClickListener {
                        val msg = GovernanceBrainExecutor.startPlaybookPreset(this@MainActivity, p)
                        lastFeedbackErr = false
                        lastFeedbackMsg = msg
                        brainBadges = emptyList()
                        activeTab = 0
                        renderTabs()
                    }
                },
            )
            tabBody.addView(c)
        }
    }

    private fun renderDagQueueSection(dark: Boolean, dp: (Int) -> Int) {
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
        tabBody.addView(btnRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14) })

        val ready = queue.readyBlocks()
        val waiting = queue.waitingBlocks()
        val listCard = ClaudeTheme.makeCard(this, dark)
        listCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "可执行 Ready（${ready.size}）"))
        if (ready.isEmpty()) {
            listCard.addView(ClaudeTheme.makeMutedText(this, dark, "暂无排期块，点「复制计划简报」让 Gemini 拆出 1–6 个有向任务。"))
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
        tabBody.addView(listCard)
    }

    private fun renderPracticeSection(dark: Boolean, dp: (Int) -> Int) {
        val day = AnchorStore.todayKey()
        val pState = AnchorStore.practices(this)
        tabBody.addView(
            ClaudeTheme.makeTerracottaButton(this, "+ 新建长期主线或挂起备忘").apply {
                setOnClickListener { showAddPracticeDialog() }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14) },
        )

        val listCard = ClaudeTheme.makeCard(this, dark)
        val tracks = pState.tracks
        if (tracks.isEmpty()) {
            listCard.addView(ClaudeTheme.makeMutedText(this, dark, "暂无长期主线，可点上方按钮添加或等主动浮窗唤醒。"))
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
        tabBody.addView(listCard)
    }

    private fun renderInboxSection(dark: Boolean, dp: (Int) -> Int) {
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
        tabBody.addView(addCard)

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
        tabBody.addView(fragCard)
    }

    private fun renderHubTab(dark: Boolean, dp: (Int) -> Int) {
        val cfg = AnchorStore.config(this)
        val ledger = AnchorStore.ledger(this)
        val deptState = AnchorStore.departments(this)
        val day = AnchorStore.todayKey()
        val st = ledger.statsFor(day)
        val apiOk = cfg.judgeApiKey.isNotBlank()

        fun openSub(page: String) {
            startActivity(Intent(this, SettingsSubActivity::class.java).apply {
                putExtra(SettingsSubActivity.EXTRA_PAGE, page)
            })
        }

        tabBody.addView(ClaudeTheme.makeEyebrow(this, dark, "核心管控与审核"))
        val coreGroup = ClaudeTheme.makeCard(this, dark).apply {
            setPadding(dp(16), dp(6), dp(16), dp(6))
        }
        coreGroup.addView(
            ClaudeTheme.makeActionRowItem(
                this,
                dark,
                "双重验收 Judge API",
                if (apiOk) "${cfg.judgeApiModel} · 盲测${if (cfg.judgeStrictDoubleCheck) "开启" else "关闭"}" else "未填写 OpenAI Key",
                if (apiOk) "已连接" else "待配",
            ) { openSub(SettingsSubActivity.PAGE_JUDGE_API) },
        )
        coreGroup.addView(ClaudeTheme.makeHairlineDivider(this, dark))
        coreGroup.addView(
            ClaudeTheme.makeActionRowItem(
                this,
                dark,
                "锁机与三层应用管控",
                "L1 死锁 ${cfg.freezeBlacklistPackages.size} · L2 工具 ${cfg.toolWhitelistPackages.size} · L3 灰区 ${cfg.grayZonePackages.size}",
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
        tabBody.addView(coreGroup)

        tabBody.addView(ClaudeTheme.makeEyebrow(this, dark, "数据统计与过程监督"))
        val dataGroup = ClaudeTheme.makeCard(this, dark).apply {
            setPadding(dp(16), dp(6), dp(16), dp(6))
        }
        dataGroup.addView(
            ClaudeTheme.makeActionRowItem(
                this,
                dark,
                "手机时长与 7 天时间损益",
                "自动采集 UsageEvents 前台会话并联动主线",
            ) { openSub(SettingsSubActivity.PAGE_USAGE) },
        )
        dataGroup.addView(ClaudeTheme.makeHairlineDivider(this, dark))
        dataGroup.addView(
            ClaudeTheme.makeActionRowItem(
                this,
                dark,
                "四部门监督库",
                "信息收集 · 模块思考 · 统筹规划 · 行为管理（累计 ${deptState.records.size} 条过程验收）",
            ) { openSub(SettingsSubActivity.PAGE_DEPARTMENTS) },
        )
        dataGroup.addView(ClaudeTheme.makeHairlineDivider(this, dark))
        dataGroup.addView(
            ClaudeTheme.makeActionRowItem(
                this,
                dark,
                "战绩账本与 Obsidian 日报",
                "今日过关 ${st.passedCount} 次 (+${st.rewardGrantedMin}m) · 救急 ${st.emergencyCount} 次",
            ) { openSub(SettingsSubActivity.PAGE_LEDGER) },
        )
        dataGroup.addView(ClaudeTheme.makeHairlineDivider(this, dark))
        dataGroup.addView(
            ClaudeTheme.makeActionRowItem(
                this,
                dark,
                "高级与低频工具箱",
                "权限体检、Shizuku 自愈、Live 坐标标定、Tailscale 预留",
            ) { openSub(SettingsSubActivity.PAGE_ADVANCED) },
        )
        tabBody.addView(dataGroup)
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
                lastFeedbackErr = true
                lastFeedbackMsg = outcome.message
                renderTabs()
            }
            is ClipboardCheckOutcome.NeedsApiDoubleCheck -> {
                startActivity(Intent(this, VerifySubmissionActivity::class.java).apply {
                    putExtra(VerifySubmissionActivity.EXTRA_MODE, VerifySubmissionActivity.MODE_VERIFY)
                    putExtra(VerifySubmissionActivity.EXTRA_DRAFT_EVIDENCE, outcome.draftEvidence)
                })
            }
            is ClipboardCheckOutcome.Success -> {
                lastFeedbackErr = false
                lastFeedbackMsg = outcome.message
                renderTabs()
            }
        }
    }
}
