package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.a11y.AnchorA11yService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.a11y.GeminiLauncher
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorLedger
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorStateMachine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveCheckMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SafeForegroundPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.AnchorStore
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.ClipboardCheckOutcome
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.ClipboardVerifier
import io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.CalibrationTarget
import io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.CoordinateCalibratorOverlay
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorDeviceAdminReceiver
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorKeeperService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorNotifListenerService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.KeepAliveWatchdog
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.LiveSignalEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.OemAutoStartHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private var activeTab = 0 // 0=总览, 1=投喂与账本, 2=规则与校准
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

        // Top editorial header
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(22), dp(20), dp(12))
        }
        val titleCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titleCol.addView(ClaudeTheme.makeDisplayTitle(this, dark, "语锚 · 静默", 24f))
        titleCol.addView(ClaudeTheme.makeMutedText(this, dark, "极简变砖锁 · Gemini 双模态验收器", 12f))
        header.addView(titleCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        headerBadge = ClaudeTheme.makePillBadge(this, dark, "底网锁开", ClaudeTheme.terracotta())
        header.addView(headerBadge)
        rootLayout.addView(header)

        // Tab bar
        tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(20), 0, dp(20), dp(12))
        }
        rootLayout.addView(tabBar)

        val scroll = ScrollView(this).apply {
            isFillViewport = true
        }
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
            rt.state == AnchorState.REWARD_PASS -> "放行中 ${AnchorLedger.formatDuration(AnchorStateMachine.stateRemainingSec(rt, SystemClock.elapsedRealtime()))}"
            rt.state == AnchorState.EMERGENCY_3M -> "应急放行中"
            cfg.pureBrickMode -> "纯变砖模式"
            else -> rt.state.label
        }
        val color = when {
            !cfg.lockEnabled -> ClaudeTheme.inkMuted(dark)
            rt.state == AnchorState.REWARD_PASS -> ClaudeTheme.okGreen()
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
        val titles = listOf("总览", "投喂与账本", "规则与校准")
        titles.forEachIndexed { idx, name ->
            val selected = idx == activeTab
            val btn = if (selected) {
                ClaudeTheme.makeInkButton(this, dark, name)
            } else {
                ClaudeTheme.makeStoneButton(this, dark, name)
            }.apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setPadding(dp(10), dp(8), dp(10), dp(8))
                setOnClickListener {
                    activeTab = idx
                    renderTabs()
                }
            }
            val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx < titles.lastIndex) marginEnd = dp(8)
            }
            tabBar.addView(btn, lp)
        }

        tabBody.removeAllViews()
        when (activeTab) {
            0 -> renderOverviewTab()
            1 -> renderInboxAndLedgerTab()
            else -> renderSettingsTab()
        }
        refreshHeaderBadge()
    }

    private fun renderOverviewTab() {
        val dark = ClaudeTheme.isDark(this)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val cfg = AnchorStore.config(this)
        val rt = AnchorStore.runtime
        val day = AnchorStore.todayKey()
        val ledger = AnchorStore.ledger(this)
        val st = ledger.statsFor(day)
        val nowElapsed = SystemClock.elapsedRealtime()

        // Permission alert if a11y missing
        if (!AnchorA11yService.isConnected(this)) {
            val warnCard = ClaudeTheme.makeCard(this, dark)
            warnCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "先开启「无障碍」才能变砖锁机"))
            warnCard.addView(ClaudeTheme.makeBodyText(this, dark, "当前无障碍未开启：系统无法拦截娱乐 App 或防逃逸。点下方直接前往系统设置。").apply {
                setPadding(0, 0, 0, dp(10))
            })
            warnCard.addView(ClaudeTheme.makeTerracottaButton(this, "前往开启无障碍权限").apply {
                setOnClickListener { openAccessibilitySettings() }
            })
            tabBody.addView(warnCard)
        }

        // Hero stats card
        val hero = ClaudeTheme.makeCard(this, dark)
        hero.addView(ClaudeTheme.makeMutedText(this, dark, "今日实况 · $day", 12.5f).apply {
            setPadding(0, 0, 0, dp(6))
        })
        hero.addView(
            ClaudeTheme.makeDisplayTitle(
                this,
                dark,
                "过关 ${st.passedCount} 次  ·  奖励 ${st.rewardGrantedMin} 分钟",
                21f,
            ).apply { setPadding(0, 0, 0, dp(6)) },
        )
        hero.addView(
            ClaudeTheme.makeBodyText(
                this,
                dark,
                "Live 盯梢：**${AnchorLedger.formatDuration(st.liveEffectiveSec)}** ｜ 保底完成：**${st.fallbackCompletedCount} 次**\n空手而归：**${st.emptyHandedCount} 次** ｜ 15s救急：**${st.emergencyCount} 次** ｜ 拦截：**${st.lockInterceptCount} 次**",
                13.5f,
            ),
        )
        if (ledger.currentNextTask.isNotBlank()) {
            hero.addView(
                ClaudeTheme.makeBodyText(this, dark, "\n当前锁定下一手：「${ledger.currentNextTask}」", 14f),
            )
        }
        val remSec = AnchorStateMachine.stateRemainingSec(rt, nowElapsed)
        if (remSec > 0) {
            hero.addView(
                ClaudeTheme.makeMutedText(this, dark, "当前窗口【${rt.state.label}】剩余：${AnchorLedger.formatDuration(remSec)}", 12.5f).apply {
                    setPadding(0, dp(8), 0, 0)
                },
            )
        }
        tabBody.addView(hero)

        if (lastFeedbackMsg.isNotBlank()) {
            val fb = ClaudeTheme.makeBodyText(this, dark, lastFeedbackMsg, 13.5f).apply {
                setTextColor(if (lastFeedbackErr) ClaudeTheme.errRed() else ClaudeTheme.okGreen())
                background = ClaudeTheme.softCardDrawable(context, dark, 14)
                setPadding(dp(12), dp(10), dp(12), dp(10))
            }
            tabBody.addView(fb, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            })
        }

        // Action panel
        val actCard = ClaudeTheme.makeCard(this, dark)
        actCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "核心闭环操作"))

        actCard.addView(
            ClaudeTheme.makeTerracottaButton(this, "🔒 立即触发 ${cfg.silenceDurationSec / 60} 分钟变砖静默翻转").apply {
                setOnClickListener {
                    AnchorStore.flipRollSeed++
                    AnchorStore.updateRuntime(this@MainActivity) { cur ->
                        AnchorStateMachine.enterSilence3m(cur, SystemClock.elapsedRealtime(), cfg, "manual_silence")
                    }
                    AnchorStore.updateLedger(this@MainActivity) { it.recordSilenceFlip(day) }
                    startActivity(Intent(this@MainActivity, AnchorLockActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    })
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) },
        )

        val inCooldown = AnchorStateMachine.isGeminiInCooldown(rt, nowElapsed)
        val cooldownSec = AnchorStateMachine.geminiCooldownRemainingSec(rt, nowElapsed)
        actCard.addView(
            ClaudeTheme.makeInkButton(
                this,
                dark,
                if (inCooldown) "Gemini 冷却中（剩余 ${cooldownSec / 60}m${cooldownSec % 60}s）"
                else "🧠 限时 ${cfg.geminiPassDurationMin}m 进 Gemini 文字/交图",
            ).apply {
                isEnabled = !inCooldown
                if (inCooldown) alpha = 0.55f
                setOnClickListener { GeminiLauncher.launchTextPass(this@MainActivity) }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) },
        )

        actCard.addView(
            ClaudeTheme.makeStoneButton(this, dark, "🎙 启动 Gemini Live 实时盯梢（${cfg.liveWatchDurationMin} 分钟）").apply {
                setOnClickListener { GeminiLauncher.launchLiveWatch(this@MainActivity) }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) },
        )

        val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row2.addView(
            ClaudeTheme.makeStoneButton(this, dark, "📋 粘贴核验回执").apply {
                setOnClickListener { verifyClipboard(manual = true) }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) },
        )
        row2.addView(
            ClaudeTheme.makeStoneButton(this, dark, "📝 复制【DFY_BRIEF】").apply {
                setOnClickListener {
                    val (code, brief) = AnchorStore.buildTextBrief(this@MainActivity)
                    GeminiLauncher.copyToClipboard(this@MainActivity, brief, "语锚·静默【DFY_BRIEF】")
                    Toast.makeText(this@MainActivity, "已复制简报（CODE: $code）", Toast.LENGTH_SHORT).show()
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        actCard.addView(row2)
        tabBody.addView(actCard)
    }

    private fun renderInboxAndLedgerTab() {
        val dark = ClaudeTheme.isDark(this)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }

        // Fragment quick add card
        val addCard = ClaudeTheme.makeCard(this, dark)
        addCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "投喂碎片靶子（随手塞入，出征自动打包）"))
        val input = ClaudeTheme.makeEditText(this, dark, "例如：做行测资料分析 20 题 / 查清楚社保窗口电话...").apply {
            minLines = 2
            maxLines = 5
        }
        addCard.addView(input, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(10)
        })
        addCard.addView(ClaudeTheme.makeTerracottaButton(this, "置顶存入靶子仓").apply {
            setOnClickListener {
                val txt = input.text.toString().trim()
                if (txt.isEmpty()) return@setOnClickListener
                val added = AnchorStore.addFragments(this@MainActivity, txt, source = "manual", pinFirst = true)
                input.setText("")
                Toast.makeText(this@MainActivity, "已存入 $added 条靶子", Toast.LENGTH_SHORT).show()
                renderTabs()
            }
        })
        tabBody.addView(addCard)

        // Open fragments list
        val frags = AnchorStore.openFragmentsSorted(this)
        val fragCard = ClaudeTheme.makeCard(this, dark)
        fragCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "当前待推进靶子（${frags.size}）"))
        if (frags.isEmpty()) {
            fragCard.addView(ClaudeTheme.makeMutedText(this, dark, "暂无待办靶子；也可从任意 App 用系统「分享」丢进来。"))
        } else {
            frags.take(15).forEach { item ->
                val itemRow = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = ClaudeTheme.softCardDrawable(context, dark, 12)
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                }
                val prefix = if (item.pinned) "📌 " else "• "
                itemRow.addView(ClaudeTheme.makeBodyText(this, dark, "$prefix${item.text}", 13.5f).apply {
                    setPadding(0, 0, 0, dp(8))
                })
                val btns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                btns.addView(
                    ClaudeTheme.makeStoneButton(this, dark, if (item.pinned) "取消置顶" else "置顶").apply {
                        setPadding(dp(8), dp(4), dp(8), dp(4))
                        setOnClickListener { AnchorStore.togglePin(this@MainActivity, item.id); renderTabs() }
                    },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) },
                )
                btns.addView(
                    ClaudeTheme.makeStoneButton(this, dark, "✓ 已解决").apply {
                        setPadding(dp(8), dp(4), dp(8), dp(4))
                        setOnClickListener { AnchorStore.markFragmentDone(this@MainActivity, item.id, true); renderTabs() }
                    },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) },
                )
                btns.addView(
                    ClaudeTheme.makeStoneButton(this, dark, "删").apply {
                        setPadding(dp(8), dp(4), dp(8), dp(4))
                        setOnClickListener { AnchorStore.deleteFragment(this@MainActivity, item.id); renderTabs() }
                    },
                )
                itemRow.addView(btns)
                fragCard.addView(itemRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(8)
                })
            }
        }
        tabBody.addView(fragCard)

        // Ledger card
        val ledger = AnchorStore.ledger(this)
        val day = AnchorStore.todayKey()
        val fmt = SimpleDateFormat("MM-dd HH:mm", Locale.US)
        val ledgerCard = ClaudeTheme.makeCard(this, dark)
        ledgerCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "回执账本与应急审计（不可篡改）"))
        ledgerCard.addView(
            ClaudeTheme.makeStoneButton(this, dark, "📋 复制今日 Obsidian Markdown 日报").apply {
                setOnClickListener {
                    val md = ledger.toObsidianMarkdown(day)
                    GeminiLauncher.copyToClipboard(this@MainActivity, md, "语锚·静默 日报")
                    Toast.makeText(this@MainActivity, "已复制今日日报 Markdown", Toast.LENGTH_SHORT).show()
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) },
        )

        val recentReceipts = ledger.receipts.takeLast(8).reversed()
        if (recentReceipts.isEmpty()) {
            ledgerCard.addView(ClaudeTheme.makeMutedText(this, dark, "尚无过关回执记录。"))
        } else {
            recentReceipts.forEach { r ->
                val ts = if (r.atWall > 0L) fmt.format(Date(r.atWall)) else r.day
                ledgerCard.addView(
                    ClaudeTheme.makeBodyText(
                        this,
                        dark,
                        "**[$ts · ${r.code}]** ${r.task} (+${r.rewardMin}m)",
                        13f,
                    ).apply { setPadding(0, 0, 0, dp(6)) },
                )
            }
        }

        val recentEmergencies = ledger.emergencies.takeLast(5).reversed()
        if (recentEmergencies.isNotEmpty()) {
            ledgerCard.addView(ClaudeTheme.makeMutedText(this, dark, "\n15 秒应急救急记录：", 12.5f).apply {
                setPadding(0, dp(4), 0, dp(4))
            })
            recentEmergencies.forEach { e ->
                ledgerCard.addView(
                    ClaudeTheme.makeBodyText(
                        this,
                        dark,
                        "🆘 ${fmt.format(Date(e.atWall))} 临时放行 ${e.durationMin}m — ${e.reason}",
                        12.5f,
                    ).apply {
                        setTextColor(ClaudeTheme.errRed())
                        setPadding(0, 0, 0, dp(4))
                    },
                )
            }
        }
        tabBody.addView(ledgerCard)
    }

    private fun renderSettingsTab() {
        val dark = ClaudeTheme.isDark(this)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val cfg = AnchorStore.config(this)

        // Core mode switches
        val modeCard = ClaudeTheme.makeCard(this, dark)
        modeCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "变砖模式与随机性"))
        modeCard.addView(makeSwitchRow(dark, "锁机底网总开关", cfg.lockEnabled) { on ->
            AnchorStore.updateConfig(this) { it.copy(lockEnabled = on) }
            if (on) {
                AnchorKeeperService.ensureRunning(this)
                KeepAliveWatchdog.schedule(this)
            } else {
                KeepAliveWatchdog.cancel(this)
            }
            refreshHeaderBadge()
        })
        modeCard.addView(makeSwitchRow(dark, "彻底变砖模式（连电话/短信/桌面也锁）", cfg.pureBrickMode) { on ->
            AnchorStore.updateConfig(this) { it.copy(pureBrickMode = on) }
            refreshHeaderBadge()
        })
        modeCard.addView(makeSwitchRow(dark, "保留白昼随机静默抽查（45–110m 随机翻转）", cfg.randomSilenceEnabled) { on ->
            AnchorStore.updateConfig(this) { it.copy(randomSilenceEnabled = on) }
        })
        modeCard.addView(makeSwitchRow(dark, "Live 通话中侧边提词胶囊", cfg.cueCapsuleEnabled) { on ->
            AnchorStore.updateConfig(this) { it.copy(cueCapsuleEnabled = on) }
        })
        modeCard.addView(makeSwitchRow(dark, "Live 95s 静默防断语音心跳", cfg.silenceKeepaliveEnabled) { on ->
            AnchorStore.updateConfig(this) { it.copy(silenceKeepaliveEnabled = on) }
        })
        tabBody.addView(modeCard)

        // Fixed schedule & custom whitelist
        val schedCard = ClaudeTheme.makeCard(this, dark)
        schedCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "固定静默节点 & 旁路白名单"))
        val schedStr = cfg.scheduledSilenceMinutes.joinToString(", ") { AnchorConfig.formatMinutesOfDay(it) }
        schedCard.addView(ClaudeTheme.makeMutedText(this, dark, "每日固定 3 分钟静默翻转时间点（逗号分隔 HH:MM，静默中禁止修改）：", 12.5f).apply {
            setPadding(0, 0, 0, dp(6))
        })
        val schedEdit = ClaudeTheme.makeEditText(this, dark, "08:30, 21:30").apply { setText(schedStr) }
        schedCard.addView(schedEdit, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(8)
        })
        schedCard.addView(
            ClaudeTheme.makeStoneButton(this, dark, "保存固定静默节点").apply {
                setOnClickListener {
                    if (AnchorStore.runtime.state == AnchorState.SILENCE_3M) {
                        Toast.makeText(this@MainActivity, "正在静默清脑中，禁止改点躲避", Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                    val parsed = schedEdit.text.toString()
                        .split(',', '，', ' ', ';')
                        .mapNotNull { token ->
                            val m = Regex("^(\\d{1,2})[:：](\\d{1,2})$").matchEntire(token.trim()) ?: return@mapNotNull null
                            val h = m.groupValues[1].toIntOrNull() ?: return@mapNotNull null
                            val min = m.groupValues[2].toIntOrNull() ?: return@mapNotNull null
                            if (h in 0..23 && min in 0..59) h * 60 + min else null
                        }
                        .distinct()
                        .sorted()
                    AnchorStore.updateConfig(this@MainActivity) { it.copy(scheduledSilenceMinutes = parsed) }
                    KeepAliveWatchdog.scheduleNextSilenceAlarm(this@MainActivity)
                    Toast.makeText(this@MainActivity, "已保存 ${parsed.size} 个固定静默点", Toast.LENGTH_SHORT).show()
                    renderTabs()
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) },
        )

        schedCard.addView(
            ClaudeTheme.makeStoneButton(
                this,
                dark,
                "自定义白名单 App（${cfg.customWhitelistPackages.size}/4 · 纯变砖时自动禁用）",
            ).apply {
                setOnClickListener { showWhitelistDialog() }
            },
        )
        tabBody.addView(schedCard)

        // Live calibration & mode
        val liveCard = ClaudeTheme.makeCard(this, dark)
        liveCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "Gemini Live 检测模式与坐标标定"))
        liveCard.addView(
            ClaudeTheme.makeStoneButton(this, dark, "盯梢模式：${LiveCheckMode.label(cfg.liveCheckMode)}（点击切换）").apply {
                setOnClickListener {
                    val idx = LiveCheckMode.ALL.indexOf(LiveCheckMode.normalize(cfg.liveCheckMode))
                    val nextMode = LiveCheckMode.ALL[(idx + 1) % LiveCheckMode.ALL.size]
                    AnchorStore.updateConfig(this@MainActivity) { it.copy(liveCheckMode = nextMode) }
                    renderTabs()
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
        )
        val calRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        calRow.addView(
            ClaudeTheme.makeStoneButton(this, dark, if (cfg.hasCalibratedLive()) "✓ Live坐标" else "标定 Live").apply {
                setOnClickListener { CoordinateCalibratorOverlay.show(this@MainActivity, CalibrationTarget.LIVE) { renderTabs() } }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) },
        )
        calRow.addView(
            ClaudeTheme.makeStoneButton(this, dark, if (cfg.hasCalibratedShare()) "✓ 共享屏" else "标定共享屏").apply {
                setOnClickListener { CoordinateCalibratorOverlay.show(this@MainActivity, CalibrationTarget.SHARE) { renderTabs() } }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) },
        )
        calRow.addView(
            ClaudeTheme.makeStoneButton(this, dark, if (cfg.hasCalibratedCamera()) "✓ 摄像头" else "标定相机").apply {
                setOnClickListener { CoordinateCalibratorOverlay.show(this@MainActivity, CalibrationTarget.CAMERA) { renderTabs() } }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        liveCard.addView(calRow)
        tabBody.addView(liveCard)

        // Permission doctor
        val permCard = ClaudeTheme.makeCard(this, dark)
        permCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "系统权限体检（缺一不可防杀后台）"))
        val a11yOk = AnchorA11yService.isConnected(this)
        val overlayOk = Settings.canDrawOverlays(this)
        val usageOk = LiveSignalEngine.hasUsageStatsAccess(this)
        val notifOk = AnchorNotifListenerService.isEnabled(this)
        val adminOk = AnchorDeviceAdminReceiver.isAdminActive(this)
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batteryOk = pm?.isIgnoringBatteryOptimizations(packageName) == true

        fun permBtn(label: String, ok: Boolean, onClick: () -> Unit) {
            permCard.addView(
                ClaudeTheme.makeStoneButton(this, dark, "${if (ok) "✓" else "○"} $label").apply {
                    setTextColor(if (ok) ClaudeTheme.okGreen() else ClaudeTheme.errRed())
                    setOnClickListener { onClick() }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
            )
        }
        permBtn("无障碍服务（多窗口锁机 + 自动切 Live）", a11yOk) { openAccessibilitySettings() }
        permBtn("悬浮窗权限（侧边提词胶囊 + 标定）", overlayOk) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        permBtn("使用情况统计（FGS & 流量感知）", usageOk) {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }
        permBtn("通知读取（感知 Live 通话态）", notifOk) {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        permBtn("设备管理器（防卸载 + 防强停篡改）", adminOk) {
            startActivity(AnchorDeviceAdminReceiver.requestActivationIntent(this))
        }
        permBtn("忽略电池优化（后台保活）", batteryOk) {
            runCatching {
                startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
            }
        }
        permCard.addView(
            ClaudeTheme.makeStoneButton(this, dark, "打开 ${OemAutoStartHelper.manufacturerLabel()} 自启动/后台锁定设置").apply {
                setOnClickListener { OemAutoStartHelper.openAutoStartSettings(this@MainActivity) }
            },
        )
        tabBody.addView(permCard)
    }

    private fun makeSwitchRow(dark: Boolean, label: String, checked: Boolean, onToggle: (Boolean) -> Unit): LinearLayout {
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, dp(6))
            addView(ClaudeTheme.makeBodyText(this@MainActivity, dark, label, 13.5f), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(Switch(this@MainActivity).apply {
                isChecked = checked
                setOnCheckedChangeListener { _, isChecked -> onToggle(isChecked) }
            })
        }
    }

    private fun showWhitelistDialog() {
        val cfg = AnchorStore.config(this)
        val pm = packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = runCatching {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(mainIntent, 0)
        }.getOrDefault(emptyList())
            .mapNotNull { ri ->
                val pkg = ri.activityInfo?.packageName?.trim().orEmpty()
                if (pkg.isEmpty() || pkg == packageName || SafeForegroundPolicy.isLauncherPackage(pkg)) null
                else pkg to ri.loadLabel(pm).toString()
            }
            .distinctBy { it.first }
            .sortedBy { it.second }

        val labels = apps.map { "${it.second} (${it.first})" }.toTypedArray()
        val checked = BooleanArray(apps.size) { apps[it].first in cfg.customWhitelistPackages }
        val selected = cfg.customWhitelistPackages.toMutableList()

        AlertDialog.Builder(this)
            .setTitle("选择自定义白名单（最多 4 个，纯变砖模式时禁用）")
            .setMultiChoiceItems(labels, checked) { dialog, which, isChecked ->
                val pkg = apps[which].first
                if (isChecked) {
                    if (selected.size >= 4) {
                        checked[which] = false
                        (dialog as? AlertDialog)?.listView?.setItemChecked(which, false)
                        Toast.makeText(this, "最多选 4 个白名单 App", Toast.LENGTH_SHORT).show()
                    } else if (pkg !in selected) {
                        selected.add(pkg)
                    }
                } else {
                    selected.remove(pkg)
                }
            }
            .setPositiveButton("保存") { _, _ ->
                AnchorStore.updateConfig(this) { it.copy(customWhitelistPackages = selected.take(4)) }
                renderTabs()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun openAccessibilitySettings() {
        runCatching {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
        }
    }

    private fun verifyClipboard(manual: Boolean) {
        when (val outcome = ClipboardVerifier.checkAndApply(this, manual)) {
            ClipboardCheckOutcome.Skipped -> Unit
            is ClipboardCheckOutcome.Error -> {
                lastFeedbackErr = true
                lastFeedbackMsg = outcome.message
                renderTabs()
            }
            is ClipboardCheckOutcome.Success -> {
                lastFeedbackErr = false
                lastFeedbackMsg = outcome.message
                renderTabs()
            }
        }
    }
}
