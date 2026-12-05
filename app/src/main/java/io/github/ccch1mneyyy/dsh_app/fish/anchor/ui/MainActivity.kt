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

        // Calm status & usage strip
        val statusCard = ClaudeTheme.makeCard(this, dark)
        val activeFree = FreeWindowPolicy.activeFreeWindow(minOfDay, cfg)
        val inNight = FreeWindowPolicy.isInNightHardLock(minOfDay, cfg)
        val rhythmLine = when {
            activeFree != null -> "放风绿洲（${activeFree.format()}）· 剩 ${FreeWindowPolicy.remainingMinutesInFreeWindow(minOfDay, cfg)}m"
            inNight -> "夜间硬死锁（${TimeWindowRange(cfg.nightHardLockStartMin, cfg.nightHardLockEndMin).format()}）"
            else -> {
                val nextFreeMin = FreeWindowPolicy.minutesUntilNextFreeWindow(minOfDay, cfg)
                if (nextFreeMin >= 0) "爬坡专注 · 距下次放风 **${nextFreeMin} 分钟**" else "爬坡专注中"
            }
        }
        statusCard.addView(ClaudeTheme.makeBodyText(this, dark, rhythmLine, 13.5f))
        val activePermit = AnchorStateMachine.effectiveActivePermitPkg(rt, nowElapsed)
        if (activePermit.isNotBlank()) {
            val permLeft = ((rt.activePermitEndsElapsedMs - nowElapsed) / 1000L).toInt().coerceAtLeast(0)
            statusCard.addView(
                ClaudeTheme.makeBodyText(this, dark, "特批放行：${activePermit.substringAfterLast('.')} 剩 ${AnchorLedger.formatDuration(permLeft)}", 13f)
                    .apply {
                        setTextColor(ClaudeTheme.terracotta())
                        setPadding(0, dp(4), 0, 0)
                    },
            )
        }
        val usageToday = DailyUsageStatsCollector.refreshIfStale(this, maxAgeMs = 60_000L)
            ?: AnchorStore.usageHistory(this).snapshotFor(day)
        if (usageToday != null) {
            statusCard.addView(
                ClaudeTheme.makeMutedText(
                    this,
                    dark,
                    "今日屏幕：工具 ${usageToday.studyMin}m · 灰区 ${usageToday.grayMin}m · 娱乐 ${usageToday.entertainmentMin}m  ›",
                    12.5f,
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
        tabBody.addView(statusCard)

        // Hero focus block card
        val curBlock = queue.currentBlock()
        val unlocks = queue.currentUnlocksCount()
        val taskCard = ClaudeTheme.makeCard(this, dark)
        if (curBlock != null) {
            val unlockTxt = if (unlocks > 0) " · 解锁 $unlocks 项" else ""
            taskCard.addView(ClaudeTheme.makeMutedText(this, dark, "当前执行块（队列剩 ${queue.remainingCount()} 块$unlockTxt）", 12f))
            taskCard.addView(ClaudeTheme.makeDisplayTitle(this, dark, curBlock.title, 21f).apply { setPadding(0, dp(6), 0, dp(8)) })
            taskCard.addView(
                ClaudeTheme.makeBodyText(
                    this,
                    dark,
                    "专注 ${curBlock.durationMin}m ｜ 奖 ${curBlock.rewardMin}m（残血 ${cfg.partialPassRewardMin}m）\n**交付：**${curBlock.deliverable}",
                    13.5f,
                ),
            )
        } else {
            val topFrag = AnchorStore.openFragmentsSorted(this).firstOrNull()
            taskCard.addView(ClaudeTheme.makeMutedText(this, dark, "暂无排期块", 12f))
            taskCard.addView(
                ClaudeTheme.makeDisplayTitle(
                    this,
                    dark,
                    if (topFrag != null) topFrag.text else "定一个短期 DAG 计划开始推进",
                    20f,
                ).apply { setPadding(0, dp(6), 0, dp(8)) },
            )
            taskCard.addView(ClaudeTheme.makeMutedText(this, dark, "今日过关 ${st.passedCount} 次（+${st.rewardGrantedMin}m）· 空手 ${st.emptyHandedCount} 次", 12.5f))
        }
        if (queue.lastBreakpoint.isNotBlank()) {
            taskCard.addView(ClaudeTheme.makeBodyText(this, dark, "\n**断点：**${queue.lastBreakpoint}", 13f))
        }
        tabBody.addView(taskCard)

        if (lastFeedbackMsg.isNotBlank()) {
            val fb = ClaudeTheme.makeBodyText(this, dark, lastFeedbackMsg, 13.5f).apply {
                setTextColor(if (lastFeedbackErr) ClaudeTheme.errRed() else ClaudeTheme.okGreen())
                background = ClaudeTheme.softCardDrawable(context, dark, 14)
                setPadding(dp(14), dp(10), dp(14), dp(10))
            }
            tabBody.addView(fb, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14) })
        }

        // Clean Primary Actions
        tabBody.addView(
            ClaudeTheme.makeTerracottaButton(this, "提交双重验收").apply {
                setOnClickListener {
                    startActivity(Intent(this@MainActivity, VerifySubmissionActivity::class.java).apply {
                        putExtra(VerifySubmissionActivity.EXTRA_MODE, VerifySubmissionActivity.MODE_VERIFY)
                    })
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) },
        )

        val grid = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun quickBtn(label: String, enabled: Boolean = true, onClick: () -> Unit) =
            ClaudeTheme.makeStoneButton(this, dark, label).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setPadding(dp(6), dp(10), dp(6), dp(10))
                isEnabled = enabled
                alpha = if (enabled) 1f else 0.45f
                setOnClickListener { onClick() }
            }

        grid.addView(
            quickBtn("静默锁") {
                AnchorStore.flipRollSeed++
                AnchorStore.updateRuntime(this) { cur -> AnchorStateMachine.enterSilence3m(cur, SystemClock.elapsedRealtime(), cfg, "manual_silence") }
                AnchorStore.updateLedger(this) { it.recordSilenceFlip(day) }
                ShizukuFreezeController.freezeAll(this, "manual_silence")
                startActivity(Intent(this, AnchorLockActivity::class.java).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP) })
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) },
        )
        val inCooldown = AnchorStateMachine.isGeminiInCooldown(rt, nowElapsed)
        grid.addView(
            quickBtn(if (inCooldown) "冷却中" else "定计划", enabled = !inCooldown) {
                GeminiLauncher.launchPlanPass(this)
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) },
        )
        grid.addView(
            quickBtn("特批App") {
                startActivity(Intent(this, VerifySubmissionActivity::class.java).apply {
                    putExtra(VerifySubmissionActivity.EXTRA_MODE, VerifySubmissionActivity.MODE_PERMIT)
                })
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) },
        )
        grid.addView(
            quickBtn("贴协议") { verifyClipboard(manual = true) },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        tabBody.addView(grid, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

        if (cfg.showLiveControls) {
            tabBody.addView(
                ClaudeTheme.makeStoneButton(this, dark, "进入 Gemini Live 语音盯梢（${cfg.liveWatchDurationMin} 分钟）").apply {
                    setOnClickListener { GeminiLauncher.launchLiveWatch(this@MainActivity) }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT),
            )
        }
    }

    private fun renderTracksTab(dark: Boolean, dp: (Int) -> Int) {
        val cfg = AnchorStore.config(this)
        val subRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val subTitles = if (cfg.showPracticeTab) listOf("执行轨", "长期主线", "碎片仓") else listOf("执行轨", "碎片仓")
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
        tabBody.addView(subRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14) })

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
