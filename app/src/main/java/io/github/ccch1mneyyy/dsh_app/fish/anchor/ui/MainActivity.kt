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
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorLedger
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorStateMachine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DagScheduler
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FreeWindowPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PracticeTrack
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TimeWindowRange
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.AnchorStore
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.ClipboardCheckOutcome
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.ClipboardVerifier
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorKeeperService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.DailyUsageStatsCollector
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.KeepAliveWatchdog
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.LiveSignalEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ShizukuFreezeController

/**
 * V5.3 Clutter-Free 3-Tab Hub:
 * - Tab 0 (`当下`): 3-Color rhythm banner + current unique Ready block + direct `提交双重验收` / `3m静默` / `Gemini`.
 * - Tab 1 (`轨道`): Ready/Waiting DAG track + SELF_OS Practice long-term mains + Inbox targets.
 * - Tab 2 (`控制中心`): 5-card grouped launcher into 2nd-level `SettingsSubActivity` pages.
 */
class MainActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private var activeTab = 0 // 0=当下, 1=轨道, 2=控制中心
    private var trackSubTab = 0 // 0=DAG执行轨, 1=长期推进(Practice), 2=碎片靶子(Inbox)

    private lateinit var rootLayout: LinearLayout
    private lateinit var tabBody: LinearLayout
    private lateinit var tabBar: LinearLayout
    private lateinit var headerBadge: TextView
    private var lastFeedbackMsg: String = ""
    private var lastFeedbackErr: Boolean = false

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
            setPadding(dp(20), dp(22), dp(20), dp(12))
        }
        val titleCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titleCol.addView(ClaudeTheme.makeDisplayTitle(this, dark, "语锚 · 静默 V5.3", 23f))
        titleCol.addView(ClaudeTheme.makeMutedText(this, dark, "双重 API 盲测 · DAG 轨道 · 三色放风节律", 12f))
        header.addView(titleCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        headerBadge = ClaudeTheme.makePillBadge(this, dark, "底网硬锁", ClaudeTheme.terracotta())
        header.addView(headerBadge)
        rootLayout.addView(header)

        tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(20), 0, dp(20), dp(12))
        }
        rootLayout.addView(tabBar)

        val scroll = ScrollView(this).apply { isFillViewport = true }
        tabBody = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(4), dp(20), dp(32))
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
            rt.state == AnchorState.FREE_WINDOW -> "🟢 放风绿洲"
            rt.state == AnchorState.REWARD_PASS -> "解冻 ${AnchorLedger.formatDuration(AnchorStateMachine.stateRemainingSec(rt, SystemClock.elapsedRealtime()))}"
            rt.state == AnchorState.EMERGENCY_3M -> "应急解冻"
            cfg.pureBrickMode -> "纯变砖硬锁"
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
        val titles = listOf("当下", "轨道", "控制中心")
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

        // Concise critical permission banner only if broken
        if (!AnchorA11yService.isConnected(this) || (cfg.shizukuFreezeEnabled && !shizukuOk)) {
            val warnCard = ClaudeTheme.makeCard(this, dark)
            warnCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "底盘权限待补齐"))
            if (!AnchorA11yService.isConnected(this)) {
                warnCard.addView(ClaudeTheme.makeTerracottaButton(this, "开启无障碍拦截权限").apply {
                    setOnClickListener { runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } }
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
            }
            if (cfg.shizukuFreezeEnabled && !shizukuOk) {
                warnCard.addView(ClaudeTheme.makeInkButton(this, dark, "授权 Shizuku 系统级硬冻结").apply {
                    setOnClickListener {
                        val sent = LiveSignalEngine.requestShizukuPermission()
                        Toast.makeText(this@MainActivity, if (sent) "请在弹窗点允许" else "请先启动 Shizuku", Toast.LENGTH_SHORT).show()
                    }
                })
            }
            tabBody.addView(warnCard)
        }

        // 3-Color Rhythm Strip
        val rhythmCard = ClaudeTheme.makeCard(this, dark)
        val activeFree = FreeWindowPolicy.activeFreeWindow(minOfDay, cfg)
        val inNight = FreeWindowPolicy.isInNightHardLock(minOfDay, cfg)
        val rhythmLine = when {
            activeFree != null -> "🟢 **当前在放风绿洲（${activeFree.format()}）**：所有软件已自动解冻，剩余 ${FreeWindowPolicy.remainingMinutesInFreeWindow(minOfDay, cfg)} 分钟；到点系统强行复冻。"
            inNight -> "🔴 **夜间睡眠硬死锁（${TimeWindowRange(cfg.nightHardLockStartMin, cfg.nightHardLockEndMin).format()}）**：禁设放风，强制保护明天精力。"
            else -> {
                val nextFreeMin = FreeWindowPolicy.minutesUntilNextFreeWindow(minOfDay, cfg)
                val nextText = if (nextFreeMin >= 0) "距下次合法放风还有 **${nextFreeMin} 分钟**" else "未设置放风段"
                "🟠 **爬坡专注期**：L2 学习工具自由切换 ｜ $nextText"
            }
        }
        rhythmCard.addView(ClaudeTheme.makeBodyText(this, dark, rhythmLine, 13f))
        val usageToday = DailyUsageStatsCollector.refreshIfStale(this, maxAgeMs = 60_000L)
            ?: AnchorStore.usageHistory(this).snapshotFor(day)
        if (usageToday != null) {
            rhythmCard.addView(
                ClaudeTheme.makeMutedText(
                    this,
                    dark,
                    "📊 今日时长损益：🟢工具 ${usageToday.studyMin}m · 🟡灰区 ${usageToday.grayMin}m · 🔴娱乐 ${usageToday.entertainmentMin}m（点此查看 7 天明细 ›）",
                    12f,
                ).apply {
                    setPadding(0, dp(6), 0, 0)
                    setOnClickListener {
                        startActivity(Intent(this@MainActivity, SettingsSubActivity::class.java).apply {
                            putExtra(SettingsSubActivity.EXTRA_PAGE, SettingsSubActivity.PAGE_USAGE)
                        })
                    }
                },
            )
        }
        val activePermit = AnchorStateMachine.effectiveActivePermitPkg(rt, nowElapsed)
        if (activePermit.isNotBlank()) {
            val permLeft = ((rt.activePermitEndsElapsedMs - nowElapsed) / 1000L).toInt().coerceAtLeast(0)
            rhythmCard.addView(
                ClaudeTheme.makeBodyText(this, dark, "\n🎟 **特批放行中：**${activePermit.substringAfterLast('.')} 剩 ${AnchorLedger.formatDuration(permLeft)}", 13f)
                    .apply { setTextColor(ClaudeTheme.terracotta()) },
            )
        }
        tabBody.addView(rhythmCard)

        // Single Current Ready Block Card
        val curBlock = queue.currentBlock()
        val unlocks = queue.currentUnlocksCount()
        val taskCard = ClaudeTheme.makeCard(this, dark)
        if (curBlock != null) {
            val unlockTxt = if (unlocks > 0) " ｜ 干完解锁 $unlocks 项" else ""
            taskCard.addView(ClaudeTheme.makeMutedText(this, dark, "当前唯一 Ready 块（剩 ${queue.remainingCount()} 块$unlockTxt）", 12f))
            taskCard.addView(ClaudeTheme.makeDisplayTitle(this, dark, curBlock.title, 20f).apply { setPadding(0, dp(4), 0, dp(6)) })
            taskCard.addView(
                ClaudeTheme.makeBodyText(
                    this,
                    dark,
                    "**专注：**${curBlock.durationMin}m ｜ **奖励：**${curBlock.rewardMin}m（残血给 ${cfg.partialPassRewardMin}m）\n**交付物：**${curBlock.deliverable}",
                    13.5f,
                ),
            )
        } else {
            val topFrag = AnchorStore.openFragmentsSorted(this).firstOrNull()
            taskCard.addView(ClaudeTheme.makeMutedText(this, dark, "当前无排期执行块 · 先定计划", 12f))
            taskCard.addView(
                ClaudeTheme.makeDisplayTitle(
                    this,
                    dark,
                    if (topFrag != null) "置顶靶子：${topFrag.text}" else "去「轨道」或进 Gemini 定 DAG 计划",
                    19f,
                ).apply { setPadding(0, dp(4), 0, dp(6)) },
            )
            taskCard.addView(ClaudeTheme.makeBodyText(this, dark, "今日已过关 **${st.passedCount} 次**（+${st.rewardGrantedMin}m）｜ 空手 ${st.emptyHandedCount} 次", 13f))
        }
        if (queue.lastBreakpoint.isNotBlank()) {
            taskCard.addView(ClaudeTheme.makeBodyText(this, dark, "\n**断点续传：**${queue.lastBreakpoint}", 13f))
        }
        tabBody.addView(taskCard)

        if (lastFeedbackMsg.isNotBlank()) {
            val fb = ClaudeTheme.makeBodyText(this, dark, lastFeedbackMsg, 13.5f).apply {
                setTextColor(if (lastFeedbackErr) ClaudeTheme.errRed() else ClaudeTheme.okGreen())
                background = ClaudeTheme.softCardDrawable(context, dark, 14)
                setPadding(dp(12), dp(10), dp(12), dp(10))
            }
            tabBody.addView(fb, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })
        }

        // Focused Action Card (3 primary actions + 1 compact secondary row)
        val actCard = ClaudeTheme.makeCard(this, dark)
        actCard.addView(ClaudeTheme.makeTerracottaButton(this, "📋 提交双重验收（拍照 + 冷血 API 盲测）").apply {
            setOnClickListener {
                startActivity(Intent(this@MainActivity, VerifySubmissionActivity::class.java).apply {
                    putExtra(VerifySubmissionActivity.EXTRA_MODE, VerifySubmissionActivity.MODE_VERIFY)
                })
            }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

        val rowMid = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        rowMid.addView(
            ClaudeTheme.makeInkButton(this, dark, "🔒 3m静默开锁").apply {
                setOnClickListener {
                    AnchorStore.flipRollSeed++
                    AnchorStore.updateRuntime(this@MainActivity) { cur ->
                        AnchorStateMachine.enterSilence3m(cur, SystemClock.elapsedRealtime(), cfg, "manual_silence")
                    }
                    AnchorStore.updateLedger(this@MainActivity) { it.recordSilenceFlip(day) }
                    ShizukuFreezeController.freezeAll(this@MainActivity, "manual_silence")
                    startActivity(Intent(this@MainActivity, AnchorLockActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    })
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) },
        )
        val inCooldown = AnchorStateMachine.isGeminiInCooldown(rt, nowElapsed)
        rowMid.addView(
            ClaudeTheme.makeStoneButton(
                this,
                dark,
                if (inCooldown) "Gemini 冷却中" else "🧠 进 Gemini 定计划",
            ).apply {
                isEnabled = !inCooldown; alpha = if (inCooldown) 0.5f else 1f
                setOnClickListener { GeminiLauncher.launchPlanPass(this@MainActivity) }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        actCard.addView(rowMid, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

        val rowBottom = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        rowBottom.addView(
            ClaudeTheme.makeStoneButton(this, dark, "🎟 特批用App").apply {
                setOnClickListener {
                    startActivity(Intent(this@MainActivity, VerifySubmissionActivity::class.java).apply {
                        putExtra(VerifySubmissionActivity.EXTRA_MODE, VerifySubmissionActivity.MODE_PERMIT)
                    })
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) },
        )
        rowBottom.addView(
            ClaudeTheme.makeStoneButton(this, dark, "📋 粘贴协议").apply {
                setOnClickListener { verifyClipboard(manual = true) }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (cfg.showLiveControls) marginEnd = dp(6)
            },
        )
        if (cfg.showLiveControls) {
            rowBottom.addView(
                ClaudeTheme.makeStoneButton(this, dark, "🎙 Live").apply {
                    setOnClickListener { GeminiLauncher.launchLiveWatch(this@MainActivity) }
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
            )
        }
        actCard.addView(rowBottom)
        tabBody.addView(actCard)
    }

    private fun renderTracksTab(dark: Boolean, dp: (Int) -> Int) {
        val cfg = AnchorStore.config(this)
        val subRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val subTitles = if (cfg.showPracticeTab) listOf("DAG 执行轨", "长期主线", "碎片靶子") else listOf("DAG 执行轨", "碎片靶子")
        if (trackSubTab >= subTitles.size) trackSubTab = 0
        subTitles.forEachIndexed { i, title ->
            val btn = if (trackSubTab == i) ClaudeTheme.makeInkButton(this, dark, title) else ClaudeTheme.makeStoneButton(this, dark, title)
            btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            btn.setPadding(dp(8), dp(6), dp(8), dp(6))
            btn.setOnClickListener { trackSubTab = i; renderTabs() }
            subRow.addView(btn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (i < subTitles.lastIndex) marginEnd = dp(6)
            })
        }
        tabBody.addView(subRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })

        val showPractice = cfg.showPracticeTab && trackSubTab == 1
        val showInbox = (!cfg.showPracticeTab && trackSubTab == 1) || trackSubTab == 2

        if (!showPractice && !showInbox) {
            renderDagQueueSection(dark, dp)
        } else if (showPractice) {
            renderPracticeSection(dark, dp)
        } else {
            renderInboxSection(dark, dp)
        }
    }

    private fun renderDagQueueSection(dark: Boolean, dp: (Int) -> Int) {
        val queue = AnchorStore.queue(this)
        val topCard = ClaudeTheme.makeCard(this, dark)
        topCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "NextTodo 依赖轨道（Ready 优先 · 阻塞折叠）"))
        val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        btnRow.addView(
            ClaudeTheme.makeTerracottaButton(this, "📝 复制【定计划简报】").apply {
                setOnClickListener {
                    val brief = AnchorStore.buildPlanBrief(this@MainActivity)
                    GeminiLauncher.copyToClipboard(this@MainActivity, brief, "语锚【DFY_BRIEF 定计划】")
                    Toast.makeText(this@MainActivity, "已注入长期主线与断点，请粘贴进 Gemini 生成【DFY_PLAN】", Toast.LENGTH_LONG).show()
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) },
        )
        btnRow.addView(
            ClaudeTheme.makeStoneButton(this, dark, "📋 导入【DFY_PLAN】").apply {
                setOnClickListener { verifyClipboard(manual = true) }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        topCard.addView(btnRow)
        tabBody.addView(topCard)

        val ready = queue.readyBlocks()
        val waiting = queue.waitingBlocks()
        val listCard = ClaudeTheme.makeCard(this, dark)
        listCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "接下来可做 Ready（${ready.size}）"))
        if (ready.isEmpty()) {
            listCard.addView(ClaudeTheme.makeMutedText(this, dark, "暂无 Ready 块，复制定计划简报让 Gemini 拆出 1–6 个有向执行块。"))
        } else {
            ready.forEach { b ->
                val unlocks = DagScheduler.unlocksCount(b.id, queue.blocks)
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = ClaudeTheme.softCardDrawable(context, dark, 12)
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                }
                val head = if (b.id == queue.currentBlock()?.id) "▶ [当前] ${b.title}" else "• ${b.title}"
                row.addView(ClaudeTheme.makeBodyText(this, dark, "**$head** (${b.durationMin}m · 奖${b.rewardMin}m${if (unlocks > 0) " · 解锁$unlocks" else ""})", 13.5f))
                row.addView(ClaudeTheme.makeMutedText(this, dark, "交付：${b.deliverable}", 12f).apply { setPadding(0, dp(4), 0, dp(6)) })
                row.addView(
                    ClaudeTheme.makeStoneButton(this, dark, "放弃此块 (Drop)").apply {
                        setPadding(dp(8), dp(4), dp(8), dp(4))
                        setOnClickListener {
                            AnchorStore.updateQueue(this@MainActivity) { q -> q.dropBlock(b.id, System.currentTimeMillis()) }
                            renderTabs()
                        }
                    },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT),
                )
                listCard.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
            }
        }
        if (waiting.isNotEmpty()) {
            listCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "阻塞等待 Waiting（${waiting.size}）").apply { setPadding(0, dp(8), 0, dp(4)) })
            waiting.forEach { b ->
                listCard.addView(ClaudeTheme.makeMutedText(this, dark, "🔒 ${b.title}（等前置完成：${b.dependsOn.joinToString(", ")}）", 12.5f).apply {
                    setPadding(0, 0, 0, dp(4))
                })
            }
        }
        tabBody.addView(listCard)
    }

    private fun renderPracticeSection(dark: Boolean, dp: (Int) -> Int) {
        val day = AnchorStore.todayKey()
        val pState = AnchorStore.practices(this)
        val addCard = ClaudeTheme.makeCard(this, dark)
        addCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "长期主线推进台（SELF_OS Practice 精简版）"))
        addCard.addView(ClaudeTheme.makeMutedText(this, dark, "只管长期大事件的当前推进/挂起唤醒日期；每次定计划时自动抽取前 3 条放进简报。", 12.5f).apply {
            setPadding(0, 0, 0, dp(8))
        })
        addCard.addView(ClaudeTheme.makeTerracottaButton(this, "+ 新建长期主线 / 挂起备忘").apply {
            setOnClickListener { showAddPracticeDialog() }
        })
        tabBody.addView(addCard)

        val listCard = ClaudeTheme.makeCard(this, dark)
        val tracks = pState.tracks
        if (tracks.isEmpty()) {
            listCard.addView(ClaudeTheme.makeMutedText(this, dark, "暂无长期主线，点上方添加（如“省考资料分析突破”、“母亲社保复查”）。"))
        } else {
            tracks.forEach { t ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = ClaudeTheme.softCardDrawable(context, dark, 12)
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                }
                val stBadge = when (t.status) {
                    PracticeTrack.STATUS_ACTIVE -> "🟢 进行中"
                    PracticeTrack.STATUS_PARKED -> "⏸ 挂起至 ${t.wakeDate.ifBlank { "未定" }}${if (t.wakeDate.isNotBlank() && t.wakeDate <= day) " (今日已唤醒)" else ""}"
                    else -> "✓ 已完结"
                }
                row.addView(ClaudeTheme.makeBodyText(this, dark, "**[${t.domain}] ${t.title}** · $stBadge", 13.5f))
                row.addView(ClaudeTheme.makeMutedText(this, dark, "下一步：${t.nextAction}\n习惯强度 ${t.strengthScore}% ｜ 累计投入 ${t.totalInvestedMin}m / 周目标 ${t.weeklyTargetMin}m", 12.5f).apply { setPadding(0, dp(4), 0, dp(8)) })
                val ops = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                ops.addView(
                    ClaudeTheme.makeStoneButton(this, dark, if (t.status == PracticeTrack.STATUS_ACTIVE) "挂起" else "激活").apply {
                        setPadding(dp(8), dp(4), dp(8), dp(4))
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
                        setPadding(dp(8), dp(4), dp(8), dp(4))
                        setOnClickListener {
                            AnchorStore.updatePractices(this@MainActivity) { s -> s.setStatus(t.id, PracticeTrack.STATUS_DONE, System.currentTimeMillis()) }
                            renderTabs()
                        }
                    },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) },
                )
                ops.addView(
                    ClaudeTheme.makeStoneButton(this, dark, "删").apply {
                        setPadding(dp(8), dp(4), dp(8), dp(4))
                        setOnClickListener {
                            AnchorStore.updatePractices(this@MainActivity) { s -> s.delete(t.id) }
                            renderTabs()
                        }
                    },
                )
                row.addView(ops)
                listCard.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
            }
        }
        tabBody.addView(listCard)
    }

    private fun renderInboxSection(dark: Boolean, dp: (Int) -> Int) {
        val addCard = ClaudeTheme.makeCard(this, dark)
        addCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "随手投喂碎片靶子"))
        val input = ClaudeTheme.makeEditText(this, dark, "例如：做行测资料分析 20 题 / 查清楚社保窗口电话...").apply { minLines = 2; maxLines = 4 }
        addCard.addView(input, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        addCard.addView(ClaudeTheme.makeTerracottaButton(this, "置顶存入靶子仓").apply {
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
        fragCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "待推进碎片（${frags.size}）"))
        if (frags.isEmpty()) {
            fragCard.addView(ClaudeTheme.makeMutedText(this, dark, "暂无待办；也支持任意 App「分享」导入。"))
        } else {
            frags.take(15).forEach { item ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = ClaudeTheme.softCardDrawable(context, dark, 12)
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                }
                row.addView(ClaudeTheme.makeBodyText(this, dark, "${if (item.pinned) "📌 " else "• "}${item.text}", 13.5f).apply { setPadding(0, 0, 0, dp(6)) })
                val btns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                btns.addView(ClaudeTheme.makeStoneButton(this, dark, if (item.pinned) "取消置顶" else "置顶").apply {
                    setPadding(dp(8), dp(4), dp(8), dp(4))
                    setOnClickListener { AnchorStore.togglePin(this@MainActivity, item.id); renderTabs() }
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) })
                btns.addView(ClaudeTheme.makeStoneButton(this, dark, "✓ 完成").apply {
                    setPadding(dp(8), dp(4), dp(8), dp(4))
                    setOnClickListener { AnchorStore.markFragmentDone(this@MainActivity, item.id, true); renderTabs() }
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) })
                btns.addView(ClaudeTheme.makeStoneButton(this, dark, "删").apply {
                    setPadding(dp(8), dp(4), dp(8), dp(4))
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
        val day = AnchorStore.todayKey()
        val st = ledger.statsFor(day)
        val apiOk = cfg.judgeApiKey.isNotBlank()

        fun navCard(title: String, sub: String, page: String) {
            val c = ClaudeTheme.makeCard(this, dark)
            c.addView(ClaudeTheme.makeSectionTitle(this, dark, title))
            c.addView(ClaudeTheme.makeMutedText(this, dark, sub, 12.5f).apply { setPadding(0, 0, 0, dp(8)) })
            c.addView(ClaudeTheme.makeStoneButton(this, dark, "进入配置 →").apply {
                setOnClickListener {
                    startActivity(Intent(this@MainActivity, SettingsSubActivity::class.java).apply {
                        putExtra(SettingsSubActivity.EXTRA_PAGE, page)
                    })
                }
            })
            tabBody.addView(c)
        }

        navCard(
            "📊 手机使用时长与 7 天损益",
            "自动统计今日三色亮屏分钟数与 Top 应用耗时，并与长期主线和 Obsidian 日报联动",
            SettingsSubActivity.PAGE_USAGE,
        )
        navCard(
            "🤖 双重验收 Judge API",
            if (apiOk) "已配置 ${cfg.judgeApiModel} ｜ 盲测防伪造 ${if (cfg.judgeStrictDoubleCheck) "开启" else "关闭"}"
            else "⚠ 尚未填写 OpenAI Key：填入后开启无状态盲测反注入防伪造",
            SettingsSubActivity.PAGE_JUDGE_API,
        )
        navCard(
            "🛡 锁机与三层应用管控",
            "L1 死锁 ${cfg.freezeBlacklistPackages.size} · L2 工具白名单 ${cfg.toolWhitelistPackages.size} · L3 灰区 ${cfg.grayZonePackages.size}",
            SettingsSubActivity.PAGE_APPS,
        )
        navCard(
            "🟢 节律与放风绿洲",
            "放风 ${TimeWindowRange.formatList(cfg.freeWindows)} ｜ 夜间硬锁 ${TimeWindowRange(cfg.nightHardLockStartMin, cfg.nightHardLockEndMin).format()} ｜ 残血奖 ${cfg.partialPassRewardMin}m",
            SettingsSubActivity.PAGE_RHYTHM,
        )
        navCard(
            "📒 战绩账本与 Obsidian 日报",
            "今日过关 ${st.passedCount} 次 (+${st.rewardGrantedMin}m) ｜ 救急 ${st.emergencyCount} 次",
            SettingsSubActivity.PAGE_LEDGER,
        )
        navCard(
            "🧰 高级与低频工具箱",
            "权限体检、Shizuku 冻结与无障碍自愈、Live 坐标标定、PC Tailscale 联动、界面精简开关",
            SettingsSubActivity.PAGE_ADVANCED,
        )
    }

    private fun showAddPracticeDialog() {
        val dark = ClaudeTheme.isDark(this)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(10), dp(18), dp(6)) }
        val domEdit = ClaudeTheme.makeEditText(this, dark, "领域（如：公考 / 项目 / 家务）")
        val titleEdit = ClaudeTheme.makeEditText(this, dark, "主线标题（如：资料分析错题清零）")
        val nextEdit = ClaudeTheme.makeEditText(this, dark, "物理下一步（如：重算上周 15 道错题）")
        val wakeEdit = ClaudeTheme.makeEditText(this, dark, "可选：挂起唤醒日 yyyy-MM-dd（留空则立即激活）")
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
